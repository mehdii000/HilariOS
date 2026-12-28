# quick.py <folder>: the film of tests/quick.sh. For every round, how far each picture is from the home screen at its end. From the moment the finger is down it should only get closer. If it moves away again, something flashed.
import sys,subprocess,os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from stamps import stamps
import numpy as np
d=sys.argv[1]; s=stamps(d+'/v.mp4'); L=[l.split() for l in open(d+'/log')]; W,H=90,200
f=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',d+'/v.mp4','-vf',f'scale={W}:{H}','-fps_mode','passthrough','-f','rawvideo','-pix_fmt','gray','-'],capture_output=True).stdout,np.uint8).reshape(-1,H,W)[:,10:,:].astype(np.int16)
n=min(len(s),len(f)); t=np.array(s[:n]); bad=0
for i,l in enumerate(L):
    if l[0]!='slow': continue
    ups=[int(x[1]) for x in L[i+1:i+400] if x[0]=='touch' and x[2]=='up'][:2]; dn=[int(x[1]) for x in L[i+1:i+400] if x[0]=='touch' and x[2]=='down'][:2]; nxt=next((int(x[1]) for x in L[i+1:] if x[0] in('slow','end')),t[-1])
    if len(ups)<2: continue
    k=[j for j in range(n) if (dn[1]+12e6 if len(dn)>1 else ups[1])<=t[j]<nxt-250e6]
    if not k: print(l[2],'no pictures'); continue
    e=f[k[-1]]; a=np.array([np.abs(f[j]-e).mean() for j in k]); ms=(t[k]-ups[1])/1e6; low=np.minimum.accumulate(a); up=a-low; m=int(up.argmax()); flash=up[m]>float(os.environ.get('LIMIT','2')) and low[m]<14
    bad+=flash; print(f"closed {l[2]:>4} ms after the tap: home screen there after {ms[np.argmax(a<2)]:.0f} ms; "+(f"FLASH at {ms[m]:.0f} ms, {up[m]:.0f} away again, picture {k[m]}" if flash else f"ok ({up[m]:.1f})"))
print(f"{bad} flashes")
