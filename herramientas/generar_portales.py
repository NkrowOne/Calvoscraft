#!/usr/bin/env python3
"""Lo que se ve al otro lado de los portales de la plaza: un paisaje pintado en láminas, una detrás de otra. Está pensado para un hueco de 7 x 7 bloques, a 16 puntos cada uno; ciudad/portales.py lo reduce al suyo (ESCALA).

  python3 generar_portales.py [imagen de muestra]

Las láminas están de verdad separadas dentro del arco: al moverse, lo de cerca tapa lo de lejos. Las nubes van en su propio modelo, que se desliza (modo «deriva» de Comercios.java), y el agua es una imagen animada.
Son más anchas que el hueco: lo que sobra queda dentro de la piedra (ciudad/portales.py). Después, generar_bedrock.py.
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image

RAIZ = Path(__file__).resolve().parent
RES = RAIZ.parent / "mod/src/main/resources/assets/calvoscraft"
B = 16  # puntos por bloque
W, H = 9 * B, 9 * B
CENTRO = 3.5  # donde arranca el medio punto, en ese hueco de 7 x 7
E = 3.0  # `escala`: el modelo llena sus 3 bloques y quien lo coloca lo amplía tres veces
HORIZONTE = 44  # altura de los ojos de quien mira, algo más arriba para que quepa el valle


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


class Lamina:
    """Una imagen transparente con el origen abajo a la izquierda."""

    def __init__(self, semilla, w=W, h=H):
        self.w, self.h, self.p = w, h, np.zeros((h, w, 4), np.uint8)
        self.azar = random.Random(semilla)

    def pon(self, x, y, c, a=255):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            self.p[self.h - 1 - y, x] = (*c[:3], a)

    def hay(self, x, y):
        return 0 <= x < self.w and 0 <= y < self.h and self.p[self.h - 1 - int(y), int(x), 3] > 0

    def imagen(self):
        return Image.fromarray(self.p)

    def figura(self, filas, x, y, colores):
        """Un dibujo a puntos, con su esquina de abajo a la izquierda en (x, y)."""
        for j, fila in enumerate(reversed(filas)):
            for i, q in enumerate(fila):
                if q in colores:
                    self.pon(x + i, y + j, colores[q])


def trama(x, y):
    """Mezcla ordenada de 4 x 4, entre 0 y 1: así se degrada con pocos colores."""
    return ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))[y % 4][x % 4] / 16


def escala(colores, v, x=0, y=0, trama_=0.9):
    """El color que toca a `v` (de 0 a 1) en una lista, con trama entre uno y el siguiente."""
    v = min(0.9999, max(0, v)) * (len(colores) - 1)
    i = int(v)
    return colores[min(len(colores) - 1, i + (v - i > 0.5 + (trama(x, y) - 0.5) * trama_))]


def monte(x, semilla, ancho, octavas=5, filo=True):
    """Perfil de una sierra, de 0 a 1."""
    s, a, t = 0.0, 1.0, 0.0
    for o in range(octavas):
        f = x / ancho * 2**o + semilla * 17.13 + o * 5.7
        i = math.floor(f)
        q = f - i
        g = lambda n: (math.sin(n * 127.1 + semilla * 311.7 + o * 74.7) * 43758.5453) % 1
        q = q if filo else q * q * (3 - 2 * q)
        s += a * (g(i) * (1 - q) + g(i + 1) * q)
        t += a
        a *= 0.5
    return s / t


# --- Piezas que sirven a los dos ---------------------------------------------------------------------------------------
def cielo(colores, sol=None, resplandor=(), semilla=1):
    l = Lamina(semilla)
    for y in range(H):
        for x in range(W):
            v = (y - HORIZONTE) / (H - HORIZONTE)
            c = escala(colores, v, x, y)
            if sol:
                d = math.hypot(x - sol[0], y - sol[1])
                for radio, tono in resplandor:
                    if d < radio - trama(x, y) * 5:
                        c = tono
            l.pon(x, y, c)
    return l


def nubes(semilla, sitios, tonos):
    """Cúmulos: claros por arriba y del lado del sol, con la base plana. `sitios`: x, y, ancho; sin tocar los bordes, que al deslizarse se ven."""
    l = Lamina(semilla, W, H)
    claro, medio, bajo = tonos
    for cx, cy, a in sitios:
        bolas = [(cx + l.azar.uniform(-0.5, 0.5) * a, cy + l.azar.uniform(0, 0.16) * a, l.azar.uniform(0.11, 0.2) * a) for _ in range(9)] + [(cx, cy + a * 0.12, a * 0.24)]
        for y in range(round(cy), round(cy + a)):
            for x in range(round(cx - a), round(cx + a)):
                d = min((math.hypot(x - bx, (y - by) * 1.15) - r for bx, by, r in bolas))
                if d <= 0:
                    sombra = min((math.hypot(x + 2 - bx, (y + 3 - by) * 1.15) - r for bx, by, r in bolas))
                    l.pon(x, y, claro if sombra > -0.5 or y > cy + a * 0.26 else bajo if y < cy + a * 0.06 + trama(x, y) * 2 else medio)
    return l


def copa_pino(l, x, y, alto, tonos, ancho=0.3, tronco=True):
    """Un abeto: faldas que se estrechan hacia arriba, con luz por la derecha."""
    oscuro, medio, claro = tonos
    pisos = max(3, round(alto / 7))
    for j in range(round(alto)):
        q = j / alto
        t = (q * pisos) % 1
        medio_ancho = alto * ancho * (1 - q) * (1.05 - 0.55 * t) + 0.6
        for i in range(-math.floor(medio_ancho), math.floor(medio_ancho) + 1):
            if abs(i) > medio_ancho - 0.9 and l.azar.random() < 0.35:
                continue
            k = i / (medio_ancho + 0.01)
            l.pon(x + i, y + j, claro if k > 0.25 and (t > 0.35 or l.azar.random() < 0.4) else oscuro if k < -0.35 or t < 0.2 else medio)
    for j in range(1, round(alto * 0.12) + 1 if tronco else 0):
        l.pon(x, y - j, (74, 52, 36))


def hierba(l, x0, x1, y, tonos, alto=(2, 5), flores=(), cada=0.9):
    for x in range(x0, x1):
        if l.azar.random() > cada:
            continue
        base, a = y(x) if callable(y) else y, l.azar.randint(*alto)
        c = l.azar.choice(tonos)
        for j in range(a):
            l.pon(x + (j > a * 0.7) * l.azar.choice((-1, 0, 1)), base + j, c)
        if flores and l.azar.random() < 0.13:
            f = l.azar.choice(flores)
            l.pon(x, base + a, f)
            l.pon(x + 1, base + a, f)
            l.pon(x, base + a + 1, tuple(min(255, v + 30) for v in f))


def guirnalda(l, radio, suelta, tonos, flores, cada):
    """Hojas que siguen el arco por delante y asoman un poco en el hueco."""
    for x in range(l.w):
        for y in range(l.h):
            X, Y = (x + 0.5) / B - 4.5, (y + 0.5) / B + 0.5
            if Y < CENTRO - 0.6:
                continue
            g = math.atan2(Y - CENTRO, X)
            d = math.hypot(X, max(0, Y - CENTRO)) - radio - suelta * (monte(g * 40 + 99, 5, 7, 3, False) - 0.35)
            if d > 0 and l.azar.random() < 0.45 + d * 3:
                if l.azar.random() < cada:
                    c = l.azar.choice(flores)
                    for i, j in ((0, 0), (1, 0), (0, 1), (1, 1)):
                        l.pon(x + i, y + j, c)
                elif tuple(l.p[l.h - 1 - y, x, :3]) not in flores:
                    l.pon(x, y, escala(tonos, 0.25 + 0.6 * monte(x * 1.3 + y * 2.1, 6, 4, 2, False) + 0.2 * math.sin(x * 0.7 + y * 0.9), x, y))


# --- Mundo Salvaje: un valle al amanecer ---------------------------------------------------------------------------------
CIELO_S = [rgb(c) for c in ("fff0c4", "ffe2ae", "f6dcb8", "d9e2cf", "b4dbe0", "8fcbe4", "6fb5de", "579fd2")]
PINO_L = tuple(rgb(c) for c in ("2f6a62", "3c7d6b", "579a78"))
PINO_C = tuple(rgb(c) for c in ("17402f", "22573a", "3f7f45"))


def sierra(l, semilla, picos, tonos, nieve=None):
    """Montañas con una cara al sol y otra a la sombra, y nieve en lo alto. `picos`: x, altura y cuánto cae por cada punto hacia los lados."""
    luz, medio, sombra = tonos
    roto = lambda x, y=0: 9 * (monte(x + y * 0.7, semilla, 17, 4) - 0.5)
    for x in range(l.w):
        alturas = [(h - abs(x - px) * cae + roto(x), px) for px, h, cae in picos]
        alto, cumbre = max(alturas)
        for y in range(max(0, round(alto))):
            # La arista baja desde la cumbre en zigzag; a su derecha da el sol.
            baja = alto - y
            arista = cumbre + 2.5 * math.sin(y * 0.33 + cumbre) + 1.5 * math.sin(y * 0.9)
            lado = x - arista + 3 * math.sin(x * 0.45 + y * 0.25)
            c = luz if lado > 2 else sombra if lado < -2 else medio
            if abs(lado) > 12 and math.sin(x * 0.35 + y * 0.42 + semilla) > 0.35:  # contrafuertes
                c = medio
            if nieve and y > nieve[0] + 7 * (monte(x * 1.6, semilla + 3, 9) - 0.3) + (3 if lado < 0 else 0):
                c = nieve[1] if lado > -1 else nieve[2]
            l.pon(x, y, c)


def salvaje():
    sol = (84, 64)
    fondo = cielo(CIELO_S, sol, ((30, rgb("fff0c8")), (19, rgb("fff6da")), (9, rgb("fffdf2"))))
    sierra(fondo, 4, ((20, 66, 0.5), (70, 58, 0.55), (100, 62, 0.5), (135, 68, 0.5)), tuple(rgb(c) for c in ("bfd2da", "aac2d1", "98b2c8")))
    nube = nubes(5, ((34, 87, 38), (78, 98, 26), (113, 83, 38)), (rgb("fffdf4"), rgb("f4ead9"), rgb("d8d6d6")))

    lejos = Lamina(11)
    sierra(lejos, 7, ((38, 93, 1.15), (57, 73, 1.05), (20, 76, 1), (113, 86, 1.1), (131, 74, 1), (98, 66, 1)), tuple(rgb(c) for c in ("93adb6", "7893a6", "5d7894")), (69, rgb("fbfaf3"), rgb("c5d5e5")))
    # Bruma al pie, que separa esta sierra de las lomas.
    for y in range(36, 56):
        for x in range(W):
            if lejos.hay(x, y) and trama(x, y) > (y - 36) / 20:
                lejos.pon(x, y, rgb("c3d3cf"))

    lomas = Lamina(12)
    alto = lambda x: 47 + 13 * monte(x, 9, 54, 3, False) + 9 * ((x - 62) / 72) ** 2 * (1.25 if x < 62 else 0.9)
    for x in range(W):
        for y in range(round(alto(x))):
            v = (y - 38) / 24 + 0.35 * monte(x + y * 2, 31, 13, 3, False)
            lomas.pon(x, y, escala([rgb(c) for c in ("2c6355", "3b7a5c", "549063", "77a86a", "9fbf75")], v, x, y))
    for _ in range(150):
        x = lomas.azar.randrange(W)
        y = lomas.azar.uniform(41, alto(x) + 1)
        copa_pino(lomas, x, y, lomas.azar.uniform(5, 9), PINO_L, 0.28, False)

    # La orilla del lago: bosque a los lados y, en medio, el agua.
    orilla = Lamina(13)
    for x in range(W):
        d = abs(x - 74) / 72
        for y in range(round(43 + 16 * max(0, d - 0.42) ** 1.2)):
            orilla.pon(x, y, escala([rgb(c) for c in ("1d4c38", "2b6340", "4a8048", "7ba353")], (y - 34) / 20 + 0.3 * monte(x * 2 + y, 5, 9, 2, False), x, y))
    for x, a in ((2, 46), (12, 58), (21, 40), (29, 31), (36, 22), (42, 15), (143, 50), (133, 62), (124, 44), (116, 33), (108, 24), (102, 16), (6, 34), (138, 36), (17, 30), (128, 30)):
        y = 42 + 15 * max(0, abs(x - 74) / 72 - 0.45) - 3
        copa_pino(orilla, x, y, a, PINO_C if a > 28 else tuple(rgb(c) for c in ("1f5140", "2d6a48", "4f8d55")), 0.25)

    cerca = Lamina(14)
    suelo = lambda x: round(19 + 13 * (abs(x - 72) / 72) ** 1.6 + 3 * monte(x, 21, 22, 3, False))
    verdes = [rgb(c) for c in ("3a7a2e", "4f9434", "6bad3f", "8cc44e", "b0d765")]
    senda = lambda y: (72 + 22 * (y / 24) ** 1.6 * math.sin(y * 0.16), 25 * (1 - y / 27) ** 1.15 if y < 27 else 0)  # entra por el medio y se pierde en curva
    for x in range(W):
        for y in range(suelo(x)):
            cx, a = senda(y)
            v = y / 34 + 0.45 * monte(x + y * 3, 8, 11, 3, False) - 0.1
            c = escala(verdes, v, x, y)
            if abs(x - cx) < a + 0.7 * math.sin(y * 0.9 + x):
                c = escala([rgb(c) for c in ("77553b", "916a4d", "ab8660", "c6a67a")], y / 26 + 0.5 * monte(x * 2, 4, 7, 2, False), x, y)
            cerca.pon(x, y, c)
    FLORES = [rgb(c) for c in ("f4f1e6", "ffd34e", "e86a92", "8d7bea", "f0894a")]
    hierba(cerca, 0, W, lambda x: suelo(x) - 1, verdes[1:4], (2, 5), FLORES)
    for _ in range(90):
        x = cerca.azar.randrange(W)
        y = cerca.azar.randrange(2, max(3, suelo(x) - 2))
        cx, a = senda(y)
        if abs(x - cx) > a + 3:
            cerca.pon(x, y, cerca.azar.choice(FLORES))
            cerca.pon(x, y - 1, verdes[0])
    CIERVO = ("..c.c..........", ".cc.cc.........", "..ccc..........", "...mm..........", "..mmmm.........", "..nmmm.........", "....mmm........", "....mmmmmmmmm..", "....mmmmmmmmmb.", "....mmlmmlmmm..", "....ommmmmmmo..", "....oo.bb..oo..", "....o.o....o.o.", "....o.o....o.o.", "....o.o....o.o.", "....o.o....o.o.")
    cerca.figura(CIERVO, 24, suelo(30) - 2, {"c": rgb("d9c199"), "m": rgb("a8693a"), "l": rgb("d79c62"), "o": rgb("74442a"), "n": rgb("33221b"), "b": rgb("f3e5cc")})

    frente = Lamina(15)
    FRONDA = tuple(rgb(c) for c in ("1c4d22", "2d6b2a", "4a8f35"))
    for x0, lado in [(x, 1) for x in range(0, 30, 3)] + [(x, -1) for x in range(W - 1, W - 31, -3)]:
        fuera = min(x0, W - 1 - x0)
        a, g = 21 - fuera * 0.42 + frente.azar.uniform(-3, 4), frente.azar.uniform(-0.25, 0.75) * lado
        for t in range(round(a * 1.15)):
            q = t / (a * 1.15)
            x, y = x0 + g * a * q * q * 1.3, a * math.sin(q * 1.75) / math.sin(1.75) if q < 0.9 else a * 0.99
            c = FRONDA[1 if q < 0.5 else 2]
            frente.pon(x, y, FRONDA[0])
            for k in range(1, round(3.4 * math.sin(math.pi * min(1, q + 0.12))) + 1):
                if t % 2 == 0:
                    frente.pon(x + k, y - k * 0.5, c)
                    frente.pon(x - k, y - k * 0.5, FRONDA[1])
    hierba(frente, 0, 34, 0, FRONDA, (3, 8), FLORES, 0.8)
    hierba(frente, W - 34, W, 0, FRONDA, (3, 8), FLORES, 0.8)
    guirnalda(frente, 4.1, 0.9, [rgb(c) for c in ("1f5427", "2f6e2c", "4b8a34", "6fa23c")], FLORES[:3], 0.02)
    return [("cielo", fondo, -1.2), ("lejos", lejos, -0.55), ("lomas", lomas, 0.05), ("agua", lago(), 0.35), ("orilla", vacia_en_medio(orilla), 0.75), ("cerca", cerca, 1.5), ("frente", frente, 2.2)], nube


def vacia_en_medio(l):
    """Donde va el agua no hay orilla."""
    for x in range(W):
        for y in range(H):
            d = abs(x - 74) / 72
            if y < 43 and d < 0.42 + 0.02 * (43 - y) + 0.03 * math.sin(y * 0.8 + x * 0.05) and l.hay(x, y):
                l.p[H - 1 - y, x, 3] = 0
    return l


CUADROS = 8


def lago():
    """El agua: refleja el cielo y el sol, y sus destellos cambian. Ocho fotogramas, uno encima de otro."""
    alto = 48
    tira = []
    for f in range(CUADROS):
        l, g = Lamina(40, W, alto), math.tau * f / CUADROS
        for y in range(43):
            for x in range(W):
                v = y / 43
                onda = math.sin(x * 0.16 + y * 1.9 + g) + math.sin(x * 0.07 - y * 1.1 - g + 2)
                c = escala([rgb(c) for c in ("2f7f9c", "3f97ad", "5eb0bb", "8cc8c6", "bfe0cf", "efe6bd")], v * 0.92 + 0.05 * onda, x, y)
                ancho = 5 + (43 - y) * 0.34
                if abs(x - 92 + 3 * math.sin(y * 0.7 + g)) < ancho and math.sin(x * 0.5 + y * 2.3 + 2 * g) + math.sin(x * 0.23 - y + g) > 0.55:
                    c = rgb("fff7d6")
                elif onda > 1.72:
                    c = rgb("d6f0e2")
                l.pon(x, y, c)
        tira.append(l.imagen())
    return tira


# --- Tu Parcela: la casa, el huerto y los campos, a media mañana ------------------------------------------------------------
TEJA = tuple(rgb(c) for c in ("8e3b2c", "b04d36", "cc6a48", "e08a62"))
CAL = tuple(rgb(c) for c in ("cfc9c0", "e9e3d6", "faf6ea"))
MADERA = tuple(rgb(c) for c in ("5f4029", "855b38", "ab7a4c"))
VERDES = [rgb(c) for c in ("3f8434", "579c3a", "74b648", "95cc5a", "b9de74")]
ROSAS = [rgb(c) for c in ("f4a7c0", "fbd0dc", "e8799f", "fff3f4")]
JARDIN = [rgb(c) for c in ("f6f2ea", "ffd451", "ec6f8f", "9a86ea", "ff9a4d", "f4a7c0")]


def caja(l, x0, y0, x1, y1, c):
    for x in range(x0, x1):
        for y in range(y0, y1):
            l.pon(x, y, c(x, y) if callable(c) else c)


def tejado(l, x0, x1, y0, alto, entra):
    """A dos aguas visto de lado: filas de tejas que se estrechan hacia la cumbrera."""
    for j in range(alto):
        d = entra * j / alto
        for x in range(round(x0 + d), round(x1 - d)):
            fila, paso = j % 4, (x + j // 4 * 3) % 6
            l.pon(x, y0 + j, TEJA[0] if fila == 0 else TEJA[3] if paso == 1 and fila == 2 else TEJA[1] if paso == 5 else TEJA[2])
    for x in range(round(x0 + entra) - 1, round(x1 - entra) + 1):
        l.pon(x, y0 + alto, TEJA[3])
        l.pon(x, y0 + alto - 1, TEJA[1])


def ventana(l, x, y, w=8, h=9):
    caja(l, x - 1, y - 1, x + w + 1, y + h + 1, MADERA[1])
    caja(l, x, y, x + w, y + h, lambda i, j: rgb("dff3fa") if (i - x) + (j - y) in (7, 8, 12) else rgb("8cc6de") if j - y > h // 2 else rgb("6fb0cf"))
    caja(l, x + w // 2, y, x + w // 2 + 1, y + h, MADERA[1])
    caja(l, x, y + h // 2, x + w, y + h // 2 + 1, MADERA[1])
    for i in (x - 4, x + w + 1):  # contraventanas
        caja(l, i, y - 1, i + 3, y + h + 1, lambda a, b: rgb("3f7f6e") if (b - y) % 3 else rgb("2f6457"))
    caja(l, x - 2, y - 4, x + w + 2, y - 1, MADERA[0])
    for i in range(x - 2, x + w + 2):
        l.pon(i, y - 1, VERDES[l.azar.randrange(1, 4)])
        if l.azar.random() < 0.6:
            l.pon(i, y, l.azar.choice(JARDIN))


def arbol_redondo(l, x, y, tronco, r, tonos):
    caja(l, x - 2, y, x + 2, y + tronco + 4, lambda i, j: MADERA[0] if i < x else MADERA[1])
    bolas = [(x + l.azar.uniform(-0.7, 0.7) * r, y + tronco + r * l.azar.uniform(0.5, 1.5), r * l.azar.uniform(0.45, 0.7)) for _ in range(9)] + [(x, y + tronco + r, r * 0.85)]
    for j in range(round(y + tronco - 2), round(y + tronco + 2.6 * r)):
        for i in range(round(x - 1.7 * r), round(x + 1.7 * r)):
            d = min(math.hypot(i - bx, j - by) - br for bx, by, br in bolas)
            if d <= 0 and not (d > -1.2 and l.azar.random() < 0.3):
                luz = min(math.hypot(i - 3 - bx, j - 3 - by) - br for bx, by, br in bolas)
                l.pon(i, j, escala(tonos, 0.75 - luz * -0.03 - (0.55 if luz > -2 and j < y + tronco + r else 0) + 0.3 * (l.azar.random() - 0.5), i, j))


def parcela():
    fondo = cielo([rgb(c) for c in ("e9f6f2", "cfeaf3", "aedcf1", "8dcdee", "70bce8", "5aabe0")])
    nube = nubes(8, ((34, 79, 42), (80, 95, 30), (114, 77, 36)), (rgb("ffffff"), rgb("edf4f8"), rgb("cbdfea")))

    lejos = Lamina(21)
    for semilla, base, alto, tonos in ((3, 52, 20, ("9cc7c9", "a9d2cb")), (6, 47, 16, ("7fb79a", "92c79c"))):
        for x in range(W):
            for y in range(round(base + alto * monte(x, semilla, 60, 2, False))):
                lejos.pon(x, y, escala([rgb(c) for c in tonos], (y - 44) / 20, x, y))

    # Campos labrados, en bandas que siguen la loma.
    campos = Lamina(22)
    alto = lambda x: 46 + 9 * math.sin(x * 0.028 + 0.5) + 2 * monte(x, 9, 20, 2, False)
    cultivos = [tuple(rgb(c) for c in q) for q in (("8fbf55", "a5cf66"), ("e2c565", "efd67c"), ("6fae4a", "82bd57"), ("a88fd0", "bda6df"), ("9ccb5e", "b2da74"))]
    for x in range(W):
        for y in range(round(alto(x))):
            k = int((x + (alto(x) - y) * 1.6 * (1 if x < 72 else -1)) / 25) % 5
            a, b = cultivos[k]
            campos.pon(x, y, b if (y + x // 9) % 3 == 0 else a)
            if abs((x + (alto(x) - y) * 1.6 * (1 if x < 72 else -1)) % 25) < 1.3:
                campos.pon(x, y, VERDES[0])
    for _ in range(26):
        x = campos.azar.randrange(W)
        arbol_redondo(campos, x, round(alto(x)) - 2, 1, campos.azar.uniform(2, 3.4), [rgb(c) for c in ("3d7f42", "549447", "74ad55")])
    # El molino, lejos; sus aspas van aparte y giran.
    caja(campos, 29, 54, 38, 72, lambda x, y: CAL[2] if x > 34 else CAL[1] if x > 31 else CAL[0])
    for j in range(7):
        caja(campos, 28 + j // 2 + (j > 4), 72 + j, 39 - j // 2 - (j > 4), 73 + j, TEJA[2] if j % 2 else TEJA[1])
    caja(campos, 32, 54, 35, 59, MADERA[0])
    campos.pon(33, 64, MADERA[0])

    casa = Lamina(23)
    for x in range(W):
        for y in range(round(31 + 6 * (abs(x - 72) / 72) ** 2)):
            casa.pon(x, y, escala(VERDES, 0.45 + 0.4 * monte(x + y * 3, 8, 9, 3, False), x, y))
            if abs(x - 72) < 7 + (31 - y) * 0.35:  # la senda llega hasta la puerta
                casa.pon(x, y, rgb("c9b891") if y % 4 == 0 or (x + y // 4 % 2 * 4) % 8 == 0 else rgb("eadfbd"))
    arbol_redondo(casa, 113, 30, 16, 15, [rgb(c) for c in ("c95f86", "e889a8", "f6b3c8", "fdd9e2")])
    arbol_redondo(casa, 24, 30, 8, 9, [rgb(c) for c in ("2f6f38", "4a8f3f", "6fb04c", "95c95f")])
    caja(casa, 48, 30, 97, 54, lambda x, y: CAL[0] if y > 50 or x < 50 else CAL[1] if (x * 7 + y * 13) % 29 == 0 or x < 53 else CAL[2])
    caja(casa, 48, 30, 97, 33, lambda x, y: rgb("a39a8d") if (x // 5 + y // 2) % 2 else rgb("8b8377"))
    for x in (48, 95):
        caja(casa, x, 33, x + 2, 54, MADERA[1])
    caja(casa, 85, 66, 91, 84, lambda x, y: rgb("a65a44") if (x + y // 2 * 3) % 5 else rgb("7d3f30"))  # chimenea
    caja(casa, 84, 83, 92, 85, rgb("6c5b50"))
    tejado(casa, 43, 102, 53, 24, 11)
    for j in range(13):  # buhardilla
        caja(casa, 66 + j // 2, 60 + j, 79 - j // 2, 61 + j, CAL[2] if j < 8 else TEJA[2])
    for j in range(9):
        caja(casa, 63 + j, 66 + j, 67 + j, 68 + j, TEJA[1])
        caja(casa, 78 - j, 66 + j, 82 - j, 68 + j, TEJA[2])
    caja(casa, 70, 61, 75, 67, lambda x, y: MADERA[1] if x == 72 else rgb("8cc6de"))
    caja(casa, 66, 31, 79, 50, MADERA[0])  # puerta, con arco
    caja(casa, 67, 31, 78, 49, lambda x, y: MADERA[1] if (x - 67) % 3 == 0 else MADERA[2])
    for x, y in ((66, 49), (66, 48), (78, 49), (78, 48), (67, 49), (77, 49)):
        casa.pon(x, y, CAL[2])
    caja(casa, 75, 39, 77, 41, rgb("f2cf5b"))
    ventana(casa, 54, 38)
    ventana(casa, 84, 38)
    for i in range(190):  # el rosal que sube por la esquina y cruza sobre la puerta
        q = casa.azar.random()
        x, y = (47 + casa.azar.uniform(-2, 4), 31 + 24 * q * 1.3) if i < 70 else (50 + 34 * q, 52 + 2.4 * math.sin(q * 9) + casa.azar.uniform(-1.5, 2))
        casa.pon(x, y, VERDES[casa.azar.randrange(0, 3)] if casa.azar.random() < 0.62 else casa.azar.choice(ROSAS[:3]))

    cerca = Lamina(24)
    suelo = lambda x: round(24 + 7 * (abs(x - 72) / 72) ** 2)
    senda = lambda y: 9 + (30 - y) * 0.42
    for x in range(W):
        for y in range(suelo(x)):
            c = escala(VERDES, y / 40 + 0.5 * monte(x + y * 3, 12, 11, 3, False), x, y)
            if abs(x - 72) < senda(y):
                junta = (y % 6 == 0) or (x + (y // 6 % 2) * 5) % 10 == 0
                c = rgb("b7a884") if junta else escala([rgb(q) for q in ("d8c9a2", "e9dcb8", "f5ecd0")], 0.5 * monte(x + y, 14, 6, 2, False) + y / 48, x, y)
            cerca.pon(x, y, c)
    for lado in (-1, 1):  # arriates junto a la senda y huerto a un lado
        for y in range(2, 23):
            for k in range(3, 9):
                x = round(72 + lado * (senda(y) + k))
                if cerca.azar.random() < 0.5:
                    cerca.pon(x, y, VERDES[cerca.azar.randrange(0, 2)] if cerca.azar.random() < 0.5 else cerca.azar.choice(JARDIN))
    for fila in range(3):
        y = 6 + fila * 5
        for x in range(112 - fila, 140):
            caja(cerca, x, y, x + 1, y + 2, rgb("7a5334") if x % 2 else rgb("8d6340"))
        for x in range(113 - fila, 140, 7):
            if fila == 1:
                caja(cerca, x, y + 2, x + 4, y + 5, lambda i, j: rgb("e8862e") if (i - x) % 2 else rgb("f5a04a"))
                cerca.pon(x + 2, y + 5, VERDES[0])
            else:
                for i, j in ((0, 2), (1, 3), (2, 4), (3, 3), (4, 2), (2, 2), (2, 3)):
                    cerca.pon(x + i, y + j, VERDES[1 + (i + j) % 3])
    for x in range(0, W):  # valla blanca, con la puerta abierta
        if abs(x - 72) < senda(24) + 5:
            continue
        b = suelo(x) - 2
        if x % 6 < 4:
            caja(cerca, x, b, x + 1, b + 12 + (x % 6 in (1, 2)), rgb("fbf8f0") if x % 6 > 0 else rgb("cfd0cc"))
        for j in (3, 8):
            cerca.pon(x, b + j, rgb("e2e1da"))
    for x in (52, 89):
        caja(cerca, x, 22, x + 3, 38, lambda i, j: rgb("fdfbf4") if i > x else rgb("cfd0cc"))
        caja(cerca, x - 1, 38, x + 4, 40, rgb("fdfbf4"))
    caja(cerca, 103, 18, 105, 32, MADERA[1])  # el buzón
    caja(cerca, 99, 32, 109, 39, lambda x, y: rgb("3f78b5") if y > 33 else rgb("2f5c90"))
    caja(cerca, 101, 39, 107, 40, rgb("5a93cc"))
    caja(cerca, 109, 35, 110, 41, rgb("d8433a"))
    hierba(cerca, 0, 44, lambda x: suelo(x) - 3, VERDES[1:4], (2, 5), JARDIN)
    hierba(cerca, 100, W, lambda x: suelo(x) - 3, VERDES[1:4], (2, 5), JARDIN)

    frente = Lamina(25)
    for x0, x1 in ((0, 32), (W - 32, W)):
        for x in range(x0, x1):
            fuera = min(x, W - 1 - x)
            for y in range(round(15 - fuera * 0.36 + 5 * monte(x, 31, 6, 2, False))):
                frente.pon(x, y, escala([rgb(c) for c in ("2f6f38", "45883c", "66a84a", "8cc25c")], y / 18 + 0.35 * monte(x * 3 + y * 5, 7, 5, 2, False), x, y))
        for _ in range(26):
            x = frente.azar.randrange(x0, x1)
            y, c = frente.azar.uniform(2, 15 - min(x, W - 1 - x) * 0.3), frente.azar.choice(JARDIN)
            for i, j in ((0, 1), (1, 0), (-1, 0), (0, -1)):
                frente.pon(x + i, y + j, c)
            frente.pon(x, y, rgb("ffe27a"))
    guirnalda(frente, 4.15, 0.8, [rgb(c) for c in ("2f6f38", "45883c", "66a84a", "8cc25c")], ROSAS, 0.1)
    return [("cielo", fondo, -1.2), ("lejos", lejos, -0.6), ("campos", campos, -0.1), ("aspas", aspas(), -0.05, 17, 48), ("humo", humo(), 0.55, 80, 82), ("casa", casa, 0.6), ("cerca", cerca, 1.45), ("frente", frente, 2.2)], nube


def aspas():
    """Las del molino: cuatro, que se repiten cada cuarto de vuelta."""
    tira = []
    for f in range(CUADROS):
        l, g = Lamina(50, 32, 32), -math.pi / 2 * f / CUADROS + 0.3
        for x in range(32):
            for y in range(32):
                u, v = x - 16, y - 16
                for k in range(4):
                    a = g + k * math.pi / 2
                    s, t = u * math.cos(a) + v * math.sin(a), -u * math.sin(a) + v * math.cos(a)
                    if 0 <= s < 14.5 and -0.7 <= t < 0.7:
                        l.pon(x, y, MADERA[0])
                    elif 4 <= s < 14 and 0.7 <= t < 4:
                        l.pon(x, y, rgb("f6f1e2") if (round(s) % 4) else rgb("c9b893"))
        tira.append(l.imagen())
    return tira


def humo():
    """Bocanadas que suben de la chimenea, se abren y se deshacen."""
    tira = []
    for f in range(CUADROS):
        l = Lamina(60, 32, 48)
        for k in range(4):
            q = (k + f / CUADROS) / 4
            cx, cy, r = 8 + 9 * q + 2.5 * math.sin(q * 7), 1 + 40 * q, 1.6 + 4.6 * q
            for x in range(32):
                for y in range(48):
                    d = math.hypot(x - cx, (y - cy) * 1.1) - r
                    if d < 0 and trama(x, y) > q * 1.6 - 0.8:
                        l.pon(x, y, rgb("ffffff") if x - cx + y - cy > 0 else rgb("dfe6ea"))
        tira.append(l.imagen())
    return tira


# --- El modelo -----------------------------------------------------------------------------------------------------------
def recorte(x, y):
    """Lo que puede asomar por el arco: fuera de ahí las láminas se verían por encima de la piedra."""
    X, Y = (x + 0.5) / B - 4.5, (y + 0.5) / B + 0.5
    return abs(X) < 4.5 if Y <= CENTRO else math.hypot(X, Y - CENTRO) < 5.1


def guardar(nombre, capas, detras):
    """Un modelo con todas sus láminas. `detras`: las que se ven por el otro lado, con su sitio."""
    carpeta = RES / "textures/item/portal"
    carpeta.mkdir(parents=True, exist_ok=True)
    tex, elem, alturas = {}, [], {}
    for clave, l, z, *sitio in capas:
        tira = l if isinstance(l, list) else [l.imagen()]
        for k, im in enumerate(tira):
            p = np.array(im)
            for j in range(im.height):
                for i in range(im.width):
                    if not nombre.endswith("_nubes") and im.width == W and not recorte(i, im.height - 1 - j):
                        p[j, i, 3] = 0
            tira[k] = Image.fromarray(p)
        w, h = tira[0].size
        o = Image.new("RGBA", (w, h * len(tira)))
        for k, im in enumerate(tira):
            o.paste(im, (0, k * h))
        f = carpeta / f"{nombre}_{clave}.png"
        o.save(f, optimize=True)
        meta = Path(f"{f}.mcmeta")
        if len(tira) > 1:
            meta.write_text(json.dumps({"animation": {"frametime": 5, "width": w, "height": h}}) + "\n")
        else:
            meta.unlink(missing_ok=True)
        tex[clave], alturas[clave] = f"calvoscraft:item/portal/{f.stem}", (w, h, *(sitio or ((W - w) / 2, 0)))
    k = 16 / E
    for lista, cara in ((((c, z) for c, _, z, *_ in capas), "south"), (detras, "north")):
        for clave, z in lista:
            w, h, x, y = alturas[clave]
            u = lambda v: round(8 + (v / B - 4.5) * k, 3)
            zz = round(8 + z * 0.87 * k, 3)  # algo más juntas: el arco tiene menos fondo
            elem.append({"shade": False, "from": [u(x), u(y), zz], "to": [u(x + w), u(y + h), zz], "faces": {cara: {"uv": [0, 0, 16, 16], "texture": f"#{clave}"}}})
    tex["particle"] = next(iter(tex.values()))
    for donde, que in (("models/item", {"textures": tex, "elements": elem}), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/portal/{nombre}"}})):
        f = RES / f"{donde}/portal/{nombre}.json"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(que, separators=(",", ":")) + "\n")


def compuesta(capas, nube, corre=0, parar=0.0):
    """Muestra: cómo se ve de frente o, con `parar`, desde un lado."""
    o = Image.new("RGBA", (W, H))
    for clave, l, z, *sitio in capas:
        im = l[0] if isinstance(l, list) else l.imagen()
        x, y = sitio or (0, 0)
        q = Image.new("RGBA", (W, H))
        q.paste(im, (round(x + z * parar), H - y - im.height))
        o.alpha_composite(q)
        if clave == "cielo":
            q = Image.new("RGBA", (W, H))
            q.paste(nube.imagen(), (corre, 0))
            o.alpha_composite(q)
    p = np.array(o)
    for j in range(H):
        for i in range(W):
            X, Y = (i + 0.5) / B - 4.5, (H - 1 - j + 0.5) / B + 0.5
            if not (abs(X) < 3.5 if Y <= CENTRO else math.hypot(X, Y - CENTRO) < 4):
                p[j, i] = p[j, i] // 4 + np.array((90, 90, 90, 0), np.uint8)
                p[j, i, 3] = 255
    return Image.fromarray(p)


def main():
    o = Image.new("RGB", (W * 10, H * 10))
    for n, (nombre, (capas, nube), detras) in enumerate((("salvaje", salvaje(), (("cielo", -1.3), ("lejos", -1.55), ("lomas", -1.8), ("cerca", -2.1))), ("parcela", parcela(), (("cielo", -1.3), ("lejos", -1.5), ("campos", -1.7), ("casa", -1.9), ("cerca", -2.1))))):
        for m, par in enumerate((0, 14)):
            o.paste(compuesta(capas, nube, 0, par).convert("RGB").resize((W * 5, H * 5), Image.NEAREST), (m * W * 5, n * H * 5))
        guardar(nombre, capas, detras)
        guardar(f"{nombre}_nubes", [("nubes", nube, 0)], ())
    if len(sys.argv) > 1:
        o.save(sys.argv[1], quality=90)


if __name__ == "__main__":
    main()
