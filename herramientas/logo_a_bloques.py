#!/usr/bin/env python3
"""Convierte assets/calvoscraft-logo.png en el mural de bloques del spawn."""
from pathlib import Path
from PIL import Image

RAIZ = Path(__file__).resolve().parent.parent
ANCHO = 118
PALETA = {
    "a": ("yellow_concrete", (240, 175, 21)), "o": ("gold_block", (246, 208, 61)), "l": ("yellow_wool", (249, 224, 90)),
    "n": ("orange_concrete", (224, 97, 1)), "m": ("brown_concrete", (96, 60, 32)), "r": ("dark_oak_planks", (67, 43, 20)),
    "k": ("black_concrete", (20, 21, 25)), "g": ("gray_concrete", (72, 74, 78)), "p": ("polished_andesite", (132, 134, 133)),
    "c": ("polished_diorite", (190, 185, 186)), "h": ("honey_block", (200, 130, 20)),
}
PALETA["h"] = ("ochre_froglight", (250, 236, 170))
PALETA["t"] = ("dyed_terracotta_yellow", (186, 133, 35))


def main():
    img = Image.open(RAIZ / "assets/calvoscraft-logo.png").convert("RGBA")
    alto = round(ANCHO * img.height / img.width)
    img = img.resize((ANCHO, alto), Image.Resampling.BOX)
    filas = []
    for y in range(alto):
        fila = ""
        for x in range(ANCHO):
            r, g, b, a = img.getpixel((x, y))
            if a < 128:
                fila += "."
                continue
            fila += min(PALETA, key=lambda k: sum(w * (c - d) ** 2 for w, c, d in zip((3, 4, 2), (r, g, b), PALETA[k][1])))
        filas.append(fila)
    cab = [f"{k}=minecraft:{'yellow_terracotta' if k == 't' else v[0]}" for k, v in PALETA.items()]
    (RAIZ / "mod/src/main/resources/calvoscraft/logo_bloques.txt").write_text("\n".join(cab + ["---"] + filas) + "\n")
    print("\n".join(filas))


if __name__ == "__main__":
    main()
