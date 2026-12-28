# Runs on the phone: adb shell sh < tests/scroll.sh. Scrolls Settings up and down and says how many pictures came late. For comparing before and after on the same phone.
f(){ dumpsys window displays 2>/dev/null | grep mCurrentFocus | grep -oE '[a-z0-9.A-Z]+/' | head -1; }
input keyevent 3; sleep 0.8; am force-stop com.android.settings; am start -W -a android.settings.SETTINGS >/dev/null; sleep 1.5; [ "$(f)" = com.android.settings/ ] || { echo "STOPPED: $(f)"; exit 1; }
dumpsys gfxinfo com.android.settings reset >/dev/null; for i in 1 2 3 4 5 6; do [ "$(f)" = com.android.settings/ ] || exit 1; input swipe 540 1900 540 500 140; sleep 0.7; input swipe 540 700 540 2000 140; sleep 0.7; done
dumpsys gfxinfo com.android.settings | grep -E 'Total frames|Janky frames:|50th percentile|90th percentile|99th percentile' | head -5 | sed 's/^/  /'; input keyevent 3
