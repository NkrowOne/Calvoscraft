#!/usr/bin/env python3
"""Lo que necesitan las ventanas (cliente/VentanaPropia.java): cuatro tamaños de letra y los iconos de los botones pequeños.

Los iconos son de Phosphor Icons (licencia MIT, en esa misma carpeta). Salen en blanco: el juego los tiñe. Hace falta «pip install cairosvg».
"""
import io
import json
from pathlib import Path

import cairosvg
from PIL import Image

AQUI = Path(__file__).resolve().parent
SALIDA = AQUI.parent / "mod/src/main/resources/assets/calvoscraft/textures/gui/ventana"

#: Las que no hace ya generar_lista.py, y a cuántos píxeles de pantalla equivale cada unidad.
LETRAS = (("fina", "fredoka_fina", 12), ("fina", "fredoka_fina", 14), ("gruesa", "fredoka", 15), ("gruesa", "fredoka", 18))
ESCALAS = (1, 1.5, 2, 2.5, 3, 3.5, 4)


def main():
    SALIDA.mkdir(parents=True, exist_ok=True)
    for svg in sorted((AQUI / "iconos").glob("*.svg")):
        png = cairosvg.svg2png(url=str(svg), output_width=256, output_height=256)
        alfa = Image.open(io.BytesIO(png)).getchannel("A").resize((64, 64), Image.Resampling.LANCZOS)
        Image.merge("RGBA", [Image.new("L", alfa.size, 255)] * 3 + [alfa]).save(SALIDA / f"{svg.stem}.png", optimize=True)
        (SALIDA / f"{svg.stem}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    for clase, archivo, tam in LETRAS:
        for e in ESCALAS:
            (SALIDA.parents[2] / f"font/lista/{clase}_{tam}_{round(e * 2)}.json").write_text(json.dumps({"providers": [
                {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": tam, "oversample": e, "shift": [0, 0]}, {"type": "reference", "id": "minecraft:default"}]}) + "\n")


if __name__ == "__main__":
    main()
