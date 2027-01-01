#!/usr/bin/env python3
"""Doce diseños de espada, lanza y pico, cada uno en los siete materiales. Solo cambian el dibujo: ni daño, ni velocidad, ni durabilidad.

  python3 herramientas/generar_aspectos_familias.py                          escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_aspectos_familias.py katana_oro …             solo esos
  python3 herramientas/generar_aspectos_familias.py --foto a.png [nombre…]   lámina de prueba, una fila por diseño

Los que solo existen en un material están en generar_aspectos_propios.py y generar_aspectos_material.py.

Clave: <diseño>_<material>, como katana_diamante. La silueta es la del diseño; la hoja, la guarda y los remates, los del material, para que en un combate se sepa qué lleva el otro.
Mismas normas que generar_armas.py: de pie, el mango hacia abajo y la cara hacia z negativa. Después: generar_escaparate.py y generar_bedrock.py.
"""
import json
import sys

import numpy as np
from PIL import Image

import escultor
import generar_armas as G
import generar_aspectos as A
import generar_aspectos_material as P
from escultor import Escultura, giro
from generar_armas import CAJA, CARA, CUERO, DADO, M, hoja, mango, usado, xyz

MATERIALES = ("madera", "piedra", "cobre", "hierro", "oro", "diamante", "netherita")
TRENZA = CUERO["dibujo"]
LISTONES = lambda x, y, z, g: np.where((x * 1.1 + .55 * np.sin(y * .38 + z)) % 1.3 < .33, .74, 1.) * (1 + .07 * np.sin(y * .7 + x * 2))
VUELTAS = lambda x, y, z, g: np.where((y + .12 * x) % 1 < .5, .66, 1.08)
LASCAS = lambda x, y, z, g: 1 + .17 * np.sign(np.sin(x * 1.5 + 2.2 * np.sin(y * .75))) * np.abs(np.sin(y * 1.05 + x * .6 + z)) ** .5
VERDIN = lambda base: lambda x, y, z, g: np.where((np.sin(x * .9 + 2 * np.sin(y * .5)) * np.sin(y * .8 + z) > base + .03 * np.clip(y + 6, 0, 30))[:, None], np.array((84, 170, 144)), np.array((218, 120, 68)))

# Papeles: hoja, hoja2 (canal o lomo), filo, guarda, guarda2, puño, joya y mango (la madera larga).
PALETAS = dict(
    madera=dict(hoja=M((190, 140, 84), .15, dibujo=LISTONES), hoja2=M((124, 82, 48), .1, dibujo=LISTONES), filo=M((226, 184, 124), .15), guarda=M((112, 72, 42), .15, dibujo=LISTONES), guarda2=M((84, 54, 34), .1), puno=M((86, 110, 62), .1, dibujo=TRENZA), joya=M((132, 190, 78), .2), cuerda=M((214, 184, 126), .1, dibujo=VUELTAS), mango=M((120, 80, 48), .12, dibujo=LISTONES)),
    piedra=dict(hoja=M((128, 134, 146), .15, dibujo=LASCAS), hoja2=M((88, 94, 108), .12, dibujo=LASCAS), filo=M((186, 192, 204), .25), guarda=M((92, 98, 112), .12, dibujo=LASCAS), guarda2=M((68, 74, 88), .1), puno=M((74, 62, 56), .15, dibujo=TRENZA), joya=M((98, 138, 76), .1), cuerda=M((184, 146, 94), .1, dibujo=VUELTAS), mango=M((92, 70, 56), .12, dibujo=LISTONES)),
    cobre=dict(hoja=dict(c=(255, 255, 255), brillo=.5, metal=.5, dibujo=VERDIN(.08)), hoja2=M((140, 70, 44), .4, metal=.5), filo=M((250, 172, 118), .6, metal=.4), guarda=M((166, 104, 50), .5, metal=.6, dibujo=usado(.8), patina=(60, 96, 84)), guarda2=M((84, 168, 142), .35, metal=.2), puno=M((96, 52, 38), .2, dibujo=TRENZA), joya=M((70, 196, 168), .6), remache=M((238, 188, 92), .6, metal=.6), mango=M((82, 52, 38), .15, dibujo=LISTONES)),
    hierro=dict(hoja=M((176, 188, 204), .55, metal=.6, dibujo=usado(.5)), hoja2=M((100, 112, 132), .4, metal=.6), filo=M((232, 240, 250), .7, metal=.4), guarda=M((78, 86, 104), .5, metal=.55, dibujo=usado(.7)), guarda2=M((196, 206, 222), .6, metal=.6), puno=M((40, 52, 80), .2, dibujo=TRENZA), joya=M((70, 128, 214), .7), mango=M((66, 54, 54), .15, dibujo=LISTONES)),
    oro=dict(hoja=M((246, 196, 78), .6, metal=.55, dibujo=usado(.35), patina=(150, 88, 26)), hoja2=M((166, 100, 30), .4, metal=.5), filo=M((255, 236, 168), .7, metal=.35), guarda=M((222, 160, 52), .55, metal=.6, dibujo=usado(.4), patina=(130, 70, 20)), guarda2=M((255, 220, 128), .6, metal=.5), puno=M((126, 26, 48), .25, dibujo=TRENZA), joya=M((226, 36, 60), .9, fino=10), mango=M((92, 34, 42), .3, dibujo=LISTONES)),
    diamante=dict(hoja=M((88, 216, 226), .8, fino=10, dibujo=P.FACETA), hoja2=M((38, 148, 178), .6, fino=12, dibujo=P.FACETA), filo=M((204, 252, 252), .8, fino=10), guarda=M((190, 206, 226), .65, metal=.55), guarda2=M((42, 92, 142), .5, metal=.3), puno=M((24, 50, 84), .25, dibujo=TRENZA), joya=M((206, 255, 250), 0, luz=True), luz=M((206, 255, 250), 0, luz=True), mango=M((34, 62, 100), .35, dibujo=LISTONES)),
    netherita=dict(hoja=M((70, 62, 72), .5, metal=.45, dibujo=usado(.9)), hoja2=M((40, 34, 42), .4, metal=.4), filo=M((150, 138, 152), .6, metal=.5), guarda=M((52, 45, 54), .5, metal=.5, dibujo=usado(.8)), guarda2=M((222, 164, 66), .6, metal=.6), puno=M((98, 22, 30), .2, dibujo=TRENZA), joya=M((255, 112, 50), 0, luz=True), luz=dict(c=(255, 110, 40), luz=True, dibujo=lambda x, y, z, g: np.stack((255 + 0 * y, 96 + 46 * np.sin(y * .7 + x), 44 + 0 * y), -1)), mango=M((46, 36, 42), .25, dibujo=LISTONES)),
)


# --- Diseños nuevos, ya con los nombres de los papeles -----------------------------------------------------------------
def cimitarra():
    """Hoja muy curva que se ensancha hacia la punta."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    s = np.clip((y + 7.4) / 28, 0, 1)
    cx = 2.2 - 6.4 * s ** 1.9
    w = (1.35 + 1.9 * np.clip((s - .3) / .42, 0, 1) ** 1.4) * np.clip((1 - s) / .26, 0, 1) ** .62
    e.pon(np.maximum((np.abs(x - cx) / np.maximum(w, .02) + np.abs(z) / .95 - 1) * np.minimum(np.maximum(w, .02), .95) * .7, np.maximum(-7.4 - y, y - 20.4)), "hoja")
    e.tinta(np.maximum(np.maximum(np.abs(x - cx - .35 * w) - .34, np.maximum(-6 - y, y - 11)), e.d), "hoja2")
    e.pon(e.tubo([(-4.8, -6.2, 0), (-2, -8.2, 0), (1.6, -8.4, 0), (4.6, -8.8, 0), (6.4, -10.6, 0)], [.7, 1.0, 1.15, .95, .55]), "guarda")
    for p in ((-5, -6, 0), (6.5, -10.8, 0)):
        e.pon(e.bola(p, (1.05, 1.05, 1.0)), "guarda2")
    e.pon(e.tubo([(1.6, -8.8, 0), (1.4, -12.6, 0), (.4, -16.2, 0)], [1.05, 1.15, 1.05]), "puno")
    e.pon(e.tubo([(.5, -16.2, 0), (-.4, -18.6, 0), (-2.6, -19.6, 0)], [1.35, 1.25, .7]), "guarda")
    e.pon(e.bola((-.3, -18.3, -1.1), (.75, .75, .5)), "joya")
    for yy, xx in ((-9.8, 1.6), (-15.8, .6)):
        e.pon(e.aro((xx, yy, 0), 1.15, .4), "guarda2")
    return e


def flamigera():
    """Hoja ondulada, como una llama, con guarda en media luna."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    amp = np.clip((y + 6) / 4, 0, 1) * np.clip((21 - y) / 6, 0, 1)
    cx = .95 * amp * np.sin((y + 6) * .82)
    e.pon(hoja(e, -6.6, 20.8, 2.7, 1.9, 1.0, 7, lambda y: cx), "hoja")
    e.tinta(np.maximum(np.maximum(np.abs(x - cx) - .45, np.maximum(-6 - y, y - 13.4)), e.d), "hoja2")
    for q in (-1, 1):
        e.pon(e.tubo([(0, -7.8, 0), (q * 3.6, -8, 0), (q * 6.6, -6.2, 0), (q * 7.8, -3.2, 0)], [1.35, 1.1, .85, .25]), "guarda")
        e.pon(e.tubo([(q * 2.4, -8.4, 0), (q * 4.4, -10, 0), (q * 6.2, -9.8, 0)], [.7, .6, .3]), "guarda2")
    e.pon(e.bola((0, -7.8, -.7), (1.75, 1.75, 1.35)), "guarda2")
    e.pon(e.bola((0, -7.8, -1.7), (.95, .95, .6)), "joya")
    mango(e, -17.2, -9.4, 1.0, "puno")
    for yy in (-10.2, -13.3, -16.6):
        e.pon(e.aro((0, yy, 0), 1.0, .36), "guarda2")
    e.pon(e.bola((0, -18.8, 0), (1.9, 1.6, 1.6)), "guarda")
    e.pon(e.hueso((0, -19.8, 0), (0, -20.9, 0), .8, .2), "guarda2")
    return e


def alabarda():
    """Punta larga, hoja de hacha a un lado y gancho al otro."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    e.pon(e.hueso((0, -20.5, 0), (0, 10, 0), .8), "mango")
    w = np.where(y > 13.4, 1.75 * np.clip((20.8 - y) / 7.4, 0, 1), 1.75 * np.clip((y - 9) / 4.4, .5, 1))
    e.pon(np.maximum((np.abs(x) / np.maximum(w, .02) + np.abs(z) / .9 - 1) * np.minimum(np.maximum(w, .02), .9) * .7, np.maximum(9 - y, y - 20.8)), "hoja")
    # El hacha: media luna hacia la izquierda.
    r = np.hypot(x + 1.2, y - 8)
    h = np.maximum(np.maximum(r - 6.6, -e.disco((-1.2, 14.6, 0), 3.9, 3, 0, CARA)), np.maximum(-e.disco((-1.2, 1.4, 0), 3.9, 3, 0, CARA), x + .6))
    e.pon(np.maximum(h, np.abs(z) - .7), "hoja")
    e.pon(np.maximum(e.tubo([(.6, 8.6, 0), (4, 8.4, 0), (6.6, 6.2, 0)], [1.4, 1.0, .12]), np.abs(z) - .8), "hoja")
    e.tinta(np.maximum(np.abs(r - 4.2) - .35, np.maximum(x + 1.6, e.d)), "hoja2")
    e.pon(e.bloque((0, 7.8, 0), (1.35, 2.9, 1.3), .3), "guarda")
    for yy in (4.9, 10.6):
        e.pon(e.aro((0, yy, 0), 1.15, .42), "guarda2")
    e.pon(e.bola((0, 7.8, -1.4), (.8, .8, .5)), "joya")
    e.pon(e.hueso((0, -10, 0), (0, -3, 0), 1.05), "puno")
    for yy in (-10.4, -2.6):
        e.pon(e.aro((0, yy, 0), 1.0, .36), "guarda2")
    e.pon(e.hueso((0, -19.4, 0), (0, -20.9, 0), 1.1, .2), "guarda")
    return e


def _astil(e, y1=11):
    e.pon(e.hueso((0, -20.4, 0), (0, y1, 0), 1.0), "mango")
    e.pon(e.hueso((0, -17.8, 0), (0, -10, 0), 1.3), "puno")
    for yy in (-9.6, -18.2):
        e.pon(e.aro((0, yy, 0), 1.2, .42), "guarda2")
    e.pon(e.hueso((0, -19.2, 0), (0, -20.9, 0), 1.25, .5), "guarda")


def zapapico():
    """Una punta a un lado y una pala estrecha al otro."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    _astil(e)
    e.pon(P.cresta(e, 2.7, 1.5, 14.4, 14.2, .036, .55, 1), "hoja")
    # La pala: se ensancha y se aplana hacia el filo.
    t = np.clip(-x / 12.6, 0, 1)
    yc = 14.2 - .03 * x * x
    e.pon(np.maximum(np.maximum(np.abs(y - yc) - (1.9 + 1.7 * t ** 2), np.abs(z) - 1.5 * (1 - .78 * t)), np.maximum(x, -12.6 - x)), "hoja")
    e.tinta(np.maximum(np.maximum(np.abs(y - 14.2 + .034 * x * x) - .42, np.abs(x) - 9.6), e.d), "hoja2")
    e.pon(e.bloque((0, 13.9, 0), (2.1, 3.2, 2.1), .5), "guarda")
    for yy in (11.3, 16.6):
        e.pon(e.bloque((0, yy, 0), (2.4, .5, 2.4), .2), "guarda2")
    e.pon(e.bola((0, 14, -2.1), (1.05, 1.05, .6)), "joya")
    return e


def minero():
    """Pico pesado de dos puntas, con refuerzos y un farol colgado."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    _astil(e, 15)
    e.pon(P.cresta(e, 3.3, 1.8, 14.2, 14.4, .042, .42), "hoja")
    e.tinta(np.maximum(np.maximum(np.abs(y - 14.9 + .042 * x * x) - .42, np.maximum(np.abs(x) - 10.4, 3 - np.abs(x))), e.d), "hoja2")
    for q in (-1, 1):
        e.pon(e.bloque((q * 4.6, 13.5, 0), (.75, 3.5, 2.1), .3, giro(z=-q * 20)), "guarda2")
    e.pon(e.bloque((0, 14.2, 0), (2.5, 3.5, 2.3), .7), "guarda")
    e.pon(e.bloque((0, 8.6, 0), (1.5, 2.6, 1.4), .3), "guarda")
    e.pon(e.bola((0, 14.4, -2.3), (1.15, 1.15, .6)), "joya")
    # El farol.
    e.pon(e.tubo([(1, 7.4, -.4), (3.6, 7.6, -.6), (4.4, 6.2, -.6)], [.5, .5, .5]), "guarda2")
    e.pon(e.bloque((4.4, 3.2, -.6), (1.35, 1.7, 1.35), .2), "farol")
    for yy, a in ((5.2, 1.65), (1.3, 1.75)):
        e.pon(e.bloque((4.4, yy, -.6), (a, .5, a), .2), "guarda2")
    for a in (-1, 1):
        for b in (-1, 1):
            e.pon(e.hueso((4.4 + a * 1.35, 1.4, -.6 + b * 1.35), (4.4 + a * 1.35, 5.1, -.6 + b * 1.35), .32), "guarda")
    return e


#: Los que ya se vendían: su escultura de siempre y qué papel hace cada material suyo.
DE_SIEMPRE = dict(
    larga=(A.larga, dict(acero="hoja", canal="hoja2", oro="guarda", cuero="puno", rojo="joya")),
    sable=(A.sable, dict(acero="hoja", canal="hoja2", laton="guarda", cuero="puno", borla="joya")),
    ancha=(A.ancha, dict(acero="hoja", canal="hoja2", laton="guarda2", madera="guarda", hueso="puno")),
    katana=(A.katana, dict(acero="hoja", temple="filo", lomo="hoja2", oro="guarda2", negro="guarda", trenza="puno")),
    ropera=(A.ropera, dict(acero="hoja", canal="hoja2", plata="guarda", oro="guarda2", cuero="puno")),
    mandoble=(A.mandoble, dict(acero="hoja", canal="hoja2", hierro="guarda", oro="guarda2", cuero="puno")),
    lanza=(A.lanza, dict(acero="hoja", canal="hoja2", madera="mango", oro="guarda2", cuero="puno", tela="tela", crema="guarda2")),
)
NUEVOS = dict(cimitarra=cimitarra, flamigera=flamigera, alabarda=alabarda, zapapico=zapapico, minero=minero)
DISENOS = ("larga", "sable", "ancha", "katana", "ropera", "mandoble", "cimitarra", "flamigera", "lanza", "alabarda", "zapapico", "minero")
NOMBRES = dict(larga="Espada larga", sable="Sable", ancha="Espada ancha", katana="Katana", ropera="Espada ropera", mandoble="Mandoble", cimitarra="Cimitarra", flamigera="Espada flamígera", lanza="Lanza con pendón", alabarda="Alabarda", zapapico="Zapapico", minero="Pico de minero")
PICOS = ("zapapico", "minero")
LANZAS = ("lanza", "alabarda")
TELAS = dict(madera=(104, 142, 62), piedra=(112, 120, 138), cobre=(52, 150, 128), hierro=(48, 84, 156), oro=(162, 30, 56), diamante=(30, 110, 168), netherita=(132, 24, 32))


# --- Lo que pone cada material ----------------------------------------------------------------------------------------
def _hoja(e):
    """Por cada altura, el centro y la media anchura de la hoja; y dónde está."""
    suya = (e.d < 0) & np.isin(e.m, [e.materiales.index(k) for k in ("hoja", "hoja2", "filo") if k in e.materiales])
    plano = suya.any(2)
    filas = np.flatnonzero(plano.any(0))
    x = e.p[:, 0, 0, 0]
    c, w = np.zeros(e.n[1]), np.zeros(e.n[1])
    for k in filas:
        v = x[plano[:, k]]
        c[k], w[k] = (v.min() + v.max()) / 2, (v.max() - v.min()) / 2 + .25
    return suya, c, w, e.p[0, filas[0], 0, 1], e.p[0, filas[-1], 0, 1]


def _filo(e, suya):
    """El borde de la hoja, de un dado de ancho, visto de cara."""
    plano = (e.d < 0).any(2)
    dentro = plano & np.roll(plano, 1, 0) & np.roll(plano, -1, 0)
    e.tinta(np.where(suya & ~dentro[..., None], -1., 1.), "filo")


def _atado(e, c, w, y, asta):
    """Tres vueltas de cordel: donde nace la hoja o, en un asta, bajo la punta."""
    a, b, h = (0, 1.25, 1.25) if asta else (c, min(w, 3) + .5, 1.3)
    e.pon(e.bloque((a, y - 5.4 if asta else y, 0), (b, 1.25, h), .4), "cuerda")


def _puntas(e):
    """Los dos extremos de la guarda."""
    suya = (e.d < 0) & np.isin(e.m, [e.materiales.index(k) for k in ("guarda", "guarda2") if k in e.materiales])
    v = e.p[suya]
    return [(q, v[np.argmax(q * v[:, 0])]) for q in (-1, 1)]


def viste(e, m, dis):
    """Talla en el arma lo propio del material, sin cambiar la silueta del diseño."""
    x, y, z = xyz(e)
    pico, asta = dis in PICOS, dis in LANZAS
    suya, c, w, y0, y1 = _hoja(e)
    if pico:
        yc = 14.3 - .038 * x * x
        largo, hondo, tope = x, y - yc, 12.2
        sitio = lambda s: (s, 14.3 - .038 * s * s)
    else:
        cx, an = c[None, :, None], w[None, :, None]
        largo, hondo = y, x - cx
        en = lambda yy: int(np.clip(round((yy - e.a[1]) / e.dado - .5), 0, e.n[1] - 1))
    if dis != "katana":
        _filo(e, suya)
    hay = np.where(suya, -1., 1.)
    if m == "madera":
        # Un cordel sujeta la hoja.
        if pico:
            for q in (-1, 1):
                e.pon(np.maximum(np.maximum(e.d - .4, np.abs(y - yc) - 4), np.abs(q * x - (6.6 if dis == "minero" else 3.4)) - .75), "cuerda")
        else:
            _atado(e, c[en(y0 + 1.6)], w[en(y0 + 1.6)], y0 + 1.6, asta)
    elif m == "piedra":
        # Lascas que han saltado del filo, y musgo.
        if pico:
            for s in (-10.6, -7.2, -5, 5.4, 8.4, 11.2):
                a, b = sitio(s)
                e.quita(np.maximum(e.bola((a, b - 2.9, 0), (1.15, 1.5, 3)), hay - .5))
        else:
            for k, yy in enumerate(np.arange(y0 + 3.4, y1 - 2.6, 2.9)):
                q = 1 if k % 2 else -1
                i = en(yy)
                r = min(.62 + .22 * ((k * 7) % 3), .42 * w[i])
                if r < .5:
                    continue  # En una hoja tan fina, una lasca la partiría.
                e.quita(np.maximum(e.bola((c[i] + q * (w[i] + .3), yy, 0), (r, r * 1.5, 3)), hay - .5))
        musgo = np.sin(x * 1.7 + 1.1) * np.sin(z * 1.9 + y) - .25
        guarda = np.where(np.isin(e.m, [e.materiales.index(k) for k in ("guarda", "guarda2") if k in e.materiales]), -1., 1.)
        e.tinta(np.maximum(np.maximum(-musgo, guarda), e.d), "joya")
        if not pico:
            _atado(e, c[en(y0 + 1.6)], w[en(y0 + 1.6)], y0 + 1.6, asta)
    elif m == "cobre":
        # Remaches.
        if pico:
            for s in (-8.8, -6, 6, 8.8):
                a, b = sitio(s)
                e.pon(e.bola((a, b, -1.35), (.8, .8, .6)), "remache")
        else:
            for yy in (y0 + 1.6, y0 + 4.2, y0 + 6.8)[:2 if asta else 3]:
                i = en(yy)
                for s in (-1, 1):
                    e.pon(e.bola((c[i], yy, s * .8), (.72, .72, .55)), "remache")
    elif m == "oro":
        e.m[suya & (e.m == e.materiales.index("hoja2"))] = e.materiales.index("hoja")
        # Un tallo grabado que sube por la hoja, y joyas en la guarda.
        if pico:
            e.tinta(np.maximum(np.maximum(np.abs(hondo - .9 * np.sin(x * 1.1)) - .36, np.abs(x) - 11), np.maximum(hay, e.d)), "hoja2")
        else:
            e.tinta(np.maximum(np.maximum(np.abs(hondo - np.clip(an - .9, 0, 2) * np.sin(y * .95)) - .36, y - y1 + 4), np.maximum(hay, e.d)), "hoja2")
        if not pico and not asta:
            for q, p in _puntas(e):
                e.pon(e.bola((p[0] + q * .2, p[1], 0), (1.15, 1.15, 1.1)), "guarda2")
                e.pon(e.bola((p[0] + q * .2, p[1], -.9), (.65, .65, .5)), "joya")
            e.pon(e.bola((c[en(y0 + 1)], y0 + .9, -.95), (.85, 1.15, .6)), "joya")
    elif m == "diamante":
        # Un nervio de luz y cristales que nacen del arma.
        if pico:
            e.tinta(np.maximum(np.maximum(np.abs(hondo) - .4, np.maximum(np.abs(x) - 11.4, 3 - np.abs(x))), np.maximum(hay, e.d)), "luz")
            for s, L in ((-7.6, 2.9), (-4.6, 3.8), (4.6, 3.8), (7.6, 2.9)):
                a, b = sitio(s)
                e.pon(np.maximum(e.hueso((a, b + 1, 0), (a * 1.14, b + 2 + L, 0), 1.2, .1), np.abs(z) - .95), "hoja2")
        else:
            e.tinta(np.maximum(np.maximum(np.abs(hondo) - np.clip(an * .24, .26, .5), np.maximum(y0 + 1 - y, y - y1 + 4.4)), np.maximum(hay, e.d)), "luz")
            if asta:
                for q in (-1, 1):
                    e.pon(np.maximum(e.hueso((q * .9, y0 + .2, 0), (q * 3.2, y0 - 2.6, 0), .9, .1), np.abs(z) - .9), "hoja2")
            else:
                for q, p in _puntas(e):
                    e.pon(e.hueso((p[0] - q * .6, p[1], 0), (p[0] + q * 1.3, p[1] + 3.6, 0), 1.25, .1), "hoja")
                    e.pon(e.hueso((p[0] - q * 2, p[1] + .2, 0), (p[0] - q * 1.6, p[1] + 2.7, 0), .9, .1), "hoja2")
                for k, yy in enumerate((y0 + 4.5, y0 + 9.5, y0 + 14)):
                    i, q = en(yy), 1 if k % 2 else -1
                    a = c[i] + q * (w[i] - .7)
                    e.pon(np.maximum(e.hueso((a, yy, 0), (a + q * 1.9, yy + 2.7 - .3 * k, 0), .95, .1), np.abs(z) - .8), "hoja2")
    elif m == "netherita":
        # Grietas encendidas, púas hacia atrás y puntas de oro en la guarda.
        if pico:
            e.tinta(np.maximum(np.maximum(np.abs(hondo - .8 * np.sin(x * 1.25) - .3 * np.sin(x * 2.9)) - .4, np.maximum(np.abs(x) - 11, 2.6 - np.abs(x))), np.maximum(hay, e.d)), "luz")
            for s in (-9, -6, 6, 9):
                a, b = sitio(s)
                e.pon(np.maximum(e.hueso((a, b + 1, 0), (a * .86, b + 4.6, 0), 1.15, .1), np.abs(z) - .9), "hoja")
        else:
            grieta = np.abs(hondo - np.clip(an - .7, 0, 1.1) * (.75 * np.sin(y * 1.25) + .25 * np.sin(y * 3.1))) - .36
            e.tinta(np.maximum(np.maximum(grieta, np.maximum(y0 + .6 - y, y - y1 + 3.6)), np.maximum(hay, e.d)), "luz")
            if asta:
                for q in (-1, 1):
                    e.pon(np.maximum(e.hueso((q * .9, y0 + .6, 0), (q * 3.4, y0 - 2, 0), .95, .1), np.abs(z) - .9), "guarda2")
            else:
                for k, yy in enumerate((y0 + 3.4, y0 + 7, y0 + 10.6, y0 + 14.2)):
                    i = en(yy)
                    for q in ((-1, 1) if dis not in ("katana", "sable", "cimitarra") else (1,)):
                        a = c[i] + q * (w[i] - .7)
                        e.pon(np.maximum(e.hueso((a, yy, 0), (a + q * 1.75, yy - 1.9, 0), .95, .1), np.abs(z) - .75), "hoja")
                for q, p in _puntas(e):
                    e.pon(e.tubo([(p[0] - q * .6, p[1], 0), (p[0] + q * .9, p[1] + 1.2, 0), (p[0] + q * 1.2, p[1] + 3.4, 0)], [1.1, .8, .1]), "guarda2")
    return e


def _rubies(e):
    """Rubíes en el lomo."""
    for yy, a in ((2.4, .1), (6, -.9), (9.6, -2.2)):
        e.pon(e.bola((a, yy, -.9), (.8, .95, .55)), "joya")


def _llamas(e):
    """Llamas que se despegan de la hoja."""
    for q, yy, L in ((1, -1.4, 3.6), (-1, 2.4, 3.8), (1, 6.2, 3.4), (-1, 10, 2.9), (1, 13.4, 2.2)):
        e.pon(np.maximum(e.tubo([(q * 1.9, yy, 0), (q * (2.4 + L * .42), yy + L * .5, 0), (q * (2.0 + L * .3), yy + L * 1.35, 0)], [.95, .7, .1]), np.abs(e.p[..., 2]) - .6), "luz")


def _carnero(e):
    """Una cabeza de carnero en relieve."""
    for q in (-1, 1):
        t = np.linspace(0, 1, 26)
        g = 1.4 + t * 5.4
        R = 2.5 - 1.5 * t
        e.pon(e.tubo([(q * (2.9 + R[k] * np.cos(g[k])), 14.8 + R[k] * np.sin(g[k]), -2.2 - .4 * t[k]) for k in range(26)], list(.95 - .5 * t)), "guarda2")
    e.pon(e.hueso((0, 15.6, -2.2), (0, 11.8, -3.6), 1.6, 1.0), "guarda")
    for q in (-1, 1):
        e.pon(e.bola((q * .95, 14.4, -3.6), (.5, .45, .5)), "joya")


#: Lo que solo lleva una de las versiones.
ADORNOS = dict(cimitarra_oro=_rubies, flamigera_netherita=_llamas, zapapico_hierro=_carnero)


def paleta(m):
    return dict(tela=M(TELAS[m], .1), farol=M((255, 206, 104), 0, luz=True), **PALETAS[m])


def arma(nombre):
    dis, m = nombre.rsplit("_", 1)
    if dis in DE_SIEMPRE:
        f, papel = DE_SIEMPRE[dis]
        e, _ = f()
        viejos = e.materiales
        nuevos = list(dict.fromkeys(papel[k] for k in viejos))
        e.m = np.array([nuevos.index(papel[k]) for k in viejos], np.int16)[e.m]
        e.materiales = nuevos
    else:
        e = NUEVOS[dis]()
    viste(e, m, dis)
    if nombre in ADORNOS:
        ADORNOS[nombre](e)
    return e, paleta(m)


TODOS = [f"{d}_{m}" for d in DISENOS for m in MATERIALES]
MODELOS = {n: (lambda n=n: arma(n)) for n in TODOS}


def retrato(par, t=9, vuelta=24):
    e, p = par
    im = e.tallar(p).foto(vuelta, 10, t)
    im.putalpha(Image.fromarray((np.abs(np.asarray(im, int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    return im.crop(im.getbbox())


def ejecutar(modelos, lanzas):
    """Escribe los modelos o, con --foto, una lámina de prueba."""
    if "--foto" not in sys.argv:
        G.MODELOS, G.ANILLAS = {n: (f, A.SUJETAR["lanza"][1] if n in lanzas else G.espada()) for n, f in modelos.items()}, {}
        G.BASES["lanza"] = A.LANZA
        G.main()
        for n in lanzas:
            q = escultor.RES / f"items/arma/{n}.json"
            q.write_text(json.dumps(json.loads(q.read_text()) | {"swap_animation_scale": 1.95}, separators=(",", ":")) + "\n")
        return
    quien = sys.argv[3:] or list(modelos)
    por, w, h = 7, 230, 330
    H = Image.new("RGB", (w * por, h * -(-len(quien) // por)), (38, 50, 86))
    for i, n in enumerate(quien):
        im = retrato(modelos[n]())
        k = min(210 / im.width, 310 / im.height)
        im = im.resize((int(im.width * k), int(im.height * k)), Image.Resampling.LANCZOS)
        H.paste(im, (w * (i % por) + (w - im.width) // 2, h * (i // por) + (h - im.height) // 2), im)
    H.save(sys.argv[2], quality=88)


if __name__ == "__main__":
    ejecutar(MODELOS, [n for n in TODOS if n.rsplit("_", 1)[0] in LANZAS])
