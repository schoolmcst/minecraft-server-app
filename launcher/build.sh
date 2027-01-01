#!/usr/bin/env bash
# Builds launcher/build/oxygen-launcher.jar. Needs Java 21; the part for Windows (src22) needs Java 22 or newer and is left
# out without it, so what gets published has to be built with a newer one (GitHub Actions uses 25).
set -euo pipefail
cd "$(dirname "$0")"
V=$(sed -n 's/.*VERSION = "\([^"]*\)".*/\1/p' src/Kit.java | head -1)
rm -rf build && mkdir -p build/classes
# the darkroom for pictures is the one of the game
javac --release 21 -Xlint:all,-serial,-this-escape -d build/classes src/*.java ../client/src/main/java/io/github/schoolmcst/oxygen/photo/Darkroom.java
if [ "$(javac -version 2>&1 | sed -n 's/^javac \([0-9]*\).*/\1/p')" -ge 22 ]; then
  mkdir -p build/classes/META-INF/versions/22
  javac --release 22 -Xlint:all,-restricted,-classfile -cp build/classes -d build/classes/META-INF/versions/22 src22/*.java
else echo "without src22: this Java is too old for it"; fi
cp res/* build/classes/
printf 'Main-Class: Starter\nImplementation-Version: %s\nMulti-Release: true\nEnable-Native-Access: ALL-UNNAMED\n' "$V" > build/manifest.txt
jar cfm build/oxygen-launcher.jar build/manifest.txt -C build/classes .
echo "launcher $V"
