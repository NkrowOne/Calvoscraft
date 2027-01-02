"""
El logotipo de Discord, punto a punto, como los dibujos del propio juego. Gira en el hueco de una columna de Calvos Inc. (ciudad/sueltos.py).
Lo llama generar_rotulos.py, que escribe el modelo.
"""
import numpy as np
from PIL import Image

#: La marca de Discord a 16 puntos de ancho, uno por cada punto de un bloque.
LOGO = """
....##....##....
..############..
.##############.
.##############.
.##############.
####..####..####
####..####..####
####..####..####
################
################
.####......####.
..##........##..
""".split()
AZUL, CLARO, BAJO, OSCURO = (88, 101, 242), (126, 138, 255), (80, 92, 230), (68, 78, 206)


def _puntos(filas):
    return np.array([[c == "#" for c in f] for f in filas])


def logotipo():
    """La luz le da por arriba: el borde de arriba, claro; el de abajo, oscuro. Por los ojos se ve lo que hay detrás."""
    m = _puntos(LOGO)
    lleno = m.copy()
    lleno[5:8, 4:12] = True  # los ojos no llevan borde
    lleno = np.pad(lleno, 1)
    q = np.zeros((16, 16, 4), np.uint8)
    for y, x in zip(*np.nonzero(m)):
        arriba, abajo, izq, der = (not lleno[y + 1 + j, x + 1 + i] for j, i in ((-1, 0), (1, 0), (0, -1), (0, 1)))
        q[y + 2, x] = (*(CLARO if arriba or izq and y < 4 else OSCURO if abajo or der and y > 7 else BAJO if y >= 8 else AZUL), 255)
    return Image.fromarray(q)


def tramos(m):
    """Los bordes de un dibujo de puntos, por tramos rectos: (cara, x0, y0, x1, y1), en puntos y con la y hacia abajo."""
    m = np.pad(m, 1)
    for cara, (j, i) in {"up": (-1, 0), "down": (1, 0), "west": (0, -1), "east": (0, 1)}.items():
        filo = m & ~np.roll(m, (-j, -i), (0, 1))
        for a, linea in enumerate(filo if j else filo.T):
            b = 0
            while b < len(linea):
                if linea[b]:
                    c = b
                    while linea[c]:
                        c += 1
                    yield (cara, b - 1, a - 1 + (j > 0), c - 1, a - 1 + (j > 0)) if j else (cara, a - 1 + (i > 0), b - 1, a - 1 + (i > 0), c - 1)
                    b = c
                b += 1
