#!/usr/bin/env python3
"""Retrato de la Calvomática para su menú: fotografía la misma escultura que hay en la plaza (calvomatica.py, con escultor.py). python3 retrato_calvomatica.py salida.png"""
import sys

import numpy as np
from PIL import Image

from calvomatica import maquina
from escultor import giro

ALTO = 900  # píxeles


def rayos(e, vuelta, cabeceo, w, h, escala, centro):
    """Color y transparencia de lo primero que encuentra cada píxel, con la sombra de cada cara."""
    g = giro(cabeceo, vuelta)
    va = g @ np.array((0, 0, 1.0))
    # Quien mira de frente a la figura tiene la x negativa a su derecha.
    lado, sube = g @ np.array((-1.0, 0, 0)), g @ np.array((0, 1.0, 0))
    ys, xs = np.mgrid[0:h, 0:w]
    p = centro + ((xs - w / 2 + 0.5) / escala)[..., None] * lado + ((h / 2 - ys - 0.5) / escala)[..., None] * sube - va * 60
    p = p.reshape(-1, 3)
    sale = np.zeros((len(p), 4), np.float32)
    vivos = np.arange(len(p))
    n = np.array(e.n)
    antes = np.floor((p - e.a) / e.dado).astype(int)
    for _ in range(int(120 / 0.2)):
        p[vivos] += va * 0.2
        c = np.floor((p[vivos] - e.a) / e.dado).astype(int)
        ok = ((c >= 0) & (c < n)).all(1)
        dado = np.zeros(len(vivos), bool)
        dado[ok] = e.lleno[tuple(c[ok].T)]
        if dado.any():
            q = vivos[dado]
            col = e.color[tuple(c[dado].T)]
            cruza = c[dado] - antes[q]
            k = np.where(cruza[:, 1] != 0, 1.1, np.where(cruza[:, 0] != 0, 0.88, 1.0))[:, None]
            sale[q, :3], sale[q, 3] = np.clip(col[:, :3] * k, 0, 255), col[:, 3]
        antes[vivos] = c
        vivos = vivos[~dado]
        if not len(vivos):
            break
    return Image.fromarray(sale.reshape(h, w, 4).astype(np.uint8), "RGBA")


def main(archivo):
    e, v, paleta = maquina()
    e.tallar(paleta)
    v.tallar(paleta)
    escala = ALTO / 74
    datos = (16, 9, round(50 * escala), ALTO, escala, np.array((0, 35.2, 0)))
    im = rayos(e, *datos)
    im.alpha_composite(rayos(v, *datos))
    im.save(archivo, optimize=True)


if __name__ == "__main__":
    main(sys.argv[1])
