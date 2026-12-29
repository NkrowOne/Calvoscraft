#!/usr/bin/env python3
"""Fondos redondeados para los nombres y lo que dicen los personajes de la ciudad.

El juego solo pone rectángulos detrás de un texto flotante, así que cada tamaño de fondo es una letra de una fuente propia: las filas de
globo_N.png valen para textos de N líneas y van de estrechas a anchas. globo_0.png es para los nombres, con el doble de finura.
Las medidas tienen que ser las mismas que en ciudad/Globo.java.
"""
import json

from PIL import Image, ImageDraw

from modelador import RES

LINEAS, MARGEN, MINIMO, PASO, ANCHOS = 6, 3, 16, 4, 58
NOMBRES = 27  # con el doble de finura solo caben 120 píxeles
RADIO = 8
FINURA = 8


def fondo(ancho, alto, escala):
    im = Image.new("L", (ancho * escala * FINURA, alto * escala * FINURA))
    ImageDraw.Draw(im).rounded_rectangle((0, 0, im.width - 1, im.height - 1), RADIO * escala * FINURA, 255)
    im = im.resize((ancho * escala, alto * escala), Image.Resampling.BOX)
    blanco = Image.new("RGBA", im.size, (255, 255, 255, 0))
    blanco.putalpha(im)
    return blanco


def main():
    fuentes = []
    for n in range(LINEAS + 1):
        escala, cuantos = (2, NOMBRES) if n == 0 else (1, ANCHOS)
        alto = 10 * max(1, n) + 2 * MARGEN
        hoja = Image.new("RGBA", ((MINIMO + PASO * (cuantos - 1)) * escala, alto * escala * cuantos))
        for i in range(cuantos):
            hoja.paste(fondo(MINIMO + PASO * i, alto, escala), (0, i * alto * escala))
        hoja.save(RES / f"textures/font/globo_{n}.png", optimize=True)
        fuentes.append({"type": "bitmap", "file": f"calvoscraft:font/globo_{n}.png", "ascent": alto - MARGEN - 2, "height": alto, "chars": [chr(0xE000 + n * 64 + i) for i in range(cuantos)]})
    (RES / "font/globo.json").write_text(json.dumps({"providers": fuentes}, indent=1) + "\n")


if __name__ == "__main__":
    main()
