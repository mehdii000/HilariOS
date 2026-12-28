# On the phone: how much processor time HilariOS and the screen composer use while nothing is touched. adb shell sh < tests/cost.sh
# Prints percent of one core over 12 seconds, for the app and for SurfaceFlinger.
p=$(pidof io.github.mehdii000.hilarios); s=$(pidof surfaceflinger); t(){ set -- $(cat /proc/$1/stat | sed 's/.*) //'); echo $(( ${12} + ${13} )); }
a=$(t $p); b=$(t $s); sleep 12; c=$(t $p); d=$(t $s); echo "$(dumpsys window | grep mCurrentFocus | grep -oE '[a-z0-9.A-Z]+/') app $(( (c-a)*100/1200 )).$(( ((c-a)*1000/1200)%10 )) %   screen $(( (d-b)*100/1200 )).$(( ((d-b)*1000/1200)%10 )) %   memory $(( $(grep VmRSS /proc/$p/status | tr -dc 0-9)/1024 )) MB   island windows $(dumpsys window windows | grep -c 'Window #.*GlassIsland}')"
