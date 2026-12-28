# The small menus behind a longer touch in the control centre: they open instead of any page of HyperOS, an unsteady finger switches nothing, what is in them works, and all is put back. Runs on the phone, about 45 seconds:  adb shell sh < tests/menus.sh
# Bluetooth itself is never switched and no device is connected or disconnected: somebody may be listening to music.
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
foc(){ dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -oE 'u0 .*}' | cut -c4-90 | tr -d '}'; }
page(){ logcat -d -s HilariOS:I | grep -oE "page [0-9]+$" | grep -oE "[0-9]+" | tail -1; }
ring(){ dumpsys audio | grep -m1 -i "ringer mode (external)\|mode (external)" | grep -oE "[A-Z]+$|[0-9]+$"; }
pull(){ [ "$(is)" = 0 ] || { input swipe 40 2300 40 1500 90; sleep 0.6; }; input keyevent 3; sleep 0.6; input swipe 960 6 960 900 150; sleep 0.75; [ "$(is)" = 1 ] || { echo "STOPPED: the panel did not open"; exit 1; }; logcat -c; }
tap(){ [ "$(is)" = 1 ] || { echo "STOPPED: the panel is not open"; exit 1; }; input tap $1 $2; }
hold(){ pull; input swipe $1 $2 ${3:-$1} ${4:-$2} 560; sleep 0.7; }
ok(){ [ "$2" = "$3" ] && echo "ok  $1: $2" || echo "WRONG  $1: $2 instead of $3"; }
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files/feel; f0=$(cat $F 2>/dev/null); rm -f $F; sleep 2.2   # begins at Strong; what was there comes back
b0=$(settings get global bluetooth_on); r0=$(settings get global mode_ringer); p0=$(settings get global low_power)
trap 'rm -f $F; [ -z "$f0" ] || echo $f0 > $F; settings put global low_power $p0; [ "$(settings get global mode_ringer)" = "$r0" ] || cmd audio set-ringer-mode $([ "$r0" = 2 ] && echo NORMAL || echo VIBRATE) >/dev/null 2>&1; ok "put back (Bluetooth, sound, low power)" "$(settings get global bluetooth_on) $(settings get global mode_ringer) $(settings get global low_power)" "$b0 $r0 $p0"; [ "$(is)" = 0 ] || input swipe 40 2300 40 1500 90; sleep 0.5; input keyevent 3' EXIT
hold 442 689; ok "Bluetooth, its menu" "$(page)$(is)" 91; ok "the app behind stays" "$(foc)" io.github.mehdii000.hilarios/io.github.mehdii000.hilarios.Home; tap 540 2100; sleep 0.6; ok "a tap beside it goes back to the panel" "$(is)" 1
pull; input motionevent DOWN 442 689; sleep 0.6; input motionevent MOVE 700 660; input motionevent MOVE 880 642; input motionevent UP 880 642; sleep 0.8; ok "finger slides onto the switch: nothing happens" "$(page)$(settings get global bluetooth_on)" "9$b0"
hold 220 480; ok "the connections" "$(page)" 1; tap 800 800; sleep 0.7; ok "Bluetooth, beside its switch" "$(page)$(is)" 91
hold 220 689; sleep 0.6; ok "Wi-Fi, its list" "$(page)$(is)" 121; ok "the app behind stays" "$(foc)" io.github.mehdii000.hilarios/io.github.mehdii000.hilarios.Home; tap 540 2100; sleep 0.6; ok "a tap beside it goes back to the panel" "$(is)" 1
hold 330 875; ok "Silent, its menu" "$(page)" 10; if [ "$r0" = 2 ]; then tap 540 944; sleep 0.7; ok "Vibrate" "$(settings get global mode_ringer)" 1; tap 540 720; sleep 0.7; ok "Ring" "$(settings get global mode_ringer)" 2; fi
for w in 80 0 100; do tap 540 1392; sleep 0.8; ok "Haptics, next step" "$(cat $F)" $w; done; tap 540 1168; sleep 0.8; ok "Ringtone Volume" "$(page)" 3
hold 656 1611; ok "Low Power, its menu" "$(page)" 11; tap 540 940; sleep 0.9; ok "switched" "$(settings get global low_power)" $((1-p0)); tap 540 940; sleep 0.9; ok "and back" "$(settings get global low_power)" $p0
hold 424 1379; ok "Timer, its menu" "$(page)" 8; hold 888 1379; ok "Camera, its menu" "$(page)" 6; hold 192 1147; ok "Do Not Disturb, its menu" "$(page)" 5; pull; tap 968 100; sleep 0.8; ok "the button at the top right: ours" "$(page)$(is)" 131
