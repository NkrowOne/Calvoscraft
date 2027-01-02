#!/usr/bin/env python3
"""Los dibujos de la ventana de la carrera de cerdos (cliente/CarreraPropia.java): cada cerdo entero, su cara y corriendo; el público, las vallas, la tierra y el barro. Van en textures/gui/cerdo.

  python3 generar_carrera.py              # los escribe
  python3 generar_carrera.py muestra.png  # y una hoja para revisarlos

Los cerdos y el público son los de cerdos.py: al cambiar uno allí, hay que volver a ejecutar esto.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

import cerdos
from retrato_ivy import giro

SALIDA = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/textures/gui/cerdo"
#: Los fotogramas de una zancada y lo que mide cada uno: el doble de lo que ocupa en la ventana con la escala más pequeña. CarreraPropia los corta por igual.
PASOS, ANCHO, ALTO = 8, 144, 108
CUANTOS = len(cerdos.CALLES)


def junta(fuera, dentro):
    """Dos giros seguidos sobre x como uno solo: matriz y punto sobre el que gira."""
    (a, p), (b, q) = fuera, dentro
    m = a @ b
    t = a @ (q - b @ q - p) + p
    return m, np.linalg.lstsq(np.eye(3) - m, t, rcond=None)[0]


def corriendo(i, k):
    """Un fotograma de la carrera, visto de lado, con la cabeza a la derecha."""
    f, r = math.tau * k / PASOS, cerdos.Retrato(34, 66, 9, 360)
    eje = lambda grados: giro("x", math.radians(grados + 1e-3))
    sube = 1.3 * (1 + math.sin(f - 0.5))
    cuerpo = (eje(5.5 * math.sin(f + 0.9)), np.array([0, 10.0, 0]))
    r.cerdo(i, posturas=dict(cuerpo=cuerpo, pata=lambda x, z: junta(cuerpo, (eje((44 if z < 0 else 42) * math.sin(f + (0 if z < 0 else 2.5) + (0.35 if x < 0 else 0))), np.array([0, 6.5, z + 2.0 * (z > 0) - 0])))), sube=sube)
    # El suelo, siempre a la misma altura: un punto que no se ve.
    r.f.puntos.append((np.array([[0.0, -1.2, 0.0]]) @ r.f.camara.T).astype(np.float32))
    r.f.colores.append(np.zeros((1, 4), np.uint8))
    return r.f.revelar()


def recortar(ims, w, h, aire=0.02):
    """Todos por el mismo sitio, para que no bailen, y con un filo oscuro que los separa del fondo."""
    cajas = [im.getbbox() for im in ims]
    x0, y0, x1, y1 = min(c[0] for c in cajas), min(c[1] for c in cajas), max(c[2] for c in cajas), max(c[3] for c in cajas)
    k = min(w / (x1 - x0), h / (y1 - y0)) * (1 - 2 * aire)
    hojas = []
    for im in ims:
        im = im.crop((x0, y0, x1, y1)).resize((round((x1 - x0) * k), round((y1 - y0) * k)), Image.Resampling.LANCZOS)
        hoja = Image.new("RGBA", (w, h))
        hoja.alpha_composite(im, ((w - im.width) // 2, h - im.height - round(h * aire)))
        hojas.append(filo(hoja, 2, 0.55))
    return hojas


def filo(hoja, grueso, cuanto):
    a = hoja.getchannel("A").filter(ImageFilter.MaxFilter(2 * grueso + 1)).filter(ImageFilter.GaussianBlur(grueso * 0.6))
    fondo = Image.new("RGBA", hoja.size, (18, 10, 12, 0))
    fondo.putalpha(a.point(lambda v: round(v * cuanto)))
    fondo.alpha_composite(hoja)
    return fondo


def tira(ims):
    t = Image.new("RGBA", (ims[0].width * len(ims), ims[0].height))
    for k, im in enumerate(ims):
        t.paste(im, (k * im.width, 0))
    return t


def publico(n):
    """Tres de los que animan, de frente."""
    r = cerdos.Retrato(52, 8, 10, 420)
    for x0, y0, z0, x1, y1, z1, c, *g in cerdos.grupo(n):
        caras = c
        if not isinstance(c[0], int):
            base, filas, colores = c
            d = Image.new("RGBA", (8, 8), base)
            for y, fila in enumerate(filas):
                for x, l in enumerate(fila):
                    if l != ".":
                        d.putpixel((x, y), colores[l])
            liso = Image.new("RGBA", (8, 8), base)
            caras = dict(north=d, south=liso, up=liso, down=liso, east=liso, west=liso)
        r.caja(x0, y0, z0, x1, y1, z1, caras, g[0] if g else None)
    return r.f.revelar()


def suelo(w, h, colores, semilla, grano=4):
    """Tierra a cuadros, como los bloques del juego: cada punto suyo, de varios de la imagen."""
    azar = np.random.default_rng(semilla)
    gw, gh = w // grano, h // grano
    a = azar.choice(len(colores), (gh, gw), p=[c[1] for c in colores])
    b = np.array([c[0] for c in colores], float)[a] * (1 + azar.uniform(-0.03, 0.03, (gh, gw, 1)))
    return Image.fromarray(np.clip(b, 0, 255).astype(np.uint8), "RGB").resize((gw * grano, gh * grano), Image.Resampling.NEAREST)


def tierra():
    im = suelo(1792, 96, [((134, 92, 60), .40), ((122, 83, 54), .30), ((146, 102, 68), .18), ((104, 70, 46), .08), ((164, 122, 86), .04)], 5)
    # Las huellas de otras carreras, a lo largo.
    capa = Image.new("RGBA", im.size)
    d = ImageDraw.Draw(capa)
    azar = np.random.default_rng(9)
    for _ in range(150):
        x, y = azar.integers(0, 1780), azar.integers(4, 88)
        d.rectangle((x, y, x + azar.integers(2, 7) * 4, y + 3), fill=(70, 44, 28, int(azar.integers(40, 90))))
    return Image.alpha_composite(im.convert("RGBA"), capa)


def barro():
    """El charco de una calle, con los bordes deshechos y brillos de agua."""
    w, h = 448, 96
    im = suelo(w, h, [((74, 50, 40), .5), ((62, 42, 35), .3), ((86, 60, 47), .2)], 3).convert("RGBA")
    azar = np.random.default_rng(21)
    d = ImageDraw.Draw(im)
    for _ in range(26):
        x, y, n = azar.integers(6, w // 4 - 14), azar.integers(2, h // 4 - 2), azar.integers(2, 8)
        d.rectangle((x * 4, y * 4, (x + n) * 4, y * 4 + 3), fill=(118, 92, 82, 255) if azar.random() < .7 else (168, 148, 140, 255))
    a = np.zeros((h // 4, w // 4), np.uint8)
    for y in range(h // 4):
        a[y, int(2 + 3.5 * (1 + math.sin(y * 0.9)) + azar.integers(0, 3)):w // 4 - int(2 + 3.5 * (1 + math.cos(y * 0.7)) + azar.integers(0, 3))] = 255
    im.putalpha(Image.fromarray(a).resize((w, h), Image.Resampling.NEAREST))
    return im


def valla():
    """La que saltan, vista de lado a lo largo de la calle: dos postes y un tablón a rayas."""
    r = cerdos.Retrato(24, 74, 14, 300)
    blanco, rojo, pie = (250, 246, 236), (206, 48, 52), (196, 150, 92)
    for x in (-9, 8):
        r.caja(x, 0, -0.5, x + 1, 8.5, 0.5, pie)
        r.caja(x - 0.4, 0, -2, x + 1.4, 0.8, 2, pie)
    for k in range(8):
        r.caja(-8 + 2 * k, 5, -0.4, -6 + 2 * k, 8, 0.4, blanco if k % 2 else rojo)
    return r.f.revelar()


def encajada(im, w, h):
    return recortar([im], w, h)[0]


def escribir(nombre, im):
    SALIDA.mkdir(parents=True, exist_ok=True)
    # Con 256 colores pesan cinco veces menos y se ven igual.
    im.quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(SALIDA / f"{nombre}.png", optimize=True)
    (SALIDA / f"{nombre}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True, "clamp": True}}) + "\n")
    return im


def todos():
    hechos = {}
    for i in range(CUANTOS):
        hechos[f"entero_{i + 1}"] = cerdos.entero(i, 400)
        hechos[f"cara_{i + 1}"] = cerdos.cabeza(i, 128)
        hechos[f"corre_{i + 1}"] = tira(recortar([corriendo(i, k) for k in range(PASOS)], ANCHO, ALTO))
    for n in range(len(cerdos.PUBLICO)):
        hechos[f"publico_{n + 1}"] = encajada(publico(n), 256, 144)
    hechos["tierra"], hechos["barro"], hechos["valla"] = tierra(), barro(), encajada(valla(), 64, 96)
    return hechos


if __name__ == "__main__":
    hechos = {n: escribir(n, im) for n, im in todos().items()}
    print(f"{len(hechos)} dibujos, {sum((SALIDA / f'{n}.png').stat().st_size for n in hechos) / 1024:.0f} KB")
    if len(sys.argv) > 1:
        filas, y = [], 0
        for n, im in hechos.items():
            filas.append((im, y))
            y += im.height + 8
        hoja = Image.new("RGB", (max(im.width for im, _ in filas), y), (58, 40, 36))
        for im, a in filas:
            hoja.paste(im, (0, a), im)
        hoja.save(sys.argv[1])
