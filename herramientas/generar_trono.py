#!/usr/bin/env python3
"""El Trono del rey, el mueble del botín del asalto del Rey Creeper (ver juego/Trono.java). Las otras tres piezas están en generar_armas.py.

  python3 herramientas/generar_trono.py                escribe el modelo y la textura
  python3 herramientas/generar_trono.py --foto a.png   su foto, sin abrir el juego

Después de cambiarlo: generar_bedrock.py y generar_menu_coleccion.py.
"""
import sys

import numpy as np

from escultor import Escultura, giro
from generar_armas import BOTIN, M, xyz

PALETA = {k: BOTIN[k] for k in "oro morado tnt banda cuero chispa v1 v2 negro ojo".split()} | dict(
    piedra=M((118, 122, 134), .1, dibujo=lambda x, y, z, g: np.where((y % 5 < .5) | ((x + np.floor(y / 5) * 3.5) % 7 < .5), .66, 1.)), piedra2=M((88, 92, 106), .15), diente=M((248, 242, 222), .3))


def trono():
    e=Escultura(((-17,0,-15),(17,47,13)),.5); x,y,z=xyz(e)
    e.pon(e.bloque((0,1.5,-1),(14.5,1.5,12.5),.3),"piedra2"); e.pon(e.bloque((0,6.5,0),(11.5,4,10),.4),"piedra")
    e.pon(e.bloque((0,11,-1),(8.6,1.5,8.6),1.2),"morado")
    for q in(-1,1):
        for w in(-9,): e.pon(e.bola((q*8.4,11.2,w),1.0),"oro")
    e.pon(e.bloque((0,22,8),(10.5,16,2.2),.5),"piedra"); e.pon(e.bloque((0,23,5.9),(7,11,.9),.8),"morado")
    for i in(-1,0,1):
        for j in range(4): e.pon(e.bola((i*4.2+(j%2)*2.1-1.05,15.5+j*4.6,4.9),.65),"oro")
    for q in(-1,1):
        e.pon(e.bloque((q*7.5,23,5.6),(.55,11.6,.9),.2),"oro")
        # brazos: barriles de dinamita
        e.pon(e.hueso((q*12,14,4),(q*12,14,-9.6),2.9),"tnt"); e.tinta(np.maximum(np.abs(np.hypot(x-q*12,y-14)-2.5)-1.4,np.abs(z+2.6)-1.8),"banda")
        for h in(3.6,-9): e.pon(e.disco((q*12,14,h),3.3,.7,.2,giro(x=90)),"oro")
        e.pon(e.bloque((q*12,6.5,-7.5),(1.8,5,1.8),.3),"oro"); e.pon(e.bloque((q*12,6.5,3),(1.8,5,1.8),.3),"oro")
        e.pon(e.tubo([(q*12,14,-12),(q*12.3,15,-13.3),(q*12,16.6,-13.6)],[.6,.5,.45]),"cuero"); e.pon(e.bola((q*12,17.4,-13.6),.95),"chispa")
        e.pon(e.bloque((q*11.5,24,8),(1.7,18,2.7),.3),"piedra2"); e.pon(e.hueso((q*11.5,41,8),(q*11.5,46,8),1.9,.3),"oro"); e.pon(e.bola((q*11.5,42.2,8),2.1),"oro")
    e.pon(e.bloque((0,34.9,5.7),(7.5,.6,.9),.2),"oro")
    # cabeza del rey, sobre el respaldo
    e.pon(e.bloque((0,39.6,6),(5,4.6,3.6),.5),"v1"); f=2.4
    for q in(-1,1): e.pon(e.bloque((q*2.3,40.7,f),(1.25,1.1,.5)),"negro"); e.pon(e.bola((q*2.2,40.5,f-.5),(.6,.6,.35)),"ojo"); e.pon(e.hueso((q*3.9,42.7,f-.1),(q*1,41.8,f-.1),.6,.5),"v2"); e.pon(e.bloque((q*1.5,37.2,f),(.7,1.4,.5)),"negro"); e.pon(e.hueso((q*2.9,35.4,f-.4),(q*2.9,38.2,f-.5),.75,.25),"diente")
    e.pon(e.bloque((0,38.2,f),(1,1.4,.5)),"negro")
    return e


if __name__ == "__main__":
    t = trono().tallar(PALETA)
    if "--foto" in sys.argv:
        t.foto(28, 14, 16).save(sys.argv[sys.argv.index("--foto") + 1])
    else:
        # El eje, a 24 píxeles del suelo, como los trofeos (ver Miniaturas.Figura).
        print("trono", *t.escribir("asalto/trono", (0, 24, 0)))
