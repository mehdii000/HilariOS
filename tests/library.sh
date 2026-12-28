# App Library: groups, scrolling, list, letters, search, and the way back. Opens only Calculator and Clock, always found by name or by their place in the alphabet.
# Where Calculator lies in its opened group depends on the apps of the phone: look once, then   adb shell sh -s <x> <y> < tests/library.sh
D=/data/local/tmp/lb; rm -rf $D; mkdir -p $D; n=0; X=${1:-667}; Y=${2:-476}; P=$(grep -c '^page' /sdcard/Android/data/io.github.mehdii000.hilarios/files/layout.txt 2>/dev/null); [ "${P:-0}" -gt 0 ] || P=3   # with a page too few the swipes further down would open the notification shade
 s(){ n=$((n+1)); screencap -p $D/$(printf %02d $n)_$1.png; }
f(){ dumpsys window 2>/dev/null | grep mCurrentFocus | grep -oE '[a-z0-9.A-Z]+/' | head -1; }
# stops at the first surprise, so no tap ever lands somewhere unplanned
is(){ g=$(f); [ "$g" = "$2/" ] && echo "ok   $1" || { echo "FAIL $1: $g"; exit 1; }; }
up(){ input swipe 540 2385 540 1300 120; }
[ "$(dumpsys input | sed '/last ANR/,$d' | grep -c 'name=.*GlassTouch')" -gt 0 ] && pidof io.github.mehdii000.hilarios >/dev/null || { echo "FAIL HilariOS is not running"; exit 1; }
input keyevent KEYCODE_HOME; sleep 0.9; is "home at the start" io.github.mehdii000.hilarios; for i in $(seq $P); do input swipe 900 1300 200 1300 150; sleep 0.55; done; s library
is "library" io.github.mehdii000.hilarios; input tap 890 1790; sleep 0.8; s group; input swipe 540 1700 540 700 200; sleep 1; s group_scrolled; input swipe 540 700 540 2000 120; sleep 1.2
input tap $X $Y; sleep 1.2; is "Calculator from an open group" com.miui.calculator; up; sleep 1.1; is "home" io.github.mehdii000.hilarios; s back_in_group; up; sleep 0.8; s group_closed
input swipe 540 1900 540 700 200; sleep 1.2; s scrolled; input swipe 540 600 540 2100 100; sleep 1.3
input swipe 540 700 540 1500 150; sleep 0.9; s list; input swipe 1040 1000 1040 1420 400; sleep 0.5; s letters; input tap 900 259; sleep 0.7; s cancelled
input tap 540 259; sleep 0.9; input text clo; sleep 0.6; s search; input tap 400 443; sleep 1.2; is "Clock from search" com.android.deskclock; up; sleep 1.1; is "home" io.github.mehdii000.hilarios; s after_search
up; sleep 0.9; s first_page
