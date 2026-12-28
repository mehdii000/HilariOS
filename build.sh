#!/usr/bin/env bash
# Builds and signs HilariOS.apk with the plain Android SDK tools (no Gradle, no libraries).
set -euo pipefail; cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
[ -d "$SDK/build-tools" ] && [ -d "$SDK/platforms" ] || { echo "The Android SDK is not in $SDK (or set ANDROID_HOME). It needs build-tools and one platform."; exit 1; }
for c in javac keytool zip; do command -v $c >/dev/null || { echo "$c is missing (javac and keytool: Java 17 or newer, the JDK)."; exit 1; }; done
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -1)
# 1.2.3 is number 10203: Android only takes an update whose number is not smaller
version=$(cat VERSION); code=$(awk -F. '{ print $1 * 10000 + $2 * 100 + $3 }' VERSION)
rm -rf build; mkdir -p build/classes build/gen
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen -A assets --version-code "$code" --version-name "$version" build/res.zip
javac -nowarn --release 17 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 33 --lib "$JAR" --output build $(find build/classes -name '*.class')
(cd build && zip -q -j base.apk classes.dex); "$BT/zipalign" -f 4 build/base.apk build/aligned.apk
# Keep signing.keystore: Android only accepts updates signed with the same key.
[ -f signing.keystore ] || keytool -genkeypair -keystore signing.keystore -storepass android -keypass android -alias home -keyalg RSA -keysize 3072 -validity 20000 -dname "CN=HilariOS" 2>/dev/null
"$BT/apksigner" sign --ks signing.keystore --ks-pass pass:android --out HilariOS.apk build/aligned.apk; ls -la HilariOS.apk | awk '{print $5" bytes"}'
# The little helper for Wi-Fi and Bluetooth, signed with the same key
radio/build.sh
