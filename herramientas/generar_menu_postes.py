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

#: En la lista de Bedrock y sin los gráficos, dónde va cada uno (columna, línea).
CELDAS = {"auditorio": (0, 0), "invernadero": (1, 0), "cerezo": (0, 1), "sur": (1, 1), "oeste": (0, 2), "este": (1, 2), "artes_o": (0, 3), "artes_e": (1, 3), "palacio": (0, 4), "plaza": (1, 4)}
#: A la derecha del plano, de norte a sur: x, fila del menú (de 1 a 8) y ancho. A la plaza se va con el botón de abajo.
SITIOS = {"cerezo": (97.5, 1, 73.5), "auditorio": (97.5, 2, 73.5), "invernadero": (97.5, 3, 73.5), "oeste": (97.5, 4, 36), "este": (135, 4, 36), "sur": (97.5, 5, 73.5), "artes_o": (97.5, 6, 73.5), "artes_e": (97.5, 7, 73.5), "palacio": (97.5, 8, 73.5)}
ALTO = 16.2


def hueco(m):
    """Esquina de su casilla. Las mismas cuentas que en MenuPostes.java."""
    x, f, w = SITIOS[m["id"]]
    return x, (17.2 if f < 6 else 31.4) + 18 * f, w


def rombo(l, x, y, r, color):
    l.forma([(x, y - r * 1.35), (x + r, y), (x, y + r * 1.35), (x - r, y)], color)


def cristal(l, x, y, r, barrio):
    """Como el que flota en el poste: la mitad izquierda, más clara."""
    c = BARRIOS[barrio]
    rombo(l, x, y, r, c)
    l.forma([(x, y - r * 1.35), (x, y + r * 1.35), (x - r, y)], tuple(round(v + (255 - v) * 0.32) for v in c))


def celda(l, m, x, y, w):
    cristal(l, x + 7, y + 8.1, 2.9, m["barrio"])
    l.texto(m["n"] if w > 40 else m["n"].removeprefix("Barrio "), x + 13.4, y + 10.4, 6.4, BLANCO)


def senal(l, m, k=1.0):
    x, y = en(m["x"], m["z"])
    rombo(l, x, y, 3.1 * k, SOMBRA)
    rombo(l, x, y, 2.5 * k, BLANCO)
    cristal(l, x, y, 1.75 * k, m["barrio"])


def destinos(postes):
    l = Lienzo(4, 34, 168, 161)
    mapa(l, 0.42)
    for m in postes:
        senal(l, m)
        if m["id"] in SITIOS:
            x, y, w = hueco(m)
            l.caja(x, y + 0.8, w, ALTO, 5, SOMBRA)
            l.caja(x, y, w, ALTO, 5, CARTA2)
            l.caja(x + 0.7, y + 0.7, w - 1.4, ALTO - 1.4, 4.4, CARTA)
            celda(l, m, x, y, w)
    l.texto("Barrio de las Artes", 100, 134.8, 6.6, BLANCO)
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
    x, y, w = hueco(m)
    l = Lienzo(int(x), int(y), round(w) + 2, 18)
    l.caja(x, y, w, ALTO, 5, ORO)
    l.caja(x + 1, y + 1, w - 2, ALTO - 2, 4, CARTA)
    celda(l, m, x, y, w)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("postes_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"postes_{nombre}")

    todos = datos()["postes"]
    trozos = {"destinos": pieza(velo(destinos(todos)), 4, 34, "destinos"), "aqui": {}, "marcos": {}, "celdas": CELDAS, "sitios": SITIOS}
    for m in todos:
        x, y = en(m["x"], m["z"])
        trozos["aqui"][m["id"]] = pieza(aqui(m), int(x) - 7, int(y) - 7, f"aqui_{m['id']}")
        if m["id"] in SITIOS:
            x, y, _ = hueco(m)
            trozos["marcos"][m["id"]] = pieza(marco(m), int(x), int(y), f"marco_{m['id']}")
    (RES / "font/postes_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (DATOS / "menu_postes.json").write_text(json.dumps(trozos | {"medidas": {}}) + "\n")


if __name__ == "__main__":
    main()
