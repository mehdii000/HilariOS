#!/usr/bin/env bash
# tests/start.sh <a.apk> [b.apk]: how long the home screen needs after its own start, five times per build, in turns with the other one (about a minute). Leaves the LAST one installed.
cd "$(dirname "$0")/.." || exit 1; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; S(){ timeout 30 adb shell "$@" </dev/null 2>&1 | tr -d '\r'; }
[ "$(timeout 5 adb get-state 2>/dev/null)" = device ] || { echo "Phone not found over USB."; exit 1; }
for apk in "$@"; do adb install -r "$apk" >/dev/null 2>&1; S "cmd package compile -m speed -f io.github.mehdii000.hilarios" >/dev/null; sleep 2; T=""
  for i in 1 2 3 4 5; do S "logcat -b main -c; am force-stop io.github.mehdii000.hilarios; sleep 0.6; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 2.6" >/dev/null; T="$T $(S "logcat -d -s HilariOS:I" | grep -m1 'home screen ready' | grep -oE '[0-9]+ ms' | cut -d' ' -f1)"; done   # only our own app is ever stopped like this
  echo "$(sha256sum < "$apk" | cut -c1-12) home screen ready after:$T ms, middle $(echo $T | tr ' ' '\n' | sort -n | sed -n 3p)"; done
./install.sh repair | grep gestures
