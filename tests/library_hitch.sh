# Runs on the phone. Android's own record of the last ~64 frames after each motion of the App Library; feed it to: hitch.py <name> hilarios.Home
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
input keyevent KEYCODE_HOME; sleep 0.9; for i in 1 2; do input swipe 900 1300 200 1300 150; sleep 0.55; done
# a tap on a group only if the picture behind it is really the home screen and nothing else opened
is(){ dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q "$1/" || { echo "@@@"; echo "STOPPED: $1 is not in front" >&2; exit 1; }; }
n=0; while [ $n -lt ${1:-3} ]; do n=$((n+1))
 input swipe 900 1300 300 1300 160 & sleep 0.62; f 1enter; sleep 0.3
 input swipe 540 1900 540 1000 140 & sleep 0.7; f 2grid; sleep 0.6; input swipe 540 700 540 2100 100; sleep 1.1
 input tap 890 1790 & sleep 0.56; f 3open; is io.github.mehdii000.hilarios; sleep 0.4; input swipe 3 1000 500 1000 100 & sleep 0.6; f 4close; sleep 0.4
 input swipe 540 700 540 1500 140 & sleep 0.62; f 5list; sleep 0.4
 input swipe 540 1900 540 900 120 & sleep 0.68; f 6lines; sleep 0.6; input swipe 3 1000 500 1000 100; sleep 0.7
 input swipe 300 1300 900 1300 160 & sleep 0.62; f 7leave; sleep 0.4
done
