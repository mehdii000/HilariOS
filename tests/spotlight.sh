# The search of the home screen: pull and tap, every way out, apps, settings, one switch and back, Return, sums. Runs on the phone, about 75 seconds:  tests/on_phone.sh spotlight
# Contacts are switched off meanwhile (no-people), so no name can turn up in a test or a picture. Opens only Settings and Calculator.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; bad=0; had=0; [ -e $F/no-people ] && had=1; touch $F/no-people
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
say(){ logcat -d -s HilariOS:I | grep -oE "$1" | tail -1; }
front(){ dumpsys window | grep mCurrentFocus | grep -oE "[a-z0-9.]+/" | tr -d /; }
state(){ logcat -d -s HilariOS:I | grep -oE "search (open|closed)" | tail -1; }
home(){ am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 0.7; }
into(){ home; logcat -c; input tap 540 1977; sleep 1; }; keys(){ dumpsys input_method | grep -oE "mInputShown=[a-z]+" | head -1; }
trap 'appops set io.github.mehdii000.hilarios WRITE_SETTINGS allow; home; [ $had = 1 ] || rm -f $F/no-people; settings put system accelerometer_rotation $turn' EXIT; turn=$(settings get system accelerometer_rotation); home; home
logcat -c; input swipe 540 900 540 1400 250; sleep 1; ok "a pull opens it, with the keyboard" "$(state) $(keys)" "search open mInputShown=true"
input keyevent 4; sleep 0.8; ok "back closes all of it while nothing is typed" "$(state) $(keys)" "search closed mInputShown=false"
logcat -c; input swipe 540 900 540 990 300; sleep 0.7; ok "a short pull is not enough" "$(state)" "search closed"
logcat -c; input swipe 540 900 540 985 40; sleep 0.9; ok "a quick flick is" "$(state)" "search open"
into; ok "a tap on the capsule opens it" "$(state) $(keys)" "search open mInputShown=true"; input swipe 540 1100 540 700 120; sleep 0.8; ok "pushing the suggestions up closes it" "$(state)" "search closed"
into; input swipe 540 2394 540 1500 120; sleep 1; ok "a swipe from the bottom closes it" "$(state) $(front)" "search closed io.github.mehdii000.hilarios"
into; input text calculator; sleep 0.7; ok "an app is found" "$(say 'search: [0-9]+ apps, [0-9]+ settings, [0-9]+ people')" "search: 1 apps, 0 settings, 0 people"; input keyevent 66; sleep 1.6; ok "Return opens it" "$(front)" com.miui.calculator; home; ok "and home is home, not the search" "$(state)" "search closed"
into; input text calcualtor; sleep 0.7; ok "with a slip of the finger too" "$(say 'search: [0-9]+ apps')" "search: 1 apps"; input keyevent 4; sleep 0.6; ok "back with words: only the keyboard goes" "$(state) $(keys)" "search open mInputShown=false"; input keyevent 4; sleep 0.6; ok "once more: closed" "$(state)" "search closed"
into; input text 12*7; sleep 0.6; ok "a sum" "$(say '[0-9]+ sums')" "1 sums"; input tap 540 900; sleep 0.8; ok "a tap on nothing closes it" "$(state)" "search closed"
into; input text battery; sleep 0.8; ok "settings are found" "$([ "$(say '[0-9]+ settings' | cut -d' ' -f1)" -gt 0 ] && echo yes)" yes
into; input text aboutphone; sleep 0.8; input tap 400 340; sleep 1.6; ok "a page of the settings opens" "$(front)" com.android.settings; home
into; input text rotationlock; sleep 1.2; input tap 915 340; sleep 1; ok "its switch switches" "$(settings get system accelerometer_rotation)" $((1-turn)); input tap 915 340; sleep 1; ok "and back" "$(settings get system accelerometer_rotation)" $turn
into; input text rotationlock; sleep 1.2; input tap 800 270; sleep 0.5; input tap 1031 340; sleep 0.8; ok "right next to the switch nothing happens" "$(settings get system accelerometer_rotation) $(state) $(front)" "$turn search open io.github.mehdii000.hilarios"
into; input text flashlight; sleep 1.2; input tap 400 340; sleep 0.8; ok "nor on the name of something without a page" "$(settings get global torch_state) $(state)" "$(settings get global torch_state | sed 's/1/0/') search open"
into; input text flashlight; sleep 1.2; input keyevent 66; sleep 0.8; ok "Return never switches anything" "$(settings get global torch_state) $(state)" "$(settings get global torch_state | sed 's/1/0/') search open"
# After a restart "modify system settings" may be gone (tests/restart.sh). The switch of the hotspot then opens Android's page for it, and once that is given one is back on the home screen, with the hotspot still off.
appops set io.github.mehdii000.hilarios WRITE_SETTINGS ignore; into; input text hotspot; sleep 1.2; input tap 915 340; sleep 1.6; w=$(front); appops set io.github.mehdii000.hilarios WRITE_SETTINGS allow; sleep 2.6; ok "the hotspot without its permission: the page for it, and back" "$w $(front) $(dumpsys tethering 2>/dev/null | grep -A3 'Tether state' | grep -c TetheredState)" "com.android.settings io.github.mehdii000.hilarios 0"
into; input text calculator; sleep 0.7; input swipe 300 330 300 330 800; sleep 0.5; ok "a long press opens the menu" "$(say 'menu open') $(keys)" "menu open mInputShown=false"; input keyevent 4; sleep 0.5; input keyevent 4; sleep 0.6; ok "back twice: closed" "$(state)" "search closed"
into; input text xqztvw; sleep 0.6; ok "nothing typed is in the log" "$(logcat -d | grep -v 'input text' | grep -c xqztvw)" 0
into; input text calc; input swipe 540 1250 540 700 60; input tap 540 1977; input keyevent 4; input tap 540 1977; input swipe 540 900 540 1500 100; input keyevent 3; sleep 1; ok "all at once: home" "$(state) $(front)" "search closed io.github.mehdii000.hilarios"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
