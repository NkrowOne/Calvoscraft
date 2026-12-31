import re,collections,sys
t=open(sys.argv[1]).read().split('jdk.ExecutionSample {')
top=collections.Counter(); incl=collections.Counter(); n=0
for s in t:
    if '"Render thread"' not in s: continue
    m=re.search(r'stackTrace = \[\n(.*?)\n  \]',s,re.S)
    if not m: continue
    fr=[re.sub(r'\(.*','',l.strip()) for l in m.group(1).splitlines()]
    n+=1; top[fr[0]]+=1
    for f in set(fr): incl[f]+=1
print('muestras',n)
print('-- propio'); [print('%5.1f%%'%(100*c/n),f) for f,c in top.most_common(int(sys.argv[2]) if len(sys.argv)>2 else 22)]
print('-- incluido'); [print('%5.1f%%'%(100*c/n),f) for f,c in incl.most_common(int(sys.argv[3]) if len(sys.argv)>3 else 60) if 'Minecraft.run' not in f and 'Knot' not in f and 'Main.main' not in f]
