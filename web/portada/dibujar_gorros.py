#!/usr/bin/env python3
"""Dibuja de frente los gorros de la Calvomática, tal como son en el juego, para ponérselos a un vecino en la web.

    pip install pillow numpy
    python3 web/portada/dibujar_gorros.py

Cada imagen mide 32 x 32 unidades del modelo, con la cabeza (de 1,6 a 14,4) en el centro y abajo.
"""
import sys
from pathlib import Path

from PIL import Image

RAIZ = Path(__file__).resolve().parents[2]
SALIDA = RAIZ / "web/publico/img"
sys.path.insert(0, str(RAIZ / "herramientas"))

import generar_gorros  # noqa: E402


def main():
    for nombre in generar_gorros.GORROS:
        # Un poco desde arriba, para que se vea el volumen.
        im = generar_gorros.retrato(nombre, 0, 7, 10, en_cabeza=True)
        im.convert("RGBa").resize((160, 160), Image.Resampling.LANCZOS).convert("RGBA").save(SALIDA / f"gorro-{nombre}.webp", quality=88, method=6)
        print(nombre)


if __name__ == "__main__":
    main()
