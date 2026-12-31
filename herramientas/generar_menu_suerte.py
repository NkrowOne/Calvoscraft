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
from PIL import Image, ImageEnhance, ImageFilter

from esculpir_suerte import APUESTAS, RAIZ, RES, dibujo
from retrato_ivy import Foto

DESTINO = RES / "textures/gui/suerte"
SALA = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/SalaSuerte.java").read_text()
TEMAS = re.findall(r'"(\w+)"', re.search(r"TEMAS = List\.of\((.+?)\)", SALA)[1])
FIGURAS = [[float(v.strip(" F")) for v in q.split(",")] for q in re.findall(r"\{([^{}]+)\}", re.search(r"FIGURAS = \{(.+)\};", SALA)[1])]
LADO, MAQUINA, CABECERA = 96, 240, (1260, 156)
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
