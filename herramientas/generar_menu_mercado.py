#!/usr/bin/env python3
"""Dibuja el menú del mercado: un fondo común y, encima, una pieza por pestaña. Mismo sistema que generar_menu_ivy.py."""
import json
from pathlib import Path

from PIL import Image, ImageChops

from generar_menu_ivy import AZUL, AZUL2, ALTO, ANCHO, BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, NOCHE, ORO, RAIZ, RES, SS, SUAVE, TINTA, TITULO, X0, Y0, Lienzo, moneda, piezas, tono

HUECO, FONDO_HUECO = (40, 56, 94), (22, 32, 56)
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
    l.caja(-2.2, -2.2, 180.4, 34, 7.4, tono(AZUL, AZUL2, -2, 32))
    l.caja(-2.2, 24, 180.4, 8, 0, tono((31, 69, 126), AZUL2, 24, 32))
    toldo = Lienzo(X0, Y0, ANCHO, ALTO)
    for k in range(10):
        x = -2.2 + k * 18.04
        color = BLANCO if k % 2 else (74, 128, 200)
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
        toldo.disco(x + 9.02, 1.8, 9.02 * 0.5, color)
        toldo.caja(x, -2.2, 18.1, 4.2, 0, color)
    toldo.im.putalpha(ImageChops.multiply(toldo.im.getchannel("A"), l.im.getchannel("A")).point(lambda a: round(a * 0.9)))
    l.im.alpha_composite(toldo.im)
    l.pegar(busto(42), 0, -10)
    l.texto("Mercado", 45, 17, 11, BLANCO)
    l.caja(132, 8.6, 40, 12, 6, (20, 26, 44))
    moneda(l, 138.4, 14.6, 4.2)
    # Inventario del jugador
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def pestana(n):
    """Todo lo que cambia: las tres pestañas y los huecos. Ocupa las filas 1 a 5 del cofre."""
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
            # En las dos primeras, la primera casilla es el rótulo de la fila: un objeto, sin hueco.
            if c or n == 2:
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
        "flechas": piezas(flechas(), 4, 108, letras, prov, "mercado_flechas"),
    }
    fuentes = RES / "font"
    (fuentes / "mercado.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    for nombre, tam, y in (("mercado_monedas", 8, 17.4), ("mercado_monedas_chicas", 6.2, 16.8), ("mercado_frase", 7.4, 27), ("mercado_pie", 6.6, 119.6)):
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
        todo = Image.new("RGBA", (ANCHO * E * 3, ALTO * E), (70, 90, 110, 255))
        for n in range(3):
            im = fondo()
            im.alpha_composite(pestana(n), ((4 - X0) * E, (34 - Y0) * E))
            if n != 1:
                im.alpha_composite(flechas(), ((4 - X0) * E, (108 - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
