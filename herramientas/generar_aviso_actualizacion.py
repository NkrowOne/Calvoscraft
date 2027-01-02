#!/usr/bin/env python3
"""Dibuja el aviso de que llega una actualización: Ivy con casco y mazo, la cuenta atrás y una barra dorada que se va gastando.

Como generar_aviso_reinicio.py, va en letras propias en el nombre de una barra de jefe (juego/Reinicio.java). Es más alto que una barra: debajo lleva otra vacía que le guarda el sitio.
La barra de verdad no se ve (sus dibujos, en rosa, van vacíos): la barra entera está en el panel y se tapa desde la derecha con piezas de 1, 2, 4… píxeles y una punta redonda.
"""
import json
import math

from PIL import Image, ImageChops, ImageDraw, ImageFont

import generar_chat
from generar_menu_ivy import AZUL, AZUL2, E, ESPACIOS, FINO, LETRAS, NOCHE, ORO, ORO2, RAIZ, RES, SS, TITULO, Lienzo, piezas, tono
from retrato_ivy_obras import golpes

X, Y, ANCHO, ALTO = -20, 4, 256, 35
#: Hasta dónde llega el hueco de Ivy, y dónde empieza el texto.
RETRATO, TEXTO = 34, 39
#: La barra: su hueco y lo que se ve de ella.
BARRA = (39, 19, 152, 5)
RELOJ = (197, 11, 33, 17)
HUECO = (9, 15, 32)
#: Ivy va aparte, en la barra que guarda el sitio: así se mueve sin enviar otra vez el panel. Cuánto más abajo está esa barra, y el trozo que ocupa Ivy.
DEBAJO, IVY = 19, (X + 1, Y + 1, 53, 33)
#: De dónde saltan las chispas.
CHISPA = (-9, 33)


def dentro(l, im, x, y, w, h, r):
    """Solo lo que cae dentro de esa caja."""
    m = Lienzo(l.x, l.y, l.w, l.h)
    m.caja(x, y, w, h, r, (255, 255, 255))
    im.putalpha(ImageChops.multiply(im.getchannel("A"), m.im.getchannel("A")))
    l.im.alpha_composite(im)


def panel():
    l = Lienzo(X, Y, ANCHO, ALTO)
    l.caja(X, Y, ANCHO, ALTO, 7, (8, 13, 27))
    l.caja(X + .7, Y + .7, ANCHO - 1.4, ALTO - 1.4, 6.3, tono((255, 220, 120), (196, 128, 34), Y, Y + ALTO))
    interior = (X + 1.5, Y + 1.5, ANCHO - 3, ALTO - 3, 5.6)
    l.caja(*interior, tono(AZUL, NOCHE, Y, Y + ALTO + 8))
    # Detrás de Ivy, el cielo de la obra.
    cielo = Lienzo(X, Y, ANCHO, ALTO)
    cielo.caja(X, Y, RETRATO - X, ALTO, 0, tono((94, 178, 245), (38, 88, 156), Y, Y + ALTO))
    cielo.disco(4, 26, 21, (255, 255, 255, 26))
    cielo.disco(4, 26, 14, (255, 255, 255, 30))
    dentro(l, cielo.im, *interior)
    l.caja(RETRATO - .5, Y + 1.5, 1, ALTO - 3, 0, (255, 204, 77, 150))
    x, y, w, h = BARRA
    l.caja(x, y, w, h, 2.5, HUECO)
    l.caja(x + .8, y + .8, w - 1.6, h - 1.6, 1.7, tono(ORO, ORO2, y, y + h))
    l.caja(*RELOJ, 5, tono((255, 220, 120), (196, 128, 34), RELOJ[1], RELOJ[1] + RELOJ[3]))
    l.caja(RELOJ[0] + .7, RELOJ[1] + .7, RELOJ[2] - 1.4, RELOJ[3] - 1.4, 4.4, HUECO)
    return l.lista()


def posturas():
    """Ivy en cada postura, recortada con la esquina del panel y con chispas cuando golpea."""
    interior = (X + 1.5, Y + 1.5, RETRATO - 2 - X, ALTO - 3, 5.6)
    medio, abajo = (X + 1.5 + RETRATO) / 2, Y + ALTO - 1.5
    for n, (ivy, (x0, y0, x1, y1)) in enumerate(golpes(round(31 * E * SS))):
        l = Lienzo(*IVY)
        px = E * SS
        capa = Image.new("RGBA", l.im.size)
        capa.paste(ivy, (round((medio - IVY[0]) * px - (x0 + x1) / 2), round((abajo - IVY[1]) * px) - y1))
        dentro(l, capa, *interior)
        for i in range(5 if n in (4, 5) else 0):
            a, lejos = math.pi * (i + .5) / 5, 5 + 3.4 * (n - 4)
            lado = 1.5 if n == 4 else 1
            l.caja(CHISPA[0] - math.cos(a) * lejos - lado / 2, CHISPA[1] - math.sin(a) * lejos * .8 - lado / 2, lado, lado, 0, ((255, 255, 255), (255, 214, 100))[i % 2])
        im = l.lista()
        im.putpixel((im.width - 1, im.height - 1), (0, 0, 0, 3))  # el juego mide cada letra hasta su último punto
        yield im


def cuadros():
    """La cara de Ivy con casco para quien no tiene ni modpack ni gráficos: cada cuadro es una letra de Minecraft con su color. Filas centradas, de arriba abajo."""
    cara = generar_chat.cara("ivy")
    filas = [["ffc828", "ffc828", "ffe882", "ffe882", "ffc828", "ffc828"], ["ffc828", "ffc828", "ffc828", "ffe882", "ffe882", "ffc828", "ffc828", "ffc828"], ["ce9014"] * 10]
    # Sin las cejas, que en tan pocos cuadros la hacen parecer enfadada, y con la boca a la vista.
    filas += [["%02x%02x%02x" % (c if sum(c) > 150 else (255, 226, 208)) for c in (cara.getpixel((x, y))[:3] for x in range(8))] for y in range(2, 8)]
    filas[-1][3:5] = ["d9646e"] * 2
    return " ".join(",".join(f) for f in filas)


def main():
    for viejo in (RES / "textures/font").glob("actualizacion_*.png"):
        viejo.unlink()
    prov = [{"type": "space", "advances": ESPACIOS}]
    fondo = piezas(panel(), X, Y, iter(range(0xE300, 0xE340)), prov, "actualizacion_panel")
    tapas = ""
    for i in range(7):  # una letra de más de 256 puntos no cabe en el juego
        x, y, w, h = BARRA
        im = Image.new("RGBA", (2 ** i * E, h * E))
        ImageDraw.Draw(im).rectangle((0, 2, im.width, im.height - 3), fill=HUECO)
        im.save(RES / f"textures/font/actualizacion_tapa_{i}.png", optimize=True)
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/actualizacion_tapa_{i}.png", "height": h, "ascent": TITULO[1] - y, "chars": [chr(0xE340 + i)]})
        tapas += chr(0xE340 + i)
    # La punta: tapa las dos esquinas de donde se corta la barra.
    im = Image.new("RGBA", (2 * E * 8, h * E * 8), HUECO)
    r = 1.7 * E * 8
    ImageDraw.Draw(im).rectangle((0, 0, im.width - r, im.height), fill=(*HUECO, 0))
    ImageDraw.Draw(im).ellipse((im.width - 2 * r, im.height / 2 - r, im.width, im.height / 2 + r), fill=(*HUECO, 0))
    im.paste((*HUECO, 0), (0, 0, im.width, 2 * 8))
    im.paste((*HUECO, 0), (0, im.height - 2 * 8, im.width, im.height))
    im.resize((2 * E, h * E), Image.Resampling.BOX).save(RES / "textures/font/actualizacion_punta.png", optimize=True)
    prov.append({"type": "bitmap", "file": "calvoscraft:font/actualizacion_punta.png", "height": h, "ascent": TITULO[1] - y, "chars": [chr(0xE350)]})
    ivy = ""
    for i, im in enumerate(posturas()):
        im.save(RES / f"textures/font/actualizacion_ivy_{i}.png", optimize=True)
        ivy += chr(0xE360 + i)
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/actualizacion_ivy_{i}.png", "height": IVY[3], "ascent": TITULO[1] - IVY[1] + DEBAJO, "chars": [ivy[-1]]})
    fuentes = RES / "font"
    (fuentes / "actualizacion.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (("titulo", 9.6, 15.2), ("frase", 6.6, 31.2), ("tiempo", 12, 23.9)):
        (fuentes / f"actualizacion_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (RAIZ / "mod/src/main/resources/calvoscraft/aviso_actualizacion.json").write_text(json.dumps({
        "panel": fondo, "ivy": ivy, "ivy_sitio": [IVY[0], IVY[2]], "tapas": tapas, "ancho": ANCHO, "texto": TEXTO, "punta": chr(0xE350), "barra": [BARRA[0] + 1, BARRA[2] - 2], "reloj": RELOJ[0] + RELOJ[2] / 2, "medidas": medidas, "cuadros": cuadros(),
    }) + "\n")
    # El rosa de las barras de jefe no lo usa nada más del servidor.
    barras = RES.parent / "minecraft/textures/gui/sprites/boss_bar"
    for n in ("background", "progress"):
        Image.new("RGBA", (182, 5)).save(barras / f"pink_{n}.png", optimize=True)


if __name__ == "__main__":
    main()
