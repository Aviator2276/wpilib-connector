// Set the initial layout once. Keep the viewer's own saved state on later visits.
(() => {
  const prefix = "AdvantageScopeLite/";
  const key = prefix + document.currentScript.dataset.version + "/state";
  if (localStorage.getItem(key) !== null) return;
  const sources = [
    { type: "robot", logKey: "NT:/Practice/Robot", logType: "Pose3d",
      visible: true, options: { model: "2026 KitBot" } },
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
