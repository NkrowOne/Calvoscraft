#!/usr/bin/env python3
"""Dibuja las pestañas de la armería y la etiqueta grande de los kits. Lo demás es común a todos los puestos: puesto.py."""
import json

import puesto
from generar_menu_calvomatica import CLARO, HONDO, escritura, moneda
from generar_menu_ivy import ESPACIOS, RAIZ, RES, TINTA, Lienzo, piezas, tono

PESTANAS = (("Básico", 5, 29.5), ("Kits", 36.5, 21), ("Armas", 59.5, 29.5), ("Pociones", 91, 36.5), ("Mis armas", 129.5, 42))
KITS = ("Guerrero", "Arquero", "Campeón")


def pestana(n):
    l = Lienzo(4, 19, 168, 16)
    puesto.pestanas(l, PESTANAS, n)
    return l.lista()


def kits():
    """El nombre de cada uno en su estante, y la etiqueta grande del precio."""
    l = Lienzo(4, 33, 168, 103)
    for y, nombre in zip(puesto.ESTANTES, KITS):
        l.texto(nombre, 10, y + 23.8, 6.6, TINTA)
        l.caja(118, y - 0.2, 51, 24.6, 5, (96, 54, 10))
        l.caja(118, y - 1, 51, 24, 5, tono(CLARO, (190, 116, 24), y - 1, y + 23))
        l.caja(119, y, 49, 22, 4.2, HONDO)
    return l.lista()


def una_moneda(f):
    y = 47 + 36 * f
    l = Lienzo(120, y - 8, 16, 16)
    moneda(l, 127.6, y - 0.4, 6)
    return l.lista()


def en_tumba():
    """En lugar del precio: su tumba sigue protegida."""
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (74, 78, 92))
    l.texto("Tumba", 9, 5.9, 4.7, (244, 247, 255), "ms")
    return l.lista()


def expuesta():
    """En lugar del precio: la tiene expuesta en su parcela."""
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (30, 70, 140))
    l.texto("Parcela", 9, 5.7, 4.1, (244, 247, 255), "ms")
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("armeria_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "pestanas": [piezas(puesto.tenir(pestana(n), *puesto.COLORES["armeria"]), 4, 19, letras, prov, f"armeria_pestana{n}") for n in range(len(PESTANAS))],
        "kits": piezas(kits(), 4, 33, letras, prov, "armeria_kits"),
        "monedas": [piezas(una_moneda(f), 120, 39 + 36 * f, letras, prov, f"armeria_moneda{f}") for f in range(3)],
        "tumbas": [puesto.suelta(en_tumba(), y + 17, letras, prov, f"armeria_tumba{f}") for f, y in enumerate(puesto.ESTANTES)],
        "expuestas": [puesto.suelta(expuesta(), y + 17, letras, prov, f"armeria_expuesta{f}") for f, y in enumerate(puesto.ESTANTES)],
    }
    (RES / "font/armeria.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [(f"armeria_{nombre}{f}", tam, y + 36 * f) for f in range(3) for nombre, tam, y in (("precio", 9, 49.8), ("aviso", 7, 49.2), ("vacio", 7, 45.4))]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_armeria.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
