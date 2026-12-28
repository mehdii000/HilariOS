# Real headphones: notes what plays, every volume and which volume panel is on screen, while somebody connects, presses the keys and disconnects. Six minutes at most, ends 25 s after they have gone:
# adb shell sh < tests/plugs.sh   Needed after every change to Sound.out: Android hides real Bluetooth from us, a made-up device cannot show that. "volume bar 3 on 8" is right for headphones, "on 2" is the loudspeaker.
logcat -c; e=$(( $(date +%s) + 360 )); was=; seen=0; gone=0
while [ $(date +%s) -lt $e ]; do
  a=$(dumpsys audio | sed -n '/^- STREAM_MUSIC:/,/Volume Group/p'); d=$(echo "$a" | grep Devices: | grep -oE '[a-z_0-9]+\([0-9a-f]+\)' | tr '\n' ' '); v=$(echo "$a" | grep streamVolume | grep -oE '[0-9]+'); m=$(echo "$a" | grep -m1 Muted: | grep -oE 'true|false')
  s=$(echo "$a" | grep -oE '\(speaker\): [0-9]+' | grep -oE '[0-9]+$'); b=$(echo "$a" | grep -oE '\((bt_a2dp|ble_headset|bt_a2dp_hp)\): [0-9]+' | tr '\n' ' ')
  w=$(dumpsys window windows); o=; echo "$w" | grep -q 'Window #.*GlassVolume' && o="$o OUR-BAR"; echo "$w" | grep -q 'Window #.*GlassControl' && o="$o CONTROL-CENTRE"; echo "$w" | grep -q 'Window #.*VolumePanelDialog' && o="$o XIAOMI-PANEL"
  n="plays on $d| volume $v muted $m | speaker $s, $b|$o"; [ "$n" = "$was" ] || { echo "$(date +%T.%N | cut -c1-12) $n"; was=$n; }
  case "$d" in *bt_*|*ble_*) seen=1; gone=0;; *) [ $seen = 1 ] && { [ $gone = 0 ] && gone=$(date +%s); [ $(( $(date +%s) - gone )) -gt 25 ] && break; };; esac
  sleep 0.15
done
echo "--- log"; logcat -d -v time -s HilariOS:* | grep -E "volume" | cut -c7-140; echo "--- who set it"; dumpsys audio | grep -E "(set|adjust)[A-Za-z]*Volume\(stream:STREAM_MUSIC" | tail -60 | cut -c1-140
echo "--- crash"; logcat -d -b crash | grep -c io.github.mehdii000.hilarios
