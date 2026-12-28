// The score shares the subscribed Robot prefix. Leave the full viewport to
// ordinary projects, including the original wpilib-practice example.
window.addEventListener("DOMContentLoaded", () => {
  const frame = document.querySelector(".hub-frame");
  if (!frame) return;
  const strip = document.createElement("output");
  strip.id = "practice-score";
  strip.style.cssText = "position:absolute;inset:auto 0 0;height:24px;display:flex;" +
    "align-items:center;justify-content:center;gap:20px;background:#20252b;color:#f1f5f9;" +
    "font:500 13px system-ui;font-variant-numeric:tabular-nums";
  const label = document.createElement("span");
  label.textContent = "Fuel scored";
  const total = document.createElement("strong");
  total.style.color = "#ffcb54";
  const hubs = document.createElement("span");
  const inventory = document.createElement("span");
  const reset = document.createElement("span");
  reset.textContent = "Reset: Disable, then C + V";
  reset.style.color = "#bdc9d5";
  strip.append(label, total, hubs, inventory, reset);
  strip.style.gap = "0 12px";
  strip.style.flexWrap = "wrap";
  strip.style.height = "auto";
  strip.style.lineHeight = "24px";
  new ResizeObserver(() => {
    if (strip.isConnected) frame.style.height = `calc(100% - ${strip.offsetHeight}px)`;
  }).observe(strip);
  let previous = "";
  setInterval(() => {
    const log = frame.contentWindow?.log;
    const values = log?.getNumberArray("NT:/Practice/Robot/Score", Infinity, Infinity)?.values.at(-1);
    if (![2, 6].includes(values?.length)) {
      if (strip.isConnected) {
        strip.remove();
        frame.style.height = "";
        previous = "";
      }
      return;
    }
    const [plus, minus, held, capacity, count, enabled] = values;
    if (previous === values.join(":")) return;
    previous = values.join(":");
    inventory.textContent = count === undefined ? "" : `Hopper ${held}/${capacity} · Total ${count}`;
    reset.textContent = count === undefined ? "Reset: Disable, then C + V" :
      enabled ? "Disable to edit field" : "Z: +12 · X: Fill to 600 · C + V: Reset";
    total.textContent = String(plus + minus);
    hubs.textContent = `+X hub: ${plus}     −X hub: ${minus}`;
    hubs.style.whiteSpace = "pre";
    if (!strip.isConnected) document.body.append(strip);
  }, 200);
});

// Keep existing viewer preferences.
(() => {
  const prefix = "AdvantageScopeLite/";
  const key = prefix + document.currentScript.dataset.version + "/state";
  const component = { type: "component", logKey: "NT:/Practice/Components",
    logType: "Pose3d[]", visible: true, options: {} };
  const saved = localStorage.getItem(key);
  if (saved !== null) {
    // Migrate only the original two-source practice preset. Keep custom layouts.
    let state;
    try { state = JSON.parse(saved); } catch { return; }
    const list = state?.tabs?.tabs?.[1]?.controller?.sources;
    if (list?.length === 2 && list[0]?.logKey === "NT:/Practice/Robot" &&
        list[0]?.options?.model === "2026 KitBot" && list[1]?.logKey === "NT:/Practice/Fuel") {
      list.splice(1, 0, component);
      localStorage.setItem(key, JSON.stringify(state));
    }
    return;
  }
  const sources = [
    { type: "robot", logKey: "NT:/Practice/Robot", logType: "Pose3d",
      visible: true, options: { model: "2026 KitBot" } },
    component,
    { type: "gamePiece", logKey: "NT:/Practice/Fuel", logType: "Pose3d[]",
      visible: true, options: { variant: "Fuel" } },
  ];
  const tab = (type, controller, controlsHeight) => ({
    type, title: "", controller, controllerUUID: crypto.randomUUID(), renderer: null, controlsHeight,
  });
  const state = {
    sidebar: { width: 210, expanded: [] },
    tabs: { selected: 1, tabs: [
      { ...tab(0, null, 0), renderer: "/" },
      tab(3, { sources, game: "FRC:2026 Field" }, 135),
      { ...tab(10, [{ type: "mechanism", logKey: "NT:/ccmsim/Rollers",
        logType: "Mechanism2d", visible: true, options: {} }], 80), title: "Rollers" },
    ] },
  };
  if (!localStorage.getItem(prefix + "prefs")) {
    localStorage.setItem(prefix + "prefs", JSON.stringify({
      coordinateSystem: "center-red", field3dModeAc: "low-power",
    }));
  }
  localStorage.setItem(key, JSON.stringify(state));
})();
