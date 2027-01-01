#!/usr/bin/env python3
"""Qué parte de la pista se ve desde cada asiento del público de /juegos. Necesita numba.

Traza un rayo desde los ojos de quien está sentado hasta la cabeza y el pecho de alguien de pie en una de cada cuatro casillas de la pista.
Un asiento vale si ve al menos la mitad. Hay que pasarlo cada vez que se toca un escenario con «asientos» en juegos.json.
"""
import math
import sys
from pathlib import Path

import numba as nb
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import generar_juegos as g  # noqa: E402

OJOS = 1.02  # sobre el cojín
MINIMO = 50
DEJAN_VER = ("barrier", "water", "iron_bars", "iron_chain", "lantern", "vine", "fern", "short_grass", "tall_grass", "glass", "torch")


@nb.njit(parallel=True)
def ver(opaco, ojos, metas, m):
    r = np.zeros((len(ojos), len(metas)), np.bool_)
    for i in nb.prange(len(ojos)):
        for k in range(len(metas)):
            d = metas[k] - ojos[i]
            n, libre = int(np.sqrt((d ** 2).sum()) / 0.1), True
            for s in range(4, n - 2):
                p = ojos[i] + d * s / n
                a, b, c = int(np.floor(p[0])) + m, int(np.floor(p[1])), int(np.floor(p[2])) + m
                if 0 <= a < opaco.shape[0] and 0 <= b < opaco.shape[1] and 0 <= c < opaco.shape[2] and opaco[a, b, c]:
                    libre = False
                    break
            r[i, k] = libre
    return r


def medir(e, suelo, radio, frente, zocalo):
    """frente, zocalo: a qué distancia del centro está el borde de la grada, y hasta qué altura tapa. En la fortaleza, hacia el lado inclinado."""
    m = e.W.shape[0] // 2
    opaco = np.array([not (b == "air" or any(q in b.partition("[")[0] for q in DEJAN_VER)) for b in e.paleta])[e.W]
    metas = []
    for x in range(-radio, radio + 1, 2):
        for z in range(-radio, radio + 1, 2):
            if math.hypot(x + 0.5, z + 0.5) >= radio:
                continue
            for y in range(suelo, suelo - 5, -1):  # la coronilla cae hacia los lados
                if opaco[x + m, y, z + m]:
                    if not opaco[x + m, y + 1 : y + 3, z + m].any():
                        metas += [(x + 0.5, y + 2.55, z + 0.5), (x + 0.5, y + 1.9, z + 0.5)]
                    break
    metas, ojos = np.array(metas), np.array([(a[0], a[1] + OJOS, a[2]) for a in e.asientos])
    v = ver(opaco, ojos, metas, m)
    for i, o in enumerate(ojos):  # lo que tapa el borde de la propia grada
        va = metas - o
        if frente < 25:
            hacia = np.sign(o[[0, 2]]) * 0.7071
            t = (frente - o[[0, 2]] @ hacia) / (va[:, [0, 2]] @ hacia)
        else:
            a, b, c = (va[:, [0, 2]] ** 2).sum(1), (va[:, [0, 2]] * o[[0, 2]]).sum(1), o[0] ** 2 + o[2] ** 2 - frente ** 2
            t = (-b - np.sqrt(np.maximum(0, b * b - a * c))) / a
        v[i] &= ~((t > 0) & (t < 1) & (o[1] + va[:, 1] * t < zocalo))
    return v.reshape(len(ojos), -1, 2).any(2).mean(1) * 100


if __name__ == "__main__":
    mal = 0
    def decir(nombre, e, *resto):
        global mal
        c = medir(e, *resto)
        mal += (c < MINIMO).sum()
        print(f"{nombre}: {len(c)} asientos; se ve de media el {c.mean():.0f} % de la pista, y desde el peor, el {c.min():.0f} %")

    for nombre, f, radio, frente, zocalo in (("sarten", g.sarten, 16, 26.8, 0.5), ("fortaleza", g.fortaleza, 24, 21.7, 0.6), ("calva", g.calva, 13, 26.8, 0.5), ("plato", g.plato, 17, 26.8, 0.5), ("lienzo", g.lienzo, 18, 26.8, 0.5)):
        e, suelo, _ = f()
        decir(nombre, e, suelo, radio, frente, g.GRADA[nombre] + 1 + zocalo)
    e = g.menu()[0]
    todos = e.asientos
    for k, suelo in enumerate(g.PISOS):  # cada anillo, con su piso
        e.asientos = [a for a in todos if a[6] == k]
        decir(f"menu, piso {k + 1}", e, suelo, 15, 26.8, suelo + g.PALCOS[k] + 1.5)
    sys.exit(int(mal > 0))
