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
fresh() { [ -n "$(find "$LOG" -newer /tmp/before 2>/dev/null)" ] && grep -q "$1" "$LOG"; }
await() { for _ in $(seq 1 100); do fresh "$1" && return 0; kill -0 $GAME 2>/dev/null || { echo "the game closed early"; tail -30 "$OUT/game-$PART.log"; exit 1; }; sleep 2; done; echo "never saw: $1"; tail -30 "$LOG"; exit 1; }
win() { W=$(xdotool search --onlyvisible --name 'Minecraft' | tail -1); xdotool windowactivate --sync "$W" 2>/dev/null; }
pic() { import -window "$W" "$OUT/hand-$1.png"; }
click() { xdotool mousemove --window "$W" "$1" "$2"; sleep 0.6; xdotool click 1; }
if [ "$PART" = title ]; then
	await 'Sound engine started\|Error starting SoundSystem\|Created: .*atlas'; sleep 14; win; pic title
	xdotool mousemove --window "$W" 640 300; sleep 1; pic title-2
else
	await 'joined the game'; sleep 14; win; pic world
	xdotool key Escape; sleep 3; pic pause
	click 640 522; sleep 16; win; pic back
	kill -0 $GAME && echo "still running after leaving the world"
	tail -4 "$LOG"
fi
kill $GAME 2>/dev/null; wait $GAME 2>/dev/null
exit 0
