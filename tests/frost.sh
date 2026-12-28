#!/usr/bin/env bash
# The card of a locked app: can anything still be made out in it? Shows made-up pages of HilariOS Bell (a bank, a chat, a face, one that allows no pictures), which counts as locked meanwhile, and only its card.
#   tests/frost.sh <folder for the pictures>      needs tests/bell.sh install. About 35 s
set -uo pipefail; cd "$(dirname "$0")"; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; o=${1:?folder}; mkdir -p "$o"
timeout 100 adb shell sh <<'P' | grep -v "Failed to write"
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; B=io.github.mehdii000.hilarios.bell; printf "$B\nlocked $B\n" > $F/cards; touch $F/quiet; trap 'rm -f $F/cards $F/quiet; am start -n io.github.mehdii000.hilarios.bell/.Page --es look white --es secret no >/dev/null 2>&1; sleep 0.6; input keyevent 3' EXIT
input keyevent 3; sleep 1; am start -n $B/.Bell >/dev/null 2>&1; sleep 1; input keyevent 3; sleep 1
for k in bank chat face none; do s=no; l=$k; [ $k = none ] && { s=yes; l=bank; }; am start -n $B/.Page --es look $l --es secret $s >/dev/null 2>&1; sleep 1.3; dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -q $B || { echo "WRONG  HilariOS Bell is not in front"; exit; }; logcat -c
input motionevent DOWN 540 2385; for y in 2310 2220 2120 2030 1950 1890 1855 1845; do input motionevent MOVE 540 $y; done; sleep 0.3; [ $k = bank ] && screencap -p /data/local/tmp/frost_hand.png; input motionevent UP 540 1845; sleep 1.1
dumpsys window windows | grep -A25 'GlassStage}' | grep -q 'mViewVisibility=0x0' || { echo "WRONG  no cards"; exit; }; screencap -p /data/local/tmp/frost_$k.png; echo "$k: $(logcat -d -s HilariOS:I | grep -o 'a locked app.*')"; input keyevent 3; sleep 1; done
P
for k in hand bank chat face none; do adb pull -q /data/local/tmp/frost_$k.png "$o/$k.png" </dev/null; done; adb shell 'rm -f /data/local/tmp/frost_*.png' </dev/null
