#!/usr/bin/env python3
"""Ivy de obras: su modelo del juego con casco, chaleco reflectante y un mazo. Es la que avisa de las actualizaciones (juego/Reinicio.java).

Saca el retrato de los avisos (herramientas/retrato_ivy_obras.png) y los dibujos de la pantalla de espera (cliente/EsperaPropia.java): sus posturas, la isla y las piezas de lo que construye.
"""
import json
import math

import numpy as np
from PIL import Image

from retrato_ivy import RAIZ, RES, Foto, giro

AMARILLO, NARANJA, PLATA, LIMA = (255, 200, 40), (255, 122, 38), (226, 234, 244), (236, 244, 120)
HIERRO, MANGO, NEGRO = (112, 122, 142), (150, 98, 54), (34, 38, 52)
PIXEL = 0.9375  # lo que mide un píxel de la piel
HOMBRO = np.array([4.6875, 20.625, 0.0])
CARAS = ("north", "south", "east", "west", "up", "down")


def textura(color, ancho, alto, semilla, dibujo=None):
    """Píxeles como los de la piel: cada uno con un tono algo distinto, con luz arriba a la izquierda."""
    azar = np.random.default_rng(semilla)
    im = np.zeros((alto, ancho, 4))
    for j in range(alto):
        for i in range(ancho):
            c = dibujo(i, j) if dibujo else color
            luz = 1 + 0.07 * (1 - (i + j) / max(1, ancho + alto - 2)) + azar.uniform(-0.025, 0.025)
            im[j, i] = (*np.clip(np.array(c) * luz, 0, 255), 255)
    return im


def caja(foto, a, b, color, dibujo=None, caras=CARAS, pixel=PIXEL):
    a, b = np.array(a, float), np.array(b, float)
    w, h, d = (max(1, round(q / pixel)) for q in b - a)
    for k, cara in enumerate(caras):
        an, al = (d, h) if cara in ("east", "west") else (w, d) if cara in ("up", "down") else (w, h)
        foto.cara(cara, a, b, textura(color, an, al, k + round(10 * abs(a).sum()), (lambda i, j, c=cara, an=an, al=al: dibujo(c, i, j, an, al)) if dibujo else None), (0, 0, 1, 1))


def casco(foto):
    osc = tuple(round(c * 0.88) for c in AMARILLO)
    claro = (255, 222, 104)
    caja(foto, (-4.75, 27.55, -4.75), (4.75, 28.35, 4.75), osc)
    caja(foto, (-4.1, 27.55, -6.6), (4.1, 28.25, -4.7), osc)  # la visera
    caja(foto, (-4.55, 28.35, -4.55), (4.55, 30.65, 4.55), AMARILLO)
    caja(foto, (-3.95, 30.65, -3.95), (3.95, 31.5, 3.95), AMARILLO)
    caja(foto, (-2.9, 31.5, -2.9), (2.9, 32.2, 2.9), AMARILLO)
    # Los tres nervios
    for x, ancho in ((0, 0.75), (2.35, 0.4), (-2.35, 0.4)):
        alto = 32.75 if x == 0 else 32.05
        caja(foto, (x - ancho, 28.35, -4.95), (x + ancho, 30.7, 4.95), claro)
        caja(foto, (x - ancho, 30.7, -4.3), (x + ancho, 31.8 if x == 0 else 31.75, 4.3), claro)
        if x == 0:
            caja(foto, (x - ancho, 31.8, -3.2), (x + ancho, alto, 3.2), claro)


def chaleco(foto):
    def tela(cara, i, j, an, al):
        return LIMA if j in (3, 5, al - 5, al - 3) else PLATA if j in (4, al - 4) else NARANJA
    for x0, x1 in ((1.05, 4.15), (-4.15, -1.05)):
        caja(foto, (x0, 10.9, -2.5), (x1, 22.55, -2.05), NARANJA, tela)
        caja(foto, (x0, 10.9, 2.05), (x1, 22.55, 2.5), NARANJA, tela)
        caja(foto, (x0, 22.45, -2.5), (x1, 22.95, 2.5), NARANJA)
    caja(foto, (-1.05, 10.9, 2.05), (1.05, 21.6, 2.5), NARANJA, tela)
    for x0, x1 in ((3.95, 4.4), (-4.4, -3.95)):
        caja(foto, (x0, 10.9, -2.5), (x1, 18.2, 2.5), NARANJA, tela)


def mazo(foto, mano, gira, mueve=0):
    """Con el mango a lo largo de x desde la mano."""
    foto.postura = (gira, mano, mueve)
    x, y, z = mano
    caja(foto, (x - 2.2, y - 0.45, z - 0.45), (x + 8.2, y + 0.45, z + 0.45), MANGO)
    caja(foto, (x + 5.6, y - 3.1, z - 1.7), (x + 9.0, y + 3.1, z + 1.7), HIERRO)
    for s in (-1, 1):
        caja(foto, (x + 5.35, y + s * 2.75 - 0.55, z - 1.95), (x + 9.25, y + s * 2.75 + 0.55, z + 1.95), (164, 174, 194))


def pieza(foto, nombre, ejes):
    foto.modelo(f"ivy/{nombre}", np.array(ejes["cabeza" if nombre.startswith("cabeza") else nombre]) - 8)


def figura(lado, alto, corte, brazo=138, mango=100, cara="contenta", vuelta=-18, cabeceo=6, ladea=0.0, piernas=False, otro=-8, ojos=0):
    """@param brazo cuánto lo levanta hacia fuera, en grados  @param mango hacia dónde apunta el mazo: 0, hacia fuera; 90, hacia arriba  @param otro el brazo libre"""
    ejes = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ivy.json").read_text())
    foto = Foto(lado, alto, corte, math.radians(vuelta), math.radians(cabeceo))
    foto.ojos = ojos
    for p in ("pierna_derecha", "pierna_izquierda") if piernas else ():
        pieza(foto, p, ejes)
    pieza(foto, "torso", ejes)
    chaleco(foto)
    foto.postura = (giro("z", math.radians(otro)), HOMBRO * (-1, 1, 1), 0)
    pieza(foto, "brazo_izquierdo", ejes)
    levanta = giro("z", math.radians(brazo))
    foto.postura = (levanta, HOMBRO, 0)
    pieza(foto, "brazo_derecho", ejes)
    mano = levanta @ np.array([0.45, -10.0, 0.0]) + HOMBRO
    mazo(foto, mano, giro("z", math.radians(mango)))
    foto.postura = (giro("z", math.radians(ladea)), np.array([0, 22.5, 0]), 0)
    pieza(foto, f"cabeza_{cara}", ejes)
    casco(foto)
    foto.postura = None
    return foto


#: Las posturas: cuánto levanta el brazo, hacia dónde apunta el mazo, cuánto ladea la cabeza, la cara, si cierra los ojos y el otro brazo. Cuándo sale cada una, en EsperaPropia.java.
POSTURAS = [
    (138, 104, 3, "contenta", 0, -8), (138, 104, 3, "contenta", 1, -8), (146, 116, 5, "contenta", 0, -12), (126, 88, 2, "contenta", 0, -9), (102, 44, -1, "contenta", 0, -6),
    (78, 0, -4, "feliz", 0, -4), (83, 9, -3, "feliz", 0, -5), (98, 38, -1, "contenta", 0, -6), (122, 80, 2, "contenta", 0, -8),
    (150, 98, 4, "feliz", 0, -150), (162, 104, -4, "feliz", 0, -162),
]
#: La isla: el lado de una pieza, dónde está la hierba, hasta dónde llega hacia Ivy, sus medidas, en lados, y el centro de la obra. Entre la obra y el borde golpea el mazo.
PIEZA, SUELO, BORDE, LARGO, FONDO, CENTRO = 3.3, 14.6, 14.2, 10.6, 4.6, 36.4
CAMARA = {"vuelta": math.radians(-14), "cabeceo": math.radians(-10)}
LADO = 106


def isla(foto):
    hierba, tierra = (108, 186, 74), (134, 94, 62)
    largo, fondo = LARGO * PIEZA, FONDO * PIEZA

    def lados(cara, i, j, an, al):
        if cara == "up":
            return hierba if (i * i * 7 + j * j * 5 + i * j) % 11 > 2 else (132, 208, 92)
        return hierba if j < 2 + (i * 5 % 3 == 0) else ((146, 104, 70), (146, 104, 70), (134, 94, 62), (122, 84, 56), (160, 118, 82))[(i * 31 + j * 17 + i * j * 7 + len(cara)) % 11 % 5]
    # Flota: cada capa, más estrecha que la de arriba.
    for n, (mengua, arriba, alto) in enumerate(((0, 0, 4.7), (2.6, 4.7, 2.8), (6.2, 7.5, 2.4), (9.6, 9.9, 1.4))):
        a, b = (BORDE + mengua * .7, SUELO - arriba - alto, -fondo / 2 + mengua * .35), (BORDE + largo - mengua, SUELO - arriba, fondo / 2 - mengua * .35)
        caja(foto, a, b, tierra, lados if n == 0 else lambda c, i, j, an, al: lados("x" * (i % 3), i, j + 9, an, al))


def _ladrillo(a, b, junta):
    return lambda c, i, j, an, al: junta if j % 4 == 3 or (i + (j // 4) * 4) % 8 == 7 else a if (i // 4 + j // 4) % 2 else b


def _tablas(a, b, junta):
    return lambda c, i, j, an, al: junta if j % 4 == 3 else a if (i * 3 + j // 4 * 5) % 7 else b


def _ventana(pared, marco, cristal=(140, 208, 240)):
    def d(c, i, j, an, al):
        if c not in ("north", "south", "east", "west"):
            return pared(c, i, j, an, al)
        u, v = i * 8 // an, j * 8 // al
        if 1 < u < 6 and 1 < v < 6:
            return (226, 246, 255) if u + v in (5, 6) else cristal
        return marco if 0 < u < 7 and 0 < v < 7 else pared(c, i, j, an, al)
    return d


LISO = lambda *cs: lambda c, i, j, an, al: cs[(i * 5 + j * 3) % len(cs)]
MADERA = _tablas((206, 160, 98), (192, 146, 86), (160, 116, 66))
PIEDRA = _ladrillo((164, 170, 184), (150, 156, 172), (120, 126, 144))
TEJA = _ladrillo((226, 92, 76), (208, 76, 64), (168, 56, 50))
BLANCO = _ladrillo((240, 244, 250), (232, 237, 246), (206, 214, 230))
ROJO = LISO((232, 84, 72), (222, 74, 64), (236, 94, 82))
#: Cada pieza: sus cajas, de 0 a 1 en cada eje (x crece hacia la izquierda de la imagen), con su dibujo.
PIEZAS = {
    "m": [((0, 0, 0), (1, 1, 1), MADERA)],
    "v": [((0, 0, 0), (1, 1, 1), _ventana(MADERA, (120, 80, 44)))],
    "t": [((0, 0, 0), (1, 1, 1), _tablas((134, 92, 54), (122, 82, 48), (98, 64, 38)))],
    "p": [((0, 0, 0), (1, 1, 1), PIEDRA)],
    "w": [((0, 0, 0), (1, 1, 1), _ventana(PIEDRA, (96, 102, 122), (255, 214, 110)))],
    "o": [((0, 0, 0), (1, 1, 1), lambda c, i, j, an, al: (255, 212, 90) if (i, j) == (an * 6 // 8, al // 2) else (104, 68, 40) if i in (0, an - 1) or j == 0 else (150, 98, 54) if i % 3 else (132, 84, 46))],
    "r": [((0, 0, 0), (1, 1, 1), TEJA)],
    "d": [((0, 0, 0), (1, .5, 1), TEJA), ((0, .5, 0), (.5, 1, 1), TEJA)],
    "i": [((0, 0, 0), (1, .5, 1), TEJA), ((.5, .5, 0), (1, 1, 1), TEJA)],
    "a": [((0, 0, 0), (1, .5, 1), PIEDRA), ((.2, .5, .2), (.8, 1, .8), PIEDRA)],
    "f": [((.44, 0, .44), (.56, 1.9, .56), LISO((150, 98, 54))), ((.56, 1.05, .46), (1.5, 1.85, .54), LISO((255, 200, 40), (255, 212, 80)))],
    "b": [((0, 0, 0), (1, 1, 1), BLANCO)],
    "e": [((0, 0, 0), (1, 1, 1), _ventana(BLANCO, (70, 92, 140)))],
    "R": [((0, 0, 0), (1, 1, 1), ROJO)],
    "D": [((0, 0, 0), (1, .5, 1), ROJO), ((0, .5, 0), (.5, 1, 1), ROJO)],
    "I": [((0, 0, 0), (1, .5, 1), ROJO), ((.5, .5, 0), (1, 1, 1), ROJO)],
    "n": [((.12, 0, .12), (.88, .5, .88), ROJO), ((.3, .5, .3), (.7, 1, .7), ROJO)],
    "g": [((.14, .25, .14), (.86, 1, .86), LISO((88, 96, 120), (76, 84, 106)))],
}
#: Lo que construye: por capas, de abajo arriba; en cada una, las filas de atrás adelante y cada fila de izquierda a derecha.
OBRAS = {
    "casa": ["tmvmvmt/m     m/m     m/tvmomvt", "tmmmmmt/m     m/m     m/tvmvmvt", "drrrrri/drrrrri/drrrrri/dmmmmmi", " drrri / drrri / drrri / dmvmi ", "  dri  /  drip /  dri  /  dri  "],
    "torre": ["ppppp/p   p/p   p/ppopp", "pwpwp/p   p/p   p/pwpwp", "ppppp/p   p/p   p/ppppp", "pwpwp/p   p/p   p/pwpwp", "a a a/     /a   a/a a a", "     /  f  /     /     "],
    "cohete": [" D I /  g  / D I ", "  b  / bbb /  b  ", "  b  / bbb /  e  ", "  R  / RRR /  R  ", "  b  / bbb /  e  ", "     /  n  /     "],
}


def pieza_obra(foto, nombre, x, y, z):
    for a, b, dibujo in PIEZAS[nombre]:
        # La x del dibujo crece hacia la izquierda de la imagen, como la del modelo.
        caja(foto, [o + q * PIEZA for o, q in zip((x, y, z), a)], [o + q * PIEZA for o, q in zip((x, y, z), b)], None, dibujo, pixel=PIEZA / 8)


def colocar():
    """Dónde va cada pieza de cada obra, en lados, y en qué orden se pone. Sin las que no se verían nunca."""
    todas = {}
    for obra, capas in OBRAS.items():
        filas = [c.split("/") for c in capas]
        ancho, fondo = max(len(f) for c in filas for f in c), len(filas[0])
        hay = {(i, k, j): q for k, c in enumerate(filas) for j, f in enumerate(c) for i, q in enumerate(f) if q != " "}
        lisas = {s for s, q in hay.items() if PIEZAS[q][0][1] == (1, 1, 1)}
        puestas = []
        for (i, k, j), q in sorted(hay.items(), key=lambda e: (e[0][1], e[0][2], e[0][0])):
            if {(i + 1, k, j), (i, k, j + 1), (i, k + 1, j)} <= lisas:
                continue
            # i crece hacia la derecha de la imagen, y j, hacia quien mira: al revés que la x y la z del modelo.
            puestas.append((q, CENTRO / PIEZA + ancho / 2 - i - 1, SUELO / PIEZA + k, fondo / 2 - j - 1))
        todas[obra] = puestas
    return todas


def espera(alto):
    """Los dibujos de la pantalla de espera, todos a la misma escala. Devuelve sus imágenes y, aparte, dónde va cada cosa."""
    lado = round(alto * LADO / 34)
    px = lado / LADO
    imagenes, sitios = {}, {}

    def revelar(foto, nombre):
        # Foto apoya lo más bajo en el borde: se devuelve también dónde queda el origen del modelo.
        im = foto.revelar()
        fondo = float(np.concatenate(foto.puntos)[:, 1].min())
        caja_ = im.getbbox()
        imagenes[nombre] = im.crop(caja_)
        sitios[nombre] = (caja_[0] - lado / 2, caja_[1] - lado - fondo * px)  # respecto al origen
    for n, (brazo, mango, ladea, gesto, ojos, otro) in enumerate(POSTURAS):
        revelar(figura(lado, LADO, -99, brazo, mango, gesto, vuelta=-14, cabeceo=-10, ladea=ladea, piernas=True, otro=otro, ojos=ojos), f"ivy_{n}")
    foto = Foto(lado, LADO, -99, **CAMARA)
    isla(foto)
    revelar(foto, "isla")
    for n, q in enumerate(PIEZAS):
        foto = Foto(lado, LADO, -99, **CAMARA)
        pieza_obra(foto, q, 0, 0, 0)
        revelar(foto, f"pieza_{n}")
    camara = foto.camara * PIEZA * px
    obras = []
    for puestas in colocar().values():
        lista = []
        for q, x, y, z in puestas:
            c = camara @ np.array((x, y, z))
            lista.append([list(PIEZAS).index(q), -c[0], -c[1]])
        # Qué se pinta antes: lo de atrás, lo de abajo y lo de la izquierda.
        orden = sorted(range(len(lista)), key=lambda i: (-puestas[i][3], puestas[i][2], -puestas[i][1]))
        obras.append([[lista[i][0], round(lista[i][1], 1), round(lista[i][2], 1), i] for i in orden])
    return imagenes, sitios, obras, px


def main():
    retrato(600).save(RAIZ / "herramientas/retrato_ivy_obras.png", optimize=True)
    carpeta = RES / "textures/gui/obras"
    carpeta.mkdir(exist_ok=True)
    for viejo in carpeta.iterdir():
        viejo.unlink()
    imagenes, sitios, obras, px = espera(400)
    for nombre, im in imagenes.items():
        im.quantize(256, Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(carpeta / f"{nombre}.png", optimize=True)
        (carpeta / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    dibujos = {n: [round(sitios[n][0], 1), round(sitios[n][1], 1), *im.size] for n, im in imagenes.items()}
    (RAIZ / "mod/src/main/resources/calvoscraft/espera_obras.json").write_text(json.dumps({"lado": round(PIEZA * px, 2), "dibujos": dibujos, "obras": obras}) + "\n")


def retrato(alto):
    """El de los avisos: medio cuerpo con el mazo en alto, sin nada de aire alrededor."""
    im = figura(round(alto * 30 / 16.4), 30, 16.6, brazo=112, mango=97, vuelta=-16).revelar()
    return im.crop(im.getbbox())


#: Lo que hace en el aviso de arriba, por momentos (en segundos). Entre uno y otro, lo numérico pasa poco a poco; la cara y las chispas, de golpe.
#: brazo y mango, como en POSTURAS; otro, el brazo libre; ladea y asiente, la cabeza; cuerpo, lo que se inclina; baja, las rodillas; casco, lo que se le mueve; bloque, lo que se hunde.
QUIETA = dict(brazo=106, mango=78, otro=-8, ladea=3, asiente=0, cuerpo=0, baja=0, casco=0, bloque=0, cara="contenta", ojos=0, chispas=0)
IMPULSO = QUIETA | dict(brazo=128, mango=112, otro=-22, ladea=7, cuerpo=-6, baja=.4)
GOLPE = QUIETA | dict(brazo=82, mango=-3, otro=-2, ladea=-5, asiente=9, cuerpo=8, baja=1.4, bloque=.9, cara="feliz", chispas=1)
REBOTE = GOLPE | dict(brazo=92, mango=14, cuerpo=5, baja=.9, asiente=4, bloque=0, chispas=2)
POSADO = GOLPE | dict(brazo=83, mango=0, cuerpo=5, baja=.9, asiente=3, bloque=0, chispas=3)
TAPADA = QUIETA | dict(casco=-3, ladea=0, cara="sorpresa")
SALUDO = QUIETA | dict(otro=-168, ladea=-5, cara="guino")
GUION = [
    (0, QUIETA), (.5, QUIETA | dict(baja=.3)), (1, QUIETA), (1.35, IMPULSO), (1.5, IMPULSO), (1.6, GOLPE), (1.7, REBOTE), (1.85, POSADO), (1.95, POSADO | dict(chispas=0)),
    (2.3, IMPULSO), (2.45, IMPULSO), (2.55, GOLPE | dict(casco=.6)), (2.65, REBOTE | dict(casco=1.8)), (2.8, POSADO | dict(casco=-3, cara="sorpresa")), (2.95, POSADO | dict(casco=-3, cara="sorpresa", chispas=0)),
    (3.25, TAPADA), (3.45, TAPADA | dict(ladea=-7)), (3.65, TAPADA | dict(ladea=7)), (3.85, TAPADA), (4.15, TAPADA | dict(otro=-166)), (4.3, TAPADA | dict(otro=-166)),
    (4.4, QUIETA | dict(otro=-172, baja=-.3, ladea=0)), (4.6, QUIETA | dict(otro=-172, ladea=0)), (4.8, SALUDO), (4.95, SALUDO | dict(otro=-150)), (5.1, SALUDO), (5.25, SALUDO | dict(otro=-150)), (5.4, SALUDO),
    (5.7, QUIETA), (6.4, QUIETA), (6.45, QUIETA | dict(ojos=1)), (6.55, QUIETA), (7, QUIETA | dict(baja=.3)), (7.5, QUIETA),
]
#: Cada cuánto cambia, y lo que se ve en su hueco, en unidades del modelo: de dónde a dónde, a lo ancho y a lo alto.
TIC, HUECO = .05, (-10.4, 30.4, 12.7, 38.1)


def _momento(t):
    for (a, desde), (b, hasta) in zip(GUION, GUION[1:]):
        if t < b - 1e-6:
            k = (t - a) / (b - a)
            k = k * k if "chispas" in hasta and hasta["chispas"] == 1 else k * k * (3 - 2 * k)  # el golpe acelera; lo demás arranca y frena con suavidad
            paso = lambda n: 2 if n in ("brazo", "mango", "otro") else 1 if n in ("ladea", "asiente", "cuerpo") else .1
            return tuple(round((v + (hasta[n] - v) * k) / paso(n)) * paso(n) if n not in ("cara", "ojos", "chispas") else v for n, v in desde.items())
    return tuple(GUION[-1][1].values())


def gestos():
    """Las posturas distintas del aviso de arriba y, para cada paso, cuál toca."""
    distintas, orden = [], []
    for i in range(round(GUION[-1][0] / TIC)):
        m = _momento(i * TIC)
        if m not in distintas:
            distintas.append(m)
        orden.append(distintas.index(m))
    return distintas, orden


def gesto(momento, px):
    """Una postura, con el bloque que golpea, recortada a HUECO. @param px puntos de imagen por unidad del modelo"""
    brazo, mango, otro, ladea, asiente, cuerpo, baja, casco_y, hunde, cara, ojos, chispas = momento
    lado = 64
    ejes = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ivy.json").read_text())
    foto = Foto(round(lado * px), lado, -99, **CAMARA)
    px = foto.lado / lado
    foto.ojos = ojos
    gz = lambda g: giro("z", math.radians(g))
    cadera, tronco, abajo = np.array([0, 11.25, 0]), gz(cuerpo), np.array([0, -baja, 0])

    def con(gira, eje):
        """Ese giro, y después el del cuerpo entero."""
        return tronco @ gira, eje, tronco @ (eje - cadera) + cadera + abajo - eje
    foto.postura = (np.eye(3), cadera, abajo)
    for p in ("pierna_derecha", "pierna_izquierda"):
        pieza(foto, p, ejes)
    foto.postura = con(np.eye(3), cadera)
    pieza(foto, "torso", ejes)
    chaleco(foto)
    foto.postura = con(gz(otro), HOMBRO * (-1, 1, 1))
    pieza(foto, "brazo_izquierdo", ejes)
    levanta = gz(brazo)
    foto.postura = con(levanta, HOMBRO)
    pieza(foto, "brazo_derecho", ejes)
    mano = levanta @ np.array([0.45, -10.0, 0.0]) + HOMBRO
    mazo(foto, *(lambda g, e, m: (e, g, m))(*con(gz(mango), mano)))
    cabeza = con(gz(ladea) @ giro("x", math.radians(-asiente)), np.array([0, 22.5, 0]))
    # Si el casco baja, la cabeza se mete dentro: no asoma por arriba.
    foto.postura = (cabeza[0] @ np.diag([1 + min(casco_y, 0) / 40, 1 + min(casco_y, 0) / 8, 1 + min(casco_y, 0) / 40]), *cabeza[1:])
    pieza(foto, f"cabeza_{cara}", ejes)
    foto.postura = (cabeza[0], cabeza[1], cabeza[2] + cabeza[0] @ np.array([0, casco_y, -.35 if casco_y < 0 else 0]))
    casco(foto)
    foto.postura = None
    _yunque(foto, hunde)
    for i in range(8 if chispas else 0):
        a, lejos, q = math.pi * (i + .5) / 8, 3.2 + 2.1 * chispas, (1.3, 1, .6)[chispas - 1]
        x, y = YUNQUE[0] + math.cos(a) * lejos * 1.25, YUNQUE[1] + math.sin(a) * lejos * .8 - .5 * chispas
        caja(foto, (x - q / 2, y - q / 2, -6), (x + q / 2, y + q / 2, -5.5), ((255, 255, 255), (255, 212, 90), (139, 208, 106))[i % 3])
    im = foto.revelar()
    fondo = float(np.concatenate(foto.puntos)[:, 1].min())
    derecha, izquierda, bajo, alto = HUECO
    cx, cy = foto.lado / 2, foto.lado + fondo * px
    return im.crop((round(cx - izquierda * px), round(cy - alto * px), round(cx - derecha * px), round(cy - bajo * px)))


#: El bloque que golpea: el centro de su cara de arriba.
YUNQUE = (21.6, 18.2)


def _yunque(foto, hunde):
    hierba, tierra = (108, 186, 74), (134, 94, 62)

    def lados(cara, i, j, an, al):
        if cara == "up":
            return hierba if (i * i * 7 + j * j * 5 + i * j) % 11 > 2 else (132, 208, 92)
        return hierba if j < 2 + (i * 5 % 3 == 0) else ((146, 104, 70), (134, 94, 62), (122, 84, 56), (160, 118, 82))[(i * 31 + j * 17 + i * j * 7) % 11 % 4]
    ancho = 4.6 + hunde * .35
    caja(foto, (YUNQUE[0] - ancho, 5, -4.6), (YUNQUE[0] + ancho, YUNQUE[1] - hunde, 4.6), tierra, lados)


if __name__ == "__main__":
    main()
