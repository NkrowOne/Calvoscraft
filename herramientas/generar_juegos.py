#!/usr/bin/env python3
"""Los escenarios de los Juegos del Calvo (mod/.../juego/Juegos.java), hechos solo con bloques normales: se ven igual en Java y en Bedrock.

- calva: una cabeza calva gigante con el bigote de oro. Se juega encima de ella.
- menu: paella, tortilla y flan, uno debajo de otro. Se juega encima hasta que no queda comida.
- sarten: una sartén al fuego con huevos, chorizo y patatas para esconderse detrás.
- barberia: la del Creeper calvo, con el suelo de ajedrez y todo lo de afeitar alrededor.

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
    # Primero: paella, en su paellera con dos asas.
    p = disco & (Y == a)
    e.pinta(p, ("yellow_wool", 5), ("yellow_concrete", 3), ("honeycomb_block", 2), ("yellow_terracotta", 1))
    for _ in range(26):
        x, z = e.rng.uniform(-12, 12, 2)
        if math.hypot(x, z) < 12.5:
            e.pon(x, a, z, "lime_concrete")
    for k in range(9):  # tiras de pimiento
        g, r = math.radians(k * 40 + 12), 5.6 + (k % 2) * 3
        for t in range(-2, 3):
            e.pon(r * math.cos(g) - t * math.sin(g), a, r * math.sin(g) + t * math.cos(g), "red_concrete")
    for k in range(6):  # mejillones abiertos
        g = math.radians(k * 60 + 42)
        x, z = 9.6 * math.cos(g), 9.6 * math.sin(g)
        m = p & ((((XC - x) * math.cos(g) + (ZC - z) * math.sin(g)) / 2.6) ** 2 + ((-(XC - x) * math.sin(g) + (ZC - z) * math.cos(g)) / 1.7) ** 2 < 1)
        e.pinta(m, "black_concrete")
        e.pon(x, a, z, "orange_concrete")
        e.pon(x + math.cos(g), a, z + math.sin(g), "orange_concrete")
    for k in range(3):  # gambas
        g0 = math.radians(k * 120 + 72)
        cx, cz = 5.2 * math.cos(g0), 5.2 * math.sin(g0)
        for t in range(11):
            g = g0 + 0.6 + t * 0.42
            e.pon(cx + 2.7 * math.cos(g), a, cz + 2.7 * math.sin(g), "red_terracotta" if t in (0, 10) else "white_wool" if t % 3 == 0 else "orange_wool")
    for k in range(4):  # limón
        g = math.radians(k * 90 + 20)
        m = p & (np.hypot(XC - 13.4 * math.cos(g), ZC - 13.4 * math.sin(g)) < 2.1)
        e.pinta(m, "white_wool")
        e.pinta(m & (np.hypot(XC - 13.4 * math.cos(g), ZC - 13.4 * math.sin(g)) < 1.3), "yellow_glazed_terracotta")
        e.pinta(m & (np.hypot(XC - 13.4 * math.cos(g), ZC - 13.4 * math.sin(g)) < 1.3), "yellow_concrete")
    e.pinta(p & (RAD > PLATO - 1.2), "polished_deepslate")
    # Segundo: tortilla de patatas, con un corte de porción.
    t = disco & (Y == b)
    ruido = np.sin(XC * 0.9 + 1.3 * np.sin(ZC * 0.5)) + np.sin(ZC * 0.8 + 1.7 * np.sin(XC * 0.6)) + e.azar[:, :1, :]
    e.pinta(t, ("honeycomb_block", 3), ("yellow_wool", 2), ("yellow_concrete", 2))
    e.pinta(t & (ruido > 1.25), ("orange_terracotta", 2), ("honeycomb_block", 1))
    e.pinta(t & (ruido > 1.9), "terracotta")
    e.pinta(t & (ruido < -0.9), ("smooth_sandstone", 1), ("yellow_wool", 1))
    e.pinta(t & (RAD > PLATO - 1.6), ("orange_terracotta", 1), ("terracotta", 1))
    for g in (20, 68):
        g = math.radians(g)
        l = np.abs(-XC * math.sin(g) + ZC * math.cos(g)) < 0.6
        e.pinta(t & l & (XC * math.cos(g) + ZC * math.sin(g) > 0), "smooth_sandstone")
    # Postre: flan con caramelo, nata y una guinda.
    f = disco & (Y == c)
    e.pinta(f, ("yellow_wool", 1), ("smooth_sandstone", 1))
    onda = 10.5 + 1.8 * np.sin(np.radians(ANG * 7)) + 0.8 * np.sin(np.radians(ANG * 11 + 40))
    e.pinta(f & (RAD < onda), ("brown_terracotta", 3), ("packed_mud", 1))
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
    e.pinta(ten, ("iron_block", 1))
    e.pinta(ten & (Y < y + 12), ("polished_diorite", 1), ("iron_block", 2))
    cuch = (np.abs(XC - 20) < 1.1) & (np.abs(ZC) < 1.6) & (Y > y) & (Y < y + 15)
    e.pinta(cuch, ("dark_oak_planks", 1))
    e.pinta(cuch & (np.isin(Y, (y + 3, y + 8, y + 13))), "gold_block")
    hoja = (np.abs(XC - 20) < 0.8) & (Y >= y + 15) & (Y < y + 38) & (ZC > -2.6) & (ZC < 2.8 - np.maximum(0, Y - y - 30) * 0.7)
    e.pinta(hoja, "iron_block")
    e.pinta(hoja & (ZC < -1.6), "smooth_quartz")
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
    e.pinta(superficie(pan) & (Y > y), ("honeycomb_block", 1), ("orange_terracotta", 2))
    e.pinta(pan & (np.floor((XC - ZC) / 1.0) % 5 == 0) & (Y > y + 4), "smooth_sandstone")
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


# --- La barbería ------------------------------------------------------------------------------------------------
def poste(e, x, z, y, alto):
    """El de la puerta de toda barbería: rayas en espiral entre dos remates de oro."""
    d, a = np.hypot(XC - x, ZC - z), np.degrees(np.arctan2(ZC - z, XC - x))
    k = np.floor((a + (Y - y) * 40) / 60) % 6
    tubo_ = (d < 2.3) & (Y > y) & (Y <= y + alto)
    for i, c in enumerate(("red_concrete", "white_concrete", "blue_concrete")):
        e.pinta(tubo_ & (k % 3 == i), c)
    for h, r in ((0, 3.1), (1, 2.7), (alto, 2.7), (alto + 1, 3.1), (alto + 2, 2.3)):
        e.pinta((d < r) & (Y == y + h), "gold_block")
    e.pinta(bola((x, y + alto + 4.4, z), 2.4) < 1, "ochre_froglight[axis=y]")


def barberia():
    e = Escena(31)
    s, r = 30, 18.5  # el suelo y hasta dónde se anda
    cuadro = (np.floor((XC + 1.5) / 3) + np.floor((ZC + 1.5) / 3)) % 2 == 0
    e.pinta((RAD < r) & (Y == s), ("white_concrete", 9), ("smooth_quartz", 2))
    e.pinta((RAD < r) & (Y == s) & cuadro, ("black_concrete", 9), ("polished_blackstone", 1))
    e.pinta((RAD < 4.6) & (Y == s), "gold_block")
    e.pinta((RAD < 3.8) & (Y == s), "red_concrete")
    # En el centro, un bigote.
    for z, xs in ((-1, (-3, 2)), (0, (-3, -2, 1, 2)), (1, (-2, -1, 0, 1))):
        for x in xs:
            e.pon(x, s, z, "gold_block")
    e.pinta((RAD < r + 8) & (Y == s - 1), "light_gray_concrete")
    e.pinta((RAD < r + 5) & (Y == s - 2), "gray_concrete")
    e.pinta((RAD < r + 1) & (Y == s - 3) & (RAD > 6), "gray_concrete")
    e.pinta((RAD < r - 2) & (RAD > r - 5) & (Y == s - 4) & (np.floor(ANG / 7.5) % 2 == 0), "pearlescent_froglight[axis=y]")
    # El mostrador que cierra la pista: frente de madera con cajones y encimera de mármol.
    e.pinta((RAD >= r) & (RAD < r + 8) & (Y >= s) & (Y <= s + 2), "spruce_planks")
    frente = (RAD >= r) & (RAD < r + 1.2)
    cajon = np.floor(ANG / 6)
    e.pinta(frente & (Y == s + 1) | frente & (Y == s + 2), ("dark_oak_planks", 5), ("stripped_dark_oak_wood", 1))
    e.pinta(frente & (Y == s + 1) & (cajon % 3 == 1), "gold_block")
    e.pinta((RAD >= r) & (RAD < r + 8) & (Y == s + 3), ("smooth_quartz", 3), ("white_concrete", 1))
    e.pinta((RAD >= r) & (RAD < r + 1.2) & (Y > s + 3) & (Y < s + 9), "barrier")
    y = s + 3
    for k in range(4):
        a = math.radians(45 + 90 * k)
        poste(e, 23 * math.cos(a), 23 * math.sin(a), y, 13)
    # Los frascos: champú, colonia y gomina.
    for g, c, tapa, alto, ancho in ((62, "lime_stained_glass", "white_concrete", 6, 2.4), (76, "light_blue_stained_glass", "gold_block", 4, 2.8), (118, "magenta_stained_glass", "black_concrete", 5, 2.3),
                                    (242, "orange_stained_glass", "white_concrete", 5, 2.6), (256, "cyan_stained_glass", "gold_block", 6, 2.2), (298, "pink_stained_glass", "red_concrete", 4, 2.9)):
        x, z = 22.6 * math.cos(math.radians(g)), 22.6 * math.sin(math.radians(g))
        d = np.hypot(XC - x, ZC - z)
        e.pinta((d < ancho) & (Y > y) & (Y <= y + alto), c)
        e.pinta((d < ancho - 1) & (Y > y) & (Y <= y + alto - 1), c.replace("stained_glass", "concrete"))
        e.pinta((d < ancho + 0.2) & (d >= ancho - 1) & (np.abs(Y - (y + alto / 2)) < 1), "white_concrete")
        e.pinta((d < 1.3) & (Y > y + alto) & (Y <= y + alto + 1), c)
        e.pinta((d < 1.6) & (Y > y + alto + 1) & (Y <= y + alto + 3), tapa)
    # Un peine de carey, con la mitad de las púas.
    for x in range(-13, 14):
        e.pon(x, y + 5, 22, "brown_concrete" if x % 4 else "orange_terracotta")
        e.pon(x, y + 6, 22, "brown_concrete" if (x + 1) % 5 else "orange_terracotta")
        if x % 2 == 0 and x not in (-4, -2, 4, 8, 10):
            for h in range(1, 5):
                e.pon(x, y + h, 22, "brown_concrete")
    # Unas tijeras abiertas, apoyadas en el mostrador.
    for m in (-1, 1):
        for k in range(26):
            f = k / 25
            q = (m * (-5.5 + 11 * f), y + 1 + 8 * f, -22)
            for dx in (0, 1):
                e.pon(q[0] + dx, q[1], q[2], "iron_block" if f > 0.45 else "red_concrete")
        for h in range(24):
            b = 2 * math.pi * h / 24
            e.pon(m * -6.6 + 2.4 * math.cos(b), y + 2.6 + 2.0 * math.sin(b), -22, "red_concrete")
    e.pon(0, y + 5, -23, "gold_block")
    e.pon(1, y + 5, -23, "gold_block")
    # La brocha, llena de espuma, y la navaja.
    d = np.hypot(XC - 22.5, ZC)
    e.pinta((d < 3.6) & (Y > y) & (Y <= y + 2), "light_blue_concrete")
    e.pinta((bola((22.5, y + 3.5, 0), (3.8, 2.2, 3.8)) < 1) & (Y > y + 2), ("white_wool", 3), ("snow_block", 1))
    e.pinta(bola((22.5, y + 6.2, 0), (2.4, 2.6, 2.4)) < 1, ("smooth_sandstone", 1))
    e.pinta((d < 1.7) & (Y > y + 7) & (Y <= y + 11), "stripped_dark_oak_wood")
    e.pinta((d < 1.7) & (Y == y + 9), "gold_block")
    for k in range(-7, 8):
        for h in range(1, 5):
            e.pon(-22.5, y + h + (k > 5) * 0, k, "iron_block" if h > 1 else "light_gray_concrete")
        e.pon(-22.5 - (k > 0), y + 5 + max(0, k) * 0.7, k, "black_concrete" if k % 7 else "gold_block")
    # Pelo por el suelo: el de los clientes que sí tenían.
    pelo = (np.sin(XC * 1.1 + 3) + np.sin(ZC * 0.9 + XC * 0.5) > 1.72) & (RAD < r - 1.5) & (RAD > 6)
    e.pinta(pelo & (Y == s), ("brown_concrete", 2), ("brown_terracotta", 1))
    grada(e, s + 9)
    return e, s, 13


# --- Salida --------------------------------------------------------------------------------------------------------
def nbt(e, archivo):
    pos = np.argwhere(e.W > 0)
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
        o += b"\x08" + s("id") + s("minecraft:" + nombre)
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


GRADA = {"calva": 46, "menu": PISOS[0] - 5, "sarten": 36, "barberia": 39}


def main():
    datos = {}
    for nombre, f in (("calva", calva), ("menu", menu), ("sarten", sarten), ("barberia", barberia)):
        e, suelo, radio = f()
        esquina, version = nbt(e, SALIDA / f"{nombre}.nbt")
        datos[nombre] = {"esquina": esquina, "version": version, "suelo": suelo, "salida": radio, "grada": GRADA[nombre], "radio_grada": 29.5}
        if nombre == "menu":
            datos[nombre]["pisos"] = list(PISOS)
            datos[nombre]["plato"] = PLATO
        if "--fotos" in sys.argv:
            sys.path.insert(0, str(Path(__file__).parent / "ciudad"))
            from visor import Visor

            v, d = Visor(e.W, e.paleta, np.array((-M, 0, -M), float)), sys.argv[sys.argv.index("--fotos") + 1]
            v.foto(f"{d}/{nombre}_frente.png", (14, suelo + 22, -46), 17, 40, 75, (1200, 750))
            v.foto(f"{d}/{nombre}_grada.png", (0.5, GRADA[nombre] + 2.7, -29.5), 0, 14, 80, (1200, 750))
            v.foto(f"{d}/{nombre}_cerca.png", (3, suelo + 17, -25), 7, 38, 80, (1200, 750))
            v.foto(f"{d}/{nombre}_dentro.png", (-9, suelo + (1.62 if nombre != "calva" else 2.62), 7), -130, 10, 90, (1200, 750))
    META.write_text(json.dumps(datos, indent=1) + "\n")


if __name__ == "__main__":
    main()
