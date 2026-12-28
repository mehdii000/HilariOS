"""film.py short|long <width> <height> <moments per picture> <out.mp4> [from] [to] [fps]: both films, every picture made on the graphics chip"""
from stage import *; from bar import Bar, waves
LOGO = SOFT + '''out vec4 o;uniform sampler2D art,back;uniform vec2 res,mid;uniform float size,t,wob,a;
void main(){vec2 p=(gl_FragCoord.xy-mid*res)/res.y/size;p.x+=wob*.10*sin(p.y*5.+t*13.)*(p.y+.6);p.y*=1.+wob*.22*sin(t*11.);p.x*=1.-wob*.16*sin(t*11.);
 vec2 u=p+.5;u.y=1.-u.y;if(u.x<0.||u.y<0.||u.x>1.||u.y>1.)discard;vec4 c=texture(art,u);vec2 e=vec2(.012,0);vec2 n=vec2(soft(art,u+e,4.).a-soft(art,u-e,4.).a,soft(art,u+e.yx,4.).a-soft(art,u-e.yx,4.).a);vec3 b=texture(back,gl_FragCoord.xy/res-n*vec2(.10,-.10)).rgb;
 o=vec4(c.rgb*1.04+b*.16,c.a*a);}'''
# what lies behind the panes: the wallpaper, and two pages that glide across it
UNDER = SOFT + '''out vec4 o;uniform sampler2D wall,pages,cc;uniform vec2 res;uniform float go,L,dim,k;
void main(){vec2 u=gl_FragCoord.xy/res;vec4 p=soft(pages,vec2((u.x+(u.y>.842?0.:go))*.5,u.y),L);vec3 c=soft(wall,u,L).rgb*(1.-p.a)+p.rgb;float l=dot(c,vec3(.3,.59,.11));c=(l+(c-l)*1.12)*dim;o=vec4(mix(texture(cc,u).rgb,c,k),1);}'''
IT = {n: (boxes_cc() if n == 'cc' else boxes_home(n)) for n in ('cc', 'home', 'full')}
FULL = 4.30
def near(p):
    """the camera looks at a place on the phone: (yaw, pitch, roll, distance, x, y on the phone, where on the picture: 0 = middle, .5 = right edge)"""
    yaw, pitch, roll, z, px, py, at = p; P = turn(yaw, pitch, roll) @ np.array((px, py, .054)); x = P[0] - at * 3.5556 * z / 3.; return dict(phone=[((0, 0, 0), (yaw, pitch, roll))], **look((x, P[1], P[2] + z), (x, P[1], P[2])))
def words(t, t0, t1, title, *sub, x=.17, y=.49, size=.088, small=.036, gap=.056, lead=.066):
    return [('w', t, t0, t1, title, x, y, size, True)] + [('w', t, t0 + .14 + .08 * i, t1, l, x + .003, y + lead + gap * i, small, False) for i, l in enumerate(sub)]
def finger(*k):
    """a finger's way: (time, x, y) ... from down to up, 120 moments a second"""
    a, b = k[0][0], k[-1][0]; n = int((b - a) * 120); o = [(a, 'down', *k[0][1:])]; return o + [(a + (b - a) * i / n, 'move', *key(a + (b - a) * i / n, *((t, (x, y)) for t, x, y in k))) for i in range(1, n)] + [(b, 'up', *k[-1][1:])]
class Film:
    def __init__(s, W, H, sub): s.g = Stage(W, H, sub); s.logo = Shader(LOGO); s.art = s.g.pic(HERE + 'drop.webp'); s.sfx = []; s.wrong = []; s.page = Shader(UNDER); s.under = Picture(540, 1200, GL_RGBA16F, 11); s.loud = []
    # ---- the shots. t = seconds since the shot began ----
    def birth(s, long, end, a0=.35):
        def f(t):
            g = s.g; land = (.42, .74, 1.02); X = (0., -.20, .24); Rr = (.100, .078, .086); W_ = (.16, .33, .497); by = -.99; bl = []; w = h = 0.; jig = 0.
            for i, (z, x, r) in enumerate(zip(land, X, Rr)):
                f0 = z - .42
                if t < f0: continue
                if t < z: u = (t - f0) / .42; y = by + .06 + .80 * (1 - u * u); bl.append((x, y, r * out((t - f0) / .12), 1 - .10 * u))
                else:
                    q = t - z; k = spring(q, 2.8, .58); w += (W_[i] - (W_[i - 1] if i else 0)) * k; h += (.104 if i == 0 else .0165) * k; jig += .016 * math.exp(-6.5 * q) * math.sin(21 * q)
                    if q < .26: bl.append((x, by + .06 - .05 * q / .26, r * (1 - ease(q / .26)), 1.))
            up = ease((t - 1.05) / 1.0); pop = t - 1.45; items = []; bar = (0., by - jig * .6, max(w + jig * .4, 0.), max(h - jig, 0.)) if t > land[0] else (0., 0., 0., 0.)
            if pop > 0:
                bar = (0., 0., 0., 0.); bl = []
                for i, b in enumerate(IT['home']):
                    dh = .022 * (1 - ease(pop / 1.4)) + .002
                    if i == 0: items.append(item(b, dh, .010, rest=ease((pop - 1.5) / .35))); continue
                    d = .06 + .06 * (i - 1) if i < 5 else .42 + .035 * (i - 5); k = spring(pop - d, 1.9, .72)
                    if k <= .02: continue
                    items.append(item(b, (.003 if b[5] else .010 + (dh if i < 5 else 0)) + (.08 if i < 5 else .20) * (1 - min(1., out((pop - d) / .8, 3))), .012 if b[5] else .010, scale=max(.02, k), rest=ease((pop - 1.5) / .35)))
            z = key(t, (0, 1.9), (.9, 1.62), (1.75, 1.70), (3.1, end[3])); y = key(t, (.9, by + .10), (1.75, by + .13), (3.1, end[5])); r = ease((t - 1.6) / 1.5); p = (end[0] * r, end[1] * r - 7 * math.sin(math.pi * r), end[2] * r, z, end[4] * r, y, end[6] * r)
            d = near(p); d.update(away=(0., -3.3 * (1 - up), -.4 * (1 - up)), phones=1 if t > 1.0 else 0, blobs=bl, bar=bar, items=items, liqZ=.05, liqR=.13, lw=key(t, (0, 2.4), (1.4, 2.4), (2.2, 1.8)), scr0=g.pic('home_base.png'), base=g.pic('eve0.jpg'), face=g.pic('home_face.png'), useBase=1 - ease((pop - 1.0) / .4), fast=3 if t < 1.6 else 1, glassy=.3, defocus=key(t, (1.0, 1.5), (2.4, 11.)), backGain=key(t, (0, .0), (.35, .80), (1.2, .80), (2.6, .46)), sun=(math.sin(t * .8 + .3) * .5, .75, .7))
            if pop >= 1.45: d.update(scr0=g.clip('a', .05), base=g.pic('home_base.png'), useBase=1.)
            if t >= 3.45: q = t - long + s.a0; d.update(items=[], useBase=0., scr0=g.clip('a', max(.05, q)), tip=g.clips['a'].finger(q))
            d['text'] = words(t, 2.16, 99, 'HilariOS', 'Liquid glass. On Android.', size=.118, small=.044, lead=.082); return d
        s.a0 = a0; return f
    def play(s, n, q0, path, title=None, sub=(), side=1, speed=1., t0=.10, t1=99, mood=0, tip=True, x=None, **more):
        """a recording on the phone; path = (time, where the camera stands) ..."""
        def f(t):
            q = q0(t) if callable(q0) else q0 + t * speed; m = n(t) if callable(n) else n; d = dict(scr0=s.g.clip(m, q), tip=s.g.clips[m].finger(q) if tip else (0, 0, 0, 0), mood=mood, sun=(.3, .8, .5), text=words(t, t0, t1, title, *sub, x=x or (.17 if side > 0 else 1.13)) if title else [], **near(key(t, *path))); d.update(more); return d
        f.taps = (n, q0, speed); return f
    def cc(s, long, title, sub, back, part=0):
        """pulled down for real, then the panes leave the screen and the pages glide past behind them"""
        L = 2.0; out_ = long - 1.5 if back else 99.
        K = [(0, (-10., -3., 1., FULL, 0., 0., .24)), (1.0, (-10., -3., 1., 4.1, 0., .03, .24)), (3.0, (-15., -10., 1.5, 1.92, -.02, .50, .214))] + ([(5.6, (-13., -9., 1.5, 1.90, -.02, .48, .214)), (7.6, (-8., -6., 1., 1.92, 0., .33, .214)), (8.7, (-8., -5., 1., 1.92, 0., .33, .214)), (long, (-14., -4., 1., 1.90, .20, .20, -.13))] if back else [(long, (-10., -8., 1., 1.88, 0., .46, .214))])
        cut = 5. if back else 4.; slides = ((2.7, 1.), (4.9, 0.), (5.0, 0.), (7.4, 1.)) if back else ((2.4, 1.), (3.9, 0.), (4.0, 0.), (6.2, 1.))
        M = [(cut, (-30., -20., 4., .62, .03, .455, .02)), (cut + 2, (-12., -24., 2., .58, .07, .445, .02))]; go = (0., cut, cut + 2)[part]
        def f(t):
            t += go; g = s.g; q = .30 + t; up = t - L; g.clip('c', min(q, 2.60)); rest = ease((t - out_) / .9); d = dict(scr0=g.clips['c'].pic, tip=g.clips['c'].finger(q) if t < 1.95 else (0, 0, 0, 0), glassy=1., sun=(math.sin(t * .55 - .9) * .62, .80, .50), lw=key(t, (2.0, 1.8), (3.0, 1.15), (out_, 1.15), (long, 1.8)), **near(key(t, *(M if part == 1 else K))))
            if up > 0 and rest < 1:
                it = []
                for b in IT['cc']:
                    cx, cy = b[0] + b[2] / 2, b[1] + b[3] / 2; dl = .00035 * math.hypot(cx - 540, cy - 700); k = spring(up - dl, 1.3, .74) * (1 - rest); it.append(item(b, max(0., (.026 + .003 * math.sin(t * 1.1 + cy * .0022)) * k), .0085, rest=1 - ease((up - dl) / .22) if rest <= 0 else ease((rest - .8) / .2)))
                slide = key(t, *slides); k = ease((up - .10) / .8) * (1 - ease((t - out_ + .5) / .7))
                s.page.draw(s.under, wall=g.pic('eve0.jpg'), pages=g.pic('pages.png'), cc=g.pic('cc_base.png'), res=(540., 1200.), go=float(slide), L=2.0 if part == 1 else 2.9, dim=.66 if part == 1 else .54, k=float(k)); glBindTexture(GL_TEXTURE_2D, s.under.id); glGenerateMipmap(GL_TEXTURE_2D); d.update(items=it, face=g.pic('cc_face_%d.png' % round(7 * min(ease(up / .35), 1 - ease((rest - .55) / .4)))), base=s.under, useBase=ease(up / .15) if rest <= 0 else 1.)
            d['text'] = [] if part else [('w', t, .6 + .1 * i, long - 1.1 if back else 99, l, .17, .44 + .084 * i, .074, True) for i, l in enumerate(title)] + [('w', t, 3.0 + .08 * i, long - 1.1 if back else 99, l, .173, .44 + .084 * len(title) - .014 + .05 * i, .034, False) for i, l in enumerate(sub)]; return d
        return f
    def volume(s, long, ev, path, keys, level):
        """the bar from very near: drawn here with the numbers of the app, over a recorded page"""
        b = Bar(ev, level, long + .5); touch = [e for e in ev if e[1] != 'key']; tt = [e[0] for e in touch]
        def f(t):
            g = s.g; d = dict(scr0=g.pic('mus.png'), sign=g.pic('sign.png'), glassy=1., lw=1.05, sun=(-.35 + .12 * t, .85, .55), backLod=0., text=words(t, .12, 99, 'Volume', 'Press the keys, or drag.', 'It gives a little at the ends.', x=1.02), **near(key(t, *path)))
            if not Clip.still:
                i = bisect.bisect_right(tt, t - .034) - 1; f.tip = (0, 0, 0, 0) if i < 0 else ((touch[i][2] - 540) / 1000, (1200 - touch[i][3]) / 1000, 1. if touch[i][1] != 'up' else cl(1 - (t - .034 - touch[i][0]) / .16), 1.)
            d['tip'] = f.tip; d['push'] = max([0.] + [ease((t - k + .05) / .05) * (1 - ease((t - k - .07) / .10)) for k in keys]); r = b.look(t)
            if r:
                (x0, y0, x1, y1), edge, a, glow, (sx, sy, sz, m), w = r; come = b.at(t)[0]; h = .0015 + .013 * ease((come - .8) / .2) * ease((x1 - x0 - 24) / 70); d.update(items=[item((x0, y0, x1 - x0, y1 - y0, (x1 - x0) / 2, 1), h, .006)], volI=0, volA=(((1200 - edge) / 1000), 0., (1200 - f.spot(t)) / 1000 if glow > .01 else 0., 0.)); d['volA'] = (d['volA'][0], glow, d['volA'][2], 0.); d.update(sign=g.pic('sign.png' if waves(b.at(t)[3]) else 'sign0.png'), volB=((sx - 540) / 1000, (1200 - sy) / 1000, sz / 1000, m), volW=tuple(w), volInk=(.105, .032, .100))
            return d
        def spot(t): i = bisect.bisect_right(tt, t) - 1; return touch[max(0, i)][3]
        f.spot = spot; f.tip = (0, 0, 0, 0); f.bar = b; return f
    def three(s, long, facts=False, mood=0):
        """three looks; the two at the sides come out from behind the one in the middle"""
        L = ('No root.', 'No account.', 'No internet access.'); X = (.500, .889, 1.278)
        def f(t):
            g = s.g; k = [spring(t - .10 - .08 * i, 1.1, .80) for i in range(2)]; u = t / long; y = -.12 if facts else 0.; d = look((.16 * math.sin(t * .5 - .5), .18 + y, 5.35 - .25 * u), (0, y, 0)); ph = [((0., 0., .45), (-7. + 10 * u, -2., 0.))] + [((-1.34 * k[0], 0, -.30), (26 - 3 * u, -2, 0)), ((1.34 * k[1], 0, -.30), (-26 + 3 * u, -2, 0))]
            return dict(phone=ph, scr0=g.pic('look0.png'), scr1=g.pic('look1.png'), scr2=g.pic('look2.png'), mood=mood, sun=(.4, .8, .6), text=[('w', t, .55 + .5 * i, 99, l, X[i], .945, .043, True, .5) for i, l in enumerate(L)] if facts else [], **d)
        return f
    def end(s, t):
        k = spring(t - .36, 2.6, .80); return dict(phones=0, defocus=key(t, (0, 2.), (2.0, 7.)), backGain=key(t, (0, .80), (2.0, .50)), backSize=6., view=(-.42, 0., 1.), calmT=t + 60, logo=(.5, .60, .44 * (.86 + .14 * k), t, .22 * math.exp(-9. * max(0, t - .4)) * (t > .4), ease((t - .34) / .14)), **look((0, 0, 5.), (0, 0, 0)), text=[('w', t, .60, 99, 'HilariOS', .889, .806, .112, True, .5), ('w', t, .85, 99, 'Free and open source. For Android.', .889, .884, .044, False, .5)])
    # ---- putting it together ----
    def plan(s, which):
        P = s.play; S = []; T = 0.; HOME = (-14., -4., 1.5, FULL, 0., 0., .24)
        def add(long, f, how='cut', snd=()):
            nonlocal T; S.append((T, T + long, f, how)); s.sfx += [(T + a, k, v) for a, k, v in snd]
            if hasattr(f, 'taps'):
                n, q0, sp = f.taps
                for i in range(int(long * 100)):   # every touch of the recording is heard, very quietly
                    t = i / 100; m, q = (n(t) if callable(n) else n), (q0(t) if callable(q0) else q0 + t * sp); u = q0(t + .01) if callable(q0) else q + .01 * sp
                    s.sfx += [(T + t, 'touch', 1.) for z in s.g.clips.setdefault(m, Clip(m)).touch if z[1] == 'down' and q <= z[0] < u]
            if hasattr(f, 'bar'): s.loud.append((T, T + long, f.bar)); s.sfx += [(T + a, 'key' if k == 'key' else 'touch', 1.) for a, k in f.bar.tick] + [(T + e[0], 'touch', 1.) for e in f.ev if e[1] == 'down']
            T += long
        born = [(.42, 'drop1', 1.), (.74, 'drop2', .8), (1.02, 'drop3', .9), (1.05, 'air', .8)]; lift = [(2.0, 'bowl', 1.)]
        def vol(long, ev, keys, path, level): f = s.volume(long, ev, path, keys, level); f.ev = ev; return f
        VZ = lambda e: [(0, (-21., -5., 1.5, 1.02, .46, .47, -.09)), (1.7, (-19., -5., 1.5, 1.27, .44, .435, -.09)), (e, (-12., -3., .5, 1.22, .44, .435, -.09))]
        Y = lambda e: [(0, (-9., -4., 1., 2.90, 0., -.37, .22)), (e, (3., -3., 0., 2.76, 0., -.37, .22))]
        home = [(0, HOME), (1.9, (-9., -4., 1., 4.0, 0., .02, .24)), (3.1, (6., -4., -1., 2.9, 0., .20, .21)), (4.6, (8., -4., -1., 2.8, 0., .16, .21)), (8., (-5., -3., 0., 3.0, 0., .02, .21))]
        if which == 'short':
            add(4, s.birth(4., HOME, .50), snd=born); add(4, P('a', .50, [(0, HOME), (1.9, (-9., -4., 1., 4.0, 0., .02, .24)), (3.0, (5., -4., -1., 3.0, 0., .18, .21)), (4, (6., -4., -1., 2.95, 0., .16, .21))], 'Home', ('Open an app,', 'throw it back.')))
            add(2, P('a', 5.62, [(0, (-9., -3., 1., 3.05, 0., .13, .22)), (2, (-3., -2., 0., 3.20, 0., .10, .22))], 'Home', ('Even halfway', 'through.'), t0=-9)); G = ('Colour', 'through glass.'); add(4, s.cc(6., G, (), False), snd=lift); add(2, s.cc(6., G, (), False, 1))
            k = [.35, .95, 1.17]; add(5, vol(5., [(a, 'key', 1) for a in k] + finger((1.75, 1038, 700), (1.93, 1000, 700), (2.60, 996, 398), (2.85, 996, 398), (3.65, 996, 1112), (3.85, 996, 1112), (4.35, 996, 700), (4.50, 996, 700)), k, VZ(5.), 6 / 15))
            add(4, P('i', lambda t: .50 + t if t < 1. else 3.95 + t if t < 1.8 else 4.40 + t, [(0, (8., 2., -1., 1.66, 0., .97, .145)), (4, (-4., 1., 0., 1.58, 0., .95, .145))], 'Island', ('Messages, music, timers.',), t0=.05)); add(4, P('y', 5.35, Y(4), 'Icon Styles', ('Any colour. Every app.',), t0=.05)); add(3, s.three(3.)); add(5, s.end, 'iris')
        else:
            add(6, s.birth(6., HOME), snd=born); add(8, P('a', .35, home, 'Home', ('Open an app, throw it back.', 'Even halfway through.')))
            add(3, P('f', lambda t: -.25 + t, [(0, (7., -3., -1., 2.10, -.06, .08, .21)), (3, (-3., -2., 0., 1.95, -.04, .12, .21))], 'Folders')); add(5, P('e', 1.35, [(0, (-9., -5., 1., 2.0, 0., .44, .22)), (5, (3., -3., 0., 1.88, 0., .42, .22))], 'Arrange', ('Drop one on another', 'and it is a folder.')))
            G = (10., ('Colour', 'through glass.'), ('Every pane takes on', 'what lies behind it.'), True); add(5, s.cc(*G), snd=lift); add(2, s.cc(*G, 1), snd=[(.4, 'hum', .7)]); add(3, s.cc(*G, 2)); C = 'Control Centre'; more = ('Hold anything', 'for more.')
            add(3, P('c', 2.92, [(0, (-14., -4., 1., 1.42, .24, .19, -.13)), (3, (-8., -3., .5, 1.34, .24, .19, -.13))], C, ('It stretches,', 'and springs back.'), x=1.07, t0=0.)); add(2, P('c', 8.15, [(0, (12., -3., -1., 2.30, 0., .42, -.17)), (2, (8., -2., -1., 2.20, 0., .40, -.17))], C, more, x=1.07, t0=-9)); add(2, P('c', 10.98, [(0, (8., -2., -1., 2.20, 0., .40, -.17)), (.65, (9., -3., -1., 2.50, 0., .05, -.17)), (2, (12., -2., -1., 2.42, 0., .03, -.17))], C, more, x=1.07, t0=-9))
            k = [.45, 1.30, 1.52, 1.74]; add(6, vol(6., [(a, 'key', 1) for a in k] + finger((2.45, 1038, 700), (2.63, 1000, 700), (3.35, 996, 430), (3.65, 996, 430), (4.45, 996, 1142), (4.68, 996, 1142), (5.20, 996, 731), (5.38, 996, 731)), k, VZ(6.), 6 / 15))
            add(4, P('t', 1.45, [(0, (9., 2., -1., 1.85, 0., .92, .18)), (.9, (7., 2., -1., 1.62, 0., .97, .18)), (4, (-2., 1., 0., 1.58, 0., .97, .18))], 'Timer', ('Turn the dial.',)), snd=[(1.10 + .62 * (i / 13) ** .9 + .16, 'tick', .8) for i in range(14)])
            I = lambda a, b: [(0, (a, 2., -1., 1.66, 0., .97, .145)), (3, (b, 1., 0., 1.60, 0., .96, .145))]; add(3, P('i', lambda t: .45 + t if t < 1.7 else 2.75 + t, I(8., 2.), 'Island', ('Messages look in,', 'and leave by themselves.')), snd=[(.45, 'ring', 1.)]); add(3, P('i', 6.10, I(2., -5.), 'Island', ('Music is one', 'long press away.'), t0=-9))
            add(5, P('k', .75, [(0, (-10., -3., 1., 3.8, 0., 0., .23)), (1.4, (-8., -3., 1., 3.1, 0., 0., .21)), (5, (6., -3., -1., 3.0, 0., .02, .21))], 'App Switcher', ('Swipe up and hold.', 'Flick a card away.'))); add(3, P('s', 1.45, [(0, (6., -3., -1., 2.6, 0., .32, .21)), (3, (-3., -2., 0., 2.4, 0., .38, .21))], 'Search', ('Apps, settings, contacts.', 'All on the phone itself.')))
            add(5, P('y', 3.40, Y(5), 'Icon Styles', ('Default, Dark, Clear, Tinted.', 'For every app.'))); add(3, P('w', 2.75, [(0, (6., -3., -1., 3.75, 0., 0., .23)), (3, (-4., -3., 0., 3.55, 0., 0., .23))], 'Wallpapers', ('Seen on your own', 'home screen first.'), speed=1.12)); add(3, P('l', 2.70, [(0, (-7., -3., 1., 3.1, 0., .12, .22)), (3, (3., -2., 0., 2.6, 0., .32, .21))], 'App Library', ('Every app, sorted by itself.',)))
            add(4, s.three(4., True)); add(5, s.end, 'iris')
        s.shots = S; s.long = T; return s
    def picture(s, T, fps):
        g = s.g; i = max(k for k, x in enumerate(s.shots) if x[0] <= T + 1e-6); a, b, _, how = s.shots[i]; t = T - a; IR = .55; dt = 1 / fps
        def shot(k, tt, target):
            at, x = s.shots[k][0], s.shots[k][2]; h = lambda v: dict(dict(calmT=at * .5 + v * .5), **x(v)); g.scene(target, h, tt, dt); Clip.still = True; d = x(tt); Clip.still = False
            if 'logo' in d:
                def over(target, z=d['logo']): lx, ly, sz, lt, wb, al = z; glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); s.logo.draw(target, art=s.art, back=g.back, res=(g.W, g.H), mid=(lx, ly), size=float(sz), t=float(lt), wob=float(wb), a=float(al)); glDisable(GL_BLEND)
                s.over = over
            return d['text']
        s.over = None; fade = ease(T / .35) * (1 - ease((T - s.long + .7) / .7)); G = dict(seed=T % 1, fade=fade, glow=.055, vig=.60)
        if how == 'iris' and t < IR and i: shot(i - 1, T - s.shots[i - 1][0], g.hdr[0]); w = shot(i, t, g.hdr[1]); u = t / IR; g.post.finish(g.hdr[0], g.hdr[1], r=1.25 * u ** 1.9, at=(.5, .56), over=s.over, **G); vis = ease((u - .55) / .4)
        else: w = shot(i, t, g.hdr[1]); g.post.finish(g.hdr[1], over=s.over, **G); vis = 1.
        left = b - T; same = lambda x: i + 1 < len(s.shots) and s.shots[i + 1][3] == 'cut' and any(y[4] == x[4] and y[2] < -1 for y in s.shots[i + 1][2](0.)['text'])
        nxt = [y[4] for y in s.shots[i + 1][2](0.)['text'] if y[2] < -1] if left < .2 and i + 1 < len(s.shots) else []
        for x in w:
            _, tt, t0, t1, l, px, py, size, bold = x[:9]; anchor = x[9] if len(x) > 9 else 0.; u = cl((tt - t0) / .45); v = 1 - ease((tt - t1) / .3); e = out(u, 4); al = ease(u * 1.5) * v * vis * (1. if l in nxt else ease(left / .14) if i + 1 < len(s.shots) else fade) * (1. if bold else .76)
            if al > 0: g.post.text(l, px, py + .022 * (1 - e), size, al, 3.0 * (1 - e) + 3. * (1 - v), bold, anchor=anchor)
        return g.post.out.get()
    def sure(s, T, fps):
        """a graphics chip under load leaves a wrong square in one picture of thousands: so every picture is drawn twice, and if they differ, a third one decides"""
        a, b = (np.array(s.picture(T, fps)) for _ in range(2)); d = np.abs(a.astype(np.int16) - b).max()
        if d <= 6: return a
        s.wrong.append((round(T, 3), int(d))); return np.median(np.stack([a, b, np.array(s.picture(T, fps))]), 0).astype(np.uint8)
if __name__ == '__main__':
    which, W, H, sub, path = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]; F = Film(W, H, sub).plan(which); t0 = float(sys.argv[6]) if len(sys.argv) > 6 else 0.; t1 = float(sys.argv[7]) if len(sys.argv) > 7 else F.long; fps = int(sys.argv[8]) if len(sys.argv) > 8 else 60
    if path == 'long': print(int(F.long)); raise SystemExit
    if path.endswith('.wav'): import mix; mix.make(which, mix.facts(F), path); raise SystemExit
    if path.endswith('.png'):
        N = int(sys.argv[8]) if len(sys.argv) > 8 else 24; col = 4; o = Image.new('RGB', (W * col, H * -(-N // col)))
        for i in range(N): T = t0 + (t1 - t0) * (i + .5) / N; o.paste(Image.fromarray(F.picture(T, 60)), (W * (i % col), H * (i // col)))
        o.save(path); raise SystemExit
    p = write(W, H, fps, path, 16 if H > 800 else 20, 'medium' if H > 800 else 'veryfast'); import time; z = time.time(); n = int(round((t1 - t0) * fps)); draw = F.sure if H > 800 else F.picture
    for i in range(n): p.stdin.write(draw(t0 + i / fps, fps).tobytes())
    p.stdin.close(); p.wait(); print(n, 'pictures in', round(time.time() - z), 's, drawn a third time:', F.wrong or 'none')
