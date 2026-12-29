#!/usr/bin/env python3
"""Dibuja las entradas de las parcelas (ver Entradas.java): la pérgola clásica, de acero negro, nogal y luz cálida, y las que se compran.
Se muestran al doble de tamaño: 8 puntos son un bloque. La x positiva queda a la izquierda de quien llega.
Todas comparten el sitio de los postes y el de la placa, porque las letras las pone el juego.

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


# --- Las que se compran ---------------------------------------------------------------------------------

#: Los seis apoyos: los dos de la izquierda y los cuatro de la derecha, donde está el baúl.
POSTES = [(x, z) for x in (18.15, -17.15, -23.15) for z in (-3.9, 3.9)]


class Entrada(Modelo):
    """Lo que sobresale del ancho que admite el juego se recorta, para no descolocar los postes."""

    def __init__(self, nombre):
        super().__init__(nombre, (0, 16, 0), detalle=2)

    def caja(self, x0, y0, z0, x1, y1, z1, *a, **k):
        return super().caja(max(-24, min(24, x0)), y0, z0, max(-24, min(24, x1)), y1, z1, *a, **k)


def color(c, vario=0.05, brillo=1.25):
    """Material liso, con el canto de arriba más claro y un grano muy fino."""
    def f(p):
        return por(c, (brillo if p.cara == "up" else 0.8 if p.cara == "down" else 1) * (1 - vario + 2 * vario * azar(p.cara, p.i, p.j)))
    return f


def colgar(m, fondo, canto, desde, varilla=ACERO):
    """La placa con el nombre, siempre en el mismo sitio y oscura para que se lean las letras."""
    def f(p):
        return canto if p.borde else mezcla(fondo, por(fondo, 0.8), azar(p.cara, p.j, p.i // 9))
    for x in (-10.4, 10.4):
        m.caja(x - 0.2, 25.8, -0.2, x + 0.2, desde, 0.2, varilla)
    m.caja(-13, 19.2, -0.5, 13, 26, 0.5, f, detalle=3)


def mata(m, clave, x, y, z, lado, flor=None):
    r = lambda q: azar(clave, x, y, z, q) - 0.5

    def f(p):
        canto = p.i in (0, p.w - 1) or p.j in (0, p.h - 1)
        v = azar(clave, x, y, p.cara, p.i, p.j)
        if v < (0.45 if canto else 0.12):
            return None
        if flor and v > 0.78:
            return por(flor, 0.88 + 0.2 * azar(p.i, p.j, "petalo"))
        return HOJAS[min(3, int(azar(clave, x, p.cara, p.i // 2, p.j // 2) * 4))]
    x = max(lado / 2 - 23.6, min(23.6 - lado / 2, x))
    m.caja(x - lado / 2, y - lado / 2, z - lado / 2, x + lado / 2, y + lado / 2, z + lado / 2, f, (40 * r("a"), 50 * r("b"), 40 * r("c")), (x, y, z), sombra=False)


def jardin():
    m = Entrada("jardin")
    blanco, crema, barro = color((236, 230, 216), 0.03, 1.05), color((214, 205, 186), 0.03, 1.06), color((176, 98, 66))
    rosa, malva, amarillo = (238, 128, 164), (188, 140, 224), (250, 210, 96)
    for x, z in POSTES:
        m.caja(x - 0.6, 0, z - 0.6, x + 0.6, VIGA, z + 0.6, blanco)
    for z in (-3.9, 3.9):
        m.caja(-23.6, VIGA, z - 0.6, 18.8, VIGA + 1.4, z + 0.6, blanco)
    for n in range(-7, 6):
        m.caja(3.3 * n - 0.5, VIGA + 1.4, -5.6, 3.3 * n + 0.5, VIGA + 2.4, 5.6, crema)
    # Celosía en el panel del baúl.
    for n in range(8):
        m.caja(-23, 2.4 + 3.2 * n, -3.95, -17.4, 3 + 3.2 * n, -3.65, crema)
        m.caja(-23, 2.4 + 3.2 * n, 3.65, -17.4, 3 + 3.2 * n, 3.95, crema)
    for x in (18.15, -20.2):
        for z in (-5.4, 5.4):
            m.caja(x - 1.7, 0, z - 1.4, x + 1.7, 2.6, z + 1.4, barro)
            m.caja(x - 1.9, 2.2, z - 1.6, x + 1.9, 3, z + 1.6, color((196, 114, 78)))
            for k, flor in enumerate((rosa, amarillo, malva)):
                mata(m, "tiesto", x - 1.1 + 1.1 * k, 4 + 0.5 * (k % 2), z, 2.2, flor)
    for k in range(9):
        y = 5.5 + 2.7 * k
        mata(m, "sube", 18.2 + 0.9 * (k % 2), y, -4.3 + 0.6 * (k % 3), 2.5, rosa if k % 2 else None)
        mata(m, "sube", -22.6 + 0.8 * (k % 3), y, -4.4, 2.6, malva if k % 3 == 1 else None)
        mata(m, "sube", -22.8 + 0.7 * (k % 2), y, 4.4, 2.5, rosa if k % 3 == 2 else None)
    for k in range(15):
        x = -22 + 2.9 * k
        mata(m, "techo", x, VIGA + 2.3 + 0.7 * azar("alto", k), -4.6 + 1.2 * azar("z", k), 3.4, (rosa, None, malva)[k % 3])
        mata(m, "techo", x + 1.2, VIGA + 2.3 + 0.7 * azar("alto2", k), 4.6 - 1.2 * azar("z2", k), 3.4, (None, rosa, amarillo)[k % 3])
    colgar(m, (62, 48, 36), (214, 205, 186), VIGA + 0.6, (214, 205, 186))
    return m


def cristal():
    m = Entrada("cristal")
    metal = color((206, 214, 222), 0.02, 1.1)
    frio = (222, 244, 255)

    def vidrio(p):
        if p.borde:
            return (232, 246, 252, 190)
        return (170, 218, 238, 135) if (p.i + p.j) % 17 > 2 else (236, 250, 255, 165)
    for x, z in POSTES:
        m.caja(x - 0.4, 0, z - 0.4, x + 0.4, VIGA, z + 0.4, metal)
        m.caja(x - 0.8, 0, z - 0.8, x + 0.8, 0.6, z + 0.8, metal)
    for z in (-3.9, 3.9):
        m.caja(-23.6, VIGA, z - 0.4, 18.6, VIGA + 1, z + 0.4, metal)
        m.caja(-22.6, VIGA - 0.25, z - 0.2, 17.6, VIGA, z + 0.2, frio, luz=15)
    # Techo a dos aguas de cristal, con nervios.
    m.caja(-23.6, VIGA + 5, -0.4, 18.6, VIGA + 5.7, 0.4, metal)
    for lado in (-1, 1):
        for n in range(4):
            x = -23.2 + 10.45 * n
            m.caja(x, VIGA + 2.9, lado * 2.6 - 3.3, x + 10.05, VIGA + 3.1, lado * 2.6 + 3.3, vidrio, (lado * 37, 0, 0), (x + 5, VIGA + 3, lado * 2.6))
        for n in range(5):
            x = -23.4 + 10.45 * n
            m.caja(x - 0.2, VIGA + 2.75, lado * 2.6 - 3.4, x + 0.2, VIGA + 3.25, lado * 2.6 + 3.4, metal, (lado * 37, 0, 0), (x, VIGA + 3, lado * 2.6))
    for z in (-3.9, 3.9):
        m.caja(-22.7, 1.2, z - 0.12, -17.6, VIGA - 0.6, z + 0.12, vidrio)
    m.caja(18, 1.2, -3.4, 18.3, VIGA - 0.6, 3.4, vidrio)
    colgar(m, (34, 44, 56), (206, 214, 222), VIGA + 0.6, (206, 214, 222))
    return m


def oriental():
    m = Entrada("oriental")
    laca, negro, oro = color((178, 40, 34), 0.03, 1.12), color((34, 28, 30), 0.05), color((222, 172, 74), 0.05)

    def papel(p):
        return (190, 60, 40) if p.j in (0, p.h - 1) else por((255, 206, 132), 1 - 0.14 * (p.j % 3 == 0))
    for x, z in POSTES:
        m.caja(x - 0.8, 0, z - 0.8, x + 0.8, VIGA + 3, z + 0.8, laca)
        m.caja(x - 1, 0, z - 1, x + 1, 2.4, z + 1, negro)
        m.caja(x - 0.95, 2.4, z - 0.95, x + 0.9, 2.9, z + 0.95, oro)
    for z in (-3.9, 3.9):
        m.caja(-23.6, VIGA, z - 0.5, 20.4, VIGA + 1.4, z + 0.5, laca)
        for x in (-23.7, 20.3):
            m.caja(x, VIGA - 0.1, z - 0.6, x + 0.4, VIGA + 1.5, z + 0.6, oro)
    # El tejado, con las puntas hacia arriba.
    m.caja(-19, VIGA + 3, -5.6, 15, VIGA + 4, 5.6, laca)
    m.caja(-19.4, VIGA + 4, -6.4, 15.4, VIGA + 5.2, 6.4, negro)
    m.caja(-18, VIGA + 5.2, -4, 14, VIGA + 6.2, 4, negro)
    m.caja(-17, VIGA + 6.2, -1.6, 13, VIGA + 7.1, 1.6, negro)
    m.caja(-17.4, VIGA + 7.1, -0.6, 13.4, VIGA + 7.8, 0.6, oro)
    for lado, x in ((-1, -19.2), (1, 15.2)):
        for z0, z1, y, p, l in ((-5.6, 5.6, 3, laca, 4.4), (-6.4, 6.4, 4, negro, 5)):
            m.caja(x, VIGA + y, z0, x + lado * l, VIGA + y + (1 if p is laca else 1.2), z1, p, (0, 0, lado * 17), (x, VIGA + y, 0))
    for n in range(4):
        for z in (-3.9, 3.9):
            m.caja(-22.2 + 1.25 * n - 0.3, 3, z - 0.2, -22.2 + 1.25 * n + 0.3, VIGA, z + 0.2, negro)
    for x in (15.2, -15.2):
        m.caja(x - 0.1, 25, -0.1, x + 0.1, VIGA + 3, 0.1, negro)
        m.caja(x - 0.8, 24.6, -0.8, x + 0.8, 25.1, 0.8, negro)
        m.caja(x - 1.4, 20.8, -1.4, x + 1.4, 24.6, 1.4, papel, luz=13)
        m.caja(x - 0.8, 20.3, -0.8, x + 0.8, 20.8, 0.8, negro)
        m.caja(x - 0.15, 18.8, -0.15, x + 0.15, 20.3, 0.15, oro)
    colgar(m, (40, 24, 24), (222, 172, 74), VIGA + 3, (34, 28, 30))
    return m


def piedra():
    m = Entrada("piedra")

    def roca(c, clave):
        def f(p):
            k = 0.9 + 0.2 * azar(clave, p.cara, p.i // 3, p.j // 2)
            if azar(clave, "grieta", p.cara, p.i, p.j) < 0.05:
                k *= 0.8
            q = por(c, k * (1.08 if p.cara == "up" else 1))
            musgo = azar(clave, "musgo", p.cara, p.i // 2, p.j // 2) < (0.3 if p.cara == "up" else 0.16 if p.y < 5 else 0.03)
            return mezcla(q, (96, 122, 66), 0.75) if musgo else q
        return f

    def fuste(p):
        return por((198, 192, 178), (0.82 if p.i % 2 else 1) * (0.95 + 0.08 * azar("fuste", p.cara, p.i, p.j)))
    clara, media = (204, 198, 184), (176, 170, 156)
    for x, z in POSTES:
        m.caja(x - 0.95, 1.4, z - 0.95, x + 0.95, VIGA - 1.6, z + 0.95, fuste)
        m.caja(x - 1.4, 0, z - 1.4, x + 1.4, 1.4, z + 1.4, roca(media, (x, z)))
        m.caja(x - 1.2, VIGA - 1.6, z - 1.3, x + 1.3, VIGA - 0.8, z + 1.3, roca(clara, (x, z, 1)))
        m.caja(x - 1.5, VIGA - 0.8, z - 1.6, x + 1.6, VIGA, z + 1.6, roca(clara, (x, z, 2)))
    m.caja(-23.9, VIGA, -5.4, 19.7, VIGA + 2.2, 5.4, roca(clara, "arquitrabe"))
    for n in range(19):
        for z in (-5.8, 5.4):
            m.caja(-23.2 + 2.32 * n, VIGA + 2.2, z, -22 + 2.32 * n, VIGA + 3, z + 0.4, roca(media, n))
    m.caja(-23.8, VIGA + 2.2, -5.4, 19.6, VIGA + 3, 5.4, roca(media, "friso"))
    m.caja(-24, VIGA + 3, -6.4, 20.4, VIGA + 4.2, 6.4, roca(clara, "cornisa"))
    # El frontón, por escalones, y una hoja de laurel en el centro.
    for n in range(6):
        m.caja(-21.5 + 3.5 * n, VIGA + 4.2 + 1.1 * n, -5 + 0.15 * n, 17.9 - 3.5 * n, VIGA + 5.3 + 1.1 * n, 5 - 0.15 * n, roca((clara, media)[n % 2], ("fronton", n)))
    for x, y, z in ((-22, 33, -5.6), (-20, 32.4, -5.9), (17, 33, 5), (18.6, 31, -5.6), (-23, 30.6, -5.2), (-22.6, 28, -5.4), (12, 34, -5)):
        mata(m, "musgo", x, y, z, 2.4)
    colgar(m, (58, 56, 54), (176, 170, 156), VIGA + 0.6, (110, 106, 98))
    return m


CARITA = ("...#####...", ".##.....##.", "#.........#", "#..#...#..#", "#.........#", "#.#.....#.#", "#..#####..#", ".##.....##.", "...#####...")


def neon():
    m = Entrada("neon")
    negro, cian, rosa, morado = color((24, 24, 32), 0.06, 1.5), (92, 240, 255), (255, 84, 190), (170, 110, 255)
    for x, z in POSTES:
        m.caja(x - 0.6, 0, z - 0.6, x + 0.6, VIGA, z + 0.6, negro)
        lado = -1 if z < 0 else 1
        m.caja(x - 0.2, 0.6, z + lado * 0.6, x + 0.2, VIGA, z + lado * 0.85, cian if x > 0 else rosa if x > -20 else cian, luz=15)
    for z, lado in ((-3.9, -1), (3.9, 1)):
        m.caja(-23.8, VIGA, z - 0.6, 18.8, VIGA + 1.8, z + 0.6, negro)
        m.caja(-23.4, VIGA + 1.25, z + lado * 0.6, 18.4, VIGA + 1.6, z + lado * 0.85, cian, luz=15)
        m.caja(-23.4, VIGA + 0.25, z + lado * 0.6, 18.4, VIGA + 0.6, z + lado * 0.85, rosa, luz=15)
    for n in range(-7, 6):
        m.caja(3.3 * n - 0.3, VIGA + 0.6, -3.3, 3.3 * n + 0.3, VIGA + 1.4, 3.3, negro)
        m.caja(3.3 * n - 0.15, VIGA + 0.4, -3.3, 3.3 * n + 0.15, VIGA + 0.6, 3.3, morado, luz=15)
    for n in range(7):
        for z in (-3.9, 3.9):
            m.caja(-22.6, 2.6 + 3.8 * n, z - 0.2, -17.7, 2.95 + 3.8 * n, z + 0.2, (morado, rosa, cian)[n % 3], luz=15)
    # Una cara calva y sonriente sobre el dintel.
    t = 0.85
    for z in (-3.9, 3.9):
        m.caja(-6 - 2.5, VIGA + 1.8, z - 0.15, 6 - 2.5, VIGA + 11.2, z + 0.15, negro)
        for f, fila in enumerate(CARITA):
            c = 0
            while c < len(fila):
                if fila[c] == "#":
                    fin = c
                    while fin < len(fila) and fila[fin] == "#":
                        fin += 1
                    y = VIGA + 10.4 - f * t
                    m.caja(-2.5 + (c - 5.5) * t, y - t, z - 0.4, -2.5 + (fin - 5.5) * t, y, z + 0.4, rosa if 2 < f < 7 and 0 < c < 10 else cian, luz=15)
                    c = fin
                c += 1
    colgar(m, (22, 20, 34), (255, 84, 190), VIGA + 0.6, (24, 24, 32))
    return m


def dorada():
    m = Entrada("dorada")

    def marmol(p):
        veta = abs((p.x * 0.9 + p.y * 0.6 + p.z + 2.2 * azar("veta", int(p.y) // 3)) % 7 - 3.5)
        return por((240, 236, 230), 0.84 if veta < 0.3 else 0.97 + 0.03 * azar(p.cara, p.i, p.j))

    def oro(p):
        k = 1.3 if p.cara == "up" or p.j == 0 else 0.78 if p.cara == "down" or p.j == p.h - 1 else 1
        return por((232, 178, 58), k * (0.94 + 0.1 * azar("oro", p.cara, p.i, p.j)))
    laurel = color((66, 118, 58), 0.12)
    for x, z in POSTES:
        m.caja(x - 0.8, 2, z - 0.8, x + 0.8, VIGA - 1.2, z + 0.8, marmol)
        m.caja(x - 1.3, 0, z - 1.3, x + 1.3, 1.4, z + 1.3, marmol)
        m.caja(x - 1.05, 1.4, z - 1.05, x + 1.05, 2.2, z + 1.05, oro)
        m.caja(x - 1.05, VIGA - 2.2, z - 1.05, x + 1.05, VIGA - 1.4, z + 1.05, oro)
        m.caja(x - 1.3, VIGA - 1.4, z - 1.3, x + 1.3, VIGA, z + 1.3, marmol)
    m.caja(-23.9, VIGA, -5.2, 19.5, VIGA + 1.6, 5.2, marmol)
    m.caja(-24, VIGA + 1.6, -5.6, 19.9, VIGA + 2.4, 5.6, oro)
    for z in (-3.9, 3.9):
        m.caja(-16, VIGA - 0.25, z - 0.2, 17, VIGA, z + 0.2, LUZ, luz=15)
        for n in range(3):
            m.caja(-22 + 1.6 * n - 0.3, 2.2, z - 0.25, -22 + 1.6 * n + 0.3, VIGA - 1.4, z + 0.25, oro)
    for x in (-22, 18):
        m.caja(x - 1.2, VIGA + 2.4, -1.2, x + 1.2, VIGA + 3.4, 1.2, marmol)
        m.caja(x - 0.9, VIGA + 3.4, -0.9, x + 0.9, VIGA + 5.2, 0.9, oro)
    # La calva de oro, con su corona de laurel.
    c = -2.3
    m.caja(c - 4, VIGA + 2.4, -3, c + 4, VIGA + 3.4, 3, marmol)
    m.caja(c - 1.6, VIGA + 3.4, -1.6, c + 1.6, VIGA + 4.6, 1.6, oro)
    for a, b, y0, y1 in ((2.6, 2.6, 4.2, 11.3), (3.1, 2.2, 5.2, 10.5), (2.2, 3.1, 5.2, 10.5), (2, 2, 11.3, 12)):
        m.caja(c - a, VIGA + y0, -b, c + a, VIGA + y1, b, oro)
    for lado in (-1, 1):
        z = lado * 3.1
        for x in (-1.2, 1.2):
            m.caja(c + x - 0.45, VIGA + 7.7, z, c + x + 0.45, VIGA + 8.4, z + lado * 0.15, (64, 44, 18))
        m.caja(c - 1.1, VIGA + 5.8, z, c + 1.1, VIGA + 6.2, z + lado * 0.15, (64, 44, 18))
        m.caja(c - 0.4, VIGA + 6.6, z, c + 0.4, VIGA + 7.6, z + lado * 0.6, oro)
        m.caja(c + lado * 3.1, VIGA + 6.7, -0.6, c + lado * 3.7, VIGA + 8.2, 0.6, oro)
        for n in range(5):
            m.caja(c + lado * 3.05, VIGA + 8.9 + 0.15 * n, -2.6 + 1.15 * n, c + lado * 3.7, VIGA + 9.6 + 0.15 * n, -1.7 + 1.15 * n, laurel, (25 * lado, 0, 0))
    colgar(m, (44, 34, 24), (232, 178, 58), VIGA + 0.6, (232, 178, 58))
    return m


ENTRADAS = {f.__name__: f for f in (pergola, jardin, cristal, oriental, piedra, neon, dorada)}

if __name__ == "__main__":
    import sys
    for nombre, hacer in ENTRADAS.items():
        if len(sys.argv) < 2 or nombre in sys.argv[1:]:
            print(nombre, *hacer().escribir("entrada"))
