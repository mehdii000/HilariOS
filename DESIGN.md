# How things look and feel here

## The measure

- **Obsess over the small things.** Where does it come from, where does it go, what happens at the ends, what if the finger changes its mind, what if two things happen at once. A feature is judged by its worst moment, not by its best picture.
- **As authentic as possible, but Apple's pictures are a reference, not the law.** Take sizes and behaviour from them. Where ours looks better, ours wins. Never take code, icons, sounds, fonts or wallpapers.
- **Never at the price of speed or reliability.** At most one late frame per movement, nothing running while nothing moves, and it must survive a restart of the phone.
- **Nobody waits for a motion.** It may be caught, turned round or ignored at any moment, and the app below is ready before it ends.
- **Nothing is optional.** It is on after one install, or it is not in here. A choice somebody may want to change later lives where they would look for it on an iPhone.
- **Nothing can lock anybody out.** Buttons, calls and messages of the phone go only when ours are proven to be there, and come back when ours are gone.

## One language

A second version of any of these is a fault:

| | |
|---|---|
| **Glass** | `Glass.CORE`, one shader, three kinds (`Glass.KIND`). It answers to what lies behind it and to the tilt of the phone. `docs/glass.md` |
| **Motion** | a `Spring`. Only fades are timed. `docs/motion.md` |
| **Touch feedback** | `Buzz.play`, few words, each with one meaning. It confirms what the finger did and the eye cannot see at once. Less is better than weaker. `docs/buzz.md` |
| **Icons** | come from `Style.icon`, never drawn directly. `docs/icons.md` |
| **Type** | Inter, medium and semibold (`Scene.med`, `Scene.semi`) |
| **Symbols** | `Signs`, drawn as paths with one weight of line |

## How a feature is made

One at a time, until it feels finished.

1. **Look at the original.** Films of a current iPhone, Apple's published guidelines, people who measured it. Write down numbers: sizes, times, distances, what happens at the ends.
2. **Look at the phone.** What do Android and HyperOS already do here, what gets in the way? Measure the value that must not get worse.
3. **Build the inside first,** so that it can be extended: one table or one method per kind of thing, like `Module.ALL`, `Paper` and `Source.ALL`. One place knows the truth, everything that shows it listens to that place.
4. **Then the look, then the motion, then the touch feedback.** Put it on a phone early.
5. **Look at it in full size,** on a bright and a dark background, with short and long words, at both ends. Then film it and look at every frame of every change.
6. **Try to break it.** Everything at once, during a call, on the lock screen, sideways, with a full list, with nothing, right after a start, while a device is being connected.
7. **Write the test** that would have found what was wrong.
8. **Measure old and new in turns,** the feature itself, then what was there before.

No gain, or it does not feel right? Take it out again, and write that down too.

## Words that say it is not finished

"Static", "blinks", "a buzz instead of a tick", "hard to click", "something is off". Mostly it was one of these:

- Things next to each other that do not begin at the same place, or an icon and its word centred as a pair.
- Something that appears, disappears or changes size in a single frame.
- Two movements at once that do not belong together, or one that waits for a fixed time instead of for its reason.
- Glass that does not answer to what is behind it.
- A tap that counts where a thing is going to be, not where it is seen.
- A fault that nobody is told about.
