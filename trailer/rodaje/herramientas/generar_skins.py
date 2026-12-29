#!/usr/bin/env python3
"""Skins del reparto del tráiler (64x64, brazos de 4 píxeles, dos capas) y su lámina de revisión.

Parte de la clase Traje de los vecinos del mod. Sin grano: cada material se pinta con cuatro tonos y luz desde arriba.
"""
import os
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

AQUI = Path(__file__).resolve().parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(os.environ.get("HERRAMIENTAS_MOD", "/work/repo/herramientas"))))
sys.path.insert(1, str(AQUI))
from generar_vecinos import ENCIMA, PARTES, Traje  # noqa: E402
from modelador import mezcla, por  # noqa: E402
from proyeccion import Lienzo, vista  # noqa: E402

SALIDA = AQUI.parent / "src/main/resources/assets/rodaje/textures/skins"
LAMINA = AQUI.parent / "skins-lamina.png"
LADOS = ("frente", "espalda", "derecha", "izquierda")


def rampa(c):
    """Cuatro tonos: sombra honda, sombra, base y luz. La sombra tira a frío y la luz a cálido."""
    return (mezcla(por(c, 0.62), (30, 20, 60), 0.14), mezcla(por(c, 0.80), (50, 30, 80), 0.08), c, mezcla(c, (255, 244, 214), 0.20))


def medida(parte, cara):
    _, _, w, h, d = PARTES[parte]
    return (w, d) if cara in ("arriba", "abajo") else (d, h) if cara in ("derecha", "izquierda") else (w, h)


def luz(cara, x, y, w, h, caida=True):
    """Tono (0-3) de un píxel de ropa según dónde cae."""
    if cara == "arriba":
        return 3
    if cara == "abajo":
        return 0
    n = 2
    if y == 0:
        n = 3
    elif caida and y >= h - 2:
        n = 1
    if cara in ("derecha", "izquierda"):
        atras = x == 0 if cara == "derecha" else x == w - 1
        n -= 1 if atras else 0
    elif x in (0, w - 1) and y > 0:
        n -= 1
    return max(0, n)


class Actor(Traje):
    def __init__(self, nombre, piel, cabeza=None):
        self.nombre, self.piel, self.im = nombre, piel, Image.new("RGBA", (64, 64))  # mi pinta pasa además la parte
        self.cabeza = rampa(cabeza or piel)
        self.carne = rampa(piel)
        for parte in PARTES:
            self.tela(parte, piel)
        self.calva()

    def punto(self, x, y, c, grano=0):
        self.im.putpixel((x, y), tuple(max(0, min(255, round(v))) for v in c[:3]) + (255,))

    def pinta(self, partes, f, encima=False):
        """Como Traje.pinta, pero sin sombreado automático: el tono lo decide f(cara, x, y, parte)."""
        for parte in partes.split():
            u, v, w, h, d = PARTES[parte]
            if encima:
                u, v = ENCIMA[parte]
            for cara, x0, y0 in (("arriba", u + d, v), ("abajo", u + d + w, v), ("derecha", u, v + d),
                                 ("frente", u + d, v + d), ("izquierda", u + d + w, v + d), ("espalda", u + 2 * d + w, v + d)):
                an, al = medida(parte, cara)
                for x in range(an):
                    for y in range(al):
                        c = f(cara, x, y, parte)
                        if c is not None:
                            self.punto(x0 + x, y0 + y, c)
        return self

    def tela(self, partes, color, donde=None, encima=False, caida=True):
        """Viste con un material donde donde(cara, x, y) sea cierto."""
        r = rampa(color)

        def f(cara, x, y, parte):
            if donde and not donde(cara, x, y):
                return None
            return r[luz(cara, x, y, *medida(parte, cara), caida=caida)]
        return self.pinta(partes, f, encima)

    def toque(self, parte, cara, pixeles, color, encima=False):
        """Píxeles sueltos en una cara."""
        s = set(pixeles)
        return self.pinta(parte, lambda c, x, y, p: color if c == cara and (x, y) in s else None, encima)

    def calva(self, redonda=False):
        s0, s1, base, lz = self.cabeza
        brillo = mezcla(base, (255, 252, 232), 0.55)
        claro = mezcla(base, lz, 0.5)

        def f(cara, x, y, p):
            if cara == "arriba":  # y = 7 es el borde de delante
                d = ((x - 2.8) ** 2 + (y - 5) ** 2) ** 0.5
                return brillo if d < 1.3 else lz if d < 2.7 else claro if d < 4 else base
            if cara == "abajo":
                return s0
            esquina = x in (0, 7)
            if cara == "frente":
                c = (lz, lz, claro, base, base, base, base, s1)[y]
                if esquina and y >= 1:
                    c = (base, claro, base, base, base, s1, s1, s1)[y]
            else:
                c = (lz, claro, base, base, base, base, s1, s1)[y]
                atras = x == 0 if cara == "derecha" else x == 7 if cara == "izquierda" else esquina
                if atras and y > 0:
                    c = base if y < 3 else s1
            if redonda and (x in (0, 7) and y in (0, 7)):
                c = s1
            return c
        self.pinta("cabeza", f)
        for cara, x in (("derecha", 3), ("izquierda", 4)):  # orejas
            self.toque("cabeza", cara, [(x, 4)], lz).toque("cabeza", cara, [(x, 5)], s1).toque("cabeza", cara, [(x - 1 if cara == "derecha" else x + 1, 4)], s1)
        self.toque("cabeza", "frente", [(1, 1), (2, 0)], brillo).toque("cabeza", "frente", [(2, 1)], (255, 255, 250))
        self.toque("cabeza", "arriba", [(2, 5), (3, 5), (2, 6)], mezcla(brillo, (255, 255, 252), 0.75))
        self.toque("cabeza", "espalda", [(5, 1), (4, 1), (5, 2)], brillo)
        return self

    def rostro(self, iris, cejas, boca="sonrisa", gesto="recto", mujer=False, labio=None):
        s0, s1, base, lz = self.cabeza
        cara = lambda pix, c: self.toque("cabeza", "frente", pix, c)
        cj = mezcla(base, cejas, 0.92)
        if gesto == "recto":
            cara([(1, 3), (2, 3), (5, 3), (6, 3)], cj)
        elif gesto == "bravo":  # caídas hacia dentro
            cara([(0, 2), (1, 2), (6, 2), (7, 2), (2, 3), (5, 3)], cj)
            cara([(3, 3), (4, 3)], mezcla(base, cejas, 0.35))
        elif gesto == "alzado":
            cara([(1, 2), (2, 2), (5, 3), (6, 3)], cj)
        elif gesto == "amable":
            cara([(1, 2), (2, 2), (5, 2), (6, 2)], cj)
        if mujer:
            cara([(0, 3), (1, 3), (6, 3), (7, 3)], mezcla(base, (40, 24, 28), 0.75))
            cara([(2, 3), (5, 3)], mezcla(base, (40, 24, 28), 0.35))
            cara([(1, 2), (2, 2), (5, 2), (6, 2)], mezcla(base, cejas, 0.45))
        cara([(1, 4), (6, 4)], (246, 246, 242))
        cara([(2, 4), (5, 4)], iris)
        cara([(3, 5), (4, 5)], s1)
        cara([(3, 4), (4, 4)], mezcla(base, lz, 0.5))
        rojo = labio or mezcla(base, (168, 62, 66), 0.6)
        if boca == "sonrisa":
            cara([(3, 6), (4, 6)], rojo)
            cara([(2, 6), (5, 6)], mezcla(base, rojo, 0.55))
        elif boca == "seria":
            cara([(3, 6), (4, 6)], por(rojo, 0.85))
        elif boca == "ancha":
            cara([(2, 6), (5, 6)], rojo)
            cara([(3, 6), (4, 6)], (250, 244, 236))
        elif boca == "labios":
            cara([(2, 6), (3, 6), (4, 6), (5, 6)], rojo)
            cara([(3, 7), (4, 7)], por(rojo, 0.82))
            cara([(3, 6)], mezcla(rojo, (255, 225, 225), 0.35))
        return self

    def mangas(self, color, largo=12, puno=None, manos=True):
        self.tela("brazo_d brazo_i", color, lambda c, x, y: c == "arriba" or c in LADOS and y < largo)
        if puno:
            self.tela("brazo_d brazo_i", puno, lambda c, x, y: c in LADOS and largo - 2 <= y < largo)
        return self

    def piernas(self, pantalon, zapato, alto=3, suela=None):
        self.tela("pierna_d pierna_i", pantalon, caida=False)
        self.pinta("pierna_d pierna_i", lambda c, x, y, p: rampa(pantalon)[1] if c == "frente" and (p == "pierna_d" and x == 3 or p == "pierna_i" and x == 0) else None)
        self.tela("pierna_d pierna_i", zapato, lambda c, x, y: c == "abajo" or c in LADOS and y >= 12 - alto)
        self.tela("pierna_d pierna_i", zapato, lambda c, x, y: c in LADOS and y >= 10, encima=True)
        if suela:
            self.pinta("pierna_d pierna_i", lambda c, x, y, p: suela if c in LADOS and y == 11 else None, True)
        return self

    def guardar(self):
        SALIDA.mkdir(parents=True, exist_ok=True)
        self.im.save(SALIDA / f"{self.nombre}.png", optimize=True)


ORO, ORO2, BLANCO, NEGRO = (246, 196, 62), (176, 120, 28), (240, 240, 236), (34, 34, 42)


def doncalvo():
    a = Actor("doncalvo", (232, 180, 142))
    noche, forro, bigote = (34, 54, 112), (22, 34, 76), (112, 66, 34)
    a.rostro((52, 112, 190), (96, 56, 30), "seria", "bravo")
    a.toque("cabeza", "frente", [(3, 5), (4, 5)], por(bigote, 1.18)).toque("cabeza", "frente", [(2, 5), (5, 5)], bigote)
    a.toque("cabeza", "frente", [(1, 6), (2, 6), (5, 6), (6, 6)], por(bigote, 0.86)).toque("cabeza", "frente", [(1, 7), (6, 7)], por(bigote, 0.7))
    a.toque("cabeza", "frente", [(3, 6), (4, 6)], (150, 84, 70))
    # bigote con volumen en la segunda capa
    a.toque("cabeza", "frente", [(2, 5), (3, 5), (4, 5), (5, 5)], por(bigote, 1.12), True)
    a.toque("cabeza", "frente", [(1, 6), (2, 6), (5, 6), (6, 6)], bigote, True)
    a.tela("cuerpo", noche).mangas(noche, 11)
    a.piernas((46, 48, 62), (58, 38, 30), 4, (30, 20, 18))
    # camisa, corbatín y botonadura
    a.toque("cuerpo", "frente", [(2, 0), (5, 0), (3, 1), (4, 1)], BLANCO).toque("cuerpo", "frente", [(3, 0), (4, 0)], (190, 40, 52))
    a.toque("cuerpo", "frente", [(3, 2), (4, 2)], (190, 40, 52))
    a.toque("cuerpo", "frente", [(3, y) for y in range(3, 12)] + [(4, y) for y in range(3, 12)], forro)
    # abrigo: solapas doradas, botones, cinturón y faldones
    a.toque("cuerpo", "frente", [(1, 0), (6, 0), (2, 1), (5, 1), (2, 2), (5, 2), (3, 3), (4, 3)], ORO, True)
    a.toque("cuerpo", "frente", [(2, 5), (5, 5), (2, 7), (5, 7)], ORO, True)
    a.tela("cuerpo", (96, 60, 34), lambda c, x, y: c in LADOS and y == 9, True)
    a.toque("cuerpo", "frente", [(3, 9), (4, 9)], (255, 220, 110), True)
    a.tela("cuerpo", ORO, lambda c, x, y: c == "arriba" and x in (0, 7), True)  # charreteras
    a.tela("brazo_d brazo_i", ORO, lambda c, x, y: c == "arriba" or c in LADOS and y == 0, True)
    a.tela("brazo_d brazo_i", ORO2, lambda c, x, y: c in LADOS and y == 1 and x % 2 == 0, True)
    a.tela("brazo_d brazo_i", forro, lambda c, x, y: c in LADOS and y in (8, 9, 10), True)
    a.tela("brazo_d brazo_i", ORO, lambda c, x, y: c in LADOS and y == 8, True)
    a.tela("pierna_d pierna_i", noche, lambda c, x, y: c in LADOS and y < 6, True, caida=False)
    a.tela("pierna_d pierna_i", ORO, lambda c, x, y: c in LADOS and y == 6, True)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: (ORO if y < 7 else None) if c == "frente" and (p == "pierna_d" and x == 3 or p == "pierna_i" and x == 0) else None, True)
    a.toque("cuerpo", "espalda", [(3, y) for y in range(10, 12)] + [(4, y) for y in range(10, 12)], forro)
    a.toque("cuerpo", "espalda", [(2, 8), (5, 8)], ORO, True)
    return a


def calvorota():
    a = Actor("calvorota", (238, 184, 150))
    rojo, cuero, camisa = (204, 82, 30), (134, 82, 42), (214, 200, 164)
    r = rampa(rojo)
    a.rostro((70, 130, 80), (176, 70, 26), "seria", "recto")

    def barba(c, x, y, p):
        if c == "frente":
            if y == 5 and x in (2, 3, 4, 5):
                return r[3]
            if y == 6:
                return r[2] if x not in (3, 4) else (110, 44, 40)
            if y == 7:
                return r[1] if x in (0, 7) else r[2]
            if y == 5 and x in (0, 7):
                return r[2]
        cerca = c == "derecha" and x >= 4 or c == "izquierda" and x <= 3
        if cerca and y >= 5 or c == "derecha" and x == 6 and y == 4 or c == "izquierda" and x == 1 and y == 4:
            return r[2] if y < 7 else r[1]
        if c == "abajo" and y >= 3:
            return r[0]
        return None
    a.pinta("cabeza", barba).pinta("cabeza", barba, True)
    a.tela("cuerpo", camisa).mangas(camisa, 7)
    a.piernas((74, 82, 74), (78, 48, 28), 4, (40, 26, 18))
    chal = lambda c, x, y: c == "espalda" or c in ("derecha", "izquierda") or c == "arriba" and x not in (3, 4) or c == "frente" and x not in (3, 4)
    a.tela("cuerpo", cuero, lambda c, x, y: chal(c, x, y) and c != "abajo")
    a.tela("cuerpo", cuero, lambda c, x, y: chal(c, x, y) and c != "abajo", True)
    a.toque("cuerpo", "frente", [(2, y) for y in range(0, 10)] + [(5, y) for y in range(0, 10)], rampa(cuero)[0], True)
    a.toque("cuerpo", "frente", [(1, 7), (6, 7), (0, 7), (7, 7)], rampa(cuero)[0], True).toque("cuerpo", "frente", [(2, 3), (2, 6)], ORO, True)
    a.tela("cuerpo", (66, 40, 26), lambda c, x, y: c in LADOS and y == 10)
    a.toque("cuerpo", "frente", [(3, 10), (4, 10)], (200, 204, 214))
    a.tela("brazo_d brazo_i", camisa, lambda c, x, y: c in LADOS and y in (5, 6), True)
    a.tela("brazo_d brazo_i", cuero, lambda c, x, y: c in LADOS and y in (9, 10))
    return a


def boladebillar():
    a = Actor("boladebillar", (240, 196, 166))
    a.calva(redonda=True)
    traje, camisa = (30, 30, 38), (236, 236, 234)
    a.rostro((66, 46, 36), (84, 60, 48), "sonrisa", "amable")
    a.tela("cuerpo", traje).mangas(traje, 11)
    a.tela("brazo_d brazo_i", camisa, lambda c, x, y: c in LADOS and y == 10)
    a.piernas((32, 32, 40), (14, 14, 18), 2)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: (130, 132, 148) if c == "frente" and (x, y) == (1, 10) else None, True)
    a.toque("cuerpo", "frente", [(2, 0), (3, 0), (4, 0), (5, 0), (3, 1), (4, 1)], camisa)
    a.toque("cuerpo", "frente", [(1, 0), (6, 0), (2, 1), (5, 1)], (74, 74, 90), True)
    disco = [(x, y) for x in range(1, 7) for y in range(2, 10) if not (x in (1, 6) and y in (2, 9))]
    a.toque("cuerpo", "frente", disco, (248, 246, 238), True)
    a.toque("cuerpo", "frente", [(3, 3), (4, 3), (2, 4), (5, 4), (3, 5), (4, 5), (2, 6), (5, 6), (2, 7), (5, 7), (3, 8), (4, 8)], (16, 16, 20), True)
    a.toque("cuerpo", "frente", [(1, y) for y in range(3, 9)], (248, 246, 238), True)
    a.toque("cuerpo", "espalda", [(x, 1) for x in range(1, 7)], (58, 58, 72), True)
    return a


def sinpelo():
    a = Actor("sinpelo", (206, 146, 108))
    rojo = (212, 40, 44)
    a.rostro((80, 52, 34), (60, 40, 30), "ancha", "alzado")
    a.tela("cuerpo", rojo).mangas(rojo, 11, BLANCO)
    a.piernas(rojo, (238, 238, 236), 2, (140, 144, 156))
    a.tela("brazo_d brazo_i", BLANCO, lambda c, x, y: c == "derecha" and x == 1 or c == "derecha" and x == 3)
    a.pinta("brazo_d", lambda c, x, y, p: rampa(BLANCO)[2] if c == "derecha" and x in (0, 2) and y < 10 else rampa(rojo)[2] if c == "derecha" and x in (1, 3) and y < 10 else None)
    a.pinta("brazo_i", lambda c, x, y, p: rampa(BLANCO)[2] if c == "izquierda" and x in (1, 3) and y < 10 else rampa(rojo)[2] if c == "izquierda" and x in (0, 2) and y < 10 else None)
    for parte, cara in (("pierna_d", "derecha"), ("pierna_i", "izquierda")):
        a.toque(parte, cara, [(x, y) for x in (0, 2) for y in range(10)], rampa(BLANCO)[2])
    a.pinta("brazo_d brazo_i", lambda c, x, y, p: BLANCO if c == "frente" and x == (0 if p == "brazo_d" else 3) and y < 9 else None)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: BLANCO if c == "frente" and x == (0 if p == "pierna_d" else 3) and y < 10 else None)
    a.toque("cuerpo", "frente", [(3, y) for y in range(1, 11)], (196, 200, 210)).toque("cuerpo", "frente", [(3, 1), (3, 2)], (250, 250, 250), True)
    a.tela("cuerpo", BLANCO, lambda c, x, y: c in LADOS and y == 0 and (c != "frente" or x not in (3, 4)), True)
    a.toque("cuerpo", "frente", [(x, 4) for x in (0, 1, 2, 5, 6, 7)], BLANCO).toque("cuerpo", "espalda", [(x, 4) for x in range(8)], BLANCO)
    a.tela("cuerpo", (150, 26, 34), lambda c, x, y: c in LADOS and y == 11)
    return a


def alopecio():
    a = Actor("alopecio", (244, 206, 178))
    bata, pijama = (236, 240, 244), (66, 164, 176)
    a.rostro((60, 96, 140), (140, 110, 90), "sonrisa", "amable")
    aro = (92, 100, 128)
    a.toque("cabeza", "frente", [(1, 3), (2, 3), (5, 3), (6, 3), (0, 4), (3, 4), (4, 4), (7, 4), (1, 5), (2, 5), (5, 5), (6, 5)], aro, True)
    a.toque("cabeza", "derecha", [(x, 4) for x in range(3, 8)], aro, True).toque("cabeza", "izquierda", [(x, 4) for x in range(0, 5)], aro, True)
    a.tela("cuerpo", bata).mangas(bata, 11)
    a.piernas((78, 86, 108), (52, 44, 46), 2)
    a.toque("cuerpo", "frente", [(2, 0), (5, 0), (3, 0), (4, 0), (2, 1), (3, 1), (4, 1), (5, 1), (3, 2), (4, 2), (3, 3), (4, 3)], pijama)
    a.toque("cuerpo", "frente", [(3, 0), (4, 0)], a.carne[1])
    a.toque("cuerpo", "frente", [(1, 0), (1, 1), (6, 0), (6, 1), (2, 2), (5, 2), (2, 3), (5, 3)], (255, 255, 255), True)
    a.toque("cuerpo", "frente", [(3, y) for y in range(4, 12)], rampa(bata)[1])
    a.toque("cuerpo", "frente", [(4, 5), (4, 7), (4, 9)], (130, 140, 160))
    a.toque("cuerpo", "frente", [(1, 4), (2, 4)], (60, 110, 220), True).toque("cuerpo", "frente", [(1, 3)], (220, 60, 60), True)
    a.toque("cuerpo", "frente", [(2, 1), (2, 2), (5, 1), (5, 2), (5, 3), (5, 4), (2, 3)], (58, 62, 78), True)  # fonendo
    a.toque("cuerpo", "frente", [(5, 5), (6, 5), (5, 6), (6, 6)], (170, 178, 196), True)
    a.tela("pierna_d pierna_i", bata, lambda c, x, y: c in LADOS and y < 6, True, caida=False)
    a.toque("cuerpo", "espalda", [(x, 7) for x in range(2, 6)], rampa(bata)[1])
    return a


def calvabrillante():
    a = Actor("calvabrillante", (204, 138, 88), cabeza=(240, 180, 48))
    a.rostro((74, 44, 20), (150, 88, 20), "ancha", "amable")
    # destello: más blanco que nadie
    a.toque("cabeza", "frente", [(1, 0), (2, 0), (1, 1), (2, 1), (3, 0)], (255, 240, 160))
    a.toque("cabeza", "frente", [(2, 1), (2, 0)], (255, 255, 244))
    a.toque("cabeza", "arriba", [(2, 4), (3, 4), (2, 5), (3, 5), (2, 6), (3, 6), (4, 5)], (255, 252, 214))
    a.toque("cabeza", "arriba", [(5, 2), (1, 3), (6, 6)], (255, 236, 150))
    mar, flor, hoja = (20, 168, 196), (250, 84, 128), (60, 176, 90)
    a.tela("cuerpo", mar).mangas(mar, 5)
    a.piernas((226, 204, 160), (150, 100, 60), 1)
    a.tela("pierna_d pierna_i", (226, 204, 160), lambda c, x, y: c in LADOS and y < 6, caida=False)
    a.tela("pierna_d pierna_i", a.piel, lambda c, x, y: c in LADOS and 6 <= y < 11)
    a.tela("pierna_d pierna_i", (226, 204, 160), lambda c, x, y: c in LADOS and y == 5, True)

    def flores(parte, cara, centros):
        for x, y in centros:
            an, al = medida(parte, cara)
            for dx, dy, col in ((0, -1, flor), (-1, 0, flor), (1, 0, flor), (0, 1, flor), (0, 0, (255, 226, 80)), (1, 1, hoja), (-1, -1, hoja)):
                if 0 <= x + dx < an and 0 <= y + dy < al:
                    a.toque(parte, cara, [(x + dx, y + dy)], col)
    flores("cuerpo", "frente", ((1, 3), (6, 7), (1, 10), (6, 1)))
    flores("cuerpo", "espalda", ((2, 2), (6, 5), (2, 8)))
    for parte, cara in (("brazo_d", "derecha"), ("brazo_i", "izquierda"), ("brazo_d", "frente"), ("brazo_i", "espalda")):
        flores(parte, cara, ((2, 2),))
    a.toque("cuerpo", "frente", [(2, 0), (5, 0), (3, 0), (4, 0), (3, 1), (4, 1), (3, 2), (4, 2)], a.carne[2])
    a.toque("cuerpo", "frente", [(1, 0), (6, 0), (2, 1), (5, 1), (2, 2), (5, 2)], (240, 250, 250), True)
    a.toque("cuerpo", "frente", [(3, 2), (4, 3)], ORO).toque("cuerpo", "frente", [(3, 4), (3, 6), (3, 8)], (250, 250, 240))
    return a


def peluquinloco():
    a = Actor("peluquinloco", (226, 188, 168))
    morado, pelo = (112, 48, 156), (255, 132, 20)
    p0, p1, p2, p3 = rampa(pelo)
    a.rostro((60, 150, 60), (190, 84, 20), "ancha", "alzado")
    a.toque("cabeza", "frente", [(1, 7), (6, 7)], a.cabeza[0]).toque("cabeza", "frente", [(1, 6), (6, 5)], mezcla(a.piel, (150, 60, 70), 0.5))

    def peluquin(c, x, y, p):
        # ladeado: cae mucho por la derecha del personaje y deja al aire la izquierda
        if c == "arriba":
            if x >= 7 or x == 6 and y < 5:
                return None
            return (p3, p2, p2, p1)[(x + (y > 4)) % 4]
        caida = {"frente": (4, 3, 2, 2, 1, 1, 1, 0), "derecha": (3, 3, 4, 4, 4, 5, 5, 4), "izquierda": (1, 0, 0, 0, 0, 0, 0, 0), "espalda": (1, 1, 2, 2, 3, 3, 4, 4)}.get(c)
        if caida is None or y >= caida[x]:
            return None
        return p3 if y == 0 and x % 3 == 0 else p1 if y == caida[x] - 1 else p2
    a.pinta("cabeza", peluquin, True)
    a.tela("cuerpo", morado).mangas(morado, 11)
    a.piernas(morado, (30, 22, 40), 2)
    verde = (150, 220, 50)
    a.toque("cuerpo", "frente", [(2, 0), (3, 0), (4, 0), (5, 0), (3, 1), (4, 1)], BLANCO)
    a.toque("cuerpo", "frente", [(3, 1), (4, 1), (3, 2), (4, 2), (3, 3), (4, 3), (3, 4), (4, 4), (3, 5)], verde)
    a.toque("cuerpo", "frente", [(4, 2), (4, 4)], por(verde, 0.7))
    a.toque("cuerpo", "frente", [(1, 0), (6, 0), (1, 1), (6, 1), (2, 2), (5, 2), (2, 3), (5, 3), (3, 6), (4, 6)], rampa(morado)[3], True)
    a.toque("cuerpo", "frente", [(4, 7), (4, 9)], ORO, True).toque("cuerpo", "frente", [(1, 3)], verde, True)
    a.pinta("cuerpo brazo_d brazo_i pierna_d pierna_i", lambda c, x, y, p: rampa(morado)[3] if c in LADOS and x == 1 and (y > 6 or "cuerpo" != p) and 0 < y < 9 else None)
    a.tela("brazo_d brazo_i", BLANCO, lambda c, x, y: c in LADOS and y == 10)
    return a


def coronilla():
    a = Actor("coronilla", (232, 176, 140))
    habito, gris, cuerda = (126, 86, 52), (184, 186, 190), (224, 196, 128)
    g0, g1, g2, g3 = rampa(gris)
    a.rostro((90, 100, 110), (170, 170, 174), "sonrisa", "amable")
    a.toque("cabeza", "frente", [(1, 5), (6, 5)], mezcla(a.piel, (230, 110, 100), 0.4))

    def corona(c, x, y, p):
        if c in ("derecha", "izquierda", "espalda"):
            alto = 3 if c == "espalda" or (x < 6 if c == "derecha" else x > 1) else 3
            bajo = 5 if c == "espalda" or (x < 5 if c == "derecha" else x > 2) else 4
            if alto <= y <= bajo:
                return g3 if y == alto and x % 2 else g2 if y < bajo else g1
        if c == "frente" and x in (0, 7) and y in (3, 4):
            return g2
        return None
    a.pinta("cabeza", corona).pinta("cabeza", corona, True)
    a.tela("cuerpo", habito).mangas(habito, 10)
    a.tela("pierna_d pierna_i", habito, caida=False)
    a.tela("pierna_d pierna_i", (150, 96, 60), lambda c, x, y: c == "abajo" or c in LADOS and y == 11)
    a.toque("pierna_d", "frente", [(1, 11), (2, 11)], a.carne[2]).toque("pierna_i", "frente", [(1, 11), (2, 11)], a.carne[2])
    a.tela("pierna_d pierna_i", habito, lambda c, x, y: c in LADOS and y < 10, True, caida=False)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: rampa(habito)[1] if c in LADOS and x == 2 and 2 < y < 10 else None, True)
    a.tela("cuerpo", cuerda, lambda c, x, y: c in LADOS and y == 8, True)
    a.toque("cuerpo", "frente", [(2, 9), (2, 10), (2, 11)], cuerda, True).toque("cuerpo", "frente", [(2, 11)], rampa(cuerda)[1], True)
    a.toque("pierna_d", "frente", [(2, 0), (2, 1), (2, 2)], cuerda, True).toque("pierna_d", "frente", [(2, 2)], rampa(cuerda)[1], True)
    # capucha echada a la espalda
    a.tela("cuerpo", por(habito, 0.86), lambda c, x, y: c == "espalda" and y < 5 and abs(x - 3.5) < 4 - y * 0.6 or c == "arriba" and y < 2 or c in ("derecha", "izquierda") and y < 1, True)
    a.toque("cuerpo", "frente", [(1, 0), (6, 0), (2, 1), (5, 1), (3, 2), (4, 2)], rampa(habito)[0], True)
    a.toque("cuerpo", "frente", [(3, 3), (4, 3), (3, 4), (4, 4)], rampa(habito)[1])
    a.toque("cuerpo", "frente", [(3, 0), (4, 0), (3, 1), (4, 1)], a.carne[1])
    a.tela("brazo_d brazo_i", habito, lambda c, x, y: c in LADOS and 6 <= y < 10, True)
    a.tela("brazo_d brazo_i", cuerda, lambda c, x, y: c in LADOS and y == 9, True)
    return a


def reycalvo():
    a = Actor("reycalvo", (228, 170, 134))
    capa, armino, jubon = (196, 24, 38), (246, 242, 232), (232, 176, 48)
    a.rostro((60, 90, 140), (170, 160, 150), "seria", "recto")
    a.toque("cabeza", "frente", [(2, 5), (3, 5), (4, 5), (5, 5)], (196, 190, 182)).toque("cabeza", "frente", [(2, 7), (3, 7), (4, 7), (5, 7)], (214, 208, 198))
    a.toque("cabeza", "frente", [(2, 6), (5, 6)], (196, 190, 182))
    a.tela("cuerpo", jubon).mangas(capa, 10, armino)
    a.piernas((78, 30, 92), (60, 36, 30), 4, ORO)
    a.toque("cuerpo", "frente", [(3, 3), (4, 3), (3, 4), (4, 4)], (60, 130, 230)).toque("cuerpo", "frente", [(3, 3)], (190, 230, 255))
    a.toque("cuerpo", "frente", [(x, 8) for x in range(8)], rampa((110, 60, 30))[2]).toque("cuerpo", "frente", [(3, 8), (4, 8)], ORO)
    a.tela("cuerpo", capa, lambda c, x, y: c in ("espalda", "arriba") or c in ("derecha", "izquierda") or c == "frente" and x in (0, 7), True, caida=False)
    a.tela("brazo_d brazo_i", capa, lambda c, x, y: c == "espalda" and y < 8, True)
    a.tela("pierna_d pierna_i", capa, lambda c, x, y: c == "espalda" and y < 10 or c == "derecha" and x < 2 and y < 10 or c == "izquierda" and x > 1 and y < 10, True, caida=False)
    pliegue = rampa(capa)[1]
    a.pinta("cuerpo", lambda c, x, y, p: pliegue if c == "espalda" and x in (2, 5) and y > 3 else None, True)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: pliegue if c == "espalda" and x == 1 and y < 10 else rampa(capa)[3] if c == "espalda" and x == 2 and y < 10 else None, True)

    def piel_armino(partes, donde):
        a.pinta(partes, lambda c, x, y, p: None if not donde(c, x, y) else NEGRO if (x * 2 + y * 3 + len(c)) % 7 == 0 else armino if y != 2 else rampa(armino)[1], True)
    piel_armino("cuerpo", lambda c, x, y: c in LADOS and y < 3 and not (c == "frente" and x in (3, 4) and y < 2) or c == "arriba")
    a.toque("cuerpo", "frente", [(0, y) for y in range(3, 12)] + [(7, y) for y in range(3, 12)], armino, True)
    a.toque("cuerpo", "frente", [(0, 5), (7, 5), (0, 9), (7, 9)], NEGRO, True)
    piel_armino("pierna_d pierna_i", lambda c, x, y: y in (8, 9) and (c == "espalda" or c == "derecha" and x < 2 or c == "izquierda" and x > 1))
    piel_armino("brazo_d brazo_i", lambda c, x, y: c == "arriba" or c in LADOS and y < 2)
    a.toque("cuerpo", "frente", [(3, 2), (4, 2)], ORO, True)
    return a


def pulidor():
    a = Actor("pulidor", (190, 130, 94))
    mono, camiseta, trapo = (128, 136, 148), (66, 70, 84), (255, 214, 50)
    a.rostro((60, 42, 30), (44, 32, 28), "sonrisa", "recto")
    s = mezcla(a.piel, (60, 50, 56), 0.3)
    a.toque("cabeza", "frente", [(0, 6), (7, 6), (1, 7), (2, 7), (3, 7), (4, 7), (5, 7), (6, 7)], s)
    a.tela("cuerpo", mono).mangas(camiseta, 5)
    a.piernas(mono, (84, 58, 38), 3, (40, 30, 24))
    a.toque("cuerpo", "frente", [(0, 0), (1, 0), (6, 0), (7, 0), (0, 1), (7, 1), (0, 2), (7, 2), (2, 0), (5, 0), (3, 0), (4, 0)], camiseta)
    a.toque("cuerpo", "frente", [(1, 0), (1, 1), (6, 0), (6, 1)], rampa(mono)[3], True).toque("cuerpo", "frente", [(1, 2), (6, 2)], ORO, True)
    a.toque("cuerpo", "frente", [(x, 4) for x in range(2, 6)], rampa(mono)[0], True).toque("cuerpo", "frente", [(2, 5), (5, 5), (2, 6), (5, 6), (3, 6), (4, 6)], rampa(mono)[1], True)
    a.tela("cuerpo", por(mono, 0.6), lambda c, x, y: c in LADOS and y == 8)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: rampa(mono)[1] if c == "frente" and y in (5, 6) else None, True)
    # trapo sobre el hombro derecho, colgando por delante y por detrás
    r = rampa(trapo)
    a.pinta("cuerpo", lambda c, x, y, p: r[3] if c == "arriba" and x < 3 else r[2 if y % 3 else 1] if c == "frente" and x < 3 and y < 6 and not (y == 5 and x == 1)
            else r[2] if c == "espalda" and x > 4 and y < 4 else r[1] if c == "derecha" and y < 2 else None, True)
    a.toque("cuerpo", "frente", [(1, 1), (1, 2), (1, 3)], (236, 160, 30), True)
    a.tela("brazo_d", trapo, lambda c, x, y: c == "arriba" or c in LADOS and y < 2, True)
    return a


def ceropelos():
    a = Actor("ceropelos", (236, 202, 184))
    negro = (38, 38, 48)
    a.rostro((40, 170, 236), (30, 22, 24), "seria", "bravo")
    a.toque("cabeza", "frente", [(1, 5), (2, 5), (5, 5), (6, 5)], mezcla(a.piel, (96, 60, 100), 0.45))
    a.toque("cabeza", "frente", [(1, 4), (6, 4)], (255, 255, 255))
    a.tela("cuerpo", negro).mangas(negro, 11)
    a.piernas((74, 78, 90), (236, 236, 232), 2, (120, 120, 130))
    # capucha bajada: bulto en la espalda y cuello alrededor
    a.tela("cuerpo", (76, 76, 96), lambda c, x, y: c == "espalda" and y < 6 and abs(x - 3.5) < 4.2 - y * 0.55 or c == "arriba" or c in ("derecha", "izquierda") and y < 2 or c == "frente" and (y == 0 and x not in (3, 4) or y == 1 and x in (0, 1, 6, 7)), True)
    a.pinta("cuerpo", lambda c, x, y, p: (16, 16, 24) if c == "espalda" and 2 <= x <= 5 and y in (1, 2) else (112, 112, 136) if c == "espalda" and (y == 0 or y == 3 and 1 <= x <= 6) else None, True)
    a.toque("cuerpo", "frente", [(2, 1), (2, 2), (2, 3), (5, 1), (5, 2), (5, 3)], (226, 226, 232), True)
    a.toque("cuerpo", "frente", [(2, 4), (5, 4)], (150, 150, 164), True)
    a.toque("cuerpo", "frente", [(x, 7) for x in range(1, 7)] + [(1, 8), (6, 8), (0, 9), (7, 9)], (20, 20, 26))
    a.tela("cuerpo", (60, 60, 74), lambda c, x, y: c in LADOS and y == 11)
    a.tela("brazo_d brazo_i", (60, 60, 74), lambda c, x, y: c in LADOS and y == 10, True)
    return a


def reluciente():
    a = Actor("reluciente", (222, 162, 122))
    verde = (12, 150, 100)
    a.rostro((40, 130, 90), (90, 50, 36), "labios", "mujer", mujer=True, labio=(190, 40, 60))
    a.toque("cabeza", "frente", [(1, 5), (6, 5)], mezcla(a.piel, (232, 100, 104), 0.35))
    for cara, xs in (("derecha", (3, 4)), ("izquierda", (3, 4))):
        a.toque("cabeza", cara, [(3, 5), (4, 5)], ORO, True).toque("cabeza", cara, [(3, 6), (4, 6), (3, 7)], (255, 220, 104), True)
    a.toque("cabeza", "frente", [(0, 5), (7, 5), (0, 6), (7, 6)], ORO, True).toque("cabeza", "frente", [(0, 6), (7, 6)], (255, 232, 130), True)
    # vestido sin mangas, escote y falda hasta los tobillos
    a.tela("cuerpo", verde, lambda c, x, y: c != "arriba" and (y >= 3 or y >= 2 and c == "frente" and x not in (3, 4) or y >= 1 and c == "frente" and x in (1, 6)), caida=False)
    a.toque("cuerpo", "frente", [(1, 0), (6, 0)], verde).toque("cuerpo", "espalda", [(1, 0), (1, 1), (1, 2), (6, 0), (6, 1), (6, 2)], verde)
    a.toque("cuerpo", "frente", [(2, 1), (5, 1), (3, 2), (4, 2)], ORO, True).toque("cuerpo", "frente", [(3, 3), (4, 3)], (110, 240, 180), True)
    a.tela("cuerpo", ORO, lambda c, x, y: c in LADOS and y == 7, True)
    a.toque("cuerpo", "frente", [(2, 4), (2, 5), (5, 9), (5, 10)], rampa(verde)[3])
    a.tela("pierna_d pierna_i", verde, caida=False)
    a.tela("pierna_d pierna_i", verde, lambda c, x, y: c in LADOS and y < 11, True, caida=False)
    a.pinta("pierna_d pierna_i", lambda c, x, y, p: rampa(verde)[1] if c in ("frente", "espalda") and x == (2 if p == "pierna_d" else 1) and y > 1 and y < 11
            else rampa(verde)[3] if c in ("frente", "espalda") and x == (1 if p == "pierna_d" else 2) and 1 < y < 9 else None, True)
    a.tela("pierna_d pierna_i", ORO, lambda c, x, y: c in LADOS and y == 10, True)
    a.tela("pierna_d pierna_i", ORO2, lambda c, x, y: c == "abajo" or c in LADOS and y == 11)
    a.tela("brazo_d brazo_i", ORO, lambda c, x, y: c in LADOS and y == 8, True)
    return a


def alopecia():
    a = Actor("alopecia", (150, 98, 68))
    vaquero, camiseta = (78, 134, 196), (244, 236, 224)
    a.rostro((66, 38, 22), (40, 24, 18), "labios", "mujer", mujer=True, labio=(232, 36, 92))
    a.tela("cuerpo", vaquero).mangas(vaquero, 11)
    a.piernas((48, 56, 84), (236, 70, 90), 2, (246, 246, 240))
    a.toque("cuerpo", "frente", [(x, y) for x in range(2, 6) for y in range(0, 10)], camiseta)
    a.toque("cuerpo", "frente", [(3, 0), (4, 0)], a.carne[1])
    a.toque("cuerpo", "frente", [(3, 3), (4, 3), (2, 4), (5, 4), (3, 4), (4, 4), (3, 5), (4, 5)], (232, 36, 92)).toque("cuerpo", "frente", [(3, 3), (4, 3)], camiseta).toque("cuerpo", "frente", [(2, 3), (5, 3)], (232, 36, 92))
    a.tela("cuerpo", vaquero, lambda c, x, y: c != "abajo" and (c != "frente" or x in (0, 1, 6, 7)) and y < 10, True)
    pesp = (232, 190, 110)
    a.toque("cuerpo", "frente", [(2, 0), (5, 0), (1, 1), (6, 1)], rampa(vaquero)[3], True)
    a.toque("cuerpo", "frente", [(0, 4), (1, 4), (6, 4), (7, 4)], rampa(vaquero)[0], True).toque("cuerpo", "frente", [(1, 5), (6, 5), (1, 7), (1, 9)], pesp, True)
    a.toque("cuerpo", "espalda", [(x, 2) for x in range(1, 7)], rampa(vaquero)[1], True).toque("cuerpo", "espalda", [(2, 3), (5, 3), (2, 6), (5, 6)], rampa(vaquero)[1], True)
    a.tela("brazo_d brazo_i", rampa(vaquero)[3], lambda c, x, y: c in LADOS and y == 9, True)
    a.toque("cabeza", "derecha", [(3, 5)], (240, 240, 250), True).toque("cabeza", "izquierda", [(4, 5)], (240, 240, 250), True)
    return a


def calvinator():
    a = Actor("calvinator", (214, 158, 118))
    cuero = (32, 30, 36)
    a.rostro((60, 40, 30), (52, 36, 28), "seria", "bravo")
    a.toque("cabeza", "frente", [(x, 6) for x in (2, 5)], mezcla(a.piel, (60, 40, 40), 0.25))
    a.toque("cabeza", "frente", [(1, 7), (2, 7), (5, 7), (6, 7), (3, 7), (4, 7)], mezcla(a.piel, (60, 50, 56), 0.3))
    lente, montura = (14, 16, 24), (70, 74, 88)
    a.toque("cabeza", "frente", [(x, 3) for x in range(0, 8)], montura, True)
    a.toque("cabeza", "frente", [(x, y) for x in (0, 1, 2, 5, 6, 7) for y in (4,)], lente, True).toque("cabeza", "frente", [(1, 5), (2, 5), (5, 5), (6, 5)], lente, True)
    a.toque("cabeza", "frente", [(1, 4), (5, 4)], (214, 236, 255), True).toque("cabeza", "frente", [(2, 5), (6, 5)], (70, 84, 120), True)
    a.toque("cabeza", "derecha", [(x, 3) for x in range(3, 8)], montura, True).toque("cabeza", "izquierda", [(x, 3) for x in range(0, 5)], montura, True)
    a.tela("cuerpo", cuero).mangas(cuero, 11)
    a.piernas((58, 90, 140), (26, 22, 24), 4)
    a.toque("cuerpo", "frente", [(x, y) for x in (3, 4) for y in range(0, 9)] + [(2, 0), (5, 0), (2, 1), (5, 1)], (232, 232, 228))
    a.toque("cuerpo", "frente", [(3, 0), (4, 0)], a.carne[1])
    brillo = (104, 102, 122)
    a.toque("cuerpo", "frente", [(1, 0), (1, 1), (2, 2), (6, 0), (6, 1), (5, 2)], brillo, True)
    a.toque("cuerpo", "frente", [(0, 1), (0, 2), (7, 1), (7, 2)], (62, 60, 74), True)
    a.toque("cuerpo", "frente", [(2, y) for y in range(3, 10)], (196, 200, 214), True).toque("cuerpo", "frente", [(5, 6), (6, 5)], (196, 200, 214), True)
    a.tela("cuerpo", (16, 14, 18), lambda c, x, y: c in LADOS and y == 9)
    a.toque("cuerpo", "frente", [(3, 9), (4, 9)], (210, 214, 226), True)
    a.pinta("brazo_d brazo_i", lambda c, x, y, p: brillo if c == "frente" and x == 1 and 1 <= y <= 4 else (196, 200, 214) if c in LADOS and y == 9 and x % 2 == 0 else None, True)
    a.tela("brazo_d brazo_i", (50, 48, 58), lambda c, x, y: c == "arriba" or c in LADOS and y == 0, True)
    a.toque("cuerpo", "espalda", [(x, 2) for x in range(0, 8)], (62, 60, 74)).toque("cuerpo", "espalda", [(3, 4), (4, 4), (2, 5), (5, 5), (3, 6), (4, 6)], (190, 192, 204))
    return a


REPARTO = (doncalvo, calvorota, boladebillar, sinpelo, alopecio, calvabrillante, peluquinloco, coronilla, reycalvo, pulidor, ceropelos, reluciente, alopecia, calvinator)


# --- Lámina ------------------------------------------------------------------------------------------

SITIOS = {"cabeza": (-4, 32), "cuerpo": (-4, 24), "brazo_d": (-8, 24), "brazo_i": (4, 24), "pierna_d": (-4, 12), "pierna_i": (0, 12)}
SOMBRA = {"arriba": 1.0, "abajo": 0.55, "frente": 0.94, "espalda": 0.94, "derecha": 0.78, "izquierda": 0.78}


def figura(im, lienzo, giro, alza, escala, centro):
    m = vista(giro, alza)
    px = im.load()
    for parte, (x0, alto) in SITIOS.items():
        u, v, w, h, d = PARTES[parte]
        for capa, (bu, bv) in enumerate(((u, v), ENCIMA[parte])):
            infla = 0 if not capa else 0.5 if parte == "cabeza" else 0.25
            sx, sy, sz = (w + 2 * infla) / w, (h + 2 * infla) / h, (d + 2 * infla) / d
            X, Y, Z = x0 - infla, alto + infla, -(d / 2 + infla)
            W, D, H = w + 2 * infla, d + 2 * infla, h + 2 * infla
            caras = (("arriba", bu + d, bv, (X, Y, Z), (sx, 0, 0), (0, 0, sz)), ("abajo", bu + d + w, bv, (X, Y - H, Z), (sx, 0, 0), (0, 0, sz)),
                     ("derecha", bu, bv + d, (X, Y, Z), (0, 0, sz), (0, -sy, 0)), ("frente", bu + d, bv + d, (X, Y, Z + D), (sx, 0, 0), (0, -sy, 0)),
                     ("izquierda", bu + d + w, bv + d, (X + W, Y, Z + D), (0, 0, -sz), (0, -sy, 0)), ("espalda", bu + 2 * d + w, bv + d, (X + W, Y, Z), (-sx, 0, 0), (0, -sy, 0)))
            for cara, tx, ty, o, du, dv in caras:
                an, al = medida(parte, cara)
                o, du, dv = (m @ o) * escala, (m @ du) * escala, (m @ dv) * escala
                o[:2] += centro
                for i in range(an):
                    for j in range(al):
                        c = px[tx + i, ty + j]
                        if c[3]:
                            lienzo.quad(o + i * du + j * dv, du, dv, [k * SOMBRA[cara] for k in c[:3]])


def lamina(actores):
    cols, cw, ch, s = 5, 760, 640, 2
    filas = (len(actores) + cols - 1) // cols
    hoja = Image.new("RGB", (cols * cw // s, filas * ch // s), (86, 112, 146))
    for n, a in enumerate(actores):
        l = Lienzo(cw, ch, (86, 112, 146))
        figura(a.im, l, 28, 16, 16, (210, 572))
        figura(a.im, l, 208, 16, 16, (555, 572))
        celda = l.imagen(s)
        ImageDraw.Draw(celda).text((8, 6), a.nombre, fill=(255, 255, 255))
        hoja.paste(celda, ((n % cols) * cw // s, (n // cols) * ch // s))
    hoja.save(LAMINA)


if __name__ == "__main__":
    actores = [f() for f in REPARTO]
    for a in actores:
        a.guardar()
    lamina(actores)
    print(len(actores), "skins en", SALIDA)
