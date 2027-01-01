#!/usr/bin/env python3
"""Las piezas esculpidas de los escenarios de /juegos: los talleres, los pozos y los braseros de la fortaleza y la comida de «El menú del día».

Se modelan con escultor.py y las coloca Utileria.java. Dónde va cada una lo escribe generar_juegos.py en juegos.json, junto con los bloques que las hacen macizas.
Aquí, el frente es z negativa y la base está en y = 0. PIEZAS dice cuánto se amplía cada una: un punto son ESCALA / 16 bloques.
Con --fotos CARPETA las dibuja sin abrir el juego.
"""
import json
import math
import sys
from concurrent.futures import ProcessPoolExecutor
from functools import partial
from pathlib import Path

import numpy as np

from escultor import Escultura, giro

#: Los que se repiten mucho o son muy redondos, con dados algo mayores: pesan la mitad y desde donde se miran no se nota.
GRUESO = {"brasero": 1, "provisiones": 0.75, "panaderia": 0.75, "fruteria": 0.75, "gargola": 0.75, "mejillon": 0.75, "gamba": 0.75, "estandarte": 0.75, "hogaza": 0.75, "toldo": 0.75, "tribuna": 0.75}


def grano(semilla, fuerza, trozo=1.0):
    """Manchas suaves, para que un material no sea un color liso."""
    a = np.random.default_rng(semilla).random((32, 32, 32)).astype(np.float32)

    def f(x, y, z, g):
        i = [np.floor(v / trozo).astype(int) % 32 for v in (x, y, z)]
        return 1 - fuerza / 2 + fuerza * a[i[0], i[1], i[2]]

    return f


def tabla(eje, ancho, semilla=3):
    """Madera: tablas de ese ancho a lo largo de un eje, con la junta oscura."""
    tono = np.random.default_rng(semilla).random(64)
    veta = np.random.default_rng(semilla + 1).random((64, 64))

    def f(x, y, z, g):
        p = (x, y, z)[eje]
        k = np.floor(p / ancho).astype(int)
        largo = (y, x, x)[eje] + z * 0.3
        junta = (p / ancho - k) < 0.5 / ancho
        return (0.84 + 0.26 * tono[k % 64]) * (0.93 + 0.14 * veta[np.floor(p * 2).astype(int) % 64, np.floor(largo / 5).astype(int) % 64]) * np.where(junta, 0.62, 1)

    return f


def sillar(alto, largo, semilla=5):
    """Piedra labrada: hiladas a matajunta alrededor de un eje vertical."""
    tono = np.random.default_rng(semilla).random((64, 64))

    def f(x, y, z, g):
        fila = np.floor(y / alto).astype(int)
        v = (np.arctan2(z, x) / math.tau * largo) + fila * 0.5
        k = np.floor(v).astype(int)
        junta = (y / alto - fila < 0.5 / alto) | (v - k < 0.07)
        return (0.86 + 0.24 * tono[fila % 64, k % 64]) * np.where(junta, 0.66, 1)

    return f


def hiladas(alto, largo, semilla=7):
    """Lo mismo, en paredes rectas."""
    tono = np.random.default_rng(semilla).random((64, 64))

    def f(x, y, z, g):
        fila = np.floor(y / alto).astype(int)
        v = np.where(np.abs(g[:, 0]) > np.abs(g[:, 2]), z, x) / largo + fila * 0.5
        k = np.floor(v).astype(int)
        junta = (y / alto - fila < 0.5 / alto) | (v - k < 0.5 / largo)
        return (0.86 + 0.24 * tono[fila % 64, k % 64]) * np.where(junta, 0.66, 1)

    return f


PIEDRA = dict(c=(134, 132, 130), brillo=0.05, dibujo=grano(1, 0.2))
SILLAR = dict(c=(140, 138, 134), brillo=0.05, dibujo=sillar(3.2, 14))
MURO = dict(c=(140, 138, 134), brillo=0.05, dibujo=hiladas(3.2, 6.4))
OSCURA = dict(c=(78, 78, 86), brillo=0.08, dibujo=grano(2, 0.16))
HIERRO = dict(c=(74, 76, 84), brillo=0.55, metal=0.7, fino=14)
ACERO = dict(c=(176, 182, 192), brillo=0.7, metal=0.9, fino=16)
ORO = dict(c=(228, 172, 62), brillo=0.7, metal=1, fino=16)
BRASA = dict(c=(255, 122, 28), luz=True, dibujo=grano(8, 0.7))
MADERA = dict(c=(124, 84, 48), brillo=0.05, dibujo=tabla(1, 3))
DUELA = dict(c=(142, 98, 56), brillo=0.06, dibujo=tabla(0, 2))
VIGA = dict(c=(88, 60, 38), brillo=0.05, dibujo=grano(6, 0.18))
PAJA = dict(c=(214, 176, 74), dibujo=grano(9, 0.34, 0.5))
SACO = dict(c=(190, 160, 112), dibujo=grano(10, 0.16, 0.5))
CUERDA = dict(c=(178, 142, 88), dibujo=grano(11, 0.25, 0.5))
CUERO = dict(c=(120, 62, 40), brillo=0.1)
ROJO = dict(c=(176, 38, 40), brillo=0.06)
AZUL = dict(c=(44, 82, 158), brillo=0.06)
CREMA = dict(c=(232, 220, 190))
VERDE = dict(c=(86, 138, 52), dibujo=grano(12, 0.3))
TEJA = dict(c=(72, 76, 92), brillo=0.1, dibujo=lambda x, y, z, g: np.where((y * 0.9) % 2.4 < 0.6, 0.66, 1) * (0.9 + 0.2 * np.random.default_rng(3).random(64)[(np.floor((x + z) / 2.2) + np.floor(y / 2.6) * 7).astype(int) % 64]))
PAN = dict(c=(206, 138, 62), brillo=0.12, dibujo=grano(13, 0.16))
TODO = dict(piedra=PIEDRA, sillar=SILLAR, muro=MURO, oscura=OSCURA, hierro=HIERRO, acero=ACERO, oro=ORO, brasa=BRASA, madera=MADERA, duela=DUELA, viga=VIGA, paja=PAJA, saco=SACO, cuerda=CUERDA, cuero=CUERO,
    rojo=ROJO, azul=AZUL, crema=CREMA, verde=VERDE, teja=TEJA, pan=PAN)


def xyz(e):
    return (e.p[..., k] for k in range(3))


def dentro(*d):
    m = d[0]
    for q in d[1:]:
        m = np.maximum(m, q)
    return m


# --- La fortaleza ---------------------------------------------------------------------------------------------

def barril(e, c, r=5.0, alto=10.4, tumbado=False):
    """De pie sobre c, o tumbado con c en su centro."""
    x, y, z = xyz(e)
    if tumbado:
        h, q = z - c[2], np.hypot(x - c[0], y - c[1])
    else:
        h, q = y - c[1] - alto / 2, np.hypot(x - c[0], z - c[2])
    panza = r - 0.9 * (2 * h / alto) ** 2
    cuerpo = np.maximum(q - panza, np.abs(h) - alto / 2)
    cuerpo = np.maximum(cuerpo, -np.maximum(q - r + 1.7, alto / 2 - 0.6 - np.abs(h)))  # la tapa, un poco hundida
    e.pon(cuerpo, "duela")
    for m in (-0.3, 0.3):
        e.pon(np.maximum(np.maximum(q - panza - 0.45, panza - 1 - q), np.abs(h - m * alto) - 0.7), "hierro")


def saco(e, c, r=4.0, alto=7.5, boca="cuerda", lleno=None):
    x, y, z = c
    e.pon(e.bola((x, y + alto * 0.42, z), (r, alto * 0.52, r * 0.9)), "saco")
    e.pon(e.bola((x, y + alto * 0.2, z), (r * 1.08, alto * 0.3, r)), "saco", 1.5)
    if lleno:
        e.pon(e.aro((x, y + alto * 0.86, z), r * 0.62, 0.9), "saco", 0.8)
        e.pon(e.bola((x, y + alto * 0.84, z), (r * 0.6, 1.4, r * 0.6)), lleno)
    else:
        e.pon(e.disco((x, y + alto * 0.96, z), r * 0.34, 0.8, 0.3), boca)
        e.pon(e.bola((x, y + alto * 1.14, z), (r * 0.52, 1.2, r * 0.45)), "saco")


def brasero():
    """Cuatro bloques de lado y cinco de alto; dentro de la copa arde una hoguera de verdad."""
    e = Escultura(dado=GRUESO.get("brasero", 0.5))
    x, y, z = xyz(e)
    r, octo = np.hypot(x, z), np.maximum(np.maximum(np.abs(x), np.abs(z)), (np.abs(x) + np.abs(z)) * 0.7071)
    e.pon(dentro(octo - 15.6, y - 3.4), "piedra")
    e.pon(dentro(octo - 13.6 + np.clip(y - 5, 0, 9) * 0.5, y - 7.4), "sillar")
    # Fuste con anillos, y cuatro patas de hierro que salen de él y sujetan la copa.
    e.pon(e.disco((0, 13, 0), 4.6, 6.5), "oscura")
    for h in (8, 13, 18):
        e.pon(e.aro((0, h, 0), 4.7, 0.9), "oro" if h == 13 else "hierro")
    for k in range(4):
        c, s = math.cos(math.radians(k * 90 + 45)), math.sin(math.radians(k * 90 + 45))
        e.pon(e.tubo([(c * a, h, s * a) for a, h in ((9, 7), (6.6, 11), (7.4, 15.5), (12, 20), (15.6, 26), (15.4, 32), (13.2, 33.6), (12.6, 31.6))], [1.3, 1.1, 1, 1, 1, 0.9, 0.8, 0.8]), "hierro")
    copa = 6 + 8.2 * np.clip((y - 18) / 12, 0, 1) ** 0.6
    e.pon(dentro(r - copa, 18 - y, y - 30), "hierro")
    e.quita(dentro(r - copa + 1.4, 23.8 - y))
    e.pon(e.aro((0, 30, 0), 14, 1.1), "hierro")
    e.pon(e.aro((0, 24.5, 0), 12.9, 0.6), "oro")
    for k in range(16):  # el calado por el que se ve la brasa
        a = math.radians(k * 22.5)
        e.tinta(dentro(e.bola((math.cos(a) * 13, 27.4, math.sin(a) * 13), (1.5, 1.7, 1.5))), "brasa")
    m = np.random.default_rng(4)
    for k in range(34):
        a, q = m.random() * math.tau, 11 * math.sqrt(m.random())
        e.pon(e.bola((math.cos(a) * q, 24.2 + m.random(), math.sin(a) * q), 1.4 + m.random()), "brasa" if k % 3 else "oscura")
    return e


def pozo():
    """El brocal de cuatro bloques, el torno con su cubo y un tejadillo de pizarra."""
    e = Escultura(dado=GRUESO.get("pozo", 0.5))
    x, y, z = xyz(e)
    k = 6.4  # un bloque
    cuadro = np.maximum(np.maximum(np.abs(x), np.abs(z)), (np.abs(x) + np.abs(z)) * 0.55)
    e.pon(dentro(cuadro - 13.6, y - 2.2), "piedra")
    e.pon(dentro(cuadro - 12.4, y - 11), "muro")
    e.pon(dentro(cuadro - 13.3, np.abs(y - 11.8) - 1.2), "piedra")
    e.quita(dentro(np.maximum(np.abs(x), np.abs(z)) - k, -1 - y))
    for m in (-1, 1):
        e.pon(e.bloque((m * 9.6, 21, 0), (1.3, 11.5, 1.3), 0.3), "viga")
        e.pon(e.hueso((m * 9.6, 25, 0), (m * 9.6, 31, 6), 0.9), "viga")
        e.pon(e.hueso((m * 9.6, 25, 0), (m * 9.6, 31, -6), 0.9), "viga")
    # Torno, manivela, cuerda y cubo.
    e.pon(e.disco((0, 23.4, 0), 1.9, 9.5, 0, giro(z=90)), "madera")
    e.pon(e.disco((1.2, 23.4, 0), 2.7, 3, 0.4, giro(z=90)), "cuerda")
    e.pon(e.tubo([(10, 23.4, 0), (13, 23.4, 0), (13, 19.6, -1), (15.4, 19.6, -1)], [0.7] * 4), "hierro")
    e.pon(e.hueso((1.2, 23, -2.4), (1.2, 17.6, -2.4), 0.45), "cuerda")
    q = np.hypot(x - 1.2, z + 2.4)
    cubo = dentro(q - 2.6 - (y - 10) * 0.12, 11 - y, y - 16)
    e.pon(cubo, "duela")
    e.quita(dentro(q - 2.3, 14.4 - y, y - 17))
    for h in (12, 15):
        e.pon(dentro(np.abs(q - 2.9 - (h - 10) * 0.12) - 0.35, np.abs(y - h) - 0.45), "hierro")
    # El tejado, a cuatro aguas y con el alero levantado.
    d = np.maximum(np.abs(x), np.abs(z))
    alero = 31.5 + 13 * np.clip(1 - d / 19, 0, 1) ** 1.25
    e.pon(dentro(d - 19, y - alero, alero - 2.2 - y), "teja")
    e.pon(dentro(np.abs(d - 18.6) - 0.7, np.abs(y - 31) - 0.8), "viga")
    for a, b in ((1, 1), (1, -1)):
        e.pon(dentro(np.abs(x * a - z * b) - 1, d - 19, y - alero - 0.7, alero - 1 - y), "oscura")
    e.pon(e.bola((0, 45.4, 0), 1.7), "oro")
    e.pon(e.hueso((0, 45, 0), (0, 47.4, 0), 0.6), "oro")
    return e


def provisiones():
    """Barriles, sacos y pacas atadas: lo que da tiempo a descargar de un carro. Cuatro bloques por tres."""
    e = Escultura(dado=GRUESO.get("provisiones", 0.5))
    k = 32 / 3  # un bloque
    barril(e, (-1.5 * k, 0, -k + 0.2))
    barril(e, (-1.5 * k, k, -k + 0.2), 4.7, 9.6)
    barril(e, (-0.5 * k, 0, -k + 0.2))
    barril(e, (-1.5 * k, 0, 0.1))
    for c, m, g in (((0.5 * k, 5.2, 0), (5.2, 5.1, 5.2), 0), ((0.5 * k, 15.4, 0), (5, 4.8, 5), 7), ((1.5 * k, 5.1, 0), (5, 5.0, 5.1), -4), ((0.5 * k, 5.1, k), (5, 5, 5), 5)):
        w = giro(y=g)
        e.pon(e.bloque(c, m, 1.3, w), "paja")
        q = e._local(c, w)
        for v in (-2.4, 2.4):
            e.tinta(dentro(np.abs(q[..., 0] - v) - 0.5, np.maximum(np.abs(q[..., 1]) - m[1], np.abs(q[..., 2]) - m[2])), "cuero")
    saco(e, (1.5 * k, 0, k), 4.6, 8.6)
    saco(e, (-0.5 * k, 0, 0.5), 4.4, 8, lleno="paja")
    saco(e, (-0.3 * k, 0, k), 3.6, 6.5, lleno="rojo")
    # Una lanza apoyada y una horca.
    e.pon(e.hueso((1.75 * k, 0.6, -8), (1.05 * k, 27, 0.5), 0.55), "viga")
    for v in (-1.8, 0, 1.8):
        e.pon(e.tubo([(1.05 * k + v * 0.5, 26, 0.4), (1.02 * k + v, 28.5, 1), (0.9 * k + v, 33, 1.6)], [0.5, 0.5, 0.3]), "acero")
    return e


def tablero(e, alto=10, material="madera"):
    """La mesa de los talleres."""
    e.pon(e.bloque((0, alto - 1.2, 0), (23, 1.2, 7.4), 0.3), material)
    for x in (-20.5, 20.5):
        for z in (-5.6, 5.6):
            e.pon(e.bloque((x, (alto - 2) / 2, z), (1.3, alto / 2 - 1, 1.3), 0.2), "viga")
        e.pon(e.bloque((x, 3, 0), (0.7, 0.8, 5)), "viga")
    e.pon(e.bloque((0, 3, 2), (20, 0.7, 0.8)), "viga")


def espada(e, a, b, ancho=1.1, puno=5):
    """De la punta, a, al pomo, b."""
    a, b = np.array(a, float), np.array(b, float)
    d = (b - a) / np.linalg.norm(b - a)
    lado = np.cross(d, (0, 0, 1))
    c = b - d * puno
    e.pon(e.hueso(a, c, 0.35, ancho), "acero")
    e.pon(e.hueso(c - lado * 2.9, c + lado * 2.9, 0.75), "oro")
    e.pon(e.hueso(c, b, 0.7), "cuero")
    e.pon(e.bola(b, 1.15), "oro")


def fragua():
    e = Escultura(dado=GRUESO.get("fragua", 0.5))
    x, y, z = xyz(e)
    # El hogar, con su campana.
    e.pon(e.bloque((-13, 6, 1.5), (9.5, 6, 7), 0.6), "muro")
    e.quita(dentro(np.hypot(x + 13, y - 4.5) - 3.6, z + 1))
    e.pon(e.bloque((-13, 12.6, 1), (10.2, 0.9, 7.6), 0.3), "oscura")
    e.quita(e.bloque((-13, 13, 1), (7.6, 1.2, 5)))
    m = np.random.default_rng(2)
    for k in range(40):
        e.pon(e.bola((-13 + 14 * (m.random() - 0.5), 12.4 + m.random() * 1.4, 1 + 9 * (m.random() - 0.5)), 1.2 + m.random() * 0.7), "brasa" if k % 4 else "oscura")
    e.pon(e.bola((-13, 3.6, -1.4), (3.4, 2, 2)), "brasa")
    for a in (-22, -4):
        for b in (-4.6, 7):
            e.pon(e.bloque((a, 17.5, b), (0.9, 5, 0.9)), "hierro")
    s = np.clip((y - 22) / 13, 0, 1)
    campana = dentro(np.abs(x + 13) - 10.4 + 6.6 * s, np.abs(z - 1.5) - 7 + 3.6 * s, 22 - y, y - 38)
    e.pon(campana, "hierro")
    e.pon(e.bloque((-13, 22.4, 1.5), (10.9, 1, 7.6)), "oro")
    # Una espada al rojo entre las brasas.
    e.pon(e.hueso((-14, 14.6, -1), (-6, 14.8, -5.4), 0.7), "brasa")
    e.pon(e.hueso((-6, 14.8, -5.4), (-1.6, 15, -7.8), 0.7), "acero")
    # El yunque en su tocón, con el martillo.
    e.pon(e.disco((8, 3.4, -1), 5.6, 3.4, 0.4), "viga")
    e.pon(e.aro((8, 5, -1), 5.6, 0.6), "hierro")
    e.pon(e.bloque((8, 7.6, -1), (3.8, 0.9, 2.8), 0.3), "hierro")
    e.pon(e.bloque((8, 9.4, -1), (2.2, 1.7, 1.7), 0.2), "hierro")
    e.pon(e.bloque((8.4, 12, -1), (5, 1.5, 2.3), 0.3), "hierro")
    e.pon(e.hueso((3.4, 12.2, -1), (-1.4, 12.9, -1), 1.9, 0.4), "hierro")
    e.pon(e.hueso((8, 14.4, -3), (13.6, 14.6, 1.5), 0.55), "madera")
    e.pon(e.bloque((8, 14.8, -3), (1.3, 1.4, 2.3), 0.2, giro(y=-38)), "acero")
    # El fuelle y el cubo de agua.
    e.pon(e.disco((19, 4, -2), 4, 4, 0.3), "duela")
    e.quita(e.disco((19, 7.6, -2), 3.2, 1))
    for h in (2, 6):
        e.pon(e.aro((19, h, -2), 4, 0.45), "hierro")
    e.pon(e.disco((19, 6.4, -2), 3.2, 0.4), "azul")
    for i, (px, largo) in enumerate(((3, 13), (7.5, 15), (12, 12), (17, 16))):  # herramientas colgadas detrás
        e.pon(e.hueso((px, 26, 6.6), (px, 26 - largo * 0.75, 6.6), 0.55), "madera" if i % 2 else "hierro")
        e.pon(e.bloque((px, 26 - largo * 0.75, 6.4), (1.9, 1.2, 1), 0.2), "acero")
    e.pon(e.bloque((10, 26.4, 7), (11, 0.9, 0.7)), "viga")
    for px in (0, 20):
        e.pon(e.bloque((px, 13, 7), (0.8, 13.4, 0.8)), "viga")
    return e


def escudo_redondo(e, c, r, color, adorno="oro"):
    x, y, z = xyz(e)
    d = np.hypot(x - c[0], y - c[1])
    bulto = c[2] - 1.8 * np.clip(1 - (d / r) ** 2, 0, 1)
    e.pon(dentro(d - r, bulto - 0.9 - z, z - c[2] - 0.6), color)
    cruz = dentro(np.minimum(np.abs(x - c[0]), np.abs(y - c[1])) - 0.8, d - r, z - c[2])
    e.tinta(cruz, "crema")
    e.pon(dentro(np.abs(d - r) - 0.7, np.abs(z - c[2]) - 1.1), adorno)
    e.pon(e.bola((c[0], c[1], c[2] - 2), (1.6, 1.6, 1.2)), adorno)


def armero():
    e = Escultura(dado=GRUESO.get("armero", 0.5))
    # El bastidor, con escudos arriba y las armas de pie.
    for x in (-22, 0, 22):
        e.pon(e.bloque((x, 14, 5), (1.2, 14, 1.4), 0.2), "viga")
    for y in (1.2, 11.5, 27.4):
        e.pon(e.bloque((0, y, 5), (23.4, 1.1, 1.7), 0.2), "madera")
    e.pon(e.bloque((0, 1, 0), (23.4, 1, 6.6), 0.2), "madera")
    escudo_redondo(e, (-13.5, 19.4, 2.6), 6.4, "rojo")
    escudo_redondo(e, (13.5, 19.4, 2.6), 6.4, "azul")
    for i, x in enumerate((-19, -14.6, -10.2, -5.8)):
        espada(e, (x, 2.4, 0.6 - i % 2), (x + 0.6, 19 - i % 2 * 1.5, 2.4), 1.15)
    for i, x in enumerate((5.6, 9.6)):  # hachas
        e.pon(e.hueso((x, 2.2, 0.4), (x, 18.4, 1.8), 0.65), "madera")
        q = e.disco((x - 1.4, 15.6, 1.4), 3.9, 0.55, 0.2, giro(x=90))
        e.pon(dentro(q, e.p[..., 0] - x + 0.2), "acero")
    for i, x in enumerate((15, 18, 21)):  # lanzas, más altas que el bastidor
        e.pon(e.hueso((x, 2, -1), (x - 0.7, 33, 3), 0.6), "madera")
        e.pon(e.hueso((x - 0.7, 33, 3), (x - 0.85, 40 - i, 3.6), 1.5, 0.2), "acero")
        e.pon(e.bola((x - 0.7, 32, 2.9), (1.2, 0.9, 1.2)), "rojo")
    # Un yelmo en el poste del centro.
    e.pon(e.bola((0, 30.6, 3), (4, 4.6, 4.4)), "acero")
    e.pon(e.disco((0, 27.6, 3), 4.1, 1.6), "acero")
    e.quita(e.bloque((0, 30, -1.6), (2.9, 0.55, 1.6)))
    e.pon(e.hueso((0, 33, -1), (0, 27, -1.4), 0.55), "oro")
    e.pon(e.tubo([(0, 35, 1), (0, 38.4, 3.4), (0, 37, 7.6), (0, 32, 9)], [0.8, 1.7, 1.5, 0.6]), "rojo")
    # Un cesto con flechas.
    e.pon(e.disco((1.4, 5, -2.6), 3, 5, 0.3), "cuero")
    for k in range(9):
        a, r = k * 2.4, 0.55 * math.sqrt(k)
        p = (1.4 + r * 1.5 * math.cos(a), 0, -2.6 + r * 1.5 * math.sin(a))
        e.pon(e.hueso((p[0], 9, p[2]), (p[0] * 1.15, 14.4 + k % 3, p[2] * 1.1), 0.4), "madera")
        e.pon(e.bola((p[0] * 1.15, 14 + k % 3, p[2] * 1.1), (0.9, 1.5, 0.9)), "crema" if k % 2 else "rojo")
    return e


def panaderia():
    e = Escultura(dado=GRUESO.get("panaderia", 0.5))
    x, y, z = xyz(e)
    # El horno de leña a la izquierda.
    e.pon(e.bloque((-14, 5, 1), (9, 5, 6.8), 0.5), "muro")
    e.pon(dentro(e.bola((-14, 10, 1), (8.8, 12.5, 6.8)), 10 - y), "piedra")
    boca = np.where(y < 14, np.abs(x + 14) - 4, np.hypot(x + 14, y - 14) - 4)
    e.quita(dentro(boca, 10.6 - y, z - 2))
    e.pon(dentro(np.abs(boca - 0.6) - 0.9, 10 - y, np.abs(z + 4.9) - 1.3), "oscura")
    for k in range(9):
        e.pon(e.bola((-17 + k * 0.75, 11.4 + k % 3 * 0.7, 0.4), 1.2), "brasa")
    e.pon(e.bloque((-14, 25.5, 3), (2.4, 6.5, 2.4), 0.2), "sillar")
    e.pon(e.bloque((-14, 32, 3), (3.1, 0.9, 3.1)), "oscura")
    for k in range(5):  # leña debajo
        e.pon(e.hueso((-18.5 + k * 2.2, 1.6 + k % 2 * 2, -5.4), (-18.5 + k * 2.2, 1.6 + k % 2 * 2, -8.6), 1.15), "viga")
    # La mesa con hogazas, barras y una empanada; y un estante arriba.
    e.pon(e.bloque((10, 8.8, 0), (13, 1.1, 7), 0.3), "madera")
    for a in (-1.5, 21.5):
        for b in (-5.6, 5.6):
            e.pon(e.bloque((a, 4, b), (1.1, 4, 1.1)), "viga")
    for a, b, r in ((1.5, -3, 3.1), (8.4, -3.4, 2.9), (4.8, 2.4, 3.2)):
        e.pon(e.bola((a, 10.8, b), (r, 2.3, r * 0.9)), "pan")
        for m in (-1, 1):
            e.tinta(dentro(np.abs((x - a) + m * (z - b)) - 0.45, 11.9 - y, np.hypot(x - a, z - b) - r * 0.7), "crema")
    for k in range(4):
        a, b = (12.4 + k * 1.9, 11 + 0.5 * (k % 2), -4), (14.6 + k * 1.9, 11 + 0.5 * (k % 2), 3.6)
        e.pon(e.hueso(a, b, 1.15), "pan")
    e.pon(e.disco((20.4, 11, -3.4), 2.4, 0.8, 0.3), "pan")
    e.pon(e.bloque((10, 23, 5), (13, 0.8, 3), 0.2), "madera")
    for a in (-1.6, 21.6):
        e.pon(e.bloque((a, 16, 6.4), (0.9, 7.4, 0.9)), "viga")
    for k, a in enumerate((0, 4.4, 8.6, 12.6)):
        e.pon(e.bola((a, 25.2, 4.6), (2, 1.8, 2)), "pan")
    for a, m in ((16.4, "azul"), (20, "crema")):
        e.pon(e.bola((a, 26, 4.8), (1.8, 2.2, 1.8)), m)
        e.pon(e.disco((a, 28.4, 4.8), 1, 0.7), m)
    saco(e, (17.4, 0, 0), 3.8, 7, lleno="crema")
    saco(e, (4, 0, 0.6), 3.6, 6.4)
    # La pala, apoyada.
    e.pon(e.hueso((-2.6, 0.6, -5), (-3.4, 27, 4), 0.55), "madera")
    e.pon(e.bloque((-3.5, 30, 5), (2.6, 3.6, 0.5), 0.3, giro(x=18)), "madera")
    return e


def fruteria():
    e = Escultura(dado=GRUESO.get("fruteria", 0.5))
    x, y, z = xyz(e)
    # Dos filas de cajones inclinados hacia quien mira.
    m = np.random.default_rng(12)
    e.pon(e.bloque((0, 3.4, 2), (22.6, 3.4, 5.6), 0.2), "madera")
    frutas = (("manzana", 1.55), ("naranja", 1.6), ("uva", 0.95), ("pera", 1.5), ("limon", 1.4), ("col", 2.5))
    for fila, (h, zc) in enumerate(((8.4, -3.6), (15.4, 3.4))):
        for i, cx in enumerate((-15.2, 0, 15.2)):
            g = giro(x=-20)
            e.pon(e.bloque((cx, h, zc), (7.3, 2.6, 4.8), 0.2, g), "duela")
            q = e._local((cx, h + 1.4, zc), g)
            e.quita(dentro(np.abs(q[..., 0]) - 6.5, np.abs(q[..., 2]) - 4, -1.4 - q[..., 1]))
            nombre, r = frutas[(i + fila * 3) % 6]
            paso = r * 1.85
            for a in np.arange(-6.3 + r, 6.4 - r + 0.01, paso):
                for b in np.arange(-3.9 + r, 4 - r + 0.01, paso):
                    p = np.array((cx, h + 1.4, zc)) + g @ np.array((a + 0.3 * (m.random() - 0.5), 0.5 + 0.7 * m.random(), b))
                    e.pon(e.bola(p, (r, r * (1.25 if nombre == "pera" else 0.95), r)), nombre)
                    if nombre == "pera":
                        e.pon(e.bola(p + (0, r, 0), r * 0.62), nombre, 0.5)
        if fila:
            e.pon(e.bloque((0, 6.4, 4.2), (22.6, 6.4, 3.4), 0.2), "madera")
    # Una balanza y una calabaza a los pies.
    for a in (-22.6, 22.6):
        e.pon(e.bloque((a, 14, 6.6), (0.9, 14, 0.9)), "viga")
    e.pon(e.bloque((0, 27.4, 6.6), (23.5, 0.9, 1)), "viga")
    for k in range(9):  # ristras de ajos y pimientos
        a = -20 + k * 5
        e.pon(e.hueso((a, 27, 6), (a, 20.6, 5.4), 0.4), "cuerda")
        for h in range(4):
            e.pon(e.bola((a + 0.7 * (-1) ** h, 25.4 - h * 1.6, 5.2), (1.05, 1.2, 1)), "crema" if k % 2 else "manzana")
    for k in range(10):
        a = math.radians(k * 36)
        e.pon(e.bola((-17 + 2.1 * math.cos(a), 3.2, -5.4 + 1.5 * math.sin(a)), (2.1, 3, 1.8)), "naranja", 0.25)
    e.pon(e.hueso((-17, 6, -5.4), (-16.4, 7.8, -5.2), 0.7), "verde")
    return e


FRUTAS = dict(manzana=dict(c=(196, 34, 34), brillo=0.4), naranja=dict(c=(236, 130, 28), brillo=0.18), uva=dict(c=(104, 44, 120), brillo=0.35), pera=dict(c=(176, 192, 62), brillo=0.2), limon=dict(c=(244, 214, 52), brillo=0.2),
    col=dict(c=(112, 164, 76), dibujo=lambda x, y, z, g: 0.86 + 0.26 * (np.sin(x * 3.1 + np.sin(z * 2.2)) > 0.2)))


def telas():
    e = Escultura(dado=GRUESO.get("telas", 0.5))
    x, y, z = xyz(e)
    # El telar, con la pieza a medio tejer.
    for a in (-22, -3):
        e.pon(e.bloque((a, 15, 3), (1.2, 15, 1.4), 0.2), "viga")
        e.pon(e.bloque((a, 1, 0), (1.2, 1, 7), 0.2), "viga")
    for h, r in ((29, 1.7), (6, 1.9)):
        e.pon(e.disco((-12.5, h, 3), r, 11.4, 0, giro(z=90)), "madera")
    hilos = dentro(np.abs(x + 12.5) - 7.8, np.abs(z - 2.6) - 0.6, 6 - y, y - 29)
    e.pon(hilos, "hilo")
    pano = dentro(np.abs(x + 12.5) - 7.8, np.abs(z - 2.2) - 0.8, 6 - y, y - 17.5)
    e.pon(pano, "tejido")
    e.pon(e.bloque((-12.5, 18.6, 2), (9.6, 0.9, 1.3), 0.2), "madera")
    e.pon(e.hueso((-9, 20.4, 0.6), (-4.6, 20.6, 0.6), 0.9, 0.5), "oro")
    # El estante de los rollos de tela.
    for a in (2, 22):
        e.pon(e.bloque((a, 13, 3.6), (0.9, 13, 3.6), 0.2), "viga")
    for h in (1, 9.4, 17.6, 25.6):
        e.pon(e.bloque((12, h, 3.6), (10.6, 0.8, 4), 0.2), "madera")
    colores = ("rojo", "crema", "azul", "verde", "oro_tela", "rojo", "azul", "crema", "oro_tela")
    for k, c in enumerate(colores):
        cx, cy = 5.6 + k % 3 * 6.4, 4.6 + k // 3 * 8.3
        d = np.hypot(x - cx, y - cy)
        e.pon(dentro(d - 2.9, np.abs(z - 2.4) - 4.6), c)
        e.tinta(dentro(d - 2.9, np.abs((d * 1.0) % 1.3 - 0.65) - 0.3, z + 1.6), "sombra")
        e.quita(dentro(d - 0.7, z + 1))
    # Cestos con ovillos.
    for a, r in ((-16.5, 4), (-7, 3.6)):
        e.pon(e.disco((a, 2.6, -3.4), r, 2.6, 0.4), "cuerda")
        for k in range(6):
            t = k * math.tau / 5
            p = (a + (0 if k == 5 else math.cos(t) * r * 0.58), 5.4 + (k == 5) * 1.6, -3.4 + (0 if k == 5 else math.sin(t) * r * 0.58))
            e.pon(e.bola(p, 1.6), colores[(k + int(r * 5)) % 5])
    return e


TELAS = dict(oro_tela=dict(c=(222, 168, 52)), sombra=dict(c=(92, 74, 70)), hilo=dict(c=(226, 214, 190), dibujo=lambda x, y, z, g: np.where(x % 1.5 < 0.5, 0.62, 1)),
    tejido=dict(c=(176, 38, 40), dibujo=lambda x, y, z, g: np.where((((np.abs(x + 12.5) + np.abs((y % 8) - 4)) % 4) < 1.1)[:, None], (226, 172, 60), np.where((y % 8 < 1)[:, None], (44, 82, 158), (176, 38, 40)))))


def escribania():
    e = Escultura(dado=GRUESO.get("escribania", 0.5))
    x, y, z = xyz(e)
    m = np.random.default_rng(21)
    # Dos librerías con los libros de verdad, uno a uno.
    for cx in (-15.6, 15.6):
        e.pon(e.bloque((cx, 16, 4), (7.8, 16, 3.6), 0.2), "madera")
        for h in (2, 11.8, 21.6):
            e.quita(e.bloque((cx, h + 4.4, 1), (6.8, 4.1, 3.6)))
            p = cx - 6.6
            while p < cx + 5.6:
                w = 0.6 + 0.5 * m.integers(0, 3) / 2
                alto = 5.4 + 2.4 * m.random()
                c = ("rojo", "azul", "verde", "cuero", "oro_tela")[m.integers(0, 5)]
                e.pon(e.bloque((p + w, h + 0.4 + alto / 2, 2.4), (w, alto / 2, 2.2), 0.15), c)
                e.tinta(dentro(np.abs(x - p - w) - w, np.abs(y - h - alto * 0.8) - 0.45, z - 0.6), "oro")
                p += 2 * w + 0.12
        e.pon(e.bloque((cx, 32.4, 4), (8.6, 0.9, 4.2), 0.3), "viga")
    e.pon(e.bola((-15.6, 36.4, 4), 3.1), "azul")  # un globo terráqueo
    e.tinta(dentro(e.bola((-15.6, 36.4, 4), 3.4), 0.1 - np.sin(x * 1.1) * np.cos(y * 1.3 + z)), "verde")
    e.pon(e.aro((-15.6, 36.4, 4), 3.7, 0.4, giro(x=70)), "oro")
    # El atril, con el libro abierto, y la vela.
    e.pon(e.disco((0, 1, 0), 4.6, 1, 0.3), "viga")
    e.pon(e.hueso((0, 1, 0), (0, 12, 0), 1.3, 1), "madera")
    g = giro(x=-28)
    e.pon(e.bloque((0, 13.6, -0.6), (6.6, 0.8, 4.6), 0.2, g), "madera")
    for q in (-1, 1):
        e.pon(e.bloque((q * 3, 15.1, -0.9), (2.9, 0.8, 3.7), 0.5, g @ giro(z=q * 9)), "pagina")
    e.pon(e.hueso((0.4, 14, -3), (0.4, 11, -5.6), 0.4), "rojo")
    for a, h in ((14, 37.4), (17.4, 36), (11.4, 35.4)):
        e.pon(e.hueso((a, 33, 3), (a, h, 3), 1), "crema")
        e.pon(e.bola((a, h + 1.6, 3), (0.6, 1.2, 0.6)), "llama")
    # Pergaminos en un cubo y un tintero con su pluma.
    e.pon(e.disco((6.4, 3.2, -4), 2.6, 3.2, 0.3), "cuero")
    for k in range(5):
        a = k * math.tau / 5
        e.pon(e.hueso((6.4 + math.cos(a), 4, -4 + math.sin(a)), (6.4 + 2 * math.cos(a), 10 + k % 3, -4 + 2 * math.sin(a)), 0.85), "crema")
    e.pon(e.bloque((-6.6, 1.6, -4), (3, 1.6, 2.4), 0.2), "cuero")
    e.pon(e.bloque((-6.2, 4.4, -4), (2.6, 1.2, 2.2), 0.2, giro(y=14)), "azul")
    return e


LIBROS = dict(pagina=dict(c=(238, 228, 200), dibujo=lambda x, y, z, g: np.where((z % 1.5 < 0.5) & (np.abs(x) > 1) & (np.abs(x) < 5), 0.7, 1)), llama=dict(c=(255, 204, 92), luz=True))


def estandarte():
    """Dos bloques de ancho y seis de largo, colgado de su barra: cae en pliegues y termina en dos puntas."""
    e = Escultura(dado=GRUESO.get("estandarte", 0.5))
    x, y, z = xyz(e)
    onda = 1.0 * np.sin(x * 0.72 + 0.5 * np.sin(y * 0.13)) * np.clip((44 - y) / 14, 0.15, 1) + 0.7 * np.sin(y * 0.2)
    pico = 3 + 7 * np.abs(np.abs(x) - 8.4) / 8.4
    tela = dentro(np.abs(x) - 8.4, y - 44, pico - y)
    e.pon(dentro(tela, np.abs(z - onda) - 0.7), "rojo")
    # La franja, el fleco y el emblema: una corona sobre dos espadas cruzadas.
    e.tinta(dentro(np.abs(x) - 9, np.abs(z - onda) - 1.6, np.minimum(7 - np.abs(x), y - pico - 1.4)), "oro")
    fila = [dentro(np.abs(y - 25.6) - 1.1, np.abs(x) - 4.8)]
    for q in (-1, 0, 1):
        fila.append(dentro(np.abs(x - q * 3.9) - np.clip((32.2 + (q == 0) - y) * 0.42, -1, 1.9), 26 - y))
    e.tinta(dentro(np.minimum.reduce(fila), np.abs(z - onda) - 1.6), "oro")
    for q in (-1, 1):
        u, v = (x * q + (y - 17)) * 0.7071, (-x * q + (y - 17)) * 0.7071
        cruz = np.minimum(dentro(np.abs(v) - 0.7, np.abs(u) - 6.4), dentro(np.abs(u + 3.6) - 0.6, np.abs(v) - 2.1))
        e.tinta(dentro(cruz, np.abs(z - onda) - 1.6), "crema")
    for k in range(12):
        a = -7.7 + k * 1.4
        h = 3 + 7 * abs(abs(a) - 8.4) / 8.4
        e.pon(e.hueso((a, h + 0.4, 0.7 * math.sin(h * 0.2)), (a, h - 2, 0.7 * math.sin(h * 0.2)), 0.45), "oro")
    e.pon(e.disco((0, 44.8, 0), 1.1, 10.6, 0, giro(z=90)), "viga")
    for q in (-1, 1):
        e.pon(e.bola((q * 11, 44.8, 0), 1.8), "oro")
        e.pon(e.hueso((q * 7, 44.8, 0), (q * 7, 45.4, 4), 0.7), "hierro")
    return e


def toldo(color):
    """La lona a rayas de un taller, con la caída y el faldón de ondas. La pared queda detrás."""
    e = Escultura(((-24, 0, -10.5), (24, 24, 10.5)), GRUESO["toldo"])
    x, y, z = xyz(e)
    u = np.clip((z + 9.5) / 19, 0, 1)  # del borde a la pared
    alto = 8 + 12 * u ** 1.25 - 0.9 * np.cos(x * math.pi / 4) * np.sin(u * math.pi) * 0.7
    lona = dentro(np.abs(x) - 23.2, np.abs(z) - 9.5, np.abs(y - alto) - 0.6)
    onda = 3.4 + 1.6 * np.abs(np.sin((x + 23.2) * math.pi / 5.8))
    faldon = dentro(np.abs(x) - 23.2, np.abs(z + 9.3) - 0.5, y - 8.4, 8.4 - onda - y)
    e.pon(np.minimum(lona, faldon), "crema")
    e.tinta(np.where(np.floor((x + 23.2) / 5.8) % 2 == 0, -1.0, 1.0), color)
    e.pon(e.hueso((-23.4, 8.2, -8.6), (23.4, 8.2, -8.6), 0.7), "viga")
    for q in (-1, 1):
        e.pon(e.hueso((q * 22.6, 8.2, -8.6), (q * 22.6, 5, 10), 0.75), "hierro")
        e.pon(e.hueso((q * 22.6, 20, 9.4), (q * 22.6, 4, 10), 0.8), "hierro")
    return e


def tribuna(color):
    """Un tramo de la tribuna del público, colgada del muro: la barandilla con su colgadura, un banco y el dosel. El suelo queda a 14 puntos de la base, y por detrás se sale al paso de ronda."""
    e = Escultura(((-24, 0, -23.25), (24, 48, 23.25)), GRUESO["tribuna"])
    x, y, z = xyz(e)
    lado = np.abs(x) - 24.2
    e.pon(dentro(lado, -19.5 - z, z - 22.8, y - 14, 11.6 - y), "tablon")
    e.pon(dentro(lado, np.abs(z + 19.4) - 1.1, y - 15.6, 10 - y), "viga")
    for q in (-20, 0, 20):  # los jabalcones, hasta el muro
        e.pon(e.hueso((q, 11, -15), (q, 1, 4.6), 1.15), "viga")
        e.pon(e.bloque((q, 10.6, -6), (1.1, 1.2, 13)), "viga")
    # La colgadura: ondas con fleco y, en medio de cada paño, una corona.
    onda = np.abs(np.sin((x + 24) * math.pi / 16))
    fin = 6.6 - 5 * onda
    tela = dentro(lado, np.abs(z + 20.7 - 0.2 * np.sin(x * math.pi / 8)) - 0.55, y - 14.4, fin - y)
    e.pon(tela, color)
    e.tinta(dentro(tela, np.minimum(y - fin - 1.2, 13.2 - y)), "oro")
    for c in (-16, 0, 16):
        puntas = np.minimum.reduce([np.abs(x - c - q * 2.6) + (y - 7.2) * 0.42 for q in (-1, 0, 1)]) - 1.5
        e.tinta(dentro(tela, np.abs(x - c) - 4, 5.2 - y, np.minimum(y - 7.2, dentro(puntas, 7 - y, y - 10.4))), "crema")
    # Una barandilla baja y calada: con ella a la altura de los ojos no se ve el patio.
    e.pon(dentro(lado, np.abs(z + 19.6) - 0.5, np.abs(y - 18.6) - 0.5), "viga")
    for k in range(-3, 4):
        e.pon(e.hueso((k * 7.6, 15, -19.6), (k * 7.6, 18.4, -19.6), 0.5), "viga")
    # Un banco corrido, pegado a la barandilla: más atrás, el suelo de la tribuna tapa el patio.
    za, zb, alto = -14.4, -7, 18.7
    e.pon(dentro(np.abs(x) - 23.4, za - z, z - zb, y - alto + 1.2, alto - 2.6 - y), "tablon")
    for q in (-22.2, -7.4, 7.4, 22.2):
        e.pon(dentro(np.abs(x - q) - 0.9, za + 0.5 - z, z - zb, 14 - y, y - alto + 2), "viga")
    e.pon(dentro(np.abs(x) - 23.4, np.abs(z - zb) - 0.6, alto + 1 - y, y - alto - 6.5), "tablon")
    e.pon(dentro(np.abs(x) - 23.7, np.abs(z - zb) - 0.9, np.abs(y - alto - 6.8) - 0.7), "viga")
    for c in (-17.4, -5.8, 5.8, 17.4):
        e.pon(e.bloque((c, alto - 0.4, (za + zb) / 2 - 0.4), (4.4, 0.9, 3.1), 0.5), color)
        e.pon(e.bloque((c, alto + 3.6, zb - 1), (4, 2.2, 0.8), 0.5), color)
    for q in (-1, 1):  # el dosel, sobre cuatro postes
        for z0, h in ((-18.6, 37.4), (19, 43)):
            e.pon(e.hueso((q * 22.8, 14, z0), (q * 22.8, h, z0), 1.0), "viga")
        e.pon(e.bola((q * 22.8, 38.6, -19), 1.5), "oro")
    u = np.clip((z + 22) / 43, 0, 1)
    alto = 37 + 6.4 * u ** 0.9 - 0.5 * np.cos(x * math.pi / 4) * np.sin(u * math.pi)
    lona = dentro(lado, -22 - z, z - 21, np.abs(y - alto) - 0.6)
    faldon = dentro(lado, np.abs(z + 21.8) - 0.55, y - 37.4, 34.6 - 1.7 * np.abs(np.sin((x + 24) * math.pi / 6)) - y)
    e.pon(np.minimum(lona, faldon), "crema")
    e.tinta(dentro(np.where(np.floor((x + 24) / 6) % 2 == 0, -1.0, 1.0), 32 - y, np.minimum(lona, faldon) - 0.3), color)
    return e


def gargola():
    """Un bicho con alas agarrado a su ménsula, con la boca abierta para echar el agua del tejado."""
    e = Escultura(dado=GRUESO.get("gargola", 0.5))
    pon = e.pon
    pon(e.bloque((0, 8, 17), (6, 7, 5), 0.6), "piedra")
    pon(e.bloque((0, 3.4, 8), (4.6, 2.4, 9), 0.8), "piedra", 1)
    pon(e.bloque((0, 14.4, 17.4), (7, 1.4, 5.4), 0.4), "oscura")
    # cuerpo echado hacia delante, cuello y cabeza
    pon(e.tubo([(0, 12, 12), (0, 14, 5), (0, 15, -2), (0, 18.6, -8)], [5.4, 6, 4.8, 3.2]), "gris")
    pon(e.bola((0, 20.4, -11), (4.2, 3.8, 4.6)), "gris", 1.5)
    pon(e.hueso((0, 20.6, -13), (0, 20.2, -18), 2.9, 2.1), "gris", 1)
    pon(e.hueso((0, 17.6, -11.6), (0, 15.6, -16.8), 2.1, 1.3), "gris", 0.8)
    e.quita(e.hueso((0, 18.2, -13.6), (0, 17.8, -20), 1.1, 1.8))
    for q in (-1, 1):
        for k in range(3):
            pon(e.hueso((q * 1.5, 19.2, -15.4 - k * 1.2), (q * 1.5, 17.4, -15.5 - k * 1.2), 0.5, 0.2), "claro")
        pon(e.bola((q * 2.7, 21.6, -13.4), (1.1, 0.9, 0.9)), "hueco")
        pon(e.hueso((q * 0.8, 23, -14.4), (q * 4, 23.6, -11.6), 0.9), "gris", 0.5)
        pon(e.tubo([(q * 2.6, 23, -9), (q * 5, 27.4, -8), (q * 5.4, 31, -4.6), (q * 3.8, 33, -3)], [1.5, 1.2, 0.8, 0.3]), "claro")
        pon(e.hueso((q * 3.6, 20.6, -9), (q * 8, 22.4, -6.6), 1.3, 0.3), "gris", 0.6)
        # patas delanteras agarradas a la ménsula
        pon(e.tubo([(q * 4, 14, -1), (q * 7, 10.6, -3.4), (q * 5, 6.4, -1.4)], [2.4, 1.8, 1.5]), "gris", 0.8)
        for k in range(3):
            pon(e.hueso((q * (3.6 + k * 1.4), 6, -1.6), (q * (3.6 + k * 1.4), 3.6, -2.8), 0.7, 0.3), "claro")
        pon(e.tubo([(q * 5, 13, 8), (q * 8.4, 14, 4.6), (q * 7, 7, 6.4)], [3.4, 2.6, 1.6]), "gris", 0.8)
        # alas: tres varillas y la membrana, recogida hacia atrás
        a, puntas = np.array((q * 4, 18, 4)), [np.array(v) for v in ((q * 13, 38, 7), (q * 18, 29, 11), (q * 17, 19, 13))]
        for v in puntas:
            pon(e.tubo([a, (a + v) / 2 + (q * 1.5, 2.4, -1), v], [1.5, 1.1, 0.4]), "gris", 0.4)
        x, y, z = xyz(e)
        n = np.cross(puntas[0] - a, puntas[2] - a)
        n = n / np.linalg.norm(n)
        plano = np.abs((x - a[0]) * n[0] + (y - a[1]) * n[1] + (z - a[2]) * n[2] + 1.0 * np.sin(np.hypot(x - a[0], y - a[1]) * 0.4)) - 0.75
        ang, r = np.degrees(np.arctan2(y - a[1], (x - a[0]) * q)), np.hypot(x - a[0], y - a[1])
        lejos = np.interp(ang, (4, 20, 38, 52, 66), (13, 10.6, 17.6, 13.6, 21.6))
        pon(dentro(plano, r - lejos, np.abs(ang - 35) * 0.3 - 9.4), "membrana")
    for k in range(6):  # púas del lomo
        z0 = -6 + k * 3.4
        pon(e.hueso((0, 19.4 - 0.3 * k, z0), (0, 23 - 0.4 * k, z0 + 1.6), 1.0, 0.3), "claro")
    r = e._borroso(np.random.default_rng(6).random(e.n).astype(np.float32), 2)
    e.tinta(np.where((r > 0.545) & (e.p[..., 1] > 12) & (e.d < 1.5), -1.0, 1.0), "musgo")
    return e


GARGOLA = dict(gris=dict(c=(122, 122, 126), brillo=0.07, dibujo=grano(14, 0.16)), claro=dict(c=(168, 164, 156), brillo=0.08), hueco=dict(c=(36, 34, 40)), membrana=dict(c=(98, 98, 108), dibujo=grano(15, 0.14)), musgo=dict(c=(96, 116, 70), dibujo=grano(16, 0.2)))


# --- El menú del día ----------------------------------------------------------------------------------------------

def mejillon():
    """Las dos valvas en uve, con el nácar por dentro y la carne en una."""
    e = Escultura(dado=GRUESO.get("mejillon", 0.5))
    x, y, z = xyz(e)
    for q in (-1, 1):
        a = math.radians(27 * q)
        ancho, largo = x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)
        largo = largo - 1
        # Silueta de mejillón: picuda abajo y redonda arriba.
        medio = 11.2 * np.clip(largo / 40, 0, 1) ** 0.55 * np.clip((41 - largo) / 14, 0, 1) ** 0.5
        k = np.abs(ancho + q * 1.2 * np.sin(np.clip(largo, 0, 41) / 13)) / np.maximum(medio, 0.2)
        fondo = 7.6 * np.sqrt(np.clip(1 - k * k, 0, 1)) * np.clip(largo / 14, 0.25, 1)
        borde = np.where((largo > 0) & (largo < 41), (k - 1) * np.maximum(medio, 0.5) * 0.7, 6)
        valva = dentro(borde, z + 2 - fondo, -2.2 - z)  # maciza por detrás
        e.pon(valva, "concha")
        hueco = dentro(borde + 1.5, -3.6 - z, z + 2 - fondo * 0.62)
        e.quita(hueco)
        e.tinta(dentro(borde + 1.0, z + 0.6 - fondo * 0.62), "nacar")
        if q > 0:
            m = giro(z=-27)
            c = m @ np.array((0, 25, 0))
            e.pon(e.bola((c[0], c[1], 0.4), (6.8, 12, 4), m), "carne")
            c2 = m @ np.array((0.6, 18, 0))
            e.pon(e.bola((c2[0], c2[1], -1.4), (5, 7, 3.4), m), "carne", 1.5)
            u, v = x * m[0, 0] + y * m[1, 0], x * m[0, 1] + y * m[1, 1]
            e.tinta(dentro(np.abs(np.hypot(u / 6.8, (v - 25) / 12) - 0.86) - 0.09, e.d - 1.2, np.where(e.m == e.materiales.index("carne"), -1.0, 1.0)), "volante")
    e.pon(e.bola((0, 3, 1), (4, 3.6, 3.4)), "concha", 1)
    return e


MEJILLON = dict(
    concha=dict(c=(40, 42, 66), brillo=0.75, fino=12, dibujo=lambda x, y, z, g: 0.8 + 0.5 * (np.sin(np.hypot(x, y) * 1.5) > 0.55)),
    nacar=dict(c=(206, 212, 230), brillo=0.5, fino=8, hueco=0.55, dibujo=lambda x, y, z, g: np.clip(np.array((206, 212, 230)) + 26 * np.stack((np.sin(y * 0.3 + x * 0.2), np.sin(y * 0.24 + 2), np.sin(y * 0.3 + 4)), -1), 0, 255)),
    carne=dict(c=(238, 134, 40), brillo=0.45, fino=14, dibujo=grano(17, 0.1)), volante=dict(c=(150, 62, 34), brillo=0.3))


def gamba():
    """Enroscada, con la cabeza a un lado, patas, antenas y la cola en abanico."""
    e = Escultura(dado=GRUESO.get("gamba", 0.5))
    t = np.linspace(-0.15, 4.15, 9)
    r = np.interp(t, (-0.2, 0.7, 2, 3.2, 4.2), (6.4, 7.2, 6.4, 4.8, 3.2))
    cx, cy, radio = 0, 22, 13.2
    p = [(cx + radio * math.cos(a), cy + radio * math.sin(a), 0) for a in t]
    x, y, z = xyz(e)
    ang = np.arctan2(y - cy, x - cx) % math.tau
    ang = np.where(ang > 5.4, ang - math.tau, ang)
    d = np.hypot(np.hypot(x - cx, y - cy) - radio, z * 1.12)
    grueso = np.interp(ang, t, r)
    # Cada anillo monta sobre el siguiente.
    paso = 0.52
    fase = ((ang - 0.95) / paso) % 1
    escalon = np.where((ang > 0.95) & (ang < 3.9), 0.85 * (1 - fase), 0)
    e.pon(np.where((ang > 0.55) & (ang < 4.1), d - grueso - escalon + 0.4, 30), "cascara")
    # Cabeza: carcasa lisa y picuda hacia abajo.
    e.pon(e.tubo([(8.4, 33.5, 0), (13, 26, 0), (14.6, 17, 0), (12, 9, 0)], [6, 7.4, 6.4, 2.6]), "cabeza", 1.2)
    e.pon(e.hueso((17, 17, 0), (14.4, 4.6, 0), 1.6, 0.4), "cabeza", 0.5)
    for q in (-1, 1):
        e.pon(e.hueso((13.6, 13, q * 4), (14, 12, q * 7.4), 1.1), "cabeza")
        e.pon(e.bola((14, 12, q * 8), 2.1), "ojo")
        e.pon(e.tubo([(13, 8.6, q * 2), (20, 5, q * 5), (22.4, 16, q * 7.6), (21, 30, q * 7), (17, 41, q * 5)], [0.8, 0.7, 0.6, 0.5, 0.4]), "cabeza")
        for k in range(5):  # patas
            a = 0.15 + k * 0.22
            o = (cx + 8 * math.cos(a) + 1, cy - 5 + 9 * math.sin(a) - 3, q * 2.6)
            e.pon(e.tubo([o, (o[0] - 5, o[1] - 2, q * 5), (o[0] - 7.4, o[1] - 7, q * 4)], [0.95, 0.75, 0.4]), "pata")
    # Cola en abanico.
    fx, fy = p[-1][0], p[-1][1]
    for k in range(5):
        a = math.radians(-78 + k * 24)
        u = np.array((math.cos(a), math.sin(a), 0))
        c = np.array((fx, fy, 0)) + u * 6.6
        g = np.stack((u, np.cross((0, 0, 1), u), (0, 0, 1)), -1)
        e.pon(e.bola(c, (6.6, 2.3, 1.7), g), "cola")
    return e


GAMBA = dict(
    cascara=dict(c=(240, 128, 78), brillo=0.4, fino=12, dibujo=lambda x, y, z, g: np.where((((np.arctan2(y - 22, x) % math.tau - 0.95) / 0.52) % 1 < 0.2)[:, None], (252, 214, 186), (238, 122, 72)) * (0.94 + 0.12 * (np.sin(z * 2 + x) > 0.4))[:, None]),
    cabeza=dict(c=(222, 72, 44), brillo=0.45, fino=12, dibujo=grano(18, 0.14)), ojo=dict(c=(22, 20, 26), brillo=0.9, fino=8), pata=dict(c=(236, 120, 84), brillo=0.2),
    cola=dict(c=(214, 58, 40), brillo=0.4, dibujo=lambda x, y, z, g: 0.86 + 0.3 * (np.sin(np.arctan2(y - 10, x + 10) * 26) > 0)))


def limon():
    """Media rodaja gruesa, con la corteza rugosa, la piel blanca y los gajos hundidos entre sus telillas."""
    e = Escultura(dado=GRUESO.get("limon", 0.5))
    x, y, z = xyz(e)
    r = np.hypot(x, y)
    a = np.degrees(np.arctan2(y, x))
    e.pon(dentro(r - 23, np.abs(z) - 5 + 1.4 * np.clip((r - 20) / 3, 0, 1) ** 2, 0.2 - y), "corteza")
    e.tinta(dentro(r - 21.4), "blanco")
    gajo = a % 36
    lejos = np.minimum(gajo, 36 - gajo) * math.pi / 180 * r
    pulpa = dentro(r - 19.4, 2.6 - r, 1.0 - lejos, 1.4 - y)
    e.tinta(pulpa, "pulpa")
    e.quita(dentro(pulpa + 0.3, 4.2 + 0.4 * np.sin(r * 1.1 + 3 * np.sin(a * 0.35)) - np.abs(z)), 0.4)
    e.tinta(dentro(r - 19.2, 2.8 - r, 1.2 - lejos, 1.6 - y), "pulpa")
    m = np.random.default_rng(5)
    for k in (0, 2, 3):
        b = math.radians(k * 36 + 18)
        for q in (-1, 1):
            e.pon(e.bola((5.6 * math.cos(b), 5.6 * math.sin(b), q * 4.2), (2.0, 1.0, 0.7), giro(z=math.degrees(b))), "pepita")
    return e


LIMON = dict(corteza=dict(c=(246, 206, 40), brillo=0.3, dibujo=grano(19, 0.16, 0.7)), blanco=dict(c=(250, 246, 226)),
    pulpa=dict(c=(248, 222, 84), brillo=0.35, fino=10, dibujo=lambda x, y, z, g: 0.9 + 0.2 * (np.sin(np.hypot(x, y) * 0.9 + 9 * np.sin(np.arctan2(y, x) * 34)) > 0.1)), pepita=dict(c=(236, 222, 170), brillo=0.3))


def tenedor():
    e = Escultura(((-7, 0, -3), (7, 48, 3)), 0.25)
    x, y, z = xyz(e)
    curva = 0.9 * np.sin(np.clip((y - 26) / 22, 0, 1) * math.pi)
    ancho = np.interp(y, (0, 3, 6, 20, 27, 30.5, 34), (1.0, 2.1, 1.8, 0.9, 1.0, 3.6, 5.2))
    mango = dentro(np.abs(x) - ancho, np.abs(z - curva) - np.interp(y, (0, 8, 25, 34), (0.9, 0.9, 0.8, 0.6)), y - 34.4)
    e.pon(mango, "acero")
    for k in (-3.9, -1.3, 1.3, 3.9):
        e.pon(dentro(np.abs(x - k) - np.interp(y, (33, 45, 47.6), (0.85, 0.7, 0.2)), np.abs(z - curva) - 0.6, 33 - y, y - 47.8), "acero")
    # Un filete dorado y una voluta en el mango.
    e.tinta(dentro(np.abs(np.abs(x) - ancho + 0.55) - 0.25, y - 18, 1.4 - y), "oro")
    for h in (3.4, 5.4, 7.4):
        e.tinta(np.hypot(x, y - h) - 0.6, "oro")
    return e


def cuchillo():
    e = Escultura(((-5, 0, -3), (5, 48, 3)), 0.25)
    x, y, z = xyz(e)
    e.pon(dentro(np.hypot(x / np.interp(y, (0, 2, 10, 18), (2.3, 2.6, 1.9, 2.2)), z / 1.6) * 1.8 - 1.8, y - 18, -y), "madera")
    for h in (4, 9, 14):
        e.tinta(dentro(np.hypot(x, y - h) - 0.7), "oro")
    e.pon(dentro(np.abs(x) - 2.6, np.abs(z) - 1.8, np.abs(y - 18.6) - 1), "oro")
    filo = np.interp(y, (19, 24, 38, 45, 47.8), (2.2, 3.1, 3.2, 1.6, -1.8))
    hoja = dentro(-2.2 - x, x - filo, 19 - y, y - 47.8, np.abs(z) - np.clip((filo - x) * 0.3, 0.13, 0.7))
    e.pon(hoja, "acero")
    return e


def hogaza():
    """La barra de pan, con los cortes abiertos y harina por encima."""
    e = Escultura(((-24, 0, -7.5), (24, 13.5, 7.5)), GRUESO["hogaza"])
    x, y, z = xyz(e)
    zc = 1.6 * np.sin(x * 0.09)
    r = 6.4 * np.sqrt(np.clip(1 - (np.abs(x) / 23.6) ** 3.2, 0, 1)) + 0.01
    e.pon(np.where(r > 0.5, np.hypot((z - zc), (y - 5.4) * 1.05) - r, 5), "pan")
    for k in range(5):
        c = -15 + k * 7.6
        u = (x - c) * 0.8 + (z - zc) * 0.6
        e.quita(dentro(np.abs(u) - 1.1, 8.8 - y, np.abs(z - zc) - 5), 1)
        e.tinta(dentro(np.abs(u) - 1.5, 7.6 - y, np.abs(z - zc) - 4.6), "miga")
    f = e._borroso(np.random.default_rng(3).random(e.n).astype(np.float32), 1)
    e.tinta(dentro(np.where((f > 0.6) & (y > 7) & (e.m == 0), -1.0, 1.0)), "harina")
    return e


PANES = dict(pan=dict(c=(204, 128, 54), brillo=0.15, dibujo=lambda x, y, z, g: np.clip(0.78 + 0.04 * y, 0, 1.12)), miga=dict(c=(246, 222, 170)), harina=dict(c=(236, 206, 158)))


TRIBUNA = dict(tablon=dict(c=(138, 94, 54), brillo=0.06, dibujo=tabla(2, 4)))
TRIBUNA_ESCALA = 5.6 / 3  # cada tramo mide 5,6 bloques de ancho


#: nombre -> (función, colores propios, cuánto se amplía). La comida y los cubiertos de El menú del día, con COMIDA y CUBIERTO de generar_juegos.py.
PIEZAS = {
    "brasero": (brasero, {}, 2), "pozo": (pozo, {}, 2.5), "provisiones": (provisiones, {}, 1.5),
    "fragua": (fragua, {}, 1.5), "armero": (armero, {}, 1.5), "panaderia": (panaderia, {}, 1.5), "fruteria": (fruteria, FRUTAS, 1.5), "telas": (telas, TELAS, 1.5), "escribania": (escribania, {**TELAS, **LIBROS}, 1.5),
    "estandarte": (estandarte, {}, 2), "gargola": (gargola, GARGOLA, 1.5),
    "toldo_rojo": (partial(toldo, "rojo"), {}, 2), "toldo_azul": (partial(toldo, "azul"), {}, 2),
    "tribuna_roja": (partial(tribuna, "rojo"), TRIBUNA, TRIBUNA_ESCALA), "tribuna_azul": (partial(tribuna, "azul"), TRIBUNA, TRIBUNA_ESCALA),
    "mejillon": (mejillon, MEJILLON, 3.4 * 0.72), "gamba": (gamba, GAMBA, 4 * 0.72), "limon": (limon, LIMON, 4 * 0.72), "tenedor": (tenedor, {}, 12.7 * 0.45), "cuchillo": (cuchillo, {}, 12.7 * 0.45), "hogaza": (hogaza, PANES, 7),
}


def hacer(nombre):
    f, propios, escala = PIEZAS[nombre]
    e = f().tallar({**TODO, **propios})
    caras, lado = e.escribir(f"juego/{nombre}")
    if "--fotos" in sys.argv:
        for g in (25, -50):
            e.foto(g, 14, 9).save(Path(sys.argv[sys.argv.index("--fotos") + 1]) / f"{nombre}_{g}.png")
    return nombre, caras, lado


def main():
    cuales = [n for n in PIEZAS if "--solo" not in sys.argv or n in sys.argv]
    with ProcessPoolExecutor(4) as p:
        for r in p.map(hacer, cuales):
            print(*r, flush=True)


if __name__ == "__main__":
    main()
