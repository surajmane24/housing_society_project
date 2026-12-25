
import sys,re,statistics as st
l=sys.argv[1]; txt=open(l+'.load').read(); t0=int(re.search(r'START (\d+)',txt).group(1)); M=1048576
e=re.search(r'END (\d+)',txt); end=int(e.group(1))-8 if e else 10**12
r=[]
for x in open(l+'.mem'):
    p=x.split()
    if len(p)>14 and t0<=int(p[0])<=end: r.append((int(p[0])-t0,int(p[2])/M,int(p[8])/M,int(p[10]),int(p[14])))
print('last',r[-1][0],'s, samples',len(r),'highest anon %.1f'%max(x[1] for x in r),'peak %.0f'%max(x[2] for x in r),'oom_kill',r[-1][3],'threads max',max(x[4] for x in r))
for k in range(0,r[-1][0],600):
    w=[x for x in r if k<=x[0]<k+600]; v=[x[1] for x in w]
    if w: print('min %d-%d n=%d median %.1f highest %.1f threads %d'%(k//60,k//60+10,len(v),st.median(v),max(v),max(x[4] for x in w)))
line=[x for x in txt.split('\n') if re.match(r'\d+s ',x)]
if line: print(line[-1].split('s ')[0],'s accepted',sum(int(n) for n in re.findall(r'UP \w+ 201=(\d+)',line[-1])),'http500',re.findall(r'[^,{]* 500=\d+',line[-1]))
