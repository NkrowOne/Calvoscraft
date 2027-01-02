#!/usr/bin/env python3
"""Lo que llevan las cartas de la Veintiuna del modpack (cliente/VeintiunaPropia.java): los cuatro palos, los tocados de las figuras y el dorso, y lo que se lee pintado en el tapete. El resto de la carta lo dibuja la ventana.

  python3 generar_naipes.py

Los palos y los tocados van en blanco: la ventana les da su color.
"""
import math
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

from generar_menu_ivy import RES
from generar_ruleta import blanco

PALO, FIGURA, DORSO = 64, 96, (176, 252)
VECES = 4
#: Lo que mide el letrero del tapete en la ventana, desde dónde empieza por encima de su centro, y los puntos de cada unidad.
LETRERO, SUBE, PUNTOS = (384, 84), 52, 3


def lienzo(n):
    im = Image.new("L", (n, n))
    return im, ImageDraw.Draw(im)


def forma(n, puntos, d):
    d.polygon([(n * x, n * y) for x, y in puntos], fill=255)


def curva(alto, baja, lado=1):
    """La silueta de un corazón, entre 0 y 1. @param lado -1, boca abajo"""
    l = []
    for k in range(200):
        t = 2 * math.pi * k / 200
        x, y = 16 * math.sin(t) ** 3, 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        l.append((0.5 + x / 34 * alto, baja - lado * (y + 2.5) / 34 * alto))
    return l


def pie(d, n, arriba):
    """El rabillo de las picas y los tréboles."""
    izq = [(0.5 - 0.035 - 0.17 * u ** 2.4, arriba + (0.95 - arriba) * u) for u in (k / 20 for k in range(21))]
    forma(n, izq + [(1 - x, y) for x, y in reversed(izq)], d)


def corazon(n):
    im, d = lienzo(n)
    forma(n, curva(0.98, 0.49), d)
    return im


def pica(n):
    im, d = lienzo(n)
    forma(n, curva(0.90, 0.42, -1), d)
    pie(d, n, 0.55)
    return im


def trebol(n):
    im, d = lienzo(n)
    for x, y in ((0.5, 0.27), (0.265, 0.60), (0.735, 0.60)):
        d.ellipse([n * (x - 0.215), n * (y - 0.215), n * (x + 0.215), n * (y + 0.215)], fill=255)
    d.ellipse([n * 0.40, n * 0.40, n * 0.60, n * 0.62], fill=255)
    pie(d, n, 0.5)
    return im


def rombo(n):
    im, d = lienzo(n)
    forma(n, [(0.5 + 0.37 * math.copysign(abs(math.cos(a)) ** 1.75, math.cos(a)), 0.5 + 0.48 * math.copysign(abs(math.sin(a)) ** 1.75, math.sin(a))) for a in (2 * math.pi * k / 200 for k in range(200))], d)
    return im


def rey(n):
    """Una corona de cinco puntas."""
    im, d = lienzo(n)
    forma(n, [(0.12, 0.30), (0.30, 0.52), (0.5, 0.20), (0.70, 0.52), (0.88, 0.30), (0.80, 0.70), (0.20, 0.70)], d)
    for x, y, r in ((0.12, 0.27, 0.055), (0.5, 0.17, 0.065), (0.88, 0.27, 0.055)):
        d.ellipse([n * (x - r), n * (y - r), n * (x + r), n * (y + r)], fill=255)
    d.rounded_rectangle([n * 0.19, n * 0.745, n * 0.81, n * 0.85], n * 0.03, fill=255)
    return im


def dama(n):
    """Una diadema con una gota en medio."""
    im, d = lienzo(n)
    d.chord([n * 0.10, n * 0.34, n * 0.90, n * 1.14], 180, 360, fill=255)
    d.chord([n * 0.21, n * 0.52, n * 0.79, n * 1.10], 180, 360, fill=0)
    d.rectangle([0, n * 0.74, n, n], fill=0)
    for x, y, r in ((0.5, 0.25, 0.085), (0.25, 0.37, 0.055), (0.75, 0.37, 0.055), (0.10, 0.56, 0.042), (0.90, 0.56, 0.042)):
        d.ellipse([n * (x - r), n * (y - r), n * (x + r), n * (y + r)], fill=255)
    d.rounded_rectangle([n * 0.09, n * 0.765, n * 0.91, n * 0.85], n * 0.03, fill=255)
    return im


def paje(n):
    """Un bonete con su pluma."""
    im, d = lienzo(n)
    d.chord([n * 0.14, n * 0.32, n * 0.80, n * 1.04], 180, 360, fill=255)
    d.rounded_rectangle([n * 0.10, n * 0.725, n * 0.84, n * 0.85], n * 0.05, fill=255)
    d.rectangle([0, n * 0.685, n, n * 0.722], fill=0)
    pluma = [(0.60 + 0.36 * u - 0.10 * math.sin(math.pi * u), 0.62 - 0.52 * u) for u in (k / 20 for k in range(21))] + [(0.60 + 0.36 * u + 0.11 * math.sin(math.pi * u), 0.62 - 0.52 * u + 0.05 * math.sin(math.pi * u)) for u in (k / 20 for k in range(20, -1, -1))]
    hueco, q = lienzo(n)
    forma(n, [(0.5 + (x - 0.5) * 1, y) for x, y in pluma], q)
    im = ImageChops.subtract(im, hueco.resize((n, n)))
    forma(n, [(x + 0.02, y - 0.02) for x, y in pluma], ImageDraw.Draw(im))
    return im


def dorso(w, h):
    """Rojo, con rombos de oro y su marco: los colores del Casino."""
    im = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(im)
    r = w * 7 // 66
    d.rounded_rectangle([0, 0, w - 1, h - 1], r, fill=(250, 246, 238, 255))
    m = w * 4 // 66
    tela = Image.new("RGBA", (w, h))
    for y in range(h):
        t = y / h
        tela.paste((round(172 - 52 * t), round(30 - 12 * t), round(46 - 14 * t), 255), (0, y, w, y + 1))
    q = ImageDraw.Draw(tela)
    paso = w / 7
    for k in range(-20, 30):
        q.line([(k * paso, 0), (k * paso + h * 0.66, h)], fill=(226, 158, 74, 255), width=max(1, w // 110))
        q.line([(k * paso, 0), (k * paso - h * 0.66, h)], fill=(226, 158, 74, 255), width=max(1, w // 110))
    mascara = Image.new("L", (w, h))
    ImageDraw.Draw(mascara).rounded_rectangle([m, m, w - 1 - m, h - 1 - m], r - m // 2, fill=255)
    im.paste(tela, (0, 0), mascara)
    d.rounded_rectangle([m * 2, m * 2, w - 1 - m * 2, h - 1 - m * 2], r - m, outline=(255, 216, 130, 255), width=max(1, w // 66))
    lado = w * 30 // 66
    placa = [(w - lado) // 2, (h - lado) // 2, (w + lado) // 2, (h + lado) // 2]
    d.ellipse([placa[0] - m, placa[1] - m, placa[2] + m, placa[3] + m], fill=(255, 216, 130, 255))
    d.ellipse(placa, fill=(122, 18, 32, 255))
    im.paste((255, 226, 150, 255), (placa[0] + lado // 6, placa[1] + lado // 6), pica(lado - lado // 3))
    return im


def letrero():
    """Lo que se lee pintado en el tapete, en arco, entre sus dos hilos. Es un dibujo y no texto del juego, que al girar las letras les deja los bordes rotos."""
    e = PUNTOS * VECES
    w, h = LETRERO[0] * e, LETRERO[1] * e
    im = Image.new("RGBA", (w, h))
    r, medio = 620 * e, w / 2
    cy = SUBE * e - r

    def pintar(capa, color):
        otra = Image.new("RGBA", (w, h), color)
        otra.putalpha(capa)
        im.alpha_composite(otra)

    def hilo(de, alfa, color):
        capa = Image.new("L", (w, h))
        q = ImageDraw.Draw(capa)
        n = 160
        for k in range(n):
            a, b = ((k + v) / n - 0.5 for v in (0, 1))
            p = [(medio + de * math.sin(0.58 * x), cy + de * math.cos(0.58 * x)) for x in (a, b)]
            q.line(p, fill=round(alfa * max(0, math.cos(0.58 * 5 * (a + b) / 2))), width=round(1.25 * e))
        pintar(capa, color)

    def arco(t, letra, ancho, de, alfa, color):
        """@param ancho lo que mide el texto entero, en unidades"""
        f = ImageFont.truetype(str(letra), 200)
        f = ImageFont.truetype(str(letra), round(200 * ancho * e / f.getlength(t)))
        van, capa = -f.getlength(t) / 2, Image.new("L", (w, h))
        for c in t:
            mide = f.getlength(c)
            a = (van + mide / 2) / de
            van += mide
            if c == " ":
                continue
            lado = 2 * f.size
            una = Image.new("L", (lado, lado))
            ImageDraw.Draw(una).text((lado / 2, lado / 2), c, font=f, fill=alfa, anchor="ms")
            una = una.rotate(math.degrees(a), Image.Resampling.BICUBIC)
            x, y = round(medio + de * math.sin(a) - lado / 2), round(cy + de * math.cos(a) - lado / 2)
            capa.paste(ImageChops.lighter(una, capa.crop((x, y, x + lado, y + lado))), (x, y))
        pintar(capa, color)

    hilo(r - 19 * e, 130, (236, 190, 96))
    hilo(r + 24 * e, 130, (236, 190, 96))
    letras = Path(__file__).parent / "letras"
    arco("Veintiuna con dos cartas paga 6 a 5", letras / "fredoka.ttf", 250, r + 2 * e, 225, (255, 223, 148))
    arco("La casa se planta con 17", letras / "fredoka_fina.ttf", 146, r + 17 * e, 185, (232, 244, 228))
    im = im.resize((LETRERO[0] * PUNTOS, LETRERO[1] * PUNTOS), Image.Resampling.LANCZOS)
    # Lo que no se ve también es dorado: si no, al suavizarlo, las letras salen con un borde negro.
    vacio = im.getchannel("A").point(lambda v: 255 if v == 0 else 0)
    im.paste((250, 222, 150, 0), (0, 0), vacio)
    return im


def main():
    carpeta = RES / "textures/gui/naipe"
    carpeta.mkdir(parents=True, exist_ok=True)
    l = {q.__name__: blanco(q(n * VECES)).resize((n, n), Image.Resampling.LANCZOS) for n, qs in ((PALO, (pica, corazon, trebol, rombo)), (FIGURA, (rey, dama, paje))) for q in qs}
    l["letrero"] = letrero()
    l["dorso"] = dorso(DORSO[0] * VECES, DORSO[1] * VECES).resize(DORSO, Image.Resampling.LANCZOS)
    for nombre, im in l.items():
        im.save(carpeta / f"{nombre}.png", optimize=True)
        (carpeta / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


if __name__ == "__main__":
    main()
