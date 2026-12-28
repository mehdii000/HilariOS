---
paths:
  - "src/io/github/mehdii000/hilarios/Style.java"
  - "src/io/github/mehdii000/hilarios/Looks.java"
  - "src/io/github/mehdii000/hilarios/Parts.java"
  - "src/io/github/mehdii000/hilarios/Live.java"
---
# What the icons wear (`Style.java`, `Looks.java`, `Parts.java`)

Tests: `on_phone.sh style`.

As on an iPhone: hold the home screen, Edit, "Customize". Default, Dark, Clear, Tinted; Dark always or like the phone, the other two light, dark or like the phone. The home screen behind the sheet shows every choice at once, there is no "save". One line in the file `style`.

- **Whoever shows an icon calls `Style.icon`.** Never `drawBitmap` with an icon: in Clear and Tinted the picture is only the figure, in white, and the plate below it is missing.
- **Three editions, not one per colour:** full, night, bare (`Parts.FULL`, `NIGHT`, `BARE`). The plate of the bare one is the blurred wallpaper at that very place, toned into a picture of 54 x 120 dots (`Dress.plate`, 0.7 ms) and seen through the shape of an icon. So a new colour, light or dark costs one tiny picture, also while a finger moves the slider. Never paint icons again for a colour.
- **`Parts` takes an icon apart** into ground and figure: from the layers Android has, or by working out the ground from the edge of the picture. What it has to keep in mind, each learned from an ugly icon: white that is enclosed belongs to the drawing (Telegram, Brave, Messenger); a plain white sign takes the colour of its ground, a complicated one does not (Reddit); a landscape gets a night sky (Gallery, Weather); a glow runs out instead of ending in an edge (Scanner); an icon that is dark already only gets our plate. For the few that need more there is one line in `RULES`. After every change look at a page full of well-known apps in all four styles: a better rule for one icon made three others worse, twice.
- **What stands on the plate must be readable** on any wallpaper: `Dress.plate` takes the light down until white has a contrast of at least 3.4 to 1. Count light the way the eye does (`shine`): green is far brighter than its number.
- **Changing the edition** (`Style.wear`): `Store.MAKING` first, then `Scene.class`, never the other way round. It is held until everybody has the new pictures, or tidying up takes them away in between. `visit` goes up with every choice, whoever comes back late does nothing. An app that was installed meanwhile makes the list be read once more.
- **Reading the list of apps and making other editions exclude each other** (`Scene.fill` holds `Store.MAKING`). Otherwise an app that is updated in the middle of it keeps its old icon for ever.
- Only the edition in use stays in memory. While the sheet is open there are all three (100 MB more); 1.2 seconds after it closes the others go.
- After an install the editions are made once, 2.3 seconds for seventy apps. That begins when the Edit menu opens, so nobody waits for it.
- **The sheet:** a tap counts where something is seen (`aim` uses the moving sizes). A touch on it while it leaves goes nowhere (`mine`). The knob comes to the finger and then sticks to it. While a slider moves, the glass is a finished layer: 0.2 to 1 late frame a stroke instead of 13.
- Widgets take the colour along (`Style.accent`). Warnings do not: badges stay red, an empty battery stays coral.
- Left out on purpose: large icons without names, the pipette, making the wallpaper darker. Half see-through icons are not layered exactly (plate and figure fade one after the other): nobody sees it in a tenth of a second, and it would need a layer for each.
- None of it is Apple's arithmetic or Apple's files. Only the idea.
- Clock and Calendar icons are painted by us (`Live.java`), once a minute and only while the screen is on. A tick must not raise `Scene.stamp`: that would blur the home screen anew every minute.
