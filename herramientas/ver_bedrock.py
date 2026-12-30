"""Dibuja las geometrías de servidor/bedrock tal como dicen sus archivos, sin abrir el juego: para los iconos y para revisar un modelo."""
import json, math
from pathlib import Path
import numpy as np
from PIL import Image
B=Path(__file__).resolve().parent.parent/'servidor/bedrock'
def rot(rx,ry,rz):
    a,b,c=(math.radians(v) for v in (rx,ry,rz))
    X=np.array([[1,0,0],[0,math.cos(a),-math.sin(a)],[0,math.sin(a),math.cos(a)]])
    Y=np.array([[math.cos(b),0,math.sin(b)],[0,1,0],[-math.sin(b),0,math.cos(b)]])
    Z=np.array([[math.cos(c),-math.sin(c),0],[math.sin(c),math.cos(c),0],[0,0,1]])
    return Z@Y@X
def aff(p,r):  # en espacio BB
    p=np.array([-p[0],p[1],p[2]],float); R=rot(-r[0],-r[1],r[2]); return R,p-R@p
def quads(geo,tex,pose={},ver=lambda n:True):
    bones={b['name']:b for b in geo['bones']}
    def M(n):
        if n is None: return np.eye(3),np.zeros(3)
        b=bones[n]; R0,t0=M(b.get('parent')); r=np.array(b.get('rotation',[0,0,0]),float)+np.array(pose.get(n,[0,0,0]),float)
        R,t=aff(b.get('pivot',[0,0,0]),r); return R0@R,R0@t+t0
    out=[]
    for n,b in bones.items():
        if not ver(n): continue
        R,t=M(n)
        for c in b.get('cubes',[]):
            o,s=np.array(c['origin'],float),np.array(c['size'],float); i=c.get('inflate',0); w,h,d=s
            lo,hi=o-i,o+s+i
            uv=c['uv']
            if isinstance(uv,list):
                u,v=uv; uv={'up':{'uv':[u+d,v],'uv_size':[w,d]},'down':{'uv':[u+d+w,v+d],'uv_size':[w,-d]},'east':{'uv':[u,v+d],'uv_size':[d,h]},'north':{'uv':[u+d,v+d],'uv_size':[w,h]},'west':{'uv':[u+d+w,v+d],'uv_size':[d,h]},'south':{'uv':[u+2*d+w,v+d],'uv_size':[w,h]}}
            C,ct=aff(c['pivot'],c['rotation']) if 'rotation' in c else (np.eye(3),np.zeros(3))
            x0,y0,z0=lo;x1,y1,z1=hi
            F={'north':[(x0,y1,z0),(x1,y1,z0),(x0,y0,z0)],'south':[(x1,y1,z1),(x0,y1,z1),(x1,y0,z1)],'east':[(x0,y1,z1),(x0,y1,z0),(x0,y0,z1)],'west':[(x1,y1,z0),(x1,y1,z1),(x1,y0,z0)],
               'up':[(x0,y1,z1),(x1,y1,z1),(x0,y1,z0)],'down':[(x0,y0,z0),(x1,y0,z0),(x0,y0,z1)]}
            for f,q in uv.items():
                p=[R@(C@np.array([-a,bb,cc])+ct)+t for a,bb,cc in F[f]]
                out.append((p,q['uv'],q['uv_size'],tex,{'up':1,'north':.9,'south':.9,'east':.75,'west':.75,'down':.55}[f]))
    return out
def pinta(qs,size=(500,600),centro=(0,16,0),zoom=14,giro=0,alza=10,fondo=(120,170,220)):
    # Sin fondo, sale transparente.
    W,H=size; img=np.zeros((H,W,3))+np.array(fondo or (0,0,0)); Zb=np.full((H,W),1e9)
    V=rot(-alza,0,0)@rot(0,giro,0)   # camara al norte mirando al sur: derecha = -x BB
    for p,uv,us,tex,k in qs:
        P=[V@(a-np.array([-centro[0],centro[1],centro[2]])) for a in p]
        S=[np.array([W/2-a[0]*zoom,H/2-a[1]*zoom,a[2]]) for a in P]
        e1,e2=S[1]-S[0],S[2]-S[0]; det=e1[0]*e2[1]-e1[1]*e2[0]
        if abs(det)<1e-6: continue
        xs=[S[0][0],S[1][0],S[2][0],S[1][0]+e2[0]];ys=[S[0][1],S[1][1],S[2][1],S[1][1]+e2[1]]
        a0,a1=max(0,int(min(xs))),min(W-1,int(max(xs))+1);b0,b1=max(0,int(min(ys))),min(H-1,int(max(ys))+1)
        if a0>a1 or b0>b1: continue
        X,Y=np.meshgrid(np.arange(a0,a1+1)+.5,np.arange(b0,b1+1)+.5)
        dx,dy=X-S[0][0],Y-S[0][1]; s=(dx*e2[1]-dy*e2[0])/det; t=(dy*e1[0]-dx*e1[1])/det
        ok=(s>=0)&(s<1)&(t>=0)&(t<1); z=S[0][2]+s*e1[2]+t*e2[2]
        T=np.asarray(tex); u=np.clip((uv[0]+s*us[0]-(1e-6 if us[0]<0 else 0)).astype(int),0,T.shape[1]-1);v=np.clip((uv[1]+t*us[1]-(1e-6 if us[1]<0 else 0)).astype(int),0,T.shape[0]-1)
        col=T[v,u]; zb=Zb[b0:b1+1,a0:a1+1]; ok&=(col[...,3]>127)&(z<zb-1e-6)
        zb[ok]=z[ok]; img[b0:b1+1,a0:a1+1][ok]=col[...,:3][ok]*k
    im=Image.fromarray(img.clip(0,255).astype('uint8')).convert('RGBA')
    if fondo is None: im.putalpha(Image.fromarray(((Zb<1e9)*255).astype('uint8')))
    return im
def geo(n): return {g['description']['identifier'].split('.',3)[3]:g for g in json.load(open(B/f'models/entity/{n}.geo.json'))['minecraft:geometry']}
def tex(p): return Image.open(B/f'textures/entity/{p}.png').convert('RGBA')
