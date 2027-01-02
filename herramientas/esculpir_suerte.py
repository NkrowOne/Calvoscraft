#!/usr/bin/env python3
"""La rueda y las tragaperras del Casino: la rueda, las tragaperras y el panel del bote (ver SalaSuerte.java y Suerte.java).

  python3 esculpir_suerte.py [carpeta para las fotos de prueba]

La tragaperras clásica está aquí; las demás, en esculpir_tragaperras.py.
Lo que lleva volumen son esculturas; lo que se lee (los gajos, los símbolos, los rótulos) va pintado en láminas finas.
Los premios se leen de Suerte.java: si cambian allí, basta con repetir este guion y generar_bedrock.py.
Mira hacia z negativa. En la tragaperras, 16 puntos son un bloque; en la rueda y en el bote, los que diga ESCALA.
"""
import json
import math
import re
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

import esculpir_tragaperras as estilos
import esculpir_utileria
from escultor import Escultura, giro
from modelador import RES

RAIZ = Path(__file__).resolve().parent.parent
JAVA = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Suerte.java").read_text()
LETRA = RAIZ / "herramientas/letras/fredoka.ttf"
#: Lo que se agranda cada modelo al ponerlo: las mismas cifras que en SalaSuerte.java.
ESCALA_RUEDA = 2.5

ORO = dict(c=(232, 176, 70), brillo=0.7, metal=1, fino=18)
CREMA = dict(c=(240, 232, 214), brillo=0.25, fino=20)
CUARZO = dict(c=(236, 232, 226), brillo=0.15, veta=True)
AZUL = dict(c=(38, 74, 148), brillo=0.45, fino=22)
HONDO = dict(c=(22, 26, 46), brillo=0.0)
ROJO = dict(c=(214, 48, 46), brillo=0.8, fino=26)
ENCENDIDA, APAGADA = dict(c=(255, 236, 176), luz=True), dict(c=(196, 138, 62), luz=True)
CRISTAL = dict(c=(214, 236, 250), alfa=30, luz=True)
#: El color del mueble clásico.
MUEBLE = (38, 74, 148)

# --- Los premios, tal como están en Suerte.java ------------------------------------------------------------------

SIMBOLOS = ["corona", "diamante", "esmeralda", "oro", "manzana", "carbon"]
CARRETES = [[int(v) for v in f.split(",")] for f in re.findall(r"\{([\d, ]+)\}", re.search(r"CARRETES = \{(.+?)\};", JAVA, re.S)[1])]
TRES = [int(v) for v in re.search(r"TRES = \{([\d, ]+)\}", JAVA)[1].split(",")]
DOS = [int(v) for v in re.search(r"DOS = \{([\d, ]+)\}", JAVA)[1].split(",")]
GAJOS = [int(v) for v in re.search(r"GAJOS = \{([-\d, ]+)\}", JAVA)[1].split(",")]
FICHA, OTRA = -1, -2
FICHAS = int(re.search(r"TIRADAS_FICHA = (\d+);", JAVA)[1])
#: Lo que cuesta cada tragaperras y, en las que no pagan con monedas, cuántos objetos dan tres iguales de cada símbolo.
APUESTAS = {t: int(a) for t, a in re.findall(r'new Tema\("(\w+)", (\d+)', JAVA)}
OBJETOS = {t: [int(n or 0) for n in re.findall(r"null|premio\(Items\.\w+, (\d+)", f)] for t, f in re.findall(r'"(\w+)", new Premio\[\]\[\] \{\s*\{(.+?)\}', JAVA)}
CARAS, RADIO, CARA = 12, 12.4, 2 * 12.4 * math.tan(math.pi / 12)
#: Centro de los carretes en la tragaperras, y cuánto se separan.
CENTRO, ENTRE, ANCHO = (0, 27, 0.8), 7.9, 7.4


def fuente(alto, grosor=700):
    f = ImageFont.truetype(str(LETRA), round(alto))
    try:
        f.set_variation_by_axes([grosor, 100][: len(f.get_variation_axes())])
    except OSError:
        pass
    return f


# --- Los símbolos -------------------------------------------------------------------------------------------------


def _relieve(n, forma, claro, medio, oscuro, borde):
    """Una figura con volumen: borde oscuro, degradado de arriba abajo y un filo de luz. forma(d, f): pinta la silueta con f."""
    m = Image.new("L", (n, n))
    forma(ImageDraw.Draw(m), 255)
    y = np.linspace(0, 1, n)[:, None, None]
    c = np.where(y < 0.5, np.array(claro) * (1 - 2 * y) + np.array(medio) * 2 * y, np.array(medio) * (2 - 2 * y) + np.array(oscuro) * (2 * y - 1))
    im = Image.new("RGBA", (n, n))
    im.paste((*borde, 255), (0, 0), m.filter(ImageFilter.MaxFilter(2 * round(n / 44) + 1)))
    im.paste(Image.fromarray(np.broadcast_to(c, (n, n, 3)).astype(np.uint8)), (0, 0), m)
    luz = Image.fromarray(np.clip(np.asarray(m, int) - np.asarray(Image.fromarray(np.roll(np.asarray(m), round(n / 40), 0)), int), 0, 255).astype(np.uint8))
    im.alpha_composite(Image.merge("RGBA", [Image.new("L", (n, n), 255)] * 3 + [luz.point(lambda v: v * 0.6)]))
    return im


def _poli(n, puntos):
    return [(x * n, y * n) for x, y in puntos]


def simbolo(nombre, lado):
    n = lado * 4
    d = lambda im: ImageDraw.Draw(im)
    if nombre == "corona":
        p = _poli(n, ((0.14, 0.76), (0.08, 0.34), (0.3, 0.53), (0.5, 0.18), (0.7, 0.53), (0.92, 0.34), (0.86, 0.76)))

        def forma(q, f):
            q.polygon(p, fill=f)
            for x, y, r in ((0.08, 0.32, 0.055), (0.5, 0.17, 0.07), (0.92, 0.32, 0.055)):
                q.ellipse(((x - r) * n, (y - r) * n, (x + r) * n, (y + r) * n), fill=f)
        im = _relieve(n, forma, (255, 240, 150), (250, 190, 48), (206, 118, 14), (92, 46, 6))
        q = d(im)
        q.rectangle((0.15 * n, 0.68 * n, 0.85 * n, 0.72 * n), fill=(150, 78, 8))
        for x, c in ((0.3, (62, 150, 232)), (0.5, (226, 48, 60)), (0.7, (62, 150, 232))):
            q.ellipse(((x - 0.05) * n, 0.545 * n, (x + 0.05) * n, 0.645 * n), fill=c, outline=(120, 62, 8), width=n // 90)
            q.ellipse(((x - 0.025) * n, 0.56 * n, (x + 0.005) * n, 0.59 * n), fill=(255, 255, 255))
    elif nombre == "diamante":
        a, b, c_, e = (0.27, 0.2), (0.73, 0.2), (0.93, 0.44), (0.5, 0.86)
        g = (0.07, 0.44)
        im = _relieve(n, lambda q, f: q.polygon(_poli(n, (a, b, c_, e, g)), fill=f), (170, 244, 255), (72, 206, 240), (22, 122, 196), (10, 50, 100))
        q = d(im)
        for puntos, tono in (((a, (0.5, 0.2), (0.35, 0.44)), (226, 252, 255)), (((0.5, 0.2), b, (0.65, 0.44)), (150, 236, 252)), ((g, a, (0.35, 0.44)), (120, 226, 248)), ((b, c_, (0.65, 0.44)), (70, 190, 232)),
                             (((0.35, 0.44), (0.5, 0.2), (0.65, 0.44)), (190, 246, 255)), ((g, (0.35, 0.44), e), (70, 196, 236)), (((0.35, 0.44), (0.65, 0.44), e), (112, 222, 248)), (((0.65, 0.44), c_, e), (30, 134, 206))):
            q.polygon(_poli(n, puntos), fill=tono)
    elif nombre == "esmeralda":
        fuera = ((0.34, 0.13), (0.66, 0.13), (0.86, 0.34), (0.86, 0.66), (0.66, 0.87), (0.34, 0.87), (0.14, 0.66), (0.14, 0.34))
        dentro = tuple((0.5 + (x - 0.5) * 0.56, 0.5 + (y - 0.5) * 0.56) for x, y in fuera)
        im = _relieve(n, lambda q, f: q.polygon(_poli(n, fuera), fill=f), (120, 244, 160), (34, 190, 92), (8, 112, 56), (4, 56, 32))
        q = d(im)
        for i, tono in enumerate(((186, 255, 206), (92, 226, 136), (26, 160, 78), (10, 112, 56), (8, 96, 48), (18, 134, 66), (60, 206, 112), (150, 250, 184))):
            q.polygon(_poli(n, (fuera[i], fuera[(i + 1) % 8], dentro[(i + 1) % 8], dentro[i])), fill=tono)
        q.polygon(_poli(n, dentro), fill=(48, 208, 108))
        q.polygon(_poli(n, (dentro[0], dentro[1], dentro[6], dentro[7])), fill=(112, 240, 156))
    elif nombre == "oro":
        im = Image.new("RGBA", (n, n))
        for x, y in ((0.29, 0.53), (0.71, 0.53), (0.5, 0.2)):
            t = lambda pts: _poli(n, [(x + u * 0.42, y + v * 0.42) for u, v in pts])
            q = d(im)
            q.polygon(t(((-0.34, 0), (0.34, 0), (0.54, 0.72), (-0.54, 0.72))), fill=(94, 50, 6))
            q.polygon(t(((-0.3, 0.05), (0.3, 0.05), (0.35, 0.22), (-0.35, 0.22))), fill=(255, 244, 170))
            q.polygon(t(((-0.36, 0.25), (0.36, 0.25), (0.47, 0.66), (-0.47, 0.66))), fill=(246, 182, 40))
            q.polygon(t(((-0.42, 0.5), (0.42, 0.5), (0.47, 0.66), (-0.47, 0.66))), fill=(214, 134, 18))
    elif nombre == "manzana":
        def forma(q, f):
            for x, y, r, s in ((0.36, 0.52, 0.25, 0.27), (0.64, 0.52, 0.25, 0.27), (0.42, 0.64, 0.21, 0.22), (0.58, 0.64, 0.21, 0.22)):
                q.ellipse(((x - r) * n, (y - s) * n, (x + r) * n, (y + s) * n), fill=f)
        im = _relieve(n, forma, (255, 126, 104), (226, 40, 44), (142, 12, 30), (74, 6, 18))
        q = d(im)
        q.line(_poli(n, ((0.5, 0.36), (0.52, 0.2), (0.57, 0.1))), fill=(96, 56, 24), width=round(n * 0.06))
        hoja = _relieve(n, lambda z, f: z.polygon(_poli(n, ((0.54, 0.27), (0.62, 0.13), (0.8, 0.09), (0.77, 0.22), (0.66, 0.28))), fill=f), (150, 232, 96), (84, 186, 60), (42, 128, 40), (20, 66, 22))
        im.alpha_composite(hoja)
        brillo = Image.new("RGBA", (n, n))
        d(brillo).ellipse((0.2 * n, 0.36 * n, 0.34 * n, 0.54 * n), fill=(255, 255, 255, 170))
        im.alpha_composite(brillo.filter(ImageFilter.GaussianBlur(n / 60)))
    else:
        p = ((0.3, 0.2), (0.62, 0.14), (0.86, 0.36), (0.9, 0.62), (0.7, 0.84), (0.36, 0.86), (0.12, 0.66), (0.12, 0.4))
        im = _relieve(n, lambda q, f: q.polygon(_poli(n, p), fill=f), (110, 118, 136), (60, 66, 82), (30, 32, 44), (10, 12, 20))
        q = d(im)
        c = (0.46, 0.48)
        for i, tono in enumerate(((150, 160, 180), (96, 104, 124), (58, 64, 80), (38, 42, 56), (34, 38, 50), (52, 58, 74), (78, 86, 106), (126, 136, 158))):
            q.polygon(_poli(n, (p[i], p[(i + 1) % 8], c)), fill=tono)
        q.polygon(_poli(n, ((0.34, 0.36), (0.54, 0.31), (0.66, 0.46), (0.58, 0.62), (0.38, 0.62), (0.27, 0.49))), fill=(88, 96, 116))
    return im.resize((lado, lado), Image.Resampling.LANCZOS)


# --- Láminas y modelos --------------------------------------------------------------------------------------------


def tono(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def lamina(z, x0, y0, x1, y1, textura, eje, uv=(0, 0, 16, 16), cara="north"):
    """Un dibujo de cara a quien juega."""
    p = lambda v, i: round(v - eje[i] + 8, 3)
    return {"from": [p(x0, 0), p(y0, 1), p(z, 2)], "to": [p(x1, 0), p(y1, 1), p(z, 2)], "shade_direction_override": "up", "light_emission": 15, "faces": {cara: {"uv": [round(v, 4) for v in uv], "texture": f"#{textura}"}}}


def guardar(ruta, elementos, texturas):
    """texturas: clave -> imagen, lista de imágenes si parpadea o, si es de otra pieza, su nombre."""
    fuera = [q for q in elementos if not all(-16 <= v <= 32 for v in q["from"] + q["to"])]
    assert not fuera, f"{ruta}: Minecraft no carga un modelo con medidas fuera de −16 a 32: {fuera[0]}"
    claves = {}
    for clave, im in texturas.items():
        if isinstance(im, str):
            claves[clave] = im
            continue
        q = f"{ruta}_{clave}" if clave != "t" else ruta
        f = RES / f"textures/item/{q}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        meta = f.with_suffix(".png.mcmeta")
        meta.unlink(missing_ok=True)
        if isinstance(im, list):
            a, b = im
            tira = Image.new("RGBA", (a.width, 2 * a.height))
            tira.paste(a, (0, 0))
            tira.paste(b, (0, a.height))
            meta.write_text(json.dumps({"animation": {"frametime": 12, "height": a.height, "frames": [{"index": 0, "time": 12}, {"index": 1, "time": 12}]}}) + "\n")
            im = tira
        im.save(f, optimize=True)
        claves[clave] = f"calvoscraft:item/{q}"
    for carpeta, dato in (("models/item", {"textures": {**claves, "particle": next(iter(claves.values()))}, "elements": elementos}), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}})):
        f = RES / carpeta / f"{ruta}.json"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(dato, separators=(",", ":")) + "\n")
    print(f"{ruta}: {len(elementos)} rectángulos, {[im[0].size if isinstance(im, list) else im.size for im in texturas.values() if not isinstance(im, str)]}")


def con_bombillas(e, paleta, eje, luces=(ENCENDIDA, APAGADA)):
    """La misma escultura con las bombillas pares encendidas y con las impares: dos dibujos sobre los mismos rectángulos."""
    salida = []
    for a, b in (luces, luces[::-1]):
        e.tallar({**paleta, "par": a, "impar": b})
        salida.append(e.elementos(eje, justo=True))
    assert salida[0][0] == salida[1][0]
    return salida[0][0], [salida[0][1], salida[1][1]]


def texto(d, xy, t, alto, color, filo=0, borde=(0, 0, 0), ancho=None, grosor=700, ancla="mm"):
    f = fuente(alto, grosor)
    while ancho and d.textlength(t, font=f) + 2 * filo > ancho:
        alto *= 0.96
        f = fuente(alto, grosor)
    d.text(xy, t, fill=color, font=f, anchor=ancla, stroke_width=round(filo), stroke_fill=borde)


def monedas(im, xy, n, alto, color, filo=0, borde=(0, 0, 0), ancho=None, ancla="mm", deja=0.16):
    """La moneda de los menús y, a su derecha, cuántas. Es como se escribe un importe en todas las máquinas. `deja`: lo que las separa, en alturas de letra."""
    d, t = ImageDraw.Draw(im), str(n)
    dibujo_ = Image.open(RAIZ / "herramientas/iconos/moneda.png").convert("RGBA")
    dibujo_ = dibujo_.crop(dibujo_.getbbox())
    mide = lambda a: (a * 0.92 * dibujo_.width / dibujo_.height, d.textlength(t, font=fuente(a)) + 2 * filo)
    while ancho and sum(mide(alto)) + deja * alto > ancho:
        alto *= 0.96
    m, largo = mide(alto)
    x, y = xy[0] - ((m + deja * alto + largo) / 2 if ancla[0] == "m" else 0), xy[1]
    q = dibujo_.resize((round(m), round(alto * 0.92)), Image.Resampling.LANCZOS)
    if filo:  # el mismo filo que la letra, para que se vea también sobre dorado
        d.ellipse((x - filo * 0.7, y - q.height / 2 - filo * 0.7, x + q.width + filo * 0.7, y + q.height / 2 + filo * 0.7), fill=borde)
    im.paste(q, (round(x), round(y - q.height / 2)), q)
    texto(d, (x + m + deja * alto + filo, y), t, alto, color, filo, borde, ancla="lm")


# --- La tragaperras -----------------------------------------------------------------------------------------------


def dibujo(tema, i, lado):
    """El símbolo i de ese tema."""
    return simbolo(SIMBOLOS[i], lado) if tema == "clasica" else estilos.simbolo(estilos.TEMAS[tema]["simbolos"][i], lado, lado if lado < 20 else 20)


def carretes(tema):
    """Tres cilindros de doce caras. La cara 0 es la que mira al frente con el carrete a cero; girando, baja hacia quien juega."""
    n = 64
    dibujos = [dibujo(tema, i, 60) for i in range(6)]
    claro, oscuro = ((250, 244, 228), (244, 234, 210)) if tema == "clasica" else estilos.TEMAS[tema]["celda"]
    raya = tono(oscuro, (90, 70, 40), 0.3)
    for k, orden in enumerate(CARRETES):
        assert len(orden) == CARAS
        im = Image.new("RGB", (n * 4, n * 3))
        for i, s in enumerate(orden):
            celda = Image.new("RGB", (n, n), claro if i % 2 == 0 else oscuro)
            q = ImageDraw.Draw(celda)
            q.line((0, 0, n, 0), fill=raya)
            q.line((0, n - 1, n, n - 1), fill=raya)
            sombra = Image.new("RGBA", (n, n))
            sombra.paste((90, 74, 60, 90), (2, 4), dibujos[s].getchannel("A").point(lambda v: v * 0.35))
            celda.paste(sombra, (0, 0), sombra)
            celda.paste(dibujos[s], (2, 2), dibujos[s])
            im.paste(celda, (i % 4 * n, i // 4 * n))
        l = []
        for i in range(CARAS):
            u, v = i % 4 * 4, i // 4 * 16 / 3
            m = 0.02
            l.append({"from": [round(8 - ANCHO / 2, 3), round(8 - CARA / 2, 3), round(8 - RADIO, 3)], "to": [round(8 + ANCHO / 2, 3), round(8 + CARA / 2, 3), round(8 - RADIO, 3)],
                      "rotation": {"origin": [8, 8, 8], "axis": "x", "angle": i * 30 if i <= 6 else i * 30 - 360}, "shade_direction_override": "up", "light_emission": 15,
                      "faces": {"north": {"uv": [round(q, 4) for q in (u + m, v + m, u + 4 - m, v + 16 / 3 - m)], "texture": "#t"}}})
        guardar(f"suerte/carrete_{tema}_{k}", l, {"t": im})


def cuerpo_maquina():
    e = Escultura(((-18, 0, -20), (18, 49, 16)), 0.5)
    b = lambda x0, y0, z0, x1, y1, z1, canto=0.6: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), canto)
    e.pon(b(-16, 0, -15, 16, 2.6, 15, 0.8), "crema")
    e.pon(b(-15.4, 2.4, -14.4, 15.4, 3.6, 14.6, 0.4), "oro")
    e.pon(b(-15, 3, -13.6, 15, 40, 14.4, 1.4), "mueble")
    # La tapa, en arco, con el rótulo por delante.
    e.pon(np.maximum(e.disco((0, 28, 0), 20, 14.4, 1, giro(x=90)), np.maximum(np.abs(e.p[..., 0]) - 15, 35 - e.p[..., 1])), "mueble")
    e.pon(np.maximum.reduce([np.abs(np.hypot(e.p[..., 0], e.p[..., 1] - 28) - 18.2) - 1.3, np.abs(e.p[..., 2] + 14) - 0.8, np.abs(e.p[..., 0]) - 14.8, 36.2 - e.p[..., 1]]), "oro")
    # El hueco de los carretes y el marco de la ventana.
    e.quita(b(-12.1, 13.6, -12.2, 12.1, 40.4, 13.8, 0))
    e.quita(b(-12, 19.4, -20, 12, 34.6, -10, 0.3))
    e.tinta(b(-13, 13, -13, 13, 41, 14, 0), "hondo")
    for y in (19, 35):
        e.pon(b(-13.6, y - 0.8, -14.8, 13.6, y + 0.8, -13, 0.4), "oro")
    for x in (-12.7, 12.7):
        e.pon(b(x - 0.9, 18.2, -14.8, x + 0.9, 35.8, -13, 0.4), "oro")
    for k in (-1, 1):  # entre carrete y carrete
        e.pon(b(k * ENTRE / 2 - 0.4, 19, -13.4, k * ENTRE / 2 + 0.4, 35, -12, 0.2), "oro")
    # La línea de premio.
    for s in (-1, 1):
        q = np.abs(e.p[..., 1] - 27) - np.clip((s * e.p[..., 0] - 10.6) * 0.75, -1, 3)
        e.pon(np.maximum.reduce([q, 11 - s * e.p[..., 0], s * e.p[..., 0] - 13.4, np.abs(e.p[..., 2] + 14.4) - 0.9]), "rojo")
    # La repisa con el botón.
    g = giro(x=-20)
    e.pon(e.bloque((0, 15.8, -13.8), (14.4, 1.4, 3.3), 0.7, g), "crema")
    e.pon(e.bloque((0, 14.9, -13.8), (14.9, 0.9, 3.6), 0.5, g), "oro")
    e.pon(e.disco((0, 17.1, -14.4), 2.7, 0.6, 0.3, g), "oro")
    e.pon(e.bola((0, 17.5, -14.5), (2.1, 1.2, 2.1), g), "boton")
    for x, m in ((-7, "par"), (7, "impar")):
        e.pon(e.disco((x, 17.2, -14.4), 1.4, 0.6, 0.3, g), m)
    # El marco del panel de premios.
    e.pon(np.maximum(b(-13, 3.8, -14.4, 13, 13.4, -13, 0.4), -b(-12, 4.6, -16, 12, 12.6, -12, 0)), "oro")
    # Las bombillas, alrededor del rótulo y por los lados.
    n = 0
    for k in range(-5, 6):
        a = k * 0.155
        e.pon(e.bola((18.2 * math.sin(a), 28 + 18.2 * math.cos(a), -14.8), 0.75), "par" if n % 2 else "impar")
        n += 1
    for y in (20.5, 24, 30, 33.5):
        for s in (-1, 1):
            e.pon(e.bola((s * 14.2, y, -14.1), 0.75), "par" if round(y) % 4 == 0 else "impar")
    # El eje de la palanca: a la derecha de quien juega.
    e.pon(e.disco((-15.6, 21, -3), 2.6, 1, 0.3, giro(z=90)), "oro")
    # Filos dorados a los lados.
    for y in (8, 36):
        e.tinta(np.maximum(np.abs(e.p[..., 1] - y) - 0.5, 14.5 - np.abs(e.p[..., 0])), "oro")
    return e


def miradas():
    """Desde donde se puede ver una máquina pegada a la pared."""
    return [(r * math.sin(a), y, -r * math.cos(a)) for r in (30, 60, 140) for y in (12, 26, 60) for a in np.radians((-80, -60, -40, -20, 0, 20, 40, 60, 80))]


def rotulo_maquina(apuesta, letra, filo):
    """El dibujo de encima de la ventana: lo que cuesta."""
    w, h = 288, 72
    im = Image.new("RGBA", (w * 2, h * 2))
    monedas(im, (w, h), apuesta, 124, letra, 8, filo)
    return im.resize((w, h), Image.Resampling.LANCZOS)


def tabla(tema, fondo, letra=(255, 218, 104)):
    """Los premios de esa máquina, con su cantidad y su nombre. La última casilla parece un botón: al tocar la tabla se abren todos (Suerte.tocar)."""
    w, h, apuesta = 24 * 28, 8 * 28, APUESTAS[tema]
    im = Image.new("RGB", (w * 2, h * 2), fondo)
    d = ImageDraw.Draw(im)
    lado = 72
    pieza = [dibujo(tema, i, lado) for i in range(6)]
    objetos = OBJETOS.get(tema)
    filas = [(i, 3, "BOTE" if TRES[i] == 0 else f"{objetos[i]} {CORTOS[tema][i]}" if objetos else TRES[i] * apuesta) for i in range(6)] + [(0, 2, DOS[0] * apuesta)]
    for k, (s, veces, premio) in enumerate(filas):
        x, y = 18 + (k // 4) * (w + 6), 14 + (k % 4) * 108
        for v in range(veces):
            im.paste(pieza[s], (x + v * (lado - 6), y + 9), pieza[s])
        if isinstance(premio, int):
            monedas(im, (x + veces * (lado - 6) + 18, y + 45), premio, 76, letra, ancla="lm")
            continue
        texto(d, (x + veces * (lado - 6) + 18, y + 47), premio, 74 if premio == "BOTE" else 62, letra if premio != "BOTE" else (255, 132, 112), ancho=w - 48 - veces * (lado - 6), ancla="lm")
    x0, y0, x1, y1 = w + 24, 14 + 3 * 108 + 10, w * 2 - 22, h * 2 - 16
    d.rounded_rectangle((x0, y0, x1, y1), 22, fill=letra)
    texto(d, ((x0 + x1) / 2, (y0 + y1) / 2), "Ver los premios", 56, tono(fondo, (0, 0, 0), 0.3))
    return im.resize((w, h), Image.Resampling.LANCZOS)


#: Cómo se llaman en la tabla, donde caben pocas letras.
CORTOS = {"materiales": ("", "diamantes", "esmeraldas", "lingotes", "redstone", "carbones"), "objetos": ("", "élitros", "caparazones", "manzanas", "frascos", "perlas")}


def moneda():
    """La que entra y cae de las tragaperras (Lluvia.java): la misma de los menús."""
    im = Image.open(RAIZ / "herramientas/iconos/moneda.png").convert("RGBA")
    l, im = esculpir_utileria.moneda(im.crop(im.getbbox())).elementos()
    guardar("suerte/moneda", l, {"t": im})


def iconos():
    """Los símbolos y la moneda, para la ventana de los premios."""
    carpeta = RES / "textures/gui/suerte"
    carpeta.mkdir(parents=True, exist_ok=True)
    todos = {f"{t}_{i}": dibujo(t, i, 80) for t in APUESTAS for i in range(6)}
    m = Image.open(RAIZ / "herramientas/iconos/moneda.png").convert("RGBA").resize((77, 80), Image.Resampling.LANCZOS)
    todos["moneda"] = Image.new("RGBA", (80, 80))
    todos["moneda"].alpha_composite(m, (1, 0))
    for n, im in todos.items():
        im.save(carpeta / f"{n}.png", optimize=True)
        (carpeta / f"{n}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def tragaperras(tema, fotos=None):
    carretes(tema)
    eje, apuesta = (0, 24, 0), APUESTAS[tema]
    if tema == "clasica":
        e, luces = cuerpo_maquina(), (ENCENDIDA, APAGADA)
        paleta = dict(mueble=dict(c=MUEBLE, brillo=0.5, fino=22), oro=ORO, crema=CREMA, hondo=HONDO, rojo=ROJO, boton=dict(c=(255, 92, 70), luz=True))
        frente, letra, filo, fondo = -14.75, (255, 226, 128), tono(MUEBLE, (0, 0, 0), 0.6), tono(MUEBLE, (8, 10, 24), 0.72)
        p = Escultura(((-4, -4, -4), (4, 16, 4)), 0.5)
        p.pon(p.disco((0, 0, 0), 1.9, 1.2, 0.3, giro(z=90)), "oro")
        p.pon(p.hueso((0, 0, 0), (0, 11, 0), 0.75, 0.6), "crema")
        p.pon(p.bola((0, 12.4, 0), 2.5), "rojo")
        de_palanca = dict(oro=ORO, crema=dict(c=(214, 218, 228), brillo=0.7, metal=1, fino=20), rojo=ROJO)
    else:
        q = estilos.TEMAS[tema]
        e, paleta = estilos.mueble(tema), estilos.paleta(tema)
        luces = (paleta.pop("par"), paleta.pop("impar"))
        frente, (letra, filo), fondo = q["placa"], q["letra"], q["tabla"]
        p, de_palanca = estilos.palanca(tema)
        # La figura de encima. Gira por su centro, a doce puntos de la base.
        c, suya = q["remate"]()
        c.tallar(suya)
        l, im = c.elementos((0, 12, 0))
        guardar(f"suerte/remate_{tema}", l, {"t": im})
    e.tallar({**paleta, "par": luces[0], "impar": luces[1]})
    e.aligerar(miradas())
    l, ims = con_bombillas(e, paleta, eje, luces)
    l.append(lamina(frente, -9.6, 37, 9.6, 41.8, "r", eje))
    l.append(lamina(-13.75, -12, 4.6, 12, 12.6, "p", eje))
    guardar(f"suerte/maquina_{tema}", l, {"t": ims, "r": rotulo_maquina(apuesta, letra, filo), "p": tabla(tema, fondo)})
    # La palanca gira por su pie, que es el centro del modelo.
    p.tallar(de_palanca)
    l, im = p.elementos((0, 0, 0))
    guardar(f"suerte/palanca_{tema}", l, {"t": im})
    if fotos:
        e.foto(28, 12, 12).save(f"{fotos}/maquina_{tema}.png")
        tabla(tema, fondo).resize((1008, 336)).save(f"{fotos}/tabla_{tema}.png")


def cristal():
    # Más oscuro arriba y abajo, como un cilindro.
    n = 64
    y = np.abs(np.linspace(-1, 1, n))[:, None]
    velo = np.zeros((n, n, 4))
    velo[..., :3] = (14, 14, 34)
    velo[..., 3] = np.clip((y - 0.25) / 0.75, 0, 1) ** 1.6 * 205
    x = np.arange(n)[None, :] + np.arange(n)[:, None] * 0.5
    brillo = np.exp(-(((x - 26) / 5) ** 2)) * 38 + np.exp(-(((x - 40) / 2.4) ** 2)) * 26
    k = brillo / np.maximum(brillo + velo[..., 3], 1e-6)
    velo[..., :3] = velo[..., :3] * (1 - k[..., None]) + 255 * k[..., None]
    velo[..., 3] = np.maximum(velo[..., 3], brillo)
    guardar("suerte/cristal", [lamina(-12.6, -12, 19.4, 12, 34.6, "t", (0, 24, 0))], {"t": Image.fromarray(velo.astype(np.uint8))})


# --- La rueda -----------------------------------------------------------------------------------------------------

#: En puntos de la rueda: el disco, el aro fijo y dónde queda el centro sobre el suelo.
DISCO, ARO, ALTURA = 17.6, 19.4, 24.4
COLORES_GAJO = {10: ((66, 128, 206), (255, 255, 255)), 25: ((240, 230, 208), (38, 62, 120)), 50: ((38, 74, 148), (255, 255, 255)), 100: ((226, 118, 48), (255, 255, 255)), 250: ((246, 190, 56), (110, 46, 8)),
                0: ((62, 66, 82), (255, 255, 255)), FICHA: ((132, 76, 178), (255, 255, 255)), OTRA: ((58, 158, 98), (255, 255, 255))}


def cara_rueda():
    n = 1024
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    m, paso = n / 2, 360 / len(GAJOS)
    for i, g in enumerate(GAJOS):
        c, _ = COLORES_GAJO[g]
        d.pieslice((0, 0, n - 1, n - 1), -90 + (i - 0.5) * paso, -90 + (i + 0.5) * paso, fill=c)
    # Sombra hacia el centro y luz por el borde.
    y, x = np.mgrid[0:n, 0:n] - m
    q = np.hypot(x, y) / m
    a = np.asarray(im).astype(float)
    a[..., :3] *= (0.8 + 0.24 * np.clip(q, 0, 1) - 0.18 * np.clip((q - 0.9) / 0.1, 0, 1))[..., None]
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(im)
    for i in range(len(GAJOS)):
        t = math.radians((i + 0.5) * paso)
        d.line((m, m, m + m * math.sin(t), m - m * math.cos(t)), fill=(236, 184, 82), width=8)
    d.ellipse((4, 4, n - 5, n - 5), outline=(236, 184, 82), width=14)
    for i, g in enumerate(GAJOS):
        _, letra = COLORES_GAJO[g]
        hoja = Image.new("RGBA", (n, n))
        q = ImageDraw.Draw(hoja)
        filo = tuple(round(v * 0.42) for v in COLORES_GAJO[g][0]) if letra == (255, 255, 255) else (255, 246, 214)
        if g == OTRA:
            texto(q, (m, 92), "OTRA", 58, letra, 6, filo)
            texto(q, (m, 150), "VEZ", 54, letra, 6, filo)
        elif g == 0:
            for y, linea, alto in ((62, "SUERTE", 38), (102, "LA PRÓXIMA", 22), (138, "VEZ", 34)):
                texto(q, (m, y), linea, alto, letra, 4, filo)
        elif g == FICHA:
            vale = Image.open(RES / "textures/item/premio_tirada.png").convert("RGBA").resize((132, 132), Image.Resampling.LANCZOS)
            hoja.alpha_composite(vale, (round(m - 66), 26))
            texto(q, (m, 172), f"×{FICHAS}", 62, letra, 6, filo)
        else:
            texto(q, (m, 88), str(g), 104 if g < 100 else 84, letra, 7, filo)
            una = Image.open(RAIZ / "herramientas/iconos/moneda.png").convert("RGBA").resize((68, 71), Image.Resampling.LANCZOS)
            q.ellipse((m - 38, 138, m + 38, 217), fill=filo)
            hoja.alpha_composite(una, (round(m - 34), 142))
        im.alpha_composite(hoja.rotate(-i * paso, Image.Resampling.BICUBIC))
    return im.resize((n * 5 // 8, n * 5 // 8), Image.Resampling.LANCZOS)


def rueda(fotos=None):
    # Lo que gira: el disco pintado, los topes y el centro.
    e = Escultura(((-19, -19, -3), (19, 19, 3)), 0.5)
    eje_z = giro(x=90)
    e.pon(e.disco((0, 0, 0.6), DISCO + 0.4, 0.9, 0.3, eje_z), "azul")
    e.pon(e.disco((0, 0, -0.8), 4, 0.9, 0.4, eje_z), "oro")
    e.pon(e.disco((0, 0, -1.3), 2.9, 0.8, 0.4, eje_z), "azul")
    e.pon(e.bola((0, 0, -1.6), (1.5, 1.5, 1.1)), "oro")
    for i in range(len(GAJOS)):
        a = (i + 0.5) * 2 * math.pi / len(GAJOS)
        e.pon(e.bola(((DISCO - 0.7) * math.sin(a), (DISCO - 0.7) * math.cos(a), -0.9), 0.62), "oro")
    e.tallar(dict(oro=ORO, azul=AZUL))
    l, im = e.elementos((0, 0, 0))
    l.append(lamina(-0.56, -DISCO, -DISCO, DISCO, DISCO, "c", (0, 0, 0)))
    guardar("suerte/rueda", l, {"t": im, "c": cara_rueda()})
    # Lo que está quieto: el aro con bombillas, el pie y la corona.
    e = Escultura(((-24, 0, -7), (24, 48, 6)), 0.5)
    d = np.hypot(e.p[..., 0], e.p[..., 1] - ALTURA)
    e.pon(np.maximum(np.abs(d - 20.2) - 1.7, np.abs(e.p[..., 2] - 0.2) - 2), "azul")
    for r in (18.5, 21.9):
        e.pon(np.hypot(d - r, e.p[..., 2] + 1.8) - 0.75, "oro")
    e.pon(np.maximum(d - 19, np.abs(e.p[..., 2] - 2.9) - 0.6), "azul")
    n = 32
    for i in range(n):
        a = i * 2 * math.pi / n
        if i:
            e.pon(e.bola((20.2 * math.sin(a), ALTURA + 20.2 * math.cos(a), -1.9), 0.95), "par" if i % 2 else "impar")
    # El pie: dos volutas y una peana de cuarzo.
    e.pon(e.bloque((0, 1.2, 0), (17, 1.2, 5.4), 0.5), "cuarzo")
    e.pon(e.bloque((0, 2.9, 0), (15.6, 0.7, 4.8), 0.3), "oro")
    e.pon(e.bloque((0, 4, 0), (14.4, 1, 4.2), 0.4), "cuarzo")
    for s in (-1, 1):
        e.pon(e.tubo([(s * 13, 4, 0.8), (s * 17.5, 7, 0.8), (s * 19.5, 11.5, 0.8), (s * 20.6, 17, 0.8)], [2.2, 1.9, 1.6, 1.3]), "cuarzo", 0.6)
        e.pon(e.aro((s * 14.6, 8.2, -1), 2, 0.7, eje_z), "oro")
    e.quita(np.maximum(d - 18.2, np.abs(e.p[..., 2] + 2) - 4.2))
    # La corona de arriba.
    x, y, z = (e.p[..., k] for k in range(3))
    pico = 45 + 2.2 * (1 - np.abs(((x / 2.6 + 0.5) % 1) - 0.5) * 2) - 0.16 * np.abs(x)
    e.pon(np.maximum.reduce([y - pico, 43.2 - y, np.abs(x) - 5.2, np.abs(z + 0.4) - 1.4]) * 0.8, "oro")
    e.pon(e.bola((0, 44.3, -1.9), 0.75), "rojo")
    paleta = dict(oro=ORO, azul=AZUL, cuarzo=CUARZO, rojo=ROJO)
    e.tallar({**paleta, "par": ENCENDIDA, "impar": APAGADA})
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (30, 90, 200) for h in (10, 30, 70) for a in np.radians((-85, -60, -30, 0, 30, 60, 85))])
    l, ims = con_bombillas(e, paleta, (0, 24, 0))
    guardar("suerte/aro", l, {"t": ims})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/aro.png")
    # La lengüeta que golpean los topes; gira por arriba, que es el centro del modelo.
    p = Escultura(((-4, -8, -4), (4, 4, 4)), 0.5)
    p.pon(np.maximum(np.abs(p.p[..., 0]) - np.clip((p.p[..., 1] + 5.4) * 0.42, 0, 1.9), np.maximum(np.abs(p.p[..., 2]) - 0.7, p.p[..., 1] - 0.6)), "rojo")
    p.pon(p.disco((0, 0, 0), 1.9, 1, 0.4, eje_z), "oro")
    p.tallar(dict(oro=ORO, rojo=ROJO))
    l, im = p.elementos((0, 0, 0))
    guardar("suerte/lengueta", l, {"t": im})


# --- El bote ------------------------------------------------------------------------------------------------------


def bote(fotos=None):
    """Un cartel de cuarzo y oro con un montón de monedas al pie. Las cifras las pone SalaSuerte.java."""
    e = Escultura(((-24, 0, -10), (24, 48, 6)), 0.5)
    b = lambda x0, y0, z0, x1, y1, z1, canto=0.5: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), canto)
    e.pon(b(-18, 0, -8, 18, 2.4, 5), "cuarzo")
    e.pon(b(-17, 2.2, -7, 17, 3.4, 4.6, 0.3), "oro")
    for s in (-1, 1):
        e.pon(b(s * 14.6 - 1.8, 3, -1.4, s * 14.6 + 1.8, 36, 3.6), "cuarzo")
        for y in (4.4, 16.2):
            e.pon(b(s * 14.6 - 2.3, y - 0.8, -1.9, s * 14.6 + 2.3, y + 0.8, 4), "oro")
    e.pon(b(-18.4, 18, -1.6, 18.4, 37, 3.4, 1), "azul")
    e.pon(np.maximum(b(-19, 17.4, -2.3, 19, 37.6, 2, 0.8), -b(-17, 19.4, -6, 17, 35.6, 6, 0.5)), "oro")
    n = 0
    for x in np.linspace(-18, 18, 13):
        for y in (18.4, 36.6):
            e.pon(e.bola((x, y, -2.4), 0.85), "par" if n % 2 else "impar")
        n += 1
    for y in np.linspace(21.4, 33.6, 5):
        for x in (-18, 18):
            e.pon(e.bola((x, y, -2.4), 0.85), "par" if n % 2 else "impar")
        n += 1
    # La corona.
    x, y, z = (e.p[..., k] for k in range(3))
    pico = 43 + 3.4 * (1 - np.abs(((x / 4.4 + 0.5) % 1) - 0.5) * 2) - 0.2 * np.abs(x)
    e.pon(np.maximum.reduce([y - pico, 37.4 - y, np.abs(x) - 8.8, np.abs(z - 0.4) - 1.6]) * 0.8, "oro")
    for q, m in ((-4.6, "gema"), (0, "rojo"), (4.6, "gema")):
        e.pon(e.bola((q, 40, -1.3), 1.1), m)
    # Las monedas: un montón con unas cuantas de canto.
    azar = np.random.default_rng(5)
    e.pon(e.bola((0, 3, -1.5), (12.5, 9, 5)), "moneda")
    for _ in range(150):
        a, h = azar.uniform(-1, 1), azar.uniform(0, 1)
        px = 13 * a
        py = 3.4 + 8.6 * h * max(0, 1 - a * a) ** 0.5
        pz = -1.5 - 5.1 * max(0, 1 - a * a - h * h * 0.8) ** 0.5
        e.pon(e.disco((px, py, pz), 1.7, 0.42, 0.15, giro(azar.uniform(-75, 20), azar.uniform(0, 180), azar.uniform(-35, 35))), "moneda" if azar.random() < 0.7 else "vieja")
    e.d = np.maximum(e.d, 0 - e.p[..., 1])
    paleta = dict(cuarzo=CUARZO, oro=ORO, azul=dict(c=(26, 44, 96), brillo=0.3), rojo=ROJO, gema=dict(c=(70, 200, 236), brillo=0.8), moneda=dict(c=(250, 194, 62), brillo=0.6, metal=0.6), vieja=dict(c=(222, 150, 40), brillo=0.6, metal=0.6))
    e.tallar({**paleta, "par": ENCENDIDA, "impar": APAGADA})
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (30, 90, 200) for h in (10, 30, 70) for a in np.radians((-85, -60, -30, 0, 30, 60, 85))])
    l, ims = con_bombillas(e, paleta, (0, 24, 0))
    w, h = 320, 80
    im = Image.new("RGBA", (w * 2, h * 2))
    texto(ImageDraw.Draw(im), (w, h), "EL BOTE", 126, (255, 222, 112), 9, (92, 40, 6))
    l.append(lamina(-1.75, -13, 28.4, 13, 34.9, "r", (0, 24, 0)))
    guardar("suerte/bote", l, {"t": ims, "r": im.resize((w, h), Image.Resampling.LANCZOS)})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/bote.png")


if __name__ == "__main__":
    fotos = sys.argv[1] if len(sys.argv) > 1 else None
    if fotos:
        cara_rueda().save(f"{fotos}/cara.png")
    with ProcessPoolExecutor(4) as turno:
        for q in [turno.submit(tragaperras, t, fotos) for t in APUESTAS] + [turno.submit(f, fotos) for f in (rueda, bote)]:
            q.result()
    cristal()
    moneda()
    iconos()
