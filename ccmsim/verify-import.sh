#!/usr/bin/env bash
set -euo pipefail
src=$(cd "$(dirname "$0")" && pwd)
out=${1:?supply the Maven distribution directory}
(cd "$out" && sha256sum -c SHA256SUMS)
project=$(mktemp -d)
trap 'rm -rf "$project"' EXIT
cd "$project"
seed=/opt/wpilib-seed/project
cp -R "$seed"/{gradle,gradlew,build.gradle,settings.gradle,.wpilib} .
cp -R "$src/import-test/src" .
cp -R "$out" ccmsim
echo "apply from: 'ccmsim/ccmsim.gradle'" >> build.gradle
WPILIB_WEBSIM=0 ./gradlew --offline --no-watch-fs test
grep 'PWM ' build/test-results/test/TEST-frc.robot.ImportTest.xml
