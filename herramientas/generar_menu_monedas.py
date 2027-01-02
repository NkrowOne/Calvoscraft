#!/usr/bin/env python3
"""Dibuja el menú «Mis monedas» y lo que se compra en él. Mismo sistema que generar_menu_misiones.py, del que toma el fondo, la cabecera y los botones.

Los dibujos de las entradas y de la obra son fotos de sus modelos: antes hay que generar esos (generar_entrada.py y generar_monumento.py).
"""
import json
import math

import numpy as np
from PIL import Image, ImageFont

from generar_menu_ivy import BLANCO, BRONCE, CARTA, CARTA2, CLARO, E, ESPACIOS, LINEA, ORO, ORO2, RAIZ, RES, SUAVE, TINTA, TITULO, VERDE, Lienzo, moneda, piezas, velo, tono
from generar_menu_misiones import DATOS, FINO, LETRAS as COMUNES, Hoja
from retrato_ivy import Foto

ENTRADAS = ("jardin", "cristal", "oriental", "piedra", "neon", "dorada")
#: Las obras de la ciudad (ver Monumento.java). De cada una, el título que se consigue y su color, y los modelos de sus otros premios, en el orden de Recompensas.java: del más común al más raro.
OBRAS = {
    "calva": (("Pelón", (255, 201, 60)), ("obra/casco",), ("obra/bigote",), ("obra/laurel",), ("obra/pedestal", "obra/laurel"), ("obra/peana", "monumento/calva5")),
    "kraken": (("Lobo de mar", (255, 138, 128)), ("obra/kraken_parche",), ("obra/kraken_tricornio",), ("obra/kraken_pulpo",), ("obra/kraken_pedestal", "obra/kraken_pulpo"), ("obra/kraken_peana", "monumento/kraken5")),
    "dragon": (("Domadragones", (98, 224, 174)), ("obra/dragon_cuernos",), ("obra/dragon_casco",), ("obra/dragon_cria",), ("obra/dragon_pedestal", "obra/dragon_cria"), ("obra/dragon_peana", "monumento/dragon5")),
    "golem": (("Guardián", (127, 214, 255)), ("obra/golem_flores",), ("obra/golem_casco",), ("obra/golem_nube",), ("obra/golem_pedestal", "obra/golem_nube"), ("obra/golem_peana", "monumento/golem5")),
}
FASES = 6
LETRAS = [*COMUNES, "º", "[", "]"]
LETRAS = list(dict.fromkeys(LETRAS))
#: Las columnas de los tres botones de aportar.
COLUMNAS = (5, 61.5, 118)
BARRA_VACIA = (16, 24, 44)


def foto(modelo, ancho, alto, vuelta, cabeceo, unidades=60, *otros):
    """@param otros más modelos en el mismo sitio"""
    f = Foto(900, unidades, -99, math.radians(vuelta), math.radians(cabeceo))
    for m in (modelo, *otros):
        f.modelo(m, np.zeros(3) - 8)
    im = f.revelar()
    im = im.crop(im.getbbox())
    k = min(ancho * E / im.width, alto * E / im.height)
    im = im.resize((round(im.width * k), round(im.height * k)), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (round(ancho * E), round(alto * E)))
    hoja.alpha_composite(im, ((hoja.width - im.width) // 2, hoja.height - im.height))
    return hoja


def i_titulo(l, x, y):
    l.caja(x - 5.6, y - 4.4, 11.2, 7.4, 2.4, BLANCO)
    l.forma([(x - 3.4, y + 2.4), (x - 0.2, y + 2.4), (x - 3.4, y + 5.6)], BLANCO)
    for k, w in ((-2.4, 7), (0, 4.4)):
        l.caja(x - 3.5, y + k, w, 1.1, 0.5, (124, 88, 184))


def tarjeta(l, y, h):
    """De lado a lado, como las de los demás menús: después del velo, del color de su panel."""
    l.caja(5, y, 166, h, 6, CARTA2)
    l.caja(5.8, y + 0.8, 164.4, h - 1.6, 5.2, CARTA)


def obra():
    """La foto de la obra y, a su derecha, cómo va."""
    l = Lienzo(4, 34, 168, 93)
    tarjeta(l, 34.5, 90.5)
    # El cielo de la obra
    l.caja(8, 37.5, 78, 84.5, 4.4, tono((88, 138, 202), (184, 214, 236), 38, 120))
    for x, y, w in ((15, 46, 15), (58, 54, 19), (26, 66, 11)):
        l.caja(x, y, w, 2.6, 1.3, (255, 255, 255, 96))
        l.caja(x + w * 0.22, y - 2, w * 0.5, 3, 1.5, (255, 255, 255, 96))
    l.caja(92, 105.4, 75.5, 15.4, 6, LINEA)
    l.caja(92.7, 106.1, 74.1, 14, 5.4, CARTA2)
    l.texto("Mis premios", 98, 115.4, 6.4, BLANCO)
    l.trazo([(160.4, 110.7), (162.8, 113.1), (160.4, 115.5)], 1.1, SUAVE)
    return l.lista()


def siguiente():
    """Debajo de los botones de aportar: qué premio es el próximo."""
    l = Lienzo(4, 156, 168, 38)
    tarjeta(l, 157.6, 35.4)
    l.caja(12, 180.8, 152, 5, 2.5, BARRA_VACIA)
    return l.lista()


def tramo(n):
    """Lo que se lleva hacia el próximo premio, de 1 a 20 partes. En dos mitades: una letra mide como mucho 256 píxeles."""
    l = Lienzo(12, 180, 152, 7)
    l.caja(12, 180.8, 152 * n / 20, 5, 2.5, ORO)
    return l.lista()


PIEL, PIEL2, CAMISA = (236, 184, 142), (206, 150, 110), (64, 132, 188)


def dibujo(filas, colores):
    """Una textura a partir de letras, un píxel cada una."""
    return np.array([[colores[c] + (255,) for c in fila] for fila in filas], float)


#: La cara del calvo que enseña los premios.
CARA = dibujo((
    "aaaabbbbbaaaaaaa", "aaabbbbbbbaaaaaa", "aaaabbbbbaaaaaaa", "aaaaaaaaaaaaaaaa", "aaaaaaaaaaaaaaaa", "aaaaaaaaaaaaaaaa", "aaccccaaaaccccaa", "aaaaaaaaaaaaaaaa",
    "aabbeeaaaaeebbaa", "aabbeeaaaaeebbaa", "aaaaaaaddaaaaaaa", "aaaaaaaddaaaaaaa", "aaaaaaaaaaaaaaaa", "aaaafffffffffaaa", "aaaaafffffffaaaa", "dddddddddddddddd",
), {"a": PIEL, "b": (255, 248, 238), "c": (122, 82, 56), "d": PIEL2, "e": (54, 38, 34), "f": (150, 70, 62)})


def lisa(color):
    return np.array([[color + (255,)]], float)


def calvo(f, prenda=None, cuerpo=False):
    """La cabeza ocupa de -6,4 a 6,4, como en generar_recompensas.py. Con cuerpo, una figura entera de piernas cortas; si no, los hombros."""
    def caja(a, b, color, cara=None):
        for lado in ("north", "south", "east", "west", "up", "down"):
            f.cara(lado, a, b, cara if lado == "north" and cara is not None else lisa(color), (0, 0, 1, 1))

    caja((-6.4, -6.4, -6.4), (6.4, 6.4, 6.4), PIEL, np.vstack((CARA[:12], CARA[12:13], CARA[12:13], CARA[12:13], CARA[15:])) if prenda == "obra/bigote" else CARA)
    caja((-5.6, -16.4 if cuerpo else -13, -3), (5.6, -6.4, 3), CAMISA)
    for q in (-1, 1):
        def lateral(x0, x1, y0, y1, z, color):
            x = sorted((q * x0, q * x1))
            caja((x[0], y0, -z), (x[1], y1, z), color)

        lateral(6.4, 7.4, -2.4, 1.6, 1.6, PIEL2)
        lateral(5.6, 9.4, -14.4 if cuerpo else -13, -6.6, 2.6, CAMISA)
        if cuerpo:
            lateral(5.6, 9.4, -17, -14.4, 2.6, PIEL)
            lateral(0.2, 5.4, -22.4, -16.4, 2.5, (52, 62, 96))
    if prenda:
        # El laurel, algo más arriba que en el juego: desde aquí taparía los ojos.
        f.modelo(prenda, np.array((0, 1.7 if prenda == "obra/laurel" else 0, 0)) - 8)


#: Los premios que sobresalen mucho de la cabeza: se ven desde más lejos.
ALTOS = ("obra/kraken_pulpo", "obra/dragon_cuernos", "obra/dragon_casco", "obra/dragon_cria", "obra/golem_nube")


def fase(n, obra):
    l = Lienzo(8, 37, 78, 85)
    otros = [f"monumento/{obra}{n}"] if n >= 3 else []
    l.im.alpha_composite(foto(f"monumento/fase{n}", 72, 78, -28, -20, 80, *otros).resize((72 * E * 3, 78 * E * 3), Image.Resampling.LANCZOS), (3 * E * 3, 5 * E * 3))
    return l.lista()


def flecha(q):
    """A los lados de la foto, para ver las otras obras."""
    l = Lienzo(0, 0, 10, 10)
    l.disco(5, 5, 4.6, (16, 24, 44))
    l.trazo([(5 - 1.1 * q, 2.7), (5 + 1.2 * q, 5), (5 - 1.1 * q, 7.3)], 1.2, BLANCO)
    return l.lista()


def progreso(n):
    l = Lienzo(92, 66, 76, 7)
    l.caja(92, 66.4, 75.5, 5, 2.5, BARRA_VACIA)
    if n:
        l.caja(92, 66.4, 75.5 * n / 20, 5, 2.5, VERDE if n == 20 else ORO)
    return l.lista()


def aporte(elegido, x):
    """@param x lo que le falta a su columna para empezar en un píxel entero: así coincide con el contorno del modpack"""
    l = Lienzo(0, 0, 54, 16)
    l.caja(x, 0.4, 53, 14, 6.4, (222, 232, 255) if elegido else LINEA)
    l.caja(x + 0.8, 1.2, 51.4, 12.4, 5.6, (98, 118, 172) if elegido else CARTA2)
    f = Lienzo(0, 0, 54, 16)
    moneda(f, x + 14.5, 7.4, 3.6)
    return Image.alpha_composite(velo(l.lista()), f.lista())


def main():
    for viejo in (RES / "textures/font").glob("monedas_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"monedas_{nombre}")

    trozos = {"obra": pieza(velo(obra()), 4, 34, "obra"), "siguiente": pieza(velo(siguiente()), 4, 156, "siguiente")}
    # Las tres primeras son iguales en todas.
    h = Hoja("fase", [fase(n, None) for n in range(3)], 37, letras, prov, "monedas")
    trozos["fases"] = {clave: [h.en(n, 8) for n in range(3)] for clave in OBRAS}
    for clave in OBRAS:
        h = Hoja(f"fase_{clave}", [fase(n, clave) for n in range(3, FASES)], 37, letras, prov, "monedas")
        trozos["fases"][clave] += [h.en(n, 8) for n in range(FASES - 3)]
    h = Hoja("flecha", [flecha(-1), flecha(1)], 75, letras, prov, "monedas")
    trozos["flechas"] = [h.en(0, 11), h.en(1, 73)]
    # En partes: el juego no dibuja letras de más de 256 píxeles.
    barras, trozos["progreso"] = [progreso(n) for n in range(21)], [""] * 21
    for i in range(2):
        h = Hoja(f"progreso{i}", [b.crop((38 * E * i, 0, 38 * E * (i + 1), b.height)) for b in barras], 66, letras, prov, "monedas")
        trozos["progreso"] = [t + h.en(n, 92 + 38 * i) for n, t in enumerate(trozos["progreso"])]
    trozos["tramo"] = [""] * 20
    for i in range(3):
        h = Hoja(f"tramo{i}", [tramo(n).crop((51 * E * i, 0, 51 * E * (i + 1), 7 * E)) for n in range(1, 21)], 180, letras, prov, "monedas")
        trozos["tramo"] = [t + h.en(n, 12 + 51 * i) for n, t in enumerate(trozos["tramo"])]
    h = Hoja("aporte", [aporte(n, x % 1) for x in COLUMNAS for n in (False, True)], 140, letras, prov, "monedas")
    trozos["aportes"] = [[h.en(2 * i + n, int(x)) for n in range(2)] for i, x in enumerate(COLUMNAS)]
    fuentes = RES / "font"
    (fuentes / "monedas_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (
        ("obra", 9, 46.6), ("obra0", 6.6, 56.4), ("suyo", 5.8, 82.6), ("suyo0", 11, 95.2), ("obra2", 6.4, 115.4), ("aporte", 7, 149.9),
        ("premio", 5.8, 166), ("premio0", 8, 175.4), ("premio1", 6.6, 175.4),
    ):
        (fuentes / f"moneda_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_monedas.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
