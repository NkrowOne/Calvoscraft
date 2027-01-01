#!/usr/bin/env python3
"""El aparato pirata: un maletín de asalto que se abre en el suelo, delante del Centinela, mientras lo piratean (ver Pirateo.java y PiezaBase.java).

    python3 herramientas/esculpir_pirata.py

Después: generar_atril.py (el icono), generar_menu_pirateo.py (la cabecera de la prueba) y generar_bedrock.py.
Las otras dos propuestas que se enseñaron al dueño, el 1-1, están en los archivos del proyecto: torretas/aparato-pirata/fuentes.
"""
import numpy as np

from escultor import Escultura, giro
from generar_armas import M, usado, xyz

DADO = 0.4
#: Apoyado en el suelo. Lo que mide en el mundo, también en PiezaBase.APARATO y en obras() de generar_bedrock.py.
SUELO, ESCALA = -8, 0.55
X = giro(z=90)
CHAPA=M((66,70,80),.35,metal=.45,dibujo=usado(.9),patina=(46,34,28))
OSC=M((34,36,43),.25,metal=.3,dibujo=usado(.7))
LATON=M((138,108,62),.42,metal=.6,dibujo=usado(1.1),patina=(70,46,24))
COBR=M((152,86,58),.42,metal=.6,dibujo=usado(1.1),patina=(66,40,34))
PIEL=M((84,52,36),.18,dibujo=lambda x,y,z,g:(1+.1*np.sin(x*2.1+1.3*np.sin(y*1.7)))*np.where(y%2.3<.4,.72,1.))
def rejas(e,d,m):
    e.quita(d); e.tinta(np.maximum(d-.5,e.d),m)

def aparato():
    """Abierto: caja de acero forrada, con la pantalla y las válvulas en la tapa; debajo, el teclado, un mando, tres palancas y la bobina."""
    e=Escultura(((-14,-9,-13),(14,16,10)),DADO); x, y, z=xyz(e)
    # base
    e.pon(e.bloque((0,-4.4,-2),(11,3.2,7.4),.8),"chapa"); e.pon(e.bloque((0,-1.5,-2),(10.2,.7,6.6),.3),"osc")
    e.quita(np.maximum(np.abs(y+2.6)-.2,-(e.bloque((0,-4.4,-2),(10.6,3.2,7.0),.8))))
    for q in(-1,1):
        for zz in(-8.6,4.6): e.pon(np.maximum(e.bloque((0,-4.4,-2),(11.35,3.5,7.75),.6),e.bloque((q*11,-5,zz),(1.9,4,1.9),0)),"laton")
        e.pon(e.bloque((q*6.6,-2.6,-9.5),(1.2,1.5,.5),.2),"laton"); e.pon(e.bloque((q*6.6,-2.9,-10.1),(.7,.8,.35),.1),"filo")
    e.pon(e.tubo([(-3.4,-4,-9.4),(-3.2,-4.3,-11.6),(3.2,-4.3,-11.6),(3.4,-4,-9.4)],[.6,.95,.95,.6]),"piel")
    # tapa abierta
    g=giro(x=14); c=np.array((0,6.6,6.6)); L=lambda a,b,d:tuple(g@np.array((a,b,d))+c)
    e.pon(e.bloque(tuple(c),(11,7.4,1.7),.8,g),"chapa"); e.pon(e.bloque(L(0,0,-1.5),(10,6.5,.6),.3,g),"osc")
    for q in(-1,1):
        for yy in(-1,1): e.pon(np.maximum(e.bloque(tuple(c),(11.35,7.75,2.0),.6,g),e.bloque(L(q*11,yy*7.4,0),(1.8,1.8,4),0,g)),"laton")
        e.pon(e.hueso((q*8,-.9,5),(q*5.4,-.9,5),.9),"laton")
    qx=(e.p-c.astype(np.float32))@g.astype(np.float32); u,v,w=(qx[...,k] for k in range(3))
    e.pon(e.bloque(L(2.2,.3,-2),(6.8,5.2,.7),.5,g),"chapa")
    rejas(e,e.bloque(L(2.2,.3,-3),(6,4.4,.95),.6,g),"vidrio")
    den=np.maximum(np.maximum(e.bloque(L(2.2,.3,-2.3),(5.6,4.0,1.3),.4,g),e.d),0*x-.01)
    s=(u-2.2)
    e.tinta(np.maximum(np.abs(v-1.1-2.0*np.sin(s*1.55+.4)*np.exp(-(s/2.9)**2))-.3,den),"traza")
    for k,(a,b) in enumerate(((-4.9,3.6),(-4.9,1.2))): e.tinta(np.maximum(np.maximum(np.abs(v+2.1+k*1.2)-.24,np.abs(s-(1.2 if k==0 else 2.6))-(3.8 if k==0 else 2.4)),den),"traza2")
    # valvulas junto a la pantalla
    for yy in(3.4,0,-3.4):
        e.pon(e.disco(L(-7.3,yy-1,-2.3),1.2,.5,.2,g),"laton"); e.pon(e.hueso(L(-7.3,yy-.4,-2.4),L(-7.3,yy+1.0,-2.4),.85),"ambar")
    # teclado: teclas de baquelita, una gastada
    for f in range(3):
        for k in range(7): e.pon(e.bloque((-2.6+k*1.75,-.6+.0*f,-6.9+f*1.75),(.64,.6,.64),.2),"tecla" if (f,k)!=(0,6) else "testigo")
    # mandos
    for xx in(-7.6,): 
        e.pon(e.disco((xx,-.5,-5.3),2.0,.7,.3),"laton"); e.pon(e.disco((xx,.2,-5.3),1.3,.7,.3),"osc"); e.tinta(np.maximum(np.maximum(np.abs(x-xx)-.25,np.maximum(-5.3-z,y-1.6)),np.maximum(.4-y,e.d)),"marca")
    for k in range(3): e.pon(e.disco((8.2-k*2.6,-.7,.3),.8,.5,.1),"osc"); e.pon(e.hueso((8.2-k*2.6,-.4,.3),(8.2-k*2.6,1.1,.3+(.5,-.5,.5)[k]),.36),"filo")
    # bobina tumbada y sonda con cable
    e.pon(e.hueso((-9,.3,.6),(-1,.3,.6),.9),"osc")
    for k in range(7): e.pon(e.aro((-8+k*1.0,.3,.6),1.15,.42,X),"cobre")
    for xx in(-9.1,-.9): e.pon(e.disco((xx,.3,.6),1.7,.4,.2,X),"laton")
    e.pon(e.tubo([(10.8,-4,-3),(12.6,-5.2,-4),(12.8,-7,-7),(11.4,-7.6,-10)],[.5]*4),"cable")
    return e,dict(chapa=CHAPA,osc=OSC,laton=LATON,cobre=COBR,vidrio=M((14,40,36),.5,dibujo=lambda x,y,z,g:np.where((y*1.43)%1<.5,.85,1.)+.5*np.clip((x+y-9)/5,0,1)),traza=M((120,255,190),0,luz=True),traza2=M((52,150,112),0,luz=True),marca=M((232,222,196),.1),
      testigo=M((206,58,44),.3),cable=M((26,25,29),.35),piel=PIEL,tecla=M((116,106,88),.2),filo=M((170,176,186),.6,metal=.6),ambar=M((255,172,74),0,luz=True))


if __name__ == "__main__":
    e, paleta = aparato()
    print("%d rectángulos, textura de %d" % e.tallar(paleta).escribir("base/aparato", eje=(0, SUELO, 0)))
