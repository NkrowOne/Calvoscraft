#!/usr/bin/env python3
"""Dibuja la ventana de la mochila, de una a tres filas, con sus dos botones debajo. Toma el color de la tela."""
import json
import math

import numpy as np
from PIL import Image

from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, BRONCE, CLARO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, X0, Y0, Lienzo, panel, piezas, tono
from puesto import tenir
from generar_mochilas import retrato

OLIVA = (84, 0.62)
NOMBRES = ("Mochila pequeña", "Mochila mediana", "Mochila grande")
PIEL, PIEL2 = (150, 94, 52), (104, 62, 34)


def fondo(talla, color=OLIVA):
    n = talla + 1
    filas = n + 1
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    inventario = 31 + 18 * filas
    l.caja(-4, -10, 184, inventario + 97, 9, (8, 13, 27))
    l.caja(-3, -9, 182, inventario + 95, 8, tono(CLARO, (190, 116, 24), -10, 136))
    l.caja(-1.8, -7.8, 179.6, inventario + 92.6, 7, NOCHE)
    l.caja(-1.8, -7.8, 179.6, 40, 7, tono(AZUL, AZUL2, -9, 30))
    l.caja(-1.8, 14, 179.6, inventario - 22, 0, tono(AZUL2, NOCHE, 14, inventario - 10))
    l.im = tenir(l.im, *color)
    im = retrato(f"mochila/explorador_{talla}", 480, 22)
    im = im.crop(im.getbbox())
    k = 23.5 * E * SS / im.height
    l.pegar(im.resize((round(im.width * k), round(im.height * k)), Image.Resampling.LANCZOS), 9 if talla == 0 else 10, -9)
    l.texto(NOMBRES[talla], 36, 3.4, 10, BLANCO)
    l.texto(f"{n * 9} huecos para llevar contigo", 36, 11.6, 6.4, (228, 236, 206))
    panel(l, 5, 15.4, 166, 18 * n + 3.4, 4.6)
    for y0, m in ((18, n), (inventario, 4)):
        for f in range(m):
            for c in range(9):
                y = y0 + f * 18 + (4 if y0 == inventario and f == 3 else 0)
                l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (15, 25, 52) if y0 == 18 else (26, 37, 64))
    l.im = tenir(l.im, *color)
    y = 19.4 + 18 * n
    for x, w, t in ((5, 82, "Ordenar"), (89, 82, "Guardar repetidos")):
        if t == "Ordenar":
            l.caja(x, y + 1, w, 13.4, 5, BRONCE)
            l.caja(x, y, w, 13.4, 5, tono(CLARO, ORO2, y - 3, y + 15))
        else:
            l.caja(x, y + 1, w, 13.4, 5, (36, 104, 60))
            l.caja(x, y, w, 13.4, 5, tono((132, 222, 158), (74, 172, 104), y, y + 14))
        l.texto(t, x + w / 2, y + 9, 6.6, TINTA if t == "Ordenar" else (10, 44, 24), "ms")
    l.caja(-1.8, inventario - 11, 179.6, 0.8, 0, (190, 116, 24))
    l.texto("Tu inventario", 9, inventario - 3.4, 5.8, (150, 160, 128))
    return l.lista()


def main():
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"fondos": [piezas(fondo(t), X0, Y0, letras, prov, f"mochila_fondo{t}") for t in range(3)]}
    (RES / "font/mochila.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_mochila.json").write_text(json.dumps(trozos) + "\n")


if __name__ == "__main__":
    main()
    fondo(1).save("/tmp/menu.png")
