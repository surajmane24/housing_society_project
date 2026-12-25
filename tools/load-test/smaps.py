"""docker exec <project>-be cat /proc/1/smaps | python smaps.py   what the memory of the server is made of"""
import sys,re
from collections import defaultdict
cur=None; rows=[]
for l in sys.stdin:
    m=re.match(r'([0-9a-f]+)-([0-9a-f]+) (\S+) \S+ \S+ \S+\s*(.*)',l)
    if m: cur=[int(m[1],16),int(m[2],16),m[3],m[4].strip(),0]; rows.append(cur)
    elif l.startswith('Rss:'): cur[4]=int(l.split()[1])
g=defaultdict(lambda:[0,0])
for a,b,p,n,r in rows:
    s=(b-a)/1048576
    if n.startswith('['): k=n if n in('[heap]','[stack]') else n
    elif n: k='file/jar/so'
    elif a>=0xe0000000 and b<=0x100000000+0x1000000: k='java heap'
    elif a%(64*1048576)==0 and s<=64: k='arena-start(64MB aligned)'
    elif s<=1.1: k='<=1MB (thread stacks etc)'
    elif s<8: k='1-8MB'
    elif s<=64: k='8-64MB'
    else: k='>64MB'
    g[k][0]+=1; g[k][1]+=r
for k,v in sorted(g.items(),key=lambda x:-x[1][1]): print('%-28s n=%4d rss=%6.0f MB'%(k,v[0],v[1]/1024))
print('big:',[(hex(a),round((b-a)/1048576),p,round(r/1024)) for a,b,p,n,r in sorted(rows,key=lambda x:-x[4])[:14]])
