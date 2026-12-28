# Pulls at the top right corner in every way that once led to HyperOS's own panel, or to nothing. Runs on the phone, about 50 seconds:  adb shell sh < tests/pull.sh
# Each line must say "ours=1". "<-- HYPEROS" or "<-- nothing" is a mistake. Opens only Settings.
ours(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
foc(){ dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -oE 'u0 .*}' | cut -c4-60; }
w(){ sleep 0.6; o=$(ours); f=$(foc); case "$f" in *Shade*|*ontrol*|*anel*) x="<-- HYPEROS";; *) x=;; esac; [ $o = 0 ] && [ -z "$x" ] && x="<-- nothing"; echo "ours=$o focus=$f $x"; }
C(){ [ "$(ours)" = 0 ] || { input swipe 540 2100 540 1500 100; sleep 0.6; }; case "$(foc)" in *Shade*|*ontrol*|*Dialog*) input keyevent KEYCODE_BACK; sleep 0.6;; esac; [ "$(ours)" = 0 ] || echo "   (still open)"; sleep 0.5; }
P(){ input swipe 960 6 960 900 150; }
input keyevent KEYCODE_HOME; sleep 0.8; C
echo "1 plain pull:            $(P; w)"; C
echo "2 tap, then pull:        $(input tap 960 40; P; w)"; C
echo "3 short pull, then pull: $(input swipe 960 6 960 16 40; P; w)"; C
echo "4 sideways, then pull:   $(input swipe 1000 30 900 32 60; P; w)"; C
echo "5 very quick flick:      $(input swipe 960 6 960 500 30; w)"; C
echo "6 from y=97:             $(input swipe 960 97 960 900 150; w)"; C
echo "7 slanted to the left:   $(input swipe 1040 10 600 500 200; w)"; C
echo "8 closing, then pull:    $(P; sleep 0.5; input swipe 540 2100 540 1500 60; P; w)"; C
echo "9 just right of the middle: $(input swipe 556 6 556 800 150; w)"; C
echo "10 at x=700:            $(input swipe 700 6 700 800 150; w)"; C
echo "11 two taps, then pull: $(input tap 900 30; input tap 900 30; P; w)"; C
am start -W --activity-clear-task -a android.settings.SETTINGS >/dev/null 2>&1
echo "12 right after app start: $(P; w)"; C
echo "13 in an app:            $(P; w)"; C
echo "14 while going home:     $(input swipe 540 2390 540 1500 100; P; w)"; C
