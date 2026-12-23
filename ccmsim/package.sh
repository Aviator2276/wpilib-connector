#!/usr/bin/env bash
# Run in the Java 25 image. The output is portable and contains no project paths.
set -euo pipefail
cd "$(dirname "$0")"
out=${1:?supply an absolute distribution directory}
version=0.1.0-dev.1
base="$out/maven/org/chargingcourses/ccmsim/$version/ccmsim-$version"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$(dirname "$base")"
javac --release 25 -d "$work/classes" src/org/chargingcourses/ccmsim/*.java
jar --create --date=2026-12-23T00:00:00Z --file "$base.jar" -C "$work/classes" .
cat > "$base.pom" <<EOF
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>org.chargingcourses</groupId>
  <artifactId>ccmsim</artifactId>
  <version>$version</version>
</project>
EOF
cat > "$out/ccmsim.json" <<EOF
{
  "fileName": "ccmsim.json", "name": "ccmsim", "version": "$version",
  "wpilibVersion": "2027.1-1", "uuid": "257dc2bc-b12a-4a96-ad28-bd3d311791ab",
  "mavenUrls": [], "jsonUrl": "",
  "javaDependencies": [{"groupId":"org.chargingcourses","artifactId":"ccmsim","version":"$version"}],
  "jniDependencies": [], "cppDependencies": []
}
EOF
cat > "$out/ccmsim.gradle" <<EOF
if (!plugins.hasPlugin('org.wpilib.GradleRIO') ||
    wpi.versions.wpilibVersion.get() != '2027.1-1.0-beta') {
    throw new GradleException('ccmsim: use the tested GradleRIO 2027.1-1.0-beta project')
}
repositories { maven { url = uri('ccmsim/maven') } }
dependencies { implementation 'org.chargingcourses:ccmsim:$version' }
EOF
cd "$out"
sha256sum ccmsim.gradle ccmsim.json maven/org/chargingcourses/ccmsim/*/*.{jar,pom} > SHA256SUMS
