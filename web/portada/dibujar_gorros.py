#!/usr/bin/env python3
"""Dibuja de frente los gorros de la Calvomática, a partir de sus modelos del juego, para ponérselos a un vecino en la web.

    pip install pillow
    python3 web/portada/dibujar_gorros.py

Cada imagen mide 32 x 32 unidades del modelo, con la cabeza (de 1,6 a 14,4) en el centro y abajo.
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = RAIZ / "mod/src/main/resources/assets/calvoscraft"
SALIDA = RAIZ / "web/publico/img"
ESCALA = 10
CARAS = {"north": (0, 3, 2, 1), "south": (4, 5, 6, 7), "west": (0, 4, 7, 3), "east": (1, 2, 6, 5), "up": (3, 7, 6, 2), "down": (0, 1, 5, 4)}
LUZ = {"north": 1.0, "south": 0.7, "west": 0.8, "east": 0.8, "up": 1.12, "down": 0.6}


def girar(p, giro):
    if not giro:
        return p
    o, a = giro["origin"], math.radians(giro["angle"])
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[giro["axis"]]
    q, u, v = list(p), p[i] - o[i], p[j] - o[j]
    q[i], q[j] = o[i] + u * math.cos(a) - v * math.sin(a), o[j] + u * math.sin(a) + v * math.cos(a)
    return q


def main():
    colores = Image.open(RECURSOS / "textures/item/gorros.png").convert("RGB")
    paso = colores.width / 16
    for archivo in sorted((RECURSOS / "models/item").glob("gorro_*.json")):
        caras = []
        for e in json.loads(archivo.read_text())["elements"]:
            (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
            puntas = [girar(p, e.get("rotation")) for z in (z0, z1) for p in ((x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z))]
            for cara, indices in CARAS.items():
                if cara not in e["faces"]:
                    continue
                u, v, *_ = e["faces"][cara]["uv"]
                color = colores.getpixel((int(u * paso) + 4, int(v * paso) + 4))
                p = [puntas[i] for i in indices]
                # Un poco desde arriba, para que se vea el volumen.
                plano = [((24 - x) * ESCALA, (29 - y - (z - 8) * 0.12) * ESCALA) for x, y, z in p]
                caras.append((sum(q[2] for q in p) / 4 - sum(q[1] for q in p) * 0.02, plano, tuple(min(255, round(c * LUZ[cara])) for c in color)))
        lienzo = Image.new("RGBA", (32 * ESCALA, 32 * ESCALA))
        pincel = ImageDraw.Draw(lienzo)
        for _, plano, color in sorted(caras, key=lambda c: -c[0]):
            pincel.polygon(plano, fill=color)
        nombre = archivo.stem.replace("_", "-") + ".webp"
        lienzo.resize((160, 160), Image.LANCZOS).save(SALIDA / nombre, quality=88, method=6)
        print(nombre)


if __name__ == "__main__":
    main()
