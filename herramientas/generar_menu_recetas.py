#!/usr/bin/env python3
"""Dibuja las recetas (MenuRecetas.java): la lista de objetos y la receta de cada uno. El fondo, la cabecera y los botones de abajo son los de las misiones.

    python3 generar_menu_recetas.py
"""
import json

import numpy as np
from PIL import Image

from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, CARTA, CARTA2, CLARO, E, ESPACIOS, LINEA, NOCHE, ORO, ORO2, RAIZ, RES, SUAVE, VERDE, Lienzo, piezas, tono, velo

#: La cuadrícula, dentro del cofre: x de cada columna, y de cada fila.
X, Y, SALE = (8, 26, 44), (36, 54, 72), 80
#: Dónde se apoya cada renglón de materiales.
RENGLONES = [52.4 + 7.2 * n for n in range(6)]


def ficha(l, x, y, w, h, r=6):
    l.caja(x, y + 1, w, h, r, (10, 16, 32))
    l.caja(x, y, w, h, r, LINEA)
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, r - 0.7, CARTA)


def hueco(l, x, y):
    l.caja(x - 0.8, y - 0.8, 17.6, 17.6, 3, (9, 14, 27))
    l.caja(x - 0.1, y - 0.1, 16.2, 16.2, 2.4, (13, 20, 38))


def lista():
    l = Lienzo(4, 32, 168, 76)
    ficha(l, 5, 33.4, 166, 73.6)
    return velo(l.lista())


def ficha_objeto():
    """La tarjeta de un objeto en la lista: su hueco y, al lado, sitio para el nombre."""
    l = Lienzo(0, 0, 54, 18)
    l.caja(0.6, 0.6, 52.8, 16.8, 3.4, CARTA2)
    l.caja(0.6, 0.6, 17.6, 16.8, 3.4, (13, 20, 38))
    return velo(l.lista())


def foto(nombre):
    """La de su estancia, al final de la cabecera y fundida con ella."""
    x0, y0, w, h = 106, -2, 73, 34
    im = Image.open(RES / f"textures/gui/foto/{nombre}.png").convert("RGB")
    alto = im.height
    ancho = round(alto * w / h)
    im = im.crop(((im.width - ancho) // 2, 0, (im.width + ancho) // 2, alto)).resize((w * E, h * E), Image.Resampling.LANCZOS)
    l = Lienzo(x0, y0, w, h)
    # Recortada por la esquina redonda de la cabecera; por la izquierda y por abajo se apaga.
    l.caja(x0 - 20, -1, 177 - x0 + 20, 32.6, 6.4, BLANCO)
    l.caja(x0, 20, 177 - x0, 11.6, 0, BLANCO)
    a = np.asarray(l.lista().getchannel("A")).astype(float)
    x = np.clip(np.linspace(0, 1, w * E) * 1.9 - 0.25, 0, 1)
    a = a * (x * x * (3 - 2 * x))[None, :] * 0.92
    im.putalpha(Image.fromarray(a.round().astype("uint8")))
    return im.quantize(128, Image.Quantize.FASTOCTREE).convert("RGBA")


def receta():
    l = Lienzo(4, 32, 168, 76)
    ficha(l, 5, 33.4, 96, 73.6)
    ficha(l, 104, 33.4, 67, 73.6)
    # Dónde se fabrica
    l.caja(6.4, 90, 93.2, 15.8, 5, CARTA2)
    # La flecha
    for d, color in ((0.9, (10, 16, 32)), (0, SUAVE)):
        l.trazo([(65.6, 62 + d), (74.4, 62 + d)], 2.4, color)
        l.forma([(72.2, 57.4 + d), (77.4, 62 + d), (72.2, 66.6 + d)], color)
    l.texto("Materiales", 137.5, 43, 7, BLANCO, "ms")
    l.caja(110, 45.6, 55, 0.6, 0, LINEA)
    return velo(l.lista())


def casilla():
    l = Lienzo(0, 0, 18, 18)
    hueco(l, 1, 1)
    return velo(l.lista())


def sale():
    """Lo que se obtiene, con marco de oro y algo de luz alrededor."""
    l = Lienzo(0, 0, 22, 18)
    for k, a in ((0, 34), (0.5, 60)):
        l.caja(k, k * 0.6, 22 - 2 * k, 18 - 1.2 * k, 5, (255, 214, 110, a))
    l.caja(1.6, 0.2, 18.8, 17.6, 4, tono(CLARO, ORO2, 0, 18))
    l.caja(2.8, 1.2, 16.4, 15.6, 3, (62, 46, 20))
    return l.lista()


def marca(si):
    l = Lienzo(0, 0, 7, 7)
    l.disco(3.5, 3.5, 2.5, VERDE if si else (225, 98, 88))
    if si:
        l.trazo([(2.3, 3.6), (3.2, 4.5), (4.8, 2.6)], 0.8, BLANCO)
    else:
        l.trazo([(2.6, 2.6), (4.4, 4.4)], 0.8, BLANCO)
        l.trazo([(4.4, 2.6), (2.6, 4.4)], 0.8, BLANCO)
    return l.lista()


def flechas(x1, x2, y, r):
    x0 = int(x1) - 1
    l = Lienzo(x0, int(y) - 1, int(x2 + 2 * r) + 3 - x0, int(2 * r) + 3)
    for x, d in ((x1 + r, -1), (x2 + r, 1)):
        l.disco(x, y + r, r, LINEA)
        l.disco(x, y + r, r - 0.7, CARTA2)
        l.trazo([(x - 1.2 * d, y + r - 2.6), (x + 1.4 * d, y + r), (x - 1.2 * d, y + r + 2.6)], 1.2, BLANCO)
    return velo(l.lista()), x0, int(y) - 1


def buscar():
    l = Lienzo(117, 107, 55, 17)
    l.caja(118, 109.2, 53, 13.6, 6, (150, 88, 20))
    l.caja(118, 108, 53, 13.4, 6, tono((255, 226, 130), ORO, 108, 121))
    l.trazo([(130.6, 116.4), (133, 118.8)], 1.3, (62, 38, 8))
    l.disco(128.6, 114, 3.1, (62, 38, 8))
    l.disco(128.6, 114, 1.9, (255, 214, 104))
    l.texto("Buscar", 150, 117.6, 8, (62, 38, 8), "ms")
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("recetas_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"recetas_{nombre}")

    trozos = {
        "lista": pieza(lista(), 4, 32, "lista"), "receta": pieza(receta(), 4, 32, "receta"), "buscar": pieza(buscar(), 117, 107, "buscar"),
        "flechas_lista": pieza(*flechas(62.4, 99.6, 108.3, 7), "flechas_lista"), "flechas_receta": pieza(*flechas(114.6, 146.6, 91, 7), "flechas_receta"),
        "fichas": [pieza(ficha_objeto(), 7 + 54 * c, 35 + 18 * f, "ficha") for f in range(4) for c in range(3)],
        "fotos": {n: pieza(foto(n), 106, -2, f"foto_{n}") for n in (f"mueble_{m}" for m in ("salon", "dormitorio", "cocina", "bano", "jardin", "asientos", "almacenaje", "iluminacion", "estatuas", "adornos"))},
        "casillas": [pieza(casilla(), x - 1, y - 1, "casilla") for y in Y for x in X],
        "salen": [pieza(sale(), SALE - 3, y - 1, "sale") for y in Y],
        "si": [pieza(marca(True), 106, round(y - 5.4), "si") for y in RENGLONES], "no": [pieza(marca(False), 106, round(y - 5.4), "no") for y in RENGLONES],
    }
    (RES / "font/recetas.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for t in (("nombre", 13, 13), ("nombre_chico", 9, 12), ("hoja_lista", 6.4, 117.4), ("hoja_receta", 5.8, 100), ("donde", 6.4, 100.2), *((f"ficha{f}_{n}", 5.4, 35 + 18 * f + y) for f in range(4) for n, y in enumerate((7.9, 10.9, 14.3))), *((f"fichita{f}_{n}", 4.7, 35 + 18 * f + y) for f in range(4) for n, y in enumerate((8, 10.6, 13.6))), *((f"renglon{n}", 5.8, y) for n, y in enumerate(RENGLONES))):
        medidas |= dict([escritura("recetas_" + t[0], *t[1:])])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_recetas.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
