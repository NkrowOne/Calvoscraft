#!/usr/bin/env python3
"""Dibuja lo que comparten los puestos de la plaza (mercado, armería e inmobiliaria): el panel con su toldo, el monedero, los estantes y las etiquetas de los precios. Lo coloca Toldo.java.

    python3 puesto.py
"""
import json

from PIL import Image, ImageChops

from generar_menu_calvomatica import CLARO, HONDO, escritura, moneda, monton
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, TITULO, X0, Y0, Lienzo, piezas, tono
from generar_menu_misiones import Hoja

#: Quién atiende cada puesto.
QUIENES = {"mercado": "candela", "armeria": "casilda", "inmobiliaria": "amparo"}
#: Dónde caen los tres estantes.
ESTANTES = (36, 72, 108)


def busto(quien, alto=30):
    n = round(alto * E * SS)
    im = Image.open(RAIZ / f"herramientas/retrato_{quien}.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)
    l = Lienzo(2, -10, alto, alto)
    l.pegar(im, 2, -10)
    return l.lista()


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
    # El monedero, con la moneda grande y su montón
    l.caja(118, 0.6, 55, 12.4, 6.2, tono(CLARO, ORO2, 0, 13))
    l.caja(118.9, 1.5, 53.2, 10.6, 5.3, HONDO)
    monton(l, [(166.8, 12, 2)])
    moneda(l, 124.4, 5.9, 5.9)
    # Inventario del jugador
    l.caja(-1.8, 136.4, 179.6, 0.8, 0, (190, 116, 24))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def balda(l, y, rotulo=True):
    """Un estante iluminado: el género cae en las casillas de y y los precios van en el canto."""
    l.caja(5, y - 2.4, 166, 29, 4, (7, 12, 26))
    l.caja(5.8, y - 1.6, 164.4, 27.4, 3.4, tono((54, 88, 148), (18, 30, 60), y - 2, y + 17))
    for c in range(1 if rotulo else 0, 9):  # Un foco sobre cada cosa
        x = 16 + 18 * c
        luz = Lienzo(l.x, l.y, l.w, l.h)
        luz.forma([(x - 2.4, y - 1.6), (x + 2.4, y - 1.6), (x + 8, y + 16.4), (x - 8, y + 16.4)], (190, 220, 255, 26))
        luz.caja(x - 2, y - 1.6, 4, 0.9, 0.4, (255, 240, 190, 210))
        l.im.alpha_composite(luz.im)
    # La primera casilla es el rótulo de la fila, no algo a la venta: va aparte
    if rotulo:
        l.caja(5.8, y - 1.6, 19.4, 20, 3.4, (12, 20, 42))
        l.caja(24.6, y - 1.6, 1, 18.4, 0, (190, 116, 24))
    l.caja(5, y + 16.4, 166, 10.4, 2.4, tono((222, 150, 44), (146, 84, 20), y + 16, y + 27))
    l.caja(5, y + 16.4, 166, 1, 0.5, CLARO)


def pestanas(l, todas, elegida):
    """Las pestañas de un puesto. @param todas nombre, dónde empieza y cuánto mide cada una"""
    for k, (nombre, x, w) in enumerate(todas):
        if k == elegida:
            l.caja(x, 21.2, w, 12.4, 5, (150, 88, 20))
            l.caja(x, 20.2, w, 12.4, 5, tono(CLARO, ORO2, 17, 34))
        else:
            boton(l, x, w)
        l.texto(nombre, x + w / 2, 29, 7, TINTA if k == elegida else (205, 219, 244), "ms")


def boton(l, x, w):
    l.caja(x, 20.2, w, 12.4, 5, (92, 132, 200))
    l.caja(x + 0.7, 20.9, w - 1.4, 11, 4.4, tono((44, 74, 132), (30, 52, 98), 20, 33))


def estante(y, rotulo):
    l = Lienzo(4, y - 3, 168, 31)
    balda(l, y, rotulo)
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


def hecho():
    """En lugar del precio: ya está entregado."""
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (52, 146, 80))
    l.trazo([(6.6, 4.4), (8.4, 6.2), (11.8, 2.6)], 1.3, BLANCO)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("puesto_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "puesto_fondo"),
        "estantes": [[piezas(estante(y, r), 4, y - 3, letras, prov, f"puesto_estante{f}{r:d}") for r in (False, True)] for f, y in enumerate(ESTANTES)],
        "casillas": [suelta(marco(18, 4), y - 1, letras, prov, f"puesto_casilla{f}") for f, y in enumerate(ESTANTES)],
        "precios": [suelta(precio(), y + 17, letras, prov, f"puesto_precio{f}") for f, y in enumerate(ESTANTES)],
        "hechos": [suelta(hecho(), y + 17, letras, prov, f"puesto_hecho{f}") for f, y in enumerate(ESTANTES)],
    }
    h = Hoja("busto", [busto(q) for q in QUIENES.values()], -10, letras, prov, "puesto")
    trozos["bustos"] = {clave: h.en(i, 2) for i, clave in enumerate(QUIENES)}
    (RES / "font/puesto.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("puesto_nombre", 9.4, 10.2), ("puesto_monedas", 9, 9.7), ("puesto_monedas_chicas", 7, 9), ("puesto_frase", 6.6, 17.9), ("puesto_frase_larga", 5.8, 17.8), ("puesto_frase_menuda", 5, 17.6)]
    textos += [(f"puesto_{nombre}{f}", tam, y + dy) for f, y in enumerate(ESTANTES) for nombre, tam, dy in (("chico", 5.2, 23), ("mini", 4.4, 22.8), ("minimo", 3.6, 22.5))]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_puesto.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
