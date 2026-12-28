# Runs on the phone: does every way in and out of the app switcher end where it should? Uses only Settings, Clock and Calculator.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; bad=0; printf 'com.android.settings\ncom.android.deskclock\ncom.miui.calculator\n' > $F/cards; trap 'rm -f $F/cards; input keyevent 3' EXIT   # only these cards are shown: step 11 throws one away
st(){ g="$(dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][a-z0-9.]+/' | head -1) $(dumpsys window windows | grep -A25 'GlassStage}' | grep -m1 -oE 'mViewVisibility=0x[0-9a-f]+' | sed 's/.*=0x8/gone/;s/.*=0x0/VISIBLE/')"; case "$g" in *".$2/ gone") echo "ok  $1";; *) echo "WRONG  $1: '$g' instead of $2 and gone"; bad=1;; esac; }
C=$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.miui.calculator | tail -1); K=$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.android.deskclock | tail -1)
o(){ am start -n $1 >/dev/null 2>&1; sleep 1; }; set_(){ am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1; }; home(){ input keyevent 3; sleep 0.8; }
at(){ cat /sdcard/Android/data/io.github.mehdii000.hilarios/files/layout.txt 2>/dev/null | awk -v p="$1/" -v d="$2" '/^page/{n++;next} index($0,p)==1{print 159+254*$(NF-1),232+264*$NF,n;k=1;exit} match($0,/^folder=[^\/]* [0-3] [0-6] /){h=substr($0,1,RLENGTH);m=split(h,w," ");c=split(substr($0,RLENGTH+1),a,",");for(i=1;i<=3&&i<=c;i++)if(index(a[i],p)==1){print 187+254*w[m-1]+(i==2?194:0),260+264*w[m]+(i==3?194:0),n;k=1;exit}} END{if(!k)print d}'; }   # where an app lies on the home screen: x y page. Every phone has its own order. The second word: what to say when no icon was ever moved
at com.android.settings '159 760 1' > /data/local/tmp/at; read -r SX SY SP < /data/local/tmp/at; rm -f /data/local/tmp/at; [ "$SP" = 1 ] || echo "Settings is not on page 1: step 9 will say something else"
up(){ input motionevent DOWN 540 2385; for y in 2310 2220 2120 2030 1950 1890 1855 1845; do input motionevent MOVE 540 $y; done; sleep 0.3; }
hold(){ up; input motionevent UP 540 1845; sleep ${1:-0.9}; }
o $K; sleep 1.5; set_; sleep 1.5; o $K; set_   # twice: the first start after a restart takes longer than a second, and one late app shifts every step below
hold; input tap 400 1300; sleep 1; st "1 tap the previous app" deskclock
hold; input tap 1000 1300; sleep 0.9; st "2 tap the app you came from" deskclock
hold; input swipe 540 2385 540 1900 120; sleep 1.1; st "3 swipe the bar up in the cards" hilarios
hold; input tap 400 1300; sleep 1; st "4 from the home screen, tap the first" deskclock
hold 0.05; input tap 400 1300; sleep 1.1; st "5 tap the front card while it settles" deskclock
up; for y in 1950 2100 2250 2340; do input motionevent MOVE 540 $y; done; input motionevent UP 540 2375; sleep 0.9; st "6 hold, then back down" deskclock
up; for y in 1700 1500 1250; do input motionevent MOVE 540 $y; done; input motionevent UP 540 1150; sleep 1.1; st "7 hold, then carry on up" hilarios
hold; home; st "8 home key in the cards" hilarios
hold; input tap 540 2230; input tap $SX $SY; sleep 1.3; st "9 leave, tap an icon straight away" settings
hold; o $C; sleep 0.3; st "10 another app comes up by itself" calculator
hold; input swipe 1000 1400 1000 400 110; sleep 1.2; input tap 540 2230; sleep 1; st "11 throw away the app in front, leave" hilarios
exit $bad
