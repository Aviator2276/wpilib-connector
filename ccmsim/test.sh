#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
out=${1:?supply the Maven distribution directory}
diff SHA256SUMS "$out/SHA256SUMS"
(cd "$out" && sha256sum -c SHA256SUMS)
cp=$(echo "$out"/maven/org/chargingcourses/ccmsim/*/*.jar)
javac -cp "$cp" -d "$work" test/*.java
java -ea -cp "$cp:$work" ModelTest
java -ea -cp "$cp:$work" org.chargingcourses.ccmsim.FieldTest
