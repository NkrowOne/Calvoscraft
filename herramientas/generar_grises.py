#!/usr/bin/env python3
"""Los dibujos en gris de lo que es personal de otro jugador: así lo ve quien abre una tumba ajena (MenuTumba.java).

  python3 herramientas/generar_grises.py [minecraft-client.jar]

Las armas de Minecraft no se copian: dos paletas dicen qué gris va en lugar de cada color, y el propio juego las aplica al cargar sus texturas. Con el .jar del cliente se rehacen esas paletas,
por si una versión nueva cambia algún dibujo; sin él, se quedan como están. Lo nuestro usa su icono de siempre, multiplicado por el color que apaga el suyo.
"""
import io
import json
import shutil
import sys
import zipfile

import numpy as np
from PIL import Image

from generar_menu_ivy import RES

#: Las armas que se registran en la Armería, con su textura si no se llama igual.
ARMAS = {f"{m}_{t}": None for m in ("copper", "golden", "iron", "diamond", "netherite") for t in ("sword", "axe", "spear")} | {"bow": None, "crossbow": "crossbow_standby", "trident": None, "mace": None}
#: Lo nuestro que puede acabar en una tumba: los gorros, los regalos y las mochilas, que tienen la tela aparte.
NUESTRO = ("gorro_*", "obra/*", "torneo/*", "vecinos/*", "mochila/*")
TELA = (150, 150, 150)
#: Cuánta luz conservan, para que se vean apagados.
LUZ = 0.82


def escribir(ruta, cosa):
    f = RES / ruta
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(cosa, separators=(",", ":")) + "\n")


def paletas(jar):
    colores = set()
    with zipfile.ZipFile(jar) as z:
        for nombre, textura in ARMAS.items():
            a = np.asarray(Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/item/{textura or nombre}.png"))).convert("RGBA")).reshape(-1, 4)
            colores |= {tuple(int(v) for v in p[:3]) for p in a if p[3]}
    de = sorted(colores)
    a = [(round(LUZ * (0.3 * r + 0.55 * g + 0.15 * b)),) * 3 for r, g, b in de]
    (RES / "textures/palettes/gris").mkdir(parents=True, exist_ok=True)
    for nombre, l in (("de", de), ("a", a)):
        im = Image.new("RGB", (len(l), 1))
        im.putdata(l)
        im.save(RES / f"textures/palettes/gris/{nombre}.png", optimize=True)


def armas():
    # Lo demás de este archivo son los dibujos que citan las criaturas: generar_criaturas.py.
    de_criaturas = [q for q in json.loads((RES / "../minecraft/atlases/items.json").read_text())["sources"] if q["type"] == "minecraft:single"]
    escribir("../minecraft/atlases/items.json", {"sources": [{
        "type": "minecraft:paletted_permutations", "palette_key": "calvoscraft:gris/de", "permutations": {"gris": "calvoscraft:gris/a"},
        "textures": [f"minecraft:item/{textura or nombre}" for nombre, textura in ARMAS.items()],
    }, *de_criaturas]})
    for nombre, textura in ARMAS.items():
        escribir(f"models/item/gris/{nombre}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"minecraft:item/{textura or nombre}_gris"}})
        objeto(nombre)


def tinte(color):
    """El color que deja en gris ese otro."""
    m = max(min(color), 1)
    r, g, b = (round(255 * LUZ * m / max(c, 1)) for c in color)
    return (255 << 24 | r << 16 | g << 8 | b) - (1 << 32)


def objeto(nombre, *colores):
    modelo = {"type": "minecraft:model", "model": f"calvoscraft:item/gris/{nombre}"}
    escribir(f"items/gris/{nombre}.json", {"model": modelo | ({"tints": [{"type": "minecraft:constant", "value": tinte(c)} for c in colores]} if colores else {})})


def medio(archivo):
    a = np.asarray(Image.open(archivo).convert("RGBA")).astype(float)
    peso = a[..., 3:] / 255
    return tuple((a[..., :3] * peso).sum((0, 1)) / peso.sum())


def main():
    for d in ("items/gris", "models/item/gris"):
        shutil.rmtree(RES / d, ignore_errors=True)
    if len(sys.argv) > 1:
        paletas(sys.argv[1])
    armas()
    iconos = RES / "models/item/icono"
    for f in sorted(f for patron in NUESTRO for f in iconos.glob(patron + ".json")):
        nombre = f.relative_to(iconos).with_suffix("").as_posix()
        modelo = json.loads(f.read_text())
        for e in modelo["elements"]:
            for cara in e["faces"].values():
                cara["tintindex"] = int("tintindex" in cara)
        escribir(f"models/item/gris/{nombre}.json", modelo)
        objeto(nombre, medio(RES / f"textures/item/icono/{nombre}.png"), TELA)


if __name__ == "__main__":
    main()
