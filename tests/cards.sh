# The cards themselves: the menu of a held card, Close All, throwing away, beginning afresh, the page for Force Stop. Runs on the phone, about 60 seconds:  tests/on_phone.sh cards
# Opens only Settings, Clock, Calculator and HilariOS Bell (tests/bell.sh install). Meanwhile the cards show only these (file "cards"), so Close All never touches a card of the owner's. Two fingers at once: tests/film (the shell has only one).
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; bad=0; S=com.android.settings; K=com.android.deskclock; C=com.miui.calculator; H=io.github.mehdii000.hilarios; B=io.github.mehdii000.hilarios.bell; printf "$S\n$K\n$C\n$B\n" > $F/cards; trap 'rm -f $F/cards; input keyevent 3' EXIT
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
front(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][a-z0-9.]+/' | head -1 | tr -d /; }
sheet(){ dumpsys window windows | grep -A25 'GlassStage}' | grep -m1 -oE 'mViewVisibility=0x[0-9a-f]+' | sed 's/.*=0x8/gone/;s/.*=0x0/VISIBLE/'; }
o(){ am start -n "$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $1 | tail -1)" >/dev/null 2>&1; sleep 1.2; }
said(){ logcat -d -s HilariOS:I -T "$T" | grep -c "$1"; }; mark(){ T=$(date '+%m-%d %H:%M:%S.000'); sleep 1; }
# Every touch that is meant for a card first looks whether the cards are there: otherwise it would land in an app or on the home screen
card(){ [ "$(sheet)" = VISIBLE ] && return 0; echo "WRONG  no cards, step left out: $1"; bad=1; return 1; }
cards(){ input motionevent DOWN 540 2385; for y in 2310 2220 2120 2030 1950 1890 1855 1845; do input motionevent MOVE 540 $y; done; sleep 0.3; input motionevent UP 540 1845; sleep 0.9; }
menu(){ card menu && input swipe $1 1300 $1 1300 700; sleep 0.5; }; 
# Where Settings lies on the home screen: x y page (as in deck.sh). Every phone has its own order
at(){ awk -v p="$1/" '/^page/{n++;next} index($0,p)==1{print 159+254*$(NF-1),232+264*$NF,n;exit}' $F/layout.txt 2>/dev/null; }; at $S > /data/local/tmp/at; read -r SX SY SP < /data/local/tmp/at; rm -f /data/local/tmp/at
icon(){ [ "$(front) $(sheet)" = "$H gone" ] && input tap $SX $SY || { echo "WRONG  not at home: no tap"; bad=1; }; sleep 1.4; }
o $C; o $K; o $S; mark
cards; menu 400; ok "holding a card: its menu" "$(said 'menu of a card') $(sheet)" "1 VISIBLE"
card "beside" && input tap 540 200; sleep 0.7; ok "a tap beside it closes only the menu" "$(sheet) $(said 'cards go')" "VISIBLE 0"
menu 400; card "slide off" && input swipe 540 1890 540 2300 250; sleep 0.5; ok "slid off a row: nothing happens" "$(sheet) $(said 'cards go')" "VISIBLE 0"
card "back" && input tap 540 200; sleep 0.6; card "tap" && input tap 400 1300; sleep 1.2; ok "afterwards the cards work as ever" "$(front) $(sheet)" "$K gone"
input keyevent 3; sleep 0.8; mark
if [ "$SP" = 1 ]; then icon; input keyevent 3; sleep 1; ok "opened by its icon: it goes on where it was" "$(said 'begins afresh')" 0; cards; card "throw" && input swipe 400 1400 400 500 120; sleep 0.9; ok "thrown away: the other cards stay" "$(sheet) $(said 'threw a card away')" "VISIBLE 1"
input keyevent 3; sleep 1; icon; ok "its icon opens it afresh" "$(front) $(said 'begins afresh')" "$S 1"; input keyevent 3; sleep 1; icon; ok "only once" "$(front) $(said 'begins afresh')" "$S 1"; else echo "left out: Settings is not on page 1"; fi
if pm list packages | grep -q "$B$"; then o $K; am start -n $B/.Bell >/dev/null 2>&1; sleep 1; am broadcast --receiver-foreground -n $B/.Ring --es kind song >/dev/null; sleep 0.8; logcat -c; song(){ logcat -d -s HilariOSBell:I | grep -c "$1"; }
cards; card "throw another" && input swipe 400 1400 400 500 120; sleep 0.9; ok "another card is thrown away: the song goes on" "$(song paused) $(song stopped)" "0 0"
card "throw the player" && input swipe 1000 1400 1000 400 110; sleep 1; n=$(($(song paused) + $(song stopped))); ok "its own card: the song ends" "$([ $n -gt 0 ] && echo yes || echo no)" yes; am broadcast --receiver-foreground -n $B/.Ring --es kind clear >/dev/null; input keyevent 3; sleep 1; mark; else echo "left out: no HilariOS Bell"; fi
o $C; o $K; o $S; mark; cards; card "short flick" && input swipe 400 1400 400 1110 60; sleep 0.9; ok "a short, quick flick is enough" "$(sheet) $(said 'threw a card away')" "VISIBLE 1"
card "slow push" && input swipe 400 1400 400 1000 700; sleep 0.9; ok "a slow push over the same way is not: the card comes back" "$(sheet) $(said 'threw a card away')" "VISIBLE 1"; input keyevent 3; sleep 1
o $C; o $S; cards; menu 400; card "force stop" && input tap 540 1890; sleep 1.6; p=$(front); ok "Force Stop opens the page of that app" "$([ "$p" = com.miui.securitycenter ] || [ "$p" = $S ] && echo yes || echo "$p") $(sheet)" "yes gone"
input keyevent 3; sleep 1; cards; menu 400; card "close all" && input tap 540 1998; sleep 1.6; ok "Close All: the home screen" "$(front) $(sheet) $(said 'all cards go')" "$H gone 1"
cards; ok "and no card is left" "$(front) $(sheet)" "$H gone"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || { echo "WRONG  a crash"; bad=1; }
exit $bad
