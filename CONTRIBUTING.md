# Helping with HilariOS

Thank you. A few things make it easy for both sides.

## What fits

- **Another phone.** Try it, and say what happens: [docs/phones.md](docs/phones.md).
- **Faults.** Phone, Android version, what you did, what you saw. A short film says more than a page. Leave out messages, names and app lists.
- **Small things that feel wrong.** "The icon and the word do not begin at the same place" is a good issue here.
- **Making it faster or lighter.** Late frames, launch time, memory, battery, or the same with less code. Say what you measured before and after: `docs/numbers.md` has the values to beat.
- **Features** that exist on an iPhone. Open an issue first, so nobody builds for nothing.

What does not fit: an internet permission, accounts, statistics, advertising, libraries, Apple's own files, and options for their own sake. **A feature is a feature:** it is on for everybody after one install, or it is not in here.

## A new feature is perfected, not only added

One at a time, and until nobody can find the moment where it feels wrong. "It works" is the halfway point. After that come the ends of every movement, the finger that changes its mind, the white wallpaper, the long word, the call in the middle of it, every single frame of a film, and the late frames. [DESIGN.md](DESIGN.md) goes through it step by step, and it counts for everybody, the owner of this project included.

That can take several rounds. A draft that is honest about what is missing is welcome early, and nobody has to do the polishing alone. What does not get there stays out, also when much work went into it.

## How to begin

```bash
./build.sh && ./install.sh
```

No Gradle, no Android Studio needed; the whole build takes a few seconds. `docs/` explains every part, one page per subject, and why it is built that way. The table in [AGENTS.md](AGENTS.md) says which page belongs to which file. Read that page before you change the file: many odd-looking lines are there because of something a phone really does.

[DESIGN.md](DESIGN.md) is what a change to anything visible is measured by.

## Before you send it

1. `tools/format.sh` has run over the code.
2. The suites for the part you touched are green on a real phone (`docs/testing.md`), and there is no crash in `adb shell logcat -d -b crash`.
3. For anything that moves: late frames before and after, measured in turns. `docs/numbers.md` says how.
4. For anything one can see: a film or a picture, with made-up messages and system apps only.
5. What you learned stands in `docs/`, next to the rule it belongs to.
6. You say what you did not test.

One change per pull request. Small ones are looked at first.

## Written with an agent?

Welcome, most of this was. The same rules count, and one more: **you have run it on a phone yourself, and you can explain every line.** `AGENTS.md` is what your agent should read; say in the pull request that one helped.

By sending a change you agree that it is published under the GNU General Public License, version 3 or any later version (`GPL-3.0-or-later`).
