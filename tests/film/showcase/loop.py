#!/usr/bin/env python3
"""loop.py <film> <from> <seconds> <width> <pictures a second> <quality> <out.webp>: a piece of a film as a moving picture that repeats.
Every picture is stored whole. The usual way (only what changed since the last one) leaves stripes and ragged edges in dark, slow pictures."""
import io, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image

film, start, length, w, fps, quality, out = sys.argv[1], sys.argv[2], sys.argv[3], *map(int, sys.argv[4:7]), sys.argv[7]
h = w * 9 // 16
raw = subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-ss', start, '-t', length, '-i', film, '-an', '-vf', f'fps={fps},scale={w}:{h}:flags=lanczos',
                      '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], stdout=subprocess.PIPE, check=True).stdout
pictures = np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3)

def number(n, size=4): return n.to_bytes(size, 'little')
def chunk(name, data): return name + number(len(data)) + data + b'\0' * (len(data) & 1)

def packed(picture):   # the lossy picture inside a webp file, without the file around it
    b = io.BytesIO(); Image.fromarray(picture).save(b, 'WEBP', quality=quality, method=6); b = b.getvalue(); i = 12
    while b[i:i + 4] != b'VP8 ': i += 8 + int.from_bytes(b[i + 4:i + 8], 'little') + 1 & ~1
    return b[i + 8:i + 8 + int.from_bytes(b[i + 4:i + 8], 'little')]

with ThreadPoolExecutor(6) as cores: pictures = list(cores.map(packed, pictures))
size = number(w - 1, 3) + number(h - 1, 3)
body = chunk(b'VP8X', b'\2\0\0\0' + size) + chunk(b'ANIM', b'\0\0\0\xff\0\0')   # moving; black behind it; repeat for ever
for i, p in enumerate(pictures):
    ms = round((i + 1) * 1000 / fps) - round(i * 1000 / fps)
    body += chunk(b'ANMF', bytes(6) + size + number(ms, 3) + b'\2' + chunk(b'VP8 ', p))   # 2: replaces the last picture, no mixing
with open(out, 'wb') as f: f.write(b'RIFF' + number(4 + len(body)) + b'WEBP' + body)
print(out, len(pictures), 'pictures', round(len(body) / 1e6, 1), 'MB')
