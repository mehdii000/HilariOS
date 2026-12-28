# flash.py <folder> "<text of a slow line in d.txt>" [from ms] [to ms]: for every film frame, ms after the finger lifted : change since the frame before / distance to the last picture.
# The distance should only go down. If it goes up again near the end, something flashed. Record the folder first with: PARTS="d" ./make.sh <folder>
import sys,subprocess; sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__))); from stamps import stamps
import numpy as np
d,what=sys.argv[1:3]; lo,hi=[float(x) for x in (sys.argv[3:5] or (0,620))]; s=stamps(d+'/d.mp4'); L=[l.split(None,2) for l in open(d+'/d.log')]
i=next(i for i,l in enumerate(L) if l[0]=='slow' and what in l[2]); dn=int(L[i+1][1]); up=next(int(l[1]) for l in L[i+1:] if l[0]=='touch' and l[2].startswith('up'))
ix=[k for k,t in enumerate(s) if lo<=(t-dn)/1e6<=hi]; W,H=180,400
raw=subprocess.run(['ffmpeg','-v','error','-i',d+'/d.mp4','-vf',f"select='between(n,{ix[0]},{ix[-1]})',scale={W}:{H}",'-fps_mode','passthrough','-f','rawvideo','-pix_fmt','gray','-'],capture_output=True).stdout
f=np.frombuffer(raw,np.uint8).reshape(-1,H,W).astype(float)[:,20:,:]; e=f[-1]; p=f[0]
print(what,'finger up at',round((up-dn)/1e6)); print(' '.join(f"{(s[k]-up)/1e6:.0f}:{abs(x-q).mean():.1f}/{abs(x-e).mean():.1f}" for k,x,q in zip(ix,f,[f[0]]+list(f[:-1]))))
