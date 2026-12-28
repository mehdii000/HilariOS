"""Pictures of the top of the screen at given moments (ms) after the first change there, as one sheet. look.py <film> <picture> [ms ...]"""
import glob, os, subprocess, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw
film, out, at = sys.argv[1], sys.argv[2], [int(x) for x in sys.argv[3:]] or [-40, 60, 130, 200, 300, 450, 800, 2500, 4500, 5000, 5150, 5300, 5450, 5700]
H = 374; t = tempfile.mkdtemp()
subprocess.run(["ffmpeg", "-v", "error", "-i", film, "-vf", f"fps=60,crop=720:{H}:0:0", t + "/%05d.png"], check=True)
f = [np.asarray(Image.open(p).convert("RGB")).astype(int) for p in sorted(glob.glob(t + "/*.png"))]
# the first quarter second is the recorder starting; the status bar's clock and icons sit outside the middle
d = [float(np.abs(x[:, 215:505] - f[15][:, 215:505]).max(axis=2).__gt__(40).mean()) for x in f]
s = next((i for i in range(16, len(f)) if d[i] > .002), None)
if s is None: print("nothing changed at the top of the screen"); s = 60
last = max((i for i in range(16, len(f)) if d[i] > .002), default=s); print(f"first change at {s / 60:.2f} s of the film, last at +{(last - s) * 1000 // 60} ms, {len(f)} pictures")
pick = [min(len(f) - 1, max(0, s + round(a * 60 / 1000))) for a in at]; cols = 3; w, h = f[0].shape[1], f[0].shape[0]; rows = -(-len(pick) // cols)
sheet = Image.new("RGB", (cols * (w + 8), rows * (h + 30)), (30, 30, 30)); dr = ImageDraw.Draw(sheet)
for n, (i, a) in enumerate(zip(pick, at)):
    x, y = n % cols * (w + 8), n // cols * (h + 30); sheet.paste(Image.fromarray(f[i].astype("uint8")), (x, y + 26)); dr.text((x + 6, y + 6), f"{a} ms", fill=(255, 255, 255))
sheet.save(out); [os.remove(p) for p in glob.glob(t + "/*")]; os.rmdir(t)
