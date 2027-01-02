#!/usr/bin/env python3
"""Las recreativas del Casino, en las que decide quien juega: El Cohete, La Torre y La Garra (ver MaquinaCohete.java, MaquinaTorre.java y MaquinaGarra.java).

  python3 herramientas/esculpir_recreativas.py [cohete|torre|garra…]   sin nada, todas

Se hacen igual que las de esculpir_maquinas.py y con sus mismas medidas: puntos de la máquina, mirando hacia z negativa y con el suelo en y = 0.
El paisaje de detrás va pintado con puntos gordos, como los dibujos de Minecraft: ocupa poco y se ve nítido de cerca. Lo que se mueve (el cohete, la llama, la pinza) va aparte, con liso.py.
"""
import functools
import math
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageDraw

import esculpir_maquinas as m
import esculpir_tragaperras as estilos
from esculpir_maquinas import JUEGO, NOGAL, Pieza, cartel, java, marco, placa, rotulo
from esculpir_suerte import APAGADA, CUARZO, ENCENDIDA, ORO, con_bombillas, guardar, lamina, monedas, texto, tono
from escultor import Escultura, giro
from liso import Liso, vueltas

CLASES = {"cohete": "Cohete", "torre": "Torre", "garra": "Garra"}
m.CABE.update({q: java("Recreativa", "CABE")[0] for q in CLASES})
m.PRECIO.update({q: int(java(c, "PRECIO", JUEGO)[0]) for q, c in CLASES.items()})

MARINO = dict(c=(26, 36, 78), brillo=0.3, fino=14)
GRANATE = dict(c=(128, 24, 38), brillo=0.5, fino=22)
NEGRO = dict(c=(14, 15, 24), brillo=0.35)
ROJO = dict(c=(226, 44, 46), brillo=0.9, luz=True)


ACERO = dict(c=(148, 156, 176), brillo=0.55, metal=0.7)
HUMO = dict(c=(206, 206, 214), hueco=1)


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
MARCAS = ((1, (122, 132, 150)), (2, (66, 178, 84)), (5, (52, 124, 230)), (10, (156, 72, 220)), (25, (226, 72, 72)), (100, (248, 190, 44)))


def altura(veces):
    """A qué altura está el cohete con ese premio: la misma cuenta que MaquinaCohete."""
    abajo, arriba, curva, empieza, luna = (java("MaquinaCohete", n)[0] for n in ("ABAJO", "ARRIBA", "CURVA", "EMPIEZA", "LUNA"))
    return abajo + (arriba - abajo) * (math.log(veces / empieza) / math.log(luna / empieza)) ** curva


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
    d.line((8, (y1 - altura(100)) * por, 8, (y1 - altura(java("MaquinaCohete", "EMPIEZA")[0])) * por), fill=(255, 255, 255, 190), width=4)
    for v, c in MARCAS:
        y, alto = (y1 - altura(v)) * por, 2.15 * por
        d.rounded_rectangle((18, y - alto / 2, w - 2, y + alto / 2), 9, fill=tono(c, (0, 0, 0), 0.35))
        d.rounded_rectangle((20, y - alto / 2 + 2, w - 4, y + alto / 2 - 4), 8, fill=c)
        d.line((2, y, 18, y), fill=(255, 255, 255, 255), width=5)
        texto(d, ((16 + w) / 2, y - 1), f"x{v}", 25, (255, 255, 255), 3, tono(c, (0, 0, 0), 0.6), ancho=w - 26)
    return im


def remata(cual, e, pal):
    """Guarda la figura que va encima de una máquina: de pie en el cero, con el centro del modelo a 12 puntos. La pone Recreativa.java."""
    e.tallar(pal)
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (40, 90, 200) for h in (-10, 10, 50) for a in np.radians(range(-100, 101, 20))])
    e.HUECOS = HUECOS
    l, im = e.elementos((0, 12, 0), justo=True)
    guardar(f"casino/{cual}_remate", l, {"t": im})


def chapa(base=(196, 204, 220), junta=0.74):
    """Planchas de nave: cuadros grandes con su junta y un remache en cada esquina."""
    def pinta(x, y, z, g):
        k = np.abs(g).argmax(1)
        u, v = np.where(k == 0, z, x), np.where(k == 1, z, y)
        a, b = (u + 2) % 8, (v + 1) % 8
        t = np.where((a < 0.6) | (b < 0.6), junta, 1.0)
        t = np.where((np.abs(a - 2) < 0.6) & (np.abs(b - 2) < 0.6) | (np.abs(a - 6.6) < 0.6) & (np.abs(b - 6.6) < 0.6), 1.16, t)
        return t
    return dict(c=base, brillo=0.3, metal=0.3, dibujo=pinta)


def aviso(x, y, z, g):
    """Franjas amarillas y negras, en diagonal."""
    k = np.abs(g).argmax(1)
    u = np.where(k == 0, z, x)
    return np.where((np.floor((u + y) / 2.4) % 2 == 0)[:, None], np.array((250, 200, 44.)), np.array((40, 40, 50.)))


def casco(x, y, z, g):
    """Lo pintado en los impulsores: dos bandas rojas y un ajedrezado, como en los cohetes de verdad."""
    rojo, blanco, negro = np.array((214, 44, 48.)), np.array((240, 238, 232.)), np.array((44, 46, 60.))
    c = np.where(((y > 38) & (y < 43) | (y > 13) & (y < 15.4))[:, None], rojo, blanco)
    a = np.floor(np.arctan2(x - np.sign(x) * 23.4, -(z + 1.4)) / (math.pi / 6)) + np.floor((y - 17) / 2.4)
    return np.where(((y > 17) & (y < 21.8))[:, None], np.where((a % 2 == 0)[:, None], negro, blanco), c)


def perfil(e, cx, cz, puntos):
    """Cuerpo redondo de pie, con su radio a cada altura."""
    y = e.p[..., 1]
    r = np.interp(y, [p[0] for p in puntos], [p[1] for p in puntos])
    return np.maximum.reduce([np.hypot(e.p[..., 0] - cx, e.p[..., 2] - cz) - r, puntos[0][0] - y, y - puntos[-1][0]])


#: Hasta dónde llega el mueble por detrás, en puntos: con la espalda en la pared, sobresale dos bloques.
HONDO = 15
#: Cuántos puntos vacíos admite cada rectángulo: con menos salen más rectángulos, pero el dibujo ocupa la mitad. Entre todas las esculturas hay un tope (comprobar_coherencia.py).
HUECOS = 200


def estrella(a, h, radio, canto):
    """Una estrella de cinco puntas en un plano: `a` y `h`, lo que hay hasta su centro; `canto`, su grosor."""
    g = (np.arctan2(a, h) / (2 * math.pi) * 5) % 1
    pico = radio * (1 - 0.56 * np.minimum(g, 1 - g) * 2)
    return np.maximum(np.hypot(a, h) - pico, canto)


def cohete():
    """Una plataforma de lanzamiento, con sus dos impulsores a los lados. Encima va `cohete_remate`."""
    e = Pieza("cohete", ((-28, 0, -11), (28, 59.5, 16)))
    e.HUECOS = HUECOS
    b, (x, y, z) = e.caja, (e.p[..., k] for k in range(3))
    x0, y0, x1, y1 = CIELO
    # La plataforma de hormigón, con su filo de aviso.
    e.pon(b(-21, 0, -7.4, 21, 6, 7, 0.4), "hormigon")
    e.pon(b(-21.4, 5.8, -7, 21.4, 7.4, 6.4, 0.2), "aviso")
    e.pon(b(-20.6, 7, -3.4, 20.6, 52, 4.4, 0.6), "chapa")
    # El mueble, que da cuerpo a la máquina: se ve de lado, con una franja de aviso y un ojo de buey.
    e.pon(b(-21, 0, 6, 21, 6, HONDO, 0.4), "hormigon")
    e.pon(b(-20.6, 5.8, 4, 20.6, 50, HONDO - 0.4, 0.6), "chapa")
    for s in (-1, 1):
        e.pon(b(min(s * 20, s * 21), 40, 2, max(s * 20, s * 21), 42.6, HONDO - 0.2, 0), "rojo")
        e.pon(e.disco((s * 20.6, 27, 9.4), 4.2, 1, 0.2, giro(z=90)), "acero")
        e.pon(e.disco((s * 20.9, 27, 9.4), 3, 1, 0, giro(z=90)), "fuego")
        e.pon(b(min(s * 20, s * 21), 11, 5.4, max(s * 20, s * 21), 17, 13.4, 0), "marino")
        for h in (12.4, 14, 15.6):
            e.pon(b(min(s * 20, s * 21.5), h - 0.35, 6, max(s * 20, s * 21.5), h + 0.35, 12.8, 0), "acero")
    # La escotilla: el cielo, hundido tras un marco de nave con las esquinas cortadas y sus pernos.
    e.quita(b(x0, y0, -9, x1, y1, 1.6, 0))
    corte = lambda m: np.abs(x) + np.abs(y - (y0 + y1) / 2) - (x1 + (y1 - y0) / 2 + m)
    fuera, dentro = b(x0 - 2, y0 - 1.6, -5, x1 + 2, y1 + 2, -2.4, 0.3), b(x0 + 0.2, y0 + 0.2, -19, x1 - 0.2, y1 - 0.2, 9, 0)
    e.pon(np.maximum(np.maximum(fuera, corte(-0.2) * 0.7), -np.maximum(dentro, corte(-3.8) * 0.7)), "acero")
    e.pon(np.maximum(np.maximum(b(x0 - 0.6, y0 - 0.6, -5.6, x1 + 0.6, y1 + 0.6, -4.4, 0.2), corte(-1.9) * 0.7), -np.maximum(dentro, corte(-3.8) * 0.7)), "oro")
    bordes = [(s * 20.1, h) for s in (-1, 1) for h in np.linspace(19.4, 45, 7)] + [(u, h) for h in (14.9, 49.2) for u in np.linspace(-15.5, 15.5, 9)]
    for n, (u, v) in enumerate(bordes):
        e.pon(e.bola((u, v, -5), 0.85), "par" if n % 2 else "impar")
    # La torre de lanzamiento, de hierro, al lado del cohete.
    tx, ty = 4.9, 18.2
    for u in (-1.1, 1.1):
        for w in (-2.6, -0.6):
            e.pon(b(tx + u - 0.35, y0, w - 0.35, tx + u + 0.35, 30.4, w + 0.35, 0), "hierro")
    for n in range(6):
        h = ty + n * 2.4
        e.pon(b(tx - 1.4, h - 0.3, -2.9, tx + 1.4, h + 0.3, -0.3, 0), "hierro")
    e.pon(b(1.4, 27.2, -2, tx, 28, -1.2, 0), "acero")
    e.pon(b(-6, y0, -3.2, 6, 17.4, 1.6, 0), "hormigon")
    e.pon(b(-6.2, 17.2, -3.4, 6.2, 18.2, 1.6, 0), "aviso")
    # La Luna, en relieve.
    e.pon(e.bola((0, 44.4, 1.6), (3.9, 3.9, 2.4)), "luna")
    for a, c, q in ((-1.4, 1.1, 0.9), (1.5, 1.5, 0.6), (1.6, -1, 0.95), (-0.8, -1.8, 0.7)):
        e.tinta(e.bola((a, 44.4 + c, -0.3), (q, q, 2)), "crater")
    # El mando: la pantalla, el botón de cobrar con su cerco de aviso y unas luces.
    e.pon(b(-20.6, 7.2, -6, 20.6, 14, -2, 0.4), "marino")
    e.quita(b(-7.6, 8.3, -9, 19, 13.1, -5.4, 0))
    e.pon(marco(e, -8.4, 7.5, -6.7, 19.8, 13.9, -5, 0.8, 0.3), "acero")
    e.pon(b(-7.6, 8.3, -5.8, 19, 13.1, -5, 0), "negro")
    e.pon(e.disco((-14.2, 10.6, -6), 4, 0.5, 0.2, giro(x=-90)), "aviso")
    for n, h in enumerate((8.6, 10.6, 12.6)):
        e.pon(e.bola((-19.2, h, -6), 0.62), ("par", "impar", "par")[n])
        e.pon(e.bola((-9.5, h, -6), 0.5), ("impar", "par", "impar")[n])
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    # Los impulsores, a los lados, con su morro, sus abrazaderas y el fuego entre el humo.
    for s in (-1, 1):
        cx, cz = s * 23.4, -1.4
        e.pon(perfil(e, cx, cz, ((8.5, 3.5), (44, 3.5))), "casco")
        e.pon(perfil(e, cx, cz, ((43.6, 3.5), (47, 3.2), (50, 2.5), (52.6, 1.5), (54.4, 0.6))), "rojo")
        e.pon(e.bola((cx, 54.8, cz), 0.9), "oro")
        for h in (9, 43.4):
            e.pon(e.disco((cx, h, cz), 3.9, 0.6, 0.2), "oro")
        e.pon(perfil(e, cx, cz, ((4.6, 3.3), (8.6, 2))), "acero")
        e.pon(perfil(e, cx, cz, ((0, 2.6), (2.6, 3.3), (5.4, 2.3))), "fuego")
        for h in (25.5, 35):
            e.pon(b(min(s * 18, s * 23.4), h - 0.8, -3.2, max(s * 18, s * 23.4), h + 0.8, 1, 0.2), "acero")
            e.pon(e.disco((cx, h, cz), 3.8, 0.7, 0.2), "acero")
        # El humo sale por debajo y se extiende hacia los lados.
        for a, h, w, r_ in ((20.4, 1, -5.4, 2.5), (24, 0.6, -6.6, 2.3), (26.2, 1.4, -4, 1.9), (26, 1.2, 1.6, 2.3), (17.6, 0.6, -8, 1.8), (21.4, 0.4, -8.6, 1.7), (26.4, 3.4, -0.8, 1.5)):
            e.pon(e.bola((s * a, h, w), (r_, r_ * 0.86, r_)), "humo", 0.6)
    # El rótulo, en arco, con estrellas y bombillas.
    arco_ = np.hypot(x, y - 8) - 51
    tabla_ = lambda m, a, z0, z1: np.maximum.reduce([arco_ + m, np.abs(x) - a, 50 + m - y, z0 - z, z - z1])
    e.pon(tabla_(0, 19.6, -4, 4), "oro")
    e.quita(tabla_(1.2, 18.4, -9, -3.2))
    e.tinta(tabla_(1, 18.6, -3.4, -2), "granate")
    for n, u in enumerate(np.linspace(-18.6, 18.6, 13)):
        e.pon(e.bola((u, 8 + math.sqrt(51 ** 2 - u * u) - 0.4, -4), 0.8), "par" if n % 2 else "impar")
        e.pon(e.bola((u, 50.5, -4.1), 0.7), "impar" if n % 2 else "par")
    e.d = np.maximum(e.d, 0.02 - y)
    pal = dict(hormigon=estilos.bloque(estilos._grano(3, (150, 154, 168), 0.1)), aviso=dict(c=(255, 255, 255), dibujo=aviso, brillo=0.2), chapa=chapa(), acero=ACERO, oro=ORO, hierro=dict(c=(206, 56, 50), brillo=0.3), luna=dict(c=(238, 236, 222), luz=True),
               crater=dict(c=(198, 194, 184), luz=True), marino=MARINO, negro=NEGRO, casco=dict(c=(255, 255, 255), dibujo=casco, brillo=0.45, fino=18), rojo=dict(c=(214, 44, 48), brillo=0.6), fuego=dict(c=(255, 168, 40), luz=True), humo=HUMO, granate=GRANATE)
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    s = Liso(3)
    with s.en(escala=e.k):
        boton(s, -14.2, 10.6, dict(c=(226, 44, 46), brillo=0.9))
    fondo, nubes, suelo = cielo()
    for clave, z_ in (("f", 1.55), ("v", 0.4), ("w", -0.8)):
        l.append(cartel(e, clave, z_, x0, y0, x1, y1))
    l.append(cartel(e, "k", -2.3, x0 + 0.4, y0, x0 + 8.8, y1))
    l.append(cartel(e, "r", -3.9, -16, 51.2, 16, 56.7))
    l.append(cartel(e, "p", -7.7, -14.4, 1.4, 14.4, 5))
    guardar("casino/cohete", l, {"t": ims, "b": con_liso(l, s, e.k, "b"), "f": fondo, "v": nubes, "w": suelo, "k": escala_cohete(), "r": rotulo("EL COHETE", 544, 93, 88), "p": placa("cohete", 480, 60, (92, 18, 30))})


def cohete_remate():
    """Encima, la Luna de verdad: una gallina astronauta que ha llegado la primera y su bandera."""
    e = Escultura(((-15, 0, -8), (15, 23, 8)), 0.5)
    b = estilos._b(e)
    x, y, z = (e.p[..., k] for k in range(3))
    e.pon(np.maximum(e.bola((0, -5, 1), (14.4, 11.6, 8.4)), 0.02 - y), "luna")
    for a, h, w, r_ in ((-8.6, 2.6, -4.6, 2), (4.4, 1.6, -6.4, 1.7), (9.6, 2.4, -2.6, 1.5), (-3.6, 4.6, -4.2, 1.3), (-12, 0.8, -2, 1.2)):
        e.quita(e.bola((a, h, w), (r_, r_ * 0.8, r_)), 0.6)
        e.tinta(e.bola((a, h, w), (r_ + 0.3, r_ + 0.1, r_ + 0.3)), "crater")
    # La gallina: cuerpo, patas, alas, mochila y casco abierto por delante.
    g = -2
    e.pon(b(g - 3, 8, -3, g + 3, 13.6, 3.4), "traje")
    e.pon(b(g - 2, 9.6, 3, g + 2, 13.6, 5), "acero")
    for s in (-1, 1):
        e.pon(b(g + s * 1.6 - 0.6, 5.4, -0.6, g + s * 1.6 + 0.6, 8.4, 0.6), "pata")
        e.pon(b(g + s * 1.6 - 1.2, 5, -2, g + s * 1.6 + 1.2, 6, 0.8), "pata")
    e.pon(e.bloque((g - 3.7, 11, 0), (0.7, 2.2, 2.2), 0, giro(z=14)), "traje")
    e.pon(e.bloque((g + 4.3, 12.4, -0.6), (2, 0.8, 1.6), 0, giro(z=-28)), "traje")
    e.pon(b(g - 3, 10, -3.2, g + 3, 11, 3.6), "rojo")
    e.pon(b(g - 4, 13.2, -4.6, g + 4, 21.2, 3.4, 0.9), "traje")
    e.quita(b(g - 3, 14.2, -9, g + 3, 20.2, -1, 0.3))
    e.pon(np.maximum(b(g - 3.6, 13.6, -5, g + 3.6, 20.8, -4, 0.4), -b(g - 2.8, 14.4, -9, g + 2.8, 20, 9, 0.2)), "oro")
    e.pon(b(g - 2, 14.2, -3.4, g + 2, 19.8, 0), "pluma")
    e.pon(b(g - 1.8, 15.6, -5.6, g + 1.8, 17.2, -3), "pico")
    e.pon(b(g - 0.8, 14.2, -4.8, g + 0.8, 15.7, -3.2), "rojo")
    for s in (-1, 1):
        e.pon(b(g + s * 1.5 - 0.5, 17.6, -3.8, g + s * 1.5 + 0.5, 18.8, -3), "ojo")
    # La bandera.
    e.pon(b(6.1, 4, -1, 6.9, 20.6, -0.2), "acero")
    e.pon(e.bola((6.5, 21, -0.6), 0.8), "oro")
    onda = 0.7 * np.sin((x - 6.5) * 0.9)
    e.pon(np.maximum.reduce([6.9 - x, x - 14, 14.4 - y, y - 20.2, np.abs(z + 0.6 - onda) - 0.5]), "rojo")
    corona = np.minimum.reduce([b(8.4, 15.8, -4, 12.6, 16.8, 4), *(b(u - 0.5, 16.6, -4, u + 0.5, 18.6, 4) for u in (8.9, 10.5, 12.1))])
    e.tinta(np.maximum(corona, 6.9 - x), "oro")
    remata("cohete", e, dict(luna=estilos.bloque(estilos._grano(51, (226, 224, 214), 0.1)), crater=estilos.bloque(estilos._grano(52, (182, 180, 176), 0.1)), traje=dict(c=(244, 244, 246), brillo=0.3), acero=ACERO, pata=dict(c=(240, 170, 50)),
                   rojo=dict(c=(214, 44, 48), brillo=0.3), oro=ORO, pluma=estilos.bloque(estilos._grano(53, (250, 250, 250), 0.05)), pico=dict(c=(246, 176, 46)), ojo=dict(c=(20, 20, 28))))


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


def estandarte(creeper):
    """El que cuelga de cada torre: a un lado, la esmeralda que se busca; al otro, el creeper que se evita."""
    tela, filo = ((120, 24, 36), (240, 184, 70)) if creeper else ((20, 78, 58), (240, 184, 70))
    im = Image.new("RGB", (12, 24), tela)
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 11, 23), outline=filo)
    if creeper:
        d.rectangle((2, 7, 9, 14), fill=(86, 180, 80))
        for q in ((3, 9, 4, 10), (7, 9, 8, 10), (5, 11, 6, 13), (4, 12, 4, 14), (7, 12, 7, 14)):
            d.rectangle(q, fill=(16, 30, 18))
    else:
        d.polygon(((5, 5), (6, 5), (9, 8), (9, 13), (6, 16), (5, 16), (2, 13), (2, 8)), fill=(38, 168, 92))
        d.line((4, 8, 4, 13), fill=(150, 226, 178))
        d.line((7, 9, 7, 14), fill=(16, 104, 58))
    a = np.asarray(im).astype(float)
    return lambda x, y, P: a[np.clip(((y / 5 + 1) * 12).astype(int), 0, 23), np.clip(((x / 2.3 + 1) * 6).astype(int), 0, 11)]


def torre():
    """Un castillo sobre la roca, con el tesoro a la puerta. Encima va `torre_remate`."""
    e = Pieza("torre", ((-29, 0, -11), (29, 59.4, 16)))
    e.HUECOS = HUECOS
    b = e.caja
    izquierda, abajo, ancho, alto, cara, plantas, cofres = (java("MaquinaTorre", n)[0] for n in ("IZQUIERDA", "ABAJO", "ANCHO_COFRE", "ALTO_PLANTA", "CARA", "PLANTAS", "COFRES"))
    plantas, cofres, arriba = int(plantas), int(cofres), abajo + plantas * alto
    # La roca, con musgo por arriba, y la entrada de losas.
    for s in (-1, 1):
        for a, h, w, rx, ry, rz in ((21.6, 1, 0, 7, 8.4, 6.6), (26, 0, -2, 3.4, 5.4, 4.6), (20, 0, -5.4, 4.6, 4.8, 4), (25, 0, 3.4, 4, 7, 3.6)):
            e.pon(e.bola((s * a, h, w), (rx, ry, rz)), "roca")
            e.tinta(np.maximum(e.bola((s * a, h, w), (rx + 0.6, ry + 0.6, rz + 0.6)), h + ry * 0.68 - e.p[..., 1]), "musgo")
    e.pon(b(-17.6, 0, -7.4, 17.6, 6.2, 7, 0.4), "losa")
    e.pon(b(-18.2, 5.6, -7.2, 18.2, 7, 6, 0.3), "losa")
    e.pon(b(-17, 6.6, -3.6, 17, 51, 4.4, 0.3), "piedra")
    e.quita(b(-15.6, abajo - 0.2, -9, 15.2, arriba + 0.2, -1.6, 0))
    e.tinta(b(-16, abajo - 0.6, -3.2, 15.6, arriba + 0.6, -1, 0), "hondo")
    e.pon(marco(e, -16.6, abajo - 1.2, -4.6, 16.2, arriba + 1.2, -2.6, 1, 0.3), "oro")
    # El castillo, que da cuerpo a la máquina: se ve de lado, con su contrafuerte y una ventana con luz.
    e.pon(b(-17.6, 0, 6, 17.6, 7, HONDO, 0.4), "losa")
    e.pon(b(-17, 6.6, 4, 17, 54, HONDO - 0.4, 0.3), "piedra")
    for s in (-1, 1):
        e.pon(b(min(s * 16, s * 19), 0, 11.6, max(s * 16, s * 19), 44, HONDO - 0.2, 0.3), "losa")
        e.pon(b(min(s * 16, s * 17.6), 25, 6.2, max(s * 16, s * 17.6), 36, 11, 0.4), "losa")
        e.tinta(b(s * 17.6 - 1, 26.4, 7.4, s * 17.6 + 1, 34.6, 9.8, 0), "vela")
        for w in (5.6, 9.4, 13.2):
            e.pon(b(min(s * 15, s * 18), 53.6, w - 1.2, max(s * 15, s * 18), 57, w + 1.2, 0.2), "piedra")
    for n, h in enumerate(np.linspace(abajo + 1, arriba - 1, 10)):  # las bombillas del marco
        for u in (-16.1, 15.7):
            e.pon(e.bola((u, h, -4.6), 0.7), "par" if n % 2 else "impar")
    # El mando, como el portón de un castillo: tablones con flejes de hierro y clavos.
    e.pon(b(-17.6, 6.8, -6, 17.6, 13.6, -2, 0.5), "nogal")
    for u in (-16.6, 16.9):
        e.pon(b(u - 0.9, 6.9, -6.5, u + 0.9, 13.5, -4, 0.2), "hierro")
        for h in (8, 10.2, 12.4):
            e.pon(e.bola((u, h, -6.5), 0.5), "oro")
    e.pon(marco(e, -8.4, 7.3, -6.7, 16.6, 13.3, -5, 0.8, 0.3), "oro")
    e.pon(b(-7.6, 8.1, -6.2, 15.8, 12.5, -5, 0), "negro")
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    for n, u in enumerate(np.linspace(-15, 15, 6)):  # las almenas, por encima del rótulo
        e.pon(b(u - 1.7, 55, -2, u + 1.7, 59, 3, 0.2), "piedra")
        e.pon(b(u - 2, 58.4, -2.3, u + 2, 59.3, 3.3, 0.2), "losa")
    e.pon(b(-17, 50, -2, 17, 56.6, 3.4, 0.2), "piedra")
    e.pon(b(-15.6, 50, -3.8, 15.6, 56.4, -1, 0.5), "granate")
    e.pon(np.maximum(b(-16.4, 49.2, -4.4, 16.4, 57.2, -1, 0.5), -b(-14.8, 50.8, -9, 14.8, 55.6, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-15.6, 15.6, 13)):
        for h in (50, 56.4):
            e.pon(e.bola((u, h, -4.5), 0.66), "par" if n % 2 else "impar")
    q = estilos
    # El tesoro, derramado a los dos lados de la puerta.
    azar = np.random.default_rng(12)
    for s in (-1, 1):
        e.pon(e.bola((s * 19.6, 5.6, -6), (3.6, 2.8, 2.8)), "moneda")
        for _ in range(16):
            a, w = s * 19.6 + azar.normal(0, 1.9), -6.4 + azar.normal(0, 1.3)
            h = 5.6 + 2.6 * math.sqrt(max(0.05, 1 - ((a - s * 19.6) / 3.6) ** 2 - ((w + 6) / 2.8) ** 2))
            e.pon(e.disco((a, h, w), 0.95, 0.3, 0, giro(x=azar.uniform(-50, 30), z=azar.uniform(-40, 40))), "oro")
        for a, h, w in ((18.4, 8.2, -7), (21.4, 7.4, -7.6)):
            e.pon(np.abs(e.p[..., 0] - s * a) + np.abs(e.p[..., 1] - h) * 0.7 + np.abs(e.p[..., 2] - w) - 1.15, "esmeralda")
    # La hiedra que trepa por las torres.
    for s in (-1, 1):
        for n in range(64):
            v = (n % 32) / 31
            g = math.radians((58 if n < 32 else -50) + 16 * math.sin(v * 6) + azar.normal(0, 17 * (1.1 - v))) * s
            r_ = azar.uniform(0.6, 1.15) * (1.15 - 0.5 * v)
            e.pon(e.bola((s * 21.6 + 4 * math.sin(g), 6 + (25 if n < 32 else 14) * v, -4 * math.cos(g)), (r_, r_, 0.6)), "hiedra" if n % 3 else "hoja")
    pal = dict(losa=q.bloque(q._grano(21, (104, 106, 120), 0.12)), roca=q.bloque(q._grano(22, (112, 110, 116), 0.18)), musgo=q.bloque(q._grano(23, (92, 142, 62), 0.2)), hiedra=q.bloque(q._grano(24, (62, 124, 56), 0.28)), hoja=q.bloque(q._grano(26, (98, 160, 70), 0.2)), hierro=dict(c=(70, 72, 86), brillo=0.4, metal=0.5),
               moneda=q.bloque(q._grano(25, (232, 178, 56), 0.2)), esmeralda=dict(c=(44, 214, 110), brillo=0.9), oro=ORO, nogal=NOGAL, negro=NEGRO, granate=GRANATE, hondo=dict(c=(24, 22, 32)), vela=dict(c=(255, 206, 110), luz=True), piedra=q.bloque(q.ladrillo(3, (134, 136, 148), (92, 94, 106))))
    e.tallar({**pal, "par": ENCENDIDA, "impar": APAGADA})
    e.desde(range(-90, 91, 15))
    l, ims = con_bombillas(e, pal, (0, 24, 0))
    # Las dos torres de los lados, redondas, con su tejado y su bandera.
    s = Liso(2)
    with s.en(escala=e.k):
        boton(s, -12.8, 10.3, dict(c=(64, 184, 92), brillo=0.9))
        for u in (-1, 1):
            with s.en((u * 21.6, 0, 0)):
                s.tronco((0, 6, 0), (0, 41, 0), 4.1, 3.7, PIEDRA, 14, "", pinta=sillares())
                s.tronco((0, 40, 0), (0, 42.4, 0), 3.8, 4.9, PIEDRA, 14, "")
                s.tronco((0, 42.4, 0), (0, 45.4, 0), 4.9, 4.9, PIEDRA, 14, "b", pinta=lambda v, h: np.where((v * 14) % 1 < 0.5, 1.06, 0.72))
                s.tronco((0, 45.2, 0), (0, 47, 0), 3.5, 3.5, dict(c=(255, 206, 110), luz=True), 14, "", pinta=lambda v, h: np.where((v * 7) % 1 < 0.3, 0.3, 1.0))
                s.tronco((0, 46.9, 0), (0, 56.4, 0), 5.3, 0.3, dict(c=(168, 32, 46), brillo=0.3), 14, "a", pinta=lambda v, h: 1 - 0.2 * ((h * 8 + 0.5 * (np.floor(v * 28) % 2)) % 1 < 0.22))
                s.bolita((0, 56.6, 0), 0.7, dict(c=(240, 184, 70), metal=0.8, brillo=0.5))
                s.tronco((0, 56.6, 0), (0, 59.4, 0), 0.22, 0.22, dict(c=(240, 184, 70), metal=0.8, brillo=0.5), 6, "b")
                s.plancha([(0.2, 59.2), (u * 4.6, 58.4), (0.2, 57)], -0.1, 0.1, dict(c=(248, 184, 40)))
                s.cara((0, 35.4, -4.15), (-1, 0, 0), (0, -1, 0), 4.6, 10, dict(c=(255, 255, 255)), pinta=estandarte(u > 0))
                s.tronco((-2.9, 40.5, -4.3), (2.9, 40.5, -4.3), 0.32, 0.32, dict(c=(240, 184, 70), metal=0.8, brillo=0.5), 6, "ab")
                # La antorcha.
                s.tronco((0, 24, -4.2), (0, 27, -5.6), 0.4, 0.62, dict(c=(104, 70, 38)), 6, "")
                s.bolita((0, 28, -5.8), 1.1, dict(c=(255, 170, 50), luz=True))
                s.bolita((0, 29.3, -5.8), 0.62, dict(c=(255, 232, 140), luz=True))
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


def torre_remate():
    """Encima, el dragón que guarda el tesoro, con la esmeralda entre las garras."""
    e = Escultura(((-15, 0, -8), (15, 23, 8)), 0.5)
    b, q = estilos._b(e), estilos
    x, y, z = (e.p[..., k] for k in range(3))
    e.pon(np.maximum(e.bola((0, -0.6, 0), (12.4, 4, 6.6)), 0.02 - y), "moneda")
    azar = np.random.default_rng(5)
    for _ in range(34):
        a, w = azar.uniform(-10.5, 10.5), azar.uniform(-5.6, 2)
        e.pon(e.disco((a, -0.6 + 4 * math.sqrt(max(0.05, 1 - (a / 12.4) ** 2 - (w / 6.6) ** 2)), w), 1, 0.3, 0, giro(x=azar.uniform(-45, 25), z=azar.uniform(-35, 35))), "oro")
    # Las alas, abiertas, con sus varillas.
    for s in (-1, 1):
        u = s * x
        ala = np.maximum.reduce([2 - u, u - 14.6, y - (11.6 + 0.66 * (u - 2)), (8.2 + 0.24 * (u - 2) + 1.5 * np.abs(np.sin((u - 2) * 0.75))) - y, np.abs(z - 3.4 - 0.1 * u) - 0.6])
        e.pon(ala, "ala")
        for a0, h0, a1, h1 in ((2, 11.4, 14.4, 19.8), (3, 10.6, 14.4, 12.4), (3, 11, 11.6, 11)):
            e.pon(e.hueso((s * a0, h0, 3.2), (s * a1, h1, 3.2 + 0.1 * a1), 0.62, 0.4), "rojo")
        e.pon(e.bola((s * 14.3, 20, 4.5), 0.7), "cuerno")
    # El cuerpo, sentado, con la tripa clara.
    e.pon(b(-3.8, 2.6, -2.4, 3.8, 11.6, 4, 1.1), "rojo")
    e.tinta(b(-2.4, 2, -4, 2.4, 11, -1.6), "tripa")
    for s in (-1, 1):
        e.pon(b(s * 4.2 - 1.7, 2.6, -3.6, s * 4.2 + 1.7, 7, 2.6, 0.7), "rojo")
        e.pon(b(s * 4.3 - 1.8, 2.2, -5.4, s * 4.3 + 1.8, 4, -1.6, 0.4), "rojo")
        e.pon(e.hueso((s * 3.6, 9.4, -1.6), (s * 1.9, 6.4, -5), 1, 0.9), "rojo")
        for k in (-1, 0, 1):
            e.pon(b(s * 4.3 + k * 1.1 - 0.4, 2.2, -6.2, s * 4.3 + k * 1.1 + 0.4, 3.2, -5.2), "cuerno")
    e.pon(np.abs(x) * 1.0 + np.abs(y - 5.2) * 0.72 + np.abs(z + 5.8) - 2.5, "esmeralda")
    # La cola, que rodea el montón y acaba en punta.
    sitios = [(4, 3.4, 4), (8, 3.6, 3), (11, 3, 0.4), (11.4, 3, -2.6), (9.4, 3.2, -5)]
    for (p, r0), (o, r1) in zip(zip(sitios, (1.8, 1.5, 1.2, 1, 0.8)), zip(sitios[1:], (1.5, 1.2, 1, 0.8))):
        e.pon(e.hueso(p, o, r0, r1), "rojo")
    e.pon(np.abs(x - 8.4) * 0.8 + np.abs(y - 3.6) * 0.8 + np.abs(z + 5.8) - 1.7, "cuerno")
    # El cuello y la cabeza, con cuernos, cresta y dientes.
    e.pon(b(-2.2, 10.6, -2.6, 2.2, 14.4, 1.8, 0.5), "rojo")
    e.pon(b(-3.8, 13.4, -5, 3.8, 19.6, 2.2, 0.6), "rojo")
    e.pon(b(-2.7, 13.4, -7.9, 2.7, 16.6, -4.4, 0.4), "rojo")
    e.tinta(b(-3, 13, -9, 3, 14.3, -4.6), "tripa")
    for s in (-1, 1):
        e.pon(b(s * 2.3 - 0.35, 13.2, -7.8, s * 2.3 + 0.35, 14.3, -7.2), "diente")
        e.tinta(b(s * 1.4 - 0.5, 15.4, -9, s * 1.4 + 0.5, 16.2, -7.2), "negro")
        e.tinta(b(s * 2.3 - 1.05, 16.8, -6, s * 2.3 + 1.05, 18.6, -4.4), "ojo")
        e.tinta(b(s * 1.9 - 0.45, 16.8, -6, s * 1.9 + 0.45, 18.6, -4.4), "negro")
        e.pon(e.hueso((s * 2.6, 19, 0.6), (s * 4.4, 22.3, 2.6), 0.95, 0.35), "cuerno")
        e.pon(b(s * 4.3 - 0.6, 15.4, -0.6, s * 4.3 + 0.6, 17.6, 1.4), "ala")
    for h, w in ((20, -2), (19.8, 0.2), (17.6, 2.6), (14.8, 2.6), (11.8, 4.2), (8.6, 4.4)):
        e.pon(np.abs(x) * 1.6 + np.abs(y - h) * 0.9 + np.abs(z - w) * 0.9 - 1.4, "cuerno")
    escamas = lambda px, py, pz, g: np.where(((np.floor(py * 1.0) + np.floor((px + pz) * 1.0)) % 3 == 0), 0.86, 1.0) + 0.04 * np.sin(px * 3 + py * 5)
    remata("torre", e, dict(rojo=dict(c=(206, 48, 50), brillo=0.25, dibujo=escamas), ala=dict(c=(146, 26, 44), brillo=0.15), tripa=dict(c=(246, 206, 130), dibujo=lambda px, py, pz, g: np.where(np.floor(py) % 2 == 0, 0.86, 1.0)), cuerno=dict(c=(250, 236, 206), brillo=0.2),
                            diente=dict(c=(255, 255, 255)), negro=dict(c=(24, 18, 24)), ojo=dict(c=(255, 214, 60), luz=True), esmeralda=dict(c=(44, 214, 110), brillo=0.9), moneda=q.bloque(q._grano(25, (232, 178, 56), 0.2)), oro=ORO))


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

#: Los peluches, de menos a más premio, y el color de su tela.
PELUCHES = (("gallina", (250, 248, 242)), ("cerdo", (246, 164, 174)), ("creeper", (96, 196, 88)), ("enderman", (40, 36, 50)), ("dragon", (62, 54, 78)))


def fieltro(c, n, fuerza=0.06):
    """Tela de peluche: pelillos cortos, unos más claros que otros."""
    return dict(c=c, dibujo=lambda x, y, z, g: 1 + fuerza * (np.sin(x * 9.1 + n) * np.sin(y * 11.3 + z * 7.7 + 2 * n) + 0.6 * np.sin(x * 21 + y * 17 + z * 19)))


def remiendos(c):
    """La del creeper, con cuadros cosidos de otros verdes."""
    base = fieltro(c, 1)["dibujo"]

    def dibujo(x, y, z, g):
        q = np.sin(np.floor(x / 0.9) * 12.9 + np.floor(y / 0.9) * 78.2 + np.floor(z / 0.9) * 37.7) * 43758.5
        q -= np.floor(q)
        return base(x, y, z, g) * np.where(q > 0.72, 0.8, np.where(q < 0.18, 1.16, 1))

    return dict(c=c, dibujo=dibujo)


def telas(i):
    c = PELUCHES[i][1]
    osc = lambda k: tuple(min(255, v * k) for v in c)
    return dict(tela=remiendos(c) if i == 2 else fieltro(c, i), claro=fieltro((255, 206, 210), 1), oscuro=fieltro(osc(0.82), 2), pie=fieltro(osc(0.72), 2), planta=dict(c=(255, 214, 214) if i < 2 else osc(1.5)), ala=fieltro((232, 228, 218) if i == 0 else (150, 70, 190), 3),
                pata=fieltro((248, 168, 48), 2), pico=dict(c=(250, 172, 40), brillo=0.3), cresta=fieltro((222, 52, 54), 4), morro=fieltro((232, 126, 142), 2), hoyo=dict(c=(140, 56, 72) if i == 1 else (24, 18, 32)), rubor=dict(c=(255, 170, 170) if i == 0 else (250, 128, 146)),
                boton=dict(c=(30, 24, 32), brillo=0.25), blanco=dict(c=(255, 255, 255), luz=True), violeta=dict(c=(232, 120, 255), luz=True), pupila=dict(c=(150, 40, 214), luz=True), cuerno=dict(c=(206, 196, 186), brillo=0.3), panza=fieltro((150, 128, 176), 2), tierra=fieltro((134, 96, 66), 5, 0.12),
                hierba=fieltro((104, 178, 72), 6, 0.12), hilo=dict(c=osc(0.66 if i < 3 else 1.7)))


def cose(e, i):
    """Un peluche, sentado, con el centro de la cabeza en el origen: redondo, con su costura a pespunte y los ojos de botón."""
    b, h, p = e.bola, e.hueso, e.pon
    x, y, z = (e.p[..., k] for k in range(3))

    def ojos(u, v, w, r=0.62):
        for s in (-1, 1):
            p(b((s * u, v, w), (r, r * 1.15, r * 0.6)), "boton")
            e.tinta(b((s * u + 0.2, v + 0.3, w - r * 0.6), (0.26, 0.26, 0.4)), "blanco")

    def cuerpo(pies, tripa=None, brazos=True):
        p(b((0, -3.3, 0.3), (2, 1.9, 1.7)), "tela", 0.3)
        if tripa:
            e.tinta(b((0, -3.3, -1.2), (1.2, 1.25, 0.9)), tripa)
        for s in (-1, 1):
            p(b((s * 1.35, -4.7, -1), (0.95, 0.8, 1.25), giro(y=-s * 14)), pies)
            e.tinta(b((s * 1.55, -4.6, -2.3), (0.5, 0.45, 0.5)), "planta")
            if brazos:
                p(b((s * 2.05, -3, -0.7), (0.7, 1.25, 0.75), giro(z=s * 28)), "tela", 0.25)

    nombre = PELUCHES[i][0]
    if nombre == "gallina":
        p(b((0, 0, 0), (2.9, 2.7, 2.6)), "tela")
        cuerpo("pata", brazos=False)
        e.tinta(np.maximum(np.abs(x) - 0.13, np.where((y > 1.2) & (np.sin(z * 5 + y * 3) > -0.2), -1, 1)), "hilo")
        for s in (-1, 1):
            p(b((s * 2.1, -3.1, 0.1), (0.6, 1.3, 1.2), giro(z=s * 24)), "ala", 0.15)
            e.tinta(b((s * 2, -0.7, -2), (0.6, 0.42, 0.9)), "rubor")
        for w, r in ((-1, 0.75), (0.1, 0.95), (1.2, 0.75)):
            p(b((0, 2.9, w), (0.5, r, 0.72)), "cresta", 0.2)
        p(h((0, -0.35, -2.4), (0, -0.6, -3.7), 0.95, 0.25), "pico")
        p(b((0, -1.5, -2.5), (0.45, 0.7, 0.4)), "cresta")
        ojos(1.35, 0.45, -2.25)
    elif nombre == "cerdo":
        p(b((0, 0, 0), (3, 2.7, 2.6)), "tela")
        cuerpo("oscuro", "claro")
        e.tinta(np.maximum(np.abs(x) - 0.13, np.where((y > 1.2) & (np.sin(z * 5 + y * 3) > -0.2), -1, 1)), "hilo")
        p(b((0, -0.5, -2.5), (1.35, 1, 0.85)), "morro")
        for s in (-1, 1):
            e.tinta(b((s * 0.5, -0.5, -3.4), (0.26, 0.4, 0.4)), "hoyo")
            p(b((s * 2, 2.3, -0.5), (1, 1.15, 0.45), giro(z=-s * 32, x=-24)), "tela")
            e.tinta(b((s * 2, 2.2, -1), (0.6, 0.75, 0.35), giro(z=-s * 32, x=-24)), "morro")
            e.tinta(b((s * 2.1, -0.5, -2), (0.6, 0.42, 0.9)), "rubor")
        ojos(1.4, 0.75, -2.25)
    elif nombre == "creeper":
        p(e.bloque((0, 0, 0), (2.65, 2.5, 2.4), 0.95), "tela")
        p(e.bloque((0, -3.5, 0.3), (1.55, 1.9, 1.15), 0.6), "tela", 0.2)
        for s in (-1, 1):
            for w in (-1.2, 1.1):
                p(e.bloque((s * 1.15, -4.9, w), (0.85, 0.75, 0.9), 0.35), "pie")
            e.tinta(e.bloque((s * 1.15, 0.65, -2.5), (0.68, 0.68, 0.5), 0.12), "boton")
            e.tinta(e.bloque((s * 0.95, -1.35, -2.5), (0.38, 0.8, 0.5), 0.1), "boton")
            e.tinta(b((s * 1.15 + 0.25, 0.95, -2.6), (0.2, 0.2, 0.4)), "blanco")
        e.tinta(e.bloque((0, -0.85, -2.5), (0.62, 0.75, 0.5), 0.1), "boton")
    elif nombre == "enderman":
        p(e.bloque((0, 0.1, 0), (2.7, 2.35, 2.4), 1), "tela")
        p(b((0, -3.3, 0.3), (1.35, 1.9, 1.1)), "tela", 0.3)
        for s in (-1, 1):
            p(h((s * 1.5, -2.4, 0), (s * 2.5, -4.7, -1.2), 0.55, 0.5), "tela")
            p(h((s * 0.75, -4.3, -0.2), (s, -5, -2), 0.58, 0.6), "tela")
            e.tinta(e.bloque((s * 1.35, -0.1, -2.4), (1, 0.44, 0.6), 0.15), "violeta")
            e.tinta(e.bloque((s * 1.35, -0.1, -2.4), (0.36, 0.44, 0.7), 0.05), "pupila")
        # En las manos, su bloque de hierba.
        p(e.bloque((0, -3.9, -1.9), (1.15, 1, 0.95), 0.12), "tierra")
        e.tinta(e.bloque((0, -3.1, -1.9), (1.3, 0.35, 1.1), 0.05), "hierba")
    else:
        p(e.bloque((0, 0.2, 0.2), (2.65, 2.3, 2.2), 1.1), "tela")
        p(e.bloque((0, -0.85, -2.3), (1.6, 1, 1.2), 0.55), "tela", 0.35)
        cuerpo("tela", "panza")
        for s in (-1, 1):
            e.tinta(b((s * 0.7, -0.35, -3.4), (0.28, 0.24, 0.4)), "hoyo")
            p(h((s * 0.95, -1.6, -3), (s * 0.95, -2.2, -3.05), 0.28, 0.1), "blanco")
            p(h((s * 1.5, 2.1, 0.3), (s * 2.3, 4, 1), 0.62, 0.2), "cuerno")
            p(b((s * 1.5, 0.85, -1.9), (0.82, 0.72, 0.5), giro(z=s * 14)), "violeta")
            e.tinta(b((s * 1.4, 0.8, -2.45), (0.26, 0.6, 0.5)), "boton")
            e.tinta(b((s * 1.4 + 0.3, 1.15, -2.4), (0.2, 0.2, 0.4)), "blanco")
            p(h((s * 0.7, 1.75, -2), (s * 2.3, 2.25, -1.5), 0.3, 0.3), "tela", 0.2)
            u = s * x - 1.5
            p(np.maximum.reduce([np.abs(z - 1.1) - 0.25, -u, u - 2.9, y + 1.4 - 0.62 * u, 0.8 * u - y - 3.9 - 0.45 * np.abs(np.sin(u * 2.1))]), "ala")
            p(h((s * 1.5, -2.4, 1.1), (s * 4.3, 0.3, 1.1), 0.3, 0.22), "cuerno")
        for w, r in ((-0.6, 0.5), (0.5, 0.62), (1.6, 0.5)):
            p(h((0, 2.1, w), (0, 3.1, w + 0.35), r, 0.12), "ala")
    return e


@functools.lru_cache(None)
def peluche(i):
    """Las piezas y el dibujo de un peluche, con el centro de la cabeza en el del modelo."""
    e = cose(Escultura(((-6.5, -6, -5), (6.5, 6, 5)), 0.25), i).tallar(telas(i))
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (14, 60) for h in (-8, 6, 30) for a in np.radians((-120, -60, -25, 0, 25, 60, 120))])
    return e.elementos((0, 0, 0), justo=True)


def sienta(l, i, sitio, k, g=None, caras=("north", "east", "west", "up"), desde=-99):
    """Un peluche ya colocado en la máquina, con el mismo dibujo que los sueltos. @param k lo que se encoge @param desde la altura, en el peluche, por debajo de la que no se ve"""
    c = np.array(sitio, float) * k[0] + (8, 8 - 24, 8)
    for e in peluche(i)[0]:
        if next(iter(e["faces"])) not in caras or e["to"][1] - 8 < desde:
            continue
        a, b = ((np.array(e[n]) - 8) * k[0] * k[1] + c for n in ("from", "to"))
        q = {**e, "from": [round(float(v), 3) for v in a], "to": [round(float(v), 3) for v in b], "faces": {n: {**f, "texture": f"#m{i}"} for n, f in e["faces"].items()}}
        if g is not None:
            q["rotation"] = {"origin": [round(float(v), 3) for v in c], **vueltas(g)}
        l.append(q)


def rombos(w, h):
    """El papel de la pared de detrás, más claro arriba."""
    y, x = np.mgrid[0:h, 0:w]
    u, v = np.abs((x - w / 2) % 16 - 8), np.abs(y % 16 - 8)
    rombo = np.where((u + v == 8)[..., None], (196, 150, 74), np.where((u + v < 2)[..., None], (226, 180, 92), np.where((u + v < 8)[..., None], (52, 128, 122), (42, 110, 108))))
    luz = np.clip(1.25 - 0.75 * np.hypot((x - w / 2) / w * 1.3, (y - h * 0.2) / h * 1.1), 0.5, 1.15)[..., None]
    return Image.fromarray(np.dstack([np.clip(rombo * np.floor(luz * 9) / 9, 0, 255), np.full((h, w), 255)]).astype(np.uint8), "RGBA")


def caramelo(x, y, z, g):
    """Rayas que suben en espiral por un poste."""
    a = np.arctan2(x - np.sign(x) * 21.4, z - np.sign(z) * 4.4) / (2 * math.pi)
    return np.where((((a + y / 9) % 1) < 0.5)[:, None], np.array((210, 40, 50.)), np.array((250, 244, 230.)))


def damero(x, y, z, g):
    """El zócalo: granate, con una fila de cuadros claros."""
    u = np.where(np.abs(g).argmax(1) == 0, z, x)
    claro = (y > 0.9) & (y < 5.1) & ((np.floor(u / 2.1) + np.floor((y - 0.9) / 2.1)) % 2 == 0)
    return np.where(claro[:, None], np.array((248, 236, 208.)), np.array((150, 28, 42.)))


def garra():
    """Una caseta de feria: postes de caramelo, toldo a rayas, piscina de bolas y regalos a los lados. Encima va `garra_remate`."""
    e = Pieza("garra", ((-29.5, 0, -11), (29.5, 59.4, 16)))
    e.HUECOS = HUECOS
    x, y, z = (e.p[..., k] for k in range(3))
    b = e.caja
    primera, entre, suelo, riel, tolva, columnas = (java("MaquinaGarra", n)[0] for n in ("PRIMERA", "ENTRE", "SUELO", "RIEL", "TOLVA", "COLUMNAS"))
    e.pon(b(-22.6, 0, -7.4, 22.6, 6.2, 7, 0.6), "base")
    e.pon(b(-22.8, 5.8, -7, 22.8, 7.2, 6.6, 0.3), "oro")
    e.pon(b(-20.6, 6.6, -5, 20.6, 50, 5.6, 0.6), "verde")
    e.quita(b(-29, 20, -2.4, 29, 46.4, 2.6, 0))  # por los lados también se ve lo de dentro
    e.quita(b(-19, 17, -9, 19, 48.4, 4, 0))
    e.tinta(b(-19.4, 16.6, -3.6, 19.4, 48.8, 6, 0), "fondo")
    e.pon(marco(e, -20.4, 15.6, -5.8, 20.4, 49.8, -4.2, 1.4, 0.4), "oro")
    e.pon(b(-20.6, 6.8, -6, 20.6, 14, -2, 0.5), "verde")
    e.pon(marco(e, -8.4, 7.3, -6.7, 19.8, 13.7, -5, 0.8, 0.3), "oro")
    e.pon(b(-7.6, 8.1, -6.2, 19, 12.9, -5, 0), "negro")
    e.pon(marco(e, -15, 0.8, -8, 15, 5.6, -6.6, 0.6, 0.2), "oro")
    # La caseta, que da cuerpo a la máquina: se ve de lado, con su zócalo, un poste más y una estrella en cada lado.
    e.pon(b(-22.6, 0, 6, 22.6, 6.2, HONDO, 0.6), "base")
    e.pon(b(-22.8, 5.8, 5, 22.8, 7.2, HONDO - 0.2, 0.3), "oro")
    e.pon(b(-20.6, 6.6, 5, 20.6, 50, HONDO - 0.6, 0.6), "verde")
    e.pon(b(-21.6, 48.6, 4, 21.6, 51, HONDO - 0.2, 0.4), "granate")
    for s in (-1, 1):
        e.pon(np.maximum(np.hypot(x - s * 21.2, z - HONDO + 2.2) - 1.9, np.maximum(6.8 - y, y - 49)), "caramelo")
        e.pon(estrella(z - 8.6, y - 30, 3.6, np.abs(x - s * 20.6) - 0.9), "oro")
    # Los postes, de caramelo, con su bola dorada, y el marco de las ventanas de los lados.
    for s in (-1, 1):
        for w in (-4.4, 4.4):
            e.pon(np.maximum(np.hypot(x - s * 21.4, z - w) - 1.9, np.maximum(6.8 - y, y - 50)), "caramelo")
            for h in (7.6, 49.8):
                e.pon(e.disco((s * 21.4, h, w), 2.5, 0.8, 0.2), "oro")
            e.pon(e.bola((s * 21.4, 52, w), 2), "oro")
        for h in (19.4, 47):
            e.pon(b(s * 20.4 - 1, h - 0.8, -4, s * 20.4 + 1, h + 0.8, 4, 0.2), "oro")
    # El toldo: a rayas, con su caída en ondas por delante.
    cae = 46.6 + 1.3 * np.abs(((x + 30) / 3.4) % 1 - 0.5) * 2
    e.pon(np.maximum.reduce([np.abs(x) - 22.1, np.abs(y - (51.2 + 0.62 * (z + 4.2))) - 0.6, -9.6 - z, z + 4.2]), "toldo")
    e.pon(np.maximum.reduce([np.abs(x) - 22.1, np.abs(z + 9.5) - 0.5, cae - y, y - 48.3]), "toldo")
    for u in np.linspace(-20.4, 20.4, 13):
        e.pon(e.bola((u, 46.4, -9.6), 0.62), "par" if round((u + 20.4) / 3.4) % 2 else "impar")
    # La boca por la que cae el premio, a la izquierda de quien juega, con su tope de cristal.
    e.pon(b(-tolva - 3.2, 17, -4, -tolva + 3.2, 21.4, 4, 0.2), "granate")
    e.quita(b(-tolva - 2.5, 17, -3.3, -tolva + 2.5, 24, 3.4, 0))
    e.pon(b(-18, 50, -3.4, 18, 58.2, 3.4, 1), "granate")
    e.pon(np.maximum(b(-18.8, 49.6, -4, 18.8, 59, 4, 0.8), -b(-17.2, 51.2, -9, 17.2, 57.4, 9, 0.3)), "oro")
    for n, u in enumerate(np.linspace(-18, 18, 15)):
        e.pon(e.bola((u, 58.2, -4.1), 0.72), "par" if n % 2 else "impar")
    for n, h in enumerate(np.linspace(21.5, 44.5, 9)):
        for s in (-1, 1):
            e.pon(e.bola((s * 19.7, h, -5.9), 0.72), "par" if n % 2 else "impar")
    # La piscina de bolas, debajo de los peluches.
    azar = np.random.default_rng(31)
    for n in range(120):
        a = azar.uniform(-18.2, -tolva - 4.4)
        e.pon(e.bola((a, 17.4 + azar.uniform(0, 1.5), azar.uniform(-2.2, 2.6)), 1.15), f"bola{n % 4}")
    # Los regalos, a los dos lados.
    def regalo(cx, cz, lado, alto, h0, tela, cinta):
        e.pon(b(cx - lado, h0, cz - lado, cx + lado, h0 + alto, cz + lado, 0.3), tela)
        e.pon(b(cx - lado - 0.5, h0 + alto - 1.8, cz - lado - 0.5, cx + lado + 0.5, h0 + alto + 0.3, cz + lado + 0.5, 0.3), tela)
        for m_ in (b(cx - 0.9, h0, cz - 99, cx + 0.9, h0 + alto + 1, cz + 99), b(cx - 99, h0, cz - 0.9, cx + 99, h0 + alto + 1, cz + 0.9)):
            e.pon(np.maximum(b(cx - lado - 0.9, h0, cz - lado - 0.9, cx + lado + 0.9, h0 + alto + 0.7, cz + lado + 0.9, 0.2), m_), cinta)
        for v in (-1, 1):
            e.pon(e.bloque((cx + v * 1.5, h0 + alto + 1.5, cz), (1.4, 0.8, 0.7), 0.2, giro(z=v * 28)), cinta)
    regalo(-26, -4.4, 2.9, 7, 0, "menta", "rojo")
    regalo(-26, 2.6, 2.9, 11, 0, "crema", "oro")
    regalo(26, -2, 3, 9.6, 0, "rojo", "crema")
    pal = dict(base=dict(c=(255, 255, 255), dibujo=damero, brillo=0.4, fino=18), caramelo=dict(c=(255, 255, 255), dibujo=caramelo, brillo=0.5, fino=20), toldo=dict(c=(255, 255, 255), dibujo=lambda px, py, pz, g: np.where((np.floor((px + 30) / 3.4) % 2 == 0)[:, None], np.array((206, 40, 48.)), np.array((248, 240, 222.)))),
               menta=dict(c=(88, 196, 170), brillo=0.3), crema=dict(c=(248, 236, 208), brillo=0.3), rojo=dict(c=(214, 44, 52), brillo=0.4), bola0=dict(c=(238, 84, 84), brillo=0.5), bola1=dict(c=(252, 200, 64), brillo=0.5), bola2=dict(c=(84, 168, 232), brillo=0.5), bola3=dict(c=(120, 208, 120), brillo=0.5),
               oro=ORO, verde=dict(c=(22, 104, 84), brillo=0.4, fino=18), negro=NEGRO, granate=GRANATE, fondo=dict(c=(34, 78, 78), fino=10))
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
    for i in range(int(columnas)):  # en cada montón, uno sentado delante y otro asomado por detrás
        x = -(primera + entre * i)
        sienta(l, i, (x, suelo + 0.4, -1.5), (e.k, 0.92), giro(y=(7, -6, 5, -4, 6)[i]))
        sienta(l, i, (x + (1.1, -1, 1.2, -1.1, 0.6)[i], suelo + 4.5, 0.9), (e.k, 0.92), giro(y=(-9, 8, -7, 9, -5)[i], z=(8, -7, 9, -8, -5)[i]), desde=-2.6)
    for i, sitio, g in ((0, (26, 16.2, -2), -10), (1, (-26, 13.4, -4.6), 12)):  # dos que ya han salido, sentados en los regalos
        sienta(l, i, sitio, (e.k, 1.02), giro(y=g), ("north", "south", "east", "west", "up"))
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
    guardar("casino/garra", l, {"t": ims, "b": con_liso(l, s, e.k, "b"), "f": fondo, "k": im, "r": rotulo("LA GARRA", 544, 93, 88), "p": placa("garra", 480, 60, (92, 18, 30)), **{f"m{i}": f"calvoscraft:item/casino/peluche_{i}" for i in range(int(columnas))}})


def garra_remate():
    """Encima, la pinza dorada de verdad, que acaba de atrapar un cerdo de peluche."""
    e = Escultura(((-15, 0, -8), (15, 23, 8)), 0.5)
    b = estilos._b(e)
    x, y, z = (e.p[..., k] for k in range(3))
    # El cerdo, colgando: el mismo que se pesca, más grande.
    k, recto = 1.75, e.p
    e.p = (recto - np.array((0, 9.8, -0.6), np.float32)) / k
    cose(e, 1)
    e.p = recto
    e.d *= k
    # La pinza: la cabeza, con su anilla, y cuatro dedos que lo sujetan.
    e.pon(np.maximum(np.hypot(x, z) - np.interp(y, (16, 18.6, 20.4), (3.8, 3.4, 1.8)), np.maximum(16 - y, y - 20.4)), "oro")
    e.pon(e.disco((0, 17.2, 0), 4.1, 0.6, 0.2), "rojo")
    e.pon(e.aro((0, 21.4, 0), 1.3, 0.45, giro(x=90)), "acero")
    for g in (45, 135, 225, 315):
        c_, s_ = math.cos(math.radians(g)), math.sin(math.radians(g))
        codo, punta = (c_ * 7.6, 13, s_ * 7.2), (c_ * 5.6, 5.6, s_ * 5.2)
        e.pon(e.hueso((c_ * 2.6, 17.4, s_ * 2.6), codo, 0.95, 0.85), "acero")
        e.pon(e.hueso(codo, punta, 0.85, 0.5), "acero")
        e.pon(e.bola(codo, 1.25), "oro")
    # Estrellas a los lados, de cartón dorado.
    for s in (-1, 1):
        for cx, cy, r in ((11, 5.4, 3.4), (7.6, 0.9, 1.5)) if s > 0 else ((11, 5.4, 3.4), (7.8, 0.9, 1.5)):
            a = np.arctan2(x - s * cx, y - cy)
            pico = np.abs(((a / (2 * math.pi) * 5) % 1) - 0.5) * 2
            e.pon(np.maximum((np.hypot(x - s * cx, y - cy) - r * (0.52 + 0.48 * pico)) * 0.7, np.abs(z - 0.4) - 0.8), "estrella")
        e.pon(b(s * 11 - 0.4, 0.02, 0, s * 11 + 0.4, 3, 0.8), "acero")
    suyas = {n: {**q, "dibujo": lambda x, y, z, g, d=q["dibujo"]: d(x / k, y / k, z / k, g)} if "dibujo" in q else q for n, q in telas(1).items()}
    remata("garra", e, dict(suyas, oro=ORO, rojo=dict(c=(206, 40, 48), brillo=0.4), acero=ACERO, estrella=dict(c=(255, 206, 76), brillo=0.4, luz=True)))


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
    for i in range(len(PELUCHES)):
        l, im = peluche(i)
        guardar(f"casino/peluche_{i}", l, {"t": im})


TODAS = {"cohete": (cohete, cohete_remate, nave), "torre": (torre, torre_remate, torre_sueltas), "garra": (garra, garra_remate, garra_sueltas)}

if __name__ == "__main__":
    with ProcessPoolExecutor(4) as turno:
        for q in [turno.submit(f) for n in sys.argv[1:] or TODAS for f in TODAS[n]]:
            q.result()
