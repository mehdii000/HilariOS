---
paths:
  - "tests/*hitch*"
  - "tests/start.sh"
  - "tests/launch*"
  - "tests/cost.sh"
  - "tests/quick.sh"
---
# Numbers to beat

Measured on a Redmi Note 13 4G (Snapdragon 685, 120 Hz). Worse than this after a change means the change is not finished.

| | Now | Before the first speed pass |
|---|---|---|
| Finger up until usable, app in memory | 291 ms | 415 ms |
| Finger up until usable, app from nothing | 877 ms | about 1050 ms |
| Home screen ready after its own start | 0.45 s | 1.2 s |
| Late frames per app opening / closing | 4.6 / 2.6 | 7.6 / 3.0 |

Late frames of the other motions, typical values from several rounds: Control Centre 0.0 opening, 0.2 to 1.2 closing (`docs/control.md` for how soon its blur is there); next page 0.3; back from all apps 2.2; a card of the switcher tapped 5.4, leaving the cards 3.6; the search 1.0 pulled open, 0.7 typing.

Memory is normal between 165 MB (right after a start) and about 265 MB (after a lot of use), and the processor does nothing at rest. Half of it are screen buffers that come and go. The number to watch is `Native Heap` in `dumpsys meminfo io.github.mehdii000.hilarios`: about 100 MB after three rounds of `arrange.sh`. If it keeps climbing over days, something leaks. With music in the island: 2 % of one core for us and about 12 % for Android's screen composer (`tests/cost.sh`).

**The same build varies from hour to hour.** Only old and new measured in turns say anything, and a difference below one late frame is noise. Opening an app: 5.6 to 7.0 in nine rounds on 2026-12-28, so 4.6 is a good day, not the usual one.
