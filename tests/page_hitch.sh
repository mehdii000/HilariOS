# Runs on the phone. Android's own record of the last ~64 frames while the pages are swiped, and on the way to all apps, where the dock leaves with the last page; feed it to: hitch.py <name> io.github.mehdii000.hilarios.Home
# adb shell sh < tests/page_hitch.sh > out        (rounds: 4, needs at least two pages; about 25 seconds)
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
home(){ [ "$(dumpsys window displays 2>/dev/null | grep mCurrentFocus | grep -oE '[a-z0-9.A-Z]+/' | head -1)" = io.github.mehdii000.hilarios/ ] || { echo "@@@"; echo "STOPPED: the home screen is not in front" >&2; exit 1; }; }
go(){ home; input swipe $1 1000 $2 1000 170 & sleep 0.66; f "$3"; sleep 0.25; }
# reading the log and the record costs the phone time: a swipe straight after it shows late frames that are the fault of the test (hence the pause)
at(){ logcat -d -s HilariOS:I | grep -oE "page [0-9]+$" | tail -1 | cut -c6-; }
input keyevent KEYCODE_HOME; sleep 1.3; n=0; while [ $n -lt 4 ]; do n=$((n+1)); input keyevent KEYCODE_HOME; sleep 0.7; i=0; while [ $i -lt 6 ]; do i=$((i+1)); go 900 250 "to the next page"; [ "$(at)" = 0 ] && break; done; sleep 0.6; go 250 900 "back from all apps"; done; input keyevent KEYCODE_HOME
