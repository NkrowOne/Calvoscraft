#!/usr/bin/env python3
"""Dibuja «Mi baúl», de una a cuatro filas según lo ampliado que esté, con sus botones debajo. Aquí las casillas guardan objetos de verdad."""
import json

from puesto import tenir
from generar_iconos_titulo import baul
from generar_menu_calvomatica import escritura
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, BRONCE, CLARO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, X0, Y0, Lienzo, panel, piezas, tono

#: El color del baúl, como el de la parcela (ver tenir en puesto.py).
MORADO = (268, 0.85)
#: Dónde empieza y cuánto mide cada botón, si va por páginas. El hueco de la que falta es para «Ampliar».
PAGINAS = ((5, 37), (43.5, 35), (80, 35))
AMPLIAR, GUARDAR = (5, 110), (117, 54)


def fondo(filas, casillas):
    """@param filas las del cofre, que deciden dónde cae el inventario; @param casillas cuántas de ellas guardan objetos"""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    inventario = 31 + 18 * filas
    l.caja(-4, -10, 184, inventario + 97, 9, (8, 13, 27))
    l.caja(-3, -9, 182, inventario + 95, 8, tono((198, 170, 232), (92, 70, 124), -10, 150))
    l.caja(-1.8, -7.8, 179.6, inventario + 92.6, 7, NOCHE)
    l.caja(-1.8, -7.8, 179.6, 40, 7, tono(AZUL, AZUL2, -9, 30))
    l.caja(-1.8, 14, 179.6, inventario - 22, 0, tono(AZUL2, NOCHE, 14, inventario - 10))
    l.im = tenir(l.im, *MORADO)
    figura = baul().revelar(round(25 * E * SS))
    l.pegar(figura, 6, -9.8)
    l.texto("Mi baúl", 36, 3.4, 10, BLANCO)
    panel(l, 5, 15.4, 166, 18 * casillas + 3.4, 4.6)
    l.caja(5, inventario - 10.5, 166, 91, 6, (13, 20, 38))
    for y0, n in ((18, casillas), (inventario, 4)):
        for f in range(n):
            for c in range(9):
                y = y0 + f * 18 + (4 if n == 4 and y0 == inventario and f == 3 else 0)
                l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (15, 25, 52) if y0 == 18 else (26, 37, 64))
    l.im = tenir(l.im, *MORADO)
    l.texto("Tu inventario", 9, inventario - 3.4, 5.8, (120, 137, 175))
    return l.lista()


def cerrada(f):
    """Una fila de la que solo se puede sacar: no es suya."""
    l = Lienzo(4, 16 + 18 * f, 168, 20)
    for c in range(9):
        l.caja(8 + c * 18 - 0.6, 18 + 18 * f - 0.6, 17.2, 17.2, 3, (74, 88, 122))
        l.caja(8 + c * 18, 18 + 18 * f, 16, 16, 2.4, (40, 50, 78))
    return tenir(l.lista(), *MORADO)


def botones(filas, paginas, elegida=0):
    y = 18 * filas
    l = Lienzo(4, 20 + y, 168, 18)
    y += 20.9

    def dorado(x, w, t):
        l.caja(x, y + 1, w, 13.4, 6, BRONCE)
        l.caja(x, y, w, 13.4, 6, tono(CLARO, ORO2, y - 3, y + 15))
        l.texto(t, x + w / 2, y + 9, 6.6, TINTA, "ms")

    def otro(x, w, t):
        l.caja(x, y, w, 13.4, 6, (92, 132, 200))
        l.caja(x + 0.7, y + 0.7, w - 1.4, 12, 5.3, tono((44, 74, 132), (30, 52, 98), y, y + 14))
        l.texto(t, x + w / 2, y + 9, 6.6, (205, 219, 244), "ms")

    if paginas == 1:
        dorado(*AMPLIAR, "Ampliar el baúl")
    for p, (x, w) in enumerate(PAGINAS if paginas > 1 else ()):
        if p >= paginas:
            otro(x, w, "Ampliar")
        else:
            (dorado if p == elegida else otro)(x, w, f"Página {p + 1}")
    x, w = GUARDAR
    l.caja(x, y + 1, w, 13.4, 6, (36, 104, 60))
    l.caja(x, y, w, 13.4, 6, tono((132, 222, 158), (74, 172, 104), y, y + 14))
    l.texto("Guardar todo", x + w / 2, y + 9, 6.6, (10, 44, 24), "ms")
    return tenir(l.lista(), *MORADO)


def main():
    for viejo in (RES / "textures/font").glob("baul_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pie(filas, *que):
        return piezas(botones(filas, *que), 4, 20 + 18 * filas, letras, prov, "baul_pie" + "_".join(map(str, (filas, *que))))

    trozos = {
        "fondos": [piezas(fondo(n + 1, n), X0, Y0, letras, prov, f"baul_fondo{n}") for n in range(1, 5)],
        "cerradas": [piezas(cerrada(f), 4, 16 + 18 * f, letras, prov, f"baul_cerrada{f}") for f in range(4)],
        "una": [pie(n, 1) for n in range(1, 4)],
        "dos": [pie(3, 2, p) for p in range(2)],
        "tres": [pie(4, 3, p) for p in range(3)],
    }
    (RES / "font/baul.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict([escritura("baul_frase", 6.4, 11.4)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_baul.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
