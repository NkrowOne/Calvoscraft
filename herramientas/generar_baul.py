#!/usr/bin/env python3
"""Dibuja el baúl morado de las parcelas: el cuerpo y la tapa por separado, para que se abra (ver BaulMorado.java).

  python3 generar_baul.py
"""
from modelador import Modelo, azar, mezcla, por

MORADO, OSCURO, CLARO = (124, 66, 184), (74, 36, 116), (164, 108, 222)
ORO, ORO2 = (246, 194, 62), (190, 128, 30)
DENTRO = (38, 20, 58)
ALTO = 9  # hasta donde llega el cuerpo; encima, la tapa


def tablas(p):
    """Tablas a lo largo con su junta, y un brillo suave arriba de cada una."""
    alto = p.y if p.cara not in ("up", "down") else p.z + 7
    fila = alto % 4.5
    c = mezcla(MORADO, CLARO, 0.28 if fila > 3.6 else 0)
    if fila < 0.5:
        c = OSCURO
    return por(c, 0.94 + 0.12 * azar(p.cara, int(alto / 4.5), int(p.lado * 0.7 + 40)))


def oro(p):
    k = 1.12 if p.j == 0 or p.i == 0 else 1.0
    return ORO2 if p.j == p.h - 1 or p.i == p.w - 1 else por(ORO, k - 0.05 * azar(p.i, p.j, p.cara))


def cantoneras(m, y0, y1):
    """Las cuatro esquinas, un pelo por fuera de la madera."""
    for x in (-7.2, 5.2):
        for z in (-7.2, 5.2):
            m.caja(x, y0, z, x + 2, y1, z + 2, oro)


def cuerpo():
    m = Modelo("cuerpo", (0, 0, 0), detalle=2)
    m.caja(-7, 0, -7, 7, ALTO, 7, tablas, caras=("north", "south", "east", "west", "down"))
    m.caja(-7, ALTO - 0.6, -7, 7, ALTO - 0.6, 7, DENTRO, caras=("up",))
    # El canto de arriba, para que abierto se vea hueco.
    for a, b in (((-7, -7), (7, -5.6)), ((-7, 5.6), (7, 7)), ((-7, -5.6), (-5.6, 5.6)), ((5.6, -5.6), (7, 5.6))):
        m.caja(a[0], ALTO - 0.6, a[1], b[0], ALTO, b[1], CLARO, caras=("up", "north", "south", "east", "west"))
    cantoneras(m, 0, ALTO + 0.03)
    return m


def tapa():
    m = Modelo("tapa", (0, ALTO, 7), detalle=2)
    m.caja(-7, ALTO, -7, 7, 14, 7, tablas)
    m.caja(-5.6, ALTO - 0.02, -5.6, 5.6, ALTO, 5.6, DENTRO, caras=("down",))
    cantoneras(m, ALTO - 0.05, 14.2)
    # El cierre es la corona de CalvosCraft.
    m.caja(-3, 7.4, -7.9, 3, 9.4, -7, oro, luz=6)
    for x, alto in ((-3, 11), (-0.8, 12), (1.6, 11)):
        m.caja(x, 9.4, -7.9, x + (1.6 if x == -0.8 else 1.4), alto, -7, oro, luz=6)
    m.caja(-0.6, 7.9, -8.1, 0.6, 9, -7.9, (226, 74, 92), luz=6)
    return m


if __name__ == "__main__":
    for pieza in (cuerpo(), tapa()):
        print(pieza.nombre, *pieza.escribir("baul"))
