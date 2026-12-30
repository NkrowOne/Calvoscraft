#!/usr/bin/env python3
"""Los postes de viaje de la ciudad (ver Monolitos.java), con un cielo de estrellas que se mueve dentro.

  python3 generar_postes.py

El cielo son tres capas, una detrás de otra: la nebulosa, del color del barrio, y dos de estrellas que suben a distinta velocidad. Al andar alrededor, unas tapan a otras y parece hondo.
Medidas en 1/16 de bloque: x al este, y hacia arriba desde el suelo y z al sur.
"""
import colorsys
import json
import math

import numpy as np
from PIL import Image

from escultor import Escultura
from generar_senales import CREMA, NEGRO, ORO, PIEDRA, RES, TINTA, Senal, ajustar, guardar, liso, pintada
from plano_ciudad import BARRIOS

MARMOL, MARINO, FILO = (236, 232, 224), (30, 42, 82), (54, 74, 134)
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


def rotulo(nombre, x, z, fondo, tinta, color, marco=None):
    """El nombre y, debajo, las coordenadas."""
    donde = f"X {x}   Z {z}"

    def f(im, d, w, h, u):
        d.rectangle([0, 0, w, h], fill=fondo)
        d.rectangle([0, h - 3.5 * u, w, h], fill=color)
        d.text((w / 2, (h - 3.5 * u) / 2 + 0.1 * u), nombre, fill=tinta, font=ajustar(nombre, 4.6 * u, w - 2 * u), anchor="mm")
        d.text((w / 2, h - 1.75 * u), donde, fill=(255, 255, 255), font=ajustar(donde, 2.7 * u, w - 2 * u), anchor="mm")
        if marco:
            d.rectangle([0, 0, w - 1, h - 1], outline=marco, width=round(0.4 * u))
    return pintada(f, 12)


def obelisco(nombre, x, z, barrio):
    """Un pilar de cielo entre cuatro aristas doradas, sobre un pedestal con el nombre en las cuatro caras."""
    s, c = Poste("obelisco"), Cielo((0, 20, 0))
    marmol, marino, oro = liso(MARMOL, 0.04, 1.06), liso(MARINO, 0.05, 1.3), liso(ORO, 0.04, 1.3)
    s.caja(-10, 0, -10, 10, 1.6, 10, marmol)
    cara = rotulo(nombre, x, z, CREMA, TINTA, BARRIOS[barrio])
    s.caja(-8.5, 1.6, -8.5, 8.5, 9.6, 8.5, marino, luz=11, north=cara, south=cara, east=cara, west=cara)
    s.caja(-9, 9.6, -9, 9, 10.3, 9, oro)
    s.caja(-7, 10.3, -7, 7, 11.4, 7, marino)
    Y0, Y1, R = 11.4, 34, 5.2
    for a in (-1, 1):
        for b in (-1, 1):
            p, q = sorted(((R - 0.7) * a, (R + 0.9) * a)), sorted(((R - 0.7) * b, (R + 0.9) * b))
            s.caja(p[0], Y0, q[0], p[1], Y1, q[1], marino)
            p, q = sorted(((R - 1.2) * a, (R - 0.7) * a)), sorted(((R - 0.1) * b, (R + 0.5) * b))
            s.caja(p[0], Y0, q[0], p[1], Y1, q[1], oro)
            p, q = sorted(((R - 0.1) * a, (R + 0.5) * a)), sorted(((R - 1.2) * b, (R - 0.7) * b))
            s.caja(p[0], Y0, q[0], p[1], Y1, q[1], oro)
    s.caja(-6.6, Y1, -6.6, 6.6, Y1 + 0.8, 6.6, oro)
    for k, r in enumerate((5.6, 4.4, 3.2, 2.0, 0.9)):
        s.caja(-r, Y1 + 0.8 + k, -r, r, Y1 + 1.8 + k, r, marino if k < 3 else oro)
    c.caja(R - 1.3, Y0, Y1, "#n")
    c.caja(R - 0.7, Y0, Y1, "#e")
    c.caja(R - 0.05, Y0, Y1, "#g")
    return s, c, None


def farol(nombre, x, z, barrio):
    """Como los indicadores de los cruces y, sobre él, un bloque de cielo que da vueltas apoyado en una esquina."""
    s, c, m = Poste("farol"), Cielo((0, 0, 0)), Poste("farol_marco")
    negro, oro = liso(NEGRO, 0.05, 1.5), liso(ORO, 0.04, 1.3)
    s.caja(-4, 0, -4, 4, 1.4, 4, liso(PIEDRA))
    s.caja(-2.6, 1.4, -2.6, 2.6, 3.8, 2.6, negro)
    s.caja(-1.4, 3.8, -1.4, 1.4, 22, 1.4, negro)
    cara = rotulo(nombre, x, z, CREMA, TINTA, BARRIOS[barrio])
    s.caja(-10.5, 11.6, -1.7, 10.5, 20.1, 1.7, negro, luz=11, north=cara, south=cara)
    s.caja(-11, 20.1, -2.2, 11, 20.8, 2.2, oro)
    s.caja(-11, 10.9, -2.2, 11, 11.6, 2.2, oro)
    s.caja(-2.4, 22, -2.4, 2.4, 22.9, 2.4, oro)
    for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        p, q = (sorted((1.6 * a, 2.4 * a)) if a else (-0.6, 0.6)), (sorted((1.6 * b, 2.4 * b)) if b else (-0.6, 0.6))
        s.caja(p[0], 22.9, q[0], p[1], 24.2, q[1], oro)
    R, g = 5, 0.75
    c.caja(R - 0.9, -R + 0.9, R - 0.9, "#n", True)
    c.caja(R - 0.5, -R + 0.5, R - 0.5, "#e", True)
    c.caja(R - 0.1, -R + 0.1, R - 0.1, "#g", True)
    F = R + 0.15
    for a in (-1, 1):
        for b in (-1, 1):
            p, q = sorted((a * F, a * (F - g))), sorted((b * F, b * (F - g)))
            m.caja(p[0], -F, q[0], p[1], F, q[1], oro)
            m.caja(-F + g, p[0], q[0], F - g, p[1], q[1], oro)
            m.caja(q[0], p[0], -F + g, q[1], p[1], F - g, oro)
    return s, c, m


def espejo(nombre, x, z, barrio):
    """Un óvalo en pie, del tamaño de una persona: se mira y dentro está el cielo."""
    e = Escultura(((-12, 0, -7), (12, 42, 7)), 0.5)
    X, Y, Z = (e.p[..., k] for k in range(3))
    CY, RX, RY = 23.6, 9.2, 16.2
    q = np.sqrt((X / RX) ** 2 + ((Y - CY) / RY) ** 2)
    lejos = (q - 1) * np.where(q > 0.05, np.sqrt(X**2 + (Y - CY) ** 2) / np.maximum(q, 0.05), RX)
    aro = np.sqrt(np.maximum(np.abs(lejos) - 0.6, 0) ** 2 + np.maximum(np.abs(Z) - 1.7, 0) ** 2) - 0.8
    e.pon(aro.astype(np.float32), "piedra")
    e.tinta(np.maximum(aro - 0.3, np.maximum(lejos + 0.55, np.abs(Z) - 9)).astype(np.float32), "oro")
    e.tinta(np.maximum(aro - 0.3, np.maximum(-(lejos - 0.95), np.abs(Z) - 0.8)).astype(np.float32), "oro")
    e.pon(e.bloque((0, 0.9, 0), (9.4, 0.9, 5.4), 0.5), "marmol")
    e.pon(e.bloque((0, 4.6, 0), (6.6, 3.0, 2.4), 0.6), "piedra", 0.4)
    e.pon(e.bola((0, CY + RY + 1.1, 0), (1.5, 1.9, 1.5)), "oro", 0.4)
    for a in (-1, 1):
        e.pon(e.bola((a * (RX + 0.9), CY, 0), (1.2, 2.6, 1.7)), "oro", 0.3)
    from calvomatica import MARMOL as M, ORO as O
    e.tallar(dict(piedra=dict(c=(44, 56, 98), brillo=0.4, veta=True, fino=16), marmol=M, oro=O))
    from escultor import alrededor
    e.aligerar(alrededor((34, 90), (5, 25, 50, 80), 16))
    s, c = Poste("espejo"), Cielo((0, 21, 0))
    oro = liso(ORO, 0.04, 1.3)
    cara = rotulo(nombre, x, z, CREMA, TINTA, BARRIOS[barrio])
    s.caja(-9.6, 1.6, -3.4, 9.6, 9.8, 3.4, liso(MARINO, 0.05, 1.3))
    for a in (-1, 1):
        z0, z1 = sorted((a * 3.4, a * 4.4))
        s.caja(-10, 1.6, z0, 10, 10.1, z1, oro, luz=11, **{"south" if a > 0 else "north": cara})
    for d, t in ((0.3, "#n"), (0.9, "#e"), (1.6, "#g")):
        y = CY - RY + 0.2
        while y < CY + RY - 0.2:
            y1 = min(y + 1, CY + RY - 0.2)
            m = ((y + y1) / 2 - CY) / RY
            w = RX * math.sqrt(max(0, 1 - m * m))
            if w > 0.3:
                c.cara("south", (-w, y, d), (w, y1, d), t)
                c.cara("north", (-w, y, -d), (w, y1, -d), t)
            y = y1
    return s, c, e


def main():
    animada("poste/estrellas", estrellas(5, 70, 0, 1, 0), 2)
    animada("poste/estrellas_grandes", estrellas(11, 13, 6, 2, 6), 2)
    for b, c in BARRIOS.items():
        animada(f"poste/nebulosa_{b}", nebulosa(c), 4, True)
    for n, f in (("a", obelisco), ("b", farol), ("c", espejo)):
        s, c, m = f("Gran Cerezo", 18, -295, "norte")
        s.escribir(f"poste/{n}", (0, 20, 0))
        c.escribir(f"poste/{n}_cielo", "norte")
        if isinstance(m, Poste):
            m.escribir(f"poste/{n}_marco", (0, 0, 0))
        elif m is not None:
            print(m.escribir(f"poste/{n}_marco", (0, 21, 0)))


if __name__ == "__main__":
    main()
