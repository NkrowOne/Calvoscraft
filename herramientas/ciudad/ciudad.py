#!/usr/bin/env python3
"""Genera la ciudad de CalvosCraft: valle verde con plaza y canal, centro moderno, parcelas, barrio norte y muro.

  python3 ciudad.py            escribe mod/src/main/resources/calvoscraft/ciudad.{bin,json}
  python3 ciudad.py CARPETA    los escribe en CARPETA, para probar sin tocar el mod

Con un mundo ya generado no hay que cambiar la posición ni la altura de las parcelas.
"""
import json
import math
import random
import re
import struct
import sys
import zlib
from pathlib import Path

import numpy as np

import fachadas
import fiesta
import interiores
import moderno as md
import oficios
import piezas as pz
import rutas
from comprobar import parcelas_guardadas
from lienzo import ALTO, R, Y0, Lienzo, ruido, suave

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = Path(sys.argv[1]) if len(sys.argv) > 1 else RAIZ / "mod/src/main/resources/calvoscraft"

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
meta = {"neones": [], "paseos": [], "norias": [], "animales": [], "particulas": [], "entradas": [], "edificios": [], "figuras": [], "ambiente": []}


def azar_desde(n):
    """Pone el azar en un punto fijo: así retocar una zona no cambia los árboles de todas las demás."""
    rng.seed(1907)
    rng.getrandbits(32 * n)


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


def dos_lomas(xa):
    """Altura de las dos lomas; xa es la distancia al eje de la avenida."""
    norte_ = 21.5 * suave(fn, 0, 27) * (1 - suave(-ZC, 90, 139)) * (1 - suave(xa, 70, 108))
    sur_ = 18 * suave(fs, 0, 25) * (1 - suave(ZC, 108, 140)) * (1 - suave(xa, 74, 112))
    norte_ += 9 * np.exp(-(((xa - 84) / 17) ** 2) - ((ZC + 98) / 17) ** 2) + 5 * np.exp(-((xa / 34) ** 2) - ((ZC + 101) / 10) ** 2)
    sur_ += 9 * np.exp(-(((xa - 88) / 16) ** 2) - ((ZC - 104) / 15) ** 2)
    return norte_ + sur_


loma = dos_lomas(np.abs(XC))
H = H + loma + fina * 5 * np.clip(loma / 12, 0, 1)
lomas = loma > 1.5
CN, CS = 95, 91  # altura de las repisas de los carteles
TZ, CZ = -80, 101
H = np.where((np.abs(XC) < 62) & (np.abs(ZC - TZ + 1) < 5), CN, H)
H = np.where((np.abs(XC) < 74) & (np.abs(ZC - CZ) < 6), CS, H)

# --- Agua --------------------------------------------------------------------------------------------
canal = (D > 30.5) & (D < 36.5)
zrio = 5.5 * np.sin(XC / 34) * suave(np.abs(XC), 78, 112)  # recto en el centro: a los dos lados cabe un paseo llano hasta la plaza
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
    nivel[i, j] = P
for g in GRUPOS:
    nivel[g] = altura_media(*g)
# Las parcelas conservan su altura. Todo lo demás, hasta la muralla, va llano y a la altura de la plaza: así ninguna calle necesita escalones.
# Las faldas de las lomas acaban antes de las calles de los lados, que así van llanas. Las parcelas conservan la altura de siempre.
loma_ancha = loma
loma = dos_lomas(np.where(np.abs(XC) > 80, 80 + (np.abs(XC) - 80) * 1.55, np.abs(XC)))
H = P + loma + fina * 5 * np.clip(loma / 12, 0, 1)
H = np.where((D > 45) & (d_agua < 9), np.minimum(H, 72.4 + d_agua * 0.55), H)
H = H + (72 - H) * suave(RAD, 219, 222)
lomas = loma > 1.5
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
ribera = (np.abs(ZC) < 12) & (np.abs(XC) > 43) & (np.abs(XC) < 104)
muelle &= d_agua > 2  # entre el paseo y el agua queda una playa por la que se sale del río
muelle |= ribera
av_ns = (np.abs(XC) < 4.5) & (np.abs(ZC) > 43)
en_centro = (np.abs(XC) < 101) & (np.abs(ZC) < 58)
calzada = (np.abs(np.abs(XC) - 66) < 2.6) & (np.abs(ZC) < 58)
acera = (np.abs(np.abs(XC) - 66) < 5.2) & (np.abs(ZC) < 58) & (np.abs(ZC) > 9) & ~calzada
# Aceras delante y detrás de los edificios: todas las puertas dan a una.
fachada_x = np.where(ZC < -41, 47, np.where(ZC > 41, 44, 46))
frente = (np.abs(XC) < fachada_x) & (np.abs(XC) > fachada_x - 4) & (np.abs(ZC) > 10.8) & (np.abs(ZC) < 58) & (D > 45.5)
frente |= (np.abs(np.abs(ZC) - 33) < 2) & (np.abs(XC) < 43) & (np.abs(XC) > 28) & (D > 44.5)  # senda del paseo a la segunda fila
trasera = (np.abs(XC) > 85) & (np.abs(XC) < 88) & (np.abs(ZC) > 10.8) & (np.abs(ZC) < 58) & ~((XC < 0) & (ZC > 27))
acera |= frente | trasera
acera |= ((np.abs(np.abs(ZC) - 25.5) < 1.6) | (np.abs(np.abs(ZC) - 40.5) < 1.6)) & (np.abs(XC) > 42) & (np.abs(XC) < 88) & ~calzada & ~((XC < -72) & (ZC > 38))
# Por detrás de la última fila de edificios, un paso que une los tres: así ninguna acera acaba en el césped.
acera |= (np.abs(np.abs(ZC) - 56) < 2.1) & (np.abs(XC) > fachada_x - 4) & (np.abs(XC) < 88) & ~calzada & ~((XC < -72) & (ZC > 38))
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
    (1, -1): [(46, 12, 15, 12, 4, "curva", {"acento": "green"}, "CAFÉ BRILLO"), (46, 27, 15, 12, 5, "cubos", {"acento": "orange"}, "ARMERÍA"),
              (47, 42, 14, 12, 3, "piedra", {"toldo": "red"}, "CINE CALVO"), (71, 12, 14, 12, 8, "ola", {"acento": "light_blue", "azotea": "piscina"}, "HOTEL IVY"),
              (71, 45, 14, 12, 4, "ladrillo", {"azotea": "terraza"}, "TALLER")],
    (1, 1): [(46, 12, 15, 12, 4, "crema", {"toldo": "red", "balcones": True}, "PIZZA CALVA"), (46, 27, 15, 12, 6, "escalones", {"acento": "cyan", "verde": 0.7}, "MUSICALVOS"),
             (44, 42, 16, 12, 4, "cubos", {"acento": "yellow"}, "EL BAZAR"), (71, 12, 14, 12, 8, "oficina", {"unidad": 4, "retranqueos": (6,), "azotea": "terraza"}, "BANCO DE PELO"),
             (71, 27, 14, 12, 6, "curva", {"acento": "orange", "madera": "stripped_spruce_wood[axis=y]"}, "BAR IVY"), (71, 42, 14, 13, 5, "escalones", {"acento": "light_blue"}, "LIBRERÍA")],
    (-1, -1): [(46, 12, 15, 12, 5, "ola", {"acento": "light_blue"}, "PELUQUERÍA (CERRADA)"), (46, 27, 15, 12, 5, "cubos", {"acento": "red", "madera": "stripped_spruce_wood[axis=y]"}, "SUSHI"),
               (47, 42, 14, 12, 3, "crema", {}, "ESCUELA"), (71, 12, 14, 12, 7, "escalones", {"acento": "blue"}, "SALA DE FIESTAS"),
               (71, 27, 14, 12, 12, "ola", {"acento": "cyan", "verde": 0.85}, "CALVOS INC."), (71, 42, 14, 13, 6, "curva", {"acento": "cyan", "azotea": "piscina"}, "SPA")],
    (-1, 1): [(46, 12, 15, 12, 4, "curva", {"acento": "yellow", "madera": "stripped_spruce_wood[axis=y]"}, "CALVOBURGER"), (46, 27, 15, 12, 6, "escalones", {"acento": "orange", "verde": 0.7}, "SASTRERÍA"),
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
LATERALES = [(88, -32, 98, -13), (88, -55, 99, -38), (88, 15, 99, 30), (88, 36, 99, 54), (-100, -31, -88, -14), (-100, -55, -88, -38)]
niveles_lat = []
for x0, z0, x1, z1 in LATERALES:
    n = int(round(float(H[idx((x0 + x1) // 2, (z0 + z1) // 2)])))
    niveles_lat.append(n)
    explanar(x0, z0, x1, z1, n, 3)
calle_c = (calzada | acera) & (np.abs(ZC) > 10.8) & (np.abs(ZC) < 58)
seco_ = camino & ~agua
H = np.where(seco_ & (D > 45.5) & (RAD < 220) & ~lomas, P, H)
# El césped de alrededor se acomoda a las aceras.
solar = np.zeros_like(calle_c)
for xa, za, _, w, d, *_ in SOLARES:
    a, b = idx(xa, za)
    solar[a:a + w, b:b + d] = True
for x0, z0, x1, z1 in LATERALES:
    a, b = idx(x0, z0)
    solar[a:a + x1 - x0 + 1, b:b + z1 - z0 + 1] = True
cerca_c = (distancia(calle_c, 6) < 6) & ~camino & ~agua & ~solar & ~lomas & (D > 45.5)
for _ in range(12):
    H = np.where(cerca_c, (np.roll(H, 1, 0) + np.roll(H, -1, 0) + np.roll(H, 1, 1) + np.roll(H, -1, 1)) / 4, H)
# Playa: la orilla baja hasta quedar a ras del agua, para que se pueda salir a pie por cualquier lado.
d_orilla = distancia(agua, 4)
playa = (d_orilla > 0) & (d_orilla < 4) & (D > 45.5) & ~camino & ~solar
for _, x0, z0, lado, _ in RECINTOS:
    playa &= ~((X >= x0 - 2) & (X <= x0 + lado + 1) & (Z >= z0 - 2) & (Z <= z0 + lado + 1))
H = np.where(playa, np.minimum(H, AGUA - 1 + d_orilla), H)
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
arena = np.where(u < 0.5, I("sand"), np.where(u < 0.68, I("gravel"), I("moss_block")))
W[:, AGUA - Y0, :] = np.where(playa & (d_orilla == 1), arena, W[:, AGUA - Y0, :])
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


def tirada():
    """Antes cada baldosa salía a suertes. Ahora siguen un dibujo, pero la tirada se conserva: así no se mueve nada de lo que se dibuja después."""
    pz.mezcla(rng, ACERA)


def acera(x, z):
    """Acera: losas claras de tres bloques con su junta."""
    tirada()
    return "polished_andesite" if x % 4 == 0 or z % 4 == 0 else "smooth_stone"


def calle_tiendas(c, z):
    """Las dos calles de tiendas, a pie: c, distancia al eje. Eje blanco entre losas claras, bordes oscuros y paso liso donde se cruza con otro camino."""
    f = abs(z + 0.5)
    if 9 < f < 11:
        return "smooth_quartz"  # la franja blanca de la orilla sigue de lado a lado
    if c < 1:
        return "smooth_quartz"
    if c > 2 and abs(f - 25.5) > 1.6 and abs(f - 40.5) > 1.6:
        return "polished_deepslate"
    return "polished_andesite" if z % 4 == 0 else "smooth_stone"


def damero(x, z):
    """Paseo principal: a cuadros de dos por dos."""
    tirada()
    return "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite"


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
            vz = int(abs(ZC[a, b]))
            de_puente = 11 <= vz <= 14 and abs(XC[a, b]) > vz  # de cada puente del este y del oeste sale una franja blanca hasta el radio que lleva al centro
            if d > 28.8 or 9.6 < d <= 10.8:
                m = "polished_deepslate"
            elif 27.4 < d <= 28.8 or 10.8 < d <= 11.8:
                m = "smooth_quartz"
            elif d <= 9.6:
                m = "polished_diorite" if (x + z) % 2 else "polished_andesite"
            elif 18.6 < d <= 19.6:
                m = "light_blue_concrete"
            elif radio < 0.9 or de_puente and vz in (12, 13):
                m = "smooth_quartz"
            elif radio < 1.9 or de_puente:
                m = "polished_deepslate"
            else:
                m = "stone_bricks" if x % 4 == 0 or z % 4 == 0 else "polished_andesite" if (x // 4 + z // 4) % 2 else "smooth_stone"
            L.pon(x, P, z, m)
            ocupado[a, b] = True
        elif paseo[a, b]:
            m = "polished_deepslate" if d < 37.6 or d > 43.4 else "stone_bricks" if 38.6 > d or d > 42.4 else "bricks" if (x + z) % 2 else "granite"
            if 38.6 <= d <= 42.4:
                m = damero(x, z)
            for y in range(P - 2, P + 1):
                L.pon(x, y, z, m if y == P else "stone")
            for y in range(P + 1, P + 6):
                L.pon(x, y, z, "air")
            SUELO[a, b], mojado[a, b], ocupado[a, b] = P, False, True
        elif camino[a, b] and not mojado[a, b] and not (lomas[a, b] and av_ns[a, b]):
            h, y = H[a, b], int(SUELO[a, b])
            if calzada[a, b]:
                m = calle_tiendas(abs(abs(XC[a, b]) - 66), z)
                media_b = f"{m}_slab[type=bottom]" if "froglight" not in m else "smooth_quartz_slab[type=bottom]"
            elif rejilla[a, b]:
                centro = min(abs((XC[a, b] - 20) % 40 - 40 * round(((XC[a, b] - 20) % 40) / 40)), abs((ZC[a, b] - 20) % 40 - 40 * round(((ZC[a, b] - 20) % 40) / 40)))
                m = "gray_concrete" if centro < 1.2 else pz.mezcla(rng, [("smooth_stone", 5), ("polished_andesite", 2)])
                if centro < 0.6 and (x + z) % 5 == 0:
                    m = "light_gray_concrete"
                media_b = "smooth_stone_slab[type=bottom]"
            elif ribera[a, b]:
                # Junto al agua, los árboles y las mesas; junto a las fachadas, una franja blanca entre dos claras que lleva a la plaza.
                f_r = int(abs(z + 0.5))
                m = "polished_deepslate" if d_agua[a, b] == 1 or f_r == 7 else "smooth_quartz" if f_r in (9, 10) else acera(x, z)
                if f_r in (8, 11) and m == "polished_andesite":
                    m = "smooth_stone"
                if f_r in (8, 11) and x % 8 == 4:
                    m = "ochre_froglight"
                media_b = "smooth_stone_slab[type=bottom]"
            elif muelle[a, b]:
                m = "polished_deepslate" if d_agua[a, b] == 1 else acera(x, z)
                media_b = f"{m}_slab[type=bottom]"
            else:
                m = acera(x, z)
                media_b = f"{m}_slab[type=bottom]"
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

azar_desde(51586)
# --- Avenida, puente del lago y túneles bajo las lomas ----------------------------------------------------------
for z in range(-140, 143):
    if abs(z) < 44:
        continue
    for x in range(-6, 6):
        a, b = idx(x, z)
        ax = abs(x + 0.5)
        y0 = P
        cubierto = max(int(SUELO[idx(xx, z)]) for xx in (-9, 8)) > P + 9
        if ax < 5:
            sobre = mojado[a, b]
            m = "polished_deepslate" if ax > 4 else damero(x, z)
            if z % 8 == 0 and 1 < ax < 4:
                m = "ochre_froglight[axis=y]" if 2 < ax < 3 else "polished_deepslate"
            elif ax < 1:
                m = "smooth_quartz"
            elif 3 < ax < 4:
                m = "stone_bricks"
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


for z, cara in ((-60, 1),):  # las portadas del túnel del sur están en tunel.py
    boca(z, cara)
boca(-125, -1)


# --- Puentes de la plaza ---------------------------------------------------------------------------------
PUENTES = [-90, 90]
for n_p, g in enumerate(PUENTES):
    a0 = math.radians(g)
    ux, uz = math.cos(a0), math.sin(a0)
    for x in range(-42, 42):
        for z in range(-42, 42):
            t, v = (x + 0.5) * ux + (z + 0.5) * uz, -(x + 0.5) * uz + (z + 0.5) * ux
            if not 29 < t < 38 or abs(v) > 3.5:
                continue
            y = P
            if abs(v) <= 2.6:
                L.pon(x, y, z, "polished_andesite" if (x + z) % 2 else "smooth_stone")
                L.pon(x, y - 1, z, "stone_bricks")
            else:
                for yy in range(y - 1, y + 1):
                    L.pon(x, yy, z, "stone_bricks")
                L.pon(x, y + 1, z, "stone_brick_wall")
                if not 30.6 < t < 36.4 and (abs(t - 30) < 0.6 or abs(t - 37) < 0.6):
                    L.pon(x, y + 2, z, "stone_brick_wall")
                    L.pon(x, y + 3, z, "lantern[hanging=false]")
# Los del este y el oeste van rectos, de la acera del río a la plaza.
for x in range(-38, 38):
    for z in (*range(-16, -8), *range(8, 16)):
        u, v = abs(x + 0.5), abs(z + 0.5)
        if not 26 < u < 37 or D[idx(x, z)] < 28.8 and v in (8.5, 15.5):
            continue
        y = P
        if 9 < v < 15:
            L.pon(x, y, z, "polished_andesite" if (x + z) % 2 else "smooth_stone")
            L.pon(x, y - 1, z, "stone_bricks")
        elif D[idx(x, z)] < 37:
            for yy in range(y - 1, y + 1):
                L.pon(x, yy, z, "stone_bricks")
            L.pon(x, y + 1, z, "stone_brick_wall")
            if math.hypot(u + 1, v) >= 37 or u == 26.5 or math.hypot(u - 1, v) < 28.8 and v < 9:
                L.pon(x, y + 2, z, "stone_brick_wall")
                L.pon(x, y + 3, z, "lantern[hanging=false]")


def en_puente(x, z, margen=3.6):
    if abs(abs(z) - 12) < margen + 0.4 and 26 < abs(x) < 38:
        return True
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
        if 36.5 <= d < 37.5:
            L.si_libre(x, P + 1, z, pz.mezcla(rng, [("azalea_leaves", 4), ("flowering_azalea_leaves", 1)]))

azar_desde(56898)
# --- Salidas del agua -----------------------------------------------------------------------------------
# El foso y el río del centro tienen muros: cada pocos metros hay una escala con luz.
def escala(x, z, dx, dz, borde):
    """Escala de mano en la celda de agua (x, z), pegada al muro que tiene hacia (dx, dz)."""
    mira = md.OPUESTO[md.LADOS[dx, dz]]
    for y in range(AGUA - 1, borde + 1):
        L.pon(x, y, z, f"ladder[facing={mira},waterlogged={'true' if y <= AGUA else 'false'}]")
    L.pon(x + dx, borde, z + dz, "sea_lantern")
    for y in (borde + 1, borde + 2):
        L.pon(x + dx, y, z + dz, "air")


for g in range(6, 360, 12):
    ca, sa = math.cos(math.radians(g)), math.sin(math.radians(g))
    for hacia in (-1, 1):
        x, z = next((math.floor(q * ca), math.floor(q * sa)) for q in np.arange(33.5, 33.5 + 6 * hacia, 0.25 * hacia)
                    if mojado[idx(math.floor(q * ca), math.floor(q * sa))] and not mojado[idx(math.floor((q + hacia) * ca), math.floor((q + hacia) * sa))])
        if en_puente(x + 0.5, z + 0.5, 5):
            continue
        ejes = [(int(math.copysign(1, ca)) * hacia, 0), (0, int(math.copysign(1, sa)) * hacia)]
        for dx, dz in ejes if abs(ca) > abs(sa) else ejes[::-1]:
            if seco(x + dx, z + dz):
                escala(x, z, dx, dz, P)
                break
for lado in (-1, 1):
    for orilla in (-1, 1):
        for t in (46, 57, 74, 87, 99):
            x = t if lado > 0 else -t - 1
            z = next(z for z in range(0, 40 * orilla, orilla) if not mojado[idx(x, z + orilla)])
            escala(x, z, 0, orilla, P)
for i in range(24):
    g = math.radians((i + 0.5) * 15)
    x, z = math.floor(43 * math.cos(g)), math.floor(43 * math.sin(g))
    if abs(z) > 6 and abs(x) > 6 and not (abs(x) > 34 and 12 < abs(z) < 24):  # ahí están las puertas de los edificios
        md.farola(L, x, P + 1, z)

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
for x, z, g in ((6, 24, 3), (-7, 24, 1)):
    f = {1: "west", 3: "east"}[g]
    for t in range(3):
        L.pon(x, P + 1, z + t, f"spruce_stairs[facing={f},half=bottom,shape=straight]")
for x, z in ((-6, -25), (5, -25), (-14, 16), (13, 16), (-25, -5), (25, -5)):
    md.farola(L, x, P + 1, z)
# Los dos camiones de comida, fuera del canal, en las esquinas de césped; dentro quedan los puestos y una mesa detrás de cada uno.
for x, z, c in ((-21, 18, "blue"), (20, 18, "red"), (-39, 22, "blue"), (-34, 28, "blue"), (39, 22, "red"), (34, 28, "red")):
    md.sombrilla(L, x, P + 1, z, c)
md.furgoneta(L, -42, P + 1, 25, "blue", -1)
md.furgoneta(L, 36, P + 1, 25, "red", -1)


def obra(x, y, z, material):
    """Bloque que no se ve, debajo de una escultura: con él no se atraviesa y se puede tocar. Quien no tiene los gráficos ve ahí ese material (ver Estatua.java)."""
    L.pon(x, y, z, f"calvoscraft:obra[material={material}]")


def glorieta(cx, cz):
    """La glorieta de Ivy. Lo que se ve es una escultura (herramientas/glorieta.py); aquí van lo que choca, la luz, el suelo y el jardín."""
    for x in range(-7, 8):
        for z in range(-7, 8):
            q = math.hypot(x, z)
            if q <= 7:
                # Debajo del mosaico.
                L.pon(cx + x, P, cz + z, "smooth_quartz" if q > 6.4 else "blue_concrete" if q > 5.4 else "polished_diorite")
    columnas = [(5, 0), (-5, 0), (0, 5), (0, -5), (4, 4), (4, -4), (-4, 4), (-4, -4)]
    for x, z in columnas:
        for y in range(1, 6):
            obra(cx + x, P + y, cz + z, "oro" if y == 5 else "marmol")
    # Dinteles, friso, cúpula y remate: a cada altura, un anillo.
    for y, r, medio, material in ((6, 5.3, 0.55, "marmol"), (7, 5.4, 0.6, "azul"), (8, 5.1, 0.6, "cristal"), (9, 4.6, 0.6, "cristal"), (10, 3.2, 0.95, "cristal"), (11, 0.8, 1.3, "marmol"), (12, 0, 0.6, "azul")):
        for x in range(-6, 7):
            for z in range(-6, 7):
                if abs(math.hypot(x, z) - r) <= medio:
                    obra(cx + x, P + y, cz + z, material)
    for x, z in ((0, 0), (3, 0), (-3, 0), (0, 3), (0, -3)):
        L.pon(cx + x, P + 7, cz + z, "light[level=14]")
    # Alrededor, un solo tipo de losa hasta los caminos, y detrás, dos rincones de jardín a ras de suelo. No tapan las líneas blancas, que son por donde se anda.
    losas = ("smooth_stone", "polished_andesite", "stone_bricks", "andesite", "stone", "cracked_stone_bricks", "mossy_stone_bricks")
    for x in range(-8, 10):
        for z in range(-6, 7):
            if math.hypot(x, z) > 6.6 and L.ver(cx + x, P, cz + z) in losas and L.libre(cx + x, P + 1, cz + z):
                L.pon(cx + x, P, cz + z, "polished_andesite")
    flores = {(6, -5): "allium", (7, -5): "flowering_azalea", (7, -4): "flowering_azalea", (7, -3): "azure_bluet", (8, -3): "flowering_azalea", (8, -2): "allium",
              (8, 2): "allium", (7, 3): "azure_bluet", (8, 3): "flowering_azalea", (9, 3): "allium"}
    for (x, z), flor in flores.items():
        L.pon(cx + x, P, cz + z, "moss_block")
        L.pon(cx + x, P + 1, cz + z, flor)


glorieta(17, -6)
meta["ivy"] = {"x": 17.5, "y": P + 1, "z": -5.5, "giro": 45}


def calvomatica(cx, cz):
    """La máquina de premios, que mira al este. Lo que se ve es una escultura (herramientas/calvomatica.py); aquí van lo que choca y se toca, la luz y las losas del suelo."""
    dentro = lambda x, z, r: (abs(x) / r) ** 3 + (abs(z) / r) ** 3 <= 1
    for x in range(-7, 8):
        for z in range(-7, 8):
            if dentro(x, z, 7.2):
                L.pon(cx + x, P, cz + z, "polished_deepslate" if not dentro(x, z, 6.2) else "polished_diorite")
    # Radio de la escultura a cada altura, desde el suelo.
    radios = [(5.5, "marmol"), (4.4, "azul"), (4.1, "azul"), (3.8, "azul"), (3.6, "azul"), (3.7, "azul"), (4.3, "oro"), (3.8, "azul"),
              (3.5, "cristal"), (3.9, "cristal"), (4.1, "cristal"), (4.1, "cristal"), (3.8, "cristal"), (3.3, "cristal"), (2.3, "oro"), (1.7, "azul"), (1.7, "oro")]
    capsulas = ("rojo", "oro", "luz", "marmol", "azul")
    for y, (r, material) in enumerate(radios):
        for x in range(-6, 7):
            for z in range(-6, 7):
                q = math.hypot(x, z)
                # Por delante salen la boca, la bandeja y la chapa de la manivela.
                frente = 1 <= y <= 5 and abs(z) <= 1 and 0 < x <= (5 if y == 1 else 4)
                if q > r and not frente:
                    continue
                if material == "cristal" and q <= r - 1.1:
                    if y <= 11:
                        obra(cx + x, P + 1 + y, cz + z, capsulas[(x * 3 + z * 5 + y * 2) % 5])
                    else:
                        L.pon(cx + x, P + 1 + y, cz + z, "light[level=15]")
                else:
                    obra(cx + x, P + 1 + y, cz + z, "oro" if frente and q > r else material)
    a, b = idx(cx, cz)
    ocupado[a - 8:a + 9, b - 8:b + 9] = True
    meta["calvomatica"] = {"x": cx + 4.5, "y": P + 3.3, "z": cz + 0.5}


calvomatica(-19, -5)
# La máquina anterior, de bloques, gastaba 553 números del azar en sus cápsulas. Se gastan aquí para que las plantas que se dibujan después no cambien.
rng.getrandbits(32 * 553)


def mercado(x0, z0):
    """Puesto de Candela, mirando al este: (x0, z0) es la esquina del mostrador más cercana a la Calvomática. Mide 5 de ancho y 4 de fondo."""
    M = md.Marco(L, x0, P, z0, 1)  # x a lo largo del mostrador, z hacia dentro
    for i in range(5):
        for k in range(4):
            M.pon(i, 0, k, "stripped_oak_wood[axis=x]" if k == 0 else "birch_planks")
        # Mostrador blanco con encimera de madera, y toldo a rayas que baja hacia el cliente.
        M.pon(i, 1, 0, "white_concrete" if i % 2 else "stripped_oak_wood[axis=y]")
        c = "white" if i % 2 else "green"
        for k, h, medio in ((-1, 3, "bottom"), (0, 3, "top"), (1, 4, "bottom"), (2, 4, "top"), (3, 4, "top")):
            M.pon(i, h, k, f"{c}_wool_slab[type={medio}]")
        M.pon(i, 4, 0, "gray_concrete")  # fondo del rótulo
        for h in (1, 2, 3):
            M.pon(i, h, 3, "stripped_oak_wood[axis=y]" if i in (0, 4) else "white_concrete" if h == 3 else "barrel[facing=north]")
    for i in (0, 4):
        M.pon(i, 2, 0, "oak_fence")
        M.pon(i, 5, 0, "lantern[hanging=false]")
    # Género: a los lados y al fondo, para que a la vendedora se la vea de frente y en diagonal.
    for i, k, h, b in ((0, 1, 1, "polydecorations:cardboard_box[facing=north]"), (0, 1, 2, "melon"), (0, 2, 1, "hay_block[axis=y]"), (0, 2, 2, "pumpkin"),
                       (4, 1, 1, "polydecorations:cardboard_box[facing=north]"), (4, 1, 2, "polydecorations:basket[facing=north]"), (4, 2, 1, "hay_block[axis=x]"), (4, 2, 2, "melon"),
                       (1, 0, 2, "polydecorations:basket[facing=north]"), (3, 0, 2, "cake[bites=0]"), (2, 3, 2, "hay_block[axis=x]"),
                       (-1, 0, 1, "barrel[facing=up]"), (-1, 0, 2, "melon"), (-1, 1, 1, "pumpkin"), (5, 0, 1, "polydecorations:cardboard_box[facing=north]"), (5, 1, 1, "hay_block[axis=y]"),
                       (5, 1, 2, "polydecorations:basket[facing=north]"), (2, 2, 3, "light[level=15]")):
        M.pon(i, h, k, b)
    punto = lambda i, k: {"x": x0 - k + 0.5, "y": P + 1, "z": z0 + i + 0.5}
    meta["mercado"] = {**punto(2, 1), "giro": -90, "llegada": {**punto(2, -2), "giro": 90}}
    meta["neones"].append({"t": "MERCADO", "x": x0 + 1.06, "y": P + 4.13, "z": z0 + 2.5, "giro": -90, "e": 3.0,
                          "m": {"n": "rotulo/mercado_puesto", "x": x0 + 1.1, "y": P + 4.55, "z": z0 + 2.5, "ancho": 5}})
    ocupado[idx(x0 - 4, z0 - 2)[0]:idx(x0 + 5, 0)[0], idx(0, z0 - 2)[1]:idx(0, z0 + 7)[1]] = True


mercado(-11, 3)
exec((Path(__file__).parent / "puestos.py").read_text())


def portal(cx, cz, tipo):
    """Pórtico de 13 de ancho mirando al sur con un aro que se cruza sin saltar; el velo de luz y el nombre los pone el servidor."""
    casa = tipo == "parcela"
    pilar, aro, borde, luz = ("quartz_pillar[axis=y]", "smooth_quartz", "light_blue_concrete", "sea_lantern") if casa else ("stripped_oak_wood[axis=y]", "moss_block", "mossy_stone_bricks", "shroomlight")
    remate = "smooth_quartz" if casa else "dark_oak"
    hojas = [("azalea_leaves", 3), ("flowering_azalea_leaves", 3), ("cherry_leaves", 2)] if casa else [("oak_leaves", 4), ("azalea_leaves", 3), ("jungle_leaves", 2), ("flowering_azalea_leaves", 1)]
    # Alfombra de piedra clara con luces a ras de suelo.
    for x in range(-7, 8):
        for z in range(-2, 6):
            q = (abs(x) / 7.4) ** 2 + (abs(z - 1) / 4.6) ** 2
            if q <= 1:
                L.pon(cx + x, P, cz + z, luz if abs(x) == 3 and z in (1, 4) else borde if abs(x) == 3 and z > 0 else "smooth_quartz" if abs(x) < 3 else "polished_deepslate" if q > 0.72 else "polished_andesite")
    for x in range(-6, 7):
        for y in range(1, 10):
            q = math.hypot(x, y - 4)  # el aro se hunde en el suelo
            if q <= 3.6:
                continue
            if q <= 4.6:
                enlucido = luz if min(abs(q_ - y) for q_ in (4, 8)) == 0 and abs(x) in (0, 4) or abs(x) == 3 and y == 7 else aro
                for z in (-1, 0, 1):
                    L.pon(cx + x, P + y, cz + z, enlucido if z == 0 or enlucido == aro else borde)
            elif q <= 5.5:
                for z in (-1, 0):
                    L.pon(cx + x, P + y, cz + z, borde)
            elif abs(x) < 6:
                for z in (-1, 0):  # el verde rellena las esquinas entre el aro y el marco
                    L.pon(cx + x, P + y, cz + z, pz.mezcla(rng, hojas) + "[persistent=true]")
    for x in (-6, 6):
        for z in (-1, 0):
            for y in range(1, 10):
                L.pon(cx + x, P + y, cz + z, "polished_deepslate" if y == 1 else pilar)
        L.pon(cx + x, P + 9, cz + 1, f"{'smooth_quartz' if casa else 'dark_oak'}_slab[type=top]")
        L.pon(cx + x, P + 8, cz + 1, "iron_chain[axis=y]")
        L.pon(cx + x, P + 7, cz + 1, "lantern[hanging=true]")
        # Jardinera con flores al pie de cada pilar.
        for i in (0, -1 if x > 0 else 1):
            L.pon(cx + x + i, P + 1, cz + 1, "moss_block")
            L.pon(cx + x + i, P + 2, cz + 1, "flowering_azalea" if casa else "fern")
        L.si_libre(cx + x, P + 1, cz + 2, "flowering_azalea_leaves[persistent=true]")
    # Dintel oscuro: sobre él se lee el nombre a cualquier hora.
    for x in range(-6, 7):
        for z in (-1, 0):
            for y in (10, 11):
                L.pon(cx + x, P + y, cz + z, "gray_concrete")
        L.pon(cx + x, P + 12, cz, f"{remate}_slab[type=bottom]")
        L.pon(cx + x, P + 12, cz - 1, pz.mezcla(rng, hojas) + "[persistent=true]" if x % 3 else luz)
    if not casa:
        for x in (-5, -4, 4, 5):
            for y in range(rng.randint(6, 8), 10):
                L.si_libre(cx + x, P + y, cz + 1, "cave_vines_plant[berries=true]" if y > 6 else "cave_vines[age=25,berries=true]")
    meta[f"portal_{tipo}"] = {"x": cx + 0.5, "y": P + 1, "z": cz + 0.5}


# Uno a cada lado del puente norte, los dos a la vista nada más aparecer.
portal(-14, -21, "parcela")
portal(14, -21, "salvaje")


def tapa_portal(x, z):
    """Si algo alto en (x, z) taparía alguno de los portales a quien acaba de aparecer."""
    t = (15 - z) / 36
    return 0 < t < 1.1 and any(c * t - 9 * t - 2.5 < x < c * t + 9 * t + 2.5 for c in (-14, 14))


def tapa_mercado(x, z):
    """Lo mismo con los puestos, y además deja libre el sitio de los clientes."""
    for m in (meta["mercado"], {"x": 11.5, "z": 5.5}, meta["inmobiliaria"], meta["paqueteria"]):
        t = min(1, max(0, ((x - 0) * m["x"] + (z - 15) * (m["z"] - 15)) / (m["x"] ** 2 + (m["z"] - 15) ** 2)))
        if math.hypot(x - t * m["x"], z - 15 - t * (m["z"] - 15)) < 5:
            return True
    return False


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
ACENTOS = {"CINE CALVO": "red", "TALLER": "gray", "PIZZA CALVA": "red", "BANCO DE PELO": "yellow", "ESCUELA": "blue", "SASTRERÍA": "pink", "EL BAZAR": "purple", "ARMERÍA": "red"}


def puertas(M, ancho, texto, atras, acento, rotulo=True):
    """Abre una entrada con su marquesina y apunta dónde queda, para el rótulo, el despeje de la calle y el comprobador."""
    oficio = oficios.COMERCIOS.get(texto)
    c0, c1 = md.portal_edificio(M, ancho, acento, rotulo, oficio and oficio["fachada"], *fachadas.MARCOS.get(texto, ()))
    (x0, y, z0), (x1, _, z1), (xf, _, zf) = M.abs(c0, 1, 0), M.abs(c1, 1, 0), M.abs(c0, 1, -1)
    meta["entradas"].append({"n": texto + (" (detrás)" if atras else ""), "x": min(x0, x1), "y": y, "z": min(z0, z1), "dx": xf - x0, "dz": zf - z0, "ancho": c1 - c0 + 1,
                             "libre": 4 if atras or not rotulo else 5})
    if rotulo:
        # El rótulo va delante de la marquesina, sobre un fondo oscuro que lo hace legible de día y de noche.
        e = min(3.1, (ancho - 2.8) / (0.165 * len(texto)))
        meta["neones"].append({"t": texto, "x": round((x0 + x1 + 1) / 2 + (xf - x0) * 1.56, 2), "y": round(y + 3.5 - 0.125 * e, 2), "z": round((z0 + z1 + 1) / 2 + (zf - z0) * 1.56, 2),
                               "giro": {(-1, 0): 90, (1, 0): -90, (0, 1): 0, (0, -1): 180}[xf - x0, zf - z0], "e": round(e, 2)})
        q, dx, dz = meta["neones"][-1], xf - x0, zf - z0
        largo = {11: 11, 16: 14}.get(ancho - 2, 10)
        q["m"] = {"n": f"rotulo/{oficio['id']}", "x": round((x0 + x1 + 1) / 2 + dx * 1.62, 2), "y": y + 5.2, "z": round((z0 + z1 + 1) / 2 + dz * 1.62, 2), "ancho": largo}
        if "gira" in oficio:  # la derecha de quien mira el rótulo es (dz, -dx)
            cual, a, h, e = oficio["gira"]
            fuera = 0.85 if cual == "bola" else 0.7
            meta["figuras"].append({"m": "arma/pizza" if cual == "pizza" else f"rotulo/gira_{cual}", "x": round(q["m"]["x"] + dz * a + dx * fuera, 2), "y": round(y + 5.2 + h, 2), "z": round(q["m"]["z"] - dx * a + dz * fuera, 2),
                                    "giro": q["giro"] + 180 * (cual == "pizza"), "e": e if cual == "pizza" else round(e / 3, 3), "modo": {"pizza": "rueda", "moneda": "vaiven"}.get(cual, "giro"), "vista": 1})


for xa, za, n, w, d, pisos, estilo, op, rotulo_t, (sx, sz) in SOLARES:
    for x in range(xa, xa + w):
        for z in range(za, za + d):
            L.pon(x, n, z, "polished_andesite")  # también las esquinas que quedan bajo los voladizos
            for y in range(n + 1, n + 5):
                L.pon(x, y, z, "air")
    suyo = fachadas.azar(rng, rotulo_t)
    if rotulo_t in fachadas.OBRAS:
        alto = fachadas.construir(L, rotulo_t, xa, za, w, d, n, pisos, sx, suyo)
    elif estilo in md.ESTILOS:
        alto = md.edificio(L, xa, za, w, d, n, pisos, estilo, rng, cara=sx, **op)
    else:
        alto = md.diseno(L, xa, za, w, d, n, pisos, estilo, rng, cara=sx, **op)
    reservar(xa - 1, za - 1, xa + w, za + d)
    meta["edificios"].append({"n": rotulo_t, "x0": xa, "z0": za, "x1": xa + w - 1, "z1": za + d - 1, "y0": n, "y1": alto})
    for atras in (False, True):
        puertas(md.en_marco(L, xa, za, w, d, n, sx, atras), d, rotulo_t, atras, ACENTOS.get(rotulo_t, op.get("acento", "light_blue")))
    interiores.amueblar(md.en_marco(L, xa, za, w, d, 0, sx), rotulo_t, d, w, n, pisos, suyo, meta["neones"])
suyo = fachadas.azar(rng, "TORRE CALVA")
alto = fachadas.torre(L, xt, zt, nt, suyo)
reservar(xt - 1, zt - 1, xt + 18, zt + 18)
meta["edificios"].append({"n": "TORRE CALVA", "x0": xt, "z0": zt, "x1": xt + 17, "z1": zt + 17, "y0": nt, "y1": alto})
for atras in (False, True):
    puertas(md.en_marco(L, xt, zt, 18, 18, nt, 1, atras), 18, "TORRE CALVA", atras, "light_blue")
interiores.amueblar(md.en_marco(L, xt, zt, 18, 18, 0, 1), "TORRE CALVA", 18, 18, nt, 1, suyo, meta["neones"], {(i, k) for i in range(6, 12) for k in range(6, 12)})
meta["estantes"] += interiores.ESTANTES
meta["vitrinas"] = interiores.PIEZAS
meta["figuras"] += interiores.FIGURAS
meta["ambiente"] = interiores.AMBIENTE
L.pon(xt + 6, alto + 1, zt + 5, "lectern[facing=south,has_book=true]")  # en el mirador
meta["servicios"] = interiores.SERVICIOS + [{"x": xt + 6, "y": alto + 1, "z": zt + 5, "clave": "descubrir"}]
meta |= interiores.TIENDAS
eje = md.noria_base(L, NORIA[0], nn + 1, NORIA[1], NORIA[2])
meta["norias"].append({"x": eje[0], "y": eje[1], "z": eje[2], "r": NORIA[2]})
reservar(NORIA[0] - 14, NORIA[1] - 6, NORIA[0] + 14, NORIA[1] + 6)
# Las patas y los pórticos son un modelo y no ocupan bloques: se guarda cómo queda su sitio para retirar después lo que los atraviese.
def sitio_noria():
    (a, b), (c, d) = idx(NORIA[0] - 14, NORIA[1] - 11), idx(NORIA[0] + 15, NORIA[1] + 8)
    return W[a:c, :, b:d]


noria_sola = sitio_noria().copy()

# Laterales: cancha, parque infantil y chalés con piscina.
(xc1, zc1, xc2, zc2), n = LATERALES[0], niveles_lat[0]
md.cancha(L, xc1, zc1, n)
reservar(xc1 - 1, zc1 - 1, xc2 + 1, zc2 + 1)
(xc1, zc1, xc2, zc2), n = LATERALES[2], niveles_lat[2]
md.parque_infantil(L, (xc1 + xc2) // 2, (zc1 + zc2) // 2, n, rng)
reservar(xc1 - 1, zc1 - 1, xc2 + 1, zc2 + 1)
for q_ in (1, 3, 4, 5):
    (xc1, zc1, xc2, zc2), n = LATERALES[q_], niveles_lat[q_]
    sx = 1 if xc1 > 0 else -1
    for x in range(xc1 + 1, xc1 + 11):
        for z in range(zc1, zc1 + 13):
            L.pon(x, n, z, "polished_andesite" if z < zc1 + 9 else "smooth_stone")
    nombre = f"CHALÉ {len(meta['edificios']) - len(SOLARES)}"
    suyo = fachadas.azar(rng, nombre)
    alto = fachadas.chale(L, len(meta["edificios"]) - len(SOLARES) - 1, xc1 + 1, zc1, n, suyo)
    meta["edificios"].append({"n": nombre, "x0": xc1 + 1, "z0": zc1, "x1": xc1 + 10, "z1": zc1 + 8, "y0": n, "y1": alto})
    puertas(md.Marco(L, xc1 + 10, n, zc1 + 8, 2), 10, nombre, False, "light_blue", rotulo=False)  # la puerta da a la piscina
    interiores.amueblar(md.Marco(L, xc1 + 10, 0, zc1 + 8, 2), nombre, 10, 9, n, 2, suyo, meta["neones"])
    for x in range(xc1 + 2, xc1 + 10):
        for z in range(zc1 + 13, zc2):
            orilla = x in (xc1 + 2, xc1 + 9) or z in (zc1 + 13, zc2 - 1)
            L.pon(x, n, z, "smooth_quartz" if orilla else "water")
            if not orilla:
                L.pon(x, n - 1, z, "light_blue_concrete")
                L.pon(x, n - 2, z, "sea_lantern")
    reservar(xc1, zc1, xc2, zc2)

# Delante de cada puerta no se pone nada: ni árboles, ni setos, ni farolas.
despejo = np.zeros_like(mojado)
for e in meta["entradas"]:
    for k in range(1, 8):
        for t in range(-2, e["ancho"] + 2):
            despejo[idx(e["x"] + e["dx"] * k + (t if e["dz"] else 0), e["z"] + e["dz"] * k + (t if e["dx"] else 0))] = True

# Las dos calles de tiendas acaban en un rincón con sombra: seto, dos bancos y un árbol en el eje.
for sx in (-1, 1):
    for sz in (-1, 1):
        en_r = lambda i, k: (sx * 66 + i, 58 + k if sz > 0 else -59 - k)
        for i in range(-5, 5):
            for k in range(0, 5):
                x, z = en_r(i, k)
                y0 = s(x, z)
                for y in range(min(y0, P) - 1, P):
                    L.pon(x, y, z, "dirt")
                for y in range(P + 1, max(y0, P) + 5):
                    L.pon(x, y, z, "air")
                orilla_r = k == 0 or i in (-5, 4)
                L.pon(x, P, z, "polished_deepslate" if orilla_r and (k > 0 or i in (-5, 4)) else "smooth_stone" if k == 0 else "grass_block")
                SUELO[idx(x, z)], ocupado[idx(x, z)] = P, True
                if k == 4 or i in (-5, 4) and k:
                    L.pon(x, P + 1, z, pz.mezcla(rng, [("azalea_leaves", 4), ("flowering_azalea_leaves", 3), ("oak_leaves", 3)]) + "[persistent=true]")
                elif k:
                    L.pon(x, P + 1, z, rng.choice(["oxeye_daisy", "cornflower", "allium", "short_grass", "white_tulip"]))
        for i in (-4, -3, 2, 3):
            x, z = en_r(i, 0)
            L.pon(x, P + 1, z, f"spruce_stairs[facing={'south' if sz > 0 else 'north'},half=bottom,shape=straight]")
        x, z = en_r(-1, 2)
        pz.arbol(L, x, P + 1, z, "cerezo" if sx * sz > 0 else "florido", 7, 2.8, rng)

for g in ((-46, 140, -30, 9, ["light_blue", "white"]), (122, 128, -52, 7, ["red", "white"])):
    pz.globo(L, *g, rng)
pz.barca(L, 14, AGUA + 1, 60, 1)
pz.barca(L, -13, AGUA + 1, 63, 3, "white")
pz.barca(L, 176, AGUA + 1, 3, 0)
pz.barca(L, -177, AGUA + 1, -4, 2, "white")


# Puentes de las calles sobre el río.
en_puentes = np.zeros_like(mojado)


def puente_rio(xc, media_a):
    """Paso llano, a la altura de los paseos. El pretil solo va sobre el agua: en la orilla se cruza de un paseo a otro."""
    z0 = float(zrio[idx(xc, 0)])
    for x in range(math.floor(xc - media_a), math.ceil(xc + media_a)):
        for z in range(int(z0) - 12, int(z0) + 13):
            t = (z + 0.5 - z0) / 12
            if abs(t) > 1:
                continue
            a, b = idx(x, z)
            if abs(xc) < 100 and abs(z + 0.5) > 8:
                continue
            y = P
            canto = abs(x + 0.5 - xc) > media_a - 1
            L.pon(x, y, z, "stone_bricks" if canto else "smooth_stone")
            L.pon(x, y - 1, z, "stone_bricks")
            for yy in range(y + 1, y + 4):
                L.pon(x, yy, z, "air")
            if canto and (agua[a, b] or d_agua[a, b] <= (1 if abs(xc) < 100 else 2)):
                L.pon(x, y + 1, z, "stone_brick_wall")
            SUELO[a, b], ocupado[a, b], mojado[a, b], en_puentes[a, b] = P, True, False, True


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
azar_desde(142379)
exec((Path(__file__).parent / "barrios.py").read_text())

exec((Path(__file__).parent / "luces.py").read_text())

# --- Barrio norte y paseos entre parcelas: se dibujan encima de la ciudad ya terminada ------------------------------
for parte in ("norte.py", "paseos.py", "rincones.py", "parques.py", "hitos.py", "ladera.py", "tunel.py", "tunel_norte.py", "nivelar.py", "umbrales.py", "salidas.py", "puentes.py", "arboledas.py", "sur.py", "artes.py", "casita.py", "remate_sur.py", "casino.py", "alrededores.py", "postes.py", "sueltos.py"):
    exec((Path(__file__).parent / parte).read_text())

# --- Metadatos y salida -----------------------------------------------------------------------------------
meta["spawn"] = {"x": 0, "y": P + 1, "z": 15}
meta["neones"] += rotulos_puestos  # al final: los de Bedrock van numerados por orden
meta["parcelas"] = [{"id": n + 1, "t": t, "x": x0, "z": z0, "y": nivel[g], "l": lado} for n, (t, x0, z0, lado, g) in enumerate(RECINTOS)]
# La entrada de cada parcela: el baúl morado junto al camino y, por encima, la pérgola con la placa (Entradas.java). Delante no crece nada.
for _, x0, z0, lado, g in RECINTOS:
    x, y, z = x0 + lado // 2, nivel[g] + 1, z0 + lado
    L.pon(x + 1, y, z, "calvoscraft:baul_morado")
    for i in (-1, 0, 1):
        if L.ver(x + i, y, z + 1).split("[")[0] in (*pz.FLORES, "short_grass", "tall_grass", "fern", "large_fern"):
            L.pon(x + i, y, z + 1, "air")
            L.pon(x + i, y + 1, z + 1, "air")
    piezas = [(-1, 3, "letras"), (0, 3, "pergola")] + [(i, 3, "techo") for i in (-2, 1)] + [(i, j, "poste") for i in (-3, 2) for j in range(4)]
    for i, j, pieza in piezas:
        L.si_libre(x + i, y + j, z, f"calvoscraft:entrada[pieza={pieza}]")
# Ni ramas ni guirnaldas entre las patas de la noria.
cruza = np.array([b.split("[")[0].endswith(("_leaves", "_log", "_wood", "chain", "lantern")) for b in L.paleta])
sitio_noria()[:] = np.where(cruza[sitio_noria()], noria_sola, sitio_noria())
# Los carteles, donde los puso senalizar.py: un bloque sostiene cada uno y otros invisibles, a los lados, evitan que se atraviese (Senales.java).
for q in json.loads((RECURSOS / "senales.json").read_text())["senales"]:
    for x, z in q.get("celdas", [(q["x"], q["z"])]):
        L.pon(x, q["y"], z, "calvoscraft:senal" if (x, z) == (q["x"], q["z"]) else "barrier")
        if "celdas" in q:
            L.pon(x, q["y"] + 1, z, "barrier")
        for y in range(q["y"] + 1 + ("celdas" in q), q["y"] + 5):
            if "leaves" not in L.ver(x, y, z):
                L.pon(x, y, z, "air")
# El Party Club Sahur por dentro, con la pista debajo de la calle: al final, para que nada lo pise.
sala = fiesta.obra(L)
meta["neones"] = [q for q in meta["neones"] if q["t"] != "SALA DE FIESTAS"] + sala.letras
meta["entradas"] = [q for q in meta["entradas"] if q["n"] != "SALA DE FIESTAS (detrás)"]  # se entra solo por la calle: detrás está la escalera
meta["figuras"] = [q for q in meta["figuras"] if not (fiesta.sahur.X0 - 4 < q["x"] < fiesta.sahur.FRENTE + 4 and fiesta.sahur.Z0 <= q["z"] <= fiesta.sahur.Z1 + 1)] + sala.figuras  # fuera lo que llevaba el edificio de antes
meta["ambiente"] += sala.ambiente
meta["fiesta"] = fiesta.datos(sala)
L.conectar()
# Las parcelas ya son de alguien: se copian tal y como están en el mundo creado.
for (_, _, x0, _, z0, lado), nombres, celdas in parcelas_guardadas():
    a, b = idx(x0, z0)
    W[a:a + lado, :, b:b + lado] = np.array([I(n) for n in nombres], np.uint16)[celdas]

# Los paseos de los vecinos se trazan sobre la ciudad terminada, sin entrar en las parcelas ni en los edificios.
VETADO = [(p["x"] - 1, p["z"] - 1, p["x"] + p["l"] + 1, p["z"] + p["l"] + 1) for p in meta["parcelas"]] + [(e["x0"], e["z0"], e["x1"] + 1, e["z1"] + 1) for e in meta["edificios"]]
meta["paseos"] = [rutas.trazar(L.ver, g, lambda x, z: any(x0 < x < x1 and z0 < z < z1 for x0, z0, x1, z1 in VETADO)) for g in rutas.GUIAS]


def exportar():
    datos, indice = bytearray(), []
    for cx in range(W.shape[0] // 16):
        for cz in range(W.shape[2] // 16):
            t = W[cx * 16:cx * 16 + 16, :, cz * 16:cz * 16 + 16].transpose(1, 2, 0).astype("<u2").tobytes()
            z = zlib.compress(t, 9)
            indice.append((len(datos), len(z)))
            datos += z
    with open(RECURSOS / "ciudad.bin", "wb") as f:
        f.write(struct.pack(">IIIIIII", 0xCA1707, R, RZ, L.rs, Y0, ALTO, len(L.paleta)))  # hasta dónde llega al este y al oeste, al norte y al sur
        for b in L.paleta:
            e = (b if ":" in b.split("[")[0] else "minecraft:" + b).encode()
            f.write(struct.pack(">H", len(e)) + e)
        for o, n in indice:
            f.write(struct.pack(">II", o, n))
        f.write(datos)
    (RECURSOS / "ciudad.json").write_text(json.dumps(meta, separators=(",", ":"), ensure_ascii=False))
    print("bloques distintos", len(L.paleta), "| tamaño", len(datos) // 1024, "KB | parcelas", [sum(1 for q in RECINTOS if q[0] == t) for t in range(3)])


exportar()
