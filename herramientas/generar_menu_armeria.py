#!/usr/bin/env python3
"""Dibuja el menú de la armería: un fondo común, una pieza por pestaña y los marcos de lo que no se puede comprar. Mismo sistema que generar_menu_mercado.py."""
import json
import sys

from PIL import Image, ImageChops

from generar_menu_ivy import (
    ALTO, ANCHO, AZUL, AZUL2, BLANCO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, TITULO, X0, Y0, Lienzo, piezas, tono,
)
from generar_menu_calvomatica import CLARO, escritura, moneda, monton

NOMBRES = ("Básico", "Kits", "Armas", "Provisiones")
# De qué a qué columna del cofre va cada pestaña: la última es más ancha porque su nombre también lo es.
PESTANAS = ((5, 37.5), (44.5, 33.5), (80.5, 33.5), (116.5, 54.5))
KITS = ("Guerrero", "Arquero", "Campeón")


def busto(alto):
    n = round(alto * E * SS)
    return Image.open(RAIZ / "herramientas/retrato_casilda.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, tono(CLARO, (190, 116, 24), -3, 136))
    l.caja(-1.8, -1.8, 179.6, 225.6, 7, NOCHE)
    l.caja(-1.8, -1.8, 179.6, 40, 7, tono(AZUL, AZUL2, -2, 34))
    l.caja(-1.8, 20, 179.6, 116, 0, tono(AZUL2, NOCHE, 20, 110))
    # El toldo sale por encima del panel, como el de un puesto
    for sombra in (True, False):
        for k in range(10):
            x, dy = -4 + k * 18.4, 1.3 if sombra else 0
            color = (10, 24, 56, 150) if sombra else tono((255, 255, 255), (206, 218, 240), -9, 2) if k % 2 else tono((104, 160, 232), (44, 92, 164), -9, 2)
            if sombra:
                l.disco(x + 9.2, -1.6 + dy, 4.7, color)
                continue
            l.forma([(x + (1.2 if k == 0 else 0), -9.4), (x + 18.4 - (1.2 if k == 9 else 0), -9.4), (x + 18.5, -2.4), (x, -2.4)], color)
            l.caja(x + 4.5, -3, 9.4, 1.6, 0, color)
            l.disco(x + 9.2, -1.6, 4.7, color)
    l.caja(-4, -10, 184, 1.8, 0.9, tono(CLARO, ORO2, -10, -8))
    l.pegar(busto(30), 2, -10)
    # El monedero, con la moneda grande y su montón
    l.caja(118, 2.2, 55, 13, 6.5, tono(CLARO, ORO2, 2, 15))
    l.caja(118.9, 3.1, 53.2, 11.2, 5.6, (9, 15, 32))
    monton(l, [(166.8, 14.2, 2)])
    moneda(l, 124.6, 8.4, 7)
    l.texto("Armería", 36, 10.2, 9.4, (10, 24, 56))
    l.texto("Armería", 36, 9.7, 9.4, BLANCO)
    # Inventario del jugador
    l.caja(-1.8, 136.4, 179.6, 0.8, 0, (190, 116, 24))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def balda(l, y, hasta=171):
    """Un estante iluminado: el género cae en las casillas de y y los precios van en el canto."""
    l.caja(5, y - 2.4, 166, 29, 4, (7, 12, 26))
    l.caja(5.8, y - 1.6, 164.4, 27.4, 3.4, tono((54, 88, 148), (18, 30, 60), y - 2, y + 17))
    for c in range(1, 9):  # Un foco sobre cada cosa
        x = 16 + 18 * c
        luz = Lienzo(l.x, l.y, l.w, l.h)
        luz.forma([(x - 2.4, y - 1.6), (x + 2.4, y - 1.6), (x + 8, y + 16.4), (x - 8, y + 16.4)], (190, 220, 255, 26))
        luz.caja(x - 2, y - 1.6, 4, 0.9, 0.4, (255, 240, 190, 210))
        l.im.alpha_composite(luz.im)
    # La primera casilla es el rótulo de la fila, no algo a la venta: va aparte
    l.caja(5.8, y - 1.6, 19.4, 20, 3.4, (12, 20, 42))
    l.caja(24.6, y - 1.6, 1, 18.4, 0, (190, 116, 24))
    l.caja(5, y + 16.4, 166, 10.4, 2.4, tono((222, 150, 44), (146, 84, 20), y + 16, y + 27))
    l.caja(5, y + 16.4, 166, 1, 0.5, CLARO)


def pestana(n):
    """Las cuatro pestañas y los tres estantes. Ocupa las filas 0 a 5 del cofre."""
    l = Lienzo(4, 16, 168, 120)
    for k, nombre in enumerate(NOMBRES):
        x, w = PESTANAS[k]
        if k == n:
            l.caja(x, 18.6, w, 13.4, 5, (150, 88, 20))
            l.caja(x, 17.6, w, 13.4, 5, tono(CLARO, ORO2, 14, 32))
            l.texto(nombre, x + w / 2, 27, 7.2, TINTA, "ms")
        else:
            l.caja(x, 17.6, w, 13.4, 5, (92, 132, 200))
            l.caja(x + 0.7, 18.3, w - 1.4, 12, 4.4, tono((44, 74, 132), (30, 52, 98), 18, 31))
            l.texto(nombre, x + w / 2, 27, 7.2, (205, 219, 244), "ms")
    for f in range(3):
        y = 36 + 36 * f
        balda(l, y)
        if n == 1:
            l.texto(KITS[f], 10, y + 23.8, 6.6, TINTA)
            # La etiqueta grande del kit
            l.caja(118, y - 0.2, 51, 24.6, 5, (96, 54, 10))
            l.caja(118, y - 1, 51, 24, 5, tono(CLARO, (190, 116, 24), y - 1, y + 23))
            l.caja(119, y, 49, 22, 4.2, (9, 15, 32))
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


def precio():
    """La etiqueta de un precio, con su moneda: el número lo escribe el servidor encima."""
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (9, 15, 32))
    moneda(l, 3.9, 4.2, 2.6)
    return l.lista()


def una_moneda(f):
    y = 47 + 36 * f
    l = Lienzo(120, y - 8, 16, 16)
    moneda(l, 127.6, y - 0.4, 6)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("armeria_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "armeria_fondo"),
        "pestanas": [piezas(pestana(n), 4, 16, letras, prov, f"armeria_pestana{n}") for n in range(4)],
        "casillas": [suelta(marco(18, 4), 35 + 36 * f, letras, prov, f"armeria_casilla{f}") for f in range(3)],
        "precios": [suelta(precio(), 53 + 36 * f, letras, prov, f"armeria_precio{f}") for f in range(3)],
        "monedas": [piezas(una_moneda(f), 120, 39 + 36 * f, letras, prov, f"armeria_moneda{f}") for f in range(3)],
    }
    fuentes = RES / "font"
    (fuentes / "armeria.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("armeria_monedas", 9, 11.9), ("armeria_monedas_chicas", 7, 11.2), ("armeria_frase", 6.6, 15.9)] + [(f"armeria_precio{f}", 9, 49.8 + 36 * f) for f in range(3)] + [(f"armeria_aviso{f}", 7, 49.2 + 36 * f) for f in range(3)] + [(f"armeria_mini{f}", 4.4, 58.8 + 36 * f) for f in range(3)] + [(f"armeria_chico{f}", 5.2, 59 + 36 * f) for f in range(3)]
    medidas = {nombre: medida for nombre, medida in (escritura(*t) for t in textos)}
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_armeria.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_armeria.py ver.png
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (ANCHO * E * 4, ALTO * E), (70, 90, 110, 255))
        for n in range(4):
            im = fondo()
            im.alpha_composite(pestana(n), ((4 - X0) * E, (16 - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
