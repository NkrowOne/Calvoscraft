#!/usr/bin/env python3
"""Ivy de obras: su modelo del juego con casco, chaleco reflectante y un mazo. Es la que avisa de las actualizaciones (juego/Reinicio.java).

Saca el retrato de los avisos (herramientas/retrato_ivy_obras.png) y los fotogramas de la pantalla de espera (cliente/EsperaPropia.java).
"""
import json
import math

import numpy as np
from PIL import Image

from retrato_ivy import RAIZ, RES, Foto, giro

AMARILLO, NARANJA, PLATA, LIMA = (255, 200, 40), (255, 122, 38), (226, 234, 244), (236, 244, 120)
HIERRO, MANGO, NEGRO = (112, 122, 142), (150, 98, 54), (34, 38, 52)
PIXEL = 0.9375  # lo que mide un píxel de la piel
HOMBRO = np.array([4.6875, 20.625, 0.0])
CARAS = ("north", "south", "east", "west", "up", "down")


def textura(color, ancho, alto, semilla, dibujo=None):
    """Píxeles como los de la piel: cada uno con un tono algo distinto, con luz arriba a la izquierda."""
    azar = np.random.default_rng(semilla)
    im = np.zeros((alto, ancho, 4))
    for j in range(alto):
        for i in range(ancho):
            c = dibujo(i, j) if dibujo else color
            luz = 1 + 0.07 * (1 - (i + j) / max(1, ancho + alto - 2)) + azar.uniform(-0.025, 0.025)
            im[j, i] = (*np.clip(np.array(c) * luz, 0, 255), 255)
    return im


def caja(foto, a, b, color, dibujo=None, caras=CARAS):
    a, b = np.array(a, float), np.array(b, float)
    w, h, d = (max(1, round(q / PIXEL)) for q in b - a)
    for k, cara in enumerate(caras):
        an, al = (d, h) if cara in ("east", "west") else (w, d) if cara in ("up", "down") else (w, h)
        foto.cara(cara, a, b, textura(color, an, al, k + round(10 * abs(a).sum()), (lambda i, j, c=cara, an=an, al=al: dibujo(c, i, j, an, al)) if dibujo else None), (0, 0, 1, 1))


def casco(foto):
    osc = tuple(round(c * 0.88) for c in AMARILLO)
    claro = (255, 222, 104)
    caja(foto, (-4.75, 27.55, -4.75), (4.75, 28.35, 4.75), osc)
    caja(foto, (-4.1, 27.55, -6.6), (4.1, 28.25, -4.7), osc)  # la visera
    caja(foto, (-4.55, 28.35, -4.55), (4.55, 30.65, 4.55), AMARILLO)
    caja(foto, (-3.95, 30.65, -3.95), (3.95, 31.5, 3.95), AMARILLO)
    caja(foto, (-2.9, 31.5, -2.9), (2.9, 32.2, 2.9), AMARILLO)
    # Los tres nervios
    for x, ancho in ((0, 0.75), (2.35, 0.4), (-2.35, 0.4)):
        alto = 32.75 if x == 0 else 32.05
        caja(foto, (x - ancho, 28.35, -4.95), (x + ancho, 30.7, 4.95), claro)
        caja(foto, (x - ancho, 30.7, -4.3), (x + ancho, 31.8 if x == 0 else 31.75, 4.3), claro)
        if x == 0:
            caja(foto, (x - ancho, 31.8, -3.2), (x + ancho, alto, 3.2), claro)


def chaleco(foto):
    def tela(cara, i, j, an, al):
        return LIMA if j in (3, 5, al - 5, al - 3) else PLATA if j in (4, al - 4) else NARANJA
    for x0, x1 in ((1.05, 4.15), (-4.15, -1.05)):
        caja(foto, (x0, 10.9, -2.5), (x1, 22.55, -2.05), NARANJA, tela)
        caja(foto, (x0, 10.9, 2.05), (x1, 22.55, 2.5), NARANJA, tela)
        caja(foto, (x0, 22.45, -2.5), (x1, 22.95, 2.5), NARANJA)
    caja(foto, (-1.05, 10.9, 2.05), (1.05, 21.6, 2.5), NARANJA, tela)
    for x0, x1 in ((3.95, 4.4), (-4.4, -3.95)):
        caja(foto, (x0, 10.9, -2.5), (x1, 18.2, 2.5), NARANJA, tela)


def mazo(foto, mano, gira):
    """Con el mango a lo largo de x desde la mano."""
    foto.postura = (gira, mano)
    x, y, z = mano
    caja(foto, (x - 2.2, y - 0.45, z - 0.45), (x + 8.2, y + 0.45, z + 0.45), MANGO)
    caja(foto, (x + 5.6, y - 3.1, z - 1.7), (x + 9.0, y + 3.1, z + 1.7), HIERRO)
    for s in (-1, 1):
        caja(foto, (x + 5.35, y + s * 2.75 - 0.55, z - 1.95), (x + 9.25, y + s * 2.75 + 0.55, z + 1.95), (164, 174, 194))


def pieza(foto, nombre, ejes):
    foto.modelo(f"ivy/{nombre}", np.array(ejes["cabeza" if nombre.startswith("cabeza") else nombre]) - 8)


def figura(lado, alto, corte, brazo=138, mango=100, cara="contenta", vuelta=-18, cabeceo=6, ladea=0.0, piernas=False):
    """@param brazo cuánto lo levanta hacia fuera, en grados  @param mango hacia dónde apunta el mazo: 0, hacia fuera; 90, hacia arriba"""
    ejes = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ivy.json").read_text())
    foto = Foto(lado, alto, corte, math.radians(vuelta), math.radians(cabeceo))
    for p in ("pierna_derecha", "pierna_izquierda") if piernas else ():
        pieza(foto, p, ejes)
    pieza(foto, "torso", ejes)
    chaleco(foto)
    foto.postura = (giro("z", math.radians(-8)), HOMBRO * (-1, 1, 1))
    pieza(foto, "brazo_izquierdo", ejes)
    levanta = giro("z", math.radians(brazo))
    foto.postura = (levanta, HOMBRO)
    pieza(foto, "brazo_derecho", ejes)
    mano = levanta @ np.array([0.45, -10.0, 0.0]) + HOMBRO
    mazo(foto, mano, giro("z", math.radians(mango)))
    foto.postura = (giro("z", math.radians(ladea)), np.array([0, 22.5, 0]))
    pieza(foto, f"cabeza_{cara}", ejes)
    casco(foto)
    foto.postura = None
    return foto


def bloque(foto, x, y, z, lado):
    """El bloque de tierra con hierba en el que trabaja."""
    hierba, tierra = (108, 186, 74), (134, 94, 62)

    def lados(cara, i, j, an, al):
        if cara == "up":
            return hierba if (i * 7 + j * 5) % 6 else (132, 208, 92)
        return hierba if j < 2 + (i * 5 % 3 == 0) else ((146, 104, 70), (146, 104, 70), (134, 94, 62), (122, 84, 56), (160, 118, 82))[(i * 31 + j * 17 + i * j * 7 + len(cara)) % 11 % 5]
    caja(foto, (x - lado / 2, y - lado, z - lado / 2), (x + lado / 2, y, z + lado / 2), tierra, lados)


#: El golpe: cuánto levanta el brazo, hacia dónde apunta el mazo, cuánto ladea la cabeza y con qué cara. Lo que dura cada uno, en EsperaPropia.java.
GOLPE = [(138, 104, 3, "contenta"), (128, 92, 2, "contenta"), (104, 48, 0, "contenta"), (78, 0, -4, "feliz"), (84, 12, -3, "feliz"), (112, 62, 0, "contenta")]


def retrato(alto):
    """El de los avisos: medio cuerpo con el mazo en alto, sin nada de aire alrededor."""
    im = figura(round(alto * 30 / 16.4), 30, 16.6, brazo=112, mango=97, vuelta=-16).revelar()
    return im.crop(im.getbbox())


def trabajando(alto):
    """Los fotogramas de Ivy dándole al mazo, todos con el mismo encuadre, cortados por abajo donde acaba el bloque."""
    lado, unidades = round(alto * 60 / 29), 60
    fotos = []
    for brazo, mango, ladea, gesto in GOLPE:
        foto = figura(lado, unidades, -99, brazo, mango, gesto, vuelta=-14, cabeceo=8, ladea=ladea, piernas=True)
        bloque(foto, 20.2, 14.6, 0, 9.4)
        fotos.append(foto.revelar())
    cajas = [f.getbbox() for f in fotos]
    suelo = fotos[0].crop((0, 0, lado * 2 // 5, fotos[0].height)).getbbox()[3] - lado // 50  # por donde acaba el bloque: lo demás queda detrás de la cinta
    marco = (min(c[0] for c in cajas), min(c[1] for c in cajas), max(c[2] for c in cajas), suelo)
    return [f.crop(marco) for f in fotos]


def main():
    retrato(600).save(RAIZ / "herramientas/retrato_ivy_obras.png", optimize=True)
    carpeta = RES / "textures/gui/obras"
    carpeta.mkdir(exist_ok=True)
    for i, f in enumerate(trabajando(400)):
        f.quantize(256, Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(carpeta / f"{i}.png", optimize=True)
        (carpeta / f"{i}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


if __name__ == "__main__":
    main()
