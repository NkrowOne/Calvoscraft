#!/usr/bin/env python3
"""Dibuja lo que comparten los puestos de la plaza (mercado, armería, sastrería, bazar, pizzería, instrumentos, taller e inmobiliaria): el panel con su toldo, el monedero, los estantes y las etiquetas de los precios. Lo coloca Toldo.java.

    python3 puesto.py
"""
import json

import numpy as np
from PIL import Image, ImageChops, ImageFilter

from generar_menu_calvomatica import CLARO, HONDO, escritura, moneda, monton
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, E, ESPACIOS, LINEA, NOCHE, ORO2, RAIZ, RES, SS, TINTA, TITULO, X0, Y0, Lienzo, piezas, tono
from generar_menu_misiones import Hoja

#: Quién atiende cada puesto.
QUIENES = {"mercado": "candela", "armeria": "casilda", "inmobiliaria": "amparo", "sastreria": "pura", "bazar": "gus", "comida": "vito", "instrumentos": "lola", "arsenal": "fausto", "taller": "roque", "barra": "manoli"}
#: El color de cada puesto: tono, en grados, y cuánto. Lo que sale en azul en el dibujo toma ese; None lo deja en azul marino.
COLORES = {"mercado": (158, 0.95), "armeria": (354, 0.95), "inmobiliaria": (None, 1), "sastreria": (276, 0.8), "bazar": (322, 0.85), "comida": (22, 0.95), "instrumentos": (184, 0.95), "arsenal": (196, 0.95), "taller": (212, 0.36), "barra": (342, 0.8)}
#: Lo más alto del dibujo. El panel sube más que los otros menús para que quepa el toldo con quien atiende.
ARRIBA = -24
#: Dónde caen los tres estantes.
ESTANTES = (36, 72, 108)
#: Lo que mide de ancho el botón que pide el segundo clic: cabe «Confirma con otro clic: ¤12 500». También en Toldo.java.
CONFIRMA = 90


def tenir(im, tono_, fuerza=1.0):
    """Cambia los azules del dibujo por otro color y deja lo demás (oro, blanco, madera) como está.

    @param tono_ en grados; None lo deja en azul  @param fuerza cuánto color lleva, respecto al azul"""
    if tono_ is None:
        return im
    a = np.asarray(im.convert("RGBA")).astype(float) / 255
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    alto, bajo = a[..., :3].max(-1), a[..., :3].min(-1)
    azul = (b == alto) & (alto > bajo) & (g >= r - 0.01) & ((alto - bajo) / np.maximum(alto, 0.01) > 0.08)
    sat = np.clip((alto - bajo) / np.maximum(alto, 0.01) * fuerza, 0, 1)
    h = tono_ / 60
    for c, desde in enumerate((5, 3, 1)):
        k = (desde + h) % 6
        a[..., c] = np.where(azul, alto - alto * sat * np.clip(np.minimum(k, 4 - k), 0, 1), a[..., c])
    return Image.fromarray((a * 255).round().astype("uint8"), "RGBA")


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
    # El monedero, con la moneda grande y su montón
    l.caja(118, -4.2, 55, 12.4, 6.2, tono(CLARO, ORO2, -5, 8))
    l.caja(118.9, -3.3, 53.2, 10.6, 5.3, HONDO)
    monton(l, [(166.8, 7.2, 2)])
    moneda(l, 124.4, 1.1, 5.9)
    return l.lista()


def inventario():
    """Los huecos del jugador, para los puestos en los que se venden cosas suyas."""
    l = Lienzo(4, 136, 168, 84)
    l.caja(5, 136.4, 166, 83, 5, (13, 20, 38))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def balda(l, y, rotulo=True, canto=10.4):
    """Un estante iluminado: el género cae en las casillas de y y los precios van en el canto."""
    l.caja(5, y - 2.4, 166, 18.6 + canto, 6, (7, 12, 26))
    l.caja(5.8, y - 1.6, 164.4, 17 + canto, 5.2, tono((54, 88, 148), (18, 30, 60), y - 2, y + 17))
    for c in range(1 if rotulo else 0, 9):  # Un foco sobre cada cosa
        x = 16 + 18 * c
        luz = Lienzo(l.x, l.y, l.w, l.h)
        luz.forma([(x - 2.4, y - 1.6), (x + 2.4, y - 1.6), (x + 8, y + 16.4), (x - 8, y + 16.4)], (190, 220, 255, 26))
        luz.caja(x - 2, y - 1.6, 4, 0.9, 0.4, (255, 240, 190, 210))
        l.im.alpha_composite(luz.im)
    # La primera casilla es el rótulo de la fila, no algo a la venta: va aparte
    if rotulo:
        l.caja(5.8, y - 1.6, 18.8, 20, 5.2, (12, 20, 42))
        l.caja(12, y - 1.6, 12.6, 18, 0, (12, 20, 42))
        l.caja(24.6, y - 1.6, 1, 18.4, 0, (190, 116, 24))
    l.caja(5, y + 16.4, 166, canto, 6, tono((222, 150, 44), (146, 84, 20), y + 16, y + 16.6 + canto), arriba=False)
    l.caja(5, y + 16.4, 166, 1, 0.5, CLARO)


def pestanas(l, todas, elegida):
    """Las pestañas de un puesto. @param todas nombre, dónde empieza y cuánto mide cada una"""
    for k, (nombre, x, w) in enumerate(todas):
        if k == elegida:
            l.caja(x, 21.2, w, 12.4, 6, (150, 88, 20))
            l.caja(x, 20.2, w, 12.4, 6, tono(CLARO, ORO2, 17, 34))
        else:
            boton(l, x, w)
        l.texto(nombre, x + w / 2, 29, 7, TINTA if k == elegida else (205, 219, 244), "ms")


def boton(l, x, w):
    l.caja(x, 20.2, w, 12.4, 6, (92, 132, 200))
    l.caja(x + 0.7, 20.9, w - 1.4, 11, 5.3, tono((44, 74, 132), (30, 52, 98), 20, 33))


def para_tenir(l, x, y, w, h):
    """Un botón que no es el principal, con el filo y el relieve de los de las ventanas. Va en gris: el servidor lo tiñe del color del menú (Pie.claro)."""
    l.caja(x, y + 1.4, w, h + 0.6, 6, (62, 62, 62))
    l.caja(x, y, w, h, 6, (255, 255, 255))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.2, tono((190, 190, 190), (140, 140, 140), y, y + h))


def estante(y, rotulo):
    l = Lienzo(4, y - 3, 168, 32)
    balda(l, y, rotulo)
    return l.lista()


def foco():
    """Lo elegido, sin marco: la luz de su lámpara, que cae hasta la balda. Se tiñe: por eso es blanco."""
    k = E * SS
    im = Image.new("L", (18 * k, 18 * k))
    for py in range(im.height):
        y = (py + .5) / k
        medio, fuerza = 2.4 + 6.2 * (y / 17) ** .85, .9 - .34 * y / 17
        for px in range(im.width):
            x = (px + .5) / k - 9
            borde = min(1, max(0, (medio - abs(x)) / (.5 + 1.5 * y / 17)))
            charco = max(0, 1 - (x / 8.9) ** 2 - ((y - 15.9) / 2.5) ** 2)
            im.putpixel((px, py), round(255 * min(.96, borde * borde * (3 - 2 * borde) * fuerza + .8 * charco ** .7)))
    luz = Image.new("RGBA", im.size, BLANCO + (255,) if len(BLANCO) == 3 else BLANCO)
    luz.putalpha(im)
    return luz.resize((18 * E, 18 * E), Image.Resampling.LANCZOS)


def sombra():
    """Lo que no queda: su trozo de estante, a oscuras."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.5, 0.2, 17, 17.6, 2.5, (4, 8, 18, 150))
    return l.lista()


def suelta(im, y, letras, prov, nombre):
    """Un dibujo que coloca el servidor donde haga falta, a esa altura. El juego no admite letras de más de 256 píxeles: lo más ancho va en trozos."""
    for x in (0, im.width - 1):
        if im.getpixel((x, 0))[3] == 0:
            im.putpixel((x, 0), (0, 0, 0, 1))
    trozos = []
    for n, x in enumerate(range(0, im.width, 60 * E)):
        parte = im.crop((x, 0, min(im.width, x + 60 * E), im.height))
        if parte.getpixel((parte.width - 1, 0))[3] == 0:
            parte.putpixel((parte.width - 1, 0), (0, 0, 0, 1))
        c, archivo = chr(next(letras)), nombre + (f"_{n}" if im.width > 60 * E else "")
        parte.save(RES / f"textures/font/{archivo}.png", optimize=True)
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}.png", "height": im.height // E, "ascent": TITULO[1] - y, "chars": [c]})
        trozos.append(c)
    return "\ue110".join(trozos)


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


def gratis():
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (52, 146, 80))
    l.texto("Gratis", 9, 5.9, 4.8, BLANCO, "ms")
    return l.lista()


def agotado():
    """En lugar del precio: no queda ninguno, o ya ha comprado los que puede."""
    l = Lienzo(0, 0, 18, 9)
    l.caja(0.4, 0.4, 17.2, 8.2, 2, (60, 34, 8))
    l.caja(0.9, 0.7, 16.2, 7.2, 1.7, (78, 84, 98))
    l.texto("Agotado", 9, 5.7, 4, (226, 232, 244), "ms")
    return l.lista()


def confirma():
    """El botón que pide el segundo clic: va en el canto del estante, bajo lo que se acaba de pulsar."""
    l = Lienzo(0, 0, CONFIRMA, 11)
    l.caja(0.4, 0.4, CONFIRMA - 0.8, 10.2, 5.1, (24, 70, 42))
    l.caja(1.1, 0.9, CONFIRMA - 2.2, 8.6, 4.3, tono((132, 222, 158), (74, 172, 104), 1, 9))
    return l.lista()


def tarima(l, fondo=tono((34, 54, 98), (12, 20, 42), 144, 186), luz=(200, 224, 255)):
    """Donde va un objeto a más del doble (Vitrina.java), en la ficha de lo elegido: una tarima con tres focos."""
    l.caja(9, 143.5, 50, 45.5, 4.4, fondo)
    x, suelo = 34, 182.6
    for de, a, ancho, fuerza in ((x, x, 17, 34), (x - 15, x - 5, 10, 22), (x + 15, x + 5, 10, 22)):
        foco = Lienzo(l.x, l.y, l.w, l.h)
        foco.forma([(de - 1.7, 145), (de + 1.7, 145), (a + ancho, suelo), (a - ancho, suelo)], (*luz, fuerza))
        l.im.alpha_composite(foco.im)
        l.caja(de - 2.3, 143.5, 4.6, 1.5, 0.7, (255, 240, 196))
    for dy, rx, ry, c in ((2.4, 21, 3.8, (110, 62, 16)), (1.2, 21, 3.8, (190, 116, 24)), (0, 21, 3.8, (246, 196, 96)), (0, 19.3, 3.1, (92, 58, 30)), (-0.3, 14.5, 2.1, (112, 72, 38))):
        l._capa(lambda d: d.ellipse((*l._p(x - rx, suelo + dy - ry), *l._p(x + rx, suelo + dy + ry)), fill=255), c)


def ficha():
    """Lo elegido, debajo de los estantes: a la izquierda va su objeto."""
    l = Lienzo(4, 138, 168, 57)
    l.caja(5, 139.5, 166, 53.5, 6, (7, 12, 26))
    l.caja(5.8, 140.3, 164.4, 51.9, 5.3, tono((40, 66, 116), (20, 33, 66), 140, 192))
    tarima(l)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("puesto_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE500))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": {q: piezas(tenir(fondo(), *c), X0, ARRIBA, letras, prov, f"puesto_fondo_{q}") for q, c in COLORES.items()},
        "inventario": {q: piezas(tenir(inventario(), *c), 4, 136, letras, prov, f"puesto_inventario_{q}") for q, c in COLORES.items()},
        "estantes": {q: [[piezas(tenir(estante(y, r), *COLORES[q]), 4, y - 3, letras, prov, f"puesto_estante_{q}{f}{r:d}") for r in (False, True)] for f, y in enumerate(ESTANTES)] for q in ("mercado", "armeria", "sastreria")},
        "ficha": {q: piezas(tenir(ficha(), *COLORES[q]), 4, 138, letras, prov, f"puesto_ficha_{q}") for q in ("mercado", "armeria")},
        "focos": [suelta(foco(), y - 1, letras, prov, f"puesto_foco{f}") for f, y in enumerate(ESTANTES)],
        "sombras": [suelta(sombra(), y - 1, letras, prov, f"puesto_sombra{f}") for f, y in enumerate(ESTANTES)],
        "precios": [suelta(precio(), y + 17, letras, prov, f"puesto_precio{f}") for f, y in enumerate(ESTANTES)],
        "hechos": [suelta(hecho(), y + 17, letras, prov, f"puesto_hecho{f}") for f, y in enumerate(ESTANTES)],
        "gratis": [suelta(gratis(), y + 17, letras, prov, f"puesto_gratis{f}") for f, y in enumerate(ESTANTES)],
        "agotados": [suelta(agotado(), y + 17, letras, prov, f"puesto_agotado{f}") for f, y in enumerate(ESTANTES)],
        "confirma": [suelta(confirma(), y + 16, letras, prov, f"puesto_confirma{f}") for f, y in enumerate(ESTANTES)],
        # El filo de sus pestañas: el color de los botones que no son el principal
        "color": {q: int("%02x%02x%02x" % tenir(Image.new("RGBA", (1, 1), (96, 138, 212, 255)), *c).getpixel((0, 0))[:3], 16) for q, c in COLORES.items()},
    }
    h = Hoja("busto", [busto(q) for q in QUIENES.values()], -23, letras, prov, "puesto")
    trozos["bustos"] = {clave: h.en(i, 0) for i, clave in enumerate(QUIENES)}
    (RES / "font/puesto.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("puesto_nombre", 11, 4.6), ("puesto_monedas", 9, 4.9), ("puesto_monedas_chicas", 7, 4.2), ("puesto_frase", 7, 14.2), ("puesto_frase_larga", 6, 14), ("puesto_frase_menuda", 5, 13.8)]
    textos += [(f"puesto_{nombre}{f}", tam, y + dy) for f, y in enumerate(ESTANTES) for nombre, tam, dy in (("chico", 5.2, 23), ("mini", 4.4, 22.8), ("minimo", 3.6, 22.5), ("otro", 5.6, 23.1))]
    textos += [("puesto_cosa", 8.6, 152.4), ("puesto_cosa0", 6.2, 161.6), ("puesto_cosa1", 6.2, 168.8), ("puesto_cuesta", 11, 185.6), ("puesto_queda", 6.2, 184.6)]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_puesto.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
