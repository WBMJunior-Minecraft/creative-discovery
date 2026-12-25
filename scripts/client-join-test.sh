#!/usr/bin/env bash
# A real client joining a real dedicated server, both with the built jar, with no GPU (Xvfb and software OpenGL).
#   scripts/client-join-test.sh fabric      (or neoforge)
#   TWO_CLIENTS=1 joins a second player at the same time, both running the test side by side.
# Passes when the client's own test (CD_CLIENTTEST) logs PASSED. Screenshots: <loader>/runs/shipped-client/screenshots
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
loader=${1:-fabric}
[ $# -gt 0 ] && shift
extra=("$@")
if [ -x /usr/lib/jvm/java-21-openjdk-amd64/bin/java ]; then export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64; fi
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
port=${TEST_PORT:-25590}
server=$root/$loader/runs/shipped-server
client=$root/$loader/runs/shipped-client
mkdir -p "$server" "$client"
cd "$root"
rm -rf "$server/world" "$client/screenshots"
# SEED_IDS=40000 starts Tester off with that many discoveries, as a very large modpack would.
if [ -n "${SEED_IDS:-}" ]; then
  mkdir -p "$server/world/creativediscovery"
  python3 -c 'import json, sys; print(json.dumps({"players": {"f3d28cb0-7225-3cb1-baeb-2dadd2be89ae": ["examplemod:some_item_name_%05d" % i for i in range(int(sys.argv[1]))]}}))' \
    "$SEED_IDS" > "$server/world/creativediscovery/discoveries.json"
fi
echo "eula=true" > "$server/eula.txt"
printf 'online-mode=false\nserver-port=%s\nlevel-type=minecraft\\:flat\ngenerate-structures=false\ndifficulty=peaceful\nspawn-monsters=false\nview-distance=5\nenforce-secure-profile=false\n' "$port" > "$server/server.properties"
# "Tester" (and "Second") as an operator: an offline player's id comes from the name.
echo '[{"uuid":"f3d28cb0-7225-3cb1-baeb-2dadd2be89ae","name":"Tester","level":4,"bypassesPlayerLimit":false},
 {"uuid":"424ac88b-7531-3224-8934-922380568a46","name":"Second","level":4,"bypassesPlayerLimit":false}]' > "$server/ops.json"
printf 'onboardAccessibility:false\npauseOnLostFocus:false\ntutorialStep:none\nskipMultiplayerWarning:true\njoinedFirstServer:true\nguiScale:2\nrenderDistance:4\nmaxFps:60\nenableVsync:false\nsoundCategory_master:0.0\n' > "$client/options.txt"

./gradlew ":$loader:runShippedServer" "$@" --console=plain > "$root/$loader-join-server.log" 2>&1 < <(sleep 900) &
task=$!
for _ in $(seq 1 300); do
  grep -q 'Done (' "$root/$loader-join-server.log" 2>/dev/null && break
  kill -0 $task 2>/dev/null || break
  sleep 1
done
run_client() { # player, log
  CD_CLIENTTEST=${SEED_IDS:-1} CD_CLIENTTEST_PLAYERS=$((1 + ${TWO_CLIENTS:-0})) timeout 600 xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX +render -noreset" \
    ./gradlew ":$loader:runShippedClient" -PtestPort="$port" -PtestPlayer="$1" "${extra[@]}" --console=plain > "$2" 2>&1 < /dev/null
}
if [ -n "${TWO_CLIENTS:-}" ]; then
  mkdir -p "$client-Second"; rm -rf "$client-Second/screenshots"; cp "$client/options.txt" "$client-Second/"
  run_client Second "$root/$loader-join-client2.log" &
  second=$!
fi
run_client Tester "$root/$loader-join-client.log"
[ -n "${TWO_CLIENTS:-}" ] && wait $second
kill $task 2>/dev/null
wait $task 2>/dev/null
passed() {
  grep -h "CD CLIENTTEST" "$1"
  grep -q "CD CLIENTTEST PASSED" "$1" && ! grep -q "CD CLIENTTEST FAILED" "$1"
}
ok=1
passed "$root/$loader-join-client.log" || ok=0
if [ -n "${TWO_CLIENTS:-}" ]; then passed "$root/$loader-join-client2.log" || ok=0; fi
[ $ok = 1 ] && exit 0
echo "--- server"; tail -n 40 "$root/$loader-join-server.log"
echo "--- client"; tail -n 80 "$root/$loader-join-client.log"
[ -n "${TWO_CLIENTS:-}" ] && { echo "--- second client"; tail -n 80 "$root/$loader-join-client2.log"; }
exit 1
