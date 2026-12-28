# Helping with HilariOS

Thank you. A few things make it easy for both sides.

## What fits

- **Another phone.** Try it, and open an issue with what happens. The steps: [docs/phones.md](docs/phones.md).
- **Bugs.** Phone, Android version, what you did, what you saw. A short screen recording says more than a page. Leave out messages, names and app lists.
- **Small things that feel wrong.** "The icon and the word do not begin at the same place" is a good issue here.
- **Making it faster or lighter.** Late frames, launch time, memory, battery, or the same with less code. Say what you measured before and after: `docs/numbers.md` has the values to beat.
- **Features** that exist on an iPhone. Open an issue first and say whether you want to build it, so nobody builds for nothing or the same thing twice.

What does not fit:

- An internet permission, accounts, statistics, advertising.
- Libraries, AndroidX included. Only plain Java and what Android itself brings.
- Anything from Apple: code (decompiled too), icons, sounds, fonts, wallpapers. We rebuild what can be seen.
- Options for their own sake. **A feature is a feature:** it is on for everybody after one install, or it is not in here.

## A new feature is perfected, not only added

A bug fix only has to fix the bug and break nothing else. This is for features, and for changes to how something looks or moves.

One at a time, and until nobody can find the moment where it feels wrong. "It works" is the halfway point. After that come the ends of every movement, the finger that changes its mind, the white wallpaper, the long word, the call in the middle of it, every single frame of a film, and the late frames. [DESIGN.md](DESIGN.md) goes through it step by step, and it counts for everybody, the owner of this project included.

Speed has numbers. The rest is judgment, so you are owed a reason: a review says exactly what is still missing, and where to see it. That can take several rounds. A draft that is honest about what is missing is welcome early, and nobody has to do the polishing alone. What does not get there stays out, also when much work went into it.

## How to begin

You need:

- A JDK, version 17 or newer, and `zip`
- The Android SDK with build-tools, platform-tools (`adb`) and a platform (we use `android-36`), in `~/Android/Sdk` or where `ANDROID_HOME` points
- For the checks: Python 3 and clang-format 23 (GitHub uses 23.1.8)
- Linux. Nobody has tried it on macOS or Windows yet

```bash
./build.sh && ./install.sh
```

No Gradle, no Android Studio, no NDK; the whole build takes a few seconds. `docs/` explains every part, one page per subject, and why it is built that way. The table in [AGENTS.md](AGENTS.md) says which page belongs to which file. Read that page before you change the file: many odd-looking lines are there because of something a phone really does.

Branch off `main` and send the pull request against it. It goes in as one commit, so yours do not have to be tidy.

## Before you send it

1. `tools/format.sh` has run over the code, and `tools/check.sh` says ok. GitHub runs the same check.
2. The suites for the part you touched (`docs/testing.md`) have run on the phone you have, and there is no crash in `adb shell logcat -d -b crash`. Some cannot pass on phones that are not from Xiaomi (`docs/phones.md`): then say which phone, and what failed.
3. For anything that moves: late frames before and after. Alternate the two builds (old, new, old, new), as the same build varies from hour to hour. Scripts: `docs/testing.md`. Values to beat: `docs/numbers.md`.
4. For anything one can see: a screen recording or a picture, with made-up messages and system apps only.
5. If you learned something new, it stands in `docs/`, next to the rule it belongs to. Most small fixes need none of that.
6. You say what you did not test.

One change per pull request. Small ones are looked at first.

## Written with an agent?

Welcome, most of this was. The same rules count, and one more: **you have run it on a phone yourself, and you can explain every line.** `AGENTS.md` is what your agent should read; say in the pull request that one helped.

By sending a change you agree that it is published under the GNU General Public License, version 3 or any later version (`GPL-3.0-or-later`).
