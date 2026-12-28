---
paths:
  - "src/io/github/mehdii000/hilarios/Chip.java"
  - "tests/calls13.txt"
---
# Android 13

Tried on a Redmi Note 12 Pro (`sweet`, HyperOS 1, API 33). What is different there:

- `HardwareBufferRenderer` does not exist. `Chip.java` paints onto a surface nobody sees instead. Everything newer than API 33 stays behind a check of `SDK_INT`, and in a class of its own if it is a class.
- **A call or an alarm opens on the whole screen by itself** while HyperOS's pop-ups are off. So the island waits 0.9 seconds and stays away as long as that screen is in front (`Island.aside`). Leaving it brings the island up. That is why `tests/calls.txt` does not pass there, it expects the island at once: use `tests/calls13.txt`.
- `device_config` knows no overrides: "apps stay in memory" is gone after every restart of the phone, only adb sets it again.
- **The wallpaper is shown enlarged** by `config_wallpaperMaxScale` (1.2) unless the home screen asks for less, which only system apps may do. The glass then does not fit the picture behind it, unless the picture is stored that much smaller with mirrored edges (`Wall`).
- **HyperOS 1 keeps the messages underneath its control centre.** Told to turn over, the panel goes and the messages are left over under ours, with the focus. So once the panel has gone (`Gestures.gone`), Android's own word closes the messages (`GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE`). It closes only them, never the panel, so the order matters. Asked by the name of the system (`ONE`), not by Android's number: HyperOS 1 also exists on Android 14.
- A Do Not Disturb that HyperOS began can be ended by us there, so the button simply switches it off. Newer Android refuses, then its page opens.
- Night Shift reaches the screen (the colour matrix in `dumpsys SurfaceFlinger` becomes 1, .75, .51).
- What a button in the island sends can wait up to ten seconds behind the background work of other apps. That queue is Android's, HyperOS's own buttons wait in it too.
- The volume has 150 steps, and `cmd audio set-volume` does not exist: the tests also use `cmd media_session volume`.
- Tests: `Play.java` touches through `InputManager`. `library.sh` counts the pages, and with another set of apps it needs to be told where Calculator lies. The others look up Settings, Clock and Calculator in the layout on the phone (`at`): on another home screen a fixed place is somebody's private app.
- Once Autostart is switched on, `appops get <app> 10008` says "No operations" there, not "allow". Off is "ignore" (`granted` in `install.sh`).
- `input tap` on the little switch of "Can modify system settings" does nothing there, a tap on its row does.
