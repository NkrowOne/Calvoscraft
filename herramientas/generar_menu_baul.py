#!/usr/bin/env python3
"""Dibuja «Mi baúl»: el normal, de seis filas, y el ampliado, de cuatro con sus páginas debajo. Aquí las casillas guardan objetos de verdad."""
import json

from puesto import tenir
from generar_iconos_titulo import baul
from generar_menu_calvomatica import escritura
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, BRONCE, CLARO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, X0, Y0, Lienzo, panel, piezas, tono

#: El color del baúl, como el de la parcela (ver tenir en puesto.py).
MORADO = (268, 0.85)
#: Dónde empieza y cuánto mide cada botón del ampliado.
PAGINAS = ((5, 37), (43.5, 35), (80, 35))
GUARDAR = (117, 54)


def fondo(filas, casillas):
    """@param filas las del cofre, que deciden dónde cae el inventario; @param casillas cuántas de ellas guardan objetos"""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    inventario = 31 + 18 * filas
    l.caja(-4, -10, 184, inventario + 97, 9, (8, 13, 27))
    l.caja(-3, -9, 182, inventario + 95, 8, tono(CLARO, (190, 116, 24), -10, 136))
    l.caja(-1.8, -7.8, 179.6, inventario + 92.6, 7, NOCHE)
    l.caja(-1.8, -7.8, 179.6, 40, 7, tono(AZUL, AZUL2, -9, 30))
    l.caja(-1.8, 14, 179.6, inventario - 22, 0, tono(AZUL2, NOCHE, 14, inventario - 10))
    l.im = tenir(l.im, *MORADO)
    figura = baul().revelar(round(25 * E * SS))
    l.pegar(figura, 6, -9.8)
    l.texto("Mi baúl", 36, 3.4, 10, BLANCO)
    panel(l, 5, 15.4, 166, 18 * casillas + 3.4, 4.6)
    for y0, n in ((18, casillas), (inventario, 4)):
        for f in range(n):
            for c in range(9):
                y = y0 + f * 18 + (4 if n == 4 and y0 == inventario and f == 3 else 0)
                l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (15, 25, 52) if y0 == 18 else (26, 37, 64))
    l.im = tenir(l.im, *MORADO)
    l.caja(-1.8, inventario - 11, 179.6, 0.8, 0, (190, 116, 24))
    l.texto("Tu inventario", 9, inventario - 3.4, 5.8, (120, 137, 175))
    return l.lista()


def botones(elegida):
    l = Lienzo(4, 90, 168, 18)
    for p, (x, w) in enumerate(PAGINAS):
        if p == elegida:
            l.caja(x, 92.4, w, 13.4, 5, BRONCE)
            l.caja(x, 91.4, w, 13.4, 5, tono(CLARO, ORO2, 88, 106))
        else:
            l.caja(x, 91.4, w, 13.4, 5, (92, 132, 200))
            l.caja(x + 0.7, 92.1, w - 1.4, 12, 4.4, tono((44, 74, 132), (30, 52, 98), 91, 105))
        l.texto(f"Página {p + 1}", x + w / 2, 100.4, 6.6, TINTA if p == elegida else (205, 219, 244), "ms")
    x, w = GUARDAR
    l.caja(x, 92.4, w, 13.4, 5, (36, 104, 60))
    l.caja(x, 91.4, w, 13.4, 5, tono((132, 222, 158), (74, 172, 104), 91, 105))
    l.texto("Guardar todo", x + w / 2, 100.4, 6.6, (10, 44, 24), "ms")
    return tenir(l.lista(), *MORADO)


def main():
    for viejo in (RES / "textures/font").glob("baul_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "normal": piezas(fondo(6, 6), X0, Y0, letras, prov, "baul_normal"),
        "ampliado": piezas(fondo(5, 4), X0, Y0, letras, prov, "baul_ampliado"),
        "paginas": [piezas(botones(p), 4, 90, letras, prov, f"baul_pagina{p}") for p in range(3)],
    }
    (RES / "font/baul.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict([escritura("baul_frase", 6.4, 11.4)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_baul.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
