"""Ends run B by the marks of the manager (note 14:13): 60 min and 2,000 pictures (else up to 90 min); P4 15..40 MB = go on to 120 min."""
import re,time,statistics as st
from pathlib import Path
l='B-1562'; M=1048576
def rows():
    t0=int(re.search(r'START (\d+)',open(l+'.load').read()).group(1)); r=[]
    for x in open(l+'.mem'):
        p=x.split()
        if len(p)>12 and int(p[0])>=t0: r.append((int(p[0])-t0,int(p[2])/M))
    return r
def med(r,a,b): return st.median([x[1] for x in r if a*60<=x[0]<b*60])
def accepted():
    line=[x for x in open(l+'.load').read().split('\n') if re.match(r'\d+s ',x)][-1]
    return sum(int(n) for n in re.findall(r'UP \w+ 201=(\d+)',line))
def stop(why): print(time.strftime('%H:%M:%S'),why,flush=True); Path('STOP').touch(); raise SystemExit
while True:
    time.sleep(10)
    try: r=rows()
    except Exception: continue
    if not r: continue
    t=r[-1][0]
    if time.time()-Path(l+'.mem').stat().st_mtime>90: stop('no samples any more')
    if any(b[0]-a[0]>60 for a,b in zip(r,r[1:])): stop('BROKEN: a gap in the samples, the run does not count')
    if t<3605: continue
    d=med(r,50,60)-med(r,20,30); n=accepted()
    if d>40: stop('P4 missed: %.1f'%d)
    if d<=15 and n>=2000: stop('P4 %.1f, accepted %d at %d s'%(d,n,t))
    if d<=15 and t>=5400: stop('90 minutes, accepted %d, P4 %.1f'%(n,d))
    if d>15 and t>=7205: stop('120 minutes: P4 was %.1f, last window %.1f above minutes 50 to 60'%(d,med(r,110,120)-med(r,50,60)))
