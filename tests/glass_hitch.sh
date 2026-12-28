# Runs on the phone. Android's own record of the last ~64 frames while a folder and the menu of an icon open and close (the live glass on the home screen); feed it to: hitch.py <name> io.github.mehdii000.hilarios.Home
# sh glass_hitch.sh [rounds] ["x y" of a folder on page 1] ["x y" of an icon, held for its menu]
f(){ echo "@@@$1"; dumpsys SurfaceFlinger --frametimeline -all; }
home(){ [ "$(dumpsys window displays 2>/dev/null | grep mCurrentFocus | grep -oE '[a-z0-9.A-Z]+/' | head -1)" = io.github.mehdii000.hilarios/ ] || { echo "@@@"; echo "STOPPED: the home screen is not in front" >&2; exit 1; }; }
F=${2:-930 1010}; I=${3:-159 780}; input keyevent KEYCODE_HOME; sleep 1; n=0; while [ $n -lt ${1:-5} ]; do n=$((n+1))
 home; input tap $F & sleep 0.62; f "folder open"; sleep 0.3
 home; input tap 540 200 & sleep 0.62; f "folder close"; sleep 0.4
 home; input swipe $I $I 700 & sleep 1.05; f "menu open"; sleep 0.35
 home; input tap 800 1700 & sleep 0.5; f "menu close"; sleep 0.45; done
