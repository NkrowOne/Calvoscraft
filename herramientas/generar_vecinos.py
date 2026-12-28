#!/usr/bin/env python3
"""Dibuja las skins de los vecinos calvos que pasean por la ciudad (64x64, modelo ancho)."""
import random
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/textures/entity"
PIELES = [(236, 188, 156), (224, 172, 138), (198, 134, 96), (141, 85, 55), (244, 206, 178), (172, 112, 74), (232, 180, 146), (110, 66, 44)]
# ropa, detalle, pantalón, zapatos, pelo de la barba, barba, gafas
ROPA = [
    ((63, 150, 232), (255, 255, 255), (44, 56, 92), (240, 240, 240), (70, 44, 28), "bigote", False),
    ((240, 67, 122), (255, 214, 90), (52, 52, 60), (30, 30, 34), (40, 28, 22), "barba", True),
    ((245, 197, 66), (40, 60, 110), (70, 92, 140), (220, 60, 60), (150, 90, 40), "ninguna", True),
    ((96, 190, 90), (250, 250, 250), (90, 74, 56), (60, 44, 32), (26, 20, 18), "perilla", False),
    ((250, 250, 250), (240, 67, 122), (63, 110, 190), (250, 250, 250), (190, 120, 60), "vikingo", False),
    ((140, 82, 200), (108, 234, 255), (36, 36, 44), (245, 197, 66), (30, 22, 18), "bigote", True),
    ((240, 130, 50), (255, 255, 255), (60, 70, 84), (40, 40, 46), (150, 150, 150), "barba", False),
    ((40, 48, 66), (63, 150, 232), (110, 110, 120), (240, 240, 240), (20, 16, 14), "ninguna", False),
]


def tono(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c) + (255,)


def caja(im, x, y, w, h, c, rng, borde=0.86):
    """Rectángulo con grano y borde algo más oscuro para que no quede plano."""
    for i in range(w):
        for j in range(h):
            f = 1 + rng.uniform(-0.035, 0.035) - (0.05 if j == h - 1 else 0) - (1 - borde) * 0.5 * (i in (0, w - 1))
            im.putpixel((x + i, y + j), tono(c, f))


def prisma(im, u, v, w, h, d, c, rng):
    """Todas las caras de una caja del modelo con su esquina de textura en (u, v)."""
    caja(im, u + d, v, w, d, tuple(min(255, int(q * 1.06)) for q in c), rng)
    caja(im, u + d + w, v, w, d, tuple(int(q * 0.8) for q in c), rng)
    for i, ancho in ((0, d), (d, w), (d + w, d), (2 * d + w, w)):
        caja(im, u + i, v + d, ancho, h, c, rng)


def vecino(n):
    rng = random.Random(n)
    piel, (ropa, detalle, pantalon, zapato, pelo, barba, gafas) = PIELES[n], ROPA[n]
    im = Image.new("RGBA", (64, 64))
    p = lambda x, y, c, f=1.0: im.putpixel((x, y), tono(c, f))
    prisma(im, 0, 0, 8, 8, 8, piel, rng)
    # Brillo de la calva.
    for x, y in ((10, 2), (11, 2), (10, 3), (12, 2), (11, 1)):
        p(x, y, (255, 246, 236))
    p(10, 9, (255, 240, 226))
    # Cara: (8..15, 8..15).
    for x in (9, 10, 13, 14):
        p(x, 11, pelo, 0.9)
    for x, c in ((9, (250, 250, 250)), (10, (60, 90, 150)), (13, (60, 90, 150)), (14, (250, 250, 250))):
        p(x, 12, c)
    p(11, 13, piel, 0.88)
    p(12, 13, piel, 0.88)
    for x in (11, 12):
        p(x, 14, (150, 70, 66))
    if gafas:
        for x in range(8, 16):
            p(x, 12, (24, 24, 30) if x not in (9, 14) else (120, 190, 230))
        for x in (4, 5, 6, 7, 16, 17, 18, 19):
            p(x, 12, (24, 24, 30))
    if barba in ("bigote", "vikingo", "barba"):
        for x in range(9 + (barba == "bigote"), 15 - (barba == "bigote")):
            p(x, 13, pelo)
    if barba in ("barba", "vikingo", "perilla"):
        for x in range(8, 16) if barba != "perilla" else (11, 12):
            for y in (14, 15):
                if not (y == 14 and x in (11, 12) and barba != "perilla"):
                    p(x, y, pelo, rng.uniform(0.9, 1.08))
    if barba == "barba":
        for x in (5, 6, 7, 16, 17, 18):
            for y in (13, 14, 15):
                p(x, y, pelo, 0.95)
    # Cuerpo con franja, brazos con manga corta y piernas con zapatos.
    prisma(im, 16, 16, 8, 12, 4, ropa, rng)
    for x in range(16, 40):
        for y in (24, 25):
            p(x, y, detalle)
    for x in (23, 24):
        p(x, 20, piel)
    if n % 3 == 0:
        for x, y in ((21, 22), (22, 22), (21, 23)):
            p(x, y, detalle)
    for u, v in ((40, 16), (32, 48)):
        prisma(im, u, v, 4, 12, 4, piel, rng)
        caja(im, u + 4, v, 4, 4, ropa, rng)
        caja(im, u, v + 4, 16, 5 if n % 2 else 9, ropa, rng)
        for x in range(u, u + 16):
            p(x, v + 4 + (4 if n % 2 else 8), detalle)
    for u, v in ((0, 16), (16, 48)):
        prisma(im, u, v, 4, 12, 4, pantalon, rng)
        caja(im, u, v + 13, 16, 3, zapato, rng)
        caja(im, u + 8, v, 4, 4, zapato, rng)
    return im


for n in range(8):
    RES.mkdir(parents=True, exist_ok=True)
    vecino(n).save(RES / f"vecino_{n}.png", optimize=True)
