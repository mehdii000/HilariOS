import sys,re
res={}
for part in sys.stdin.read().split('@@@')[1:]:
    kind,body=part.split('\n',1); t=[]
    for df in re.split(r'(?:^|\n)Display Frame \d+',body)[1:]:
        head,*layers=re.split(r'\n    Layer - ',df)
        if not any((sys.argv[2] if len(sys.argv)>2 else 'GlassStage') in l.split('\n')[0] and 'Present State : Presented' in l for l in layers): continue
        a=re.search(r'Actual\s*\|\s*[\d.]+\s*\|\s*[\d.]+\s*\|\s*([\d.]+)',head)
        if a: t.append(float(a[1]))
    t=sorted(x for x in t if x<1e9); g=[b-a for a,b in zip(t,t[1:])]; h=[x for x in g if 12<x<90]; r=res.setdefault(kind,[0,0,0,0,0,[]]); r[0]+=1; r[1]+=len(t); r[2]+=len(h); r[3]+=sum(x-8.35 for x in h); r[4]=max([r[4]]+h); r[5].append(len(h))
for k,(n,f,h,ms,mx,each) in sorted(res.items()): print(f"{sys.argv[1]:7}{k:5} {n} runs, {f/n:3.0f} new pictures each | {h/n:4.1f} hitches a run {each}, {ms/n:5.1f} ms held, longest {mx:.0f} ms",flush=True)
