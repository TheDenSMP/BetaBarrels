#!/usr/bin/env bash
# Moves every barrel in a COPY of a BetaBarrels server over to DenBarrels and compares each one with
# the old data, then starts the server a second time to check they are still the same.
#   scripts/verify-migration.sh <copy> <RedLib.jar>
# <copy> needs world/ (level.dat, datapacks and the region, entities and poi files holding barrels)
# and plugins/BetaBarrels/barrels.db. It is not changed. Needs java 25, curl, jq and
# `./gradlew shadowJar verifyJar` (or the CI artifact). Prints the differences and the barrels that are gone; exits 0 if none differ.
set -uo pipefail

[[ $# == 2 && -d $1/world && -f $1/plugins/BetaBarrels/barrels.db && -f $2 ]] ||
  { echo "usage: $0 <copy of server> <RedLib.jar>"; exit 2; }
copy=$(cd "$1" && pwd)
redlib=$(cd "$(dirname "$2")" && pwd)/$(basename "$2")
cd "$(dirname "$0")/.."
: "${MC_VERSION:=26.3}"
run=${RUN_DIR:-build/verify}
rm -rf "$run/world" "$run/plugins"
mkdir -p "$run/plugins/BetaBarrels"
cp -R "$copy/world" "$run/world"
rm -f "$run/world/session.lock"
cp "$copy"/plugins/BetaBarrels/barrels.db* "$run/plugins/BetaBarrels/"
cp build/libs/DenBarrels.jar build/libs/DenBarrelsVerify.jar "$redlib" "$run/plugins/" || exit 1

[[ -f "$run/paper.jar" ]] || curl -sfL --retry 3 -A denbarrels-verify -o "$run/paper.jar" "$(curl -sf --retry 3 -A denbarrels-verify \
  "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/latest" | jq -r '.downloads["server:default"].url')" ||
  { echo "FAIL: no Paper"; exit 1; }
echo "eula=true" > "$run/eula.txt" # accepts the Minecraft EULA for the throwaway test server
cat > "$run/server.properties" <<PROPS
server-ip=127.0.0.1
server-port=${PORT:-25598}
white-list=true
view-distance=2
simulation-distance=2
PROPS

failed=0
for pass in first second; do
  (cd "$run" && java -Xmx2G -jar paper.jar nogui < /dev/null > "$pass.log" 2>&1)
  echo "== $pass start"
  grep -E 'DIFFERENT|GONE |VERIFY DONE|Could not|No barrel at|has [0-9]+ filled' "$run/$pass.log" | sed 's/^.*\(INFO\|WARN\|ERROR\)\]: //'
  grep -qE 'VERIFY DONE: [0-9]+ barrels match, 0 differ,' "$run/$pass.log" || failed=1
done
echo "Full logs: $PWD/$run"
exit "$failed"
