"""Apply the browser platform changes to the pinned 2027 sources."""

from pathlib import Path
import sys

root = Path(sys.argv[1])
# The JVM runs the robot's notifier thread. The browser HAL only holds GUI state.
notifier = root / "hal/src/main/native/sim/Notifier.cpp"
notifier_source = notifier.read_text()
assert notifier_source.count("NotifierInstance() { owner.Start(); }") == 1
notifier.write_text(
    notifier_source.replace(
        "NotifierInstance() { owner.Start(); }",
        """std::shared_ptr<NotifierThread> local = std::make_shared<NotifierThread>();
  auto GetThread() { return wpi::util::detail::SafeThreadProxy<NotifierThread>{local}; }""",
    )
    .replace("notifierInstance->owner.GetThread()", "notifierInstance->GetThread()")
    .replace("wpi::util::SafeThreadOwner<NotifierThread> owner;", "")
)
nt = Path("ntcore/src/main/native/cpp")
overlay = Path(__file__).resolve().parents[1] / "patches/2026/overlay"


def replace(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Review upstream changes around {old}")
    return text.replace(old, new)


# Share the browser WebSocket implementation with 2026. Only the beta
# interface, namespaces and clock differ.
for name in ("NetworkClient.h", "NetworkServer.h", "NetworkClient.cpp"):
    src = (overlay / nt / name).read_text()
    src = src.replace('.h"', '.hpp"').replace("namespace nt", "namespace wpi::nt")
    src = src.replace("namespace wpi {", "namespace wpi::util {")
    for symbol in (
        "Logger",
        "function_ref",
        "raw_ostream",
        "raw_string_ostream",
        "Now",
    ):
        src = src.replace("wpi::" + symbol, "wpi::util::" + symbol)
    src = src.replace("<wpi/raw_ostream.h>", "<wpi/util/raw_ostream.hpp>")
    src = src.replace("<wpi/timestamp.h>", "<wpi/util/timestamp.hpp>")
    src = src.replace("<fmt/format.h>", "<format>").replace(
        "fmt::format", "std::format"
    )
    if name == "NetworkClient.h":
        src = replace(src, "Queue::kBlockSize", "Queue::BLOCK_SIZE")
        src = src[: src.index("class NetworkClient3")] + "}  // namespace wpi::nt\n"
        src = replace(
            src,
            "  void Disconnect() final;",
            """
  void SetServers(std::span<const std::pair<std::string, unsigned int>> servers,
                  const ServerResolver&) final { SetServers(servers); }
  void Disconnect() final;""",
        )
    elif name == "NetworkServer.h":
        src = replace(src, "unsigned int port3", "std::string_view mdnsService")
        src = src.replace("void()> initDone", "void(bool)> initDone").replace(
            "initDone();", "initDone(false);"
        )
    else:
        src = replace(src, "*m_wire, m_logger", "*m_wire, false, m_logger")
        src = src.replace("uint64_t GetLastFlushTime", "int64_t GetLastFlushTime")
        src = src.replace("uint64_t m_lastFlush", "int64_t m_lastFlush")
    (root / nt / name.replace(".h", ".hpp")).write_text(src)

gui = root / "wpigui/src/main/native/cpp/wpigui.cpp"
for file, header, new in [
    (
        "portable-file-dialogs.cpp",
        "portable-file-dialogs.h",
        "wpi/gui/portable-file-dialogs.h",
    ),
    ("wpigui_openurl.cpp", "wpigui_openurl.h", "wpi/gui/wpigui_openurl.hpp"),
]:
    original = overlay / gui.parent.relative_to(root) / file
    (gui.parent / file).write_text(original.read_text().replace(header, new))
src = gui.read_text()
src = replace(
    src,
    "#define SDL_MAIN_HANDLED",
    '#include <emscripten.h>\nextern "C" bool websim_draw();\n#define SDL_MAIN_HANDLED',
)
src = replace(
    src, "switch (GetRendererOverride())", "switch (RendererOverride::FORCE_2D)"
)
begin = src.index("  // Main loop", src.index("void gui::Main()"))
end = src.index("    double startTime", begin)
src = (
    src[:begin]
    + """  emscripten_set_main_loop([] {
    static double previousStartTime = 0;
    if (!websim_draw()) return;
    int width = EM_ASM_INT({ return Module.canvas.parentElement.clientWidth; });
    int height = EM_ASM_INT({ return Module.canvas.parentElement.clientHeight; });
    int w, h;
    SDL_GetWindowSize(gContext->window, &w, &h);
    if (width && height && (w != width || h != height))
      SDL_SetWindowSize(gContext->window, width, height);
"""
    + src[end:]
)
begin = src.index("    if (windowMinimized) {", src.index("void gui::Main()"))
end = src.index("ImTextureID gui::CreateTexture", begin)
src = (
    src[:begin]
    + """  }, 0, true);
}

extern "C" EMSCRIPTEN_KEEPALIVE void websim_save_settings() {
  if (gContext && gContext->saveSettings) gContext->saveSettings(true);
}

"""
    + src[end:]
)
gui.write_text(src)
