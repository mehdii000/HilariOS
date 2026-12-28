#!/usr/bin/env bash
# tests/launch_run.sh <label> [rounds]: measures from lifting the finger to a usable app, and prints a table.
cd "$(dirname "$0")/.." || exit 1; . tests/film/free.sh; S(){ timeout 14 adb shell "$@" </dev/null 2>&1; }; O=${OUT:-/tmp}/launch_$1.txt; free || exit 1
adb push -q tests/launch.sh /data/local/tmp/ >/dev/null; timeout 110 adb shell sh /data/local/tmp/launch.sh ${2:-2} </dev/null > $O; S rm /data/local/tmp/launch.sh; grep -E "^STOPPED" $O; python3 -I tests/launch.py $1 < $O
