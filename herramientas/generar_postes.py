#!/usr/bin/env python3
"""Los postes para ir de un barrio a otro (ver Postes.java), con un bloque de cielo estrellado encima.
Hay que repetirlo si cambia alguno en herramientas/ciudad/postes.py.

  python3 generar_postes.py

El cielo son tres capas, una detrás de otra: la nebulosa, del color del barrio, y dos de estrellas que suben a distinta velocidad. Al andar alrededor, unas tapan a otras y parece hondo.
Medidas en 1/16 de bloque: x al este, y hacia arriba desde el suelo y z al sur.
"""
import colorsys
import json
import math
import shutil

import numpy as np
from PIL import Image

from generar_senales import CREMA, NEGRO, ORO, PIEDRA, RES, TINTA, Senal, ajustar, guardar, liso, pintada
from plano_ciudad import BARRIOS, datos

CUADROS = 64
TAU = 2 * math.pi


# --- El cielo ---------------------------------------------------------------------------------------------------


def nebulosa(color, n=32, cuadros=32):
    """Repite en los dos sentidos y también en el tiempo."""
    h, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in color))
    tono = lambda dh, s_, v_: np.array(colorsys.hsv_to_rgb((h + dh) % 1, min(1, s_), v_)) * 255
    negro, hondo, vivo, claro = tono(0.03, 0.85, 0.07), tono(0.05, max(s, 0.7), 0.3), tono(-0.02, max(s * 0.9, 0.55), 0.85), tono(-0.09, 0.35, 1)
    y, x = np.meshgrid((np.arange(n) + 0.5) / n, (np.arange(n) + 0.5) / n, indexing="ij")
    tira = np.zeros((n * cuadros, n, 3))
    for q in range(cuadros):
        t = q / cuadros
        u = x + 0.11 * np.sin(TAU * (y + t)) + 0.05 * np.sin(TAU * (2 * y - x - t) + 1.3)
        w = y + 0.10 * np.sin(TAU * (x - t) + 0.7) + 0.05 * np.sin(TAU * (2 * x + y + t) + 2.1)
        a = np.sin(TAU * (u + w)) + 0.6 * np.sin(TAU * (2 * u - w + t) + 1) + 0.45 * np.sin(TAU * (u - 2 * w) + 2.6)
        b = np.sin(TAU * (u - w - t) + 0.4) + 0.5 * np.sin(TAU * (3 * u + w) + 1.9)
        velo = np.exp(-((a / 0.5) ** 2)) * 0.46 + np.clip(b + 0.5, 0, 2) * 0.27
        k = np.clip(velo, 0, 1)[..., None]
        c = negro + (hondo - negro) * np.clip(k * 2.2, 0, 1) + (vivo - hondo) * np.clip(k * 2.1 - 0.75, 0, 1) + (claro - vivo) * np.clip(k * 3.2 - 2.35, 0, 1)
        tira[q * n : q * n + n] = c
    return Image.fromarray(tira.clip(0, 255).astype(np.uint8))


def estrellas(semilla, cuantas, grandes, paso, estela, n=64):
    """Puntos que suben, algunos con brazos y con estela. paso: lo que sube por cuadro."""
    azar = np.random.default_rng(semilla)
    tira = np.zeros((n * CUADROS, n, 4), np.uint8)
    tintes = ((255, 255, 255), (214, 226, 255), (255, 232, 196), (190, 240, 255))
    todas = [(azar.integers(n), azar.integers(n), i < grandes, tintes[azar.integers(4)], azar.integers(CUADROS), azar.integers(1, 4)) for i in range(cuantas)]
    for q in range(CUADROS):
        for x, y, grande, c, fase, veces in todas:
            y = (y - paso * q) % n
            brillo = 0.72 + 0.28 * math.sin(TAU * (veces * q + fase) / CUADROS)

            def punto(px, py, k):
                a, b = q * n + (py % n), px % n
                if k * 255 > tira[a, b, 3]:
                    tira[a, b] = [*(round(v * (0.55 + 0.45 * k)) for v in c), round(255 * min(1, k))]
            punto(x, y, 1 if grande else brillo)
            if grande:
                for i, k in ((1, 0.9), (2, 0.55 * brillo)):
                    for dx, dy in ((i, 0), (-i, 0), (0, i), (0, -i)):
                        punto(x + dx, y + dy, k * brillo)
            for i in range(1, estela + 1):
                punto(x, y + i + (2 if grande else 0), 0.6 * (1 - i / (estela + 1)))
    return Image.fromarray(tira)


def animada(ruta, im, tics, mezcla=False):
    f = RES / f"textures/item/{ruta}.png"
    f.parent.mkdir(parents=True, exist_ok=True)
    (im.quantize(128, dither=Image.Dither.NONE) if im.mode == "RGB" else im).save(f, optimize=True)
    f.with_suffix(".png.mcmeta").write_text(json.dumps({"animation": {"frametime": tics, **({"interpolate": True} if mezcla else {})}}) + "\n")


class Cielo:
    """Las tres capas de un poste. Cada textura ocupa un bloque y se repite."""

    def __init__(self, centro, escala=1.0):
        self.centro, self.escala, self.elementos = centro, escala, []

    def cara(self, cara, a, b, textura):
        """El trozo de plano de a hasta b, partido donde se repite la textura. En una de las tres medidas, a y b coinciden."""
        fijo = next(i for i in range(3) if a[i] == b[i])
        i, j = [k for k in range(3) if k != fijo]
        if fijo == 0:
            i, j = 2, 1
        cortes = lambda p, q: [p, *(v for v in range(math.ceil(p / 16) * 16, math.ceil(q / 16) * 16, 16) if p < v < q), q]
        for p0, p1 in zip(cortes(a[i], b[i]), cortes(a[i], b[i])[1:]):
            for q0, q1 in zip(cortes(a[j], b[j]), cortes(a[j], b[j])[1:]):
                de, hasta = list(a), list(b)
                de[i], hasta[i], de[j], hasta[j] = p0, p1, q0, q1
                u0, v0 = p0 - 16 * math.floor(p0 / 16), 16 - (q1 - 16 * math.floor(q0 / 16))
                uv = [u0, v0, u0 + p1 - p0, v0 + q1 - q0]
                if cara in ("north", "east"):  # así sigue por las cuatro caras hacia el mismo lado
                    uv[0], uv[2] = uv[2], uv[0]
                m = lambda p: [round(8 + (v - o) / self.escala, 4) for v, o in zip(p, self.centro)]
                self.elementos.append({"from": m(de), "to": m(hasta), "shade": False, "light_emission": 15, "faces": {cara: {"uv": [round(v, 4) for v in uv], "texture": textura}}})

    def caja(self, x, y0, y1, textura, tapas=False):
        for cara, a, b in (("north", (-x, y0, -x), (x, y1, -x)), ("south", (-x, y0, x), (x, y1, x)), ("west", (-x, y0, -x), (-x, y1, x)), ("east", (x, y0, -x), (x, y1, x))):
            self.cara(cara, a, b, textura)
        if tapas:
            for cara, y in (("up", y1), ("down", y0)):
                self.cara(cara, (-x, y, -x), (x, y, x), textura)

    def escribir(self, ruta, barrio):
        t = {"n": f"calvoscraft:item/poste/nebulosa_{barrio}", "e": "calvoscraft:item/poste/estrellas", "g": "calvoscraft:item/poste/estrellas_grandes"}
        guardar(RES / f"models/item/{ruta}.json", {"textures": {**t, "particle": t["n"]}, "elements": self.elementos})
        guardar(RES / f"items/{ruta}.json", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}})


# --- Los postes -------------------------------------------------------------------------------------------------


class Poste(Senal):
    def escribir(self, ruta, centro, escala=1.0):
        self.java(escala, centro)
        for carpeta, fin in (("models/item", ".json"), ("items", ".json"), ("textures/item", ".png")):
            de, a = RES / carpeta / f"senal/{self.nombre}{fin}", RES / carpeta / f"{ruta}{fin}"
            a.parent.mkdir(parents=True, exist_ok=True)
            if fin == ".json":
                a.write_text(de.read_text().replace(f"senal/{self.nombre}", ruta))
                de.unlink()
            else:
                de.replace(a)


def tono(c):
    """Lo bastante oscuro para que se lean encima las letras blancas."""
    luz = lambda c: sum(k * (v / 255) ** 2.2 for k, v in zip((0.2126, 0.7152, 0.0722), c))
    while 1.05 / (luz(c) + 0.05) < 3.4:
        c = tuple(round(v * 0.96) for v in c)
    return c


def rotulo(nombre, color):
    """El nombre del sitio y, debajo, qué hacer."""
    def f(im, d, w, h, u):
        d.rectangle([0, 0, w, h], fill=CREMA)
        d.rectangle([0, h - 3.4 * u, w, h], fill=tono(color))
        d.text((w / 2, (h - 3.4 * u) / 2 + 0.1 * u), nombre, fill=TINTA, font=ajustar(nombre, 4.6 * u, w - 2 * u), anchor="mm")
        d.text((w / 2, h - 1.72 * u), "Toca para viajar", fill=(255, 255, 255), font=ajustar("Toca para viajar", 2.5 * u, w - 2 * u), anchor="mm")
    return pintada(f, 12)


def poste(clave, nombre, barrio):
    """Como los indicadores de los cruces: pie de piedra, pilar cuadrado y el rótulo, que se lee por los dos lados."""
    s = Poste(clave)
    negro, oro = liso(NEGRO, 0.05, 1.5), liso(ORO, 0.04, 1.3)
    s.caja(-4, 0, -4, 4, 1.4, 4, liso(PIEDRA))
    s.caja(-2.6, 1.4, -2.6, 2.6, 3.8, 2.6, negro)
    s.caja(-1.4, 3.8, -1.4, 1.4, 22, 1.4, negro)
    cara = rotulo(nombre, BARRIOS[barrio])
    s.caja(-10.5, 11.6, -1.7, 10.5, 20.1, 1.7, negro, luz=11, north=cara, south=cara)
    s.caja(-11, 20.1, -2.2, 11, 20.8, 2.2, oro)
    s.caja(-11, 10.9, -2.2, 11, 11.6, 2.2, oro)
    s.caja(-2.4, 22, -2.4, 2.4, 22.9, 2.4, oro)
    for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        p, q = (sorted((1.6 * a, 2.4 * a)) if a else (-0.6, 0.6)), (sorted((1.6 * b, 2.4 * b)) if b else (-0.6, 0.6))
        s.caja(p[0], 22.9, q[0], p[1], 24.2, q[1], oro)
    return s


LADO = 5  # la mitad del bloque de cielo


def cielo():
    c = Cielo((0, 0, 0))
    for dentro, textura in ((0.9, "#n"), (0.5, "#e"), (0.1, "#g")):
        c.caja(LADO - dentro, -LADO + dentro, LADO - dentro, textura, True)
    return c


def marco():
    m, oro = Poste("marco"), liso(ORO, 0.04, 1.3)
    f, g = LADO + 0.15, 0.75
    for a in (-1, 1):
        for b in (-1, 1):
            p, q = sorted((a * f, a * (f - g))), sorted((b * f, b * (f - g)))
            m.caja(p[0], -f, q[0], p[1], f, q[1], oro)
            m.caja(-f + g, p[0], q[0], f - g, p[1], q[1], oro)
            m.caja(q[0], p[0], -f + g, q[1], p[1], f - g, oro)
    return m


def main():
    for carpeta in ("models/item", "items", "textures/item"):
        shutil.rmtree(RES / carpeta / "poste", ignore_errors=True)
    animada("poste/estrellas", estrellas(5, 70, 0, 1, 0), 2)
    animada("poste/estrellas_grandes", estrellas(11, 13, 6, 2, 6), 2)
    for b, c in BARRIOS.items():
        animada(f"poste/nebulosa_{b}", nebulosa(c), 4, True)
        cielo().escribir(f"poste/cielo_{b}", b)
    marco().escribir("poste/marco", (0, 0, 0))
    for p in datos()["postes"]:
        poste(p["id"], p["n"], p["barrio"]).escribir(f"poste/{p['id']}", (0, 12, 0))


if __name__ == "__main__":
    main()
