# conserva.py JAR MUNDO: lo cambiado en una zona leída del disco se guarda; lo que solo se lee no se reescribe; el terreno nuevo se guarda. Usa el banco de pruebas (srv.sh, jar/, el mundo de partida) de BANCO
import socket,struct,sys,os,time,subprocess,shutil
JAR,MUNDO=sys.argv[1],sys.argv[2]; T=os.environ.get('BANCO','/tmp/t'); os.chdir(T)
def rcon(*cs):
    s=socket.create_connection(("127.0.0.1",25575),100)
    def e(i,t,b):
        d=struct.pack("<ii",i,t)+b.encode()+b"\0\0"; s.sendall(struct.pack("<i",len(d))+d)
        n=struct.unpack("<i",s.recv(4))[0]; r=b""
        while len(r)<n: r+=s.recv(n-len(r))
        return r[8:-2].decode("utf8","replace")
    e(1,3,"x"); r=[e(2,2,c) for c in cs]; s.close(); return r
def sello(cx,cz):
    p=f'{T}/srv/world/dimensions/minecraft/overworld/region/r.{cx>>5}.{cz>>5}.mca'
    if not os.path.exists(p): return None
    with open(p,'rb') as h: c=h.read(8192)
    j=(cx&31)+(cz&31)*32
    if c[4*j:4*j+4]==b'\0\0\0\0': return None
    return struct.unpack('>I',c[4096+4*j:4100+4*j])[0], c[4*j:4*j+4]
def existentes():
    # un bloque de 3x3 zonas que ya existen, lejos de la ciudad
    R=f'{T}/{MUNDO}/dimensions/minecraft/overworld/region'; hay=set()
    for f in os.listdir(R):
        _,rx,rz,_=f.split('.'); rx=int(rx); rz=int(rz)
        with open(f'{R}/{f}','rb') as h: c=h.read(4096)
        if len(c)<4096: continue
        for j in range(1024):
            if c[4*j:4*j+4]!=b'\0\0\0\0': hay.add((rx*32+j%32, rz*32+j//32))
    def lleno(cx,cz,r): return all((cx+a,cz+b) in hay for a in range(-r,r+1) for b in range(-r,r+1))
    c=sorted((x for x in hay if abs(x[0])+abs(x[1])>50 and lleno(x[0],x[1],6)), key=lambda x:abs(x[0])+abs(x[1]))
    a=c[0]; b=[x for x in c if abs(x[0]-a[0])+abs(x[1]-a[1])>20][0]
    return a,b
def arrancar():
    r=subprocess.run(['bash','srv.sh','srv','4096','0-2'],capture_output=True,text=True).stdout.strip().split('\n')[-1]; print('  ',r)
def parar():
    p=int(open('srv/pid').read()); rcon('stop')
    for _ in range(90):
        if not os.path.exists(f'/proc/{p}'): break
        time.sleep(1)
if os.path.exists('srv/pid') and os.path.exists('/proc/'+open('srv/pid').read().strip()): sys.exit('ya hay uno en marcha')
shutil.rmtree('srv/world',ignore_errors=True); subprocess.run(['cp','-a',MUNDO,'srv/world']); shutil.copy(f'jar/{JAR}.jar','srv/mods/calvoscraft-1.0.0.jar')
for f in os.listdir('srv/mods'):
    if f.startswith('zz-'): os.remove('srv/mods/'+f)
A,B=existentes(); C=(700,700)   # C: terreno que no existe
print('zonas: A (se cambia)',A,' B (solo se lee)',B,' C (nueva)',C)
antes={k:sello(*k) for k in [A,B,(B[0]+1,B[1]),(A[0]+1,A[1]),C]}
def anillos():
    return {(B[0]+i,B[1]+j):sello(B[0]+i,B[1]+j) for i in range(-5,6) for j in range(-5,6)}
def cuenta(x,y):
    r={}
    for k in x:
        d=max(abs(k[0]-B[0]),abs(k[1]-B[1])); t=r.setdefault(d,[0,0]); t[1]+=1; t[0]+=x[k]!=y[k]
    return ' '.join(f'd{d}={r[d][0]}/{r[d][1]}' for d in sorted(r))
an0=anillos()
arrancar()
ax,az=A[0]*16+8,A[1]*16+8; cx,cz=C[0]*16+8,C[1]*16+8
def fl(z,r=1): return f'forceload add {(z[0]-r)*16} {(z[1]-r)*16} {(z[0]+r)*16+15} {(z[1]+r)*16+15}'
print(rcon(fl(A),fl(B),fl(C,0)))
time.sleep(25)
print(rcon(f'setblock {ax} 250 {az} minecraft:diamond_block', f'setblock {ax+1} 250 {az} minecraft:barrel', f'item replace block {ax+1} 250 {az} container.3 with minecraft:diamond 7',
           f'setblock {cx} 250 {cz} minecraft:gold_block', f'execute if block {ax} 250 {az} minecraft:diamond_block'))
time.sleep(20)
print(rcon('forceload remove all')); time.sleep(15)
medio={k:sello(*k) for k in antes}
parar()
desp={k:sello(*k) for k in antes}
an1=anillos(); print('  alrededor de B, reescritas por distancia (0-1 con tics, 2 con bloques activos, 3 solo cargadas, 4-5 a medio cargar):', cuenta(an0,an1))
for k in antes: print('  zona',k,'antes',antes[k] and antes[k][0],'tras soltar',medio[k] and medio[k][0],'tras parar',desp[k] and desp[k][0], '-> REESCRITA' if desp[k]!=antes[k] else '-> igual')
arrancar()
print(rcon(fl(A,0),fl(C,0),fl(B))); time.sleep(20)
r=rcon(f'execute if block {ax} 250 {az} minecraft:diamond_block', f'data get block {ax+1} 250 {az} Items', f'execute if block {cx} 250 {cz} minecraft:gold_block', f'execute if block {cx} 60 {cz} minecraft:air', 'forceload remove all')
print(r)
ok = 'passed' in r[0].lower() or 'superad' in r[0].lower() or 'correct' in r[0].lower()
print('RESULTADO: bloque', r[0][:40], '| cofre', 'diamond' in r[1] and '7' in r[1], '| terreno nuevo', r[2][:40], '| B reescrita:', desp[B]!=antes[B], '| vecina de A reescrita:', desp[(A[0]+1,A[1])]!=antes[(A[0]+1,A[1])], '| A reescrita:', desp[A]!=antes[A])
time.sleep(15); parar(); an2=anillos(); print('  segunda pasada, alrededor de B:', cuenta(an1,an2)); print('FIN')
