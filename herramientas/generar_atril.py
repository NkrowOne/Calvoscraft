#!/usr/bin/env python3
"""Dibuja las torretas de las bases del mundo libre y los iconos de todo lo de las bases.

  python3 generar_atril.py

El Centinela lo hace antes esculpir_centinela.py. La versión de Bedrock sale de este mismo modelo, con generar_bedrock.py.
"""
import json
import math

import numpy as np
from PIL import Image

import esculpir_centinela
from modelador import RES, Modelo, azar, liso, mezcla, por
from retrato_ivy import Foto

PIZARRA, PIZARRA2 = (74, 76, 86), (54, 56, 66)
COBRE, COBRE2 = (214, 122, 84), (158, 80, 54)
ROBLE, ROBLE2 = (92, 62, 36), (62, 41, 24)
ORO, ORO2 = (250, 204, 84), (196, 138, 40)
AZUL = (43, 92, 158)  # el azul marino de los menús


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


def icono(nombre, *piezas, centro=0):
    """El dibujo para la armería: los modelos ya escritos, fotografiados. El suelo de cada uno está en su centro. centro: lo que hay que correrlos para que los más anchos no se corten."""
    f = Foto(256, 38, -99, math.radians(32), -math.radians(20))
    for pieza, alto in piezas:
        f.modelo(f"base/{pieza}", np.array([-centro, alto, -centro], float))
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
    for pieza in (torreta(), ballesta()):
        print(pieza.nombre, *pieza.escribir("base"))
    icono("icono_atril", ("atril", 0), ("atril_cabeza", esculpir_centinela.EJE))
    icono("icono_torreta", ("torreta", 0), ("ballesta", 14))
    # Al apuntar al Centinela, el panel de Jade enseña una de sus partes: que salga el icono entero.
    for n in esculpir_centinela.PIEZAS:
        ver = lambda m: {"type": "minecraft:model", "model": f"calvoscraft:item/base/{m}"}
        (RES / f"items/base/{n}.json").write_text(json.dumps({"model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": "gui", "model": ver("icono_atril")}], "fallback": ver(n)}}))
    en_mano("atril", 180, ("atril", 0), ("atril_cabeza", esculpir_centinela.EJE))
    en_mano("torreta", 0, ("torreta", 0), ("ballesta", 14))
    icono("icono_pirata", ("aparato", 0), centro=8)  # Lo talla esculpir_pirata.py.
