# a human-like swipe: name, start y, distance, steps, pause before lifting (s)
top(){ dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity | grep -oE '[a-z][a-z0-9.]+/' | head -1; }
sw(){ am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 1.1; y=$2; c="input motionevent DOWN 540 $y"; i=1; while [ $i -le $4 ]; do c="$c; input motionevent MOVE $((540+i*3)) $((y-$3*i/$4))"; i=$((i+1)); done; eval "$c"; sleep $5; input motionevent UP $((540+$4*3)) $((y-$3)); sleep 1.1; echo "$1 (from $y, $3 px): $(top)"; }
sw "soft short" 2380 150 4 0.05
sw "soft medium" 2380 250 5 0.05
sw "soft long" 2380 380 6 0.05
sw "very long" 2380 700 7 0.05
sw "starts a bit higher" 2320 400 6 0.02
sw "tiny touch, must stay" 2380 30 2 0.02
