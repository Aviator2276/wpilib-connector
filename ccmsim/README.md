# ccmsim 0.3.0-dev.1

`org.chargingcourses:ccmsim:0.3.0-dev.1` is a workspace-local Java 25 library.
It models a differential drive, a shared intake/launcher roller, a feeder and Fuel.
The [handoff](../docs/ccmsim.md) describes the broader project.
This demo uses illustrative parameters. The instructor's Commands v3 conversion and physical calibration are pending.

## Run the exercise

In a workspace built from [Dockerfile.beta](../images/Dockerfile.beta):

```sh
wpilib-ccmsim
cd ~/projects/ccmsim
./gradlew --offline test
./gradlew --offline run
```

The copy command accepts an alternate directory and refuses an existing one.
Existing copies keep their original robot code and dependency. To try this version, use `wpilib-ccmsim ~/projects/FieldPractice` and run Gradle there.
`wpilib-practice` still creates the earlier example. Both projects use the same ports. Run one at a time.

1. Open **WPILib Simulator** and review the AdvantageScope beta notice.
2. Choose **Autonomous**, then **Enable**. The robot drives forward, collects the center piece, spins up and feeds it.
3. Select **Disable**. Drag **Keyboard 0** onto the **Joystick[0]** label. Press **C + V** together while disabled to reset pose, pieces and scores.
4. Choose **Teleoperated**, then **Enable**. Use **W/S** to drive and **A/D** to turn.
5. Drive slowly through Fuel while holding **Z**. Watch the hopper count increase to six.
6. Hold **X** to prepare. Keep holding X and hold **C** to feed pieces in order. **V** ejects instead.
7. Choose **Disable** before changing devices. A gamepad uses axes 1 and 0, then raw button indices 0 through 3 in Z/X/C/V order.

With the robot **disabled**, tap **Z** to add up to 12 pieces or **X** to fill to 600 total.
New pieces go in front of the robot first, then into open midfield positions. The total includes stored and airborne Fuel.
Press **C + V** to restore the 12-piece exercise. Release mechanism keys before using them for field setup.
For a custom project, `sim.addFuel(count)` returns the number placed. The next simulation tick includes them in the snapshot.

In [Robot.java](consumer/src/main/java/frc/robot/Robot.java), change the feeder line to `set(feeder, 0);`.
Repeat the same inputs. The roller still reaches speed, but the piece stays inside.
Restore the line before running the passing tests.

## Build and verify from the repository root

```sh
docker build --platform linux/amd64 -f ccmsim/Dockerfile --output type=local,dest=build/ccmsim .
docker build --platform linux/amd64 -f images/Dockerfile.beta -t wpilib-workspace:ccmsim .
docker run --rm --platform linux/amd64 --network none \
  -v "$PWD/build/ccmsim:/dist:ro" wpilib-workspace:ccmsim bash /opt/ccmsim/test.sh /dist
docker run --rm --platform linux/amd64 --network none \
  -v "$PWD/build/ccmsim:/dist:ro" wpilib-workspace:ccmsim bash /opt/ccmsim/verify-import.sh /dist
docker run --rm --platform linux/amd64 wpilib-workspace:ccmsim bash /opt/ccmsim/verify-commands.sh
bash tests/ci/beta.sh wpilib-workspace:ccmsim
```

The first build needs only the Java toolchain and this repository. It runs the model tests without networking.
The second builds the workspace, caches GradleRIO dependencies and embeds the same Maven distribution.
The import check uses a clean project from the extension template and copies the distribution into that project.
The optional Commands v3 check downloads one checksum-pinned WPILib JAR for a scheduler probe.
The final command runs both workspace projects in separate containers. Append `ccmsim` to exercise only the new project.
Playwright installation requires network access. Robot builds run Gradle offline.

### Import into a compatible Java project

Copy **all of `build/ccmsim/`** to `ccmsim/` beside the project's `build.gradle`.
Compare the distribution's `SHA256SUMS` with [the reviewed manifest](SHA256SUMS).
From the project root, verify the files:

```sh
(cd ccmsim && sha256sum -c SHA256SUMS)
```

Add this line **after** the GradleRIO plugin and WPILib configuration:

```groovy
apply from: 'ccmsim/ccmsim.gradle'
```

The script registers a project-relative Maven repository and an `implementation` dependency.
It checks the WPILib version. The JAR has no transitive dependencies, JNI or static device initialization.
The WPILib project supplies its own normal desktop dependencies. It can run tests without a viewer, Coder or `ccm`.

Alternatively, copy `ccmsim/ccmsim.json` to `vendordeps/ccmsim.json`.
Replace the `apply from` line with `repositories { maven { url = uri('ccmsim/maven') } }`.
Keep the template's `implementation wpi.java.vendor.java()` declaration.
Use only one dependency path. The metadata follows the [2027.1-1 catalog](https://github.com/wpilibsuite/vendor-json-repo/tree/main/2027.1-1).
There is no public download URL. GradleRIO read the local JSON successfully. The graphical Dependency Manager remains untested.

For upgrades, stop the JVM, replace the distribution and optional JSON together, verify checksums and rerun the project tests.
To remove, delete the simulation hook, bindings, optional telemetry, Gradle declaration, optional JSON and project-local `ccmsim/` directory.
No global Gradle changes are required.

### Bind existing devices

Start with the [minimal import test](import-test/src/test/java/frc/robot/ImportTest.java) for side voltage and encoder feedback.
The full example separates [device wiring](consumer/src/main/java/frc/robot/Bindings.java) from [telemetry](consumer/src/main/java/frc/robot/Viewer.java).
These classes belong to the example project. Write equivalent bindings for your platform and channel map.

```java
// In simulationStart(), using existing output adapters and feedback handles:
sim = new Session(Session.Profile.demo(), Map.of(
    Session.Role.LEFT, leftMotor, Session.Role.RIGHT, rightMotor,
    Session.Role.ROLLER, sharedMotor, Session.Role.FEEDER, feederMotor),
    RobotBase::isEnabled, RobotController::getBatteryVoltage, feedback);

// In simulationPeriodic(), once after the scheduler or robot control loop:
var snapshot = sim.step(++tick, 0.020);
```

`tick` starts at zero. Supply a consecutive tick ID and seconds in `(0, 0.1]`.
Bind each `Session.Motor` to a measured output supplier. Use `Unit.DUTY` in `[-1,1]` or `Unit.VOLTS`.
For example, `new Session.Motor("PWM:local:0", Session.Unit.DUTY, 1, readLeftDuty)`.
The sign converts the electrical direction to the positive mechanical direction exactly once.
Use zero effort for neutral. The model coasts toward rest.
Channels use `family:bus:port`. Use canonical names and check for partially overlapping encoder pairs in project wiring.

Create and step the session on the robot simulation thread. A step reads all outputs before calling feedback writers.
`snapshot()` returns immutable state. Close the session and any publishers during teardown.
The project owns the original hardware handles. Never construct a second controller for an existing port.
Call `sim.reset()` only while disabled. Reset the project tick to zero and cancel or re-arm commands separately.
The simulation clock advances independently of viewer connections. A reset restores the profile and clears faults.

## Demo profile and limits

All values below describe the local demo revision `0.3.0-dev.1`.
The welded field uses the bundled field dimensions, WPILib tag locations and [2026 geometry references](https://github.com/Mechanical-Advantage/RobotCode2026Public/blob/main/src/main/java/org/littletonrobotics/frc2026/FieldConstants.java).
The drive response, roller behavior and PWM assignments are illustrative. None are KitBot measurements.

| Role | Mapping and units |
| --- | --- |
| Left, right | PWM 0, 1. One effective output per side. 1500 µs neutral, 1000/2000 µs full reverse/forward. Disabled pulse zero means neutral. |
| Drive | 0.60 m track, 0.35 m/s per volt, 0.15 s response. Exact first-order wheel integration and midpoint heading. No individual followers, slip or motor current. |
| Shared roller | PWM 2. Negative collects. Positive prepares. Gain 10 rad/s/V, response 0.20 s, ready at 90 rad/s. |
| Feeder | PWM 3. Same gain and response. Positive feeds a ready roller. Negative ejects. Transfer requires active effort and at least 10 rad/s in the intended direction. |
| Encoders | DIO 4/5 and 6/7. Positive forward, meters and m/s, π × 0.1524 / 4096 m per pulse. Reset changes only the measurement origin. |
| Yaw | Flat onboard IMU, radians, positive counterclockwise. Origin at startup. |
| Test switch | DIO 8, active low after 0.10 m of left travel. Disconnection reports an empty optional and holds the last wire level. Test only. |
| Field | Center/Red, initial `(0,0,0)`, 12 practice pieces. Pickup radius 0.20 m centered 0.45 m ahead. |
| Release | 0.25 m ahead, 0.50 m high. At nominal speed, 2.6 m/s forward plus chassis motion and 6.2 m/s upward. Ejection uses 1.6 m/s forward. |

Construct `Session.Profile` to override geometry, start, preload, loose pieces, dynamics and release parameters.
The demo hopper has six slots. Collection takes 0.24 seconds per piece. Feed progress follows the feeder's shaft travel and reverses on cancellation.
After each release, the remaining pieces move toward the front of the queue.
The solver uses substeps of at most 5 ms. It models gravity, quadratic drag, ground bounce, rolling resistance and equal-mass Fuel impacts.
The rotated bumper rectangle stops or slides along walls, hubs, tower envelopes and trench supports. Ramps affect chassis height and pitch.
The demo assumes the robot clears the trench bar. The bar still deflects airborne Fuel.

The score strip counts each downward entry through a hub opening once the piece reaches the throat.
Both hubs remain active. Each scored piece returns toward midfield after passing through a simplified chute.
This exercise omits match timing, zone penalties, tower climbing, detailed contacts inside the hopper, hood adjustment and vision.
Contact shapes, bounce and friction are approximations. There are no stock possession or speed sensors.

### Diagnostics and checkpoint tests

`/Practice/Robot` is a `Pose3d`. `/Practice/Fuel` is a `Pose3d[]`, including held pieces.
The demo publishes every 20 ms. Actual display cadence depends on the viewer's rendering mode and hardware.
`/ccmsim/` includes seconds, enabled, wheel distances, yaw, roller speeds, requested and applied volts, transfer, piece states and fault times.
Requested volts represent the sampled device output before simulation limits. A controller may already have suppressed a student command.
Use snapshots for grading. Network and display updates may skip one-tick events.

The workspace splits the KitBot model into ten moving parts. Wheel angles follow encoder travel; roller angles follow speed at one-eighth scale to reduce aliasing.
For custom layouts, add `/Practice/Components` as a component source beneath the KitBot. The original two-source preset upgrades automatically.
In the **Rollers** mechanism tab, orange represents the shared roller and blue the feeder.
Bars extend left for negative speeds and right for positive speeds. Length increases with speed.
Existing viewer layouts take precedence. Add `NT:/ccmsim/Rollers` to a Mechanism tab manually if needed.

The [plain Java tests](test/ModelTest.java) replay the same drive, intake, prepare and feed sequence after reset.
The [WPILib tests](consumer/src/test/java/frc/robot/BindingsTest.java) also disable the feeder PWM while preserving the commands.

| Tick 100, 2.00 s | Feeder | Roller | First piece | x, z in meters |
| --- | ---: | ---: | --- | --- |
| Working | 12 V | 118.66 rad/s | LAUNCHED | 1.737, 1.003 |
| Broken | 0 V | 118.66 rad/s | HELD | 1.205, 0.230 |

Same-JVM deterministic replay checks exact snapshot equality. Encoder distance tolerances allow 0.2 mm and yaw allows 0.00001 rad.
Use `sim.fault(Session.Fault.JAM, true)` to block transfer. Pass `false` to clear it.
Other fixtures reverse the right side, remove feeder effort, reduce roller speed, freeze left feedback or disconnect the synthetic switch.
`freezeTarget` selects the frozen writer. The switch fixture owns disconnected-signal handling.

### Compatibility

| Component | Local evidence |
| --- | --- |
| Linux amd64, Apple silicon emulation | Docker, Java 25, Gradle 9.4.1, WPILib/GradleRIO `2027.1-1.0-beta`. Both Maven and local vendor JSON paths built offline. |
| TimedRobot and Commands v3 | TimedRobot demo and a separate OpModeRobot scheduler callback test. No instructor project dependency. |
| AdvantageScope Lite `v27.0.0-beta-1` | 2026 field, KitBot and Fuel. The pinned beta declares January 9, 2027 expiration. Recheck before rollout. |
| REV and CTRE | Unsupported. REV's `2027.0.0-alpha-9` targets `2027_alpha7`. The demo has no vendor JARs or simulated SPARK MAX follower behavior. |

Native amd64, managed Chromebooks, physical startup and live Coder remain unverified.

Before conversion integration, obtain the instructor's revision, bus IDs, output accessors, signs, follower topology, neutral behavior, sensor placement and zero conventions.
Confirm drivetrain and roller measurements, transfer directions, launch geometry, preload, controls and reset behavior.
Retest the same checkpoints against the approved project. No physical work or publication is authorized by this demo.
