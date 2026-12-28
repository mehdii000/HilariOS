#!/usr/bin/env bash
# Puts HilariOS on the phone with everything it can do, checks that it works, and takes it back if it does not.
#
#   ./install.sh           install or update
#   ./install.sh repair    the same without installing: permissions, home screen, gestures
#   ./install.sh off       back to the home screen the phone had before; HilariOS stays installed
#   ./install.sh remove    the same, and both apps go
#
# Nothing has to be chosen or switched on afterwards. HyperOS alone wants up to three presses on the phone itself: the home screen asks for them (Setup.java).
set -uo pipefail
cd "$(dirname "$0")" || exit 1
export PATH=$PATH:${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools

APP=io.github.mehdii000.hilarios
HELPER=io.github.mehdii000.hilarios.radio
SERVICE=$APP/$APP.Gestures
LISTENER=$APP/$APP.Notices
TILE=$APP/.Door
FILES=/sdcard/Android/data/$APP/files
BEFORE=/data/local/tmp/$APP.before      # how the phone was before the first install; survives restarts and the removal of the app
SCREEN=100x100/160,own_content_only     # the small second screen for calls (Ear.java)

phone() { timeout 30 adb shell "$@" </dev/null 2>/dev/null | tr -d '\r'; }
stop() { echo "STOP: $*"; exit 1; }
step() { printf '%-34s' "$1"; }

# ---- what the phone is like ------------------------------------------------------------------------------------------
there() {   # "not there" and "no answer" are two different things: once an update was nearly taken for a first install
  case "$(phone "pm path $1 >/dev/null 2>&1 && echo yes || echo no")" in yes) return 0;; no) return 1;; *) stop "the phone does not answer any more. Look at the cable, then run this again.";; esac
}
home() { phone cmd role get-role-holders android.app.role.HOME | head -1; }
strips() { [ "$(phone dumpsys input | sed '/last ANR/,$d' | grep -c 'name=.*GlassTouch')" -gt 0 ]; }
locked() { phone dumpsys window | grep -qE 'mDreamingLockscreen=true|isKeyguardShowing=true|mShowingLockscreen=true' || [ "$(phone dumpsys power | grep -c 'mWakefulness=Awake')" = 0 ]; }
front() { phone dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -oE '[A-Za-z][A-Za-z0-9_.]+/[A-Za-z0-9_.$]+' | head -1; }
granted() {   # HyperOS 1 forgets its number for Autostart (10008) once it is switched on: "No operations". Switched off it says "ignore"
  local a; a=$(phone appops get $APP "$1" | grep -v '^Uid' | head -1); [[ "$a" == *allow* || "$1 $a" == "10008 No operations"* ]]
}

look() {
  [ "$(timeout 5 adb get-state 2>/dev/null)" = device ] || stop "no phone over USB, or more than one. USB debugging has to be on."
  XIAOMI=0; [ "$(phone getprop ro.product.manufacturer | tr '[:upper:]' '[:lower:]')" = xiaomi ] && XIAOMI=1
  FRESH=()   # what this run has put on the phone for the first time, and may take off again
  OURS=0; [ "$(home)" = $APP ] && OURS=1
}

awake() {
  locked || return 0
  echo "Please unlock the phone."
  for _ in $(seq 60); do sleep 2; locked || return 0; done
  stop "the phone is still locked. Run this again when it is open."
}

# ---- before the first install ----------------------------------------------------------------------------------------
remember() {
  local was buttons mode; was=$(home); buttons=$(before buttons); mode=$(before mode)
  if [ -z "$buttons$mode" ]; then
    buttons=$(phone settings get global force_fsg_nav_bar); mode=$(phone settings get secure navigation_mode)
    [ $OURS = 0 ] || buttons=0   # nobody knows any more, and with buttons nobody is lost
  fi
  [ "$was" != $APP ] || was=$(before home)
  [ -z "$was" ] || [ "$was" = $APP ] || there "$was" || { was=; buttons=0; }   # that home screen has been removed since, and with buttons nobody is lost
  [ -n "$was" ] && [ "$was" != $APP ] || was=$(phone cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep -oE '[a-z][A-Za-z0-9_.]+/' | tr -d / | sort -u | grep -vE "^$APP$|fallback|settings" | grep -xFf <(phone pm list packages -s | cut -d: -f2) | head -1)   # most likely the one that came with the phone
  phone "printf 'home=%s\nbuttons=%s\nmode=%s\n' '$was' '$buttons' '$mode' > $BEFORE"
}
before() { phone cat $BEFORE | sed -n "s/^$1=//p"; }

# ---- on ----------------------------------------------------------------------------------------------------------------
put() {   # put <file> <what it is>
  step "$2"
  local out; out=$(adb install -r "$1" 2>&1 </dev/null)
  case "$out" in
    *Success*) echo ok;;
    *USER_RESTRICTED*) echo; stop "the phone refused. Allow \"Install via USB\" in the developer options and press Install when it asks.";;
    *UPDATE_INCOMPATIBLE*) echo; stop "there is a $2 from somebody else, signed with another key. Remove that one first: adb uninstall $APP; adb uninstall $HELPER";;
    *) echo; stop "$(grep -oE 'INSTALL_[A-Z_]+[^]]*' <<<"$out" | head -1 || true) (nothing on the phone was changed)";;
  esac
}

same() {   # same <file> <app>: exactly this build is on the phone
  local p; p=$(phone pm path "$2" | sed -n '1s/^package://p'); [ -n "$p" ] && [ "$(phone md5sum "$p" | cut -d' ' -f1)" = "$(md5sum < "$1" | cut -d' ' -f1)" ]
}

install() {
  [ -f HilariOS.apk ] && [ -f radio/HilariOS-Radio.apk ] || stop "not built yet: ./build.sh"
  local size sdk; size=$(phone wm size | tail -1 | grep -oE '[0-9]+x[0-9]+'); sdk=$(phone getprop ro.build.version.sdk)
  # Everything is drawn on a sheet 1080 wide and enlarged to the screen (Size.java). These are the shapes it has been looked at in. FORCE=1 ./install.sh for whoever is adapting it.
  local w=${size%x*} h=${size#*x} tall=0; [ "${w:-0}" -gt 0 ] && tall=$(((h * 1080 + w - 1) / w))
  [ "${FORCE:-0}" = 1 ] || { [ "${w:-0}" -ge 720 ] && [ $tall -ge 2310 ] && [ $tall -le 2520 ] && [ "${sdk:-0}" -ge 33 ]; } || stop "screen ${size:-unknown}, Android API $sdk. HilariOS needs a long, narrow screen (about 19.3:9 to 21:9, at least 720 wide, not a tablet or a foldable) and API 33 or newer. Nothing installed."
  # HyperOS takes these away from an app that is installed again. What was allowed before stays allowed; the rest is asked for on the phone
  HAD=(); for o in SYSTEM_ALERT_WINDOW WRITE_SETTINGS 10008; do there $APP && granted $o && HAD+=("$o"); done
  phone am start -W -a android.settings.SETTINGS >/dev/null   # a home app that is replaced while it is on the screen can crash
  local first=() x; for x in $HELPER $APP; do there $x || first+=("$x"); done
  # HyperOS refuses for a while to start an app that was ended several times, and every install ends it
  if same radio/HilariOS-Radio.apk $HELPER; then step "Helper for Wi-Fi and Bluetooth"; echo "ok (the same as before)"; else put radio/HilariOS-Radio.apk "Helper for Wi-Fi and Bluetooth"; fi; [[ " ${first[*]} " != *" $HELPER "* ]] || FRESH+=($HELPER)
  put HilariOS.apk "HilariOS"; [[ " ${first[*]} " != *" $APP "* ]] || FRESH+=($APP)
  for o in "${HAD[@]}"; do phone appops set $APP "$o" allow; done
  # Android leaves an app installed over USB uncompiled and works it out line by line while it runs
  step "Compiled"; phone cmd package compile -m speed -f $APP | tail -1
}

allow() {
  phone "pm grant $APP android.permission.WRITE_SECURE_SETTINGS; pm grant $APP android.permission.READ_CONTACTS; pm grant $HELPER android.permission.WRITE_SECURE_SETTINGS
    cmd notification allow_dnd $APP; dumpsys deviceidle whitelist +$APP" >/dev/null
  # Android tells nothing to an app that has never run, and this one has to hear when HilariOS is removed (Gone.java). So it is called once
  phone content call --uri content://$HELPER --method hello | grep -q '^Result' && HELLO=1 || HELLO=0
  # On HyperOS only a finger can give these for good, so the phone asks for them. Everywhere else they are simply given
  [ $XIAOMI = 1 ] || phone "appops set $APP SYSTEM_ALERT_WINDOW allow; appops set $APP WRITE_SETTINGS allow"
}

# Our service, on or off, in the list of all of them. Read and written in one go on the phone: somebody may depend on another one (TalkBack)
service() {
  phone "l=\$(settings get secure enabled_accessibility_services) || exit 1; [ \"\$l\" != null ] || l=; n=; IFS=:
    for s in \$l; do case \"\$s\" in $APP/*|'') ;; *) n=\"\$n\${n:+:}\$s\";; esac; done; unset IFS
    [ $1 = off ] || n=\"\$n\${n:+:}$SERVICE\"
    if [ -n \"\$n\" ]; then settings put secure enabled_accessibility_services \"\$n\" && settings put secure accessibility_enabled 1
    else settings delete secure enabled_accessibility_services >/dev/null; settings put secure accessibility_enabled 0; fi && echo written" | grep -q written
}

# The proof: a swipe up in Settings leads home. Only then may the buttons of the phone go
prove() {
  phone am start -W -a android.settings.SETTINGS >/dev/null; sleep 0.8
  [[ "$(front)" == com.android.settings/* ]] || return 1
  local w h out; read -r w h < <(phone wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')
  out=$(phone "t=\$(date '+%m-%d %H:%M:%S.000'); input swipe $((w / 2)) $((h - 6)) $((w / 2)) $((h * 55 / 100)) 120 && echo swiped; sleep 1.2; logcat -d -T \"\$t\" -s HilariOS | grep -o 'asking for the home screen'; logcat -d --pid=\$(pidof $APP) -s HilariOS | grep -o 'rescue page'")
  [[ "$out" == *swiped* && "$out" != *"rescue page"* && "$(front)" == $APP/*Home ]] || return 1
  # HyperOS has no swipe of its own while a home screen from outside is in use, so it has to have been ours. On plain Android its own may have been quicker
  [ $XIAOMI = 0 ] || [[ "$out" == *asking* ]]
}

# "granted" is listed once for every user of the phone (a second space of HyperOS is number 999), and only the first one counts
has() { phone dumpsys package "$1" | grep "permission.$2: granted=true" | grep -qvE 'userId=[1-9]'; }

on() {
  step "Permissions"; allow
  local missing="" p
  for p in WRITE_SECURE_SETTINGS READ_CONTACTS; do has $APP $p || missing="$missing $p"; done
  # without these nobody would switch the phone's pop-ups on again after a removal by hand
  has $HELPER WRITE_SECURE_SETTINGS || missing="$missing helper"
  if [ -z "$missing" ]; then echo ok; else echo "missing:$missing"; there $HELPER || echo "The helper is not on the phone: ./install.sh puts it there."; echo "On a Xiaomi phone \"USB debugging (Security settings)\" has to be on as well, in the developer options."; [ $OURS = 1 ] || { back_out "HilariOS cannot work like this."; }; fi
  # "process is bad": HyperOS does not start an app for a while that was ended several times, and every install ends it
  [ $HELLO = 1 ] || { step "Helper"; echo "does not answer yet. After several installs in a row HyperOS holds it back for some minutes; until then the Wi-Fi and Bluetooth buttons do nothing. ./install.sh repair looks again."; }
  awake
  step "Home screen and gestures"
  phone cmd role add-role-holder android.app.role.HOME $APP >/dev/null
  # Sometimes Android does not connect the service right after an install, and it forgets the home screen when that has crashed: look, and try again
  local ok=0 n
  service on
  for n in 1 2 3 4; do
    sleep 2
    [ "$(home)" = $APP ] || phone "cmd role add-role-holder android.app.role.HOME $APP; cmd package set-home-activity $APP/.Home" >/dev/null
    strips || { sleep 2; strips || { service off; sleep 1; service on; continue; }; }
    prove && { ok=1; break; }
  done
  if [ $ok = 0 ]; then
    echo "do not work"
    if [ $OURS = 1 ]; then
      service off; own_things
      echo "HilariOS stays the home screen, with the buttons and pop-ups of the phone. ./install.sh repair tries again, ./install.sh off brings the old home screen back."; exit 1
    fi
    back_out "What the app said: adb logcat -d -s HilariOS"
  fi
  echo ok
  step "Messages and badges"; phone cmd notification allow_listener $LISTENER >/dev/null; sleep 1
  phone settings get secure enabled_notification_listeners | grep -q $APP && echo ok || echo "not allowed"
  if [ $XIAOMI = 1 ]; then
    step "Buttons hidden"; for n in 1 2 3 4 5 6; do [ "$(phone settings get global force_fsg_nav_bar)" = 1 ] && break; sleep 1; done; [ "$n" -lt 6 ] && echo ok || echo "not yet, the app does it when it is ready"
    # A button of ours in HyperOS's own panel (Door.java)
    phone settings get secure sysui_qs_tiles | grep -q "$TILE" || phone cmd statusbar add-tile $TILE
  else
    # Android's own thin bar instead of its three buttons: those would lie over the dock
    [ "$(phone settings get secure navigation_mode)" = 2 ] || phone cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural >/dev/null
  fi
  phone input keyevent KEYCODE_HOME
  local ask=(); granted SYSTEM_ALERT_WINDOW || ask+=("pop-up windows"); granted WRITE_SETTINGS || ask+=("system settings"); [ $XIAOMI = 0 ] || granted 10008 || ask+=("autostart")
  if [ ${#ask[@]} -gt 0 ]; then echo; echo "Last step, on the phone: it asks for ${#ask[@]} switch(es) that only a finger can press ($(printf '%s, ' "${ask[@]}" | sed 's/, $//'))."; else echo; echo "Done."; fi
}

# ---- off ---------------------------------------------------------------------------------------------------------------
# The buttons of the phone and its pop-ups for messages and calls. Without them and without us nobody would see a call
# own_things [home screen]: all in one go, so that no cable can come between them. Without its old home screen the phone always gets its buttons:
# they may have been hidden before, but only that home screen has the swipes to go with it
own_things() {
  local b=0; [ -z "${1:-}" ] || [ "$(before buttons)" != 1 ] || b=1
  phone "[ -z '${1:-}' ] || cmd role add-role-holder android.app.role.HOME '${1:-}'; settings put global heads_up_notifications_enabled 1; [ $XIAOMI = 0 ] || settings put global force_fsg_nav_bar $b"
}

# First the phone gets back what is its own, then ours goes: wherever this breaks off, somebody holding the phone can go home and be called
off() {
  local was mode now; was=$(before home); mode=$(before mode)
  own_things "$was"
  if [ $XIAOMI = 1 ]; then case "$mode" in ''|null) ;; *) phone settings put secure navigation_mode "$mode";; esac
  elif [ "$mode" = 0 ]; then phone cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton >/dev/null
  elif [ "$mode" = 1 ]; then phone cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.twobutton >/dev/null; fi
  service off || stop "the phone does not answer. Look at the cable, then run ./install.sh off again."
  phone cmd notification disallow_listener $LISTENER >/dev/null; sleep 1
  phone "pm revoke $APP android.permission.WRITE_SECURE_SETTINGS; pm revoke $APP android.permission.READ_CONTACTS
    cmd notification disallow_dnd $APP; appops set $APP WRITE_SETTINGS default; dumpsys deviceidle whitelist -$APP; cmd statusbar remove-tile $TILE" >/dev/null 2>&1
  phone "[ \"\$(settings get global overlay_display_devices)\" = $SCREEN ] && settings delete global overlay_display_devices" >/dev/null
  own_things "$was"   # our app may have had a last word in between
  now=$(phone "echo \"\$(settings get global heads_up_notifications_enabled) \$(settings get global force_fsg_nav_bar)\"")
  [[ "$now" == 1\ * ]] && { [ $XIAOMI = 0 ] || [ "${now#* }" != 1 ] || [ "$(before buttons)" = 1 ]; } && [ -n "$(home)" ] && [ "$(home)" != $APP ] || stop "not everything could be put back (home screen: $(home), pop-ups and buttons: $now). Look at the cable, then run ./install.sh off again."
  phone "rm -f $BEFORE; input keyevent KEYCODE_HOME"
  echo "home screen: $(home)"
}

# It did not work: nothing of it may stay, but only what this run has brought is taken off the phone
back_out() {
  (off) >/dev/null || stop "it did not work, and the phone stopped answering while everything was put back. Look at the cable, then run ./install.sh off. $1"
  local x; for x in "${FRESH[@]}"; do phone pm uninstall "$x" >/dev/null; done
  stop "the phone is as it was before. $1"
}

look
case "${1:-install}" in
  install) awake; remember; install; on;;
  repair) there $APP || stop "HilariOS is not on this phone: ./install.sh"; awake; remember; on;;
  # also after the app has been removed by hand, as long as the record is there
  off) there $APP || [ -n "$(before home)" ] || stop "HilariOS is not on this phone."; remember; off;;
  remove) there $APP || there $HELPER || [ -n "$(before home)" ] || stop "HilariOS is not on this phone."
    if there $APP; then
      # an app that never got to its first arrangement has none, and has to be removable all the same
      if [ "$(phone "ls $FILES/layout.txt >/dev/null 2>&1 && echo yes || echo no")" != no ]; then
        ./layout.sh get layout.before-removal.txt | sed 's/^Saved/Your arrangement: saved/' || stop "your arrangement could not be saved, so nothing was removed."
      fi
      remember; off; phone pm uninstall $APP
    elif [ -n "$(before home)" ]; then remember; off; fi
    ! there $HELPER || phone pm uninstall $HELPER; echo "HilariOS is gone.";;
  *) sed -n '4,7s/^#//p' "$0"; exit 1;;
esac
