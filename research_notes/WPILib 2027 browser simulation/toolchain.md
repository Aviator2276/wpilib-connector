# WPILib 2027 beta toolchain for Linux amd64 browser simulation

## What is published as of December 22, 2026?

### Takeaway
Pin WPILib and GradleRIO `2027.1-1.0-beta` separately from VSIX `2027.1.1-beta-1`. The [December 19 release](https://github.com/wpilibsuite/allwpilib/releases/tag/v2027.1-1.0-beta), [installer pins](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/versions.gradle) and [Maven metadata](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/wpilibj/wpilibj-java/maven-metadata.xml) agree.

### Cited Findings
- Beta 1 follows Alpha 8. The official [Linux x64 installer](https://packages.wpilib.org/installer/v2027.1-1.0-beta/WPILib_Linux-x64-2027.1-1.0-beta.tar.gz) is listed at 2.7 GB. The [source commit](https://github.com/wpilibsuite/allwpilib/tree/3a04a9104501d41c2ea4faf74c307eb6f95d2d0f) is available as a [source archive](https://codeload.github.com/wpilibsuite/allwpilib/tar.gz/3a04a9104501d41c2ea4faf74c307eb6f95d2d0f). [Releases](https://github.com/wpilibsuite/allwpilib/releases)
- Resolve plugin `org.wpilib.GradleRIO` via the Gradle Plugin Portal. Both [marker POM](https://plugins.gradle.org/m2/org/wpilib/GradleRIO/org.wpilib.GradleRIO.gradle.plugin/2027.1-1.0-beta/org.wpilib.GradleRIO.gradle.plugin-2027.1-1.0-beta.pom) and [implementation POM](https://plugins.gradle.org/m2/org/wpilib/GradleRIO/2027.1-1.0-beta/GradleRIO-2027.1-1.0-beta.pom) returned HTTP 200. The [equivalent FRC Maven implementation URL](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/GradleRIO/2027.1-1.0-beta/GradleRIO-2027.1-1.0-beta.pom) returned 404. [GradleRIO pins native-utils 2027.16.4](https://github.com/wpilibsuite/GradleRIO/blob/v2027.1-1.0-beta/build.gradle).
- FRC Maven library paths now use `org/wpilib`. Compare [old metadata](https://frcmaven.wpi.edu/artifactory/api/download/release/edu/wpi/first/wpilibj/wpilibj-java/maven-metadata.xml) with [new metadata](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/wpilibj/wpilibj-java/maven-metadata.xml). I downloaded the following archives and calculated SHA-256 over the response bytes. Native ZIPs contain shared libraries under `linux/x86-64/shared/`.

| Verified download | SHA-256 |
|---|---|
| [wpilibj-java JAR](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/wpilibj/wpilibj-java/2027.1-1.0-beta/wpilibj-java-2027.1-1.0-beta.jar) | `48f18d22f1cd87a0b884b651a026fce8e0b4eccd8dbe6238944d625acb10cb93` |
| [HAL headers](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/hal/hal-cpp/2027.1-1.0-beta/hal-cpp-2027.1-1.0-beta-headers.zip) | `685045e349de94f9aedfe1981712b619396558dd95e4fce737d9739ec2209b33` |
| [HAL shared libraries](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/hal/hal-cpp/2027.1-1.0-beta/hal-cpp-2027.1-1.0-beta-linuxx86-64.zip) | `97034e04881497fe7065ca6cd1cbc8738528a44e612595a69b09e76362ad5fd5` |
| [wpiutil headers](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/wpiutil/wpiutil-cpp/2027.1-1.0-beta/wpiutil-cpp-2027.1-1.0-beta-headers.zip) | `313a9ba2cb39b33fd35c5cbd11fa31c803247460a0174a651aa7ce1193b7b967` |
| [wpiutil shared libraries](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/wpiutil/wpiutil-cpp/2027.1-1.0-beta/wpiutil-cpp-2027.1-1.0-beta-linuxx86-64.zip) | `5885546ebea5c7c91356abad38fa1a9bdf736c210a071ed0ca51a5a53c225751` |
| [HALSim WebSocket server](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/halsim/halsim_ws_server/2027.1-1.0-beta/halsim_ws_server-2027.1-1.0-beta-linuxx86-64.zip) | `092946de01e4f9496abdf9f96a2b9d2419dc38a5d31e9419bbfeafb090df3ebc` |
| [HALSim desktop GUI](https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/halsim/halsim_gui/2027.1-1.0-beta/halsim_gui-2027.1-1.0-beta-linuxx86-64.zip) | `616ba6b5ddb1b8ed013b9de6d0e5a2b3b74aebd2e810190e91722986ad4a5666` |

### Inferences
- Keep a separate 2027 image and dependency cache. Pin the source commit, Gradle plugin, Maven version, VSIX and checksums together. Avoid sorting tags to infer versions. For each update, compare the installer manifest with the distributed VSIX and recheck Maven availability.

### Gaps
- The installer archive itself was not downloaded. Archive inspection does not verify runtime compatibility. No builds or robot simulations were run.

## Which build tools, extensions and launch conventions apply?

### Takeaway
Target Ubuntu 26.04 amd64, Java 25 and Gradle 9.4.1. The beta changes the external simulation task and JSON filename. [Release requirements](https://github.com/wpilibsuite/allwpilib/releases/tag/v2027.1-1.0-beta), [installer manifest](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/versions.gradle), [Java task definitions](https://github.com/wpilibsuite/GradleRIO/blob/v2027.1-1.0-beta/src/main/java/org/wpilib/gradlerio/wpi/java/WPIJavaExtension.java)

### Cited Findings
- The [installer JDK script](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/jdk.gradle) selects [Temurin HotSpot 25.0.5.1+2 Linux x64](https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jdk_x64_linux_hotspot_25.0.5.1_2.tar.gz). [Published SHA-256](https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jdk_x64_linux_hotspot_25.0.5.1_2.tar.gz): `760f91b22c3efc9bd1b64ff950598231be82928cc807e30691a0e7a2995a62c0`.
- The [allwpilib wrapper](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/gradle/wrapper/gradle-wrapper.properties) and [VSIX project template](https://github.com/wpilibsuite/vscode-wpilib/releases/download/v2027.1.1-beta-1/vscode-wpilib-2027.1.1-beta-1.vsix) select [Gradle 9.4.1 bin](https://services.gradle.org/distributions/gradle-9.4.1-bin.zip). [Published SHA-256](https://services.gradle.org/distributions/gradle-9.4.1-bin.zip.sha256): `2ab2958f2a1e51120c326cad6f385153bb11ee93b3c216c5fccebfdfbb7ec6cb`. The template caches under `permwrapper/dists`.
- [2027 docs](https://docs.wpilib.org/en/latest/docs/yearly-overview/yearly-changelog.html) specify C++23 and GCC 14.x for Linux C++ simulation. The [installer](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/versions.gradle) lists GCC 14.3.0, toolchain tag `v2027-6`, OpenCV `2027-4.13.0-4`, AdvantageScope `v27.0.0-beta-1`, Elastic `v2027.0.0-beta1`.
- The downloaded [WPILib VSIX](https://github.com/wpilibsuite/vscode-wpilib/releases/download/v2027.1.1-beta-1/vscode-wpilib-2027.1.1-beta-1.vsix) declares `wpilibsuite.vscode-wpilib`, engine `^1.125.0`. Its SHA-256 matches [GitHub](https://api.github.com/repos/wpilibsuite/vscode-wpilib/releases/tags/v2027.1.1-beta-1): `af4ce0bb1f6999323390034d45d356bf10de3746a00194c81a922977b664da7a`.
- The [installer pins](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/versions.gradle) and [download script](https://github.com/wpilibsuite/WPILibInstaller-Avalonia/blob/v2027.1-1.0-beta/scripts/vscode.gradle) specify VS Code 1.151.1, [Red Hat Java 1.57.0 build 1110](https://github.com/redhat-developer/vscode-java/releases/download/v1.57.0/vscode-java-1.57.0-1110.vsix), [Java Debug 0.60.0](https://open-vsx.org/api/vscjava/vscode-java-debug/0.60.0/file/vscjava.vscode-java-debug-0.60.0.vsix), [Java Dependency 0.27.7](https://open-vsx.org/api/vscjava/vscode-java-dependency/0.27.7/file/vscjava.vscode-java-dependency-0.27.7.vsix) and C++ Tools 1.35.6.
- In the [VSIX](https://github.com/wpilibsuite/vscode-wpilib/releases/download/v2027.1.1-beta-1/vscode-wpilib-2027.1.1-beta-1.vsix), `extension/resources/gradle/version.txt` contains `2027.1-1.0-beta`. `shared/settings.gradle` searches `$XDG_DATA_HOME/wpilib/2027/maven` (default `~/.local/share/wpilib/2027/maven`), Maven Local and Plugin Portal. `java/build.gradle` uses the application plugin, `application.mainClass`, `wpi.java.configureApplication(application)`, Java 25, Systemcore targets and a default-enabled desktop GUI.
- [GradleRIO Java source](https://github.com/wpilibsuite/GradleRIO/blob/v2027.1-1.0-beta/src/main/java/org/wpilib/gradlerio/wpi/java/WPIJavaExtension.java) registers `simulateExternalJava` writing `build/sim/java.json`, retains `build/jni/release`, adds `--enable-native-access=ALL-UNNAMED` and directs `simulateJava` users to `run`. [SimulationExtension](https://github.com/wpilibsuite/GradleRIO/blob/v2027.1-1.0-beta/src/main/java/org/wpilib/gradlerio/wpi/simulation/SimulationExtension.java) retains `addDep(name, groupId, artifactId)` with WPILib's version and `addWebsocketsServer()` using `org.wpilib.halsim:halsim_ws_server`.

### Inferences
- Recreate the seed from the beta template. Update JVM paths, editor settings, Gradle plugin matching, simulation launch and offline cache checks together. In Docker, run `simulateExternalJava --offline`, inspect `java.json` and extracted libraries, then smoke-test `run` with a bounded lifetime. Require the bridge and WebSocket server with desktop GUI disabled.
- Check the embedded VS Code API version in code-server before installing the VSIX. Verify Java import, debugging and simulation in a fresh workspace and with an existing home directory.

### Gaps
- Companion extension URLs follow the installer script. Their downloads and code-server compatibility were not tested. No Emscripten version was established by these desktop sources.

## What should migrate, and when can vendors follow?

### Takeaway
Start with a vendor-free fixture. The [official matrix snapshot](https://github.com/wpilibsuite/SystemcoreTesting/blob/cfdf6044e9cbac5fc7ecf3f3e2d987e09d68bf53/README.md#third-party-library-compatibility-by-wpilib-version) lists no compatible Phoenix 6, REVLib, PathPlannerLib or PhotonLib for `2027.1-1.x`.

### Cited Findings
- The [beta release](https://github.com/wpilibsuite/allwpilib/releases/tag/v2027.1-1.0-beta) rejects Alpha 8 vendordeps. `2027.1` denotes Systemcore image compatibility. `1.0` denotes breaking major and nonbreaking minor. Vendors should remain compatible across `2027.1-1.yy`. Hardware testing calls for Systemcore image and FIRST Driver Station `2027.1.0-beta`. NI Driver Station support ended.
- The [matrix](https://github.com/wpilibsuite/SystemcoreTesting/blob/cfdf6044e9cbac5fc7ecf3f3e2d987e09d68bf53/README.md#third-party-library-compatibility-by-wpilib-version) also marks ReduxLib, ChoreoLib, AdvantageKit, ThriftyLib, YAMS, YAGSL and Grapple unavailable. It lists Lumyn Labs `v2027.1.0-beta-1` and LimelightLib2 as included in WPILib.
- [Import guidance](https://docs.wpilib.org/en/latest/docs/software/vscode-overview/importing-last-years-robot-code.html) requires a new directory, regenerated Gradle files, reapplying custom build changes and reimporting vendor libraries. The wizard attempts package rewrites. Its menu example still mentions 2025. The [beta notes](https://github.com/wpilibsuite/allwpilib/releases/tag/v2027.1-1.0-beta) explicitly include 2026 and 2027 Alpha projects. Alpha 6 or earlier requires `Robot.class` to `Robot::new` in `Main`.
- [2027 changelog](https://docs.wpilib.org/en/latest/docs/yearly-overview/yearly-changelog.html): Java moves to `org.wpilib`, C++ to `wpi::`. Move `robotInit()` logic into the constructor. Mode callbacks change from Init/Exit to Start/End. Test becomes Utility. Raw timestamps use nanoseconds, while NT wire and log files retain microseconds. NT3 is removed. Field origin moves to center with +X toward blue. CameraServer and AprilTag become vendordeps. Review [Telemetry](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/telemetry/doc/telemetry.md#migration-from-wpilib-2026) and [Tunables](https://github.com/wpilibsuite/allwpilib/blob/v2027.1-1.0-beta/tunables/doc/tunables.md#migration-from-wpilib-2026) for SmartDashboard, Sendable and chooser migration.

### Inferences
- Preserve 2026 workspaces for existing vendor projects. Recheck the [live matrix](https://github.com/wpilibsuite/SystemcoreTesting#third-party-library-compatibility-by-wpilib-version) and vendor JSON on each update. Require Linux x86-64 desktop natives where applicable, offline resolution and a Docker simulation smoke test before enabling each vendor. Test camera support separately.

### Gaps
- The matrix records WPILib's reported compatibility at one commit. Independent vendor previews could appear earlier. No vendor runtime or camera stack was verified.
