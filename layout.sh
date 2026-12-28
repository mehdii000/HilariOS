#!/usr/bin/env bash
# Where every icon is lives on the phone. This fetches it, or sends one back.   ./layout.sh get [file] | put [file]
# Without a file it uses layout.txt here. Personal: that file stays out of git.
set -uo pipefail; f=$(realpath -m "${2:-$(dirname "$0")/layout.txt}"); cd "$(dirname "$0")"; export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools
[ "$(timeout 5 adb get-state 2>/dev/null)" = device ] || { echo "Phone not found over USB."; exit 1; }
D=/sdcard/Android/data/io.github.mehdii000.hilarios/files; S(){ timeout 14 adb shell "$@" </dev/null | tr -d '\r'; }
case "${1:-}" in
  get) t=$(mktemp); S "cat $D/layout.txt 2>/dev/null; echo '# end'" > "$t"
       [ "$(tail -1 "$t")" = "# end" ] || { rm -f "$t"; echo "The phone stopped answering, nothing was fetched."; exit 1; }; sed -i '$d' "$t"
       if ! grep -q '^page' "$t"; then rm -f "$t"; echo "Nothing to fetch: no icon has been moved on the phone yet."; exit 0; fi
       [ -f "$f" ] && ! cmp -s "$t" "$f" && cp "$f" "$f.before"; mv "$t" "$f"; echo "Saved to $f ($(grep -c . "$f") lines).";;
  put) grep -q '^page' "$f" || { echo "$f is not a layout."; exit 1; }; S mkdir -p $D; adb push -q "$f" $D/layout.tmp >/dev/null && S "mv $D/layout.tmp $D/layout.new"
       S am start -a android.settings.SETTINGS >/dev/null; sleep 1; S input keyevent KEYCODE_HOME; for n in 1 2 3 4 5 6; do sleep 0.7; [ "$(S "ls $D | grep -c layout.new")" = 0 ] && { echo "The phone has it."; exit 0; }; done; echo "The phone has not taken it yet; it will the next time HilariOS comes to the front.";;
  *) echo "Usage: ./layout.sh get [file] | put [file]"; exit 1;; esac
