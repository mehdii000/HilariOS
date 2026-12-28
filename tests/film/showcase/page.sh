#!/usr/bin/env bash
# page.sh <short.mp4> <long.mp4> <folder>: what the page on GitHub shows. The moving picture and six stills go to docs/pics,
# both films in a size GitHub plays on the page (10 MB at most) go to <folder>. If a cut moves in film.py, change the seconds here.
set -euo pipefail; here=$(cd "$(dirname "$0")" && pwd); short=$(realpath "$1"); long=$(realpath "$2"); mkdir -p "$3"; to=$(realpath "$3"); pics=$(realpath "$here/../../../docs/pics")
python3 "$here/loop.py" "$short" 10.5 14.5 1200 30 50 "$pics/film.webp"
for x in control:33.3 switcher:58.6 arrange:19.4 icons:66.2 search:61.0 wallpaper:69.4; do
  ffmpeg -nostdin -v error -y -ss "${x#*:}" -i "$long" -frames:v 1 -vf scale=1280:-2:flags=lanczos -c:v libwebp -quality 88 -compression_level 6 "$pics/${x%:*}.webp"; done
small(){ local t; t=$(mktemp -d); local v=(-vf "scale=$3:-2:flags=lanczos,fps=$4" -c:v libx264 -preset slower -profile:v high -pix_fmt yuv420p -b:v "$5" -x264-params "aq-mode=3:keyint=$(($4 * 5))" -passlogfile "$t/x")   # <in> <out> <width> <pictures a second> <bits> <bits of sound>
  ffmpeg -nostdin -v error -y -i "$1" "${v[@]}" -pass 1 -an -f null - && ffmpeg -nostdin -v error -y -i "$1" "${v[@]}" -pass 2 -c:a aac -b:a "$6" -movflags +faststart "$2"; rm -r "$t"; }
small "$short" "$to/hilarios-short.mp4" 1920 60 1960k 128k & a=$!
small "$long" "$to/hilarios-long.mp4" 1280 60 820k 96k & b=$!
wait $a; wait $b
for f in "$to"/hilarios-short.mp4 "$to"/hilarios-long.mp4; do s=$(stat -c %s "$f"); echo "$f $s"; [ "$s" -lt 10000000 ] || { echo "too big for GitHub"; exit 1; }; done
