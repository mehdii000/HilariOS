# The volume bar beside the keys: steps, holding, ends, finger, call, casting, what is not for us, another device in the middle of it. Runs on the phone, about a minute:  tests/on_phone.sh volume
# Needs HilariOS Bell (tests/bell.sh install) for a page with nothing on it, silence that counts as playing, and a made-up call; and tests/route.sh for a second device. The keys come from a made-up keyboard, because "input keyevent" goes past the filter.
D=/sdcard/Android/data/io.github.mehdii000.hilarios/files;
[ -n "$(pm path io.github.mehdii000.hilarios.bell)" ] && [ -e /data/local/tmp/route.jar ] || { echo "STOPPED: HilariOS Bell or route.jar is missing"; exit 1; }
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || echo "WRONG  $1: '$2' instead of '$3'"; }
vol(){ cmd media_session volume --stream $1 --get </dev/null | tail -1 | grep -oE "is [0-9]+" | cut -d' ' -f2; }
set_(){ if [ "$(getprop ro.build.version.sdk)" -ge 34 ]; then cmd audio set-volume $1 $2; else cmd media_session volume --stream $1 --set $2; fi </dev/null >/dev/null 2>&1; sleep 0.15; }   # each of them says yes on the other Android and does nothing
win(){ dumpsys window windows </dev/null | grep -c "Window #.*$1"; }
dev(){ dumpsys audio </dev/null 2>/dev/null | grep -A8 -- "- STREAM_MUSIC:" | grep -oE "$1\): [0-9]+" | grep -oE "[0-9]+$"; }
said(){ logcat -d -s $1:I </dev/null | grep -oE "$2" | tail -1; }
page(){ am start -n io.github.mehdii000.hilarios.bell/.Page "$@" </dev/null >/dev/null 2>&1; sleep 0.8; }
front(){ dumpsys window displays </dev/null 2>/dev/null | grep mCurrentFocus | grep -c "$1"; }
# one keyboard for the whole test: a new one takes most of a second to be noticed
uinput - >/dev/null 2>&1 |&
print -p '{"id":1,"command":"register","name":"Glass Test Keys","vid":6353,"pid":11267,"bus":"usb","configuration":[{"type":100,"data":[1]},{"type":101,"data":[114,115]}]}'
UP=115; DOWN=114; hold(){ print -p "{\"id\":1,\"command\":\"inject\",\"events\":[1,$1,1,0,0,0]}"; }; let_(){ print -p "{\"id\":1,\"command\":\"inject\",\"events\":[1,$1,0,0,0,0]}"; }; press(){ hold $1; sleep 0.06; let_ $1; sleep 0.45; }
music=$(dev speaker); call=$(vol 0); away=$(dev remote_submix); bell=$(settings get global mode_ringer </dev/null)
end(){ exec 3>&p; exec 3>&-; page --es play none; input keyevent 3; [ -z "$away" ] || cmd audio set-device-volume 3 $away 32768 >/dev/null 2>&1; set_ 3 $music; ok "as loud as before" "$(vol 3) $(dev speaker)" "$music $music"; }   # in this order: a 0 for any device silences the music on all of them, until somebody sets it
trap end EXIT
page --es look colours --es turn up --es play none; [ "$(front io.github.mehdii000.hilarios.bell)" = 1 ] || { [ "$(front ImmersiveModeConfirmation)" = 0 ] || echo "Android's hint about the full screen lies over it. Once: adb shell settings put secure immersive_mode_confirmations confirmed"; echo "STOPPED: the test page is not in front"; exit 1; }
set_ 3 7; logcat -c
press $UP; ok "one press is one step" "$(vol 3)" 8; ok "the bar is there" "$(win GlassVolume)" 1; ok "HyperOS's own is not" "$(win VolumePanelDialog)" 0; ok "and the app hears nothing of it" "$(said HilariOSBell 'got key [0-9]+')" ""
press $DOWN; ok "one step back" "$(vol 3)" 7; sleep 2.2; ok "it goes by itself" "$(win GlassVolume)" 0
input tap 985 700; sleep 0.3; ok "then the app has that place again" "$(said HilariOSBell 'the page got a touch')" "the page got a touch"
hold $DOWN; sleep 1.7; let_ $DOWN; sleep 0.3; ok "held down: silent" "$(vol 3)" 0; ok "and the phone still rings as before" "$(settings get global mode_ringer </dev/null)" "$bell"
hold $UP; sleep 0.9; let_ $UP; sleep 0.3; a=$(vol 3); sleep 0.6; ok "let go: it stops at once" "$(vol 3)" "$a"; [ "$a" -gt 3 ] && [ "$a" -lt 14 ] && echo "ok  held up for 0.9 s: $a" || echo "WRONG  held up for 0.9 s: $a"
set_ 3 15; sleep 0.3; press $UP; press $UP; ok "nothing beyond the end" "$(vol 3)" 15; sleep 2.2
set_ 3 8; sleep 0.2; logcat -c; press $DOWN; input swipe 985 720 985 870 300; sleep 0.3; a=$(vol 3); [ "$a" -lt 5 ] && [ "$a" -gt 0 ] && echo "ok  a finger pulls it down: $a" || echo "WRONG  a finger pulls it down: $a"
ok "the app does not feel that finger" "$(said HilariOSBell 'the page got a touch')" ""; input swipe 985 720 1075 725 90; sleep 0.6; ok "pushed to the edge it goes" "$(win GlassVolume)" 0; ok "without a change" "$(vol 3)" "$a"
page --es play call; press $DOWN; press $UP; press $DOWN; b=$(vol 0); ok "in a call: the call, one step" "$b" $((call-1)); ok "not the music" "$(dev speaker)" "$a"; press $UP; ok "and back" "$(vol 0)" "$call"; page --es play none
sleep 1.6; page --es play cast; logcat -c; press $UP; sleep 0.4; ok "casting: the other device, a sixteenth" "$(said HilariOSBell 'far away: [0-9]+')" "far away: 14"; ok "not the phone" "$(vol 3)" "$a"; hold $UP; let_ $UP; sleep 0.05; hold $UP; let_ $UP; sleep 0.8; ok "two quick ones count twice" "$(said HilariOSBell 'far away: [0-9]+')" "far away: 18"
sleep 1.6; page --es play alarm; logcat -c; press $DOWN; ok "an alarm sounds: the key is not for us" "$(said HilariOSBell 'got key [0-9]+')" "got key 25"; page --es play ring; logcat -c; press $UP; ok "it rings: the same" "$(said HilariOSBell 'got key [0-9]+')" "got key 24"; ok "no bar" "$(win GlassVolume)" 0
# another device in the middle of it. It has a volume of its own; what was meant for the first one must not reach it, and the other way round.
page --es play media; set_ 3 9; cmd audio set-device-volume 3 3 32768 </dev/null >/dev/null 2>&1; sleep 0.3; logcat -c; hold $UP; sleep 0.05; let_ $UP; (CLASSPATH=/data/local/tmp/route.jar app_process / Route 2600 </dev/null >/dev/null 2>&1) & sleep 1.5; ok "another device: the bar shows its volume" "$(said HilariOS 'volume bar 3 on [0-9]+: [0-9]+ of 15')" "volume bar 3 on 25: 3 of 15"
press $UP; ok "a press counts from there" "$(vol 3)" 4; sleep 1.9; ok "the first one is as it was, one step up" "$(vol 3)" 10; ok "and the other one kept its own" "$(dev remote_submix)" 4
sleep 1.2; cmd audio set-device-volume 3 3 32768 </dev/null >/dev/null 2>&1; set_ 3 13; press $DOWN; input motionevent DOWN 985 720; (CLASSPATH=/data/local/tmp/route.jar app_process / Route 2600 </dev/null >/dev/null 2>&1) & sleep 1.5; input motionevent MOVE 985 705; sleep 0.1; input motionevent MOVE 985 690; sleep 0.4; a=$(vol 3); input motionevent UP 985 690
[ "$a" -ge 3 ] && [ "$a" -le 5 ] && echo "ok  a finger rests on it, another device comes: it goes on from there ($a)" || echo "WRONG  a finger rests on it, another device comes: $a instead of 3 to 5"; sleep 1.9; ok "and the first one stays" "$(vol 3)" 12
hold $DOWN; sleep 0.7; am start -n io.github.mehdii000.hilarios.bell/.Page --es play alarm </dev/null >/dev/null 2>&1; sleep 0.5; a=$(vol 3); sleep 0.5; b=$(vol 3); let_ $DOWN; ok "held while an alarm begins: it ends there" "$b" "$a"; [ "$a" -gt 0 ] && echo "ok  before the end ($a)" || echo "WRONG  it went to the end"
page --es play none; input keyevent 3; sleep 1.6; set_ 3 6; press $UP; ok "on the home screen" "$(vol 3) $(win GlassVolume)" "7 1"; sleep 2
press $UP; press $DOWN; input swipe 960 6 960 900 150; sleep 0.9; ok "Control Centre is open" "$(win GlassControl)" 1; press $UP; press $UP; ok "there the keys move its slider" "$(vol 3)" 9; ok "without a second bar" "$(win GlassVolume)" 0; input tap 540 2060; sleep 0.8
[ "$(logcat -d -b crash </dev/null | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
