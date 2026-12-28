# The two showcase films

Everything you see is made on the graphics chip by our own shaders; the phone's screen shows real recordings of HilariOS on a virtual phone with made-up apps. Needs Python with numpy, Pillow and PyOpenGL (EGL, OpenGL 4.6), and ffmpeg.

1. Set up a virtual phone (the head of `record.sh` says which) and install HilariOS, `tests/bell.sh install` and `tests/demo.sh install`.
2. In an empty folder outside the project: `record.sh "" stills` records the scenes and takes the screens apart (`cut.py`). For the Control Centre it builds HilariOS once with `key.patch`, which paints it on one plain colour, and puts the normal one back.
   The virtual phone drops pictures. Record fast scenes a few times and take the smoothest: `python3 pick.py ak take1/rec take2/rec`. Single broken pictures are named in `TORN` in `stage.py`.
3. In the same folder: `cutfilm.sh short 2560 1440 4 short.mp4`, or `long`. For a look at single pictures: `python3 film.py short 640 360 2 sheet.png 0 30 24` puts 24 of them side by side.

| File | What it does |
|---|---|
| `film.py` | the films: every shot, the camera, the words, the order |
| `stage.py`, `stage.frag` | phones, floating panes and drops in space, lit and with real refraction |
| `glass.glsl` | the glass of `Glass.java`, number for number. **If the recipe of the app changes, change this too.** |
| `calm.frag`, `post.py`, `gl.py` | the evening behind everything; glow, words, the drop that carries over to the next shot; the way to the graphics chip |
| `mix.py` | the sound: one piece of music, cut at its bars, and a few quiet sounds. The volume bar in the picture turns the music itself up and down |
| `bar.py` | the volume bar, number for number as `Volume.java` moves it, so that it can be seen from very near. **If the bar changes, change this too.** |
| `scenes/`, `record.sh`, `cut.py` | the gestures of each recording (words: `../Play.java`), recording them, separating symbols from glass |
| `page.sh`, `loop.py` | what the page on GitHub shows, out of the two finished films: the moving picture and the stills in `docs/pics/`, and both films small enough (10 MB) for GitHub to play them on the page. A film that lies in the project is only offered as a download there |
| `flashes.py` | finds single pictures that flash. Small wrong squares are caught while drawing: every picture is drawn twice (`sure` in `film.py`), and the driver's fast clear, where they came from, is off (`gl.py`) |

**The sound files are not here.** Music and sounds were made with ElevenLabs. They may be used and shown in a finished film, but not be handed on as single files, so they do not belong in a public project (their terms for music and for sound effects). Without them the films are silent. To use your own: `snd/raw/` in the folder with the recordings, with the names in `KINDS` and `PARTS` of `mix.py`, the music at 120 beats a minute. The finished films are for showing HilariOS; the GPL counts for the code.

New shots follow the same rules as the app: nothing that HilariOS cannot do, nobody's real apps, names or messages.
