#!/usr/bin/env python3
"""Dibuja el aparato pirata (las tres pruebas para abrir una base: secuencia, pulso y reflejos) y el botín de sus cofres. Mismo sistema que generar_menu_ivy.py; los coloca Pirateo.java.

    python3 generar_menu_pirateo.py [ver.png]
"""
import json
import math
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from generar_iconos_titulo import CREMA, MADERA, MADERA2, ORO as DORADO, Mini
from generar_menu_ivy import ALTO, ANCHO, BLANCO, E, ESPACIOS, LETRAS, ORO, ORO2, RAIZ, RES, SS, TINTA, TITULO, X0, Y0, Lienzo, piezas, tono
from retrato_ivy import Foto

NOCHE, FONDO, CARTA, CARTA2, LINEA = (8, 27, 33), (12, 38, 45), (16, 50, 58), (24, 68, 77), (48, 116, 124)
CABECERA, CABECERA2, SUAVE = (28, 134, 136), (14, 82, 90), (158, 204, 206)
#: El acero de las teclas: el canto de arriba, el cuerpo y la sombra.
ACERO, ACERO2, ACERO3 = (128, 138, 150), (66, 74, 86), (40, 46, 56)
#: Los cuatro botones, en el orden de Pirateo.Color: el claro, el suyo y el del canto. Cada uno lleva además su figura, para quien no distingue los colores.
COLORES = {
    "rojo": ((255, 134, 118), (196, 46, 44), (92, 16, 24)),
    "verde": ((150, 236, 140), (44, 146, 70), (12, 68, 36)),
    "azul": ((130, 186, 255), (38, 92, 200), (14, 36, 104)),
    "amarillo": ((255, 230, 136), (214, 152, 28), (122, 72, 8)),
}
#: Dónde va cada botón y cuánto mide.
BOTONES = {"rojo": (5, 55), "verde": (98, 55), "azul": (5, 136.6), "amarillo": (98, 136.6)}
BOTON = (73, 76)
#: Lo que mide la figura de un botón de los reflejos.
FIGURA = 40
#: Cada cuánto va un color al repetir la secuencia, y lo que mide cuando se enseña.
CHICO, ENORME = 19, 62
#: Cuántas veces hay que acertar en los reflejos.
ACIERTOS = 8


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
    """El maletín de esculpir_pirata.py, con la pantalla hacia quien juega."""
    f = Foto(round(38 * E * SS), 27, -99, math.radians(24), -math.radians(20))
    f.modelo("base/aparato", np.array([-8.0, 0, -8]))
    return f.revelar()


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


def panel(icono, inventario=False):
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (4, 14, 18))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, tono(FONDO, NOCHE, 30, 130))
    l.caja(-2.2, -2.2, 180.4, 33.4, 7.4, tono(CABECERA, CABECERA2, -2, 31))
    l.caja(-2.2, 24, 180.4, 7.2, 0, tono((18, 95, 102), CABECERA2, 24, 31))
    l.pegar(icono, 0, -8.6)
    if not inventario:
        return l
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
    """Una tecla del maletín: marco de acero y, dentro, su color encendido desde el centro."""
    claro, color, canto = colores
    l.caja(x, y, w, h, 6, (5, 12, 16))
    l.caja(x, y, w, h - 2.4, 6, tono(ACERO, ACERO2, y, y + h))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 4, 5.2, tono(ACERO2, ACERO3, y, y + h))
    m = min(3.4, w * 0.07)
    l.caja(x + m, y + m, w - 2 * m, h - 2.4 - 2 * m, 3, (8, 14, 18))
    l.caja(x + m + 0.7, y + m + 0.7, w - 2 * m - 1.4, h - 3.8 - 2 * m, 2.4, claro)
    l.caja(x + m + 0.7, y + m + 1.5, w - 2 * m - 1.4, h - 4.6 - 2 * m, 2.4, tono(color, canto, y + h * 0.2, y + h))


def mandos():
    """Los cuatro botones, con la tira de arriba y las luces de las rondas en medio."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 35, 166, 17.4, 6, CARTA)
    for cual, (x, y) in BOTONES.items():
        boton(l, x, y, *BOTON, COLORES[cual])
        figura(l, cual, x + BOTON[0] / 2, y + 38, 15, COLORES[cual][2])
        figura(l, cual, x + BOTON[0] / 2, y + 36, 15, BLANCO)
    l.caja(81, 55, 14, 157.6, 6, CARTA)
    return l.lista()


def luces(ronda):
    """Una por ronda: superada, en curso o por llegar."""
    l = Lienzo(80, 54, 16, 160)
    for i in range(3):
        y = 81.6 + 52.2 * i
        if i == ronda:
            l.disco(88, y, 6.4, ORO + (70,))
        l.disco(88, y, 4.6, (88, 210, 130) if i < ronda else ORO if i == ronda else LINEA)
        if i < ronda:
            l.trazo([(85.9, y + 0.1), (87.5, y + 1.7), (90.3, y - 1.5)], 1.1, BLANCO)
        elif i > ronda:
            l.disco(88, y, 3.2, CARTA)
    return l.lista()


def explica(tipo):
    """Lo que hay que hacer, que lo escribe el servidor, con su dibujo, y el botón para empezar."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 35, 166, 158, 7, CARTA)
    l.caja(12, 116, 152, 66, 6, FONDO)
    if tipo == "secuencia":
        for i, c in enumerate(COLORES):
            boton(l, 20 + 35 * i, 133, 31, 32, COLORES[c])
            figura(l, c, 35.5 + 35 * i, 147.4, 6.4, BLANCO)
    elif tipo == "pulso":
        for i in range(7):
            x = 22 + 19 * i
            l.caja(x, 141, 17, 17, 4.4, COLORES["verde"][0] if i == 4 else CARTA2)
            if i == 4:
                l.caja(x + 1.4, 142.4, 14.2, 14.2, 3.4, COLORES["verde"][2])
        for r_, a_ in ((8, 60), (7, 110)):
            l.disco(68.5, 149.5, r_, (255, 214, 90, a_))
        l.disco(68.5, 149.5, 5.6, (255, 238, 170))
        for y, d in ((133, 1), (166, -1)):
            l.forma([(102.5, y), (110.5, y), (106.5, y + 4.4 * d)], COLORES["verde"][0])
    else:
        for i, (c, f) in enumerate(zip(COLORES, ("azul", "rojo", "amarillo", "verde"))):
            boton(l, 20 + 35 * i, 133, 31, 32, COLORES[c])
            figura(l, f, 35.5 + 35 * i, 147.4, 6.4, BLANCO)
        # La que se pide
        l.caja(88, 131, 35, 37.4, 7.6, ORO)
        l.caja(89.4, 132.4, 32.2, 34.6, 6.4, FONDO)
        boton(l, 90, 133, 31, 32, COLORES["azul"])
        figura(l, "amarillo", 105.5, 147.4, 6.4, BLANCO)
    l.caja(5, 198, 166, 16, 6, (150, 88, 20))
    l.caja(5, 198, 166, 14.6, 6, tono((255, 226, 140), ORO2, 196, 213))
    l.texto("Empezar", 88, 208.2, 8, TINTA, "ms")
    return l.lista()


def muestra():
    """Donde aparece cada color de la secuencia, de uno en uno."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 35, 166, 177.6, 7, CARTA)
    l.caja(48, 84, 80, 80, 14, FONDO)
    return l.lista()


def pulso():
    """El carril de la luz, de nueve casillas, y el botón de parar. La luz es un objeto y va en las casillas del cofre."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 35, 166, 96.6, 7, CARTA)
    l.caja(5.6, 87.6, 164.8, 20.8, 6, FONDO)
    for c in range(9):
        l.caja(8.6 + 18 * c, 90.6, 14.8, 14.8, 4, CARTA2)
    boton(l, 5, 136.6, 166, 76, COLORES["rojo"])
    l.texto("Parar", 88, 181, 20, BLANCO, "ms")
    return l.lista()


def zona():
    """La casilla en la que hay que parar la luz."""
    l = Lienzo(0, 0, 18, 26)
    l.caja(0.4, 4.4, 17.2, 17.2, 5, COLORES["verde"][0])
    l.caja(1.8, 5.8, 14.4, 14.4, 4, COLORES["verde"][2])
    for y, d in ((0.4, 1), (25.6, -1)):
        l.forma([(5.4, y), (12.6, y), (9, y + 3.6 * d)], COLORES["verde"][0])
    return l.lista()


def rondas(ronda):
    """Las luces de las rondas, en fila."""
    l = Lienzo(50, 46, 76, 24)
    for i in range(3):
        x = 66 + 22 * i
        if i == ronda:
            l.disco(x, 58, 8.6, ORO + (70,))
        l.disco(x, 58, 6.2, (88, 210, 130) if i < ronda else ORO if i == ronda else LINEA)
        if i < ronda:
            l.trazo([(x - 2.8, 58.2), (x - 0.6, 60.4), (x + 3.2, 55.8)], 1.4, BLANCO)
        elif i > ronda:
            l.disco(x, 58, 4.6, CARTA)
    return l.lista()


def luz():
    """La luz del pulso, como objeto."""
    l = Lienzo(0, 0, 16, 16)
    for r, a in ((8, 40), (7.2, 70), (6.4, 110)):
        l.disco(8, 8, r, (255, 214, 90, a))
    l.disco(8, 8, 5.4, (255, 206, 72))
    l.disco(8, 7.6, 4.2, (255, 238, 170))
    l.disco(7, 6.4, 1.7, BLANCO)
    return l.lista()


def reflejos():
    """El fondo de los reflejos: lo que se pide arriba y los botones, que cambian, debajo."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 35, 166, 17.4, 6, CARTA)
    l.caja(81, 55, 14, 157.6, 6, CARTA)
    return l.lista()


def cuenta(n):
    """Los aciertos que van, de abajo arriba."""
    l = Lienzo(80, 54, 16, 160)
    for i in range(ACIERTOS):
        l.caja(83.6, 195 - 19.1 * i, 8.8, 14, 2.6, (88, 210, 130) if i < n else FONDO)
    return l.lista()


def tecla(cual, x, y):
    """Un botón de los reflejos, sin su figura."""
    l = Lienzo(x, int(y), 74, 78)
    boton(l, x, y, *BOTON, COLORES[cual])
    return l.lista()


def dibujada(cual):
    """La figura de un botón de los reflejos: va en gris oscuro por debajo, para que se vea sobre cualquier color."""
    l = Lienzo(0, 0, FIGURA, FIGURA)
    figura(l, cual, 20, 22, 15, (30, 30, 40, 120))
    figura(l, cual, 20, 20, 15, BLANCO)
    return l.lista()


def ficha(cual, lado):
    """Un color de la serie."""
    l = Lienzo(0, 0, lado, lado)
    if lado == ENORME:
        boton(l, 2, 2, lado - 4, lado - 3, COLORES[cual])
        figura(l, cual, lado / 2, lado * 0.5, lado * 0.2, BLANCO)
        return l.lista()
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
    l = panel(cofre(), True)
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
        l.caja(x, 17.4, 17.8, 11.2, 5.6, (6, 40, 46))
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


def formas(lado=192):
    """Las cuatro figuras de la ventana del modpack (cliente/PirateoPropio.java), en blanco y con relieve: el color se lo da ella."""
    g = lado * 4
    c, r = g / 2, g * 0.40
    for nombre in COLORES:
        m = Image.new("L", (g, g))
        d = ImageDraw.Draw(m)
        if nombre == "rojo":
            d.polygon([(c, c - r * 1.08), (c + r * 1.08, c), (c, c + r * 1.08), (c - r * 1.08, c)], 255)
        elif nombre == "verde":
            d.polygon([(c, c - r), (c + r * 1.12, c + r * 0.88), (c - r * 1.12, c + r * 0.88)], 255)
        elif nombre == "azul":
            d.ellipse([c - r, c - r, c + r, c + r], 255)
        else:
            d.rectangle([c - r * 0.9, c - r * 0.9, c + r * 0.9, c + r * 0.9], 255)
        # Las esquinas, redondeadas: se difumina y se vuelve a cortar por la mitad.
        m = m.filter(ImageFilter.GaussianBlur(g * 0.022)).point(lambda v: 255 if v > 127 else 0)
        dentro = np.asarray(m.filter(ImageFilter.GaussianBlur(g * 0.030)), float) / 255
        alto = np.linspace(0, 1, g)[:, None]
        # El canto: claro por arriba y oscuro por abajo.
        canto = np.clip((1 - dentro) * 2, 0, 1)
        luz = np.clip(0.97 - 0.20 * alto + canto * (0.16 - 0.52 * alto), 0, 1)
        im = Image.merge("LA", (Image.fromarray((luz * 255).astype("uint8")), m)).convert("RGBA").resize((lado, lado), Image.LANCZOS)
        ruta = RES / f"textures/gui/escena/forma_{nombre}.png"
        im.save(ruta, optimize=True)
        ruta.with_suffix(".png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def main():
    formas()
    for viejo in (RES / "textures/font").glob("pirateo_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE500))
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
        "explica": {t: piezas(explica(t), 4, 34, letras, prov, f"pirateo_explica_{t}") for t in ("secuencia", "pulso", "reflejos")},
        "pulso": piezas(pulso(), 4, 34, letras, prov, "pirateo_pulso"),
        "reflejos": piezas(reflejos(), 4, 34, letras, prov, "pirateo_reflejos"),
        "rondas": [piezas(rondas(n), 50, 46, letras, prov, f"pirateo_rondas{n}") for n in range(3)],
        "cuenta": [piezas(cuenta(n), 80, 54, letras, prov, f"pirateo_cuenta{n}") for n in range(ACIERTOS)],
        "zona": suelta(zona(), 85, "zona"),
        "enormes": [suelta(ficha(c, ENORME), 93, f"enorme_{c}") for c in COLORES],
        "teclas": [[piezas(tecla(c, x, y), x, int(y), letras, prov, f"pirateo_tecla{n}_{c}") for c in COLORES] for n, (x, y) in enumerate(BOTONES.values())],
        "figuras": [[suelta(dibujada(c), y, f"figura{f}_{c}") for c in COLORES] for f, y in enumerate((71, 153))],
        "luces": [piezas(luces(n), 80, 54, letras, prov, f"pirateo_luces{n}") for n in range(3)],
        "sacos": [piezas(saco(n), 118, 4, letras, prov, f"pirateo_saco{n}") for n in range(6)],
        "flechas": piezas(flechas(), 133, 16, letras, prov, "pirateo_flechas"),
        "chicas": [suelta(ficha(c, 15), 36, f"chica_{c}") for c in COLORES],
        "hueco": suelta(hueco(15), 36, "hueco"),
    }
    luz().save(RES / "textures/item/pirata_luz.png", optimize=True)
    (RES / "models/item/pirata_luz.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "calvoscraft:item/pirata_luz"}}) + "\n")
    (RES / "items/pirata_luz.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "calvoscraft:item/pirata_luz"}}) + "\n")
    (RES / "font/pirateo.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("pirateo_nombre", 11, 13), ("pirateo_frase", 7, 24), ("pirateo_tiempo", 9, 17.6), ("pirateo_ronda", 11, 58), ("pirateo_linea0", 7.4, 77), ("pirateo_linea1", 7.4, 88.5), ("pirateo_linea2", 7.4, 100), ("pirateo_pide", 9, 47)]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_pirateo.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_pirateo.py ver.png
    if len(sys.argv) > 1:
        paneles = (prueba(), prueba(), prueba(), prueba(), prueba(), botin())
        todo = Image.new("RGBA", (ANCHO * E * len(paneles), ALTO * E), (70, 90, 110, 255))

        def pon(im, n, x, y):
            todo.alpha_composite(im, (round((n * ANCHO + x - X0) * E), round((y - Y0) * E)))

        for n, im in enumerate(paneles):
            pon(im, n, X0, Y0)
        pon(explica("pulso"), 0, 4, 34)
        pon(muestra(), 1, 4, 34)
        pon(ficha("azul", ENORME), 1, 57, 93)
        pon(mandos(), 2, 4, 34)
        pon(luces(1), 2, 80, 54)
        for i, c in enumerate(("rojo", "azul", None, None)):
            pon(ficha(c, 15) if c else hueco(15), 2, 88 - CHICO * 2 + CHICO * i + 2, 36)
        pon(pulso(), 3, 4, 34)
        pon(rondas(1), 3, 50, 46)
        pon(zona(), 3, 7 + 18 * 5, 85)
        pon(luz(), 3, 8 + 18 * 2, 90)
        pon(reflejos(), 4, 4, 34)
        pon(cuenta(3), 4, 80, 54)
        for c, f, (x, y) in zip(COLORES, ("azul", "rojo", "amarillo", "verde"), BOTONES.values()):
            pon(tecla(c, x, y), 4, x, int(y))
            pon(dibujada(f), 4, x + 16, 71 if y < 100 else 153)
        pon(saco(4), 5, 118, 4)
        pon(flechas(), 5, 133, 16)
        todo.save(sys.argv[1])
