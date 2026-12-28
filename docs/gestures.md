---
paths:
  - "src/io/github/mehdii000/hilarios/Gestures.java"
  - "AndroidManifest.xml"
  - "res/xml/**"
  - "install.sh"
  - "src/io/github/mehdii000/hilarios/Setup.java"
  - "src/io/github/mehdii000/hilarios/Rescue.java"
---
# Gestures, the edges of the screen, the service

Tests: `tests/edges.sh`, `tests/soft.sh`, `on_phone.sh theirs`. The volume keys: `volume.md`.

## The edges

Our strips swallow every tap, so they are as narrow as they can be (`BAR`, `APP`, `KEYS`, `EDGE` in `Gestures.java`): at the bottom 94 on the home screen, 60 in an app, 44 with the keyboard open; 40 at the sides, and never next to the keyboard.

- A tap or scroll on a strip opens it for 1.5 seconds, so the second try reaches the app. The keyboard's own bottom row and outer keys work at once.
- The keyboard: Android tells us when it opens, not how tall it is and not when it closes. So we ask 40 ms later, for up to 1.6 seconds until it is there (one that has to start first is late), and then twice a second as long as it is open (`board`, `ask`).
- **Closed roads:** Android's own back gesture (Xiaomi emptied it), passing a tap on with `dispatchGesture` (switches on a filter for all touches and costs smoothness), a hidden window that feels the keyboard (gets no answer).

## What HyperOS takes away

- **After an install or a change of home app** the right to draw over apps and Autostart: `install.sh` gives back what was there before. An app installed over USB is not compiled either: only `install.sh` does that.
- **At every restart, about 20 seconds after unlocking,** its permission manager (`com.lbe.security.miui`) writes a list of its own over Android's. What was given with `appops set` over USB is not in that list. Only a page on the phone changes it:
  - Autostart and "Display pop-up window": the pages that `Setup` opens.
  - "Modify system settings": Android's own page (`am start -a android.settings.action.MANAGE_WRITE_SETTINGS -d package:io.github.mehdii000.hilarios`). It sends the manager a message that no app and no command may send. If the switch is on already, because it was given over USB, only off and on again counts. So `install.sh` never gives these three on HyperOS, and `Setup` asks for them on the phone. HyperOS's own page of permissions does not show this one.
- `appops get` right after an install proves nothing. `tests/restart.sh` does. Given on that page, it survives.
- **The three buttons** come back several times in the first minute after a restart, and whenever a default app changes. `Gestures.bar()` watches the setting. On the Redmi Note 13 the gestures were there 8 seconds after unlocking.

## Nobody is left without a way home

- **`install.sh` proves the swipes** (it swipes up in Settings and looks whether the home screen comes) before it counts as working. If not, everything goes back to how it was, from `/data/local/tmp/io.github.mehdii000.hilarios.before`.
- **`install.sh off` gives before it takes:** home screen, buttons and pop-ups of the phone first, all in one command, then our service goes. A cable can fall out between any two lines; pulled at four places, a second `off` always finished the job. "No answer" never counts as "not installed", and the list of accessibility services is read and written in one go, because somebody may depend on another one of them.
- **The three buttons go only when our strips are there** (`Gestures.proven`), and come back when the service is switched off, when it is missing a few seconds after the home screen has started, on the rescue page, with every crash, and when Android refuses our strips three times in a row. The pop-ups of the phone likewise. Both are given back on the slow thread as the last word (`giveBack`), or a late look at the setting takes them away again.
- **With another home screen in use both settings belong to that one.** We give them back once (`Gestures.given`) and then leave them alone; the home screen looks after them only while it holds the HOME role. Two home screens of this kind on one phone once fought over the buttons every full minute: HyperOS rebuilds its bar each time, and a swipe in that second got lost.
- **`Rescue`:** three crashes within two minutes, or a home screen that cannot be built, and a plain page takes its place, until somebody presses one of its buttons: try again, standard layout, another home screen, phone, settings, remove. It uses nothing of ours. Android itself asks for another home screen after the second crash.
- **After an install there are two home screens for about a second**, and Android stops the old one last. What all of them share (`Home.stopped`, `front`) may only be written by the current one (`self == this`). It once left the home button without effect until the first app was opened. `tests/spotlight.sh` right after an install shows it.
- `am force-stop` switches our service off for good. The home screen then asks for it.

## The service

- The accessibility service must stay `feedbackHaptic`. Otherwise HyperOS kills it with "clear all".
