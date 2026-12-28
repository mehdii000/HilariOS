# Runs on the phone. Android's own record of the last ~64 frames of the search: pulled open, tapped open, typing, scrolling with the keyboard leaving, and closing. Nothing is opened or switched. Feed it to: hitch.py <name> io.github.mehdii000.hilarios.Home
# adb shell sh < tests/spotlight_hitch.sh > out        (rounds: 4, about 45 seconds)
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
input keyevent 3; sleep 1; input keyevent 3; sleep 1; n=0; while [ $n -lt ${1:-4} ]; do n=$((n+1)); logcat -c
  input swipe 540 900 540 1400 250 & sleep 0.75; f "pull"; [ "$(logcat -d -s HilariOS:I | grep -c 'search open')" = 1 ] || { echo "@@@"; echo "STOPPED: the search did not open" >&2; exit 1; }
  sleep 0.5; input keyevent 4 & sleep 0.6; f "close"; sleep 0.6; input tap 540 1977 & sleep 0.65; f "tap"; sleep 0.6
  input text ca & sleep 0.45; f "typing"; sleep 0.4; input text l & sleep 0.4; f "typing"; sleep 0.3; input keyevent 67 & sleep 0.4; f "typing"; sleep 0.3; input swipe 540 1250 540 800 120 & sleep 0.7; f "scroll"; sleep 0.4; input keyevent 3; sleep 0.9; done
