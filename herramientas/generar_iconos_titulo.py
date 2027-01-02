#!/usr/bin/env python3
"""Las figuras que acompañan al título de cada menú: miniaturas de cubos, hechas a propósito para él y fotografiadas como los retratos de los vecinos.

Salen dos veces: en textures/gui/titulo para las ventanas (VentanaPropia) y como letras de la fuente «titulos» para los cofres dibujados (Titulos.java).
Una figura nueva es una función más con @icono; se llama como el nombre que usa Titulos.java. `python3 generar_iconos_titulo.py /tmp/hoja.png` guarda además una hoja con todas para revisarlas.
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

from generar_menu_ivy import E, ESPACIOS, RES, TITULO, mover
from generar_menu_misiones import DATOS
from retrato_ivy import Foto, giro

VENTANA, COFRE = 184, 25  # lado del dibujo de las ventanas, en píxeles, y el de los cofres, en píxeles de menú
SITIO = (8, 3)  # dónde va en la cabecera de los cofres
ICONOS = {}
SOLO_VENTANA = ("juego_", "mapa_", "pasaporte_oro", "trompeta", "vito", "gus", "noria", "globo", "tesoro", "carnaval", "objetos", "op_")  # las que ningún cofre lleva en su título: no gastan letra
CON_LETRA = ("mapa_correo", "juego_contrarreloj")  # salvo estas, que van en la cabecera de su propio menú


def sola(k):
    """Si no gasta letra."""
    return k.startswith(SOLO_VENTANA) and k not in CON_LETRA


ORO, ORO2, CREMA, BLANCO, NEGRO = (255, 200, 62), (214, 148, 34), (250, 238, 210), (246, 248, 252), (34, 36, 48)
MADERA, MADERA2, PIEDRA, PIEDRA2, HIERRO = (178, 124, 72), (124, 82, 48), (164, 172, 184), (120, 128, 142), (206, 214, 224)
ROJO, ROJO2, VERDE, VERDE2, CELESTE, AZUL, MORADO, ROSA = (232, 74, 68), (170, 44, 48), (108, 194, 84), (72, 146, 62), (120, 206, 250), (62, 118, 214), (152, 92, 224), (250, 150, 180)
PIEL, PIEL2, PIEL3 = (240, 190, 150), (206, 150, 112), (172, 116, 82)
LETRA = {
    ".": None, "o": ORO, "O": ORO2, "c": CREMA, "w": BLANCO, "n": NEGRO, "m": MADERA, "M": MADERA2, "p": PIEDRA, "P": PIEDRA2, "h": HIERRO, "r": ROJO, "R": ROJO2, "v": VERDE, "V": VERDE2,
    "a": CELESTE, "z": AZUL, "l": MORADO, "s": ROSA, "k": PIEL, "K": PIEL2, "b": (108, 68, 40), "y": (255, 232, 130), "g": (206, 216, 226), "x": (96, 74, 52),
}


class Mini:
    """Un juguete de cajas. x va hacia la derecha, y hacia arriba y z hacia el fondo; una unidad es un píxel de su dibujo."""

    def __init__(self, unidades=20, vuelta=30, cabeceo=20):
        self.f = Foto(300, unidades * 1.5, -99, math.radians(vuelta), -math.radians(cabeceo))
        self.azar = random.Random(7)

    def pinta(self, color, w, h, dibujo=None, k=1.0, liso=False):
        """La textura de una cara: el dibujo, si lo hay, sobre el color; un poco de grano y el canto más claro arriba."""
        w, h = max(1, round(w)), max(1, round(h))
        if dibujo:
            h, w = len(dibujo), len(dibujo[0])
        t = np.zeros((h, w, 4))
        for y in range(h):
            for x in range(w):
                c = LETRA[dibujo[y][x]] if dibujo else None
                q = k * (1 if liso else 1 + self.azar.uniform(-0.045, 0.045))
                t[y, x] = [min(255, v * q) for v in (c or color)] + [255]
        return t

    def caja(self, x0, y0, z0, x1, y1, z1, color, frente=None, lado=None, arriba=None, gira=None, centro=None, liso=False):
        """@param gira grados sobre x, y, z"""
        a, b = (-x1, y0, z0), (-x0, y1, z1)
        w, h, d = x1 - x0, y1 - y0, z1 - z0
        m, c = np.eye(3), np.zeros(3)
        if gira:
            gx, gy, gz = (math.radians(v) for v in gira)
            m = giro("z", -gz) @ giro("y", gy) @ giro("x", gx)
            c = np.array(centro or ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), float) * (-1, 1, 1)
        for cara, tex in (
            ("north", self.pinta(color, w, h, frente, 1, liso)), ("up", self.pinta(color, w, d, arriba, 1.16, liso)), ("down", self.pinta(color, w, d, None, 0.6, liso)),
            ("east", self.pinta(color, d, h, lado, 0.8, liso)), ("west", self.pinta(color, d, h, lado, 0.8, liso)), ("south", self.pinta(color, w, h, None, 0.7, liso)),
        ):
            self.f.cara(cara, a, b, tex, (0, 0, 1, 1), m, c)

    def moneda(self, x, y, z, r=4, alto=1.6):
        """Tumbada, con ocho lados aproximados por tres cajas."""
        for w, d, dy in ((r, r * 0.5, 0), (r * 0.5, r, 0.01), (r * 0.8, r * 0.8, -0.01)):
            self.caja(x - w, y, z - d, x + w, y + alto + dy, z + d, ORO)
        self.caja(x - r * 0.45, y + alto, z - r * 0.45, x + r * 0.45, y + alto + 0.25, z + r * 0.45, ORO2)

    def persona(self, x, z, piel, pelo, ropa, peinado="corto", y=0.0):
        """Cabeza grande y hombros, como los vecinos."""
        cara = ["KKKKKKKK", "kkkkkkkk", "kkkkkkkk", "kwnkknwk", "kknkknkk", "kkkkkkkk", "kkkRRkkk", "kkkkkkkk"]
        k = {"k": piel, "K": tuple(v * 0.86 for v in piel)}
        viejo = {c: LETRA[c] for c in k}
        LETRA.update(k)
        self.caja(x - 4, y + 5, z - 4, x + 4, y + 13, z + 4, piel, cara)
        LETRA.update(viejo)
        self.caja(x - 4.4, y + 0, z - 2.4, x + 4.4, y + 5, z + 2.4, ropa)
        self.caja(x - 4.3, y + 11.6, z - 4.4, x + 4.3, y + 14.2, z + 4.4, pelo)
        self.caja(x - 4.4, y + (3 if peinado == "largo" else 8), z - 0.5, x + 4.4, y + 12, z + 4.5, pelo)
        if peinado == "largo":
            self.caja(x - 4.4, y + 5, z - 3, x - 3.8, y + 12, z + 1, pelo)
            self.caja(x + 3.8, y + 5, z - 3, x + 4.4, y + 12, z + 1, pelo)

    def casa(self, x, z, k, pared, tejado, puerta=ROJO2):
        a = 5 * k
        self.caja(x - a, 0, z - a * 0.8, x + a, 6.4 * k, z + a * 0.8, pared)
        for i in range(6):
            q = i / 6
            self.caja(x - a * 1.25 * (1 - q), (6.4 + i * 1.05) * k, z - a, x + a * 1.25 * (1 - q), (7.6 + i * 1.05) * k, z + a, tejado if i % 2 else tuple(v * 0.9 for v in tejado))
        self.caja(x - 3.6 * k, 0, z - a * 0.8 - 0.5, x - 0.8 * k, 4.6 * k, z - a * 0.8, puerta)
        self.caja(x + 0.8 * k, 2 * k, z - a * 0.8 - 0.5, x + 3.6 * k, 4.8 * k, z - a * 0.8, (255, 226, 130), liso=True)

    def revelar(self, lado):
        im = self.f.revelar()
        im = im.crop(im.getbbox())
        util = lado * 0.94
        k = util / max(im.size)
        im = im.resize((max(1, round(im.width * k)), max(1, round(im.height * k))), Image.Resampling.LANCZOS)
        hoja = Image.new("RGBA", (lado, lado))
        hoja.alpha_composite(im, ((lado - im.width) // 2, (lado - im.height) // 2))
        # Un filo oscuro, para que se recorte igual sobre cualquier color de cabecera.
        filo = hoja.getchannel("A").filter(ImageFilter.MaxFilter(2 * max(1, round(lado * 0.014)) + 1)).filter(ImageFilter.GaussianBlur(lado * 0.006))
        fondo = Image.new("RGBA", hoja.size, (10, 20, 44, 0))
        fondo.putalpha(filo.point(lambda v: round(v * 0.62)))
        fondo.alpha_composite(hoja)
        return fondo


def icono(f):
    ICONOS[f.__name__] = f
    return f


@icono
def calvomatica():
    """La máquina de la plaza en pequeño: el cuerpo azul con la manivela, la boca con una cápsula, la bola de cristal llena y la corona."""
    m = Mini(26, 28, 12)
    azul, azul2, vidrio = (52, 108, 184), (36, 78, 142), (206, 224, 238)
    m.caja(-8, 0, -8, 8, 1.8, 8, BLANCO)
    m.caja(-7, 1.8, -7, 7, 2.8, 7, ORO)
    m.caja(-6, 2.8, -6, 6, 6, 6, azul)
    m.caja(-5.2, 6, -5.2, 5.2, 11.6, 5.2, azul)
    # Chapa con la manivela y, debajo, la boca.
    m.caja(-3.8, 6.8, -6.2, 3.8, 11.4, -5.2, CREMA, ["cccccccc", "ccccccoo", "cccooooc", "cooooccc", "oocccccc"])
    m.caja(-4.2, 2.8, -6.8, 4.2, 6.8, -5.8, ORO, ["oooooooo", "onnrrnno", "onrrrrno", "onwwwwno"])
    m.caja(-4.2, 2.8, -8.6, 4.2, 3.8, -6.8, ORO)
    m.caja(-7, 11.6, -7, 7, 13.4, 7, ORO, ["oyoyoyoyoyoy", "OOOOOOOOOOOO"], ["oyoyoyoyoyoy", "OOOOOOOOOOOO"])
    bola = ["wwggggggggg", "wwwgggggggg", "wgggggggggg", "gggggaggggg", "ggrgggggoog", "grraagoorrg", "voozzrraavv", "vrrooaallrr", "allroovvaao"]
    m.caja(-6.4, 13.4, -6.4, 6.4, 20.6, 6.4, vidrio, bola, bola)
    m.caja(-4.8, 20.6, -4.8, 4.8, 21.8, 4.8, vidrio)
    m.caja(-2.8, 21.8, -2.8, 2.8, 22.6, 2.8, azul2)
    m.caja(-3.2, 22.6, -3.2, 3.2, 24, 3.2, ORO)
    for x in (-3.2, -0.7, 1.8):
        for z in (-3.2, 1.8):
            m.caja(x, 24, z, x + 1.4, 25.8 if x != -0.7 else 26.4, z + 1.4, ORO)
    return m


@icono
def ayuda():
    """Un poste con flechas: por dónde ir."""
    m = Mini(22, 24, 14)
    m.caja(-4.5, 0, -4.5, 4.5, 2, 4.5, VERDE)
    m.caja(-1, 2, -1, 1, 20, 1, MADERA2)
    for y, color, q in ((14, ORO, 1), (9, CELESTE, -1), (4.4, ROJO, 1)):
        x0, x1 = sorted((-5 * q, 7 * q))
        m.caja(x0, y, -2.2, x1, y + 4, -1, color)
        for i in range(2):
            a, b = sorted(((7 + i) * q, (8 + i) * q))
            m.caja(a, y + 0.9 * (i + 1) - 0.2, -2.2, b, y + 4.2 - 0.9 * (i + 1), -1, color)
        a, b = sorted((-3 * q, 5 * q))
        m.caja(a, y + 1.6, -2.45, b, y + 2.5, -2.2, BLANCO, liso=True)
    m.caja(-1.5, 20, -1.5, 1.5, 21.2, 1.5, ORO)
    return m


@icono
def juegos():
    """Un cartucho de dinamita con la mecha encendida."""
    m = Mini(20, 30, 20)
    r = "rrRrrrRrrrRrrrR"
    f = [r] * 4 + ["w" * 15, "wnnnwnwwnwnnnww", "wwnwwnnwnwwnwww", "wwnwwnwnnwwnwww", "wwnwwnwwnwwnwww", "w" * 15] + [r] * 4
    m.caja(-6, 0, -6, 6, 12, 6, ROJO, f, f, ["wRrwwrrwwrRw", "RrrrrrrrrrrR"] * 6)
    m.caja(-0.6, 12, -0.6, 0.6, 14.4, 0.6, NEGRO)
    m.caja(0, 14, -0.6, 2.4, 15.2, 0.6, NEGRO)
    m.caja(2, 14.6, -1.4, 4.8, 17.4, 1.4, (255, 150, 40), gira=(0, 0, 45), liso=True)
    m.caja(2.6, 15.2, -1.9, 4.2, 16.8, 1.4, (255, 240, 150), gira=(0, 0, 45), liso=True)
    for x, y in ((5.9, 18.4), (1.2, 18.2), (6.2, 14.6)):
        m.caja(x, y, -0.5, x + 1, y + 1, 0.5, ORO, liso=True)
    return m


@icono
def concurso():
    """Una casa a medio construir, con la grúa que le trae el tejado."""
    m = Mini(26, 30, 24)
    m.caja(-10, 0, -7, 10, 2, 7, (134, 92, 58))
    m.caja(-10, 2, -7, 10, 3.4, 7, VERDE)
    # la casa, con las paredes en escalera
    m.caja(-3, 3.4, -4, 8, 8.4, 4.5, CREMA)
    m.caja(-3, 8.4, -4, 1, 11, 4.5, CREMA)
    m.caja(6, 8.4, -4, 8, 9.8, 4.5, CREMA)
    m.caja(3.6, 3.4, -4.5, 6.2, 8, -3.9, MADERA2)
    m.caja(-1.6, 5, -4.5, 1.2, 7.6, -3.9, (120, 200, 240), liso=True)
    # la grúa
    m.caja(-8.4, 3.4, -1, -6.4, 20.6, 1, ORO, ["oO", "Oo"] * 9, ["oO", "Oo"] * 9)
    m.caja(-10.6, 20, -1, 7.4, 21.8, 1, ORO, ["oOoOoOoOoOoOoOoOoO", "OoOoOoOoOoOoOoOoOo"])
    m.caja(-11, 18.4, -1.6, -8.6, 21.4, 1.6, HIERRO)
    m.caja(-8.2, 21.8, -0.8, -6.6, 23.6, 0.8, ORO2)
    m.caja(3.6, 16, -0.4, 4.2, 20, 0.4, NEGRO)
    m.caja(0.6, 12.8, -2.6, 7.2, 16, 2.6, ROJO)
    return m


@icono
def clasificacion():
    """El podio, con la copa en el primer puesto."""
    m = Mini(24, 24, 18)
    m.caja(-3.5, 0, -3.5, 3.5, 9, 3.5, AZUL, ["zzzzzzz", "zzzwzzz", "zzwwzzz", "zzzwzzz", "zzzwzzz", "zzwwwzz", "zzzzzzz", "zzzzzzz", "zzzzzzz"])
    m.caja(-10.5, 0, -3.5, -3.5, 6, 3.5, HIERRO)
    m.caja(3.5, 0, -3.5, 10.5, 4, 3.5, (214, 138, 84))
    m.caja(-2, 9, -2, 2, 10.2, 2, ORO2)
    m.caja(-0.7, 10.2, -0.7, 0.7, 12.4, 0.7, ORO)
    m.caja(-3, 12.4, -3, 3, 18, 3, ORO, ["yyyyyy", "oyoooo", "oyoooo", "oyoooo", "oooooO", "OoooOO"], None, ["OOOOOO", "OMMMMO", "OMMMMO", "OMMMMO", "OMMMMO", "OOOOOO"])
    for q in (-1, 1):
        for x0, x1, y0, y1 in ((3, 5, 16, 17), (4.2, 5.2, 13.8, 17), (3, 5, 13.4, 14.3)):
            a, b = sorted((x0 * q, x1 * q))
            m.caja(a, y0, -0.6, b, y1, 0.6, ORO2)
    return m


@icono
def amigos():
    m = Mini(22, 18, 10)
    m.persona(4.6, 3, PIEL3, (56, 38, 32), CELESTE, "corto", 1)
    m.persona(-4.2, -3, PIEL, (222, 142, 56), ROJO, "largo")
    return m


@icono
def viaje():
    """Un portal abierto."""
    m = Mini(22, 32, 14)
    obs, luz = (62, 44, 92), (176, 96, 255)
    m.caja(-7, 0, -2, 7, 3, 2, obs)
    m.caja(-7, 15, -2, 7, 18, 2, obs)
    for x in (-7, 4):
        m.caja(x, 3, -2, x + 3, 15, 2, obs)
    LETRA.update({"1": luz, "2": (206, 146, 255), "3": (136, 66, 226), "4": (240, 214, 255)})
    m.caja(-4, 3, -0.6, 4, 15, 0.6, luz, ["31123311", "11224211", "12244221", "12411242", "24113124", "24133112", "21331342", "12413421", "11244211", "31122113", "33111133", "13331331"], liso=True)
    for x, y in ((-9, 13), (8.4, 7), (-8.6, 5)):
        m.caja(x, y, -3, x + 1.2, y + 1.2, -1.8, (206, 146, 255), liso=True)
    return m


@icono
def parcela():
    """Una casita en su trozo de césped, con valla y árbol."""
    m = Mini(24, 30, 24)
    m.caja(-9, 0, -8, 9, 2, 8, (134, 92, 58))
    m.caja(-9, 2, -8, 9, 3.4, 8, VERDE)
    g = Mini.casa
    base = m.caja
    m.caja = lambda x0, y0, z0, x1, y1, z1, *r, **k: base(x0, y0 + 3.4, z0, x1, y1 + 3.4, z1, *r, **k)
    g(m, -2, 1.5, 1.05, CREMA, ROJO)
    m.caja(6, 0, 1, 7.2, 4, 2.2, MADERA2)
    m.caja(4.2, 4, -1, 9, 8.6, 4, VERDE2)
    for x in (2.4, 5, 7.6):
        m.caja(x, 0, -7.4, x + 0.9, 3, -6.6, BLANCO)
    m.caja(2.2, 1.4, -7.3, 8.8, 2.2, -6.7, BLANCO)
    return m


@icono
def parcela_mediana():
    """Dos plantas, porche y dos árboles."""
    m = Mini(26, 30, 24)
    m.caja(-11, 0, -8, 11, 2, 8, (134, 92, 58))
    m.caja(-11, 2, -8, 11, 3.4, 8, VERDE)
    b, azul = 3.4, (76, 132, 214)
    m.caja(-8, b, -4, 4, b + 11, 5, CREMA)
    m.caja(-8.4, b + 5.2, -4.4, 4.4, b + 6, 5.4, MADERA2)
    for i in range(6):
        q = i / 6
        m.caja(-2 - 7.4 * (1 - q), b + 11 + i, -5, -2 + 7.4 * (1 - q), b + 12.1 + i, 6, azul if i % 2 else (64, 112, 190))
    m.caja(1.2, b + 12, 1, 3.2, b + 17.6, 3, ROJO2)
    m.caja(-3.4, b, -4.6, -0.8, b + 4.4, -4, ROJO2)
    for x, y in ((-7, 1.6), (0.8, 1.6), (-7, 7.4), (-3.2, 7.4), (0.8, 7.4)):
        m.caja(x, b + y, -4.6, x + 2.4, b + y + 2.4, -4, (255, 226, 130), liso=True)
    m.caja(7.4, b, 1, 8.6, b + 4, 2.2, MADERA2)
    m.caja(5.4, b + 4, -1, 10.4, b + 9.4, 4, VERDE2)
    m.caja(6, b, -5.6, 9.4, b + 1.8, -3.4, VERDE2)
    for x in (-10.4, 5, 7.6, 10):
        m.caja(x, b, -7.4, x + 0.9, b + 3, -6.6, BLANCO)
    m.caja(5, b + 1.4, -7.3, 10.8, b + 2.2, -6.7, BLANCO)
    return m


@icono
def parcela_grande():
    """Una mansión con dos torres, bandera y fuente."""
    m = Mini(30, 30, 24)
    m.caja(-13, 0, -9, 13, 2, 9, (134, 92, 58))
    m.caja(-13, 2, -9, 13, 3.4, 9, VERDE)
    b, tejado = 3.4, MORADO
    m.caja(-7, b, -1, 7, b + 9, 7, BLANCO)
    for i in range(5):
        q = i / 5
        m.caja(-8 * (1 - q * 0.7), b + 9 + i, -2, 8 * (1 - q * 0.7), b + 10.1 + i, 8, tejado if i % 2 else (132, 78, 200))
    for s in (-1, 1):
        cx = 8.6 * s
        m.caja(cx - 2.8, b, -3, cx + 2.8, b + 13, 3, CREMA)
        for i in range(5):
            q = 3.6 * (1 - i / 5)
            m.caja(cx - q, b + 13 + 1.2 * i, -q, cx + q, b + 14.3 + 1.2 * i, q, tejado if i % 2 else (132, 78, 200))
        for y in (3, 8.4):
            m.caja(cx - 1.1, b + y, -3.6, cx + 1.1, b + y + 2.8, -3, (255, 226, 130), liso=True)
    m.caja(-1.8, b, -1.8, 1.8, b + 5.4, -1, MADERA2)
    m.caja(-2.6, b + 5.4, -2.6, 2.6, b + 6.4, -1, ORO)
    for x in (-5.4, 3.4):
        m.caja(x, b + 4.4, -1.6, x + 2, b + 7, -1, (255, 226, 130), liso=True)
    m.caja(-0.3, b + 14, 2, 0.3, b + 21, 2.6, MADERA2)
    m.caja(0.3, b + 17.6, 2, 5, b + 20.8, 2.5, ORO)
    m.caja(-3, b, -7.6, 3, b + 1.4, -4, PIEDRA)
    m.caja(-2.2, b + 1.2, -6.9, 2.2, b + 1.7, -4.7, CELESTE)
    m.caja(-0.5, b + 1.4, -6.3, 0.5, b + 4.4, -5.3, CELESTE, liso=True)
    return m


def alerta():
    """La señal de peligro, enorme, de las ventanas que lo borran todo. No es la figura de ningún título."""
    m = Mini(24, 24, 12)
    m.f = Foto(700, 36, -99, math.radians(24), -math.radians(12))  # Más grande que las figuras.
    filas = 16
    for i in range(filas):
        a, y = 10.6 * (1 - i / filas) + 0.6, i * 1.12
        m.caja(-a, y, -1.6, a, y + 1.12, 1.6, ROJO if i else ROJO2)
        if i and a > 3:
            m.caja(2.5 - a, y, -2.1, a - 2.5, y + 1.12, -1.6, (255, 206, 64))
    m.caja(-1.15, 5.6, -2.9, 1.15, 12, -2.1, NEGRO)
    m.caja(-1.15, 2.3, -2.9, 1.15, 4.5, -2.1, NEGRO)
    return m


@icono
def venta():
    """La casa, con su cartel."""
    m = Mini(23, 28, 18)
    m.casa(-2, 3, 1.25, (244, 214, 160), AZUL, MADERA2)
    m.caja(5.4, 0, -6, 6.6, 9, -5, MADERA2)
    m.caja(2, 4.6, -7, 10, 11, -6, ORO, ["OOOOOOOO", "OoccccoO", "OccOOccO", "OcOccOcO", "OccOOccO", "OoccccoO", "OOOOOOOO"])
    return m


class Dibujada(Mini):
    """Una figura ya pintada, en iconos/."""

    def __init__(self, nombre):
        self.f = self
        self.nombre = nombre

    def revelar(self, lado=None):
        return Mini.revelar(self, lado) if lado else Image.open(Path(__file__).parent / f"iconos/{self.nombre}.png").convert("RGBA")


@icono
def monedas():
    """Pilas de la misma moneda que acompaña al número (generar_monedas.py)."""
    return Dibujada("monton")


@icono
def ivy():
    m = Mini(11, 20, 8)
    m.f.modelo("ivy/cabeza_feliz", np.zeros(3) - 8)
    return m


@icono
def skin():
    """Una camiseta de colores."""
    m = Mini(20, 24, 12)
    f = ["llkkkkll", "lllkklll", "llllllll", "llllllll", "oooooooo", "llllllll", "llllllll", "llllllll", "llllllll", "LLLLLLLL".lower()]
    m.caja(-4, 0, -2, 4, 11, 2, MORADO, f)
    for q in (-1, 1):
        a, b = sorted((4 * q, 7.6 * q))
        m.caja(a, 4.6, -1.8, b, 11, 1.8, MORADO, gira=(0, 0, -16 * q), centro=(4 * q, 11, 0))
        a, b = sorted((3.9 * q, 7.8 * q))
        m.caja(a, 4.4, -1.95, b, 5.8, 1.95, ORO, gira=(0, 0, -16 * q), centro=(4 * q, 11, 0))
    m.caja(-2, 10.4, -1.4, 2, 11.2, 1.4, (96, 52, 156))
    return m


@icono
def candado():
    m = Mini(18, 28, 16)
    m.caja(-5.5, 0, -3, 5.5, 9, 3, ORO, ["yyyyyyyyyyy", "ooooooooooo", "ooooonooooo", "oooonnnoooo", "oooonnnoooo", "ooooonooooo", "ooooonooooo", "ooooooooooo", "OOOOOOOOOOO"])
    for x in (-4, 2):
        m.caja(x, 9, -1, x + 2, 14, 1, HIERRO)
    m.caja(-4, 13, -1, 4, 15, 1, HIERRO)
    return m


@icono
def bienvenida():
    """La puerta de la ciudad, abierta y con banderas."""
    m = Mini(24, 24, 14)
    for x in (-10, 5):
        m.caja(x, 0, -3, x + 5, 13, 3, PIEDRA)
        for dx in (0, 2, 4):
            m.caja(x + dx, 13, -3, x + dx + 1, 14.6, 3, PIEDRA2)
        m.caja(x + 2.2, 14, -0.4, x + 2.9, 20, 0.4, MADERA2)
        m.caja(x + 2.9, 16.6, -0.3, x + 6.6, 19.8, 0.3, ROJO if x < 0 else CELESTE)
        m.caja(x + 1.8, 6.5, -3.3, x + 3.2, 9.5, -3, (255, 226, 130), liso=True)
    m.caja(-5, 8.6, -2.2, 5, 12, 2.2, PIEDRA2)
    m.caja(-5, 0, 1.6, 5, 8.6, 2.2, (255, 214, 120), ["yyyyyyyyyy", "yyyyyyyyyy", "yyyywwyyyy", "yyywwwwyyy", "yyywwwwyyy", "yyywwwwyyy", "yywwwwwwyy", "yywwwwwwyy"], liso=True)
    m.caja(-5, 0, -4, 5, 0.6, 2, MADERA)
    return m


@icono
def cuentas():
    """Un ordenador y un móvil, unidos."""
    m = Mini(24, 24, 14)
    pantalla = ["nnnnnnnnnnnnnn", "naaaaaaaaaaaan", "naawwaaaaaaaan", "naaaaaaaawwaan", "naaaaaaaaaaaan", "nvvvvaaaavvvvn", "nvvvvvvvvvvvvn", "nmmmmmmmmmmmmn", "nnnnnnnnnnnnnn"]
    m.caja(-11, 5, -1, 3, 14, 1, NEGRO, pantalla)
    m.caja(-5.4, 1.4, 0, -2.6, 5, 1, PIEDRA2)
    m.caja(-8, 0, -2, 0, 1.4, 3, PIEDRA)
    m.caja(4, 0, -5, 10.5, 11.6, -3.8, (58, 62, 80), ["nnnnnn", "naaaan", "nawaan", "naaaan", "naaaan", "nvvvvn", "nvvvvn", "nmmmmn", "nmmmmn", "nnwwnn"])
    for x in (0.4, 4.2):
        m.caja(x, 14.6, -3, x + 4.4, 15.6, -2, ORO)
        m.caja(x, 17.4, -3, x + 4.4, 18.4, -2, ORO)
        m.caja(x, 14.6, -3, x + 1, 18.4, -2, ORO)
        m.caja(x + 3.4, 14.6, -3, x + 4.4, 18.4, -2, ORO)
    return m


@icono
def discord():
    """El logo de Discord en una placa con relieve."""
    m = Mini(20, 24, 12)
    FONDO, CANTO = (88, 101, 242), (62, 72, 190)
    for w, y0, y1 in ((9, 2.6, 15.4), (8.2, 1.8, 16.2), (7, 1, 17)):
        m.caja(-w, y0, -0.6, w, y1, 2, CANTO)
        m.caja(-w + 0.7, y0 + 0.7, -1.2, w - 0.7, y1 - 0.7, -0.6, FONDO, liso=True)
    logo = [
        "..www....www..",
        ".wwwwwwwwwwww.",
        ".wwwwwwwwwwww.",
        "wwwwwwwwwwwwww",
        "www..wwww..www",
        "www..wwww..www",
        "wwwwwwwwwwwwww",
        "wwwwwwwwwwwwww",
        "www.wwwwww.www",
        ".www......www.",
    ]
    for f, fila in enumerate(logo):
        c = 0
        while c < len(fila):
            hasta = c
            while hasta < len(fila) and fila[hasta] == "w":
                hasta += 1
            if hasta > c:
                m.caja(c - 7, 13.6 - f, -2.4, hasta - 7, 14.6 - f, -1.1, BLANCO, liso=True)
            c = max(hasta, c + 1)
    return m


@icono
def escudo():
    """Administración."""
    m = Mini(20, 26, 10)
    capas = [(6.5, 13.5, 16), (6.5, 8, 13.5), (5.5, 5, 8), (4, 2.6, 5), (2.2, 0.8, 2.6)]
    for w, y0, y1 in capas:
        m.caja(-w, y0, -1.2, w, y1, 1.2, HIERRO)
        m.caja(-w + 1.3, y0 + (0.3 if w < 3 else 0), -1.8, w - 1.3, y1 - (1.3 if y1 == 16 else 0), -1.2, AZUL)
    for w, y0, y1 in ((0.9, 5, 13), (4, 8.6, 10.6), (2.4, 6.8, 11.4)):
        m.caja(-w, y0, -2.5, w, y1, -1.8, ORO)
    return m


@icono
def base():
    """Las bases protegidas: el Centinela, con su escudo y el foco."""
    m = Mini(22, 28, 14)
    acero, marino = (104, 112, 130), (40, 82, 158)
    m.caja(-5, 0, -4.4, 5, 2, 4.4, PIEDRA2)
    m.caja(-3, 2, -2.6, 3, 10, 2.6, (62, 68, 84))
    m.caja(-3.8, 9.4, -3.4, 3.8, 10.8, 3.4, ORO2)
    for w, y0, y1 in ((4, 5.2, 9.2), (3.2, 3.4, 5.2), (1.8, 2, 3.4)):
        m.caja(-w, y0, -4.6, w, y1, -3.2, ORO)
        m.caja(-w + 0.9, y0 + (0.5 if w < 2 else 0), -5.1, w - 0.9, y1 - (0.9 if y1 == 9.2 else 0), -4.6, AZUL)
    m.caja(-1.4, 6, -5.6, 1.4, 7.6, -5.1, ORO)
    # La cabeza.
    m.caja(-3.8, 11, -3, 3.8, 14, 3.6, acero)
    m.caja(-3.8, 14, -3, 3.8, 17, 3.6, marino)
    m.caja(-3.2, 11.2, -5.2, 3.2, 16.6, -3, ORO2)
    m.caja(-2.3, 12.1, -5.5, 2.3, 15.7, -5.1, CELESTE, liso=True)
    m.caja(-0.9, 13.1, -5.8, 0.9, 14.8, -5.4, BLANCO, liso=True)
    for x in (-5, 3.8):
        m.caja(x, 12.2, -1.2, x + 1.2, 15.4, 2, acero)
    m.caja(-2.2, 17, -1.8, 2.2, 18.2, 2.4, ORO)
    for x in (-2.2, -0.6, 1):
        m.caja(x, 18.2, -1.8, x + 1.2, 19.8 if x == -0.6 else 19.2, -0.6, ORO)
    return m


@icono
def servidor():
    m = Mini(20, 30, 18)
    for i in range(3):
        y = i * 5
        m.caja(-6, y, -5, 6, y + 4.4, 5, (74, 86, 116), ["ppppppppppp" + "p", "pPPPPPPpvpop", "pPPPPPPppppp", "PPPPPPPPPPPP"])
        m.caja(-5.4, y + 4.4, -4.4, 5.4, y + 5, 4.4, NEGRO)
    for x in (2, 4):
        for i in range(3):
            m.caja(x, i * 5 + 1.8, -5.4, x + 1.1, i * 5 + 2.9, -5, ((120, 255, 130), (120, 255, 130), ORO)[i] if x == 2 else CELESTE, liso=True)
    return m


@icono
def mazo():
    """Las sanciones."""
    m = Mini(22, 26, 18)
    m.caja(-7, 0, -4, 5, 2, 4, MADERA2)
    m.caja(-5.4, 2, -3, 3.4, 3.4, 3, MADERA)
    g = dict(gira=(0, 0, -28), centro=(-1, 9, 0))
    m.caja(-1, 8, -0.9, 13, 9.8, 0.9, MADERA, **g)
    m.caja(-4.6, 4, -2.8, 1.2, 14, 2.8, (150, 92, 52), **g)
    for y in (4.8, 11.8):
        m.caja(-4.9, y, -3.1, 1.5, y + 1.4, 3.1, ORO, **g)
    return m


@icono
def registro():
    """Una tablilla con sus anotaciones."""
    m = Mini(20, 24, 12)
    m.caja(-6, 0, 0, 6, 16, 1.4, MADERA)
    m.caja(-5, 1, -0.5, 5, 14, 0, CREMA, ["cccccccccc", "cccccccccc", "cvczzzzzzc", "cccccccccc", "cvczzzzccc", "cccccccccc", "crczzzzzzc", "cccccccccc", "cvczzzzzcc", "cccccccccc", "cvczzzcccc", "cccccccccc", "cccccccccc"])
    m.caja(-2.6, 13.4, -1.2, 2.6, 16.6, 0.6, HIERRO)
    m.caja(6, 1, -3.4, 7.6, 13, -1.8, ORO, gira=(0, 0, -18))
    return m


@icono
def libro():
    """La guía, abierta."""
    m = Mini(20, 16, 34)
    for q in (-1, 1):
        a, b = sorted((0, 8.6 * q))
        g = dict(gira=(0, 0, 14 * q), centro=(0, 0, 0))
        m.caja(a, 0, -6, b, 1, 6, ROJO, **g)
        a, b = sorted((0.2 * q, 7.8 * q))
        hoja = ["cccccccc", "cxxxxxxc", "cccccccc", "cxxxxxcc", "cccccccc", "czzzzzzc", "czzzzzzc", "czzzzzzc", "cccccccc", "cxxxxccc", "cccccccc"] if q < 0 else ["cccccccc", "coooxxxc", "coooxxcc", "coooxxxc", "cccccccc", "cxxxxxxc", "cccccccc", "cxxxxxcc", "cccccccc", "cxxxxxxc", "cccccccc"]
        m.caja(a, 1, -5.4, b, 2.6, 5.4, CREMA, arriba=hoja, **g)
    m.caja(2.4, 2.2, -7.4, 4, 3.6, -5.2, ORO, gira=(0, 0, 14), centro=(0, 0, 0))
    return m


@icono
def perfil():
    """Una mochila de viaje."""
    m = Mini(22, 28, 16)
    m.caja(-5.5, 1, -3.4, 5.5, 13, 3.4, (226, 120, 62))
    m.caja(-5.9, 9, -3.9, 5.9, 14, 3.9, (190, 88, 44))
    m.caja(-4.2, 1.4, -5.6, 4.2, 7, -3.4, (240, 146, 82), ["OOOOOOOO", "........", "........", "........", "........"])
    for x in (-3.6, 2.2):
        m.caja(x, 6.4, -4.3, x + 1.4, 10.4, -3.8, MADERA2)
        m.caja(x - 0.2, 7.6, -4.7, x + 1.6, 9.2, -4.2, ORO)
    m.caja(-7.4, 14, -2.2, 7.4, 17.8, 2.2, CELESTE)
    for x in (-4.4, 3.2):
        m.caja(x, 13.8, -2.5, x + 1.2, 18.1, 2.5, MADERA2)
    for q in (-1, 1):
        a, b = sorted((5.5 * q, 7.3 * q))
        m.caja(a, 1.6, -2.2, b, 6.6, 2.2, (190, 88, 44))
    return m


@icono
def coleccion():
    """Un cofre abierto, lleno de premios."""
    m = Mini(23, 28, 20)
    f = ["MMMMMMMMMMMMMM", "MmmmmmoommmmmM", "MmmmmmoommmmmM", "MmmmmmmmmmmmmM", "MmmmmmmmmmmmmM", "MmmmmmmmmmmmmM", "MMMMMMMMMMMMMM"]
    m.caja(-7, 0, -5, 7, 7, 5, MADERA, f)
    m.caja(-6, 7, -4, 6, 7.6, 4, ORO)
    m.caja(-7, 7, 4, 7, 16, 6.4, MADERA2, ["MMMMMMMMMMMMMM"] + ["MxxxxxxxxxxxxM"] * 7 + ["MMMMMMMMMMMMMM"], gira=(-14, 0, 0), centro=(0, 7, 5))
    m.caja(-5.4, 7.4, -3, -1.4, 11.4, 1, CELESTE, gira=(0, 20, 45), liso=True)
    m.caja(0, 7.4, -3, 5, 8.4, 2, NEGRO)
    m.caja(0.8, 8.4, -2.2, 4.2, 12.6, 1.2, NEGRO)
    m.caja(0.7, 8.6, -2.3, 4.3, 9.6, 1.3, ROJO)
    m.caja(-1.6, 7.2, -4.4, 1, 9, -2.4, (255, 226, 110), gira=(0, 0, 20))
    return m


@icono
def busca():
    """El cartel clavado en la madera."""
    m = Mini(20, 20, 8)
    m.caja(-7.4, 0, 0, 7.4, 17, 1.6, MADERA2, ["MMMMMMMMMMMMMMM", "mmmmmmmmmmmmmmm", "mmmmmmmmmmmmmmm", "mmmmmmmmmmmmmmm"] * 4 + ["MMMMMMMMMMMMMMM"])
    m.caja(-5.5, 1.2, -0.8, 5.5, 15.6, 0, (240, 216, 160), [
        "...........", ".RRRRRRRRR.", ".RRRRRRRRR.", "...........", "...xxxxx...", "..xxxxxxx..", "...nnnnn...", "...nwnwn...", "...nnnnn...", "...xnnnx...", "..xxxxxxx..", "...........", "..oooooooo."[:11], "...........",
    ], gira=(0, 0, 3))
    m.caja(-0.9, 13.6, -2, 0.9, 15.4, -0.8, ROJO)
    return m


@icono
def progresos():
    """Una cima con su bandera."""
    m = Mini(23, 28, 18)
    for i, (w, h) in enumerate(((9, 3), (7.4, 6), (5.8, 9), (4, 12), (2.4, 14.4))):
        m.caja(-w, h - 3, -w * 0.8, w, h, w * 0.8, (VERDE, PIEDRA2, PIEDRA, BLANCO, BLANCO)[i])
    m.caja(-0.4, 14, -0.4, 0.5, 22, 0.4, MADERA2)
    m.caja(0.5, 17.6, -0.3, 6.4, 21.8, 0.3, ROJO, ["rrrrrr", "rrrrr" + "r", "rrrrrr", "RRRRRR"])
    for i in range(4):
        m.caja(-6 + i * 1.7, 3 + i * 3 - 0.2, -8 + i * 1.5, -4.6 + i * 1.7, 3.5 + i * 3, -6 + i * 1.5, ORO)
    return m


@icono
def vecinos():
    m = Mini(24, 14, 10)
    m.persona(-8, 3, PIEL2, (240, 240, 244), VERDE, "corto", 0.6)
    m.persona(8, 3, PIEL3, (40, 32, 34), ORO, "largo", 0.6)
    m.persona(0, -4, PIEL, (150, 70, 40), MORADO, "corto")
    return m


@icono
def titulos():
    """Una placa de honor con cintas."""
    m = Mini(20, 22, 10)
    for x, g in ((-4.6, 10), (1.6, -10)):
        m.caja(x, 0, 0, x + 3, 8, 0.8, ROJO, gira=(0, 0, g))
    for a in (0, 30, 60):
        m.caja(-5, 5.4, -1, 5, 15.4, 1, ORO2 if a == 30 else ORO, gira=(0, 0, a))
    m.caja(-3.4, 7, -1.8, 3.4, 13.8, -1, (255, 226, 120))
    for w, h in ((3, 0.9), (0.9, 3), (1.9, 1.9)):
        m.caja(-w, 10.4 - h, -2.4, w, 10.4 + h, -1.8, BLANCO, liso=True)
    return m


@icono
def gorros():
    m = Mini(20, 28, 18)
    m.caja(-7.5, 0, -6, 7.5, 1.6, 6, NEGRO)
    m.caja(-5, 1.6, -4.4, 5, 12, 4.4, (52, 56, 76))
    m.caja(-5.2, 1.6, -4.6, 5.2, 4.4, 4.6, ROJO)
    m.caja(2.6, 3, -5.2, 5, 11, -4.5, CELESTE, gira=(0, 0, 14))
    m.caja(1.8, 2, -5.4, 4, 4.2, -4.6, ORO)
    return m


@icono
def auras():
    """Un anillo de luces alrededor de una estrella."""
    m = Mini(20, 0, 24)
    for w, h in ((5.4, 1.4), (1.4, 5.4), (3.2, 3.2)):
        m.caja(-w, 7 - h, -1, w, 7 + h, 1, (255, 236, 140), liso=True)
    m.caja(-1.3, 5.7, -1.8, 1.3, 8.3, -1, BLANCO, liso=True)
    for i in range(14):
        a = i / 14 * math.tau
        x, z, r = 9 * math.cos(a), 6.5 * math.sin(a), (1.3, 0.85)[i % 2]
        y = 5.4 + 1.6 * math.sin(a * 2)
        m.caja(x - r, y - r, z - r, x + r, y + r, z + r, (CELESTE, (206, 146, 255), ROSA)[i % 3], gira=(0, 30, 0), liso=True)
    return m


@icono
def entradas():
    """El arco de una entrada, con su verja."""
    m = Mini(22, 28, 16)
    m.caja(-9, 0, -3, 9, 1.2, 3, VERDE)
    for x in (-8, 5.4):
        m.caja(x, 1.2, -1.4, x + 2.6, 12, 1.4, (214, 104, 82))
        m.caja(x - 0.4, 12, -1.8, x + 3, 13.2, 1.8, CREMA)
    m.caja(-8.4, 13.2, -1.2, 8.4, 15.2, 1.2, MADERA2)
    m.caja(-6, 15.2, -1, 6, 16.8, 1, VERDE2)
    for x in (-4.4, -2, 1.2, 3.4):
        m.caja(x, 1.6, -0.5, x + 1, 8, 0.5, HIERRO)
    for y in (2.6, 6.2):
        m.caja(-5.4, y, -0.4, 5.4, y + 0.9, 0.4, HIERRO)
    m.caja(-1, 13.2, -2, 1, 15.4, -1.2, (255, 226, 130), liso=True)
    return m


@icono
def estatuas():
    """Una estatua dorada sobre su pedestal."""
    m = Mini(23, 28, 14)
    m.caja(-6, 0, -5, 6, 2, 5, PIEDRA2)
    m.caja(-4.6, 2, -3.8, 4.6, 6, 3.8, PIEDRA)
    m.caja(-2, 3, -4.2, 2, 5, -3.8, ORO2)
    m.caja(-2.4, 6, -1.4, -0.2, 11, 1.4, ORO)
    m.caja(0.2, 6, -1.4, 2.4, 11, 1.4, ORO)
    m.caja(-2.6, 11, -1.6, 2.6, 16, 1.6, ORO)
    m.caja(-2.4, 16, -2.4, 2.4, 20.6, 2.4, ORO, ["yyyyy", "ooooo", "oOoOo", "ooooo", "oOOOo"])
    m.caja(2.6, 14.4, -1, 4.2, 21, 1, ORO, gira=(0, 0, 18), centro=(2.6, 15, 0))
    m.caja(-4.2, 10.6, -1, -2.6, 16, 1, ORO)
    return m


@icono
def baul():
    m = Mini(20, 28, 18)
    l2 = (104, 62, 170)
    m.caja(-7, 0, -5.4, 7, 8, 5.4, MORADO, ["O............O"] * 7 + ["OOOOOOOOOOOOOO"])
    m.caja(-7.2, 8, -5.6, 7.2, 12.6, 5.6, l2, ["OOOOOOOOOOOOOO", "O............O", "O............O", "OOOOOOOOOOOOOO"])
    m.caja(-1.6, 6, -6.6, 1.6, 10, -5.4, ORO, ["oooo", "onno", "onno", "oooo"])
    return m


@icono
def musica():
    """El tocadiscos, con un disco puesto y dos notas en el aire."""
    m = Mini(22, 30, 24)
    lado = ["MMMMMMMMMMMM", "MmmmmmmmmmmM", "MmxxmmmmxxmM", "MmmxxmmxxmmM", "MmmmxxxxmmmM", "MmmmxxxxmmmM", "MmmxxmmxxmmM", "MmxxmmmmxxmM", "MmmmmmmmmmmM", "MMMMMMMMMMMM"]
    m.caja(-6, 0, -6, 6, 10, 6, MADERA, lado, lado, ["MMMMMMMMMMMM", "MmmmmmmmmmmM"] + ["MmmmmmmmmmmM"] * 2 + ["MmnnnnnnnnmM"] * 2 + ["MmmmmmmmmmmM"] * 5 + ["MMMMMMMMMMMM"])
    for w, y in ((3, 10.01), (4, 10.6), (4.6, 11.4)):
        m.caja(-w, y, -1, w, 15, -0.2, NEGRO)
    m.caja(-3, 15, -1, 3, 16.2, -0.2, NEGRO)
    m.caja(-1.8, 10.4, -1.3, 1.8, 13.8, -1, ROJO, ["rrrr", "rwwr", "rwwr", "rrrr"], liso=True)
    for x, y, color in ((-9.5, 14, CELESTE), (6.4, 15.4, ORO)):
        m.caja(x, y, -2, x + 2.2, y + 1.8, -0.6, color, liso=True)
        m.caja(x + 1.5, y + 1.8, -2, x + 2.2, y + 6, -0.6, color, liso=True)
        m.caja(x + 2.2, y + 4.6, -2, x + 4, y + 6, -0.6, color, liso=True)
    return m


@icono
def gestos():
    """Alguien que saluda con el brazo en alto."""
    m = Mini(24, 20, 10)
    m.persona(0, 0, PIEL, (96, 62, 40), MORADO, "corto", 4)
    m.caja(-3.6, 0, -2.2, 3.6, 4, 2.2, AZUL)
    m.caja(-7, 4.4, -1.8, -4.4, 9, 1.8, MORADO)
    m.caja(-7, 2.6, -1.8, -4.4, 4.4, 1.8, PIEL)
    m.caja(4.6, 7.4, -1.8, 7.4, 13, 1.8, MORADO, gira=(0, 0, -16))
    m.caja(6.2, 12.6, -1.8, 9, 17, 1.8, PIEL, gira=(0, 0, -16))
    for x, y, g in ((10.4, 17, -30), (11, 13, 0), (6, 19, -65)):
        m.caja(x, y, -0.5, x + 2.2, y + 0.9, 0.5, ORO, gira=(0, 0, -g), liso=True)
    return m


@icono
def novedades():
    """Un megáfono que anuncia algo."""
    m = Mini(24, 34, 14)
    g = dict(gira=(0, 0, 12), centro=(0, 10, 0))
    for i, r in enumerate((2.6, 3.4, 4.3, 5.3, 6.4)):
        m.caja(-4 + i * 2.4, 10 - r, -r, -1.6 + i * 2.4, 10 + r, r, ROJO if i % 2 else BLANCO, **g)
    m.caja(8, 2.8, -7.2, 9.6, 17.2, 7.2, ORO, **g)
    m.caja(-7.4, 7.2, -2.8, -4, 12.8, 2.8, ORO2, **g)
    m.caja(-3, 1.6, -1.2, -0.4, 8, 1.2, MADERA2, **g)
    for y, giro_ in ((18.6, 38), (11.6, 12), (4.6, -14)):
        m.caja(11.6, y, -0.8, 15.6, y + 1.6, 0.8, ORO, gira=(0, 0, giro_), liso=True)
    return m


@icono
def descubre():
    """Un trozo de ciudad con la marca de destino clavada."""
    m = Mini(23, 32, 24)
    m.caja(-8, 0, -8, 8, 2, 8, VERDE)
    m.caja(-8, 2, -2, 8, 2.4, 1.4, CREMA)
    m.caja(-3.4, 2, -8, 0, 2.5, 8, CREMA)
    m.caja(-7.4, 2, 2.6, -4, 7, 6.6, PIEDRA)
    m.caja(-7.8, 7, 2.2, -3.6, 8.4, 7, CELESTE)
    m.caja(-7, 2, -7, -4.6, 5, -4.4, VERDE2)
    m.caja(3, 2, -0.8, 4.4, 8, 0.6, ROJO2)
    for r, y0, y1 in ((1.7, 7, 9), (3, 9, 11), (4, 11, 17), (3, 17, 18.6)):
        m.caja(3.7 - r, y0, -0.1 - r, 3.7 + r, y1, -0.1 + r, ROJO)
    m.caja(2, 12.2, -4.5, 5.4, 15.8, -4.1, BLANCO, liso=True)
    return m


@icono
def tumba():
    """Una lápida con flores."""
    m = Mini(21, 28, 16)
    m.caja(-8, 0, -6, 8, 2, 5, VERDE)
    m.caja(-6, 2, -1.6, 6, 12, 1.6, PIEDRA)
    m.caja(-4.6, 12, -1.6, 4.6, 14.4, 1.6, PIEDRA)
    m.caja(-2.8, 14.4, -1.6, 2.8, 16, 1.6, PIEDRA)
    m.caja(-0.8, 6.4, -2.1, 0.8, 13, -1.6, PIEDRA2)
    m.caja(-2.8, 9.6, -2.1, 2.8, 11.2, -1.6, PIEDRA2)
    for x, c in ((-5.4, ROJO), (4.6, ORO)):
        m.caja(x - 0.3, 2, -4, x + 0.3, 4.4, -3.4, VERDE)
        m.caja(x - 1.2, 4.2, -4.9, x + 1.2, 6.2, -2.7, c)
    return m


@icono
def poste():
    """El de la plaza, con su bloque de cielo."""
    m = Mini(28, 14, 14)
    m.f.modelo("poste/plaza", np.array((-8.0, 4.0, -8)))
    m.f.modelo("poste/cielo_centro", np.array((-8.0, 20.0, -8)))
    m.f.modelo("poste/marco", np.array((-8.0, 20.0, -8)))
    return m


@icono
def actualizar():
    """Una caja abierta y una flecha que entra en ella."""
    m = Mini(26, 26, 14)
    m.caja(-6, 0, -6, 6, 7, 6, MADERA2)
    m.caja(-6.4, 7, -6.4, 6.4, 8.4, 6.4, ORO)
    m.caja(-1.2, 3, -6.5, 1.2, 8.6, -6, ORO)
    m.caja(-1.8, 14, -1.8, 1.8, 21, 1.8, VERDE)
    for i in range(3):
        m.caja(-5 + 1.7 * i, 12.6 - 1.6 * i, -1.8, 5 - 1.7 * i, 14.2 - 1.6 * i, 1.8, VERDE)
    return m


@icono
def mercado():
    """Un puesto con su toldo de rayas y la fruta delante."""
    m = Mini(24, 26, 16)
    m.caja(-8, 0, -4, 8, 6, 4, MADERA, ["MMMMMMMMMMMMMMMM", "mmmmmmmmmmmmmmmm", "MmmmMmmmmMmmmmMm", "mmmmmmmmmmmmmmmm", "MMMMMMMMMMMMMMMM"])
    m.caja(-8.4, 6, -4.6, 8.4, 7, 4.4, MADERA2)
    for x, c in ((-6.4, ROJO), (-3, ORO), (0.4, VERDE), (3.8, (250, 150, 60))):
        m.caja(x, 7, -3.6, x + 2.6, 9.2, -0.6, c)
    for x in (-8, 7):
        m.caja(x, 6, 2.6, x + 1, 15, 3.6, MADERA2)
    for i in range(8):
        c = VERDE if i % 2 == 0 else BLANCO
        m.caja(-9 + i * 2.25, 15, -3.4, -6.75 + i * 2.25, 16.6, 4.4, c)
        m.caja(-9 + i * 2.25, 13.4, -5.6, -6.75 + i * 2.25, 15.4, -3.4, c)
        m.caja(-9 + i * 2.25, 11.8, -6.2, -6.75 + i * 2.25, 13.6, -5.4, c)
    return m


@icono
def armeria():
    """Una espada delante de un escudo redondo."""
    m = Mini(22, 24, 10)
    for w, y0, y1 in ((3.4, 1, 15), (5.6, 2.4, 13.6), (7, 4.6, 11.4)):
        m.caja(-w, y0, 0, w, y1, 1.6, ROJO)
    for w, y0, y1 in ((2.6, 2, 14), (4.6, 3.4, 12.6), (5.8, 5.4, 10.6)):
        m.caja(-w, y0, -0.7, w, y1, 0, ROJO2)
    m.caja(-1.8, 6.2, -1.6, 1.8, 9.8, -0.7, ORO)
    g = dict(gira=(0, 0, -42), centro=(0, 8, -3))
    m.caja(-1.3, 6, -3.6, 1.3, 19, -2.4, HIERRO, **g)
    m.caja(-0.4, 6, -3.9, 0.4, 18, -3.6, BLANCO, **g)
    m.caja(-0.7, 19, -3.5, 0.7, 20.4, -2.5, HIERRO, **g)
    m.caja(-3.6, 4.4, -4, 3.6, 6, -2, ORO, **g)
    m.caja(-0.9, -0.6, -3.7, 0.9, 4.4, -2.3, MADERA2, **g)
    m.caja(-1.4, -2.2, -4, 1.4, -0.6, -2, ORO, **g)
    return m


@icono
def cama():
    """La casa guardada: la cama a la que se vuelve."""
    m = Mini(23, 34, 24)
    for x in (-6, 4.4):
        for z in (-9, 7.4):
            m.caja(x, 0, z, x + 1.6, 3, z + 1.6, MADERA2)
    m.caja(-6, 2.4, -9, 6, 4.4, 9, MADERA)
    m.caja(-6, 4.4, -9, 6, 7, 3.4, ROJO)
    m.caja(-6.2, 4, -9.2, 6.2, 7.2, 1.4, ROJO)
    m.caja(-6.2, 4.2, 1.4, 6.2, 7.3, 3.4, BLANCO)
    m.caja(-6, 4.4, 3.4, 6, 6.4, 9, (226, 232, 242))
    m.caja(-4.6, 6.2, 4, 4.6, 8.4, 8.2, BLANCO)
    m.caja(-6.4, 2, 9, 6.4, 11.6, 10.4, MADERA2)
    return m


@icono
def salvaje():
    """Un trozo de bosque con su montaña y una tienda."""
    m = Mini(25, 30, 20)
    m.caja(-9, 0, -8, 9, 2, 8, VERDE)
    for w, y0, y1, c in ((5.4, 2, 6, PIEDRA2), (4, 6, 10, PIEDRA), (2.6, 10, 13.4, PIEDRA), (1.6, 13.4, 16, BLANCO)):
        m.caja(3 - w, y0, 3 - w * 0.7, 3 + w, y1, 3 + w * 0.7, c)
    for x, z, k in ((-5.6, 1.6, 1.15), (-6.4, -4.8, 0.8)):
        m.caja(x - 0.7 * k, 2, z - 0.7 * k, x + 0.7 * k, 5 * k + 1, z + 0.7 * k, MADERA2)
        for w, y0, y1 in ((3, 4, 7), (2.3, 7, 9.6), (1.3, 9.6, 12)):
            m.caja(x - w * k, 1 + y0 * k, z - w * k, x + w * k, 1 + y1 * k, z + w * k, VERDE2 if w != 2.3 else (84, 164, 72))
    for i in range(5):
        m.caja(1.2 + i * 0.75, 2 + i * 1.05, -6.6, 8.2 - i * 0.75, 3.05 + i * 1.05, -2.2, ORO if i % 2 else (246, 184, 70))
    m.caja(3.9, 2, -6.9, 5.5, 4.8, -6.5, NEGRO)
    return m


@icono
def campana():
    """Los avisos que han llegado."""
    m = Mini(20, 26, 12)
    g = dict(gira=(0, 0, 14), centro=(0, 16, 0))
    m.caja(-1.9, -0.6, -1.9, 1.9, 3, 1.9, (150, 92, 30), **g)
    for w, y0, y1 in ((7.4, 2.4, 4.2), (5.6, 4.2, 6), (4.6, 6, 12.6), (3.8, 12.6, 14.2), (2.4, 14.2, 15.4)):
        m.caja(-w, y0, -w, w, y1, w, ORO if w != 5.6 else ORO2, **g)
    m.caja(-1.1, 15.4, -1.1, 1.1, 18, 1.1, ORO2, **g)
    return m


@icono
def ajustes():
    """Una rueda dentada."""
    m = Mini(21, 24, 10)
    for g in (0, 45, 90, 135):
        m.caja(-1.8, -1, -1.6, 1.8, 17, 1.6, PIEDRA, gira=(0, 0, g), centro=(0, 8, 0))
    for g in (0, 22.5, 45, 67.5):
        m.caja(-6, 5.4, -2, 6, 10.6, 2, HIERRO, gira=(0, 0, g), centro=(0, 8, 0))
        m.caja(-6, 5.4, -2, 6, 10.6, 2, HIERRO, gira=(0, 0, g + 90), centro=(0, 8, 0))
    for g in (0, 45):
        m.caja(-2.8, 5.2, -2.6, 2.8, 10.8, -2, AZUL, gira=(0, 0, g), centro=(0, 8, 0))
    return m


@icono
def regalo():
    """El de Ivy de cada día."""
    m = Mini(20, 28, 20)
    m.caja(-6, 0, -6, 6, 8.4, 6, MORADO)
    m.caja(-6.7, 8.4, -6.7, 6.7, 11.4, 6.7, (176, 122, 240))
    m.caja(-1.4, 0, -6.4, 1.4, 11.6, 6.4, ORO)
    m.caja(-6.4, 0, -1.4, 6.4, 8.4, 1.4, ORO)
    m.caja(-1.4, 8.4, -7, 1.4, 11.9, 7, ORO)
    m.caja(-7, 8.4, -1.4, 7, 11.9, 1.4, ORO)
    for q in (-1, 1):
        a, b = sorted((0.6 * q, 5 * q))
        m.caja(a, 11.9, -1.3, b, 15, 1.3, ORO, gira=(0, 0, 24 * q))
    m.caja(-1.3, 11.8, -1.7, 1.3, 14, 1.7, ORO2)
    return m


# --- Uno por cada juego, con la clave de Partida.Tipo: solo se usan en las tarjetas (cliente/Tarjetas.java) ---


@icono
def taller():
    """Un martillo apoyado en un yunque."""
    m = Mini(22, 28, 16)
    H1, H2 = (112, 120, 138), (84, 92, 110)
    m.caja(-5.4, 0, -4, 5.4, 2, 4, H2)
    m.caja(-3.8, 2, -3, 3.8, 3.4, 3, H1)
    m.caja(-2.4, 3.4, -2.2, 2.4, 6.4, 2.2, H2)
    m.caja(-6, 6.4, -3.4, 6, 10.4, 3.4, H1)
    m.caja(-9.4, 7.6, -2.2, -6, 10.4, 2.2, H1)
    m.caja(6, 8.4, -2.8, 8, 10.4, 2.8, H1)
    m.caja(-6, 10.4, -3.4, 6, 10.8, 3.4, HIERRO)
    m.caja(-3, 10.8, -1.6, 2.4, 11.5, 0.6, (255, 150, 60), liso=True)
    g = dict(gira=(0, 0, 38), centro=(0, 11, -2))
    m.caja(-0.9, 13.6, -2.9, 0.9, 25, -1.1, MADERA, **g)
    m.caja(-1.2, 21, -3.2, 1.2, 25.4, -0.8, ROJO2, **g)
    m.caja(-4, 10.6, -4, 4, 14.4, 0, HIERRO, **g)
    m.caja(-4.5, 10.3, -4.3, -2.7, 14.7, 0.3, ORO, **g)
    m.caja(2.7, 10.3, -4.3, 4.5, 14.7, 0.3, ORO, **g)
    return m


@icono
def paquetes():
    """Una caja de cartón precintada, con su etiqueta, y otra más pequeña encima."""
    m = Mini(22, 30, 20)
    carton, claro, cinta = (196, 146, 92), (214, 166, 110), (240, 214, 160)
    m.caja(-7.4, 0, -6, 7.4, 10, 6, carton)
    m.caja(-7.5, 6.8, -6.1, 7.5, 10.1, 6.1, claro)
    m.caja(-1.5, 6, -6.4, 1.5, 10.4, 6.4, cinta, liso=True)
    m.caja(2.6, 1.4, -6.4, 6.4, 5, -6, BLANCO, ["wwwww", "wnnnw", "wwwww", "wnnww"], liso=True)
    m.caja(-4.6, 10.2, -3.6, 3, 16.4, 3.4, claro)
    m.caja(-4.7, 12.4, -3.8, 3.1, 13.8, 3.6, ROJO, liso=True)
    m.caja(-1.6, 10.2, -3.8, 0, 16.6, 3.6, ROJO, liso=True)
    return m


@icono
def recetas():
    """Una mesa de trabajo con la cuadrícula arriba y un martillo apoyado."""
    m = Mini(24, 28, 30)
    lado = ["mmmmmmmmmmmm", "mMMMMMMMMMMm", "mMhhMMMMnMMm", "mMhhhMMnMnMm", "mMMbMMMMnMMm", "mMMbMMMMbMMm", "mMMbMMMMbMMm", "mMMMMMMMMMMm", "bbbbbbbbbbbb"]
    m.caja(-7, 0, -7, 7, 10, 7, MADERA, lado, lado)
    m.caja(-7.6, 10, -7.6, 7.6, 12, 7.6, (176, 120, 72), arriba=["bbbbbbbbbbb", "bccccccccmb", "bcMMcMMcMMb"[:11], "bcMMcMMcMMb", "bccccccccmb", "bcMMcMMcMMb", "bcMMcMMcMMb", "bccccccccmb", "bcMMcMMcMMb", "bcMMcMMcMMb", "bbbbbbbbbbb"])
    m.caja(-5.4, 12, -5.4, -2, 15.2, -2, (120, 206, 250), liso=True)
    m.caja(1.6, 12, 0.4, 4.8, 15, 3.6, ORO)
    m.caja(4.6, 12.2, -6.6, 6, 13.6, 1.6, MADERA2, gira=(0, 24, 0))
    m.caja(2.6, 12, -7.4, 8, 14.6, -4.8, HIERRO, gira=(0, 24, 0))
    return m


@icono
def juego_calva():
    """La cabeza del fraile, con su cerco de pelo y una pompa de champú."""
    m = Mini(20, 26, 22)
    cara = ["kkkkkkkkkk", "kkkkkkkkkk", "kbbkkkkbbk", "kwnkkkkwnk", "kknkKKknkk", "kskkKKkksk", "kkkkkkkkkk", "kkkRRRRkkk", "kkkkkkkkkk"]
    m.caja(-6, 0, -5.4, 6, 11.4, 5.4, PIEL, cara)
    m.caja(-5, 11.4, -4.4, 5, 13, 4.4, PIEL)
    m.caja(-3.4, 13, -2.8, 3.4, 14, 2.8, (250, 212, 178))
    m.caja(-3.2, 12.6, -4.7, -0.6, 13.3, -2.6, (255, 246, 232), liso=True)
    for q in (-1, 1):
        a, b = sorted((5.8 * q, 7.4 * q))
        m.caja(a, 4.4, -2.6, b, 9.6, 5.6, MADERA2)
    m.caja(-7, 4.4, 5, 7, 9.8, 6.6, MADERA2)
    for x, y, r in ((6.4, 15.4, 2.2), (-6.4, 14, 1.4), (2.4, 17.6, 1)):
        m.caja(x - r, y - r * 0.7, -r, x + r, y + r * 0.7, r, (190, 232, 255), liso=True)
        m.caja(x - r * 0.7, y - r, -r * 0.8, x + r * 0.7, y + r, r * 0.8, (216, 242, 255), liso=True)
    return m


@icono
def juego_menu():
    """Una campana de plata que se levanta de la bandeja y deja ver el limón y una gamba."""
    m = Mini(24, 28, 22)
    m.caja(-10, 0, -8, 10, 1.4, 8, HIERRO)
    m.caja(-8.6, 1.4, -6.6, 8.6, 2, 6.6, BLANCO)
    m.caja(-6.6, 2, -5, -2.6, 5, -1, (255, 222, 70))
    m.caja(-5.6, 2.8, -5.4, -3.6, 4.2, -5, (255, 246, 180), liso=True)
    for i, (x, y) in enumerate(((0.4, 2), (2.6, 2.6), (4.6, 3.8), (5.4, 5.8))):
        m.caja(x, y, -5.4, x + 2.6 - i * 0.2, y + 2.4, -2.6, (255, 128, 92) if i % 2 else (255, 164, 124))
    g = dict(gira=(0, 0, -16), centro=(0, 10, 2))
    m.caja(-9, 8.4, -5.6, 9, 9.8, 7.6, PIEDRA, **g)
    m.caja(-8, 9.8, -4.8, 8, 13.4, 6.8, HIERRO, **g)
    m.caja(-6.6, 13.4, -3.4, 6.6, 16, 5.4, (222, 229, 238), **g)
    m.caja(-4, 16, -1.4, 4, 17.6, 3.4, BLANCO, **g)
    m.caja(-1.3, 17.6, -0.2, 1.3, 20, 2.4, ORO, **g)
    return m


@icono
def juego_patata():
    """La patata con la mecha encendida."""
    m = Mini(20, 28, 18)
    p, o = (222, 164, 82), (182, 122, 54)
    g = dict(gira=(0, 0, 10), centro=(0, 6, 0))
    m.caja(-6.4, 1.4, -4.4, 6.4, 10.6, 4.4, p, **g)
    m.caja(-7.8, 3, -3.2, 7.8, 9, 3.2, p, **g)
    m.caja(-5, 0.2, -3.2, 5, 12, 3.2, p, **g)
    m.caja(-5.2, 2.8, -5.4, 5.2, 9.4, 5.4, p, **g)
    for x, y in ((-3.6, 7.4), (2.6, 8), (0.2, 4), (-2.4, 3.6), (3.6, 4.6)):
        m.caja(x, y, -5.7, x + 1.2, y + 0.8, -5.3, o, liso=True, **g)
    m.caja(-1.8, 11.4, -0.7, -0.4, 14.6, 0.7, NEGRO)
    m.caja(-1.2, 14, -0.7, 1.6, 15.2, 0.7, NEGRO)
    m.caja(0.6, 14, -2.2, 5, 18.4, 2.2, (244, 84, 30), gira=(0, 0, 45), liso=True)
    m.caja(1.3, 14.6, -2.7, 4.3, 17.6, 1.8, (255, 160, 40), gira=(0, 0, 45), liso=True)
    m.caja(2, 15.2, -3.1, 3.8, 17, 1, (255, 240, 150), gira=(0, 0, 45), liso=True)
    for x, y in ((6, 19.4), (-0.6, 19), (6.6, 14)):
        m.caja(x, y, -0.5, x + 1, y + 1, 0.5, ORO, liso=True)
    return m


@icono
def juego_creeper():
    """El Rey Creeper, con la corona."""
    m = Mini(20, 28, 18)
    cara = ["vVvvvvVv", "vvvvvvvv", "vnnvvnnv", "vnnvvnnv", "vvvnnvvv", "vVnnnnvv", "vvnnnnvv", "vvnvvnvV"]
    lado = ["vVvvvVvv", "vvvVvvvv", "Vvvvvvvv", "vvvvVvvv", "vvVvvvvv", "vvvvvvVv", "vVvvvvvv", "vvvvVvvv"]
    m.caja(-6, 0, -6, 6, 12, 6, VERDE, cara, lado, lado)
    m.caja(-6.6, 11.2, -6.6, 6.6, 13.8, 6.6, ORO)
    for x in (-6.6, -1.3, 4):
        for z in (-6.6, 4.4):
            m.caja(x, 13.8, z, x + 2.6, 17.4 if x == -1.3 else 16, z + 2.2, ORO)
    for z in (-6.6, -1.1, 4.4):
        for x in (-6.6, 4.4):
            m.caja(x, 13.8, z, x + 2.2, 16, z + 2.2, ORO2)
    m.caja(-1, 11.9, -7.1, 1, 13.4, -6.6, ROJO, liso=True)
    for x in (-4.6, 3.4):
        m.caja(x, 12, -7, x + 1.2, 13.2, -6.6, CELESTE, liso=True)
    return m


@icono
def juego_esbirros():
    """La capucha del Verdugo, con su hacha detrás."""
    m = Mini(25, 26, 14)
    capa, capa2, filo = (112, 48, 62), (80, 32, 44), (226, 232, 240)
    g = dict(gira=(0, 0, -36), centro=(5, 4, 5))
    m.caja(3, -4, 4, 5, 20, 6, MADERA, **g)
    m.caja(2.6, 11, 3.6, 5.4, 18, 6.4, ORO, **g)
    for q in (-1, 1):
        for a, b, y0, y1, c in ((1, 3.4, 12.4, 16.6, PIEDRA2), (3.4, 5.6, 11, 18, PIEDRA), (5.6, 7, 9.6, 19.4, filo)):
            x0, x1 = sorted((4 + a * q, 4 + b * q))
            m.caja(x0, y0, 4.2, x1, y1, 5.8, c, **g)
    m.caja(3, 20, 4, 5, 22.4, 6, BLANCO, **g)
    LETRA.update({"1": capa, "2": capa2, "3": (255, 70, 50), "4": (255, 190, 120)})
    cara = ["1111111111", "2221111222", "1222112221", "1n34n1n43n", "1nnnn1nnnn", "1112112111", "1wnwnwnwn1", "1wwwwwwww1", "1111111111", "2111oo1112"]
    m.caja(-6.4, 0, -5.4, 5.6, 11.4, 5, capa, cara)
    m.caja(-7, 0, -5.8, 6.2, 1.6, 5.6, HIERRO)
    m.caja(-1.6, -0.6, -6.6, 0.8, 1.8, -5.6, ORO, liso=True)
    for i in range(20):  # la punta, en capas finas para que no parezca una escalera
        r = 6 * (1 - i / 21) ** 0.85
        m.caja(-0.4 - r, 11.4 + i * 0.55, -0.2 - r * 0.88 + i * 0.08, -0.4 + r, 11.95 + i * 0.55, -0.2 + r * 0.88 + i * 0.08, capa, liso=True)
    return m


@icono
def juego_guardia():
    """Una torre de la fortaleza, con su bandera y el rastrillo echado; delante, el escudo de quien hace la guardia."""
    m = Mini(25, 28, 16)
    LETRA.update({"5": (150, 158, 172), "6": (126, 134, 150), "7": (88, 96, 112)})
    muro = ["55565555556555", "56555565555565", "555n5555655n55", "555n5555555n65", "655n5655555n55", "555n5555565n55", "55555777755555", "55567nnnn75555", "5557nhnnhn7565", "5657nhnnhn7555", "5557hhhhhh7555", "5557nhnnhn7655", "5557nhnnhn7555", "6557hhhhhh7555"]
    lado = ["55565555555655", "56555556555555", "555555n5555565", "555555n5555555", "655555n5556555", "555555n5555555", "55565555555565", "55555555655555", "56555555555555", "55555655555655", "55555555555555", "56555555655555", "55555565555555", "55655555555565"]
    m.caja(-7, 0, -6, 7, 14, 8, PIEDRA2, muro, lado)
    m.caja(-8.4, 14, -7.4, 8.4, 16.4, 9.4, (138, 146, 162))
    for x in (-8.4, -1.7, 5):
        for z in (-7.4, -0.7, 6):
            if (x, z) != (-1.7, -0.7):
                m.caja(x, 16.4, z, x + 3.4, 19.4, z + 3.4, (150, 158, 172))
    m.caja(-0.7, 16.4, 0.4, 0.7, 27.4, 1.8, MADERA)
    m.caja(0.7, 20.4, 0.7, 10.4, 26.8, 1.5, ROJO, ["rrrrrrrrrr", "rrrryyrrrr", "rrryooyrrr", "rrryooyrrr", "rrrryyrrrr", "rrrrrrrrrr"])
    g = dict(gira=(0, 0, -8), centro=(6, 4, -9))
    for borde, z, color in ((0, -8.4, HIERRO), (1.3, -10, AZUL)):
        for w, y0, y1 in ((6, 4.4, 12), (5, 2.2, 4.4), (3.5, 0.2, 2.2), (1.8, -1.4, 0.2)):
            m.caja(6 - w + borde, y0 + borde * 0.7, z - 1.6 + borde / 2, 6 + w - borde, y1 - (borde if y1 == 12 else -borde * 0.7), z, color, liso=borde > 0, **g)
    m.caja(5, 1.6, -11.4, 7, 10, -10.8, ORO, liso=True, **g)
    m.caja(2.8, 5.4, -11.4, 9.2, 7.4, -10.8, ORO, liso=True, **g)
    return m


@icono
def juego_contrarreloj():
    """Un cronómetro de oro en marcha, con una bandera de meta detrás."""
    m = Mini(25, 26, 14)
    LETRA.update({"1": (38, 176, 178), "2": (24, 138, 146), "3": (30, 52, 92)})
    g = dict(gira=(0, 0, -18), centro=(6, 8, 4))
    m.caja(5.4, -2, 3.4, 6.8, 25, 4.8, MADERA, **g)
    m.caja(5, 24.6, 3, 7.2, 26.4, 5.2, ORO, **g)
    m.caja(6.8, 14, 3.8, 16.6, 24, 4.5, BLANCO, ["wwnnwwnnww", "wwnnwwnnww", "nnwwnnwwnn", "nnwwnnwwnn", "wwnnwwnnww", "wwnnwwnnww", "nnwwnnwwnn", "nnwwnnwwnn", "wwnnwwnnww", "wwnnwwnnww"], liso=True, **g)
    lado, medio = 20, 9.5
    filas = []
    for f in range(lado):
        fila = ""
        for c in range(lado):
            x, y = c - medio, medio - f
            r, a = math.hypot(x, y), math.degrees(math.atan2(x, y)) % 360
            marca = min(a % 90, 90 - a % 90) * r * math.pi / 180 < 0.75
            fila += "." if r > 9.9 else "O" if r > 8.9 else "o" if r > 7.5 else "3" if r > 5.8 and marca else "c" if r > 5.8 else "1" if a < 130 else "w"
        filas.append(fila)
    for f, fila in enumerate(reversed(filas)):
        k, fin = len(fila) - len(fila.lstrip(".")), len(fila.rstrip("."))
        m.caja(k * 0.9 - 11, f * 0.9 - 0.5, -3.4, fin * 0.9 - 11, (f + 1) * 0.9 - 0.5, 0.4, ORO2, [fila[k:fin]], liso=True)
    c = (-2, 8.5, -4)
    m.caja(-2.6, 7.6, -4.2, -1.4, 14.2, -3.4, ROJO, gira=(0, 0, -130), centro=c, liso=True)
    m.caja(-3.3, 7.2, -4.6, -0.7, 9.8, -3.4, ORO, liso=True)
    m.caja(-3.4, 17.2, -2.8, -0.6, 19.6, -0.2, ORO2)
    m.caja(-4.6, 19.6, -3.6, 0.6, 22, 0.6, ORO)
    for q in (-1, 1):
        m.caja(-3.2, 17, -2.6, -0.8, 21, -0.4, HIERRO, gira=(0, 0, 40 * q), centro=c)
    for k in "123":
        LETRA.pop(k)
    return m


@icono
def juego_dice():
    """El micrófono del presentador, sobre los cuatro colores del plató."""
    m = Mini(23, 30, 24)
    for x, z, c in ((-8, -8, ROJO), (0.3, -8, AZUL), (-8, 0.3, (255, 214, 60)), (0.3, 0.3, VERDE)):
        m.caja(x, 0, z, x + 7.7, 2, z + 7.7, c, liso=True)
    m.caja(-3, 2, -3, 3, 3.2, 3, NEGRO)
    m.caja(-0.9, 3.2, -0.9, 0.9, 9, 0.9, HIERRO)
    m.caja(-2, 8.4, -2, 2, 13, 2, MORADO)
    m.caja(-3, 12.6, -3, 3, 13.8, 3, ORO)
    r = ["hPhPhP", "PhPhPh"] * 3
    m.caja(-3, 13.8, -3, 3, 19.4, 3, PIEDRA, r, r, r)
    m.caja(-3.7, 14.8, -2.2, 3.7, 18.4, 2.2, PIEDRA)
    m.caja(-2.2, 14.8, -3.7, 2.2, 18.4, 3.7, PIEDRA)
    return m


@icono
def juego_brocha():
    """El bote de pintura que rebosa y la brocha."""
    m = Mini(23, 28, 22)
    n = (255, 146, 40)
    m.caja(-8, 0, -5, 3, 10, 6, HIERRO, ["hhhhhhhhhhh"] * 3 + ["wwwwwwwwwww"] * 4 + ["hhhhhhhhhhh"] * 3)
    m.caja(-8.6, 9.6, -5.6, 3.6, 11, 6.6, PIEDRA)
    m.caja(-7.4, 11, -4.4, 2.4, 11.5, 5.4, n, liso=True)
    for x, y in ((-6.4, 4), (-3.8, 6.6), (-1.4, 2.6)):
        m.caja(x, y, -6, x + 2, 11, -5, n, liso=True)
    g = dict(gira=(0, 0, 24), centro=(7, 8, -4))
    m.caja(4.4, 0, -5.4, 9.6, 3, -2.6, n, liso=True, **g)
    m.caja(4.4, 3, -5.4, 9.6, 6, -2.6, CREMA, **g)
    m.caja(4, 6, -5.8, 10, 8.4, -2.2, ORO, **g)
    m.caja(5, 8.4, -5, 9, 10, -3, ROJO, **g)
    m.caja(6, 10, -4.8, 8, 18, -3.2, ROJO, **g)
    return m


def senal():
    """La de las ventanas del modpack, con su resplandor aparte, y la que va como letra en las demás (generar_recursos.py y generar_menus_bedrock.py)."""
    im = alerta().revelar(512)
    im = im.crop(im.getbbox())
    grande = Image.new("RGBA", (max(im.size),) * 2)
    grande.alpha_composite(im, ((grande.width - im.width) // 2, (grande.height - im.height) // 2))
    ventana = RES / "textures/gui/ventana"
    grande.quantize(255, Image.Quantize.FASTOCTREE).save(ventana / "alerta.png", optimize=True)
    y, x = np.mgrid[-1:1:256j, -1:1:256j]
    halo = np.full((256, 256, 4), (232, 60, 60, 0), float)
    halo[..., 3] = 150 * np.clip(1 - np.hypot(x, y * 1.25), 0, 1) ** 1.6
    Image.fromarray(halo.round().astype("uint8")).save(ventana / "alerta_halo.png", optimize=True)
    im.resize((round(im.width * 224 / im.height), 224), Image.Resampling.LANCZOS).quantize(255, Image.Quantize.FASTOCTREE).save(RES / "textures/font/alerta.png", optimize=True)


@icono
def bazar():
    """Una lámpara maravillosa sobre una tarima, con su humo."""
    m = Mini(24, 24, 10)
    m.caja(-9, 0, -5, 9, 1.4, 5, MORADO)
    m.caja(-9.4, 1.4, -5.4, 9.4, 2.2, 5.4, ORO)
    m.caja(-2.6, 2.2, -2, 2.6, 3.4, 2, ORO)
    m.caja(-1.4, 3.4, -1.2, 1.4, 4.6, 1.2, ORO)
    for w, y0, y1 in ((3.4, 4.6, 5.6), (5, 5.6, 8.2), (3.8, 8.2, 9.2)):
        m.caja(-w, y0, -w * 0.6, w, y1, w * 0.6, ORO)
    m.caja(-1.6, 9.2, -1, 1.6, 10.4, 1, ORO)
    m.caja(-0.6, 10.4, -0.5, 0.6, 11.8, 0.5, ROSA)
    m.caja(4.6, 6.8, -1.1, 7.4, 8.4, 1.1, ORO)
    m.caja(6.8, 8, -0.9, 9, 9.6, 0.9, ORO)
    for x0, y0, x1, y1 in ((-7.8, 7.4, -4.6, 8.4), (-8.2, 4.8, -7, 8.4), (-7.8, 4.6, -4.4, 5.6)):
        m.caja(x0, y0, -0.6, x1, y1, 0.6, ORO)
    m.caja(-1, 6, -3.3, 1, 7.6, -2.9, ROSA)
    for x, y, w in ((8, 10.6, 1), (6.8, 12.6, 1.5), (8, 15.2, 2), (6, 18.2, 2.6)):
        m.caja(x - w, y, -w * 0.6, x + w, y + w * 1.2, w * 0.6, (124, 204, 246))
    return m


@icono
def arsenal():
    """Dos espadas cruzadas sobre un engranaje, con una chispa."""
    m = Mini(25, 25, 10)
    CELESTE, ACERO2 = (92, 206, 228), (96, 112, 140)
    for k in range(4):
        m.caja(-1.7, -1, 0, 1.7, 17, 1.6, ACERO2, gira=(0, 0, 45 * k), centro=(0, 8, 0))
    for w, y0, y1 in ((3.6, 1.4, 14.6), (5.6, 3, 13), (6.6, 4.8, 11.2)):
        m.caja(-w, y0, -0.8, w, y1, 0, ACERO2)
    m.caja(-2.4, 5.6, -1.4, 2.4, 10.4, -0.8, ORO)
    for a, z, hoja in ((-42, -3.4, HIERRO), (42, -5.6, CELESTE)):
        g = dict(gira=(0, 0, a), centro=(0, 8, z))
        m.caja(-1.2, 5, z - 0.6, 1.2, 19.6, z + 0.6, hoja, **g)
        m.caja(-0.4, 5, z - 0.9, 0.4, 18.6, z - 0.6, BLANCO, **g)
        m.caja(-0.6, 19.6, z - 0.5, 0.6, 21, z + 0.5, hoja, **g)
        m.caja(-3.4, 3.4, z - 1, 3.4, 5, z + 1, ORO, **g)
        m.caja(-0.9, -1.2, z - 0.7, 0.9, 3.4, z + 0.7, MADERA2, **g)
        m.caja(-1.3, -2.6, z - 1, 1.3, -1.2, z + 1, ORO, **g)
    return m


@icono
def sastreria():
    """Una mochila junto a un carrete de hilo con su aguja."""
    m = Mini(23, 26, 14)
    HOJA, HOJA2 = (92, 158, 92), (62, 116, 70)
    m.caja(-8, 0, -2.4, 3, 12, 3.6, HOJA)
    m.caja(-7.2, 12, -1.8, 2.2, 13.4, 3, HOJA2)
    m.caja(-8.3, 7.6, -3, 3.3, 12.4, 0, HOJA2)
    m.caja(-6.4, 1.2, -4.2, 1.4, 6.4, -2.4, HOJA2)
    for x in (-6, -0.6):
        m.caja(x, 5.4, -3.5, x + 1.6, 11, -2.9, MADERA2)
        m.caja(x, 7, -3.9, x + 1.6, 8.6, -3.4, ORO)
    m.caja(-4.2, 13.4, 0, -3.2, 15.4, 1.2, MADERA2)
    m.caja(-1.8, 13.4, 0, -0.8, 15.4, 1.2, MADERA2)
    m.caja(-4.2, 14.8, 0, -0.8, 15.8, 1.2, MADERA2)
    m.caja(3.4, 0, -6.4, 9.4, 1.4, -0.4, MADERA)
    m.caja(4.2, 1.4, -5.6, 8.6, 7.2, -1.2, MORADO, ["llll", "ssss", "llll", "llll", "ssss", "llll"], ["llll", "ssss", "llll", "llll", "ssss", "llll"])
    m.caja(3.4, 7.2, -6.4, 9.4, 8.6, -0.4, MADERA)
    m.caja(9.2, 1, -7.4, 9.9, 14, -6.7, HIERRO, gira=(0, 0, 24), centro=(9.5, 1, -7))
    return m


@icono
def comida():
    """Una pizza, casi de frente."""
    m = Mini(24, 22, 14)
    MASA, QUESO, SALAMI, HOJA = (222, 160, 84), (252, 206, 96), (190, 48, 42), (84, 158, 72)
    g = dict(gira=(-58, 0, 0), centro=(0, 3, 3))
    for w, d in ((10, 4.2), (9, 6.4), (7.4, 8), (5.4, 9.2)):
        m.caja(-w, 2, -d - 2, w, 3.6, d - 2, MASA, **g)
    for w, d in ((8.4, 3.6), (7.4, 5.4), (6, 6.8), (4.2, 7.8)):
        m.caja(-w, 3.5, -d - 2, w, 4.2, d - 2, QUESO, **g)
    for x, z in ((-4.4, -4.6), (3.4, -6), (5, 0.2), (-1, -0.8), (-4.8, 1.6), (1.6, 3.4)):
        m.caja(x - 1.5, 4, z - 1.5, x + 1.5, 4.9, z + 1.5, SALAMI, **g)
    for x, z in ((-1.4, -5.6), (1.8, -2.6), (-3.4, -1.6), (-1.8, 3)):
        m.caja(x - 0.9, 4, z - 0.5, x + 0.9, 4.8, z + 0.5, HOJA, **g)
    return m


@icono
def instrumentos():
    """Una guitarra eléctrica delante de su amplificador."""
    m = Mini(25, 27, 14)
    CAJA, REJA, CUERPO, CREMA = (44, 48, 62), (92, 98, 116), (214, 58, 48), (248, 236, 208)
    m.caja(-2, 0, 0, 9.6, 12, 5, CAJA)
    m.caja(-1, 1, -0.6, 8.6, 8.4, 0, REJA)
    for y in (2.6, 4.4, 6.2):
        m.caja(-1, y, -0.9, 8.6, y + 0.5, -0.6, CAJA)
    m.caja(-1, 9.4, -0.6, 8.6, 11, 0, ORO)
    for x in (0.4, 2.8, 5.2):
        m.caja(x, 9.7, -1.3, x + 1.2, 10.8, -0.6, CAJA)
    g = dict(gira=(0, 0, 16), centro=(-4, 5, -3))
    m.caja(-8, 0, -4, -0.4, 5.4, -2, CUERPO, **g)
    m.caja(-7.2, 5.4, -4, -1.2, 8, -2, CUERPO, **g)
    m.caja(-7.6, 8, -4, -5.6, 10.4, -2, CUERPO, **g)
    m.caja(-2.8, 8, -4, -1.2, 9.6, -2, CUERPO, **g)
    m.caja(-6.2, 1.2, -4.5, -2.2, 7, -4, CREMA, **g)
    for y in (2.4, 5):
        m.caja(-5.6, y, -4.9, -2.8, y + 1, -4.4, CAJA, **g)
    m.caja(-4.9, 7, -4.6, -3.5, 20, -3.2, MADERA, **g)
    m.caja(-5.2, 20, -4.6, -3, 24, -3.2, CUERPO, **g)
    for y in (20.6, 22.4):
        m.caja(-6, y, -4.4, -5.2, y + 0.9, -3.6, ORO, **g)
    return m


@icono
def objetos():
    """Una guitarra y una espada, cruzadas: lo que se compra en las tiendas."""
    m = Mini(25, 20, 10)
    CAJA, CUERPO, CUERPO2, CREMA, ACERO = (44, 48, 62), (226, 66, 54), (168, 38, 38), (248, 236, 208), (92, 206, 228)
    g = dict(gira=(0, 0, 44), centro=(0, 9, 1))
    m.caja(-1.5, 5, 0.3, 1.5, 21, 1.7, ACERO, **g)
    m.caja(-0.5, 5, -0.1, 0.5, 20, 0.3, BLANCO, **g)
    m.caja(-0.8, 21, 0.4, 0.8, 22.4, 1.6, ACERO, **g)
    m.caja(-4, 3.2, 0, 4, 5, 2, ORO, **g)
    m.caja(-1, -1.6, 0.3, 1, 3.2, 1.7, MADERA2, **g)
    m.caja(-1.5, -3.2, 0, 1.5, -1.6, 2, ORO, **g)
    g = dict(gira=(0, 0, -40), centro=(0, 9, -3))
    m.caja(-4.6, -4, -4.6, 4.6, 1.8, -1.6, CUERPO, **g)
    m.caja(-3.6, -5, -4.6, 3.6, -4, -1.6, CUERPO2, **g)
    m.caja(-3.5, 1.8, -4.6, 3.5, 4.4, -1.6, CUERPO, **g)
    m.caja(-4.2, 4.4, -4.6, -2, 7.2, -1.6, CUERPO, **g)
    m.caja(2, 4.4, -4.6, 3.9, 6.2, -1.6, CUERPO, **g)
    m.caja(-2.3, -3, -5.1, 2.3, 4, -4.6, CREMA, **g)
    for y in (-1.8, 1):
        m.caja(-1.6, y, -5.5, 1.6, y + 1.1, -5, CAJA, **g)
    m.caja(-0.9, 3.4, -5.2, 0.9, 19, -3.8, MADERA, **g)
    for y in (6, 8.6, 11.2, 13.8, 16.4):
        m.caja(-0.9, y, -5.4, 0.9, y + 0.5, -5.1, CREMA, **g)
    m.caja(-1.4, 19, -5.2, 1.4, 23.4, -3.8, CUERPO2, **g)
    for y in (19.8, 21.8):
        m.caja(-2.4, y, -5, -1.4, y + 1, -4, ORO, **g)
        m.caja(1.4, y, -5, 2.4, y + 1, -4, ORO, **g)
    return m


@icono
def mapa_mensaje():
    """Dos bocadillos: el de quien escribe, delante, y el de quien contesta."""
    m = Mini(24, 24, 12)
    for x, y, z, w, h, color, frente in (
        (4.6, 9, 3.4, 6.6, 9, CELESTE, None),
        (-2, 3.4, -1.6, 8.6, 11, BLANCO, ["w" * 17] * 4 + ["wwwzzwwwzzwwwzzww"] * 2 + ["w" * 17] * 5),
    ):
        m.caja(x - w, y + 1.4, z - 1.8, x + w, y + h - 1.4, z + 1.8, color, frente[2:-2] if frente else None)
        m.caja(x - w + 1.4, y, z - 1.8, x + w - 1.4, y + h, z + 1.8, color, None if frente is None else [f[1:-2] for f in frente])
    m.caja(-7.6, 1.4, -3.4, -4, 3.6, 0.2, BLANCO)
    m.caja(-7.6, -0.6, -3.4, -5.8, 1.6, 0.2, BLANCO)
    m.caja(7, 6.6, 1.6, 9.4, 9.2, 5.2, CELESTE)
    return m


@icono
def mapa_correo():
    """Un sobre con su lacre y la carta asomando."""
    m = Mini(22, 24, 14)
    m.caja(-6.6, 5, -0.4, 6.6, 15.4, 0.6, BLANCO, ["wwwwwwwwwwwww", "wwzzzzzzzwwww", "wwwwwwwwwwwww", "wwzzzzzzzzzww"] + ["wwwwwwwwwwwww"] * 6)
    m.caja(-9, 0, -1.6, 9, 11.4, -0.4, CREMA)
    m.caja(-9, 0, 0.6, 9, 11.4, 1.6, (226, 206, 164))
    for i in range(9):  # La solapa, en escalones hasta el lacre.
        q = 9 - i
        m.caja(-q, 11.4 - (i + 1) * 0.74, -2.1, q, 11.4 - i * 0.74, -1.5, (236, 216, 176))
    m.caja(-1.8, 3.4, -3, 1.8, 7, -1.9, ROJO)
    m.caja(-0.9, 4.3, -3.4, 0.9, 6.1, -2.9, ROJO2)
    return m


@icono
def mapa_voz():
    """Unos cascos con su micrófono."""
    m = Mini(22, 28, 14)
    for a in range(0, 181, 12):  # La diadema.
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        m.caja(7.2 * c - 1.3, 7.6 + 7.4 * s - 1.1, -1.4, 7.2 * c + 1.3, 7.6 + 7.4 * s + 1.1, 1.4, (62, 72, 104), gira=(0, 0, a - 90))
    for q in (-1, 1):
        a, b = sorted((q * 5.2, q * 8.2))
        m.caja(a, 1.2, -3.2, b, 9, 3.2, AZUL)
        a, b = sorted((q * 8.2, q * 9.4))
        m.caja(a, 2.4, -2.2, b, 7.8, 2.2, ORO)
        a, b = sorted((q * 3.8, q * 5.2))
        m.caja(a, 2, -2.6, b, 8.2, 2.6, NEGRO)
    m.caja(-8, 1.6, -6.6, -7, 2.6, -2.8, HIERRO)
    m.caja(-8, 1.6, -7.4, -2.6, 2.6, -6.4, HIERRO)
    m.caja(-3.4, 0.8, -8.2, -0.4, 3.4, -5.6, ROJO)
    return m


def carta_de(m, x, y, z, letra, color, vuelta, inclina):
    """Un naipe de pie, con su índice y su palo."""
    P = {"pica": ["...n...", "..nnn..", ".nnnnn.", "nnnnnnn", "nn.n.nn", "..nnn.."], "corazon": [".rr.rr.", "rrrrrrr", "rrrrrrr", ".rrrrr.", "..rrr..", "...r..."]}[color]
    L = {"A": [".n.", "n.n", "nnn", "n.n", "n.n"], "K": ["n.n", "nn.", "n..", "nn.", "n.n"]}[letra]
    f = [["w"] * 13 for _ in range(18)]
    for j, fila in enumerate(L):
        for i, c in enumerate(fila):
            if c != ".":
                f[2 + j][2 + i] = "r" if color == "corazon" else "n"
    for j, fila in enumerate(P):
        for i, c in enumerate(fila):
            if c != ".":
                f[9 + j][4 + i] = c
    m.caja(x - 6.5, y, z - 0.5, x + 6.5, y + 18, z + 0.5, BLANCO, ["".join(q) for q in f], gira=(0, vuelta, inclina), centro=(x, y, z))


@icono
def veintiuna():
    """Un as y un rey en abanico, con dos fichas delante."""
    m = Mini(27, 14, 12)
    carta_de(m, -1.5, 1.4, 0, "A", "pica", 0, 17)
    carta_de(m, 4, 1.4, 2.4, "K", "corazon", 0, -15)
    for y, c in ((0, ORO), (1.9, ROJO)):
        for w, d in ((4, 2), (2, 4), (3.2, 3.2)):
            m.caja(1.6 - w, y, -5.6 - d, 1.6 + w, y + 1.8, -5.6 + d, c)
    m.caja(0.2, 3.7, -7, 3, 4, -4.2, CREMA)
    return m


@icono
def ruleta():
    """El plato, con sus casillas, la cruz dorada y la bola."""
    m = Mini(25, 24, 42)
    for r, y0, y1, c in ((11, 0, 2.4, MADERA2), (11.4, 2.4, 3.4, ORO)):
        for w, d in ((r, r * 0.42), (r * 0.42, r), (r * 0.76, r * 0.76), (r * 0.93, r * 0.62), (r * 0.62, r * 0.93)):
            m.caja(-w, y0, -d, w, y1, d, c)
    for k in range(16):
        a = 2 * math.pi * k / 16
        x, z = 8.4 * math.sin(a), 8.4 * math.cos(a)
        m.caja(x - 1.6, 3.4, z - 1.7, x + 1.6, 4, z + 1.7, VERDE2 if k == 2 else ROJO if k % 2 else NEGRO, gira=(0, math.degrees(a), 0), liso=True)
    for w, d in ((6.4, 2.6), (2.6, 6.4), (4.9, 4.9)):
        m.caja(-w, 3.4, -d, w, 4.4, d, MADERA)
    m.caja(-4.6, 6, -0.7, 4.6, 7.4, 0.7, ORO)
    m.caja(-0.7, 6, -4.6, 0.7, 7.4, 4.6, ORO)
    m.caja(-1.4, 4.4, -1.4, 1.4, 9.6, 1.4, ORO)
    m.caja(5, 4, -8.2, 7.6, 6.6, -5.6, BLANCO)
    return m


@icono
def carrera():
    from cerdos import Retrato

    return Retrato(30, 38, 14).cerdo(1)


@icono
def carnaval():
    """La máscara de Carnaval: media de rombos y media lisa, con tres plumas."""
    m = Mini(19, 24, 10)
    MAGENTA, UVA, TURQUESA, AMBAR = (232, 52, 116), (120, 58, 176), (38, 196, 184), (255, 198, 46)
    antes = {c: LETRA[c] for c in "1234" if c in LETRA}
    LETRA.update({"1": MAGENTA, "2": UVA, "3": (246, 240, 228), "4": (222, 212, 196)})
    m.caja(-6, 1, -0.4, 6, 12, 1.6, ORO2)
    cara = ["121121333333", "212112333333", "121121333333", "112211333333", "1nnn1233nnn3", "1nnnn13nnnn3", "11nn2133nn33", "212112333333", "112121333333", "1211rrRR3333", "21121rR33333", "112112333333"]
    m.caja(-5.4, 1.5, -1.8, 5.4, 12.3, -0.4, UVA, cara)
    for c in "1234":
        LETRA.pop(c)
    LETRA.update(antes)
    m.caja(-6, 12, -2, 6, 13.4, 1.8, ORO)
    m.caja(-0.9, 4.6, -3, 0.9, 8, -1.8, CREMA, gira=(-14, 0, 0))
    for x, grados, alto, color in ((-3, 30, 6.4, MAGENTA), (3, -30, 6.4, TURQUESA), (0, 0, 7.4, AMBAR)):
        g = dict(gira=(0, 0, grados), centro=(x, 12, 0))
        m.caja(x - 1.5, 13, -0.6, x + 1.5, 13 + alto - 1.6, 0.6, color, **g)
        m.caja(x - 0.9, 13 + alto - 1.6, -0.6, x + 0.9, 13 + alto, 0.6, color, **g)
        m.caja(x - 0.3, 13, -0.9, x + 0.3, 13 + alto - 2.4, -0.6, tuple(min(255, v + 46) for v in color), liso=True, **g)
    m.caja(-1.6, 12, -2.8, 1.6, 15, -1.6, TURQUESA, liso=True)
    return m


@icono
def fiesta():
    """Una bola de espejos encendida, colgada sobre una pista de losetas de colores."""
    m = Mini(25, 28, 14)
    LUCES = ((255, 96, 150), (92, 214, 236), (255, 206, 84), (150, 110, 240))
    m.caja(-9.4, 0, -6.4, 9.4, 1.2, 6.4, (38, 42, 66))
    for i in range(4):
        for k in range(3):
            m.caja(-9 + 4.6 * i, 1.2, -6 + 4.2 * k, -9 + 4.6 * i + 4.2, 1.7, -6 + 4.2 * k + 3.8, LUCES[(i + 2 * k) % 4], liso=True)
    PLATA, CIELO, SOMBRA = (226, 234, 246), (170, 196, 230), (132, 150, 190)
    antes = {c: LETRA[c] for c in "123456" if c in LETRA}
    LETRA.update({"1": BLANCO, "2": PLATA, "3": CIELO, "4": SOMBRA, "5": (255, 150, 190), "6": (128, 226, 240)})
    # Seis pisos: cada uno, un cuadrado y dos brazos en cruz, para que quede redonda.
    pisos = ((2.6, 4.6), (4.8, 6.4), (6.2, 7.4), (6.2, 7.4), (4.8, 6.4), (2.6, 4.6))
    for i, (corto, largo) in enumerate(pisos):
        y = 5 + 2.4 * i
        def espejos(w, d):
            n = max(2, round(w / 1.25))
            return ["".join(m.azar.choice("1223" if j == 0 else "2334" if i > 1 else "3344") if m.azar.random() > 0.13 else m.azar.choice("561") for _ in range(n)) for j in range(2)]
        for w, d in ((largo, corto), (corto, largo), ((corto + largo) / 2, (corto + largo) / 2)):
            m.caja(-w, y, -d, w, y + 2.4, d, PLATA, espejos(w, d), espejos(d, w), liso=True)
    for c in "123456":
        LETRA.pop(c)
    LETRA.update(antes)
    m.caja(-1.6, 19.4, -1.6, 1.6, 20.8, 1.6, ORO)
    m.caja(-0.45, 20.8, -0.45, 0.45, 24.4, 0.45, HIERRO)
    # Tres destellos.
    for x, y, r in ((-5.6, 16.4, 1.9), (5.2, 9.4, 1.5), (7.6, 18.6, 1.2)):
        m.caja(x - r, y - 0.35, -8.6, x + r, y + 0.35, -8.2, BLANCO, liso=True)
        m.caja(x - 0.35, y - r, -8.6, x + 0.35, y + r, -8.2, BLANCO, liso=True)
    return m


@icono
def trompeta():
    """La de Musicalvos, en diagonal y con la campana hacia quien mira."""
    m = Mini(27, 34, 16)
    laton, laton2, laton3 = (252, 206, 84), (222, 164, 44), (176, 120, 30)
    G = dict(gira=(0, 0, 24), centro=(0, 8, 0))
    # Tubo principal y campana.
    m.caja(-12, 9, -1, 5, 11, 1, laton, **G)
    for i, r in enumerate((1.5, 2.1, 2.9, 4.0, 5.2)):
        m.caja(5 + i * 1.5, 10 - r, -r, 6.5 + i * 1.5, 10 + r, r, laton2 if i % 2 else laton, **G)
    m.caja(12.5, 4.0, -6, 13.6, 16, 6, laton, **G)
    m.caja(13.4, 5.2, -4.8, 13.9, 14.8, 4.8, laton3, liso=True, **G)
    # Boquilla y vuelta de abajo.
    m.caja(-14, 8.6, -1.4, -12, 11.4, 1.4, HIERRO, **G)
    m.caja(-7, 4, -1, 5, 5.6, 1, laton2, **G)
    m.caja(-8.4, 4, -1, -6.8, 11, 1, laton2, **G)
    m.caja(4, 4, -1, 5.6, 11, 1, laton2, **G)
    # Los tres pistones, con sus botones.
    for x in (-4.6, -1.8, 1.0):
        m.caja(x, 3, -1.6, x + 2, 12.4, 1.6, HIERRO, **G)
        m.caja(x + 0.5, 12.4, -0.6, x + 1.5, 14.4, 0.6, laton3, **G)
        m.caja(x - 0.1, 14.4, -1.1, x + 2.1, 15.2, 1.1, BLANCO, **G)
    # Un banderín, para que se distinga de lejos.
    m.caja(-6.4, -1.6, -1.3, -0.4, 4, -1.0, ROJO, ["rrrrrr", "roooor", "rooror", "roooor", "rrrrrr", "r.rr.r"], **G)
    return m


def libreta(tapa, canto, dorado):
    """El pasaporte cerrado, con su emblema en la tapa."""
    m = Mini(23, 24, 12)
    G = dict(gira=(0, 0, 8), centro=(0, 8, 0))
    m.caja(-5.6, 0.4, -0.7, 6.2, 16.6, 1.5, CREMA, **G)
    m.caja(-6, 0, 1.2, 6.4, 17, 2, canto, **G)
    LETRA.update({"1": tapa, "2": dorado})
    dibujo = ["111111111111", "111111111111", "112222222211", "111111111111", "111112211111", "111122221111", "111222222111", "112221122211", "111222222111",
              "111122221111", "111112211111", "111111111111", "111222222111", "111111111111", "111122221111", "111111111111"]
    m.caja(-6.4, 0, -1.6, 6, 17, -0.7, tapa, dibujo, liso=True, **G)
    for c in "12":
        LETRA.pop(c)
    m.caja(-6.8, 0, -1.6, -6.2, 17, 2, canto, **G)
    return m


@icono
def pasaporte():
    return libreta((158, 40, 58), (104, 22, 38), ORO)


@icono
def pasaporte_oro():
    """El de quien lo ha completado."""
    return libreta((244, 184, 58), (184, 124, 26), (255, 250, 226))


class Retratada(Mini):
    """Un vecino, con el retrato de sus misiones (retrato_*.png)."""

    def __init__(self, nombre):
        self.f = self
        self.nombre = nombre

    def revelar(self, lado):
        im = Image.open(Path(__file__).parent / f"retrato_{self.nombre}.png").convert("RGBA")
        im = im.crop(im.getbbox())
        im.thumbnail((round(lado * 0.957),) * 2, Image.Resampling.LANCZOS)
        hoja = Image.new("RGBA", (lado, lado))
        hoja.alpha_composite(im, ((lado - im.width) // 2, lado - im.height - lado // 92))
        return hoja


@icono
def latas():
    """Dos latas unidas por un cordel, el teléfono de «Trae a un amigo»."""
    m = Mini(25, 20, 16)
    CORDEL = (240, 218, 166)
    def lata(x, y, z, color, grados):
        g = dict(gira=(0, 0, grados), centro=(x, y + 5, z))
        for w, d in ((4.6, 2.4), (2.4, 4.6), (3.7, 3.7)):
            for y0, y1, tono, r in ((0, 1, HIERRO, 0.3), (1, 3.6, color, 0), (3.6, 5.8, CREMA, 0), (5.8, 8.6, color, 0), (8.6, 9.6, HIERRO, 0.3)):
                m.caja(x - w - r, y + y0, z - d - r, x + w + r, y + y1, z + d + r, tono, **g)
            m.caja(x - w + 0.7, y + 9.5, z - d + 0.7, x + w - 0.7, y + 9.7, z + d - 0.7, PIEDRA2, **g)
        m.caja(x - 0.9, y + 9.6, z - 0.9, x + 0.9, y + 10.8, z + 0.9, CORDEL, **g)
    lata(-6.4, 0, -1, (244, 128, 36), 12)
    lata(6.4, 4.6, 2, (48, 136, 238), -12)
    # El cordel va de una tapa a la otra, con comba.
    a, b, n = (-8.6, 10.4, -1), (8.8, 15, 2), 14
    puntos = [tuple(p + (q - p) * k / n for p, q in zip(a, b)) for k in range(n + 1)]
    puntos = [(x, y + 20 * (k / n) * (1 - k / n) * (0.9 if k <= n else 1), z) for k, (x, y, z) in enumerate(puntos)]
    for (x0, y0, z0), (x1, y1, z1) in zip(puntos, puntos[1:]):
        largo, c = math.hypot(x1 - x0, y1 - y0), ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
        m.caja(c[0] - largo / 2 - 0.2, c[1] - 0.5, c[2] - 0.5, c[0] + largo / 2 + 0.2, c[1] + 0.5, c[2] + 0.5, CORDEL, gira=(0, 0, math.degrees(math.atan2(y1 - y0, x1 - x0))), centro=c, liso=True)
    return m


@icono
def lola():
    return Retratada("lola")


@icono
def vito():
    return Retratada("vito")


@icono
def gus():
    return Retratada("gus")


@icono
def noria():
    m = Mini(25, 24, 8)
    m.caja(-7, 0, -3.5, 7, 1.6, 3.5, PIEDRA)
    for q in (-1, 1):
        m.caja(q * 3.6 - 0.8, 1, -2.2, q * 3.6 + 0.8, 12.6, -0.8, BLANCO, gira=(0, 0, 17 * q), centro=(q * 3.6, 6, -1.5))
    for k in range(4):
        m.caja(-9, 11.6, 0, 9, 12.4, 0.8, HIERRO, gira=(0, 0, 45 * k), centro=(0, 12, 0.4))
    for k in range(16):
        a = 2 * math.pi * k / 16
        x, y = 9 * math.sin(a), 12 + 9 * math.cos(a)
        m.caja(x - 2, y - 0.7, -0.6, x + 2, y + 0.7, 1.4, BLANCO, gira=(0, 0, 360 * k / 16), centro=(x, y, 0.4))
    m.caja(-1.6, 10.4, -1.6, 1.6, 13.6, 1.6, ORO)
    for k, c in enumerate((ROJO, ORO, CELESTE, MORADO, ROSA, VERDE, AZUL, (255, 150, 60))):
        a = 2 * math.pi * k / 8
        x, y = 9 * math.sin(a), 11 + 9 * math.cos(a)
        m.caja(x - 1.9, y - 2, -2, x + 1.9, y + 1.2, 1.8, c)
    return m


@icono
def globo():
    """El globo de carga: la tela a rayas y el cofre en la cesta."""
    m = Mini(27, 28, 8)
    AZULON = (48, 62, 168)
    tiras = {True: AZULON, False: BLANCO}
    for i, (r, y0, y1) in enumerate(((2.4, 9.4, 10.8), (4.2, 10.8, 12.6), (6, 12.6, 15), (7, 15, 21), (6, 21, 23.2), (4.2, 23.2, 24.8), (2.2, 24.8, 25.8))):
        for k in range(5):  # Las rayas, de arriba abajo.
            a, b = -r + 2 * r * k / 5, -r + 2 * r * (k + 1) / 5
            m.caja(a, y0, -r, b, y1, r, tiras[k % 2 == 0])
        for k in range(5):
            a, b = -r + 2 * r * k / 5, -r + 2 * r * (k + 1) / 5
            for q in (-1, 1):
                x0, x1 = sorted((q * r, q * (r + 0.05)))
                m.caja(x0, y0, a, x1, y1, b, tiras[k % 2 == 0])
    m.caja(-7.3, 16.6, -7.3, 7.3, 18.8, 7.3, ORO)
    for x in (-2.8, 2.8):
        for z in (-2.8, 2.8):
            m.caja(x - 0.25, 4, z - 0.25, x + 0.25, 10, z + 0.25, MADERA2)
    m.caja(-3.4, 0, -3.4, 3.4, 4, 3.4, MADERA, ["MmmMmmM", "mMmmMmm", "MmmMmmM", "MMMMMMM"], ["MmmMmmM", "mMmmMmm", "MmmMmmM", "MMMMMMM"])
    m.caja(-2, 3.4, -2, 2, 5.8, 2, ORO2)
    m.caja(-0.6, 4, -2.4, 0.6, 5.2, -2, HIERRO)
    return m


@icono
def tesoro():
    """Un cofre abierto lleno de monedas."""
    m = Mini(22, 28, 18)
    m.caja(-8, 0, -5, 8, 7, 5, MADERA)
    for x in (-8.3, 6.5):
        m.caja(x, -0.2, -5.4, x + 1.8, 7.2, 5.4, ORO2)
    m.caja(-1.6, 3.4, -5.8, 1.6, 7.4, -5, ORO)
    m.caja(-6.8, 6.6, -4, 6.8, 7.6, 4, ORO)
    for x, y, z in ((-4, 7.4, -1.4), (1, 7.4, -2), (4, 7.4, 1), (-1.4, 8.6, 0.6)):
        m.moneda(x, y, z, 2.8)
    m.caja(3, 9, -2.4, 5, 11, -0.4, ROJO)
    g = dict(gira=(-62, 0, 0), centro=(0, 7, 5))
    m.caja(-8, 7, -5, 8, 11, 5, MADERA, **g)
    m.caja(-8.3, 7, -5.3, -6.5, 11.4, 5.3, ORO2, **g)
    m.caja(6.5, 7, -5.3, 8.3, 11.4, 5.3, ORO2, **g)
    return m


@icono
def op_pantalla():
    """Opciones, gráficos: un monitor con un paisaje."""
    m = Mini(25, 26, 12)
    m.caja(-5.5, 0, -3, 5.5, 1.3, 3.4, PIEDRA)
    m.caja(-1.6, 1.3, -0.4, 1.6, 4.6, 1.4, PIEDRA2)
    m.caja(-10.5, 4, -1.2, 10.5, 18, 1.6, (48, 58, 84), liso=True)
    cielo = ["a" * 18, "aaaaaaaaaaaaayyyaa", "aawwwaaaaaaaayyyaa", "awwwwwwaaaaaayyyaa", "a" * 18, "aaaaaaavvaaaaaaaaa", "aaaaaavvvvaaaaaavv", "avvaavvvvvvaavvvvv", "v" * 18, "VvvVVvvvvVVvvvvVvv", "V" * 18]
    m.caja(-9.2, 5.2, -1.5, 9.2, 16.8, -1.2, CELESTE, cielo, liso=True)
    m.caja(7.6, 4.3, -1.6, 9, 4.9, -1.2, VERDE, liso=True)
    return m


@icono
def op_altavoz():
    """Opciones, sonido: un altavoz con una nota en el aire."""
    m = Mini(22, 30, 14)
    caja = (62, 74, 108)
    m.caja(-6, 0, -4.6, 6, 17, 4.6, caja, liso=True)
    m.caja(-6.3, 16.4, -4.9, 6.3, 17.6, 4.9, (92, 108, 148), liso=True)
    for y, r in ((5.9, 4.6), (13.1, 2.3)):
        for g in (0, 22.5, 45, 67.5):
            for q, (k, fondo, color) in enumerate(((1, -5.1, HIERRO), (0.76, -5.3, NEGRO), (0.34, -5.9, PIEDRA2))):
                l = r * k
                m.caja(-l, y - l * 0.42, fondo, l, y + l * 0.42, -4.6, color, gira=(0, 0, g), centro=(0, y, 0), liso=True)
                m.caja(-l * 0.42, y - l, fondo, l * 0.42, y + l, -4.6, color, gira=(0, 0, g), centro=(0, y, 0), liso=True)
    for x, y, color in ((8.2, 11.6, ORO),):
        m.caja(x, y, -2, x + 3, y + 2.4, 0, color, liso=True)
        m.caja(x + 2, y + 2.4, -2, x + 3, y + 8.6, 0, color, liso=True)
        m.caja(x + 3, y + 6.4, -2, x + 5.2, y + 8.6, 0, color, liso=True)
    return m


@icono
def op_raton():
    """Opciones, controles: un ratón de ordenador."""
    m = Mini(20, 32, 44)
    gris = (226, 233, 243)
    for w, a, b, alto in ((3.4, -8, 8, 3), (4.8, -7.2, 7.2, 3.6), (5.6, -5.6, 5.8, 4)):
        m.caja(-w, 0, a, w, alto, b, gris, liso=True)
    m.caja(-4.4, 3.9, 1, 4.4, 4.7, 5.4, gris, liso=True)
    # La raya entre los dos botones, la rueda y el cable.
    m.caja(-5.65, 3.2, 0.5, 5.65, 4.1, 1, PIEDRA2, liso=True)
    m.caja(-0.3, 2.6, -8.1, 0.3, 4.1, 0.6, PIEDRA2, liso=True)
    m.caja(-1, 2.6, -5.2, 1, 5.2, -1.6, ORO, liso=True)
    for i, (x, z) in enumerate(((0, -9.6), (0.5, -11), (1.5, -12.2), (2.9, -13))):
        m.caja(x - 0.6, 0.6, z - 0.9, x + 0.9, 1.8, z + 0.9, NEGRO, liso=True)
    return m


@icono
def op_teclas():
    """Opciones, teclas: las cuatro de andar."""
    m = Mini(25, 28, 38)
    letras = {
        "W": ["wwwwwww", "wzwwwzw", "wzwwwzw", "wzwzwzw", "wzzwzzw", "wzwwwzw", "wwwwwww"], "A": ["wwwwwww", "wwzzzww", "wzwwwzw", "wzzzzzw", "wzwwwzw", "wzwwwzw", "wwwwwww"],
        "S": ["wwwwwww", "wwzzzzw", "wzwwwww", "wwzzzww", "wwwwwzw", "wzzzzww", "wwwwwww"], "D": ["wwwwwww", "wzzzzww", "wzwwwzw", "wzwwwzw", "wzwwwzw", "wzzzzww", "wwwwwww"],
    }
    for k, x, z in (("A", -7.4, -3.6), ("S", 0, -3.6), ("D", 7.4, -3.6), ("W", 0, 3.8)):
        suya = k == "W"
        m.caja(x - 3.4, 0, z - 3.4, x + 3.4, 2, z + 3.4, ORO2 if suya else PIEDRA2, liso=True)
        d = [f[::-1].replace("w", "o" if suya else "w").replace("z", "x" if suya else "z") for f in letras[k][::-1]]
        m.caja(x - 2.9, 2, z - 2.9, x + 2.9, 4, z + 2.9, ORO if suya else BLANCO, arriba=d, liso=True)
    return m


@icono
def op_mundo():
    """Opciones, idioma: un globo terráqueo en su pie."""
    m = Mini(25, 24, 14)
    tierra = [
        "....vvv....vvvvv....", "...vvvvv..vvvvvvv...", "...vvvv...vvvvvvvv..", "....vv....vvvvvvv...", ".....vv....vvvvv....",
        ".....vvv...vvvv..v..", "......vvv...vvv...vv", "......vv.....v....vv", "......v.............",
    ]
    r, lado, n = 7, 1.0, 9
    for y in range(-7, 8):
        ancho = (r * r + 2 - y * y) ** 0.5
        for x in range(-7, 8):
            for z in range(-7, 8):
                d = (x * x + y * y + z * z) ** 0.5
                if r - 1.1 < d <= r + 0.15:
                    fila = min(n - 1, max(0, round((1 - (y + r) / (2 * r)) * (n - 1))))
                    col = int((math.atan2(x, -z) / (2 * math.pi) + 0.42) % 1 * 20)
                    verde = tierra[fila][col] == "v"
                    hielo = abs(y) >= 7
                    m.caja(x - 0.5, y + 11.5, z - 0.5, x + 0.5, y + 12.5, z + 0.5, BLANCO if hielo else VERDE if verde else (64, 142, 226), liso=True)
    for g in range(-100, 101, 20):
        a = math.radians(g)
        m.caja(8.3 * math.cos(a) - 0.7, 12 + 8.3 * math.sin(a) - 1.5, -0.7, 8.3 * math.cos(a) + 0.7, 12 + 8.3 * math.sin(a) + 1.5, 0.7, ORO, gira=(0, 0, g), liso=True)
    m.caja(-0.9, 1.4, -0.9, 0.9, 4.4, 0.9, ORO2, liso=True)
    m.caja(-4.4, 0, -3.4, 4.4, 1.5, 3.4, MADERA, liso=True)
    return m


@icono
def op_pincel():
    """Opciones, recursos: una paleta con sus colores y un pincel."""
    m = Mini(23, 20, 26)
    g = {"gira": (24, 0, 0), "centro": (0, 6, 0), "liso": True}
    for w, a, b in ((9, 2.4, 10.6), (7.6, 0.6, 12.4), (5.4, -0.6, 13.4)):
        m.caja(-w, a, -0.9, w, b, 0.9, (214, 164, 104), **g)
    for x, y, color in ((-5.8, 7.2, ROJO), (-2.6, 10.4, ORO), (1.8, 10.8, VERDE), (-4.8, 3.2, CELESTE)):
        m.caja(x - 1.5, y - 1.5, -1.9, x + 1.5, y + 1.5, -0.9, color, **g)
    m.caja(3.4, 2.2, -1, 6, 4.8, -0.85, (110, 74, 44), **g)
    p = {"gira": (0, 0, -38), "centro": (3, 9, -6), "liso": True}
    m.caja(2.2, 4, -6.8, 3.8, 15.4, -5.2, (72, 96, 186), **p)
    m.caja(1.9, 1.8, -7.1, 4.1, 4.2, -4.9, HIERRO, **p)
    m.caja(2.1, -1, -6.9, 3.9, 1.9, -5.1, MORADO, **p)
    m.caja(2.5, -2.2, -6.5, 3.5, -0.9, -5.5, MORADO, **p)
    return m


@icono
def op_persona():
    """Opciones, accesibilidad: su símbolo, en una placa redonda."""
    m = Mini(21, 22, 8)
    for g in (0, 22.5, 45, 67.5):
        for dx, dy in ((8.4, 3.5), (3.5, 8.4)):
            m.caja(-dx, 8.4 - dy, -1.4, dx, 8.4 + dy, 1.4, BLANCO, gira=(0, 0, g), centro=(0, 8.4, 0), liso=True)
            m.caja(-dx * 0.88, 8.4 - dy * 0.88, -1.9, dx * 0.88, 8.4 + dy * 0.88, 0, (44, 116, 226), gira=(0, 0, g), centro=(0, 8.4, 0), liso=True)
    for g in (0, 45):
        m.caja(-1.35, 12, -3, 1.35, 14.7, -1.9, BLANCO, gira=(0, 0, g), centro=(0, 13.35, 0), liso=True)
    m.caja(-4.9, 9.5, -3, 4.9, 11.1, -1.9, BLANCO, liso=True)
    m.caja(-1.5, 6.4, -3, 1.5, 11, -1.9, BLANCO, liso=True)
    for q in (-1, 1):
        x0, x1 = sorted((q * 0.1, q * 1.7))
        m.caja(x0, 2.4, -3, x1, 7, -1.9, BLANCO, gira=(0, 0, q * 14), centro=(q * 0.8, 7, 0), liso=True)
    return m


def main():
    fotos = {k: f() for k, f in ICONOS.items()}
    destino = RES / "textures/gui/titulo"
    destino.mkdir(parents=True, exist_ok=True)
    for viejo in destino.glob("*.png"):
        viejo.unlink()
    letras = {}
    hoja = Image.new("RGBA", (COFRE * E * 8, COFRE * E * math.ceil(sum(not sola(k) for k in fotos) / 8)))
    for k, m in fotos.items():
        m.revelar(VENTANA).quantize(255, Image.Quantize.FASTOCTREE).save(destino / f"{k}.png", optimize=True)
        if sola(k):
            continue
        d = m.revelar(COFRE * E)
        d.putpixel((d.width - 1, 0), (0, 0, 0, 1))  # así miden todas lo mismo
        i = len(letras)  # sin contar los que solo salen en su ventana, que no van en esta hoja
        hoja.paste(d, (i % 8 * d.width, i // 8 * d.height))
        letras[k] = chr(0xE200 + i)
    hoja.save(RES / "textures/font/titulos.png", optimize=True)
    todas = "".join(letras.values()).ljust(math.ceil(sum(not sola(k) for k in fotos) / 8) * 8, "\0")
    (RES / "font/titulos.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": ESPACIOS},
        {"type": "bitmap", "file": "calvoscraft:font/titulos.png", "height": COFRE, "ascent": TITULO[1] - SITIO[1], "chars": [todas[k:k + 8] for k in range(0, len(todas), 8)]},
    ]}, indent=1) + "\n")
    (DATOS / "titulos.json").write_text(json.dumps({k: mover(SITIO[0] - TITULO[0]) + c + mover(TITULO[0] - SITIO[0] - COFRE - 1) for k, c in letras.items()}) + "\n")
    senal()
    if len(sys.argv) > 1:
        n = 7
        revista = Image.new("RGB", (n * 200, math.ceil(len(fotos) / n) * 200), (43, 92, 158))
        for i, k in enumerate(fotos):
            im = Image.open(destino / f"{k}.png").convert("RGBA")
            revista.paste(im, (i % n * 200 + 8, i // n * 200 + 8), im)
        revista.save(sys.argv[1])


if __name__ == "__main__":
    main()
