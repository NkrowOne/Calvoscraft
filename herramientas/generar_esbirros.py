#!/usr/bin/env python3
"""Los tres jefes de la guardia del Rey Creeper: el Alcaide, la Saetera y el Verdugo.

Cada uno se esculpe por piezas (escultor.py), con el origen en su articulación, para poder moverlas. ESBIRROS dice dónde va cada una y de cuál cuelga.
Con --fotos CARPETA los dibuja enteros, junto a un jugador, sin abrir el juego.
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from escultor import Escultura, giro
from generar_fieras import HUESO, Taller, azar, mezcla

ORO = {"c": (236, 180, 60), "metal": 0.7, "brillo": 0.7}


# --- Dibujos ---------------------------------------------------------------------------------------------------------
def liso(a, b, lado=1.5, fuerza=0.24):
    return lambda x, y, z, g: mezcla(a, b, azar(x, y, z, lado * 2)) * (1 - fuerza / 2 + fuerza * azar(x, y, z, lado))[:, None]


def oxido(x, y, z, g):
    """Hierro viejo: gris, con manchas de óxido que caen."""
    t = np.sin(x * 0.55 + 1.3) + np.sin(z * 0.6 + y * 0.1) + 0.9 * np.sin(y * 0.33 + x * 0.2) + 1.5 * (azar(x, y * 0.4, z, 1.2) - 0.5)
    c = mezcla((112, 114, 122), (150, 84, 46), np.clip((t - 0.6) * 1.1, 0, 0.85))
    return c * (0.88 + 0.2 * azar(x, y, z, 1.4))[:, None]


def tablas(x, y, z, g):
    v = np.abs(np.sin(y * 0.5 + np.sin(x * 2.1) * 1.4 + np.floor(x / 3.6) * 2))
    c = mezcla((104, 68, 40), (142, 98, 58), v) * (0.88 + 0.2 * azar(x, y * 0.3, z, 0.9))[:, None]
    c[np.mod(x + 100, 3.6) < 0.5] *= 0.5
    return c


def tela(c1, c2, pliegues=0.9):
    def f(x, y, z, g):
        a = np.arctan2(z, x)
        return mezcla(c1, c2, 0.5 + 0.5 * np.sin(a * 8 * pliegues + y * 0.08)) * (0.92 + 0.12 * azar(x, y * 0.5, z, 1.0))[:, None]
    return f


def escudo(t, c, k, g=None, fondo="oro", cara="negro"):
    """El emblema de la guardia real: una placa con la cara del creeper hundida, mirando hacia delante. k: lo que mide cada cuadro de la cara."""
    x, y, z = c
    t.pon(t.bloque((x, y, z), (4.1 * k, 4.1 * k, 0.9), 0.5 * k, g), fondo)
    for u, v, a, b in ((-2, 1.2, 1, 1), (2, 1.2, 1, 1), (0, -0.8, 1, 1.3), (-1.5, -2, 0.5, 1.2), (1.5, -2, 0.5, 1.2)):
        t.tinta(t.bloque((x + u * k, y + v * k, z - 0.9), (a * k, b * k, 1.0), 0, g), cara)


def cadena(t, puntos, r=1.0, material="hierro"):
    """Eslabones que se cruzan de uno en uno."""
    from escultor import curva
    p = curva(puntos, 200)
    largo = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1))))
    n = max(2, int(largo[-1] / (r * 2.3)))
    for k in range(n):
        q = np.array([np.interp((k + 0.5) / n * largo[-1], largo, p[:, i]) for i in range(3)])
        q2 = np.array([np.interp(min(1, (k + 0.6) / n) * largo[-1], largo, p[:, i]) for i in range(3)])
        d = (q2 - q) / max(np.linalg.norm(q2 - q), 1e-6)
        a = np.cross(d, (0.3, 0.2, 1)); a /= np.linalg.norm(a)
        if k % 2:
            a = np.cross(d, a)
        e, f = d * r * 1.05, a * r * 0.75
        t.pon(t.tubo([q - e - f * 0.6, q - f, q + e - f * 0.6, q + e + f * 0.6, q + f, q - e + f * 0.6, q - e - f * 0.6], [r * 0.42] * 7), material)


# --- El Alcaide: manda sobre los zombis. Ancho y lento, con la puerta de una celda por escudo --------------------------
ALCAIDE = {
    "piel": {"c": (255, 255, 255), "dibujo": liso((86, 122, 104), (122, 152, 122), 1.4), "brillo": 0.08},
    "costura": {"c": (52, 62, 56)},
    "carne": {"c": (150, 74, 72), "brillo": 0.2},
    "hierro": {"c": (255, 255, 255), "dibujo": oxido, "metal": 0.35, "brillo": 0.4},
    "oscuro": {"c": (56, 58, 66), "metal": 0.4, "brillo": 0.4},
    "cuero": {"c": (94, 62, 42), "brillo": 0.15, "dibujo": lambda x, y, z, g: 0.88 + 0.2 * azar(x, y, z, 1.2)},
    "trapo": {"c": (255, 255, 255), "dibujo": tela((112, 58, 34), (164, 92, 46))},
    "tabla": {"c": (255, 255, 255), "dibujo": tablas},
    "negro": {"c": (24, 26, 28)},
    "diente": HUESO, "oro": ORO,
    "ojo": {"c": (255, 196, 48), "luz": True},
}


def alcaide_torso(t):
    t.pon(t.bola((0, 5, -0.5), (12.6, 10, 10.4)), "piel")                       # barriga
    t.pon(t.bola((0, 16, 1.6), (15.2, 9.4, 9.6)), "piel", 4)                    # pecho y joroba
    t.pon(t.bola((0, 21, 4.6), (11, 6, 7)), "piel", 3)
    # Peto a medio poner, sujeto con correas, y la barriga cosida.
    t.pon(t.bloque((0, 16.6, -5.4), (10.6, 5.4, 3.6), 2.4), "hierro", 0.8)
    for x in (-8.4, 8.4):
        for y in (13.2, 20):
            t.pon(t.bola((x, y, -9.0), 0.95), "oscuro")
    escudo(t, (0, 16.6, -9.4), 1.15)
    t.tinta(t.tubo([(-5, 10.4, -10), (-1, 6, -11), (2.4, 1.6, -11)], (0.6, 0.6, 0.6)), "costura")
    for k in range(5):
        q = k / 4
        x, y = -4.6 + 6.6 * q, 9.8 - 7.6 * q
        t.tinta(t.tubo([(x - 1.5, y - 1.2, -11), (x + 1.5, y + 1.2, -11)], (0.45, 0.45)), "costura")
    for s in (-1, 1):                                                              # hombreras
        g = giro(z=-s * 24)
        t.pon(t.bola((s * 14.2, 21, 1.4), (6.8, 4.8, 7), g), "hierro", 0.5)
        t.pon(t.bola((s * 15.4, 18.2, 1.4), (7, 2.4, 7.4), g), "oscuro", 0.4)
        for z in (-3, 1.4, 5.8):
            t.pon(t.tubo([(s * 15.2, 24, z), (s * 18, 29, z)], (1.5, 0.25)), "diente")
    t.pon(t.aro((0, 23.6, -3.2), 7.2, 1.5, giro(x=-24)), "oscuro")               # la argolla del cuello y su cadena rota
    cadena(t, [(3, 21.6, -10), (5.4, 16, -11.6), (5.8, 10.6, -12)], 1.15, "oscuro")
    # Cinturón, faldón y el manojo de llaves.
    t.pon(t.disco((0, -2.2, -0.4), 12.2, 1.9, 0.7), "cuero")
    t.pon(t.bloque((0, -2.2, -12.2), (3.2, 2.7, 1.2), 0.8), "oro")
    for k in range(12):
        a = 2 * math.pi * k / 12
        x, z = 10.6 * math.cos(a), 9.6 * math.sin(a)
        t.pon(t.bloque((x, -7.0 - (k % 3) * 0.8, z), (2.9, 4.6, 0.9), 0.4, giro(y=90 - math.degrees(a))), "trapo")
    t.pon(t.aro((-9.0, -6.0, -10.4), 3.0, 0.55, giro(x=90)), "oro")
    for dx, largo, m in ((-2.4, 6.4, "oro"), (0, 7.8, "hierro"), (2.4, 5.8, "oro")):
        x, y = -9.0 + dx, -8.4
        t.pon(t.tubo([(x, y, -11.2), (x + dx * 0.25, y - largo, -11.2)], (0.62, 0.62)), m)
        t.pon(t.bloque((x + dx * 0.25 + 1.0, y - largo + 0.8, -11.2), (1.1, 0.95, 0.5)), m)
        t.pon(t.aro((x, y, -11.2), 1.25, 0.5, giro(x=90)), m)


def alcaide_cabeza(t):
    t.pon(t.bloque((0, 5, -2), (7.4, 6.6, 7.2), 3), "piel")
    t.pon(t.bloque((0, 0.2, -4.4), (6.8, 3.2, 6), 2), "piel", 2)                 # mandíbula
    t.quita(t.bloque((0, 1.6, -10.6), (5, 1.3, 2.4), 0.3))
    t.tinta(t.bloque((0, 1.6, -9.4), (5.3, 1.6, 2.6)), "negro")
    for x, h, y in ((-4, 1, 0.4), (-1.8, 1.4, 0.4), (1.4, 0.9, 0.4), (4.2, 3.0, 0.4), (-3.0, -1, 2.8), (0, -1.2, 2.8), (2.8, -1, 2.8)):
        t.pon(t.tubo([(x, y - 0.4 * np.sign(h), -9.8), (x, y + h, -10)], (0.9, 0.4)), "diente")
    t.pon(t.bola((0, 4.4, -9.4), (1.5, 1.4, 1.3)), "piel", 0.6)
    for s in (-1, 1):
        t.quita(t.bola((s * 3.5, 6.4, -9.6), (2.0, 1.6, 1.8)))
        t.tinta(t.bola((s * 3.5, 6.4, -8.8), (2.4, 2.0, 2.0)), "negro")
        t.pon(t.tubo([(s * 7, 4.6, -1), (s * 9.4, 5.6, 0.4)], (1.9, 0.8)), "piel", 0.5)
    t.pon(t.bola((3.5, 6.4, -8.3), (1.5, 1.3, 1.0)), "ojo")
    t.pon(t.bola((-3.5, 6.4, -8.1), (0.8, 0.7, 0.8)), "ojo")
    # Casco de carcelero: un cubo de hierro con remaches y media reja levantada.
    t.pon(t.disco((0, 11.6, -1.6), 8.6, 4.0, 1.6), "hierro")
    t.pon(t.disco((0, 8.6, -1.6), 9.4, 0.95, 0.4), "oscuro")
    t.pon(t.disco((0, 15.4, -1.6), 6.6, 1.4, 0.8), "oscuro")
    for k in range(10):
        a = 2 * math.pi * k / 10
        t.pon(t.bola((9.2 * math.cos(a), 8.6, -1.6 + 9.2 * math.sin(a)), 0.8), "oro")
    t.pon(t.tubo([(0, 16, -1.6), (0, 21, -1.0)], (1.7, 0.3)), "diente")
    for x in (-6.4, -3.2, 0, 3.2, 6.4):
        t.pon(t.tubo([(x, 13.4, -9.4), (x, 10.4, -13.6)], (0.55, 0.55)), "oscuro")
    t.pon(t.tubo([(-7, 10.4, -13.6), (7, 10.4, -13.6)], (0.75, 0.75)), "oscuro")


def alcaide_brazo(t):
    t.pon(t.tubo([(0, 0, 0), (0, -9, 0.6)], (5.4, 4.6)), "piel")
    t.pon(t.tubo([(0, -9, 0.6), (0, -18.6, -1.4)], (4.6, 5.0)), "piel", 1.2)
    t.pon(t.disco((0, -15, -0.6), 5.9, 3.0, 0.9), "hierro")
    for y in (-12.4, -17.6):
        t.pon(t.disco((0, y, -0.6), 6.3, 0.7, 0.3), "oscuro")
    t.pon(t.bola((0, -21.6, -1.8), (4.8, 4.2, 4.8)), "piel", 1)
    for k in range(4):
        z = -4.6 + 2.2 * k
        t.pon(t.bola((2.6, -23.2, z), (2.2, 2.0, 1.25)), "piel", 0.3)
        t.pon(t.bola((-2.6, -23.2, z), (2.2, 2.0, 1.25)), "piel", 0.3)


def alcaide_pierna(t):
    t.pon(t.tubo([(0, 0, 0), (0, -8, -0.4)], (6, 5.2)), "trapo")
    t.pon(t.disco((0, -10, 0), 5.4, 3.4, 1), "hierro")
    t.pon(t.bola((0, -6.6, -4.6), (3.4, 3.2, 2.0)), "oscuro")
    t.pon(t.bloque((0, -13.6, -2), (5.2, 2.2, 7), 1.8), "cuero")
    t.pon(t.bloque((0, -13.4, -7), (4.6, 2.0, 2.4), 1.4), "hierro")


def alcaide_puerta(t):
    """La puerta de una celda, con su ventanuco enrejado."""
    t.pon(t.bloque((0, 0, 0), (10.8, 16.4, 1.7), 0.5), "tabla")
    t.quita(t.bloque((0, 8.0, 0), (5, 4, 4)))
    for x in (-3.4, 0, 3.4):
        t.pon(t.tubo([(x, 3.6, 0), (x, 12.4, 0)], (0.75, 0.75)), "oscuro")
    for y in (3.6, 12.4):
        t.pon(t.bloque((0, y, 0), (6, 0.9, 2.3), 0.3), "hierro")
    for x in (-5.6, 5.6):
        t.pon(t.bloque((x, 8, 0), (0.9, 5.3, 2.3), 0.3), "hierro")
    for y in (-13, -2.4, 15):
        t.pon(t.bloque((0, y, 0), (11.6, 1.4, 2.3), 0.4), "hierro")
        for x in (-9.6, -4.8, 0, 4.8, 9.6):
            t.pon(t.bola((x, y, -2.4), 0.95), "oro")
    escudo(t, (0, -7.8, -2.2), 1.1)
    t.pon(t.aro((7.6, -6.6, -3), 1.8, 0.55, giro(x=90)), "oscuro")
    for k, (x, y) in enumerate(((-7, 1), (8, -9.6), (-8.4, -10))):               # flechas clavadas
        t.pon(t.tubo([(x, y, -1), (x - 1.4, y + 1.2, -8)], (0.5, 0.5)), "diente")


def alcaide_bola(t):
    """El grillete: mango, cadena y una bola de presidiario con púas. El origen es la mano."""
    t.pon(t.tubo([(0, 0, 5.4), (0, 0, -7)], (1.25, 1.25)), "cuero")
    t.pon(t.bola((0, 0, 5.8), 1.9), "oro")
    t.pon(t.disco((0, 0, -7.2), 1.9, 1.2, 0.3, giro(x=90)), "oscuro")
    cadena(t, [(0, 0, -8.6), (0, -1.4, -11.4), (0, -5, -12.6)], 1.25, "oscuro")
    c = np.array((0, -13.4, -12.8))
    t.pon(t.bola(c, 7.4), "hierro")
    t.pon(t.aro(c, 7.3, 0.9), "oscuro")
    for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0.7, 0.7, 0), (-0.7, 0.7, 0), (0, 0.7, 0.7), (0, 0.7, -0.7), (0.7, -0.6, 0.4), (-0.7, -0.6, -0.4), (0.6, 0, -0.75), (-0.6, 0, -0.75), (0.6, 0, 0.75), (-0.6, 0, 0.75), (0, -0.7, -0.7)):
        d = np.array(d) / np.linalg.norm(d)
        t.pon(t.tubo([c + d * 6.4, c + d * 10.4], (1.7, 0.25)), "diente")


# --- La Saetera: manda sobre los arqueros. Alta y delgada, no deja que se le acerquen -----------------------------------
SAETERA = {
    "hueso": {"c": (255, 255, 255), "dibujo": liso((214, 204, 178), (240, 234, 214), 1.2, 0.16), "brillo": 0.25},
    "negro": {"c": (22, 20, 32)},
    "capa": {"c": (255, 255, 255), "dibujo": tela((30, 44, 92), (56, 80, 146))},
    "ribete": {"c": (198, 206, 226), "metal": 0.5, "brillo": 0.5},
    "cuero": {"c": (74, 52, 50), "brillo": 0.2, "dibujo": lambda x, y, z, g: 0.88 + 0.2 * azar(x, y, z, 1.2)},
    "madera": {"c": (78, 44, 40), "brillo": 0.35, "veta": True},
    "cuerda": {"c": (226, 232, 240)},
    "pluma": {"c": (206, 58, 70), "dibujo": lambda x, y, z, g: 0.8 + 0.3 * azar(x, y * 2, z, 0.8)},
    "hierro": {"c": (150, 156, 170), "metal": 0.6, "brillo": 0.6}, "oro": ORO,
    "ojo": {"c": (124, 214, 255), "luz": True},
}


def saetera_torso(t):
    t.pon(t.tubo([(0, -1, 0.6), (0, 8, 1.6), (0, 18, 1.4)], (1.9, 1.7, 1.9)), "hueso")   # la columna
    t.pon(t.bola((0, -0.6, 0.6), (5.6, 2.8, 3.6)), "hueso", 0.8)
    for k in range(5):                                                              # costillas que asoman bajo el corpiño
        y, r = 7.4 + k * 2.5, 5.0 + k * 0.55
        for s in (-1, 1):
            t.pon(t.tubo([(0, y + 1, 2.6), (s * r, y + 0.6, 1.4), (s * r * 0.92, y - 0.4, -2.4), (s * 1.0, y - 0.9, -4.4)], (0.9, 0.95, 0.9, 0.75)), "hueso")
    t.pon(t.tubo([(0, 6.6, -4.4), (0, 17.6, -4.4)], (1.1, 1.3)), "hueso")
    t.pon(t.bloque((0, 13.2, 0), (6.7, 3.4, 4.9), 2.2), "cuero", 0.3)
    escudo(t, (0, 13.6, -5.6), 0.75)
    t.pon(t.tubo([(-8, 18.4, 0.6), (0, 19, -1.6), (8, 18.4, 0.6)], (1.5, 1.2, 1.5)), "hueso")
    t.pon(t.tubo([(6.4, 18, -4.6), (0, 10.6, -5.8), (-6.0, 3.6, -4.4)], (0.95, 0.95, 0.95)), "cuero")  # la correa del carcaj
    # Cinturón y faldón partido en jirones.
    t.pon(t.disco((0, 2.8, 0.4), 5.9, 1.3, 0.5), "cuero")
    t.pon(t.bola((0, 2.8, -5.6), (1.6, 1.7, 0.8)), "oro")
    for k in range(11):
        a = 2 * math.pi * (k + 0.5) / 11
        if abs(math.degrees(a) - 270) < 20:
            continue
        x, z, l = math.cos(a), math.sin(a), (13, 9.6, 11.6)[k % 3]
        t.pon(t.tubo([(x * 5, 2.4, z * 4.4 + 0.4), (x * 7.0, 2.4 - l * 0.6, z * 6.4 + 0.6), (x * 8.0, 2.4 - l, z * 7.4 + 1)], (1.9, 1.8, 0.4)), "capa", 0.7)
    # La capa, por detrás, hasta media pierna y con el bajo roto.
    for k in range(9):
        u = -1 + 2 * k / 8
        l = (25, 19, 23)[k % 3]
        t.pon(t.tubo([(u * 7.0, 18.6, 3.0 + 1.4 * (1 - u * u)), (u * 9.2, 7, 6.6 + 1.2 * (1 - u * u)), (u * 11.0, 18 - l, 9.0 + 1.4 * (1 - u * u)), (u * 11.6, 14.4 - l, 9.6 + 1.2 * (1 - u * u))], (1.6, 1.8, 1.7, 0.3)), "capa", 1.4)
    t.pon(t.bola((0, 19.4, 0.8), (8.6, 2.8, 5.6)), "capa", 0.8)
    t.pon(t.bola((0, 18.4, -4.8), (1.7, 1.7, 0.9)), "oro")
    for s in (-1, 1):
        t.pon(t.bola((s * 8.2, 19.0, 0.6), (3.8, 2.7, 4.2), giro(z=-s * 18)), "hierro", 0.3)
        t.pon(t.tubo([(s * 9, 20.6, 0.6), (s * 12, 24.6, 1.4)], (1.2, 0.25)), "hierro")
    # El carcaj, lleno.
    a, b = np.array((-3.4, 5, 10.4)), np.array((6.4, 21.6, 9.4))
    t.pon(t.tubo([a, b], (2.9, 3.5)), "cuero")
    u = (b - a) / np.linalg.norm(b - a)
    t.pon(t.tubo([b - u * 1.2, b - u * 0.2], (3.9, 3.9)), "oro")
    for dx, dz, l in ((0, 0, 11), (1.9, 0.6, 9.4), (-1.9, -0.4, 9.8), (0.6, 1.9, 8.8), (-0.6, -1.9, 10.4)):
        p = b + np.array((dx, 0, dz))
        q = p + (u + np.array((dx, 0, dz)) * 0.04) * l
        t.pon(t.tubo([p, q], (0.5, 0.5)), "madera")
        t.pon(t.tubo([q - u * 4, q - u * 1.6, q], (0.5, 1.6, 1.1)), "pluma")


def saetera_cabeza(t):
    # La capucha, con el pico hacia atrás, y dentro la calavera.
    t.pon(t.bola((0, 6.4, 0.4), (7.6, 8.0, 7.6)), "capa")
    t.pon(t.tubo([(0, 11.4, 2), (0, 14, 6.4), (0, 12.4, 11)], (4.2, 2.6, 0.5)), "capa", 2)
    t.pon(t.tubo([(0, 0.6, 1.6), (0, -2, 1.4)], (5.4, 6.4)), "capa", 1.6)
    t.quita(t.bola((0, 5.0, -6.8), (5.4, 6.8, 5.4)))
    t.tinta(t.bola((0, 5.0, -5.6), (5.7, 7.1, 6.0)), "negro")
    borde = [(5.7 * math.sin(a), 5.2 + 7.2 * math.cos(a), -5.0 + 1.6 * abs(math.sin(a)) - 1.5 * math.cos(a)) for a in np.linspace(-2.5, 2.5, 22)]
    t.pon(t.tubo(borde, [0.8] * len(borde)), "ribete")
    t.pon(t.bola((0, 6.6, -2.6), (4.7, 4.6, 4.4)), "hueso")
    t.pon(t.bloque((0, 2.6, -4.2), (2.9, 2.4, 2.4), 1.0), "hueso", 0.8)
    for s in (-1, 1):
        t.pon(t.bola((s * 3.0, 4.4, -5.0), (1.4, 1.0, 1.4)), "hueso", 0.6)
        t.quita(t.bola((s * 2.1, 6.3, -7.0), (1.55, 1.45, 2.0)))
        t.tinta(t.bola((s * 2.1, 6.3, -6.2), (1.9, 1.8, 2.2)), "negro")
        t.pon(t.bola((s * 2.1, 6.2, -5.7), (1.05, 0.95, 0.9)), "ojo")
    t.quita(t.bola((0, 4.2, -7.2), (0.6, 0.9, 0.9)))
    t.tinta(t.bloque((0, 2.4, -6.6), (2.7, 0.35, 1.2)), "negro")
    for x in (-1.8, -0.6, 0.6, 1.8):
        t.tinta(t.bloque((x, 2.4, -6.6), (0.25, 1.1, 1.2)), "negro")
    # Diadema de capitana.
    t.pon(t.bola((0, 12.0, -5.8), (1.4, 1.7, 0.9)), "oro")


def saetera_brazo(t):
    t.pon(t.bola((0, 0, 0), 2.2), "hueso")
    t.pon(t.tubo([(0, 0, 0), (0, -5, 0.2), (0, -11, 0)], (1.6, 1.25, 1.8)), "hueso")
    for x in (-0.95, 0.95):
        t.pon(t.tubo([(x, -11.4, 0), (x * 1.2, -20.6, -0.6)], (0.95, 0.9)), "hueso")
    t.pon(t.tubo([(0, -13.2, 0), (0, -18.6, -0.4)], (2.6, 2.1)), "cuero")
    for y in (-13.4, -18.4):
        t.pon(t.disco((0, y, -0.2), 2.75, 0.5, 0.2), "ribete")
    t.pon(t.bola((0, -21.6, -0.8), (1.9, 1.7, 2.0)), "hueso", 0.4)
    for k in range(4):
        z = -2.6 + 1.25 * k
        t.pon(t.tubo([(0.6, -22.4, z), (1.0, -24.2, z), (-0.8, -24.8, z)], (0.62, 0.58, 0.45)), "hueso")


def saetera_pierna(t):
    t.pon(t.bola((0, 0, 0), 2.0), "hueso")
    t.pon(t.tubo([(0, 0, 0), (0, -9.4, -0.6)], (1.7, 1.6)), "hueso")
    t.pon(t.bola((0, -10, -1.0), (2.2, 2.2, 2.2)), "hierro")
    t.pon(t.tubo([(0, -10.6, -0.4), (0, -20, 0.4)], (2.3, 2.0)), "cuero")
    t.pon(t.disco((0, -12, -0.2), 2.9, 0.7, 0.3), "ribete")
    t.pon(t.bloque((0, -21.4, -1.4), (2.1, 1.5, 4.2), 1.1), "cuero")
    t.pon(t.tubo([(0, -21.6, -4.6), (0, -22.2, -7.6)], (1.3, 0.3)), "hierro")


def saetera_arco(t):
    """Un arco más alto que ella, con una flecha puesta. Origen, en la mano; la flecha apunta hacia delante."""
    palo = [(0, 23, 5.6), (0, 20.6, 1.4), (0, 14, -2.6), (0, 6, -1.6), (0, 0, 0), (0, -6, -1.6), (0, -14, -2.6), (0, -20.6, 1.4), (0, -23, 5.6)]
    t.pon(t.tubo(palo, (0.7, 1.1, 1.5, 1.6, 1.5, 1.6, 1.5, 1.1, 0.7)), "madera")
    t.pon(t.tubo([(0, 3, -0.8), (0, -3, -0.8)], (1.9, 1.9)), "cuero")
    for s in (-1, 1):
        t.pon(t.bola((0, s * 23, 5.8), 1.3), "oro")
        for y, z in ((6.4, -1.8), (14, -2.6), (19.4, 0.4)):
            t.pon(t.bola((0, s * y, z), (1.95, 0.8, 1.95)), "oro")
        t.pon(t.tubo([(0, s * 14, -3.6), (0, s * 17, -6.8)], (1.0, 0.2)), "hueso")
        t.pon(t.tubo([(0, s * 22.8, 5.8), (0, 0, 6.6)], (0.36, 0.36)), "cuerda")
    t.pon(t.tubo([(0, 0.8, 7), (0, 0.8, -12)], (0.6, 0.6)), "madera")
    for s in (-1, 1):
        t.pon(t.tubo([(0, 0.8, -17.4), (0, 0.8 + s * 2.4, -11.8)], (0.4, 0.75)), "hierro")
    t.pon(t.tubo([(0, 0.8, -17), (0, 0.8, -12)], (0.5, 1.4)), "hierro")
    t.pon(t.tubo([(0, 0.8, 7), (0, 0.8, 4.6), (0, 0.8, 2)], (1.0, 1.5, 0.5)), "pluma")


# --- El Verdugo: manda sobre la guardia real. Rápido y de golpes muy abiertos --------------------------------------------
VERDUGO = {
    "piel": {"c": (255, 255, 255), "dibujo": liso((140, 146, 150), (172, 176, 174), 1.4, 0.16), "brillo": 0.14},
    "cicatriz": {"c": (112, 88, 96)},
    "capucha": {"c": (54, 36, 44), "brillo": 0.18, "dibujo": lambda x, y, z, g: 0.82 + 0.34 * azar(x, y * 0.5, z, 1.2)},
    "cuero": {"c": (84, 52, 40), "brillo": 0.2, "dibujo": lambda x, y, z, g: 0.88 + 0.2 * azar(x, y, z, 1.2)},
    "tela": {"c": (255, 255, 255), "dibujo": tela((116, 18, 30), (178, 34, 44))},
    "hierro": {"c": (70, 72, 84), "metal": 0.6, "brillo": 0.6},
    "filo": {"c": (206, 212, 222), "metal": 0.5, "brillo": 0.9},
    "acero": {"c": (112, 116, 130), "metal": 0.6, "brillo": 0.6, "dibujo": lambda x, y, z, g: 0.9 + 0.16 * azar(x, y, z, 1.2)},
    "madera": {"c": (70, 46, 34), "veta": True, "brillo": 0.2},
    "negro": {"c": (18, 14, 18)}, "pincho": HUESO, "oro": ORO,
    "ojo": {"c": (255, 58, 44), "luz": True},
}


def verdugo_torso(t):
    t.pon(t.bola((0, 14.6, 0.4), (11.6, 7.6, 6.6)), "piel")
    t.pon(t.bola((0, 5, 0), (7.6, 8.4, 5.4)), "piel", 4)
    for s in (-1, 1):
        t.pon(t.bola((s * 4.6, 15.4, -4.6), (5.0, 3.9, 2.9)), "piel", 0.7)           # pectorales
        t.pon(t.bola((s * 6.4, 20.4, 1.4), (5.4, 3.4, 4.2)), "piel", 2)               # trapecio
        for y in (9.4, 6.2, 3.0):                                                     # abdominales
            t.pon(t.bola((s * 2.1, y, -4.9), (2.1, 1.55, 1.3)), "piel", 0.4)
    t.tinta(t.tubo([(-7.6, 18, -7), (-3, 11, -8)], (0.5, 0.5)), "cicatriz")
    t.tinta(t.tubo([(-5.2, 18.6, -7), (-1.4, 12.4, -8)], (0.4, 0.4)), "cicatriz")
    # Correa cruzada con la insignia, y una hombrera con pinchos solo en un lado.
    t.pon(t.tubo([(9.4, 20.4, -2.6), (4.6, 14.6, -7.7), (-1.2, 8.6, -6.9), (-7.4, 2.4, -3.6)], (1.35, 1.35, 1.35, 1.35)), "cuero")
    t.pon(t.tubo([(9.4, 20.4, 2), (3, 14, 7.2), (-7.4, 2.4, 4.2)], (1.35, 1.35, 1.35)), "cuero")
    escudo(t, (3.4, 13.4, -9.0), 0.9, fondo="hierro", cara="ojo")
    g = giro(z=-26)
    t.pon(t.bola((12.6, 19.6, 0.4), (6.2, 4.6, 6.2), g), "hierro", 0.4)
    t.pon(t.bola((13.8, 17.0, 0.4), (6.4, 2.2, 6.6), g), "oro", 0.3)
    for z in (-3.2, 0.4, 4):
        t.pon(t.tubo([(13.4, 22, z), (16.6, 27.4, z * 1.2)], (1.5, 0.25)), "pincho")
    # Cinturón ancho, faldón y taparrabos con el emblema.
    t.pon(t.disco((0, -0.8, 0), 8.2, 2.2, 0.8), "cuero")
    for x in (-5.6, 5.6):
        t.pon(t.bola((x, -0.8, -6.3), (1.1, 1.1, 0.8)), "oro")
    t.pon(t.bloque((0, -0.8, -8.0), (3.0, 2.5, 0.9), 0.7), "oro")
    for k in range(10):
        a = 2 * math.pi * (k + 0.5) / 10
        x, z = math.cos(a), math.sin(a)
        t.pon(t.bloque((x * 7.8, -6 - (k % 2) * 1.2, z * 7.0), (2.6, 4.4, 0.8), 0.4, giro(y=90 - math.degrees(a))), "cuero")
    t.pon(t.bloque((0, -8.4, -8.0), (4.2, 7.4, 0.8), 0.4), "tela")
    t.pon(t.bloque((0, -15.2, -8.0), (4.2, 0.7, 1.0), 0.2), "oro")
    escudo(t, (0, -8.0, -8.9), 0.85)


def verdugo_cabeza(t):
    # Capucha de verdugo: en punta, con las cuencas recortadas y el faldón sobre los hombros.
    t.pon(t.bola((0, 5, -0.6), (6.0, 6.8, 6.2)), "capucha")
    t.pon(t.tubo([(0, 9, 0), (0, 14.4, 1.0), (0.6, 18.6, 3.4)], (4.8, 2.5, 0.4)), "capucha", 2)
    t.pon(t.tubo([(0, 1.6, 0), (0, -2.4, 0)], (5.4, 7.0)), "capucha", 1.6)
    for k in range(12):
        a = 2 * math.pi * k / 12
        t.pon(t.tubo([(6 * math.cos(a), -2.2, 6 * math.sin(a)), (8.2 * math.cos(a), -5.0 - (k % 2) * 1.6, 7.4 * math.sin(a))], (1.6, 0.4)), "capucha", 0.8)
    t.pon(t.bola((0, 3.4, -6.0), (1.5, 1.5, 1.2)), "capucha", 1)
    for s in (-1, 1):
        t.quita(t.bola((s * 2.7, 5.8, -6.8), (1.75, 1.25, 1.6), giro(z=s * 18)))
        t.tinta(t.bola((s * 2.7, 5.8, -6.0), (2.1, 1.6, 1.8), giro(z=s * 18)), "negro")
        t.pon(t.bola((s * 2.5, 5.7, -5.4), (1.15, 0.8, 0.8)), "ojo")
        t.pon(t.tubo([(s * 1.0, 6.8, -6.8), (s * 4.8, 8.6, -5.4)], (0.85, 0.7)), "capucha", 0.3)
    for k in range(5):                                                              # la boca, cosida con alambre
        x = -2.4 + 1.2 * k
        t.pon(t.tubo([(x, 0.2, -6.4), (x, 2.0, -6.5)], (0.35, 0.35)), "filo")
    t.pon(t.aro((0, -0.9, 0), 6.6, 0.85), "hierro")
    t.pon(t.bola((0, -1.2, -6.9), (1.4, 1.5, 0.8)), "oro")


def verdugo_brazo(t):
    t.pon(t.bola((0, -0.6, 0), (4.4, 4.6, 4.6)), "piel")
    t.pon(t.tubo([(0, -1, 0), (0, -5.6, -0.4), (0, -10, 0)], (3.6, 3.9, 2.8)), "piel", 1)
    t.pon(t.tubo([(0, -10, 0), (0, -13.6, -0.2), (0, -18.4, -0.8)], (2.9, 3.5, 2.4)), "piel", 0.8)
    t.pon(t.tubo([(0, -13.4, -0.2), (0, -18, -0.7)], (4.0, 3.2)), "cuero")
    for y in (-13.0, -15.6, -18.2):
        t.pon(t.disco((0, y, -0.4), 3.9 - (abs(y) - 13) * 0.1, 0.55, 0.2), "hierro")
    t.pon(t.bola((0, -20.6, -1), (2.9, 2.7, 3.1)), "piel", 0.6)
    for k in range(4):
        z = -3.6 + 1.7 * k
        t.pon(t.tubo([(1.6, -21.4, z), (1.6, -23.6, z), (-1.4, -24, z)], (1.1, 1.05, 0.9)), "piel", 0.2)


def verdugo_pierna(t):
    t.pon(t.tubo([(0, 0, 0), (0, -8.6, -0.8)], (4.6, 3.7)), "tela")
    t.pon(t.tubo([(0, -9.6, -0.6), (0, -17, 0.2)], (3.9, 3.2)), "cuero", 0.4)
    t.pon(t.bola((0, -9.2, -3.6), (2.9, 3.1, 1.7)), "hierro")
    t.pon(t.tubo([(0, -9.2, -4.8), (0, -8.6, -7.8)], (1.0, 0.2)), "pincho")
    for y in (-12.6, -15.4):
        t.pon(t.disco((0, y, -0.2), 4.1, 0.55, 0.2), "hierro")
    t.pon(t.bloque((0, -19.2, -1.8), (3.6, 1.9, 5.6), 1.4), "cuero")
    t.pon(t.bloque((0, -19.4, -6.0), (3.1, 1.5, 1.7), 1.0), "hierro")


def verdugo_hacha(t):
    """Hacha de dos filos. El origen es la mano; el mango va de arriba abajo y los filos, delante y detrás."""
    t.pon(t.tubo([(0, -11, 0), (0, 27, 0)], (1.25, 1.25)), "madera")
    for y in (-10, -4.4, 4.4, 14):
        t.pon(t.disco((0, y, 0), 1.9, 0.6, 0.2), "oro")
    t.pon(t.tubo([(0, -4, 0), (0, 4, 0)], (1.65, 1.65)), "cuero")
    t.pon(t.tubo([(0, -11, 0), (0, -14.6, 0)], (1.8, 0.25)), "filo")
    t.pon(t.bloque((0, 21, 0), (2.3, 4.0, 3.2), 0.8), "hierro")
    t.pon(t.tubo([(0, 25, 0), (0, 31, 0)], (1.9, 0.25)), "filo")
    y0 = 21
    q = t.e.p - np.array(t.o, np.float32)
    q = (q @ t.g.astype(np.float32)) / t.k
    x, y, z = q[..., 0], q[..., 1] - y0, np.abs(q[..., 2])
    # Media luna: dentro de un círculo grande y fuera de dos que le muerden arriba y abajo.
    fuera = np.hypot(y, z - 4.6) - 12.2
    for s in (-1, 1):
        fuera = np.maximum(fuera, 8.0 - np.hypot(y - s * 11.4, z - 3.4))
    fuera = np.maximum(fuera, 1.0 - z)
    borde = np.hypot(y, z - 4.6)
    grueso = np.clip((12.5 - borde) * 0.42, 0.3, 1.6)
    d = np.maximum(fuera, np.abs(x) - grueso) * t.k * 0.9
    t.pon(d.astype(np.float32), "acero")
    t.e.tinta(np.maximum(d, (10.0 - borde) * t.k).astype(np.float32), t._m("filo"))
    t.pon(t.bola((-2.4, 21, 0), (0.9, 1.9, 1.9)), "oro")
    t.pon(t.bola((2.4, 21, 0), (0.9, 1.9, 1.9)), "oro")


# --- Cómo se arman ---------------------------------------------------------------------------------------------------------
#: piezas: nombre -> (función, centro de su lienzo respecto a la articulación, dado de Java, dado de Bedrock)
#: monta: papel -> (pieza, de cuál cuelga, articulación respecto a ella, giro en reposo x, y, z)
ESBIRROS = {
    "alcaide": {
        "nombre": "El Alcaide", "escala": 1.75, "paleta": ALCAIDE,
        "piezas": {"torso": (alcaide_torso, (0, 8, 0), 0.5, 1.5), "cabeza": (alcaide_cabeza, (0, 8, -2), 0.5, 1.0), "brazo": (alcaide_brazo, (0, -12, 0), 0.5, 1.0),
                   "pierna": (alcaide_pierna, (0, -7, -1), 0.5, 1.0), "puerta": (alcaide_puerta, (0, 0, 0), 0.5, 1.0), "bola": (alcaide_bola, (0, -8, -8), 0.5, 1.0)},
        "monta": {"torso": ("torso", None, (0, 18, 0), (0, 0, 0)), "cabeza": ("cabeza", "torso", (0, 24.6, -6), (0, 0, 0)),
                  "derecho": ("brazo", "torso", (-16.4, 17, 0.6), (62, 0, -14)), "izquierdo": ("brazo", "torso", (16.4, 17, 0.6), (46, 0, 8)),
                  "pierna0": ("pierna", None, (7, 15.6, 0), (0, -8, 0)), "pierna1": ("pierna", None, (-7, 15.6, 0), (0, 8, 0)),
                  "bola": ("bola", "derecho", (0, -22, -1.6), (-58, 0, 10)), "puerta": ("puerta", "izquierdo", (0, -19, -8.4), (-46, -10, 0))},
    },
    "saetera": {
        "nombre": "La Saetera", "escala": 1.7, "paleta": SAETERA,
        "piezas": {"torso": (saetera_torso, (0, 10, 4), 0.5, 1.0), "cabeza": (saetera_cabeza, (0, 6, 2), 0.5, 1.0), "brazo": (saetera_brazo, (0, -12, 0), 0.5, 1.0),
                   "pierna": (saetera_pierna, (0, -11, -1), 0.5, 1.0), "arco": (saetera_arco, (0, 0, -3), 0.5, 1.0)},
        "monta": {"torso": ("torso", None, (0, 24, 0), (0, 0, 0)), "cabeza": ("cabeza", "torso", (0, 21.4, -1), (0, 0, 0)),
                  "derecho": ("brazo", "torso", (-9.6, 18, 0.4), (22, 0, -10)), "izquierdo": ("brazo", "torso", (9.6, 18, 0.4), (62, 0, 14)),
                  "pierna0": ("pierna", None, (3.4, 23, 0.4), (4, -8, 3)), "pierna1": ("pierna", None, (-3.4, 23, 0.4), (-4, 8, -3)),
                  "arco": ("arco", "izquierdo", (0, -23, -0.8), (-62, 0, -8))},
    },
    "verdugo": {
        "nombre": "El Verdugo", "escala": 1.75, "paleta": VERDUGO,
        "piezas": {"torso": (verdugo_torso, (0, 5, 0), 0.5, 1.0), "cabeza": (verdugo_cabeza, (0, 6, 0), 0.5, 1.0), "brazo": (verdugo_brazo, (0, -11, 0), 0.5, 1.0),
                   "pierna": (verdugo_pierna, (0, -10, -1), 0.5, 1.0), "hacha": (verdugo_hacha, (0, 8, 0), 0.5, 1.0)},
        "monta": {"torso": ("torso", None, (0, 21.4, 0), (0, 0, 0)), "cabeza": ("cabeza", "torso", (0, 23.4, -1.6), (0, 0, 0)),
                  "derecho": ("brazo", "torso", (-12.6, 17.4, 0.4), (40, 0, -20)), "izquierdo": ("brazo", "torso", (12.6, 17.4, 0.4), (-6, 0, 12)),
                  "pierna0": ("pierna", None, (4.8, 21, 0), (3, -10, 4)), "pierna1": ("pierna", None, (-4.8, 21, 0), (-3, 10, -4)),
                  "hacha": ("hacha", "derecho", (0, -22.6, -1.2), (-46, 62, 16))},
    },
}


def lugares(cual, postura=None):
    """papel -> (origen, giro) de cada pieza, con las que cuelgan de otras ya colocadas."""
    salen = {}
    for papel, (_, de, donde, g) in ESBIRROS[cual]["monta"].items():
        o, m = salen[de] if de else (np.zeros(3), np.eye(3))
        g = np.array(g, float) + np.array((postura or {}).get(papel, (0, 0, 0)), float)
        salen[papel] = (o + m @ np.array(donde, float), m @ giro(*g))
    return salen


def entera(cual, k, caja, dado, postura=None):
    q, e, usada = ESBIRROS[cual], Escultura(caja, dado), {}
    for papel, (o, m) in lugares(cual, postura).items():
        t = Taller(e, q["paleta"], papel + ".", k, o * k, m)
        t.usada = usada
        q["piezas"][q["monta"][papel][0]][0](t)
    return e, usada


def pieza(cual, nombre, dado=None):
    f, centro, fino, _ = ESBIRROS[cual]["piezas"][nombre]
    e = Escultura(dado=dado or fino)
    t = Taller(e, ESBIRROS[cual]["paleta"], o=np.array((0, 24, 0)) - np.array(centro))
    f(t)
    return e.tallar(t.usada)


FONDO = (138, 178, 232)


def recortada(e, giro_y, alto, t):
    """La foto sin fondo, con los bordes suaves."""
    im = np.asarray(e.foto(giro_y, alto, t))
    a = np.where((im == FONDO).all(-1), 0, 255).astype(np.uint8)
    q = Image.fromarray(np.dstack((im, a))).convert("RGBa")
    return q.resize((q.width // 2, q.height // 2), Image.LANCZOS).convert("RGBA")


def fotos(d, cuales, giro_y=28, dado=0.4):
    for cual in cuales:
        e, usada = entera(cual, 0.86, ((-34, 0, -34), (34, 62, 24)), dado)
        e.tallar(usada)
        recortada(e, giro_y, 6, 20).save(d / f"{cual}.png")


if __name__ == "__main__":
    if "--fotos" in sys.argv:
        k = sys.argv.index("--fotos")
        fotos(Path(sys.argv[k + 1]), sys.argv[k + 2:] or list(ESBIRROS))
