# Cards of apps the owner has locked: behind glass, never sharp, and they open like any other. Runs on the phone, about 45 seconds:  tests/on_phone.sh pane
# Only pretends that Clock is locked (a line in the file "cards", Deck.locked), Xiaomi's own app lock is not touched. What can still be made out in such a card shows tests/frost.sh.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; bad=0; K=com.android.deskclock; C=com.miui.calculator; H=io.github.mehdii000.hilarios; printf "$K\n$C\nlocked $K\n" > $F/cards; touch $F/quiet; trap 'rm -f $F/cards $F/quiet; input keyevent 3' EXIT
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
front(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][a-z0-9.]+/' | head -1 | tr -d /; }
sheet(){ dumpsys window windows | grep -A25 'GlassStage}' | grep -m1 -oE 'mViewVisibility=0x[0-9a-f]+' | sed 's/.*=0x8/gone/;s/.*=0x0/VISIBLE/'; }
o(){ am start -n "$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $1 | tail -1)" >/dev/null 2>&1; sleep 1.2; }
said(){ logcat -d -s HilariOS:I -T "$T" | grep -c "$1"; }; mark(){ T=$(date '+%m-%d %H:%M:%S.000'); sleep 1; }
up(){ input motionevent DOWN 540 2385; for y in 2310 2220 2120 2030 1950 1890 1855 1845; do input motionevent MOVE 540 $y; done; sleep 0.3; }; cards(){ up; input motionevent UP 540 1845; sleep 0.9; }
card(){ [ "$(sheet)" = VISIBLE ] && return 0; echo "WRONG  no cards, step left out: $1"; bad=1; return 1; }
bare(){ logcat -d -s HilariOS:I -T "$T" | grep -o 'sharp pictures of locked apps: [0-9]*' | tail -1 | grep -o '[0-9]*$'; }
input keyevent 3; sleep 1; o $C; mark; o $K; cards; ok "a locked app is behind glass" "$(said 'locked app behind glass') $(sheet)" "1 VISIBLE"
ok "nothing sharp of it is kept while the cards are there" "$(bare)" 0
card "open it" && input tap 1000 1300; sleep 1.2; ok "a tap leads back into it" "$(front) $(sheet)" "$K gone"
cards; card "the other" && input tap 400 1300; sleep 1.3; ok "the other card opens" "$(front) $(sheet)" "$C gone"
mark; cards; card "the locked one" && input tap 400 1300; sleep 1.5; ok "opened from another app" "$(front) $(sheet)" "$K gone"
up; sleep 0.1; input motionevent UP 540 1845; input tap 780 1300; sleep 1.4; ok "tapped while the glass still forms" "$(front) $(sheet)" "$K gone"
mark; input swipe 540 2385 540 1500 110; sleep 1.2; ok "a quick swipe home: nothing sharp is kept either" "$(front) $(sheet) $(bare)" "$H gone 0"
o $K; mark; input swipe 300 2385 860 2380 140; sleep 1.4; ok "along the bar to the app before" "$(front) $(sheet) $(bare)" "$C gone 0"
input swipe 800 2385 240 2380 140; sleep 1.6; ok "and back into the locked one" "$(front) $(sheet)" "$K gone"
cards; card "opened again, swiped home at once" && input tap 1000 1300; sleep 0.3; input swipe 540 2385 540 1500 110; sleep 1.5; ok "a swipe home while it opens" "$(front) $(sheet)" "$H gone"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || { echo "WRONG  a crash"; bad=1; }
exit $bad
