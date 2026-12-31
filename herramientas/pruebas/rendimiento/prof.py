import sys,re,zipfile,glob,os
z=sys.argv[1] if len(sys.argv)>1 else sorted(glob.glob('/tmp/cli/debug/profiling/*.zip'))[-1]
t=zipfile.ZipFile(z).read('client/profiling.txt').decode()
span=int(re.search(r'Time span: (\d+) ms',t).group(1))
st=[];rows=[];frames=None
for l in t.splitlines():
    m=re.match(r'\[(\d+)\] ([| ]*)(\S+)\((\d+)/\d+\) - ([\d.]+)%',l)
    if not m: continue
    d=int(m.group(1)); name=m.group(3); n=int(m.group(4)); p=float(m.group(5))/100
    st=st[:d]; par=st[-1][1] if st else 1; ab=par*p; st.append((name,ab))
    if d==0 and name=='frame': frames=n
    rows.append((d,'/'.join(s[0] for s in st),ab))
    if d==0 and name!='frame': break
msf=span/frames
print(os.path.basename(z),'frames',frames,'ms/frame %.1f'%msf,'fps %.1f'%(1000/msf))
want=sys.argv[2:] or ['frame/render/world/level/prepareFeatures','frame/render/world/level/submitFeatures','frame/render/world/level/executeFrameGraph','frame/render/submit','frame/render/present','frame/extract/level/entities','frame/render/world/level']
for d,pth,ab in rows:
    if any(pth.endswith(w) or pth==w for w in want) or (d<=3 and ab*msf>1.5): print('  %-70s %6.2f ms'%(pth,ab*msf))
