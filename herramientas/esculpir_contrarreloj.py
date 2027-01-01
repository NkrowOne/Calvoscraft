#!/usr/bin/env python3
"""Las piezas de la Contrarreloj (mod/.../ciudad/Aros.java): los aros que hay que cruzar, los que lanzan, el de llegada y el cronómetro de cada salida.

Se modelan con escultor.py, con el centro en y = 24 y el frente hacia z negativa. PIEZAS dice cuánto se amplía cada una: un punto son ESCALA / 16 bloques.
Después: generar_bedrock.py. Con --fotos CARPETA las dibuja sin abrir el juego; con --solo NOMBRES hace solo esas.
"""
import math
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura, giro
from esculpir_juegos import dentro, grano, xyz

CAJA = ((-25, -1, -6), (25, 49, 6))
#: La circunferencia por la que va el grueso del aro.
RADIO = 20.0

PALETA = dict(
    oro=dict(c=(236, 176, 62), metal=0.55, brillo=0.55, fino=14), marino=dict(c=(34, 52, 104), brillo=0.35, fino=12), marfil=dict(c=(244, 238, 222), brillo=0.25, dibujo=grano(4, 0.06)),
    negro=dict(c=(38, 40, 52), brillo=0.35, fino=12), rojo=dict(c=(206, 58, 46), brillo=0.35, fino=12), blanco=dict(c=(246, 244, 238), brillo=0.3, fino=12), cabo=dict(c=(222, 190, 128), dibujo=lambda x, y, z, g: 0.88 + 0.2 * (np.sin((x + y + z) * 2.2) > 0)),
    pluma=dict(c=(250, 247, 238), brillo=0.15), sombra=dict(c=(206, 206, 214)), turquesa=dict(c=(42, 150, 158), brillo=0.4, fino=12), esfera=dict(c=(250, 246, 234), brillo=0.15), aguja=dict(c=(200, 52, 40), brillo=0.3),
)


def polar(e):
    """Lo que se aleja del centro, el ángulo desde arriba hacia la derecha de quien lo mira, en grados, y el grueso."""
    x, y, z = xyz(e)
    return np.hypot(x, y - 24), np.degrees(np.arctan2(x, y - 24)) % 360, z


def redondo(r, z, medio, grueso, canto=1.2):
    """Un aro de sección rectangular con los cantos matados."""
    a, b = np.abs(r - RADIO) - (medio - canto), np.abs(z) - (grueso - canto)
    return np.hypot(np.maximum(a, 0), np.maximum(b, 0)) + np.minimum(np.maximum(a, b), 0) - canto


def encoger(e, cuanto, y=24.0):
    """Lo que admite el juego mide 48 puntos de lado: lo que no cabe se modela a su tamaño y se reduce al final."""
    for q in (e.a, e.b, e.p):
        q[..., 1] -= y
        q *= cuanto
        q[..., 1] += y
    e.dado *= cuanto
    return e


def cada(a, n, desde=0.0):
    """Cuánto falta, en grados, hasta la más cercana de n marcas repartidas."""
    paso = 360 / n
    return np.abs((a - desde + paso / 2) % paso - paso / 2)


def aro():
    """De oro, con ocho placas azules y un remache en cada una."""
    e = Escultura(CAJA, 1)
    r, a, z = polar(e)
    e.pon(redondo(r, z, 2.1, 2.0), "oro")
    placa = cada(a, 8) * math.pi / 180 * RADIO
    e.pon(dentro(placa - 3.6, redondo(r, z, 2.9, 2.9)), "marino")
    e.pon(dentro(np.abs(placa - 4.1) - 0.6, redondo(r, z, 3.2, 3.2)), "oro")
    e.tinta(dentro(np.hypot(placa, r - RADIO) - 1.3, 2 - np.abs(z)), "oro")
    return e


def impulso():
    """El que lanza: turquesa, con flechas hacia arriba por los dos lados y un par de alas."""
    e = Escultura(((-44, -1, -6), (44, 53, 6)), 1)
    x, y, _ = xyz(e)
    r, a, z = polar(e)
    for s in (-1, 1):
        # Tres plumas largas y, encima, otras tres más cortas.
        for k, (largo, sube, baja) in enumerate(((21, 20, 0), (18, 13, 5), (14, 7, 10))):
            base = (s * 20, 30 - baja * 0.9, 1.5)
            punta = (s * (20 + largo), 30 - baja * 0.9 + sube, 2.2)
            medio = (s * (20 + largo * 0.55), 30 - baja * 0.9 + sube * 0.28, 2.0)
            e.pon(e.tubo([base, medio, punta], [3.0, 2.9, 1.0]), "pluma")
            e.tinta(e.tubo([base, medio, punta], [0.7, 0.7, 0.4]) - 0.2, "sombra")
        for largo, sube, baja in ((10, 9, 1), (8, 5, 6), (6, 2, 11)):
            base = (s * 20, 30 - baja * 0.9, -0.4)
            e.pon(e.hueso(base, (s * (20 + largo), 30 - baja * 0.9 + sube * 0.7, 0), 2.6, 1.4), "pluma")
        e.pon(e.bola((s * 21.5, 26.5, 0), (3.2, 7.5, 3.4)), "oro")
    e.pon(redondo(r, z, 2.4, 2.6), "turquesa")
    e.pon(dentro(np.abs(np.abs(r - RADIO) - 2.6) - 0.6, np.abs(z) - 3.0), "oro")
    # Las flechas suben por cada lado hasta juntarse arriba.
    lado = np.where(a > 180, 360 - a, a)
    sube = (180 - lado) * math.pi / 180 * RADIO
    punta = (sube + 1.5 * np.abs(r - RADIO)) % 10.47
    e.tinta(dentro(np.abs(punta - 5) - 1.5, np.abs(r - RADIO) - 1.9), "blanco")
    return e


def meta():
    """El de llegada: a cuadros blancos y negros entre dos filos de oro."""
    e = Escultura(CAJA, 1)
    r, a, z = polar(e)
    e.pon(redondo(r, z, 3.4, 2.6, 0.8), "blanco")
    casilla = np.floor(a / (360 / 32)).astype(int) + (r > RADIO).astype(int)
    e.tinta(dentro(np.where(casilla % 2 == 0, -1.0, 1.0)), "negro")
    e.pon(dentro(np.abs(np.abs(r - RADIO) - 3.7) - 0.7, np.abs(z) - 3.2), "oro")
    return e


def flotador():
    """Un salvavidas: cuatro franjas rojas, y el cabo alrededor."""
    e = Escultura(CAJA, 1)
    r, a, z = polar(e)
    e.pon(np.hypot(r - RADIO, z * 0.95) - 3.7, "blanco")
    e.tinta(dentro(cada(a, 4, 45) - 21), "rojo")
    e.pon(dentro(cada(a, 4, 45) * math.pi / 180 * RADIO - 1.3, np.hypot(r - RADIO, z * 0.95) - 4.3), "cabo")
    # El cabo cuelga suelto entre una atadura y la siguiente.
    vaiven = np.cos(np.radians((a - 45) * 4))
    e.pon(np.hypot(r - RADIO - 4.1 + 0.5 * vaiven, z) - 0.9, "cabo")
    return e


def cronometro():
    """El de la salida: un cronómetro sobre una columna, con dos banderas a cuadros cruzadas detrás. Se lee por los dos lados."""
    e = Escultura(((-22, 0, -9), (22, 58, 9)), 0.5)
    x, y, z = xyz(e)
    # La columna.
    e.pon(dentro(np.maximum(np.abs(x), np.abs(z)) - np.interp(y, (0, 2.6, 2.61, 4.4), (8.5, 8.5, 7.3, 7.3)), y - 4.4, -y), "marino")
    e.pon(dentro(np.maximum(np.abs(x), np.abs(z)) - 7.7, np.abs(y - 4.9) - 0.5), "oro")
    e.pon(dentro(np.hypot(x, z) - np.interp(y, (5, 8, 17, 20), (4.4, 2.8, 2.5, 3.6)), 5 - y, y - 20), "marino")
    for h in (9.0, 17.5):
        e.pon(e.aro((0, h, 0), 2.9, 0.75), "oro")
    # Las banderas, cruzadas por detrás de la esfera: el asta sube en diagonal y el paño cae hacia fuera.
    for s in (-1, 1):
        a, b = np.array((-s * 5, 13, s * 1.3)), np.array((s * 14.5, 56, s * 1.3))
        e.pon(e.hilo(a, b, 0.75), "oro")
        e.pon(e.bola(b + (0, 0.6, 0), 1.35), "oro")
        u = (b - a) / np.linalg.norm(b - a)
        v = np.array((s * abs(u[1]), -abs(u[0]), 0))
        q = e.p - b.astype(np.float32)
        baja, sale = -(q @ u.astype(np.float32)), q @ v.astype(np.float32)
        onda = s * 1.3 + 0.9 * np.sin(sale * 0.55 + baja * 0.12)
        pano = dentro(np.abs(baja - 8.2) - 6.4, -sale, sale - 11.5, np.abs(z - onda) - 0.55)
        e.pon(pano, "blanco")
        cuadro = np.floor((baja - 1.8) / 3.2).astype(int) + np.floor(sale / 2.9).astype(int)
        e.tinta(dentro(pano - 0.3, np.where(cuadro % 2 == 0, -1.0, 1.0)), "negro")
    # La caja, la esfera por los dos lados y los botones.
    r, a = np.hypot(x, y - 33), np.degrees(np.arctan2(x, y - 33)) % 360
    e.pon(dentro(np.hypot(np.maximum(r - 12.4, 0), np.maximum(np.abs(z) - 2.4, 0)) - 1.6), "oro")
    e.quita(dentro(r - 11.2, 3.0 - np.abs(z)))
    e.tinta(dentro(r - 11.4, 2.4 - np.abs(z)), "esfera")
    e.pon(dentro(np.abs(x) - 1.6, np.abs(z) - 1.6, np.abs(y - 48.2) - 1.6), "oro")
    e.pon(dentro(np.abs(x) - 2.8, np.abs(z) - 2.2, np.abs(y - 50.6) - 1.1), "marino")
    for s in (-1, 1):
        g = giro(z=-s * 42)
        e.pon(e.bloque((s * 10.6, 44.8, 0), (1.3, 2.3, 1.3), 0.3, g), "marino")
    marca = np.where(cada(a, 4) < 0.5, 0, cada(a, 12)) * math.pi / 180 * r
    e.tinta(dentro(marca - 0.55, np.where(cada(a, 4) < 15, 7.6, 8.9) - r, r - 10.4, 2.4 - np.abs(z), np.abs(z) - 3.4), "negro")
    # Media esfera turquesa: lo que lleva corrido. La aguja, en lo que marca cada lado.
    for s in (-1, 1):
        b = (360 - a) % 360 if s > 0 else a
        e.tinta(dentro(b - 62, r - 7.0, 2.4 - z * s, z * s - 3.4), "turquesa")
        g = math.radians(62) * -s
        e.pon(e.hilo((0, 33, s * 3.0), (9.4 * math.sin(g), 33 + 9.4 * math.cos(g), s * 3.0), 0.5), "aguja")
        e.pon(e.bola((0, 33, s * 3.0), (1.3, 1.3, 0.8)), "oro")
    return e


#: nombre -> (función, cuánto se amplía)
PIEZAS = {"crono_aro": (aro, 1.35), "crono_impulso": (impulso, 1.5 / 0.54), "crono_meta": (meta, 1.6), "crono_flotador": (flotador, 1.9 / 0.92), "crono_salida": (cronometro, 1)}
#: Cuánto se reducen al final y desde qué altura.
REDUCIDAS = {"crono_impulso": (0.54, 24), "crono_flotador": (0.92, 24), "crono_salida": (0.8, 0)}


def main():
    for nombre, (f, _) in PIEZAS.items():
        if "--solo" in sys.argv and nombre not in sys.argv:
            continue
        e = f().tallar(PALETA)
        if nombre in REDUCIDAS:
            encoger(e, *REDUCIDAS[nombre])
        print(nombre, *e.escribir(f"juego/{nombre}"), flush=True)
        if "--fotos" in sys.argv:
            for g in (25, 200):
                e.foto(g, 10, 9).save(Path(sys.argv[sys.argv.index("--fotos") + 1]) / f"{nombre}_{g}.png")


if __name__ == "__main__":
    main()
