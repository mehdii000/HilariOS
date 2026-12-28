import bisect, math, subprocess, sys, os; import numpy as np; from PIL import Image; from gl import *; from post import *; from cut import boxes_cc, boxes_home
HERE = os.path.dirname(os.path.abspath(__file__)) + '/'; sys.path.insert(0, HERE + '..'); from stamps import stamps
TAU = math.tau
def cl(x, a=0., b=1.): return max(a, min(b, x))
def ease(x): x = cl(x); return x * x * x * (x * (x * 6 - 15) + 10)
def out(x, p=3.): return 1 - (1 - cl(x)) ** p
def spring(t, f=1.7, z=.62):
    if t <= 0: return 0.
    w = TAU * f; d = w * math.sqrt(1 - z * z); return 1 - math.exp(-z * w * t) * (math.cos(d * t) + z * w / d * math.sin(d * t))
def key(t, *k):
    """key(t, (time, value), ...): goes gently from one to the next; values may be lists"""
    if t <= k[0][0]: return k[0][1]
    for (a, u), (b, v) in zip(k, k[1:]):
        if t < b: e = ease((t - a) / (b - a)); return tuple(p + (q - p) * e for p, q in zip(u, v)) if isinstance(u, (tuple, list)) else u + (v - u) * e
    return k[-1][1]
def turn(yaw=0., pitch=0., roll=0.):
    a, b, c = (math.radians(v) for v in (yaw, pitch, roll)); Y = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]]); X = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]]); Z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]); return Y @ X @ Z
def look(at, to, roll=0.):
    f = np.subtract(to, at).astype(float); f /= np.linalg.norm(f); r = np.cross(f, (math.sin(roll), math.cos(roll), 0)); r /= np.linalg.norm(r); return dict(cam=tuple(at), cr=tuple(r), cu=tuple(np.cross(r, f)), cf=tuple(f))
def place(b): x, y, w, h, r = b[:5]; return (x + w / 2 - 540) / 1000, (1200 - y - h / 2) / 1000, w / 2000, h / 2000, r / 1000
TORN = set()   # single broken pictures in the recordings, (scene, number): the one before is shown instead
class Clip:
    def __init__(s, n):
        s.n = n; t = stamps(f'rec/{n}.mp4'); s.touch = []; z = None
        for l in open(f'rec/{n}.log'):
            k = l.split()
            if k[0] == 'scene' and z is None: z = int(k[1])
            if k[0] == 'touch' and z: s.touch.append(((int(k[1]) - z) / 1e9, k[2], float(k[3]), float(k[4])))
            if k[0] == 'end': s.long = (int(k[1]) - z) / 1e9
        s.t = [(q - z) / 1e9 for q in t]; s.i = -1; s.p = None; s.pic = None; s.tt = [x[0] for x in s.touch]
    def at(s, q):
        n = max(0, bisect.bisect_right(s.t, q) - 1); n -= (s.n, n) in TORN
        if s.pic is None: s.pic = Picture(1080, 2400, GL_SRGB8_ALPHA8, 12)
        if s.p is None or n < s.i:
            if s.p: s.p.kill(); s.p.wait()
            s.p = subprocess.Popen(['ffmpeg', '-v', 'fatal', '-i', f'rec/{s.n}.mp4', '-map', '0:v', '-fps_mode', 'passthrough', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], stdout=subprocess.PIPE, bufsize=1 << 24); s.i = -1
        b = None
        while s.i < n:
            z = s.p.stdout.read(1080 * 2400 * 3)
            if len(z) < 1080 * 2400 * 3: break
            b = z; s.i += 1
        if b: s.pic.put(s.tidy(np.frombuffer(b, np.uint8).reshape(2400, 1080, 3)))
        return s.pic
    def tidy(s, p):
        """the status bar of the virtual phone lies higher than that of a phone: what looks out above the open island goes as the island comes"""
        if s.n == 'c' and 7.9 < s.t[max(0, s.i)] < 9.45:   # the line about the rotation lock from just before
            if s.calm is None: k = bisect.bisect_right(s.t, 9.6); s.calm = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', f'rec/{s.n}.mp4', '-vf', f'select=eq(n\\,{k}),crop=400:110:370:220', '-fps_mode', 'passthrough', '-frames:v', '1', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout, np.uint8).reshape(110, 400, 3)
            p = p.copy(); p[220:330, 370:770] = s.calm; return p
        if s.n not in 'ij': return p
        w = int((p[50, :, :].max(1) < 14).sum()); k = cl((w - 430) / 160)
        if k <= 0: return p
        p = p.copy(); r = np.linspace(0, 1, 1080)[None, :, None]; z = p[0:64]; flat = z[:, 8:9] * (1 - r) + z[:, 1071:1072] * r; m = (z.max(2) > 70) & ((np.arange(1080) < 200) | (np.arange(1080) > 880)); g = m.copy()
        for d in (1, 2, 3): g[d:] |= m[:-d]; g[:-d] |= m[d:]; g[:, d:] |= m[:, :-d]; g[:, :-d] |= m[:, d:]
        y = np.arange(64)[:, None]; g &= y < 46; p[0:64] = np.where(g[..., None], z * (1 - k) + flat * k, z); return p
    still = False; calm = None
    def finger(s, q):
        if s.still: return s.last
        q -= .034; s.last = s.where(q); return s.last
    def where(s, q):
        i = bisect.bisect_right(s.tt, q) - 1
        if i < 0: return (0, 0, 0, 0)
        z, w, x, y = s.touch[i]; a = 1. if w != 'up' else cl(1 - (q - z) / .16); return ((x - 540) / 1000, (1200 - y) / 1000, a, 1.)
class Stage:
    def __init__(s, W, H, sub):
        start(); s.W, s.H, s.sub = W, H, sub; s.sh = Shader(open(HERE + 'glass.glsl').read() + open(HERE + 'stage.frag').read()); s.calm = Shader(open(HERE + 'calm.frag').read()); s.back = Picture(1920, 1080, GL_RGBA16F, 11); s.gs = Shader(SOFT + 'out vec4 o;uniform sampler2D a;uniform vec2 res,dir;uniform float g;void main(){vec2 u=gl_FragCoord.xy/res;vec3 c=vec3(0);float w=0.;for(int i=-14;i<15;i++){float k=exp(-float(i*i)/98.);c+=min(texture(a,u+dir*float(i)*g/7./res).rgb,vec3(6.))*k;w+=k;}o=vec4(c/w,1);}'); s.half = [Picture(960, 540) for _ in range(2)]; s.pics = {}; s.clips = {}; s.still = False; s.post = Post(W, H); s.hdr = [Picture(W, H) for _ in range(2)]; s.none = Picture(4, 4, GL_RGBA8)
    def pic(s, n):
        if n not in s.pics: i = Image.open(n); s.pics[n] = Picture.of(np.ascontiguousarray(np.asarray(i.convert('RGBA' if i.mode == 'RGBA' else 'RGB'))))
        return s.pics[n]
    def clip(s, n, q):
        if n not in s.clips: s.clips[n] = Clip(n)
        return s.clips[n].pic if s.still and s.clips[n].pic else s.clips[n].at(q)   # one recorded picture for all moments of a picture: two of them would show everything double
    def scene(s, target, f, t, dt):
        """f(t) says how everything stands at the moment t; several moments make one picture, that is the blur of the movement"""
        s.still = Clip.still = False; base = f(t); s.still = Clip.still = True; s.calm.draw(s.back, res=(1920, 1080), t=base.get('calmT', t), look=int(base.get('mood', 0)), view=base.get('view', (0., 0., 1.))); g = base.get('defocus', 9.)
        if g > .3: glBindTexture(GL_TEXTURE_2D, s.back.id); glGenerateMipmap(GL_TEXTURE_2D); s.gs.draw(s.half[0], a=s.back, res=(960, 540), dir=(1., 0.), g=float(g)); s.gs.draw(s.half[1], a=s.half[0], res=(960, 540), dir=(0., 1.), g=float(g)); s.gs.draw(s.back, a=s.half[1], res=(1920, 1080), dir=(1., 0.), g=.7)
        glBindTexture(GL_TEXTURE_2D, s.back.id); glGenerateMipmap(GL_TEXTURE_2D)
        target.bind(); glClearColor(0, 0, 0, 0); glClear(GL_COLOR_BUFFER_BIT)
        sub = int(s.sub * base.get('fast', 1))
        for k in range(sub):
            u = f(t + (k + .5) / sub * dt * .35); j = ((k * .618034 + .31) % 1 - .5, (k + .5) / sub - .5); d = dict(lens=3., phones=1, fuse=.16, liqZ=.03, liqR=.10, glassy=1., lw=1.8, volI=-1, push=0., volA=(0., 0., 0., 0.), volB=(0., 0., 1., 0.), volW=(0., 0., 0.), volInk=(.05, .03, .06), sun=(0., 1., .5), useBase=0., backLod=0., backGain=.46, backSize=6.8, backAt=(0., 0.), keyL=1., power=1., bar=(0., 0., 0., 0.), tip=(0., 0., 0., 0.), away=(0., 0., 0.)); d.update({k: v for k, v in u.items() if k not in ('items', 'blobs', 'phone', 'view', 'mood', 'calmT', 'defocus', 'text', 'logo', 'fast')})
            ph = u.get('phone', [((0, 0, 0), (0, 0, 0))]); R = [turn(*a) for _, a in ph]; d.update(phones=len(ph) if u.get('phones', 1) else 0, pp=np.array([p for p, _ in ph]), rx=np.array([r[:, 0] for r in R]), ry=np.array([r[:, 1] for r in R]), rz=np.array([r[:, 2] for r in R]))
            it = u.get('items', []); bl = u.get('blobs', []); d.update(nItem=len(it), nBlob=len(bl))
            if it: d.update(itA=np.array([i[0] for i in it]), itB=np.array([i[1] for i in it]), itC=np.array([i[2] for i in it]))
            if bl: d['bl'] = np.array(bl)
            for n in ('scr0', 'scr1', 'scr2', 'base', 'face', 'sign'): d.setdefault(n, s.none)
            glEnable(GL_BLEND); glBlendColor(0, 0, 0, 1. / sub); glBlendFunc(GL_CONSTANT_ALPHA, GL_ONE); s.sh.draw(target, res=(s.W, s.H), jit=j, back=s.back, **d); glDisable(GL_BLEND)
def item(b, h=0., thick=.016, glass=None, scale=1., rest=0., dx=0., dy=0.):
    x, y, w, hh, r = place(b); g = (b[5] if len(b) > 5 else 1) if glass is None else glass; return (x + dx, y + dy, w * scale, hh * scale), (max(r * scale, .002), h, thick, g), (x, y, scale, rest)
def write(W, H, fps, path, crf=17, preset='medium'): return subprocess.Popen(['ffmpeg', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{W}x{H}', '-r', str(fps), '-i', '-', '-vf', 'format=yuv420p', '-c:v', 'libx264', '-preset', preset, '-crf', str(crf), '-color_primaries', 'bt709', '-color_trc', 'bt709', '-colorspace', 'bt709', '-movflags', '+faststart', path], stdin=subprocess.PIPE)
