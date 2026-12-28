# WPILib 2027 Java beta

The [version file](../wasm/seasons/2027.env) pins the [WPILib beta](https://github.com/wpilibsuite/allwpilib/releases/tag/v2027.1-1.0-beta),
[VS Code extension](https://github.com/wpilibsuite/vscode-wpilib/releases/tag/v2027.1.1-beta-1)
and [AdvantageScope Lite](https://github.com/Mechanical-Advantage/AdvantageScope/releases/tag/v27.0.0-beta-1).
The workspace uses OpenJDK 25 and the Gradle wrapper from the extension.
The 2026 image and its native bridge have their own build.
The beta image starts from Ubuntu 26.04. Compare its packages with your Coder
base image before switching a workspace that also runs other development tools.

## Build and test

From the repository root, run:

```sh
docker build --platform linux/amd64 -f images/Dockerfile.beta -t wpilib-workspace:beta-check .
bash tests/ci/beta.sh wpilib-workspace:beta-check
```

The image builds the upstream Sim GUI with SDL3 and Emscripten.
Field images are embedded in the beta WASM file.
The browser connects to the robot through NetworkTables and the stock HAL WebSocket server.
The daemon serves AdvantageScope at `scope/` under the same Coder app path.
It serves the packaged models and excludes the upstream host log and upload services.

Use a separate workspace for this image. Configure the template for Java 25 at
`/usr/lib/jvm/java-25-openjdk-amd64`. Use a code-server release with VS Code API 1.125.0 or later.
Use the module in `registry/aviator2277/modules/wpilib-sim` and keep access owner-only.
Give each workspace its own network namespace. The simulator uses fixed ports.
The template and existing workspaces require a separate rollout.

The `Java-Python-Developer-2027-Beta` staging template in `Custom-Coder-Templates`
pins code-server 4.151.0 and uses the image's `bsdtar` for installation.
The image allows `coder` to set the default route through `172.30.0.2` with sudo.
The template stops startup if that command fails.

After the beta job passes on a push to `main`, CI publishes the tested image to
`ghcr.io/aviator2276/wpilib-workspace` with tags `2027-beta` and `2027-beta-<commit SHA>`.
The weekly release check only proposes changes.

## Drive the practice robot

Run these commands in the beta workspace:

```sh
wpilib-practice
cd ~/projects/Practice
./gradlew run
```

`wpilib-practice` copies a Java project into a new directory. It stops if that directory exists.
Pass another path as the first argument to create a second copy.
Edit `src/main/java/frc/robot/Robot.java` to change the autonomous routine or controls.

1. Open **WPILib Simulator** in Coder. Review AdvantageScope's beta notice.
2. In **System Joysticks**, drag **Keyboard 0** onto **Joystick[0]**. A connected gamepad can also occupy this slot.
3. Select **Teleoperated**, then **Enable** in **Robot State**. Keep focus on the simulation canvas.
4. Use **W/S** to drive, **A/D** to turn, **Z** to collect and **X** to launch.
   The practice robot reads axes 1 and 0 and raw button indices 0 and 1.
5. Select **Disable** before changing inputs. Select **Autonomous**, then **Enable** to run the programmed routine.

See the [2027 Sim GUI instructions](https://docs.wpilib.org/en/2027/docs/software/wpilib-tools/robot-simulation/simulation-gui.html).

Click a pane name to hide or restore it. Drag the grip beside either name to a
workspace edge, or use the toolbar to tile side by side, stack or swap panes.
Drag the divider or focus it and press the arrow keys to resize. Double-click
the divider or press Enter to return to equal sizes.

Disable the robot before hiding the Sim GUI or changing tabs. Hiding keeps it
connected. The arrow beside either name splits the workspace into two standalone
tabs, reloading both tools. Reopen **WPILib Simulator** from Coder to tile again.

## Java formatting

The beta module sets **Charging Courses: Prettier Java** as the default Java formatter in code-server.
Use **Format Document** in a Java file. The workspace bundles [JHipster Prettier Java](https://github.com/jhipster/prettier-java) and Prettier.
Projects need no npm setup. Format-on-save preferences and other languages keep their existing settings.

## Practice field and other projects

For a device-driven exercise use `wpilib-ccmsim`, then run `./gradlew run` in
`~/projects/ccmsim`. This separate [ccmsim sample](../ccmsim/README.md) reads
PWM outputs. Hold Z to collect, X to spin up, then C while holding X to feed.
Use V to eject. With the robot disabled, press C and V together to reset the field and score.
While disabled, tap Z to add 12 Fuel or X to fill to 600. Reset restores the original 12.
The demo stores six pieces and feeds them in pickup order while you hold X and C.
Select Autonomous and Enable on a fresh field to watch the first shot score.
To keep an existing project intact, create a new copy with `wpilib-ccmsim ~/projects/FieldPractice`.

Both projects use the 2026 practice field, KitBot and Fuel models with the 2027 software.
The original `wpilib-practice` example still launches directly with X.
Only `wpilib-ccmsim` includes field contacts, hub scoring, returning Fuel and animated mechanisms.
Physics runs in the Java robot. The score counts both hubs throughout practice, independent of match phases.

The initial [3D Field](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/tab-reference/3d-field/index.md)
layout uses **Center/Red** coordinates and low-power rendering. Existing saved viewer preferences take precedence.

| NetworkTables topic | Type | Model |
| --- | --- | --- |
| `/Practice/Robot` | `Pose3d` | 2026 KitBot |
| `/Practice/Fuel` | `Pose3d[]` | Fuel |
| `/Practice/Components` | `Pose3d[]` | ccmsim wheel and roller transforms |
| `/Practice/Robot/Score` | `int[]` | +X and −X hub totals, hopper count, capacity, total Fuel, enabled flag |

Other Java projects can use `./gradlew run` from their own root with matching GradleRIO and desktop dependencies.
Use the [2027 migration guide](https://docs.wpilib.org/en/2027/docs/software/vscode-overview/importing-last-years-robot-code.html) for older projects.
Publish poses from your project or map existing pose topics in AdvantageScope.
Each drivetrain needs its own physics parameters and sensor connections.

## Limits and updates

The beta uses the Sim GUI's built-in controls. The official FIRST Driver Station is deferred.
The browser mirror covers driver inputs and selected DIO, PWM, analog and quadrature encoder values.
The Timing window operates on the browser HAL. It cannot pause or step the JVM.
The 2026 binary bridge, vendor matrix and native screenshot comparisons do not qualify the beta.

The [weekly workflow](../.github/workflows/beta-updates.yaml) checks releases each Monday at 09:17 UTC.
It verifies the VSIX's GradleRIO version and opens a draft PR when compatible pins change.
Review the build result in the PR. The workflow does not publish images or update running workspaces.
Enable GitHub Actions permission to create pull requests in the repository.
The [viewer beta](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/src/main/betaConfig.ts)
has a January 9, 2027 expiration date. Check for a replacement before deployment.

## Local verification

The Linux amd64 image ran under emulation on Apple silicon. The browser test
used headless Chromium with software WebGL and a proxy that strips the app prefix.
Two successive image tests passed. The final run verified:

- The workspace startup script ran twice. The copied Java project built and ran offline.
- The browser opened the HAL socket and both tools connected to NetworkTables.
- The 3D viewer downloaded the field, KitBot and Fuel meshes. The autonomous routine
  drove about 1.2 meters and moved the first piece past the two-meter mark.
- Keyboard input drove forward. A simulated gamepad drove backward.
  The GUI saved its joystick assignment and window layout.

AdvantageScope reconnected after a one-second NT4 timeout during startup.
Some robot ticks exceeded 20 ms under emulation. These runs establish functional
behavior only. Live Coder, code-server extension activation, physical controllers,
native amd64 performance, Chromebooks and third-party projects remain unverified.
