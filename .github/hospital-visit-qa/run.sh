#!/bin/bash
set -euo pipefail
base=/tmp/nina-hospital-tools
qa="$base/visit"
jdk="$JAVA_HOME/bin"
"$jdk/javac" -proc:none -encoding UTF-8 -cp "$base/client.jar:$base/server-core.jar:$base/lib/*:$base/nina-hospital-visit.jar" -d "$qa/classes" "$qa/"Hospital{Server,Client}Smoke.java
for side in server client; do
 ln -sfn "$base/nina-hospital-visit.jar" "$qa/$side/mods/nina.jar"
 ln -sfn "$base/fabric-api.jar" "$qa/$side/mods/fabric-api.jar"
done
printf '%s\n' '{"schemaVersion":1,"id":"nina_hospital_qa","version":"1.0.0","entrypoints":{"main":["com.ninamc.HospitalServerSmoke"],"client":["com.ninamc.HospitalClientSmoke"]},"depends":{"nina_mc_mod":"*"}}' > "$qa/classes/fabric.mod.json"
"$jdk/jar" cf "$qa/client/mods/qa.jar" -C "$qa/classes" .
cp "$qa/client/mods/qa.jar" "$qa/server/mods/qa.jar"
printf 'eula=true\n' > "$qa/server/eula.txt"
printf 'server-ip=127.0.0.1\nserver-port=25682\nonline-mode=false\nenforce-secure-profile=false\nwhite-list=false\ngamemode=survival\ndifficulty=peaceful\nlevel-type=minecraft:flat\nlevel-name=hospital-test\nspawn-protection=0\nsimulation-distance=4\nview-distance=4\n' > "$qa/server/server.properties"
printf 'version:4700\nguiScale:3\nrenderDistance:3\nsimulationDistance:5\nmipmapLevels:0\nmaxFps:18\nenableVsync:false\nlang:zh_cn\nonboardAccessibility:false\ntutorialStep:none\n' > "$qa/client/options.txt"
export SDL_VIDEODRIVER=offscreen EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1
export XDG_RUNTIME_DIR="$qa/client/runtime" ALSOFT_DRIVERS=null LP_NUM_THREADS=1 MALLOC_ARENA_MAX=2
chmod 700 "$XDG_RUNTIME_DIR"
trap 'kill ${spid:-} ${cpid:-} 2>/dev/null || true' EXIT
fifo="$qa/input"
test -p "$fifo" || mkfifo "$fifo"
exec 8<>"$fifo"
(
 cd "$qa/server"
 exec "$jdk/java" -Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -Dfabric.gameJarPath="$base/server-core.jar" -cp "$base/server-core.jar:$base/lib/*" net.fabricmc.loader.impl.launch.knot.KnotServer nogui
) <&8 >"$qa/server.log" 2>&1 &
spid=$!
await_log() {
 for i in $(seq 1 "$1"); do
  if grep -Eq "$2" "$3"; then return 0; fi
  if ! kill -0 "$spid" || { test -n "${cpid:-}" && ! kill -0 "$cpid"; }; then break; fi
  sleep 1
 done
 printf 'missing %s in %s\n' "$2" "$3" >&2
 tail -n 38 "$3" >&2
 return 1
}
await_log 70 'Done \(' "$qa/server.log"
printf 'forceload add -6 -8 7 6\nsetworldspawn 4 80 -5\ngamerule minecraft:keep_inventory true\ngamerule minecraft:immediate_respawn true\ngamerule minecraft:show_death_messages false\ntime set 2400\nweather clear\n' >&8
(
 cd "$qa/client"
 exec "$jdk/java" -Xmx1200m -XX:+ExitOnOutOfMemoryError -Xlog:gc:file=client-gc.log -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -Dfabric.gameJarPath="$base/client.jar" -cp "$base/client.jar:$base/lib/*" net.fabricmc.loader.impl.launch.knot.KnotClient --username NinaQA --accessToken 0 --version 26.3 --gameDir "$qa/client" --assetsDir "$base/asset-store" --assetIndex 34 --width 1280 --height 800 --userType legacy
) >"$qa/client.log" 2>&1 &
cpid=$!
(sleep 45; if ! grep -q "NinaQA joined" "$qa/server.log"; then kill -QUIT "$cpid" 2>/dev/null || true; fi) &
await_log 95 'NinaQA joined' "$qa/server.log"
printf 'fill -5 79 -7 7 79 4 minecraft:polished_diorite\nfill -5 80 4 7 84 4 minecraft:smooth_quartz\nfill -5 80 -7 -5 84 4 minecraft:smooth_quartz\nfill -5 81 4 7 81 4 minecraft:cyan_terracotta\nfill -5 81 -7 -5 81 4 minecraft:cyan_terracotta\nfill -3 83 4 0 84 4 minecraft:light_gray_stained_glass\nsetblock -1 80 3 minecraft:flower_pot\nsetblock 3 80 3 minecraft:barrel[facing=north]\nsetblock 4 80 3 minecraft:barrel[facing=north]\nsetblock 4 81 3 minecraft:flower_pot\nkill @e[type=nina_mc_mod:hospital_doctor]\nfill 0 80 0 0 80 1 minecraft:air\ntest_hospital_prepare\ntp NinaQA 4.4 80 -4.0 39 13\n' >&8
await_log 14 HOSPITAL_SCENE_OK "$qa/server.log"
sleep 2
screenshot() {
 printf '%s' "$1" > "$qa/screenshot.txt"
 await_log 30 "HOSPITAL_SAVED_SHOT $1" "$qa/client.log"
}
printf 'kill NinaQA\n' >&8
await_log 30 HOSPITAL_RESTING_OK "$qa/server.log"
await_log 12 HOSPITAL_CLIENT_RESTING_OK "$qa/client.log"
sleep .6
touch "$qa/wake"
await_log 15 HOSPITAL_RESTRICTED_OK "$qa/server.log"
printf 'test_hospital_boundary\n' >&8
await_log 12 HOSPITAL_BOUNDARY_OK "$qa/server.log"
inventory_shot() {
 printf '%s' "$1" > "$qa/open-inventory"
 await_log 15 "HOSPITAL_INVENTORY_OK $1" "$qa/client.log"
 sleep 1
 screenshot "Nina-Injured-$1"
 touch "$qa/close-inventory"
 sleep .65
}
printf 'tp NinaQA 2.5 80 -2.3 0 5\n' >&8
inventory_shot Adult-No-Armor
equip() {
 local material="$1"
 printf 'item replace entity NinaQA armor.head with %s\nitem replace entity NinaQA armor.chest with %s\nitem replace entity NinaQA armor.legs with %s\nitem replace entity NinaQA armor.feet with %s\n' "$material" "$material" "$material" "$material" >&8
}
printf 'item replace entity NinaQA armor.head with minecraft:iron_helmet\nitem replace entity NinaQA armor.chest with minecraft:iron_chestplate\nitem replace entity NinaQA armor.legs with minecraft:iron_leggings\nitem replace entity NinaQA armor.feet with minecraft:iron_boots\n' >&8
inventory_shot Adult-With-Armor
printf 'test_hospital_baby\n' >&8
inventory_shot Baby-With-Armor
equip minecraft:air
inventory_shot Baby-No-Armor
printf 'test_hospital_consult\ntp NinaQA 2.5 80 -2.3 0 5\n' >&8
sleep 1.5
touch "$qa/consult"
await_log 14 HOSPITAL_INTERACTED_OK "$qa/client.log"
sleep 1.5
touch "$qa/start-treatment"
await_log 15 HOSPITAL_PROGRESS_SYNC_OK "$qa/client.log"
screenshot Nina-Treatment-Countdown-Start
await_log 16 'HOSPITAL_COUNTDOWN 21$' "$qa/client.log"
screenshot Nina-Treatment-Countdown-Later
await_log 44 HOSPITAL_RECOVERY_OK "$qa/server.log"
grep -Eo 'HOSPITAL_[A-Z_]+' "$qa/server.log" "$qa/client.log"
printf 'stop\n' >&8
wait "$spid"
