#!/usr/bin/env python3
"""Los monolitos de la ciudad, para ir de un barrio a otro (ver Monolitos.java): dos hojas de piedra que suben girando y, entre ellas, un cristal del color del barrio.
8 puntos son un bloque: miden 6 bloques de alto. El cristal va aparte porque da vueltas.

  python3 monolito.py
"""
import numpy as np

from calvomatica import MARMOL, ORO
from escultor import Escultura, alrededor, giro
from plano_ciudad import BARRIOS

CAJA = ((-24, 0, -24), (24, 48, 24))
CENTRO = 25.0  # a qué altura flota el cristal
PIEDRA = dict(c=(44, 56, 98), brillo=0.4, veta=True, fino=16)
#: De qué color es cada cristal: el del cartel de su barrio, más vivo, y dorado en la plaza («centro»).
COLORES = {**BARRIOS, "centro": (255, 196, 64)}


def cuerpo():
    e = Escultura(CAJA)
    x, y, z = (e.p[..., k] for k in range(3))
    e.pon(e.disco((0, 0.9, 0), 12.6, 0.9, 0.3), "marmol")
    e.pon(e.disco((0, 2.2, 0), 10.8, 0.9, 0.3), "piedra")
    e.pon(e.aro((0, 2.9, 0), 10.2, 0.5), "oro")
    e.pon(e.bola((0, 2.4, 0), (7.4, 3.0, 7.4)), "piedra", 0.8)
    # Las hojas: a cada altura, lo que se apartan del centro, su grueso y su ancho; todo ello girado un poco más cuanto más arriba.
    hs = (1, 4, 9, 16, 24, 32, 39, 44, 47)
    sale, grueso, ancho = (np.interp(y, hs, v).astype(np.float32) for v in ((3.0, 4.6, 7.4, 9.2, 9.6, 8.4, 5.6, 2.8, 1.2), (3.0, 2.9, 2.7, 2.4, 2.2, 1.9, 1.5, 1.0, 0.4), (5.0, 5.4, 5.8, 5.8, 5.2, 4.3, 3.1, 1.8, 0.5)))
    a = np.radians(np.interp(y, (0, 47), (-38, 62))).astype(np.float32)
    u, w = x * np.cos(a) + z * np.sin(a), -x * np.sin(a) + z * np.cos(a)
    for s in (-1, 1):
        q = np.sqrt(((s * u - sale + 0.033 * w * w) / grueso) ** 2 + (w / ancho) ** 2)
        d = np.maximum((q - 1) * np.minimum(grueso, ancho) * 0.8, y - 47).astype(np.float32)
        e.pon(d, "piedra", 0.6)
        e.tinta(np.maximum(d - 0.3, np.maximum(ancho * 0.8 - np.abs(w), 4.4 - y)).astype(np.float32), "oro")
    return e


def cristal():
    e = Escultura(((-12, 8, -12), (12, 42, 12)))
    x, y, z = (e.p[..., k] for k in range(3))
    k = np.arange(6) * np.pi / 3
    lados = np.stack([x * np.cos(v) + z * np.sin(v) for v in k])
    cara, q = lados.argmax(0), lados.max(0)
    dy = y - CENTRO
    d = (q / 4.4 + np.where(dy > 0, dy / 12.0, -dy / 9.0) - 1) * 3.7
    e.pon(d.astype(np.float32), "cristal")
    e.tinta(np.where((cara % 2 == 0) ^ (dy > 0), d - 0.6, 9).astype(np.float32), "claro")
    e.tinta(np.maximum(d - 0.6, np.abs(dy) - 0.45).astype(np.float32), "filo")
    e.pon(e.aro((0, CENTRO, 0), 6.6, 0.42, giro(18, 0, 14)), "oro")
    return e


def paleta(c):
    c = np.array(c, float)
    vivo = lambda k: tuple(int(v) for v in np.clip(c + (255 - c) * k, 0, 255))
    return dict(piedra=PIEDRA, marmol=MARMOL, oro=ORO, cristal=dict(c=vivo(0.05), luz=True), claro=dict(c=vivo(0.3), luz=True), filo=dict(c=vivo(0.75), luz=True))


def main():
    fuera = alrededor((34, 90), (5, 25, 50, 80), 16)
    e = cuerpo()
    e.tallar(paleta((0, 0, 0)))
    e.aligerar(fuera)
    print("cuerpo", *e.escribir("monolito/cuerpo"))
    for n, c in COLORES.items():
        e = cristal()
        e.tallar(paleta(c))
        e.aligerar(fuera)
        print(n, *e.escribir(f"monolito/{n}", (0, CENTRO, 0)))


if __name__ == "__main__":
    main()
