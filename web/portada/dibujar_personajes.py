#!/usr/bin/env python3
"""Dibuja a Ivy, a Nube y a los vecinos con sus modelos y su ropa del juego, para la web.

    pip install numpy pillow
    CALVOS_ASSETS=carpeta python3 web/portada/dibujar_personajes.py

CALVOS_ASSETS es la carpeta donde se ha descomprimido el cliente de Minecraft: Nube es su gato blanco.
"""
import json
import math
import os
from pathlib import Path

import numpy as np
from PIL import Image

RAIZ = Path(__file__).resolve().parents[2]
RECURSOS = RAIZ / "mod/src/main/resources/assets/calvoscraft"
SALIDA = RAIZ / "web/publico/img"
FINURA = 3  # puntos por punto final, para suavizar los bordes
LUZ = {"north": 1.0, "south": 0.7, "east": 0.84, "west": 0.84, "up": 1.08, "down": 0.6}
MANIQUI = "chema"  # el que se prueba los premios de la Calvomática, sin nada en la cabeza


def textura(nombre):
    return np.asarray(Image.open(RECURSOS / f"textures/{nombre}.png").convert("RGBA")).astype(np.float32)


def girar(p, giro):
    """Gira un punto como los modelos del juego: por ejes, alrededor de su origen."""
    if not giro:
        return np.array(p, float)
    angulos = [giro.get(e, 0) for e in "xyz"] if "axis" not in giro else [giro["angle"] if giro["axis"] == e else 0 for e in "xyz"]
    q = np.array(p, float) - giro["origin"]
    for eje, a in enumerate(angulos):
        i, j, c, s = (eje + 1) % 3, (eje + 2) % 3, math.cos(math.radians(a)), math.sin(math.radians(a))
        q[i], q[j] = q[i] * c - q[j] * s, q[i] * s + q[j] * c
    return q + giro["origin"]


def esquinas(a, b):
    """Por cada cara: dónde cae la esquina de arriba a la izquierda de su dibujo, la de la derecha y la de abajo."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {
        "north": ((x1, y1, z0), (x0, y1, z0), (x1, y0, z0)), "south": ((x0, y1, z1), (x1, y1, z1), (x0, y0, z1)),
        "east": ((x1, y1, z1), (x1, y1, z0), (x1, y0, z1)), "west": ((x0, y1, z0), (x0, y1, z1), (x0, y0, z0)),
        "up": ((x0, y1, z0), (x1, y1, z0), (x0, y1, z1)), "down": ((x0, y0, z1), (x1, y0, z1), (x0, y0, z0)),
    }


def modelo(nombre):
    m = json.loads((RECURSOS / f"models/item/{nombre}.json").read_text())
    if "elements" not in m:  # misma forma que otro, con dibujos cambiados
        padre = modelo(m["parent"].split("item/")[1])
        m = padre | m | {"textures": padre["textures"] | m.get("textures", {})}
    return m


def pieza(nombre, colocar):
    """Caras de un modelo del juego; colocar pasa de sus medidas a las del personaje."""
    m, dibujos = modelo(nombre), {}
    for e in m["elements"]:
        for cara, p in esquinas(e["from"], e["to"]).items():
            f = e["faces"].get(cara)
            if not f:
                continue
            ref = f["texture"][1:]
            if ref not in dibujos:
                ruta = m["textures"][ref].split(":")[1]
                t = textura(ruta)
                animada = (RECURSOS / f"textures/{ruta}.png.mcmeta").exists()
                dibujos[ref] = t[: t.shape[1]] if animada else t
            t = dibujos[ref]
            u0, v0, u1, v1 = np.array(f["uv"]) / 16 * [t.shape[1], t.shape[0], t.shape[1], t.shape[0]]
            yield [np.array(colocar(girar(q, e.get("rotation")))) for q in p], t, (u0, v0, u1, v1), LUZ[cara] if not e.get("light_emission") else 1.0


def cuerpo(nombre):
    """Caras de una skin de 64 x 64, con su capa de encima algo más grande."""
    t = textura(f"entity/{nombre}")
    for x, y, w, h, u, v, u2, v2 in (
        (0, 24, 8, 8, 0, 0, 32, 0), (0, 12, 8, 12, 16, 16, 16, 32), (6, 12, 4, 12, 40, 16, 40, 32), (-6, 12, 4, 12, 32, 48, 48, 48), (2, 0, 4, 12, 0, 16, 0, 32), (-2, 0, 4, 12, 16, 48, 0, 48),
    ):
        d = 8 if h == 8 else 4
        for (a, b), crece in (((u, v), 0), ((u2, v2), 0.25)):
            yield from caja_de_piel(t, a, b, (x - w / 2 - crece, y - crece, -d / 2 - crece), (x + w / 2 + crece, y + h + crece, d / 2 + crece), w, h, d)


def caja_de_piel(t, a, b, desde, hasta, w, h, d, colocar=lambda p: p):
    """Una caja con el dibujo repartido como en las criaturas del juego, a partir del punto (a, b) de su textura."""
    zonas = {"north": (a + d, b + d, w, h), "east": (a, b + d, d, h), "west": (a + d + w, b + d, d, h), "south": (a + 2 * d + w, b + d, w, h), "up": (a + d + w, b + d, -w, -d), "down": (a + d + w, b, w, d)}
    for cara, p in esquinas(desde, hasta).items():
        zu, zv, zw, zh = zonas[cara]
        yield [np.array(colocar(np.array(q, float))) for q in p], t, (zu, zv, zu + zw, zv + zh), LUZ[cara]


# El gato del juego, sentado: (punto de la textura), (esquina y medidas de la caja), (dónde se une al cuerpo), giro.
GATO = (
    ((0, 0), (-2.5, -2, -3, 5, 4, 5), (0, 11.7, -8), 0),  # cabeza, hocico y orejas
    ((0, 24), (-1.5, 0, -4, 3, 2, 2), (0, 11.7, -8), 0),
    ((0, 10), (-2, -3, 0, 1, 1, 2), (0, 11.7, -8), 0),
    ((6, 10), (1, -3, 0, 1, 1, 2), (0, 11.7, -8), 0),
    ((20, 0), (-2, 3, -8, 4, 16, 6), (0, 8, -5), math.pi / 4),  # cuerpo
    ((0, 15), (-0.5, 0, 0, 1, 8, 1), (0, 23, 6), 1.7279),  # cola, en dos trozos
    ((4, 15), (-0.5, 0, 0, 1, 8, 1), (0, 22, 13.2), 2.6704),
    ((8, 13), (-1, 0, 1, 2, 6, 2), (1.1, 21, 1), -math.pi / 2),  # patas de atrás y de delante
    ((8, 13), (-1, 0, 1, 2, 6, 2), (-1.1, 21, 1), -math.pi / 2),
    ((40, 0), (-1, 0, 0, 2, 10, 2), (1.2, 16.1, -7), -math.pi / 20),
    ((40, 0), (-1, 0, 0, 2, 10, 2), (-1.2, 16.1, -7), -math.pi / 20),
)


def gato(color, x, z):
    """Un gato de Minecraft sentado en (x, z). En sus medidas la y va hacia abajo y el suelo está en 24."""
    t = np.asarray(Image.open(Path(os.environ["CALVOS_ASSETS"]) / f"assets/minecraft/textures/entity/cat/cat_{color}.png").convert("RGBA")).astype(np.float32)
    for (a, b), (cx, cy, cz, w, h, d), (ux, uy, uz), giro in GATO:
        c, s = math.cos(giro), math.sin(giro)

        def colocar(p, c=c, s=s, ux=ux, uy=uy, uz=uz):
            y, z0 = -p[1] * c - p[2] * s, -p[1] * s + p[2] * c
            return np.array([(p[0] - ux) * 0.8 + x, (24 - uy - y) * 0.8, (z0 + uz) * 0.8 + z])

        yield from caja_de_piel(t, a, b, (-cx - w, -cy - h, cz), (-cx, -cy, cz + d), w, h, d, colocar)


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


def main():
    ejes = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ivy.json").read_text())
    ivy = []
    for parte in ("pierna_derecha", "pierna_izquierda", "torso", "brazo_derecho", "brazo_izquierdo", "coleta_derecha", "coleta_izquierda", "cabeza_contenta"):
        eje = np.array(ejes[parte.removesuffix("_contenta")]) - 8
        ivy += pieza("ivy/" + parte, lambda p, eje=eje: p + eje)
    ivy += gato("white", 17.6, 2.4)
    im = dibujar(ivy, 1600, 1500, 34, giro=-20, inclinacion=6, centro=8, suelo=-4)
    guardar(im.crop(im.getbbox()), "ivy")

    # Los vecinos van rectos y todos a la misma medida: así los gorros de la Calvomática les encajan.
    for v in sorted((RECURSOS / "models/item/vecinos").glob("*.json")):
        caras = list(cuerpo("vecino_" + v.stem))
        if v.stem == MANIQUI:
            guardar(dibujar(caras, 240, 460, 10), "maniqui")
        caras += pieza("vecinos/" + v.stem, lambda p: (p - [8, 1.6, 8]) * 0.625 + [0, 24, 0])
        guardar(dibujar(caras, 240, 460, 10), "vecino-" + v.stem)


if __name__ == "__main__":
    main()
