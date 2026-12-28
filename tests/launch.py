# Reads what launch.sh printed: python3 -I launch.py <label> < file. All times in ms after the finger lifted.
import re, sys, collections, statistics as S
R=collections.defaultdict(lambda: collections.defaultdict(list)); T=collections.defaultdict(lambda: collections.defaultdict(list))
for part in sys.stdin.read().split('@@@ ')[1:]:
    head,*L=part.split('\n'); kind,pkg,state=head.split()[:3]
    if (kind=='cold')!=(state=='gone'): print('skipped',head); continue
    up=None; E={}; mark='windowName' if any('ACTION_UP' in l and 'windowName' in l for l in L) else 'ACTION_UP'   # Android 13 does not name the window
    for l in L:
        m=re.match(r'\s*(\d+\.\d+)\s',l)
        if not m: continue
        t=float(m[1])*1000
        if up is None:
            if 'ACTION_UP' in l and mark in l: up=t
            continue
        for key,pat in (('asked','START u0'),('process',r'am_proc_start.*'+re.escape(pkg)),('bound',r'am_proc_bound.*'+re.escape(pkg)),('drawn','Displayed '+re.escape(pkg)),('window','app window after'),('full','full size after'),('covered','home covered after'),('usable','stage 1 done')):
            if key not in E and re.search(pat,l): E[key]=t-up
    for k,v in E.items(): R[kind+' '+pkg.split('.')[-1]][k].append(v); T[kind][k].append(v)
K=['asked','process','bound','drawn','window','full','covered','usable']; print(('%-18s'+'%9s'*len(K))%((sys.argv[1] if len(sys.argv)>1 else ''),*K))
for D in (R,T):
    for n,e in sorted(D.items()): print(('%-18s'%n)+''.join('%9s'%(round(S.median(e[k])) if e[k] else '-') for k in K), ' n=%d'%len(e['usable']))
