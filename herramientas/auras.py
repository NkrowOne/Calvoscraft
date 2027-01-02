#!/usr/bin/env python3
"""Los dibujos de las auras: un icono propio de 16×16 para cada una y la foto de quien la lleva, con la forma que tiene en el juego (juego/Auras.java).

Los iconos van a textures/gui/aura/, para las ventanas del modpack, y a los botones de Bedrock. Las fotos las usa generar_menu_coleccion.py.
    python3 auras.py [muestra.png]
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources"
BORDE = (14, 20, 40, 255)


def lienzo():
    im = Image.new("RGBA", (16, 16))
    return im, ImageDraw.Draw(im)


def contorno(im):
    a = np.pad(np.array(im)[..., 3] > 0, 1)
    junto = (a[:-2, 1:-1] | a[2:, 1:-1] | a[1:-1, :-2] | a[1:-1, 2:]) & ~a[1:-1, 1:-1]
    p = np.array(im)
    p[junto] = BORDE
    return Image.fromarray(p)


def letras(filas, colores):
    """De un dibujo escrito con letras, una por punto."""
    im = Image.new("RGBA", (16, 16))
    for y, fila in enumerate(filas):
        for x, c in enumerate(fila):
            if c in colores:
                im.putpixel((x, y), colores[c] + (255,))
    return im


def destello(d, x, y, r, claro, color):
    """Una estrella de cuatro puntas."""
    for n in range(-r, r + 1):
        c = claro if abs(n) < r - 1 or r < 2 else color
        d.point((x + n, y), c)
        d.point((x, y + n), c)
    if r > 2:
        for a, b in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            d.point((x + a, y + b), color)
    d.point((x, y), (255, 255, 255))


def musica():
    im, d = lienzo()
    c, s, h = (255, 120, 170), (110, 220, 130), (96, 190, 255)
    d.rectangle((5, 2, 13, 4), fill=h)
    d.line((5, 2, 13, 2), fill=(190, 232, 255))
    d.line((5, 5, 5, 11), fill=c)
    d.line((13, 5, 13, 9), fill=s)
    d.ellipse((2, 10, 5, 13), fill=c)
    d.ellipse((10, 8, 13, 11), fill=s)
    d.point((3, 11), (255, 210, 226))
    d.point((11, 9), (214, 255, 216))
    return contorno(im)


def petalos():
    im, d = lienzo()
    for i in range(5):
        a = -math.pi / 2 + i * math.tau / 5
        x, y = 7.5 + 4 * math.cos(a), 7.7 + 4 * math.sin(a)
        d.ellipse((x - 2.4, y - 2.4, x + 2.4, y + 2.4), fill=(255, 168, 210))
        d.point((round(7.5 + 5 * math.cos(a)), round(7.7 + 5 * math.sin(a))), (255, 226, 240))
    d.ellipse((6, 6, 9, 9), fill=(255, 224, 120))
    d.point((7, 7), (232, 110, 156))
    return contorno(im)


def amor():
    im, d = lienzo()
    c = (240, 62, 84)
    d.ellipse((1, 4, 7, 10), fill=c)
    d.ellipse((6, 4, 12, 10), fill=c)
    d.polygon(((1, 8), (12, 8), (7, 14), (6, 14)), fill=c)
    d.line((3, 6, 4, 5), fill=(255, 196, 206))
    d.line((8, 12, 11, 9), fill=(184, 32, 62))
    im = contorno(im)
    chico = contorno(letras(["", "..........aa.aa", "..........aaaaa", "..........aaaaa", "...........aaa", "............a"], {"a": (255, 138, 164)}))
    im.alpha_composite(chico)
    return im


def fuego():
    im, d = lienzo()
    d.polygon(((8, 1), (12, 7), (13, 10), (10, 14), (5, 14), (2, 10), (3, 7), (5, 5), (6, 8)), fill=(236, 88, 30))
    d.polygon(((8, 6), (10, 9), (10, 12), (8, 14), (7, 14), (5, 12), (5, 10), (7, 10)), fill=(255, 184, 52))
    d.rectangle((7, 11, 8, 13), fill=(255, 246, 190))
    return contorno(im)


def brillo():
    """Tres destellos de oro."""
    im, d = lienzo()
    destello(d, 6, 8, 5, (255, 236, 140), (246, 178, 46))
    destello(d, 12, 3, 2, (255, 236, 140), (246, 178, 46))
    destello(d, 12, 13, 1, (255, 222, 110), (246, 178, 46))
    return contorno(im)


def estrellas():
    """Una estrella de cinco puntas en su órbita."""
    im, d = lienzo()
    c = (126, 160, 255)
    d.ellipse((0, 5, 15, 12), outline=c)
    p = []
    for i in range(10):
        a, r = -math.pi / 2 + i * math.pi / 5, 6 if i % 2 == 0 else 2.6
        p.append((7.5 + r * math.cos(a), 7.6 + r * math.sin(a)))
    estrella = Image.new("RGBA", (16, 16))
    e = ImageDraw.Draw(estrella)
    e.polygon(p, fill=(238, 244, 255))
    e.line((7, 3, 7, 6), fill=(255, 255, 255))
    e.line((9, 11, 10, 12), fill=(176, 198, 246))
    im.alpha_composite(contorno(estrella))
    d.arc((0, 5, 15, 12), 40, 140, fill=c)
    d.rectangle((1, 9, 2, 10), fill=(255, 255, 255))
    return contorno(im)


def otono():
    """Una hoja de arce."""
    return contorno(letras([
        "", ".......a", "......aaa", "...a..aba..a", "..aa.aabaa.aa", "..aaaaabaaaaa", "...aabaabaabaa", ".aaaaabababaaaa", "..aaaaabbbaaaa", "...ccaaabaacc", "....cccabccc", ".....ccccc", ".......d", ".......d", "......d",
    ], {"a": (242, 120, 42), "b": (255, 202, 92), "c": (206, 62, 40), "d": (134, 76, 40)}))


def nevada():
    im, d = lienzo()
    c, s = (236, 248, 255), (136, 204, 250)
    for a in range(3):
        x, y = 6 * math.cos(a * math.pi / 3 + math.pi / 2), 6 * math.sin(a * math.pi / 3 + math.pi / 2)
        d.line((round(7.5 - x), round(7.5 - y), round(7.5 + x), round(7.5 + y)), fill=c)
    for x, y in ((5, 2), (10, 2), (5, 13), (10, 13), (2, 6), (13, 6), (2, 9), (13, 9)):
        d.point((x, y), s)
    d.rectangle((6, 6, 9, 9), fill=s)
    d.rectangle((7, 7, 8, 8), fill=(255, 255, 255))
    return contorno(im)


def primavera():
    """Un brote con dos hojas."""
    return contorno(letras([
        "", "", "..aaa", ".abbaa.....cc", ".abbbaa...cccc", ".aabbbaa.ccddcc", "..aaabba.cdddcc", "....aaab.cddcc", "......aaecccc", ".......eee", ".......ee", ".......ee", ".....ffeeff", "....ffffffff", "...ffffffffff",
    ], {"a": (76, 176, 74), "b": (150, 232, 104), "c": (98, 200, 84), "d": (190, 246, 132), "e": (66, 146, 64), "f": (136, 92, 56)}))


def luciernagas():
    im, d = lienzo()
    luz = Image.new("RGBA", (16, 16))
    l = ImageDraw.Draw(luz)
    l.ellipse((3, 6, 12, 15), fill=(226, 240, 84, 90))
    d.ellipse((5, 8, 10, 13), fill=(244, 250, 116))
    d.rectangle((6, 9, 8, 11), fill=(255, 255, 224))
    d.rectangle((5, 5, 10, 8), fill=(92, 74, 62))
    d.rectangle((6, 3, 9, 5), fill=(64, 52, 50))
    d.polygon(((4, 5), (1, 3), (1, 6), (4, 8)), fill=(196, 226, 240))
    d.polygon(((11, 5), (14, 3), (14, 6), (11, 8)), fill=(196, 226, 240))
    im = contorno(im)
    luz.alpha_composite(im)
    return luz


def runas():
    """Un libro abierto del que salen letras."""
    return contorno(letras([
        "..g..ggg...g.g", ".ggg...g...ggg", "..g..ggg.....g", "", "......g", "....ggg.ggg", "", ".pppp.....pppp", "apppppp.ppppppa", "apssspp.ppssspa", "appppppspppppppa"[:15], "apssspp.ppssspa", "apppppp.ppppppa", "aaapppp.ppppaaa", "...aaaa.aaaa",
    ], {"g": (190, 150, 255), "p": (246, 236, 212), "s": (150, 130, 176), "a": (122, 70, 190)}))


def portal():
    """Un remolino."""
    im, d = lienzo()
    for y in range(16):
        for x in range(16):
            u, v = x - 7.5, y - 7.5
            r, a = math.hypot(u, v), math.atan2(v, u)
            if r < 7:
                k = math.sin(2 * a + r * 1.15)
                d.point((x, y), (236, 180, 255) if k > 0.72 else (178, 84, 246) if k > 0 else (104, 34, 176))
    d.rectangle((7, 7, 8, 8), fill=(255, 236, 255))
    return contorno(im)


def almas():
    """Dos llamas azules que se persiguen."""
    im = Image.new("RGBA", (16, 16))
    for x, y in ((8, 0), (1, 5)):
        im.alpha_composite(contorno(letras([""] * (y + 1) + ["." * (x + v) + t for v, t in ((3, "a"), (2, "aa"), (2, "aaa"), (1, "aabaa"), (0, "aabbba"), (0, "abccba"), (0, "abccba"), (1, "abba"))], {"a": (30, 136, 196), "b": (84, 224, 240), "c": (232, 255, 255)})))
    return im


def tormenta():
    return contorno(letras([
        "", ".....aaaa", "...aaaaaaaa", "..aaaaaaaaabb", ".aaaaaaaaaabbb", ".aabaaaabbbbbb", "..bbbbbbbbbbb", "", "..g...yy...g", "..g..yyy...g", "....yyyyy", ".g.....yy.g", ".g....yy..g", "......y",
    ], {"a": (214, 224, 240), "b": (136, 150, 182), "g": (84, 168, 255), "y": (255, 214, 74)}))


def rayo():
    """Un rayo con chispas a los lados."""
    return contorno(letras([
        "........aaa", ".......aaaa", "......aaab....c", ".c...aaab....ccc", "ccc..aab......c"[:15], ".c..aaabbb", "...aaaaaab", "...aaaaab", ".....aaab", ".....aab......c"[:15], "....aab......ccc", "....ab........c", "...ab", "...b",
    ], {"a": (150, 236, 255), "b": (48, 160, 246), "c": (226, 250, 255)}))


def pirotecnia():
    im, d = lienzo()
    colores = (255, 90, 110), (255, 200, 60), (90, 209, 255), (140, 240, 110), (217, 140, 255), (255, 150, 70)
    for i in range(12):
        a = i * math.tau / 12
        c = colores[i % 6]
        for r in ((3, 4, 7) if i % 2 else (3, 5, 6)):
            d.point((round(7.5 + r * math.cos(a)), round(7.5 + r * math.sin(a))), c)
    d.rectangle((7, 7, 8, 8), fill=(255, 255, 255))
    return contorno(im)


def arcoiris():
    im, d = lienzo()
    for i, c in enumerate(((255, 75, 75), (255, 166, 61), (255, 233, 77), (91, 227, 107), (77, 184, 255), (176, 112, 255))):
        d.pieslice((0.5 + i, 2.5 + i, 14.5 - i, 16.5 - i + 2), 180, 360, fill=c)
    d.pieslice((6.5, 8.5, 8.5, 12.5), 180, 360, fill=(0, 0, 0, 0))
    d.rectangle((0, 11, 15, 15), fill=(0, 0, 0, 0))
    for x in (0, 9):
        d.rectangle((x + 1, 11, x + 5, 13), fill=(255, 255, 255))
        d.line((x + 2, 10, x + 4, 10), fill=(255, 255, 255))
        d.line((x + 1, 13, x + 5, 13), fill=(186, 210, 240))
    return contorno(im)


def alas():
    ala = [".a", ".aa", ".aaa", "aabaa", "aabbaa", ".abbbaa", "aabbbba", ".aabbba", "..aabbb", ".aaabbb", "..aaabb", "....aab", "...aaaa", ".....aa"]
    im = letras([""] + [f"{f:.<7}" + ".." + f"{f:.<7}"[::-1] for f in ala], {"a": (250, 253, 255), "b": (140, 203, 255)})
    return contorno(im)


def ninguna():
    """Para la casilla de quien no lleva ninguna: un círculo de puntos, en claro."""
    im, d = lienzo()
    for i in range(8):
        a = i * math.tau / 8 + math.pi / 8
        x, y = round(7 + 5.4 * math.cos(a)), round(7 + 5.4 * math.sin(a))
        d.rectangle((x, y, x + 1, y + 1), fill=(214, 226, 246) if i % 2 else (160, 180, 216))
    return im


ICONOS = {f.__name__: f for f in (musica, petalos, amor, fuego, brillo, estrellas, otono, nevada, primavera, luciernagas, runas, portal, almas, tormenta, rayo, pirotecnia, arcoiris, alas)}


def icono(clave, lado):
    return ICONOS[clave]().resize((lado, lado), Image.Resampling.NEAREST)


# --- La foto de quien la lleva ---------------------------------------------------------------------------------

PELO, PELO2 = (92, 56, 36), (112, 70, 44)


def persona(alto):
    """Una figura entera, de frente y con pelo. Mide dos bloques: así los sitios son los mismos que en el juego."""
    from generar_menu_monedas import calvo, lisa
    from retrato_ivy import Foto
    f = Foto(900, 60, -99, math.radians(-22), math.radians(-5))
    calvo(f, None, True)
    for a, b, c in (((-6.9, 3.4, -6.9), (6.9, 7.4, 6.9), PELO), ((-6.9, -4.4, -1), (6.9, 3.6, 6.9), PELO), ((-6.9, 1.6, -7.1), (1.5, 4, -6.3), PELO2)):
        for lado in ("north", "south", "east", "west", "up", "down"):
            f.cara(lado, a, b, lisa(c), (0, 0, 1, 1))
    im = f.revelar()
    im = im.crop(im.getbbox())
    return im.resize((round(im.width * alto / im.height), round(alto)), Image.Resampling.LANCZOS)


class Escena:
    """Una partícula va en bloques, como en Auras.java: a la derecha, hacia arriba y hacia delante."""

    def __init__(self, ancho, alto, arriba):
        self.ancho, self.alto = ancho, alto
        self.bloque = alto / arriba
        self.detras, self.delante = Image.new("RGBA", (ancho, alto)), Image.new("RGBA", (ancho, alto))

    def sitio(self, x, y, z):
        return self.ancho / 2 + x * self.bloque, self.alto * 0.965 - y * self.bloque + z * self.bloque * 0.22

    def poner(self, im, x, y, z, lado, opaca=1.0, gira=0):
        n = max(2, round(lado * self.bloque))
        d = im.resize((n, n), Image.Resampling.NEAREST if n >= 16 else Image.Resampling.LANCZOS)
        if gira:
            d = d.rotate(gira, Image.Resampling.BICUBIC, expand=True)
        if opaca < 1:
            d.putalpha(d.getchannel("A").point(lambda v: round(v * opaca)))
        u, v = self.sitio(x, y, z)
        capa = self.delante if z > 0 else self.detras
        hoja = Image.new("RGBA", capa.size)
        hoja.paste(d, (round(u - d.width / 2), round(v - d.height / 2)))
        capa.alpha_composite(hoja)

    def vuelta(self, im, a, r, y, lado, **k):
        self.poner(im, r * math.cos(a), y, r * math.sin(a), lado, **k)


def suelta(color, claro=None):
    """Un cuadrado con las esquinas comidas: el polvo de redstone, teñido."""
    im = letras(["..aaaa..", ".abbbba.", "abbbbbba", "abbbbbba", "abbbbbba", "abbbbbba", ".abbbba.", "..aaaa.."], {"a": color, "b": claro or color})
    return im.crop((0, 0, 8, 8))


def cruz(color, claro=(255, 255, 255)):
    return letras(["...a...", "...a...", "...b...", "aabbbaa", "...b...", "...a...", "...a..."], {"a": color, "b": claro}).crop((0, 0, 7, 7))


def hoja(color, claro):
    return letras([".aa..", "aabba", "abbaa", ".aaa."], {"a": color, "b": claro}).crop((0, 0, 5, 5))


def luz(im, radio):
    """Un resplandor de su mismo color detrás de lo dibujado."""
    b = im.filter(ImageFilter.GaussianBlur(radio))
    b.putalpha(b.getchannel("A").point(lambda v: min(150, round(v * 1.1))))
    b.alpha_composite(im)
    return b


def forma(clave, e):
    """Un instante de cada una. @return si brilla"""
    z = random.Random(clave)
    u = lambda mas: z.uniform(-mas, mas)
    if clave == "musica":
        for i in range(8):
            c = [(110, 220, 130), (255, 214, 84), (255, 130, 90), (255, 110, 170), (190, 120, 255), (96, 190, 255)][i % 6]
            nota = letras(["..aaaaa", "..aaaaa", "..a...a", "..a...a", ".aa..aa", "aaa.aaa", ".a...a."], {"a": c}).crop((0, 0, 7, 7))
            e.vuelta(contorno(nota.resize((7, 7)).crop((-1, -1, 8, 8))), i * 1.05, 0.92, 0.75 + i * 0.22, 0.34)
    elif clave == "petalos":
        for i in range(26):
            e.poner(hoja((244, 140, 190), (255, 206, 228)), u(1.05), z.uniform(0.1, 2.6), u(0.6), z.uniform(0.15, 0.24), gira=z.uniform(0, 360))
    elif clave == "amor":
        for x, y, n in ((0.66, 1.75, 0.42), (-0.66, 1.75, 0.42), (0.5, 2.3, 0.32), (-0.5, 2.3, 0.32)):
            e.poner(contorno(letras(["", ".aa.aa", "abaaaaa"[:7], "aaaaaaa", ".aaaaa", "..aaa", "...a"], {"a": (240, 62, 84), "b": (255, 190, 200)})).crop((0, 0, 9, 9)), x, y, 0.1, n)
    elif clave in ("fuego", "almas"):
        def lengua(a, r, y, n):
            c = ((236, 88, 30), (255, 196, 70)) if clave == "fuego" else ((40, 150, 200), (170, 250, 255))
            e.vuelta(letras(["...a...", "..aa...", "..aba..", ".abbaa.", ".abbba.", ".abbba.", "..aaa.."], {"a": c[0], "b": c[1]}).crop((0, 0, 7, 7)), a, r, y, n)
        if clave == "fuego":
            for i in range(20):
                lengua(i * math.tau / 20, 0.86, 0.1 + (i * 7 % 5) * 0.07, 0.2 + (i * 3 % 4) * 0.05)
        else:
            for i in range(20):
                for q in (0, math.pi):
                    lengua(i * 0.4 + q, 0.78, 0.1 + i * 0.108, 0.24)
        return True
    elif clave == "brillo":
        for i in range(15):
            e.vuelta(cruz((246, 178, 46), (255, 246, 190)), i * 2.4, 0.72 + u(0.1), 0.15 + i * 0.145, z.choice((0.2, 0.3, 0.4)))
        return True
    elif clave == "estrellas":
        for q in (0, math.pi):
            for i in range(9):
                a = 1.5 + q - i * 0.33
                e.vuelta(cruz((150, 178, 255)), a, 1.1, 1.2 + 0.5 * math.cos(a), 0.44 - i * 0.04, opaca=1 - i / 12)
        return True
    elif clave == "otono":
        c = ((214, 62, 40), (246, 120, 80)), ((240, 124, 40), (255, 178, 90)), ((240, 190, 50), (255, 232, 130))
        for i in range(22):
            e.vuelta(hoja(*c[i % 3]), i * 0.72, 0.95 + u(0.12), 0.1 + i * 0.1, z.uniform(0.2, 0.28), gira=z.uniform(0, 360))
    elif clave == "nevada":
        for i in range(34):
            e.poner(suelta((214, 236, 255), (255, 255, 255)) if i % 3 else cruz((190, 226, 255)), u(1.0), z.uniform(0.05, 2.7), u(0.6), z.uniform(0.07, 0.2))
    elif clave == "primavera":
        for i in range(24):
            a, r = i * 2.4, 0.3 + i * 0.035
            e.vuelta(cruz((70, 190, 70), (190, 255, 140)), a, r, 0.06 + z.uniform(0, 0.22), z.uniform(0.14, 0.24))
        for i in range(5):
            e.vuelta(contorno(letras(["", ".ab.ab", ".aabaa", "..aba", "...c", "...c", "...c"], {"a": (98, 206, 84), "b": (190, 246, 132), "c": (66, 146, 64)})).crop((0, 0, 8, 8)), i * math.tau / 5 + 0.35, 0.98, 0.2, 0.42)
    elif clave == "luciernagas":
        for i in range(11):
            e.vuelta(suelta((190, 214, 50), (255, 255, 190)), i * 2.4, 0.75 + u(0.25) + 0.1, 0.3 + i * 0.2, z.choice((0.1, 0.14, 0.17)))
        return True
    elif clave == "runas":
        signos = ["aaa", "..a", "aa."], ["a.a", "aaa", "a.."], ["a..", "aaa", "..a"], ["aaa", "a.a", "..a"], [".a.", "aaa", ".a."]
        for i in range(24):
            k = i / 24
            e.vuelta(letras(signos[i % 5], {"a": (206, 178, 255)}).crop((0, 0, 3, 3)), i * 1.25, 1.1 - 0.7 * k, 0.15 + 2.3 * k, 0.17)
        return True
    elif clave == "portal":
        for i in range(40):
            r = z.uniform(0.45, 1.15)
            e.vuelta(suelta(*z.choice((((170, 70, 240), (220, 150, 255)), ((120, 40, 200), (180, 96, 250))))), i * 2.4, r, z.uniform(0.1, 2.3), 0.06 + 0.11 * (1.25 - r))
        return True
    elif clave == "tormenta":
        for i in range(26):
            a, r = i * 2.4, 0.68 * math.sqrt(i / 26)
            e.vuelta(suelta(*(((176, 190, 214), (206, 216, 234)) if i % 2 else ((118, 132, 162), (142, 156, 186)))), a, r, 2.55 + u(0.07), 0.36)
        for i in range(16):
            e.poner(letras(["a", "a", "b"], {"a": (110, 184, 255), "b": (190, 226, 255)}).crop((-1, 0, 2, 3)), u(0.85), z.uniform(0.2, 2.2), u(0.5), 0.2)
        for x, y in ((-0.66, 2.3), (-0.6, 2.14), (-0.72, 1.98), (-0.64, 1.82), (-0.76, 1.66)):
            e.poner(cruz((255, 214, 74), (255, 250, 200)), x, y, 0.3, 0.22)
    elif clave == "rayo":
        for a, b, y0, y1 in ((-0.3, 1.0, 1.9, 0.9), (2.2, 3.6, 0.5, 1.7), (4.0, 5.4, 1.2, 2.2), (1.2, 2.3, 0.2, 0.9)):
            for i in range(11):
                k = i / 10
                e.vuelta(cruz((70, 180, 255)), a + (b - a) * k, 0.72 + (i % 2) * 0.14, y0 + (y1 - y0) * k + u(0.05), 0.19)
        return True
    elif clave == "pirotecnia":
        for cx, cy, r, c, n in ((-0.05, 2.26, 0.6, (255, 90, 110), 22), (0.88, 1.75, 0.36, (90, 209, 255), 14), (-0.9, 1.7, 0.36, (255, 200, 60), 14)):
            for i in range(n):
                a = i * math.tau / n
                for k in (0.45, 0.75, 1) if i % 2 else (0.6, 0.85):
                    e.poner(suelta(c, tuple((v + 255) // 2 for v in c)), cx + r * k * math.cos(a), cy + r * k * math.sin(a), -0.1, 0.05 + 0.05 * k)
        return True
    elif clave == "arcoiris":
        for i, c in enumerate(((255, 75, 75), (255, 166, 61), (255, 233, 77), (91, 227, 107), (77, 184, 255), (176, 112, 255))):
            r = 1.25 - 0.1 * i
            for n in range(30):
                a = math.pi * (n + 0.5) / 30
                e.poner(suelta(c, tuple((v * 2 + 255) // 3 for v in c)), r * math.cos(a), 0.95 + r * math.sin(a), -0.4, 0.13)
    elif clave == "alas":
        from re import findall
        puntos = [(float(a), float(b)) for a, b in findall(r"\{(\d?\.\d+), (\d?\.\d+)\}", (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Auras.java").read_text())]
        # Una pluma blanca por dentro del borde.
        puntos += [(0.62, 1.3), (0.8, 1.56), (1.0, 1.84)]
        for n, (x, y) in enumerate(puntos):
            for q in (1, -1):
                e.poner(suelta(*(((140, 203, 255), (190, 228, 255)) if n < 14 else ((214, 238, 255), (255, 255, 255)))), q * x, y, -0.3, 0.17)
        return True
    return False


def foto(clave, ancho, alto):
    """@param ancho en píxeles"""
    k = 2
    e = Escena(ancho * k, alto * k, 2.95)
    brilla = forma(clave, e)
    quien = persona(1.9 * e.bloque)
    capas = [luz(c, 5) if brilla else c for c in (e.detras, e.delante)]
    im = capas[0]
    im.alpha_composite(quien, ((im.width - quien.width) // 2, round(im.height * 0.985) - quien.height))
    im.alpha_composite(capas[1])
    return im.resize((ancho, alto), Image.Resampling.LANCZOS)


def principal():
    sitio = RES / "assets/calvoscraft/textures/gui/aura"
    sitio.mkdir(parents=True, exist_ok=True)
    for clave in ICONOS:
        ICONOS[clave]().save(sitio / f"{clave}.png", optimize=True)
    ninguna().save(sitio / "ninguna.png", optimize=True)
    bedrock = RAIZ / "servidor/bedrock/textures/ui/calvos/aura"
    bedrock.mkdir(parents=True, exist_ok=True)
    for clave in ICONOS:
        icono(clave, 32).save(bedrock / f"{clave}.png", optimize=True)
    (RES / "calvoscraft/iconos_auras.json").write_text(json.dumps({f"calvoscraft:{c}": f"ui/calvos/aura/{c}" for c in ICONOS}, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    principal()
    if len(sys.argv) > 1:
        m = Image.new("RGBA", (6 * 210, 3 * 330), (36, 30, 66, 255))
        for i, c in enumerate(ICONOS):
            x, y = i % 6 * 210, i // 6 * 330
            m.alpha_composite(icono(c, 96), (x + 57, y + 10))
            m.alpha_composite(foto(c, 200, 172 + 30), (x + 5, y + 118))
        m.convert("RGB").save(sys.argv[1])
