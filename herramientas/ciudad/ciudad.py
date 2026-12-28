#!/usr/bin/env python3
"""Genera la ciudad de CalvosCraft: valle verde con plaza y canal, centro moderno, parcelas y muro.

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

import moderno as md
import piezas as pz
from lienzo import ALTO, R, Y0, Lienzo, ruido, suave

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = RAIZ / "mod/src/main/resources/calvoscraft"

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
meta = {"neones": [], "paseos": [], "norias": [], "animales": [], "particulas": []}


def idx(x, z):
    return int(x) + R, int(z) + R


# --- Reparto de celdas -------------------------------------------------------------------------------
# Cada cuadrante de la ciudad es el mismo reparto en espejo. Las celdas miden 32 y van separadas por calles de 8.
PEQUENAS = [(3, 1), (3, 2), (1, 4)]  # cuatro parcelas de 14 x 14 por celda, con un paso en cruz
MEDIANAS = [(4, 1), (3, 3), (2, 4), (1, 5), (3, 5)]  # una de 32 x 32
GRANDES = [(4, 2), (4, 4)]  # una de 72 x 72 que ocupa cuatro celdas, contando desde esta hacia fuera
VERDES = [(5, 1), (3, 4), (2, 5)]


def espejo(celdas_):
    cerca = lambda c: (c[0] ** 2 + c[1] ** 2, math.atan2(c[1], c[0]))
    return sorted(((i * si, j * sj) for i, j in celdas_ for si in (-1, 1) for sj in (-1, 1)), key=cerca)


ZONAS = espejo(VERDES)
RECINTOS = []  # (tamaño, x, z, lado, grupo): las del mismo grupo comparten altura
for i, j in espejo(PEQUENAS):
    x0, z0 = i * CELDA - 16, j * CELDA - 16
    RECINTOS += [(0, x0 + u, z0 + v, 14, (x0, z0, 32)) for v in (18, 0) for u in (0, 18)]
for i, j in espejo(MEDIANAS):
    x0, z0 = i * CELDA - 16, j * CELDA - 16
    RECINTOS.append((1, x0, z0, 32, (x0, z0, 32)))
for i, j in espejo(GRANDES):
    x0, z0 = (i if i > 0 else i - 1) * CELDA - 16, (j if j > 0 else j - 1) * CELDA - 16
    RECINTOS.append((2, x0, z0, 72, (x0, z0, 72)))
GRUPOS = sorted({g for *_, g in RECINTOS})

# --- Relieve: todo césped, con dos lomas largas que sostienen los carteles ------------------------------------
onda = ruido(XC, ZC, 62, 5, 3)
fina = ruido(XC, ZC, 24, 22, 3) - 0.5
H = np.maximum(73.2 + 7 * (onda - 0.42), 72.7)
pueblo = 74 + 3.2 * suave(np.abs(ZC), 13, 50)
m_pueblo = suave(np.abs(XC), 40, 52) * (1 - suave(np.abs(XC), 98, 118)) * (1 - suave(np.abs(ZC), 58, 76))
H = H * (1 - m_pueblo) + pueblo * m_pueblo
H = P + (H - P) * suave(D, 45, 56)
fn, fs = -54 - ZC, ZC - 74  # cuánto se ha entrado en cada loma
ANCHO_N = 1 - suave(np.abs(XC), 70, 108)
ANCHO_S = 1 - suave(np.abs(XC), 74, 112)
loma_n = 21.5 * suave(fn, 0, 27) * (1 - suave(-ZC, 90, 139)) * ANCHO_N
loma_s = 18 * suave(fs, 0, 25) * (1 - suave(ZC, 108, 140)) * ANCHO_S
loma_n += 9 * np.exp(-(((np.abs(XC) - 84) / 17) ** 2) - ((ZC + 98) / 17) ** 2) + 5 * np.exp(-((XC / 34) ** 2) - ((ZC + 101) / 10) ** 2)
loma_s += 9 * np.exp(-(((np.abs(XC) - 88) / 16) ** 2) - ((ZC - 104) / 15) ** 2)
loma = loma_n + loma_s
H = H + loma + fina * 5 * np.clip(loma / 12, 0, 1)
lomas = loma > 1.5
CN, CS = 95, 91  # altura de las repisas de los carteles
TZ, CZ = -80, 101
H = np.where((np.abs(XC) < 62) & (np.abs(ZC - TZ + 1) < 5), CN, H)
H = np.where((np.abs(XC) < 74) & (np.abs(ZC - CZ) < 6), CS, H)

# --- Agua --------------------------------------------------------------------------------------------
canal = (D > 30.5) & (D < 36.5)
zrio = 5.5 * np.sin(XC / 34) * suave(np.abs(XC), 52, 90)
lago_e = np.hypot((np.abs(XC) - 178) * 0.8, ZC - zrio) + (onda - 0.5) * 10
d_rio = np.abs(ZC - zrio) - (4.4 + 1.8 * ruido(XC, ZC, 22, 31, 2) * suave(np.abs(XC), 90, 120))
d_rio = np.where((np.abs(XC) < 33) | (np.abs(XC) > 186), 99, d_rio)
d_rio = np.minimum(d_rio, lago_e - 14)
lago_s = np.hypot(XC / 1.5, ZC - 60) + fina * 9 < 15.5
estanques = np.minimum(np.hypot(np.abs(XC) - 27, ZC + 56), np.hypot(np.abs(XC) - 20, ZC + 51)) + fina * 5 < 7
agua = (canal | (d_rio < 0) | lago_s | estanques & (np.abs(XC) > 8)) & (RAD < 205)


def distancia(m, tope=8):
    """Distancia (en pasos) a la máscara, hasta `tope`."""
    d = np.where(m, 0, tope)
    for i in range(1, tope):
        q = d < i
        v = q | np.roll(q, 1, 0) | np.roll(q, -1, 0) | np.roll(q, 1, 1) | np.roll(q, -1, 1)
        d = np.where((d == tope) & v, i, d)
    return d


d_agua = distancia(agua, 9)
H = np.where((D > 45) & (d_agua < 9), np.minimum(H, 72.4 + d_agua * 0.55), H)
H = H + (72 - H) * suave(RAD, 206, 219)

# --- Parcelas y solares -------------------------------------------------------------------------------
nivel = {}


def altura_media(x, z, lado):
    a, b = idx(x, z)
    n = int(round(float(H[a:a + lado, b:b + lado].mean())))
    lejos = max(abs(x + lado / 2), abs(z + lado / 2)) > 180
    return max(72, min(77, n)) if lejos else max(73, min(80, n))


for i, j in ZONAS:
    nivel[i, j] = altura_media(i * CELDA - 16, j * CELDA - 16, 32)
for g in GRUPOS:
    nivel[g] = altura_media(*g)
H0 = H.copy()


def explanar(x0, z0, x1, z1, n, falda=5.0):
    """Deja llano el rectángulo [x0, x1] x [z0, z1] a la altura n y suaviza los bordes."""
    global H
    e = np.maximum(np.maximum(np.maximum(x0 - X, X - x1), 0), np.maximum(np.maximum(z0 - Z, Z - z1), 0))
    q = 1 - suave(e, 0.9, falda)
    H = np.where(e < falda, n * q + H * (1 - q), H)


for x0, z0, lado in GRUPOS:
    explanar(x0, z0, x0 + lado - 1, z0 + lado - 1, nivel[x0, z0, lado])

# --- Caminos -----------------------------------------------------------------------------------------
paseo = (D > 36.5) & (D < 44.5)
muelle = (np.abs(np.abs(ZC - zrio) - 8.2) < 2.6) & (np.abs(XC) > 42) & (np.abs(XC) < 214)
muelle &= ~((np.abs(XC) > 156) & (lago_e < 17))
# En el centro el paseo llega hasta el borde del agua, todo a la misma altura.
ribera = (np.abs(ZC - zrio) < 10.8) & (np.abs(XC) > 43) & (np.abs(XC) < 104)
muelle |= ribera
av_ns = (np.abs(XC) < 4.5) & (np.abs(ZC) > 43)
en_centro = (np.abs(XC) < 101) & (np.abs(ZC) < 58)
calzada = (np.abs(np.abs(XC) - 66) < 2.6) & (np.abs(ZC) < 58)
acera = (np.abs(np.abs(XC) - 66) < 5.2) & (np.abs(ZC) < 58) & (np.abs(ZC) > 9) & ~calzada
acera |= ((np.abs(np.abs(ZC) - 25.5) < 1.6) | (np.abs(np.abs(ZC) - 40.5) < 1.6)) & (np.abs(XC) > 44) & (np.abs(XC) < 88) & ~calzada
rejilla = np.zeros_like(canal)
for k in range(-5, 5):
    c = 40 * k + 20
    for eje, otro in ((XC, ZC), (ZC, XC)):
        rejilla |= (np.abs(eje - c) < 2.1) & (np.abs(otro) < 219)
rejilla |= np.abs(np.maximum(np.abs(XC), np.abs(ZC)) - 217) < 2
rejilla &= ~((np.abs(XC) < 97.5) & (np.abs(ZC) < 137.5)) & (RAD < BORDE)
for t_, x0, z0, lado, _ in RECINTOS:
    if t_ == 2:
        rejilla &= ~((X >= x0 - 1) & (X <= x0 + lado) & (Z >= z0 - 1) & (Z <= z0 + lado))
camino = (paseo | muelle | av_ns | calzada | acera | rejilla) & (RAD < MURO + 14)

# Solares del centro: (x0, z0, ancho, fondo, pisos, estilo, opciones, rótulo).
# x0 y z0 son la esquina más cercana a la plaza en valor absoluto; se reflejan en cada cuadrante.
CENTRO = {
    (1, -1): [(46, 12, 15, 12, 4, "curva", {"acento": "green"}, "CAFÉ BRILLO"), (46, 27, 15, 12, 5, "cubos", {"acento": "orange"}, "GIMNASIO"),
              (47, 42, 14, 12, 3, "piedra", {"toldo": "red"}, "CINE CALVO"), (71, 12, 14, 12, 8, "ola", {"acento": "light_blue", "azotea": "piscina"}, "HOTEL IVY"),
              (71, 45, 14, 12, 4, "ladrillo", {"azotea": "terraza", "toldo": "green"}, "MERCADO")],
    (1, 1): [(46, 12, 15, 12, 4, "crema", {"toldo": "red", "balcones": True}, "PIZZA CALVA"), (46, 27, 15, 12, 6, "escalones", {"acento": "cyan", "verde": 0.7}, "RADIO CALVOS"),
             (44, 42, 16, 12, 4, "cubos", {"acento": "yellow"}, "ARCADE"), (71, 12, 14, 12, 8, "oficina", {"unidad": 4, "retranqueos": (6,), "azotea": "terraza"}, "BANCO DE PELO"),
             (71, 27, 14, 12, 6, "curva", {"acento": "orange", "madera": "stripped_spruce_wood[axis=y]"}, "BAR IVY"), (71, 42, 14, 13, 5, "escalones", {"acento": "light_blue"}, "LIBRERÍA")],
    (-1, -1): [(46, 12, 15, 12, 5, "ola", {"acento": "light_blue"}, "PELUQUERÍA (CERRADA)"), (46, 27, 15, 12, 5, "cubos", {"acento": "red", "madera": "stripped_spruce_wood[axis=y]"}, "SUSHI"),
               (47, 42, 14, 12, 3, "crema", {}, "ESCUELA"), (71, 12, 14, 12, 7, "escalones", {"acento": "blue"}, "SALA DE FIESTAS"),
               (71, 27, 14, 12, 12, "ola", {"acento": "cyan", "verde": 0.85}, "CALVOS INC."), (71, 42, 14, 13, 6, "curva", {"acento": "cyan", "azotea": "piscina"}, "SPA")],
    (-1, 1): [(46, 12, 15, 12, 4, "curva", {"acento": "yellow", "madera": "stripped_spruce_wood[axis=y]"}, "CALVOBURGER"), (46, 27, 15, 12, 6, "escalones", {"acento": "orange", "verde": 0.7}, "HELADOS"),
              (44, 42, 16, 12, 3, "cubos", {"acento": "green"}, "JUGUETES"), (71, 12, 14, 12, 7, "ola", {"acento": "yellow"}, "MUSEO DEL PEINE")],
}
TORRE = (69, 26)  # rascacielos, cuadrante noreste
NORIA = (-85, 44, 16)
SOLARES = []


def reflejo(sx, sz, x0, z0, w, d):
    return (x0 if sx > 0 else -x0 - w), (z0 if sz > 0 else -z0 - d)


for (sx, sz), lista in CENTRO.items():
    for e in lista:
        xa, za = reflejo(sx, sz, e[0], e[1], e[2], e[3])
        n = int(round(float(H[idx(xa + e[2] // 2, za + e[3] // 2)])))
        SOLARES.append((xa, za, n) + e[2:] + ((sx, sz),))
        explanar(xa - 1, za - 1, xa + e[2], za + e[3], n, 3.0)
xt, zt = reflejo(1, -1, TORRE[0], TORRE[1], 18, 18)
nt = int(round(float(H[idx(xt + 8, zt + 8)])))
explanar(xt - 1, zt - 1, xt + 18, zt + 18, nt, 3)
nn = int(round(float(H[idx(NORIA[0], NORIA[1])])))
explanar(NORIA[0] - 16, NORIA[1] - 14, NORIA[0] + 14, NORIA[1] + 13, nn, 4)
# Zonas junto a la segunda fila: cancha, parque infantil y chalés.
LATERALES = [(88, -32, 98, -13), (88, -55, 99, -38), (87, 15, 98, 30), (87, 36, 99, 54), (-100, -31, -88, -14), (-100, -55, -88, -38)]
niveles_lat = []
for x0, z0, x1, z1 in LATERALES:
    n = int(round(float(H[idx((x0 + x1) // 2, (z0 + z1) // 2)])))
    niveles_lat.append(n)
    explanar(x0, z0, x1, z1, n, 3)
seco_ = camino & ~agua
for _ in range(8):
    m = (H + np.roll(H, 1, 0) + np.roll(H, -1, 0) + np.roll(H, 1, 1) + np.roll(H, -1, 1)) / 5
    H = np.where(seco_ & (D > 46) & ~lomas, m, H)
H = np.where(ribera & ~agua & (D > 45.5), 73, H)
H = np.where(D <= 45.5, P, H)
SUELO = np.round(H).astype(int)
print("relieve listo", SUELO.min(), SUELO.max())

# --- Volcado del terreno --------------------------------------------------------------------------------
I, W = L.id, L.W
u = np.random.default_rng(3).random(SUELO.shape)
grad = np.maximum.reduce([np.abs(SUELO - np.roll(SUELO, s_, a)) for s_ in (1, -1) for a in (0, 1)])
ys = np.arange(ALTO) + Y0
for k, y in enumerate(ys):
    fondo = SUELO - y
    capa = np.where(fondo >= 5, I("stone"), I("dirt")).astype(np.uint16)
    capa = np.where((fondo == 0) | (fondo == 1) & (grad >= 2), I("grass_block"), capa)
    # En las cuestas el lateral del césped se ve de tierra: musgo, que es verde por todos lados.
    capa = np.where((fondo >= 0) & (fondo <= 3) & (grad >= 2), I("moss_block"), capa)
    capa = np.where((fondo >= 0) & (fondo <= 3) & (loma > 0.4), I("moss_block"), capa)
    W[:, k, :] = np.where(fondo >= 0, capa, 0)
prof = np.where(canal, 3, 2 + distancia(~agua, 6) * 0.7).round().astype(int).clip(2, 5)
fondo_b = np.where(u < 0.4, I("sand"), np.where(u < 0.6, I("gravel"), np.where(u < 0.72, I("clay"), I("sand"))))
fondo_b = np.where(canal, np.where((X + Z) % 9 == 0, I("sea_lantern"), I("sand")), fondo_b)
for k, y in enumerate(ys):
    lecho = AGUA - prof
    W[:, k, :] = np.where(agua & (y > lecho) & (y <= AGUA), I("water"), W[:, k, :])
    W[:, k, :] = np.where(agua & (y > AGUA), 0, W[:, k, :])
    W[:, k, :] = np.where(agua & (y <= lecho) & (y > lecho - 3), fondo_b, W[:, k, :])
mojado = agua.copy()
SUELO = np.where(mojado, AGUA, SUELO)
ocupado = np.zeros_like(mojado)


def s(x, z):
    a, b = idx(math.floor(x), math.floor(z))
    return int(SUELO[a, b]) if 0 <= a < 2 * R and 0 <= b < 2 * R else 72


def seco(x, z):
    a, b = idx(math.floor(x), math.floor(z))
    return 0 <= a < 2 * R and 0 <= b < 2 * R and not mojado[a, b]


def reservar(x0, z0, x1, z1):
    a, b = idx(x0, z0)
    c, d = idx(x1, z1)
    ocupado[a:c + 1, b:d + 1] = True


# --- Pavimento ------------------------------------------------------------------------------------------
ACERA = [("smooth_stone", 6), ("polished_andesite", 3), ("stone_bricks", 3), ("andesite", 1)]
SENDA_B = [("dirt_path", 1)]


def media(x, y, z, h, b):
    if h - y > 0.2:
        L.pon(x, y + 1, z, b)


for a in range(2 * R):
    for b in range(2 * R):
        x, z = a - R, b - R
        d = D[a, b]
        if d < 30.5:
            ang = math.atan2(ZC[a, b], XC[a, b])
            radio = abs((ang / (math.pi / 4) + 0.5) % 1 - 0.5) * (math.pi / 4) * d  # distancia al radio más cercano (8)
            if d > 28.8 or 9.6 < d <= 10.8:
                m = "polished_deepslate"
            elif 27.4 < d <= 28.8 or 10.8 < d <= 11.8:
                m = "smooth_quartz"
            elif d <= 9.6:
                m = "polished_diorite" if (x + z) % 2 else "polished_andesite"
            elif 18.6 < d <= 19.6:
                m = "light_blue_concrete"
            elif radio < 0.9:
                m = "smooth_quartz"
            elif radio < 1.9:
                m = "polished_deepslate"
            else:
                m = "stone_bricks" if x % 4 == 0 or z % 4 == 0 else "polished_andesite" if (x // 4 + z // 4) % 2 else "smooth_stone"
            L.pon(x, P, z, m)
            ocupado[a, b] = True
        elif paseo[a, b]:
            m = "polished_deepslate" if d < 37.6 or d > 43.4 else "stone_bricks" if 38.6 > d or d > 42.4 else "bricks" if (x + z) % 2 else "granite"
            if 38.6 <= d <= 42.4:
                m = pz.mezcla(rng, ACERA)
            for y in range(P - 2, P + 1):
                L.pon(x, y, z, m if y == P else "stone")
            for y in range(P + 1, P + 6):
                L.pon(x, y, z, "air")
            SUELO[a, b], mojado[a, b], ocupado[a, b] = P, False, True
        elif camino[a, b] and not mojado[a, b] and not (lomas[a, b] and av_ns[a, b]):
            h, y = H[a, b], int(SUELO[a, b])
            if calzada[a, b]:
                cen = abs(abs(XC[a, b]) - 66)
                cebra = abs(abs(z + 0.5) - 25.5) < 1.6 or abs(abs(z + 0.5) - 40.5) < 1.6 or 10 < abs(z + 0.5) < 12.6
                m = "white_concrete" if cebra and x % 2 or (not cebra and cen < 0.6 and z % 6 < 3) else "gray_concrete"
                media_b = "gray_concrete_slab[type=bottom]"
            elif rejilla[a, b]:
                centro = min(abs((XC[a, b] - 20) % 40 - 40 * round(((XC[a, b] - 20) % 40) / 40)), abs((ZC[a, b] - 20) % 40 - 40 * round(((ZC[a, b] - 20) % 40) / 40)))
                m = "gray_concrete" if centro < 1.2 else pz.mezcla(rng, [("smooth_stone", 5), ("polished_andesite", 2)])
                if centro < 0.6 and (x + z) % 5 == 0:
                    m = "light_gray_concrete"
                media_b = "smooth_stone_slab[type=bottom]"
            elif muelle[a, b]:
                m = "polished_deepslate" if d_agua[a, b] == 1 else pz.mezcla(rng, ACERA)
                media_b = "smooth_stone_slab[type=bottom]"
            else:
                m, media_b = pz.mezcla(rng, ACERA), "smooth_stone_slab[type=bottom]"
            L.pon(x, y, z, m)
            media(x, y, z, h, media_b)
            ocupado[a, b] = True
for a in range(R - 40, R + 40):
    for b in range(R - 40, R + 40):
        d = D[a, b]
        if 29.4 < d <= 30.5 or 36.5 <= d < 37.6:
            for y in range(66, P + 1):
                L.pon(a - R, y, b - R, "polished_deepslate" if y == P else pz.mezcla(rng, [("stone_bricks", 5), ("cracked_stone_bricks", 1), ("andesite", 1)]))
# Orillas del río en el centro: muro de piedra, y barandilla en el borde.
for a in range(2 * R):
    for b in range(2 * R):
        if ribera[a, b] and not mojado[a, b] and d_agua[a, b] == 1:
            for y in range(67, SUELO[a, b]):
                L.pon(a - R, y, b - R, "stone_bricks")
            if D[a, b] > 45:
                L.si_libre(a - R, SUELO[a, b] + 1, b - R, "stone_brick_wall" if (a - R) % 6 == 0 else "iron_bars")

# --- Avenida, puente del lago y túneles bajo las lomas ----------------------------------------------------------
for z in range(-140, 143):
    if abs(z) < 44:
        continue
    for x in range(-6, 6):
        a, b = idx(x, z)
        ax = abs(x + 0.5)
        y0 = int(round(P + (float(H0[a, b]) - P) * float(suave(abs(z), 124, 140)))) if abs(z) > 124 else P
        cubierto = max(int(SUELO[idx(xx, z)]) for xx in (-9, 8)) > P + 9
        if ax < 5:
            sobre = mojado[a, b]
            m = "polished_deepslate" if ax > 4 else pz.mezcla(rng, ACERA)
            for y in range(y0 - 1, y0):
                L.pon(x, y, z, "stone_bricks" if sobre else "stone")
            L.pon(x, y0, z, m)
            if sobre and z % 9 < 2 and ax > 2:
                for y in range(63, y0):
                    L.pon(x, y, z, "stone_bricks")
            for y in range(y0 + 1, y0 + 8 - (1 if ax > 4 else 0)):
                L.pon(x, y, z, "air")
            SUELO[a, b], mojado[a, b], ocupado[a, b] = y0, False, True
            if cubierto:
                L.pon(x, y0 + 8 - (1 if ax > 4 else 0), z, "sea_lantern" if ax < 1 and z % 5 == 0 else "smooth_stone" if z % 5 else "polished_deepslate")
                L.pon(x, y0 + 9, z, "stone")
        elif cubierto:
            for y in range(y0 - 1, y0 + 8):
                L.pon(x, y, z, "polished_deepslate" if z % 5 == 0 or y <= y0 + 1 else pz.mezcla(rng, [("stone_bricks", 6), ("andesite", 1)]))
            for y in range(y0 + 8, y0 + 10):
                L.pon(x, y, z, "stone")
        elif mojado[a, b]:
            L.pon(x, y0, z, "stone_bricks")
            L.pon(x, y0 + 1, z, "stone_brick_wall")
            if z % 8 == 0:
                L.pon(x, y0 + 2, z, "lantern[hanging=false]")


def boca(z, cara, n=P):
    """Portada de piedra en la entrada de un túnel."""
    for x in range(-11, 11):
        for y in range(n - 1, n + 14):
            q = math.hypot((x + 0.5), max(0, y - n - 3) * 1.05)
            if q < 5.2 and y > n:
                L.pon(x, y, z, "air")
            elif q < 9.6 and y > n - 1:
                b = "polished_deepslate" if q < 6.3 else "stone_bricks" if q < 8.4 else "polished_andesite"
                for k in range(-2, 2):
                    L.pon(x, y, z - k * cara, b)


for z, cara in ((-60, 1), (80, -1)):
    boca(z, cara)
boca(-125, -1)
boca(127, 1)

# --- Puentes de la plaza ---------------------------------------------------------------------------------
PUENTES = [-90, 90, 20, -20, 160, 200]
for n_p, g in enumerate(PUENTES):
    a0 = math.radians(g)
    ux, uz = math.cos(a0), math.sin(a0)
    for x in range(-42, 42):
        for z in range(-42, 42):
            t, v = (x + 0.5) * ux + (z + 0.5) * uz, -(x + 0.5) * uz + (z + 0.5) * ux
            if not 29 < t < 38 or abs(v) > 3.5:
                continue
            medio = round((P + 1.6 * math.sin(math.pi * (t - 29) / 9)) * 2) / 2
            y = int(math.floor(medio))
            if abs(v) <= 2.6:
                L.pon(x, y, z, "polished_andesite" if (x + z) % 2 else "smooth_stone")
                L.pon(x, y - 1, z, "stone_bricks")
                if medio > y:
                    L.pon(x, y + 1, z, "smooth_stone_slab[type=bottom]")
            else:
                for yy in range(y - 1, y + 1):
                    L.pon(x, yy, z, "stone_bricks")
                L.pon(x, y + 1, z, "stone_brick_wall")
                if not 30.6 < t < 36.4 and (abs(t - 30) < 0.6 or abs(t - 37) < 0.6):
                    L.pon(x, y + 2, z, "stone_brick_wall")
                    L.pon(x, y + 3, z, "lantern[hanging=false]")


def en_puente(x, z, margen=3.6):
    for g in PUENTES:
        ux, uz = math.cos(math.radians(g)), math.sin(math.radians(g))
        if x * ux + z * uz > 0 and abs(-x * uz + z * ux) < margen:
            return True
    return False


for a in range(R - 40, R + 40):
    for b in range(R - 40, R + 40):
        x, z, d = a - R, b - R, D[a, b]
        if en_puente(x + 0.5, z + 0.5):
            continue
        if 29.5 < d <= 30.5:
            L.si_libre(x, P + 1, z, "stone_brick_wall")
        if 36.5 <= d < 37.5 and abs(z + 0.5) >= 5.5:
            L.si_libre(x, P + 1, z, pz.mezcla(rng, [("azalea_leaves", 4), ("flowering_azalea_leaves", 1)]))
for i in range(24):
    g = math.radians((i + 0.5) * 15)
    x, z = math.floor(43 * math.cos(g)), math.floor(43 * math.sin(g))
    if abs(z) > 6 and abs(x) > 6:
        md.farola(L, x, P + 1, z, "west" if x > 0 else "east")

# --- Plaza -----------------------------------------------------------------------------------------------
def fuente(cx, cz, r):
    for x in range(-r - 1, r + 2):
        for z in range(-r - 1, r + 2):
            q = math.hypot(x, z)
            if q <= r + 0.4:
                if q > r - 0.7:
                    L.pon(cx + x, P + 1, cz + z, "smooth_quartz")
                else:
                    L.pon(cx + x, P - 1, cz + z, "sea_lantern" if (x + z) % 3 == 0 else "light_blue_concrete")
                    L.pon(cx + x, P, cz + z, "water")
                    L.pon(cx + x, P + 1, cz + z, "water")
    for y in range(P, P + 5):
        L.pon(cx, y, cz, "smooth_quartz")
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
        L.pon(cx + 2 * dx, P + 4, cz + 2 * dz, "water[level=2]")
        L.pon(cx + 3 * dx, P + 4, cz + 3 * dz, "water[level=3]")
        for y in range(P + 2, P + 4):
            L.pon(cx + 3 * dx, y, cz + 3 * dz, "water[level=8]")
    L.pon(cx, P + 4, cz, "water")  # manantial: así el agua se mantiene aunque el juego la recalcule
    meta["particulas"].append({"tipo": "fuente", "x": cx + 0.5, "y": P + 5.2, "z": cz + 0.5})


fuente(0, -5, 5)


def jardinera(cx, cz, r, tipo, h, ra):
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
                        L.pon(cx + x, P + 2, cz + z, rng.choice(pz.FLORES))
    pz.arbol(L, cx, P + 2, cz, tipo, h, ra, rng, 3)


jardinera(-21, 5, 4, "roble", 9, 4.6)
jardinera(20, 6, 4, "roble", 9, 4.6)
for x, z, g in ((-13, 2, 1), (12, 10, 3), (-13, 7, 1)):
    f = {1: "west", 3: "east"}[g]
    for t in range(3):
        L.pon(x, P + 1, z + t, f"spruce_stairs[facing={f},half=bottom,shape=straight]")
for x, z in ((-9, -21), (8, -21), (-9, 22), (8, 22), (-25, -5), (25, -5)):
    md.farola(L, x, P + 1, z)
for x, z, c in ((-12, 17, "blue"), (-16, 20, "blue"), (-19, 15, "blue"), (12, 18, "red"), (17, 15, "red")):
    md.sombrilla(L, x, P + 1, z, c)
md.furgoneta(L, -20, P + 1, 21, "blue", -1)
md.furgoneta(L, 13, P + 1, 22, "red", -1)


def quiosco(cx, cz):
    """Mirador de Ivy: cúpula de cristal azul con nervios blancos."""
    for x in range(-6, 7):
        for z in range(-6, 7):
            q = math.hypot(x, z)
            if q <= 5.3:
                L.pon(cx + x, P, cz + z, "polished_deepslate" if q > 4.3 else "polished_diorite")
            for y in range(0, 6):
                qq = math.hypot(q, y * 1.05)
                if 4.4 < qq <= 5.4 and q <= 5.4:
                    ang = (math.degrees(math.atan2(z, x)) + 360) % 45
                    nervio = min(ang, 45 - ang) < 9
                    if y:
                        L.pon(cx + x, P + 4 + y, cz + z, "white_concrete" if nervio or q < 1.2 else "light_blue_stained_glass")
                    else:
                        L.pon(cx + x, P + 4, cz + z, "white_concrete" if nervio else "smooth_quartz_slab[type=top]")
    for g in range(0, 360, 45):
        x, z = round(4.9 * math.cos(math.radians(g))), round(4.9 * math.sin(math.radians(g)))
        for y in range(1, 4):
            L.pon(cx + x, P + y, cz + z, "white_concrete")
    L.pon(cx, P + 9, cz, "gold_block")
    L.pon(cx, P + 10, cz, "end_rod[facing=up]")
    L.pon(cx, P + 8, cz, "sea_lantern")


quiosco(17, -6)
meta["ivy"] = {"x": 17.5, "y": P + 1, "z": -5.5, "giro": 45}


def calvomatica(cx, cz):
    """Máquina de bolas con forma de cabeza calva: gafas, barba, la lengua por rampa y la calva de cristal. Mira al este."""
    dentro = lambda x, z, r: (abs(x) / r) ** 3 + (abs(z) / r) ** 3 <= 1
    capsulas = ["blue_concrete", "yellow_concrete", "red_concrete", "white_concrete", "light_blue_concrete"]
    for x in range(-7, 8):
        for z in range(-7, 8):
            if dentro(x, z, 7.2):
                L.pon(cx + x, P, cz + z, "polished_deepslate" if not dentro(x, z, 6.2) else "polished_diorite")
            if dentro(x, z, 5.6):
                L.pon(cx + x, P + 1, cz + z, "polished_deepslate")
            if dentro(x, z, 4.7):
                for y in range(2, 10):
                    L.pon(cx + x, P + y, cz + z, "white_terracotta")
                L.pon(cx + x, P + 10, cz + z, "gold_block" if not dentro(x, z, 3.7) else "sea_lantern")
    # La calva: un huevo de cristal que continúa la cabeza, con las cápsulas amontonadas dentro.
    calva = lambda x, y, z: (abs(x) / 4.75) ** 2.6 + (abs(z) / 4.75) ** 2.6 + (abs(y) / 6.2) ** 2.6 <= 1
    for x in range(-5, 6):
        for z in range(-5, 6):
            for y in range(1, 7):
                if not calva(x, y, z):
                    continue
                if not all(calva(x + i, y + j, z + k) for i, j, k in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, 0, 1), (0, 0, -1))):
                    L.pon(cx + x, P + 10 + y, cz + z, "white_stained_glass")
                elif y <= 3.4 - math.hypot(x, z) * 0.45 + rng.random():
                    L.pon(cx + x, P + 10 + y, cz + z, rng.choice(capsulas))
    barba, cristal = "brown_concrete", "black_concrete"
    for z in range(-5, 6):
        for y in range(2, 9):
            x = next(x for x in range(6, -1, -1) if x == 0 or dentro(x, z, 4.7))
            a = abs(z)
            b = None
            if y == 8 and 1 <= a <= 3:
                b = barba  # cejas
            elif y == 7 and a <= 4 or y == 6 and 1 <= a <= 3:
                b = cristal
            elif y == 4 and 1 <= a <= 3 or y in (2, 3) and a <= 4:
                b = barba
            if b and x:
                L.pon(cx + x, P + y, cz + z, b)
    for sg in (-1, 1):  # patillas de las gafas, orejas y barba por los lados
        for x in range(-1, 5):
            z = next(z for z in range(6, 0, -1) if dentro(x, z, 4.7))
            L.pon(cx + x, P + 7, cz + sg * z, cristal)
            for y in (2, 3) if x > 1 else (3,) if x > 0 else ():
                L.pon(cx + x, P + y, cz + sg * z, barba)
        for x in (-1, 0):
            for y in (5, 6):
                L.pon(cx + x, P + y, cz + sg * 5, "white_terracotta")
        L.pon(cx, P + 4, cz + sg * 5, "gold_block" if sg > 0 else "white_terracotta")
    for z in (-2, 2):
        L.pon(cx + 4, P + 7, cz + z - 1, "light_blue_concrete")  # brillo de las gafas
    L.pon(cx + 5, P + 5, cz, "white_terracotta")
    L.pon(cx + 5, P + 6, cz, "white_terracotta")
    for z in (-1, 0, 1):  # boca abierta y lengua
        for y in (2, 3):
            L.pon(cx + 4, P + y, cz + z, "air")
            L.pon(cx + 3, P + y, cz + z, "black_concrete")
        L.pon(cx + 4, P + 2, cz + z, "cherry_planks")
        L.pon(cx + 5, P + 2, cz + z, "cherry_slab[type=bottom]")
        L.pon(cx + 6, P + 1, cz + z, "cherry_planks" if z == 0 else "cherry_slab[type=top]")
    L.pon(cx + 7, P + 1, cz, "cherry_slab[type=bottom]")
    a, b = idx(cx, cz)
    ocupado[a - 8:a + 9, b - 8:b + 9] = True
    meta["calvomatica"] = {"x": cx + 4.5, "y": P + 3.3, "z": cz + 0.5}


calvomatica(-19, -5)


def portal(cx, cz, tipo):
    """Aro de 9 de ancho mirando al sur; el velo de luz lo pone el servidor."""
    c1, c2 = ("smooth_quartz", "polished_deepslate") if tipo == "parcela" else ("moss_block", "mossy_stone_bricks")
    for x in range(-6, 7):
        for z in range(-2, 4):
            if (abs(x) / 6.4) ** 2 + (abs(z) / 3.4) ** 2 <= 1:
                L.pon(cx + x, P, cz + z, "smooth_quartz" if abs(z) < 1 and abs(x) < 4 else "polished_deepslate")
        for y in range(0, 11):
            q = math.hypot(x, y - 4)  # el aro se hunde en el suelo: se cruza sin saltar
            if 3.6 < q <= 5.5 and y > 0:
                b = ("stone_bricks" if tipo == "parcela" else pz.mezcla(rng, [("mossy_stone_bricks", 3), ("stone_bricks", 1), ("mossy_cobblestone", 1)])) if q > 4.6 else c1
                for z in (-1, 0) if q > 4.6 else (-1, 0, 1):
                    L.pon(cx + x, P + y, cz + z, b)
                if q > 4.6:
                    L.pon(cx + x, P + y, cz - 2, c2)
    L.pon(cx, P + 9, cz + 1, "gold_block" if tipo == "parcela" else "emerald_block")
    if tipo == "salvaje":
        for _ in range(3):
            pz.copa(L, cx + rng.choice([-4, 4, 5, -3]), P + rng.randint(3, 8), cz - 1, 1.7, 1.4, 1.5, lambda: pz.mezcla(rng, pz.HOJAS["florido"]) + "[persistent=true]", rng)
    for x in (-6, 6):
        L.pon(cx + x, P + 1, cz, "lantern[hanging=false]")
    meta[f"portal_{tipo}"] = {"x": cx + 0.5, "y": P + 1, "z": cz + 0.5}


portal(-18, -16, "parcela")
portal(14, -21, "salvaje")

# --- Carteles gigantes ------------------------------------------------------------------------------------
lineas = (Path(__file__).parent / "titulo.txt").read_text().split("\n")
corte = lineas.index("---")
clave = {l[0]: l.split(":")[1] for l in lineas[:corte] if l}
filas = [f for f in lineas[corte + 1:] if f]
TY, ancho = CN + 1, len(filas[0])
for f, fila in enumerate(filas):
    for c, ch in enumerate(fila):
        if ch != ".":
            for k in range(4):
                L.pon(c - ancho // 2, TY + len(filas) - 1 - f, TZ - k, clave[ch] if k in (0, 3) else "gray_concrete" if c > ancho // 2 else "brown_concrete")
ancho_web = md.cartel(L, "Calvos.gg", 0, CS + 9, CZ - 1, 20)
for x in range(-ancho // 2, ancho // 2 + 1, 5):
    for y in (TY + 4, TY + 14):
        L.si_libre(x, y, TZ + 3, "light[level=14]")
for x in range(-ancho_web // 2, ancho_web // 2 + 1, 5):
    for y in (CS + 6, CS + 14, CS + 24):
        L.si_libre(x, y, CZ - 5, "light[level=15]")
# La loma sube hasta la base de «Calvos»; el «.gg» baja un poco más, así que ahí se queda en la repisa.
for x in range(-ancho_web // 2 - 14, ancho_web // 2 + 2):
    for z in range(CZ - 13, CZ + 15):
        a, b = idx(x, z)
        lado = max(0, -x - 34 + 0, 0) if x < -34 else max(0, x - ancho_web // 2 + 4)
        alto_m = CS + 8 - max(0, abs(z - CZ) - 2) - lado * 2
        for y in range(int(SUELO[a, b]) + 1, alto_m + 1):
            L.si_libre(x, y, z, "moss_block")
        if alto_m > SUELO[a, b]:
            SUELO[a, b] = alto_m

# --- Límite de cada parcela bajo tierra -------------------------------------------------------------------
# Muro que rodea la parcela por fuera: al cavar un sótano se ve hasta dónde llega el terreno. Una franja con luz cada 5 bloques.
for _, x0, z0, lado, g in RECINTOS:
    px, pz_, n = x0 - 1, z0 - 1, nivel[g]
    for t in range(lado + 2):
        for x, z in ((px + t, pz_), (px + t, pz_ + lado + 1), (px, pz_ + t), (px + lado + 1, pz_ + t)):
            for y in range(Y0, min(n, s(x, z)) - 1):
                L.pon(x, y, z, "smooth_stone" if (n - y) % 5 else "sea_lantern" if t % 8 == 4 else "light_blue_concrete")

# --- Edificios --------------------------------------------------------------------------------------------
for xa, za, n, w, d, pisos, estilo, op, rotulo_t, (sx, sz) in SOLARES:
    if estilo in md.ESTILOS:
        md.edificio(L, xa, za, w, d, n, pisos, estilo, rng, **op)
    else:
        md.diseno(L, xa, za, w, d, n, pisos, estilo, rng, cara=sx, **op)
    reservar(xa - 1, za - 1, xa + w, za + d)
    # El rótulo va sobre los escaparates, en la cara que da a la plaza o a la calle.
    cara_x = xa - 0.06 if sx > 0 else xa + w + 0.06
    meta["neones"].append({"t": rotulo_t, "x": round(cara_x, 2), "y": n + 4.05, "z": za + d / 2, "giro": 90 if sx > 0 else -90, "e": round(min(3.0, 26 / max(9, len(rotulo_t))), 2)})
md.rascacielos(L, xt, zt, nt, rng)
reservar(xt - 1, zt - 1, xt + 18, zt + 18)
eje = md.noria_base(L, NORIA[0], nn + 1, NORIA[1], NORIA[2])
meta["norias"].append({"x": eje[0], "y": eje[1], "z": eje[2], "r": NORIA[2]})
reservar(NORIA[0] - 14, NORIA[1] - 6, NORIA[0] + 14, NORIA[1] + 6)

# Laterales: cancha, parque infantil y chalés con piscina.
(xc1, zc1, xc2, zc2), n = LATERALES[0], niveles_lat[0]
md.cancha(L, xc1, zc1, n)
reservar(xc1 - 1, zc1 - 1, xc2 + 1, zc2 + 1)
(xc1, zc1, xc2, zc2), n = LATERALES[2], niveles_lat[2]
md.parque_infantil(L, (xc1 + xc2) // 2, (zc1 + zc2) // 2, n, rng)
reservar(xc1 - 1, zc1 - 1, xc2 + 1, zc2 + 1)
for q_, est in zip((1, 3, 4, 5), ("curva", "cubos", "escalones", "curva")):
    (xc1, zc1, xc2, zc2), n = LATERALES[q_], niveles_lat[q_]
    md.diseno(L, xc1 + 1, zc1 + 1, 10, 9, n, 2, est, rng, acento="light_blue", bajo=4, verde=0.6)
    for x in range(xc1 + 2, xc1 + 10):
        for z in range(zc1 + 12, zc2 - 1):
            orilla = x in (xc1 + 2, xc1 + 9) or z in (zc1 + 12, zc2 - 2)
            L.pon(x, n, z, "smooth_quartz" if orilla else "water")
            if not orilla:
                L.pon(x, n - 1, z, "light_blue_concrete")
                L.pon(x, n - 2, z, "sea_lantern")
    reservar(xc1, zc1, xc2, zc2)

# Coches aparcados junto a la acera.
for x, z, c in ((62, -23, "white"), (69, -36, "gray"), (62, -48, "blue"), (69, 16, "red"), (62, 31, "white"), (69, 46, "black"), (-64, -19, "gray"), (-71, -33, "white"), (-64, -50, "blue"),
                (-71, 17, "white"), (-64, 33, "black"), (-71, 47, "red")):
    y = max(s(x + i, z + k) for i in range(2) for k in range(4)) + 1
    for i in range(2):
        for k in range(4):
            L.pon(x + i, y, z + k, "air")
            if s(x + i, z + k) < y - 1:
                L.pon(x + i, y - 1, z + k, "smooth_stone")
    md.coche(L, x, y, z, c)
    reservar(x, z, x + 1, z + 3)

for g in ((-46, 140, -30, 9, ["light_blue", "white"]), (122, 128, -52, 7, ["red", "white"])):
    pz.globo(L, *g, rng)
pz.barca(L, 14, AGUA + 1, 60, 1)
pz.barca(L, -13, AGUA + 1, 63, 3, "white")
pz.barca(L, 176, AGUA + 1, 3, 0)
pz.barca(L, -177, AGUA + 1, -4, 2, "white")


# Puentes de las calles sobre el río.
def puente_rio(xc, media_a):
    z0 = float(zrio[idx(xc, 0)])
    for x in range(math.floor(xc - media_a), math.ceil(xc + media_a)):
        for z in range(int(z0) - 12, int(z0) + 13):
            t = (z + 0.5 - z0) / 12
            if abs(t) > 1:
                continue
            a, b = idx(x, z)
            h = 73.4 + 2.6 * (1 - t * t)
            if h < SUELO[a, b]:
                continue
            medio = round(h * 2) / 2
            y = int(medio)
            canto = abs(x + 0.5 - xc) > media_a - 1
            asfalto = abs(x + 0.5 - xc) < 2.6 and media_a > 3
            m = "stone_bricks" if canto else "gray_concrete" if asfalto else "smooth_stone"
            L.pon(x, y, z, m)
            L.pon(x, y - 1, z, "stone_bricks")
            for yy in range(y + 1, y + 4):
                L.pon(x, yy, z, "air")
            if canto:
                L.pon(x, y + 1, z, "stone_brick_wall")
            elif medio > y:
                L.pon(x, y + 1, z, f"{'gray_concrete' if asfalto else 'smooth_stone'}_slab[type=bottom]")
            ocupado[a, b], mojado[a, b] = True, False


for x, media_c in ((-66, 4), (66, 4), (-120, 3), (120, 3), (-140, 3), (140, 3)):
    puente_rio(x, media_c)

# --- Muro exterior y puertas ---------------------------------------------------------------------------------
for a in range(2 * R):
    for b in range(2 * R):
        r = RAD[a, b]
        if not BORDE + 1 <= r <= BORDE + 3:
            continue
        x, z = a - R, b - R
        otro = min(abs(XC[a, b]), abs(ZC[a, b]))
        lado = x if abs(ZC[a, b]) > abs(XC[a, b]) else z
        g = s(x, z)
        ocupado[a, b] = True
        if otro < 6:
            continue
        if r == BORDE + 2:
            pilar = lado % 10 == 0 or otro > BORDE
            for y in range(g - 2, g + 5 + pilar):
                L.pon(x, y, z, "polished_andesite" if pilar else pz.mezcla(rng, [("stone_bricks", 7), ("andesite", 1), ("mossy_stone_bricks", 1)]) if y < g + 3 else "iron_bars")
            if pilar:
                L.pon(x, g + 6, z, "lantern[hanging=false]")
        else:
            for y in range(g + 1, g + (3 if rng.random() < 0.6 else 2)):
                L.pon(x, y, z, pz.mezcla(rng, [("azalea_leaves", 3), ("oak_leaves", 3), ("flowering_azalea_leaves", 2)]))
for eje_p in (0, 1):
    for sg in (-1, 1):
        for t in range(-9, 9):
            for y in range(-1, 14):
                q = math.hypot(t + 0.5, max(0, y - 4))
                if not (5.6 < q <= 9.1) or y < 1 and q < 6:
                    continue
                banda = ["polished_deepslate", "stone_bricks", "stone_bricks", "polished_andesite"][min(3, int(q - 5.6))]
                for k in range(-1, 2):
                    x, z = (t, sg * 222 + k) if eje_p == 0 else (sg * 222 + k, t)
                    L.pon(x, 72 + y, z, banda)
        for t in (-7, 6):
            x, z = (t, sg * 217) if eje_p == 0 else (sg * 217, t)
            md.farola(L, x, s(x, z) + 1, z)

# --- Zonas verdes, vegetación y paseos ------------------------------------------------------------------------
exec((Path(__file__).parent / "barrios.py").read_text())

exec((Path(__file__).parent / "luces.py").read_text())

# --- Metadatos y salida -----------------------------------------------------------------------------------
meta["spawn"] = {"x": 0, "y": P + 1, "z": 15}
meta["parcelas"] = [{"id": n + 1, "t": t, "x": x0, "z": z0, "y": nivel[g], "l": lado} for n, (t, x0, z0, lado, g) in enumerate(RECINTOS)]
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
    (RECURSOS / "ciudad.json").write_text(json.dumps(meta, separators=(",", ":"), ensure_ascii=False))
    print("bloques distintos", len(L.paleta), "| tamaño", len(datos) // 1024, "KB | parcelas", [sum(1 for q in RECINTOS if q[0] == t) for t in range(3)])


exportar()
