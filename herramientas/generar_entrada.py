#!/usr/bin/env python3
"""Dibuja la pérgola de la entrada de las parcelas (ver Entradas.java): acero negro, lamas de nogal y luz cálida.
Se muestra al doble de tamaño: 8 puntos son un bloque. La x positiva queda a la izquierda de quien llega.

  python3 generar_entrada.py
"""
from modelador import Modelo, azar, mezcla, por

ACERO, NOGAL, NOGAL2, LUZ = (36, 37, 42), (128, 84, 54), (104, 66, 42), (255, 214, 146)
PLACA, PLACA2 = (52, 35, 26), (42, 28, 21)
HOJAS = ((44, 74, 38), (56, 94, 46), (70, 114, 54), (88, 134, 64))
VIGA = 28  # altura a la que empieza el techo


def acero(p):
    return por(ACERO, (1.35 if p.cara == "up" or p.j == 0 else 1) * (0.95 + 0.08 * azar(p.cara, p.i, p.j)))


def nogal(n):
    """Cada lama es de una tabla distinta, con la veta a lo largo."""
    tono = 0.86 + 0.26 * azar(n, "tabla")

    def f(p):
        a, b = (p.i, p.j // 5) if p.h >= p.w else (p.j, p.i // 5)
        return por(mezcla(NOGAL, NOGAL2, azar(n, p.cara, a, b)), tono)
    return f


def placa(p):
    if p.borde:
        return por(ACERO, 1.2)
    return mezcla(PLACA, PLACA2, azar(p.cara, p.j, p.i // 9))


def hiedra(n):
    def f(p):
        canto = p.i in (0, p.w - 1) or p.j in (0, p.h - 1)
        if azar(n, p.cara, p.i, p.j) < (0.5 if canto else 0.16):
            return None
        return HOJAS[min(3, int(azar(n, p.cara, p.i // 2, p.j // 2, "tono") * 4))]
    return f


def pergola():
    m = Modelo("pergola", (0, 16, 0), detalle=2)
    # El techo: dos vigas largas, los remates y las lamas, que vuelan un poco por delante y por detrás.
    for z in (-3.9, 3.9):
        m.caja(-23.6, VIGA, z - 0.45, 18.6, VIGA + 1.3, z + 0.45, acero)
        m.caja(-16.6, VIGA - 0.22, z - 0.2, 17.4, VIGA, z + 0.2, LUZ, luz=15)
    for x in (-23.6, 17.7):
        m.caja(x, VIGA, -3.5, x + 0.9, VIGA + 1.3, 3.5, acero)
    for n in range(-9, 8):
        x = 2.6 * n
        m.caja(x - 0.35, VIGA + 0.5, -5.8, x + 0.35, VIGA + 2, 5.8, nogal(n))
    # A la izquierda, dos postes finos; a la derecha, junto al baúl, un panel de lamas.
    for z in (-3.9, 3.9):
        m.caja(17.7, 0, z - 0.45, 18.6, VIGA, z + 0.45, acero)
        m.caja(-17.6, 0, z - 0.45, -16.7, VIGA, z + 0.45, acero)
        m.caja(-23.6, 0, z - 0.45, -22.7, VIGA, z + 0.45, acero)
    for n in range(4):
        x = -21.9 + 1.25 * n
        for z in (-3.9, 3.9):
            m.caja(x - 0.4, 0.6, z - 0.25, x + 0.4, VIGA, z + 0.25, nogal(20 + n + z))
    # La placa cuelga de dos varillas.
    for x in (-10.4, 10.4):
        m.caja(x - 0.15, 25.8, -0.15, x + 0.15, VIGA + 0.6, 0.15, acero)
    m.caja(-13, 19.2, -0.5, 13, 26, 0.5, placa, detalle=3)
    # Un poco de hiedra en la esquina del panel.
    for n, (x, y, z, g) in enumerate((
        (-23, 9.5, 2.6, 2.6), (-23.1, 12, 3.4, 2.4), (-22.6, 14.5, 3.8, 2.4), (-22.9, 17, 3.2, 2.2), (-22.3, 19.5, 3.9, 2.2), (-22.8, 22, 3.6, 2),
        (-22.4, 24.6, 3.8, 2.2), (-22.6, 27, 3.4, 2.4), (-22, 29.4, 2.6, 2.8), (-20.4, 30, 3.4, 2.2), (-22.3, 29.8, 0, 2.6), (-22.6, 29.4, -2.6, 2.4), (-19, 29.8, 1.6, 1.8),
    )):
        x, z = max(x, g / 2 - 24), -z
        r = lambda q: azar("hiedra", n, q) - 0.5
        m.caja(x - g / 2, y - g / 2, z - g / 2, x + g / 2, y + g / 2, z + g / 2, hiedra(n), (50 * r("a"), 60 * r("b"), 60 * r("c")), (x, y, z), sombra=False)
    return m


if __name__ == "__main__":
    m = pergola()
    print(m.nombre, *m.escribir("entrada"))
