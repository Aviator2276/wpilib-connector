import { chromium } from "playwright";
import assert from "node:assert/strict";
import { prefixProxy } from "./lib.mjs";

const browser = await chromium.launch({ args: ["--no-sandbox", "--enable-unsafe-swiftshader"] });
const proxy = await prefixProxy("/@student/lab.main/apps/wpilib-sim/");
try {
  const page = await browser.newPage({ viewport: { width: 1600, height: 800 } });
  const demo = process.env.PROJECT === "ccmsim";
  if (demo) {
    // The normal low-bandwidth viewer subscribes only to displayed signals.
    // Test saved logging preferences so diagnostics are available for assertions.
    await page.addInitScript(() => {
      const key = "AdvantageScopeLite/prefs";
      if (location.pathname.endsWith("/scope/") && !localStorage.getItem(key)) {
        localStorage.setItem(key, JSON.stringify({
          coordinateSystem: "center-red", field3dModeAc: "low-power", liveSubscribeMode: "logging",
        }));
      }
    });
  }
  // SDL reads the Gamepad API. This fixture tests the browser mapping without
  // relying on USB access on a CI runner.
  await page.addInitScript(() => {
    const pad = {
      axes: [0, 0, 0, 0],
      buttons: Array.from({ length: 17 }, () => ({ pressed: false, value: 0, touched: false })),
      connected: true, id: "Test Gamepad", index: 0, mapping: "standard", timestamp: 1,
    };
    navigator.getGamepads = () => [pad, null, null, null];
  });
  const errors = [];
  const sockets = [];
  const models = new Set();
  const inputs = [];
  const failed = [];
  page.on("response", response => {
    const path = new URL(response.url()).pathname;
    if (response.ok() && path.endsWith(".glb")) models.add(path);
    if (response.status() >= 400) {
      if (path.endsWith("/api/nt-ready") && response.status() === 503) return;
      if (/\/api\/storage\/simgui(-ds|-window)?\.json$/.test(path) && response.status() === 404) {
        console.log("No saved layout:", path);
        return;
      }
      failed.push(`${response.status()} ${path}`);
    }
  });
  page.on("pageerror", (e) => {
    console.error(e.stack?.slice(0, 800) ?? e.message);
    errors.push(e.message);
  });
  page.on("console", (msg) => console.log(msg.text().slice(0, 210)));
  page.on("websocket", (socket) => {
    console.log(socket.url());
    sockets.push(new URL(socket.url()).pathname);
    if (socket.url().endsWith("/hal")) {
      socket.on("framesent", ({ payload }) => {
        const message = JSON.parse(payload);
        if (message.type === "Joystick" && message.device === "0") inputs.push(message.data);
      });
    }
  });
  const base = process.env.BASE_URL ?? proxy.url;
  await page.goto(base);
  try {
    await page.waitForFunction(() => document.querySelector("canvas")?.width > 400, null, {timeout:120000});
    await page.waitForFunction(() => document.querySelector("iframe")?.contentDocument?.querySelector(".hub-frame")?.contentDocument?.readyState === "complete");
    await page.waitForFunction(() => document.querySelector("canvas").height > 400);
    await page.waitForFunction(() => document.querySelector("iframe")?.contentDocument?.querySelector(".too-small")?.hidden);
    const hub = page.frames().find(frame => frame.url().endsWith("/www/hub.html"));
    assert.ok(hub);
    const xKey = "NT:/Practice/Robot/translation/x";
    const position = async () => (await hub.waitForFunction(
      key => {
        const value = window.log?.getNumber(key, 0, Infinity)?.values.at(-1);
        return Number.isFinite(value) && { value };
      }, xKey)).jsonValue();
    const before = (await position()).value;
    // Use the beta's default Robot State window. Selecting a mode and
    // enabling that mode are separate actions in the 2027 Sim GUI.
    const canvas = page.locator("#simgui-canvas");
    const box = await canvas.boundingBox();
    const click = (x, y) => page.mouse.click(box.x + x, box.y + y, {delay: 160});
    await click(44, 73);
    await click(38, 171);
    await hub.waitForFunction(({key, x}) => window.log?.getNumber(key, 0, Infinity)?.values.at(-1) > x + 0.3,
      {key: xKey, x: before}, {timeout: 30000});
    console.log("Autonomous travel (m)", (await position()).value - before);
    // The chute can return the scored piece before Chromium paints the shot.
    await hub.waitForFunction(() => window.log?.getNumber("NT:/Practice/Fuel/0/translation/x", 0, Infinity)?.values.some(x => x > 2));
    if (demo) {
      await page.waitForFunction(() =>
        document.querySelector("iframe").contentDocument.querySelector("#practice-score strong")?.textContent === "1");
      await hub.waitForFunction(() =>
        window.log?.getNumber("NT:/Practice/Components/6/rotation/q/y", 0, Infinity)?.values.some(v => Math.abs(v) > .1));
      console.log("Autonomous scored one Fuel and spun the launcher");
      await hub.waitForFunction(() => window.log?.getNumber("NT:/Practice/Fuel/0/translation/z", 0, Infinity)?.values.at(-1) < 0.1);
      await hub.waitForFunction(() => window.log?.getNumber("NT:/ccmsim/Rollers/Shared/Speed/length", 0, Infinity)?.values.length);
      assert.ok(Math.abs(await hub.evaluate(() =>
        window.log.getNumber("NT:/Practice/Robot/translation/y", 0, Infinity).values.at(-1))) < 0.01);
    }
    await click(38, 153);
    // Drag the first keyboard to joystick slot zero, then drive in teleop.
    const assign = async (y) => {
      await page.mouse.move(box.x + 52, box.y + y);
      await page.mouse.down();
      await page.mouse.move(box.x + 288, box.y + 505, {steps: 24});
      // ImGui needs a rendered frame over the slot label before release.
      await page.evaluate(() => new Promise(done =>
        requestAnimationFrame(() => requestAnimationFrame(() => done()))));
      await page.mouse.up();
    };
    await assign(511);
    await click(44, 91);
    await click(38, 171);
    const teleop = (await position()).value;
    if (demo) {
      const volts = async (role, sign) => hub.waitForFunction(({role, sign}) =>
        window.log?.getNumber(`NT:/ccmsim/${role}/appliedVolts`, 0, Infinity)?.values.at(-1) * sign > 2,
        {role, sign});
      await page.keyboard.down("z");
      await volts("ROLLER", -1);
      await page.keyboard.up("z");
      await page.keyboard.down("x");
      await volts("ROLLER", 1);
      await page.keyboard.down("c");
      await volts("FEEDER", 1);
      await page.keyboard.up("c");
      await page.keyboard.up("x");
      await page.keyboard.down("v");
      await volts("FEEDER", -1);
      await page.keyboard.up("v");
      console.log("Z/X/C/V produced intake, spin-up, feed and reverse device outputs");
    }
    await page.keyboard.down("w");
    try {
      await hub.waitForFunction(({key, x}) => window.log?.getNumber(key, 0, Infinity)?.values.at(-1) > x + 0.2,
        {key: xKey, x: teleop}, {timeout: 30000});
    } finally {
      await page.keyboard.up("w");
      await click(38, 153);
    }
    assert.ok(inputs.some(data => data[">axes"][1] < 0));
    console.log("Keyboard travel (m)", (await position()).value - teleop);
    if (demo) {
      // A chord already held on entry to disabled mode is intentionally ignored.
      await hub.waitForFunction(() =>
        window.log?.getBoolean("NT:/ccmsim/enabled", Infinity, Infinity)?.values.at(-1) === false);
      await page.keyboard.down("c");
      await page.keyboard.down("v");
      await page.waitForFunction(() =>
        document.querySelector("iframe").contentDocument.querySelector("#practice-score strong")?.textContent === "0");
      await page.keyboard.up("v");
      await page.keyboard.up("c");
      assert.ok(Math.abs((await position()).value) < .001);
      const inventory = (count) => page.waitForFunction(count =>
        document.querySelector("iframe").contentDocument.querySelector("#practice-score")
          ?.textContent.includes(`Total ${count}`), count);
      await page.keyboard.down("z");
      await inventory(24);
      await page.keyboard.up("z");
      await page.keyboard.down("x");
      await inventory(600);
      await page.keyboard.up("x");
      // Lite reads large arrays directly as packed Pose3d values (issue #477).
      await hub.waitForFunction(() => {
        const raw = window.log?.getRaw("NT:/Practice/Fuel", Infinity, Infinity)?.values.at(-1);
        if (raw?.byteLength !== 600 * 56) return false;
        const view = new DataView(raw.buffer, raw.byteOffset, raw.byteLength);
        return view.getFloat64(599 * 56 + 16, true) === .075;
      });
      await page.keyboard.down("c");
      await page.keyboard.down("v");
      await inventory(12);
      await page.keyboard.up("v");
      await page.keyboard.up("c");
      console.log("Disabled field controls: 12 → 24 → 600 → 12");
      await click(38, 171);
      await page.keyboard.down("a");
      try {
        await hub.waitForFunction(() => window.log?.getNumber("NT:/ccmsim/yawRadians", 0, Infinity)?.values.at(-1) > 0.01);
      } finally {
        await page.keyboard.up("a");
        await click(38, 153);
      }
      console.log("Keyboard left turn produced positive yaw");
    }
    await assign(403);
    await click(38, 171);
    const reverse = (await position()).value;
    const reverseMeters = demo ? await hub.evaluate(() =>
      window.log.getNumber("NT:/ccmsim/leftMeters", 0, Infinity).values.at(-1)) : reverse;
    await page.evaluate(() => {
      const pad = navigator.getGamepads()[0];
      pad.axes[1] = 0.65;
      pad.timestamp = performance.now();
    });
    await hub.waitForFunction(({key, x}) => window.log?.getNumber(key, 0, Infinity)?.values.at(-1) < x - 0.2,
      {key: demo ? "NT:/ccmsim/leftMeters" : xKey, x: reverseMeters}, {timeout: 30000});
    if (demo) {
      await hub.waitForFunction(() => window.log?.getBoolean("NT:/ccmsim/enabled", 0, Infinity)?.values.at(-1));
      await page.evaluate(() => {
        const pad = navigator.getGamepads()[0];
        pad.connected = false;
        pad.timestamp = performance.now();
        navigator.getGamepads = () => [null, null, null, null];
        window.dispatchEvent(Object.assign(new Event("gamepaddisconnected"), {gamepad: pad}));
      });
      await hub.waitForFunction(() => window.log?.getBoolean("NT:/ccmsim/enabled", 0, Infinity)?.values.at(-1) === false);
      console.log("Gamepad disconnect disabled the robot");
    }
    await click(38, 153);
    assert.ok(inputs.some(data => data[">axes"][1] > 0.5));
    const end = demo ? await hub.evaluate(() =>
      window.log.getNumber("NT:/ccmsim/leftMeters", 0, Infinity).values.at(-1)) : (await position()).value;
    console.log("Simulated gamepad travel (m)", end - reverseMeters);
    console.log("3D downloads", [...models]);
    for (let i = 0; i < 10; i++) {
      assert.ok([...models].some(path => path.endsWith(`Robot_2026FRCKitBotV2/model_${i}.glb`)));
    }
    for (const model of ["Field3d_2026FRCFieldV2/model.glb", "Field3d_2026FRCFieldV2/model_0.glb", "Robot_2026FRCKitBotV2/model.glb"]) {
      assert.ok([...models].some(path => path.endsWith(model)), model);
    }

    // Rearranging and hiding panes must preserve both live clients.
    await page.setViewportSize({ width: 1280, height: 720 });
    const viewer = page.locator('iframe[title="AdvantageScope Lite"]');
    const button = name => page.getByRole("button", { name, exact: true });
    await button("Hide AdvantageScope").click();
    assert.equal((await canvas.boundingBox()).width, 1280);
    await button("Stack vertically").click();
    assert.ok((await canvas.boundingBox()).y < (await viewer.boundingBox()).y);
    const divider = page.getByRole("separator", { name: "Resize panes" });
    await divider.press("ArrowDown");
    assert.equal(await divider.getAttribute("aria-valuenow"), "55");
    await button("Swap panes").click();
    assert.ok((await canvas.boundingBox()).y > (await viewer.boundingBox()).y);
    await button("Hide WPILib Sim").click();
    assert.equal(await canvas.isVisible(), false);
    await button("Tile side by side").click();
    assert.equal(await canvas.count(), 1);
    assert.equal(await viewer.count(), 1);
    assert.ok((await canvas.boundingBox()).height >= 680);
    assert.ok(page.frames().includes(hub));
    assert.equal(sockets.filter(s => s.endsWith("/hal")).length, 1);
    if (demo) {
      const seconds = await hub.evaluate(() => window.log.getNumber("NT:/ccmsim/seconds", 0, Infinity).values.at(-1));
      const prefs = await page.evaluate(() => localStorage.getItem("AdvantageScopeLite/prefs"));
      assert.ok(prefs);
      // Disconnect only the viewer. The robot and HAL session stay alive.
      const src = await viewer.getAttribute("src");
      await viewer.evaluate(node => { node.src = "about:blank"; });
      await page.waitForFunction(() => document.querySelector("iframe").contentWindow.location.href === "about:blank");
      await viewer.evaluate((node, url) => { node.src = url; }, src);
      await page.waitForFunction(t => {
        const log = document.querySelector("iframe")?.contentDocument?.querySelector(".hub-frame")?.contentWindow?.log;
        return log?.getNumber("NT:/ccmsim/seconds", 0, Infinity)?.values.at(-1) > t &&
          log?.getNumber("NT:/Practice/Robot/translation/x", 0, Infinity)?.values.length;
      }, seconds, {timeout: 60000});
      assert.equal(await page.evaluate(() => localStorage.getItem("AdvantageScopeLite/prefs")), prefs);
      assert.equal(sockets.filter(s => s.endsWith("/hal")).length, 1);
      console.log("Viewer reconnected with saved preferences and continuing simulation time");
    }
  } finally {
    console.log("Last joystick input", inputs.at(-1));
    await page.screenshot({ path: "/tmp/beta.png" });
    console.log(await page.locator("body").innerText());
  }
  assert.ok(sockets.some(s => s.endsWith("/hal")));
  assert.ok(sockets.some(s => s.endsWith("/nt/websim")));
  assert.ok(sockets.filter(s => s.endsWith("/nt/AdvantageScopeLite")).length >= 2);
  assert.ok(sockets.every(s => s.startsWith(new URL(base).pathname)));
  assert.deepEqual(failed, []);
  assert.deepEqual(errors, []);
} finally {
  await browser.close();
  proxy.close();
}
