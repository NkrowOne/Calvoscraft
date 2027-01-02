#!/usr/bin/env python3
"""Dibuja las piezas de cristal de las canciones: las púas que vienen por el mástil de la guitarra (cliente/Mastil.java) y la corchea hueca de la fila de quienes tocan juntos (cliente/Atriles.java).

  python3 herramientas/generar_mastil.py

pua: el cristal, en grises, que el juego tiñe del color que toque. pua_luz: los reflejos, blancos, que van encima sin teñir. pua_hueco: su contorno, por donde hay que tocarlas. pua_lleno: lo mismo, lleno.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

DONDE = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/textures/gui/mastil"
ANCHO, ALTO, FINO = 192, 160, 3
# Lo que se aplasta al verla tumbada y lo que tiene de canto, en la altura del dibujo.
TUMBA, CANTO = .74, .17


def disco(x, y, a, b, radio):
    """Distancia a un círculo que pasa por esos dos puntos y deja dentro el centro: negativa por dentro."""
    (ax, ay), (bx, by) = a, b
    mx, my = (ax + bx) / 2, (ay + by) / 2
    largo = np.hypot(bx - ax, by - ay)
    nx, ny = -(by - ay) / largo, (bx - ax) / largo
    if nx * -mx + ny * -my < 0:
        nx, ny = -nx, -ny
    h = np.sqrt(radio ** 2 - (largo / 2) ** 2)
    return np.hypot(x - mx - nx * h, y - my - ny * h) - radio


def junta(a, b, k):
    """El mayor de los dos, con la esquina redonda."""
    h = np.clip(.5 + .5 * (a - b) / k, 0, 1)
    return b + (a - b) * h + k * h * (1 - h)


def pua(x, y):
    izq, der, punta = (-.93, -.62), (.93, -.62), (0, 1.06)
    return junta(junta(disco(x, y, izq, der, 2.6), disco(x, y, der, punta, 2.5), .3), disco(x, y, punta, izq, 2.5), .3)


def palo(x, y, a, b, r):
    """Distancia a un palo de ese radio, de un punto a otro."""
    (ax, ay), (bx, by) = a, b
    t = np.clip(((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2), 0, 1)
    return np.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay)) - r


def funde(a, b, k):
    """El menor de los dos, unidos como dos gotas."""
    h = np.clip(.5 + .5 * (b - a) / k, 0, 1)
    return b + (a - b) * h - k * h * (1 - h)


def corchea(x, y):
    # La cabeza, tumbada; el palo, y el rabo, que baja curvándose.
    gira = -.38
    cx, cy = x + .28, y - .62
    u, v = cx * np.cos(gira) - cy * np.sin(gira), cx * np.sin(gira) + cy * np.cos(gira)
    d = (np.hypot(u / .44, v / .33) - 1) * .36
    d = funde(d, palo(x, y, (.09, .5), (.09, -.86), .085), .07)
    a, b, c, e = np.array([(.1, -.84), (.13, -.42), (.86, -.3), (.44, .3)])
    t = np.linspace(0, 1, 22)[:, None]
    curva = (1 - t) ** 3 * a + 3 * (1 - t) ** 2 * t * b + 3 * (1 - t) * t * t * c + t ** 3 * e
    rabo = np.min([palo(x, y, u, v, .13 - .085 * k / 20) for k, (u, v) in enumerate(zip(curva, curva[1:]))], axis=0)
    d = funde(d, rabo, .05)
    return d


def pasa(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def guarda(nombre, gris, alfa):
    alto, ancho = gris.shape
    gris, alfa = np.clip(gris, 0, 1), np.clip(alfa, 0, 1)
    bloque = lambda m: m.reshape(alto // FINO, FINO, ancho // FINO, FINO).mean((1, 3))
    a = bloque(alfa)
    g = np.where(a > 1e-4, bloque(gris * alfa) / np.maximum(a, 1e-4), 1)
    im = np.stack([g, g, g, a], -1)
    Image.fromarray(np.round(im * 255).astype(np.uint8), "RGBA").save(DONDE / f"{nombre}.png", optimize=True)
    (DONDE / f"{nombre}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True, "clamp": True}}))


def cristal(nombre, forma, tumba, canto_de, centro, relleno=True):
    """Una pieza, vista con esa inclinación y con ese canto. Sin relleno, solo su hueco."""
    y, x = np.mgrid[0:ALTO * FINO, 0:ANCHO * FINO] + .5
    # La cara de arriba, centrada; el canto asoma por debajo.
    escala = .40 * ANCHO * FINO
    x = (x - ANCHO * FINO / 2) / escala
    alza = (y - ALTO * FINO * centro) / escala
    v = alza / tumba
    cara = lambda baja: forma(x, (alza - baja) / tumba)
    d = cara(0)
    borde = 1.2 / (.40 * ANCHO)
    dentro = pasa(borde, -borde, d)
    canto = np.zeros_like(d)
    for baja in np.linspace(0, canto_de, 24):
        canto = np.maximum(canto, pasa(borde, -borde, cara(baja)))

    # El relieve del borde, para saber por dónde le da la luz, que viene de arriba a la izquierda.
    alto = np.sqrt(np.clip(-d / .2, 0, 1))
    ny, nx = np.gradient(alto, 1 / escala)
    le_da = np.clip((-nx * .55 - ny * .83) / 9 * -1, -1, 1)
    abajo = (v + 1) / 2
    filo = np.exp(d / .05) * (d <= 0)
    halo = np.exp(d / .2) * (d <= 0)
    gris_cara = .5 + .26 * pasa(.1, 1, abajo) + .42 * filo + .16 * halo + .2 * le_da
    alfa_cara = .74 + .22 * halo + .2 * filo
    # El canto: más oscuro, con un hilo de luz en su borde de abajo.
    hilo = np.exp(-((cara(canto_de) + .035) / .03) ** 2)
    gris_canto = .3 + .5 * hilo
    alfa_canto = .9 * canto
    gris = gris_cara * dentro + gris_canto * (1 - dentro)
    if relleno:
        guarda(nombre, gris, np.maximum(alfa_cara * dentro, alfa_canto * (1 - dentro)))

    # Los reflejos: una media luna arriba y un destello.
    luna = np.exp(-((d + .16) / .05) ** 2) * pasa(.25, .9, -v * .9 - x * .45 + .1)
    barre = np.exp(-(((x * .8 + v) + .12) / .13) ** 2) * .28 * pasa(-.02, -.22, d)
    punto = np.exp(-(((x + .47) / .1) ** 2 + ((v + .42) / .06) ** 2)) * .95
    if relleno:
        guarda(f"{nombre}_luz", np.ones_like(d), (luna * .85 + barre + punto) * dentro)

    # El hueco: su contorno, de luz, y un fondo casi transparente.
    linea = np.exp(-(d / .035) ** 2)
    resplandor = .34 * np.exp(-np.abs(d) / .11)
    guarda(f"{nombre}_hueco", np.ones_like(d), linea * .95 + resplandor + .1 * dentro)
    if relleno:
        # Lo mismo, lleno: cuando se pisa su número.
        guarda(f"{nombre}_lleno", np.ones_like(d), dentro * (.3 + .7 * np.exp(d / .22)))


def main():
    DONDE.mkdir(parents=True, exist_ok=True)
    cristal("pua", pua, TUMBA, CANTO, .45)
    cristal("corchea", corchea, .92, .1, .47, relleno=False)


if __name__ == "__main__":
    main()
