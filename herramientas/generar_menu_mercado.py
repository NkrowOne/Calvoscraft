#!/usr/bin/env python3
"""Dibuja el menú del mercado: un fondo común y, encima, una pieza por pestaña. Mismo sistema que generar_menu_ivy.py."""
import json
from pathlib import Path

from PIL import Image, ImageChops

from generar_menu_ivy import (
    ALTO, ANCHO, BLANCO, CARTA, CARTA2, CIELO, CORAL, E, ESPACIOS, LILA, LINEA, NOCHE, ORO, RAIZ, RES, SS, SUAVE, TINTA, TITULO, VERDE, X0, Y0, Lienzo, moneda, piezas, tono,
)

HUECO, FONDO_HUECO = (40, 56, 94), (22, 32, 56)
HOJA, HOJA2 = (38, 128, 92), (24, 78, 74)
NOMBRES = ("Comprar", "Vender", "Jugadores")


def busto(alto):
    n = round(alto * E * SS)
    return Image.open(RAIZ / "herramientas/retrato_candela.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, NOCHE)
    # Cabecera, con un toldo de rayas arriba
    l.caja(-2.2, -2.2, 180.4, 34, 7.4, tono(HOJA, HOJA2, -2, 32))
    l.caja(-2.2, 24, 180.4, 8, 0, tono((27, 87, 78), HOJA2, 24, 32))
    toldo = Lienzo(X0, Y0, ANCHO, ALTO)
    for k in range(10):
        x = -2.2 + k * 18.04
        color = BLANCO if k % 2 else VERDE
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
        toldo.disco(x + 9.02, 1.8, 9.02 * 0.5, color)
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
    toldo.im.putalpha(ImageChops.multiply(toldo.im.getchannel("A"), l.im.getchannel("A")).point(lambda a: round(a * 0.9)))
    l.im.alpha_composite(toldo.im)
    l.pegar(busto(42), 0, -10)
    l.texto("Mercado", 45, 17, 11, BLANCO)
    l.caja(132, 8.6, 40, 12, 6, (16, 52, 52))
    moneda(l, 138.4, 14.6, 4.2)
    # Inventario del jugador
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def i_sofa(l, x, y):
    l.caja(x - 5, y - 4.4, 10, 6, 2, BLANCO)
    l.caja(x - 6.4, y - 1.2, 3, 5.6, 1.4, BLANCO)
    l.caja(x + 3.4, y - 1.2, 3, 5.6, 1.4, BLANCO)
    l.caja(x - 4, y + 0.6, 8, 3.8, 1, (222, 232, 250))


def i_ladrillo(l, x, y):
    for f, c in ((-4.6, (-5.4, 0.4)), (-1.2, (-3.4, 2.4)), (2.2, (-5.4, 0.4))):
        for k in c:
            l.caja(x + k, y + f, 5, 2.7, 0.7, BLANCO)


def i_estrella(l, x, y):
    import math
    l.forma([(x + (6 if k % 2 == 0 else 2.6) * math.sin(k * math.pi / 5), y - (6 if k % 2 == 0 else 2.6) * math.cos(k * math.pi / 5)) for k in range(10)], BLANCO)


def i_espiga(l, x, y):
    l.trazo([(x, y + 6), (x, y - 4)], 1.1, BLANCO)
    for k in (-3.6, -0.8, 2):
        l.forma([(x, y + k + 1.6), (x - 3.6, y + k - 2), (x - 0.6, y + k - 2.2)], BLANCO)
        l.forma([(x, y + k + 1.6), (x + 3.6, y + k - 2), (x + 0.6, y + k - 2.2)], BLANCO)
    l.disco(x, y - 5, 1.3, BLANCO)


def i_pez(l, x, y):
    l.forma([(x - 5.4, y), (x - 2, y - 3.6), (x + 1.6, y - 2.6), (x + 3, y), (x + 1.6, y + 2.6), (x - 2, y + 3.6)], BLANCO)
    l.forma([(x + 1.6, y), (x + 6, y - 3.6), (x + 6, y + 3.6)], BLANCO)
    l.disco(x - 2.6, y - 0.8, 0.8, CIELO)


def i_pico(l, x, y):
    l.trazo([(x - 4.4, y + 4.8), (x + 2, y - 1.6)], 1.7, BLANCO)
    l.trazo([(x - 3.4, y - 4.4), (x + 1.6, y - 4), (x + 4.6, y - 1), (x + 5, y + 4)], 1.9, BLANCO)


FILAS = {
    0: ((ORO, i_sofa), (CORAL, i_ladrillo), (LILA, i_estrella)),
    1: ((VERDE, i_espiga), (CIELO, i_pez), (CORAL, i_pico)),
}


def i_nevera(l, x, y):
    l.caja(x - 3.8, y - 6, 7.6, 12, 1.6, BLANCO)
    l.caja(x - 3.8, y - 1.6, 7.6, 0.9, 0, CIELO)
    l.caja(x - 2.6, y - 4.6, 1, 2.2, 0.4, CIELO)
    l.caja(x - 2.6, y + 0.4, 1, 3, 0.4, CIELO)


def i_banera(l, x, y):
    l.caja(x - 6.2, y - 0.6, 12.4, 1.8, 0.8, BLANCO)
    l.caja(x - 5, y, 10, 4.6, 2.2, BLANCO)
    l.caja(x - 3.8, y + 4, 1.4, 1.6, 0.4, BLANCO)
    l.caja(x + 2.4, y + 4, 1.4, 1.6, 0.4, BLANCO)
    l.trazo([(x + 3.8, y - 0.6), (x + 3.8, y - 5), (x + 1, y - 5), (x + 1, y - 3.4)], 1.2, BLANCO)


def i_maceta(l, x, y):
    l.forma([(x - 3.8, y + 1), (x + 3.8, y + 1), (x + 2.6, y + 6), (x - 2.6, y + 6)], BLANCO)
    l.trazo([(x, y + 1), (x, y - 3)], 1.1, BLANCO)
    l.forma([(x, y - 0.4), (x - 5, y - 2.4), (x - 3.4, y - 4.8)], BLANCO)
    l.forma([(x, y - 0.4), (x + 5, y - 2.4), (x + 3.4, y - 4.8)], BLANCO)
    l.disco(x, y - 4.4, 1.9, BLANCO)


def i_reloj(l, x, y):
    l.disco(x, y, 5.8, BLANCO)
    l.trazo([(x, y - 3.6), (x, y), (x + 2.6, y + 1.4)], 1.1, LILA)


#: Las dos páginas de muebles de «Comprar». Donde no hay icono va el bote de pintura, que es un objeto.
CASA = (((ORO, None), (CORAL, None), (CIELO, i_nevera)), ((CIELO, i_banera), (VERDE, i_maceta), (LILA, i_reloj)))


def pestana(n, filas=None):
    """Todo lo que cambia: las tres pestañas y los huecos. Ocupa las filas 1 a 5 del cofre."""
    filas = filas or FILAS.get(n)
    l = Lienzo(4, 34, 168, 93)
    for k, nombre in enumerate(NOMBRES):
        x = 5 + 56.5 * k
        if k == n:
            l.caja(x, 36, 53, 15.4, 5, ORO)
            l.texto(nombre, x + 26.5, 46.6, 7.6, TINTA, "ms")
        else:
            l.caja(x, 36, 53, 15.4, 5, LINEA)
            l.caja(x + 0.7, 36.7, 51.6, 14, 4.4, CARTA2)
            l.texto(nombre, x + 26.5, 46.6, 7.6, SUAVE, "ms")
    for f in range(3):
        y = 54 + 18 * f
        for c in range(9):
            x = 8 + 18 * c
            if c == 0 and filas:
                color, icono = filas[f]
                l.caja(x - 0.4, y - 0.4, 16.8, 16.8, 4.4, color)
                if icono:
                    icono(l, x + 8, y + 8)
                else:
                    l.caja(x + 1, y + 1, 14, 14, 3.4, FONDO_HUECO)
            else:
                l.caja(x - 0.6, y - 0.6, 17.2, 17.2, 3.4, HUECO)
                l.caja(x, y, 16, 16, 3, FONDO_HUECO)
    l.caja(5, 110.6, 166, 13.4, 6, CARTA)
    return l.lista()


def flechas():
    l = Lienzo(4, 108, 168, 18)
    for x, s in ((8, -1), (134, 1)):
        l.caja(x, 111.8, 34, 11, 5.5, CARTA2)
        m = x + 17
        l.trazo([(m - 2 * s, 113.9), (m + 1.6 * s, 117.3), (m - 2 * s, 120.7)], 1.6, BLANCO)
    return l.lista()


def main():
    hoja = RES / "textures/font"
    for viejo in hoja.glob("mercado_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "mercado_fondo"),
        "pestanas": [piezas(pestana(n), 4, 34, letras, prov, f"mercado_{NOMBRES[n].lower()}") for n in range(3)],
        "casa": [piezas(pestana(0, CASA[n]), 4, 34, letras, prov, f"mercado_casa{n + 1}") for n in range(2)],
        "flechas": piezas(flechas(), 4, 108, letras, prov, "mercado_flechas"),
    }
    fuentes = RES / "font"
    (fuentes / "mercado.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    for nombre, tam, y in (("mercado_monedas", 8, 17.4), ("mercado_frase", 7.4, 27), ("mercado_pie", 6.6, 119.6)):
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
    anchos = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/menu_ivy.json").read_text())["anchos"]
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_mercado.json").write_text(json.dumps(trozos | {"anchos": anchos}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_mercado.py ver.png
    import sys
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (ANCHO * E * 5, ALTO * E), (70, 90, 110, 255))
        for n in range(5):
            im = fondo()
            im.alpha_composite(pestana(n) if n < 3 else pestana(0, CASA[n - 3]), ((4 - X0) * E, (34 - Y0) * E))
            if n != 1:
                im.alpha_composite(flechas(), ((4 - X0) * E, (108 - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
