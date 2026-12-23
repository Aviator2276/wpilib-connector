#!/usr/bin/env bash
# Exercise the packaged workspace as coder, with Chromium on the same loopback.
set -euo pipefail
image="${1:-websim:2027}"
name="websim-beta-$$"
root="$(cd "$(dirname "$0")/../.." && pwd)"
docker run -d --name "$name" --platform linux/amd64 "$image" sleep infinity >/dev/null
trap 'docker rm -f "$name" >/dev/null' EXIT
docker exec "$name" bash -ec '
  command -v ssh dig nc pip3 /opt/coder-tools/tar
  sudo -n -l /usr/sbin/ip route replace default via 172.30.0.2
  if sudo -n true 2>/dev/null; then exit 1; fi
  python -m venv /tmp/student
  /tmp/student/bin/python -m pip --version
  javac -version | grep "^javac 25"'
# Match Terraform's template markers literally.
# shellcheck disable=SC2016
sed -e 's/\$\${/${/g' -e 's/"\${PORT}"/"13300"/' -e 's/"\${AUTO_DISABLE}"/"true"/' \
    -e 's/"\${INJECT_GRADLE}"/"true"/' -e 's|"\${PROJECTS_DIR}"|"$HOME/projects"|' \
    "$root/registry/aviator2277/modules/wpilib-sim/run.sh" |
    docker exec -i "$name" bash -ec 'cat > /tmp/run.sh; bash /tmp/run.sh; bash /tmp/run.sh'
docker exec "$name" bash -ec '
  wpilib-practice
  if wpilib-practice 2>/dev/null; then exit 1; fi
  cd ~/projects/Practice
  ./gradlew --offline --no-watch-fs test simulateExternalJava
  test -s build/test-results/test/TEST-frc.robot.PracticeFieldTest.xml'
docker exec -d "$name" bash -ec 'cd ~/projects/Practice; ./gradlew --offline --no-watch-fs run >/tmp/robot.log 2>&1'
docker run --rm --network "container:$name" -v "$root/tests/e2e:/tests:ro" \
    -w /tmp mcr.microsoft.com/playwright:v1.56.1-noble bash -ec '
    npm install playwright@1.56.1
    cp /tests/beta.mjs /tests/lib.mjs .
    node beta.mjs' || { docker exec "$name" tail -40 /tmp/robot.log; exit 1; }
docker exec "$name" bash -ec '
  cd ~/projects/Practice
  test -s simgui-ds.json
  test -s simgui-window.json
  grep -q "robotJoysticks" simgui-ds.json
  grep -q "CONNECTED NT4 client.*AdvantageScopeLite" /tmp/robot.log
  grep -q "CONNECTED NT4 client.*websim" /tmp/robot.log'
