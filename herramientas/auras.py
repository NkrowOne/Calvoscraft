#!/usr/bin/env python3
"""Los dibujos de las auras: una figura de cubos para cada una, hechas todas igual que las del título de los menús (generar_iconos_titulo.py), y la foto de quien la lleva.

Las figuras van a textures/gui/aura/, para las ventanas del modpack, y a los botones de Bedrock. Las fotos están hechas en el juego (herramientas/auras/CLAVE.jpg);
las usan generar_menu_coleccion.py, para quien juega sin el modpack, y los menús de Bedrock.
    python3 auras.py [muestra.png]
"""
import json
import math
import random
import sys
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from generar_iconos_titulo import MADERA, MADERA2, VERDE, VERDE2, Mini
from retrato_ivy import Foto

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources"
FOTOS = Path(__file__).resolve().parent / "auras"
ESCENAS = RES / "assets/calvoscraft/textures/gui/escena"
VENTANA = 128
ICONOS = {}


def aura(f):
    ICONOS[f.__name__] = f
    return f


def relieve(m, filas, colores, x=0.0, y=0.0, z=0.0, fondo=3.0, lado=1.0, gira=None, centro=None):
    """Un dibujo de cubos, una letra por cubo, centrado en x y apoyado en y. Los seguidos del mismo color son una sola caja."""
    ancho = max(map(len, filas))
    for f, fila in enumerate(filas):
        alto = y + (len(filas) - 1 - f) * lado
        i = 0
        while i < len(fila):
            c, n = fila[i], i
            while i < len(fila) and fila[i] == c:
                i += 1
            if c in colores:
                color, mas = colores[c] if isinstance(colores[c][0], tuple) else (colores[c], 0)
                x0 = x + (n - ancho / 2) * lado
                m.caja(x0, alto, z - fondo / 2 - mas, x0 + (i - n) * lado, alto + lado, z + fondo / 2 + mas, color, gira=gira, centro=centro)


def chispa(m, x, y, z, r, color, claro=(255, 255, 255)):
    """Un destello de cuatro puntas."""
    for k, c in ((1, color), (0.55, claro)):
        m.caja(x - r * k, y - r * 0.2, z - r * 0.2, x + r * k, y + r * 0.2, z + r * 0.2, c, liso=True)
        m.caja(x - r * 0.2, y - r * k, z - r * 0.2, x + r * 0.2, y + r * k, z + r * 0.2, c, liso=True)
    m.caja(x - r * 0.42, y - r * 0.42, z - r * 0.42, x + r * 0.42, y + r * 0.42, z + r * 0.42, claro, liso=True)


@aura
def musica():
    m = Mini(20, 24, 12)
    c = {"v": (126, 226, 84), "c": ((196, 255, 150), 0.4), "o": (84, 180, 58)}
    relieve(m, [
        "....cccccccc",
        "....vvvvvvvv",
        "....vvvvvvvv",
        "....vo....vo",
        "....vo....vo",
        "....vo....vo",
        "....vo....vo",
        ".ccvvo.ccvvo",
        "cvvvvocvvvvo",
        "vvvvvovvvvvo",
        ".oooo..oooo.",
    ], c, fondo=3)
    return m


@aura
def petalos():
    m = Mini(20, 24, 14)
    rosa, claro, hondo = (255, 168, 208), (255, 210, 232), (240, 110, 166)
    for k in range(5):
        a = math.radians(72 * k)
        cx, cy = 4.3 * math.sin(a), 8 + 4.3 * math.cos(a)
        g = dict(gira=(0, 0, -72 * k), centro=(cx, cy, 0))
        m.caja(cx - 2.6, cy - 2.2, -1, cx + 2.6, cy + 1.6, 1, rosa, **g)
        m.caja(cx - 1.9, cy + 1.6, -1, cx - 0.35, cy + 2.7, 1, claro, **g)
        m.caja(cx + 0.35, cy + 1.6, -1, cx + 1.9, cy + 2.7, 1, claro, **g)
        m.caja(cx - 0.6, cy - 2.4, -1.5, cx + 0.6, cy + 0.2, -0.9, hondo, **g)
    m.caja(-1.5, 6.5, -2.2, 1.5, 9.5, 1, (255, 222, 96))
    return m


@aura
def amor():
    m = Mini(20, 24, 12)
    c = {"r": (240, 62, 84), "R": (186, 32, 62), "c": ((255, 110, 122), 0.5), "w": ((255, 236, 236), 0.9)}
    relieve(m, [
        "..ccc...ccc..",
        ".ccccr.crrrr.",
        "ccwwrrrrrrrrr",
        "ccwrrrrrrrrrR",
        "crrrrrrrrrrrR",
        ".rrrrrrrrrrR.",
        "..rrrrrrrrR..",
        "...rrrrrrR...",
        "....rrrrR....",
        ".....rrR.....",
        "......R......",
    ], c, fondo=4)
    return m


LLAMA = [
    "......a......",
    ".....aa......",
    ".....aab.....",
    "..a.aabb..a..",
    "..aaabbba.a..",
    ".aaabbbbaaa..",
    ".aabbbcbbbaa.",
    ".abbbcccbbba.",
    ".abbccccbbba.",
    "..abbcccbba..",
    "...abbcbba...",
]


@aura
def fuego():
    """Una hoguera."""
    m = Mini(20, 26, 16)
    relieve(m, LLAMA, {"a": (246, 96, 34), "b": ((255, 166, 44), 0.7), "c": ((255, 240, 150), 1.4)}, y=3, fondo=2.6)
    for g in (28, -28):
        m.caja(-7, 0.4, -1.5, 7, 3.4, 1.5, MADERA2 if g > 0 else MADERA, gira=(0, g, 0))
    return m


@aura
def brillo():
    m = Mini(20, 22, 12)
    oro, claro = (255, 196, 54), (255, 238, 158)
    relieve(m, [
        "......a......",
        "......a......",
        ".....aba.....",
        ".....aba.....",
        "...aabbbaa...",
        "aaabbbbbbbaaa",
        "...aabbbaa...",
        ".....aba.....",
        ".....aba.....",
        "......a......",
        "......a......",
    ], {"a": oro, "b": (claro, 0.8)}, fondo=2)
    chispa(m, 6, 10, -1, 2.3, oro, claro)
    chispa(m, -5.6, 1.4, -1, 1.9, oro, claro)
    return m


@aura
def estrellas():
    """Una estrella con su estela."""
    m = Mini(20, 24, 12)
    for i, (x, y, l) in enumerate(((-3.4, 3.4, 2.2), (-5.4, 1.5, 1.7), (-7, -0.1, 1.2), (-1.4, 1.4, 1.6), (-3, -0.3, 1.2), (-6.1, 4.6, 1.2))):
        m.caja(x - l, y - l, 0.5, x + l, y + l, 0.5 + l, ((120, 150, 240), (98, 124, 222), (82, 104, 204))[i % 3], gira=(0, 0, 45))
    relieve(m, [
        ".....b.....",
        ".....b.....",
        "....bwb....",
        "bbbbwwwbbbb",
        ".bbwwwwwbb.",
        "..bbwwwbb..",
        "..bbwwwbb..",
        ".bbbb.bbbb.",
        ".bb.....bb.",
    ], {"b": (206, 220, 255), "w": ((255, 255, 255), 0.7)}, x=2.6, y=3.4, z=-1, fondo=2.4)
    return m


@aura
def otono():
    """Una hoja de arce."""
    m = Mini(20, 24, 12)
    relieve(m, [
        "......a......",
        ".....aaa.....",
        "..a..aba..a..",
        "..aa.aba.aa..",
        "a.aaaabaaaa.a",
        "aaabaabaabaaa",
        ".aaabababaaa.",
        "..aaabbbaaa..",
        "...aaabaaa...",
        "..aaaabaaaa..",
        "......b......",
        "......b......",
    ], {"a": (236, 104, 40), "b": ((255, 190, 74), 0.5)}, fondo=1.8)
    return m


@aura
def nevada():
    """Un copo de hielo."""
    m = Mini(20, 24, 12)
    hielo, claro = (176, 222, 250), (240, 250, 255)
    for k in range(6):
        a = math.radians(60 * k)
        s, c = math.sin(a), math.cos(a)
        m.caja(s * 3.9 - 0.85, 8 + c * 3.9 - 3.9, -1, s * 3.9 + 0.85, 8 + c * 3.9 + 3.9, 1, hielo, gira=(0, 0, -60 * k), centro=(s * 3.9, 8 + c * 3.9, 0))
        for q in (-1, 1):
            x, y = s * 5.1 + c * 1.5 * q, 8 + c * 5.1 - s * 1.5 * q
            m.caja(x - 0.6, y - 1.9, -0.8, x + 0.6, y + 1.9, 0.8, claro, gira=(0, 0, -60 * k - 48 * q), centro=(x, y, 0))
    m.caja(-1.7, 6.3, -1.6, 1.7, 9.7, 1.6, claro, gira=(0, 0, 30))
    return m


@aura
def primavera():
    """Un brote en su terrón."""
    m = Mini(20, 28, 18)
    m.caja(-5.5, 0, -5.5, 5.5, 3, 5.5, (134, 92, 58))
    m.caja(-5.5, 3, -5.5, 5.5, 4.6, 5.5, VERDE)
    m.caja(-0.7, 4.6, -0.7, 0.7, 11, 0.7, VERDE2)
    c = {"a": (140, 232, 96), "b": ((96, 184, 66), 0.3)}
    relieve(m, [".aaaa.", "aaaaab", "aaabb.", ".bb..."], c, x=3.4, y=9.6, fondo=2.6)
    relieve(m, [".aaa.", "baaaa", ".bbaa", "...bb"], c, x=-3.1, y=7.8, fondo=2.6)
    for x, z in ((-3.8, -4), (3.4, -3.4)):
        m.caja(x - 0.5, 4.6, z - 0.5, x + 0.5, 6.4, z + 0.5, VERDE2)
        m.caja(x - 1, 6, z - 1, x + 1, 7.6, z + 1, (255, 240, 250) if x < 0 else (255, 214, 84))
    return m


@aura
def luciernagas():
    """Un tarro con tres luces dentro."""
    m = Mini(20, 26, 14)
    luz, claro = (236, 246, 96), (255, 255, 214)
    vidrio, borde = (52, 84, 92), (150, 196, 196)
    m.caja(-4.6, 0, -4.6, 4.6, 10, 4.6, vidrio, liso=True)
    for x in (-4.9, 4.1):
        for z in (-4.9, 4.1):
            m.caja(x, 0, z, x + 0.8, 10, z + 0.8, borde)
    for y in (0, 9.4):
        m.caja(-4.9, y, -4.9, 4.9, y + 0.8, 4.9, borde)
    m.caja(-3.8, 10.2, -3.8, 3.8, 11.2, 3.8, MADERA2)
    m.caja(-4.3, 11.2, -4.3, 4.3, 13.4, 4.3, MADERA)
    for x, y, l in ((-1.9, 6.4, 1.3), (2, 3.6, 1.5), (1.6, 7.6, 0.8)):
        m.caja(x - l, y - l, -5.3, x + l, y + l, -4.6, luz, liso=True)
        m.caja(x - l * 0.5, y - l * 0.5, -5.6, x + l * 0.5, y + l * 0.5, -5.3, claro, liso=True)
    for y, z, l in ((4.4, -1.6, 1.3), (7.2, 2, 1)):
        for q in (-1, 1):
            m.caja(q * 4.95 - 0.35, y - l, z - l, q * 4.95 + 0.35, y + l, z + l, luz, liso=True)
    return m


@aura
def runas():
    """Una losa con una letra antigua encendida."""
    m = Mini(20, 24, 14)
    losa, canto = (92, 78, 138), (122, 106, 176)
    m.caja(-6.5, 0, -2.6, 6.5, 2, 2.6, canto)
    m.caja(-5.5, 2, -1.8, 5.5, 12.4, 1.8, losa)
    m.caja(-4.4, 12.4, -1.8, 4.4, 13.8, 1.8, canto)
    relieve(m, [
        "aaaaaa.",
        "a....a.",
        "a.aa.a.",
        "a.a..a.",
        "..a..a.",
        "aaa..aa",
    ], {"a": (222, 204, 255)}, y=4, z=-1.9, fondo=0.9, lado=1.2)
    return m


@aura
def portal():
    """El marco de obsidiana, encendido."""
    m = Mini(20, 26, 12)
    a, b = (72, 56, 112), (104, 80, 156)
    for x in (-6, 3.4):
        m.caja(x, 0, -1.7, x + 2.6, 15, 1.7, a)
    for y in (0, 12.4):
        m.caja(-3.4, y, -1.7, 3.4, y + 2.6, 1.7, a)
    for x, y, w, h in ((-6.1, 9, 1.6, 2), (4.6, 4, 1.5, 2.4), (-1.6, 13.5, 2.6, 1.6), (-5.4, 1.2, 1.6, 1.4), (3.8, 11.8, 1.5, 1.6), (-0.2, -0.1, 2.2, 1.3)):
        m.caja(x, y, -2, x + w, y + h, -1.6, b)
    relieve(m, [
        "abbabb",
        "bcabba",
        "ccbbab",
        "bcccba",
        "abbcca",
        "babbcb",
        "bbaacc",
        "abbabc",
        "bbabbb",
    ], {"a": (126, 44, 206), "b": (168, 78, 240), "c": (222, 150, 255)}, y=2.6, fondo=0.8, lado=1.1)
    return m


@aura
def almas():
    """Un brasero de fuego azul."""
    m = Mini(20, 26, 16)
    relieve(m, LLAMA, {"a": (38, 150, 214), "b": ((82, 214, 240), 0.7), "c": ((224, 255, 255), 1.4)}, y=4.4, fondo=2.6)
    hierro, claro = (66, 76, 100), (98, 110, 140)
    m.caja(-5.4, 2.6, -4, 5.4, 5.2, 4, hierro)
    m.caja(-5.9, 4.6, -4.5, 5.9, 5.6, 4.5, claro)
    for x in (-4.6, 3.2):
        m.caja(x, 0, -3.4, x + 1.4, 2.6, -2, hierro)
        m.caja(x, 0, 2, x + 1.4, 2.6, 3.4, hierro)
    return m


def nube(m, x, y, z, k, claro, oscuro):
    m.caja(x - 7 * k, y, z - 3 * k, x + 7 * k, y + 3 * k, z + 3 * k, oscuro)
    m.caja(x - 5 * k, y + 3 * k, z - 2.6 * k, x + 5.6 * k, y + 5 * k, z + 2.6 * k, claro)
    m.caja(x - 3.4 * k, y + 5 * k, z - 2.2 * k, x + 1.6 * k, y + 7 * k, z + 2.2 * k, claro)


@aura
def tormenta():
    m = Mini(20, 24, 12)
    nube(m, 0, 7, 0, 1, (176, 190, 216), (128, 142, 172))
    gota = (84, 164, 250)
    for x, y in ((-5.4, 3.6), (-3.4, 0.6), (3, 3.8), (5.2, 1)):
        m.caja(x - 0.55, y, -0.6, x + 0.55, y + 2.6, 0.6, gota)
    relieve(m, ["..aa", ".aa.", "aaaa", "..aa", ".aa.", ".a.."], {"a": (255, 222, 84)}, x=-0.2, y=0.2, z=-1, fondo=1.6, lado=1.2)
    return m


@aura
def rayo():
    m = Mini(20, 24, 12)
    relieve(m, [
        ".....aaaac",
        "....aaaac.",
        "...aabac..",
        "..aabac...",
        ".aabbaaaac",
        "aabbbbbac.",
        "....abac..",
        "...abac...",
        "...bac....",
        "..aac.....",
        "..ac......",
        "..c.......",
    ], {"a": (122, 220, 255), "b": ((232, 252, 255), 0.5), "c": (52, 142, 226)}, fondo=3)
    return m


@aura
def pirotecnia():
    """Un cohete y su estallido."""
    m = Mini(20, 24, 12)
    colores = ((255, 92, 112), (255, 204, 66), (96, 212, 255), (146, 240, 112), (220, 146, 255))
    for k in range(10):
        a = math.radians(36 * k)
        for r, l in ((4.4, 0.75), (6.6, 1.05)):
            x, y = r * math.sin(a), 9 + r * math.cos(a)
            m.caja(x - l, y - l, 1, x + l, y + l, 1 + 2 * l, colores[k % 5], gira=(0, 0, -36 * k), liso=True)
    g = dict(gira=(0, 0, -24), centro=(0, 6, -2))
    m.caja(-0.4, -3, -2.4, 0.4, 3, -1.6, MADERA, **g)
    m.caja(-1.8, 2.4, -3.8, 1.8, 9.4, -0.2, (232, 60, 74), **g)
    for y in (3.6, 6.8):
        m.caja(-1.95, y, -3.95, 1.95, y + 1.3, -0.05, (250, 246, 240), **g)
    for w, y in ((2.3, 9.4), (1.5, 10.6), (0.7, 11.8)):
        m.caja(-w, y, -2 - w, w, y + 1.2, -2 + w, (255, 204, 66), **g)
    return m


@aura
def arcoiris():
    m = Mini(20, 24, 12)
    for i, color in enumerate(((244, 76, 76), (255, 160, 60), (255, 226, 78), (96, 214, 108), (80, 176, 250), (170, 112, 246))):
        r, n = 9.4 - 1.05 * i, 13
        for k in range(n):
            a = math.pi * (k + 0.5) / n
            x, y, l = r * math.cos(a), 2 + r * math.sin(a), math.pi * r / n / 2 + 0.12
            m.caja(x - 0.55, y - l, -1, x + 0.55, y + l, 1, color, gira=(0, 0, math.degrees(a)), centro=(x, y, 0))
    for x in (-6.4, 6.4):
        nube(m, x, 0, -0.6, 0.52, (255, 255, 255), (214, 228, 248))
    return m


@aura
def alas():
    m = Mini(20, 20, 10)
    c = {"a": (150, 206, 255), "b": ((246, 251, 255), 0.3), "c": (92, 158, 236)}
    ala = [
        "...aaaaa...",
        ".aabbbbbaa.",
        "abbbbbbbbba",
        "abbabbbbbba",
        "abbabbabbba",
        "abbabbabbba",
        "cbbabbabbb.",
        ".cbabbabb..",
        ".cbcbbabb..",
        "..ccbbab...",
        "....cbb....",
        ".....cc....",
    ]
    relieve(m, ala, c, x=-6, fondo=1.8, gira=(0, 0, -8), centro=(0, 4, 0))
    relieve(m, [f[::-1] for f in ala], c, x=6, fondo=1.8, gira=(0, 0, 8), centro=(0, 4, 0))
    oro = (255, 212, 92)
    for x0, z0, x1, z1 in ((-2.4, -2.2, 2.4, -1.2), (-2.4, 1.2, 2.4, 2.2), (-3.2, -1.4, -2.3, 1.4), (2.3, -1.4, 3.2, 1.4)):
        m.caja(x0, 13.4, z0, x1, 14.3, z1, oro)
    return m


@lru_cache(None)
def icono(clave, lado):
    return ICONOS[clave]().revelar(lado)


def foto(clave, ancho, alto, redondo=0.09):
    """Hecha en el juego, en la tarima de su ventana y con el aura puesta, con las esquinas redondas y un filo. @param ancho en píxeles"""
    im = Image.open(FOTOS / f"{clave}.jpg").convert("RGB")
    w = min(im.width, im.height * ancho / alto)
    h = w * alto / ancho
    im = im.crop((round((im.width - w) / 2), round((im.height - h) / 2), round((im.width + w) / 2), round((im.height + h) / 2))).resize((ancho, alto), Image.Resampling.LANCZOS)
    k, radio = 4, ancho * redondo
    forma, filo = Image.new("L", (ancho * k, alto * k)), Image.new("L", (ancho * k, alto * k))
    ImageDraw.Draw(forma).rounded_rectangle((0, 0, ancho * k - 1, alto * k - 1), radio * k, fill=255)
    ImageDraw.Draw(filo).rounded_rectangle((0, 0, ancho * k - 1, alto * k - 1), radio * k, outline=120, width=round(ancho * 0.016 * k))
    im.paste((255, 255, 255), (0, 0), filo.resize(im.size, Image.Resampling.LANCZOS))
    im.putalpha(forma.resize(im.size, Image.Resampling.LANCZOS))
    return im


#: La ciudad de las fotos, a su tamaño: lo que mide de ancho, qué parte de ella queda en el medio (VitrinaPropia.ciudad) y en qué fila está el horizonte.
CIUDAD, CENTRO, HORIZONTE = 1272, 0.716, 399


def foto_ancha(clave, ancho, alto):
    """La misma, con su fondo prolongado por los dos lados y fundida en las orillas: llena la escena de la ficha en Bedrock."""
    im = np.asarray(Image.open(FOTOS / f"{clave}.jpg").convert("RGB")).astype(float)
    h, w = im.shape[:2]
    todo = round(h * ancho / alto)
    x0, y, x = (todo - w) // 2, np.arange(h), np.arange(todo)
    lejos = np.clip((np.abs(x - todo / 2) - w / 2) / (todo / 2 - w / 2), 0, 1)
    # El cielo y el suelo, como en las columnas de sus bordes, sin los edificios.
    fondo = np.zeros((h, todo, 3))
    for columna, mitad in ((im[:, :5], slice(0, todo // 2)), (im[:, -5:], slice(todo // 2, todo))):
        for c, v in enumerate(columna.mean(1).T):
            cielo, suelo = y[6:HORIZONTE - 70], y[HORIZONTE + 7:]
            fondo[:, mitad, c] = np.where(y <= HORIZONTE, np.polyval(np.polyfit(cielo, v[cielo], 3), y), np.polyval(np.polyfit(suelo, v[suelo], 2), y))[:, None]
    fondo *= (1 - 0.30 * lejos ** 1.4)[None, :, None]
    ciudad = Image.open(ESCENAS / "ciudad.png").convert("RGBA")
    ciudad = np.asarray(ciudad.resize((CIUDAD, round(CIUDAD * ciudad.height / ciudad.width)), Image.Resampling.LANCZOS)).astype(float)
    cx, cy = round(todo / 2 - CIUDAD * CENTRO), HORIZONTE - ciudad.shape[0] + 2
    a0, a1 = max(0, cx), min(todo, cx + CIUDAD)
    sitio = np.s_[cy:cy + ciudad.shape[0], a0:a1]
    luz = np.median(np.concatenate([im[200:330, :8].reshape(-1, 3), im[200:330, -8:].reshape(-1, 3)]), 0)
    capa = ciudad[:, a0 - cx:a1 - cx]
    a = capa[..., 3:] / 255 * 0.5 * (1 - 0.45 * lejos[a0:a1])[None, :, None]
    fondo[sitio] = fondo[sitio] * (1 - a) + capa[..., :3] * (0.65 + 0.35 * luz / luz.max()) * a
    r = np.linspace(0, 1, 70)
    m = np.ones(w)
    m[:70], m[-70:] = r * r * (3 - 2 * r), (r * r * (3 - 2 * r))[::-1]
    fondo[:, x0:x0 + w] = fondo[:, x0:x0 + w] * (1 - m)[None, :, None] + im * m[None, :, None]
    orilla = np.clip(np.minimum(x, todo - 1 - x) / (todo * 0.16), 0, 1)
    opaco = np.broadcast_to((orilla * orilla * (3 - 2 * orilla) * 255)[None, :, None], (h, todo, 1))
    return Image.fromarray(np.clip(np.concatenate([fondo, opaco], 2), 0, 255).astype("uint8"), "RGBA").resize((ancho, alto), Image.Resampling.LANCZOS)


def tarima():
    """Donde se sube el personaje: dos peldaños redondos de piedra clara y, aparte, el aro que se enciende con el color del aura. Se ve desde la misma altura que él (cliente/Escenario.java)."""
    capas = []
    for solo_luz in (False, True):
        f = Foto(900, 50, -99, 0, math.radians(-11.5))
        azar = random.Random(5)
        for r, y0, y1, tono in ((21, 0, 2.2, 150), (17, 2.2, 4.4, 196)):
            for x in range(-r, r):
                for z in range(-r, r):
                    lejos = math.hypot(x + 0.5, z + 0.5)
                    if lejos > r:
                        continue
                    aro = y1 > 3 and 12.6 < lejos < 14.4
                    q = tono * (1 + azar.uniform(-0.04, 0.04)) * (0.94 if (x // 4 + z // 4) % 2 else 1)
                    if solo_luz:
                        color = (255, 255, 255, 255) if aro else (0, 0, 0, 255)
                    else:
                        color = (q * 0.5,) * 3 + (255,) if aro else (q, q * 1.01, q * 1.06, 255)
                    liso = lambda k: np.array([[[*(c * k for c in color[:3]), 255]]], float)
                    f.cara("up", (x, y0, z), (x + 1, y1, z + 1), liso(1), (0, 0, 1, 1))
                    if z < 0 and math.hypot(x + 0.5, z - 0.5) > r:
                        f.cara("north", (x, y0, z), (x + 1, y1, z + 1), liso(0.62 + 0.1 * math.cos(x / r * 1.4)), (0, 0, 1, 1))
        capas.append(f.revelar())
    caja = capas[0].getbbox()
    piedra, luz = (c.crop(caja).resize((512, round(512 * (caja[3] - caja[1]) / (caja[2] - caja[0]))), Image.Resampling.LANCZOS) for c in capas)
    aro = luz.convert("L")
    brilla = Image.new("RGBA", luz.size, (255, 255, 255, 0))
    brilla.putalpha(aro)
    return piedra, brilla


def principal():
    sitio = RES / "assets/calvoscraft/textures/gui/aura"
    bedrock = RAIZ / "servidor/bedrock/textures/ui/calvos/aura"
    for d in (sitio, bedrock):
        d.mkdir(parents=True, exist_ok=True)
    for clave in ICONOS:
        icono(clave, VENTANA).quantize(255, Image.Quantize.FASTOCTREE).save(sitio / f"{clave}.png", optimize=True)
        (sitio / f"{clave}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
        icono(clave, 64).quantize(255, Image.Quantize.FASTOCTREE).save(bedrock / f"{clave}.png", optimize=True)
        foto_ancha(clave, 534, 200).save(bedrock / f"foto_{clave}.png", optimize=True)
    for cual, im in zip(("tarima", "tarima_luz"), tarima()):
        im.save(RES / f"assets/calvoscraft/textures/gui/escena/{cual}.png", optimize=True)
        (RES / f"assets/calvoscraft/textures/gui/escena/{cual}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
        print(cual, im.size)
    (RES / "calvoscraft/iconos_auras.json").write_text(json.dumps({f"calvoscraft:{c}": f"ui/calvos/aura/{c}" for c in ICONOS}, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    if len(sys.argv) > 1:
        m = Image.new("RGBA", (6 * 190, 3 * 190), (36, 42, 78, 255))
        for i, c in enumerate(ICONOS):
            m.alpha_composite(icono(c, 128), (i % 6 * 190 + 10, i // 6 * 190 + 30))
            m.alpha_composite(icono(c, 36), (i % 6 * 190 + 146, i // 6 * 190 + 90))
        m.convert("RGB").save(sys.argv[1])
    principal()
