#!/usr/bin/env python3
"""Dibuja el aparato pirata (la prueba de colores para abrir una base) y el botín de sus cofres. Mismo sistema que generar_menu_ivy.py; los coloca Pirateo.java.

    python3 generar_menu_pirateo.py [ver.png]
"""
import json
import sys

from PIL import Image, ImageFont

from generar_iconos_titulo import CREMA, HIERRO, MADERA, MADERA2, NEGRO, ORO as DORADO, Mini
from generar_menu_ivy import ALTO, ANCHO, BLANCO, E, ESPACIOS, LETRAS, ORO, ORO2, RAIZ, RES, SS, TINTA, TITULO, X0, Y0, Lienzo, piezas, tono

NOCHE, FONDO, CARTA, CARTA2, LINEA = (8, 27, 33), (12, 38, 45), (16, 50, 58), (24, 68, 77), (48, 116, 124)
CABECERA, CABECERA2, SUAVE = (28, 134, 136), (14, 82, 90), (158, 204, 206)
#: Los cuatro botones, en el orden de Pirateo.Color: el claro, el suyo y el del canto. Cada uno lleva además su figura, para quien no distingue los colores.
COLORES = {
    "rojo": ((255, 122, 112), (222, 58, 58), (132, 24, 34)),
    "verde": ((142, 232, 128), (62, 176, 82), (22, 100, 48)),
    "azul": ((120, 178, 255), (50, 108, 226), (22, 52, 138)),
    "amarillo": ((255, 232, 130), (244, 186, 40), (158, 100, 14)),
}
#: Dónde va cada botón y cuánto mide.
BOTONES = {"rojo": (5, 55), "verde": (98, 55), "azul": (5, 91), "amarillo": (98, 91)}
BOTON = (73, 33)
#: Cuántos colores tiene cada ronda, y cada cuánto va uno cuando se enseñan y cuando se repiten.
RONDAS, GRANDE, CHICO = (3, 4, 5), 31, 19


def figura(l, cual, x, y, r, color):
    if cual == "rojo":
        l.forma([(x, y - r * 1.15), (x + r * 1.15, y), (x, y + r * 1.15), (x - r * 1.15, y)], color)
    elif cual == "verde":
        l.forma([(x, y - r), (x + r * 1.15, y + r * 0.9), (x - r * 1.15, y + r * 0.9)], color)
    elif cual == "azul":
        l.disco(x, y, r, color)
    else:
        l.caja(x - r * 0.9, y - r * 0.9, r * 1.8, r * 1.8, r * 0.3, color)


def aparato():
    """Una caja con su pantalla, dos mandos y la antena."""
    m = Mini(20, 28, 16)
    m.caja(-7, 0, -4, 7, 3, 5, NEGRO)
    m.caja(-6, 3, -1, 6, 12, 4, (58, 66, 84))
    m.caja(-4.8, 5, -1.6, 4.8, 11, -1, (20, 60, 66), liso=True)
    for x, y, w, c in ((-4, 9.4, 4, (110, 240, 190)), (-4, 7.8, 6, (110, 240, 190)), (-4, 6.2, 2.6, (255, 206, 80))):
        m.caja(x, y, -1.9, x + w, y + 0.8, -1.6, c, liso=True)
    for x, c in ((-5.4, COLORES["rojo"][1]), (-2.4, COLORES["verde"][1]), (0.6, COLORES["azul"][1]), (3.6, COLORES["amarillo"][1])):
        m.caja(x, 3, -3.4, x + 1.8, 4.2, -1.6, c, liso=True)
    m.caja(4, 12, 1, 4.8, 18, 1.8, HIERRO)
    m.caja(3.4, 18, 0.4, 5.4, 20, 2.4, (240, 74, 68), liso=True)
    return m.revelar(round(40 * E * SS))


def cofre():
    """Abierto y con lo de dentro a la vista."""
    m = Mini(20, 28, 18)
    m.caja(-7, 0, -4.5, 7, 7, 4.5, MADERA)
    m.caja(-7.3, 0, -4.8, -5.6, 7.2, 4.8, MADERA2)
    m.caja(5.6, 0, -4.8, 7.3, 7.2, 4.8, MADERA2)
    m.caja(-7, 7, 3.4, 7, 14.5, 5.4, MADERA)
    m.caja(-7.3, 7, 3.2, -5.6, 14.7, 5.6, MADERA2)
    m.caja(5.6, 7, 3.2, 7.3, 14.7, 5.6, MADERA2)
    m.caja(-5.4, 7, -3.6, 5.4, 8, 3.2, DORADO)
    m.moneda(-2.4, 8, -1, 2.4, 1.1)
    m.moneda(1.4, 8, 0.8, 2.4, 1.1)
    m.caja(2.4, 8, -2.6, 4.6, 10.4, -0.6, (94, 226, 222), liso=True)
    m.caja(-1.2, 4.4, -5.4, 1.2, 7.6, -4.5, CREMA)
    return m.revelar(round(40 * E * SS))


def panel(icono):
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (4, 14, 18))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, tono(FONDO, NOCHE, 30, 130))
    l.caja(-2.2, -2.2, 180.4, 33.4, 7.4, tono(CABECERA, CABECERA2, -2, 31))
    l.caja(-2.2, 24, 180.4, 7.2, 0, tono((18, 95, 102), CABECERA2, 24, 31))
    l.pegar(icono, 0, -8.6)
    l.texto("Tu inventario", 9, 135.6, 5.8, SUAVE)
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (20, 50, 58))
    return l


def prueba():
    """El reloj en la cabecera; el tiempo lo escribe el servidor."""
    l = panel(aparato())
    l.caja(127, 6.4, 45, 16, 8, (6, 40, 46))
    l.disco(136, 14.4, 5, BLANCO)
    l.disco(136, 14.4, 3.9, (6, 40, 46))
    l.trazo([(136, 11.8), (136, 14.4), (138, 15.6)], 0.9, BLANCO)
    return l.lista()


def boton(l, x, y, w, h, colores, hundido=1.0):
    claro, color, canto = colores
    l.caja(x, y, w, h, 6, canto)
    l.caja(x, y, w, h - 3, 6, tono(claro, color, y, y + h * 0.5))
    l.caja(x + 1.2, y + 1, w - 2.4, h - 5.2, 5, tono(color, color, y, y + h))


def mandos():
    """Los cuatro botones, con la tira de arriba y las luces de las rondas en medio."""
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 35, 166, 17.4, 6, CARTA)
    for cual, (x, y) in BOTONES.items():
        boton(l, x, y, *BOTON, COLORES[cual])
        figura(l, cual, x + BOTON[0] / 2, y + 15, 7.4, COLORES[cual][2])
        figura(l, cual, x + BOTON[0] / 2, y + 14, 7.4, BLANCO)
    l.caja(81, 55, 14, 69, 6, CARTA)
    return l.lista()


def luces(ronda):
    """Una por ronda: superada, en curso o por llegar."""
    l = Lienzo(80, 54, 16, 71)
    for i in range(3):
        y = 69 + 20.5 * i
        if i == ronda:
            l.disco(88, y, 5.6, ORO + (70,))
        l.disco(88, y, 4, (88, 210, 130) if i < ronda else ORO if i == ronda else LINEA)
        if i < ronda:
            l.trazo([(86.2, y + 0.1), (87.6, y + 1.5), (90, y - 1.3)], 1, BLANCO)
        elif i > ronda:
            l.disco(88, y, 2.8, CARTA)
    return l.lista()


def muestra():
    """Donde se enseña la serie, y el botón para empezar a repetirla."""
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 35, 166, 67, 7, CARTA)
    l.caja(5, 108, 166, 16, 6, (150, 88, 20))
    l.caja(5, 108, 166, 14.6, 6, tono((255, 226, 140), ORO2, 106, 123))
    l.texto("Ya la tengo", 88, 118.2, 8, TINTA, "ms")
    return l.lista()


def ficha(cual, lado):
    """Un color de la serie."""
    l = Lienzo(0, 0, lado, lado)
    claro, color, canto = COLORES[cual]
    r, x = lado * 0.22, lado * 0.05
    l.caja(x, x, lado - 2 * x, lado - 2 * x, r, canto)
    l.caja(x, x, lado - 2 * x, lado - 2 * x - lado * 0.07, r, tono(claro, color, 0, lado * 0.6))
    figura(l, cual, lado / 2, lado * 0.47, lado * 0.22, BLANCO)
    return l.lista()


def hueco(lado):
    """El color que falta por pulsar."""
    l = Lienzo(0, 0, lado, lado)
    l.caja(1, 1, lado - 2, lado - 2, 3.4, LINEA)
    l.caja(1.8, 1.8, lado - 3.6, lado - 3.6, 2.8, FONDO)
    return l.lista()


def botin():
    l = panel(cofre())
    for f in range(5):
        for c in range(9):
            l.caja(8 + 18 * c - 0.6, 36 + 18 * f - 0.6, 17.2, 17.2, 3.4, LINEA)
            l.caja(8 + 18 * c, 36 + 18 * f, 16, 16, 3, FONDO)
    return l.lista()


def saco(n):
    """Cuántas pilas quedan por llevarse, en la cabecera."""
    l = Lienzo(118, 4, 54, 11)
    for i in range(5):
        x = 122.5 + 10.6 * i
        l.caja(x - 4.4, 5, 8.8, 8.8, 2.4, (6, 40, 46))
        l.caja(x - 3.4, 6, 6.8, 6.8, 1.8, ORO if i < n else CABECERA2)
    return l.lista()


def flechas():
    l = Lienzo(133, 16, 40, 14)
    for x, s in ((134, -1), (153.4, 1)):
        l.caja(x, 17.4, 17.8, 11.2, 5, (6, 40, 46))
        m = x + 8.9
        l.trazo([(m - 1.6 * s, 19.8), (m + 1.6 * s, 23), (m - 1.6 * s, 26.2)], 1.5, BLANCO)
    return l.lista()


def escritura(nombre, tam, y):
    """Una letra para escribir a esa altura. Devuelve su tamaño y lo que avanza cada carácter, en sextos de píxel como en el juego."""
    (RES / f"font/{nombre}.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / 6 for k in range(1, 6)}},
        {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, round(y - TITULO[1], 2)]},
    ]}, indent=1) + "\n")
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * 6), layout_engine=ImageFont.Layout.BASIC)
    return str(float(tam)), {c: round(f.getlength(c)) for c in LETRAS}


def main():
    for viejo in (RES / "textures/font").glob("pirateo_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def suelta(im, y, nombre):
        """Una letra que coloca el servidor donde haga falta, a esa altura."""
        for x in (0, im.width - 1):
            if im.getpixel((x, 0))[3] == 0:
                im.putpixel((x, 0), (0, 0, 0, 1))
        c = chr(next(letras))
        im.save(RES / f"textures/font/pirateo_{nombre}.png", optimize=True)
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/pirateo_{nombre}.png", "height": im.height // E, "ascent": 13 - y, "chars": [c]})
        return c

    trozos = {
        "prueba": piezas(prueba(), X0, Y0, letras, prov, "pirateo_prueba"),
        "botin": piezas(botin(), X0, Y0, letras, prov, "pirateo_botin"),
        "mandos": piezas(mandos(), 4, 34, letras, prov, "pirateo_mandos"),
        "muestra": piezas(muestra(), 4, 34, letras, prov, "pirateo_muestra"),
        "luces": [piezas(luces(n), 80, 54, letras, prov, f"pirateo_luces{n}") for n in range(3)],
        "sacos": [piezas(saco(n), 118, 4, letras, prov, f"pirateo_saco{n}") for n in range(6)],
        "flechas": piezas(flechas(), 133, 16, letras, prov, "pirateo_flechas"),
        "grandes": [suelta(ficha(c, 28), 59, f"grande_{c}") for c in COLORES],
        "chicas": [suelta(ficha(c, 15), 36, f"chica_{c}") for c in COLORES],
        "hueco": suelta(hueco(15), 36, "hueco"),
    }
    (RES / "font/pirateo.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("pirateo_nombre", 11, 13), ("pirateo_frase", 7, 24), ("pirateo_tiempo", 9, 17.6), ("pirateo_ronda", 8, 48.6)]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_pirateo.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_pirateo.py ver.png
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (ANCHO * E * 3, ALTO * E), (70, 90, 110, 255))

        def pon(im, n, x, y):
            todo.alpha_composite(im, (round((n * ANCHO + x - X0) * E), round((y - Y0) * E)))

        for n, im in enumerate((prueba(), prueba(), botin())):
            pon(im, n, X0, Y0)
        pon(muestra(), 0, 4, 34)
        for i, c in enumerate(("rojo", "azul", "amarillo", "verde")):
            pon(ficha(c, 28), 0, 88 - GRANDE * 2 + GRANDE * i + 1, 59)
        pon(mandos(), 1, 4, 34)
        pon(luces(1), 1, 80, 54)
        for i, c in enumerate(("rojo", "azul", None, None)):
            pon(ficha(c, 15) if c else hueco(15), 1, 88 - CHICO * 2 + CHICO * i + 2, 36)
        pon(saco(4), 2, 118, 4)
        pon(flechas(), 2, 133, 16)
        todo.save(sys.argv[1])
