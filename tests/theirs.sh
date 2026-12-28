# HyperOS's own panel, opened with our button: a swipe up has to close it every time, also from the small menu behind a long press, and must not take the app behind it along. Runs on the phone, about 45 seconds:  adb shell sh < tests/theirs.sh
# The messages are never opened (on HyperOS 1 they lie under the panel; nothing is pictured or read here).
foc(){ dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | grep -oE 'u0 .*}' | cut -c4-90 | tr -d '}'; }
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
opn(){ input swipe 960 6 960 900 150; sleep 0.7; [ "$(is)" = 1 ] || { echo "STOPPED: our panel did not open"; exit 1; }; input tap 140 100; sleep 1.4; case "$(foc)" in *Notification*|*ontrol*) ;; *) echo "STOPPED: HyperOS's panel did not open: $(foc)"; exit 1;; esac; }
say(){ sleep $4; f=$(foc); case "$f" in *$2*) echo "ok  $1: $f"; n=$((n+1));; *) echo "WRONG  $1: $f instead of $2"; [ -n "$3" ] || input keyevent 3;; esac; }
up(){ input swipe 540 $1 560 1500 $2; }
# The small menu belongs to the third button of the second row, usually Bluetooth. With other buttons before it an app's own can be there, and holding that one opens a page about the app: then it says so instead of counting it as our fault
of=8; small(){ opn; input swipe 656 1172 656 1172 700; sleep 0.9; case "$(foc)" in *Notification*|*ontrol*) return 0;; *) echo "left out: the button at 656, 1172 has no small menu. Put Bluetooth there in HyperOS's panel"; of=$((of-1)); input keyevent 3; sleep 0.8; return 1;; esac; }
input keyevent 3; sleep 0.8; n=0; for v in "2385 120" "2370 250" "2395 60"; do opn; up $v; say "over the home screen, swipe of ${v#* } ms" hilarios.Home "" 0.9; done
small && { up 2385 120; say "from the small menu" hilarios.Home "" 0.9; }
am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.6; for v in "2385 120" "2390 250"; do opn; up $v; say "over Settings, swipe of ${v#* } ms" android.settings "" 0.9; done; small && { up 2385 120; say "over Settings, from the small menu" android.settings "" 0.9; } || am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 0.9; up 2385 120; say "the next swipe goes home" hilarios.Home "" 1.2
input keyevent 3; echo "$n of $of"
