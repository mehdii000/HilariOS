# The gallery of wallpapers: opens from Edit, cards, looks, blur, large, every way out without a change, and taking one, also when an app comes in between. Runs on the phone, about 60 seconds:  tests/on_phone.sh gallery
# At the end the wallpaper is the one from before. Never opens the photos: "Choose Photo" has to be tried by hand.
F=/sdcard/Android/data/io.github.mehdii000.hilarios/files; P=$F/paper; bad=0
ok(){ [ "$2" = "$3" ] && echo "ok  $1" || { echo "WRONG  $1: '$2' instead of '$3'"; bad=1; }; }
say(){ logcat -d -s HilariOS:I | grep -oE "$1" | tail -1; }
paper(){ cat $P 2>/dev/null | cut -d' ' -f1-6; }
nr(){ dumpsys wallpaper 2>/dev/null | grep -A1 "^$1 wallpaper state" | grep -oE "id=[0-9]+"; }
[ -e $P ] || { echo "left out: the wallpaper is not one of ours, the test could not put it back. Choose one in the gallery first"; exit 0; }
[ -e $P ] && { set -- $(cat $P); [ "$2 $3 $4" = "0 sharp 1.0000" ] && [ "$1" != photo ] || { echo "left out: this wallpaper has a look of its own, the test could not put it back"; exit 0; }; }
# a free place on the first page, to hold a finger on
h=$(awk '/^page/ { p++; next } p == 1 && !/^dock/ { for (i = 2; i < NF; i++) if ($i ~ /^[0-9]$/ && $(i + 1) ~ /^[0-9]$/) { w = $1 == "month" ? 4 : $1 ~ /^(clock|date|battery|rings|folder)/ ? 2 : 1; t = w > 1 ? 2 : 1; for (x = 0; x < w; x++) for (y = 0; y < t; y++) o[($i + x) " " ($(i + 1) + y)] = 1; break } } END { for (y = 6; y >= 0; y--) for (x = 0; x < 4; x++) if (!((x " " y) in o)) { print 159 + 254 * x, 272 + 254 * y; exit } }' $F/layout.txt)
[ -n "$h" ] || { echo "left out: no free place on the first page"; exit 0; }
home(){ am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 0.7; }
into(){ home; logcat -c; input swipe $h $h 800; sleep 0.1; input tap 160 76; sleep 0.4; input tap 330 330; sleep 1.5; [ -n "$(say 'gallery: .*')" ] || { echo "STOPPED: the gallery did not open"; exit 1; }; }
out(){ [ "$(say 'gallery closed')" = "gallery closed" ] && echo yes || echo no; }
next(){ input swipe 700 1000 420 1000 160; sleep 0.8; }; prev(){ input swipe 380 1000 660 1000 160; sleep 0.8; }
trap 'home; home' EXIT; b=$(paper); lock=$(nr Lock); home; home
into; ok "opens from Edit" "$(say 'gallery: .*' | grep -c .)" 1; was=$(say 'gallery: .*'); next; input tap 540 2146; sleep 0.9; ok "Blur" "$(logcat -d -s HilariOS:I | grep -c 'card .* blurred' | sed 's/[1-9][0-9]*/yes/')" yes; input tap 540 900; sleep 0.8; input tap 540 900; sleep 0.8; ok "large and back to a card, still open" "$(out)" no
input tap 125 80; sleep 0.9; ok "the cross closes it" "$(out)" yes; ok "and changes nothing" "$(paper)" "$b"
into; next; input swipe 2 1300 420 1300 120; sleep 1; ok "the back gesture closes it, nothing changed" "$(out) $(paper)" "yes $b"
into; next; input swipe 540 2394 540 1500 120; sleep 1.2; ok "a swipe up closes it, nothing changed" "$(out) $(paper)" "yes $b"
into; at(){ say 'card in view: [0-9]+' | grep -oE '[0-9]+'; }; next; a=$(at); logcat -c; input swipe 960 1000 80 1000 45; sleep 1.1; ok "a hard flick is one card, no more" "$(at) $(logcat -d -s HilariOS:I | grep -c 'card in view')" "$((a+1)) 1"; input swipe 960 1000 500 1000 90; sleep 0.12; input swipe 960 1000 500 1000 90; sleep 1.1; ok "two quick ones are two" "$(at)" "$((a+3))"; input swipe 540 1000 420 1000 600; sleep 1; ok "a short slow pull goes back to the same card" "$(at)" "$((a+3))"; input tap 125 80; sleep 0.9
into; ok "the same one again" "$(say 'gallery: .*')" "$was"; input tap 955 80; sleep 1; ok "the tick on the one in use changes nothing" "$(out) $(paper)" "yes $b"
into; next; input tap 955 80; sleep 2; n=$(paper); ok "the tick takes another one" "$(out) $([ "$n" != "$b" ] && echo another)" "yes another"; ok "Android shows the same" "id=$(cut -d' ' -f7 $P)" "$(nr System)"; [ -z "$lock" ] || ok "the lock screen keeps its own" "$(nr Lock)" "$lock"   # a phone that never had one of its own gets one from Android now: the picture it had
into; prev; input tap 955 80; am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2.2; ok "back to the first one, although an app came in between" "$(say 'wallpaper: .*' | cut -d' ' -f2)" "$(echo "$was" | cut -d' ' -f2)"; ok "Android too" "id=$(cut -d' ' -f7 $P)" "$(nr System)"
[ -z "$b" ] && [ $bad = 0 ] && rm -f $P
[ "$(logcat -d -b crash | grep -c io.github.mehdii000.hilarios)" = 0 ] && echo "ok  no crash" || echo "WRONG  it crashed"
