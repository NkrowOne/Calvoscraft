#!/usr/bin/env python3
"""Dibuja lo que comparten los puestos de la plaza (mercado, armería e inmobiliaria): el panel con su toldo, el monedero, los estantes y las etiquetas de los precios. Lo coloca Toldo.java.

    python3 puesto.py
"""
import json

from PIL import Image, ImageChops, ImageFilter

from generar_menu_calvomatica import HONDO, escritura, moneda
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, NOCHE, ORO, RAIZ, RES, SS, SUAVE, TINTA, TITULO, VERDE, X0, Y0, Lienzo, piezas, tono
from generar_menu_misiones import Hoja

#: Quién atiende cada puesto.
QUIENES = {"mercado": "candela", "armeria": "casilda", "inmobiliaria": "amparo"}
#: Lo más alto del dibujo. El panel sube más que los otros menús para que quepa el toldo con quien atiende.
ARRIBA = -24
#: Dónde caen los tres estantes.
ESTANTES = (36, 72, 108)


def busto(quien, alto=40):
    """Quien atiende, más grande que la cabecera: la cabeza asoma por encima del toldo."""
    n = round(alto * E * SS)
    im = Image.open(RAIZ / f"herramientas/retrato_{quien}.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)
    l = Lienzo(0, 17 - alto, alto + 2, alto)
    # Una sombra a la derecha lo separa del toldo
    sombra = Image.new("RGBA", im.size, (8, 20, 48, 255))
    sombra.putalpha(im.getchannel("A").filter(ImageFilter.GaussianBlur(5)).point(lambda a: round(a * 0.5)))
    l.pegar(sombra, 1.6, 17.6 - alto)
    l.pegar(im, 0, 17 - alto)
    return l.lista()


def fondo():
    l = Lienzo(X0, ARRIBA, ANCHO, ALTO + Y0 - ARRIBA)
    l.caja(-4, -17, 184, 243, 9, (8, 13, 27))
    l.caja(-3, -16, 182, 241, 8, LINEA)
    l.caja(-2.2, -15.2, 180.4, 239.4, 7.4, NOCHE)
    l.caja(-2.2, -15.2, 180.4, 32.2, 7.4, tono(AZUL, AZUL2, -15, 17))
    l.caja(-2.2, 9, 180.4, 8, 0, tono((32, 71, 129), AZUL2, 9, 17))
    # El toldo de rayas, por dentro del panel, y la sombra que deja
    for baja, claro, oscuro in ((1.4, (14, 34, 74, 130), (14, 34, 74, 130)), (0, BLANCO, (74, 128, 200))):
        toldo = Lienzo(X0, ARRIBA, ANCHO, ALTO + Y0 - ARRIBA)
        for k in range(10):
            x, color = -2.2 + k * 18.04, claro if k % 2 else oscuro
            toldo.disco(x + 9.02, -10.2 + baja, 4.6, color)
            toldo.caja(x, -15.2, 18.1, 5.4 + baja, 0, color)
        toldo.im.putalpha(ImageChops.multiply(toldo.im.getchannel("A"), l.im.getchannel("A")))
        l.im.alpha_composite(toldo.im)
    # El monedero
    l.caja(131, -4, 41, 11.4, 5.7, HONDO)
    moneda(l, 137.4, 1.7, 4.4)
    # Inventario del jugador
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def balda(l, y, rotulo=True):
    """Un estante: el género cae en las casillas de y y los precios van debajo."""
    l.caja(5, y - 1.6, 166, 29.6, 4, CARTA)
    # La primera casilla es el rótulo de la fila, no algo a la venta: va aparte
    if rotulo:
        l.caja(5, y - 1.6, 20, 29.6, 4, (20, 30, 54))
        l.caja(20, y - 1.6, 5, 29.6, 0, (20, 30, 54))
    l.caja(5, y + 17, 166, 1.8, 0, tono((214, 146, 52), (158, 98, 30), y + 17, y + 19))


def pestanas(l, todas, elegida):
    """Las pestañas de un puesto. @param todas nombre, dónde empieza y cuánto mide cada una"""
    for k, (nombre, x, w) in enumerate(todas):
        if k == elegida:
            l.caja(x, 20.2, w, 12.4, 5, ORO)
        else:
            boton(l, x, w)
        l.texto(nombre, x + w / 2, 29, 7, TINTA if k == elegida else SUAVE, "ms")


def boton(l, x, w):
    l.caja(x, 20.2, w, 12.4, 5, LINEA)
    l.caja(x + 0.7, 20.9, w - 1.4, 11, 4.4, CARTA2)


def estante(y, rotulo):
    l = Lienzo(4, y - 3, 168, 32)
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
    """La moneda de un precio: el número lo escribe el servidor a su lado."""
    l = Lienzo(0, 0, 18, 9)
    moneda(l, 3.9, 4.2, 2.6)
    return l.lista()


def hecho():
    """En lugar del precio: ya está entregado."""
    l = Lienzo(0, 0, 18, 9)
    l.trazo([(5.6, 4.4), (8, 6.8), (12.6, 2)], 1.7, VERDE)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("puesto_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, ARRIBA, letras, prov, "puesto_fondo"),
        "estantes": [[piezas(estante(y, r), 4, y - 3, letras, prov, f"puesto_estante{f}{r:d}") for r in (False, True)] for f, y in enumerate(ESTANTES)],
        "casillas": [suelta(marco(18, 4), y - 1, letras, prov, f"puesto_casilla{f}") for f, y in enumerate(ESTANTES)],
        "precios": [suelta(precio(), y + 19, letras, prov, f"puesto_precio{f}") for f, y in enumerate(ESTANTES)],
        "hechos": [suelta(hecho(), y + 19, letras, prov, f"puesto_hecho{f}") for f, y in enumerate(ESTANTES)],
    }
    h = Hoja("busto", [busto(q) for q in QUIENES.values()], -23, letras, prov, "puesto")
    trozos["bustos"] = {clave: h.en(i, 0) for i, clave in enumerate(QUIENES)}
    (RES / "font/puesto.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("puesto_nombre", 11, 4.6), ("puesto_monedas", 8, 4.6), ("puesto_monedas_chicas", 6.2, 3.9), ("puesto_frase", 7, 14.2), ("puesto_frase_larga", 6, 14), ("puesto_frase_menuda", 5, 13.8)]
    textos += [(f"puesto_{nombre}{f}", tam, y + dy) for f, y in enumerate(ESTANTES) for nombre, tam, dy in (("chico", 5.4, 25.2), ("mini", 4.6, 24.9), ("minimo", 3.7, 24.6))]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_puesto.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
