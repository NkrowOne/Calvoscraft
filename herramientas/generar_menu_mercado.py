#!/usr/bin/env python3
"""Dibuja lo propio del mercado: sus pestañas, el paso de página, lo vendido hoy y el aviso de la misión de Candela. Lo demás es común a todos los puestos: puesto.py."""
import json

import puesto
from generar_menu_calvomatica import HONDO, escritura, moneda
from generar_menu_ivy import BLANCO, ESPACIOS, RAIZ, RES, TINTA, Lienzo, piezas, tono

PESTANAS = (("Comprar", 5, 38), ("Vender", 44.5, 33.5), ("Jugadores", 79.5, 48.5))


def pestana(n):
    l = Lienzo(4, 19, 126, 16)
    puesto.pestanas(l, PESTANAS, n)
    return l.lista()


def paginas():
    """Las dos flechas, con sitio en medio para el número."""
    l = Lienzo(129, 19, 43, 16)
    l.caja(129.5, 20.2, 41.5, 12.4, 6.2, HONDO)
    for x, s in ((130, -1), (156, 1)):
        l.caja(x, 20.7, 14.5, 11.4, 5.7, tono((92, 132, 200), (44, 74, 132), 20, 33))
        m = x + 7.2
        l.trazo([(m - 1.4 * s, 23.6), (m + 1.4 * s, 26.4), (m - 1.4 * s, 29.2)], 1.5, BLANCO)
    return l.lista()


def tope():
    """Lo que ha vendido hoy de lo que se puede vender."""
    l = Lienzo(129, 19, 43, 16)
    l.caja(129.5, 20.2, 41.5, 12.4, 6.2, (92, 132, 200))
    l.caja(130.2, 20.9, 40.1, 11, 5.5, HONDO)
    moneda(l, 136, 26.2, 4)
    return l.lista()


def mision():
    """Una nota sujeta al primer estante."""
    l = Lienzo(5, 51, 21, 14)
    l.caja(6.2, 53.2, 18.6, 9.8, 4.9, (60, 34, 8))
    l.caja(6.2, 52.6, 18.6, 9.8, 4.9, tono((255, 250, 232), (236, 216, 172), 52, 63))
    l.disco(15.5, 53.2, 1.1, (214, 72, 72))
    l.texto("Misión", 15.5, 60.2, 5.2, TINTA, "ms")
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("mercado_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "pestanas": [piezas(puesto.tenir(pestana(n), *puesto.COLORES["mercado"]), 4, 19, letras, prov, f"mercado_pestana{n}") for n in range(3)],
        "paginas": piezas(puesto.tenir(paginas(), *puesto.COLORES["mercado"]), 129, 19, letras, prov, "mercado_paginas"),
        "tope": piezas(puesto.tenir(tope(), *puesto.COLORES["mercado"]), 129, 19, letras, prov, "mercado_tope"),
        "mision": piezas(mision(), 5, 51, letras, prov, "mercado_mision"),
    }
    (RES / "font/mercado.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict(escritura(*t) for t in (("mercado_pagina", 6, 28.5), ("mercado_tope", 6.2, 28.6)))
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_mercado.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
