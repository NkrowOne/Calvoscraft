#!/usr/bin/env python3
"""Los cubos en que se deshace quien se teletransporta, para quien juega sin el modpack (ciudad/CubosSencillos.java). Con él los dibuja cliente/Cubos.java, con la ropa de verdad.

  python3 generar_cubos_viaje.py

Cada modelo lleva ocho cubos y el juego da a cada uno su color: «tramo_0» y «tramo_1» son un trozo de la cinta que sube en espiral, y «sueltos», los que dan vueltas durante la espera.
Después, generar_bedrock.py, que usa estos mismos cubos.
"""
import json
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[1] / "mod/src/main/resources/assets/calvoscraft"
POR_MODELO = 8
#: En bloques: el lado de un cubo, que es el de dos puntos de la ropa.
LADO = 0.118


def tramo(semilla):
    """(x, y, z, lado, giros) de cada cubo, desde el eje del jugador: repartidos a lo largo de un trozo de la cinta, sin tocarse."""
    azar = random.Random(semilla)
    for n in range(POR_MODELO):
        a = math.radians(-44 + 88 * (n + 0.5) / POR_MODELO + azar.uniform(-4, 4))
        radio, alto = 0.62 + azar.uniform(-0.09, 0.09), (0.085 if n % 2 else -0.085) + azar.uniform(-0.04, 0.04)
        yield math.cos(a) * radio, alto, math.sin(a) * radio, LADO * azar.uniform(0.85, 1.05), [azar.uniform(-40, 40) for _ in "xyz"]


def sueltos(semilla):
    azar = random.Random(semilla)
    for n in range(POR_MODELO):
        a = math.tau * (n + azar.uniform(0.1, 0.9)) / POR_MODELO
        radio = azar.uniform(0.5, 0.72)
        yield math.cos(a) * radio, 0.12 + 0.8 * ((n * 3) % POR_MODELO) / POR_MODELO, math.sin(a) * radio, LADO * azar.uniform(0.5, 0.7), [azar.uniform(-45, 45) for _ in "xyz"]


MODELOS = {"tramo_0": list(tramo(4)), "tramo_1": list(tramo(9)), "sueltos": list(sueltos(2))}


def main():
    for c in ("models/item", "items", "textures/item"):
        (RES / c / "viaje").mkdir(parents=True, exist_ok=True)
    # Cuatro cuadros algo distintos, como los cuatro puntos de ropa que ocupa un cubo.
    tela = np.kron(np.array(((255, 238), (232, 248)), np.uint8), np.ones((8, 8), np.uint8))
    Image.fromarray(tela).convert("RGB").save(RES / "textures/item/viaje/cubo.png", optimize=True)
    for nombre, cubos in MODELOS.items():
        elementos = []
        for n, (x, y, z, lado, giros) in enumerate(cubos):
            c = [8 + 16 * v for v in (x, y, z)]
            elementos.append({"from": [round(v - lado * 8, 3) for v in c], "to": [round(v + lado * 8, 3) for v in c],
                              "rotation": {"origin": [round(v, 3) for v in c], **{q: round(g, 1) for q, g in zip("xyz", giros)}},
                              "faces": {cara: {"uv": [0, 0, 16, 16], "texture": "#cubo", "tintindex": n} for cara in ("north", "south", "east", "west", "up", "down")}})
        modelo = {"textures": {"cubo": "calvoscraft:item/viaje/cubo", "particle": "calvoscraft:item/viaje/cubo"}, "elements": elementos}
        (RES / f"models/item/viaje/{nombre}.json").write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
        tintes = [{"type": "minecraft:custom_model_data", "index": n, "default": 0x8FA3B8} for n in range(POR_MODELO)]
        (RES / f"items/viaje/{nombre}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/viaje/{nombre}", "tints": tintes}}, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    main()
