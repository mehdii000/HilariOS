---
paths:
  - "src/io/github/mehdii000/hilarios/Glass.java"
  - "src/io/github/mehdii000/hilarios/Light.java"
  - "src/io/github/mehdii000/hilarios/Soft.java"
---
# The glass: one recipe for everything

Tests: `tests/page_hitch.sh`, `tests/glass_hitch.sh`, and look at it on the wallpaper "Ribbons".

What makes this glass is how it takes on the colours behind it, and that it is **the same everywhere**. So there is one shader, `Glass.CORE`, and three kinds of glass, `Glass.KIND`. Never write a second one. Whoever needs glass calls `Glass.panel`, `Glass.over` or `Glass.shape` and only says what lies behind it.

- `CLEAR`: dock, folder tiles, search. `REGULAR`: Control Centre, anything with writing. `TINTED`: menus and opened folders. Values in between work (widgets: .3).
- **The numbers are measured, not taste.** Someone photographed the glass of iOS 27.1 over test pictures: [ios27-duo-kit](https://github.com/renocrypt/ios27-duo-kit/blob/main/docs/liquid-glass.md). What our earlier glass lacked, in the order it mattered:
  1. *A tone curve*: black is lifted to about 32 of 255, white pressed to about 185, the colour stays and gets a little stronger. Before, we just painted a grey veil over it.
  2. *Two blurs at once*: a small one keeps the shapes, a very wide one (`wide`) brings the colour of the surroundings.
  3. *The bend*: at the rim you see what lies far inside, and that fades out softly (`exp`) over a band half as wide as the corner. Before, it was a quarter circle over a narrow strip. Larger pieces bend more.
  4. *The light*: a fine bright line at the top and bottom only, a dark one outside at the left and right only. Tiles on the home screen have the bright line all round, as in Apple's own pictures.
  5. Nearly no shadow, no rainbow.
- Brighter and richer `CLEAR` than measured (.155 and 1.26) is on purpose, matched by eye to Apple's picture of the App Library: our wallpapers are dark.
- Pressed glass lights up from inside, beginning under the finger (`Control.glow`). Glass appears by beginning to bend (`grown`), not only by fading.
- No glass on glass. What lies on it is a plain, lighter plate (`plate` in `Control.java`).
- Look at current pictures (iOS 27), the ones from 2025 are out of date: Apple made the edge darker and the light on it brighter.

## The glass that moves (`Light.java`, `Glass.dock`)

At first the dock was one finished picture. It looked static, most of all on the way to all apps, where the dock slid away with its picture inside. Now:

- **The light follows the tilt** (`Glass.sunX`, gravity sensor, no permission), what lies behind shifts by up to 31 pixels (`sway`). Only while the home screen is in front and has the focus, and at most 20 seconds after the last touch; off in battery saver; five readings a second once the phone has been still for two seconds. With the phone lying still it costs nothing (0.3 % of a core), while it is being moved 41 % (us and Android's composer together). With 60 pictures a second it was 88 %: do not go back there. Lying flat = exactly the finished pictures.
- The gleam sits at one place of the edge and at the opposite one, and wanders with the tilt. A first version lit every point that faces the same way: the whole upper edge pulsed like an outline.
- **The icons throw their colours on the upper rim of the dock** (`Scene.embers`): one small picture for all pages, moved along with them.
- **On the way to all apps the dock is painted where it is**, not painted once and moved.
- **A finger on it** makes it give way and light up, like the glass of the Control Centre.
- **What it may cost.** Painting the dock live takes the graphics chip 1.2 to 1.5 ms a frame, the light on it nearly as much again when it was large. The way to all apps has about 1.5 ms to spare. First version: 2.5 late frames a run, before 0. So while pages move the tilt is frozen (`Pad.moving`) and the dock is kept as a picture for this tilt (`held`, a `RenderNode` with its own layer, only for the window of the home screen: such a node belongs to one window). Tried, no gain: leaving out the plain wallpaper behind the dock (`Glass.patch`) while the blurred one nearly covers it. Result: 7.4 ms a frame on the way there, 7.2 before all this, late frames 0.0 to 0.1 a run in both. Whoever adds something here measures with `tests/page_hitch.sh`, old and new in turns: its "back from all apps" jumps between 0 and 5 for the very same build.
- **A picture painted off screen has to be wiped first** (`Chip.clean`). Android 14's tool does not do it, and not every graphics chip hands out empty memory: on the virtual phone the page of another app stood behind the cards of the switcher.
- The number of a frame from Android's record contains waiting. For the work itself: `dumpsys gfxinfo io.github.mehdii000.hilarios framestats`, `GpuCompleted` minus `CommandSubmissionCompleted`.

## Shapes

- **Corners are superellipses**, not arcs: icons `Scene.finish`, glass `Glass.shape`, the opened island `Scene.soften`. Whatever is a capsule (search, small pill, buttons) keeps true half circles.
- The edge of the glass enlarges the wallpaper, so `Glass.calm` softens that picture first, or fine lines show steps.
