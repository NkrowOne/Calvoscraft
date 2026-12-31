"""El cupón y el signo del euro, para los menús y la web. La letra de los menús no trae el euro."""
import math

from generar_menu_ivy import tono

ROSA, ROSA2, GRANATE = (255, 128, 140), (222, 48, 88), (122, 16, 46)


def cupon(l, x, y, r, gira=-14):
    """Un cupón con su matriz: rojo, con la corona, y el resguardo claro a la derecha. r, medio ancho; mide 2,1 r por 1,75 r."""
    a = math.radians(gira)
    c, s = math.cos(a), math.sin(a)
    P = lambda u, v: (x + (u * c - v * s) * r, y + (u * s + v * c) * r)

    def cuerpo(baja=0.0, m=0.0):
        n, h, w = .17 - m * .6, .62 + m, 1.0 + m
        arco = [math.pi * k / 6 for k in range(7)]
        p = [(-w, -h), (.38 - n, -h)] + [(.38 - n * math.cos(t), -h + n * math.sin(t)) for t in arco]
        p += [(w, -h), (w, h)] + [(.38 + n * math.cos(t), h - n * math.sin(t)) for t in arco] + [(-w, h)]
        return [(P(u, v)[0], P(u, v)[1] + baja) for u, v in p]

    l.forma(cuerpo(r * .13, .1), GRANATE)
    l.forma(cuerpo(0, .1), (255, 240, 226))
    l.forma(cuerpo(), tono(ROSA, ROSA2, y - r * .7, y + r * .7))
    l.forma([P(.38, -.6), P(1, -.62), P(1, .62), P(.38, .6)], (255, 226, 178))
    for v in (-.36, -.06, .24):
        l.trazo([P(.38, v), P(.38, v + .1)], r * .1, ROSA2)
    corona = ((-1, -.5), (-.5, .05), (0, -.85), (.5, .05), (1, -.5), (.78, .62), (-.78, .62))
    l.forma([P(-.32 + u * .4, .02 + v * .4) for u, v in corona], (255, 246, 226))


def euro(l, x, y, t, color):
    """x, donde empieza; y, la línea de base; t, el tamaño de la letra. Ocupa 0,77 t."""
    r = t * .33
    cx, cy = x + r * 1.35, y - r * 1.02
    l.trazo([(cx + r * math.cos(math.radians(g)), cy - r * math.sin(math.radians(g))) for g in range(48, 313, 11)], t * .125, color)
    for d in (-.24, .24):
        l.trazo([(cx - r * 1.4, cy + r * d), (cx + r * .25, cy + r * d)], t * .1, color)
