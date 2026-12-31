#!/usr/bin/env python3
"""Las tres criaturas gigantes de la noche de caza (mod/.../ciudad/Fiera.java) y sus trofeos: la araña, el jabalí y la tortuga.

Cada una se esculpe por piezas (escultor.py), con el origen en su articulación, para poder moverlas. FIERAS dice dónde va cada pieza:
de ahí salen los modelos de Java, fieras.json (lo que lee el juego) y las entidades del paquete de Bedrock.
Con --fotos CARPETA dibuja las criaturas enteras sin abrir el juego.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura, giro
from modelador import RES

CARPETA = "fiera"


# --- El taller: la misma figura a cualquier tamaño ---------------------------------------------------------------------
class Taller:
    """Dibuja en una escultura con otra escala, otro origen y otro giro. Así las piezas sirven para la criatura y para su trofeo."""

    def __init__(self, e, paleta, clave="", k=1.0, o=(0, 24, 0), g=None):
        self.e, self.pinta, self.clave, self.k, self.o, self.g = e, paleta, clave, k, np.array(o, float), np.eye(3) if g is None else g
        self.usada = {}

    def v(self, p):
        return tuple(self.o + self.g @ (np.array(p, float) * self.k))

    def r(self, r):
        return tuple(np.array(r, float) * self.k) if hasattr(r, "__len__") else r * self.k

    def bola(self, c, r, g=None):
        return self.e.bola(self.v(c), self.r(r), self.g @ (np.eye(3) if g is None else g))

    def bloque(self, c, medio, canto=0.0, g=None):
        return self.e.bloque(self.v(c), self.r(medio), canto * self.k, self.g @ (np.eye(3) if g is None else g))

    def disco(self, c, r, medio, canto=0.0, g=None):
        return self.e.disco(self.v(c), r * self.k, medio * self.k, canto * self.k, self.g @ (np.eye(3) if g is None else g))

    def aro(self, c, r, grueso, g=None):
        return self.e.aro(self.v(c), r * self.k, grueso * self.k, self.g @ (np.eye(3) if g is None else g))

    def tubo(self, puntos, radios):
        return self.e.tubo([self.v(p) for p in puntos], [max(r * self.k, 0.28 * self.e.dado) for r in radios])

    def _m(self, material):
        n = self.clave + material
        if n not in self.usada:
            q = dict(self.pinta[material])
            if q.get("dibujo"):
                f = q["dibujo"]
                q["dibujo"] = lambda x, y, z, g, f=f: f(*(((np.stack((x, y, z), -1) - self.o) @ self.g) / self.k).T, g @ self.g)
            self.usada[n] = q
        return n

    def pon(self, d, material, suave=0.0):
        self.e.pon(d, self._m(material), suave * self.k)

    def quita(self, d, suave=0.0):
        self.e.quita(d, suave * self.k)

    def tinta(self, d, material):
        self.e.tinta(d, self._m(material))


# --- Dibujos de la piel --------------------------------------------------------------------------------------------------
def azar(x, y, z, lado):
    q = np.stack([np.floor(v / lado + 40) for v in (x, y, z)], -1)
    return np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1


def mezcla(a, b, t):
    t = np.clip(t, 0, 1)[:, None]
    return np.array(a, np.float32) * (1 - t) + np.array(b, np.float32) * t


def pelaje(x, y, z, g):
    """Mechones que caen hacia atrás, más claros en la panza."""
    r = 0.55 * azar(x * 1.6, (y - z * 0.5) * 0.5, z * 1.6, 1.1) + 0.45 * azar(x, y - z * 0.4, z * 0.6, 2.6)
    c = mezcla((92, 64, 47), (134, 100, 72), np.clip(-g[:, 1] * 0.8 + 0.1, 0, 0.9))
    return c * (0.86 + 0.24 * r)[:, None]


def crin(x, y, z, g):
    r = azar(x * 1.6, y * 0.5, z * 1.6, 1.2)
    return mezcla((74, 26, 22), (176, 62, 34), np.clip((y - 13) / 9, 0, 1) * 0.9) * (0.8 + 0.35 * r)[:, None]


def coraza(x, y, z, g):
    """El dorso negro azulado de la araña, con una línea dorada que rodea el tórax."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (42, 38, 58)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.4))[:, None]
    borde = np.abs(np.hypot(x / 6.6, (z + 1) / 8.2) - 1) < 0.1
    raya = (np.abs(x) < 0.7) & (z > -7) & (z < 7) | (np.abs(np.abs(x) - (z + 9) * 0.32) < 0.55) & (z > -8) & (z < 5)
    c[(borde | raya) & (g[:, 1] > 0.25)] = (222, 160, 52)
    return c


def abdomen(x, y, z, g):
    """Un dibujo de tejedora: galones dorados y manchas de marfil sobre negro azulado."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (38, 34, 54)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.6))[:, None]
    arriba = g[:, 1] > -0.15
    ancho = 9.5 - np.abs(z - 11) * 0.36
    galon = (np.mod(z + np.abs(x) * 0.75, 6.2) < 2.1) & (np.abs(x) < ancho)
    c[arriba & galon] = (226, 158, 46)
    c[arriba & (np.abs(x) < 1.2) & (z > 0) & (z < 24)] = (236, 226, 200)
    for zz in (4, 10, 16):
        c[arriba & (np.hypot(np.abs(x) - ancho[0] * 0 - (11.2 - abs(zz - 10) * 0.25), (z - zz)) < 1.5)] = (236, 226, 200)
    return c


def anillos(x, y, z, g):
    """Las patas, con un anillo dorado en cada articulación."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (46, 41, 62)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.3))[:, None]
    for a, b in ((5.4, 7.0), (12.2, 14.2), (19.4, 20.8), (23.2, 24.2)):
        c[(x > a) & (x < b)] = (216, 150, 44)
    return c


def roca(x, y, z, g):
    """Placas de piedra con grietas y, en lo alto, musgo."""
    a, h = np.arctan2(z, x), np.hypot(x, z)
    fila = np.floor(h / 7.4)
    paso = np.where(fila < 1, 7.0, np.where(fila < 2, 2 * np.pi / 8, 2 * np.pi / 12))
    junta = (np.abs(np.mod(h, 7.4) - 3.7) > 3.25) | (fila >= 1) & (np.abs(np.mod(a, paso) - paso / 2) * h > paso / 2 * h - 0.5)
    r = azar(x, y, z, 1.7)
    c = mezcla((112, 116, 126), (148, 150, 154), azar(x, y, z, 4.5)) * (0.86 + 0.24 * r)[:, None]
    c[junta] *= 0.55
    musgo = np.sin(x * 0.31 + 1.7) + np.sin(z * 0.27 + 0.6) + np.sin((x + z) * 0.19) + 1.3 * (g[:, 1] - 0.45) + 0.6 * (r - 0.5)
    m = (musgo > 0.75) & (g[:, 1] > 0.2)
    c[m] = (mezcla((66, 104, 48), (112, 148, 62), r))[m]
    return c


def escama(x, y, z, g):
    r = azar(x, y, z, 2.2)
    return mezcla((96, 98, 84), (132, 130, 104), r) * (0.88 + 0.2 * azar(x, y, z, 1.1))[:, None]


HUESO = {"c": (238, 226, 198), "brillo": 0.4, "dibujo": lambda x, y, z, g: 0.9 + 0.16 * azar(x, y * 3, z, 1.5)}
ARANA = {
    "torax": {"c": (255, 255, 255), "dibujo": coraza, "brillo": 0.35, "fino": 20},
    "abdomen": {"c": (255, 255, 255), "dibujo": abdomen, "brillo": 0.3, "fino": 16},
    "pata": {"c": (255, 255, 255), "dibujo": anillos, "brillo": 0.3, "fino": 20},
    "negro": {"c": (30, 27, 42), "brillo": 0.4, "fino": 30},
    "oro": {"c": (222, 158, 50), "brillo": 0.5},
    "colmillo": HUESO,
    "ojo": {"c": (255, 176, 40), "luz": True},
    "pupila": {"c": (255, 236, 150), "luz": True},
}
JABALI = {
    "piel": {"c": (255, 255, 255), "dibujo": pelaje, "brillo": 0.05},
    "crin": {"c": (255, 255, 255), "dibujo": crin},
    "hocico": {"c": (170, 104, 92), "brillo": 0.25},
    "negro": {"c": (34, 26, 26), "brillo": 0.3, "fino": 30},
    "cicatriz": {"c": (176, 122, 104)},
    "oreja": {"c": (150, 92, 78)},
    "colmillo": HUESO,
    "hierro": {"c": (126, 130, 140), "metal": 0.6, "brillo": 0.6},
    "madera": {"c": (126, 88, 52), "veta": True},
    "ojo": {"c": (255, 86, 40), "luz": True},
}
TORTUGA = {
    "roca": {"c": (255, 255, 255), "dibujo": roca},
    "piedra": {"c": (128, 131, 140), "dibujo": lambda x, y, z, g: 0.84 + 0.3 * azar(x, y, z, 1.8)},
    "piel": {"c": (255, 255, 255), "dibujo": escama, "brillo": 0.12},
    "panza": {"c": (188, 168, 122), "dibujo": lambda x, y, z, g: np.where((np.mod(z + 40, 8) < 0.8) | (np.abs(x) < 0.5), 0.6, 0.9 + 0.16 * azar(x, y, z, 2))},
    "cristal": {"c": (92, 226, 232), "luz": True, "dibujo": lambda x, y, z, g: 0.8 + 0.3 * azar(x, y, z, 1.4)},
    "seta": {"c": (206, 74, 52), "brillo": 0.3},
    "tallo": {"c": (232, 222, 200)},
    "pico": {"c": (92, 80, 62), "brillo": 0.35},
    "una": HUESO,
    "ojo": {"c": (120, 244, 240), "luz": True},
}


# --- La araña ------------------------------------------------------------------------------------------------------------
def arana_cuerpo(t):
    t.pon(t.bola((0, 0, 0), (9.2, 6.2, 10)), "torax")
    t.pon(t.bola((0, 0.8, -10), (7.2, 5.6, 6.2)), "torax", 2.5)
    for s in (-1, 1):
        t.pon(t.tubo([(s * 2.9, -2.4, -13), (s * 3.3, -6.2, -16)], (2.7, 2.1)), "negro", 0.8)
        t.pon(t.tubo([(s * 3.3, -6.6, -16), (s * 3.0, -10, -16.6), (s * 1.2, -13, -14.6)], (1.7, 1.2, 0.35)), "colmillo")
        t.pon(t.tubo([(s * 6, -1.6, -11), (s * 9.2, -1.2, -17), (s * 7.6, -8, -20)], (1.7, 1.5, 0.9)), "negro", 0.6)
        t.pon(t.bola((s * 9.2, -1.0, -17), 1.9), "oro")
        for x, y, z, r in ((2.6, 2.0, -15.6, 1.9), (5.4, 3.0, -13.6, 1.25), (2.0, 5.0, -13.6, 1.0), (6.8, 0.6, -12.6, 0.95)):
            t.pon(t.bola((s * x, y, z), r + 0.5), "negro")
            t.pon(t.bola((s * x, y, z - 0.7), r), "ojo")
        t.pon(t.bola((s * 2.4, 2.4, -17.1), 0.7), "pupila")
    for k in range(5):  # la cresta
        z = -5 + k * 2.6
        t.pon(t.tubo([(0, 5.2, z), (0, 8.6 - abs(k - 2) * 0.5, z + 1.6)], (1.1, 0.25)), "oro")


def arana_abdomen(t):
    t.pon(t.tubo([(0, -1, -2), (0, 0, 4)], (3.2, 4.2)), "negro")
    g = giro(x=-12)
    t.pon(t.bola((0, 3.6, 12.5), (12.4, 11.2, 14.6), g), "abdomen", 2)
    for s in (-1, 1):
        t.pon(t.tubo([(s * 1.8, 1.4, 25), (s * 2.3, 0.4, 28.4)], (1.5, 0.6)), "oro", 0.4)
        for z, y, x in ((3, 10.6, 6.4), (9, 13.6, 7.2), (15.5, 12.6, 6.8)):  # púas
            t.pon(t.tubo([(s * x, y, z), (s * (x + 1.8), y + 4.0, z + 1.6)], (1.3, 0.25)), "colmillo")


def arana_pata(t):
    t.pon(t.tubo([(-1, 0, 0), (5.5, 5.4, 0), (13, 11.5, 0)], (2.6, 2.9, 2.2)), "pata")
    t.pon(t.tubo([(13, 11.5, 0), (20, -1.5, 0)], (2.2, 1.6)), "pata")
    t.pon(t.tubo([(20, -1.5, 0), (23.6, -13, 0), (25, -20.6, 0)], (1.6, 1.1, 0.5)), "pata")
    for x, y in ((6, 7.6), (13.2, 13.4), (17.4, 6), (21.8, -4.4)):
        t.pon(t.tubo([(x, y, 0), (x + 2.6, y + 3.0, 0)], (0.9, 0.2)), "colmillo")


# --- El jabalí -----------------------------------------------------------------------------------------------------------
def jabali_cuerpo(t):
    t.pon(t.bola((0, 3.4, -7.4), (12.4, 13, 13)), "piel")
    t.pon(t.bola((0, -0.6, 9.5), (10.8, 10.8, 12.4)), "piel", 5)
    # La crin, en tres filas: la del medio, la más alta.
    for k in range(13):
        z = -19 + k * 2.7
        alto = 15.2 - 0.028 * (z + 7) ** 2 if z < 4 else 11.7 - 0.13 * (z - 4)
        for x, m in ((0, 1.0), (3.0, 0.72), (-3.0, 0.72)):
            y = alto - abs(x) * 0.42
            t.pon(t.tubo([(x, y - 2.4, z), (x * 1.3, y + 5.4 * m, z + 3.0 * m)], (1.9, 0.3)), "crin")
    # Cicatrices de otras cacerías y lo que le dejaron clavado.
    for dz in (0, 2.7, 5.4):
        t.tinta(t.tubo([(12.4, 8.4, -9 + dz), (12.6, -1.4, -5.6 + dz)], (0.6, 0.45)), "cicatriz")
    t.pon(t.tubo([(-8.6, 8, 3), (-15, 15.2, 7)], (0.75, 0.75)), "madera")
    t.pon(t.tubo([(-6.6, 9.8, -13), (-11.8, 17.6, -10.6)], (0.75, 0.75)), "madera")
    for x, y, z in ((-14.4, 14.6, 6.6), (-11.4, 17.0, -10.8)):
        t.pon(t.bloque((x, y, z), (0.35, 2.0, 1.6), 0, giro(z=40)), "colmillo")
    t.pon(t.tubo([(0, 4, 21), (0, 6.6, 24), (1.8, 4.6, 25.6), (2.6, 1.2, 25)], (1.3, 0.9, 0.8, 1.2)), "crin")


def jabali_cabeza(t):
    t.pon(t.bola((0, 0, -1), (8.6, 9.2, 7)), "piel")
    t.pon(t.bola((0, -1.2, -8), (7.8, 7.8, 8.6)), "piel", 3)
    t.pon(t.tubo([(0, -3.2, -12), (0, -5.6, -21)], (5.8, 4.3)), "piel", 2)
    t.pon(t.disco((0, -6.0, -24.4), 4.7, 1.3, 0.6, giro(x=98)), "hocico")
    for s in (-1, 1):
        t.quita(t.bola((s * 1.8, -5.8, -26), (0.95, 1.4, 1.2)))
        t.tinta(t.bola((s * 1.8, -5.8, -25.2), (1.2, 1.7, 1.3)), "negro")
        # Los colmillos grandes, uno con su aro de hierro, y los pequeños de arriba.
        t.pon(t.tubo([(s * 4.0, -8.4, -18), (s * 7.8, -9.4, -20.8), (s * 10.4, -4.6, -22.6), (s * 10.2, 1.4, -21.6)], (1.9, 1.75, 1.25, 0.3)), "colmillo")
        t.pon(t.tubo([(s * 4.4, -5, -20), (s * 7.2, -4.2, -22), (s * 7.6, -1.2, -22.2)], (1.3, 1.0, 0.3)), "colmillo")
        t.pon(t.bola((s * 5.9, 1.9, -13.4), (1.9, 1.7, 1.9)), "negro")
        t.pon(t.bola((s * 6.3, 1.8, -14.5), (1.2, 1.05, 1.0)), "ojo")
        t.pon(t.tubo([(s * 3.2, 3.3, -15.2), (s * 8.2, 5.4, -11.6)], (1.3, 1.5)), "piel", 0.4)
        t.pon(t.tubo([(s * 5.6, 5.8, -4), (s * 8.6, 10.6, -3.6), (s * 11.6, 13.6, -1.6)], (2.8, 2.4, 0.4)), "piel", 0.6)
        t.tinta(t.tubo([(s * 7.0, 7.4, -6.4), (s * 10.4, 12, -4.6)], (1.5, 0.8)), "oreja")
    t.pon(t.tubo([(7.0, -9.3, -20.2), (8.6, -8.4, -21.4)], (2.35, 2.2)), "hierro")
    t.tinta(t.tubo([(-3.2, 6, -13), (-5.6, -3, -16)], (0.55, 0.45)), "cicatriz")
    for k in range(5):  # el flequillo
        t.pon(t.tubo([(0, 7.2 - k * 0.7, 1 - k * 2.9), (0, 13.4 - k * 1.5, 3.6 - k * 2.9)], (2.0, 0.3)), "crin")


def jabali_pata(t):
    t.pon(t.bola((0, -1.4, 0.4), (4.9, 7.6, 5.8)), "piel")
    t.pon(t.tubo([(0, -5, 0.6), (0, -12.6, 0)], (3.5, 2.7)), "piel", 1.5)
    for s in (-1, 1):
        t.pon(t.bloque((s * 1.5, -14.4, -0.9), (1.4, 1.6, 2.9), 0.6), "negro")


# --- La tortuga ----------------------------------------------------------------------------------------------------------
def tortuga_cuerpo(t):
    t.pon(t.bola((0, 0, 0), (19, 18.4, 21)), "roca")
    t.quita(t.bloque((0, -21, 0), (30, 20, 30)))
    t.pon(t.bola((0, 0.2, 0), (21.4, 3.3, 23.4)), "piedra", 1.0)
    t.pon(t.bloque((0, -4.2, 0), (13.5, 3.0, 17), 2.4), "panza")
    for x, y, z, r in ((12.6, 10.4, 7.5, 4.6), (-13.4, 8.6, 9, 4.2), (2, 16.4, 9.6, 4.4), (-7.4, 14.6, -8, 4.0), (9.4, 12, -10.6, 3.6)):  # peñascos
        t.pon(t.bloque((x, y, z), (r, r * 0.8, r), 1.0, giro(x * 3, y * 9, z * 4)), "roca", 0.8)
    for (x, y, z), q in (((4, 16.2, -3), 1.0), ((-12.4, 11.4, 0.4), 0.85), ((13.6, 9.6, -1.6), 0.7), ((-4, 14.6, 12), 0.75)):  # cristales
        n = np.array((x / 19, y / 18, z / 21))
        n /= np.linalg.norm(n)
        for dx, dz, a in ((0, 0, 8.6), (2.4, 1.0, 5.8), (-2.0, 1.8, 5.0), (0.6, -2.4, 5.4)):
            p = np.array((x + dx * q, y, z + dz * q))
            d = n + np.array((dx, 0, dz)) * 0.13
            t.pon(t.tubo([p - n * 2, p + d * a * q * 0.7, p + d * a * q], (1.7 * q, 1.45 * q, 0.2)), "cristal")
    for x, y, z, r in ((8, 15.6, 3.4, 2.5), (10.8, 13.6, 5.2, 1.7), (-9.6, 13.2, -4.6, 2.1)):  # setas
        t.pon(t.tubo([(x, y - 2, z), (x, y + 2.4, z)], (0.85, 0.75)), "tallo")
        t.pon(t.bola((x, y + 2.8, z), (r, r * 0.62, r)), "seta")
    t.pon(t.tubo([(0, -3, 21), (0, -5, 25), (0, -7.6, 27)], (2.6, 1.7, 0.5)), "piel")


def tortuga_cabeza(t):
    t.pon(t.tubo([(0, -0.6, 5), (0, 1.6, -6), (0, 4, -10)], (5.6, 5.0, 5.0)), "piel")
    t.pon(t.bola((0, 5.0, -13.4), (7.4, 6.4, 8)), "piel", 2)
    t.pon(t.bloque((0, 10.0, -12.8), (5.6, 1.6, 6.4), 1.2, giro(x=-6)), "piedra", 0.8)
    t.pon(t.tubo([(0, 4.8, -19), (0, 3.6, -22.4), (0, 0.8, -22.8)], (4.0, 2.4, 0.6)), "pico", 1.0)
    t.pon(t.bola((0, 0.6, -16.4), (5.2, 2.2, 5.4)), "pico", 0.6)
    t.tinta(t.bloque((0, 2.1, -18), (8, 0.45, 7)), "pico")
    for s in (-1, 1):
        t.pon(t.bola((s * 5.8, 6.2, -17), (1.8, 1.9, 1.8)), "pico")
        t.pon(t.bola((s * 6.4, 6.2, -17.9), (1.2, 1.3, 1.1)), "ojo")
        t.pon(t.bloque((s * 5.8, 9.0, -16.6), (2.6, 1.2, 2.9), 0.8, giro(z=-s * 16)), "piedra", 0.4)
    t.pon(t.tubo([(0, 10.6, -14), (0.6, 15.4, -12.6)], (1.5, 0.2)), "cristal")
    t.pon(t.tubo([(2.6, 10.4, -11), (4.4, 13.6, -9.8)], (1.1, 0.2)), "cristal")


def tortuga_pata(t):
    t.pon(t.tubo([(0, 1, 0), (0, -8.8, 0)], (5.9, 5.3)), "piel")
    t.pon(t.disco((0, -10.0, 0), 5.9, 1.5, 0.9), "piel", 0.8)
    t.pon(t.bloque((0, -2.6, -4.6), (4.2, 3.4, 1.8), 1.0), "piedra", 0.4)
    for x in (-3.4, 0, 3.4):
        t.pon(t.tubo([(x, -10.2, -4.6), (x * 1.15, -11.0, -7.6)], (1.35, 0.5)), "una")


# --- Cómo se arman ---------------------------------------------------------------------------------------------------------
#: escala: lo que crece la criatura; piezas: nombre -> (función, paleta, centro de su lienzo respecto a la articulación, dado de Java, dado de Bedrock)
#: monta: (pieza, papel, articulación, giro, tamaño). El papel dice cómo se mueve: Fiera.java y bedrock() lo entienden igual.
FIERAS = {
    "arana": {
        "escala": 1.7, "ancho": 3.4, "alto": 2.9,
        "piezas": {"cuerpo": (arana_cuerpo, ARANA, (0, -2, -3), 0.5, 1.0), "abdomen": (arana_abdomen, ARANA, (0, 4, 12), 0.75, 1.5), "pata": (arana_pata, ARANA, (12, -4, 0), 0.5, 1.0)},
        "monta": [("cuerpo", "cuerpo", (0, 21, 0), 0, 1), ("abdomen", "abdomen", (0, 22, 8), 0, 1)]
        + [("pata", f"pata{k}", (s * 7.0, 20.6, z), a if s > 0 else 180 - a, 1) for k, (s, z, a) in enumerate((s, z, a) for z, a in ((-6, 48), (-2, 17), (2, -15), (6, -46)) for s in (1, -1))],
    },
    "jabali": {
        "escala": 1.6, "ancho": 2.8, "alto": 3.2,
        "piezas": {"cuerpo": (jabali_cuerpo, JABALI, (0, 3, 3), 0.75, 1.5), "cabeza": (jabali_cabeza, JABALI, (0, 1, -9), 0.5, 1.0), "pata": (jabali_pata, JABALI, (0, -4, 0), 0.5, 1.0)},
        "monta": [("cuerpo", "cuerpo", (0, 22, 0), 0, 1), ("cabeza", "cabeza", (0, 23, -18), 0, 1)]
        + [("pata", f"pata{k}", (x, 16, z), 0, 1) for k, (x, z) in enumerate(((7, -9), (-7, -9), (6.4, 13), (-6.4, 13)))],
    },
    "tortuga": {
        "escala": 1.75, "ancho": 3.4, "alto": 3.4,
        "piezas": {"cuerpo": (tortuga_cuerpo, TORTUGA, (0, 8, 2), 0.75, 1.5), "cabeza": (tortuga_cabeza, TORTUGA, (0, 4, -9), 0.5, 1.0), "pata": (tortuga_pata, TORTUGA, (0, -4, 0), 0.5, 1.0)},
        "monta": [("cuerpo", "cuerpo", (0, 13, 0), 0, 1), ("cabeza", "cabeza", (0, 11.5, -19), 0, 1)]
        + [("pata", f"pata{k}", (x, 11.5, z), g, 1) for k, (x, z, g) in enumerate(((14, -13, -16), (-14, -13, 16), (14, 13, -164), (-14, 13, 164)))],
    },
}


def pieza(cual, nombre, dado=None):
    f, paleta, centro, fino, _ = FIERAS[cual]["piezas"][nombre]
    e = Escultura(dado=dado or fino)
    t = Taller(e, paleta, o=np.array((0, 24, 0)) - centro)
    f(t)
    return e.tallar(t.usada)


def entera(cual, k, caja, dado, lugar=(0, 0, 0)):
    """La criatura completa en una sola escultura."""
    q, e, usada = FIERAS[cual], Escultura(caja, dado), {}
    for i, (nombre, _, donde, a, _) in enumerate(q["monta"]):
        f, paleta, *_ = q["piezas"][nombre]
        t = Taller(e, paleta, f"{nombre}.", k, np.array(donde) * k + lugar, giro(y=a))
        t.usada = usada
        if nombre == "pata":
            t.clave = f"pata{i}."
        f(t)
    return e, usada


def fotos(d, giro_y=38):
    for cual in FIERAS:
        e, usada = entera(cual, 0.72, ((-26, 0, -34), (26, 34, 30)), 0.4)
        e.tallar(usada)
        e.foto(giro_y, 14, 10).save(d / f"{cual}.png")


# --- Cómo se mueven ---------------------------------------------------------------------------------------------------------
GESTOS = ("nada", "prepara", "ataca", "mareo", "esconde", "muere")
#: Lo que cambia en cada gesto, en grados y píxeles: alza el morro, hunde el cuerpo entre las patas, sube del suelo, vuelca de lado, tiembla,
#: brazos (levanta las patas de delante), pliega todas y encoge (las mete en el caparazón, de 0 a 1).
POSTURAS = {
    "arana": {"prepara": {"alza": 14, "hunde": -1, "brazos": 52}, "ataca": {"alza": -9, "hunde": 5, "brazos": -8}, "mareo": {"hunde": 7, "tiembla": 1}, "muere": {"hunde": 15, "pliega": 48, "alza": -4}},
    "jabali": {"prepara": {"alza": -7, "hunde": 2, "brazos": 0}, "ataca": {"alza": -11, "hunde": 1}, "mareo": {"hunde": 3, "tiembla": 1}, "muere": {"vuelca": 84, "sube": 11}},
    "tortuga": {"prepara": {"alza": 17, "sube": 2, "brazos": 26}, "ataca": {"alza": -5, "hunde": 3}, "mareo": {"hunde": 5, "tiembla": 1}, "esconde": {"hunde": 7.5, "encoge": 1}, "muere": {"hunde": 7.5, "encoge": 1, "alza": -5}},
}
MEDIDAS = ("alza", "hunde", "sube", "vuelca", "tiembla", "brazos", "pliega", "encoge")
#: Lo que se mete la cabeza al esconderse, en píxeles, y cuánto se encoge.
ADENTRO, MENGUA = (0, -1, 13), 0.55


def guion():
    """Lo que lee el juego: las piezas de cada criatura, dónde van y sus posturas."""
    return {n: {
        "escala": q["escala"], "ancho": q["ancho"], "alto": q["alto"],
        "piezas": [{"modelo": f"{CARPETA}/{n}_{p}", "papel": papel, "eje": list(eje), "giro": a, "centro": list(q["piezas"][p][2])} for p, papel, eje, a, _ in q["monta"]],
        "posturas": [[POSTURAS[n].get(g, {}).get(m, 0) for m in MEDIDAS] for g in GESTOS],
    } for n, q in FIERAS.items()}


# --- Trofeos -------------------------------------------------------------------------------------------------------------------
PEANA = {
    "madera": {"c": (112, 72, 42), "veta": True, "brillo": 0.25},
    "oscura": {"c": (74, 46, 28), "veta": True, "brillo": 0.25},
    "oro": {"c": (226, 172, 58), "metal": 0.7, "brillo": 0.6},
}
#: Cuánto se reduce la criatura y lo que se retrasa para que quepa entera.
TROFEOS = {"arana": (0.74, -0.5), "jabali": (0.66, 4.5), "tortuga": (0.64, 4.2)}


def trofeo(cual):
    k, atras = TROFEOS[cual]
    e, usada = entera(cual, k, ((-24, 0, -24), (24, 40, 24)), 0.75, (0, 8.2, atras))
    e.pon(e.bloque((0, 1.6, 0), (21.5, 1.7, 21.5), 0.9), "oscura")
    e.pon(e.bloque((0, 5.6, 0), (19.5, 2.9, 19.5), 1.2), "madera")
    e.pon(e.bloque((0, 3.7, 0), (20.4, 0.6, 20.4), 0.4), "oro")
    e.pon(e.bloque((0, 5.9, -19.6), (8.5, 1.7, 0.8), 0.4), "oro")
    return e.tallar({**usada, **PEANA})


# --- Bedrock --------------------------------------------------------------------------------------------------------------------
def cubos(cual, nombre, atlas, escala, lugar):
    return laminas(nombre, *pieza(cual, nombre, FIERAS[cual]["piezas"][nombre][4]).elementos((0, 24, 0)), atlas, escala, lugar)


def laminas(nombre, l, im, atlas, escala, lugar):
    """Las láminas de una pieza como cubos de Bedrock, donde la x va al revés que en Java. lugar: dónde cae el centro, en píxeles."""
    from generar_bedrock import r

    y0, k, salen = atlas.poner(nombre, im), im.width / 16, []
    for e in l:
        a, b = ([(v - 8) * escala for v in e[q]] for q in ("from", "to"))
        (cara, c), = e["faces"].items()
        u0, v0, u1, v1 = c["uv"]
        if cara in ("up", "down"):
            u0, v0, u1, v1 = u1, v1, u0, v0
        salen.append({"origin": [r(-lugar[0] - b[0]), r(lugar[1] + a[1]), r(lugar[2] + a[2])], "size": [r(b[i] - a[i]) for i in range(3)],
                      "uv": {cara: {"uv": [r(u0 * k), r(v0 * k + y0)], "uv_size": [r((u1 - u0) * k), r((v1 - v0) * k)]}}})
    return salen


def bedrock(cual):
    """Cada pieza cuelga de tres huesos: el que anda, el que la orienta y el que la levanta. Los giros son los de Fiera.java."""
    from generar_bedrock import BEDROCK, Atlas, P, entidad, geometria, guardar, r

    q, s, nombre = FIERAS[cual], FIERAS[cual]["escala"], f"fiera_{cual}"
    atlas, huesos, anima = Atlas(), [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "tronco", "parent": "todo", "pivot": [0, 0, 0]}], {}
    onda, paso = "math.sin(v.t * 344)", "v.anda * math.sin(v.t * 520 + {})"
    for p, papel, eje, a, _ in q["monta"]:
        c = q["piezas"][p][2]
        x, y, z = (v * s for v in eje)
        centro = np.array(eje) * s + np.array(c) * s
        pata = papel.startswith("pata")
        k = int(papel[4:]) if pata else 0
        g = {"pivot": [r(-x), r(y), r(z)]}
        huesos += [{"name": f"{papel}_anda", "parent": "todo" if pata else "tronco", **g}, {"name": f"{papel}_mira", "parent": f"{papel}_anda", "rotation": [0, r(-a), 0], **g},
                   {"name": papel, "parent": f"{papel}_mira", **g, "cubes": cubos(cual, p, atlas, s, centro)}]
        if papel == "abdomen":
            anima[f"{papel}_anda"] = {"rotation": ["2.5 * math.sin(v.t * 110)", f"3 * {paso.format(0)}", 0]}
        elif papel == "cabeza":
            anima[f"{papel}_anda"] = {"rotation": [f"-3 * math.sin(v.t * 110) + v.tiembla * 14 * math.cos(v.t * 344)", f"5 * math.sin(v.t * 70) * (1 - v.encoge) + v.tiembla * 22 * {onda}", 0],
                                      "position": [f"v.encoge * {r(-ADENTRO[0] * s)}", f"v.encoge * {r(ADENTRO[1] * s)}", f"v.encoge * {r(ADENTRO[2] * s)}"], "scale": f"1 - v.encoge * {r(1 - MENGUA)}"}
        elif pata:
            delante = "v.brazos" if k < 2 else "0"
            if cual == "arana":
                fase = 180 * ((k // 2 + k) % 2)
                anima[f"{papel}_anda"] = {"rotation": [0, f"-15 * {paso.format(fase)}", 0]}
                anima[papel] = {"rotation": [0, 0, f"{delante} + v.pliega + v.anda * 13 * math.max(0, math.cos(v.t * 520 + {fase}))"]}
            else:
                fase = 180 * (k in (1, 2))
                anima[f"{papel}_anda"] = {"rotation": [f"-28 * {paso.format(fase)} - {delante}", 0, 0], "scale": f"1 - v.encoge * {r(1 - MENGUA)}"}
    anima["todo"] = {"rotation": ["-v.alza", 0, f"v.vuelca + v.tiembla * 7 * {onda}"], "position": [0, f"v.sube * {s}", 0]}
    anima["tronco"] = {"position": [0, f"-v.hunde * {s} + 0.6 * math.sin(v.t * 110) + v.anda * 1.2 * math.abs(math.sin(v.t * 520))", 0]}
    print("Bedrock:", cual, sum(len(h.get("cubes", ())) for h in huesos), "láminas")
    guardar(BEDROCK / f"textures/entity/{nombre}/entera.png", atlas.imagen())
    guardar(BEDROCK / f"models/entity/{nombre}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria(f"{nombre}.entera", atlas.ancho, atlas.alto, huesos, (9, 7, 2.5))]})
    g, suaviza = P("gesto"), []
    for i, m in enumerate(MEDIDAS):
        va = " + ".join(f"({g} == {k}) * {POSTURAS[cual][n][m]}" for k, n in enumerate(GESTOS) if POSTURAS[cual].get(n, {}).get(m)) or "0"
        suaviza.append(f"v.{m} = v.{m} + ({va} - v.{m}) * math.min(1, q.delta_time * 9);")
    suaviza += ["v.anda = v.anda + (math.min(1, q.ground_speed * 0.6) - v.anda) * math.min(1, q.delta_time * 8);", f"v.t = v.t + q.delta_time * (1 + 0.9 * ({g} == 2));"]
    entidad(nombre, ["entera"], ["entera"], {"todo": {"geometry": "Geometry.entera", "materials": [{"*": "Material.default"}], "textures": ["Texture.entera"]}},
            animaciones={"vida": {"loop": True, "bones": anima}},
            scripts={"initialize": [f"v.{m} = 0;" for m in (*MEDIDAS, "anda", "t")], "pre_animation": suaviza, "animate": ["vida"]})


def main():
    if "--fotos" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--fotos") + 1])
        fotos(d)
        for n in FIERAS:
            trofeo(n).foto(32, 16, 8).save(d / f"trofeo_{n}.png")
        return
    for n, q in FIERAS.items():
        for p in q["piezas"]:
            print(n, p, *pieza(n, p).escribir(f"{CARPETA}/{n}_{p}"))
        print("trofeo", n, *trofeo(n).escribir(f"trofeo/{n}"))
        bedrock(n)
    (RES.parent.parent / "calvoscraft/fieras.json").write_text(json.dumps(guion(), separators=(",", ":"), ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
