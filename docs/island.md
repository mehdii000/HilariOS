---
paths:
  - "src/io/github/mehdii000/hilarios/Menu.java"
  - "src/io/github/mehdii000/hilarios/Edit.java"
  - "src/io/github/mehdii000/hilarios/Layout.java"
  - "src/io/github/mehdii000/hilarios/Island.java"
  - "src/io/github/mehdii000/hilarios/Note.java"
  - "src/io/github/mehdii000/hilarios/Notices.java"
  - "layout.sh"
  - "src/io/github/mehdii000/hilarios/First.java"
---
# Menu, arranging, island

Tests: `tests/arrange.sh`, `tests/play.sh` with `notes.txt`, `details.txt`, `calls.txt`, `timer.txt`.

- **The layout lives on the phone** (`filesDir/layout`, copy in the app's folder on shared storage). It begins with what `First` makes of the apps on this phone (it asks Android which app calls, takes pictures and so on, there is no list of names). A line that makes no sense costs only itself. Every change raises `Layout.revision`; a list of apps read meanwhile must not overwrite it. Tests put the owner's layout back, whatever happens (`trap`).
- Everything in `Edit`, `Menu` and `Home` runs on the main thread under `Scene.class`, `Stage` and `Island` on the motion thread, `Notices` on its own. Ask Android (package manager, shortcuts) before taking the lock.
- **No window without a reason.** The island has none while there is nothing to show.
- Its small window lies below the notification shade and must not say "not touchable" with the usual flag: Android then makes it 80 % see-through. It has an empty touch area instead, touches come through `GlassTouch`.
- Small and large pill are two windows. When closing, the large one stays until the shape fits into the small one, or it gets cut off. When opening, the small one stands still as soon as the large one has drawn: its first picture can come late, and the album cover then showed twice for one frame (found in a film, one opening of five).
- The bars are 24 ready-made pictures shown by the screen composer. Drawing them cost five times as much.
- The picture of an app contains the old island and the old clock. They are painted over (`Stage.clean`), also while the picture fades.
- Whatever can open an app calls `Stage.warm` when the finger goes down. Without it the first picture comes 200 ms late.
- `Notices` looks at which app, how many, a timer's end, the song, and at the title and text of a new message, for as long as the island shows it. Never stored, never logged.
- **The island says who wrote and what, always**, also for locked apps and messages marked secret. There is no island on the lock screen, and what HyperOS shows there and in the shade is its own business (`lock_screen_show_notifications`, `applock_mask_notify`): those are settings of the phone, leave them alone.
- **Pulled down 60 px or held, a message opens** (`Note.expand`): the whole text, up to eight messages of the chat, buttons that need no typing. It stays 30 seconds, closes with a touch next to it, and a new message waits meanwhile (`Island.next`); a call does not. Down once more pulls the shade. The window is as tall as the opened message from the start (`room()`), so it never grows during the motion.
- An opened message covers too much for `Island.without` to paint over: then there is no picture of the app at all, only its icon.
- **While the island shows messages, HyperOS's own pop-ups are off** (`heads_up_notifications_enabled` 0, `Gestures.popups`). HyperOS then also refuses to open calls and alarms on the whole screen, for every app. So the island must show everything with a full-screen intent (`Note.rings`) at once, also while something flies, and keep it until the app takes it back.
- The pop-ups come back when `Notices` or `Gestures` stops, when this app crashes, in `install.sh off`, and through the helper after this app was removed (`Gone.java`). Whoever adds another way to switch things off has to do it there too: with neither of the two, a call is invisible.
- What an app says about itself is not enough: HyperOS's Clock does not mark the end of a timer as an alarm, and Android adds an empty heading to bundles (flag 0x400). Test with the real app as well, not only with the bell.
- **Running timers are silent notifications.** Without `silent` in `default_filter_types` (manifest) Android never hands them over. That list only counts at the first install; later it is a tick on Android's page for notification access.
- Not every clock says when a timer ends. HyperOS's and most others do (`EXTRA_CHRONOMETER_COUNT_DOWN`), the plain one of Android (AOSP) draws it itself and says nothing, not even whether it is paused: then the island shows no timer, rather than a wrong one.
- Things that run (timer, route, upload) are no news. A message must not end up in the picture of an app (`Island.without`).
- HyperOS shows its own black strip when charging and its own small timer in the status bar. Neither can be switched off from here, so there is no charging pill.
- If a keyboard opens while the status bar is hidden, HyperOS paints a white strip: show the bar while renaming.
- The opened island must cover the clock and the battery completely (glyphs start 57 px from the left at y 40 to 50). Look at the corners after changing its size or radius.
- Shortcut icons in the menu: a one-coloured drawing is tinted and cropped (`Menu.glyph`), a real picture stays round. HyperOS puts a see-through disc behind its drawings, which comes off.
