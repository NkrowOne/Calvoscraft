#!/usr/bin/env python3
"""Los dibujos de las ventanas de El Cohete, La Torre y La Garra: la máquina, de pie en la cabecera; lo que da, suelto por la derecha; y el tablero de cada una, que llena cliente/TableroPremios.java.

  python3 herramientas/generar_menu_recreativas.py [hoja.png]   con una ruta, guarda además una hoja con todos para revisarlos

Va después de esculpir_recreativas.py y usa las funciones de generar_menu_maquinas.py.
"""
import math
import sys

import numpy as np
from PIL import Image

import esculpir_recreativas as r
import generar_menu_maquinas as q
import generar_menu_suerte as menu
from bedrock_maquinas import numeros
from esculpir_suerte import simbolo

CABE = numeros("Recreativa", "CABE")[0]
LADO = menu.LADO


def pon(f, ruta, sitio, escala):
    """Una pieza, con su centro en ese sitio."""
    f.modelo(ruta, np.array(sitio, float) - 8 * escala, escala)


def suelta(pinta, lado, alto, vuelta=-28, cabeceo=-10):
    """Una pieza de las que se mueven, recortada y centrada en un cuadrado."""
    f = q.Retrato(512, alto, -99, math.radians(vuelta), math.radians(cabeceo))
    pinta(f)
    im = f.revelar()
    im = im.crop(im.getbbox())
    e = lado / max(im.size)
    im = im.resize((max(1, round(im.width * e)), max(1, round(im.height * e))), Image.Resampling.LANCZOS)
    s = Image.new("RGBA", (lado, lado))
    s.alpha_composite(im, ((lado - im.width) // 2, (lado - im.height) // 2))
    return s


nave = lambda lado, llama=False, **c: suelta(lambda f: (pon(f, "casino/nave", (0, 12, 0), 1), llama and pon(f, "casino/llama", (0, 8, 0), 1)), lado, 30, **c)
peluche = lambda i, lado, **c: suelta(lambda f: pon(f, f"casino/peluche_{i}", (0, 12, 0), 1), lado, 26, **c)


def punteado(im, por=6):
    """Un dibujo de puntos gordos, agrandado sin emborronarlo."""
    return im.resize((im.width * por, im.height * por), Image.Resampling.NEAREST)


# --- Las máquinas ------------------------------------------------------------------------------------------------------------


def cuerpo(f, cual):
    """La máquina con la figura que lleva encima."""
    pisa, mide = numeros("Recreativa", "PISA", "REMATE")
    pon(f, f"casino/{cual}", (0, 24 / CABE, 0), 1 / CABE)
    pon(f, f"casino/{cual}_remate", (0, pisa + 12 * mide, 0), mide)


def cohete(f):
    abajo, arriba, sale, mide, llama = numeros("MaquinaCohete", "ABAJO", "ARRIBA", "SALE", "MIDE", "LLAMA")
    alto = abajo + (arriba - abajo) * 0.45
    cuerpo(f, "cohete")
    pon(f, "casino/nave", (0, alto, -sale), mide * 1.25)
    pon(f, "casino/llama", (0, alto - llama * 1.25, -sale), mide * 1.25)


def torre(f):
    izquierda, abajo, ancho, alto, cara = numeros("MaquinaTorre", "IZQUIERDA", "ABAJO", "ANCHO_COFRE", "ALTO_PLANTA", "CARA")
    cuerpo(f, "torre")
    for planta, c in enumerate((1, 2, 0, 1, 1, 2)):
        pon(f, "casino/torre_si", (-(izquierda + ancho * (c + 0.5)), abajo + alto * (planta + 0.5), -cara + 1.5), 1 / CABE)


def garra(f):
    primera, entre, delante = numeros("MaquinaGarra", "PRIMERA", "ENTRE", "DELANTE")
    x = -(primera + entre * 2)
    cuerpo(f, "garra")
    pon(f, "casino/pinza_cierra", (x, 38, -delante), 1)
    pon(f, "casino/peluche_4", (x, 33.4, -delante), 1)


# --- Los tableros ------------------------------------------------------------------------------------------------------------
# Las medidas, en las unidades de la ventana, son las de TableroPremios.java.

MARCO = 12


def relleno(w, im):
    """Un fondo del tamaño del tablero, con ese dibujo dentro del marco: llena el ancho y, si sobra alto, se corta igual por los dos lados."""
    dentro = ((w - 2 * MARCO) * q.K, (q.ALTO - 2 * MARCO) * q.K)
    alto = round(im.height * dentro[0] / im.width)
    im = im.convert("RGB").resize((dentro[0], alto), Image.Resampling.NEAREST)
    s = Image.new("RGB", (w * q.K, q.ALTO * q.K), (14, 12, 20))
    sobra = (alto - dentro[1]) // 2
    s.paste(im.crop((0, sobra, dentro[0], sobra + dentro[1])), (MARCO * q.K, MARCO * q.K))
    return s


def tablero_cohete():
    fondo, nubes, suelo = r.cielo()
    for capa in (nubes, suelo):
        fondo.alpha_composite(capa)
    return q.dorado(250, MARCO, relleno(250, fondo))


def tablero_torre():
    y, x = np.mgrid[0:91, 0:113]
    azar = np.random.default_rng(4)
    fila, u = y // 7, x + 6 * (y // 7 % 2)
    junta = (y % 7 == 0) | (u % 12 == 0)
    tinte = azar.uniform(0.86, 1.08, (20, 12))[fila, u // 12]
    im = np.array((74, 74, 88)) * np.where(junta, 0.55, tinte)[..., None]
    return q.dorado(250, MARCO, relleno(250, Image.fromarray(im.astype(np.uint8), "RGB")))


def tablero_garra():
    return q.dorado(250, MARCO, relleno(250, r.rombos(226, 182)))


#: La mano que hace clic en los ejemplos: el contorno, oscuro, y el guante, blanco. La punta del dedo está arriba, a un cuarto del ancho.
MANO = """
....###...........
...#ooo#..........
...#ooo#..........
...#ooo#..........
...#ooo#..........
...#ooo####.......
...#ooo#ooo###....
...#ooo#ooo#oo##..
.###ooo#ooo#oo#o#.
#oo#oooooooooo#oo#
#ooooooooooooooos#
.#ooooooooooooooo#
..#oooooooooooos#.
..#oooooooooooos#.
...#ooooooooooss#.
...#oooooooooss#..
....#osssssssss#..
....###########...
"""


def mano():
    tono = {".": (0, 0, 0, 0), "#": (34, 24, 40, 255), "o": (255, 255, 255, 255), "s": (206, 206, 222, 255)}
    return punteado(Image.fromarray(np.array([[tono[c] for c in f] for f in MANO.split()], np.uint8), "RGBA"), 7)


if __name__ == "__main__":
    tema = {
        "cohete": [lambda n: nave(n), lambda n: simbolo("oro", n), lambda n: nave(n, True), lambda n: simbolo("esmeralda", n), lambda n: nave(n, True), lambda n: simbolo("oro", n)],
        "torre": [lambda n: simbolo("esmeralda", n)] * 6,
        "garra": [lambda n, i=i: peluche(i, n) for i in (4, 2, 3, 1, 0, 2)],
    }
    menu.TEMAS += tema
    menu.con_volumen = lambda t, i, lado: tema[t][i](lado)
    hechos = {}
    for n, f in (("cohete", cohete), ("torre", torre), ("garra", garra)):
        hechos[f"maquina_{n}"], hechos[f"cabecera_{n}"] = q.maquina(f, 88), menu.cabecera(n)
    recta = dict(vuelta=0, cabeceo=0)
    for n, im in (("tablero_cohete", tablero_cohete()), ("tablero_torre", tablero_torre()), ("tablero_garra", tablero_garra())):
        hechos[n] = im.resize((im.width // 2, im.height // 2), Image.Resampling.LANCZOS)
    hechos["cohete_0_3d"], hechos["cohete_llama"] = nave(LADO * 2, **recta), suelta(lambda f: pon(f, "casino/llama", (0, 12, 0), 1), LADO, 30, **recta)
    hechos["torre_0_3d"], hechos["torre_cofre"], hechos["torre_si"], hechos["torre_no"] = simbolo("esmeralda", LADO), *(punteado(im) for im in (r.cofre_cerrado(), r.cofre_abierto(False), r.cofre_abierto(True)))
    hechos["garra_pinza"], hechos["garra_cierra"] = (suelta(lambda f, n=n: pon(f, f"casino/{n}", (0, 12, 0), 1), LADO, 30, vuelta=30, cabeceo=-8) for n in ("pinza", "pinza_cierra"))
    hechos["mano"] = mano()
    for i in range(5):
        hechos[f"garra_{i}_3d"] = peluche(i, LADO, vuelta=-14, cabeceo=-6)
    for n, im in hechos.items():
        menu.guardar(n, im)
    if len(sys.argv) > 1:
        hoja, x, y, fila = Image.new("RGB", (1700, 1500), (42, 38, 35)), 5, 5, 0
        for im in hechos.values():
            if x + im.width > hoja.width:
                x, y, fila = 5, y + fila + 8, 0
            hoja.paste(im, (x, y), im)
            x, fila = x + im.width + 8, max(fila, im.height)
        hoja.save(sys.argv[1])
