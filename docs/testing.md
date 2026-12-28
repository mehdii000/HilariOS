---
paths:
  - "tests/**"
---
# Tests: what there is, and the traps

What is run after every change, and the traps that cost the most, are in `AGENTS.md`. `on_phone.sh <names>` runs the files of these names in `tests/`.

## What there is

| What | Command |
|---|---|
| Build | `./build.sh` (plain SDK tools, no Gradle) |
| Install, compile, repair permissions | `./install.sh`, must say `Home screen and gestures   ok` |
| Repair only; back to the old home screen; take everything off the phone | `./install.sh repair`, `off`, `remove` |
| Switcher: 11 ways in and out | `tests/on_phone.sh deck` |
| From app to app along the bottom bar: the order, both ends, there and back, from the home screen | `tests/on_phone.sh along` |
| The cards: menu of a held card, Close All, throwing away, beginning afresh, Force Stop | `tests/on_phone.sh cards` |
| **Another screen size**: 24 places as pictures to look at (a minute and a half, only on a virtual phone) | `tests/sizes.sh <folder> 1220x2712 480` |
| App Library: 6 checks | `adb shell sh < tests/library.sh` |
| Menu, arranging, island: pictures to look at | `tests/arrange.sh <folder>` |
| Messages in the island: swipe, tap, over an app | `tests/play.sh tests/notes.txt <folder>` |
| Messages pulled open: whole text, button, one that waits | `tests/play.sh tests/details.txt <folder>` |
| **What a restart undoes**: when everything is back, permissions, settings, choices, crashes. Three minutes. **Restarts the phone, needs the PIN of its owner: ask first** | `tests/restart.sh` |
| Made-up call and alarm, with their buttons | `tests/play.sh tests/calls.txt <folder>`, on Android 13 `tests/calls13.txt` |
| Calls with a broken ear sensor (45 seconds) | `tests/ear.sh` |
| The end of a real timer in HyperOS's Clock (rings!) | `tests/play.sh tests/timer.txt <folder>` |
| Ring one kind, or film it as a sheet of pictures | `tests/bell.sh <kind>`, `tests/bell.sh look <kind> <picture.png> [ms ...]` |
| Control Centre: every switch there and back, sliders, ways out (50 seconds) | `adb shell sh < tests/control.sh` |
| Its large views, every option (40 seconds); a real timer, started and stopped | the same with `tests/big.sh`; `tests/dial.sh` |
| 14 ways to pull it down; HyperOS's panel must turn into ours | `tests/pull.sh`; `tests/net.sh` |
| Its player with a made-up song | `SONG=40 tests/play.sh tests/player.txt <folder>` (note the volume before, it moves it) |
| Swipe up while HyperOS's own panel or its small menu is open: 8 checks | `adb shell sh < tests/theirs.sh` |
| The menus behind a long press (Wi-Fi, Bluetooth, sound with haptics, battery saver, power, ...): 24 checks | `adb shell sh < tests/menus.sh` |
| The switches in "Add a Control": location, NFC, stay awake, mobile data, hotspot, Auto-Lock, the way there and back for dark and flight mode, and the hotspot without its permission: 14 checks. **The phone has no network for some seconds** | the same with `tests/switches.sh` |
| Arranging the Control Centre: move, resize, take away, add, an app, reset, a file with nonsense: 14 checks | the same with `tests/modules.sh` |
| A long press that just misses a button opens that button, arranging only begins on a free place, nothing is switched: 13 checks | `tests/on_phone.sh holds` |
| Does the finger feel the right thing, at every strength, on both kinds of motor? 10 checks. | `adb shell sh < tests/feel.sh` |
| Opened and closed again at once: does the app flash up full screen? | `tests/quick.sh <folder> ...` (the head of the file explains the numbers), `SLOW=700` with HilariOS Bell as a slow app |
| Cards of locked apps: behind glass, nothing sharp kept, there and back (only pretends that Clock is locked) | `tests/on_phone.sh pane` |
| What can still be made out on such a card: photographs made-up pages of HilariOS Bell (bank, chat, face) into a folder, look at them yourself | `tests/frost.sh <folder>` |
| Several of the tests that run on the phone, one after the other, stops when the phone rings (WhatsApp and the like too: `RINGS` in `tests/film/free.sh`); the owner's arrangement of the Control Centre is put aside and back | `tests/on_phone.sh theirs net menus feel control big modules switches deck` |
| On the lock screen (**locks the phone**, ask first; blinks the torch) | `adb shell sh < tests/locked.sh` |
| The edges of the screen: taps and typing right next to them, back | `tests/edges.sh <folder>` |
| The gallery of wallpapers: opens, looks, blur, every way out without a change, taking one, Android shows the same, the lock screen keeps its own. Leaves out wallpapers with a look of their own | `tests/on_phone.sh gallery` |
| The search: pull, tap, every way out, apps, settings, one switch there and back, Return, sums, the menu, taps right next to the switch, nothing typed in the log, the hotspot without its permission: 28 checks. Contacts are off meanwhile | `tests/on_phone.sh spotlight` |
| Sums and units of the search, on the PC, one second | `tests/pc/run.sh` |
| The volume bar: steps, holding, both ends, finger, call, casting, another device in the middle of it: 39 checks, a minute (needs HilariOS Bell) | `tests/on_phone.sh volume` |
| The same with real headphones, in the hands of the owner: what plays, how loud, whose panel | `adb shell sh < tests/plugs.sh` |
| How long a touch takes until an app has it, with and without the key filter | `adb shell sh < tests/touch.sh` |
| What the icons wear: every kind, light, dark, sliders, like the phone, quick choices, every way out: 27 checks, a minute and a half | `tests/on_phone.sh style` |
| Pictures and films without anybody's apps: sixteen made-up ones with icons of our own | `tests/demo.sh install`, then `tests/demo.sh home` (only on a virtual phone, it replaces the arrangement) |
| Pictures of the phone side by side, for a page | `python3 tests/film/row.py <out.webp> <picture> ...` |
| The two showcase films, from recordings to sound | `tests/film/showcase/README.md` |
| Any gestures, with pictures | `tests/play.sh <script> <folder>` (words: `tests/film/Play.java`) |
| Cost of standing still, in percent of a core | `adb shell sh < tests/cost.sh` |
| Fetch or send the layout | `./layout.sh get`, `./layout.sh put` |
| Launch times | `tests/launch_run.sh <label> 2` |
| The home screen's own start, builds in turns | `tests/start.sh old.apk new.apk old.apk new.apk` (the last one stays installed) |
| Late frames, opening and closing | `tests/hitch_run.sh <label>` |
| Late frames of the Control Centre | `adb shell sh < tests/control_hitch.sh > out`, then `python3 -I tests/hitch.py <label> GlassControl < out` |
| Late frames of its large views | the same with `tests/big_hitch.sh` |
| Late frames of the gallery of wallpapers | the same with `tests/gallery_hitch.sh` and `io.github.mehdii000.hilarios.Home` |
| Late frames of the search: pull, tap, typing, scrolling, closing | the same with `tests/spotlight_hitch.sh` and `io.github.mehdii000.hilarios.Home` |
| Late frames while pages move, and on the way to all apps | the same with `tests/page_hitch.sh` and `io.github.mehdii000.hilarios.Home` |
| Late frames of the switcher; of the App Library | the same with `tests/deck_hitch.sh` and `GlassStage`; `tests/library_hitch.sh` and `hilarios.Home` |
| Late frames of a list in another app, for changes to the phone itself | `adb shell sh < tests/scroll.sh`, before and after |
| Late frames of an opened folder and the menu | the same with `tests/glass_hitch.sh` and `io.github.mehdii000.hilarios.Home` |
| Did anything flash in that film? | `python3 tests/film/flash.py <folder> "<text of a slow line>"` |
| Crashes | `adb shell logcat -d -b crash` |
| Are the notes short, complete and true? On the PC, under a second | `python3 -I tests/notes.py` |

- `deck.sh`, `library.sh`, `launch.sh`, `soft.sh`, `scroll.sh` and all files `*_hitch.sh` run **on the phone**. Started on the PC they print empty results that are easy to mistake for a pass or a loose cable.
- After every install compare checksums: `sha256sum HilariOS.apk` and the file behind `adb shell pm path io.github.mehdii000.hilarios`. An install can fail quietly. Do not change the version code: a higher one blocks going back to an older build.
- One phone, so phone tests run one after the other. A full round takes about three minutes.

## Traps

- Check which app is in front **before every single tap**, and stop at the first surprise. A blind loop once sent 23 taps into a private app.
- Tests open only Settings, Clock and Calculator, and play a made-up silent song (`SONG=20 tests/play.sh ...`). `tests/film/free.sh` says whether the phone is free.
- A finger that holds an icon or folder and then moves drags it, and the others make room: that really changes the layout of the phone. Fetch it with `./layout.sh get <file>` before a test with long presses and compare afterwards.
- `play.sh` checks the front app before every touch (`need` says which one). A long press on the search capsule once opened the App Library, and the next tap landed in the calendar.
- Before every tap on the pill: `unseen island gone`. A tap that came after an alarm had ended opened the calendar behind it.
- HyperOS does not start an app for a broadcast if it was installed or closed several times shortly before ("proc frequent died"). Open HilariOS Bell once first. The helper for Wi-Fi and Bluetooth is hit by this too, after about four installs in a quarter of an hour: so `radio/build.sh` keeps a helper that has not changed and `install.sh` leaves it alone.
- **A load for "busy phone" has to count to a number and end.** `timeout 25 sh -c 'while :; do :; done' &` on the phone went on for five minutes after its `timeout` was killed, and the measurements after it were worthless. Look at the end: `ps -A -o USER,ARGS | grep '^shell *sh$'`.
- Messages stay out of films while `files/quiet` is younger than ten minutes.
- A test timer has to be stopped, or it rings. Swiped off the island it is still running: stop it in the Clock app.
- The first tap after an install is slow. Do not count it. The first start too: all icons are made anew, 2.3 s.
- Recording a film slows the phone. Times come from `launch_run.sh`, not from films.
- `dumpsys input` also prints an old picture of all windows, "at time of last ANR". Cut it off before counting, or `gestures: working` is said of a phone where nothing works.
- Empty output: run `adb devices` first, the cable is loose.
- Never change `on_phone.sh` (or any shell script) while it runs: bash reads on from the changed file, and the whole run began again.
- A test that did not find what it expected may have been met by a message: it lies over the corner for some seconds, and the pull opens it, as it should. `on_phone.sh` waits for that; a test started by hand does not.
- Whether the torch is on: `settings get global torch_state`. The history in `dumpsys media.camera` leaves out some of the switching off.
- A long press on a button without a menu presses it when let go. A test that holds a finger somewhere has to compare the settings afterwards, as `holds.sh` does.
- `on_phone.sh` compares the settings before and after every test, says `LEFT CHANGED` and puts Bluetooth back. Look at the other ones yourself.
- After a crash of the home screen Android asks which home app to take, and taps go into that question. So never `am crash` it in a test; to see it start afresh, install it again.
- **Two home screens of this kind on one phone** (an own older build, a fork): switch the other one's service off, take its button out of HyperOS's panel and stop it. Asleep is not enough, it once gave the three buttons back every minute and swipes got lost.
- `theirs.sh` holds a finger on Bluetooth in HyperOS's own panel, at a fixed place. One button more before it and another one is there: then the test says "left out". Once it was taken for a tap and Bluetooth stayed on. Compare the settings before and after a round.
- Settings and Calculator do not turn with the phone. For a test held sideways: `cmd window fixed-to-user-rotation enabled`, and check that it really is sideways before any touch.
- On the lock screen wake the phone with the power key: `KEYCODE_WAKEUP` leaves it in the always-on display, and every touch goes nowhere.
- **One test at a time on the phone.** Two at once give wrong failures that look real. The same if somebody calls or picks the phone up: `tests/on_phone.sh` stops for a call.
- The commands `am` and `cmd` from the shell may answer "process is bad": started and ended too often. Open that app once by hand.
- The phone lies flat in tests, in the hand it is tilted. Glass then costs more: measure with a build whose `Light.start` sets a fixed tilt.
- **Setting any device's volume to 0 silences the music on all of them** (Android mutes the stream) until somebody sets it again. A test left it like that, the next one read "0" as the owner's volume and faithfully put that back. So: other devices first, the speaker last. `on_phone.sh` compares the volumes too now.
- `diff` on the phone writes `-` and `+`, not `<` and `>`. Compare on the PC, or a filter shows "no difference" for ever.
- A test that slides something must look where it stands first: at 0 a slide down changes nothing.
- No function named `r` in scripts for the phone: it is taken there.
