#!/usr/bin/env bash
# Made-up apps with icons of our own, for pictures and films without anybody's real apps.
#   tests/demo.sh build | install | home | remove      home: arranges them on the home screen. ONLY on a virtual phone: it replaces the arrangement there
set -uo pipefail; cd "$(dirname "$0")/demo"; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; APP=io.github.mehdii000.hilarios.demo
make() {
  local SDK=${ANDROID_HOME:-$HOME/Android/Sdk} BT JAR; BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -1)
  set -e; rm -rf build; mkdir -p build/classes; "$BT/aapt2" compile --dir res -o build/res.zip
  javac -nowarn -Xlint:-deprecation --release 17 -cp "$JAR" -d build/classes $(find src -name '*.java') 2>/dev/null; "$BT/d8" --release --min-api 33 --lib "$JAR" --output build $(find build/classes -name '*.class')
  one() { local d=build/$1; mkdir -p "$d"; sed "s/KEY/$1/g; s/LABEL/$2/; s/TOP/$3/; s/LOW/$4/" AndroidManifest.xml > "$d/AndroidManifest.xml"
    "$BT/aapt2" link -o "$d/base.apk" -I "$JAR" --manifest "$d/AndroidManifest.xml" --version-code 1 --version-name 1.0 build/res.zip; zip -q -j "$d/base.apk" build/classes.dex
    "$BT/zipalign" -f 4 "$d/base.apk" "$d/aligned.apk"; "$BT/apksigner" sign --ks ../../signing.keystore --ks-pass pass:android --out "build/demo-$1.apk" "$d/aligned.apk"; }
  while read -r k l a b; do one "$k" "$l" "$a" "$b" & [ $(($(jobs -r | wc -l))) -lt 4 ] || wait -n; done < apps.txt; wait; set +e; echo "$(ls build/demo-*.apk | wc -l) made-up apps"
}
case "${1:-}" in
  build) make;;
  install) make && for f in build/demo-*.apk; do adb install -r "$f" </dev/null >/dev/null || echo "not installed: $f"; done;;
  home) case "$(adb shell getprop ro.hardware </dev/null | tr -d '\r')" in ranchu|goldfish) ../../layout.sh put "$PWD/home.txt";; *) echo "Only on a virtual phone: this would replace your own arrangement."; exit 1;; esac;;
  remove) for p in $(adb shell pm list packages $APP. </dev/null | tr -d '\r' | cut -d: -f2); do adb uninstall "$p" </dev/null >/dev/null; done;;
  *) sed -n '2,3s/^# *//p' "$0"; exit 1;;
esac
