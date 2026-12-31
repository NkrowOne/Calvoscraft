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
BARRIOS = {"norte": (112, 58, 176), "sur": (242, 138, 52), "este": (66, 176, 104), "oeste": (62, 148, 232), "artes": (176, 46, 70), "centro": (243, 182, 45)}
NOMBRES = {"norte": "Norte", "sur": "Sur", "este": "Este", "oeste": "Oeste", "artes": "de las Artes", "centro": "Centro"}
FINO = 3  # se dibuja a este tamaño y se reduce, para que los bordes salgan suaves

CLARO = dict(fondo=(247, 241, 226), parque=(205, 222, 184), calle=(255, 253, 247), agua=(130, 190, 232), casa=(208, 198, 180), letra=(48, 40, 34), suave=(128, 114, 98), numero=(255, 255, 255), monte=(184, 208, 160))


def letra(t):
    return ImageFont.truetype(str(LETRA), round(t))


def barrio(p):
    """A qué barrio pertenece una parcela, por el lado de la ciudad en el que está."""
    cx, cz = p["x"] + p["l"] / 2, p["z"] + p["l"] / 2
    if cz < -128:
        return "norte"
    if cz > 219:
        return "artes"
    if cz > 128:
        return "sur"
    return "este" if cx > 0 else "oeste"


def datos():
    return json.loads((DATOS / "ciudad.json").read_text())


def suelo():
    """Para cada columna, el nombre del bloque que se pisa, sin contar plantas, árboles ni adornos. Devuelve también hasta dónde llega a los lados, al norte y al sur."""
    d = (DATOS / "ciudad.bin").read_bytes()
    _, r, norte, sur, _, alto, n = struct.unpack(">IIIIIII", d[:28])
    p, paleta = 28, []
    for _ in range(n):
        k = struct.unpack(">H", d[p:p + 2])[0]
        paleta.append(d[p + 2:p + 2 + k].decode().removeprefix("minecraft:").split("[")[0])
        p += 2 + k
    nx, nz = 2 * r // 16, (sur + norte) // 16
    indice = [struct.unpack(">II", d[p + 8 * i:p + 8 * i + 8]) for i in range(nx * nz)]
    p += 8 * nx * nz
    fuera = ("air", "leaves", "log", "tulip", "grass", "fern", "bush", "allium", "daisy", "bluet", "cornflower", "orchid", "valley", "light", "bars", "lantern", "entrada", "fence", "wall", "chain", "petals", "azalea", "wood", "lily_pad", "vine", "pane", "wool", "stairs", "plank", "trapdoor", "stem", "hyphae", "senal", "obra", "barrier")
    vale = np.array([b == "grass_block" or not any(f in b for f in fuera) for b in paleta])
    casa = np.zeros((2 * r, sur + norte), np.int32)
    for i, (o, m) in enumerate(indice):
        cx, cz = divmod(i, nz)
        t = np.frombuffer(zlib.decompress(d[p + o:p + o + m]), "<u2").reshape(alto, 16, 16).transpose(2, 0, 1)
        v = vale[t]
        y = alto - 1 - np.argmax(v[:, ::-1, :], axis=1)
        casa[cx * 16:cx * 16 + 16, cz * 16:cz * 16 + 16] = np.take_along_axis(t, y[:, None, :], 1)[:, 0, :]
    return casa, paleta, r, norte, sur


def calles(m, paleta, r, norte, sur):
    """Por dónde se anda. Lo alto de las dos colinas es de césped: lo que asoma allí son los rótulos, que van aparte."""
    que = ("polished_andesite", "smooth_stone", "polished_deepslate", "smooth_quartz", "stone_brick", "andesite", "gravel", "dirt_path", "concrete", "froglight", "deepslate", "diorite", "quartz")
    calle = np.isin(m, [i for i, b in enumerate(paleta) if any(q in b for q in que)])
    xs, zs = np.meshgrid(np.arange(-r, r), np.arange(-norte, sur), indexing="ij")
    return calle & ~((np.abs(xs) < 97) & ((zs > -120) & (zs < -64) | (zs > 86) & (zs < 128)))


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
    elif que == "caja":
        d.rounded_rectangle(caja(-0.85, -0.72, 0.85, 0.82), t * 0.1, fill=c)
        d.rectangle(caja(-0.2, -0.72, 0.2, 0.0), fill=hueco)
    elif que == "espada":
        d.polygon([q(0.95, -0.95), q(0.5, -0.86), q(-0.34, -0.02), q(0.02, 0.34), q(0.86, -0.5)], fill=c)
        d.line([q(-0.72, -0.14), q(0.14, 0.72)], fill=c, width=round(w * 1.3))
        d.line([q(-0.3, 0.3), q(-0.82, 0.82)], fill=c, width=round(w * 1.3))
        d.ellipse(caja(-0.98, 0.66, -0.66, 0.98), fill=c)
    elif que == "yunque":
        d.polygon([q(-0.98, -0.42), q(-0.45, -0.62), q(0.92, -0.62), q(0.92, -0.1), q(0.36, -0.02), q(0.24, 0.42), q(-0.24, 0.42), q(-0.36, -0.02)], fill=c)
        d.rectangle(caja(-0.66, 0.4, 0.66, 0.8), fill=c)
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
    elif que == "palacio":
        d.pieslice(caja(-0.5, -0.72, 0.5, 0.36), 180, 360, fill=c)
        d.rectangle(caja(-0.07, -0.98, 0.07, -0.6), fill=c)
        d.rectangle(caja(-0.98, -0.1, 0.98, 0.14), fill=c)
        for a in (-0.92, -0.46, 0.22, 0.68):
            d.rectangle(caja(a, 0.14, a + 0.24, 0.7), fill=c)
        d.rectangle(caja(-0.98, 0.66, 0.98, 0.88), fill=c)
    elif que == "canasta":
        d.ellipse(caja(-0.92, -0.92, 0.92, 0.92), fill=c)
        g = max(1, round(w * 0.6))
        d.line([q(0, -0.95), q(0, 0.95)], fill=hueco, width=g)
        d.line([q(-0.95, 0), q(0.95, 0)], fill=hueco, width=g)
        for a in (-1, 1):
            d.ellipse(caja(a * 1.18 - 0.72, -0.72, a * 1.18 + 0.72, 0.72), outline=hueco, width=g)
    elif que == "columpio":
        for a in (-1, 1):
            d.line([q(a * 0.5, -0.75), q(a * 0.95, 0.88)], fill=c, width=w)
        d.line([q(-0.62, -0.75), q(0.62, -0.75)], fill=c, width=round(w * 1.2))
        for a in (-0.26, 0.26):
            d.line([q(a, -0.75), q(a, 0.36)], fill=c, width=max(1, w // 2))
        d.rounded_rectangle(caja(-0.44, 0.3, 0.44, 0.52), t * 0.06, fill=c)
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
    ("Lago de las Artes", "ola", 0, 345), ("Palacio de las Artes", "palacio", 0, 400), ("Naranjos y lavanda", "arbol", 200, 320), ("", "arbol", -200, 320),
    ("Parque infantil", "columpio", 120, 480), ("Baloncesto", "canasta", -120, 480),
]
GRANDES = ("corona", "flor")  # los iconos de las dos plazas
X0, X1, Z0, Z1 = -226, 226, -346, 506  # lo que sale en el plano, de muralla a muralla


def plano(ancho, alto, tinta):
    """La imagen del plano y cómo pasar de bloques de la ciudad a puntos de ella. La ciudad ocupa todo el alto, a la izquierda, y lo que hay que saber va en una columna a la derecha."""
    S = FINO
    im = Image.new("RGB", (ancho * S, alto * S), tinta["fondo"])
    d = ImageDraw.Draw(im)
    lado = round(alto * 0.02)
    k = (alto - 2 * lado) / (Z1 - Z0)
    ox, oy = lado - k * X0, lado - k * Z0
    P = lambda x, z: ((ox + k * x) * S, (oy + k * z) * S)
    caja = lambda a, b, c, e: [*P(a, b), *P(c, e)]
    m, paleta, r, norte, sur = suelo()
    en = lambda *t: np.isin(m, [i for i, b in enumerate(paleta) if any(q in b for q in t)])
    sitio = P(-r, -norte)
    # La ciudad, con las esquinas redondeadas.
    forma = Image.new("L", im.size)
    ImageDraw.Draw(forma).rounded_rectangle(caja(X0, Z0, X1, Z1), 14 * k * S, fill=255)

    def pintar(mas, color):
        capa = Image.new("L", im.size)
        capa.paste(mas, (round(sitio[0]), round(sitio[1])))
        im.paste(color, mask=ImageChops.multiply(capa, forma))
    im.paste(tinta["parque"], mask=forma)
    # Las dos colinas de los rótulos.
    for a, b, c, e in ((-96, -136, 96, -52), (-96, 82, 96, 138)):
        d.rounded_rectangle(caja(a, b, c, e), 16 * k * S, fill=tinta["monte"])
    pintar(mascara(calles(m, paleta, r, norte, sur), k * S), tinta["calle"])
    pintar(mascara(en("water"), k * S), tinta["agua"])
    datos_ = datos()
    for e in [*datos_["edificios"], {"x0": -44, "z0": 386, "x1": 43, "z1": 413}]:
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
    # Parcelas. Los números de tres cifras de las pequeñas van algo más apretados.
    for p in datos_["parcelas"]:
        c = BARRIOS[barrio(p)]
        l = p["l"]
        d.rounded_rectangle(caja(p["x"] - 0.6, p["z"] - 0.6, p["x"] + l + 0.6, p["z"] + l + 0.6), (2.6 if l == 14 else 4) * k * S, fill=c)
        t = {14: 10.6 if p["id"] < 100 else 8.6, 32: 17, 72: 28}[l] * k * S
        d.text(P(p["x"] + l / 2, p["z"] + l / 2), str(p["id"]), fill=tinta["numero"], font=letra(t), anchor="mm")
    for _, que, x, z in SITIOS:
        cx, cy = P(x, z)
        t = (15 if que in GRANDES else 11.5) * k * S
        d.ellipse([cx - t, cy - t, cx + t, cy + t], fill=tinta["letra"])
        icono(d, que, cx, cy, t * 0.62, tinta["fondo"], tinta["letra"])
    # La columna: el nombre, los barrios, por color, y los sitios, por icono.
    x0 = (lado * 1.9 + k * (X1 - X0)) * S
    w = ancho * S - x0 - lado * S
    paso = alto * S * 0.043
    y = lado * S + paso * 0.7

    def encajada(t, texto, hueco):
        f = letra(t)
        while f.getlength(texto) > hueco:
            t *= 0.97
            f = letra(t)
        return f
    icono(d, "corona", x0 + paso * 0.42, y, paso * 0.44, BARRIOS["centro"], tinta["fondo"])
    d.text((x0 + paso * 1.05, y), "CalvosCraft", fill=tinta["letra"], font=encajada(paso * 0.98, "CalvosCraft", w - paso * 1.05), anchor="lm")
    y += paso * 0.95
    d.text((x0, y), "Plano de la ciudad", fill=tinta["suave"], font=encajada(paso * 0.66, "Plano de la ciudad", w), anchor="lm")
    y += paso * 1.5
    todos = [("Barrio " + NOMBRES[b], b, None) for b in ("norte", "este", "oeste", "sur", "artes")] + [(n, None, que) for n, que, *_ in SITIOS if n]
    f = min((encajada(paso * 0.6, n, w - paso * 1.08) for n, *_ in todos), key=lambda f: f.size)
    for n, b, que in todos:
        if que == SITIOS[0][1]:
            y += paso * 0.5
        q = paso * 0.38
        if b:
            d.rounded_rectangle([x0, y - q, x0 + 2 * q, y + q], q * 0.45, fill=BARRIOS[b])
        else:
            d.ellipse([x0, y - q, x0 + 2 * q, y + q], fill=tinta["letra"])
            icono(d, que, x0 + q, y, q * 0.62, tinta["fondo"], tinta["letra"])
        d.text((x0 + paso * 1.08, y), n, fill=tinta["letra"], font=f, anchor="lm")
        y += paso * 1.06
    return im.resize((ancho, alto), Image.LANCZOS), lambda x, z: (ox + k * x, oy + k * z)
