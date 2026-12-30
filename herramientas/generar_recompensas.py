#!/usr/bin/env python3
"""Dibuja lo que recibe cada jugador por aportar a las obras de la ciudad (ver Recompensas.java): lo que se lleva en la cabeza, las miniaturas y las peanas de los cinco primeros.

Lo que va en la cabeza se modela alrededor de ella: ocupa de -6,4 a 6,4 en los tres ejes y la cara mira hacia z negativa.

Las miniaturas de Bedrock son las mismas, con dados el doble de grandes o más, dentro de un bloque: los modelos y las texturas van en servidor/bedrock/ y las equivalencias en custom_mappings/miniaturas.json (ver Miniaturas.java).

  python3 generar_recompensas.py [--foto CARPETA] [--solo PRINCIPIO]
"""
import json
import sys

import numpy as np

from colocar_gorros import colocar
from escultor import Cuerda, Escultura, giro
from generar_creeper import armino
from generar_tumba import PAQUETE, escribir
from gran_calva import ORO, moai
from kraken import kraken
from modelador import RES

EQUIVALENCIAS = PAQUETE.parent / "config/Geyser-Fabric/custom_mappings/miniaturas.json"
#: Un bloque de Bedrock no puede medir más de 30 píxeles de alto.
ESCALA_BEDROCK = 0.62

CASCO = dict(c=(214, 146, 22), brillo=0.35, fino=26)
ALA = dict(c=(188, 116, 14), brillo=0.25, fino=20)
CINTA = dict(c=(196, 52, 58), brillo=0.05)
MARMOL = dict(c=(226, 222, 212), brillo=0.12, veta=True)
CHAPA = dict(c=(52, 40, 32), brillo=0.1)
BLANCO = dict(c=(238, 234, 224), brillo=0.15)
CABEZA = ((-13, -9, -15), (13, 15, 13))
ORO2 = ORO | dict(c=(196, 134, 44))
CUERO, CUERO2 = dict(c=(44, 36, 40), brillo=0.3, fino=14), dict(c=(84, 58, 44), brillo=0.2)
FIELTRO = dict(c=(40, 44, 66), brillo=0.12, fino=8)
PLUMA, PLUMA2 = dict(c=(206, 48, 56), brillo=0.2), dict(c=(150, 28, 44), brillo=0.15)
NEGRO, MARFIL = dict(c=(34, 24, 30), brillo=0.7, fino=10), dict(c=(244, 236, 220), brillo=0.15)
#: Los del kraken sobresalen más de la cabeza.
CABEZA_GRANDE = ((-15, -12, -15), (15, 20, 15))


def bigote(e, y, z, k, material="oro", puntas=2.2):
    """El del moái: k es lo que mide respecto a él."""
    for q in (-1, 1):
        e.pon(
            e.tubo([(q * 0.35 * k, y + 0.6 * k, z), (q * 2.6 * k, y + 0.1 * k, z - 0.1), (q * 5.2 * k, y - 0.5 * k, z + 0.5), (q * 7.4 * k, y + 0.7 * k, z + 1.1), (q * 8.4 * k, y + (0.7 + puntas) * k, z + 1.3)],
                   [1.15 * k, 1.7 * k, 1.4 * k, 0.9 * k, 0.45 * k]),
            material, 0.15,
        )


def casco():
    e = Escultura(CABEZA)
    x, y, z = (e.p[..., k] for k in range(3))
    copa = np.maximum(e.bola((0, 3.4, 0.2), (9.5, 8.6, 9.9)), 3.6 - y)
    e.pon(copa, "casco")
    # visera corta alrededor y larga por delante
    e.pon(e.disco((0, 3.7, 0.2), 10.3, 0.55, 0.4), "ala")
    e.pon(np.maximum(e.bola((0, 3.6, -7.6), (7.6, 0.9, 5.8)), z + 1), "ala", 0.4)
    # los tres nervios
    for a in (-3.1, 0, 3.1):
        e.pon(np.maximum(np.abs(x - a) - 0.65, np.maximum(e.bola((0, 3.4, 0.2), (10.0, 9.3, 10.4)), 4.4 - y)), "casco", 0.3)
    e.quita(e.bola((0, 2.4, 0.2), (8.6, 7.8, 9.0)))
    e.quita(e.bloque((0, -2, 0), (6.6, 5.0, 6.6)))
    # la chapa con el bigote
    e.pon(e.bloque((0, 7.2, -8.9), (3.7, 2.1, 1.0), 0.6), "blanco")
    bigote(e, 7.3, -10.0, 0.38, "chapa", 1.9)
    return e, dict(casco=CASCO, ala=ALA, blanco=BLANCO, chapa=CHAPA)


def bigotazo():
    e = Escultura(CABEZA)
    bigote(e, -3.2, -7.5, 1.02)
    return e, dict(oro=ORO)


def laurel():
    e = Escultura(CABEZA)
    g = giro(x=-9)
    sube = np.array((0, 3.0, 0))
    e.pon(e.aro(sube, 7.6, 0.4, g), "rama")
    for q in (-1, 1):
        for n in range(8):
            a = np.radians(17 + n * 20.5)  # desde la frente hacia la nuca
            fuera, arriba = np.array((q * np.sin(a), 0, -np.cos(a))), np.array((0, 1.0, 0))
            frente = np.array((-q * np.cos(a), 0, -np.sin(a)))
            for s in (1, -1):
                largo = frente * 0.8 + arriba * (0.75 if s > 0 else -0.28) + fuera * 0.42
                largo /= np.linalg.norm(largo)
                fino = fuera - largo * (fuera @ largo)
                fino /= np.linalg.norm(fino)
                hoja = g @ np.stack((fino, np.cross(largo, fino), largo), -1)
                c = g @ (fuera * 7.9 + largo * 1.7) + sube
                e.pon(e.bola(c, (0.6, 1.45, 3.1), hoja), ("oro", "oro2")[(n + (s < 0)) % 2])
        e.pon(e.bola(g @ np.array((q * 1.0, 0.2, -8.0)) + sube, (0.85, 0.85, 0.85)), "oro2")
        # la cinta de la nuca
        e.pon(e.tubo([(q * 0.6, 4.0, 8.2), (q * 2.4, 0.6, 9.0), (q * 1.6, -3.8, 8.6)], [0.7, 0.8, 0.6]), "cinta", 0.2)
    e.pon(e.bola((0, 4.2, 8.4), (1.5, 1.2, 0.9)), "cinta", 0.2)
    e.quita(e.bloque((0, 0, 0), (6.55, 6.55, 6.55)))
    return e, dict(oro=ORO, oro2=ORO | dict(c=(200, 140, 44)), rama=ORO | dict(c=(160, 108, 36)), cinta=CINTA)


def pulpito(e, c, g, k, material="oro", ojos="cuero"):
    """La insignia del kraken, visto de frente: k es su tamaño."""
    def punto(x, y, z=0):
        return np.array(c) + g @ (np.array((x, y, z), float) * k)

    e.pon(e.bola(punto(0, 0.9), (1.25 * k, 1.5 * k, 0.75 * k), g), material)
    e.pon(e.bola(punto(0, -0.4), (1.15 * k, 0.9 * k, 0.7 * k), g), material, 0.3 * k)
    for q in (-1, 1):
        e.pon(e.tubo([punto(q * 0.5, -0.8), punto(q * 1.0, -1.6), punto(q * 0.7, -2.3)], [0.42 * k, 0.36 * k, 0.26 * k]), material)
        e.pon(e.tubo([punto(q * 0.8, -0.6), punto(q * 1.9, -0.9), punto(q * 2.5, -0.2), punto(q * 2.2, 0.4)], [0.42 * k, 0.38 * k, 0.32 * k, 0.24 * k]), material)
        e.pon(e.bola(punto(q * 0.5, -0.1, -0.62), (0.3 * k, 0.32 * k, 0.25 * k), g), ojos)


def hueco_cabeza(e):
    e.quita(e.bloque((0, 0, 0), (6.55, 6.55, 6.55)))


def parche():
    """Con un pendiente en la otra oreja."""
    e = Escultura(CABEZA_GRANDE)
    pon = e.pon
    # la cinta da la vuelta a la cabeza y baja hacia el ojo tapado
    g = giro(z=-19)
    v = (e.p @ (g @ np.array((0, 1, 0))).astype(np.float32)) - 1.0
    pon(np.maximum(e.bloque((0, 0, 0), (7.15, 7.15, 7.15), 0.5), np.abs(v) - 0.85).astype(np.float32), "cuero")
    c, z = np.array((3.3, -0.7, -6.9)), e.p[..., 2]
    pon(np.maximum(e.bola(c, (2.9, 2.9, 1.2), g), np.abs(z + 7.0) - 0.75).astype(np.float32), "cuero2")
    pon(np.maximum(e.bola(c + (0, 0, -0.35), (2.4, 2.4, 1.2), g), np.abs(z + 7.3) - 0.8).astype(np.float32), "cuero")
    pon(np.maximum(np.abs(np.linalg.norm((e.p - c.astype(np.float32))[..., :2], axis=-1) - 2.65) - 0.32, np.abs(z + 7.6) - 0.5).astype(np.float32), "oro")
    pulpito(e, c + (0, 0.1, -1.3), giro(), 0.62)
    # el nudo de la nuca
    k = np.array((-3.4, 1.6 - 3.4 * np.tan(np.radians(19)), 7.4))
    pon(e.bola(k, (1.1, 1.0, 0.9)), "cuero")
    for q, largo in ((-1, 3.4), (1, 4.4)):
        pon(e.tubo([k, k + (q * 0.9, -largo * 0.5, 0.6), k + (q * 1.5, -largo, 0.3)], [0.6, 0.65, 0.5]), "cuero")
    a = np.array((-7.0, -2.6, 0.2))
    pon(e.bola(a, 0.75), "oro")
    pon(e.aro(a + (-0.3, -1.9, 0), 1.6, 0.42, giro(z=90)), "oro")
    hueco_cabeza(e)
    return e, dict(cuero=CUERO, cuero2=CUERO2, oro=ORO)


def tricornio():
    e = Escultura(CABEZA_GRANDE)
    pon = e.pon
    g, c = giro(x=-7), np.array((0, 4.0, 0.3), np.float32)
    x, y, z = (e._local(c, g)[..., k] for k in range(3))
    r = (np.abs(x) ** 3.2 + np.abs(z) ** 3.2) ** (1 / 3.2)
    a = np.arctan2(x, -z)
    # copa y cinta
    copa = (((r / 8.7) ** 2.6 + (np.maximum(y + 0.6, 0) / 7.6) ** 2.6) ** (1 / 2.6) - 1) * 7.4
    pon(np.maximum(copa, -0.6 - y).astype(np.float32), "fieltro")
    pon(np.maximum(np.abs(r - 8.75) - 0.45, np.abs(y - 0.9) - 0.8).astype(np.float32), "oro2")
    # ala: tres picos, uno delante y dos detrás, y entre ellos el ala doblada hacia arriba
    pico = (0.5 + 0.5 * np.cos(3 * a)) ** 1.5
    fuera, alto = 9.6 + 5.0 * pico * np.where(np.abs(a) < 1.05, 1.0, 0.82), 7.6 - 5.4 * pico

    def tramo(r0, y0, r1, y1):
        dr, dy = r1 - r0, y1 - y0
        t = np.clip(((r - r0) * dr + (y - y0) * dy) / np.maximum(dr * dr + dy * dy, 1e-3), 0, 1)
        return np.hypot(r - r0 - t * dr, y - y0 - t * dy)

    medio = (8.2 + fuera) / 2 + 0.9
    pon((np.minimum(tramo(8.2, -0.2, medio, 0.35 * alto), tramo(medio, 0.35 * alto, fuera, alto)) - 0.62).astype(np.float32) * 0.8, "fieltro", 0.3)
    pon((np.hypot(r - fuera, y - alto) - 0.72).astype(np.float32) * 0.8, "oro")

    def punto(*u):
        return g @ np.array(u, float) + c

    # la insignia, en el ala levantada, a los dos lados del pico
    for q in (-1, 1):
        an = np.radians(60 * q)
        pulpito(e, punto(np.sin(an) * 10.9, 3.6, -np.cos(an) * 10.9), g @ giro(y=-60 * q) @ giro(x=6), 1.05, "oro", "fieltro")
    # la pluma, hacia atrás
    puntos = [punto(8.6, 3.4, 1.0), punto(10.8, 8.4, 2.6), punto(11.2, 12.6, 6.4), punto(9.6, 14.6, 10.8), punto(8.0, 13.0, 13.6)]
    barbas = Cuerda(puntos, [0.5, 1.5, 2.1, 1.7, 0.4], 60, (0, 0, 1))
    d, cual = barbas.distancia(e, aplasta=0.42)
    pon(d, "pluma")
    d = Cuerda(puntos, [0.4, 0.35, 0.3, 0.3, 0.2], 60).distancia(e)[0]
    e.tinta(np.where((np.abs(e.d) < 0.9) & (e.m == e.materiales.index("pluma")) & ((barbas.largo[cual] / 1.5) % 1 < 0.3), -1.0, 1.0), "pluma2")
    pon(d - 0.35, "oro")
    pon(e.bola(punto(8.8, 3.0, 0.8), (1.2, 1.2, 1.2)), "oro")
    hueco_cabeza(e)
    return e, dict(fieltro=FIELTRO, oro=ORO, oro2=ORO2, pluma=PLUMA, pluma2=PLUMA2)


def pulpo():
    """Abrazado a la cabeza, con ocho tentáculos que caen a su alrededor y se enroscan en la punta."""
    e = Escultura(CABEZA_GRANDE)
    pon = e.pon
    pon(e.bola((0, 12.6, 2.0), (4.9, 6.0, 4.9), giro(x=14)), "oro")
    pon(e.bola((0, 8.0, 0.2), (5.4, 3.2, 5.2)), "oro", 1.4)
    for q in (-1, 1):
        pon(e.bola((q * 2.7, 10.6, -2.7), (2.0, 2.0, 1.9)), "oro", 0.5)
        pon(e.bola((q * 2.75, 10.7, -3.9), (1.6, 1.6, 1.3)), "marfil")
        pon(e.bola((q * 2.6, 10.6, -5.0), (0.75, 1.05, 0.55)), "negro")
        pon(e.hueso((q * 0.8, 11.8, -4.7), (q * 4.6, 13.2, -3.2), 0.7, 0.6), "oro2")
    arriba = np.array((0, 1.0, 0))
    for angulo, baja, vuelta in ((24, 1.2, 1), (-24, 0.2, -1), (68, -3.6, 1), (-68, -5.0, -1), (112, -2.0, 1), (-112, -3.4, -1), (156, -5.2, 1), (-156, -3.0, -1)):
        a = np.radians(angulo)
        f, l = np.array((np.sin(a), 0, -np.cos(a))), np.array((np.cos(a), 0, np.sin(a))) * vuelta
        m = 1 / ((np.abs(f) ** 6).sum() ** (1 / 6))  # lo que se aparta para rodear una cabeza cuadrada
        c = Cuerda(
            [f * lejos * (m if n else 1) + arriba * y + l * lado for n, (lejos, y, lado) in enumerate((
                (2.0, 7.6, 0), (5.6, 7.9, 0), (7.8, 6.0, 0), (8.0, baja + 3.0, 0.6), (8.2, baja, 1.7), (8.5, baja - 0.6, 3.4), (8.6, baja + 0.8, 4.3), (8.6, baja + 1.9, 3.3), (8.6, baja + 1.4, 2.5),
            ))],
            [2.0, 1.75, 1.5, 1.3, 1.1, 0.95, 0.8, 0.62, 0.42], 70, -arriba,
        )
        pon(c.distancia(e)[0], "oro", 0.8)
        s = c.largo[-1] * 0.42
        while s < c.largo[-1] * 0.9:
            p, r = c.en(s)[:2]
            pon(e.bola(p + (f * 0.35 + l * 0.75) * r, 0.36 * r + 0.12), "oro2")
            s += 1.5
    hueco_cabeza(e)
    return e, dict(oro=ORO, oro2=ORO2, negro=NEGRO, marfil=MARFIL)


def corona():
    """La del Rey Creeper, abollada de la batalla y ladeada: aro con pedrería, puntas y borde de armiño."""
    e = Escultura(CABEZA_GRANDE)
    g = giro(x=-5, z=6)
    y0 = np.array((0, 6.6, 0.3))
    for y, radio, grueso, que in ((-0.7, 8.1, 1.25, "armino"), (1.2, 7.9, 0.75, "oro"), (2.5, 7.8, 0.7, "oro"), (3.8, 7.9, 0.75, "oro")):
        e.pon(e.aro(y0 + g @ np.array((0, y, 0)), radio, grueso, g), que, 0.2)
    e.pon(e.bola(y0 + g @ np.array((0, 2.4, 0)), (7.3, 4.6, 7.3), g), "forro")
    for k in range(8):
        a = np.pi * k / 4
        x, z = 7.9 * np.cos(a), 7.9 * np.sin(a)
        alto = 9.6 if k == 6 else 8.2 if k % 2 == 0 else 6.8
        if k == 1:  # la punta que se dobló
            e.pon(e.tubo([y0 + g @ np.array(p) for p in ((x, 3.8, z), (x * 1.08, 6.4, z * 1.08), (x * 1.36, 7.2, z * 1.3))], [1.35, 0.95, 0.6]), "oro", 0.2)
        else:
            e.pon(e.hueso(y0 + g @ np.array((x, 3.6, z)), y0 + g @ np.array((x * 1.08, alto - 1, z * 1.08)), 1.5, 0.5), "oro", 0.2)
            e.pon(e.bola(y0 + g @ np.array((x * 1.09, alto, z * 1.09)), (0.85, 0.85, 0.85)), "oro")
        e.pon(e.bola(y0 + g @ np.array((x * 1.07, 2.4, z * 1.07)), (1.05, 1.05, 1.05)), "gema" if k % 2 == 0 else "rubi")
    hueco_cabeza(e)
    return e, dict(
        oro=ORO, armino=dict(c=(242, 238, 228), brillo=0.05, dibujo=armino), forro=dict(c=(150, 28, 48), brillo=0.1),
        gema=dict(c=(40, 214, 104), brillo=0.9, fino=30), rubi=dict(c=(222, 38, 60), brillo=0.9, fino=30),
    )


def con_bigote(e, y, z, k):
    """El adorno de las placas de la Gran Calva."""
    bigote(e, y, z, k, "oro", 1.8)


def con_pulpito(e, y, z, k):
    """El de las placas del kraken."""
    pulpito(e, (0, y + 0.6 * k, z + 0.5), giro(), 2.1 * k, "oro", "chapa")


def peana(adorno):
    """La de la miniatura, para poner encima la misma escultura que hay en la plaza."""
    e = Escultura(((-13, 0, -13), (13, 14, 13)))
    e.pon(e.bloque((0, 1.2, 0), (11.4, 1.2, 9.4), 0.3), "marmol")
    e.pon(e.bloque((0, 6.6, 0), (9.6, 4.8, 7.6), 0.3), "marmol")
    e.pon(e.bloque((0, 11.9, 0), (10.8, 1.1, 8.8), 0.4), "marmol")
    e.pon(e.bloque((0, 2.7, 0), (10.2, 0.45, 8.2), 0.2), "oro")
    e.pon(e.bloque((0, 6.8, -7.6), (6.6, 2.9, 0.6), 0.3), "oro")
    e.pon(e.bloque((0, 6.8, -8.0), (5.9, 2.2, 0.6), 0.2), "chapa")
    adorno(e, 6.6, -8.9, 0.5)
    return e, dict(marmol=MARMOL, oro=ORO, chapa=CHAPA)


def pedestal(adorno):
    """Donde está de pie cada uno de los cinco primeros, junto a la estatua."""
    e = Escultura(((-11, 0, -11), (11, 17, 11)))
    e.pon(e.bloque((0, 1.7, 0), (9.9, 1.7, 9.9), 0.3), "marmol")
    e.pon(e.bloque((0, 8.5, 0), (7.9, 5.6, 7.9), 0.2), "marmol")
    e.pon(e.bloque((0, 3.9, 0), (8.5, 0.5, 8.5), 0.2), "oro")
    e.pon(e.bloque((0, 15.2, 0), (9.3, 1.1, 9.3), 0.3), "oro")
    for g in (0, 90, 180, 270):
        c = giro(y=g)
        e.pon(e.bloque(c @ np.array((0, 9.2, -8.0)), (4.6, 2.6, 0.6), 0.2, c), "chapa")
    adorno(e, 9.1, -8.9, 0.42)
    return e, dict(marmol=MARMOL, oro=ORO, chapa=CHAPA)


def gruesa(piezas, veces):
    """Junta esculturas ya talladas en una sola, con dados tantas veces más grandes."""
    dado = 0.5 * veces
    n = Escultura(dado=dado)
    n.lleno, n.color, n.brilla = np.zeros(n.n, bool), np.zeros((*n.n, 4), np.float32), np.zeros(n.n, bool)
    for e in piezas:
        # Hasta llenar un número entero de dados grandes, y desde donde empiece uno.
        antes = np.round((e.a - n.a) / 0.5).astype(int) % veces
        relleno = [(antes[k], -(antes[k] + e.n[k]) % veces) for k in range(3)]
        lleno, color = np.pad(e.lleno, relleno), np.pad(e.color, [*relleno, (0, 0)])
        m = tuple(v // veces for v in lleno.shape)
        cuantos = lleno.reshape(m[0], veces, m[1], veces, m[2], veces).sum((1, 3, 5))
        color = (color * lleno[..., None]).reshape(m[0], veces, m[1], veces, m[2], veces, 4).sum((1, 3, 5)) / np.maximum(cuantos, 1)[..., None]
        d = np.floor((e.a - n.a) / dado + 1e-6).astype(int)
        sitio = tuple(slice(max(0, d[k]), min(n.n[k], d[k] + m[k])) for k in range(3))
        de = tuple(slice(sitio[k].start - d[k], sitio[k].stop - d[k]) for k in range(3))
        w = (cuantos * 2 >= veces**3)[de]
        n.lleno[sitio] |= w
        n.color[sitio][w] = color[de][w]
    return n


def bedrock(clave, nombre, estado, escultura):
    """Una geometría por lado hacia el que mira, como las tumbas. @return las equivalencias de sus cuatro estados"""
    l, im = escultura.elementos((0, 24, 0))
    lado, k = im.width, ESCALA_BEDROCK
    r = lambda v: round(float(v), 2) + 0.0
    cubos = []
    for e in l:
        # De los elementos de Java, con el centro en (8, 8, 8), a los cubos de Bedrock, donde la x va al revés y el suelo está en 0.
        (x0, y0, z0), (x1, y1, z1) = ([(e[q][0] - 8) * k, (e[q][1] + 16) * k, (e[q][2] - 8) * k] for q in ("from", "to"))
        (cara, dato), = e["faces"].items()
        u0, v0, u1, v1 = (round(v * lado / 16) for v in dato["uv"])
        if cara in ("up", "down"):
            u0, v0, u1, v1 = u1, v1, u0, v0
        cubos.append({"origin": [r(-x1), r(y0), r(z0)], "size": [r(x1 - x0), r(y1 - y0), r(z1 - z0)], "uv": {cara: {"uv": [u0, v0], "uv_size": [u1 - u0, v1 - v0]}}})
    geometrias, estados = [], {}
    # El modelo mira al norte. Los estados son de un bloque que nadie puede conseguir ni sale en el mundo.
    for mira, vuelta in (("north", 0), ("east", 90), ("south", 180), ("west", -90)):
        geometrias.append({
            "description": {"identifier": f"geometry.calvoscraft.miniatura_{clave}_{mira}", "texture_width": lado, "texture_height": lado,
                            "visible_bounds_width": 2, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1, 0]},
            "bones": [{"name": "miniatura", "pivot": [0, 0, 0], "rotation": [0, vuelta, 0], "cubes": cubos}],
        })
        estados["orientation=" + estado.format(mira)] = {
            "display_name": nombre, "geometry": f"geometry.calvoscraft.miniatura_{clave}_{mira}",
            "material_instances": {"*": {"texture": f"calvoscraft_miniatura_{clave}", "render_method": "alpha_test", "face_dimming": False, "ambient_occlusion": False}},
            "light_emission": 0, "light_dampening": 0, "interactable": True,
        }
    textura = PAQUETE / f"textures/blocks/miniatura/{clave}.png"
    textura.parent.mkdir(parents=True, exist_ok=True)
    im.save(textura, optimize=True)
    escribir(PAQUETE / f"models/blocks/miniatura_{clave}.geo.json", {"format_version": "1.16.0", "minecraft:geometry": geometrias})
    terreno = PAQUETE / "textures/terrain_texture.json"
    dato = json.loads(terreno.read_text())
    dato["texture_data"][f"calvoscraft_miniatura_{clave}"] = {"textures": f"textures/blocks/miniatura/{clave}"}
    terreno.write_text(json.dumps(dato, indent=1) + "\n")
    print("bedrock", clave, len(cubos), lado)
    return estados


#: Los de cada obra, con el nombre de su modelo; las peanas de las figuras y de las miniaturas llevan el adorno de la suya.
PIEZAS = {
    "casco": casco, "bigote": bigotazo, "laurel": laurel, "peana": lambda: peana(con_bigote), "pedestal": lambda: pedestal(con_bigote),
    "kraken_parche": parche, "kraken_tricornio": tricornio, "kraken_pulpo": pulpo, "kraken_peana": lambda: peana(con_pulpito), "kraken_pedestal": lambda: pedestal(con_pulpito),
    "corona_creeper": corona,
}
#: La corona no es de ninguna obra: la da el Rey Creeper (juego/Coleccion.java).
#: Miniatura de cada obra: nombre, el modelo, su peana, la escultura, cuánto se simplifica en Bedrock y el estado del bloque que la representa allí (Miniaturas.disfraz).
MINIATURAS = {
    "calva": ("Miniatura de la Gran Calva", "miniatura", "peana", moai, 2, "{}_up"),
    "kraken": ("Miniatura del kraken", "kraken_miniatura", "kraken_peana", kraken, 3, "up_{}"),
}


def main():
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    hechas = {}
    for nombre, f in PIEZAS.items():
        if "--solo" in sys.argv and not nombre.startswith(sys.argv[sys.argv.index("--solo") + 1]):
            continue
        e, paleta = f()
        hechas[nombre] = e.tallar(paleta)
        eje = 24 if nombre.endswith("peana") else 8 if nombre.endswith("pedestal") else 0
        print(nombre, *e.escribir(f"obra/{nombre}", (0, eje, 0)))
        if not eje:
            colocar(RES / f"models/item/obra/{nombre}.json", 0.65)
        if fotos:
            e.foto(25, 10, 24).save(f"{fotos}/{nombre}.png")
    if "--solo" in sys.argv:
        return
    estados = {}
    for clave, (nombre, modelo, base, f, veces, estado) in MINIATURAS.items():
        partes = [{"type": "minecraft:model", "model": f"calvoscraft:item/{n}"} for n in (f"obra/{base}", f"monumento/{clave}5")]
        (RES / f"items/obra/{modelo}.json").write_text(json.dumps({"model": {"type": "minecraft:composite", "models": partes}}, separators=(",", ":")) + "\n")
        (RES / f"items/obra/{base}.json").unlink()
        e, paleta = f()
        junta = gruesa([hechas[base], e.tallar(paleta)], veces)
        estados |= bedrock(clave, nombre, estado, junta)
        if fotos:
            junta.foto(25, 10, 12).save(f"{fotos}/bedrock_{clave}.png")
    escribir(EQUIVALENCIAS, {"format_version": 1, "blocks": {"minecraft:jigsaw": {"name": "miniatura", "included_in_creative_inventory": False, "only_override_states": True, "state_overrides": estados}}})


if __name__ == "__main__":
    main()
