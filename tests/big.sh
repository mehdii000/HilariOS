# The enlarged views of the control centre: every option there and back, the ends of Do Not Disturb. Runs on the phone, about 50 seconds:  adb shell sh < tests/big.sh
# It looks before every tap whether the panel is open. Everything is put back at the end. Camera, scanner and the timer are left out (tests/dial.sh).
top(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][A-Za-z0-9._]+/[A-Za-z.$]+' | head -1; }
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
vol(){ dumpsys audio | grep -A6 "^- STREAM_$1:" | grep -m1 -oE 'streamVolume:[0-9]+' | cut -d: -f2; }
val(){ case $1 in dark) cmd uimode night | grep -oE 'yes|no$';; night) x=$(settings get secure night_display_activated); [ "$x" = 1 ] && echo 1 || echo 0;; auto) settings get system screen_brightness_mode;; zen) settings get global zen_mode;; wifi) settings get global wifi_on;; esac; }
d0=$(val dark); n0=$(val night); a0=$(val auto); z0=$(val zen); r0=$(vol RING); s0=$(vol ALARM); m0=$(vol MUSIC); l0=$(settings get system screen_brightness); w0=$(val wifi)
loud(){ cmd audio set-volume $1 $2 >/dev/null 2>&1; cmd media_session volume --stream $1 --set $2 >/dev/null 2>&1; }   # Android 13 only knows the second way
back(){ [ "$(val dark)" = "$d0" ] || cmd uimode night $d0 >/dev/null; settings put secure night_display_activated $n0; settings put system screen_brightness_mode $a0; settings put system screen_brightness $l0; loud 2 $r0; loud 4 $s0; loud 3 $m0; [ "$(val zen)" = "$z0" ] || cmd notification set_dnd off; [ "$(val wifi)" = "$w0" ] || svc wifi enable; }
trap 'back; sleep 0.4; x="$(val dark) $(val night) $(val auto) $(val zen) $(vol RING) $(vol ALARM) $(vol MUSIC)"; [ "$x" = "$d0 $n0 $a0 $z0 $r0 $s0 $m0" ] && echo "ok  everything put back" || echo "WRONG  not put back: $x instead of $d0 $n0 $a0 $z0 $r0 $s0 $m0"' EXIT
pull(){ [ "$(is)" = 1 ] || { input swipe 960 6 960 900 150; sleep 0.7; }; [ "$(is)" = 1 ] || { echo "STOPPED: the panel did not open"; exit 1; }; }
tap(){ [ "$(is)" = 1 ] || { echo "STOPPED: the panel is not open"; exit 1; }; input tap $1 $2; }
hold(){ pull; input swipe $1 $2 $1 $2 520; sleep 0.55; }
both(){ a=$(val $1); tap $2 $3; sleep $4; b=$(val $1); tap $2 $3; sleep $4; c=$(val $1); [ "$a" != "$b" ] && [ "$a" = "$c" ] && x=ok || x=WRONG; echo "$x  $1: $a, $b, $c"; }
moved(){ [ "$2" != "$3" ] && echo "ok  $1: $2, $3" || echo "WRONG  $1 stayed $3"; }
input keyevent KEYCODE_HOME; sleep 0.7; hold 656 1000; both night 540 1838 0.5; both auto 830 1838 0.7; settings put system screen_brightness $l0
[ "$(is)" = 1 ] && { input swipe 540 1000 540 1250 250; sleep 0.4; moved "large slider for the light" $l0 $(settings get system screen_brightness); settings put system screen_brightness $l0; tap 120 300; sleep 0.5; tap 120 2100; sleep 0.6; [ "$(is)" = 0 ] && echo "ok  a tap beside the slider goes back, the next one closes" || echo "WRONG  still open"; }
hold 888 1000; tap 540 1838; sleep 0.4; y=1200; [ "${r0:-0}" -gt 7 ] || y=800; input swipe 540 1000 540 $y 250; sleep 0.4; moved "volume of the ringtone" $r0 $(vol RING); tap 830 1838; sleep 0.4; y=1200; [ "${s0:-0}" -gt 7 ] || y=800; input swipe 540 1000 540 $y 250; sleep 0.4; moved "volume of the alarm" $s0 $(vol ALARM); [ "$(vol MUSIC)" = "$m0" ] && echo "ok  music untouched" || echo "WRONG  music changed too"
input swipe 40 2300 40 1500 90; sleep 0.4; hold 220 480; both wifi 198 689 2
input swipe 40 2300 40 1500 90; sleep 0.4   # flight mode, mobile data, hotspot: tests/switches.sh. Bluetooth and Wi-Fi: tests/menus.sh
quiet(){ pull; input tap 420 1147; sleep 0.6; tap 540 $2; sleep 0.6; e=$(dumpsys alarm | sed '/emoval history/,$d' | grep -c 'tag=.*io.github.mehdii000.hilarios/.Quiet'); z=$(val zen); [ "$z" != 0 ] && [ "$e" -$3 0 ] && echo "ok  $1: on, alarms for the end: $e" || echo "WRONG  $1: zen $z, alarms $e"; }
quiet "for one hour" 944 gt; tap 540 944; sleep 0.6; [ "$(val zen)" = 0 ] && [ "$(dumpsys alarm | sed '/emoval history/,$d' | grep -c 'tag=.*io.github.mehdii000.hilarios/.Quiet')" = 0 ] && echo "ok  switched off, no alarm left" || echo "WRONG  zen $(val zen)"; input swipe 40 2300 40 1500 90; sleep 0.4; quiet "without an end" 720 eq; tap 540 720; sleep 0.5; [ "$(val zen)" = 0 ] && echo "ok  off again" || echo "WRONG  zen $(val zen)"; input swipe 40 2300 40 1500 90; sleep 0.5
