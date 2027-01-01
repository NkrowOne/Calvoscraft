#!/usr/bin/env python3
"""La casita de los pomelos y el globo de la abeja: los modelos que van encima de los bloques de ciudad/casita.py, que dice dónde está cada uno.

  python3 esculpir_casita.py [piezas sueltas] [--fotos carpeta]

Miran hacia z negativa. Aquí se mide en bloques: `Pieza` los pasa a las unidades del modelo según su escala, la misma que lleva en casita.py.
Son piezas quietas, menos la abeja y sus alas, que mueve Comercios.java (modos «flota» y «ala»).
"""
import math
import re
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura, giro

AQUI = Path(__file__).resolve().parent
ROBLE = (184, 146, 92)
VERDE = (86, 164, 48)
AMARILLO, NARANJA, ROSA = (250, 188, 46), (240, 118, 50), (208, 44, 78)


class Pieza(Escultura):
    """Una escultura medida en bloques. e: la escala con la que se coloca; fino: dados por bloque."""

    def __init__(self, a, b, e, fino):
        self.k = 16 / e
        super().__init__(([v * self.k for v in a], [v * self.k for v in b]), self.k / fino)
        self.q = self.p / self.k  # cada punto, en bloques

    def _b(self, v):
        return [x * self.k for x in v] if hasattr(v, "__len__") else v * self.k

    def esfera(self, c, r, g=None):
        return self.bola(self._b(c), self._b(r), g)

    def caja(self, x0, y0, z0, x1, y1, z1):
        return self.bloque(self._b(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)), self._b(((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2)))

    def palo(self, a, b, ra, rb=None):
        return self.hueso(self._b(a), self._b(b), ra * self.k, None if rb is None else rb * self.k)


def grano(x, y, z):
    """Número de 0 a 1 por punto, siempre el mismo."""
    return np.abs(np.sin(np.round(x * 7.1) * 12.9898 + np.round(y * 7.1) * 78.233 + np.round(z * 7.1) * 37.719) * 43758.5453) % 1


# --- Los pomelos -------------------------------------------------------------------------------------------------------
def piel(c, r, k, tono=0.0):
    """De amarillo por arriba a rosado por abajo, con poros. tono: cuánto más dorado es este pomelo."""
    c = np.array(c) * k

    def pinta(x, y, z, g):
        t = np.clip((c[1] - y) / (r * k) * 0.5 + 0.5 - tono + 0.1 * np.sin(x / k * 2.3 + z / k * 1.7), 0, 1)[:, None]
        a, b, d = (np.array(v, np.float32) for v in (AMARILLO, NARANJA, ROSA))
        col = np.where(t < 0.42, a + (b - a) * t / 0.42, b + (d - b) * np.minimum(1, (t - 0.42) / 0.4))
        return col * (0.93 + 0.1 * grano(x, y, z))[:, None]

    return pinta


def pomelo(e, paleta, c, r, tono=0.0, hojas=2, vuelta=0.0, rabo=True):
    """Un pomelo entero, algo achatado, con su rabito y sus hojas. c: el centro."""
    n = f"pomelo{len(paleta)}"
    paleta[n] = dict(c=(255, 255, 255), dibujo=piel(c, r, e.k, tono), brillo=0.18, fino=14, hueco=0.6)
    e.pon(e.esfera(c, (r, r * 0.92, r)), n)
    if not rabo:
        return
    alto = c[1] + r * 0.88
    e.pon(e.palo((c[0], alto - 0.05, c[2]), (c[0] + 0.05, alto + 0.2 * r + 0.08, c[2]), 0.09), "rabo")
    for h in range(hojas):
        a = vuelta + h * math.tau / max(hojas, 1)
        dx, dz = math.sin(a), -math.cos(a)
        l = 0.42 * r + 0.16
        e.pon(e.esfera((c[0] + dx * l, alto + 0.1 + 0.06 * r, c[2] + dz * l), (0.2 * r + 0.08, 0.09, l), giro(-18, -math.degrees(a))), "hoja")


def medio(e, paleta, c, r, g, gajos=10, hasta=None, arriba=False):
    """Medio pomelo cortado: g, el giro que lleva la cara del corte (su eje y) hacia donde se mira. Mejor de frente o hacia arriba: inclinada, sale a escalones. hasta: solo una rodaja de ese grueso; arriba: y solo su mitad de arriba."""
    n, k, eje = f"medio{len(paleta)}", e.k, np.array(g, np.float32)
    centro = np.array(c, np.float32) * k
    corteza = piel(c, r, k, 0.12)

    def pinta(x, y, z, nor):
        p = (np.stack((x, y, z), -1) - centro) @ eje / k
        q, a = np.hypot(p[:, 0], p[:, 2]) / r, (np.arctan2(p[:, 2], p[:, 0]) / math.tau * gajos) % 1
        cara = (p[:, 1] > -0.11) & (q < 0.965)
        col = corteza(x, y, z, nor)
        borde = np.minimum(a, 1 - a) * q * math.tau / gajos * r  # lo que falta hasta la telilla, en bloques
        pulpa = np.array((196, 32, 52), np.float32) * (0.88 + 0.22 * grano(np.round(a * 9) * k, np.round(q * 9) * k, x * 0))[:, None]
        pulpa = pulpa + (np.array((226, 70, 72), np.float32) - pulpa) * np.clip(q * 1.1 - 0.35, 0, 0.6)[:, None]
        telilla = np.array((236, 168, 140), np.float32)
        dentro = np.where(((borde < 0.055) | (q < 0.1) | (q > 0.84))[:, None], telilla, pulpa)
        dentro = np.where((q > 0.87)[:, None], np.array((238, 214, 176), np.float32), dentro)
        return np.where(cara[:, None], dentro, col)

    paleta[n] = dict(c=(255, 255, 255), dibujo=pinta, brillo=0.12, fino=10, hueco=0.5)
    d = np.maximum(e.esfera(c, r), ((e.p - centro) @ eje)[..., 1])
    if hasta:
        d = np.maximum(d, -((e.p - centro) @ eje)[..., 1] - hasta * k)
    if arriba:
        d = np.maximum(d, centro[1] - e.p[..., 1])
    e.pon(d, n)


def rodaja(e, paleta, c, r, grueso=0.34):
    """Media rodaja de pie, con el corte hacia delante y la corteza hacia arriba."""
    medio(e, paleta, c, r, giro(-90), gajos=10, hasta=grueso, arriba=True)


def base():
    """Los materiales de siempre."""
    return dict(
        rabo=dict(c=(104, 74, 40)),
        hoja=dict(c=(64, 146, 44), brillo=0.1, hueco=0.5),
        tallo=dict(c=(70, 150, 50), hueco=0.5),
        tierra=dict(c=(92, 62, 40)),
        hierro=dict(c=(70, 72, 82), brillo=0.3),
    )


def madera(color, k, eje=1, ancho=0.25, otro=0):
    """Tablas a lo largo de `eje`, de `ancho` bloques, con su junta y su veta. otro: hacia dónde se reparten."""
    def pinta(x, y, z, g):
        v = (x / k, y / k, z / k)
        # En las caras que miran hacia donde se reparten las tablas, se reparten hacia el otro lado.
        t = np.where(np.abs(g[:, otro]) > 0.7, v[3 - eje - otro], v[otro])
        n, r = np.floor(t / ancho + 1e-4), (t / ancho + 1e-4) % 1
        f = 0.94 + 0.12 * (np.abs(np.sin(n * 12.9)) * 43.7 % 1)
        f *= np.where(r < 0.075 / ancho * 0.9, 0.66, 1)
        f *= 0.95 + 0.08 * grano(v[otro] * 2.1, v[eje] * 0.35, v[3 - eje - otro] * 2.1)
        return f

    return dict(c=color, dibujo=pinta, hueco=0.7)


# --- Las piezas --------------------------------------------------------------------------------------------------------
def de_la_ciudad():
    """Las medidas que comparte con ciudad/casita.py: la escala y el centro de cada modelo, y la copa de los árboles."""
    fuente, sitio = (AQUI / "ciudad/casita.py").read_text(), {"math": math}
    exec("\n".join((re.search(r"^def copa_pomelero.+?\n\n\n", fuente, re.S | re.M)[0], re.search(r"^COPA_POMELERO = .+$", fuente, re.M)[0], re.search(r"^MODELOS = .+?^}$", fuente, re.S | re.M)[0])), sitio)
    return sitio


CIUDAD = de_la_ciudad()
MODELOS = CIUDAD["MODELOS"]


def frutos():
    """Los pomelos de la copa de un árbol: el mismo modelo, girado, en los tres."""
    falta = CIUDAD["copa_pomelero"]
    e, pal = Pieza((-6, -5.2, -6), (6, 6.8, 6), MODELOS["frutos"][0], 7), base()
    e.HUECOS = 90
    #: Hacia dónde queda cada uno, a qué altura y su tamaño. Los grandes, más rosados; los pequeños, dorados.
    sitios = [(0, 1.0, 1.12), (52, -1.7, 1.15), (100, 1.2, 1.1), (150, -1.5, 1.08), (196, 1.5, 1.15), (244, -1.4, 1.1), (300, 0.9, 1.12), (335, -2.1, 1.0),
              (28, 3.6, 0.74), (76, 3.2, 0.7), (130, 3.9, 0.74), (222, 3.9, 0.7), (272, 3.3, 0.72), (318, 3.9, 0.66), (24, -0.6, 0.62), (176, -0.2, 0.6), (270, 1.1, 0.58), (124, -0.3, 0.6), (70, 0.4, 0.55), (345, 2.7, 0.55), (205, -2.6, 0.62), (90, -2.8, 0.6)]
    for grados, y, r in sitios:
        a = math.radians(grados)
        dx, dz = math.sin(a), -math.cos(a)
        l = 1.0
        while falta(dx * l, y, dz * l) < 0 and l < 5.5:
            l += 0.05
        l = min(l + 0.5 - 0.15 * r, 5.85 - r)
        pomelo(e, pal, (dx * l, y, dz * l), r, tono=0.0 if r > 0.9 else 0.34, hojas=3 if r > 0.9 else 2, vuelta=a)
    pomelo(e, pal, (0.4, 5.3, -0.3), 0.72, tono=0.3)
    # Lo que queda metido entre las hojas no se ve.
    x, y, z = (e.q[..., i] for i in range(3))
    dentro = np.min([np.sqrt(((x - a) / rx) ** 2 + ((y - b) / ry) ** 2 + ((z - c) / rz) ** 2) for a, b, c, rx, ry, rz in CIUDAD["COPA_POMELERO"]], 0)
    e.recorte = dentro > 0.8
    return e, pal


def cajon():
    """Un cajón de tablas con medio pomelo gigante, rajas y pomelos pequeños."""
    e, pal = Pieza((-3.1, 0, -2.6), (3.1, 4.4, 2.6), MODELOS["cajon"][0], 12), base()
    k = e.k
    pal["tabla"], pal["marco"], pal["canto"] = madera(ROBLE, k, 1, 0.42, 0), madera((156, 118, 70), k, 0, 0.5, 1), madera((156, 118, 70), k, 1, 0.5, 0)
    X, Y, Z = 2.45, 1.9, 1.95
    e.pon(np.maximum(e.caja(-X + 0.1, 0.05, -Z + 0.1, X - 0.1, Y - 0.06, Z - 0.1), -e.caja(-X + 0.35, 0.5, -Z + 0.35, X - 0.35, 9, Z - 0.35)), "tabla")
    for y0, y1 in ((0, 0.36), (Y - 0.36, Y)):
        e.pon(np.maximum(e.caja(-X, y0, -Z, X, y1, Z), -e.caja(-X + 0.35, -1, -Z + 0.35, X - 0.35, 9, Z - 0.35)), "marco")
    for sx in (-1, 1):
        for sz in (-1, 1):
            e.pon(e.caja(*sorted((sx * X, sx * (X - 0.4)))[:1], 0, sorted((sz * Z, sz * (Z - 0.4)))[0], sorted((sx * X, sx * (X - 0.4)))[1], Y + 0.06, sorted((sz * Z, sz * (Z - 0.4)))[1]), "canto")
    # El relleno, hasta cerca del borde.
    pal["paja"] = dict(c=(226, 186, 96), dibujo=lambda x, y, z, g: 0.8 + 0.34 * grano(x / k, y / k, z / k), hueco=0.5)
    e.pon(e.caja(-X + 0.3, 0.4, -Z + 0.3, X - 0.3, 1.45, Z - 0.3), "paja")
    medio(e, pal, (0.5, 2.3, 0.1), 1.72, giro(-90))
    rodaja(e, pal, (-1.25, 1.62, -0.55), 0.92)
    rodaja(e, pal, (-1.05, 1.9, -0.1), 0.92)
    pomelo(e, pal, (-1.5, 2.0, 0.95), 0.66, tono=0.1, hojas=3, vuelta=1)
    pomelo(e, pal, (1.8, 1.75, -1.2), 0.46, tono=0.25, hojas=2, vuelta=2)
    pomelo(e, pal, (0.7, 1.62, -1.25), 0.4, tono=0.1, hojas=2, vuelta=0.5)
    for a, l in ((-35, 1.0), (10, 1.15), (52, 0.95)):  # el ramillete de hojas que asoma por un lado
        r = math.radians(a)
        e.pon(e.esfera((2.1 + 0.35 * math.cos(r), 2.35 + 0.3 * math.sin(r), 0.75), (0.5 * l, 0.1, 0.26), giro(0, 0, a)), "hoja")
    return e, pal


def contraventana(e, pal, x0, x1, y0, y1, z, abre=0):
    """Una hoja de tablas verdes con dos travesaños."""
    pal.setdefault("hoja_v", madera(VERDE, e.k, 1, (x1 - x0) / 4 if x1 - x0 < 1.2 else 0.25, 0))
    pal.setdefault("trav", dict(c=(62, 128, 36)))
    e.pon(e.caja(x0, y0, z - 0.1, x1, y1, z), "hoja_v")
    for y in (y0 + 0.14, y1 - 0.36):
        e.pon(e.caja(x0, y, z - 0.2, x1, y + 0.2, z), "trav")


def jardinera(e, pal, x0, x1, y0, z):
    """Un cajón verde de listones, colgado de la pared y lleno de pomelos pequeños."""
    pal.setdefault("hoja_v", madera(VERDE, e.k, 1, 0.25, 0))
    pal.setdefault("trav", dict(c=(62, 128, 36)))
    e.pon(np.maximum(e.caja(x0, y0, z - 0.8, x1, y0 + 0.62, z), -e.caja(x0 + 0.12, y0 + 0.3, z - 0.68, x1 - 0.12, 9, z - 0.1)), "hoja_v")
    e.pon(np.maximum(e.caja(x0 - 0.04, y0 + 0.5, z - 0.86, x1 + 0.04, y0 + 0.66, z), -e.caja(x0 + 0.14, -9, z - 0.66, x1 - 0.14, 9, z - 0.1)), "trav")
    n, i = round((x1 - x0) / 0.44), 0
    for fila, (zz, yy) in enumerate(((z - 0.52, y0 + 0.66), (z - 0.22, y0 + 0.74), (z - 0.37, y0 + 1.02))):
        for t in range(n - (fila == 2)):
            x = x0 + 0.27 + (fila == 2) * 0.21 + t * (x1 - x0 - 0.54) / (n - 1)
            i += 1
            pomelo(e, pal, (x, yy + 0.05 * (i % 2), zz), 0.25, tono=(0.34, 0.12, 0.42, 0.22)[i % 4], rabo=False)
            if i % 3 == 0:
                e.pon(e.esfera((x + 0.1, yy + 0.25, zz - 0.06), (0.17, 0.06, 0.1), giro(20, 30 * i, 20)), "hoja")


def ventana(e, pal, a, b, alto=2.0):
    """El cerco de madera y los travesaños, por fuera del cristal."""
    pal.setdefault("cerco", madera((150, 112, 66), e.k, 0, 0.5, 1))
    e.pon(np.maximum(e.caja(a - 0.12, -0.12, -0.12, b + 0.12, alto + 0.1, 0), -e.caja(a + 0.1, 0.1, -1, b - 0.1, alto - 0.12, 1)), "cerco")
    e.pon(e.caja(a, alto / 2 - 0.05, -0.09, b, alto / 2 + 0.06, 0), "cerco")
    for i in range(1, round(b - a)):
        e.pon(e.caja(a + i - 0.06, 0, -0.09, a + i + 0.06, alto, 0), "cerco")


def frente():
    """La fachada: dos ventanas, cada una con una contraventana y su jardinera. Centrada en la puerta; y = 0, al pie de las ventanas."""
    e, pal = Pieza((-5, -1.2, -1), (5, 2.4, 0.1), MODELOS["frente"][0], 12), base()
    for s in (-1, 1):
        a, b = sorted((s * 2.5, s * 4.5))
        ventana(e, pal, a, b)
        contraventana(e, pal, *sorted((s * 1.55, s * 2.38)), -0.1, 2.05, -0.02)
        jardinera(e, pal, a, b, -0.95, 0)
    return e, pal


def lado():
    """Un costado: lo mismo, con las contraventanas juntas en el centro."""
    e, pal = Pieza((-3.3, -1.2, -1), (3.3, 2.4, 0.1), MODELOS["lado"][0], 12), base()
    for s in (-1, 1):
        a, b = sorted((s * 1, s * 3))
        ventana(e, pal, a, b)
        contraventana(e, pal, *sorted((s * 0.06, s * 0.88)), -0.1, 2.05, -0.02)
        jardinera(e, pal, a, b, -0.95, 0)
    return e, pal


def buhardilla():
    """La ventana de arriba, con sus dos contraventanas y su jardinera, y el respiradero verde del pico."""
    e, pal = Pieza((-2.6, -1.2, -1), (2.6, 3.2, 0.1), MODELOS["buhardilla"][0], 12), base()
    ventana(e, pal, -1.5, 1.5)
    for s in (-1, 1):
        contraventana(e, pal, *sorted((s * 1.55, s * 2.36)), -0.1, 1.98, -0.02)
    jardinera(e, pal, -1.5, 1.5, -0.95, 0)
    pal["marco_v"] = madera(VERDE, e.k, 0, 0.3, 1)
    e.pon(np.maximum(e.caja(-0.95, 2.16, -0.2, 0.95, 2.95, 0), -e.caja(-0.45, 2.42, -1, 0.45, 2.7, 1)), "marco_v")
    for s in (-1, 1):
        e.pon(e.caja(*sorted((s * 0.72, s * 0.95))[:1], 2.1, -0.26, sorted((s * 0.72, s * 0.95))[1], 3.02, 0), "trav")
    pal["sombra"] = dict(c=(40, 26, 20))
    e.pon(e.caja(-0.5, 2.4, -0.05, 0.5, 2.72, 0), "sombra")
    return e, pal


def gigante():
    """Un pomelo enorme, caído del árbol."""
    e, pal = Pieza((-1.8, 0, -1.8), (1.8, 3.6, 1.8), MODELOS["gigante"][0], 9), base()
    e.HUECOS = 200
    pomelo(e, pal, (0, 1.32, 0), 1.5, hojas=4, vuelta=0.4)
    return e, pal


def monton():
    """Junto a los escalones: una caja con un pomelo encima y otros dos por el suelo."""
    e, pal = Pieza((-2, 0, -1.6), (2, 2.6, 1.2), MODELOS["monton"][0], 12), base()
    k = e.k
    pal["tabla"], pal["marco"] = madera(ROBLE, k, 1, 0.3, 0), madera((156, 118, 70), k, 0, 0.5, 1)
    e.pon(e.caja(0.35, 0.03, -0.6, 1.65, 1.02, 0.7), "tabla")
    for y0, y1 in ((0, 0.2), (0.86, 1.06)):
        e.pon(np.maximum(e.caja(0.3, y0, -0.65, 1.7, y1, 0.75), -e.caja(0.5, -1, -0.45, 1.5, 9 if y0 == 0 else 0.98, 0.55)), "marco")
    pomelo(e, pal, (1.0, 1.55, 0.05), 0.58, hojas=3, vuelta=0.6)
    pomelo(e, pal, (-0.75, 0.66, 0.1), 0.74, hojas=3, vuelta=2.2)
    pomelo(e, pal, (-0.1, 0.38, -0.95), 0.43, tono=0.2, hojas=2, vuelta=1.1)
    return e, pal


# --- El globo de la abeja ----------------------------------------------------------------------------------------------
LANA = dict(amarilla=(226, 160, 24), miel=(222, 124, 24), parda=(62, 38, 32), negra=(34, 22, 24), roja=(112, 46, 30), cielo=(118, 212, 206))


def lana(c, k):
    """Lana de Minecraft: hebras cortas y el cuadro de cada bloque, apenas marcado."""
    def pinta(x, y, z, g):
        x, y, z = x / k, y / k, z / k
        h = np.where(np.abs(g[:, 0]) > 0.6, z, x)
        v = np.where(np.abs(g[:, 1]) > 0.6, z, y)
        hebra = np.sin((h * 4 + np.floor(v * 4) * 1.7) * 3.1) * 0.03 + (grano(np.round(h * 8), np.round(v * 8), h * 0) - 0.5) * 0.07
        cuadro = np.minimum.reduce([(h + 0.5) % 1, 1 - (h + 0.5) % 1, v % 1, 1 - v % 1])
        return (1 + hebra) * np.where(cuadro < 0.07, 0.95, 1)

    return dict(c=c, dibujo=pinta, hueco=0.55)


def abeja():
    """Como la abeja del juego, a lo grande: cuerpo de lana, antenas y, colgada debajo, la barquilla con su piloto. y = 0, la panza."""
    e, pal = Pieza((-6, -10.5, -12.2), (6, 13.2, 9.2), MODELOS["abeja"][0], 8), base()
    k = e.k
    pal |= {n: lana(c, k) for n, c in LANA.items()}
    pal["nogal"], pal["cedro"] = madera((118, 66, 40), k, 0, 0.5, 1), madera((134, 78, 46), k, 1, 0.5, 0)
    X, Y, Z = 5.5, 11, 8
    e.pon(e.caja(-X, 0, -Z, X, Y, Z), "amarilla")
    for z0, z1 in ((0.5, 2), (3.5, 5), (6.5, 8)):
        e.tinta(e.caja(-9, -1, z0, 9, 12, z1), "parda")
    e.tinta(e.caja(-9, -1, -9, 9, 1, -1), "miel")
    for s in (-1, 1):
        c = lambda x0, y0, x1, y1, n: e.tinta(e.caja(*sorted((s * x0, s * x1))[:1], y0, -9, sorted((s * x0, s * x1))[1], y1, -Z + 1), n)
        c(3.5, 1, 6, 4, "negra")
        c(4.5, 2, 6, 3, "roja")
        c(3.5, 1, 4.5, 2, "roja")
        c(3.5, 3, 4.5, 4, "cielo")
        # Antenas.
        pal["antena"] = lana((84, 52, 40), k)
        e.pon(e.caja(min(s * 1.5, s * 2.5), 10, -10, max(s * 1.5, s * 2.5), 11, -8), "miel")
        e.pon(e.caja(min(s * 1.5, s * 2.5), 11, -12, max(s * 1.5, s * 2.5), 12, -9.5), "antena")
    e.pon(e.caja(-0.5, 4.5, 8, 0.5, 5.5, 9), "negra")  # el aguijón
    # La boca del globo y los cuatro brazos escalonados que bajan hasta la barquilla.
    e.pon(np.maximum(e.caja(-3.5, -3, -3.5, 3.5, 0.2, 3.5), -e.caja(-2.5, -4, -2.5, 2.5, -1, 2.5)), "amarilla")
    for sx in (-1, 1):
        for sz in (-1, 1):
            for n in range(9):
                t = 5 - n * 0.32
                e.pon(e.caja(sx * t - 0.5, -0.5 - n * 0.5 - 0.5, sz * t - 0.5, sx * t + 0.5, -0.5 - n * 0.5, sz * t + 0.5), "nogal")
            e.pon(e.caja(sx * 2.25 - 0.2, -8, sz * 2.25 - 0.2, sx * 2.25 + 0.2, -5, sz * 2.25 + 0.2), "cedro")
    e.pon(np.maximum(e.caja(-2.75, -5.6, -2.75, 2.75, -4.8, 2.75), -e.caja(-1.75, -9, -1.75, 1.75, 9, 1.75)), "nogal")
    e.pon(np.maximum(e.caja(-2.6, -10, -2.6, 2.6, -8.2, 2.6), -e.caja(-2.2, -9.7, -2.2, 2.2, 0, 2.2)), "cedro")
    for y in (-10.2, -8.4):
        e.pon(np.maximum(e.caja(-2.8, y, -2.8, 2.8, y + 0.4, 2.8), -e.caja(-2.2, -9.7, -2.2, 2.2, 0, 2.2)), "nogal")
    # El quemador.
    pal["laton"] = dict(c=(214, 160, 62), metal=0.5, brillo=0.4)
    pal["llama"], pal["brasa"] = dict(c=(255, 196, 72), luz=True), dict(c=(255, 122, 36), luz=True)
    for a, b in (((-2, 0), (2, 0)), ((0, -2), (0, 2))):
        e.pon(e.palo((a[0], -5.2, a[1]), (b[0], -5.2, b[1]), 0.13), "laton")
    e.pon(e.caja(-0.45, -5.6, -0.45, 0.45, -4.7, 0.45), "laton")
    e.pon(e.esfera((0, -4.1, 0), (0.42, 0.8, 0.42)), "brasa")
    e.pon(e.esfera((0, -4.0, 0), (0.44, 0.45, 0.44)), "llama")
    # El piloto: un osito con gafas de aviador y bufanda naranja.
    pal |= dict(pelo=dict(c=(150, 92, 52)), hocico=dict(c=(220, 178, 128)), cuero=dict(c=(78, 48, 34)), cristal=dict(c=(150, 220, 236), brillo=0.5), bufanda=dict(c=(236, 120, 32)), ojo=dict(c=(24, 18, 18)))
    b = lambda *a: e.caja(*(v + d for v, d in zip(a, (0, -9.7, -0.9) * 2)))
    e.pon(b(-0.6, 0, -0.4, 0.6, 1.9, 0.4), "pelo")
    e.pon(b(-0.7, 1.75, -0.5, 0.7, 2.1, 0.5), "bufanda")
    e.pon(b(0.3, 1.1, -0.6, 0.6, 1.9, -0.4), "bufanda")
    e.pon(b(-0.75, 2.05, -0.65, 0.75, 3.3, 0.65), "pelo")
    for s in (-1, 1):
        e.pon(b(min(s * 0.45, s * 0.9), 3.15, -0.2, max(s * 0.45, s * 0.9), 3.6, 0.15), "pelo")
        e.pon(b(min(s * 0.1, s * 0.65), 2.85, -0.82, max(s * 0.1, s * 0.65), 3.25, -0.6), "cristal")
        e.pon(b(min(s * 0.2, s * 0.4), 2.5, -0.72, max(s * 0.2, s * 0.4), 2.75, -0.6), "ojo")
        e.pon(b(min(s * 0.6, s * 0.9), 1.1, -1.35, max(s * 0.6, s * 0.9), 1.8, 0.2), "pelo")
    e.pon(b(-0.8, 2.95, -0.7, 0.8, 3.15, 0.7), "cuero")
    e.pon(b(-0.35, 2.1, -0.85, 0.35, 2.5, -0.6), "hocico")
    e.pon(b(-0.14, 2.36, -0.95, 0.14, 2.52, -0.8), "ojo")
    return e, pal


def ala_cristal():
    """Un ala, del cuerpo hacia fuera (x positiva). Es igual por delante que por detrás: la otra es la misma, girada media vuelta."""
    e, pal = Pieza((-0.4, -0.6, -3.2), (7, 2.8, 3.2), MODELOS["ala_cristal"][0], 8), base()
    def pinta(x, y, z, g):
        x, z = x / e.k, z / e.k
        borde = np.minimum.reduce([(x + 0.02) % 1, 1 - (x + 0.02) % 1, (z + 0.5) % 1, 1 - (z + 0.5) % 1])
        return np.where(borde < 0.09, 1.0, 0.86)
    pal["ala"] = dict(c=(226, 226, 232), dibujo=pinta, alfa=150, hueco=0.1)
    for x0, x1, y0, m in ((0, 2, 0, 1.5), (1, 4, 0.9, 2.5), (4, 6, 1.8, 2.5), (6, 7, 1.8, 1.5)):
        e.pon(e.caja(x0, y0, -m, x1, y0 + 0.9, m), "ala")
    return e, pal


PIEZAS = {f.__name__: f for f in (frutos, cajon, frente, lado, buhardilla, gigante, monton, abeja, ala_cristal)}


def main():
    fotos = Path(sys.argv[sys.argv.index("--fotos") + 1]) if "--fotos" in sys.argv else None
    pedidas = [a for a in sys.argv[1:] if a in PIEZAS] or list(PIEZAS)
    for n in pedidas:
        e, pal = PIEZAS[n]()
        e.tallar(pal)
        caras, lado = e.escribir(f"casita/{n}", (0, MODELOS[n][1] * e.k, 0))
        print(n, "caras", caras, "dibujo", lado, flush=True)
        if fotos:
            for g in (20, -35):
                e.foto(g, 14, 12).save(fotos / f"{n}_{g}.png")


if __name__ == "__main__":
    main()
