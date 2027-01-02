"""Las figuras de los comercios que se ven desde todos los lados: la moneda del banco, el poste de la barbería, el peine del museo, el tren y los globos de la juguetería, las herramientas del taller y los farolillos del Sushi.

Las escribe generar_rotulos.py. Van con liso.py: lo redondo, en caras planas con su sombra, y no en escalones. Cada una llena los 3 bloques que admite el juego; las medidas, en puntos, son las de siempre.
"""
import math

import numpy as np

from liso import Liso, arco, distancia, mirando, relieve, relleno

ORO, ORO2, BRONCE = dict(c=(240, 184, 62), brillo=.5, metal=.5), dict(c=(206, 146, 40), brillo=.4, metal=.5), dict(c=(150, 96, 34), brillo=.3, metal=.5)
HIERRO, ACERO, NEGRO = dict(c=(104, 112, 126), brillo=.35, metal=.5), dict(c=(178, 186, 200), brillo=.45, metal=.5), dict(c=(40, 40, 50), brillo=.35)
ROJO, AZUL, VERDE = dict(c=(200, 44, 42), brillo=.5), dict(c=(44, 92, 190), brillo=.5), dict(c=(58, 138, 70), brillo=.5)


def veta(a, b, P):
    """La madera de un mango: rayas finas a lo largo."""
    return 1 - 0.2 * (np.sin(P[..., 0] * 7 + P[..., 2] * 5 + np.sin(P[..., 1] * 0.5) * 1.4) > 0.55)


MADERA = dict(c=(158, 104, 60), brillo=.2, pinta=veta)
sube = lambda d, ancho: np.clip(d / ancho, 0, 1)


def moneda():
    """En este banco, la divisa es un peine."""
    l, n, r = Liso(1.34, "dos"), 20, 9
    x, y = np.eye(3)[:2]
    borde = [(r * math.cos(math.pi * (2 * i + 1) / n), r * math.sin(math.pi * (2 * i + 1) / n)) for i in range(n)]
    peine = [[(-4.6, 1.1), (-4.6, 2.6), *arco(0, 1.2, 4.6, 160, 20, 9, 2.6), (4.6, 2.6), (4.6, 1.1)]] + [[(a, 1.3), (a, -3.5), (a + .9, -3.5), (a + .9, 1.3)] for a in np.linspace(-4.6, 3.7, 7)]

    def alto(P):
        px, py = P[..., 0], P[..., 1]
        d = np.hypot(px, py)
        h = 0.5 * sube(r - .15 - d, .5) - 0.7 * sube(7.5 - d, .6)  # el cordón del borde y el fondo hundido
        g = np.arctan2(py, px) * 30 / math.pi  # las perlas
        h = h + 0.42 * np.sqrt(np.clip(1 - (((g - np.round(g)) * 2.6) ** 2 + ((d - 6.6) / .33) ** 2), 0, 1))
        for q in peine:
            h = np.maximum(h, np.where(relleno([q], px, py), -0.2 + 0.75 * sube(distancia([q], px, py), .45), -9))
        return h

    def tinta(a, b, P):
        d = np.hypot(P[..., 0], P[..., 1])
        h = alto(P)
        return np.where(d > 7.3, 1.04, np.where(h > -.19, 1.12, .8))

    with l.en(escala=48 / 18):
        l.tronco((0, 0, -1.4), (0, 0, 1.4), r, r, ORO2, n, "", lambda vuelta, h: 0.82 + 0.36 * (np.floor(vuelta * n * 6) % 2))
        for s in (-1, 1):
            l.poligono((0, 0, 1.4 * s), (0, 0, s), x, borde, y, ORO, tinta, None, relieve(alto, (0, 0, s)))
    return l


def poste():
    """El de las barberías: las rayas suben en espiral por el cristal."""
    l, n = Liso(1.34, "dos"), 12

    def rayas(vuelta, h):
        k = (vuelta * 2 + h * 3.2) % 1
        c = np.ones((*k.shape, 3)) * (246, 244, 238)
        c[k < .27] = (206, 40, 44)
        c[(k >= .5) & (k < .77)] = (40, 82, 176)
        return c * (1 - .22 * np.clip(np.abs(h - .5) * 2 - .86, 0, 1) / .14)[..., None]

    with l.en(escala=48 / 22.4):
        l.tronco((0, -7.3, 0), (0, 7.3, 0), 2.7, 2.7, dict(c=(255, 255, 255), brillo=.85, fino=40), n, "", rayas)
        for s in (-1, 1):
            a = lambda q, w, ra, rb, m, t: l.tronco((0, min(q * s, w * s), 0), (0, max(q * s, w * s), 0), ra if s > 0 else rb, rb if s > 0 else ra, m, n, t)
            a(7.3, 8.5, 3.6, 3.6, ORO, "ab")
            a(8.5, 9.9, 3, 1.3, ORO2, "")
        l.bolita((0, 9.95, 0), .95, ORO)
        l.tronco((0, -11, 0), (0, -9.9, 0), .5, 1.3, ORO, 8, "a")
    return l


def farolillo(papel, tinta):
    """De papel y con la luz encendida: aros de bambú, tapas negras, un pez a cada lado y una borla. Cuelga del techo."""
    l, rx, ry = Liso(2, "todos"), 7.4, 9.2
    pez = [(-5.36, 0.0), (-3.96, 1.82), (-1.44, 2.66), (1.08, 1.96), (3.04, 0.49), (5.42, 2.52), (4.58, 0.0), (5.42, -2.52), (3.04, -0.49), (1.08, -1.96), (-1.44, -2.66), (-3.96, -1.82)]

    def pliegos(P):
        x, y, z = (P[..., k] for k in range(3))
        h = y / ry
        c = np.ones((*h.shape, 3)) * papel
        c = c * (1.02 - .36 * h * h)[..., None] + (255, 196, 110) * (.2 * np.exp(-(h / .42) ** 2))[..., None]  # la llama, a través del papel
        c[np.abs(h) > .8] = tinta
        c = c * (1 - .2 * (np.abs((y / 1.55) % 1 - .5) > .4))[..., None]  # los aros
        u = np.arctan2(x, np.abs(z)) * rx * np.where(z < 0, 1, -1)
        c[relleno([pez], u, y)] = tinta
        c[np.hypot(u + 3.1, y - .5) < .55] = papel
        return c

    with l.en(escala=48 / 29):
        l.bola((0, 0, 0), (rx, ry, rx), dict(c=(255, 255, 255), luz=True), 8, 14, pliegos, entre=(-64, 64))
        for s in (-1, 1):
            l.tronco((0, min(8 * s, 9.3 * s), 0), (0, max(8 * s, 9.3 * s), 0), 3.7, 3.7, NEGRO, 14, "ab")
        l.tronco((0, 9.3, 0), (0, 14.5, 0), .45, .45, NEGRO, 6, "")
        l.bolita((0, -10, 0), .95, ORO)
        l.tronco((0, -14.5, 0), (0, -10.6, 0), 1.35, .7, dict(c=tinta, brillo=.1), 8, "a", lambda vuelta, h: 1 - .3 * (np.floor(vuelta * 24) % 2))
    return l


def globo(color):
    """De los que se escapan y se quedan en el techo, con su cordel."""
    l = Liso(1, "todos")
    with l.en(escala=48 / 30):
        l.bola((0, 6.8, 0), (6.8, 8.2, 6.8), dict(c=color, brillo=.9, fino=30), 8, 14, lambda P: 1 - .16 * np.clip(-P[..., 1] / 8.2, 0, 1))
        l.tronco((0, -2.5, 0), (0, -1.1, 0), 1.25, .35, dict(c=color, brillo=.4), 8, "a")
        l.tubo([(0, -2.4, 0), (.5, -5, .3), (-.5, -8, -.3), (.4, -11.5, .2), (0, -15, 0)], .22, dict(c=(236, 232, 224)), 4)
    return l


def peine():
    """El de oro macizo, con el lomo grabado."""
    l = Liso(1.2, "dos")
    borde = [(-10, -6), (-8, -6), (-8, 1)]
    for i in range(8):
        x = -7.15 + i * 1.9
        borde += [(x, 1), (x + .2, -5.6), (x + .8, -5.6), (x + 1, 1)]
    borde += [(8, 1), (8, -6), (10, -6), *arco(0, 1.6, 10, 0, 180, 11, 5)]

    def grabado(x, y):
        h = 0
        for k in range(-3, 4):  # una rama de hojas a lo largo del lomo
            for s in (-1, 1):
                u, v = x - k * 2.1, y - 3.6 + .12 * k * k
                a, b = u * .8 + v * s * .6, -u * .6 * s + v * .8
                h = h - .45 * np.clip(1 - ((a - .85) / .95) ** 2 - (b / .42) ** 2, 0, 1) ** .5
        return h - .35 * np.clip(1 - np.abs(y - 1.75) / .22, 0, 1)

    with l.en(escala=48 / 20):
        l.plancha(borde, -1.2, 1.2, ORO, ORO2, bisel=.4, alto=grabado)
    return l


def tren():
    """Una locomotora de hojalata. Avanza hacia el sur."""
    l = Liso(1.2, "todos")

    def chapa(c, alto, ancho, ventana=None):
        """Una pared pintada, con su ribete dorado y, si la tiene, una ventana."""
        def f(a, b, P):
            q = np.ones((*a.shape, 3)) * c
            borde = np.minimum(ancho / 2 - np.abs(a), alto / 2 - np.abs(b))
            q[(borde > .3) & (borde < .62)] = (240, 190, 70)
            if ventana:
                x, y, w, h = ventana
                d = np.minimum(w / 2 - np.abs(a - x), h / 2 - np.abs(b - y))
                q[d > 0] = (240, 190, 70)
                q[d > .32] = (168, 216, 236)
                q[(d > .32) & (np.abs(a - x + (b - y) * .6) < .3)] = (226, 244, 250)
            return q
        return f

    def rueda(u, v, P):
        d, g = np.hypot(u, v), np.arctan2(v, u)
        radio = np.abs(((g / math.pi * 4) % 1) - .5) < .16
        return np.where((d > 1.35)[..., None], (232, 180, 66), np.where((d < .45)[..., None], (232, 180, 66), np.where(radio[..., None], (196, 44, 42), (70, 26, 34))))

    with l.en(escala=48 / 18):
        l.caja((0, -3.1, -.3), (2.7, .8, 8.1), ROJO, "ab", pinta={k: chapa((200, 44, 42), 1.6, w) for k, w in (("e", 16.2), ("o", 16.2), ("n", 5.4), ("s", 5.4))})
        l.caja((0, -4.15, -.3), (3.3, .3, 8.7), NEGRO)
        l.tronco((0, .1, -2.4), (0, .1, 7.6), 2.7, 2.7, VERDE, 12, "b", lambda vuelta, h: np.where(((np.abs(h - np.array((.12, .5, .88))[:, None, None]) < .022).any(0))[..., None], (240, 190, 70), np.where((h > .9)[..., None], (52, 52, 62), (58, 138, 70))),
                 lambda u, v, P: np.where((np.hypot(u, v) > 2.1)[..., None], (240, 190, 70), np.where((np.abs(np.hypot(u, v) - 1.5) < .14)[..., None], (110, 112, 124), (52, 52, 62))), desde=15)
        l.tronco((0, .1, 7.6), (0, .1, 8.5), 1, .9, ORO, 8, "b", None, lambda u, v, P: np.where((np.hypot(u, v) < .68)[..., None], (255, 248, 206), (240, 184, 62)))
        # La cabina y su techo curvo.
        l.caja((0, .9, -5.3), (2.9, 3.3, 2.9), AZUL, "ab", pinta={"e": chapa((44, 92, 190), 6.6, 5.8, (0, -1, 3.4, 2.7)), "o": chapa((44, 92, 190), 6.6, 5.8, (0, -1, 3.4, 2.7)), "n": chapa((44, 92, 190), 6.6, 5.8, (0, -1, 3.2, 2.7)), "s": chapa((44, 92, 190), 6.6, 5.8)})
        l.plancha([*arco(0, 4, 3.7, 0, 180, 7, 1.7)], -8.7, -1.9, dict(c=(250, 204, 72), brillo=.5), pinta=None)
        # Chimenea, cúpula y farol.
        l.tronco((0, 2.5, 5.2), (0, 5, 5.2), .8, .8, NEGRO, 8, "").tronco((0, 5, 5.2), (0, 6.6, 5.2), .85, 1.6, ORO, 8, "ab", None, lambda u, v, P: np.where((np.hypot(u, v) < 1.1)[..., None], (34, 32, 40), (240, 184, 62)) if P[..., 1].mean() > 6 else np.ones(u.shape))
        l.tronco((0, 2.3, 1.6), (0, 3.4, 1.6), 1.15, 1.1, ORO, 8, "").tronco((0, 3.4, 1.6), (0, 4, 1.6), 1.1, .5, ORO, 8, "b")
        # El quitapiedras, en cuña.
        for s in (-1, 1):
            l.cara((1.45 * s, -5.2, 8.75), *mirando((s * .45, 0, 1)), 3.2, 1.9, ROJO, lambda a, b, P: np.where((np.abs((a * 1.6) % 1 - .5) < .2)[..., None], (240, 190, 70), (176, 34, 36)))
        for z, r in ((-5.6, 2.1), (-.6, 2.1), (4.4, 2.1)):
            for s in (-1, 1):
                l.tronco((s * 2.5, -4.9, z), (s * 3.5, -4.9, z), r, r, ORO2, 10, "ab", None, rueda)
        for s in (-1, 1):
            l.caja((3.65 * s, -5.3, -.6), (.16, .3, 5.6), ACERO, "o" if s > 0 else "e")
    return l


def herramientas():
    """Un pico, un martillo y un hacha colgados sobre el mostrador. En bloques desde el centro del cartel de 5 de ancho."""
    l = Liso(3.4, "s")
    with l.en(escala=48 / 5):
        for x, cual in ((-1.5, "pico"), (0, "martillo"), (1.5, "hacha")):
            with l.en((x, 0, .12), None, .062):
                l.tronco((0, -6.4, 0), (0, 6, 0), .95, .8, MADERA, 6, "", lados=(1, 2, 3, 4))
                l.tronco((0, -6.6, 0), (0, -2.6, 0), 1.1, 1.05, dict(c=(128, 34, 40), brillo=.25, pinta=lambda a, b, P: np.where((P[..., 1] * 1.1 + P[..., 0] * .5) % 1 < .25, .66, 1)), 6, "a", lados=(1, 2, 3, 4))
                if cual == "pico":
                    m = dict(c=(74, 200, 206), brillo=.6, metal=.2)
                    l.plancha([*arco(0, -1.5, 9.6, 145, 35, 9, 9.8), *arco(0, -2.6, 8.9, 32, 148, 9, 8.3)], -.8, .8, m, dict(c=(48, 150, 166), brillo=.5), sin="n", bisel=.6)
                    l.caja((0, 7, 0), (1.5, 1.5, 1.35), dict(c=(52, 158, 172), brillo=.5), "n", canto=.4)
                elif cual == "martillo":
                    l.caja((0, 7, 0), (3.95, 1.7, 1.7), HIERRO, "neo", canto=.45)
                    for s in (-1, 1):
                        l.tronco((min(s * 3.4, s * 5.5), 7, 0), (max(s * 3.4, s * 5.5), 7, 0), 2.35, 2.35, ACERO, 10, "ab", None)
                else:
                    l.plancha([(-1.9, 4.9), (-2.5, 7.6), (.4, 8.3), *arco(-2.2, 6.2, 8.1, 36, -42, 7), (.6, 4.5)], -.7, .7, HIERRO, ACERO, lambda x, y, P: np.where((np.hypot(x + 2.2, y - 6.2) > 6.5)[..., None], (226, 232, 240), (112, 120, 136)), "n", bisel=.5)
                    l.caja((-.3, 6.5, 0), (1.5, 1.8, 1.3), HIERRO, "n", canto=.4)
    return l
