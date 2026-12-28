"""flashes.py <film>: pictures that differ from both neighbours while the neighbours are alike"""
import sys, subprocess, numpy as np
W, H = 96, 54; b = subprocess.run(['ffmpeg', '-v', 'error', '-i', sys.argv[1], '-vf', f'scale={W}:{H}:flags=area', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout; a = np.frombuffer(b, np.uint8).reshape(-1, H, W, 3).astype(np.float32)
d = np.abs(a[1:] - a[:-1]).mean((1, 2, 3)); n = np.abs(a[2:] - a[:-2]).mean((1, 2, 3)); x = [i + 1 for i in range(len(n)) if min(d[i], d[i + 1]) > 2.5 and n[i] < .5 * min(d[i], d[i + 1])]
print(len(a), 'pictures, single flashes at', [round(i / 60, 2) for i in x] or 'none', '| dark ones', [round(i / 60, 2) for i in np.where(a.mean((1, 2, 3)) < 3)[0]][:12], '| largest jumps', [(round((i + 1) / 60, 2), round(float(d[i]), 1)) for i in np.argsort(-d)[:14]])
