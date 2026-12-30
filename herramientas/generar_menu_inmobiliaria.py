#!/usr/bin/env python3
"""Dibuja la inmobiliaria: las parcelas en venta y la ficha de cada una, con su sitio en el plano. Mismo sistema que generar_menu_se_busca.py; el fondo, la cabecera y los botones son los de las misiones.

Hay que repetirlo si cambia alguna parcela o calle de la ciudad. Los barrios y sus colores son los de los carteles (plano_ciudad.py).
    python3 generar_menu_inmobiliaria.py
"""
import json

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont

from generar_menu_ivy import BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, ORO, RAIZ, RES, SUAVE, TINTA, TITULO, Lienzo, letra, moneda, piezas
from generar_menu_misiones import DATOS, FINO, Hoja
from generar_menu_monedas import LETRAS
from generar_menu_se_busca import siguiente
from plano_ciudad import BARRIOS, NOMBRES, barrio, datos, mascara, suelo

SOMBRA = (10, 16, 32)
#: Texto, dónde empieza y cuánto mide cada pestaña. A la derecha queda sitio para el botón de la zona.
PESTANAS = (("Medianas", 5, 37), ("Grandes", 44, 34), ("Mis parcelas", 80, 52))
#: Al elegir la zona, dónde va cada una a la derecha del plano (x, línea, ancho): puestas como en él, de norte a sur.
ZONAS = {"norte": (62, 0, 109), "oeste": (62, 1, 53.5), "este": (117.5, 1, 53.5), "sur": (62, 2, 109), "artes": (62, 3, 109)}
LINEAS = [34.5 + 18 * n for n in range(4)]
FILAS = [54.6 + 18 * n for n in range(3)]
#: El plano: dónde va en el menú y qué trozo de la ciudad enseña, en bloques.
PX, PY, PW, PH = 7.4, 37, 50, 65
X0, X1, Z0, Z1 = -226, 226, -346, 506
K = min(PW / (X1 - X0), PH / (Z1 - Z0))
OX, OY = PX + (PW - K * (X1 - X0)) / 2, PY + (PH - K * (Z1 - Z0)) / 2


def en(x, z):
    """De bloques de la ciudad a puntos del menú."""
    return OX + (x - X0) * K, OY + (z - Z0) * K


def pestana(n):
    l = Lienzo(4, 34, 168, 19)
    for k, (nombre, x, w) in enumerate(PESTANAS):
        if k == n:
            l.caja(x, 36, w, 15.4, 5, ORO)
        else:
            l.caja(x, 36, w, 15.4, 5, LINEA)
            l.caja(x + 0.7, 36.7, w - 1.4, 14, 4.4, CARTA2)
        l.texto(nombre, x + w / 2, 46.4, 7, TINTA if k == n else SUAVE, "ms")
    return l.lista()


def fila(y, con_moneda):
    l = Lienzo(4, round(y - 1.6), 168, 19)
    l.caja(5, y + 1, 166, 16, 5, SOMBRA)
    l.caja(5, y, 166, 16, 5, CARTA2)
    l.caja(5.8, y + 0.8, 164.4, 14.4, 4.3, CARTA)
    if con_moneda:
        moneda(l, 126, y + 8, 3.6)
    l.trazo([(163.6, y + 5.3), (166.2, y + 8), (163.6, y + 10.7)], 1.1, SUAVE)
    return l.lista()


def ficha(color):
    """El cuadro del número, del color del barrio."""
    l = Lienzo(0, 0, 16, 14)
    l.caja(0.4, 0.4, 15, 13, 3.6, color)
    return l.lista()


def etiqueta(b):
    """El nombre del barrio, como en su cartel."""
    l = Lienzo(0, 0, 51, 9)
    l.caja(0.4, 0, 49, 7.4, 2.4, BARRIOS[b])
    l.texto(f"Barrio {NOMBRES[b]}", 24.9, 5.5 if b == "artes" else 5.6, 5.3 if b == "artes" else 5.8, BLANCO, "ms")
    return l.lista()


def filtro(b):
    """El botón que abre las zonas, con la que está elegida."""
    l = Lienzo(134, 34, 38, 19)
    l.caja(134.4, 36, 36.6, 15.4, 5, BARRIOS.get(b, LINEA))
    if b == "todas":
        l.caja(135.1, 36.7, 35.2, 14, 4.4, CARTA2)
    l.texto(NOMBRES.get(b, "Zona").removeprefix("de las "), 149.4, 46.4, 7, BLANCO, "ms")
    l.trazo([(162, 42.6), (164.4, 45), (166.8, 42.6)], 1.1, BLANCO)
    return l.lista()


def linea(l, b, y):
    x, _, w = ZONAS[b]
    if w < 60:  # Dos en la misma línea: el nombre solo, sin la flecha.
        l.caja(x + 3, y + 3.4, 21, 9.2, 2.8, BARRIOS[b])
        l.texto(NOMBRES[b], x + 13.5, y + 10, 6, BLANCO, "ms")
        return
    ancho = 57 if b == "artes" else 47
    l.caja(x + 4, y + 3.4, ancho, 9.2, 2.8, BARRIOS[b])
    l.texto(f"Barrio {NOMBRES[b]}", x + 4 + ancho / 2, y + 10, 6, BLANCO, "ms")
    l.trazo([(163.6, y + 5.3), (166.2, y + 8), (163.6, y + 10.7)], 1.1, SUAVE)


def zonas():
    """Para elegir una: el plano, con cada barrio de su color, y sus nombres."""
    l = Lienzo(4, 34, 168, 72)
    mapa(l, 1)
    for b, (x, n, w) in ZONAS.items():
        l.caja(x, LINEAS[n], w, 16, 5, CARTA)
        linea(l, b, LINEAS[n])
    return l.lista()


def marco(b):
    """La zona elegida, con el borde dorado."""
    x, n, w = ZONAS[b]
    y = LINEAS[n]
    l = Lienzo(int(x) - 1, int(y), round(w) + 2, 18)
    l.caja(x, y, w, 16, 5, ORO)
    l.caja(x + 1, y + 1, w - 2, 14, 4, CARTA)
    linea(l, b, y)
    return l.lista()


def vacio():
    """Cuando no hay ninguna: una parcela con su cartel."""
    l = Lienzo(4, 53, 168, 54)
    l.caja(5, 54.6, 166, 51, 6, CARTA)
    l.caja(76, 72.4, 24, 3.4, 1.4, (74, 140, 92))
    l.caja(76, 74.4, 24, 2.2, 1, (116, 84, 60))
    l.caja(87.3, 63, 1.5, 10, 0.4, (190, 150, 104))
    l.caja(80.4, 59.6, 15.2, 7.6, 1.6, (232, 196, 140))
    l.caja(82.6, 61.8, 10.8, 1.1, 0.5, (124, 84, 48))
    l.caja(84.4, 64.1, 7.2, 1.1, 0.5, (124, 84, 48))
    return l.lista()


def mapa(l, viveza):
    """El plano de la ciudad, a la izquierda. viveza: cuánto color llevan los barrios, de 0 a 1."""
    l.caja(5, 34.5, 54.6, 70, 6, CARTA2)
    l.caja(5.8, 35.3, 53, 68.4, 5.3, (24, 36, 62))
    m, paleta, r, norte, sur = suelo()
    s = l._p(1, 0)[0] - l._p(0, 0)[0]
    calle = np.isin(m, [i for i, b in enumerate(paleta) if any(q in b for q in ("andesite", "smooth_stone", "deepslate", "quartz", "stone_brick", "gravel", "dirt_path", "concrete", "froglight"))])
    xs, zs = np.meshgrid(np.arange(-r, r), np.arange(-norte, sur), indexing="ij")
    calle &= ~((np.abs(xs) < 97) & ((zs > -120) & (zs < -64) | (zs > 86) & (zs < 128)))
    agua = np.isin(m, [i for i, b in enumerate(paleta) if "water" in b])
    forma = Image.new("L", l.im.size)
    ImageDraw.Draw(forma).rounded_rectangle([*l._p(*en(X0, Z0)), *l._p(*en(X1, Z1))], 14 * K * s, fill=255)
    capa = Image.new("RGBA", l.im.size, (44, 70, 78, 255))
    l.im.paste(capa, mask=forma)
    for que, color in ((calle, (86, 104, 142)), (agua, (70, 134, 190))):
        mas = Image.new("L", l.im.size)
        mas.paste(mascara(que, K * s), tuple(round(v) for v in l._p(*en(-r, -norte))))
        l.im.paste(Image.new("RGBA", l.im.size, color + (255,)), mask=ImageChops.multiply(mas, forma))
    for p in datos()["parcelas"]:
        a, b = en(p["x"], p["z"])
        c = tuple(round(viveza * v + (1 - viveza) * w) for v, w in zip(BARRIOS[barrio(p)], (24, 36, 62)))
        l.caja(a, b, p["l"] * K, p["l"] * K, 0.5 if p["l"] < 70 else 0.9, c)
    x, y = en(0, 0)
    l.disco(x, y, 1.9, SOMBRA)
    l.disco(x, y, 1.4, ORO)


def plano():
    """La ficha de una parcela: el plano a la izquierda y la tarjeta de los datos a la derecha."""
    l = Lienzo(4, 34, 168, 72)
    mapa(l, 0.62)
    l.caja(62, 34.5, 109, 52, 6, CARTA)
    moneda(l, 71.4, 78.6, 4.2)
    return l.lista()


def senalada(p, y0):
    """La parcela, encendida, y una chincheta sobre ella."""
    l = Lienzo(5, y0, 56, 14)
    a, b = en(p["x"], p["z"])
    n = p["l"] * K
    l.caja(a - 0.7, b - 0.7, n + 1.4, n + 1.4, 1, SOMBRA)
    l.caja(a, b, n, n, 0.7, BLANCO)
    x, y = a + n / 2, b + n / 2
    l.forma([(x - 2.6, y - 4.4), (x + 2.6, y - 4.4), (x, y + 0.6)], SOMBRA)
    l.disco(x, y - 5.4, 3.3, SOMBRA)
    l.forma([(x - 2, y - 4.6), (x + 2, y - 4.6), (x, y - 0.4)], (247, 92, 92))
    l.disco(x, y - 5.4, 2.6, (247, 92, 92))
    l.disco(x, y - 5.4, 1, BLANCO)
    return l.lista()


def accion(x, w, icono, texto):
    l = Lienzo(x, 88, w, 18)
    l.caja(x + 0.4, 89.6, w - 1, 15, 5.4, SOMBRA)
    l.caja(x + 0.4, 88.8, w - 1, 15, 5.4, LINEA)
    l.caja(x + 1.1, 89.5, w - 2.4, 13.6, 4.8, CARTA2)
    ancho = letra(6.8).getlength(texto) / (E * 3)
    i = x + (w - ancho - 11) / 2
    icono(l, i + 4, 96.3)
    l.texto(texto, i + 11, 98.7, 6.8, BLANCO)
    return l.lista()


def i_ojo(l, x, y):
    l.forma([(x - 4.4, y), (x - 2, y - 2.4), (x, y - 3), (x + 2, y - 2.4), (x + 4.4, y), (x + 2, y + 2.4), (x, y + 3), (x - 2, y + 2.4)], BLANCO)
    l.disco(x, y, 1.6, CARTA2)


def i_lapiz(l, x, y):
    l.trazo([(x - 2.2, y + 2.2), (x + 2.2, y - 2.2)], 2, BLANCO)
    l.forma([(x - 3.8, y + 3.8), (x - 3.2, y + 0.9), (x - 0.9, y + 3.2)], BLANCO)


def main():
    for viejo in (RES / "textures/font").glob("inmo_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"inmo_{nombre}")

    trozos = {
        "pestanas": [pieza(pestana(n), 4, 34, f"pestana{n}") for n in range(3)],
        "filas": [[pieza(fila(y, q), 4, round(y - 1.6), f"fila{f}{q:d}") for q in (False, True)] for f, y in enumerate(FILAS)],
        "numeros": [], "vacio": pieza(vacio(), 4, 53, "vacio"), "plano": pieza(plano(), 4, 34, "plano"), "siguiente": pieza(siguiente(), 151, 18, "siguiente"),
        "visitar": pieza(accion(61, 111, i_ojo, "Visitar la parcela"), 61, 88, "visitar"),
        "acciones": [pieza(accion(61, 55, i_ojo, "Visitar"), 61, 88, "accion0"), pieza(accion(117, 55, i_lapiz, "Precio"), 117, 88, "accion1")],
        "sitios": {}, "etiquetas": [], "zonas": pieza(zonas(), 4, 34, "zonas"),
        "marcos": {b: pieza(marco(b), int(x) - 1, int(LINEAS[n]), f"marco_{b}") for b, (x, n, _) in ZONAS.items()}, "lugares": ZONAS,
        "filtros": {b: pieza(filtro(b), 134, 34, f"filtro_{b}") for b in ("todas", *ZONAS)},
    }
    for f, y in enumerate(FILAS):
        h = Hoja(f"numero{f}", [ficha(BARRIOS[b]) for b in ZONAS], round(y + 1), letras, prov, "inmo")
        trozos["numeros"].append({b: h.en(i, 7) for i, b in enumerate(ZONAS)})
        h = Hoja(f"etiqueta{f}", [etiqueta(b) for b in ZONAS], round(y + 0.6), letras, prov, "inmo")
        trozos["etiquetas"].append({b: h.en(i, 27) for i, b in enumerate(ZONAS)})
    h = Hoja("etiqueta_ficha", [etiqueta(b) for b in ZONAS], 38, letras, prov, "inmo")
    trozos["etiqueta"] = {b: h.en(i, 117) for i, b in enumerate(ZONAS)}
    alturas = {}
    for p in datos()["parcelas"]:
        if p["t"]:
            alturas.setdefault(int(en(0, p["z"] + p["l"] / 2)[1] - 9), []).append(p)
    for y0, todas in sorted(alturas.items()):
        for i in range(0, len(todas), 4):  # Como mucho, 1024 píxeles de ancho.
            h = Hoja(f"sitio{y0}_{i}", [senalada(p, y0) for p in todas[i:i + 4]], y0, letras, prov, "inmo")
            trozos["sitios"] |= {str(p["id"]): h.en(k, 5) for k, p in enumerate(todas[i:i + 4])}
    fuentes = RES / "font"
    (fuentes / "inmo_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    renglones = [(f"{n}{i}", tam, y + dy) for i, y in enumerate(FILAS) for n, tam, dy in (("numero", 7, 10.4), ("fila", 6.6, 6.4), ("nota", 5.4, 13.6), ("precio", 7, 10.4))]
    for nombre, tam, y in (*renglones, *((f"cuantas{i}", 5.6 if i == 1 else 6.6, y + 10.4) for i, y in enumerate(LINEAS)), ("vacio0", 6.8, 87), ("vacio1", 6, 96), ("parcela", 8.6, 45), ("dato0", 6, 53.6), ("dato1", 6, 61.4), ("dato2", 6, 69.2), ("precio", 9, 81.8), ("oficial", 5.4, 81)):
        (fuentes / f"inmo_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_inmobiliaria.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
