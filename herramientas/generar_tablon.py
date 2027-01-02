#!/usr/bin/env python3
"""El tablón de «Se busca» (cliente/SeBuscaPropia.java): las tablas del fondo y el cartel, sin la cara, el nombre ni la cifra, que los pone el juego.

    python3 generar_tablon.py
"""
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from generar_menu_ivy import RAIZ, RES

DESTINO = RES / "textures/gui/escena"
#: El doble de lo que miden en la ventana, para que se vean nítidos.
CARTEL, TABLAS = (520, 716), (760, 800)
TINTA, SELLO = (66, 36, 18), (150, 38, 32)


def manchas(w, h, celdas, semilla, octavas=4):
    """Una mancha suave de 0 a 1, con detalle cada vez más fino."""
    azar = np.random.default_rng(semilla)
    total, peso = np.zeros((h, w)), 0
    for k in range(octavas):
        cw, ch = celdas[0] * 2**k, celdas[1] * 2**k
        capa = Image.fromarray((azar.random((ch + 1, cw + 1)) * 255).astype("uint8")).resize((w, h), Image.Resampling.BICUBIC)
        total += np.asarray(capa) / 255 * 0.5**k
        peso += 0.5**k
    return total / peso


def mezcla(a, b, t):
    return np.asarray(a)[None, None] * (1 - t[..., None]) + np.asarray(b)[None, None] * t[..., None]


def tablas():
    """La pared: tablas de pie, cada una de su tono, con la veta, las juntas y los clavos."""
    w, h = TABLAS
    azar = random.Random(4)
    im = np.zeros((h, w, 3))
    x, n = 0, 0
    while x < w:
        ancho = min(w - x, azar.choice((104, 118, 126, 138)))
        veta = manchas(ancho, h, (9, 3), 40 + n, 4)
        filo = 0.5 + 0.5 * np.sin(veta * 46 + np.linspace(0, 5, h)[:, None])
        tono = azar.uniform(0.82, 1.12)
        tabla = mezcla((78, 50, 33), (122, 80, 50), 0.35 * veta + 0.45 * filo * veta + 0.1) * tono
        u = np.linspace(0, 1, ancho)[None, :, None]
        tabla *= 0.80 + 0.28 * np.sin(np.pi * np.clip(u, 0, 1)) ** 0.5
        im[:, x:x + ancho] = tabla
        im[:, x:x + 3] *= 0.28
        im[:, x + 3:x + 5] *= 1.28
        x += ancho
        n += 1
    foto = Image.fromarray(np.clip(im, 0, 255).astype("uint8"))
    d = ImageDraw.Draw(foto, "RGBA")
    # Dos travesaños, arriba y abajo, por detrás de los carteles.
    x, n = 0, 0
    azar = random.Random(4)
    while x < w:
        ancho = min(w - x, azar.choice((104, 118, 126, 138)))
        azar.uniform(0, 1)
        for y in (46, h - 46):
            cx = x + ancho // 2
            d.ellipse((cx - 6, y - 4, cx + 8, y + 10), fill=(20, 10, 6, 150))
            d.ellipse((cx - 6, y - 6, cx + 6, y + 6), fill=(92, 88, 92, 255))
            d.ellipse((cx - 4, y - 5, cx + 2, y + 1), fill=(170, 166, 170, 255))
        x += ancho
    # La luz viene de arriba, del centro.
    yy, xx = np.mgrid[0:h, 0:w]
    lejos = np.hypot((xx - w / 2) / (w * 0.62), (yy - h * 0.34) / (h * 0.72))
    luz = np.clip(1.16 - 0.66 * lejos**1.6, 0.26, 1.16)
    return Image.fromarray(np.clip(np.asarray(foto) * luz[..., None], 0, 255).astype("uint8"))


def oeste(medida, color, t, cx, cy, alto, ancho, gasta):
    """Una palabra con letra de cartel del Oeste, encajada en ese sitio y con la tinta gastada."""
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/rye.ttf"), 200)
    a, b, c, e = f.getbbox(t)
    m = Image.new("L", (c - a, e - b))
    ImageDraw.Draw(m).text((-a, -b), t, font=f, fill=255)
    m = m.resize((ancho, alto), Image.Resampling.LANCZOS)
    hoja = Image.new("L", medida)
    hoja.paste(m, (round(cx - ancho / 2), round(cy - alto / 2)))
    im = Image.new("RGBA", medida, color + (255,))
    im.putalpha(Image.fromarray((np.asarray(hoja) * gasta).astype("uint8")))
    return im


def cartel():
    w, h = CARTEL
    borde = 14
    # El contorno: recto, con mordiscos pequeños y alguna esquina comida.
    yy, xx = np.mgrid[0:h, 0:w]
    dentro = np.minimum(np.minimum(xx - borde, w - borde - 1 - xx), np.minimum(yy - borde, h - borde - 1 - yy)).astype(float)
    mordido = (manchas(w, h, (26, 36), 7, 3) - 0.5) * 15
    esquina = np.zeros((h, w))
    for cx, cy, r in ((borde, h - borde, 34), (w - borde, borde, 22), (w - borde, h - borde, 15), (borde, borde, 12)):
        esquina = np.maximum(esquina, r - np.hypot(xx - cx, yy - cy))
    dentro = dentro + mordido - np.clip(esquina + (manchas(w, h, (40, 52), 9, 2) - 0.5) * 12, 0, None)
    forma = np.clip(dentro + 0.5, 0, 1)
    # El papel: amarillo viejo, con manchas, quemado por el borde y dos dobleces.
    vieja = manchas(w, h, (4, 6), 3, 5)
    fibra = manchas(w, h, (130, 180), 5, 2)
    papel = mezcla((244, 222, 176), (214, 176, 116), np.clip(vieja * 1.5 - 0.42, 0, 1)) + (fibra[..., None] - 0.5) * 15
    quema = np.exp(-np.clip(dentro, 0, None) / 20)
    papel = papel * (1 - 0.50 * quema[..., None] * np.array([0.72, 0.95, 1.18])[None, None])
    for cx, cy, r, f in ((w * 0.84, h * 0.80, 62, 0.13), (w * 0.14, h * 0.36, 40, 0.10)):  # Cercos de un vaso.
        aro = np.exp(-((np.hypot(xx - cx, yy - cy) - r) / 3.2) ** 2) * f * (0.5 + vieja)
        papel *= 1 - aro[..., None] * np.array([0.7, 1, 1.3])[None, None]
    for donde, eje in ((h * 0.335, yy), (h * 0.668, yy), (w * 0.5, xx)):
        q = eje - donde
        papel *= (1 - 0.13 * np.exp(-((q - 1.2) / 1.6) ** 2) + 0.07 * np.exp(-((q + 2.2) / 2.4) ** 2))[..., None]
    im = Image.fromarray(np.dstack([np.clip(papel, 0, 255), forma * 255]).astype("uint8"), "RGBA")
    # La tinta, gastada por zonas.
    gasta = np.clip(0.74 + 0.42 * manchas(w, h, (60, 84), 21, 3) - 0.34 * (manchas(w, h, (200, 276), 22, 1) > 0.80), 0, 1)
    im.alpha_composite(oeste((w, h), TINTA, "SE BUSCA", w / 2, 82, 74, 420, gasta))
    im.alpha_composite(oeste((w, h), SELLO, "RECOMPENSA", w / 2, 588, 27, 246, gasta))
    raya = Image.new("L", (w, h))
    d = ImageDraw.Draw(raya)
    for y, alto in ((130, 5), (139, 2), (556, 2)):
        d.rectangle((52, y, w - 53, y + alto - 1), fill=255)
    for x in (70, w - 71):  # Un rombo a cada lado de «Recompensa».
        d.polygon(((x + (22 if x < w / 2 else -22), 588), (x + (30 if x < w / 2 else -30), 580), (x + (38 if x < w / 2 else -38), 588), (x + (30 if x < w / 2 else -30), 596)), fill=255)
    # El marco de la foto: dos rayas, y dentro el fondo de la foto.
    d.rectangle((70, 156, w - 71, 496), fill=255)
    d.rectangle((75, 161, w - 76, 491), fill=0)
    d.rectangle((79, 165, w - 80, 487), fill=255)
    d.rectangle((81, 167, w - 82, 485), fill=0)
    tinta = Image.new("RGBA", (w, h), TINTA + (255,))
    tinta.putalpha(Image.fromarray((np.asarray(raya) * gasta).astype("uint8")))
    im.alpha_composite(tinta)
    foto = np.zeros((h, w, 4))
    lejos = np.clip(np.hypot((xx - w / 2) / 190, (yy - 300) / 190), 0, 1.3)
    foto[..., :3] = mezcla((228, 194, 138), (112, 74, 42), np.clip(lejos * 0.86 + (vieja - 0.5) * 0.30, 0, 1))
    foto[..., 3] = 0
    foto[168:485, 82:w - 82, 3] = 255
    im.alpha_composite(Image.fromarray(np.clip(foto, 0, 255).astype("uint8"), "RGBA"))
    # La chincheta, con su sombra sobre el papel.
    sombra = Image.new("RGBA", (w, h))
    ImageDraw.Draw(sombra).ellipse((w / 2 - 9, 22, w / 2 + 19, 50), fill=(40, 18, 8, 150))
    im.alpha_composite(sombra.filter(ImageFilter.GaussianBlur(4)))
    clavo = Image.new("RGBA", (4 * w, 4 * 60))
    d = ImageDraw.Draw(clavo)
    cx, cy = 2 * w, 4 * 32
    d.ellipse((cx - 52, cy - 52, cx + 52, cy + 52), fill=(112, 26, 24, 255))
    d.ellipse((cx - 48, cy - 50, cx + 46, cy + 42), fill=(196, 54, 46, 255))
    d.ellipse((cx - 26, cy - 34, cx + 22, cy + 10), fill=(226, 92, 78, 255))
    d.ellipse((cx - 24, cy - 32, cx - 2, cy - 12), fill=(255, 196, 184, 255))
    im.alpha_composite(clavo.resize((w, 60), Image.Resampling.LANCZOS))
    return im


if __name__ == "__main__":
    for nombre, im in (("tablon", tablas()), ("cartel", cartel())):
        im.save(DESTINO / f"{nombre}.png", optimize=True)
        (DESTINO / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
        print(nombre, im.size, (DESTINO / f"{nombre}.png").stat().st_size)
