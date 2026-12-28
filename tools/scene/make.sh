#!/usr/bin/env bash
# Renders the landscape behind the menus for all four times of day. Takes about half an hour; everything else (tools/art.py) is quick.
#   [HOURS="day night"] [LAYERS=near] tools/scene/make.sh [rays per pixel]
# Then run tools/art.py: it hands the launcher its copies.
set -euo pipefail
cd "$(dirname "$0")"
OUT=../../client/src/main/resources/assets/oxygen/scene; T=${TMP_SCENE:-/tmp/oxygen-scene}; N=${1:-112}
mkdir -p $OUT $T
g++ -O3 -march=native -ffast-math -fno-finite-math-only -std=c++20 -pthread scene.cpp -o $T/scene
for h in ${HOURS:-day dusk night dawn}; do
  [[ ${LAYERS:-far near} == *far* ]] && $T/scene $h far 2560 1080 $N $T/far-$h.bin
  [[ ${LAYERS:-far near} == *near* ]] && BASE=1080 $T/scene $h near 1840 1620 $N $T/near-$h.bin
  python3 develop.py $h $T $OUT
  echo "$h is done"
done
