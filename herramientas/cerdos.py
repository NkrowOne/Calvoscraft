#!/usr/bin/env python3
"""Los seis cerdos de la carrera del Casino: su piel, su paño y lo que llevan en la cabeza. Se dibujan una sola vez, aquí, y de aquí salen el cerdo de Java, el de Bedrock y los retratos de los menús.

  python3 cerdos.py hoja.png     los seis, para revisarlos

La piel usa el reparto de la imagen del cerdo de Minecraft (64 por 64). Lo de la cabeza son cajas en puntos del modelo, vistas de frente: x hacia la derecha, y desde la barbilla y z hacia el fondo, con el centro de la cabeza en 0.
"""
import math
import sys
from functools import lru_cache

import numpy as np
from PIL import Image, ImageDraw

from esculpir_suerte import texto
from retrato_ivy import Foto, giro

#: El color de cada calle: el de su cajón en herramientas/ciudad/casino.py.
CALLES = ((214, 52, 52), (56, 104, 224), (244, 198, 48), (112, 196, 60), (240, 130, 40), (150, 74, 206))
CREMA, NEGRO, BLANCO = (255, 246, 222), (30, 26, 32), (252, 252, 250)
#: Puntos de imagen por cada uno del modelo: los del dibujo a trazos gordos y los de la imagen final.
G, K = 2, 8


def oscuro(c, cuanto=0.55):
    return tuple(round(v * cuanto) for v in c)


def mezcla(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


# --- El paño -------------------------------------------------------------------------------------------------------------------

def pano(i, w, h):
    """El paño de un cerdo: su color, un ribete y el número."""
    im = Image.new("RGBA", (w, h), CALLES[i])
    d = ImageDraw.Draw(im)
    g = max(2, round(min(w, h) * 0.05))
    d.rectangle((0, 0, w - 1, h - 1), outline=oscuro(CALLES[i]), width=g)
    d.rectangle((g, g, w - 1 - g, h - 1 - g), outline=CREMA, width=g)
    r = min(w, h) * 0.38
    d.ellipse((w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r), fill=(255, 252, 244), outline=oscuro(CALLES[i]), width=g)
    texto(d, (w / 2, h / 2), str(i + 1), r * 1.75, (34, 28, 34), grosor=800)
    return im


# --- La piel -------------------------------------------------------------------------------------------------------------------

#: Dónde está cada cara en la imagen: x, y, ancho y alto.
CARA = {"derecha": (0, 8, 8, 8), "frente": (8, 8, 8, 8), "izquierda": (16, 8, 8, 8), "nuca": (24, 8, 8, 8), "coronilla": (8, 0, 8, 8), "papada": (16, 0, 8, 8)}
MORRO = {"derecha": (16, 17, 1, 3), "frente": (17, 17, 4, 3), "izquierda": (21, 17, 1, 3), "arriba": (17, 16, 4, 1), "abajo": (21, 16, 4, 1)}
PATA = (0, 20, 16, 6)


class Piel:
    """La imagen de un cerdo. Los costados se dibujan de perfil, con el morro a la derecha, y se colocan tumbados, como los lleva el modelo."""

    def __init__(self, i, base, tripa=None, casco=(92, 58, 56), hocico=None, grano=0.05):
        self.i, self.base, self.azar = i, base, np.random.default_rng(40 + i)
        self.im = Image.new("RGB", (64 * G, 64 * G), base)
        self.d = ImageDraw.Draw(self.im)
        self.lado = Image.new("RGB", (16 * G, 8 * G), base)
        self.lomo = Image.new("RGB", (10 * G, 16 * G), base)
        self.grano = grano
        tripa, hocico = tripa or mezcla(base, BLANCO, 0.12), hocico or mezcla(base, (190, 70, 90), 0.35)
        self.tripa = tripa
        for q in MORRO.values():
            self.caja(q, hocico)
        self.caja((36, 16, 10, 16), tripa)
        self.caja((PATA[0], PATA[1] + 4.5, 16, 1.5), casco)
        self.caja((8, 16, 4, 4), casco)
        x, y, *_ = MORRO["frente"]
        for u in (0.5, 2.5):
            self.caja((x + u, y + 1, 1, 1.5), oscuro(hocico, 0.42))

    def caja(self, q, c):
        x, y, w, h = q
        self.d.rectangle((round(x * G), round(y * G), round((x + w) * G) - 1, round((y + h) * G) - 1), fill=c)

    def en(self, cara, filas, colores, x=0, y=0):
        """Un dibujo de letras en esa cara de la cabeza, a medio punto cada una."""
        x0, y0, *_ = CARA[cara]
        for f, fila in enumerate(filas):
            for c, q in enumerate(fila):
                if q in colores:
                    self.im.putpixel((x0 * G + x + c, y0 * G + y + f), colores[q])

    def cinta(self, y, alto, color):
        """Alrededor de la cabeza."""
        self.caja((0, 8 + y, 32, alto), color)

    def motas(self, cuantas, color, tam=(1, 1), costillas=True):
        """Repartidas por todo el cuerpo."""
        def en(im, w, h, n):
            d = ImageDraw.Draw(im)
            for _ in range(n):
                x, y = self.azar.integers(0, w), self.azar.integers(0, h)
                a, b = (int(self.azar.integers(1, t + 1)) for t in tam)
                d.rectangle((x, y, x + a - 1, y + b - 1), fill=color)
        en(self.lado, *self.lado.size, cuantas)
        en(self.lomo, *self.lomo.size, cuantas)
        for q in (CARA["derecha"], CARA["izquierda"], CARA["nuca"], CARA["coronilla"], (0, 20, 16, 4)):
            trozo = Image.new("RGB", (q[2] * G, q[3] * G), self.base)
            trozo.paste(self.im.crop((q[0] * G, q[1] * G, (q[0] + q[2]) * G, (q[1] + q[3]) * G)))
            en(trozo, *trozo.size, max(2, cuantas * q[2] * q[3] // 160))
            self.im.paste(trozo, (q[0] * G, q[1] * G))

    def cuello(self, colores, desde=0.0, ancho=1.0):
        """Un collar o una bufanda: rodea el cuerpo junto a la cabeza. @param colores se van alternando"""
        n = round(ancho * G)
        for im, largo, tumbado in ((self.lado, 8 * G, False), (self.lomo, 10 * G, True)):
            for k in range(largo):
                c = colores[k // G % len(colores)] if len(colores) > 1 else colores[0]
                for v in range(n):
                    p = round(desde * G) + v
                    im.putpixel((k, p) if tumbado else (16 * G - 1 - p, k), c)
        for k in range(10 * G):
            for v in range(n):
                self.im.putpixel((36 * G + k, 16 * G + round(desde * G) + v), colores[k // G % len(colores)])

    def hecha(self):
        lado, lomo = self.lado, self.lomo
        self.im.paste(lado.transpose(Image.Transpose.ROTATE_90), (28 * G, 16 * G))
        self.im.paste(lado.transpose(Image.Transpose.FLIP_LEFT_RIGHT).transpose(Image.Transpose.ROTATE_270), (46 * G, 16 * G))
        self.im.paste(lomo, (54 * G, 16 * G))
        a = np.asarray(self.im).astype(float) * (1 + self.azar.uniform(-self.grano, self.grano, (64 * G, 64 * G, 1)))
        im = Image.fromarray(np.clip(a, 0, 255).astype("uint8")).convert("RGBA").resize((64 * K, 64 * K), Image.Resampling.NEAREST)
        # El paño: a los dos lados y encima, con más detalle que la piel.
        i, c = self.i, CALLES[self.i]
        lado = pano(i, 9 * K, 7 * K)
        for x, vuelta, quita in ((28, 90, 0), (47, -90, 0)):
            im.paste(lado.rotate(vuelta, expand=True), (x * K, 20 * K))
        lomo = Image.new("RGBA", (10 * K, 9 * K), c)
        d = ImageDraw.Draw(lomo)
        for y in (0, 9 * K - 6):
            d.rectangle((0, y, 10 * K - 1, y + 5), fill=oscuro(c))
        texto(d, (5 * K, 4.5 * K), str(i + 1), 7 * K, (255, 252, 244), 4, oscuro(c), grosor=800)
        im.paste(lomo, (54 * K, 20 * K))
        im.paste((*oscuro(c, 0.8), 255), (36 * K, 21 * K, 46 * K, 23 * K))  # la cincha
        return im


def ojos(p, filas, colores, y=5):
    p.en("frente", filas, colores, 0, y)


def torrezno():
    corteza, tostado, claro = (206, 128, 58), (150, 78, 34), (240, 186, 112)
    p = Piel(0, corteza, (232, 170, 112), hocico=(186, 100, 60))
    d = ImageDraw.Draw(p.lado)
    for y, c in ((0, tostado), (1, oscuro(corteza, 0.88)), (9, claro), (10, claro), (13, claro)):  # corteza arriba y, abajo, las vetas
        d.line((0, y, 32, y), fill=c)
    p.motas(26, tostado, (3, 1))
    p.motas(14, claro, (1, 1))
    p.cinta(0.5, 1.5, CALLES[0])
    p.cinta(0.5, 0.5, mezcla(CALLES[0], BLANCO, 0.25))
    ojos(p, [".dd..........dd.", "..ddd......ddd..", "..wwn......nww..", "..wwn......nww.."], dict(d=(84, 40, 18), w=BLANCO, n=NEGRO), 4)
    return p


def salchichon():
    carne, grasa = (158, 48, 52), (246, 214, 200)
    p = Piel(1, carne, (176, 66, 66), hocico=(206, 112, 104), casco=(70, 26, 30))
    p.motas(46, grasa, (2, 2))
    p.motas(22, (104, 26, 34), (1, 1))
    ojos(p, [".bbbb......bbbb.", ".wwnn......nnww.", ".wwnn......nnww.", "................", "................", "g..............g", "..............gg", ".g..............", "gg...........g.."], dict(b=(104, 26, 34), w=BLANCO, n=NEGRO, g=grasa), 5)
    p.cuello([CALLES[1]], 0.5, 1.5)
    return p


def panceta():
    magro, veta, grasa = (226, 122, 124), (200, 82, 92), (253, 230, 212)
    p = Piel(2, (244, 176, 170), grasa, hocico=(238, 136, 146), casco=(150, 40, 62))
    for im, w in ((p.lado, 32), (p.lomo, 32)):
        d = ImageDraw.Draw(im)
        for k, c in enumerate((veta, magro, grasa, grasa, magro, veta, magro, grasa) * 3):
            if im is p.lado:
                d.line((0, 15 - k, w, 15 - k), fill=c)
            else:
                d.line((k, 0, k, w), fill=c)
    ojos(p, ["l.l.l......l.l.l", ".lllll....lllll.", "..zzz......zzz..", "..wwn......nww..", "..wwn......nww..", "................", ".ss..........ss.", ".ss..........ss."], dict(l=NEGRO, z=(120, 176, 226), w=BLANCO, n=(66, 38, 40), s=(250, 132, 142)), 2)
    p.en("frente", ["rrrrrr", ".rrrr."], dict(r=(206, 28, 58)), 5, 14)
    p.cuello([BLANCO, (222, 214, 226)], 0.5, 1)
    return p


def lomo():
    pelo, plata, brillo = (72, 74, 84), (186, 194, 206), (232, 238, 244)
    p = Piel(3, pelo, (98, 100, 110), hocico=(126, 112, 120), casco=(34, 34, 40))
    d = ImageDraw.Draw(p.lado)
    d.rectangle((0, 0, 23, 6), fill=plata)
    d.line((0, 7, 21, 7), fill=mezcla(pelo, plata, 0.5))
    d.line((0, 1, 23, 1), fill=brillo)
    d = ImageDraw.Draw(p.lomo)
    d.rectangle((0, 8, 19, 31), fill=plata)
    for x in (4, 9, 15):
        d.line((x, 8, x, 31), fill=brillo)
    p.motas(10, oscuro(pelo, 0.8), (2, 1))
    ojos(p, ["ddddd......ddddd", "dddddd....dddddd", "..wwn......nww..", "..www......www.."], dict(d=(40, 40, 48), w=BLANCO, n=NEGRO), 3)
    p.cuello([(250, 204, 74), (206, 146, 34)], 0.5, 1)
    p.caja((0, 22, 16, 1), CALLES[3])  # muñequeras
    return p


def secreto():
    pelo = (88, 78, 84)
    p = Piel(4, pelo, (112, 98, 102), hocico=(158, 118, 122), casco=(36, 30, 34))
    p.motas(18, (106, 95, 100), (2, 1))
    p.motas(10, (66, 58, 64), (3, 1))
    p.en("frente", ["....mmmm", "mmmm...."], dict(m=(190, 120, 124)), 4, 14)
    p.cuello([(196, 164, 116)], 0, 1)  # el cuello de la gabardina
    p.cuello([(168, 134, 88)], 1, 0.5)
    return p


def butifarra():
    p = Piel(5, (244, 222, 204), (250, 236, 222), hocico=(236, 170, 166), casco=(140, 96, 84))
    p.motas(34, (150, 118, 104), (1, 1))
    p.motas(12, (212, 178, 160), (2, 1))
    ojos(p, ["..nnn......nnn..", ".nwwn......nwwn.", ".nwnn......nwnn.", "..nnn......nnn..", "................", ".ss..........ss.", ".ss..........ss."], dict(n=NEGRO, w=BLANCO, s=(250, 160, 160)), 3)
    p.cuello([CALLES[5]], 0.5, 1.5)
    return p


@lru_cache
def piel(i):
    return [torrezno, salchichon, panceta, lomo, secreto, butifarra][i]().hecha()


@lru_cache
def barro():
    """Lo que se les queda al cruzar el charco: una sola imagen para los seis, encima de la suya."""
    n, k = 64, 4
    dado = np.random.default_rng(3)
    a = np.zeros((n * 2, n * 2), bool)
    v = dado.random(a.shape)
    y, x = np.mgrid[0:n * 2, 0:n * 2] / 2
    dentro = lambda q: (x >= q[0]) & (x < q[0] + q[2]) & (y >= q[1]) & (y < q[1] + q[3])
    a |= dentro((0, 22, 16, 4)) & (v < 0.35 + (y - 22) * 0.22)  # las patas
    a |= dentro((8, 16, 4, 4))
    a |= dentro((36, 16, 10, 16)) & (v < 0.75)  # la barriga
    a |= dentro((28, 16, 8, 16)) & (v < np.clip((x - 32) * 0.26, 0, 1))  # los costados, por abajo
    a |= dentro((46, 16, 8, 16)) & (v < np.clip((50 - x) * 0.26, 0, 1))
    a |= dentro((0, 8, 32, 8)) & (v < np.clip((y - 12) * 0.14, 0, 1))  # la cara
    a |= dentro((16, 16, 10, 4)) & (v < 0.35)
    tono = np.where(dado.random(a.shape)[..., None] < 0.4, np.array([[(84, 58, 40)]]), np.array([[(66, 45, 32)]]))
    im = Image.fromarray(np.dstack([tono, a * 255]).astype("uint8"), "RGBA")
    return im.resize((n * k, n * k), Image.Resampling.NEAREST)


def espejo(*cajas):
    """Esas cajas y las mismas al otro lado."""
    return [q for c in cajas for q in (c, (-c[3], c[1], c[2], -c[0], c[4], c[5], *c[6:]))]


# --- Lo de la cabeza -------------------------------------------------------------------------------------------------------------

PAJA, CINTA, LANA, LANA2, FIELTRO = (246, 212, 112), (222, 66, 96), (204, 40, 46), (170, 28, 36), (62, 58, 66)
TOSTADO, DORADO, CUERO, LATON, CRISTAL = (178, 96, 40), (238, 176, 88), (112, 70, 44), (214, 168, 74), (130, 206, 250)

#: Cada caja: x0, y0, z0, x1, y1, z1 y color y, si va inclinada, (eje, grados).
GORROS = (
    # Torrezno: la cresta de corteza y el nudo de la cinta.
    [(-1, 8, -3.6, 1, 9.6, -1.6, DORADO), (-1.2, 8, -1.8, 1.2, 10.6, 0.4, TOSTADO), (-0.9, 8, 0.2, 0.9, 10.1, 2.2, DORADO), (-0.7, 8, 2, 0.7, 9.2, 3.6, TOSTADO),
     (-1, 5.4, 4.3, 1, 7.8, 5.5, oscuro(CALLES[0], 0.8)), (-3.4, 2.2, 4.8, -1.8, 6.4, 5.3, CALLES[0], ("z", -24)), (1.4, 1.4, 4.8, 3, 6.2, 5.3, CALLES[0], ("z", 18))],
    # Salchichón: el casco de aviador, con las gafas en la frente.
    [(-4.8, 6.2, -4.8, 4.8, 8.9, 4.8, CUERO), *espejo((4.4, 1.4, -1.6, 5, 6.4, 2.6, CUERO), (4.7, 0.2, -0.4, 5.1, 1.6, 1, LATON)), (-1.2, 8.9, -4.8, 1.2, 9.3, 4.8, oscuro(CUERO, 0.75)),
     (-4.95, 6.7, -4.95, 4.95, 7.7, 4.95, (48, 40, 44)), *espejo((0.4, 5.9, -5.9, 4.2, 8.7, -4.9, LATON), (0.9, 6.4, -6.1, 3.7, 8.2, -5.8, CRISTAL), (1.3, 7.5, -6.2, 2.1, 8, -6, BLANCO))],
    # Doña Panceta: la pamela, con su flor.
    [(-7, 8.1, -7, 7, 8.8, 7, PAJA), (-4.3, 8.8, -4.3, 4.3, 11.8, 4.3, mezcla(PAJA, BLANCO, 0.2)), (-4.6, 8.8, -4.6, 4.6, 10, 4.6, CINTA),
     (2.6, 9, -5.8, 5.4, 11.8, -4.6, (252, 246, 250)), (3.1, 8.5, -5.7, 4.9, 12.3, -4.7, (250, 206, 222)), (2.1, 9.5, -5.7, 5.9, 11.3, -4.7, (250, 206, 222)), (3.3, 9.7, -6.2, 4.7, 11.1, -5.6, (250, 196, 60))],
    # Lomo Plateado: la gorra hacia atrás.
    [(-4.8, 6.6, -4.8, 4.8, 9.6, 4.8, CALLES[3]), (-3.8, 6.6, 4.8, 3.8, 7.4, 8.4, oscuro(CALLES[3], 0.7)), (-2, 6.6, -5, 2, 7.9, -4.7, (40, 40, 48)), (-2.4, 6.4, -5.05, 2.4, 6.9, -4.6, oscuro(CALLES[3], 0.7)),
     (-0.7, 9.6, -0.7, 0.7, 10.1, 0.7, BLANCO), *espejo((4.7, 7.2, -1.4, 4.95, 9.2, 1.4, BLANCO))],
    # Secreto Ibérico: sombrero y gafas de sol.
    [(-6.2, 7.5, -6.2, 6.2, 8.1, 6, FIELTRO), (-4.4, 8.1, -4.2, 4.4, 11.2, 4.2, mezcla(FIELTRO, BLANCO, 0.08)), (-4.6, 8.1, -4.4, 4.6, 9.3, 4.4, CALLES[4]), *espejo((1, 11.2, -4, 4.2, 12, 4, FIELTRO)),
     *espejo((0.5, 3.9, -5.2, 4.5, 6.1, -4.5, (22, 20, 26)), (4.5, 5, -4.8, 4.9, 5.7, 1, (22, 20, 26)), (3.1, 5.2, -5.3, 4.1, 5.8, -5.1, (130, 150, 190))), (-0.6, 5.2, -5, 0.6, 5.8, -4.6, (22, 20, 26))],
    # Butifarra: la barretina, caída a un lado.
    [(-4.8, 6.9, -4.8, 4.8, 8.4, 4.8, (40, 30, 34)), (-4.5, 8.4, -4.5, 4.5, 10.8, 4.5, LANA), (-3.6, 10.8, -3.8, 4.4, 12.6, 3.8, LANA), (2.6, 9.2, -3.6, 7.4, 12.2, 2.6, LANA2), (5, 5.4, -3.4, 8.2, 10.4, 2, LANA), (5.4, 3.2, -2.8, 7.8, 5.6, 0.8, LANA2)],
)


# --- El retrato -----------------------------------------------------------------------------------------------------------------

def suelto(c, w, h, azar):
    w, h = max(1, round(w * 2)), max(1, round(h * 2))
    a = np.empty((h, w, 4))
    a[..., :3] = np.array(c) * (1 + azar.uniform(-0.05, 0.05, (h, w, 1)))
    a[..., 3] = 255
    return np.clip(a, 0, 255)


LUZ = dict(north=1, up=1.12, down=0.62, east=0.82, west=0.82, south=0.7)


class Retrato:
    def __init__(self, unidades, vuelta, cabeceo, detalle=420):
        self.f = Foto(detalle, unidades * 1.5, -99, math.radians(vuelta), -math.radians(cabeceo))
        self.azar = np.random.default_rng(7)

    def caja(self, x0, y0, z0, x1, y1, z1, caras, gira=None, hincha=0.0):
        """@param caras un color o la imagen de cada cara"""
        a, b = (-x1 - hincha, y0 - hincha, z0 - hincha), (-x0 + hincha, y1 + hincha, z1 + hincha)
        m, c = np.eye(3), np.zeros(3)
        if gira:
            m, c = giro(gira[0], math.radians(-gira[1])), np.array([-(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2])
        w, h, d = x1 - x0, y1 - y0, z1 - z0
        for cara, (u, v) in dict(north=(w, h), up=(w, d), down=(w, d), east=(d, h), west=(d, h), south=(w, h)).items():
            t = suelto(caras, u, v, self.azar) if isinstance(caras, tuple) else np.asarray(caras[cara]).astype(float).copy()
            t[..., :3] = np.clip(t[..., :3] * LUZ[cara], 0, 255)
            self.f.cara(cara, a, b, t, (0, 0, 1, 1), m, c)

    def cerdo(self, i, solo_cabeza=False, posturas=None, sube=0.0):
        """@param posturas para dibujarlo en marcha: el giro de «cuerpo» y el de cada «pata», según dónde está. @param sube lo que se levanta del suelo"""
        im = piel(i)
        self.f.postura = posturas and posturas["cuerpo"]
        q = lambda x, y, w, h: im.crop((x * K, y * K, (x + w) * K, (y + h) * K))
        y, z = (0, 0) if solo_cabeza else (8 + sube, -10)
        caras = dict(north=q(*CARA["frente"]), up=q(*CARA["coronilla"]), down=q(*CARA["papada"]), west=q(*CARA["izquierda"]), east=q(*CARA["derecha"]), south=q(*CARA["nuca"]))
        self.caja(-4, y, z - 4, 4, y + 8, z + 4, caras, hincha=0.5)
        self.caja(-2, y + 1, z - 5, 2, y + 4, z - 4, dict(north=q(*MORRO["frente"]), up=q(*MORRO["arriba"]), down=q(*MORRO["abajo"]), west=q(*MORRO["izquierda"]), east=q(*MORRO["derecha"]), south=q(*MORRO["frente"])), hincha=0.5)
        for x0, y0, z0, x1, y1, z1, c, *g in GORROS[i]:
            self.caja(x0, y + y0, z + z0, x1, y + y1, z + z1, c, g[0] if g else None)
        if solo_cabeza:
            return self
        gira = lambda t, n: t.transpose(n)
        R = Image.Transpose
        self.caja(-5, 6 + sube, -8, 5, 14 + sube, 8, dict(north=q(36, 8, 10, 8), south=q(46, 8, 10, 8), up=q(54, 16, 10, 16), down=q(36, 16, 10, 16), east=gira(q(28, 16, 8, 16), R.ROTATE_270), west=gira(q(46, 16, 8, 16), R.ROTATE_90)), hincha=0.5)
        for x in (-3, 3):
            for w in (-5, 7):
                p = q(4, 20, 4, 6)
                self.f.postura = posturas and posturas["pata"](x, w)
                self.caja(x - 2, sube, w - 2, x + 2, 6 + sube, w + 2, dict(north=p, south=p, east=p, west=p, up=p, down=p), hincha=0.45)
        return self

    def revelar(self, lado):
        from generar_iconos_titulo import Mini
        return Mini.revelar(self, lado)


@lru_cache
def cabeza(i, lado):
    return Retrato(19, 24, 12).cerdo(i, True).revelar(lado)


@lru_cache
def entero(i, lado):
    return Retrato(30, 38, 14).cerdo(i).revelar(lado)


# --- El público ------------------------------------------------------------------------------------------------------------------

def cara(filas, base, **colores):
    """La de un muñeco: ocho por ocho letras sobre su color."""
    return base, tuple(filas), dict(n=NEGRO, w=BLANCO, **colores)


OJOS = ("........", "........", ".wn..nw.", ".wn..nw.")
#: Los que animan en la grada: color de la cabeza con su cara, color de la ropa y lo que llevan de más, desde lo alto del asiento.
OVEJA, VACA, RANA, ZORRO, CONEJO, PANDA = (240, 236, 226), (120, 78, 52), (104, 172, 76), (232, 134, 52), (206, 178, 148), (246, 246, 242)
PIEL, PIEL2 = (232, 180, 142), (150, 100, 70)
PUBLICO = (
    # Un carnicero con mucho interés, una rana y una oveja.
    ((cara((*OJOS, "..mmmm..", ".mm..mm.", "........", "........"), PIEL, m=(74, 44, 30)), 0, [(-4.4, 16.6, -4.4, 4.4, 20.4, 4.4, BLANCO), (-4.7, 16.2, -4.7, 4.7, 17.4, 4.7, (226, 226, 230)), (-2.8, 0, -3, 2.8, 7.4, -2.4, BLANCO), (5.9, 15, -0.4, 6.7, 21, 0.4, (200, 206, 214)), (5, 20.4, -0.4, 7.6, 21.2, 0.4, (200, 206, 214)), *((x, 21.2, -0.4, x + 0.6, 23, 0.4, (200, 206, 214)) for x in (5, 6, 7))]),
     (cara(("........", "........", "........", "........", "nnnnnnnn", ".rrrrrr.", "........", "........"), RANA, r=(220, 90, 100)), 3, [*espejo((1.2, 16.4, -3.4, 4, 19, -0.6, RANA), (1.7, 17, -3.8, 3.5, 18.6, -3.3, BLANCO), (2.2, 17.2, -4, 3, 18.4, -3.7, NEGRO))]),
     (cara(("oooooooo", "oo....oo", "o.n..n.o", "o.n..n.o", "o..ss..o", "o......o", "oo.rr.oo", "oooooooo"), (222, 190, 170), o=OVEJA, s=(236, 150, 160), r=(190, 70, 80)), 1, [(-4.6, 15.6, -3.4, 4.6, 18.6, 4.6, OVEJA), *espejo((4, 12, -1, 5.8, 14.4, 1, (222, 190, 170)))])),
    # Una vaca, un zorro y un aficionado con gorra.
    ((cara(("..wwww..", "..wwww..", "wn.ww.nw", "wn.ww.nw", ".pppppp.", ".pnppnp.", ".pppppp.", "..pppp.."), VACA, p=(238, 176, 170)), 2, [*espejo((4, 15.6, -1, 5.4, 17, 0.6, (236, 224, 196)), (4.6, 17, -1, 5.4, 19, 0.6, (236, 224, 196)))]),
     (cara(("........", "........", ".wn..nw.", ".wn..nw.", "w......w", "ww.nn.ww", "wwwwwwww", ".wwwwww."), ZORRO), 4, [*espejo((1.6, 16.6, -1, 4.2, 20, 0.6, ZORRO), (2.2, 17, -1.2, 3.6, 18.8, -0.9, (60, 40, 40)))]),
     (cara((*OJOS, "...ss...", "........", ".rrrrrr.", "..rrrr.."), PIEL, s=(206, 146, 110), r=(140, 40, 44)), 0, [(-4.4, 14.8, -4.4, 4.4, 18, 4.4, CALLES[0]), (-3.6, 14.8, -7.6, 3.6, 15.6, -4.4, oscuro(CALLES[0], 0.75))])),
    # Un conejo, una aficionada con moño y un panda.
    ((cara(("........", "........", ".wn..nw.", ".wn..nw.", "...ss...", "...nn...", "...ww...", "...ww..."), CONEJO, s=(240, 150, 160)), 5, [*espejo((0.8, 16.8, -0.8, 2.8, 24, 0.6, CONEJO), (1.2, 17.6, -1, 2.4, 23, -0.7, (240, 180, 180)))]),
     (cara((*OJOS, "........", ".s....s.", "..rrrr..", "...rr..."), PIEL2, s=(196, 110, 90), r=(190, 40, 60)), 2, [(-4.4, 14.4, -4.3, 4.4, 17.6, 4.6, (52, 32, 28)), *espejo((3.6, 9.6, -1, 4.6, 16, 4.6, (52, 32, 28))), (-2, 17.6, -0.6, 2, 21, 3.4, (52, 32, 28))]),
     (cara(("........", "........", "nnn..nnn", "nwn..nwn", ".nn..nn.", "...nn...", "..n..n..", "........"), PANDA), 3, [*espejo((2.4, 16.2, -1.2, 5, 18.8, 1, NEGRO))])),
)


def grupo(n):
    """Tres del público, sentados uno al lado de otro, con los brazos en alto y un banderín de su cerdo."""
    cajas = []
    for k, (rostro, calle, extras) in enumerate(PUBLICO[n]):
        x, c, piel_ = 14.6 * (k - 1), CALLES[calle], rostro[0]
        suyo = [(-3.6, 0, -2.4, 3.6, 8.8, 2.6, c), (-3.6, 0, -6, 3.6, 2.8, -2.4, (52, 60, 84)), (-4, 8.8, -4, 4, 16.8, 4, rostro), *espejo((3.4, 6.4, -1.2, 5.6, 13, 1.2, c)), (3.6, 13, -1, 5.4, 15, 1, piel_), (-5.4, 13, -1, -3.6, 15, 1, piel_)]
        if not (n == 0 and k == 0):  # el carnicero ya lleva su tenedor
            suyo += [(4.2, 15, -0.3, 4.8, 24, 0.3, (240, 226, 196)), (4.8, 19.4, -0.2, 8.4, 23.8, 0.2, c), (8.4, 20.5, -0.2, 9.3, 22.7, 0.2, c)]
        cajas += [(q[0] + x, q[1], q[2], q[3] + x, *q[4:]) for q in suyo + extras]
    return cajas


def postes(entre, calles):
    """Las banderas donde dan la vuelta: una por calle. A escala 4, con el centro entre la tercera y la cuarta."""
    cajas = []
    for i, c in enumerate(CALLES[:calles]):
        x = (i - (calles - 1) / 2) * entre * 4  # vistas desde la meta, la primera queda a la izquierda
        cajas += [(x - 0.55, 0, -0.55, x + 0.55, 0.35, 0.55, c), (x - 0.16, 0, -0.16, x + 0.16, 8.2, 0.16, (250, 246, 236)), (x - 0.22, 8.2, -0.22, x + 0.22, 8.6, 0.22, (250, 204, 74)), (x + 0.16, 5.6, -0.08, x + 2.4, 8, 0.08, c), (x + 2.4, 6.1, -0.08, x + 3, 7.5, 0.08, c)]
    return cajas


def flecha():
    """La que señala el cerdo por el que ha apostado cada uno. Plana, porque siempre mira a quien la ve, y con el borde oscuro para que se distinga sobre la tierra y sobre los cerdos."""
    oro, claro, sombra, borde = (255, 200, 40), (255, 240, 160), (232, 148, 24), (64, 30, 12)
    cajas = [(-3.6, 7, -1, 3.6, 16, 1, borde), (-2.4, 7.2, -1.4, 2.4, 14.8, 1.4, oro), (-2.4, 8.4, -1.5, -1.2, 14.8, 1.5, claro), (-2.4, 13.6, -1.5, 1.2, 14.8, 1.5, claro), (1.2, 8.4, -1.5, 2.4, 13.6, 1.5, sombra)]
    for k in range(7):
        ancho, y = 8.4 - 1.2 * k, 7.2 - 1.2 * k
        cajas.append((-ancho, y, -1, ancho, y + 1.2, 1, borde))
        if 0 < k < 6:
            cajas += [(-ancho + 1.2, y, -1.4, ancho - 1.2, y + 1.2, 1.4, oro if k > 1 else claro), (ancho - 2.4, y, -1.5, ancho - 1.2, y + 1.2, 1.5, sombra)]
    return cajas


# --- Lo mismo, como modelo de Minecraft -------------------------------------------------------------------------------------------

def modelo(cajas, eje=(0, 0, 0)):
    """Los rectángulos y su imagen: un cuadro de ocho por ocho por color o por cara dibujada. @param eje el punto de las cajas que queda en el centro del modelo"""
    azar, cuadros = np.random.default_rng(11), {}

    def cuadro(c):
        if c not in cuadros:
            base = c if isinstance(c[0], int) else c[0]
            a = np.array(base) * (1 + azar.uniform(-0.045, 0.045, (8, 8, 1)))
            if base is not c:
                for f, fila in enumerate(c[1]):
                    for k, q in enumerate(fila):
                        if q != ".":
                            a[f, k] = dict(c[2])[q]
            cuadros[c] = len(cuadros), np.clip(a, 0, 255).astype("uint8")
        return cuadros[c][0]

    elementos = []
    for x0, y0, z0, x1, y1, z1, c, *g in cajas:
        a, b = (-x1, y0, z0), (-x0, y1, z1)
        dibujada = not isinstance(c[0], int)
        clave = (c[0], c[1], tuple(sorted(c[2].items()))) if dibujada else c
        w, h, d = (q - p for p, q in zip(a, b))
        caras = {}
        for lado, (u, v) in dict(north=(w, h), south=(w, h), east=(d, h), west=(d, h), up=(w, d), down=(w, d)).items():
            n = cuadro(clave if dibujada and lado == "north" else c[0] if dibujada else c)
            u, v = (8, 8) if dibujada and lado == "north" else (min(8, max(1, round(u))), min(8, max(1, round(v))))
            caras[lado] = [n, u, v]
        e = {"from": [round(p - q + 8, 3) for p, q in zip(a, eje)], "to": [round(p - q + 8, 3) for p, q in zip(b, eje)], "faces": caras}
        if g:
            e["rotation"] = {"origin": [round((p + q) / 2 - r + 8, 3) for p, q, r in zip(a, b, eje)], "axis": g[0][0], "angle": -g[0][1]}
        elementos.append(e)
    lado = 32 if len(cuadros) <= 16 else 64
    im, por = Image.new("RGBA", (lado, lado)), lado // 8
    for n, a in cuadros.values():
        im.paste(Image.fromarray(a), (n % por * 8, n // por * 8))
    m = 16 / lado
    for e in elementos:
        e["faces"] = {q: {"uv": [n % por * 8 * m, n // por * 8 * m, (n % por * 8 + u) * m, (n // por * 8 + v) * m], "texture": "#t"} for q, (n, u, v) in e["faces"].items()}
    return elementos, im


if __name__ == "__main__":
    hoja = Image.new("RGBA", (6 * 330, 1310), (58, 34, 34, 255))
    for i in range(6):
        hoja.alpha_composite(entero(i, 320), (i * 330 + 5, 5))
        hoja.alpha_composite(cabeza(i, 320), (i * 330 + 5, 335))
    for n in range(len(PUBLICO)):
        f = Retrato(52, 24, 12)
        for x0, y0, z0, x1, y1, z1, c, *g in grupo(n):
            if isinstance(c[0], int):
                f.caja(x0, y0, z0, x1, y1, z1, c, g[0] if g else None)
            else:
                lisa = suelto(c[0], x1 - x0, y1 - y0, f.azar)
                f.caja(x0, y0, z0, x1, y1, z1, {**dict.fromkeys(LUZ, lisa), "north": np.array([[(*({**c[2], ".": c[0]}[q]), 255) for q in fila] for fila in c[1]], float)})
        hoja.alpha_composite(f.revelar(640), (n * 660 + 5, 660))
    hoja.convert("RGB").save(sys.argv[1])
