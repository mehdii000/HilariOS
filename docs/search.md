---
paths:
  - "src/io/github/mehdii000/hilarios/Find.java"
  - "src/io/github/mehdii000/hilarios/Source.java"
  - "src/io/github/mehdii000/hilarios/People.java"
  - "src/io/github/mehdii000/hilarios/Sums.java"
  - "assets/settings.txt"
---
# Search (`Find.java`, `Source.java`, `People.java`, `Sums.java`)

Tests: `on_phone.sh spotlight`, `tests/pc/run.sh`, `tests/spotlight_hitch.sh`.

Pull a home page down (anywhere below y 250; the strip above it still belongs to messages and Control Centre), or tap the capsule. The library keeps its own list.

- **`Source` finds, `Find` shows.** A new kind of result is one method in `Source.ALL`. A new setting is one line in `assets/settings.txt`: name, other words, symbol, colour of the tile, page, switch. A page the phone does not have is left out by itself.
- Everything is compared in memory, on the main thread, at every letter: 1 to 4 ms. What has to be looked up (shortcuts, faces, numbers, how a switch stands) comes afterwards from another thread.
- **Ranking:** exact, beginning, beginning of a word, first letters, somewhere inside, one slip of the finger; plus habit, which counts less with every letter. As soon as something really begins like that, the last two are left out.
- **A switch is only ever flipped by a finger on it** (`Find.flip`). Return opens a page, it never switches. The switch moves at once and goes back with a "no" if Android has not agreed after 5 seconds (9 for the slow ones).
- **Nothing typed is stored, logged or sent.** Browser, store and maps get the words when somebody presses their tile, or Return when the field says so. The log only counts.
- **Contacts** come with the installation (`./install.sh off` takes the permission back). They are in memory from opening to closing (`People.forget`), numbers and faces only for the few on the screen. For pictures of those rows put invented people into a throwaway build, never into the address book: it syncs.
- **What is on the page glides.** `Block.key` says what is the same thing before and after a letter; it moves from where it was. What has gone fades in 0.1 s where it stood and is covered by what moves over it (`Ghost`). What is new waits until the space is really free (`free`), and a plate grows with the space (`reach`). No fixed delays, how long it takes depends on the way. No cross-fading of two lists: that showed two rows of icons on top of each other.
- A shadow is drawn as soft rings, not with `setShadowLayer`: Android paints that one at full strength even when the thing itself is still invisible (a dark spot floated over the Maps tile).
- **Looks:** Apple's pictures gave sizes, not the last word. Learned here: everything on the same plates; settings as coloured tiles like in iOS, the state is said by the switch alone; `UISwitch` is 63 x 28 points with a knob of 39 x 24, and anything thinner looks wrong; things that stand next to each other begin at the same place, never icon and word centred as a pair; three lines and the tiles below have to fit above the keyboard.
- Behind it is `Soft.mist`, further out of focus than behind a folder. It fills the screen and does not shrink with the page, or its edge is a frame. If there is no picture yet, it is made then and fades in.
- The field rides on the keyboard (`WindowInsetsAnimation`), and is never behind it. The text field is Android's own and lies exactly on our glass (`Pad.place`); its type is "filter", or Gboard corrects what is typed.
- **A tap counts where a thing is seen, not where it is going to be** (`Find.aim` uses the gliding positions), and only once it can be seen. What a finger went down on has to be there when it comes up (`Find.same`). The switch has 30 pixels around it that still count, the rest of that corner does nothing. Browser, store and maps get the words from the moment of the tap.
- In the search, the marked line is the one that Go on the keyboard opens. A real key says something else (`IME_NULL`, pressed and let go), and has to do the same.
