#!/usr/bin/env python3
"""Modelos de los gorros de la Calvomática, hechos con cajas de colores.

La cabeza del jugador ocupa de 1,6 a 14,4 en los tres ejes; la cara mira al norte (z pequeña).
"""
import json
import math
import random
from pathlib import Path
from PIL import Image

from modelador import pelar

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft"
COLORES = {
    "negro": (24, 26, 34), "marino": (16, 34, 72), "azul": (63, 150, 232), "cian": (120, 226, 250), "blanco": (240, 244, 250), "gris": (150, 160, 176),
    "oro": (247, 196, 58), "oro2": (214, 150, 30), "rojo": (214, 56, 60), "naranja": (240, 134, 40), "amarillo": (252, 216, 74), "pelo": (66, 42, 28),
    "pelo2": (84, 55, 36), "carey": (122, 70, 34), "agua": (150, 208, 240), "luz": (255, 236, 150),
}
ORDEN = list(COLORES)


def textura():
    rng = random.Random(7)
    im = Image.new("RGBA", (64, 64))
    for n, c in enumerate(ORDEN):
        for i in range(8):
            for j in range(8):
                k = rng.uniform(0.93, 1.05)
                im.putpixel((n % 8 * 8 + i, n // 8 * 8 + j), tuple(min(255, round(v * k)) for v in COLORES[c]) + (255,))
    ruta = RES / "textures/item/gorros.png"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    im.save(ruta, optimize=True)


def caja(x0, y0, z0, x1, y1, z1, color, eje=None, angulo=0, centro=None, luz=0):
    n = ORDEN.index(color)
    u, v = n % 8 * 2, n // 8 * 2
    r = lambda q: round(q, 3)
    e = {"from": [r(x0), r(y0), r(z0)], "to": [r(x1), r(y1), r(z1)],
         "faces": {c: {"uv": [u, v, u + 2, v + 2], "texture": "#t"} for c in ("north", "south", "east", "west", "up", "down")}}
    if eje:
        e["rotation"] = {"origin": centro or [r((x0 + x1) / 2), r((y0 + y1) / 2), r((z0 + z1) / 2)], "axis": eje, "angle": angulo}
    if luz:
        e["light_emission"] = luz
    return e


def ducha():
    l = [caja(0.6, 10.6, 0.6, 15.4, 11.8, 15.4, "blanco"), caja(0.2, 11.8, 0.2, 15.8, 15.2, 15.8, "agua"), caja(1.4, 15.2, 1.4, 14.6, 17, 14.6, "agua"), caja(3.6, 17, 3.6, 12.4, 18, 12.4, "agua")]
    for x, y in ((3, 12.6), (7.4, 13.6), (11.8, 12.4)):
        l += [caja(x, y, 0, x + 1.3, y + 1.3, 16, "blanco"), caja(0, y, x, 16, y + 1.3, x + 1.3, "blanco")]
    for x, z in ((5, 5), (10, 7), (6.5, 10.5)):
        l.append(caja(x, 17, z, x + 1.3, 18.2, z + 1.3, "blanco"))
    return l


def pato():
    return [
        caja(4.6, 14.4, 4.4, 11.4, 18.4, 12.6, "amarillo"), caja(5.6, 18.4, 5.4, 10.4, 19.2, 11, "amarillo"), caja(6, 17, 12.6, 10, 19.4, 13.8, "amarillo"),
        caja(3.8, 15.6, 6, 4.6, 18, 11.4, "naranja"), caja(11.4, 15.6, 6, 12.2, 18, 11.4, "naranja"),
        caja(5.6, 19, 3, 10.4, 23.4, 7.8, "amarillo"), caja(6.4, 20, 1, 9.6, 21, 3, "naranja"),
        caja(5.4, 21.2, 3.8, 5.7, 22.3, 4.9, "negro"), caja(10.3, 21.2, 3.8, 10.6, 22.3, 4.9, "negro"), caja(7.4, 23.4, 5, 8.6, 24.4, 6.2, "amarillo"),
    ]


def peine():
    c = [8, 15, 8]
    l = [caja(1.6, 20.6, 7.4, 14.4, 22.6, 8.6, "carey", "z", 22.5, c)]
    l += [caja(1.8 + i * 1.18, 14.6, 7.6, 2.5 + i * 1.18, 20.6, 8.4, "carey", "z", 22.5, c) for i in range(11)]
    return l


def gafas():
    l = [caja(0.9, 9, 0.9, 15.1, 10, 1.5, "negro")]
    for x in (1.8, 8.9):
        l += [caja(x, 6, 0.7, x + 5.3, 9.4, 1.5, "negro"), caja(x + 0.7, 8.1, 0.6, x + 2.4, 8.8, 0.7, "cian"), caja(x + 0.7, 7.4, 0.6, x + 1.4, 8.1, 0.7, "cian")]
    l += [caja(0.9, 9, 1.5, 1.5, 9.9, 11, "negro"), caja(14.5, 9, 1.5, 15.1, 9.9, 11, "negro"), caja(0.8, 9.1, 2, 0.9, 9.7, 3.2, "oro"), caja(15.1, 9.1, 2, 15.2, 9.7, 3.2, "oro")]
    return l


def afro():
    rng = random.Random(3)
    l = [caja(-1.4, 11.6, 0.2, 17.4, 20.4, 17.4, "pelo"), caja(0.8, 20.4, 2, 15.2, 22.8, 15.6, "pelo"), caja(-3, 9.6, 4.4, 1.5, 18.6, 15.6, "pelo"), caja(14.5, 9.6, 4.4, 19, 18.6, 15.6, "pelo"),
         caja(-0.4, 5, 14.5, 16.4, 19, 18.8, "pelo"), caja(-1.4, 5.6, 7, 1.5, 9.6, 15, "pelo"), caja(14.5, 5.6, 7, 17.4, 9.6, 15, "pelo")]
    for _ in range(46):  # rizos que rompen el borde
        a, b = rng.uniform(0, math.tau), rng.uniform(-0.1, 1.3)
        x, y, z = 8 + 9.8 * math.cos(a) * math.cos(b), 14 + 8.6 * math.sin(b), 9.4 + 8.6 * math.sin(a) * math.cos(b)
        if z < 2 and y < 13.2:
            continue
        r = rng.uniform(1.1, 1.9)
        l.append(caja(x - r, y - r, z - r, x + r, y + r, z + r, rng.choice(["pelo", "pelo2", "pelo2"])))
    l += [caja(-3.3, 14, 9, -2.8, 16, 11, "oro")]
    return l


def copa():
    return [caja(-0.6, 13.8, -0.6, 16.6, 15, 16.6, "negro"), caja(2.4, 15, 2.4, 13.6, 25.4, 13.6, "negro"), caja(2, 24.6, 2, 14, 26, 14, "negro"), caja(2.2, 15, 2.2, 13.8, 17.4, 13.8, "azul"),
            caja(9.6, 15.3, 1.8, 12.4, 17.1, 2.2, "oro"), caja(-1, 14.6, -0.6, -0.6, 15.6, 16.6, "negro"), caja(16.6, 14.6, -0.6, 17, 15.6, 16.6, "negro")]


def helice():
    l = []
    for i in range(4):
        a, b = 1 + i * 3.5, 1 + (i + 1) * 3.5
        l.append(caja(a, 11, 1, b, 15.6, 15, "azul" if i % 2 else "amarillo"))
    l += [caja(2.4, 15.6, 2.4, 13.6, 16.8, 13.6, "azul"), caja(1.6, 11, -3, 14.4, 12, 1, "marino"), caja(7.6, 16.8, 7.6, 8.4, 19.4, 8.4, "gris"),
          caja(7, 19, 7, 9, 20.2, 9, "rojo"), caja(9, 19.3, 7.1, 16.6, 19.8, 8.9, "rojo", "x", 22.5, [8, 19.6, 8]), caja(-0.6, 19.3, 7.1, 7, 19.8, 8.9, "rojo", "x", -22.5, [8, 19.6, 8])]
    return l


def corona():
    l = []
    for z in (0.6, 14.4):
        l.append(caja(0.6, 12.4, z, 15.4, 15.4, z + 1, "oro"))
        l += [caja(x, 15.4, z, x + w, 15.4 + h, z + 1, "oro") for x, w, h in ((0.6, 1.8, 3.4), (3.4, 1.6, 1.8), (6.9, 2.2, 5), (11, 1.6, 1.8), (13.6, 1.8, 3.4))]
        l.append(caja(0.5, 12.2, z - 0.1, 15.5, 13, z + 1.1, "oro2"))
    for x in (0.6, 14.4):
        l.append(caja(x, 12.4, 1.6, x + 1, 15.4, 14.4, "oro"))
        l += [caja(x, 15.4, z, x + 1, 15.4 + h, z + w, "oro") for z, w, h in ((3.8, 1.6, 1.8), (6.9, 2.2, 5), (10.6, 1.6, 1.8))]
        l.append(caja(x - 0.1, 12.2, 1.6, x + 1.1, 13, 14.4, "oro2"))
    l += [caja(7.1, 13.4, 0.2, 8.9, 15.2, 0.7, "azul", luz=8), caja(2.6, 13.5, 0.3, 3.9, 14.8, 0.7, "rojo", luz=6), caja(12.1, 13.5, 0.3, 13.4, 14.8, 0.7, "rojo", luz=6),
          caja(7.4, 20.2, 0.5, 8.6, 21.4, 1.7, "cian", luz=10)]
    return l


def halo():
    l = []
    for g in (0, 45, -45, 22.5, -22.5):
        for eje_z in (0, 1):
            for s in (-1, 1):
                a, b = (8 - 1.55, 8 + 1.55), 8 + s * 7.2
                x0, x1, z0, z1 = (a[0], a[1], b - 0.6, b + 0.6) if eje_z else (b - 0.6, b + 0.6, a[0], a[1])
                if abs(g) == 45 and eje_z:
                    continue
                l.append(caja(x0, 19.4, z0, x1, 20.6, z1, "luz", "y" if g else None, g, [8, 20, 8], luz=15))
    return l


GORROS = {"ducha": ducha, "pato": pato, "peine": peine, "gafas": gafas, "afro": afro, "copa": copa, "helice": helice, "corona": corona, "halo": halo}


def main():
    textura()
    for nombre, f in GORROS.items():
        piezas = f()
        alto = [min(p["from"][1] for p in piezas), max(p["to"][1] for p in piezas)]
        medio = (alto[0] + alto[1]) / 2 - 8  # lo centra en el hueco del inventario y en la vitrina
        modelo = {
            "textures": {"t": "calvoscraft:item/gorros", "particle": "calvoscraft:item/gorros"},
            "elements": pelar(piezas, piezas),
            "display": {
                "gui": {"rotation": [22, 205, 0], "translation": [0, round(-medio * 0.6, 2), 0], "scale": [0.62] * 3},
                "ground": {"translation": [0, round(3 - medio * 0.35, 2), 0], "scale": [0.4] * 3},
                "fixed": {"rotation": [0, 180, 0], "translation": [0, round(-medio * 0.8, 2), 0], "scale": [0.8] * 3},
                "firstperson_righthand": {"rotation": [0, 200, 0], "translation": [0, round(2 - medio * 0.4, 2), 0], "scale": [0.4] * 3},
                "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 2.5, round(-medio * 0.3, 2)], "scale": [0.375] * 3},
            },
        }
        for carpeta, dato in (("models/item", modelo), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/gorro_{nombre}"}})):
            ruta = RES / carpeta / f"gorro_{nombre}.json"
            ruta.parent.mkdir(parents=True, exist_ok=True)
            ruta.write_text(json.dumps(dato, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    main()
