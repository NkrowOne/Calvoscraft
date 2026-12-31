#!/usr/bin/env python3
"""Los paisajes de la cabecera de las ventanas y de «Mi perfil», y el resplandor que va detrás de las figuras (VentanaPropia, PerfilPropio).

Llevan transparencia y ningún color propio de fondo: el tinte lo pone cada tema (cliente/Tinte.java). `python3 generar_escenas.py /tmp/hoja.png` los enseña sobre varios.
"""
import json
import math
import random
import sys

from PIL import Image, ImageDraw

from generar_menu_ivy import RES

CUBO, NITIDO = 2, 3  # unidades de ventana que mide cada punto del dibujo, y píxeles por unidad
GRANDE, CHICA = (780, 72), (420, 52)
LUZ, SOMBRA, ORO, CREMA, ROJO = (255, 255, 255), (6, 12, 32), (255, 208, 92), (255, 240, 200), (244, 92, 84)
DESTINO = RES / "textures/gui/escena"


class Hoja:
    def __init__(self, medida):
        self.w, self.h = medida[0] // CUBO, medida[1] // CUBO
        self.im = Image.new("RGBA", (self.w, self.h))
        self.azar = random.Random(5)
        self.k = self.h / 36

    def capa(self):
        c = Image.new("RGBA", self.im.size)
        return c, ImageDraw.Draw(c)

    def pon(self, c):
        self.im.alpha_composite(c)

    def loma(self, base, alto, onda, color, alfa, fase=0.0, dientes=0):
        """Una cadena de montes. @param dientes cuánto se rompe el perfil"""
        c, d = self.capa()
        for x in range(self.w):
            y = base - alto * (0.5 + 0.5 * math.sin(x / onda + fase)) - alto * 0.35 * math.sin(x / onda * 2.3 + fase * 2) - self.azar.randint(0, dientes)
            d.line((x, round(y * self.k), x, self.h), fill=color + (alfa,))
        self.pon(c)

    def estrellas(self, n, tope=0.5):
        c, d = self.capa()
        for _ in range(n):
            d.point((self.azar.randrange(self.w), self.azar.randrange(max(1, int(self.h * tope)))), fill=LUZ + (self.azar.choice((60, 110, 190)),))
        self.pon(c)

    def nube(self, x, y, w):
        c, d = self.capa()
        y = round(y * self.k)
        d.rectangle((x, y, x + w, y + 1), fill=LUZ + (34,))
        d.rectangle((x + w // 5, y - 2, x + w * 3 // 5, y - 1), fill=LUZ + (34,))
        d.rectangle((x + w // 3, y - 3, x + w // 2, y - 3), fill=LUZ + (34,))
        self.pon(c)

    def suelo(self, alto, alfa=95):
        c, d = self.capa()
        d.rectangle((0, self.h - alto, self.w, self.h), fill=SOMBRA + (alfa,))
        for x in range(self.w):
            if self.azar.random() < 0.3:
                d.point((x, self.h - alto - 1), fill=SOMBRA + (alfa,))
        self.pon(c)

    def arbol(self, x, y, k=1, alfa=120):
        c, d = self.capa()
        d.rectangle((x, y - 3 * k, x + k - 1, y), fill=SOMBRA + (alfa,))
        d.rectangle((x - 2 * k, y - 7 * k, x + 3 * k - 1, y - 3 * k), fill=SOMBRA + (alfa,))
        d.rectangle((x - k, y - 9 * k, x + 2 * k - 1, y - 7 * k - 1), fill=SOMBRA + (alfa,))
        self.pon(c)

    def casa(self, x, y, w, h, alfa=140, chimenea=False):
        c, d = self.capa()
        d.rectangle((x, y - h, x + w - 1, y), fill=SOMBRA + (alfa,))
        for i in range(w // 2 + 1):
            d.line((x - 1 + i, y - h - 1 - i, x + w - i, y - h - 1 - i), fill=SOMBRA + (alfa,))
            if i % 2 == 0:
                d.point((x - 1 + i, y - h - 1 - i), fill=LUZ + (70,))
        if chimenea:
            d.rectangle((x + w - 3, y - h - w // 2 - 1, x + w - 2, y - h - 2), fill=SOMBRA + (alfa,))
            for i, (dx, dy) in enumerate(((0, 3), (1, 5), (0, 8))):
                d.rectangle((x + w - 3 + dx, y - h - w // 2 - dy - 1, x + w - 2 + dx, y - h - w // 2 - dy), fill=LUZ + (60 - 15 * i,))
        for vx in range(x + 2, x + w - 2, 4):
            d.rectangle((vx, y - h + 2, vx + 1, y - h + 3), fill=ORO + (230,))
        d.rectangle((x + w // 2 - 1, y - 3, x + w // 2, y), fill=LUZ + (36,))
        self.pon(c)

    def torre(self, x, w, h, alfa, color=SOMBRA, ventanas=0.45):
        c, d = self.capa()
        d.rectangle((x, self.h - h, x + w - 1, self.h), fill=color + (alfa,))
        if ventanas:
            for vy in range(self.h - h + 2, self.h - 3, 3):
                for vx in range(x + 1, x + w - 1, 2):
                    if self.azar.random() < ventanas:
                        d.point((vx, vy), fill=ORO + (220,))
        self.pon(c)

    def aro(self, cx, cy, r, color, alfa, radios=8):
        c, d = self.capa()
        d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=color + (alfa,))
        for i in range(radios):
            a = math.tau * i / radios
            d.line((cx, cy, cx + r * math.cos(a), cy + r * math.sin(a)), fill=color + (alfa // 2,))
        for i in range(radios):
            a = math.tau * i / radios
            x, y = round(cx + r * math.cos(a)), round(cy + r * math.sin(a))
            d.rectangle((x - 1, y, x, y + 1), fill=(ORO if i % 2 else ROJO) + (235,))
        self.pon(c)

    def rueda(self, cx, cy, r, alfa, giro=0.0, color=LUZ):
        """Un engranaje."""
        c, d = self.capa()
        for i in range(8):
            a = math.tau * i / 8 + giro
            x, y = cx + (r + 1) * math.cos(a), cy + (r + 1) * math.sin(a)
            t = max(1, r / 4.2)
            d.rectangle((round(x - t), round(y - t), round(x + t), round(y + t)), fill=color + (alfa,))
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=color + (alfa,))
        q = r * 0.42
        d.ellipse((cx - q, cy - q, cx + q, cy + q), fill=(0, 0, 0, 0))
        self.pon(c)

    def acabar(self, claro):
        """Se borra hacia la izquierda, donde va el nombre. @param claro dónde empieza y dónde está ya entero, de 0 a 1"""
        a = self.im.getchannel("A")
        px = a.load()
        for x in range(self.w):
            k = min(1, max(0, (x / self.w - claro[0]) / (claro[1] - claro[0])))
            for y in range(self.h):
                px[x, y] = round(px[x, y] * k)
        self.im.putalpha(a)
        return self.im.resize((self.w * CUBO * NITIDO, self.h * CUBO * NITIDO), Image.Resampling.NEAREST)


def amanecer(m):
    l = Hoja(m)
    cx, r = int(l.w * 0.58), round(12 * l.k)
    c, d = l.capa()
    for i, k in enumerate((3.2, 2.4, 1.7)):
        d.ellipse((cx - r * k, l.h - 6 - r * k, cx + r * k, l.h - 6 + r * k), fill=CREMA + (16 + 8 * i,))
        l.pon(c)
        c, d = l.capa()
    d.ellipse((cx - r, l.h - 6 - r, cx + r, l.h - 6 + r), fill=ORO + (235,))
    l.pon(c)
    for x, y, w in ((0.36, 12, 26), (0.47, 7, 18), (0.71, 9, 30), (0.88, 16, 22)):
        l.nube(int(l.w * x), y, w)
    l.loma(30, 9, 23, LUZ, 26, 1)
    l.loma(33, 7, 15, SOMBRA, 60, 2.4)
    l.suelo(3)
    for x in (0.42, 0.45, 0.68, 0.74, 0.83, 0.93):
        l.arbol(int(l.w * x), l.h - 3)
    return l


def cumbres(m):
    l = Hoja(m)
    l.estrellas(int(l.w / 5))
    l.loma(31, 10, 19, LUZ, 22, 0.5, 1)
    c, d = l.capa()
    for x, h, w in ((0.44, 22, 26), (0.74, 25, 30), (0.9, 18, 22), (0.58, 32, 36)):
        cx, h = int(l.w * x), round(h * l.k)
        w = round(w * l.k)
        for i in range(h):
            a = round(w * i / h)
            y = l.h - h + i
            d.line((cx - a, y, cx + a, y), fill=SOMBRA + (135,))
            if i < h * 0.3 + (cx + i) % 3:
                d.line((cx - a, y, cx + a, y), fill=(236, 242, 255, 215))
            d.line((cx + a // 4, y, cx + a, y), fill=((150, 166, 206, 235) if i < h * 0.3 else SOMBRA + (175,)))
    cx, top = int(l.w * 0.58), l.h - round(32 * l.k)
    d.line((cx, top - 5, cx, top), fill=CREMA + (255,))
    d.rectangle((cx + 1, top - 5, cx + 5, top - 3), fill=ROJO + (255,))
    l.pon(c)
    l.suelo(2)
    for x in (0.36, 0.5, 0.67, 0.82, 0.97):
        l.arbol(int(l.w * x), l.h - 2)
    return l


def barrio(m):
    l = Hoja(m)
    l.estrellas(int(l.w / 8), 0.35)
    for x, y, w in ((0.4, 8, 24), (0.7, 6, 20), (0.86, 11, 28)):
        l.nube(int(l.w * x), y, w)
    l.loma(30, 8, 21, LUZ, 26, 2)
    y = l.h - 3
    k = l.k
    for x, w, h, ch in ((0.40, 14, 7, False), (0.49, 18, 9, True), (0.61, 14, 8, False), (0.70, 20, 10, True), (0.83, 14, 7, False), (0.92, 16, 9, False)):
        l.casa(int(l.w * x), y, round(w * k), round(h * k), chimenea=ch)
    l.suelo(3, 120)
    for x in (0.37, 0.465, 0.585, 0.675, 0.80, 0.9):
        l.arbol(int(l.w * x), y)
    c, d = l.capa()
    for x in range(0, l.w, 3):
        d.line((x, l.h - 4, x, l.h - 2), fill=LUZ + (60,))
    d.line((0, l.h - 3, l.w, l.h - 3), fill=LUZ + (60,))
    l.pon(c)
    return l


def ciudad(m):
    l = Hoja(m)
    l.estrellas(int(l.w / 5), 0.6)
    c, d = l.capa()
    r = round(5 * l.k)
    cx = int(l.w * 0.72)
    d.ellipse((cx - r, 2, cx + r, 2 + 2 * r), fill=CREMA + (220,))
    d.ellipse((cx - r + 3, 1, cx + r + 3, 1 + 2 * r - 1), fill=(0, 0, 0, 0))
    l.pon(c)
    x = int(l.w * 0.3)
    while x < l.w:
        w = l.azar.randint(5, 11)
        l.torre(x, w, round(l.azar.randint(8, 22) * l.k), 26, LUZ, 0)
        x += w + 1
    x = int(l.w * 0.34)
    while x < l.w:
        w = l.azar.randint(6, 12)
        if not l.w * 0.5 < x + w and x < l.w * 0.6 or x > l.w * 0.62 or x < l.w * 0.46:
            l.torre(x, w, round(l.azar.randint(7, 18) * l.k), 150)
        x += w + l.azar.randint(0, 3)
    l.aro(int(l.w * 0.545), l.h - round(15 * l.k), round(12 * l.k), CREMA, 170)
    c, d = l.capa()
    cx = int(l.w * 0.545)
    d.line((cx, l.h - round(15 * l.k), cx - 5, l.h), fill=SOMBRA + (200,))
    d.line((cx, l.h - round(15 * l.k), cx + 5, l.h), fill=SOMBRA + (200,))
    l.pon(c)
    l.suelo(2, 130)
    return l


def feria(m):
    l = Hoja(m)
    l.estrellas(int(l.w / 7), 0.6)
    l.loma(32, 7, 20, LUZ, 24, 1.3)
    c, d = l.capa()
    colores = (ORO, ROJO, (120, 206, 250), (140, 214, 110), CREMA)
    n = 0
    for tramo in range(5):
        x0, x1 = l.w * (0.3 + 0.16 * tramo), l.w * (0.46 + 0.16 * tramo)
        for x in range(int(x0), int(x1)):
            t = (x - x0) / (x1 - x0)
            y = round((3 + 26 * t * (1 - t)) * l.k)
            d.point((x, y), fill=CREMA + (150,))
            if (x - int(x0)) % 5 == 2:
                q = colores[n % 5]
                n += 1
                d.rectangle((x - 1, y + 1, x, y + 2), fill=q + (240,))
                d.point((x, y + 3), fill=q + (150,))
    l.pon(c)
    c, d = l.capa()
    for x, w, h in ((0.42, 20, 12), (0.62, 26, 15), (0.84, 20, 12)):
        cx, w, h = int(l.w * x), round(w * l.k), round(h * l.k)
        cima = l.h - 2 - h
        for i in range(h):
            a = round(w / 2 * min(1, (i + 1) / (h * 0.5)))
            y = cima + i
            for px in range(cx - a, cx + a + 1):
                raya = (px - cx) // 3 % 2
                d.point((px, y), fill=(ROJO + (205,) if raya else CREMA + (215,)) if i < h * 0.5 else SOMBRA + (150,))
        d.line((cx, cima - 3, cx, cima), fill=CREMA + (230,))
        d.rectangle((cx + 1, cima - 3, cx + 3, cima - 2), fill=ORO + (255,))
        d.rectangle((cx - 1, l.h - 5, cx + 1, l.h - 2), fill=ORO + (170,))
    l.pon(c)
    l.suelo(2, 120)
    return l


def taller(m):
    l = Hoja(m)
    k = l.k
    for x, y, r, a, g in ((0.40, 26, 9, 22, 0.1), (0.49, 12, 6, 34, 0.3), (0.60, 24, 13, 44, 0), (0.715, 9, 6, 30, 0.2), (0.79, 25, 9, 38, 0.35), (0.90, 13, 8, 24, 0.1)):
        l.rueda(int(l.w * x), round(y * k), r * k, a, g)
    l.rueda(int(l.w * 0.66), round(8 * k), 4 * k, 225, 0.2, ORO)
    l.suelo(3)
    return l


def tesoro(m):
    l = Hoja(m)
    l.loma(33, 8, 22, LUZ, 22, 0.4)
    c, d = l.capa()
    k = l.k
    for x, n in ((0.42, 3), (0.50, 6), (0.565, 9), (0.63, 5), (0.71, 7), (0.78, 4), (0.87, 8), (0.94, 5)):
        px = int(l.w * x)
        for i in range(round(n * k)):
            y, dx = l.h - 3 - 3 * i, l.azar.randint(-1, 1)
            d.rectangle((px + dx, y - 1, px + dx + 11, y), fill=ORO + (240,))
            d.line((px + dx, y + 1, px + dx + 11, y + 1), fill=(176, 108, 24, 240))
            d.line((px + dx + 1, y - 1, px + dx + 4, y - 1), fill=(255, 240, 190, 255))
    for x, y in ((0.47, 9), (0.6, 5), (0.68, 11), (0.75, 6), (0.83, 10), (0.91, 5)):
        x, y = int(l.w * x), round(y * k)
        d.line((x - 1, y, x + 1, y), fill=CREMA + (220,))
        d.line((x, y - 1, x, y + 1), fill=CREMA + (220,))
    l.pon(c)
    l.suelo(2)
    return l


def noche(m):
    """El cementerio y el campo abierto, con la luna."""
    l = Hoja(m)
    l.estrellas(int(l.w / 4), 0.7)
    c, d = l.capa()
    r, cx = round(8 * l.k), int(l.w * 0.62)
    d.ellipse((cx - r - 3, 1, cx + r + 3, 7 + 2 * r), fill=LUZ + (22,))
    l.pon(c)
    c, d = l.capa()
    d.ellipse((cx - r, 4, cx + r, 4 + 2 * r), fill=(232, 238, 252, 235))
    for a, b, q in ((-3, 8, 2), (2, 12, 1), (3, 7, 1)):
        d.rectangle((cx + a, b, cx + a + q, b + q), fill=(196, 206, 232, 235))
    l.pon(c)
    l.loma(31, 9, 24, LUZ, 24, 0.8)
    l.loma(34, 6, 16, SOMBRA, 90, 2)
    l.suelo(3, 120)
    for x in (0.4, 0.47, 0.55, 0.72, 0.77, 0.86, 0.95):
        l.arbol(int(l.w * x), l.h - 3)
    return l


def brillo():
    """Un resplandor redondo y blanco; también hace de sombra, en negro y aplastado."""
    n = 128
    im = Image.new("RGBA", (n, n))
    px = im.load()
    for y in range(n):
        for x in range(n):
            r = min(1, math.hypot(x + 0.5 - n / 2, y + 0.5 - n / 2) / (n / 2))
            px[x, y] = (255, 255, 255, round(255 * (1 - r) ** 1.7))
    return im


ESCENAS = {f.__name__: f for f in (amanecer, cumbres, barrio, ciudad, feria, taller, tesoro, noche)}


def main():
    DESTINO.mkdir(parents=True, exist_ok=True)
    for viejo in DESTINO.glob("*"):
        viejo.unlink()
    todas = {"brillo": brillo()}
    for k, f in ESCENAS.items():
        todas[k] = f(GRANDE).acabar((0.26, 0.44))
        todas[k + "_c"] = f(CHICA).acabar((0.3, 0.62))
    for k, im in todas.items():
        im.save(DESTINO / f"{k}.png", optimize=True)
        (DESTINO / f"{k}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True, "clamp": True}}))
    if len(sys.argv) > 1:
        tonos = ((43, 92, 158), (150, 92, 36), (54, 122, 66), (74, 66, 160), (158, 62, 108), (38, 110, 128), (152, 104, 30), (40, 54, 110))
        hoja = Image.new("RGB", (GRANDE[0] * 2 + 10 + CHICA[0] * 2, 80 * len(ESCENAS)), (16, 22, 40))
        for i, k in enumerate(ESCENAS):
            for medida, x, n in ((GRANDE, 0, k), (CHICA, GRANDE[0] * 2 + 10, k + "_c")):
                fondo = Image.new("RGBA", (medida[0] * 2, medida[1] * 2), tonos[i])
                fondo.alpha_composite(todas[n].resize(fondo.size, Image.Resampling.LANCZOS))
                hoja.paste(fondo.resize((medida[0] * 2 if medida is GRANDE else medida[0] * 2, medida[1] * 2)).resize((medida[0] * 2 // (2 if medida is GRANDE else 2), medida[1])), (x // 2, i * 80))
        hoja.crop((0, 0, GRANDE[0] + 5 + CHICA[0], hoja.height)).save(sys.argv[1])


if __name__ == "__main__":
    main()
