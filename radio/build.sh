#!/usr/bin/env bash
# Builds and signs radio/HilariOS-Radio.apk, the little helper that switches Wi-Fi and Bluetooth. Same key as HilariOS: it answers nobody else.
set -euo pipefail; cd "$(dirname "$0")"; [ -f ../signing.keystore ] || { echo "Run ../build.sh: the helper needs the key of HilariOS."; exit 1; }
# Nothing changed: the same file stays, and install.sh leaves the one on the phone alone
[ ! -f HilariOS-Radio.apk ] || [ -n "$(find src AndroidManifest.xml build.sh ../VERSION ../signing.keystore -newer HilariOS-Radio.apk)" ] || { echo "helper: nothing new"; exit 0; }
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}; BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -1)
rm -rf build; mkdir -p build/classes; "$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --version-code "$(awk -F. '{ print $1 * 10000 + $2 * 100 + $3 }' ../VERSION)" --version-name "$(cat ../VERSION)"
javac -nowarn --release 17 -cp "$JAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --release --min-api 33 --lib "$JAR" --output build $(find build/classes -name '*.class'); (cd build && zip -q -j base.apk classes.dex); "$BT/zipalign" -f 4 build/base.apk build/aligned.apk
"$BT/apksigner" sign --ks ../signing.keystore --ks-pass pass:android --out HilariOS-Radio.apk build/aligned.apk; ls -la HilariOS-Radio.apk | awk '{print $5" bytes"}'
