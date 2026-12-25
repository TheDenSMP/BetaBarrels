#!/usr/bin/env bash
# Boots Paper with DenBarrels and lets bots use barrels: scripts/bot-test/bot.js.
# Needs `./gradlew shadowJar`, `npm install` in scripts/bot-test, java 25, curl and jq.
set -uo pipefail

cd "$(dirname "$0")/.."
: "${MC_VERSION:=26.3}" # keep in step with smp-server/default.nix
run=build/bot-test
rm -rf "$run/world" "$run/plugins" "$run/console"
mkdir -p "$run/plugins"
cp build/libs/DenBarrels.jar "$run/plugins/"

agent="User-Agent: denbarrels-ci"
[[ -f "$run/paper.jar" ]] || curl -sfL --retry 3 -H "$agent" -o "$run/paper.jar" "$(curl -sf --retry 3 -H "$agent" \
  "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/latest" | jq -r '.downloads["server:default"].url')" ||
  { echo "FAIL: no Paper"; exit 1; }
# mineflayer is a few versions behind, so the server lets older clients in like the proxy does
for name in viaversion viabackwards; do
  curl -sfL --retry 3 -H "$agent" -o "$run/plugins/$name.jar" "$(curl -sf --retry 3 -H "$agent" \
    "https://api.modrinth.com/v2/project/$name/version?loaders=%5B%22paper%22%5D" |
    jq -r '.[0].files[] | select(.primary).url')" || { echo "FAIL: no $name"; exit 1; }
done

export PORT="${PORT:-25599}" SERVER_LOG="$PWD/$run/server.log" CONSOLE="$PWD/$run/console"
echo "eula=true" > "$run/eula.txt" # accepts the Minecraft EULA for the throwaway test server
cat > "$run/server.properties" <<PROPS
level-type=minecraft\:flat
generate-structures=false
difficulty=peaceful
view-distance=4
simulation-distance=4
spawn-protection=0
white-list=false
enforce-whitelist=false
online-mode=false
server-port=$PORT
PROPS

mkfifo "$CONSOLE"
exec 3<>"$CONSOLE"
(cd "$run" && exec java -Xmx2G -jar paper.jar nogui) <&3 >"$SERVER_LOG" 2>&1 &
server=$!
for ((i = 0; i < 180; i++)); do
  grep -q 'Done (' "$SERVER_LOG" && break
  kill -0 "$server" 2>/dev/null || break
  sleep 1
done
grep -q 'Done (' "$SERVER_LOG" || { tail -50 "$SERVER_LOG"; echo "FAIL: server did not start"; exit 1; }

failed=0
bots=()
for part in 1 2 3; do
  node scripts/bot-test/bot.js "$part" &
  bots+=($!)
done
for bot in "${bots[@]}"; do wait "$bot" || failed=1; done

echo stop >&3
wait "$server"
if grep -nE 'DenBarrels.*(ERROR|SEVERE)|(ERROR|SEVERE).*DenBarrels|at [^ ]*com\.densmp\.' "$SERVER_LOG"; then
  echo "FAIL: DenBarrels logged errors"
  failed=1
fi
exit "$failed"
