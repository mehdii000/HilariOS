"""Puts pictures of the phone next to each other, with round corners and nothing behind them: row.py <out.webp> <picture> <picture> ..."""
import sys
from PIL import Image, ImageDraw
out, *names = sys.argv[1:]; w, h, r, b, gap = 480, 1066, 52, 9, 44
def round_(size, r, c): m = Image.new('L', (size[0] * 4, size[1] * 4)); ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] * 4 - 1, size[1] * 4 - 1), r * 4, c); return m.resize(size, Image.LANCZOS)
row = Image.new('RGBA', (len(names) * (w + 2 * b) + (len(names) - 1) * gap, h + 2 * b))
for i, n in enumerate(names):
    p = Image.open(n).convert('RGB').resize((w, h), Image.LANCZOS); x = i * (w + 2 * b + gap)
    edge = Image.new('RGBA', (w + 2 * b, h + 2 * b), (92, 94, 102, 0)); edge.putalpha(round_(edge.size, r + b, 255)); inner = Image.new('RGBA', (w + 2 * b - 4, h + 2 * b - 4), (8, 8, 10, 0)); inner.putalpha(round_(inner.size, r + b - 2, 255))
    edge.alpha_composite(inner, (2, 2)); q = p.convert('RGBA'); q.putalpha(round_(p.size, r, 255)); edge.alpha_composite(q, (b, b)); row.alpha_composite(edge, (x, 0))
row.save(out, quality=88, method=6)
