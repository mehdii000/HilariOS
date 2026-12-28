---
paths:
  - "src/io/github/mehdii000/hilarios/Ear.java"
  - "tests/ear.sh"
---
# Calls with a broken ear sensor (`Ear.java`)

On some phones the sensor is broken and always says "near", so every call goes dark. The app finds that out by itself (`Ear.feel`): after each unlock it listens to the sensor for up to 2.5 seconds. "Near" and nothing else at five unlocks in a row means broken, one single "far" means healthy. The button "Screen on in calls" overrules it either way, as the file `ear` or `ear.off` in the app's folder.

- **How it works.** HyperOS ignores an app's wish to go dark at the ear while another app is in front, counted over all screens. During a call Android simulates a second screen of 100 x 100 pixels (`overlay_display_devices`) and an empty page of ours is in front there. The call keeps every touch. A black patch hides the little window at the top left.
- **The race.** Each touch on the call gives it the front again. We are back after 15 to 30 ms, the sensor needs about 120. HyperOS looks again only when a page opens or closes, not when an app asks for the sensor. So for 1.5 seconds after answering, `nudge()` keeps opening and closing an empty page. The first touch ends that.
- **Other pages of the call app** (a chat during the call): we stay 0.9 seconds, then let go, or nobody could type. If it stays dark there, we take over for the rest of the call. Then the screen is lit but the keyboard does not come.
- **Back** arrives at our page. It steps aside, passes it on when it really has lost the front, and nothing may bring it back before that. With fixed waiting times the key came round to us in a loop.
- **The second screen reaches further than the call.** While our page is on it, Android counts the whole app as being there, and still does when that screen is gone. Windows added through the app's own context were then refused ("Display#98 could not be found"), first at the next unlock: all gestures dead. So every window and every picture uses `Gestures.real(context)`, never `getApplicationContext()`.
- **A call is over when Android says so**, not when its screen closes: WhatsApp's stayed in front, and the helper ran on for five minutes. After the end its screen no longer counts for ten seconds, and a call screen without a call is given up after ten (`idle`).
- **Known, left as it is:** single flashes of about 0.25 s when answering without a ring, on back and when changing pages (one or two); a very quick touch or a back swipe in the first second after answering can get lost (8 of 8 back swipes worked after that second).
- It works in daily use on one such phone. A call on the locked phone is not tested. If the screen does go dark, the power button should bring it back for the rest of the call (read in Android's code, not tried). Discord has no call screen of its own, so there only the button helps.
- **Closed roads:** HyperOS's own setting "Proximity sensor" (only Xiaomi's call screen reads it), an invisible page over the call (Android blocks the touches), a virtual screen of our own (refused), "Sensors off" (mutes the microphone too), an entry in the list of recent apps as a nudge (Android crashes on it).
- `tests/ear.sh` sends its made-up call through HilariOS Bell. It also ends a call whose screen stays, and lets the touch strips be added again, which is what an unlock does. Never use `uiautomator dump` in such a test: it throws out every accessibility service for a moment.
