# What the icons wear: the sheet "Customize" opens from Edit, every kind, light and dark, the sliders, the wallpaper's own colours, like the phone, every way out. Runs on the phone, a minute and a half:  tests/on_phone.sh style
# At the end the choice is the one from before.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; P=$F/style; O=/data/local/tmp/style.was; bad=0
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
say(){ logcat -d -s HilariOS:I | grep -oE "$1" | tail -1; }
home(){ am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 0.7; }
got(){ cut -d' ' -f$1 $P 2>/dev/null; }; night=$(cmd uimode night | sed "s/.*: *//")
h=$(awk '/^page/ { p++; next } p == 1 && !/^dock/ { for (i = 2; i < NF; i++) if ($i ~ /^[0-9]$/ && $(i + 1) ~ /^[0-9]$/) { w = $1 == "month" ? 4 : $1 ~ /^(clock|date|battery|rings|folder)/ ? 2 : 1; t = w > 1 ? 2 : 1; for (x = 0; x < w; x++) for (y = 0; y < t; y++) o[($i + x) " " ($(i + 1) + y)] = 1; break } } END { for (y = 6; y >= 0; y--) for (x = 0; x < 4; x++) if (!((x " " y) in o)) { print 159 + 254 * x, 272 + 254 * y; exit } }' $F/layout.txt)
[ -n "$h" ] || { echo "left out: no free place on the first page"; exit 0; }
there(){ home; logcat -c; input swipe $h $h 800; sleep 0.2; input tap 160 76; sleep 0.5; input tap 330 230; sleep 1; [ -n "$(say 'customize open')" ]; }; into(){ there || { echo "STOPPED: the sheet did not open"; exit 1; }; g=0; [ "$(say 'customize open, [0-9]+')" = "customize open, 0" ] && g=144; }   # g: without colours of its own in the wallpaper that row is missing, and the sheet is smaller
out(){ [ "$(say 'customize (open|closed)')" = "customize closed" ] && echo yes || echo no; }
row(){ case "$(got 1)" in tinted) echo $((1661 + g));; dark|clear) echo 1989;; *) echo 2143;; esac; }
tile(){ input tap $((159 + 254 * $1)) $(row); sleep 0.9; }; three(){ input tap $((230 + 310 * $1)) 2240; sleep 0.7; }
rm -f $O; [ -e $P ] && cp $P $O
back(){ s=$?; trap - EXIT; cmd uimode night $night >/dev/null; if [ -e $O ]; then cp $O $P; else echo "default dark auto auto 0.6000 0.6200 0" > $P; fi; was=$(cat $P); home; home; there || { sleep 2; there; } || { echo "WRONG  the choice from before is in the file, but not worn yet: open Customize once"; s=1; }; sleep 0.6; input tap 540 500; sleep 0.8; [ "$(cat $P)" = "$was" ] || { echo "WRONG  the choice from before did not come back"; s=1; }; [ -e $O ] || rm -f $P; rm -f $O; home; [ $s = 0 ] || bad=1; exit $bad; }
trap back EXIT; home; home
echo "default dark auto auto 0.6000 0.6200 0" > $P; into; ok "opens from Edit, and takes over what the file says" "$(got 1)" default; w=0; while [ $w -lt 12 ] && [ -z "$(say "all editions ready")" ]; do sleep 0.5; w=$((w+1)); done
tile 1; ok "Dark" "$(got 1) $(got 2) $(say 'icons changed')" "dark dark icons changed"; input tap 780 2240; sleep 0.6; ok "Dark, like the phone" "$(got 2)" auto; input tap 300 2240; sleep 0.6; ok "Dark, always" "$(got 2)" dark
tile 2; three 0; ok "Clear, light" "$(got 1) $(got 3)" "clear light"; three 1; ok "Clear, dark" "$(got 3)" dark; three 2; ok "Clear, like the phone" "$(got 3)" auto
tile 3; ok "Tinted, in a colour of the wallpaper" "$(got 1) $(got 7)" "tinted 0"; a=$(got 5); input swipe 400 $((1896 + g)) 700 $((1896 + g)) 300; sleep 0.5; ok "the rainbow: another colour, chosen by hand" "$([ "$(got 5)" != "$a" ] && echo other) $(got 7)" "other -1"
f=$((2002 + g)); input swipe 300 $f 1070 $f 250; sleep 0.5; ok "the strength up to its end" "$(got 6)" 1.0000; input swipe 700 $f 5 $f 250; sleep 0.5; ok "and down" "$(got 6)" 0.0000; ok "still open" "$(out)" no; [ $g = 0 ] && { input tap 942 2110; sleep 0.6; ok "a colour of the wallpaper again, strong enough to be seen" "$([ "$(got 7)" -ge 0 ] && echo one) $(got 6)" "one 0.3500"; }
p=$((1520 + g)); input swipe 540 $p 540 $((p + 60)) 120; sleep 0.8; ok "a small pull lets it spring back" "$(out)" no; input swipe 540 $p 540 $((p + 580)) 150; sleep 0.9; ok "pulled down it closes" "$(out)" yes; ok "and the choice stays" "$(got 1)" tinted
into; input tap 966 $((1506 + g)); sleep 0.8; ok "the cross closes it" "$(out)" yes; into; input tap 540 500; sleep 0.8; ok "a tap beside it closes it, and opens nothing" "$(out) $(dumpsys activity activities 2>/dev/null | grep -m1 topResumed | grep -c io.github.mehdii000.hilarios)" "yes 1"
into; input swipe 2 1300 420 1300 120; sleep 0.8; ok "the back gesture closes it" "$(out)" yes; into; input swipe 540 2394 540 1500 120; sleep 1; ok "a swipe up closes it" "$(out)" yes
into; input tap 540 500; sleep 0.06; input tap 667 2191; sleep 1.2; ok "a tap on the sheet while it leaves goes nowhere" "$(dumpsys activity activities 2>/dev/null | grep -m1 topResumed | grep -c io.github.mehdii000.hilarios)" 1
into; y=$(row); input tap 413 $y; input tap 667 $y; input tap 159 1989; input tap 413 2143; sleep 0.1; input tap 540 500; sleep 3; case $(got 1) in default) k=0;; dark) k=1;; *) k=2;; esac; ok "quick choices and out: the last one is worn" "$(say 'icons changed to [0-9]')" "icons changed to $k"
into; tile 3; into; ok "opened again at once: the choice is still there" "$(got 1)" tinted
into; am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.2; ok "an app comes in between" "$(out)" yes; home
cmd uimode night yes >/dev/null; sleep 1.5; into; tile 1; input tap 780 2240; sleep 0.7; logcat -c; cmd uimode night no >/dev/null; sleep 2; ok "the phone turns light: other icons" "$(say 'icons changed')" "icons changed"; logcat -c; cmd uimode night yes >/dev/null; sleep 2; ok "and dark again" "$(say 'icons changed')" "icons changed"
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || { echo "WRONG  it crashed"; bad=1; }
