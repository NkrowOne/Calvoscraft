#!/usr/bin/env python3
"""Dibuja lo que comparten todos los menús, para que midan lo mismo: los botones del pie, el rótulo que separa la lista de la ficha y la tarjeta de la ficha. Lo coloca Pie.java.

Medidas del panel, en píxeles del cofre: 176 de ancho por 222 de alto, con contenido de 5 a 171.
    Sin inventario: la lista, de 34,5 a 125; el rótulo, de 126 a 138; la ficha, de 139 a 193; el pie, en 198.
    Con inventario: el contenido, hasta 105; el pie, en 110, y debajo el inventario.
    python3 generar_pie.py
"""
import json
import math

import puesto
from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, CARTA, CARTA2, CORAL, ESPACIOS, ORO, ORO2, RAIZ, RES, VERDE, Lienzo, piezas, velo
from puesto import para_tenir, suelta

#: Dónde va el pie: con el inventario debajo y en el panel entero.
ALTURAS = (110, 198)
#: Lo que mide cada botón y dónde empieza dentro de su dibujo: los que van en 61,5 se colocan en 61 y llevan dentro ese medio píxel, para coincidir con el contorno del modpack.
ANCHOS = {"53": (53, 0), "54": (53, 0.5), "110": (109.5, 0.5), "166": (166, 0)}
COLORES = {"aceptar": (ORO, ORO2), "entregar": (VERDE, (52, 146, 80)), "dejar": (CARTA2, (20, 30, 54)), "seguro": (CORAL, (186, 72, 78))}
ALTO = 14.6
#: Lo que puede medir el hueco de un precio, dentro de su botón: el servidor elige el más justo.
HUECOS = range(20, 74, 2)


def boton(cual, color=None, sombra=None):
    """@param color None, para el que no es el principal: lo tiñe el servidor"""
    ancho, x = ANCHOS[cual]
    l = Lienzo(0, 0, math.ceil(ancho + x) + 1, 18)
    if color is None:
        para_tenir(l, x, 0, ancho, ALTO)
        return l.lista()
    l.caja(x, 1.4, ancho, 15.2, 6, sombra)
    l.caja(x, 0, ancho, ALTO, 6, color)
    return velo(l.lista()) if color == CARTA2 else l.lista()


def hueco(ancho):
    """El de un precio, a la derecha de lo que hace el botón: oscuro, para que la moneda se vea encendida. Deja ver algo de lo de debajo y así vale para todos los colores."""
    l = Lienzo(0, 0, ancho + 1, 18)
    l.caja(0, 2, ancho, ALTO - 4, 4.4, (20, 10, 2, 120))
    l.caja(0.4, 2.5, ancho - 0.8, ALTO - 4.9, 4, (26, 15, 4, 190))
    return l.lista()


def flecha():
    """La de «Volver», encima de su botón."""
    l = Lienzo(0, 0, 12, 18)
    l.trazo([(10.4, 4.4), (7.4, 7.3), (10.4, 10.2)], 1.3, BLANCO)
    return l.lista()


def ficha():
    l = Lienzo(4, 138, 168, 57)
    l.caja(5, 139.5, 166, 53.5, 6, CARTA2)
    l.caja(5.8, 140.3, 164.4, 51.9, 5.3, CARTA)
    return velo(l.lista())


def tarima():
    """A la izquierda de la ficha: tres focos y una tarima dorada, para un objeto en grande (Vitrina.java). La de las tiendas es puesto.ficha."""
    l = Lienzo(8, 142, 52, 48)
    puesto.tarima(l, lambda y: (0, 0, 0, round(56 + 60 * min(1, max(0, (y - 144) / 44)))), BLANCO)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("pie_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"ficha": piezas(ficha(), 4, 138, letras, prov, "pie_ficha"), "tarima": piezas(tarima(), 8, 142, letras, prov, "pie_tarima"), "botones": [], "flecha": [], "huecos": []}
    for n, y in enumerate(ALTURAS):
        trozos["botones"].append({c: {w: suelta(boton(w, *q), y, letras, prov, f"pie_{c}{w}_{n}") for w in ANCHOS} for c, q in (COLORES | {"otro": ()}).items()})
        trozos["flecha"].append(suelta(flecha(), y, letras, prov, f"pie_flecha_{n}"))
        trozos["huecos"].append({w: suelta(hueco(w), y, letras, prov, f"pie_hueco{w}_{n}") for w in HUECOS})
    (RES / "font/pie.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [(f"pie_{nombre}{n}", tam, y + dy) for n, y in enumerate(ALTURAS) for nombre, tam, dy in (("boton", 8, 10.3), ("chico", 6.4, 9.7), ("menudo", 5.6, 9.4))]
    textos.append(("pie_rotulo", 6.6, 134.8))
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_pie.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
