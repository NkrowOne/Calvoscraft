#!/usr/bin/env python3
"""Aspectos para armas corrientes: escudo, espada, arco, ballesta, tridente, maza y lanza. Sin habilidad ni luces: se tiene que reconocer el arma.

  python3 herramientas/generar_aspectos.py                          escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_aspectos.py --foto a.png [nombre…]   lámina de prueba, sin abrir el juego
  python3 herramientas/generar_aspectos.py --posturas                solo cómo se sujetan los escudos, sin esculpirlos otra vez

Mismas normas que generar_armas.py: de pie, el mango hacia abajo y la cara hacia z negativa. Después: generar_escaparate.py y generar_bedrock.py. Se venden en juego/Aspectos.java.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import escultor
import generar_armas as G
from escultor import RES, Escultura, giro
from liso import Mixta
from generar_armas import ACERO, ACERO2, CAJA, CARA, CUERO, DADO, M, MAD, MAD2, ORO, ORO2, brazos, cuerda, hoja, mango, usado, xyz

ESCUDO = ((-13, -17, -5), (13, 17, 5))
TABLAS = lambda paso: (lambda x, y, z, g: np.where(np.abs((x / paso) % 1 - .5) > .43, .6, 1.) * np.where((y + .7 * np.sin(x * 3)) % 3.1 < .4, .9, 1.))

def asa(e):
    """La correa de detrás, por donde lo agarra."""
    e.pon(e.tubo([(-3.5, 0, 1), (-2.4, 0, 3.4), (2.4, 0, 3.4), (3.5, 0, 1)], [.6, .75, .75, .6]), "cuero")
def remaches(e, puntos, z, r=.62, m="acero"):
    for x, y in puntos: e.pon(e.bola((x, y, z), (r, r, r * .8)), m)

def rodela():
    """Escudo redondo de tablas, con el centro de hierro."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e)
    e.pon(e.disco((0, 0, 0), 11.6, .9, .2, CARA), "tabla")
    a = np.arctan2(y, x)
    e.tinta(np.maximum(np.where(np.floor(a / (np.pi / 4)) % 2 == 0, -1., 1.), np.maximum(z + .2, e.d)), "azul")
    e.pon(e.aro((0, 0, 0), 11.5, 1.05, CARA), "acero")
    e.pon(e.disco((0, 0, -1), 4.3, .7, .2, CARA), "acero2"); e.pon(e.bola((0, 0, -1.4), (3, 3, 2.5)), "acero")
    remaches(e, [(11.5 * np.cos(k * np.pi / 4 + .39), 11.5 * np.sin(k * np.pi / 4 + .39)) for k in range(8)], -1, .8, "oro")
    remaches(e, [(3.7 * np.cos(k * np.pi / 2), 3.7 * np.sin(k * np.pi / 2)) for k in range(4)], -1.8, .5, "oro")
    asa(e)
    return e, dict(tabla=M((226, 208, 172), .12, dibujo=TABLAS(2.9)), azul=M((44, 88, 150), .15, dibujo=TABLAS(2.9)), acero=ACERO, acero2=ACERO2, oro=ORO, cuero=CUERO)

def cometa():
    """Escudo de caballero, con punta y cuartelado."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e)
    ancho = 10.2 * np.where(y > 2, 1, np.sqrt(np.clip(1 - ((y - 2) / 18.2) ** 2, 0, 1)) ** 1.25)
    curva = (x / 10) ** 2 * 1.7
    canto = np.maximum(np.abs(x) - ancho, y - 14.4 + .012 * x * x)
    e.pon(np.maximum(canto * .8, np.abs(z - curva) - .95), "rojo")
    e.tinta(np.maximum(np.where((x > 0) == (y > 2), -1., 1.), np.maximum(z - curva, e.d)), "crema")
    e.tinta(np.maximum(-1.35 - canto, e.d), "acero")
    e.pon(np.maximum(np.maximum(-1.35 - canto, canto * .8), np.abs(z - curva) - 1.35), "acero")
    e.pon(np.maximum(np.maximum(np.minimum(np.abs(x), np.abs(y - 2)) - .75, canto), np.abs(z - curva + .55) - .95), "oro")
    e.pon(e.bola((0, 2, -1.2), (2.2, 2.2, 1.3)), "oro")
    asa(e)
    return e, dict(rojo=M((168, 38, 46), .2), crema=M((234, 226, 204), .15), acero=ACERO, oro=ORO, cuero=CUERO)

def pavesina():
    """Escudo alto de acero, con remaches."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e)
    curva = (x / 9.4) ** 2 * 2.2
    canto = np.maximum(np.maximum(np.abs(x) - 9.4, np.abs(y) - 15.4), (np.abs(x) + np.abs(y) - 22.6) * .7)
    e.pon(np.maximum(canto, np.abs(z - curva) - .95), "acero")
    e.pon(np.maximum(np.maximum(-1.7 - canto, canto), np.abs(z - curva) - 1.45), "borde")
    e.pon(np.maximum(np.maximum(np.abs(x) - 1.5, canto), np.abs(z - curva + .6) - 1.1), "borde")
    for yy in (-7.5, 7.5): e.pon(np.maximum(np.maximum(np.abs(y - yy) - 1.0, canto), np.abs(z - curva + .3) - 1.1), "borde")
    e.quita(np.maximum(np.maximum(np.abs(np.abs(x) - 4.7) - 2.0, np.abs(y - 11.2) - .45), 0 * z - 1))
    cz = lambda a: (a / 9.4) ** 2 * 2.2 - 1.45
    for sx in (-8.6, 8.6):
        for yy in (-12, -7.5, -2.5, 2.5, 7.5, 12): e.pon(e.bola((sx, yy, cz(sx)), (.65, .65, .6)), "oro")
    e.pon(e.bola((0, 0, -1.6), (2.7, 3.6, 1.7)), "borde"); e.pon(e.bola((0, 0, -2.7), (1.1, 1.7, 1.2)), "oro")
    asa(e)
    return e, dict(acero=M((150, 164, 184), .5, metal=.6, dibujo=lambda x, y, z, g: np.where(np.abs((y / 7.5) % 1 - .5) > .47, .8, 1.)), borde=M((78, 88, 108), .45, metal=.6), oro=ORO, cuero=CUERO)

def broquel():
    """Escudo redondo de bronce, repujado."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e); r = np.hypot(x, y); a = np.arctan2(y, x)
    fondo = np.where(r < 6.9, -.9, -.4)
    e.pon(np.maximum((r - 11.6) * .9, np.abs(z - fondo) - .85), "bronce")
    e.pon(e.aro((0, 0, .9), 11.2, 1.0, CARA), "oro")
    e.pon(np.maximum(np.abs(r - 8.3) - .4, np.abs(z - fondo + .6) - .8), "oro")
    puntas = 3.1 + 3.6 * np.abs(((a / (np.pi / 4)) % 1) - .5) * 2
    e.pon(np.maximum((r - puntas) * .6, np.abs(z - fondo + .6) - .8), "oro")
    e.pon(e.bola((0, 0, -2.2), (2.3, 2.3, 1.5)), "verde")
    asa(e)
    return e, dict(bronce=M((160, 98, 50), .45, metal=.55), oro=M((222, 170, 74), .5, metal=.6), verde=M((44, 116, 98), .5), cuero=CUERO)

def roble():
    """Escudo de tablas de roble, con cantoneras y cruz de hierro."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e)
    canto = np.maximum(np.maximum(np.abs(x) - 9.6, np.abs(y) - 14.6), (np.abs(x) - y * .55 - 14.2) * .87)
    e.pon(np.maximum(canto, np.abs(z) - 1.0), "roble")
    e.pon(np.maximum(np.maximum(np.minimum(np.abs(np.abs(y + 1) - 8.4) - 1.2, -1.1 - canto), canto), np.abs(z + .2) - 1.3), "hierro")
    e.pon(e.disco((0, -1, -1), 4.6, .8, .2, CARA), "hierro"); e.pon(e.bola((0, -1, -1.6), (3, 3, 2)), "acero")
    remaches(e, [(q * 6.4, yy) for q in (-1, 1) for yy in (7.4, -9.4)] + [(0, 7.4), (0, -9.4)], -1.6, .85, "acero")
    asa(e)
    return e, dict(roble=M((150, 98, 52), .15, dibujo=TABLAS(3.84)), hierro=M((74, 80, 94), .4, metal=.5), acero=ACERO, cuero=CUERO)

def adarga():
    """Escudo de cuero en forma de corazón, con borlas."""
    e = Escultura(ESCUDO, DADO); x, y, z = xyz(e)
    f = np.minimum(np.hypot((x - 4.4) / 7.4, (y - .5) / 14.4), np.hypot((x + 4.4) / 7.4, (y - .5) / 14.4)) - 1
    c = f * 7; fondo = (np.abs(x) / 11.8) ** 2 * 1.8
    e.pon(np.maximum(c * .8, np.abs(z - fondo) - .9), "piel")
    e.pon(np.maximum(np.maximum(-1.2 - c, c * .8), np.abs(z - fondo) - 1.3), "oro")
    e.tinta(np.maximum(np.abs(c + 2.9) - .42, np.maximum(z - fondo, e.d)), "oro")
    e.pon(e.disco((0, 1, -.9), 3.2, .6, .2, CARA), "oro"); e.pon(e.bola((0, 1, -1.5), (1.9, 1.9, 1.2)), "piel2")
    for q in (-1, 1):
        e.pon(e.bola((q * 2.6, -5, -.9), (.9, .9, .8)), "oro"); e.pon(e.hueso((q * 2.6, -5.6, -1.4), (q * 2.9, -9, -1.5), .5, 1.15), "borla")
    asa(e)
    return e, dict(piel=M((52, 104, 74), .2), piel2=M((150, 40, 44), .4), oro=ORO, borla=M((206, 54, 58), .1), cuero=CUERO)

def larga():
    """Espada larga de caballero."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(hoja(e, -8, 20.6, 2.1, 1.7, .85, 6), "acero"); e.tinta(np.maximum(np.maximum(np.abs(x) - .5, np.maximum(y - 13, -8 - y)), e.d), "canal")
    e.pon(e.tubo([(-6.6, -7.6, 0), (-3, -8.6, 0), (3, -8.6, 0), (6.6, -7.6, 0)], [.85, .95, .95, .85]), "oro")
    for q in (-1, 1): e.pon(e.bola((q * 6.8, -7.5, 0), (1.15, 1.15, 1.1)), "oro")
    mango(e, -17, -9.4, .9)
    for k in range(3): e.pon(e.aro((0, -11 - k * 2.3, 0), .95, .26), "oro")
    e.pon(e.disco((0, -18.6, 0), 1.9, .95, .3, CARA), "oro"); e.pon(e.bola((0, -18.6, -.9), (.85, .85, .5)), "rojo")
    return e, dict(acero=ACERO, canal=ACERO2, oro=ORO, cuero=M((110, 34, 40), .2, dibujo=CUERO["dibujo"]), rojo=M((190, 34, 46), .6))

def sable():
    """Sable curvo, con guardamano."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    cx = lambda y: -3.0 * ((y + 8) / 28) ** 2 + 1
    e.pon(hoja(e, -9, 20.4, 1.7, 2.1, .8, 6, cx), "acero"); e.tinta(np.maximum(np.maximum(np.abs(x - cx(y) + .9) - .35, np.maximum(y - 14, -7 - y)), e.d), "canal")
    e.pon(e.bloque((.6, -9, 0), (3.6, .7, 1.5), .4), "laton"); e.pon(e.bola((-3.4, -9, 0), (1, 1, 1)), "laton")
    e.pon(e.tubo([(3.8, -9, 0), (5, -12, 0), (4.2, -16, 0), (.8, -18.4, 0)], [.8, .75, .7, .7]), "laton")
    e.pon(e.tubo([(.9, -9.4, 0), (.6, -13, 0), (.5, -18, 0)], [1.0, 1.05, .95]), "cuero"); e.pon(e.bola((.5, -18.6, 0), (1.4, 1.1, 1.3)), "laton")
    e.pon(e.tubo([(-.2, -18.8, 0), (-1.6, -20, 0), (-2, -21, 0)], [.35, .5, .6]), "borla")
    return e, dict(acero=ACERO, canal=ACERO2, laton=ORO, cuero=M((34, 48, 84), .2, dibujo=CUERO["dibujo"]), borla=M((210, 48, 54), .1))

def ancha():
    """Espada corta y ancha, con el pomo de madera."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    t = np.clip((y + 7) / 20, 0, 1)
    w = (3.1 - .75 * np.sin(t * np.pi)) * np.clip((19 - y) / 7.5, 0, 1) ** .7
    e.pon(np.maximum((np.abs(x) / np.maximum(w, .02) + np.abs(z) / 1.05 - 1) * np.minimum(w, 1.05) * .7, np.maximum(-7 - y, y - 19)), "acero")
    e.tinta(np.maximum(np.maximum(np.abs(x) - .4, np.maximum(-7 - y, y - 15)), e.d), "canal")
    e.pon(e.bloque((0, -8, 0), (4.2, 1.3, 1.7), .6), "madera"); e.pon(e.bloque((0, -6.8, 0), (4.0, .4, 1.6), .2), "laton")
    e.pon(e.hueso((0, -16, 0), (0, -9, 0), 1.05), "hueso")
    for k in range(4): e.pon(e.aro((0, -10.3 - k * 1.55, 0), 1.05, .3), "hueso")
    e.pon(e.bola((0, -17.8, 0), (2.4, 2.1, 2)), "madera"); e.pon(e.bola((0, -20, 0), (.8, .5, .8)), "laton")
    return e, dict(acero=ACERO, canal=ACERO2, madera=MAD, laton=ORO, hueso=M((226, 212, 180), .2))

CUERDA = M((238, 232, 216), .1)
def _cuerda(e, x, alto, tension):
    """La cuerda, suelta o tensada con su flecha. Devuelve la escultura con ella puesta."""
    t = x + 8.2 * tension
    if tension:
        e.pon(e.hueso((t, 0, 0), (t - 15, 0, 0), .42), "flecha"); e.pon(e.hueso((t - 14.6, 0, 0), (t - 17.4, 0, 0), 1.05, .1), "punta")
        for s in (-1, 1): e.pon(e.bola((t - 1.4, s * .8, 0), (1.6, .75, .3), giro(z=-s * 20)), "pluma")
    return Mixta(e, lambda l: [cuerda(l, (x, q * alto, 0), (t, 0, 0), CUERDA) for q in (-1, 1)])
FLECHA = dict(flecha=M((206, 168, 92), .1), punta=ACERO, pluma=M((236, 236, 232), .1))

def arco_largo(tension=0.0):
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(4, 20, 0), (.6, 15.4, 0), (-2, 9.6, 0), (-3.2, 3, 0), (-3.3, 0, 0), (-3.2, -3, 0), (-2, -9.6, 0), (.6, -15.4, 0), (4, -20, 0)]
    e.pon(e.tubo(p, [.55, .85, 1.1, 1.3, 1.35, 1.3, 1.1, .85, .55]), "tejo")
    e.tinta(np.maximum(-np.abs(y) + 17.6, e.d), "asta")
    e.pon(e.hueso((-3.3, -3, 0), (-3.3, 3, 0), 1.6), "cuero")
    for yy in (-3.4, 3.4, -10, 10): e.pon(e.aro((-3.2 if abs(yy) < 5 else -1.9, yy, 0), 1.35, .38), "laton")
    e = _cuerda(e, 3.8, 19.6, tension)
    return e, dict(**FLECHA, tejo=M((166, 96, 48), .2, dibujo=MAD["dibujo"]), asta=M((232, 218, 184), .25), cuero=M((52, 84, 60), .2, dibujo=CUERO["dibujo"]), laton=ORO, cuerda=M((238, 232, 216), .1))

def arco_curvo(tension=0.0):
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(-1.2, 19.4, 0), (1.8, 18, 0), (2.6, 15, 0), (0, 11, 0), (-3.6, 7.4, 0), (-4.4, 3.8, 0), (-3, 0, 0)]
    r = [.55, .85, 1, 1.25, 1.45, 1.35, 1.2]
    for s in (1, -1): e.pon(e.tubo([(a, b * s, c) for a, b, c in p], r), "laca")
    e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 9) < .9, -1., 1.), e.d), "oro"); e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 13.4) < .5, -1., 1.), e.d), "oro")
    e.tinta(np.maximum(16.8 - np.abs(y), e.d), "asta")
    e.pon(e.tubo([(-3.9, -3, 0), (-3, 0, 0), (-3.9, 3, 0)], [1.6, 1.5, 1.6]), "cuero");
    e = _cuerda(e, 2.3, 17, tension)
    return e, dict(**FLECHA, laca=M((126, 28, 34), .5), oro=ORO, asta=M((54, 40, 38), .3), cuero=M((44, 34, 36), .2, dibujo=CUERO["dibujo"]), cuerda=M((238, 232, 216), .1))

def ballesta_caza(tension=0.0, cargada=False):
    e = Escultura(((-14, -17, -5), (14, 17, 5)), DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, -2, 0), (1.5, 12.5, 1.3), .4), "madera"); e.pon(e.bloque((0, -13.4, .6), (2, 3.2, 1.7), .8), "madera")
    e.pon(e.bloque((0, -1, -1.3), (.75, 10.6, .4), .1), "laton"); e.pon(e.bloque((0, -3.6, 2.2), (.45, 1.6, 1.2), .3), "acero")
    for yy in (-9.6, 5.4): e.pon(e.bloque((0, yy, 0), (1.9, .8, 1.7), .3), "acero")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 1.4, 7.2, 0), (0, 10, -1.4), (-q * 1.4, 12, 0)], [.45] * 3), "cuerda")
    e.pon(e.aro((0, 13.6, 0), 2.2, .5, CARA), "acero")
    if cargada:
        e.pon(e.hueso((0, -4, -2), (0, 11, -2), .5), "flecha"); e.pon(e.hueso((0, 11, -2), (0, 14.4, -2), 1.05, .1), "punta")
        for s in (-1, 1): e.pon(e.bola((s * .8, -3, -2), (.7, 1.8, .35)), "pluma")
    baja = 2.6 * tension
    return Mixta(e, lambda l: brazos(l, lambda q: [(0, 9, 0), (q * 5, 10 - baja * .3, 0), (q * 9.4, 8 - baja, 0), (q * (12 - .8 * tension), 4.4 - baja * 1.6, 0)], [1.35, 1.15, .95, .6], ACERO2, ORO, CUERDA, (0, 4.4 - 9 * tension if tension else 3.6, -1.5))), dict(**FLECHA, madera=M((84, 50, 32), .2, dibujo=MAD["dibujo"]), acero=ACERO2, laton=ORO, cuerda=M((236, 230, 214), .1))

def tridente():
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.5, 0), (0, 7, 0), .85), "asta")
    e.tinta(np.maximum(np.where((y + x * .8) % 1.6 < .5, -1., 1.), np.maximum(np.abs(y + 6) - 4, e.d)), "cuero"); e.tinta(np.maximum(np.abs(y + 6) - 4, np.maximum(-e.d - 9, e.d)), "cuero")
    for yy in (-10.4, -1.6): e.pon(e.aro((0, yy, 0), .95, .42), "bronce")
    e.pon(e.bola((0, 7, 0), (1.9, 1.7, 1.6)), "bronce")
    for q in (-1, 0, 1):
        e.pon(e.tubo([(0, 7, 0), (q * 4.2, 8.4, 0), (q * 5, 11.6, 0), (q * 4.6, 17.4 + 2.2 * (q == 0), 0)], [1, 1, .85, .5]), "bronce", .2)
        c, t = q * 4.6, 17.4 + 2.2 * (q == 0)
        for s in (-1, 1): e.pon(e.tubo([(c, t + .6, 0), (c + s * 1.7, t - 2.4, 0)], [.45, .3]), "bronce")
    e.pon(e.tubo([(0, -20, 0), (0, -21, 0)], [.9, .4]), "bronce")
    return e, dict(asta=MAD, cuero=M((36, 78, 92), .2), bronce=M((190, 126, 62), .5, metal=.6))

def maza_bridas():
    e = Escultura(((-11, -21, -9), (11, 21, 9)), DADO); x, y, z = xyz(e); r = np.hypot(x, z); a = np.arctan2(x, -z)
    e.pon(e.hueso((0, -20, 0), (0, 6, 0), .95), "madera"); e.pon(e.hueso((0, -18, 0), (0, -11, 0), 1.2), "cuero")
    for yy in (-18.4, -10.6, 2): e.pon(e.aro((0, yy, 0), 1.15, .45), "oro")
    e.pon(e.hueso((0, 4, 0), (0, 16.5, 0), 2.3), "acero")
    w = np.where(y > 11, 6.8 - np.clip(y - 11, 0, 9) * .85, 6.8 - np.clip(11 - y, 0, 9) * .55)
    for k in range(4):
        b = k * np.pi / 4; e.pon(np.maximum(np.maximum(np.abs(x * np.cos(b) - z * np.sin(b)) - .7, r - w), np.abs(y - 10.4) - 6.6), "acero")
    e.tinta(np.maximum(w - .9 - r, np.maximum(3.6 - r, e.d)), "filo")
    e.pon(e.bola((0, 18.2, 0), (1.5, 1.9, 1.5)), "oro"); e.pon(e.bola((0, -20, 0), (1.6, 1.2, 1.6)), "oro")
    return e, dict(madera=MAD2, cuero=CUERO, acero=ACERO2, filo=ACERO, oro=ORO)

def lanza():
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.5, 0), (0, 10, 0), .8), "madera")
    w = np.where(y > 13, 2.7 * np.clip((20.6 - y) / 7.6, 0, 1), 2.7 * np.clip((y - 9) / 4, 0, 1))
    e.pon(np.maximum((np.abs(x) / np.maximum(w, .02) + np.abs(z) / .9 - 1) * np.minimum(w, .9) * .7, np.maximum(9 - y, y - 20.6)), "acero")
    e.tinta(np.maximum(np.abs(x) - .3, np.maximum(np.maximum(9 - y, y - 18), e.d)), "canal"); e.pon(e.hueso((0, 7, 0), (0, 10, 0), 1.25), "oro")
    onda = .8 * np.sin(x * .9)
    largo = np.clip((x - .4) / 8.4, 0, 1)
    e.pon(np.maximum(np.maximum(np.abs(z - onda * largo) - .45, np.abs(y - 3.6 + largo * .6) - 3 * (1 - largo * .55)), np.maximum(.4 - x, x - 8.8)), "tela")
    e.tinta(np.maximum(np.abs(y - 3.6 + largo * .6) - .8 * (1 - largo * .5), np.maximum(1.1 - x, e.d)), "crema")
    e.pon(e.hueso((0, -10, 0), (0, -3, 0), 1.05), "cuero"); e.pon(e.tubo([(0, -20, 0), (0, -21, 0)], [.95, .4]), "oro")
    return e, dict(madera=MAD, acero=ACERO, canal=ACERO2, oro=ORO, tela=M((40, 78, 148), .1), crema=M((236, 226, 200), .1), cuero=CUERO)

# --- Escudos con cara: personajes inventados para el servidor
def _ojo(e, x, y, z, r, iris, mira=(0, 0)):
    e.pon(e.bola((x, y, z), (r, r * 1.15, .9)), "blanco"); e.pon(e.bola((x + mira[0], y + mira[1], z - .65), (r * .5, r * .6, .6)), iris)

# --- Escudos con media cabeza que sale hacia delante. Se reconocen por la silueta: dragón, lobo, tiburón, calavera pirata y samurái.
BUSTO = ((-14, -18.4, -14.8), (14, 18.4, 4.4)); FINO = .4
def frente(centro, radios):
    """A qué profundidad queda la cara en cada punto de una cabeza ovalada."""
    return lambda x, y: centro[2] - radios[2] * np.sqrt(np.clip(1 - ((x - centro[0]) / radios[0]) ** 2 - ((y - centro[1]) / radios[1]) ** 2, 0, 1))
HIERRO = M((74, 78, 88), .45, metal=.55, dibujo=usado(), patina=(58, 40, 30)); HIERRO2 = M((40, 42, 50), .35, metal=.5, dibujo=usado(.8)); FILO = M((172, 178, 186), .6, metal=.6, dibujo=usado(.6))
NEGRO = M((14, 13, 17), .05); HUESO = M((206, 194, 164), .15, dibujo=usado(.9), patina=(84, 62, 42))

def cabeza_menor(e, k=.87, y0=0.0):
    """Lo que se talle desde aquí sale a esa escala, hasta termina()."""
    e.entero, e.fondo = e.p, (e.d.copy(), e.m.copy()); e.p = ((e.p - np.array((0, y0, 0))) / k + np.array((0, y0, 0))).astype(np.float32)
    return xyz(e)
def termina(e):
    """Vuelve a la escala normal y deja la parte de atrás del escudo como estaba, sin que asome la cabeza."""
    e.p = e.entero; detras = e.p[..., 2] > .4
    e.d[detras], e.m[detras] = e.fondo[0][detras], e.fondo[1][detras]
def anillo(e, d, z0, m, ancho=.35):
    """Un filete en relieve que sigue la línea d = 0 del fondo."""
    e.pon(np.maximum(np.abs(d) - ancho, np.abs(e.p[..., 2] - z0) - .5), m)

def placa(e, canto, grueso, borde, fondo, aro, curva=0.0):
    """El escudo de detrás: fondo, borde grueso y filo."""
    z = e.p[..., 2]
    e.pon(np.maximum(canto, np.abs(z - curva) - grueso), fondo)
    e.pon(np.maximum(np.maximum(canto, -borde - canto), np.abs(z - curva) - grueso - .7), aro)
def picudo(x, y, ancho, alto, punta):
    """Contorno de escudo de caballero."""
    a = ancho * np.where(y > 0, 1, np.clip(1 - np.abs(np.minimum(y, 0) / punta), 0, 1) ** .55)
    return np.maximum((np.abs(x) - a) * .85, y - alto + .035 * x * x)

def dragon():
    """Dragón rojo con las fauces encendidas."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e)
    placa(e, picudo(x, y, 11.6, 11.5, 17.6), .9, 1.5, "escama", "hierro")
    # Filete dorado, nervios de ala y un rubí en la punta.
    borde = picudo(x, y, 11.6, 11.5, 17.6); anillo(e, borde + 2.9, -.9, "hierro", .28)
    for q in (-1, 1):
        for a, b in ((-9.2, 5), (-3, 9.4), (4.6, 9.6)): e.pon(np.maximum(e.hueso((q * 1.2, -13.4, -.9), (q * b, a + 1.6, -.9), .5, .3), borde + 3), "hierro")
    e.pon(e.bola((0, -13.6, -1.1), (1.25, 1.6, 1)), "hierro"); e.pon(e.bola((0, -13.6, -1.7), (.75, 1.05, .8)), "rubi")
    grieta = np.minimum(np.abs(x - 3.6 * np.sin(y * .5) - 1.2 * np.sin(y * 1.3)), np.abs(y + 9 - .7 * np.abs(x) + np.sin(x * 1.2))) - .22
    e.tinta(np.maximum(np.maximum(grieta, 1.4 + picudo(x, y, 11.6, 11.5, 17.6)), np.maximum(np.abs(z + .9) - .5, e.d)), "brasa")
    x, y, z = cabeza_menor(e)
    for q in (-1, 1):
        # Cuernos largos hacia atrás y arriba, con otros menores en la mejilla.
        e.pon(e.tubo([(q * 3.4, 6, -5), (q * 7, 9.4, -5.6), (q * 10, 13.2, -4.4), (q * 10.6, 17.6, -2)], [2.0, 1.6, 1.0, .2]), "cuerno")
        for a, b, g in (((6, 2.4, -3.4), (12.2, 4.6, -3), 1.3), ((6, -.6, -3.6), (11.8, -1.4, -4), 1.15), ((5, -3.6, -3.6), (9.8, -6.8, -4.6), 1.0)): e.pon(e.hueso((q * a[0], *a[1:]), (q * b[0], *b[1:]), g, .15), "cuerno")
    e.pon(e.bola((0, 3, -3), (6.6, 5.8, 5.4)), "piel"); e.pon(e.bloque((0, 4.6, -6.4), (4.4, 2.6, 2.4), 1.2, giro(x=-34)), "piel", 1.4)
    # Mandíbula, con la garganta encendida.
    e.pon(e.hueso((0, -5, -2), (0, -8.8, -8.4), 3.7, 1.9), "piel")
    e.pon(e.bloque((0, -4.4, -5), (3.4, 2.4, 3), .6), "brasa")
    # Hocico: baja hacia delante.
    e.pon(np.maximum(e.hueso((0, 1.6, -6), (0, -2.4, -11.4), 4.2, 2.8), e.bloque((0, -.6, -8.6), (4.2, 2.7, 7), .8, giro(x=-36))), "piel", 1.0)
    for y0, z0, k in ((6.4, -8.4, 1.1), (3.7, -9.8, 1.0), (1.4, -11.2, .85)): e.pon(e.hueso((0, y0, z0), (0, y0 + 1.7, z0 - .7), k, .2), "cuerno")
    for q in (-1, 1):
        e.pon(e.bola((q * 1.7, -1.1, -13.0), (1.2, .9, 1.1)), "piel", .5); e.quita(e.bola((q * 1.7, -1.2, -14), (.6, .5, .9)))
        e.quita(e.bola((q * 4.3, 3.4, -8), (1.9, 1.05, 1.5), giro(z=q * 24))); e.pon(e.bola((q * 4.1, 3.3, -7.3), (1.7, .95, 1.5), giro(z=q * 24)), "mirada"); e.pon(e.bola((q * 3.9, 3.2, -8.5), (.36, .9, .5)), "negro")
        e.pon(e.hueso((q * 1.9, 3.7, -9.6), (q * 6.8, 6.8, -6.4), 1.0, .9), "piel2"); e.pon(e.hueso((q * 6.4, 6.2, -6.4), (q * 9, 8, -5), .9, .15), "cuerno")
        e.pon(e.hueso((q * 5.6, .2, -6.6), (q * 3.4, -3, -10.6), .8, .6), "piel2")
        for a, b, h in ((2.5, -11.6, 3.2), (3.4, -9.4, 1.9), (3.8, -7.2, 1.7)): e.pon(e.hueso((q * a, -3.6, b), (q * a * .95, -3.6 - h, b - .2), .72, .12), "hueso")
        for a, b, h in ((1.7, -8.8, 2.4), (2.7, -6.8, 1.5)): e.pon(e.hueso((q * a, -7.6, b), (q * a * 1.05, -7.6 + h, b - .3), .6, .12), "hueso")
    termina(e)
    asa(e)
    esc = lambda x, y, z, g: np.where(np.hypot((x + 1.1 * (np.floor(y / 1.5) % 2)) % 2.2 - 1.1, y % 1.5 - 1.3) > 1.15, .62, 1.12)
    return e, dict(escama=M((58, 20, 34), .4, metal=.3, dibujo=esc), hierro=ORO, rubi=M((255, 60, 70), .7), piel=M((196, 34, 38), .5, fino=14, dibujo=esc), mirada=M((180, 255, 90), 0, luz=True), piel2=M((112, 16, 34), .5, fino=14), cuerno=M((226, 178, 92), .4, dibujo=lambda x, y, z, g: np.where((y * 1.1 + np.abs(x) * .6) % 1.6 < .4, .66, 1.)), brasa=M((255, 150, 30), 0, luz=True, dibujo=lambda x, y, z, g: .8 + .28 * np.sin(x * 1.3 + 2 * np.sin(y * .9))), hueso=HUESO, negro=NEGRO, cuero=CUERO)

def lobo():
    """Lobo de tormenta: placas de hierro y rayos grabados."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + .6)
    placa(e, r - 12.8, .9, 1.7, "hierro2", "hierro")
    remaches(e, [(11.95 * np.cos(k * np.pi / 6 + .26), 11.95 * np.sin(k * np.pi / 6 + .26) - .6) for k in range(12)], -1.7, .55, "filo")
    # Rayos grabados en el escudo.
    rayo = 0 * x + 9
    for k in range(6):
        a = k * np.pi / 3 + .52; u = x * np.cos(a) + (y + .6) * np.sin(a); v = -x * np.sin(a) + (y + .6) * np.cos(a)
        rayo = np.minimum(rayo, np.maximum(np.abs(v - 1.0 * (np.abs((u / 2.6) % 2 - 1) - .5)) - .3, np.maximum(6 - u, u - 10.6)))
    e.tinta(np.maximum(rayo, np.maximum(z, e.d)), "rayo")
    # Aro interior y muescas de runas en el borde.
    anillo(e, r - 10.3, -.9, "filo", .25)
    a = np.arctan2(y + .6, x); e.tinta(np.maximum(np.maximum(np.abs(r - 11.95) - .5, np.abs(((a / (np.pi / 6)) - .02) % 1 - .5) * 6.2 - .32), np.maximum(z + 1.2, e.d)), "rayo")
    x, y, z = cabeza_menor(e, y0=-.6)
    # Melena: láminas de hierro en tres filas.
    for n, (r0, r1, z0, g) in enumerate(((5, 11.4, -1.6, 1.7), (4.4, 9.8, -3.4, 1.6), (3.8, 8, -5, 1.4))):
        for k in range(13):
            a = np.radians(-218 + 256 * (k + .5 * (n % 2)) / 12.5)
            if a > np.radians(42): continue
            c, s = np.cos(a), np.sin(a); e.pon(e.hueso((r0 * c, r0 * s, z0), (r1 * c, r1 * s * 1.08, z0 + 1.2), g, .15), ("hierro", "pelo", "hierro")[n])
    e.pon(e.bola((0, 2, -4.6), (5.9, 5.3, 4.8)), "pelo")
    for q in (-1, 1):
        # Orejas
        e.pon(np.maximum(e.hueso((q * 4.2, 5, -4), (q * 6.8, 14.6, -3.4), 3.6, .2), np.abs(z + 3.8) - 1.5), "pelo"); e.tinta(np.maximum(e.hueso((q * 4.5, 6.4, -5.3), (q * 6.4, 12.4, -5.3), 2, .2), np.maximum(e.d, z + 4.6)), "negro")
        e.pon(e.bola((q * 4, -1.2, -6), (2.6, 2.3, 2.8)), "pelo", .8)
    # Hocico, estrecho y largo.
    e.pon(e.hueso((0, .6, -7), (0, -2, -12), 2.7, 1.75), "pelo", 1.2)
    e.pon(e.bloque((0, 1.9, -9.8), (1.0, .55, 3.7), .3, giro(x=-26)), "hierro")
    e.pon(e.bola((0, -1.2, -13.2), (1.35, .95, .9)), "negro")
    e.quita(np.maximum(np.maximum(np.abs(y + 4.1 + .12 * (z + 12)) - 1.05, np.abs(x) - 3.2), z + 6.2)); e.pon(e.bloque((0, -4, -7), (2.2, 1.4, 2.4), .4), "lengua")
    e.pon(e.hueso((0, -5.8, -5.4), (0, -6.4, -10.4), 1.95, 1.25), "pelo", .4)
    for q in (-1, 1):
        e.pon(e.hueso((q * .7, 2.7, -9.4), (q * 5.2, 5.2, -7.4), 1.05, .9), "hierro")
        e.quita(e.bola((q * 2.9, 2.3, -9.4), (1.6, .75, 1.5), giro(z=q * 26))); e.pon(e.bola((q * 2.9, 2.3, -8.4), (1.45, .6, .9), giro(z=q * 26)), "rayo")
        for a, b, h in ((1.3, -12.1, 2.6), (2.1, -9.6, 1.5)): e.pon(e.hueso((q * a, -2.7, b), (q * a, -2.7 - h, b), .62, .1), "hueso")
        e.pon(e.hueso((q * .75, -5.6, -10.8), (q * .8, -4.2, -11), .42, .1), "hueso")
    termina(e)
    asa(e)
    pelo = lambda x, y, z, g: np.where((np.arctan2(y - 1, x) * 9 + .5 * np.sin(z * 2)) % 1 < .3, .7, 1.05) * usado(.6)(x, y, z, g)
    return e, dict(hierro=M((62, 74, 104), .45, metal=.4, dibujo=usado()), hierro2=M((30, 38, 66), .35, metal=.4), filo=FILO, pelo=M((88, 116, 168), .4, metal=.2, dibujo=pelo), lengua=M((168, 40, 60), .2), rayo=M((96, 224, 255), 0, luz=True), hueso=HUESO, negro=NEGRO, cuero=CUERO)

def creeper():
    """Un creeper que revienta el escudo al sacar la cabeza: verde liso y con la forma del de Minecraft."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e)
    canto = np.maximum(np.abs(x) - 9.4, np.abs(y) - 15.6)
    e.pon(np.maximum(canto, np.abs(z) - .8), "verde"); e.pon(np.maximum(np.maximum(canto, -1.5 - canto), np.abs(z) - 1.5), "borde")
    anillo(e, canto + 2.1, -.9, "sombra", .4)
    remaches(e, [(q * 8.6, p) for q in (-1, 1) for p in (-14.8, 14.8)], -1.6, .85, "plata")
    # El boquete: picos hacia fuera, grietas y astillas levantadas.
    a = np.arctan2(y, x); r = np.hypot(x, y); pico = np.abs((a * 11 / (2 * np.pi) + .2) % 1 - .5) * 2
    e.tinta(np.maximum(r - 7.2 - 3.0 * pico ** 1.6, np.maximum(z, np.maximum(canto + 1.6, e.d))), "hueco")
    for g, l in ((62, 14.6), (104, 14), (81, 11.6), (-70, 14.6), (-112, 13.6), (-92, 12)):
        c, s = np.cos(np.radians(g)), np.sin(np.radians(g)); t = x * c + y * s; u = -x * s + y * c
        e.tinta(np.maximum(np.maximum(np.abs(u - .55 * np.sin(t * 1.7 + g)) - .62 * np.clip((l + 1 - t) / 5, 0, 1), np.maximum(6 - t, t - l)), np.maximum(np.maximum(z, canto + 1.6), e.d)), "hueco")
    for g, l in ((56, 3.0), (80, 4.6), (108, 3.4), (128, 2.4), (-54, 2.4), (-74, 3.6), (-101, 4.6), (-126, 2.8)):
        c, s = np.cos(np.radians(g)), np.sin(np.radians(g)); b = 7.4 / max(abs(c), abs(s))
        e.pon(np.maximum(e.hueso((c * b, s * b, -.4), (c * (b + l), s * (b + l), -3.4), 1.5, .05), np.abs((z + .4) + 3 / l * (x * c + y * s - b)) - .7), "astilla")
    # La cabeza, limpia: un dado con cuatro manchas y la cara hundida. Solo asoma medio dado; el resto queda dentro del escudo.
    g = giro(); q = lambda *p: tuple(g @ np.array(p, float) + (0, 0, -.2))
    e.pon(e.bloque(q(0, 0, 0), (5.8, 5.8, 5.8), .4, g), "piel")
    cara = lambda px, py, ancho, alto, m, hondo=1.2: (e.quita(e.bloque(q(px, py, -5.7), (ancho, alto, hondo), 0, g)), e.tinta(np.maximum(e.bloque(q(px, py, -5.7), (ancho + .45, alto + .45, hondo + .45), 0, g), np.maximum(e.d, e.bloque(q(px, py, -5.7), (ancho + .02, alto + .02, hondo + .6), 0, g))), m))
    for px, py, m in ((-4.3, 4.3, "clara"), (1.4, 4.3, "honda"), (4.3, -1.4, "clara"), (-4.3, -4.3, "honda")):
        e.tinta(np.maximum(e.bloque(q(px, py, -5.7), (1.4, 1.4, .9), 0, g), e.d), m)
    for px, py, u, v, w in ((-5.7, 2.9, 1.4, 1.4, 2.9), (5.7, 1.4, 1.4, 1.4, -1), (-5.7, -2.9, 1.4, 1.4, -1.2), (5.7, -4.3, 1.4, 1.4, 2.6)):
        e.tinta(np.maximum(e.bloque(q(px, py, w), (.9, u, v), 0, g), e.d), "honda" if w > 0 else "clara")
    for px, pz in ((-2.8, -2.8), (2.9, 1.4)): e.tinta(np.maximum(e.bloque(q(px, 5.7, pz), (1.4, .9, 1.4), 0, g), e.d), "clara")
    for p in ((-2.85, 1.5, 1.42, 1.42), (2.85, 1.5, 1.42, 1.42), (0, -1.4, 1.42, 1.5), (0, -2.8, 2.85, 1.45), (-2.13, -4.0, .72, 1.0), (2.13, -4.0, .72, 1.0)): cara(*p, "negro")
    # La mecha ya está encendida: brilla por dentro.
    e.tinta(np.maximum(e.bloque(q(0, -3.7, -4.6), (1.3, .35, .9), 0, g), e.d), "brasa")
    for px in (-2.85, 2.85): e.tinta(np.maximum(e.bloque(q(px * .93, 1.0, -4.6), (.6, .4, .9), 0, g), e.d), "brasa")
    detras = z > .4; limpio = Escultura(BUSTO, FINO); limpio.pon(np.maximum(canto, np.abs(z) - .8), "verde"); e.d[detras] = np.maximum(canto, np.abs(z) - .8)[detras]; e.m[detras] = e.materiales.index("verde")
    e.pon(np.maximum(np.maximum(np.maximum(canto, -1.5 - canto), np.abs(z) - 1.5), .4 - z), "borde")
    asa(e)
    return e, dict(verde=M((112, 190, 30), .1), borde=M((112, 116, 126), .45, metal=.4), sombra=M((78, 142, 22), .1), plata=M((196, 202, 212), .5, metal=.5), hueco=M((26, 34, 20), 0), astilla=M((104, 164, 44), .4, metal=.3), piel=M((92, 196, 74), .1), clara=M((150, 226, 124), .1), honda=M((58, 148, 52), .1), negro=M((16, 22, 16), 0), brasa=M((255, 150, 40), 0, luz=True), cuero=CUERO)

def tiburon():
    """Tiburón que atraviesa el escudo con la boca abierta."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + 1)
    placa(e, r - 12.8, .9, 1.8, "mar", "madera")
    remaches(e, [(11.9 * np.cos(k * np.pi / 4 + .39), 11.9 * np.sin(k * np.pi / 4 + .39) - 1) for k in range(8)], -1.7, .8, "oro")
    # Cuerda en el borde y olas en relieve.
    a = np.arctan2(y + 1, x); e.pon(np.hypot(r - 10.6, z + 1.1) - .55, "cuerda"); e.tinta(np.maximum(np.hypot(r - 10.6, z + 1.1) - .7, np.maximum(((a * 13 / np.pi + (r - 10.6) * .5) % 1) - .36, e.d)), "madera")
    for yy, fase in ((-8.4, 0), (-5, 1.6), (6.6, .8)): e.pon(np.maximum(np.maximum(np.abs(y - yy - .8 * np.abs(np.sin((x + fase) * .75))) - .42, r - 10), np.abs(z + 1) - .6), "espuma")
    x, y, z = cabeza_menor(e, y0=-1.0)
    # Espuma alrededor del cuerpo.
    for k in range(15):
        a = k * np.pi * 2 / 15; e.pon(e.bola((8.6 * np.cos(a), 8.3 * np.sin(a) - .6, -1.2), (1.9 + .5 * np.sin(k * 5), 1.8, 1.3)), "espuma")
    e.pon(np.maximum(np.maximum(e.hueso((0, 5, -2.5), (0, 18, .6), 6, .8), np.abs(x) - 1.3), z - 1), "lomo")
    for q in (-1, 1): e.pon(np.maximum(e.hueso((q * 6, -3, -3), (q * 13.4, -9.4, -3.4), 3, .3), np.abs(y + 3 + (np.abs(x) - 6) * .86) - 2.3), "lomo")
    e.pon(e.bola((0, 0, -3), (8, 8, 7)), "lomo"); e.pon(e.hueso((0, 3.4, -5), (0, 3.4, -12.4), 5.4, 1.7), "lomo", 2.4)
    e.pon(e.bola((0, -5, -5), (6.4, 4.4, 5.8)), "lomo", 1.6)
    e.tinta(np.where(e.m == e.materiales.index("lomo"), np.maximum(y + .6 - .1 * (z + 12) + .3 * np.maximum(np.abs(x) - 3, 0), e.d), 9), "panza")
    # Boca en media luna.
    boca = e.bola((0, -2.7, -10.4), (5.6, 3.5, 6.2)); e.quita(boca); e.tinta(np.maximum(e.bola((0, -2.7, -10.4), (6.1, 4, 6.7)), np.maximum(e.d, 0 * z - 9)), "boca")
    e.tinta(np.maximum(e.bola((0, -2.9, -8.6), (3.6, 2.4, 6)), e.d), "garganta")
    for q in (-1, 1):
        for a in (9, 30, 52, 72):
            c, s = np.cos(np.radians(a)), np.sin(np.radians(a))
            p = (q * 4.9 * s, -.1 - 1.5 * s * s, -10.2 + 0 * c - 1.0 * c + 2.4 * s); e.pon(e.hueso(p, (p[0] * .96, p[1] - 2.5, p[2] - .2), .85, .1), "diente")
            p = (q * 4.7 * s, -5.6 + 1.3 * s * s, -9.6 - .8 * c + 2.4 * s); e.pon(e.hueso(p, (p[0] * .96, p[1] + 2.1, p[2] - .2), .75, .1), "diente")
        e.pon(e.bola((q * 4.6, 4.6, -7.4), (.95, 1.25, 1.35)), "negro"); e.pon(e.bola((q * 5.2, 5.1, -8.1), (.35, .35, .35)), "diente")
        e.pon(e.hueso((q * 2.6, 6.8, -8), (q * 5.8, 5.9, -5.8), .8, .6), "lomo", .5)
        e.quita(e.bola((q * 1.3, 4.0, -13.8), (.45, .35, .9)))
        for k in range(3): e.tinta(np.maximum(e.hueso((q * 8, 2.4 - k * .3, -4.8 + 1.4 * k), (q * 7.4, -3, -4.8 + 1.4 * k), .28), e.d - .2), "negro")
    e.pon(e.tubo([(-3, 8.2, -6.6), (-4.6, 5.6, -8), (-5.4, 2.8, -8)], [.2, .32, .2]), "panza")
    termina(e)
    asa(e)
    agua = lambda x, y, z, g: np.where((y + .8 * np.sin(x * 1.1)) % 3 < .6, 1.5, 1.)
    return e, dict(mar=M((18, 78, 142), .3, dibujo=agua), madera=MAD, cuerda=M((214, 184, 126), .1), oro=ORO, espuma=M((226, 244, 250), .1), lomo=M((52, 122, 172), .35, dibujo=usado(.5)), panza=M((226, 234, 236), .2), boca=M((206, 58, 76), .3), garganta=M((74, 12, 34), .1), diente=M((255, 252, 240), .3), negro=NEGRO, cuero=CUERO)

def pirata():
    """Calavera con tricornio y parche, sobre dos sables cruzados."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + 1.6)
    placa(e, r - 12, .9, 1.7, "tabla", "oro")
    # Rosa de los vientos y clavos.
    anillo(e, r - 9.6, -.9, "oro", .25)
    for k in range(8):
        c, s = np.cos(k * np.pi / 4), np.sin(k * np.pi / 4); e.pon(e.hueso((4 * c, 4 * s - 1.6, -.7), ((9.4 - 1.6 * (k % 2)) * c, (9.4 - 1.6 * (k % 2)) * s - 1.6, -.8), 1.15, .15), "oro" if k % 2 == 0 else "diente")
    remaches(e, [(11.1 * np.cos(k * np.pi / 6 + .26), 11.1 * np.sin(k * np.pi / 6 + .26) - 1.6) for k in range(12)], -1.8, .5, "diente")
    for q in (-1, 1):
        # Sables cruzados por detrás de la cabeza.
        e.pon(np.maximum(e.tubo([(-q * 8, -11, -2.4), (q * 3, -1, -2.4), (q * 9.4, 8, -2.4), (q * 12, 14.6, -2.4)], [1.35, 1.35, 1.25, .2]), np.abs(z + 2.3) - .7), "filo")
        e.pon(e.hueso((-q * 8.4, -11.6, -2.6), (-q * 10.6, -14.2, -2.6), .95), "cuero"); e.pon(e.bola((-q * 11, -14.6, -2.6), 1.35), "oro"); e.pon(e.hueso((-q * 10, -9.8, -2.6), (-q * 6.6, -12.6, -2.6), .85), "oro")
    x, y, z = cabeza_menor(e, y0=-1.6)
    # Cráneo
    e.pon(e.bola((0, 1.4, -4.4), (6.6, 6.6, 6.2)), "hueso"); e.pon(e.bloque((0, -4, -6.4), (3.5, 2.7, 3.2), 1.2), "hueso", 1.4)
    for q in (-1, 1): e.pon(e.hueso((q * 2.8, -1.9, -9.6), (q * 5.8, -.5, -6.4), 1.25, 1), "hueso", .7)
    e.pon(e.hueso((-3.8, 2.8, -9.4), (3.8, 2.8, -9.4), 1), "hueso", .8)
    def hondo(d, m): e.quita(d); e.tinta(np.maximum(d - .45, e.d), m)
    hondo(e.bola((-2.7, .5, -10.2), (1.9, 1.75, 2.8), giro(z=-12)), "negro"); e.pon(e.bola((-2.6, .4, -8), (.75, .75, .6)), "brillo")
    hondo(np.maximum(np.maximum(np.abs(x) * 1.5 + (y + 1.4) * .8 - .5, -(y + 3.1)), z + 8), "negro")
    # Parche y su correa.
    e.pon(np.maximum(np.maximum(np.abs(y - 2.2 + .5 * (x - 2.6)) - .55, e.bola((0, 1.4, -4.4), (7, 7, 6.6))), np.maximum(z + 4, -9 - x)), "parche")
    e.pon(e.bola((2.8, .5, -9.6), (2.4, 2.3, 1.1)), "parche")
    # Dientes, uno de oro, y mandíbula.
    e.quita(np.maximum(np.maximum(np.abs(y + 5.5) - 1.45, np.abs(x) - 3), z + 7.4)); e.tinta(np.maximum(np.maximum(np.maximum(np.abs(y + 5.5) - 1.8, np.abs(x) - 3.2), z + 6.8), e.d), "negro")
    for k in range(5):
        xx = (k - 2) * 1.32; zz = -8.3 + .18 * xx * xx
        e.pon(e.bloque((xx, -4.75, zz), (.55, .85, .7), .25), "oro" if k == 3 else "diente"); e.pon(e.bloque((xx, -6.55, zz + .1), (.55, .75, .7), .25), "diente")
    e.pon(e.bloque((0, -8.2, -6.4), (3, 1.2, 2.7), .9), "hueso")
    # Tricornio: copa y tres alas levantadas con galón dorado.
    e.pon(np.maximum(e.bola((0, 6.4, -4), (6, 6.4, 5.8)), 5.2 - y), "sombrero")
    ala = 0 * x + 99
    for (ax, az), (bx, bz) in (((0, -12.6), (11.6, -1.6)), ((-11.6, -1.6), (0, -12.6))):
        u = np.array((bx - ax, bz - az)); L = np.hypot(*u); u = u / L; n = np.array((u[1], -u[0])); n = n if n @ np.array((0, -1)) > 0 else -n
        a = (x - ax) * u[0] + (z - az) * u[1]; b = (x - ax) * n[0] + (z - az) * n[1]; h = 5.4 + 4.6 * np.sin(np.pi * np.clip(a / L, 0, 1)) ** .7
        ala = np.minimum(ala, np.maximum(np.maximum(np.abs(b + .35 - .12 * (y - 5)) - .62, np.maximum(-a - .3, a - L - .3)), np.maximum(y - h, 4 - y)))
    e.pon(ala, "sombrero")
    galon = np.maximum(ala - .3, 0 * z - 9)
    for (ax, az), (bx, bz) in (((0, -12.6), (11.6, -1.6)), ((-11.6, -1.6), (0, -12.6))):
        u = np.array((bx - ax, bz - az)); L = np.hypot(*u); a = ((x - ax) * u[0] + (z - az) * u[1]) / L; h = 5.4 + 4.6 * np.sin(np.pi * np.clip(a / L, 0, 1)) ** .7
        e.tinta(np.maximum(np.maximum(ala, np.maximum(h - 1.1 - y, np.maximum(-a, a - L))), e.d), "oro")
    e.pon(np.maximum(np.maximum(np.maximum(np.abs(x) - 11.4, np.abs(y - 4.6) - .5), z), -(z + 12.6 - .95 * np.abs(x))), "sombrero")
    termina(e)
    asa(e)
    return e, dict(tabla=M((150, 26, 40), .15, dibujo=TABLAS(3.1)), filo=ACERO, hueso=M((238, 226, 194), .2, dibujo=usado(.6)), diente=M((255, 250, 232), .3), brillo=M((255, 196, 60), 0, luz=True), parche=M((28, 24, 32), .3), sombrero=M((38, 40, 66), .15, dibujo=usado(.5)), oro=ORO, negro=NEGRO, cuero=CUERO)

def samurai():
    """Samurái con casco de media luna y máscara lacada."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + 1.4)
    placa(e, r - 12.4, .9, 1.5, "laca", "oro")
    a = np.arctan2(y + 1.4, x)  # Rayos de sol
    e.tinta(np.maximum(np.where(np.floor(a / (np.pi / 8)) % 2 == 0, -1., 1.), np.maximum(np.maximum(1.5 + r - 12.4, z), e.d)), "crema")
    # Rayos ribeteados en oro y lazos en el borde.
    e.pon(np.maximum(np.maximum(np.abs(((a / (np.pi / 8)) + .5) % 1 - .5) * np.pi / 8 * r - .2, np.abs(z + .9) - .4), np.maximum(r - 11, 4 - r)), "oro")
    for k in range(8):
        c, s = np.cos(k * np.pi / 4 + .39), np.sin(k * np.pi / 4 + .39); e.pon(e.hueso((10.8 * c, 10.8 * s - 1.4, -1.6), (12.6 * c, 12.6 * s - 1.4, -1.6), .75), "azul")
    x, y, z = cabeza_menor(e, y0=-1.4)
    c, rr = (0, -1, 0), (7, 8.4, 8.2); s = frente(c, rr)
    e.pon(np.maximum(np.maximum(e.bola(c, rr), z), np.abs(x) * .8 - y * .5 - 8), "mascara")
    # Protector del cuello, en láminas.
    for k in range(3):
        for q in (-1, 1): e.pon(e.bloque((q * (8.6 + .9 * k), 2 - 2.7 * k, -3.2 + .3 * k), (1.0, 1.7, 3.8), .4, giro(z=q * 20)), "laca" if k % 2 else "azul"); e.pon(e.hueso((q * (9.4 + .9 * k), .4 - 2.7 * k, -6.6 + .3 * k), (q * (9.4 + .9 * k), .4 - 2.7 * k, .2), .42), "oro")
    # Casco
    casco = np.maximum(e.bola((0, 3, -2.6), (8.2, 8, 7.6)), 3.2 - y - .1 * z * 0); e.pon(np.maximum(casco, z), "azul")
    for k in range(-2, 3): e.pon(np.maximum(np.maximum(e.bola((0, 3, -2.6), (8.6, 8.4, 8)), np.abs(x - k * 1.0 * (1 + .16 * (11 - y))) - .3), np.maximum(3.4 - y, z)), "oro")
    e.pon(e.bola((0, 11, -2.6), (1.5, 1.1, 1.5)), "oro")
    e.pon(np.maximum(np.maximum(e.bola((0, 3.6, -4.4), (9, 2.2, 8.4)), -(e.bola((0, 1.4, -4.4), (8, 2.4, 7.2)))), z), "azul"); e.pon(np.maximum(np.abs(np.hypot(x / 9, (z + 4.4) / 8.4) - 1) * 8 - .55, np.maximum(np.abs(y - 3.4) - .55, z + 3)), "oro")
    # Media luna dorada
    luna = np.maximum(np.hypot(x, y - 14.6) - 8.2, 7.4 - np.hypot(x, y - 17.2)); e.pon(np.maximum(np.maximum(luna, np.abs(z + 9.6 + 0 * y) - .6), 0 * x - 9), "oro"); e.pon(e.bloque((0, 6.6, -9.6), (1.1, 1.6, 1.4), .4), "oro"); e.pon(e.bola((0, 6.8, -11), 1.05), "gema")
    for q in (-1, 1):
        o = e.bola((q * 3, .7, -8.4), (1.95, .68, 2.2), giro(z=q * 20)); e.quita(o); e.tinta(np.maximum(o - .5, e.d), "negro"); e.pon(e.bola((q * 3, .7, -6.7), (1.5, .5, .6), giro(z=q * 20)), "mirada")
        e.pon(e.tubo([(q * .8, .9, -8.8), (q * 3.2, 2.2, -8.6), (q * 5.4, 2.9, -6.6)], [.8, .9, .5]), "negro")
        e.pon(e.tubo([(q * 1.7, -1.8, -8.4), (q * 4, -1.2, -7.6), (q * 5.8, -2.4, -5.2)], [.8, 1.15, .6]), "mascara", .6)
        # Bigote blanco
        e.pon(e.tubo([(q * .6, -3.5, -9.5), (q * 3, -4, -9), (q * 5.6, -6.4, -7.2)], [.75, .95, .15]), "crema")
        e.pon(e.hueso((q * 2, -5.3, -8), (q * 2.1, -7, -8.6), .5, .1), "crema")
    e.pon(e.hueso((0, 1, -8.4), (0, -2, -10), .8, 1.35), "mascara", .5)
    boca = np.maximum(np.abs(y + 5.9 + .1 * x * x) - .95, np.abs(x) - 3); e.quita(np.maximum(boca, z + 6)); e.tinta(np.maximum(np.maximum(boca - .4, z + 5), e.d), "negro")
    e.pon(np.maximum(np.maximum(np.abs(y + 5.5 + .1 * x * x) - .5, np.abs(x) - 2.4), np.abs(z + 6.9) - .5), "crema")
    e.pon(e.hueso((0, -8.6, -5.6), (0, -13, -6), 1.5, .2), "crema")
    termina(e)
    asa(e)
    return e, dict(laca=M((196, 28, 40), .35, dibujo=usado(.4)), crema=M((242, 230, 204), .15), mascara=M((206, 34, 42), .6, fino=16), azul=M((34, 44, 92), .45, metal=.3, dibujo=usado(.5)), oro=M((232, 176, 56), .55, metal=.6), gema=M((255, 70, 60), .7), mirada=M((255, 226, 120), 0, luz=True), negro=NEGRO, cuero=CUERO)

# --- Los del catálogo ampliado
def polar(a, r, y0=0): return r * np.cos(np.radians(a)), r * np.sin(np.radians(a)) + y0

def medusa():
    """Cabeza de Medusa sobre un escudo de bronce con greca."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + .8); a = np.arctan2(y + .8, x)
    placa(e, r - 12.9, .9, 1.0, "bronce", "oro")
    anillo(e, r - 9.6, -.9, "oro", .3)
    # Greca del borde: escalones que se repiten.
    u = (a / (2 * np.pi) * 22) % 1; v = (r - 10.0) / 1.9
    greca = ((v > .78) & (v < 1.05)) | ((u < .16) & (v > 0) & (v < 1)) | ((v > 0) & (v < .22) & (u < .66)) | ((u > .52) & (u < .68) & (v > 0) & (v < .62)) | ((v > .42) & (v < .62) & (u > .34) & (u < .68))
    e.tinta(np.maximum(np.where(greca, -1., 1.), np.maximum(z, e.d)), "greca")
    x, y, z = cabeza_menor(e, y0=-.8)
    # Serpientes: salen del pelo y miran cada una a un lado.
    for k, (g, l, s) in enumerate(((-28, 8.4, 1), (2, 9.4, -1), (28, 9.2, 1), (52, 9.8, -1), (75, 10.6, 1), (105, 10.6, -1), (128, 9.8, 1), (152, 9.2, -1), (178, 9.4, 1), (208, 8.4, -1), (64, 6.4, -1), (116, 6.4, 1), (90, 7.2, 1))):
        c, q = np.cos(np.radians(g)), np.sin(np.radians(g)); n = np.array((-q, c)) * s; f = 3.4 if k < 10 else 6
        p = [(4 * c, 4 * q + 1.2, -4), (4 * c + c * l * .4 + n[0] * 1.7, 4 * q + 1.2 + q * l * .4 + n[1] * 1.7, -4.6 - f * .3), (4 * c + c * l * .75 - n[0] * 1.5, 4 * q + 1.2 + q * l * .75 - n[1] * 1.5, -4.2 - f * .7), (4 * c + c * l + n[0] * .4, 4 * q + 1.2 + q * l + n[1] * .4, -5 - f)]
        pp = escultor.curva(p, 12); e.pon(e.tubo(list(pp), list(np.linspace(1.5, .95, 12))), "sierpe" if k % 2 else "sierpe2")
        fin = pp[-1]; d = pp[-1] - pp[-3]; d = d / np.linalg.norm(d); d = d * .8 + np.array((0, 0, -.85)); d /= np.linalg.norm(d); h = fin + d * 1.4
        e.pon(e.hueso(fin, h, 1.6, 1.1), "sierpe" if k % 2 else "sierpe2", .3); lado = np.cross(d, (0, 1, .2)); lado /= np.linalg.norm(lado)
        for o in (-1, 1): e.pon(e.bola(fin + d * .9 + lado * o * 1.1 + np.array((0, .75, -.2)), .48), "ojo")
        e.pon(e.hilo(h + d * .6, h + d * 1.9), "lengua")
    # Cara.
    e.pon(e.bola((0, 0, -4.8), (6.2, 6.8, 5.6)), "piel"); e.pon(e.bola((0, -5.6, -6), (3.4, 3.2, 4)), "piel", 2.4)
    for q in (-1, 1):
        e.pon(e.bola((q * 3.2, -1.6, -7.6), (1.9, 1.7, 1.7)), "piel", 1.2)
        o = e.bola((q * 2.7, 1, -9.7), (1.85, .85, 1.6), giro(z=q * 16)); e.quita(o); e.tinta(np.maximum(o - .5, e.d), "sombra"); e.pon(e.bola((q * 2.7, 1, -9.0), (1.6, .72, .9), giro(z=q * 16)), "mirada"); e.pon(e.bola((q * 2.55, 1, -9.8), (.28, .72, .35)), "negro")
        e.pon(e.tubo([(q * .7, 1.7, -10.4), (q * 2.8, 2.7, -10.2), (q * 5.2, 3.5, -7.8)], [.6, .7, .4]), "sierpe2")
    e.pon(e.hueso((0, 2, -9.8), (0, -1.9, -11.6), .6, 1.0), "piel", .7)
    # Boca entreabierta, con dos colmillos.
    e.pon(e.tubo([(-2.7, -5.2, -8.8), (-1, -4.5, -10.2), (0, -4.7, -10.4), (1, -4.5, -10.2), (2.7, -5.2, -8.8)], [.4, .7, .6, .7, .4]), "labio", .3); e.pon(e.tubo([(-2.4, -5.6, -8.9), (0, -7.0, -9.9), (2.4, -5.6, -8.9)], [.35, .75, .35]), "labio", .3)
    b = np.maximum(e.bola((0, -5.7, -10.2), (2.2, .75, 1.8)), 0 * z - 9); e.quita(b); e.tinta(np.maximum(b - .3, e.d), "sombra")
    for q in (-1, 1): e.pon(e.hueso((q * 1.2, -5.0, -9.9), (q * 1.15, -7.1, -10.3), .45, .08), "diente"); e.pon(e.hueso((q * 5.2, -1.4, -6.6), (q * 3.6, -4.8, -7.4), .5, .3), "piel", .8)
    termina(e); asa(e)
    esc = lambda x, y, z, g: np.where(np.hypot((x + .7 * (np.floor(y / 1.0) % 2)) % 1.4 - .7, y % 1.0 - .8) > .74, .6, 1.12)
    return e, dict(bronce=M((128, 82, 46), .45, metal=.5, dibujo=usado()), oro=ORO, greca=M((236, 190, 92), .5, metal=.4), sierpe=M((62, 132, 74), .5, fino=14, dibujo=esc), sierpe2=M((34, 88, 72), .5, fino=14, dibujo=esc), piel=M((158, 190, 142), .3), sombra=M((40, 28, 44), .1), mirada=M((255, 224, 72), 0, luz=True), ojo=M((255, 206, 60), 0, luz=True), lengua=M((226, 40, 70), .1), labio=M((104, 58, 84), .4), diente=M((255, 250, 232), .3), negro=NEGRO, cuero=CUERO)

def espartano():
    """Casco corintio con penacho rojo sobre un escudo de hoplita."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + 1.2)
    fondo = -1.6 * np.sqrt(np.clip(1 - (r / 13) ** 2, 0, 1))
    e.pon(np.maximum(r - 12.6, np.abs(z - fondo) - .8), "rojo"); e.pon(np.maximum(np.maximum(r - 12.9, 10.7 - r), np.abs(z) - 1.5), "bronce")
    anillo(e, r - 11.8, -1.5, "oscuro", .3); remaches(e, [polar(k * 30 + 15, 11.8, -1.2) for k in range(12)], -1.8, .5, "oro")
    # Ondas de bronce como rayos.
    a = np.arctan2(y + 1.2, x); e.tinta(np.maximum(np.maximum(np.abs(((a / (np.pi / 8)) + .5) % 1 - .5) * np.pi / 8 - .075, np.maximum(r - 10.7, 5 - r)), np.maximum(z - fondo, e.d)), "oro")
    x, y, z = cabeza_menor(e, k=.9, y0=-1.2)
    # Penacho en abanico, de lado a lado.
    ab = np.hypot(x * .93, y - 3.4); an = np.degrees(np.arctan2(y - 3.4, x)); cresta = np.maximum(np.maximum(ab - 14.2, 6.6 - ab), np.maximum(np.abs(z + 3.4) - 1.7 - .25 * np.sin(an * .8), np.maximum(8 - an, an - 172)))
    cresta = np.maximum(cresta, np.where(y < 0, 9, -9)); e.pon(cresta, "crin")
    e.pon(np.maximum(np.maximum(np.abs(ab - 7.9) - 1.0, np.abs(z + 3.4) - 2.2), 2 - y), "oro")
    # Casco: cúpula, carrilleras y nasal.
    e.pon(e.bola((0, 1.4, -3.8), (7.2, 8.2, 7.4)), "bronce")
    e.pon(np.maximum(np.maximum(np.hypot(x, z + 3.6) - 7.0 + .16 * np.clip(-y - 2, 0, 9), np.maximum(-10.8 - y, y - 2)), z), "bronce", .6)
    # Abertura en T: dos ojos almendrados y una ranura hasta abajo.
    for q in (-1, 1):
        o = e.bola((q * 3.2, -.2, -9), (2.35, 1.35, 4.2), giro(z=q * 14)); e.quita(o); e.tinta(np.maximum(o - .5, e.d), "negro")
        e.pon(np.maximum(e.bola((q * 3.2, -.2, -8.4), (2.95, 1.95, 3.0), giro(z=q * 14)), -e.bola((q * 3.2, -.2, -9), (2.35, 1.35, 9), giro(z=q * 14))), "oro")
        e.pon(e.bola((q * 3.0, -.2, -8.0), (1.5, .62, .8), giro(z=q * 18)), "mirada")
    ran = np.maximum(np.maximum(np.abs(x) - .95 - .1 * np.clip(-y - 3, 0, 9), y + 2.2), z + 4); e.quita(ran); e.tinta(np.maximum(ran - .5, e.d), "negro")
    e.pon(np.maximum(e.hueso((0, 4.4, -10.4), (0, -4.4, -11.8), 1.0, 1.35), np.abs(x) - 1.2), "bronce", .3)
    # Ceja en relieve, filete del borde y volutas grabadas.
    for q in (-1, 1):
        e.pon(e.tubo([(q * .6, 2.0, -11.2), (q * 3, 2.9, -10.6), (q * 5.8, 2.4, -8), (q * 7.2, .6, -4.4)], [.6, .65, .55, .3]), "oro")
        e.pon(e.tubo([(q * 1.7, -10, -9.6), (q * 1.7, -4.4, -10.6), (q * 3.4, -2.6, -10.2)], [.4, .4, .3]), "oro"); e.pon(e.tubo([(q * 1.8, -10.4, -9.6), (q * 4.4, -10.4, -8), (q * 6.4, -10.2, -4.4)], [.45] * 3), "oro")
        e.pon(e.tubo([(q * 4.2, 5.6, -9.4), (q * 5.4, 7, -7.8), (q * 4.2, 8, -8), (q * 3.4, 6.9, -9.2)], [.34] * 4), "oscuro")
    termina(e); asa(e)
    crin = lambda x, y, z, g: np.where((np.degrees(np.arctan2(y - 1.9, x * .93)) / 5.2 + .12 * np.sin(np.hypot(x, y) * .9)) % 1 < .3, .6, 1.06) * np.where(np.hypot(x * .93, y - 1.9) > 12.1, .78, 1.)
    return e, dict(rojo=M((132, 24, 32), .3, dibujo=usado(.6)), bronce=M((196, 134, 64), .6, metal=.6, dibujo=usado(.8), patina=(76, 48, 30)), oscuro=M((92, 56, 32), .3, metal=.4), oro=M((238, 188, 88), .6, metal=.6), crin=M((206, 28, 36), .15, dibujo=crin), mirada=M((255, 170, 60), 0, luz=True), negro=NEGRO, cuero=CUERO)

def kraken():
    """Kraken que rompe el escudo de madera con los tentáculos."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e); r = np.hypot(x, y + .8)
    placa(e, r - 12.6, .9, 1.5, "tabla", "hierro"); remaches(e, [polar(k * 36 + 18, 11.9, -.8) for k in range(10)], -1.8, .7, "laton")
    # Boquete de agua oscura con astillas.
    a = np.arctan2(y + .8, x); e.tinta(np.maximum(r - 8.2 - 1.5 * np.abs((a * 9 / (2 * np.pi)) % 1 - .5) * 2, np.maximum(z, e.d)), "hueco")
    x, y, z = cabeza_menor(e, k=.95, y0=-.8)
    # Tentáculos: salen de debajo, se agarran al borde y enseñan las ventosas.
    caminos = ((( 3, -4, -4), (8.6, -5, -7.4), (13, -1.4, -4.4), (12.6, 4.6, -3), (9.6, 6.4, -4.4)), ((2.4, -5, -5), (6.6, -9.8, -8), (10.6, -12.6, -4.4), (12.4, -8.6, -2.6), (10, -6.4, -3.8)), ((1, -5, -6), (2.4, -10.6, -10), (3.4, -16, -6), (.4, -18, -2.6), (-1.8, -15.4, -3.4)),
               ((4, 0, -3), (9.4, 2.6, -5.4), (12.2, 9.4, -3.6), (8.4, 13, -2.8), (6.2, 10.6, -3.6)))
    for k, c in enumerate(caminos):
        for q in ((-1, 1) if k != 2 else (1,)):
            p = [(q * u, v, w) for u, v, w in c]; n = 26; pp = escultor.curva(p, n); rr = np.linspace(2.5 if k != 2 else 2.2, .45, n)
            e.pon(e.tubo(list(pp), list(rr)), "piel", .5)
            for i in range(3, n - 2, 2):  # Ventosas, hacia el frente.
                t = pp[i + 1] - pp[i - 1]; t /= np.linalg.norm(t); f = np.array((0, 0, -1.)); f = f - t * (f @ t); f /= max(np.linalg.norm(f), .2); l = np.cross(t, f)
                b = pp[i] + (f * .62 + l * (.8 if q * l[0] < 0 else -.8)) * rr[i]; e.pon(e.bola(b, max(.34, rr[i] * .36)), "ventosa"); e.tinta(np.maximum(e.bola(b + (f + l * (1 if q * l[0] < 0 else -1)) * rr[i] * .2, max(.2, rr[i] * .2)), e.d), "negro") if rr[i] > 1.2 else None
    # Manto y cabeza.
    e.pon(e.tubo([(0, 0, -6), (0, 5, -6.6), (0, 10, -5.4), (0, 15.4, -3)], [6, 6.4, 5, .6]), "piel", 1.2)
    for q in (-1, 1):
        e.pon(np.maximum(e.hueso((q * 3, 11, -4.6), (q * 8, 14.6, -3), 2.6, .4), np.abs(z + 4) - 1.0), "piel", .6)
        e.pon(e.bola((q * 4.4, .8, -9.4), (2.9, 2.6, 2.5)), "piel", 1.0); e.pon(e.bola((q * 4.5, .7, -10.6), (2.15, 1.95, 1.7)), "ojo"); e.pon(e.bola((q * 4.5, .7, -11.9), (1.5, .36, .7), giro(z=q * 12)), "negro")
        e.pon(e.tubo([(q * 1.0, .9, -12.2), (q * 3.8, 2.3, -12.6), (q * 7.4, 3.4, -10)], [1.0, 1.25, .6]), "piel", .4); e.pon(e.tubo([(q * 2.4, -1.2, -11.6), (q * 4.6, -1.7, -11.9), (q * 6.8, -.4, -10.4)], [.5, .7, .4]), "piel", .3)
    for u, v, w, t in ((0, 8.6, -11.4, 1.1), (2.3, 6.8, -11.8, .8), (-2, 10.6, -10, .8), (-2.7, 7, -11.6, .6), (1.6, 11.4, -9.4, .6)): e.pon(e.bola((u, v, w), (t, t, .5)), "mancha")
    # Pico.
    e.pon(e.hueso((0, -2.2, -10.4), (0, -4.6, -13), 1.7, .3), "pico"); e.pon(e.hueso((0, -5, -9.6), (0, -5.4, -11.6), 1.4, .3), "pico")
    termina(e); asa(e)
    return e, dict(tabla=M((104, 68, 46), .15, dibujo=TABLAS(3.2)), hierro=HIERRO, laton=ORO, hueco=M((12, 30, 48), 0), piel=M((52, 44, 84), .5, fino=12, dibujo=lambda x, y, z, g: np.clip(1 - .012 * (y - 4), .8, 1.2) * np.where(np.sin(x * 1.3 + 2 * np.sin(y * .8)) * np.sin(y * 1.1 + z) > .72, .72, 1.)), mancha=M((150, 74, 128), .5), ventosa=M((196, 138, 146), .3), ojo=M((255, 176, 34), 0, luz=True), pico=M((38, 30, 38), .6), negro=NEGRO, cuero=CUERO)

def faraon():
    """Máscara de faraón con el tocado de rayas y la cobra."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e)
    canto = np.maximum(np.maximum(np.abs(x) - 10.6 - .07 * (y - 2), y - 15.2), -(y + 16.6)); canto = np.maximum(canto, (np.abs(x) * .7 - y - 19.6) * .8)
    placa(e, canto, .9, 1.3, "lapis", "oro"); anillo(e, canto + 2.6, -.9, "oro", .28)
    # Alas de oro abiertas por debajo, pluma a pluma.
    for q in (-1, 1):
        for k in range(6):
            g = -78 + k * 17; c, s = np.cos(np.radians(g)), np.sin(np.radians(g)); L = 11.4 - .5 * abs(k - 2)
            e.pon(np.maximum(np.maximum(e.hueso((q * 1.4, -6, -1), (q * (1.4 + c * L), -6 + s * L, -1), .8, 1.35), canto + 2), np.abs(z + 1) - .8 - .12 * (k % 2)), ("oro", "turquesa", "oro", "rojo", "oro", "turquesa")[k])
    x, y, z = cabeza_menor(e, k=.92, y0=-.6)
    # Tocado: cúpula y dos paños que caen a los lados.
    ancho = np.where(y > 2, 7.8 * np.sqrt(np.clip(1 - ((y - 2) / 9.4) ** 2, 0, 1)) + .0, 7.8 + 3.9 * np.clip((2 - y) / 9, 0, 1) ** .8)
    fond = -8.6 + .055 * x * x + .32 * np.clip(-y, 0, 14) * 0
    nemes = np.maximum(np.maximum((np.abs(x) - ancho) * .8, np.maximum(-10.2 - y, y - 11.4)), np.maximum(z, fond - z)); e.pon(nemes, "raya")
    for q in (-1, 1): e.pon(np.maximum(np.maximum(np.abs(q * x - 5.6 + .0 * y) - 2.3, np.maximum(-15.2 - y, y + 6)), np.maximum(z, -6.4 - z)), "raya")
    e.pon(e.tubo([(-7.4, 3.0, -5.2), (-4.4, 4.9, -9.2), (0, 5.4, -10.4), (4.4, 4.9, -9.2), (7.4, 3.0, -5.2)], [1.0] * 5), "oro")
    # Cara.
    e.pon(e.bola((0, -1, -6.4), (5.2, 6.8, 5)), "piel"); e.pon(e.bola((0, -5.4, -7.4), (3.0, 2.4, 3.3)), "piel", 1.6)
    for q in (-1, 1):
        e.pon(e.bola((q * 5.6, -.8, -6.4), (.8, 1.7, 1.3)), "piel", .4)
        e.pon(e.bola((q * 2.35, .9, -10.4), (1.6, .75, .9)), "blanco"); e.pon(e.bola((q * 2.3, .9, -11.1), (.7, .72, .5)), "mirada")
        e.pon(np.maximum(e.tubo([(q * .8, .4, -11), (q * 2.4, 1.85, -11), (q * 4.0, 1.0, -10), (q * 5.4, .6, -8.4)], [.36, .4, .42, .35]), z + 6), "azul"); e.pon(e.tubo([(q * .8, .3, -11), (q * 2.4, -.1, -11), (q * 4.0, .7, -10)], [.3, .32, .3]), "azul")
        e.pon(e.tubo([(q * .9, 2.7, -11), (q * 2.6, 3.4, -10.8), (q * 5, 2.6, -8.6)], [.42, .5, .32]), "azul")
    e.pon(e.hueso((0, 1.6, -10.8), (0, -2, -12.2), .55, 1.0), "piel", .5); e.pon(e.bola((0, -4.4, -10.8), (1.8, .62, .8)), "labio"); e.tinta(np.maximum(np.maximum(np.abs(y + 4.4) - .2, np.abs(x) - 1.7), np.maximum(e.d, z + 8)), "sombra")
    # Barba postiza trenzada.
    e.pon(e.hueso((0, -7.4, -9.2), (0, -14.6, -10.2), 1.25, 1.55), "barba"); e.pon(e.aro((0, -7.9, -9.3), 1.2, .45), "oro"); e.pon(e.bola((0, -15.2, -10.6), (1.5, .9, 1.4)), "oro")
    # Cobra en la frente.
    e.pon(e.tubo([(0, 5, -10.4), (0, 7.2, -11.8), (0, 9.4, -10.8), (0, 11.6, -11.4)], [1.0, .95, .9, .8]), "oro"); e.pon(np.maximum(e.bola((0, 9.8, -11), (2.2, 2.7, .8)), 0 * x - 9), "oro"); e.pon(e.bola((0, 9.2, -11.7), (1.1, 1.7, .5)), "turquesa")
    e.pon(e.hueso((0, 12.2, -11.4), (0, 12, -13.2), 1.15, .7), "oro")
    for q in (-1, 1): e.pon(e.bola((q * .85, 12.6, -12.2), .4), "rubi")
    termina(e); asa(e)
    raya = lambda x, y, z, g: np.where((((y + .6) / .92 - .55 * np.abs(x)) % 2.5 < 1.15)[:, None], np.array((34, 74, 168)), np.array((238, 186, 70)))
    return e, dict(lapis=M((24, 44, 116), .4, dibujo=usado(.6)), oro=M((240, 188, 74), .6, metal=.6, dibujo=usado(.4)), raya=dict(c=(255, 255, 255), brillo=.5, metal=.3, dibujo=raya), piel=M((236, 180, 82), .6, metal=.45, fino=16), turquesa=M((40, 176, 170), .5), rojo=M((186, 44, 46), .4), azul=M((22, 42, 118), .4), blanco=M((250, 246, 232), .3), mirada=M((90, 240, 255), 0, luz=True), labio=M((196, 132, 54), .5, metal=.4), sombra=M((92, 54, 22), .1), barba=M((30, 62, 148), .4, dibujo=lambda x, y, z, g: np.where((y * .9 + np.abs(x) * .8) % 1.5 < .4, 1.7, 1.)), rubi=M((255, 60, 60), 0, luz=True), negro=NEGRO, cuero=CUERO)

def minotauro():
    """Toro furioso con argolla, sobre un escudo de hierro y cuero."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e)
    canto = np.maximum(np.maximum(np.abs(x) * .87 + np.abs(y + 1) * .5, np.abs(y + 1)) - 12.4, np.abs(x) - 12.6)
    placa(e, canto, .9, 1.7, "piel2", "hierro"); anillo(e, canto + 3.2, -.9, "laton", .3)
    remaches(e, [(q * u, v) for q in (-1, 1) for u, v in ((5.4, 10.2), (5.4, -12.2), (11.4, 4.4), (11.4, -6.4))], -1.8, .95, "laton")
    # Laberinto grabado.
    k = np.maximum(np.abs(x), np.abs(y + 1) * .98); hue = np.abs((k / 1.7) % 1 - .5) < .17; paso = (np.abs(x) < .9) & (np.floor(k / 1.7) % 2 == 0) | (np.abs(y + 1) < .9) & (np.floor(k / 1.7) % 2 == 1)
    e.tinta(np.maximum(np.where(hue & ~paso, -1., 1.), np.maximum(np.maximum(canto + 3.6, z), e.d)), "surco")
    x, y, z = cabeza_menor(e, k=.92, y0=-1)
    # Cuernos: salen a los lados y se curvan hacia delante y arriba.
    for q in (-1, 1):
        pp = escultor.curva([(q * 3.6, 5.4, -5), (q * 9, 6, -5.6), (q * 12.6, 9, -7.6), (q * 12, 14.6, -9.4)], 14); e.pon(e.tubo(list(pp), list(np.linspace(2.5, .7, 14))), "cuerno"); e.pon(e.tubo(list(pp[:3]), [2.6, 2.55, 2.45]), "laton")
        e.pon(np.maximum(e.hueso((q * 5.4, 2.6, -4.6), (q * 11, 1.2, -4), 2.0, .4), np.abs(z + 4.4) - 1.3), "pelo"); e.tinta(np.maximum(e.hueso((q * 6, 2.5, -5.8), (q * 10, 1.4, -5.6), 1.1, .2), np.maximum(e.d, z + 5)), "carne")
    # Testuz con rizos.
    e.pon(e.bola((0, 2.6, -4.4), (6.2, 6.2, 5.6)), "pelo")
    for i in range(15):
        a = i * 2.4; w = .5 + .19 * i; e.pon(e.bola((w * 1.35 * np.cos(a), 6.8 + w * .7 * np.sin(a), -7.4 + .16 * i), (1.35, 1.2, 1.1)), "rizo")
    # Morro ancho.
    e.pon(e.hueso((0, 1.4, -7), (0, -4.6, -10), 4.6, 3.6), "pelo", 1.2); e.pon(e.bola((0, -5.6, -11), (4.3, 2.9, 2.7)), "morro", .8)
    for q in (-1, 1):
        n = e.bola((q * 2.1, -4.9, -13.4), (1.15, .85, 1.5), giro(z=q * 24)); e.quita(n); e.tinta(np.maximum(n - .4, e.d), "negro")
        o = e.bola((q * 4.0, 2.2, -8.8), (1.5, .9, 1.7), giro(z=q * 26)); e.quita(o); e.tinta(np.maximum(o - .45, e.d), "negro"); e.pon(e.bola((q * 3.9, 2.2, -8.0), (1.25, .65, 1), giro(z=q * 26)), "mirada")
        e.pon(e.hueso((q * 1.4, 2.6, -10.2), (q * 5.8, 5, -7.6), 1.0, .9), "pelo"); e.pon(e.bola((q * 4.4, -1.6, -8), (1.6, 1.9, 1.8)), "pelo", .8)
    e.pon(np.maximum(np.abs(x + .3 * np.sin(y)) - .3, np.maximum(e.d - .3, np.maximum(-1.8 - y, y - 4))), "surco")
    # Belfo, dientes y argolla.
    b = np.maximum(np.maximum(np.abs(y + 8.1) - .7, np.abs(x) - 2.7), z + 8.6); e.pon(e.bola((0, -8.8, -8.6), (3.1, 1.7, 3)), "morro", .5); e.quita(b); e.tinta(np.maximum(b - .4, e.d), "negro")
    for u in (-1.9, -.65, .65, 1.9): e.pon(e.bloque((u, -8.2, -10.2), (.5, .6, .5), .15), "diente")
    e.pon(e.aro((0, -8, -13.6), 1.9, .5, giro(x=82)), "oro")
    termina(e); asa(e)
    pelo = lambda x, y, z, g: np.where((x * .8 + 1.2 * np.sin(y * .9 + z * .3)) % 1.1 < .28, .74, 1.05)
    return e, dict(piel2=M((86, 34, 30), .2, dibujo=usado()), surco=M((44, 18, 20), .1), hierro=HIERRO, laton=M((200, 146, 62), .5, metal=.55, dibujo=usado(.8)), pelo=M((74, 48, 40), .3, dibujo=pelo), rizo=M((44, 28, 28), .35), morro=M((58, 44, 46), .55, fino=14), carne=M((158, 92, 84), .2), cuerno=M((232, 220, 188), .4, dibujo=lambda x, y, z, g: 1.06 - .12 * (np.sin(y * 2.6 + x) > .8)), mirada=M((255, 58, 30), 0, luz=True), diente=M((236, 226, 196), .3), oro=ORO, negro=NEGRO, cuero=CUERO)

def warden():
    """El Warden: cabeza ciega con antenas y las almas brillando entre las costillas."""
    e = Escultura(BUSTO, FINO); x, y, z = xyz(e)
    canto = np.maximum(np.abs(x) - 10.4, np.abs(y + .6) - 15.4); canto = np.maximum(canto, (np.abs(x) + np.abs(y + .6) - 23.6) * .7)
    placa(e, canto, .9, 1.6, "sculk", "pizarra")
    # Venas de sculk que brillan en el fondo y en el borde.
    v = np.abs(np.sin(x * .62 + 1.7 * np.sin(y * .37)) + np.sin(y * .55 + 1.3 * np.sin(x * .5))) - .11; e.tinta(np.maximum(v, np.maximum(np.maximum(canto + 1.8, z), e.d)), "alma2")
    for k, (a, b) in enumerate(((-7.2, 11.6), (7.6, 8.4), (-7.8, -13.6), (7.0, -14.2), (-8.2, 2), (8.4, -6), (0, 13.4))): e.pon(e.bloque((a, b, -1.0), (.75, .75, .6)), "alma")
    x, y, z = cabeza_menor(e, k=.94, y0=-.6)
    # Pecho abierto: costillas y almas. Se hunde en la placa, igual que la cabeza, para que no sobresalga tanto.
    sin_hundir = e.p; hundido = lambda cuanto: setattr(e, "p", sin_hundir - np.array((0, 0, cuanto), np.float32)); hundido(3.2)
    e.pon(e.bloque((0, -10.2, -3.4), (7.4, 6, 3.6), .4), "piel"); h = e.bloque((0, -10, -6.6), (5.4, 4.6, 2.8)); e.quita(h); e.tinta(np.maximum(e.bloque((0, -10, -6.6), (5.7, 4.9, 3.1)), e.d), "hondo")
    for a, b, s in ((0, -9.6, 1.7), (-2.9, -11.6, 1.0), (3.1, -8, 1.05), (2.6, -12.4, .8), (-3, -7.4, .8)): e.pon(e.bloque((a, b, -4.4), (s, s, .9)), "alma")
    for q in (-1, 1):
        for k in range(3): e.pon(e.tubo([(q * 7, -6.4 - 3.1 * k, -5.6), (q * 5.2, -6.8 - 3.1 * k, -8), (q * (1.7 + .5 * k), -7.5 - 3.1 * k, -8.6)], [.85, .8, .6]), "hueso")
    # Cabeza, un dado ancho: solo asoma la mitad.
    hundido(5.8)
    c = (0, 4, -7); e.pon(e.bloque(c, (7, 6.6, 6.2), .3), "piel")
    for a, b, u, v2, m in ((-4.6, 8.2, 1.6, 1.4, "clara"), (3.4, 6.2, 2.2, 1.0, "clara"), (5.4, 1.4, 1.2, 1.8, "honda"), (-5, 3.4, 1.4, 1.2, "honda"), (.4, 9.2, 1.4, .8, "honda")): e.tinta(np.maximum(e.bloque((a, b, -13.2), (u, v2, .8)), e.d), m)
    # Sin ojos: solo la boca, de lado a lado, con la mandíbula de hueso.
    b = np.maximum(e.bloque((0, -.2, -13.4), (5.6, 1.7, 2.6)), 0 * z - 9); e.quita(b); e.tinta(np.maximum(e.bloque((0, -.2, -13.4), (5.9, 2.0, 2.9)), e.d), "hondo")
    e.pon(e.bloque((0, -2.2, -13.2), (6, .8, .9), .1), "hueso")
    for q in (-1, 1): e.pon(e.bloque((q * 5.9, -.6, -13.1), (.75, 2.2, .8), .1), "hueso")
    for u, w in ((-4.2, 1.1), (-2.5, .7), (-.9, 1.0), (1.2, .7), (2.7, 1.1), (4.4, .8)): e.pon(e.bloque((u, -1.4 + w, -13.2), (.5, w, .6)), "hueso")
    for u, w in ((-3.4, .8), (-.1, .6), (3.6, .8)): e.pon(e.bloque((u, 1.5 - w * .6, -13.0), (.45, w, .5)), "hueso")
    for q in (-1, 1): e.tinta(np.maximum(e.bloque((q * 3.6, 4.6, -13.2), (1.5, .5, .8)), e.d), "honda")
    # Antenas: dos ramas planas que laten.
    hundido(4.0); x, y, z = xyz(e)
    for q in (-1, 1):
        for p, g in ((((7, 6, -6), (10, 8, -6), (10.4, 13, -6), (12.8, 15.6, -6)), 1.15), (((10, 8, -6), (13.4, 7.4, -6), (13.6, 4, -6)), .95), (((10.4, 12, -6), (7.8, 15.2, -6), (8, 17.6, -6)), .85)):
            t = e.tubo([(q * u, w, s) for u, w, s in p], [g] * len(p)); e.pon(np.maximum(t, np.abs(z + 6) - .9), "piel"); e.tinta(np.maximum(np.maximum(t + g * .55, np.abs(z + 6) - 1), np.maximum(e.d, 5 - 99 * (np.abs(x) > 7.4))), "alma")
    termina(e); asa(e)
    moteado = lambda x, y, z, g: 1 + .16 * np.sign(np.sin(np.floor(x / 1.3) * 12.9 + np.floor(y / 1.3) * 78.2 + np.floor(z / 1.3) * 37.7)) * (np.sin(np.floor(x / 1.3) * 5.1 + np.floor(y / 1.3) * 9.7) > .2)
    return e, dict(sculk=M((8, 26, 38), .25), pizarra=M((46, 52, 62), .35, metal=.3, dibujo=usado()), piel=M((16, 74, 86), .2, dibujo=moteado), clara=M((34, 118, 122), .2), honda=M((8, 44, 58), .1), hondo=M((6, 14, 22), 0), hueso=M((206, 200, 160), .15, dibujo=usado(.6)), alma=M((70, 240, 246), 0, luz=True), alma2=M((26, 150, 168), 0, luz=True), cuero=CUERO)

def katana():
    """Katana: hoja curva con la línea del temple y mango trenzado."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    cx = lambda y: -2.6 * (np.clip(y + 7, 0, 99) / 27.6) ** 1.8 + 1.0; w = 1.45 - .012 * (y + 7)
    punta = np.maximum(y - 20.6, (y - 17.6) * .8 + (x - cx(y)) * .75)
    e.pon(np.maximum(np.maximum(np.abs(x - cx(y)) - w, np.abs(z) - .75), np.maximum(-7.4 - y, punta)) * .9, "acero")
    e.tinta(np.maximum((x - cx(y)) - (-.35 + .34 * np.sin(y * 1.5) + .16 * np.sin(y * 3.7)), e.d), "temple"); e.tinta(np.maximum(.95 - (x - cx(y)), e.d), "lomo")
    e.pon(e.bloque((1, -7.4, 0), (1.75, .95, 1.1), .2), "oro")
    e.pon(e.disco((.9, -8.7, 0), 3.3, .62, .2), "negro"); e.pon(e.aro((.9, -8.7, 0), 3.2, .5), "oro")
    e.pon(e.tubo([(.9, -9.2, 0), (.8, -14, 0), (.4, -19.4, 0)], [1.2, 1.12, 1.2]), "trenza"); e.pon(e.tubo([(.42, -19, 0), (.38, -20.4, 0)], [1.45, 1.35]), "oro")
    e.pon(e.tubo([(.9, -9.4, 0), (.88, -9.9, 0)], [1.45, 1.45]), "oro")
    trenza = lambda x, y, z, g: np.where((np.abs(x - .7) + np.abs((y % 2.5) - 1.25) * .95 < .82)[:, None] & (np.abs(z) > .5)[:, None], np.array((240, 232, 210)), np.array((150, 26, 38)))
    return e, dict(acero=ACERO, temple=M((236, 242, 250), .6, metal=.2), lomo=ACERO2, oro=ORO, negro=M((36, 34, 42), .5), trenza=dict(c=(255, 255, 255), brillo=.15, dibujo=trenza))

def ropera():
    """Espada ropera: hoja fina y guarda de lazo."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(hoja(e, -8, 20.8, 1.35, .95, .8, 5), "acero"); e.tinta(np.maximum(np.maximum(np.abs(x) - .3, np.maximum(y - 8, -8 - y)), e.d), "canal")
    # Cazoleta calada, gavilanes y guardamano.
    taza = np.maximum(np.abs(np.linalg.norm((e.p - np.array((0, -11.6, 0), np.float32)) / np.array((4.7, 4.4, 4.4), np.float32), axis=-1) * 4.5 - 4.5) - .45, -9.9 - y); e.pon(taza, "plata")
    a = np.arctan2(x, -z); e.quita(np.maximum(np.maximum(np.abs(((a / (np.pi / 5)) % 1) - .5) * 2.6 - .62, np.abs(y + 8.9) - .62), taza - 1))
    e.pon(e.aro((0, -9.8, 0), 4.5, .5), "oro")
    e.pon(e.hueso((-7.4, -9.8, 0), (7.4, -9.8, 0), .62), "plata")
    for q in (-1, 1): e.pon(e.bola((q * 7.6, -9.8, 0), 1.0), "oro")
    e.pon(e.tubo([(4.2, -10, 0), (5.2, -13, 0), (4.0, -16.6, 0), (.9, -18.4, 0)], [.6, .62, .58, .5]), "plata"); e.pon(e.tubo([(-3.6, -10, -1.6), (-1, -12.6, -3.4), (3.4, -13.4, -1.4)], [.42] * 3), "plata")
    e.pon(e.hueso((0, -17.6, 0), (0, -9, 0), .95), "cuero")
    for k in range(5): e.pon(e.aro((0, -10.8 - k * 1.5, 0), .95, .2), "oro")
    e.pon(e.bola((0, -19, 0), (1.55, 1.5, 1.55)), "plata"); e.pon(e.bola((0, -20.6, 0), .6), "oro")
    return e, dict(acero=ACERO, canal=ACERO2, plata=M((196, 204, 216), .7, metal=.6), oro=ORO, cuero=M((40, 34, 44), .2, dibujo=CUERO["dibujo"]))

def mandoble():
    """Mandoble: hoja ancha con garfios de parada y guarda larga."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    e.pon(hoja(e, -5.4, 20.8, 2.9, 2.35, 1.0, 5), "acero"); e.tinta(np.maximum(np.maximum(np.abs(x) - .85, np.maximum(y - 11, -1 - y)), e.d), "canal"); e.tinta(np.maximum(np.maximum(np.abs(x) - .3, np.maximum(y - 11, -1 - y)), e.d), "acero")
    for q in (-1, 1):
        e.pon(np.maximum(e.tubo([(q * 1.6, -2.4, 0), (q * 4.2, -1.6, 0), (q * 5.2, .8, 0)], [1.2, .95, .1]), np.abs(z) - .8), "acero")
        e.pon(e.tubo([(q * .6, -6.4, 0), (q * 4.6, -6.6, 0), (q * 8.4, -4.8, 0)], [1.0, .9, .75]), "hierro"); e.pon(e.aro((q * 9, -4.2, 0), .95, .42, CARA), "hierro")
        e.pon(e.aro((0, -6.5, q * 1.6), 1.9, .4, giro(x=q * 14)), "hierro")
    e.pon(e.bloque((0, -6.4, 0), (1.9, 1.3, 1.5), .3), "hierro"); e.pon(e.bloque((0, -6.4, -1.5), (.85, .85, .4), .1, giro(z=45)), "oro")
    e.pon(e.tubo([(0, -18, 0), (0, -13, 0), (0, -7.6, 0)], [.85, 1.25, .95]), "cuero"); e.pon(e.aro((0, -12.6, 0), 1.2, .35), "oro"); e.pon(e.bloque((0, -4.6, 0), (2.0, 1.1, 1.05), .3), "cuero")
    e.pon(np.maximum(e.bola((0, -19, 0), (1.9, 1.9, 1.7)), np.abs(x) + np.abs(z) - 2.3), "hierro"); e.pon(e.bola((0, -20.7, 0), .55), "oro")
    return e, dict(acero=ACERO, canal=ACERO2, hierro=M((66, 70, 84), .5, metal=.55, dibujo=usado(.7)), oro=ORO, cuero=M((96, 60, 36), .2, dibujo=CUERO["dibujo"]))

def arco_plata(tension=0.0):
    """Arco de plata y madera clara, con palas en forma de hoja."""
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    for s in (1, -1):
        e.pon(e.tubo([(-3.2, 0, 0), (-4.2, s * 3.6, 0), (-3.4, s * 8.2, 0), (-.4, s * 12.6, 0), (2.2, s * 16, 0), (1.8, s * 18.6, 0), (-.8, s * 20.2, 0)], [1.15, 1.3, 1.15, 1.0, .8, .55, .2]), "clara")
        # Palas de plata, como dos hojas largas.
        for (a, b), (c, d), r in (((-4.8, 4.2), (-2.2, 13.4), 1.55), ((-1.4, 11.4), (3.0, 17.8), 1.15)):
            u = np.array((c - a, (d - b) * s)); L = np.hypot(*u); u = u / L; t = (x - a) * u[0] + (y - b * s) * u[1]; w = (x - a) * -u[1] + (y - b * s) * u[0]
            an = r * np.sin(np.pi * np.clip(t / L, 0, 1) ** .8); h = np.maximum(np.abs(w) - an, np.maximum(-t, t - L)); e.pon(np.maximum(h, np.abs(z) - 1.35), "plata"); e.tinta(np.maximum(np.maximum(h, np.abs(w) - .28), e.d), "verde")
        e.pon(e.tubo([(-4.0, s * 3.4, -1), (-6.2, s * 4.6, -.6), (-6.8, s * 6.8, 0)], [.5, .42, .1]), "plata")
    e.pon(e.tubo([(-3.9, -2.8, 0), (-3.3, 0, 0), (-3.9, 2.8, 0)], [1.55, 1.45, 1.55]), "cuero")
    for yy in (-3.2, 3.2): e.pon(e.aro((-4.0, yy, 0), 1.45, .4), "oro")
    e.pon(e.bola((-4.9, 0, 0), (.7, 1.0, .9)), "gema")
    e = _cuerda(e, 1.9, 18.2, tension)
    return e, dict(**FLECHA, clara=M((222, 206, 172), .3, dibujo=MAD["dibujo"]), plata=M((198, 208, 224), .7, metal=.5), verde=M((60, 142, 104), .4), oro=ORO, cuero=M((44, 74, 66), .2, dibujo=CUERO["dibujo"]), gema=M((70, 206, 150), .8), cuerda=M((240, 238, 228), .1))

def ballesta_repeticion(tension=0.0, cargada=False):
    """Ballesta de repetición, con el cargador encima y la palanca."""
    e = Escultura(((-14, -17, -7), (14, 17, 5)), DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, -2, 0), (1.5, 12.5, 1.2), .3), "madera"); e.pon(e.bloque((0, -13.6, .4), (2.1, 3.0, 1.7), .8), "madera")
    for yy in (-9.8, 7.0): e.pon(e.bloque((0, yy, 0), (1.95, .8, 1.6), .3), "laton")
    e.pon(e.bloque((0, -3.6, 2.2), (.45, 1.6, 1.2), .3), "acero")
    # Cargador: caja con herrajes y las flechas asomando.
    e.pon(e.bloque((0, 1.4, -3.4), (1.75, 6.2, 2.4), .3), "caja"); e.pon(e.bloque((0, 1.4, -5.9), (1.95, 6.4, .45), .1), "caja"); e.pon(e.bloque((0, 1.4, -6.3), (.55, 4.4, .3), .1), "laton")
    for yy in (-4.4, 7.2): e.pon(e.bloque((0, yy, -5.9), (2.05, .6, .7), .1), "laton")
    for yy in (-3.6, 1.4, 6.4): e.pon(e.bloque((0, yy, -3.4), (2.05, .55, 2.6), .1), "acero")
    for u in (-.7, .7): e.pon(e.hueso((u, 7, -3.2), (u, 9.4, -3.2), .4), "flecha"); e.pon(e.hueso((u, 9.2, -3.2), (u, 10.8, -3.2), .62, .1), "punta")
    e.pon(e.tubo([(1.9, -4.4, -2), (2.6, -7.4, -4.4 + 2 * tension), (2.6, -11.4, -5.4 + 3.4 * tension)], [.55, .55, .55]), "acero"); e.pon(e.hueso((1.0, -11.6, -5.4 + 3.4 * tension), (4.2, -11.6, -5.4 + 3.4 * tension), .95), "madera2")
    e.pon(e.bloque((0, 9.6, 0), (2.0, 1.6, 1.6), .4), "acero"); e.pon(e.aro((0, 13.0, 0), 2.0, .5, CARA), "acero")
    if cargada:
        e.pon(e.hueso((0, -4, -1.6), (0, 12, -1.6), .5), "flecha"); e.pon(e.hueso((0, 12, -1.6), (0, 15.2, -1.6), 1.05, .1), "punta")
    baja = 2.6 * tension; hueso = M((255, 255, 255), .3, pinta=lambda u, v, P: np.where((np.abs(np.abs(P[..., 0]) - 4.6) < .8)[..., None], ORO["c"], (224, 206, 166)))
    return Mixta(e, lambda l: brazos(l, lambda q: [(0, 9, 0), (q * 4.4, 10.6 - baja * .3, 0), (q * 8.8, 9.4 - baja, 0), (q * (11.4 - .8 * tension), 5.6 - baja * 1.6, 0), (q * (12.8 - .8 * tension), 6.4 - baja * 1.6, 0)], [1.35, 1.25, 1.0, .7, .35], hueso, ORO, CUERDA, (0, 4.4 - 9 * tension if tension else 4, -1.5), .8)), dict(**FLECHA, madera=M((112, 58, 34), .3, dibujo=MAD["dibujo"]), madera2=MAD2, caja=M((74, 44, 32), .3, dibujo=MAD["dibujo"]), laton=ORO, acero=ACERO2, hueso=M((224, 206, 166), .3), cuerda=M((236, 230, 214), .1))

def lucero():
    """Lucero del alba: bola de pinchos sobre un mango forrado."""
    e = Escultura(((-11, -21, -9), (11, 21, 9)), DADO); x, y, z = xyz(e)
    e.pon(e.hueso((0, -20, 0), (0, 6, 0), 1.0), "madera"); e.pon(e.hueso((0, -18, 0), (0, -10, 0), 1.25), "cuero")
    for yy in (-18.4, -9.6): e.pon(e.aro((0, yy, 0), 1.2, .42), "laton")
    for k in range(4): b = k * np.pi / 2 + .785; e.pon(e.hueso((1.15 * np.cos(b), -3.4, 1.15 * np.sin(b)), (1.4 * np.cos(b), 6, 1.4 * np.sin(b)), .45), "acero"); e.pon(e.bola((1.5 * np.cos(b), -2.4, 1.5 * np.sin(b)), .5), "laton")
    c = np.array((0, 12, 0)); e.pon(e.hueso((0, 4.8, 0), (0, 7, 0), 1.9, 2.4), "acero"); e.pon(e.bola(c, 5.2), "acero"); e.pon(e.aro(c - np.array((0, 4.6, 0)), 2.6, .6), "laton")
    F = (1 + 5 ** .5) / 2; puntas = [np.array(v, float) for v in ((0, 1, F), (0, 1, -F), (0, -1, F), (0, -1, -F), (1, F, 0), (1, -F, 0), (-1, F, 0), (-1, -F, 0), (F, 0, 1), (F, 0, -1), (-F, 0, 1), (-F, 0, -1), (0, 1.4, 0), (0, .1, -1), (0, .1, 1), (1.4, .35, 0), (-1.4, .35, 0))]
    for v in puntas:
        v = v / np.linalg.norm(v)
        if v[1] < -.8: continue
        e.pon(e.hueso(c + v * 4.4, c + v * 5.1, 1.5, 1.3), "acero2"); e.pon(e.hueso(c + v * 4.8, c + v * 9, 1.3, .1), "filo")
    e.pon(e.bola((0, -20, 0), (1.6, 1.2, 1.6)), "laton")
    return e, dict(madera=MAD2, cuero=M((112, 34, 40), .2, dibujo=CUERO["dibujo"]), acero=M((92, 98, 114), .5, metal=.55, dibujo=usado()), acero2=M((62, 66, 80), .4, metal=.5), filo=ACERO, laton=ORO)

ESCUDOS = (rodela, cometa, roble, pavesina, broquel, adarga, creeper, dragon, lobo, tiburon, pirata, samurai, medusa, kraken, faraon, minotauro, warden, espartano)
MODELOS = {f.__name__: f for f in (*ESCUDOS, larga, sable, ancha, arco_largo, arco_curvo, ballesta_caza, tridente, maza_bridas, lanza, katana, ropera, mandoble, arco_plata, ballesta_repeticion, lucero)}
ARCOS, BALLESTAS = (arco_largo, arco_curvo, arco_plata), (ballesta_caza, ballesta_repeticion)

# --- Cómo se sujetan
def con_tension(f, **mas):
    n = f.__name__
    casos = {n: (f, mas), f"{n}_1": (lambda: f(.35), n), f"{n}_2": (lambda: f(.7), n), f"{n}_3": (lambda: f(1), n)}
    if f in BALLESTAS: casos |= {f"{n}_1": (lambda: f(.5), n), f"{n}_2": (lambda: f(1), n), f"{n}_3": (lambda: f(1, True), n)}
    return casos

SUJETAR = {
    **{f.__name__: (f, dict(base="mano", gira=np.eye(3), escala=.6, alto=36, inclina=(12, 158, 0))) for f in ESCUDOS},
    **{f.__name__: (f, G.espada()) for f in (larga, sable, ancha, maza_bridas, katana, ropera, mandoble, lucero)},
    "tridente": (tridente, G.espada(escala=.7, corre=(2.6, 2.6, 0))),
    "lanza": (lanza, dict(base="lanza", gira=G.Z(45), escala=.56, inclina=(12, 160, 45))),
    **{k: v for f in ARCOS for k, v in con_tension(f, base="arco", gira=G.Z(-45), escala=.56, inclina=(10, 160, 45)).items()},
    **{k: v for f in BALLESTAS for k, v in con_tension(f, base="ballesta", gira=G.Z(45) @ G.VUELTA, escala=.62, inclina=(12, 160, 45), alto=33).items()},
}
#: Las posturas de Minecraft para la lanza, y las del escudo: bajado y en alto, en cada mano.
LANZA = {"thirdperson_righthand": ((5, 270, -40), (0, 2, 2), 1.7), "firstperson_righthand": ((-20, 90, -35), (3.13, 2, .13), 1.36)}
BAJADO = {"thirdperson_righthand": ((0, 90, 0), (10, 6, -4), 1), "thirdperson_lefthand": ((0, 90, 0), (10, 6, 12), 1), "firstperson_righthand": ((0, 180, 5), (-10, 0, -10), 1.25), "firstperson_lefthand": ((0, 180, 5), (10, -1, -10), 1.25)}
EN_ALTO = {"thirdperson_righthand": ((45, 155, 0), (-3.49, 11, -2), 1), "thirdperson_lefthand": ((45, 155, 0), (11.51, 7, 2.5), 1), "firstperson_righthand": ((0, 180, -5), (-15, 3.25, -11), 1.25), "firstperson_lefthand": ((0, 180, -5), (5, 5, -11), 1.25)}
#: Lo que suben en primera persona: son más bajos que el del juego y, sin esto, solo asomaban por el borde de la pantalla.
SUBE = 4
def sujeto(posturas):
    """Los escudos se dibujan mirando hacia el otro lado. En primera persona, algo menores, para que no tapen."""
    return G.como_el_del_juego({n: (g, (t[0], t[1] + SUBE * ("first" in n), t[2]), s) for n, (g, t, s) in posturas.items()}, (-8, -8, -6.6), (.7, .6), G.VUELTA)

def ficha(n):
    m = lambda k: {"type": "minecraft:model", "model": f"calvoscraft:item/arma/{k}", **({"tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xD8DCE4}]} if k in ANILLAS else {})}
    si = lambda propiedad, no, si_: {"type": "minecraft:condition", "property": propiedad, "on_false": no, "on_true": si_}
    if n == "tridente" or n in (f.__name__ for f in ESCUDOS): return si("minecraft:using_item", m(n), m(n + "_1"))
    if n.startswith("arco"): return si("minecraft:using_item", m(n), {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": .05, "fallback": m(n + "_1"), "entries": [{"threshold": .65, "model": m(n + "_2")}, {"threshold": .9, "model": m(n + "_3")}]})
    if n.startswith("ballesta"):
        return {"type": "minecraft:select", "property": "minecraft:charge_type", "cases": [{"when": ["arrow", "rocket"], "model": m(n + "_3")}], "fallback": si("minecraft:using_item", m(n), {"type": "minecraft:range_dispatch", "property": "minecraft:crossbow/pull", "fallback": m(n + "_1"), "entries": [{"threshold": .7, "model": m(n + "_2")}]})}
    return m(n)

ANILLAS = {"larga": (-16.6, 1.4), "sable": (-10.4, 1.6), "ancha": (-9.8, 1.6), "lanza": (6.4, 1.6), "katana": (-18, 1.7), "ropera": (-16.8, 1.4), "mandoble": (-16.6, 1.6)}

def escribir():
    # El mismo camino que las armas exclusivas, con estos modelos.
    G.MODELOS, G.ANILLAS, G.ficha = SUJETAR, ANILLAS, ficha
    G.BASES["lanza"] = LANZA
    G.main()
    sujetar_escudos()
    q = RES / "items/arma/lanza.json"
    q.write_text(json.dumps(json.loads(q.read_text()) | {"swap_animation_scale": 1.95}, separators=(",", ":")) + "\n")

def sujetar_escudos():
    for f in ESCUDOS:
        q = RES / f"models/item/arma/{f.__name__}.json"
        d = json.loads(q.read_text()); d["display"] |= sujeto(BAJADO)
        q.write_text(json.dumps(d, separators=(",", ":")) + "\n")
        G.otra_postura(f.__name__, sujeto(EN_ALTO))


def retrato(n):
    e, p = MODELOS[n]()
    im = e.tallar(p).foto(24, 10, 9)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())

NOMBRES = dict(rodela="Rodela", cometa="Escudo de caballero", roble="Escudo de roble", pavesina="Escudo de torre", broquel="Broquel de bronce", adarga="Adarga", creeper="Creeper", dragon="Dragón", lobo="Lobo de tormenta", tiburon="Tiburón", pirata="Calavera pirata", samurai="Samurái", larga="Espada larga", sable="Sable", ancha="Espada ancha",
               arco_largo="Arco largo", arco_curvo="Arco recurvo", ballesta_caza="Ballesta de caza", tridente="Tridente de bronce", maza_bridas="Maza de acero", lanza="Lanza con pendón",
               medusa="Medusa", kraken="Kraken", faraon="Faraón", minotauro="Minotauro", warden="Warden", espartano="Espartano", katana="Katana", ropera="Espada ropera", mandoble="Mandoble", arco_plata="Arco de plata", ballesta_repeticion="Ballesta de repetición", lucero="Lucero del alba")

if __name__ == "__main__":
    from concurrent.futures import ProcessPoolExecutor

    from PIL import ImageDraw, ImageFont
    if "--foto" not in sys.argv:
        (sujetar_escudos if "--posturas" in sys.argv else escribir)()
        sys.exit()
    quien = sys.argv[3:] or list(MODELOS)
    with ProcessPoolExecutor(4) as f:
        fotos = list(f.map(retrato, quien))
    por, w, h = 3, 420, 470
    H = Image.new("RGB", (w * por, h * -(-len(quien) // por)), (34, 44, 74)); d = ImageDraw.Draw(H)
    letra = ImageFont.truetype(str(Path(__file__).parent / "letras/fredoka.ttf"), 30)
    for i, im in enumerate(fotos):
        x0, y0 = w * (i % por), h * (i // por)
        d.rounded_rectangle((x0 + 10, y0 + 10, x0 + w - 10, y0 + h - 10), 22, fill=(48, 62, 102))
        k = min(340 / im.width, 350 / im.height); im = im.resize((int(im.width * k), int(im.height * k)), Image.Resampling.LANCZOS)
        H.paste(im, (x0 + (w - im.width) // 2, y0 + 30 + (350 - im.height) // 2), im)
        d.text((x0 + w // 2, y0 + h - 48), NOMBRES[quien[i]], font=letra, fill=(255, 255, 255), anchor="mm")
    H.save(sys.argv[2], quality=86)
