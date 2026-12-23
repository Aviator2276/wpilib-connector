# AdvantageScope for WPILib 2027 browser simulation

## Which browser distribution supports 3D?

### Takeaway
Build full AdvantageScope Lite from `v27.0.0-beta-1` for a Coder trial. Only full Lite exposes the 3D Field tab in the browser. [Beta release][release] · [Tab lists][tabs]

### Cited Findings
- The November 25 beta publishes a Systemcore `.ipk` and a Driver Station Lite ZIP. The documented Driver Station URL is `http://localhost:6768/ascope`. [Release][release] · [Lite guide][guide]
- `LITE` includes Field3d, Field2d, Mechanism and Swerve. `LITEDS` offers Line Graph, Table, Console, Statistics and Joysticks. Its build omits field and robot downloads. [Tab lists][tabs] · [Asset bundler][bundle]
- Upstream Linux CI uses Node 24.x and Emscripten 7.0.1. It runs `npm ci` with `YOUTUBE_DL_SKIP_DOWNLOAD=true`, then `npm run wasm:compile`. It sets `ASCOPE_DISTRIBUTION=LITE` for `npm run compile` and `npm run docs:build-embed`. It copies `lite/lite_server.py` and dereferences symlinks with `cp -rL lite/static` into the desktop Lite CI artifact. The default `npm run build` targets Electron. [CI workflow][ci] · [Scripts][pkg]
- The Python server uses port 5808 and a `static` directory relative to its working directory. It binds all interfaces. Its dependency is `multipart==1.3.0`. [Server][server] · [Requirements](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/lite/requirements.txt)
- The outer page loads relative resources and embeds `www/hub.html` plus a popup frame. The parent initializes message channels, preferences, assets and saved state. [Entry page][entry] · [Lite main][main]
- The beta sets January 9, 2027 as its expiry date. Full Lite can prompt and navigate to `http://` plus the hostname on confirmation. [Beta configuration](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/main/betaConfig.ts) · [Expiry handling][main]

### Inferences
- Use a separate Linux amd64 Docker build stage. Pin the tag and cache downloaded dependencies. Package the dereferenced output. Serve the outer page at a private Coder URL such as `<app-base>/scope/`. Keep the trailing slash. Use a separate tab first. Test an outer iframe only after the standalone page works. [CI workflow][ci] · [Asset URL construction][loader]
- Keep the desktop GUI canvas unchanged. Treat Lite as a companion application. Recheck the beta prompt before shipping. [Entry page][entry] · [Lite main][main]

### Gaps
- Verification covers tagged code, packaging and documentation. No build, browser session or Coder deployment was run. No public embedding SDK or supported Coder configuration was identified.

## What needs to change for NT4 through a Coder path?

### Takeaway
Full Lite supports live NT4. Its stock transport assumes direct HTTP and WS access to numbered ports. A path proxy alone cannot satisfy those assumptions. [Hub][hub] · [Client][nt]

### Cited Findings
- Lite auto-starts live data using `window.location.hostname`. Its default mode is `nt4`. Standard NT4 uses 5810. Systemcore diagnostics uses 6810. Driver Station uses 6767. The Lite client name is `AdvantageScopeLite`. [Hub][hub] · [Preferences][prefs] · [Mode selection][source] · [Ports][nt]
- `connectOnAlive()` fetches `http://host:port` with a 250 ms timeout. It retries on failure and extracts the port from `result.url`. `ws_connect()` opens `ws://host:port/nt/AdvantageScopeLite`. NT4.1 opens a second socket for timing. [HTTP check][probe] · [Connection handling][open] · [WebSocket URLs][socket]
- The main protocols are `v4.1.networktables.first.wpi.edu` and `networktables.first.wpi.edu`. Timing uses `rtt.networktables.first.wpi.edu`. The client receives binary data as an ArrayBuffer. [WebSocket setup][socket]

### Inferences
- For HTTPS Coder, adapt both the readiness logic and socket construction. Supply the external app base explicitly. Resolve it above the nested `www/hub.html` frame. Use same-origin HTTPS readiness and WSS at `<app-base>/nt/AdvantageScopeLite`. Strip only the Coder prefix before forwarding to the workspace robot on loopback port 5810. Avoid parsing a port from the public URL. [Hub][hub] · [HTTP check][probe] · [WebSocket setup][socket]
- Use the workspace's passive `/proc/net/tcp{,6}` listener status for readiness. Avoid repeated TCP probes to the robot. Allow for remote latency. Preserve authentication, both socket upgrades, negotiated subprotocols, text and binary frames. [HTTP check][probe] · [Connection handling][open] · [WebSocket setup][socket]

### Gaps
- Coder prefix rewriting, authenticated upgrades, reconnect timing and proxy idle limits remain untested.

## Which data and models produce a usable 3D scene?

### Takeaway
Start with a typed robot pose and a known model. Check the field origin explicitly. The bundled 2026 FRC field and the 2027 FRC convention use different defaults. [3D guide][field] · [Coordinates][coords] · [Bundler][bundle]

### Cited Findings
- WPILib 2027 NetworkTables supports typed topics and raw binary values. Lite subscribes to schema topics and decodes structs, struct arrays and protobufs. Preserve `/.schema` and type strings. [WPILib 2027](https://docs.wpilib.org/en/2027/docs/software/networktables/networktables-intro.html) · [NT4 decoder][source]
- The 3D tab accepts `Pose2d`, `Pose3d`, translations and pose arrays. The guide shows WPILib `Telemetry.log` and AdvantageKit examples. Drag a pose into Poses. Attach robot-relative poses as Component objects for articulation. `Mechanism2d` can project boxes onto the XZ or YZ plane. [3D guide][field]
- FRC 2027 defaults to Center/Red. The origin is field center and positive X points away from the red wall. FRC 2023 through 2026 defaults to Blue Wall. [Coordinate systems][coords]
- Full Lite downloads the 2026 FRC field and KitBot plus FTC examples. The tagged download list names no 2027 FRC game field. Custom robots use `config.json`, `model.glb` and optional `model_0.glb` onward. Position offsets use meters. [Bundler][bundle] · [Custom assets][custom]
- Lite fetches `assets` as a JSON object keyed by relative filenames. Values include parsed configurations or null. It loads `Field3d_` and `Robot_` models under `assets/<folder>/model.glb`. The server merges `static/bundledAssets` and `ascope_assets`. A plain directory listing lacks this contract. [Loader][loader] · [Server][server]
- The guide accepts individual asset ZIPs and collections of ZIPs. Server file access is enabled on a machine named `robot` or with `--enable-file-access`. Upstream warns this exposes host logs and allows asset uploads. [Lite guide][guide] · [Server][server]
- WPILOG is the native WPILib log format. The server lists `.wpilog`, `.wpilogxz`, `.rlog` and `.log`. Lite handles XZ decompression and explicitly rejects `.hoot` and `.revlog`. [Log guide](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/overview/log-files/index.md) · [Server][server] · [Lite main][main]

### Inferences
- Prepackage reviewed models and a read-only asset index in Docker. Limit serving to approved files. Keep remote log browsing and uploads disabled. Test local WPILOG replay independently of live NT4. [Server][server] · [Loader][loader] · [Lite main][main]

### Gaps
- Availability and licensing of an official 2027 FRC game model were not verified. No team CAD or sample robot log was tested.

## What redistribution and browser limits apply?

### Takeaway
Retain the license and check asset notices. Require WebGL 2 on the viewing device for 3D. [License][license] · [Renderer][renderer] · [Three.js][three]

### Cited Findings
- The package declares BSD-3-Clause. Source redistributions retain copyright, conditions and disclaimer. Binary distributions reproduce them in documentation or accompanying materials. Endorsement using the listed names requires written permission. The assets repository publishes a separate license. [Package][pkg] · [License][license] · [Asset license](https://github.com/Mechanical-Advantage/AdvantageScopeAssets/blob/main/LICENSE)
- Three.js r168 requests a `webgl2` context. The field renderer uses `THREE.WebGLRenderer` and a `loadField.js` worker. Low-power mode caps rendering at 30 FPS and scales device pixel ratio by 0.75. [Dependency][pkg] · [Renderer][renderer] · [Three.js][three]

### Inferences
- Check WebGL 2, workers, WASM delivery, storage and nested frames on student browsers. Offer a 2D view when 3D is unavailable. Review dependency notices and each model's provenance before distributing the image. [Renderer][renderer] · [Lite main][main] · [CI][ci] · [License][license]

### Gaps
- Browser minimum versions, automatic fallback, model memory use, load times and achievable frame rates on school devices remain unverified.

## What should qualify a deployment?

### Takeaway
Require a browser test through the deployed HTTPS URL. The upstream Lite CI jobs establish packaging steps. They do not demonstrate a live Coder scene. [CI][ci]

### Cited Findings
- Upstream runs separate Lite and Lite DS compilation and packaging jobs. Their feature lists differ. [CI][ci] · [Tabs][tabs]

### Inferences
- In Linux amd64 Docker CI, open the real prefixed URL with a clean browser profile. Acknowledge the beta dialog. Verify 3D Field appears. Check the asset index, GLBs, workers and WASM responses. Reject missing resources and HTML login responses masquerading as assets. [Entry][entry] · [Loader][loader] · [Renderer][renderer]
- Start with the robot stopped. Start and restart a Docker sim. Verify both NT4.1 sockets, timing, schema discovery and recovery. Check that no direct browser port requests occur. Confirm unauthenticated access fails. [Client][nt] · [Decoder][source]
- Publish known poses at the origin and one meter along positive X. Rotate 90 degrees. Check position, heading, camera motion and component movement. Replay the same sequence from WPILOG. Compare a screenshot with the expected coordinate convention. [3D guide][field] · [Coordinates][coords]
- Test a managed Chromebook or equivalent client separately. Record first render time, frame rate and memory in standard and low-power modes. Repeat with WebGL disabled. [Renderer][renderer]

### Gaps
- These are proposed acceptance checks. No runtime result or performance threshold is claimed.

[release]: https://github.com/Mechanical-Advantage/AdvantageScope/releases/tag/v27.0.0-beta-1
[tabs]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/shared/TabType.ts#L32-L49
[guide]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/more-features/advantagescope-lite.md
[bundle]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/bundleLiteAssets.mjs
[ci]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/.github/workflows/build.yml#L126-L249
[pkg]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/package.json
[server]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/lite/lite_server.py
[entry]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/lite/static/index.html
[main]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/main/lite/main.ts
[loader]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/main/lite/assetLoader.ts
[hub]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/hub.ts
[prefs]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/shared/Preferences.ts
[nt]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/dataSources/nt4/NT4.ts
[probe]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/dataSources/nt4/NT4.ts#L177-L196
[open]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/dataSources/nt4/NT4.ts#L472-L531
[socket]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/dataSources/nt4/NT4.ts#L678-L695
[source]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/hub/dataSources/nt4/NT4Source.ts
[field]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/tab-reference/3d-field/index.md
[coords]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/more-features/coordinate-systems.md
[custom]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/more-features/custom-assets/index.md
[license]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/LICENSE
[renderer]: https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/shared/renderers/Field3dRendererImpl.ts
[three]: https://github.com/mrdoob/three.js/blob/r168/src/renderers/WebGLRenderer.js
