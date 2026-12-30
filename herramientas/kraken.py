"""La escultura del kraken (ver generar_monumento.py): sale del agua que rebosa del pedestal, levanta un velero y deja caer los tentáculos hasta el suelo.
Mide 48 puntos de lado y de alto, como la Gran Calva, y mira hacia z negativa.
"""

import numpy as np

from escultor import Cuerda, Escultura, giro, marco

PIEL = dict(c=(162, 44, 62), brillo=0.42, fino=20)
PIEL2 = dict(c=(106, 26, 58), brillo=0.42, fino=20)
VENTOSA = dict(c=(246, 196, 176), brillo=0.25)
OJO = dict(c=(255, 214, 84), luz=True)
PUPILA = dict(c=(24, 14, 22), brillo=0.6)
MADERA = dict(c=(134, 84, 48), brillo=0.06, dibujo=lambda x, y, z, g: 0.84 + 0.2 * ((np.floor(y * 1.0) % 2)))
MADERA2 = dict(c=(92, 56, 34), brillo=0.06)
VELA = dict(c=(238, 230, 212), brillo=0.05, hueco=0.6)
AGUA = dict(c=(42, 132, 176), brillo=0.7, fino=10)
ESPUMA = dict(c=(226, 244, 250), brillo=0.3)
BANDERA = dict(c=(196, 46, 52), brillo=0.1)
YESO = dict(c=(206, 202, 194), brillo=0.04)


def tentaculo(e, puntos, radios, panza):
    c = Cuerda(puntos, radios, 110, panza)
    e.pon(c.distancia(e)[0], "piel", 1.4)
    # las ventosas, de dos en dos mientras quepan
    s, fin = c.largo[-1] * 0.12, c.largo[-1] * 0.97
    while s < fin:
        p, r, t, b, l = c.en(s)
        q = max(0.32, 0.36 * r)
        for lado in (-1, 1) if r > 1.0 else (0,):
            m = p + b * r * (0.86 if lado else 0.98) + l * lado * r * 0.45
            g = marco(b, t)
            e.pon(e.disco(m, q * 1.25, max(0.36, q * 0.6), 0.15, g), "ventosa")
            if q > 0.5:
                e.pon(e.disco(m + b * q * 0.42, q * 0.55, 0.3, 0, g), "piel2")
        s += max(1.0, 2.5 * q)


def barco(e, c, g):
    """Un velero de unos 15 puntos, con la proa hacia el eje z negativo de g."""
    def punto(x, y, z):
        return np.array(c) + g @ np.array((x, y, z), float)

    q = (e.p - np.array(c, np.float32)) @ g.astype(np.float32)
    x, y, z = (q[..., k] for k in range(3))
    # casco: se estrecha hacia la proa y hacia la quilla
    ancho = np.interp(z, (-8.5, -5, 0, 5, 7), (0.2, 2.3, 3.2, 3.0, 2.6))
    fondo = np.interp(z, (-8.5, -5, 0, 7), (0.4, -2.2, -2.8, -2.4))
    borda = np.interp(z, (-8.5, -4, 2, 3, 7), (2.2, 1.0, 0.6, 2.6, 3.0))
    u = np.clip((y - fondo) / 3.2, 0, 1)
    d = np.maximum.reduce([np.abs(x) - ancho * np.sqrt(np.clip(u, 0.02, 1)), y - borda, fondo - y, z - 7, -8.6 - z]) * 0.8
    e.pon(d.astype(np.float32), "madera")
    e.quita(np.maximum.reduce([np.abs(x) - ancho + 0.8, 0.1 - y, z - 2.4, -6.5 - z]).astype(np.float32))
    e.pon(np.maximum.reduce([np.abs(np.abs(x) - ancho) - 0.45, np.abs(y - borda) - 0.45, z - 7.2, -8.6 - z]).astype(np.float32), "madera2")
    e.pon(e.hueso(punto(0, 1.6, -7.6), punto(0, 3.6, -12), 0.45, 0.3), "madera2")
    # dos palos con dos velas hinchadas cada uno
    for zz, alto, medio in ((-2.6, 11.5, 3.5), (2.4, 13, 4.0)):
        e.pon(e.hueso(punto(0, 0, zz), punto(0, alto, zz), 0.45, 0.35), "madera2")
        for y0, y1, k in ((2.6, 6.6, 1.0), (7.2, alto - 1.2, 0.74)):
            m = (y0 + y1) / 2
            panza = zz - 0.5 - 1.3 * np.cos(np.clip((y - m) / (y1 - y0) * 3.1, -1.5, 1.5)) * np.cos(np.clip(x / (medio * k) * 1.3, -1.5, 1.5))
            e.pon((np.maximum.reduce([np.abs(z - panza) - 0.42, np.abs(x) - medio * k, np.abs(y - m) - (y1 - y0) / 2]) * 0.8).astype(np.float32), "vela")
            e.pon(e.hueso(punto(-medio * k - 0.5, y1 + 0.1, zz - 0.4), punto(medio * k + 0.5, y1 + 0.1, zz - 0.4), 0.35), "madera2")
    e.pon(e.bloque(punto(0, 13.4, 3.4), (0.3, 0.7, 1.2), 0, g), "bandera")


def kraken():
    e = Escultura()
    pon = e.pon
    # el agua que rebosa del pedestal
    pon(e.bloque((0, 13.3, 0), (10.4, 1.0, 10.4), 0.6), "agua")
    rng = np.random.default_rng(3)
    # el manto, echado hacia atrás y un poco ladeado, y sus aletas
    g = giro(x=20, z=6)
    pon(e.bola((0.4, 34.5, 5.6), (7.6, 11.2, 7.6), g), "piel")
    pon(e.bola((0, 23.6, 0.4), (8.0, 7.2, 7.2)), "piel", 3.0)
    pon(e.bola((0, 17, 0), (8.2, 4.5, 8.0)), "piel", 2.0)
    for q in (-1, 1):
        pon(e.bola((q * 7.2 + 0.6, 38.5, 8.2), (3.4, 4.6, 1.1), giro(x=20, z=q * -38)), "piel2", 0.8)
    # ojos grandes, encendidos y con el párpado caído
    for q in (-1, 1):
        pon(e.bola((q * 4.6, 25.2, -4.2), (3.3, 3.1, 3.0)), "piel", 0.9)
        pon(e.bola((q * 4.5, 25.0, -5.7), (2.35, 2.25, 2.1)), "ojo")
        pon(e.bloque((q * 4.35, 24.9, -7.6), (0.42, 1.5, 0.6), 0.2), "pupila")
        pon(e.hueso((q * 1.2, 26.0, -7.4), (q * 7.4, 28.6, -5.2), 1.15, 0.9), "piel2", 0.3)
    # manchas en el manto
    for _ in range(26):
        a, b = rng.uniform(-1.4, 1.4), rng.uniform(-0.2, 1.3)
        n = g @ np.array((np.sin(a) * np.cos(b), np.sin(b), -np.cos(a) * np.cos(b)))
        c = np.array((0.4, 34.5, 5.6)) + n * np.array((7.7, 11.2, 7.7))
        e.tinta(np.where(e.d < 1.2, e.bola(c, rng.uniform(0.6, 1.35)), 1), "piel2")
    # el velero, atrapado en alto a la izquierda de quien mira
    gb, cb = giro(x=14, y=62, z=16), (14.2, 34.0, -5.5)
    barco(e, cb, gb)
    # el tentáculo que lo abraza: sube por fuera y da vuelta y media al casco
    abrazo = [(5, 16, -1), (11, 16.5, -2), (17.5, 19.5, -3), (18.5, 25, -3.5)]
    for k in range(9):
        a = np.radians(-100 + k * 62)
        abrazo.append(tuple(np.array(cb) + gb @ np.array((4.3 * np.cos(a), -0.6 + 3.6 * np.sin(a), 3.6 - 1.05 * k))))
    tentaculo(e, abrazo, [3.0, 3.0, 2.8, 2.5] + [2.1 - 0.17 * k for k in range(9)], (0.2, 1, 0.1))
    # el que se levanta al otro lado y se enrosca enseñando las ventosas
    rosca = [(-15.0 + r * np.cos(a), 37.5 + r * np.sin(a), -4.5 - 0.35 * k) for k, (a, r) in enumerate((np.radians(200 - 52 * k), 5.6 - 0.55 * k) for k in range(9))]
    tentaculo(e, [(-5, 16, -1), (-11, 16.2, -2.5), (-17, 20, -4), (-19.6, 27.5, -4.4)] + rosca, [3.0, 3.0, 2.8, 2.5] + [2.2 - 0.19 * k for k in range(9)], (0.3, 1, 0.2))
    # los que caen por los bordes del pedestal y se apoyan en el suelo
    for puntos, radios in (
        ([(-4, 15.5, -3), (-7, 15.6, -8.6), (-10.6, 14.6, -11.6), (-12.6, 8, -13.2), (-13.4, 2.6, -15.2), (-17, 1.7, -18.4), (-21, 2.0, -16.6), (-20.2, 2.2, -13.2), (-18, 2.0, -14.6)], [2.8, 2.7, 2.5, 2.2, 2.0, 1.6, 1.2, 0.8, 0.5]),
        ([(4, 15.5, -3), (7, 15.8, -8.6), (10.8, 14.4, -11.4), (12.4, 9, -13.4), (14.6, 6.2, -17.6), (18.6, 7.6, -19.4), (20.4, 11.4, -17.8), (18.6, 13.6, -16.4), (17.2, 11.6, -16.8)], [2.8, 2.7, 2.5, 2.2, 1.9, 1.55, 1.2, 0.85, 0.5]),
        ([(6, 15.5, 2), (11, 15.4, 4), (14, 11.5, 5.4), (14.6, 5, 6.6), (17.4, 1.9, 9.4), (21.4, 2.0, 8.4), (21, 2.0, 4.6), (18.6, 2.0, 5.6)], [2.8, 2.6, 2.4, 2.1, 1.7, 1.3, 0.9, 0.5]),
        ([(-6, 15.5, 2), (-11, 15.4, 4), (-14, 11.5, 5.4), (-14.8, 4.6, 7.4), (-18.4, 1.8, 10.6), (-20.6, 1.9, 15), (-17, 1.9, 17), (-15.6, 1.9, 14)], [2.8, 2.6, 2.4, 2.1, 1.7, 1.3, 0.9, 0.5]),
        ([(3, 15.5, 5), (5, 15.4, 10), (6.4, 11, 14), (6.6, 4, 15.4), (9.6, 1.8, 19), (14, 1.9, 20.4), (16, 1.9, 17)], [2.8, 2.6, 2.3, 2.0, 1.5, 1.0, 0.5]),
        ([(-3, 15.5, 5), (-5, 15.4, 10), (-6, 12, 14), (-7.4, 8, 18), (-11, 8.6, 20.6), (-13.4, 12.4, 19.4), (-11.4, 13.6, 17.6)], [2.8, 2.6, 2.3, 1.9, 1.5, 1.0, 0.5]),
    ):
        tentaculo(e, puntos, radios, (0, -1, 0))
    # espuma alrededor del cuerpo
    for _ in range(34):
        a, r = rng.uniform(0, 6.28), rng.uniform(8.0, 10.3)
        pon(e.bola((np.cos(a) * r, 14.3, np.sin(a) * r), (rng.uniform(0.7, 1.5), 0.6, rng.uniform(0.7, 1.5))), "espuma")
    return e, dict(piel=PIEL, piel2=PIEL2, ventosa=VENTOSA, ojo=OJO, pupila=PUPILA, madera=MADERA, madera2=MADERA2, vela=VELA, agua=AGUA, espuma=ESPUMA, bandera=BANDERA, yeso=YESO)
