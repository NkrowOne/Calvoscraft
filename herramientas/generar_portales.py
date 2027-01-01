#!/usr/bin/env python3
"""Los dos portales de la plaza: el arco esculpido (esculpir_portales.py) y el remolino de luz que lo llena, transparente y sin ningún paisaje.

  python3 generar_portales.py [imagen de muestra]

El remolino mide 4 x 4 bloques a 16 puntos cada uno y gira despacio. En Bedrock se ve el primer fotograma. Después, generar_bedrock.py.
"""
import json
import math
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import esculpir_portales

RES = Path(__file__).resolve().parents[1] / "mod/src/main/resources/assets/calvoscraft"
LADO, CUADROS, TICS = 64, 20, 5
#: Del borde al centro: el fondo del remolino, sus brazos y la luz de en medio.
TONOS = {"salvaje": ((66, 112, 74), (168, 206, 128), (250, 246, 206)), "parcela": ((84, 134, 184), (176, 212, 238), (255, 250, 244))}
#: El hueco del arco, en bloques (esculpir_portales.py): medio ancho y de dónde arranca la curva.
HUECO, ARRANQUE = esculpir_portales.HUECO / 8, esculpir_portales.ARRANQUE / 8
BRAZOS = 3


def remolino(tonos, f, azar):
    """Brazos en espiral que entran hacia el centro, con un halo junto al arco y unas chispas que van y vienen."""
    j, i = np.mgrid[0:LADO, 0:LADO]
    x, y = (i + 0.5) / 16 - 2, (LADO - 1 - j + 0.5) / 16
    alto = ARRANQUE + HUECO
    dentro = np.where(y > ARRANQUE, HUECO - np.hypot(x, y - ARRANQUE), HUECO - np.abs(x))
    u, v = x / HUECO, (y - alto / 2) / (alto / 2)
    r, a = np.hypot(u, v), np.arctan2(v, u) / (2 * math.pi)
    giro = BRAZOS * a + 1.5 * np.log(r + 0.12) + f / CUADROS
    brazo = (0.5 + 0.5 * np.cos(2 * math.pi * giro)) ** 1.6 * np.clip(r * 3, 0, 1)
    fino = (0.5 + 0.5 * np.cos(2 * math.pi * (2 * giro + 0.3))) ** 5 * 0.45
    centro, halo = np.exp(-((r / 0.3) ** 2)), np.exp(-np.maximum(dentro, 0) * 5)
    fondo, tono, luz = (np.array(c, float) for c in tonos)
    k = np.clip(0.9 * brazo + fino, 0, 1)[..., None]
    c = fondo + (tono - fondo) * k
    c = c + (luz - c) * np.clip(centro + 0.35 * k[..., 0] ** 3, 0, 1)[..., None]
    alfa = 92 + 84 * np.clip(brazo + fino, 0, 1) + 74 * centro + 50 * halo
    for (px, py, fase) in azar:
        b = max(0, math.sin(2 * math.pi * (f / CUADROS + fase))) ** 2
        for dx, dy, q in ((0, 0, 1), (1, 0, 0.45), (-1, 0, 0.45), (0, 1, 0.45), (0, -1, 0.45)):
            c[py + dy, px + dx] += (luz - c[py + dy, px + dx]) * q * b
            alfa[py + dy, px + dx] += 90 * q * b
    trama = ((i * 2 + j * 3) % 4 + 0.5) / 4  # los cambios de tono, punteados, como en los dibujos del juego
    alfa = np.floor(np.clip(alfa, 0, 236) / 12 + trama) * 12
    c = np.floor(c / 8 + trama[..., None]) * 8
    return Image.fromarray(np.dstack((np.clip(c, 0, 255), np.where(dentro > -0.14, alfa, 0))).astype(np.uint8))


def main():
    for c in ("models/item", "items", "textures/item"):
        shutil.rmtree(RES / c / "portal", ignore_errors=True)
        (RES / c / "portal").mkdir(parents=True)
    muestra = Image.new("RGB", (LADO * 12, LADO * 6), (96, 120, 84))
    for n, (tipo, tonos) in enumerate(TONOS.items()):
        arco = esculpir_portales.aligerada(getattr(esculpir_portales, tipo)())
        print(tipo, *arco.escribir(f"portal/{tipo}"))
        nombre, tira = f"{tipo}_cristal", Image.new("RGBA", (LADO, LADO * CUADROS))
        azar = np.random.default_rng(n + 2)
        chispas = [(round(32 + 19 * math.cos(b) * q), round(36 - 24 * math.sin(b) * q), azar.random()) for b, q in zip(azar.uniform(0, 2 * math.pi, 9), azar.uniform(0.35, 0.85, 9))]
        for f in range(CUADROS):
            tira.paste(remolino(tonos, f, chispas), (0, f * LADO))
        tira.save(RES / f"textures/item/portal/{nombre}.png", optimize=True)
        (RES / f"textures/item/portal/{nombre}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": TICS, "interpolate": True, "width": LADO, "height": LADO}}) + "\n")
        cara = {"uv": [0, 0, 16, 16], "texture": "#velo"}
        modelo = {"textures": {"velo": f"calvoscraft:item/portal/{nombre}", "particle": f"calvoscraft:item/portal/{nombre}"},
                  "elements": [{"shade": False, "from": [-8, -16, 8], "to": [24, 16, 8], "faces": {"south": cara, "north": cara}}]}
        for donde, que in (("models/item", modelo), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/portal/{nombre}"}})):
            (RES / f"{donde}/portal/{nombre}.json").write_text(json.dumps(que, separators=(",", ":")) + "\n")
        grande = tira.crop((0, 0, LADO, LADO)).resize((LADO * 6, LADO * 6), Image.NEAREST)
        muestra.paste(grande, (n * LADO * 6, 0), grande)
    if len(sys.argv) > 1:
        muestra.save(sys.argv[1], quality=90)


if __name__ == "__main__":
    main()
