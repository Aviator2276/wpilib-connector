#!/bin/bash
set -euo pipefail
cd /opt/wpilib-websim
# shellcheck disable=SC1091
source ./2027.env
file="vscode-wpilib-$VSIX_VERSION.vsix"
curl -fsSL --retry 3 "https://github.com/wpilibsuite/vscode-wpilib/releases/download/v$VSIX_VERSION/$file" -o "$file"
echo "$VSIX_SHA256  $file" | sha256sum -c -
test "$(unzip -p "$file" extension/resources/gradle/version.txt)" = "$WPILIB_VERSION"
project=/opt/wpilib-seed/project
mkdir -p "$project/src/main/java/frc/robot"
unzip -q "$file" 'extension/resources/gradle/shared/*' 'extension/resources/gradle/java/*'
cp -R extension/resources/gradle/{shared,java}/. "$project/"
rm -rf extension
cd "$project"
chmod +x gradlew
sed -i "s/###GRADLERIOREPLACE###/$WPILIB_VERSION/g;s/###ROBOTCLASSREPLACE###/frc.robot.Robot/g" build.gradle
sed -i 's/"teamNumber": -1/"teamNumber": 0/' .wpilib/wpilib_preferences.json
