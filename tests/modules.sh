# Arranging the control centre: plus, move, make bigger and smaller, take away, add, an app, back to the first arrangement, and a file with nonsense in it. Runs on the phone, about 45 seconds:  adb shell sh < tests/modules.sh
# The owner's own arrangement is put aside and comes back at the end. Nothing is switched.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files/control; K=/sdcard/Android/data/io.github.mehdii000.hilarios/files/control.kept
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || echo "WRONG  $1: '$2' instead of '$3'"; }
at(){ grep "^$1 " $F 2>/dev/null | cut -d' ' -f2-; }
away(){ [ "$(is)" = 0 ] || { input tap 540 2350; sleep 0.5; input swipe 40 2300 40 1500 90; sleep 0.7; }; }
pull(){ away; input keyevent 3; sleep 0.5; input swipe 960 6 960 900 150; sleep 1; [ "$(is)" = 1 ] || { echo "STOPPED: the panel did not open"; exit 1; }; }
drag(){ input motionevent DOWN $1 $2; input motionevent MOVE $(($1+20)) $(($2+20)); sleep 0.1; input motionevent MOVE $((($1+$3)/2)) $((($2+$4)/2)); sleep 0.1; input motionevent MOVE $3 $4; sleep 0.25; input motionevent UP $3 $4; sleep 0.7; }
[ -e $F ] && [ ! -e $K ] && mv $F $K; rm -f $F
trap 'away; rm -f $F; [ -e $K ] && mv $K $F; input keyevent 3; sleep 0.4; input swipe 960 6 960 900 150; sleep 1; away' EXIT   # opened once more, so that the panel reads what is there now
pull; logcat -c; input tap 258 100; sleep 0.6; ok "the plus begins arranging" "$(logcat -d -s HilariOS:I | grep -c arranging)" 1
drag 192 1379 192 1843; ok "Flashlight moved to a free place" "$(at torch)" "0 6 1 1"
drag 656 1379 656 1611; ok "Calculator onto Low Power" "$(at calc)" "2 5 1 1"; [ -n "$(at saver)" ] && [ "$(at saver)" != "2 5 1 1" ] && echo "ok  which made room: $(at saver)" || echo "WRONG  Low Power: $(at saver)"
drag 252 1908 480 1908; ok "Flashlight wider" "$(at torch)" "0 6 2 1"; drag 484 1908 484 2140; ok "and big" "$(at torch)" "0 6 2 2"; drag 484 2140 250 1908; ok "and small again" "$(at torch)" "0 6 1 1"
n=$(wc -l < $F); input tap 122 1777; sleep 0.8; ok "the minus takes it away" "$(at torch)$(wc -l < $F)" $((n-1))
input tap 540 2262; sleep 0.9; input tap 192 352; sleep 1; ok "the first one of the list is on the panel" "$(wc -l < $F)" $n; echo "    it is: $(tail -1 $F)"
input tap 540 2262; sleep 0.9; for i in 1 2 3 4 5 6 7 8 9 10; do input swipe 540 1900 540 500 70; done; sleep 0.8; input swipe 540 1900 540 1000 200; sleep 0.9; for y in 2240 2210 2270; do input tap 540 $y; sleep 0.7; [ "$(at torch)" = "0 4 1 1" ] && break; done; ok "Reset to Default Layout" "$(at torch) $(at calc) $(at saver)" "0 4 1 1 2 4 1 1 2 5 1 1"
input tap 540 2100; sleep 0.6; ok "a tap on nothing ends it, the panel stays" "$(is)" 1
input swipe 540 2000 540 2000 700; sleep 0.5; ok "a long touch on nothing begins it too" "$(logcat -d -s HilariOS:I | grep -c arranging)" 2; away
printf 'links 0 0 2 2\nwifi 2 0 1 1\nnonsense 3 0 1 1\nlight 3 7 1 2\ncalc 99999999999 1 1 1\nturn 2147483647 0 1 1\nmoon 0 2 9 9\napp:not.there/.At 3 3 1 1\n\n' > $F; pull; input tap 258 100; sleep 0.5; drag 192 915 656 1379; ok "nonsense in the file: what makes sense stays, never both Wi-Fi" "$(grep -vc '^app:' $F) $(at moon) $(at wifi)" "2 2 4 2 1 "
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
