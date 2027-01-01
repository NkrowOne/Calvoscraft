#!/usr/bin/env python3
"""Las recreativas del Casino, en las que decide quien juega: El Cohete, La Torre y La Garra (ver MaquinaCohete.java, MaquinaTorre.java y MaquinaGarra.java).

  python3 herramientas/esculpir_recreativas.py [cohete|torre|garra…]   sin nada, todas

Se hacen igual que las de esculpir_maquinas.py y con sus mismas medidas: puntos de la máquina, mirando hacia z negativa y con el suelo en y = 0.
El paisaje de detrás va pintado con puntos gordos, como los dibujos de Minecraft: ocupa poco y se ve nítido de cerca. Lo que se mueve (el cohete, la llama, la pinza) va aparte, con liso.py.
"""
import math
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageDraw

import esculpir_maquinas as m
import esculpir_tragaperras as estilos
from esculpir_maquinas import JUEGO, NOGAL, Pieza, cartel, java, marco, placa, rotulo
from esculpir_suerte import APAGADA, CUARZO, ENCENDIDA, ORO, con_bombillas, guardar, lamina, monedas, texto, tono
from escultor import giro
from liso import Liso

CLASES = {"cohete": "Cohete", "torre": "Torre", "garra": "Garra"}
m.CABE.update({q: java("Recreativa", "CABE")[0] for q in CLASES})
m.PRECIO.update({q: int(java(c, "PRECIO", JUEGO)[0]) for q, c in CLASES.items()})

MARINO = dict(c=(26, 36, 78), brillo=0.3, fino=14)
GRANATE = dict(c=(128, 24, 38), brillo=0.5, fino=22)
NEGRO = dict(c=(14, 15, 24), brillo=0.35)
ROJO = dict(c=(226, 44, 46), brillo=0.9, luz=True)


def puntos(x0, y0, x1, y1, por=4):
    """Un lienzo de puntos gordos para ese hueco: por, los que lleva cada punto de la máquina."""
    return round((x1 - x0) * por), round((y1 - y0) * por)


def mezclado(colores, sitios, t):
    """El color de cada altura, de una lista de paradas."""
    c = np.array(colores, float)
    return np.stack([np.interp(t, sitios, c[:, i]) for i in range(3)], -1)


def con_liso(l, pieza, k, clave):
    """Añade a un modelo unas piezas lisas, hechas también en puntos de la máquina. Devuelve su dibujo."""
    suyas, im = pieza.elementos((0, 24, 0))
    for e in suyas:
        for c in e["faces"].values():
            c["texture"] = f"#{clave}"
    l += suyas
    return im


def boton(s, lado, alto, color, radio=3.3):
    """Un botón grande y redondo, con su cerco."""
    with s.en((lado, alto, -6), giro(x=-90)):
        s.tronco((0, 0, 0), (0, 0.9, 0), radio, radio * 0.94, dict(c=(240, 184, 70), brillo=0.6, metal=0.8), 16, "b")
        s.tronco((0, 0.9, 0), (0, 1.7, 0), radio * 0.76, radio * 0.7, color, 16, "")
        s.tronco((0, 1.7, 0), (0, 2.1, 0), radio * 0.7, radio * 0.5, color, 16, "b")


# --- El Cohete -----------------------------------------------------------------------------------------------------------

#: El hueco del cielo.
CIELO = (-19, 15.6, 19, 48.6)
#: Las alturas que se señalan y su color, del gris al dorado.
MARCAS = ((2, (66, 178, 84)), (5, (52, 124, 230)), (10, (156, 72, 220)), (25, (226, 72, 72)), (50, (240, 138, 34)), (100, (248, 190, 44)))


def altura(veces):
    """A qué altura está el cohete con ese premio: la misma cuenta que MaquinaCohete."""
    abajo, arriba, curva, luna = (java("MaquinaCohete", n)[0] for n in ("ABAJO", "ARRIBA", "CURVA", "LUNA"))
    return abajo + (arriba - abajo) * (math.log(veces) / math.log(luna)) ** curva


def cielo():
    """Del atardecer al espacio, con la Luna arriba. Devuelve el fondo, las nubes y el suelo, que van uno delante de otro."""
    w, h = puntos(*CIELO)
    azar = np.random.default_rng(12)
    y, x = np.mgrid[0:h, 0:w]
    # Franjas con la orilla rota, como los cielos pintados a mano.
    t = (y + 1.6 * np.sin(x * 0.16) + azar.uniform(-1.3, 1.3, (h, w))) / h
    t = np.floor(t * 26) / 26
    im = mezclado(((8, 8, 26), (14, 16, 52), (30, 34, 104), (66, 64, 158), (142, 96, 176), (232, 138, 130), (255, 196, 128)), (0, 0.2, 0.42, 0.6, 0.74, 0.86, 1), t)
    for _ in range(95):  # las estrellas: más, cuanto más arriba
        u, v = azar.integers(1, w - 1), int(azar.beta(1, 2.3) * h * 0.72)
        c = np.array(((255, 255, 255), (255, 236, 190), (190, 214, 255))[azar.integers(3)], float)
        im[v, u] = c * azar.uniform(0.6, 1)
        if azar.random() < 0.14:
            for a, b in ((0, 1), (1, 0), (0, -1), (-1, 0)):
                im[np.clip(v + a, 0, h - 1), np.clip(u + b, 0, w - 1)] = c * 0.5
    im = np.dstack([im, np.full((h, w), 255.0)])
    # La Luna, donde llega el cohete.
    cx, cy, r = w / 2, (CIELO[3] - java("MaquinaCohete", "ARRIBA")[0] - 0.4) * 4, 15
    d = np.hypot(x - cx, y - cy)
    halo = np.clip(1 - (d - r) / 15, 0, 1) ** 2 * (d > r)
    im[..., :3] = im[..., :3] * (1 - 0.5 * halo[..., None]) + np.array((210, 220, 255)) * 0.5 * halo[..., None]
    luna = d <= r
    luz = np.clip(1.02 - 0.26 * ((x - cx) * 0.7 + (y - cy) * 0.7) / r, 0.6, 1.1)
    im[luna, :3] = (np.array((236, 234, 222)) * (np.floor(luz * 7) / 7)[..., None])[luna]
    for a, b, q in ((-6, -5, 3.4), (5, -8, 2.2), (7, 3, 3.8), (-3, 6, 2.6), (-10, 2, 1.8), (1, -1, 1.6)):
        e = np.hypot(x - cx - a, y - cy - b)
        im[(e <= q) & luna, :3] *= 0.84
        im[(e <= q) & (e > q - 1.1) & (x - cx - a + y - cy - b > 0) & luna, :3] *= 1.2
    im[..., :3] = np.clip(im[..., :3], 0, 255)

    nubes = np.zeros((h, w, 4))
    for cx, cy, largo in ((22, 78, 30), (118, 70, 36), (64, 94, 26), (134, 99, 24), (8, 104, 20)):
        for a, b, c in ((0, 3, 1.0), (1, 2, 0.72), (2, 2, 0.4)):  # tres pisos de bloques
            k = largo * c / 2
            hay = (np.abs(np.floor((x - cx) / 2) * 2) <= k) & (y <= cy - 3 * a) & (y > cy - 3 * a - b - 1)
            nubes[hay] = (*((255, 244, 236), (255, 250, 246), (255, 255, 255))[a], 255)
        nubes[(np.abs(np.floor((x - cx) / 2) * 2) <= largo / 2) & (y == cy), :3] = (228, 190, 200)

    suelo = np.zeros((h, w, 4))

    def pon(hay, c, ruido=7):
        suelo[hay] = np.dstack([np.clip(np.array(c) + azar.normal(0, ruido, (h, w))[..., None], 0, 255), np.full((h, w), 255.0)])[hay]

    lejos = h - 23 - np.floor(5 * np.sin(x * 0.05 + 1) + 3 * np.sin(x * 0.13)) // 2 * 2
    pon(y >= lejos, (92, 74, 134), 3)
    cerca = h - 15 - np.floor(3 * np.sin(x * 0.07 + 4) + 2 * np.sin(x * 0.19 + 1)) // 2 * 2
    pon(y >= cerca, (64, 132, 62))
    pon(y >= cerca + 3, (54, 108, 54))
    for u, alto in ((9, 15), (22, 11), (35, 9), (118, 10), (131, 14), (144, 11)):  # árboles de bloques
        b = h - 12
        pon((np.abs(x - u) <= 1) & (y <= b) & (y > b - alto), (92, 62, 40), 4)
        for k, medio in enumerate((6, 6, 4, 2)):
            pon((np.abs(x - u) <= medio) & (y <= b - alto + 6 - 3 * k) & (y > b - alto + 3 - 3 * k), (38, 92 + 9 * k, 46))
    pon(y >= h - 6, (118, 84, 58))
    pon((y >= h - 7) & (y < h - 5), (86, 158, 70))
    c = w / 2  # la plataforma y la torre de lanzamiento
    pon((np.abs(x - c) <= 24) & (y >= h - 10), (116, 120, 134), 4)
    pon((np.abs(x - c) <= 24) & (y >= h - 10) & (y < h - 8) & (np.floor(x / 4) % 2 == 0), (244, 196, 52), 3)
    pon((np.abs(x - c) <= 24) & (y >= h - 10) & (y < h - 8) & (np.floor(x / 4) % 2 == 1), (40, 40, 48), 3)
    u, v = x - (c - 19), h - 10 - y
    torre = (v >= 0) & (v < 44) & (np.abs(u) <= 4)
    pon(torre & ((np.abs(u) == 4) | (v % 9 == 8) | (np.abs(u) == np.abs((v % 9) - 4))), (196, 52, 50), 5)
    pon((v >= 30) & (v < 33) & (u > 4) & (u < 12), (150, 156, 170), 4)
    return [Image.fromarray(np.clip(q, 0, 255).astype(np.uint8), "RGBA") for q in (im, nubes, suelo)]


def escala_cohete():
    """Lo que se gana a cada altura, a la derecha de quien mira."""
    x0, y0, x1, y1 = CIELO
    por, ancho = 14, 8.4
    w, h = round(ancho * por), round((y1 - y0) * por)
    im = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(im)
    d.line((8, (y1 - altura(100)) * por, 8, (y1 - altura(1)) * por), fill=(255, 255, 255, 190), width=4)
    for v, c in MARCAS:
        y, alto = (y1 - altura(v)) * por, 2.15 * por
        d.rounded_rectangle((18, y - alto / 2, w - 2, y + alto / 2), 9, fill=tono(c, (0, 0, 0), 0.35))
        d.rounded_rectangle((20, y - alto / 2 + 2, w - 4, y + alto / 2 - 4), 8, fill=c)
        d.line((2, y, 18, y), fill=(255, 255, 255, 255), width=5)
        texto(d, ((16 + w) / 2, y - 1), f"x{v}", 25, (255, 255, 255), 3, tono(c, (0, 0, 0), 0.6), ancho=w - 26)
    return im


def cohete():
    e = Pieza("cohete", ((-22.6, 0, -8), (22.6, 59.4, 8)))
    b = e.caja
    x0, y0, x1, y1 = CIELO
    e.pon(b(-22, 0, -7.4, 22, 6.2, 7, 0.8), "cuarzo")
    e.pon(b(-21, 6, -6.6, 21, 7.2, 6, 0.3), "oro")
    e.pon(b(-20.6, 6.6, -3.4, 20.6, 50, 4.4, 0.6), "nogal")
    # El cielo, hundido en su marco.
    e.quita(b(x0, y0, -9, x1, y1, 1.6, 0))
    e.pon(marco(e, x0 - 1.5, y0 - 1.5, -4.4, x1 + 1.5, y1 + 1.5, -2.4, 1.5, 0.4), "oro")
    # El mando: la pantalla y, a la derecha de quien juega, el botón de cobrar.
    e.pon(b(-20.6, 6.8, -6, 20.6, 14, -2, 0.5), "marino")
    e.pon(marco(e, -8.4, 7.3, -6.7, 19.8, 13.7, -5, 0.8, 0.3), "oro")
    e.pon(b(-7.6, 8.1, -6.2, 19, 12.9, -5, 0), "negro")
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    # Los montantes, con sus bombillas, y el rótulo.
    for s in (-1, 1):
        e.pon(b(s * 21 - 1.5, 6.6, -4.2, s * 21 + 1.5, 50, 4.4, 0.6), "granate")
    e.pon(b(-18, 50, -3.4, 18, 58.2, 3.4, 1), "granate")
    e.pon(np.maximum(b(-18.8, 49.6, -4, 18.8, 59, 4, 0.8), -b(-17.2, 51.2, -9, 17.2, 57.4, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-18, 18, 15)):
        for h in (50.4, 58.2):
            e.pon(e.bola((u, h, -4.1), 0.66), "par" if n % 2 else "impar")
    for n, h in enumerate(np.linspace(9.5, 47.5, 13)):
        for s in (-1, 1):
            e.pon(e.bola((s * 21, h, -4.3), 0.66), "par" if n % 2 else "impar")
    pal = dict(cuarzo=CUARZO, oro=ORO, nogal=NOGAL, marino=MARINO, negro=NEGRO, granate=GRANATE)
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    s = Liso(3)
    with s.en(escala=e.k):
        boton(s, -14.2, 10.5, dict(c=(226, 44, 46), brillo=0.9))
    fondo, nubes, suelo = cielo()
    for clave, z in (("f", 1.55), ("v", 0.4), ("w", -0.8)):
        l.append(cartel(e, clave, z, x0, y0, x1, y1))
    l.append(cartel(e, "k", -2.3, x0 + 0.4, y0, x0 + 8.8, y1))
    l.append(cartel(e, "r", -3.9, -17, 51.4, 17, 57.2))
    l.append(cartel(e, "p", -7.7, -14.4, 1.4, 14.4, 5))
    guardar("casino/cohete", l, {"t": ims, "b": con_liso(l, s, e.k, "b"), "f": fondo, "v": nubes, "w": suelo, "k": escala_cohete(), "r": rotulo("EL COHETE", 544, 93, 88), "p": placa("cohete", 480, 60, (92, 18, 30))})


def nave():
    """El cohete y su llama, con el centro en medio del casco."""
    l = Liso(5)
    blanco, rojo, oro, azul = dict(c=(246, 242, 234), brillo=0.5), dict(c=(222, 46, 48), brillo=0.6), dict(c=(240, 184, 70), brillo=0.6, metal=0.8), dict(c=(96, 190, 240), brillo=0.9)
    raya = lambda vuelta, alto: np.where((alto > 0.3)[..., None] & (alto < 0.42)[..., None], (222, 46, 48), (246, 242, 234))
    l.tronco((0, -3, 0), (0, 2, 0), 1.9, 2.1, blanco, 12, "a", pinta=raya)
    l.tronco((0, 2, 0), (0, 4, 0), 2.1, 1.5, rojo, 12, "")
    l.tronco((0, 4, 0), (0, 5.8, 0), 1.5, 0.3, rojo, 12, "b")
    l.bolita((0, 5.9, 0), 0.5, oro)
    l.tronco((0, -4, 0), (0, -3, 0), 1.5, 1.1, dict(c=(96, 100, 116), brillo=0.5, metal=0.6), 12, "")
    l.aro((0, 0.9, -2), 1.05, 0.28, oro, giro(x=90), 12, 5)
    l.poligono((0, 0.9, -2.05), (0, 0, -1), (1, 0, 0), [(math.cos(t), math.sin(t)) for t in np.linspace(0, 2 * math.pi, 13)[:-1]], (0, 1, 0), azul,
               lambda a, b, P: np.where((a + b < -0.2)[..., None], (196, 236, 255), (70, 160, 226)))
    for k in range(4):  # las aletas
        with l.en(g=giro(y=45 + 90 * k)):
            l.plancha([(1.5, -0.6), (3.9, -3), (3.9, -5), (3, -4.4), (1.5, -3.2)], -0.22, 0.22, rojo)
    print("nave", *l.escribir("casino/nave"))
    f = Liso(5)
    for r, alto, c, z in ((1.45, 5.2, (255, 120, 30), 0), (0.95, 3.7, (255, 200, 60), -0.05), (0.5, 2.3, (255, 250, 214), -0.1)):
        luz = dict(c=c, luz=True)
        f.tronco((0, 0, z), (0, -alto * 0.35, z), r * 0.7, r, luz, 8, "")
        f.tronco((0, -alto * 0.35, z), (0, -alto, z), r, 0.08, luz, 8, "")
    print("llama", *f.escribir("casino/llama"))


# --- La Torre ------------------------------------------------------------------------------------------------------------

#: Lo que se gana en cada planta va del color de siempre: gris, verde, azul, morado, rojo y dorado.
PLANTA = ((140, 150, 166), (88, 168, 96), (62, 176, 84), (58, 130, 232), (88, 96, 224), (156, 72, 220), (224, 84, 64), (248, 184, 40))
PIEDRA = dict(c=(132, 134, 146), brillo=0.1)


def sillares(alto=2.6, largo=4.4, oscuro=0.72):
    """Piedras de una torre redonda: la vuelta y la altura, de 0 a 1."""
    def f(vuelta, h, total=40.0, rodea=22.0):
        fila = np.floor(h * total / alto)
        u = vuelta * rodea / largo + 0.5 * (fila % 2)
        junta = ((h * total) % alto < 0.35) | ((u % 1) * largo < 0.35)
        tinte = 1 + 0.07 * np.sin(fila * 12.9 + np.floor(u) * 78.2)
        return np.where(junta, oscuro, tinte)
    return f


def cofre_cerrado():
    """Un cofre en su hornacina, de frente."""
    w, h = 29, 16
    im = Image.new("RGBA", (w, h), (26, 24, 34, 255))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), outline=(70, 70, 82))
    d.line((1, h - 2, w - 2, h - 2), fill=(52, 50, 62))
    d.rectangle((6, 2, 22, 14), fill=(66, 40, 18))
    d.rectangle((7, 3, 21, 7), fill=(172, 114, 50))
    d.rectangle((7, 9, 21, 13), fill=(152, 98, 42))
    for x in (9, 12, 16, 19):
        d.point([(x, 4), (x - 1, 6), (x, 10), (x + 1, 12)], fill=(190, 132, 64))
        d.point([(x + 1, 5), (x, 11)], fill=(128, 80, 34))
    d.line((7, 3, 21, 3), fill=(202, 146, 74))
    d.rectangle((13, 6, 15, 10), fill=(90, 92, 104))
    d.rectangle((13, 6, 15, 9), fill=(206, 210, 222))
    d.point((14, 8), fill=(70, 72, 84))
    return im


def cofre_abierto(creeper):
    """Lo que había dentro: una esmeralda o un creeper."""
    w, h = 29, 16
    dentro, filo = ((96, 20, 26), (236, 72, 60)) if creeper else ((22, 74, 50), (110, 240, 150))
    im = Image.new("RGBA", (w, h), (*dentro, 255))
    d = ImageDraw.Draw(im)
    y, x = np.mgrid[0:h, 0:w]
    luz = np.clip(1 - np.hypot((x - 14) / 13, (y - 8) / 8), 0, 1)[..., None]
    im = Image.fromarray(np.dstack([np.array(dentro) * (1 - luz) + np.array(filo) * 0.75 * luz, np.full((h, w), 255)]).astype(np.uint8), "RGBA")
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, w - 1, h - 1), outline=filo)
    if creeper:
        azar = np.random.default_rng(8)
        for i in range(12):
            for j in range(12):
                v = azar.integers(-14, 15)
                d.point((8 + i, 2 + j), fill=(82 + v, 176 + v, 76 + v))
        for x0, y0, x1, y1 in ((10, 5, 12, 7), (15, 5, 17, 7), (12, 8, 15, 11), (11, 9, 11, 12), (16, 9, 16, 12)):
            d.rectangle((x0, y0, x1, y1), fill=(16, 30, 18))
    else:
        for j, (a, b) in enumerate(((13, 15), (12, 16), (11, 17), (10, 18), (10, 18), (10, 18), (10, 18), (10, 18), (11, 17), (12, 16), (13, 15))):
            d.line((a, 3 + j, b, 3 + j), fill=(40, 206, 104))
            d.point([(a, 3 + j), (b, 3 + j)], fill=(14, 110, 58))
        d.rectangle((12, 5, 13, 10), fill=(176, 255, 204))
        d.rectangle((15, 6, 16, 11), fill=(24, 158, 82))
    return im


def torre():
    e = Pieza("torre", ((-22.6, 0, -8), (22.6, 59.4, 8)))
    b = e.caja
    izquierda, abajo, ancho, alto, cara, plantas, cofres = (java("MaquinaTorre", n)[0] for n in ("IZQUIERDA", "ABAJO", "ANCHO_COFRE", "ALTO_PLANTA", "CARA", "PLANTAS", "COFRES"))
    plantas, cofres, arriba = int(plantas), int(cofres), abajo + plantas * alto
    e.pon(b(-22, 0, -7.4, 22, 6.2, 7, 0.8), "cuarzo")
    e.pon(b(-21, 6, -6.6, 21, 7.2, 6, 0.3), "oro")
    e.pon(b(-17, 6.6, -3.6, 17, 51, 4.4, 0.3), "piedra")
    e.quita(b(-15.6, abajo - 0.2, -9, 15.2, arriba + 0.2, -1.6, 0))
    e.tinta(b(-16, abajo - 0.6, -3.2, 15.6, arriba + 0.6, -1, 0), "hondo")
    e.pon(marco(e, -16.6, abajo - 1.2, -4.6, 16.2, arriba + 1.2, -2.6, 1, 0.3), "oro")
    e.pon(b(-17.6, 6.8, -6, 17.6, 13.6, -2, 0.5), "nogal")
    e.pon(marco(e, -8.4, 7.3, -6.7, 16.6, 13.3, -5, 0.8, 0.3), "oro")
    e.pon(b(-7.6, 8.1, -6.2, 15.8, 12.5, -5, 0), "negro")
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    for n, u in enumerate(np.linspace(-15, 15, 6)):  # las almenas, por encima del rótulo
        e.pon(b(u - 1.7, 55, -2, u + 1.7, 59, 3, 0.2), "piedra")
    e.pon(b(-17, 50, -2, 17, 56.6, 3.4, 0.2), "piedra")
    e.pon(b(-15.6, 50, -3.8, 15.6, 56.4, -1, 0.5), "granate")
    e.pon(np.maximum(b(-16.4, 49.2, -4.4, 16.4, 57.2, -1, 0.5), -b(-14.8, 50.8, -9, 14.8, 55.6, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-15.6, 15.6, 13)):
        for h in (50, 56.4):
            e.pon(e.bola((u, h, -4.5), 0.66), "par" if n % 2 else "impar")
    q = estilos
    pal = dict(cuarzo=CUARZO, oro=ORO, nogal=NOGAL, negro=NEGRO, granate=GRANATE, hondo=dict(c=(24, 22, 32)), piedra=q.bloque(q.ladrillo(3, (134, 136, 148), (92, 94, 106))))
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    # Las dos torres de los lados, redondas, con su tejado y su bandera.
    s = Liso(2)
    with s.en(escala=e.k):
        boton(s, -12.8, 10.3, dict(c=(64, 184, 92), brillo=0.9))
        for u in (-1, 1):
            with s.en((u * 19.2, 0, 0)):
                s.tronco((0, 6.6, 0), (0, 46, 0), 3.3, 3.3, PIEDRA, 12, "", pinta=sillares())
                s.tronco((0, 45, 0), (0, 46.4, 0), 3.4, 3.9, PIEDRA, 12, "")
                s.tronco((0, 46.4, 0), (0, 49, 0), 3.9, 3.9, PIEDRA, 12, "", pinta=lambda v, h: np.where((v * 12) % 1 < 0.5, 1.06, 0.8))
                s.tronco((0, 49, 0), (0, 56, 0), 4.3, 0.25, dict(c=(150, 30, 44), brillo=0.3), 12, "", pinta=lambda v, h: 1 - 0.16 * ((h * 7 + 0.5 * (np.floor(v * 24) % 2)) % 1 < 0.2))
                s.tronco((0, 55.6, 0), (0, 59.2, 0), 0.22, 0.22, dict(c=(240, 184, 70), metal=0.8, brillo=0.5), 6, "b")
                s.plancha([(0.2, 59), (u * -4, 58), (0.2, 56.9)], -0.1, 0.1, dict(c=(248, 184, 40)))
                for h in (16, 27, 38):  # las saeteras, encendidas
                    s.cara((0, h, -3.36), (-1, 0, 0), (0, -1, 0), 1.3, 3.2, dict(c=(255, 214, 120), luz=True), pinta=lambda a, c, P: np.where((np.abs(a) > 0.45) | (np.abs(c) > 1.35), 0.35, 1.0))
    # Los cofres, el mismo dibujo en todos; y a la derecha de quien juega, lo que se gana en cada planta.
    for f in range(plantas):
        for c in range(cofres):
            x1 = -(izquierda + ancho * c) - 0.15
            l.append(cartel(e, "c", -cara + 1.8, x1 - ancho + 0.3, abajo + f * alto + 0.12, x1, abajo + (f + 1) * alto - 0.12))
    por = 15
    x1 = -(izquierda + ancho * cofres) - 0.4
    im = Image.new("RGBA", (round((x1 + 15) * por), round(plantas * alto * por)))
    d = ImageDraw.Draw(im)
    for f, (v, c) in enumerate(zip(java("Torre", "PAGA", JUEGO), PLANTA)):
        y0, y1 = im.height - (f + 1) * alto * por + 3, im.height - f * alto * por - 3
        d.rounded_rectangle((0, y0, im.width - 1, y1), 10, fill=tono(c, (0, 0, 0), 0.4))
        d.rounded_rectangle((3, y0 + 3, im.width - 4, y1 - 5), 8, fill=c)
        monedas(im, (im.width / 2, (y0 + y1) / 2 - 1), f"{v:g}", 37, (255, 255, 255), 3, tono(c, (0, 0, 0), 0.62), ancho=im.width - 10)
    l.append(cartel(e, "k", -cara + 1.7, -15, abajo, x1, arriba))
    l.append(cartel(e, "r", -4.1, -14.6, 51, 14.6, 55.4))
    l.append(cartel(e, "p", -7.7, -14.4, 1.4, 14.4, 5))
    guardar("casino/torre", l, {"t": ims, "b": con_liso(l, s, e.k, "b"), "c": cofre_cerrado(), "k": im, "r": rotulo("LA TORRE", 544, 82, 80), "p": placa("torre", 480, 60, (92, 18, 30))})


def torre_sueltas():
    """Lo que sale al abrir un cofre, y el marco de la planta en la que se está."""
    k, ancho, alto = m.CABE["torre"], java("MaquinaTorre", "ANCHO_COFRE")[0], java("MaquinaTorre", "ALTO_PLANTA")[0]
    for nombre, creeper in (("torre_si", False), ("torre_no", True)):
        guardar(f"casino/{nombre}", [lamina(0, -(ancho / 2 - 0.15) * k, -(alto / 2 - 0.12) * k, (ancho / 2 - 0.15) * k, (alto / 2 - 0.12) * k, "t", (0, 0, 0))], {"t": cofre_abierto(creeper)})
    w, h = 86, 16
    y, x = np.mgrid[0:h, 0:w]
    borde = np.minimum.reduce([x, w - 1 - x, y, h - 1 - y])
    im = np.zeros((h, w, 4), np.uint8)
    im[..., :3] = np.where((borde == 0)[..., None], (255, 196, 60), (255, 244, 190))
    im[..., 3] = np.where(borde < 2, 255, 0)
    guardar("casino/torre_planta", [lamina(0, -ancho * 1.5 * k, -alto / 2 * k, ancho * 1.5 * k, alto / 2 * k, "t", (0, 0, 0))], {"t": Image.fromarray(im, "RGBA")})


# --- La Garra ------------------------------------------------------------------------------------------------------------

#: Los peluches: la cara, en puntos gordos, y cómo se lee cada letra. «.» es el color del cuerpo.
PELUCHES = (
    ("gallina", dict(c=(244, 244, 240), n=(24, 24, 28), a=(240, 170, 40), r=(214, 44, 44), s=(214, 214, 210)), ("........", "........", ".n....n.", ".n.aa.n.", "...aa...", "..saas..", "...rr...", "........")),
    ("cerdo", dict(c=(240, 160, 160), n=(24, 24, 28), b=(250, 250, 250), h=(216, 110, 114), o=(122, 50, 56)), ("........", "........", "........", "nb....bn", "..hhhh..", "..hooh..", "..hhhh..", "........")),
    ("creeper", dict(c=(92, 188, 84), n=(16, 28, 18), s=(74, 158, 68)), ("s......s", "........", ".nn..nn.", ".nn..nn.", "...nn...", "..nnnn..", "..nnnn..", "s.n..n.s")),
    ("enderman", dict(c=(26, 24, 32), m=(226, 120, 250), o=(150, 40, 200), s=(40, 36, 48)), ("s......s", "........", "........", "........", "omo..omo", "........", "........", "s......s")),
    ("dragon", dict(c=(38, 34, 46), m=(232, 110, 255), g=(104, 100, 116), s=(58, 52, 70), b=(238, 236, 230)), ("g......g", "gs....sg", "........", ".mm..mm.", ".m....m.", "..s..s..", "bsbssbsb", "........")),
)


def peluche(l, i, lado=2.5):
    """Uno de los muñecos, sentado, con el centro de la cabeza en el origen y mirando al norte."""
    nombre, tinta, dibujo = PELUCHES[i]
    c = np.array(tinta["c"], float)
    cara = np.array([[tinta.get(q, tinta["c"]) for q in f] for f in dibujo], float)
    tela = lambda a, b, P: c * (1 + 0.05 * np.sin(P[..., 0] * 7 + P[..., 1] * 5) * np.sin(P[..., 2] * 6 + P[..., 1] * 3))[..., None]
    de_cara = lambda a, b, P: cara[np.clip(((b / lado + 1) * 4).astype(int), 0, 7), np.clip(((a / lado + 1) * 4).astype(int), 0, 7)]
    l.caja((0, 0, 0), (lado, lado, lado), tinta["c"], "", 0, 0, dict(n=de_cara, **{q: tela for q in "seoab"}), 3.2)
    l.caja((0, -lado - 1.1, 0.3), (lado * 0.62, 1.1, lado * 0.5), tinta["c"], "ab", 0, 0, tela, 2)
    for s in (-1, 1):
        l.caja((s * lado * 0.5, -lado - 1.7, -lado * 0.72), (0.62, 0.6, 1), tinta.get("a", tinta["c"]), "s", 0, 0, None, 2)
        if nombre == "cerdo":
            l.caja((s * 1.7, lado + 0.3, 0), (0.6, 0.5, 0.4), tinta["h"], "b", 0, 0, None, 2)
        if nombre == "dragon":
            l.caja((s * 1.4, lado + 0.7, 0.2), (0.4, 0.8, 0.5), tinta["g"], "b", 0, 0, None, 2)
            l.plancha([(s * lado, 1), (s * (lado + 3.4), 3.2), (s * (lado + 3), -0.6), (s * (lado + 1.6), 0.2), (s * lado, -1.6)], 0.6, 0.9, tinta["s"])
    if nombre == "gallina":
        l.caja((0, lado + 0.5, 0), (0.45, 0.6, 1.3), tinta["r"], "b", 0, 0, None, 2)


def rombos(w, h):
    """El papel de la pared de detrás, más claro arriba."""
    y, x = np.mgrid[0:h, 0:w]
    u, v = np.abs((x - w / 2) % 16 - 8), np.abs(y % 16 - 8)
    rombo = np.where((u + v == 8)[..., None], (196, 150, 74), np.where((u + v < 2)[..., None], (226, 180, 92), np.where((u + v < 8)[..., None], (52, 128, 122), (42, 110, 108))))
    luz = np.clip(1.25 - 0.75 * np.hypot((x - w / 2) / w * 1.3, (y - h * 0.2) / h * 1.1), 0.5, 1.15)[..., None]
    return Image.fromarray(np.dstack([np.clip(rombo * np.floor(luz * 9) / 9, 0, 255), np.full((h, w), 255)]).astype(np.uint8), "RGBA")


def garra():
    e = Pieza("garra", ((-22.6, 0, -8), (22.6, 59.4, 8)))
    b = e.caja
    primera, entre, suelo, riel, tolva, columnas = (java("MaquinaGarra", n)[0] for n in ("PRIMERA", "ENTRE", "SUELO", "RIEL", "TOLVA", "COLUMNAS"))
    e.pon(b(-22, 0, -7.4, 22, 6.2, 7, 0.8), "cuarzo")
    e.pon(b(-21, 6, -6.6, 21, 7.2, 6, 0.3), "oro")
    e.pon(b(-20.6, 6.6, -5, 20.6, 50, 5.6, 0.6), "verde")
    e.quita(b(-19, 17, -9, 19, 48.4, 4, 0))
    e.tinta(b(-19.4, 16.6, -3.6, 19.4, 48.8, 6, 0), "fondo")
    e.pon(marco(e, -20.4, 15.6, -5.8, 20.4, 49.8, -4.2, 1.4, 0.4), "oro")
    e.pon(b(-20.6, 6.8, -6, 20.6, 14, -2, 0.5), "verde")
    e.pon(marco(e, -8.4, 7.3, -6.7, 19.8, 13.7, -5, 0.8, 0.3), "oro")
    e.pon(b(-7.6, 8.1, -6.2, 19, 12.9, -5, 0), "negro")
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    for s in (-1, 1):
        e.pon(b(s * 21 - 1.5, 6.6, -5, s * 21 + 1.5, 50, 5.6, 0.6), "granate")
    # La boca por la que cae el premio, a la izquierda de quien juega, con su tope de cristal.
    e.pon(b(-tolva - 3.2, 17, -4, -tolva + 3.2, 21.4, 4, 0.2), "granate")
    e.quita(b(-tolva - 2.5, 17, -3.3, -tolva + 2.5, 24, 3.4, 0))
    e.pon(b(-18, 50, -3.4, 18, 58.2, 3.4, 1), "granate")
    e.pon(np.maximum(b(-18.8, 49.6, -4, 18.8, 59, 4, 0.8), -b(-17.2, 51.2, -9, 17.2, 57.4, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-18, 18, 15)):
        for h in (50.4, 58.2):
            e.pon(e.bola((u, h, -4.1), 0.66), "par" if n % 2 else "impar")
    for n, h in enumerate(np.linspace(9.5, 47.5, 13)):
        for s in (-1, 1):
            e.pon(e.bola((s * 21, h, -5.1), 0.66), "par" if n % 2 else "impar")
    pal = dict(cuarzo=CUARZO, oro=ORO, verde=dict(c=(22, 92, 70), brillo=0.4, fino=18), negro=NEGRO, granate=GRANATE, fondo=dict(c=(34, 78, 78), fino=10))
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    s = Liso(2)
    acero = dict(c=(190, 196, 210), brillo=0.6, metal=0.7)
    with s.en(escala=e.k):
        boton(s, -15.6, 10.5, dict(c=(226, 44, 46), brillo=0.9), 2.6)
        s.tronco((-10.9, 10.3, -6), (-10.9, 10.8, -7), 1.3, 1.1, dict(c=(40, 42, 54)), 10, "b")  # la palanca
        s.tronco((-10.9, 10.6, -6.8), (-10.9, 12, -9), 0.36, 0.36, acero, 6, "")
        s.bolita((-10.9, 12.3, -9.3), 1.15, dict(c=(226, 44, 46), brillo=0.9))
        s.tronco((-18.8, riel, 0), (18.8, riel, 0), 0.6, 0.6, acero, 6, "")
        azar = np.random.default_rng(3)
        for i in range(int(columnas)):  # dos de cada clase detrás y uno delante, algo torcidos
            x = -(primera + entre * i)
            for dx, dy, dz, g in ((1.5, 4.6, 2, 14), (-1.6, 4.4, 1.9, -12), (0, 3.9, -1.6, 0)):
                with s.en((x + dx, suelo + dy - 3, dz), giro(y=g + azar.uniform(-7, 7), z=azar.uniform(-7, 7)) if dz > 0 else giro(y=azar.uniform(-5, 5)), 0.92):
                    peluche(s, i)
    por = 15
    im = Image.new("RGBA", (round(columnas * entre * por), round(2.9 * por)))
    d = ImageDraw.Draw(im)
    for i, (v, c) in enumerate(zip(java("Garra", "PAGA", JUEGO), (PLANTA[q] for q in (0, 2, 3, 5, 7)))):
        x0, x1 = i * entre * por + 3, (i + 1) * entre * por - 3
        d.rounded_rectangle((x0, 0, x1, im.height - 1), 9, fill=tono(c, (0, 0, 0), 0.4))
        d.rounded_rectangle((x0 + 3, 2, x1 - 3, im.height - 5), 8, fill=c)
        monedas(im, ((x0 + x1) / 2, im.height / 2 - 1), f"{v:g}", 33, (255, 255, 255), 3, tono(c, (0, 0, 0), 0.62), ancho=x1 - x0 - 8)
    fondo = rombos(*puntos(-19, 17, 19, 48.4, 3))
    l.append(cartel(e, "f", 3.2, -19, 17, 19, 48.4))
    l.append(cartel(e, "k", -5, -(primera + entre * (columnas - 0.5)), 17.5, -(primera - entre / 2), 20.4))
    l.append(cartel(e, "r", -3.9, -17, 51.4, 17, 57.2))
    l.append(cartel(e, "p", -7.7, -14.4, 1.4, 14.4, 5))
    guardar("casino/garra", l, {"t": ims, "b": con_liso(l, s, e.k, "b"), "f": fondo, "k": im, "r": rotulo("LA GARRA", 544, 93, 88), "p": placa("garra", 480, 60, (92, 18, 30))})


def garra_sueltas():
    """La pinza, abierta y cerrada, y cada peluche por separado."""
    acero, oro = dict(c=(196, 202, 216), brillo=0.6, metal=0.7), dict(c=(240, 184, 70), brillo=0.6, metal=0.8)
    for nombre, abre in (("pinza", 34), ("pinza_cierra", 8)):
        l = Liso(4)
        l.tronco((0, 0, 0), (0, 2, 0), 1.9, 1.5, oro, 10, "ab")
        l.tronco((0, 2, 0), (0, 3.2, 0), 0.7, 0.5, acero, 8, "")
        for k in range(3):
            with l.en((0, 0.3, 0), giro(y=60 + 120 * k)):
                a = math.radians(abre)
                codo = np.array((math.sin(a) * 3.4 + 1.2, -math.cos(a) * 3.0, 0))
                l.tubo([(1.2, 0, 0), codo, codo + (-1.5, -2.2, 0)], [0.42, 0.42, 0.2], acero, 5)
                l.bolita(codo, 0.6, oro)
        print(nombre, *l.escribir(f"casino/{nombre}"))
    l = Liso(4)  # el cable: un punto de alto, que el juego estira
    l.tronco((0, -0.5, 0), (0, 0.5, 0), 0.28, 0.28, acero, 6, "")
    print("cable", *l.escribir("casino/garra_cable"))
    for i, (nombre, *_) in enumerate(PELUCHES):
        l = Liso(2)
        peluche(l, i)
        print(nombre, *l.escribir(f"casino/peluche_{i}"))


TODAS = {"cohete": (cohete, nave), "torre": (torre, torre_sueltas), "garra": (garra, garra_sueltas)}

if __name__ == "__main__":
    with ProcessPoolExecutor(4) as turno:
        for q in [turno.submit(f) for n in sys.argv[1:] or TODAS for f in TODAS[n]]:
            q.result()
