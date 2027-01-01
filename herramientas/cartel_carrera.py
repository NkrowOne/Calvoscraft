#!/usr/bin/env python3
"""El cartel de la carrera de cerdos, en pixel art: un píxel, un dieciseisavo de bloque, como los de Minecraft.

  python3 cartel_carrera.py     # las esculturas: el fondo, los seis corredores y los números del podio

Arriba, el paisaje y el rótulo; debajo, una calle por cerdo, con la ida y la vuelta desdobladas de la salida a la meta. Los mueve MarcadorCarrera.java, y generar_bedrock.py los dibuja para Bedrock.
"""
import json
import sys
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

from cerdos import CALLES, mezcla, oscuro

RAIZ = Path(__file__).resolve().parent.parent
#: El cartel, en píxeles: ancho, alto, lo que ocupa el paisaje, cada calle, la columna de los nombres y la de los puestos.
ANCHO, ALTO, CIELO, CALLE, NOMBRES, PUESTOS = 240, 112, 36, 12, 72, 32
#: Lo que se ve de la pista y lo que mide un corredor.
PISTA, CORREDOR = ANCHO - NOMBRES - PUESTOS, 16
TIERRA, HUELLA, LODO = (134, 96, 67), (110, 77, 52), (78, 58, 50)
ROJO, BLANCO, NEGRO, ORO = (176, 32, 38), (244, 240, 232), (26, 24, 32), (248, 200, 62)


def pintar(filas, colores):
    w = max(map(len, filas))
    im = Image.new("RGBA", (w, len(filas)))
    im.putdata([(*colores[c], 255) if c in colores else (0, 0, 0, 0) for f in filas for c in f.ljust(w, ".")])
    return im


# --- Los corredores -----------------------------------------------------------------------------------------------------------------

#: De perfil y hacia la derecha. p, piel; q, piel en sombra; c y d, el paño; n, pezuña; h, hocico; o, ojo.
CUERPO = (
    "................",
    "................",
    "................",
    "..........pppp..",
    ".........pppppp.",
    "q.ppccccpppowpp.",
    ".qpcddddcppppphh",
    ".ppcddddcpppphhn",
    ".pppccccppppphh.",
    ".qpppppppppqqq..",
)
PATAS = (("..pp.qq.pp.qq...", "..nn.nn.nn.nn..."), (".pp...qqqq..pp..", "nn....nnnn...nn."))
PIELES = (
    dict(p=(214, 134, 48), q=(168, 98, 34), h=(200, 104, 60), n=(92, 56, 44)),
    dict(p=(150, 36, 44), q=(110, 24, 32), h=(206, 106, 104), n=(70, 16, 24)),
    dict(p=(248, 178, 178), q=(222, 140, 146), h=(232, 112, 136), n=(160, 36, 66)),
    dict(p=(70, 72, 82), q=(50, 52, 60), h=(140, 124, 136), n=(28, 28, 34)),
    dict(p=(98, 84, 88), q=(70, 60, 64), h=(214, 138, 142), n=(36, 30, 34)),
    dict(p=(238, 224, 208), q=(204, 186, 168), h=(240, 164, 168), n=(120, 84, 68)),
)
#: Lo de la cabeza: desde qué fila y con qué colores.
GORROS = (
    (1, ("...........t.....", "..........tyt...", "...........tt...", "................", ".......r.rrrrrr."), dict(t=(160, 84, 34), y=(240, 184, 96), r=(226, 48, 48))),
    (1, ("..........mmmm..", ".........mmmmmm.", ".........mmggggg", ".........mmgaaag", ".........mmggggg"), dict(m=(112, 70, 44), g=(226, 178, 74), a=(140, 214, 252))),
    (0, ("..........yyyy..", "..........yyyy..", "..........rrrr..", ".......yyyyyyyyy"), dict(y=(248, 220, 120), r=(222, 62, 96))),
    (1, ("..........vvvv..", ".........vvvbvv.", ".........vvvvvv.", ".......uuuuvvvv."), dict(v=(104, 196, 56), u=(70, 142, 36), b=BLANCO)),
    (0, ("..........g.gg..", "..........gggg..", "..........oooo..", ".......ggggggggg", "................", "...........kkkk."), dict(g=(60, 56, 64), o=(244, 138, 44), k=(18, 16, 22))),
    (0, (".........rr.....", "........rrrrrr..", ".......rrrrrrrr.", ".......RR.kkkkk.", ".......RR......."), dict(r=(214, 40, 46), R=(166, 26, 34), k=(40, 30, 34))),
)


@lru_cache
def corredor(i, paso=0):
    """Un cerdo de dieciséis por doce. @param paso 0 o 1: en qué zancada va"""
    c = {**PIELES[i], "c": CALLES[i], "d": mezcla(CALLES[i], BLANCO, 0.75), "o": (20, 18, 24), "w": BLANCO}
    im = pintar((*CUERPO, *PATAS[paso]), c)
    fila, dibujo, suyos = GORROS[i]
    im.alpha_composite(pintar(dibujo, suyos), (0, fila))
    return im


def cuadrado(im, lado=16):
    """En el pie de un cuadro: los dibujos de las esculturas miden potencias de dos."""
    c = Image.new("RGBA", (lado, lado))
    c.alpha_composite(im, (0, lado - im.height))
    return c


# --- El fondo ------------------------------------------------------------------------------------------------------------------------

def _mancha(a, x0, y0, x1, y1, color, azar, grano=0.05):
    x0, y0 = max(0, x0), max(0, y0)
    zona = a[y0:y1, x0:x1]
    zona[:] = np.clip(np.array(color) * (1 + azar.uniform(-grano, grano, (*zona.shape[:2], 1))), 0, 255)


CURIOSO = ("........", "........", ".##..##.", ".##..##.", "...##...", "..####..", "..####..", "..#..#..")


def paisaje(a, azar):
    """Cielo, sol y nubes cuadradas, montes, robles y una valla."""
    for y in range(CIELO):
        a[y] = mezcla((104, 168, 250), (188, 222, 255), y // 4 * 4 / CIELO)
    _mancha(a, 207, 4, 221, 18, (255, 246, 190), azar, 0)
    _mancha(a, 209, 6, 219, 16, (255, 226, 92), azar, 0.02)
    for x, y, w in ((12, 5, 22), (18, 2, 12), (186, 12, 16), (190, 9, 8), (226, 20, 14), (40, 15, 12)):
        _mancha(a, x, y, min(ANCHO, x + w), y + 3, (255, 255, 255), azar, 0)
        _mancha(a, x + 1, y + 3, min(ANCHO, x + w - 1), y + 4, (222, 234, 248), azar, 0)
    x = np.arange(ANCHO)
    lejos = (23 - 4 * np.sin(x / 19) - 3 * np.sin(x / 7.3 + 1)).round().astype(int)
    cerca = (29 - 2.2 * np.sin(x / 13 + 2) - 1.2 * np.sin(x / 5.1)).round().astype(int)
    for c in x:
        _mancha(a, c, lejos[c] // 2 * 2, c + 1, CIELO, (116, 168, 128), azar, 0.03)
        _mancha(a, c, cerca[c], c + 1, CIELO, (100, 170, 62), azar, 0.07)
        a[cerca[c], c] = (134, 204, 84)
    for x0, alto, verde in ((8, 20, (58, 124, 42)), (31, 16, (74, 140, 48)), (190, 17, (74, 140, 48)), (226, 20, (58, 124, 42))):  # los robles
        pie = CIELO - 4
        _mancha(a, x0 + 4, pie - 7, x0 + 6, pie, (104, 78, 46), azar)
        _mancha(a, x0, pie - alto + 5, x0 + 10, pie - 6, verde, azar, 0.16)
        _mancha(a, x0 + 2, pie - alto + 2, x0 + 8, pie - alto + 5, verde, azar, 0.16)
    for y, fila in enumerate(CURIOSO):  # uno que mira la carrera sin pagar
        for x, c in enumerate(fila):
            a[CIELO - 15 + y, 212 + x] = (20, 34, 20) if c == "#" else np.array((84, 190, 76)) * (1 + azar.uniform(-0.16, 0.1))
    for c in range(ANCHO):  # la valla
        for y in (CIELO - 6, CIELO - 3):
            a[y] = (222, 206, 170)
        if c % 6 == 0:
            _mancha(a, c, CIELO - 8, c + 2, CIELO, (240, 228, 198), azar, 0.02)


def rotulo(a, azar):
    """La tabla del centro, donde escribe el juego, colgada de dos cadenas."""
    x0, x1, y0, y1 = 48, 192, 6, 27
    for c in (x0 + 10, x1 - 12):
        for y in range(y0):
            a[y, c:c + 2] = (92, 96, 112) if y % 3 else (150, 156, 176)
    _mancha(a, x0, y0, x1, y1, (58, 36, 22), azar, 0.02)
    for k, y in enumerate(range(y0 + 1, y1 - 1, 5)):
        _mancha(a, x0 + 1, y, x1 - 1, min(y1 - 1, y + 5), ((112, 70, 40), (102, 62, 36))[k % 2], azar, 0.06)
        a[min(y1 - 2, y + 4), x0 + 1:x1 - 1] = (78, 48, 28)
    for c in (x0 + 3, x1 - 5):
        for y in (y0 + 3, y1 - 5):
            a[y:y + 2, c:c + 2] = ORO
            a[y + 1, c + 1] = (186, 132, 34)


def calles(a, azar, pista):
    casa, meta, vuelta = pista["casa"], pista["meta"], pista["vuelta"]
    recta, media = vuelta - casa, 3.14159 * 0.5
    largo = recta + media + vuelta - meta - 0.9
    u = lambda s: NOMBRES + CORREDOR + round(s / largo * (PISTA - CORREDOR - 8))  # por dónde va el hocico
    sitios = lambda x: (x - casa, recta + media + vuelta - x)
    for i, color in enumerate(CALLES):
        y0, y1 = CIELO + CALLE * i, CIELO + CALLE * (i + 1)
        _mancha(a, 0, y0, NOMBRES, y1, oscuro(color, 0.42), azar, 0.03)
        _mancha(a, 0, y0, 3, y1, color, azar, 0.03)
        _mancha(a, NOMBRES, y0, ANCHO - PUESTOS, y1, mezcla(TIERRA, HUELLA, i % 2 * 0.5), azar, 0.08)
        for s0, s1 in (tuple(sorted(sitios(q)[k] for q in pista["barro"])) for k in range(2)):
            _mancha(a, u(s0), y0, u(s1), y1, LODO, azar, 0.1)
        for v in pista["vallas"]:
            for s in sitios(v):
                x = u(s)
                _mancha(a, x - 1, y1 - 6, x + 1, y1 - 1, BLANCO if i % 2 else ROJO, azar, 0.03)
        a[y1 - 1, NOMBRES:ANCHO - PUESTOS] = (168, 128, 92)
        _mancha(a, ANCHO - PUESTOS, y0, ANCHO, y1, NEGRO if i % 2 else (38, 36, 48), azar, 0.03)
        x = u(recta + media / 2)  # a mitad de camino, la bandera que rodean
        a[y0 + 1:y1 - 1, x] = (250, 246, 236)
        a[y0 + 1:y0 + 5, x + 1:x + 4] = color
    fin = ANCHO - PUESTOS - 8
    for y in range(CIELO, CIELO + 6 * CALLE):
        for x in range(fin, fin + 8):
            a[y, x] = BLANCO if (x // 2 + y // 2) % 2 else NEGRO
        a[y, NOMBRES] = a[y, ANCHO - PUESTOS] = ORO
    a[CIELO - 1] = a[CIELO + 6 * CALLE] = ORO
    _mancha(a, 0, CIELO + 6 * CALLE + 1, ANCHO, ALTO, ROJO, azar, 0.04)


def fondo():
    azar = np.random.default_rng(5)
    a = np.zeros((ALTO, ANCHO, 3))
    paisaje(a, azar)
    rotulo(a, azar)
    calles(a, azar, json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ciudad.json").read_text())["casino"]["pista"])
    return Image.fromarray(np.clip(a, 0, 255).astype("uint8")).convert("RGBA")


# --- El podio ------------------------------------------------------------------------------------------------------------------------

NUMEROS = (("..##..", ".###..", "..##..", "..##..", "..##..", "..##..", ".####."), (".####.", "##..##", "....##", "...##.", "..##..", ".##...", "######"), (".####.", "##..##", "....##", "..###.", "....##", "##..##", ".####."))
METALES = ((248, 200, 62), (214, 222, 232), (222, 132, 74))


def podio(altos):
    """Lo que se pinta en la cara de los tres escalones, del segundo al tercero como se ven. @param altos en bloques, del primero, el segundo y el tercero"""
    im = Image.new("RGBA", (144, 64))
    for k, x0 in ((1, 0), (0, 48), (2, 96)):
        arriba, metal = 64 - 16 * altos[k], METALES[k]
        sombra = oscuro(metal, 0.62)
        for x in range(48):
            for y in (arriba, arriba + 1):
                im.putpixel((x0 + x, y), (*(metal if y == arriba else sombra), 255))
        corona = Image.new("RGBA", (24, 24))  # una medalla con su número
        px = corona.load()
        for y in range(24):
            for x in range(24):
                d = ((x - 11.5) ** 2 + (y - 11.5) ** 2) ** 0.5
                if d < 11.7:
                    px[x, y] = (*(oscuro(metal, 0.5) if d > 10.6 else metal if d > 9.2 else mezcla(metal, BLANCO, 0.18)), 255)
        cifra = pintar([f.replace("#", "k") for f in NUMEROS[k]], dict(k=(60, 34, 22)))
        corona.alpha_composite(cifra.resize((12, 14), Image.Resampling.NEAREST), (6, 5))
        im.alpha_composite(corona, (x0 + 12, arriba + 4))
    return im


# --- Las esculturas ------------------------------------------------------------------------------------------------------------------

def cara(ancho, alto, uv=(0, 0, 16, 16)):
    """Una lámina de ese tamaño, de dieciseisavos, con el centro en el del modelo. Como las demás esculturas, mira hacia z negativa."""
    return {"from": [8 - ancho / 2, 8 - alto / 2, 8], "to": [8 + ancho / 2, 8 + alto / 2, 8], "shade_direction_override": "up", "faces": {"north": {"uv": list(uv), "texture": "#t"}}}


def main():
    from esculpir_suerte import guardar
    guardar("suerte/cartel", [cara(48, 48 * ALTO / ANCHO)], {"t": fondo()})
    for i in range(6):
        quieto, corre = cuadrado(corredor(i)), [cuadrado(corredor(i, k)) for k in (0, 1)]
        guardar(f"suerte/corredor_{i}", [cara(16, 16)], {"t": quieto})
        guardar(f"suerte/corredor_{i}_corre", [cara(16, 16)], {"t": corre})
        meta = RAIZ / f"mod/src/main/resources/assets/calvoscraft/textures/item/suerte/corredor_{i}_corre.png.mcmeta"
        meta.write_text(json.dumps({"animation": {"frametime": 3, "height": 16}}) + "\n")
    altos = [q["alto"] for q in json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ciudad.json").read_text())["casino"]["podio"]]
    guardar("suerte/podio", [cara(48, 48 * 64 / 144)], {"t": podio(altos)})


if __name__ == "__main__":
    main()
