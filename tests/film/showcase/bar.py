"""The volume bar, number for number as Volume.java moves it (springs, sizes, thresholds), so that it can be seen from very near in full sharpness. Bar([(time, 'key', +1 or -1) | (time, 'down' | 'move' | 'up', x, y)], first level)"""
import math, numpy as np; from PIL import Image, ImageDraw
PT = 2.75; GAP = 10 * PT; SIZE = [(47 * PT, 148 * PT), (7 * PT, 134 * PT), (58 * PT, 170 * PT)]; MOST = 15; STEP = 1 / 960
cl = lambda x: max(0., min(1., x))
class Spring:
    def __init__(s, r, z): s.x = s.v = s.to = 0.; s.tune(r, z)
    def tune(s, r, z): s.w = 2 * math.pi / r; s.z = z
    def set(s, x): s.x = s.to = x; s.v = 0.
    def step(s, h): s.v += (-s.w * s.w * (s.x - s.to) - 2 * s.z * s.w * s.v) * h; s.x += s.v * h
def waves(v): return 0 if v < .02 else 1 if v < .34 else 2 if v < .67 else 3
class Bar:
    def __init__(s, events, level=5 / 15, long=14.):
        N = dict(come=(.38, .76), deep=(.32, .82), along=(.32, .82), level=(.22, 1), over=(.34, .46), out=(.26, 1), glow=(.24, .8)); S = {k: Spring(*v) for k, v in N.items()}; ev = sorted(events, key=lambda e: e[0]); state = -1; mode = None; at = level; leave = 1e9; ready = 1e9; base = frm = 0.; open_ = False; s.t = []; s.v = []; s.tick = []; w = [0., 0., 0.]; i = 0
        def go(n):
            nonlocal state
            S['come'].tune(.38, .76); S['come'].to = 1.
            if n == state: return
            first = state < 0; state = n; r, z = (.30 if n == 2 else .34), (.8 if first else .92 if n == 1 else .72)
            for k, x in (('deep', SIZE[n][0]), ('along', SIZE[n][1])): S[k].tune(r, z); S[k].to = x
            S['glow'].to = 1. if n == 2 else 0.
        for n in range(int(long / STEP)):
            t = n * STEP
            while i < len(ev) and ev[i][0] <= t:
                e = ev[i]; i += 1
                if e[1] == 'key':
                    if not open_:
                        for q in S.values(): q.set(0.)
                        S['deep'].set(SIZE[0][0] * .7); S['along'].set(SIZE[0][1] * .9); S['level'].set(at); open_ = True; ready = t + .06; state = -1
                    at = cl(at + e[2] / MOST); go(0 if state < 0 else 1); S['level'].tune(.22, 1); S['level'].to = at; leave = t + 1.5; s.tick.append((t, 'key'))
                elif e[1] == 'down': mode = 'press'; frm = -e[3]; base = S['level'].to; leave = 1e9; go(2)
                elif e[1] == 'move' and mode:
                    a = -e[3] - frm
                    if mode == 'press' and abs(a) > 8: mode = 'slide'; frm += math.copysign(8, a); a = -e[3] - frm
                    if mode == 'slide':
                        v = base + a / SIZE[2][1]; to = cl(v); past = v - to; S['over'].tune(.06, 1); S['over'].to = math.copysign(.16 * abs(past) / (abs(past) + .5), past) if past else 0.
                        if to != S['level'].to and to in (0., 1.): s.tick.append((t, 'end'))
                        S['level'].tune(.05, 1); S['level'].to = to
                elif e[1] == 'up' and mode:
                    if mode == 'slide': S['level'].tune(.18, 1); at = round(S['level'].to * MOST) / MOST; S['level'].to = at
                    mode = None; S['over'].tune(.34, .46); S['over'].to = 0.; go(0); leave = t + 1.4
            if t >= leave and open_: S['come'].tune(.30, 1); S['come'].to = 0.; leave = 1e9
            if open_:
                for k, q in S.items():
                    if k != 'come' or t >= ready: q.step(STEP)
                if S['come'].to == 0. and S['come'].x < .01 and state >= 0: open_ = False
            k = waves(S['level'].to); w = [x + ((1. if j < k else 0.) - x) * STEP * 14 for j, x in enumerate(w)]
            if n % 4 == 0: s.t.append(t); s.v.append([S[k].x if open_ else 0. for k in N] + [1. if open_ else 0.] + w)
        s.v = np.array(s.v); s.t = np.array(s.t)
    def at(s, t): i = cl(t / s.t[-1]) * (len(s.t) - 1); a = int(i); b = min(a + 1, len(s.t) - 1); return s.v[a] + (s.v[b] - s.v[a]) * (i - a)
    def look(s, t):
        """None, or: rectangle on the screen, edge of the filled part, how visible, glow, the symbol (x, y, size, how visible), its waves"""
        come, deep, along, level, over, out, glow, there, *w = s.at(t)
        if there < .5 or come < .002: return None
        d = deep * (1 - .40 * min(1, abs(over) * 2.4)); x = -GAP + (1 - come) * (deep + GAP + 24) + out; r = [x - d + (d - deep) / 2, -along / 2, x + (d - deep) / 2, along / 2]
        if over > 0: r[1] -= along * over
        else: r[3] -= along * over
        v = cl(level); W = r[2] - r[0]; a = cl(come * 3); z = SIZE[0][0]; m = cl((W - .64 * z) / (.28 * z)) * a; return [r[0] + 1080, r[1] + 720, r[2] + 1080, r[3] + 720], r[3] - v * (r[3] - r[1]) + 720, a, cl(glow), ((r[0] + r[2]) / 2 + 1080, r[3] - (W * .52 + 6) + 720, max(.9 * z, min(deep, W * 1.2)) * .60, m), w
def symbol(n=640, mute=False):
    """the loudspeaker in red, its three waves in green, blue and alpha, as Signs.java draws them on a square of 96; mute: with the small cross instead"""
    K = n * 2 / 96; o = []; new = lambda: Image.new('L', (n * 2, n * 2)); P = lambda *v: [(v[i] * K, v[i + 1] * K) for i in range(0, len(v), 2)]; i = new(); d = ImageDraw.Draw(i); q = P(12, 38, 25, 38, 43, 23, 43, 73, 25, 58, 12, 58); d.polygon(q, fill=255); d.line(q + q[:2], fill=255, width=round(5 * K), joint='curve')
    for x, y in q: d.ellipse((x - 2.5 * K, y - 2.5 * K, x + 2.5 * K, y + 2.5 * K), fill=255)
    if mute:
        for x0, y0, x1, y1 in ((58, 39, 76, 57), (76, 39, 58, 57)):
            d.line(P(x0, y0, x1, y1), fill=255, width=round(6 * K))
            for x, y in P(x0, y0, x1, y1): d.ellipse((x - 3 * K, y - 3 * K, x + 3 * K, y + 3 * K), fill=255)
    o.append(i)
    for k in range(3):
        i = new(); d = ImageDraw.Draw(i); r = 18 + k * 13; d.arc([(40 - r - 3) * K, (48 - r - 3) * K, (40 + r + 3) * K, (48 + r + 3) * K], -36, 36, fill=255, width=round(6 * K))
        for g in (-36, 36): x, y = (40 + r * math.cos(math.radians(g))) * K, (48 + r * math.sin(math.radians(g))) * K; d.ellipse((x - 3 * K, y - 3 * K, x + 3 * K, y + 3 * K), fill=255)
        o.append(i)
    return Image.merge('RGBA', [x.resize((n, n), Image.LANCZOS) for x in o])
if __name__ == '__main__':
    import sys, subprocess; from stamps import stamps
    t0 = None; ev = []; L = [l.split() for l in open('rec/v.log')]; t0 = int(L[0][1])
    for k in L:
        if k[0] == 'touch': ev.append(((int(k[1]) - t0) / 1e9 + .02, k[2], float(k[3]), float(k[4])))
    lag = float(sys.argv[1]) if len(sys.argv) > 1 else .10; ev += [(x + lag, 'key', 1) for x in (.60, 1.59, 1.87, 2.15)]; b = Bar(ev); T = [(q - t0) / 1e9 for q in stamps('rec/v.mp4')]
    p = subprocess.Popen(['ffmpeg', '-v', 'fatal', '-i', 'rec/v.mp4', '-map', '0:v', '-fps_mode', 'passthrough', '-vf', 'crop=260:760:820:340', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], stdout=subprocess.PIPE); bg = None; o = []
    for n, t in enumerate(T):
        z = p.stdout.read(260 * 760 * 3)
        if len(z) < 260 * 760 * 3: break
        z = np.frombuffer(z, np.uint8).reshape(760, 260, 3).astype(int)
        if bg is None: bg = z
        lit = (z.min(2) > 232); row = lit.sum(1); r = b.look(t)
        if t < .4 or t > 9: continue
        got = None
        if row.max() > 8: ys = np.nonzero(row > row.max() * .5)[0]; xs = np.nonzero(lit[ys[len(ys) // 2]])[0]; got = (xs[0] + 820, xs[-1] + 821, ys[0] + 340, ys[-1] + 341)
        if n % 12 == 0 or (n % 3 == 0 and t < 1.2): o.append((round(t, 2), got, r and tuple(round(v) for v in (r[0][0], r[0][2], r[1], r[0][3]))))
    for x in o: print(*x)
    symbol().getchannel('R').save('fr.png')
