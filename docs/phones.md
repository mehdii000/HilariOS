# Phones

| Phone | System | State |
|---|---|---|
| Xiaomi Redmi Note 13 4G (`sapphire`) | HyperOS 2, Android 15 | built and measured here, in daily use; the suites of `on_phone.sh` and a restart |
| Xiaomi Redmi Note 12 Pro (`sweet`) | HyperOS 1, Android 13 | 0.1.0 is the home screen there; eight suites of `on_phone.sh` pass, a restart is not tried yet. `android13.md` says what is different |
| Android emulator, 1080 x 2400 | plain Android 15 | most suites run: Control Centre with its menus, island, volume bar, search, icon styles, touch feedback. No torch, no calculator and no HyperOS there, so some checks cannot pass |
| The same with 720 x 1600, 1080 x 2340, 1080 x 2460, 1080 x 2520, 1220 x 2712, 1440 x 3088 | plain Android 15 | looked at in pictures, place by place (`docs/sizes.md`); at 720 x 1600 and 1440 x 3200 also seven suites of `on_phone.sh`. No real phone of these sizes yet |

Every other phone: nobody knows. If its screen is long and narrow (about 19.3:9 to 21:9, at least 720 wide) and it has Android 13 or newer, `./install.sh` will try, prove that the swipes work, and take everything back if they do not.

## Trying a new one

1. `./build.sh && ./install.sh`, and keep what it prints.
2. By hand: swipe home, hold for the switcher, back from both edges, pull down the Control Centre, press the volume keys, ring an alarm, take a call. Then restart the phone and look again.
3. `tests/on_phone.sh deck along control volume` runs four of the suites. They open only Settings, Clock and Calculator. On a virtual phone some lines say WRONG for good reasons: it has no `com.miui.calculator` and no torch, and its Clock does not say when a timer ends, so the island cannot stop it (`dial`). With Android's own launcher switched on, `along` also fails (see below).
4. Open an issue with the name of the phone (`adb shell getprop ro.product.device`), its system, and what did not work.

## What is known to differ

- **The place of the volume keys.** `Volume.keys` has a list. A phone that is not in it gets 30 % from the top. To try a value: `adb shell "echo <pixels> > /sdcard/Android/data/io.github.mehdii000.hilarios/files/keys"`.
- **The camera hole.** The island is drawn around a camera in the middle at the top.
- **The app switcher on plain Android is still Android's own.** With gesture navigation its launcher listens to the whole screen and takes every swipe from the bottom. Going home looks like ours, swiping up and holding opens theirs. HyperOS does not do that. A way out, so far only tried on the virtual phone: switch that launcher off with `adb shell pm disable-user --user 0 com.android.launcher3`, then our switcher works in full. `adb shell pm enable com.android.launcher3` brings it back, and has to come before `./install.sh off`, or there is no other home screen to go to. On other phones the launcher has another name. The installer does not do this by itself.
- **Plain Android takes a pull from the very top away** after about 60 pixels and gives it to its own status bar. Over an app our panel opens all the same and closes Android's behind it (`Gestures.robbed`, `Gestures.behind`); it just does not follow the finger to the end.
- **Over Android's own Settings the switcher and the motion home cannot be seen** on plain Android: Settings asks for all layers of other apps to be hidden (`HIDE_NON_SYSTEM_OVERLAY_WINDOWS`), and `Stage` uses such a layer so that the status bar stays on top. The gestures still work. A way out: the kind of layer that belongs to the accessibility service, as when `below` is false. Until then `deck`, `cards` and `pane` cannot pass there, because they open Settings. They also need an app called `com.miui.calculator`.
- **Plain Android draws the wallpaper a tenth larger than it is** (`config_wallpaperMaxScale` 1.10), and only system apps may ask for less (`setWallpaperZoomOut`). So it gets a picture that is smaller by as much, with its edges mirrored outwards (`Wall.enlarged`), and on the screen it lies exactly behind our glass. HyperOS stopped doing that with Android 14 and gets the picture as it is.
- **On plain Android the clock and the battery begin further out** than on HyperOS, so a bit of each would look out at the corners of the opened island. There it throws a shadow (`Island.SHADE`): dark over the home screen, where it hides them, light over an app, where it only softens them. On white a dark one is a smudge.
- **No version of HyperOS means another maker,** not an old HyperOS (`Gestures.one`): the button for the phone's own panel once did nothing there.
- **HyperOS** forgets permissions that came over USB: `gestures.md`.
- **Other screens:** `docs/sizes.md`. Shorter ones than about 19.3:9, tablets and foldables are refused. `FORCE=1 ./install.sh` skips the check, for whoever works on that.
