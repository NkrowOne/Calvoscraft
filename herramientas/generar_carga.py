#!/usr/bin/env python3
"""Dibujos de la pantalla de carga del juego: la ciudad en píxeles, de día y de noche (PantallaCarga.java).

    python3 herramientas/generar_carga.py [--launcher CARPETA]

Cada archivo lleva, de arriba abajo: la ciudad del fondo, la de delante y, de noche, los grupos de ventanas
que se van encendiendo según avanza la carga. La noria va aparte porque gira. La ciudad es simétrica, con la noria en
el centro, bajo el logotipo: así queda equilibrada en cualquier pantalla y también al repetirse. La apertura de CalvosCraft Launcher
termina con la misma ciudad, en tres imágenes: su carpeta es public/img/apertura.
"""
import argparse
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image

SALIDA = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/textures/gui/carga"
ANCHO, ALTO, GRUPOS = 640, 112, 8
MITAD = ANCHO // 2
NORIA, EJE_Y, GIROS = 72, 50, 16  # El eje, en el centro y a esta altura del suelo (PantallaCarga.java)

DIA = dict(
    lejos=0x8FC1E6, lejos2=0x7FB4DE, lejosv=0xA9D2EF,
    muro=0xF3EFE6, sombra=0xD3CCC0, marco=0xE9DCC0, marco2=0xC9B993, vidrio=0x5FA9DD, vidrio2=0x8CCBF0, hueco=0x4C7FA8,
    hoja=0x57A83C, hoja2=0x3F8A2E, rosa=0xF3A9CB, rosa2=0xDC83AF, tronco=0x6B4A2C,
    teja=0xB4552F, teja2=0x8F3F22, casa=0xEFD9B4, puerta=0x7A4B27,
    hierba=0x6FB648, hierba2=0x4F9636, piedra=0xA9B0B8, piedra2=0x878F99, farol=0xFFC933, acero=0xF7F9FC, acero2=0xAEC0D4,
)
NOCHE = dict(
    lejos=0x122A56, lejos2=0x0F244C, lejosv=0x183564,
    muro=0x2B4272, sombra=0x1E3159, marco=0x314A7C, marco2=0x22386A, vidrio=0x0F2145, vidrio2=0x132A54, hueco=0x0C1B3A,
    hoja=0x1C4348, hoja2=0x15343C, rosa=0x4B3A6B, rosa2=0x3A2E58, tronco=0x1A2036,
    teja=0x3B2F57, teja2=0x2B2447, casa=0x2C3E6A, puerta=0x141F3C,
    hierba=0x12303A, hierba2=0x0D2430, piedra=0x1F3055, piedra2=0x172545, farol=0xFFC933, acero=0x5E7DB4, acero2=0x3A5488,
)
LUZ, LUZ_VIVA = 0xFFC44A, 0xFFE9A8
CABINAS = 0xFFC933, 0x7FE3FF, 0xF3A9CB, 0xF1F5FD


def rgba(color, alfa=255):
    return (color >> 16, color >> 8 & 255, color & 255, alfa)


class Lienzo:
    """Con la altura contada desde el suelo. Las ventanas se apuntan para poder encenderlas."""

    def __init__(self, tonos):
        self.t, self.a, self.ventanas = tonos, np.zeros((ALTO, ANCHO, 4), np.uint8), []

    def caja(self, x, y, w, h, tono):
        self.a[max(0, ALTO - y - h) : ALTO - y, max(0, x) : max(0, x + w)] = rgba(self.t[tono])

    def ventana(self, x, y, w, h, tono="vidrio"):
        self.caja(x, y, w, h, tono)
        self.ventanas = [v for v in self.ventanas if not (v[0] < x + w and x < v[0] + v[2] and v[1] < y + h and y < v[1] + v[3])]
        self.ventanas.append((x, y, w, h))

    def tapa(self, x, y, w, h):
        """Quita las ventanas que quedan detrás de algo dibujado después."""
        self.ventanas = [v for v in self.ventanas if not (v[0] < x + w and x < v[0] + v[2] and v[1] < y + h and y < v[1] + v[3])]


    def espejo(self):
        """Solo se dibuja la mitad izquierda: la derecha es su reflejo."""
        self.a[:, MITAD:] = self.a[:, :MITAD][:, ::-1]
        enteras = [v for v in self.ventanas if v[0] >= 0 and v[0] + v[2] <= MITAD]
        self.ventanas = enteras + [(ANCHO - x - w, y, w, h) for x, y, w, h in enteras]


def torre_jardin(c, x, ancho, pisos, azar):
    """Las torres de terrazas con plantas que hay a los dos lados de la plaza."""
    for p in range(pisos):
        mete = round(2 * math.sin(p * 0.9 + x)) + 2 + p // 5
        x0, w, y = x + mete, ancho - 2 * mete + round(1.5 * math.cos(p * 1.3)), 6 + p * 7
        c.tapa(x0 - 1, y, w + 2, 7)
        c.caja(x0, y, w, 5, "hueco")
        for v in range(x0 + 1, x0 + w - 2, 4):
            c.ventana(v, y + 1, 3, 3, "vidrio" if azar.random() < 0.6 else "vidrio2")
        c.caja(x0 - 1, y + 5, w + 2, 2, "muro")
        c.caja(x0 + w * 2 // 3, y + 5, w + 1 - w * 2 // 3, 2, "sombra")
        for h in range(x0 - 1, x0 + w + 1):
            if azar.random() < 0.38:
                c.caja(h, y + 7, 1, 1, "hoja")
            if azar.random() < 0.2:
                c.caja(h, y + 5, 1, 2, "hoja2")
    alto = 6 + pisos * 7
    for d in (3, ancho // 2 - 2, ancho - 9):
        copa(c, x + 2 + d, alto, 5, azar)


def rascacielos(c, x, azar):
    y = 6
    for ancho, alto in ((36, 42), (28, 27), (16, 14)):
        x0 = x + (36 - ancho) // 2
        c.tapa(x0, y, ancho, alto)
        c.caja(x0, y, ancho, alto, "marco")
        c.caja(x0 + ancho - 5, y, 5, alto, "marco2")
        for vy in range(y + 2, y + alto - 3, 5):
            for vx in range(x0 + 2, x0 + ancho - 3, 5):
                c.ventana(vx, vy, 3, 4, "vidrio" if azar.random() < 0.65 else "vidrio2")
        c.caja(x0 - 1, y + alto - 1, ancho + 2, 2, "muro")
        for h in range(x0, x0 + ancho):
            if azar.random() < 0.3:
                c.caja(h, y + alto + 1, 1, 1, "hoja")
        y += alto + 1
    c.caja(x + 16, y, 4, 4, "marco2")
    c.caja(x + 17, y + 4, 2, 7, "acero2")


def casa(c, x, w, h, tejado="teja"):
    c.tapa(x - 1, 5, w + 2, h + w // 2 + 2)
    c.caja(x, 5, w, h, "casa")
    c.caja(x + w - 2, 5, 2, h, "sombra")
    for i in range((w + 3) // 2):
        c.caja(x - 1 + i, 5 + h + i, w + 2 - 2 * i, 1, tejado if i % 2 else tejado + "2" if tejado == "teja" else tejado)
    c.caja(x + w // 2 - 1, 5, 3, 5, "puerta")
    c.ventana(x + 2, 5 + h - 5, 3, 3)
    c.ventana(x + w - 6, 5 + h - 5, 3, 3)


def copa(c, x, y, r, azar, tono="hoja"):
    for i in range(-r, r + 1):
        alto = round(math.sqrt(max(0, r * r - i * i)) * 0.85)
        c.caja(x + i, y, 1, max(1, alto), tono)
        if i > 0:
            c.caja(x + i, y, 1, max(1, alto // 2), tono + "2")
        if azar.random() < 0.3:
            c.caja(x + i, y + alto, 1, 1, tono)


def arbol(c, x, tronco, r, azar, tono="hoja"):
    c.caja(x, 4, 2, tronco, "tronco")
    c.tapa(x - r, 4 + tronco - 1, 2 * r + 1, r)
    copa(c, x, 4 + tronco - 1, r, azar, tono)


def ciudad_lejos(c, azar):
    x = 0
    while x < MITAD:
        w = azar.randint(12, 26)
        # Más baja en el centro, para dejar sitio al logotipo
        lado = abs(x + w / 2 - MITAD) / MITAD
        alto = round(18 + 34 * min(1, lado * 1.5) * azar.uniform(0.55, 1) + azar.randint(0, 6))
        w = min(w, MITAD - x)
        c.caja(x, 0, w, alto, "lejos" if azar.random() < 0.5 else "lejos2")
        if azar.random() < 0.4 and w > 12:
            c.caja(x + 4, alto, w - 8, 5, "lejos2")
        for vy in range(8, alto - 3, 5):
            for vx in range(x + 2, x + w - 3, 4):
                if azar.random() < 0.55:
                    c.ventana(vx, vy, 2, 2, "lejosv")
        x += w
    c.espejo()


def ciudad_cerca(c, azar):
    # La colina, con el césped de la ladera
    for x in range(MITAD):
        alto = round(9 + 7 * math.exp(-(((x - MITAD) / 95) ** 2)) + 1.5 * math.sin(x * 2 * math.pi * 6 / ANCHO))
        c.caja(x, 0, 1, alto, "hierba2")
        c.caja(x, alto - 2, 1, 2, "hierba")
    # Suben del centro a los lados. Más allá del rascacielos, solo casas y árboles: lo que corte el borde será bajo
    torre_jardin(c, 212, 28, 6, azar)
    torre_jardin(c, 158, 38, 11, azar)
    rascacielos(c, 112, azar)
    for y in range(5, EJE_Y + 1):  # Las patas de la noria
        c.caja(MITAD - round((EJE_Y - y) * 0.42) - 2, y, 2, 1, "acero")
    casa(c, 250, 17, 10)
    casa(c, 198, 13, 8)
    casa(c, 74, 18, 11)
    casa(c, 24, 16, 10)
    # La boca del túnel, en mitad de la colina
    for radio, tono, suelo in ((11.5, "piedra", 4), (7.5, "puerta", 2)):
        for x in range(MITAD - int(radio + 0.5), MITAD):
            c.caja(x, 4, 1, round(suelo + math.sqrt(max(0, radio**2 - (MITAD - 0.5 - x) ** 2))), tono)
    for x, t, r, tono in ((4, 7, 7, "hoja"), (50, 6, 6, "rosa"), (64, 7, 7, "hoja"), (102, 6, 6, "hoja"), (152, 6, 6, "rosa"),
                          (242, 7, 6, "hoja"), (276, 5, 6, "rosa"), (292, 5, 5, "hoja")):
        arbol(c, x, t, r, azar, tono)
    # La muralla, con almenas y faroles
    c.tapa(0, 0, MITAD, 6)
    c.caja(0, 0, MITAD, 5, "piedra")
    c.caja(0, 0, MITAD, 2, "piedra2")
    for x in range(-2, MITAD, 8):
        c.caja(x, 5, 4, 2, "piedra")
    for x in range(20, MITAD, 40):
        c.caja(x, 5, 1, 5, "piedra2")
        c.caja(x - 1, 10, 3, 2, "farol")
    c.espejo()


def rueda(tonos):
    """La rueda de la noria en cada postura, para que gire sin deshacer los píxeles. Tras la última, vuelve a la primera.

    El soporte va en la ciudad; las cabinas, en el código, para que no se inclinen.
    """
    y, x = np.mgrid[:NORIA, :NORIA] - (NORIA - 1) / 2
    r, borde = np.hypot(x, y), NORIA / 2 - 4
    posturas = []
    for giro in range(GIROS):
        a = np.zeros((NORIA, NORIA, 4), np.uint8)
        for i in range(6):
            d = (i + giro / GIROS) * math.pi / 6
            a[(abs(x * math.sin(d) - y * math.cos(d)) < 0.6) & (r < borde)] = rgba(tonos["acero2"])
        a[abs(r - borde * 0.55) < 0.7] = rgba(tonos["acero2"])
        a[abs(r - borde) < 1.1] = rgba(tonos["acero"])
        a[r < 4] = rgba(tonos["acero"])
        a[r < 2] = rgba(LUZ)
        posturas.append(a)
    return np.concatenate(posturas, 1)


def cabinas(rueda, luz):
    """La noria del launcher, con las cabinas puestas como en PantallaCarga.java. Una fila por cada color que ocupa el sitio del siguiente."""
    filas = []
    for fila in range(len(CABINAS)):
        a = rueda.copy()
        for giro in range(GIROS):
            for i in range(12):
                d = (i + fila + giro / GIROS) * math.pi / 6
                x, y = giro * NORIA + NORIA // 2 + math.floor(32 * math.cos(d) + 0.5), NORIA // 2 + math.floor(32 * math.sin(d) + 0.5)
                a[y : y + 4, max(giro * NORIA, x - 2) : min((giro + 1) * NORIA, x + 2)] = rgba(CABINAS[i % len(CABINAS)])
                if luz:
                    a[y : y + 4, x - 2 : x + 2, :3] = a[y : y + 4, x - 2 : x + 2, :3] * 0.75
                a[y + 1 : y + 3, x - 1 : x + 1] = rgba(LUZ_VIVA if luz else 0x4C7FA8)
        filas.append(a)
    return np.concatenate(filas)


def globo():
    """El globo aerostático de la portada, que cruza el cielo de día."""
    a = np.zeros((26, 17, 4), np.uint8)
    for y, w in enumerate((5, 9, 13, 15, 17, 17, 17, 17, 15, 15, 13, 11, 9, 7, 5)):
        for x in range((17 - w) // 2, (17 + w) // 2):
            franja = abs(x - 8) * 17 // (w * 3)
            a[y, x] = rgba((0x2FA7C9, 0xF4F7FA, 0x2FA7C9)[min(2, franja)] if y not in (6, 7) else 0xFFC933)
            if x > 8 + w // 4:
                a[y, x, :3] = a[y, x, :3] * 0.84
    a[15:20, 6] = a[15:20, 10] = rgba(0x7A5A3A)
    a[20:25, 6:11] = rgba(0x9A6A3C)
    a[20, 6:11] = rgba(0xC08A4E)
    return a


def luces(ventanas, azar):
    """Las ventanas que se encienden, repartidas al azar en grupos."""
    grupos = np.zeros((GRUPOS, ALTO, ANCHO, 4), np.uint8)
    for capa, x, y, w, h in ventanas:
        if azar.random() > (0.62 if capa else 0.4):
            continue
        g, tono = grupos[azar.randrange(GRUPOS)], LUZ_VIVA if azar.random() < 0.3 else LUZ
        g[ALTO - y - h : ALTO - y, x : x + w] = rgba(tono, 255 if capa else 120)
    return grupos


def guardar(imagen, archivo):
    imagen.quantize(128, method=Image.Quantize.FASTOCTREE).save(archivo, optimize=True)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--launcher", type=Path, metavar="CARPETA", help="public/img/apertura, en el repositorio del launcher")
    a = p.parse_args()
    SALIDA.mkdir(parents=True, exist_ok=True)
    Image.fromarray(globo()).save(SALIDA / "globo.png", optimize=True)
    for nombre, tonos in (("dia", DIA), ("noche", NOCHE)):
        azar = random.Random(26)  # El mismo dibujo en los dos
        lejos, cerca = Lienzo(tonos), Lienzo(tonos)
        ciudad_lejos(lejos, azar)
        ciudad_cerca(cerca, azar)
        capas = [lejos.a, cerca.a]
        if nombre == "noche":
            # Las de atrás que tapa la ciudad de delante no se encienden
            detras = [v for v in lejos.ventanas if not cerca.a[ALTO - v[1] - v[3] : ALTO - v[1], v[0] : v[0] + v[2], 3].any()]
            capas += list(luces([(0, *v) for v in detras] + [(1, *v) for v in cerca.ventanas], random.Random(7)))
        guardar(Image.fromarray(np.concatenate(capas)), SALIDA / f"{nombre}.png")
        noria = Image.fromarray(rueda(tonos))
        noria.save(SALIDA / f"noria_{nombre}.png", optimize=True)
        if a.launcher:
            a.launcher.mkdir(parents=True, exist_ok=True)
            for archivo, dibujo in (("lejos", lejos.a), ("noria", cabinas(np.asarray(noria), nombre == "noche")), ("cerca", cerca.a)):
                guardar(Image.fromarray(dibujo), a.launcher / f"{archivo}-{nombre}.png")


if __name__ == "__main__":
    main()
