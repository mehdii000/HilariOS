# What each file does

All in `src/io/github/mehdii000/hilarios/` unless it says otherwise. The names are short on purpose: one word, one thing.

| File | What it does |
|---|---|
| `App.java`, `Size.java` | measures the screen; translates between it and the sheet everything is drawn on |
| `Home.java` | the home screen window: touch, search field, launching |
| `Scene.java` | everything on the home screen: pages, icons, folders, widgets |
| `Layout.java`, `First.java` | what is where, kept on the phone; what is there on the first day |
| `Menu.java` | the menu of a long press, and the questions |
| `Edit.java` | arranging: shaking, dragging, folders, making room |
| `Notices.java` | counts notifications, finds music and timers, notices new messages; keeps no text |
| `Note.java` | one message, call or alarm: what the island shows of it, and its buttons |
| `Island.java` | the pill around the camera: music, timers, and new messages, calls and alarms |
| `Store.java` | keeps the finished icons and names, so the home screen starts in half a second |
| `Style.java`, `Looks.java` | what the icons wear (Default, Dark, Clear, Tinted), and the sheet to choose it |
| `Parts.java` | takes an icon apart into ground and figure, and makes the dark one and the bare one |
| `Live.java` | the Clock and Calendar icons, which show the real time and date |
| `Library.java`, `Scroll.java` | App Library and its scrolling |
| `Gestures.java` | accessibility service for the swipes from the edges |
| `Setup.java` | asks for what only a finger on the phone can allow |
| `Rescue.java` | the way out if the home screen does not start |
| `Stage.java` | draws the motions over other apps, on its own thread |
| `Deck.java`, `Hold.java`, `Frost.java` | app switcher: the cards, the menu of a held one, the glass over a locked app |
| `Ear.java` | finds out whether the ear sensor is broken, and then keeps the screen on in calls |
| `Glass.java` | the glass: one recipe for all of it |
| `Control.java`, `Big.java`, `Signs.java` | the Control Centre, its menus and large views, and its symbols |
| `Module.java` | everything the Control Centre can hold, one entry each: the place to add something new |
| `Grid.java`, `Arrange.java` | where its buttons are, and arranging them |
| `Switches.java` | hotspot, location, NFC, mobile data, the list of Wi-Fi networks |
| `Find.java`, `Source.java`, `People.java`, `Sums.java`, `assets/settings.txt` | the search: how it looks and moves, what it finds, contacts, sums and units, the list of settings |
| `Sound.java` | the only one who knows how loud it is and where it plays |
| `Volume.java` | the volume bar beside the keys |
| `Lamp.java` | the torch, for dock and Control Centre |
| `Door.java`, `Quiet.java`, `Unlock.java` | our button in HyperOS's own panel, Do Not Disturb with an end, the page that asks for the PIN |
| `radio/` | HilariOS Radio, a tiny helper that switches Wi-Fi and Bluetooth for it, connects devices the phone already knows, and switches the phone's own pop-ups on again if HilariOS is removed |
| `Chip.java` | lets the graphics chip paint into a picture, on Android 13 and newer |
| `Soft.java` | the home screen out of focus, for behind folders, cards and flying apps |
| `Light.java` | the light on the glass follows the way the phone is held |
| `Buzz.java` | vibration for touches, for precise and for simple motors; its strength |
| `Spring.java` | the springs behind every motion |
| `assets/categories.txt` | which app belongs in which group |
| `tests/` | checks that run on the phone, stutter measuring |
| `tests/demo/` | sixteen made-up apps for pictures of the home screen: `tests/demo.sh` |
| `tests/bell/` | HilariOS Bell, a small app that rings made-up messages, calls and alarms: `tests/bell.sh` |
| `Paper.java`, `Wall.java`, `Gallery.java`, `assets/walls/` | the kinds of wallpaper, the one in use, and choosing one on the phone |
| `tools/format.sh` | the shape of the code |

## Names you meet everywhere

| | |
|---|---|
| `g` | the gesture service (`Gestures`), which owns the threads and the windows |
| `g.ui` | the motion thread, `g.later` the thread for slow things, `Library.work` the worker for icons and files, `Home.main` Android's main thread |
| `x`, `to`, `v` of a `Spring` | where it is, where it goes, how fast |
| `W`, `H` | the sheet everything is drawn on: 1080 wide on every phone, about 2400 tall (`docs/sizes.md`) |
| the stage | the window above the apps in which things fly (`Stage`) |
| the strips | the narrow windows at the edges that feel the swipes (`Gestures.Touch`) |
