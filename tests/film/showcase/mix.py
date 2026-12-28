"""The sound of the films: one recorded-sounding piece of music (snd/raw/d1.mp3), cut at its bars, and a few quiet sounds of water, glass, fingers and keys. The volume bar turns the music itself up and down."""
import math, os, subprocess, numpy as np
SR = 48000; RAW = 'snd/raw/'
def load(n): return np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', RAW + n + '.mp3', '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout, np.float32).reshape(-1, 2).copy()
def low(x, c): n = len(x); m = 1 << int(np.ceil(np.log2(n + 1))); h = np.fft.rfftfreq(m, 1 / SR)[:, None]; return np.fft.irfft(np.fft.rfft(x, m, 0) / (1 + (h / c) ** 4) ** .5, m, 0)[:n]
def smooth(e, s): n = max(1, int(s * SR)); c = np.cumsum(np.concatenate([[0], np.pad(e, (n // 2, n - n // 2 - 1), 'edge')])); return (c[n:] - c[:-n]) / n
# what is played when: (time in the film, from, to in the music). The long film has no joint at all; the one of the short film lies where the harmony comes back (every eight seconds)
PARTS = dict(long=[(0, 10, 96)], short=[(0, 8, 24), (16, 72, 97)]); BEAT = -.036
# name: (files, strength, nothing above so many Hz)
KINDS = dict(drop1=(['drop1'], .085, 2800), drop2=(['drop2'], .062, 2800), drop3=(['drop3'], .075, 2600), air=(['air2', 'air4', 'air3'], .030, 2000), bowl=(['bowl1'], .110, 6000), hum=(['bowl2'], .060, 4000), key=(['key1', 'key3'], .040, 3000), tick=(['dial1'], .008, 2500), ring=(['bowl2'], .032, 3000))
# what lies softly under it: (time in the film, from, to in the music, strength, how long it comes and goes); the same bars, eight seconds times three earlier, so that the pause in the music breathes instead of being empty
UNDER = dict(long=[(23.5, 9.5, 15.9, .55, 1.6)], short=[])
def one(n, cut):
    x = low(load(n), cut); e = np.abs(x).max(1); p = e.max(); a = max(0, int(np.argmax(e > p * .10)) - int(.004 * SR)); b = len(e) - int(np.argmax(e[::-1] > p * .02))
    if n == 'dial1': b = min(b, a + int(.09 * SR))
    x = x[a:b] / p; f = min(len(x) // 3, int(.06 * SR)); x[-f:] *= np.linspace(1, 0, f)[:, None]; return x
def loudness(p): r = subprocess.run(['ffmpeg', '-nostats', '-i', p, '-af', 'ebur128=peak=true', '-f', 'null', '-'], capture_output=True, text=True).stderr.split('Summary:')[1]; g = lambda k: float(r.split(k)[1].split()[0]); return g('I:'), g('LRA:'), g('Peak:')
def save(x, p): subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-i', '-', '-c:a', 'pcm_s24le', p], input=x.astype(np.float32).tobytes(), check=True)
def facts(film):
    """all the sound needs to know of a film: how long it is, what happens when, and how loud the volume bar turns the music (two thirds of the way up is as loud as before)"""
    turn = []
    for a, b, bar in film.loud:
        q = np.arange(a, b, .02); v = np.array([bar.at(z - a) for z in q]); lv = np.where(v[:, 7] > .5, v[:, 3], bar.at(b - a - .01)[3]); lv[:np.argmax(v[:, 7] > .5)] = 6 / 15
        d = np.clip(20 * np.log10(np.maximum(lv, .02) / .60) * .70, -7.5, 1.5); w = 61; k = np.hanning(w); d = np.convolve(np.pad(d, w // 2, 'edge'), k / k.sum(), 'valid') * np.clip((q - a) / .5, 0, 1) * np.clip((b - q) / .4, 0, 1); turn.append(([round(float(z), 2) for z in q], [round(float(z), 2) for z in d]))
    return dict(long=film.long, events=sorted([round(float(t), 3), k, round(float(v), 2)] for t, k, v in film.sfx), turn=turn)
def make(which, film, path):
    if not os.path.exists(RAW + 'd1.mp3'): print('no sounds in', RAW, '- the film stays silent (README.md)'); save(np.zeros((int(film['long'] * SR), 2)), path); return
    N = int(film['long'] * SR); m = load('d1'); o = np.zeros((N + SR, 2), np.float32); F = int(.030 * SR); up = np.sin(np.linspace(0, math.pi / 2, F))[:, None]
    for k, (t, a, b) in enumerate(PARTS[which]):
        x = m[max(0, int((a + BEAT) * SR)):int((b + BEAT) * SR) + F].copy(); x[:F] *= up; x[-F:] *= up[::-1]; i = int(t * SR); n = min(len(x), len(o) - i); o[i:i + n] += x[:n]
    for t, a, b, v, f in UNDER[which]: x = m[int((a + BEAT) * SR):int((b + BEAT) * SR)].copy(); q = np.arange(len(x)) / SR; x *= (v * np.sin(np.clip(np.minimum(q, q[-1] - q) / f, 0, 1) * math.pi / 2) ** 2)[:, None]; i = int(t * SR); o[i:i + len(x)] += x
    # the quietest passages come up a little, or on a phone's own loudspeaker nobody would hear them
    l = 20 * np.log10(smooth(np.sqrt((o ** 2).mean(1)), .5) + 1e-6); r = np.percentile(l[:N], 75); g = np.clip((r - 6 - l) * .72, 0, 17) - np.clip((l - r + 2) * .45, 0, 6); o *= 10 ** (smooth(g, .9) / 20)[:, None]
    t = np.arange(len(o)) / SR; db = np.zeros(len(o))
    for q, d in film['turn']: i = (t >= q[0]) & (t < q[-1]); db[i] = np.interp(t[i], q, d)
    n = len(o); M = 1 << int(np.ceil(np.log2(n))); h = np.fft.rfftfreq(M, 1 / SR)[:, None]; o = np.fft.irfft(np.fft.rfft(o, M, 0) * (1 - .24 * np.exp(-(np.log2(np.maximum(h, 1) / 210) / 1.1) ** 2)), M, 0)[:n]   # a little less of what is muddy
    save(o[:N], 'music.wav'); I = loudness('music.wav')[0]; o *= 10 ** ((-16 - I) / 20) * 10 ** (db / 20)[:, None]; made = {}; count = {}; fx = np.zeros_like(o); rng = np.random.default_rng(3)
    for at, kind, v in film['events']:
        if kind not in KINDS: continue   # a finger on glass makes no sound worth hearing
        names, s, cut = KINDS[kind]; k = count.get(kind, 0); count[kind] = k + 1; n = names[k % len(names)]
        if (n, cut) not in made: made[n, cut] = one(n, cut)
        x = made[n, cut]; i = int(at * SR)
        if i < 0 or i >= N: continue
        p = rng.uniform(-.25, .25); w = np.array([min(1, 1 - p), min(1, 1 + p)]); e = min(len(x), len(fx) - i); fx[i:i + e] += x[:e] * w * s * v * rng.uniform(.88, 1.)
    duck = 1 - .22 * np.clip(smooth(np.abs(fx).max(1), .12) / .05, 0, 1); x = (o * smooth(duck, .08)[:, None] + fx)[:N]; f = int(.9 * SR); x[-f:] *= np.linspace(1, 0, f)[:, None] ** 1.5
    save(x, 'mixed.wav'); I = loudness('mixed.wav')[0]; subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', 'mixed.wav', '-af', f'volume={-15 - I:.2f}dB,alimiter=limit=0.84:level=false:attack=3:release=60', '-ar', str(SR), '-c:a', 'pcm_s16le', path], check=True)
    print('%s: %.1f LUFS, range %.1f LU, peak %.1f dBFS' % ((path,) + loudness(path)), count)
