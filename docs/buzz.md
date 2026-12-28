---
paths:
  - "src/io/github/mehdii000/hilarios/Buzz.java"
  - "tests/feel.sh"
---
# Vibration (`Buzz.java`)

Tests: `on_phone.sh feel`.

- Six kinds, by meaning, after Apple's "Playing haptics" (the same feeling always means the same thing, it answers something one has done, it is as strong as what one sees, no more than needed, and it can be switched off): `TICK` (something passes: a row, a cell of the grid, the end of a slider, back), `TAP` (a switch, something let go), `GRIP` (held long enough: menu, picked up, switcher), `FIRM` (everything changes: arranging begins), `DONE` (something that took a while has worked: hotspot, a device or network connected, a timer set), `NO` (refused, no room, a button that goes back). Only `g.tap` or `Buzz.play`, never `performHapticFeedback`.
- `DONE` only where the button showed that it is working on it. Whatever happens at once has had its `TAP`, a second one would be noise.
- **A good motor** (Redmi Note 12 Pro) gets Android's own effects, given to the motor directly. Through a View (`performHapticFeedback`) HyperOS decides what is played: a long press was silent and `CLOCK_TICK`, the smallest one, came out as the strongest of all. Its motion sensor says TICK 0.21, CLICK 0.22, THUD 0.27, HEAVY_CLICK 0.36 (nothing: 0.14).
- **A simple one** (Redmi Note 13 4G: no strength control, `supportedEffects = []`) gets pulses of ours, because Android silently drops ticks there (`ignored_unsupported` in `dumpsys vibrator_manager`) and turns a long press into a buzz of 136 ms.
- Measured with the motion sensor: up to 30 ms next to nothing, 50 light, 76 firm. HyperOS turns exactly 20 into 40 and exactly 30 into 50. "Medium" and "strong" felt right, depending on the context.
- Ticks never come faster than the motor stops, or they become one long hum.
- **How strong:** Strong, Light, Off, in the Control Centre (hold Silent, "Haptics"), kept in the file `feel`. On purpose no button of its own (it is set once) and not tied to Do Not Disturb or Silent: those are for others who disturb, this only answers one's own finger. iPhones do the same. On a precise motor Light takes the next gentler one of Android's own effects.
- **Less is better than weaker.** A vibration confirms something the finger did and the eye cannot see at once. The tick when an app goes home is out again.
