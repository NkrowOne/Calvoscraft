"""El plano de la ciudad que llevan los carteles, dibujado a partir de ciudad.bin y ciudad.json."""
import json
import math
import struct
import zlib
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
DATOS = RAIZ / "mod/src/main/resources/calvoscraft"
LETRA = RAIZ / "herramientas/letras/fredoka.ttf"
BARRIOS = {"norte": (112, 58, 176), "sur": (242, 138, 52), "este": (66, 176, 104), "oeste": (62, 148, 232), "centro": (243, 182, 45)}
NOMBRES = {"norte": "Norte", "sur": "Sur", "este": "Este", "oeste": "Oeste", "centro": "Centro"}
FINO = 3  # se dibuja a este tamaño y se reduce, para que los bordes salgan suaves

CLARO = dict(fondo=(247, 241, 226), parque=(205, 222, 184), calle=(255, 253, 247), agua=(130, 190, 232), casa=(208, 198, 180), letra=(48, 40, 34), suave=(128, 114, 98), numero=(255, 255, 255), monte=(184, 208, 160))


def letra(t):
    return ImageFont.truetype(str(LETRA), round(t))


def barrio(p):
    """A qué barrio pertenece una parcela, por el lado de la ciudad en el que está."""
    cx, cz = p["x"] + p["l"] / 2, p["z"] + p["l"] / 2
    if cz < -128:
        return "norte"
    if cz > 128:
        return "sur"
    return "este" if cx > 0 else "oeste"


def datos():
    return json.loads((DATOS / "ciudad.json").read_text())


def suelo():
    """Para cada columna, el nombre del bloque que se pisa, sin contar plantas, árboles ni adornos. Devuelve también dónde empieza."""
    d = (DATOS / "ciudad.bin").read_bytes()
    _, r, norte, _, alto, n = struct.unpack(">IIIIII", d[:24])
    p, paleta = 24, []
    for _ in range(n):
        k = struct.unpack(">H", d[p:p + 2])[0]
        paleta.append(d[p + 2:p + 2 + k].decode().removeprefix("minecraft:").split("[")[0])
        p += 2 + k
    nx, nz = 2 * r // 16, (r + norte) // 16
    indice = [struct.unpack(">II", d[p + 8 * i:p + 8 * i + 8]) for i in range(nx * nz)]
    p += 8 * nx * nz
    fuera = ("air", "leaves", "log", "tulip", "grass", "fern", "bush", "allium", "daisy", "bluet", "cornflower", "orchid", "valley", "light", "bars", "lantern", "entrada", "fence", "wall", "chain", "petals", "azalea", "wood", "lily_pad", "vine", "pane", "wool", "stairs", "plank", "trapdoor", "stem", "hyphae", "senal", "obra", "barrier")
    vale = np.array([b == "grass_block" or not any(f in b for f in fuera) for b in paleta])
    casa = np.zeros((2 * r, r + norte), np.int32)
    for i, (o, m) in enumerate(indice):
        cx, cz = divmod(i, nz)
        t = np.frombuffer(zlib.decompress(d[p + o:p + o + m]), "<u2").reshape(alto, 16, 16).transpose(2, 0, 1)
        v = vale[t]
        y = alto - 1 - np.argmax(v[:, ::-1, :], axis=1)
        casa[cx * 16:cx * 16 + 16, cz * 16:cz * 16 + 16] = np.take_along_axis(t, y[:, None, :], 1)[:, 0, :]
    return casa, paleta, r, norte


def mascara(m, k, limpiar=3):
    """Una zona de bloques, ampliada con los bordes suaves."""
    im = Image.fromarray((m.T * 255).astype(np.uint8)).filter(ImageFilter.MedianFilter(limpiar))
    im = im.resize((round(im.width * k), round(im.height * k)), Image.BICUBIC).filter(ImageFilter.GaussianBlur(k * 0.55))
    return im.point(lambda v: max(0, min(255, (v - 128) * 6 + 128)))


def icono(d, que, x, y, t, c, hueco):
    """Pictogramas de trazo grueso. t: medio lado; c: color; hueco: el del fondo."""
    q = lambda a, b: (x + a * t, y + b * t)
    caja = lambda a0, b0, a1, b1: [*q(a0, b0), *q(a1, b1)]
    w = max(1, round(t * 0.2))
    if que == "casa":
        d.polygon([q(-0.95, 0), q(0, -0.9), q(0.95, 0)], fill=c)
        d.rounded_rectangle(caja(-0.66, -0.2, 0.66, 0.8), t * 0.12, fill=c)
        d.rounded_rectangle(caja(-0.2, 0.22, 0.2, 0.82), t * 0.08, fill=hueco)
    elif que == "arbol":
        d.rectangle(caja(-0.13, 0.1, 0.13, 0.92), fill=c)
        for a, b, r in ((0, -0.42, 0.5), (-0.42, 0.0, 0.42), (0.42, 0.0, 0.42)):
            d.ellipse(caja(a - r, b - r, a + r, b + r), fill=c)
    elif que == "noria":
        d.polygon([q(0, 0), q(-0.55, 0.95), q(0.55, 0.95)], outline=c, width=w)
        d.ellipse(caja(-0.72, -0.92, 0.72, 0.52), outline=c, width=w)
        for a, b in ((0, -0.92), (0, 0.5), (-0.72, -0.2), (0.72, -0.2), (-0.5, -0.7), (0.5, -0.7), (-0.5, 0.3), (0.5, 0.3)):
            d.ellipse(caja(a - 0.17, b - 0.17, a + 0.17, b + 0.17), fill=c)
        d.ellipse(caja(-0.16, -0.36, 0.16, -0.04), fill=c)
    elif que == "corona":
        d.polygon([q(-0.9, 0.62), q(-0.9, -0.5), q(-0.42, 0.02), q(0, -0.8), q(0.42, 0.02), q(0.9, -0.5), q(0.9, 0.62)], fill=c)
        for a, b in ((-0.9, -0.56), (0, -0.84), (0.9, -0.56)):
            d.ellipse(caja(a - 0.15, b - 0.15, a + 0.15, b + 0.15), fill=c)
    elif que == "tunel":
        d.pieslice(caja(-0.9, -0.85, 0.9, 0.95), 180, 360, fill=c)
        d.rectangle(caja(-0.9, 0.04, 0.9, 0.8), fill=c)
        d.pieslice(caja(-0.5, -0.4, 0.5, 0.6), 180, 360, fill=hueco)
        d.rectangle(caja(-0.5, 0.08, 0.5, 0.82), fill=hueco)
    elif que == "salida":
        d.rounded_rectangle(caja(-0.85, -0.85, 0.2, 0.85), t * 0.12, outline=c, width=w)
        d.line([q(-0.35, 0), q(0.6, 0)], fill=c, width=w)
        d.polygon([q(0.45, -0.42), q(0.98, 0), q(0.45, 0.42)], fill=c)
    elif que == "flor":
        for k in range(5):
            a = math.radians(72 * k - 90)
            d.ellipse(caja(math.cos(a) * 0.5 - 0.36, math.sin(a) * 0.5 - 0.36, math.cos(a) * 0.5 + 0.36, math.sin(a) * 0.5 + 0.36), fill=c)
        d.ellipse(caja(-0.22, -0.22, 0.22, 0.22), fill=hueco)
    elif que == "hoja":
        arco = lambda x0, y0, a, b: [q(x0 + 1.7 * math.cos(math.radians(g)), y0 + 1.7 * math.sin(math.radians(g))) for g in range(a, b, 6 if b > a else -6)]
        d.polygon(arco(-0.85, 0.85, -90, 1) + arco(0.85, -0.85, 90, 181), fill=c)
        d.line([q(-0.95, 0.95), q(0.4, -0.4)], fill=c, width=w)
        d.line([q(-0.5, 0.5), q(0.45, -0.45)], fill=hueco, width=max(1, w // 2))
    elif que == "ola":
        for b in (-0.42, 0.12, 0.66):
            for i in range(3):
                d.arc(caja(-0.95 + i * 0.62, b - 0.3, -0.27 + i * 0.62, b + 0.3), 180 if i % 2 == 0 else 0, 0 if i % 2 == 0 else 180, fill=c, width=w)
    elif que == "bolsa":
        d.rounded_rectangle(caja(-0.72, -0.3, 0.72, 0.85), t * 0.14, fill=c)
        d.arc(caja(-0.4, -0.9, 0.4, 0.2), 180, 360, fill=c, width=w)
    elif que == "espada":
        d.polygon([q(0.95, -0.95), q(0.5, -0.86), q(-0.34, -0.02), q(0.02, 0.34), q(0.86, -0.5)], fill=c)
        d.line([q(-0.72, -0.14), q(0.14, 0.72)], fill=c, width=round(w * 1.3))
        d.line([q(-0.3, 0.3), q(-0.82, 0.82)], fill=c, width=round(w * 1.3))
        d.ellipse(caja(-0.98, 0.66, -0.66, 0.98), fill=c)
    elif que == "torre":
        for a, b in ((-0.85, 0.05), (-0.2, -0.85), (0.4, -0.3)):
            d.rectangle(caja(a, b, a + 0.48, 0.85), fill=c)
    elif que == "ajedrez":
        for i in range(4):
            for j in range(4):
                if (i + j) % 2 == 0:
                    d.rectangle(caja(-0.8 + 0.4 * i, -0.8 + 0.4 * j, -0.4 + 0.4 * i, -0.4 + 0.4 * j), fill=c)
        d.rectangle(caja(-0.84, -0.84, 0.84, 0.84), outline=c, width=max(1, w // 2))
    elif que == "balon":
        d.ellipse(caja(-0.92, -0.92, 0.92, 0.92), fill=c)
        d.regular_polygon((*q(0, 0), t * 0.36), 5, fill=hueco)
        for k in range(5):
            a = math.radians(72 * k - 90)
            d.line([q(0.36 * math.cos(a), 0.36 * math.sin(a)), q(0.95 * math.cos(a), 0.95 * math.sin(a))], fill=hueco, width=max(1, w // 2))
    elif que == "torii":
        d.polygon([q(-1, -0.85), q(1, -0.85), q(0.86, -0.52), q(-0.86, -0.52)], fill=c)
        d.rectangle(caja(-0.72, -0.2, 0.72, 0.04), fill=c)
        for a in (-0.62, 0.38):
            d.rectangle(caja(a, -0.6, a + 0.24, 0.88), fill=c)
    elif que == "musica":
        d.ellipse(caja(-0.8, 0.25, -0.15, 0.85), fill=c)
        d.ellipse(caja(0.2, 0.05, 0.85, 0.65), fill=c)
        d.line([q(-0.24, 0.5), q(-0.24, -0.65), q(0.76, -0.85), q(0.76, 0.3)], fill=c, width=w)
    else:
        raise SystemExit("no hay icono para " + que)


# Lo que sirve para orientarse: nombre, icono y dónde está.
SITIOS = [
    ("Plaza", "corona", 0.5, 0.5), ("Noria", "noria", -84.5, 48), ("Gran Cerezo", "flor", 0, -280), ("Jardín japonés", "torii", -120, -280),
    ("Ajedrez", "ajedrez", 120, -280), ("Auditorio", "musica", -160, -240), ("Invernadero", "hoja", 200, -240), ("Campo de fútbol", "balon", -80, -200),
]


def plano(ancho, alto, tinta, titulo=True):
    """La imagen del plano y cómo pasar de bloques de la ciudad a puntos de ella."""
    S = FINO
    im = Image.new("RGB", (ancho * S, alto * S), tinta["fondo"])
    d = ImageDraw.Draw(im)
    cab, pie, lado = round(alto * 0.08), round(alto * 0.128), round(ancho * 0.028)
    x0, x1, z0, z1 = -226, 226, -346, 226
    k = min((ancho - 2 * lado) / (x1 - x0), (alto - cab - pie) / (z1 - z0))
    ox, oy = (ancho - k * (x1 - x0)) / 2 - k * x0, cab - k * z0
    P = lambda x, z: ((ox + k * x) * S, (oy + k * z) * S)
    caja = lambda a, b, c, e: [*P(a, b), *P(c, e)]
    m, paleta, r, norte = suelo()
    en = lambda *t: np.isin(m, [i for i, b in enumerate(paleta) if any(q in b for q in t)])
    sitio = P(-r, -norte)
    # La ciudad, con las esquinas redondeadas.
    forma = Image.new("L", im.size)
    ImageDraw.Draw(forma).rounded_rectangle(caja(x0, z0, x1, z1), 14 * k * S, fill=255)

    def pintar(mas, color):
        capa = Image.new("L", im.size)
        capa.paste(mas, (round(sitio[0]), round(sitio[1])))
        im.paste(color, mask=ImageChops.multiply(capa, forma))
    im.paste(tinta["parque"], mask=forma)
    # Las dos colinas de los rótulos.
    for a, b, c, e in ((-96, -136, 96, -52), (-96, 82, 96, 138)):
        d.rounded_rectangle(caja(a, b, c, e), 16 * k * S, fill=tinta["monte"])
    calle = en("polished_andesite", "smooth_stone", "polished_deepslate", "smooth_quartz", "stone_brick", "andesite", "gravel", "dirt_path", "gray_concrete", "white_concrete", "black_concrete", "froglight", "deepslate")
    # Lo alto de las colinas es de césped: lo que asoma allí son los dos rótulos, que van aparte.
    xs, zs = np.meshgrid(np.arange(-r, r), np.arange(-norte, r), indexing="ij")
    calle &= ~((np.abs(xs) < 97) & ((zs > -120) & (zs < -64) | (zs > 86) & (zs < 128)))
    pintar(mascara(calle, k * S), tinta["calle"])
    pintar(mascara(en("water"), k * S), tinta["agua"])
    datos_ = datos()
    for e in datos_["edificios"]:
        d.rounded_rectangle(caja(e["x0"], e["z0"], e["x1"] + 1, e["z1"] + 1), 1.6 * k * S, fill=tinta["casa"])
    # Los dos túneles, bajo sus rótulos.
    for a, b, texto, cz in ((-124, -58, "CALVOSCRAFT", -92), (76, 136, "Calvos.gg", 110)):
        for q in range(a, b, 6):
            d.rounded_rectangle(caja(-2.2, q, 2.2, q + 3.4), 1 * k * S, fill=tinta["calle"])
        f = letra(17 * k * S)
        x, y = P(0, cz)
        w = f.getlength(texto) / 2 + 5 * k * S
        d.rounded_rectangle([x - w, y - 11 * k * S, x + w, y + 11 * k * S], 5 * k * S, fill=tinta["monte"])
        d.text((x, y), texto, fill=tinta["letra"], font=f, anchor="mm")
    # Parcelas.
    for p in datos_["parcelas"]:
        c = BARRIOS[barrio(p)]
        l = p["l"]
        d.rounded_rectangle(caja(p["x"] - 0.6, p["z"] - 0.6, p["x"] + l + 0.6, p["z"] + l + 0.6), (2.6 if l == 14 else 4) * k * S, fill=c)
        t = {14: 10.6, 32: 16, 72: 27}[l] * k * S
        d.text(P(p["x"] + l / 2, p["z"] + l / 2), str(p["id"]), fill=tinta["numero"], font=letra(t), anchor="mm")
    for _, que, x, z in SITIOS:
        cx, cy = P(x, z)
        t = (15 if que in ("corona", "flor") else 11.5) * k * S
        d.ellipse([cx - t, cy - t, cx + t, cy + t], fill=tinta["letra"])
        icono(d, que, cx, cy, t * 0.62, tinta["fondo"], tinta["letra"])
    if titulo:
        f = letra(cab * 0.44 * S)
        tx = lado * 1.3 * S
        icono(d, "corona", tx + cab * 0.24 * S, cab * 0.47 * S, cab * 0.25 * S, BARRIOS["centro"], tinta["fondo"])
        d.text((tx + cab * 0.62 * S, cab * 0.47 * S), "CalvosCraft", fill=tinta["letra"], font=f, anchor="lm")
        d.text((ancho * S - lado * 1.3 * S, cab * 0.49 * S), "Plano de la ciudad", fill=tinta["suave"], font=letra(cab * 0.27 * S), anchor="rm")
        # Los barrios, por color, y los sitios, por icono.
        f, x0_, ancho_ = letra(pie * 0.165 * S), 0.07 * ancho * S, 0.86 * ancho * S
        for i, b in enumerate(("norte", "este", "sur", "oeste")):
            x, y, q = x0_ + (i + 0.16) * ancho_ / 4, (alto - pie * 0.78) * S, pie * 0.085 * S
            d.rounded_rectangle([x, y - q, x + 2 * q, y + q], q * 0.5, fill=BARRIOS[b])
            d.text((x + 2.8 * q, y), "Barrio " + NOMBRES[b], fill=tinta["letra"], font=f, anchor="lm")
        f = letra(pie * 0.15 * S)
        for i, (nombre, que, _, _) in enumerate(SITIOS):
            x, y, q = x0_ + (i % 4 + 0.16) * ancho_ / 4, (alto - pie * (0.47 - 0.26 * (i // 4))) * S, pie * 0.1 * S
            d.ellipse([x - q * 0.15, y - q, x + q * 1.85, y + q], fill=tinta["letra"])
            icono(d, que, x + q * 0.85, y, q * 0.62, tinta["fondo"], tinta["letra"])
            d.text((x + 2.4 * q, y), nombre, fill=tinta["letra"], font=f, anchor="lm")
    return im.resize((ancho, alto), Image.LANCZOS), lambda x, z: (ox + k * x, oy + k * z)
