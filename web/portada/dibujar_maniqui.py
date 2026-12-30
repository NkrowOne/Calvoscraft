#!/usr/bin/env python3
"""Dibuja el maniquí que se prueba los premios de la Calvomática en la web, con la ropa de un vecino.

    pip install numpy pillow
    python3 web/portada/dibujar_maniqui.py

Va recto y a la medida de los gorros de dibujar_gorros.py, para que le encajen.
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = RAIZ / "mod/src/main/resources/assets/calvoscraft"
SALIDA = RAIZ / "web/publico/img"
FINURA = 3  # puntos por punto final, para suavizar los bordes
LUZ = {"north": 1.0, "south": 0.7, "east": 0.84, "west": 0.84, "up": 1.08, "down": 0.6}
VECINO = "chema"


def textura(nombre):
    return np.asarray(Image.open(RECURSOS / f"textures/{nombre}.png").convert("RGBA")).astype(np.float32)


def esquinas(a, b):
    """Por cada cara: dónde cae la esquina de arriba a la izquierda de su dibujo, la de la derecha y la de abajo."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {
        "north": ((x1, y1, z0), (x0, y1, z0), (x1, y0, z0)), "south": ((x0, y1, z1), (x1, y1, z1), (x0, y0, z1)),
        "east": ((x1, y1, z1), (x1, y1, z0), (x1, y0, z1)), "west": ((x0, y1, z0), (x0, y1, z1), (x0, y0, z0)),
        "up": ((x0, y1, z0), (x1, y1, z0), (x0, y1, z1)), "down": ((x0, y0, z1), (x1, y0, z1), (x0, y0, z0)),
    }


def cuerpo(nombre):
    """Caras de una skin de 64 x 64, con su capa de encima algo más grande."""
    t = textura(f"entity/{nombre}")
    for x, y, w, h, u, v, u2, v2 in (
        (0, 24, 8, 8, 0, 0, 32, 0), (0, 12, 8, 12, 16, 16, 16, 32), (6, 12, 4, 12, 40, 16, 40, 32), (-6, 12, 4, 12, 32, 48, 48, 48), (2, 0, 4, 12, 0, 16, 0, 32), (-2, 0, 4, 12, 16, 48, 0, 48),
    ):
        d = 8 if h == 8 else 4
        for (a, b), crece in (((u, v), 0), ((u2, v2), 0.25)):
            yield from caja_de_piel(t, a, b, (x - w / 2 - crece, y - crece, -d / 2 - crece), (x + w / 2 + crece, y + h + crece, d / 2 + crece), w, h, d)


def caja_de_piel(t, a, b, desde, hasta, w, h, d):
    """Una caja con el dibujo repartido como en las criaturas del juego, a partir del punto (a, b) de su textura."""
    zonas = {"north": (a + d, b + d, w, h), "east": (a, b + d, d, h), "west": (a + d + w, b + d, d, h), "south": (a + 2 * d + w, b + d, w, h), "up": (a + d + w, b + d, -w, -d), "down": (a + d + w, b, w, d)}
    for cara, p in esquinas(desde, hasta).items():
        zu, zv, zw, zh = zonas[cara]
        yield [np.array(q, float) for q in p], t, (zu, zv, zu + zw, zv + zh), LUZ[cara]


def dibujar(caras, ancho, alto, escala, giro=0, inclinacion=0, centro=0.0, suelo=0.0):
    """Vista de frente sin perspectiva. escala: puntos por unidad. centro y suelo: qué punto del personaje cae abajo en medio."""
    W, H, k = ancho * FINURA, alto * FINURA, escala * FINURA
    color, fondo = np.zeros((H, W, 4), np.float32), np.full((H, W), 1e9, np.float32)
    g, i = math.radians(giro), math.radians(inclinacion)
    capas = []
    for (o, u, v), t, zona, luz in caras:
        def a_vista(p):
            x, z = p[0] * math.cos(g) - p[2] * math.sin(g), p[0] * math.sin(g) + p[2] * math.cos(g)
            return np.array([W / 2 - (x - centro) * k, H - ((p[1] - suelo) * math.cos(i) - z * math.sin(i)) * k, (z * math.cos(i) + p[1] * math.sin(i))])
        o, u, v = a_vista(o), a_vista(u), a_vista(v)
        capas.append((o, u - o, v - o, t, zona, luz))
    for opaca in (True, False):  # primero lo macizo y luego lo translúcido, de atrás adelante
        for o, u, v, t, (u0, v0, u1, v1), luz in sorted(capas, key=lambda c: -(c[0] + (c[1] + c[2]) / 2)[2]):
            det = u[0] * v[1] - u[1] * v[0]
            if abs(det) < 1e-6:
                continue
            xs, ys = [o[0], o[0] + u[0], o[0] + v[0], o[0] + u[0] + v[0]], [o[1], o[1] + u[1], o[1] + v[1], o[1] + u[1] + v[1]]
            x0, x1, y0, y1 = max(0, int(min(xs))), min(W, int(max(xs)) + 2), max(0, int(min(ys))), min(H, int(max(ys)) + 2)
            if x0 >= x1 or y0 >= y1:
                continue
            Y, X = np.mgrid[y0:y1, x0:x1] + 0.5
            a, b = ((X - o[0]) * v[1] - (Y - o[1]) * v[0]) / det, (u[0] * (Y - o[1]) - u[1] * (X - o[0])) / det
            z = o[2] + a * u[2] + b * v[2]
            tu = np.clip(u0 + a * (u1 - u0), min(u0, u1), max(u0, u1) - 1e-3).astype(int).clip(0, t.shape[1] - 1)
            tv = np.clip(v0 + b * (v1 - v0), min(v0, v1), max(v0, v1) - 1e-3).astype(int).clip(0, t.shape[0] - 1)
            q = t[tv, tu]
            A = q[..., 3] / 255
            ve = (a >= 0) & (a < 1) & (b >= 0) & (b < 1) & (z < fondo[y0:y1, x0:x1] + 1e-3) & ((A > 0.95) if opaca else (A > 0.02) & (A <= 0.95))
            zona = color[y0:y1, x0:x1]
            m = A[ve][:, None]
            zona[ve, :3] = zona[ve, :3] * (1 - m) + np.minimum(q[ve][:, :3] * luz, 255) * m
            zona[ve, 3] = np.maximum(zona[ve, 3], 255 * m[:, 0])
            if opaca:
                fondo[y0:y1, x0:x1][ve] = z[ve]
    im = color.reshape(alto, FINURA, ancho, FINURA, 4)
    peso = im[..., 3:].sum((1, 3))
    rgb = (im[..., :3] * im[..., 3:]).sum((1, 3)) / np.maximum(peso, 1)
    return Image.fromarray(np.concatenate([rgb, peso / FINURA**2], -1).clip(0, 255).astype(np.uint8))


def guardar(im, nombre):
    im.save(SALIDA / f"{nombre}.webp", quality=88, method=6)
    print(nombre, im.size)


if __name__ == "__main__":
    guardar(dibujar(list(cuerpo("vecino_" + VECINO)), 240, 460, 10), "maniqui")
