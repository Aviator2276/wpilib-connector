import { Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import type { SimStatus } from "../lib/status";
import { setUi, useUi } from "../lib/ui";
import { Dot } from "./Dot";

/**
 * Use the workspace bar when available. Standalone Sim keeps a compact
 * bottom control so the desktop menu bar stays clear.
 */
export function StatusPill({ status, toolbar = false }: { status: SimStatus; toolbar?: boolean }) {
  const ui = useUi();
  const [fresh, setFresh] = useState(true);
  const healthy = status.nt.up && status.hal.up;

  // Stay opaque for a few seconds after anything changes, then fade.
  useEffect(() => {
    if (toolbar) return;
    setFresh(true);
    const t = setTimeout(() => setFresh(false), 4000);
    return () => clearTimeout(t);
  }, [toolbar, status.nt.up, status.hal.up, status.cameras.length]);

  return (
    <div
      tabIndex={toolbar ? undefined : 0}
      className={toolbar ? "workspace-status" : `group absolute right-2 bottom-2 z-10 flex max-w-[calc(100%-1rem)] flex-wrap items-center gap-3 rounded border border-glass-border bg-glass-window/90 px-3 py-1 text-xs transition-opacity duration-500 focus-within:opacity-100 hover:opacity-100 ${
        fresh || !healthy ? "opacity-100" : "opacity-25"
      }`}
    >
      <span
        className="flex items-center gap-1.5"
        title={status.nt.up ? "NetworkTables connected" : "NetworkTables not connected"}
      >
        <Dot tone={status.nt.up ? "ok" : "wait"} label={status.nt.up ? "connected" : "connecting"} />
        NT
      </span>
      <span
        className="flex items-center gap-1.5"
        title={
          status.hal.up
            ? status.hal.mode === "bridge"
              ? "Hardware connected (native bridge)"
              : "Hardware connected. The Timing, Power Distribution and REV PH windows need the native bridge."
            : "Hardware not connected"
        }
      >
        <Dot tone={status.hal.up ? "ok" : "wait"} label={status.hal.up ? "connected" : "connecting"} />
        HAL
      </span>
      <span className={`items-center gap-3 border-l border-white/15 pl-3 ${toolbar ? "flex" : "hidden flex-wrap group-focus-within:flex group-hover:flex"}`}>
        <button
          type="button"
          aria-pressed={ui.drawerOpen}
          onClick={() => setUi({ drawerOpen: !ui.drawerOpen })}
          className="underline-offset-2 hover:underline focus-visible:underline"
        >
          Cameras{status.cameras.length ? ` (${status.cameras.length})` : ""}
        </button>
        <Link to="/cameras" className="underline-offset-2 hover:underline focus-visible:underline">
          Wall
        </Link>
        <span
          className={toolbar ? "hidden text-glass-muted min-[960px]:inline" : "max-w-56 text-glass-muted"}
          title="The robot program keeps running when this tab is closed. Stop it from VS Code or the terminal."
        >
          {status.config.autoDisable
            ? "Closing this tab disables the robot"
            : "The robot stays enabled if this tab closes"}
        </span>
      </span>
    </div>
  );
}
