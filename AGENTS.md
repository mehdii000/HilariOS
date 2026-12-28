# HilariOS

A home screen for Android that looks and moves like a current iPhone and costs next to nothing: home screen, gestures, app switcher, App Library, Control Centre, island, search, volume bar. Plain Java, no libraries, GPL-3.0-or-later. Built on a Redmi Note 13 4G (Android 15, HyperOS 2, 1080 x 2400, 120 Hz); all numbers mean that phone.

**This file is what always counts. Everything else is in `docs/`, one file per subject. Before you change or judge a file, read its subject in the table below.** `DESIGN.md` is the measure for everything that can be seen or felt.

## Never

- No cloud, no internet permission, nothing typed, read or shown is stored or logged.
- App lists, `layout.txt`, keystores, films and raw logs of somebody's phone stay out of git and out of prompts.
- In a test, never open notes, chats, the photo picker or the notification shade, and never repeat what you happen to see there.
- Do not lock, restart or change the settings of the phone in front of you without asking its owner.
- Copy how iOS looks. No Apple code, no Apple files.
- No new permission, and no second use of an old one, without an issue that says what for. `PRIVACY.md` changes in the same commit.
- The accessibility service never reads the screen (`canRetrieveWindowContent="false"`).

## Every permission, and for what only

| Permission | Only for |
|---|---|
| `WRITE_SECURE_SETTINGS` | `force_fsg_nav_bar` (`Gestures.bar`), `heads_up_notifications_enabled` (`Gestures.popups`), `overlay_display_devices` (`Ear`, during a call, taken back right after). When their button or their switch in the search is pressed: `low_power`, `night_display_activated`, `location_mode`, NFC |
| `WRITE_SETTINGS` | brightness (also automatic), rotation lock, hotspot, time until the screen goes off; only when pressed |
| Notification access | the island may show title, text and sender while they are there, also for locked apps; badges, music, timers |
| `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE` | names of networks while their menu is open; whether the hotspot is on |
| `SYSTEM_ALERT_WINDOW` | the window in which apps fly out of their icon and back (`Stage`), and starting an app from it |
| `REQUEST_DELETE_PACKAGES` | "Remove App": Android asks the owner, we never remove anything ourselves |
| `ACCESS_NOTIFICATION_POLICY`, `SET_ALARM`, `VIBRATE` | the button Do Not Disturb and its choices; "Start Timer" on the dial; touch feedback |
| `SET_WALLPAPER` | the home screen's, when somebody presses the tick. Never the lock screen's |
| `READ_CONTACTS` | the search, while somebody types |
| Key filter | volume up and down, every other key goes on untouched |
| Helper `io.github.mehdii000.hilarios.radio` | Wi-Fi and Bluetooth. Its `WRITE_SECURE_SETTINGS`: only to switch the pop-ups on again after this app was removed (`Gone`) |

## Nothing is optional

A feature is on after `./install.sh`, for everybody, without a second command, a file or a question from an agent. What only a finger on the phone can allow, the home screen asks for itself (`Setup.java`). So:

- No switch that has to be found first. A choice somebody may want to change later lives in the Control Centre or in a menu.
- Whoever adds a permission adds it to `install.sh`, to its way back (`off`), and to the table above. If HyperOS forgets it at a restart, also to `Setup.java`.
- **Nobody may be left without a way home or without calls.** The phone's buttons and pop-ups go only when ours are proven to be there, and come back when ours are gone: `docs/gestures.md`.

## One of each

Whatever exists is used again. A second version of any of these is a fault:

- **Glass** is `Glass.CORE`. **Icons** come from `Style.icon`, never drawn directly. **Vibration** is `Buzz.play` or `g.tap`. **Motion** is a `Spring`, only fades are timed.
- **How loud and where** only `Sound` knows. **The torch** goes only through `Lamp`. **The wallpaper** changes only in `Wall.use`.
- **New things** go into a table: `Module.ALL` (Control Centre), `Paper` (wallpapers), `Source.ALL` and `assets/settings.txt` (search).
- **How large the screen is** only `Size` knows. Everything is drawn on a sheet 1080 wide: `docs/sizes.md`.
- **Windows and pictures** use `Gestures.real(context)`, never `getApplicationContext()`.

## How it has to be built

- **Locks, always in this order:** `Scene.LOADING`, `Store.MAKING`, `Scene.class`, then `Store` or `Live`. Ask Android for things before taking one.
- **Threads:** the motion thread does nothing slow. No files, no icons, no calls into Android that can wait. Slow things run on `Gestures.later`, the radios on their own thread.
- When nothing moves, nothing is drawn. Nothing polls.
- Look for the rule before choosing a delay. "Again after 10 seconds" failed after a restart, watching the setting did not.
- Every state that can get stuck has a way out by time.
- After a restart of the phone everything comes back without the PC. A permission given over USB may not: `docs/gestures.md`.
- Anything newer than Android 13 (API 33) stays behind a check of `SDK_INT`.
- `tools/format.sh` gives the code its shape. Comments say why, in plain words, not what. Time marks for a measurement come out again before the final build.

## Build, install, check

| What | Command |
|---|---|
| Build, install (everything at once, takes itself back if it does not work; must say `gestures   ok`) | `./build.sh`, `./install.sh` |
| Repair only; back to the old home screen; take it off the phone (**its layout goes too**) | `./install.sh repair`, `off`, `remove` |
| Checks on the phone, one after the other | `tests/on_phone.sh control big menus modules holds switches theirs net feel deck along cards pane library volume style gallery spotlight` |
| Everything after a restart (**needs the PIN of the owner, ask first**) | `tests/restart.sh` |
| Crashes | `adb shell logcat -d -b crash` |
| Shape of the code | `tools/format.sh`, `tools/format.sh check` |
| These notes | `python3 -I tests/notes.py` |

All other tests, late frames, launch times and films: `docs/testing.md`. The values to beat: `docs/numbers.md`. What goes wrong most often:

- **Empty output:** `adb devices` first, the cable is loose.
- **One test at a time**, on a phone nobody is using (`tests/film/free.sh`).
- **Look which app is in front before every single tap.** Tests open only Settings, Clock, Calculator and HilariOS Bell.
- Never `uiautomator dump`, `am crash` or `am force-stop`; `am kill` ends an app.
- After an install compare the checksums of `HilariOS.apk` and of the file on the phone: it can fail quietly. The version stands in the file `VERSION`.
- Put back what a test changes, volumes too. Never set a volume to 0.

## Where the rest is

| When you touch | Read |
|---|---|
| **anything that can be seen or felt** | `DESIGN.md`: from looking at the iPhone to the measuring |
| `Stage` `Scene` `Home` `Store` `Library` `Scroll` `Spring` | `docs/motion.md`: opening, closing, drawing, starting |
| `Deck` `Hold` `Frost`, the cards in `Stage`, the bar in `Gestures` | `docs/switcher.md`: the app switcher, from app to app |
| `Gestures` `Setup` `Rescue`, the manifest, `install.sh` | `docs/gestures.md`: edges, the service, what HyperOS takes away |
| `Glass` `Light` `Soft` | `docs/glass.md` |
| `Control` `Big` `Module` `Grid` `Arrange` `Switches` `Signs` `Quiet` `Door` `Unlock` `Lamp`, `radio/` | `docs/control.md` |
| `Menu` `Edit` `Layout` `First` `Island` `Note` `Notices` | `docs/island.md`: long press, arranging, messages, calls, alarms |
| `Find` `Source` `People` `Sums` | `docs/search.md` |
| `Style` `Looks` `Parts` `Live` | `docs/icons.md` |
| `Paper` `Wall` `Gallery` | `docs/wallpaper.md` |
| `Sound` `Volume` | `docs/volume.md` |
| `Buzz` | `docs/buzz.md` |
| `Ear` | `docs/ear.md` |
| `Chip`, a phone with Android 13 | `docs/android13.md` |
| `Size` `App`, a place on the screen, another size | `docs/sizes.md` |
| another phone | `docs/phones.md` |
| `tests/` | `docs/testing.md`, `docs/numbers.md` |
| what a file does | `docs/files.md` |

## Keeping these notes useful

- **What was learned goes to its subject in `docs/`**, next to the rule it belongs to, once. Here only what counts whatever one touches.
- Write the rule and the reason, not the story: "never X, because Y (date)". Replace what is no longer true instead of adding to it.
- Numbers go to `docs/numbers.md`. Nothing about a person or their phone goes into any of these files.
- `tests/notes.py` stops this file at 10 KB and finds dead names, missing subjects and files nobody describes. Run it before every commit.
