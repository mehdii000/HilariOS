---
paths:
  - "src/io/github/mehdii000/hilarios/Control.java"
  - "src/io/github/mehdii000/hilarios/Big.java"
  - "src/io/github/mehdii000/hilarios/Module.java"
  - "src/io/github/mehdii000/hilarios/Grid.java"
  - "src/io/github/mehdii000/hilarios/Arrange.java"
  - "src/io/github/mehdii000/hilarios/Switches.java"
  - "src/io/github/mehdii000/hilarios/Signs.java"
  - "src/io/github/mehdii000/hilarios/Quiet.java"
  - "src/io/github/mehdii000/hilarios/Door.java"
  - "src/io/github/mehdii000/hilarios/Unlock.java"
  - "src/io/github/mehdii000/hilarios/Lamp.java"
  - "radio/src/**"
---
# Control Centre (`Control.java`, large views: `Big.java`)

Tests: `on_phone.sh control big menus modules holds switches theirs net`, `tests/pull.sh`, `tests/locked.sh` (locks the phone, ask first), `tests/control_hitch.sh`, `tests/big_hitch.sh`.

Down from the top right corner, or from the right half of the pill. Everything is measured from Apple's picture.

**It is made of modules, and new ones are cheap.** `Module.java` is a table with one entry each: name, symbol, colour, how to read it, what a press does, which menu a long press opens, whether this phone has it at all. Something new needs a number in `Control`, an entry there and a symbol in `Signs`. It then appears by itself under "Add a Control", in all sizes and in the readings.

- `Grid.java`: four columns, eight rows, where everything is, and who makes room. The arrangement is a small file on the phone (`files/control`, one line each: name, column, row, width, height). Missing file = the first arrangement. Lines without sense are left out. Sideways the upper four rows are on the left; if something does not fit, it gets small, but nothing may be lost.
- `Arrange.java`: the plus at the top, or a longer touch (0.6 s) on a free place. **Never next to a button:** a long press which just missed one began arranging, which was hard and confusing (ten of ten places in the gaps did). Up to 60 pixels away it now means the button, first of all one that has a menu (`Control.meant`); the glass between the four connections opens their page. Everything is kept at once, there is no "save".
- `Switches.java`: what Android does not give away easily. Hotspot (`TetheringManager`, needs "modify system settings", and `ACCESS_NETWORK_STATE` to know whether it is on), location, NFC, the time until the screen goes off. Mobile data and the list of Wi-Fi networks come from the Settings app itself, as "slices": it lets others show its own switches, and `CHANGE_WIFI_STATE` is all it asks for. Names of networks stay in memory while the menu is open, nowhere else.
- **Every button stays with us.** Only the one at the top left leads to HyperOS. The last row of the Wi-Fi and Bluetooth menus still opens a page of Settings, for passwords and new devices. **Flight mode and dark mode** cannot be switched by any app: the page with that one switch opens, and closes itself as soon as it was used, then our panel is back (`trip`). Only if the same app as before is in front, or it would come up over something else.
- While the hotspot is on, Android refuses to let apps switch Wi-Fi. Then it says "Hotspot Is On" instead of opening a page.

**The large buttons** (two cells wide or high), after Apple's own pages on Controls and Materials: symbol, name, state, in this order and always at the left edge; no decoration that means nothing.

- `ROUND` = 112, the corner. The round button sits around the middle of that corner, so the glass around it is equally wide everywhere (`PAD`). Pictures and words have corners themselves and stand further in (`IN`). What is only a symbol has no circle.
- On = the round button is filled and its colour shines a little into the glass (`spill`). Apple turns the whole tile white; we keep the glass, on purpose.
- A symbol that is switched gets a push (`kick`), never a jump: with a new value instead of a push it was at its largest in the first frame.
- Whatever takes a while says so ("Turning On…").

**HyperOS's own panel may only come from the button at the top left.** Its ways in, and what holds each:

- *A pull from the top.* HyperOS's line between messages and switches runs exactly through the middle of the screen (x 540, sideways the middle too), so our strip covers all of the right half. In full-screen apps 12 px of it (`LIP`) always stay ours.
- *Straight after something else* (an app still flying, our panel just closing, two pulls in a row, a flick so quick that Android reports only its beginning and end): every one counts, `tests/pull.sh` has 14 of them.
- *A swipe sideways inside the messages.* No strip can cover that, and Android reports nothing, because the focus stays where it was. HyperOS sends out a message, but only for apps signed by Xiaomi. What works: **a button of ours in HyperOS's panel** (`Door.java`). HyperOS wakes the apps behind its buttons whenever that panel opens, whichever way. `install.sh` puts it there; without it this way in is open again.
- *The lock screen.* A window of its own (`Gate`), from the moment the screen goes off until the phone is open.
- Whatever still gets through is closed and replaced (`Gestures.theirs`), at most three times in six seconds. The broadcast for that only knows "the other way round": sent while the panel is closed, it opens it. So never send it without knowing that the panel is open (`Door.open`).

- **Closing it from outside** works only with that same broadcast; Android's usual "close the panels" does nothing on HyperOS 2. It takes about half a second, and a second one within that time opens it again: one shared guard (`flip`). A swipe that comes while it is still opening waits for its turn (`early`), or it would be lost: 12 of 12 quick ones instead of 8. HyperOS does not always say that its panel is there; over the home screen, losing the focus is the second proof (`sure`).

Other rules:

- **A long press opens a menu of ours** (`Big.java`), not the settings; those are one row at the bottom of two of them. Bluetooth shows the devices the phone already knows, connecting goes through the helper. Finding new ones would need the permission for the location: left out, that row opens HyperOS's page.
- **Behind it** is the home screen's blurred picture, or one taken of the app at that moment. The finger may move before it is there: nothing of ours is shown until the picture is taken, or the panel would be in it. Locked apps and the lock screen give no picture, then it is the wallpaper. Never kept.
- **The blur has to be there with the finger, not after it.** The home screen's own is made 250 ms after it has come to rest (`Soft.dim`), so a pull finds it ready (opening an app right after: 5.9 late frames with it, 6.5 without); made on demand it came 0.1 to 0.16 s late, right after a restart up to 0.8 s. Over an app it cannot be made before and shows after about 0.14 s. About 0.06 s of that is Android's picture of the screen. The log says it: `blur behind the panel`.
- **Every wait for the graphics chip costs 20 to 30 ms, however small the picture is,** because the same thread paints the moving panel in between; the chip itself needs 1 to 11 ms. So everything is one single order: shaders behind each other as render effects (`Soft.through`), both pictures at once (`Chip.both`). Five waits took 0.2 s, three 0.18 s, one takes 0.14 s, and the panel opens without a late frame. The worker thread is last in line by itself: `Library.hurry` while somebody waits. **Closed roads:** showing the light blur first and the strong one 0.03 s later (1.7 to 2.5 late frames a pull); taking the light blur straight from the large picture in a step of its own (slower).
- The panel only takes touches while it is really visible, and buttons only once they are where they belong.
- **On the lock screen** Android does not count touches on our window: after a few seconds the screen went dim under the finger and swallowed the next tap. So the panel keeps the screen on there, and leaves by itself after 20 seconds without a touch (`rest`). HyperOS also takes very quick flicks away half way (`ACTION_CANCEL`): a fast one still opens.
- What needs the open phone asks for the PIN first (`Unlock.java`). That page must stay *behind* the lock screen: with `showWhenLocked` HyperOS puts its PIN pad away again at once.
- **Wi-Fi and Bluetooth** go through `radio/`, a helper made for Android 9: newer apps may not switch them. It has only those permissions and answers only apps signed with our key. Without it those buttons open the page in Settings.
- **Do Not Disturb** (`Quiet.java`): until switched off, for an hour, until morning or evening. An app can only end the one it began itself; if HyperOS's own is on, the button opens its page.
- **The timer** grows out of the pill of the island if there is one (`Island.where`), with its width: a narrower start showed as a step in the black shape. It is set through the Clock. HyperOS's Clock opens its page even when asked not to: it is sent back with one "back" while our panel hides it, and only if it really is the Clock.
- **Which app answers:** with several cameras and none chosen, Android names its own page "open with" (`com.android.intentresolver`). `pick` then takes the one that came with the phone. Selfie and video go through the camera's own shortcuts (`CAPTURE`, `VIDEO`): a general request reaches a camera that is still open, and it stays in its old mode.
- **The torch only through `Lamp.java`**, never `setTorchMode` anywhere else. On the Redmi Note 12 Pro five taps within 1.6 seconds locked up the camera service of the phone: no torch, no camera for any app, the light stayed on until a restart, and whoever asks that service then waits forever. The dock's torch asked on the main thread, so the whole home screen would have frozen. Now it has a thread of its own, 0.7 seconds between two orders, and only the last wish counts.
- A volume has up to 150 steps (Redmi Note 12 Pro), not 15. Sound and step travel in one number, 1000 * sound + step: with 100, music above 99 changed the alarm.
- What was pressed shows at once and counts for up to four seconds, until the phone says the same (`ask`, `read`). A reading from before the press must never undo it, nor confirm it (`Tile.asked`, counted up with every press). If the phone still disagrees when the time is over, the button goes back and the finger feels `NO`.
- The slow things (reading switches, brightness, volume) run on `Gestures.later`, the radios one after the other on their own thread.
- `Control.warm` prepares shader and symbols four seconds after the start. Without it the first pull had 5 late frames.
- **A page of Settings has to start fresh** (`Control.fresh`). If Settings is still open somewhere, Android only brings it forward, with whatever page was on top.
- The helper hears nothing from Android until it has run once: `install.sh` calls it. Its second job is `Gone.java`.
- **Known, left as it is:** no swipe back from ours to the messages. A pull while a message lies over the corner opens the message. Do Not Disturb with an end does not survive a restart while our service is off. The torch has one level only.
- **Without "modify system settings" only the hotspot fails** (error 14). Brightness, rotation and Auto-Lock go on working, because Android also accepts `WRITE_SECURE_SETTINGS` for those: do not ask `Settings.System.canWrite()` before them. HyperOS takes that permission away at a restart (`docs/gestures.md`). So the hotspot button, and the switch in the search, open Android's page with that one switch (`Control.permit`) and come back as after flight mode.
