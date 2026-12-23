#!/usr/bin/env bash
# Optional online check for the pinned 2027 beta. Never packaged in the student project.
set -euo pipefail
src=$(cd "$(dirname "$0")" && pwd)
project=$(mktemp -d)
trap 'rm -rf "$project"' EXIT
cd "$project"
seed=/opt/wpilib-seed/project
cp -R "$seed"/{gradle,gradlew,build.gradle,settings.gradle,.wpilib} .
mkdir -p src/test/java/frc/robot
cp "$src/commands-test/CallbackTest.java" src/test/java/frc/robot/
cp -R /opt/ccmsim/dist ccmsim
version=2027.1-1.0-beta
curl -fsSL --retry 3 "https://frcmaven.wpi.edu/artifactory/api/download/release/org/wpilib/commandsv3-java/$version/commandsv3-java-$version.jar" -o commands.jar
echo "4b157264420b30c2c592147d0a9c461f7bad91621ef63099d06910aa08f1f8ff  commands.jar" | sha256sum -c -
cat >> build.gradle <<'EOF'
apply from: 'ccmsim/ccmsim.gradle'
dependencies { testImplementation files('commands.jar') }
EOF
WPILIB_WEBSIM=0 timeout 120 ./gradlew --offline --no-watch-fs test
