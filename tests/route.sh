#!/usr/bin/env bash
# Puts the small program on the phone that sends everything that plays to another device for some seconds (tests/route/Route.java). tests/on_phone.sh volume calls this by itself.
set -euo pipefail; cd "$(dirname "$0")/route"; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; J=${XDG_CACHE_HOME:-$HOME/.cache}/hilarios-route.jar
if [ ! -f "$J" ] || [ Route.java -nt "$J" ]; then SDK=${ANDROID_HOME:-$HOME/Android/Sdk}; BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1); JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -1); t=$(mktemp -d); javac -nowarn --release 17 -cp "$JAR" -d "$t" Route.java; "$BT/d8" --lib "$JAR" --output "$t/route.jar" "$t"/*.class; mkdir -p "$(dirname "$J")"; mv "$t/route.jar" "$J"; rm -r "${t:?}"; fi
adb push -q "$J" /data/local/tmp/route.jar >/dev/null
