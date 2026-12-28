# Runs on the phone. Late frames while the enlarged views of the control centre grow and shrink (connections, large slider, player, timer dial): adb shell sh < tests/big_hitch.sh > out, then hitch.py <name> GlassControl < out
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
input keyevent KEYCODE_HOME; sleep 0.8; input swipe 960 6 960 800 150; sleep 0.8; [ "$(is)" = 1 ] || { echo "@@@"; echo "STOPPED: not open" >&2; exit 1; }
one(){ input swipe $2 $3 $2 $3 430; sleep 0.42; f "$1grow"; sleep 0.25; input tap $4 $5; sleep 0.42; f "$1shrink"; sleep 0.3; }
n=0; while [ $n -lt ${1:-3} ]; do n=$((n+1)); one net 220 480 540 2050; one light 656 1000 100 2050; one player 640 460 540 2100; input tap 424 1379; sleep 0.45; f dialgrow; sleep 0.2; input tap 540 2050; sleep 0.42; f dialshrink; sleep 0.3; done
[ "$(is)" = 1 ] || echo "STOPPED: it closed on the way" >&2; input swipe 40 2300 40 1500 90
