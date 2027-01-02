#!/usr/bin/env python3
"""Los gestos del cuerpo de los vecinos: saludar, saltar, aplaudir, taparse los oídos…

    python3 herramientas/generar_ademanes.py            escribe mod/.../calvoscraft/ademanes.json, que leen el servidor y el modpack
    python3 herramientas/generar_ademanes.py --ver F    además, una lámina con todos en ese archivo, sin abrir el juego

Cada gesto son unas posturas con su segundo; entre una y otra se pasa con suavidad. Para Bedrock, las mismas salen de bedrock(), que usa generar_bedrock.py: tras cambiar algo aquí, hay que ejecutarlo también.

Las medidas, en grados, para el brazo: (adelante, adentro, afuera). Con el brazo caído es (0, 0, 0); al frente, (90, 0, 0); en cruz, (0, 0, 90); arriba, (0, 0, 180) o (180, 0, 0).
Al hablar, el texto tapa a los vecinos del cuello a la cintura: las manos tienen que pasar de ahí, a los lados de la cara.
Los vecinos llevan algo en la mano derecha: lo que se hace con una sola mano se hace con la izquierda.
"""
import json
import math
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
DATOS = RAIZ / "mod/src/main/resources/calvoscraft"
#: Lo que tarda en pasar de como estaba al gesto, y al revés, en segundos.
ENTRA = 0.12
CADA = 1 / 20


def ondas(desde, hasta, n, a, b):
    """n idas y vueltas entre dos posturas."""
    paso = (hasta - desde) / (2 * n)
    return [(round(desde + paso * i, 3), *(a if i % 2 == 0 else b)) for i in range(2 * n + 1)]


def saltos(*cuales):
    """Cada salto: cuándo despega, cuánto dura y los píxeles que sube. El cuerpo sube frenando y cae acelerando."""
    s = [(0, 0, 0, 0)]
    for t, dura, alto in cuales:
        s += [(round(t + dura * q, 3), 0, round(alto * 4 * q * (1 - q), 2), 0) for q in (0, .125, .25, .375, .5, .625, .75, .875, 1)]
    return s


def pasos(dura, compas, giro, alto, lado):
    """Baila sin parar quieto: en cada compás da un salto pequeño y cae al otro lado, girándose un poco."""
    s, n = [(0, 0, 0, 0)], round(dura / compas)
    for i in range(n):
        va, de = (0 if i == n - 1 else 1 if i % 2 == 0 else -1), (0 if i == 0 else 1 if i % 2 else -1)
        s += [(round(compas * (i + q), 3), round(giro * (de + (va - de) * q), 2), round(alto * 4 * q * (1 - q), 2), round(lado * (de + (va - de) * q), 2)) for q in (.25, .5, .75, 1)]
    return s


def brazos(claves):
    return {"derecho": claves, "izquierdo": claves}


#: dura; derecho e izquierdo, los brazos; cabeza (abajo, a su derecha, ladeada); tronco (inclinado hacia delante); raiz (giro, sube y se va a su derecha, en píxeles);
#: piernas (abiertas, adelante la derecha). Para quien juega sin el modpack: golpes, cuándo mueve cada mano, y agacha, cuándo está agachado.
ADEMANES = {
    "saluda": dict(
        dura=1.9, izquierdo=[(.0, 0, 0, 0), (.28, 12, 0, 150), *ondas(.4, 1.5, 3, (12, 0, 168), (12, 0, 128)), (1.9, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.35, -6, 0, 9), (1.45, -6, 0, 9), (1.9, 0, 0, 0)], raiz=saltos((.1, .3, 2.5)), golpes=[(.2, 1), (.6, 1), (1, 1)]),
    "salta": dict(
        dura=1.35, **brazos([(0, 0, 0, 0), (.1, -25, 0, 10), (.32, 15, 0, 150), (.55, -15, 0, 25), (.68, -25, 0, 12), (.9, 15, 0, 155), (1.15, 0, 0, 20), (1.35, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.1, 10, 0, 0), (.35, -14, 0, 0), (.62, 8, 0, 0), (.9, -14, 0, 0), (1.35, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), (.12, 0, 0, 0), (.34, 16, 0, 0), (.58, 0, 0, 0), (.7, 0, 0, 0), (.92, 16, 0, 0), (1.14, 0, 0, 0)],
        raiz=saltos((.12, .45, 7), (.7, .45, 7)), golpes=[(.15, 0), (.7, 1)]),
    "celebra": dict(
        dura=2.3, **brazos([(0, 0, 0, 0), (.14, -20, 0, 10), *ondas(.32, 1.92, 4, (8, 0, 168), (8, 0, 132)), (2.3, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.3, -18, 0, 0), *ondas(.5, 1.7, 3, (-16, 0, 8), (-16, 0, -8)), (2.3, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), (.14, 0, 0, 0), (.33, 12, 24, 0), (.54, 0, 0, 0), (.62, 0, 0, 0), (.82, 12, -24, 0), (1.02, 0, 0, 0), (1.1, 0, 0, 0), (1.35, 20, 0, 0), (1.6, 0, 0, 0)],
        raiz=saltos((.14, .4, 6), (.62, .4, 6), (1.1, .5, 8.5)), vuelta=(1.1, 1.6), golpes=[(.15, 0), (.6, 1), (1.1, 0)]),
    "aplaude": dict(
        dura=2.1, **brazos([(0, 0, 0, 0), (.2, 100, -4, 0), *ondas(.28, 1.8, 6, (102, 24, 0), (102, -8, 0)), (2.1, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), *ondas(.25, 1.75, 3, (7, 0, 5), (-3, 0, -5)), (2.1, 0, 0, 0)], raiz=saltos((.2, .26, 1.6), (.7, .26, 1.6), (1.2, .26, 1.6)), golpes=[(.1, 0), (.5, 1), (.9, 0), (1.3, 1)]),
    "oidos": dict(
        dura=2.4, **brazos([(0, 0, 0, 0), (.16, 150, 0, 30), (.26, 166, 8, 4), (2.0, 166, 8, 4), (2.4, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.2, 8, 0, 0), *ondas(.35, 1.9, 4, (8, 15, 4), (8, -15, -4)), (2.4, 0, 0, 0)],
        tronco=[(0, 0, 0, 0), (.25, 10, 0, 0), *ondas(.5, 1.9, 2, (12, 0, 0), (4, 0, 0)), (2.4, 0, 0, 0)], raiz=[(0, 0, 0, 0), *ondas(.35, 1.95, 2, (14, 0, 1.5), (-14, 0, -1.5)), (2.4, 0, 0, 0)], agacha=[(.1, 1.9)]),
    "risa": dict(
        dura=2.3, derecho=[(0, 0, 0, 0), (.3, 38, 42, 0), (1.95, 38, 42, 0), (2.3, 0, 0, 0)], izquierdo=[(0, 0, 0, 0), (.3, 46, 44, 0), *ondas(.5, 1.7, 3, (46, 44, 0), (30, 20, 12)), (2.3, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.3, -24, 0, 0), *ondas(.45, 1.1, 3, (-26, 0, 0), (-14, 0, 0)), *ondas(1.25, 1.9, 3, (16, 0, 0), (26, 0, 0)), (2.3, 0, 0, 0)],
        tronco=[(0, 0, 0, 0), (.3, -12, 0, 0), *ondas(.45, 1.05, 3, (-13, 0, 0), (-8, 0, 0)), *ondas(1.25, 1.9, 3, (20, 0, 0), (26, 0, 0)), (2.3, 0, 0, 0)],
        raiz=saltos((.45, .2, .8), (.67, .2, .8), (.89, .2, .8)), golpes=[(.4, 1), (1.1, 1)], agacha=[(1.2, 1.55), (1.7, 1.95)]),
    "niega": dict(
        dura=1.8, izquierdo=[(0, 0, 0, 0), (.25, 116, -14, 0), *ondas(.35, 1.45, 4, (120, -2, 0), (116, -40, 8)), (1.8, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.2, 1.4, 3, (4, 24, 0), (4, -24, 0)), (1.8, 0, 0, 0)], golpes=[(.2, 1), (.7, 1)]),
    "asiente": dict(
        dura=1.3, izquierdo=[(0, 0, 0, 0), (.25, 108, -14, 0), (.4, 120, -14, 0), (.95, 116, -14, 0), (1.3, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.12, .92, 2, (-4, 0, 0), (20, 0, 0)), (1.3, 0, 0, 0)], raiz=saltos((.12, .26, 1.5)), golpes=[(.15, 1)]),
    "encoge": dict(
        dura=1.8, **brazos([(0, 0, 0, 0), (.25, 26, -10, 104), (.42, 30, -10, 126), (1.3, 30, -10, 120), (1.8, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.3, -5, 0, 15), (1.3, -5, 0, 15), (1.8, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.3, -6, 0, 0), (1.3, -5, 0, 0), (1.8, 0, 0, 0)], golpes=[(.2, 0), (.25, 1)]),
    "palma": dict(
        dura=2.1, izquierdo=[(0, 0, 0, 0), (.3, 100, 10, 20), (.46, 138, 36, 0), (1.7, 134, 36, 0), (2.1, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.4, -8, 0, 10), (1.7, -8, 0, 10), (2.1, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.3, -12, 0, 0), (.48, 24, 0, 0), *ondas(.7, 1.6, 3, (24, 9, 0), (24, -9, 0)), (2.1, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.3, -5, 0, 0), (.55, 9, 0, 0), (1.7, 9, 0, 0), (2.1, 0, 0, 0)], golpes=[(.25, 1)]),
    "explica": dict(
        dura=2.5, derecho=[(0, 0, 0, 0), (.3, 50, -14, 10), (.6, 118, -28, 12), (.95, 78, -12, 8), (1.5, 62, -12, 10), (1.8, 124, -32, 12), (2.1, 70, -10, 8), (2.5, 0, 0, 0)],
        izquierdo=[(0, 0, 0, 0), (.25, 112, -10, 4), (.5, 126, -34, 12), (.85, 88, -14, 6), (1.1, 128, -32, 14), (1.4, 104, -8, 4), (1.75, 126, -34, 10), (2.1, 74, -10, 6), (2.5, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.4, 5, 8, 4), (.9, -4, -6, -3), (1.4, 7, 6, 3), (1.9, -3, -5, -3), (2.5, 0, 0, 0)], golpes=[(.2, 1), (.9, 0), (1.5, 1)]),
    "recalca": dict(
        dura=2.2, izquierdo=[(0, 0, 0, 0), (.25, 130, -14, 4), *ondas(.35, 1.75, 4, (134, -14, 4), (92, -8, 2)), (2.2, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.3, 22, -8, 20), (1.75, 22, -8, 20), (2.2, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.35, 1.75, 4, (-3, 0, 0), (11, 0, 0)), (2.2, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.35, 6, 0, 0), (1.75, 6, 0, 0), (2.2, 0, 0, 0)], golpes=[(.3, 1), (.8, 1), (1.3, 1)]),
    "susto": dict(
        dura=1.5, **brazos([(0, 0, 0, 0), (.1, 120, -10, 42), *ondas(.2, .9, 5, (126, -10, 40), (118, -10, 46)), (1.5, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.1, -20, 0, 0), *ondas(.25, .9, 3, (-12, 5, 0), (-12, -5, 0)), (1.5, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.12, -16, 0, 0), (.9, -10, 0, 0), (1.5, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), (.14, 22, 0, 0), (.4, 0, 0, 0)], raiz=saltos((.02, .38, 6.5)), golpes=[(.05, 0), (.1, 1)]),
    "enfado": dict(
        dura=2.0, izquierdo=[(0, 0, 0, 0), (.25, 132, 0, 16), *ondas(.35, 1.55, 5, (136, 2, 14), (106, 2, 10)), (2.0, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.25, -12, 0, 26), *ondas(.35, 1.55, 5, (-12, 0, 28), (-6, 0, 20)), (2.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.25, 1.55, 4, (10, 7, 0), (4, -7, 0)), (2.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.25, 12, 0, 0), (1.55, 12, 0, 0), (2.0, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), (.3, 0, -28, 0), (.45, 0, 0, 0), (.8, 0, -28, 0), (.95, 0, 0, 0), (1.3, 0, -28, 0), (1.45, 0, 0, 0)], raiz=saltos((.25, .2, 1.4), (.75, .2, 1.4), (1.25, .2, 1.4)), golpes=[(.2, 1), (.6, 1), (1, 1)]),
    "beso": dict(
        dura=1.9, izquierdo=[(0, 0, 0, 0), (.3, 128, 34, 0), (.65, 132, 36, 0), (.9, 96, -34, 22), (1.45, 88, -38, 26), (1.9, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.3, 12, 0, 0), (.65, 14, 0, 0), (.9, -16, -8, -6), (1.45, -12, -8, -6), (1.9, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.5, 5, 0, 0), (.9, -8, 0, 0), (1.45, -6, 0, 0), (1.9, 0, 0, 0)], golpes=[(.2, 1), (.8, 1)]),
    "reverencia": dict(
        dura=1.9, izquierdo=[(0, 0, 0, 0), (.45, 52, 48, 0), (1.25, 52, 48, 0), (1.9, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.45, -14, 0, 48), (1.25, -14, 0, 48), (1.9, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.5, 32, 0, 0), (1.2, 32, 0, 0), (1.9, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.5, 36, 0, 0), (1.2, 36, 0, 0), (1.9, 0, 0, 0)], agacha=[(.3, 1.3)], golpes=[(.1, 1)]),
    "baila": dict(
        dura=4.0, derecho=[(0, 0, 0, 0), (.25, 25, 0, 80), *ondas(.5, 3.5, 3, (15, 0, 150), (40, 5, 25)), (4.0, 0, 0, 0)], izquierdo=[(0, 0, 0, 0), (.25, 40, 0, 20), *ondas(.5, 3.5, 3, (40, 5, 25), (15, 0, 150)), (4.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (4, 0, 9), (4, 0, -9)), (4.0, 0, 0, 0)], piernas=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (5, 14, 0), (5, -14, 0)), (4.0, 0, 0, 0)],
        raiz=[(t, 22 * math.sin(math.pi * min(t, 4) / 1), y, 0) for t, _, y, _ in saltos(*[(i * .5, .4, 2.4) for i in range(8)])], golpes=[(.2, 0), (.7, 1), (1.2, 0), (1.7, 1), (2.2, 0), (2.7, 1), (3.2, 0)]),
    "imita": dict(
        dura=1.1, cabeza=[(0, 0, 0, 0), (.2, 10, 0, 0), (.45, -6, 0, 0), (.7, 10, 0, 0), (1.1, 0, 0, 0)], agacha=[(.1, .36), (.56, .86)]),
    # Agita la coctelera con las dos manos, a un lado de la cara, y deja la copa en la barra: lo hace quien atiende una (Camareros.java).
    "sirve": dict(
        dura=2.1, derecho=[(0, 0, 0, 0), (.2, 92, 12, 0), *ondas(.28, 1.18, 5, (112, 10, 4), (78, 14, 0)), (1.35, 92, 0, 0), (1.55, 62, 2, 0), (1.75, 62, 2, 0), (2.1, 0, 0, 0)],
        izquierdo=[(0, 0, 0, 0), (.2, 88, 34, 0), *ondas(.28, 1.18, 5, (106, 36, 0), (73, 34, 0)), (1.45, 16, 0, 10), (2.1, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.25, -4, -8, 6), *ondas(.35, 1.15, 4, (-5, -8, 8), (0, -8, 2)), (1.5, 18, 0, 0), (1.75, 10, 0, 0), (2.1, 0, 0, 0)],
        tronco=[(0, 0, 0, 0), (.25, -4, 0, 0), (1.15, -4, 0, 0), (1.5, 15, 0, 0), (1.75, 14, 0, 0), (2.1, 0, 0, 0)], golpes=[(.1, 0), (.35, 1), (.6, 0), (.85, 1), (1.4, 0)]),
    # Los de la música, a dos golpes por segundo: los elige Vecinos.java según cómo suene (Oido.java).
    "palmas": dict(
        dura=3.0, **brazos([(0, 0, 0, 0), (.2, 138, -14, 0), *ondas(.25, 2.75, 5, (142, 22, 0), (138, -16, 0)), (3.0, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), *ondas(.25, 2.75, 5, (4, 0, 10), (-4, 0, -10)), (3.0, 0, 0, 0)], piernas=[(0, 0, 0, 0), *ondas(.25, 2.75, 5, (9, 0, 0), (0, 0, 0)), (3.0, 0, 0, 0)],
        raiz=pasos(3.0, .5, 10, 1.4, 4), golpes=[(.2, 0), (.7, 1), (1.2, 0), (1.7, 1), (2.2, 0), (2.7, 1)]),
    "menea": dict(
        dura=4.0, derecho=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (118, 12, 8), (38, 20, 4)), (4.0, 0, 0, 0)], izquierdo=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (38, 20, 4), (118, 12, 8)), (4.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (8, 12, 6), (0, -12, -6)), (4.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.25, 8, 0, 0), *ondas(.5, 3.5, 6, (10, 0, 0), (-4, 0, 0)), (4.0, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), *ondas(.25, 3.75, 7, (8, 20, 0), (8, -20, 0)), (4.0, 0, 0, 0)],
        raiz=pasos(4.0, .5, 30, 1.8, 5), golpes=[(.2, 0), (.7, 1), (1.2, 0), (1.7, 1), (2.2, 0), (2.7, 1), (3.2, 0)]),
    "compas": dict(
        dura=3.0, izquierdo=[(0, 0, 0, 0), *ondas(.25, 2.75, 5, (96, 18, 4), (70, 24, 2)), (3.0, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.3, -10, 0, 22), (2.6, -10, 0, 22), (3.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.25, 2.75, 5, (17, 0, 5), (-4, 0, -3)), (3.0, 0, 0, 0)], piernas=[(0, 0, 0, 0), *ondas(.25, 2.75, 5, (4, 22, 0), (4, 0, 0)), (3.0, 0, 0, 0)],
        raiz=pasos(3.0, 1.0, 8, .5, 2), golpes=[(.2, 1), (1.2, 1), (2.2, 1)]),
    # La mano en el pecho, la cabeza gacha y un no muy despacio.
    "pena": dict(
        dura=3.2, izquierdo=[(0, 0, 0, 0), (.45, 62, 50, 0), *ondas(.8, 2.4, 1, (62, 50, 0), (68, 52, 0)), (3.2, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.5, 12, 4, 2), (2.6, 12, 4, 2), (3.2, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.45, 26, 0, 14), *ondas(.7, 2.5, 2, (28, 16, 14), (28, -16, 10)), (3.2, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.5, 15, 0, 0), (1.2, 12, 0, 0), (1.9, 17, 0, 0), (2.6, 15, 0, 0), (3.2, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.6, 2.6, 1, (7, 0, 1.5), (-7, 0, -1.5)), (3.2, 0, 0, 0)], agacha=[(.5, 1.0)], golpes=[(.3, 1)]),
    # Las manos a la cabeza, mirada al cielo y vuelta a hundirse.
    "lamenta": dict(
        dura=2.9, **brazos([(0, 0, 0, 0), (.3, 150, 0, 34), (.5, 172, 24, 0), (1.3, 172, 24, 0), (1.6, 110, -4, 40), (2.2, 40, 0, 24), (2.9, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.45, -30, 0, 0), *ondas(.6, 1.3, 2, (-30, 10, 0), (-30, -10, 0)), (1.7, 24, 0, 0), *ondas(1.8, 2.5, 1, (26, 10, 0), (26, -10, 0)), (2.9, 0, 0, 0)],
        tronco=[(0, 0, 0, 0), (.45, -13, 0, 0), (1.3, -13, 0, 0), (1.75, 20, 0, 0), (2.4, 18, 0, 0), (2.9, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.5, 1.5, 1, (10, 0, 2), (-10, 0, -2)), (2.9, 0, 0, 0)], agacha=[(1.7, 2.3)], golpes=[(.3, 0), (.35, 1)]),
    # Lo que provoca un jugador: los elige Vecinos.java según lo que pase (Suceso.java).
    "manos": dict(
        dura=3.0, **brazos([(0, 0, 0, 0), (.15, 30, 0, 120), (.28, 6, 0, 162), *ondas(.4, 2.5, 7, (6, 0, 164), (8, 0, 156)), (3.0, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.2, -10, 0, 0), *ondas(.4, 2.5, 4, (-6, 7, 0), (-6, -7, 0)), (3.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.2, -9, 0, 0), (2.5, -6, 0, 0), (3.0, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), *ondas(.3, 2.6, 8, (7, 0, 0), (2, 0, 0)), (3.0, 0, 0, 0)], raiz=saltos((.02, .26, 2.5)), golpes=[(.05, 0), (.1, 1)]),
    "cubre": dict(
        dura=2.7, **brazos([(0, 0, 0, 0), (.18, 160, 20, 6), *ondas(.3, 2.2, 5, (168, 26, 0), (162, 20, 4)), (2.7, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.2, 30, 0, 0), *ondas(.4, 2.2, 4, (32, 8, 0), (28, -8, 0)), (2.7, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.22, 26, 0, 0), (2.2, 24, 0, 0), (2.7, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.3, 2.3, 5, (5, 0, .6), (-5, 0, -.6)), (2.7, 0, 0, 0)], agacha=[(.12, 2.3)], golpes=[(.05, 0), (.1, 1)]),
    # Se seca el sudor de la frente y suelta el aire.
    "suspira": dict(
        dura=2.5, izquierdo=[(0, 0, 0, 0), (.35, 138, 38, 0), (.6, 140, 34, 0), (1.05, 136, -18, 10), (1.25, 70, -20, 40), (1.5, 30, 0, 14), (2.5, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.35, -14, 0, 0), (.9, -14, 8, 0), (1.3, 22, 0, 0), (1.9, 18, 0, 0), (2.5, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.5, -9, 0, 0), (.95, -9, 0, 0), (1.35, 14, 0, 0), (1.9, 12, 0, 0), (2.5, 0, 0, 0)], golpes=[(.2, 1), (1.0, 1)]),
    "pulgar": dict(
        dura=2.0, izquierdo=[(0, 0, 0, 0), (.22, 60, 10, 10), (.4, 112, -12, 6), (.55, 98, -12, 6), (.75, 112, -12, 6), (1.5, 106, -12, 6), (2.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.3, -8, 0, 8), *ondas(.5, 1.3, 2, (10, 0, 8), (-5, 0, 8)), (2.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.4, -5, 0, 0), (1.5, -5, 0, 0), (2.0, 0, 0, 0)], raiz=saltos((.15, .28, 2)), golpes=[(.2, 1)]),
    # Una mano en la nariz y con la otra se abanica.
    "nariz": dict(
        dura=3.0, izquierdo=[(0, 0, 0, 0), (.22, 118, 36, 0), (2.5, 116, 36, 0), (3.0, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.3, 104, -24, 14), *ondas(.4, 2.5, 7, (108, 4, 0), (104, -34, 18)), (3.0, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.25, -12, 0, 0), *ondas(.4, 2.5, 3, (-8, 20, 6), (-8, -20, -6)), (3.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.25, -13, 0, 0), (2.4, -10, 0, 0), (3.0, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.4, 2.5, 2, (10, 0, 1.5), (-10, 0, -1.5)), (3.0, 0, 0, 0)], golpes=[(.1, 1), (.5, 0), (1.0, 0), (1.5, 0)]),
    # Señala al cielo y lo sigue con la mirada.
    "mira": dict(
        dura=3.2, izquierdo=[(0, 0, 0, 0), (.35, 150, -8, 8), *ondas(.5, 2.5, 2, (154, -16, 6), (150, 12, 4)), (3.2, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.3, -34, 0, 0), *ondas(.5, 2.6, 2, (-36, 14, 4), (-34, -14, -4)), (3.2, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.4, -9, 0, 0), (2.6, -9, 0, 0), (3.2, 0, 0, 0)], raiz=saltos((.25, .24, 1.6)), golpes=[(.25, 1)]),
    # Manos a la espalda, mirando a otro lado, como si no fuera con él.
    "disimula": dict(
        dura=3.2, **brazos([(0, 0, 0, 0), (.35, -34, 20, 0), (2.7, -34, 20, 0), (3.2, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.4, -16, 46, 0), (1.3, -20, 50, 6), (1.55, -4, 0, 0), (1.8, -18, -48, -4), (2.7, -16, -46, 0), (3.2, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), *ondas(.4, 2.6, 3, (0, 12, 0), (0, 0, 0)), (3.2, 0, 0, 0)], raiz=pasos(3.2, .8, 6, .6, 1.6), golpes=[(.2, 0)]),
    "animo": dict(
        dura=1.9, izquierdo=[(0, 0, 0, 0), (.2, 70, 0, 14), *ondas(.3, 1.5, 3, (140, -6, 8), (84, 4, 12)), (1.9, 0, 0, 0)], derecho=[(0, 0, 0, 0), (.25, 24, 6, 16), (1.5, 24, 6, 16), (1.9, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.25, 1.5, 3, (-8, 0, 5), (8, 0, 5)), (1.9, 0, 0, 0)], raiz=saltos((.2, .3, 2.2), (.65, .3, 2.2), (1.1, .3, 2.2)), golpes=[(.2, 1), (.7, 1), (1.1, 1)]),
    # Las manos de tejado, mientras corre.
    "tapa": dict(
        dura=2.8, **brazos([(0, 0, 0, 0), (.2, 158, 14, 6), *ondas(.3, 2.3, 4, (170, 30, 0), (164, 24, 2)), (2.8, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.2, 18, 0, 0), *ondas(.4, 2.3, 3, (20, 6, 0), (14, -6, 0)), (2.8, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.25, 15, 0, 0), (2.3, 14, 0, 0), (2.8, 0, 0, 0)], golpes=[(.05, 0), (.1, 1)]),
    "tirita": dict(
        dura=2.8, **brazos([(0, 0, 0, 0), (.25, 66, 44, 0), *ondas(.35, 2.3, 9, (70, 46, 0), (62, 42, 0)), (2.8, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.25, 16, 0, 0), *ondas(.35, 2.3, 9, (16, 5, 0), (16, -5, 0)), (2.8, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.3, 12, 0, 0), (2.3, 12, 0, 0), (2.8, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.35, 2.3, 9, (2.5, 0, .5), (-2.5, 0, -.5)), (2.8, 0, 0, 0)], piernas=[(0, 0, 0, 0), *ondas(.3, 2.4, 9, (0, 5, 0), (0, -5, 0)), (2.8, 0, 0, 0)], golpes=[(.1, 0), (.15, 1)]),
    # Se sacude el agua de encima.
    "sacude": dict(
        dura=2.0, **brazos([(0, 0, 0, 0), (.2, 40, 0, 50), *ondas(.3, 1.6, 6, (44, -6, 58), (36, 10, 18)), (2.0, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), *ondas(.2, 1.6, 5, (12, 30, 6), (12, -30, -6)), (2.0, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.25, 12, 0, 0), (1.6, 12, 0, 0), (2.0, 0, 0, 0)],
        raiz=[(0, 0, 0, 0), *ondas(.3, 1.6, 4, (12, 0, 0), (-12, 0, 0)), (2.0, 0, 0, 0)], golpes=[(.2, 0), (.5, 1), (.8, 0), (1.1, 1)]),
    # La jota, solo con las castañuelas (Jota.java): los brazos en arco, un salto en cada tiempo y la pierna que va delante cambia en el aire.
    "jota": dict(
        dura=3.6, derecho=[(0, 0, 0, 0), (.2, 30, 0, 110), *ondas(.4, 3.2, 7, (18, 0, 164), (34, 0, 138)), (3.6, 0, 0, 0)], izquierdo=[(0, 0, 0, 0), (.2, 30, 0, 110), *ondas(.4, 3.2, 7, (34, 0, 138), (18, 0, 164)), (3.6, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), *ondas(.4, 3.2, 7, (-7, 14, 7), (-7, -14, -7)), (3.6, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.3, -6, 0, 0), (3.2, -6, 0, 0), (3.6, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), *ondas(.2, 3.4, 8, (4, 30, 0), (4, -30, 0)), (3.6, 0, 0, 0)], raiz=pasos(3.6, .4, 16, 3, 2.5), golpes=[(.2, 0), (.6, 1), (1.0, 0), (1.4, 1), (1.8, 0), (2.2, 1), (2.6, 0), (3.0, 1)]),
    # Una vuelta entera a cada lado, sin dejar de saltar.
    "vuelta": dict(
        dura=3.6, **brazos([(0, 0, 0, 0), (.2, 26, 0, 120), *ondas(.4, 3.2, 7, (12, 0, 168), (22, 0, 156)), (3.6, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), *ondas(.4, 3.2, 3, (-10, 10, 8), (-10, -10, -8)), (3.6, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.3, -7, 0, 0), (3.2, -7, 0, 0), (3.6, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), *ondas(.2, 3.4, 8, (6, 22, 0), (6, -22, 0)), (3.6, 0, 0, 0)],
        raiz=[(t, round(360 * (min(t, 1.6) / 1.6 if t <= 1.8 else max(0, 3.4 - t) / 1.6), 1) if t <= 3.4 else 0, y, 0) for t, _, y, _ in saltos(*[(round(i * .4, 1), .36, 3) for i in range(9)])], golpes=[(.2, 0), (.6, 1), (1.0, 0), (1.4, 1), (1.8, 0), (2.2, 1), (2.6, 0), (3.0, 1)]),
    # Coge impulso y empuja con las dos manos.
    "empuja": dict(
        dura=1.3, **brazos([(0, 0, 0, 0), (.18, 58, 0, 26), (.3, 92, 4, 0), (.62, 94, 4, 0), (.85, 40, 0, 10), (1.3, 0, 0, 0)]),
        cabeza=[(0, 0, 0, 0), (.18, 8, 0, 0), (.3, -10, 0, 0), (.8, -6, 0, 0), (1.3, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.18, -14, 0, 0), (.3, 24, 0, 0), (.65, 22, 0, 0), (1.3, 0, 0, 0)],
        piernas=[(0, 0, 0, 0), (.18, 0, 8, 0), (.3, 0, 30, 0), (.7, 0, 28, 0), (1.3, 0, 0, 0)], golpes=[(.25, 0), (.3, 1)]),
    # Sigue una pompa con la mirada y la explota con el dedo.
    "pincha": dict(
        dura=2.4, izquierdo=[(0, 0, 0, 0), (.3, 96, -6, 10), (.58, 112, -4, 6), (.7, 148, 0, 4), (.85, 130, -4, 8), (1.25, 120, 14, 4), (1.38, 156, 18, 0), (1.55, 130, 12, 4), (2.4, 0, 0, 0)],
        cabeza=[(0, 0, 0, 0), (.25, -24, -10, 0), (.6, -28, -8, 0), (1.2, -24, 14, 0), (1.6, -26, 10, 0), (1.9, 6, 0, 8), (2.4, 0, 0, 0)], tronco=[(0, 0, 0, 0), (.5, -4, 0, 0), (.7, 8, 0, 0), (1.1, -2, 0, 0), (1.38, 9, 0, 0), (2.4, 0, 0, 0)],
        raiz=saltos((.55, .32, 3), (1.25, .32, 3)), golpes=[(.55, 1), (1.3, 1)]),
}


def claves(a, parte):
    """Las de un hueso, como las gasta el juego: el brazo derecho y el izquierdo llevan los signos cambiados."""
    l = a.get(parte, [])
    if parte == "derecho":
        return [(t, -x, -y, z) for t, x, y, z in l]
    if parte == "izquierdo":
        return [(t, -x, y, -z) for t, x, y, z in l]
    return l


def en(l, t):
    if not l:
        return (0, 0, 0)
    if t <= l[0][0]:
        return l[0][1:]
    for a, b in zip(l, l[1:]):
        if t < b[0]:
            q = (t - a[0]) / max(b[0] - a[0], 1e-6)
            q = q * q * (3 - 2 * q)
            return tuple(u + (v - u) * q for u, v in zip(a[1:], b[1:]))
    return l[-1][1:]


PARTES = ("derecho", "izquierdo", "cabeza", "tronco", "raiz", "piernas")


def java():
    def cifra(v):
        return int(v) if v == int(v) else round(v, 3)
    salida = []
    for n, a in ADEMANES.items():
        q = {"nombre": n, "dura": a["dura"]}
        for p in PARTES:
            if p in a:
                q[p] = [[cifra(v) for v in k] for k in claves(a, p)]
        for p in ("vuelta", "golpes", "agacha"):
            if p in a:
                q[p] = a[p]
        salida.append(q)
    return salida


def bedrock(primero):
    """Las animaciones y el mando que elige cuál se hace, con «gesto»: dos números por gesto, para que empiece otra vez aunque se repita."""
    animaciones, estados = {}, {"nada": {"transitions": []}}
    for i, (n, a) in enumerate(ADEMANES.items()):
        huesos = {h: {"rotation": {}, "position": {}} for h in ("rightArm", "leftArm", "head", "cintura", "raiz", "rightLeg", "leftLeg")}
        for k in range(round(a["dura"] / CADA) + 1):
            t = round(min(k * CADA, a["dura"]), 3)
            peso = min(1, t / ENTRA, (a["dura"] - t) / ENTRA)
            agachado = max([min(1, max(0, (t - d + .05) / .1), max(0, (h + .05 - t) / .1)) for d, h in a.get("agacha", ())] or [0]) if n in ("imita", "oidos") else 0
            d, z, c, tr, ra, pi = (en(claves(a, p), t) for p in PARTES)
            inclina = tr[0] + 28 * agachado
            giro = ra[0] + 360 * suave(a["vuelta"], t) if "vuelta" in a else ra[0]
            # Lo que lleva en la mano le tiene el brazo derecho algo levantado: ver «en_mano».
            huesos["rightArm"]["rotation"][t] = [d[0] - inclina + 18 * peso if a.get("derecho") else -inclina, d[1], d[2]]
            huesos["leftArm"]["rotation"][t] = [z[0] - inclina, z[1], z[2]]
            huesos["head"]["rotation"][t] = [c[0] - inclina, c[1], c[2]]
            huesos["cintura"]["rotation"][t] = [inclina, 0, 0]
            huesos["raiz"]["rotation"][t] = [0, giro, 0]
            huesos["raiz"]["position"][t] = [-ra[2], ra[1], 0]
            huesos["rightLeg"]["rotation"][t] = [-pi[1], 0, pi[0]]
            huesos["leftLeg"]["rotation"][t] = [pi[1], 0, -pi[0]]
        limpio = {}
        for h, canales in huesos.items():
            q = {}
            for canal, v in canales.items():
                v = {t: [round(x, 1) + 0.0 for x in p] for t, p in v.items()}
                if any(any(p) for p in v.values()):
                    ts = list(v)
                    # Sobran las que están en la línea recta entre sus vecinas.
                    q[canal] = {f"{t:g}" if t else "0.0": p for j, (t, p) in enumerate(v.items()) if j in (0, len(ts) - 1) or any(abs(2 * p[e] - v[ts[j - 1]][e] - v[ts[j + 1]][e]) > .15 for e in range(3))}
            if q:
                limpio[h] = q
        animaciones[f"a_{n}"] = {"animation_length": a["dura"], "bones": limpio}
        for par in (0, 1):
            cual = f"q.property('calvoscraft:gesto') {{}} {primero + 2 * i + par}"
            estados["nada"]["transitions"].append({f"{n}_{par}": cual.format("==")})
            estados[f"{n}_{par}"] = {"animations": [f"a_{n}"], "transitions": [{"nada": cual.format("!=")}], "blend_transition": 0.1}
    return animaciones, {"initial_state": "nada", "states": estados}


def suave(tramo, t):
    q = min(1, max(0, (t - tramo[0]) / (tramo[1] - tramo[0])))
    return q * q * (3 - 2 * q)


def lamina(archivo, pasos=6):
    """Muñecos de cajas, con la misma cuenta que cliente/Ademanes.java."""
    import numpy as np
    from PIL import Image, ImageDraw

    def rot(x, y, z):
        x, y, z = (math.radians(v) for v in (x, y, z))
        rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
        ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
        rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
        return rz @ ry @ rx

    ve = rot(-14, 0, 0) @ rot(0, 28, 0)
    W, H = 150, 176
    im = Image.new("RGB", (W * pasos + 90, H * len(ADEMANES)), (232, 236, 244))
    d = ImageDraw.Draw(im)
    for f, (n, a) in enumerate(ADEMANES.items()):
        d.text((6, f * H + 80), n, fill=(20, 30, 60))
        for c in range(pasos):
            t = a["dura"] * (c + .5) / pasos
            de, iz, ca, tr, ra, pi = (en(claves(a, p), t) for p in PARTES)
            inc = math.radians(tr[0])
            sube = lambda y: (0, 12 - (12 - y) * math.cos(inc), -(12 - y) * math.sin(inc))
            giro = rot(0, ra[0] + (360 * suave(a["vuelta"], t) if "vuelta" in a else 0), 0)
            cajas = [((-4, 0, -2), (8, 12, 4), sube(0), (tr[0], 0, 0), (70, 110, 200)), ((-4, -8, -4), (8, 8, 8), sube(0), ca, (240, 190, 150)),
                     ((-3, -2, -2), (4, 12, 4), (-5, *sube(2)[1:]), de, (200, 80, 80)), ((-1, -2, -2), (4, 12, 4), (5, *sube(2)[1:]), iz, (80, 170, 100)),
                     ((-2, 0, -2), (4, 12, 4), (-1.9, 12, 0), (-pi[1], 0, pi[0]), (60, 60, 80)), ((-2, 0, -2), (4, 12, 4), (1.9, 12, 0), (pi[1], 0, -pi[0]), (80, 80, 100)),
                     ((-2, -5, -4.4), (4, 2, .4), sube(0), ca, (30, 30, 30))]
            caras = []
            for o, s, eje, g, col in cajas:
                m = rot(*g)
                v = [giro @ (m @ np.array([o[i] + s[i] * q[i] for i in range(3)]) + np.array(eje)) - np.array([ra[2], ra[1], 0]) for q in [(x, y, z) for x in (0, 1) for y in (0, 1) for z in (0, 1)]]
                v = [ve @ p for p in v]
                for cara, luz in (((0, 1, 3, 2), .8), ((4, 5, 7, 6), .8), ((0, 1, 5, 4), 1.1), ((2, 3, 7, 6), .6), ((0, 2, 6, 4), 1), ((1, 3, 7, 5), .7)):
                    caras.append((np.mean([v[i][2] for i in cara]), [v[i] for i in cara], tuple(min(255, int(x * luz)) for x in col)))
            x0, y0 = 90 + W * (c + .5), f * H + 66
            for _, ps, col in sorted(caras, key=lambda q: -q[0]):
                d.polygon([(x0 + p[0] * 3.6, y0 + p[1] * 3.6) for p in ps], fill=col, outline=(20, 20, 30))
    im.save(archivo)


if __name__ == "__main__":
    for n, a in ADEMANES.items():
        for p in PARTES:
            l = a.get(p, [])
            assert all(x[0] < y[0] or x == y for x, y in zip(l, l[1:])) or p == "raiz", f"{n}, {p}: los segundos van desordenados"
            assert not l or l[-1][0] <= a["dura"] + 1e-6, f"{n}, {p}: se sale de lo que dura"
    (DATOS / "ademanes.json").write_text("[\n" + ",\n".join(json.dumps(q, ensure_ascii=False, separators=(",", ":")) for q in java()) + "\n]\n")
    print(len(ADEMANES), "gestos")
    if "--ver" in sys.argv:
        lamina(sys.argv[sys.argv.index("--ver") + 1])
