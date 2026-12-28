---
paths:
  - "src/io/github/mehdii000/hilarios/Paper.java"
  - "src/io/github/mehdii000/hilarios/Wall.java"
  - "src/io/github/mehdii000/hilarios/Gallery.java"
  - "assets/walls/**"
---
# Wallpaper (`Paper.java`, `Wall.java`, `Gallery.java`)

Tests: `on_phone.sh gallery`, `tests/gallery_hitch.sh`.

The way an iPhone does it: hold the home screen, Edit (top left), "Edit Wallpaper". The home screen becomes a card, the others lie next to it with the real icons and real glass. Looks and Blur below, tick or cross at the top.

- **`Paper` is the table of kinds, and the only place to touch for a new one.** A picture: put a JPEG of 1080 x 2400 into `assets/walls/`, its file name is the name of the card. A drawn one: one line with a name, its looks (colours) and a function that paints it. Gallery, glass, blur and saving come along by themselves. The drawn ones are shaders with a moment `t`, which always stands still today: that is the door for wallpapers that move.
- **`Wall` is what is in use.** The choice is one line in the file `paper` (kind, look, blur, place of the photo, Android's number for it), the finished picture lies inside the app. Our glass and Android's wallpaper have to be the same picture, so only `Wall.use` changes them, together. Until Android shows ours, or when HyperOS has put another one there, the home screen paints it itself (`Wall.ours`).
- Never delete `paper` while the app runs with that wallpaper: the gallery then takes "Original" for the one in use.
- `Glass.Look` is everything the glass knows about a wallpaper. `Glass.as` paints with another one for the cards; finished pieces of glass do not fit then (`foreign`).
- Only the home screen's wallpaper changes, never the lock screen's.
- A photo comes through Android's own picker, which hands over that one picture. No permission for photos, ever. The picker shows the owner's photos, so no test opens it: put drawn files into a throwaway build instead, also damaged ones. **Many real photos are not perfect to the last byte** ("Input was incomplete"); every other app shows them, so ours does too (`Gallery.read`). What cannot be read at all is said on the card. A fault nobody sees is the worst one.
- **One swipe is one card**, however hard it was, on a spring that never runs past the card (0.56 s, no bounce). Before, a normal flick went two cards far, with two light ticks 90 ms apart that melted into a buzz. A card that takes its place is a TAP, the end of the row and the edge of the photo a TICK.
- The status bar needs up to a second to slide away and keeps every tap in the top 94 pixels until then: "Edit" was deaf that long. So while arranging or choosing a wallpaper, our touch window covers the whole top (`Touch.wide`, `tap` in `Gestures.java`). Now it answers 0.05 s after the hold.
