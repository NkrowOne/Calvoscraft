#!/usr/bin/env python3
"""Los escenarios de los Juegos del Calvo (mod/.../juego/Juegos.java), hechos solo con bloques normales: se ven igual en Java y en Bedrock.

- calva: una cabeza calva gigante con el bigote de oro. Se juega encima de ella.
- menu: paella, tortilla y flan, uno debajo de otro. Se juega encima hasta que no queda comida.
- sarten: una sartén al fuego con huevos, chorizo y patatas para esconderse detrás.
- fortaleza: el patio de armas del Rey Creeper (generar_fortaleza.py).
- plato: el de televisión de «Simón dice», con el presentador asomado detrás. Su boca se abre (juegos.json, «boca»).
- lienzo: el retrato a medio pintar de «Brocha gorda», encima de la mesa de un pintor. Se pinta lo blanco.

Cada uno se escribe como estructura (calvoscraft:juegos/NOMBRE) y juegos.json dice dónde queda el centro del suelo y lo que se puede quitar.
Con --fotos CARPETA los dibuja sin abrir el juego (ver ciudad/visor.py; necesita CALVOS_ASSETS).
"""
import gzip
import hashlib
import json
import math
import struct
import sys
from pathlib import Path

import numpy as np

import generar_fortaleza
from esculpir_juegos import PIEZAS
from generar_fortaleza import fortaleza

RAIZ = Path(__file__).resolve().parents[1] / "mod/src/main/resources"
SALIDA = RAIZ / "resourcepacks/servidor/data/calvoscraft/structure/juegos"
META = RAIZ / "calvoscraft/juegos.json"
VERSION = 5023  # número interno de Minecraft 26.3
M, ALTO = 48, 80  # media anchura y altura del lienzo
X, Y, Z = np.meshgrid(np.arange(-M, M), np.arange(ALTO), np.arange(-M, M), indexing="ij")
XC, ZC = X + 0.0, Z + 0.0
RAD = np.hypot(XC, ZC)
ANG = np.degrees(np.arctan2(ZC, XC)) % 360


class Escena:
    def __init__(self, semilla):
        self.W = np.zeros(X.shape, np.uint16)
        self.paleta, self.ids = ["air"], {"air": 0}
        self.rng = np.random.default_rng(semilla)
        self.azar = self.rng.random(X.shape)
        self.piezas = []

    def id(self, b):
        if b not in self.ids:
            self.ids[b] = len(self.paleta)
            self.paleta.append(b)
        return self.ids[b]

    def pinta(self, donde, *bloques, si=None):
        """bloques: uno, o varios con su parte: ("a", 0.7), ("b", 0.3)."""
        if len(bloques) == 1 and isinstance(bloques[0], str):
            self.W[donde] = self.id(bloques[0])
            return
        total, suma = sum(p for _, p in bloques), 0.0
        for b, p in bloques:
            self.W[donde & (self.azar >= suma / total) & (self.azar < (suma + p) / total)] = self.id(b)
            suma += p

    def pon(self, x, y, z, b):
        x, y, z = int(round(x)), int(round(y)), int(round(z))
        if -M <= x < M and 0 <= y < ALTO and -M <= z < M:
            self.W[x + M, y, z + M] = self.id(b)

    def ver(self, x, y, z):
        return self.paleta[self.W[int(x) + M, int(y), int(z) + M]]


def bola(c, r, p=2.0):
    """Elipsoide; con p mayor que 2 es más cuadrado. Menor que 1 por dentro."""
    r = r if hasattr(r, "__len__") else (r, r, r)
    return np.abs((XC - c[0]) / r[0]) ** p + np.abs((Y - c[1]) / r[1]) ** p + np.abs((ZC - c[2]) / r[2]) ** p


def tubo(puntos, radios, n=60):
    """Un cuerpo largo que pasa por esos puntos."""
    p = np.array(puntos, float)
    q = np.vstack((2 * p[0] - p[1], p, 2 * p[-1] - p[-2]))
    t = np.linspace(0, len(p) - 1, n)
    i = np.minimum(t.astype(int), len(p) - 2)
    u = (t - i)[:, None]
    a, b, c, d = q[i], q[i + 1], q[i + 2], q[i + 3]
    s = 0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u**3)
    g = np.interp(t, np.arange(len(radios)), radios)
    dentro = np.zeros(X.shape, bool)
    for (x, y, z), r in zip(s, g):
        dentro |= (XC - x) ** 2 + (Y - y) ** 2 + (ZC - z) ** 2 < r * r
    return dentro


def superficie(lleno):
    """Lo que toca el aire por algún lado: lo de dentro no se ve y no hace falta."""
    m = np.pad(lleno, 1)
    dentro = m[2:, 1:-1, 1:-1] & m[:-2, 1:-1, 1:-1] & m[1:-1, 2:, 1:-1] & m[1:-1, :-2, 1:-1] & m[1:-1, 1:-1, 2:] & m[1:-1, 1:-1, :-2]
    return lleno & ~dentro


# --- La grada: desde donde miran, y tiran tomates, los que ya han perdido ---------------------------------
COLORES = ("light_blue", "yellow", "white", "red", "lime", "orange")


def grada(e, y, r0=27):
    r1 = r0 + 6
    suelo = (RAD >= r0) & (RAD < r1) & (Y == y)
    e.pinta(suelo, "smooth_quartz")
    e.pinta(suelo & (RAD >= r0 + 1.2) & (RAD < r0 + 2.4), "light_blue_concrete")
    e.pinta((RAD >= r0) & (RAD < r0 + 1) & (Y == y), "gold_block")
    e.pinta((RAD >= r0 + 0.6) & (RAD < r1 - 0.6) & (Y == y - 1), "blue_concrete")
    e.pinta((RAD >= r0 + 1.8) & (RAD < r1 - 1.8) & (Y == y - 2), "blue_concrete")
    luces = (RAD >= r0 + 2.4) & (RAD < r1 - 2.4) & (Y == y - 3) & (np.floor(ANG / 7.5) % 2 == 0)
    e.pinta(luces, "verdant_froglight[axis=y]" if y % 2 else "pearlescent_froglight[axis=y]")
    # Un banco corrido a rayas y, detrás, una barandilla que no se puede saltar.
    e.pinta((RAD >= r1 - 2.2) & (RAD < r1 - 1) & (Y == y + 1), "red_concrete")
    raya = np.floor(ANG / 10) % 2 == 0
    e.pinta((RAD >= r1 - 2.2) & (RAD < r1 - 1) & (Y == y + 1) & raya, "white_concrete")
    e.pinta((RAD >= r1 - 1) & (RAD < r1) & (Y >= y + 1) & (Y <= y + 2), "blue_concrete")
    e.pinta((RAD >= r1 - 1) & (RAD < r1) & (Y > y + 2) & (Y <= y + 5), "barrier")
    postes = 12
    for k in range(postes):
        a = math.radians(360 / postes * k + 15)
        px, pz = (r1 - 0.7) * math.cos(a), (r1 - 0.7) * math.sin(a)
        for h in range(1, 9):
            e.pon(px, y + h, pz, "gold_block" if h in (1, 8) else "white_concrete" if h % 2 else "red_concrete")
        e.pon(px, y + 9, pz, "ochre_froglight[axis=y]")
        # La guirnalda hasta el poste siguiente: cuelga en el medio y lleva banderines.
        for j in range(1, 34):
            f = j / 34
            b = a + math.radians(360 / postes) * f
            h = y + 8 - 2.6 * (1 - (2 * f - 1) ** 2)
            x, z = (r1 - 0.7) * math.cos(b), (r1 - 0.7) * math.sin(b)
            if j % 2 == 0:
                e.pon(x, h, z, "ochre_froglight[axis=y]" if j % 8 == 0 else COLORES[(j // 2 + k) % len(COLORES)] + "_wool")


# --- La calva ------------------------------------------------------------------------------------------------
class reclinada:
    """Mientras dura, las formas se miden como si la cabeza estuviera derecha; en realidad está echada hacia atrás, para que la cara se vea desde la grada."""

    def __init__(self, grados, centro):
        self.a, self.c = math.radians(grados), centro

    def __enter__(self):
        global Y, ZC
        self.antes = Y, ZC
        dy, dz, c, s = Y - self.c[0], ZC - self.c[1], math.cos(self.a), math.sin(self.a)
        Y, ZC = self.c[0] + dy * c + dz * s, self.c[1] + dz * c - dy * s

    def __exit__(self, *_):
        global Y, ZC
        Y, ZC = self.antes


def calva():
    e = Escena(7)
    craneo = bola((0, 30, 0), (19, 14, 19), 2.5) < 1
    cuello = (np.hypot(XC, ZC - 3) < 9) & (Y >= 4) & (Y < 20)
    traje = bola((0, 2, 3), (29, 10, 15), 2.4) < 1
    eco = Y.copy()
    with reclinada(50, (28, 0)):
        cara = bola((0, 24, -1.5), (15.5, 17, 17), 2.2) < 1
        orejas = np.zeros(X.shape, bool)
        for s in (-1, 1):
            orejas |= bola((s * 18.8, 26, 1), (3.2, 6.4, 4.6)) < 1
        cabeza = craneo | cara | cuello
        todo = cabeza | orejas | traje
        fuera = superficie(todo)
        e.pinta(fuera & traje, ("black_concrete", 6), ("gray_concrete", 1))
        piel = fuera & (cabeza | orejas) & ~traje
        e.pinta(piel, "white_terracotta")
        e.pinta(piel & cuello & ~craneo & (eco < 17), ("white_terracotta", 2), ("polished_granite", 1))
        for s in (-1, 1):
            e.pinta(piel & (bola((s * 10.5, 19.5, -15), (4, 3.2, 7)) < 1), ("cherry_planks", 3), ("white_terracotta", 1))
            e.pinta(piel & (bola((s * 21.8, 26, -1), (1.8, 4, 2.6)) < 1), "cherry_planks")
            # Los ojos, abiertos de par en par, miran a los que tiene encima.
            ojo = bola((s * 6.4, 27.5, -16), (4.4, 5, 3.6)) < 1
            e.pinta(ojo, "white_concrete")
            e.pinta(ojo & ((XC - s * 5.4) ** 2 + (Y - 29.4) ** 2 < 5), "black_concrete")
            e.pinta(ojo & (np.abs(XC - s * 5.4 + 0.9) < 0.6) & (np.abs(Y - 30.4) < 0.6), "white_concrete")
            ceja = tubo([(s * 2.4, 33.6, -17), (s * 7, 36.4, -15.6), (s * 12, 34.4, -13.6)], [0.9, 1.5, 0.8])
            e.pinta(ceja, ("gold_block", 5), ("raw_gold_block", 1))
        nariz = bola((0, 23, -19), (3.6, 4, 4)) < 1
        e.pinta(nariz, "white_terracotta")
        e.pinta(nariz & (ZC < -21) & (Y > 21.5), "cherry_planks")
        e.pinta(bola((0, 13.6, -16.5), (4.6, 2.4, 3)) < 1, "red_nether_bricks")
        e.pinta(bola((0, 14.8, -17.4), (3.4, 1, 2.2)) < 1, "smooth_quartz")
        for s in (-1, 1):
            big = tubo([(s * 0.8, 18.8, -19.6), (s * 5, 18.4, -19.8), (s * 10, 16.6, -18.4), (s * 15, 17.6, -16.4), (s * 18, 21.6, -15.4), (s * 16.4, 24, -16)], [1.7, 2.3, 1.9, 1.5, 1.1, 0.8])
            e.pinta(big, ("gold_block", 7), ("raw_gold_block", 1))
            e.pinta(big & (np.floor((XC * s + Y * 0.6) / 1.0) % 4 == 0) & (Y < 18), "raw_gold_block")
    # El brillo de la coronilla, que además resbala.
    e.pinta(craneo & superficie(craneo) & (Y > 34) & (((XC + 6) / 5) ** 2 + ((ZC - 5) / 2.6) ** 2 < 1), "smooth_quartz")
    e.pinta(craneo & superficie(craneo) & (Y > 34) & (((XC + 0.5) / 1.5) ** 2 + ((ZC - 6.5) / 1.5) ** 2 < 1), "smooth_quartz")
    camisa = traje & superficie(traje | cuello) & (ZC < 2) & (np.abs(XC) < 2.5 + (Y - 1) * 0.7)
    e.pinta(camisa, "smooth_quartz")
    for s in (-1, 1):  # la pajarita
        e.pinta((np.abs(XC - s * 4) < 3.6) & (np.abs(Y - 9) < 0.9 + np.abs(XC) * 0.42) & (ZC < -8) & (ZC > -12), "red_concrete")
    e.pinta((np.abs(XC) < 1.6) & (np.abs(Y - 9) < 1.8) & (ZC < -8) & (ZC > -13), "red_terracotta")
    cima = 43
    grada(e, cima + 3)
    return e, cima, 11


# --- El menú del día ------------------------------------------------------------------------------------------
PISOS = (52, 42, 32)
PLATO = 15.5


def menu():
    e = Escena(11)
    a, b, c = PISOS
    disco = RAD < PLATO
    # Primero: paella. El suelo, solo arroz con ocho tiras de pimiento; lo demás, con volumen y apoyado en el borde de la paellera, donde se reconoce.
    p = disco & (Y == a)
    e.pinta(p, "yellow_wool")
    e.pinta(p & (RAD > PLATO - 2.2 + 0.7 * np.sin(np.radians(ANG * 5)) + 0.4 * np.sin(np.radians(ANG * 11))), "orange_terracotta")  # el socarrat
    for k in range(8):
        g = math.radians(k * 45)
        largo, ancho = XC * math.cos(g) + ZC * math.sin(g), -XC * math.sin(g) + ZC * math.cos(g)
        e.pinta(p & (largo > 5) & (largo < 11.5) & (np.abs(ancho) < (0.6 if k % 2 == 0 else 0.8)), "red_concrete")
    e.pinta((RAD >= PLATO) & (RAD < PLATO + 1.5) & (Y >= a - 1) & (Y < a + 2), "polished_deepslate")
    e.pinta((RAD >= PLATO + 0.8) & (RAD < PLATO + 2.2) & (Y == a + 2), "deepslate_tiles")
    for k in range(8):
        g = math.radians(k * 45 + 22.5)
        u, w, h = XC * math.cos(g) + ZC * math.sin(g) - PLATO - 1.4, -XC * math.sin(g) + ZC * math.cos(g), Y - a - 1.0
        fuera = (h >= 0) & (RAD >= PLATO)
        cual = "mejillon" if k % 2 else "limon" if k % 4 else "gamba"
        e.piezas.append((cual, (PLATO + 2.2) * math.cos(g) + 0.5, a + 1.6, (PLATO + 2.2) * math.sin(g) + 0.5, math.degrees(math.atan2(math.cos(g), -math.sin(g)))))
        if k % 2:  # las dos valvas
            for m in (-1, 1):
                q = math.radians(27 * m)
                ancho, largo = w * math.cos(q) - h * math.sin(q), w * math.sin(q) + h * math.cos(q)
                e.pinta(fuera & (np.hypot(ancho / 2.3, (largo - 4.8) / 4.2) < 1) & (np.abs(u - 0.6) < 1.1), "calvoscraft:obra[material=negro]")
        elif k % 4:
            e.pinta(fuera & (np.abs(u - 0.6) < 1.1) & (np.hypot(w, h) < 5.6), "calvoscraft:obra[material=amarillo]")
        else:
            for t in np.linspace(0, 4.1, 40):
                e.pinta(fuera & ((u - 0.6) ** 2 + (w + 3.3 * math.cos(t)) ** 2 + (h - 5.4 - 3.3 * math.sin(t)) ** 2 < 1.5 ** 2), "calvoscraft:obra[material=naranja]")
            e.pinta(fuera & (np.abs(u - 0.6) < 1.1) & (np.abs(w + 3.4) < 1.6) & (h > 1) & (h < 5.5), "calvoscraft:obra[material=rojo]")
    e.pinta((RAD >= PLATO) & (RAD < PLATO + 5) & (Y > a) & (Y < a + 11) & (e.W == 0), "barrier")
    # Segundo: tortilla de patatas, con un corte de porción.
    t = disco & (Y == b)
    ruido = np.sin(XC * 0.42 + 1.3 * np.sin(ZC * 0.3)) + np.sin(ZC * 0.38 + 1.7 * np.sin(XC * 0.27))
    e.pinta(t, "yellow_wool")
    e.pinta(t & (ruido > 0.9), "honeycomb_block")  # por donde está más tostada
    e.pinta(t & (ruido > 1.5), "orange_terracotta")
    e.pinta(t & (RAD > PLATO - 1.6), "orange_terracotta")
    for g in (20, 68):
        g = math.radians(g)
        l = np.abs(-XC * math.sin(g) + ZC * math.cos(g)) < 0.6
        e.pinta(t & l & (XC * math.cos(g) + ZC * math.sin(g) > 0), "smooth_sandstone")
    # Postre: flan con caramelo, nata y una guinda.
    f = disco & (Y == c)
    e.pinta(f, "yellow_wool")
    onda = 10.5 + 1.8 * np.sin(np.radians(ANG * 7)) + 0.8 * np.sin(np.radians(ANG * 11 + 40))
    e.pinta(f & (RAD < onda), "brown_terracotta")
    e.pinta(f & (RAD < onda) & (np.abs(RAD - 7.2) < 0.7) & (ANG > 190) & (ANG < 285), "orange_terracotta")
    e.pinta(f & (RAD < 3.6 + 0.7 * np.sin(np.radians(ANG * 6))), "white_wool")
    e.pinta(f & (RAD < 1.6), "red_concrete")
    for k in range(8):
        g = math.radians(k * 45 + 22)
        e.pinta(f & (np.hypot(XC - 13 * math.cos(g), ZC - 13 * math.sin(g)) < 1.7), "white_wool")
    piso = np.isin(Y, PISOS) & disco
    e.quita = piso
    # La mesa: mantel de cuadros con las puntas caídas y los cubiertos.
    y = 12
    mantel = (np.abs(XC) < 24) & (np.abs(ZC) < 24)
    e.pinta(mantel & (Y == y), "white_concrete")
    e.pinta(mantel & (Y == y) & ((np.floor(XC / 4) + np.floor(ZC / 4)) % 2 == 0), "red_concrete")
    borde = mantel & ((np.abs(XC) >= 23) | (np.abs(ZC) >= 23)) & (Y < y) & (Y > y - 5 - 2 * np.sin((XC + ZC) * 0.5))
    e.pinta(borde, "white_concrete")
    e.pinta(borde & ((np.floor(XC / 4) + np.floor(ZC / 4) + np.floor(Y / 4)) % 2 == 0), "red_concrete")
    plato = (Y == y + 1) & (RAD < 14)
    e.pinta(plato, "smooth_quartz")
    e.pinta(plato & (np.abs(RAD - 11.6) < 0.6), "light_blue_concrete")
    e.pinta((Y == y + 2) & (RAD >= 13) & (RAD < 15), "smooth_quartz")
    # Tenedor a la izquierda y cuchillo a la derecha, clavados en la mesa.
    ten = (np.abs(XC + 20) < 1.1) & (np.abs(ZC) < 1.1) & (Y > y) & (Y < y + 22)
    ten |= (np.abs(ZC) < 4.6) & (np.abs(XC + 20) < 1.1) & (Y >= y + 22) & (Y < y + 26)
    for k in (-4, -1.4, 1.4, 4):
        ten |= (np.abs(ZC - k) < 0.8) & (np.abs(XC + 20) < 1.1) & (Y >= y + 25) & (Y < y + 38)
    e.pinta(ten, "calvoscraft:obra[material=hierro]")
    e.piezas.append(("tenedor", -19.5, y + 0.6, 0.5, -90))
    cuch = (np.abs(XC - 20) < 1.1) & (np.abs(ZC) < 1.6) & (Y > y) & (Y < y + 15)
    e.pinta(cuch, "calvoscraft:obra[material=tablas]")
    hoja = (np.abs(XC - 20) < 0.8) & (Y >= y + 15) & (Y < y + 38) & (ZC > -2.6) & (ZC < 2.8 - np.maximum(0, Y - y - 30) * 0.7)
    e.pinta(hoja, "calvoscraft:obra[material=hierro]")
    e.piezas.append(("cuchillo", 20.5, y + 0.6, 0.5, 90))
    # Un vaso de vino.
    vx, vz = 15, -19
    v = np.hypot(XC - vx, ZC - vz)
    e.pinta((v < 4) & (Y == y + 1), "white_stained_glass")
    e.pinta((v < 0.8) & (Y > y + 1) & (Y < y + 8), "white_stained_glass")
    copa = np.hypot(v / 5, (Y - (y + 14)) / 7)
    e.pinta((copa < 1) & (copa > 0.78) & (Y < y + 19), "white_stained_glass")
    e.pinta((copa <= 0.8) & (Y < y + 14), "red_stained_glass")
    e.pinta((copa <= 0.8) & (Y == y + 13), "red_concrete")
    # Una barra de pan.
    pan = tubo([(-16, y + 2, -19), (-8, y + 3, -21), (2, y + 2, -20)], [2.2, 3, 2])
    e.pinta(superficie(pan) & (Y > y), "calvoscraft:obra[material=naranja]")
    e.piezas.append(("hogaza", -6.5, y + 1, -19.5, -6))
    grada(e, a - 5)
    return e, a, 12


# --- La sartén --------------------------------------------------------------------------------------------------
def sarten():
    e = Escena(23)
    s = 30  # el suelo
    r = 16.5
    e.pinta((RAD < r) & (Y == s), ("black_concrete", 6), ("polished_blackstone", 1))
    e.pinta((RAD < r - 1) & (Y == s) & (np.sin(XC * 0.35 + 2) + np.sin(ZC * 0.4 + XC * 0.12) > 1.05), ("yellow_terracotta", 2), ("brown_concrete", 1))
    e.pinta((RAD < r + 0.5) & (Y == s - 1), "gray_concrete")
    e.pinta((RAD < r - 1.5) & (Y == s - 2), "gray_concrete")
    # El borde se abre hacia fuera.
    for h in range(1, 5):
        e.pinta((RAD >= r - 0.6 + h * 0.55) & (RAD < r + 0.9 + h * 0.55) & (Y == s + h), "gray_concrete" if h < 4 else "light_gray_concrete")
    e.pinta((RAD >= r + 2.8) & (RAD < r + 4) & (Y > s + 4) & (Y < s + 9), "barrier")
    # El mango, con su agujero para colgarla.
    asa = tubo([(r + 1.5, s + 2, 0), (25, s + 4, 0), (34, s + 7, 0), (44, s + 10, 0)], [2.0, 1.9, 2.2, 2.6], 90)
    e.pinta(superficie(asa), ("spruce_planks", 3), ("stripped_dark_oak_wood", 1))
    e.pinta(asa & (XC < 23), "iron_block")
    e.pinta((np.hypot(XC - 42.5, ZC) < 1.2) & (Y > s + 5) & (Y < s + 14), "air")
    # Dos huevos fritos.
    for x, z, g in ((-7, -5.5, 0.3), (7.5, 6.5, 2.1)):
        a = np.arctan2(ZC - z, XC - x)
        clara = np.hypot(XC - x, ZC - z) < 4.6 + 0.8 * np.sin(3 * a + g) + 0.5 * np.sin(5 * a)
        e.pinta(clara & (Y == s + 1), "white_concrete")
        orla = clara & ~(np.hypot(XC - x, ZC - z) < 3.7 + 0.8 * np.sin(3 * a + g) + 0.5 * np.sin(5 * a))
        e.pinta(orla & (Y == s + 1), ("honeycomb_block", 1), ("white_concrete", 2))
        yema = bola((x, s + 1.4, z), (2.5, 2.6, 2.5)) < 1
        e.pinta(yema & (Y > s + 1), ("yellow_concrete", 1))
        e.pon(x - 1, s + 3, z - 1, "white_wool")
    # Rodajas de chorizo: unas tumbadas y otras de canto.
    for x, z in ((7.5, -7), (-9, 5.5)):
        d = np.hypot(XC - x, ZC - z)
        e.pinta((d < 3) & (Y > s) & (Y <= s + 2), ("red_terracotta", 3), ("red_concrete", 3), ("pink_terracotta", 1))
        e.pinta((d >= 2.3) & (d < 3) & (Y > s) & (Y <= s + 2), "red_nether_bricks")
    d = np.hypot(XC + 0.5, Y - (s + 3))
    e.pinta((d < 3.4) & (np.abs(ZC - 11) < 1) & (Y > s), ("red_terracotta", 3), ("red_concrete", 3), ("pink_terracotta", 1))
    e.pinta((d >= 2.7) & (d < 3.4) & (np.abs(ZC - 11) < 1) & (Y > s), "red_nether_bricks")
    # Patatas fritas, amontonadas.
    for p0, p1 in (((-3, s + 1, -12), (5, s + 3, -10)), ((3, s + 1, -13), (0, s + 5, -9)), ((-4, s + 1, -9), (3, s + 1.4, -12.5)),
                   ((11, s + 1, 0), (12.5, s + 4, 3)), ((12, s + 1, 3), (10, s + 1.6, -2))):
        n = 24
        for k in range(n):
            q = [p0[i] + (p1[i] - p0[i]) * k / (n - 1) for i in range(3)]
            for dx in (0, 1):
                for dy in (0, 1):
                    e.pon(q[0] + dx, q[1] + dy, q[2], "honeycomb_block" if k in (0, n - 1) else "yellow_wool" if (k + dx) % 5 else "smooth_sandstone")
    # Pimientos de Padrón: unos pican y otros no.
    for p in ([(-12.5, s + 2, -2), (-12, s + 2.4, 1), (-10.5, s + 2, 2.4)], [(2, s + 2, 3.4), (4.6, s + 2.2, 1), (4.4, s + 1.8, -1.6)]):
        pim = tubo(p, [0.8, 1.7, 0.9])
        e.pinta(pim & (Y > s), ("green_concrete", 2), ("lime_terracotta", 1))
        e.pon(*p[-1], "stripped_jungle_wood")
    # El fuego: quemador, llamas de cristal y la cocina debajo.
    y = 14
    e.pinta((np.abs(XC) < 23) & (np.abs(ZC) < 23) & (Y == y), "smooth_quartz")
    e.pinta((np.abs(XC) < 23) & (np.abs(ZC) < 23) & (Y < y) & (Y >= y - 3) & ((np.abs(XC) >= 22) | (np.abs(ZC) >= 22)), "light_gray_concrete")
    e.pinta((RAD < 12) & (Y > y) & (Y < y + 3), "gray_concrete")
    e.pinta((RAD < 9) & (Y == y + 3), "polished_blackstone")
    alto = 5.5 + 3.2 * np.abs(np.sin(np.radians(ANG * 9)))
    fuego = (np.abs(RAD - 11.5) < 1.1) & (Y > y + 2) & (Y < y + 2 + alto)
    e.pinta(fuego, "blue_stained_glass")
    e.pinta(fuego & (Y > y + 5), "light_blue_stained_glass")
    e.pinta(fuego & (Y > y + 2 + alto - 1.8), "orange_stained_glass")
    e.pinta((np.abs(RAD - 11.5) < 1.1) & (Y == y + 2), "pearlescent_froglight[axis=y]")
    for k in range(4):  # las patas de la rejilla
        g = math.radians(45 + 90 * k)
        cruz = np.abs(-XC * math.sin(g) + ZC * math.cos(g)) < 1.1
        lado = XC * math.cos(g) + ZC * math.sin(g)
        e.pinta(cruz & (lado > 14) & (lado < 19) & (Y > y) & (Y <= s - 3) & ((lado > 17) | (Y == s - 3)), "polished_blackstone")
        e.pinta(cruz & (lado > 4) & (lado <= 17) & (Y == s - 3), "polished_blackstone")
    for k in range(4):  # los mandos
        g = np.hypot(XC - (-15 + 10 * k), Y - (y - 1.4))
        e.pinta((g < 1.4) & (ZC == -24), "gold_block" if k == 1 else "black_concrete")
    e.pinta((np.hypot(XC, ZC) < 0), "air")
    grada(e, s + 6)
    return e, s, 12.5


# --- El plató ---------------------------------------------------------------------------------------------------
FUENTE = {  # cinco filas de cuatro
    "E": ("####", "#...", "###.", "#...", "####"), "L": ("#...", "#...", "#...", "#...", "####"), "C": (".###", "#...", "#...", "#...", ".###"),
    "A": (".##.", "#..#", "####", "#..#", "#..#"), "V": ("#..#", "#..#", "#..#", ".##.", ".##."), "O": (".##.", "#..#", "#..#", "#..#", ".##."),
    "S": (".###", "#...", ".##.", "...#", "###."), "M": ("#...#", "##.##", "#.#.#", "#...#", "#...#"), "N": ("#..#", "##.#", "#.##", "#..#", "#..#"), "D": ("###.", "#..#", "#..#", "#..#", "###."), "I": ("#", "#", "#", "#", "#"), " ": ("..",) * 5,
}
#: Cada casilla de color, y en ese orden en juegos.json.
CASILLAS = ("red_concrete", "blue_concrete", "yellow_concrete", "lime_concrete")


def letrero(e, texto, y, z, de, fondo):
    """Letras de bombillas que se leen desde el sur."""
    ancho = sum(len(FUENTE[c][0]) + 1 for c in texto) - 1
    x = -ancho // 2
    e.pinta((XC >= x - 3) & (XC < x + ancho + 3) & (Y >= y - 2) & (Y < y + 7) & (Z == z - 1), fondo)
    borde = (XC >= x - 3) & (XC < x + ancho + 3) & (Y >= y - 2) & (Y < y + 7) & (Z == z - 1)
    e.pinta(borde & ((XC < x - 2) | (XC >= x + ancho + 2) | (Y < y - 1) | (Y >= y + 6)), "gold_block")
    for c in texto:
        for f, fila in enumerate(FUENTE[c]):
            for k, q in enumerate(fila):
                if q == "#":
                    e.pon(x + k, y + 4 - f, z, de)
        x += len(FUENTE[c][0]) + 1


def plato():
    e = Escena(43)
    s, r = 30, 17.5
    disco = (RAD < r) & (Y == s)
    # Ocho porciones: cada color sale dos veces, una enfrente de la otra.
    porcion = np.floor(((ANG + 22.5) % 360) / 45).astype(int) % 4
    for k, c in enumerate(CASILLAS):
        e.pinta(disco & (porcion == k), c)
    raya = np.minimum((ANG + 22.5) % 45, 45 - (ANG + 22.5) % 45) * RAD * math.pi / 180 < 0.8
    e.pinta(disco & (raya | (RAD < 5.2) | (RAD > r - 1.4)), "white_concrete")
    e.pinta(disco & (RAD < 4.4), "black_concrete")
    e.pinta(disco & (np.abs(RAD - 4.4) < 0.5), "gold_block")
    for x, z in ((-1, -3), (0, -3), (-2, -2), (1, -2), (1, -1), (0, 0), (-1, 1), (-1, 3)):  # un signo de interrogación
        e.pon(x, s, z, "gold_block")
    # La tarima, con su escalón de bombillas.
    e.pinta((RAD < r + 0.8) & (Y == s - 1), "purple_concrete")
    e.pinta((RAD >= r - 0.4) & (RAD < r + 0.8) & (Y == s), "gold_block")
    e.pinta((RAD >= r - 0.4) & (RAD < r + 0.8) & (Y == s - 1) & (np.floor(ANG / 6) % 2 == 0), "ochre_froglight[axis=y]")
    e.pinta((RAD < r - 1) & (Y == s - 2), "magenta_concrete")
    e.pinta((RAD < r - 4) & (Y == s - 3) & (np.floor(ANG / 9) % 2 == 0), "pearlescent_froglight[axis=y]")
    e.pinta((RAD >= r + 0.8) & (RAD < r + 1.8) & (Y > s - 1) & (Y < s + 7), "barrier")
    grada(e, s + 5)
    # Detrás, el telón: cae en pliegues y se recoge a los lados.
    a = (ANG - 270 + 180) % 360 - 180
    for y in range(s - 6, s + 31):
        capa = (Y == y) & (np.abs(a) < 47)
        pliegue = 36.5 + 1.1 * np.sin(np.radians(a * 11)) - (np.abs(a) > 34) * 2.5 * math.exp(-(((y - s - 8) / 7) ** 2))
        tela = capa & (np.abs(RAD - pliegue) < 0.9)
        e.pinta(tela, ("red_wool", 3), ("red_concrete", 1))
        e.pinta(tela & (np.sin(np.radians(a * 11)) > 0.55), "red_nether_bricks" if y % 5 else "red_wool")
        if y < s - 3 or abs(y - s - 8) < 2:
            e.pinta(tela & ((y < s - 3) | (np.abs(a) > 34)), "gold_block")
    # Las ondas de arriba.
    for k in range(-4, 5):
        g = k * 10.5
        onda = (np.abs(a - g) < 5.6) & (np.abs(RAD - 34.6) < 1) & (Y > s + 24 + 4 * ((a - g) / 5.6) ** 2) & (Y < s + 31)
        e.pinta(onda, "red_wool")
        e.pinta(onda & (Y < s + 25.6 + 4 * ((a - g) / 5.6) ** 2), "gold_block")
    # El presentador: se asoma por encima de la grada.
    cy, cz = s + 13, -28
    limpia = bola((0, cy, cz), (15, 17, 13)) < 1
    e.pinta(limpia & (Y > s + 1), "air")
    traje = bola((0, s - 1, cz - 1), (19, 7.5, 8), 2.4) < 1
    craneo = bola((0, cy + 2.4, cz), (9.6, 10.4, 9.2), 2.4) < 1
    cara = bola((0, cy - 3, cz + 0.6), (8.6, 8, 8.6), 2.3) < 1
    orejas = (bola((-10, cy - 0.5, cz), (2, 3.6, 2.6)) < 1) | (bola((10, cy - 0.5, cz), (2, 3.6, 2.6)) < 1)
    todo = superficie(traje | craneo | cara | orejas)
    e.pinta(todo & traje, ("purple_concrete", 5), ("magenta_concrete", 1))
    piel = todo & (craneo | cara | orejas)
    e.pinta(piel, "white_terracotta")
    e.pinta(piel & (Y > cy + 9.6) & (((XC + 3) / 3.4) ** 2 + ((ZC - cz - 3) / 2.4) ** 2 < 1), "smooth_quartz")
    for q in (-1, 1):
        e.pinta(piel & (bola((q * 6.2, cy - 4, cz + 8), (2.4, 2, 3)) < 1), "cherry_planks")
        ojo = bola((q * 3.7, cy + 1.6, cz + 8.3), (2.7, 3.1, 2.2)) < 1
        e.pinta(ojo, "white_concrete")
        e.pinta(ojo & ((XC - q * 3.1) ** 2 + (Y - cy - 0.8) ** 2 < 2.2), "black_concrete")
        e.pinta(tubo([(q * 1.4, cy + 5.6, cz + 9), (q * 4.4, cy + 7, cz + 8.4), (q * 7.4, cy + 5.6, cz + 6.6)], [0.8, 1.2, 0.7]), ("gold_block", 5), ("raw_gold_block", 1))
    e.pinta(bola((0, cy - 1.2, cz + 9.6), (2.1, 2.3, 2.3)) < 1, "white_terracotta")
    # La boca cerrada; al hablar, el servidor la abre.
    boca = []
    frente = int(math.floor(cz + 9))
    for x in range(-4, 4):
        for y in range(cy - 9, cy - 5):
            if abs(x + 0.5) + abs(y - cy + 7.4) * 1.1 > 5.2:
                continue
            for z in range(frente + 3, frente - 7, -1):
                if e.ver(x, y, z) != "air":
                    boca.append([x, y, z])
                    break
    for x, y, z in boca:
        if y == cy - 8:
            e.pon(x, y, z, "red_nether_bricks")
    for q in (-1, 1):
        big = tubo([(q * 0.5, cy - 3.6, cz + 10.2), (q * 3, cy - 4, cz + 10.4), (q * 6, cy - 5, cz + 9.4), (q * 9, cy - 4.2, cz + 7.6), (q * 10.6, cy - 1.6, cz + 7)], [1.1, 1.6, 1.4, 1, 0.7])
        e.pinta(big, ("gold_block", 7), ("raw_gold_block", 1))
    boca = [b for b in boca if e.ver(*b) in ("white_terracotta", "red_nether_bricks", "cherry_planks")]
    # La pajarita.
    e.pinta((np.abs(XC) < 7) & (np.abs(Y - s - 4) < 0.5 + np.abs(XC) * 0.42) & (np.abs(ZC - cz - 8.4) < 1.2), "red_concrete")
    e.pinta((np.abs(XC) < 7) & (np.abs(Y - s - 4) < 0.5 + np.abs(XC) * 0.42) & (np.abs(ZC - cz - 9.4) < 0.6) & ((np.floor(XC) + Y) % 3 == 0), "white_concrete")
    e.pinta((np.abs(XC) < 1.3) & (np.abs(Y - s - 4) < 1.4) & (np.abs(ZC - cz - 8.8) < 1.4), "gold_block")
    # El micrófono, que sube desde un lado.
    e.pinta(tubo([(11, s - 1, cz + 11), (9.5, s + 2, cz + 12), (7, s + 4.6, cz + 12.4)], [1, 1.1, 1.2]), ("black_concrete", 1))
    mic = bola((5.6, s + 6.4, cz + 12.4), 2.5) < 1
    e.pinta(mic, ("light_gray_concrete", 1), ("gray_concrete", 1))
    e.pinta(mic & (np.abs(Y - s - 5.4 + (XC - 5.6) * 0.5) < 0.6), "gold_block")
    # El tupé: Simón se pasa más tiempo en peluquería que en el plató.
    pelo = (bola((0, cy + 8.5, cz - 2.6), (11, 7.4, 9.4), 2.2) < 1) & ((ZC < cz + 4) | (Y > cy + 8.5))
    for q in (-1, 1):
        pelo |= bola((q * 9.4, cy + 2.6, cz - 2), (1.9, 5.4, 4.6)) < 1
    for k in range(6):
        pelo |= tubo([(-9 + k * 1.2, cy + 9 + k * 0.7, cz + 5 - k), (-1 + k, cy + 12.5 + k * 0.8, cz + 8.4 - k), (8 + k * 0.4, cy + 11 + k * 0.6, cz + 7 - k), (11, cy + 7.6 + k * 0.5, cz + 3.6 - k)], [1.5, 2.3, 2, 0.9])
    mecha = np.sin(XC * 0.5 + Y * 1.5 + ZC * 0.9)
    e.pinta(superficie(pelo), ("brown_concrete", 5), ("brown_terracotta", 1))
    e.pinta(superficie(pelo) & (mecha > 0.62), "stripped_dark_oak_wood")
    letrero(e, "SIMON DICE", s + 31, -33, "ochre_froglight[axis=y]", "purple_concrete")
    e.boca = boca
    return e, s, 11


# --- El lienzo ----------------------------------------------------------------------------------------------------
def lienzo():
    e = Escena(57)
    s, r = 30, 18.5
    disco = (RAD < r) & (Y == s)
    e.pinta(disco, "white_concrete")

    def linea(donde):
        e.pinta(disco & donde, "black_concrete")

    # El retrato, un rockero con melena: solo las líneas, para que se vea también pintado.
    borde = lambda x, z, rx, rz, g=0.5: np.abs(np.hypot((XC - x) / rx, (ZC - z) / rz) - 1) * min(rx, rz) < g
    linea(borde(0, 1.5, 9.4, 11.5) & (ZC > -4))
    # La melena: cae a los lados en ondas y se peina hacia un lado por arriba.
    for q in (-1, 1):
        x = XC * q
        linea((np.abs(x - 13.6 - 1.2 * np.sin(ZC * 0.75)) < 0.6) & (ZC > -9) & (ZC < 9.6))
        linea((np.abs(x - 11 - 0.7 * np.sin(ZC * 0.75 + 1)) < 0.5) & (ZC > -3) & (ZC < 11.5) & (np.floor(ZC / 3) % 3 != 0))
        # Gafas de sol.
        linea((bola((q * 4.4, s, 0.4), (3.4, 9, 2.3), 3) < 1))
        linea((x > 7) & (x < 10) & (np.abs(ZC + 0.6) < 0.5))
        # La barba, de dos días.
        linea((x > 2) & (x < 8) & (ZC > 7) & (RAD < 12.5) & ((XC * 3 + ZC * 5) % 7 < 1))
    linea((np.abs(XC) < 2) & (np.abs(ZC + 0.4) < 0.5))
    linea(borde(0, -8, 13.8, 8.6) & (ZC < -8))
    for k in range(4):
        linea((np.abs(ZC + 4.6 + k * 1.5 + 0.05 * (XC + 7 - k) ** 2) < 0.55) & (XC > -9 + k) & (XC < 6 - k * 1.5) & (ZC > -16))
    linea((np.abs(XC - 0.5) < 1.6) & (np.abs(ZC - 4.6) < 0.5))
    linea((np.abs(ZC - 8.6 + 0.09 * (XC - 1) ** 2) < 0.6) & (XC > -4) & (XC < 6))
    e.pinta(disco & (bola((4.6, s, -0.4), (1, 2, 0.7)) < 1) | disco & (bola((-3.6, s, -0.4), (1, 2, 0.7)) < 1), "white_concrete")
    # Para esconderse: dos botes de pintura, una goma y un carboncillo.
    for q, c in ((-1, "orange_concrete"), (1, "light_blue_concrete")):
        d = np.hypot(XC - q * 9.5, ZC - q * 9.5)
        e.pinta((d < 2.6) & (Y > s) & (Y <= s + 3), ("iron_block", 4), ("light_gray_concrete", 1))
        e.pinta((d < 2.6) & (Y == s + 2), c)
        e.pinta((d < 1.7) & (Y == s + 3), c)
        for h, x in ((3, 0), (2, 0), (1, 1)):
            e.pon(q * 9.5 - q * 2.6 + x, s + h, q * 9.5, c)
    e.pinta((np.abs(XC - 9.5) < 3.1) & (np.abs(ZC + 9.5) < 1.6) & (Y > s) & (Y <= s + 2), "pink_concrete")
    e.pinta((np.abs(XC - 8) < 1.6) & (np.abs(ZC + 9.5) < 1.6) & (Y > s) & (Y <= s + 2), "blue_concrete")
    lapiz = tubo([(-13, s + 1.6, 6), (-6.5, s + 1.6, 12.5)], [1.5, 1.5])
    e.pinta(lapiz & (Y > s), ("yellow_concrete", 1))
    e.pinta(lapiz & (Y > s) & (XC < -11.4), "pink_concrete")
    e.pinta(lapiz & (Y > s) & (np.abs(XC + 11) < 0.7), "gold_block")
    e.pinta(lapiz & (Y > s) & (XC > -8), "smooth_sandstone")
    e.pinta(lapiz & (Y > s) & (XC > -6.6), "black_concrete")
    # El marco dorado.
    e.pinta((RAD >= r) & (RAD < r + 2.4) & (Y >= s - 1) & (Y <= s + 1), ("gold_block", 5), ("raw_gold_block", 1))
    e.pinta((RAD >= r + 0.8) & (RAD < r + 1.8) & (Y == s + 2), "gold_block")
    e.pinta((RAD >= r + 0.8) & (RAD < r + 1.8) & (Y == s + 2) & (np.floor(ANG / 5) % 3 == 0), "raw_gold_block")
    e.pinta((RAD >= r) & (RAD < r + 1) & (Y > s + 1) & (Y < s + 8), "barrier")
    e.pinta((RAD < r) & (Y == s - 1), "stripped_oak_wood")
    # La mesa.
    e.pinta((RAD < 27.5) & (Y == s - 2), ("spruce_planks", 4), ("stripped_spruce_wood", 1))
    e.pinta((RAD < 27.5) & (Y == s - 2) & (np.floor(ZC / 4) % 2 == 0) & (np.abs(ZC % 4) < 1), "dark_oak_planks")
    e.pinta((RAD < 27.5) & (RAD > 25.5) & (Y == s - 3), "dark_oak_planks")
    e.pinta((RAD < 20) & (Y == s - 3) & (np.floor(ANG / 9) % 2 == 0) & (RAD > 16), "pearlescent_froglight[axis=y]")
    grada(e, s + 6)
    # Manchas y tubos sobre la mesa.
    for g, c in ((20, "magenta"), (75, "lime"), (118, "yellow"), (160, "light_blue"), (205, "orange"), (255, "red"), (300, "cyan"), (340, "purple")):
        x, z = 24 * math.cos(math.radians(g)), 24 * math.sin(math.radians(g))
        a = np.arctan2(ZC - z, XC - x)
        e.pinta((np.hypot(XC - x, ZC - z) < 2.4 + 0.9 * np.sin(a * 5 + g)) & (Y == s - 2), c + "_concrete")
        t = np.array((-math.sin(math.radians(g)), math.cos(math.radians(g))))
        q = tubo([(x - t[0] * 3, s, z - t[1] * 3), (x + t[0] * 1.6, s, z + t[1] * 1.6)], [1.7, 1.2])
        e.pinta(q & (Y > s - 2), "smooth_quartz")
        e.pinta(q & (Y > s - 2) & (np.abs((XC - x) * t[0] + (ZC - z) * t[1]) < 1.2), c + "_concrete")
        e.pinta((np.hypot(XC - x - t[0] * 3, ZC - z - t[1] * 3) < 1.1) & (Y > s - 2) & (Y < s + 1), "black_concrete")
    # Cuatro brochas gigantes, clavadas alrededor.
    for g, c in ((45, "magenta"), (135, "yellow"), (225, "lime"), (315, "red")):
        a = math.radians(g)
        x, z = 36.5 * math.cos(a), 36.5 * math.sin(a)
        u = (XC - x) * -math.sin(a) + (ZC - z) * math.cos(a)
        v = (XC - x) * math.cos(a) + (ZC - z) * math.sin(a)
        mango = np.maximum(np.abs(u) / (1.5 + 0.7 * np.cos((Y - s) * 0.28)), np.abs(v) / 1.3) < 1
        e.pinta(mango & (Y >= s - 6) & (Y < s + 14), ("stripped_dark_oak_wood", 1), ("dark_oak_planks", 3))
        e.pinta((np.abs(u) < 4.6) & (np.abs(v) < 1.7) & (Y >= s + 14) & (Y < s + 18), "iron_block")
        e.pinta((np.abs(u) < 4.6) & (np.abs(v) < 1.7) & ((Y == s + 15) | (Y == s + 17)), "light_gray_concrete")
        pelo = (np.abs(u) < 4.8 + 0.04 * (Y - s - 18)) & (np.abs(v) < 1.7) & (Y >= s + 18) & (Y < s + 27 + 1.6 * np.sin(u * 1.9))
        e.pinta(pelo, ("smooth_sandstone", 2), ("honeycomb_block", 1))
        e.pinta(pelo & (Y > s + 21.5 + 1.2 * np.sin(u * 1.3 + g)), c + "_concrete")
    return e, s, 15


# --- Salida --------------------------------------------------------------------------------------------------------
def nbt(e, archivo, donde=None):
    """donde: el trozo del lienzo que se escribe; si no se dice, todo."""
    pos = np.argwhere(e.W > 0 if donde is None else (e.W > 0) & donde)
    M = e.W.shape[0] // 2
    ini = pos.min(0)
    tam = pos.max(0) - ini + 1
    usados = sorted(set(e.W[tuple(pos.T)].tolist()))
    nuevo = {v: i for i, v in enumerate(usados)}
    s = lambda t: struct.pack(">H", len(t.encode())) + t.encode()
    entero = lambda k, v: b"\x03" + s(k) + struct.pack(">i", v)
    lista = lambda k, tipo, n: b"\x09" + s(k) + bytes([tipo]) + struct.pack(">i", n)
    o = bytearray(b"\x0a" + s(""))
    o += entero("DataVersion", VERSION)
    o += lista("size", 3, 3) + struct.pack(">3i", *tam) + lista("entities", 0, 0)
    o += lista("palette", 10, len(usados))
    for v in usados:
        nombre, _, props = e.paleta[v].partition("[")
        o += b"\x08" + s("id") + s(nombre if ":" in nombre else "minecraft:" + nombre)
        if props:
            o += b"\x0a" + s("properties")
            for p in props[:-1].split(","):
                k, val = p.split("=")
                o += b"\x08" + s(k) + s(val)
            o += b"\x00"
        o += b"\x00"
    o += lista("blocks", 10, len(pos))
    for p in pos:
        o += entero("state", nuevo[int(e.W[tuple(p)])]) + lista("pos", 3, 3) + struct.pack(">3i", *(p - ini)) + b"\x00"
    o += b"\x00"
    archivo.parent.mkdir(parents=True, exist_ok=True)
    archivo.write_bytes(gzip.compress(bytes(o), 9, mtime=0))
    print(archivo.stem, len(pos), "bloques |", tam.tolist(), "|", archivo.stat().st_size // 1024, "KB")
    return [int(v) for v in ini - (M, 0, M)], hashlib.sha256(bytes(o)).hexdigest()[:12]


def partida_y_entorno(e):
    """El patio, que se coloca antes de cada partida, y lo de alrededor en rebanadas, que se coloca una vez. Lo que tapa la roca no se escribe."""
    m, n, ancho = generar_fortaleza.M, generar_fortaleza.NUCLEO, generar_fortaleza.REBANADA
    x, _, z = np.ogrid[-m:m, : e.W.shape[1], -m:m]
    dentro = np.maximum(np.abs(x + 0.5), np.abs(z + 0.5)) < n
    dentro = np.broadcast_to(dentro, e.W.shape)
    for viejo in (SALIDA / "entorno").glob("*.nbt"):
        viejo.unlink()
    esquina, version = nbt(e, SALIDA / "fortaleza.nbt", dentro)
    entorno = []
    for i in range(2 * m // ancho):
        x0 = i * ancho - m
        donde = ~dentro & (x >= x0) & (x < x0 + ancho)
        entorno.append(nbt(e, SALIDA / f"entorno/{i}.nbt", donde)[0])
    return esquina, version, entorno


def pieza(cual, x, y, z, giro):
    """Una de esculpir_juegos.py con la base en ese punto, tal como la lee Utileria.java. giro: 0 mira al sur, 90 al oeste, 180 al norte."""
    escala = PIEZAS[cual][2]
    return {"cual": cual, "x": round(x, 3), "y": round(y + 24 * escala / 16, 3), "z": round(z, 3), "giro": round(giro, 1), "escala": escala}


GRADA = {"calva": 46, "menu": PISOS[0] - 5, "sarten": 36, "fortaleza": 41, "plato": 35, "lienzo": 36}


def main():
    datos = json.loads(META.read_text()) if META.exists() else {}
    for nombre, f in (("calva", calva), ("menu", menu), ("sarten", sarten), ("fortaleza", fortaleza), ("plato", plato), ("lienzo", lienzo)):
        if "--solo" in sys.argv and nombre not in sys.argv:
            continue
        e, suelo, radio = f()
        if nombre == "fortaleza":
            esquina, version, entorno = partida_y_entorno(e)
        else:
            esquina, version = nbt(e, SALIDA / f"{nombre}.nbt")
        datos[nombre] = {"esquina": esquina, "version": version, "suelo": suelo, "salida": radio, "grada": GRADA[nombre], "radio_grada": 29.5}
        if e.piezas:
            datos[nombre]["piezas"] = [pieza(*p) for p in e.piezas]
        if nombre == "menu":
            datos[nombre]["pisos"] = list(PISOS)
            datos[nombre]["plato"] = PLATO
        if nombre == "fortaleza":
            datos[nombre]["rejas"] = e.rejas
            datos[nombre]["entorno"] = entorno
            datos[nombre]["sin_grada"] = 38
        if nombre == "plato":
            datos[nombre]["sin_grada"] = 90
            datos[nombre]["boca"] = e.boca
        if "--fotos" in sys.argv:
            sys.path.insert(0, str(Path(__file__).parent / "ciudad"))
            from visor import Visor

            v, d = Visor(e.W, e.paleta, np.array((-e.W.shape[0] // 2, 0, -e.W.shape[0] // 2), float)), sys.argv[sys.argv.index("--fotos") + 1]
            v.foto(f"{d}/{nombre}_frente.png", (14, suelo + 22, -46), 17, 40, 75, (1200, 750))
            v.foto(f"{d}/{nombre}_grada.png", (0.5, GRADA[nombre] + 2.7, -29.5), 0, 14, 80, (1200, 750))
            v.foto(f"{d}/{nombre}_cerca.png", (3, suelo + 17, -25), 7, 38, 80, (1200, 750))
            v.foto(f"{d}/{nombre}_dentro.png", (-9, suelo + (1.62 if nombre != "calva" else 2.62), 7), -130, 10, 90, (1200, 750))
    META.write_text(json.dumps(datos, indent=1) + "\n")


if __name__ == "__main__":
    main()
