#!/usr/bin/env python3
"""Dibuja el atril con el escudo que protege una base del mundo libre, y sus torretas.

  python3 generar_atril.py

El escudo va apoyado en el atril y mira al norte. La versión de Bedrock sale de este mismo modelo, con generar_bedrock.py.
"""
import json
import math

import numpy as np
from PIL import Image

from modelador import RES, Modelo, azar, liso, mezcla, por
from retrato_ivy import Foto

PIZARRA, PIZARRA2 = (74, 76, 86), (54, 56, 66)
COBRE, COBRE2 = (214, 122, 84), (158, 80, 54)
ROBLE, ROBLE2 = (92, 62, 36), (62, 41, 24)
ORO, ORO2, ORO3 = (250, 204, 84), (196, 138, 40), (255, 236, 160)
AZUL, AZUL2, AZUL3 = (43, 92, 158), (28, 63, 117), (74, 132, 206)  # el azul marino de los menús

INCLINA = 14  # grados que se echa atrás el escudo
CAIDO = 11  # y lo que se tuerce cuando lo han pirateado
PIE = (0, 8.4, -2.6)  # donde apoya, y alrededor de donde se inclina
BAJO, ALTO, MEDIO = 8.4, 23.6, 6.5  # del pico al borde de arriba, y la mitad del ancho


def ancho(y):
    """La mitad del ancho del escudo a esa altura: recto arriba y en punta abajo."""
    t = (y - BAJO) / (ALTO - BAJO)
    return MEDIO if t > 0.6 else MEDIO * math.sin(t / 0.6 * math.pi / 2) ** 0.72


def metal(claro, oscuro):
    def f(p):
        k = 1.1 if p.j == 0 or p.i == 0 else 1.0
        return oscuro if p.j == p.h - 1 or p.i == p.w - 1 else por(claro, k - 0.07 * azar(p.i, p.j, p.cara))
    return f


def madera(p):
    """Veta a lo alto."""
    c = mezcla(ROBLE, ROBLE2, 0.75 * azar(p.cara, round(p.lado * 1.5)) ** 2)
    return por(c, (0.86 if p.borde else 1) * (0.95 + 0.1 * azar(p.cara, p.i, p.j)))


def losa(p):
    """Sillares de pizarra con su junta."""
    junta = p.cara in ("up", "down") and (p.i % 14 == 13 or p.j % 14 == 13)
    c = PIZARRA2 if junta else mezcla(PIZARRA, PIZARRA2, 0.5 * azar(p.cara, p.i // 2, p.j // 2))
    return por(c, 1.12 if p.cara != "up" and p.j == 0 else 1)


def canto(p):
    """El marco dorado, con la luz arriba a la izquierda."""
    if p.cara == "south":
        return madera(p)
    if p.cara != "north":
        return por(ORO2, 0.92 + 0.12 * azar(p.cara, p.i, p.j))
    return mezcla(ORO3, ORO2, 0.2 + 0.4 * (p.x + MEDIO) / (2 * MEDIO) + 0.4 * (ALTO - p.y) / (ALTO - BAJO))


def campo(p):
    """Azul partido en dos mitades, con un filo claro en el centro."""
    if p.cara != "north":
        return AZUL2
    c = AZUL if p.x < 0 else AZUL2
    c = mezcla(c, AZUL3, max(0, (p.y - BAJO) / (ALTO - BAJO) - 0.45) * 0.6)
    return por(c, 0.97 + 0.06 * azar(p.i, p.j, p.x > 0))


def quemado(pinta):
    """Sin color ni brillo, con hollín."""
    def f(p):
        c = pinta(p) if callable(pinta) else pinta
        g = sum(c) / 3
        return por(mezcla(c, (g, g, g), 0.7), 0.3 + 0.25 * azar(p.cara, p.i // 2, p.j // 2))
    return f


def escudo(m, roto=False):
    """Activo, brilla un poco. Pirateado, se queda apagado y torcido."""
    def pieza(x0, y0, z0, x1, y1, z1, pinta, luz=8):
        m.caja(x0, y0, z0, x1, y1, z1, quemado(pinta) if roto else pinta, (INCLINA, 0, CAIDO if roto else 0), PIE, luz=0 if roto else luz)

    def silueta(encoge, z0, z1, pinta):
        """Filas de medio píxel; las que miden lo mismo van en una sola caja."""
        filas, y = [], BAJO + encoge * 1.5
        while y < ALTO - encoge - 0.01:
            w = round((ancho(min(ALTO, y + 0.25)) - encoge) * 2) / 2
            if w > 0:
                if filas and filas[-1][2] == w:
                    filas[-1][1] = min(y + 0.5, ALTO - encoge)
                else:
                    filas.append([y, min(y + 0.5, ALTO - encoge), w])
            y += 0.5
        for y0, y1, w in filas:
            pieza(-w, y0, z0, w, y1, z1, pinta)

    z = PIE[2]
    silueta(0, z - 1, z, canto)
    silueta(1.2, z - 1.6, z - 0.95, campo)
    # La corona de CalvosCraft, en relieve.
    f = z - 1.6
    pieza(-3.5, 15, f - 0.6, 3.5, 16.5, f, metal(ORO, ORO2), luz=13)
    for x, w, alto in ((-3.5, 1.5, 19), (-0.75, 1.5, 20), (2, 1.5, 19)):
        pieza(x, 16.5, f - 0.6, x + w, alto, f, metal(ORO, ORO2), luz=13)
    pieza(-2, 16.5, f - 0.45, 2, 17.5, f, metal(ORO, ORO2), luz=13)
    pieza(-0.5, 15.25, f - 0.85, 0.5, 16.25, f - 0.6, (226, 74, 92), luz=13)


def atril(roto=False):
    m = Modelo("atril_roto" if roto else "atril", (0, 0, 0), detalle=2)
    m.caja(-7, 0, -7, 7, 2, 7, losa)
    m.caja(-5.5, 2, -5.5, 5.5, 3.5, 5.5, liso(PIZARRA2, 0.06, 1.12))
    for x in (-7.25, 5.25):
        for z in (-7.25, 5.25):
            m.caja(x, 0, z, x + 2, 2.4, z + 2, metal(COBRE, COBRE2))
    # El pie.
    m.caja(-2, 3.5, -1, 2, 13, 3, madera)
    m.caja(-2.6, 3.5, -1.6, 2.6, 4.75, 3.6, metal(COBRE, COBRE2))
    # El tablero donde se apoya, con su repisa y dos topes para que no resbale.
    giro = (INCLINA, 0, 0)
    m.caja(-3, 7.6, -2.55, 3, 19, -1.3, madera, giro, PIE)
    m.caja(-5.5, 7.1, -5.4, 5.5, 8.4, -1.3, madera, giro, PIE)
    m.caja(-5.6, 7, -5.6, 5.6, 8.5, -5.2, metal(COBRE, COBRE2), giro, PIE)
    for x in (-5.6, 4.1):
        m.caja(x, 8.4, -5.6, x + 1.5, 10.2, -4.4, metal(COBRE, COBRE2), giro, PIE)
    escudo(m, roto)
    return m


HIERRO, HIERRO2 = (206, 212, 222), (140, 148, 162)


def torreta():
    """El pie de la torreta. No se mueve."""
    m = Modelo("torreta", (0, 0, 0), detalle=2)
    m.caja(-7, 0, -7, 7, 2, 7, losa)
    m.caja(-5.5, 2, -5.5, 5.5, 3.5, 5.5, liso(PIZARRA2, 0.06, 1.12))
    for x in (-7.25, 5.25):
        for z in (-7.25, 5.25):
            m.caja(x, 0, z, x + 2, 2.4, z + 2, metal(COBRE, COBRE2))
    m.caja(-2.5, 3.5, -2.5, 2.5, 9, 2.5, madera)
    m.caja(-3.1, 3.5, -3.1, 3.1, 4.75, 3.1, metal(COBRE, COBRE2))
    # Tornapuntas.
    for x in (-1, 1):
        m.caja(x * 3.6 - 0.75, 3.6, -0.75, x * 3.6 + 0.75, 9.2, 0.75, madera, (0, 0, x * 24))
    m.caja(-4, 9, -4, 4, 10.25, 4, metal(COBRE, COBRE2))
    return m


def ballesta():
    """Lo que gira. El eje es el del pie, a la altura de los pernos, y apunta al norte."""
    m = Modelo("ballesta", (0, 14, 0), detalle=2)
    m.caja(-3, 10.25, -3, 3, 11.5, 3, madera)
    for x in (-3.6, 2.1):
        m.caja(x, 11, -1.75, x + 1.5, 15.5, 1.75, madera)
    # La cureña, con el canal de la flecha.
    m.caja(-1.6, 12.8, -9, 1.6, 15, 8, madera)
    m.caja(-0.5, 15, -8.5, 0.5, 15.05, 7, ROBLE2, caras=("up",))
    m.caja(-1.9, 12.5, 7, 1.9, 15.4, 8.5, metal(COBRE, COBRE2))
    m.caja(-0.9, 10.2, 5.4, 0.9, 12.8, 6.6, madera, (-18, 0, 0))
    # El arco: dos tramos por lado, cada vez más hacia atrás.
    m.caja(-2.2, 12.9, -8.7, 2.2, 15.1, -6.9, metal(COBRE, COBRE2))
    acero = metal(HIERRO, HIERRO2)
    m.par(1.8, 13.3, -8.4, 7, 14.7, -7.2, acero, (0, -18, 0), (1.8, 14, -7.8))
    m.par(6.4, 13.4, -6.7, 10.8, 14.6, -5.7, acero, (0, -36, 0), (6.4, 14, -6.2))
    # La cuerda, tensa hasta el seguro.
    x, z = 9.8, -3.7
    fin = 3.2
    largo, giro = math.hypot(x, fin - z), math.degrees(math.atan2(fin - z, x))
    m.par(x / 2 - largo / 2, 15.05, (z + fin) / 2 - 0.15, x / 2 + largo / 2, 15.35, (z + fin) / 2 + 0.15, (236, 230, 214), (0, giro, 0))
    m.caja(-0.8, 15, 3, 0.8, 16.2, 4.2, metal(COBRE, COBRE2))
    # La flecha.
    m.caja(-0.3, 15.1, -9.6, 0.3, 15.7, 3, (168, 128, 78))
    m.caja(-0.8, 14.9, -11.4, 0.8, 15.9, -9.6, acero)
    m.caja(-0.4, 15.1, -12.4, 0.4, 15.7, -11.4, acero)
    m.caja(-1, 15.3, 0.6, 1, 15.5, 2.8, (240, 240, 240))
    m.caja(-0.1, 15.5, 0.6, 0.1, 16.5, 2.8, (240, 240, 240))
    # El escudo del atril, en pequeño, a los lados.
    for lado in (-1, 1):
        x = lado * 4.05
        for (y0, y1, w) in ((10.6, 14.6, 2.6), (9.6, 10.6, 2.1), (8.8, 9.6, 1.4), (8.2, 8.8, 0.7)):
            a, b = sorted((x, x + lado * 0.6))
            m.caja(a, y0, -w, b, y1, w, metal(ORO, ORO2))
            if w > 1:
                a, b = sorted((x + lado * 0.5, x + lado * 0.9))
                m.caja(a, y0 + (0.4 if w == 1.4 else 0), -w + 0.6, b, y1 - (0.6 if y1 == 14.6 else 0), w - 0.6, AZUL)
        a, b = sorted((x + lado * 0.8, x + lado * 1.2))
        m.caja(a, 11, -1.2, b, 11.8, 1.2, ORO, luz=5)
        for z0 in (-1.2, -0.3, 0.6):
            m.caja(a, 11.8, z0, b, 13.2 if z0 == -0.3 else 12.8, z0 + 0.6, ORO, luz=5)
    return m


def pirata():
    """El aparato para piratear una base: una caja con antena y los cuatro colores de la prueba. Solo se usa para su icono."""
    m = Modelo("pirata", (0, 0, 0), detalle=2)
    m.caja(-5, 0, -1.6, 5, 14, 1.6, liso(PIZARRA2, 0.06))
    m.caja(-5.5, 0, -1.9, 5.5, 1.4, 1.9, metal(COBRE, COBRE2))
    m.caja(-5.5, 12.6, -1.9, 5.5, 14, 1.9, metal(COBRE, COBRE2))
    m.caja(-3.8, 7.4, -2, 3.8, 11.6, -1.5, (18, 40, 34))
    for x, alto in ((-3, 1.2), (-1.4, 2.6), (0.2, 1.8), (1.8, 3)):
        m.caja(x, 8, -2.2, x + 1, 8 + alto, -1.9, (96, 230, 150), luz=8)
    for x, y, c in ((-3.8, 4.7, (232, 74, 68)), (0.4, 4.7, (108, 194, 84)), (-3.8, 2, (72, 122, 232)), (0.4, 2, (250, 204, 84))):
        m.caja(x, y, -2.5, x + 3.4, y + 2.2, -1.5, c)
    m.caja(2.6, 14, -0.5, 3.6, 19, 0.5, metal(HIERRO, HIERRO2))
    m.caja(2.1, 19, -1, 4.1, 21, 1, (232, 74, 68), luz=10)
    return m


def icono(nombre, *piezas):
    """El dibujo para la armería: los modelos ya escritos, fotografiados. El suelo de cada uno está en su centro."""
    f = Foto(256, 38, -99, math.radians(32), -math.radians(20))
    for pieza, alto in piezas:
        f.modelo(f"base/{pieza}", np.array([0, alto, 0.0]))
    im = f.revelar()
    im = im.crop(im.getbbox())
    lienzo = Image.new("RGBA", (max(im.size),) * 2)
    lienzo.paste(im, ((lienzo.width - im.width) // 2, (lienzo.height - im.height) // 2))
    lienzo.resize((64, 64), Image.Resampling.LANCZOS).save(RES / f"textures/item/base/{nombre}.png")
    (RES / f"models/item/base/{nombre}.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"calvoscraft:item/base/{nombre}"}}))
    (RES / f"items/base/{nombre}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/base/{nombre}"}}))


def en_mano(nombre, giro, *piezas):
    """El objeto del inventario: el icono en los huecos y, en la mano, la pieza entera. El escudo, de cara a quien lo lleva. Cada pieza va con lo alto que está su suelo."""
    ALTO, partes = 11.8, []
    for pieza, alto in piezas:
        ver = {}
        for sitio, (gx, gy), (x, y, z), e in (("thirdperson_righthand", (75, 45), (0, 2.5, 1), 0.36), ("firstperson_righthand", (0, 25 + giro), (0.8, 2, 0), 0.32)):
            sube, a = (alto - ALTO) * e, math.radians(gx)
            ver[sitio] = {"rotation": [gx, gy, 0], "translation": [x, round(y + sube * math.cos(a), 2), round(z + sube * math.sin(a), 2)], "scale": [e] * 3}
        (RES / f"models/item/base/mano_{pieza}.json").write_text(json.dumps({"parent": f"calvoscraft:item/base/{pieza}", "display": ver}))
        partes.append({"type": "minecraft:model", "model": f"calvoscraft:item/base/mano_{pieza}"})
    manos = [f"{p}_{m}hand" for p in ("firstperson", "thirdperson") for m in ("left", "right")]
    (RES / f"items/base/objeto_{nombre}.json").write_text(json.dumps({"model": {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": manos, "model": {"type": "minecraft:composite", "models": partes}}],
        "fallback": {"type": "minecraft:model", "model": f"calvoscraft:item/base/icono_{nombre}"}}}))


if __name__ == "__main__":
    for pieza in (atril(), atril(True), torreta(), ballesta()):
        print(pieza.nombre, *pieza.escribir("base"))
    icono("icono_atril", ("atril", 0))
    icono("icono_torreta", ("torreta", 0), ("ballesta", 14))
    en_mano("atril", 180, ("atril", 0))
    en_mano("torreta", 0, ("torreta", 0), ("ballesta", 14))
    pirata().escribir("base")
    icono("icono_pirata", ("pirata", 0))
    for sobra in ("textures/item/base/pirata.png", "models/item/base/pirata.json", "items/base/pirata.json"):
        (RES / sobra).unlink()
