#!/usr/bin/env python3
"""Dibuja «Se busca»: los carteles, a quién se busca y cuánto se paga. Mismo sistema que generar_menu_monedas.py; el fondo, la cabecera y los botones son los de las misiones.

La cabeza de cada cartel es un objeto del juego, ampliado (modelo «cabeza_grande»).
    python3 generar_menu_se_busca.py
"""
import json
import math
import random

from PIL import Image, ImageDraw, ImageFont

from generar_menu_ivy import BLANCO, CARTA, CARTA2, E, ENCENDIDA, ESPACIOS, LINEA, LUZ, ORO, RAIZ, RES, SS, SUAVE, TITULO, Lienzo, moneda, piezas, velo
from generar_menu_misiones import DATOS, FINO
from generar_menu_monedas import LETRAS

PAPEL, PAPEL2, SOMBRA, TINTA, SELLO = (238, 214, 166), (222, 190, 134), (150, 108, 62), (74, 42, 20), (158, 43, 37)
COLUMNAS = (7, 61, 115)
PAREJAS, MITAD = (4, 94), 76
FILAS = [35.4 + 18 * n for n in range(5)]
#: Los otros buscados, en la ficha de abajo.
MAS = [139.8 + 18 * n for n in range(3)]
#: Lo que mide un cartel de alto.
PAPEL_ALTO = 88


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
    papel_ = borde(x + 2.2, 35.6, 49.6, PAPEL_ALTO, semilla)
    l.forma([(a + 0.7, b + 1.2) for a, b in papel_], (8, 12, 26))
    l.forma(papel_, SOMBRA)
    l.forma([(x + 27 + (a - x - 27) * 0.972, 79.6 + (b - 79.6) * 0.984) for a, b in papel_], lambda y: tuple(round(p + (q - p) * min(1, max(0, (y - 36) / 88))) for p, q in zip(PAPEL, PAPEL2)) + (255,))


def cartel(x, semilla):
    """El papel, el marco de la foto y la moneda. La cara, el nombre y la cifra los pone el juego."""
    l = Lienzo(x, 34, 54, 93)
    papel(l, x, semilla)
    oeste(l, "SE BUSCA", x + 27, 43.6, 8.4, TINTA, 41)
    for y in (48.9, 49.9):
        l.caja(x + 6.5, y, 41, 0.35, 0, TINTA)
    l.caja(x + 10, 51.6, 34, 30.4, 0.8, TINTA)
    l.caja(x + 11, 52.6, 32, 28.4, 0.4, (196, 158, 104))
    l.disco(x + 27, 66.8, 13, (212, 178, 122))
    l.caja(x + 6.5, 93.4, 41, 0.35, 0, SOMBRA)
    l.texto("RECOMPENSA", x + 27, 101, 5.2, SELLO, "ms")
    moneda(l, x + 14.2, 111.4, 4.6)
    l.disco(x + 27.2, 37.5, 1.5, (60, 34, 18))
    l.disco(x + 26.9, 37.1, 1.3, (176, 52, 44))
    l.disco(x + 26.5, 36.7, 0.4, (236, 150, 140))
    return l.lista()


def libre(x):
    """Un hueco en el tablón."""
    l = Lienzo(x, 34, 54, 93)
    l.caja(x + 2.2, 35.6, 49.6, PAPEL_ALTO, 6, (20, 28, 50))
    paso = 4.4
    for k in range(10):
        for y in (37, 121.6):
            l.caja(x + 5.6 + k * paso, y, 2.4, 0.6, 0.3, LINEA)
    for k in range(18):
        for q in (x + 3.6, x + 49.8):
            l.caja(q, 40 + k * paso, 0.6, 2.4, 0.3, LINEA)
    l.disco(x + 27, 70, 10, CARTA2)
    l.caja(x + 21.6, 69.1, 10.8, 1.8, 0.8, SUAVE)
    l.caja(x + 26.1, 64.6, 1.8, 10.8, 0.8, SUAVE)
    l.texto("Ofrecer", x + 27, 92.6, 6.6, SUAVE, "ms")
    l.texto("recompensa", x + 27, 100, 6.6, SUAVE, "ms")
    return l.lista()


def ficha(x, y):
    """Uno de los conectados o de los otros buscados: a la izquierda va su cabeza."""
    l = Lienzo(x, round(y - 1.6), 78, 18)
    l.caja(x + 1, y + 0.6, MITAD, 16, 6, (10, 16, 32))
    l.caja(x + 1, y, MITAD, 15.8, 6, CARTA2)
    l.caja(x + 1.8, y + 0.8, MITAD - 1.6, 14.2, 5.2, CARTA)
    return l.lista()


def nadie():
    """Cuando no hay nadie conectado: un cartel en blanco."""
    l = Lienzo(4, 34, 168, 93)
    l.caja(5, 34.5, 166, 90.5, 6, CARTA)
    p = borde(73, 42, 30, 42, 3)
    l.forma([(a + 0.7, b + 1.2) for a, b in p], (8, 12, 26))
    l.forma(p, PAPEL2)
    oeste(l, "SE BUSCA", 88, 48.4, 5.2, TINTA, 25)
    l.caja(78, 53, 20, 19, 0.6, (196, 158, 104))
    oeste(l, "?", 88, 62.6, 14, TINTA)
    l.caja(79, 76, 18, 1, 0.4, SOMBRA)
    return l.lista()


def pasos():
    """La ficha de abajo: cómo funciona, en tres pasos."""
    l = Lienzo(4, 138, 168, 57)
    for n, (que, detalle) in enumerate((("Ofrece una recompensa", "Elige a un jugador y cuánto pagas"), ("Derrótale en combate", "Fuera de la ciudad"), ("Cobra las monedas", "Las recibe quien gane el combate"))):
        y = 149.6 + 16.6 * n
        l.disco(16, y, 5.4, ORO)
        l.texto(str(n + 1), 16, y + 2.7, 7.4, TINTA, "ms")
        l.texto(que, 26, y - 0.4, 6.8, BLANCO)
        l.texto(detalle, 26, y + 6.4, 5.4, SUAVE)
    return l.lista()


def reparto():
    """Encima de los importes: qué es cada cifra."""
    l = Lienzo(60, 34, 112, 19)
    l.texto("Pagas", 76, 48.6, 6.6, SUAVE)
    l.texto("Quien gane, cobra", 163, 48.6, 6.6, SUAVE, "rs")
    return l.lista()


def importe(y, elegido):
    l = Lienzo(60, round(y - 1.6), 112, 18)
    l.caja(62, y + 0.8, 108, 15.4, 6, (10, 16, 32))
    l.caja(62, y, 108, 15.4, 6, LUZ if elegido else LINEA)
    l.caja(62.8, y + 0.8, 106.4, 13.8, 5.2, ENCENDIDA if elegido else CARTA)
    moneda(l, 69.6, y + 7.7, 3.4)
    c = BLANCO if elegido else SUAVE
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
        "mas": [[pieza(velo(ficha(x, y)), x, round(y - 1.6), f"mas{f}{c}") for c, x in enumerate(PAREJAS)] for f, y in enumerate(MAS)], "pasos": pieza(velo(pasos()), 4, 138, "pasos"), "nadie": pieza(velo(nadie()), 4, 34, "nadie"),
        "importe": [[pieza(velo(importe(y, q)), 60, round(y - 1.6), f"importe{f}{q:d}") for q in (False, True)] for f, y in enumerate(FILAS[1:4])],
        "reparto": pieza(velo(reparto()), 60, 34, "reparto"), "siguiente": pieza(velo(siguiente()), 151, 18, "siguiente"),
    }
    fuentes = RES / "font"
    (fuentes / "busca_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (("nombre", 6, 90), ("paga", 10.5, 115.2), *((f"ficha{i}", 6, y + 7.4) for i, y in enumerate([*FILAS, *MAS])), *((f"cobra{i}", 5.6, y + 13.4) for i, y in enumerate([*FILAS, *MAS])), *((f"importe{i}", 7, y + 10.2) for i, y in enumerate(FILAS[1:4])), ("ya", 6.2, FILAS[4] + 9.8), ("nadie", 7.4, 100), ("nadie0", 6.2, 109)):
        (fuentes / f"busca_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_se_busca.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
