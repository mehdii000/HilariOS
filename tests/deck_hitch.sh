# Runs on the phone. Prints Android's own record of the last ~64 frames after each part of the app switcher; feed it to hitch.py.
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
o(){ am start -n $1 >/dev/null 2>&1; sleep 1.2; }
up(){ input motionevent DOWN 540 2385; for y in 2310 2220 2120 2030 1950 1890 1855 1845; do input motionevent MOVE 540 $y; done; }
C=$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.miui.calculator | tail -1); K=$(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.android.deskclock | tail -1)
o $C; input swipe 540 2380 560 1500 150; sleep 0.9; o $K; input swipe 540 2380 560 1500 150; sleep 0.9; am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.2
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; printf 'com.android.settings\ncom.android.deskclock\ncom.miui.calculator\n' > $F/cards; trap 'rm -f $F/cards; input keyevent 3' EXIT   # only these cards are shown
n=0; while [ $n -lt ${1:-3} ]; do n=$((n+1))
 up; sleep 0.42; f deal; sleep 0.1; input motionevent UP 540 1845 & sleep 0.62; f settle; sleep 0.4
 input swipe 400 1300 800 1300 160 & sleep 0.68; f scroll; sleep 0.5; input swipe 800 1300 400 1300 160; sleep 0.8
 input tap 400 1300 & sleep 0.52; f pick; sleep 0.9
 up; sleep 0.35; input motionevent UP 540 1845; sleep 0.9; input swipe 540 2385 540 1900 120 & sleep 0.66; f leave; sleep 0.9
 up; sleep 0.45; f enter; input motionevent UP 540 1845; sleep 0.7; input tap 400 1300; sleep 1.2
 # along the bar to the app before and back, then the menu of a held card
 input swipe 300 2385 820 2375 130 & sleep 0.62; f along; sleep 0.7; input swipe 780 2385 260 2375 130; sleep 1
 up; sleep 0.35; input motionevent UP 540 1845; sleep 0.9; input swipe 400 1300 400 1300 900 & sleep 0.92; f menu; sleep 0.6; input tap 540 200; sleep 0.6; input keyevent 3; sleep 0.9; am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.2
done
