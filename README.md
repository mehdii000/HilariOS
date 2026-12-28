<p align="center"><img src="docs/logo.webp" width="128" alt=""></p>

# HilariOS

A home screen for Android that looks and moves like a current iPhone, and takes that joke very seriously. No root, no Gradle, no libraries, no internet permission. Plain Java, drawn by hand, down to the last late frame.

<p align="center"><img src="docs/pics/film.webp" width="100%" alt="The glass of the Control Centre from very near, the volume bar beside the keys, and a message and music in the island"></p>

<!-- GitHub shows a player for an address that stands alone on a line. The films hang on issue 1, and begin in black: folded, or a black box stands here. -->
<details><summary><b>Watch the short film,</b> 37 seconds, with sound</summary>

https://github.com/user-attachments/assets/48dbbc2b-48bd-4b29-9a73-733a45182d55

</details>

<details><summary><b>Watch the long one,</b> 83 seconds, with sound, shows more of it</summary>

https://github.com/user-attachments/assets/12ae1d27-6d3b-484a-8efe-adf7d70e98a4

</details>

In full size: [short](https://github.com/mehdii000/HilariOS/releases/download/v0.1.0/hilarios-short.mp4), [long](https://github.com/mehdii000/HilariOS/releases/download/v0.1.0/hilarios-long.mp4).

> **For people who know what `adb` is.** HilariOS replaces the home screen, the way you switch apps, the Control Centre, the message pop-ups and the volume bar of your phone, and it needs strong permissions for that. It is not in any store. Everything can be undone with one command, but you should be able to read what a script does before you run it.

**Bug fixes, new features and faster code are welcome.** We build one thing at a time and polish it until it feels right: [how to join in](#build-it-with-us).

## What you get

<p align="center"><img src="docs/pics/control.webp" width="49%" alt="Control Centre: a slider pulled past its end stretches and springs back"> <img src="docs/pics/switcher.webp" width="49%" alt="App switcher: open apps as a stack of cards">
<img src="docs/pics/arrange.webp" width="49%" alt="Arranging the home screen: one icon dropped on another makes a folder"> <img src="docs/pics/icons.webp" width="49%" alt="Icon styles: every icon in one colour of your choice">
<img src="docs/pics/search.webp" width="49%" alt="Search: apps found while typing, all on the phone itself"> <img src="docs/pics/wallpaper.webp" width="49%" alt="Wallpapers: each one seen on your own home screen first"></p>

- **Home screen:** pages, dock, large folders, glass widgets, an App Library that sorts itself, a red number on apps with messages
- **Motion:** apps grow out of their icon and shrink back into it, and can be caught halfway
- **App switcher:** swipe up and hold; swipe along the bar to go from app to app; locked apps wait behind frosted glass
- **Control Centre:** down from the top right corner, also on the lock screen. Hold a button for more, arrange it as you like
- **Island:** messages, calls, alarms, music and timers around the camera, and buttons when you pull one open
- **Search:** apps, settings with their switches, contacts, sums and units. Offline, nothing typed is kept
- **Volume bar** beside the keys, which knows speaker, headphones, calls and casting apart
- **Icon styles** (Default, Dark, Clear, Tinted) and a **wallpaper gallery**
- **One liquid glass** for all of it, with light that follows the way you hold the phone
- **Touch feedback** that answers the finger, on good and on simple motors

There is nothing to switch on. One install, and all of it is there.

The screens in the films and pictures are recordings of HilariOS on a virtual phone, with made-up apps. The phone around them, the glass that floats in the air and the volume bar from very near are drawn for the camera, with the numbers of the app: [how](tests/film/showcase/README.md).

## Which phones

It needs **Android 13 or newer** and a long, narrow screen, as most phones since 2020 have: about 19.3:9 to 21:9, from 720 to 1440 pixels wide. No tablets and no foldables yet. Built and measured on a Xiaomi Redmi Note 13 4G with HyperOS 2 (1080 x 2400). Other sizes have only been tried on a virtual phone so far, so yours may be the first real one; more in [docs/phones.md](docs/phones.md). On plain Android it runs too, but swiping up and holding still opens Android's own app switcher there.

## Install

You need the Android SDK (build-tools and one platform), Java 17, and a phone with USB debugging on. On Xiaomi phones also "Install via USB" and "USB debugging (Security settings)".

```bash
./build.sh
```
```bash
./install.sh
```

The script swipes up once to prove that the gestures work. If they do not, it puts everything back the way it was. On HyperOS the home screen then asks for up to three switches that only a finger can press, and opens the right page for each.

| | |
|---|---|
| Back to your old home screen | `./install.sh off` |
| Take it off the phone | `./install.sh remove` |
| Something was lost, for example after a system update | `./install.sh repair` |
| Save or send the arrangement of your icons | `./layout.sh get`, `./layout.sh put` |

The first build makes `signing.keystore`. Keep a copy: Android only accepts updates signed with the same key.

## Build it with us

HilariOS is not finished, and it should not stay the work of one person. **Contributions are welcome, from everybody:** from people who write Android code, from people who only see that something sits two pixels too low, and from people who bring an agent.

| | |
|---|---|
| **Fix a bug** | Open an issue, or send the fix right away. A short film of what goes wrong is half the work |
| **Add a feature** | Something an iPhone does and HilariOS does not do yet. Open an issue first, so that we agree on it before you build it |
| **Make it faster** | Fewer late frames, less memory, less battery, less code. Bring the numbers from before and after |
| **Try your phone** | Every phone we do not know yet teaches us something: [docs/phones.md](docs/phones.md) |

### One feature at a time, until it is perfect

What we take from Apple is not only the look. It is the patience: **do fewer things, and obsess over every one of them.** Here a feature is not done when it works. It is done when nobody can find the moment where it feels wrong.

1. **Study it.** How does the original move, how far, how fast, what happens at the ends? Write down numbers, not impressions.
2. **Build it,** with the one glass, the one kind of motion and the one touch feedback that everything here shares.
3. **Obsess over the small things.** What if the finger changes its mind halfway? If the wallpaper is white? If the word is long, the list is empty, a call comes in?
4. **Film it and look at every frame.** A thing that jumps for one frame is a bug.
5. **Measure it.** A beautiful feature that makes the phone slower is not finished.
6. **Not right yet? Go round again.** Still not right? Then it stays out, and we are proud of that too.

That is strict about the work, never about people. You do not have to get there alone: open a draft early, show what you have, and we polish it together.

Start with [CONTRIBUTING.md](CONTRIBUTING.md) for how to begin, and [DESIGN.md](DESIGN.md) for how things have to look and feel.

## What it can see

A lot, so read [PRIVACY.md](PRIVACY.md). In short: it can read your notifications to show them, look up contacts while you search, and hears the two volume keys. It cannot reach the internet, it cannot read what is on your screen, and it keeps none of this.

## How it was made

One person with a Redmi, an idea of how it has to feel, and AI agents that wrote nearly all of the code. Every feature was compared with films of a real iPhone, measured frame by frame on real phones, and sent back until it felt right. `AGENTS.md` and `docs/` are what was learned on the way, for people and for agents.

## Thanks and small print

HilariOS copies how iOS looks and feels. There is no Apple code and there are no Apple files in here. It is not made, supported or approved by Apple, Xiaomi or Google. iOS and iPhone are trademarks of Apple.

- [ios27-duo-kit](https://github.com/renocrypt/ios27-duo-kit) for measuring what the glass of iOS 27 does
- [Inter](https://rsms.me/inter/) by Rasmus Andersson, under the [Open Font License](assets/Inter-LICENSE.txt)

HilariOS is free software under the [GNU General Public License](LICENSE), version 3 or, if you prefer, any later version (`GPL-3.0-or-later`): use it, change it, pass it on, and pass on the source with it. It comes without any warranty.
