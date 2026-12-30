#!/usr/bin/env python3
"""Dibuja el menú de la armería: un fondo común, una pieza por pestaña y los marcos que se tiñen según el precio. Mismo sistema que generar_menu_mercado.py."""
import json
import sys

from PIL import Image, ImageChops

from generar_menu_ivy import (
    ALTO, ANCHO, BLANCO, CARTA, CARTA2, CIELO, CORAL, E, ESPACIOS, LILA, LINEA, NOCHE, ORO, RAIZ, RES, SS, SUAVE, TINTA, TITULO, VERDE, X0, Y0, Lienzo, moneda, piezas, tono,
)

HUECO, FONDO_HUECO = (40, 56, 94), (22, 32, 56)
GRANA, GRANA2, CREMA = (134, 38, 48), (78, 24, 40), (246, 232, 206)
NOMBRES = ("Básico", "Kits", "Armas", "Provisiones")
# De qué a qué columna del cofre va cada pestaña: la última es más ancha porque su nombre también lo es.
PESTANAS = ((5, 37.5), (44.5, 33.5), (80.5, 33.5), (116.5, 54.5))
KITS = ("Guerrero", "Arquero", "Campeón")
# Los mismos que Armeria.java: rebajado, más caro y agotado.
LEYENDA = (("Rebajado", (63, 154, 95)), ("Más caro", (201, 130, 46)), ("No disponible", (168, 67, 75)))


def busto(alto):
    n = round(alto * E * SS)
    return Image.open(RAIZ / "herramientas/retrato_casilda.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, NOCHE)
    l.caja(-2.2, -2.2, 180.4, 34, 7.4, tono(GRANA, GRANA2, -2, 32))
    l.caja(-2.2, 24, 180.4, 8, 0, tono((92, 28, 42), GRANA2, 24, 32))
    toldo = Lienzo(X0, Y0, ANCHO, ALTO)
    for k in range(10):
        x = -2.2 + k * 18.04
        color = CREMA if k % 2 else (176, 48, 56)
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
        toldo.disco(x + 9.02, 1.8, 9.02 * 0.5, color)
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
    toldo.im.putalpha(ImageChops.multiply(toldo.im.getchannel("A"), l.im.getchannel("A")).point(lambda a: round(a * 0.92)))
    l.im.alpha_composite(toldo.im)
    l.pegar(busto(42), 0, -10)
    l.texto("Armería", 45, 17, 11, BLANCO)
    l.caja(132, 8.6, 40, 12, 6, (52, 18, 32))
    moneda(l, 138.4, 14.6, 4.2)
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def i_pan(l, x, y):
    l.caja(x - 5.8, y - 2.8, 11.6, 6.6, 3.2, BLANCO)
    for k in (-3, 0, 3):
        l.trazo([(x + k - 0.8, y + 0.4), (x + k + 0.8, y - 1.8)], 0.9, CORAL)


def i_espada(l, x, y):
    l.trazo([(x - 1.6, y + 1.6), (x + 4.6, y - 4.6)], 2.1, BLANCO)
    l.trazo([(x - 4.2, y - 0.2), (x + 0.2, y + 4.2)], 1.5, BLANCO)
    l.trazo([(x - 2.2, y + 2.2), (x - 4.8, y + 4.8)], 1.5, BLANCO)


def i_escudo(l, x, y):
    l.forma([(x - 4.8, y - 4.6), (x, y - 5.8), (x + 4.8, y - 4.6), (x + 4.4, y + 1.4), (x, y + 5.8), (x - 4.4, y + 1.4)], BLANCO)
    l.trazo([(x, y - 3.2), (x, y + 2.8)], 1.1, LILA)
    l.trazo([(x - 2.4, y - 1), (x + 2.4, y - 1)], 1.1, LILA)


def i_flecha(l, x, y):
    l.trazo([(x - 4.4, y + 4.4), (x + 2.6, y - 2.6)], 1.3, BLANCO)
    l.forma([(x + 5.4, y - 5.4), (x + 4.2, y - 0.6), (x + 0.6, y - 4.2)], BLANCO)
    for k in (0, 1.8):
        l.trazo([(x - 4.6 + k, y + 1.6 - k), (x - 4.2 + k, y + 4.2 - k), (x - 1.6 + k, y + 4.6 - k)], 0.9, BLANCO)


def i_pollo(l, x, y):
    l.trazo([(x - 0.6, y + 0.6), (x - 4, y + 4)], 1.7, BLANCO)
    l.disco(x - 4.8, y + 3.6, 1.3, BLANCO)
    l.disco(x - 3.6, y + 4.8, 1.3, BLANCO)
    l.disco(x + 1.4, y - 1.4, 3.8, BLANCO)
    l.disco(x + 2.8, y - 2.8, 2.6, BLANCO)


def i_manzana(l, x, y):
    l.disco(x - 1.9, y + 1, 3.5, BLANCO)
    l.disco(x + 1.9, y + 1, 3.5, BLANCO)
    l.trazo([(x, y - 1.8), (x + 0.8, y - 5)], 1.1, BLANCO)
    l.forma([(x + 0.9, y - 3.4), (x + 4.4, y - 5.6), (x + 3.6, y - 2.6)], BLANCO)


def i_pocion(l, x, y):
    l.caja(x - 1.5, y - 5.8, 3, 5, 0.6, BLANCO)
    l.caja(x - 2.5, y - 5.8, 5, 1.6, 0.7, BLANCO)
    l.disco(x, y + 1.7, 4.2, BLANCO)
    l.disco(x - 1.2, y + 2.2, 1, LILA)
    l.disco(x + 1.4, y + 0.8, 0.8, LILA)


def i_corona(l, x, y):
    l.forma([(x - 5.4, y + 4), (x - 5.8, y - 3.2), (x - 2.6, y), (x, y - 5), (x + 2.6, y), (x + 5.8, y - 3.2), (x + 5.4, y + 4)], BLANCO)


FILAS = (
    ((CORAL, i_pan), (CIELO, i_espada), (LILA, i_escudo)),
    ((CIELO, i_espada), (VERDE, i_flecha), (ORO, i_corona)),
    ((CIELO, i_espada), (LILA, i_escudo), (VERDE, i_flecha)),
    ((CORAL, i_pollo), (ORO, i_manzana), (LILA, i_pocion)),
)


def pestana(n):
    """Las cuatro pestañas, los huecos y el pie. Ocupa las filas 1 a 5 del cofre."""
    l = Lienzo(4, 34, 168, 93)
    for k, nombre in enumerate(NOMBRES):
        x, w = PESTANAS[k]
        if k == n:
            l.caja(x, 36, w, 15.4, 5, ORO)
            l.texto(nombre, x + w / 2, 46.5, 7.2, TINTA, "ms")
        else:
            l.caja(x, 36, w, 15.4, 5, LINEA)
            l.caja(x + 0.7, 36.7, w - 1.4, 14, 4.4, CARTA2)
            l.texto(nombre, x + w / 2, 46.5, 7.2, SUAVE, "ms")
    for f in range(3):
        y = 54 + 18 * f
        color, icono = FILAS[n][f]
        l.caja(7.6, y - 0.4, 16.8, 16.8, 4.4, color)
        icono(l, 16, y + 8)
        for c in range(1, 6 if n == 1 else 9):
            x = 8 + 18 * c
            l.caja(x - 0.6, y - 0.6, 17.2, 17.2, 3.4, HUECO)
            l.caja(x, y, 16, 16, 3, FONDO_HUECO)
        if n == 1:
            l.caja(116, y - 0.6, 55, 17.2, 4.4, HUECO)
            l.caja(116.6, y, 53.8, 16, 4, CARTA)
            l.texto(KITS[f], 143.5, y + 6.2, 5.6, SUAVE, "ms")
    l.caja(5, 110.6, 166, 13.4, 6, CARTA)
    if n == 0:
        l.texto("Siempre disponible. Varía 4 monedas como máximo.", 88, 119.5, 6, SUAVE, "ms")
    else:
        for (nombre, color), x in zip(LEYENDA, (20, 70, 120)):
            l.caja(x - 7, 114.6, 5.4, 5.4, 1.6, color)
            l.texto(nombre, x, 119.5, 6.2, SUAVE)
    return l.lista()


def marco(w, r):
    """Se tiñe: por eso es blanco. Deja ver el fondo por dentro."""
    l = Lienzo(0, 0, w, 18)
    l.caja(0.2, 0.2, w - 0.4, 17.6, r, BLANCO)
    dentro = Lienzo(0, 0, w, 18)
    dentro.caja(1.6, 1.6, w - 3.2, 14.8, r - 1.2, BLANCO)
    im, hueco = l.lista(), dentro.lista()
    im.putalpha(ImageChops.subtract(im.getchannel("A"), hueco.getchannel("A").point(lambda a: round(a * 0.62))))
    return im


def suelta(im, y, letras, prov, nombre):
    """Una letra que coloca el servidor donde haga falta, a esa altura."""
    for x in (0, im.width - 1):
        if im.getpixel((x, 0))[3] == 0:
            im.putpixel((x, 0), (0, 0, 0, 1))
    c = chr(next(letras))
    im.save(RES / f"textures/font/{nombre}.png", optimize=True)
    prov.append({"type": "bitmap", "file": f"calvoscraft:font/{nombre}.png", "height": im.height // E, "ascent": TITULO[1] - y, "chars": [c]})
    return c


def una_moneda(f):
    l = Lienzo(119, 60 + 18 * f, 9, 9)
    moneda(l, 123.4, 64.6 + 18 * f, 3)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("armeria_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "armeria_fondo"),
        "pestanas": [piezas(pestana(n), 4, 34, letras, prov, f"armeria_pestana{n}") for n in range(4)],
        "casillas": [suelta(marco(18, 4), 53 + 18 * f, letras, prov, f"armeria_casilla{f}") for f in range(3)],
        "etiquetas": [suelta(marco(56, 5), 53 + 18 * f, letras, prov, f"armeria_etiqueta{f}") for f in range(3)],
        "monedas": [piezas(una_moneda(f), 119, 60 + 18 * f, letras, prov, f"armeria_moneda{f}") for f in range(3)],
    }
    fuentes = RES / "font"
    (fuentes / "armeria.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("armeria_monedas", 8, 17.4), ("armeria_frase", 7.4, 27)] + [(f"armeria_precio{f}", 8, 67.6 + 18 * f) for f in range(3)]
    for nombre, tam, y in textos:
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
    anchos = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/menu_ivy.json").read_text())["anchos"]
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_armeria.json").write_text(json.dumps(trozos | {"anchos": anchos}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_armeria.py ver.png
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (ANCHO * E * 4, ALTO * E), (70, 90, 110, 255))
        for n in range(4):
            im = fondo()
            im.alpha_composite(pestana(n), ((4 - X0) * E, (34 - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
