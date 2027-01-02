"""Tras compilar, comprueba que cada cara de cada modelo enseña los mismos puntos con las imágenes compactadas (mod/gradle/compactar.gradle) que con las del repositorio."""
import json,glob,os,subprocess,sys,numpy as np,collections
from PIL import Image
Image.MAX_IMAGE_PIXELS=None
RAIZ=os.path.abspath(os.path.join(os.path.dirname(__file__),'../../..')); A=RAIZ+'/mod/src/main/resources/assets/'; B=RAIZ+'/mod/build/resources/main/assets/'
C={}
def im(R,t):
    if (R,t) not in C:
        ns,p=(t if ':' in t else 'minecraft:'+t).split(':'); f=R+ns+'/textures/'+p+'.png'; C[R,t]=np.asarray(Image.open(f).convert('RGBA')) if os.path.exists(f) else None
        d=json.load(open(f+'.mcmeta')).get('animation') if os.path.exists(f+'.mcmeta') else None
        if d is not None:  # los fotogramas, uno encima de otro
            i=C[R,t]; h=d.get('height',i.shape[1]); C[R,t]=np.concatenate([i[y:y+h] for y in range(0,len(i),h)],axis=2)
    return C[R,t]
def cr(a,uv):
    h,w=a.shape[:2]; x=[uv[0]*w/16,uv[2]*w/16]; y=[uv[1]*h/16,uv[3]*h/16]; 
    e=lambda v:round(v) if abs(v-round(v))<.05 else v
    x=[e(v) for v in x]; y=[e(v) for v in y]
    import math
    x0,x1=math.floor(min(x)),math.ceil(max(x)); y0,y1=math.floor(min(y)),math.ceil(max(y))
    return a[y0:y1,x0:x1],(x[0]-x0,x[1]-x0,y[0]-y0,y[1]-y0)
n=mal=0; px=[0,0]; seen=set()
for f in sorted(glob.glob(A+'**/models/**/*.json',recursive=True)):
    a=json.load(open(f)); b=json.load(open(B+f[len(A):]))
    assert {k:v for k,v in a.items() if k not in ('elements','textures')}=={k:v for k,v in b.items() if k not in ('elements','textures')},f
    # Las imágenes que siguen sueltas no cambian de nombre; las demás están en las páginas.
    for k,t in a.get('textures',{}).items():
        assert b['textures'].get(k)==t or im(A,t) is not None and im(B,t) is None and (k!='particle' or im(B,b['textures'][k]) is not None),(f,k)
    for e,g in zip(a.get('elements') or [],b.get('elements') or []):
        assert {k:v for k,v in e.items() if k!='faces'}=={k:v for k,v in g.items() if k!='faces'}
        for c in e['faces']:
            p,q=e['faces'][c],g['faces'][c]; t=a.get('textures',{}).get(p['texture'][1:]); d=b.get('textures',{}).get(q['texture'][1:])
            if not isinstance(t,str) or t[0]=='#' or 'uv' not in p: continue
            o,m=im(A,t),im(B,d)
            if o is None or (t==d and o.shape==m.shape and p['uv']==q['uv'] and np.array_equal(o,m)): continue
            (u,i),(v,j)=cr(o,p['uv']),cr(m,q['uv']); n+=1
            if u.shape!=v.shape or not np.array_equal(u,v) or max(abs(s-r) for s,r in zip(i,j))>.02: 
                mal+=1
                if mal<6: print('MAL',f[-50:],c,p['uv'],q['uv'],u.shape,v.shape,i,j)
print('caras',n,'mal',mal)
G=collections.Counter()
for f in glob.glob(B+'*/textures/item/**/*.png',recursive=True):
    w,h=Image.open(f).size; k=f.split('/textures/item/')[1].split('/')[0]; G[k]+=w*h; px[1]+=w*h
for f in glob.glob(A+'*/textures/item/**/*.png',recursive=True):
    w,h=Image.open(f).size; px[0]+=w*h
print([p/1e6 for p in px]); print([(k,round(v/1e6,2)) for k,v in G.most_common(16)])
# Las esculturas de antes, sin ajustar, enseñan en la mano líneas de puntos.
print(subprocess.run([sys.executable,RAIZ+'/herramientas/ajustar_laminas.py','--comprobar'],capture_output=True,text=True).stdout.strip())
