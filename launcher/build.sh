#!/usr/bin/env bash
# Builds launcher/build/oxygen-launcher.jar (Java 21 or newer).
set -euo pipefail
cd "$(dirname "$0")"
V=$(sed -n 's/.*VERSION = "\([^"]*\)".*/\1/p' src/Kit.java | head -1)
rm -rf build && mkdir -p build/classes
javac --release 21 -Xlint:all,-serial,-this-escape -d build/classes src/*.java
cp res/* build/classes/
printf 'Main-Class: Starter\nImplementation-Version: %s\n' "$V" > build/manifest.txt
jar cfm build/oxygen-launcher.jar build/manifest.txt -C build/classes .
echo "launcher $V"
