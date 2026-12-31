# sellos.py MUNDO: cuándo se guardó por última vez cada zona, según las cabeceras de los .mca (segundos antes de la más reciente)
import sys,os,struct,collections,time
D=sys.argv[1]; T=collections.defaultdict(collections.Counter); mx=0; filas=[]
for raiz,_,fs in os.walk(D):
    for f in fs:
        if not f.endswith('.mca'): continue
        p=os.path.join(raiz,f); q=p[len(D)+1:].split('/'); tipo='/'.join(x for x in q if x in('region','entities','poi','limbo','juegos','the_nether','the_end','overworld'))
        with open(p,'rb') as h: c=h.read(8192)
        if len(c)<8192: continue
        for j in range(1024):
            if c[4*j:4*j+4]!=b'\0\0\0\0':
                t=struct.unpack('>I',c[4096+4*j:4100+4*j])[0]; filas.append((tipo,t)); mx=max(mx,t)
for tipo,t in filas: T[tipo][(mx-t)//5*5]+=1
print('más reciente:',time.strftime('%H:%M:%S',time.gmtime(mx)),'UTC')
for tipo,c in sorted(T.items()):
    print(tipo,sum(c.values()),'zonas; por antigüedad en s:',' '.join(f'{k}={v}' for k,v in sorted(c.items()) if k<600), '| más viejas:',sum(v for k,v in c.items() if k>=600))
