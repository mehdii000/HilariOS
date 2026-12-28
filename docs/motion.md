---
paths:
  - "src/io/github/mehdii000/hilarios/Stage.java"
  - "src/io/github/mehdii000/hilarios/Soft.java"
  - "src/io/github/mehdii000/hilarios/Spring.java"
  - "src/io/github/mehdii000/hilarios/Scene.java"
  - "src/io/github/mehdii000/hilarios/Home.java"
  - "src/io/github/mehdii000/hilarios/Store.java"
  - "src/io/github/mehdii000/hilarios/Library.java"
  - "src/io/github/mehdii000/hilarios/Scroll.java"
  - "src/io/github/mehdii000/hilarios/Chip.java"
---
# Opening, closing, switching, drawing, starting

What the finger notices first: speed, and how things move. The numbers to beat are in `numbers.md`.

Tests: `on_phone.sh library`, `tests/quick.sh`, `tests/hitch_run.sh`, `tests/page_hitch.sh`, `tests/launch_run.sh`, `tests/start.sh`.

## Opening an app
- Ask Android for the app the moment the finger lifts, with `postAtFrontOfQueue`. A normal `post` waits 6 to 15 ms behind our own redraw. Never wait for a first frame of the animation.
- Start and animation run at the same time. The animation covers the wait, it must never cause one.
- The sheet leaves when Android hides our window **and** the app has announced itself (`Stage.vacated`), with `onStop` as the fallback. The window signal alone is not enough: a cold start hides our window for its empty first picture.
- Only a plain splash screen, no icon: Android may hold the app back for an animated one.

## Closing an app
- Android is asked for the home screen 200 ms after letting go. On purpose: earlier costs late frames, and a tap on another icon must still be able to cancel it.
- Keep both waits for a finished frame when the icon lands. Without them the icon shows twice or blinks.
- **An app closed right after opening once flashed up full screen.** Android's window of the app came late, when our sheet had already gone home, or Android briefly said "home" before the app had even arrived. So an early close waits until the app has really come (`arrived`) and the home screen has really been in front again (`homeCame`), with a way out by time (`late`). "Home is in front" alone proves nothing: it was still the old one.
- Blur behind a closing app stays soft (`LIGHT` in `Stage.java`). A strong one draws the eye away from the icon.

## Drawing
- Motion runs on its own thread with priority -14. Nothing slow on it: no files, no icons, no calls into Android that can wait.
- Icons are one ready-made picture (`RenderNode`) that only moves and fades. Blurred pictures are made at rest (`Soft.java`), never during a motion.
- Never let two full screens of ours move at once: it halves the frame rate. Freeze the hidden one.
- One opaque full-screen layer is all this display chip handles. A second one was tried and made it worse.
- Without a choice made on the phone (see `docs/wallpaper.md`) the home screen paints `assets/wall.jpg` (1080 x 2400), and the phone's own wallpaper stays as it was. "Ribbons" in the gallery is there to judge the glass: hard, colourful edges show every flaw a calm picture hides. HyperOS shows its copy two shades brighter, so nothing may lie next to it with a hard edge (`Glass.patch`).
- Most glass on the home screen is painted once and kept (`Glass.still`, `Glass.bake`), so a richer shader costs nothing there. Drawn live: opened folder, menu, search field, arranging, Control Centre.
- Android ignores its own blur effect inside `HardwareBufferRenderer`. Use our shader there.
- When nothing moves, nothing is drawn. Once a card covers the whole screen, stop drawing too.

## Starting up
- Show the pages first, build the App Library afterwards.
- The wallpaper goes to the graphics chip on a thread of its own (50 ms), the small pictures for the glass are made meanwhile (`Glass.init`). Whatever is added there runs before the first picture: measure it with `tests/start.sh`.
- Finished icons and names live in `Store.java`. Opening 70 apps for their icons costs over a second and 200 MB; the clean-up after it must stay.
- Android does not compile apps installed over USB. `install.sh` does it, and `./install.sh repair` again after a system update.

**Looked promising, was not:** starting the app a little later so the animation has the chip to itself, a second full-screen wallpaper layer, blaming the lock on `Scene.class` for a late first frame.

## How it feels

- Every motion is a `Spring(response, damping)`, can be caught at any moment and carries on with the finger's speed. Only fades are timed, movement never is.
- Real fingers stop about 50 ms before lifting, so the speed at the end is close to zero. Any upward move over 110 px counts. Test with soft, stopping swipes (`tests/soft.sh`), not only `input swipe`.
- Values were measured from iPhone films. Compare with footage before changing one.
- On purpose: the pause before the switcher, the row spacing (page 2 uses a seventh row), an icon-only card for apps without a picture.

## Small things

- `Stage.prepare` compares the minute as well, or the clock jumps back when an app closes.
- Installs and removals can arrive during a touch: hold the lock on `Scene.class`, and check `Scene.built` before using an icon from before.
- Pictures of apps stay in memory, a few at a time. Of locked apps only a blurred one (`docs/switcher.md`).
