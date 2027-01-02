#!/usr/bin/env python3
"""El emblema de cada título: una figura de cubos hecha igual que las de los menús (generar_iconos_titulo.py) y las auras (auras.py).

Van a textures/gui/emblema/, para las ventanas del modpack, y a los botones de Bedrock; generar_menu_coleccion.py las usa para quien juega sin el modpack.
Se llaman como la clave del título en juego/Caprichos.java. El que no tenga el suyo lleva la medalla.
    python3 emblemas.py [muestra.png]
"""
import json
import math
import sys
from functools import lru_cache
from pathlib import Path

from PIL import Image

from auras import chispa, relieve
from generar_iconos_titulo import ICONOS as FIGURAS
from generar_iconos_titulo import LETRA, MADERA, MADERA2, Mini

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources"
VENTANA = 128
EMBLEMAS = {}
ORO, ORO2, CLARO, TINTA = (255, 200, 62), (214, 146, 34), (255, 238, 150), (38, 40, 56)
# Los que ya tenían figura en otro menú: el pasaporte, los teléfonos de lata, la estatua y la medalla de los rangos.
DE_OTROS = {"casa": "pasaporte_oro", "unaycarne": "latas", "pelon": "estatuas", "rango": "titulos"}


def emblema(f):
    EMBLEMAS[f.__name__] = f
    return f


def bola(m, y, r, color):
    """Redonda, por capas de un cubo de alto; cada capa, de tres cajas."""
    for i in range(-r, r):
        q = math.sqrt(max(0, r * r - (i + 0.5) ** 2))
        for w, d in ((q, q * 0.42), (q * 0.42, q), (q * 0.78, q * 0.78)):
            m.caja(-w, y + i, -d, w, y + i + 1, d, color)


# ---- Los de la tienda ----

@emblema
def bolsillo():
    """Un bolsillo vaquero con un agujero por el que se escapa una moneda."""
    m = Mini(20, 22, 10)
    relieve(m, [
        "AAAAAAAAAAAA",
        "AhhhhhhhhhhA",
        "AzzzzzzzzzzA",
        "AzhzzzzzzhzA",
        "AzhzzzzzzhzA",
        "AzhzzzzzzhzA",
        "AzhzznnzzhzA",
        ".AzhznnnzhA.",
        "..AzznnnzA..",
        "...AAznAA...",
    ], {"A": ((46, 84, 158), 0.5), "z": (74, 124, 208), "h": ((255, 204, 96), 0.25), "n": (18, 26, 54)}, y=4.4, fondo=2.6)
    for x, y, g in ((2.2, 1.2, 24), (-1.6, -1.4, -14)):
        m.caja(x - 1.9, y - 1, -1, x + 1.9, y + 1, 0.4, ORO, gira=(0, 0, g))
        m.caja(x - 1, y - 1.9, -1, x + 1, y + 1.9, 0.4, ORO, gira=(0, 0, g))
        m.caja(x - 0.8, y - 0.8, -1.4, x + 0.8, y + 0.8, -1, CLARO, gira=(0, 0, g))
    return m


@emblema
def brillo():
    """Una bombilla encendida."""
    m = Mini(20, 20, 10)
    relieve(m, [
        "...ccccc...",
        "..cyyyyyc..",
        ".cwwyyyyyc.",
        ".cwyyyyyyc.",
        ".cyyoyoyyc.",
        ".cyyoyoyyc.",
        "..cyyoyyc..",
        "...cyoyc...",
        "...ggggg...",
        "...GGGGG...",
        "...ggggg...",
        "....GGG....",
    ], {"c": (255, 222, 104), "y": ((255, 240, 160), 0.9), "w": ((255, 255, 246), 1.3), "o": ((255, 150, 40), 1.1), "g": ((206, 214, 228), 0.4), "G": (132, 142, 164)}, y=1, fondo=4)
    for a in (-62, -28, 28, 62):
        q = math.radians(a)
        x, y = 8.6 * math.sin(q), 8.4 + 8.2 * math.cos(q)
        m.caja(x - 0.55, y - 1.3, -0.6, x + 0.55, y + 1.3, 0.6, CLARO, gira=(0, 0, -a), liso=True)
    return m


@emblema
def inocente():
    """Cara de no haber roto un plato, con su aureola."""
    m = Mini(20, 20, 12)
    piel, pelo = (240, 190, 150), (112, 70, 42)
    m.caja(-5, 0, -5, 5, 10, 5, piel)
    m.caja(-5.3, 8, -5.3, 5.3, 10.8, 5.3, pelo)
    m.caja(-5.3, 3, 0, 5.3, 8, 5.3, pelo)
    for x in (-2.5, 2.5):
        m.caja(x - 1.3, 4.6, -5.4, x + 1.3, 6.6, -5, (250, 250, 255), liso=True)
        m.caja(x + 0.1, 5.2, -5.7, x + 1.3, 6.6, -5.4, (58, 104, 190), liso=True)  # mira al cielo, a otro lado
    m.caja(-1.1, 1.5, -5.4, 1.3, 2.5, -5, (170, 74, 66), liso=True)
    for x0, z0, x1, z1 in ((-3.6, -4.6, 3.6, -3.2), (-3.6, 3.2, 3.6, 4.6), (-4.8, -3.6, -3.4, 3.6), (3.4, -3.6, 4.8, 3.6)):
        m.caja(x0, 13, z0, x1, 14.3, z1, (255, 224, 110), liso=True)
    return m


@emblema
def avion():
    """Un avión de pasajeros, subiendo."""
    m = Mini(20, 38, 26)
    g = dict(gira=(0, 0, 16), centro=(0, 6, 0))
    blanco, azul = (244, 247, 252), (64, 142, 236)
    m.caja(-8, 4.4, -1.8, 7, 7.8, 1.8, blanco, **g)
    m.caja(7, 4.7, -1.4, 8.8, 7, 1.4, blanco, **g)
    m.caja(-8, 5.2, -1.95, 7.4, 5.9, 1.95, azul, **g)
    for i in range(5):
        m.caja(-5.6 + i * 2.3, 6.3, -2, -4.5 + i * 2.3, 7.2, 2, (70, 92, 130), liso=True, **g)
    m.caja(6.2, 6.5, -1.9, 7.9, 7.5, 1.9, (70, 92, 130), liso=True, **g)
    m.caja(-2, 4.7, -9.5, 2.2, 5.5, 9.5, azul, **g)
    m.caja(-8.4, 6.6, -4, -6.2, 7.3, 4, azul, **g)
    m.caja(-8.6, 7.4, -0.5, -5.8, 11.6, 0.5, (236, 84, 76), **g)
    for z in (-5.4, 5.4):
        m.caja(-0.6, 3.3, z - 0.9, 3, 4.8, z + 0.9, (190, 200, 216), **g)
    return m


@emblema
def inquieto():
    """Una zapatilla con alas."""
    m = Mini(20, 24, 12)
    relieve(m, [
        "......aaaaa...",
        "......awwaa...",
        "......aaaaa...",
        "......awwaaa..",
        "......aaaaaaaa",
        ".....raaaaaaaa",
        ".....rraaaaaaw",
        ".....wwwwwwwww",
        ".....nnnnnnnnn",
    ], {"a": (72, 196, 178), "w": ((246, 250, 252), 0.35), "r": ((38, 132, 128), 0.2), "n": ((44, 56, 84), 0.5)}, x=1, y=1.5, fondo=5)
    relieve(m, [
        "..wwwwww",
        "wwwwwwwg",
        ".wwwwwg.",
        "..wwwg..",
        "...wg...",
    ], {"w": (255, 255, 255), "g": (196, 210, 232)}, x=-4.2, y=6.2, z=-3.4, fondo=1.2, gira=(0, 0, 12), centro=(-2, 7, 0))
    for y, l in ((3, 3.4), (5.2, 2.2)):
        m.caja(-7.6 - l / 2, y, -0.5, -7.6 + l / 2, y + 0.9, 0.5, (160, 226, 216), liso=True)
    return m


@emblema
def creeper():
    """La cabeza de un creeper a punto de estallar."""
    m = Mini(20, 30, 20)
    verdes = {"v": (104, 196, 84), "V": (72, 156, 62), "n": (20, 30, 24), "c": (150, 226, 122)}
    cara = ["vcvvVvcv", "vvVvvvvV", "VnnvvnnV", "vnncvnnv", "vvvnnvvc", "VvnnnnvV", "vvnnnnvv", "cvnvVnvv"]
    antes = {k: LETRA.get(k) for k in verdes}
    LETRA.update(verdes)
    m.caja(-6, 0, -6, 6, 12, 6, verdes["v"], cara, ["vVvcvvVv", "cvvvVvvv", "vvVvvcvv", "Vvvvvvvc", "vcvVvvvv", "vvvvcVvv", "vVvvvvvV", "vvcvVvvv"], ["cvvcvvVv", "vvVvvcvv", "vcvvvvvc", "Vvvcvvvv", "vvvvvVcv", "cvVvvvvv", "vvvvcvvV", "vcvVvvcv"])
    LETRA.update(antes)
    m.caja(-0.6, 12, -0.6, 0.6, 15, 0.6, (226, 214, 190), gira=(0, 0, -14), centro=(0, 12, 0))
    chispa(m, 1.1, 16.4, -0.4, 3, (255, 150, 40), (255, 244, 170))
    return m


@emblema
def santo():
    """Una mano abierta con aureola."""
    m = Mini(20, 18, 10)
    relieve(m, [
        "...k.k.....",
        ".k.k.k.k...",
        ".k.k.k.k...",
        ".k.k.k.k...",
        ".kkkkkkk.kk",
        ".kkkkkkkkkK",
        ".kkkkkkkkK.",
        ".KkkkkkkK..",
        "..KkkkkK...",
        "..wwwwww...",
        "..oooooo...",
        "..wwwwww...",
    ], {"k": (246, 198, 158), "K": (214, 156, 118), "w": ((248, 250, 255), 0.5), "o": ((255, 200, 62), 0.7)}, x=0.4, y=0, fondo=2.8)
    for i in range(16):
        a = i / 16 * math.tau
        x, y = -0.6 + 7.6 * math.cos(a), 8 + 7.6 * math.sin(a)
        m.caja(x - 1.5, y - 0.5, 2.4, x + 1.5, y + 0.5, 3.2, (255, 222, 104), gira=(0, 0, 90 - math.degrees(a)), liso=True)
    return m


@emblema
def pico():
    """Un pico de oro."""
    m = Mini(20, 22, 10)
    relieve(m, [
        "...OOOOOO....",
        "..OyyyyyyOm..",
        "..OOOOoooymO.",
        "......OoomyO.",
        ".....mMOOooO.",
        "....mMm..OoyO",
        "...mMm...OoyO",
        "..mMm....OoyO",
        ".mMm.....OoO.",
        "mMm.......O..",
        "Mm...........",
    ], {"O": ((206, 138, 26), 0.1), "o": ((255, 196, 54), 0.35), "y": ((255, 242, 160), 0.5), "m": MADERA, "M": MADERA2}, y=2, fondo=2)
    chispa(m, 5.2, 14.6, -1, 2, ORO, (255, 255, 230))
    return m


@emblema
def peligro():
    """Una bomba con la mecha encendida."""
    m = Mini(20, 26, 16)
    bola(m, 6, 6, (74, 80, 110))
    m.caja(-3.4, 7.4, -5.6, -1.6, 9.6, -4.4, (176, 184, 214), liso=True)
    m.caja(-2.2, 11, -2.2, 2.2, 13.2, 2.2, (92, 98, 124))
    m.caja(-0.6, 13, -0.6, 0.6, 15.8, 0.6, (226, 204, 160), gira=(0, 0, -24), centro=(0, 13, 0))
    chispa(m, 2.2, 16.8, -0.5, 3.4, (255, 92, 50), (255, 226, 110))
    return m


@emblema
def serie():
    """Una piedra preciosa."""
    m = Mini(20, 20, 10)
    relieve(m, [
        "...ccaabb...",
        "..cwcaabbb..",
        ".cwcaaabbbB.",
        "caaaaaabbbbB",
        "AAAAAAABBBBB",
        ".AaaaaabbbB.",
        "..AaaaabbB..",
        "...AaaabB...",
        "....AabB....",
        ".....AB.....",
    ], {"c": ((255, 196, 240), 0.5), "w": ((255, 255, 255), 0.9), "a": ((255, 122, 214), 0.3), "A": (206, 74, 178), "b": (176, 98, 250), "B": (122, 60, 204)}, y=2.5, fondo=4)
    chispa(m, 6.6, 12.6, -2, 2.4, (255, 196, 250))
    chispa(m, -6.4, 4, -2, 1.8, (220, 180, 255))
    return m


@emblema
def pez():
    """Un pez redondo, con corona."""
    m = Mini(20, 24, 10)
    relieve(m, [
        "....zzzzz.....",
        "..zzaaaaazz..z",
        ".zaaaaaaaaz.za",
        ".awwaaAaaaazaa",
        "zawnaaaAaaaaaa",
        "zaaaaaaAaaaaa.",
        "rraaaaAaaaaaaa",
        "zcaaaaaaaaazaa",
        ".cccccccccz.za",
        "..ccccccczz..z",
        "....zzzzz.....",
    ], {"z": ((36, 118, 206), 0.1), "a": ((74, 186, 244), 0.5), "A": ((40, 140, 222), 0.9), "c": ((208, 244, 255), 0.4), "w": ((255, 255, 255), 0.9), "n": ((26, 34, 60), 1.2), "r": ((244, 126, 120), 0.9)}, y=0, fondo=5)
    relieve(m, [
        "y.y.y",
        "yoyoy",
        "ooooo",
    ], {"y": (CLARO, 0.1), "o": ORO}, x=-2.4, y=10.6, fondo=5, gira=(0, 0, -6), centro=(-2.4, 10.6, 0))
    return m


@emblema
def viva():
    """Una estrella de la acera de la fama."""
    m = Mini(20, 20, 12)
    for a, c, k in ((0, (190, 126, 30), 7.6), (0, (46, 40, 70), 6.8)):
        m.caja(-k, 8 - k, (0 if k > 7 else -0.8), k, 8 + k, 1.4, c)
    relieve(m, [
        ".....a.....",
        ".....a.....",
        "....aab....",
        "....abb....",
        "aaaaabbbbbb",
        ".aaaabbbbb.",
        "..aaabbbb..",
        "..aaabbbc..",
        ".aaab.bbcc.",
        ".ab.....cc.",
    ], {"a": ((255, 214, 96), 0.3), "b": (255, 150, 110), "c": (255, 104, 160)}, y=3, z=-1.6, fondo=1.8)
    chispa(m, 6.6, 14.6, -2, 2.4, ORO)
    return m


# ---- Los que se ganan ----

@emblema
def currante():
    """Un casco de obra."""
    m = Mini(20, 32, 20)
    amarillo, hondo = (255, 206, 58), (226, 158, 30)
    m.caja(-8, 2, -7.4, 8, 3.6, 7.4, hondo)
    m.caja(-6.6, 3.6, -5.8, 6.6, 8, 5.8, amarillo)
    m.caja(-5.2, 8, -4.6, 5.2, 10.4, 4.6, amarillo)
    m.caja(-1.5, 3.6, -6.5, 1.5, 11.6, 6.3, (255, 232, 140))
    for x in (-4.4, 3.2):
        m.caja(x, 3.8, -6.2, x + 1.2, 9.6, 6, hondo)
    return m


@emblema
def buenapersona():
    m = Mini(20, 24, 12)
    relieve(m, [
        "..ccc...sss..",
        ".cwwss.sssss.",
        "cwwsssssssssS",
        "cwssssssssssS",
        "csssssssssssS",
        ".sssssssssSS.",
        "..sssssssSS..",
        "...sssssSS...",
        "....sssSS....",
        ".....sSS.....",
        "......S......",
    ], {"s": (255, 138, 178), "S": (214, 82, 132), "c": ((255, 190, 214), 0.5), "w": ((255, 244, 248), 0.9)}, y=1, fondo=4)
    return m


@emblema
def maquina():
    """Una copa."""
    m = Mini(20, 22, 12)
    relieve(m, [
        ".yyyyyyyyyyo.",
        "o.oyooooooO.O",
        "o.oywoooooO.O",
        "o.oywoooooO.O",
        ".ooywoooooOO.",
        "...oyooooO...",
        "....oyooO....",
        ".....oOO.....",
        ".....oO......",
        "....ooOO.....",
    ], {"y": (CLARO, 0.6), "o": (255, 200, 62), "O": ORO2, "w": ((255, 252, 220), 0.3)}, y=4, fondo=4)
    m.caja(-4.4, 1, -3, 4, 4, 3, (120, 74, 48))
    m.caja(-2.2, 1.8, -3.4, 1.8, 3.2, -3, ORO)
    return m


# ---- Los de quienes aportan a las estatuas ----

@emblema
def lobo():
    """Un ancla con su cabo."""
    m = Mini(22, 24, 12)
    relieve(m, [
        "......ooo......",
        "......o.o......",
        "......ooo......",
        "...mmmmmmmmm...",
        "...MMMMMMMMM...",
        "......caa......",
        "......caa......",
        "......caa......",
        "......caa......",
        "c.....caa.....a",
        "cc....caa....aA",
        "caa...caa...aaA",
        ".caa..caa..aaA.",
        "..caaacaaaaaA..",
        "...caaaaaaAA...",
        ".....AAAAA.....",
    ], {"c": ((255, 176, 164), 0.5), "a": ((240, 98, 92), 0.3), "A": (182, 54, 62), "o": ((255, 206, 76), 0.4), "m": ((178, 120, 72), 0.9), "M": ((136, 86, 50), 0.9)}, y=0.5, fondo=2.8)
    for y in (10.4, 8.9):  # El cabo, enrollado en la caña.
        m.caja(-1.8, y - 0.5, -2, 1.8, y + 0.5, 2, (246, 226, 176), gira=(0, 0, 12))
    return m


@emblema
def domadragones():
    """La cabeza de un dragón."""
    m = Mini(20, 26, 20)
    verde, hondo, claro, hueso = (62, 200, 146), (30, 134, 104), (150, 244, 196), (255, 240, 200)
    m.caja(-5, 4, -2, 5, 13, 6, verde)
    m.caja(-4.2, 3, -8.4, 4.2, 7.6, -2, verde)
    m.caja(-4.5, 1, -8, 4.5, 3, -1, hondo)
    m.caja(-3, 7.6, -8, 3, 8.8, -2, claro)
    m.caja(-5.4, 12, -2.6, 5.4, 13.4, 5, hondo)
    for s in (-1, 1):
        m.caja(s * 4.2 - 1.3, 8.6, -2.7, s * 4.2 + 1.3, 11.6, -1.8, (255, 214, 76), liso=True)
        m.caja(s * 4 - 0.45, 8.7, -2.9, s * 4 + 0.45, 11.5, -2.6, TINTA, liso=True)
        m.caja(s * 2.4 - 0.7, 6, -8.7, s * 2.4 + 0.7, 7.2, -8.2, (18, 70, 60), liso=True)
        m.caja(s * 3.2 - 0.6, 1.6, -8.9, s * 3.2 + 0.6, 3.8, -8, hueso, liso=True)
        for base, punta, k in ((12.6, 16, 1.3), (16, 18.6, 0.95), (18.6, 20.6, 0.6)):
            m.caja(s * 4.4 - k, base, 1.6 - k, s * 4.4 + k, punta, 1.6 + k, hueso, gira=(24, 0, s * 20), centro=(s * 4.4, 12.6, 1.6))
        m.caja(s * 6.6 - 1.8, 7.4, 1.4, s * 6.6 + 1.8, 11.4, 2.4, claro, gira=(0, s * -24, s * 24))
    for i, z in enumerate((-1, 1.4, 3.8)):
        m.caja(-0.8, 13.2, z, 0.8, 16.4 - i * 0.6, z + 1.6, claro)
    return m


@emblema
def guardian():
    """El escudo del gólem, con su amapola."""
    m = Mini(20, 24, 12)
    relieve(m, [
        "fffffffffffff",
        "fwiiiiiiiiiIf",
        "fwiiirrriiiIf",
        "fwiirrRrriiIf",
        "fwiirRnRriiIf",
        "fwiirrRrriiIf",
        "fwiiirrriiiIf",
        ".fwiiigiiiIf.",
        ".fwiggghiiIf.",
        "..fwiighiIf..",
        "...fwighIf...",
        "....fwgIf....",
        ".....fIf.....",
        "......f......",
    ], {"f": ((92, 150, 196), 0.9), "w": ((248, 253, 255), 0.3), "i": ((214, 230, 242), 0.1), "I": (160, 186, 208), "r": ((246, 78, 74), 0.9), "R": ((196, 40, 50), 0.9), "n": ((44, 30, 44), 1.2), "g": ((86, 190, 92), 0.7), "h": ((54, 144, 76), 0.7)}, y=0.5, fondo=3.4)
    return m


# ---- Los que ya no se venden: los conserva quien los compró ----

@emblema
def billar():
    m = Mini(20, 24, 14)
    bola(m, 8, 7, (62, 122, 214))
    m.caja(-3, 5, -7.5, 3, 11, -5, (250, 250, 255))
    relieve(m, ["nnn", "n.n", "nnn", "n.n", "nnn"], {"n": TINTA}, x=0, y=5.9, z=-7.7, fondo=0.5, lado=0.85)
    return m


@emblema
def frente():
    """El signo del infinito."""
    m = Mini(20, 18, 12)
    relieve(m, [
        "..ccc....ooo..",
        ".c...o..o...o.",
        "c.....oo.....o",
        "c......o.....o",
        "c.....oo.....o",
        ".o...o..o...O.",
        "..ooo....OOO..",
    ], {"c": ((255, 214, 170), 0.4), "o": (255, 168, 104), "O": (220, 120, 62)}, y=4, fondo=3)
    return m


@emblema
def champu():
    m = Mini(20, 26, 14)
    verde, hondo = (116, 232, 180), (58, 168, 126)
    m.caja(-4.4, 0, -3, 4.4, 10.6, 3, verde)
    m.caja(-4.6, 2.6, -3.2, 4.6, 7.4, 3.2, (246, 250, 252))
    m.caja(-1.8, 10.6, -1.8, 1.8, 12, 1.8, hondo)
    m.caja(-1, 12, -1, 1, 14.4, 1, (236, 240, 246))
    m.caja(-4.2, 14, -1.3, 1.2, 15.6, 1.3, (236, 240, 246))
    for g in (45, -45):
        m.caja(-3.4, 4.3, -3.8, 3.4, 5.7, -3.2, (236, 84, 76), gira=(0, 0, g), liso=True)
    return m


@emblema
def leyenda():
    """Una corona de laurel."""
    m = Mini(20, 14, 10)
    for i in range(15):
        a = math.radians(-120 + i * 300 / 14 - 30)
        x, y = 6.6 * math.sin(a), 8 + 6.6 * math.cos(a)
        m.caja(x - 1.1, y - 2, -0.9, x + 1.1, y + 2, 0.9, ((206, 150, 250), (164, 104, 226))[i % 2], gira=(0, 0, -math.degrees(a) + (62 if x < 0 else -62)))
    chispa(m, 0, 8, -1, 3.6, (255, 214, 110))
    return m


@lru_cache(None)
def icono(clave, lado):
    return (EMBLEMAS.get(clave) or FIGURAS[DE_OTROS.get(clave, "titulos")])().revelar(lado)


def claves():
    return [*EMBLEMAS, *DE_OTROS]


def principal():
    sitio = RES / "assets/calvoscraft/textures/gui/emblema"
    bedrock = RAIZ / "servidor/bedrock/textures/ui/calvos/emblema"
    for d in (sitio, bedrock):
        d.mkdir(parents=True, exist_ok=True)
        for viejo in d.glob("*.png*"):
            viejo.unlink()
    for clave in claves():
        icono(clave, VENTANA).quantize(255, Image.Quantize.FASTOCTREE).save(sitio / f"{clave}.png", optimize=True)
        (sitio / f"{clave}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
        icono(clave, 64).quantize(255, Image.Quantize.FASTOCTREE).save(bedrock / f"{clave}.png", optimize=True)
    (RES / "calvoscraft/iconos_titulos.json").write_text(json.dumps({f"calvoscraft:titulo/{c}": f"ui/calvos/emblema/{c}" for c in claves()}, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    if len(sys.argv) > 1:
        m = Image.new("RGBA", (7 * 190, math.ceil(len(claves()) / 7) * 170), (36, 42, 78, 255))
        for i, c in enumerate(claves()):
            m.alpha_composite(icono(c, 128), (i % 7 * 190 + 10, i // 7 * 170 + 20))
            m.alpha_composite(icono(c, 36), (i % 7 * 190 + 146, i // 7 * 170 + 90))
        m.convert("RGB").save(sys.argv[1])
    if "--muestra" not in sys.argv:
        principal()
