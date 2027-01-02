#!/usr/bin/env python3
"""Aspecto de los vecinos de mod/.../calvoscraft/vecinos.json: su ropa (64x64, modelo ancho) y lo que llevan en la cabeza, en volumen."""
import math

from PIL import Image

from modelador import RES, Modelo, azar, liso, mezcla, por

CUERO, NEGRO, BLANCO, METAL, ORO = (120, 78, 48), (32, 32, 40), (244, 244, 240), (150, 158, 172), (250, 204, 84)
PARTES = {"cabeza": (0, 0, 8, 8, 8), "cuerpo": (16, 16, 8, 12, 4), "brazo_d": (40, 16, 4, 12, 4), "brazo_i": (32, 48, 4, 12, 4), "pierna_d": (0, 16, 4, 12, 4), "pierna_i": (16, 48, 4, 12, 4)}
ENCIMA = {"cabeza": (32, 0), "cuerpo": (16, 32), "brazo_d": (40, 32), "brazo_i": (48, 48), "pierna_d": (0, 32), "pierna_i": (0, 48)}


class Traje:
    """Una skin que se pinta por partes: f(cara, x, y) da el color, o None para dejarlo como está."""

    def __init__(self, nombre, piel):
        self.nombre, self.piel = nombre, piel
        self.im = Image.new("RGBA", (64, 64))
        for parte in PARTES:
            self.pinta(parte, lambda cara, x, y: piel)

    def punto(self, x, y, c, grano=0.03):
        k = 1 + (azar(self.nombre, x, y) - 0.5) * 2 * grano
        self.im.putpixel((x, y), tuple(max(0, min(255, round(v * k))) for v in c) + (255,))

    def pinta(self, partes, f, encima=False):
        for parte in partes.split():
            u, v, w, h, d = PARTES[parte]
            if encima:
                u, v = ENCIMA[parte]
            for cara, x0, y0, an, al, k in (
                ("arriba", u + d, v, w, d, 1.05), ("abajo", u + d + w, v, w, d, 0.8), ("derecha", u, v + d, d, h, 0.95),
                ("frente", u + d, v + d, w, h, 1), ("izquierda", u + d + w, v + d, d, h, 0.95), ("espalda", u + 2 * d + w, v + d, w, h, 0.97),
            ):
                for x in range(an):
                    for y in range(al):
                        c = f(cara, x, y)
                        if c is not None:
                            self.punto(x0 + x, y0 + y, por(c, k * (1 - 0.012 * y)))
        return self

    def ropa(self, color, mangas=12, pantalon=(60, 64, 90), zapato=NEGRO, cuello=None):
        self.pinta("cuerpo", lambda c, x, y: por(color, 0.9) if c == "frente" and x in (0, 7) else color)
        self.pinta("brazo_d brazo_i", lambda c, x, y: None if c == "abajo" or c != "arriba" and y >= mangas else por(color, 0.85 if y == mangas - 1 and c != "arriba" else 1))
        self.pinta("pierna_d pierna_i", lambda c, x, y: zapato if c == "abajo" or c != "arriba" and y >= 10 else por(pantalon, 0.88 if c == "frente" and x == 0 else 1))
        if cuello:
            self.pinta("cuerpo", lambda c, x, y: cuello if c == "frente" and (y == 0 and 2 <= x <= 5 or y == 1 and x in (2, 5)) else self.piel if c == "frente" and y == 0 and x in (3, 4) else None)
        return self

    def cara(self, ojos=(70, 100, 150), cejas=(90, 60, 44), boca="sonrisa", colorete=None, brillo=1):
        p = lambda x, y, c: self.punto(8 + x, 8 + y, c, 0.01)
        for x in (1, 2, 5, 6):
            p(x, 2, mezcla(self.piel, cejas, 0.85))
        for x, c in ((1, BLANCO), (2, ojos), (5, ojos), (6, BLANCO)):
            p(x, 4, c)
            p(x, 3, por(c, 0.95 if c == BLANCO else 0.7))
        for x in (3, 4):
            p(x, 5, por(self.piel, 0.86))
        labio = mezcla(self.piel, (190, 80, 80), 0.42)
        if boca == "sonrisa":
            for x in (3, 4):
                p(x, 6, labio)
            p(2, 6, por(labio, 0.9)), p(5, 6, por(labio, 0.9))
        elif boca == "seria":
            for x in (3, 4, 5):
                p(x, 6, labio)
        elif boca == "labios":
            for x in (2, 3, 4, 5):
                p(x, 6, mezcla(self.piel, (224, 70, 104), 0.7))
        if colorete:
            p(1, 5, mezcla(self.piel, colorete, 0.5)), p(6, 5, mezcla(self.piel, colorete, 0.5))
        for x, y, f in ((2, 2, .8), (3, 2, .9), (2, 3, .7), (3, 1, .5), (5, 5, .3)):  # brillo de la calva
            self.punto(8 + x, y, mezcla(self.piel, (255, 255, 250), f * brillo), 0.01)
        return self

    def arrugas(self):
        for x, y in ((1, 5), (6, 5), (2, 1), (3, 1), (4, 1), (5, 1)):
            self.punto(8 + x, 8 + y, por(self.piel, 0.88), 0.01)
        return self

    def barba(self, c, forma="barba"):
        def f(cara, x, y):
            if cara == "frente":
                if forma == "perilla":
                    return c if x in (3, 4) and y == 7 else None
                if forma == "bigote":
                    return c if y == 5 and 2 <= x <= 5 else None
                return c if y == 7 or y == 6 and x not in (3, 4) or y == 5 and x in (0, 7, 2, 5) else None
            if forma == "barba" and cara in ("derecha", "izquierda"):
                cerca = x >= 5 if cara == "derecha" else x <= 2
                return c if cerca and y >= 5 else None
            return c if forma == "barba" and cara == "abajo" and y >= 5 else None
        self.pinta("cabeza", f, encima=forma == "barba")
        return self

    def gafas(self, montura, cristal):
        def f(cara, x, y):
            if cara == "frente" and y == 4:
                return cristal if x in (1, 2, 5, 6) else montura
            return montura if cara == "derecha" and y == 4 and x > 3 or cara == "izquierda" and y == 4 and x < 4 else None
        return self.pinta("cabeza", f, encima=True)

    def delantal(self, c, borde=None, peto=True):
        self.pinta("cuerpo", lambda cara, x, y: (borde if borde and (y == 2 or x in (1, 6)) and y < 11 else c) if cara == "frente" and 1 <= x <= 6 and y >= (2 if peto else 6) else por(c, 0.9) if cara != "arriba" and cara != "abajo" and y == 7 else None, True)
        return self.pinta("pierna_d pierna_i", lambda cara, x, y: por(c, 0.95) if cara == "frente" and y < 5 else None, True)

    def chaleco(self, c, bolsillo=None):
        return self.pinta("cuerpo", lambda cara, x, y: None if cara in ("arriba", "abajo") or cara == "frente" and x in (3, 4) else bolsillo if bolsillo and cara == "frente" and y in (4, 8) and x in (1, 2, 5, 6) else c, True)

    def guardar(self):
        f = RES / f"textures/entity/vecino_{self.nombre}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        self.im.save(f, optimize=True)


# --- Trajes -----------------------------------------------------------------------------------------

def trajes():
    t = Traje("paco", (240, 196, 164)).ropa((246, 200, 74), 5, (44, 56, 92), (240, 240, 240), BLANCO).cara(brillo=1.25)
    t.pinta("cuerpo", lambda c, x, y: (120, 200, 235) if c == "frente" and x in (1, 2) and y < 7 or c == "espalda" and x in (5, 6) and y < 5 or c == "arriba" and x in (1, 2) else None, True)  # gamuza al hombro
    t.pinta("cuerpo", lambda c, x, y: CUERO if y == 11 and c not in ("arriba", "abajo") else None).guardar()

    t = Traje("maruja", (246, 208, 184)).ropa((244, 130, 178), 9, (70, 60, 84), (214, 60, 110)).cara((70, 130, 90), (150, 70, 60), "labios", (250, 120, 130))
    t.pinta("cuerpo", lambda c, x, y: BLANCO if c == "frente" and (x == 4 or y in (0, 1) and x in (2, 5)) else (250, 214, 90) if c == "frente" and (x, y) in ((1, 8), (2, 8), (1, 9), (6, 8)) else None)
    for x in (1, 6):
        t.punto(8 + x, 11, (150, 120, 220))
    t.guardar()

    t = Traje("anselmo", (232, 186, 154)).ropa(BLANCO, 12, (104, 100, 96), (70, 48, 34)).cara((90, 110, 130), (226, 226, 226), "seria").arrugas().barba((232, 232, 232), "bigote")
    t.chaleco((142, 104, 66), (112, 80, 50)).pinta("brazo_d brazo_i", lambda c, x, y: (142, 104, 66) if c != "abajo" and y < 10 else None).guardar()

    t = Traje("chema", (214, 160, 118)).ropa((58, 104, 176), 12, (40, 54, 88), NEGRO, (250, 214, 90)).cara((80, 60, 40), (50, 36, 28)).barba((120, 88, 66), "perilla")
    correa = lambda c, x, y: CUERO if c == "frente" and abs(x - y * 0.75) < 0.9 or c == "espalda" and abs(7 - x - y * 0.75) < 0.9 or c == "izquierda" and y > 7 else None
    t.pinta("cuerpo", correa, True).pinta("cuerpo", lambda c, x, y: (250, 214, 90) if c not in ("arriba", "abajo") and y == 6 else None).guardar()

    t = Traje("lucia", (142, 92, 62)).ropa((46, 38, 92), 12, (30, 28, 56), (120, 90, 200)).cara((60, 40, 30), (40, 26, 20), "sonrisa", (180, 80, 80))
    t.pinta("cuerpo brazo_d brazo_i", lambda c, x, y: (255, 240, 170) if azar("lucia", c, x, y) > 0.93 else (170, 150, 240) if azar("l2", c, x, y) > 0.95 else None)
    t.gafas((240, 240, 250), (170, 220, 250)).guardar()

    t = Traje("tono", (238, 192, 160)).ropa(BLANCO, 10, (36, 36, 44), NEGRO).cara((70, 50, 40), (50, 34, 26)).delantal((46, 44, 54), (232, 163, 92))
    t.pinta("cuerpo", lambda c, x, y: (206, 50, 60) if c == "frente" and y == 0 and 2 <= x <= 5 else None, True).guardar()

    t = Traje("remedios", (226, 172, 132)).ropa((250, 214, 96), 6, (84, 130, 70), (110, 80, 54)).cara((70, 120, 60), (110, 70, 50), "sonrisa", (240, 120, 100))
    t.pinta("cuerpo brazo_d brazo_i", lambda c, x, y: (236, 170, 70) if (x % 3 == 0 or y % 3 == 0) and c != "abajo" and (c == "arriba" or y < 6) else None)
    t.pinta("cuerpo", lambda c, x, y: (84, 130, 70) if c != "arriba" and (y >= 5 or c in ("frente", "espalda") and x in (1, 6)) else None)
    t.pinta("cuerpo", lambda c, x, y: (70, 110, 60) if c == "frente" and 2 <= x <= 5 and 6 <= y <= 8 else ORO if c == "frente" and (x, y) in ((1, 5), (6, 5)) else None).guardar()

    t = Traje("iker", (198, 132, 92)).ropa((230, 70, 56), 0, (40, 40, 52), BLANCO).cara((60, 90, 60), (50, 34, 26))
    t.pinta("cuerpo", lambda c, x, y: t.piel if c in ("frente", "espalda") and (y < 2 and 2 <= x <= 5) else BLANCO if c in ("derecha", "izquierda") and x in (1, 2) else None)
    t.pinta("pierna_d pierna_i", lambda c, x, y: t.piel if c not in ("arriba", "abajo") and 5 <= y < 9 else BLANCO if y == 9 and c != "arriba" else None)
    t.pinta("brazo_d brazo_i", lambda c, x, y: BLANCO if c not in ("arriba", "abajo") and y in (8, 9) else None, True).guardar()

    t = Traje("berto", (240, 204, 178)).ropa((150, 140, 116), 12, (70, 70, 66), (60, 44, 34)).cara((90, 140, 110), (120, 90, 60), "seria")
    for x in (1, 2, 5, 6):
        t.punto(8 + x, 13, mezcla(t.piel, (120, 90, 140), 0.4))
    t.pinta("cuerpo", lambda c, x, y: (120, 110, 88) if c == "frente" and (x in (3, 4) and y > 2 or y == 6) else (206, 60, 60) if c == "frente" and y in (0, 1, 2) and x in (3, 4) else None)
    t.pinta("pierna_d pierna_i", lambda c, x, y: (150, 140, 116) if c not in ("arriba", "abajo") and y < 6 else None, True).guardar()

    t = Traje("nuria", (232, 182, 148)).ropa((236, 124, 44), 12, (236, 124, 44), (60, 50, 44)).cara((80, 110, 150), (120, 60, 40), "sonrisa")
    franja = lambda c, x, y: (240, 244, 200) if c not in ("arriba", "abajo") and y in (6, 7) else None
    t.pinta("cuerpo brazo_d brazo_i pierna_d pierna_i", franja).pinta("cuerpo", lambda c, x, y: NEGRO if c == "frente" and x in (3, 4) and y < 6 and x == 3 else CUERO if c != "arriba" and y == 10 else None)
    for x, y in ((5, 5), (6, 5), (6, 6)):
        t.punto(8 + x, 8 + y, mezcla(t.piel, NEGRO, 0.55))
    t.guardar()

    t = Traje("fermin", (222, 166, 128)).ropa((62, 142, 150), 12, (108, 98, 76), (52, 70, 60)).cara((80, 120, 160), (190, 190, 186), "seria").arrugas().barba((206, 206, 200))
    t.chaleco((196, 176, 132), (166, 146, 104)).pinta("pierna_d pierna_i", lambda c, x, y: (52, 70, 60) if c != "arriba" and y >= 6 else None).guardar()

    t = Traje("candela", (250, 216, 192)).ropa((250, 248, 240), 8, (150, 120, 96), (240, 230, 220)).cara((120, 80, 50), (170, 110, 70), "sonrisa", (250, 140, 130)).delantal((232, 178, 96), (206, 140, 62))
    for x, y in ((7, 6), (6, 7), (1, 1)):
        t.punto(8 + x, 8 + y, BLANCO)
    t.pinta("cuerpo", lambda c, x, y: (120, 90, 60) if c == "frente" and x in (2, 5) and y in (0, 1) else None).guardar()

    t = Traje("gus", (112, 70, 48)).ropa(BLANCO, 12, (36, 36, 44), (210, 60, 130)).cara((40, 28, 20), (24, 18, 16), "sonrisa").barba((24, 18, 16), "perilla")
    t.pinta("cuerpo brazo_d brazo_i", lambda c, x, y: (40, 44, 70) if c not in ("arriba", "abajo") and y % 3 == 1 else None)
    t.pinta("cuerpo", lambda c, x, y: (224, 70, 150) if c not in ("abajo",) and (c == "arriba" or y in (0, 1)) or c == "frente" and x in (5, 6) and y < 7 else None, True)
    t.gafas((30, 28, 40), (90, 60, 130)).guardar()

    t = Traje("vito", (222, 166, 124)).ropa((250, 248, 240), 8, (52, 56, 70), NEGRO).cara((70, 48, 34), (40, 28, 22), "sonrisa", (236, 120, 100)).delantal((206, 48, 48), (250, 240, 226))
    t.pinta("cuerpo", lambda c, x, y: (60, 140, 76) if c not in ("abajo",) and (c == "arriba" or y == 0) or c == "frente" and (x, y) in ((3, 1), (4, 1), (4, 2)) else None, True)  # pañuelo al cuello
    for x, y in ((3, 5), (5, 8), (2, 9)):  # harina y tomate
        t.pinta("cuerpo", lambda c, i, j, x=x, y=y: (250, 236, 214) if c == "frente" and (i, j) == (x, y) else None, True)
    t.guardar()

    t = Traje("lola", (236, 188, 156)).ropa((250, 204, 92), 7, (44, 60, 104), (232, 90, 70), None).cara((52, 124, 120), (60, 40, 84), "labios", (240, 130, 120))
    t.chaleco((52, 88, 150), (38, 66, 118)).pinta("cuerpo", lambda c, x, y: (232, 90, 70) if c == "frente" and (x, y) in ((1, 2), (2, 2), (1, 3)) else (250, 250, 244) if c == "frente" and (x, y) == (6, 2) else None, True)  # chapas
    t.pinta("cuerpo", lambda c, x, y: (246, 250, 248) if c == "espalda" and (x, y) in ((3, 3), (4, 3), (5, 3), (3, 4), (5, 4), (3, 5), (5, 5), (3, 6), (5, 6), (2, 7), (3, 7), (4, 7), (5, 7), (2, 8), (4, 8)) else None, True)  # una corchea a la espalda
    t.pinta("brazo_d brazo_i", lambda c, x, y: (232, 90, 70) if c not in ("arriba", "abajo") and y == 9 else None, True).guardar()

    t = Traje("roque", (226, 176, 142)).ropa((200, 190, 168), 6, (60, 68, 86), (46, 36, 32)).cara((84, 104, 124), (74, 54, 44), "seria", (226, 120, 96)).barba((92, 66, 52))
    t.delantal((110, 70, 40), (78, 48, 28)).pinta("cuerpo", lambda c, x, y: METAL if c == "frente" and (x, y) in ((1, 2), (6, 2)) else (58, 36, 24) if c == "frente" and y == 7 and x in (2, 3, 4, 5) else None, True)
    t.pinta("cuerpo", lambda c, x, y: (78, 48, 28) if c == "espalda" and abs(x - 3.5) == abs(y - 3.5) and y < 7 else None, True)  # las correas, cruzadas
    t.pinta("brazo_d brazo_i", lambda c, x, y: (78, 48, 28) if c not in ("arriba", "abajo") and y == 8 else (128, 84, 48) if c == "abajo" or c != "arriba" and y > 8 else None, True)  # guantes de cuero
    for x, y in ((2, 9), (5, 10), (4, 5)):  # hollín
        t.pinta("cuerpo", lambda c, i, j, x=x, y=y: (62, 42, 32) if c == "frente" and (i, j) == (x, y) else None, True)
    t.guardar()

    t = Traje("pura", (242, 204, 182)).ropa((190, 160, 220), 12, (120, 84, 130), (90, 60, 70)).cara((110, 130, 160), (232, 232, 236), "sonrisa", (250, 150, 150)).arrugas().gafas(ORO, (214, 236, 250))
    t.pinta("cuerpo", lambda c, x, y: (250, 240, 236) if c == "frente" and x in (3, 4) else ORO if c == "frente" and x == 5 and y % 3 == 1 else None)
    t.pinta("pierna_d pierna_i", lambda c, x, y: (134, 96, 146) if c not in ("arriba", "abajo") and y < 9 and not (x + y) % 4 else (120, 84, 130) if c not in ("arriba", "abajo") and y < 9 else None, True).guardar()

    t = Traje("casilda", (244, 202, 174)).ropa((140, 50, 54), 7, (58, 50, 48), (44, 34, 30)).cara((70, 130, 96), (156, 70, 36), "sonrisa", (240, 120, 104))
    t.pinta("brazo_d brazo_i", lambda c, x, y: CUERO if c not in ("arriba", "abajo") and y in (9, 10) else METAL if c == "frente" and y == 8 and x in (1, 2) else None, True)  # muñequeras
    t.delantal((104, 72, 48), (74, 50, 34)).pinta("cuerpo", lambda c, x, y: ORO if c == "frente" and (x, y) in ((1, 2), (6, 2)) else METAL if c == "frente" and x in (3, 4) and y == 7 else None, True)
    for x, y in ((1, 5), (6, 5), (5, 6)):  # pecas, y una mancha de hollín
        t.punto(8 + x, 8 + y, mezcla(t.piel, (170, 90, 60), 0.4) if y == 5 else mezcla(t.piel, NEGRO, 0.35))
    t.guardar()

    t = Traje("amparo", (232, 184, 150)).ropa((46, 130, 112), 12, (44, 52, 64), (150, 44, 60)).cara((96, 70, 44), (70, 44, 34), "labios", (240, 130, 120))
    t.pinta("cuerpo", lambda c, x, y: BLANCO if c == "frente" and y < 6 - abs(2 * x - 7) and 2 <= x <= 5 else None)  # la blusa, entre las solapas
    t.pinta("cuerpo", lambda c, x, y: (34, 104, 90) if c == "frente" and y < 7 and abs(2 * x - 7) in (6 - y, 7 - y) else ORO if c == "frente" and (x, y) in ((3, 7), (3, 9)) else (230, 184, 76) if c == "frente" and (x, y) == (6, 3) else None, True)
    t.pinta("brazo_d brazo_i", lambda c, x, y: BLANCO if c not in ("arriba", "abajo") and y == 9 else None, True).guardar()

    # La de la barra del Casino: camisa remangada de lunares, mandil negro y el paño al hombro.
    t = Traje("manoli", (230, 180, 146)).ropa((196, 40, 74), 7, (38, 36, 48), (28, 26, 32)).cara((74, 50, 34), (54, 32, 28), "labios", (240, 124, 110)).delantal((40, 40, 52), (232, 184, 80))
    t.pinta("cuerpo brazo_d brazo_i", lambda c, x, y: (250, 240, 232) if c not in ("arriba", "abajo") and y < 7 and (x + 2 * (y // 2 % 2)) % 4 == 1 and y % 2 == 0 else None)
    t.pinta("cuerpo", lambda c, x, y: (244, 244, 240) if c == "frente" and x == 6 and y < 6 or c == "espalda" and x == 1 and y < 5 or c == "arriba" and x == 6 else (120, 170, 220) if c == "frente" and x == 6 and y == 6 else None, True)
    t.pinta("cuerpo", lambda c, x, y: (222, 226, 232) if c == "frente" and (x, y) in ((2, 8), (2, 9)) else None, True).guardar()  # el abridor

    # Inventor de armas: mandil de cuero con quemaduras, guantes gruesos y hollín en la cara.
    t = Traje("fausto", (238, 192, 160)).ropa((214, 158, 62), 8, (62, 66, 92), (44, 34, 30)).cara((70, 160, 150), (226, 226, 230), "sonrisa", (240, 130, 104)).delantal((92, 62, 46), (66, 44, 34)).barba((226, 226, 230), "perilla")
    t.pinta("brazo_d brazo_i", lambda c, x, y: (58, 48, 52) if c == "abajo" or c != "arriba" and y >= 8 else (222, 120, 48) if c != "arriba" and y == 7 else None, True)
    quemado = {(2, 5), (3, 5), (2, 6), (5, 8), (5, 9), (6, 9)}
    t.pinta("cuerpo", lambda c, x, y: (34, 26, 26) if c == "frente" and (x, y) in quemado else (240, 140, 50) if c == "frente" and (x, y) in ((4, 6), (4, 9)) else METAL if c == "frente" and (x, y) in ((5, 3), (6, 3)) else (90, 226, 220) if c == "frente" and (x, y) == (6, 2) else None, True)
    for x, y in ((0, 5), (1, 5), (1, 6), (6, 6), (7, 3)):
        t.punto(8 + x, 8 + y, mezcla(t.piel, NEGRO, 0.45))
    t.guardar()

    # Los crupieres del Casino: chaleco con botones dorados, camisa blanca con manguitos y pajarita. Rita y Carmela son gemelas: cambian el color y la flor.
    def crupier(nombre, piel, chaleco, pajarita):
        t = Traje(nombre, piel).ropa((250, 248, 242), 12, (30, 30, 38), (24, 22, 28))
        escote = lambda c, x, y: c == "frente" and (x in (3, 4) and y < 5 or x in (2, 5) and y < 2)
        t.pinta("cuerpo", lambda c, x, y: pajarita if c == "frente" and y == 1 and 2 <= x <= 5 else None)
        t.pinta("cuerpo", lambda c, x, y: None if c in ("arriba", "abajo") or escote(c, x, y) else ORO if y == 11 or c == "frente" and x == 4 and y in (6, 8, 10) else chaleco, True)
        return t.pinta("brazo_d brazo_i", lambda c, x, y: None if c in ("arriba", "abajo") else (30, 28, 36) if y == 5 else ORO if y == 9 else None, True)

    for nombre, ojos, pelo, chaleco, pajarita in (("rita", (84, 56, 34), (46, 28, 24), (122, 22, 40), (206, 40, 52)), ("carmela", (60, 116, 84), (120, 58, 30), (24, 92, 74), (232, 184, 80))):
        crupier(nombre, (236, 190, 158), chaleco, pajarita).cara(ojos, pelo, "labios", (232, 120, 104)).guardar()
    crupier("baltasar", (150, 98, 70), (34, 58, 116), (24, 24, 32)).cara((50, 34, 24), (28, 20, 18), "sonrisa").guardar()
    crupier("leandro", (230, 186, 158), (90, 42, 102), (30, 30, 38)).cara((92, 112, 132), (214, 214, 218), "seria").arrugas().guardar()
    crupier("nieves", (246, 214, 194), (94, 110, 130), (178, 30, 46)).cara((74, 116, 164), (30, 30, 42), "labios").gafas((34, 34, 46), (196, 220, 236)).guardar()
    crupier("olimpia", (226, 174, 140), (180, 96, 42), (112, 24, 52)).cara((70, 132, 76), (130, 44, 26), "labios", (240, 110, 96)).guardar()
    t = crupier("curro", (206, 148, 108), (194, 74, 52), (24, 24, 32)).cara((66, 44, 28), (26, 20, 20), "sonrisa")
    t.pinta("cuerpo", lambda c, x, y: ORO if c == "frente" and (x, y) in ((6, 2), (6, 3), (5, 2)) else None, True).guardar()  # la herradura, en la solapa
    t = crupier("marcial", (222, 168, 136), (78, 90, 52), (24, 24, 32)).cara((84, 96, 104), (128, 128, 132), "seria").arrugas()
    t.pinta("cuerpo", lambda c, x, y: {5: (206, 50, 60), 6: ORO}.get(y) if c == "frente" and x in (5, 6) and y == 5 or c == "frente" and x == 6 and y == 6 else None, True).guardar()  # la medalla

    # El portero de la sala VIP. No es un vecino: no tiene nombre ni misiones (ver ciudad/fiesta.py).
    t = Traje("portero", (176, 122, 88)).ropa((34, 35, 44), 12, (28, 29, 37), (18, 18, 22)).cara((60, 44, 34), (44, 32, 26), "seria", brillo=0)
    pelo = (40, 29, 24)
    t.pinta("cabeza", lambda c, x, y: pelo if c == "arriba" or c == "espalda" and y < 6 or c == "frente" and (y == 0 or y == 1 and x in (0, 7)) or c == "derecha" and (y < 2 or y < 5 and x < 5) or c == "izquierda" and (y < 2 or y < 5 and x > 2) else None)
    t.barba((74, 52, 40), "perilla").gafas((16, 16, 20), (44, 48, 62))
    t.pinta("cabeza", lambda c, x, y: (62, 68, 88) if c == "frente" and y == 3 and x in (1, 5) else (34, 36, 48) if c == "frente" and y == 3 and x in (2, 6) else (16, 16, 20) if c == "frente" and y == 3 else None, True)
    t.pinta("cabeza", lambda c, x, y: (236, 238, 242) if c == "izquierda" and (x, y) in ((2, 4), (2, 5), (3, 6), (3, 7)) else None, True)  # el pinganillo
    camisa = {0: (2, 3, 4, 5), 1: (2, 3, 4, 5), 2: (3, 4), 3: (3, 4), 4: (3, 4)}
    t.pinta("cuerpo", lambda c, x, y: None if c != "frente" else (150, 30, 48) if x in (3, 4) and 1 <= y <= 4 else (240, 240, 244) if x in camisa.get(y, ()) else (58, 60, 74) if x in (2, 5) and 2 <= y <= 4 else (88, 90, 104) if (x, y) in ((4, 6), (4, 8)) else None)
    t.pinta("cuerpo", lambda c, x, y: (214, 176, 92) if c == "frente" and (x, y) == (6, 3) else None, True)  # la insignia
    t.pinta("brazo_d brazo_i", lambda c, x, y: (240, 240, 244) if c not in ("arriba", "abajo") and y == 9 else t.piel if c == "abajo" or c != "arriba" and y > 9 else None).guardar()

    # La camarera de La Pista, tampoco: camisa remangada, chaleco con pajarita, delantal corto y el pelo recogido.
    t = Traje("camarera", (236, 190, 158)).ropa((248, 246, 242), 8, (32, 31, 42), (22, 21, 28)).cara((70, 112, 84), (84, 40, 30), "labios", (238, 124, 112), brillo=0)
    pelo, mecha, rosa, chaleco = (98, 46, 32), (132, 66, 42), (226, 58, 146), (40, 37, 54)
    t.pinta("cabeza", lambda c, x, y: None if c == "abajo" else None if c == "frente" and not (y == 0 or y == 1 and x not in (4, 5) or x in (0, 7) and y < 4) or c == "derecha" and x > 5 and y > 3 or c == "izquierda" and x < 2 and y > 3 else mecha if (x + 2 * (y // 3)) % 4 == 0 else pelo)
    t.pinta("cabeza", lambda c, x, y: pelo if c == "frente" and (y == 0 and x != 4 or y == 1 and x in (0, 1, 2, 7) or x in (0, 7) and y < 6) else mecha if c == "espalda" and 2 <= x <= 5 and 1 <= y <= 4 else rosa if c == "espalda" and 2 <= x <= 5 and y == 5 else pelo if c == "espalda" and x in (3, 4) and y > 5 else None, True)
    t.pinta("cuerpo", lambda c, x, y: pelo if c == "espalda" and x in (3, 4) and y < 3 else mecha if c == "espalda" and x == 3 and y == 3 else None if c in ("arriba", "abajo") or c == "frente" and (x in (3, 4) and y < 4 or x in (2, 5) and y < 2) else (206, 212, 224) if c == "frente" and x == 4 and y in (4, 6) else chaleco, True)
    t.pinta("cuerpo", lambda c, x, y: rosa if c == "frente" and y == 1 and x in (2, 5) else (168, 34, 104) if c == "frente" and y == 1 and x in (3, 4) else None)
    t.pinta("cuerpo", lambda c, x, y: rosa if c == "frente" and y == 1 and x in (2, 5) else rosa if c not in ("arriba", "abajo") and y == 8 else (26, 25, 34) if c == "frente" and y > 8 else None, True)
    t.pinta("pierna_d pierna_i", lambda c, x, y: (26, 25, 34) if c == "frente" and y < 4 else rosa if c == "frente" and y == 4 else None, True).guardar()


# --- Lo que llevan en la cabeza (la cabeza va de -6,4 a 6,4 en los tres ejes y mira a z negativa) -------

def tejido(c, c2=None):
    return lambda p: por(c2 if c2 and (p.j // 2) % 2 else c, 1.06 if (p.i + p.j) % 2 else 0.88)


def paja(p):
    return por((236, 204, 120), 1.05 if (p.i // 2 + p.j) % 2 else 0.88)


def cabezas():
    l = []

    def nuevo(n):
        l.append(Modelo(n, (0, 0, 0), detalle=1))
        return l[-1]

    m = nuevo("paco")  # un destello de anuncio
    luz = liso((255, 255, 236), 0.01, 1)
    for x, y, z, r in ((-3.4, 8.2, -3.2, 3.2), (3.2, 7.6, 1.6, 1.8)):
        m.caja(x - 0.35, y - r, z - 0.35, x + 0.35, y + r, z + 0.35, luz, luz=15).caja(x - r, y - 0.35, z - 0.35, x + r, y + 0.35, z + 0.35, luz, luz=15).caja(x - 0.8, y - 0.8, z - 0.5, x + 0.8, y + 0.8, z + 0.5, luz, (0, 0, 45), luz=15)

    m = nuevo("maruja")  # rulos sin pelo que rizar
    for i, (z, c) in enumerate(((-4.4, (120, 214, 226)), (-0.9, (250, 176, 206)), (2.6, (190, 226, 130)))):
        m.caja(-4.6, 6.2, z, 4.6, 9.2, z + 3, lambda p, c=c: por(c, 1.06 if p.i % 2 else 0.8)).caja(-5.0, 7.2, z + 1, 5.0, 8.2, z + 2, METAL)
    m.par(6.2, 1.4, -1.6, 9.0, 5.0, 1.6, lambda p: por((250, 200, 90), 1.06 if p.i % 2 else 0.8))
    m.par(6.4, -4.0, -0.8, 7.2, -0.8, 0.8, (250, 80, 130), luz=4)

    m = nuevo("anselmo")  # boina
    b = tejido((86, 78, 74))
    m.caja(-6.8, 4.6, -6.8, 6.8, 6.6, 6.8, b).caja(-8.2, 6.4, -7.2, 7.6, 8.4, 8.2, b).caja(-6.4, 8.2, -5.4, 5.8, 9.2, 6.6, b).caja(-0.5, 9.0, 0, 0.5, 10.4, 1, b)
    m.caja(-3.2, -2.2, -7.5, 3.2, -0.8, -6.3, liso((236, 236, 236), 0.06)).par(2.6, -2.8, -7.4, 4.4, -1.4, -6.3, liso((236, 236, 236), 0.06), (0, 0, -16))

    m = nuevo("chema")  # gorra de cartero
    az, os = liso((58, 104, 176)), liso((30, 40, 70))
    m.caja(-6.9, 3.8, -6.9, 6.9, 6.4, 6.9, os).caja(-7.6, 6.2, -7.8, 7.6, 9.6, 7.4, az).caja(-6.2, 9.4, -5.8, 6.2, 10.4, 6, az).caja(-6.4, 3.4, -10.4, 6.4, 4.4, -6.6, os, (12, 0, 0), (0, 4, -6.8))
    m.caja(-2, 6.4, -8.3, 2, 9.2, -7.7, ORO, luz=3).caja(-1.2, 7.2, -8.5, 1.2, 8.5, -8.2, (214, 60, 60)).caja(-6.9, 4.8, -7.05, 6.9, 5.4, -6.9, ORO)

    m = nuevo("lucia")  # diadema con una luna que alumbra
    m.caja(-6.9, 2.8, -6.9, 6.9, 4.4, 6.9, liso((86, 70, 160))).caja(-0.3, 4.4, -0.3, 0.3, 11, 0.3, METAL, (0, 0, -8), (0, 5, 0))
    luna = liso((255, 244, 190), 0.03, 0.95)
    for a in range(-110, 111, 22):
        r = math.radians(a)
        g = 2.0 - abs(a) / 90
        m.caja(-0.4 - math.cos(r) * 3.2 - g / 2, 13.4 + math.sin(r) * 3.2 - 0.9, -0.7, 0.2 - math.cos(r) * 3.2 + g / 2, 13.4 + math.sin(r) * 3.2 + 0.9, 0.7, luna, luz=15)
    m.par(4.6, 7.6, -2, 5.4, 8.4, -1.2, luna, luz=15).caja(-0.9, 2.6, -7.5, 0.9, 4.6, -6.8, (140, 230, 255), luz=10)

    m = nuevo("tono")  # bigotazo y lápiz en la oreja
    bi = lambda p: por((74, 46, 30), 0.85 + 0.35 * azar(p.i, p.j, p.cara))
    m.par(0, -2.8, -7.8, 3.4, -0.9, -6.3, bi, (0, 0, -8)).par(3.0, -2.6, -7.7, 5.2, -1.2, -6.3, bi, (0, 0, 14)).par(4.8, -2.0, -7.6, 6.0, 0.4, -6.4, bi, (0, 0, -10)).par(4.0, 0.2, -7.6, 5.6, 0.9, -6.4, bi)
    m.caja(6.4, 0.6, -5, 7.2, 1.4, 3.2, (246, 190, 70), (-10, 0, 0)).caja(6.5, 0.7, -6.4, 7.1, 1.3, -5, (240, 214, 176), (-10, 0, 0), (6.8, 1, -0.9)).caja(6.4, 0.6, 3.2, 7.2, 1.4, 4.4, (240, 120, 130), (-10, 0, 0), (6.8, 1, -0.9))

    m = nuevo("remedios")  # sombrero de paja con flores
    m.caja(-11, 4.6, -11, 11, 5.5, 11, paja).caja(-12, 4.8, -8, 12, 5.4, 8, paja).caja(-8, 4.8, -12, 8, 5.4, 12, paja).caja(-6.8, 5.4, -6.8, 6.8, 10.4, 6.8, paja).caja(-5.4, 10.2, -5.4, 5.4, 11.4, 5.4, paja)
    m.caja(-7.1, 5.5, -7.1, 7.1, 7.3, 7.1, liso((108, 164, 84)))
    for x, c in ((-4.4, (250, 120, 150)), (-0.6, (255, 236, 130)), (3.4, (240, 100, 80))):
        for dx, dy in ((-1.3, 0), (1.3, 0), (0, 1.3), (0, -1.3)):
            m.caja(x + dx - 0.8, 7 + dy - 0.8, -8.2, x + dx + 0.8, 7 + dy + 0.8, -7.1, c)
        m.caja(x - 0.7, 6.3, -8.6, x + 0.7, 7.7, -7.1, (255, 246, 210))

    m = nuevo("iker")  # cinta del pelo, por si acaso
    m.caja(-6.8, 1.8, -6.8, 6.8, 4.6, 6.8, tejido((236, 70, 56))).caja(-6.9, 2.8, -6.9, 6.9, 3.6, 6.9, BLANCO)
    m.caja(3.4, 0.6, 6.6, 4.8, 3.4, 7.8, (236, 70, 56), (30, 0, 14)).caja(4.6, -1.2, 7.0, 6.0, 2.6, 8.0, (236, 70, 56), (40, 0, 26))
    m.par(6.4, 5, -3, 7.0, 6.6, -2.4, (150, 214, 255), luz=3).caja(-7.4, -1, -5.4, -6.6, 1, -4.6, (150, 214, 255), luz=3)

    m = nuevo("berto")  # gorro de papel de aluminio con antena
    plata = lambda p: por((206, 214, 224), 0.74 + 0.42 * azar(p.i // 2, p.j // 2, p.cara, round(p.y)))
    m.caja(-7.2, 3.4, -7.2, 7.2, 6.2, 7.2, plata, (0, 3, 0)).caja(-6.4, 6, -6.4, 6.4, 9.2, 6.4, plata, (0, -5, 3)).caja(-4.6, 9, -4.6, 4.6, 12, 4.6, plata, (0, 8, 0)).caja(-2.6, 11.6, -2.6, 2.6, 14.4, 2.6, plata, (0, 20, -4))
    m.caja(-0.4, 14, -0.4, 0.4, 19, 0.4, METAL, (0, 0, -8), (0, 14, 0)).caja(-0.4, 18.6, -0.9, 1.4, 20.4, 0.9, (255, 80, 80), luz=14)

    m = nuevo("nuria")  # casco de obra con luz y orejeras
    am = liso((252, 204, 60), 0.03)
    m.caja(-7.2, 3.6, -7.2, 7.2, 8, 7.2, am).caja(-6, 8, -6, 6, 9.8, 6, am).caja(-6.4, 3.2, -10, 6.4, 4.4, -7, am).caja(-1.2, 8, -7.4, 1.2, 10.8, 7.4, liso((240, 180, 40)))
    m.caja(-1.8, 5, -8.6, 1.8, 8, -7.1, METAL).caja(-1.2, 5.5, -8.8, 1.2, 7.5, -8.5, (255, 252, 220), luz=15).par(6.8, -2.8, -2.4, 8.8, 2.4, 2.4, liso((60, 62, 74))).par(7.0, 2.2, -0.6, 7.8, 5, 0.6, METAL)

    m = nuevo("fermin")  # gorro de pescador con anzuelos y moscas
    ve = liso((128, 138, 96))
    m.caja(-6.8, 4.4, -6.8, 6.8, 9.2, 6.8, ve).caja(-5.8, 9, -5.8, 5.8, 10, 5.8, ve).caja(-6.9, 5, -6.9, 6.9, 6.4, 6.9, liso((92, 100, 70)))
    for s in (1, -1):
        m.caja(-8.6, 3.6, s * 6.6, 8.6, 4.5, s * 9.6, ve, (12 * s, 0, 0), (0, 4.4, s * 6.8)).caja(s * 6.6, 3.6, -8.6, s * 9.6, 4.5, 8.6, ve, (0, 0, -12 * s), (s * 6.8, 4.4, 0))
    for x, c in ((-4, (240, 90, 70)), (0.6, (80, 200, 220)), (4, (250, 210, 80))):
        m.caja(x - 0.8, 5.6, -7.7, x + 0.8, 7.2, -6.8, c).caja(x - 0.2, 4, -7.8, x + 0.2, 5.8, -7.4, METAL).caja(x - 0.2, 3.8, -8.4, x + 0.2, 4.3, -7.4, METAL)

    m = nuevo("candela")  # gorro de panadera, con harina y todo
    bl = lambda p: por((252, 250, 244), 1 if (p.i // 2) % 2 else 0.9)
    m.caja(-6.8, 4.2, -6.8, 6.8, 8, 6.8, liso((250, 248, 242))).caja(-8, 7.8, -8, 8, 12.4, 8, bl).caja(-7, 12.2, -7, 7, 14.4, 7, bl).caja(-9, 9, -5.4, 9, 12, 5.4, bl).caja(-5.4, 9, -9, 5.4, 12, 9, bl).caja(-6.9, 4.6, -6.9, 6.9, 5.6, 6.9, (232, 178, 96))
    m.caja(4.2, 5.4, -8.4, 7.6, 7.2, -6.6, liso((216, 148, 76)), (0, 0, 24))

    m = nuevo("gus")  # boina ladeada con una nota prendida
    r = tejido((206, 52, 92))
    g = (0, 0, -13)
    e = (0, 6, 0)
    m.caja(-6.8, 5, -6.8, 6.8, 6.8, 6.8, liso((150, 34, 66)), g, e).caja(-7.2, 6.6, -7.4, 9.4, 9.2, 8, r, g, e).caja(-5.6, 9, -5.6, 7.6, 10.2, 6.2, r, g, e).caja(0.4, 10, 0, 1.4, 11.8, 1, r, g, e)
    m.caja(-5.4, 6.6, -8.4, -3.8, 7.8, -7.2, ORO, luz=6).caja(-4.3, 7.6, -8.2, -3.8, 11, -7.6, ORO, luz=6).caja(-4.2, 10.2, -8.2, -2.2, 11, -7.6, ORO, luz=6)

    m = nuevo("vito")  # rizos negros, bigote con las puntas hacia arriba y gorro de pizzero
    ne = lambda p: por((46, 32, 28), 0.8 + 0.5 * azar(p.i // 2, p.j // 2, p.cara))
    m.caja(-6.9, -1.6, 2.4, 6.9, 5.4, 7.6, ne).par(6.1, -0.6, -3.6, 7.5, 5.2, 2.6, ne).caja(-6.8, 3.6, -7.4, 6.8, 5.6, -6.2, ne)
    for k in range(5):
        m.caja(-7.6 + 3.1 * k, 2.6 + (k % 2), 6.4, -5.2 + 3.1 * k, 5.2 + (k % 2), 8.4, ne)
    m.par(0, -2.7, -7.8, 3.2, -1.0, -6.3, ne, (0, 0, -6)).par(3.0, -2.5, -7.7, 5.0, -1.2, -6.3, ne, (0, 0, 16)).par(4.6, -1.7, -7.6, 5.8, 0.8, -6.4, ne, (0, 0, -8))
    rb = lambda p: liso((210, 52, 50))(p) if (p.i // 4) % 2 else liso((250, 246, 238))(p)
    m.caja(-7.1, 5.0, -7.3, 7.1, 7.4, 7.1, liso((206, 48, 48))).caja(-6.4, 7.2, -6.6, 6.4, 10.4, 6.6, rb).caja(-4.6, 10.2, -5.8, 4.6, 12.0, 5.8, rb)

    m = nuevo("lola")  # media melena turquesa y cascos de locutora, con su micrófono
    tu = lambda p: por((44, 158, 160), 0.8 + 0.34 * azar(p.i // 2, p.j // 3, p.cara))
    m.caja(-6.9, 4.4, -6.9, 6.9, 7.8, 6.9, tu).caja(-5.9, 7.6, -5.9, 5.9, 8.9, 6.1, tu).caja(-6.9, -5.4, 2.0, 6.9, 4.8, 7.5, tu).par(6.2, -5.8, -4.6, 7.5, 4.8, 2.4, tu)
    m.caja(-6.9, 2.4, -7.5, 1.4, 5.6, -6.2, tu, (0, 0, 8)).caja(0.8, 3.4, -7.5, 6.9, 5.8, -6.2, tu, (0, 0, -12))
    os = liso((44, 48, 62), 0.03)
    m.caja(-7.6, 8.6, -1.2, 7.6, 10.2, 1.2, os).par(7.4, 1.6, -0.9, 8.6, 9.6, 0.9, os).par(7.3, -3.2, -2.8, 9.3, 2.6, 2.8, liso((232, 90, 70))).par(9.2, -2.2, -1.8, 9.9, 1.6, 1.8, (250, 204, 92))
    m.caja(8.2, -3.6, -7.2, 8.9, -2.9, -1.4, os).caja(3.6, -3.6, -8.2, 8.9, -2.9, -7.5, os).caja(2.0, -4.2, -8.8, 4.0, -2.4, -7.2, liso((30, 32, 42)))

    m = nuevo("roque")  # pelo peinado hacia atrás con coleta, barbaza con un aro y gafas de soldador en la frente
    ca = lambda p: por((98, 70, 54), 0.78 + 0.36 * azar(p.i, p.j // 3, p.cara))
    canas = lambda p: por((176, 164, 152), 0.84 + 0.24 * azar(p.i, p.j // 3, p.cara))
    m.caja(-6.9, 4.8, -6.6, 6.9, 7.8, 7.0, ca).caja(-5.8, 7.6, -5.8, 5.8, 8.8, 6.0, ca).caja(-6.9, -1.4, 2.4, 6.9, 5.0, 7.5, ca).par(6.2, 0.4, -4.4, 7.3, 5.0, 2.6, canas)
    m.caja(-2.0, 1.6, 7.2, 2.0, 5.0, 9.6, ca).caja(-2.3, 2.8, 8.4, 2.3, 4.2, 10.0, CUERO).caja(-1.6, -5.6, 8.0, 1.6, 2.4, 10.4, ca, (-8, 0, 0), (0, 2.4, 9))
    m.par(5.4, -5.8, -7.2, 7.2, 0.6, -1.4, ca).caja(-5.8, -7.2, -7.9, 5.8, -3.4, -5.6, ca).par(1.6, -3.6, -7.9, 5.8, -1.6, -6.3, ca)
    m.caja(-4.4, -10.2, -7.9, 4.4, -7.0, -5.4, ca).caja(-2.6, -12.6, -7.7, 2.6, -10.0, -5.4, canas).caja(-1.8, -13.6, -7.9, 1.8, -12.4, -5.2, METAL).caja(-1.3, -15.4, -7.4, 1.3, -13.4, -5.6, canas)
    m.par(0, -2.9, -8.4, 3.6, -1.3, -6.4, ca, (0, 0, -8)).par(3.2, -3.6, -8.3, 5.4, -2.0, -6.4, ca, (0, 0, -26))
    ne = liso((48, 44, 50), 0.05)
    m.caja(-7.3, 4.6, -7.3, 7.3, 5.9, 7.7, ne).par(0.7, 3.4, -8.9, 5.3, 7.4, -6.8, liso((150, 104, 56))).par(1.4, 4.1, -9.3, 4.6, 6.7, -8.7, liso((70, 176, 130), 0.05), luz=5).caja(-0.9, 4.6, -8.5, 0.9, 5.8, -7.2, ne)

    m = nuevo("pura")  # gorro de lana con pompón y orejeras
    la = tejido((236, 120, 140), (250, 214, 200))
    m.caja(-7.2, 2.8, -7.2, 7.2, 5.6, 7.2, tejido((250, 236, 226))).caja(-6.9, 5.4, -6.9, 6.9, 9, 6.9, la).caja(-5.4, 8.8, -5.4, 5.4, 11, 5.4, la).par(6.4, -3.2, -2.8, 7.6, 3.2, 2.8, la).par(6.7, -7.4, -0.5, 7.3, -3, 0.5, (250, 236, 226))
    po = lambda p: por((250, 240, 232), 0.82 + 0.25 * azar(p.i, p.j, p.cara))
    m.caja(-2.4, 10.6, -2.4, 2.4, 15, 2.4, po).caja(-2.9, 11.2, -1.7, 2.9, 14.4, 1.7, po).caja(-1.7, 11.2, -2.9, 1.7, 14.4, 2.9, po)

    m = nuevo("casilda")  # melena pelirroja con dos trenzas y una olla por casco
    pe = lambda p: por((196, 84, 38), 0.8 + 0.32 * azar(p.i, p.j // 3, p.cara))
    ac = lambda p: por((126, 134, 148), 0.9 + 0.16 * azar(p.i // 2, p.j, p.cara))
    m.caja(-6.9, -5.6, 1.6, 6.9, 5.4, 7.4, pe).par(6.2, -3.4, -4.8, 7.4, 5.4, 2.4, pe).caja(-6.8, 3.0, -7.3, -1.2, 5.6, -6.2, pe, (0, 0, 6)).caja(0.2, 3.2, -7.3, 6.8, 5.6, -6.2, pe, (0, 0, -8))
    for k in range(4):
        m.par(5.6 - 0.35 * (k % 2), -7.0 - 2.4 * k, -6.4, 8.0 - 0.35 * (k % 2), -4.6 - 2.4 * k, -4.0, pe, (0, 0, 10 if k % 2 else -10))
    m.par(5.9, -14.8, -6.1, 7.7, -13.8, -4.3, ORO).par(6.0, -16.6, -6.0, 7.5, -14.7, -4.4, pe)
    m.caja(-7.7, 4.8, -7.7, 7.7, 6.2, 7.7, liso((92, 98, 112))).caja(-7.2, 6.0, -7.2, 7.2, 11.6, 7.2, ac).caja(-6.2, 11.4, -6.2, 6.2, 12.6, 6.2, ac)
    m.par(7.1, 8.2, -2.6, 9.4, 9.2, -1.6, liso((60, 62, 72))).par(7.1, 8.2, 1.6, 9.4, 9.2, 2.6, liso((60, 62, 72))).par(8.6, 8.2, -2.6, 9.6, 9.2, 2.6, liso((60, 62, 72)))

    m = nuevo("amparo")  # moño alto con un lápiz atravesado, flequillo a un lado y pendientes de aro
    mo = lambda p: por((92, 54, 38), 0.8 + 0.34 * azar(p.i // 2, p.j, p.cara))
    m.caja(-7, 4.6, -7, 7, 8, 7, mo).caja(-6, 7.8, -6, 6, 9.2, 6.4, mo).caja(-6.9, -4.2, 2.2, 6.9, 5, 7.5, mo).par(6.2, -1.8, -4.2, 7.3, 5, 2.6, mo)
    m.caja(-6.9, 2.6, -7.5, 2.2, 5.6, -6.3, mo, (0, 0, 9)).caja(1.6, 3.2, -7.5, 6.9, 5.8, -6.3, mo, (0, 0, -14))
    m.caja(-3.4, 8.8, -0.6, 3.4, 13.8, 5.6, mo).caja(-4.1, 9.8, 0.2, 4.1, 12.8, 4.8, mo).caja(-2.6, 9.6, -1.3, 2.6, 13, 6.3, mo).caja(-3.6, 8.7, -0.8, 3.6, 9.6, 5.8, (230, 184, 76))
    m.caja(-7, 11, 2, 5.6, 11.9, 2.9, (246, 190, 70), (0, 0, 18), (0, 11.4, 2.4)).caja(5.6, 11, 2, 6.8, 11.9, 2.9, (240, 120, 130), (0, 0, 18), (0, 11.4, 2.4)).caja(-8.4, 11.1, 2.1, -7, 11.8, 2.8, (240, 214, 176), (0, 0, 18), (0, 11.4, 2.4))
    m.par(6.8, -3.6, -1.6, 7.3, -3, 1, ORO).par(6.8, -5.8, -1.6, 7.3, -5.2, 1, ORO).par(6.8, -5.4, -2, 7.3, -3.4, -1.4, ORO).par(6.8, -5.4, 0.8, 7.3, -3.4, 1.4, ORO)

    m = nuevo("fausto")  # pelo blanco de punta, chamuscado por un lado, y gafas de soldador en la frente
    pb = lambda p: por((232, 232, 238), 0.8 + 0.3 * azar(p.i // 2, p.j, p.cara))
    ch = lambda p: por((66, 56, 58), 0.7 + 0.5 * azar(p.i // 2, p.j, p.cara))
    m.caja(-6.9, -2.2, 1.8, 6.9, 7.4, 7.4, pb).caja(-6.6, 6.2, -5.2, 6.6, 8.4, 6.8, pb).par(6.2, -1.2, -1.8, 7.5, 6.8, 2.4, pb)
    for x, z, alto, gx, gz in ((-4.6, -3, 5.4, -14, 24), (0, -3.4, 6.8, -16, 0), (4.6, -3, 5.6, -14, -26), (-5, 1.6, 6.4, 0, 34), (-0.4, 1.4, 8, 0, 6), (-3.4, 5, 6, 26, 20), (1.6, 5.2, 6.6, 28, -8)):
        m.caja(x - 1.7, 7, z - 1.7, x + 1.7, 7 + alto * 0.62, z + 1.7, pb, (gx, 0, gz), (x, 7, z)).caja(x - 0.9, 7 + alto * 0.55, z - 0.9, x + 0.9, 7 + alto, z + 0.9, pb, (gx, 0, gz), (x, 7, z))
    m.caja(3.3, 7, 0, 6.7, 10.4, 3.4, ch, (0, 0, -34), (5, 7, 1.6)).caja(4.2, 10, 0.8, 5.8, 13, 2.4, ch, (0, 0, -34), (5, 7, 1.6)).caja(4.4, 12.8, 1, 5.6, 13.9, 2.2, (255, 140, 50), (0, 0, -34), (5, 7, 1.6), luz=12)
    m.par(6.8, 1.4, 2, 9.6, 4.6, 5.4, pb, (0, 0, -24)).par(6.8, -1.8, 2.4, 8.8, 1, 5.2, pb, (0, 0, 10))
    m.caja(-7.2, 3.8, -7.1, 7.2, 5.6, 7.1, liso((74, 48, 38)))
    for s in (1, -1):
        m.caja(s * 3.3 - 2.7, 2.5, -8.6, s * 3.3 + 2.7, 7.3, -6.9, liso((176, 116, 56))).caja(s * 3.3 - 1.9, 3.3, -9.2, s * 3.3 + 1.9, 6.5, -8.5, (96, 226, 220), luz=8).caja(s * 3.3 - 1.5, 5.3, -9.4, s * 3.3 - 0.5, 6.1, -9.1, (240, 255, 255), luz=12)
    m.caja(-0.7, 4.2, -8.2, 0.7, 5.4, -7, METAL)

    m = nuevo("manoli")  # rizos negros recogidos en alto con un pañuelo de lunares, y pendientes de aro
    ri = lambda p: por((58, 36, 34), 0.74 + 0.46 * azar(p.i // 2, p.j // 2, p.cara))
    pa = lambda p: liso((250, 240, 232))(p) if (p.i // 2 + p.j // 2) % 3 == 0 and p.i % 2 == p.j % 2 == 0 else liso((206, 44, 60))(p)
    m.caja(-6.9, -1.6, 2.4, 6.9, 5.2, 7.5, ri).par(6.1, -1.0, -3.4, 7.3, 5.0, 2.8, ri).caja(-6.8, 7.6, -6.4, 6.8, 9.2, 6.6, ri)
    for x, y, z, g in ((-4.4, 9.6, -3.6, 18), (0, 10.4, -4.4, -12), (4.4, 9.6, -3.6, 24), (-4.8, 10, 1, -20), (0, 12, 0, 14), (4.8, 10, 1, -16), (-3, 9.8, 4.6, 26), (3, 9.8, 4.6, -24)):
        m.caja(x - 2.5, y - 2.4, z - 2.5, x + 2.5, y + 2.4, z + 2.5, ri, (0, 0, g))
    m.caja(-5.6, 3.4, -8, -2, 6.6, -6.4, ri, (0, 0, 22)).caja(2.8, 3.8, -8, 6, 6.8, -6.4, ri, (0, 0, -18))
    m.caja(-7.3, 5.2, -7.5, 7.3, 8.0, 7.5, pa).caja(-1.3, 6.4, -9, 1.3, 8.8, -7.3, pa).caja(0.6, 7.2, -8.8, 4.6, 9.8, -7.5, pa, (0, 0, 24), (0.6, 8, -8)).caja(-4.6, 7.2, -8.8, -0.6, 9.8, -7.5, pa, (0, 0, -24), (-0.6, 8, -8))
    m.par(6.8, -3.4, -1.6, 7.4, -2.8, 1.2, ORO).par(6.8, -6.2, -1.6, 7.4, -5.6, 1.2, ORO).par(6.8, -5.8, -2.1, 7.4, -3.2, -1.5, ORO).par(6.8, -5.8, 1.1, 7.4, -3.2, 1.7, ORO)

    # Las gemelas del Casino: raya a un lado, moño bajo y una flor en la sien.
    for nombre, tono, flor in (("rita", (52, 30, 28), (222, 34, 48)), ("carmela", (138, 66, 34), (250, 206, 92))):
        m = nuevo(nombre)
        pe = lambda p, tono=tono: por(tono, 0.78 + 0.36 * azar(p.i // 2, p.j, p.cara))
        m.caja(-7, 4.4, -7, 7, 8, 7.2, pe).caja(-6, 7.8, -6, 6, 9, 6.6, pe).caja(-7, -2.6, 1.8, 7, 5, 7.6, pe).par(6.2, -2.2, -4.6, 7.4, 5, 2.4, pe)
        m.caja(-6.9, 2.8, -7.5, -0.4, 5.8, -6.3, pe, (0, 0, 10)).caja(-0.6, 2.8, -7.5, 6.9, 5.8, -6.3, pe, (0, 0, -12)).par(6.3, -4.6, -6.6, 7.3, -1.6, -5.2, pe)
        m.caja(-3.8, 4.6, 6.6, 3.8, 11.4, 12.4, pe).caja(-4.6, 5.8, 7.4, 4.6, 10.2, 11.6, pe).caja(-2.8, 10.8, 7.4, 2.8, 12.4, 11.4, pe).caja(-4, 4.4, 6.4, 4, 5.4, 9, ORO)
        for dx, dy, dz in ((0, 0, 0), (1.6, 0.6, 0.8), (-1.4, 0.8, 0.8), (0.4, 1.8, 0.6), (0.2, -1.4, 0.8), (1.3, -1, 1.4), (-1, -0.9, 1.4)):
            m.caja(4.2 + dx, 5.8 + dy, -5.2 + dz, 6.6 + dx, 8.2 + dy, -2.8 + dz, liso(flor, 0.1))
        m.caja(3.4, 4.6, -4.4, 4.6, 6.4, -2.6, (66, 140, 70), (0, 0, 30)).par(6.8, -3.8, -1.4, 7.4, -3.2, 0.8, ORO).par(6.8, -6.6, -1.4, 7.4, -6, 0.8, ORO).par(6.8, -6.2, -1.9, 7.4, -3.6, -1.3, ORO).par(6.8, -6.2, 0.7, 7.4, -3.6, 1.3, ORO)

    m = nuevo("baltasar")  # tupé engominado, patillas y bigote fino con las puntas vueltas
    ne = lambda p: por((34, 28, 30), 0.8 + 0.4 * azar(p.i // 2, p.j, p.cara))
    m.caja(-6.9, 4.2, -6.9, 6.9, 7.8, 7, ne).caja(-5.8, 7.6, -6.4, 6.4, 9.4, 6, ne).caja(-3, 8.6, -7, 6.6, 10.6, 1, ne, (0, 0, -8)).caja(-6.9, -1, 2.4, 6.9, 5, 7.5, ne).par(6.2, -0.6, -3.6, 7.3, 5, 2.6, ne).caja(-2, 3.6, -7.6, 6.8, 6.2, -6.3, ne, (0, 0, -8))
    m.par(0.2, -2.3, -7.6, 3.4, -1.3, -6.3, ne, (0, 0, -6)).par(3.2, -2.3, -7.5, 4.4, -0.6, -6.4, ne, (0, 0, -12))

    m = nuevo("leandro")  # canas peinadas hacia atrás y visera de crupier
    ca = lambda p: por((222, 222, 226), 0.78 + 0.3 * azar(p.i // 2, p.j, p.cara))
    m.caja(-6.8, 5, -5.4, 6.8, 7.6, 7, ca).caja(-5.6, 7.4, -4.6, 5.6, 8.8, 6.2, ca).caja(-6.9, -1.4, 2.6, 6.9, 5.2, 7.5, ca).par(6.2, -1.2, -2.6, 7.2, 3.2, 2.8, ca)
    m.caja(-7.2, 3, -7.2, 7.2, 5, 7.6, liso((34, 58, 46), 0.04)).caja(-6.8, 3.2, -11.8, 6.8, 3.9, -6.9, liso((46, 150, 92), 0.04), (14, 0, 0), (0, 3.6, -7)).caja(-5, 3.25, -12.8, 5, 3.85, -11.7, liso((46, 150, 92), 0.04), (14, 0, 0), (0, 3.6, -7))
    m.caja(-7.3, 3.7, -7.3, 7.3, 4.2, 7.7, ORO)

    m = nuevo("nieves")  # media melena recta con flequillo y un prendedor de plata
    az = lambda p: por((34, 36, 56), 0.76 + 0.4 * azar(p.i // 2, p.cara))
    m.caja(-7, 4.4, -7, 7, 8, 7.2, az).caja(-6, 7.8, -6, 6, 8.8, 6.4, az).caja(-7.3, -4.4, 1.4, 7.3, 5, 7.7, az).par(6.2, -5.2, -5.4, 7.6, 5, 2, az).caja(-6.9, 2.6, -7.6, 6.9, 5.6, -6.3, az)
    m.par(6.3, -5.4, -7, 7.4, 2.8, -5.2, az)
    pl = liso((214, 222, 234), 0.05)
    m.caja(7.5, 1.6, -4.6, 8.1, 3.4, -2.8, pl, (45, 0, 0)).caja(7.5, 0.2, -4, 8.1, 2, -3.4, pl).caja(7.5, 0, -4.5, 8.1, 0.6, -2.9, pl)

    m = nuevo("olimpia")  # recogido alto de cabaré, ondas al agua y una pluma
    ro = lambda p: por((168, 58, 30), 0.76 + 0.4 * azar(p.i // 2, p.j // 2, p.cara))
    m.caja(-7, 4.2, -7, 7, 8, 7.2, ro).caja(-6.9, -1.4, 2, 6.9, 4.6, 7.5, ro).par(6.2, 0, -4.8, 7.4, 4.8, 2.4, ro)
    m.caja(-5, 7.6, -4, 5, 11.4, 6, ro).caja(-4, 11, -3, 4, 14, 5, ro).caja(-2.6, 13.6, -1.8, 2.6, 15.4, 3.6, ro)
    m.caja(-7, 3, -7.8, -2.4, 6.2, -6.3, ro, (0, 0, 16)).caja(-3, 3.6, -8, 2, 6.6, -6.3, ro, (0, 0, -10)).caja(1.4, 3, -7.8, 7, 6.2, -6.3, ro, (0, 0, -20))
    m.caja(-5.2, 8, -4.4, 5.2, 9.2, 6.2, ORO).caja(-1.4, 7.6, -5.4, 1.4, 10, -4.2, (206, 40, 70), luz=3)
    pu = lambda p: por((250, 226, 236), 0.86 + 0.2 * azar(p.i, p.j // 2))
    for k, (an, al) in enumerate(((1.6, 4), (2.4, 4), (2.6, 4), (1.8, 3))):
        m.caja(3.6 - an / 2 + k * 0.5, 9 + 3.4 * k, -4.4 + 1.3 * k, 3.6 + an / 2 + k * 0.5, 9 + 3.4 * k + al, -3.8 + 1.3 * k, pu, (22, 0, -10))
    m.par(6.8, -3.4, -1.2, 7.6, -1.6, 0.2, ORO).par(6.8, -5.6, -1, 7.6, -3.2, 0, (206, 40, 70), luz=3)

    m = nuevo("curro")  # rizos negros, patillas largas y un aro de oro
    ri = lambda p: por((36, 28, 28), 0.72 + 0.5 * azar(p.i // 2, p.j // 2, p.cara))
    m.caja(-6.9, 4.4, -6.9, 6.9, 7.8, 7, ri).caja(-6.9, -2.4, 2.6, 6.9, 5, 7.6, ri).par(6.2, -2.6, -3.4, 7.2, 5, 2.8, ri)
    for i, (x, y, z, g) in enumerate(((-5.6, 7.4, -6, 20), (-2, 8.2, -6.6, -14), (1.8, 8, -6.4, 24), (5.2, 7.2, -6, -18), (-6, 7.6, -1.6, 12), (-2.2, 9, -2, 30), (2.2, 9, -2.4, -22), (6, 7.6, -1.8, 10), (-5.4, 7.4, 3, -16), (-1.4, 8.6, 3, 18), (3, 8.6, 2.8, -26), (6, 7, 3.4, 14), (-6.6, 3.6, 6.6, 20), (0, 3.4, 7.6, -20), (6.6, 3.6, 6.6, 16), (-4, -1.6, 7.4, 24), (3.6, -1.4, 7.6, -18))):
        m.caja(x - 2.1, y - 2, z - 2.1, x + 2.1, y + 2, z + 2.1, ri, (0, 0, g))
    m.caja(-4.6, 3.6, -8, -1.4, 6.6, -6.4, ri, (0, 0, 24)).caja(-0.6, 4.4, -8.2, 2.6, 7.2, -6.4, ri, (0, 0, -20))
    m.caja(6.9, -3.2, -1.2, 7.6, -2.6, 0.6, ORO).caja(6.9, -5, -1.2, 7.6, -4.4, 0.6, ORO).caja(6.9, -5, -1.7, 7.6, -2.6, -1.1, ORO).caja(6.9, -5, 0.5, 7.6, -2.6, 1.1, ORO)

    m = nuevo("marcial")  # boina de campaña ladeada y mostacho gris
    gr = lambda p: por((150, 150, 156), 0.78 + 0.36 * azar(p.i, p.j, p.cara))
    bo = tejido((70, 84, 48))
    m.caja(-6.8, -1, 2.8, 6.8, 4.4, 7.2, gr).par(6.2, 0.4, -2.4, 7, 4, 3, gr)
    m.caja(-7.1, 3.6, -7.1, 7.1, 5.4, 7.4, liso((40, 40, 46), 0.04)).caja(-7.6, 5.2, -7.2, 7.4, 7.6, 7.8, bo, (0, 0, 4)).caja(-9.2, 5.6, -5.6, -2, 8, 7, bo, (0, 0, 20)).caja(-5.4, 7.2, -5.6, 5.4, 8.8, 6.4, bo, (0, 0, 8))
    m.caja(2.4, 5.2, -8, 5, 7.8, -7, ORO, luz=2).caja(3.1, 5.9, -8.3, 4.3, 7.1, -7.9, (206, 50, 60))
    m.par(0, -2.4, -7.9, 3.6, -0.6, -6.3, gr, (0, 0, -6)).par(3.2, -3.4, -7.7, 5.2, -1, -6.3, gr, (0, 0, 12))
    return l


if __name__ == "__main__":
    trajes()
    for modelo in cabezas():
        print(modelo.nombre, *modelo.escribir("vecinos"))
