#!/usr/bin/env python3
"""Genera la ciudad de CalvosCraft: valle con dos montañas, plaza rodeada por un canal, pueblo, parcelas y muralla.

  python3 ciudad.py            escribe mod/src/main/resources/calvoscraft/ciudad.{bin,json}
  python3 ciudad.py --fotos D  además dibuja vistas previas en D (necesita CALVOS_ASSETS)

Con un mundo ya generado no hay que cambiar la posición ni la altura de las parcelas.
"""
import json
import math
import random
import struct
import sys
import zlib
from pathlib import Path

import numpy as np

import escudo
import piezas as pz
from lienzo import ALTO, R, Y0, Lienzo, Marco, ruido, suave

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = RAIZ / "mod/src/main/resources/calvoscraft"
LOGO_CALVOS = RAIZ / "assets/calvos-logo.png"

P = 74  # suelo de la plaza (se camina en P + 1)
AGUA = 71  # bloque de agua más alto
CELDA, LADO = 40, 32
BORDE, MURO = 220, 225
rng = random.Random(1907)
L = Lienzo()
X, Z = np.meshgrid(np.arange(-R, R), np.arange(-R, R), indexing="ij")
XC, ZC = X + 0.5, Z + 0.5
D = np.hypot(XC, ZC)
RAD = np.maximum(np.where(X < 0, -X - 1, X), np.where(Z < 0, -Z - 1, Z))
meta = {"holos": [], "paseos": [], "giratorios": [], "animales": [], "particulas": []}


def idx(x, z):
    return int(x) + R, int(z) + R


# --- Reparto de celdas -------------------------------------------------------------------------------
def celdas():
    parcelas, zonas = [], []
    for i in range(-5, 6):
        for j in range(-5, 6):
            if i == 0 or j == 0 or (abs(i) <= 2 and abs(j) <= 3):
                continue
            (zonas if (i + 2 * j) % 3 == 0 else parcelas).append((i, j))
    clave = lambda c: (c[0] ** 2 + c[1] ** 2, math.atan2(c[1], c[0]))
    return sorted(parcelas, key=clave), sorted(zonas, key=clave)


PARCELAS, ZONAS = celdas()

# --- Relieve -----------------------------------------------------------------------------------------
onda = ruido(XC, ZC, 62, 5, 3)
base = 73.2 + 7 * (onda - 0.42)
base = np.maximum(base, 72.7)
pueblo = 74 + 7 * suave(np.abs(ZC), 11, 56) + 1.2 * (ruido(XC, ZC, 30, 9, 2) - 0.5)
m_pueblo = suave(np.abs(XC), 40, 58) * (1 - suave(np.abs(XC), 88, 108)) * (1 - suave(np.abs(ZC), 58, 72))
H = base * (1 - m_pueblo) + pueblo * m_pueblo
H = P + (H - P) * suave(D, 45, 62)

rugoso = ruido(XC, ZC, 13, 21, 4) - 0.5
aristas = 1 - np.abs(2 * ruido(XC, ZC, 24, 23, 4) - 1)  # crestas afiladas
grande = ruido(XC, ZC, 34, 22, 3) - 0.5


def risco(borde, alto, ancho=5.0):
    """Pared de roca con repisas: 0 delante de `borde`, `alto` detrás (borde medido hacia el fondo)."""
    s = borde + rugoso * 9
    t = np.clip(s / ancho, 0, 1)
    rep = np.floor(t * 4) / 4 * 0.45 + t * 0.55
    return alto * np.clip(rep, 0, 1)


# Montaña norte: repisa para el título y dos picos a los lados.
zn = -(73 - XC**2 / 430)
fn = zn - ZC
cresta_n = 20 + 62 * np.exp(-(((np.abs(XC) - 79) / 15) ** 2) - ((ZC + 88) / 18) ** 2) * (aristas**2.2 * 1.05 + grande * 0.4) + 13 * np.exp(-((XC / 70) ** 4) - ((ZC + 101) / 9) ** 2) * (0.6 + grande)
mn = risco(fn, 1.0) * (1 - suave(-ZC, 108, 137)) * (1 - suave(np.abs(XC), 84, 103))
# Montaña sur: más alta detrás del escudo.
zs = 90 - XC**2 / 330
fs = ZC - zs
cresta_s = 11 + 58 * np.exp(-(((np.abs(XC) - 68) / 16) ** 2) - ((ZC - 102) / 19) ** 2) * (aristas**2.2 * 1.05 + grande * 0.4) + 6 * np.exp(-((XC / 60) ** 4) - ((ZC - 124) / 8) ** 2)
ms = risco(fs, 1.0) * (1 - suave(ZC, 122, 139)) * (1 - suave(np.abs(XC), 80, 103))
H = H + cresta_n * mn + cresta_s * ms
H = H + (mn + ms) * rugoso * 5
# La repisa del título y la del escudo, planas.
rep_n = (np.abs(XC) < 64) & (ZC > -90) & (ZC < zn - 5)
H = np.where(rep_n, np.minimum(H, 95), H)
rep_s = (np.abs(XC) < 48) & (ZC > zs + 5) & (ZC < 119)
H = np.where(rep_s, np.minimum(H, 84), H)

# --- Agua --------------------------------------------------------------------------------------------
canal = (D > 30.5) & (D < 36.5)
zrio = 5.5 * np.sin(XC / 34) * suave(np.abs(XC), 52, 90)
lago_e = np.hypot((np.abs(XC) - 178) * 0.8, ZC - zrio) + (onda - 0.5) * 10
d_rio = np.abs(ZC - zrio) - (4.2 + 1.8 * ruido(XC, ZC, 22, 31, 2))
d_rio = np.where(np.abs(XC) < 33, 99, d_rio)
d_rio = np.minimum(np.where(np.abs(XC) < 186, d_rio, 99), lago_e - 14)
d_ln = np.maximum(-(ZC + 48 + rugoso * 6), np.maximum(0, 0) - (fn * -1) - 0)
lago_n = (ZC < -47 - rugoso * 8) & (fn < 1.5) & (np.abs(XC) < 37 + rugoso * 10)
lago_s = (ZC > 49 + rugoso * 8 + (np.abs(XC) / 26) ** 2) & (fs < 1.5) & (np.abs(XC) < 50 + rugoso * 14)
paso_n = np.abs(XC) < 7
agua = canal | (d_rio < 0) | (lago_n & ~paso_n) | lago_s
agua &= RAD < 205


def distancia(m, tope=8):
    """Distancia (en pasos) a la máscara, hasta `tope`."""
    d = np.where(m, 0, tope)
    for i in range(1, tope):
        q = d < i
        v = q | np.roll(q, 1, 0) | np.roll(q, -1, 0) | np.roll(q, 1, 1) | np.roll(q, -1, 1)
        d = np.where((d == tope) & v, i, d)
    return d


d_agua = distancia(agua, 9)
orilla = (72.4 + d_agua * 0.55)
natural = (D > 45) & (fn < 0) & (fs < 0)
H = np.where(natural, np.minimum(H, orilla), H)

# --- Parcelas y terrazas ------------------------------------------------------------------------------
H = H + (72 - H) * suave(RAD, 206, 219)
nivel = {}
for i, j in PARCELAS + ZONAS:
    a, b = idx(i * CELDA - 16, j * CELDA - 16)
    n = int(round(float(H[a:a + 32, b:b + 32].mean())))
    nivel[i, j] = max(73, min(80, n)) if max(abs(i), abs(j)) < 5 else max(72, min(77, n))
H0 = H.copy()
for i, j in PARCELAS:
    n = nivel[i, j]
    dx = np.maximum(np.maximum(i * CELDA - 16 - X, X - (i * CELDA + 15)), 0)
    dz = np.maximum(np.maximum(j * CELDA - 16 - Z, Z - (j * CELDA + 15)), 0)
    e = np.maximum(dx, dz)
    q = 1 - suave(e, 0.9, 4.6)
    H = np.where(e < 5, n * q + H * (1 - q), H)

# --- Caminos -----------------------------------------------------------------------------------------
nucleo = (np.abs(XC) < 100) & (np.abs(ZC) < 140)
paseo = (D > 36.5) & (D < 44)
muelle = (np.abs(np.abs(ZC - zrio) - 9.2) < 2.3) & (np.abs(XC) > 42) & (np.abs(XC) < 214)
muelle &= ~((np.abs(XC) > 156) & (lago_e < 17))
av_ns = (np.abs(XC) < 4.5) & (np.abs(ZC) > 43)
calle = (np.abs(np.abs(XC) - 66) < 2.6) & (np.abs(ZC) > 9) & (np.abs(ZC) < 50)
calle |= (np.abs(np.abs(ZC) - 49) < 2) & (np.abs(XC) > 60) & (np.abs(XC) < 100) & False
rejilla = np.zeros_like(nucleo)
for k in range(-5, 5):
    c = 40 * k + 20
    for eje, otro in ((XC, ZC), (ZC, XC)):
        rejilla |= (np.abs(eje - c) < 2.1 + 0.6 * (ruido(XC, ZC, 9, 77, 2) - 0.5)) & (np.abs(otro) < 219)
rejilla |= (np.abs(np.maximum(np.abs(XC), np.abs(ZC)) - 217) < 2)
dentro_nucleo = (np.abs(XC) < 97.5) & (np.abs(ZC) < 137.5)
rejilla &= ~dentro_nucleo & (RAD < BORDE)
# En las zonas verdes que tocan dos celdas del eje no hace falta calle paralela pegada al río.
rejilla &= ~(((np.abs(np.abs(ZC) - 20) < 3)) & (np.abs(XC) > 100) & False)
camino = (paseo | muelle | av_ns | calle | rejilla) & (RAD < MURO + 14)
camino_puro = camino & ~agua

# --- Casas (antes de fijar el relieve: cada una pide su terraza) -------------------------------------------
# (centro x, centro z, cara, ancho, fondo, pisos, estilo, eje)
CASAS = [
    (55, -17, "west", 9, 9, 2, "azul", "z"), (49, -31, "south", 9, 9, 2, "ladrillo", "z"),
    (76, -17, "west", 13, 11, 2, "marino", "x"), (76, -31, "west", 9, 10, 2, "azul", "z"), (76, -44, "west", 9, 10, 3, "mar", "z"), (92, -26, "east", 7, 9, 1, "azul", "z"),
    (55, 17, "west", 9, 9, 2, "mar", "z"), (51, 30, "west", 9, 10, 3, "azul", "z"), (56, 43, "west", 9, 9, 2, "marino", "z"),
    (76, 17, "west", 9, 10, 2, "ladrillo", "z"), (76, 30, "west", 11, 10, 2, "azul", "x"), (76, 43, "west", 9, 10, 2, "dorada", "z"), (92, 24, "east", 7, 9, 1, "marino", "z"),
    (-55, -17, "east", 9, 9, 2, "marino", "z"), (-51, -31, "south", 13, 11, 3, "azul", "z"),
    (-76, -17, "east", 9, 10, 2, "azul", "z"), (-76, -30, "east", 11, 10, 2, "ladrillo", "x"), (-76, -43, "east", 9, 10, 2, "marino", "z"), (-92, -26, "west", 7, 9, 1, "azul", "z"),
    (-55, 17, "east", 9, 9, 2, "azul", "z"), (-51, 30, "east", 9, 10, 2, "ladrillo", "z"), (-56, 43, "east", 9, 9, 3, "mar", "z"),
    (-76, 17, "east", 9, 10, 2, "mar", "z"), (-76, 30, "east", 9, 10, 2, "azul", "z"), (-92, 20, "west", 7, 9, 1, "dorada", "z"),
]
GIROS = {"north": 0, "east": 1, "south": 2, "west": 3}
terrazas = [(cx, cz, (d if c in ("east", "west") else w) / 2 + 1.5, (w if c in ("east", "west") else d) / 2 + 1.5) for cx, cz, c, w, d, *_ in CASAS]
MOLINO = (-84, 45)
TORRE = (41, -47)
terrazas += [(TORRE[0] + 3.5, TORRE[1] + 3.5, 5.5, 5.5)]
H[np.hypot(XC - MOLINO[0], ZC - MOLINO[1]) < 16] += 0
colina = np.clip(1 - np.hypot(XC - MOLINO[0], ZC - MOLINO[1]) / 24, 0, 1)
H = np.where(D > 50, H + suave(colina, 0, 0.75) * 7 * (1 - (mn + ms).clip(0, 1)), H)
altura_casa = []
for cx, cz, hx, hz in terrazas:
    a, b = idx(cx, cz)
    n = int(round(float(H[a - 3:a + 4, b - 3:b + 4].mean())))
    altura_casa.append(n)
    e = np.maximum(np.abs(XC - cx - 0.5) - hx, np.abs(ZC - cz - 0.5) - hz)
    q = 1 - suave(e, 0.5, 5)
    H = np.where(e < 5, n * q + H * (1 - q), H)
# Las calles mandan sobre las terrazas y no pegan saltos.
for _ in range(6):
    m = (H + np.roll(H, 1, 0) + np.roll(H, -1, 0) + np.roll(H, 1, 1) + np.roll(H, -1, 1)) / 5
    H = np.where(camino_puro & (D > 46) & (mn + ms < 0.02), m, H)
H = np.where(av_ns & (np.abs(ZC) < 140) & (np.abs(ZC) > 43), P, H) if False else H
H = np.where((D <= 45), P, H)
tunel = (np.abs(XC) < 5.5) & (((ZC < -44) & (ZC > -140)) | ((ZC > 44) & (ZC < 142)))
suelo_tunel = P + (H0 - P) * suave(np.abs(ZC), 128, 141)
SUELO = np.round(H).astype(int)

# --- Volcado del terreno --------------------------------------------------------------------------------
print("relieve listo", SUELO.min(), SUELO.max())
I = L.id
W = L.W
az = np.random.default_rng(3)
u = az.random(SUELO.shape)
grad = np.maximum.reduce([np.abs(SUELO - np.roll(SUELO, s, a)) for s in (1, -1) for a in (0, 1)])
mont = (mn + ms) > 0.05
roca = (grad >= 3) & mont | (grad >= 2) & mont & (u < 0.55) | (grad >= 3) | (mont & (SUELO > 122) & (u < 0.3))
estrato = ruido(XC + 0 * ZC, ZC, 8, 55, 3)
ys = np.arange(ALTO) + Y0
ROCAS = [I(b) for b in ("stone", "andesite", "stone", "tuff", "cobblestone", "stone", "andesite", "mossy_cobblestone", "smooth_basalt")]
ROCAS = np.array(ROCAS, np.uint16)
capas = ruido(np.arange(ALTO)[:, None] * 1.0, np.zeros((ALTO, 1)), 5, 91, 2)[:, 0]
for k, y in enumerate(ys):
    fondo = SUELO - y
    rb = ROCAS[np.clip(((estrato * 1.3 + capas[k] * 0.7 + u * 0.35) * 5.2).astype(int), 0, 8)]
    capa = np.where(fondo >= 4, I("stone"), I("dirt")).astype(np.uint16)
    capa = np.where(fondo == 0, I("grass_block"), capa)
    capa = np.where(roca, rb, capa)
    # La roca asoma en las paredes aunque la columna termine en hierba.
    capa = np.where((fondo > 1) & (mont | (grad >= 2)), rb, capa)
    W[:, k, :] = np.where(fondo >= 0, capa, 0)

# Agua: lecho de grava y arena con plantas.
prof = np.where(canal, 3, 2 + (d_agua * 0) + (distancia(~agua, 6) * 0.7)).round().astype(int).clip(2, 5)
for k, y in enumerate(ys):
    lecho = AGUA - prof
    m = agua & (fn < 1.5) & (fs < 1.5) | canal
    m &= RAD < 206
    W[:, k, :] = np.where(m & (y > lecho) & (y <= AGUA), I("water"), W[:, k, :])
    W[:, k, :] = np.where(m & (y > AGUA), 0, W[:, k, :])
    fondo_b = np.where(u < 0.3, I("gravel"), np.where(u < 0.55, I("sand"), np.where(u < 0.7, I("clay"), np.where(u < 0.85, I("stone"), I("mossy_cobblestone")))))
    W[:, k, :] = np.where(m & (y <= lecho) & (y > lecho - 3), fondo_b, W[:, k, :])
mojado = agua & ((fn < 1.5) & (fs < 1.5) | canal) & (RAD < 206)
SUELO = np.where(mojado, AGUA, SUELO)


def s(x, z):
    a, b = idx(math.floor(x), math.floor(z))
    return int(SUELO[a, b]) if 0 <= a < 2 * R and 0 <= b < 2 * R else 72


def seco(x, z):
    a, b = idx(math.floor(x), math.floor(z))
    return 0 <= a < 2 * R and 0 <= b < 2 * R and not mojado[a, b]


# --- Pavimento ------------------------------------------------------------------------------------------
PLAZA_B = [("polished_andesite", 5), ("andesite", 3), ("stone_bricks", 4), ("smooth_stone", 1)]
CALLE_B = [("stone_bricks", 4), ("cobblestone", 3), ("andesite", 3), ("gravel", 2), ("mossy_cobblestone", 1), ("cracked_stone_bricks", 1)]
SENDA_B = [("dirt_path", 6), ("gravel", 3), ("coarse_dirt", 2), ("cobblestone", 1), ("packed_mud", 2)]
ocupado = np.zeros_like(mojado)
for a in range(2 * R):
    for b in range(2 * R):
        x, z = a - R, b - R
        d = D[a, b]
        if d < 30.5:
            ang = math.atan2(ZC[a, b], XC[a, b])
            punta = abs((ang / (math.pi / 4) + 0.5) % 1 - 0.5) * (math.pi / 4) * d
            if d < 1.0:
                m = "stone_bricks"
            elif 11 < d <= 12.2 or 28.6 < d:
                m = "polished_deepslate"
            elif 27.4 < d <= 28.6 or 12.2 < d <= 13.2:
                m = "light_blue_concrete" if d > 20 else "smooth_quartz"
            elif punta < 0.8 and d > 13:
                m = "smooth_quartz"
            elif punta < 1.8 and d > 13:
                m = "polished_deepslate"
            elif d <= 11:
                m = "polished_diorite" if (x + z) % 2 else "polished_andesite"
            else:
                # Losas grandes en damero con juntas de adoquín.
                m = "stone_bricks" if x % 4 == 0 or z % 4 == 0 else "polished_andesite" if (x // 4 + z // 4) % 2 else "smooth_stone"
            L.pon(x, P, z, m)
            ocupado[a, b] = True
        elif paseo[a, b]:
            m = "polished_deepslate" if d < 37.5 or d > 43 else pz.mezcla(rng, PLAZA_B)
            for y in range(P - 1, P + 1):
                L.pon(x, y, z, m)
            for y in range(P + 1, P + 6):
                L.pon(x, y, z, "air")
            SUELO[a, b] = P
            mojado[a, b] = False
            ocupado[a, b] = True
        elif canal[a, b]:
            pass
        elif camino[a, b] and not mojado[a, b] and not (mont[a, b] and abs(XC[a, b]) < 6):
            h = H[a, b]
            y = int(SUELO[a, b])
            lista = CALLE_B if (muelle[a, b] or av_ns[a, b] or calle[a, b]) else SENDA_B
            m = pz.mezcla(rng, lista)
            L.pon(x, y, z, m)
            if h - y > 0.2 and lista is CALLE_B:
                L.pon(x, y + 1, z, rng.choice(["stone_brick_slab", "cobblestone_slab", "andesite_slab"]) + "[type=bottom]")
            ocupado[a, b] = True
# Muros del canal.
for a in range(R - 40, R + 40):
    for b in range(R - 40, R + 40):
        d = D[a, b]
        if 29.4 < d <= 30.5 or 36.5 <= d < 37.6:
            for y in range(66, P):
                L.pon(a - R, y, b - R, pz.mezcla(rng, pz.PIEDRA))

# --- Túneles bajo las montañas y puente del lago -------------------------------------------------------------
for z in range(-140, 143):
    if abs(z) < 44:
        continue
    for x in range(-6, 7):
        a, b = idx(x, z)
        y0 = int(round(P + (float(H0[a, b]) - P) * float(suave(abs(z), 126, 140)))) if abs(z) > 126 else P
        roca_enc = max(int(SUELO[idx(xx, z)]) for xx in (-7, 0, 7)) > P + 9
        if abs(x) <= 4:
            sobre = mojado[a, b]
            L.pon(x, y0, z, "polished_deepslate" if abs(x) == 4 else pz.mezcla(rng, CALLE_B if not sobre else [("stone_bricks", 4), ("polished_andesite", 3)]))
            if sobre:
                L.pon(x, y0 - 1, z, "stone_bricks" if z % 8 < 2 else "stone_brick_slab[type=top]")
                if z % 8 < 2 and abs(x) in (4, 3):
                    for y in range(64, y0):
                        L.pon(x, y, z, "stone_bricks")
            alto = 8 - max(0, abs(x) - 2)
            for y in range(y0 + 1, y0 + alto):
                L.pon(x, y, z, "air")
            SUELO[a, b] = y0
            mojado[a, b] = False
            ocupado[a, b] = True
            if roca_enc:
                L.pon(x, y0 + alto, z, "stone_bricks" if z % 6 else "polished_deepslate")
                if z % 6 == 0 and x == 0:
                    L.pon(x, y0 + alto - 1, z, "lantern[hanging=true]")
        elif abs(x) == 5 and roca_enc:
            for y in range(y0 - 1, y0 + 7):
                L.pon(x, y, z, "polished_deepslate" if z % 6 == 0 else pz.mezcla(rng, pz.PIEDRA))
        elif abs(x) == 5 and mojado[a, b]:
            L.pon(x, y0, z, "stone_bricks")
            L.pon(x, y0 + 1, z, "stone_brick_wall")
            if z % 8 == 0:
                L.pon(x, y0 + 2, z, "lantern[hanging=false]")


def boca(z, cara):
    """Portada de piedra en la entrada de un túnel."""
    for x in range(-9, 10):
        for y in range(P - 2, P + 13):
            q = math.hypot(x, max(0, y - P - 4))
            if q < 4.6 and y > P:
                continue
            if q < 9.3 - (0 if y < P + 5 else 0.6):
                b = "polished_deepslate" if q < 5.7 else pz.mezcla(rng, pz.PIEDRA)
                for k in range(3 if q >= 5.7 else 4):
                    L.pon(x, y, z - k * cara, b)
    L.pon(0, P + 9, z + cara, "gold_block")
    for x in (-7, 7):
        L.pon(x, P + 4, z + cara, "lantern[hanging=true]")
        L.pon(x, P + 5, z + cara, "stone_brick_slab[type=bottom]")


boca(-71, 1)
boca(89, -1)
boca(-131, -1)
boca(134, 1)


# --- Puentes de la plaza ---------------------------------------------------------------------------------
PUENTES = [-90, 90, 20, -20, 160, 200]
for g in PUENTES:
    a0 = math.radians(g)
    ux, uz = math.cos(a0), math.sin(a0)
    for x in range(-42, 42):
        for z in range(-42, 42):
            t, v = (x + 0.5) * ux + (z + 0.5) * uz, -(x + 0.5) * uz + (z + 0.5) * ux
            if not 29 < t < 38 or abs(v) > 3.4:
                continue
            h = P + 1.6 * math.sin(math.pi * (t - 29) / 9)
            medio = round(h * 2) / 2
            y = int(math.floor(medio))
            if abs(v) <= 2.5:
                L.pon(x, y, z, pz.mezcla(rng, [("stone_bricks", 5), ("polished_andesite", 3)]))
                if medio > y:
                    L.pon(x, y + 1, z, "stone_brick_slab[type=bottom]")
                L.pon(x, y - 1, z, "stone_bricks")
            else:
                for yy in range(y - 1, y + 1):
                    L.pon(x, yy, z, "polished_deepslate")
                L.pon(x, y + 1, z, "stone_brick_wall")
                if abs(t - 30) < 0.6 or abs(t - 37) < 0.6:
                    L.pon(x, y + 2, z, "stone_brick_wall")
                    L.pon(x, y + 3, z, "lantern[hanging=false]")


def en_puente(x, z, margen=3.6):
    for g in PUENTES:
        ux, uz = math.cos(math.radians(g)), math.sin(math.radians(g))
        if x * ux + z * uz > 0 and abs(-x * uz + z * ux) < margen:
            return True
    return False


# Pretil del canal con farolas.
for a in range(R - 40, R + 40):
    for b in range(R - 40, R + 40):
        x, z, d = a - R, b - R, D[a, b]
        if 29.5 < d <= 30.5 and not en_puente(x + 0.5, z + 0.5):
            L.si_libre(x, P + 1, z, "stone_brick_wall")
        if 36.5 <= d < 37.5 and not en_puente(x + 0.5, z + 0.5) and not (abs(z + 0.5) < 5.5):
            L.si_libre(x, P + 1, z, "azalea_leaves[persistent=true]" if rng.random() < 0.75 else "flowering_azalea_leaves[persistent=true]")
for i in range(24):
    g = (i + 0.5) * 15
    for r, bz in ((42.6, 0),):
        x, z = math.floor(r * math.cos(math.radians(g))), math.floor(r * math.sin(math.radians(g)))
        if abs(z) > 6 and abs(x) > 6:
            pz.farola(L, x, P + 1, z, brazo="west" if x > 0 else "east")


# Plaza: fuente, árboles, bancos, farolas, puestos y quiosco de Ivy.
def fuente(cx, cz, r):
    for x in range(-r - 1, r + 2):
        for z in range(-r - 1, r + 2):
            q = math.hypot(x, z)
            if q <= r + 0.4:
                if q > r - 0.7:
                    L.pon(cx + x, P + 1, cz + z, "smooth_quartz")
                    L.pon(cx + x, P, cz + z, "stone_bricks")
                else:
                    L.pon(cx + x, P - 1, cz + z, "sea_lantern" if (x + z) % 3 == 0 else "light_blue_concrete")
                    L.pon(cx + x, P, cz + z, "water")
                    L.pon(cx + x, P + 1, cz + z, "water")
    # Dos platos de cuarzo con agua que rebosa y corona dorada.
    for y in range(P, P + 5):
        L.pon(cx, y, cz, "quartz_pillar[axis=y]")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            q = math.hypot(dx, dz)
            if q < 0.5 or q > 2.3:
                continue
            f = ("west" if dx > 0 else "east") if abs(dx) >= abs(dz) else ("north" if dz > 0 else "south")
            if q > 1.5:
                L.pon(cx + dx, P + 3, cz + dz, "smooth_quartz_slab[type=top]")
            else:
                L.pon(cx + dx, P + 2, cz + dz, f"smooth_quartz_stairs[facing={f},half=top,shape=straight]")
                L.pon(cx + dx, P + 3, cz + dz, "smooth_quartz")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        L.pon(cx + dx, P + 4, cz + dz, "water[level=1]")
        for y in range(P + 2, P + 4):
            L.pon(cx + 3 * dx, y, cz + 3 * dz, "water[level=8]")
        L.pon(cx + 2 * dx, P + 4, cz + 2 * dz, "water[level=2]")
        L.pon(cx + 3 * dx, P + 4, cz + 3 * dz, "water[level=3]")
    L.pon(cx, P + 5, cz, "smooth_quartz_slab[type=bottom]")
    meta["particulas"].append({"tipo": "fuente", "x": cx + 0.5, "y": P + 5.2, "z": cz + 0.5})


fuente(0, -5, 5)


def jardinera(cx, cz, r, tipo, h, ra, faroles=0):
    for x in range(-r - 1, r + 2):
        for z in range(-r - 1, r + 2):
            q = math.hypot(x, z)
            if q <= r + 0.4:
                L.pon(cx + x, P, cz + z, "dirt")
                if q > r - 0.7:
                    L.pon(cx + x, P + 1, cz + z, "stone_bricks")
                    L.pon(cx + x, P + 2, cz + z, "stone_brick_slab[type=bottom]")
                else:
                    L.pon(cx + x, P + 1, cz + z, "grass_block")
                    if rng.random() < 0.6 and q > 1.6:
                        L.pon(cx + x, P + 2, cz + z, rng.choice(pz.FLORES + ["short_grass"]))
    pz.arbol(L, cx, P + 2, cz, tipo, h, ra, rng, faroles)


jardinera(-21, 5, 4, "cerezo", 8, 4.2, 3)
jardinera(20, 5, 4, "cerezo", 8, 4.2, 3)
for x, z, g in ((-14, 5, 1), (13, 9, 3), (-14, 9, 1), (13, 5, 3)):
    pass
for x, z in ((-9, -20), (8, -20), (-9, 21), (8, 21), (-25, -5), (24, -5)):
    pz.farola(L, x, P + 1, z)
for x, z, g in ((-13, 2, 1), (12, 8, 3), (-13, 7, 1), (12, 13, 3)):
    pz.banco(L, x, P + 1, z, g)
colores = ["light_blue", "yellow", "pink", "blue"]
generos = [["melon", "pumpkin", "hay_block[axis=y]"], ["cake[bites=0]", "candle[candles=4,lit=true]", "potted_allium"], ["potted_cornflower", "potted_pink_tulip", "potted_azure_bluet"], ["flower_pot", "lantern[hanging=false]", "decorated_pot[facing=north]"]]
for (x, z, g), c, ge in zip(((-14, 20, 0), (-22, 14, 1), (9, 20, 0), (22, 18, 3)), colores, generos):
    pz.puesto(L, x, P + 1, z, g, c, ge, rng)


def quiosco(cx, cz):
    """Quiosco de Ivy: seis columnas, mostrador con flores y cúpula azul."""
    r = 3.4
    for x in range(-5, 6):
        for z in range(-5, 6):
            q = math.hypot(x, z)
            if q <= r + 0.8:
                L.pon(cx + x, P, cz + z, "smooth_quartz" if q > r - 0.3 else "light_blue_concrete" if q < 1.2 else "polished_deepslate")
            for j, rr in enumerate((5.4, 4.5, 3.6, 2.6, 1.5)):
                sig = (4.5, 3.6, 2.6, 1.5, 0)[j]
                if sig - 0.9 < q <= rr:
                    borde_q = q > sig
                    f = ("west" if x > 0 else "east") if abs(x) >= abs(z) else ("north" if z > 0 else "south")
                    color = "cyan" if rng.random() < 0.12 else "light_blue"
                    L.pon(cx + x, P + 5 + j, cz + z, f"{color}_concrete_stairs[facing={f},half=bottom,shape=straight]" if borde_q else f"{color}_concrete")
                    if j == 0 and borde_q:
                        L.pon(cx + x, P + 4, cz + z, f"smooth_quartz_stairs[facing={f},half=top,shape=straight]" if q <= 4.5 else "air")
    for i in range(6):
        a = math.radians(30 + 60 * i)
        x, z = round(r * math.cos(a)), round(r * math.sin(a))
        for y in range(1, 5):
            L.pon(cx + x, P + y, cz + z, "quartz_pillar[axis=y]")
    L.pon(cx, P + 10, cz, "gold_block")
    L.pon(cx, P + 11, cz, "end_rod[facing=up]")
    L.pon(cx, P + 7, cz, "light_blue_concrete")
    L.pon(cx, P + 6, cz, "lantern[hanging=true]")
    for x, z in ((3, 0), (-3, 0), (0, -3)):
        for t in (-1, 0, 1):
            xx, zz = (cx + x, cz + t) if x else (cx + t, cz + z)
            L.si_libre(xx, P + 1, zz, "smooth_quartz")
            L.si_libre(xx, P + 2, zz, rng.choice(["potted_pink_tulip", "potted_allium", "potted_cornflower"]) if t else "air")


quiosco(16, -4)
meta["ivy"] = {"x": 16.5, "y": P + 1, "z": -2.4, "giro": 38}


def portal(cx, cz, tipo):
    """Arco de 9 de ancho mirando al sur; el velo de luz lo pone el servidor."""
    for x in range(-5, 6):
        for z in range(-2, 3):
            q = abs(x) / 5.5 + abs(z) / 3
            if q <= 1.2:
                L.pon(cx + x, P, cz + z, "polished_deepslate" if tipo == "parcela" else rng.choice(["moss_block", "mossy_cobblestone", "mossy_stone_bricks"]))
    for x in range(-5, 6):
        for y in range(1, 11):
            q = math.hypot(x, max(0, y - 4.5))
            if 2.6 < q <= 4.7:
                if tipo == "parcela":
                    b = "gold_block" if q < 3.4 else pz.mezcla(rng, [("light_blue_concrete", 3), ("polished_deepslate", 2), ("deepslate_tiles", 2)]) if q > 3.8 else "polished_deepslate"
                    if y == 1 and q > 3.4:
                        b = "smooth_quartz"
                else:
                    b = pz.mezcla(rng, [("mossy_stone_bricks", 5), ("mossy_cobblestone", 4), ("cobbled_deepslate", 2), ("crying_obsidian", 2), ("moss_block", 2)])
                for z in (0,) if q > 3.9 and tipo != "parcela" and rng.random() < 0.3 else (-1, 0) if q > 3.4 else (-1, 0, 1):
                    L.pon(cx + x, P + y, cz + z, b)
    if tipo == "parcela":
        L.pon(cx, P + 10, cz, "gold_block")
        L.pon(cx, P + 11, cz, "end_rod[facing=up]")
        for x in (-5, 5):
            L.pon(cx + x, P + 1, cz, "smooth_quartz")
            L.pon(cx + x, P + 2, cz, "lantern[hanging=false]")
    else:
        pz.copa(L, cx - 3, P + 9, cz - 1, 2.6, 1.7, 2.2, lambda: pz.mezcla(rng, pz.HOJAS["florido"]) + "[persistent=true]", rng)
        pz.copa(L, cx + 4, P + 6, cz - 1, 2.0, 2.0, 1.8, lambda: pz.mezcla(rng, pz.HOJAS["florido"]) + "[persistent=true]", rng)
        for x in (-4, -3, 2, 4):
            for y in range(rng.randint(2, 4)):
                L.si_libre(cx + x, P + 8 - y - abs(x) // 2, cz + 1, "vine[north=true]")
        for x, z in ((-5, 1), (5, 1), (-5, -1), (4, 2)):
            L.si_libre(cx + x, P + 1, cz + z, rng.choice(["azalea", "flowering_azalea", "fern"]))
        L.pon(cx + 5, P + 1, cz, "mossy_cobblestone")
        L.pon(cx + 5, P + 2, cz, "lantern[hanging=false]")
        L.pon(cx - 5, P + 1, cz, "lantern[hanging=false]")
    meta[f"portal_{tipo}"] = {"x": cx + 0.5, "y": P + 1, "z": cz + 0.5}


portal(-18, -16, "parcela")
portal(17, -20, "salvaje")

# --- Título y escudo ------------------------------------------------------------------------------------
lineas = (RECURSOS / "logo_bloques.txt").read_text().split("\n")
corte = lineas.index("---")
clave = {l[0]: l.split(":")[1] for l in lineas[:corte] if l}
filas = [f for f in lineas[corte + 1:] if f]
TZ, TY = -80, 96
ancho = len(filas[0])
for f, fila in enumerate(filas):
    for c, ch in enumerate(fila):
        if ch != ".":
            x, y = c - ancho // 2, TY + len(filas) - 1 - f
            for k in range(4):
                L.pon(x, y, TZ - k, clave[ch] if k in (0, 3) else "gray_concrete" if c > ancho // 2 else "brown_concrete")
for x in range(-ancho // 2, ancho // 2 + 1):
    for z in range(TZ - 4, TZ + 2):
        a, b = idx(x, z)
        for y in range(int(SUELO[a, b]) + 1, TY):
            L.pon(x, y, z, pz.mezcla(rng, [("deepslate_tiles", 3), ("polished_deepslate", 2), ("deepslate_bricks", 2)]))
    if x % 5 == 0:
        for y in (TY + 4, TY + 14):
            L.si_libre(x, y, TZ + 3, "light[level=14]")

# El medallón lleva el escudo por las dos caras. Encima va la imagen original (paquete de texturas); estos bloques
# son lo que ve quien no acepta las texturas, así que el relieve no puede sobresalir del aro.
EZ, EY, EL = 110, 94, 84
sal, prof_e = escudo.leer(LOGO_CALVOS, EL)
fino_e = escudo.fino(sal)
CX = EL // 2
SUBCELDAS = {"ai": (-0.25, -0.25), "ad": (0.25, -0.25), "bi": (-0.25, 0.25), "bd": (0.25, 0.25)}
for j in range(-5, EL + 5):
    for i in range(-5, EL + 5):
        q = math.hypot(i - CX + 0.5, j - CX + 0.5)
        y = EY + EL - 1 - j
        c = sal[j, i] if 0 <= i < EL and 0 <= j < EL else -1
        for cara in (-1, 1):  # -1 mira a la plaza (su derecha es -x); 1, a la puerta sur
            x = CX - 1 - i if cara < 0 else i - CX
            frente = EZ if cara < 0 else EZ + 2
            if q < CX + 0.6:
                L.pon(x, y, EZ + 1, "deepslate_tiles")
                L.pon(x, y, frente, pz.mezcla(rng, [("deepslate_tiles", 4), ("deepslate_bricks", 1)]))
            elif q < CX + 4.5:
                aro = "smooth_quartz" if q < CX + 1.8 else "gold_block" if q < CX + 3.2 else "polished_deepslate"
                falta = {n_ for n_, (du, dv) in SUBCELDAS.items() if math.hypot(i - CX + 0.5 + du, j - CX + 0.5 + dv) > CX + 4.3}
                for k in range(3 if q < CX + 3.2 else 2):
                    L.pon(x, y, frente + cara * k, escudo.esquina(aro, falta) if aro == "polished_deepslate" and cara < 0 else aro)
                L.pon(x, y, EZ + 1, aro)
            if c >= 0:
                cuatro = {"ai": fino_e[2 * j, 2 * i], "ad": fino_e[2 * j, 2 * i + 1], "bi": fino_e[2 * j + 1, 2 * i], "bd": fino_e[2 * j + 1, 2 * i + 1]}
                otros = {k_: v_ for k_, v_ in cuatro.items() if v_ != c}
                n_p = 1 if prof_e[j, i] <= 1 else 2
                detras = next(iter(otros.values()), c)
                if n_p == 2 and detras >= 0:
                    L.pon(x, y, frente + cara, escudo.TONOS[detras][1])
                L.pon(x, y, frente + cara * n_p, escudo.esquina(escudo.TONOS[c][1], set(otros)) if cara < 0 else escudo.TONOS[c][1])
meta["escudos"] = [{"x": 0, "y": EY + CX, "z": EZ - 2.06, "giro": 180, "lado": EL + 10}, {"x": 0, "y": EY + CX, "z": EZ + 5.06, "giro": 0, "lado": EL + 10}]

# Pedestal con la dirección de la web.
LETRAS = {"C": "01110100011000010000100001000101110", "A": "01110100011000111111100011000110001", "L": "10000100001000010000100001000011111", "V": "10001100011000110001100010101000100",
          "O": "01110100011000110001100011000101110", "S": "01111100001000001110000010000111110", "G": "01110100011000010111100011000101110", ".": "0000001101"}
for x in range(-33, 33):
    for z in range(EZ - 4, EZ + 7):
        a, b = idx(x, z)
        tope = EY + 1 + int(max(0, CX - math.sqrt(max(0, CX**2 - (x + 0.5) ** 2))) * 0.55)
        for y in range(int(SUELO[a, b]) + 1, tope):
            L.si_libre(x, y, z, "polished_deepslate" if x in (-33, 32) or y == tope - 1 else pz.mezcla(rng, [("deepslate_tiles", 4), ("deepslate_bricks", 2)]) if z in (EZ - 4, EZ + 6) else "stone")
texto = "CALVOS.GG"
total = sum(3 if t == "." else 6 for t in texto) - 1
for cara, z in ((-1, EZ - 5), (1, EZ + 7)):
    u0 = -total // 2
    for t in texto:
        w_ = 2 if t == "." else 5
        bits = LETRAS[t] if t != "." else "0" * 10 + "1111"
        for n_, bit in enumerate(bits):
            if bit == "1":
                u1 = u0 + n_ % w_
                L.pon(-u1 - 1 if cara < 0 else u1, EY - 1 - n_ // w_, z, "gold_block")
        u0 += w_ + 1
for i in range(-40, 41, 8):
    for j in range(4, EL, 9):
        if math.hypot(i, j - CX) < CX:
            L.si_libre(i, EY + j, EZ - 6, "light[level=15]")
            L.si_libre(i, EY + j, EZ + 8, "light[level=15]")


# --- Cascadas -------------------------------------------------------------------------------------------
def cascada(x0, ancho_c, z_ini, paso, y_max=None):
    """Baja desde z_ini hacia la plaza siguiendo el relieve hasta el lago."""
    for x in range(x0, x0 + ancho_c):
        z = z_ini + rng.randint(0, 1) * paso
        a, b = idx(x, z)
        nivel_a = int(SUELO[a, b])
        L.pon(x, nivel_a, z, "water")
        L.pon(x, nivel_a - 1, z, "stone")
        while 0 < abs(z) < 125:
            z += paso
            a, b = idx(x, z)
            if mojado[a, b]:
                for y in range(AGUA + 1, nivel_a + 1):
                    L.pon(x, y, z, "water[level=8]")
                break
            h = min(int(SUELO[a, b]), nivel_a)
            for y in range(h + 1, int(SUELO[a, b]) + 3):
                L.pon(x, y, z, "air")
            L.pon(x, h - 1, z, "stone")
            for y in range(h, nivel_a + 1):
                L.pon(x, y, z, "water" if y == h and h == nivel_a else "water[level=8]")
            SUELO[a, b] = h
            ocupado[a, b] = True
            nivel_a = h
    meta["particulas"].append({"tipo": "cascada", "x": x0 + ancho_c / 2, "y": AGUA + 1.2, "z": z + 0.5, "ancho": ancho_c})


for x0, w, z0 in ((-30, 6, -77), (24, 6, -77), (-15, 3, -76), (12, 3, -76)):
    cascada(x0, w, z0, 1)
for x0, w, z0 in ((-26, 7, 106), (19, 7, 106), (-56, 5, 100), (51, 5, 100)):
    cascada(x0, w, z0, -1)

# --- Casas ----------------------------------------------------------------------------------------------
for (cx, cz, cara, w, d, pisos, estilo, eje), n in zip(CASAS, altura_casa):
    g = GIROS[cara]
    dx, dz = w // 2, d // 2
    ox, oz = {0: (cx - dx, cz - dz), 1: (cx + dz, cz - dx), 2: (cx + dx, cz + dz), 3: (cx - dz, cz + dx)}[g]
    pz.casa(L, ox, n, oz, g, w, d, pisos, estilo, rng, eje)
    for x in range(int(cx - 8), int(cx + 9)):
        for z in range(int(cz - 8), int(cz + 9)):
            M_dx, M_dz = abs(x - cx), abs(z - cz)
            if M_dx <= (d if g % 2 else w) / 2 + 1 and M_dz <= (w if g % 2 else d) / 2 + 1:
                ocupado[idx(x, z)] = True
    # Caminito de la puerta a la calle.
    ux, uz = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}[cara]
    px, pzz = Marco(L, ox, 0, oz, g).abs(w // 2, 0, 0)[0::2]
    for t in range(1, 14):
        x, z = px + ux * t, pzz + uz * t
        a, b = idx(x, z)
        if camino_puro[a, b] or D[a, b] < 44 or not seco(x, z):
            break
        for e in (0, 1):
            xx, zz = x + (e if uz else 0), z + (e if ux else 0)
            L.pon(xx, s(xx, zz), zz, pz.mezcla(rng, CALLE_B))
            if L.ver(xx, s(xx, zz) + 1, zz).endswith("leaves[persistent=true]"):
                pass
            ocupado[idx(xx, zz)] = True

pz.torre_reloj(L, TORRE[0], altura_casa[-1] if len(altura_casa) == len(terrazas) else altura_casa[len(CASAS)], TORRE[1], rng)
for x in range(TORRE[0] - 1, TORRE[0] + 8):
    for z in range(TORRE[1] - 1, TORRE[1] + 8):
        ocupado[idx(x, z)] = True
ym = s(*MOLINO)
eje = pz.molino(L, MOLINO[0], ym, MOLINO[1], rng)
meta["giratorios"].append({"tipo": "aspas", "x": eje[0], "y": eje[1], "z": eje[2]})
ocupado |= np.hypot(XC - MOLINO[0], ZC - MOLINO[1]) < 6

pz.globo(L, -44, 128, -14, 9, ["light_blue", "white"], rng)
pz.globo(L, 62, 138, 34, 8, ["blue", "light_blue", "white"], rng)
pz.globo(L, 118, 122, -52, 7, ["pink", "white"], rng)
pz.barca(L, 22, AGUA + 1, 66, 1)
pz.barca(L, -28, AGUA + 1, 60, 3, "yellow")
pz.barca(L, 176, AGUA + 1, 3, 0)
pz.barca(L, -177, AGUA + 1, -4, 2, "pink")


# Puentes de piedra donde las calles cruzan el río.
def puente_rio(xc, ancho_p=3):
    z0 = float(zrio[idx(xc, 0)])
    for x in range(xc - ancho_p, xc + ancho_p + 1):
        for z in range(int(z0) - 12, int(z0) + 13):
            t = (z + 0.5 - z0) / 12
            if abs(t) > 1:
                continue
            h = 73 + 3.2 * (1 - t * t)
            a, b = idx(x, z)
            if h < SUELO[a, b]:
                continue
            medio = round(h * 2) / 2
            y = int(medio)
            borde_p = abs(x - xc) == ancho_p
            L.pon(x, y, z, "polished_deepslate" if borde_p else pz.mezcla(rng, CALLE_B[:3]))
            L.pon(x, y - 1, z, "stone_bricks")
            for yy in range(y + 1, y + 4):
                L.pon(x, yy, z, "air")
            if borde_p:
                L.pon(x, y + 1, z, "stone_brick_wall")
            elif medio > y:
                L.pon(x, y + 1, z, "stone_brick_slab[type=bottom]")
            ocupado[a, b] = True
            mojado[a, b] = False


for x in (-66, 66, -120, 119, -140, 139):
    puente_rio(x)


# --- Muralla ---------------------------------------------------------------------------------------------
def muralla():
    for a in range(2 * R):
        for b in range(2 * R):
            r = RAD[a, b]
            if not BORDE + 1 <= r <= BORDE + 4:
                continue
            x, z = a - R, b - R
            lado = x if abs(x) < abs(z) or (abs(ZC[a, b]) > abs(XC[a, b])) else z
            otro = lado + 0.5
            puerta = abs(otro) < 5
            g = s(x, z)
            torre = abs((abs(otro) + 20) % 40 - 20) < 3.6 and abs(otro) > 12 or r >= 0 and min(abs(XC[a, b]), abs(ZC[a, b])) > 214
            alto = 15 if torre else 10
            for y in range(64, 72 + alto + 1):
                if puerta and P - 2 < y < 72 + 8 - max(0, abs(otro) - 2.5) * 1.2:
                    if y > 72:
                        L.pon(x, y, z, "air")
                        continue
                b_ = pz.mezcla(rng, pz.PIEDRA)
                if y == 72 + alto - 3:
                    b_ = "polished_deepslate"
                interior_m = r in (BORDE + 2, BORDE + 3) and y >= 72 + alto - 1 and not (torre and y < 72 + alto - 1)
                almena = r in (BORDE + 1, BORDE + 4) and y == 72 + alto and int(math.floor(lado)) % 3 == 0
                if interior_m or almena:
                    continue
                L.pon(x, y, z, b_)
            if torre and r == BORDE + 2 and int(lado) % 40 == 20:
                L.pon(x, 72 + alto, z, "campfire[facing=north,lit=true]")
            ocupado[a, b] = True
    for sx in (-1, 1):
        for eje_p in (0, 1):
            for t in (-7, 6):
                x, z = (t, sx * 219) if eje_p == 0 else (sx * 219, t)
                pz.farola(L, x, s(x, z) + 1, z)


muralla()

# --- Zonas verdes ---------------------------------------------------------------------------------------
exec((Path(__file__).parent / "barrios.py").read_text())

# --- Metadatos y salida -----------------------------------------------------------------------------------
meta["spawn"] = {"x": 0, "y": P + 1, "z": 15}
meta["parcelas"] = [{"id": n + 1, "x": i * CELDA - 16, "z": j * CELDA - 16, "y": nivel[i, j]} for n, (i, j) in enumerate(PARCELAS)]
L.conectar()


def exportar():
    datos, indice = bytearray(), []
    for cx in range(2 * R // 16):
        for cz in range(2 * R // 16):
            t = W[cx * 16:cx * 16 + 16, :, cz * 16:cz * 16 + 16].transpose(1, 2, 0).astype("<u2").tobytes()
            z = zlib.compress(t, 9)
            indice.append((len(datos), len(z)))
            datos += z
    with open(RECURSOS / "ciudad.bin", "wb") as f:
        f.write(struct.pack(">IIIII", 0xCA1705, R, Y0, ALTO, len(L.paleta)))
        for b in L.paleta:
            e = ("minecraft:" + b).encode()
            f.write(struct.pack(">H", len(e)) + e)
        for o, n in indice:
            f.write(struct.pack(">II", o, n))
        f.write(datos)
    (RECURSOS / "ciudad.json").write_text(json.dumps(meta, separators=(",", ":")))
    print("bloques distintos", len(L.paleta), "| tamaño", len(datos) // 1024, "KB | parcelas", len(PARCELAS))


exportar()
if "--fotos" in sys.argv:
    from visor import Visor
    destino = Path(sys.argv[sys.argv.index("--fotos") + 1])
    v = Visor(W, L.paleta, np.array([-R, Y0, -R]))
    VISTAS = {
        "norte": ((0.5, P + 2.6, 15.5), 180, -8), "sur": ((0.5, P + 2.6, -12), 0, -16), "este": ((-6, P + 3, 12), -80, -2), "oeste": ((6, P + 3, 12), 80, -2),
        "aerea": ((-70, 150, 60), -130, 38), "calle": ((66.5, 77, 6), 180, 0), "alta": ((0, 176, 235), 180, 28), "pueblo": ((40, 92, 6), -70, 18),
        "lago": ((-30, 80, 52), -35, -10), "parcelas": ((150, 100, 150), 135, 25),
    }
    pedidas = sys.argv[sys.argv.index("--fotos") + 2].split(",") if len(sys.argv) > sys.argv.index("--fotos") + 2 else VISTAS
    for n in pedidas:
        v.foto(destino / f"{n}.png", *VISTAS[n], tam=(1280, 720))
