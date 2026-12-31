"""El cupón y el signo del euro, para los menús y la web. La letra de los menús no trae el euro."""
import math

from generar_menu_ivy import tono

#: El cuerpo, de arriba abajo, y su sombra. Los botones de cupones llevan los mismos.
ROSA, ROSA2, GRANATE = (246, 78, 168), (142, 42, 214), (70, 12, 98)
DORADO, DORADO2 = (255, 232, 138), (240, 150, 26)


def cupon(l, x, y, r, gira=-14):
    """Un cupón con su matriz: de fucsia a violeta, con la corona y el filo de oro, y el resguardo dorado a la derecha. r, medio ancho; mide 2,2 r por 1,85 r."""
    a = math.radians(gira)
    c, s = math.cos(a), math.sin(a)
    P = lambda u, v: (x + (u * c - v * s) * r, y + (u * s + v * c) * r)
    CORTE = .4

    def cuerpo(baja=0.0, m=0.0, desde=-1.0, hasta=1.0):
        n, h, w = .17 - m * .6, .62 + m, m
        arco = [math.pi * k / 6 for k in range(7)]
        p = [(desde - w, -h), (CORTE - n, -h)] + [(CORTE - n * math.cos(t), -h + n * math.sin(t)) for t in arco] + [(hasta + w, -h), (hasta + w, h)]
        p += [(CORTE + n * math.cos(t), h - n * math.sin(t)) for t in arco] + [(desde - w, h)]
        return [(P(u, v)[0], P(u, v)[1] + baja) for u, v in p]

    l.forma(cuerpo(r * .14, .13), GRANATE)
    l.forma(cuerpo(0, .13), tono(DORADO, DORADO2, y - r * .8, y + r * .8))
    l.forma(cuerpo(), tono(DORADO, DORADO2, y - r * .5, y + r * .9))
    # La matriz, con dos rayos de luz
    n, h = .17, .62
    izquierda = [(-1, -h), (CORTE - n, -h)] + [(CORTE - n * math.cos(t), -h + n * math.sin(t)) for t in (0, .5, 1, math.pi / 2)] + [(CORTE - n * math.cos(t), h - n * math.sin(t)) for t in (math.pi / 2, 1, .5, 0)] + [(-1, h)]
    l.forma([P(*p) for p in izquierda], tono(ROSA, ROSA2, y - r * .7, y + r * .7))
    for u, ancho in ((-.98, .3), (-.42, .16)):
        l.forma([P(u + .34, -h), P(u + .34 + ancho, -h), P(u + ancho, h), P(u, h)], (255, 255, 255, 46))
    for v in (-.3, 0, .3):
        l.trazo([P(CORTE, v - .05), P(CORTE, v + .05)], r * .1, GRANATE)
    corona = ((-1, -.52), (-.5, .05), (0, -.88), (.5, .05), (1, -.52), (.8, .66), (-.8, .66))
    l.trazo([P(-.33 + u * .42, .03 + v * .42) for u, v in corona + corona[:1]], r * .17, GRANATE)
    l.forma([P(-.33 + u * .42, .03 + v * .42) for u, v in corona], tono((255, 246, 190), (255, 190, 48), y - r * .4, y + r * .35))


def euro(l, x, y, t, color):
    """x, donde empieza; y, la línea de base; t, el tamaño de la letra. Ocupa 0,77 t."""
    r = t * .33
    cx, cy = x + r * 1.35, y - r * 1.02
    l.trazo([(cx + r * math.cos(math.radians(g)), cy - r * math.sin(math.radians(g))) for g in range(48, 313, 11)], t * .125, color)
    for d in (-.24, .24):
        l.trazo([(cx - r * 1.4, cy + r * d), (cx + r * .25, cy + r * d)], t * .1, color)
