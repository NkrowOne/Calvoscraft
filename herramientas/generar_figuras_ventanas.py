#!/usr/bin/env python3
"""La figura de la cabecera de cada ventana con objetos (cliente/Estacion.java) y de cada clase de receta: el mueble en miniatura, hecho de cubos como las de generar_iconos_titulo.py.

  python3 herramientas/generar_figuras_ventanas.py [/tmp/hoja.png]

Una figura nueva es una función más con @figura. Con una ruta, guarda además una hoja con todas para revisarlas.
"""
import math
import sys

from PIL import Image

from generar_iconos_titulo import HIERRO, LETRA, MADERA, MADERA2, ORO, ORO2, PIEDRA, PIEDRA2, ROJO, Mini
from generar_menu_ivy import RES

LADO = 184  # como las de generar_iconos_titulo.py
FIGURAS = {}
ROBLE, ROBLE2, ABETO, ABETO2, HUMO = (186, 146, 90), (136, 98, 56), (130, 92, 54), (92, 62, 36), (226, 232, 242)
GRIS, GRIS2, CARBON, BRASA, LLAMA = (142, 146, 156), (104, 108, 120), (44, 46, 58), (255, 138, 44), (255, 214, 92)
OBSIDIANA, OBSIDIANA2, TURQUESA, GRANATE = (46, 38, 74), (30, 26, 52), (72, 220, 208), (186, 44, 54)
LETRA.update({
    "1": ROBLE, "2": ROBLE2, "3": ABETO, "4": ABETO2, "5": GRIS, "6": GRIS2, "7": CARBON, "8": BRASA, "9": LLAMA, "t": TURQUESA, "T": (34, 132, 132), "q": OBSIDIANA, "Q": OBSIDIANA2, "e": GRANATE, "E": (132, 28, 40),
    "u": (150, 104, 158), "U": (112, 72, 122), "i": (232, 238, 246), "I": (174, 182, 196), "j": (236, 216, 168), "J": (204, 176, 118), "d": (222, 134, 84), "D": (172, 92, 54), "=": (104, 52, 34),
})


def figura(f):
    FIGURAS[f.__name__] = f
    return f


def tablas(w, h, a="1", b="2", cada=4):
    """Un frente de tablas: el canto oscuro y una junta cada tantas filas."""
    return [b * w if y in (0, h - 1) else b + (b if y % cada == 0 else a) * (w - 2) + b for y in range(h)]


@figura
def cofre():
    m = Mini(21, 30, 18)
    m.caja(-7, 0, -7, 7, 9, 7, ROBLE, tablas(14, 9), tablas(14, 9))
    m.caja(-7, 9, -7, 7, 14, 7, ROBLE, tablas(14, 5, cada=9), tablas(14, 5, cada=9), tablas(14, 14))
    m.caja(-7.05, 8.6, -7.05, 7.05, 9.3, 7.05, (70, 46, 26), liso=True)
    m.caja(-1.4, 7, -8.2, 1.4, 11, -7, HIERRO, ["iiI", "iIn", "iiI", "IIn"])
    return m


@figura
def barril():
    m = Mini(22, 30, 20)
    duelas = ["343343343343"] * 16
    for y in (2, 3, 12, 13):
        duelas[y] = "777777777777"
    for y in (1, 14):
        duelas[y] = "444444444444"
    m.caja(-6.6, 0, -6.6, 6.6, 15, 6.6, ABETO, duelas, duelas, ["444444444444", *["4" + "3343343343"[:10] + "4"] * 10, "444444444444"])
    m.caja(-2, 15, -2, 2, 15.5, 2, CARBON, liso=True)
    return m


@figura
def cofre_ender():
    m = Mini(21, 30, 18)
    l = ["QQQQQQQQQQQQQQ", *["QqqqqqqqqqqqqQ"] * 7, "QQQQQQQQQQQQQQ"]
    m.caja(-7, 0, -7, 7, 9, 7, OBSIDIANA, l, l)
    m.caja(-7, 9, -7, 7, 14, 7, OBSIDIANA, [l[0], *l[1:4], l[0]], [l[0], *l[1:4], l[0]], ["QQQQQQQQQQQQQQ", *["QqqqqqqqqqqqqQ"] * 3, *["QqqqTTTTTTqqqQ"] * 1, *["QqqqTttttTqqqQ"] * 4, *["QqqqTTTTTTqqqQ"] * 1, *["QqqqqqqqqqqqqQ"] * 3, "QQQQQQQQQQQQQQ"])
    m.caja(-7.05, 8.6, -7.05, 7.05, 9.3, 7.05, (16, 14, 30), liso=True)
    m.caja(-1.8, 6.6, -8.4, 1.8, 11.2, -7, TURQUESA, ["tttt", "tnnt", "tnnt", "Tttt"])
    return m


@figura
def shulker():
    m = Mini(21, 30, 18)
    m.caja(-6.8, 0, -6.8, 6.8, 7, 6.8, (150, 104, 158), ["UUUUUUUUUUUUUU", *["UuuuuuuuuuuuuU"] * 5, "UUUUUUUUUUUUUU"], ["UUUUUUUUUUUUUU", *["UuuuuuuuuuuuuU"] * 5, "UUUUUUUUUUUUUU"])
    tapa = ["UUUUUUUUUUUUUU", *["UuuuuuuuuuuuuU"] * 5, "UUuuuuuuuuuuUU", "UUUU......UUUU".replace(".", "U")]
    m.caja(-7.6, 5.6, -7.6, 7.6, 13.6, 7.6, (162, 114, 170), tapa, tapa, ["UUUUUUUUUUUUUU", *["UuuuuuuuuuuuuU"] * 12, "UUUUUUUUUUUUUU"])
    m.caja(-3, 5.2, -7.75, 3, 7.2, 7.75, (78, 46, 88), liso=True)
    m.caja(-7.75, 5.2, -3, 7.75, 7.2, 3, (78, 46, 88), liso=True)
    return m


@figura
def mesa():
    """La mesa de trabajo, con la cuadrícula encima y las herramientas en el frente."""
    m = Mini(22, 32, 24)
    frente = ["44444444444444", "41111111111114", "4iiiii111hh114", "4iIiIi11hhhh14", "4222m2222m2224", "4111m1111m1114", "4111m1111m1114", "42222222222224", "41111111111114", "41111111111114", "42222222222224", "44444444444444"]
    raya, hueco, borde = "11" + "=" * 10 + "11", "11=DD=DD=DD=11", "1" * 14
    m.caja(-7, 0, -7, 7, 12, 7, ROBLE, frente, frente)
    m.caja(-7.6, 12, -7.6, 7.6, 14.4, 7.6, ROBLE2, None, None, [borde, borde, *[raya, hueco, hueco] * 3, raya, borde, borde])
    return m


def brasero(m, y0, y1, medio=4.0, z=-7.0):
    """La boca de un horno, con su fuego dentro."""
    m.caja(-medio, y0, z - 0.35, medio, y1, z, CARBON, ["77777777", "77788777", "77899877", "78999987"], liso=True)


@figura
def horno():
    m = Mini(22, 30, 18)
    p = ["65565565565565", "55556555655556", "56555565555655"] * 5
    m.caja(-7, 0, -7, 7, 14, 7, GRIS, p[:14], p[:14], p[:14])
    m.caja(-7.5, 12.6, -7.5, 7.5, 15, 7.5, (170, 174, 184))
    m.caja(-5.2, 1.4, -7.5, 5.2, 7, -7, GRIS2, liso=True)
    brasero(m, 2.2, 6.2, z=-7.4)
    m.caja(-4.4, 9, -7.3, 4.4, 10.6, -7, CARBON, liso=True)
    return m


@figura
def alto_horno():
    m = Mini(23, 30, 18)
    chapa = (112, 118, 132)
    m.caja(-7, 0, -7, 7, 12, 7, chapa, ["66666666666666", *["65555555555556"] * 10, "66666666666666"], ["66666666666666", *["65555555555556"] * 10, "66666666666666"])
    m.caja(-5.6, 12, -5.6, 5.6, 14, 5.6, HIERRO)
    m.caja(-3.6, 14, -3.6, 3.6, 17, 3.6, chapa)
    m.caja(-2.4, 17, -2.4, 2.4, 17.4, 2.4, BRASA, liso=True)
    for x in (-3.3, 3.3):
        m.caja(x - 2.5, 5, -7.5, x + 2.5, 10, -7, CARBON, ["77777", "78887", "79997", "78987"], liso=True)
    m.caja(-5.8, 1.6, -7.4, 5.8, 3.4, -7, CARBON, liso=True)
    return m


@figura
def ahumador():
    m = Mini(23, 30, 18)
    tronco = ["43334333433343"] * 13
    m.caja(-7, 0, -7, 7, 13, 7, ABETO, tronco, tronco)
    m.caja(-7.5, 0, -7.5, 7.5, 2, 7.5, GRIS2)
    m.caja(-7.5, 11.6, -7.5, 7.5, 14, 7.5, GRIS)
    m.caja(-5, 3.2, -7.4, 5, 10.4, -7, GRIS2, liso=True)
    brasero(m, 4, 9.4, z=-7.3)
    for x, y, r in ((-2, 15.6, 1.8), (0.6, 18.2, 2.2), (-1.4, 21, 1.6)):
        m.caja(x - r, y - r * 0.7, -r, x + r, y + r * 0.7, r, HUMO, liso=True)
    return m


@figura
def tolva():
    m = Mini(23, 30, 26)
    c, c2 = (92, 98, 114), (62, 66, 82)
    m.caja(-8, 9, -8, 8, 15, 8, c)
    m.caja(-6, 15, -6, 6, 15.1, 6, (22, 24, 36), liso=True)
    for a in ((-8, -8, 8, -6), (-8, 6, 8, 8), (-8, -6, -6, 6), (6, -6, 8, 6)):
        m.caja(a[0], 15, a[1], a[2], 16, a[3], (126, 134, 152))
    m.caja(-5, 4, -5, 5, 9, 5, c)
    m.caja(-2.2, 0, -2.2, 2.2, 4, 2.2, c2)
    return m


@figura
def dispensador():
    m = Mini(22, 30, 18)
    p = ["65565565565565", "55556555655556", "56555565555655"] * 5
    m.caja(-7, 0, -7, 7, 14, 7, GRIS, p[:14], p[:14], p[:14])
    m.caja(-4, 3.6, -7.9, 4, 10.4, -7, (176, 180, 190), liso=True)
    m.caja(-2.6, 5, -8.2, 2.6, 9, -7.8, CARBON, ["77777", "77777", "77877"], liso=True)
    for x in (-5.6, 4.2):
        m.caja(x, 9.6, -7.3, x + 1.4, 11, -7, CARBON, liso=True)
    return m


@figura
def fabricador():
    m = Mini(22, 32, 24)
    cara = ["66666666666666", "65555555555556", "65777777777756", "65711711711756", "65711711711756", "65777777777756", "65711711711756", "65711711711756", "65777777777756", "65711711711756", "65711711711756", "65777777777756", "65555555555556", "66666666666666"]
    m.caja(-7, 0, -7, 7, 14, 7, GRIS2, cara, ["66666666666666", *["65555555555556"] * 12, "66666666666666"])
    m.caja(-7.4, 13.4, -7.4, 7.4, 15, 7.4, (196, 122, 84))
    m.caja(-3, 15, -3, 3, 16, 3, ROJO, liso=True)
    return m


@figura
def yunque():
    m = Mini(21, 32, 18)
    a, b = (116, 124, 142), (84, 91, 110)
    m.caja(-6, 0, -5, 6, 2.6, 5, b)
    m.caja(-4.4, 2.6, -3.6, 4.4, 4.4, 3.6, a)
    m.caja(-2.6, 4.4, -2.4, 2.6, 8, 2.4, b)
    m.caja(-7.6, 8, -4, 7.6, 13.4, 4, a)
    m.caja(-10.4, 9.8, -2.4, -7.6, 13.4, 2.4, a)
    m.caja(-7.6, 13.4, -4, 7.6, 14, 4, HIERRO)
    m.caja(3, 14, -1.4, 6, 14.9, 1.4, (255, 158, 66), liso=True)
    return m


@figura
def afiladora():
    m = Mini(22, 34, 16)
    for x in (-6.4, 4.6):
        m.caja(x, 0, -2, x + 1.8, 9, 2, ABETO)
        m.caja(x - 0.3, 7, -2.6, x + 2.1, 11, 2.6, ABETO2)
    # La rueda, redonda a base de cajas.
    for r, h in ((6.6, 2.6), (6.0, 4.0), (4.8, 5.4), (3.2, 6.4), (1.8, 6.8)):
        m.caja(-4, 9 - h, -r, 4, 9 + h, r, (176, 180, 190))
    m.caja(-5.2, 8, -1, 5.2, 10, 1, CARBON, liso=True)
    for x, y, z in ((1.6, 14.6, -6.6), (3.4, 12.6, -8.6), (-0.6, 16.6, -5.6)):
        m.caja(x - 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5, LLAMA, liso=True)
    return m


@figura
def herreria():
    m = Mini(22, 32, 22)
    frente = ["77777777777777", "77777777777777", "43333333333334", "43355555555334", "43356666665334", "43333355333334", "43333355333334", "43333333333334", "44444444444444", "43333333333334", "44444444444444"]
    m.caja(-7, 0, -7, 7, 11.6, 7, ABETO, frente, frente)
    m.caja(-7.6, 11.6, -7.6, 7.6, 14, 7.6, (78, 84, 104))
    g = dict(gira=(0, 30, 0), centro=(0, 15, 0))
    m.caja(-0.9, 14, -5.4, 0.9, 15.6, 5.4, MADERA, **g)
    m.caja(-3.4, 14, -6.6, 3.4, 17.4, -3, HIERRO, **g)
    return m


@figura
def encantar():
    m = Mini(23, 30, 20)
    m.caja(-7, 0, -7, 7, 8, 7, OBSIDIANA, ["QQQQQQQQQQQQQQ", *["QqqqqqqqqqqqqQ"] * 6, "QQQQQQQQQQQQQQ"], ["QQQQQQQQQQQQQQ", *["QqqqqqqqqqqqqQ"] * 6, "QQQQQQQQQQQQQQ"])
    m.caja(-7.3, 8, -7.3, 7.3, 9.6, 7.3, GRANATE)
    m.caja(-7.4, 5, -3, 7.4, 9.5, 3, GRANATE, None, ["eeeeee", "eEEEEe", "eeeeee"])
    m.caja(-3, 5, -7.4, 3, 9.5, 7.4, GRANATE, ["eeeeee", "eEEEEe", "eeeeee"])
    for x in (-7.5, 5.3):
        for z in (-7.5, 5.3):
            m.caja(x, 7.6, z, x + 2.2, 10.2, z + 2.2, (104, 226, 238), liso=True)
    for q in (-1, 1):
        g = dict(gira=(-24, 0, q * 20), centro=(0, 14.4, 0))
        m.caja(min(0, q * 6.2), 13.6, -4.4, max(0, q * 6.2), 14.4, 4.4, (150, 62, 48), **g)
        m.caja(min(q * 0.3, q * 5.7), 14.4, -3.9, max(q * 0.3, q * 5.7), 15.3, 3.9, (250, 240, 214), None, None, ["jjjjj", "jJJJj", "jjjjj", "jJJJj", "jjjjj", "jJJJj", "jjjjj"], **g)
    return m


@figura
def pociones():
    m = Mini(23, 28, 20)
    m.caja(-7, 0, -3, 7, 1.8, 7, GRIS)
    m.caja(-4, 0, -7, 4, 1.8, -3, GRIS)
    m.caja(-0.9, 1.8, -0.9, 0.9, 17, 0.9, LLAMA)
    m.caja(-1.4, 15.6, -1.4, 1.4, 18, 1.4, BRASA, liso=True)
    m.caja(-6, 11.6, -0.6, 6, 12.6, 0.6, GRIS2)
    for x, z, c in ((-5.4, 1.4, (236, 92, 168)), (5.4, 1.4, (84, 190, 250)), (0, -5, (130, 226, 112))):
        m.caja(x - 2.5, 3, z - 2.5, x + 2.5, 7.8, z + 2.5, c, ["iiiii", *["".join("i" if k == 1 else "." for k in range(5))] * 0][:0] or None)
        m.caja(x - 1.1, 7.8, z - 1.1, x + 1.1, 10, z + 1.1, (224, 236, 248))
        m.caja(x - 1.4, 10, z - 1.4, x + 1.4, 11, z + 1.4, (160, 112, 66))
    return m


@figura
def telar():
    m = Mini(22, 30, 18)
    m.caja(-7, 0, -5, 7, 2.4, 7, ROBLE)
    for x in (-7, 5):
        m.caja(x, 2.4, 1, x + 2, 15, 4, ROBLE2)
    m.caja(-7.6, 14, 0, 7.6, 16, 5, ROBLE)
    m.caja(-5, 6, 1.6, 5, 14, 2.6, (246, 248, 252), ["iIiIiIiIiI"] * 8)
    m.caja(-5, 1.6, -5.6, 5, 2.9, 1.6, ROJO, None, None, ["ssssssssss", "rrrrrrrrrr", "wwwwwwwwww", "zzzzzzzzzz", "rrrrrrrrrr", "ssssssssss"])
    m.caja(-5, 2.9, 0.4, 5, 8, 1.6, ROJO, ["ssssssssss", "zzzzzzzzzz", "wwwwwwwwww", "rrrrrrrrrr", "ssssssssss"])
    m.caja(-7.6, 8, -0.4, 7.6, 9.2, 0.8, ABETO2)
    return m


@figura
def cartografia():
    m = Mini(22, 32, 26)
    m.caja(-7, 0, -7, 7, 11, 7, ABETO, tablas(14, 11, "3", "4"), tablas(14, 11, "3", "4"))
    m.caja(-7.6, 11, -7.6, 7.6, 13, 7.6, ABETO2)
    mapa = ["JjjjjjjjjjJ", "jvvvjjaaaaj", "jvVvvjjaaaj", "jvvvvvjjaaj", "jjvvvrvjjjj", "jjjvvvrvvjj", "jaajjvvrvvj", "jaaajjvvrrj", "jaaaajjvvrj", "JjjjjjjjjjJ"]
    m.caja(-6, 13, -6, 6, 13.6, 6, (236, 216, 168), None, None, mapa)
    m.caja(3.6, 13.6, -5, 5, 19, -3.6, ROJO, gira=(0, 0, -16), centro=(4.3, 13.6, -4.3))
    return m


@figura
def cortapiedras():
    m = Mini(22, 32, 18)
    m.caja(-7, 0, -7, 7, 7, 7, GRIS, ["65565565565565", "55556555655556", "56555565555655", "66666666666666", "55655655655655", "65555655565555", "66666666666666"])
    m.caja(-7, 7, -7, 7, 8, 7, (170, 174, 184))
    # La hoja, redonda y con dientes.
    for w, h in ((6.4, 2.6), (5.6, 4.2), (4.2, 5.6), (2.4, 6.4)):
        m.caja(-w, 8, -0.5, w, 8 + h, 0.5, HIERRO, liso=True)
    for a in range(20, 180, 20):
        x, y = 6.5 * math.cos(math.radians(a)), 8 + 6.3 * math.sin(math.radians(a))
        m.caja(x - 0.7, y - 0.7, -0.45, x + 0.7, y + 0.7, 0.45, (232, 238, 246), liso=True)
    m.caja(-1.1, 8.6, -0.8, 1.1, 10.8, 0.8, CARBON, liso=True)
    return m


@figura
def faro():
    m = Mini(24, 30, 18)
    m.caja(-6, 0, -6, 6, 2.6, 6, OBSIDIANA)
    m.caja(-3, 2.6, -3, 3, 10.6, 3, (150, 244, 246), liso=True)
    m.caja(-1.4, 10.6, -1.4, 1.4, 22, 1.4, (206, 252, 255), liso=True)
    vidrio = (196, 226, 240)
    for x in (-7.4, 6.2):
        for z in (-7.4, 6.2):
            m.caja(x, 0, z, x + 1.2, 14.4, z + 1.2, vidrio, liso=True)
        for y in (0, 13.2):
            m.caja(x, y, -7.4, x + 1.2, y + 1.2, 7.4, vidrio, liso=True)
    for z in (-7.4, 6.2):
        for y in (0, 13.2):
            m.caja(-7.4, y, z, 7.4, y + 1.2, z + 1.2, vidrio, liso=True)
    return m


def vecino(tunica, mangas=None, sobre=None, cara=None):
    """Un aldeano de medio cuerpo. @param sobre lo que lleva en la cabeza y delante de la ropa"""
    m = Mini(21, 26, 10)
    piel = (206, 158, 124)
    viejo = {c: LETRA[c] for c in "kK"}
    LETRA.update({"k": piel, "K": tuple(v * 0.8 for v in piel)})
    m.caja(-4.4, 6.6, -4.4, 4.4, 16.6, 4.4, piel, cara or ["kkkkkkkk", "kkkkkkkk", "kkkkkkkk", "xxxxxxxx", "kwvkkvwk", "kkkkkkkk", "kkkkkkkk", "kkKKKKkk", "kkkkkkkk"])
    LETRA.update(viejo)
    m.caja(-1.1, 7.4, -6.4, 1.1, 11.4, -4.4, tuple(v * 0.9 for v in piel))
    m.caja(-5.4, 0, -3.4, 5.4, 6.6, 3.4, tunica)
    m.caja(-6.6, 1.4, -5.6, 6.6, 4.6, -3.2, mangas or tuple(v * 1.14 for v in tunica))
    if sobre:
        sobre(m)
    return m


def mandil(m, color):
    m.caja(-3.6, 0, -3.8, 3.6, 1.5, -3.3, color, liso=True)
    m.caja(-3.6, 4.5, -3.8, 3.6, 6.4, -3.3, color, liso=True)


def paja(m):
    m.caja(-4.9, 15, -4.9, 4.9, 17.6, 4.9, (226, 182, 84))
    m.caja(-7, 14.6, -7, 7, 15.4, 7, (238, 198, 98))


def libro_encima(m):
    """El bibliotecario: gafas y un libro abierto en la cabeza."""
    for x in (-3.9, 0.7):
        m.caja(x, 10.6, -5.0, x + 3.2, 13.4, -4.4, (244, 206, 96), ["ooo", "oio", "ooo"], liso=True)
    m.caja(-6.4, 16.6, -4.8, 6.4, 17.6, 4.8, (170, 40, 48))
    m.caja(-5.8, 17.6, -4.3, -0.2, 18.8, 4.3, (246, 238, 214))
    m.caja(0.2, 17.6, -4.3, 5.8, 18.8, 4.3, (246, 238, 214))


def monoculo(m):
    """El cartógrafo: un monóculo y un mapa enrollado."""
    m.caja(0.5, 10.4, -5.0, 3.9, 13.6, -4.4, (244, 206, 96), ["ooo", "oio", "ooo"], liso=True)
    m.caja(3.4, 7.4, -4.9, 3.9, 10.4, -4.5, (244, 206, 96), liso=True)
    m.caja(-5.2, 4.8, -7.2, 5.2, 6.8, -5.2, (238, 220, 172), gira=(0, 0, 8))


def casulla(m):
    """El clérigo: capucha y banda de oro."""
    m.caja(-4.8, 14.6, -4.7, 4.8, 17.4, 4.8, (126, 62, 142))
    m.caja(-4.9, 9, -2, 4.9, 15, 4.9, (126, 62, 142))
    m.caja(-1.2, 4.6, -3.8, 1.2, 6.6, -3.3, ORO, liso=True)
    m.caja(-1.2, 0, -3.8, 1.2, 1.5, -3.3, ORO, liso=True)


def carnicero(m):
    m.caja(-4.7, 14.2, -4.7, 4.7, 16, 4.7, (198, 48, 52))
    mandil(m, (236, 232, 226))


def pescador(m):
    m.caja(-4.8, 15, -4.8, 4.8, 18, 4.8, (156, 132, 96))
    m.caja(-6, 14.4, -6, 6, 15.4, 6, (134, 110, 78))
    m.caja(1.4, 15.6, -5.2, 3.8, 17.6, -4.8, (92, 190, 214), liso=True)


def flechero(m):
    m.caja(-4.8, 14.8, -4.8, 4.8, 17.8, 4.8, (92, 124, 62))
    m.caja(-4.8, 14.4, -7.4, 4.8, 15.4, -4.6, (76, 104, 50))
    m.caja(3.6, 16, -1, 4.6, 22, 0.8, (240, 240, 236), gira=(0, 0, -16))


def peletero(m):
    mandil(m, (150, 88, 46))
    for x in (-6.9, 3.5):
        m.caja(x, 1.1, -5.9, x + 3.4, 4.9, -2.9, (122, 70, 36))


def albanil(m):
    mandil(m, (70, 74, 86))
    for x in (-6.9, 3.5):
        m.caja(x, 1.1, -5.9, x + 3.4, 4.9, -2.9, (172, 176, 186))


def pastor(m):
    m.caja(-4.9, 14.8, -4.9, 4.9, 18, 4.9, (244, 240, 230))
    m.caja(-5.6, 14.2, -5.6, 5.6, 15.6, 5.6, (226, 220, 206))


def herrero(m):
    mandil(m, (64, 58, 60))
    m.caja(-5, 4.7, -7.2, 6.4, 6.3, -5.6, MADERA)
    m.caja(-7.6, 3, -8, -4, 7.8, -4.8, HIERRO)


def parche(m):
    """El armero que vende armas: un parche en el ojo."""
    mandil(m, (64, 58, 60))
    m.caja(-4.6, 13.2, -4.6, 4.6, 14.2, 4.6, CARBON, liso=True)
    m.caja(0.6, 10.4, -4.9, 3.8, 13.6, -4.4, CARBON, liso=True)


def careta(m):
    """El que hace armaduras: la careta de soldar levantada."""
    m.caja(-4.9, 13.4, -7.6, 4.9, 18.6, -4.4, (88, 92, 104), ["6666666666", "6777777776", "6788888876", "6777777776", "6666666666"], gira=(-24, 0, 0))
    m.caja(-4.8, 13, -4.6, 4.8, 14.4, 4.7, CARBON)
    mandil(m, (64, 58, 60))


def capucha(m):
    """El vendedor ambulante."""
    azul, rosa = (54, 92, 168), (222, 92, 128)
    m.caja(-5, 15.2, -5, 5, 18.2, 5, azul)
    m.caja(-5.1, 8, -2.4, 5.1, 15.4, 5.1, azul)
    m.caja(-5.15, 14.6, -5.15, 5.15, 15.6, 5.15, ORO, liso=True)
    m.caja(-1.2, 4.6, -3.8, 1.2, 6.6, -3.3, rosa, liso=True)
    m.caja(-1.2, 0, -3.8, 1.2, 1.5, -3.3, rosa, liso=True)


PARDO = (132, 84, 58)
# Con el nombre que da Minecraft a cada oficio: lo lee Estacion.java del título de la ventana. «aldeano» es el que no tiene ninguno o lleva puesto otro nombre.
for oficio, como in {
    "": (PARDO,),
    "_farmer": (PARDO, None, paja), "_librarian": ((226, 220, 206), (206, 198, 180), libro_encima), "_cartographer": ((206, 196, 172), (150, 104, 62), monoculo), "_cleric": ((126, 62, 142), (150, 82, 166), casulla),
    "_butcher": ((206, 200, 190), (186, 92, 84), carnicero), "_fisherman": ((118, 96, 70), (140, 116, 86), pescador), "_fletcher": ((112, 82, 52), (134, 102, 68), flechero), "_leatherworker": ((112, 80, 58), None, peletero),
    "_mason": ((108, 88, 76), None, albanil), "_shepherd": ((150, 110, 84), None, pastor), "_toolsmith": ((108, 82, 64), None, herrero), "_weaponsmith": ((96, 76, 64), None, parche), "_armorer": ((104, 84, 70), None, careta),
    "_nitwit": ((84, 128, 72),), "_wandering_trader": ((54, 92, 168), (74, 116, 194), capucha),
}.items():
    FIGURAS["aldeano" + oficio] = lambda como=como: vecino(*como)


def caballo(pelo, crin, hocico=(226, 190, 158), orejas=3.4, riendas=ROJO):
    """La cabeza de un caballo con sus riendas."""
    m = Mini(23 if orejas < 4 else 25, 40, 12)
    m.caja(-3, 0, 0, 3, 12, 7, pelo, gira=(-22, 0, 0), centro=(0, 4, 4))
    m.caja(-3.2, 10, -6, 3.2, 16.6, 4, pelo)
    m.caja(-2.7, 9.4, -12, 2.7, 14, -6, tuple(min(255, v * 1.14) for v in pelo))
    m.caja(-2.8, 9.3, -12.2, 2.8, 11.6, -10.4, hocico)
    for x in (-2.8, 1.2):
        m.caja(x, 16.6, 1, x + 1.6, 16.6 + orejas, 2.6, pelo)
    m.caja(-1.1, 6, 4, 1.1, 18.4, 8.4, crin, gira=(-14, 0, 0), centro=(0, 12, 5))
    m.caja(-3.3, 13.6, -3.4, 3.3, 15, -1.6, CARBON, liso=True)
    for z, y in ((-8.4, 9.2), (-1, 9.8)):
        m.caja(-3.35, y, z, 3.35, y + (5.2 if z < -5 else 7), z + 1.1, riendas)
    m.caja(-3.4, 11.4, -8, -3.0, 12.4, 0, riendas)
    m.caja(3.0, 11.4, -8, 3.4, 12.4, 0, riendas)
    return m


for cual, como in {
    "": ((168, 108, 62), (74, 46, 30)), "_donkey": ((148, 138, 128), (86, 78, 72), (226, 218, 206), 6.6), "_mule": ((110, 72, 50), (58, 38, 28), (196, 160, 128), 5.8),
    "_skeleton_horse": ((214, 212, 200), (168, 166, 154), (232, 230, 220)), "_zombie_horse": ((96, 138, 88), (52, 84, 52), (128, 164, 112)),
}.items():
    FIGURAS["montura" + cual] = lambda como=como: caballo(*como)


@figura
def montura_llama():
    m = Mini(25, 38, 12)
    lana, clara = (222, 200, 160), (240, 226, 196)
    m.caja(-5, 0, -1, 5, 5, 11, (188, 62, 58), ["ooooooooooo", "rrrrrrrrrrr", "zzzzzzzzzzz", "rrrrrrrrrrr", "ooooooooooo"], ["ooooooooooo", "rrrrrrrrrrr", "zzzzzzzzzzz", "rrrrrrrrrrr", "ooooooooooo"])
    m.caja(-3.6, 1, -4, 3.6, 19, 2.6, lana)
    m.caja(-2.2, 13, -9.4, 2.2, 17, -4, clara)
    m.caja(-1.2, 15.6, -9.7, 1.2, 17.1, -9.3, (96, 70, 56), liso=True)
    for x in (-3.4, 1.4):
        m.caja(x, 19, -1.6, x + 2, 22.4, 0.4, lana)
    for x in (-3.0, 1.6):
        m.caja(x, 16.6, -4.3, x + 1.4, 18, -3.9, CARBON, liso=True)
    return m


@figura
def montura_camel():
    m = Mini(27, 40, 12)
    arena, oscura = (214, 168, 98), (178, 130, 70)
    m.caja(-4.6, 0, 2, 4.6, 8, 15, arena)
    m.caja(-3, 8, 5, 3, 13, 12, oscura)
    m.caja(-2.4, 2, -4, 2.4, 20, 1.6, arena)
    m.caja(-2.6, 15, -11.6, 2.6, 20, -2, arena)
    m.caja(-2.7, 15, -11.9, 2.7, 17, -9.4, (238, 206, 150))
    for x in (-3.4, 1.6):
        m.caja(x, 20, -1, x + 1.8, 21.8, 0.4, oscura)
    for x in (-2.75, 2.35):
        m.caja(x, 17.6, -6.4, x + 0.4, 19.2, -5, CARBON, liso=True)
    m.caja(-2.75, 15.6, -7.4, 2.75, 16.4, 1, ROJO, liso=True)
    return m


@figura
def montura_nautilus():
    m = Mini(25, 40, 16)
    nacar, raya, cuerpo = (238, 214, 190), (190, 92, 74), (226, 168, 148)
    m.caja(-4, 2, -2, 4, 17, 12, nacar, lado=["ccccrrcccrrccc", "cccrrcccrrcccc", "ccrrcccrrccccc", "ccrrcccrrcccrr", "crrcccrrcccrrc", "crrcccrrcccrrc", "crrcccrrccrrcc", "crrcccrrrrrccc", "crrccccrrrcccc", "ccrrcccccccccc", "ccrrrccccccccc", "cccrrrrccccccr", "ccccrrrrrrrrrr", "cccccccrrrrrcc", "cccccccccccccc"])
    m.caja(-3.4, 2, -8, 3.4, 10, -2, cuerpo)
    for x in (-3.7, 3.3):
        m.caja(x, 6, -6.4, x + 0.4, 8.6, -3.8, CARBON, liso=True)
    for x, y, largo in ((-3, 2.2, 5.4), (-0.8, 3.4, 6.6), (1.6, 2.2, 5.4), (-2, 5.4, 4.2), (0.8, 5.6, 4.2)):
        m.caja(x, y, -8 - largo, x + 1.5, y + 1.5, -8, tuple(v * 0.92 for v in cuerpo))
    return m


@figura
def estanteria():
    m = Mini(23, 26, 12)
    for y in (0, 11):
        m.caja(-9, y, -3.4, 9, y + 1.8, 3.4, ROBLE)
        for x in (-7, 5.4):
            m.caja(x, y - 2, 0, x + 1.6, y, 3.2, ROBLE2)
    for x, c, h in ((-8, (62, 118, 214), 6.6), (-6, (232, 74, 68), 7.4), (-4, (108, 194, 84), 6.2)):
        m.caja(x, 1.8, -2.4, x + 1.8, 1.8 + h, 2.4, c)
    m.caja(1.6, 1.8, -2.2, 6.4, 6, 2.2, (206, 122, 82))
    m.caja(3, 6, -1, 5, 9.4, 1, (108, 194, 84))
    m.caja(-6.6, 12.8, -2, -2.6, 16.8, 2, ORO)
    m.caja(2.2, 12.8, -2, 6.2, 17.6, 2, (152, 92, 224))
    m.caja(3.2, 17.6, -1, 5.2, 19, 1, (224, 236, 248))
    return m


@figura
def armario():
    m = Mini(23, 30, 16)
    m.caja(-7.4, 0, -5.6, 7.4, 17, 5.6, ROBLE, None, tablas(11, 17, cada=8))
    m.caja(-8, 16.4, -6.2, 8, 18, 6.2, ROBLE2)
    for x in (-6.8, 0.3):
        m.caja(x, 1.2, -6.2, x + 6.5, 15.6, -5.6, (206, 166, 108), ["222222", *["211112"] * 5, "222222", *["211112"] * 6, "222222"])
    for x in (-1.6, 0.8):
        m.caja(x, 7.4, -6.9, x + 0.8, 9.4, -6.2, ORO, liso=True)
    return m


@figura
def cesta():
    m = Mini(21, 32, 26)
    trama = ["jJjJjJjJjJjJ", "JjJjJjJjJjJj"] * 5
    m.caja(-7, 0, -7, 7, 10, 7, (214, 182, 118), trama, trama)
    for a in ((-7.6, -7.6, 7.6, -5.8), (-7.6, 5.8, 7.6, 7.6), (-7.6, -5.8, -5.8, 5.8), (5.8, -5.8, 7.6, 5.8)):
        m.caja(a[0], 9.6, a[1], a[2], 12, a[3], (176, 132, 74))
    m.caja(-5.8, 9.4, -5.8, 5.8, 9.8, 5.8, (96, 66, 38), liso=True)
    m.caja(-4.6, 9.4, -3, 0, 13.6, 1.6, ROJO)
    m.caja(0.6, 9.4, -1.6, 4.6, 12.8, 2.6, (255, 176, 62))
    m.caja(-2.4, 13.6, -1, -1.8, 15, -0.4, (84, 158, 72), liso=True)
    return m


@figura
def buzon():
    m = Mini(23, 32, 14)
    m.caja(-1.6, 0, -1.6, 1.6, 8, 1.6, ABETO2)
    azul = (64, 118, 200)
    m.caja(-4.8, 8, -7, 4.8, 13, 7, azul)
    m.caja(-4, 13, -7, 4, 15, 7, azul)
    m.caja(-2.6, 15, -7, 2.6, 16, 7, azul)
    m.caja(-3.8, 9, -7.5, 3.8, 13.4, -7, (38, 74, 138), liso=True)
    m.caja(-3, 10.4, -9, 3, 13, -7.2, (250, 244, 228), ["wwwwww", "wwrrww", "wwwwww"])
    m.caja(4.8, 12, -1, 5.6, 18.4, 0.4, HIERRO)
    m.caja(4.8, 15.4, -5, 5.6, 18.6, -1, ROJO)
    return m


@figura
def papelera():
    m = Mini(23, 30, 18)
    c, c2 = (150, 160, 180), (106, 116, 138)
    lados = ["565565565565"] * 12
    m.caja(-5.6, 0, -5.6, 5.6, 12, 5.6, c, lados, lados)
    m.caja(-6.2, 11, -6.2, 6.2, 12.6, 6.2, c2)
    g = dict(gira=(0, 0, 16), centro=(-6.4, 13.6, 0))
    m.caja(-6.6, 13.4, -6.6, 6.6, 15.2, 6.6, c, **g)
    m.caja(-4.6, 15.2, -4.6, 4.6, 16.4, 4.6, c, **g)
    m.caja(-1.8, 16.4, -0.7, 1.8, 18.2, 0.7, c2, **g)
    m.caja(-3.2, 4, -6, 3.2, 9.4, -5.6, ROJO, ["rrrrrr", "rwrrwr", "rrwwrr", "rrwwrr", "rwrrwr", "rrrrrr"])
    return m


@figura
def carpinteria():
    m = Mini(23, 32, 22)
    for x in (-7, 5):
        for z in (-5, 3):
            m.caja(x, 0, z, x + 2, 9, z + 2, ROBLE2)
    m.caja(-8.4, 9, -6.4, 8.4, 11.4, 6.4, ROBLE, None, None, tablas(16, 12, cada=3))
    m.caja(-7, 11.4, 0.4, 7, 12.8, 4, (226, 182, 118))
    g = dict(gira=(0, 14, 0), centro=(0, 12, -2.4))
    m.caja(-6.6, 11.4, -4.6, 2.6, 15.6, -3.8, HIERRO, ["iiiiiiiii", "iiiiiiiii", "iiiiiiiii", "InInInInI"], **g)
    m.caja(2.4, 11.4, -5, 6.6, 17, -3.4, ROJO, ["rrrr", "rnnr", "rnnr", "rrrr"], **g)
    return m


@figura
def olla():
    """La olla de hierro sobre su fuego, con un guiso y una cuchara de madera."""
    m = Mini(23, 30, 24)
    a, b = (92, 100, 126), (64, 70, 94)
    for x, z in ((-4.4, -4.4), (4.4, -4.4), (-4.4, 4.4), (4.4, 4.4)):
        m.caja(x - 1, 0, z - 1, x + 1, 3, z + 1, b)
    m.caja(-3, 0, -3.6, 3, 2.6, 3, BRASA, ["..99..".replace(".", "8"), "899998"], liso=True)
    m.caja(-6.4, 3, -6.4, 6.4, 12, 6.4, a)
    m.caja(-7.4, 11, -7.4, 7.4, 13.4, 7.4, (134, 143, 172))
    m.caja(-6, 13.4, -6, 6, 13.5, 6, (206, 104, 44), None, None, ["dddDdddd", "ddvddodd", "dddddddd", "dodddvdd", "dddrdddd", "ddddddod", "dvdddddd", "dddodddd"])
    for x in (-9, 7.4):
        m.caja(x, 8.6, -2, x + 1.6, 10.4, 2, b)
    m.caja(2, 12, 1, 3.6, 22, 2.6, (186, 132, 76), gira=(-10, 0, -24), centro=(2.8, 12, 1.8))
    return m


@figura
def fogata():
    m = Mini(23, 34, 20)
    for z in (-4.6, 2.6):
        m.caja(-8, 0, z, 8, 3.4, z + 3, ABETO2)
    for x in (-5.4, 2.4):
        m.caja(x, 3.2, -8, x + 3, 6.4, 8, ABETO)
    for w, h, c in ((4.4, 6, (236, 92, 40)), (3.2, 10, BRASA), (1.8, 13.4, LLAMA)):
        m.caja(-w, 4, -w, w, 4 + h, w, c, liso=True)
    return m


@figura
def combustible():
    """Carbón, con su brasa."""
    m = Mini(20, 30, 20)
    for x, y, z, r in ((-4, 0, 0, 4.2), (4, 0, 1, 3.8), (0, 0, -4.6, 3.6), (0, 6.4, 0, 3.8)):
        m.caja(x - r, y, z - r, x + r, y + r * 1.7, z + r, CARBON, ["7777", "7667", "7767", "7777"], ["7777", "7767", "7677", "7777"], gira=(0, x * 5, 0))
    m.caja(-1.6, 1, -8.6, 2, 3.8, -8, BRASA, ["8998", "8998"], liso=True)
    m.caja(-3.2, 2, -5, -1.6, 4, -4, LLAMA, liso=True)
    return m


@figura
def compostador():
    m = Mini(21, 32, 28)
    for a in ((-7, -7, 7, -5), (-7, 5, 7, 7), (-7, -5, -5, 5), (5, -5, 7, 5)):
        m.caja(a[0], 0, a[1], a[2], 12, a[3], ROBLE, tablas(14, 12, cada=3) if a[3] == -5 else None, tablas(10, 12, cada=3))
    m.caja(-5, 9, -5, 5, 10, 5, (96, 66, 38), None, None, ["xxvxxx", "xvxxvx", "xxxvxx", "vxxxxv", "xxvxxx", "xvxxvx"])
    for x, z in ((-2, -1), (2.4, 2)):
        m.caja(x - 0.4, 10, z - 0.4, x + 0.4, 13.4, z + 0.4, (72, 146, 62), liso=True)
        m.caja(x - 2, 13, z - 1, x + 2, 14, z + 1, (108, 194, 84), liso=True)
    return m


def main():
    destino = RES / "textures/gui/recipiente/figura"
    destino.mkdir(parents=True, exist_ok=True)
    for viejo in destino.glob("*.png"):
        if viejo.stem not in FIGURAS:
            viejo.unlink()
    for k, f in FIGURAS.items():
        f().revelar(LADO).quantize(255, Image.Quantize.FASTOCTREE).save(destino / f"{k}.png", optimize=True)
    print(len(FIGURAS), "figuras")
    if len(sys.argv) > 1:
        n = 8
        hoja = Image.new("RGB", (n * 200, math.ceil(len(FIGURAS) / n) * 200), (43, 92, 158))
        for i, k in enumerate(FIGURAS):
            im = Image.open(destino / f"{k}.png").convert("RGBA")
            hoja.paste(im, (i % n * 200 + 8, i // n * 200 + 8), im)
        hoja.save(sys.argv[1])


if __name__ == "__main__":
    main()
