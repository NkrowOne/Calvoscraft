"""Los seis cerdos de carreras del Casino: la misma malla y el mismo esqueleto, con las medidas, la piel, el paño y el gorro de cada uno."""

import math
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from cerdos import BLANCO, CALLES, CREMA, NEGRO, mezcla, oscuro
from criaturas.criatura import montar
from criaturas.pelaje import celdas, hebras, ruido, suave, tono, tonos
from escultor import giro
from liso import mirando, unitario
from molde import Molde, _ensancha, _llega, _plano, iluminar

ESCALA = 0.82  # en la pista, la ida y la vuelta de dos calles vecinas pasan a un bloque: así ninguno mide más de eso de ancho
TORREZNO, SALCHICHON, PANCETA, LOMO, SECRETO, BUTIFARRA = range(6)
#: Lo de los gorros.
PAJA, CINTA, LANA, LANA2, FIELTRO, LATON, CRISTAL = (246, 212, 112), (222, 66, 96), (204, 40, 46), (170, 28, 36), (62, 58, 66), (214, 168, 74), (130, 206, 250)

# --- Las medidas de cada uno ------------------------------------------------------------------------------------------------------------
# tronco: bolas (centro, radios, cuánto se funde). brazo y muslo: del cuerpo al suelo, las patas de un lado (las de delante doblan hacia delante y las de detrás hacia atrás, como la muñeca y el corvejón); gordo: su radio arriba, en medio y abajo.
# En la cabeza, todo se mide desde el centro del cráneo. pano: de dónde a dónde va, la altura del eje del cuerpo y hasta qué ángulo baja.
FORMAS = (
    dict(  # Torrezno: bajo, ancho de pecho y con quijada de perro de presa
        tronco=(((0, 9.5, -2.6), (7.1, 6.0, 5.2), 0), ((0, 8.9, 2.4), (6.5, 5.4, 5.8), 4), ((0, 9.3, 5.6), (6.0, 5.5, 4.4), 4)),
        brazo=((4.6, 8.0, -2.4), (4.8, 4.5, -3.75), (4.7, 0.9, -2.7)), muslo=((4.1, 8.1, 5.4), (4.5, 4.6, 6.75), (4.4, 0.9, 5.7)), gordo=((3.0, 2.4, 2.1), (3.1, 2.3, 2.0)),
        cuello=(0, 11.2, -4.8), craneo=(0, 12.6, -8.3), cola=(0, 11.6, 9.3), pano=(-1.0, 5.4, 9.2, -16),
        cabeza=((5.6, 5.1, 5.0), (3.9, -2.3, -1.2), (3.5, 3.1, 3.6)), quijada=((0, -4.0, -2.4), (4.5, 2.4, 3.9)), morro=(3.7, 3.0, 6.4, 2.6, 0.95), ojo=(3.0, 1.7, 3.5, 3.3)),
    dict(  # Salchichón: largo y de patas cortas, como un embutido
        tronco=(((0, 8.6, -2.4), (5.2, 4.9, 4.8), 0), ((0, 8.2, 3.2), (5.1, 4.7, 6.8), 4), ((0, 8.5, 7.9), (5.0, 4.8, 4.0), 4)),
        brazo=((3.5, 7.4, -2.4), (3.7, 4.2, -3.65), (3.6, 0.9, -2.7)), muslo=((3.5, 7.5, 7.6), (3.8, 4.3, 8.85), (3.7, 0.9, 7.9)), gordo=((2.5, 2.1, 1.85), (2.7, 2.05, 1.85)),
        cuello=(0, 10.2, -4.8), craneo=(0, 12.0, -8.0), cola=(0, 10.4, 11.3), pano=(-0.6, 6.8, 8.5, -18),
        cabeza=((5.0, 4.8, 5.0), (3.3, -2.0, -1.2), (3.0, 2.9, 3.5)), quijada=((0, -3.6, -2.6), (3.2, 2.0, 3.7)), morro=(3.3, 2.6, 6.8, 2.35, 0.75), ojo=(2.7, 1.5, 3.3, 3.6)),
    dict(  # Doña Panceta: una bola con pies de bailarina
        tronco=(((0, 10.4, -2.0), (7.2, 6.8, 5.0), 0), ((0, 10.0, 2.2), (8.5, 7.7, 6.2), 4), ((0, 10.6, 5.0), (7.9, 7.1, 4.9), 4)),
        brazo=((4.6, 7.9, -2.2), (4.7, 4.4, -3.55), (4.2, 0.9, -2.5)), muslo=((4.9, 8.0, 5.2), (5.2, 4.5, 6.55), (4.7, 0.9, 5.5)), gordo=((3.0, 2.1, 1.65), (3.3, 2.2, 1.7)),
        cuello=(0, 12.0, -4.6), craneo=(0, 13.6, -8.3), cola=(0, 13.0, 9.5), pano=(-0.9, 5.7, 10.2, -10),
        cabeza=((5.5, 5.2, 5.0), (4.0, -2.4, -1.0), (3.7, 3.4, 3.7)), quijada=((0, -4.6, -1.6), (4.4, 2.6, 4.0)), morro=(3.2, 2.5, 6.2, 2.25, 0.7), ojo=(2.9, 1.7, 3.6, 3.8)),
    dict(  # Lomo Plateado: todo hombros, con la cintura estrecha
        tronco=(((0, 11.2, -2.4), (8.1, 6.9, 5.2), 0), ((0, 13.0, -1.2), (6.2, 4.2, 4.6), 3), ((0, 9.9, 3.8), (5.2, 4.9, 4.8), 4), ((0, 9.4, 6.4), (4.8, 4.6, 3.6), 3)),
        brazo=((5.6, 8.8, -2.6), (5.9, 4.9, -4.05), (5.6, 0.9, -2.9)), muslo=((3.4, 8.2, 6.0), (3.8, 4.6, 7.35), (3.7, 0.9, 6.3)), gordo=((3.4, 2.8, 2.45), (2.7, 2.1, 1.9)),
        cuello=(0, 13.0, -5.0), craneo=(0, 15.0, -8.2), cola=(0, 11.2, 9.5), pano=(-0.4, 5.8, 9.9, -14),
        cabeza=((5.1, 4.7, 4.9), (3.5, -2.2, -1.2), (3.2, 2.9, 3.5)), quijada=((0, -3.9, -2.6), (4.2, 2.4, 3.9)), morro=(3.5, 2.9, 6.3, 2.5, 0.85), ojo=(2.8, 1.7, 3.3, 2.9)),
    dict(  # Secreto Ibérico: fino, negro, de patas altas y hocico largo
        tronco=(((0, 11.0, -2.2), (4.9, 5.1, 4.6), 0), ((0, 11.9, 2.4), (4.7, 4.4, 5.8), 4), ((0, 11.0, 6.0), (4.7, 4.8, 4.0), 4)),
        brazo=((3.2, 9.6, -2.2), (3.4, 5.3, -3.75), (3.2, 0.9, -2.5)), muslo=((3.2, 9.6, 5.8), (3.5, 5.4, 7.35), (3.3, 0.9, 6.1)), gordo=((2.3, 1.8, 1.5), (2.5, 1.8, 1.5)),
        cuello=(0, 12.4, -4.6), craneo=(0, 14.0, -6.9), cola=(0, 13.0, 9.5), pano=(-0.8, 5.2, 11.0, -14),
        cabeza=((4.7, 4.7, 4.8), (3.0, -1.8, -1.0), (2.7, 2.7, 3.4)), quijada=((0, -3.1, -3.2), (2.6, 1.8, 4.2)), morro=(3.0, 2.1, 8.2, 1.95, 0.6), ojo=(2.3, 1.6, 3.4, 3.2)),
    dict(  # Butifarra: redondo por los dos cabos, como recién atado
        tronco=(((0, 9.9, -2.4), (6.6, 6.1, 4.9), 0), ((0, 9.2, 2.2), (6.1, 5.4, 5.4), 3), ((0, 9.9, 5.4), (6.6, 6.1, 4.6), 3)),
        brazo=((4.3, 8.0, -2.2), (4.5, 4.5, -3.55), (4.4, 0.9, -2.5)), muslo=((4.3, 8.1, 5.2), (4.6, 4.6, 6.55), (4.5, 0.9, 5.5)), gordo=((2.8, 2.2, 1.95), (3.0, 2.2, 1.95)),
        cuello=(0, 11.2, -4.8), craneo=(0, 12.8, -8.3), cola=(0, 11.6, 9.8), pano=(-0.8, 5.4, 9.5, -16),
        cabeza=((5.7, 5.4, 5.0), (3.9, -2.2, -1.2), (3.6, 3.3, 3.7)), quijada=((0, -4.2, -2.4), (3.8, 2.1, 3.8)), morro=(3.5, 2.8, 6.3, 2.5, 0.8), ojo=(3.0, 1.5, 4.0, 4.3)),
)


def huesos(cual=0):
    """nombre -> (padre, dónde está la articulación en la figura entera)"""
    f = FORMAS[cual]
    c = np.array(f["craneo"])
    de = lambda p, k: (p[0] * (1, -1)[k], *p[1:])
    l = {"raiz": (None, (0, 0, 0)), "cuerpo": ("raiz", (0, f["pano"][2], 1.5)), "cabeza": ("cuerpo", f["cuello"]), "cola": ("cuerpo", f["cola"])}
    for k in (0, 1):
        l[f"oreja{k}"] = ("cabeza", de(tuple(c + OREJAS[cual][0]), k))
        for cadena, sitio in ((("brazo", "antebrazo", "mano"), f["brazo"]), (("muslo", "pierna", "pie"), f["muslo"])):
            # Las tres articulaciones, en el mismo plano: así la rodilla es una bisagra y solo gira en un eje, por mucho que se pliegue.
            for de_quien, h, p in zip(("cuerpo", *(f"{x}{k}" for x in cadena)), cadena, sitio):
                l[f"{h}{k}"] = (de_quien, de((sitio[2][0], *p[1:]), k))
    # El barro va en sus propias piezas, para enseñarlo o no.
    return l | {f"barro_{h}": (h, l[h][1]) for h in ("cuerpo", "cabeza")}


#: Las orejas, desde el centro del cráneo: por dónde pasan, lo anchas que son en cada punto y hacia dónde miran.
OREJAS = (
    ((4.1, 3.0, 0.4), (5.6, 5.2, 0.2), (6.6, 7.0, -0.9), (1.5, 2.1, 0.2), (0.25, 0.3, -1)),
    ((4.9, 1.6, 0.6), (6.5, -1.0, 0.4), (6.9, -4.2, 0.2), (1.6, 2.0, 1.5), (1, 0.2, -0.2)),
    ((4.4, 2.2, 0.4), (6.3, 2.8, -0.4), (7.3, 0.9, -1.6), (1.5, 2.0, 0.2), (0.1, 0.6, -1)),
    ((4.2, 2.0, 0.6), (5.9, 3.5, 0.4), (6.8, 4.9, -0.2), (1.4, 1.7, 0.2), (0.2, 0.3, -1)),
    ((3.9, 2.0, 0.0), (6.0, 1.6, -1.6), (6.6, -1.4, -3.8), (1.5, 2.3, 0.2), (0.5, 0.9, -0.5)),
    ((4.7, 1.9, 0.4), (6.7, 0.9, 0.0), (7.2, -2.4, -0.7), (1.5, 2.1, 0.4), (0.8, 0.5, -0.6)),
)
HUESOS = huesos()


# --- El paño y el número -------------------------------------------------------------------------------------------------------------------
@lru_cache
def _cifra(n, filo=0):
    """El número, de 0 a 1, en un cuadro de 160 puntos."""
    im = Image.new("L", (160, 160))
    letra = ImageFont.truetype(str(Path(__file__).resolve().parent.parent / "letras/fredoka.ttf"), 150)
    ImageDraw.Draw(im).text((80, 80), str(n), 255, letra, "mm", stroke_width=filo)
    return np.asarray(im) / 255


def _lee(a, u, v, alto):
    """Un dibujo cuadrado puesto en el centro. @param u, v desde el centro, hacia la derecha y hacia arriba @param alto lo que mide"""
    i, j = ((q / alto + 0.5) * a.shape[0] - 0.5 for q in (-v, u))
    i, j = np.clip(i, 0, a.shape[0] - 1.001), np.clip(j, 0, a.shape[1] - 1.001)
    i0, j0 = i.astype(int), j.astype(int)
    i, j = i - i0, j - j0
    return a[i0, j0] * (1 - i) * (1 - j) + a[i0 + 1, j0] * i * (1 - j) + a[i0, j0 + 1] * (1 - i) * j + a[i0 + 1, j0 + 1] * i * j


def _en_pano(cual, P):
    """Por dónde del paño cae cada punto: cuánto se mete desde su borde (negativo, fuera), lo que hay desde el lomo, a cada lado, y desde el centro, hacia atrás."""
    z0, z1, y, baja = FORMAS[cual]["pano"]
    dx, dy = P[..., 0], P[..., 1] - y
    r, a = np.hypot(dx, dy), np.degrees(np.arctan2(dy, np.abs(dx)))
    s = np.radians(90 - a) * r
    fin = np.radians(90 - baja) * np.clip(r, 4.5, 9)
    zc, mz, canto = (z0 + z1) / 2, (z1 - z0) / 2, 1.3
    qx, qz = np.abs(s) - fin + canto, np.abs(P[..., 2] - zc) - mz + canto
    borde = -(np.hypot(np.maximum(qx, 0), np.maximum(qz, 0)) + np.minimum(np.maximum(qx, qz), 0) - canto)
    return borde, s * np.sign(dx + 1e-9), P[..., 2] - zc, r


def _pano(cual, P, c):
    """El paño de su calle, con el ribete, el número a cada lado y encima, y la cincha."""
    borde, s, z, r = _en_pano(cual, P)
    color, hondo = np.array(CALLES[cual], float), np.array(oscuro(CALLES[cual], 0.5), float)
    c = tono(c, c * 0.5, suave(-1.0, 0.0, borde) * 0.8)  # su sombra
    cincha = (np.abs(z) < 0.75) & (borde < 0)
    c[cincha] = hondo * 0.9
    q = np.ones_like(c) * color * (0.94 + 0.12 * ruido(P, 1.1, 2, 70))[..., None]
    q = np.where(((borde > 0.35) & (borde < 1.0))[..., None], np.array(CREMA, float), q)
    q = np.where((borde <= 0.35)[..., None], hondo, q)
    lado = np.sign(s)
    u, v = -z * lado, np.radians(76) * r - np.abs(s)
    d = np.hypot(u, v)
    q = np.where((d < 2.75)[..., None], hondo, q)
    q = np.where((d < 2.35)[..., None], np.array((255, 252, 244), float), q)
    q = np.where((d < 2.35)[..., None], tono(q, (34, 28, 34), _lee(_cifra(cual + 1), u, v, 4.1)), q)
    arriba = np.abs(s) < 2.6
    q = np.where(arriba[..., None], tono(tono(q, hondo, _lee(_cifra(cual + 1, 12), s, -z, 4.4)), (255, 252, 244), _lee(_cifra(cual + 1), s, -z, 4.4)), q)
    return np.where((borde > 0)[..., None], q, c)


# --- Las pieles -----------------------------------------------------------------------------------------------------------------------------
def _corteza(P, N):
    """Un torrezno: la corteza, dorada y con ampollas, y debajo las capas de tocino y de magro."""
    a, b, q = celdas(P, (2.5, 2.1, 2.5), 3)
    c = tonos(0.55 * q + 0.45 * ruido(P, 4.5, 2, 4), (0.15, (196, 112, 46)), (0.5, (228, 150, 66)), (0.85, (250, 198, 112)))
    c = tono(c, (150, 80, 36), (1 - suave(0.02, 0.30, b - a)) * 0.5)
    c = tono(c, c * np.array((0.82, 0.66, 0.52)), suave(12.5, 17.5, P[..., 1]) * 0.6)
    y = P[..., 1] + 1.1 * ruido(P, (4, 4, 5), 2, 8) - 0.5
    v = tonos(y, (2.6, (206, 126, 72)), (3.4, (250, 214, 158)), (4.1, (250, 214, 158)), (4.7, (190, 98, 56)), (5.5, (190, 98, 56)), (6.1, (255, 226, 176)), (7.0, (255, 226, 176)), (7.7, (226, 148, 72)))
    return tono(c, v, suave(8.0, 7.4, y) * suave(1.9, 2.6, P[..., 1]))


def _salami(P, N):
    """Carne curada con sus tacos de grasa y un velo de harina por encima."""
    a, _, q = celdas(P + 0.5 * ruido(P, 1.4, 2, 2)[..., None], 2.3, 12)
    c = tonos(ruido(P, 3.5, 3, 6), (0.2, (142, 36, 42)), (0.6, (174, 54, 56)), (0.9, (198, 76, 70)))
    c = tono(c, (250, 222, 206), suave(0.50, 0.40, a / (0.35 + 0.75 * q)) * (q > 0.32))
    a, _, q = celdas(P, 1.9, 31)
    c = tono(c, (88, 20, 28), suave(0.34, 0.24, a) * (q > 0.66))
    return tono(c, (232, 206, 196), suave(0.5, 0.85, ruido(P, 2.6, 3, 9)) * suave(10, 15, P[..., 1]) * 0.35)


def _tocino(P, N):
    """Panceta: vetas de magro y de grasa a lo largo."""
    y = P[..., 1] + 1.3 * ruido(P, (5, 6, 4.5), 2, 14) + 0.10 * P[..., 2]
    t = (y / 4.1) % 1
    v = tonos(t, (0.0, (255, 236, 222)), (0.20, (255, 236, 222)), (0.28, (240, 148, 146)), (0.42, (214, 92, 102)), (0.56, (236, 138, 138)), (0.64, (255, 232, 218)), (0.76, (255, 232, 218)), (0.84, (246, 170, 164)), (1.0, (255, 236, 222)))
    liso = np.array((250, 184, 178)) * (0.95 + 0.1 * ruido(P, 3, 2, 15))[..., None]
    return tono(liso, v, suave(-5.0, -2.0, P[..., 2]) * suave(3.6, 5.4, P[..., 1]))


def _plateado(P, N):
    """Pelo corto y oscuro, con el lomo de plata."""
    h = hebras(P, (0, -0.35, 0.94), 0.7, 3.4, 5)
    c = tonos(h, (0.2, (58, 60, 72)), (0.6, (86, 88, 102)), (0.9, (112, 114, 128)))
    plata = tonos(h, (0.15, (150, 158, 174)), (0.55, (200, 208, 220)), (0.85, (242, 246, 250)))
    return tono(c, plata, suave(11.0, 13.4, P[..., 1] + 1.6 * h) * suave(-6.0, -3.0, P[..., 2]))


def _iberico(P, N):
    """Negro ibérico: piel fina, con brillo y cuatro pelos."""
    h = hebras(P, (0, -0.5, 0.86), 0.5, 2.8, 8)
    c = tonos(0.5 * h + 0.5 * ruido(P, 4, 2, 3), (0.25, (44, 38, 46)), (0.55, (64, 56, 66)), (0.8, (88, 78, 88)))
    return tono(c, (112, 98, 108), suave(8.5, 5.5, P[..., 1]) * suave(4.0, 6.5, P[..., 1]) * 0.4)


def _blanca(P, N):
    """Tripa clara con su pimienta."""
    c = tonos(ruido(P, 3.6, 3, 21), (0.2, (236, 208, 190)), (0.55, (250, 232, 216)), (0.85, (255, 246, 236)))
    a, _, q = celdas(P, 1.9, 22)
    c = tono(c, (132, 98, 84), suave(0.36, 0.24, a / (0.5 + q * 0.6)) * (q > 0.45))
    return tono(c, (240, 176, 166), suave(7.5, 4.0, P[..., 1]) * 0.35)


PIELES = (_corteza, _salami, _tocino, _plateado, _iberico, _blanca)
#: La luz que devuelve el suelo, y cuánta: sin ella, la tripa de los claros se queda gris.
REBOTE = (((1.10, 0.92, 0.70), 0.45), ((1.15, 0.85, 0.85), 0.4), ((1.10, 0.92, 0.90), 0.65), ((0.95, 1.0, 1.12), 0.2), ((1.05, 0.95, 1.10), 0.35), ((1.10, 0.96, 0.86), 0.65))
HOCICOS = ((212, 122, 78), (222, 126, 116), (248, 144, 158), (136, 120, 132), (172, 124, 132), (246, 172, 170))
RUBORES = ((220, 108, 58), (206, 80, 74), (252, 122, 140), (96, 84, 96), (96, 70, 80), (253, 150, 152))
CASCOS = ((96, 58, 50), (74, 26, 32), (200, 30, 62), (42, 42, 50), (28, 24, 28), (150, 102, 90))


def _piel(i):
    """La piel con la luz que le llega de abajo."""
    color, cuanta = REBOTE[i]
    return lambda P, N: (lambda c, w: c * (1 + w * (np.array(color) * (1 + cuanta) - 1)))(PIELES[i](P, N), suave(0.25, -0.75, N[..., 1:2]))


def _de_la_pata(i):
    """De la rodilla abajo. Lo de encima solo se ve al plegarla: sigue del color de la rodilla y sin la luz del cielo, que ahí no llega."""
    alto, piel = FORMAS[i]["brazo"][1][1] + 0.3, _piel(i)
    return lambda P, N: piel(np.where((False, True, False), np.minimum(P, alto), P), N) * (1 - 0.32 * suave(0.2, 0.9, N[..., 1:2]))


def _del_cuerpo(i):
    piel = _piel(i)
    return lambda P, N: _pano(i, P, piel(P, N))


def _de_lado(N):
    """Lo que mira a los lados y abajo, de 0 a 1: la luz viene de arriba y de delante, y el contorno del hocico se quedaba negro."""
    return suave(0.85, 0.15, -N[..., 2]) * suave(0.75, 0.0, N[..., 1])


def _hocico(i):
    return lambda P, N: np.array(HOCICOS[i], float) * (1 + (1.0, 0.9, 1.0, 0.5, 0.7, 1.0)[i] * _de_lado(N))[..., None]


def _de_la_cara(i):
    """La piel, con más color en los mofletes y alrededor del hocico."""
    c0, (x, y, z), fuerza, piel = np.array(FORMAS[i]["craneo"]), FORMAS[i]["cabeza"][1], (0.35, 0.3, 0.85, 0.3, 0.3, 0.8)[i], _piel(i)
    _, r1, largo, _, _ = FORMAS[i]["morro"]

    def pinta(P, N):
        q = P - c0
        d = np.linalg.norm(np.stack((np.abs(q[..., 0]) - x - 1.2, q[..., 1] - y + 0.2, q[..., 2] - z + 1.6), -1) / (2.3, 1.7, 2.3), axis=-1)
        c = tono(piel(P, N), RUBORES[i], suave(1.1, 0.35, d) * fuerza)
        # El pliegue de donde sale el hocico: más rosa y más claro, que ahí da poca luz y se quedaba negro.
        hondo = suave(r1 + 2.6, r1 + 0.3, np.hypot(q[..., 0], q[..., 1] + 1.45)) * suave(-2.6, -4.4, q[..., 2])
        return tono(c, HOCICOS[i], np.maximum(suave(2.0 - largo, 0.4 - largo, q[..., 2]) * 0.8, hondo * 0.6)) * (1 + hondo * (0.25 + 0.9 * _de_lado(N)))[..., None]

    return pinta


def _de_la_oreja(i):
    """Por fuera, la piel; por dentro, más clara. La del aviador es la orejera: cuero por fuera y borrego por dentro."""
    mira, dentro = np.array(OREJAS[i][4], float), ((214, 126, 84), (236, 222, 196), (255, 168, 176), (150, 124, 136), (140, 98, 108), (252, 180, 178))[i]

    def pinta(P, N):
        lado = np.where(P[..., 0] > 0, 1, -1)
        cara = N[..., 0] * lado * mira[0] + N[..., 1] * mira[1] + N[..., 2] * mira[2]
        if i == SALCHICHON:  # mira hacia fuera: lo de dentro es lo otro
            return tono(_cuero(P, N), np.array(dentro) * (0.8 + 0.35 * ruido(P, 0.8, 2, 5))[..., None], suave(-0.1, -0.35, cara))
        return tono(_piel(i)(P, N), np.array(dentro) * (0.94 + 0.1 * ruido(P, 1.5, 2, 4))[..., None], suave(0.1, 0.35, cara))

    return pinta


def _grueso_del_pano(i):
    return lambda P: 0.42 * suave(-0.25, 0.30, _en_pano(i, P)[0])


# --- Las telas y los cueros --------------------------------------------------------------------------------------------------------------------
def _cuero(P, N):
    return tonos(ruido(P, (1.8, 1.4, 1.8), 3, 51), (0.2, (92, 54, 34)), (0.55, (126, 78, 48)), (0.9, (158, 104, 66)))


def _casquete(P, N):
    """El gorro de aviador: cuero, una costura al medio y la goma de las gafas."""
    q = P - np.array(FORMAS[SALCHICHON]["craneo"])
    c = _cuero(P, N)
    c = tono(c, (70, 40, 26), suave(0.95, 0.75, np.abs(q[..., 0])) * suave(0.55, 0.75, np.abs(q[..., 0])))
    c = tono(c, c * 1.18, suave(0.6, 0.4, np.abs(q[..., 0])))
    return tono(c, (46, 40, 46), suave(0.85, 0.65, np.abs(q[..., 1] - 3.1 + 0.28 * q[..., 2])))


def _gorra(P, N):
    """La gorra, del revés: por delante queda el hueco con su tira."""
    q = P - np.array(FORMAS[LOMO]["craneo"])
    x, y, z = q[..., 0], q[..., 1], q[..., 2]
    c = np.array(CALLES[LOMO], float) * (0.95 + 0.1 * ruido(P, 0.9, 2, 61))[..., None]
    w = (np.degrees(np.arctan2(x, z)) / 60 + 0.5) % 1
    c = tono(c, c * 0.62, suave(0.05, 0.02, np.minimum(w, 1 - w) * np.hypot(x, z) / 4.5))
    hueco = np.hypot(x / 2.1, (y - 3.35) / 1.7)
    delante = (z < -1) & (y > 3.35)
    c = np.where((delante & (hueco < 1.18))[..., None], np.array(oscuro(CALLES[LOMO], 0.6), float), c)
    c = np.where((delante & (hueco < 1))[..., None], np.array((52, 52, 62), float), c)
    return np.where(((z < -1) & (y <= 3.35) & (np.abs(x) < 2.2))[..., None], np.array(oscuro(CALLES[LOMO], 0.72), float), c)


def _cinta(P, N):
    """La cinta de la frente, con un pespunte en cada borde."""
    q = P - np.array(FORMAS[TORREZNO]["craneo"])
    h = q[..., 1] - 3.2 - 0.12 * q[..., 2]
    c = np.array(CALLES[TORREZNO], float) * (0.94 + 0.12 * ruido(P, (0.6, 2, 0.6), 2, 63))[..., None]
    c = tono(c, mezcla(CALLES[TORREZNO], BLANCO, 0.45), suave(0.30, 0.45, h) * suave(0.85, 0.65, h))
    return tono(c, c * 0.6, suave(-0.55, -0.85, h))


def _borrego(P, N):
    a, _, q = celdas(P, 1.1, 66)
    return tonos(a + 0.25 * q, (0.1, (255, 250, 236)), (0.55, (236, 222, 194)), (0.95, (186, 162, 128)))


def _punto_de_lana(color):
    def pinta(P, N):
        r = np.sin(P[..., 1] * 4.2 + 1.6 * np.sin(np.arctan2(P[..., 1] - 9.5, P[..., 0]) * 16)) * 0.5 + 0.5
        return np.array(color, float) * (0.84 + 0.26 * r)[..., None]
    return pinta


def _barretina(P, N):
    """Lana roja, a punto, con la vuelta negra."""
    q = P - np.array(FORMAS[BUTIFARRA]["craneo"])
    a = np.arctan2(q[..., 0], q[..., 2])
    r = 0.5 + 0.5 * np.sin(a * 30 + 1.2 * np.sin(q[..., 1] * 5))
    c = tono(LANA, LANA2, suave(-2.5, -6.5, q[..., 0])) * (0.88 + 0.2 * r)[..., None]
    return np.where(((q[..., 1] < 4.25 - 0.02 * q[..., 0]) & (np.hypot(q[..., 0], q[..., 2] + 0.5) < 6.0))[..., None], np.array((44, 34, 38), float) * (0.9 + 0.3 * r)[..., None], c)


def _eslabones(P, N):
    """Una cadena gorda: un eslabón de cara y otro de canto."""
    a = np.degrees(np.arctan2(P[..., 1] - 11.0, P[..., 0])) / 11
    e = np.abs(a % 1 - 0.5) * 2
    return tonos(e, (0.0, (255, 226, 120)), (0.55, (240, 184, 62)), (0.8, (150, 96, 26)), (1.0, (96, 56, 18)))


BRILLO = (0.12, 0.13, 0.03, 0.10, 0.20, 0.02)
PALETA = {
    **{f"cuerpo{i}": dict(c=(1, 1, 1), pinta=_del_cuerpo(i), bulto=_grueso_del_pano(i), brillo=BRILLO[i], filo=0.2, hondo=0.85) for i in range(6)},
    **{f"piel{i}": dict(c=(1, 1, 1), pinta=_piel(i), brillo=BRILLO[i], filo=0.25, hondo=0.8) for i in range(6)},
    **{f"pata{i}": dict(c=(1, 1, 1), pinta=_de_la_pata(i), brillo=BRILLO[i], filo=0.2, hondo=0.8) for i in range(6)},
    **{f"cara{i}": dict(c=(1, 1, 1), pinta=_de_la_cara(i), brillo=BRILLO[i], filo=0.25, hondo=0.4) for i in range(6)},
    **{f"oreja{i}": dict(c=(1, 1, 1), pinta=_de_la_oreja(i), filo=0.3, hondo=0.5) for i in range(6)},
    **{f"hocico{i}": dict(c=(1, 1, 1), pinta=_hocico(i), brillo=0.22, fino=12, filo=0.35, hondo=0.6) for i in range(6)},
    **{f"casco{i}": dict(c=CASCOS[i], brillo=(0.3, 0.3, 0.7, 0.3, 0.45, 0.3)[i], fino=14, filo=0.5) for i in range(6)},
    **{f"rabo{i}": dict(c=c, pinta=lambda P, N: 0.92 + 0.5 * suave(0.3, -0.8, N[..., 1]), brillo=0.06, hondo=0.35, filo=0.25) for i, c in enumerate(((226, 142, 66), (186, 60, 60), (240, 150, 154), (182, 190, 206), (92, 78, 92), (238, 184, 174)))},
    **{f"raja{i}": dict(c=oscuro(CASCOS[i], 0.42)) for i in range(6)},
    "agujero": dict(c=(70, 28, 32), brillo=0.05),
    "boca": dict(c=(42, 18, 22), filo=0.0),
    "casquete": dict(c=(1, 1, 1), pinta=_casquete, brillo=0.25, fino=12, filo=0.35),
    "borrego": dict(c=(1, 1, 1), pinta=_borrego, filo=0.3, hondo=0.7),
    "gorra": dict(c=(1, 1, 1), pinta=_gorra, filo=0.35, hondo=0.8),
    "cinta": dict(c=(1, 1, 1), pinta=_cinta, filo=0.3),
    "bufanda": dict(c=(1, 1, 1), pinta=_punto_de_lana(mezcla(CALLES[SALCHICHON], BLANCO, 0.06)), filo=0.35),
    "panuelo": dict(c=(1, 1, 1), pinta=_punto_de_lana(mezcla(CALLES[BUTIFARRA], BLANCO, 0.06)), filo=0.35),
    "cadena": dict(c=(1, 1, 1), pinta=_eslabones, metal=0.5, brillo=0.7, fino=12, filo=0.5),
    "perla": dict(c=(252, 242, 240), brillo=0.7, fino=14, filo=0.6),
    "gafas": dict(c=(26, 24, 30), brillo=0.5, filo=0.4),
    "barretina": dict(c=(1, 1, 1), pinta=_barretina, filo=0.35, hondo=0.8),
}


# --- El molde, con dos ahorros ---------------------------------------------------------------------------------------------------------------
def _al_bies(q, px):
    """Cuánto hay que sacar cada esquina de una cara para que se dibujen todos los puntos que toca."""
    l = np.roll(q, -1, 0) - q
    l = l / np.maximum(np.linalg.norm(l, axis=1), 1e-9)[:, None]
    caja = lambda e: np.ptp(np.stack((q @ e, q @ (-e[1], e[0]))), axis=1)
    e = min((x for x in l if x.any()), key=lambda e: np.prod(caja(e)))  # el lado en que el molde apoya el rectángulo
    lado = caja(e) + 1.2 / px
    punto = lado / np.maximum(np.round(lado * px), 1)
    m = 0.5 * (punto[0] * np.abs(l @ (-e[1], e[0])) + punto[1] * np.abs(l @ e))
    return np.maximum(m, np.roll(m, 1))


class _Talla(Molde):
    """Deja sin hacer las caras que nunca se ven y dibuja con más puntos lo que más se mira. Además, lo que no sale de una escultura: alas, cintas y calcomanías."""

    def __init__(self, paleta, px):
        super().__init__(paleta, px, hondo=5.0)
        self.tapan, self.detalle = (), None
        self.sueltas |= {"gorro", "banda"}

    def cara(self, esquinas, normales, partes, px=None, sale=3.0, como=None):
        q = np.array(esquinas, float)
        c = q.mean(0)
        for parte, hondo in self.tapan:
            if self.distancia(np.concatenate((q, c[None])), {parte}).max() < -hondo:
                return self
        px = px or (self.detalle(c) if self.detalle else self.px)
        # El molde saca cada lado 0,72 puntos de dibujo para que no haya rendijas, y los bordes quedan erizados. Aquí, solo lo justo para que no falte ningún punto de los que toca la cara: medio si el lado va con la cuadrícula y algo más si va al bies.
        n = sum(np.cross(r - c, s - c) for r, s in zip(q, np.roll(q, -1, 0)))
        if np.linalg.norm(n) > 1e-6:
            n = unitario(n)
            u = unitario(q[1] - q[0]) if np.linalg.norm(q[1] - q[0]) > 1e-6 else unitario(q[2] - q[1])
            v = np.cross(n, u)
            plano = np.stack(((q - c) @ u, (q - c) @ v), -1)
            alabeo = np.minimum(1.2 * np.abs((q - c) @ n), 0.5)  # una esquina que no está en el plano de su cara tiene que salir más
            d = (_ensancha(plano, 1.0) - plano) * (_al_bies(plano, px) + alabeo - 0.72 / px)[:, None]
            q = q + d[:, :1] * u + d[:, 1:] * v
        antes = len(self.liso.caras)
        super().cara(list(q), normales, partes, px, sale, como)
        for x in self.liso.caras[antes:]:
            self._cuadra(x)
        return self

    def _cuadra(self, c, tope=0.34):
        """Una cara que es casi un rectángulo se dibuja entera: así su borde es recto y no va en dientes de sierra."""
        hay = c["im"][..., 3] > 0
        if hay.all() or not hay.any(1).all():
            return
        a, b = hay.argmax(1), hay.shape[1] - 1 - hay[:, ::-1].argmax(1)
        if max(a.max(), (hay.shape[1] - 1 - b).max()) / hay.shape[1] * c["ancho"] > tope:
            return
        j = np.arange(hay.shape[1])
        c["im"] = np.take_along_axis(c["im"], np.clip(j[None], a[:, None], b[:, None])[..., None], 1)

    def pintar(self, P, N, partes, sale=3.0):
        return partes(P, N) if callable(partes) else super().pintar(P, N, partes, sale)

    def a_mano(self, pinta, **material):
        """Para dibujar una malla con una cuenta: pinta(x, y, z) -> color, con las medidas de donde se esté trabajando."""
        o, g, s = self._o.copy(), self._g.copy(), self._s

        def f(P, N):
            q = (P - o) @ g / s
            return np.clip(iluminar(np.asarray(pinta(q[..., 0], q[..., 1], q[..., 2]), float), N, np.ones(len(P)), np.zeros(len(P)), material), 0, 255), np.zeros(len(P), bool)

        return f

    def torno(self, perfil, lados, pinta, tapa=True, aplasta=(1.0, 1.0), desde=0.0, mueve=None, px=None, **material):
        """Una pieza de torno alrededor de `y`. @param perfil (radio, altura), de abajo arriba @param tapa si se cierra por arriba; «partida», en dos mitades que se hunden hacia el medio @param mueve (anillo, x, y, z) -> dónde va ese vértice"""
        a = np.radians(desde) + np.arange(lados) * 2 * np.pi / lados
        k = 1 + (1 / math.cos(math.pi / lados) - 1) * 0.5
        mueve = mueve or (lambda i, x, y, z: (x, y, z))
        M = np.array([[self._p(mueve(i, math.cos(t) * r * k * aplasta[0], h, math.sin(t) * r * k * aplasta[1])) for t in a] for i, (r, h) in enumerate(perfil)])
        sube = np.gradient(np.array(perfil, float), axis=0)
        N = np.array([[self._g @ unitario((math.cos(t) * d[1] / aplasta[0], -d[0], math.sin(t) * d[1] / aplasta[1])) for t in a] for d in sube])
        f = self.a_mano(pinta, **material)
        self._malla(M, N, True, False, False, f, px, tapas="b" if tapa is True else "")
        if tapa == "partida":
            arriba = self._g @ np.array((0, 1.0, 0))
            for mitad in ([3, 2, 1, 0, 7], [3, 4, 5, 6, 7]) if lados == 8 else ():
                q = [M[-1][(j - 1) % 8] for j in mitad]
                self.cara(q, [arriba] * 5, f, px)
        return self

    def lamina(self, c, mira, ancho, alto, pinta, px=5.0, arriba=(0, 1, 0), dos=False, **material):
        """Una calcomanía: un rectángulo plano que solo se ve donde tiene dibujo. @param pinta (a, b) -> color y dónde lo hay; a y b, desde el centro, hacia la derecha y hacia arriba
        @param dos si se ve también por detrás: entonces pinta recibe además si es la cara de atrás"""
        n = self._g @ unitario(mira)
        u, v = mirando(n, self._g @ np.array(arriba, float))
        an, al = ancho * self._s, alto * self._s
        w, h = max(1, round(an * px)), max(1, round(al * px))
        A, B = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, (0.5 - (np.arange(h) + 0.5) / h) * alto)
        for detras in (False, True)[: 1 + dos]:
            color, hay, N = (*(pinta(-A, B, True) if detras else pinta(A, B, False) if dos else pinta(A, B)), None)[:3]
            hay, uu, nn = np.broadcast_to(hay, A.shape), -u if detras else u, -n if detras else n
            if not hay.any():
                continue
            N = np.broadcast_to(nn, (*A.shape, 3)) if N is None else N[..., :1] * uu - N[..., 1:2] * v + N[..., 2:3] * nn
            im = np.zeros((h, w, 4))
            im[..., :3] = np.clip(iluminar(np.broadcast_to(np.asarray(color, float), (*A.shape, 3)), N, np.ones(A.shape), np.zeros(A.shape), material), 0, 255)
            im[..., 3] = np.where(hay, 255, 0)
            im[~hay, :3] = im[hay][:, :3].mean(0)
            y, x = np.where(hay)
            x0, x1, y0, y1 = x.min(), x.max() + 1, y.min(), y.max() + 1
            self.liso.caras.append(dict(c=self._p(c) + uu * ((x0 + x1) / 2 / w - 0.5) * an + v * ((y0 + y1) / 2 / h - 0.5) * al - self._eje, u=uu, v=v, ancho=(x1 - x0) / w * an, alto=(y1 - y0) / h * al, im=im[y0:y1, x0:x1].copy(), luz=False))
        return self

    def ala(self, eje, cortes, fondo, pinta, px=3.4, **material):
        """Un ala de sombrero o una visera: tiras planas que se doblan. @param eje 0, si se dobla de un lado a otro; 2, de delante atrás @param cortes (dónde, a qué altura) de una punta a otra
        @param fondo desde dónde hasta dónde va en la otra dirección @param pinta (x, z, si es por debajo) -> color y dónde lo hay"""
        f, mide = sum(fondo) / 2, fondo[1] - fondo[0]
        for (t0, y0), (t1, y1) in zip(cortes, cortes[1:]):
            d, e, t, y = t1 - t0, y1 - y0, (t0 + t1) / 2, (y0 + y1) / 2
            largo = math.hypot(d, e)
            if eje == 0:
                self.lamina((t, y, f), (-e, d, 0), largo + 0.12, mide, lambda a, b, abajo: pinta(t + a * d / largo, f - b, abajo), px, (0, 0, -1), True, **material)
            else:
                self.lamina((f, y, t), (0, d, -e), mide, largo + 0.12, lambda a, b, abajo: pinta(f + a, t - b * d / largo, abajo), px, (0, 0, -1), True, **material)
        return self

    def tira(self, puntos, lado, ancho, pinta, px=5.0, **material):
        """Una cinta que pasa por esos puntos. @param lado hacia dónde queda su anchura @param pinta (a lo ancho, de -1 a 1; a lo largo, de 0 a 1) -> color y dónde lo hay"""
        q = np.array(puntos, float)
        largos = np.linalg.norm(np.diff(q, axis=0), axis=1)
        for i, (a, b) in enumerate(zip(q, q[1:])):
            d = (b - a) / largos[i]
            w = unitario(np.array(lado, float) - d * (np.array(lado, float) @ d))
            desde, total = largos[:i].sum(), largos.sum()
            self.lamina((a + b) / 2, np.cross(d, w), largos[i] + 0.15, ancho, lambda x, y, detras: (lambda c, hay: (c * 1.25, hay))(*pinta(y / ancho * 2, (desde + largos[i] / 2 + x) / total)), px, w, True, **material)
        return self

    def posa(self, c, mira, ancho, alto, arriba=(0, 1, 0), aire=0.06, ladea=0.3, sobre=None, hasta=4.0):
        """Dónde poner una calcomanía para que quede pegada a la malla que ya está hecha y no se hunda en ninguna parte: prueba inclinaciones y se queda con la que menos aire deja.
        @param mira hacia dónde da, más o menos @param ladea lo que puede apartarse de ahí @param sobre la pieza en que se apoya, si no es la que se está haciendo @param hasta cuánto puede subir o bajar: lo que quede más lejos, como el ala de un gorro, no cuenta @return el centro y hacia dónde mira"""
        n = self._g @ unitario(mira)
        u, v = mirando(n, self._g @ np.array(arriba, float))
        o = self._p(c) - self._eje
        A, B = (q.ravel() for q in np.meshgrid(np.linspace(-1, 1, 13), np.linspace(-1, 1, 13)))
        dentro = np.hypot(A, B) <= 1
        A, B = A[dentro] * ancho * self._s / 2, B[dentro] * alto * self._s / 2
        P = o + A[:, None] * u + B[:, None] * v
        H = np.full(len(P), -4.0)
        for f in (self.piezas[sobre] if sobre else self.liso).caras:
            nf = np.cross(f["u"], f["v"])
            if abs(nf @ n) < 0.15 or np.linalg.norm(np.array(f["c"]) - o) > 9:
                continue
            h = (f["c"] - P) @ nf / (nf @ n)
            q = P + h[:, None] * n - f["c"]
            i, j = (((q @ np.array(f[k])) / f[m] + 0.5) * d for k, m, d in (("v", "alto", f["im"].shape[0]), ("u", "ancho", f["im"].shape[1])))
            ok = (i >= 0) & (j >= 0) & (i < f["im"].shape[0]) & (j < f["im"].shape[1]) & (np.abs(h) < hasta)
            ok[ok] = f["im"][i[ok].astype(int), j[ok].astype(int), 3] > 0
            H[ok] = np.maximum(H[ok], h[ok])
        mejor = min(((H - x * A - y * B).max(), x, y) for x in np.linspace(-ladea, ladea, 13) for y in np.linspace(-ladea, ladea, 13))
        return self._g.T @ (o + self._eje + n * (mejor[0] + aire) - self._o) / self._s, self._g.T @ unitario(n - mejor[1] * u - mejor[2] * v)

    def toca(self, parte, desde, hacia=(0, 0, 1)):
        """Dónde da en esa parte una línea recta que llega desde fuera, y hacia dónde mira la superficie ahí. Con las medidas de donde se esté trabajando."""
        o, d = self._p(desde), self._g @ unitario(hacia)
        t = _llega(_plano(o[None]), _plano(d[None]), 60.0, *self._listo(), self._usa({parte}))[0]
        p = o + d * max(t, 0)
        e = np.eye(3) * 0.3
        return self._g.T @ (p - self._o) / self._s, self._g.T @ unitario(self.distancia(p + e, {parte}) - self.distancia(p - e, {parte}))


# --- La cara --------------------------------------------------------------------------------------------------------------------------------
def _ojo(cual, s):
    """El dibujo de un ojo, con su párpado y su ceja. @param s 1 o -1: hacia qué lado queda la sien, visto de frente"""
    ancho, alto = FORMAS[cual]["ojo"][2:]
    rx, ry = ancho / 2, alto / 2
    iris = ((176, 84, 22), (54, 128, 206), (84, 156, 226), (92, 148, 62), (40, 40, 40), (122, 78, 48))[cual]
    lid = ((172, 96, 44), (132, 36, 44), (116, 178, 232), (98, 100, 116), (40, 34, 42), (246, 206, 190))[cual]
    # Hasta dónde baja el párpado, lo que se inclina hacia fuera, cuánto sube el de abajo y lo grande que es el iris.
    baja, cae, sube, gira = ((0.30, 0.55, 0.16, 0.60), (0.10, 0.06, 0.08, 0.64), (0.24, -0.16, 0.0, 0.66), (0.36, 0.28, 0.16, 0.62), (0.4, 0, 0, 0.6), (0.06, -0.10, 0.13, 0.60))[cual]

    def pinta(a, b):
        x, y = a * s, b + 0.35  # x, hacia la sien
        e = np.hypot(x / rx, y / ry)
        N = np.stack((a / rx * 0.7, y / ry * 0.55, np.sqrt(np.clip(1 - 0.7 * e * e, 0.1, 1))), -1)
        c = np.ones((*a.shape, 3)) * np.array((252, 250, 244), float) * (1 - 0.22 * suave(0.6, 1.0, e))[..., None]
        u, v = (x + 0.14 * rx) / (gira * rx), (y + 0.06 * ry) / (gira * 1.06 * ry)
        r = np.hypot(u, v)
        c = np.where((r < 1)[..., None], tonos(v, (-0.9, mezcla(iris, BLANCO, 0.42)), (0.0, iris), (0.9, oscuro(iris, 0.5))), c)
        c = np.where(((r < 1) & (r > 0.84))[..., None], np.array(oscuro(iris, 0.42), float), c)
        c = np.where((r < 0.60)[..., None], np.array((16, 12, 18), float), c)
        g = gira * rx
        c = np.where((np.hypot(a + 0.14 * s * rx + 0.34 * g, y - 0.30 * g) < 0.34 * g)[..., None], 255.0, c)
        c = np.where((np.hypot(a + 0.14 * s * rx - 0.42 * g, y + 0.52 * g) < 0.17 * g)[..., None], np.array((226, 238, 255), float), c)
        corte = ry * (1 - 2 * baja) + cae * x
        c = np.where((y > corte)[..., None], np.array(lid, float) * (1.0 + 0.22 * (y / ry))[..., None], c)
        c = np.where(((y > corte - 0.36) & (y <= corte))[..., None], np.array((30, 18, 24), float), c)  # las pestañas
        c = np.where((y < -ry * (1 - 2 * sube) + 0.05 * x * x)[..., None] & (sube > 0), np.array(lid, float) * 1.05, c)
        hay = e < 1
        borde = (e >= 1) & (np.hypot(x / (rx + 0.30), y / (ry + 0.30)) < 1)
        c = np.where(borde[..., None], np.array(NEGRO if cual == BUTIFARRA else oscuro(lid, 0.5), float), c)
        hay = hay | borde
        if cual in (TORREZNO, LOMO):  # el ceño
            ceja = corte + (0.55 if cual == LOMO else 0.75)
            dentro = (np.abs(y - ceja) < (0.34 if cual == LOMO else 0.42) - 0.07 * x) & (np.abs(x + 0.1) < rx + 0.35)
            c, hay = np.where(dentro[..., None], np.array((60, 28, 14) if cual == TORREZNO else (24, 24, 32), float), c), hay | dentro
        if cual == PANCETA:  # pestañas postizas
            for g in (14, 38, 62):
                q = math.radians(g)
                d, w = x * math.cos(q) + y * math.sin(q), np.abs(y * math.cos(q) - x * math.sin(q))
                largo = 1.0 / math.hypot(math.cos(q) / rx, math.sin(q) / ry)
                pelo = (d > largo - 0.1) & (d < largo + 1.15) & (w < 0.34 * (1.15 - (d - largo) * 0.6))
                c, hay = np.where(pelo[..., None], np.array((26, 18, 24), float), c), hay | pelo
        return c, hay, N

    return pinta


def _lente(s):
    """Un cristal de las gafas de sol, con su reflejo."""
    def pinta(a, b):
        x = a * s + 0.10 * b
        fuera = np.hypot(np.maximum(np.abs(x) - 1.25, 0) / 1.0, np.maximum(np.abs(b + 0.1) - (0.55 + 0.12 * x), 0) / 0.95)
        c = tonos(b, (-1.4, (74, 78, 110)), (0.0, (30, 28, 42)), (1.4, (16, 14, 20)))
        c[(np.abs(a + 0.6 * b + 0.75) < 0.30) | (np.abs(a + 0.6 * b + 0.05) < 0.13)] = (190, 204, 238)
        c[fuera > 0.72] = (14, 12, 18)
        return c, fuera < 1
    return pinta


def _mirada(m, cual):
    """Los ojos, pegados a la cabeza y vueltos hacia los lados: desde la grada se les ve de perfil."""
    x, y, ancho, alto = FORMAS[cual]["ojo"]
    for s in (1, -1):
        p, n = m.toca("cabeza", (s * x, y, -20))
        n = unitario(unitario(n) * (1, 0.5, 1))
        if cual == SECRETO:
            p, n = m.posa(p, n, 4.2, 2.8)
            m.lamina(p + n * 0.15, n, 4.7, 3.4, _lente(-s), px=6.0, brillo=0.5, fino=10)
            q, _ = m.toca("cabeza", (s * 20, y + 0.5, -1.6), (-s, 0, 0))  # la patilla
            a, b = p + n * 0.15 + np.array((s * 1.9, 0.5, 1.2)), q + (s * 0.45, 0, 1.2)
            m.lamina((a + b) / 2, (s, 0, -0.12), np.linalg.norm(b - a) + 0.3, 0.62, lambda u, v: ((20, 18, 24), True), px=5.0)
        else:
            p, n = m.posa(p, n, ancho + 0.5, alto + 0.5)
            m.lamina(p, n, ancho + 2.6, alto + 2.6, _ojo(cual, -s), px=6.0, brillo=0.25, fino=14)
    if cual == SECRETO:
        m.lamina((0, y + 0.45, p[2] - 1.0), (0, 0.1, -1), 2.2, 0.6, lambda u, v: ((20, 18, 24), np.abs(v - 0.12 + 0.12 * u * u) < 0.24), px=6.0)


#: La boca: lo baja que está en el medio, en la comisura de un lado y en la del otro, y hasta qué ángulo llega, a cada lado.
BOCAS = ((-4.3, -4.7, -4.7, 60, 60), (-4.3, -2.6, -2.6, 62, 62), (-4.9, -3.5, -3.5, 46, 46), (-4.2, -4.5, -4.5, 58, 58), (-3.7, -2.1, -3.7, 66, 44), (-4.8, -2.9, -2.9, 62, 62))


def _al_ruedo(m, grados, y):
    """El punto de la cabeza que queda en esa dirección, desde el morro, a esa altura; y hacia dónde mira."""
    d = np.array((math.sin(math.radians(grados)), 0, -math.cos(math.radians(grados))))
    return m.toca("cabeza", np.array((0, y, -1.5)) + d * 16, -d)


def _boca(m, cual):
    medio, una, otra, a, b = BOCAS[cual]
    linea = [_al_ruedo(m, g, medio + ((una if g > 0 else otra) - medio) * (abs(g) / (a if g > 0 else b)) ** 2)[0] for g in np.linspace(-b, a, 11)]
    m.quita(m.curva(linea, 0.30), 0.3, "cabeza")
    m.tinta(m.curva(linea, 0.40), "boca", "cabeza")


def _lengua(a, b):
    hay = (np.abs(a) < 0.95) & (b > -0.55) | (np.hypot(a / 0.95, (b + 0.55) / 0.95) < 1)
    c = np.ones((*a.shape, 3)) * np.array((255, 132, 148), float) * (1.55 + 0.10 * b)[..., None]
    return np.where((np.abs(a) < 0.16)[..., None] & (b > -0.9)[..., None], np.array((232, 84, 108), float), c), hay


def _colmillo(s):
    """Un colmillo que sube de la boca, curvado hacia fuera."""
    def pinta(a, b):
        x, t = a * s, (b + 1.0) / 2.0
        d = np.abs(x + 0.30 - 0.60 * t * t) / (0.78 * np.sqrt(np.clip(1.05 - t, 0.02, 1)) * suave(-0.12, 0.22, t) + 0.02)
        c = tonos(t, (0.0, (255, 214, 150)), (0.35, (255, 250, 232)), (1.0, (255, 255, 255))) * 1.35
        return np.where((d > 0.74)[..., None], np.array((170, 124, 70), float), c), (d < 1) & (t < 1.04)
    return pinta


def _labios(s):
    """Medio morrito pintado, del centro a la comisura."""
    def pinta(a, b):
        x = a * s + 1.3
        y = b - 0.06 * x * x
        arriba = np.where(x < 0.62, 0.62 + 0.55 * (x / 0.62), 1.17 * np.sqrt(np.clip(1 - ((x - 0.62) / 1.9) ** 2, 0, 1)))
        abajo = -1.30 * np.sqrt(np.clip(1 - (x / 2.45) ** 2, 0, 1))
        c = tonos(y, (-1.3, (150, 8, 40)), (-0.6, (226, 28, 66)), (0.0, (196, 16, 50)), (0.5, (236, 44, 80)), (1.2, (206, 22, 58)))
        c = np.where((np.hypot((x - 0.75) / 0.62, (y + 0.58) / 0.26) < 1)[..., None], np.array((255, 176, 196), float), c)
        c = np.where((np.abs(y) < 0.14)[..., None], np.array((96, 6, 28), float), c)
        return c, (x > -0.1) & (y < arriba) & (y > abajo)
    return pinta


def _morritos(m, cual):
    """Lo que asoma de la boca: se pone cuando ya está la malla de la cabeza."""
    if cual == TORREZNO:
        for s in (1, -1):
            p, _ = _al_ruedo(m, s * 31, -3.4)
            p, n = m.posa(p, (s * 0.42, 0, -0.9), 1.0, 1.4)
            m.lamina(p, n, 2.2, 2.2, _colmillo(-s), px=6.0, brillo=0.2)
    elif cual == BUTIFARRA:
        p, n = _al_ruedo(m, 30, -5.0)
        p, n = m.posa(p - (0, 0.5, 0), n * (1, 0.4, 1), 1.6, 1.8)
        m.lamina(p, n, 2.1, 3.0, _lengua, px=6.0, brillo=0.35, fino=10)
    elif cual == PANCETA:
        z = _al_ruedo(m, 0, -5.0)[0][2] - 0.8
        for s in (1, -1):
            n = unitario((s * 0.45, -0.10, -0.89))
            u = np.array((s * 0.89, 0, 0.45))
            m.lamina(np.array((0, -4.75, z)) + u * 1.27, n, 2.7, 3.0, _labios(-s), px=6.0, brillo=0.3, fino=10)


# --- Lo que llevan puesto ---------------------------------------------------------------------------------------------------------------------
#: Por dónde va la barretina, desde el centro del cráneo, y lo gorda que es.
BARRETINA = [(0.1, 2.4, -0.5), (0.0, 4.6, 0.0), (-0.5, 7.0, 1.6), (-2.2, 8.0, 4.4), (-4.2, 6.2, 6.4), (-5.1, 2.9, 6.9)], (5.35, 5.2, 4.4, 3.2, 2.4, 0.5)


def _cenido(m, cual):
    """La gorra y el casquete de aviador: van ceñidos, así que son parte de la escultura de la cabeza. Se ponen antes que el cráneo, para recortarlos sin morderlo."""
    if cual == LOMO:
        m.pon(m.bola((0, 1.4, 0.2), (5.6, 4.7, 5.5)), "gorra", 0, "cabeza")
        m.quita(m.bloque((0, -7.1, 0), (9, 10, 9), 0, giro(x=2)), 0, "cabeza")
    if cual == SALCHICHON:
        m.pon(m.bola((0, 0.5, 0.7), (5.7, 5.4, 5.8)), "casquete", 0, "cabeza")
        m.quita(m.bloque(np.array((0, 1.5, -2.4)) + giro(x=-32) @ (0, 0, -10.0), (10, 10, 10), 0, giro(x=-32)), 0, "cabeza")
        m.pon(m.aro((0, -0.5, -1.2), 5.15, 0.75, giro(x=-32) @ giro(x=90)), "borrego", 0, "cabeza")


def _al_cuello(m, cual):
    """Lo que llevan entre la cabeza y el paño, en la escultura del cuerpo."""
    if cual == SALCHICHON:
        m.pon(m.aro((0, 9.4, -3.9), 4.7, 1.35, giro(x=78)), "bufanda", 0.3, "cuerpo")
    elif cual == BUTIFARRA:
        m.pon(m.aro((0, 10.4, -4.2), 5.5, 1.25, giro(x=78)), "panuelo", 0.3, "cuerpo")
    elif cual == LOMO:
        m.pon(m.aro((0, 12.0, -3.9), 6.9, 0.85, giro(x=70)), "cadena", 0.1, "cuerpo")
    elif cual == PANCETA:
        g = giro(x=76)
        m.pon([q for a in np.radians(np.arange(0, 360, 22.5)) for q in m.bola(np.array((0, 11.0, -4.2)) + g @ (6.6 * math.cos(a), 0, 6.3 * math.sin(a)), 1.3)], "perla", 0, "cuerpo")


def _sombra(x, z, rx, rz, cuanto=0.5):
    """Lo que oscurece la copa el ala que la rodea."""
    return 1 - cuanto * suave(1.35, 1.0, np.hypot(x / rx, z / rz))


def _paja(x, z):
    """Trenza de paja, en redondo."""
    r, a = np.hypot(x, z), np.arctan2(x, z)
    t = np.sin(r * 5.2) * 0.5 + np.sin(a * 46 + np.floor(r * 0.83) * 1.7) * 0.28
    return np.array(PAJA, float) * (1.0 + 0.13 * t)[..., None]


def _flor(a, b):
    """Una margarita con su hoja."""
    r, g = np.hypot(a, b), np.arctan2(b, a)
    petalo = 1.85 + 0.45 * np.cos(g * 7)
    hoja = np.hypot((a - 1.5 + 0.3 * b) / 0.8, (b + 1.7) / 1.1) < 1
    c = np.where(hoja[..., None], np.array((92, 150, 74), float), 0)
    c = np.where((r < petalo)[..., None], np.array((255, 250, 252), float) * (1 - 0.22 * suave(0.0, -1.0, np.cos(g * 7)) * suave(0.8, 1.4, r))[..., None], c)
    c = np.where((r < 0.86)[..., None], np.array((250, 190, 52), float) * (1.05 - 0.2 * r)[..., None], c)
    return c, hoja | (r < petalo)


def _gorro(m, cual):
    """Lo que va encima de la cabeza, sin escultura: con una cuenta para cada dibujo. Se llama con las medidas desde el centro del cráneo."""
    if cual == TORREZNO:
        m.funda("banda", [(0, 4.5, 0.0), (0, 3.5, -0.1), (0, 2.3, -0.3)], 10, (0.06, 0.94), puntas="", arriba=(0, 0, -1), desde=18, px=m.px * 1.2)
        for k, (x, y, z, ancho, largo, h, *g) in enumerate(((0.0, 4.3, -2.6, 0.90, 1.25, 2.1, -30, 12, 4), (-0.15, 4.7, -0.8, 1.05, 1.35, 3.1, -10, -16, -5), (0.15, 4.5, 1.2, 1.0, 1.35, 2.7, 13, 15, 6), (0.0, 3.5, 3.0, 0.85, 1.2, 2.1, 36, -12, -4))):
            def frito(x, y, z):
                # Cada trozo, un torreznito: magro, tocino y corteza.
                v = y / h + 0.10 * np.sin(x * 2 + z * 1.7 + k)
                c = tonos(v, (0.0, (168, 78, 44)), (0.22, (196, 102, 58)), (0.30, (255, 228, 180)), (0.48, (255, 222, 164)), (0.56, (214, 128, 60)), (1.0, (236, 164, 72)))
                return c * (1.0 + 0.35 * ruido(np.stack((x + k * 9, y, z), -1), 0.7, 2, 81))[..., None]
            ladea, echa = ((0.35, -0.2), (-0.25, 0.3), (0.3, 0.25), (-0.3, -0.15))[k]
            with m.en((x, y, z), giro(*g)):
                m.torno(((1.0, -0.3), (0.86, h)), 4, frito, desde=45, aplasta=(ancho / 0.853, largo / 0.853), px=m.px * 1.35, brillo=0.25, mueve=lambda i, x, y, z: (x * (1 + 0.12 * i * (z > 0)), y + i * (ladea * x + echa * z), z))
        rojo = np.array(CALLES[TORREZNO], float)
        cinta = lambda w, t: (rojo * (0.80 + 0.30 * (np.abs(w) > 0.55) + 0.14 * np.sin(t * 9))[..., None], t < 1 - 0.16 * (1 - np.abs(w)))
        m.tira([(0.4, 3.5, 3.9), (1.5, 5.1, 6.3), (1.9, 4.3, 9.2)], (0.35, 1, 0.1), 1.35, cinta)
        m.tira([(-0.2, 3.4, 3.9), (-0.9, 3.9, 8.0)], (0.2, 1, 0.1), 1.25, cinta)
    elif cual == SALCHICHON:
        for s in (1, -1):
            with m.en((s * 2.05, 4.0, -3.5), giro(y=-s * 12) @ giro(x=-62)):
                def gafa(x, y, z):
                    r = np.hypot(x, z)
                    vidrio = tonos(z, (-1.3, (186, 232, 255)), (0.2, CRISTAL), (1.4, (64, 130, 196)))
                    vidrio = np.where((np.abs(x + z * 0.6 + 0.35) < 0.24)[..., None], 255.0, vidrio)
                    aro = np.array(LATON, float) * (1.1 - 0.25 * (r > 1.62))[..., None]
                    return np.where(((r < 1.28) & (y > 0.5))[..., None], vidrio, aro)
                m.torno(((1.95, -0.5), (1.8, 0.75)), 8, gafa, desde=22.5, px=m.px * 1.4, brillo=0.35, fino=10)
    elif cual == PANCETA:
        with m.en((0.2, 4.2, 0.3), giro(x=9, z=-8)):
            def ala(x, z, abajo):
                e = np.hypot(x, z)
                c = _paja(x, z) * (1.5 if abajo else 1.0)
                return c * _sombra(x, z, 4.5, 4.5, 0.4)[..., None] * np.where(e > 7.2, 0.80, 1.0)[..., None], e < 7.75 + 0.12 * np.sin(np.arctan2(x, z) * 9)
            m.ala(0, ((-7.9, -1.7), (-4.3, -0.15), (4.3, -0.15), (7.9, -1.7)), (-7.9, 7.9), ala, px=2.9)
            def copa(x, y, z):
                c = np.array(mezcla(PAJA, BLANCO, 0.15), float) * (1 + 0.09 * np.sin(y * 5.2) + 0.06 * np.sin(np.arctan2(x, z) * 40))[..., None]
                return np.where((y < 1.35)[..., None], np.array(CINTA, float) * (1.0 - 0.25 * (y < 0.25) - 0.15 * (y > 1.15))[..., None], c)
            m.torno(((4.35, 0.08), (3.85, 3.0)), 10, copa, px=m.px)
            m.lamina((-1.5, 2.1, -4.75), (-0.22, 0.42, -0.88), 4.9, 4.9, _flor, px=5.5)
            lazo = lambda w, t: (np.array(CINTA, float) * (0.9 + 0.2 * np.abs(w))[..., None], t < 1 - 0.2 * (1 - np.abs(w)))
            m.tira([(0.6, 0.8, 4.3), (1.4, 0.0, 6.6), (1.6, -2.0, 8.4)], (1, 0, 0), 1.7, lazo)
    elif cual == LOMO:
        verde = np.array(CALLES[LOMO], float)
        with m.en((0, 2.3, 3.6), giro(x=-24)):
            def visera(x, z, abajo):
                e = np.hypot(x / 4.3, z / 5.0)
                return verde * (0.62 if abajo else 0.9) * (1 - 0.3 * (np.abs(e - 0.86) < 0.045) - 0.4 * suave(1.6, 0.6, z))[..., None], (e < 1) & (z > 0)
            m.ala(0, ((-4.4, -0.9), (-1.8, 0.15), (1.8, 0.15), (4.4, -0.9)), (0.0, 5.1), visera, px=4.0)
        with m.en((0, 6.0, 0.2)):
            m.torno(((0.85, -0.2), (0.6, 0.45)), 5, lambda x, y, z: np.ones((*x.shape, 3)) * np.array((240, 244, 240), float))
    elif cual == SECRETO:
        fieltro = lambda x, z: np.array(FIELTRO, float) * (0.98 + 0.14 * ruido(np.stack((x, z, x * 0), -1), 0.8, 2, 85))[..., None]
        with m.en((-0.3, 3.5, -0.4), giro(x=4, z=6)):
            def ala(x, z, abajo):
                e = np.hypot(x / 6.9, z / 7.3)
                return fieltro(x, z) * (0.72 if abajo else 1.1) * _sombra(x, z, 4.3, 4.8)[..., None] * np.where(np.abs(e - 0.93) < 0.03, 0.7, 1.0)[..., None], e < 1
            m.ala(2, ((-7.4, -0.9), (-4.4, -0.1), (3.8, 0.1), (7.4, 1.8)), (-7.0, 7.0), ala, px=3.2)
            def copa(x, y, z):
                c = fieltro(x + y, z) * (1.05 + 0.10 * y / 4)[..., None]
                cinta = np.array(CALLES[SECRETO], float) * (1.0 - 0.3 * (y < 0.3) - 0.2 * (y > 1.25))[..., None]
                cinta = np.where(((np.abs(z) < 0.9) & (x > 3))[..., None], np.array(oscuro(CALLES[SECRETO], 0.75), float), cinta)
                c = np.where((y < 1.5)[..., None], cinta, c)
                return c * np.where((y > 3.0) & (np.abs(x) < 0.5), 0.72, 1.0)[..., None]
            m.torno(((4.2, 0.26), (3.75, 4.3)), 8, copa, "partida", (1.0, 1.14), px=m.px * 1.45, mueve=lambda i, x, y, z: (x * (0.84 if i and z < -1 else 1), y - (0.9 if abs(x) < 0.5 else 0.25 * (z < 0)) if i else y + 0.024 * z, z))
    elif cual == BUTIFARRA:
        m.cuerno(*BARRETINA, "barretina", 8, (0, 0.18, 0.44, 0.70, 1.0), parte="gorro", arriba=(0, 0, 1), desde=22.5, aplasta=(0.98, 1.06))
        # El forro: una cara a ras del borde, para que desde abajo no se vea hueca.
        m.lamina((-0.05, 2.85, -0.42), (0.03, -0.983, -0.183), 11.8, 12.3, lambda a, b: ((34, 26, 30), np.max([a / 5.8 * math.cos(t) + b / 6.05 * math.sin(t) for t in np.radians(range(0, 360, 45))], 0) < 0.924), px=3.0, arriba=(0, 0, 1))


def _de_tela(m, cual):
    """Lo que ondea detrás del cuello y el cuello subido de la gabardina. Va en la pieza del cuerpo."""
    if cual in (SALCHICHON, BUTIFARRA):
        color = np.array(CALLES[cual], float)
        if cual == SALCHICHON:  # la bufanda, al viento
            tela = lambda w, t: (np.where((np.abs(t - 0.80) < 0.07)[..., None], np.array(CREMA, float), color * (0.84 + 0.22 * np.sin(w * 5) ** 2)[..., None]), (t < 0.9) | (np.abs(np.sin(w * 8.5)) > 0.35))
            m.tira([(2.6, 13.0, -3.9), (4.4, 15.0, -1.2), (5.3, 14.5, 2.4)], (0.45, 1, 0.1), 2.4, tela)
            m.tira([(2.2, 13.6, -3.9), (3.4, 16.4, -2.0), (4.2, 17.0, 0.6)], (0.5, 1, 0), 2.0, tela)
        else:  # las dos puntas del pañuelo y su nudo, en la nuca
            for s in (1, -1):
                m.tira([(s * 0.2, 16.5, -4.7), (s * 3.1, 17.3, -1.1)], (s * 0.75, -0.55, -0.4), 2.5, lambda w, t: (color * (0.58 + 0.10 * t + 0.10 * np.cos(w * 5))[..., None], np.abs(w) < np.minimum(0.4 + 1.3 * t, 3.2 * (1.03 - t))))
            m.lamina((0, 17.0, -4.2), (0, 0.72, 0.7), 2.3, 1.9, lambda a, b: (color * (0.95 - 0.35 * np.hypot(a / 1.15, b / 0.95) ** 2)[..., None], np.hypot(a / 1.15, b / 0.95) < 1))
    elif cual == SECRETO:
        pano, hilo = np.array((200, 168, 118), float), np.array((146, 112, 70), float)
        a = np.radians(np.linspace(-26, 206, 7))
        g = giro(x=90 - 12)
        o = np.array((0, 11.6, -2.4))
        anillo = lambda r, h: np.array([o + g @ (math.cos(t) * r, 0, 0) + np.array((0, 1, 0)) * math.sin(t) * r + np.array((0, 0, -1)) * h * (1 if -0.1 < t < 3.3 else 0.62) for t in a])
        M = np.stack((anillo(4.9, 0.0), anillo(6.3, 3.3)))
        N = np.stack([np.array([(math.cos(t), math.sin(t), 0.35) for t in a])] * 2)
        for fuera in (1, -1):
            tinte = (lambda x, y, z: np.where((z < -4.9)[..., None], hilo, pano * (0.95 + 0.1 * ruido(np.stack((x, y, z), -1), 1, 2, 88))[..., None])) if fuera > 0 else (lambda x, y, z: np.ones((*x.shape, 3)) * pano * 0.62)
            m._malla(M, N * fuera, False, False, False, m.a_mano(tinte))


def _bulto_del_gorro(m, cual):
    """Por dónde andan la copa y el ala, para que den sombra a la cara y para no dibujar lo que tapan."""
    if cual == PANCETA:
        m.pon(m.disco((0.2, 5.6, 0.4), 4.0, 1.5, 0, giro(x=9, z=-8)) + m.disco((0.2, 4.0, 0.3), 7.6, 0.2, 0, giro(x=9, z=-8)), "gafas", 0, "gorro")
    elif cual == SECRETO:
        m.pon(m.disco((-0.3, 5.5, -0.3), 4.1, 2.0, 0, giro(x=4, z=6)) + m.disco((-0.3, 3.4, -0.4), 6.9, 0.2, 0, giro(x=4, z=6)), "gafas", 0, "gorro")
    elif cual == BUTIFARRA:
        m.pon(m.tubo(BARRETINA[0][:3], BARRETINA[1][:3]), "barretina", 0, "gorro")
    elif cual == TORREZNO:
        rx, ry, rz = np.array(FORMAS[cual]["cabeza"][0]) + 0.6
        m.pon(m.bola((0, 0, 0), (rx, ry, rz)) + m.bola((0, 1.4, -1.5), (rx * 0.85, 4.3, 4.5)), "cinta", 0, "banda")


# --- El barro -----------------------------------------------------------------------------------------------------------------------------------
#: Los pegotes, los mismos para los seis. En el cuerpo: lado, grados desde el lomo, por dónde del tronco (0, el pecho; 1, la grupa), ancho, alto y cuántos chorretones.
BARRO_CUERPO = ((1, 114, 0.56, 7.4, 4.4, 3), (-1, 112, 0.54, 7.2, 4.6, 2), (1, 56, 0.86, 4.2, 3.5, 1), (-1, 63, 0.84, 3.8, 3.7, 2), (1, 50, 0.29, 3.9, 3.3, 1), (-1, 44, 0.31, 3.5, 3.4, 1), (1, 99, 0.72, 2.9, 2.5, 1), (-1, 96, 0.40, 2.7, 2.4, 1), (1, 27, 0.42, 2.2, 1.9, 0),
                (-1, 24, 0.68, 2.4, 2.0, 0), (1, 180, 0.52, 4.2, 5.0, 0))
#: En la cabeza: grados desde el morro, altura desde el centro del cráneo, ancho, alto y chorretones.
BARRO_CABEZA = ((74, -2.0, 4.2, 3.5, 1), (-80, -1.6, 3.8, 3.7, 2), (-44, -3.9, 2.6, 2.0, 1), (108, 0.9, 2.2, 1.9, 0), (-112, -3.4, 2.4, 2.0, 0), (100, -4.2, 2.2, 1.8, 0))


def _pegote(semilla, ancho, alto, chorros):
    """Un pegote de barro, espeso y mojado, con sus gotas."""
    azar = np.random.default_rng(semilla)
    f, x0 = azar.uniform(0, 6.28, 3), np.linspace(-0.55, 0.55, chorros) * ancho / 2 + azar.uniform(-0.2, 0.2, chorros) if chorros else ()
    largos = azar.uniform(0.75, 1.15, chorros)
    gotas = [(math.cos(q) * r, math.sin(q) * r, g) for q, r, g in zip(azar.uniform(0, 6.28, 4), azar.uniform(0.98, 1.12, 4), azar.uniform(0.28, 0.44, 4))]

    def grueso(a, b):
        u, v = a / ancho * 2.35, b / alto * 2.35
        q = np.arctan2(v, u)
        g = 0.90 + 0.11 * np.sin(3 * q + f[0]) + 0.07 * np.sin(5 * q + f[1]) + 0.03 * np.sin(8 * q + f[2]) - np.hypot(u, v)
        for x, l in zip(x0, largos):
            g = np.maximum(g, 0.5 * (1 - np.hypot((a - x) / 0.55, np.maximum(-b - alto / 2 * l, 0) / 0.55)) * (b < 0))
        for x, y, r in gotas:
            g = np.maximum(g, 0.5 * (1 - np.hypot(u - x, v - y) * min(ancho, alto) / 2.35 / r))
        return g

    def pinta(a, b):
        g, e = grueso(a, b), 0.2
        d = [suave(0.0, 0.34, grueso(a + x, b + y)) - suave(0.0, 0.34, grueso(a - x, b - y)) for x, y in ((e, 0), (0, e))]
        N = np.stack((-d[0] * 0.5, -d[1] * 0.5, np.ones_like(a)), -1)
        N /= np.linalg.norm(N, axis=-1, keepdims=True)
        c = tonos(ruido(np.stack((a + semilla * 7, b, a * 0), -1), 1.1, 2, 97) + 0.4 * np.clip(g, 0, 0.5), (0.25, (104, 66, 38)), (0.6, (134, 88, 50)), (1.05, (164, 112, 66)))
        return c * (0.70 + 0.28 * suave(0.0, 0.14, g))[..., None], g > 0, N

    return pinta


def _barro(m, cual):
    f = FORMAS[cual]
    z0, z1 = f["tronco"][0][0][2] - f["tronco"][0][1][2], max(c[2] + r[2] for c, r, _ in f["tronco"])
    mojado = dict(px=4.0, brillo=0.2, fino=7)
    m.pieza("barro_cuerpo", m.ejes["cuerpo"])
    for i, (s, g, t, ancho, alto, n) in enumerate(BARRO_CUERPO):
        d = np.array((s * math.sin(math.radians(g)), math.cos(math.radians(g)), 0))
        arriba = (0, 1, 0) if 20 < g < 160 else (0, 0, -1)
        p, h = m.toca("cuerpo", np.array((0, f["pano"][2], z0 + (z1 - z0) * t)) + d * 20, -d)
        p, h = m.posa(p, h, ancho * 0.9, alto * 0.9, arriba, sobre="cuerpo")
        m.lamina(p, h, ancho, alto * (1.35 if n else 1.0), _pegote(i + 1, ancho, alto, n), arriba=arriba, **mojado)
    for s in (1, -1):  # la grupa
        p, h = m.toca("cuerpo", (s * 2.6 + 8 * s, f["cola"][1] - 2.6, 24), (-0.42 * s, 0, -1))
        p, h = m.posa(p, h, 3.4, 3.2, sobre="cuerpo")
        m.lamina(p, h, 4.4, 5.0, _pegote(20 + s, 4.4, 3.8, 2), **mojado)
    m.pieza("barro_cabeza", m.ejes["cabeza"])
    with m.en(f["craneo"]):
        for i, (g, y, ancho, alto, n) in enumerate(BARRO_CABEZA):
            p, h = _al_ruedo(m, g, y)
            p, h = m.posa(p, h, ancho * 0.9, alto * 0.9, sobre="cabeza", hasta=1.4)
            m.lamina(p, h, ancho, alto * (1.35 if n else 1.0), _pegote(40 + i, ancho, alto, n), **mojado)
        p, h = m.toca("cabeza", (-1.5, -2.9, -20))  # en todo el hocico
        p, h = m.posa(p, h, 1.7, 1.35, sobre="cabeza", hasta=1.4)
        m.lamina(p, h, 1.9, 1.5, _pegote(69, 1.9, 1.5, 0), **mojado)


# --- La escultura entera ------------------------------------------------------------------------------------------------------------------------
def esculpir(px=3.0, cual=0):
    px *= 0.975 if cual == PANCETA else 1  # es la más gorda: así no gasta más dibujo que los demás
    m, f = _Talla(PALETA, px), FORMAS[cual]
    eje = {h: np.array(e, float) for h, (_, e) in huesos(cual).items()}
    piel, cara, casco = f"piel{cual}", f"cara{cual}", f"casco{cual}"
    for c, r, k in f["tronco"]:
        m.pon(m.bola(c, r), f"cuerpo{cual}", k, "cuerpo")
    _al_cuello(m, cual)
    patas = []
    for k, s in ((0, 1), (1, -1)):
        for i, (alto, bajo, ancho) in enumerate((("brazo", "antebrazo", (0.95, 1.15, 1.05)), ("muslo", "pierna", (0.95, 1.20, 1.20)))):
            a, b, c = (np.array((s * x, y, z)) for x, y, z in f[alto])
            patas.append((f"{alto}{k}", f"{bajo}{k}", a, b + (0, 0, (c[2] - b[2]) * 0.4), c, f["gordo"][i], ancho))
    for alto, bajo, a, b, c, (g0, g1, g2), ancho in patas:
        # Los huesos van algo doblados, para que el pie tenga recorrido. La rodilla es una bola: así no se abre ni asoma al plegarse.
        m.pon(m.bola(a + (0, -0.9, 0.1), np.array(ancho) * g0), piel, 0, alto)
        m.pon(m.tubo([a, b], (g0 * 0.9, g1)), piel, 1.2, alto)
        m.pon(m.tubo([b, c + (0, g2 - 0.55, 0)], (g1, g2)), f"pata{cual}", 0, bajo)
        m.pon(m.disco(c, g2 * 1.14, 0.9, 0.25), casco, 0.15, bajo)
        m.tinta(m.disco(c, g2 * 1.5, 0.95), casco, bajo)
        m.tinta(m.bloque(c + (0, 0, -g2 * 1.2), (0.24, 1.0, 1.0), 0.1), f"raja{cual}", bajo)  # la pezuña, partida
        if cual == LOMO:  # muñequeras
            m.tinta(m.disco(c + (0, 2.3, 0), 3.4, 0.75), "gorra", bajo)
    # --- La cabeza ------------------------------------------------------------------------------------------------------------------------
    craneo, moflete, gordo = f["cabeza"]
    r0, r1, largo, ancho, abre = f["morro"]
    with m.en(f["craneo"]):
        _cenido(m, cual)
        m.pon(m.bola((0, 0, 0), craneo), cara, 0, "cabeza")
        if cual not in (LOMO, SALCHICHON):
            m.pon(m.bola((0, 1.4, -1.5), (craneo[0] * 0.84, 3.6, 3.8)), cara, 2, "cabeza")
        for s in (1, -1):
            m.pon(m.bola((s * moflete[0], *moflete[1:]), gordo), cara, 1.4 if cual in (LOMO, SALCHICHON) else 2, "cabeza")
        m.pon(m.bola(*f["quijada"]), cara, 1.4, "cabeza")
        m.pon(m.tubo([(0, -1.4, -2.6), (0, -1.5, -largo + 2.0)], (r0, r1)), cara, 1.6, "cabeza")
        _boca(m, cual)
        m.pon([q for x in (-abre, abre) for q in m.disco((x, -1.5, -largo - 0.5), ancho, 0.85, 0.7, giro(x=84))], f"hocico{cual}", 0.5, "cabeza")
        for s in (1, -1):
            m.quita(m.bola((s * ancho * 0.46, -1.4, -largo - 1.6), (ancho * 0.25, ancho * 0.38, 0.8)), 0.3, "cabeza")
            m.tinta(m.bola((s * ancho * 0.46, -1.4, -largo - 1.5), (ancho * 0.29, ancho * 0.43, 1.0)), "agujero", "cabeza")
        _bulto_del_gorro(m, cual)
    # --- Las mallas -----------------------------------------------------------------------------------------------------------------------
    z0, z1, *_ = f["pano"]
    m.pieza("cuerpo", eje["cuerpo"])
    m.tapan, m.detalle = (("cabeza", 2.0),), lambda c: px * (1.25 if z0 - 0.6 < c[2] < z1 + 0.6 and c[1] > 6 else 1.15 if c[2] < -2.6 and c[1] > 9 else 0.85)
    fin, y = max(c[2] + r[2] for c, r, _ in f["tronco"]), [c[1] for c, _, _ in f["tronco"]]
    m.funda("cuerpo", [(0, y[0] + 0.4, -7.2), (0, y[0], -2), (0, y[1], 2.6), (0, y[-1], fin)], 12, (0.12, 0.28, 0.44, 0.6, 0.76, 0.89, 0.965), puntas="ab")
    m.tapan, m.detalle = (), None
    _de_tela(m, cual)
    m.pieza("cabeza", eje["cabeza"])
    m.tapan, m.detalle = (("cuerpo", 2.0), ("gorro", 0.6)), lambda c: px * (1.4 if c[2] < f["craneo"][2] - 2.5 else 0.9)
    with m.en(f["craneo"]):
        m.funda("cabeza", [(0, 0.2, 5.4), (0, 0, 0), (0, -1.0, -4), (0, -1.5, -largo - 1.35)], 12, (0.07, 0.24, 0.43, 0.60, 0.70, 0.86, 0.975), puntas="ab")
        m.tapan, m.detalle = (), None
        _mirada(m, cual)
        _morritos(m, cual)
        _gorro(m, cual)
        for k, s in ((0, 1), (1, -1)):
            m.pieza(f"oreja{k}", eje[f"oreja{k}"])
            a, b, c, anchos, mira = OREJAS[cual]
            lado = np.array((s, 1, 1))
            m.cuerno([a * lado, b * lado, c * lado], anchos, f"oreja{cual}", 4, 4, puntas="b", aplasta=(1.0, 0.30), arriba=np.array(mira) * lado, px=px * 1.5)
    for alto, bajo, a, q, c, (_, g1, _), _ in patas:
        m.tapan = (("cuerpo", 0.8),)
        m.pieza(alto, eje[alto])
        m.funda(alto, [a + (0, 2.2, 0), a + (0, -1.1, 0), q + (0, -0.35, 0)], 7, (0, 0.5, 1), puntas="", arriba=(0, 0, -1), desde=64.3, px=px * 0.85)
        m.tapan = ()
        m.pieza(bajo, eje[bajo])
        m.funda(bajo, [(c[0], q[1] + g1 * 0.74, c[2]), q, c + (0, 0.9, 0), c + (0, -0.84, 0)], 7, (0, 1 / 3, 1), puntas="ab", arriba=(0, 0, -1), desde=64.3)
    m.pieza("cola", eje["cola"])
    q = [(0, 0, -1.0)] + [(1.05 * math.sin(a), 1.05 * (1 - math.cos(a)) - 0.3, 0.5 + 0.40 * a) for a in np.radians((10, 85, 160, 235, 310, 385, 460))]
    m.cuerno([eje["cola"] + p for p in q], (0.90, 0.84, 0.76, 0.70, 0.64, 0.56, 0.48, 0.3), f"rabo{cual}", 3, 8, puntas="b", px=px * 1.3)
    _barro(m, cual)
    return m


# --- Cómo se mueven --------------------------------------------------------------------------------------------------------------------------------
#: El aire de cada uno. bota: lo que sube y baja; mece: lo que menea la grupa; testa: lo alta que lleva la cabeza, en grados; tarda: lo que dura su rato de reposo; paso: lo larga que es su zancada.
AIRE = (dict(bota=1.0, mece=0.8, testa=-5, tarda=6.0, paso=1.0), dict(bota=0.8, mece=1.1, testa=2, tarda=6.8, paso=0.88), dict(bota=1.1, mece=1.9, testa=5, tarda=7.2, paso=0.94), dict(bota=0.9, mece=1.3, testa=-2, tarda=7.6, paso=1.0), dict(bota=0.7, mece=0.6, testa=-3, tarda=6.4, paso=1.1), dict(bota=1.2, mece=1.4, testa=4, tarda=5.6, paso=0.96))


def _vuelve(d, hacia, grados):
    """Cuánto hay que girar (x, y, z) para llevar una dirección hacia otra. @param grados negativos, si se aparta"""
    e = np.cross(d, hacia)
    return e / max(np.linalg.norm(e), 1e-6) * grados


def _ejes_de_oreja(cual, k):
    """Hacia dónde cae esa oreja y, por cada grado, el giro que la levanta o la deja caer y el que la echa atrás."""
    a, _, c, *_ = OREJAS[cual]
    lado = np.array(((1, -1)[k], 1, 1))
    d = unitario((np.array(c) - a) * lado)
    return d, _vuelve(d, (lado[0], 0.0 if d[1] > 0.5 else 0.5, 0), 1), _vuelve(d, (0, 0, 1), 1)


def _orejas(cual, cae, atras=0.0, una=0.0):
    """Las dos orejas. @param cae de -1 a 1: 1, aplastadas porque el cuerpo sube de golpe; -1, flotando, porque cae @param atras grados hacia atrás @param una lo que se aparta la primera de la otra, en grados"""
    salen = {}
    for k in (0, 1):
        d, abre, echa = _ejes_de_oreja(cual, k)
        # Las tiesas se vencen hacia fuera al caer; las gachas, al revés: se levantan cuando el cuerpo baja, y nunca se meten en la cabeza.
        g = 8 + 17 * cae if d[1] > 0.5 else max(0.0, 12 - 26 * cae) if d[1] < -0.3 else -22 * cae
        salen[f"oreja{k}"] = tuple(abre * (g + (una if k == 0 else 0)) + echa * atras)
    return salen


def _asienta(cual, claves):
    """Levanta lo justo los pies que pisan: la pezuña va pegada a la caña y, cuando la caña se inclina, se le hundía la punta en el suelo."""
    eje = {h: np.array(e, float) for h, (_, e) in huesos(cual).items()}
    patas = [(f"{p}{k}", f"{a}{k}", f"{b}{k}", polo, FORMAS[cual]["gordo"][i][2] * 1.05) for k in (0, 1) for i, (p, a, b, polo) in enumerate((("mano", "brazo", "antebrazo", -1), ("pie", "muslo", "pierna", 1)))]
    cuerpo, sale = dict(sitio=(0, 0, 0), giro=(0, 0, 0)), [(c[0], dict(c[1]), *c[2:]) for c in claves]
    for n, (_, postura, *_) in enumerate(sale):
        cuerpo = postura.get("cuerpo", cuerpo)
        for pie, arriba, abajo, polo, ancho in patas:
            antes = [c[1]["@" + pie] for c in claves[:n + 1] if "@" + pie in c[1]][-1:] or [(0, 0, 0)]
            luego = [c[1]["@" + pie] for c in claves[n:] if "@" + pie in c[1]][:1] or antes
            if tuple(antes[0]) != tuple(luego[0]) or antes[0][1] != 0 or not postura:
                continue
            x, _, z = antes[0]
            a = eje["cuerpo"] + cuerpo["sitio"] + giro(*cuerpo["giro"]) @ (eje[arriba] - eje["cuerpo"])
            l0, l1, y = np.linalg.norm((eje[abajo] - eje[arriba])[1:]), np.linalg.norm((eje[pie] - eje[abajo])[1:]), 0.0
            for _ in range(10):
                d = (eje[pie] + (x, y, z) - a)[1:]
                largo = min(np.linalg.norm(d), (l0 + l1) * 0.999)
                d = d / np.linalg.norm(d)
                cos = (l0 * l0 + largo * largo - l1 * l1) / (2 * l0 * largo)
                rodilla = d * l0 * cos + np.array((-d[1], d[0])) * np.sign(d[0] * polo) * l0 * math.sqrt(max(0.0, 1 - cos * cos))
                v, w = d * largo - rodilla, (eje[pie] - eje[abajo])[1:]
                seno = abs(v[0] * w[1] - v[1] * w[0]) / (l1 * l1)
                y = 0.5 * y + 0.5 * (ancho * seno - 0.84 * (1 - math.sqrt(max(0.0, 1 - seno * seno))))
            postura["@" + pie] = (x, y, z)
    return sale


def figura(molde, cual=0):
    f = montar(f"cerdo{cual + 1}", ESCALA, 0.9, 1.1, huesos(cual), molde)
    eje = {h: np.array(e, float) for h, (_, e) in huesos(cual).items()}
    aire = AIRE[cual]
    for k in "01":
        f.pata(f"mano{k}", f"brazo{k}", f"antebrazo{k}", dobla=(0, 0, -1))
        f.pata(f"pie{k}", f"muslo{k}", f"pierna{k}", dobla=(0, 0, 1))
    f.mira("cabeza", 0.8, 20, 44)
    # Las orejas se echan atrás al correr y flotan al caer; el rabo va siempre bailando; en la curva se tumban hacia dentro.
    for k in (0, 1):
        _, abre, echa = _ejes_de_oreja(cual, k)
        for canal, a, b in zip(("gx", "gy", "gz"), abre, echa):
            f.muelle(f"oreja{k}", canal, 110, 7 + k, frente=3.2 * b, sube=(3.5 if OREJAS[cual][2][1] > 3 else -4.5) * a, tope=34)
    f.muelle("cuerpo", "gz", 90, 13, giro=4.2, tope=15).muelle("cabeza", "gy", 120, 14, giro=5, tope=20)
    f.muelle("cola", "gx", 120, 6, frente=-3, sube=6, tope=35).onda("cola", "gz", 13, 1.7, 0.0, "quieto").onda("cola", "gz", 20, 4.1, 0.3, "anda").onda("cola", "gy", 16, 4.1, 0.05, "anda")
    f.onda("cabeza", "gx", 0.9, 0.55, 0.2, "quieto")
    # El barro, encogido del todo mientras no haya pasado por el charco: así no se dibuja.
    f.valor("limpio", [(0, {f"barro_{h}": dict(talla=1) for h in ("cuerpo", "cabeza")}), (1, {f"barro_{h}": dict(talla=0.01) for h in ("cuerpo", "cabeza")}, "lineal")])

    tripa = 0.4 - min(q[1] - r[1] for q, r, _ in FORMAS[cual]["tronco"])  # lo que puede bajar sin tocar el suelo

    def c(y=0.0, z=0.0, gx=0.0, x=0.0, gy=0.0, gz=0.0, cadera=None, hombro=None):
        """El cuerpo. @param cadera, hombro lo que sube esa articulación desde donde está de pie, en vez de `y`; con las dos, también sale de ahí lo que se inclina"""
        if cadera is not None and hombro is not None:
            d = eje["brazo0"] - eje["muslo0"]
            gx = math.degrees(math.asin((d[1] + hombro - cadera) / math.hypot(d[1], d[2])) - math.atan2(d[1], -d[2]))
        if cadera is not None or hombro is not None:
            d = eje["muslo0" if hombro is None else "brazo0"] - eje["cuerpo"]
            q = math.radians(gx)
            y = (cadera if hombro is None else hombro) + d[1] - (d[1] * math.cos(q) - d[2] * math.sin(q))
        elif y < 0:
            y = max(y, tripa)
        return {"cuerpo": dict(sitio=(x, y, z), giro=(gx, gy, gz))}

    def pies(**p):
        """Dónde van los pies, desde donde pisan de pie: m0, m1, p0, p1; m y p, los dos de delante y los dos de detrás."""
        salen = {}
        for h, v in p.items():
            for k in h[1:] or "01":
                salen[("@mano" if h[0] == "m" else "@pie") + k] = v
        return salen

    cabeza = lambda gx, gy=0.0, gz=0.0: {"cabeza": (gx, gy, gz)}
    orejas = lambda cae, atras=0.0, una=0.0: _orejas(cual, cae, atras, una)
    posa = pies(m=(0, 0, 0), p=(0, 0, 0))
    gesto = lambda nombre, claves, **mas: f.gesto(nombre, _asienta(cual, claves), **mas)
    # Al andar, los pies van siempre un poco más altos: la pezuña pisa inclinada y, sin esto, se hunde media.
    pisa = [0.37 * g[2] for g in FORMAS[cual]["gordo"]]
    pisan = pies(m=(0, pisa[0], 0), p=(0, pisa[1], 0))
    B, G, T = aire["bota"], aire["mece"], aire["testa"]
    bota = lambda y: y * (B if y > 0 else max(B, 1.0))  # al pisar hay que bajar lo justo para que el pie llegue, tenga el aire que tenga

    # --- Las marchas ---------------------------------------------------------------------------------------------------------------------
    # De pie: respira, husmea, sacude una oreja, mira a un lado y cambia el peso de pata.
    huele = lambda t0, gy: [(t0 + 0.018 * i, cabeza(-7 + (2.6 if i % 2 else -2.6), gy, 2)) for i in range(7)]
    f.marcha("reposo", aire["tarda"], rumbo="quieto", claves=_asienta(cual, [
        (0, {**c(-0.15), **cabeza(T), **orejas(0), **posa}), (0.10, {**c(0.25, gx=1), **cabeza(T + 2, 3)}), (0.20, {**c(-0.25, x=0.6, gz=-1.5), **cabeza(T - 3, 9, 1)}),
        (0.27, {**cabeza(-7, 14, 2), **orejas(0)}), *huele(0.285, 15), (0.43, {**c(0.1, x=0.8, gz=-2), **cabeza(T + 5, 12, 3), **orejas(-0.25)}),
        (0.455, orejas(0.1, 0, -34)), (0.475, orejas(0, 0, 26)), (0.495, orejas(0, 0, -20)), (0.52, {**orejas(0), **c(-0.2, x=0.4), **cabeza(T + 2, 2, -2)}),
        (0.60, {**c(0.0, x=-0.8 * G, gz=2.2, gy=2.5 * G), **cabeza(T, -9, -3)}), (0.66, pies(p0=(0, 0, 0))), (0.69, pies(p0=(0.2, 1.3, -0.5))), (0.72, pies(p0=(0, 0, 0))),
        (0.76, {**c(-0.35, x=-0.9 * G, gz=2.4, gy=2.0 * G), **cabeza(T - 2, -16, -2)}), (0.86, {**c(0.25, x=-0.4, gz=1), **cabeza(T + 4, -10)}), (1, {**c(-0.15), **cabeza(T)})]))
    # Al paso, pata a pata y meneando la grupa; al trote, en diagonal y a saltitos.
    p = lambda s, y, t: {**c(bota(y), x=0.45 * s * G, gz=-1.8 * s, gy=2.6 * s * G), **cabeza(T + t, -2.6 * s * G, 1.5 * s)}
    f.marcha("paso", 12.5 * aire["paso"], 1.1, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [
        (0, {**p(0.3, -0.85, -3), **pisan}), (0.20, p(1, -0.35, 2)), (0.38, p(0.5, -0.8, -3)), (0.5, p(-0.3, -0.85, -3)), (0.70, p(-1, -0.35, 2)), (0.88, p(-0.5, -0.8, -3)), (1, {**p(0.3, -0.85, -3), **pisan})], alto=1.8, apoyo=0.56, retraso={"cabeza": 0.03})
    q = lambda s, y, gx, t, o: {**c(bota(y), gx=gx, gz=-1.4 * s, gy=2.2 * s * G), **cabeza(T + t, -2.2 * s * G), **orejas(o)}
    f.marcha("trote", 18 * aire["paso"], 1.8, {"pie0": 0.0, "mano1": 0.02, "pie1": 0.5, "mano0": 0.52}, [
        (0, {**q(0.5, -0.7, 1, 1, -0.3), **pisan}), (0.14, q(1, -1.35, 0, -4, -0.7)), (0.32, q(0.6, -0.5, -1, 0, 0.7)), (0.42, q(0, 0.6, 0, 4, 0.5)), (0.5, q(-0.5, -0.7, 1, 1, -0.3)), (0.64, q(-1, -1.35, 0, -4, -0.7)), (0.82, q(-0.6, -0.5, -1, 0, 0.7)), (0.92, q(0, 0.6, 0, 4, 0.5)), (1, {**q(0.5, -0.7, 1, 1, -0.3), **pisan})],
        alto=2.4, apoyo=0.34, retraso={"cabeza": 0.02, "oreja0": 0.02, "oreja1": 0.035})
    # Al galope: empujan los pies, vuela estirado, caen las manos y vuela recogido, con la grupa por encima. Va en dos zancadas, la corta para el barro y la curva y la larga para la recta: pisan igual y se mezclan bien.
    for nombre, zancada, velocidad, apoyo, alto, k in (("galopito", 20, 2.5, 0.27, 2.5, 0.75), ("galope", 30, 4.2, 0.215, 3.0, 1.0)):
        # El cuerpo no se ladea nada: las patas pasan de la horizontal y, fuera de su plano, se darían la vuelta.
        g = lambda y, gx, t, o, z=0.0: {**c(bota(y) * (k if y > 0 else 1), gx=gx * k, z=z * k), **cabeza(T - gx * 0.55 * k + t, -1.5, 1), **orejas(o * k, 4)}
        cae = {"pie0": 0.0, "pie1": 0.09, "mano0": 0.49, "mano1": 0.58}
        # En el vuelo estirado, las manos se alargan hacia delante antes de caer y los pies se quedan atrás después de empujar.
        estira = [(0, pisan), (1, pisan)] + [(t, {f"@{h}": (0, y * k + pisa[h[0] == "p"], z * k)}) for h, l in (
            ("pie0", ((apoyo, 0, 0), (apoyo + 0.11, 1.6, 2.4), (apoyo + 0.27, 0, 0))), ("pie1", ((0.09 + apoyo, 0, 0), (0.19 + apoyo, 1.6, 2.6), (0.35 + apoyo, 0, 0))),
            ("mano0", ((0.28, 0, 0), (0.40, 2.0, -2.4), (0.485, 0, 0))), ("mano1", ((0.34, 0, 0), (0.47, 2.0, -2.6), (0.575, 0, 0)))) for t, y, z in l]
        f.marcha(nombre, zancada * aire["paso"], velocidad, cae, sorted([
            (0, g(-0.95, -6, 2, -0.9)), (0.14, g(-1.7, 0, -5, -0.6, 0.5)), (0.30, g(-0.35, 9, -3, 1.0, -0.3)), (0.40, g(0.85, 6, 3, 0.5, -0.6)), (0.49, g(-0.45, 0, 5, -0.5, -0.4)),
            (0.64, g(-1.6, -7, -3, -0.9, 0.3)), (0.80, g(-0.2, -10, -4, 0.9, 0.2)), (0.90, g(0.75, -8, 2, 0.4)), (1, g(-0.95, -6, 2, -0.9))] + estira, key=lambda q: q[0]), alto=alto, apoyo=apoyo, retraso={"cabeza": 0.02, "oreja0": 0.015, "oreja1": 0.03})

    # --- Los gestos ----------------------------------------------------------------------------------------------------------------------
    # La valla. La altura la pone el juego: aquí, el impulso, el cuerpo que se estira, las patas que se recogen arriba y la caída, de manos, con su rebote.
    gesto("salta", [
        (0, {}), (0.07, {**c(-2.1, 0.8, -3), **cabeza(T + 9), **orejas(-1), **pies(p=(0, 0, -2.6), m=(0, 1.0, 0.5))}),
        (0.12, {**c(0.4, -0.6, 15), **cabeza(T + 4), **orejas(1.3), **pies(p=(0, 0, 2.6), m=(0, 3.4, -1.0))}, "golpe"),
        (0.28, {**c(0.6, -1.0, 15), **cabeza(T - 4), **orejas(1.0, 10), **pies(p0=(0, 1.8, 4.2), p1=(0, 2.4, 3.6), m0=(0, 5.0, -4.6), m1=(0, 4.4, -3.8))}),
        (0.52, {**c(0.9, 0, 1), **cabeza(T - 12), **orejas(-0.4, 6), **pies(p0=(0, 4.9, -0.6), p1=(0, 5.3, 0.4), m0=(0, 5.0, -0.2), m1=(0, 5.4, -1.0))}),
        (0.74, {**c(0.4, 0.4, -12), **cabeza(T + 8), **orejas(-1.3), **pies(p0=(0, 4.6, 3.8), p1=(0, 5.2, 3.0), m0=(0, 2.0, -4.0), m1=(0, 2.8, -3.0))}),
        (0.92, {**c(-0.5, 0.2, -15), **cabeza(T + 10), **orejas(-1.5), **pies(p0=(0, 3.6, 2.4), p1=(0, 4.2, 1.6), m0=(0, 0, -3.2), m1=(0, 0.6, -2.6))}, "lineal"),
        (0.99, {**c(-2.6, -0.6, -11), **cabeza(T - 9), **orejas(1.4), **pies(p0=(0, 1.6, -1.6), p1=(0, 2.0, -1.0), m0=(0, 0, 0.4), m1=(0, 0, 0.8))}, "frena"),
        (1.07, {**c(-1.9, 0.2, 1), **cabeza(T - 4), **orejas(0.4), **pies(p0=(0, 0, -2.6), p1=(0, 0, -2.2), m0=(0, 0.6, 2.4), m1=(0, 1.0, 2.0))}),
        (1.18, {**c(0.7, 0, 7), **cabeza(T + 2), **orejas(0.9), **pies(p0=(0, 0, 1.8), p1=(0, 0, 2.2), m0=(0, 2.9, -1.2), m1=(0, 2.5, -0.6))})],
        marcas={"despega": 0.12, "cima": 0.52, "aterriza": 0.92}, entra=0.06, ondas=0.3, mirada=0.3)
    # Se come la caída: clava el morro con la grupa por el aire, se queda despatarrado, se sacude y arriba.
    sacude = [(0.40 + 0.055 * i, {**cabeza(-4, 26 * (-1) ** i, -16 * (-1) ** i), "oreja0": (0, 0, 40 * (-1) ** i), "oreja1": (0, 0, 40 * (-1) ** i)}) for i in range(5)]
    gesto("tropieza", [
        (0, {}), (0.09, {**c(hombro=-3.8, gx=-26, z=-2.0), **cabeza(30, 0, 5), **orejas(-1.5), **pies(m0=(1.0, 0.4, 3.6), m1=(-1.0, 0.8, 4.2), p0=(0, 5.0, -1.0), p1=(0, 6.2, 0.4))}, "golpe"),
        (0.22, {**c(cadera=-3.0, gx=-5, z=-1.2, gz=4), **cabeza(8, -6, -12), **orejas(1.4), **pies(m0=(2.2, 0, -2.4), m1=(-2.4, 0, -1.6), p0=(2.2, 0, 1.6), p1=(-2.4, 0, 2.4))}, "golpe"),
        (0.31, {**c(cadera=-2.4, gx=-3, z=-1.0, gz=-2), **cabeza(-10, 4, 6), **orejas(0)}, "frena"), (0.38, {**c(cadera=-2.8, gx=-3, z=-0.8), **cabeza(-6)}), *sacude,
        (0.68, {**c(-1.6, 0.6, -4), **cabeza(T + 6), **orejas(-0.4), **pies(m0=(0.6, 0, -0.6), m1=(-0.6, 1.4, -0.6), p0=(0.6, 1.2, 0), p1=(-0.6, 0, 0.6))}),
        (0.80, {**c(-0.6, -0.4, 2), **cabeza(T), **orejas(0.4), **posa})], marcas={"golpe": 0.09, "sacude": 0.40, "arriba": 0.68}, entra=0.05, ondas=0.2, mirada=0)
    # En el barro: la marcha sigue por debajo, pero la grupa se le va a un lado y a otro, hunde los corvejones y lleva el morro bien alto.
    r = lambda s, y, gx: {**c(y, x=1.1 * s, gy=-8.5 * s, gz=5.5 * s, gx=gx), **cabeza(11 - gx, 7 * s, -7 * s), "muslo0": (0, 0, 6 + 7 * s), "muslo1": (0, 0, -6 + 7 * s), "brazo0": (0, 0, 5 - 4 * s), "brazo1": (0, 0, -5 - 4 * s), **orejas(0.5 * s, 0, 14 * s)}
    gesto("barro", [(0, r(0.2, -0.7, 2)), (0.16, r(1, -1.5, 5)), (0.24, r(0.9, -0.9, -2)), (0.45, r(-0.2, -0.7, 2)), (0.61, r(-1, -1.5, 5)), (0.69, r(-0.9, -0.9, -2)), (0.90, r(0.2, -0.7, 2))],
            marcas={"chapotea": 0.16, "chapotea2": 0.61}, bucle=True, anda=1, entra=0.15, ondas=0.6, mirada=0.3)
    # Gana: dos brincos, uno a cada lado, y se pone de manos pedaleando.
    def brinco(t0, s):
        return [(t0, {**c(-2.8, gx=-2, gz=-2 * s), **cabeza(T - 8), **orejas(-1), **posa}), (t0 + 0.07, {**c(0.2, gx=4, gz=3 * s), **cabeza(T + 8, 0, -4 * s), **orejas(1.4), **posa}, "golpe"),
                (t0 + 0.21, {**c(6.2 * B, gx=3, gz=11 * s, gy=9 * s), **cabeza(T + 12, 8 * s, -12 * s), **orejas(0), **pies(**{f"m{int(s < 0)}": (0.8 * s, 9.4 * B, -3.0), f"m{int(s > 0)}": (0, 7.0 * B, 0.6), f"p{int(s < 0)}": (1.0 * s, 7.2 * B, 1.0), f"p{int(s > 0)}": (0, 5.3 * B, 2.4)})}, "frena"),
                (t0 + 0.36, {**c(-0.1, gx=0, gz=2 * s), **cabeza(T - 4), **orejas(-1.5), **posa}, "golpe")]
    patalea = [(1.16 + 0.11 * i, {**c(cadera=-0.9, gx=47 + 2 * (-1) ** i, z=1.2, gz=3.5 * (-1) ** i), **cabeza(-20, 9 * (-1) ** i, 9 * (-1) ** i), **orejas(0.6 * (-1) ** i), **pies(m0=(0.4, 12.5 + 2.0 * (-1) ** i, -3.0 - 2.0 * (-1) ** i), m1=(-0.4, 12.5 - 2.0 * (-1) ** i, -3.0 + 2.0 * (-1) ** i), p=(0, 0, -2.2))}) for i in range(7)]
    gesto("celebra", [
        *brinco(0.0, 1), *brinco(0.44, -1), (0.88, {**c(-3.2, 1.2, -5), **cabeza(T - 10), **orejas(-1.2), **posa}), (0.98, {**c(cadera=-1.4, gx=22, z=1.2), **cabeza(-4), **orejas(1.3), **pies(m0=(0, 5.0, -2.0), m1=(0, 4.2, -1.4), p=(0, 0, -1.6))}, "golpe"), *patalea,
        (2.00, {**c(hombro=1.4, gx=16, z=0.4), **cabeza(-2), **orejas(-1.5), **pies(m0=(0, 2.4, -2.0), m1=(0, 3.0, -1.6), p=(0, 0, -1.4))}), (2.10, {**c(-2.9, -0.6, -7), **cabeza(T - 12), **orejas(1.4), **posa}, "golpe"), (2.24, {**c(0.15, gx=2), **cabeza(T + 6), **orejas(0)}, "frena"), (2.40, {**c(-2.8, gx=-2, gz=-2), **cabeza(T - 8), **orejas(-1)})],
        marcas={"brinca": 0.07, "brinca2": 0.51, "de_manos": 0.98, "cae": 2.10}, bucle=True, planta=True, entra=0.15, ondas=0.5, mirada=0.3)
    # Pierde: se sienta de culo, agacha las orejas, suspira y mira de reojo al del podio.
    (_, qy, qz), (_, ry, rz), _ = FORMAS[cual]["tronco"][-1]
    qy, qz, a = qy - eje["muslo0"][1], qz - eje["muslo0"][2], math.radians(28)
    culo = max(-0.46 * eje["muslo0"][1], 0.2 - eje["muslo0"][1] - qy * math.cos(a) + qz * math.sin(a) + math.hypot(ry * math.cos(a), rz * math.sin(a)))  # lo que baja la cadera hasta que la grupa o los corvejones tocan el suelo
    sentado = lambda y=0.0, h=-0.5: {**c(cadera=culo + y, hombro=h, z=-0.6), **pies(p0=(1.6, 0, -5.4), p1=(-1.6, 0, -5.4), m=(0, 0, 0.8))}
    gacha = 1.5 if OREJAS[cual][2][1] > 0 else 0.45
    gesto("pierde", [
        (0, {}), (0.16, {**c(0.0, gx=4, z=0.4), **cabeza(T + 8), **orejas(-0.5)}), (0.34, {**sentado(-0.3, -0.5), **cabeza(6), **orejas(-1.3)}, "golpe"), (0.46, {**sentado(0.5, -0.3), **cabeza(-6), **orejas(gacha)}, "frena"), (0.60, {**sentado(), **cabeza(-16, -4, -4), **orejas(gacha)}),
        (1.02, {**sentado(0.3, 0.0), **cabeza(-4, -4, -2), **orejas(gacha * 0.7)}), (1.42, {**sentado(-0.1, -1.4), **cabeza(-36, 3, 4), **orejas(gacha)}), (1.70, {**cabeza(-38, 4, 5)}), (1.92, {**cabeza(-24, 26, 9), **orejas(gacha, 0, 8)}), (2.2, {**sentado(0, -1.0), **cabeza(-26, 24, 8), **orejas(gacha)})],
        marcas={"sienta": 0.34, "suspira": 1.42}, entra=0.12, ondas=1, mirada=0)
    # Mientras espera, un brinco suelto de alegría.
    gesto("brinca", [(0, {}), *brinco(0.10, 1), (0.58, {**c(0.3, gx=2), **cabeza(T + 5, 4, -3), **orejas(0.3)}, "frena"), (0.80, {**c(0), **cabeza(T), **orejas(0), **posa})], marcas={"brinca": 0.17, "cae": 0.46}, planta=True, entra=0.1, ondas=0.6, mirada=0.5)
    # En el cajón: resopla, se agacha, escarba dos veces y se queda con la grupa temblando, a punto de salir.
    escarba = lambda a: [(a, {**pies(m0=(0, 2.8, -2.8)), **cabeza(-15, 5, 4)}), (a + 0.09, pies(m0=(0, 0.7, -2.2)), "golpe"), (a + 0.21, {**pies(m0=(0, 1.3, 3.2)), **cabeza(-20, -3, -3)}, "frena")]
    gesto("prepara", [
        (0, {}), (0.14, {**c(-0.1, 0.5, 4), **cabeza(T + 14), **orejas(-0.5)}, "frena"), (0.30, {**c(-1.7, 1.3, -6), **cabeza(-17), **orejas(0.5, 12), **pies(m0=(0, 1.6, -1.0))}), *escarba(0.37), *escarba(0.67),
        (1.00, {**c(-2.7, 2.2, -5), **cabeza(-9), **orejas(0.3, 18), **pies(m0=(0, 0, 0))}), *[(1.08 + 0.07 * i, {**c(-2.9, 2.3, -5, x=0.5 * (-1) ** i, gy=5 * (-1) ** i), **cabeza(-7, -5 * (-1) ** i)}) for i in range(4)], (1.40, {**c(-3.1, 2.6, -5), **cabeza(-5)})],
        marcas={"escarba": 0.46, "escarba2": 0.76, "listo": 1.40}, entra=0.1, ondas=0.4, mirada=0.3)
    return f
