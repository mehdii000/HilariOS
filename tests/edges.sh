#!/usr/bin/env bash
# tests/edges.sh <folder>: do the edges of the screen take taps? In Settings only (about 25 s). A row near its edge, the same twice at the very edge, then the outer keys of the keyboard: the search field must change with them and be empty again after deleting (keys.png shows qpqp). Looks at what is in front before every tap. Ends with an error if anything was not as it should be.
cd "$(dirname "$0")/.." || exit 1; . tests/film/free.sh; O=${1:-/tmp}; mkdir -p "$O"; S(){ timeout 14 adb shell "$@" </dev/null 2>&1 | tr -d '\r'; }
bad=0; say(){ [ "$1" = 1 ] && echo "ok   $2" || { echo "NO   $2"; bad=1; }; }; shot(){ adb exec-out screencap -p > "$O/$1.png"; }
# how many points of the search field differ between two pictures
differ(){ python3 -I - "$O/$1.png" "$O/$2.png" <<'P'
import sys; from PIL import Image, ImageChops
a,b=(Image.open(x).convert('L').crop((150,112,820,222)) for x in sys.argv[1:]); print(sum(ImageChops.difference(a,b).histogram()[50:]))
P
}
F(){ S "dumpsys window displays | grep mCurrentFocus | head -1" | grep -oE '[a-zA-Z0-9.]+/[a-zA-Z0-9.]+' | sed 's/.*\.//'; }; strips(){ S "dumpsys input" | sed '/at time of last ANR/,$d' | grep -m1 GlassTouch | grep -oE 'touchableRegion=[^ ]*' | cut -d= -f2; }
T(){ S "f=\$(dumpsys window displays 2>/dev/null | grep mCurrentFocus); case \"\$f\" in *com.android.settings/*) input tap $1 $2;; *) echo stop;; esac" | grep -q stop && { echo "something else is in front, stopping"; S input keyevent KEYCODE_HOME; exit 1; }; return 0; }
# back with a swipe from the edge: that must still work, also from the inner end of the strip
n=0; back(){ local x; n=$((n+1)); x=$([ $n = 1 ] && echo 3 || echo 36); S "input swipe $x 1200 420 1230 130; sleep 1"; b=$(F); say "$([ "$b" = MainSettings ] && echo 1)" "back, swipe from $x ($b)"; [ "$b" = MainSettings ] || { S input keyevent KEYCODE_HOME; exit 1; }; }
# a page of Settings that is not the first one
inside(){ [ "$a" != MainSettings ] && S "dumpsys window displays | grep mCurrentFocus | head -1" | grep -q com.android.settings/ && echo 1; }
free || exit 1; S "am start --activity-clear-task -n com.android.settings/.MainSettings >/dev/null 2>&1; sleep 1.6"; [ "$(F)" = MainSettings ] || { echo "Settings is not at its front page: $(F)"; S input keyevent KEYCODE_HOME; exit 1; }
echo "strips in an app: $(strips)"; T 50 1757; sleep 1; a=$(F); say "$(inside)" "a row, 50 from the edge ($a)"; [ "$a" = MainSettings ] || back
T 36 1757; sleep 0.25; T 36 1757; sleep 1; a=$(F); say "$(inside)" "the same at 36, second try ($a)"; [ "$a" = MainSettings ] || back; sleep 1
T 500 475; sleep 1.6; for i in 1 2 3 4 5; do k=$(strips); [[ "$k" == *,2356]* ]] && break; sleep 0.4; done; echo "strips with keyboard, asked $i times: $k"; say "$([[ "$k" == *,2356]* ]] && echo 1)" "they make room for the keyboard"; shot empty; for k in "22 1735" "1058 1735" "22 1735" "1058 1735"; do T $k; sleep 0.25; done; sleep 0.6; shot keys; d=$(differ empty keys); say "$([ "${d:-0}" -gt 400 ] && echo 1)" "typed at the outer keys ($d points changed)"
if [ "${d:-0}" -gt 400 ]; then for i in 1 2 3 4; do T 1062 2040; sleep 0.25; done; sleep 0.6; shot cleaned; c=$(differ empty cleaned); say "$([ $((c * 4)) -lt "$d" ] && echo 1)" "deleted at the edge of the backspace key ($c points left)"; fi
S "input keyevent KEYCODE_BACK; sleep 1.2"; echo "strips after the keyboard closed: $(strips)"
S "input keyevent KEYCODE_HOME; sleep 0.8"; echo "strips at home: $(strips)"
exit $bad
