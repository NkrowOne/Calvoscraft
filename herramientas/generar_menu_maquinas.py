#!/usr/bin/env python3
"""Los dibujos de las ventanas de la Megaloot, La Veta y La Caída: la máquina, de pie en la cabecera; lo que da, suelto por la derecha; y el tablero de cada una, que llena cliente/TableroPremios.java.

  python3 herramientas/generar_menu_maquinas.py [hoja.png]   con una ruta, guarda además una hoja con todos para revisarlos

Va después de esculpir_maquinas.py. Es lo mismo que hace generar_menu_suerte.py con las tragaperras, y usa sus funciones.
"""
import json
import math
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

import generar_menu_suerte as menu
from bedrock_maquinas import numeros
from esculpir_suerte import RES, simbolo
from esculpir_suerte import dibujo as de_tragaperras
from retrato_ivy import Foto, giro

#: De atrás hacia delante, del final al principio: los dibujos de la cabecera de cada una.
SUELTOS = {
    "mega": ("corona", ("materiales", 1), ("objetos", 1), "esmeralda", "manzana", "oro"),
    "veta": (("materiales", 1), ("materiales", 2), ("materiales", 3), ("materiales", 5), ("materiales", 3), ("materiales", 5)),
    "caida": ("moneda",) * 6,
}


def dibujo(tema, i, lado):
    q = SUELTOS[tema][i]
    if q == "moneda":
        im = Image.open(RES / "textures/gui/monedas/moneda.png").convert("RGBA")
        im = im.crop(im.getbbox())
        return im.resize((lado, lado), Image.Resampling.LANCZOS)
    return simbolo(q, lado) if isinstance(q, str) else de_tragaperras(*q, lado)


class Retrato(Foto):
    def pieza(self, ruta, sitio, escala, gira=np.eye(3)):
        """Una pieza girada alrededor de su centro."""
        modelo = json.loads((RES / f"models/item/{ruta}.json").read_text())
        laminas = {}
        for k, v in modelo["textures"].items():
            im = np.asarray(Image.open(RES / f"textures/{v.split(':')[1]}.png").convert("RGBA")).astype(float)
            laminas[k] = im[:im.shape[0] // 2] if (RES / f"textures/{v.split(':')[1]}.png.mcmeta").exists() else im  # de las que parpadean, el primer fotograma
        for e in modelo["elements"]:
            suyo, eje = np.eye(3), np.full(3, 8.0)
            if "rotation" in e:
                suyo, eje = giro(e["rotation"]["axis"], math.radians(e["rotation"]["angle"])), np.array(e["rotation"]["origin"], float)
            for cara, c in e["faces"].items():
                self.cara(cara, e["from"], e["to"], laminas[c["texture"][1:]], [q / 16 for q in c["uv"]], gira @ suyo, eje, np.array(sitio) + gira @ (eje - 8) * escala - eje * escala, escala)


def mega(f):
    cabe, radio, bisagra, abierta, alto, sale, entre = numeros("MaquinaMegaloot", "CABE", "RADIO", "BISAGRA", "ABIERTA", "RODILLO", "SALE", "ENTRE")
    f.pieza("casino/mega", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/mega_botin", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/mega_tapa", (0, bisagra[0], -bisagra[1]), 1 / cabe, giro("x", math.radians(abierta)))
    for i in range(5):
        f.pieza(f"casino/rodillo_{i}", (-(i - 2) * entre, alto, -sale), 1 / cabe)


def veta(f):
    cabe, izquierda, abajo, lado, cara = numeros("MaquinaVeta", "CABE", "IZQUIERDA", "ABAJO", "LADO", "CARA")
    f.pieza("casino/veta", (0, 24 / cabe, 0), 1 / cabe)
    azar = np.random.default_rng(5)
    for i, m in enumerate((5, 3, 5, 5, 2, 3, 5, 1, 5, 3, 5, 2, 3, 5, 5, 5, 5, 3, 1, 5, 2, 5, 5, 3, 5)):
        piedra = np.full((16, 16, 4), 255.0)
        piedra[..., :3] = azar.normal(126, 7, (16, 16, 1))
        im = Image.fromarray(np.clip(piedra, 0, 255).astype(np.uint8), "RGBA").resize((64, 64), Image.Resampling.NEAREST)
        im.alpha_composite(de_tragaperras("materiales", m, 48), (8, 8))
        x, y = -(izquierda + lado * (i % 5 + 0.5)), abajo + lado * (i // 5 + 0.5)
        f.cara("north", [x - lado / 2 + 0.1, y - lado / 2 + 0.1, -cara], [x + lado / 2 - 0.1, y + lado / 2 - 0.1, -cara], np.asarray(im).astype(float), (0, 0, 1, 1))


def caida(f):
    cabe, radio, sale = numeros("MaquinaCaida", "CABE", "RADIO", "SALE")
    f.pieza("casino/caida", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/bola", (1.5, 36, -sale), 1.5 * radio / 3.7)


def maquina(pinta, alto=66):
    f = Retrato(menu.MAQUINA, alto, -99, math.radians(-24), math.radians(-8))
    pinta(f)
    im = f.revelar()
    im = im.crop(im.getbbox())
    e = menu.MAQUINA / max(im.size)
    im = im.resize((round(im.width * e), round(im.height * e)), Image.Resampling.LANCZOS)
    s = Image.new("RGBA", (menu.MAQUINA,) * 2)
    s.alpha_composite(im, ((menu.MAQUINA - im.width) // 2, menu.MAQUINA - im.height))
    return s


# --- Los tableros de las ventanas -------------------------------------------------------------------------------------
# Las medidas, en las unidades de la ventana, son las de TableroPremios.java. Cada unidad son tres puntos, y se dibuja al doble.

ALTO, PUNTOS = 206, 3
K = PUNTOS * 2


def _lienzo(w):
    return Image.new("RGBA", (w * K, ALTO * K))


def _forma(w, x0, y0, x1, y1, r):
    c = Image.new("L", (w * K, ALTO * K))
    ImageDraw.Draw(c).rounded_rectangle((x0 * K, y0 * K, x1 * K - 1, y1 * K - 1), r * K, fill=255)
    return c


def _tono(w, *colores):
    """De arriba abajo, de un color a otro."""
    h = ALTO * K
    q = np.linspace(0, len(colores) - 1, h)
    c = np.stack([np.interp(q, range(len(colores)), [v[i] for v in colores]) for i in range(3)], 1).round().astype(np.uint8)
    return Image.fromarray(np.repeat(c[:, None], w * K, 1), "RGB")


def _hundido(s, dentro, fuerza=0.75):
    """La sombra que deja el marco sobre lo de dentro."""
    sombra = Image.new("RGBA", s.size)
    lejos = ImageChops.offset(dentro, 0, round(2 * K)).filter(ImageFilter.GaussianBlur(2.4 * K))
    sombra.putalpha(ImageChops.multiply(dentro, ImageChops.invert(lejos)).point(lambda v: v * fuerza))
    s.alpha_composite(sombra)


def bombillas(w, m):
    """Dónde va cada una, repartidas por el centro del marco. TableroPremios.java hace la misma cuenta."""
    a, b = w - m, ALTO - m
    nx, ny = round(a / 28) * 2, round(b / 28) * 2
    return [(m / 2 + x, m / 2 + y) for x, y in [(i * a / nx, 0) for i in range(nx)] + [(a, i * b / ny) for i in range(ny)] + [(a - i * a / nx, b) for i in range(nx)] + [(0, b - i * b / ny) for i in range(ny)]]


def dorado(w, m, fondo):
    """Un marco de oro con bombillas apagadas, como el del cartel del bote. @param fondo lo que se ve dentro"""
    s = _lienzo(w)
    s.paste((74, 40, 8), (0, 0), _forma(w, 0, 0, w, ALTO, 5))
    s.paste(_tono(w, (255, 243, 190), (255, 206, 92), (226, 150, 40), (150, 88, 18)), (0, 0), _forma(w, 1, 1, w - 1, ALTO - 1, 4))
    s.paste(_tono(w, (250, 196, 84), (240, 172, 58), (232, 160, 48), (255, 214, 116)), (0, 0), _forma(w, 2.2, 2.2, w - 2.2, ALTO - 2.2, 3))
    s.paste((92, 50, 10), (0, 0), _forma(w, m - 1.4, m - 1.4, w - m + 1.4, ALTO - m + 1.4, 3))
    dentro = _forma(w, m, m, w - m, ALTO - m, 2.4)
    s.paste(fondo, (0, 0), dentro)
    _hundido(s, dentro)
    d = ImageDraw.Draw(s)
    for x, y in bombillas(w, m):
        _apagada(d, x, y)
    return s


def _apagada(d, x, y):
    for r, c, ox, oy in ((3.7, (110, 60, 12), 0, 0), (3, (196, 112, 30), 0, 0), (1.1, (236, 172, 90), -0.9, -1)):
        d.ellipse(((x + ox - r) * K, (y + oy - r) * K, (x + ox + r) * K, (y + oy + r) * K), fill=c)


def bombilla(encendida):
    """Encendida, con su halo."""
    n = 18 * K
    if not encendida:
        s = Image.new("RGBA", (n, n))
        _apagada(ImageDraw.Draw(s), 9, 9)
        return s
    halo, luz = Image.new("L", (n, n)), Image.new("RGBA", (n, n))
    for im, r, c in ((halo, 5.6, 255), (luz, 3.1, (255, 226, 120, 255)), (luz, 2.1, (255, 250, 222, 255))):
        ImageDraw.Draw(im).ellipse((n / 2 - r * K, n / 2 - r * K, n / 2 + r * K, n / 2 + r * K), fill=c)
    s = Image.new("RGBA", (n, n), (255, 214, 96, 0))
    s.putalpha(halo.filter(ImageFilter.GaussianBlur(2 * K)).point(lambda v: v * 0.8))
    s.alpha_composite(luz)
    return s


def tablero_caida():
    w, m = 414, 12
    filas = int(numeros("MaquinaCaida", "FILAS")[0])
    y, x = np.mgrid[0:ALTO * K, 0:w * K].astype(float)
    lejos = np.clip(1 - np.hypot((x / (w * K) - 0.5) * 1.5, (y / (ALTO * K) - 0.3) * 1.15), 0, 1)[..., None]
    azul = np.array((16, 26, 66)) * (1 - lejos) + np.array((48, 88, 190)) * lejos
    s = dorado(w, m, Image.fromarray(azul.round().astype(np.uint8), "RGB"))
    paso = (w - 2 * m) / (filas + 1)
    sombras = Image.new("L", s.size)
    clavos = [(w / 2 + (k - f / 2) * paso, 32 + f * 10.6) for f in range(filas) for k in range(f + 1)]
    q = ImageDraw.Draw(sombras)
    for cx, cy in clavos:
        q.ellipse(((cx - 2.4) * K, (cy - 0.6) * K, (cx + 2.8) * K, (cy + 4.6) * K), fill=150)
    capa = Image.new("RGBA", s.size)
    capa.putalpha(sombras.filter(ImageFilter.GaussianBlur(0.8 * K)))
    s.alpha_composite(capa)
    d = ImageDraw.Draw(s)
    for cx, cy in clavos:
        for r, c, ox, oy in ((2.5, (122, 74, 16), 0, 0), (2.1, (240, 184, 72), 0, 0), (1.1, (255, 244, 200), -0.5, -0.6)):
            d.ellipse(((cx + ox - r) * K, (cy + oy - r) * K, (cx + ox + r) * K, (cy + oy + r) * K), fill=c)
    # El embudo por donde entra la bola.
    for lado in (-1, 1):
        for ancho, c in ((4, (122, 74, 16)), (2.8, (246, 196, 88))):
            d.line([((w / 2 + lado * 34) * K, 15 * K), ((w / 2 + lado * 9) * K, 25 * K)], fill=c, width=round(ancho * K))
    return s


def tablero_veta():
    """El marco de madera de la máquina, con sus herrajes. Por el hueco se ve la pared."""
    w = 186
    azar = np.random.default_rng(3)
    s = _lienzo(w)

    def viga(x0, y0, x1, y1, de_pie=False):
        largo, grueso = ((y1 - y0), (x1 - x0)) if de_pie else ((x1 - x0), (y1 - y0))
        n, m = round(largo * 2), round(grueso * 2)  # la veta, en puntos gordos como los de los bloques
        base = np.array((150, 98, 52), float)
        veta = np.repeat(azar.normal(0, 7, (m, n // 14 + 2)), 14, 1)[:, :n] + np.repeat(azar.normal(0, 9, (m, 1)), n, 1) + azar.normal(0, 2, (m, n))
        luz = np.linspace(1.14, 0.80, m)[:, None]
        im = np.clip((base[None, None] + veta[..., None] * (1, 0.8, 0.55)) * luz[..., None], 0, 255)
        im[0] = im[0] * 0.5 + np.array((226, 170, 104)) * 0.5
        im[-1] = im[-1] * 0.45
        im = Image.fromarray(im.astype(np.uint8), "RGB")
        if de_pie:
            im = im.transpose(Image.Transpose.ROTATE_90)
        caja = tuple(round(v * K) for v in (x0, y0, x1, y1))
        ImageDraw.Draw(s).rectangle((caja[0], caja[1], caja[2] - 1, caja[3] - 1), fill=(58, 34, 16))
        g = round(0.8 * K)
        s.paste(im.resize((caja[2] - caja[0] - 2 * g, caja[3] - caja[1] - 2 * g), Image.Resampling.NEAREST), (caja[0] + g, caja[1] + g))

    viga(3, 18, 14, 190, True)
    viga(172, 18, 183, 190, True)
    viga(0, 0, 186, 24)
    viga(0, 184, 186, 206)
    d = ImageDraw.Draw(s)
    for x in (6, 168):  # los herrajes
        for y0, y1 in ((-1, 25), (183, 207)):
            d.rectangle((x * K, y0 * K, (x + 12) * K, y1 * K), fill=(46, 50, 60))
            d.rectangle(((x + 1) * K, (y0 + 1) * K, (x + 11) * K, (y1 - 1) * K), fill=(122, 130, 146))
            d.rectangle(((x + 1) * K, (y0 + 1) * K, (x + 3) * K, (y1 - 1) * K), fill=(164, 172, 188))
            for y in ((y0 + y1) / 2 - 6, (y0 + y1) / 2 + 6):
                d.ellipse(((x + 4.2) * K, (y - 1.8) * K, (x + 7.8) * K, (y + 1.8) * K), fill=(60, 64, 76))
    # La chapa de abajo, donde se lee lo que se gana.
    d.rounded_rectangle((21 * K, 187 * K, 165 * K, 203.4 * K), 2.5 * K, fill=(52, 30, 14))
    d.rounded_rectangle((22 * K, 188 * K, 164 * K, 202.4 * K), 2 * K, fill=(24, 18, 20))
    return s


def bola():
    """La de La Caída."""
    n = menu.LADO * 2
    y, x = (np.mgrid[0:n, 0:n] + 0.5) / n * 2 - 1
    r = np.hypot(x, y) / 0.9
    z = np.sqrt(np.clip(1 - r * r, 0, 1))
    luz = np.clip((-0.45 * x - 0.6 * y) / 0.9 + 0.66 * z, 0, 1)
    brillo = np.clip((-0.36 * x - 0.5 * y) / 0.9 + 0.79 * z, 0, 1) ** 40
    im = np.clip(np.array((236, 44, 58)) * (0.34 + 0.8 * luz)[..., None] + 255 * 0.85 * brillo[..., None], 0, 255)
    a = np.clip((1 - r) * n * 0.45, 0, 1) * 255
    return Image.fromarray(np.dstack([im, a]).astype(np.uint8), "RGBA").resize((menu.LADO,) * 2, Image.Resampling.LANCZOS)


if __name__ == "__main__":
    menu.dibujo = dibujo
    menu.TEMAS += SUELTOS
    hoja = Image.new("RGB", (1530, 250 * len(SUELTOS)), (42, 38, 35))
    for i, (n, f) in enumerate((("mega", mega), ("veta", veta), ("caida", caida))):
        for clase, im, donde in (("maquina", maquina(f), (5, i * 250 + 5)), ("cabecera", menu.cabecera(n), (260, i * 250 + 45))):
            menu.guardar(f"{clase}_{n}", im)
            hoja.paste(im, donde, im)
    for n, im in (("tablero_caida", tablero_caida()), ("tablero_veta", tablero_veta()), ("bombilla", bombilla(True)), ("bombilla_apagada", bombilla(False))):
        menu.guardar(n, im.resize((im.width // 2, im.height // 2), Image.Resampling.LANCZOS))
    menu.guardar("caida_0_3d", bola())
    if len(sys.argv) > 1:
        hoja.save(sys.argv[1])
