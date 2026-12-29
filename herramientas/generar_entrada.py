#!/usr/bin/env python3
"""Dibuja las entradas de las parcelas (ver Entradas.java): el arco de piedra con faroles, que tienen todas, y las que se compran.
Se muestran al doble de tamaño: 8 puntos son un bloque y cada dado, un píxel de los del juego.
Todas comparten el ancho del paso y el sitio de la placa, porque las letras las pone el juego. Son iguales por delante y por detrás.

  python3 generar_entrada.py [nombre…]
"""

import json
import sys

import numpy as np

from escultor import Escultura
from modelador import RES, Modelo, azar, por

HOJAS = ((44, 74, 38), (56, 94, 46), (70, 114, 54), (88, 134, 64))


def ruido(a, b, s=0):
    """De 0 a 1, siempre igual para las mismas dos medidas."""
    v = np.sin(np.floor(a) * 127.1 + np.floor(b) * 311.7 + s * 74.7) * 43758.5453
    return v - np.floor(v)


def sillares(alto, ancho, junta=0.68, vario=0.16, y0=0.0, s=0):
    """Piedras en hiladas trabadas, cada una con su tono y la junta más oscura."""

    def f(x, y, z, g):
        u = np.where(np.abs(g[:, 2]) > np.abs(g[:, 0]), x, z) + 50
        n = np.floor((y - y0) / alto)
        u = u + (n % 2) * ancho / 2
        k = 1 - vario / 2 + vario * ruido(n, u / ancho, s) + 0.05 * (ruido(x * 2, y * 2 + z * 31, s) - 0.5)
        return np.where((((y - y0) % alto) < 0.5) | ((u % ancho) < 0.5), k * junta, k)

    return f


def tablas(ancho, s=0, eje="y"):
    """Madera: tablas con la veta a lo largo."""

    def f(x, y, z, g):
        a, b = (x + z, y) if eje == "y" else (y + z, x)
        n = np.floor((a + 50) / ancho)
        k = 0.86 + 0.2 * ruido(n, n * 0, s) + 0.12 * (ruido((a + 50) * 2, b / 5 + n, s) - 0.5)
        return np.where(((a + 50) % ancho) < 0.5, k * 0.72, k)

    return f


class Portico(Escultura):
    def __init__(self):
        super().__init__(((-24, 0, -8), (24, 40, 8)), 0.5)
        self.x, self.y, self.z = (self.p[..., k] for k in range(3))
        self.ax, self.az = np.abs(self.x), np.abs(self.z)

    def arco(self, a, alto, y0):
        """Distancia a un vano de lados rectos hasta y0 y elipse por encima: negativa dentro."""
        h = np.maximum(self.y - y0, 0)
        k0 = np.hypot(self.x / a, h / alto)
        k1 = np.hypot(self.x / a**2, h / alto**2)
        return np.where(self.y > y0, k0 * (k0 - 1) / np.maximum(k1, 1e-6), self.ax - a)

    def y_(self, *d):
        return np.maximum.reduce(np.broadcast_arrays(*d)).astype(np.float32)

    def caja(self, x0, x1, y0, y1, zm, material, z0=0.0):
        """Caja a los dos lados: x de x0 a x1 en positivo y en negativo, fondo de z0 a zm a cada lado."""
        return self.pon(self.y_(x0 - self.ax, self.ax - x1, y0 - self.y, self.y - y1, self.az - zm, z0 - self.az), material)

    def placa(self, fondo, canto, cuelga, cadena, xc=10):
        self.pon(self.y_(self.ax - 13, 19 - self.y, self.y - 26, self.az - 0.5), fondo)
        self.tinta(self.y_(self.y_(self.ax - 13, 19 - self.y, self.y - 26, self.az - 0.5), -self.y_(self.ax - 12.5, 19.5 - self.y, self.y - 25.5)), canto)
        if cuelga:
            self.pon(self.y_(np.abs(self.ax - xc) - 0.5, 26 - self.y, self.y - cuelga, self.az - 0.5), cadena)

    def dibujo(self, filas, x0, y1, z0, z1, colores, paso=0.5):
        """Letras a los dos lados: la fila de arriba en y1; cada punto mide paso."""
        for sz in (-1, 1):
            for c, mat in colores.items():
                d = np.full(self.n, 9, np.float32)
                for j, fila in enumerate(filas):
                    for i, l in enumerate(fila):
                        if l == c:
                            d = np.minimum(
                                d,
                                self.y_(
                                    x0 + i * paso - self.x,
                                    self.x - x0 - (i + 1) * paso,
                                    y1 - (j + 1) * paso - self.y,
                                    self.y - y1 + j * paso,
                                    z0 - sz * self.z,
                                    sz * self.z - z1,
                                ),
                            )
                self.pon(d - 1e-3, mat)


def mate(c, **k):
    return dict(c=c, brillo=0.04, **k)


LUZ = dict(c=(255, 214, 140), luz=True)
HIERRO = dict(c=(58, 58, 66), brillo=0.35, metal=0.4)
ORO = dict(c=(236, 178, 66), brillo=0.6, metal=0.8, fino=18)
NOGAL = mate((112, 72, 46), dibujo=tablas(2.4, 3, "x"))
BIGOTE = ("B.....B.B.....B", "BB...BBBBB...BB", ".BBBBBBBBBBBBB.", "..BBBBB.BBBBB..", "...BBB...BBB...")


def farol(e, x, y, z, s=1.0):
    """Farol de hierro con la luz dentro; x y z, el centro de la base."""
    ax = np.abs(e.ax - x)
    az = np.abs(e.z - z) if z == 0 else np.abs(e.az - z)
    m = np.maximum(ax, az)
    b = lambda r, a, c, mat: e.pon(e.y_(m - r, y + a - e.y, e.y - y - c), mat)
    b(2.0, 0, 0.5, "hierro")
    b(1.5, 0.5, 4, "luz")
    e.pon(e.y_(np.maximum(1.5 - ax, 1.5 - az), m - 2.0, y + 0.5 - e.y, e.y - y - 4), "hierro")
    b(2.5, 4, 4.5, "hierro")
    b(1.5, 4.5, 5.5, "hierro")
    b(0.5, 5.5, 6.5, "hierro")


def arco():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(16.5, 11.5, 19.0)
    # Los pilares, con zócalo, cornisa y remate.
    e.caja(17, 24, 0, 25, 4.5, "sillar")
    e.caja(16.5, 24, 0, 3, 5, "media")
    e.caja(16.5, 24, 3, 3.5, 5, "clara")
    e.caja(16.5, 24, 24, 25, 5, "clara")
    e.caja(16, 24, 25, 26.5, 5.5, "media")
    e.caja(17.5, 23, 26.5, 27, 3.5, "clara")
    # El arco, con la moldura que sobresale.
    e.pon(e.y_(-v, v - 3.5, az - 3, 18.5 - y, ax - 18), "dovela")
    e.pon(e.y_(3.5 - v, v - 4.6, az - 3.5, 18.5 - y, ax - 18), "clara")
    farol(e, 20.25, 27, 0)
    # La clave, con la cara de la casa.
    e.pon(e.y_(ax - 4 - (y - 29) * 0.12, 29 - y, y - 36.5, az - 4), "clara")
    e.pon(e.y_(ax - 5.4, 36.5 - y, y - 37.5, az - 4.5), "media")
    e.dibujo(BIGOTE, -3.75, 34.5, 4, 4.5, {"B": "bronce"})
    e.placa("nogal", "cantop", 31, "hierro", 9)

    def dov(x_, y_, z_, g):
        a = np.degrees(np.arctan2((y_ - 19) * 16.5 / 11.5, x_)) / 9
        k = 0.9 + 0.16 * ruido(a, a * 0, 5) + 0.05 * (ruido(x_ * 2, y_ * 2 + z_ * 31) - 0.5)
        return np.where((a % 1) < 0.17, k * 0.7, k)

    return e, dict(
        sillar=mate((214, 202, 180), dibujo=sillares(4.2, 6.5, y0=3.5)),
        dovela=mate((222, 211, 190), dibujo=dov),
        clara=mate((232, 224, 206)),
        media=mate((176, 164, 146), dibujo=sillares(50, 5)),
        hierro=HIERRO,
        luz=LUZ,
        nogal=NOGAL,
        cantop=mate((206, 160, 84)),
        bronce=mate((74, 50, 38)),
    )


def jardin():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(17.0, 12.0, 18.5)
    for r in (0, 5.0):
        e.pon(e.y_(r - v, v - r - 1.2, np.abs(az - 3.6) - 0.6), "blanco")
    ang = np.degrees(np.arctan2((y - 18.5) * 17 / 12, x))
    # Travesaños que cierran el túnel y celosía en diagonal en las dos caras.
    t = np.where(y > 18.5, np.abs((ang % 18) - 9) * 0.3, np.abs(((y - 3) % 4.4) - 2.2))
    e.pon(e.y_(0.2 - v, v - 1, az - 3.6, t - 0.5), "blanco")
    d = np.minimum(np.where(y > 18.5, np.abs((ang % 9) - 4.5) * 0.34, np.abs(((y - 3.5) % 3) - 1.5)), np.abs(v - 3.1))
    e.pon(e.y_(0.8 - v, v - 5.4, np.abs(az - 3.6) - 0.25, d - 0.3), "celosia")
    # Jardineras.
    e.caja(16.5, 24, 0, 4, 5.5, "maceta")
    e.caja(16, 24, 4, 5, 6, "blanco")
    e.caja(17, 23.5, 5, 5.2, 5, "tierra")
    e.placa("nogal", "blanco", 31, "blanco", 9)
    return e, dict(
        blanco=mate((240, 236, 226)),
        celosia=mate((222, 216, 202)),
        maceta=mate((226, 220, 206), dibujo=tablas(2.5, 4)),
        tierra=mate((92, 66, 48)),
        nogal=mate((92, 122, 84), dibujo=tablas(2.4, 3, "x")),
    )


def cristal():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(16.5, 12.0, 19.0)
    ang = np.degrees(np.arctan2((y - 19) * 16.5 / 12, x))
    for r, w, zz in ((0, 1, 4.5), (6.0, 1.2, 4)):
        e.pon(e.y_(r - v, v - r - w, az - zz), "acero")
    e.pon(e.y_(1 - v, v - 6, np.abs(az - 3) - 0.3), "vidrio")
    r = np.where(y > 19, np.abs(((ang + 9) % 18) - 9) * 0.33, np.abs(((y + 0.5) % 6.5) - 3.25))
    e.pon(e.y_(0.8 - v, v - 6.2, np.abs(az - 3) - 0.5, r - 0.42), "acero")
    e.pon(e.y_(-0.4 - v, v - 0.1, np.abs(az - 2.5) - 0.5), "azul")
    e.pon(e.y_(2.6 - v, v - 3.6, az - 1), "azul")
    e.caja(16.5, 24, 0, 8, 4.5, "zocalo")
    e.caja(16, 24, 8, 9, 5, "acero")
    e.caja(16, 24, 0, 1, 5, "acero")
    e.placa("fondo", "acero", 31, "acero", 9)

    def vid(x_, y_, z_, g):
        return np.where(((x_ + y_ * 0.8) % 9) < 1.2, 1.25, np.where(((x_ + y_ * 0.8) % 9) < 2.6, 1.0, 0.94))

    return e, dict(
        acero=dict(c=(214, 220, 228), brillo=0.35, metal=0.35, hueco=0.35),
        zocalo=mate((74, 92, 112)),
        vidrio=dict(c=(150, 208, 236), alfa=120, dibujo=vid),
        azul=dict(c=(110, 220, 255), luz=True),
        fondo=mate((30, 40, 54)),
    )


def oriental():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    # Los postes, algo inclinados hacia dentro.
    r = np.hypot(ax - (21 - 0.035 * y), z)
    e.pon(e.y_(r - 2.4, y - 33), "laca")
    e.pon(e.y_(r - 2.9, y - 12), "negro")
    e.pon(e.y_(r - 3.0, 12 - y, y - 12.6), "oro")
    e.caja(17, 24, 0, 8.5, 4.5, "piedra")
    e.caja(16.5, 24, 8.5, 9.5, 5, "negro")
    # Travesaño con cuñas y, encima, el dintel curvo con las puntas hacia arriba.
    e.pon(e.y_(ax - 23.8, 27.5 - y, y - 30, az - 1.2), "laca")
    e.pon(e.y_(np.abs(ax - 23.8) - 0.4, 27.3 - y, y - 30.2, az - 1.4), "oro")
    c = 2.6 * (ax / 24) ** 2.6
    e.pon(e.y_(32 + c - y, y - 34 - c, az - 2.2), "laca")
    e.pon(e.y_(34 + c - y, y - 35 - c, az - 3), "oro2")
    e.pon(e.y_(34.5 + c - y, y - 36.4 - c, az - 3.8 + 0.9 * np.maximum(y - 35 - c, 0)), "negro")
    e.pon(e.y_(np.abs(ax - 23.6) - 0.5, 34.5 + c - y, y - 36.6 - c, az - 3.9), "oro")
    # Entre los dos, el puntal con el emblema.
    e.pon(e.y_(ax - 2, 30 - y, y - 32.5, az - 1), "negro")
    e.pon(e.y_(np.hypot(x, y - 31.2) - 1.1, az - 1.5), "oro")
    # Farolillos.
    for a, b, r0, m in ((26.5, 27.5, 0.3, "negro"), (25.9, 26.5, 1, "negro"), (21.4, 25.9, 1.5, "papel"), (20.8, 21.4, 1, "negro"), (19, 20.8, 0.3, "oro")):
        k = r0 + (0.45 * np.cos((y - 23.65) / 2.25 * 1.2) if m == "papel" else 0)
        e.pon(e.y_(np.hypot(ax - 15.7, z) - k, a - y, y - b), m)
    e.placa("fondo", "oro", 28, "negro", 9)
    return e, dict(
        laca=dict(c=(196, 44, 34), brillo=0.22, fino=20),
        negro=dict(c=(44, 38, 42), brillo=0.15),
        oro=ORO,
        oro2=mate((150, 30, 26)),
        piedra=mate((158, 154, 148), dibujo=sillares(4.25, 5)),
        fondo=mate((46, 26, 24), dibujo=tablas(2.4, 3, "x")),
        papel=dict(c=(255, 196, 116), luz=True, dibujo=lambda x, y, z, g: np.where((y % 1.5) < 0.5, 0.86, 1)),
    )


def piedra():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(16.5, 8.5, 20.0)
    e.caja(17, 24, 0, 33, 5, "muro")
    e.caja(16.5, 24, 0, 2.5, 5.5, "zocalo")
    e.caja(16.5, 24, 32, 34, 6, "zocalo")
    # Almenas de las torres y del paso.
    e.pon(e.y_(np.abs(ax - 20.25) - 3.75, 34 - y, y - 36.5, az - 6, -e.y_(np.abs(ax - 20.25) - 2.5, az - 4.5), -np.minimum(np.abs(ax - 20.25) - 1.2, az - 1.7)), "muro")
    e.pon(e.y_(-v, ax - 17.5, y - 32, 20 - y, az - 3), "muro")
    e.pon(e.y_(-v, v - 2, ax - 17.5, 19 - y, az - 3.5), "dovela")
    e.pon(e.y_(ax - 17, 31 - y, y - 32.5, az - 3.5), "zocalo")
    e.pon(e.y_(ax - 17, 32.5 - y, y - 35, np.abs(az - 3) - 0.5, np.abs(((x + 2.5) % 5) - 2.5) - 1.5), "muro")
    # Rastrillo recogido.
    e.pon(e.y_(np.abs(((x + 1.75) % 3.5) - 1.75) - 0.5, v - 0.2, 26.4 - y + 0.0 * x, az - 0.5, -y + 26.4), "hierro")
    # Estandartes azules con la cruz blanca, y antorchas.
    for zz in (5,):
        e.pon(e.y_(np.abs(ax - 20.5) - 2, 13 + 0.8 * np.abs(ax - 20.5) - y, y - 27, np.abs(az - 5.25) - 0.25), "azul")
        e.pon(
            e.y_(np.minimum(e.y_(np.abs(ax - 20.5) - 0.5, np.abs(y - 21.5) - 2.5), e.y_(np.abs(ax - 20.5) - 1.5, np.abs(y - 22.2) - 0.5)), np.abs(az - 5.4) - 0.4),
            "blanco",
        )
        e.pon(e.y_(np.abs(ax - 20.5) - 2.5, np.abs(y - 27.2) - 0.5, np.abs(az - 5.4) - 0.5), "hierro")
    e.placa("nogal", "hierro", 29, "hierro", 9)
    dov = lambda x_, y_, z_, g: np.where(
        ((np.degrees(np.arctan2((y_ - 20) * 2, x_)) / 10) % 1) < 0.15, 0.68, 0.94 + 0.14 * ruido(np.degrees(np.arctan2((y_ - 20) * 2, x_)) / 10, x_ * 0, 3)
    )
    return e, dict(
        muro=mate((156, 156, 160), dibujo=sillares(3.0, 5.0, s=2, vario=0.22)),
        zocalo=mate((124, 124, 130), dibujo=sillares(50, 4.5, s=4)),
        dovela=mate((186, 184, 182), dibujo=dov),
        hierro=HIERRO,
        azul=mate((44, 92, 176)),
        blanco=mate((240, 240, 240)),
        nogal=NOGAL,
    )


NEO = (
    "..CCCCCCC..",
    ".C.......C.",
    "C.........C",
    "C..C...C..C",
    "C..C...C..C",
    "C.........C",
    "MM..M.M..MM",
    ".MMMM.MMMM.",
    "C.MM...MM.C",
    ".C.......C.",
    "..CCCCCCC..",
)


def neon():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(16.5, 11.0, 19.0)
    e.pon(e.y_(-v, v - 7, az - 3.5), "negro")
    e.pon(e.y_(np.minimum(np.abs(v - 0.3), np.abs(v - 6.7)) - 0.4, az - 4), "canto")
    for r, m in ((1.9, "cian"), (3.5, "morado"), (5.1, "rosa")):
        e.tinta(e.y_(np.abs(v - r) - 0.45, az - 3.5), m)
    e.pon(e.y_(-0.5 - v, v, az - 0.5), "cian")
    e.caja(16.5, 24, 0, 8, 4.5, "negro")
    e.caja(16, 24, 0, 1, 5, "canto")
    e.caja(16, 24, 8, 9, 5, "canto")
    e.caja(17.5, 23, 4, 4.5, 5, "rosa")
    # La cara de neón.
    e.pon(e.y_(np.hypot(ax, (y - 33.4)) - 6.4, az - 4), "negro")
    e.pon(e.y_(np.abs(np.hypot(ax, (y - 33.4)) - 6.2) - 0.3, az - 4.3), "canto")
    e.dibujo(NEO, -4.4, 37.8, 4, 4.5, {"C": "cian", "M": "rosa"}, 0.8)
    e.placa("fondo", "rosa", 31, "canto", 9)
    return e, dict(
        negro=dict(c=(38, 36, 52), brillo=0.12, dibujo=lambda x, y, z, g: np.where((y % 2) < 0.5, 0.86, 1)),
        canto=dict(c=(92, 90, 116), brillo=0.3, metal=0.3),
        cian=dict(c=(90, 240, 255), luz=True),
        rosa=dict(c=(255, 84, 184), luz=True),
        morado=dict(c=(160, 104, 255), luz=True),
        fondo=mate((24, 20, 38)),
    )


def corona(e):
    """La corona del logotipo, de cinco puntas, igual por los dos lados."""
    x, y, ax, az = e.x, e.y, e.ax, e.az
    a = np.abs(((x + 1.3) % 2.6) - 1.3)
    alto = np.where(ax < 1.3, 40.2, np.where(ax < 3.9, 39.4, 38.8))
    e.pon(e.y_(ax - 6.4 - 0.1 * (y - 33), 32 - y, y - alto + 3 * a, az - 1.5), "oro")
    e.pon(e.y_(ax - 6.9, 32 - y, y - 34, az - 2), "oro")
    for q in (-1, 0, 1):
        e.pon(e.y_(np.abs(x - 3.6 * q) + np.abs(y - 35.5) - 1.05, az - 2), "cristal")


def dorada():
    e = Portico()
    x, y, z, ax, az = e.x, e.y, e.z, e.ax, e.az
    v = e.arco(16.8, 9.5, 20.0)
    a = np.arctan2(z, ax - 20.4)
    r = np.hypot(ax - 20.4, z)
    e.pon(e.y_(r - 2.7 + 0.35 * (np.cos(a * 12) > 0.2), 9 - y, y - 25), "marmol")
    cu = lambda m, y0, y1, mat: e.pon(e.y_(np.abs(ax - 20.4) - m, az - m, y0 - y, y - y1), mat)
    e.caja(17, 24, 0, 8, 4.5, "marmol")
    e.caja(16.5, 24, 0, 1.5, 5, "marmol")
    e.caja(16.5, 24, 8, 9, 5, "oro")
    e.pon(e.y_(r - 3.3, 9 - y, y - 10), "marmol")
    e.pon(e.y_(r - 3, 10 - y, y - 10.5), "oro")
    e.pon(e.y_(r - 3.0 - 0.28 * np.maximum(y - 25, 0) + 0.3 * (np.cos(a * 8) > 0.3), 24.5 - y, y - 27.5), "oro")
    cu(3.6, 27.5, 28.5, "marmol")
    e.pon(e.y_(-v, ax - 17.5, 21 - y, y - 28.5, az - 2.5), "marmol")
    e.pon(e.y_(np.abs(v - 0.6) - 0.6, 21 - y, ax - 17.6, az - 3), "oro")
    e.pon(e.y_(ax - 24, 28.5 - y, y - 31, az - 3.5), "marmol")
    e.pon(e.y_(ax - 24, 30.5 - y, y - 31.5, az - 4.2), "oro")
    # Frontón curvo.
    e.pon(e.y_(np.hypot(x, y - 1) - 31.5, 31.5 - y, ax - 14, az - 3), "marmol")
    e.pon(e.y_(np.abs(np.hypot(x, y - 1) - 31.5) - 0.6, 31.5 - y, ax - 14.6, az - 3.8), "oro")
    # Bolas en los extremos y la corona del logotipo.
    e.pon(e.bola((20.4, 33.4, 0), 2.0), "oro")
    e.pon(e.bola((-20.4, 33.4, 0), 2.0), "oro")
    corona(e)
    e.placa("fondo", "oro", 29, "oro", 9)
    return e, dict(
        marmol=dict(c=(232, 228, 222), brillo=0.1, veta=True), oro=ORO, fondo=mate((54, 40, 26), dibujo=tablas(2.4, 3, "x")), cristal=dict(c=(96, 214, 255), luz=True)
    )


def color(c, vario=0.05, brillo=1.25):
    """Material liso para las cajas de modelador.py, con el canto de arriba más claro y un grano muy fino."""

    def f(p):
        return por(c, (brillo if p.cara == "up" else 0.8 if p.cara == "down" else 1) * (1 - vario + 2 * vario * azar(p.cara, p.i, p.j)))

    return f


def mata(m, clave, x, y, z, lado, flor=None):
    """Un puñado de hojas, con flores si se dice su color."""
    r = lambda q: azar(clave, x, y, z, q) - 0.5

    def f(p):
        canto = p.i in (0, p.w - 1) or p.j in (0, p.h - 1)
        v = azar(clave, x, y, p.cara, p.i, p.j)
        if v < (0.45 if canto else 0.12):
            return None
        if flor and v > 0.72:
            return por(flor, 0.88 + 0.2 * azar(p.i, p.j, "petalo"))
        return HOJAS[min(3, int(azar(clave, x, p.cara, p.i // 2, p.j // 2) * 4))]

    x = max(lado / 2 - 23.4, min(23.4 - lado / 2, x))
    m.caja(x - lado / 2, y - lado / 2, z - lado / 2, x + lado / 2, y + lado / 2, z + lado / 2, f, (40 * r("a"), 50 * r("b"), 40 * r("c")), (x, y, z), sombra=False)


def rosal():
    """Las rosas que suben por los dos lados y cruzan el arco, y la lavanda de las jardineras."""
    m = Modelo("jardin_flores", (0, 16, 0), detalle=2)
    rosa, claro, malva = (232, 92, 138), (250, 190, 206), (170, 128, 224)
    for lado in (-1, 1):
        for k in range(4):
            for z in (-3.4, 3.4):
                mata(m, "lavanda", lado * (17.8 + 1.7 * k), 6 + 0.7 * (k % 2), z, 2.5, malva if k % 2 == 0 else None)
        for z in (-4.2, 4.2):
            for k in range(6):
                mata(m, ("sube", lado, z), lado * (22 - 1.6 * (k % 2)), 7.5 + 2.4 * k, z, 2.9 - 0.12 * k, (rosa, None, claro)[(k + (z > 0)) % 3])
    for z in (-4, 4):
        for k in range(17):
            a = np.radians(12 + 156 * k / 16)
            r = 1.2 * azar("rama", k, z)
            mata(
                m,
                ("techo", z),
                float((21.4 + r) * np.cos(a)),
                float(18.5 + (16.2 + r) * np.sin(a)),
                z,
                3.4 - 0.8 * azar("lado", k, z),
                (rosa, None, claro, rosa)[(k + (z > 0)) % 4],
            )
    return m


ENTRADAS = {f.__name__: f for f in (arco, jardin, cristal, oriental, piedra, neon, dorada)}


def escribir(nombre):
    e, paleta = ENTRADAS[nombre]()
    e.tallar(paleta, dos_caras=True)
    datos = e.escribir(f"entrada/{nombre}", (0, 16, 0))
    if nombre == "jardin":
        # Las flores van en el mismo modelo, con su propia textura.
        rosal().escribir("entrada")
        f, g = (RES / f"models/item/entrada/{n}.json" for n in ("jardin", "jardin_flores"))
        a, b = json.loads(f.read_text()), json.loads(g.read_text())
        for q in b["elements"]:
            for c in q["faces"].values():
                c["texture"] = "#f"
        a["textures"]["f"] = b["textures"]["t"]
        a["elements"] += b["elements"]
        f.write_text(json.dumps(a, separators=(",", ":")) + "\n")
        g.unlink()
        (RES / "items/entrada/jardin_flores.json").unlink()
    return datos


if __name__ == "__main__":
    for nombre in sys.argv[1:] or ENTRADAS:
        print(nombre, *escribir(nombre))
