#!/usr/bin/env python3
"""Lo esculpido de «Brocha gorda», «La patata caliente», «La calva resbaladiza» y «Simón dice», y los palcos y las salas donde se juegan.

Sigue las normas de esculpir_juegos.py, y se maneja igual: --solo NOMBRES, --fotos CARPETA.
Lo que rodea una pista redonda va en doce trozos iguales: cada uno se modela en su arco, con el centro de la pista delante (z negativa).
"""
import math
from functools import partial

import numpy as np

import esculpir_juegos as b
from escultor import Escultura, giro
from esculpir_juegos import dentro, grano, tabla, xyz

LADO = 31  # lo que mide un paño de pared o de suelo, en bloques
SALA = LADO / 3
A = lambda *v: np.array(v, float)


def liso(c, brillo=0.06, **k):
    return dict(c=c, brillo=brillo, **k)


def arco(e, radio, escala):
    """Para un trozo de corona: distancia al centro en bloques, grados desde el medio y altura en bloques. radio: a cuántos bloques del centro se coloca."""
    x, y, z = xyz(e)
    u = 16 / escala
    q = z + radio * u
    e.recorte = np.abs(x) * math.cos(math.radians(15)) - q * math.sin(math.radians(15)) < 0.3  # treinta grados justos
    return np.hypot(x, q) / u, np.degrees(np.arctan2(x, q)), y / u


def en_arco(radio, escala, r, grados, h):
    """El punto del modelo que está a r bloques del centro, a esos grados y a esa altura."""
    u, a = 16 / escala, math.radians(grados)
    return (r * math.sin(a) * u, h * u, (r * math.cos(a) - radio) * u)


# --- Los palcos --------------------------------------------------------------------------------------------------

def palco(farol=True):
    """Terciopelo, molduras doradas y una fila de butacas. El suelo queda a 5,06 bloques de la base. Las butacas van junto a la barandilla: más atrás, el propio palco tapa media pista. farol: si no tiene otro palco encima."""
    e = Escultura(((-24, 0, -13), (24, 48, 13)), 0.5)
    s, u = 6, 16 / 6
    r, a, _ = arco(e, 30, s)
    h = e.p[..., 1]
    e.pon(dentro((27 - r) * u, (r - 33.6) * u, 10.5 - h, h - 13.5), "tarima")
    e.pon(dentro((27.4 - r) * u, (r - 33.4) * u, 8.6 - h, h - 10.6), "viga")
    # El frente: una moldura y, debajo, la tela recogida en ondas con su fleco.
    e.pon(dentro((26.7 - r) * u, (r - 27.5) * u, 10 - h, h - 14), "marfil")
    for c, g in ((14, 0.75), (10.2, 0.6)):
        e.pon(np.hypot((r - 26.75) * u, h - c) - g, "oro")
    onda = np.abs(np.sin(np.radians(a * 18)))
    fondo = 7.2 - 4.4 * onda
    pliegue = 0.35 * np.sin(np.radians(a * 90))
    tela = dentro(np.abs((r - 27.05) * u - pliegue) - 0.8, h - 10, fondo - h)
    e.pon(tela, "terciopelo")
    e.tinta(dentro(tela, h - fondo - 1.3), "oro")
    for k in range(-1, 2):
        p = en_arco(30, s, 26.8, k * 10, 0)
        e.pon(e.bola((p[0], 8.2, p[2]), (1.3, 1.5, 1.2)), "oro")
        e.pon(e.hueso((p[0], 7.4, p[2]), (p[0], 2.6, p[2]), 0.5, 1.0), "oro")
    # Butacas.
    for k in range(5):
        g = -12 + k * 6
        q = np.abs(a - g) * math.pi / 180 * r * u
        e.pon(dentro(q - 3.6, (27.55 - r) * u, (r - 29) * u, 13 - h, h - 16.2), "terciopelo")
        respaldo = dentro(q - 3.6, (28.8 - r) * u, (r - 29.4) * u, 13 - h, h - 20.4 + 0.12 * q * q)
        e.pon(respaldo, "terciopelo")
        e.tinta(dentro(np.abs(h - 20.6 + 0.12 * q * q) - 0.9, (28.7 - r) * u, (r - 29.5) * u, q - 3.8), "oro")
    # El antepecho de detrás.
    e.pon(dentro((32.6 - r) * u, (r - 33.4) * u, 13 - h, h - 20.4), "marfil")
    e.pon(dentro((32.4 - r) * u, (r - 33.7) * u, np.abs(h - 21) - 0.8), "oro")
    caseton = dentro((33.3 - r) * u, np.abs(np.abs(a) - 7.2) * math.pi / 180 * r * u - 7.5, np.abs(h - 17) - 2.2)
    e.quita(dentro(caseton, (33.2 - r) * u))
    if not farol:
        return e
    # Un farol en el centro y la guirnalda, que llega a la del palco siguiente.
    c = en_arco(30, s, 33, 0, 0)
    e.pon(e.hueso((c[0], 20, c[2]), (c[0], 38, c[2]), 0.95), "marfil")
    for v, g in ((22.4, 1.8), (29, 1.3), (37.6, 1.7)):
        e.pon(e.bola((c[0], v, c[2]), (g, 0.9, g)), "oro")
    e.pon(e.bola((c[0], 41.4, c[2]), 3.2), "lampara")
    e.pon(e.hueso((c[0], 44.4, c[2]), (c[0], 46.6, c[2]), 0.9, 0.3), "oro")
    baja = lambda g: 37 - 7.5 * (1 - (1 - abs(g) / 15) ** 2)
    for k in range(-15, 15):
        p, q = (en_arco(30, s, 33, g, baja(g) / u) for g in (k, k + 1))
        e.pon(e.hueso(p, q, 0.36), "viga")
    for k in range(-4, 5):
        g = k * 3.4
        if k:
            p = en_arco(30, s, 33, g, baja(g) / u)
            q = np.abs(a - g) * math.pi / 180 * r * u
            e.pon(dentro(np.abs((r - 33) * u) - 0.4, h - p[1], p[1] - 4.4 - h, q - (h - p[1] + 4.4) * 0.45), "terciopelo" if k % 2 else "banderin")
    for g in (-13.6, -6.8, 6.8, 13.6):
        p = en_arco(30, s, 33, g + 1.7, baja(g + 1.7) / u)
        if abs(g + 1.7) < 14.4:
            e.pon(e.bola((p[0], p[1] - 0.8, p[2]), 0.95), "lampara")
    return e


PALCO = dict(marfil=liso((204, 194, 170), 0.1), terciopelo=liso((150, 24, 40), 0.1, dibujo=grano(31, 0.12)), lampara=dict(c=(255, 226, 158), luz=True), banderin=liso((240, 200, 96)),
    tarima=liso((132, 84, 50), 0.14, dibujo=lambda x, y, z, g: (0.82 + 0.3 * np.random.default_rng(4).random(64)[np.floor((np.hypot(x, z + 80) - 70) / 2.2).astype(int) % 64]) * np.where((np.hypot(x, z + 80) % 2.2) < 0.5, 0.66, 1)))


def pilar(torneada=True):
    """Un tramo de columna; encajan unos encima de otros. Sin tornear pesa mucho menos."""
    e = Escultura(((-9, 0, -9), (9, 48, 9)), 0.5 if torneada else 1)
    x, y, z = xyz(e)
    r = np.hypot(x, z)
    perfil = np.interp(y, (0, 2, 4, 6, 24, 42, 44, 46, 48), (7.6, 7.6, 6, 4.6, 5.8, 4.6, 6, 7.6, 7.6)) if torneada else np.where(np.abs(y - 24) > 21, 7, 4.6)
    estria = 0 if not torneada else np.where((y > 7) & (y < 41), 0.5 * np.maximum(0, np.sin(np.arctan2(z, x) * 12)), 0)
    e.pon((r - perfil + estria) * 0.8, "marfil")
    for v in (4.6, 43.4):
        e.pon(e.aro((0, v, 0), 5.6, 1), "oro")
    return e


# --- El taller del pintor ------------------------------------------------------------------------------------------

def bote(color):
    """Un bote de pintura abierto, con los churretes por fuera. Ocupa 2,6 bloques de radio y 3 de alto."""
    e = Escultura(((-24, 0, -24), (24, 34, 24)), 0.75)
    x, y, z = xyz(e)
    r, a = np.hypot(x, z), np.arctan2(z, x)
    e.pon(dentro(r - 20.4, y - 23.4, -y), "acero")
    e.quita(dentro(r - 18.4, 20.8 - y))
    for v in (1.2, 22.8):
        e.pon(e.aro((0, v, 0), 20.4, 1.2), "acero")
    e.pon(dentro(r - 20.8, 4 - y, y - 18), "papel")
    e.tinta(dentro(r - 21.4, np.abs(y - 11) - 3.6, np.abs(np.abs(a * 20) - 31) - 14), "pintura")
    e.pon(dentro(r - 18.8, y - 21.2 - 0.5 * np.sin(x * 0.4) * np.cos(z * 0.3), 18 - y), "pintura")
    m = np.random.default_rng(5)
    for k in range(9):
        g, largo = k * math.tau / 9 + m.random() * 0.4, 4 + 14 * m.random()
        p = A(math.cos(g), 0, math.sin(g))
        e.pon(e.tubo([p * 18 + (0, 22, 0), p * 20.8 + (0, 24, 0), p * 21.6 + (0, 21, 0), p * 21.6 + (0, 22 - largo, 0)], [1.8, 1.9, 1.7, 2.1]), "pintura", 0.8)
    for q in (-1, 1):
        e.pon(e.disco((q * 21, 19, 0), 2, 1, 0.3, giro(z=90)), "hierro")
    e.pon(e.tubo([(-21.6, 19, 0), (-20, 25, 7), (-11, 30.6, 14), (0, 32.4, 16.4), (11, 30.6, 14), (20, 25, 7), (21.6, 19, 0)], [0.7] * 7), "hierro")
    return e


BOTE = lambda c: dict(pintura=dict(c=c, brillo=0.5, fino=10), papel=liso((240, 236, 224)))


def goma():
    """Seis bloques por tres, y dos de alto: de las de dos colores, con una esquina gastada."""
    e = Escultura(((-24, 0, -13), (24, 16, 13)), 0.5)
    x, y, z = xyz(e)
    e.pon(e.bloque((0, 7.2, 0), (22.6, 7.2, 11.4), 1.6), "rosa")
    e.quita(e.bola((-27, 17, -13), (12, 9, 13)), 1.5)
    e.tinta(x - 6 - 0.4 * y, "azulgoma")
    e.tinta(dentro(np.where(x > 6 + 0.4 * y, -1.0, 1.0)), "rosa")
    e.pon(dentro(np.abs(x - 11) - 8, np.maximum(np.abs(y - 7.2) - 7.8, np.abs(z) - 12)), "papel")
    e.tinta(dentro(np.abs(np.abs(x - 11) - 6.2) - 0.8, np.maximum(np.abs(y - 7.2) - 8.4, np.abs(z) - 12.6)), "azulgoma")
    e.tinta(dentro(np.abs(x - 11) - 3.6, np.abs(z) - 5, 14 - y), "rojo")
    m = np.random.default_rng(3)
    for k in range(12):
        e.pon(e.bola((-22 + 9 * m.random(), 0.4, -12 + 8 * m.random()), 0.6 + 0.5 * m.random()), "rosa")
    return e


GOMA = dict(rosa=liso((236, 122, 140), 0.1, dibujo=grano(32, 0.1)), azulgoma=liso((58, 96, 176), 0.1, dibujo=grano(33, 0.12)), papel=liso((244, 240, 230)))


def lapiz():
    """Hexagonal, mordido por un extremo, con la punta hacia x negativa. Doce bloques."""
    e = Escultura(((-24, 0, -7), (24, 13, 7)), 0.5)
    x, y, z = xyz(e)
    q = y - 5.6
    hexa = np.maximum.reduce([np.abs(q * math.cos(t) + z * math.sin(t)) for t in (0, math.pi / 3, -math.pi / 3)])
    e.pon(dentro(hexa - 5.4, -12 - x, x - 16), "barniz")
    e.tinta(dentro(np.abs(q) - 1.4, hexa - 6, np.abs(x) - 9, np.where(np.floor(x * 0.8) % 4 < 3, -1.0, 1.0)), "oro")
    cono = np.hypot(q, z) - 5.6 * np.clip((x + 23.8) / 12, 0, 1)
    e.pon(dentro(cono, x + 11.6 - 0.6 * np.cos(6 * np.arctan2(z, q))), "abeto")
    e.tinta(dentro(cono - 1, x + 19.4), "mina")
    e.pon(e.disco((17, 5.6, 0), 5.7, 2.2, 0.3, giro(z=90)), "acero")
    for k in (15.8, 17.2, 18.6):
        e.pon(e.aro((k, 5.6, 0), 5.6, 0.45, giro(z=90)), "oro")
    e.pon(dentro(np.hypot(q, z) - 5.2, 18 - x, e.bola((18, 5.6, 0), (5.4, 6, 6))), "rosa")
    return e


LAPIZ = dict(barniz=liso((242, 178, 34), 0.45, fino=14), abeto=liso((226, 178, 122), dibujo=grano(34, 0.12)), mina=liso((46, 46, 54), 0.4), rosa=GOMA["rosa"])


def tubo_oleo(color):
    """Estrujado, con el tapón al lado y la pintura fuera. Nueve bloques."""
    e = Escultura(((-24, 0, -12), (24, 15, 12)), 0.75)
    x, y, z = xyz(e)
    t = np.clip((x + 13) / 34, 0, 1)
    ancho, alto = 6.4 + 2.2 * t, 5.4 * (1 - t) ** 0.8 + 0.8
    arruga = 0.5 * np.sin(x * 1.1 + 0.4 * z) * t
    e.pon(dentro((np.hypot(z / ancho, (y - alto) / alto) - 1) * np.minimum(ancho, alto), -13 - x, x - 20) + arruga * 0.4, "plomo")
    e.tinta(dentro(np.abs(x - 1) - 9), "papel")
    e.tinta(dentro(np.abs(x - 1) - 6.6), "pintura")
    e.pon(e.bloque((20.6, 1.6, 0), (1.6, 1.6, 9), 0.4), "plomo")
    e.pon(e.hueso((-12, 5.4, 0), (-15, 5, 0), 5, 2.6), "plomo")
    e.pon(e.disco((-16.6, 5, 0), 2.4, 1.6, 0.2, giro(z=90)), "acero")
    e.pon(e.tubo([(-17, 4.8, 0), (-19.6, 3, 0.6), (-19, 1.6, 4), (-21, 1.3, 7), (-17, 1.4, 9)], [1.9, 2.1, 2, 1.8, 1]), "pintura", 0.6)
    e.pon(e.disco((-9, 1.8, -9.6), 2.4, 1.8, 0.3), "tapon")
    return e


TUBO = lambda c: dict(pintura=dict(c=c, brillo=0.45, fino=10), papel=liso((240, 238, 230)), plomo=dict(c=(196, 200, 208), brillo=0.55, metal=0.6, fino=12), tapon=liso((40, 40, 48), 0.3))


def marco():
    """La moldura dorada del lienzo, con hojas talladas y una venera en el medio."""
    e = Escultura(((-24, 0, -8), (24, 20, 8)), 0.5)
    s = 3.75
    u = 16 / s
    r, a, h = arco(e, 19.8, s)
    h = h - 1.35  # lo que asoma por debajo del lienzo
    en = lambda q, g, v: en_arco(19.8, s, q, g, v + 1.35)
    alto = np.interp(r, (18.5, 18.9, 19.3, 19.9, 20.4, 20.8, 21.1), (1.0, 1.35, 1.35, 2.75, 2.75, 1.9, 0.6))
    e.pon(dentro((18.5 - r) * u, (r - 21.1) * u, (h - alto) * u * 0.7), "oro")
    e.tinta(dentro(np.abs(r - 19.32) * u - 0.7, (1.0 - h) * u), "viejo")
    for k in range(20):  # el perlado de dentro
        p = en(18.95, -14.25 + k * 1.5, 1.4)
        e.pon(e.bola(p, 0.95), "oro")
    for k in range(-5, 6):  # las hojas, de fuera hacia dentro
        if abs(k) < 2:
            continue
        g = k * 2.6
        for d, w in ((-0.9, 1.0), (0, 1.3), (0.9, 1.0)):
            e.pon(e.tubo([en(20.9, g, 1.5), en(20.4, g + d * 0.8, 2.7), en(19.75, g + d, 2.75), en(19.35, g + d * 1.3, 2.1)], [w, w, w * 0.9, 0.4]), "oro")
    for k in range(-3, 4):  # la venera
        g = k * 0.95
        e.pon(e.hueso(en(20.9, g * 0.35, 2.5), en(19.4 + abs(k) * 0.12, g * 1.5, 3.0), 0.9, 1.35), "oro")
    e.pon(e.bola(en(20.95, 0, 2.6), 1.7), "oro")
    return e


MARCO = dict(viejo=dict(c=(150, 92, 36), brillo=0.4, metal=0.8))


def pincel(e, a, p, r, color, plano=False):
    """Con el mango en a y la punta en p."""
    a, p = A(*a), A(*p)
    d = (p - a) / np.linalg.norm(p - a)
    n = np.linalg.norm(p - a)
    e.pon(e.tubo([a, a + d * n * 0.2, a + d * n * 0.62, a + d * n * 0.74], [r * 0.35, r * 0.8, r * 0.95, r * 0.7]), color)
    e.pon(e.hueso(a + d * n * 0.72, a + d * n * 0.84, r * 0.8, r * 1.05), "acero")
    e.pon(e.tubo([a + d * n * 0.84, a + d * n * 0.92, p], [r * 1.05, r * 1.3, r * 0.25]), "cerda")


def tarro():
    """Un tarro de barro con los pinceles dentro. Treinta bloques."""
    e = Escultura(dado=0.75)
    x, y, z = xyz(e)
    r = np.hypot(x, z)
    perfil = np.interp(y, (0, 1, 4, 12, 17, 19, 21), (8.6, 9.6, 10.6, 11.4, 10.2, 10.6, 11.6))
    e.pon(dentro((r - perfil) * 0.9, y - 21), "barro")
    e.quita(dentro(r - perfil + 1.6, 3 - y))
    e.tinta(dentro(np.abs(y - 10 - 0.9 * np.sin(np.arctan2(z, x) * 9)) - 1.2, 9 - r), "esmalte")
    e.tinta(dentro(np.abs(y - 15.6) - 0.6, 8 - r), "esmalte")
    for k, (g, i, h, w, c) in enumerate(((0, 9, 46, 1.6, "rojo"), (55, 11, 42, 1.3, "azul"), (110, 8, 47, 1.9, "madera"), (170, 12, 40, 1.4, "oro_tela"), (230, 10, 45, 1.5, "verde"), (300, 12.6, 43, 1.7, "viga"))):
        c_, s_ = math.cos(math.radians(g)), math.sin(math.radians(g))
        pincel(e, (-c_ * 4, 3, -s_ * 4), (c_ * i, h, s_ * i), w * 1.25, c)
        e.tinta(dentro(e.bola((c_ * i, h - 1.5, s_ * i), 4.4), np.where(e.m == e.materiales.index("cerda"), -1.0, 1.0)), ("rojo", "azul", "oro_tela", "verde")[k % 4])
    return e


TARRO = dict(barro=liso((186, 98, 62), 0.12, dibujo=grano(35, 0.12)), esmalte=liso((236, 220, 180), 0.4), cerda=liso((214, 176, 120), dibujo=lambda x, y, z, g: 0.8 + 0.34 * (np.sin((x + z) * 4.2) > 0)), oro_tela=liso((232, 178, 52), 0.2))


def cuadro(x, y, cual):
    """Lo pintado en los cuadros, en coordenadas de -1 a 1."""
    x, y = np.clip(x, -1, 1), np.clip(y, -1, 1)
    n = np.sin(x * 9 + 3 * np.sin(y * 7)) * 0.5 + np.sin(y * 13 + 4 * np.sin(x * 5)) * 0.5
    c = np.zeros((len(x), 3))
    if cual == 0:  # un ocaso en el mar
        c[:] = np.stack((236 - 60 * y, 150 + 20 * y - 40 * np.abs(y), 90 + 70 * y), -1)
        c[np.hypot(x - 0.2, y - 0.12) < 0.3] = (255, 236, 160)
        mar = y < -0.1
        c[mar] = np.stack((40 + 60 * (n[mar] > 0.35), 86 + 60 * (n[mar] > 0.35), 128 + 30 * n[mar]), -1)
        c[mar & (np.abs(x - 0.2) < 0.18 + 0.1 * n) & (np.sin(y * 34) > 0)] = (255, 214, 130)
        c[(y > -0.12) & (y < 0.32 - np.abs(x + 0.5) * 1.6) & (x < -0.44)] = (244, 240, 226)
        c[(np.abs(y + 0.14) < 0.05) & (np.abs(x + 0.5) < 0.22)] = (92, 52, 40)
    elif cual == 1:  # un bodegón con limones y una botella
        c[:] = np.stack((92 + 30 * x, 70 + 18 * x, 62 + 10 * x), -1) + 8 * n[:, None]
        c[y < -0.35] = (226, 214, 188)
        c[(np.abs(x + 0.4) < np.where(y < 0.3, 0.22, 0.08)) & (y > -0.45) & (y < 0.72)] = (44, 92, 62)
        c[(np.abs(x + 0.47) < 0.03) & (y > -0.35) & (y < 0.2)] = (150, 200, 160)
        for a, b_, q in ((0.15, -0.4, 0.2), (0.5, -0.44, 0.22), (0.33, -0.2, 0.19)):
            d = np.hypot((x - a) / 1.25, y - b_)
            c[d < q] = (246, 206, 48)
            c[(d < q) & (x - a + y - b_ < -0.1)] = (206, 150, 30)
    else:  # un gato con gorguera, como los señores de antes
        c[:] = np.stack((74 + 26 * x, 42 + 12 * y, 44 + 8 * n), -1)
        c[(np.abs(x) < 0.5 - (y + 0.2) * 0.4) & (y < -0.25)] = (34, 32, 42)
        c[np.hypot(x / 0.62, (y + 0.24) / 0.17) < 1] = (242, 238, 226)
        c[(np.hypot(x / 0.62, (y + 0.24) / 0.17) < 1) & (np.sin(np.arctan2(y + 0.24, x) * 22) > 0.4)] = (196, 192, 186)
        cara = np.hypot(x / 0.4, (y - 0.16) / 0.36) < 1
        for q in (-1, 1):
            cara |= (np.abs(x * q - 0.25) < (0.72 - y) * 0.5) & (y > 0.3) & (y < 0.72)
        c[cara] = (222, 136, 58)
        c[cara & (np.sin(y * 24 + np.abs(x) * 9) > 0.55) & (np.abs(x) > 0.14)] = (168, 88, 36)
        c[np.hypot(x / 0.18, (y - 0.02) / 0.13) < 1] = (248, 226, 196)
        for q in (-1, 1):
            o = np.hypot((x - q * 0.17) / 0.1, (y - 0.24) / 0.09)
            c[o < 1] = (176, 214, 82)
            c[(o < 1) & (np.abs(x - q * 0.17) < 0.03)] = (20, 20, 24)
            c[(np.abs(y - 0.02 - (np.abs(x) - 0.2) * 0.2 * q) < 0.014) & (x * q > 0.1) & (x * q < 0.6)] = (250, 246, 236)
        c[(np.abs(x) < 0.06 - np.abs(y - 0.08)) ] = (214, 96, 104)
    return np.clip(c * (0.94 + 0.08 * n[:, None]), 0, 255)


def caballete():
    """Con el gato a medio secar. Treinta y tres bloques de alto."""
    e = Escultura(dado=0.5)
    x, y, z = xyz(e)
    for q in (-1, 1):
        e.pon(e.hueso((q * 15, 0, -6), (q * 3, 46, 5), 1.3), "madera")
    e.pon(e.hueso((0, 0, 20), (0, 44, 5.6), 1.2), "madera")
    e.pon(e.bloque((0, 12.4, -5), (17, 1.1, 2.6), 0.3), "madera")
    e.pon(e.bloque((0, 25, 2.6), (8, 1, 0.9)), "madera")
    g = giro(x=13.5)
    c = (0, 28.4, -1.2)
    q = e._local(c, g)
    e.pon(e.bloque(c, (13.6, 15, 1), 0.2, g), "oro")
    e.pon(e.bloque(c, (12.2, 13.6, 1.3), 0, g), "gato")
    e.pon(e.bloque((0, 43.6, 2), (2.6, 1.6, 2.4), 0.3, g), "viga")
    e.pon(e.disco((10, 14.2, -5.4), 1.9, 1.4, 0.2), "acero")
    for k in range(3):
        pincel(e, (4 + k * 1.4, 14, -5.6), (-9 + k * 2, 14.2, -5.4 - k * 0.3), 0.7, ("rojo", "azul", "viga")[k])
    return e


CABALLETE = dict(gato=dict(c=(255, 255, 255), dibujo=lambda x, y, z, g: cuadro(x / 12.2, (y - 28.4) / 13.2, 2)), cerda=TARRO["cerda"])


def paleta():
    """En el suelo, con los colores servidos y dos pinceles cruzados. Veinte bloques."""
    e = Escultura(((-24, 0, -18), (24, 9, 18)), 0.5)
    x, y, z = xyz(e)
    borde = np.minimum(e.bola((-4, 1.2, 1), (19, 40, 15)), e.bola((9, 1.2, -3), (14, 40, 12)))
    borde = np.maximum(borde, -(np.hypot((x - 17), (z - 9) / 0.8) - 7))
    e.pon(dentro(borde, np.abs(y - 1.4) - 1.2), "tablero")
    e.quita(np.hypot((x - 9) / 1.2, z - 3) - 2.8)
    for k, c in enumerate(((214, 40, 44), (244, 200, 44), (52, 128, 210), (74, 170, 84), (244, 240, 230), (232, 120, 36), (126, 60, 160))):
        g = math.radians(120 + k * 33)
        p = A(-3 + 13.4 * math.cos(g), 2.6, -1 - 10 * math.sin(g) * -1 - 1)
        e.pon(e.bola(p, (3.1, 1.7, 2.6)), f"c{k}")
        e.pon(e.bola(p + (0.7, 1.2, 0.3), (1.5, 1.2, 1.3)), f"c{k}", 0.8)
        e.pon(dentro(e.bola(p + (4 * math.cos(g * 3), -0.1, 3 * math.sin(g * 2)), (3, 0.5, 1.5))), f"c{k}")
    pincel(e, (21, 4, 14), (-10, 4.6, -3), 1.1, "rojo")
    pincel(e, (23, 3.8, 3), (-6, 5, 6), 1.0, "azul")
    return e


COLORES = {f"c{k}": dict(c=c, brillo=0.45, fino=10) for k, c in enumerate(((214, 40, 44), (244, 200, 44), (52, 128, 210), (74, 170, 84), (244, 240, 230), (232, 120, 36), (126, 60, 160)))}
PALETA = dict(**COLORES, cerda=TARRO["cerda"], tablero=liso((170, 108, 58), 0.3, dibujo=lambda x, y, z, g: 0.9 + 0.16 * np.sin(z * 1.4 + 2 * np.sin(x * 0.2)) * (np.sin(z * 3) > -0.2)))


def suelo(dibujo):
    e = Escultura(((-24, 0, -24), (24, 2, 24)), 0.5)
    e.pon(dentro(e.p[..., 1] - 1.4), "suelo")
    return e


def entarimado(x, y, z, g):
    """Tablas largas, juntas oscuras y salpicaduras de pintura."""
    m = np.random.default_rng(9)
    k = np.floor((z + 24) / 6).astype(int)
    corte = (x + 24 + m.random(9)[k] * 30) % 40
    f = (0.86 + 0.2 * m.random(9)[k]) * (0.96 + 0.05 * np.sin(z * 5 + 2 * np.sin(x * 0.22 + k)))
    f = np.where(((z + 24) % 6 < 0.6) | (corte < 0.6), 0.6, f)
    c = np.array((176, 128, 84)) * f[:, None]
    for q in range(16):
        a, b_, r = m.random() * 44 - 22, m.random() * 44 - 22, 0.4 + 1.9 * m.random() ** 2
        t = np.arctan2(z - b_, x - a)
        c[np.hypot(x - a, z - b_) < r * (1 + 0.25 * np.sin(t * 5 + q))] = list(COLORES.values())[q % 7]["c"]
    return np.clip(c, 0, 255)


def pared(relieve, *materiales):
    """Un paño de pared. relieve(x, y): cuánto sale cada punto y qué material es."""
    e = Escultura(((-24, 0, -8), (24, 48, 2)), 0.5)
    relieve(e, *xyz(e))
    return e


def rodapie(e, x, y, z, alto=8, material="blanco"):
    e.pon(dentro(y - alto, -1.6 - z), material)
    e.pon(dentro(np.abs(y - alto) - 0.7, -2.2 - z), material)
    e.pon(dentro(y - 1.6, -2.4 - z), material)


def moldura(e, x, y, z, material="blanco"):
    for h, s in ((47.4, 3), (46, 2.2), (44.6, 1.2)):
        e.pon(dentro(h - 0.8 - y, -s - z), material)


def pared_taller(e, x, y, z):
    e.pon(-z, "yeso_taller")
    rodapie(e, x, y, z)
    moldura(e, x, y, z)


def pared_cuadros(e, x, y, z):
    pared_taller(e, x, y, z)
    for cx, cy, w, h, m in ((-9.6, 27, 11.6, 9.4, "ocaso"), (13.4, 26, 7.6, 9.4, "bodegon")):
        q = np.maximum(np.abs(x - cx) - w, np.abs(y - cy) - h)
        e.pon(dentro(q, -2.2 - z), "oro")
        e.quita(dentro(q + 1.8, z + 1.2))
        e.tinta(dentro(q + 1.7), m)
        for k in (-1, 1):
            e.pon(e.hueso((cx + k * w * 0.4, cy + h, -0.8), (cx, cy + h + 5, -0.6), 0.35), "cuerda")
        e.pon(e.bola((cx, cy + h + 5, -0.8), 0.9), "hierro")


def pared_ventana(fondo, e, x, y, z):
    fondo(e, x, y, z)
    arriba = 30
    q = np.where(y < arriba, np.maximum(np.abs(x) - 13, 13 - y), np.hypot(x, y - arriba) - 13)
    e.pon(dentro(q - 2, -2 - z), "blanco")
    e.quita(dentro(q, -z - 9))
    e.pon(dentro(q - 0.4, -0.2 - z), "cielo")
    for k in (-6.5, 0, 6.5):
        e.pon(dentro(q, np.abs(x - k) - 0.6, -1.6 - z), "blanco")
    for k in (21.5, 30):
        e.pon(dentro(q, np.abs(y - k) - 0.6, -1.6 - z), "blanco")
    e.pon(dentro(np.abs(x) - 17, np.abs(y - 11.6) - 1.2, -4.6 - z), "blanco")
    for k, c in ((-9, "barro"), (8, "barro")):  # dos macetas
        e.pon(e.hueso((k, 13, -2.8), (k, 16.4, -2.8), 1.5, 2.2), c)
        m = np.random.default_rng(int(k + 20))
        for i in range(14):
            v = m.normal(size=3) * (2.2, 1.8, 0.9)
            e.pon(e.bola((k + v[0], 19.6 + v[1], -3 + v[2] * 0.6), 1.1 + m.random() * 0.4), "hoja" if i % 4 else "flor")


def cielo(x, y, z, g):
    n = np.sin(x * 0.22 + 2 * np.sin(y * 0.16)) + np.sin(y * 0.55 + x * 0.12) * 0.7
    c = np.stack((120 + 2.2 * (43 - y), 178 + 1.2 * (43 - y), np.full(len(x), 236)), -1)
    c[n > 0.95] = (250, 252, 255)
    return c


TALLER = dict(blanco=liso((196, 190, 178), 0.1), yeso_taller=liso((126, 152, 146), dibujo=grano(36, 0.05, 2)), cielo=dict(c=(150, 200, 240), luz=True, dibujo=cielo), barro=TARRO["barro"], hoja=liso((78, 142, 62), 0.1, dibujo=grano(12, 0.3)), flor=liso((226, 62, 74), 0.1),
    ocaso=dict(c=(255, 255, 255), dibujo=lambda x, y, z, g: cuadro((x + 9.6) / 9.8, (y - 27) / 7.6, 0)), bodegon=dict(c=(255, 255, 255), dibujo=lambda x, y, z, g: cuadro((x - 13.4) / 5.8, (y - 26) / 7.6, 1)))


# --- La cocina -----------------------------------------------------------------------------------------------------

def azulejo(x, y, z, g):
    """Blanco con una cenefa azul a mano; la junta la hace el relieve."""
    u, v = (x + 24) % 8 - 4, y % 8 - 4
    fila = np.floor(y / 8).astype(int)
    c = np.array((190, 194, 194)) * np.ones((len(x), 1)) * (0.96 + 0.05 * np.random.default_rng(2).random((6, 6))[np.floor((x + 24) / 8).astype(int) % 6, fila % 6])[:, None]
    r, a = np.hypot(u, v), np.arctan2(v, u)
    flor = (fila == 3) & ((r < 1.1) | ((r < 2.6 + 0.9 * np.cos(4 * a)) & (r > 1.6)))
    esquina = (fila == 3) & (np.abs(np.hypot(np.abs(u) - 4, np.abs(v) - 4) - 2) < 0.5)
    c[flor | esquina] = (40, 86, 164)
    c[(fila == 3) & (r < 1.1)] = (240, 186, 52)
    c[((fila == 2) | (fila == 4)) & (np.abs(v - np.where(fila == 2, 2.6, -2.6)) < 0.5)] = (40, 86, 164)
    return c


def pared_cocina(e, x, y, z):
    e.pon(-z, "junta")
    u, v = np.abs((x + 24) % 8 - 4), np.abs(y % 8 - 4)
    e.pon(dentro(np.maximum(u, v) - 3.75, -0.8 - z), "azulejo")
    e.pon(dentro(42 - y, -1.6 - z), "enfoscado")
    e.pon(dentro(np.abs(y - 41.4) - 1, -2.4 - z), "azulgoma")


def pared_estante(e, x, y, z):
    """Una balda con tarros de especias y, debajo, los cacharros colgados."""
    pared_cocina(e, x, y, z)
    e.pon(e.bloque((0, 27, -4.4), (22, 0.9, 3.4), 0.2), "madera")
    for q in (-18, 18):
        e.pon(e.hueso((q, 26.4, -6.6), (q, 21, -1), 0.8), "hierro")
    for k, c in enumerate(("pimenton", "oregano", "curcuma", "pimenton", "sal")):
        cx = -17 + k * 8.5
        e.pon(e.disco((cx, 31.4, -4.4), 3, 3.6, 0.6), c)
        e.tinta(dentro(np.abs(y - 31) - 1.5, np.abs(x - cx) - 2, z + 5.6, 27.8 - y), "papel")
        e.pon(e.disco((cx, 35.7, -4.4), 2.5, 0.9, 0.3), "corcho")
    e.pon(e.hueso((-21, 23.4, -2.4), (21, 23.4, -2.4), 0.5), "acero")
    for k in range(4):
        cx = -14 + k * 9.4
        e.pon(e.hueso((cx, 23.6, -2.8), (cx, 12, -2.6), 0.6), "acero" if k % 2 else "madera")
        if k == 0:
            e.pon(e.bola((cx, 8.6, -3), (3, 3.4, 1.8)), "acero")
            e.quita(e.bola((cx, 9, -5), (2.4, 2.8, 2)))
        elif k == 1:
            e.pon(e.disco((cx, 8.4, -2.6), 3.6, 0.5, 0.2, giro(x=90)), "acero")
            for i in range(7):
                t = i * math.tau / 6
                e.quita(np.hypot(x - cx - (i < 6) * 2 * math.cos(t), y - 8.4 - (i < 6) * 2 * math.sin(t)) - 0.55)
        elif k == 2:
            e.pon(e.bola((cx, 9, -2.8), (2.6, 3.8, 1.1)), "madera")
        else:
            e.pon(e.bloque((cx, 8.6, -2.6), (2.6, 3.6, 0.5), 0.3), "acero")
            for i in (-1.4, 0, 1.4):
                e.quita(dentro(np.abs(x - cx - i) - 0.35, np.abs(y - 8.4) - 2.4))


COCINA = dict(**{k: v for k, v in TALLER.items() if k in ("blanco", "cielo", "barro", "hoja", "flor")}, junta=liso((132, 134, 132)), azulejo=dict(c=(255, 255, 255), brillo=0.1, fino=20, dibujo=azulejo), enfoscado=liso((206, 190, 152), dibujo=grano(37, 0.05, 2)), azulgoma=liso((40, 86, 164), 0.2),
    pimenton=liso((186, 56, 34), 0.35), oregano=liso((96, 124, 62), 0.35), curcuma=liso((232, 168, 40), 0.35), sal=liso((238, 236, 230), 0.35), papel=liso((246, 238, 214)), corcho=liso((192, 146, 96), dibujo=grano(38, 0.3, 0.5)))


def granito(x, y, z, g):
    m = np.random.default_rng(12).random((97, 97))
    n = m[np.floor((x + 24) * 2).astype(int) % 97, np.floor((z + 24) * 2).astype(int) % 97]
    return np.where((n > 0.95)[:, None], (128, 128, 134), np.where((n < 0.1)[:, None], (74, 76, 84), np.array((92, 94, 102)) * (0.94 + 0.1 * n)[:, None]))


def sarten_borde():
    """El costado de la sartén. La base queda dos bloques por debajo del suelo."""
    s = 3.6
    e = Escultura(((-24, 0, -10), (24, 34, 10)), 0.5)
    u = 16 / s
    r, a, h = arco(e, 17.6, s)
    k = np.clip(h - 3, 0, 9)
    fuera = np.where(h < 3, 17.4 - 0.9 * np.clip(1.4 - h, 0, 2) ** 2, 17.4 + 0.52 * k)
    e.pon(dentro((r - fuera) * u, (16.3 + 0.52 * k - r) * u, (h - 6.7) * u), "acero")
    e.tinta(dentro((r - 17.02 - 0.52 * k) * u, (2 - h) * u), "teflon")
    e.pon(np.hypot((r - 18.95) * u, (h - 6.75) * u) - 2.5, "acero")
    for v in (0.9, 1.7):
        e.tinta(dentro(np.abs(h - v) * u - 0.5, (16.9 - r) * u), "sombra")
    return e


def fondo_sarten():
    """El suelo de la sartén: los círculos del antiadherente y el aceite."""
    e = Escultura(((-24, 0, -24), (24, 1, 24)), 0.25)
    x, y, z = xyz(e)
    e.pon(dentro(np.hypot(x, z) - 23.95, y - 0.5), "aceite")
    return e


#: Los charcos, en bloques desde el centro de la sartén: x, z, radio y lo estirado que está a lo ancho. Van por donde se pasa, entre la comida.
CHARCOS = ((-6.5, 0.3, 1.7, 1.9), (1.6, -5, 2.7, 1.2), (0.4, 5.6, 2.6, 1.3), (-6.5, 11.6, 2.4, 1.4), (6.6, 12.8, 1.8, 1.5), (-11, -10, 2.0, 1.1), (11.6, -10, 2.3, 1.0))


def charco(x, z):
    """Hay aceite donde pasa de 0. En esos bloques generar_juegos.py pone hielo debajo, para que resbale. x, z en píxeles del fondo."""
    n = np.full(np.shape(x), -9.0)
    for k, (cx, cz, r, ancho) in enumerate(CHARCOS):
        u, v = (x * 11 / 16 - cx) / ancho, z * 11 / 16 - cz
        a = np.arctan2(v, u)
        n = np.maximum(n, r * (1 + 0.13 * np.sin(3 * a + k * 2) + 0.09 * np.sin(5 * a + k)) - np.hypot(u, v))
    return n


def aceite(x, y, z, g):
    r = np.hypot(x, z)
    c = np.array((50, 50, 56)) * np.where(r % 1.5 < 0.5, 0.8, 1.06)[:, None]
    n = charco(x, z)
    # Transparente en la orilla y más denso hacia dentro; el canto brilla un poco, y arriba a la izquierda se refleja la lámpara.
    f = np.clip(n / 1.6, 0, 1)[:, None]
    c = np.where((n > 0)[:, None], c * (0.95 - 0.5 * f) + np.array((112, 68, 6)) * (0.5 + 0.5 * f), c)
    c[(n > 0) & (n < 0.17)] = (158, 112, 36)
    c[(n > 0.45) & (n < 0.66) & (np.sin(x * 0.3 + 0.6) + np.sin(z * 0.45 + 1) > 0.9)] = (255, 232, 170)
    m = np.random.default_rng(8)
    for k in range(26):
        a, q, w = m.random() * math.tau, 21 * math.sqrt(m.random()), 0.25 + 0.5 * m.random()
        d = np.hypot(x - q * math.cos(a), z - q * math.sin(a))
        c[d < w] = (140, 96, 30)
    return np.clip(c, 0, 255)


def mango():
    """El mango, con el remache y el ojo de colgarla, hacia x negativa. Veintinueve bloques."""
    e = Escultura(((-24, 0, -5), (24, 14, 5)), 0.5)
    x, y, z = xyz(e)
    cy = np.interp(x, (-24, -6, 10, 24), (8.6, 5.2, 3.4, 3.2))
    w = np.interp(x, (-23.6, -20, -10, 8, 10, 24), (2.6, 3.6, 2.7, 2.6, 1.9, 2.4))
    e.pon(dentro(np.hypot(z / w, (y - cy) / 2.1) * 2 - 2, x - 9, -23.6 - x), "baquelita")
    e.quita(np.hypot((x + 19.6) / 1.5, z) - 1.5)
    e.pon(dentro(np.abs(z) - w, np.abs(y - cy) - 1.0, 8 - x), "acero")
    e.pon(dentro(np.hypot(z / 2.9, (y - cy) / 2.5) * 2.4 - 2.4, np.abs(x - 9) - 1), "acero")
    for k in (2, -7):
        e.pon(e.disco((k, float(np.interp(k, (-24, -6, 10, 24), (8.6, 5.2, 3.4, 3.2))) + 1.9, 0), 0.9, 0.6, 0.2), "acero")
    return e


def quemador():
    """El fuego de gas, con su corona de llamas y la parrilla de hierro."""
    e = Escultura(((-24, 0, -24), (24, 12, 24)), 0.75)
    x, y, z = xyz(e)
    r, a = np.hypot(x, z), np.arctan2(z, x)
    e.pon(dentro(r - 17, y - 1.4), "acero")
    e.pon(dentro(r - 13.4 + np.clip(y - 2, 0, 9) * 0.3, y - 4.4), "hierro")
    e.pon(dentro(r - 9, y - 5.4), "oro")
    for k in range(36):
        g = k * math.tau / 36
        c, s = math.cos(g), math.sin(g)
        alto = 7.6 + 1.6 * math.sin(k * 2.3)
        e.pon(e.hueso((c * 13.4, 3.4, s * 13.4), (c * 15.2, 6, s * 15.2), 1.0, 0.9), "llama_azul")
        e.pon(e.hueso((c * 15.2, 6, s * 15.2), (c * 15.6, alto, s * 15.6), 0.8, 0.25), "llama")
    for k in range(4):
        g = math.radians(45 + 90 * k)
        c, s = math.cos(g), math.sin(g)
        e.pon(e.tubo([(c * 22, 0.6, s * 22), (c * 22, 8.4, s * 22), (c * 20, 10, s * 20), (c * 5, 10, s * 5)], [1.2, 1.2, 1.2, 1]), "hierro")
    e.pon(e.aro((0, 10, 0), 9, 0.8), "hierro")
    return e


def llamarada(fase):
    """La que sale de la sartén: lenguas que se retuercen alrededor de un corazón amarillo. Cuatro bloques y medio; con dos fases que se alternan, se mueve."""
    e = Escultura(((-15, 0, -15), (15, 48, 15)), 1)
    m = np.random.default_rng(30 + fase)
    for capa, n, radio, alto, gordo in (("fuego_rojo", 8, 9.0, 27, 2.3), ("fuego_naranja", 6, 5.6, 40, 2.5), ("fuego_amarillo", 3, 1.6, 34, 3.4)):
        for k in range(n):
            a, h, t = (k + fase * 0.5 + 0.4 * m.random()) * math.tau / n, alto * (0.55 + 0.45 * m.random()), 1.1 + 0.8 * m.random()
            puntos = [(radio * f * math.cos(a + t * v), h * v, radio * f * math.sin(a + t * v)) for v, f in ((0, 0.75), (0.2, 1.1), (0.45, 0.95), (0.75, 1.0), (1, 1.25))]
            e.pon(e.tubo(puntos, [gordo, gordo * 1.1, gordo * 0.85, gordo * 0.45, 0.4]), capa)
    for k in range(7):
        a, r, y = m.random() * math.tau, 5 + 7 * m.random(), 22 + 22 * m.random()
        e.pon(e.bola((r * math.cos(a), y, r * math.sin(a)), 0.9 + 0.6 * m.random()), "fuego_amarillo")
    return e


FUEGO = dict(fuego_rojo=dict(c=(226, 62, 18), luz=True), fuego_naranja=dict(c=(255, 138, 24), luz=True), fuego_amarillo=dict(c=(255, 226, 96), luz=True))

CAZUELA = dict(teflon=liso((50, 50, 56), 0.05), sombra=dict(c=(96, 100, 110), metal=0.6), aceite=dict(c=(255, 255, 255), brillo=0.0, hueco=0, dibujo=aceite), baquelita=liso((40, 38, 42), 0.4, fino=12), llama_azul=dict(c=(74, 150, 255), luz=True), llama=dict(c=(150, 214, 255), luz=True))


def huevo():
    """Once bloques de puntilla, y la yema en el centro."""
    e = Escultura(((-24, 0, -24), (24, 18, 24)), 0.75)
    x, y, z = xyz(e)
    u = 16 / 3.8
    r, a = np.hypot(x, z), np.arctan2(z, x)
    borde = (4.55 + 0.6 * np.sin(3 * a + 0.3) + 0.36 * np.sin(5 * a)) * u + 0.5 * np.sin(a * 31) + 0.4 * np.sin(a * 47 + 1)
    burbuja = 0.5 * np.sin(x * 0.7 + 1) * np.sin(z * 0.8) + 0.35 * np.sin(x * 1.3 + z)
    alto = 3.9 * np.clip((borde - r) / 6, 0, 1) ** 0.45 + burbuja * np.clip((borde - r) / 6, 0, 1)
    e.pon(dentro((r - borde) * 0.8, (y - alto) * 0.7), "clara")
    e.tinta(dentro(borde - 1.6 - 0.8 * np.sin(a * 13) - r), "puntilla")
    e.pon(dentro(e.bola((0.6, 5.2, -0.4), (10, 9.6, 10)), 2 - y), "yema", 0.8)
    e.pon(e.bola((-3.6, 12.6, -4.6), (2.6, 1.2, 1.8), giro(x=-24, z=20)), "reflejo", 0.4)
    return e


HUEVO = dict(clara=dict(c=(212, 210, 202), brillo=0.15, fino=12, dibujo=grano(40, 0.05, 1.5)), puntilla=dict(c=(206, 138, 58), brillo=0.2, dibujo=grano(41, 0.4)), yema=dict(c=(255, 178, 22), brillo=0.55, fino=16), reflejo=dict(c=(255, 236, 170), luz=True))


def corte_chorizo(u, v):
    """El corte: magro, tocino y pimentón. u y v de -1 a 1."""
    m = np.random.default_rng(17)
    c = np.array((176, 44, 30)) * np.ones((len(u), 1)) * (0.92 + 0.14 * (np.sin(u * 21 + 3 * np.sin(v * 17)) > 0))[:, None]
    for k in range(26):
        a, q = m.random() * math.tau, 0.82 * math.sqrt(m.random())
        w, t = 0.05 + 0.09 * m.random(), m.random() * 3
        du, dv = u - q * math.cos(a), v - q * math.sin(a)
        c[np.hypot(du * math.cos(t) + dv * math.sin(t), (dv * math.cos(t) - du * math.sin(t)) * 1.8) < w] = (240, 196, 160)
    c[np.hypot(u, v) > 0.92] = (112, 24, 20)
    return c


def chorizo(de_canto):
    """Una rodaja, tumbada o de pie."""
    e = Escultura(((-24, 0, -24), (24, 15, 24)) if not de_canto else ((-24, 0, -8), (24, 48, 8)), 0.75)
    x, y, z = xyz(e)
    if de_canto:
        r, h, a = np.hypot(x, y - 21.4), z, np.arctan2(y - 21.4, x)
        medio = 5.6
    else:
        r, h, a = np.hypot(x, z), y - 7.2, np.arctan2(z, x)
        medio = 7
    R = 21.4 + 0.5 * np.sin(a * 3) + 0.4 * np.sin(a * 7 + 1)
    w = np.stack((r - R + 2.4, np.abs(h) - medio + 2.4 + 0.8 * np.clip(1 - r / 18, 0, 1)), -1)
    e.pon(np.linalg.norm(np.maximum(w, 0), axis=-1) + np.minimum(w.max(-1), 0) - 2.4 + 0.3 * np.sin(a * 23) * (r > 18), "corte" if not de_canto else "corte_v")
    e.tinta(dentro(20.6 - r), "tripa")
    return e


CHORIZO = dict(corte=dict(c=(255, 255, 255), brillo=0.25, fino=10, dibujo=lambda x, y, z, g: corte_chorizo(x / 22, z / 22)), corte_v=dict(c=(255, 255, 255), brillo=0.25, fino=10, dibujo=lambda x, y, z, g: corte_chorizo(x / 22, (y - 21.4) / 22)), tripa=dict(c=(134, 30, 24), brillo=0.4, fino=10, dibujo=grano(42, 0.16)))


def patatas():
    """Un montón de fritas. Diez bloques de largo."""
    e = Escultura(((-24, 0, -13.5), (24, 24, 13.5)), 0.75)
    m = np.random.default_rng(6)
    palos = [((-3, 2.5, 6), 0, 0), ((2, 2.5, 0), 6, 0), ((-4, 2.5, -6), -5, 0), ((-1, 7.4, 3), 24, 0), ((1, 7.4, -4), -20, 2), ((0, 12.2, 0), 8, -6), ((6, 14, 1), 62, 24), ((-9, 11.6, 0), -58, 12)]
    for k, (c, g, i) in enumerate(palos):
        largo = 17 + 3 * m.random() if k < 5 else 13
        w = giro(y=g, z=i, x=m.random() * 10 - 5)
        e.pon(e.bloque(c, (largo, 2.5, 2.5), 0.8, w), "frita")
        q = e._local(c, w)
        e.tinta(dentro(largo - 1.8 - np.abs(q[..., 0]), np.abs(q[..., 1]) - 3, np.abs(q[..., 2]) - 3), "tostada")
    for k in range(16):
        e.pon(e.bola((m.random() * 34 - 17, 15 - abs(m.random() * 6), m.random() * 10 - 5), 0.55), "sal_")
    return e


PATATAS = dict(frita=dict(c=(248, 202, 82), brillo=0.15, dibujo=grano(43, 0.16)), tostada=dict(c=(206, 134, 44), brillo=0.12, dibujo=grano(44, 0.2)), sal_=liso((255, 255, 250), 0.4))


def pimiento():
    """De Padrón, arrugado y con su rabo. Siete bloques."""
    e = Escultura(((-24, 0, -13.5), (24, 24, 13.5)), 0.75)
    x, y, z = xyz(e)
    cz = 3.4 * np.sin(x * 0.09)
    cy = 9.6 + 1.2 * np.sin(x * 0.12 + 1)
    radio = np.interp(x, (-22, -19, -8, 6, 13, 16), (0.4, 3.4, 7.6, 9, 7.6, 3.4))
    a = np.arctan2(y - cy, z - cz)
    e.pon(dentro((np.hypot(y - cy, z - cz) - radio * (1 + 0.09 * np.cos(a * 5 + x * 0.1)) + 0.4 * np.sin(x * 0.9 + 2 * np.sin(a * 2))) * 0.7, x - 15.6, -22 - x), "pimiento")
    n = np.sin(x * 0.5 + 2 * np.sin(a)) + np.sin(a * 3 + x * 0.24)
    e.tinta(dentro(1.25 - n), "asado")
    e.pon(e.disco((15.4, 9.8, 3.2), 5, 1, 0.5, giro(z=80)), "rabo")
    e.pon(e.tubo([(15.6, 9.9, 3.2), (19, 11, 3), (22, 14.6, 1.4)], [1.9, 1.5, 1.7]), "rabo", 0.8)
    return e


PIMIENTO = dict(pimiento=dict(c=(70, 132, 42), brillo=0.45, fino=10, dibujo=grano(45, 0.14)), asado=dict(c=(140, 110, 50), brillo=0.3, dibujo=grano(46, 0.3)), rabo=dict(c=(126, 156, 74), brillo=0.1))


def aceitera():
    """La aceitera de lata, la botella de cristal y una cabeza de ajos. Veintiséis bloques."""
    e = Escultura(dado=0.75)
    x, y, z = xyz(e)
    r = np.hypot(x + 9, z - 4)
    perfil = np.interp(y, (0, 1, 20, 27, 32, 40, 41, 44), (9, 10, 10, 6, 2.8, 2.6, 3.4, 3.4))
    e.pon(dentro((r - perfil) * 0.8, y - 44), "vidrio")
    e.tinta(dentro(y - 24, r - 12), "aceite_")
    e.pon(dentro(r - 10.4, np.abs(y - 11) - 5.6), "papel")
    e.tinta(dentro(r - 11, np.abs(y - 11) - 4.4, np.abs(x + 9) - 5, z), "oregano")
    e.tinta(dentro(np.hypot(x + 9, (y - 11) * 1.4) - 2.8, z), "curcuma")
    e.pon(e.disco((-9, 45.6, 4), 2.7, 2.2, 0.4), "corcho")
    # Los ajos.
    for k in range(9):
        t = k * math.tau / 9
        e.pon(e.bola((12 + 3.6 * math.cos(t), 6, -4 + 3.6 * math.sin(t)), (4, 6, 4)), "ajo", 0.3)
    e.pon(e.tubo([(12, 9, -4), (12, 13, -4), (13, 17, -3.4)], [3.4, 1.6, 1.0]), "ajo", 2)
    e.pon(e.bola((2.6, 2.4, -13), (4.4, 2.4, 2.4), giro(y=30)), "ajo")
    e.pon(e.bola((18, 2.6, -14), (2.4, 2.6, 4)), "piel")
    # Y un salero.
    e.pon(e.hueso((14, 0, 12), (14, 11, 12), 5.6, 4.4), "vidrio2")
    e.tinta(dentro(y - 8, 8 - x, 6 - z), "sal")
    e.pon(dentro(e.bola((14, 14, 12), (4.8, 5, 4.8)), 13.6 - y), "acero")
    for k in range(5):
        t = k * math.tau / 5
        e.tinta(e.bola((14 + 2 * math.cos(t), 18.4, 12 + 2 * math.sin(t)), 0.7), "sombra")
    return e


def tabla_cortar():
    """La tabla con el chorizo a medio cortar, los tomates y el cuchillo. Veinticuatro bloques."""
    e = Escultura(((-24, 0, -17), (24, 18, 17)), 0.5)
    x, y, z = xyz(e)
    e.pon(e.bloque((2, 1.4, 0), (21, 1.4, 14), 1.2), "tablero")
    e.pon(e.bloque((-21, 1.4, 0), (3, 1.4, 4), 1.2), "tablero", 1)
    e.quita(np.hypot(x + 21.4, z) - 1.4)
    r = np.hypot(y - 6.6, z - 6 + 0.02 * (x - 8) ** 2)
    e.pon(dentro(r - 4 * np.clip((22 - x) / 4, 0, 1) ** 0.4, 2 - x), "tripa")
    e.tinta(dentro(2.6 - x, x - 1, r - 3.7), "magro")
    for k in range(4):
        e.pon(e.disco((-1.6 - k * 3.4, 5 - k * 0.5, 5 - k * 0.4), 3.9, 0.9, 0.3, giro(z=74 - k * 16)), "magro")
        e.tinta(dentro(np.abs(np.hypot(y - 5 + k * 0.5, z - 5 + k * 0.4) - 3.9) - 0.4, np.abs(x + 1.6 + k * 3.4) - 2, 2.6 - y), "tripa")
    for cx, cz, q in ((13, -7.4, 5), (4.4, -9, 4.2)):
        e.pon(e.bola((cx, 2.4 + q * 0.86, cz), (q, q * 0.88, q)), "tomate")
        for k in range(5):
            t = k * math.tau / 5
            e.pon(e.hueso((cx, 2.6 + q * 1.72, cz), (cx + 2.4 * math.cos(t), 2.5 + q * 1.62, cz + 2.4 * math.sin(t)), 0.6, 0.3), "rabo")
    e.pon(e.bloque((-8, 3.6, -7), (9, 0.4, 2.2), 0.1, giro(y=-14)), "acero")
    e.pon(e.hueso((1, 4.0, -4.6), (8, 4.4, -2.8), 1.2), "viga")
    return e


DESPENSA = dict(vidrio=dict(c=(150, 190, 150), brillo=0.7, fino=12), vidrio2=dict(c=(206, 222, 226), brillo=0.6, fino=12), aceite_=dict(c=(214, 176, 40), brillo=0.7, fino=12), papel=COCINA["papel"], oregano=COCINA["oregano"], curcuma=COCINA["curcuma"], corcho=COCINA["corcho"], sal=COCINA["sal"],
    ajo=dict(c=(214, 202, 190), brillo=0.15, dibujo=lambda x, y, z, g: 0.92 + 0.12 * (np.sin(np.arctan2(z + 4, x - 12) * 27) > 0)), piel=liso((196, 150, 176), 0.2), sombra=liso((60, 60, 66)), tablero=PALETA["tablero"], tripa=CHORIZO["tripa"], magro=liso((184, 52, 36), 0.2, dibujo=grano(47, 0.5, 0.8)), tomate=dict(c=(212, 40, 30), brillo=0.55, fino=14), rabo=PIMIENTO["rabo"])


# --- La bodega -------------------------------------------------------------------------------------------------------

#: La cabeza mide lo mismo que la pista: un elipsoide de 19 bloques de ancho y 14 de alto, con el centro a 30. Va en cuatro cuartos.
CUARTO = 7.5


def fraile(lado, detras):
    """Un cuarto de la cabeza del fraile, en su sitio respecto al centro de la pista. La cara mira al norte."""
    e = Escultura(dado=0.75)
    u = 16 / CUARTO
    ox, oy, oz = lado * 11.25, 22, -11.25 + 22.5 * detras
    P = lambda x, y, z: ((x - ox) * u, (y - oy) * u, (z - oz) * u)
    x, y, z = xyz(e)
    X, Y, Z = x / u + ox, y / u + oy, z / u + oz
    superq = lambda c, r, p: ((np.abs((X - c[0]) / r[0]) ** p + np.abs((Y - c[1]) / r[1]) ** p + np.abs((Z - c[2]) / r[2]) ** p) ** (1 / p) - 1) * min(r) * u * 0.9
    # La coronilla es de bloques, porque se hiela: aquí queda un poco por debajo.
    e.pon(superq((0, 30, 0), (18.3, 13.2, 18.3), 2.5), "piel")
    e.pon(superq((0, 24, -2.5), (15.5, 13, 17.4), 2.2), "piel", 4)
    if not detras:
        for q in (-1, 1):
            e.pon(e.bola(P(q * 9.6, 24.2, -16.6), (4.8 * u, 3.8 * u, 3.6 * u)), "colorete", 4)
            # Los ojos, a medio cerrar, con sus bolsas.
            e.pon(e.bola(P(q * 6.6, 30.4, -17.2), (3.5 * u, 3.1 * u, 2.6 * u)), "ojo")
            e.tinta(e.bola(P(q * 6.0, 29.7, -20), (1.35 * u, 1.5 * u, 1.6 * u)), "iris")
            e.tinta(e.bola(P(q * 6.0, 29.7, -20.2), (0.7 * u, 0.8 * u, 1.6 * u)), "pupila")
            e.tinta(e.bola(P(q * 6.0 + 0.7, 30.5, -20.3), 0.42 * u), "brillo")
            e.pon(dentro(e.bola(P(q * 6.6, 30.5, -17.1), (4.1 * u, 3.6 * u, 3.2 * u)), (31.0 + 0.12 * (X * q - 6.6) - Y) * u), "piel")
            e.pon(e.tubo([P(q * 3.4, 27.8, -18.6), P(q * 6.6, 26.9, -19), P(q * 9.8, 28, -17.2)], [0.7 * u, 1.0 * u, 0.6 * u]), "piel", 2)
            # Cejas de dos dedos.
            for k in range(7):
                t = k / 6
                a = A(q * (2.6 + 8.6 * t), 34.2 + 1.7 * math.sin(t * 2.8) - 0.6 * t, -18.2 + 3.0 * t * t)
                e.pon(e.hueso(P(*a), P(*(a + (q * 1.5, 0.9 - t, -1.4))), 1.15 * u, 0.45 * u), "pelo", 0.6)
        # La nariz, de los que saben de vinos.
        e.pon(e.tubo([P(0, 31, -17.6), P(0, 28, -19.6), P(0, 25.6, -21)], [1.4 * u, 1.9 * u, 2.6 * u]), "piel", 3)
        e.pon(e.bola(P(0, 25.2, -20.4), (3.3 * u, 2.7 * u, 2.0 * u)), "colorete", 2)
        for q in (-1, 1):
            e.pon(e.bola(P(q * 2.9, 24.8, -19.2), (1.7 * u, 1.6 * u, 1.9 * u)), "colorete", 2)
        # Barba y bigote, en mechones.
        m = np.random.default_rng(23)
        for fila in range(3):
            for k in range(-9, 10):
                g = math.radians(k * 8.6 + fila * 4)
                rr = 16.2 + 0.6 * fila
                a = A(rr * math.sin(g), 23.6 - fila * 1.2 + 4.4 * (abs(k) / 9) ** 2, -2 - rr * math.cos(g))
                b_ = a * (1.05, 1, 1.07) + (m.random() * 1.6 - 0.8, -4.4 - 2 * m.random(), 0)
                e.pon(e.hueso(P(*a), P(*b_), 1.7 * u, 0.5 * u), "pelo", 0.5)
        for q in (-1, 1):
            for d in range(3):
                e.pon(e.tubo([P(q * 0.6, 23.4 - d * 0.5, -20.2), P(q * 4.4, 23 - d * 0.7, -20.6), P(q * 8.4, 21.8 - d * 0.6, -19), P(q * 11.4, 23.4 - d * 0.7, -17)], [0.9 * u, 1.35 * u, 1.0 * u, 0.35 * u]), "pelo2", 0.4)
        e.quita(e.bola(P(0, 20.4, -20), (3.4 * u, 1.3 * u, 2.4 * u)))
        e.tinta(e.bola(P(0, 20.4, -19), (3.8 * u, 1.6 * u, 3.2 * u)), "boca")
        e.pon(e.bola(P(0, 19.6, -18.6), (2.6 * u, 0.9 * u, 1.6 * u)), "colorete")
    # Las orejas.
    e.pon(e.bola(P(lado * 19.2, 28, 0.4), (2.0 * u, 4.2 * u, 3.0 * u)), "piel", 1)
    e.quita(e.bola(P(lado * 21.4, 28.4, -0.6), (1.5 * u, 2.8 * u, 1.8 * u)), 0.8)
    e.pon(e.bola(P(lado * 19.8, 25, 0.2), (1.3 * u, 1.4 * u, 1.5 * u)), "colorete", 1)
    # El cerquillo: tres vueltas de mechones que caen desde la coronilla.
    m = np.random.default_rng(29)
    alto = lambda r: 30 + 14 * max(0, 1 - (r / 19) ** 2.5) ** 0.4
    for fila, (r0, r1, cae, n, w) in enumerate(((17.8, 19.4, 9.5, 56, 1.15), (17.0, 19.8, 6.2, 52, 1.2), (15.9, 19.6, 3.2, 50, 1.15))):
        for k in range(n):
            g = (k + 0.5 * (fila % 2) + 0.3 * m.random()) * math.tau / n
            c, s_ = math.cos(g), math.sin(g)
            v = m.random()
            if c * lado < -0.12 or (s_ < -0.12 if detras else s_ > 0.12):
                continue
            frente = s_ < -0.35
            baja = cae * (0.42 if frente else 1) + 1.4 * v
            tuerce = 0.09 * (v - 0.5)
            pts = [P(r0 * c, alto(r0) - 0.5, r0 * s_), P((r0 + 1.2) * c, alto(min(18.4, r0 + 1.2)) - 0.1, (r0 + 1.2) * s_), P(r1 * math.cos(g + tuerce), alto(18.3) - baja * 0.45, r1 * math.sin(g + tuerce)), P((r1 + 0.2) * math.cos(g + tuerce * 2), alto(18.3) - baja, (r1 + 0.2) * math.sin(g + tuerce * 2))]
            e.pon(e.tubo(pts, [0.75 * u, w * u, w * u, 0.45 * u]), "pelo" if (k + fila) % 3 else "pelo2", 0.4)
    # Lo de encima de la pista no se dibuja.
    e.quita(dentro(np.hypot(X, Z) * u - 15.4 * u, (alto(15.4) - 0.9 - Y) * u, np.where(e.m == e.materiales.index("piel"), 1.0, -9.0)))
    return e


FRAILE = dict(piel=dict(c=(214, 178, 158), brillo=0.12, dibujo=grano(48, 0.05, 2)), colorete=dict(c=(216, 112, 100), brillo=0.2, dibujo=grano(49, 0.08, 2)), ojo=liso((248, 244, 236), 0.3), iris=liso((92, 138, 92), 0.3), pupila=liso((18, 18, 22), 0.3), brillo=dict(c=(255, 255, 255), luz=True), boca=liso((92, 24, 30), 0.1),
    pelo=dict(c=(126, 74, 38), brillo=0.14, dibujo=lambda x, y, z, g: 0.82 + 0.3 * (np.sin(x * 1.5 + z * 1.5 + 2 * np.sin(y * 0.4)) > 0)), pelo2=dict(c=(156, 98, 52), brillo=0.16, dibujo=lambda x, y, z, g: 0.84 + 0.28 * (np.sin(x * 1.5 - z * 1.5 + 2 * np.sin(y * 0.4)) > 0)))


def tirita():
    """Dos tiritas en cruz, donde ya se ha caído alguien. Siete bloques."""
    e = Escultura(((-24, 0, -24), (24, 1, 24)), 0.5)
    x, y, z = xyz(e)
    for q in (-1, 1):
        u, v = (x + q * z) * 0.7071, (x - q * z) * 0.7071
        t = dentro(np.hypot(np.maximum(np.abs(u) - 17, 0), v) - 6, y - 0.5)
        e.pon(t, "tirita")
        e.tinta(dentro(np.abs(u) - 5.4, np.abs(v) - 5.4, y - 0.5), "gasa")
        e.tinta(dentro(t, np.hypot((u + 24) % 3 - 1.5, (v + 24) % 3 - 1.5) - 0.55, 7.4 - np.abs(u)), "gasa")
    return e


def cuba():
    """La cuba donde se está bañando: duelas, flejes y el vino por dentro."""
    s = 5
    e = Escultura(((-24, 0, -12), (24, 48, 12)), 0.75)
    u = 16 / s
    r, a, h = arco(e, 24.4, s)
    k = (h - 7.5) / 7.5
    panza = 25.4 - 1.2 * k * k
    duela = np.abs((a + 15) % 3.75 - 1.875) * math.pi / 180 * r * u
    e.pon(dentro((r - panza) * u + 0.6 * (duela > 2.6), (panza - 1.5 - r) * u, (h - 14.8) * u), "duela_")
    for v in (1.6, 4, 11, 13.4):
        kk = (v - 7.5) / 7.5
        e.pon(dentro(np.abs((r - 25.4 + 1.2 * kk * kk) * u) - 1.1, np.abs(h - v) * u - 1.7), "hierro")
    for v in (1.6, 4, 11, 13.4):
        kk = (v - 7.5) / 7.5
        for g in (-11, -3.7, 3.7, 11):
            e.pon(e.bola(en_arco(24.4, s, 25.5 - 1.2 * kk * kk, g, v), 0.9), "acero")
    return e


def vino():
    """La superficie del vino, con sus ondas y su espuma. Se ven solo los bordes, entre la barba y la cuba."""
    e = Escultura(((-24, 0, -24), (24, 2, 24)), 0.5)
    x, y, z = xyz(e)
    r = np.hypot(x, z)
    e.pon(dentro(r - 23, y - 1 - 0.5 * (np.sin(r * 1.3) > 0.2)), "vino")
    return e


def bodega_baja(e, x, y, z):
    """Un arco de ladrillo con un tonel acostado y su grifo."""
    e.pon(-z, "sillares")
    e.pon(dentro(y - 3, -1.6 - z), "sillares")
    q = np.where(y < 22, np.abs(x) - 18, np.hypot(x, y - 22) - 18)
    e.pon(dentro(np.abs(q - 1.4) - 2, -1.8 - z), "ladrillo")
    e.pon(dentro(q + 0.4, -0.3 - z), "fondo")
    d = np.hypot(x, y - 20.6)
    e.pon(dentro(d - 16.4 - 0.06 * (z + 4), -6.4 - z), "duela_")
    e.quita(dentro(d - 14.4, z + 5.2))
    e.tinta(dentro(d - 14.6, -5.6 - z), "tapa")
    for v in (-5.6, -2.4):
        e.pon(dentro(np.abs(d - 16.6) - 0.8, np.abs(z - v) - 0.7), "hierro")
    e.pon(e.bloque((0, 20.6, -5.4), (13.8, 1.6, 0.7)), "viga")
    e.pon(e.hueso((0, 11, -5), (0, 11, -7.6), 0.9), "oro")
    e.pon(e.hueso((0, 11, -7.2), (0, 8.8, -7.4), 0.7), "oro")
    e.pon(e.hueso((-1.6, 12.6, -6.8), (1.6, 12.6, -6.8), 0.6), "oro")
    for v in (-1, 1):
        e.pon(e.bloque((v * 13, 2.6, -4), (4, 2.6, 3.6), 0.4), "viga")
    n = np.abs(np.hypot(x * 0.9, y - 26) - 3.4) - 0.5
    e.tinta(dentro(np.minimum(n, dentro(np.abs(x) - 0.6, np.abs(y - 26) - 5)), -5 - z, 22.4 - y), "quemado")


def bodega_alta(e, x, y, z):
    """Encima, un ventanuco con reja, una ménsula y los faroles."""
    e.pon(-z, "sillares")
    q = np.where(y < 24, np.maximum(np.abs(x) - 6.6, 12 - y), np.hypot(x, y - 24) - 6.6)
    e.pon(dentro(np.abs(q - 1.1) - 1.1, -1.4 - z), "ladrillo")
    e.pon(dentro(q, -0.3 - z), "ocaso")
    for k in (-3.3, 0, 3.3):
        e.pon(dentro(q, np.abs(x - k) - 0.5, np.abs(z + 1) - 0.6), "hierro")
    for k in (17, 23):
        e.pon(dentro(q, np.abs(y - k) - 0.5, np.abs(z + 1) - 0.6), "hierro")
    e.pon(dentro(np.abs(y - 44) - 2, -5 - z), "viga")
    for v in (-1, 1):
        e.pon(e.hueso((v * 17, 42, -4.4), (v * 17, 32, -0.4), 1.5), "viga")
        e.pon(e.bloque((v * 17, 31, -1), (2.2, 1.4, 1.6), 0.3), "sillares")
        e.pon(e.hueso((v * 17, 25.4, -0.4), (v * 17, 26, -4), 0.55), "hierro")
        e.pon(e.bloque((v * 17, 21.8, -4.4), (1.6, 2.4, 1.6), 0.2), "farol")
        for a in (-1, 1):
            for b_ in (-1, 1):
                e.pon(e.hueso((v * 17 + a * 1.7, 19.4, -4.4 + b_ * 1.7), (v * 17 + a * 1.7, 24.2, -4.4 + b_ * 1.7), 0.35), "hierro")
        e.pon(e.hueso((v * 17, 24.4, -4.4), (v * 17, 26.4, -4.4), 2.3, 0.5), "hierro")
        e.pon(e.bloque((v * 17, 19, -4.4), (2.1, 0.5, 2.1)), "hierro")


def sillares(x, y, z, g):
    m = np.random.default_rng(14).random((16, 16))
    f = np.floor(y / 6).astype(int)
    v = (x + 24) / 12 + 0.5 * (f % 2)
    k = np.floor(v).astype(int) % 4
    t = np.random.default_rng(15).random((97, 97))[np.floor((x + 24) * 2).astype(int) % 97, np.floor(y * 2).astype(int) % 97]
    return (0.8 + 0.3 * m[f % 16, k]) * (0.93 + 0.12 * t) * np.where((y % 6 < 0.55) | ((v % 1) * 12 < 0.55), 0.6, 1)


def ladrillos(x, y, z, g):
    r, a = np.hypot(x, y - 22), np.arctan2(y - 22, x)
    v = np.where(y < 22, y / 2, a * 11)
    return (0.84 + 0.3 * np.random.default_rng(16).random(64)[np.floor(v).astype(int) % 64]) * np.where(v % 1 < 0.22, 0.6, 1)


def losas(x, y, z, g):
    m = np.random.default_rng(18).random((8, 8))
    i, j = np.floor((x + 24) / 8).astype(int), np.floor((z + 24) / 8).astype(int)
    t = np.random.default_rng(15).random((97, 97))[np.floor((x + 24) * 2).astype(int) % 97, np.floor((z + 24) * 2).astype(int) % 97]
    return (0.82 + 0.28 * m[i, j]) * (0.94 + 0.1 * t) * np.where(((x + 24) % 8 < 0.55) | ((z + 24) % 8 < 0.55), 0.58, 1)


def atardecer(x, y, z, g):
    return np.stack((np.full(len(x), 255.0), 232 - 3.4 * (y - 12), 170 - 5 * (y - 12)), -1)


def tablas_tonel(x, y, z, g):
    k = np.floor((x + 24) / 4).astype(int)
    return (0.86 + 0.24 * np.random.default_rng(19).random(16)[k % 16]) * np.where((x + 24) % 4 < 0.5, 0.6, 1)


BODEGA = dict(sillares=liso((176, 162, 138), dibujo=sillares), ladrillo=liso((172, 92, 66), dibujo=ladrillos), fondo=liso((52, 42, 40)), duela_=liso((150, 98, 54), 0.1, dibujo=grano(50, 0.16, 1.5)), tapa=liso((168, 114, 66), 0.08, dibujo=tablas_tonel), quemado=liso((70, 40, 26)), ocaso=dict(c=(255, 210, 130), luz=True, dibujo=atardecer), farol=dict(c=(255, 214, 120), luz=True),
    vino=dict(c=(124, 18, 44), brillo=0.3, fino=8, hueco=0.3, dibujo=lambda x, y, z, g: 0.84 + 0.3 * (np.sin(np.hypot(x, z) * 1.3 + 0.8 * np.sin(np.arctan2(z, x) * 7)) > 0.5)))


def merienda():
    """Una jarra, un porrón, el queso y una vela encima de un barril. Veintiocho bloques."""
    e = Escultura(dado=0.75)
    x, y, z = xyz(e)
    b.barril(e, (0, 0, 0), 15, 20)
    r = np.hypot(x + 7, z - 3)
    perfil = np.interp(y, (19, 20, 26, 33, 36, 39), (4.4, 5, 6.4, 4.2, 3.6, 4.4))
    e.pon(dentro((r - perfil) * 0.85, 19 - y, y - 39), "barro")
    e.quita(dentro(r - perfil + 1.2, 30 - y))
    e.pon(e.tubo([(-12.6, 27, 3), (-17, 29, 3), (-16.4, 35, 3), (-10.6, 36.4, 3)], [0.9, 1, 1, 0.9]), "barro", 0.5)
    e.tinta(dentro(np.abs(y - 29) - 1, 3 - r), "esmalte")
    # El queso, con su cuña fuera.
    q = np.hypot(x - 5, z + 5)
    a = np.degrees(np.arctan2(z + 5, x - 5))
    e.pon(dentro(q - 6.6, 19 - y, y - 25), "corteza_")
    e.quita(dentro(np.abs(a + 100) - 24, 19.9 - y))
    e.tinta(dentro(q - 6, y - 24.6, np.where(np.abs(np.abs(a + 100) - 27) < 6, -1.0, 1.0)), "queso")
    e.pon(e.tubo([(8, 20, 7), (8, 28, 7)], [1.6, 1.5]), "crema")
    e.pon(e.disco((8, 20.2, 7), 3.4, 0.6, 0.2), "oro")
    e.pon(e.bola((8, 30.8, 7), (0.8, 1.7, 0.8)), "farol")
    for k in range(5):
        t = k * math.tau / 5
        e.pon(e.hueso((8 + 1.5 * math.cos(t), 27.6, 7 + 1.5 * math.sin(t)), (8 + 1.7 * math.cos(t), 27 - k % 3 * 1.7, 7 + 1.7 * math.sin(t)), 0.5), "crema")
    return e


MERIENDA = dict(barro=TARRO["barro"], esmalte=TARRO["esmalte"], corteza_=liso((178, 122, 48), 0.15, dibujo=grano(51, 0.2)), queso=liso((250, 222, 140), 0.1, dibujo=grano(52, 0.14, 1.2)), farol=BODEGA["farol"])


# --- El plató ----------------------------------------------------------------------------------------------------------

SIMON = ((226, 44, 48), (44, 96, 214), (250, 200, 36), (72, 188, 62))  # en el orden de CASILLAS


def disco_simon():
    e = Escultura(((-24, 0, -24), (24, 1, 24)), 0.25)
    x, y, z = xyz(e)
    e.pon(dentro(np.hypot(x, z) - 23.95, y - 0.5), "simon")
    return e


def simon(x, y, z, g):
    """Las ocho casillas, en su sitio del mundo: coincide con lo que pisa cada uno."""
    u = 16 / 11.5
    r, a = np.hypot(x, z) / u, np.degrees(np.arctan2(z, x)) % 360
    k = np.floor(((a + 22.5) % 360) / 45).astype(int) % 4
    c = np.array(SIMON, float)[k]
    junto = np.minimum((a + 22.5) % 45, 45 - (a + 22.5) % 45) * r * math.pi / 180
    c = c * np.where(np.abs(r - 10.6) < 0.16, 1.2, 1)[:, None] * (1.02 - 0.012 * np.abs(r - 11))[:, None]
    c[(junto < 0.7) | (r < 5.1) | (r > 16.3)] = (244, 242, 238)
    c[(np.abs(r - 16.6) < 0.16)] = (228, 172, 62)
    c[r < 4.5] = (38, 26, 62)
    c[np.abs(r - 4.6) < 0.35] = (236, 184, 72)
    # El signo de interrogación.
    w, v = x / u, z / u
    b_ = np.hypot(w, v + 1.25)
    arcoi = (np.abs(b_ - 1.35) < 0.42) & ~((w < 0) & (v > -1.25))
    palo = (np.abs(w) < 0.42) & (v > 0.0) & (v < 1.25)
    c[arcoi | palo | (np.hypot(w, v - 2.4) < 0.52)] = (255, 214, 92)
    return np.clip(c, 0, 255)


def tarima():
    """El borde de la pista, con su fila de bombillas."""
    s = 3.4
    e = Escultura(((-24, 0, -8), (24, 28, 8)), 0.5)
    u = 16 / s
    r, a, h = arco(e, 18.1, s)
    e.pon(dentro((16.95 - r) * u, (r - 18.8) * u, (h - 5.02) * u), "morado")
    e.pon(dentro((17.2 - r) * u, (r - 19.1) * u, np.abs(h - 4.7) * u - 1.4), "oro")
    e.pon(dentro((17.2 - r) * u, (r - 19.2) * u, np.abs(h - 2.4) * u - 1), "oro")
    e.pon(dentro((17.2 - r) * u, (r - 19.5) * u, (h - 0.6) * u), "oro")
    for k in range(10):
        g = -13.5 + k * 3
        e.pon(e.bola(en_arco(18.1, s, 18.9, g, 3.55), 1.9), "bombilla" if k % 2 else "bombilla2")
        e.pon(dentro(np.abs((a - g) * math.pi / 180 * r * u) - 1.2, (r - 18.95) * u, (17.4 - r) * u, np.abs(h - 1.5) * u - 1.6), "luz_morada")
    return e


def presentador():
    """Simón, de cintura para arriba: tupé, bigote, pajarita y micrófono. Treinta bloques. La boca va aparte."""
    e = Escultura(dado=0.6)
    x, y, z = xyz(e)
    # La chaqueta, con solapas de raso.
    hombros = np.interp(y, (0, 8, 13, 16), (17.6, 17, 13.4, 6))
    e.pon(dentro((np.hypot(x / hombros, (z - 2) / (hombros * 0.55)) - 1) * 7, y - 16), "chaqueta")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 14, 12.4, 2), (q * 19, 7, 0), (q * 20, 0, -2)], [4.6, 4.4, 4.2]), "chaqueta", 1.5)
        e.pon(e.hueso((q * 5.4, 13.6, -4), (q * 2.6, 0, -8.6), 2.6, 1.8), "raso", 0.5)
    e.pon(dentro(np.abs(x) - 1.2 - 0.27 * y, y - 14, e.bola((0, 3, 0), (12, 14, 9.4))), "camisa")
    for h in (2.4, 6):
        e.pon(e.bola((0, h, -9.3), 0.7), "oro")
    # Pajarita.
    for q in (-1, 1):
        e.pon(e.hueso((q * 1, 12, -8.4), (q * 4.6, 12.2, -7.8), 1.1, 2.4), "pajarita")
    e.pon(e.bola((0, 12, -8.8), (1.4, 1.5, 1.2)), "oro")
    # Cabeza.
    e.pon(e.hueso((0, 12, 1), (0, 18, 0), 4.6), "piel_")
    e.pon(e.bola((0, 27.6, 0), (9.4, 10, 9)), "piel_")
    e.pon(e.bola((0, 21, -1.4), (7.6, 6, 7.4)), "piel_", 3)
    e.pon(e.bola((0, 17.2, -5.6), (3.4, 2.4, 2.6)), "piel_", 2)
    for q in (-1, 1):
        e.pon(e.bola((q * 9.4, 25.6, 0.6), (1.6, 3, 2.1)), "piel_", 0.6)
        e.quita(e.bola((q * 10.8, 25.8, 0), (1, 1.8, 1.2)), 0.3)
        e.pon(e.bola((q * 5.2, 22.4, -6.4), (2.8, 2.2, 2)), "colorete", 1.6)
        e.pon(e.bola((q * 3.7, 28, -7.4), (2.5, 2.7, 1.8)), "ojo")
        e.tinta(e.bola((q * 3.3, 27.7, -9.2), (1.25, 1.4, 1)), "iris")
        e.tinta(e.bola((q * 3.3, 27.7, -9.4), (0.7, 0.8, 1)), "pupila")
        e.tinta(e.bola((q * 3.3 + 0.6, 28.5, -9.4), 0.45), "brillo")
        e.pon(dentro(e.bola((q * 3.7, 28.1, -7.2), (2.9, 3.1, 2.1)), 29.9 - y), "piel_")
        e.pon(e.tubo([(q * 1.6, 32.4, -8.6), (q * 4.2, 33.6 + (q > 0) * 1.2, -8), (q * 7, 32.2 + (q > 0) * 0.8, -6.4)], [0.6, 0.95, 0.4]), "ceja")
    e.pon(e.tubo([(0, 28, -8), (0, 25.6, -9.6)], [1, 1.5]), "piel_", 1.2)
    e.pon(e.bola((0, 24.8, -10), (2, 1.7, 1.7)), "piel_", 0.8)
    # El bigote, a la brillantina.
    for q in (-1, 1):
        e.pon(e.tubo([(q * 0.5, 22.9, -9.8), (q * 3, 22.6, -9.8), (q * 5.8, 22, -8.6), (q * 8.2, 23.6, -7.4), (q * 8.2, 25.6, -7.4), (q * 6.8, 25.8, -8)], [0.55, 0.75, 0.6, 0.5, 0.4, 0.3]), "ceja", 0.3)
    e.pon(e.hueso((0, 17.4, -8), (0, 14.6, -8.6), 1.3, 0.4), "ceja", 0.3)
    # El tupé: una ola que rompe hacia un lado, y las patillas.
    e.pon(dentro(e.bola((0, 30.4, 2), (10.2, 9.6, 9.4)), np.minimum(np.maximum(29 - y, -6.6 - z), -1 - z)), "pelo_")
    for q in (-1, 1):
        e.pon(e.hueso((q * 9, 30, -2.6), (q * 8.8, 24.4, -3.4), 1.6, 0.7), "pelo_")
    for k in range(8):
        t = k / 7
        alto = 3.4 * math.sin(k * 2.1)
        e.pon(e.tubo([(-8.4 + t * 1.4, 33 + t * 2.4, -5 + t * 9), (-5.4 + t, 38.6 + t, -8.6 + t * 10), (0.6 + t, 42.4 + alto * 0.4, -10 + t * 11), (6.4, 42 + alto * 0.5, -8.6 + t * 11), (10.6, 39.4 + alto * 0.7, -5.4 + t * 9), (12.4 + alto * 0.3, 41.6 + alto * 0.7, -4.4 + t * 9)], [1.0, 1.9, 2.2, 1.9, 1.2, 0.35]), "pelo_" if k % 2 else "pelo_claro", 0.15)
    # El micrófono, en la mano.
    e.pon(e.hueso((11, 3, -10), (7.4, 14.6, -12), 1.2, 1.5), "tapon")
    e.pon(e.bola((6.6, 17.4, -12.4), 2.7), "rejilla")
    e.pon(e.aro((7.1, 15.4, -12.1), 2, 0.6, giro(z=17)), "oro")
    for k in range(4):
        e.pon(e.tubo([(14.4, 4 + k * 1.9, -7.6), (12.6 - k * 0.5, 4 + k * 1.9, -12.4), (9 - k * 0.5, 4.4 + k * 1.9, -12.2)], [1.3, 1.25, 1]), "piel_", 0.2)
    e.pon(e.bola((14.6, 6.6, -7), (3, 4.2, 3.2)), "piel_", 0.8)
    e.pon(e.hueso((19.6, 1, -3), (15.6, 4.4, -6.6), 3.6, 3.2), "chaqueta")
    e.pon(e.hueso((15.4, 4.6, -6.8), (15, 5, -7.2), 3.4), "camisa")
    return e


def boca(abierta):
    """Mide como el presentador y se coloca en su mismo sitio."""
    e = Escultura(((-6, 14, -13), (6, 26, -3)), 0.5)
    x, y, z = xyz(e)
    if abierta:
        e.pon(e.bola((0, 19.6, -9.1), (3.9, 2.9, 1.7)), "labio")
        e.quita(e.bola((0, 19.6, -11.1), (3.0, 2.1, 1.9)))
        e.tinta(e.bola((0, 19.6, -10.5), (3.1, 2.2, 2)), "dentro")
        e.pon(dentro(e.bola((0, 19.9, -9.9), (2.7, 1.9, 0.9)), 20.8 - y), "ojo")
        e.pon(dentro(e.bola((0, 18, -9.9), (2.0, 0.9, 1.0))), "lengua")
    else:
        e.pon(e.tubo([(-3.6, 20.6, -7.8), (0, 19.6, -8.9), (3.6, 20.6, -7.8)], [0.5, 0.8, 0.5]), "labio")
    return e


PRESENTADOR = dict(chaqueta=liso((110, 44, 158), 0.16, dibujo=lambda x, y, z, g: np.where((np.sin(x * 3.1) * np.sin(y * 3.1) * np.sin(z * 3.1 + 1)) > 0.62, 1.6, 1) * 1.0), raso=liso((52, 20, 84), 0.5, fino=10), camisa=liso((248, 246, 242), 0.1), pajarita=liso((40, 190, 190), 0.3), piel_=dict(c=(238, 184, 150), brillo=0.14), colorete=dict(c=(240, 146, 128), brillo=0.14), ojo=liso((252, 250, 246), 0.3), iris=liso((96, 62, 36), 0.3), pupila=liso((18, 18, 24), 0.3), brillo=FRAILE["brillo"],
    ceja=dict(c=(122, 56, 24), brillo=0.3), pelo_=dict(c=(172, 86, 34), brillo=0.25, fino=10, dibujo=lambda x, y, z, g: 0.72 + 0.4 * (np.sin(z * 2.0 + y * 1.1 + 1.6 * np.sin(x * 0.22)) > -0.1)), pelo_claro=dict(c=(212, 118, 48), brillo=0.3, fino=10, dibujo=lambda x, y, z, g: 0.78 + 0.32 * (np.sin(z * 2.0 + y * 1.1 + 1.6 * np.sin(x * 0.22)) > -0.1)), tapon=liso((36, 36, 44), 0.4), rejilla=dict(c=(168, 174, 184), brillo=0.4, metal=0.6, dibujo=lambda x, y, z, g: 0.8 + 0.4 * ((np.floor(x * 2) + np.floor(y * 2)) % 2)), labio=liso((196, 84, 84), 0.3), dentro=liso((82, 16, 26)), lengua=liso((230, 110, 116), 0.3))


def mesa_simon():
    """El mostrador desde el que manda. Treinta y un bloques."""
    e = Escultura(((-24, 0, -9), (24, 18, 9)), 0.5)
    x, y, z = xyz(e)
    frente = -7 + 0.012 * x * x
    e.pon(dentro(np.abs(x) - 23, frente - z, z - 7, y - 15), "morado")
    e.pon(dentro(np.abs(x) - 23.6, frente - 1.2 - z, z - 8, np.abs(y - 15.4) - 1), "oro")
    e.pon(dentro(np.abs(x) - 23.6, frente - 0.8 - z, z - 8, y - 1.4), "oro")
    for k, c in enumerate((0, 1, 2, 3)):
        cx = -15.6 + k * 10.4
        f = -7 + 0.012 * cx * cx
        e.pon(e.disco((cx, 8.2, f), 4.2, 0.9, 0.3, giro(x=90)), "oro")
        e.pon(e.bola((cx, 8.2, f - 0.5), (3.4, 3.4, 1.4)), f"s{c}")
    return e


def telon():
    """Un paño de terciopelo con sus pliegues, el fleco abajo y las ondas del bambalinón arriba."""
    e = Escultura(((-24, 0, -6), (24, 48, 4)), 0.5)
    x, y, z = xyz(e)
    p = 1.7 * np.sin(x * math.pi / 4) + 0.5 * np.sin(x * math.pi / 2 + 0.05 * y)
    e.pon(dentro((np.abs(z - p) - 0.9) * 0.6), "terciopelo")
    e.tinta(y - 3, "oro")
    onda = 41.6 - 5.2 * np.abs(np.sin((x + 24) * math.pi / 16))
    e.pon(dentro((np.abs(z + 3.6 - 0.4 * np.sin(x * math.pi / 2)) - 0.8) * 0.7, onda - y), "terciopelo")
    e.tinta(dentro(np.abs(z + 3.6) - 2.2, onda - y - 1, y - onda - 1.4), "oro")
    for k in (-24, -8, 8, 24):
        e.pon(e.hueso((k, 41, -4.8), (k, 35, -4.8), 0.7, 1.2), "oro")
    return e


#: Los trazos de cada letra, en una caja de cuatro por seis.
TRAZOS = {
    "S": [[(3.8, 5.2), (2.8, 6), (1.2, 6), (0.2, 5.1), (0.4, 3.8), (2, 3.1), (3.6, 2.4), (3.9, 1.1), (2.8, 0), (1.1, 0), (0, 0.9)]],
    "I": [[(0, 0), (0, 6)]], "M": [[(0, 0), (0, 6), (2.3, 2.4), (4.6, 6), (4.6, 0)]], "O": [[(2, 0), (0.5, 0.9), (0, 3), (0.5, 5.1), (2, 6), (3.5, 5.1), (4, 3), (3.5, 0.9), (2, 0)]],
    "Ó": [[(2, 0), (0.5, 0.9), (0, 3), (0.5, 5.1), (2, 6), (3.5, 5.1), (4, 3), (3.5, 0.9), (2, 0)], [(1.6, 7), (2.8, 8.2)]], "N": [[(0, 0), (0, 6), (3.8, 0), (3.8, 6)]],
    "D": [[(0, 0), (0, 6), (2, 6), (3.6, 5), (4, 3), (3.6, 1), (2, 0), (0, 0)]], "C": [[(3.8, 5), (2.7, 6), (1.2, 5.8), (0.2, 4.6), (0, 3), (0.2, 1.4), (1.2, 0.2), (2.7, 0), (3.8, 1)]], "E": [[(3.4, 6), (0, 6), (0, 0), (3.4, 0)], [(0, 3.1), (2.8, 3.1)]],
}


def letrero():
    """«Simón dice», en neón. Treinta y tres bloques."""
    e = Escultura(((-24, 0, -4), (24, 30, 3)), 0.5)
    x, y, z = xyz(e)
    placa = np.minimum(e.bloque((0, 15, 1), (23.4, 13.6, 1), 0.9), 99)
    e.pon(placa, "noche")
    canto = np.maximum(np.abs(x) - 23.4, np.abs(y - 15) - 13.6)
    e.pon(dentro(np.abs(canto + 0.9) - 0.9, np.abs(z - 0.6) - 1.6), "oro")
    for k in range(48):  # las bombillas del borde
        t = k / 48 * (4 * 22.4 + 4 * 12.6)
        for largo, f in ((44.8, lambda v: (-22.4 + v, 27.6)), (25.2, lambda v: (22.4, 27.6 - v)), (44.8, lambda v: (22.4 - v, 2.4)), (25.2, lambda v: (-22.4, 2.4 + v))):
            if t < largo:
                px, py = f(t)
                break
            t -= largo
        e.pon(e.bola((px, py, -1.4), 0.9), "bombilla" if k % 2 else "bombilla2")
    for palabra, py, k, m in (("SIMÓN", 15.6, 1.3, "neon"), ("DICE", 4.6, 1.3, "neon2")):
        anchos = [max(p[0] for t in TRAZOS[c] for p in t) + 1.7 for c in palabra]
        # Se lee de frente: la x del modelo va al revés.
        px = (sum(anchos) - 1.7) * k * 1.1 / 2
        for c, w in zip(palabra, anchos):
            for t in TRAZOS[c]:
                q = [(px - a * k * 1.1, py + h * k * 0.95, -1.6) for a, h in t]
                e.pon(e.tubo(q, [0.85] * len(q)), m)
            px -= w * k * 1.1
    return e


PLATO = dict(simon=dict(c=(255, 255, 255), hueco=0, dibujo=simon), morado=liso((70, 32, 112), 0.25), luz_morada=dict(c=(206, 110, 255), luz=True), bombilla=dict(c=(255, 232, 160), luz=True), bombilla2=dict(c=(255, 190, 80), luz=True), terciopelo=PALCO["terciopelo"], noche=liso((30, 20, 52), 0.1), neon=dict(c=(255, 224, 90), luz=True), neon2=dict(c=(255, 92, 170), luz=True),
    **{f"s{k}": dict(c=c, luz=True) for k, c in enumerate(SIMON)})


def pared_plato(e, x, y, z):
    """Espuma acústica entre listones y tubos de luz."""
    e.pon(-z, "gris_plato")
    u, v = np.abs((x + 24) % 8 - 4), np.abs((y - 4) % 8 - 4)
    e.pon(dentro(-2.6 + 0.62 * np.maximum(u, v) - z, 9 - y, y - 41), "espuma")
    for k in (-16, 0, 16):
        e.pon(dentro(np.abs(x - k) - 1.5, -3 - z), "noche")
        e.pon(dentro(np.abs(x - k) - 0.6, np.abs(y - 25) - 14, -3.6 - z), "luz_morada" if k else "luz_azul")
    for h in (6.4, 43):
        e.pon(dentro(np.abs(y - h) - 1.8, -3.4 - z), "noche")
        e.pon(dentro(np.abs(y - h) - 0.4, -3.8 - z), "oro")


def foco():
    """Un proyector con sus aletas, colgado y mirando hacia abajo. Seis bloques."""
    e = Escultura(((-16, 0, -20), (16, 48, 16)), 1)
    x, y, z = xyz(e)
    g = giro(x=-48)
    c = A(0, 20, 0)
    q = e._local(c, g)
    d = np.hypot(q[..., 0], q[..., 1])
    e.pon(dentro(d - 9, np.abs(q[..., 2] - 2) - 10), "tapon")
    for k in (4, 7, 10):
        e.pon(dentro(np.abs(d - 9) - 1.1, np.abs(q[..., 2] - k) - 0.7), "hierro")
    e.pon(dentro(np.abs(d - 9.4) - 1.2, np.abs(q[..., 2] + 8) - 1.4), "oro")
    e.pon(dentro(d - 8.4, np.abs(q[..., 2] + 8) - 1), "lente")
    for s, t in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        a = q[..., 0] * s + q[..., 1] * t
        w = np.abs(q[..., 0] * t) + np.abs(q[..., 1] * s)
        e.pon(dentro(np.abs(a - 9.6 + (q[..., 2] + 9) * 0.5) - 0.7, w - 7.4, np.abs(q[..., 2] + 13) - 4.6), "tapon")
    e.pon(e.tubo([(-11.6, 20, 0), (-11.6, 36, 0), (11.6, 36, 0), (11.6, 20, 0)], [1.1] * 4), "hierro")
    e.pon(e.hueso((0, 36, 0), (0, 47, 0), 1.4), "hierro")
    return e


def celosia():
    """Un tramo de la estructura del techo. Treinta y un bloques."""
    e = Escultura(((-24, 0, -3), (24, 6, 3)), 0.5)
    for v in (-1, 1):
        for h in (0.9, 5.1):
            e.pon(e.hueso((-26, h, v * 2), (26, h, v * 2), 0.6), "acero")
        for k in range(8):
            a = -24 + k * 6
            e.pon(e.tubo([(a, 0.9, v * 2), (a + 3, 5.1, v * 2), (a + 6, 0.9, v * 2)], [0.4] * 3), "acero")
    for k in range(9):
        a = -24 + k * 6
        for h in (0.9, 5.1):
            e.pon(e.hueso((a, h, -2), (a, h, 2), 0.4), "acero")
    return e


def camara():
    """La cámara, sobre su columna con ruedas. Diecisiete bloques."""
    e = Escultura(dado=0.5)
    x, y, z = xyz(e)
    for k in range(3):
        t = math.radians(90 + k * 120)
        e.pon(e.hueso((0, 5, 4), (13 * math.cos(t), 3.4, 4 + 13 * math.sin(t)), 2, 1.5), "tapon")
        e.pon(e.disco((14 * math.cos(t), 2.4, 4 + 14 * math.sin(t)), 2.4, 1.1, 0.3, giro(z=90, y=k * 120)), "hierro")
    e.pon(e.disco((0, 14, 4), 3, 9, 0.4), "gris_plato")
    e.pon(e.disco((0, 23, 4), 2, 4), "acero")
    e.pon(e.bloque((0, 27.6, 4), (4.4, 1, 6), 0.3), "tapon")
    e.pon(e.bloque((0, 35, 5), (6, 6.4, 10), 0.9), "gris_plato")
    e.pon(e.bloque((0, 42, 5), (1, 1.2, 7)), "tapon")
    e.pon(e.bloque((0, 36, -7), (4.6, 4.6, 3), 0.5), "tapon")
    e.pon(e.disco((0, 36, -13), 4.2, 5, 0.4, giro(x=90)), "hierro")
    e.pon(e.disco((0, 36, -18.4), 5, 1.6, 0.3, giro(x=90)), "tapon")
    e.pon(e.bola((0, 36, -18.6), (3.9, 3.9, 1.8)), "lente_")
    e.pon(e.bola((0, 43.8, -3), 1.1), "piloto")
    e.pon(dentro(np.abs(x) - 6.3, np.abs(y - 32) - 0.9, np.abs(z - 5) - 8), "franja")
    e.pon(e.bloque((0, 41, 17.4), (3.4, 2.8, 2.4), 0.4), "tapon")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 5, 29, 10), (q * 8.4, 28, 17), (q * 8.4, 31, 21)], [0.8] * 3), "hierro")
        e.pon(e.hueso((q * 8.4, 31, 21), (q * 8.4, 33.6, 21.6), 1.3), "tapon")
    return e


def suelo_plato(x, y, z, g):
    c = np.array((40, 36, 56)) * np.ones((len(x), 1))
    c = c * np.where(((x + 24) % 12 < 0.5) | ((z + 24) % 12 < 0.5), 0.6, 1)[:, None]
    c *= (1 + 0.25 * np.clip(np.sin((x - z) * 0.13), 0, 1))[:, None]
    return c


REALIZACION = dict(gris_plato=liso((58, 56, 76), 0.15), espuma=liso((44, 42, 60), 0.03), noche=PLATO["noche"], luz_morada=PLATO["luz_morada"], luz_azul=dict(c=(90, 170, 255), luz=True), tapon=liso((34, 34, 42), 0.3), lente=dict(c=(255, 244, 206), luz=True), lente_=dict(c=(40, 60, 110), brillo=0.9, fino=8), piloto=dict(c=(255, 48, 40), luz=True), franja=liso((206, 60, 150), 0.2))

NARANJA, CELESTE = (249, 128, 29), (58, 179, 218)  # los de los equipos de «Brocha gorda»

#: nombre -> (función, colores propios, cuánto se amplía)
SALAS = {
    "palco_cerca": (palco, PALCO, 6), "palco_bajo": (partial(palco, False), PALCO, 6), "columna": (partial(pilar, False), PALCO, 3.3), "pilar": (pilar, PALCO, 2.2),
    # El taller.
    "bote_naranja": (partial(bote, "naranja"), BOTE(NARANJA), 2), "bote_celeste": (partial(bote, "celeste"), BOTE(CELESTE), 2), "goma": (goma, GOMA, 2.2), "lapiz": (lapiz, LAPIZ, 4),
    "tubo_magenta": (partial(tubo_oleo, "magenta"), TUBO((206, 48, 140)), 3), "tubo_verde": (partial(tubo_oleo, "verde"), TUBO((74, 176, 80)), 3), "marco": (marco, MARCO, 3.75),
    "bote_grande": (partial(bote, "celeste"), BOTE((214, 48, 60)), 5), "tarro": (tarro, TARRO, 10), "caballete": (caballete, CABALLETE, 11), "paleta": (paleta, PALETA, 6.6),
    "suelo_taller": (partial(suelo, 0), dict(suelo=dict(c=(255, 255, 255), brillo=0, dibujo=entarimado)), SALA),
    "suelo_comedor": (partial(suelo, 4), dict(suelo=liso((150, 104, 66), 0, dibujo=tabla(2, 4))), SALA),
    "pared_taller": (partial(pared, pared_taller), TALLER, SALA), "pared_cuadros": (partial(pared, pared_cuadros), TALLER, SALA), "ventana_taller": (partial(pared, partial(pared_ventana, pared_taller)), TALLER, SALA),
    # La cocina.
    "sarten_borde": (sarten_borde, CAZUELA, 3.6), "sarten_fondo": (fondo_sarten, CAZUELA, 11), "mango": (mango, CAZUELA, 9.6), "quemador": (quemador, CAZUELA, 11.5), "llamarada_a": (partial(llamarada, 0), FUEGO, 1.5), "llamarada_b": (partial(llamarada, 1), FUEGO, 1.5),
    "huevo": (huevo, HUEVO, 3.8), "chorizo": (partial(chorizo, False), CHORIZO, 2.2), "chorizo_canto": (partial(chorizo, True), CHORIZO, 2.5), "patatas": (patatas, PATATAS, 3.4), "pimiento": (pimiento, PIMIENTO, 2.6),
    "pimiento_grande": (pimiento, PIMIENTO, 8), "aceitera": (aceitera, DESPENSA, 9), "tabla_cortar": (tabla_cortar, DESPENSA, 8),
    "encimera": (partial(suelo, 1), dict(suelo=dict(c=(255, 255, 255), brillo=0, dibujo=granito)), SALA),
    "pared_cocina": (partial(pared, pared_cocina), COCINA, SALA), "pared_estante": (partial(pared, pared_estante), COCINA, SALA), "ventana_cocina": (partial(pared, partial(pared_ventana, pared_cocina)), COCINA, SALA),
    # La bodega.
    **{f"fraile_{n}": (partial(fraile, l, d), FRAILE, CUARTO) for n, l, d in (("a", -1, 0), ("b", 1, 0), ("c", -1, 1), ("d", 1, 1))},
    "tirita": (tirita, dict(tirita=liso((226, 146, 96)), gasa=liso((178, 104, 66))), 2.2), "cuba": (cuba, BODEGA, 5), "vino": (vino, BODEGA, 16.6), "merienda": (merienda, MERIENDA, 9.4),
    "losas": (partial(suelo, 2), dict(suelo=liso((150, 134, 112), 0, dibujo=losas)), SALA), "bodega_baja": (partial(pared, bodega_baja), BODEGA, SALA), "bodega_alta": (partial(pared, bodega_alta), BODEGA, SALA),
    # El plató.
    "simon_disco": (disco_simon, PLATO, 11.5), "simon_tarima": (tarima, PLATO, 3.4), "simon": (presentador, PRESENTADOR, 8.5), "simon_calla": (partial(boca, False), PRESENTADOR, 8.5), "simon_habla": (partial(boca, True), PRESENTADOR, 8.5),
    "simon_mesa": (mesa_simon, PLATO, 10.4), "telon": (telon, PLATO, SALA), "simon_letrero": (letrero, PLATO, 9), "foco": (foco, REALIZACION, 2.4), "celosia": (celosia, REALIZACION, SALA), "camara": (camara, REALIZACION, 8),
    "suelo_plato": (partial(suelo, 3), dict(suelo=dict(c=(255, 255, 255), brillo=0, dibujo=suelo_plato)), SALA), "pared_plato": (partial(pared, pared_plato), REALIZACION, SALA),
}
b.PIEZAS.update(SALAS)

if __name__ == "__main__":
    b.main()
