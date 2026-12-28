#!/usr/bin/env bash
# tests/hitch_run.sh <label>: counts late frames while Settings opens and closes, five times each (about 15 s). HilariOS must be the home screen.
cd "$(dirname "$0")/.." || exit 1; . tests/film/free.sh; S(){ timeout 14 adb shell "$@" </dev/null 2>&1; }; O=${OUT:-/tmp}/hitch_${1:-run}.txt
[ "$(timeout 5 adb get-state 2>/dev/null)" = device ] || { echo "Phone not found over USB."; exit 1; }
D="dumpsys SurfaceFlinger --frametimeline -all"; free || exit 1; read -r X Y P < <(at com.android.settings '159 760 1'); [ "$P" = 1 ] || { echo "Settings is not on page 1 of this phone: put it there, or change X and Y here."; exit 1; }; S "input keyevent 3; sleep 0.8; input keyevent 3; sleep 0.8"
F='f(){ dumpsys window displays 2>/dev/null | grep mCurrentFocus | grep -oE "[a-z0-9.A-Z]+/" | head -1; }; '   # looks at what is in front before every single tap
for i in 1 2 3 4 5; do echo "@@@open"; S "$F [ \"\$(f)\" = io.github.mehdii000.hilarios/ ] || exit 1; input swipe $X $Y $X $Y 80 & sleep 0.56; $D"; sleep 0.5; echo "@@@home"; S "$F [ \"\$(f)\" = com.android.settings/ ] || exit 1; input swipe 540 2385 580 1400 200 & sleep 0.78; $D"; sleep 0.6; done > "$O"; python3 -I tests/hitch.py "${1:-run}" < "$O"
