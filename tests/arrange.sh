#!/usr/bin/env bash
# tests/arrange.sh <folder>: menu, arranging and island on the phone, about a minute. Keeps your own layout and puts it back at the end.
cd "$(dirname "$0")/.." || exit 1; mkdir -p "${1:?folder missing}"; o=$(realpath "$1"); mine="$o/mine.txt"; ./layout.sh get "$mine"; [ -f "$mine" ] || cp layout.txt "$mine"; trap './layout.sh put "$mine" >/dev/null; rm -f "$mine"' EXIT
./layout.sh put layout.txt >/dev/null; tests/play.sh tests/arrange.txt "$o"; SONG=25 tests/play.sh tests/island.txt "$o"; echo "crashes: $(adb shell logcat -d -b crash </dev/null | grep -c hilarios)"
