# Runs on the phone. Android's own record of the last ~64 frames after the control centre opens and closes, on the home screen and over Settings; feed it to: hitch.py <name> GlassControl
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
top(){ dumpsys window displays 2>/dev/null | grep mCurrentFocus | grep -oE "[a-z0-9.A-Z]+/" | head -1; }
go(){ [ "$(top)" = "$2" ] || { echo "@@@"; echo "STOPPED: $2 is not in front" >&2; exit 1; }; input swipe 960 6 960 800 170 & sleep 0.72; f "$1open"; sleep 0.3; input swipe 540 2000 540 1400 110 & sleep 0.55; f "$1close"; sleep 0.35; }
input keyevent KEYCODE_HOME; sleep 1; n=0; while [ $n -lt ${1:-5} ]; do n=$((n+1)); go home io.github.mehdii000.hilarios/; done
am start --activity-clear-task -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.4; n=0; while [ $n -lt ${1:-5} ]; do n=$((n+1)); go app com.android.settings/; done; input keyevent KEYCODE_HOME
