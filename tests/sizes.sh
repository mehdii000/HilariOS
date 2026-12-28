#!/usr/bin/env bash
# tests/sizes.sh <folder> [<width>x<height> <density>]: gives the VIRTUAL phone another screen, goes through 24 places and takes a picture of each, a minute and a half. Then look at them: nothing cut off, nothing over something else, nothing soft.
# With tests/demo.sh home, tests/bell.sh install, and Android's own launcher off (docs/phones.md). At 1080x2400 it is the picture of before and after. The screen gets its own size back at the end.
set -uo pipefail; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools; O=${1:?folder missing}; mkdir -p "$O"; P=io.github.mehdii000.hilarios
A() { timeout 30 adb shell "$@" </dev/null | tr -d '\r'; }
case "$(A getprop ro.hardware)" in ranchu|goldfish) ;; *) echo "Only on a virtual phone: this changes the size of its screen."; exit 1;; esac
turn=$(A settings get system accelerometer_rotation); trap 'A "wm size reset; wm density reset; settings put system user_rotation 0; settings put system accelerometer_rotation $turn"' EXIT
[ -z "${2:-}" ] || { A "wm size $2; wm density ${3:?density missing}"; sleep 6; }
R=$(A wm size | tail -1 | grep -oE '[0-9]+x[0-9]+'); W=${R%x*}; T=${R#*x}
read -r K H < <(awk -v w="$W" -v h="$T" 'BEGIN { k = w / 1080; H = h / k; print k, H == int(H) ? H : int(H) + 1 }')
L=$((H - 2400)); D=$((L < 0 ? L : L / 2))   # as in Size.java: the lower edge, and the rows of icons
s() { awk -v v="$1" -v k="$K" 'BEGIN { printf "%d", v * k + .5 }'; }
tap() { A input tap "$(s "$1")" "$(s "$2")"; }
swipe() { A input swipe "$(s "$1")" "$(s "$2")" "$(s "$3")" "$(s "$4")" "$5"; }
pic() { adb exec-out screencap -p </dev/null > "$O/$1.png"; }
home() { A "input keyevent 3; sleep .7; input keyevent 3"; sleep 1; }
edit() { home; swipe 540 $((1830 + D)) 540 $((1830 + D)) 800; sleep .4; [ -z "${1:-}" ] || { tap 160 $((D < 0 ? 56 : 76)); sleep .7; }; }
ring() { A "am broadcast --receiver-foreground -n $P.bell/.Ring --es kind $1" >/dev/null; }
echo "screen $W x $T, sheet 1080 x $H"; A "logcat -b crash -c; input keyevent 224; wm dismiss-keyguard"
home; pic 01-home; swipe 900 1300 180 1300 160; sleep 1.2; pic 02-second-page; home
swipe 960 6 960 1100 260; sleep 1.3; pic 03-control; swipe 850 450 850 450 700; sleep 1.2; pic 04-player; A "input keyevent 4; sleep .6; input keyevent 4"; sleep .6; home
tap 540 $((1977 + L)); sleep 1.6; pic 05-search; A "input keyevent 4; sleep .5; input keyevent 4"; home
for _ in 1 2 3 4; do swipe 900 1300 180 1300 160; sleep .8; done; pic 06-library; tap 540 230; sleep 1.6; pic 07-list
home; swipe 159 $((780 + D)) 159 $((780 + D)) 700; sleep .9; pic 08-icon-held; home; swipe 285 $((1260 + D)) 285 $((1260 + D)) 700; sleep .9; pic 09-folder-held
edit; sleep .8; pic 10-arranging; edit menu; pic 11-edit-menu; tap 330 330; sleep 1.6; pic 12-gallery; tap 540 900; sleep 1; pic 13-gallery-large; tap 540 900; sleep .5; tap 125 80; sleep .8
edit menu; tap 330 220; sleep 1.4; pic 14-styles; home
# the volume key of a made-up keyboard, because "input keyevent" goes past our filter
adb shell 'uinput - >/dev/null 2>&1 |&
print -p "{\"id\":1,\"command\":\"register\",\"name\":\"Glass Test Keys\",\"vid\":6353,\"pid\":11267,\"bus\":\"usb\",\"configuration\":[{\"type\":100,\"data\":[1]},{\"type\":101,\"data\":[114,115]}]}"
sleep 1.6; for v in 1 0; do print -p "{\"id\":1,\"command\":\"inject\",\"events\":[1,115,$v,0,0,0]}"; sleep .1; done; sleep .4; screencap -p /data/local/tmp/v.png; exec 3>&p; exec 3>&-' </dev/null; adb exec-out cat /data/local/tmp/v.png </dev/null > "$O/15-volume.png"; sleep 1.4
ring message; sleep 1.2; pic 16-message; ring clear; sleep .8; ring song; sleep 1.6; pic 17-music; swipe 540 51 540 51 500; sleep .9; pic 18-music-open; ring clear; sleep .8
A "am start -W -n com.android.settings/.Settings" >/dev/null; sleep 1.2; ring message; sleep 1.2; pic 19-message-over-app; ring clear; A "am start -W -n com.android.deskclock/.DeskClock" >/dev/null; sleep 1.2; pic 20-app
A "input motionevent DOWN $(s 540) $((T - 8)); for y in 95 88 80 72 65 60; do input motionevent MOVE $(s 540) \$(($T * y / 100)); done; sleep .5"; pic 21-app-held; A "input motionevent UP $(s 540) $((T * 6 / 10))"; sleep 1.2; pic 22-cards; home; pic 23-back-home
A "am start -W -n com.android.settings/.Settings; settings put system accelerometer_rotation 0; settings put system user_rotation 1" >/dev/null; sleep 2; x=$((T * 88 / 100)); A input swipe $x 5 $x "$(s 700)" 260; sleep 1.2; pic 24-control-sideways; A "input keyevent 4; settings put system user_rotation 0"; sleep 1; home
c=$(A logcat -d -b crash | grep -c "FATAL\|Fatal signal"); [ "$c" = 0 ] && echo "ok  no crash. $(ls "$O" | wc -l) pictures in $O" || { echo "WRONG  $c crashes: adb shell logcat -d -b crash"; exit 1; }
