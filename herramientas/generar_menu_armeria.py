#!/usr/bin/env python3
"""Dibuja las pestañas de la armería y la etiqueta grande de los kits. Lo demás es común a todos los puestos: puesto.py."""
import json

import puesto
from generar_menu_calvomatica import escritura, moneda
from generar_menu_ivy import BLANCO, ESPACIOS, RAIZ, RES, Lienzo, piezas

PESTANAS = (("Básico", 5, 37.5), ("Kits", 44.5, 33.5), ("Armas", 80.5, 33.5), ("Provisiones", 116.5, 54.5))
KITS = ("Guerrero", "Arquero", "Campeón")


def pestana(n):
    l = Lienzo(4, 19, 168, 16)
    puesto.pestanas(l, PESTANAS, n)
    return l.lista()


def kits():
    """El nombre de cada uno en su estante, y la etiqueta grande del precio."""
    l = Lienzo(4, 33, 168, 103)
    for y, nombre in zip(puesto.ESTANTES, KITS):
        l.texto(nombre, 10, y + 25.6, 6.6, BLANCO)
    return l.lista()


def una_moneda(f):
    y = 47 + 36 * f
    l = Lienzo(120, y - 11, 16, 16)
    moneda(l, 127.6, y - 3.4, 5.4)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("armeria_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "pestanas": [piezas(pestana(n), 4, 19, letras, prov, f"armeria_pestana{n}") for n in range(4)],
        "kits": piezas(kits(), 4, 33, letras, prov, "armeria_kits"),
        "monedas": [piezas(una_moneda(f), 120, 36 + 36 * f, letras, prov, f"armeria_moneda{f}") for f in range(3)],
    }
    (RES / "font/armeria.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [(f"armeria_{nombre}{f}", tam, y + 36 * f) for f in range(3) for nombre, tam, y in (("precio", 9, 46.8), ("aviso", 7, 46.2))]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_armeria.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
