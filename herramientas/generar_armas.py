#!/usr/bin/env python3
"""Armas exclusivas, instrumentos, objetos de feria y complementos: su escultura, cómo se sujetan y su ficha de objeto.

  python3 herramientas/generar_armas.py             escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_armas.py --foto a.png trompeta gaita   lámina de prueba, sin abrir el juego

De pie: el mango hacia abajo (y negativa) y la cara hacia z negativa. Después de cambiarlos: generar_bedrock.py.
"""
import json
import sys

import numpy as np
from PIL import Image

import escultor
import generar_iconos_objeto
from encuadrar import revisar
from escultor import RES, Escultura, curva, giro
from liso import Liso, Mixta, unitario

#: Lado de cada dado. En la mano se ven a la mitad: con dados más pequeños no se distingue y pesan el cuádruple.
DADO = 0.5

def M(c, b=0.2, **k): return dict(c=c, brillo=b, **k)
ORO = M((214,156,48), .5, metal=.7); ORO2 = M((150,98,30), .35, metal=.6)
ACERO = M((168,180,196), .55, metal=.6); ACERO2 = M((96,106,124), .4, metal=.6)
MAD = M((112,70,40), .12, dibujo=lambda x,y,z,g: np.where((y+.6*np.sin(x*2))%1.7<.35,.8,1.)); MAD2 = M((74,44,28), .1)
CUERO = M((70,38,34), .2, dibujo=lambda x,y,z,g: np.where((y+x*.6)%1.3<.35,.65,1.))
CAJA = ((-11,-21,-5),(11,21,5))
CARA = giro(x=90)

def xyz(e): return (e.p[..., k] for k in range(3))
def usado(paso=1.0):
    """Manchas suaves de un material que ha visto muchas batallas. Sin arañazos: más finos que un dado, se quedan en cuadraditos sueltos."""
    return lambda x, y, z, g: 1 + .13 * paso * np.sin(x * .55 + 2 * np.sin(y * .4 + z * .3)) * np.sin(y * .6 + 1.6 * np.sin(z * .5 + x * .3))
COBRE = M((206, 112, 62), .5, metal=.6)

def hoja(e, y0, y1, w0, w1, gr=.75, punta=5, cx=lambda y: 0*y):
    """Hoja recta o curva, con filo: rombo de canto."""
    x,y,z = (e.p[...,k] for k in range(3))
    t = np.clip((y-y0)/(y1-y0),0,1)
    w = (w0+(w1-w0)*t)*np.clip((y1-y)/punta,0,1)**.75
    return np.maximum((np.abs(x-cx(y))/np.maximum(w,.02)+np.abs(z)/gr-1)*np.minimum(w,gr)*.7, np.maximum(y0-y,y-y1))
def cuerda(l, a, b, m, r=.3):
    """Las cuerdas van lisas: en diagonal, a dados, salen en escalones."""
    l.tubo([a, b], r, m, 4, "")
def mango(e, y0, y1, r=.95, m="cuero"):
    e.pon(e.hueso((0,y0,0),(0,y1,0),r), m)

def medianoche():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    cx=lambda y: 1.6*np.sin((y+4)/13)
    e.pon(hoja(e,-9.5,20,2.3,2.7,.95,8,cx),"noche")
    e.tinta(np.maximum(np.abs(np.abs(x-cx(y))-(2.35*np.clip((20-y)/8,0,1)**.75-.35))-.55,np.maximum(-6.5-y,e.d)),"filo")
    for a,b,r in ((.3,-3,.55),(1.4,1,.36),(.6,4.4,.45),(1.8,8,.36),(1.0,11.5,.5),(2,14.5,.3)):
        e.tinta(np.maximum(np.minimum(np.abs(x-a)*2.8+np.abs(y-b),np.abs(x-a)+np.abs(y-b)*2.8)-r*2.4,e.d),"estrella")
    # guarda: media luna
    g=np.maximum(e.disco((0,-7.2,0),5.6,1.05,.4,giro(x=90)), -e.disco((0,-4.4,0),5.2,3,0,giro(x=90)))
    e.pon(g,"plata"); e.pon(e.bola((0,-10.3,-.8),(1.35,1.35,1.1)),"gema")
    mango(e,-17,-11,.95); 
    for k in range(3): e.pon(e.aro((0,-12.4-k*1.9,0),1.0,.28),"plata")
    e.pon(e.bola((0,-18.4,0),(1.5,1.5,1.5)),"plata"); e.pon(e.bola((0,-18.4,-1),(.8,.8,.9)),"gema")
    return e,dict(noche=M((58,44,128),.45,fino=14),filo=M((158,140,255),0,luz=True),estrella=M((255,246,206),0,luz=True),plata=M((186,192,216),.55,metal=.5),gema=M((130,226,255),0,luz=True),cuero=M((40,32,66),.2))

def brasa():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    onda=lambda y:.75*np.sin(y*.78)
    e.pon(hoja(e,-7,20.5,2.6,2.2,1.0,8,onda),"hierro")
    grieta=np.abs(x-onda(y)-.55*np.sin(y*1.9)-.25*np.sin(y*4.3))-.36*np.clip((17-y)/6,0,1)
    e.tinta(np.maximum(grieta,np.maximum(-6-y,e.d)),"lava")
    for q in (-1,1):
        # alas de dragón en la guarda
        e.pon(e.tubo([(q*.6,-7.4,0),(q*3.4,-6.6,0),(q*6.4,-4.2,0),(q*7.8,-1.2,0)],[1.25,1.1,.7,.2]),"escama",.3)
        e.pon(e.tubo([(q*3,-7,0),(q*5.4,-8.2,0),(q*7.4,-7.6,0)],[.8,.55,.15]),"escama",.2)
        e.pon(e.bola((q*.75,-6.9,-1.35),(.42,.55,.4)),"ojo")
    e.pon(e.bola((0,-7.4,0),(1.9,1.8,1.6)),"escama",.4)
    mango(e,-16.5,-9,.95,"escama2")
    e.pon(e.tubo([(0,-16.6,0),(.8,-18.6,0),(-.6,-20.2,0)],[1.3,.8,.15]),"escama",.2)
    return e,dict(hierro=M((62,52,58),.4,metal=.4),lava=dict(c=(255,140,34),luz=True,dibujo=lambda x,y,z,g:np.stack((255+0*y,np.clip(120+y*6,90,220),np.clip(20+y*4,20,90)),-1)),escama=M((160,40,38),.35,dibujo=lambda x,y,z,g:np.where((np.abs(x)+y)%1.5<.35,.68,1.)),escama2=M((92,26,32),.25,dibujo=lambda x,y,z,g:np.where((x+y)%1.3<.35,.65,1.)),ojo=M((255,214,70),0,luz=True))

def verbena():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.hueso((0,-20,0),(0,17,0),.95),"palo")
    e.tinta(np.maximum(np.where((y+x*.9)%4<1.5,-1.,1.),np.maximum(np.maximum(-9-y,y-6),e.d)),"cinta")
    # hoja doble
    for q,k in ((-1,1.),(1,.72)):
        d=np.maximum(e.disco((q*3.0*k,11,0),6.4*k,.8,.1,giro(x=90)), -e.disco((q*3.0*k,18.4*k+2.2*(1-k)*4,0),4.6*k,3,0,giro(x=90)))
        d=np.maximum(d,-e.disco((q*3.0*k,11-(7.4*k+0),0),4.6*k,3,0,giro(x=90)))
        d=np.maximum(d,.3-q*x)
        d=np.maximum(d,np.abs(z)-np.clip((9.2*k-q*x)*.35,.12,.8))
        e.pon(d,"rojo"); e.tinta(np.maximum(6.9*k-q*x+.12*(y-11)**2*0,d),"acero")
    e.pon(e.disco((0,11,0),2.3,1.35,.3,giro(x=90)),"oro"); e.pon(e.bola((0,11,-1.3),(1.1,1.1,.7)),"luz1")
    # guirnalda de bombillas
    pts=[(-8,6.4,-1),(-5,3.4,-1.2),(-1.6,2.6,-1.5),(1.6,2.6,-1.5),(4.4,4.4,-1.2),(6.2,7,-1)]
    e.pon(e.tubo(pts,[.45]*6),"cable")
    for k,p in enumerate([(-6.5,4.3,-1.1),(-3.3,2.1,-1.4),(0,1.6,-1.6),(3,2.5,-1.4),(5.3,4.6,-1.1)]): e.pon(e.bola(p,(.85,1.1,.85)),("luz1","luz2","luz3")[k%3])
    e.pon(e.bola((0,18,0),(1.3,1.6,1.3)),"oro"); e.pon(e.bola((0,-20,0),(1.4,1,1.4)),"oro")
    return e,dict(palo=MAD,cinta=M((226,60,72),.15),rojo=M((190,34,52),.4,metal=.2),acero=ACERO,oro=ORO,cable=M((40,36,44),.1),luz1=M((255,222,110),0,luz=True),luz2=M((110,230,255),0,luz=True),luz3=M((255,130,190),0,luz=True))

def espeton():
    e=Escultura(CAJA,DADO)
    e.pon(e.hueso((0,-20.5,0),(0,6,0),.7),"cana")
    for k in range(6): e.pon(e.aro((0,-19+k*4.6,0),.72,.28),"nudo")
    e.pon(e.bola((0,6.6,0),(1.5,1.2,1.2)),"oro")
    for q in (-1,0,1):
        e.pon(e.tubo([(0,6.6,0),(q*3.2,8,0),(q*3.6,12,0),(q*3.3,18.2+(q==0)*2,0)],[.9,.85,.75,.4]),"acero",.2)
        if q: e.pon(e.tubo([(q*3.3,17,0),(q*4.6,15,0)],[.3,.1]),"acero")
    # tres sardinas atravesadas
    for k,(yy,q) in enumerate(((-1.6,1),(1.6,-1),(4.6,1))):
        g=giro(z=q*8)
        e.pon(e.bola((0,yy,-.1),(5,1.35,1.25),g),"plata",.0)
        e.tinta(np.maximum(e.bola((0,yy+.9,-.1),(5.4,.95,1.6),g),e.d),"lomo")
        c=g@np.array((q*5.2,0,0))+np.array((0,yy,0))
        for s in(-1,1): e.pon(e.bola(c+np.array((q*.9,s*.7,0)),(1.6,.7,.5),giro(z=q*s*38)),"lomo")
        o=g@np.array((-q*3.7,.2,0))+np.array((0,yy,-1.0)); e.pon(e.bola(o,(.5,.5,.4)),"blanco"); e.pon(e.bola(o+np.array((0,0,-.35)),(.26,.26,.2)),"negro")
    e.pon(np.maximum(e.disco((0,-4.4,-.7),2.2,.45,.1,giro(x=90)),-10),"limon"); e.pon(e.disco((0,-4.4,-1.1),1.6,.25,.0,giro(x=90)),"pulpa")
    return e,dict(cana=M((206,168,92),.15),nudo=M((150,112,54),.1),acero=ACERO,oro=ORO,plata=M((190,204,220),.6,metal=.35),lomo=M((52,84,124),.5,metal=.3),blanco=M((246,246,240)),negro=M((20,20,26)),limon=M((246,206,40),.2),pulpa=M((255,240,140),.1,dibujo=lambda x,y,z,g:np.where(np.abs(((np.arctan2(y+4.4,x)/(np.pi/4))%1)-.5)>.4,1.15,.95)))

def enredadera():
    e=Escultura(CAJA,DADO)
    pts=[(5.5,19.5,0),(3.4,16.8,0),(-1.8,13.6,0),(-4.4,8,0),(-3.4,2.6,0),(-3.0,0,0),(-3.4,-2.6,0),(-4.4,-8,0),(-1.8,-13.6,0),(3.4,-16.8,0),(5.5,-19.5,0)]
    e.pon(e.tubo(pts,[.25,.8,1.15,1.3,1.25,1.35,1.25,1.3,1.15,.8,.25]),"rama")
    e.pon(e.hueso((-3.05,-2.8,0),(-3.05,2.8,0),1.55),"cuero")
    e.pon(e.hilo((3.4,16.8,0),(3.4,-16.8,0)),"cuerda")
    P=escultor.curva(pts,120)
    v=[]
    for i in range(8,112,2):
        a=i*.55; v.append(P[i]+np.array((np.cos(a)*1.45,0,np.sin(a)*1.45)))
    v=[p for p in v if abs(p[1])>3.4]
    ar=[p for p in v if p[1]>0]; ab=[p for p in v if p[1]<0]
    for l in (ar,ab): e.pon(e.tubo(l,[.36]*len(l)),"tallo")
    for k,p in enumerate(v[1::3]):
        s=1 if k%2 else -1; e.pon(e.bola(p+np.array((s*1.1,.3,-.8)),(1.35,.62,.3),giro(z=s*30)),"hoja")
    for k,p in enumerate((( -2.6,13.2,-1.2),(-4.6,8.6,-1.3),(-4.2,-6.6,-1.4),(-2.6,-12.6,-1.2),(2.8,16.2,-.8))):
        for n in range(5):
            a=n*2*np.pi/5+k; e.pon(e.bola((p[0]+np.cos(a)*.95,p[1]+np.sin(a)*.95,p[2]),(.8,.8,.38)),"petalo")
        e.pon(e.bola((p[0],p[1],p[2]-.4),(.5,.5,.35)),"centro")
    return e,dict(rama=MAD,cuero=CUERO,cuerda=M((236,232,220),.1),tallo=M((70,130,52),.15),hoja=M((98,176,64),.2),petalo=M((255,158,198),.15),centro=M((255,220,90),.1))

def campanazo():
    e=Escultura(((-11,-21,-9),(11,21,9)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.hueso((0,-20,0),(0,5,0),1.0),"palo")
    for k in range(4): e.pon(e.aro((0,-18.5+k*1.6,0),1.05,.38),"cuero")
    r=np.sqrt(x*x+z*z); t=np.clip((y-4)/12.5,0,1)
    perfil=8.2-4.6*t**.55-.6*np.sin(t*np.pi)
    e.pon(np.maximum((r-perfil)*.75,np.maximum(4-y,y-16.5)),"bronce"); e.pon(e.bola((0,15.6,0),(3.8,2.4,3.8)),"bronce",.6)
    e.pon(e.aro((0,4.6,0),7.9,.75),"oro"); e.pon(e.aro((0,8,0),6.0,.3),"oro"); e.pon(e.aro((0,13.6,0),4.3,.3),"oro")
    e.pon(e.aro((0,19,0),1.6,.55,giro(x=90)),"oro")
    e.pon(e.bola((0,3.2,0),(2,1.9,2)),"hierro")
    a=np.arctan2(x,-z)
    e.tinta(np.maximum(np.minimum(np.abs(a*3.4)*2.6+np.abs(y-10.8),np.abs(a*3.4)+np.abs(y-10.8)*2.6)-2.6,np.maximum(z,e.d)),"oro")
    e.pon(e.bola((0,-20,0),(1.5,1.1,1.5)),"oro")
    return e,dict(palo=MAD,cuero=CUERO,bronce=M((176,112,56),.5,metal=.55),oro=ORO,hierro=ACERO2)

def rey():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    # hoja escalonada, de bloques
    for k in range(7):
        w=2.7-k*.28; e.pon(e.bloque(((-1)**k*.45,-5.2+k*3.7,0),(w,2.0,.75),.12),("v1","v2")[k%2])
    e.tinta(np.maximum(np.abs(x-.3*np.sin(y*1.7))-.32,np.maximum(-6-y,e.d)),"mecha")
    # cara en la guarda
    e.pon(e.bloque((0,-9.6,0),(3.7,3.0,2.2),.2),"v2")
    f=-2.3
    for q in(-1,1): e.pon(e.bloque((q*1.75,-8.5,f),(.8,.75,.3)),"negro"); e.pon(e.bloque((q*1.05,-11.2,f),(.45,.95,.3)),"negro"); e.pon(e.bola((q*1.75,-8.5,f-.35),(.32,.32,.2)),"mecha")
    e.pon(e.bloque((0,-10.4,f),(.75,.85,.3)),"negro")
    for k in(-2.6,0,2.6): e.pon(e.tubo([(k,-6.9,-1),(k,-4.9+(k==0)*.8,-1.2)],[.75,.2]),"oro")
    e.pon(e.bloque((0,-7.0,-.6),(3.6,.55,2.0),.1),"oro")
    mango(e,-18.5,-12.5,.95); e.pon(e.bola((0,-19.2,0),(1.4,1.4,1.4)),"oro")
    return e,dict(v1=M((86,176,74),.2,dibujo=lambda x,y,z,g:np.where((np.floor(x)+np.floor(y)*3)%4<1,.8,1.)),v2=M((56,136,58),.2,dibujo=lambda x,y,z,g:np.where((np.floor(x*1.)*5+np.floor(y))%5<1,1.25,1.)),mecha=M((255,240,150),0,luz=True),negro=M((22,28,24),.1),oro=ORO,cuero=CUERO)

def colmillo():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.tubo([(-1.4,-7,0),(-2.2,-1,0),(-1.6,6,0),(1.0,13,0),(5.4,19,0)],[2.1,2.0,1.6,1.0,.12]),"hueso")
    e.tinta(np.maximum(9-y+.5*np.sin(x*3),e.d),"veneno")
    e.pon(e.bola((0,-9,0),(3.1,2.6,2.4)),"negro")
    for q in(-1,1):
        for k,(h,b) in enumerate(((-7.4,2.6),(-8.6,.4),(-9.8,-2.6))):
            e.pon(e.tubo([(q*2,h,0),(q*5.2,h+b*.7+1.2,-.4),(q*8.2,h+b-1.4,-1)],[.62,.5,.14]),"negro")
        for a,b,r in((.7,-8.3,.55),(1.7,-7.9,.4),(.75,-9.6,.38)): e.pon(e.bola((q*a,b,-2.2+.15*a),(r,r,.4)),"ojo")
    mango(e,-18.5,-11,.95,"seda"); e.pon(e.bola((0,-19,0),(1.7,1.5,1.7)),"negro"); e.pon(e.bola((0,-19,-1.5),(.6,.8,.35)),"ojo")
    return e,dict(hueso=M((232,222,196),.35),veneno=M((126,226,96),0,luz=True),negro=M((48,38,58),.5,fino=12),ojo=M((255,62,76),0,luz=True),seda=M((206,204,214),.2,dibujo=lambda x,y,z,g:np.where((y*1.2+x)%1.1<.3,.72,1.)))

def buho(que=("cuerpo","garras","cabeza","penacho-1","penacho1","ala-1","ala1")):
    """@param que los trozos que se esculpen: suelto, cada uno es el de criaturas/buho.py"""
    e=Escultura(((-11,-12,-10),(11,13,10)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    if "cuerpo" in que: e.pon(e.bola((0,-2.5,0),(6,7.6,5.4)),"pluma")
    if "cabeza" in que: e.pon(e.bola((0,5,-.4),(5.8,4.8,5)),"pluma",1)
    if "cuerpo" in que: e.tinta(np.maximum(e.bola((0,-4,-4),(4.2,5.8,3.6)),e.d),"pecho")
    for q in(-1,1):
        if f"ala{q}" in que: e.pon(e.bola((q*5.4,-2.5,.8),(1.7,6.2,4),giro(z=q*8)),"ala",.3)
        if f"penacho{q}" in que: e.pon(e.tubo([(q*3.2,8,-1.5),(q*5.0,11.8,-1.8)],[1.5,.2]),"ala",.5)
        if "cabeza" in que: e.pon(e.bola((q*2.5,5.4,-4.1),(2.5,2.5,1.1)),"cara"); e.pon(e.bola((q*2.4,5.4,-5),(1.5,1.5,.7)),"iris"); e.pon(e.bola((q*2.3,5.4,-5.55),(.85,.85,.4)),"negro"); e.pon(e.bola((q*2.3-.35,5.9,-5.85),(.3,.3,.2)),"blanco")
        if "garras" in que:
            for k in(-1,0,1): e.pon(e.bola((q*2.2+k*.8,-10,-3),(.5,.6,1.3)),"pico")
    if "cabeza" in que: e.pon(e.tubo([(0,4.4,-5),(0,2.8,-6.2)],[.95,.2]),"pico")
    return e,dict(pluma=M((134,92,58),.1,dibujo=lambda x,y,z,g:np.where((y+np.abs(((x*1.0)%2)-1))%2<.4,.8,1.)),ala=M((96,62,42),.1,dibujo=lambda x,y,z,g:np.where((y+np.abs(((z*1.0)%2)-1))%1.8<.45,.72,1.)),pecho=M((224,196,150),.08,dibujo=lambda x,y,z,g:np.where((y+np.abs(((x*1.2)%2)-1))%1.9<.45,.72,1.)),cara=M((240,224,190),.05),iris=M((255,180,40),.4),negro=M((18,16,22),.8),blanco=M((255,255,255),0,luz=True),pico=M((230,160,50),.3))

def guitarra():
    e=Escultura(((-9,-19,-5),(9,20,5)),DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90)
    d=e.unir(e.disco((0,-10.5,0),6.8,1.7,.3,g),e.disco((0,-2.6,0),5.1,1.7,.3,g),1.8)
    e.pon(d,"aro"); e.tinta(np.maximum(z+1.2,e.unir(e.disco((0,-10.5,0),6.2,9,0,g),e.disco((0,-2.6,0),4.5,9,0,g),1.8)),"tapa")
    e.pon(e.disco((0,-4.6,-1.6),2.5,.45,0,g),"roseta"); e.pon(e.disco((0,-4.6,-1.7),1.75,.6,0,g),"negro")
    e.pon(e.bloque((0,5.5,-1.6),(1.05,8.2,.55),.1),"mastil")
    for k in range(9): e.pon(e.bloque((0,12.6-k*1.45,-2.15),(1.05,.12,.15)),"oro")
    e.pon(e.bloque((0,16,-1.4),(1.6,2.4,.55),.15),"aro")
    for q in(-1,1):
        for k in range(3): e.pon(e.bola((q*2.1,14.6+k*1.4,-1.4),(.55,.38,.4)),"oro")
    e.pon(e.bloque((0,-11.8,-1.9),(2.6,.55,.35),.1),"mastil")
    return e,dict(aro=M((112,52,30),.4),tapa=M((222,160,82),.3,dibujo=lambda x,y,z,g:np.where((x+.2*np.sin(y))%1.1<.2,.9,1.)),roseta=M((170,40,44),.2,dibujo=lambda x,y,z,g:np.where((np.arctan2(y+4.6,x)*6)%2<1,1.,1.7)),negro=M((26,18,16),0),mastil=M((62,36,28),.25),oro=ORO)

def alas():
    e=Escultura(((-21,-14,-4),(21,16,4)),DADO)
    for q in(-1,1):
        e.pon(e.tubo([(q*1.5,0,0),(q*7,8,0),(q*14,12.5,0),(q*19,11.5,0)],[1.3,1.2,.9,.4]),"nervio")
        for k,(a,b,c,l) in enumerate(((18,10.5,-62,5),(15.8,11,-68,7.6),(13.4,10.8,-74,9.6),(10.8,9.6,-80,10.6),(8.4,7.8,-86,10.4),(6,5.4,-90,9.4),(3.8,2.6,-92,7.4))):
            w=np.radians(c); u=np.array((q*np.cos(w)*.75,np.sin(w),0)); p=np.array((q*a,b,.15*k-.4))
            e.pon(e.bola(p+u*l*.55,(2.15,l*.66,.42),giro(z=q*(90+c)*.75)),("p1","p2","p3")[k%3])
        for k in range(6):
            a,b=17.5-k*2.9,(9.6,10.2,9.2,7.2,4.8,2.0)[k]
            e.pon(e.bola((q*a,b,-1.1),(1.6,2.9,.4),giro(z=q*(22-k*4))),("p3","p1","p2")[k%3])
    e.pon(e.bola((0,0,0),(2.2,2.6,1.4)),"nervio",.4); e.pon(e.bola((0,0,-1.3),(1.1,1.4,.6)),"gema")
    return e,dict(nervio=ORO,p1=M((112,226,232),.25),p2=M((84,150,240),.25),p3=M((150,112,238),.25),gema=M((255,236,150),0,luz=True))

def farol():
    e=Escultura(((-9,-13,-9),(9,14,9)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    r=np.sqrt(x*x+z*z)
    e.pon(e.bola((0,0,0),(7,6.2,7)),"papel"); a=np.arctan2(x,-z)
    e.tinta(np.maximum(np.abs(((a/(np.pi/6))%1)-.5)*-1+.42,np.maximum(np.abs(y)-5.6,e.d)),"costura")
    for q in(-1,1): e.pon(e.disco((0,q*5.7,0),3.4,.7,.2),"negro"); e.pon(e.aro((0,q*5.2,0),3.5,.35),"oro")
    e.pon(e.aro((0,8,0),1.6,.4,giro(x=90)),"oro")
    e.pon(e.hueso((0,-6.4,0),(0,-8.4,0),.4),"oro"); e.pon(e.tubo([(0,-8.4,0),(0,-12.6,0)],[.7,1.15]),"borla")
    for q in(-1,1): e.pon(e.bola((q*2.2,.7,-6.5),(.75,1.0,.5)),"negro")
    e.pon(e.tubo([(-1.4,-1.1,-6.9),(0,-1.9,-7.0),(1.4,-1.1,-6.9)],[.3,.38,.3]),"negro")
    for q in(-1,1): e.pon(e.bola((q*3.7,-.9,-5.8),(.85,.5,.4)),"rubor")
    return e,dict(papel=dict(c=(255,196,96),luz=True),costura=dict(c=(240,150,58),luz=True),negro=M((44,30,34),.2),oro=ORO,borla=M((210,44,58),.15,dibujo=lambda x,y,z,g:np.where((x*3)%1.2<.4,.75,1.)),rubor=dict(c=(255,130,96),luz=True))


# --- Más armas
def sarten():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90)
    d=np.maximum(e.disco((0,9.5,0),8.6,1.7,.5,g),-e.disco((0,9.5,-1.6),7.5,1.7,.3,g)); e.pon(d,"hierro")
    e.pon(e.hueso((0,1.6,.2),(0,-6,.2),1.0),"hierro"); e.pon(e.hueso((0,-6,.2),(0,-18,.2),1.25),"madera"); e.pon(e.aro((0,-19.4,.2),1.2,.45,g),"hierro")
    for k in (-8,-16): e.pon(e.aro((0,k,.2),1.2,.4),"laton")
    # Un huevo frito, con su puntilla.
    a=np.arctan2(y-9.3,x); r=np.hypot(x,y-9.3)
    e.pon(np.maximum(r-(4.9+.55*np.sin(a*3+.6)+.35*np.sin(a*7)),np.abs(z+.5)-.6),"clara")
    e.tinta(np.maximum(4.35+.55*np.sin(a*3+.6)+.35*np.sin(a*7)-r,np.maximum(np.abs(z+.5)-.7,e.d)),"puntilla")
    e.pon(e.bola((.7,9.8,-1.1),(2.1,2.1,1.3)),"yema")
    return e,dict(hierro=M((52,56,66),.45,metal=.35),madera=MAD,laton=ORO,clara=M((250,247,236),.25),puntilla=M((214,160,84),.1),yema=M((255,186,36),.6))

def jamon():
    e=Escultura(CAJA,DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.tubo([(0,-12,0),(-.4,-6,0),(-.8,0,0),(-.6,8,0),(.2,14,0)],[1.5,2.2,4.2,6.4,4.6]),"corteza",.8)
    e.pon(e.bola((-.3,8.5,0),(6.9,8.4,5.2)),"corteza",1.5)
    corte=np.maximum(-z-2.6+.02*(y-8)**2,e.d)
    e.quita(np.maximum(z+2.9,np.maximum(np.abs(y-8)-7.5,-9-z)))
    r=np.hypot(x+.3,(y-8.2)*.82); frente=np.maximum(z+2.2,e.d)
    e.tinta(np.maximum(frente,np.abs(y-8)-7.6),"grasa"); e.tinta(np.maximum(frente,r-5.1),"magro"); e.pon(e.disco((1.1,5.4,-2.7),1.25,.5,.1,giro(x=90)),"hueso")
    e.pon(e.hueso((0,-19,0),(0,-11,0),1.25),"cana"); e.pon(e.bola((-.7,-20,-.2),(1.1,1.4,1.7)),"pezuna"); e.pon(e.bola((.8,-20,-.2),(1.1,1.4,1.7)),"pezuna")
    for k in (-12.6,-11.6): e.pon(e.aro((0,k,0),1.55,.45),"cuerda")
    e.pon(e.bloque((2.6,-13.6,-.6),(1.2,1.7,.35),.1,giro(z=18)),"etiqueta")
    return e,dict(corteza=M((168,104,48),.4,dibujo=lambda x,y,z,g:.9+.14*np.sin(x*1.3+y*.7)*np.sin(y*.9-z)),grasa=M((250,226,192),.3),magro=dict(c=(176,42,44),brillo=.45,dibujo=lambda x,y,z,g:np.where(np.abs(np.sin(x*1.1+.9*np.sin(y*.8)))<.17,1.5,1.)),hueso=M((246,236,214),.2),cana=M((196,142,82),.3),pezuna=M((40,32,34),.5),cuerda=M((240,232,214),.05),etiqueta=M((196,34,46),.2))

def pizza(picante=False):
    """Una pizza entera, de pie y con la cara hacia delante, con una porción a medio sacar."""
    e=Escultura(((-13,-13,-4),(13,13,4)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    g=giro(x=90); r=np.hypot(x,y); a=np.degrees(np.arctan2(y,x))
    e.pon(e.disco((0,0,.6),10.6,.8,.3,g),"masa"); e.pon(e.aro((0,0,0),10.4,1.25,g),"borde",.5)
    e.tinta(np.maximum(z+.1,r-9.7),"tomate"); e.pon(np.maximum(e.disco((0,0,-.35),8.9+.0,.55,.2,g),r-8.9-.5*np.sin(np.radians(a*9))),"queso",.2)
    if picante:
        for q,w in ((0,0),(5.2,20),(5.4,92),(5.2,160),(5.6,232),(5.3,304)):
            c=(q*np.cos(np.radians(w)),q*np.sin(np.radians(w)),-1.0); e.pon(e.disco(c,1.9,.45,.15,g),"salami")
        for q,w in ((3,55),(7,125),(3.2,200),(7.2,266),(6.8,345)):
            c=np.array((q*np.cos(np.radians(w)),q*np.sin(np.radians(w)),-1.2)); e.pon(e.bola(c,(1.3,.5,.5),giro(z=w)),"guindilla")
    else:
        for q,w in ((1,40),(5.6,10),(5.4,84),(5.6,150),(5.2,222),(5.6,296)):
            c=(q*np.cos(np.radians(w)),q*np.sin(np.radians(w)),-1.0); e.pon(e.bola(c,(1.9,1.7,.6)),"mozzarella")
        for q,w in ((3.6,55),(6.8,118),(3.4,190),(7,258),(3.5,330)):
            c=np.array((q*np.cos(np.radians(w)),q*np.sin(np.radians(w)),-1.3)); e.pon(e.bola(c,(1.7,.8,.4),giro(z=w+40)),"albahaca")
    for w in (30,90,150):  # los cortes
        n=np.array((-np.sin(np.radians(w)),np.cos(np.radians(w)))); e.quita(np.maximum(np.abs(x*n[0]+y*n[1])-.28,np.maximum(z+.4,-4-z)))
    return e,dict(masa=M((226,176,108),.2),borde=M((222,160,84),.35,fino=8),tomate=M((198,52,34),.3),queso=M((252,206,96),.4,dibujo=lambda x,y,z,g:.94+.1*np.sin(x*1.7)*np.sin(y*1.5)),
        mozzarella=M((255,248,228),.4),albahaca=M((70,142,58),.3),salami=M((178,44,40),.4,dibujo=lambda x,y,z,g:.92+.14*np.sin(x*5)*np.sin(y*5)),guindilla=M((226,38,30),.5))

def guadana():
    e=Escultura(((-17,-21,-5),(8,21,5)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.tubo([(0,-20,0),(.8,-8,0),(-.4,4,0),(.4,17,0)],[1,.95,.95,1.05]),"madera"); e.pon(e.hueso((.6,-6,0),(3.6,-5,0),.65),"madera"); e.pon(e.hueso((3.6,-6.6,0),(3.6,-3.2,0),.8),"cuero")
    # La hoja, en arco hacia delante.
    r=np.hypot(x-.5,(y-1.5)); a=np.degrees(np.arctan2(y-1.5,-(x-.5))); t=np.clip((88-a)/76,0,1)
    d=np.maximum(np.abs(r-(15.4-1.2*t))-np.clip(2.3*(1-t)**.6,.08,3)+.2,np.maximum(np.maximum(a-92,8-a),np.abs(z)-.7))
    e.pon(d,"acero"); e.tinta(np.maximum(r-(14.4-1.2*t),np.maximum(d,e.d)),"filo")
    e.pon(e.bloque((.4,16.8,0),(1.7,1.9,1.5),.4),"oro")
    # Un manojo de espigas atado al mango.
    for k,(q,w) in enumerate(((-2.4,-16),(0,0),(2.4,16))):
        p=np.array((1.2+q*.5,8.5,-1.5)); f=p+np.array((np.sin(np.radians(w))*6,6.4,0)); e.pon(e.hueso((1.2,4,-1.4),f,.3),"paja")
        for m in range(4):
            c=p+(f-p)*(.35+m*.22)
            for s in (-1,1): e.pon(e.bola(c+np.array((s*.6,0,-.1)),(.55,.95,.5),giro(z=-s*24)),"grano")
    e.pon(e.aro((.4,5,0),1.2,.6),"cinta")
    return e,dict(madera=MAD,cuero=CUERO,acero=ACERO,filo=M((226,234,244),.6,metal=.3),oro=ORO,paja=M((206,162,70),.1),grano=M((244,196,82),.25),cinta=M((206,46,60),.2))

def brazos(l, puntas, radios, m, punta, cuerda_, nudo, bola=1.0):
    """Los brazos de una ballesta, su remate y la cuerda. @param puntas q -> por dónde pasa cada brazo @param nudo dónde se junta la cuerda"""
    for q in (-1,1):
        p=[np.array(k,float) for k in puntas(q)]; n=len(p)+2; l.tubo(curva(p,n),list(np.interp(np.linspace(0,1,n),np.linspace(0,1,len(radios)),radios)),m,6,"b"); fin=p[3]; v=unitario(p[3]-p[2])*bola
        l.tronco(fin-v*.9,fin+v*.9,bola,bola*.85,punta,6); cuerda(l,fin+(0,0,-.3),nudo,cuerda_)

def ballesta(tension=0.0, cargada=False):
    e=Escultura(((-14,-17,-5),(14,17,5)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.bloque((0,-2,0),(1.5,12.5,1.3),.4),"madera"); e.pon(e.bloque((0,-13.4,.6),(1.9,3.2,1.7),.8),"madera"); e.tinta(np.maximum(np.where((y+x)%3<1.3,-1.,1.),np.maximum(np.abs(y+7.5)-3.4,e.d)),"cinta")
    e.pon(e.bloque((0,-3.6,2.2),(.45,1.6,1.2),.3),"oro")
    baja=2.6*tension
    e.pon(e.bola((0,9.6,-.4),(2.1,2.1,1.8)),"oro"); e.pon(e.bola((0,9.6,-2),(1,1,.7)),"luz")
    if cargada:
        e.pon(e.hueso((0,-4,-1.8),(0,12,-1.8),.75),"papel"); e.tinta(np.maximum(np.where((y*1.2+x)%2.4<1.2,-1.,1.),np.maximum(np.maximum(np.abs(y-4)-8,z+1.2),np.maximum(np.abs(x)-1,e.d))),"cinta"); e.pon(e.hueso((0,12,-1.8),(0,15.6,-1.8),1.25,.1),"rosa")
    color=lambda u,v,P: np.where((np.abs(np.abs(P[...,0])-6.2)<.9)[...,None],ORO["c"],np.where(P[...,0:1]<0,(206,40,58),(250,190,48)))
    return Mixta(e,lambda l: brazos(l,lambda q: [(0,9,0),(q*5,10-baja*.3,0),(q*9.4,8-baja,0),(q*(12-.8*tension),4.4-baja*1.6,0)],[1.4,1.2,.95,.55],M((255,255,255),.45,pinta=color),ORO,M((240,236,226),.1),(0,4.4-9*tension if tension else 3.6,-1.5),1.1)),dict(madera=MAD,cinta=M((232,240,250),.2),oro=ORO,luz=M((130,240,255),0,luz=True),papel=M((255,250,240),.1),rosa=M((255,96,160),.2))

def arco(tension=0.0):
    """El arco Enredadera con la cuerda tensada y su flecha."""
    e,p=enredadera()
    if tension:
        c=e.materiales.index("cuerda"); hueco=(e.m==c)&(np.abs(e.p[...,1])<16.4); e.d=np.where(hueco,np.maximum(e.d,.4),e.d)
        t=3.4+8.2*tension
        e.pon(e.hueso((t,0,0),(t-15,0,0),.42),"asta"); e.pon(e.hueso((t-14.6,0,0),(t-17.4,0,0),1.05,.1),"punta")
        for s in (-1,1): e.pon(e.bola((t-1.4,s*.8,0),(1.6,.75,.3),giro(z=-s*20)),"petalo")
        e=Mixta(e,lambda l,p=p: [cuerda(l,(3.4,q*16.8,0),(t,0,0),p["cuerda"]) for q in (-1,1)])
    return e,{**p,"asta":M((206,168,92),.1),"punta":M((98,176,64),.3)}

# --- Instrumentos
def trompeta():
    """Con el tubo como el de verdad: la boquilla arriba a la derecha, la campana arriba a la izquierda y los tres pistones en medio. Al tocarla, arriba es x positiva, y la derecha, z negativa."""
    e=Escultura(((-8,-18,-7),(9,18,8)),.4); y=e.p[...,1]; R=.66
    vuelta=lambda y0,q,wa,wb:[(-.35+3.25*np.cos(t),y0+q*3.25*np.sin(t),wa+(wb-wa)*t/np.pi) for t in np.linspace(0,np.pi,9)]
    # La campana: desde el primer pistón, por debajo, da la vuelta detrás y sale por arriba.
    e.pon(e.tubo([(-3.6,-3.4,0),(-3.6,-6,.3)]+vuelta(-8.6,-1,1.9,.6)[::-1]+[(2.9,-3,1.9),(2.9,4,1.9)],[R]*13),"oro")
    r=np.hypot(e.p[...,0]-2.9,e.p[...,2]-1.9); boca=lambda g:g+5.0*np.clip((y-3)/13.6,0,1)**3.4
    e.pon(np.maximum((np.abs(r-boca(R-.05))-.42)*.8,np.maximum(3-y,y-16.7)),"oro"); e.tinta(np.maximum(np.maximum(r-boca(R-.05),5-y),e.d),"dentro"); e.pon(e.aro((2.9,16.5,1.9),R+4.65,.5),"claro")
    # La boquilla y su tubo, que vuelve por delante hasta el tercer pistón.
    e.pon(e.tubo([(2.9,-11,-1.9),(2.9,-3,-1.9),(2.9,5,-1.9)]+vuelta(7.6,1,-1.9,-.4)+[(-3.6,3.4,0)],[R]*13),"oro")
    e.pon(e.hueso((2.9,-11.4,-1.9),(2.9,-14.6,-1.9),.62,.5),"plata"); e.pon(e.hueso((2.9,-14.6,-1.9),(2.9,-16.4,-1.9),.5,1.35),"plata"); e.pon(e.disco((2.9,-16.9,-1.9),1.55,.5,.2),"plata")
    # Los pistones, con sus tapas y los botones de nácar.
    g=giro(z=90)
    for k in (-3.4,0,3.4):
        e.pon(e.hueso((3.4,k,0),(-5.6,k,0),1.25),"oro")
        for q,w,l in ((4.2,1.5,.55),(-6.1,1.5,.6),(.4,1.4,.3),(-2.2,1.4,.3)): e.pon(e.disco((q,k,0),w,l,.15,g),"plata")
        e.pon(e.hueso((4.6,k,0),(6.4,k,0),.4),"plata"); e.pon(e.disco((6.7,k,0),1.15,.35,.1,g),"claro"); e.pon(e.disco((7.1,k,0),.85,.3,.1,g),"nacar")
    # Las bombas del tercer y del primer pistón, y la anilla para el dedo.
    for q,l in ((1,9.2),(-1,7.2)): e.pon(e.tubo([(.4,q*3.4,-1.2),(.4,q*(l-1),-1.2),(-.4,q*l,-1.2),(-1.4,q*l,-1.2),(-2.2,q*(l-1),-1.2),(-2.2,q*3.4,-1.2)],[.5]*6),"claro")
    e.pon(e.aro((1.7,7,-1.2),.95,.32,giro(x=90)),"plata")
    # Los refuerzos, los casquillos y el gancho del meñique.
    for k in (-7.4,7): e.pon(e.hueso((2.9,k,-1.9),(2.9,k,1.9),.36),"claro")
    for p in ((2.9,-10.8,-1.9),(2.9,6.8,-1.9),(-3.6,6.8,-.4),(2.9,-8.2,1.9),(-3.6,-8.2,.6)): e.pon(e.disco(p,.95,.5,.1),"plata")
    e.pon(e.tubo([(3.4,5,-1.9),(4.6,5.3,-1.9),(4.9,6.3,-1.9),(4.4,7,-1.9)],[.36]*4),"claro")
    return e,dict(oro=M((236,172,52),.75,metal=.5,dibujo=lambda x,y,z,g:1+.12*np.sin(y*.55-x*.3)),claro=M((255,212,108),.75,metal=.4),plata=M((206,212,226),.75,metal=.5),dentro=M((214,150,46),.35,dibujo=lambda x,y,z,g:np.clip(.45+.055*(y-5),.45,1.1)),nacar=M((250,246,240),.6))

def castanuelas():
    e=Escultura(((-10,-9,-5),(10,12,5)),DADO)
    for q in (-1,1):
        g=giro(z=-q*14); c=np.array((q*4.6,-1.6,0))
        for s,f in ((-1,-7),(1,7)):
            k=giro(x=-s*9)@np.eye(3); d=e.bola(c+(0,0,s*1.5),(4.1,4.9,1.7),g); d=np.maximum(d,-e.bola(c+(0,0,s*.4),(3.1,3.9,1.2),g)); e.pon(d,"madera"); e.pon(e.bola(c+(q*-.9,4.6,s*1.4),(2,1.3,1.1),g),"madera",.4)
            e.tinta(np.maximum(np.abs(e.bola(c+(0,0,s*3),(2.4,2.9,2.4),g))-.35,e.d),"oro")
        e.pon(e.tubo([c+(-q*.9,4.8,0),c+(-q*1.6,8,0),c+(-q*3.4,10.4,0)],[.65]*3),"cordon"); e.pon(e.tubo([c+(q*.4,5,0),c+(q*2,8.4,0),c+(q*2.6,6.6,-.4)],[.5,.6,.8]),"cordon")
    e.pon(e.bola((0,9.4,0),(1.5,1.2,1.2)),"cordon")
    return e,dict(madera=M((92,42,30),.6,dibujo=lambda x,y,z,g:.92+.12*np.sin(y*2+np.sin(x))),oro=ORO,cordon=M((214,36,54),.2))

def tambor(caja=False):
    """@param caja sin los palillos ni el asa, con las anillas de la correa"""
    e=Escultura(((-11,-9,-10),(11,16,10)),DADO); x,y,z=(e.p[...,k] for k in range(3)); r=np.hypot(x,z); a=np.arctan2(x,-z)
    e.pon(e.disco((0,-1,0),8,6,.3),"rojo"); e.pon(e.disco((0,5.2,0),7.7,.9,.3),"parche"); e.pon(e.disco((0,-7.2,0),7.7,.8,.3),"parche")
    for k in (4.6,-6.6): e.pon(np.maximum(np.abs(r-8.3)-.6,np.abs(y-k)-.9),"madera")
    zig=np.abs(((a/(np.pi/5))%2)-1)*9.4-5.7
    e.pon(np.maximum(np.maximum(np.abs(r-8.3)-.35,(np.abs(y-zig)-.75)*.6),np.abs(y+1)-5),"cuerda")
    if caja:
        for q in (-1,1): e.pon(e.aro((q*9.5,3.4,0),1.0,.45,giro(x=90)),"madera")
    else:
        for s,(p,q) in enumerate((((-6.6,6.8,-3),(5.2,8.8,2.6)),((6,6.8,-4.4),(-4.6,8.8,3.6)))):
            e.pon(e.hueso(p,q,.65),"palo"); e.pon(e.bola(q,(1.25,1.25,1.25)),"palo")
        e.pon(e.tubo([(-8.2,3,0),(-6,11,0),(0,14.6,0),(6,11,0),(8.2,3,0)],[.6,.7,.8,.7,.6]),"cuero")
    # De cerca se ve el parche gastado por los palillos, y el aro por debajo.
    piel=M((198,182,150),.05,dibujo=lambda x,y,z,g:.86+.14*np.clip((np.hypot(x,z)-1.4)/2.8,0,1)-.16*(np.abs(np.hypot(x,z)-6.3)<.3)+.02*np.sin(x*5.1+z*3.7)) if caja else M((248,238,214),.2)
    return e,dict(rojo=M((190,34,48),.45,dibujo=lambda x,y,z,g:np.where(np.abs(y+1)<1.3,1.12,1.)),parche=piel,madera=M((236,182,70),.35),cuerda=M((250,246,236),.1),palo=M((222,170,104),.3),cuero=CUERO)

def gaita():
    e=Escultura(((-13,-15,-7),(13,18,7)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    d=e.unir(e.bola((-1,-1,0),(8,5.6,4.8),giro(z=18)),e.bola((4.6,2.6,0),(4.2,4,3.8)),2.5); e.pon(d,"tela"); e.tinta(np.maximum(np.minimum(np.abs((x*.8+y)%4-2)-.45,np.abs((x*.8-y)%4-2)-.45),d),"cuadro")
    def cano(p,q,r,b=1.5):
        p,q=np.array(p,float),np.array(q,float); e.pon(e.hueso(p,q,r),"madera")
        for t in (.3,.62): e.pon(e.bola(p+(q-p)*t,(r+.45,)*3),"hueso")
        e.pon(e.hueso(q-(q-p)*.09,q,r*1.0,r*b),"hueso")
    cano((-5,3,1),(-9,15.6,2),.95); cano((-2,4,1.5),(-2.6,13,2.6),.85); cano((6,5.4,-1),(9.6,13,-2.4),.7,1.2); cano((5,-1.6,-1),(8.4,-13.4,-2.6),.95,1.9)
    # Flecos y borlas entre los tubos.
    e.pon(e.tubo([(-8.2,12.6,1.8),(-5,9.4,2),(-2.5,10.4,2.4)],[.35]*3),"fleco")
    for p in ((-6.6,10.4,1.8),(-5,9.2,2),(-3.6,9.6,2.2)): e.pon(e.hueso(p,np.array(p)-(0,2.2,0),.35,.75),"fleco")
    for k in range(3): e.tinta(e.bola((6.3+k*.7,-6.2-k*2.1,-2.9),(.6,.6,1)),"negro")
    return e,dict(tela=M((24,76,150),.12),cuadro=M((250,206,70),.1),madera=M((60,34,28),.5),hueso=M((246,236,212),.4),fleco=M((206,40,56),.1),negro=M((14,10,12)))

#: Lo que mide la gaita puesta, respecto a la figura del jugador, y el punto de la escultura que queda en el centro de su modelo.
PUESTA, CENTRO = 1.45, (-8.5, 2.5, -2.5)
def gaita_puesta():
    """Como se lleva al tocarla: el fuelle bajo el brazo izquierdo, el soplete en la boca, el puntero entre las manos y el roncón sobre el hombro. Los puntos, en la figura del jugador: x a su izquierda, y hacia abajo y z hacia atrás."""
    e=Escultura(((-21,-21,-18),(4,26,13)),.4); y,z=e.p[...,1],e.p[...,2]
    def F(x,y,z): return np.array((-x,-y,z),float)*PUESTA
    d=e.unir(e.bola(F(6.6,7,.2),(4.6,5.4,6.1),giro(z=10)),e.bola(F(5,6,-4.6),(3.7,3.9,4.1)),3.0); e.pon(d,"tela"); e.tinta(np.maximum(np.minimum(np.abs((y*.8+z)%4.4-2.2)-.42,np.abs((y*.8-z)%4.4-2.2)-.42),d),"cuadro")
    def cano(p,q,r,b,aros):
        p,q=F(*p),F(*q); e.pon(e.hueso(p,q,r),"madera")
        for t in aros: e.pon(e.hueso(p+(q-p)*(t-.018),p+(q-p)*(t+.018),r+.42),"hueso")
        e.pon(e.hueso(q-(q-p)*.05,q,r*1.05,r*b),"hueso")
    cano((3.6,3.4,-5.6),(.35,-2,-4.9),.7,1,(.16,)); cano((2.6,5.2,-6.8),(-2,12.8,-8.7),.8,2,(.07,.9)); cano((6.4,3.6,-.4),(9,-15.5,5.4),1,1.7,(.2,.42,.64,.86)); cano((4.9,3.8,-3),(7.7,-6.4,-2.2),.7,1.5,(.4,.75))
    for k in range(6): e.tinta(e.bola(F(2.6,5.2,-6.8)*(.76-.1*k)+F(-2,12.8,-8.7)*(.24+.1*k)+(0,.4,-.9),(.45,.45,.8)),"negro")
    # El cordón con flecos, del roncón a la ronqueta.
    a,b=F(8.05,-8.6,3.3),F(7.35,-4.6,-2.3); cuelga=lambda t:a*(1-t)+b*t-(0,9.6*t*(1-t),0); e.pon(e.tubo([cuelga(t) for t in (0,.25,.5,.75,1)],[.38]*5),"fleco")
    for t in np.linspace(.1,.9,7): e.pon(e.hueso(cuelga(t),cuelga(t)-(0,2.6,0),.3,.5),"fleco")
    return e,gaita()[1]

def cencerro():
    e=Escultura(((-8,-9,-7),(8,13,7)),DADO); x,y,z=(e.p[...,k] for k in range(3)); t=np.clip((5-y)/12,0,1)
    w,p=3.4+2.4*t,2.3+2.1*t; f=np.maximum(np.hypot(x/w,z/p)*.5+np.maximum(np.abs(x)/w,np.abs(z)/p)*.5-1,0)*3+np.minimum(np.maximum(np.abs(x)/w,np.abs(z)/p)-1,0)*3
    d=np.maximum(f,np.maximum(-7-y,y-5)); e.pon(np.maximum(d,-np.maximum(f+1.1,y-3.8)),"cobre");
    e.pon(np.maximum(np.abs(f)-.5,np.abs(y+6.2)-.75),"claro"); e.pon(e.hueso((0,3,0),(0,-6.5,0),.45),"hierro"); e.pon(e.bola((0,-7,0),(1.6,1.6,1.6)),"hierro")
    e.pon(e.aro((0,6.2,0),1.8,.6,giro(x=90)),"cobre")
    e.pon(np.maximum(np.abs(np.hypot(x,(y-8.2)*1.15)-4.2)-.6,np.maximum(np.abs(z)-1.5,5.6-y)),"cuero"); e.pon(e.bloque((0,12,0),(1.6,.8,1.9),.2),"claro")
    for k in range(5):
        a=k*2*np.pi/5; e.pon(e.bola((np.sin(a)*2,-.6+np.cos(a)*2,-3.7),(.9,.9,.45)),"petalo")
    e.pon(e.bola((0,-.6,-3.9),(.95,.95,.5)),"rosa")
    return e,dict(cobre=M((184,112,62),.5,metal=.5),claro=ORO,hierro=ACERO2,cuero=CUERO,petalo=M((250,250,255),.1),rosa=M((222,52,86),.2))

def silbato():
    l=Liso(3.5); g=giro(x=90); plata,cordon,rojo=M((196,206,222),.7,metal=.5),M((38,92,190),.15),(206,44,60)
    def huella(u,v,P):
        """La insignia: una huella de gato."""
        x,y=P[...,0]-3,P[...,1]+1.4; r=np.hypot(x,y); q=np.ones((*x.shape,3))*(196,206,222); q[r<3.2]=(150,28,44); q[r<2.85]=rojo
        h=(x/1.45)**2+((y+.95)/1.0)**2<1
        for k in (-1.55,0,1.55): h|=((x-k)/.58)**2+((y-1.25+abs(k)*.35)/.78)**2<1
        q[h]=(255,250,244); return q
    l.tronco((3,-1.4,-2.3),(3,-1.4,2.3),4.7,4.7,plata,16,"ab",None,huella)
    hueco=lambda u,v,P: np.where((np.abs(P[...,0]+.5)<1.1)&(np.abs(P[...,2])<1.7),.16,1.)
    boca=lambda u,v,P: np.where((np.abs(P[...,1]-1.6)<.8)&(np.abs(P[...,2])<1.5),.2,1.)
    l.caja((-3.2,1.6,0),(5,1.7,2.2),plata,pinta=dict(a=hueco,o=boca),filo=.12)
    l.aro((7.9,2.0,0),1.2,.4,plata,g,7,4); l.tubo(curva([(8,3.0,0),(6.4,6.8,0),(1.4,8,0),(-3.4,6.6,0)],6),.42,cordon,4)
    return l,None

def bocina(que=None):
    """@param que «cuerno» o «pera», para dibujarlos por separado al tocarla"""
    l=Liso(2.4); oro,claro,dentro=M((226,160,44),.7,metal=.55),M((255,214,112),.7,metal=.4),M((196,126,40),.35,metal=.3)
    if que!="pera":
        fondo=lambda u,v,P: np.clip((P[...,1]-2)/13,.3,1.05)
        l.torno([(-6,1.3),(0,1.4),(4,1.75),(8,2.9),(11.5,4.5),(14,6.0),(16.2,7.5)],oro,10)
        l.torno([(4.5,1.2),(8,2.4),(11.5,4.0),(14,5.5),(16.2,7.1)],{**dentro,"pinta":fondo},10,dentro=True)
        l.tronco((0,4.4,0),(0,4.5,0),1.3,1.3,M((40,24,12),0),10,"b",lados=())
        l.torno([(15.1,7.1),(15.6,7.8),(16.4,7.7),(16.5,7.0)],claro,10)
        for h,w in ((-1.4,1.9),(-5.4,2.2)): l.torno([(h-.7,1.3),(h,w),(h+.7,1.3)],claro,10)
    if que!="cuerno":
        def laurel(P):
            """Las hojas del torneo, pintadas en la goma."""
            x,y=np.abs(P[...,0]),P[...,1]; h=np.zeros(x.shape,bool)
            for k in range(6):
                t=np.radians(-72+k*27); c,s=np.cos(t)*3.0,np.sin(t)*3.3; w=t+np.pi/2-.45; u=(x-c)*np.cos(w)+(y-s)*np.sin(w); v=-(x-c)*np.sin(w)+(y-s)*np.cos(w); h|=(u/1.25)**2+(v/.62)**2<1
            return np.where((h&(P[...,2]<0))[...,None],(250,204,84),(176,28,46))
        with l.en((0,-9.8,0)): l.bola((0,0,0),(4.3,4.9,4.3),M((255,255,255),.6),6,10,laurel,3)
    return l,None

# --- Objetos de feria
def confeti():
    e=Escultura(((-9,-16,-9),(9,16,9)),DADO); x,y,z=(e.p[...,k] for k in range(3)); r=np.hypot(x,z)
    w=2.6+2.6*np.clip((y+9)/18,0,1); e.pon(np.maximum(np.maximum(r-w,-(r-w+1)*np.where(y>4,1,-9))*.9,np.maximum(-9-y,y-9)),"tubo")
    a=np.arctan2(x,-z); e.tinta(np.maximum(np.where((a/(np.pi/4)+y*.22)%2<1,-1.,1.),np.maximum(np.abs(y)-7.6,e.d)),"raya")
    for k in (-8.6,8.6): e.pon(e.aro((0,k,0),w.max()*.52 if k<0 else 5.1,.75),"oro")
    e.pon(e.hueso((0,-9,0),(0,-14.6,0),1.1),"madera"); e.pon(e.bola((0,-15,0),(1.8,.9,1.8)),"oro")
    col=("c1","c2","c3","c4"); az=np.random.default_rng(3)
    for k in range(22):
        t=k*2.399; h=7.6+az.random()*7.4; q=az.random()*(1.6+(h-7)*.75)
        e.pon(e.bloque((np.sin(t)*q,h,-np.cos(t)*q),(.75,.75,.4),.0,giro(z=k*31,y=k*47)),col[k%4])
    return e,dict(tubo=M((44,96,210),.4),raya=M((250,246,240),.3),oro=ORO,madera=MAD,c1=M((255,84,120),0,luz=True),c2=M((255,214,70),0,luz=True),c3=M((90,226,160),0,luz=True),c4=M((110,196,255),0,luz=True))

def pompero():
    e=Escultura(((-9,-15,-6),(9,17,6)),DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90)
    e.pon(e.hueso((0,-14,0),(0,4,0),.85),"mango"); e.pon(e.aro((0,9.4,0),4.6,.8,g),"mango")
    for k in range(5): e.pon(e.aro((0,-12+k*2,0),.85,.45),"claro")
    e.pon(np.maximum(np.hypot(x,y-9.4)-4.4,np.abs(z)-.3),"jabon"); e.tinta(np.maximum(np.abs(np.hypot(x+.8,y-10.2)-2.6)-.4,np.maximum(np.maximum(x+.6,-(y-9)),np.maximum(np.abs(z)-.6,np.hypot(x,y-9.4)-3.8))),"brillo")
    for c,t in (((-6.2,13.6,-1),1.9),((6.4,14.6,0),1.4),((6.6,4.6,-2),1.2)):
        e.pon(e.bola(c,(t,t,t)),"pompa"); e.pon(e.bola((c[0]-t*.4,c[1]+t*.45,c[2]-t*.75),(.4,.4,.3)),"brillo")
    return e,dict(mango=M((255,92,150),.5),claro=M((255,214,232),.4),jabon=dict(c=(176,232,255),luz=True,dibujo=lambda x,y,z,g:np.stack((170+50*np.sin(x*.7+y*.5),215+25*np.sin(y*.8),250+0*x),-1)),pompa=dict(c=(170,226,255),luz=True,dibujo=lambda x,y,z,g:np.stack((190+50*np.sin(y*1.3),214+24*np.cos(x*1.2),250+0*x),-1)),brillo=M((255,255,255),0,luz=True))

def pistola():
    e=Escultura(((-6,-13,-9),(6,17,8)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    # De pie, el cañón apunta hacia arriba y la empuñadura sale hacia z positiva.
    e.pon(e.bloque((0,-1,0),(2.2,8.6,2.6),1),"verde"); e.pon(e.hueso((0,6,0),(0,13,0),1.5,1.1),"naranja"); e.pon(e.aro((0,13.6,0),1.0,.7),"naranja")
    e.pon(e.hueso((0,-6.6,1),(0,-9.6,7),1.7),"verde"); e.pon(e.tubo([(0,-2.4,2.4),(0,-1.6,5.2),(0,-5,5.6),(0,-6.6,4.4)],[.5]*4),"naranja"); e.pon(e.hueso((0,-3,2.4),(0,-3.8,4),.6),"amarillo")
    e.pon(e.hueso((0,-6,-5),(0,2.4,-5),2.7),"agua"); e.tinta(np.maximum(1.8-y,np.maximum(z+2.4,e.d)),"vacio"); e.pon(e.bola((0,-8.6,-4.6),(1.7,1.1,1.7)),"naranja"); e.pon(e.aro((0,4.6,-4.6),1.6,.6),"naranja")
    e.tinta(np.maximum(np.abs(y+1)-.8,np.maximum(np.abs(z)-2.2,e.d)),"amarillo")
    return e,dict(verde=M((64,196,96),.5),naranja=M((255,132,40),.5),amarillo=M((255,222,70),.4),agua=dict(c=(74,176,255),luz=True),vacio=M((206,236,255),.7))

def matasuegras(soplado=False):
    e=Escultura(((-9,-9,-4),(9,25 if soplado else 11,4)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.hueso((0,-8,0),(0,-3.4,0),.9,1.3),"boca")
    if soplado:
        e.pon(e.bloque((0,9.2,0),(2,12.2,1.0),.4),"papel"); e.tinta(np.maximum(np.where(y%4<2,-1.,1.),np.maximum(-2.6-y,e.d)),"raya"); fin=(0,21.2,0)
    else:
        r=np.hypot(x-1.6,y-3.2); a=np.arctan2(y-3.2,x-1.6); d=np.maximum(r-6.2,np.abs(z)-1.9); e.pon(d,"papel"); e.pon(e.bloque((-1,-2.2,0),(1.6,2.4,1.9),.4),"papel")
        e.tinta(np.maximum(np.where((a/(np.pi/8))%2<1,-1.,1.),np.maximum(5.0-r,d)),"raya"); e.tinta(np.maximum(np.abs((r-a*.32)%2.0-1)-.35,np.maximum(r-5,np.maximum(1.4-np.abs(z),d))),"espiral"); fin=(1.6,3.2,-2)
    for k in range(7):
        t=k*2*np.pi/7; e.pon(e.bola(np.array(fin)+(np.cos(t)*1.7,np.sin(t)*1.7,-.3),(1.0,1.0,.5)),"pluma")
    e.pon(e.bola(np.array(fin)+(0,0,-.8),(.8,.8,.5)),"boca")
    return e,dict(boca=M((255,206,70),.4),papel=M((255,74,130),.25),raya=M((255,240,246),.2),espiral=M((160,24,80),.1),pluma=M((90,206,240),.1))

# --- Los objetos del bazar

def pollo():
    e=Escultura(((-9,-18,-8),(9,18,8)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.bola((0,-3.6,0),(4.3,6.2,3.8)),"goma"); e.pon(e.tubo([(0,0,0),(-.5,4,0),(.4,7.6,0),(0,11,-.2)],[2.7,1.9,1.8,2.1]),"goma",.8); e.pon(e.bola((0,12,-.4),(2.7,2.6,2.6)),"goma",.5)
    for k,(yy,r) in enumerate(((13.9,1.2),(15.2,1.35),(14.6,1.15))): e.pon(e.bola((0,yy,-2.0+k*1.7),(.75,r,1.05)),"cresta",.2)
    e.pon(e.hueso((0,12.0,-2.6),(0,11.5,-5.6),1.15,.35),"pico"); e.pon(e.hueso((0,10.9,-2.4),(0,10.1,-4.6),.8,.3),"boca"); e.pon(e.bola((0,9.2,-2.7),(.7,1.3,.6)),"cresta")
    for s in (-1,1):
        e.pon(e.bola((s*1.75,12.9,-1.9),(1.05,1.15,.9)),"blanco"); e.pon(e.bola((s*1.9,12.8,-2.75),(.5,.55,.4)),"negro")
        e.pon(e.tubo([(s*3.6,.2,0),(s*6.2,-2.4,-.2),(s*6.6,-6,-.4)],[1.5,1.25,.5]),"goma",.5)
        e.pon(e.hueso((s*1.9,-8.4,0),(s*2.3,-14.4,0),1.25,.75),"goma",.5); e.pon(e.aro((s*2.2,-12.4,0),.85,.35),"pico")
        for q in (-1,0,1): e.pon(e.hueso((s*2.3,-14.6,0),(s*2.3+q*1.7,-16.4,-1.9),.6,.35),"pico")
    for a,b in ((-1.6,-2.4),(1.4,-4.6),(-.6,-6.6),(2.2,-1.4),(-2.4,-5)): e.tinta(np.maximum(np.hypot(x-a,y-b)-.42,np.maximum(z,e.d)),"poro")
    return e,dict(goma=M((255,206,84),.55),cresta=M((228,48,52),.5),pico=M((255,132,40),.45),boca=M((170,40,44),.2),blanco=M((250,250,246),.5),negro=M((24,22,30),.6),poro=M((226,160,52),.2))

def dado():
    """Un dado de verdad: seis caras planas, los puntos hundidos y las esquinas romas."""
    a=3.6; l=Liso(3.5)
    caras=dict(n=[(0,0),(-a,a),(a,-a),(a,a),(-a,-a)],s=[(-a,a),(a,-a)],a=[(-a,-a),(-a,0),(-a,a),(a,-a),(a,0),(a,a)],b=[(0,0)],e=[(-a,-a),(0,0),(a,a)],o=[(-a,-a),(a,a),(-a,a),(a,-a)])
    def punto(letra):
        """Cuánto entra cada punto en su cara: 1 en el centro y 0 fuera."""
        i,j={"n":(0,1),"s":(0,1),"a":(0,2),"b":(0,2),"e":(1,2),"o":(1,2)}[letra]; r=2.3 if letra=="b" else 1.75
        return lambda P: np.max([1-((P[...,i]-u)**2+(P[...,j]-v)**2)/r**2 for u,v in caras[letra]],axis=0)
    l.caja((0,0,0),(7,7,7),M((214,40,52),.6),canto=1.3,pinta={k:(lambda u,v,P,h=punto(k): np.where(h(P)[...,None]>0,(255,250,240),(214,40,52))) for k in caras},
           alto={k:(lambda P,h=punto(k): -1.1*np.sqrt(np.clip(h(P),0,1))) for k in caras})
    return l,None

def bengala():
    e=Escultura(((-10,-19,-10),(10,19,10)),DADO); az=np.random.default_rng(5)
    e.pon(e.hueso((0,-18,0),(0,3,0),.5),"alambre"); e.pon(e.hueso((0,-1,0),(0,8,0),1.0),"polvora"); e.pon(e.hueso((0,-18,0),(0,-13,0),.95),"mango")
    e.pon(e.bola((0,9,0),(2.1,2.1,2.1)),"blanco")
    for k in range(26):
        v=az.normal(size=3); v/=np.linalg.norm(v); l=5.2+az.random()*4
        e.pon(e.hueso(tuple(v*1.6+(0,9,0)),tuple(v*l+(0,9,0)),.6,.16),("oro","blanco","rosa")[k%3])
        if k%2: e.pon(e.bola(tuple(v*(l+.4)+(0,9,0)),(.65,)*3),("rosa","oro")[k%4//2])
    return e,dict(alambre=ACERO2,polvora=M((116,112,124),.2),mango=M((214,56,96),.4),blanco=M((255,250,226),0,luz=True),oro=M((255,206,84),0,luz=True),rosa=M((255,130,176),0,luz=True))

def traca():
    e=Escultura(((-10,-20,-7),(10,20,7)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    for i,(cx,cz,alto,c) in enumerate(((-4.4,.6,0,"azul"),(4.4,.6,-1,"verde"),(0,-1.4,3.4,"rojo"))):
        e.pon(e.hueso((cx*.8,-19,cz+1),(cx,0,cz+1),.55),"madera")
        e.pon(e.disco((cx,3+alto,cz),2.9,5.6,.4),c)
        h=np.clip((y-(8.4+alto))/5.6,0,1); r=np.hypot(x-cx,z-cz)
        e.pon(np.maximum((r-3.7*(1-h))*.8,np.maximum(8.4+alto-y,y-14.2-alto)),"punta")
        for k in (-1.2,2.6,6.4): e.tinta(np.maximum(np.abs(y-alto-k)-.6,np.maximum(r-3.2,e.d)),"blanco")
        e.pon(e.tubo([(cx,-2.4+alto,cz),(cx+.8,-4.4+alto,cz-1.4),(cx-.2,-6+alto,cz-1.8)],[.4,.35,.3]),"mecha"); e.pon(e.bola((cx-.2,-6.4+alto,cz-1.9),(.75,)*3),"chispa")
    for yy in (.2,1.5): e.pon(np.maximum(np.abs(np.hypot(np.maximum(np.abs(x)-4.2,0),z+.2)-3.9)-.45,np.abs(y-yy-.8)-.55),"cuerda")
    return e,dict(madera=MAD,azul=M((48,104,214),.4),verde=M((40,164,104),.4),rojo=M((222,48,60),.4),punta=M((255,204,72),.45),blanco=M((250,246,238),.3),mecha=M((90,84,80),.1),chispa=M((255,190,70),0,luz=True),cuerda=M((206,168,110),.15))

def bola_cristal():
    e=Escultura(((-10,-12,-10),(10,13,10)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.bola((0,3.2,0),(8,8,8)),"bruma"); d0=e.d.copy()
    r=np.hypot(x,y-3.2); a=np.arctan2(y-3.2,x)
    e.tinta(np.maximum(np.abs(((a/(2*np.pi)+r*.11)%.5)-.25)*np.maximum(r,1.2)*2.6-.55,np.maximum(r-6.6,e.d)),"remolino")
    for p,q in ((-3.4,6.4),(3.6,1),(1.6,7.6),(-4.4,.4),(.4,-1.8)): e.tinta(np.maximum(np.minimum(np.abs(x-p)*2.8+np.abs(y-q),np.abs(x-p)+np.abs(y-q)*2.8)-1.5,np.maximum(z,e.d)),"estrella")
    e.tinta(np.maximum(np.hypot((x+3.6)*1.2,(y-7.6)*1.5)-1.3,np.maximum(z,e.d)),"estrella")
    e.pon(e.disco((0,-10,0),7.4,1.1,.5),"madera"); e.pon(e.disco((0,-8.2,0),5.8,.9,.4),"oro"); e.pon(e.disco((0,-6.4,0),4.4,1.4,.4),"madera"); e.pon(e.aro((0,-4.4,0),4.6,.8),"oro")
    for k in range(4):
        t=k*np.pi/2+np.pi/4; c,s=np.cos(t),np.sin(t)
        e.pon(e.tubo([(c*4.4,-5,s*4.4),(c*7.2,-3.4,s*7.2),(c*8.5,.4,s*8.5)],[.95,.85,.35]),"oro"); e.pon(e.bola((c*6.6,-10,s*6.6),(1.3,1.2,1.3)),"oro")
    e.pon(e.bola((0,-6.3,-4.4),(1.2,1.2,.8)),"gema")
    return e,dict(bruma=dict(c=(120,84,220),luz=True,dibujo=lambda x,y,z,g:np.stack((112+34*np.sin(x*.5+y*.3),74+30*np.sin(y*.45),206+30*np.cos(x*.4)),-1)),remolino=M((206,170,255),0,luz=True),estrella=M((255,250,255),0,luz=True),oro=ORO,madera=M((84,42,58),.3),gema=M((110,240,220),0,luz=True))

def bola_nieve():
    e=Escultura(((-9,-12,-9),(9,12,9)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.disco((0,-9.6,0),7.6,1.6,.5),"madera"); e.pon(e.disco((0,-7.2,0),6.8,1.0,.4),"oro"); e.pon(e.bloque((0,-9.6,-7.3),(3,.9,.5),.2),"oro")
    r=np.sqrt(x*x+(y-1.6)**2+z*z)
    # El cristal: solo el fondo y el perfil, para que se vea lo de dentro.
    e.pon(np.maximum(np.maximum(r-8,7.2-r),np.maximum(-6.6-y,.6-z)),"cielo")
    e.pon(np.maximum(r-7.6,y+4.2-.5*np.sin(x*.6)),"nieve")
    e.pon(e.bloque((-1.7,-2.2,-.6),(2.5,2.2,2.2),.1),"casa"); t=np.abs(x+1.7)+(y-.2)*1.05; e.pon(np.maximum(np.maximum((t-3.5)*.7,-.1-y),np.abs(z+.6)-2.8),"tejado"); e.tinta(np.maximum(t-10,np.maximum(1.7-t+.9,np.maximum(1.9-y,e.d))),"nieve")
    e.pon(e.bloque((-1.7,-3.2,-2.9),(.7,1.2,.25)),"puerta"); e.pon(e.bloque((-3.3,-2,-2.9),(.5,.6,.25)),"luz"); e.pon(e.bloque((0,-2,-2.9),(.5,.6,.25)),"luz"); e.pon(e.bloque((.1,2.6,.4),(.6,1.3,.6)),"puerta")
    for k,(w,yy) in enumerate(((2.5,-2.4),(2,-.4),(1.3,1.5))):
        h=np.clip((y-yy)/2.6,0,1); q=np.hypot(x-3.9,z+1.2); e.pon(np.maximum((q-w*(1-h))*.8,np.maximum(yy-y,y-yy-2.6)),"pino")
    e.pon(e.hueso((3.9,-4.4,-1.2),(3.9,-2.4,-1.2),.6),"puerta"); e.pon(e.bola((3.9,4.3,-1.2),(.7,)*3),"luz")
    az=np.random.default_rng(8)
    for k in range(16):
        p=az.uniform(-1,1,3)*(6,4.6,3)+(0,3.4,-1.2)
        if np.linalg.norm(p-(0,1.6,0))<6.9: e.pon(e.bola(tuple(p),(.48,)*3),"copo")
    e.pon(e.aro((0,1.6,0),7.7,.42,giro(x=90)),"vidrio")
    return e,dict(madera=M((120,58,46),.35),oro=ORO,cielo=M((96,160,232),0,luz=True),nieve=M((246,250,255),.2),casa=M((196,92,64),.15),tejado=M((110,58,48),.15),puerta=M((86,50,36),.1),luz=M((255,220,110),0,luz=True),pino=M((44,130,84),.15),copo=M((255,255,255),0,luz=True),vidrio=M((214,240,255),0,luz=True))

def paraguas():
    """Ocho gajos de tela tensa, con sus varillas por dentro."""
    l=Liso(2); tela=M((255,255,255),.35); R,H=12,10.5
    perfil=[(4+H*np.sin(t),R*np.cos(t)) for t in np.radians((-3,20,42,64,84))]
    def gajos(dentro):
        def pinta(vuelta,h):
            k=vuelta*8; c=np.where((np.floor(k)%2<1)[...,None],(222,44,66),(255,244,224))*1.; lado=np.abs(k-np.floor(k)-.5)
            if dentro: c=c*.62; c[lado>.475]=(168,176,190)
            return c
        return pinta
    l.torno(perfil,tela,8,pinta=gajos(False),desde=22.5); l.torno(perfil,M((255,255,255),.05),8,pinta=gajos(True),desde=22.5,dentro=True)
    l.torno([(14.1,1.5),(14.9,1.1),(17.6,.25)],ORO,8); l.tronco((0,-10,0),(0,14.4,0),.55,.55,ACERO,6,"")
    for k in range(8):
        t=k*np.pi/4; l.tronco((np.sin(t)*11.9,3.9,np.cos(t)*11.9),(np.sin(t)*12.3,2.4,np.cos(t)*12.3),.5,.15,ORO,4,"a")
    l.tubo([(0,-9.6,0),(0,-15,0),(.5,-16.7,0),(1.7,-18,0),(3.3,-17.8,0),(4.6,-16.8,0),(5,-15,0)],[1.0,1.05,1.1,1.1,1.1,1.0,.9],{**MAD,"pinta":lambda u,v,P: np.where((P[...,1]+.5*np.sin(P[...,0]*2))%1.7<.3,.82,1.)},8)
    l.torno([(-10.4,1.1),(-9.9,1.5),(-9.4,1.1)],ORO,8)
    return l,None

def lampara():
    e=Escultura(((-13,-10,-7),(13,16,7)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(e.bola((0,-2,0),(7,4,5)),"oro"); e.pon(e.disco((0,-8.4,0),4.4,.7,.3),"oro"); e.pon(e.hueso((0,-8,0),(0,-5,0),2.4,1.5),"oro",.6)
    e.pon(e.tubo([(-5,-2.6,0),(-8.6,-2,0),(-10.4,.6,0),(-12,2,0)],[2.4,1.7,1.2,1.0]),"oro",.8); e.pon(e.aro((-11.8,2,0),.9,.4,giro(z=40)),"oro2")
    e.pon(e.tubo([(5.6,-.4,0),(9.6,1.8,0),(11.4,-1,0),(9.4,-4.2,0),(5.8,-3.6,0)],[.8]*5),"oro",.3)
    e.pon(e.aro((0,1.2,0),3.6,.6),"oro2"); e.pon(e.bola((0,1.6,0),(3.4,1.9,3)),"oro"); e.pon(e.bola((0,4,0),(1.0,1.1,1.0)),"gema")
    e.tinta(np.maximum(np.abs(y+2)-.7-.45*np.sin(np.arctan2(z,x)*10),e.d),"oro2")
    for p in (-3.6,0,3.6): e.pon(e.bola((p,-1.9,-4.9+abs(p)*.24),(1,1.1,.7)),"gema" if p else "rubi")
    e.pon(e.tubo([(-12,3,0),(-11,5.4,0),(-7.6,6.6,-.6),(-5.4,9,-.4),(-7.6,11.4,.2),(-10.4,12.6,.4),(-9.2,15,.2)],[.7,1.2,1.7,2.0,1.7,1.1,.35]),"humo",.6)
    for p,q,t in ((-4,12.6,.9),(-11.6,9.4,.7),(-2.6,8.4,.6)): e.pon(e.bola((p,q,-.4),(t,)*3),"chispa")
    return e,dict(oro=M((236,176,56),.65,metal=.6),oro2=ORO2,gema=M((80,226,220),0,luz=True),rubi=M((240,60,90),0,luz=True),humo=dict(c=(170,120,240),luz=True,dibujo=lambda x,y,z,g:np.stack((150+40*np.sin(y*.9),110+30*np.cos(x*.8),236+0*x),-1)),chispa=M((255,240,170),0,luz=True))

# --- Cómo se sujetan
# --- La tienda de música
def maracas(una=None):
    """@param una «rojo» o «verde»: solo esa, derecha y por donde se coge en el centro"""
    e=Escultura(((-11,-15,-6),(11,15,6)) if una is None else ((-6,-7,-6),(6,22,6)),DADO)
    for q,rot,c in ((-1,16,"rojo"),(1,-16,"verde")) if una is None else ((0,0,una),):
        g=giro(z=rot); o=np.array((q*2.6,-1,-q*1.2) if una is None else (0,8,0)); l=(e.p-o)@g; v=l[...,1]
        p=lambda *a: g@np.array(a,float)+o
        e.pon(e.hueso(p(0,-12.5,0),p(0,3,0),1.0,.8),"madera"); e.pon(e.bola(p(0,-12.8,0),(1.35,1.1,1.35),g),"oro")
        d=e.bola(p(0,7,0),(4.1,5.3,4.1),g); e.pon(d,c,.4); a=np.arctan2(l[...,0],-l[...,2])
        e.tinta(np.maximum(np.abs(v-7)-1.45,d),"crema"); e.tinta(np.maximum(np.abs(v-7-1.0*(np.abs(((a/(np.pi/5))%2)-1)*2-1))-.5,d),"negro")
        for h in (4.2,9.9): e.tinta(np.maximum(np.abs(v-h)-.42,d),"amarillo")
        e.pon(e.aro(p(0,1.7,0),1.2,.5,g),"cordon")
    return e,dict(madera=M((196,138,78),.25),oro=ORO,rojo=M((214,40,50),.6),verde=M((26,142,110),.6),crema=M((252,238,204),.3),negro=M((44,30,44),.2),amarillo=M((255,200,56),.4),cordon=M((246,236,214),.1))

def pandereta():
    e=Escultura(((-13,-13,-4),(13,13,4)),DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90); r=np.hypot(x,y); a=np.arctan2(x,y)
    e.pon(np.maximum(np.abs(r-9.3)-.9,np.abs(z)-2.3),"madera")
    e.pon(np.maximum(r-8.9,np.abs(z+1.5)-.35),"parche")
    # Las sonajas: cinco ventanas con dos platillos cada una.
    for k in range(5):
        t=k*2*np.pi/5+np.pi/5; c=np.array((np.sin(t)*9.4,np.cos(t)*9.4,0)); gg=giro(z=-np.degrees(t))
        e.quita(e.bloque(c,(3.1,1.6,1.7),0,gg))
        for s in (-.75,.75): e.pon(np.maximum(e.disco(c+np.array((np.sin(t)*.5,np.cos(t)*.5,s)),2.55,.45,.15,g),-e.disco(c+np.array((np.sin(t)*.5,np.cos(t)*.5,-1.3)),.9,.25,0,g)),"laton")
        e.pon(e.hueso(c+np.array((0,0,-1.9)),c+np.array((0,0,1.9)),.4),"clavo")
    # Un sol pintado en el parche.
    fr=np.maximum(z+.6,e.d); e.tinta(np.maximum(r-(4.2+1.7*np.clip(np.cos(a*10)*2,-1,1)),fr),"sol"); e.tinta(np.maximum(r-3.0,fr),"centro"); e.tinta(np.maximum(np.abs(r-7.6)-.35,fr),"sol")
    # Cintas de colores.
    for k,(c,dx) in enumerate((("cinta1",-1.5),("cinta2",0),("cinta3",1.5))):
        e.pon(e.tubo([(dx*.5,-9.6,-1.8),(dx*1.5,-11.0,-2.6),(dx*2.1,-12.6,-2.2)],[.6,.55,.45]),c)
    return e,dict(madera=M((176,96,52),.35,dibujo=lambda x,y,z,g:np.where((np.arctan2(x,y)*14)%2<.3,.85,1.)),parche=M((250,240,216),.2),laton=M((240,194,84),.7,metal=.5),clavo=ACERO2,sol=M((224,62,58),.2),centro=M((255,196,62),.2),cinta1=M((214,40,60),.15),cinta2=M((252,204,64),.15),cinta3=M((40,120,206),.15))

def triangulo(solo=False):
    """Una varilla doblada, con las esquinas redondas y abierta por una. @param solo sin la baqueta, y colgando de un cordel"""
    l=Liso(3); m=PLATEADO
    P=[(6.6,-7.6,0),(-7.0,-7.6,0),(-8.2,-7.2,0),(-8.6,-6.2,0),(-8.1,-5.1,0),(-.9,7.0,0),(0,7.6,0),(.9,7.0,0),(7.9,-4.9,0)]
    l.tubo(P,.95,m["plata"],6)
    if solo:
        for q in (-1,1): l.tubo([(0,6.4,q*1.1),(q*.7,8.6,q*.5),(q*1.0,12,0),(0,15.6,0)],.4,m["cordon"],4)
        return l,None
    l.aro((0,9.3,0),1.9,.42,m["cordon"],giro(x=90),8,4); l.tronco((0,11.2,0),(0,13.2,0),.9,.9,m["cordon"],6,""); l.bolita((0,13.7,0),1.3,ORO)
    # La baqueta, cruzada por delante.
    l.tronco((-3.7,-3.7,-2.6),(6.0,2.98,-2.3),.6,.6,m["claro"],6,"a"); l.tronco((5.6,2.7,-2.3),(10.2,5.8,-2.1),1,1.25,m["mango"],8,"a"); l.bolita((10.3,5.85,-2.1),1.35,ORO)
    return l,None
PLATEADO=dict(plata=M((184,198,220),.85,metal=.6),claro=M((226,234,246),.85,metal=.4),cordon=M((206,40,60),.2),oro=ORO,mango=M((176,36,52),.4))

# Las piezas sueltas de la percusión. El origen es por donde se cogen, y arriba, hacia donde apuntan.
def palillo():
    e=Escultura(((-2,-6,-2),(2,15.2,2)),.4)
    e.pon(e.tubo([(0,-5,0),(0,3,0),(0,11.6,0)],[.85,.85,.6]),"palo"); e.pon(e.bola((0,12.6,0),(1.0,1.6,1.0)),"palo"); e.tinta(np.maximum(e.d,np.abs(e.p[...,1]+4.4)-.6),"marca")
    return e,dict(palo=M((226,176,110),.35),marca=M((190,34,48),.4))

def baqueta():
    e=Escultura(((-2,-5,-2),(2,14,2)),DADO)
    e.pon(e.hueso((0,1,0),(0,12,0),.7),"claro"); e.pon(e.hueso((0,-3,0),(0,2.4,0),1.15),"mango"); e.pon(e.bola((0,-3.8,0),(1.3,1.1,1.3)),"oro"); e.pon(e.aro((0,2.8,0),1.0,.4),"oro")
    return e,PLATEADO

def correa():
    """La del tambor, del cuello a las anillas, en la figura del jugador: x a su izquierda, y hacia abajo y z hacia atrás; dos unidades por píxel."""
    e=Escultura(((-12,-26,-20),(12,2,-2)),DADO)
    def F(x,y,z): return np.array((-x,-y,z),float)*2
    for q in (-1,1):
        for a,b in (((2.5,-.2,-2.6),(3.3,5.6,-2.8)),((3.3,5.6,-2.8),(4.9,11.2,-7.4))):
            a,b=F(q*a[0],*a[1:]),F(q*b[0],*b[1:]); v=(b-a)/np.linalg.norm(b-a)
            e.pon(e.bloque((a+b)/2,(1.0,np.linalg.norm(b-a)/2+.4,.45),.2,escultor.marco(v,(0,.35,-1))),"cuero")
    return e,dict(cuero=CUERO)

def concha():
    """Media castañuela, con el hueco hacia atrás: cuelga del cordón, que es por donde gira."""
    e=Escultura(((-6,-12,-4),(6,4,2)),DADO); z=e.p[...,2]; c=(0,-5.4,0)
    d=np.maximum(e.unir(e.bola(c,(4.4,5.0,2.9)),e.bola((0,-.8,-.4),(2.3,1.5,1.5)),1.2),z); e.pon(np.maximum(d,-e.bola(c,(3.4,4.0,1.8))),"madera")
    e.tinta(np.maximum(np.abs(np.hypot(e.p[...,0]/2.6,(e.p[...,1]+5.4)/3.1)-1)*2.6-.4,np.maximum(e.d,z+1)),"oro")
    e.pon(e.tubo([(-1.3,-.6,-1.6),(-1.5,1.4,-.9),(-.7,2.9,0),(.7,2.9,0),(1.5,1.4,-.9),(1.3,-.6,-1.6)],[.5]*6),"cordon")
    return e,castanuelas()[1]

def electrica():
    e=Escultura(((-10,-19,-4),(10,21,4)),DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90)
    # Cuerpo de dos cuernos, vaciado por los lados.
    q2=e.p*np.array((1,1,0),np.float32); tubo2=lambda P,R: np.min([np.linalg.norm(q2-np.array(a,np.float32)-np.clip(((q2-np.array(a,np.float32))@(np.array(b,np.float32)-np.array(a,np.float32)))/float(((np.array(b)-np.array(a))**2).sum()),0,1)[...,None]*(np.array(b,np.float32)-np.array(a,np.float32)),axis=-1)-(ra+rb)/2 for a,b,ra,rb in zip(P,P[1:],R,R[1:])],0)
    d=e.unir(np.hypot(x,y+11)-7.4,np.hypot(x,y+4.4)-6.0,2.5)
    for q,h in ((-1,2.6),(1,.6)): d=e.unir(d,tubo2([(q*4.6,-4,0),(q*5.6,h-1.4,0),(q*4.4,h+.4,0)],[2.4,1.6,.9]),1.2)
    for q in (-1,1): d=np.maximum(d,2.7-np.hypot(x-q*9.1,y+7))
    # d es el contorno, sin el grueso: de él salen también el filo y la placa.
    d=np.maximum(d,-np.maximum(np.abs(x)-1.9,np.abs(y-2.4)-3))
    e.pon(np.maximum(d,np.abs(z)-1.3),"cuerpo"); r=np.hypot(x,y+7.5)
    # Un rayo de lado a lado del cuerpo.
    f=np.maximum(z+.4,e.d); ray=np.minimum(np.maximum(np.abs(x+ (y+6)*.55-1.2)-1.25,np.maximum(-6.6-y,y-1.5)),np.maximum(np.abs(x+(y+12)*.55+.4)-1.25,np.maximum(-17-y,y+6.2)))
    e.tinta(np.maximum(-(d+.6),f),"borde")
    e.pon(np.maximum(np.maximum(d+1.6,np.abs(z+1.45)-.3),1.2-x-(y+7.5)*.55),"placa")
    e.tinta(np.maximum(ray,f),"rayo")
    for h in (-4.4,-8.0): 
        e.pon(e.bloque((0,h,-1.75),(2.1,.85,.55),.15),"pastilla"); 
        for k in range(4): e.pon(e.bola((-1.35+k*.9,h,-2.35),(.3,.3,.25)),"plata")
    e.pon(e.bloque((0,-12.2,-1.8),(2.3,.8,.6),.15),"plata"); e.pon(e.tubo([(1.6,-12,-2.2),(3.2,-9.6,-3.0),(3.6,-7.2,-3.0)],[.4]*3),"plata")
    for p in ((4.6,-12.8),(3.0,-15.2)): e.pon(e.disco((p[0],p[1],-2.0),1.0,.55,.15,g),"oro")
    e.pon(e.bloque((0,6.6,-.9),(1.05,10,.65),.1),"mastil")
    for k in range(10): e.pon(e.bloque((0,14.8-k*1.6,-1.55),(1.05,.13,.15)),"plata")
    for k in (2,4,6): e.pon(e.bola((0,14.0-k*1.6,-1.55),(.42,.42,.15)),"nacar")
    e.pon(np.maximum(e.bloque((.5,17.6,-.9),(2.0,2.7,.6),.2,giro(z=-10)),-e.bola((-2.6,20.6,-.9),(2,2,3))),"cuerpo")
    for k in range(3): e.pon(e.hueso((1.9+k*.28,16.0+k*1.5,-.9),(3.6+k*.28,16.2+k*1.5,-.9),.4,.65),"plata")
    return e,dict(cuerpo=M((206,24,58),.9,fino=30,dibujo=lambda x,y,z,g:1.12-.05*np.clip(np.hypot(x,y+7.5)-4,0,8)),borde=M((255,226,170),.5),placa=M((32,28,40),.6),rayo=M((255,214,60),0,luz=True),pastilla=M((22,20,28),.4),plata=M((206,214,228),.8,metal=.5),oro=ORO,mastil=M((70,42,32),.25),nacar=M((250,250,255),.4))

def saxofon():
    l=Liso(2.4); oro,claro=M((230,166,46),.8,metal=.55),M((255,216,118),.8,metal=.4); nacar,negro=(252,248,244),M((24,22,28),.7)
    l.tubo([(2.4,11.5,0),(2.4,4,0),(2.2,-5,0),(1.6,-10,0),(-.9,-12.7,0),(-3.6,-12.4,0),(-5.2,-10.0,0),(-5.6,-5.5,0)],[1.0,1.3,1.75,2.1,2.4,2.55,2.6,2.65],oro,8,"")
    # La campana, que se abre y se ve por dentro.
    a,b=np.array((-5.6,-5.5,0)),np.array((-7.0,3.0,0)); u=(b-a)/np.linalg.norm(b-a)
    with l.en(a,giro(z=np.degrees(np.arctan2(-u[0],u[1])))):
        w=lambda t,g=0: 2.65+2.75*(t/8.6)**2-g
        l.torno([(t,w(t)) for t in (0,4.6,8.6)],oro,10); l.torno([(t,w(t,.45)) for t in (1.6,5.2,8.6)],M((178,112,34),.3,metal=.3,pinta=lambda p,q,P: np.clip(P[...,1]/8.6,.25,1.05)),10,dentro=True)
        l.tronco((0,1.5,0),(0,1.6,0),2.3,2.3,M((40,24,12),0),10,"b",lados=())
        l.torno([(7.9,5.1),(8.5,5.9),(8.9,4.9)],claro,10); l.torno([(-.5,2.6),(0,3.05),(.5,2.65)],claro,8)
    # Cuello y boquilla.
    with l.en((2.4,11.6,0)): l.tronco((0,-.4,0),(0,.4,0),1.45,1.45,claro,8)
    l.tubo([(2.4,11.5,0),(2.5,13.8,0),(3.8,15.6,0),(6.2,15.8,0)],[.95,.85,.8,.75],oro,6,""); l.tronco((5.6,15.9,0),(9.8,14.5,0),1.15,.6,negro,6); l.tronco((6.5,15.65,0),(7.4,15.35,0),1.35,1.35,claro,6)
    # Llaves y varillas.
    llave=lambda c,h: lambda i,j,P: np.where((np.hypot(P[...,0]-c,P[...,1]-h)<.68)[...,None],nacar,claro["c"])
    for k in range(6):
        h=8.6-k*2.7; c=2.3-.05*k; l.tronco((c,h,-1.1),(c,h,-2.3-.1*k),1.2+.07*k,1.2+.07*k,claro,7,"b",None,llave(c,h))
    l.tronco((4.2,9,-.8),(4.4,-7.5,-.8),.35,.35,claro,4,"ab")
    for h in (7,1.6,-4): l.tronco((2.6,h,-.6),(4.3,h,-.8),.35,.35,claro,4,"")
    for h in (-9.4,-7.0): l.tronco((-5.5,h,-2.2),(-5.5,h,-3.0),1.3,1.3,claro,7,"b",None,llave(-5.5,h))
    l.tronco((-3.0,-2.0,0),(1.0,-1.4,0),.4,.4,claro,4,"")
    return l,None

def violin(con_arco=True):
    e=Escultura(((-9,-17,-5),(11,19,5)),DADO); x,y,z=(e.p[...,k] for k in range(3)); g=giro(x=90)
    F=lambda s: np.maximum(np.maximum(e.unir(e.unir(e.disco((0,-10,0),5.9-s,9,0,g),e.disco((0,-1.4,0),4.8-s,9,0,g),1.0),e.bloque((0,-5.4,0),(3.9-s,4,9),0),.8),-e.disco((6.1,-5.6,0),2.3+s,12,0,g)),-e.disco((-6.1,-5.6,0),2.3+s,12,0,g))
    d=np.maximum(F(0),np.abs(z)-1.5); e.pon(d,"aro"); e.tinta(np.maximum(np.maximum(F(.35),z+.9),e.d),"tapa"); e.tinta(np.maximum(np.maximum(np.maximum(F(.45),-F(.95)),z+.9),e.d),"filete")
    for q in (-1,1):
        ff=np.minimum(np.abs(x-q*2.5-q*.35*np.sin((y+5.8)*1.1))-.32,99); e.tinta(np.maximum(np.maximum(ff,np.abs(y+5.8)-2.2),np.maximum(z+.9,e.d)),"negro")
    e.pon(e.bloque((0,4.8,-1.9),(.95,8.6,.45),.1),"negro"); e.pon(e.hueso((0,3,-.6),(0,13,-.6),.95),"aro")
    e.pon(e.bloque((0,-7.4,-2.2),(1.8,.35,.9),.1),"claro"); e.pon(e.bloque((0,-11.8,-2.0),(1.0,2.6,.5),.2),"negro"); e.pon(e.bola((3.0,-14.0,-1.8),(2.0,1.7,.8)),"negro")
    e.pon(e.hueso((0,13,-.7),(0,15.4,-.5),1.0),"aro"); e.pon(e.disco((0,16.4,-.4),1.55,1.25,.3,giro(z=90)),"aro"); e.pon(e.disco((0,16.4,-.4),.8,1.6,.2,giro(z=90)),"claro")
    for q,h in ((-1,13.2),(1,14.0)): e.pon(e.hueso((q*.8,h,-.6),(q*2.5,h,-.6),.4),"negro"); e.pon(e.bola((q*2.7,h,-.6),(.5,.75,.4)),"negro")
    for k in (-.5,.5): e.pon(e.hueso((k,-10,-2.75),(k,13.4,-2.0),.15),"cuerda")
    # El arco, al lado.
    if con_arco:
        e.pon(e.tubo([(8.4,-14.5,-1.6),(7.9,0,-1.6),(8.8,15,-1.6)],[.5,.45,.45]),"arco"); e.pon(e.hueso((9.8,-13.4,-1.6),(9.7,14.6,-1.6),.28),"crin"); e.pon(e.bloque((9.0,-13.2,-1.6),(1.0,1.5,.7),.15),"negro"); e.pon(e.bloque((9.2,15.2,-1.6),(.9,.8,.5),.15),"arco"); e.pon(e.bola((8.4,-15.2,-1.6),(.8,.7,.8)),"plata")
    return e,dict(aro=M((132,52,26),.6),tapa=M((206,104,44),.7,fino=18,dibujo=lambda x,y,z,g:np.where((x+.25*np.sin(y*.8))%1.3<.25,.9,1.)),filete=M((70,28,18),.3),negro=M((30,22,24),.5),claro=M((236,196,138),.3),cuerda=M((240,240,246),.3),arco=M((110,46,28),.5),crin=M((250,244,228),.2),plata=M((206,214,228),.8,metal=.5))

def arco_de_violin():
    """Con la nuez abajo y las cerdas hacia x negativa."""
    e=Escultura(((-3,-20,-2),(3,20,2)),.4)
    e.pon(e.tubo([(.55,-17.5,0),(.2,0,0),(1.1,17.2,0)],[.55,.5,.45]),"arco"); e.pon(e.bloque((-1.05,0,0),(.24,16.4,.55)),"crin")
    e.pon(e.bloque((-.3,-15.6,0),(1.0,1.7,.75),.2),"negro"); e.pon(e.bola((-.3,-15.6,-.75),(.45,.45,.3)),"nacar"); e.pon(e.bola((-.3,-15.6,.75),(.45,.45,.3)),"nacar")
    e.pon(e.bloque((.2,17.0,0),(1.3,.75,.6),.25),"arco"); e.pon(e.bola((.55,-18.2,0),(.75,.75,.75)),"plata")
    return e,dict(arco=M((124,54,30),.5),crin=M((250,244,228),.2),negro=M((30,22,24),.5),nacar=M((246,240,232),.6),plata=M((206,214,228),.8,metal=.5))

def acordeon(que=None):
    """@param que «teclas» y «botones», cada caja, o «pliegue», para dibujarlos por separado al tocarlo: entonces el fuelle es el mismo pliegue repetido (cliente/Agarre.java)"""
    if que=="pliegue":
        e=Escultura(((-2,-10,-6),(2,10,6)),DADO); x,y,z=(e.p[...,k] for k in range(3)); k=np.clip(np.round(np.abs(x)*2-.5),0,2)*.5
        e.pon(np.maximum(np.maximum(np.abs(y)-(8.5-k),np.abs(z)-(4.9-k)),np.abs(x)-1.5),"fuelle"); e.tinta(np.maximum(np.abs(x)-.5,e.d),"doblez")
        # Las esquinas, de metal.
        e.tinta(np.maximum(np.maximum(7.0-np.abs(y),3.6-np.abs(z)),np.maximum(np.abs(x)-.5,e.d)),"oro")
    else:
        e=Escultura({None:((-14,-11,-7),(14,11,7)),"teclas":((5,-11,-7),(14,11,7)),"botones":((-14,-11,-7),(-5,11,7))}[que],DADO); x,y,z=(e.p[...,k] for k in range(3))
        if que is None:
            # El fuelle, abierto.
            ple=np.abs(((x/1.45)%2)-1); e.pon(np.maximum(np.maximum(np.abs(y)-(7.4+1.1*ple),np.abs(z)-(3.9+1.0*ple)),np.abs(x)-6.6)*.6,"fuelle")
            e.tinta(np.maximum(np.maximum(.62-ple,np.abs(x)-6.4),e.d),"doblez")
        for q in {None:(-1,1),"teclas":(1,),"botones":(-1,)}[que]:
            e.pon(e.bloque((q*8.6,0,0),(2.3,9.2,5.4),.9),"caja"); e.pon(e.bloque((q*6.5,0,0),(.45,9.4,5.6),.2),"oro")
            # Un filete dorado alrededor, arriba y abajo.
            e.tinta(np.maximum(np.maximum(np.abs(np.abs(y)-7.6)-.35,np.abs(np.abs(x)-8.6)-1.5),np.maximum(4.9-np.abs(z),e.d)),"oro")
            e.tinta(np.maximum(np.maximum(np.abs(np.hypot(np.maximum(np.abs(np.abs(x)-8.7)-.6,0),np.maximum(np.abs(z)-2.6,0))-1.0)-.3,8.7-np.abs(y)),e.d),"oro")
            # Rejilla con forma de estrella.
            e.tinta(np.maximum(np.maximum(np.minimum(np.abs(x-q*8.7)*2.6+np.abs(y),np.abs(x-q*8.7)+np.abs(y)*2.6)-3.4,z+5),e.d),"claro")
        if que!="botones":
            # El teclado, y los registros, encima de su caja.
            e.pon(e.bloque((11.6,0,-1.8),(1.3,8.8,1.7),.2),"negro")
            for k in range(9): e.pon(e.bloque((11.9,-7.6+k*1.9,-3.7),(1.35,.78,.5),.15),"blanco")
            for k in (0,1,3,4,5,7): e.pon(e.bloque((11.3,-6.65+k*1.9,-4.4),(.8,.45,.4),.1),"negro")
        if que!="teclas":
            for i in range(2):
                for k in range(6): e.pon(e.bola((-11.1-i*.3,-6.4+k*2.5+i*1.2,-3.0+i*1.6),(.7,.6,.6)),"blanco")
        if que=="botones":
            # La correa de la mano.
            e.pon(e.tubo([(-9.6,7.6,3.4),(-12.4,5.6,2.6),(-12.8,0,2.2),(-12.4,-5.6,2.6),(-9.6,-7.6,3.4)],[.6,.7,.8,.7,.6]),"cuero")
        if que is None:
            e.pon(e.tubo([(-8.4,8.6,1.5),(-4.5,10.2,2.2),(4.5,10.2,2.2),(8.4,8.6,1.5)],[.6,.7,.7,.6]),"cuero")
    return e,dict(fuelle=M((196,34,52),.2),doblez=M((250,226,170),.25),caja=M((156,20,42),.85,fino=20,dibujo=lambda x,y,z,g:1+.14*np.sin(x*1.1+y*.6+np.sin(y*.9))),oro=ORO,claro=M((255,224,140),.7,metal=.3),negro=M((26,22,30),.6),blanco=M((252,248,238),.6),cuero=CUERO)

def keytar():
    """Como se cuelga: el mástil, hacia la izquierda de quien toca; las teclas, abajo, con las graves junto al mástil, y los mandos, arriba."""
    e=Escultura(((-8,-19,-4),(8,20,4)),DADO); x,y,z=(e.p[...,k] for k in range(3))
    e.pon(np.maximum(e.bloque((0,-6,0),(5.6,11.2,1.5),1.0),-e.bloque((7.4,-17.5,0),(4,3.4,4),0,giro(z=-35))),"cuerpo"); e.tinta(np.maximum(np.maximum(-(e.bloque((0,-6,0),(5.0,10.6,9),.8)),z+.9),e.d),"filo")
    e.pon(e.bloque((1.6,10.2,-.1),(1.5,7.6,1.1),.4),"cuerpo"); e.pon(e.bloque((1.6,17.6,-.1),(2.2,1.9,1.2),.5),"negro"); e.pon(e.bloque((1.6,17.6,-1.3),(1.4,.35,.25)),"luz")
    # Las teclas, a lo largo, desde un do.
    e.pon(e.bloque((-2.6,-6,-1.5),(2.9,10.2,.35)),"negro")
    for k in range(11): e.pon(e.bloque((-2.7,3.1-k*1.82,-2.0),(2.5,.74,.45),.1),"blanco")
    for k in (0,1,3,4,5,7,8): e.pon(e.bloque((-1.5,2.2-k*1.82,-2.65),(1.35,.45,.4),.1),"negro")
    for k,c in enumerate(("b1","b2","b3","b4")): e.pon(e.bloque((3.0,-12.6+k*2.1,-1.7),(1.1,.65,.35),.1),c)
    e.pon(e.bloque((3.0,-2.0,-1.6),(1.5,2.4,.25)),"pantalla"); e.tinta(np.maximum(np.maximum(np.abs(x-3.0)-1.1,np.abs(y+2-1.3*np.sin(x*3))-.4),np.maximum(z+1.5,e.d)),"luz")
    for k in range(3): e.pon(e.disco((1.6,5+k*2.1,-1.3),.7,.35,.1,giro(x=90)),("b1","b3","b4")[k])
    # La palanca, al alcance del pulgar.
    e.pon(e.disco((1.6,12.6,-1.15),1.3,.3,.1,giro(x=90)),"negro"); e.pon(e.bloque((1.6,12.6,-1.75),(.95,.4,.4),.15),"luz")
    return e,dict(cuerpo=M((250,250,255),.6),filo=M((255,62,148),0,luz=True),negro=M((26,24,38),.5),blanco=M((250,248,242),.5),luz=M((80,236,255),0,luz=True),pantalla=M((22,36,64),.4),b1=M((255,86,110),0,luz=True),b2=M((255,204,70),0,luz=True),b3=M((90,226,140),0,luz=True),b4=M((90,170,255),0,luz=True))

def piano():
    """De cola, con la banqueta. A 22 puntos por metro. Lo coloca en el mundo juego/PianoDeCola.java, que cuenta con el sitio de la banqueta y del suelo."""
    e=Escultura(((-24,-24,-24),(24,24,24)),DADO); x,y,z=(e.p[...,k] for k in range(3)); Y=y+20
    cadena=lambda p,n:[tuple(q) for q in curva([(a,0,b) for a,b in p],n)[:,(0,2)]]
    # La planta: recta por los graves y curva por los agudos. El que toca se sienta en x positiva y el público lo ve desde z negativa.
    planta=np.array([(11.5,16.2),(-14,16.2)]+cadena([(-16.5,16),(-20.4,14.9),(-22.7,12.2),(-23.3,8.6),(-22.2,5.2),(-19.4,2.7),(-14.6,.4),(-10.4,-2.6),(-7,-6.8),(-4.2,-11.2),(-.8,-14.6),(3.4,-16.1)],44)+[(6,-16.2),(11.5,-16.2)],float)
    def dentro(X,Z):
        """Distancia al borde de la planta, negativa por dentro."""
        d=np.full(X.shape,99,np.float32); par=np.zeros(X.shape,bool)
        for (ax,az),(bx,bz) in zip(planta,np.roll(planta,-1,0)):
            ux,uz=bx-ax,bz-az; t=np.clip(((X-ax)*ux+(Z-az)*uz)/(ux*ux+uz*uz),0,1); d=np.minimum(d,np.hypot(X-ax-t*ux,Z-az-t*uz))
            if az!=bz: par^=((az>Z)!=(bz>Z))&(X<ux*(Z-az)/(bz-az)+ax)
        return np.where(par,-d,d)
    suelo=dentro(x[:,0,:],z[:,0,:])[:,None,:]*np.ones(e.n,np.float32)
    capa=lambda d,a,b:np.maximum(d,np.abs(Y-(a+b)/2)-(b-a)/2)
    B=lambda c,m,k=0,g=None:e.bloque((c[0],c[1]-20,c[2]),m,k,g)
    # La caja, hueca por arriba, y el teclado, que asoma por delante.
    aro=np.maximum(capa(suelo,13.2,21.4),-capa(suelo+1.1,17,30)); aro=np.maximum(aro,-np.maximum(np.maximum(5.4-x,np.abs(z)-14.9),15.2-Y)); aro=np.maximum(aro,-np.maximum(6.4-x,20.2-.62*(x-6.4)-Y))
    e.pon(aro,"negro")
    # Por dentro: la plancha dorada, las cuerdas, los apagadores y las clavijas.
    e.tinta(np.maximum(np.maximum(suelo+1.1,np.abs(Y-17)-1.4),np.maximum(x-4.6,e.d-.4)),"plancha")
    v=np.floor(z*2+.5).astype(int); graves=np.floor((z+.42*x)*2+.5).astype(int)
    hondo=np.maximum(np.maximum(suelo+2,np.abs(Y-17)-1),e.d-.4)
    e.tinta(np.where((v%2==0)&(x<.5)&(x>-20),hondo,9),"acero"); e.tinta(np.where((graves%2==0)&(z+.42*x>3.4)&(x<.5)&(x>-17.5),hondo,9),"cobre")
    for k in (-9.2,-1.6,5.6,11.4): e.pon(np.maximum(B((-8,17.5,k),(9.6,.55,.5),.2,giro(y=6*(k<0))),suelo+1.4),"plancha")
    e.pon(np.maximum(B((-18.4,17.5,8.6),(.6,.55,6),.2),suelo+1.2),"plancha")
    e.pon(np.where(v%4!=3,B((1.2,17.9,0),(.7,.75,13.6)),9),"negro"); e.pon(np.where(v%4!=3,B((1.2,17.1,0),(.7,.3,13.6)),9),"fieltro")
    e.tinta(np.where((v%2==0)&(np.floor(x*2).astype(int)%3!=0)&(x>2.3)&(x<4.4)&(np.abs(z)<13.2),hondo,9),"acero")
    # Las teclas: cuatro octavas, con las blancas de dos dados y las negras de uno.
    e.pon(B((8.3,14.6,0),(3.1,.9,14.7)),"negro"); e.pon(B((8.6,15.6,0),(2.6,.55,14)),"marfil")
    cual=np.floor(z+14).astype(int); medio=np.floor((z+14)*2).astype(int)%2; e.tinta(np.where((cual%2==0)&(np.abs(z)<14),np.maximum(B((8.6,15.6,0),(2.7,.62,14.1)),e.d-.01),9),"marfil2")
    # Los graves van a la izquierda de quien toca: en z positiva.
    al=6-cual%7; e.pon(np.where(np.isin(al,(0,1,3,4,5))&(medio==0)&(np.abs(z)<14),B((7.7,16.35,0),(1.75,.5,14)),9),"ebano")
    for k in (-14.75,14.75): e.pon(B((8.4,16,k),(3,1.1,.5),.2),"negro")
    e.pon(B((5.7,18.1,0),(.45,2.5,14.7),.2,giro(z=8)),"negro"); e.pon(B((6.05,16.3,0),(.3,.3,14.2)),"fieltro"); e.pon(B((11.35,15,0),(.35,1.1,14.9),.2),"negro")
    e.tinta(np.maximum(np.maximum(np.abs(z)-1.6,np.abs(Y-18.6)-.55),np.maximum(5.2-x,x-7.2)),"oro")
    # El atril, con la partitura abierta.
    g=giro(z=14); e.pon(B((1.9,24.4,0),(.45,3.5,8.8),.3,g),"negro"); e.pon(B((2.5,24.6,0),(.28,2.9,5.9),0,g),"papel"); e.pon(B((3.1,21.5,0),(.8,.4,8.8),.2),"negro")
    renglon=(np.floor((Y-.25*x)*2).astype(int)%3==0)&(np.abs(np.abs(z)-2.95)<2.3); e.tinta(np.where(renglon&(x>2.3),np.maximum(B((2.5,24.6,0),(.6,2.3,5.6),0,g),e.d-.01),9),"tinta"); e.tinta(np.maximum(np.maximum(np.abs(z)-.3,np.abs(Y-24.6)-2.9),np.maximum(B((2.5,24.6,0),(.6,3.2,5.6),0,g),e.d-.01)),"tinta")
    # La tapa, levantada desde el lado recto, con la parte de delante doblada encima, y su varilla.
    a=np.radians(35); Z=(z-16.2)*np.cos(a)-(Y-21.9)*np.sin(a); H=(z-16.2)*np.sin(a)+(Y-21.9)*np.cos(a); forma=np.maximum(dentro(x,Z+16.2)-.25,x-5.2)
    e.pon(np.maximum(forma,np.abs(H-.45)-.45),"negro"); e.tinta(np.maximum(np.maximum(forma+.6,np.abs(H)-.35),e.d-.3),"reflejo")
    doblada=np.maximum(np.maximum(dentro(x,Z+16.2)-.1,x-5.1),-5.2-x); e.pon(np.maximum(doblada,np.abs(H-1.35)-.45),"negro")
    e.pon(e.hueso((1,.9,-14.3),(-1.4,18.4-3.0,-7.2),.42),"laton")
    # Las patas, con ruedas de latón, y los pedales en su lira.
    for px,pz in ((8,12.6),(8,-12.6),(-17.2,9.2)):
        e.pon(np.maximum(np.maximum(np.abs(x-px),np.abs(z-pz))-(.95+.055*Y),np.abs(Y-7.6)-6),"negro"); e.pon(B((px,12.7,pz),(2.1,.7,2.1),.3),"negro"); e.pon(e.bola((px,-19,pz),1.0),"laton")
    for k in (-1.5,1.5): e.pon(e.hueso((6,-6.6,k),(6.2,-17,k*1.5),.5),"negro")
    e.pon(B((6.3,2.7,0),(1.3,.95,3.5),.3),"negro")
    for k in (-1.9,0,1.9): e.pon(B((8.7,1.9,k),(1.7,.3,.55),.2),"laton")
    # La banqueta, de terciopelo.
    e.pon(B((18.6,8.4,0),(3.9,.7,8.4),.2),"negro"); e.pon(B((18.6,9.9,0),(4,1.0,8.6),.8),"terciopelo")
    boton=np.maximum(np.maximum(np.hypot((x-18.6+1.9)%3.8-1.9,(z+1.9)%3.8-1.9)-.42,10.4-Y),np.maximum(np.abs(z)-7,np.abs(x-18.6)-3)); e.tinta(boton,"boton")
    for px in (15.4,21.8):
        for pz in (-7.4,7.4): e.pon(np.maximum(np.maximum(np.abs(x-px),np.abs(z-pz))-(.45+.045*Y),np.abs(Y-3.9)-3.9),"negro")
    laca=lambda x,y,z,g:1+.55*np.clip(np.sin((x*.8+z*.5-y*.9)*.17+.6),0,1)**3+.5*np.clip(g[:,1],0,1)*np.clip(np.sin((x-z*.6)*.11+1.2),0,1)
    oro=lambda x,y,z,g:np.stack([118+70*np.clip(np.sin(x*.16+z*.22),-.4,1),78+48*np.clip(np.sin(x*.16+z*.22),-.4,1),36+20*np.clip(np.sin(x*.16+z*.22),-.4,1)],-1)
    return e,dict(negro=M((34,36,47),.75,fino=14,dibujo=laca,hueco=.7),plancha=M((222,168,74),.4,metal=.35),acero=M((214,216,226),.4),cobre=M((198,112,62),.4),fieltro=M((172,34,52),0),marfil=M((248,245,234),.2),marfil2=M((222,219,208),.2),ebano=M((26,26,34),.6),oro=M((248,202,96),.7,metal=.4),
        papel=M((250,246,232),.05),tinta=M((112,112,132),0),reflejo=M((120,80,38),.2,dibujo=oro,hueco=.4),laton=M((240,190,88),.8,metal=.6),terciopelo=M((150,28,52),.15),boton=M((96,14,32),0))

# --- Las seis del catálogo ampliado
def escarcha():
    """Mandoble de hielo: una hoja tallada en facetas y esquirlas que le crecen a los lados."""
    e = Escultura(((-12, -21, -5), (12, 21, 5)), DADO); x, y, z = xyz(e)
    def esquirla(a, b, r, gr=1.0):
        """Un cristal plano, con una cara clara y otra oscura."""
        a, b = np.array(a, float), np.array(b, float); L = np.hypot(*(b - a)); u = (b - a) / L
        t = (x - a[0]) * u[0] + (y - a[1]) * u[1]; w = (x - a[0]) * -u[1] + (y - a[1]) * u[0]
        an = r * np.minimum(np.clip((L - t) / (L * .5), 0, 1), .55 + .45 * np.clip(t / (L * .35), 0, 1))
        d = np.maximum((np.abs(w) / np.maximum(an, .02) + np.abs(z) / gr - 1) * np.minimum(an, gr) * .75, np.maximum(-t, t - L))
        nuevo = d < e.d; e.pon(d, "hielo"); e.tinta(np.where(nuevo & (w * np.sign(u[1]) < -.25), d, 9), "sombra"); e.tinta(np.where(nuevo & (np.abs(w) < (.5 if L > 20 else .3)), d, 9), "arista")
    for q, yy, l, sale, r in ((-1, -8, 10.5, 5.4, 2.0), (1, -8, 8, 5.8, 1.9), (1, -2.4, 11, 4.9, 1.9), (-1, 1.6, 9.6, 4.5, 1.7), (1, 6.6, 8.6, 3.7, 1.4)):
        esquirla((q * 1.5, yy), (q * sale, yy + l), r, 1.1)
    esquirla((0, -9), (0, 20.8), 3.5, 1.6)
    # Grietas de luz.
    for a, b, l in ((-.4, 2.4, 1), (.5, 7.6, -1), (-.4, 12, 1), (.3, -3, -1)): e.tinta(np.maximum(np.maximum(np.abs(y - b - 1.25 * l * (x - a)) - .42, np.maximum(-l * (x - a), l * (x - a) - 2.1)), e.d), "luz")
    # Guarda de acero helado, con nieve y carámbanos.
    e.pon(e.tubo([(-8, -5.2, 0), (-4.4, -8, 0), (0, -9, 0), (4.4, -8, 0), (8, -5.2, 0)], [.5, 1.25, 1.7, 1.25, .5]), "acero")
    for q in (-1, 1):
        for a, b, l in ((2.9, -9, 2.8), (4.6, -8.4, 4.2), (6.3, -7, 2.6)): e.pon(e.hueso((q * a, b, 0), (q * a, b - l, 0), .7, .1), "hielo")
        e.pon(e.tubo([(q * 2.4, -7.6, -.2), (q * 5, -6.4, -.2), (q * 7.8, -4.6, 0)], [.9, .85, .5]), "nieve")
    e.pon(e.bloque((0, -8.9, -1.5), (1.15, 1.15, .7), .1, giro(z=45)), "luz")
    mango(e, -17, -10, .95)
    for k in range(3): e.pon(e.aro((0, -11.6 - k * 2.1, 0), 1.0, .3), "acero")
    e.pon(e.hueso((0, -17, 0), (0, -18, 0), 1.4), "acero"); e.pon(e.bloque((0, -19, 0), (1.35, 1.35, 1.1), .1, giro(z=45)), "arista")
    return e, dict(hielo=M((120, 196, 240), .6, fino=10, dibujo=lambda x, y, z, g: np.clip(.8 + .016 * (y + 8), .75, 1.25)), sombra=M((54, 118, 196), .5, fino=10, dibujo=lambda x, y, z, g: np.clip(.8 + .016 * (y + 8), .75, 1.25)), arista=M((206, 240, 255), .4), luz=M((236, 253, 255), 0, luz=True), acero=M((78, 94, 130), .5, metal=.5, dibujo=usado(.7)), nieve=M((244, 250, 255), .1), cuero=M((32, 44, 78), .2, dibujo=CUERO["dibujo"]))

def calambre():
    """Espada bobina: dos raíles de acero con el rayo suelto entre ellos."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    for q in (-1, 1):
        e.pon(e.bloque((q * 2.75, 4.4, 0), (.85, 12.4, 1.0), .3), "acero")
        e.tinta(np.maximum(np.maximum(1.0 - (q * x - 2.2), np.abs(y - 4.4) - 11.6), e.d), "filo")
        for yy in (-3.6, 3.4, 10.4): e.pon(e.bloque((q * 2.75, yy, 0), (1.25, .75, 1.35), .25), "cobre")
        e.pon(e.hueso((q * 2.9, 16.6, 0), (q * 3.5, 20.9, 0), 1.0, .1), "filo"); e.pon(e.bola((q * 1.6, 18.2, 0), 1.1), "cobre")
    # El rayo, en zigzag, y sus ramas.
    p = [(0, -5.6, 0), (1.3, -2.4, 0), (-1.2, -1.2, 0), (1.2, 3.4, 0), (-1.3, 4.6, 0), (1.2, 9, 0), (-1.2, 10.2, 0), (1.1, 14.6, 0), (-.9, 15.6, 0), (0, 19.4, 0)]
    e.pon(e.tubo(p, [.72] * 10), "rayo"); e.tinta(np.maximum(e.tubo(p, [.34] * 10), e.d), "nucleo")
    for (a, b), (c, d) in (((1.0, -2.6), (1.9, -1.4)), ((-1, -.4), (-1.9, .9)), ((.9, 3.2), (1.9, 4.7)), ((-1.1, 5.6), (-1.9, 7)), ((.8, 9), (1.9, 8)), ((.9, 14.6), (1.9, 15.4)), ((-.8, 11.6), (-1.9, 13))): e.pon(e.hueso((a, b, 0), (c, d, 0), .4, .22), "rayo")
    # Caja de la guarda: bobina de cobre, manómetro y dos bombillas.
    e.pon(e.bloque((0, -7.7, 0), (4.7, 2.1, 2.1), .5), "hierro")
    for q in (-1, 1):
        for k in range(4): e.pon(e.aro((q * (5.2 + k * .95), -7.7, 0), 1.45, .48, giro(z=90)), "cobre")
        e.pon(e.hueso((q * 4.6, -7.7, 0), (q * 9, -7.7, 0), 1.0), "hierro"); e.pon(e.bola((q * 9.4, -7.7, 0), 1.25), "rayo")
        e.pon(e.tubo([(q * 3.6, -9.4, -1.2), (q * 3.6, -12.4, -1.4), (q * 1.4, -14.4, -.6)], [.42] * 3), "cable")
    e.pon(e.disco((0, -7.7, -2.0), 2.7, .7, .1, CARA), "laton"); e.pon(e.disco((0, -7.7, -2.6), 2.05, .3, 0, CARA), "esfera"); e.pon(e.hueso((0, -8.2, -3), (-1.1, -6.7, -3), .3), "aguja")
    # Mango de porcelana, como un aislante.
    e.pon(e.hueso((0, -18, 0), (0, -10, 0), .9), "cable")
    for k in range(5): e.pon(e.disco((0, -10.8 - k * 1.55, 0), 1.55, .52, .3), "porcelana")
    e.pon(e.bloque((0, -18.8, 0), (1.6, 1.3, 1.6), .4), "cobre"); e.pon(e.bola((0, -20.2, 0), (.8, .7, .8)), "rayo")
    return e, dict(acero=M((118, 128, 146), .5, metal=.55, dibujo=usado(.8)), filo=M((206, 220, 236), .6, metal=.4), cobre=COBRE, rayo=M((96, 220, 255), 0, luz=True), nucleo=M((240, 255, 255), 0, luz=True), hierro=M((58, 62, 76), .4, metal=.45, dibujo=usado(.8)), laton=ORO, esfera=M((244, 240, 224), .1), aguja=M((214, 40, 40), .1), cable=M((34, 32, 40), .2), porcelana=M((226, 218, 200), .55, dibujo=lambda x, y, z, g: np.where(g[..., 1] < -.3, .7, 1.)))

def motosierra():
    """Motosierra de gasolina, con calavera pintada."""
    e = Escultura(((-11, -21, -6), (11, 21, 6)), DADO); x, y, z = xyz(e)
    # Espada de la motosierra y cadena.
    d2 = np.where(y > 16.2, np.hypot(x + .8, y - 16.2) - 3.1, np.abs(x + .8) - 3.1)
    e.pon(np.maximum(np.maximum(d2, np.abs(z) - .6), -6 - y), "barra")
    canto = np.maximum(np.maximum(np.abs(d2 - .15) - .62, np.abs(z) - .85), -5 - y); e.pon(canto, "cadena")
    # Dientes: uno de cada dos, más alto y afilado.
    s = np.where(y > 16.2, 16.2 + 3.1 * np.sign(x + .8) * (np.pi / 2 - np.arctan2(y - 16.2, np.abs(x + .8))) * 0 + 3.1 * np.arctan2(y - 16.2, np.abs(x + .8)), y)
    f = ((s * np.sign(x + .8)) / 2.25) % 1
    e.pon(np.maximum(np.maximum(np.maximum(.4 - d2, d2 - .5 - 1.35 * (1 - f)), np.abs(z) - .8 * (1 - .4 * f)), np.maximum(-4.6 - y, f - .74)), "diente")
    for yy in (0, 5.2, 10.4): e.quita(np.maximum(e.bloque((-.8, yy, 0), (.85, 1.6, 2), .7), np.abs(z) - 3))
    # Motor.
    e.pon(e.bloque((.2, -9.4, 0), (5.6, 4.9, 3.6), 1.1), "naranja"); e.pon(e.bloque((.2, -5.4, 0), (4.4, 1.5, 3.0), .5), "negro")
    e.pon(e.bloque((.2, -13.3, 0), (5.8, .9, 3.8), .4), "gris")
    # Calavera en el costado.
    e.pon(np.maximum(e.bola((-.6, -8, -3.6), (3.1, 2.7, .9)), z + 3.2), "hueso"); e.pon(e.bloque((-.6, -10.9, -3.8), (1.75, 1.2, .6), .2), "hueso")
    for q in (-1, 1): e.pon(e.bola((-.6 + q * 1.25, -8.1, -4.5), (.95, .85, .4)), "negro"); e.tinta(np.maximum(np.maximum(np.abs(x + .6 - q * .62) - .26, y + 10.7), np.maximum(e.d, z + 4)), "negro")
    e.pon(e.bloque((-.6, -9.6, -4.4), (.3, .45, .3)), "negro")
    # Escape cromado, tapón y cuerda de arranque.
    e.pon(e.hueso((5.4, -7, .6), (8.2, -7, .6), 1.5), "cromo"); e.pon(e.hueso((8.2, -7, .6), (9, -4.2, .6), 1.05), "cromo"); e.pon(e.bola((9.1, -3.6, .6), (.75, .5, .75)), "brasa")
    e.pon(e.disco((3.9, -11.4, -3.7), 1.1, .5, .2, CARA), "cromo"); e.pon(e.disco((-6, -11.6, 0), 1.5, .8, .2, giro(z=90)), "negro")
    # Asas: la de delante, en arco, y el mango.
    e.pon(e.tubo([(-5, -6.6, -3), (-8.2, -5.4, -3), (-8.6, -5, 0), (-8.2, -5.4, 3), (-5, -6.6, 3)], [.8] * 5), "negro")
    e.pon(e.hueso((0, -20, 0), (0, -14, 0), 1.35), "negro"); e.pon(e.bloque((0, -20.1, 0), (2.0, .8, 1.7), .4), "naranja"); e.pon(e.bloque((1.5, -16, 0), (.7, 1.3, .6), .2), "rojo")
    for k in range(4): e.pon(e.aro((0, -18.8 + k * 1.05, 0), 1.35, .24), "gris")
    return e, dict(barra=M((178, 186, 198), .5, metal=.5, dibujo=usado()), cadena=M((52, 54, 62), .4, metal=.4), diente=M((214, 222, 232), .6, metal=.4), naranja=M((224, 92, 26), .45, dibujo=usado(.7), patina=(70, 40, 26)), negro=M((34, 34, 40), .3), gris=M((92, 96, 108), .4, metal=.4), hueso=M((244, 236, 214), .1), cromo=M((206, 214, 226), .8, metal=.7), brasa=M((255, 130, 30), 0, luz=True), rojo=M((214, 34, 38), .4))

def costillar(tension=0.0):
    """Arco de huesos: columna, costillas y una calavera en la empuñadura."""
    e = Escultura(((-14, -21, -5), (14, 21, 5)), DADO); x, y, z = xyz(e)
    p = [(5.4, 19.8, 0), (3.6, 17, 0), (-.8, 13.4, 0), (-3.6, 8.6, 0), (-4.2, 3.6, 0), (-3.6, 0, 0), (-4.2, -3.6, 0), (-3.6, -8.6, 0), (-.8, -13.4, 0), (3.6, -17, 0), (5.4, -19.8, 0)]
    c = escultor.curva(p, 200); L = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(c, axis=0), axis=1)))); T = np.gradient(c, axis=0)
    e.pon(e.tubo(p, [.12, .5, .75, .8, .8, .8, .8, .8, .75, .5, .12]), "hondo")
    n = 23
    for k in range(n):  # Vértebras, cada vez menores.
        s = (k + .5) / n * L[-1]; i = int(np.searchsorted(L, s)); q, t = c[i], T[i] / np.linalg.norm(T[i]); lejos = abs(2 * (k + .5) / n - 1)
        if lejos < .13: continue
        g = giro(z=np.degrees(np.arctan2(-t[0], t[1]))); r = 1.7 - .9 * lejos
        e.pon(e.disco(q, r, .62 - .15 * lejos, .3, g), "hueso")
        fuera = np.array((t[1], -t[0], 0)); fuera = fuera * (-1 if fuera[0] > 0 else 1); e.pon(e.hueso(q, q + fuera * (r + 1.0 - .4 * lejos), .5, .15), "hueso")
        if .2 < lejos < .72 and k % 2:  # Costillas, abiertas hacia delante.
            for s2 in (-1, 1):
                a = q + np.array((0, 0, s2 * .6)); w = 4.4 * (1 - .75 * lejos) + .8; sube = np.sign(q[1]) * .9
                e.pon(e.tubo([a, a + fuera * w * .55 + (0, sube * .5, s2 * 2.0), a + fuera * w + (0, sube * 1.4, s2 * 1.3), a + fuera * (w + .4) + (0, sube * 2.4, s2 * .2)], [.5, .52, .42, .15]), "hueso")
    # Empuñadura: calavera mirando hacia delante, con los ojos encendidos.
    e.pon(e.hueso((-3.7, -3, 0), (-3.7, 3, 0), 1.35), "cuero")
    e.pon(e.bola((-6, 1, 0), (3.3, 3.1, 2.9)), "hueso"); e.pon(e.bloque((-7.6, -2, 0), (1.8, 1.5, 1.6), .5), "hueso", .7)
    for q in (-1, 1):
        h = e.bola((-7.9, .8, q * 1.9), (1.35, 1.15, 1.5)); e.quita(h); e.tinta(np.maximum(h - .5, e.d), "negro"); e.pon(e.bola((-7.5, .8, q * 1.6), (.75, .7, .7)), "ojo")
        e.pon(e.hueso((-9, 2.2, q * 1.2), (-6.6, 2.4, q * 2.6), .55), "hueso", .3)
        for a in (-7.9, -6.8): e.tinta(np.maximum(np.maximum(np.abs(x - a) - .26, np.abs(y + 2.5) - 1), np.maximum(e.d, 1.3 - q * z)), "negro")
    for a in (-.75, 0, .75): e.tinta(np.maximum(np.maximum(np.abs(z - a) - .2, np.abs(y + 2.5) - .9), np.maximum(e.d, x + 8.7)), "negro")
    e.tinta(np.maximum(np.maximum(np.abs(y + 2.1) - .26, x + 5.6), np.maximum(e.d, 0 * z - 9)), "negro")
    # Cuerda de tendón.
    t = 5.2 + 7 * tension
    if tension:
        e.pon(e.hueso((t, 0, 0), (t - 15, 0, 0), .42), "asta"); e.pon(e.hueso((t - 14.6, 0, 0), (t - 17.4, 0, 0), 1.05, .1), "ojo")
        for s in (-1, 1): e.pon(e.bola((t - 1.4, s * .8, 0), (1.6, .75, .3), giro(z=-s * 20)), "pluma")
    return Mixta(e, lambda l: [cuerda(l, (5.2, q * 19.2, 0), (t, 0, 0), M((186, 60, 56), .2)) for q in (-1, 1)]), dict(hueso=M((228, 216, 186), .2, dibujo=usado(.8), patina=(86, 60, 44)), hondo=M((96, 58, 50), .1), negro=M((26, 18, 22), 0), cuero=M((58, 30, 34), .2, dibujo=CUERO["dibujo"]), ojo=M((255, 66, 48), 0, luz=True), asta=M((64, 44, 44), .1), pluma=M((40, 34, 40), .1))

def ancla():
    """Ancla de barco hundido, con cadena, percebes y algas."""
    e = Escultura(((-13, -21, -6), (13, 21, 6)), DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, 0, 0), (1.25, 17.4, 1.15), .4), "hierro"); e.pon(e.bola((0, 17.6, 0), (2.5, 2.2, 1.7)), "hierro", .8)
    e.pon(e.hueso((0, 17.6, 0), (0, 20.6, 0), 1.5, .2), "hierro")
    for q in (-1, 1):
        e.pon(e.tubo([(0, 17.4, 0), (q * 4.4, 16.4, 0), (q * 8, 13, 0), (q * 9.6, 8.6, 0)], [2.1, 1.95, 1.7, 1.3]), "hierro", .5)
        # Uña: placa en punta de flecha.
        g = giro(z=q * 6); c = np.array((q * 9.2, 7.6, 0)); l = (e.p - c.astype(np.float32)) @ g.astype(np.float32)
        a, b = l[..., 0], l[..., 1]; ancho = np.where(b > .6, 3.6 * np.clip((4.4 - b) / 3.8, 0, 1), 3.6 * np.clip((b + 6.2) / 6.8, 0, 1))
        e.pon(np.maximum(np.maximum(np.abs(a) - ancho, np.maximum(b - 4.4, -6.2 - b)) * .8, np.abs(l[..., 2]) - 1.2), "filo"); e.pon(np.maximum(np.abs(a) - .5, np.maximum(np.maximum(b - 3, -5 - b), np.abs(l[..., 2]) - 1.7)), "hierro")
    # Cepo de madera con zunchos.
    e.pon(e.hueso((-7, -9.4, 0), (7, -9.4, 0), 1.45), "madera")
    for q in (-1, 1): e.pon(e.aro((q * 5.6, -9.4, 0), 1.4, .45, giro(z=90)), "laton"); e.pon(e.bola((q * 7.3, -9.4, 0), 1.35), "hierro")
    e.pon(e.bloque((0, -9.4, 0), (1.9, 2.0, 1.9), .4), "hierro")
    # Empuñadura y argolla.
    e.pon(e.hueso((0, -17, 0), (0, -12, 0), 1.45), "cuerda"); e.pon(e.aro((0, -19, 0), 1.75, .55, CARA), "laton")
    # Cadena enrollada en la caña.
    for k in range(9):
        a = k * 1.15 - 2.2; p = (2.3 * np.sin(a), -5.4 + k * 2.15, -2.1 * np.cos(a)); q = (2.3 * np.sin(a + 1.15), -5.4 + (k + 1) * 2.15, -2.1 * np.cos(a + 1.15)); u = np.array(q) - p
        fuera = np.array((np.sin(a + .5), 0, -np.cos(a + .5))); g = escultor.marco(fuera if k % 2 else np.cross(u, fuera), u); l = e._local((np.array(p) + q) / 2, g)
        r = np.hypot(np.maximum(np.abs(l[..., 2]) - .75, 0), l[..., 0]); e.pon(np.hypot(r - .95, l[..., 1]) - .42, "cadena")
    # Percebes y algas.
    for a, b, c, r in ((1.2, 14.4, -1.4, .95), (-1.7, 15.6, -1.5, .75), (.2, 16, -1.8, .6), (-6.8, 14, -1.4, .85), (-7.8, 12.4, -1.1, .6), (5.2, 15.6, -1.4, .7), (1.0, -6.4, -1.5, .7)):
        e.pon(e.hueso((a, b, c + .4), (a, b, c - .5), r, r * .6), "percebe"); e.pon(e.bola((a, b, c - 1.1), r * .42), "hondo")
    for a, b, l in ((9.4, 6.4, 6), (-6.4, 14, 4.4), (3.6, -9.8, 5)):
        e.pon(e.tubo([(a, b, -1.1), (a + .7, b - l * .4, -1.5), (a - .4, b - l * .75, -1.4), (a + .3, b - l, -1.2)], [.6, .62, .48, .12]), "alga")
    return e, dict(hierro=M((76, 88, 100), .4, metal=.45, dibujo=usado(1.2), patina=(134, 66, 34)), filo=M((128, 142, 156), .5, metal=.45, dibujo=usado(1.2), patina=(134, 66, 34)), madera=MAD, laton=M((190, 150, 62), .45, metal=.5, patina=(52, 120, 98)), cuerda=M((206, 176, 118), .1, dibujo=lambda x, y, z, g: np.where((y * 1.1 + x * .5) % 1.2 < .35, .66, 1.)), cadena=M((150, 158, 172), .55, metal=.5, dibujo=usado(1.2), patina=(120, 62, 36)), percebe=M((214, 210, 192), .1), hondo=M((60, 54, 56), 0), alga=M((38, 92, 62), .35))

def llave():
    """Llave inglesa enorme, con el 15 grabado y un trapo atado."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, -1.5, 0), (1.75, 13, 1.15), .4), "acero"); e.quita(np.maximum(np.maximum(np.abs(x) - .85, np.abs(y - 1) - 7.2), .75 - np.abs(z)))
    # Boca abierta, ladeada.
    g = giro(z=-18); c = np.array((0, 14.4, 0)); l = (e.p - c.astype(np.float32)) @ g.astype(np.float32); a, b = l[..., 0], l[..., 1]
    cab = np.maximum(np.hypot(a / 6.6, (b + .4) / 6.4) * 6.5 - 6.5, np.abs(z) - 1.75); boca = np.maximum(np.abs(a + .1) - 2.5, -1.4 - b)
    boca = np.minimum(boca, np.hypot(a + .1, (b + 1.1)) - 2.5)
    e.pon(cab, "acero", 1.0); e.quita(np.maximum(boca, np.abs(z) - 9))
    e.tinta(np.maximum(np.maximum(boca - .75, e.d), -np.abs(z) * 0 - 9), "filo")
    e.pon(np.maximum(np.maximum(np.abs(np.hypot(a / 6.6, (b + .4) / 6.4) * 6.5 - 5.5) - .3, np.abs(z) - 2.05), 0 - boca - .9), "filo")
    # Estrella del otro extremo.
    e.pon(np.maximum(np.hypot(x, y + 16.6) - 4.1, np.abs(z) - 1.5), "acero", .8); an = np.arctan2(y + 16.6, x); e.quita(np.maximum(np.hypot(x, y + 16.6) - 2.0 - .35 * np.cos(an * 6), np.abs(z) - 9))
    # El 15, en relieve.
    for (u0, v0), (u1, v1) in (((0, 6.8), (0, 3.4)), ((-.55, 6.2), (0, 6.8)), ((.6, 1.9), (-.6, 1.9)), ((-.6, 1.9), (-.6, .4)), ((-.6, .4), (.5, .4)), ((.6, .3), (.6, -1.2)), ((.6, -1.4), (-.6, -1.4))): e.pon(e.hueso((-u0, v0, -.95), (-u1, v1, -.95), .38), "oro")
    # Cinta en el mango y trapo rojo con grasa.
    e.pon(np.maximum(e.bloque((0, -9.6, 0), (2.1, 3.4, 1.5), .5), 0 * x - 9), "cinta")
    e.pon(e.bloque((0, -5.4, 0), (2.3, .95, 1.75), .5), "trapo"); e.pon(e.bola((2.0, -5.4, -1.0), (1.35, 1.2, 1.1)), "trapo")
    for q, l1, dx in ((0, 6.4, 3.6), (1, 5, 1.6)):
        t = np.clip((-5.6 - y) / l1, 0, 1); cx = 2.2 + dx * t + .5 * np.sin(y * 1.3 + q); e.pon(np.maximum(np.maximum(np.abs(x - cx) - 1.05 - .35 * t, np.maximum(y + 5.6, -5.6 - l1 - y + .5 * np.abs(np.sin(x * 2.2)))), np.abs(z + 1.2 + .5 * np.sin(y * .9 + q * 2)) - .5), "trapo")
    return e, dict(acero=M((172, 182, 198), .65, metal=.6, dibujo=usado(1.1), patina=(60, 54, 52)), filo=M((222, 230, 240), .7, metal=.5), oro=M((236, 176, 52), .4), cinta=M((40, 42, 52), .2, dibujo=lambda x, y, z, g: np.where((y + x * .3) % 1.7 < .3, .6, 1.)), trapo=M((188, 36, 42), .1, dibujo=lambda x, y, z, g: np.where(np.sin(x * 1.7 + 2 * np.sin(y * 1.1)) > .82, .42, 1.)))

def ejes(x, y, z):
    """El giro del juego: primero z, después y, y por último x."""
    x, y, z = np.radians((x, y, z))
    a = np.array(((1, 0, 0), (0, np.cos(x), -np.sin(x)), (0, np.sin(x), np.cos(x))))
    b = np.array(((np.cos(y), 0, np.sin(y)), (0, 1, 0), (-np.sin(y), 0, np.cos(y))))
    c = np.array(((np.cos(z), -np.sin(z), 0), (np.sin(z), np.cos(z), 0), (0, 0, 1)))
    return a @ b @ c

def angulos(m):
    y = np.arcsin(np.clip(m[0, 2], -1, 1))
    if abs(m[0, 2]) < 0.9999:
        return np.degrees((np.arctan2(-m[1, 2], m[2, 2]), y, np.arctan2(-m[0, 1], m[0, 0])))
    return np.degrees((np.arctan2(m[2, 1], m[1, 1]), y, 0))

#: Las posturas de Minecraft para un dibujo plano: herramienta, arco, ballesta y objeto cualquiera.
BASES = {
    "mano": {"thirdperson_righthand": ((0, -90, 55), (0, 4, 0.5), 0.85), "firstperson_righthand": ((0, -90, 25), (1.13, 3.2, 1.13), 0.68)},
    "arco": {"thirdperson_righthand": ((-80, 260, -40), (-1, -2, 2.5), 0.9), "firstperson_righthand": ((0, -90, 25), (1.13, 3.2, 1.13), 0.68)},
    "ballesta": {"thirdperson_righthand": ((-90, 0, -60), (2, 0.1, -3), 0.9), "firstperson_righthand": ((-90, 0, -55), (1.13, 3.2, 1.13), 0.68)},
    "objeto": {"thirdperson_righthand": ((0, 0, 0), (0, 3, 1), 0.55), "firstperson_righthand": ((0, -90, 25), (1.13, 3.2, 1.13), 0.68)},
}

def posturas(base, gira, escala, corre=(0, 0, 0), alto=40, inclina=(0, 0, 0), primera=None, tercera=None, medio=(0, 0, 0)):
    """@param gira de la escultura al dibujo plano de Minecraft @param corre dónde queda su centro en ese dibujo @param alto lo que mide, para el hueco del inventario @param inclina cómo se ve en él"""
    d = {}
    for n, (r, t, s) in BASES[base].items():
        g, c, k = ejes(*r), np.array(corre, float), escala
        mas = {"firstperson_righthand": primera, "thirdperson_righthand": tercera}[n] or {}
        m = g @ ejes(*mas.get("gira", (0, 0, 0))) @ gira
        t = np.array(t) + s * g @ c + np.array(mas.get("mueve", (0, 0, 0)))
        d[n] = (m, t, s * k * mas.get("escala", 1))
    e = 15.4 / alto
    g = ejes(*inclina)
    d["gui"] = (g, -g @ np.array(medio, float) * e, e)
    d["ground"] = (np.eye(3), (0, 2, 0), e * 0.6)
    d["fixed"] = (ejes(inclina[0] * 0, 180, 0) @ ejes(0, 180, 0) @ ejes(0, 0, 0), (0, 0, 0), e)
    d["fixed"] = (ejes(0, 0, 0) @ ejes(0, 0, inclina[2] if abs(inclina[1]) < 90 else -inclina[2]), (0, 0, 0), e)
    d["on_shelf"] = (g, -g @ np.array(medio, float) * e, e)
    return {n: {"rotation": [round(float(v), 2) + 0.0 for v in angulos(m)], "translation": [round(float(np.clip(v, -80, 80)), 3) + 0.0 for v in t], "scale": [round(float(k), 4)] * 3} for n, (m, t, k) in d.items()}

Z = lambda a: ejes(0, 0, a)
VUELTA = ejes(0, 180, 0)
# --- Botín del asalto del Rey Creeper. El trono, que es un mueble, está en generar_trono.py.
PARCHE=lambda x,y,z,g: np.array([.80,1.,1.14,.92,1.06])[((np.floor(x/1.9)*7+np.floor(y/1.9)*3+np.floor(z/1.9)*5).astype(int))%5]
BOTIN = dict(
    oro=M((222,164,50), .5, metal=.6), rubi=M((226,40,62), .9), gema=M((40,214,104), .9), negro=M((24,30,26), .1), ojo=M((255,84,58), 0, luz=True), chispa=M((255,214,90), 0, luz=True),
    v1=M((92,184,78), .1, dibujo=PARCHE), v2=M((62,142,62), .1, dibujo=PARCHE), morado=M((126,34,112), .18), hierro=M((78,84,96), .45, metal=.5), cuero=M((70,38,34), .2), rosa=M((240,140,140), .05),
    armino=M((244,240,230), .05, dibujo=lambda x,y,z,g: np.where((np.floor(x/1.2+z/1.2)%4==0)&(np.floor(y/1.2)%3==0), .16, 1.)),
    madera=M((124,76,42), .12, dibujo=lambda x,y,z,g: np.where((x+.3*np.sin(y*.7))%2.1<.4, .74, 1.)),
    tnt=M((206,52,44), .25, dibujo=lambda x,y,z,g: np.where((np.arctan2(x,z)*12/np.pi)%2<.3, .72, 1.)), banda=M((236,226,204), .1))

def corona_real(e,c,r,alto,n=6,gr=.7):
    cx,cy,cz=c
    e.pon(e.aro(c,r,gr),"oro"); e.pon(e.aro((cx,cy+gr,cz),r,gr*.9),"oro")
    for k in range(n):
        a=-np.pi/2+k*2*np.pi/n; x,z=np.cos(a),np.sin(a)
        e.pon(e.hueso((cx+x*r,cy+.4,cz+z*r),(cx+x*r*1.12,cy+alto,cz+z*r*1.12),gr*1.2,gr*.5),"oro",.2)
        e.pon(e.bola((cx+x*r*1.13,cy+alto+.3,cz+z*r*1.13),gr*.95),"oro")
        e.pon(e.bola((cx+x*(r+gr*.7),cy+.5,cz+z*(r+gr*.7)),gr*.75),("rubi","gema")[k%2])
def manto():
    """Se ve la espalda: z negativa."""
    e=Escultura(((-15,-20,-8),(15,17,8)),DADO); x,y,z=xyz(e)
    t=np.clip((13-y)/30,0,1); w=7.4+5.2*t**.9
    pl=.95*t*np.sin(x*1.25+.4*np.sin(y*.15)); zc=-2.2*t**1.4-pl+.045*x*x*(1-t)
    bajo=-16.5+.9*np.sin(x*1.1)
    d=np.maximum(np.maximum(np.abs(x)-w,np.maximum(y-13,bajo-y)),np.abs(z-zc)-.75)*.75
    e.pon(d,"morado")
    h=y-bajo
    e.tinta(np.maximum(d,h-1.3),"oro"); e.tinta(np.maximum(d,np.abs(np.abs(x)-w+.5)-.55),"oro")
    e.tinta(np.maximum(d,np.abs(h-5.2-1.0*np.abs(((x*.5)%2)-1))-.5),"oro")
    # emblema: cara de creeper bordada
    for q in(-1,1):
        e.tinta(np.maximum(d,np.maximum(np.abs(x-q*3)-1.5,np.abs(y-3)-1.5)),"oro"); e.tinta(np.maximum(d,np.maximum(np.abs(x-q*1.9)-1.0,np.abs(y+3.6)-2.1)),"oro")
    e.tinta(np.maximum(d,np.maximum(np.abs(x)-1.5,np.abs(y+1.2)-2.0)),"oro")
    e.pon(e.tubo([(-9,11.3,2.5),(-5.5,13.6,-.4),(0,14.3,-1.3),(5.5,13.6,-.4),(9,11.3,2.5)],[2.0,2.4,2.5,2.4,2.0]),"armino",.3)
    for q in(-1,1): e.pon(e.bola((q*9.6,11,3),(1.9,1.9,1.5)),"oro"); e.pon(e.bola((q*9.9,11,1.6),(.9,.9,.8)),"rubi")
    return e,{k:BOTIN[k] for k in "oro morado armino rubi".split()}

def petardazo():
    e=Escultura(((-10,-22,-10),(10,23,10)),DADO); x,y,z=xyz(e); r=np.hypot(x,z)
    e.pon(e.hueso((0,-18,0),(0,2,0),1.25),"madera")
    for h in(-16,-13.6,-11.2,-8.8): e.pon(e.disco((0,h,0),1.75,.85,.3),"cuero")
    e.pon(e.bola((0,-19.4,0),(2.2,2,2.2)),"oro"); e.pon(e.bola((0,-21,0),1.0),"rubi")
    e.pon(e.disco((0,.2,0),3.4,.9,.4),"oro",.4)
    b=e.disco((0,7.2,0),6.1+.0*y,6,.5); b=np.maximum(b,r-(6.3-.018*(y-7.2)**2)); e.pon(b,"tnt")
    e.tinta(np.maximum(b,np.abs(y-7.2)-2.3),"banda")
    for h in(2.4,12): e.pon(e.disco((0,h,0),6.35,.85,.3),"oro")
    for h in(2.4,12):
        for k in range(8):
            a=k*np.pi/4; e.pon(e.bola((6.4*np.cos(a),h,6.4*np.sin(a)),.6),"hierro")
    # cara en la banda
    f=-5.9
    for q in(-1,1): e.pon(e.bloque((q*1.9,8.6,f),(1,.85,.8),.1),"negro"); e.pon(e.bola((q*1.9,8.5,f-.7),(.45,.45,.3)),"ojo"); e.pon(e.bloque((q*1.2,5.7,f),(.55,1.1,.8),.1),"negro")
    e.pon(e.bloque((0,6.5,f),(.8,1.2,.85),.1),"negro")
    corona_real(e,(0,13.6,0),4.3,3.6,6,.75)
    e.pon(e.tubo([(0,13,0),(.5,16,0),(-.4,18,0),(.9,19.6,0)],[.6,.5,.5,.45]),"cuero")
    for p in((.9,20.4,0),(2,21.2,0),(-.1,21.6,.3),(1.3,22.2,-.2)): e.pon(e.bola(p,.85 if p[1]<21 else .45),"chispa")
    return e,{k:BOTIN[k] for k in "oro rubi gema madera cuero tnt banda hierro negro ojo chispa".split()}

def mechita(que=("pata-1-1","pata-11","pata1-1","pata11","cuerpo","cabeza","ojo-1","ojo1","capa","corona")):
    """@param que los trozos que se esculpen: suelto, cada uno es el de criaturas/mechita.py"""
    e=Escultura(((-10,-12,-10),(10,16,10)),.4); x,y,z=xyz(e)
    for q in(-1,1):
        for w in(-1,1):
            if f"pata{q}{w}" in que: e.pon(e.bloque((q*2.1,-9.6,w*2.7),(1.9,2.2,2.3),.5),"v2"); e.pon(e.bloque((q*2.1,-11,w*2.7+(-.5)),(1.95,.8,2.5),.3),"v2")
    if "cuerpo" in que: e.pon(e.bloque((0,-5,0),(2.9,4,2.1),.7),"v1")
    f=-5.6
    if "cabeza" in que: e.pon(e.bloque((0,3.6,-.4),(5.7,5.2,5.3),.9),"v1")
    for q in(-1,1):
        if f"ojo{q}" in que: e.pon(e.bloque((q*2.7,4.2,f),(1.6,1.9,.5),.3),"negro"); e.pon(e.bola((q*2.3,5.1,f-.45),(.65,.7,.3)),"banda"); e.pon(e.bola((q*3.2,3.2,f-.45),(.35,.35,.25)),"banda")
        if "cabeza" in que: e.pon(e.bloque((q*1.1,.2,f),(.55,.95,.5)),"negro"); e.pon(e.bola((q*4.5,1.5,f+.1),(.9,.6,.35)),"rosa")
    if "cabeza" in que: e.pon(e.bloque((0,1.2,f),(.8,.85,.5)),"negro")
    if "cuerpo" in que: e.pon(e.aro((0,-1.5,0),2.7,1.1),"armino")
    if "capa" in que:
        c=np.maximum(np.maximum(np.abs(x)-(3+.25*(-1.5-y)),np.maximum(y+1.5,-8.6+.5*np.sin(x*1.6)-y)),np.abs(z-(2.7+.14*(-1.5-y)+.3*np.sin(x*1.6)))-.55)
        e.pon(c,"morado"); e.tinta(np.maximum(c,y+7.5),"oro")
    if "cuerpo" in que: e.pon(e.bola((0,-2,-3.5),(.95,1.05,.6)),"oro")
    if "corona" in que: corona_real(e,(1.2,9.5,-.3),3.2,2.6,6,.7); e.pon(e.bola((1.2,9.6,-.3),(2.7,1.9,2.7)),"rubi")
    return e,{k:BOTIN[k] for k in "oro rubi gema v1 v2 negro banda rosa armino morado".split()}

ESPADA = dict(base="mano", gira=Z(-45), escala=0.56, corre=(0.9, 0.9, 0), inclina=(12, 160, 45))
def espada(**k): return {**ESPADA, **k}
def suelto(escala, **k): return dict(base="mano", gira=Z(-45), escala=escala, inclina=(14, 155, 25), **k)

#: nombre: (escultura, cómo se sujeta, o None si la coloca cliente/Agarre.java)
MODELOS = {
    "medianoche": (medianoche, espada()), "brasa": (brasa, espada()), "rey": (rey, espada()), "colmillo": (colmillo, espada()),
    "sarten": (sarten, espada(gira=Z(-45) @ VUELTA, inclina=(12, -20, -45))), "jamon": (jamon, espada(gira=Z(-45) @ VUELTA, inclina=(12, -20, -45))), "verbena": (verbena, espada()), "campanazo": (campanazo, espada()),
    "guadana": (guadana, espada(escala=0.66, corre=(1.6, 1.6, 0))), "espeton": (espeton, espada(escala=0.7, corre=(2.6, 2.6, 0))),
    "enredadera": (enredadera, dict(base="arco", gira=Z(-45), escala=0.56, inclina=(10, 160, 45))),
    "enredadera_1": (lambda: arco(0.35), "enredadera"), "enredadera_2": (lambda: arco(0.7), "enredadera"), "enredadera_3": (lambda: arco(1), "enredadera"),
    "ballesta": (ballesta, dict(base="ballesta", gira=Z(45) @ VUELTA, escala=0.62, inclina=(12, 160, 45), alto=33)),
    "ballesta_1": (lambda: ballesta(0.5), "ballesta"), "ballesta_2": (lambda: ballesta(1), "ballesta"), "ballesta_3": (lambda: ballesta(1, True), "ballesta"),
    "escarcha": (escarcha, espada()), "calambre": (calambre, espada()), "motosierra": (motosierra, espada()), "ancla": (ancla, espada()), "llave": (llave, espada()),
    "costillar": (costillar, dict(base="arco", gira=Z(-45), escala=0.56, inclina=(10, 160, 45))),
    "costillar_1": (lambda: costillar(0.35), "costillar"), "costillar_2": (lambda: costillar(0.7), "costillar"), "costillar_3": (lambda: costillar(1), "costillar"),
    "trompeta": (trompeta, dict(suelto(0.5, alto=36, corre=(1, 1, 0), primera={"escala": 0.84}), inclina=(12, 160, 42), medio=(1, 0, 0))), "guitarra": (guitarra, dict(suelto(0.62, alto=40, corre=(-1, -1, 0)), gira=Z(-45) @ VUELTA, inclina=(14, 155, 25))),
    "castanuelas": (castanuelas, suelto(0.4, alto=22, corre=(-3, -3, 0))), "tambor": (tambor, suelto(0.45, alto=27, corre=(-2, -2, 0))),
    "gaita": (gaita, suelto(0.5, alto=34, corre=(-1, -1, 0))), "cencerro": (cencerro, suelto(0.42, alto=24, corre=(-3, -3, 0))),
    "silbato": (silbato, suelto(0.36, alto=20, corre=(0, 0, 0))), "bocina": (bocina, suelto(0.5, alto=34, corre=(1, 1, 0))),
    "maracas": (maracas, suelto(0.45, alto=32, corre=(0, 0, 0))), "pandereta": (pandereta, suelto(0.42, alto=28, corre=(-1, -1, 0))), "triangulo": (triangulo, suelto(0.42, alto=28, corre=(-1, -1, 0))),
    "violin_1": (lambda: violin(False), "violin"), "violin_2": (arco_de_violin, "violin"), "gaita_1": (gaita_puesta, "gaita"),
    "electrica": (electrica, dict(suelto(0.6, alto=42, corre=(-1, -1, 0)), gira=Z(-45) @ VUELTA, inclina=(14, 155, 25))), "keytar": (keytar, dict(suelto(0.6, alto=41, corre=(-1, -1, 0)), gira=Z(-45) @ VUELTA, inclina=(14, 155, 25))),
    "piano": (piano, dict(base="objeto", gira=ejes(0, 90, 0), escala=0.2, alto=47, inclina=(20, 218, 0))),
    "tambor_1": (lambda: tambor(True), None), "tambor_2": (palillo, None), "tambor_3": (correa, None), "maracas_1": (lambda: maracas("rojo"), None), "maracas_2": (lambda: maracas("verde"), None),
    "triangulo_1": (lambda: triangulo(True), None), "triangulo_2": (baqueta, None), "castanuelas_1": (concha, None), "bocina_1": (lambda: bocina("cuerno"), None), "bocina_2": (lambda: bocina("pera"), None),
    "saxofon": (saxofon, suelto(0.5, alto=36, corre=(1, 1, 0))), "violin": (violin, suelto(0.5, alto=38, corre=(0, 0, 0))), "acordeon": (acordeon, suelto(0.5, alto=30, corre=(-1, -1, 0))),
    "acordeon_1": (lambda: acordeon("teclas"), None), "acordeon_2": (lambda: acordeon("botones"), None), "acordeon_3": (lambda: acordeon("pliegue"), None),
    "confeti": (confeti, suelto(0.5, alto=33, corre=(1, 1, 0))), "pompero": (pompero, suelto(0.5, alto=33, corre=(1, 1, 0))),
    "pistola": (pistola, suelto(0.42, alto=31, corre=(1, 1, 0))), "matasuegras": (matasuegras, suelto(0.36, alto=21, corre=(-2, -2, 0))), "matasuegras_1": (lambda: matasuegras(True), "matasuegras"),
    "pollo_goma": (pollo, suelto(0.42, alto=34)), "dado": (dado, suelto(0.42, alto=20, primera={"escala": 0.8})), "bengala": (bengala, suelto(0.5, alto=36, corre=(1, 1, 0))), "traca": (traca, suelto(0.42, alto=38, primera={"escala": 0.7})),
    "bola_cristal": (bola_cristal, suelto(0.4, alto=26, primera={"escala": 0.75})), "bola_nieve": (bola_nieve, suelto(0.4, alto=26, primera={"escala": 0.75})), "paraguas": (paraguas, suelto(0.7, alto=40, corre=(2, 2, 0), primera={"escala": 0.6})), "lampara": (lampara, suelto(0.42, alto=28)),
    "pizza": (pizza, dict(suelto(0.34, alto=22), gira=Z(-45) @ VUELTA, inclina=(14, 162, 0))), "pizza_picante": (lambda: pizza(True), dict(suelto(0.34, alto=22), gira=Z(-45) @ VUELTA, inclina=(14, 162, 0))),
    "buho": (buho, suelto(0.4, alto=27)), "alas": (alas, suelto(0.4, alto=42)), "farol": (farol, suelto(0.4, alto=28)),
    "petardazo": (petardazo, espada(escala=0.6)), "manto": (manto, suelto(0.42, alto=38)), "mechita": (mechita, suelto(0.42, alto=30)),
}

#: Cómo sujeta Minecraft el tridente al apuntar, y dónde le queda el centro.
APUNTADO = {"thirdperson_righthand": ((0, 90, 180), (8, -17, 9), 1), "thirdperson_lefthand": ((0, 90, 180), (8, -17, -7), 1), "firstperson_righthand": ((0, -90, 25), (-3, 17, 1), 1), "firstperson_lefthand": ((0, 90, -25), (13, 17, 1), 1)}
def como_el_del_juego(posturas, centro, tallas, vuelta=np.eye(3)):
    """Donde iría el objeto del juego, que se dibuja desde la esquina del bloque. @param tallas lo que mide la escultura respecto a él, en tercera persona y en primera"""
    d = {}
    for n, (giro_, t, s) in posturas.items():
        # En la mano izquierda, el juego refleja el giro y el sitio.
        q = -1 if "left" in n else 1
        g = ejes(giro_[0], q * giro_[1], q * giro_[2])
        t = np.array((q * t[0], t[1], t[2])) + s * g @ np.array(centro)
        a = angulos(g @ vuelta)
        d[n] = {"rotation": [round(float(v), 2) + 0. for v in (a[0], q * a[1], q * a[2])], "translation": [round(float(v), 3) + 0. for v in (q * t[0], t[1], t[2])], "scale": [round(s * tallas["first" in n], 4)] * 3}
    return d

def otra_postura(n, display):
    """El mismo modelo, sujeto de otra manera mientras se usa."""
    (RES / f"models/item/arma/{n}_1.json").write_text(json.dumps({"parent": f"calvoscraft:item/arma/{n}", "display": display}, separators=(",", ":")) + "\n")
    if n in ("saxofon", "guitarra", "electrica"):
        (RES / f"items/arma/{n}_1.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/arma/{n}_1"}}, separators=(",", ":")) + "\n")

#: Dónde queda la mano derecha del juego en la figura del jugador al soplar el cuerno: el brazo, 85 grados hacia arriba y 30 hacia dentro. En la figura, x va a su izquierda, y hacia abajo y z hacia atrás.
MANO = ejes(0, -30, 0) @ ejes(-85, 0, 0) @ ejes(-90, 0, 0) @ ejes(0, 180, 0)
#: Lo mismo al cargar una ballesta, con el brazo cruzado delante del cuerpo: así sujetan la guitarra quienes no tienen el modpack.
CRUZADA = ejes(0, np.degrees(-.8), 0) @ ejes(np.degrees(-.97079635), 0, 0) @ ejes(-90, 0, 0) @ ejes(0, 180, 0)
def terna(a, b):
    a, b = np.array(a, float), np.array(b, float); a /= np.linalg.norm(a); b -= a * (a @ b); b /= np.linalg.norm(b)
    return np.stack((a, b, np.cross(a, b)), 1)

def en_la_figura(giro_, sitio, escala, primera, centro=(0, 0, 0), mano=MANO):
    """Cómo se ve al tocarlo. @param sitio el del origen de la escultura en la figura @param centro el punto de la escultura que está en el centro de su modelo @param primera giro, sitio y tamaño para quien lo toca @param mano cómo pone el juego la mano derecha"""
    g = mano.T @ giro_
    t = mano.T @ (np.array(sitio, float) - (np.array((-5, 2, 0)) + mano @ (1, 2, -10))) + g @ np.array(centro, float) * escala
    d = {"thirdperson_righthand": (angulos(g), t, escala), "firstperson_righthand": primera}
    return {n: {"rotation": [round(float(v), 2) + 0. for v in r], "translation": [round(float(v), 3) + 0. for v in t], "scale": [round(k, 4)] * 3} for n, (r, t, k) in d.items()}

def en_la_boca(boquilla, sale, arriba, escala, primera, boca=(0, -2.2, -4.4), baja=2):
    """Con la boquilla en los labios y recto hacia delante. @param sale hacia dónde sale el sonido en la escultura @param baja los grados que se inclina"""
    g = terna((0, np.sin(np.radians(baja)), -np.cos(np.radians(baja))), (0, -1, 0)) @ terna(sale, arriba).T
    return en_la_figura(g, np.array(boca, float) - g @ np.array(boquilla, float) * escala, escala, primera)

def colgado(boca=(0, -2, -4.5), escala=.5):
    """El saxofón: la boquilla en los labios, las llaves hacia su derecha y el pie, un poco hacia ese lado."""
    g = ejes(0, 0, 12) @ ejes(3, 0, 0) @ ejes(0, 12, 0) @ np.array(((0, 0, 1), (0, -1, 0), (1, 0, 0)), float)
    return g, np.array(boca) - g @ (9.6, 14.6, 0) * escala, escala

#: El violín en la figura: de la barbilla a la voluta, y hacia dónde miran las cuerdas; su tamaño, y el del arco.
VOLUTA, HOMBRO, TALLA = np.array((np.sin(np.radians(36)), -.07, -np.cos(np.radians(36)))), (3.2, .3, -1.6), .4
VOLUTA /= np.linalg.norm(VOLUTA)
_alto = np.array((0, -1, 0)) + VOLUTA * VOLUTA[1]; _alto /= np.linalg.norm(_alto); _fuera = np.cross(VOLUTA, _alto)
CUERDAS = _alto * np.cos(np.radians(30)) + _fuera * np.sin(np.radians(30)); PASADA = _fuera * np.cos(np.radians(30)) - _alto * np.sin(np.radians(30))
def al_hombro():
    g = np.stack((np.cross(VOLUTA, -CUERDAS), VOLUTA, -CUERDAS), 1)
    return g, np.array(HOMBRO) - g @ (0, -15.4, 0) * TALLA, TALLA
def en_el_violin(p): g, t, k = al_hombro(); return g @ np.array(p, float) * k + t
#: Por dónde pasa el arco, y la mano en mitad de su recorrido, a seis píxeles y medio.
ROCE = en_el_violin((0, -3.2, -3.1))
def el_arco(q=6.5):
    g = np.stack((CUERDAS, -PASADA, np.cross(CUERDAS, -PASADA)), 1)
    return g, ROCE + PASADA * q - g @ (-1.2, -15.6, 0) * TALLA, TALLA

def cruzada(alza, fuera, cae, caja, escala, centro=-10.5):
    """Una guitarra, o el teclado, delante del cuerpo. @param alza y fuera, los grados que el mástil sube y se separa @param cae los que la tapa mira hacia arriba @param caja dónde queda el centro de la caja, que en la escultura está a la altura de «centro»"""
    a, f, c = np.radians((alza, fuera, cae))
    mastil = np.array((np.cos(a) * np.cos(f), -np.sin(a), -np.cos(a) * np.sin(f))); tapa = np.array((0, -np.sin(c), -np.cos(c))); tapa -= mastil * (mastil @ tapa); tapa /= np.linalg.norm(tapa)
    g = np.stack((np.cross(mastil, -tapa), mastil, -tapa), 1)
    return g, np.array(caja) - g @ (0, centro, 0) * escala, escala
TECLADO = cruzada(17, 24, 24, (-3.6, 9.0, -4.4), .56, -6)
ESPANOLA, ELECTRICA = cruzada(26, 26, 18, (-3.4, 9.3, -4.1), .6), cruzada(32, 28, 12, (-3.4, 9.3, -4), .58)

#: El brazo con algo en la mano y sin usarlo, caído y un poco hacia delante. Las guitarras y el teclado van entonces donde se tocan, pegados al cuerpo: así los ven quienes no tienen el modpack y Bedrock.
REPOSO = ejes(-18, 0, 0) @ ejes(-90, 0, 0) @ ejes(0, 180, 0)
COLGADAS = {"guitarra": ESPANOLA, "electrica": ELECTRICA, "keytar": TECLADO}

#: Los que se tocan llevándoselos a la boca o al hombro, con el modelo que se ve mientras tanto: cómo queda desde fuera y para quien lo toca. Los mueve cliente/Manos.java, que tiene los puntos a los que van las manos. «violin_2» es el arco.
SOPLADOS = {
    "trompeta_1": lambda: en_la_boca((2.9, -17.2, -1.9), (0, 1, 0), (1, 0, 0), .46, ((178.3, -66.8, -121.9), (2.4, 4, -2.6), .44)),
    "saxofon_1": lambda: en_la_figura(*colgado(), ((-144.33, -61.15, 156.96), (-.27, 3.9, -2.77), .47)),
    "violin_1": lambda: en_la_figura(*al_hombro(), ((95.83, -9.16, 154.98), (-10.99, 1.22, -2.08), .46)),
    "violin_2": lambda: en_la_figura(*el_arco(), ((10.08, 24.68, 79.91), (-9.21, 2.83, -.98), .46)),
    "guitarra_1": lambda: en_la_figura(*ESPANOLA, ((139.68, 5.16, 109.66), (-6.9, .3, -3.07), .46), mano=CRUZADA),
    "electrica_1": lambda: en_la_figura(*ELECTRICA, ((139.68, 5.16, 109.66), (-6.9, .3, -3.07), .46), mano=CRUZADA),
    "keytar_1": lambda: en_la_figura(*TECLADO, ((139.68, 5.16, 109.66), (-6.9, .3, -3.07), .46), mano=CRUZADA),
    "gaita_1": lambda: en_la_figura(np.diag((-1., -1, 1)), (0, 0, 0), 1 / PUESTA, ((42, -18, 0), (-15.5, 5.68, 2.66), .648), CENTRO)}

def ficha(nombre):
    """Lo que se ve en cada momento: el arco y la ballesta cambian al tensarse; la trompeta, al llevársela a la boca."""
    m = lambda n: {"type": "minecraft:model", "model": f"calvoscraft:item/arma/{n}", **({"tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xD8DCE4}]} if n in ANILLAS else {})}
    if nombre in ("enredadera", "costillar"):
        return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": m(nombre), "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05, "fallback": m(f"{nombre}_1"), "entries": [{"threshold": 0.65, "model": m(f"{nombre}_2")}, {"threshold": 0.9, "model": m(f"{nombre}_3")}]}}
    if nombre == "ballesta":
        return {"type": "minecraft:select", "property": "minecraft:charge_type", "cases": [{"when": ["arrow", "rocket"], "model": m("ballesta_3")}], "fallback": {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": m(nombre), "on_true": {
            "type": "minecraft:range_dispatch", "property": "minecraft:crossbow/pull", "fallback": m("ballesta_1"), "entries": [{"threshold": 0.7, "model": m("ballesta_2")}]}}}
    if nombre == "piano":
        # Mientras se toca está desplegado en el suelo (juego/PianoDeCola.java).
        return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": m(nombre), "on_true": {"type": "minecraft:empty"}}
    if nombre == "violin":
        return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": m(nombre), "on_true": {"type": "minecraft:composite", "models": [m("violin_1"), m("violin_2")]}}
    if nombre in ("matasuegras", "espeton") or f"{nombre}_1" in SOPLADOS:
        return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": m(nombre), "on_true": m(f"{nombre}_1")}
    return m(nombre)

#: De dónde les viene la luz a las que se tocan tumbadas: de arriba y de un lado.
LUZ = {"trompeta": (.62, .5, -.6)}

#: Dónde lleva cada arma la anilla que dice de qué material es: su altura y su medio ancho. La tiñe el servidor (Armas.java).
ANILLAS = {"medianoche": (-16.4, 1.5), "brasa": (-15.6, 1.5), "rey": (-17.6, 1.5), "colmillo": (-16.8, 1.5), "sarten": (-17.2, 1.7), "jamon": (-17, 1.7), "verbena": (-18.2, 1.5), "guadana": (-18.6, 1.5),
           "escarcha": (-16.2, 1.5), "calambre": (-17.4, 1.7), "motosierra": (-14.4, 2.0), "llave": (-12.6, 2.4)}

def anilla(d, nombre):
    alto, w = ANILLAS[nombre]
    w += 0.06  # Un poco por fuera de los dados del mango: en el mismo plano, los dos colores parpadean.
    d["textures"]["w"] = "calvoscraft:item/arma/anilla"
    d["elements"].append({"from": [8 - w, 8 + alto - 0.8, 8 - w], "to": [8 + w, 8 + alto + 0.8, 8 + w], "faces": {c: {"uv": [0, 0, 16, 16] if c in ("up", "down") else [0, 0, 16, 8], "texture": "#w", "tintindex": 0} for c in ("up", "down", "north", "south", "east", "west")}})

#: Las cuerdas: dónde queda la primera en cada punto por el que pasan todas, que las demás se reparten por igual, y lo gruesas que son. En el violín, del cordal al puente y a la cejuela.
CORDAJES = {"violin": (((.735, -9.6, -2.6), (1.05, -7.4, -3.2), (.651, 13.3, -2.5)), (.17, .15, .13, .11)),
            "guitarra": (((1.45, -11.8, -2.45), (.8, 14, -2.5)), (.19, .18, .17, .15, .14, .13)), "electrica": (((1.25, -12.2, -2.75), (.8, 16, -1.95)), (.18, .17, .15, .13, .12, .11))}
def cordaje(d, nombre):
    """Las cuerdas son más finas que un dado."""
    d["textures"]["w"] = "calvoscraft:item/arma/anilla"
    pasan, gruesas = CORDAJES[nombre]
    for k, w in zip(np.linspace(-1, 1, len(gruesas)), gruesas):
        for a, b in zip(pasan, pasan[1:]):
            a, b = (a[0] * k, *a[1:]), (b[0] * k, *b[1:])
            a, b = np.array(a), np.array(b); v = b - a; n = np.linalg.norm(v); m = (a + b) / 2 + 8
            d["elements"].append({"from": [round(float(q), 3) for q in m - (w / 2, n / 2, w / 2)], "to": [round(float(q), 3) for q in m + (w / 2, n / 2, w / 2)],
                "rotation": {"origin": [round(float(q), 3) for q in m], "x": round(float(np.degrees(np.arctan2(v[2], v[1]))), 3), "y": 0, "z": round(float(np.degrees(np.arcsin(-v[0] / n))), 3)}, "shade": False,
                "faces": {c: {"uv": [0, 0, 1, 1], "texture": "#w"} for c in ("north", "east", "west")}})

def tallar(nombre):
    e, p = MODELOS[nombre][0]()
    sol = escultor.SOL
    escultor.SOL = np.array(LUZ.get(nombre, sol)) / np.linalg.norm(LUZ.get(nombre, sol))
    e = e.tallar(p)
    escultor.SOL = sol
    return e

def retrato(nombre):
    """Su foto recortada, sin fondo."""
    im = tallar(nombre).foto(22, 10, 7)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())

def pompa():
    """Una pompa de jabón suelta: una lámina que mira siempre a la cámara (Pompas.java)."""
    n = 64
    y, x = (np.mgrid[0:n, 0:n] + 0.5) / n * 2 - 1
    r, a = np.hypot(x, y), np.arctan2(y, x)
    color = np.stack([200 + 55 * np.sin(a * 2 + 0.6), 214 + 41 * np.sin(a * 2 + 2.6), 235 + 20 * np.cos(a * 3)], -1)
    alfa = np.where(r < 0.94, 26 + 190 * np.clip((r - 0.55) / 0.39, 0, 1) ** 2.2, 0)
    brillo = np.hypot((x + 0.38) * 1.1, (y + 0.42) * 1.6) < 0.2
    color[brillo], alfa[brillo] = 255, 235
    f = RES / "textures/item/arma/pompa.png"
    Image.fromarray(np.dstack([color, alfa]).clip(0, 255).astype(np.uint8)).save(f, optimize=True)
    (RES / "models/item/arma/pompa.json").write_text(json.dumps({"textures": {"0": "calvoscraft:item/arma/pompa", "particle": "calvoscraft:item/arma/pompa"}, "elements": [{"from": [0, 0, 8], "to": [16, 16, 8], "faces": {c: {"uv": [0, 0, 16, 16], "texture": "#0"} for c in ("north", "south")}}]}) + "\n")
    (RES / "items/arma/pompa.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "calvoscraft:item/arma/pompa"}}) + "\n")

def main():
    total = 0
    pedidos = [a for a in sys.argv[1:] if not a.startswith("-")]
    if "--foto" in sys.argv:
        nombres = pedidos[1:] or list(MODELOS)
        lado = 6; hoja = Image.new("RGB", (300 * lado, 300 * -(-len(nombres) // lado)), (44, 52, 74))
        for i, n in enumerate(nombres):
            im = retrato(n); im.thumbnail((280, 280)); hoja.paste(im, (300 * (i % lado) + (300 - im.width) // 2, 300 * (i // lado) + (300 - im.height) // 2), im)
        hoja.save(pedidos[0])
        return
    f = RES / "textures/item/arma/anilla.png"
    f.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.stack([np.repeat(np.linspace(255, 190, 16).astype(np.uint8)[:, None], 16, 1)] * 3, -1)).save(f, optimize=True)
    pompa()
    for n, (_, postura) in MODELOS.items():
        if pedidos and n not in pedidos:
            continue
        e = tallar(n)
        cuantos, lado = e.escribir(f"arma/{n}", eje=CENTRO if n == "gaita_1" else (0, 0, 0))
        f = RES / f"models/item/arma/{n}.json"
        d = json.loads(f.read_text()); d["gui_light"] = "front"
        if postura is not None:
            d["display"] = posturas(**(MODELOS[postura][1] if isinstance(postura, str) else postura)); d["display"].update(SOPLADOS[n]() if n in SOPLADOS else {})
        if n in COLGADAS:
            d["display"]["thirdperson_righthand"] = en_la_figura(*COLGADAS[n], (*(np.zeros(3),) * 2, 1), mano=REPOSO)["thirdperson_righthand"]
        if n in ANILLAS:
            anilla(d, n)
        if n.removesuffix("_1") in CORDAJES:
            cordaje(d, n.removesuffix("_1"))
        if n.startswith("pizza"):
            d["textures"]["particle"] = "minecraft:item/pumpkin_pie"  # Las migas al comerla.
        f.write_text(json.dumps(d, separators=(",", ":")) + "\n")
        if n in ("espeton", "tridente"):
            otra_postura(n, como_el_del_juego(APUNTADO, (-8, -19.5, -8), (.72, .72)))
        if f"{n}_1" in SOPLADOS and f"{n}_1" not in MODELOS:
            otra_postura(n, SOPLADOS[f"{n}_1"]())
        f = RES / f"items/arma/{n}.json"
        if n in SOPLADOS or postura is None:
            pass  # Suelto, para que el juego lo pueda mover aparte.
        elif isinstance(postura, str):
            f.unlink()
        else:
            f.write_text(json.dumps({"model": ficha(n)}, separators=(",", ":")) + "\n")
        total += cuantos
        print(f"{n:14} {cuantos:5} rectángulos, textura de {lado}")
    revisar(pedidos)
    generar_iconos_objeto.main()
    print("en total,", total)


if __name__ == "__main__":
    main()
