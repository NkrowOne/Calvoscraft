#!/usr/bin/env python3
"""Aspectos para armas corrientes: escudo, espada, arco, ballesta, tridente, maza y lanza. Sin habilidad ni luces: se tiene que reconocer el arma.

  python3 herramientas/generar_aspectos.py                          escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_aspectos.py --foto a.png [nombre…]   lámina de prueba, sin abrir el juego

Mismas normas que generar_armas.py: de pie, el mango hacia abajo y la cara hacia z negativa. Después: generar_escaparate.py y generar_bedrock.py. Se venden en juego/Aspectos.java.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import generar_armas as G
from escultor import RES, Escultura, giro
from generar_armas import ACERO, ACERO2, CAJA, CUERO, DADO, M, MAD, MAD2, ORO, ORO2, hoja, mango

CARA = giro(x=90)
ESCUDO = ((-13, -17, -5), (13, 17, 5))
TABLAS = lambda paso: (lambda x, y, z, g: np.where(np.abs((x / paso) % 1 - .5) > .43, .6, 1.) * np.where((y + .7 * np.sin(x * 3)) % 3.1 < .4, .9, 1.))

def xyz(e): return (e.p[..., k] for k in range(3))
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

def _cuerda(e, x, alto, tension):
    """La cuerda, suelta o tensada con su flecha."""
    t = x + 8.2 * tension
    for q in (-1, 1): e.pon(e.hueso((x, q * alto, 0), (t, 0, 0), .42), "cuerda")
    if tension:
        e.pon(e.hueso((t, 0, 0), (t - 15, 0, 0), .42), "flecha"); e.pon(e.hueso((t - 14.6, 0, 0), (t - 17.4, 0, 0), 1.05, .1), "punta")
        for s in (-1, 1): e.pon(e.bola((t - 1.4, s * .8, 0), (1.6, .75, .3), giro(z=-s * 20)), "pluma")
FLECHA = dict(flecha=M((206, 168, 92), .1), punta=ACERO, pluma=M((236, 236, 232), .1))

def arco_largo(tension=0.0):
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(4, 20, 0), (.6, 15.4, 0), (-2, 9.6, 0), (-3.2, 3, 0), (-3.3, 0, 0), (-3.2, -3, 0), (-2, -9.6, 0), (.6, -15.4, 0), (4, -20, 0)]
    e.pon(e.tubo(p, [.55, .85, 1.1, 1.3, 1.35, 1.3, 1.1, .85, .55]), "tejo")
    e.tinta(np.maximum(-np.abs(y) + 17.6, e.d), "asta")
    e.pon(e.hueso((-3.3, -3, 0), (-3.3, 3, 0), 1.6), "cuero")
    for yy in (-3.4, 3.4, -10, 10): e.pon(e.aro((-3.2 if abs(yy) < 5 else -1.9, yy, 0), 1.35, .38), "laton")
    _cuerda(e, 3.8, 19.6, tension)
    return e, dict(**FLECHA, tejo=M((166, 96, 48), .2, dibujo=MAD["dibujo"]), asta=M((232, 218, 184), .25), cuero=M((52, 84, 60), .2, dibujo=CUERO["dibujo"]), laton=ORO, cuerda=M((238, 232, 216), .1))

def arco_curvo(tension=0.0):
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(-1.2, 19.4, 0), (1.8, 18, 0), (2.6, 15, 0), (0, 11, 0), (-3.6, 7.4, 0), (-4.4, 3.8, 0), (-3, 0, 0)]
    r = [.55, .85, 1, 1.25, 1.45, 1.35, 1.2]
    for s in (1, -1): e.pon(e.tubo([(a, b * s, c) for a, b, c in p], r), "laca")
    e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 9) < .9, -1., 1.), e.d), "oro"); e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 13.4) < .5, -1., 1.), e.d), "oro")
    e.tinta(np.maximum(16.8 - np.abs(y), e.d), "asta")
    e.pon(e.tubo([(-3.9, -3, 0), (-3, 0, 0), (-3.9, 3, 0)], [1.6, 1.5, 1.6]), "cuero");
    _cuerda(e, 2.3, 17, tension)
    return e, dict(**FLECHA, laca=M((126, 28, 34), .5), oro=ORO, asta=M((54, 40, 38), .3), cuero=M((44, 34, 36), .2, dibujo=CUERO["dibujo"]), cuerda=M((238, 232, 216), .1))

def ballesta_caza(tension=0.0, cargada=False):
    e = Escultura(((-14, -17, -5), (14, 17, 5)), DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, -2, 0), (1.5, 12.5, 1.3), .4), "madera"); e.pon(e.bloque((0, -13.4, .6), (2, 3.2, 1.7), .8), "madera")
    e.pon(e.bloque((0, -1, -1.3), (.75, 10.6, .4), .1), "laton"); e.pon(e.bloque((0, -3.6, 2.2), (.45, 1.6, 1.2), .3), "acero")
    for yy in (-9.6, 5.4): e.pon(e.bloque((0, yy, 0), (1.9, .8, 1.7), .3), "acero")
    for q in (-1, 1):
        baja = 2.6 * tension; p = [(0, 9, 0), (q * 5, 10 - baja * .3, 0), (q * 9.4, 8 - baja, 0), (q * (12 - .8 * tension), 4.4 - baja * 1.6, 0)]
        e.pon(e.tubo(p, [1.35, 1.15, .95, .6]), "acero"); e.pon(e.bola(p[-1], (1, 1, 1)), "laton"); e.pon(e.hueso(p[-1], (0, 4.4 - 9 * tension if tension else 3.6, -1.5), .3), "cuerda")
        e.pon(e.tubo([(q * 1.4, 7.2, 0), (0, 10, -1.4), (-q * 1.4, 12, 0)], [.45] * 3), "cuerda")
    e.pon(e.aro((0, 13.6, 0), 2.2, .5, CARA), "acero")
    if cargada:
        e.pon(e.hueso((0, -4, -2), (0, 11, -2), .5), "flecha"); e.pon(e.hueso((0, 11, -2), (0, 14.4, -2), 1.05, .1), "punta")
        for s in (-1, 1): e.pon(e.bola((s * .8, -3, -2), (.7, 1.8, .35)), "pluma")
    return e, dict(**FLECHA, madera=M((84, 50, 32), .2, dibujo=MAD["dibujo"]), acero=ACERO2, laton=ORO, cuerda=M((236, 230, 214), .1))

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
def usado(paso=1.0):
    """Arañazos y manchas de un metal que ha visto muchas batallas."""
    def d(x, y, z, g):
        mancha = np.sin(x * .55 + 2 * np.sin(y * .4 + z * .3)) * np.sin(y * .6 + 1.6 * np.sin(z * .5 + x * .3))
        raya = np.abs(np.sin((x * .9 + y * .42) * 1.1 + 3 * np.sin(y * .11))) < .07
        return (1 + .13 * paso * mancha) * np.where(raya & (np.sin(y * .7 + x * .2) > .2), 1.28, 1.)
    return d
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
    # La cabeza, limpia: un dado con cuatro manchas y la cara hundida.
    g = giro(); q = lambda *p: tuple(g @ np.array(p, float) + (0, 0, -5.4))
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

ESCUDOS = (rodela, cometa, roble, pavesina, broquel, adarga, creeper, dragon, lobo, tiburon, pirata, samurai)
MODELOS = {f.__name__: f for f in (*ESCUDOS, larga, sable, ancha, arco_largo, arco_curvo, ballesta_caza, tridente, maza_bridas, lanza)}

# --- Cómo se sujetan
def con_tension(f, **mas):
    n = f.__name__
    casos = {n: (f, mas), f"{n}_1": (lambda: f(.35), n), f"{n}_2": (lambda: f(.7), n), f"{n}_3": (lambda: f(1), n)}
    if f is ballesta_caza: casos |= {f"{n}_1": (lambda: f(.5), n), f"{n}_2": (lambda: f(1), n), f"{n}_3": (lambda: f(1, True), n)}
    return casos

SUJETAR = {
    **{f.__name__: (f, dict(base="mano", gira=np.eye(3), escala=.6, alto=36, inclina=(12, 158, 0))) for f in ESCUDOS},
    **{f.__name__: (f, G.espada()) for f in (larga, sable, ancha, maza_bridas)},
    "tridente": (tridente, G.espada(escala=.7, corre=(2.6, 2.6, 0))),
    "lanza": (lanza, dict(base="lanza", gira=G.Z(45), escala=.56, inclina=(12, 160, 45))),
    **con_tension(arco_largo, base="arco", gira=G.Z(-45), escala=.56, inclina=(10, 160, 45)), **con_tension(arco_curvo, base="arco", gira=G.Z(-45), escala=.56, inclina=(10, 160, 45)),
    **con_tension(ballesta_caza, base="ballesta", gira=G.Z(45) @ G.VUELTA, escala=.62, inclina=(12, 160, 45), alto=33),
}
#: Las posturas de Minecraft para la lanza, y las del escudo: bajado y en alto, en cada mano.
LANZA = {"thirdperson_righthand": ((5, 270, -40), (0, 2, 2), 1.7), "firstperson_righthand": ((-20, 90, -35), (3.13, 2, .13), 1.36)}
BAJADO = {"thirdperson_righthand": ((0, 90, 0), (10, 6, -4), 1), "thirdperson_lefthand": ((0, 90, 0), (10, 6, 12), 1), "firstperson_righthand": ((0, 180, 5), (-10, 0, -10), 1.25), "firstperson_lefthand": ((0, 180, 5), (10, -1, -10), 1.25)}
EN_ALTO = {"thirdperson_righthand": ((45, 155, 0), (-3.49, 11, -2), 1), "thirdperson_lefthand": ((45, 155, 0), (11.51, 7, 2.5), 1), "firstperson_righthand": ((0, 180, -5), (-15, 3.25, -11), 1.25), "firstperson_lefthand": ((0, 180, -5), (5, 5, -11), 1.25)}
#: Los escudos se dibujan mirando hacia el otro lado. En primera persona, algo menores, para que no tapen.
sujeto = lambda posturas: G.como_el_del_juego(posturas, (-8, -8, -6.6), (.7, .6), G.VUELTA)

def ficha(n):
    m = lambda k: {"type": "minecraft:model", "model": f"calvoscraft:item/arma/{k}", **({"tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xD8DCE4}]} if k in ANILLAS else {})}
    si = lambda propiedad, no, si_: {"type": "minecraft:condition", "property": propiedad, "on_false": no, "on_true": si_}
    if n == "tridente" or n in (f.__name__ for f in ESCUDOS): return si("minecraft:using_item", m(n), m(n + "_1"))
    if n.startswith("arco"): return si("minecraft:using_item", m(n), {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": .05, "fallback": m(n + "_1"), "entries": [{"threshold": .65, "model": m(n + "_2")}, {"threshold": .9, "model": m(n + "_3")}]})
    if n == "ballesta_caza":
        return {"type": "minecraft:select", "property": "minecraft:charge_type", "cases": [{"when": ["arrow", "rocket"], "model": m(n + "_3")}], "fallback": si("minecraft:using_item", m(n), {"type": "minecraft:range_dispatch", "property": "minecraft:crossbow/pull", "fallback": m(n + "_1"), "entries": [{"threshold": .7, "model": m(n + "_2")}]})}
    return m(n)

ANILLAS = {"larga": (-16.6, 1.4), "sable": (-10.4, 1.6), "ancha": (-9.8, 1.6), "lanza": (6.4, 1.6)}

def escribir():
    # El mismo camino que las armas exclusivas, con estos modelos.
    G.MODELOS, G.ANILLAS, G.ficha = SUJETAR, ANILLAS, ficha
    G.BASES["lanza"] = LANZA
    G.main()
    for f in ESCUDOS:
        q = RES / f"models/item/arma/{f.__name__}.json"
        d = json.loads(q.read_text()); d["display"] |= sujeto(BAJADO)
        q.write_text(json.dumps(d, separators=(",", ":")) + "\n")
        G.otra_postura(f.__name__, sujeto(EN_ALTO))
    q = RES / "items/arma/lanza.json"
    q.write_text(json.dumps(json.loads(q.read_text()) | {"swap_animation_scale": 1.95}, separators=(",", ":")) + "\n")


def retrato(n):
    e, p = MODELOS[n]()
    im = e.tallar(p).foto(24, 10, 9)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())

NOMBRES = dict(rodela="Rodela", cometa="Escudo de caballero", roble="Escudo de roble", pavesina="Escudo de torre", broquel="Broquel de bronce", adarga="Adarga", creeper="Creeper", dragon="Dragón", lobo="Lobo de tormenta", tiburon="Tiburón", pirata="Calavera pirata", samurai="Samurái", larga="Espada larga", sable="Sable", ancha="Espada ancha",
               arco_largo="Arco largo", arco_curvo="Arco recurvo", ballesta_caza="Ballesta de caza", tridente="Tridente de bronce", maza_bridas="Maza de acero", lanza="Lanza con pendón")

if __name__ == "__main__":
    from concurrent.futures import ProcessPoolExecutor

    from PIL import ImageDraw, ImageFont
    if "--foto" not in sys.argv:
        escribir()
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
