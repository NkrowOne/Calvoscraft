#!/usr/bin/env python3
"""Dibuja lo que comparten todos los menús, para que midan lo mismo: los botones del pie, el rótulo que separa la lista de la ficha y la tarjeta de la ficha. Lo coloca Pie.java.

Medidas del panel, en píxeles del cofre: 176 de ancho por 222 de alto, con contenido de 5 a 171.
    Sin inventario: la lista, de 34,5 a 125; el rótulo, de 126 a 138; la ficha, de 139 a 193; el pie, en 198.
    Con inventario: el contenido, hasta 105; el pie, en 110, y debajo el inventario.
    python3 generar_pie.py
"""
import json

from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, CARTA, CARTA2, CORAL, ESPACIOS, ORO, ORO2, RAIZ, RES, VERDE, Lienzo, piezas, velo
from puesto import suelta

#: Dónde va el pie: con el inventario debajo y en el panel entero.
ALTURAS = (110, 198)
ANCHOS = (53, 110, 166)
COLORES = {"aceptar": (ORO, ORO2), "entregar": (VERDE, (52, 146, 80)), "dejar": (CARTA2, (20, 30, 54)), "seguro": (CORAL, (186, 72, 78))}
ALTO = 14.6


def boton(ancho, color, sombra, volver=False):
    l = Lienzo(0, 0, ancho + 1, 18)
    # El de la derecha empieza en 61,5: se coloca en 61 y lleva dentro ese medio píxel, para coincidir con el contorno del modpack.
    x = 0.5 if ancho == 110 else 0
    l.caja(x, 1.4, ancho - x, 15.2, 6, sombra)
    l.caja(x, 0, ancho - x, ALTO, 6, color)
    if volver:
        l.trazo([(10.4, 4.4), (7.4, 7.3), (10.4, 10.2)], 1.2, BLANCO)
    return velo(l.lista()) if color == CARTA2 else l.lista()


def ficha():
    l = Lienzo(4, 138, 168, 57)
    l.caja(5, 139.5, 166, 53.5, 6, CARTA2)
    l.caja(5.8, 140.3, 164.4, 51.9, 5.3, CARTA)
    return velo(l.lista())


def main():
    for viejo in (RES / "textures/font").glob("pie_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"ficha": piezas(ficha(), 4, 138, letras, prov, "pie_ficha"), "botones": [], "volver": []}
    for n, y in enumerate(ALTURAS):
        trozos["botones"].append({c: {str(w): suelta(boton(w, *q), y, letras, prov, f"pie_{c}{w}_{n}") for w in ANCHOS} for c, q in COLORES.items()})
        trozos["volver"].append(suelta(boton(53, *COLORES["dejar"], True), y, letras, prov, f"pie_volver_{n}"))
    (RES / "font/pie.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [(f"pie_{nombre}{n}", tam, y + dy) for n, y in enumerate(ALTURAS) for nombre, tam, dy in (("boton", 8, 10.3), ("chico", 6.4, 9.7), ("menudo", 5.6, 9.4))]
    textos.append(("pie_rotulo", 6.6, 134.8))
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_pie.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
