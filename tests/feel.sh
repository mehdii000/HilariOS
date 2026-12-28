# Does the finger feel something, and the right thing? Makes some gestures and asks Android which pulses the motor got (Buzz.java). For both kinds of motor, about 50 seconds; also with the strength at light and off, puts strength and arrangement back; opens only Settings:  adb shell sh < tests/feel.sh
# "dropped" says why Android did not play one: ignored_unsupported, ignored_background, ignored_for_settings ...
D=/sdcard/Android/data/io.github.mehdii000.hilarios/files; f0=$(cat $D/feel 2>/dev/null); a0=$(cat $D/control 2>/dev/null); bad=0; n=0; PRECISE=$(dumpsys vibrator_manager | grep -cE "upportedEffects ?= ?\[CLICK"); [ "$PRECISE" = 0 ] || PRECISE=1
trap 'rm -f $D/feel $D/control; [ -z "$f0" ] || echo $f0 > $D/feel; [ -z "$a0" ] || echo "$a0" > $D/control' EXIT
mark(){ at=$(date +%m-%d\ %H:%M:%S.%3N); }
new(){ dumpsys vibrator_manager | grep "io.github.mehdii000.hilarios" | sed -E 's/^ *//; s/^startTime: ([0-9-]+ [0-9:.]+)/\1/' | awk -v a="$at" '$1" "$2 >= a && !seen[$1" "$2]++' | sort; }   # newer Androids list each one twice, and not in order
got(){ if [ $PRECISE = 1 ]; then sed -E 's/, scale:.*//; s/.*originalEffect//' | grep -oE "(effect|Prebaked)=[A-Z_]+" | sed "s/.*=//"; else grep finished | sed -E 's/.*played: //; s/[|] original.*//' | grep -oE "Step=[0-9]+ms[(, ]+amplitude=[0-9.]+" | grep -v "amplitude=0.0" | grep -oE "[0-9]+ms"; fi | tr '\n' ' ' | sed 's/ $//'; }
# say <what> <on a precise motor> <on a simple one, in ms>
say(){ n=$((n+1)); w=$2; [ $PRECISE = 1 ] || w=$3; l=$(new); g=$(echo "$l" | got); d=$(echo "$l" | grep -oE "ignored_[a-z_]+" | sort -u | tr '\n' ' '); if [ "$g" = "$w" ] && [ -z "$d" ]; then echo "ok  $1: ${g:-nothing, as it should be}"; else echo "WRONG  $1: got '$g' instead of '$w', dropped: '$d'"; bad=$((bad+1)); fi; mark; }
pull(){ input keyevent 3; sleep ${1:-1}; mark; input swipe 960 6 960 900 150; sleep 0.8; }; shut(){ input swipe 40 2300 40 1500 90; sleep 0.7; mark; }
rm -f $D/feel $D/control; pull 2.2; shut; pull; say "the control centre is pulled down" CLICK 56ms
input swipe 656 1000 656 1000 560; sleep 0.5; say "a long press" HEAVY_CLICK 70ms
input tap 540 2200; sleep 1; mark; input tap 192 1379; sleep 0.6; say "a button" CLICK 56ms; input tap 192 1379; sleep 0.6; mark
input tap 258 100; sleep 0.8; say "arranging begins" HEAVY_CLICK 90ms
input swipe 192 1379 192 1379 60; sleep 0.5; say "a tap on something meanwhile" "" ""
input tap 540 2330; sleep 0.5; mark; input tap 540 2050; sleep 0.8; mark; shut
# a panel without a single free place
printf 'links 0 0 2 2\nmusic 2 0 2 2\nlight 0 2 1 2\nsound 1 2 1 2\ntorch 2 2 2 2\ntimer 0 4 2 2\ncamera 2 4 2 2\nsaver 0 6 2 2\nauto 2 6 2 2\n' > $D/control; pull; shut; pull; input tap 258 100; sleep 0.8; input tap 540 2262; sleep 0.9; mark; input tap 192 352; sleep 0.9; say "no room for another one" "CLICK CLICK CLICK" "50ms 50ms 50ms"; input keyevent 3; sleep 0.6; shut
rm -f $D/control; pull; shut
am start -W -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; mark
input swipe 540 2394 540 1300 130; sleep 1; say "an app goes home" "" ""
am start -W -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.8; mark
input swipe 2 1200 420 1200 260; sleep 0.8; say "the back gesture from the edge" TICK 42ms
echo 80 > $D/feel; pull 2.2; shut; pull; say "light: the control centre is pulled down" TICK 45ms; shut
rm -f $D/feel; echo 0 > $D/feel; pull 2.2; shut; pull; say "off: the control centre is pulled down" "" ""; shut
input keyevent 3; echo "$((n-bad)) of $n"
