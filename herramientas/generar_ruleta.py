#!/usr/bin/env python3
"""La ruleta que gira en la ventana del modpack (cliente/RuletaPropia.java), vista desde arriba: el vaso, el plato, el reflejo, la bola y la luz del número que sale. También, las fichas, los iconos de sus botones y su letra grande.

  python3 generar_ruleta.py           tarda un minuto
  python3 generar_ruleta.py --letra   solo las fichas, los iconos y la letra

El orden de los números y los rojos se leen de Tapete.java. Todo ocupa el mismo cuadro: así las piezas se dibujan una encima de otra sin más cuentas.
"""
import json
import math
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from generar_lista import ESCALAS
from generar_menu_ivy import RES
from generar_menu_mesas import FICHAS, leer

ORDEN, ROJOS = ([int(v) for v in leer("Tapete", q).split(",")] for q in ("ORDEN", "ROJOS"))
PASO = 2 * math.pi / len(ORDEN)
#: Lo que mide cada dibujo, en píxeles. Se pintan al doble y se reducen.
RUEDA, BOLA, FICHA, ICONO = 720, 64, 128, 48
#: Hasta dónde llegan, del centro al borde del cuadro: el aro, los números y los huecos de la bola. La bola va a las distancias que dice RuletaPropia.java.
ARO, NUMEROS, HUECOS, CONO = 0.985, 0.765, 0.562, 0.394
ORO = [(0, (92, 54, 16)), (0.25, (214, 150, 54)), (0.5, (255, 226, 140)), (0.72, (226, 164, 62)), (1, (110, 66, 20))]


def rampa(t, paradas):
    t = np.clip(t, 0, 1)
    xs = [p for p, _ in paradas]
    return np.stack([np.interp(t, xs, [c[k] for _, c in paradas]) for k in range(3)], -1)


class Plano:
    """Un cuadro de n píxeles con el centro en medio: a qué distancia y en qué ángulo está cada uno, empezando arriba y en el sentido de las agujas del reloj."""

    def __init__(self, n, im=None):
        y, x = np.mgrid[0:n, 0:n]
        self.x, self.y = ((q - (n - 1) / 2) / (n / 2) for q in (x, y))
        self.r, self.a = np.hypot(self.x, self.y), np.arctan2(self.x, -self.y) % (2 * math.pi)
        self.px = 2 / n
        self.im = np.zeros((n, n, 4)) if im is None else np.asarray(im).astype(float)
        self.luz = np.cos(self.a + math.radians(45))  # viene de arriba a la izquierda

    def poner(self, color, cuanto):
        cuanto = cuanto[..., None]
        antes = self.im[..., 3:] / 255
        queda = cuanto + antes * (1 - cuanto)
        self.im[..., :3] = np.where(queda > 0, (np.asarray(color, float) * cuanto + self.im[..., :3] * antes * (1 - cuanto)) / np.maximum(queda, 1e-6), 0)
        self.im[..., 3:] = queda * 255

    def borde(self, d):
        """De 0 a 1, con el filo suave: lo que está a esa distancia hacia dentro."""
        return np.clip(d / self.px + 0.5, 0, 1)

    def banda(self, r0, r1, color, alfa=1.0):
        self.poner(color, self.borde(self.r - r0) * self.borde(r1 - self.r) * alfa)

    def aro(self, r0, r1, giro=0.0):
        """Un anillo de metal: brilla por el lado de la luz."""
        self.banda(r0, r1, np.clip(rampa((self.r - r0) / (r1 - r0), ORO) * (1 + 0.3 * self.luz + 0.12 * np.cos(5 * self.a + giro))[..., None], 0, 255))

    def madera(self, clara, oscura):
        azar, f = np.random.default_rng(7), np.zeros_like(self.r)
        for _ in range(14):
            f += azar.normal() * np.sin(self.a * azar.integers(2, 9) + self.r * azar.uniform(40, 160) + azar.uniform(0, 6)) / 5
        t = (0.5 + 0.5 * np.tanh(f))[..., None]
        return np.asarray(clara) * (1 - t) + np.asarray(oscura) * t

    def bolita(self, cx, cy, r):
        lejos = np.hypot(self.x - cx, self.y - cy)
        self.poner((0, 0, 0), np.clip((r - np.hypot(self.x - cx - 0.01, self.y - cy - 0.014)) / 0.02 + 0.5, 0, 1) * 0.35)
        self.poner((96, 56, 16), self.borde(r + 0.005 - lejos))
        self.poner(rampa(np.hypot(self.x - cx + r * 0.35, self.y - cy + r * 0.4) / (r * 1.45), [(0, (255, 248, 206)), (0.3, (255, 222, 130)), (0.75, (222, 156, 54)), (1, (140, 88, 28))]), self.borde(r - lejos))

    def imagen(self):
        return Image.fromarray(np.clip(self.im, 0, 255).astype("uint8"), "RGBA")


def vaso(n):
    """Lo que no gira: la madera, el aro y los ocho rombos que desvían la bola."""
    p = Plano(n)
    p.banda(0, ARO, (30, 10, 12))
    p.aro(0.945, ARO - 0.004)
    p.banda(0.915, 0.948, p.madera((112, 48, 30), (84, 32, 24)) * (1 + 0.35 * p.luz[..., None]))
    p.aro(0.902, 0.917, 1)
    # La pista baja hacia dentro: más oscura cuanto más honda.
    t = np.clip((p.r - NUMEROS) / (0.905 - NUMEROS), 0, 1)
    p.banda(0.74, 0.905, p.madera((132, 62, 36), (104, 44, 28)) * ((0.52 + 0.62 * t) * (1 - 0.34 * p.luz))[..., None])
    p.banda(0.882, 0.905, (0, 0, 0), 0.28)
    p.banda(0.74, 0.785, (0, 0, 0), 0.38)
    for k in range(8):
        a = math.radians(22.5 + 45 * k)
        x, y = p.x - 0.843 * math.sin(a), p.y + 0.843 * math.cos(a)
        u, v = x * math.sin(a) - y * math.cos(a), x * math.cos(a) + y * math.sin(a)
        largo, ancho = (0.046, 0.018) if k % 2 else (0.019, 0.046)
        rombo = lambda corre, mas: np.clip((1 - np.abs(u + corre) / (largo + mas) - np.abs(v - corre) / (ancho + mas)) * min(largo, ancho) / p.px + 0.5, 0, 1)
        p.poner((0, 0, 0), rombo(0.008, 0.006) * 0.4)
        p.poner((104, 62, 20), rombo(0, 0.006))
        p.poner(np.where((v > u)[..., None], (255, 232, 160), (214, 150, 56)), rombo(0, 0))
    return p.imagen()


def plato(n):
    """Lo que gira: los números, los huecos, el cono y la torreta. El cero, arriba."""
    p = Plano(n)
    p.banda(0, NUMEROS + 0.008, (22, 8, 8))
    p.aro(NUMEROS - 0.012, NUMEROS + 0.006, 2)
    cual = np.floor((p.a + PASO / 2) / PASO).astype(int) % len(ORDEN)
    dentro = ((p.a + PASO / 2) % PASO) / PASO
    color = np.array([(20, 128, 70) if q == 0 else (196, 34, 46) if q in ROJOS else (32, 30, 38) for q in ORDEN], float)[cual]
    p.banda(0.572, NUMEROS - 0.012, color * (0.86 + 0.3 * np.clip((p.r - 0.572) / 0.18, 0, 1))[..., None])
    p.banda(0.405, HUECOS, color * (0.62 * (0.45 + 0.9 * np.clip((p.r - 0.41) / 0.15, 0, 1)))[..., None])
    p.banda(0.525, HUECOS, (0, 0, 0), 0.32)
    raya = np.minimum(dentro, 1 - dentro) * PASO * p.r
    for r0, r1, grueso in ((HUECOS, NUMEROS - 0.012, 0.0035), (0.405, HUECOS, 0.0055)):
        p.poner(rampa(0.35 + 0.3 * p.luz, ORO), p.borde(p.r - r0) * p.borde(r1 - p.r) * p.borde(grueso - raya))
    p.aro(0.559, 0.575)
    p.aro(0.392, 0.408, 1)
    # El cono, torneado en ocho gajos.
    gajos = np.cos(8 * p.a)
    p.banda(0, CONO, p.madera((146, 70, 40), (116, 50, 30)) * ((0.62 + 0.5 * (1 - p.r / 0.385)) * (1 + 0.1 * np.sign(gajos) * np.minimum(1, np.abs(gajos) * 4)))[..., None])
    p.banda(0.362, CONO, (0, 0, 0), 0.25)
    p.aro(0.205, 0.222, 2)
    im = p.imagen()
    letra = ImageFont.truetype(str(RES / "font/fredoka.ttf"), round(n * 0.0425))
    for k, numero in enumerate(ORDEN):
        t = Image.new("RGBA", (round(n * 0.09), round(n * 0.07)), (255, 255, 255, 0))
        ImageDraw.Draw(t).text((t.width / 2, t.height / 2), str(numero), font=letra, fill=(255, 250, 240, 255), anchor="mm")
        t = t.rotate(-math.degrees(k * PASO), expand=True, resample=Image.Resampling.BICUBIC)
        im.alpha_composite(t, (round(n / 2 + 0.332 * n * math.sin(k * PASO) - t.width / 2), round(n / 2 - 0.332 * n * math.cos(k * PASO) - t.height / 2)))
    # La torreta: cuatro brazos con su bolita.
    p = Plano(n, im)
    brazos = [math.pi / 4 + k * math.pi / 2 for k in range(4)]
    for a in brazos:
        u, v = p.x * math.sin(a) - p.y * math.cos(a), p.x * math.cos(a) + p.y * math.sin(a)
        grueso, largo = 0.022 - 0.01 * np.clip(u / 0.2, 0, 1), np.clip((0.2 - u) / p.px, 0, 1) * np.clip(u / p.px, 0, 1)
        p.poner((0, 0, 0), np.clip((grueso + 0.012 - np.abs(v - 0.006)) / 0.012, 0, 1) * largo * 0.3)
        p.poner((100, 58, 18), p.borde(grueso + 0.004 - np.abs(v)) * largo)
        p.poner(rampa(0.5 + 0.45 * v / grueso, ORO), p.borde(grueso - np.abs(v)) * largo)
    for a in brazos:
        p.bolita(0.205 * math.sin(a), -0.205 * math.cos(a), 0.032)
    p.bolita(0, 0, 0.088)
    p.bolita(0, 0, 0.05)
    return p.imagen()


def luz(n):
    """El reflejo de las lámparas: no gira."""
    p = Plano(n)
    p.poner((255, 240, 214), np.clip(1 - np.hypot(p.x + 0.42, p.y + 0.5) / 0.75, 0, 1) ** 2 * 0.2 * (p.r < 0.945))
    p.poner((0, 0, 0), np.clip(1 - np.hypot(p.x - 0.5, p.y - 0.55) / 0.9, 0, 1) ** 2 * 0.24 * (p.r < 0.945))
    return p.imagen()


def gana(n):
    """El marco encendido del número que sale, como si fuera el de arriba."""
    p = Plano(n)
    lado = np.minimum(p.a, 2 * math.pi - p.a)
    fuera = np.maximum(np.maximum((lado - PASO / 2) * p.r, 0.41 - p.r), p.r - 0.752)  # lo que se sale del sector, o lo que le falta para salirse
    p.poner((255, 196, 74), np.where(fuera > 0, np.clip(1 - fuera / 0.055, 0, 1) ** 2 * 0.85, 0) * (lado < 1))
    p.poner((255, 232, 150), np.clip((0.011 - np.abs(fuera)) / p.px + 0.5, 0, 1) * (lado < 1))
    return p.imagen()


def bola(n):
    p = Plano(n)
    p.poner(rampa(np.hypot(p.x + 0.3, p.y + 0.35) / 1.5, [(0, (255, 255, 255)), (0.45, (246, 242, 234)), (0.8, (196, 186, 178)), (1, (130, 118, 116))]), p.borde(0.9 - p.r))
    return p.imagen()


def ficha(cual):
    """Con su canto y el centro liso: el número lo escribe la ventana."""
    color, muesca = (np.asarray(c, float) for c in FICHAS[cual])

    def cara(p, baja, suya, de_muesca):
        """Un disco con ocho muescas en el borde, más arriba o más abajo."""
        x, y = p.x, p.y - baja
        a = np.arctan2(x, -y) % (math.pi / 4)
        en_muesca = (np.minimum(a, math.pi / 4 - a) < 0.16)[..., None]
        p.poner(np.clip(np.where(en_muesca, de_muesca, suya), 0, 255), p.borde(0.9 - np.hypot(x, y)))

    def dibujo(n):
        p = Plano(n)
        cara(p, 0.08, color * 0.45, muesca * 0.62)
        cara(p, -0.08, color * (1.25 - 0.25 * (p.y + 1))[..., None] + 14, muesca)
        r = np.hypot(p.x, p.y + 0.08)
        p.poner(color * 0.6, p.borde(0.68 - r))
        p.poner(muesca * (1.06 - 0.1 * (p.y + 0.75))[..., None], p.borde(0.62 - r))
        return p.imagen()
    return dibujo


def flecha(sentido):
    """Una vuelta casi entera que acaba en punta. @param sentido 1, el de las agujas del reloj; -1, al revés"""
    def dibujo(n):
        im = Image.new("L", (n, n))
        d, c, r, grueso = ImageDraw.Draw(im), n / 2, 0.33 * n, 0.12 * n
        desde, hasta = (40, 300) if sentido > 0 else (60, 320)
        d.arc((c - r - grueso / 2, c - r - grueso / 2, c + r + grueso / 2, c + r + grueso / 2), desde - 90, hasta - 90, fill=255, width=round(grueso))
        a = math.radians(300 * sentido)
        x, y = c + r * math.sin(a), c - r * math.cos(a)
        ux, uy = math.cos(a) * sentido, math.sin(a) * sentido
        punta = lambda u, v: (x + (ux * u - uy * v) * n, y + (uy * u + ux * v) * n)
        d.polygon([punta(0.29, 0), punta(-0.03, 0.24), punta(-0.03, -0.24)], fill=255)
        return blanco(im)
    return dibujo


def aspa(n):
    im = Image.new("L", (n, n))
    d = ImageDraw.Draw(im)
    for s in (-1, 1):
        d.line((n * (0.5 - 0.28 * s), n * 0.22, n * (0.5 + 0.28 * s), n * 0.78), fill=255, width=round(0.13 * n))
    return blanco(im)


def blanco(alfa):
    return Image.merge("RGBA", [Image.new("L", alfa.size, 255)] * 3 + [alfa])


def main():
    carpeta = RES / "textures/gui/ruleta"
    carpeta.mkdir(parents=True, exist_ok=True)
    dibujos = {**{f"ficha_{k}": (ficha(k), FICHA) for k in FICHAS}, "deshacer": (flecha(-1), ICONO), "repetir": (flecha(1), ICONO), "borrar": (aspa, ICONO), "bola": (bola, BOLA)}
    if "--letra" not in sys.argv:
        dibujos |= {"vaso": (vaso, RUEDA), "plato": (plato, RUEDA), "luz": (luz, RUEDA // 2), "gana": (gana, RUEDA)}
    for nombre, (pinta, n) in dibujos.items():
        pinta(2 * n).resize((n, n), Image.Resampling.LANCZOS).save(carpeta / f"{nombre}.png", optimize=True)
        (carpeta / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    for e in ESCALAS:
        (RES / f"font/lista/gruesa_38_{round(e * 2)}.json").write_text(json.dumps({"providers": [{"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": 38, "oversample": e, "shift": [0, 0]}, {"type": "reference", "id": "minecraft:default"}]}) + "\n")


if __name__ == "__main__":
    main()
