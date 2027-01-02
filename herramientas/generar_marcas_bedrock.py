#!/usr/bin/env python3
"""Las marcas de la barra de localización en Bedrock (juego/Localizador.java): la lápida de quien ha muerto y el estandarte del lugar que se le señala.

Miden lo mismo que los puntos de Minecraft, 9 x 9, para que un punto del dibujo sea un punto de la interfaz. Los amigos llevan el punto del propio juego."""
from pathlib import Path

from PIL import Image

DESTINO = Path(__file__).resolve().parent.parent / "servidor/bedrock/textures/ui/calvoscraft/localizador"
COLORES = {
    "#": (0, 0, 0), "M": (122, 84, 46), "m": (88, 58, 30), "Y": (255, 200, 62), "y": (226, 156, 32), "o": (176, 108, 20), "W": (255, 240, 176),
    "G": (176, 176, 176), "g": (132, 132, 132), "d": (84, 84, 84), "L": (214, 214, 214), "V": (110, 158, 64), "v": (78, 118, 44),
}
MARCAS = {
    "tumba": """
..#####..
.#LGGGg#.
#LGGGGGg#
#LGdddGg#
#LGGGGGg#
#LGddGGg#
#LGGGGGg#
#VvVVvVv#
#########""",
    "destino": """
#########
#MMMMMMm#
##YYYYy##
.#YWWyy#.
.#YWYyy#.
.#YYyyo#.
.#Yy#yo#.
.#y#.#o#.
.##...##.""",
}


def dibujo(filas):
    filas = filas.strip().split("\n")
    assert len(filas) == 9 and all(len(f) == 9 for f in filas)
    im = Image.new("RGBA", (9, 9))
    for y, f in enumerate(filas):
        for x, c in enumerate(f):
            if c != ".":
                im.putpixel((x, y), (*COLORES[c], 255))
    return im


def main():
    DESTINO.mkdir(parents=True, exist_ok=True)
    for viejo in DESTINO.glob("*.png"):
        viejo.unlink()
    for n, f in MARCAS.items():
        dibujo(f).save(DESTINO / f"{n}.png", optimize=True)


if __name__ == "__main__":
    main()
