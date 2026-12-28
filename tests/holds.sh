# A long press that is not quite on a button: it means the button next to it, never arranging. Arranging only begins where nothing is near. Runs on the phone, about 35 seconds:  tests/on_phone.sh holds
# Nothing is switched, and that is checked too: a finger that is let go between two buttons must not press one.
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || echo "WRONG  $1: '$2' instead of '$3'"; }
all(){ for s in "system accelerometer_rotation" "global mode_ringer" "global zen_mode" "global low_power" "global wifi_on" "global bluetooth_on" "global mobile_data" "global airplane_mode_on" "global torch_state" "system screen_brightness"; do settings get $s; done | tr '\n' ' '; }
away(){ n=0; while [ "$(is)" = 1 ] && [ $n -lt 5 ]; do input tap 540 2060; sleep 0.7; n=$((n+1)); done; }   # first out of a menu or of arranging, then the panel
hold(){ away; input swipe 960 6 960 900 150; sleep 0.9; [ "$(is)" = 1 ] || { echo "STOPPED: the panel did not open"; exit 1; }; logcat -c; input swipe $2 $3 $2 $3 720; sleep 0.4; ok "$1" "$(logcat -d -s HilariOS:I | grep -oE 'page [0-9]+$|arranging$' | tail -1)" "$4"; }
trap away EXIT; input keyevent 3; sleep 0.6; b=$(all)
hold "the glass between the four connections" 308 567 "page 1"
hold "the corner of that block" 118 377 "page 1"
hold "between Rotation Lock and Silent: only Silent has a menu" 308 915 "page 10"
hold "between two rows: Do Not Disturb" 192 1031 "page 5"
hold "between Flashlight and Timer: only the Timer has a menu" 308 1379 "page 8"
hold "where four of them meet" 308 1495 "page 8"
hold "beside the grid, at the edge of the screen" 60 1147 "page 5"
hold "a button itself, as ever" 424 1379 "page 8"
hold "above the grid: nothing" 540 250 ""
hold "a free cell below them: arranging" 424 1843 "arranging"
hold "free place further down: arranging" 540 2060 "arranging"
away; ok "nothing was switched" "$(all)" "$b"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
