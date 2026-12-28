#!/usr/bin/env bash
# Tests only: runs a game in a real window and plays it with real key presses and clicks.
#   hand.sh title|world <picture folder> <log file> <command...>
set -u
PART=$1 OUT=$2 LOG=$3; shift 3
mkdir -p "$OUT"
openbox > /dev/null 2>&1 & sleep 1
touch /tmp/before; sleep 1
"$@" > "$OUT/game-$PART.log" 2>&1 &
GAME=$!
java_pid() { pgrep -f 'net.fabricmc.loader.impl.launch.knot.KnotClient' | while read -r p; do [ "$(cat /proc/$p/comm)" = java ] && echo "$p"; done | tail -1; }
end() { pkill -9 -f 'net.fabricmc.loader.impl.launch.knot.KnotClient'; pkill openbox; exit "$1"; }
stuck() { echo "$1"; tail -30 "$LOG"; pic "stuck-$PART"; P=$(java_pid); timeout 20 jstack "$P" > "$OUT/stuck-$PART.txt" 2>&1; end 1; }
fresh() { [ -n "$(find "$LOG" -newer /tmp/before 2>/dev/null)" ] && grep -q "$1" "$LOG"; }
await() { for _ in $(seq 1 "${2:-70}"); do fresh "$1" && return 0; kill -0 $GAME 2>/dev/null || { echo "the game closed early"; tail -30 "$OUT/game-$PART.log"; end 1; }; sleep 2; done; stuck "never saw: $1"; }
win() { W=$(xdotool search --onlyvisible --name 'Minecraft' | tail -1); xdotool windowactivate "$W" 2>/dev/null; sleep 0.5; }
pic() { timeout 20 import -window "${W:-root}" "$OUT/hand-$1.png"; }
click() { xdotool mousemove --window "$W" "$1" "$2"; sleep 0.6; xdotool click 1; }
if [ "$PART" = title ]; then
	await 'Sound engine started\|Error starting SoundSystem\|Created: .*atlas'; sleep 14; win; pic title
	xdotool mousemove --window "$W" 640 300; sleep 1; pic title-2
else
	await 'joined the game'; sleep 14; win; pic world
	xdotool key Escape; sleep 3; pic pause
	click 640 522; sleep 1; pic leaving
	await 'Stopping singleplayer server\|Stopping server' 10
	await 'All dimensions are saved' 20
	sleep 12; win; pic back
	click 640 300; sleep 3; pic back-2
	echo "left the world"; tail -4 "$LOG"
	timeout 20 jstack "$(java_pid)" > "$OUT/after-leaving.txt" 2>&1
fi
end 0
