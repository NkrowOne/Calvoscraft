#!/usr/bin/env python3
"""Retratos de Candela, Casilda, Amparo, Pura, Gus, Vito, Lola, Fausto, Roque, Manoli y los crupieres del Casino para el menú de su puesto: su ropa y su gorro del juego (generar_vecinos.py), en busto y con fondo transparente."""
import math

import numpy as np
from PIL import Image

from generar_vecinos import ENCIMA, PARTES
from retrato_ivy import RAIZ, RES, Foto, giro

# Esquina de cada parte del cuerpo, en píxeles de skin. La x positiva queda a la izquierda de quien mira.
SITIO = {"cabeza": (-4, 24, -4), "cuerpo": (-4, 12, -2), "brazo_d": (4, 12, -2), "brazo_i": (-8, 12, -2)}
GORRO = 0.625  # tamaño con el que el juego dibuja un objeto puesto en la cabeza


def trozo(u, v, w, h, d):
    """Dónde está cada cara en la skin."""
    t = lambda x, y, an, al: [x / 64, y / 64, (x + an) / 64, (y + al) / 64]
    x0, y0, x1, y1 = t(u + d, v, w, d)
    return {"up": [x1, y1, x0, y0], "east": t(u, v + d, d, h), "north": t(u + d, v + d, w, h), "west": t(u + d + w, v + d, d, h), "south": t(u + 2 * d + w, v + d, w, h)}


def retrato(quien, lado, alto=21.4):
    """alto: lo que se ve, en píxeles de skin. Con 21.4, la luna de Lucía se sale."""
    foto = Foto(lado, alto, 17.6)
    skin = np.asarray(Image.open(RES / f"textures/entity/vecino_{quien}.png").convert("RGBA")).astype(float)
    for parte, (x, y, z) in SITIO.items():
        u, v, w, h, d = PARTES[parte]
        # Los brazos, un poco abiertos, como los lleva en el juego.
        gira = giro("z", math.radians({"brazo_d": 5, "brazo_i": -5}.get(parte, 0)))
        hombro = np.array((math.copysign(5, x), 22, 0))
        for (u, v), crece in (((u, v), 0), (ENCIMA[parte], 0.5 if parte == "cabeza" else 0.25)):
            for cara, uv in trozo(u, v, w, h, d).items():
                foto.cara(cara, (x - crece, y - crece, z - crece), (x + w + crece, y + h + crece, z + d + crece), skin, uv, gira, hombro)
    foto.modelo(f"vecinos/{quien}", np.array((0, 28, 0)) - 8 * GORRO, GORRO)
    return foto.revelar()


if __name__ == "__main__":
    for quien in ("candela", "casilda", "amparo", "pura", "gus", "vito", "lola", "fausto", "roque", "manoli", "rita", "carmela", "leandro", "nieves", "curro", "baltasar", "olimpia", "marcial"):
        retrato(quien, 512).save(RAIZ / f"herramientas/retrato_{quien}.png", optimize=True)
