"""La escultura del gólem (ver generar_monumento.py): sentado en el pedestal, cubierto de musgo y de hiedra, ofrece una amapola con una gata dormilona en la cabeza.
Mide 48 puntos de lado y de alto, como las demás, y mira hacia z negativa.
"""

import numpy as np

from escultor import Escultura, curva, giro, marco
from gran_calva import ORO, YESO


def grano(x, y, z, g):
    return 0.9 + 0.18 * np.random.default_rng(2).random(len(x)) ** 2


HIERRO = dict(c=(176, 168, 156), brillo=0.14, fino=12, dibujo=grano)
HIERRO2 = dict(c=(128, 122, 116), brillo=0.1, dibujo=grano)
MUSGO = dict(c=(94, 136, 58), dibujo=grano)
HOJA = dict(c=(58, 122, 54))
PETALO = dict(c=(222, 44, 44), brillo=0.15)
TALLO = dict(c=(70, 140, 62))
OJO = dict(c=(96, 214, 255), luz=True)
NEGRO = dict(c=(36, 32, 34), brillo=0.2)
GATA = dict(c=(246, 244, 240), brillo=0.1)
ROSA = dict(c=(240, 160, 170))
FLOR = dict(c=(250, 206, 90))
LILA = dict(c=(190, 140, 220))


def amapola(e, c, g, k, petalo="petalo", centro="negro"):
    """Abierta hacia el eje y de g. k es su tamaño."""
    for n in range(5):
        a = np.radians(72 * n)
        e.pon(e.bola(c + g @ np.array((1.7 * k * np.cos(a), 0.4 * k, 1.7 * k * np.sin(a))), (1.75 * k, 0.65 * k, 1.75 * k), g), petalo)
    e.pon(e.bola(c + g @ np.array((0, 0.9 * k, 0)), (0.95 * k, 0.6 * k, 0.95 * k), g), centro)


def gata(e, c, g, k=1.0, pelo="gata", ojos="negro", nariz="rosa"):
    """Nube, sentada y con la cola a un lado. k es su tamaño."""
    def punto(x, y, z):
        return c + g @ (np.array((x, y, z), float) * k)

    e.pon(e.bola(punto(0, 1.5, 0.6), (1.8 * k, 2.0 * k, 2.2 * k), g), pelo)
    e.pon(e.bola(punto(0, 3.6, -0.7), (1.75 * k, 1.5 * k, 1.5 * k), g), pelo, 1.2 * k)
    for q in (-1, 1):
        e.pon(e.hueso(punto(q * 1.0, 4.8, -0.7), punto(q * 1.3, 6.0, -0.6), 0.65 * k, 0.2 * k), pelo)
        e.pon(e.hueso(punto(q * 0.7, 1.4, -1.0), punto(q * 0.7, 0.0, -1.6), 0.6 * k), pelo)
        e.pon(e.bola(punto(q * 0.7, 3.95, -2.15), (0.34 * k, 0.42 * k, 0.3 * k), g), ojos)
    e.pon(e.bola(punto(0, 3.45, -2.3), (0.3 * k, 0.25 * k, 0.3 * k), g), nariz)
    e.pon(e.tubo([punto(0.6, 0.6, 2.4), punto(3.2, 0.4, 2.6), punto(4.4, -0.6, 0.8), punto(4.8, -2.6, 0.2)], [0.6 * k, 0.6 * k, 0.55 * k, 0.45 * k]), pelo)


def tronco(e):
    """Más ancho arriba y algo encorvado hacia delante."""
    x, y, z = (e.p[..., k] for k in range(3))
    e.pon(e.bloque((0, 16.4, 4), (6.4, 3.2, 4.6), 1.4), "hierro2")
    ancho, fondo = np.interp(y, (18, 23, 29, 32), (6.2, 8.0, 9.8, 8.2)), np.interp(y, (18, 23, 29, 32), (4.4, 5.2, 6.0, 4.8))
    k = ((np.abs(x) / ancho) ** 3.4 + (np.abs(z - np.interp(y, (18, 32), (4.2, 2.0))) / fondo) ** 3.4) ** (1 / 3.4)
    e.pon(e._borroso(np.maximum((k - 1) * 5.6, np.maximum(18.4 - y, y - 32)).astype(np.float32), 2), "hierro", 0.3)
    for q in (-1, 1):
        e.pon(e.bloque((q * 4.4, 27.4, -3.0), (3.8, 3.0, 1.0), 0.7, giro(x=-6, y=q * -9)), "hierro", 0.15)
    e.pon(e.disco((0, 22.8, -1.4), 2.5, 0.8, 0.3, giro(x=84)), "oro")
    e.pon(e.disco((0, 22.8, -2.1), 1.6, 0.6, 0.2, giro(x=84)), "ojo")


def brazos(e):
    pon = e.pon
    for q in (-1, 1):
        pon(e.bola((q * 11.0, 29.6, 2.0), 3.6), "hierro", 0.4)
        pon(e.aro((q * 11.4, 27.8, 1.8), 3.0, 0.5, giro(z=q * 24)), "oro")
    # el que descansa en la rodilla
    pon(e.hueso((12.4, 27.2, 1.6), (15.2, 21.8, -1.4), 2.2, 2.0), "hierro2")
    pon(e.bola((15.4, 21.2, -1.8), 2.3), "oro")
    pon(e.bloque((13.2, 20.6, -5.0), (2.4, 3.9, 2.4), 0.9, marco((0.62, 0.12, 0.75), (0, 1, 0))), "hierro", 0.2)
    mano = np.array((10.6, 20.4, -8.2))
    pon(e.bloque(mano, (2.7, 1.3, 2.5), 0.7, giro(x=12, y=24)), "hierro2")
    for k in range(4):
        a = mano + giro(y=24) @ np.array((-2.0 + 1.35 * k, 0.1, -2.0))
        pon(e.tubo([a, a + np.array((-0.6, -0.5, -1.6)), a + np.array((-0.8, -2.2, -2.0))], [0.8, 0.75, 0.6]), "hierro")
    # el que ofrece la amapola
    pon(e.hueso((-12.2, 27.2, 1.6), (-14.6, 22.2, -2.0), 2.2, 2.0), "hierro2")
    pon(e.bola((-14.8, 21.6, -2.4), 2.3), "oro")
    g = marco((0.32, 0.42, -0.85), (0, 1, 0.4))
    pon(e.bloque((-13.0, 23.8, -7.0), (2.4, 4.4, 2.4), 0.9, g), "hierro", 0.2)
    mano = np.array((-11.2, 26.6, -12.2))
    pon(e.bloque(mano, (2.5, 2.7, 1.7), 0.8, g), "hierro2")
    for k in range(3):
        a = mano + np.array((-1.9 + 1.5 * k, 0.8, -1.5))
        pon(e.tubo([a, a + np.array((0, 0.2, -2.0)), a + np.array((0.3, 1.9, -2.4))], [0.85, 0.8, 0.65]), "hierro")
    pon(e.tubo([mano + (2.4, 0.2, 0), mano + (2.6, 1.6, -1.4)], [0.9, 0.7]), "hierro")
    flor = mano + np.array((0.0, 9.6, -2.4))
    pon(e.tubo(curva([mano + (0.2, 0.4, -1.6), mano + (0.8, 4, -1.9), flor], 8), [0.42] * 8), "tallo")
    pon(e.bola(mano + (2.2, 3.6, -1.9), (1.7, 0.4, 0.9), giro(z=30)), "hoja")
    amapola(e, flor, giro(x=-52, y=8), 1.0)


def piernas(e):
    """Una hacia delante, con el pie en el suelo, y la otra con la rodilla en alto."""
    pon = e.pon
    pon(e.hueso((4.0, 16.6, 1), (9.4, 16.0, -6.6), 3.0, 2.7), "hierro2")
    pon(e.bola((10.0, 16.0, -7.2), (2.9, 2.9, 2.7)), "oro")
    pon(e.bloque((11.0, 10.8, -12.0), (2.7, 5.2, 2.7), 0.9, giro(x=-22, z=6)), "hierro", 0.2)
    pon(e.bloque((11.9, 5.0, -15.4), (3.1, 1.6, 3.9), 0.8, giro(x=-14, y=-12)), "hierro2")
    pon(e.hueso((-4.0, 16.6, 1), (-5.2, 21.6, -5.0), 3.0, 2.6), "hierro2")
    pon(e.bola((-5.3, 21.8, -5.4), (2.8, 2.8, 2.6)), "oro")
    pon(e.bloque((-5.4, 17.0, -7.2), (2.6, 4.6, 2.6), 0.9, giro(x=-6)), "hierro", 0.2)
    pon(e.bloque((-5.6, 13.6, -8.6), (3.0, 1.5, 3.8), 0.7), "hierro2")


def verde(e):
    """Musgo donde da el cielo, matas en los hombros e hiedra que cae por ellos, con flores."""
    azar = np.random.default_rng(6)
    ruido = e._borroso(np.random.default_rng(4).random(e.n).astype(np.float32), 2)
    sube = np.gradient(e._borroso(np.minimum(e.d, 4), 1), e.dado)[1]
    sin = np.isin(e.m, [e.materiales.index(v) for v in ("ojo", "oro", "petalo", "negro", "tallo", "hoja")])
    e.tinta(np.where((e.d < 1.0) & ~sin & (sube > 0.55) & (ruido * 20 - 9.6 > np.abs(e.p[..., 0] * 0.03)), -1.0, 1.0), "musgo")
    for _ in range(70):
        a = azar.uniform(-1, 1)
        p = (a * 9.5 + azar.normal() * 1.2, 32.0 - abs(a) * 2.0 + azar.normal() * 0.4, 2.4 + azar.normal() * 2.6)
        e.pon(e.bola(p, azar.uniform(0.6, 1.2)), "musgo")
    for x, z, largo in ((10.4, -1.6, 9), (8.2, -3.2, 6.5), (12.6, -0.6, 11), (-9.6, -2.6, 5.5)):
        for k in range(int(largo / 0.9)):
            p = (x + 0.7 * np.sin(k * 1.3) + 0.5 * np.sign(x) * (k > 3), 31.8 - 0.9 * k, z - 0.8 + 0.3 * np.cos(k))
            e.pon(e.bola(p, (0.95, 0.75, 0.7)), "hoja")
            if k % 4 == 2:
                e.pon(e.bola((p[0] + 0.4, p[1], p[2] - 0.7), 0.6), ("flor", "lila")[k // 4 % 2])


def golem():
    e = Escultura()
    pon = e.pon
    tronco(e)
    # la cabeza, cuadrada y con la nariz larga de los gólems
    g, c = giro(x=-10, y=-8, z=5), np.array((0, 35.6, -1.2))

    def punto(x, y, z):
        return c + g @ np.array((x, y, z), float)

    pon(e.disco((0, 32.4, 0.0), 4.0, 1.2, 0.3), "hierro2")
    pon(e.bloque(punto(0, 0.6, 0), (4.9, 4.7, 4.4), 1.3, g), "hierro")
    pon(e.bloque(punto(0, -3.2, -0.5), (4.3, 1.5, 4.3), 0.8, g), "hierro2", 0.2)
    pon(e.bloque(punto(0, 2.3, -4.3), (4.7, 0.95, 0.9), 0.5, g), "hierro2")
    pon(e.hueso(punto(0, 1.2, -4.8), punto(0, -2.6, -5.9), 1.0, 1.35), "hierro", 0.3)
    for q in (-1, 1):
        pon(e.bloque(punto(q * 2.6, 0.4, -4.3), (1.35, 1.15, 0.7), 0.4, g), "negro")
        pon(e.bola(punto(q * 2.6, 0.4, -4.9), (0.95, 0.95, 0.5), g), "ojo")
        pon(e.disco(punto(q * 5.0, -0.2, 0.2), 1.5, 0.8, 0.3, g @ giro(z=90)), "oro")
    brazos(e)
    piernas(e)
    # grietas
    for a, b in (((-7.5, 30, -3.6), (-4.2, 25.4, -4.2)), ((-4.2, 25.4, -4.2), (-5.4, 22.6, -3.6)), ((3.2, 38.8, -5.4), (1.8, 36, -5.6)), ((11.6, 13.6, -13), (9.8, 9.6, -15.0))):
        e.quita(e.hueso(a, b, 0.3))
    verde(e)
    gata(e, punto(1.0, 5.4, 0.2), giro(y=-18))
    e.quita(47.9 - e.p[..., 1])
    return e, dict(hierro=HIERRO, hierro2=HIERRO2, musgo=MUSGO, hoja=HOJA, petalo=PETALO, tallo=TALLO, ojo=OJO, negro=NEGRO, gata=GATA, rosa=ROSA, oro=ORO, flor=FLOR, lila=LILA, yeso=YESO)
