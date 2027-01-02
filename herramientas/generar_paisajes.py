#!/usr/bin/env python3
"""El paisaje de la cabecera de los menús que son un cofre: los mismos dibujos que llevan las ventanas del modpack (generar_escenas.py), más pequeños.

Va en columnas, para que empiece donde acaba la frase de cada menú. Cuál lleva cada uno lo dice Titulos.escena.
"""
import json

from PIL import Image, ImageChops

from generar_menu_ivy import E, ESPACIOS, RAIZ, RES, TITULO

ESCENAS = RES / "textures/gui/escena"
#: Dónde empieza y dónde acaba, en puntos: la cabecera llega al 31,8.
X, Y, ANCHO, ALTO = 50, 12, 128, 20
#: Lo que ocupa cada cuadro del dibujo original y los que tiene de ancho y de alto.
CUADRO, COLUMNAS, FILAS = 3, 210, 26
#: De cada uno, el primer cuadro que se ve: lo más vistoso queda a la derecha.
DESDE = {"amanecer": 4, "barrio": 39, "ciudad": 2, "cumbres": 6, "feria": 39, "noche": 12, "taller": 30, "tesoro": 39}
#: Se reparte en columnas de tantos puntos: el servidor pone las que quedan a la derecha de la frase (MenuMisiones.paisaje).
COLUMNA = 8
#: Lo que se ve al empezar y al acabar cada columna: las dos primeras, a medio ver, y las demás, del todo.
FILAS_DE_LUZ, FUERZA = ((0, 0.5), (0.5, 1), (1, 1)), 0.86


def paisaje(nombre, desde):
    chico = Image.open(ESCENAS / f"{nombre}_c.png").convert("RGBA").resize((COLUMNAS, FILAS), Image.NEAREST)
    columnas = -(-ANCHO * E // CUADRO)
    chico = chico.crop((desde, 0, desde + columnas, FILAS)).resize((columnas * CUADRO, FILAS * CUADRO), Image.NEAREST)
    im = Image.new("RGBA", (ANCHO * E, ALTO * E))
    im.paste(chico, (0, ALTO * E - chico.height - 1))
    im.paste((0, 0, 0, 0), (im.width - 1, 0, im.width, im.height))  # La última columna cae ya sobre el marco.
    return im


def hoja(im):
    """El paisaje, una vez por cada cantidad de luz, una debajo de otra."""
    todo, paso = Image.new("RGBA", (im.width, im.height * len(FILAS_DE_LUZ))), COLUMNA * E
    for n, (a, b) in enumerate(FILAS_DE_LUZ):
        velo = Image.new("L", im.size)
        for px in range(im.width):
            velo.paste(round(255 * FUERZA * (a + (b - a) * (px % paso) / paso)), (px, 0, px + 1, im.height))
        fila = im.copy()
        fila.putalpha(ImageChops.multiply(im.getchannel("A"), velo))
        # El juego mide cada letra hasta su último píxel: uno casi invisible las deja iguales.
        for px in range(paso - 1, im.width, paso):
            if fila.getpixel((px, 0))[3] == 0:
                fila.putpixel((px, 0), (0, 0, 0, 1))
        todo.paste(fila, (0, im.height * n))
    return todo


def main():
    for viejo in (RES / "textures/font").glob("paisaje_*.png"):
        viejo.unlink()
    letras = iter(range(0xE400, 0xE600))
    prov, escenas = [{"type": "space", "advances": ESPACIOS}], {}
    for nombre, desde in DESDE.items():
        hoja(paisaje(nombre, desde)).save(RES / f"textures/font/paisaje_{nombre}.png", optimize=True)
        escenas[nombre] = ["".join(chr(next(letras)) for _ in range(ANCHO // COLUMNA)) for _ in FILAS_DE_LUZ]
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/paisaje_{nombre}.png", "height": ALTO, "ascent": TITULO[1] - Y, "chars": escenas[nombre]})
    (RES / "font/paisajes.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (RAIZ / "mod/src/main/resources/calvoscraft/paisajes.json").write_text(json.dumps({"x": X, "columna": COLUMNA, "escenas": escenas}) + "\n")
    print(len(escenas), "paisajes")


if __name__ == "__main__":
    main()
