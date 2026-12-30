#!/usr/bin/env python3
"""Dibuja el cartel de «Obra de la semana», que se levanta sobre la entrada de la parcela que gana el concurso (Laureada.java). Es igual por delante y por detrás.

  python3 generar_concurso.py [--foto CARPETA]
"""
import sys

import numpy as np

from escultor import Escultura, giro
from generar_recompensas import ORO2
from generar_torneo import AZUL
from gran_calva import ORO

LETRAS = {
    "A": "01110 10001 10001 11111 10001 10001 10001",
    "B": "11110 10001 10001 11110 10001 10001 11110",
    "D": "11110 10001 10001 10001 10001 10001 11110",
    "E": "11111 10000 10000 11110 10000 10000 11111",
    "L": "10000 10000 10000 10000 10000 10000 11111",
    "M": "10001 11011 10101 10101 10001 10001 10001",
    "N": "10001 11001 11001 10101 10011 10011 10001",
    "O": "01110 10001 10001 10001 10001 10001 01110",
    "R": "11110 10001 10001 11110 10100 10010 10001",
    "S": "01111 10000 10000 01110 00001 00001 11110",
    " ": "000 000 000 000 000 000 000",
}


def rotulo(e, texto, y, punto, z, gordo=0.5):
    """Letras en relieve por las dos caras. y: su borde de arriba; punto: lo que mide cada punto; z: hasta dónde sobresalen."""
    filas = ["0".join(LETRAS[c].split()[f] for c in texto) for f in range(7)]
    ancho = len(filas[0]) * punto
    d = np.full(e.n, 1.0, np.float32)
    x0, y0, z0 = (e.p[..., k] for k in range(3))
    # Quien mira de frente tiene su izquierda en las x mayores; por detrás, al revés.
    for lado in (-1, 1):
        i = np.floor((x0 * lado + ancho / 2) / punto).astype(int)
        j = np.floor((y - y0) / punto).astype(int)
        dentro = (i >= 0) & (i < len(filas[0])) & (j >= 0) & (j < 7) & (z0 * lado > 0) & (np.abs(z0) < z) & (np.abs(z0) > z - gordo - 0.5)
        mapa = np.array([[c == "1" for c in f] for f in filas])
        d[dentro & mapa[np.clip(j, 0, 6), np.clip(i, 0, len(filas[0]) - 1)]] = -0.4
    return d


def estrella(e, c, r, medio):
    """De cinco puntas, de pie."""
    x, y, z = (e.p[..., k] - c[k] for k in range(3))
    a = (np.arctan2(x, y) + np.pi / 5) % (2 * np.pi / 5) - np.pi / 5
    q = np.hypot(x, y)
    u, v = q * np.cos(a), np.abs(q * np.sin(a))
    # De la punta (r, 0) al hueco entre dos puntas.
    hueco = 0.45 * r
    hx, hy = hueco * np.cos(np.pi / 5), hueco * np.sin(np.pi / 5)
    n = np.array((hy, r - hx)) / np.hypot(hy, r - hx)
    return np.maximum((u - r) * n[0] + v * n[1], np.abs(z) - medio * np.clip(1.25 - q / r, 0.35, 1))


def rama(e, q):
    """Media corona de laurel que sale de la estrella hacia un lado, tumbada sobre el marco."""
    e.pon(e.tubo([(q * (4 + t * 14.5), 24.1 + 1.6 * np.sin(t * np.pi) - 0.6 * t, 0) for t in np.linspace(0, 1, 7)], [0.5] * 7), "oro2")
    for n in range(5):
        x, y = q * (4.6 + n * 2.9), 24.1 + 1.6 * np.sin((n * 2.9 + 0.6) / 14.5 * np.pi) - 0.12 * n
        for lado in (1, -1) if n else (1,):
            g = giro(z=q * (-90 + lado * 42))
            e.pon(e.bola(np.array((x, y, 0)) + g @ np.array((0, 2.0, 0)), (0.95, 2.3, 0.9), g), "oro" if lado > 0 else "oro2")
    e.pon(e.bola((q * 19.4, 23.9, 0), (1.9, 0.85, 0.9)), "oro")


def cartel():
    e = Escultura(((-23, -7, -4), (23, 34, 4)))
    for q in (-1, 1):  # los pies, que entran en la piedra del arco
        e.pon(e.bloque((q * 9, 0.5, 0), (1.1, 7, 1.1), 0.3), "oro2")
    e.pon(e.bloque((0, 14.8, 0), (22, 8.2, 1.6), 1.2), "oro")
    e.quita(e.bloque((0, 14.8, -2.1), (20.6, 6.8, 1.0), 0.6))
    e.quita(e.bloque((0, 14.8, 2.1), (20.6, 6.8, 1.0), 0.6))
    e.pon(e.bloque((0, 14.8, 0), (20.8, 7.0, 1.1), 0.4), "azul")
    e.pon(rotulo(e, "OBRA", 20.5, 1.0, 1.6), "letras")
    e.pon(rotulo(e, "DE LA SEMANA", 12.5, 0.5, 1.6), "crema")
    for q in (-1, 1):
        rama(e, q)
    e.pon(estrella(e, (0, 27.4, 0), 5.4, 1.8), "oro")
    return e, dict(oro=ORO, oro2=ORO2, azul=AZUL, letras=dict(c=(255, 200, 84), brillo=0.25), crema=dict(c=(255, 243, 217), brillo=0.1))


def main():
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    e, paleta = cartel()
    e.tallar(paleta, dos_caras=True)
    print("cartel", *e.escribir("concurso/cartel", (0, 16, 0)))
    if fotos:
        e.foto(0, 4, 14).save(f"{fotos}/cartel-frente.png")
        e.foto(200, 8, 14).save(f"{fotos}/cartel-detras.png")


if __name__ == "__main__":
    main()
