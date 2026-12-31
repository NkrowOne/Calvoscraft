#!/usr/bin/env python3
"""Aspectos para espadas y picos, uno por material. Solo cambian el dibujo: ni daño, ni velocidad, ni durabilidad. Se consiguen con cupones.

  python3 herramientas/generar_aspectos_cupones.py                          escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_aspectos_cupones.py --foto a.png [nombre…]   lámina de prueba, sin abrir el juego

Mismas normas que generar_armas.py: de pie, el mango hacia abajo y la cara hacia z negativa. Después: generar_escaparate.py y generar_bedrock.py. Se venden en juego/Aspectos.java.
Cada familia se reconoce por el color de su material, para que en un combate se sepa qué lleva el otro.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import escultor
import generar_armas as G
from escultor import Escultura, giro
from generar_armas import ACERO, ACERO2, CAJA, CARA, CUERO, DADO, M, hoja, mango, usado, xyz

CAJA_ESPADA, CAJA_PICO = ((-11, -21, -6), (11, 21, 6)), ((-15, -21, -7), (15, 21, 6))
NEGRO = M((18, 17, 22), .1)


def veta(ancho=1.5, hondo=.72):
    return lambda x, y, z, g: np.where((x * .9 + .8 * np.sin(y * .45 + z * .6)) % ancho < ancho * .24, hondo, 1.) * (1 + .08 * np.sin(y * .8 + x * 2))


def lamina(e, h, m, suave=0.0):
    e.pon(h, m, suave)


def cresta(e, h0=2.4, g0=1.5, largo=13.6, y0=13.6, cae=.034, punta=.62, lado=0):
    """La cabeza de un pico: un arco con filo que se afina hacia las dos puntas. lado: solo la de ese lado."""
    x, y, z = xyz(e)
    t = np.clip(np.abs(x) / largo, 0, 1)
    h, g, yc = h0 * (1 - t) ** punta, g0 * (1 - .72 * t), y0 - cae * x * x
    d = np.maximum((np.abs(y - yc) / np.maximum(h, .02) + np.abs(z) / np.maximum(g, .02) - 1) * np.minimum(np.maximum(h, .02), g) * .7, np.abs(x) - largo)
    return d if not lado else np.maximum(d, -lado * x)


def pluma(e, de, a, r, z=0.0, grueso=.5):
    """Una pluma o lámina plana, del nacimiento a la punta."""
    x, y, zz = xyz(e)
    u = np.array(a, float) - np.array(de, float)
    L = np.hypot(*u)
    u /= L
    t, w = (x - de[0]) * u[0] + (y - de[1]) * u[1], (x - de[0]) * -u[1] + (y - de[1]) * u[0]
    an = r * np.clip(t / L * 5 + .5, 0, 1) * np.clip((1 - t / L) * 2.4, 0, 1) ** .6
    return np.maximum(np.maximum(np.abs(w) - an, np.maximum(-t, t - L)), np.abs(zz - z) - grueso)


# --- Madera: el bosque ------------------------------------------------------------------------------------------------
BOSQUE = dict(raiz=M((116, 76, 44), .15, dibujo=veta(1.7, .62)), raiz2=M((74, 47, 30), .12, dibujo=veta(1.4, .7)), savia=M((150, 255, 110), 0, luz=True), hoja=M((86, 158, 58), .2, dibujo=lambda x, y, z, g: 1 + .16 * np.sin(x * 3.1 + y * 2.3)), hoja2=M((132, 196, 74), .2), seta=M((214, 62, 48), .35), lunar=M((250, 240, 222), .1), cuero=M((70, 88, 48), .15, dibujo=CUERO["dibujo"]))


def _hoja(e, p, g, r=1.7, m="hoja", vuelta=0):
    e.pon(e.bola(p, (r, r * .5, .42), giro(z=g, y=vuelta)), m)


def bosque_espada():
    """Tres raíces que se trenzan hasta hacer la hoja, con la savia encendida por dentro."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    e.pon(hoja(e, -8, 20.6, 2.5, 2.1, .8, 9), "savia")
    n = 40
    for k in range(3):
        s = np.linspace(0, 1, n)
        a = s * 6.4 + k * 2 * np.pi / 3
        an = 2.15 * (1 - s) ** .5 * (.8 + .3 * np.sin(s * 9 + k))
        p = np.stack((np.sin(a) * an * 1.25, -8 + 28.4 * s, np.cos(a) * an * .62), -1)
        e.pon(e.tubo(list(p), list(np.linspace(1.35, .3, n))), "raiz" if k else "raiz2", .15)
    # Espinas que hacen de filo.
    for yy, q, L in ((-3, 1, 2.8), (0.5, -1, 3.0), (4, 1, 2.8), (7.5, -1, 2.5), (11, 1, 2.1), (14, -1, 1.6)):
        e.pon(e.hueso((q * 1.2, yy, 0), (q * (1.6 + L), yy + 2.7, 0), .85, .1), "raiz")
    # La guarda: dos ramas con hojas.
    for q in (-1, 1):
        e.pon(e.tubo([(0, -8.6, 0), (q * 3.4, -9, 0), (q * 6.6, -7, 0), (q * 8.2, -3.6, 0)], [1.5, 1.2, .9, .3]), "raiz2", .3)
        e.pon(e.tubo([(q * 5, -8.2, 0), (q * 7.4, -9.4, 0), (q * 9.4, -8.6, 0)], [.8, .55, .15]), "raiz2", .2)
        for a, b, g, m in ((8.4, -2.6, 58, "hoja"), (7, -5, 20, "hoja2"), (9.4, -7.6, 30, "hoja")):
            _hoja(e, (q * a, b, -.5), q * g, 1.8, m)
    e.pon(e.bola((0, -8.6, -.9), (1.35, 1.35, 1.1)), "savia")
    e.pon(e.aro((0, -8.6, -.9), 1.5, .5, CARA), "raiz")
    e.pon(e.tubo([(0, -17.6, 0), (.3, -14, 0), (0, -9.4, 0)], [.95, 1.15, 1.1]), "cuero")
    e.pon(e.tubo([(0, -17.4, 0), (.7, -18.9, 0), (-.5, -20.2, 0)], [1.45, 1.1, .3]), "raiz2", .3)
    _hoja(e, (1.6, -17.4, -.8), 24, 1.5, "hoja2")
    return e, BOSQUE


def bosque_pico():
    """La cabeza es una cornamenta de ramas; una seta crece en el nudo."""
    e = Escultura(CAJA_PICO, DADO)
    e.pon(e.tubo([(0, -20.4, 0), (.4, -12, 0), (-.4, -3, 0), (0, 6, 0), (0, 13, 0)], [.8, 1.0, 1.05, 1.15, 1.6]), "raiz2")
    p = [np.array((np.sin(s * 9) * 1.35, -7 + 18 * s, np.cos(s * 9) * 1.3)) for s in np.linspace(0, 1, 30)]
    e.pon(e.tubo(p, [.42] * 30), "raiz")
    for q in (-1, 1):
        e.pon(e.tubo([(0, 13, 0), (q * 4, 14.6, 0), (q * 8.4, 13.2, 0), (q * 11.6, 9.8, 0), (q * 13.2, 5.6, 0)], [2.2, 1.85, 1.5, 1.05, .12]), "raiz", .3)
        e.pon(e.tubo([(q * 3.6, 14.6, 0), (q * 5, 17.4, 0), (q * 7.6, 19, 0)], [1.1, .8, .15]), "raiz", .3)
        e.pon(e.tubo([(q * 7.6, 13.6, 0), (q * 9.8, 15.4, 0), (q * 12.4, 15.6, 0)], [.95, .7, .12]), "raiz", .3)
        for a, b, g, m in ((7.4, 19, 40, "hoja2"), (12.2, 15.8, 12, "hoja"), (5.4, 11.8, -40, "hoja"), (3.4, 17.4, 70, "hoja")):
            _hoja(e, (q * a, b, -.7), q * g, 1.7, m)
    x, y, z = xyz(e)
    e.tinta(np.maximum(np.abs(y - 14.4 + .028 * x * x + .5 * np.sin(x * 1.5)) - .42, np.maximum(np.abs(x) - 9.5, np.maximum(e.d, z + .3))), "savia")
    e.pon(e.bola((0, 13.4, 0), (2.5, 2.6, 2.1)), "raiz2", .4)
    e.pon(e.bola((0, 13.4, -1.7), (1.25, 1.4, .8)), "savia")
    # La seta.
    e.pon(e.hueso((1.2, 15.4, -.6), (1.7, 17.6, -.8), .6), "lunar")
    e.pon(np.maximum(e.bola((1.8, 17.6, -.8), (2.1, 1.7, 1.9)), 17.3 - y), "seta")
    for a, b, c in ((1.1, 18.6, -2.0), (2.7, 18.2, -2.2), (1.9, 19.2, -1.2)):
        e.pon(e.bola((a, b, c), .42), "lunar")
    e.pon(e.hueso((0, -17, 0), (.3, -10, 0), 1.3), "cuero")
    return e, BOSQUE


# --- Piedra: las runas ------------------------------------------------------------------------------------------------
RUNAS = dict(losa=M((112, 118, 128), .12, dibujo=lambda x, y, z, g: 1 + .13 * np.sin(x * 1.9 + 3 * np.sin(y * .7)) * np.sin(y * 1.3 + z)), losa2=M((74, 80, 92), .12, dibujo=lambda x, y, z, g: 1 + .13 * np.sin(x * 2.3 + 2 * np.sin(y * .9)) * np.sin(y * 1.1 + z)), runa=M((90, 220, 255), 0, luz=True), musgo=M((92, 132, 70), .05), cuerda=M((176, 138, 86), .1, dibujo=CUERO["dibujo"]), cuero=M((60, 58, 66), .15, dibujo=CUERO["dibujo"]))


def _signo(x, y, cx, cy, cual, k=1.0):
    """Un signo inventado de trazos rectos."""
    trazos = {0: ((0, -1.7, 0, 1.7), (0, 1.7, 1.2, .5), (0, .3, 1.2, -.9)), 1: ((-1, -1.6, 0, 1.7), (0, 1.7, 1, -1.6), (-.6, -.2, .6, -.2)), 2: ((0, -1.7, 0, 1.7), (-1.1, .7, 0, 1.7), (1.1, .7, 0, 1.7)), 3: ((-1, 1.6, 1, 0), (1, 0, -1, -1.6))}[cual]
    d = 0 * x + 9
    for a, b, c, f in trazos:
        p, u = np.array((cx + a * k, cy + b * k)), np.array(((c - a) * k, (f - b) * k))
        t = np.clip(((x - p[0]) * u[0] + (y - p[1]) * u[1]) / (u @ u), 0, 1)
        d = np.minimum(d, np.hypot(x - p[0] - t * u[0], y - p[1] - t * u[1]))
    return d - .3


def runas_espada():
    """Losas partidas que flotan alrededor de un filo de luz."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    e.pon(hoja(e, -7, 20.4, 1.2, 1.0, .5, 6), "runa")
    cortes = ((-7, -.9, 3.3, 3.6, -4), (.1, 6.0, 3.6, 3.4, 3), (7.0, 12.4, 3.3, 2.9, -3))
    for k, (a, b, w0, w1, g) in enumerate(cortes):
        t = np.clip((y - a) / (b - a), 0, 1)
        borde = a + np.tan(np.radians(g)) * x
        techo = b + np.tan(np.radians(-g * 1.6)) * x
        w = w0 + (w1 - w0) * t + .25 * np.sin(y * 1.7 + k)
        d = np.maximum(np.maximum((np.abs(x) - w) * .9 + np.abs(z) * .55 - .5, np.abs(z) - 1.35), np.maximum(borde - y, y - techo))
        e.pon(d, "losa" if k % 2 == 0 else "losa2")
        e.tinta(np.maximum(_signo(x, y, 0, (a + b) / 2, k), np.maximum(e.d, np.abs(np.abs(z) - 1.5) - .7)), "runa")
    t = np.clip((20.8 - y) / 7.6, 0, 1)
    e.pon(np.maximum(np.maximum((np.abs(x) - 2.9 * t ** .8) * .8 + np.abs(z) * .5 - .3, np.abs(z) - 1.25), np.maximum(13.4 - .12 * x - y, y - 20.8)), "losa")
    for q, yy, s in ((-1, 2, 1.0), (1, -3, .9), (1, 9.4, .85), (-1, 11.5, .7)):
        e.pon(e.bloque((q * 5.2, yy, 0), (s, s * 1.15, s * .8), .1, giro(z=q * 28, y=20)), "losa2")
    e.pon(e.bloque((0, -8.8, 0), (6.6, 1.35, 1.9), .3), "losa2")
    for q in (-1, 1):
        e.pon(e.bloque((q * 6.4, -8.3, 0), (1.5, 2.2, 2.1), .3), "losa")
        e.tinta(np.maximum(_signo(x, y, q * 6.4, -8.3, 3 if q > 0 else 2, .75), np.maximum(e.d, z + 1.4)), "runa")
    e.tinta(np.maximum(np.maximum(-7.7 - y, np.sin(x * 2.2) * .5 - .1), np.maximum(e.d, np.abs(y + 7.4) - 1)), "musgo")
    mango(e, -17.4, -9.6, 1.05)
    for yy in (-11, -13.6, -16.2):
        e.pon(e.aro((0, yy, 0), 1.05, .4), "cuerda")
    e.pon(e.bloque((0, -18.8, 0), (1.9, 1.7, 1.7), .4, giro(z=45)), "losa")
    e.pon(e.bola((0, -18.8, -1.7), (.8, .8, .5)), "runa")
    return e, RUNAS


def runas_pico():
    """Dos lascas atadas con cuerda; una luz las mantiene unidas."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.4, 0), (0, 16.6, 0), 1.0), "madera")
    e.pon(np.maximum(cresta(e, 1.2, .8, 11, 13.4, .03), np.abs(x) - 9), "runa")
    for q in (-1, 1):
        for a, b, h, m in ((1.6, 6.6, 3.3, "losa"), (7.4, 11.2, 2.6, "losa2")):
            t = np.clip((q * x - a) / (b - a), 0, 1)
            yc = 13.6 - .034 * x * x
            alto = h * (1 - .22 * t) + .25 * np.sin(x * 2)
            e.pon(np.maximum(np.maximum((np.abs(y - yc) - alto) * .85 + np.abs(z) * .5 - .4, np.abs(z) - 1.7 + .05 * np.abs(x)), np.maximum(a - q * x + .12 * (y - yc), q * x - b - .1 * (y - yc))), m)
        t = np.clip((14.6 - q * x) / 2.9, 0, 1)
        yc = 13.6 - .034 * x * x
        e.pon(np.maximum(np.maximum((np.abs(y - yc + .8) - 2.0 * t) * .8 + np.abs(z) * .5 - .2, np.abs(z) - 1.1), 11.9 - q * x), "losa")
        e.tinta(np.maximum(_signo(x, y, q * 4.1, 13.1, 0 if q < 0 else 1, .95), np.maximum(e.d, np.abs(np.abs(z) - 1.6) - .8)), "runa")
        e.tinta(np.maximum(_signo(x, y, q * 9.3, 10.7, 3, .62), np.maximum(e.d, np.abs(np.abs(z) - 1.4) - .8)), "runa")
    e.pon(e.bloque((0, 13.4, 0), (1.7, 3.6, 2.2), .4), "losa2")
    for k in range(4):
        e.pon(e.aro((0, 10.6 + k * 1.75, 0), 2.35, .5, giro(z=(-1) ** k * 13)), "cuerda")
    e.pon(e.tubo([(1.6, 10.6, -1.6), (2.3, 8.4, -1.4), (1.7, 6.4, -1.2)], [.5, .45, .6]), "cuerda")
    e.pon(e.bloque((0, 18.6, 0), (1.5, 1.3, 1.3), .2, giro(z=45)), "runa")
    e.pon(e.hueso((0, -17.6, 0), (0, -10, 0), 1.3), "cuero")
    for yy in (-9.6, -18):
        e.pon(e.aro((0, yy, 0), 1.2, .45), "cuerda")
    return e, dict(**RUNAS, madera=M((92, 70, 56), .12, dibujo=veta()))


# --- Cobre: el relojero -----------------------------------------------------------------------------------------------
VERDIN = lambda x, y, z, g: np.where((np.sin(x * .9 + 2 * np.sin(y * .5)) * np.sin(y * .8 + z) > .42)[:, None], np.array((86, 168, 142)), np.array((212, 118, 66)))
RELOJ = dict(cobre=M((212, 118, 66), .55, metal=.55, dibujo=usado(.7), patina=(66, 120, 104)), verdin=dict(c=(255, 255, 255), brillo=.4, metal=.45, dibujo=VERDIN), bronce=M((168, 116, 50), .55, metal=.6, dibujo=usado(.8), patina=(62, 40, 26)), laton=M((236, 186, 86), .6, metal=.6), acero=M((88, 92, 104), .5, metal=.6), esfera=M((250, 240, 214), .3), aguja=NEGRO, luz=M((255, 196, 90), 0, luz=True), cuero=M((92, 52, 38), .2, dibujo=CUERO["dibujo"]))


def engranaje(e, c, r, dientes, medio, m, eje=None, fase=0.0, radios=5):
    """Una rueda dentada de cara, con radios y agujeros."""
    x, y, z = xyz(e)
    X, Y = x - c[0], y - c[1]
    rr, a = np.hypot(X, Y), np.arctan2(Y, X) + fase
    borde = r + np.clip(np.sin(a * dientes) * 2.4, -.5, .5) * .95
    d = np.maximum((rr - borde) * .8, np.abs(z - c[2]) - medio)
    hueco = np.maximum(np.abs(rr - r * .52) - r * .2, -(np.abs(np.sin(a * radios / 2)) - .32) * r * .5)
    e.pon(np.maximum(d, -hueco) if radios else d, m)
    if eje:
        e.pon(e.bola((c[0], c[1], c[2] - medio), (r * .27, r * .27, .6)), eje)


def reloj_espada():
    """Hoja de cobre con ruedas dentadas a la vista y un reloj en la guarda."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    h = hoja(e, -5.4, 20.8, 3.6, 3.0, 1.15, 5)
    e.pon(h, "verdin")
    # El hueco de la maquinaria, con fondo oscuro.
    caja = np.maximum(np.abs(x) - 1.9, np.abs(y - 5.6) - 8.2)
    e.quita(np.maximum(caja, .35 - np.abs(z)))
    e.tinta(np.maximum(caja, e.d), "acero")
    for a, b, r in ((-.3, -.4, 1.75), (.35, 3.5, 1.9), (-.35, 7.5, 1.8), (.3, 11.3, 1.6)):
        for c in (-.7, .7):
            engranaje(e, (a, b, c), r - .3, 8, .3, "laton", None, b, 0)
            e.pon(e.bola((a, b, c * 1.5), (.5, .5, .3)), "acero")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 2.2, -8.4, 0), (q * 5.2, -8.8, 0), (q * 8.2, -7.4, 0), (q * 9.6, -4.4, 0)], [1.35, 1.15, .9, .2]), "bronce")
        engranaje(e, (q * 6.2, -8.4, -.2), 1.7, 8, 1.1, "laton", "acero", .2, 0)
    engranaje(e, (0, -8.4, .4), 4.2, 12, 1.0, "bronce", None, 0, 0)
    e.pon(e.disco((0, -8.4, -1.0), 3.1, .5, .1, CARA), "esfera")
    e.pon(e.aro((0, -8.4, -1.4), 3.05, .5, CARA), "laton")
    r, a = np.hypot(x, y + 8.4), np.arctan2(y + 8.4, x)
    e.tinta(np.maximum(np.maximum(np.abs(r - 2.2) - .35, np.abs(((a / (np.pi / 2)) + .5) % 1 - .5) * 3.4 - .4), np.maximum(e.d, z + 1.0)), "aguja")
    e.pon(e.hueso((0, -8.4, -1.6), (0, -6.4, -1.6), .32), "aguja")
    e.pon(e.hueso((0, -8.4, -1.6), (1.4, -9.2, -1.6), .32), "aguja")
    e.pon(e.hueso((0, -18, 0), (0, -12, 0), 1.0), "cuero")
    for yy in (-13.4, -15.2, -17):
        e.pon(e.aro((0, yy, 0), 1.0, .4), "laton")
    engranaje(e, (0, -19.2, 0), 1.7, 8, .8, "bronce", "laton", .2, 0)
    return e, RELOJ


def reloj_pico():
    """Una rueda dentada mueve las dos puntas de cobre."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.4, 0), (0, 12, 0), 1.05), "madera")
    for yy in (-8.6, 5.6, 7.4):
        e.pon(e.aro((0, yy, 0), 1.1, .5), "laton")
    e.pon(cresta(e, 3.4, 1.7, 14.6, 14.0, .032, .38), "verdin")
    yc = 14.0 - .032 * x * x
    for q in (-1, 1):
        # Una biela a cada lado y tres remaches.
        e.pon(e.hueso((q * 3.4, 13.2, -1.5), (q * 9.6, 11.0, -1.0), .6), "acero")
        for a in (6.4, 9.8):
            e.pon(e.bola((q * a, 14.4 - .036 * a * a - 1.0, -1.5), (.95, .95, .6)), "laton")
    engranaje(e, (0, 13.8, -.2), 4.6, 10, 1.9, "bronce", None, .16, 0)
    r = np.hypot(x, y - 13.8)
    e.pon(np.maximum(np.maximum(np.abs(r - 3.3) - .65, np.abs(z + .2) - 2.4), 0 * x - 9), "laton")
    e.pon(e.disco((0, 13.8, -.2), 1.5, 2.6, .3, CARA), "acero")
    e.pon(e.bola((0, 13.8, -2.6), (1.0, 1.0, .6)), "luz")
    e.pon(e.hueso((0, -17.8, 0), (0, -10.4, 0), 1.35), "cuero")
    engranaje(e, (0, -19.2, 0), 1.7, 8, .9, "laton", "bronce", 0, 0)
    return e, dict(**RELOJ, madera=M((74, 48, 36), .15, dibujo=veta()))


# --- Hierro: el cuervo ------------------------------------------------------------------------------------------------
PLUMAS = lambda x, y, z, g: np.where((y + np.abs(x) * .7) % 1.5 < .38, .62, 1.06)
CUERVO = dict(acero=ACERO, canal=ACERO2, filo=M((226, 234, 244), .7, metal=.5), pluma=M((62, 68, 84), .5, metal=.5, dibujo=PLUMAS), pluma2=M((112, 122, 142), .5, metal=.55, dibujo=PLUMAS), pluma3=M((176, 186, 204), .55, metal=.55, dibujo=PLUMAS), pico=M((206, 214, 226), .65, metal=.6), ojo=M((255, 74, 60), 0, luz=True), negro=NEGRO, cuero=M((44, 42, 52), .2, dibujo=CUERO["dibujo"]))


def cuervo_espada():
    """Las alas abiertas hacen de guarda y la cabeza sujeta la hoja."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    h = hoja(e, -5, 20.8, 3.1, 2.6, 1.0, 7.5)
    # Mellas en forma de pluma, a los dos lados del filo.
    for k, yy in enumerate((0, 4, 8, 12)):
        for q in (-1, 1):
            h = np.maximum(h, -np.maximum(np.abs((y - yy) - (q * x - 1.4) * 1.3) - .42, 1.6 - q * x))
    e.pon(h, "acero")
    e.tinta(np.maximum(np.maximum(np.abs(x) - .5, np.maximum(-5 - y, y - 15)), e.d), "canal")
    e.tinta(np.maximum(np.where((np.abs(x) < 2.6) & (y > 13.6 + np.abs(x)), -1., 1.), e.d), "filo")
    for q in (-1, 1):
        # Tres filas de plumas.
        for n, (m, zz, puntas) in enumerate((("pluma", .5, ((9.8, .8, 1.5), (9.9, -2.6, 1.5), (9.0, -5.8, 1.4), (7.4, -8.6, 1.3), (5.4, -10.8, 1.2))), ("pluma2", -.4, ((8, -1.2, 1.3), (7.8, -4.4, 1.3), (6.6, -7.2, 1.2), (4.8, -9.2, 1.1))), ("pluma3", -1.2, ((5.8, -3.2, 1.2), (5.4, -5.8, 1.1), (4, -7.8, 1.0))))):
            for a, b, r in puntas:
                e.pon(pluma(e, (q * 1.0, -6.4), (q * a, b), r, zz, .55), m)
        e.pon(e.tubo([(q * .8, -6, -.6), (q * 4.2, -3.6, -.6), (q * 7.4, -.6, -.2), (q * 9.6, 1.6, 0)], [1.3, 1.1, .8, .25]), "pluma")
    # Cabeza de frente: la cresta sobre la hoja y el pico hacia abajo.
    e.pon(e.bola((0, -5.8, -1.0), (2.7, 2.6, 2.4)), "pluma")
    for a, b in ((0, 1.2), (-1.5, .2), (1.5, .2)):
        e.pon(pluma(e, (a * .7, -5), (a * 1.3, b), .95, -1.3, .7), "pluma")
    e.pon(e.tubo([(0, -5.6, -2.8), (0, -7.2, -3.9), (0, -9.4, -3.6), (0, -10.6, -2.8)], [1.35, 1.2, .8, .15]), "pico", .1)
    for q in (-1, 1):
        e.pon(e.bola((q * 1.5, -5.3, -2.75), (.75, .65, .6)), "ojo")
        e.pon(e.hueso((q * .5, -4.7, -3.3), (q * 2.6, -3.7, -2.2), .5), "pluma")
    mango(e, -17, -9, 1.0)
    for yy in (-11.6, -13.4, -15.2):
        e.pon(e.aro((0, yy, 0), 1.0, .4), "pluma3")
    # Garra que cierra el pomo.
    e.pon(e.bola((0, -18.7, 0), (1.35, 1.35, 1.35)), "ojo")
    for a in (0, 120, 240):
        s, c = np.sin(np.radians(a)), np.cos(np.radians(a))
        e.pon(e.tubo([(0, -17, 0), (1.7 * s, -17.9, -1.7 * c), (1.5 * s, -19.6, -1.5 * c), (.5 * s, -20.7, -.5 * c)], [.8, .55, .45, .2]), "pluma2")
    return e, CUERVO


def cuervo_pico():
    """Un cuervo de acero: el pico es su pico y detrás van las alas."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.4, 0), (0, 11, 0), .95), "asta")
    for yy in (-8.4, 6.4, 8):
        e.pon(e.aro((0, yy, 0), 1.0, .42), "pluma3")
    # Plumas: hacia la derecha y abajo, cada fila más corta.
    for m, zz, puntas in (("pluma", 0, ((14.4, 13.2, 1.7), (14.2, 10, 1.7), (13, 6.8, 1.6), (10.6, 4.4, 1.5))), ("pluma2", 1.1, ((11.4, 13.6, 1.4), (11, 10.8, 1.4), (9.6, 8, 1.3))), ("pluma2", -1.1, ((11.4, 13.6, 1.4), (11, 10.8, 1.4), (9.6, 8, 1.3))), ("pluma3", -1.9, ((8, 13.8, 1.2), (7.6, 11.4, 1.2), (6.4, 9.4, 1.1))), ("pluma3", 1.9, ((8, 13.8, 1.2), (7.6, 11.4, 1.2), (6.4, 9.4, 1.1)))):
        for a, b, r in puntas:
            e.pon(pluma(e, (.6, 14.4), (a, b), r, zz, .55), m)
    e.pon(e.tubo([(-1, 14.6, 0), (4, 15.8, 0), (9, 15.6, 0), (14, 14, 0)], [2.6, 1.7, 1.1, .2]), "pluma", .4)
    # Cabeza y pico.
    e.pon(e.bola((-2, 14, 0), (3.9, 3.6, 3.0)), "pluma", .5)
    e.pon(e.tubo([(-3.6, 14.6, 0), (-7.4, 14.2, 0), (-11.2, 11.8, 0), (-13.8, 7.2, 0)], [2.35, 2.0, 1.35, .15]), "pico", .2)
    e.pon(e.tubo([(-3.8, 12.2, 0), (-7, 11.6, 0), (-9.4, 9.6, 0)], [1.5, 1.05, .2]), "pico2")
    e.tinta(np.maximum(np.abs(y - 12.9 + .045 * (x + 4) ** 2) - .3, np.maximum(np.maximum(x + 4.2, -10 - x), e.d)), "negro")
    for s in (-1, 1):
        e.pon(e.bola((-3.4, 15.2, s * 2.55), (.95, .95, .55)), "ojo")
        e.pon(e.hueso((-5.2, 15.9, s * 2.2), (-1.4, 16.4, s * 2.5), .55), "pluma")
        e.pon(e.bola((-6.4, 14.9, s * 1.65), (.55, .35, .4)), "negro")
    for a, b in ((-2.6, 19), (-.4, 19.6), (1.8, 19)):
        e.pon(e.hueso((a * .4 - .6, 16.4, 0), (a + 1.2, b, 0), .95, .12), "pluma")
    e.pon(e.hueso((0, -17.6, 0), (0, -10, 0), 1.25), "cuero")
    e.pon(e.hueso((0, -19, 0), (0, -20.8, 0), 1.2, .3), "pico")
    return e, dict(**CUERVO, asta=M((58, 50, 56), .2, dibujo=veta()), pico2=M((140, 150, 168), .55, metal=.6))


# --- Oro: el faraón ---------------------------------------------------------------------------------------------------
SOL = dict(oro=M((244, 192, 74), .6, metal=.6, dibujo=usado(.4), patina=(150, 88, 26)), oro2=M((186, 124, 40), .45, metal=.6), filo=M((255, 232, 158), .7, metal=.4), lapis=M((32, 70, 172), .45), turquesa=M((44, 190, 182), .5), rubi=M((255, 70, 60), 0, luz=True), negro=NEGRO, cuero=dict(c=(255, 255, 255), brillo=.25, dibujo=lambda x, y, z, g: np.where((y % 2.2 < 1.1)[:, None], np.array((34, 66, 158)), np.array((226, 174, 70)))))


def sol_espada():
    """Jopesh: la hoja curva de los faraones, con el escarabajo en la guarda."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    # Tramo recto, y después la hoz, con el filo por fuera.
    e.pon(e.bloque((-.4, -3.4, 0), (1.25, 4.6, .95), .3), "oro")
    c, r = np.array((-2.6, 10.6)), np.hypot(x + 2.6, (y - 10.6) * .92)
    a = np.degrees(np.arctan2(y - 10.6, x + 2.6))
    ancho = 3.1 * np.clip((112 - a) / 62, 0, 1) ** .6 * np.clip((a + 104) / 50, .4, 1)
    d = np.maximum((np.abs(r - 8.2) / np.maximum(ancho, .02) + np.abs(z) / 1.2 - 1) * .8, np.maximum(-86 - a, a - 112) * .12)
    e.pon(d, "oro")
    e.pon(e.tubo([(-.4, .6, 0), (.2, 1.6, 0), (-1.2, 2.6, 0)], [1.35, 1.3, .9]), "oro", .5)
    e.tinta(np.maximum(9.2 - r, np.maximum(d - .1, e.d)), "filo")
    e.tinta(np.maximum(np.maximum(np.abs(r - 7.3) - .8, np.abs(((a / 16) % 1) - .5) * 3 - 1.0), np.maximum(np.maximum(-56 - a, a - 72), e.d)), "lapis")
    # Guarda: escarabajo con las alas abiertas.
    for q in (-1, 1):
        for k, (g, L, m) in enumerate(((36, 9.0, "oro"), (20, 9.4, "lapis"), (4, 9.2, "oro"), (-12, 8.4, "turquesa"), (-28, 7.2, "oro"))):
            s, co = np.sin(np.radians(g)), np.cos(np.radians(g))
            e.pon(pluma(e, (q * 1.0, -9), (q * (1 + co * L), -9 + s * L), 1.25, .15 * (k % 2), .75), m)
    e.pon(e.bola((0, -9, -.6), (2.5, 3.1, 2.0)), "lapis")
    e.tinta(np.maximum(np.minimum(np.abs(x) - .28, np.abs(y + 7.6) - .28), np.maximum(e.d, z + .6)), "oro")
    e.pon(e.bola((0, -5.6, -.8), (1.7, 1.2, 1.5)), "oro")
    e.pon(e.bola((0, -4.6, -1.7), (1.25, 1.25, .8)), "rubi")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 1.2, -5.6, -1), (q * 2.2, -4.2, -1.2), (q * 1.5, -3.0, -1.4)], [.5, .45, .25]), "oro2")
    e.pon(e.hueso((0, -18.4, 0), (0, -11.6, 0), 1.05), "cuero")
    for yy in (-12, -18.2):
        e.pon(e.aro((0, yy, 0), 1.15, .45), "oro")
    e.pon(e.bola((0, -19.6, 0), (1.7, 1.1, 1.5)), "oro")
    e.pon(e.bola((0, -19.6, -1.3), (.7, .6, .5)), "turquesa")
    return e, SOL


def sol_pico():
    """El disco solar con dos alas de halcón que acaban en punta."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.4, 0), (0, 10, 0), .95), "vara")
    for yy in (-8.8, 5.6, 8.4):
        e.pon(e.aro((0, yy, 0), 1.0, .48), "oro")
    # Las alas: cada pluma, de un color, y la primera acaba en la punta que pica.
    for q in (-1, 1):
        for a, b, r, m, g in ((4.6, 5.2, 1.3, "oro", .5), (7.4, 4.4, 1.35, "turquesa", .6), (9.8, 4.6, 1.4, "oro", .7), (11.8, 5.6, 1.4, "lapis", .8)):
            e.pon(pluma(e, (q * 2.0, 13.4), (q * a, b), r, 0, g), m)
        e.pon(e.tubo([(q * 2, 15.4, 0), (q * 6.6, 14.6, 0), (q * 11, 11.4, 0), (q * 14.4, 6.2, 0)], [2.3, 1.95, 1.4, .12]), "oro")
        e.pon(e.tubo([(q * 11.6, 10.7, 0), (q * 14.5, 6.1, 0)], [1.36, .14]), "filo")
        for a, b in ((5.4, 15.0), (7.9, 13.8), (10.0, 12.3)):
            e.pon(e.bola((q * a, b, -1.5), (.75, .75, .5)), "lapis" if a != 7.9 else "turquesa")
    # El sol: disco de rubí con el ojo grabado y una corona de rayos.
    e.pon(e.disco((0, 14.4, 0), 4.5, 1.6, .4, CARA), "oro")
    for s in range(9):
        g = np.radians(10 + s * 20)
        L = 6.4 if s % 2 == 0 else 5.6
        e.pon(e.hueso((3.8 * np.cos(g), 14.4 + 3.8 * np.sin(g), 0), (L * np.cos(g), 14.4 + min(L * np.sin(g), 6.2), 0), .95, .2), "oro")
    e.pon(e.bola((0, 14.4, -.6), (3.5, 3.5, 2.4)), "rubi")
    e.pon(e.aro((0, 14.4, -1.6), 3.7, .6, CARA), "oro")
    for q in (-1, 1):
        e.pon(e.hueso((q * .9, 9.4, -.4), (q * 1.1, 11, -.6), .8), "lapis")
    e.pon(e.hueso((0, -17.8, 0), (0, -10, 0), 1.25), "cuero")
    e.pon(e.bola((0, -19.6, 0), (1.7, 1.2, 1.6)), "oro")
    return e, dict(**SOL, vara=M((36, 40, 74), .4, dibujo=lambda x, y, z, g: np.where((y + x) % 3 < .4, 1.7, 1.)))


# --- Diamante: el dragón de cristal -----------------------------------------------------------------------------------
FACETA = lambda x, y, z, g: np.where((x * 1.1 + y * .62) % 3.4 < 1.5, 1.14, .9) * np.where((y * .5 - x * .9 + z) % 2.7 < .3, 1.3, 1.)
ESCAMAS = lambda x, y, z, g: np.where(np.hypot((x + 1.0 * (np.floor(y / 1.4) % 2)) % 2.0 - 1.0, y % 1.4 - 1.2) > 1.05, .64, 1.1)
CRISTAL = dict(cristal=M((84, 214, 224), .8, fino=10, dibujo=FACETA), cristal2=M((36, 148, 176), .6, fino=12, dibujo=FACETA), nucleo=M((206, 255, 250), 0, luz=True), escama=M((26, 84, 128), .45, metal=.25, dibujo=ESCAMAS), escama2=M((18, 50, 88), .35, metal=.2, dibujo=ESCAMAS), cuerno=M((214, 240, 246), .5, dibujo=lambda x, y, z, g: np.where((y * 1.2 + np.abs(x) * .7) % 1.5 < .35, .72, 1.)), diente=M((250, 250, 240), .3), ojo=M((255, 214, 80), 0, luz=True), negro=NEGRO, cuero=M((22, 44, 72), .25, dibujo=CUERO["dibujo"]))


def dragon_espada():
    """La hoja de cristal sale de las fauces de un dragón, que abre las alas para hacer de guarda."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    h = hoja(e, -4, 20.8, 2.9, 2.6, 1.35, 6.5)
    e.pon(h, "cristal")
    e.tinta(np.maximum(np.maximum(np.abs(x + .3 * np.sin(y * .7)) - .55, np.maximum(-4 - y, y - 17)), e.d), "nucleo")
    for q, yy, L in ((1, 2, 3.0), (-1, 4.6, 3.2), (1, 8.4, 2.7), (-1, 11, 2.3)):
        e.pon(np.maximum(e.hueso((q * 1.6, yy, 0), (q * (2.0 + L * .75), yy + L * 1.25, 0), 1.25, .1), np.abs(z) - .95), "cristal2")
    # Cabeza hacia arriba: la mandíbula de arriba delante y la de abajo detrás.
    e.pon(e.bola((0, -8, -.4), (3.0, 2.9, 2.7)), "escama")
    e.pon(e.hueso((0, -7.4, -2.0), (0, -1.6, -2.6), 2.3, 1.25), "escama", .8)
    e.pon(e.hueso((0, -7.4, 1.6), (0, -2.6, 2.2), 2.1, 1.0), "escama2", .6)
    for q in (-1, 1):
        e.pon(e.bola((q * .7, -1.3, -3.4), (.55, .75, .6)), "escama", .3)
        e.pon(e.bola((q * .7, -1.0, -3.9), (.25, .35, .3)), "negro")
        e.pon(e.bola((q * 1.95, -5.8, -2.9), (.65, .95, .7), giro(z=-q * 18)), "ojo")
        e.pon(e.hueso((q * 1.1, -4.2, -3.5), (q * 2.9, -7.6, -2.4), .6, .5), "escama2")
        for yy in (-2.2, -3.8):
            e.pon(e.hueso((q * 1.6, yy, -1.8), (q * 1.7, yy + .5, -.3), .45, .1), "diente")
        # Cuernos hacia abajo y hacia fuera.
        e.pon(e.tubo([(q * 2, -8.4, -1), (q * 4, -10.2, -1.2), (q * 4.6, -12.8, -.8), (q * 3.6, -15, -.2)], [1.05, .9, .6, .1]), "cuerno")
        # Alas: el brazo, tres dedos y la membrana de cristal.
        dedos = ((10.4, -1.0), (10.2, -5.4), (8.4, -9.4))
        x0, y0 = q * 2.2, -8.2
        for (a, b), (c, f) in zip(dedos, dedos[1:]):
            A, B, C = np.array((x0, y0)), np.array((q * a, b)), np.array((q * c, f))
            s = lambda P, Q: (Q[0] - P[0]) * (y - P[1]) - (Q[1] - P[1]) * (x - P[0])
            n = 1 if s(A, B)[0, 0, 0] is None else np.sign((B[0] - A[0]) * (C[1] - A[1]) - (B[1] - A[1]) * (C[0] - A[0]))
            tri = np.maximum.reduce([-n * s(A, B) / np.linalg.norm(B - A), -n * s(B, C) / np.linalg.norm(C - B) + 1.5 * np.exp(-((np.hypot(x - (B[0] + C[0]) / 2, y - (B[1] + C[1]) / 2) / 1.7) ** 2)), -n * s(C, A) / np.linalg.norm(A - C)])
            e.pon(np.maximum(tri, np.abs(z - .2) - .5), "cristal2")
        for a, b in dedos:
            e.pon(e.tubo([(x0, y0, 0), (q * (a * .5 + 1), (b + y0) / 2 + .8, 0), (q * a, b, 0)], [1.0, .75, .15]), "escama2")
    e.pon(e.hueso((0, -17.4, 0), (0, -10, 0), 1.05), "cuero")
    for yy in (-11.4, -13.6, -15.8):
        e.pon(e.aro((0, yy, 0), 1.05, .28), "cuerno")
    e.pon(np.maximum(np.abs(x) * .8 + np.abs(y + 19) * .62 + np.abs(z) * .8 - 1.75, 0 * x - 9), "cristal")
    e.tinta(np.maximum(np.abs(x) + np.abs(y + 19) - .8, np.maximum(e.d, z)), "nucleo")
    return e, CRISTAL


def dragon_pico():
    """La cabeza del dragón mira al frente; sus cuernos de cristal son las dos puntas."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    p = [np.array((np.sin(s * 11) * .55, -20 + 30 * s, 0)) for s in np.linspace(0, 1, 40)]
    e.pon(e.tubo(p, list(np.linspace(.75, 1.5, 40))), "escama2")
    for k in range(9):
        yy = -8 + k * 2.1
        e.pon(e.hueso((0, yy, .9), (0, yy + .9, 2.4), .55, .1), "cuerno")
    c = cresta(e, 2.7, 1.9, 14.4, 14.2, .04, .55)
    e.pon(c, "cristal")
    e.tinta(np.maximum(np.maximum(np.abs(y - 14.2 + .04 * x * x) - .42, np.abs(x) - 10.5), e.d), "nucleo")
    for q in (-1, 1):
        for a, L in ((4.8, 3.6), (7.6, 2.9), (10.2, 2.0)):
            yc = 14.2 - .04 * a * a
            e.pon(np.maximum(e.hueso((q * a, yc + 1, 0), (q * (a + 1.2), yc + 1.4 + L, 0), 1.2, .1), np.abs(z) - .9), "cristal2")
    # Cabeza.
    e.pon(e.bola((0, 13.2, -1.2), (3.6, 3.7, 3.2)), "escama")
    e.pon(e.hueso((0, 12.8, -3), (0, 9.6, -5.6), 2.6, 1.65), "escama", .8)
    e.pon(e.hueso((0, 10.4, -1.6), (0, 7.4, -4.0), 2.0, 1.15), "escama2", .4)
    e.pon(e.bloque((0, 9.0, -4.2), (1.25, .45, 1.4), .2, giro(x=-40)), "nucleo")
    for q in (-1, 1):
        e.pon(e.bola((q * .8, 10.0, -6.9), (.6, .5, .5)), "escama", .3)
        e.pon(e.bola((q * .8, 9.9, -7.0), (.3, .3, .4)), "negro")
        e.pon(e.bola((q * 2.3, 13.6, -3.6), (.95, .7, .7), giro(z=q * 24)), "ojo")
        e.pon(e.hueso((q * .9, 13.6, -4.6), (q * 3.8, 15.6, -2.6), .7, .6), "escama2")
        e.pon(e.tubo([(q * 1.8, 16, -1), (q * 3.2, 18.4, -.6), (q * 3.6, 20.4, .6)], [.9, .65, .1]), "cuerno")
        for a, b in ((-5.8, 2.0), (-4.6, 1.3)):
            e.pon(e.hueso((q * 1.45, 9.3, a), (q * 1.5, 9.3 - b, a), .45, .1), "diente")
    e.pon(e.hueso((0, -17.4, 0), (0, -9.8, 0), 1.35), "cuero")
    e.pon(np.maximum(np.abs(x) * .9 + np.abs(y + 19.2) * .8 + np.abs(z) * .9 - 1.6, 0 * x - 9), "cristal")
    return e, CRISTAL


# --- Netherita: el segador --------------------------------------------------------------------------------------------
SEGADOR = dict(noche=M((58, 50, 58), .45, metal=.45, dibujo=usado(1.1)), noche2=M((36, 31, 38), .4, metal=.4, dibujo=usado()), filo=M((126, 114, 124), .6, metal=.6), alma=M((255, 52, 74), 0, luz=True), alma2=M((255, 150, 120), 0, luz=True), hueso=M((216, 204, 176), .2, dibujo=usado(.8), patina=(92, 62, 48)), negro=NEGRO, cuerno=M((44, 36, 42), .5, dibujo=lambda x, y, z, g: np.where((np.abs(x) * .9 + y * .8) % 1.6 < .4, 1.5, 1.)), cuero=M((70, 22, 32), .2, dibujo=CUERO["dibujo"]))


def calavera(e, c, k=1.0, m="hueso"):
    """Una calavera de frente, con los ojos encendidos."""
    X, Y, Z = c
    P = lambda a, b, d: (X + a * k, Y + b * k, Z + d * k)
    R = lambda *a: tuple(v * k for v in a)
    e.pon(e.bola(P(0, .8, 0), R(3.0, 2.9, 2.8)), m)
    e.pon(e.bloque(P(0, -1.9, -.9), R(1.75, 1.3, 1.5), .4 * k), m, .5)
    x, y, z = xyz(e)
    frente = np.maximum(e.d - .6, z - Z + .9 * k)
    u, v = x - X, y - Y
    for q in (-1, 1):
        e.tinta(np.maximum(np.maximum((np.hypot(u - q * 1.45 * k, (v - .35 * k) * 1.1) - 1.12 * k), v - .35 * k - (.55 + .5 * (q * u / k - 1.45)) * k), frente), "negro")
        e.pon(e.bola(P(q * 1.3, .1, -2.75), R(.5, .45, .45)), "alma")
    e.tinta(np.maximum(np.maximum(np.abs(u) - .5 * k * np.clip((-.6 * k - v) / (.8 * k), 0, 1) - .05, np.abs(v + 1.05 * k) - .5 * k), frente), "negro")
    e.tinta(np.maximum(np.maximum(np.abs(np.abs(np.abs(u) - .75 * k) - .0) - .24, np.abs(v + 2.6 * k) - .75 * k), frente), "negro")
    e.tinta(np.maximum(np.maximum(np.abs(u) - 1.6 * k, np.abs(v + 2.55 * k) - .24), frente), "negro")


def segador_espada():
    """Hoja mellada de netherita con grietas encendidas y una calavera con cuernos en la guarda."""
    e = Escultura(CAJA_ESPADA, DADO)
    x, y, z = xyz(e)
    t = np.clip((y + 6) / 26.8, 0, 1)
    # Sierra que apunta hacia abajo, distinta a cada lado.
    diente = lambda f: 1.35 * (1 - ((y + f) / 4.4) % 1)
    w = np.where(x > 0, 2.7 + diente(0), 2.7 + diente(2.2)) * np.clip((20.8 - y) / 6.4, 0, 1) ** .8 * (1 - .12 * t)
    h = np.maximum((np.abs(x) / np.maximum(w, .02) + np.abs(z) / 1.25 - 1) * np.minimum(np.maximum(w, .02), 1.25) * .7, np.maximum(-6 - y, y - 20.8))
    e.pon(h, "noche2")
    e.tinta(np.maximum(w - .85 - np.abs(x), np.maximum(h, e.d)), "filo")
    grieta = np.abs(x - .9 * np.sin(y * .9) - .4 * np.sin(y * 2.3)) - .4 * np.clip((18 - y) / 6, 0, 1)
    rama = np.minimum(np.abs(y - 3 - x * 1.1), np.abs(y - 9 + x * 1.3)) - .26
    e.tinta(np.maximum(np.minimum(grieta, np.maximum(rama, np.abs(x) - 2.3)), np.maximum(-5 - y, e.d)), "alma")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 2.0, -6.4, 0), (q * 5.6, -6.8, -.2), (q * 8.6, -4.6, -.4), (q * 9.6, -.4, -.4)], [1.6, 1.4, 1.0, .12]), "cuerno")
        e.pon(e.tubo([(q * 2.0, -8.4, 0), (q * 4.6, -10, 0), (q * 6.6, -9.8, 0)], [1.0, .7, .12]), "cuerno")
    calavera(e, (0, -7.2, -1.2), .98)
    e.pon(e.hueso((0, -17.4, 0), (0, -10, 0), 1.05), "cuero")
    # Cadena enrollada.
    for k in range(6):
        e.pon(e.aro((0, -11.2 - k * 1.15, 0), 1.25, .3, giro(z=(-1) ** k * 16)), "filo")
    e.pon(e.bola((0, -18.8, 0), (1.5, 1.5, 1.5)), "noche2")
    for q in (-1, 1):
        e.pon(e.hueso((q * 1.0, -18.6, 0), (q * 2.6, -20.4, 0), .6, .1), "cuerno")
    e.pon(e.bola((0, -18.8, -1.3), (.75, .75, .5)), "alma")
    return e, SEGADOR


def segador_pico():
    """Una calavera con dos guadañas por cuernos."""
    e = Escultura(CAJA_PICO, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.4, 0), (0, 11, 0), 1.0), "noche2")
    # Columna: vértebras por el mango.
    for k in range(7):
        yy = -7.4 + k * 2.5
        e.pon(e.bola((0, yy, -.2), (1.65, .8, 1.5)), "hueso")
        for q in (-1, 1):
            e.pon(e.hueso((q * 1.2, yy, 0), (q * 2.5, yy - .8, 0), .45, .12), "hueso")
    c = cresta(e, 3.2, 1.6, 14.5, 14.6, .043, .5)
    # Mellas por debajo.
    yc = 14.6 - .043 * x * x
    c = np.maximum(c, -np.maximum(np.maximum(np.abs(((np.abs(x) - 4) / 3) % 1 - .5) * 3 - .55, y - yc + .8), 4 - np.abs(x)))
    e.pon(c, "noche2")
    e.tinta(np.maximum(np.maximum(y - yc + 1.1 * (1 - np.abs(x) / 14.5), c), e.d), "filo")
    e.tinta(np.maximum(np.abs(y - yc - .5 * np.sin(x * 1.6)) - .42, np.maximum(np.abs(x) - 11, e.d)), "alma")
    for q in (-1, 1):
        for a, L in ((4.4, 3.4), (7.4, 2.5)):
            yy = 14.6 - .043 * a * a
            e.pon(np.maximum(e.hueso((q * a, yy + 1.4, 0), (q * (a + 1.8), yy + 1.8 + L, 0), 1.1, .1), np.abs(z) - .9), "noche2")
    calavera(e, (0, 14, -1.4), 1.22)
    e.pon(e.tubo([(0, 17.2, -1.6), (0, 19, -.6), (0, 20.6, .8)], [1.0, .75, .1]), "cuerno")
    e.pon(e.hueso((0, -17.6, 0), (0, -10, 0), 1.3), "cuero")
    for yy in (-9.6, -18):
        e.pon(e.aro((0, yy, 0), 1.2, .45), "filo")
    e.pon(e.hueso((0, -19, 0), (0, -20.9, 0), 1.2, .15), "noche")
    return e, SEGADOR


MODELOS = {f.__name__: f for f in (bosque_espada, bosque_pico, runas_espada, runas_pico, reloj_espada, reloj_pico, cuervo_espada, cuervo_pico, sol_espada, sol_pico, dragon_espada, dragon_pico, segador_espada, segador_pico)}


def retrato(n, t=9, vuelta=24):
    e, p = MODELOS[n]()
    im = e.tallar(p).foto(vuelta, 10, t)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())


if __name__ == "__main__":
    from concurrent.futures import ProcessPoolExecutor

    from PIL import ImageDraw, ImageFont
    if "--foto" not in sys.argv:
        # El mismo camino que las armas exclusivas. El pico se sujeta como la espada: los dos van de pie, con el mango hacia abajo.
        G.MODELOS, G.ANILLAS = {n: (f, G.espada()) for n, f in MODELOS.items()}, {}
        G.main()
        sys.exit()
    quien = sys.argv[3:] or list(MODELOS)
    with ProcessPoolExecutor(4) as f:
        fotos = list(f.map(retrato, quien))
    por, w, h = min(4, len(quien)), 380, 470
    H = Image.new("RGB", (w * por, h * -(-len(quien) // por)), (34, 44, 74))
    d = ImageDraw.Draw(H)
    letra = ImageFont.truetype(str(Path(__file__).parent / "letras/fredoka.ttf"), 26)
    for i, im in enumerate(fotos):
        x0, y0 = w * (i % por), h * (i // por)
        d.rounded_rectangle((x0 + 8, y0 + 8, x0 + w - 8, y0 + h - 8), 22, fill=(48, 62, 102))
        k = min(350 / im.width, 390 / im.height)
        im = im.resize((int(im.width * k), int(im.height * k)), Image.Resampling.LANCZOS)
        H.paste(im, (x0 + (w - im.width) // 2, y0 + 20 + (390 - im.height) // 2), im)
        d.text((x0 + w // 2, y0 + h - 34), quien[i], font=letra, fill=(255, 255, 255), anchor="mm")
    H.save(sys.argv[2], quality=88)
