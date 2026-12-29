#!/usr/bin/env python3
"""Dibuja el menú «Tus monedas» y lo que se compra en él. Mismo sistema que generar_menu_misiones.py, del que toma el fondo, la cabecera y los botones.

Los dibujos de las entradas y de la obra son fotos de sus modelos: antes hay que generar esos (generar_entrada.py y generar_monumento.py).
"""
import json
import math

import numpy as np
from PIL import Image, ImageFont

from generar_menu_ivy import BLANCO, CARTA, CARTA2, CIELO, E, ESPACIOS, LILA, LINEA, ORO, ORO2, RAIZ, RES, SUAVE, TINTA, TITULO, VERDE, Lienzo, moneda, piezas
from generar_menu_misiones import DATOS, FINO, LETRAS as COMUNES, Hoja
from retrato_ivy import Foto

ENTRADAS = ("jardin", "cristal", "oriental", "piedra", "neon", "dorada")
FASES = 6
LETRAS = [*COMUNES, "º", "[", "]"]
LETRAS = list(dict.fromkeys(LETRAS))
#: Los premios por aportar, en el orden de Recompensas.java; el título va escrito.
PREMIOS = (None, ("obra/casco",), ("obra/bigote",), ("obra/peana", "monumento/calva5"), ("obra/laurel",), ("obra/pedestal",))
#: Las cuatro líneas del principio, una por fila del cofre, y las columnas y filas de las seis casillas de cada catálogo.
FILAS = [35.6 + 18 * n for n in range(4)]
COLUMNAS, CASILLAS = (5, 61.5, 118), (34.5, 71.5)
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


def i_baul(l, x, y):
    l.caja(x - 5, y - 3.8, 10, 8, 1.2, BLANCO)
    l.caja(x - 5, y - 0.6, 10, 1, 0, ORO2)
    l.caja(x - 1.2, y - 1.4, 2.4, 2.8, 0.6, TINTA)


def i_entrada(l, x, y):
    l.caja(x - 5.4, y - 4.6, 10.8, 1.8, 0.6, BLANCO)
    for q in (-4.6, 3.2):
        l.caja(x + q, y - 4, 1.4, 8.8, 0.4, BLANCO)
    l.caja(x - 2.6, y - 1.8, 5.2, 2.6, 0.6, BLANCO)


def i_titulo(l, x, y):
    l.caja(x - 5.6, y - 4.4, 11.2, 7.4, 2.4, BLANCO)
    l.forma([(x - 3.4, y + 2.4), (x - 0.2, y + 2.4), (x - 3.4, y + 5.6)], BLANCO)
    for k, w in ((-2.4, 7), (0, 4.4)):
        l.caja(x - 3.5, y + k, w, 1.1, 0.5, (124, 88, 184))


def i_obra(l, x, y):
    """El moái: la calva de oro, los ojos y el bigote."""
    l.caja(x - 3.6, y - 5.4, 7.2, 9.6, 3, ORO2)
    l.caja(x - 3.6, y - 1.8, 7.2, 6, 1, BLANCO)
    l.caja(x - 5.2, y + 4.4, 10.4, 1.5, 0.5, BLANCO)
    for q in (-1.7, 1.7):
        l.disco(x + q, y - 0.4, 0.65, TINTA)
        l.caja(x + q - 1.9, y + 1.3, 3.8, 1.3, 0.6, TINTA)


def inicio():
    l = Lienzo(4, 34, 168, 92)
    for y, nombre, color, icono in zip(FILAS, ("Baúl", "Entrada", "Título", "Gran Calva"), (ORO2, VERDE, LILA, CIELO), (i_baul, i_entrada, i_titulo, i_obra)):
        l.caja(5, y + 1, 166, 15.8, 5, (10, 16, 32))
        l.caja(5, y, 166, 15.8, 5, CARTA2)
        l.caja(5.8, y + 0.8, 164.4, 14.2, 4.3, CARTA)
        l.caja(7.4, y + 1.4, 13, 13, 3.6, color)
        icono(l, 13.9, y + 7.9)
        l.texto(nombre, 25, y + 10.4, 7.4, BLANCO)
        l.trazo([(163.6, y + 5.2), (166.2, y + 7.9), (163.6, y + 10.6)], 1.1, SUAVE)
    l.caja(5, 109.4, 166, 14.6, 7.3, LINEA)
    l.caja(5.7, 110.1, 164.6, 13.2, 6.6, CARTA2)
    moneda(l, 45, 116.7, 4)
    l.texto("Cómo conseguir monedas", 92, 119, 6.8, BLANCO, "ms")
    return l.lista()


def casilla(estado):
    """Una de las seis de un catálogo: normal, elegida, comprada o puesta."""
    l = Lienzo(0, 0, 54, 36)
    borde, fondo = ((LINEA, CARTA), (ORO, (48, 58, 84)), (LINEA, CARTA), (VERDE, (32, 58, 66)))[estado]
    l.caja(0, 0, 53, 35, 5, borde)
    l.caja(0.9, 0.9, 51.2, 33.2, 4.2, fondo)
    return l.lista()


def sello(cual):
    """En la esquina de cada casilla: lo que cuesta va escrito al lado de una moneda; lo ya comprado lleva una marca y lo que solo ganan los primeros, una estrella."""
    l = Lienzo(0, 0, 9, 9)
    if cual == 0:
        moneda(l, 4.5, 4.5, 3)
    elif cual == 2:
        l.disco(4.5, 4.5, 3.6, LILA)
        l.forma([(4.5 + r * math.sin(a), 4.6 - r * math.cos(a)) for a, r in ((math.pi * k / 5, 1.2 if k % 2 else 2.7) for k in range(10))], BLANCO)
    else:
        l.disco(4.5, 4.5, 3.6, VERDE)
        l.trazo([(2.9, 4.6), (4.1, 5.8), (6.3, 3.3)], 1, BLANCO)
    return l.lista()


def volver():
    l = Lienzo(4, 107, 56, 19)
    l.caja(5, 109.4, 53, 15.2, 6, (20, 30, 54))
    l.caja(5, 108, 53, 14.6, 6, CARTA2)
    l.trazo([(15.4, 112.4), (12.4, 115.3), (15.4, 118.2)], 1.2, BLANCO)
    l.texto("Volver", 34.5, 117.8, 7.4, BLANCO, "ms")
    return l.lista()


def rejilla(l, x, y, filas, color, t=5.4):
    for f in range(filas):
        for c in range(9):
            l.caja(x + c * t, y + f * t, t - 0.8, t - 0.8, 1, color)


def baul():
    """El de ahora y el ampliado, casilla por casilla."""
    l = Lienzo(4, 34, 168, 72)
    l.caja(5, 34.5, 166, 70, 6, CARTA)
    rejilla(l, 13, 53.2, 6, (70, 90, 134))
    l.trazo([(68.4, 69), (76.6, 69)], 1.6, SUAVE)
    l.trazo([(73.8, 66), (77, 69), (73.8, 72)], 1.6, SUAVE)
    for k in range(3):
        rejilla(l, 86 + k * 27.4, 58.4, 4, ORO if k else (70, 90, 134), 2.95)
        l.texto(f"Página {k + 1}", 86 + k * 27.4 + 12.9, 75.6, 5, SUAVE, "ms")
    l.texto("Ahora", 13, 47.4, 6.6, SUAVE)
    l.texto("Ampliado", 86, 47.4, 6.6, BLANCO)
    l.texto("54 huecos", 13, 94.8, 7, BLANCO)
    l.texto("108 huecos", 86, 94.8, 7, ORO)
    return l.lista()


def obra():
    l = Lienzo(4, 34, 168, 72)
    l.caja(5, 34.5, 166, 54, 6, CARTA)
    l.caja(8, 37.5, 48, 48, 4.4, (58, 84, 128))
    l.caja(61.5, 72.6, 105, 13, 6, ORO2)
    l.caja(62.2, 73.3, 103.6, 11.6, 5.4, CARTA2)
    l.texto("Tus premios", 68, 81.4, 6.4, BLANCO)
    l.trazo([(159.4, 76.7), (161.8, 79.1), (159.4, 81.5)], 1.1, SUAVE)
    return l.lista()


def premio(cual):
    """27 × 24. El pedestal lleva encima un laurel con el número uno."""
    if cual is None:
        return Image.new("RGBA", (27 * E, 24 * E))
    if cual != ("obra/pedestal",):
        return foto(cual[0], 27, 23, -24, -12, 60, *cual[1:])
    hoja = Image.new("RGBA", (27 * E, 24 * E))
    hoja.alpha_composite(foto("obra/pedestal", 21, 11, -24, -12), (3 * E, 13 * E))
    l = Lienzo(0, 0, 27, 24)
    l.disco(13.5, 4.2, 3, ORO)
    l.caja(9.3, 7.8, 8.4, 6.2, 2.4, ORO)
    l.texto("1", 13.5, 13, 5.4, TINTA, "ms")
    hoja.alpha_composite(l.lista())
    return hoja


def fase(n):
    l = Lienzo(8, 37, 48, 49)
    otros = [f"monumento/calva{n}"] if n >= 3 else []
    l.im.alpha_composite(foto(f"monumento/fase{n}", 46, 45, -28, -20, 80, *otros).resize((46 * E * 3, 45 * E * 3), Image.Resampling.LANCZOS), (1 * E * 3, 3 * E * 3))
    return l.lista()


def progreso(n):
    l = Lienzo(61, 55, 108, 6)
    l.caja(61.5, 55.8, 105, 4.4, 2.2, BARRA_VACIA)
    if n:
        l.caja(61.5, 55.8, 105 * n / 20, 4.4, 2.2, VERDE if n == 20 else ORO)
    return l.lista()


def aporte(elegido):
    l = Lienzo(0, 0, 54, 16)
    l.caja(0, 0.4, 53, 14, 6.4, ORO if elegido else LINEA)
    l.caja(0.8, 1.2, 51.4, 12.4, 5.6, (58, 62, 74) if elegido else CARTA2)
    moneda(l, 14.5, 7.4, 3.6)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("monedas_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"monedas_{nombre}")

    trozos = {"inicio": pieza(inicio(), 4, 34, "inicio"), "volver": pieza(volver(), 4, 107, "volver"), "baul": pieza(baul(), 4, 34, "baul"), "obra": pieza(obra(), 4, 34, "obra")}
    trozos["casillas"], trozos["sellos"], trozos["entradas"], trozos["premios"] = [], [], {}, []
    fotos = [foto(f"entrada/{n}", 27, 24, -24, -12) for n in ENTRADAS]
    premios = [premio(n) for n in PREMIOS]
    for f, y in enumerate(CASILLAS):
        y = round(y)
        marcos = Hoja(f"casilla{f}", [casilla(n) for n in range(4)], y, letras, prov, "monedas")
        sellos = Hoja(f"sello{f}", [sello(n) for n in range(3)], y + 3, letras, prov, "monedas")
        vistas = Hoja(f"entrada{f}", fotos[f * 3:f * 3 + 3], y + 2, letras, prov, "monedas")
        logros = Hoja(f"premio{f}", premios[f * 3:f * 3 + 3], y + 2, letras, prov, "monedas")
        for c, x in enumerate(COLUMNAS):
            x = round(x + 0.1)
            trozos["casillas"].append([marcos.en(n, x) for n in range(4)])
            trozos["sellos"].append([sellos.en(n, x + 42) for n in range(3)])
            trozos["entradas"][ENTRADAS[f * 3 + c]] = vistas.en(c, x + 2)
            # En los de la clasificación, a la izquierda va el puesto.
            trozos["premios"].append(logros.en(c, x + (16 if f else 8)))
    h = Hoja("fase", [fase(n) for n in range(FASES)], 37, letras, prov, "monedas")
    trozos["fases"] = [h.en(n, 8) for n in range(FASES)]
    # En tres partes: el juego no dibuja letras de más de 256 píxeles.
    barras, trozos["progreso"] = [progreso(n) for n in range(21)], [""] * 21
    for i in range(3):
        h = Hoja(f"progreso{i}", [b.crop((36 * E * i, 0, 36 * E * (i + 1), b.height)) for b in barras], 55, letras, prov, "monedas")
        trozos["progreso"] = [t + h.en(n, 61 + 36 * i) for n, t in enumerate(trozos["progreso"])]
    h = Hoja("aporte", [aporte(n) for n in (False, True)], 90, letras, prov, "monedas")
    trozos["aportes"] = [[h.en(n, round(x + 0.1)) for n in range(2)] for x in COLUMNAS]
    fuentes = RES / "font"
    (fuentes / "monedas_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (
        *((f"fila{i}", 6.4, FILAS[i] + 10.2) for i in range(4)), *((f"nombre{i}", 6.4, round(y) + 31.4) for i, y in enumerate(CASILLAS)), *((f"precio{i}", 6, round(y) + 9.6) for i, y in enumerate(CASILLAS)),
        *((f"titulo{i}", 6.4, round(y) + 21) for i, y in enumerate(CASILLAS)),
        ("obra", 7.4, 44.6), ("obra0", 6, 52.4), ("obra1", 6, 68), ("obra2", 6.4, 81.4), ("aporte", 7, 99.9),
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
