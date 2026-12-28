#!/usr/bin/env bash
# Rings made-up notifications on the phone and shows what the island makes of them.
#   tests/bell.sh build | install | remove  the small app HilariOS Bell (it has a button for each kind, so you can also test without the PC)
#   tests/bell.sh <kind>                    message chat group long thread talkmore news mail silent private update timer progress call alarm hangup callover song clear
#   tests/bell.sh look <kind> <picture.png> [ms ms ...]   rings, films the top of the screen and puts the pictures at these moments under each other
set -uo pipefail; cd "$(dirname "$0")/bell"; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; S(){ timeout 20 adb shell "$@" </dev/null 2>&1 | tr -d '\r'; }
make(){ SDK=${ANDROID_HOME:-$HOME/Android/Sdk}; BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -1); set -e; rm -rf build; mkdir -p build/classes build/gen; "$BT/aapt2" compile --dir res -o build/res.zip; "$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen --version-code 1 --version-name 1.0 build/res.zip
     javac -nowarn --release 17 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java'); "$BT/d8" --release --min-api 33 --lib "$JAR" --output build $(find build/classes -name '*.class'); (cd build && zip -q -j base.apk classes.dex); "$BT/zipalign" -f 4 build/base.apk build/aligned.apk; "$BT/apksigner" sign --ks ../../signing.keystore --ks-pass pass:android --out build/HilariOS-Bell.apk build/aligned.apk; set +e; }
[ "${1:-}" != build ] || { make; exit; }
[ "$(timeout 5 adb get-state 2>/dev/null)" = device ] || { echo "Phone not found over USB."; exit 1; }
ring(){ [ -n "$(S pidof io.github.mehdii000.hilarios.bell)" ] || { S "am start -n io.github.mehdii000.hilarios.bell/.Bell" >/dev/null; sleep 1; S input keyevent KEYCODE_HOME; sleep 1; }   # HyperOS refuses to start it for a ring after several installs
  S "am broadcast --receiver-foreground -n io.github.mehdii000.hilarios.bell/.Ring --es kind $1" | grep -q 'Broadcast completed' || { echo "the bell did not ring"; exit 1; }; }
case "${1:-}" in
  install) make
     adb install -r build/HilariOS-Bell.apk 2>&1 | tail -1; S pm grant io.github.mehdii000.hilarios.bell android.permission.POST_NOTIFICATIONS;;
  remove) adb uninstall io.github.mehdii000.hilarios.bell;;
  look) k=${2:?kind missing}; out=$(realpath -m "${3:?picture missing}"); shift 3; . ../film/free.sh; free || exit 1; t=$(mktemp -d); V=/data/local/tmp/bell.mp4
     timeout 20 adb shell "screenrecord --size 720x1600 --time-limit ${SECONDS_LONG:-8} --bit-rate 24000000 $V" </dev/null >/dev/null 2>&1 & p=$!; sleep 1.2; a=$(S "date +%s%3N; am broadcast --receiver-foreground -n io.github.mehdii000.hilarios.bell/.Ring --es kind $k >/dev/null; date +%s%3N" | paste -sd' '); wait $p; adb pull -q $V "$t/v.mp4" >/dev/null; S rm $V; python3 -I "$PWD/look.py" "$t/v.mp4" "$out" "$@"; rm -rf "$t";;
  message|chat|group|long|thread|talkmore|news|mail|silent|private|update|timer|progress|call|alarm|hangup|callover|song|clear) ring "$1";;
  *) sed -n 2,5p ../bell.sh; exit 1;; esac
