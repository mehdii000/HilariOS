---
paths:
  - "src/io/github/mehdii000/hilarios/Deck.java"
  - "src/io/github/mehdii000/hilarios/Frost.java"
  - "src/io/github/mehdii000/hilarios/Hold.java"
  - "src/io/github/mehdii000/hilarios/Stage.java"
  - "tests/along.sh"
  - "tests/cards.sh"
  - "tests/deck.sh"
  - "tests/frost.sh"
  - "tests/pane.sh"
---
# The app switcher

`Deck` knows which cards there are, where each one lies and paints them. `Stage` reads the fingers and moves everything (motion thread). `Hold` is the menu of a held card, `Frost` the glass over a locked app. The bottom bar itself is `Gestures.Bar`.

Tests: `on_phone.sh deck along cards pane`, `tests/deck_hitch.sh` for late frames. **The cards are somebody's real apps.** For every film and every test that throws cards away, write the allowed apps into the file `cards` in the app's folder on the phone, one package per line: only these are shown, for 20 minutes at most, and the others come back untouched (`Deck.look`). A line `locked <package>` in it treats that app as locked, without touching Xiaomi's app lock.

## The order

- The app used last comes first. The order is ours (`Deck.used`), Android's own list is not open to us.
- **Along the bar the order stands still**, as on an iPhone: right is the app before, right again the one before that, left goes back. If every app became the newest at once, two swipes would only go to and fro. An app becomes the newest when somebody touches it, goes home, opens the cards, or stays 30 seconds (`Gestures.passing`, `settle`; `Deck.stay`, `settled`).
- "Touched" comes from `FLAG_WATCH_OUTSIDE_TOUCH`: Android says that there was a touch, not where. Only switched on while the order stands still.
- At both ends the row gives less and less (Apple's 0.55), and nothing else happens. From the home screen a swipe to the right brings the last app back.

## Fingers

- Every finger has a `Hand` of its own. The first may scroll, open or hold, each further one can only push away the card it is on. A card already held by one finger is not given to a second.
- A finger that stops a running row does not open a card (`Deck.racing`).
- **A finger rests for a moment before it lifts**, so its last speed is often zero. Along the bar the whole push counts then, if it was quick and had not turned back (`Bar.touch`, `far`). When Android takes a finger away (`CANCEL`), nothing changes.
- No vibration while moving from app to app, an iPhone has none. One tap when a card is thrown, one grip when the menu opens.
- Up and round the corner leads to the cards without the pause. Straight up the pause stays, it is on purpose.

## The menu of a held card

- There is no visible "close all", as on an iPhone: it lies in this menu.
- **The other cards step aside** (`Deck.aside`). Before, the glass showed blue wallpaper where black cards lay behind it, and the held card jumped in front of its neighbour within one picture. Now only the home screen is behind the glass and the card comes out from under the other one.
- "Force Stop…" only opens the page of the app in Settings. The owner presses the button there, then `ACTION_PACKAGE_RESTARTED` takes the card away, only for that app and only within two minutes.
- **The finger that opened the menu presses nothing until it has moved** (`Hand.armed`). The sheet comes up right under a finger that lies low on the card, and lifting it would have been "Close All".
- A finger that slides off a row changes nothing. A tap beside the sheet closes it.

## Names and pictures

- An icon and name make way when an older card passes behind them (`Deck.clear`), and a long name ends softly in front of the next icon (`head`). Before, names lay on top of moving cards.
- A card lifted only a little hardly stirs the others (`Deck.pull`).
- At full size the corners are exactly the screen's own (102 px). In a recording they seem to snap to square at the end, on the phone nobody can see it.
- A finger that comes out on another app before that one has announced itself: `Gestures.missing` takes it back after 1.5 seconds, so no picture passes for another app's.

## Cards of locked apps

A pane of our glass over the app instead of only its icon. Nothing on it may be readable.

- **What may be kept is only the blurred copy**, in memory. The sharp picture lives while the card is in the hand and the glass forms, then every reference goes (`Card.bare`, `Frost.thaw`), also the ones in shaders and paints: a static shader holds its last picture for as long as the app lives. `tests/pane.sh` counts what is left.
- **No picture counts as an app's own until that app has announced itself** (`Gestures.hoped`, `sure`; `Stage.loose`). What counts is the moment the picture was taken (`Gestures.known`): a word that comes later makes no older picture certain. Otherwise a locked app would become the sharp card of the next one. An app is locked as soon as Xiaomi's lock appears before it, whether somebody opens it or not (`mark`).
- Apps that forbid screenshots, and apps not opened since a restart, show their icon.
- **Nobody waits for the glass.** It forms behind the finger that lets go, while the cards already move. On the way back it clears while the card grows, the real app shows through, and the sheet goes the moment the card fills the screen. A first version melted from the tapped spot after the card had arrived: pretty on film, 400 ms until the app could be used. It looked cheap and wasted time. Now 225 ms.
- **Aim a little past the end** (`Stage.past`), all four springs by the same share. A spring creeps up to its goal: a card that was not locked took 590 ms to be "there" for the same reason.
- **Nothing twice.** The app behind stands still at full size, the card grows. So its blurred picture moves to exactly where the app is (`Frost.fit`, `Card.still`) and the card becomes a window onto it. Before, every button was there twice for some frames.
- The glass is made on `Library.work` (160 to 340 ms). If it comes too late the card fades to what it had before.
- What makes it look like glass and not like fog: more colour before the blur (`KIND`), a little noise against stripes, light at two opposite places of the edge, corners as true arcs, a dark lock on a bright app. The lock is gone before the first word shows through.

## Tried, no gain

- Painting the sharp home screen while the cards rest, so that leaving has less to do: 3.6 late frames against 3.2 without it.
- Asking Android for the home screen 60, 200 or 340 ms after leaving the cards: 3.8, 2.5, 2.2. It stays at 200, like when an app closes.

## Throwing a card away does not close the app

Looked up in HyperOS 2's own code. `Deck.toss` only removes our card: the process stays, and so does Android's task.

- Closed: `REMOVE_TASKS` and `FORCE_STOP_PACKAGES` are for system apps, the home role does not include them. `killBackgroundProcesses` only reaches one's own app since Android 14 (on Android 13 it should still work, not tried). HyperOS's message `com.android.systemui.taskmanager.Clear` checks its sender against a list of Xiaomi's apps, the others are not open to us. A helper started over USB could do it, but only until the next restart.
- What it costs: memory, which Android takes back when it needs it. HyperOS freezes the app after seconds, except while charging. What really goes on: navigation and apps with Autostart.
- So we do everything one would notice of it: **the app begins afresh** the next time (`Gestures.afresh`, `FLAG_ACTIVITY_CLEAR_TASK`: a new window in the same process, not during a call), its picture is forgotten, and **its music stops** (`Notices.hush`; not what it plays on another device).
- An app that hangs as a whole still needs "Force stop".
