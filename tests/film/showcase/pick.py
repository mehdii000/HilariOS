"""pick.py <scenes> <folder> ...: a virtual phone drops a picture now and then. Which take of a scene jumps least? The lower the score, the smoother (how long a picture is missing, times how much changed meanwhile)"""
import os, subprocess, sys, numpy as np; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)) + '/..'); from stamps import stamps
W = dict(a=(.3, 8.4), k=(.7, 5.8), t=(1.4, 5.5))   # the seconds the films use
def score(d,n):
    t=stamps(f'{d}/{n}.mp4'); z=int([l.split() for l in open(f'{d}/{n}.log') if l.startswith('scene')][0][1]); q=np.array([(x-z)/1e9 for x in t])
    a=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f'{d}/{n}.mp4','-map','0:v','-fps_mode','passthrough','-vf','scale=108:240:flags=area','-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True).stdout,np.uint8).reshape(-1,240,108,3).astype(np.float32); m=min(len(a),len(q)); a,q=a[:m],q[:m]
    j=np.abs(a[1:]-a[:-1]).mean((1,2,3)); g=np.diff(q)*1000; w=(q[:-1]>W.get(n, (0, 99))[0])&(q[1:]<W.get(n, (0, 99))[1]); b=[(round(float(q[i]),2),round(float(g[i])),round(float(j[i]),1)) for i in np.nonzero(w&(g>25)&(j>2.5))[0]]
    print(d,n,'score',round(sum((x[1]/16.7-1)*x[2] for x in b),1),b,flush=True)
for d in sys.argv[2:]:
    for n in sys.argv[1]: score(d,n)
