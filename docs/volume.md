---
paths:
  - "src/io/github/mehdii000/hilarios/Sound.java"
  - "src/io/github/mehdii000/hilarios/Volume.java"
  - "tests/volume.sh"
  - "tests/plugs.sh"
  - "tests/route.sh"
---
# The volume (`Sound.java`, `Volume.java`)

Tests: `on_phone.sh volume`, `tests/plugs.sh` with real headphones, `tests/touch.sh`.

- **`Sound` is the only one who knows how loud it is and where it plays.** The bar beside the keys and the Control Centre show what is in there, and bring their wishes there. Never set or read a volume anywhere else.
- **Every device has a volume of its own**, and Android does not announce a change of device as a change of volume (`STREAM_DEVICES_CHANGED_ACTION` does, only the system can send it). So each wish carries the device it was meant for and is thrown away if another one plays by then: what was right for the loudspeaker must never go into headphones. This was the fault in the Control Centre.
- **Asked where something plays, Android 15 says "nowhere" when it is Bluetooth**, to every app without the Bluetooth permission: it compares the address of the headphones in two lists and masks it in only one. So "nowhere" means Bluetooth, and `Sound.hidden` finds the headphones by their kind. Without it the bar showed the right level with the symbol of the loudspeaker. A made-up device (`tests/route.sh`) has nothing to mask and cannot show this: try real headphones after every change to `Sound.out`, with `tests/plugs.sh` running.
- Casting: Android repeats our own wish for about a second before it knows the real value. We ask again after 1.2 s.
- **The keys come through the accessibility service** (`flagRequestFilterKeyEvents`): only volume up and down mean anything, everything else is passed on untouched, nothing is kept or logged. With the screen off, while the phone rings and in the camera HyperOS keeps them.
- They reach us 156 ms after the press: Android waits for key combinations (screenshot) first. HyperOS's own bar waits just as long. Touches take 0.45 ms longer with the filter on (`tests/touch.sh`).
- Where the keys are on the Redmi Note 13 (720 px) is a guess until somebody has pressed beside them: `adb shell "echo <pixels> > /sdcard/Android/data/io.github.mehdii000.hilarios/files/keys"`, counted from the top. A phone that is not in the list (`Volume.keys`) gets the usual place.
- **The bar keeps the edge gesture away from itself** (`Volume.reach`, `setSystemGestureExclusionRects`). Without it a finger that slides along the bar and a little inwards was taken as "back", and the bar let go in the middle.
- If the volume is changed on a headset itself, HyperOS may still show its own panel.
- In tests, `cmd media_session volume --set` does nothing on Android 15; `cmd audio set-volume 3 8` works. `input keyevent` goes past the key filter, a made-up keyboard (`uinput`) does not. **Note the volume before a test and put it back.**
