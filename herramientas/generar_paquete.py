#!/usr/bin/env python3
"""La caja de cartón abierta de «Mi buzón» (cliente/BuzonPropio.java): encima de ella se ve lo que han enviado.

Solo la usa esa ventana: en el mundo no hay ninguna.
    python3 generar_paquete.py
"""
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft"
CARTON, HONDO, CANTO, CINTA, TINTA = (206, 158, 104), (150, 106, 64), (232, 190, 138), (238, 214, 166), (120, 74, 42)
LADO = 128


def grano(d, caja, color, cuanto, azar):
    """El cartón: a rayas muy finas, con un poco de mugre."""
    x0, y0, x1, y1 = caja
    for x in range(x0, x1):
        raya = azar.uniform(-cuanto, cuanto) + (cuanto * 0.6 if x % 3 == 0 else 0)
        for y in range(y0, y1):
            k = raya + azar.uniform(-cuanto, cuanto) * 0.5
            d.point((x, y), tuple(max(0, min(255, round(c + k))) for c in color))


def textura():
    """Arriba, el frente (48 × 32) y un lado; debajo, el fondo y las solapas, y el interior."""
    azar, im = random.Random(5), Image.new("RGBA", (LADO, LADO))
    d = ImageDraw.Draw(im)
    grano(d, (0, 0, 48, 32), CARTON, 5, azar)
    grano(d, (48, 0, 96, 32), CARTON, 5, azar)
    grano(d, (0, 32, 48, 80), CARTON, 5, azar)
    grano(d, (48, 32, 96, 56), CANTO, 4, azar)
    grano(d, (48, 56, 96, 80), HONDO, 5, azar)
    grano(d, (0, 80, 48, 112), HONDO, 6, azar)
    d.rectangle((96, 0, 127, 15), fill=CANTO)
    for x0 in (0, 48):  # Las aristas, gastadas.
        d.line((x0, 0, x0, 31), fill=CANTO)
        d.line((x0 + 47, 0, x0 + 47, 31), fill=CANTO)
        d.line((x0, 31, x0 + 47, 31), fill=HONDO)
        d.rectangle((x0 + 20, 0, x0 + 27, 11), fill=CINTA)
        d.line((x0 + 20, 11, x0 + 27, 11), fill=(206, 178, 128))
    for x in (33, 40):  # «Este lado hacia arriba».
        d.polygon([(x - 2, 20), (x + 2, 20), (x, 17)], fill=TINTA)
        d.rectangle((x - 0.5, 20, x + 0.5, 25), fill=TINTA)
    d.line((30, 27, 43, 27), fill=TINTA)
    d.rectangle((5, 15, 18, 26), fill=(250, 246, 236), outline=(206, 196, 176))  # La etiqueta, con la corona de las monedas.
    d.polygon([(8, 21), (8, 17), (10, 19), (11.5, 16.5), (13, 19), (15, 17), (15, 21)], fill=(232, 168, 40))
    d.line((7, 24, 16, 24), fill=(150, 142, 128))
    d.rectangle((56 + 48 - 48, 14, 88, 15), fill=(190, 142, 90))
    return im


def cara(x, y, w, h, **mas):
    k = 16 / LADO
    return {"uv": [round(v * k, 4) for v in (x, y, x + w, y + h)], "texture": "#c", **mas}


def modelo():
    frente, lado, suelo, solapa, reves, dentro, canto = (0, 0, 48, 32), (48, 0, 48, 32), (0, 32, 48, 48), (48, 32, 48, 24), (48, 56, 48, 24), (0, 80, 48, 32), (96, 0, 24, 4)
    piezas = [
        {"from": [2, 0, 2], "to": [14, 0.5, 14], "faces": {"down": cara(*suelo), "up": cara(*dentro)}},
        {"from": [2, 0, 2], "to": [14, 8, 2.5], "faces": {"north": cara(*frente), "south": cara(*dentro), "up": cara(*canto), "east": cara(96, 4, 2, 8), "west": cara(96, 4, 2, 8)}},
        {"from": [2, 0, 13.5], "to": [14, 8, 14], "faces": {"south": cara(*frente), "north": cara(*dentro), "up": cara(*canto), "east": cara(96, 4, 2, 8), "west": cara(96, 4, 2, 8)}},
        {"from": [2, 0, 2.5], "to": [2.5, 8, 13.5], "faces": {"west": cara(*lado), "east": cara(*dentro), "up": cara(*canto)}},
        {"from": [13.5, 0, 2.5], "to": [14, 8, 13.5], "faces": {"east": cara(*lado), "west": cara(*dentro), "up": cara(*canto)}},
    ]
    k, largo = 0.35, 5.2
    for desde, hasta, eje, angulo, origen in (
        ([2, 8, 2 - largo], [14, 8 + k, 2], "x", -32, [8, 8, 2]), ([2, 8, 14], [14, 8 + k, 14 + largo], "x", 32, [8, 8, 14]),
        ([2 - largo, 8, 2.5], [2, 8 + k, 13.5], "z", 28, [2, 8, 8]), ([14, 8, 2.5], [14 + largo, 8 + k, 13.5], "z", -28, [14, 8, 8]),
    ):
        gira = {"rotation": 90} if eje == "z" else {}
        piezas.append({"from": desde, "to": hasta, "rotation": {"angle": angulo, "axis": eje, "origin": origen}, "faces": {
            "up": cara(*reves, **gira), "down": cara(*solapa, **gira), **{c: cara(*canto) for c in ("north", "south", "east", "west")},
        }})
    return {"textures": {"c": "calvoscraft:item/paquete/carton", "particle": "calvoscraft:item/paquete/carton"}, "elements": piezas}


def principal():
    for d in ("textures/item/paquete", "models/item/paquete", "items/paquete"):
        (RES / d).mkdir(parents=True, exist_ok=True)
    textura().quantize(128, Image.Quantize.FASTOCTREE).save(RES / "textures/item/paquete/carton.png", optimize=True)
    (RES / "models/item/paquete/abierto.json").write_text(json.dumps(modelo()) + "\n")
    (RES / "items/paquete/abierto.json").write_text('{"model":{"type":"minecraft:model","model":"calvoscraft:item/paquete/abierto"}}\n')


if __name__ == "__main__":
    principal()
