#!/usr/bin/env python3
"""Los escenarios de los Juegos del Calvo (mod/.../juego/Juegos.java). Lo que se pisa y se cambia son bloques normales; lo demás, piezas esculpidas (esculpir_juegos.py y esculpir_salas.py) sobre bloques calvoscraft:obra, que las hacen macizas.

- calva: la coronilla de un fraile que se baña en una cuba de vino. Se juega encima de ella.
- menu: paella, tortilla y flan, uno debajo de otro, en un comedor. Se juega encima hasta que no queda comida.
- sarten: una sartén al fuego, en su cocina, con huevos, chorizo y patatas para esconderse detrás.
- fortaleza: el patio de armas del Rey Creeper (generar_fortaleza.py).
- plato: el de televisión de «Simón dice», con el presentador detrás de su mesa. Al hablar, abre la boca (juegos.json, «otra»).
- lienzo: el retrato a medio pintar de «Brocha gorda», en el suelo del taller de un pintor. Se pinta lo blanco.

Cada uno se escribe como estructura (calvoscraft:juegos/NOMBRE) y juegos.json dice dónde queda el centro del suelo y lo que se puede quitar.
Con --fotos CARPETA los dibuja sin abrir el juego (ver ciudad/visor.py; necesita CALVOS_ASSETS).
"""
import functools
import gzip
import hashlib
import json
import math
import struct
import sys
from pathlib import Path

import numpy as np

import generar_fortaleza
import esculpir_salas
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
        self.asientos = []
        self.ligeras = False  # si las columnas son lisas, porque hay muchas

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


# --- Los palcos y la sala ---------------------------------------------------------------------------------------
def obra(material):
    return f"calvoscraft:obra[material={material}]"


def al_centro(grados):
    """El giro de una pieza que está a esos grados y mira al centro."""
    a = math.radians(grados)
    return math.degrees(math.atan2(math.cos(a), -math.sin(a)))


def corona(e, cual, r, y, de=0, n=12, salvo=lambda g: False):
    """Las piezas iguales que rodean una pista."""
    for k in range(n):
        g = de + k * 360 / n
        if not salvo(g % 360):
            e.piezas.append((cual, r * math.cos(math.radians(g)) + 0.5, y, r * math.sin(math.radians(g)) + 0.5, al_centro(g)))


def grada(e, y, suelo, abierta=0, piso=0, debajo=False):
    """Desde donde miran, y tiran tomates, los que ya han perdido. suelo: hasta dónde bajan las columnas. abierta: grados sin palcos a cada lado del norte. y: lo bastante alta para que se vea la pista (pruebas/vista_gradas.py). piso, debajo: con varios anillos, cuál es, de arriba abajo, y si tiene otro encima, que ya trae las columnas."""
    lejos = np.abs((ANG - 270 + 180) % 360 - 180)
    anillo = (RAD >= 27) & (RAD < 33.6) & (lejos >= abierta)
    e.pinta(anillo & (Y == y), obra("tablas"))
    e.pinta(anillo & (Y == y + 1) & (RAD >= 27.6) & (RAD < 29.3), obra("rojo"))
    e.pinta(anillo & (Y > y) & (Y <= y + 2) & (RAD >= 32), obra("crema"))
    e.pinta(anillo & (Y > y + 2) & (Y <= y + 5) & (RAD >= 32.4), "barrier")
    if abierta:
        e.pinta(anillo & (Y > y) & (Y <= y + 5) & (lejos < abierta + 2.5), "barrier")
    e.pinta((RAD >= 26.6) & (RAD < 27.6) & (Y > y) & (Y < y + 3) & (lejos >= abierta), "barrier")
    for k in range(60):
        g = k * 6 - 12
        if abs((g - 270 + 180) % 360 - 180) >= abierta:
            x, z = math.cos(math.radians(g)), math.sin(math.radians(g))
            e.asientos.append([round(t, 2) for t in (28.15 * x + 0.5, y + 2.04, 28.15 * z + 0.5, 31.1 * x + 0.5, y + 1, 31.1 * z + 0.5)] + [piso])
    base = y + 1.02 - 13.5 * 6 / 16
    falta = lambda g: abs((g - 270 + 180) % 360 - 180) < abierta
    corona(e, "palco_bajo" if debajo else "palco_cerca", 30, base, salvo=falta)
    alto = base + 3.3
    while alto > suelo and not debajo:
        # Van pegadas a la barandilla de detrás: con varios anillos, así no cortan los pasillos.
        cual, r = ("columna", 32.9) if e.ligeras else ("pilar", 30)
        alto -= 48 * PIEZAS[cual][2] / 16
        corona(e, cual, r, alto, 15, 6, salvo=falta)


PANO = 31


def sala(e, y, piso, bloque, *filas):
    """El suelo, a la altura y, y cuatro paredes. filas: de abajo arriba, (bloque, los tres paños de cada pared)."""
    dentro = (np.abs(XC) < 47) & (np.abs(ZC) < 47)
    e.pinta(dentro & (Y == y), bloque)
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            e.piezas.append((piso, i * PANO + 0.5, y + 1.02 - 1.5 * PANO / 48, j * PANO + 0.5, 0))
    for f, (muro, panos) in enumerate(filas):
        y0 = y + 1 + f * PANO
        borde = (np.maximum(np.abs(XC), np.abs(ZC)) == 47) & (Y >= y0) & (Y < y0 + PANO)
        e.pinta(borde, muro)
        for g in range(4):
            t = math.radians(90 * g)
            for i in (-1, 0, 1):
                d = 46.5 - 2 * PANO / 48
                # Cada pared mira hacia dentro: al sur, al oeste, al norte y al este.
                x, z = d * math.sin(t) - i * PANO * math.cos(t), -d * math.cos(t) - i * PANO * math.sin(t)
                e.piezas.append((panos[(i + 1 + g) % 3], x + 0.5, y0, z + 0.5, 90 * g))


@functools.lru_cache(None)
def volumen(cual):
    """Los puntos de dentro de una pieza, en bloques desde el centro de su base, y lo que ocupa cada uno."""
    f, _, escala = PIEZAS[cual]
    e = f()
    p = e.p[e.d < 0] * escala / 16
    return p, (e.dado * escala / 16) ** 3


def maciza(e, cual, x, y, z, giro, material, parte=0.4):
    """Coloca una pieza, con bloques de obra allí donde ocupa buena parte del hueco."""
    p, v = volumen(cual)
    g = math.radians(giro)
    q = np.stack((x - p[:, 0] * math.cos(g) + p[:, 2] * math.sin(g), y + p[:, 1], z - p[:, 0] * math.sin(g) - p[:, 2] * math.cos(g)), -1)
    q = np.floor(q).astype(int) + (M, 0, M)
    lleno = np.zeros(X.shape)
    np.add.at(lleno, tuple(q.T), v)
    e.pinta((lleno > parte) & (e.W == 0), obra(material))
    e.piezas.append((cual, x, y, z, giro))


# --- La calva ------------------------------------------------------------------------------------------------
def calva():
    e = Escena(7)
    craneo = superficie(bola((0, 30, 0), (19, 14, 19), 2.5) < 1)
    # La coronilla es de bloques, porque se hiela. El resto lo dibujan los cuatro cuartos de la cabeza.
    e.pinta(craneo & (Y > 22), obra("tablas"))
    piel = craneo & (RAD < 16) & (Y > 34)
    e.pinta(piel, "white_terracotta")
    e.piezas.append(("tirita", 4.5, 44.02 - 0.5 * 2.2 / 16, -2.5, 20))
    for n, x, z in (("a", -1, -1), ("b", 1, -1), ("c", -1, 1), ("d", 1, 1)):
        e.piezas.append((f"fraile_{n}", x * 11.25 + 0.5, 22, z * 11.25 + 0.5, 180))
    corona(e, "cuba", 24.4, 9)
    e.piezas.append(("vino", 0.5, 21.6, 0.5, 180))
    e.pinta((RAD < 24) & (Y == 21), "red_terracotta")
    for x, z, g in ((-37, -37, 0), (37, 37, 20), (38, -36, 200)):
        e.piezas.append(("merienda", x + 0.5, 9, z + 0.5, al_centro(math.degrees(math.atan2(z, x))) + g))
    cima = 43
    e.ligeras = True
    grada(e, GRADA["calva"], 9)
    sala(e, 8, "losas", "stone_bricks", ("smooth_sandstone", ("bodega_baja",) * 3), ("smooth_sandstone", ("bodega_alta",) * 3))
    return e, cima, 11


# --- El menú del día ------------------------------------------------------------------------------------------
PISOS = (46, 36, 26)
PLATO = 15.5
#: Lo que mide la comida del borde respecto a su molde: más grande, tapa la paella desde los palcos.
COMIDA = 0.72
#: Lo mismo con los cubiertos, de pie en la mesa: más altos, tapan la tortilla y el flan.
CUBIERTO = 0.45
#: Un anillo de palcos por piso, del de la paella al del flan: a cuánto queda el suelo de cada uno sobre el de su piso.
PALCOS = (10, 5, 5)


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
        u, w, h = (u - 0.6) * (1 / COMIDA) + 0.6, w / COMIDA, h / COMIDA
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
    alto = (Y - y) / CUBIERTO
    ten = (np.abs(XC + 20) < 1.1) & (np.abs(ZC) < 1.1) & (alto > 0) & (alto < 22)
    ten |= (np.abs(ZC) < 4.6 * CUBIERTO) & (np.abs(XC + 20) < 1.1) & (alto >= 22) & (alto < 38)
    e.pinta(ten, "calvoscraft:obra[material=hierro]")
    e.piezas.append(("tenedor", -19.5, y + 0.6, 0.5, -90))
    cuch = (np.abs(XC - 20) < 1.1) & (np.abs(ZC) < 1.1) & (alto > 0) & (alto < 15)
    e.pinta(cuch, "calvoscraft:obra[material=tablas]")
    e.pinta((np.abs(XC - 20) < 0.8) & (alto >= 15) & (alto < 38) & (np.abs(ZC) < 2.6 * CUBIERTO), "calvoscraft:obra[material=hierro]")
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
    for x in (-1, 1):  # las patas de la mesa
        for z in (-1, 1):
            e.piezas += [("pilar", x * 21 + 0.5, h, z * 21 + 0.5, 0) for h in (y - 6.7, y - 13.3)]
    e.ligeras = True
    for k, (suelo, sobre) in enumerate(zip(PISOS, PALCOS)):
        grada(e, suelo + sobre, 3, piso=k, debajo=k > 0)
    sala(e, 2, "suelo_comedor", "spruce_planks", ("cyan_terracotta", ("pared_taller",) * 3), ("cyan_terracotta", ("pared_cuadros", "ventana_taller", "pared_cuadros")))
    return e, a, 12


# --- La sartén --------------------------------------------------------------------------------------------------
def sarten():
    e = Escena(23)
    s = 30  # el suelo
    r = 16.5
    e.pinta((RAD < r) & (Y == s), ("black_concrete", 6), ("polished_blackstone", 1))
    # Bajo los charcos hay hielo, que es lo único que resbala en Java y en Bedrock; encima va dibujado el fondo (esculpir_salas.py, fondo_sarten).
    e.pinta((RAD < r) & (Y == s) & (esculpir_salas.charco(XC * 16 / 11, ZC * 16 / 11) > 0), "blue_ice")
    e.pinta((RAD < r) & (Y == s - 1), "gray_concrete")
    # El borde se abre hacia fuera.
    for h in range(-1, 5):
        k = 16.3 + 0.52 * max(0, h - 0.5)
        e.pinta((RAD >= k - 0.4) & (RAD < k + 1.6) & (Y == s + h) & (e.W == 0), obra("hierro"))
    corona(e, "sarten_borde", 17.6, s - 2)
    e.piezas.append(("sarten_fondo", 0.5, s + 1.03 - 0.5 * 11 / 16, 0.5, 180))
    e.pinta((RAD >= r + 2.8) & (RAD < r + 4) & (Y > s + 4) & (Y < s + 9), "barrier")
    e.piezas.append(("mango", 31.8, s - 1.7, 0.5, 0))
    # Dos huevos fritos, rodajas de chorizo, patatas y pimientos de Padrón: unos pican y otros no.
    for cual, x, z, g, m in (("huevo", -7, -5.5, 200, "crema"), ("huevo", 7.5, 6.5, 50, "crema"), ("chorizo", 7.5, -7, 0, "rojo"), ("chorizo", -9, 5.5, 130, "rojo"), ("chorizo_canto", -0.5, 11, 8, "rojo"),
                             ("patatas", 0.5, -11, 4, "amarillo"), ("patatas", 12, 0, 96, "amarillo"), ("pimiento", -12, 0.4, 84, "verde"), ("pimiento", 2.6, 0.4, 52, "verde")):
        maciza(e, cual, x + 0.5, s + 1, z + 0.5, g, m)
    # El fuego, y alrededor lo que hace falta para la cena.
    y = 19
    e.piezas.append(("quemador", 0.5, y + 1, 0.5, 0))
    e.piezas.append(("aceitera", -36.5, y + 1, -36.5, al_centro(225)))
    e.piezas.append(("tabla_cortar", 36, y + 1, 36, al_centro(45)))
    e.piezas += [("pimiento_grande", 38.5, y + 1, -33.5, 70), ("pimiento_grande", -36.5, y + 1, 36.5, 130)]
    grada(e, GRADA["sarten"], y + 1)
    sala(e, y, "encimera", "polished_andesite", ("white_concrete", ("pared_estante", "pared_cocina", "pared_estante")), ("white_concrete", ("pared_cocina", "ventana_cocina", "pared_cocina")))
    return e, s, 12.5


# --- El plató ---------------------------------------------------------------------------------------------------
#: Cada casilla de color, y en ese orden en juegos.json. Encima va dibujado el disco (esculpir_salas.py, simon).
CASILLAS = ("red_concrete", "blue_concrete", "yellow_concrete", "lime_concrete")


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
    e.pinta(disco & (RAD < 4.6), "black_concrete")
    e.piezas.append(("simon_disco", 0.5, s + 1.03 - 0.5 * 11.5 / 16, 0.5, 180))
    e.pinta((RAD >= r) & (RAD < 18.9) & (Y <= s) & (Y > s - 5), obra("granate"))
    corona(e, "simon_tarima", 18.1, s + 1.05 - 23.5 * 3.4 / 16)
    e.pinta((RAD >= r + 0.8) & (RAD < r + 1.8) & (Y > s) & (Y < s + 7), "barrier")
    # Simón, detrás de su mesa; la boca es otra pieza, que cambia cuando habla.
    e.piezas.append(("simon_mesa", 0.5, s - 7, -24.5, 0))
    for cual in ("simon", "simon_calla"):
        e.piezas.append((cual, 0.5, s, -30.5, 0))
    for g in (227, 270, 313):
        e.piezas.append(("telon", 39 * math.cos(math.radians(g)) + 0.5, s - 4, 39 * math.sin(math.radians(g)) + 0.5, al_centro(g)))
    e.piezas.append(("simon_letrero", 0.5, s + 26, -37.5, 0))
    # Los focos, las cámaras y las paredes del estudio.
    for z in (-20, 20):
        e.piezas += [("celosia", x * PANO + 0.5, s + 42, z + 0.5, 0) for x in (-1, 0, 1)]
        for x in (-25, -11, 11, 25):
            e.piezas.append(("foco", x + 0.5, s + 35.2, z + 0.5, al_centro(math.degrees(math.atan2(z, x)))))
    for x in (-37, 37):
        e.piezas.append(("camara", x + 0.5, s - 4, 37.5, al_centro(math.degrees(math.atan2(37, x)))))
    grada(e, GRADA["plato"], s - 4, 45)
    sala(e, s - 5, "suelo_plato", "black_concrete", ("gray_concrete", ("pared_plato",) * 3), ("gray_concrete", ("pared_plato",) * 3))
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
    # Para esconderse: dos botes de pintura, una goma y un lápiz.
    maciza(e, "bote_naranja", -9, s + 1, -9, 40, "naranja")
    maciza(e, "bote_celeste", 10, s + 1, 10, 220, "luz")
    maciza(e, "goma", 10, s + 1, -9, 12, "rojo")
    maciza(e, "lapiz", -9.25, s + 1, 9.75, 45, "amarillo")
    # El marco dorado.
    e.pinta((RAD >= r) & (RAD < r + 2.4) & (Y >= s - 1) & (Y <= s + 1), obra("oro"))
    e.pinta((RAD >= r + 0.9) & (RAD < r + 2) & (Y == s + 2), obra("oro"))
    corona(e, "marco", 19.8, s - 1)
    e.pinta((RAD >= r) & (RAD < r + 1) & (Y > s + 1) & (Y < s + 8) & (e.W == 0), "barrier")
    e.pinta((RAD < r) & (Y == s - 1), "stripped_oak_wood")
    # Lo que ha dejado el pintor por el suelo.
    for k in range(6):
        g = 20 + k * 60
        e.piezas.append(("tubo_magenta" if k % 2 else "tubo_verde", 24.2 * math.cos(math.radians(g)) + 0.5, s - 1, 24.2 * math.sin(math.radians(g)) + 0.5, al_centro(g) + (180 if k % 3 else 14)))
    for cual, x, z, g in (("caballete", 36, -36, 0), ("tarro", -38, -38, 0), ("paleta", -37, 37, 0), ("bote_grande", 38, 34, 30)):
        e.piezas.append((cual, x + 0.5, s - 1, z + 0.5, al_centro(math.degrees(math.atan2(z, x))) + g))
    grada(e, GRADA["lienzo"], s - 1)
    sala(e, s - 2, "suelo_taller", "spruce_planks", ("cyan_terracotta", ("pared_cuadros", "ventana_taller", "pared_taller")))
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
    d = {"cual": cual, "x": round(x, 3), "y": round(y + 24 * escala / 16, 3), "z": round(z, 3), "giro": round(giro % 360, 1), "escala": escala}
    if cual in OTRAS:
        d["otra"] = OTRAS[cual]
    return d


#: Las que cambian durante la partida, y por cuál.
OTRAS = {"simon_calla": "simon_habla"}


GRADA = {"calva": 46, "menu": PISOS[2] + PALCOS[2], "sarten": 42, "fortaleza": 41, "plato": 37, "lienzo": 40}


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
        datos[nombre] = {"esquina": esquina, "version": version, "suelo": suelo, "salida": radio}
        if e.piezas:
            datos[nombre]["piezas"] = [pieza(*p) for p in e.piezas]
        if e.asientos:
            datos[nombre]["asientos"] = e.asientos
        if nombre == "menu":
            datos[nombre]["pisos"] = list(PISOS)
            datos[nombre]["plato"] = PLATO
        if nombre == "fortaleza":
            datos[nombre]["rejas"] = e.rejas
            datos[nombre]["entorno"] = entorno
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
