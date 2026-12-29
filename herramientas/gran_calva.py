"""La escultura de la Gran Calva (ver generar_monumento.py): un moái de piedra con la calva y el bigote de oro.
Mide 48 puntos de lado y de alto; apoya en el pedestal, a 13 de altura, y mira hacia z negativa. Cada material dice también qué bloque lo representa sin gráficos.
"""

import numpy as np

from escultor import Escultura

APOYO = 13
ORO = dict(c=(236, 178, 66), brillo=0.75, metal=1, fino=18, bloque="oro")
ROCA = dict(c=(132, 130, 132), brillo=0.08, fino=12, bloque="piedra", dibujo=lambda x, y, z, g: 0.9 + 0.2 * np.random.default_rng(1).random(len(x)) ** 2)
YESO = dict(c=(206, 202, 194), brillo=0.04, bloque="yeso")
OJO = dict(c=(236, 234, 228), bloque="marmol")
CRISTAL = dict(c=(96, 214, 255), luz=True, bloque="luz")
MUSGO = dict(c=(98, 128, 62), bloque="piedra")


def moai():
    e = Escultura()
    pon = e.pon
    x, y, z = (e.p[..., k] for k in range(3))
    ax = np.abs(x)
    # torso hundido en la tierra, con las manos en la tripa
    pon(e.bloque((0, 14.2, 2.2), (9.4, 7.0, 5.2), 2.8), "roca")
    for q in (-1, 1):
        pon(e.tubo([(q * 9.4, 18.6, 1.6), (q * 9.8, 15.4, -0.6), (q * 3.6, 14.6, -3.9)], [2.2, 1.9, 1.3]), "roca", 0.8)
        for k in range(4):
            e.quita(e.hueso((q * 1.4, 13.4 + 0.75 * k, -5.5), (q * 4.0, 13.5 + 0.8 * k, -5.3), 0.22))
    # cabeza alargada: frente, pómulos y mandíbula
    an = np.interp(y, (21, 23, 29, 34, 38, 40), (5.6, 7.0, 7.2, 6.9, 7.1, 7.0)).astype(np.float32)
    fo = np.interp(y, (21, 23, 29, 34, 38, 40), (4.6, 5.9, 5.8, 5.6, 6.0, 6.0)).astype(np.float32)
    k = ((np.abs(x) / an) ** 3 + (np.abs(z - 0.4) / fo) ** 3) ** (1 / 3)
    c = np.maximum((k - 1) * 5.2, np.maximum(21.4 - y, y - 40))
    c = e._borroso(c, 2)
    pon(c, "roca", 0.3)
    pon(e.bola((0, 39.4, 0.4), (7.3, 7.8, 6.6)), "roca", 0.6)
    pon(e.bloque((0, 20.6, 1), (6.2, 2.6, 4.2), 1.0), "roca", 0.5)
    # cuencas hondas bajo una ceja corrida
    for q in (-1, 1):
        e.quita(e.bola((q * 3.3, 35.0, -6.1), (2.6, 1.9, 2.2)), 0.5)
        pon(e.bola((q * 3.2, 35.0, -4.2), (1.7, 1.15, 0.9)), "ojo")
        pon(e.bola((q * 3.0, 35.0, -5.0), (0.75, 0.75, 0.45)), "pupila")
        pon(e.hueso((q * 0.8, 37.6, -6.0), (q * 5.9, 38.3, -4.2), 1.25, 1.0), "roca", 0.6)
        # orejas largas
        pon(e.bloque((q * 7.4, 32.5, 0.8), (0.95, 5.2, 1.7), 0.7), "roca", 0.3)
        pon(e.bola((q * 7.6, 27.6, 0.6), (1.25, 1.5, 1.6)), "oro")
    # nariz larga
    pon(e.hueso((0, 37.4, -5.6), (0, 30.6, -8.0), 1.1, 1.9), "roca", 0.6)
    for q in (-1, 1):
        pon(e.bola((q * 1.75, 30.2, -6.9), (1.3, 1.2, 1.4)), "roca", 0.4)
    # labios apretados y mentón
    pon(e.bloque((0, 25.0, -5.6), (3.4, 0.75, 1.2), 0.5), "roca", 0.5)
    pon(e.bloque((0, 23.4, -5.2), (4.8, 1.6, 1.6), 1.0), "roca", 0.8)
    # bigote de oro
    for q in (-1, 1):
        pon(
            e.tubo([(q * 0.4, 28.0, -7.5), (q * 2.8, 27.6, -7.6), (q * 5.6, 27.0, -6.5), (q * 8.2, 28.2, -5.2), (q * 9.3, 30.6, -4.8)], [1.2, 1.75, 1.45, 0.95, 0.5]),
            "oro",
        )
    # la calva, de oro pulido
    e.tinta(np.where((y - 40.2 > 0) & (e.d < 1.5), -1.0, 1.0), "oro")
    # musgo en la base
    r = e._borroso(np.random.default_rng(4).random(e.n).astype(np.float32), 2)
    e.tinta(np.where((r * 22 - 10.6 > (y - 13) * 0.9) & (e.d < 1.5), -1.0, 1.0), "musgo")
    e.quita(e.p[..., 1] - 13.0)
    return e, dict(roca=ROCA, oro=ORO, ojo=OJO, pupila=CRISTAL, musgo=MUSGO, yeso=YESO)
