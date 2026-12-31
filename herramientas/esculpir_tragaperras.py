"""Los modelos de tragaperras de la Sala de la Suerte, con motivos del juego. Lo usa esculpir_suerte.py.

Cada tema pone su mueble, su figura de encima (que se mueve al ganar), su palanca, sus luces y sus símbolos. El hueco de los carretes, el botón y la tabla de premios caen siempre en el mismo sitio: ver mecanismo().
Los dibujos de los bloques son propios, de dieciséis puntos por bloque, como los del juego. Mira hacia z negativa; la derecha de quien juega es x negativa.
"""
import math

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from escultor import Escultura, giro

ORO = dict(c=(232, 176, 70), brillo=0.7, metal=1, fino=18)
HONDO = dict(c=(22, 26, 46), brillo=0.0)
ENTRE = 7.9

# --- Los dibujos de los bloques ------------------------------------------------------------------------------------


def _grano(semilla, base, cuanto, n=16):
    """Manchas de un punto y de dos, alrededor de un color."""
    a = np.random.default_rng(semilla)
    fino, gordo = a.random((n, n)) - 0.5, np.kron(a.random((n // 2, n // 2)) - 0.5, np.ones((2, 2)))
    return np.clip(np.array(base, float) * (1 + (fino + gordo)[..., None] * cuanto), 0, 255)


def ladrillo(semilla, base, junta, cuanto=0.16, alto=4, ancho=8):
    t = _grano(semilla, base, cuanto)
    for y in range(16):
        for x in range(16):
            corre = ancho // 2 if (y // alto) % 2 else 0
            if y % alto == 0 or (x + corre) % ancho == 0:
                t[y, x] = junta
            elif y % alto == alto - 1:
                t[y, x] = np.minimum(t[y, x] * 1.16, 255)
    return t


def tablas(semilla, base, de_pie=False, cuanto=0.12):
    a = np.random.default_rng(semilla)
    t = np.array(base, float) * (1 + (np.repeat(a.random((16, 4)), 4, 1)[..., None] - 0.5) * cuanto + (a.random((16, 16))[..., None] - 0.5) * cuanto * 0.5)
    t[::4] *= 0.62
    t[1::4] *= 1.08
    for i in range(4):
        t[i * 4 : i * 4 + 4, (3 + 7 * i) % 16] *= 0.72
    return np.clip(t.transpose(1, 0, 2) if de_pie else t, 0, 255)


def adoquin(semilla, base):
    """Cantos: cada punto es del más cercano, y entre dos queda la junta."""
    a = np.random.default_rng(semilla)
    c, tono = a.random((9, 2)) * 16, 0.86 + a.random(9) * 0.3
    y, x = np.mgrid[0:16, 0:16] + 0.5
    d = np.stack([np.hypot((x - q + 8) % 16 - 8, (y - p + 8) % 16 - 8) for p, q in c])
    o = np.sort(d, 0)
    t = np.array(base, float) * tono[d.argmin(0)][..., None] * (1 + (a.random((16, 16)) - 0.5) * 0.1)[..., None]
    return np.clip(np.where((o[1] - o[0] < 0.9)[..., None], t * 0.6, t), 0, 255)


def menas(semilla, piedra, colores, cada=2):
    """Piedra con vetas: por dentro de un bloque de cada «cada», manchas de un color. De cuatro bloques de lado."""
    a, t = np.random.default_rng(semilla), np.concatenate([np.concatenate([_grano(semilla + i * 4 + k, piedra, 0.16) for k in range(4)], 1) for i in range(4)], 0)
    n = 0
    for i in range(4):
        for k in range(4):
            if (i + k) % cada:
                continue
            c = np.array(colores[n % len(colores)], float)
            n += 1
            for _ in range(6):
                y, x = a.integers(2, 13, 2) + (i * 16, k * 16)
                t[y : y + 2, x : x + 2] = c
                t[y + 1, x] = np.minimum(c * 1.3 + 40, 255)
                t[y - 1, x + 1] = c * 0.62
    return t


def lava(semilla):
    a = np.random.default_rng(semilla)
    y, x = np.mgrid[0:16, 0:16]
    f = np.sin(x * math.pi / 4 + 2 * np.sin(y * math.pi / 8)) + np.sin(y * math.pi / 4 + 1.4 * np.sin(x * math.pi / 8)) + a.random((16, 16)) * 0.7
    f = np.clip((f + 1.6) / 3.8, 0, 1)[..., None]
    return np.where(f < 0.5, np.array((206, 62, 12)) * (1 - 2 * f) + np.array((246, 138, 24)) * 2 * f, np.array((246, 138, 24)) * (2 - 2 * f) + np.array((255, 232, 120)) * (2 * f - 1))


def bloque(t, **resto):
    """Una pintura que repite ese dibujo por las tres direcciones, un punto por punto. Los dibujos van con la primera fila abajo."""
    t = np.asarray(t, np.float32)
    n = len(t)

    def pinta(x, y, z, g):
        k = np.abs(g).argmax(1)
        u, v = np.where(k == 0, z, x), np.where(k == 1, z, y)
        return t[np.floor(v).astype(int) % n, np.floor(u).astype(int) % n]
    return dict(c=(255, 255, 255), dibujo=pinta, **resto)


# --- Lo que tienen todas ---------------------------------------------------------------------------------------------


def _b(e):
    return lambda x0, y0, z0, x1, y1, z1, canto=0.0: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), canto)


def mecanismo(e, marco, repisa, borde, flecha="flecha", canto=0.4):
    """El hueco de los carretes con su marco, la línea de premio, la repisa con el botón y el marco de la tabla."""
    b = _b(e)
    e.quita(b(-12.1, 13.6, -12.2, 12.1, 39.6, 13.2))
    e.quita(b(-12, 19.4, -24, 12, 34.6, -10, 0.3))
    e.quita(b(-12, 4.6, -24, 12, 12.6, -13.2))
    e.tinta(b(-12.6, 13.2, -12.7, 12.6, 40, 13.6), "hondo")
    for y in (19, 35):
        e.pon(b(-13.6, y - 0.8, -14.8, 13.6, y + 0.8, -13, canto), marco)
    for x in (-12.7, 12.7):
        e.pon(b(x - 0.9, 18.2, -14.8, x + 0.9, 35.8, -13, canto), marco)
    for k in (-1, 1):
        e.pon(b(k * ENTRE / 2 - 0.4, 19, -13.4, k * ENTRE / 2 + 0.4, 35, -12, 0.2), marco)
    for s in (-1, 1):
        q = np.abs(e.p[..., 1] - 27) - np.clip((s * e.p[..., 0] - 10.6) * 0.75, -1, 3)
        e.pon(np.maximum.reduce([q, 11 - s * e.p[..., 0], s * e.p[..., 0] - 13.4, np.abs(e.p[..., 2] + 14.4) - 0.9]), flecha)
    g = giro(x=-20)
    e.pon(e.bloque((0, 15.8, -13.8), (14.4, 1.4, 3.3), canto, g), repisa)
    e.pon(e.bloque((0, 14.9, -13.8), (14.9, 0.9, 3.6), canto, g), borde)
    e.pon(e.disco((0, 17.1, -14.4), 2.7, 0.6, 0.3, g), borde)
    e.pon(e.bola((0, 17.5, -14.5), (2.1, 1.2, 2.1), g), "boton")
    for x, m in ((-7, "par"), (7, "impar")):
        e.pon(e.disco((x, 17.2, -14.4), 1.4, 0.6, 0.3, g), m)
    e.pon(np.maximum(b(-13, 3.8, -14.4, 13, 13.4, -13, canto), -b(-12, 4.6, -16, 12, 12.6, -12)), marco)


def eje_palanca(e, material):
    e.pon(e.disco((-15.6, 21, -3), 2.6, 1.1, 0.3, giro(z=90)), material)


def _hondo(e, *formas):
    """Lo que está dentro de todas."""
    return np.maximum.reduce(formas)


# --- Los muebles -----------------------------------------------------------------------------------------------------


def granja(e):
    """Un granero rojo con el tejado a dos aguas, remates blancos y balas de heno."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    tejado = np.where(np.abs(x) < 12, 46.6 - 0.3 * np.abs(x), 43 - 1.2 * (np.abs(x) - 12))
    e.pon(b(-16, 0, -15.4, 16, 3, 15), "adoquin")
    e.pon(_hondo(e, np.abs(x) - 14.4, np.abs(z) - 13.6, 2.8 - y, y - tejado), "tablas")
    e.pon(_hondo(e, np.abs(x) - 17.4, np.abs(z + 0.4) - 15.6, np.abs(y - tejado) - 0.9), "tejado")
    e.pon(_hondo(e, np.abs(x) - 17.4, np.abs(z + 15.4) - 0.8, np.abs(y - tejado + 1.6) - 1), "blanco")
    for s in (-1, 1):
        for q in (-13, 13):
            e.pon(b(s * 14 - 1.3, 3, q - 1.3, s * 14 + 1.3, 37.4, q + 1.3), "blanco")
        # Las aspas de las puertas, a los lados.
        lado = np.maximum(np.abs(s * x - 14.4) - 0.7, np.abs(z) - 12.4)
        for h in (4, 20.5, 36.6):
            e.pon(np.maximum(lado, np.abs(y - h) - 0.9), "blanco")
        for h in (12.2, 28.6):
            for v in (-1, 1):
                e.pon(_hondo(e, lado, np.abs(y - h) - 8, np.abs((y - h) - v * z * 0.64) - 1.1), "blanco")
    mecanismo(e, "blanco", "heno", "madera", canto=0.1)
    # La bala de heno de la repisa, atada con dos cuerdas.
    for s in (-1, 1):
        e.tinta(_hondo(e, np.abs(x - s * 10.6) - 0.5, y - 19, 14.9 - y, z + 10), "cuerda")
        # Espigas que asoman a cada lado de la tabla.
        for k in range(5):
            u = s * (14.4 + 0.5 * (k % 3))
            e.pon(e.hueso((u, 2.6, -15), (u + s * (k - 2) * 0.35, 10 + (k * 5) % 4, -15.4 - 0.2 * k), 0.35, 0.75), "espiga")
        # Los faroles, bajo el alero.
        e.pon(b(s * 15 - 0.4, 34, -16, s * 15 + 0.4, 37, -15.2), "hierro")
        e.pon(b(s * 15 - 1.5, 29.4, -17.2, s * 15 + 1.5, 34, -14.2), "par" if s > 0 else "impar")
        for h in (29.4, 33.8):
            e.pon(b(s * 15 - 1.9, h - 0.5, -17.6, s * 15 + 1.9, h + 0.5, -13.8), "hierro")
    for k in range(-4, 5):
        u = k * 3.4
        e.pon(e.bola((u, (46.6 - 0.3 * abs(u) if abs(u) < 12 else 43 - 1.2 * (abs(u) - 12)) - 1.6, -16.4), 0.8), "par" if k % 2 else "impar")
    eje_palanca(e, "hierro")


def oceano(e):
    """Un templo de prismarina con una concha por corona, corales y algas."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-16, 0, -15.4, 16, 2.4, 15, 0.8), "arena")
    e.pon(b(-14, 2, -13.6, 14, 41, 14), "prismarina")
    # La concha: costillas que salen de abajo y un canto ondulado.
    a, r = np.arctan2(x, y - 27), np.hypot(x, y - 27)
    costilla = np.abs(np.cos(a * 7.5))
    e.pon(_hondo(e, r - (18.6 + 1.6 * costilla), 34 - y, np.abs(z + 11.2) - (1.6 + 0.9 * costilla + 1.2 * np.clip((r - 8) / 10, 0, 1))), "concha")
    e.pon(_hondo(e, r - 17, 34 - y, np.abs(z + 1) - 12.6), "oscura")
    for s in (-1, 1):
        for q in (-13, 13):
            e.pon(e.disco((s * 14, 18.5, q), 2.3, 18.5, 0.2), "oscura")
            for h in (3.4, 36.4):
                e.pon(b(s * 14 - 2.9, h - 1.2, q - 2.9, s * 14 + 2.9, h + 1.2, q + 2.9, 0.3), "prismarina")
        for i, h in enumerate((9.5, 23, 32)):
            e.pon(e.disco((s * 14, h, -13), 2.7, 1.5, 0.3), "par" if (i + (s > 0)) % 2 else "impar")
    mecanismo(e, "oscura", "prismarina", "arena")
    # Los corales, al pie; las algas, por el costado.
    azar = np.random.default_rng(3)
    for s, m in ((1, "coral"), (-1, "fuego")):
        for k in range(6):
            p = np.array((s * 14.6, 2, -15.6 + k * 0.5))
            q = p + (s * azar.uniform(-0.4, 1.7), azar.uniform(4, 7), azar.uniform(-1.6, 0.4))
            w = q + (azar.uniform(-1, 1), azar.uniform(2, 5), azar.uniform(-0.6, 0.6))
            e.pon(e.tubo([p, q, w], [0.9, 0.75, 0.95]), m)
        for k in (-5, 1.5, 7.5):
            t = np.linspace(0, 1, 9)
            alto = 20 + 4 * math.sin(k * 2.1)
            e.pon(e.tubo([(s * (15 + 0.6 * math.sin(9 * v + k)), 2 + alto * v, k + 1.3 * math.sin(7 * v + k)) for v in t], [0.9 - 0.4 * v for v in t]), "alga")
    for k in range(-4, 5):
        g = k * 0.21
        e.pon(e.bola((18.4 * math.sin(g), 27 + 18.4 * math.cos(g), -14.6), 0.95), "par" if k % 2 else "impar")
    eje_palanca(e, "oro")


def mina(e):
    """La boca de una mina: piedra con menas, puntales de madera, faroles colgados y unas vías por encima."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-16, 0, -15.4, 16, 3, 15), "adoquin")
    e.pon(b(-14, 2, -12.8, 14, 41.6, 14.2), "menas")
    for c in ((-14.6, 3, -8, -13, 17, 3), (13, 9, -4, 15, 25, 9), (-15, 21, 2, -13, 33, 12), (13, 27, -11, 15, 36, -1), (-13, 39, -11, 13, 44, 13), (-15, 34, -9, 15, 41, 2), (-10, 43, -8, 14, 46, 11)):
        e.pon(b(*c), "menas")
    # Los puntales y la viga con el rótulo.
    for s in (-1, 1):
        e.pon(b(s * 14.8 - 1.9, 2, -16, s * 14.8 + 1.9, 38, -12.4), "tronco")
        e.pon(b(s * 14.8 - 1.9, 2, 11, s * 14.8 + 1.9, 38, 14.8), "tronco")
        e.pon(e.hueso((s * 13.6, 28.4, -15), (s * 9, 36, -15.4), 1), "tronco")
        # Un farol colgado de una cadena.
        e.pon(b(s * 14.8 - 0.35, 31, -18, s * 14.8 + 0.35, 37, -17.3), "hierro")
        e.pon(b(s * 14.8 - 1.6, 26, -19.2, s * 14.8 + 1.6, 30.6, -16.1), "par" if s > 0 else "impar")
        for h in (25.8, 30.8):
            e.pon(b(s * 14.8 - 2, h - 0.5, -19.6, s * 14.8 + 2, h + 0.5, -15.7), "hierro")
    e.pon(b(-17.6, 36, -16.4, 17.6, 42.6, -11.6), "tablon")
    for s in (-1, 1):
        e.pon(b(s * 12.6 - 0.8, 35.6, -16.8, s * 12.6 + 0.8, 43, -11.4), "hierro")
        e.pon(e.bola((s * 16, 39.2, -16.6), 1), "hierro")
    mecanismo(e, "hierro", "adoquin", "tronco", canto=0.2)
    # Cristales que asoman entre la piedra.
    azar = np.random.default_rng(11)
    for (cx, cy, cz), m in (((12, 45, -9), "diamante"), ((-12, 43.6, -9), "esmeralda"), ((-14.4, 9, -10), "oro"), ((14.8, 17, -5), "diamante"), ((-15, 28, 6), "rubi"), ((14.6, 8, 5), "esmeralda"), ((-14.6, 15, 0), "diamante")):
        fuera = np.array((np.sign(cx) * (abs(cx) > 14), 0.8 * (cy > 42) + 0.15, -0.5))
        for _ in range(5):
            v = fuera + azar.uniform(-0.6, 0.6, 3)
            v *= azar.uniform(2.2, 4) / np.linalg.norm(v)
            e.pon(e.hueso((cx, cy, cz), np.array((cx, cy, cz)) + v, 1, 0.25), m)
    # Las vías de la vagoneta.
    for k in range(-3, 4):
        e.pon(b(k * 4.4 - 0.9, 45.6, -9.4, k * 4.4 + 0.9, 46.6, 2.4), "tablon")
    for q in (-7.4, 0.4):
        e.pon(b(-15, 46.4, q - 0.6, 15, 47.6, q + 0.6), "hierro")
    eje_palanca(e, "hierro")


def creeper(e):
    """Un creeper de cuerpo entero: las patas, el cuerpo y, encima, la cabeza que se hincha. La repisa es de dinamita."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    for s in (-1, 1):
        for q in (-1, 1):
            e.pon(b(min(s * 1, s * 16.4), 0, q * 12 - 5.6, max(s * 1, s * 16.4), 9 if q > 0 else 3.6, q * 12 + 5.6), "piel")
        for k in range(3):  # Las pezuñas.
            e.pon(b(s * (4 + k * 4.6) - 1.7, 0, -18.4, s * (4 + k * 4.6) + 1.7, 2.6, -17), "pezuna")
    e.pon(b(-14.4, 3, -13.6, 14.4, 43, 13.6), "piel")
    e.pon(b(-11, 36.2, -14.6, 11, 42.4, -13), "pezuna")
    mecanismo(e, "pezuna", "dinamita", "oscuro", canto=0.0)
    # Dos cargas de dinamita a los lados del botón, con la mecha encendida.
    for s in (-1, 1):
        c = (s * 13.2, 17.4, -15.4)
        e.pon(b(c[0] - 3.4, 14, -19, c[0] + 3.4, 20.8, -12.2), "dinamita")
        e.pon(b(c[0] - 3.6, 16.2, -19.2, c[0] + 3.6, 18.8, -12), "banda")
        e.pon(e.tubo([(c[0], 20.6, -15.6), (c[0] + s * 0.4, 22.4, -15.8), (c[0] + s * 1.3, 23.4, -16.4)], [0.4, 0.4, 0.4]), "mecha")
        e.pon(e.bola((c[0] + s * 1.6, 24, -16.8), 1.05), "par" if s > 0 else "impar")
        # Las luces, cuadradas, por los cantos.
        for i, h in enumerate((26.4, 30, 33.6, 37.2, 40.8)):
            e.pon(b(s * 14 - 0.95, h - 0.95, -14.8, s * 14 + 0.95, h + 0.95, -13), "par" if i % 2 else "impar")
    eje_palanca(e, "oscuro")


def nether(e):
    """Una torre de la fortaleza del Nether, con almenas y lava que rebosa."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-16.4, 0, -16, 16.4, 3, 15.4), "negra")
    e.pon(b(-14, 2, -13.4, 14, 43, 13.8), "ladrillo")
    for s in (-1, 1):
        for q in (-13, 13):
            e.pon(b(s * 14 - 2.2, 2, q - 2.2, s * 14 + 2.2, 42, q + 2.2), "negra")
            for h in (3.8, 19.4, 35):
                e.pon(b(s * 14 - 2.6, h - 0.8, q - 2.6, s * 14 + 2.6, h + 0.8, q + 2.6), "oro")
            # Los cuernos de las esquinas.
            e.pon(e.tubo([(s * 14, 41, q), (s * 15.6, 44, q * 1.03), (s * 16, 47.6, q * 0.98)], [2.4, 1.7, 0.4]), "negra")
        # Una ventana de fortaleza a cada lado, con la lava dentro.
        e.quita(_hondo(e, 13 - s * x, np.abs(z) - 5, np.maximum(np.abs(y - 20) - 9, np.hypot(z, y - 25) - 7.6)))
        e.pon(_hondo(e, np.abs(s * x - 12.6) - 0.7, np.abs(z) - 5.4, np.abs(y - 20) - 10), "lava")
        for q in (-1.7, 1.7):
            e.pon(b(s * 13.6 - 0.6, 11, q - 0.6, s * 13.6 + 0.6, 32, q + 0.6), "negra")
    e.pon(b(-16.4, 42, -15.8, 16.4, 44, 15.6), "negra")
    for k in (-1, 1):
        for q in (-14, 14):
            e.pon(b(k * 7 - 2.4, 43, q - 1.8, k * 7 + 2.4, 46.6, q + 1.8), "ladrillo")
    e.pon(b(-12.6, 43, -12, 12.6, 45, 12), "lava")
    mecanismo(e, "oro", "negra", "ladrillo", canto=0.2)
    # La lava cae por delante, junto a los pilares.
    for s, tramos in ((-1, ((11.4, 43.4, 36.4), (13.4, 40.4, 24), (15.4, 42, 31))), (1, ((11.8, 43.4, 35.8), (14, 41, 20), (15.6, 41, 34)))):
        for u, arriba, abajo in tramos:
            e.pon(e.hueso((s * u, arriba, -15.6), (s * u, abajo, -15.6), 0.9), "lava")
            e.pon(e.bola((s * u, abajo, -15.8), 1.35), "lava")
    e.pon(np.maximum(b(-12.6, 43.2, -16.2, 12.6, 44.4, -12), np.sin(x * 1.3) * 0.5 - 0.2), "lava")
    # Piedra luminosa entre las almenas y al pie.
    for i, u in enumerate((-15, -11, 11, 15)):
        e.pon(e.bola((u, 2.8, -16), (1.4, 1.1, 1)), "par" if i % 2 else "impar")
    for i, u in enumerate((-2.6, 0, 2.6)):
        e.pon(e.bola((u, 44.2, -15), 1.05), "par" if i % 2 else "impar")
    eje_palanca(e, "oro")


def fin(e):
    """Una torre de las ciudades del End: piedra clara, púrpura, varas que brillan y una planta de chorus."""
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-16.4, 0, -16, 16.4, 3, 15.4), "obsidiana")
    e.pon(b(-13.4, 2, -13.4, 13.4, 43, 13.4), "piedra")
    for s in (-1, 1):
        for q in (-13, 13):
            e.pon(b(s * 13.8 - 1.9, 3, q - 1.9, s * 13.8 + 1.9, 36, q + 1.9), "pilar")
        # Una ventana de vidrio morado a cada lado.
        e.pon(_hondo(e, np.abs(s * x - 13.4) - 0.8, np.maximum(np.abs(z) - 4.6, np.abs(y - 22) - 10)), "pilar")
        e.pon(_hondo(e, np.abs(s * x - 13.8) - 0.7, np.maximum(np.abs(z) - 3.2, np.abs(y - 22) - 8.4)), "vidrio")
    # Los vuelos, cada vez más anchos.
    e.pon(b(-16.2, 35.2, -15.6, 16.2, 36.8, 15.4), "pilar")
    e.pon(b(-14.6, 36.4, -14.4, 14.6, 42.4, 14.4), "purpura")
    e.pon(b(-16.2, 42, -15.8, 16.2, 43.6, 15.6), "pilar")
    e.pon(b(-17.6, 43.4, -17, 17.6, 45, 16.8), "purpura")
    for u in (-16, -8, 8, 16):
        for q in (-15.4, 15.2):
            e.pon(b(u - 1.6, 44.8, q - 1.6, u + 1.6, 46.4, q + 1.6), "pilar")
    mecanismo(e, "obsidiana", "purpura", "pilar", canto=0.1)
    # Las varas del End.
    for s in (-1, 1):
        m = "par" if s > 0 else "impar"
        n = "impar" if s > 0 else "par"
        e.pon(b(s * 15.6 - 1.4, 4, -17.2, s * 15.6 + 1.4, 5.2, -14.4), "piedra")
        e.pon(b(s * 15.6 - 0.75, 5, -16.5, s * 15.6 + 0.75, 17, -15), m)
        e.pon(b(s * 15.6 - 1.4, 19, -17.2, s * 15.6 + 1.4, 20.2, -14.4), "piedra")
        e.pon(b(s * 15.6 - 0.75, 20, -16.5, s * 15.6 + 0.75, 33, -15), n)
        for i, u in enumerate((3.4, 6.8, 10.2, 13.4)):
            e.pon(b(s * u - 0.8, 42.2, -16.9, s * u + 0.8, 43.6, -15.6), m if i % 2 else n)
    # La planta de chorus, por el costado izquierdo de quien juega.
    for t in (((14.6, 3, 9), (16, 10, 9.4), (15.8, 17, 7), (16.6, 24, 6.4), (16, 31, 8)), ((15.8, 17, 7), (16.4, 20, 11), (16, 26, 12)), ((16, 10, 9.4), (16.4, 13, 4), (16.4, 17, 2.4))):
        e.pon(e.tubo(t, [1.2] * len(t)), "chorus")
        e.pon(e.bloque(t[-1], (1.5, 1.7, 1.7), 0.5), "flor")
        for p in t[1:-1]:
            e.pon(e.bloque(p, (1.4, 1.5, 1.5), 0.4), "chorus")
    eje_palanca(e, "obsidiana")


# --- Las figuras de encima. El eje, en el centro de su base ------------------------------------------------------------


def cerdo():
    e = Escultura(((-12, 0, -15), (12, 23, 12)), 0.5)
    b = _b(e)
    e.pon(b(-10, 1, -9, 10, 21, 11), "piel")
    e.pon(b(-5, 4.6, -12, 5, 12, -8), "morro")
    for s in (-1, 1):
        e.quita(b(s * 3 - 1.2, 7, -14, s * 3 + 1.2, 9.6, -11.2))
        e.tinta(b(s * 3 - 1.5, 6.7, -11.8, s * 3 + 1.5, 9.9, -10.8), "nariz")
        e.pon(b(s * 7.5 - 2.5, 12, -9.6, s * 7.5 + 2.5, 14.6, -8), "blanco")
        e.pon(b(s * 8.75 - 1.25, 12, -9.9, s * 8.75 + 1.25, 14.6, -8), "pupila")
        e.pon(e.bloque((s * 10, 19, -5), (1.2, 3.4, 2.6), 0, giro(z=s * 24)), "oreja")
    return e, dict(piel=bloque(_grano(41, (240, 160, 160), 0.14)), morro=bloque(_grano(42, (226, 128, 132), 0.12)), nariz=dict(c=(112, 48, 54)), blanco=dict(c=(250, 248, 246)), pupila=dict(c=(24, 18, 26)), oreja=bloque(_grano(43, (218, 128, 130), 0.14)))


def guardian():
    e = Escultura(((-13, 0, -13), (13, 26, 13)), 0.5)
    b = _b(e)
    c = np.array((0, 12, 0))
    e.pon(b(-7, 5, -7, 7, 19, 7), "piel")
    e.pon(b(-5.4, 6.6, -8, 5.4, 17.4, 8), "piel")
    e.pon(b(-8, 6.6, -5.4, 8, 17.4, 5.4), "piel")
    e.pon(b(-3.6, 8.4, -8.8, 3.6, 15.6, -7), "ojo")
    e.pon(b(-2, 9.6, -9.4, 2, 14.4, -8), "iris")
    e.pon(b(-0.9, 10.6, -9.9, 0.9, 13.4, -8.6), "pupila")
    for v in [(a, h, 0) for a in (-1, 1) for h in (-1, 1)] + [(0, h, f) for h in (-1, 1) for f in (-1, 1)] + [(a, 0, f) for a in (-1, 1) for f in (-1, 1)]:
        v = np.array(v, float) / math.sqrt(2)
        e.pon(e.hueso(c + v * 8.6, c + v * 12.4, 1.1, 0.35), "pua")
    return e, dict(piel=bloque(ladrillo(21, (92, 156, 142), (62, 112, 108), 0.3, 4, 4)), ojo=dict(c=(238, 232, 214)), iris=dict(c=(214, 62, 98), luz=True), pupila=dict(c=(24, 14, 26)), pua=dict(c=(240, 142, 70), brillo=0.2))


def vagoneta():
    e = Escultura(((-14, 0, -10), (14, 19, 10)), 0.5)
    b = _b(e)
    e.pon(b(-11, 2, -7.4, 11, 11.6, 7.4), "chapa")
    e.quita(b(-9.6, 4, -6, 9.6, 14, 6))
    for h in (2.6, 11):
        e.pon(np.maximum(b(-11.6, h - 0.8, -8, 11.6, h + 0.8, 8), -b(-9.6, 0, -6, 9.6, 14, 6)), "canto")
    for u in (-6.6, 6.6):
        for q in (-7, 7):
            e.pon(e.disco((u, 2, q), 2, 0.8, 0.2, giro(x=90)), "rueda")
        e.pon(b(u - 0.8, 3, -8, u + 0.8, 11, -7), "canto")
    azar = np.random.default_rng(8)
    e.pon(e.bola((0, 9, 0), (9.6, 4.4, 6)), "diamante")
    for k in range(34):
        u, q = azar.uniform(-8.4, 8.4), azar.uniform(-5.2, 5.2)
        h = 9.4 + 5 * max(0, 1 - (u / 10) ** 2 - (q / 7) ** 2)
        e.pon(e.bloque((u, h, q), azar.uniform(0.9, 1.7, 3), 0, giro(*azar.uniform(0, 90, 3))), ("diamante", "claro", "diamante", "claro", "esmeralda")[k % 5])
    return e, dict(chapa=bloque(_grano(5, (132, 136, 146), 0.14)), canto=dict(c=(92, 96, 106), brillo=0.5, metal=0.6), rueda=dict(c=(58, 60, 68), brillo=0.4, metal=0.5), diamante=dict(c=(74, 214, 226), brillo=0.9, fino=14), claro=dict(c=(170, 244, 246), brillo=0.9, fino=14), esmeralda=dict(c=(44, 206, 104), brillo=0.9, fino=14))


PIEL = lambda s: _grano(s, (92, 178, 76), 0.52)


def cabeza_creeper():
    e = Escultura(((-13, 0, -13), (13, 25, 13)), 0.5)
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-12, 0.5, -12, 12, 24.5, 12), "piel")
    # La cara, en una cuadrícula de ocho por ocho.
    c = np.full(e.n, 99, np.float32)
    for x0, y0, x1, y1 in ((1, 4, 3, 6), (5, 4, 7, 6), (3, 2, 5, 4), (2, 1, 6, 3), (2, 0, 3, 1), (5, 0, 6, 1)):
        c = np.minimum(c, b(x0 * 3 - 12, y0 * 3 + 2.5, -20, x1 * 3 - 12, y1 * 3 + 2.5, -10))
    e.quita(c)
    e.tinta(c - 0.6, "cara")
    for s in (-1, 1):
        e.pon(b(s * 6 - 1, 17.4, -11.2, s * 6 + 1, 19.4, -9.6), "mirada")
    return e, dict(piel=bloque(PIEL(31)), cara=dict(c=(20, 30, 20)), mirada=dict(c=(176, 255, 140), luz=True))


def blaze():
    e = Escultura(((-13, 0, -13), (13, 28, 13)), 0.5)
    b = _b(e)
    e.pon(b(-5, 16, -5, 5, 26, 5), "piel")
    for s in (-1, 1):
        e.pon(b(s * 2.6 - 1.3, 20.4, -5.6, s * 2.6 + 1.3, 22.2, -4.6), "ojo")
        e.pon(b(s * 2.6 - 1.6, 22.4, -5.7, s * 2.6 + 1.6, 23.2, -4.6), "oscuro")
    e.pon(b(-2.8, 17.6, -5.5, 2.8, 18.4, -4.6), "oscuro")
    for n, r, bajo, alto, desfase in ((4, 10.6, 13, 24, 45), (4, 8, 7, 17, 0), (4, 4.6, 1.5, 11, 45)):
        for i in range(n):
            a = math.radians(i * 360 / n + desfase)
            u, q = r * math.sin(a), r * math.cos(a)
            e.pon(b(u - 1.15, bajo, q - 1.15, u + 1.15, alto, q + 1.15), "vara")
    return e, dict(piel=bloque(_grano(9, (240, 178, 44), 0.34)), vara=bloque(_grano(12, (250, 190, 58), 0.42), luz=True), ojo=dict(c=(255, 246, 206), luz=True), oscuro=dict(c=(112, 52, 14)))


def dragon():
    e = Escultura(((-13, 0, -21), (13, 24, 13)), 0.5)
    b, (x, y, z) = _b(e), (e.p[..., k] for k in range(3))
    e.pon(b(-7.6, 5, -5, 7.6, 18.6, 9), "escama")
    e.pon(b(-5.6, 2, 1, 5.6, 14, 11), "escama")
    # El morro y la mandíbula, abierta.
    e.pon(b(-5.6, 9, -18, 5.6, 14.4, -4), "escama")
    g = giro(x=-13)
    e.pon(e.bloque((0, 4.6, -10.6), (5, 1.4, 7.4), 0, g), "escama")
    e.pon(e.bloque((0, 6, -10), (3.2, 0.5, 6), 0, g), "lengua")
    e.tinta(_hondo(e, np.abs(x) - 5, y - 9.6, 5 - y, z + 4.6, -z - 17), "garganta")
    for s in (-1, 1):
        e.pon(b(s * 3.4 - 1.1, 14, -17.4, s * 3.4 + 1.1, 16, -14.4), "escama")
        e.pon(b(s * 3.4 - 0.6, 14.6, -17.8, s * 3.4 + 0.6, 15.4, -17), "garganta")
        # La ceja y el ojo.
        e.pon(b(s * 5.2 - 2, 14.6, -5.8, s * 5.2 + 2, 16.6, -4.4), "ojo")
        e.pon(b(s * 5.4 - 2.6, 16.6, -6.6, s * 5.4 + 2.6, 18.2, -3), "escama")
        e.pon(e.tubo([(s * 4.6, 18, 2), (s * 6, 21.4, 5), (s * 6.6, 22.6, 10)], [1.8, 1.4, 0.6]), "cuerno")
        e.pon(b(s * 8 - 0.8, 8, 0, s * 8 + 0.8, 14, 6), "cuerno")
        for k in range(4):
            e.pon(e.hueso((s * 4.8, 9, -16.8 + k * 3.2), (s * 4.8, 7, -16.8 + k * 3.2), 0.75, 0.25), "diente")
            e.pon(e.hueso((s * 4.2, 6.2 - 0.1 * k + (3 - k) * -0.5, -16 + k * 3.2), (s * 4.2, 7.6 + (3 - k) * -0.5, -16 + k * 3.2), 0.6, 0.2), "diente")
    for k in range(3):
        e.pon(b(-0.9, 18, -2 + k * 4, 0.9, 20.6, 0.4 + k * 4), "cuerno")
    return e, dict(escama=bloque(_grano(17, (46, 42, 54), 0.5), brillo=0.25), cuerno=dict(c=(128, 124, 134), brillo=0.2), diente=dict(c=(236, 232, 218)), ojo=dict(c=(236, 120, 255), luz=True), garganta=dict(c=(150, 48, 190), luz=True), lengua=dict(c=(122, 40, 92)))


# --- Las palancas. Giran por el pie, que es el centro del modelo ---------------------------------------------------------


def palanca(tema):
    e = Escultura(((-6, -4, -5), (6, 20, 5)), 0.5)
    b = _b(e)
    pie = {"animales": "hierro", "oceano": "oro", "materiales": "hierro", "creeper": "oscuro", "nether": "oro", "objetos": "obsidiana"}[tema]
    e.pon(e.disco((0, 0, 0), 1.9, 1.2, 0.3, giro(z=90)), pie)
    if tema == "animales":
        e.pon(e.hueso((0, 0, 0), (0, 8, 0), 0.8, 0.8), "madera")
        e.pon(e.hueso((0, 8.6, 0), (0, 13.4, 0), 1, 2.3), "zanahoria")
        for a in range(5):
            e.pon(e.hueso((0, 14.6, 0), (1.6 * math.sin(a * 1.257), 18, 1.6 * math.cos(a * 1.257)), 0.7, 0.4), "hoja")
    elif tema == "oceano":
        e.pon(e.hueso((0, 0, 0), (0, 13, 0), 0.75, 0.75), "tridente")
        e.pon(b(-0.7, 11.4, -3.6, 0.7, 12.8, 3.6), "tridente")
        for q in (-3, 0, 3):
            e.pon(e.hueso((0, 12, q), (0, 17.6 + (q == 0) * 1.4, q), 0.8, 0.25), "claro")
        e.pon(e.bola((0, 9, 0), 1.9), "corazon")
    elif tema == "materiales":
        e.pon(b(-0.8, 0, -0.8, 0.8, 14.6, 0.8), "madera")
        d = np.hypot(e.p[..., 2], e.p[..., 1] - 5.6) - 9.2
        e.pon(_hondo(e, np.abs(d) - 1.2 + 0.09 * e.p[..., 2] ** 2 * 0.35, np.abs(e.p[..., 0]) - 0.8, 10.4 - e.p[..., 1], np.abs(e.p[..., 2]) - 4.9), "diamante")
        e.pon(b(-1.3, 13, -1.3, 1.3, 16.2, 1.3), "claro")
    elif tema == "creeper":
        e.pon(b(-0.7, 0, -0.7, 0.7, 11, 0.7), "hierro")
        e.pon(b(-2.8, 10, -2.8, 2.8, 15.6, 2.8), "dinamita")
        e.pon(b(-2.95, 11.8, -2.95, 2.95, 13.8, 2.95), "banda")
        e.pon(e.hueso((0, 15.4, 0), (0.6, 17.4, 0), 0.4), "mecha")
        e.pon(e.bola((0.7, 17.8, 0), 0.9), "chispa")
    elif tema == "nether":
        e.pon(b(-0.9, 0, -0.9, 0.9, 11.4, 0.9), "vara")
        e.pon(b(-2.6, 10, -2.6, 2.6, 15.2, 2.6), "magma")
    else:
        e.pon(b(-0.75, 0, -0.75, 0.75, 11, 0.75), "vara")
        e.pon(e.bola((0, 12.8, 0), 2.7), "ojo")
        e.pon(e.bloque((0, 12.8, -2.2), (0.5, 1.7, 0.8)), "pupila")
        e.pon(e.bloque((0, 12.8, 2.2), (0.5, 1.7, 0.8)), "pupila")
    grano = lambda c, s=3: bloque(_grano(s, c, 0.3))
    return e, dict(
        hierro=dict(c=(118, 122, 134), brillo=0.6, metal=0.8), oro=ORO, oscuro=dict(c=(48, 52, 50), brillo=0.3), obsidiana=bloque(_grano(6, (48, 34, 72), 0.6), brillo=0.4), madera=bloque(tablas(5, (150, 106, 58), True)),
        zanahoria=dict(c=(246, 142, 34), brillo=0.3), hoja=dict(c=(74, 176, 62)), tridente=grano((58, 128, 128)), claro=dict(c=(168, 232, 222), brillo=0.7), corazon=dict(c=(34, 120, 232), luz=True), diamante=dict(c=(62, 204, 214), brillo=0.7),
        dinamita=grano((214, 62, 44)), banda=dict(c=(238, 234, 226)), mecha=dict(c=(92, 78, 62)), chispa=dict(c=(255, 226, 120), luz=True), vara=dict(c=(255, 200, 74) if tema == "nether" else (246, 236, 250), luz=True), magma=bloque(lava(4), luz=True), ojo=dict(c=(72, 190, 144), brillo=0.7), pupila=dict(c=(14, 44, 40)))


# --- Los símbolos -------------------------------------------------------------------------------------------------------


def _relieve(n, forma, claro, medio, oscuro):
    """Una figura con luz de arriba abajo. forma(d, f): pinta la silueta con f."""
    m = Image.new("L", (n, n))
    forma(ImageDraw.Draw(m), 255)
    y = np.linspace(0, 1, n)[:, None, None]
    c = np.where(y < 0.5, np.array(claro) * (1 - 2 * y) + np.array(medio) * 2 * y, np.array(medio) * (2 - 2 * y) + np.array(oscuro) * (2 * y - 1))
    im = Image.new("RGBA", (n, n))
    im.paste(Image.fromarray(np.broadcast_to(c, (n, n, 3)).astype(np.uint8)), (0, 0), m)
    return im


#: Las cabezas, punto por punto.
CABEZAS = {
    "ajolote": (("M........M", "MM......MM", ".PPPPPPPP.", "MPPPPPPPPM", "MPKPPPPKPM", ".PPPPPPPP.", "MPPMMMMPPM", ".PPPPPPPP.", "..LLLLLL.."), dict(M=(214, 72, 140), P=(250, 178, 206), K=(38, 24, 40), L=(255, 214, 228))),
    "zorro": ((".O......O.", ".OK....KO.", ".OOOOOOOO.", ".OOOOOOOO.", ".OKWOOWKO.", ".OOOOOOOO.", ".WWOWWOWW.", ".WWWKKWWW.", "..WWWWWW.."), dict(O=(232, 124, 38), K=(36, 26, 28), W=(250, 244, 236))),
    "cerdo": ((".PPPPPPPP.", ".PPPPPPPP.", ".LPPPPPPL.", ".PPPPPPPP.", ".KWPPPPWK.", ".PPDDDDPP.", ".PPNDDNPP.", ".PPDDDDPP.", ".PPPPPPPP."), dict(P=(244, 168, 168), L=(250, 188, 186), D=(224, 124, 130), N=(112, 46, 54), K=(28, 20, 28), W=(255, 255, 255))),
    "vaca": (("G........G", "GBBBBBBBBG", ".BBWWWWBB.", ".BBWWWWBB.", ".KVBWWBVK.", ".BBBWWBBB.", ".BLLLLLLB.", ".BLNLLNLB.", "..LLLLLL.."), dict(G=(206, 202, 190), B=(98, 66, 44), W=(236, 230, 220), V=(255, 255, 255), K=(24, 18, 20), L=(226, 182, 170), N=(92, 56, 54))),
    "gallina": (("...RRR....", "..WWWWWW..", "..WWWWWW..", "..WWWWWW..", "..KWWWWK..", "..WYYYYW..", "..WOOOOW..", "..WWRRWW..", "..WWRRWW.."), dict(R=(214, 40, 38), W=(248, 246, 240), K=(28, 24, 30), Y=(250, 196, 56), O=(222, 146, 30))),
    "piglin": ((".PPPPPPPP.", ".PPPPPPPP.", "EPPPPPPPPE", "EPPPPPPPPE", "EKWPPPPWKE", "GPPDDDDPPE", ".PTDNNDTP.", ".PTDDDDTP.", ".PPPPPPPP."), dict(P=(236, 172, 122), E=(206, 132, 90), G=(252, 206, 62), D=(214, 136, 96), N=(98, 48, 34), K=(30, 20, 22), W=(255, 255, 255), T=(252, 244, 224))),
}


def _dibujo(nombre):
    """El símbolo en grande, sin borde: después se pasa a puntos."""
    n = 480
    p = lambda *l: [(x * n, y * n) for x, y in l]
    c = lambda x, y, r, s=None: ((x - r) * n, (y - (s or r)) * n, (x + r) * n, (y + (s or r)) * n)
    capa = Image.new("RGBA", (n, n))
    q = ImageDraw.Draw(capa)

    def mete(forma, *tonos):
        capa.alpha_composite(_relieve(n, forma, *tonos))

    linea = lambda pts, tono, w: q.line(p(*pts), fill=tono, width=round(w * n), joint="curve")
    if nombre in CABEZAS:
        filas, tonos = CABEZAS[nombre]
        for i, fila in enumerate(filas):
            for k, v in enumerate(fila):
                if v != ".":
                    q.rectangle((0.1 * k * n, (0.1 * i + 0.05) * n, 0.1 * (k + 1) * n, (0.1 * (i + 1) + 0.05) * n), fill=tonos[v])
    elif nombre == "corona":
        def f(d, v):
            d.polygon(p((0.14, 0.82), (0.05, 0.32), (0.3, 0.53), (0.5, 0.12), (0.7, 0.53), (0.95, 0.32), (0.86, 0.82)), fill=v)
        mete(f, (255, 244, 150), (252, 196, 44), (214, 124, 14))
        q.rectangle((0.15 * n, 0.72 * n, 0.85 * n, 0.77 * n), fill=(168, 88, 8))
        for x, t in ((0.27, (62, 150, 232)), (0.5, (226, 48, 60)), (0.73, (62, 150, 232))):
            q.rectangle(c(x, 0.6, 0.055), fill=t)
    elif nombre == "diamante":
        for l, t in ((((0.27, 0.16), (0.5, 0.16), (0.35, 0.42)), (226, 252, 255)), (((0.5, 0.16), (0.73, 0.16), (0.65, 0.42)), (150, 236, 252)), (((0.04, 0.42), (0.27, 0.16), (0.35, 0.42)), (120, 226, 248)), (((0.73, 0.16), (0.96, 0.42), (0.65, 0.42)), (70, 190, 232)),
                     (((0.35, 0.42), (0.5, 0.16), (0.65, 0.42)), (190, 246, 255)), (((0.04, 0.42), (0.35, 0.42), (0.5, 0.9)), (70, 196, 236)), (((0.35, 0.42), (0.65, 0.42), (0.5, 0.9)), (112, 222, 248)), (((0.65, 0.42), (0.96, 0.42), (0.5, 0.9)), (30, 134, 206))):
            q.polygon(p(*l), fill=t)
    elif nombre == "esmeralda":
        fuera = ((0.34, 0.08), (0.66, 0.08), (0.84, 0.32), (0.84, 0.68), (0.66, 0.92), (0.34, 0.92), (0.16, 0.68), (0.16, 0.32))
        dentro = tuple((0.5 + (x - 0.5) * 0.55, 0.5 + (y - 0.5) * 0.55) for x, y in fuera)
        for i, t in enumerate(((186, 255, 206), (92, 226, 136), (26, 160, 78), (10, 112, 56), (8, 96, 48), (18, 134, 66), (60, 206, 112), (150, 250, 184))):
            q.polygon(p(fuera[i], fuera[(i + 1) % 8], dentro[(i + 1) % 8], dentro[i]), fill=t)
        q.polygon(p(*dentro), fill=(48, 208, 108))
        q.polygon(p(dentro[0], dentro[1], dentro[6], dentro[7]), fill=(112, 240, 156))
    elif nombre in ("oro", "netherita"):
        a, b, d = ((255, 246, 176), (248, 190, 48), (204, 122, 14)) if nombre == "oro" else ((156, 140, 140), (84, 74, 78), (46, 40, 46))
        q.polygon(p((0.3, 0.26), (0.96, 0.26), (0.7, 0.5), (0.04, 0.5)), fill=a)
        q.polygon(p((0.04, 0.5), (0.7, 0.5), (0.7, 0.76), (0.04, 0.76)), fill=b)
        q.polygon(p((0.7, 0.5), (0.96, 0.26), (0.96, 0.52), (0.7, 0.76)), fill=d)
        q.polygon(p((0.12, 0.56), (0.42, 0.56), (0.42, 0.61), (0.12, 0.61)), fill=a)
        if nombre == "netherita":
            q.polygon(p((0.5, 0.32), (0.76, 0.32), (0.66, 0.42), (0.38, 0.42)), fill=(214, 168, 92))
    elif nombre == "redstone":
        for x, y, r, t in ((0.5, 0.62, 0.36, (150, 8, 8)), (0.42, 0.5, 0.26, (214, 22, 18)), (0.62, 0.6, 0.18, (232, 40, 30)), (0.36, 0.42, 0.1, (255, 116, 96)), (0.6, 0.36, 0.1, (232, 40, 30)), (0.2, 0.76, 0.09, (214, 22, 18)), (0.84, 0.8, 0.07, (232, 40, 30)), (0.52, 0.7, 0.08, (255, 116, 96))):
            q.ellipse(c(x, y, r, r * 0.86), fill=t)
    elif nombre == "carbon":
        l = ((0.28, 0.14), (0.64, 0.1), (0.9, 0.34), (0.92, 0.64), (0.7, 0.88), (0.34, 0.9), (0.08, 0.68), (0.08, 0.38))
        for i, t in enumerate(((132, 140, 158), (88, 94, 112), (54, 58, 72), (38, 42, 54), (32, 36, 48), (48, 54, 68), (74, 82, 100), (112, 120, 140))):
            q.polygon(p(l[i], l[(i + 1) % 8], (0.46, 0.48)), fill=t)
        q.polygon(p((0.34, 0.34), (0.54, 0.29), (0.68, 0.46), (0.58, 0.64), (0.38, 0.64), (0.26, 0.49)), fill=(66, 72, 88))
    elif nombre == "manzana_dorada":
        mete(lambda d, v: [d.ellipse(c(x, y, r, s), fill=v) for x, y, r, s in ((0.34, 0.54, 0.27, 0.3), (0.66, 0.54, 0.27, 0.3), (0.42, 0.68, 0.22, 0.24), (0.58, 0.68, 0.22, 0.24))], (255, 250, 170), (252, 206, 52), (206, 128, 14))
        linea(((0.5, 0.32), (0.52, 0.16), (0.58, 0.07)), (108, 66, 26), 0.07)
        q.polygon(p((0.56, 0.24), (0.64, 0.1), (0.84, 0.06), (0.8, 0.2), (0.68, 0.27)), fill=(92, 196, 70))
        q.rectangle(c(0.24, 0.46, 0.045, 0.09), fill=(255, 255, 232))
    elif nombre == "corazon":
        mete(lambda d, v: d.ellipse(c(0.5, 0.5, 0.42), fill=v), (92, 190, 255), (28, 104, 226), (12, 40, 132))
        q.polygon(p((0.5, 0.78), (0.24, 0.5), (0.24, 0.36), (0.36, 0.28), (0.5, 0.38), (0.64, 0.28), (0.76, 0.36), (0.76, 0.5)), fill=(150, 236, 255))
        q.polygon(p((0.5, 0.68), (0.33, 0.48), (0.34, 0.4), (0.5, 0.47)), fill=(228, 252, 255))
    elif nombre == "nautilo":
        mete(lambda d, v: d.ellipse(c(0.52, 0.5, 0.42, 0.4), fill=v), (255, 244, 226), (238, 206, 176), (186, 128, 104))
        for k in range(7):
            a = math.radians(-20 + k * 38)
            linea(((0.56, 0.54), (0.52 + 0.42 * math.cos(a), 0.5 - 0.4 * math.sin(a))), (204, 92, 66), 0.06)
        q.ellipse(c(0.56, 0.54, 0.17), fill=(250, 232, 210))
        q.ellipse(c(0.58, 0.55, 0.08), fill=(178, 96, 76))
        q.polygon(p((0.08, 0.6), (0.3, 0.62), (0.44, 0.9), (0.2, 0.92)), fill=(120, 62, 54))
    elif nombre == "tridente":
        linea(((0.06, 0.94), (0.62, 0.38)), (34, 92, 98), 0.12)
        linea(((0.06, 0.94), (0.62, 0.38)), (92, 178, 172), 0.05)
        linea(((0.38, 0.28), (0.72, 0.62)), (58, 134, 134), 0.1)
        for a, b in (((0.38, 0.3), (0.62, 0.06)), ((0.56, 0.44), (0.94, 0.06)), ((0.7, 0.62), (0.94, 0.38))):
            linea((a, b), (126, 214, 204), 0.1)
            q.ellipse(c(*b, 0.055), fill=(214, 250, 242))
    elif nombre == "pez_globo":
        mete(lambda d, v: d.ellipse(c(0.5, 0.52, 0.34, 0.33), fill=v), (255, 226, 92), (244, 178, 34), (240, 222, 186))
        for k in range(12):
            a = k * math.pi / 6
            linea(((0.5 + 0.32 * math.cos(a), 0.52 + 0.31 * math.sin(a)), (0.5 + 0.45 * math.cos(a), 0.52 + 0.44 * math.sin(a))), (214, 134, 16), 0.055)
        for x in (0.33, 0.67):
            q.ellipse(c(x, 0.42, 0.095), fill=(255, 255, 255))
            q.ellipse(c(x, 0.43, 0.05), fill=(30, 26, 40))
        q.ellipse(c(0.5, 0.62, 0.075, 0.05), fill=(196, 74, 60))
    elif nombre == "alga":
        for x, f in ((0.3, 0), (0.54, 1.7), (0.76, 3.1)):
            l = [(x + 0.055 * math.sin(k * 0.9 + f), 0.95 - 0.085 * k) for k in range(11)]
            linea(l, (34, 108, 48), 0.09)
            for k in range(1, 10, 2):
                s = 1 if k % 4 == 1 else -1
                q.polygon(p(l[k], (l[k][0] + s * 0.14, l[k][1] - 0.1), (l[k][0] + s * 0.03, l[k][1] - 0.13)), fill=(96, 188, 74))
    elif nombre == "creeper":
        q.rectangle((0.08 * n, 0.08 * n, 0.92 * n, 0.92 * n), fill=(92, 184, 74))
        t = np.random.default_rng(5).random((8, 8))
        for i in range(8):
            for k in range(8):
                v = 0.82 + 0.4 * t[i, k]
                q.rectangle(((0.08 + 0.105 * k) * n, (0.08 + 0.105 * i) * n, (0.185 + 0.105 * k) * n, (0.185 + 0.105 * i) * n), fill=(round(92 * v), round(180 * v), round(74 * v)))
        for x0, y0, x1, y1 in ((1, 2, 3, 4), (5, 2, 7, 4), (3, 4, 5, 6), (2, 5, 6, 7), (2, 7, 3, 7.8), (5, 7, 6, 7.8)):
            q.rectangle(((0.08 + 0.105 * x0) * n, (0.08 + 0.105 * y0) * n, (0.08 + 0.105 * x1) * n, (0.08 + 0.105 * y1) * n), fill=(18, 28, 18))
    elif nombre == "tnt":
        q.rectangle((0.08 * n, 0.14 * n, 0.92 * n, 0.92 * n), fill=(214, 50, 36))
        for k in range(4):
            q.rectangle(((0.1 + 0.21 * k) * n, 0.14 * n, (0.16 + 0.21 * k) * n, 0.92 * n), fill=(246, 104, 78))
            q.rectangle(((0.23 + 0.21 * k) * n, 0.14 * n, (0.28 + 0.21 * k) * n, 0.92 * n), fill=(150, 26, 20))
        q.rectangle((0.08 * n, 0.38 * n, 0.92 * n, 0.68 * n), fill=(244, 240, 232))
        for x in (0.14, 0.68):
            q.rectangle((x * n, 0.43 * n, (x + 0.2) * n, 0.48 * n), fill=(36, 30, 30))
            q.rectangle(((x + 0.075) * n, 0.43 * n, (x + 0.125) * n, 0.64 * n), fill=(36, 30, 30))
        linea(((0.425, 0.64), (0.425, 0.43)), (36, 30, 30), 0.05)
        linea(((0.575, 0.64), (0.575, 0.43)), (36, 30, 30), 0.05)
        linea(((0.425, 0.45), (0.575, 0.62)), (36, 30, 30), 0.055)
        linea(((0.5, 0.16), (0.5, 0.04)), (74, 60, 48), 0.06)
    elif nombre == "disco":
        mete(lambda d, v: d.ellipse(c(0.5, 0.52, 0.44, 0.4), fill=v), (112, 112, 128), (58, 58, 70), (30, 30, 40))
        q.ellipse(c(0.5, 0.52, 0.31, 0.28), outline=(96, 96, 112), width=n // 34)
        q.ellipse(c(0.5, 0.52, 0.2, 0.18), fill=(96, 214, 86))
        q.pieslice(c(0.5, 0.52, 0.2, 0.18), 180, 330, fill=(186, 250, 150))
        q.ellipse(c(0.5, 0.52, 0.05), fill=(20, 20, 26))
    elif nombre == "mechero":
        q.arc((0.04 * n, 0.12 * n, 0.6 * n, 0.7 * n), 70, 330, fill=(150, 156, 170), width=round(0.12 * n))
        q.arc((0.04 * n, 0.12 * n, 0.6 * n, 0.7 * n), 150, 260, fill=(222, 228, 238), width=round(0.06 * n))
        q.polygon(p((0.5, 0.52), (0.78, 0.44), (0.94, 0.66), (0.78, 0.92), (0.5, 0.88), (0.38, 0.68)), fill=(74, 74, 86))
        q.polygon(p((0.5, 0.52), (0.78, 0.44), (0.66, 0.64), (0.38, 0.68)), fill=(124, 126, 140))
        for x, y, r in ((0.72, 0.2, 0.07), (0.88, 0.3, 0.05), (0.8, 0.08, 0.045)):
            q.ellipse(c(x, y, r), fill=(255, 190, 60))
    elif nombre == "polvora":
        for x, y, r, t in ((0.5, 0.68, 0.4, (84, 84, 90)), (0.46, 0.56, 0.28, (124, 124, 132)), (0.42, 0.46, 0.17, (164, 164, 172)), (0.66, 0.66, 0.13, (104, 104, 112)), (0.36, 0.42, 0.06, (212, 212, 218)), (0.58, 0.58, 0.05, (190, 190, 198)), (0.3, 0.7, 0.06, (58, 58, 64)), (0.56, 0.8, 0.06, (58, 58, 64)), (0.8, 0.36, 0.05, (124, 124, 132)), (0.16, 0.4, 0.045, (124, 124, 132))):
            q.ellipse(c(x, y, r, r * 0.66), fill=t)
    elif nombre == "estrella":
        q.ellipse(c(0.5, 0.5, 0.24), fill=(196, 214, 236))
        for k in range(8):
            a, r = k * math.pi / 4, 0.48 if k % 2 == 0 else 0.33
            q.polygon(p((0.5 + r * math.cos(a), 0.5 + r * math.sin(a)), (0.5 + 0.15 * math.cos(a + 0.6), 0.5 + 0.15 * math.sin(a + 0.6)), (0.5 + 0.15 * math.cos(a - 0.6), 0.5 + 0.15 * math.sin(a - 0.6))), fill=(236, 246, 255) if k % 2 == 0 else (150, 178, 220))
        q.ellipse(c(0.5, 0.5, 0.16), fill=(255, 255, 255))
        q.ellipse(c(0.5, 0.5, 0.075), fill=(190, 160, 236))
    elif nombre == "vara":
        for d, t, w in ((0, (186, 92, 8), 0.21), (-0.015, (250, 176, 34), 0.13), (-0.035, (255, 238, 142), 0.05)):
            linea(((0.14 + d, 0.88 + d), (0.86 + d, 0.16 + d)), t, w)
        for k in (0.3, 0.5, 0.7):
            linea(((k - 0.08, 0.94 - k), (k + 0.06, 1.08 - k)), (214, 118, 14), 0.04)
        for x, y in ((0.2, 0.3), (0.34, 0.18), (0.78, 0.7), (0.66, 0.84)):
            q.ellipse(c(x, y, 0.045), fill=(255, 150, 30))
    elif nombre == "cuarzo":
        for l, t in ((((0.3, 0.9), (0.2, 0.42), (0.34, 0.1), (0.46, 0.4), (0.5, 0.9)), (250, 244, 238)), (((0.46, 0.4), (0.34, 0.1), (0.52, 0.26), (0.58, 0.9), (0.5, 0.9)), (212, 198, 190)),
                     (((0.52, 0.9), (0.6, 0.48), (0.76, 0.26), (0.8, 0.54), (0.7, 0.9)), (255, 252, 248)), (((0.7, 0.9), (0.8, 0.54), (0.76, 0.26), (0.92, 0.5), (0.86, 0.9)), (196, 178, 170)), (((0.1, 0.9), (0.08, 0.64), (0.2, 0.52), (0.32, 0.9)), (224, 212, 204))):
            q.polygon(p(*l), fill=t)
        q.rectangle((0.06 * n, 0.84 * n, 0.92 * n, 0.94 * n), fill=(150, 58, 52))
    elif nombre == "elitros":
        for v in (-1, 1):
            t = lambda *l: p(*((0.5 + v * x, y) for x, y in l))
            q.polygon(t((0.02, 0.1), (0.2, 0.06), (0.36, 0.2), (0.46, 0.5), (0.45, 0.9), (0.34, 0.8), (0.27, 0.93), (0.2, 0.76), (0.12, 0.84), (0.06, 0.5)), fill=(150, 146, 176))
            q.polygon(t((0.02, 0.1), (0.2, 0.06), (0.36, 0.2), (0.4, 0.4), (0.22, 0.34), (0.06, 0.42)), fill=(206, 202, 226))
            for a, b in (((0.08, 0.2), (0.3, 0.84)), ((0.1, 0.14), (0.4, 0.74)), ((0.06, 0.26), (0.16, 0.74))):
                q.line(t(a, b), fill=(98, 92, 128), width=round(0.035 * n))
        q.rectangle(c(0.5, 0.16, 0.06, 0.09), fill=(92, 78, 116))
    elif nombre == "frasco":
        q.rectangle((0.4 * n, 0.04 * n, 0.6 * n, 0.14 * n), fill=(150, 104, 58))
        q.rectangle((0.38 * n, 0.14 * n, 0.62 * n, 0.32 * n), fill=(214, 236, 232))
        q.ellipse(c(0.5, 0.62, 0.36, 0.33), fill=(214, 236, 232))
        q.ellipse(c(0.5, 0.64, 0.29, 0.26), fill=(120, 206, 44))
        q.pieslice(c(0.5, 0.64, 0.29, 0.26), 180, 360, fill=(190, 246, 82))
        q.ellipse(c(0.38, 0.54, 0.06), fill=(255, 255, 226))
        q.ellipse(c(0.6, 0.7, 0.05), fill=(236, 255, 140))
    elif nombre == "caparazon":
        mete(lambda d, v: d.pieslice((0.06 * n, 0.08 * n, 0.94 * n, 1.12 * n), 180, 360, fill=v), (226, 184, 226), (164, 112, 164), (104, 62, 108))
        q.rectangle((0.06 * n, 0.6 * n, 0.94 * n, 0.74 * n), fill=(140, 90, 142))
        for x in (0.16, 0.42, 0.68):
            q.rectangle((x * n, 0.72 * n, (x + 0.16) * n, 0.86 * n), fill=(122, 76, 126))
        q.polygon(p((0.36, 0.2), (0.64, 0.2), (0.72, 0.44), (0.28, 0.44)), fill=(240, 208, 238))
        linea(((0.3, 0.46), (0.26, 0.6)), (112, 66, 116), 0.04)
        linea(((0.7, 0.46), (0.74, 0.6)), (112, 66, 116), 0.04)
    elif nombre == "perla":
        mete(lambda d, v: d.ellipse(c(0.5, 0.5, 0.42), fill=v), (94, 208, 190), (28, 118, 112), (8, 44, 52))
        q.arc(c(0.5, 0.5, 0.29), 20, 160, fill=(62, 168, 154), width=round(0.06 * n))
        q.ellipse(c(0.36, 0.33, 0.11, 0.08), fill=(214, 252, 240))
        q.ellipse(c(0.6, 0.58, 0.13), fill=(14, 66, 70))
    else:
        raise KeyError(nombre)
    return capa


def simbolo(nombre, lado, puntos=20):
    """El símbolo en puntos gordos, con su borde oscuro, como los objetos del juego."""
    a = np.asarray(_dibujo(nombre).convert("RGBA"), float)
    m = puntos - 2
    k = np.asarray(Image.fromarray((a[..., 3]).astype(np.uint8)).resize((m, m), Image.Resampling.BOX), float) / 255
    c = np.stack([np.asarray(Image.fromarray((a[..., i] * a[..., 3] / 255).astype(np.uint8)).resize((m, m), Image.Resampling.BOX), float) for i in range(3)], -1)
    c = np.pad(c / np.maximum(k, 1e-3)[..., None], ((1, 1), (1, 1), (0, 0)))
    lleno = np.pad(k > 0.45, 1)
    fuera = np.zeros_like(lleno)
    fuera[1:] |= lleno[:-1]
    fuera[:-1] |= lleno[1:]
    fuera[:, 1:] |= lleno[:, :-1]
    fuera[:, :-1] |= lleno[:, 1:]
    fuera &= ~lleno
    c = np.round(np.clip((c - 128) * 1.08 + 130, 0, 255) / 8) * 8
    borde = c[lleno].mean(0) * 0.28
    s = np.zeros((puntos, puntos, 4))
    s[lleno] = np.concatenate((c[lleno], np.full((lleno.sum(), 1), 255)), 1)
    s[fuera] = (*borde, 255)
    return Image.fromarray(np.clip(s, 0, 255).astype(np.uint8)).resize((lado, lado), Image.Resampling.NEAREST if lado % puntos == 0 else Image.Resampling.BOX if lado < puntos else Image.Resampling.LANCZOS)


# --- Los temas: los símbolos, en el orden de Suerte.java ---------------------------------------------------------------------------

LUCES = {  # encendida y apagada
    "animales": ((255, 214, 122), (170, 104, 44)), "oceano": ((214, 255, 246), (92, 164, 168)), "materiales": ((255, 206, 112), (160, 96, 40)),
    "creeper": ((206, 255, 150), (62, 120, 54)), "nether": ((255, 226, 130), (184, 104, 40)), "objetos": ((255, 246, 255), (188, 142, 206)),
}
BOTON = {"animales": (255, 104, 72), "oceano": (255, 122, 96), "materiales": (255, 84, 64), "creeper": (255, 74, 58), "nether": (255, 170, 44), "objetos": (190, 96, 255)}

_madera, _hierro = lambda s, c, v=False: bloque(tablas(s, c, v)), dict(c=(96, 100, 112), brillo=0.55, metal=0.7)
TEMAS = {
    "animales": dict(
        cuerpo=granja, remate=cerdo, simbolos=("corona", "ajolote", "zorro", "cerdo", "vaca", "gallina"), celda=((250, 240, 214), (240, 226, 190)), tabla=(70, 26, 20), letra=((255, 236, 176), (96, 24, 16)), placa=-15.0,
        paleta=lambda: dict(adoquin=bloque(adoquin(2, (142, 140, 138))), tablas=_madera(1, (178, 44, 38), True), tejado=_madera(3, (92, 68, 60)), blanco=_madera(6, (238, 232, 220), True), heno=bloque(np.clip(tablas(7, (222, 182, 58), True, 0.5), 0, 255)), madera=_madera(8, (164, 118, 68)), cuerda=dict(c=(150, 62, 40)), espiga=dict(c=(236, 194, 78)), hierro=_hierro)),
    "oceano": dict(
        cuerpo=oceano, remate=guardian, simbolos=("corona", "corazon", "nautilo", "tridente", "pez_globo", "alga"), celda=((232, 246, 244), (210, 234, 234)), tabla=(8, 48, 66), letra=((150, 26, 62), (255, 250, 240)), placa=-14.9,
        paleta=lambda: dict(arena=bloque(_grano(4, (226, 210, 160), 0.12)), prismarina=bloque(ladrillo(5, (98, 172, 158), (64, 120, 122), 0.24)), oscura=bloque(ladrillo(6, (52, 100, 86), (34, 68, 62), 0.2, 4, 4)), oro=ORO,
                            concha=dict(c=(255, 255, 255), brillo=0.3, dibujo=lambda x, y, z, g: np.array((252, 178, 168)) + (np.array((255, 240, 224)) - np.array((252, 178, 168))) * np.abs(np.cos(np.arctan2(x, y - 27) * 7.5))[:, None] ** 0.8), coral=bloque(_grano(8, (232, 92, 170), 0.3)), fuego=bloque(_grano(9, (246, 196, 62), 0.3)), alga=bloque(_grano(10, (76, 158, 60), 0.4)))),
    "materiales": dict(
        cuerpo=mina, remate=vagoneta, simbolos=("corona", "diamante", "esmeralda", "oro", "redstone", "carbon"), celda=((236, 234, 230), (218, 216, 214)), tabla=(40, 36, 38), letra=((255, 226, 128), (54, 32, 14)), placa=-16.55,
        paleta=lambda: dict(adoquin=bloque(adoquin(3, (128, 128, 130))), menas=bloque(menas(4, (124, 124, 128), ((74, 214, 226), (246, 196, 62), (220, 40, 34), (44, 200, 100), (216, 166, 136), (52, 54, 62)))), tronco=_madera(5, (112, 80, 46), True), tablon=_madera(6, (152, 112, 64)), hierro=_hierro,
                            diamante=dict(c=(74, 214, 226), brillo=0.9, fino=14), esmeralda=dict(c=(44, 206, 104), brillo=0.9, fino=14), oro=ORO, rubi=dict(c=(226, 44, 38), brillo=0.8, fino=14))),
    "creeper": dict(
        cuerpo=creeper, remate=cabeza_creeper, simbolos=("corona", "creeper", "tnt", "disco", "mechero", "polvora"), celda=((236, 246, 226), (216, 234, 204)), tabla=(20, 40, 20), letra=((214, 255, 176), (16, 34, 16)), placa=-14.75,
        paleta=lambda: dict(piel=bloque(PIEL(30)), pezuna=bloque(_grano(13, (40, 62, 40), 0.4)), oscuro=dict(c=(48, 52, 50), brillo=0.3), dinamita=bloque(np.where((np.arange(16) % 4 == 0)[None, :, None], (150, 26, 20), _grano(14, (222, 62, 42), 0.16))), banda=dict(c=(240, 236, 228)), mecha=dict(c=(92, 78, 62)))),
    "nether": dict(
        cuerpo=nether, remate=blaze, simbolos=("corona", "estrella", "netherita", "vara", "piglin", "cuarzo"), celda=((248, 230, 214), (238, 208, 186)), tabla=(44, 12, 12), letra=((255, 214, 96), (74, 14, 8)), placa=-13.65,
        paleta=lambda: dict(negra=bloque(ladrillo(7, (58, 50, 62), (34, 28, 38), 0.4, 8, 8)), ladrillo=bloque(ladrillo(8, (92, 28, 34), (44, 12, 18), 0.3)), oro=ORO, lava=bloque(lava(3), luz=True))),
    "objetos": dict(
        cuerpo=fin, remate=dragon, simbolos=("corona", "elitros", "caparazon", "manzana_dorada", "frasco", "perla"), celda=((250, 246, 226), (236, 228, 206)), tabla=(30, 16, 46), letra=((255, 246, 255), (72, 28, 92)), placa=-14.55,
        paleta=lambda: dict(obsidiana=bloque(_grano(6, (44, 30, 68), 0.7), brillo=0.35), piedra=bloque(ladrillo(9, (222, 224, 160), (176, 176, 116), 0.12)), pilar=bloque(np.where((np.arange(16) % 4 == 0)[None, :, None], (132, 90, 132), _grano(15, (184, 134, 184), 0.14))), purpura=bloque(ladrillo(10, (170, 122, 170), (122, 80, 122), 0.16, 8, 8)),
                            vidrio=dict(c=(222, 92, 246), luz=True), chorus=bloque(_grano(16, (112, 66, 116), 0.5)), flor=bloque(_grano(17, (206, 160, 206), 0.4)))),
}


def paleta(tema):
    a, b = LUCES[tema]
    return {**TEMAS[tema]["paleta"](), "hondo": HONDO, "flecha": dict(c=(214, 48, 46) if tema != "animales" else (246, 176, 40), brillo=0.8, fino=26), "boton": dict(c=BOTON[tema], luz=True), "par": dict(c=a, luz=True), "impar": dict(c=b, luz=True)}


def mueble(tema):
    e = Escultura(((-18, 0, -20), (18, 48, 16)), 0.5)
    TEMAS[tema]["cuerpo"](e)
    e.d = np.maximum(e.d, 0.02 - e.p[..., 1])
    return e
