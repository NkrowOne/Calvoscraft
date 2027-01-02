#!/usr/bin/env python3
"""Los adornos del Casino: las pantallas de los ganadores, los rótulos, los dados de la entrada y los cordones (ver AdornosCasino.java). Dónde van, en ciudad/casino.py.

  python3 esculpir_casino.py [carpeta para las fotos de prueba]

Miran hacia z negativa, como las de esculpir_suerte.py, de donde salen los materiales. 16 puntos por la escala son un bloque.
Son piezas quietas: se dibujan una vez y se guardan en la gráfica. Aun así, pocas caras: menos de 700 cada una.
"""
import math
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageDraw

import escultor
from escultor import Escultura, giro
from esculpir_suerte import APAGADA, ENCENDIDA, ORO, con_bombillas, fuente, guardar, lamina, texto
from generar_rotulos import arista, contornos, simplifica

EJE = (0, 24, 0)
GRANATE = dict(c=(126, 24, 34), brillo=0.35, fino=20)
HUESO = dict(c=(244, 238, 226), brillo=0.35)
NOGAL = dict(c=(74, 44, 28), brillo=0.2, veta=True)
NOCHE = (30, 12, 18)
CLARO, MEDIO, BORDE = (255, 240, 176), (240, 178, 62), (74, 32, 8)


def vista(e, lejos=(30, 90, 200), alto=(10, 30, 80), angulos=(-85, -60, -30, 0, 30, 60, 85)):
    """Quita lo que no se ve de frente ni de lado."""
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in lejos for h in alto for a in np.radians(angulos)])


def dorado(t, w, h, alto, filo, px=3, claro=CLARO, medio=MEDIO, borde=BORDE):
    """Letras en degradado dorado con su contorno. Devuelve el dibujo a la medida pedida."""
    m = Image.new("L", (w * px, h * px))
    y = np.linspace(0, 1, h * px)[:, None, None]
    grad = (np.array(claro) * (1 - y) + np.array(medio) * y) * np.ones((1, w * px, 1))
    a = alto
    d = ImageDraw.Draw(m)
    while d.textlength(t, font=fuente(a * px)) + 2 * filo * px > w * px * 0.97:
        a *= 0.96
    d.text((w * px / 2, h * px / 2), t, fill=255, font=fuente(a * px), anchor="mm")
    capa = Image.fromarray(grad.astype(np.uint8)).convert("RGBA")
    capa.putalpha(m)
    im = Image.new("RGBA", m.size)
    texto(ImageDraw.Draw(im), (w * px / 2, h * px / 2), t, a * px, borde, filo * px, borde)
    im.alpha_composite(capa)
    return im.resize((w, h), Image.Resampling.LANCZOS)


def recorte(im):
    a = im.getchannel("A").point(lambda v: 255 if v > 110 else 0)
    im.putalpha(a)
    return im


def rotulo(ruta, t, w, h, alto, filo, grueso=2.4, canto=(172, 106, 34), fotos=None):
    """Letras sueltas y macizas: el dibujo delante y un canto liso que sigue su silueta, como los rótulos de los comercios. Van contra un muro: sin espalda. No darles grosor repitiendo el dibujo: de lado se ven los huecos. w y h, en píxeles; siempre mide 48 puntos de ancho."""
    im = recorte(dorado(t, w, h, alto, filo))
    x, y, paso = 24, 24 * h / w, 48 / w
    l = [lamina(-grueso, -x, 24 - y, x, 24 + y, "t", EJE)]
    # Mira hacia z negativa: la x del dibujo va al revés que la del modelo, así que cada vuelta se recorre también al revés.
    u = lambda q: (8 + x - q[0] * paso, 8 + y - q[1] * paso)
    for v in contornos(im):
        if abs(sum(p[0] * q[1] - q[0] * p[1] for p, q in zip(v, v[1:] + v[:1]))) / 2 < 12:
            continue  # motas de la letra: el canto ni se vería
        v = [u(q) for q in simplifica(v, 1)[::-1]]
        for p, q in zip(v, v[1:] + v[:1]):
            e, cara = arista(*p, *q, 8 - grueso, 8, 0.03)
            l.append({**e, "faces": {cara: {"uv": [0, 0, 16, 16], "texture": "#c"}}})
    guardar(ruta, l, {"t": im, "c": Image.new("RGBA", (4, 4), (*canto, 255))})
    if fotos:
        im.save(f"{fotos}/{ruta.split('/')[1]}.png")


def placa(ruta, t, w, h, alto, filo, fotos=None, H=None):
    """Rótulo de sala: letras doradas sobre una tabla granate con marco. H: lo que mide de alto la tabla, si no es lo de las letras."""
    H = H or 48 * h / w
    e = Escultura(((-24, 0, -4), (24, math.ceil(H) + 2, 3)), 0.5)
    c = lambda m, z, k: e.bloque((0, H / 2, z), (24 - m, H / 2 - m, k), 1.2)
    e.pon(c(0, 0.5, 1.5), "oro")
    e.quita(e.bloque((0, H / 2, -1.6), (22, H / 2 - 2, 1), 0.4))
    e.pon(c(1.8, 0.6, 1.4), "granate")
    e.tallar(dict(oro=ORO, granate=GRANATE))
    vista(e)
    l, im = e.elementos((0, H / 2, 0), justo=True)
    l.append(lamina(-1.3, -21.6, 2, 21.6, H - 2, "r", (0, H / 2, 0)))
    guardar(ruta, l, {"t": im, "r": dorado(t, w, h, alto, filo)})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/{ruta.split('/')[1]}.png")


#: Medidas de la pantalla, en puntos: el marco, la cabecera y las filas. Las usa también PantallaCasino.java.
ANCHO, ALTO, FILAS, ARRIBA, FILA = 30, 48, 5, 36.2, 6.6


def pantalla(cual, titulo, fotos=None):
    """Marco de nogal y oro con bombillas y una cabecera granate. Los nombres y los premios los escribe el juego."""
    e = Escultura(((-16, 0, -5), (16, 49, 3)), 0.5)
    b = lambda x0, y0, z0, x1, y1, z1, k=0.4: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), k)
    m = ANCHO / 2
    e.pon(b(-m, 0, -1.6, m, ALTO, 2.6, 0.8), "nogal")
    e.pon(np.maximum(b(-m, 0, -2.6, m, ALTO, 0, 0.8), -b(-m + 2, 2, -9, m - 2, ALTO - 2, 9, 0.4)), "oro")
    e.pon(b(-m + 1.6, 38.6, -2.4, m - 1.6, ALTO - 1.6, 0), "granate")
    e.pon(b(-m + 1.6, 37.4, -2.9, m - 1.6, 38.8, 0, 0.2), "oro")
    e.quita(b(-m + 2, 2, -9, m - 2, 37.4, -1.1, 0.1))
    n = 0
    for x in np.linspace(-m + 1, m - 1, 9):
        for y in (1, ALTO - 1):
            e.pon(e.bola((x, y, -2.7), 0.8), "par" if n % 2 else "impar")
        n += 1
    for y in np.linspace(1, ALTO - 1, 15)[1:-1]:
        for x in (-m + 1, m - 1):
            e.pon(e.bola((x, y, -2.7), 0.8), "par" if n % 2 else "impar")
        n += 1
    paleta = dict(oro=ORO, nogal=NOGAL, granate=GRANATE)
    e.tallar({**paleta, "par": ENCENDIDA, "impar": APAGADA})
    vista(e)
    l, ims = con_bombillas(e, paleta, EJE)
    # El fondo: casi negro, con una raya fina entre fila y fila.
    w, h = 106, 144
    f = Image.new("RGB", (w, h), NOCHE)
    d = ImageDraw.Draw(f)
    for i in range(FILAS):
        y0 = (37.4 - ARRIBA + i * FILA) / 35.4 * h
        if i % 2 == 0:
            d.rectangle((0, y0, w, y0 + FILA / 35.4 * h), (42, 17, 24))
        if i:
            d.rectangle((6, y0, w - 7, y0), (116, 74, 34))
    l.append(lamina(-1.15, -m + 2, 2, m - 2, 37.4, "f", EJE))
    l.append(lamina(-2.75, -m + 2.2, 39, m - 2.2, ALTO - 2.2, "r", EJE))
    guardar(f"casino/pantalla_{cual}", l, {"t": ims, "f": f, "r": dorado(titulo, 192, 48, 27, 2.6)})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/pantalla.png")


#: Lo que se ve de una ficha: su radio, su alto, sus lados, y los puntos del dibujo de cada lado y de la cara de arriba.
FICHA, ALTO_FICHA, LADOS, LADO_PX, CARA_PX = 4.2, 1.8, 18, (8, 10), 56


def _claridad(normal):
    """La luz pintada de una cara plana, como la de Escultura.tallar."""
    return (0.72 + 0.42 * float(np.dot(normal, escultor.SOL))) * 1.42


def dibujo_de_fichas(colores):
    """Arriba, las caras; debajo, los lados de la ficha puestos en fila, cada uno con su luz. De cada color, tres: con las marcas blancas en un sitio o en otro."""
    (w, h), n = LADO_PX, CARA_PX
    im = Image.new("RGBA", (6 * n, n + 6 * h))
    for c, color in enumerate(colores):
        for fase in range(3):
            cual, k = 3 * c + fase, 4
            cara = Image.new("RGBA", (n * k, n * k))
            d = ImageDraw.Draw(cara)
            luz = _claridad((0, 1, 0))
            pinta = lambda q, f=1.0: tuple(min(255, round(v * luz * f)) for v in q)
            aro = lambda r, q: d.ellipse(((0.5 - r) * n * k, (0.5 - r) * n * k, (0.5 + r) * n * k, (0.5 + r) * n * k), fill=q)
            grados = lambda lado: 360 / LADOS * lado - 90  # el lado 0 mira hacia quien la ve: abajo en la cara
            esquinas = [(n * k * (0.5 + 0.5 * math.cos(math.radians(grados(q - 0.5)))), n * k * (0.5 + 0.5 * math.sin(math.radians(grados(q - 0.5))))) for q in range(LADOS)]
            d.polygon(esquinas, fill=pinta(color))
            marcas = Image.new("L", cara.size)
            for q in range(LADOS):
                if (q + fase) % 3 == 0:
                    ImageDraw.Draw(marcas).polygon([(n * k / 2,) * 2, esquinas[q], esquinas[(q + 1) % LADOS]], fill=255)
            cara.paste(pinta(HUESO["c"]), (0, 0), Image.composite(marcas, Image.new("L", cara.size), cara.getchannel("A")))
            aro(0.385, pinta(color, 0.72))
            aro(0.365, pinta(color, 1.12))
            aro(0.235, pinta(HUESO["c"]))
            aro(0.205, pinta(color, 0.9))
            im.paste(cara.resize((n, n), Image.Resampling.LANCZOS), (cual * n, 0))
            d = ImageDraw.Draw(im)
            for q in range(LADOS):
                a = 2 * math.pi * q / LADOS
                luz = _claridad((math.sin(a), 0, -math.cos(a)))
                base = HUESO["c"] if (q + fase) % 3 == 0 else color
                x, y = q * w, n + cual * h
                for r in range(h):
                    d.line((x, y + r, x + w - 1, y + r), fill=(*pinta(base, 1.14 if r == 0 else 0.62 if r == h - 1 else 0.82 if r == h - 2 else 1), 255))
    a = im.getchannel("A").point(lambda v: 255 if v > 120 else 0)
    im.putalpha(a)
    return im


def ficha(x, y, z, cual, im):
    """Una ficha con su base en `y`: la cara de arriba y los lados que se ven desde la calle, no los que dan al muro."""
    (w, h), n, r = LADO_PX, CARA_PX, FICHA
    m = lambda px, py, pz: [round(v + 8 - e, 3) for v, e in zip((px, py, pz), EJE)]
    uv = lambda a, b, c, d: [round(v * 16 / t, 4) for v, t in zip((a, b, c, d), im.size * 2)]
    alto, lado = ALTO_FICHA, 2 * r * math.tan(math.pi / LADOS)
    fuera = r / math.cos(math.pi / LADOS)
    l = [{"from": m(x - fuera, y + alto, z - fuera), "to": m(x + fuera, y + alto, z + fuera), "shade_direction_override": "up", "faces": {"up": {"uv": uv((cual + 1) * n, n, cual * n, 0), "texture": "#f"}}}]
    for q in range(LADOS):
        a = 360 / LADOS * q
        if math.cos(math.radians(a)) < -0.55:
            continue
        vueltas = round(a / 90) % 4
        resto = (a - 90 * vueltas + 180) % 360 - 180
        cara = ("north", "east", "south", "west")[vueltas]
        de, hasta = {"north": ((-lado / 2, -r), (lado / 2, -r)), "east": ((r, -lado / 2), (r, lado / 2)), "south": ((-lado / 2, r), (lado / 2, r)), "west": ((-r, -lado / 2), (-r, lado / 2))}[cara]
        l.append({
            "from": m(x + de[0], y, z + de[1]), "to": m(x + hasta[0], y + alto, z + hasta[1]), "rotation": {"axis": "y", "angle": round(-resto, 2), "origin": m(x, y, z)},
            "shade_direction_override": "up", "faces": {cara: {"uv": uv(q * w, n + cual * h, (q + 1) * w, n + (cual + 1) * h), "texture": "#f"}},
        })
    return l


def dado(c, lado, gira, caras):
    """Un dado con las caras lisas. Se talla derecho y se gira después, ya hecho: tallado en diagonal, cada cara sale en escalones, a rayas y con los puntos deformados."""
    PUNTOS = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, 1), (-1, 1), (1, -1)], 5: [(-1, -1), (1, 1), (-1, 1), (1, -1), (0, 0)], 6: [(-1, -1), (-1, 0), (-1, 1), (1, -1), (1, 0), (1, 1)]}
    c = np.array(c, float)
    e = Escultura((c - lado - 2, c + lado + 2), 0.5)
    e.pon(np.maximum(e.bloque(c, (lado,) * 3, 2.4), e.bola(c, lado * 1.5)), "hueso")
    # Los puntos de las tres caras que se ven: delante, un lado y arriba.
    for (normal, u, v), k in zip((((0, 0, -1), (1, 0, 0), (0, 1, 0)), ((1 if c[0] < 0 else -1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, 1))), caras):
        for a, b in PUNTOS[k]:
            p = np.array(normal) * lado + (np.array(u) * a + np.array(v) * b) * lado * 0.5
            q = (e.p - (c + p).astype(np.float32)) * (1 - np.abs(np.array(normal, np.float32)))  # un círculo en esa cara
            hondo = np.abs((e.p - (c + p).astype(np.float32)) @ np.array(normal, np.float32))
            e.tinta(np.maximum(np.linalg.norm(q, axis=-1) - (2.4 if k == 1 else 1.9) * lado / 9, hondo - 1.5), "rojo" if k == 1 else "punto")
    sol = escultor.SOL
    escultor.SOL = giro(y=gira).T @ sol  # la luz, como le llega ya girado
    e.tallar(dict(hueso=HUESO, punto=dict(c=(40, 30, 34), brillo=0.3), rojo=dict(c=(190, 34, 40), brillo=0.5)))
    escultor.SOL = sol
    e.aligerar([c + giro(y=gira).T @ np.array((r * math.sin(a), h, -r * math.cos(a))) for r in (50, 90, 200) for h in (12, 30, 80) for a in np.radians(range(-105, 106, 30))])
    l, im = e.elementos(EJE, justo=True)
    centro = [round(v + 8 - q, 3) for v, q in zip(c, EJE)]
    return [{**q, "rotation": {"axis": "y", "angle": gira, "origin": centro}} for q in l], im


def dados(fotos=None):
    """Dos dados grandes y unas fichas a sus pies."""
    l, dibujos = [], {}
    for clave, c, lado, gira, caras in (("t", (-10.6, 10, 2), 10, 24, (5, 3, 6)), ("u", (11.6, 7.5, -3), 7.5, -31, (6, 2, 4))):
        suyos, dibujos[clave] = dado(c, lado, gira, caras)
        for e in suyos:
            for q in e["faces"].values():
                q["texture"] = f"#{clave}"
        l += suyos
    dibujos["f"] = dibujo_de_fichas(((150, 30, 40), (40, 60, 120)))
    for x, z, n, color in ((3, -10.5, 5, 0), (-5.5, -14, 2, 1), (18.9, 7, 4, 0), (15.5, -14, 3, 1)):
        for i in range(n):
            l += ficha(x + 0.5 * math.sin(i * 2.1), ALTO_FICHA * i, z, 3 * color + i % 3, dibujos["f"])
    guardar("casino/dados", l, dibujos)


def vagoneta(fotos=None):
    """Una vagoneta de mina hecha maceta, entre las dos La Veta: una azalea en flor, helechos y mineral a la vista."""
    e = Escultura(((-13, 0, -11), (13, 38, 11)), 0.5)
    b, y = lambda x0, y0, z0, x1, y1, z1, r=0: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), r), e.p[..., 1]
    azar = np.random.default_rng(8)
    # La vía, sobre grava, y la caja, con sus cantos de hierro y sus ruedas.
    e.pon(b(-12.6, 0, -10, 12.6, 1, 10, 0.4), "grava")
    for u in (-9, -3, 3, 9):
        e.pon(b(u - 1.2, 0.6, -9, u + 1.2, 1.8, 9), "madera")
    for w in (-6, 6):
        e.pon(b(-12.6, 1.6, w - 0.5, 12.6, 2.8, w + 0.5), "hierro")
    e.pon(b(-10.6, 4.4, -7.4, 10.6, 14, 7.4), "chapa")
    e.quita(b(-9.4, 6, -6.2, 9.4, 20, 6.2))
    for h in (5, 13.4):
        e.pon(np.maximum(b(-11.4, h - 0.9, -8.2, 11.4, h + 0.9, 8.2), -b(-9.4, 0, -6.2, 9.4, 20, 6.2)), "hierro")
    for u in (-6.6, 6.6):
        e.pon(b(u - 0.9, 5, -8.2, u + 0.9, 13, -7), "hierro")
        for w in (-7, 7):
            e.pon(e.disco((u, 4.2, w), 2.5, 0.9, 0.2, giro(x=90)), "rueda")
            e.pon(e.disco((u, 4.2, w * 1.14), 0.9, 0.5, 0, giro(x=90)), "oro")
    # La tierra con musgo y, en el borde, las menas.
    e.pon(np.maximum(e.bola((0, 11, 0), (10, 4.4, 7)), b(-9.4, 6, -6.2, 9.4, 20, 6.2)), "musgo")
    for n in range(20):
        u, w = (-1) ** n * azar.uniform(3.4, 8.6), azar.uniform(-6, 1)
        e.pon(e.bloque((u, 14 + azar.uniform(0, 1.3), w), azar.uniform(0.9, 1.8, 3), 0, giro(*azar.uniform(0, 90, 3))), ("diamante", "esmeralda", "pepita", "diamante", "piedra")[n % 5])
    # La azalea: el tronco, que se abre en dos, y la copa, con sus flores.
    e.pon(e.tubo([(0.5, 12, 1), (-0.6, 17, 1), (-2.6, 22, 0.6)], [1.5, 1.2, 0.9]), "tronco")
    e.pon(e.tubo([(-0.4, 16.4, 1), (2, 19.6, 0.6), (4, 23, 0.4)], [1.1, 0.9, 0.7]), "tronco")
    copa = ((0, 28, 0.6, 7.4, 6, 6.6), (-5.4, 25, -0.6, 5, 4.2, 5), (5.6, 25.8, 0, 5, 4.4, 5), (1, 32, 0.6, 5, 3.8, 4.8))
    hojas = np.minimum.reduce([e.bola(q[:3], q[3:]) for q in copa])
    e.pon(hojas + 0.9 * np.sin(e.p[..., 0] * 1.9) * np.sin(y * 2.1) * np.sin(e.p[..., 2] * 1.7), "hoja")
    for n in range(26):
        q = copa[n % 4]
        g, h = math.radians(azar.uniform(-100, 100)), azar.uniform(-0.5, 0.9)
        k = math.sqrt(1 - h * h)
        e.pon(e.bola((q[0] + q[3] * k * math.sin(g), q[1] + q[4] * h, q[2] - q[5] * k * math.cos(g)), 1.15), "flor")
    # Los helechos que cuelgan por delante y por los lados.
    for u, w, g in ((-9.6, -6, -38), (-3.2, -7.4, -8), (2.6, -7.4, 10), (9.8, -5.4, 42)):
        for v in (-16, 0, 16):
            a = math.radians(g + v)
            e.pon(e.tubo([(u, 13.6, w), (u + 1.6 * math.sin(a), 15, w - 1.6 * math.cos(a)), (u + 3 * math.sin(a), 11.8 - abs(v) * 0.05, w - 2.4 * math.cos(a))], [0.55, 0.7, 0.4]), "helecho")
    from esculpir_tragaperras import _grano, bloque
    e.tallar(dict(grava=bloque(_grano(41, (112, 108, 108), 0.24)), madera=bloque(_grano(42, (98, 68, 42), 0.18)), hierro=dict(c=(92, 96, 106), brillo=0.5, metal=0.6), chapa=bloque(_grano(43, (132, 136, 146), 0.14)), rueda=dict(c=(58, 60, 68), brillo=0.4, metal=0.5), oro=ORO,
                  musgo=bloque(_grano(44, (92, 142, 62), 0.22)), diamante=dict(c=(74, 214, 226), brillo=0.9), esmeralda=dict(c=(44, 214, 110), brillo=0.9), pepita=dict(c=(250, 196, 66), brillo=0.8), piedra=bloque(_grano(45, (108, 110, 120), 0.18)),
                  tronco=bloque(_grano(46, (108, 84, 58), 0.2)), hoja=bloque(_grano(47, (96, 138, 52), 0.34)), flor=bloque(_grano(48, (226, 122, 212), 0.2)), helecho=bloque(_grano(49, (74, 148, 70), 0.24))))
    vista(e)
    e.HUECOS = 200
    l, im = e.elementos(EJE, justo=True)
    guardar("casino/vagoneta", l, {"t": im})


def cordon(fotos=None):
    """Tres postes dorados y el cordón de terciopelo que los une. Se ve por los dos lados."""
    e = Escultura(((-24, 0, -4), (24, 18, 4)), 0.5)
    for x in (-21, 0, 21):
        e.pon(e.disco((x, 0.7, 0), 3, 0.7, 0.4), "oro")
        e.pon(e.hueso((x, 1, 0), (x, 15, 0), 0.8), "oro")
        e.pon(e.bola((x, 16, 0), 1.5), "oro")
    for x in (-21, 0):
        e.pon(e.tubo([(x + 0.8, 13.6, 0), (x + 5.5, 9.4, 0), (x + 10.5, 8, 0), (x + 15.5, 9.4, 0), (x + 20.2, 13.6, 0)], [0.9, 1.1, 1.2, 1.1, 0.9]), "terciopelo")
    e.tallar(dict(oro=ORO, terciopelo=dict(c=(150, 22, 34), brillo=0.15, fino=26)))
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (40, 120) for h in (14, 40) for a in np.radians(range(0, 360, 30))])
    l, im = e.elementos((0, 24, 0), justo=True)
    guardar("casino/cordon", l, {"t": im})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/cordon.png")


def gran_premio(fotos=None):
    """Lo que sale encima del juego con un premio grande: el marco para la cara de quien gana, con corona y laurel, la cinta y la tabla donde se lee el premio (ver GranPremio.java)."""
    e = Escultura(((-24, 0, -5), (24, 48, 4)), 0.5)
    b = lambda x0, y0, z0, x1, y1, z1, k=0.4: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), k)
    # El laurel: dos ramas que abrazan el marco.
    for s in (-1, 1):
        rama = [(s * r * math.cos(a), 28 + 1.02 * r * math.sin(a), 0.4) for a in np.radians(np.linspace(-62, 58, 9)) for r in (14.5,)]
        e.pon(e.tubo(rama, [0.7] * len(rama)), "hoja")
        for i, a in enumerate(np.radians(np.linspace(-50, 62, 9))):
            for fuera in (1, -1):
                r, g = 14.5 + 2.4 * fuera, math.degrees(a) + 90 - 34 * fuera
                e.pon(e.bola((s * r * math.cos(a), 28 + 1.02 * r * math.sin(a), 0.2 - 0.5 * fuera), (3.1, 1.25, 0.8), giro(z=g if s > 0 else 180 - g)), "hoja")
    # El marco de la cara, sobre una placa granate.
    e.pon(b(-10.4, 18.6, -1, 10.4, 39.4, 2, 1.6), "oro")
    e.pon(b(-9, 20, -1.8, 9, 38, 0, 1), "granate")
    e.pon(np.maximum(b(-9.4, 19.6, -2.6, 9.4, 38.4, 0, 1), -b(-7.4, 21.6, -9, 7.4, 36.4, 9, 0.3)), "oro")
    e.quita(b(-7.4, 21.6, -9, 7.4, 36.4, -1.4, 0.2))
    # La corona.
    e.pon(b(-7, 39.2, -1.6, 7, 41.6, 1.4, 0.6), "oro")
    for x, h in ((-6, 45), (0, 46.4), (6, 45)):
        e.pon(e.hueso((x * 0.92, 41, -0.1), (x, h - 1.6, -0.1), 1.7, 0.6), "oro")
        e.pon(e.bola((x, h, -0.1), 1.15), "rubi" if x == 0 else "oro")
    for x in (-4, 0, 4):
        e.pon(e.bola((x, 40.4, -1.7), 0.9), "zafiro" if x else "rubi")
    # La tabla y, por delante, la cinta con sus puntas.
    e.pon(b(-20, 0.4, -0.6, 20, 11.4, 1.8, 0.8), "oro")
    e.pon(b(-19, 1.4, -1.1, 19, 11, 1, 0.4), "nogal")
    for s in (-1, 1):
        e.pon(np.maximum(b(min(s * 16, s * 23.6), 9.6, 0, max(s * 16, s * 23.6), 17.6, 1.6, 0.3), -e.bloque((s * 24, 13.6, 0), (3, 3, 9), 0, giro(z=45))), "sombra")
    e.pon(b(-20, 11, -2.8, 20, 19.8, -0.2, 0.6), "granate")
    e.pon(b(-20, 11, -3, 20, 11.9, -0.4, 0.3), "oro")
    e.pon(b(-20, 18.9, -3, 20, 19.8, -0.4, 0.3), "oro")
    e.tallar(dict(oro=ORO, granate=GRANATE, nogal=dict(c=(38, 18, 22), brillo=0.1), sombra=dict(c=(92, 16, 26), brillo=0.25), hoja=dict(c=(222, 172, 74), brillo=0.6, metal=1), rubi=dict(c=(222, 36, 52), brillo=0.9), zafiro=dict(c=(48, 104, 214), brillo=0.9)))
    vista(e)
    l, im = e.elementos(EJE, justo=True)
    l.append(lamina(-3.15, -19, 12, 19, 18.8, "r", EJE))
    guardar("casino/gran_premio", l, {"t": im, "r": dorado("GRAN PREMIO", 224, 40, 34, 2.4)})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/gran_premio.png")


def destello():
    """Los rayos que giran detrás: una lámina, con más luz en el centro."""
    n = 128
    y, x = np.mgrid[0:n, 0:n] - n / 2 + 0.5
    r, a = np.hypot(x, y) / (n / 2), np.arctan2(y, x)
    rayo = np.clip((np.sin(a * 12) + 0.15) * 3, 0, 1) * (0.72 + 0.28 * np.sin(a * 6 + 0.6))
    alfa = np.clip(1.15 - r, 0, 1) ** 1.3 * rayo * 0.85
    im = np.zeros((n, n, 4))
    im[..., :3] = np.array((255, 214, 110)) * (1 - 0.25 * r[..., None]) + 0
    im[..., 3] = 255 * alfa
    im[r > 1] = 0
    guardar("casino/destello", [lamina(0, -24, 0, 24, 48, "t", EJE)], {"t": Image.fromarray(np.clip(im, 0, 255).astype(np.uint8))})


def botellas(fotos=None):
    """Dos baldas de la barra, con botellas de cuatro formas y unas copas. Mide cuatro bloques de ancho a escala 4/3; la segunda balda está 24 puntos más arriba."""
    e = Escultura(((-24, -1, -5), (24, 44, 5)), 0.5)
    VIDRIO = dict(verde=(38, 112, 62), ambar=(196, 116, 30), granate=(150, 26, 40), azul=(44, 92, 168), claro=(206, 224, 226), oscuro=(58, 34, 26))
    # forma: radio del cuerpo, alto del cuerpo, radio y alto del cuello
    FORMAS = {"vino": (1.7, 7.4, 0.65, 4.2), "ancha": (2.4, 6, 0.8, 3), "alta": (1.45, 9, 0.6, 3.6), "redonda": (2.7, 4.6, 0.7, 3.8)}
    BALDAS = ((0, ("vino verde", "vino granate", "ancha ambar", "copa", "copa", "alta claro", "alta azul", "redonda ambar", "vino oscuro", "vino verde")),
              (24, ("redonda granate", "alta verde", "alta claro", "ancha oscuro", "vino ambar", "vino ambar", "copa", "copa", "ancha azul", "alta granate")))
    for y0, fila in BALDAS:
        for i, q in enumerate(fila):
            x, z = -21.2 + i * 4.72, -0.6 + 1.1 * math.sin(i * 2.3 + y0)
            if q == "copa":
                e.pon(e.disco((x, y0 + 0.4, z), 1.5, 0.4, 0.2), "claro")
                e.pon(e.hueso((x, y0 + 0.5, z), (x, y0 + 4, z), 0.4), "claro")
                e.pon(e.disco((x, y0 + 5.6, z), 1.6, 1.8, 0.5), "claro")
                continue
            forma, color = q.split()
            r, h, rc, hc = FORMAS[forma]
            e.pon(e.disco((x, y0 + h / 2, z), r, h / 2, 0.6), color)
            e.pon(e.hueso((x, y0 + h - 0.6, z), (x, y0 + h + hc, z), r * 0.75, rc), color)
            e.pon(e.disco((x, y0 + h + hc + 0.2, z), rc + 0.35, 0.8, 0.2), "tapon")
            # La etiqueta, alrededor del cuerpo.
            e.tinta(np.maximum(np.abs(e.p[..., 1] - y0 - h * 0.45) - h * 0.2, np.hypot(e.p[..., 0] - x, e.p[..., 2] - z) - r - 0.6), "etiqueta")
    e.d = np.maximum(e.d, 0 - e.p[..., 1])
    e.tallar({**{k: dict(c=c, brillo=0.8) for k, c in VIDRIO.items()}, "tapon": ORO, "etiqueta": dict(c=(240, 226, 192), brillo=0.1)})
    vista(e, lejos=(40, 90), alto=(4, 20, 40), angulos=(-60, -30, 0, 30, 60))
    l, im = e.elementos(EJE, justo=True)
    guardar("casino/botellas", l, {"t": im})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/botellas.png")


#: Las cuatro casillas del expositor: el centro de cada una y lo que mide. Los objetos los pone el juego (SalaCasino.java, con los mismos números).
CASILLAS, CASILLA = ((-9.6, 28.2), (9.6, 28.2), (-9.6, 12.4), (9.6, 12.4)), (17.2, 13.4)


def expositor(fotos=None):
    """La vitrina con los premios mayores de la Megaloot: un mueble de nogal y oro, con foco en cada casilla y un frontón con el nombre."""
    e = Escultura(((-23, 0, -8), (23, 48, 8)), 0.5)
    b = lambda x0, y0, z0, x1, y1, z1, k=0.4: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), k)
    e.pon(b(-21, 0, -6, 21, 36.6, 6, 0.6), "nogal")
    e.pon(b(-22, 0, -7, 22, 2.6, 7, 0.5), "oro")
    for s in (-1, 1):  # columnas con basa y capitel
        e.pon(b(s * 20.4 - 1.4, 2, -7, s * 20.4 + 1.4, 36, -4, 0.5), "granate")
        for y in (2.6, 34.4):
            e.pon(b(s * 20.4 - 1.9, y, -7.4, s * 20.4 + 1.9, y + 1.8, -3.6, 0.4), "oro")
    an, al = CASILLA
    for x, y in CASILLAS:
        e.pon(np.maximum(b(x - an / 2 - 0.9, y - al / 2 - 0.9, -6.8, x + an / 2 + 0.9, y + al / 2 + 0.9, -4, 0.3), -b(x - an / 2, y - al / 2, -9, x + an / 2, y + al / 2, 9, 0.2)), "oro")
        e.quita(b(x - an / 2, y - al / 2, -9, x + an / 2, y + al / 2, 3, 0.2))
        e.pon(b(x - 5, y - al / 2, -4.4, x + 5, y - al / 2 + 1.4, 1.6, 0.4), "granate")  # la peana
    # El frontón: un cuerpo recto y un arco, con el nombre y una corona de piedras.
    e.pon(b(-22, 36.4, -7.2, 22, 38, 7, 0.5), "oro")
    arco = np.maximum(e.disco((0, 38, 0), 21, 4.6, 0.6, giro(x=90)), 37.8 - e.p[..., 1])
    e.pon(np.maximum(arco * 0.999, e.p[..., 1] - 47.6), "oro")
    dentro = np.maximum(np.maximum(e.disco((0, 38, 0), 19.6, 9, 0.2, giro(x=90)), 38.8 - e.p[..., 1]), e.p[..., 1] - 46.4)
    e.quita(np.maximum(dentro, e.p[..., 2] + 3.6))
    e.tinta(np.maximum(dentro, e.p[..., 2] + 2), "granate")
    e.tallar(dict(oro=ORO, granate=GRANATE, nogal=NOGAL))
    vista(e, lejos=(34, 70, 160), alto=(14, 26, 50), angulos=(-80, -55, -28, 0, 28, 55, 80))
    l, im = e.elementos(EJE, justo=True)
    # El fondo de cada casilla: terciopelo con un foco desde arriba.
    n = 48
    y, x = np.mgrid[0:n, 0:n] / (n - 1)
    foco = np.clip(1.05 - np.hypot((x - 0.5) * 1.5, (y - 0.42) * 1.25), 0.16, 1)[..., None]
    fondo = Image.fromarray(np.clip(np.array((150, 34, 44)) * foco + np.array((70, 48, 22)) * foco ** 3, 0, 255).astype(np.uint8))
    for cx, cy in CASILLAS:
        l.append(lamina(2.9, cx - an / 2, cy - al / 2, cx + an / 2, cy + al / 2, "f", EJE))
    l.append(lamina(-3.75, -17, 38.9, 17, 46.3, "r", EJE))
    guardar("casino/expositor", l, {"t": im, "f": fondo, "r": dorado("MEGALOOT", 208, 46, 42, 2.6)})
    if fotos:
        e.foto(20, 8, 12).save(f"{fotos}/expositor.png")


if __name__ == "__main__":
    fotos = sys.argv[1] if len(sys.argv) > 1 else None
    rotulo("casino/letrero", "CASINO", 384, 96, 92, 5, fotos=fotos)
    with ProcessPoolExecutor(4) as turno:
        for q in [turno.submit(pantalla, "mejores", "MEJORES PREMIOS", fotos), turno.submit(pantalla, "ultimos", "ÚLTIMOS PREMIOS", None), turno.submit(dados, fotos), turno.submit(cordon, fotos), turno.submit(vagoneta, fotos), turno.submit(gran_premio, fotos), turno.submit(expositor, fotos), turno.submit(botellas, fotos), turno.submit(destello),
                  turno.submit(placa, "casino/maquinas", "MÁQUINAS", 256, 64, 46, 3, fotos), turno.submit(placa, "casino/mesas", "MESAS", 256, 64, 46, 3), turno.submit(placa, "casino/terrazas", "MÁS MESAS", 128, 32, 22, 2),
                  turno.submit(placa, "casino/carreras", "CARRERA DE CERDOS", 448, 64, 46, 3, None, 10)]:
            q.result()
