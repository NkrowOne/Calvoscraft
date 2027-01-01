#!/usr/bin/env python3
"""Diseños propios de un solo material, que no se repiten en los demás. Solo cambian el dibujo.

  python3 herramientas/generar_aspectos_propios.py                          escribe modelos y texturas y dice cuántos rectángulos tiene cada uno
  python3 herramientas/generar_aspectos_propios.py --foto a.png [nombre…]   lámina de prueba

Mismas normas que generar_armas.py. Los que existen en los siete materiales están en generar_aspectos_familias.py, y los catorce primeros, en generar_aspectos_material.py.
"""
import sys

import numpy as np

import generar_aspectos_familias as F
import generar_aspectos_material as P
from escultor import Escultura, curva, giro
from generar_armas import CAJA, CARA, DADO, M, hoja, mango, xyz

HUESO = M((232, 220, 188), .3, dibujo=lambda x, y, z, g: 1 + .09 * np.sin(y * 1.3 + x))
PLUMA = lambda c: M(c, .1, dibujo=lambda x, y, z, g: np.where((y * 1.1 + np.abs(x) * .8) % 1.6 < .4, .74, 1.))


def asta(e, y1, r=.85):
    e.pon(e.hueso((0, -20.5, 0), (0, y1, 0), r), "mango")
    e.pon(e.hueso((0, -10, 0), (0, -3, 0), 1.1), "puno")
    for yy in (-10.4, -2.6):
        e.pon(e.aro((0, yy, 0), 1.0, .38), "guarda2")
    e.pon(e.hueso((0, -19.4, 0), (0, -20.9, 0), 1.1, .3), "guarda")


def plana(e, d, m, medio=.8, suave=0.0):
    e.pon(np.maximum(d, np.abs(e.p[..., 2]) - medio), m, suave)


# --- Espadas ----------------------------------------------------------------------------------------------------------
def bambu_espada():
    """Una caña de bambú cortada en bisel, con sus nudos y un brote."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    cana = np.maximum(np.hypot(x, z) - 1.75, np.maximum(-7.6 - y, y + 1.5 * x - 18.4))
    e.pon(cana, "cana")
    e.tinta(np.maximum(17.2 - y - 1.5 * x, e.d), "corte")
    for yy in (-3.6, 2, 7.6, 13):
        e.pon(e.aro((0, yy, 0), 1.65, .5), "nudo")
    for q, yy, L in ((1, 2.4, 1.), (-1, 8, .9), (1, 13.3, .7)):
        e.pon(e.tubo([(q * 1.4, yy, 0), (q * 3.4, yy + 1.8, 0)], [.5, .4]), "nudo")
        for a, b in ((6.8, 3.8), (5.0, 5.4)):
            e.pon(P.pluma(e, (q * 2.8, yy + 1.2), (q * a * L, yy + b), 1.05, 0, .5), "brote")
    e.pon(e.hueso((-5.6, -8.6, 0), (5.6, -8.6, 0), 1.25), "nudo")
    for q in (-1, 1):
        e.pon(e.aro((q * 5.4, -8.6, 0), 1.15, .42, giro(z=90)), "cana")
    for a in (-1, 1):
        e.pon(e.hueso((-2, -8.6 - 2 * a, -1.2), (2, -8.6 + 2 * a, -1.2), .55), "cuerda")
    mango(e, -19, -9.6, 1.15, "puno")
    e.pon(e.hueso((0, -18.6, 0), (0, -20.4, 0), 1.45), "nudo")
    return e, "madera", dict(cana=M((150, 186, 74), .3, dibujo=lambda x, y, z, g: np.where((x * 1.3 + z) % 1.9 < .4, .86, 1.) * (1 + .1 * np.sin(y * 1.13))), nudo=M((196, 190, 104), .25), corte=M((240, 228, 170), .1), brote=M((84, 168, 62), .2))


def obsidiana_espada():
    """Macana: una pala de madera con dientes de obsidiana en los dos cantos."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    w = 2.1 + 1.1 * np.clip((y + 8) / 24, 0, 1)
    for k in range(6):
        for q in (-1, 1):
            yy = -4.6 + k * 4.2
            a = 2.0 + 1.1 * np.clip((yy + 8) / 24, 0, 1)
            d = np.maximum(np.abs(y - yy) - 1.85 * np.clip((a + 2.9 - q * x) / 2.6, .15, 1), np.maximum(a - 1.2 - q * x, q * x - a - 2.5))
            plana(e, d, "obsidiana", .8)
            e.tinta(np.maximum(np.maximum(d, a + 1.5 - q * x), e.d), "filo")
    plana(e, np.maximum(np.abs(x) - w * np.clip((20.6 - y) / 2.6, 0, 1) ** .5, np.maximum(-8 - y, y - 20.6)), "pala", 1.15)
    # Greca encendida.
    for yy in (-3, 5.4, 13.8):
        s = np.maximum(np.abs(np.abs(x) + np.abs(y - yy) - 1.9) - .42, 0 * x - 9)
        e.tinta(np.maximum(s, e.d), "greca")
    for yy in (1.2, 9.6):
        e.tinta(np.maximum(np.abs(y - yy) - .45, np.maximum(np.abs(x) - 1.7, e.d)), "greca2")
    F._atado(e, 0, 1.4, -8.4, False)
    mango(e, -18, -9, 1.1, "puno")
    e.pon(e.bola((0, -19, 0), (1.8, 1.6, 1.6)), "pala")
    for q, a in ((-1, "greca"), (1, "greca2")):
        e.pon(P.pluma(e, (q * .8, -17.6), (q * 4.4, -20.6), 1.1, 0, .5), a)
    return e, "piedra", dict(pala=M((132, 88, 54), .15, dibujo=F.LISTONES), obsidiana=M((44, 36, 62), .9, fino=8), filo=M((138, 118, 178), .9, fino=8), greca=M((230, 92, 56), .2), greca2=M((66, 184, 170), .2))


def pararrayos_espada():
    """Una varilla de cobre con bobinas, y el rayo atrapado entre dos púas."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    rayo = [(0, -5, 0), (1.5, -1, 0), (-1.3, 2.4, 0), (1.5, 6, 0), (-1.2, 9.6, 0), (1.1, 13, 0), (0, 16, 0)]
    for q in (-1, 1):
        plana(e, e.tubo([(q * 1.4, -7, 0), (q * 3.5, -3.6, 0), (q * 3.5, 6, 0), (q * 2.9, 12.4, 0), (q * .5, 20.6, 0)], [1.1, 1.05, 1.05, .95, .12]), "hoja", .85)
        for yy in (-2, .2, 2.4):
            e.pon(e.aro((q * 3.5, yy, 0), 1.15, .42), "remache")
        e.pon(e.tubo([(0, -8.4, 0), (q * 4.6, -8.6, 0), (q * 6.8, -6.6, 0)], [1.1, .95, .7]), "guarda")
        e.pon(e.bola((q * 7, -5.8, 0), (1.35, 1.35, 1.3)), "guarda2")
    e.pon(e.tubo(rayo, [.62] * 7), "rayo")
    e.pon(e.bola((0, -7.6, 0), (2.5, 2.3, 1.9)), "guarda")
    e.pon(e.bola((0, -7.6, -1.5), (1.25, 1.25, .8)), "rayo")
    mango(e, -18, -9.6, 1.0, "puno")
    for k in range(5):
        e.pon(e.aro((0, -11 - 1.5 * k, 0), 1.1, .3), "remache")
    e.pon(e.bola((0, -19, 0), (1.5, 1.5, 1.5)), "guarda2")
    return e, "cobre", dict(rayo=M((150, 236, 255), 0, luz=True))


def rompeespadas_espada():
    """Un canto corta y el otro atrapa: los dientes de un rompeespadas, con una cadena en la guarda."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    h = hoja(e, -6.4, 20.8, 3.3, 2.8, 1.1, 6)
    e.pon(h, "hoja")
    for k in range(6):
        yy = -3 + k * 3.1
        e.quita(np.maximum(np.abs(y - yy - .25 * (x - 1)) - .72, .7 - x))
    e.tinta(np.maximum(np.maximum(np.abs(x + .6) - .42, np.maximum(-5 - y, y - 15)), e.d), "hoja2")
    e.tinta(np.maximum(x + 2.1, np.maximum(-6 - y, e.d)), "filo")
    for q in (-1, 1):
        e.pon(e.bloque((q * 3.8, -7.8, 0), (3.6, 1.15, 1.35), .3, giro(z=q * 12)), "guarda")
        e.pon(e.bloque((q * 7.4, -7, 0), (1.05, 1.9, 1.6), .4), "guarda2")
    for k, (a, b) in enumerate(((7.4, -9.6), (6.6, -11.6), (5.2, -13.4), (3.5, -15), (1.9, -16.6))):
        e.pon(e.aro((a, b, 0), .95, .4, giro(x=90, z=45) if k % 2 == 0 else giro(z=45)), "guarda2")
    e.pon(e.bloque((0, -7.9, -1), (1.7, 1.7, .9), .3, giro(z=45)), "joya")
    mango(e, -17.2, -9.2, 1.05, "puno")
    e.pon(e.bloque((0, -18.8, 0), (1.9, 1.6, 1.6), .5), "guarda")
    return e, "hierro", {}


def narval_espada():
    """Un cuerno de narval de cristal, retorcido, que sale de una ola."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    s = np.clip((y + 6) / 26.6, 0, 1)
    r = 2.5 * (1 - s) ** .8 + .12
    a = np.arctan2(x, -z)
    onda = np.cos(a * 2 - y * 1.35)
    e.pon(np.maximum((np.hypot(x, z) - r * (1 + .2 * onda)) * .8, np.maximum(-6 - y, y - 20.6)), "hoja")
    e.tinta(np.maximum(onda + .55, e.d), "surco")
    e.tinta(np.maximum(16.4 - y, e.d), "luz")
    for q in (-1, 1):
        # Dos olas que rompen hacia fuera.
        e.pon(e.tubo(list(curva([(0, -8.4, 0), (q * 4, -8.8, 0), (q * 7.6, -6.4, 0), (q * 8.2, -2.8, 0), (q * 5.8, -1.6, 0), (q * 4.9, -3.4, 0)], 24)), list(np.linspace(1.7, .45, 24))), "ola")
        for p, t in (((q * 7.9, -.6, 0), .6), ((q * 9.6, -2.4, 0), .5), ((q * 4.6, .2, 0), .5)):
            e.pon(e.bola(p, t), "espuma")
    e.tinta(np.maximum(np.maximum(-5.2 - y, .2 - np.abs(x) + 2.6), np.maximum(e.d, y + .6)), "espuma")
    e.pon(e.bola((0, -7.8, -.6), (2.1, 1.9, 1.7)), "guarda2")
    e.pon(e.bola((0, -7.8, -2), (1.05, 1.05, .7)), "luz")
    mango(e, -17.4, -9.4, 1.0, "puno")
    for yy in (-11.4, -14, -16.6):
        e.pon(e.aro((0, yy, 0), 1.0, .36), "guarda")
    # Cola de ballena en el pomo.
    for q in (-1, 1):
        plana(e, e.tubo([(0, -17.6, 0), (q * 1.8, -19, 0), (q * 4, -20.4, 0)], [1.1, 1.0, .2]), "guarda2", .75)
    return e, "diamante", dict(surco=M((40, 142, 186), .5), ola=M((34, 104, 172), .6, fino=12), espuma=M((228, 250, 255), .4))


# --- Picos ------------------------------------------------------------------------------------------------------------
def cornamenta_pico():
    """Las astas de un ciervo, atadas a una rama."""
    e = Escultura(P.CAJA_PICO, DADO)
    F._astil(e, 15)
    for q in (-1, 1):
        e.pon(e.tubo(list(curva([(0, 12.6, 0), (q * 4.4, 13.4, 0), (q * 9, 12.6, 0), (q * 12.4, 9, 0), (q * 13.8, 4.4, 0)], 20)), list(np.linspace(2.0, .2, 20))), "asta")
        for a, b, c, d, r in ((4, 13.6, 4.8, 19.6, 1.1), (7.4, 13.4, 9.4, 18.6, 1.0), (10.4, 11.6, 13.6, 14.4, .85)):
            e.pon(e.tubo([(q * a, b, 0), (q * (a * .6 + c * .4 + .4), (b + d) / 2, 0), (q * c, d, 0)], [r, r * .8, .12]), "asta", .4)
    for yy in (10.4, 12.2, 14, 15.8):
        e.pon(e.aro((0, yy, 0), 1.85, .7, giro(z=12 * (-1) ** int(yy))), "cuerda")
    for q, L, c in ((1, 5.4, "pluma"), (1, 3.8, "pluma2")):
        e.pon(P.pluma(e, (1.4, 10.4), (2.6 + (c == "pluma2") * 2, 10.4 - L), 1.0, -1.2, .45), c)
    return e, "madera", dict(asta=HUESO, pluma=PLUMA((214, 70, 52)), pluma2=PLUMA((240, 232, 210)))


def fosil_pico():
    """Un amonites en el centro y dos colmillos de piedra."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    F._astil(e, 11)
    for q in (-1, 1):
        e.pon(e.tubo(list(curva([(q * 2, 13.4, 0), (q * 7, 13.8, 0), (q * 11.4, 10.6, 0), (q * 14, 5, 0)], 18)), list(np.linspace(2.5, .15, 18))), "hoja")
    X, Y = x, y - 13.6
    r, a = np.hypot(X, Y), np.arctan2(Y, X)
    grueso = 2.5 - .22 * r
    e.pon(np.maximum(r - 5.4 - .25 * np.cos(a * 16), np.abs(z) - grueso), "concha")
    vuelta = (r / 1.9 - a / (2 * np.pi)) % 1
    e.tinta(np.maximum(np.abs(vuelta - .5) * 1.9 - .42, np.maximum(r - 5.3, e.d)), "surco")
    e.tinta(np.maximum(np.maximum(np.cos(a * 16) + .62, 3.4 - r), np.maximum(e.d, r - 5.9)), "surco")
    e.pon(e.bola((0, 13.6, -2.1), (.95, .95, .7)), "ambar")
    F._atado(e, 0, 1.0, 7.4, False)
    return e, "piedra", dict(concha=M((206, 178, 138), .35), surco=M((122, 92, 68), .1), ambar=M((255, 178, 52), 0, luz=True))


def corona_pico():
    """Una corona con rubíes ciñe la cabeza del pico."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    F._astil(e, 13)
    e.pon(P.cresta(e, 2.7, 1.5, 14.4, 12.2, .034, .45), "hoja")
    yc = 12.2 - .034 * x * x
    e.tinta(np.maximum(np.maximum(np.abs(y - yc - .8 * np.sin(x * 1.1)) - .36, np.abs(x) - 11), e.d), "hoja2")
    r = np.hypot(x, z)
    alto = 15.4 + 3.6 * np.abs(((np.arctan2(x, -z) / (np.pi / 3)) + .5) % 1 - .5) * -2 + 3.6
    e.pon(np.maximum(np.abs(r - 3.9) - .6, np.maximum(10.8 - y, (y - alto) * .7)), "guarda2")
    for yy in (10.9, 13.9):
        e.pon(e.aro((0, yy, 0), 4.0, .55), "guarda")
    for k in range(6):
        g = k * np.pi / 3
        p = np.array((np.sin(g) * 3.9, 19, -np.cos(g) * 3.9))
        e.pon(e.bola(p, .85), "guarda")
        e.pon(e.bola((np.sin(g) * 4.5, 12.4, -np.cos(g) * 4.5), (.95, .95, .95)), "joya" if k % 2 == 0 else "zafiro")
    e.pon(e.disco((0, 15, 0), 3.5, 1.4, .5), "puno")
    return e, "oro", dict(zafiro=M((44, 96, 214), .9, fino=10))


def geoda_pico():
    """Una geoda partida, llena de cristales, con dos puntas de diamante."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    F._astil(e, 10)
    for q in (-1, 1):
        for a, b, c, d, r in ((3, 14.4, 14.6, 8.2, 2.3), (3, 12.6, 11, 5.4, 1.5), (3, 15.6, 11.6, 14.8, 1.3)):
            e.pon(e.hueso((q * a, b, 0), (q * c, d, 0), r, .12), "hoja" if r != 1.5 else "hoja2")
    e.pon(e.bola((0, 13.6, .3), (5.6, 5.7, 4.2)), "roca", .3)
    e.quita(np.maximum(e.bola((0, 13.6, -3.4), (4.1, 4.2, 3.6)), z + .6))
    r = np.hypot(x, y - 13.6)
    e.tinta(np.maximum(r - 4.5, np.maximum(e.d, z + .2)), "orla")
    for k in range(9):
        g = k * 2.4
        R = .85 * k ** .5 * 1.35
        p = np.array((R * np.cos(g), 13.6 + R * np.sin(g), -.6))
        e.pon(e.hueso(p, p + np.array((np.cos(g) * .7, np.sin(g) * .7, -3.4 + .25 * k)), 1.05, .25), ("luz", "hoja", "hoja2")[k % 3])
    return e, "diamante", dict(roca=M((88, 94, 118), .2, dibujo=F.LASCAS), orla=M((224, 242, 250), .4))


def volcan_pico():
    """Un volcán en erupción: la lava corre hasta las dos puntas."""
    e = Escultura(P.CAJA_PICO, DADO)
    x, y, z = xyz(e)
    F._astil(e, 10)
    c = P.cresta(e, 3.0, 1.8, 14.4, 11.8, .034, .42)
    e.pon(c, "hoja")
    yc = 11.8 - .034 * x * x
    R = 5.2 - .62 * (np.floor((y - 8.6) / 1.2) * 1.2 - .8)
    e.pon(np.maximum((np.hypot(x, z * 1.25) - R) * .75, np.maximum(8.6 - y, y - 16.6)), "roca")
    e.tinta(np.maximum(np.abs(y - yc - .7 * np.sin(x * 1.2)) - .5, np.maximum(np.maximum(np.abs(x) - 12.4, 3.4 - np.abs(x)), e.d)), "luz")
    rio = np.minimum(np.abs(x - .7 * np.sin(y * 1.3)) - .7, np.minimum(np.abs(x - 2 + .55 * (y - 11)) - .4, np.abs(x + 2 - .5 * (y - 11)) - .4))
    e.tinta(np.maximum(rio, np.maximum(np.maximum(9.4 - y, z + .5), e.d)), "luz")
    e.pon(e.disco((0, 16.6, 0), 1.9, .5, .2), "luz")
    for a, b, r in ((0, 20, .95), (-2.2, 19, .75), (2.4, 18.8, .75)):
        e.pon(e.tubo([(a * .3, 16.6, 0), (a * .8, 18, 0), (a, b, 0)], [.8, .65, r * .5]), "luz")
        e.pon(e.bola((a, b, 0), r), "llama")
    return e, "netherita", dict(roca=M((74, 62, 70), .2, dibujo=F.LASCAS), llama=M((255, 206, 84), 0, luz=True))


# --- Lanzas -----------------------------------------------------------------------------------------------------------
def espino_lanza():
    """Una rama de espino con la punta endurecida al fuego y una rosa."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    asta(e, 9, .95)
    e.pon(e.hueso((0, 8, 0), (0, 20.6, 0), 2.1, .15), "hoja")
    e.tinta(np.maximum(16.2 + .6 * np.sin(x * 3) - y, e.d), "tizon")
    e.pon(e.tubo([(np.sin(s * 12) * 1.5, 12 * s, -np.cos(s * 12) * 1.5) for s in np.linspace(0, 1, 30)], [.5] * 30), "guarda2")
    for q, yy, L in ((1, 9.4, 4.4), (-1, 11.4, 4.0), (1, 13.4, 2.8), (-1, 5, 2.4), (1, 2.6, 2.2)):
        e.pon(e.hueso((q * .6, yy, 0), (q * (1.2 + L), yy + L * .5, 0), 1.05, .1), "guarda")
    for k in range(5):
        g = k * 2 * np.pi / 5
        e.pon(e.bola((-1.9 + 1.15 * np.cos(g), 7.4 + 1.15 * np.sin(g), -1.6), (1.15, 1.15, .7)), "rosa")
    e.pon(e.bola((-1.9, 7.4, -2.2), (.8, .8, .6)), "rosa2")
    for a, b in ((-5.2, 5.4), (-4.6, 9.4)):
        e.pon(P.pluma(e, (-2.4, 7.4), (a, b), .95, -1, .5), "joya")
    return e, "madera", dict(rosa=M((222, 48, 70), .25), rosa2=M((150, 22, 46), .2), tizon=M((58, 42, 38), .2))


def silex_lanza():
    """Una gran hoja de sílex tallado, con plumas colgadas."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    asta(e, 8)
    w = 4.3 * np.sin(np.pi * np.clip((y - 4.6) / 16.2, 0, 1) ** .72) ** .8 + .35 * np.sin(y * 2.3)
    e.pon(np.maximum((np.abs(x) / np.maximum(w, .02) + np.abs(z) / 1.1 - 1) * np.minimum(np.maximum(w, .02), 1.1) * .7, np.maximum(5 - y, y - 20.7)), "silex")
    e.tinta(np.maximum(np.maximum(w - 1.1 - np.abs(x), 7 - y), e.d), "filo")
    for yy in (3.2, 4.8, 6.4):
        e.pon(e.aro((0, yy, 0), 1.25, .62), "cuerda")
    for q, a, b, c in ((-1, 5.6, -2.6, "pluma"), (-1, 3.2, -4, "pluma2"), (1, 4.6, -3, "pluma")):
        e.pon(P.pluma(e, (q * 1, 3), (q * a, b), 1.15, -.2, .5), c)
    return e, "piedra", dict(silex=M((96, 104, 122), .5, fino=10, dibujo=F.LASCAS), pluma=PLUMA((66, 172, 168)), pluma2=PLUMA((236, 230, 212)))


def arpon_lanza():
    """Un arpón de ballenero, con sus garfios y el cabo enrollado."""
    e = Escultura(CAJA, DADO)
    asta(e, 8)
    e.pon(e.hueso((0, 7, 0), (0, 19, 0), .95, .8), "hoja")
    plana(e, e.hueso((0, 15, 0), (0, 20.9, 0), 2.1, .1), "hoja", .8)
    for q in (-1, 1):
        plana(e, e.tubo([(0, 18.4, 0), (q * 3, 15.4, 0), (q * 4.8, 11.4, 0)], [1.1, 1.0, .1]), "hoja", .8)
        plana(e, e.tubo([(0, 12.4, 0), (q * 2.2, 10.4, 0), (q * 3.4, 7.8, 0)], [.9, .8, .1]), "hoja", .75)
    e.pon(e.hueso((0, 5.4, 0), (0, 8.4, 0), 1.45), "guarda")
    e.pon(e.aro((1.9, 6.2, 0), 1.1, .42, CARA), "guarda2")
    for k in range(5):
        e.pon(e.aro((0, 3.8 - k * 1.05, 0), 1.35, .6, giro(z=6 * (-1) ** k)), "cabo")
    e.pon(e.tubo(list(curva([(1.9, 5.2, -.4), (4.6, 2.4, -.4), (4.4, -2.6, -.4), (1.2, -4, -.8)], 18)), [.5] * 18), "cabo")
    return e, "cobre", dict(cabo=M((222, 196, 142), .1, dibujo=F.VUELTAS))


def sol_lanza():
    """Un sol con rayos, del que sale la punta."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    asta(e, 8)
    for k in range(12):
        g = k * np.pi / 6 + np.pi / 12
        L = 7.4 if k % 2 else 6
        plana(e, e.hueso((3 * np.cos(g), 10 + 3 * np.sin(g), 0), (L * np.cos(g), 10 + L * np.sin(g), 0), 1.05, .15), "guarda2" if k % 2 else "hoja", .7)
    e.pon(e.hueso((0, 12, 0), (0, 20.8, 0), 1.7, .1), "filo")
    e.pon(e.disco((0, 10, 0), 4.1, 1.1, .3, CARA), "hoja")
    e.pon(e.aro((0, 10, -.9), 3.7, .5, CARA), "guarda")
    e.pon(e.bola((0, 10, -.9), (2.3, 2.3, 1.1)), "sol")
    e.pon(e.hueso((0, 3.4, 0), (0, 6, 0), 1.3, 1.7), "guarda")
    return e, "oro", dict(sol=M((255, 150, 46), 0, luz=True))


def luna_lanza():
    """Una luna creciente de diamante que abraza una estrella."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    asta(e, 6)
    luna = np.maximum(np.hypot(x, y - 12) - 7.6, 6.3 - np.hypot(x, y - 14.6))
    plana(e, luna, "hoja", .95)
    e.tinta(np.maximum(np.maximum(6.9 - np.hypot(x, y - 12), luna), e.d), "filo")
    X, Y = np.abs(x), np.abs(y - 14.2)
    estrella = np.minimum(X * 3.1 + Y, X + Y * 3.1) - 4.6
    plana(e, estrella * .35, "luz", .75)
    e.pon(e.hueso((0, 6.4, 0), (0, 10.6, 0), .6, .5), "guarda")
    e.pon(e.bola((0, 4.6, 0), (1.9, 1.9, 1.7)), "guarda")
    e.pon(e.bola((0, 4.6, -1.5), (.9, .9, .6)), "luz")
    for q in (-1, 1):
        e.pon(e.hueso((q * 1, 3.8, 0), (q * 3.8, 1, 0), .95, .1), "hoja2")
    return e, "diamante", {}


def guadana_lanza():
    """Una guadaña negra con el filo al rojo."""
    e = Escultura(CAJA, DADO)
    x, y, z = xyz(e)
    asta(e, 17)
    c = curva([(2.4, 17.6, 0), (-2, 18.4, 0), (-6.6, 16.2, 0), (-9.6, 11, 0), (-10.4, 2.6, 0)], 30)
    d = e.tubo(list(c), list(3.0 * (1 - np.linspace(0, 1, 30)) ** .7 + .1))
    plana(e, d, "hoja", .85)
    dentro = np.hypot((x - 1.5) * .9, y - 5) - 10.9
    e.tinta(np.maximum(np.maximum(dentro, x + 1.4), np.maximum(d, e.d)), "luz")
    for a, b, p, q in ((-2.4, 19.4, -3.8, 20.9), (-6.6, 17, -9, 19)):
        plana(e, e.hueso((a, b - .8, 0), (p, q, 0), 1.05, .1), "hoja", .75)
    plana(e, e.tubo([(1.6, 17.4, 0), (4.4, 17, 0), (6, 14.6, 0)], [1.5, 1.0, .1]), "guarda2", .8)
    e.pon(e.bola((0, 16.8, 0), (2.0, 2.3, 1.8)), "guarda")
    e.pon(e.bola((0, 16.8, -1.6), (1.0, 1.2, .6)), "luz")
    for yy in (13.6, 11.8, 10):
        e.pon(e.aro((0, yy, 0), .95, .4), "guarda2")
    return e, "netherita", {}


TALLAS = (bambu_espada, cornamenta_pico, espino_lanza, obsidiana_espada, fosil_pico, silex_lanza, pararrayos_espada, arpon_lanza,
          rompeespadas_espada, corona_pico, sol_lanza, narval_espada, geoda_pico, luna_lanza, volcan_pico, guadana_lanza)


def arma(n):
    e, m, suyos = next(f for f in TALLAS if f.__name__ == n)()
    return e, F.paleta(m) | suyos


TODOS = [f.__name__ for f in TALLAS]
#: Los nombres van en juego/Aspectos.java; aquí, el material en el que se ve cada uno.
MATERIAL = {"bambu_espada": "madera", "obsidiana_espada": "piedra", "pararrayos_espada": "cobre", "rompeespadas_espada": "hierro", "narval_espada": "diamante", "cornamenta_pico": "madera", "fosil_pico": "piedra", "corona_pico": "oro", "geoda_pico": "diamante", "volcan_pico": "netherita", "espino_lanza": "madera", "silex_lanza": "piedra", "arpon_lanza": "cobre", "sol_lanza": "oro", "luna_lanza": "diamante", "guadana_lanza": "netherita"}
MODELOS = {n: (lambda n=n: arma(n)) for n in TODOS}

if __name__ == "__main__":
    F.ejecutar(MODELOS, [n for n in TODOS if n.endswith("_lanza")])
