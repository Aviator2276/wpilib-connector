# WPILib 2027 beta physics and browser AdvantageScope

## Which KitBot and game assets can we use?

### Takeaway

Use 2027 software with a clearly labeled 2026 practice scene. FIRST schedules the BIOCORE reveal for [January 9, 2027](https://www.firstinspires.org/programs/frc/game-and-season).

### Cited Findings

- As of December 22, 2026, FIRST lists 2026 KitBot CAD, STEP, drawings and Java code. Its 2027 shopping list links printable spacers. [KitBot resources](https://www.firstinspires.org/resources/library/frc/kitbot) and [2027 shopping list](https://firstinspires.org/community-blog/2026-kitbot-shopping-list-for-2027).
- AdvantageScope `v27.0.0-beta-1` bundles a generic FRC KitBot GLB. Its `components` list is empty. The bundled FRC evergreen field is 2D. [Bundled assets](https://github.com/Mechanical-Advantage/AdvantageScope/tree/v27.0.0-beta-1/bundledAssets) and [KitBot configuration](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/bundledAssets/Robot_FRCKitBot/config.json).
- The [default-assets-v2 release inventory](https://github.com/Mechanical-Advantage/AdvantageScopeAssets/releases/expanded_assets/default-assets-v2) lists [Robot_2026FRCKitBotV2.zip](https://github.com/Mechanical-Advantage/AdvantageScopeAssets/releases/download/default-assets-v2/Robot_2026FRCKitBotV2.zip) and [Field3d_2026FRCFieldV2.zip](https://github.com/Mechanical-Advantage/AdvantageScopeAssets/releases/download/default-assets-v2/Field3d_2026FRCFieldV2.zip). It includes SHA-256 digests. The 2026-2027 field entry is FTC.
- The 3D tab displays robot-supplied game piece poses. The field configuration declares `gamePieces`, indexed `model_INDEX.glb` meshes and staged objects to hide. [3D field guide](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/tab-reference/3d-field/index.md#game-piece-objects) and [asset specification](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/more-features/custom-assets/index.md).

### Inferences

- Pin both archives and verify their digests. Inspect the field manifest for Fuel and its matching mesh. Require a browser render with one moving piece before promising support. Use a pose marker if the mesh is missing.
- Keep season geometry and rules separate from the simulator. Revisit the official CAD, game manual and viewer assets after kickoff.

### Gaps

- I found no verified 2027 FRC field, piece, complete KitBot model or season Java program. I verified archive listings only. Mesh contents, redistribution rights and browser delivery remain open.

## Which Java helpers and libraries fit the beta?

### Takeaway

Run physics in the Java robot process. Use WPILib’s [beta drivetrain model](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibj/src/main/java/org/wpilib/simulation/DifferentialDrivetrainSim.java) and publish poses to AdvantageScope. Leave MapleSim out of the initial build.

### Cited Findings

- `DifferentialDrivetrainSim.createKitbotSim` accepts motor, gearing, wheel size and measurement noise. It assumes 60 lb and a 26 inch track width. An overload accepts moment of inertia. `setPose` zeros wheel positions but leaves velocities intact. [WPILib beta source](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibj/src/main/java/org/wpilib/simulation/DifferentialDrivetrainSim.java).
- The beta example calls `simulationPeriodic()` once per robot loop. It applies throttle times battery voltage, steps 20 ms, writes both encoder distances and rates, and sets IMU yaw in radians. Odometry runs separately. [Robot](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibjExamples/src/main/java/org/wpilib/examples/simpledifferentialdrivesimulation/Robot.java) and [Drivetrain](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibjExamples/src/main/java/org/wpilib/examples/simpledifferentialdrivesimulation/Drivetrain.java).
- Beta Java includes `DCMotorSim`, `FlywheelSim`, `SingleJointedArmSim` and `BatterySim`. [Simulation package](https://github.com/wpilibsuite/allwpilib/tree/v2027.1-1.0-beta/wpilibj/src/main/java/org/wpilib/simulation).
- MapleSim `0.4.0-beta` declares `frcYear: 2026` and dyn4j `5.0.2`. Its REBUILT arena handles field and flying Fuel. It imports `edu.wpi.first` types. The WPILib beta example uses `org.wpilib`. [Vendor manifest](https://github.com/Shenzhen-Robotics-Alliance/maple-sim/blob/v0.4.0-beta/docs/vendordep/maple-sim.json), [arena](https://github.com/Shenzhen-Robotics-Alliance/maple-sim/blob/v0.4.0-beta/project/src/main/java/org/ironmaple/simulation/seasonspecific/rebuilt2026/Arena2026Rebuilt.java) and [beta imports](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibjExamples/src/main/java/org/wpilib/examples/simpledifferentialdrivesimulation/Drivetrain.java).
- AdvantageScope shows `Telemetry.log` with `Pose3d` and `Pose3d[]`. It accepts structured geometry. FRC 2027 defaults to field center with +X toward blue. [Telemetry examples](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/tab-reference/3d-field/index.md) and [coordinate systems](https://github.com/Mechanical-Advantage/AdvantageScope/blob/v27.0.0-beta-1/docs/docs/more-features/coordinate-systems.md).

### Inferences

- Offer an opt-in Java example. Require explicit actuator mapping, inversion, sensor units and mechanism geometry. Use measured drivetrain parameters when available. Give each sensor one simulation writer.
- Publish separate ground truth, estimated pose and field-relative piece poses through NT4. Send an empty typed array when the last piece disappears. Explicitly select Center/Red on the older field or convert once at publication.
- Start with a deterministic piece model. Gate pickup on intake power, overlap and capacity. Attach held pieces to the robot transform. Add chassis velocity to launch velocity. Integrate gravity and detect ground or target crossings. Feed possession back to a simulated sensor. Describe collision and scoring approximations.

### Gaps

- No compatible MapleSim 2027 release was verified. Changing the manifest year alone would leave incompatible imports. Full contact physics, automatic simulation of arbitrary projects and calibrated scoring remain outside this proposal.

## What evidence would establish a working project?

### Takeaway

Use separate physics, live telemetry and browser checks in Linux amd64 Docker. The following checks are proposed.

### Cited Findings

- WPILib’s [beta JUnit tests](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/wpilibj/src/test/java/org/wpilib/simulation/DifferentialDrivetrainSimTest.java) cover convergence, current and model stability with 20 ms steps.
- The connector documents a missing 2027 GUI patch set and an SDL3 migration. [Project architecture](https://github.com/Aviator2276/wpilib-connector/blob/41a5ef048b56f4c08c8b891991a8d90d89331d1d/docs/ARCHITECTURE.md#L181-L184).

### Inferences

1. Run fixed-step JUnit tests without noise. Check straight travel, equal and opposite wheel inputs, yaw sign, encoder units and odometry error. Test disable, pause and full reset from motion. Reset wheel velocity, sensors, odometry and pieces together.
2. Test missed pickup, capacity, release, flight time against an analytic trajectory, landing and one score per crossing. Check piece conservation and identical results on replay.
3. Run the beta robot headless. Subscribe over NT4 and verify schemas, finite values, empty arrays and reconnect. Repeat with the viewer closed. Compare state at equal simulation ticks.
4. Load the pinned assets in browser CI. Check field center, positive X, a quarter turn, pickup and release. Verify staged pieces disappear correctly. Capture screenshots and topic traces. Test the existing simulation GUI separately.

### Gaps

- This was source research only. The Docker daemon socket was unavailable. No build, simulation, archive inspection or browser test ran. Upstream test source establishes coverage only.
