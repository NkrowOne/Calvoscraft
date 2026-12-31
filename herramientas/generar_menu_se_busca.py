#!/usr/bin/env python3
"""Dibuja «Se busca»: los carteles, a quién se busca y cuánto se paga. Mismo sistema que generar_menu_monedas.py; el fondo, la cabecera y los botones son los de las misiones.

La cabeza de cada cartel es un objeto del juego, ampliado (modelo «cabeza_grande»).
    python3 generar_menu_se_busca.py
"""
import json
import math
import random

from PIL import Image, ImageDraw, ImageFont

from generar_menu_ivy import BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, ORO, RAIZ, RES, SS, SUAVE, TITULO, Lienzo, moneda, piezas, velo
from generar_menu_misiones import DATOS, FINO
from generar_menu_monedas import LETRAS

PAPEL, PAPEL2, SOMBRA, TINTA, SELLO = (238, 214, 166), (222, 190, 134), (150, 108, 62), (74, 42, 20), (158, 43, 37)
COLUMNAS = (7, 61, 115)
PAREJAS = (4, 94)
FILAS = [35.6 + 18 * n for n in range(4)]


def oeste(l, t, x, y, tam, color, ancho=None):
    """Una palabra con letra de cartel del Oeste, centrada y, si se pide, ajustada a ese ancho."""
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/rye.ttf"), round(tam * E * SS))
    a, b, c, d = f.getbbox(t)
    m = Image.new("L", (c - a, d - b))
    ImageDraw.Draw(m).text((-a, -b), t, font=f, fill=255)
    if ancho:
        m = m.resize((round(ancho * E * SS), m.height), Image.Resampling.LANCZOS)
    im = Image.new("RGBA", m.size, color + (255,))
    im.putalpha(m)
    l.pegar(im, x - m.width / (2 * E * SS), y - m.height / (2 * E * SS))


def borde(x, y, w, h, semilla):
    """El contorno de un papel viejo: recto, con mordiscos pequeños."""
    r = random.Random(semilla)
    p = []
    for (ax, ay), (bx, by) in zip(((x, y), (x + w, y), (x + w, y + h), (x, y + h)), ((x + w, y), (x + w, y + h), (x, y + h), (x, y))):
        n = round(math.hypot(bx - ax, by - ay) / 3)
        for k in range(n):
            q = k / n
            fuera = r.uniform(-0.5, 0.35)
            dx, dy = (by - ay) / (n * 3), -(bx - ax) / (n * 3)
            p.append((ax + (bx - ax) * q + dx * fuera, ay + (by - ay) * q + dy * fuera))
    return p


def papel(l, x, semilla):
    papel_ = borde(x + 2.6, 36.8, 48.8, 68.4, semilla)
    l.forma([(a + 0.7, b + 1.2) for a, b in papel_], (8, 12, 26))
    l.forma(papel_, SOMBRA)
    l.forma([(x + 27 + (a - x - 27) * 0.972, 71 + (b - 71) * 0.98) for a, b in papel_], lambda y: tuple(round(p + (q - p) * min(1, max(0, (y - 37) / 68))) for p, q in zip(PAPEL, PAPEL2)) + (255,))


def cartel(x, semilla):
    """El papel, el marco de la foto y la moneda. La cara, el nombre y la cifra los pone el juego."""
    l = Lienzo(x, 34, 54, 73)
    papel(l, x, semilla)
    oeste(l, "SE BUSCA", x + 27, 43.6, 8.4, TINTA, 41)
    for y in (48.9, 49.9):
        l.caja(x + 6.5, y, 41, 0.35, 0, TINTA)
    l.caja(x + 11.6, 51.6, 30.8, 29.4, 0.8, TINTA)
    l.caja(x + 12.6, 52.6, 28.8, 27.4, 0.4, (196, 158, 104))
    l.disco(x + 27, 66, 12.6, (212, 178, 122))
    moneda(l, x + 14.6, 97.6, 4)
    l.caja(x + 6.5, 90.9, 41, 0.35, 0, SOMBRA)
    l.disco(x + 27.2, 38.7, 1.5, (60, 34, 18))
    l.disco(x + 26.9, 38.3, 1.3, (176, 52, 44))
    l.disco(x + 26.5, 37.9, 0.4, (236, 150, 140))
    return l.lista()


def libre(x):
    """Un hueco en el tablón."""
    l = Lienzo(x, 34, 54, 73)
    l.caja(x + 2.6, 36.8, 48.8, 68.4, 3, (20, 28, 50))
    paso = 4.4
    for k in range(int(44 / paso)):
        for y in (38.2, 103.2):
            l.caja(x + 5.6 + k * paso, y, 2.4, 0.6, 0.3, LINEA)
    for k in range(int(62 / paso)):
        for q in (x + 4, x + 49.4):
            l.caja(q, 40.6 + k * paso, 0.6, 2.4, 0.3, LINEA)
    l.disco(x + 27, 66, 8.6, CARTA2)
    l.caja(x + 22.4, 65.2, 9.2, 1.6, 0.8, SUAVE)
    l.caja(x + 26.2, 61.4, 1.6, 9.2, 0.8, SUAVE)
    l.texto("Ofrecer", x + 27, 84.6, 6.2, SUAVE, "ms")
    l.texto("recompensa", x + 27, 91.4, 6.2, SUAVE, "ms")
    return l.lista()


def ficha(x, y):
    """Uno de los conectados: a la izquierda va su cabeza."""
    l = Lienzo(x, round(y - 1.6), 78, 18)
    l.caja(x + 1.6, y + 0.6, 75, 16, 4.6, (10, 16, 32))
    l.caja(x + 1.6, y, 75, 15.8, 4.6, CARTA2)
    l.caja(x + 2.4, y + 0.8, 73.4, 14.2, 3.9, CARTA)
    return l.lista()


def reparto():
    """Encima de los importes: qué es cada cifra."""
    l = Lienzo(60, 34, 112, 19)
    l.texto("Pagas", 76, 47.6, 6.6, SUAVE)
    l.texto("Quien gane, cobra", 163, 47.6, 6.6, SUAVE, "rs")
    return l.lista()


def importe(y, elegido):
    l = Lienzo(60, round(y - 1.6), 112, 18)
    l.caja(62, y + 0.8, 108, 15.4, 5, (10, 16, 32))
    l.caja(62, y, 108, 15.4, 5, ORO if elegido else LINEA)
    l.caja(62.8, y + 0.8, 106.4, 13.8, 4.3, (46, 58, 92) if elegido else CARTA)
    moneda(l, 69.6, y + 7.7, 3.4)
    c = ORO if elegido else SUAVE
    l.trazo([(106, y + 7.7), (122, y + 7.7)], 1, c)
    l.trazo([(119, y + 5.2), (122, y + 7.7), (119, y + 10.2)], 1, c)
    return l.lista()


def siguiente():
    """Ver más, en la cabecera."""
    l = Lienzo(151, 18, 18, 13)
    l.caja(151, 18.4, 18, 12, 6, (20, 26, 44, 235))
    l.trazo([(156, 24.4), (163.4, 24.4)], 1.3, BLANCO)
    l.trazo([(160.6, 21.6), (163.6, 24.4), (160.6, 27.2)], 1.3, BLANCO)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("busca_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"busca_{nombre}")

    trozos = {
        "cartel": [pieza(velo(cartel(x, 7 + i)), x, 34, f"cartel{i}") for i, x in enumerate(COLUMNAS)],
        "libre": [pieza(velo(libre(x)), x, 34, f"libre{i}") for i, x in enumerate(COLUMNAS)],
        "ficha": [[pieza(velo(ficha(x, y)), x, round(y - 1.6), f"ficha{f}{c}") for c, x in enumerate(PAREJAS)] for f, y in enumerate(FILAS)],
        "importe": [[pieza(velo(importe(y, q)), 60, round(y - 1.6), f"importe{f}{q:d}") for q in (False, True)] for f, y in enumerate(FILAS[1:])],
        "reparto": pieza(velo(reparto()), 60, 34, "reparto"), "siguiente": pieza(velo(siguiente()), 151, 18, "siguiente"),
    }
    fuentes = RES / "font"
    (fuentes / "busca_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (("nombre", 6, 87.6), ("paga", 9, 100.8), *((f"ficha{i}", 5.8, y + 9.8) for i, y in enumerate(FILAS)), *((f"importe{i}", 7, y + 10.2) for i, y in enumerate(FILAS[1:]))):
        (fuentes / f"busca_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_se_busca.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
