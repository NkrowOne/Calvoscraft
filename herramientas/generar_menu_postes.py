#!/usr/bin/env python3
"""Dibuja el menú de los postes: el plano de la ciudad, con todos señalados, y sus nombres. El plano es el de generar_menu_inmobiliaria.py; el fondo, la cabecera y los botones, los de las misiones.

Hay que repetirlo si cambia el plano de la ciudad o alguno de los postes (herramientas/ciudad/postes.py).
    python3 generar_menu_postes.py
"""
import json

from generar_menu_inmobiliaria import SOMBRA, en, mapa
from generar_menu_ivy import BLANCO, CARTA, CARTA2, ESPACIOS, ORO, RES, Lienzo, piezas, velo
from generar_menu_misiones import DATOS
from plano_ciudad import BARRIOS, datos

LINEAS = [34.5 + 18 * n for n in range(4)]
#: Dónde va cada uno a la derecha del plano (primer hueco, línea y cuántos huecos ocupa, de los seis de la línea). La plaza va en el botón de abajo.
CELDAS = {"plaza": None, "auditorio": (0, 0, 3), "invernadero": (3, 0, 3), "cerezo": (0, 1, 3), "sur": (3, 1, 3), "oeste": (0, 2, 3), "este": (3, 2, 3), "artes_o": (0, 3, 2), "palacio": (2, 3, 2), "artes_e": (4, 3, 2)}


def hueco(m):
    """Esquina y ancho de su casilla. Las mismas cuentas que en MenuPostes.java."""
    c, n, k = CELDAS[m["id"]]
    return 62 + 18.5 * c, LINEAS[n], 18.5 * k - 2


def rombo(l, x, y, r, color):
    l.forma([(x, y - r * 1.35), (x + r, y), (x, y + r * 1.35), (x - r, y)], color)


def cristal(l, x, y, r, barrio):
    """Como el que flota en el poste: la mitad izquierda, más clara."""
    c = BARRIOS[barrio]
    rombo(l, x, y, r, c)
    l.forma([(x, y - r * 1.35), (x, y + r * 1.35), (x - r, y)], tuple(round(v + (255 - v) * 0.32) for v in c))


def celda(l, m, y, x):
    cristal(l, x + 6.6, y + 8, 2.9, m["barrio"])
    if CELDAS[m["id"]][2] == 3:
        l.texto(m["n"], x + 12.4, y + 10.2, 6.2, BLANCO)
    else:  # las estrechas, en dos líneas si hace falta
        partes = m["n"].split(", ")
        for i, t in enumerate(partes):
            l.texto(t, x + 11.6, y + 9.9 - 3 * (len(partes) - 1) + 6 * i, 5.4, BLANCO)


def senal(l, m, k=1.0):
    x, y = en(m["x"], m["z"])
    rombo(l, x, y, 3.1 * k, SOMBRA)
    rombo(l, x, y, 2.5 * k, BLANCO)
    cristal(l, x, y, 1.75 * k, m["barrio"])


def destinos(postes):
    l = Lienzo(4, 34, 168, 72)
    mapa(l, 0.42)
    for m in postes:
        senal(l, m)
        if CELDAS[m["id"]]:
            x, y, ancho = hueco(m)
            l.caja(x, y + 0.8, ancho, 16, 5, SOMBRA)
            l.caja(x, y, ancho, 16, 5, CARTA2)
            l.caja(x + 0.7, y + 0.7, ancho - 1.4, 14.6, 4.4, CARTA)
            celda(l, m, y, x)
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
    x, y, ancho = hueco(m)
    l = Lienzo(int(x) - 1, int(y), round(ancho) + 3, 18)
    l.caja(x, y, ancho, 16, 5, ORO)
    l.caja(x + 1, y + 1, ancho - 2, 14, 4, CARTA)
    celda(l, m, y, x)
    return l.lista()


def cerrar():
    l = Lienzo(4, 107, 56, 19)
    l.caja(5, 109.4, 53, 15.2, 6, (20, 30, 54))
    l.caja(5, 108, 53, 14.6, 6, CARTA2)
    l.texto("Cerrar", 31.5, 117.8, 7.4, BLANCO, "ms")
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("postes_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"postes_{nombre}")

    todos = datos()["postes"]
    trozos = {"destinos": pieza(velo(destinos(todos)), 4, 34, "destinos"), "cerrar": pieza(velo(cerrar()), 4, 107, "cerrar"), "aqui": {}, "marcos": {}, "celdas": {k: v for k, v in CELDAS.items() if v}}
    for m in todos:
        x, y = en(m["x"], m["z"])
        trozos["aqui"][m["id"]] = pieza(aqui(m), int(x) - 7, int(y) - 7, f"aqui_{m['id']}")
        if CELDAS[m["id"]]:
            x, y, _ = hueco(m)
            trozos["marcos"][m["id"]] = pieza(marco(m), int(x) - 1, int(y), f"marco_{m['id']}")
    (RES / "font/postes_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (DATOS / "menu_postes.json").write_text(json.dumps(trozos | {"medidas": {}}) + "\n")


if __name__ == "__main__":
    main()
