---
paths:
  - "src/io/github/mehdii000/hilarios/Size.java"
  - "src/io/github/mehdii000/hilarios/App.java"
---
# Screen sizes (`Size.java`, `App.java`)

Test: `tests/sizes.sh <folder> 1220x2712 480` on a virtual phone. It goes through 24 places and takes a picture of each: **look at them**, no line in a log says that something is cut off.

Pictures do not show where a finger counts: pulling down the Control Centre from the home screen once began in the wrong place on every width but 1080, and all pictures were right. So also run the suites at another width. They speak of the sheet and are translated (`tests/on_phone.sh`), as long as it is 2400 tall: `adb shell "wm size 1440x3200; wm density 560"`, or 720x1600 with 320. Back with `wm size reset; wm density reset`.

**Everything is drawn on a sheet that is always 1080 wide.** Only its height changes with the shape of the screen. So a length means the same on every phone, and whoever draws never asks how large the screen is. `Size` alone knows it and translates at the borders.

| | |
|---|---|
| `Size.K` | real pixels for one of the sheet: 1 at 1080, 1.13 at 1220, 1.33 at 1440, 0.67 at 720 |
| `Scene.H` | height of the sheet: 2316 (1440 x 3088) to 2520 (1080 x 2520) are tried |
| `Size.LOWER` | what belongs to the lower edge stands this much lower than on a sheet of 2400: dock, capsule, bar, buttons above them |
| `Size.DOWN` | the same for the rows of icons. A tall screen gives half of its extra height to each side, a short one takes all of it from above |
| `Size.BAR` | the status bar. It is taller around some cameras, and the island goes down with it |

## The rules

- **A new place at the bottom is `number + Size.LOWER`**, one between the icons `Scene.Y0 + number`. A bare 2146 is right on one phone only.
- **Translate where Android speaks of real pixels, and only there:** raw touches (`Size.x`, `Size.y`; for speeds `Size.copy`; a made-up event goes the other way, times `Size.K`), sizes of windows, touchable regions (`Size.region`), pictures of the screen (`Size.px`, `Size.row`), heights of the keyboard and the bars, `ViewConfiguration`. Touches inside a view that went through `Size.fit` are translated already.
- **Whoever draws straight into a window begins with `Size.on(canvas)`,** a whole view gets `Size.fit(view)`.
- **What is painted once and drawn often is made with `Size.picture`** and drawn with `Size.draw`, or names and thin lines are soft on a finer screen. A compositing layer needs the real size too (`Stage.icons`).
- **At 1080 x 2400 nothing may change.** Compare pictures of before and after: only the hands of the clock may differ.
- **A window with a `SurfaceView` in it forgets the scale of its views** when Android works out what is covered, and leaves the rest of the screen undrawn. `Stage.gatherTransparentRegion` says that nothing is.
- Another resolution chosen in the settings: `App` ends the process, Android starts it again at once. Every picture and place would be wrong otherwise.

## Not built

Shorter than 2310 on the sheet (18:9 and older) there is no room for seven rows between the status bar and the dock. Tablets and opened foldables need another arrangement, not another scale. `install.sh` refuses both, `FORCE=1` tries anyway.
