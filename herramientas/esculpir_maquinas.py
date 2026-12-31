#!/usr/bin/env python3
"""Las máquinas grandes del Casino: la Megaloot, La Veta y La Caída (ver MaquinaMegaloot.java, MaquinaVeta.java y MaquinaCaida.java).

  python3 herramientas/esculpir_maquinas.py [mega|veta|caida|sueltas…]   sin nada, todas

Las medidas van en puntos de la máquina, los mismos que usan esas clases: mira hacia z negativa y el suelo es y = 0. Un modelo no puede medir más de 48 de alto ni de ancho, así que
cada una se esculpe reducida a su CABE y el juego la agranda. Lo que se mueve va aparte: la tapa, el tesoro y los rodillos de la Megaloot, y la bola de La Caída. Las vetas son bloques de Minecraft.
Lo que paga cada casilla de La Caída y lo que cuesta cada máquina se leen de las clases del juego: si cambian, basta con repetir este guion y generar_bedrock.py.
"""
import math
import re
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

import escultor
import esculpir_tragaperras as estilos
from esculpir_suerte import APAGADA, CUARZO, ENCENDIDA, HONDO, ORO, RAIZ, con_bombillas, fuente, guardar, lamina, simbolo, texto, tono
from escultor import Escultura, giro

JUEGO, CIUDAD = (RAIZ / f"mod/src/main/java/gg/calvos/craft/{q}" for q in ("juego", "ciudad"))


def java(clase, nombre, carpeta=CIUDAD):
    """Los números de una constante de esa clase."""
    dato = re.search(rf"\b{nombre} = (?:\{{([^}}]+)\}}|([^;,]+))", (carpeta / f"{clase}.java").read_text())
    return [float(v.strip(" FD")) for v in (dato[1] or dato[2]).split(",")]


CABE = {q: java(f"Maquina{q.capitalize() if q != 'mega' else 'Megaloot'}", "CABE")[0] for q in ("mega", "veta", "caida")}
PRECIO = {q: int(java(c, "PRECIO", JUEGO)[0]) for q, c in (("mega", "Megaloot"), ("veta", "Veta"), ("caida", "Caida"))}
MONEDA = RAIZ / "herramientas/iconos/moneda.png"

NOGAL = estilos.bloque(estilos.tablas(5, (112, 62, 36)), brillo=0.25)
MONEDAS, VIEJAS = dict(c=(250, 194, 62), brillo=0.6, metal=0.6), dict(c=(222, 150, 40), brillo=0.6, metal=0.6)
GRANATE = dict(c=(128, 24, 38), brillo=0.5, fino=22)
DIAMANTE, ESMERALDA = dict(c=(84, 220, 236), brillo=0.9, fino=14), dict(c=(40, 206, 104), brillo=0.9, fino=14)
AMATISTA, RUBI = dict(c=(170, 92, 236), brillo=0.9, fino=14), dict(c=(232, 48, 62), brillo=0.9, fino=14)
#: Los niveles de la Megaloot: gris, verde, azul, morado y dorado.
RAREZAS = ((150, 160, 176), (66, 178, 84), (52, 124, 230), (156, 72, 220), (248, 178, 36))


class Pieza(Escultura):
    """Una escultura que se escribe en puntos de la máquina y se talla reducida para que quepa."""

    def __init__(self, cual, caja, dado=0.5):
        self.k = CABE[cual]
        k = self.k
        n = [2 * math.ceil((b - a) * k / dado / 2) for a, b in zip(*caja)]
        medio = [(a + b) * k / 2 for a, b in zip(*caja)]
        medio[1] = n[1] * dado / 2 if caja[0][1] == 0 else medio[1]
        super().__init__((tuple(m - q * dado / 2 for m, q in zip(medio, n)), tuple(m + q * dado / 2 for m, q in zip(medio, n))), dado)
        self.p = self.p / k

    def caja(self, x0, y0, z0, x1, y1, z1, canto=0.4):
        return self.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), canto)

    def desde(self, angulos, alturas=(10, 30, 80), radios=(38, 90, 200), centro=(0, 0, 0)):
        """Aparta lo que no se ve desde esos ángulos, en grados desde el frente."""
        c = np.array(centro) * self.k
        return self.aligerar([(r * math.sin(a) + c[0], h * self.k + c[1], c[2] - r * math.cos(a)) for r in radios for h in alturas for a in np.radians(angulos)])


FRENTE, VUELTA = (-85, -60, -30, 0, 30, 60, 85), range(0, 360, 30)


def marco(e, x0, y0, z0, x1, y1, z1, ancho=1.2, canto=0.4):
    """Un marco de cara a quien juega."""
    return np.maximum(e.caja(x0, y0, z0, x1, y1, z1, canto), -e.caja(x0 + ancho, y0 + ancho, z0 - 9, x1 - ancho, y1 - ancho, z1 + 9, 0.1))


def cartel(e, letra, z, x0, y0, x1, y1, cara="north"):
    k = e.k
    return lamina(z * k, x0 * k, y0 * k, x1 * k, y1 * k, letra, (0, 24, 0), cara=cara)


def moneda(alto):
    im = Image.open(MONEDA).convert("RGBA")
    return im.resize((round(im.width * alto / im.height), alto), Image.Resampling.LANCZOS)


def rotulo(t, w, h, alto, color=(255, 226, 128), borde=(92, 40, 6)):
    im = Image.new("RGBA", (w * 3, h * 3))
    texto(ImageDraw.Draw(im), (w * 1.5, h * 1.5), t, alto * 3, color, alto * 0.22, borde, ancho=w * 2.86)
    return im.resize((w, h), Image.Resampling.LANCZOS)


def placa(cual, w, h, fondo, letra=(255, 218, 104)):
    """Lo que cuesta y, al lado, el botón de los premios. Dónde está cada cosa lo sabe la clase de la máquina: ver TABLA."""
    im = Image.new("RGBA", (w * 2, h * 2), (*fondo, 255))
    d = ImageDraw.Draw(im)
    q = moneda(round(h * 1.5))
    f = str(PRECIO[cual])
    largo = d.textlength(f, font=fuente(h * 1.5)) + q.width + h * 0.25
    x = w * 0.5 - largo / 2
    im.alpha_composite(q, (round(x), round(h - q.height / 2)))
    texto(d, (x + q.width + h * 0.25, h * 1.02), f, h * 1.5, letra, ancla="lm")
    x0, y0, x1, y1 = w + h * 0.3, h * 0.28, w * 2 - h * 0.3, h * 1.72
    d.rounded_rectangle((x0, y0, x1, y1), h * 0.4, fill=letra)
    texto(d, ((x0 + x1) / 2, h), "Ver los premios", h * 0.92, tono(fondo, (0, 0, 0), 0.3), ancho=(x1 - x0) * 0.9)
    return im.resize((w, h), Image.Resampling.LANCZOS)


# --- La Megaloot -----------------------------------------------------------------------------------------------------


def mega():
    e = Pieza("mega", ((-26, 0, -18.6), (26, 53.8, 18.6)))
    b = e.caja
    x, y, z = (e.p[..., k] for k in range(3))
    # La peana, con un escalón.
    e.pon(e.bloque((0, 1.2, 0), (25, 1.2, 18), 1), "cuarzo")
    e.pon(e.bloque((0, 2.9, 0), (23.5, 0.6, 16.6), 0.4), "oro")
    e.pon(e.bloque((0, 4.4, 0), (22.4, 1.2, 15.6), 0.6), "cuarzo")
    # El cofre.
    e.pon(b(-18, 5, -11.5, 18, 24, 11.5, 0.8), "nogal")
    e.pon(b(-18.8, 5, -12.4, 18.8, 6.4, 12.4), "oro")
    e.pon(b(-18.8, 21.4, -12.4, 18.8, 24.4, 12.4), "oro")
    for s in (-1, 1):
        for q in (-11.6, 11.6):
            e.pon(b(s * 17.6 - 1.1, 5, q - 1.1, s * 17.6 + 1.1, 24, q + 1.1), "oro")
        e.pon(e.aro((s * 18.9, 15, 0), 3.2, 0.8, giro(z=90)), "oro")
    e.quita(b(-17, 22.4, -10.6, 17, 30, 10.6, 0))
    # La ventana de los cinco rodillos y su hueco.
    e.pon(marco(e, -14.8, 9.6, -13.4, 14.8, 20.6, -11), "oro")
    e.quita(b(-13.6, 10.8, -19, 13.6, 19.4, -9, 0.1))
    e.quita(b(-13.6, 7.6, -10.4, 13.6, 21.6, 2, 0))
    e.tinta(b(-14, 7, -11, 14, 22, 3, 0), "hondo")
    for k in range(4):
        u = (k - 1.5) * 5.36
        e.pon(b(u - 0.3, 10.6, -12.9, u + 0.3, 19.6, -11.9, 0.1), "oro")
    # La placa del precio.
    e.pon(marco(e, -14.8, 5.2, -13.2, 14.8, 9.6, -11.5, 0.6, 0.2), "oro")
    # Las columnas, con su guirnalda, y el rótulo.
    for s in (-1, 1):
        for h, m in ((6.4, 2.6), (38.4, 2.6)):
            e.pon(b(s * 22 - m, h - 0.9, -m, s * 22 + m, h + 0.9, m), "oro")
        e.pon(e.disco((s * 22, 22, 0), 1.9, 16, 0.2), "granate")
        for k in range(28):
            t = k * 0.62
            e.pon(e.bola((s * 22 + 1.9 * math.cos(t * s), 8 + k * 1.06, 1.9 * math.sin(t * s)), 0.72), "par" if k % 2 else "impar")
    e.pon(b(-25, 38.6, -2.6, 25, 49.4, 2.6, 1), "granate")
    e.pon(np.maximum(b(-25.8, 38, -3.2, 25.8, 50, 3.2, 0.8), -b(-24, 39.8, -9, 24, 48.2, 9, 0.4)), "oro")
    for n, u in enumerate(np.linspace(-24.8, 24.8, 21)):
        for h in (38.9, 49.1):
            for s in (-1, 1):
                e.pon(e.bola((u, h, s * 3.3), 0.72), "par" if n % 2 else "impar")
    pico = 51.6 + 2.2 * (1 - np.abs(((x / 3.4 + 0.5) % 1) - 0.5) * 2) - 0.12 * np.abs(x)
    e.pon(np.maximum.reduce([y - pico, 49.8 - y, np.abs(x) - 6.8, np.abs(z) - 1.5]) * 0.8, "oro")
    for u, m in ((-3.4, "diamante"), (0, "rubi"), (3.4, "diamante")):
        e.pon(e.bola((u, 51.2, -1.5), 0.9), m)
    pal = dict(cuarzo=CUARZO, oro=ORO, nogal=NOGAL, granate=GRANATE, hondo=HONDO, diamante=DIAMANTE, rubi=RUBI)
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    # Solo se ve por delante y por los lados: detrás está la otra.
    e.desde(range(-105, 106, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    l.append(cartel(e, "r", -3.05, -23.8, 40, 23.8, 48))
    l.append(cartel(e, "p", -12.6, -14.2, 5.8, 14.2, 9))
    guardar("casino/mega", l, {"t": ims, "r": rotulo("MEGALOOT", 714, 120, 112), "p": placa("mega", 512, 58, (92, 18, 30))})


def tapa():
    """La tapa del cofre, tallada cerrada y con la luz de cuando está abierta. Gira por detrás: su centro es la bisagra."""
    e = Pieza("mega", ((-19.6, -2.4, -25.2), (19.6, 11.6, 2.4)))
    x, dy, dz = e.p[..., 0], e.p[..., 1], e.p[..., 2] + 11.5
    r = np.hypot(np.maximum(dy, 0) * 1.15, dz)
    tapa_ = np.maximum(np.maximum(np.abs(x) - 18, r - 11.8), -dy)
    dentro = np.maximum(np.maximum(np.abs(x) - 16.4, r - 10), -dy - 1)
    e.pon(np.maximum(tapa_, -dentro), "nogal")
    for u in (-16.6, 0, 16.6):
        e.pon(np.maximum(np.maximum(np.abs(x - u) - 1.7, r - 12.6), np.maximum(-dy, -dentro)), "oro")
    e.pon(np.maximum(np.maximum(tapa_ - 0.9, -dentro), np.abs(dy - 1) - 1.1), "oro")
    # El cierre, que queda delante del cofre.
    e.pon(e.bloque((0, 0.6, -23.6), (2.4, 2.4, 0.9), 0.5), "oro")
    e.pon(e.bola((0, 0.4, -24.4), 0.9), "rubi")
    sol, abre = escultor.SOL, java("MaquinaMegaloot", "ABIERTA")[0]
    escultor.SOL = giro(x=abre).T @ sol
    e.tallar(dict(oro=ORO, nogal=NOGAL, rubi=RUBI))
    escultor.SOL = sol
    print("tapa", *e.escribir("casino/mega_tapa", (0, 0, 0)))


def botin():
    """El tesoro: se hunde para que cierre la tapa."""
    e = Pieza("mega", ((-17, 14, -11), (17, 37.6, 11)))
    a = np.random.default_rng(6)
    e.pon(e.bola((0, 20.5, -1), (16.4, 10.5, 9.6)), "moneda")
    for _ in range(230):
        u, v = a.uniform(-1, 1, 2)
        if u * u + v * v > 1:
            continue
        g = giro(a.uniform(-70, 40), a.uniform(0, 180), a.uniform(-35, 35))
        e.pon(e.disco((16 * u, 20.5 + 10.6 * math.sqrt(1 - u * u - v * v), -1 + 9.4 * v), 1.6, 0.42, 0.15, g), "moneda" if a.random() < 0.7 else "vieja")
    for c, r, m, g in (((-9, 30.4, -4), 4.6, "diamante", (10, 20, 18)), ((9.4, 29.6, -4.6), 4.2, "esmeralda", (0, 50, -20)), ((1, 32.4, 1), 4.6, "amatista", (0, 10, 6)),
                       ((-3.4, 29.8, -8), 2.8, "rubi", (20, 0, -14)), ((13.6, 27, -7), 2.4, "diamante", (0, 0, 30)), ((-14, 26.6, -7), 2.4, "esmeralda", (0, 30, -30))):
        q = np.abs(e._local(c, giro(*g)))
        e.pon(np.maximum(q[..., 0] * 0.8 + q[..., 1] * 0.62 + q[..., 2] * 0.8 - r * 0.8, q[..., 1] - r * 0.8), m)
    # Solo asoma por encima del borde del cofre.
    e.quita(e.p[..., 1] - 21.4)
    e.quita(np.maximum(np.minimum(16.9 - np.abs(e.p[..., 0]), 10.5 - np.abs(e.p[..., 2])), e.p[..., 1] - 24.4))
    e.tallar(dict(moneda=MONEDAS, vieja=VIEJAS, diamante=DIAMANTE, esmeralda=ESMERALDA, amatista=AMATISTA, rubi=RUBI))
    e.desde((-75, -45, -20, 0, 20, 45, 75), (24, 34, 60))
    print("botín", *e.escribir("casino/mega_botin"))


#: Los símbolos de cada rodillo, en sus ocho caras. Con «corona» sube el premio; el primero siempre para en una.
OTROS = ("diamante", "esmeralda", "manzana", "oro")


def rodillos():
    radio, ancho, caras = java("MaquinaMegaloot", "RADIO")[0] * CABE["mega"], 5.0 * CABE["mega"], 8
    alto = 2 * radio * math.tan(math.pi / caras)
    filas = re.search(r"CORONAS = \{(.+?)\};", (CIUDAD / "MaquinaMegaloot.java").read_text(), re.S)[1]
    coronas = [[int(v) for v in f.split(",")] for f in re.findall(r"\{([\d, ]+)\}", filas)]
    n = 72
    y = np.abs(np.linspace(-1, 1, n))[:, None, None]
    for k, (color, suyas) in enumerate(zip(RAREZAS, coronas)):
        im = Image.new("RGBA", (n * 4, n * 2))
        otro = k
        for i in range(caras):
            corona = i in suyas
            fondo = np.array(color) * (1.14 if corona else 0.52)
            celda = Image.fromarray(np.clip(fondo * (1.08 - 0.34 * y ** 2) * np.ones((n, n, 1)), 0, 255).astype(np.uint8)).convert("RGBA")
            d = ImageDraw.Draw(celda)
            if corona:  # un resplandor detrás
                luz = Image.new("RGBA", (n, n))
                ImageDraw.Draw(luz).ellipse((8, 8, n - 9, n - 9), fill=(255, 255, 255, 120))
                celda.alpha_composite(luz.filter(ImageFilter.GaussianBlur(9)))
            for h in (0, n - 1):
                d.line((0, h, n, h), fill=tuple(int(v * 0.4) for v in color))
            lado = 62 if corona else 46
            s = simbolo("corona" if corona else OTROS[otro % 4], lado)
            otro += not corona
            sombra = Image.new("RGBA", (n, n))
            sombra.paste((20, 12, 30, 255), ((n - lado) // 2 + 1, (n - lado) // 2 + 3), s.getchannel("A").point(lambda v: v * 0.5))
            celda.alpha_composite(sombra.filter(ImageFilter.GaussianBlur(1.6)))
            celda.alpha_composite(s, ((n - lado) // 2, (n - lado) // 2))
            im.paste(celda, (i % 4 * n, i // 4 * n))
        l = []
        for i in range(caras):
            u, v, m = i % 4 * 4, i // 4 * 8, 0.03
            l.append({"from": [round(8 - ancho / 2, 3), round(8 - alto / 2, 3), round(8 - radio, 3)], "to": [round(8 + ancho / 2, 3), round(8 + alto / 2, 3), round(8 - radio, 3)],
                      "rotation": {"origin": [8, 8, 8], "axis": "x", "angle": i * 45 if i <= 4 else i * 45 - 360}, "shade_direction_override": "up", "light_emission": 15,
                      "faces": {"north": {"uv": [round(q, 4) for q in (u + m, v + m * 2, u + 4 - m, v + 8 - m * 2)], "texture": "#t"}}})
        guardar(f"casino/rodillo_{k}", l, {"t": im})


def luces():
    """Los marcos que se encienden sobre los rodillos que han sacado corona: un modelo por cada número de coronas seguidas."""
    k, n = CABE["mega"], 48
    im = Image.new("RGBA", (n * 5, round(n * 1.6)))
    for i, c in enumerate(RAREZAS):
        q = Image.new("RGBA", (n * 4, im.height * 4))
        d = ImageDraw.Draw(q)
        for g, a in ((34, 90), (25, 170), (16, 255)):
            d.rectangle((0, 0, q.width - 1, q.height - 1), outline=(*tono(c, (255, 255, 255), 0.15 if a < 255 else 0.5), a), width=g)
        im.paste(q.resize((n, im.height), Image.Resampling.LANCZOS), (i * n, 0))
    for m in range(1, 6):
        l = [lamina(-12.95 * k, ((i - 2) * 5.36 - 2.5) * k, 10.8 * k, ((i - 2) * 5.36 + 2.5) * k, 19.4 * k, "t", (0, 24, 0), uv=((4 - i) * 3.2, 0, (5 - i) * 3.2, 16)) for i in reversed(range(5)) if 4 - i < m]
        guardar(f"casino/luces_{m}", l, {"t": im})


def rayos():
    """Los rayos de luz que salen por detrás del premio, del color de su nivel."""
    n = 192
    y, x = (np.mgrid[0:n, 0:n] + 0.5) / n * 2 - 1
    r, a = np.hypot(x, y), np.arctan2(y, x)
    onda = np.clip(0.5 + 0.9 * np.cos(a * 9) + 0.35 * np.cos(a * 5 + 1), 0, 1)
    alfa = np.clip(1 - r, 0, 1) ** 1.25 * (0.18 + 0.82 * onda) * np.clip(r * 5, 0, 1) + np.clip(1 - r * 2.6, 0, 1) ** 1.6 * 0.9
    for k, c in enumerate(RAREZAS):
        if k == 0:
            continue
        v = np.clip(1 - r * 1.5, 0, 1)[..., None]
        color = np.array(tono(c, (255, 255, 255), 0.25)) * (1 - v) + np.array((255, 252, 232)) * v
        im = Image.fromarray(np.concatenate((color, np.clip(alfa, 0, 1)[..., None] * 235), -1).astype(np.uint8), "RGBA")
        e = {"from": [-14, -14, 8], "to": [30, 30, 8], "shade_direction_override": "up", "light_emission": 15, "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#t"}}}
        guardar(f"casino/rayos_{k}", [e], {"t": im})


# --- La Veta -----------------------------------------------------------------------------------------------------------


def veta():
    """Una pared de mina: cinco por cinco bloques que se rompen y caen. Los bloques los pone el juego."""
    e = Pieza("veta", ((-24, 0, -18.4), (24, 60.4, 14)))
    b = e.caja
    x0, y0, lado = (java("MaquinaVeta", n)[0] for n in ("IZQUIERDA", "ABAJO", "LADO"))
    x1, y1 = x0 + 5 * lado, y0 + 5 * lado
    e.pon(b(-19, 0, -14, 19, 4, 13), "pizarra")
    e.pon(b(-18, 3, -12, 18, 48, 12), "pizarra")
    e.quita(b(x0, y0, -20, x1, y1, -5.5, 0))
    e.tinta(b(x0 - 1, y0 - 1, -11.4, x1 + 1, y1 + 1, -4.5, 0), "hondo")
    for s in (-1, 1):
        e.pon(b(s * 16.4 - 2.2, 3, -14.6, s * 16.4 + 2.2, 46, -10), "tronco")
        # Los faroles.
        e.pon(b(s * 16.4 - 0.4, 34, -17, s * 16.4 + 0.4, 40, -16.2), "hierro")
        e.pon(b(s * 16.4 - 1.7, 28.6, -18, s * 16.4 + 1.7, 34, -14.6), "par" if s > 0 else "impar")
        for h in (28.4, 34.2):
            e.pon(b(s * 16.4 - 2.1, h - 0.5, -18, s * 16.4 + 2.1, h + 0.5, -14.2), "hierro")
        e.pon(b(s * 18 - 0.9, 43.6, -16, s * 18 + 0.9, 54, -8.6), "hierro")
    e.pon(b(-21, 44, -15.6, 21, 53.4, -9), "tablon")
    # La repisa, con el botón, y la placa de debajo.
    g = giro(x=-20)
    e.pon(e.bloque((0, 13.4, -13.4), (15.4, 1.1, 2), 0.3, g), "tablon")
    e.pon(e.disco((0, 14.4, -13.8), 2.2, 0.6, 0.3, g), "oro")
    e.pon(e.bola((0, 14.8, -13.9), (1.7, 1.2, 1.7), g), "boton")
    e.pon(marco(e, -14.2, 4.4, -13.8, 14.2, 10.6, -11.8, 0.7, 0.2), "tronco")
    # Un pico y otro cruzados, encima.
    for s in (-1, 1):
        e.pon(e.hueso((s * -7, 53, -10), (s * 8, 59, -10), 0.8), "tronco")
        e.pon(e.tubo([(s * 3.4, 59.4, -10), (s * 8.4, 58.8, -10), (s * 11.6, 55, -10)], [0.7, 1.3, 0.6]), "diamante")
    a = np.random.default_rng(4)
    for c, m in (((-19, 8, -8), "diamante"), ((19, 22, -4), "oro"), ((-18, 38, 2), "esmeralda"), ((18.6, 9, 2), "diamante")):
        for _ in range(6):
            v = np.array((np.sign(c[0]), 0.3, -0.3)) + a.uniform(-0.7, 0.7, 3)
            v *= a.uniform(2, 4) / np.linalg.norm(v)
            e.pon(e.hueso(c, np.array(c) + v, 1, 0.25), m)
    q = estilos
    pal = dict(pizarra=q.bloque(q.ladrillo(3, (78, 80, 90), (48, 50, 58))), tronco=q.bloque(q.tablas(7, (104, 72, 42), True)), tablon=q.bloque(q.tablas(5, (140, 96, 54))), hierro=dict(c=(110, 114, 126), brillo=0.6, metal=0.8),
               oro=ORO, boton=dict(c=(255, 92, 70), luz=True), hondo=HONDO, diamante=DIAMANTE, esmeralda=ESMERALDA)
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    l.append(cartel(e, "r", -16.1, -17, 44.6, 17, 52.8))
    l.append(cartel(e, "p", -12.6, -13.5, 5, 13.5, 10))
    guardar("casino/veta", l, {"t": ims, "r": rotulo("LA VETA", 544, 131, 112, (255, 238, 190), (60, 32, 12)), "p": placa("veta", 512, 95, (34, 32, 42))})


# --- La Caída ----------------------------------------------------------------------------------------------------------

#: De los extremos al centro.
CASILLAS = ((236, 176, 44), (214, 92, 38), (176, 44, 52), (120, 60, 150), (60, 96, 180), (70, 78, 104), (56, 62, 84))


def veces(v):
    return f"x{v:g}".replace(".", ",")


def barra(k, x0, y0, z0, x1, y1, z1):
    """Una pieza pequeña, sin tallar: así salen todas iguales. Su dibujo tiene arriba el frente y abajo los lados."""
    p = lambda v, i: round(v * k - (0, 24, 0)[i] + 8, 3)
    lado = {c: {"uv": [2, 10, 14, 14], "texture": "#c"} for c in ("up", "down", "east", "west")}
    return {"from": [p(x0, 0), p(y0, 1), p(z0, 2)], "to": [p(x1, 0), p(y1, 1), p(z1, 2)], "light_emission": 6, "faces": {"north": {"uv": [2, 2, 14, 6], "texture": "#c"}, **lado}}


def caida():
    e = Pieza("caida", ((-22.6, 0, -8), (22.6, 59.4, 8)))
    b = e.caja
    filas, paso, primera, baja, suelo = (java("MaquinaCaida", n)[0] for n in ("FILAS", "PASO_X", "PRIMERA", "BAJA", "SUELO"))
    filas = int(filas)
    e.pon(b(-22, 0, -7, 22, 6.2, 7, 0.8), "cuarzo")
    e.pon(b(-21, 6, -6, 21, 7.2, 6, 0.3), "oro")
    e.pon(b(-20, 6.6, -1, 20, 49, 4), "azul")
    e.pon(np.maximum(b(-21.4, 6.6, -4, 21.4, 50.4, 4, 0.8), -b(-19, 8.6, -9, 19, 48.4, 9, 0.2)), "oro")
    e.pon(marco(e, -15, 0.8, -7.8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    for s in (-1, 1):
        e.pon(e.hueso((s * 8, primera + 4.6, -2.4), (s * 2, primera + 1.6, -2.4), 0.8), "oro")
    e.pon(b(-17, 49.6, -3.4, 17, 58.4, 3.4, 1), "granate")
    e.pon(np.maximum(b(-17.8, 49.4, -4, 17.8, 59, 4, 0.8), -b(-16.2, 51, -9, 16.2, 57.6, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-17, 17, 15)):
        for h in (50.2, 58.3):
            e.pon(e.bola((u, h, -4.1), 0.66), "par" if n % 2 else "impar")
    for n, h in enumerate(np.linspace(10, 47, 14)):
        for s in (-1, 1):
            e.pon(e.bola((s * 20.2, h, -4.1), 0.66), "par" if n % 2 else "impar")
    pal = dict(cuarzo=CUARZO, oro=ORO, azul=dict(c=(24, 40, 92), brillo=0.2), granate=GRANATE)
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    paga = java("Caida", "PAGA", JUEGO)
    assert len(paga) == filas + 1 and abs(paso * (filas + 1) - 38) < 0.01 and primera - (filas - 1) * baja > suelo
    # Los clavos y lo que separa las casillas.
    l += [barra(e.k, u - 0.5, h - 0.5, -2.9, u + 0.5, h + 0.5, -1) for f in range(filas) for u, h in (((k - f / 2) * paso, primera - f * baja) for k in range(f + 1))]
    l += [barra(e.k, u - 0.25, 13.4, -3.7, u + 0.25, 16.4, -1) for u in (k * paso - 19 for k in range(1, filas + 1))]
    metal = Image.new("RGBA", (16, 16), (255, 236, 170))
    metal.paste((206, 142, 48), (0, 8, 16, 16))
    w = 72
    im = Image.new("RGBA", (w * len(paga), 118))
    d = ImageDraw.Draw(im)
    for k, v in enumerate(paga):  # la primera, a la izquierda de quien juega
        c = CASILLAS[min(k, filas - k)]
        d.rectangle((k * w, 0, k * w + w - 1, im.height - 1), fill=c)
        d.rectangle((k * w, 0, k * w + w - 1, 5), fill=tono(c, (255, 255, 255), 0.35))
        texto(d, (k * w + w / 2, 62), veces(v), 50, (255, 255, 255), 4, tuple(q // 3 for q in c), ancho=w - 4)
    l.append(cartel(e, "k", -4.05, -19, 8.4, 19, 13.4))
    l.append(cartel(e, "r", -3.9, -16, 51.2, 16, 57.4))
    l.append(cartel(e, "p", -7.3, -14.4, 1.4, 14.4, 5))
    guardar("casino/caida", l, {"t": ims, "c": metal, "k": im, "r": rotulo("LA CAÍDA", 544, 105, 98), "p": placa("caida", 480, 60, (92, 18, 30))})


def sueltas():
    """La bola y el brillo de la casilla donde cae."""
    b = Escultura(((-4, -4, -4), (4, 4, 4)), 1)
    b.pon(b.bola((0, 0, 0), 3.7), "roja")
    b.tallar(dict(roja=dict(c=(236, 44, 58), brillo=0.9, metal=0.3, fino=10)))
    print("bola", *b.escribir("casino/bola", (0, 0, 0)))
    w, h = 42, 76
    y, x = np.mgrid[0:h, 0:w]
    borde = np.minimum.reduce([x, w - 1 - x, y, h - 1 - y])
    im = np.zeros((h, w, 4), np.uint8)
    im[..., :3] = (255, 246, 196)
    im[..., 3] = np.where(borde < 4, 255, np.clip(150 - borde * 14, 26, 255))
    k, paso = CABE["caida"], java("MaquinaCaida", "PASO_X")[0]
    guardar("casino/casilla", [lamina(0, -paso / 2 * k, 0, paso / 2 * k, 5 * k, "t", (0, 0, 0))], {"t": Image.fromarray(im, "RGBA")})


TODAS = {"mega": (mega, tapa, botin, rodillos, luces, rayos), "veta": (veta,), "caida": (caida, sueltas)}

if __name__ == "__main__":
    with ProcessPoolExecutor(4) as turno:
        for q in [turno.submit(f) for n in sys.argv[1:] or TODAS for f in TODAS[n]]:
            q.result()
