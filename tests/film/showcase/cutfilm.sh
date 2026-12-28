#!/bin/bash
# cutfilm.sh short|long <w> <h> <moments> <out.mp4> [pieces]: the film in pieces at the same time, joined without loss of quality, with its sound
# Run it in the folder with the recordings (rec/, see record.sh). FPS=30 for a quick draft.
here=$(cd "$(dirname "$0")" && pwd); n=$1; N=${6:-3}; L=$(python3 "$here/film.py" $n 640 360 1 long)
p=(); for i in $(seq 0 $((N-1))); do a=$((L*i/N)); b=$((L*(i+1)/N)); python3 "$here/film.py" $n $2 $3 $4 $n.$i.mp4 $a $b ${FPS:-60} & p+=($!); done
python3 "$here/film.py" $n 640 360 1 $n.wav & p+=($!); for x in ${p[@]}; do wait $x || exit 1; done
for i in $(seq 0 $((N-1))); do echo "file '$n.$i.mp4'"; done > $n.list; ffmpeg -v error -y -f concat -safe 0 -i $n.list -i $n.wav -map 0:v -map 1:a -c:v copy -c:a aac -b:a 224k -movflags +faststart $5 && ls -la $5 | awk '{print $5,$9}'; ffprobe -v error -show_entries format=duration -of csv=p=0 $5
