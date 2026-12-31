#!/usr/bin/env python3
"""Aspectos para armas corrientes: escudo, espada, arco, ballesta, tridente, maza y lanza. Sin habilidad ni luces: se tiene que reconocer el arma.

  python3 herramientas/generar_aspectos.py --foto a.png [nombre…]   lámina de prueba, sin abrir el juego

Mismas normas que generar_armas.py: de pie, el mango hacia abajo y la cara hacia z negativa.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import generar_armas as G
from escultor import Escultura, giro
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
    fondo = -2.6 * np.sqrt(np.clip(1 - (r / 12) ** 2, 0, 1)) + 1.2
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

def _arco(e, puntos, radios, m, cuerda):
    e.pon(e.tubo(puntos, radios), m); e.pon(e.hueso(cuerda[0], cuerda[1], .42), "cuerda")

def arco_largo():
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(4, 20, 0), (.6, 15.4, 0), (-2, 9.6, 0), (-3.2, 3, 0), (-3.3, 0, 0), (-3.2, -3, 0), (-2, -9.6, 0), (.6, -15.4, 0), (4, -20, 0)]
    _arco(e, p, [.55, .85, 1.1, 1.3, 1.35, 1.3, 1.1, .85, .55], "tejo", ((3.8, 19.6, 0), (3.8, -19.6, 0)))
    e.tinta(np.maximum(-np.abs(y) + 17.6, e.d), "asta")
    e.pon(e.hueso((-3.3, -3, 0), (-3.3, 3, 0), 1.6), "cuero")
    for yy in (-3.4, 3.4, -10, 10): e.pon(e.aro((-3.2 if abs(yy) < 5 else -1.9, yy, 0), 1.35, .38), "laton")
    return e, dict(tejo=M((166, 96, 48), .2, dibujo=MAD["dibujo"]), asta=M((232, 218, 184), .25), cuero=M((52, 84, 60), .2, dibujo=CUERO["dibujo"]), laton=ORO, cuerda=M((238, 232, 216), .1))

def arco_curvo():
    e = Escultura(CAJA, DADO); x, y, z = xyz(e)
    p = [(-1.2, 19.4, 0), (1.8, 18, 0), (2.6, 15, 0), (0, 11, 0), (-3.6, 7.4, 0), (-4.4, 3.8, 0), (-3, 0, 0)]
    r = [.55, .85, 1, 1.25, 1.45, 1.35, 1.2]
    for s in (1, -1): e.pon(e.tubo([(a, b * s, c) for a, b, c in p], r), "laca")
    e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 9) < .9, -1., 1.), e.d), "oro"); e.tinta(np.maximum(np.where(np.abs(np.abs(y) - 13.4) < .5, -1., 1.), e.d), "oro")
    e.tinta(np.maximum(16.8 - np.abs(y), e.d), "asta")
    e.pon(e.tubo([(-3.9, -3, 0), (-3, 0, 0), (-3.9, 3, 0)], [1.6, 1.5, 1.6]), "cuero"); e.pon(e.hueso((2.3, 17, 0), (2.3, -17, 0), .42), "cuerda")
    return e, dict(laca=M((126, 28, 34), .5), oro=ORO, asta=M((54, 40, 38), .3), cuero=M((44, 34, 36), .2, dibujo=CUERO["dibujo"]), cuerda=M((238, 232, 216), .1))

def ballesta_caza():
    e = Escultura(((-14, -17, -5), (14, 17, 5)), DADO); x, y, z = xyz(e)
    e.pon(e.bloque((0, -2, 0), (1.5, 12.5, 1.3), .4), "madera"); e.pon(e.bloque((0, -13.4, .6), (2, 3.2, 1.7), .8), "madera")
    e.pon(e.bloque((0, -1, -1.3), (.75, 10.6, .4), .1), "laton"); e.pon(e.bloque((0, -3.6, 2.2), (.45, 1.6, 1.2), .3), "acero")
    for yy in (-9.6, 5.4): e.pon(e.bloque((0, yy, 0), (1.9, .8, 1.7), .3), "acero")
    for q in (-1, 1):
        p = [(0, 9, 0), (q * 5, 10, 0), (q * 9.4, 8, 0), (q * 12, 4.4, 0)]
        e.pon(e.tubo(p, [1.35, 1.15, .95, .6]), "acero"); e.pon(e.bola(p[-1], (1, 1, 1)), "laton"); e.pon(e.hueso(p[-1], (0, 3.6, -1.5), .3), "cuerda")
        e.pon(e.tubo([(q * 1.4, 7.2, 0), (0, 10, -1.4), (-q * 1.4, 12, 0)], [.45] * 3), "cuerda")
    e.pon(e.aro((0, 13.6, 0), 2.2, .5, CARA), "acero")
    return e, dict(madera=M((84, 50, 32), .2, dibujo=MAD["dibujo"]), acero=ACERO2, laton=ORO, cuerda=M((236, 230, 214), .1))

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

MODELOS = {f.__name__: f for f in (rodela, cometa, roble, pavesina, broquel, adarga, larga, sable, ancha, arco_largo, arco_curvo, ballesta_caza, tridente, maza_bridas, lanza)}

def retrato(n):
    e, p = MODELOS[n]()
    im = e.tallar(p).foto(24, 10, 9)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())

NOMBRES = dict(rodela="Rodela", cometa="Escudo de caballero", roble="Escudo de roble", pavesina="Escudo de torre", broquel="Broquel de bronce", adarga="Adarga", larga="Espada larga", sable="Sable", ancha="Espada ancha",
               arco_largo="Arco largo", arco_curvo="Arco recurvo", ballesta_caza="Ballesta de caza", tridente="Tridente de bronce", maza_bridas="Maza de acero", lanza="Lanza con pendón")

if __name__ == "__main__":
    from concurrent.futures import ProcessPoolExecutor

    from PIL import ImageDraw, ImageFont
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
