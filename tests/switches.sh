# The switches that are not on the panel by themselves, made big: location, NFC, staying awake, mobile data, the hotspot, the time until the screen goes off, and the two short trips to a page of Android (dark mode, flight mode). Runs on the phone, about 60 seconds:  tests/on_phone.sh switches
# For a few seconds the phone has no mobile data and then no radio at all. Everything is put back at the end. The panel shows an arrangement of its own meanwhile; the owner's comes back (tests/on_phone.sh keeps it).
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files/control; K=/sdcard/Android/data/io.github.mehdii000.hilarios/files/control.kept
is(){ dumpsys input | sed '/last ANR/,$d' | grep -c "name=.*GlassControl"; }
top(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][A-Za-z0-9._]+/' | head -1; }
val(){ case $1 in location) settings get secure location_mode;; NFC) dumpsys nfc 2>/dev/null | grep -m1 -oE 'mState=[a-z]+' | cut -d= -f2;; awake) dumpsys window windows | grep -A12 'GlassTouch' | grep -c KEEP_SCREEN_ON;; data) settings get global mobile_data;; hotspot) dumpsys tethering 2>/dev/null | grep -A3 'Tether state' | grep -c TetheredState;; time) settings get system screen_off_timeout;; dark) cmd uimode night | grep -oE 'yes|no$';; flight) settings get global airplane_mode_on;; wifi) settings get global wifi_on;; esac; }
all(){ for v in location NFC data hotspot time dark flight wifi; do echo -n "$(val $v) "; done; }
b=$(all); l0=$(val location); t0=$(val time); d0=$(val data); k0=$(val dark); f0=$(val flight)
[ -e $F ] && [ ! -e $K ] && mv $F $K; printf 'place 0 0 2 2\nnfc 2 0 2 2\nawake 0 2 2 2\nhot 2 2 2 2\nsleep 0 4 2 2\nlinks 2 4 2 2\ndark 0 6 2 2\n' > $F
away(){ [ "$(is)" = 0 ] || { input swipe 40 2300 40 1500 90; sleep 0.7; }; }
back(){ settings put system screen_off_timeout $t0; [ "$(val location)" = "$l0" ] || settings put secure location_mode $l0; [ "$(val data)" = "$d0" ] || svc data $([ "$d0" = 1 ] && echo enable || echo disable); [ "$(val dark)" = "$k0" ] || cmd uimode night $k0 >/dev/null; [ "$(val flight)" = "$f0" ] || cmd connectivity airplane-mode $([ "$f0" = 1 ] && echo enable || echo disable); }
trap 'appops set io.github.mehdii000.hilarios WRITE_SETTINGS allow; back; away; rm -f $F; [ -e $K ] && mv $K $F; input keyevent 3; sleep 2; a=$(all); [ "$a" = "$b" ] && echo "ok  everything put back" || echo "WRONG  not put back: $a instead of $b"' EXIT
pull(){ [ "$(is)" = 1 ] || { input swipe 960 6 960 900 150; sleep 1; }; [ "$(is)" = 1 ] || { echo "STOPPED: the panel did not open"; exit 1; }; }
tap(){ [ "$(is)" = 1 ] || { echo "STOPPED: the panel is not open"; exit 1; }; input tap $1 $2; }
both(){ a=$(val $1); tap $2 $3; sleep $4; b1=$(val $1); tap $2 $3; sleep $4; c=$(val $1); [ "$a" != "$b1" ] && [ "$a" = "$c" ] && [ "$(is)" = 1 ] && x=ok || x=WRONG; echo "$x  $1: $a, $b1, $c, the panel stays: $(is)"; }
away; input keyevent 3; sleep 0.6; pull
both location 210 469 0.8; if service check nfc | grep -q ": found"; then both NFC 674 469 1.4; else echo "left out: this phone has no NFC"; fi; both awake 210 933 0.6; both data 870 1397 1.6; both hotspot 674 933 3.2
tap 210 1593; sleep 0.6; x=$(val time); tap 406 1397; sleep 0.6; [ "$x $(val time)" = "300000 60000" ] && echo "ok  Auto-Lock: 5 minutes, 1 minute" || echo "WRONG  Auto-Lock: $x, $(val time)"; settings put system screen_off_timeout $t0
# The page is Android's. What is pressed there is pressed here by command: it must notice, go away and bring the panel back.
trip(){ pull; tap $2 $3; sleep 1.4; p="$(is) $(top)"; $4 >/dev/null 2>&1; sleep 3; [ "$p" = "0 com.android.settings/" ] && [ "$(is)" = 1 ] && [ "$(top)" != com.android.settings/ ] && x=ok || x=WRONG; echo "$x  $1: the page ($p), then $(val $5), the panel again: $(is)"; }
trip "dark mode" 210 1861 "cmd uimode night $([ "$k0" = yes ] && echo no || echo yes)" dark; trip "and back" 210 1861 "cmd uimode night $k0" dark
if [ "$f0" = 0 ]; then trip "flight mode" 674 1397 "cmd connectivity airplane-mode enable" flight; trip "and back" 674 1397 "cmd connectivity airplane-mode disable" flight; fi
# After every restart HyperOS takes "modify system settings" away, unless it was given on Android's own page. Without it the hotspot button must open that page, not just say no.
appops set io.github.mehdii000.hilarios WRITE_SETTINGS ignore; trip "hotspot without its permission" 674 933 "appops set io.github.mehdii000.hilarios WRITE_SETTINGS allow" hotspot; appops set io.github.mehdii000.hilarios WRITE_SETTINGS allow
pull; tap 210 1861; sleep 1.4; input keyevent 4; sleep 1.4; echo "$([ "$(top)" != com.android.settings/ ] && echo ok || echo WRONG)  a page left without pressing anything: panel $(is), in front $(top)"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
