#!/usr/bin/env python3
"""Los dibujos de las ventanas de las tragaperras (Suerte.java): cada símbolo con volumen, la máquina de cada estilo y sus símbolos en la cabecera.

  python3 herramientas/generar_menu_suerte.py [hoja.png]   con una ruta, guarda además una hoja con todos para revisarlos

Los símbolos son los de los carretes: hay que pasarlo después de esculpir_suerte.py.
"""
import json
import math
import re
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter

from esculpir_suerte import APUESTAS, RAIZ, RES, dibujo
from retrato_ivy import Foto

DESTINO = RES / "textures/gui/suerte"
SALA = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/SalaSuerte.java").read_text()
TEMAS = re.findall(r'"(\w+)"', re.search(r"TEMAS = List\.of\((.+?)\)", SALA)[1])
FIGURAS = [[float(v.strip(" F")) for v in q.split(",")] for q in re.findall(r"\{([^{}]+)\}", re.search(r"FIGURAS = \{(.+)\};", SALA)[1])]
LADO, MAQUINA, CABECERA = 96, 240, (1260, 156)
#: El cartel del bote y su marco, en las unidades de VentanaPropia.Cartel, y los puntos de cada una.
CARTEL, MARCO, PUNTOS = (324, 92), 11, 3
#: Las cabezas son cubos y se ven gordas; lo demás, algo más fino. En partes de su ancho.
CABEZAS = {("animales", i) for i in range(1, 6)} | {("creeper", 1), ("creeper", 2), ("nether", 4)}


def con_volumen(tema, i, lado=LADO, vuelta=24, cabeceo=14):
    """El símbolo, girado un poco hacia un lado y con canto."""
    n = lado * 3
    im = dibujo(tema, i, 80)
    im = im.resize((n, n), Image.Resampling.LANCZOS if tema == "clasica" else Image.Resampling.NEAREST)
    im = im.crop(im.getbbox())
    fondo = 0.5 if (tema, i) in CABEZAS else 0.16
    a, b = math.radians(vuelta), math.radians(cabeceo)
    w, h = round(im.width * math.cos(a)), round(im.height * math.cos(b))
    im = im.resize((w, h), Image.Resampling.LANCZOS if tema == "clasica" else Image.Resampling.NEAREST)
    hondo = fondo * n
    dx, dy = hondo * math.sin(a), hondo * math.sin(b)
    lienzo = Image.new("RGBA", (w + math.ceil(dx) + 2, h + math.ceil(dy) + 2))
    pasos = max(2, math.ceil(max(dx, dy)))
    alfa = im.getchannel("A").point(lambda v: 255 if v > 200 else 0)
    # El canto, del color de la figura y no de su borde oscuro.
    canto = ImageEnhance.Brightness(im.convert("RGB").filter(ImageFilter.MaxFilter(n // 7 | 1))).enhance(0.6)
    for k in range(pasos, 0, -1):
        lienzo.paste(canto, (round(dx * k / pasos), round(dy - dy * k / pasos) + 0), alfa)
    lienzo.alpha_composite(im, (0, round(dy)))
    # La luz entra por arriba.
    luz = np.asarray(lienzo).astype(float)
    luz[..., :3] *= np.linspace(1.08, 0.94, lienzo.height)[:, None, None]
    lienzo = Image.fromarray(np.clip(luz, 0, 255).astype(np.uint8), "RGBA")
    cabe = lado - 4
    e = cabe / max(lienzo.size)
    lienzo = lienzo.resize((max(1, round(lienzo.width * e)), max(1, round(lienzo.height * e))), Image.Resampling.LANCZOS)
    salida = Image.new("RGBA", (lado, lado))
    salida.alpha_composite(lienzo, ((lado - lienzo.width) // 2, (lado - lienzo.height) // 2))
    return salida


def maquina(tema):
    """La máquina entera, con las tres coronas a la vista. Las medidas son las de SalaSuerte.java, vistas desde delante."""
    f = Foto(MAQUINA, 82, -99, math.radians(-24), math.radians(9))
    f.modelo(f"suerte/maquina_{tema}", np.zeros(3))
    for i in range(3):
        f.modelo(f"suerte/carrete_{tema}_{i}", np.array([(1 - i) * 7.9, 3, 0.8]))
    f.modelo(f"suerte/palanca_{tema}", np.array([-17.0, -3, -3]))
    alto, delante, talla = FIGURAS[TEMAS.index(tema)]
    if talla:
        f.modelo(f"suerte/remate_{tema}", np.array([0, alto + 12 * talla - 24, -delante]) + 8 - 8 * talla, talla)
    im = f.revelar()
    im = im.crop(im.getbbox())
    e = MAQUINA / max(im.size)
    im = im.resize((round(im.width * e), round(im.height * e)), Image.Resampling.LANCZOS)
    s = Image.new("RGBA", (MAQUINA, MAQUINA))
    s.alpha_composite(im, ((MAQUINA - im.width) // 2, MAQUINA - im.height))
    return s


def cabecera(tema):
    """Los símbolos de esa máquina, sueltos por la derecha de la cabecera."""
    w, h = CABECERA
    s = Image.new("RGBA", CABECERA)
    azar = np.random.default_rng(TEMAS.index(tema) + 3)
    for x, y, lado, i, a in ((0.27, 0.66, 60, 5, 0.35), (0.37, 0.30, 70, 4, 0.5), (0.46, 0.74, 84, 3, 0.7), (0.56, 0.34, 92, 2, 0.85), (0.68, 0.64, 116, 1, 1), (0.81, 0.42, 128, 0, 1)):
        im = con_volumen(tema, i, lado).rotate(azar.uniform(-14, 14), Image.Resampling.BICUBIC, expand=True)
        sombra = Image.new("RGBA", im.size, (0, 0, 0, 0))
        sombra.putalpha(im.getchannel("A").point(lambda v: v * 0.45))
        cx, cy = round(x * w - im.width / 2), round(y * h - im.height / 2)
        capa = Image.new("RGBA", CABECERA)
        capa.paste(sombra, (cx + 4, cy + 6))
        capa = capa.filter(ImageFilter.GaussianBlur(4))
        encima = Image.new("RGBA", CABECERA)
        encima.paste(im, (cx, cy))
        capa.alpha_composite(encima)
        capa.putalpha(capa.getchannel("A").point(lambda v: v * a))
        s.alpha_composite(capa)
    return s


def cartel():
    """El cartel del bote, como el de la sala: marco de oro con bombillas y fondo azul. Y dos capas con la mitad de las bombillas encendidas, que se turnan."""
    k = PUNTOS * 2
    (w, h), m, aire = CARTEL, MARCO, 8
    alto, ancho = (h + 2 * aire) * k, (w + 2 * aire) * k
    caja = lambda q: (aire * k + q * k, aire * k + q * k, ancho - aire * k - q * k - 1, alto - aire * k - q * k - 1)

    def forma(q, r):
        c = Image.new("L", (ancho, alto))
        ImageDraw.Draw(c).rounded_rectangle(caja(q), r * k, fill=255)
        return c

    def degradado(*colores):
        q = np.linspace(0, len(colores) - 1, alto)
        c = np.stack([np.interp(q, range(len(colores)), [v[i] for v in colores]) for i in range(3)], 1).round().astype(np.uint8)
        return Image.fromarray(np.repeat(c[:, None], ancho, 1), "RGB")

    s = Image.new("RGBA", (ancho, alto))
    sombra = Image.new("RGBA", (ancho, alto), (0, 0, 0, 0))
    sombra.putalpha(ImageChops.offset(forma(0, 4), 0, 3 * k).filter(ImageFilter.GaussianBlur(3 * k)).point(lambda v: v * 0.6))
    s.alpha_composite(sombra)
    s.paste((74, 40, 8), (0, 0), forma(0, 4))
    s.paste(degradado((255, 243, 190), (255, 206, 92), (226, 150, 40), (150, 88, 18)), (0, 0), forma(1, 3))
    s.paste(degradado((250, 196, 84), (240, 172, 58), (232, 160, 48), (255, 214, 116)), (0, 0), forma(2.2, 2.4))
    s.paste((92, 50, 10), (0, 0), forma(m - 1.4, 2))
    # El fondo: más claro en el centro, con rayos que salen de la cantidad.
    y, x = np.mgrid[0:alto, 0:ancho].astype(float)
    x, y = (x - ancho / 2) / (ancho / 2), (y - alto * 0.56) / (alto / 2)
    lejos = np.clip(1 - np.hypot(x * 1.05, y * 0.8), 0, 1)
    rayos = np.clip(np.sin(np.arctan2(y * h, x * w) * 22) * 6, -1, 1) * 0.5 + 0.5
    luz = np.clip(lejos ** 1.2 * 0.75 + rayos * 0.16 * np.clip(lejos * 1.6, 0, 1), 0, 1)[..., None]
    azul = np.array((13, 22, 58)) * (1 - luz) + np.array((58, 104, 208)) * luz
    s.paste(Image.fromarray(azul.round().astype(np.uint8), "RGB"), (0, 0), forma(m, 1.5))
    # La sombra que deja el marco sobre el fondo.
    dentro = forma(m, 1.5)
    canto = Image.new("RGBA", (ancho, alto))
    canto.putalpha(ImageChops.multiply(dentro, ImageChops.invert(ImageChops.offset(dentro, 0, round(1.6 * k)).filter(ImageFilter.GaussianBlur(1.8 * k)))).point(lambda v: v * 0.75))
    s.alpha_composite(canto)
    # Las bombillas, repartidas por el centro del marco.
    a, b = w - m, h - m
    nx, ny = round(a / 13 / 2) * 2, round(b / 13 / 2) * 2
    sitios = [(i * a / nx, 0) for i in range(nx)] + [(a, i * b / ny) for i in range(ny)] + [(a - i * a / nx, b) for i in range(nx)] + [(0, b - i * b / ny) for i in range(ny)]
    luces = [Image.new("RGBA", (ancho, alto)) for _ in range(2)]
    halos = [Image.new("L", (ancho, alto)) for _ in range(2)]
    for i, (px, py) in enumerate(sitios):
        px, py = (aire + m / 2 + px) * k, (aire + m / 2 + py) * k
        ronda = lambda d, r, c, dx=0, dy=0: d.ellipse((px + dx * k - r * k, py + dy * k - r * k, px + dx * k + r * k, py + dy * k + r * k), fill=c)
        d = ImageDraw.Draw(s)
        ronda(d, 3.5, (110, 60, 12, 255))
        ronda(d, 2.8, (196, 112, 30, 255))
        ronda(d, 1.1, (236, 172, 90, 255), -0.8, -0.9)
        ronda(ImageDraw.Draw(halos[i % 2]), 5.4, 255)
        d = ImageDraw.Draw(luces[i % 2])
        ronda(d, 2.9, (255, 226, 120, 255))
        ronda(d, 2.0, (255, 250, 222, 255))
    hechas = {"cartel_bote": s}
    for i in range(2):
        halo = Image.new("RGBA", (ancho, alto), (255, 214, 96, 0))
        halo.putalpha(halos[i].filter(ImageFilter.GaussianBlur(2.6 * k)).point(lambda v: v * 0.85))
        halo.alpha_composite(luces[i])
        hechas[f"cartel_luces_{i}"] = halo
    return {n: im.resize((ancho // 2, alto // 2), Image.Resampling.LANCZOS) for n, im in hechas.items()}


def guardar(nombre, im):
    im.save(DESTINO / f"{nombre}.png", optimize=True)
    (DESTINO / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def tema_entero(t):
    q = {f"{t}_{i}_3d": con_volumen(t, i) for i in range(6)} | {f"maquina_{t}": maquina(t), f"cabecera_{t}": cabecera(t)}
    for nombre, im in q.items():
        guardar(nombre, im)
    return t, q


if __name__ == "__main__":
    assert set(TEMAS) == set(APUESTAS)
    with ProcessPoolExecutor() as turno:
        hechos = dict(turno.map(tema_entero, TEMAS))
    letrero = cartel()
    for nombre, im in letrero.items():
        guardar(nombre, im)
    if len(sys.argv) > 1:
        hoja = Image.new("RGB", (6 * 100 + 250 + 1270, 250 * len(TEMAS)), (42, 38, 35))
        for y, t in enumerate(TEMAS):
            for i in range(6):
                im = hechos[t][f"{t}_{i}_3d"]
                hoja.paste(im, (i * 100, y * 250 + 70), im)
            m, c = hechos[t][f"maquina_{t}"], hechos[t][f"cabecera_{t}"]
            hoja.paste(m, (605, y * 250), m)
            hoja.paste((140, 98, 28), (855, y * 250 + 40, 855 + 1260, y * 250 + 196))
            hoja.paste(c, (855, y * 250 + 40), c)
        hoja.save(sys.argv[1])
