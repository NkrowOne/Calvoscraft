#!/usr/bin/env python3
"""Coloca los gorros de los vecinos para cuando son un objeto: en el inventario, en la mano y en el suelo.

Los modelos se hicieron para la cabeza y cada uno está a una altura. Aquí se miden y se centran; en la cabeza no cambia nada.
"""
import itertools
import json
import math
from pathlib import Path

import generar_iconos_objeto

CARPETA = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/models/item/vecinos"
#: Vista de cada caso: giro, y cuánto ocupa el lado mayor en píxeles de la casilla.
VISTAS = {
    "gui": ((22, 205, 0), 14.5), "ground": ((0, 0, 0), 7), "firstperson_righthand": ((0, 200, 0), 7), "firstperson_lefthand": ((0, 200, 0), 7),
    "thirdperson_righthand": ((75, 200, 0), 6), "thirdperson_lefthand": ((75, 200, 0), 6),
}


def girar(p, giro):
    x, y, z = p
    b, a = math.radians(giro[1]), math.radians(giro[0])
    x, z = x * math.cos(b) + z * math.sin(b), -x * math.sin(b) + z * math.cos(b)
    return x, y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)


def colocar(archivo, mano=1):
    """«mano» reduce o amplía el objeto cuando el propio jugador lo ve en su mano."""
    modelo = json.loads(archivo.read_text())
    puntos = [tuple(v - 8 for v in p) for e in modelo["elements"] for p in itertools.product(*zip(e["from"], e["to"]))]
    modelo["display"] = {}
    for vista, (giro, lado) in VISTAS.items():
        vistos = [girar(p, giro) for p in puntos]
        menor, mayor = [min(c) for c in zip(*vistos)], [max(c) for c in zip(*vistos)]
        escala = (mano if vista.startswith("first") else 1) * lado / max(mayor[0] - menor[0], mayor[1] - menor[1])
        modelo["display"][vista] = {
            "rotation": list(giro), "translation": [round(-(a + b) / 2 * escala, 2) for a, b in zip(menor, mayor)], "scale": [round(escala, 3)] * 3,
        }
    archivo.write_text(json.dumps(modelo, ensure_ascii=False, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    for archivo in sorted(CARPETA.glob("*.json")):
        colocar(archivo)
    generar_iconos_objeto.main()
