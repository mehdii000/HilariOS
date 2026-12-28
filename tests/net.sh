# Opens HyperOS's own control centre from outside, as if it had slipped past our corner: it has to turn into ours. And with our button at the top left it has to stay. Runs on the phone, about 20 seconds:  adb shell sh < tests/net.sh
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
foc(){ dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -oE 'u0 .*}' | cut -c4-50; }
theirs(){ case "$(foc)" in *Shade*|*ontrol*Center*|*ontrol*enter*) echo 1;; *) echo 0;; esac; }
shut(){ [ "$(is)" = 1 ] && input swipe 40 2300 40 1500 90; [ "$(theirs)" = 1 ] && input keyevent KEYCODE_BACK; sleep 0.8; }
input keyevent KEYCODE_HOME; sleep 0.8
for i in 1 2; do cmd statusbar expand-settings; sleep 1.8; a=$(is); b=$(theirs); [ $a = 1 ] && [ $b = 0 ] && echo "ok  $i: it turned into ours" || echo "WRONG  $i: ours $a, HyperOS $b"; shut; sleep 1; done
input swipe 960 6 960 900 150; sleep 0.7; [ "$(is)" = 1 ] && input tap 140 100; sleep 1.6; a=$(is); b=$(theirs); [ $a = 0 ] && [ $b = 1 ] && echo "ok  the button at the top left: HyperOS's stays" || echo "WRONG  ours $a, HyperOS $b ($(foc))"; input keyevent KEYCODE_BACK; sleep 1.2
cmd statusbar expand-settings; sleep 1.8; a=$(is); b=$(theirs); [ $a = 1 ] && [ $b = 0 ] && echo "ok  afterwards it turns into ours again" || echo "WRONG  afterwards: ours $a, HyperOS $b"; shut; input keyevent KEYCODE_HOME
