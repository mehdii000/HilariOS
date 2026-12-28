# The Control Centre on the lock screen (70 seconds): quick flicks, 24 taps on the torch, a rest, leaving by itself. It LOCKS THE PHONE: ask its owner first, they need the PIN afterwards. Runs on the phone:  adb shell sh < tests/locked.sh
shut(){ input swipe 40 2300 40 1500 90; sleep 0.6; }; input keyevent 26; sleep 1.5
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
w(){ dumpsys power | grep -oE "mWakefulness=[A-Za-z]+" | cut -d= -f2; }
t(){ settings get global torch_state; }
wake(){ for i in 1 2 3 4; do [ "$(w)" = Awake ] && break; input keyevent 26; sleep 1.2; done; echo "screen: $(w), waited $i, locked $(dumpsys window policy 2>/dev/null | grep -m1 -oE 'showing=(true|false)')"; }
open(){ for i in 1 2 3; do wake; input swipe 960 6 960 900 150; sleep 0.8; [ "$(is)" = 1 ] && return 0; echo "try $i did not open, screen: $(w)"; done; return 1; }
wake; for ms in 30 30 30 50 80 150; do input swipe 960 6 960 500 $ms; sleep 0.7; echo "flick $ms ms: ours=$(is) (1)"; [ "$(is)" = 1 ] && shut; done
open || { echo "STOPPED: the panel is not open"; exit 1; }; i=0; while [ $i -lt 24 ]; do i=$((i+1)); input tap 192 1379; sleep 0.25; done; sleep 0.5; echo "24 taps, torch $(t) (0), panel $(is)"; [ "$(t)" = 1 ] && { input tap 192 1379; sleep 0.6; echo "off again: $(t)"; }
sleep 9; input tap 192 1379; sleep 0.6; a=$(t); input tap 192 1379; sleep 0.6; echo "after 9 s of rest: $a $(t) (1 0)"
sleep 12; echo "after 12 s: panel $(is) (1), screen $(w)"; sleep 10; echo "after 22 s: panel $(is) (0), screen $(w)"; sleep 11; echo "11 s later: screen $(w) (dark again)"
