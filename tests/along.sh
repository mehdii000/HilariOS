# From app to app along the bottom bar, as on an iPhone: right = the app before, left = back again, the order stays until an app is touched. Runs on the phone, about 45 seconds:  tests/on_phone.sh along
# Opens only Settings, Clock and Calculator. Meanwhile the cards show only these (file "cards").
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; bad=0; printf 'com.android.settings\ncom.android.deskclock\ncom.miui.calculator\n' > $F/cards; trap 'rm -f $F/cards; input keyevent 3' EXIT
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
front(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][a-z0-9.]+/' | head -1 | tr -d /; }
sheet(){ dumpsys window windows | grep -A25 'GlassStage}' | grep -m1 -oE 'mViewVisibility=0x[0-9a-f]+' | sed 's/.*=0x8/gone/;s/.*=0x0/VISIBLE/'; }
C=com.miui.calculator; K=com.android.deskclock; S=com.android.settings; o(){ am start -n "$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $1 | tail -1)" >/dev/null 2>&1; sleep 1.3; }
right(){ input swipe 300 2385 820 2375 ${1:-130}; sleep ${2:-1.1}; }; left(){ input swipe 780 2385 260 2375 ${1:-130}; sleep ${2:-1.1}; }
# Only ever the empty title area, and only of the app that has to be there: in the middle of Clock lie the owner's alarms
touch(){ [ "$(front)" = "$1" ] && input tap 540 180 || echo "WRONG  no tap: $(front) is in front instead of $1"; sleep 0.4; }
row(){ o $C; o $K; o $S; sleep 1; touch $S; }   # oldest to newest: Calculator, Clock, Settings
row; row
right; ok "right: the app before" "$(front) $(sheet)" "$K gone"
right; ok "right again: the one before that, not back" "$(front) $(sheet)" "$C gone"
left; ok "left: the one after" "$(front) $(sheet)" "$K gone"
left; ok "left again: where it began" "$(front) $(sheet)" "$S gone"
left; ok "nothing comes after the newest" "$(front) $(sheet)" "$S gone"
right; touch $K; sleep 0.4; right; ok "an app that was touched is the newest: right leads back" "$(front) $(sheet)" "$S gone"
touch $S; right 130 0.12; right 130 1.3; ok "twice in a row without waiting: two apps on" "$(front) $(sheet)" "$C gone"
row; input swipe 300 2385 520 2380 700; sleep 0.9; ok "a short, slow push goes back" "$(front) $(sheet)" "$S gone"
input swipe 300 2385 960 2380 900; sleep 1.1; ok "a long, slow one goes on" "$(front) $(sheet)" "$K gone"
row; input motionevent DOWN 300 2385; for x in 420 560 700; do input motionevent MOVE $x 2380; done; for x in 560 420 330; do input motionevent MOVE $x 2380; done; input motionevent UP 325 2380; sleep 0.9; ok "there and back again" "$(front) $(sheet)" "$S gone"
row; input motionevent DOWN 300 2385; for x in 380 470 560; do input motionevent MOVE $x 2380; done; sleep 0.06; input motionevent UP 560 2380; sleep 1.1; ok "a short push that rests before it lifts, as real fingers do" "$(front) $(sheet)" "$K gone"
row; input motionevent DOWN 300 2385; for x in 500 800 640 500; do input motionevent MOVE $x 2380; done; sleep 0.05; input motionevent UP 500 2380; sleep 1.1; ok "quickly there, then back and rest: it stays" "$(front) $(sheet)" "$S gone"
row; right
input keyevent 3; sleep 1; right; ok "from the home screen: the last app" "$(front) $(sheet)" "$K gone"
input keyevent 3; sleep 1; left; ok "and left does nothing there" "$(front) $(sheet)" "io.github.mehdii000.hilarios gone"
input swipe 300 2385 480 2380 600; sleep 1; ok "a short push from there stays at home" "$(front) $(sheet)" "io.github.mehdii000.hilarios gone"
row; input motionevent DOWN 300 2385; for x in 420 560 640; do input motionevent MOVE $x 2380; done; for y in 2200 2000 1900 1880; do input motionevent MOVE 650 $y; done; sleep 0.35; input motionevent UP 650 1880; sleep 1; w=$(sheet); input keyevent 3; sleep 0.9; ok "sideways, then up and rest: the cards" "$w $(front) $(sheet)" "VISIBLE io.github.mehdii000.hilarios gone"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  a crash"
exit $bad
