#!/usr/bin/env python3
"""El velo de luz de los dos portales de la plaza: transparente, con algo más de color junto al arco y un destello que lo cruza despacio.

  python3 generar_portales.py [imagen de muestra]

Son 6 x 6 bloques a 16 puntos cada uno; lo que sobra del hueco queda dentro del arco (ciudad/portales.py). En Bedrock se ve el primer fotograma. Después, generar_bedrock.py.
"""
import json
import math
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[1] / "mod/src/main/resources/assets/calvoscraft"
LADO, CUADROS, TICS = 96, 18, 7
#: Color del velo junto al arco y en el centro.
TONOS = {"salvaje": ((150, 178, 118), (232, 240, 208)), "parcela": ((140, 182, 212), (236, 246, 252))}


def dentro(x, y):
    """A cuántos bloques está un punto del borde del hueco, hacia dentro; x desde el eje e y desde el suelo. Las esquinas de arriba van en chaflán, como el arco."""
    return min(2.5 - abs(x), 5 - y, (6.5 - abs(x) - y) / math.sqrt(2))


def cuadro(tono, f):
    borde, centro = (np.array(c, float) for c in tono)
    p = np.zeros((LADO, LADO, 4), np.uint8)
    for j in range(LADO):
        for i in range(LADO):
            x, y = (i + 0.5) / 16 - 3, (LADO - 1 - j + 0.5) / 16
            d = dentro(x, y)
            if d < -0.3:
                continue
            cerca = math.exp(-max(0, d) * 1.9)  # el halo que deja el arco
            paso = (x + y * 0.45 + 4 - 9 * f / CUADROS) % 9  # un destello que cruza de lado a lado
            brillo = math.exp(-((paso - 4.5) / 0.5) ** 2)
            trama = ((i * 2 + j * 3) % 4 + 0.5) / 4  # los cambios de tono, punteados, como en los dibujos del juego
            p[j, i] = (*(centro + (borde - centro) * min(1, cerca * 1.1)), 62 + math.floor((110 * cerca + 46 * brillo) / 14 + trama) * 14)
    return Image.fromarray(p)


def main():
    for c in ("models/item", "items", "textures/item"):
        shutil.rmtree(RES / c / "portal", ignore_errors=True)
        (RES / c / "portal").mkdir(parents=True)
    muestra = Image.new("RGB", (LADO * 8, LADO * 4), (96, 120, 84))
    for n, (tipo, tono) in enumerate(TONOS.items()):
        nombre, tira = f"{tipo}_cristal", Image.new("RGBA", (LADO, LADO * CUADROS))
        for f in range(CUADROS):
            tira.paste(cuadro(tono, f), (0, f * LADO))
        tira.save(RES / f"textures/item/portal/{nombre}.png", optimize=True)
        (RES / f"textures/item/portal/{nombre}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": TICS, "interpolate": True, "width": LADO, "height": LADO}}) + "\n")
        cara = {"uv": [0, 0, 16, 16], "texture": "#velo"}
        modelo = {"textures": {"velo": f"calvoscraft:item/portal/{nombre}", "particle": f"calvoscraft:item/portal/{nombre}"},
                  "elements": [{"shade": False, "from": [-16, -16, 8], "to": [32, 32, 8], "faces": {"south": cara, "north": cara}}]}
        for donde, que in (("models/item", modelo), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/portal/{nombre}"}})):
            (RES / f"{donde}/portal/{nombre}.json").write_text(json.dumps(que, separators=(",", ":")) + "\n")
        grande = tira.crop((0, 9 * LADO, LADO, 10 * LADO)).resize((LADO * 4, LADO * 4), Image.NEAREST)
        muestra.paste(grande, (n * LADO * 4, 0), grande)
    if len(sys.argv) > 1:
        muestra.save(sys.argv[1], quality=90)


if __name__ == "__main__":
    main()
