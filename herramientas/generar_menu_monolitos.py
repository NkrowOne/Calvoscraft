#!/usr/bin/env python3
"""Dibuja el menú de los monolitos: el plano de la ciudad, con todos señalados, y sus nombres. El plano es el de generar_menu_inmobiliaria.py; el fondo, la cabecera y los botones, los de las misiones.

Hay que repetirlo si cambia el plano de la ciudad o alguno de los monolitos (herramientas/ciudad/monolitos.py).
    python3 generar_menu_monolitos.py
"""
import json

from generar_menu_inmobiliaria import SOMBRA, en, mapa
from generar_menu_ivy import BLANCO, CARTA, CARTA2, ESPACIOS, ORO, RES, Lienzo, piezas
from generar_menu_misiones import DATOS
from plano_ciudad import BARRIOS, datos

LINEAS = [34.5 + 18 * n for n in range(4)]
#: Dónde va cada uno a la derecha del plano (columna, línea). La plaza va en el botón de abajo.
CELDAS = {"plaza": None, "auditorio": (0, 0), "invernadero": (1, 0), "cerezo": (0, 1), "sur": (1, 1), "oeste": (0, 2), "este": (1, 2), "artes_o": (0, 3), "artes_e": (1, 3)}
COLUMNAS, ANCHO = (62, 117.5), 53.5


def rombo(l, x, y, r, color):
    l.forma([(x, y - r * 1.35), (x + r, y), (x, y + r * 1.35), (x - r, y)], color)


def cristal(l, x, y, r, barrio):
    """Como el que flota en el monolito: la mitad izquierda, más clara."""
    c = BARRIOS[barrio]
    rombo(l, x, y, r, c)
    l.forma([(x, y - r * 1.35), (x, y + r * 1.35), (x - r, y)], tuple(round(v + (255 - v) * 0.32) for v in c))


def celda(l, m, y, x):
    cristal(l, x + 6.6, y + 8, 2.9, m["barrio"])
    l.texto(m["n"], x + 12.4, y + 10.2, 6.2, BLANCO)


def senal(l, m, k=1.0):
    x, y = en(m["x"], m["z"])
    rombo(l, x, y, 3.1 * k, SOMBRA)
    rombo(l, x, y, 2.5 * k, BLANCO)
    cristal(l, x, y, 1.75 * k, m["barrio"])


def destinos(monolitos):
    l = Lienzo(4, 34, 168, 72)
    mapa(l, 0.42)
    for m in monolitos:
        senal(l, m)
        if CELDAS[m["id"]]:
            c, n = CELDAS[m["id"]]
            l.caja(COLUMNAS[c], LINEAS[n] + 0.8, ANCHO, 16, 5, SOMBRA)
            l.caja(COLUMNAS[c], LINEAS[n], ANCHO, 16, 5, CARTA2)
            l.caja(COLUMNAS[c] + 0.7, LINEAS[n] + 0.7, ANCHO - 1.4, 14.6, 4.4, CARTA)
            celda(l, m, LINEAS[n], COLUMNAS[c])
    return l.lista()


def aqui(m):
    """En el que se está: con un aro en el plano."""
    x, y = en(m["x"], m["z"])
    l = Lienzo(int(x) - 7, int(y) - 7, 15, 15)
    l.disco(x, y, 5.6, SOMBRA)
    l.disco(x, y, 5, ORO)
    l.disco(x, y, 3.9, SOMBRA)
    senal(l, m)
    return l.lista()


def marco(m):
    """Su nombre, con el borde dorado."""
    c, n = CELDAS[m["id"]]
    x, y = COLUMNAS[c], LINEAS[n]
    l = Lienzo(int(x) - 1, int(y), round(ANCHO) + 3, 18)
    l.caja(x, y, ANCHO, 16, 5, ORO)
    l.caja(x + 1, y + 1, ANCHO - 2, 14, 4, CARTA)
    celda(l, m, y, x)
    return l.lista()


def cerrar():
    l = Lienzo(4, 107, 56, 19)
    l.caja(5, 109.4, 53, 15.2, 6, (20, 30, 54))
    l.caja(5, 108, 53, 14.6, 6, CARTA2)
    l.texto("Cerrar", 31.5, 117.8, 7.4, BLANCO, "ms")
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("monolitos_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"monolitos_{nombre}")

    todos = datos()["monolitos"]
    trozos = {"destinos": pieza(destinos(todos), 4, 34, "destinos"), "cerrar": pieza(cerrar(), 4, 107, "cerrar"), "aqui": {}, "marcos": {}, "celdas": {k: v for k, v in CELDAS.items() if v}}
    for m in todos:
        x, y = en(m["x"], m["z"])
        trozos["aqui"][m["id"]] = pieza(aqui(m), int(x) - 7, int(y) - 7, f"aqui_{m['id']}")
        if CELDAS[m["id"]]:
            c, n = CELDAS[m["id"]]
            trozos["marcos"][m["id"]] = pieza(marco(m), int(COLUMNAS[c]) - 1, int(LINEAS[n]), f"marco_{m['id']}")
    (RES / "font/monolitos_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (DATOS / "menu_monolitos.json").write_text(json.dumps(trozos | {"medidas": {}}) + "\n")


if __name__ == "__main__":
    main()
