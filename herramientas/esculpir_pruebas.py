#!/usr/bin/env python3
"""Lo que cae en las pruebas de acción de las misiones (mod/.../ciudad/Caidas.java): el paracaídas, el cartucho y las marcas del suelo.

La marca de donde hay que ponerse es un cuadrado, como una zona de entrega, y la de peligro, un estallido: se distinguen por la forma y no solo por el color.
Se modelan con escultor.py, con el centro en y = 24. PIEZAS dice cuánto se amplía cada una: un punto son ESCALA / 16 bloques.
Después: generar_bedrock.py. Con --fotos CARPETA las dibuja sin abrir el juego; con --solo NOMBRES hace solo esas.
"""
import math
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura
from esculpir_juegos import dentro, grano, xyz

LLANA = ((-24, 22, -24), (24, 26, 24))

PALETA = dict(
    oro=dict(c=(226, 160, 34), brillo=0.15, dibujo=grano(4, 0.05)), marfil=dict(c=(222, 214, 194), dibujo=grano(5, 0.05)), marino=dict(c=(34, 52, 104), dibujo=grano(6, 0.05)),
    rojo=dict(c=(214, 48, 38), brillo=0.25, fino=14, dibujo=grano(7, 0.05)), cuerda=dict(c=(180, 150, 100)), negro=dict(c=(40, 40, 50), brillo=0.2), chispa=dict(c=(255, 214, 92), luz=True),
)


def llana(e):
    """Una plancha: se ve igual desde arriba y desde abajo."""
    e.d = np.maximum(e.d, np.abs(e.p[..., 1] - 24) - 0.5)
    return e


def paracaidas():
    """Ocho gajos dorados y marfil, con el borde ondulado, y las cuerdas hasta las cuatro esquinas de la caja."""
    e = Escultura(((-24, 0, -24), (24, 48, 24)), 1)
    x, y, z = xyz(e)
    r, a = np.hypot(x, z), np.degrees(np.arctan2(x, z)) % 360
    gajo = np.abs((a + 22.5) % 45 - 22.5) / 22.5  # 0 en el centro del gajo y 1 en la costura.
    # El borde sube en el centro de cada gajo, y la tela se abomba entre costura y costura.
    alto = 25.0 + 2.4 * (1 - gajo**2)
    fuera = np.sqrt((r / (22.6 + 0.9 * (1 - gajo**2))) ** 2 + ((y - 25) / 20.5) ** 2)
    tela = dentro(np.abs(fuera - 0.965) * 21 - 0.9, alto - y, 2.6 - r)
    e.pon(tela, "marfil")
    e.tinta(dentro(tela - 0.4, np.where(np.floor(((a + 22.5) % 360) / 45).astype(int) % 2 == 0, -1.0, 1.0)), "oro")
    e.tinta(dentro(tela - 0.4, y - alto - 1.5), "marino")
    for k in range(8):
        g = math.radians(45 * k + 22.5)
        esquina = (math.copysign(5.5, math.sin(g)), 1, math.copysign(5.5, math.cos(g)))
        e.pon(e.hilo((22.0 * math.sin(g), 25.5, 22.0 * math.cos(g)), esquina, 0.45), "cuerda")
    return e


def cartucho():
    """Tres cartuchos atados, con la mecha encendida."""
    e = Escultura(((-10, 4, -10), (10, 46, 10)), 0.5)
    for k in range(3):
        g = math.radians(120 * k)
        c = (4.3 * math.sin(g), 20, 4.3 * math.cos(g))
        e.pon(e.disco(c, 4.0, 13, 0.9), "rojo")
        e.pon(e.disco((c[0], 33, c[2]), 2.9, 0.8, 0.3), "marfil")
    for h in (13, 27):
        x, y, z = xyz(e)
        e.pon(dentro(e.d - 0.7, np.abs(y - h) - 1.3), "negro")
    e.pon(e.tubo([(0, 32, 0), (0.6, 36, 0.4), (2.6, 39, 1.2), (3.4, 41, 1.4)], [0.9, 0.8, 0.8, 0.8]), "cuerda")
    e.pon(e.bola((3.6, 42, 1.5), 1.9), "chispa")
    return e


def entrega():
    """Un cuadrado de cuatro bloques: las esquinas macizas, el borde a trazos y una flecha hacia dentro en cada lado."""
    e = Escultura(LLANA, 0.5)
    x, y, z = xyz(e)
    ax, az = np.abs(x), np.abs(z)
    lejos, cerca = np.maximum(ax, az), np.minimum(ax, az)
    borde = dentro(lejos - 23.5, 20.3 - lejos)
    e.pon(dentro(borde, 12 - cerca), "oro")
    e.pon(dentro(borde, cerca - 8), "oro")
    e.pon(dentro(lejos - 20.3, 19 - lejos, 12 - cerca), "marino")
    # Cada flecha apunta al centro.
    e.pon(dentro(np.abs(lejos - 11.5 - cerca) - 1.7, cerca - 5), "marfil")
    return llana(e)


def peligro():
    """Un estallido de diez puntas: rojo, con el filo marfil y una exclamación."""
    e = Escultura(LLANA, 0.5)
    x, _, z = xyz(e)
    r, a = np.hypot(x, z), np.degrees(np.arctan2(x, z)) % 360
    pico = 1 - np.abs((a + 18) % 36 - 18) / 18
    canto = 16.5 + 7.0 * pico
    e.pon(dentro(r - canto, canto - 4.6 - r), "rojo")
    e.pon(dentro(r - canto + 4.6, canto - 5.9 - r), "marfil")
    # Con la punta de arriba hacia z negativa: en Aros se gira hacia quien mira.
    e.pon(dentro(np.abs(x) - np.interp(z, (-9.5, 2.5), (2.6, 1.4)), -9.5 - z, z - 2.5), "rojo")
    e.pon(dentro(np.hypot(x, z - 7) - 2.3), "rojo")
    return llana(e)


def sombra(medio):
    """La de la caja, en Bedrock: crece a saltos, porque allí una figura no cambia de tamaño."""
    e = Escultura(LLANA, 0.5)
    x, _, z = xyz(e)
    e.pon(np.maximum(np.abs(x), np.abs(z)) - medio, "negro")
    return llana(e)


#: nombre -> (función, cuánto se amplía)
PIEZAS = {"prueba_paracaidas": (paracaidas, 1.1), "prueba_cartucho": (cartucho, 1.0), "prueba_entrega": (entrega, 4 / 3), "prueba_peligro": (peligro, 7 / 3), **{f"prueba_sombra_{k}": (lambda m=m: sombra(m), 1) for k, m in enumerate((4, 8, 14))}}


def main():
    for nombre, (f, _) in PIEZAS.items():
        if "--solo" in sys.argv and nombre not in sys.argv:
            continue
        e = f().tallar(PALETA)
        print(nombre, *e.escribir(f"juego/{nombre}"), flush=True)
        if "--fotos" in sys.argv:
            e.foto(25, 62 if "entrega" in nombre or "peligro" in nombre else 10, 9).save(Path(sys.argv[sys.argv.index("--fotos") + 1]) / f"{nombre}.png")


if __name__ == "__main__":
    main()
