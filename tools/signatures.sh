#!/usr/bin/env bash
# Prints the method and field names of the game classes OXYGEN talks to, so the code matches this Minecraft version.
# Usage: tools/signatures.sh <classpath> <file with class names>
set -uo pipefail
while read -r c; do
	[ -z "$c" ] && continue
	echo "##### $c"
	javap -p -cp "$1" "$c" 2>&1 | grep -v "^Compiled from" | grep -vE 'lambda\$|access\$|\$VALUES|\$SwitchMap' || true
done < "$2"
