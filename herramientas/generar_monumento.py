#!/usr/bin/env python3
"""Dibuja la obra de la ciudad (ver Monumento.java): la Gran Calva, un busto de oro que se levanta por fases con las monedas de todos.
Se muestra al cuádruple de tamaño: 4 puntos son un bloque, así que ocupa 12 × 12 y mide 12 de alto. Mira hacia z negativa.

  python3 generar_monumento.py
"""
import math

from generar_entrada import color, mata
from modelador import Modelo, azar, mezcla, por

FASES = 6  # del solar vacío a la terminada
MADERA, MADERA2, HIERRO, LUZ = (176, 132, 82), (142, 102, 62), (70, 74, 84), (255, 222, 160)


def marmol(p):
    veta = abs((p.x * 0.6 + p.y * 0.8 + p.z * 0.5 + 2.5 * azar("veta", int(p.y) // 4)) % 9 - 4.5)
    return por((238, 234, 226), (0.86 if veta < 0.25 else 0.97 + 0.03 * azar(p.cara, p.i, p.j)) * (0.9 if p.j == p.h - 1 and p.cara not in ("up", "down") else 1))


def piedra(p):
    return por((150, 148, 142), 0.88 + 0.2 * azar("piedra", p.cara, p.i // 3, p.j // 2) + 0.05 * azar(p.i, p.j))


def tierra(p):
    return por((134, 98, 66), 0.88 + 0.22 * azar("tierra", p.cara, p.i // 2, p.j // 2))


def yeso(p):
    return por((212, 208, 202), (1.06 if p.cara == "up" else 1) * (0.95 + 0.06 * azar("yeso", p.cara, p.i, p.j)))


def oro(p):
    alto = 0.86 + 0.2 * min(1, max(0, (p.y - 12) / 34))
    return por((240, 186, 62), alto * (1.16 if p.cara == "up" else 0.8 if p.cara == "down" else 1) * (0.97 + 0.05 * azar("oro", p.cara, p.i, p.j)))


def tabla(n):
    return lambda p: por(mezcla(MADERA, MADERA2, azar(n, p.cara, p.i // 6, p.j // 2)), 0.92 + 0.12 * azar(n))


def capa(m, y0, y1, ancho, fondo, z, pinta, x=0):
    """Una rodaja de contorno redondeado."""
    for a, b in ((1, 0.62), (0.86, 0.86), (0.62, 1)):
        m.caja(x - ancho * a, y0, z - fondo * b, x + ancho * a, y1, z + fondo * b, pinta)


def suelo(m, limpio):
    m.caja(-23.5, 0, -23.5, 23.5, 0.5, 23.5, tierra if not limpio else color((206, 198, 182), 0.05, 1))
    if limpio:
        m.caja(-24, 0, -24, 24, 0.9, -22.6, marmol).caja(-24, 0, 22.6, 24, 0.9, 24, marmol)
        m.caja(-24, 0, -22.6, -22.6, 0.9, 22.6, marmol).caja(22.6, 0, -22.6, 24, 0.9, 22.6, marmol)


def valla(m):
    """La de las obras, abierta por delante."""
    def raya(p):
        return (236, 236, 232) if (p.i // 5) % 2 else (214, 62, 48)
    for z in (-22.5, 22.5):
        for x in (-22.5, -11.5, 11.5, 22.5):
            m.caja(x - 0.4, 0, z - 0.4, x + 0.4, 5, z + 0.4, color(HIERRO))
        for x in (-17, 17) if z < 0 else (-17, 0, 17):
            for y in (2, 3.8):
                m.caja(x - (5.5 if x else 11.5), y, z - 0.2, x + (5.5 if x else 11.5), y + 1, z + 0.2, raya)
    for x in (-22.5, 22.5):
        m.caja(x - 0.4, 0, -0.4, x + 0.4, 5, 0.4, color(HIERRO))
        for y in (2, 3.8):
            m.caja(x - 0.2, y, -22, x + 0.2, y + 1, 22, raya)


def acopio(m):
    """Los materiales que esperan su turno."""
    for n in range(3):
        m.caja(12 + 0.6 * n, 0.5 + 1.2 * n, 8, 20 - 0.6 * n, 1.7 + 1.2 * n, 15, tabla(n))
    for x, y, z in ((-19, 0.5, 9), (-15.6, 0.5, 9), (-19, 0.5, 13), (-17.4, 3.5, 10.6)):
        m.caja(x, y, z, x + 3, y + 3, z + 3, marmol)
    m.caja(-19, 0.5, -17, -14, 4, -13, color((52, 116, 176))).caja(-19.2, 4, -17.2, -13.8, 4.4, -12.8, color((42, 92, 142)))


def andamio(m, alto, medio=11):
    for x in (-medio, medio):
        for z in (-medio, 0, medio):
            m.caja(x - 0.3, 0.5, z - 0.3, x + 0.3, alto, z + 0.3, color(HIERRO))
    for z in (-medio, medio):
        m.caja(-0.3, 0.5, z - 0.3, 0.3, alto, z + 0.3, color(HIERRO))
    y, n = 8, 0
    while y < alto:
        for s in (-1, 1):
            m.caja(-medio - 1.4, y, s * (medio + 0.6) - 1.2, medio + 1.4, y + 0.5, s * (medio + 0.6) + 1.2, tabla(n))
            m.caja(s * (medio + 0.6) - 1.2, y, -medio, s * (medio + 0.6) + 1.2, y + 0.5, medio, tabla(n + 9))
            m.caja(-medio, y + 3, s * medio - 0.15, medio, y + 3.3, s * medio + 0.15, color((226, 176, 48)))
            m.caja(s * medio - 0.15, y + 3, -medio, s * medio + 0.15, y + 3.3, medio, color((226, 176, 48)))
        y, n = y + 9, n + 1


def grua(m, alto):
    amarillo = color((236, 178, 40), 0.04)
    for x in (17, 20):
        for z in (17, 20):
            m.caja(x - 0.3, 0.5, z - 0.3, x + 0.3, alto, z + 0.3, amarillo)
    for n in range(int(alto // 4)):
        y = 2 + 4 * n
        m.caja(16.8, y, 16.8, 20.2, y + 0.4, 17.1, amarillo).caja(16.8, y, 19.9, 20.2, y + 0.4, 20.2, amarillo)
        m.caja(16.8, y, 16.8, 17.1, y + 0.4, 20.2, amarillo).caja(19.9, y, 16.8, 20.2, y + 0.4, 20.2, amarillo)
    m.caja(16.4, alto, 16.4, 20.6, alto + 2.2, 20.6, amarillo)
    m.caja(-6, alto + 0.7, 17.8, 23.6, alto + 1.5, 19.2, amarillo)
    m.caja(21, alto - 0.8, 17.2, 23.6, alto + 0.7, 19.8, color(HIERRO))
    m.caja(-3.1, alto - 9, 18.4, -2.9, alto + 0.7, 18.6, color(HIERRO))
    m.caja(-4.6, alto - 11, 17, -1.4, alto - 9, 20, marmol)


def pedestal(m, entero):
    m.caja(-13, 0.5, -13, 13, 2.2, 13, piedra if not entero else marmol)
    m.caja(-11.6, 2.2, -11.6, 11.6, 3.8, 11.6, piedra if not entero else marmol)
    if not entero:
        m.caja(-9.4, 3.8, -9.4, 9.4, 6, 9.4, piedra)
        m.caja(-9.4, 6, -9.4, 2, 7.4, 9.4, piedra)
        return
    m.caja(-9.4, 3.8, -9.4, 9.4, 11.6, 9.4, marmol)
    m.caja(-10.6, 11.6, -10.6, 10.6, 13, 10.6, marmol)
    m.caja(-10.9, 11.2, -10.9, 10.9, 11.7, 10.9, color((214, 164, 60)))
    # La placa de los nombres, en la cara que se ve al llegar.
    m.caja(-8, 4.4, -9.9, 8, 10.8, -9.4, lambda p: por((222, 172, 66), 1.1) if p.borde else mezcla((46, 34, 26), (36, 26, 20), azar(p.i // 9, p.j)))


def hombros(m, pinta):
    capa(m, 13, 14.6, 9.4, 5.6, 0, pinta)
    capa(m, 14.6, 17.2, 10, 5.8, 0, pinta)
    capa(m, 17.2, 19, 9, 5.2, 0, pinta)
    capa(m, 19, 20.4, 6.6, 4.4, 0, pinta)
    capa(m, 20.4, 24, 3.7, 3.5, 0.4, pinta)
    # El cuello de la camisa.
    for s in (-1, 1):
        m.caja(s * 1.2, 17.4, -5.9, s * 5, 19.8, -4.6, pinta, (0, 0, s * 24), (s * 3, 18.6, -5.2))


def cabeza(m, pinta, final):
    y0, y1, n = 22.6, 47, 14
    for k in range(n):
        a, b = y0 + (y1 - y0) * k / n, y0 + (y1 - y0) * (k + 1) / n
        t = ((a + b) / 2 - 35.6) / (11.6 if (a + b) / 2 > 35.6 else 12.4)
        r = max(0.36 if t < 0 else 0.2, 1 - abs(t) ** (2.4 if t > 0 else 3)) ** 0.5
        capa(m, a, b, 8.4 * r, 8.8 * r, 0.3, pinta)
    oscuro = (lambda p: (92, 58, 18)) if final else (lambda p: (150, 146, 140))
    for s in (-1, 1):
        m.caja(s * 8, 31.4, -1.6, s * 9.5, 36.4, 1.6, pinta).caja(s * 9.2, 32.2, -0.9, s * 10, 35.8, 1, pinta)
        m.caja(s * 1.7, 35.2, -8.75, s * 4.7, 36.9, -7, oscuro)
        m.caja(s * 2.5, 35.2, -8.9, s * 3.9, 36.6, -7, (lambda p: (255, 246, 214)) if final else pinta)
        m.caja(s * 1.4, 37.7, -9.3, s * 5.2, 38.6, -7, pinta, (0, 0, -s * 8), (s * 3.3, 38.1, -8))
        m.caja(s * 2.9, 28.7, -8.5, s * 4.1, 30.1, -6, oscuro)
    m.caja(-1.1, 31.6, -10.4, 1.1, 34.2, -7, pinta).caja(-0.8, 34.2, -9.6, 0.8, 37, -7, pinta)
    m.caja(-3, 28, -8.9, 3, 28.9, -6, oscuro)
    if final:
        # El brillo de la calva y la corona de laurel, que deja la frente a la vista.
        m.caja(-4.6, 43.4, -6.2, -2.2, 44.6, -5, lambda p: (255, 250, 226), (0, 0, 20), luz=12)
        hoja = color((74, 138, 66), 0.14)
        for k in range(24):
            g = math.radians(26 + k * 308 / 23)
            x, z = 8.5 * math.sin(g), 0.3 - 8.9 * math.cos(g)
            for q in (0, 1):
                y = 39.4 + 1.1 * q
                m.caja(x - 0.4, y - 0.8, z - 1.4, x + 0.4, y + 0.8, z + 1.4, hoja, (0, -math.degrees(g) + 90 + 24 * (2 * q - 1), 0), (x, y, z))


def jardineras(m):
    for x in (-18.5, 18.5):
        for z in (-18.5, 18.5):
            m.caja(x - 3, 0.5, z - 3, x + 3, 2.6, z + 3, marmol)
            for k in range(5):
                dx, dz = ((-1.4, -1.4), (1.4, -1.4), (-1.4, 1.4), (1.4, 1.4), (0, 0))[k]
                mata(m, "obra", x + dx, 3.6 + (1.6 if k == 4 else 0), z + dz, 3.2, ((238, 128, 164), (250, 210, 96), None)[k % 3])
    for x in (-15, 15):
        m.caja(x - 0.9, 0.5, -15.9, x + 0.9, 1.5, -14.1, color(HIERRO))
        m.caja(x - 0.6, 1.5, -15.6, x + 0.6, 1.8, -14.4, lambda p: LUZ, luz=15)


def monumento(fase):
    m = Modelo(f"fase{fase}", (0, 24, 0), detalle=2)
    final = fase == FASES - 1
    suelo(m, final)
    if not final:
        valla(m)
        acopio(m)
        grua(m, 24 if fase < 3 else 44)
    if fase == 0:
        # Las cuerdas del replanteo.
        for s in (-1, 1):
            m.caja(-10, 1.4, s * 10 - 0.1, 10, 1.6, s * 10 + 0.1, color((240, 236, 220))).caja(s * 10 - 0.1, 1.4, -10, s * 10 + 0.1, 1.6, 10, color((240, 236, 220)))
            for x in (-10, 10):
                m.caja(x - 0.3, 0.5, s * 10 - 0.3, x + 0.3, 2.2, s * 10 + 0.3, color(MADERA))
    if fase:
        pedestal(m, fase > 1)
    if 1 <= fase < 5:
        andamio(m, (0, 13, 22, 31, 44)[fase], 14)
    if fase >= 3:
        hombros(m, oro if final else yeso)
    if fase >= 4:
        cabeza(m, oro if final else yeso, final)
    if final:
        jardineras(m)
    return m


if __name__ == "__main__":
    for f in range(FASES):
        print(f, *monumento(f).escribir("monumento"))
