"""Takes a screen apart: what is a symbol, what is glass, what lies behind. From the same screen over black and over white. -> cc_face.png, cc_base.png, home_face.png, home_base.png"""
import numpy as np; from PIL import Image, ImageFilter
L = lambda n: np.asarray(Image.open(n).convert('RGB')).astype(np.float32)
def boxes_cc():
    b = []; X = [100, 332, 564, 796]; Y = [360, 592, 824, 1056, 1288, 1520]
    b += [(X[0], Y[0], 416, 416, 118), (X[2], Y[0], 416, 416, 118), (X[0], Y[2], 184, 184, 92), (X[1], Y[2], 184, 184, 92), (X[2], Y[2], 184, 416, 92), (X[3], Y[2], 184, 416, 92), (X[0], Y[3], 416, 184, 92)]
    b += [(x, Y[4], 184, 184, 92) for x in X] + [(X[0], Y[5], 416, 184, 92), (X[2], Y[5], 184, 184, 92), (X[3], Y[5], 184, 184, 92)]
    return b + [(100, 60, 80, 80, 40), (218, 60, 80, 80, 40), (900, 60, 80, 80, 40)]
def blur(a, g):
    """on a quarter of the size, one direction after the other"""
    g /= 4; n = int(g * 3); k = np.exp(-np.arange(-n, n + 1) ** 2 / 2 / g / g); k /= k.sum(); o = []
    for i in range(a.shape[2]):
        z = a[:, :, i].reshape(600, 4, 270, 4).mean((1, 3))
        for _ in range(2): z = np.apply_along_axis(lambda r: np.convolve(np.pad(r, n, 'edge'), k, 'valid'), 1, z).T
        o.append(np.asarray(Image.fromarray(z.astype(np.float32)).resize((1080, 2400), Image.BICUBIC)))
    return np.stack(o, 2)
def fit(X, y): return np.linalg.lstsq(X, y, rcond=None)[0]
def behind(full, cc, free):
    """what the control centre shows of the page behind it: which blur, how much darker"""
    best = None
    for g in (24, 32, 40, 48, 56, 64):
        b = blur(full, g); X = np.dstack([b, np.ones(b.shape[:2])])[free][::37]; m = fit(X, cc[free][::37]); r = np.abs(X @ m - cc[free][::37]).mean()
        if best is None or r < best[0]: best = (r, g, m, b)
    r, g, m, b = best; print('blur', g, 'off by', round(float(r), 2), 'of 255'); return np.clip(b @ m[:3] + m[3], 0, 255), g, m
def fill(img, hole):
    """lets the surroundings flow into the holes; what is behind is out of focus anyway"""
    a = [img * (1 - hole[..., None])]; m = [1 - hole]
    while min(m[-1].shape) > 2:
        p, q = a[-1], m[-1]; h, w = q.shape; h2, w2 = h // 2, w // 2; f = lambda z: z[:h2 * 2, :w2 * 2].reshape(h2, 2, w2, 2, *z.shape[2:]).mean((1, 3)); a.append(f(p)); m.append(f(q))
    c = a[-1] / np.maximum(m[-1][..., None], 1e-4)
    for p, q in list(zip(a, m))[-2::-1]:
        h, w = q.shape; up = np.stack([np.asarray(Image.fromarray(c[..., i]).resize((w, h), Image.BICUBIC)) for i in range(3)], 2); t = np.clip(q, 0, 1)[..., None]; c = np.where(t > .999, p, p + up * (1 - t))
    return c
def boxes_home(p):
    """x, y, width, height, corner, 1 = glass"""
    I = lambda c, y: (75 + 254 * c, y, 168, 168, 42, 0); G = lambda c, y: (75 + 508 * c, y, 420, 420, 98, 1); b = [(43, 2053, 994, 274, 124, 2)] + [(103 + 235 * i, 2106, 168, 168, 42, 0) for i in range(4)]
    if p == 'full': return b + [I(c, 188 + 254 * r) for r in range(4) for c in range(4)] + [G(0, 1205), G(1, 1205)]
    return b + [G(0, 189), G(1, 189)] + [I(c, 696) for c in range(4)] + [(75, 951, 420, 420, 98, 2), G(1, 951)] + [(110 + 193 * c, 985 + 193 * r, 157, 157, 40, 0) for r in range(2) for c in range(2)]
def home():
    for p in ('home', 'full'):
        k, w, e = L(f'black_{p}.png'), L(f'white_{p}.png'), L(f'eve0_{p}.png'); d = (w - k).mean(2); out = np.dstack([e, np.full((2400, 1080), 255.)]); hole = np.zeros((2400, 1080), bool)
        for x, y, bw, bh, r, g in boxes_home(p):
            s = np.s_[y - 4:y + bh + 4, x - 4:x + bw + 4]; hole[s] = True
            if not g: out[s][..., 3] = 255; continue
            a = np.clip(1 - d[s] / 212, 0, 1); a = np.where(a < .10, 0, a); A = np.maximum(a, .02)[..., None]; out[s] = np.dstack([np.clip((k[s] - (1 - A) * 39.5) / A, 0, 255), a * 255]); yy, xx = np.mgrid[-4:bh + 4, -4:bw + 4]; q = np.minimum(np.minimum(xx, bw - xx), np.minimum(yy, bh - yy)) < 12; out[s][..., 3][q] = 0
            u = np.hypot(np.maximum(np.abs(xx - bw / 2) - bw / 2 + r, 0), np.maximum(np.abs(yy - bh / 2) - bh / 2 + r, 0)) > r - 10; out[s][..., 3][u] = 0
        for x, y, bw, bh, r, g in boxes_home(p):
            if not g: s = np.s_[y:y + bh, x:x + bw]; out[s] = np.dstack([e[s], np.full((bh, bw), 255.)])
        a = np.where(hole, 0, np.clip(1 - d / 255, 0, 1)); wall = L('eve0.jpg'); base = np.where(hole[..., None], wall, e); Image.fromarray(base.astype(np.uint8)).save(p + '_base.png'); Image.fromarray(out.astype(np.uint8), 'RGBA').save(p + '_face.png')
def rest():
    """the rest of what film.py wants. The Control Centre comes from the build with key.patch, over black and over white: so every symbol is clean to its edge"""
    b, w = L('k0000.png'), L('kFFFF.png'); a = np.clip(1 - (w - b).mean(2) / 255, 0, 1); c = np.where(a[..., None] > .004, b / np.maximum(a, .004)[..., None], 255); c = fill(np.clip(c, 0, 255).round().astype(np.float32), (a < .12).astype(np.float32)); f = np.dstack([np.clip(c, 0, 255), a * 255]).round()   # clear points take the colour of their neighbours, or edges turn dark when the picture is made smaller
    Image.fromarray(f.astype(np.uint8), 'RGBA').save('cc_face.png')
    for n in range(8): q = f.copy(); q[236:318, :, 3] *= 1 - n / 7; Image.fromarray(q.round().astype(np.uint8), 'RGBA').save(f'cc_face_{n}.png')   # the status line goes in eight steps
    o = []
    for p in ('home', 'full'): k, w = L(f'black_{p}.png'), L(f'white_{p}.png'); a = np.clip(1 - (w - k).mean(2) / 255, 0, 1); o.append(np.dstack([k, a * 255]))
    s = np.concatenate(o, 1); s[2020:, 1080:] = s[2020:, :1080]; Image.fromarray(s.clip(0, 255).astype(np.uint8), 'RGBA').save('pages.png')   # both pages side by side, one dock
    from bar import symbol
    symbol().save('sign.png'); symbol(mute=True).save('sign0.png')
if __name__ == '__main__':
    F = {n: L(n + '_full.png') for n in ('black', 'white', 'eve0')}; C = {n: L(n + '_cc.png') for n in F}; hole = np.zeros((2400, 1080), bool)
    for x, y, w, h, r in boxes_cc(): hole[max(0, y - 14):y + h + 14, x - 14:x + w + 14] = True
    free = ~hole; free[:300] = False; base, g, m = behind(F['eve0'], C['eve0'], free); top = np.linspace(0, 1, 60); base[:300] = np.where(hole[:300, :, None], base[:300], C['eve0'][:300])
    B = {}
    for n in ('black', 'white'): b = blur(F[n], g); X = np.dstack([b, np.ones(b.shape[:2])]); q = fit(X[free][::37], C[n][free][::37]); B[n] = X @ q
    D = (B['white'] - B['black']).mean(2); W = blur(D[..., None], 150)[..., 0]; d = (C['white'] - C['black']).mean(2); out = np.zeros((2400, 1080, 4), np.float32)
    Y, Xx = np.mgrid[0:2400, 0:1080]; ins = np.zeros((2400, 1080), bool)
    for x, y, w, h, r in boxes_cc(): q = np.hypot(np.maximum(np.abs(Xx - x - w / 2 + .5) - w / 2 + r, 0), np.maximum(np.abs(Y - y - h / 2 + .5) - h / 2 + r, 0)); ins |= (q < r - 9) & (np.abs(Xx - x - w / 2) < w / 2 - 9) & (np.abs(Y - y - h / 2) < h / 2 - 9)
    P = np.dstack([D, W, np.ones_like(D)])[ins]; t = d[ins]; ok = t > np.percentile(t, 45)
    for _ in range(14): c = fit(P[ok][::11], t[ok][::11]); e = P @ c; ok = np.abs(t - e) < 9
    print('glass', c.round(2), 'share', round(float(ok.mean()), 2)); full = np.maximum(np.dstack([D, W, np.ones_like(D)]) @ c, 12); a = np.clip(1 - d / full, 0, 1); a = np.clip((a - .10) / .86, 0, 1) * ins
    gl = np.dstack([B['black'], np.ones_like(D)]); z = ins & (a < .02); q = fit(gl[z][::11], C['black'][z][::11]); G = gl @ q; A = np.maximum(a, .02)[..., None]; col = np.clip((C['black'] - (1 - A) * G) / A, 0, 255); out = np.dstack([col, a * 255])
    keep = np.zeros((2400, 1080), bool)
    for x, y, z in ((330, 393, 152), (134, 589, 152), (330, 589, 152), (612, 407, 132)): keep[y - 2:y + z + 2, x - 2:x + z + 2] = True
    a = np.where(~keep & (((col.max(2) - col.min(2)) > 46) | (a < .10) | (col.min(2) < 120)), 0, a); out = np.dstack([col, a * 255])
    x, y, w, h, r = boxes_cc()[4]; out[y:y + h, x:x + w] = np.dstack([C['eve0'][y:y + h, x:x + w], np.full((h, w), 255.)])
    x, y, w, h, r = boxes_cc()[5]; f = y + int(np.argmax(C['eve0'][y:y + h, x + w // 2].min(1) > 235)); out[f:y + h, x:x + w] = np.dstack([C['eve0'][f:y + h, x:x + w], np.full((y + h - f, w), 255.)])
    for cx, cy, r in ((210, 469, 76), (886, 473, 46), (192, 1148, 60), (192, 1612, 60)): q = np.clip(r - np.hypot(Xx - cx, Y - cy) + .5, 0, 1) * .17; al = out[..., 3] / 255; al = np.where((q > 0) & (al < .5), 0, al); out[..., 3] = np.maximum(al, q) * 255; out[..., :3] = np.where((q > al)[..., None], 255, out[..., :3])
    Image.fromarray(out.astype(np.uint8), 'RGBA').save('cc_face.png'); Image.fromarray(base.astype(np.uint8)).save('cc_base.png')
    home()
    t = Image.new('RGB', (1080 * 3, 2400), (90, 120, 90)); t.paste(Image.open('eve0_cc.png').convert('RGB'), (0, 0)); f = Image.open('cc_face.png'); t.paste(f, (1080, 0), f); t.paste(Image.open('cc_base.png'), (2160, 0)); T = Image.new('RGB', (1080 * 6, 2400), (90, 120, 90)); T.paste(t.crop((1080, 0, 2160, 2400)), (0, 0))
    for i, p in enumerate(('home', 'full')): f = Image.open(p + '_face.png'); q = np.asarray(f).copy(); m = np.zeros((2400, 1080), bool); [m.__setitem__(np.s_[y:y + h, x:x + w], True) for x, y, w, h, _, _ in boxes_home(p)]; q[..., 3] = np.where(m, q[..., 3], 0); f = Image.fromarray(q, 'RGBA'); f.save(p + '_face.png'); T.paste(f, (1080 * (1 + 2 * i), 0), f); T.paste(Image.open(p + '_base.png'), (1080 * (2 + 2 * i), 0))
    T.resize((1620, 600)).save('cut_cc.png')
    rest()
