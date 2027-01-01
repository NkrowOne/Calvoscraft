#!/usr/bin/env python3
"""Esculpe las mochilas: tres estilos y tres tamaños. La tela sale en gris y el juego le pone el color que haya elegido cada jugador.

  python3 generar_mochilas.py

Después hay que ejecutar generar_menu_mochila.py, que las retrata, y generar_bedrock.py: allí cada color es un objeto distinto.

Lo que se ve al llevarla mira al norte; los tirantes quedan al sur, contra la espalda. El suelo es la base de la mochila.
"""
import json
import math

import numpy as np
from PIL import Image

import generar_iconos_objeto
from modelador import RES, Modelo, azar, liso, mezcla, por
from retrato_ivy import Foto, giro

CUERO, CUERO2, CUERO3 = (142, 88, 48), (96, 57, 31), (190, 128, 76)
LATON, LATON2, LATON3 = (240, 196, 92), (168, 118, 40), (255, 236, 168)
ACERO, ACERO2 = (206, 212, 222), (128, 136, 150)
MANTA, MANTA2 = (226, 212, 180), (178, 62, 54)
ROBLE, ROBLE2 = (134, 94, 56), (90, 60, 34)
MIMBRE, MIMBRE2 = (206, 162, 98), (146, 104, 56)
NEGRO = (38, 42, 52)
#: Los de los tintes del juego, algo apagados para que parezcan tela. Van a mochilas.json, y de ahí a Mochila.java.
COLORES = {
    "oliva": (104, 118, 66), "verde": (62, 126, 74), "turquesa": (46, 140, 146), "azul": (52, 92, 158), "morado": (120, 72, 160), "rosa": (222, 132, 164),
    "rojo": (170, 52, 48), "naranja": (218, 122, 46), "amarillo": (226, 184, 70), "blanco": (222, 220, 212), "gris": (134, 140, 150), "negro": (52, 54, 64),
}
#: Lo que miden de alto los tres tamaños, sin lo que llevan atado: con ello se cuelgan de los hombros. Son los de Mochila.java.
ALTOS = {"explorador": (7.4, 9.4, 11), "montana": (8, 10, 12), "mercader": (7.2, 9, 10.6)}
#: La tela sin teñir. No llega al blanco para que el pespunte pueda ser más claro.
CRUDO = (206, 206, 206)


def tela(c, costura=True, tapa=False):
    """Lona: trama fina, más oscura hacia abajo y con pespunte cerca del canto."""
    def f(p):
        k = 1 + (azar(p.cara, p.i, p.j) - 0.5) * 0.07 + (0.025 if (p.i + p.j) % 2 else -0.025)
        k *= 1.06 - 0.2 * p.j / max(1, p.h - 1)
        if p.cara in ("east", "west"):
            k *= 0.94
        if p.borde and min(p.w, p.h) > 5:
            k *= 0.84
        elif costura and p.cara == "north" and min(p.w, p.h) > 9 and (p.i in (2, p.w - 3) or p.j == p.h - 3) and 2 <= p.i <= p.w - 3 and p.j <= p.h - 3:
            k *= 1.32 if (p.i + p.j) % 3 else 0.9
        return por(c, k)
    if c[0] == c[1] == c[2]:  # los grises de las piezas fijas no lo son del todo
        f.tinte = 0
    return f


def cuero(p):
    c = mezcla(CUERO, CUERO2, 0.55 * azar(p.cara, p.i // 2, p.j // 2) ** 2)
    if p.j == 0 and p.cara != "down":
        c = mezcla(c, CUERO3, 0.6)
    elif p.j == p.h - 1 or p.cara == "down":
        c = por(c, 0.76)
    return c


def metal(claro=LATON, oscuro=LATON2):
    return lambda p: oscuro if p.j == p.h - 1 or p.i == p.w - 1 else LATON3 if claro is LATON and p.i + p.j < 1 else claro


def madera(p):
    return por(mezcla(ROBLE, ROBLE2, 0.7 * azar(p.cara, round(p.lado * 2)) ** 2), 0.86 if p.borde else 0.96 + 0.08 * azar(p.cara, p.i, p.j))


def manta(eje_largo="x"):
    """Una manta enrollada, con sus rayas; en las puntas se ve la espiral."""
    def f(p):
        if p.cara in ("east", "west"):
            a, b = p.i - (p.w - 1) / 2, p.j - (p.h - 1) / 2
            return por(MANTA, 0.74 if int(max(abs(a), abs(b)) + 0.5) % 2 else 1)
        k = abs(p.x)
        c = MANTA2 if 2.9 < k < 3.6 or 4.1 < k < 4.5 else MANTA
        return por(c, (1.05 - 0.22 * p.j / max(1, p.h - 1)) * (0.97 + 0.06 * azar(p.i, p.j)))
    return f


def rollo(m, y, z, medio, r=1.6, pinta=None):
    """Un cilindro tumbado, hecho con tres cajas."""
    pinta = pinta or manta()
    m.caja(-medio, y - r, z - r * 0.62, medio, y + r, z + r * 0.62, pinta)
    m.caja(-medio, y - r * 0.62, z - r, medio, y + r * 0.62, z + r, pinta)


def hebilla(m, x, y, z, w=1.0):
    m.caja(x - w - 0.1, y - 0.75, z - 0.3, x + w + 0.1, y + 0.75, z, metal())
    m.caja(x - w + 0.5, y - 0.28, z - 0.36, x + w - 0.5, y + 0.28, z - 0.05, CUERO2)


def tirantes(m, alto, z, sep=2.6, pinta=cuero):
    """Rodean los hombros de quien la lleva."""
    for s in (-1, 1):
        a, b = sorted((s * sep - 0.75, s * sep + 0.75))
        m.caja(a, 1.2, z, b, alto - 0.5, z + 0.5, pinta)


def redonda(m, w, y0, y1, z0, z1, pinta, canto=0.6):
    """Una caja con los cantos rebajados."""
    m.caja(-w + canto, y0, z0, w - canto, y1, z1, pinta)
    m.caja(-w, y0 + canto, z0 + canto, w, y1 - canto, z1, pinta)


def farol(m, x, y, z):
    m.caja(x - 0.9, y - 2.6, z - 0.9, x + 0.9, y - 0.4, z + 0.9, (255, 206, 110), luz=14)
    for a in (-1, 0.7):
        for b in (-1, 0.7):
            m.caja(x + a, y - 2.6, z + b, x + a + 0.3, y - 0.4, z + b + 0.3, ACERO2)
    m.caja(x - 1.15, y - 3, z - 1.15, x + 1.15, y - 2.55, z + 1.15, NEGRO)
    m.caja(x - 1.15, y - 0.45, z - 1.15, x + 1.15, y, z + 1.15, NEGRO)
    m.caja(x - 0.5, y, z - 0.5, x + 0.5, y + 0.5, z + 0.5, NEGRO)
    m.caja(x - 0.2, y + 0.4, z - 0.2, x + 0.2, y + 1.6, z + 0.2, LATON2)


def explorador(talla, color):
    """Lona y cuero: solapa con correas y hebillas. Cada tamaño añade algo que se reconoce de lejos."""
    w, h, d = ((3.2, 7.4, 3.2), (3.9, 9.4, 4), (4.4, 11, 4.6))[talla]
    t, t2 = tela(color), tela(por(color, 0.84))
    m = Modelo(f"explorador_{talla}", (0, h / 2, 0), detalle=3)
    f = -d  # la cara de fuera
    redonda(m, w, 0.5, h - 0.6, f, 0, t2)
    m.caja(-w - 0.12, 0, f - 0.12, w + 0.12, 1.4, 0.1, cuero)
    # La solapa: cubre lo de arriba y cae por delante, más corta en las esquinas.
    cae = h * 0.46
    m.caja(-w - 0.25, h - 1.1, f - 0.35, w + 0.25, h - 0.1, 0.1, t)
    m.caja(-w + 0.4, h - 0.2, f + 0.4, w - 0.4, h + 0.35, -0.3, t)
    m.caja(-w - 0.25, h - cae + 0.7, f - 0.5, w + 0.25, h - 0.6, f + 0.1, t)
    m.caja(-w + 0.65, h - cae, f - 0.5, w - 0.65, h - cae + 0.7, f + 0.1, t)
    m.caja(-w + 0.6, h - cae - 0.35, f - 0.58, w - 0.6, h - cae + 0.15, f - 0.1, cuero)
    # El bolsillo de delante.
    if talla:
        pw = w - 1.1
        m.caja(-pw, 1.1, f - 1.15, pw, h - cae - 0.7, f, t2)
        m.caja(-pw - 0.15, h - cae - 1.6, f - 1.35, pw + 0.15, h - cae - 0.5, f, t)
    # Las correas.
    xs = (0,) if talla == 0 else (-w * 0.52, w * 0.52)
    for x in xs:
        z = f - (1.35 if talla else 0.5)
        m.caja(x - 0.6, h - cae - 0.7, f - 0.72, x + 0.6, h + 0.05, f, cuero)
        m.caja(x - 0.6, h - 0.05, f - 0.72, x + 0.6, h + 0.52, -0.2, cuero)
        m.caja(x - 0.6, 1.6, z - 0.22, x + 0.6, h - cae - 0.1, f, cuero)
        hebilla(m, x, h - cae - 0.9, z - 0.22, 0.75)
    # Bolsillos a los lados.
    if talla:
        alto = 4.4 if talla == 1 else 5.4
        for s in (-1, 1):
            a, b = sorted((s * w, s * (w + 1.5)))
            m.caja(a, 0.9, -d + 0.8, b, 0.9 + alto, -0.7, t2)
            a, b = sorted((s * w, s * (w + 1.7)))
            m.caja(a, alto - 0.2, -d + 0.6, b, 0.9 + alto + 0.25, -0.5, cuero)
            a, b = sorted((s * (w + 1.45), s * (w + 1.85)))
            m.caja(a, alto - 0.6, -d / 2 - 0.35, b, alto + 0.4, -d / 2 + 0.35, metal())
    # Lo que la distingue: manta arriba y, la grande, además un farol y una cuerda.
    if talla:
        r = 1.45 if talla == 1 else 1.75
        y = h + 0.45 + r
        rollo(m, y, -d / 2 - 0.1, w + 1.2, r)
        for x in xs:
            m.caja(x - 0.6, h + 0.2, -d / 2 - 0.1 - r - 0.2, x + 0.6, y + r + 0.2, -d / 2 - 0.1 + r + 0.2, cuero)
    if talla == 2:
        farol(m, -w - 1.5, 5.2 - 0.2, -d - 0.9)
        m.caja(-w - 1.7, 6.2, -d - 1.1, -w - 0.9, 6.8, -d + 0.9, CUERO2)
        cuerda = lambda p: (196, 164, 108) if (p.i + p.j) % 3 else (146, 114, 66)
        cx = w + 1.75
        for y0, y1, z0, z1 in ((5, 5.8, -3.9, -1.1), (1.6, 2.4, -3.9, -1.1), (2.2, 5.2, -4.5, -3.7), (2.2, 5.2, -1.3, -0.5)):
            m.caja(cx - 0.05, y0, z0, cx + 1, y1, z1, cuerda)
    m.caja(-1.1, h + 0.1, -0.5, 1.1, h + 0.9, -0.1, cuero)
    tirantes(m, h, 0)
    return m


def montana(talla, color):
    """Moderna: dos tonos, cremalleras, cordón elástico, esterilla y botella."""
    w, h, d = ((3.3, 8, 3.2), (3.9, 10, 4), (4.3, 12, 4.6))[talla]
    gris, vivo = (62, 68, 82), (244, 150, 52)
    t, g = tela(color, False), tela(gris, False)
    m = Modelo(f"montana_{talla}", (0, h / 2, 0), detalle=3)
    f = -d
    redonda(m, w, 0.4, h - 1.6, f, 0, t, 0.8)
    m.caja(-w - 0.05, 0, f + 0.3, w + 0.05, 2, 0.05, g)
    redonda(m, w + 0.25, h - 2.6, h, f - 0.4, 0.1, g, 0.7)
    m.caja(-w + 0.8, h - 0.3, f + 0.5, w - 0.8, h + 0.4, -0.5, g)
    cremallera = lambda p: ACERO if p.i % 2 else ACERO2
    m.caja(-w + 0.4, h - 2, f - 0.55, w - 0.4, h - 1.6, f, cremallera)
    m.caja(w * 0.5, h - 3, f - 0.75, w * 0.5 + 0.5, h - 1.7, f - 0.4, vivo)
    # El bolsillo, con el cordón elástico en aspa.
    pw, ph = w - 0.8, h * 0.5
    redonda(m, pw, 1, ph, f - 1.2, f, t, 0.5)
    m.caja(-pw + 0.3, ph - 1.3, f - 1.3, pw - 0.3, ph - 0.95, f, cremallera)
    lado = math.hypot(pw * 1.7, ph - 2.8)
    a = math.degrees(math.atan2(ph - 2.8, pw * 1.7))
    for s in (-1, 1):
        m.caja(-lado / 2, (ph) / 2 - 0.35, f - 1.42 - 0.03 * s, lado / 2, ph / 2 + 0.05, f - 1.15, vivo, (0, 0, s * a))
    # Cintas de compresión y botella.
    for y in (h * 0.36, h * 0.6)[: 1 + (talla > 0)]:
        for s in (-1, 1):
            a_, b_ = sorted((s * (w - 0.1), s * (w + 0.18)))
            m.caja(a_, y, f + 0.6, b_, y + 0.6, -0.3, NEGRO)
    if talla:
        for s in (-1, 1):
            a_, b_ = sorted((s * w, s * (w + 1.5)))
            m.caja(a_, 0.4, f + 1, b_, 3.4, -0.8, g)
        x = w + 0.85
        m.caja(x - 0.75, 1, -2.9, x + 0.75, 6, -1.4, (92, 176, 222))
        m.caja(x - 0.5, 6, -2.65, x + 0.5, 7, -1.65, ACERO)
    if talla == 2:
        azul = lambda p: por((232, 116, 60), (0.8 if p.cara in ("east", "west") and int(max(abs(p.i - (p.w - 1) / 2), abs(p.j - (p.h - 1) / 2)) + .5) % 2 else 1) * (1.05 - 0.25 * p.j / max(1, p.h - 1)))
        rollo(m, -1.75, -d / 2, w + 0.8, 1.7, azul)
        for x in (-2.4, 2.4):
            m.caja(x - 0.4, -3.65, -d / 2 - 1.9, x + 0.4, 0.4, -d / 2 + 1.9, NEGRO)
        # Un piolet, sujeto al lado izquierdo.
        m.caja(-w - 0.75, 1.4, f - 0.5, -w - 0.15, 10.6, f + 0.1, (222, 164, 84))
        m.caja(-w - 0.85, 10.2, f - 2.6, -w - 0.05, 11, f + 2, ACERO)
        m.caja(-w - 0.85, 9.5, f - 3, -w - 0.05, 10.4, f - 2.3, ACERO2)
    tirantes(m, h, 0, pinta=liso(gris))
    return m


def mercader(talla, color):
    """Armazón de madera con un cesto de mimbre y una lona atada por encima."""
    w, h, d = ((3.2, 7.2, 3.2), (3.8, 9, 4), (4.3, 10.6, 4.8))[talla]
    m = Modelo(f"mercader_{talla}", (0, h / 2, 0), detalle=3)
    f = -d

    def mimbre(p):
        u = p.i // 3 + p.j // 2
        c = mezcla(MIMBRE, MIMBRE2, 0.15 if u % 2 else 0.62)
        return por(c, (0.8 if p.j % 2 else 1.04) * (0.96 + 0.08 * azar(p.cara, p.i, p.j)))

    t = tela(color, False)
    m.caja(-w + 0.3, 0.6, f + 0.3, w - 0.3, h - 1, -0.5, mimbre)
    m.caja(-w, 0.4, f, w, 1.4, -0.4, liso(MIMBRE2, 0.12))
    m.caja(-w, h * 0.5, f, w, h * 0.5 + 0.8, -0.4, liso(MIMBRE2, 0.12))
    # La lona, abombada y con el borde caído.
    m.caja(-w - 0.2, h - 1.9, f - 0.25, w + 0.2, h - 0.3, -0.3, t)
    m.caja(-w + 0.5, h - 0.4, f + 0.5, w - 0.5, h + 0.7, -0.8, t)
    n = 4
    for i in range(n):
        x0 = -w - 0.2 + i * (2 * w + 0.4) / n
        m.caja(x0 + 0.15, h - 2.7, f - 0.25, x0 + (2 * w + 0.4) / n - 0.15, h - 1.8, f + 0.2, t)
    for x in (-w * 0.5, w * 0.5):
        m.caja(x - 0.3, h - 2.3, f - 0.45, x + 0.3, h + 0.9, -0.2, (206, 176, 120))
    # El armazón asoma por arriba.
    for s in (-1, 1):
        a, b = sorted((s * w - s * 0.4, s * (w + 0.6)))
        m.caja(a, -0.6, -0.6, b, h + 2.6, 0.3, madera)
    for y in (h + 1.4, 0.1):
        m.caja(-w, y, -0.5, w, y + 0.8, 0.2, madera)
    if talla:
        for s, x, c in ((1, w + 0.9, (190, 96, 60)), (-1, -w - 0.9, (112, 152, 128))):
            m.caja(x - 0.9, 1.6, -3, x + 0.9, 4, -1.2, c)
            m.caja(x - 0.5, 4, -2.6, x + 0.5, 4.8, -1.6, por(c, 0.8))
            m.caja(x - 0.7, 4.8, -2.8, x + 0.7, 5.2, -1.4, por(c, 1.1))
    if talla == 2:
        farol(m, -w - 1.9, h + 0.2, -1.4)
        for x, alto, z in ((1.2, 4.4, -1.6), (2.4, 3.6, -1.9)):  # mapas enrollados
            m.caja(x - 0.55, h, z - 0.55, x + 0.55, h + alto, z + 0.55, (238, 222, 182))
            m.caja(x - 0.6, h + alto - 1.8, z - 0.6, x + 0.6, h + alto - 1.3, z + 0.6, MANTA2)
    tirantes(m, h, 0.2)
    return m


ESTILOS = {"explorador": explorador, "montana": montana, "mercader": mercader}


def cabe(modelo, vuelta, lado):
    """La escala y el sitio con los que, girado así, ocupa ese lado y queda centrado, y lo que mide entonces de alto."""
    m = giro("x", math.radians(vuelta[0])) @ giro("y", math.radians(vuelta[1]))
    p = np.array([(x, y, z) for e in modelo["elements"] for x in (e["from"][0], e["to"][0]) for y in (e["from"][1], e["to"][1]) for z in (e["from"][2], e["to"][2])]) - 8
    p = p @ m.T
    menor, mayor = p.min(0), p.max(0)
    e = lado / max(mayor[:2] - menor[:2])
    return round(e, 3), [round(float(v), 2) for v in -(menor[:2] + mayor[:2]) / 2 * e] + [0], float(mayor[1] - menor[1]) * e


def posturas(nombre, talla):
    """Cómo se ve en el inventario, en la mano y en el suelo. La vista es la misma, en grande, para elegirla."""
    ruta = RES / f"models/item/mochila/{nombre}.json"
    modelo = json.loads(ruta.read_text())
    vuelta = [16, 206, 0]
    e, sitio, _ = cabe(modelo, vuelta, 16)
    modelo["gui_light"] = "front"
    modelo["display"] = {
        "gui": {"rotation": vuelta, "translation": sitio, "scale": [e] * 3},
        "ground": {"translation": [0, 2, 0], "scale": [0.5] * 3},
        "fixed": {"translation": [0, 0, 0], "scale": [1] * 3},
        "firstperson_righthand": {"rotation": [0, 25, 0], "translation": [0, 2, 0], "scale": [0.55] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1, 1], "scale": [0.55] * 3},
    }
    ruta.write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
    e, sitio, alto = cabe(modelo, vuelta, (40, 46, 50)[talla])
    sitio[1] = round(sitio[1] + alto / 2 - 35, 2)  # apoyada en la peana de generar_menu_mochila.py
    vista = {"parent": f"calvoscraft:item/mochila/{nombre}", "gui_light": "front", "display": {"gui": {"rotation": vuelta, "translation": sitio, "scale": [e] * 3}}}
    (RES / f"models/item/mochila/{nombre}_vista.json").write_text(json.dumps(vista, separators=(",", ":")) + "\n")
    for cual, grande in ((nombre, False), (f"{nombre}_vista", True)):
        objeto = {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/mochila/{cual}", "tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": [0.41, 0.46, 0.26]}]}}
        if grande:
            objeto["oversized_in_gui"] = True
        (RES / f"items/mochila/{cual}.json").write_text(json.dumps(objeto, separators=(",", ":")) + "\n")


def tenida(nombre, color):
    """El dibujo de una mochila con la tela de ese color."""
    modelo = json.loads((RES / f"models/item/mochila/{nombre}.json").read_text())
    a = np.asarray(Image.open(RES / f"textures/item/mochila/{nombre}.png").convert("RGBA")).astype(float)
    k = a.shape[0] / 16
    for e in modelo["elements"]:
        for c in e["faces"].values():
            if "tintindex" in c:
                u0, v0, u1, v1 = (round(v * k) for v in c["uv"])
                a[v0:v1, u0:u1, :3] *= np.array(color) / 255
    return Image.fromarray(a.round().astype("uint8"), "RGBA")


def retrato(nombre, lado, alto, color=(255, 255, 255), vuelta=32, cabeceo=-18):
    f = Foto(lado, alto, -99, math.radians(vuelta), math.radians(cabeceo))
    modelo = json.loads((RES / f"models/item/mochila/{nombre}.json").read_text())
    im = np.asarray(tenida(nombre, color)).astype(float)
    for e in modelo["elements"]:
        matriz, centro = np.eye(3), np.zeros(3)
        if "rotation" in e:
            g = {"x": 0, "y": 0, "z": 0} | e["rotation"]
            centro = np.array(g["origin"])
            matriz = giro("z", math.radians(g["z"])) @ giro("y", math.radians(g["y"])) @ giro("x", math.radians(g["x"]))
        for cara, c in e["faces"].items():
            f.cara(cara, e["from"], e["to"], im, [q / 16 for q in c["uv"]], matriz, centro, np.array([-8.0, 0, -8]))
    return f.revelar()


def main():
    for carpeta in ("models/item", "items", "textures/item"):
        for viejo in (RES / carpeta / "mochila").glob("*"):
            viejo.unlink()
    for f in ESTILOS.values():
        for talla in range(3):
            m = f(talla, CRUDO)
            print(m.nombre, *m.escribir("mochila"))
            posturas(m.nombre, talla)
    (RES.parent.parent / "calvoscraft/mochilas.json").write_text(json.dumps({c: "#%02X%02X%02X" % rgb for c, rgb in COLORES.items()}, indent=1) + "\n")
    generar_iconos_objeto.main()


if __name__ == "__main__":
    main()
