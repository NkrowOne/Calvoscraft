#!/usr/bin/env python3
"""Los soportes con los que cada uno expone sus objetos en su parcela (ver Expositor.java), y las medidas de todo lo que se puede exponer.

    python3 herramientas/esculpir_expositor.py            los soportes y las medidas
    python3 herramientas/esculpir_expositor.py --comprobar    dice si las medidas son de modelos anteriores
    python3 herramientas/esculpir_expositor.py medidas    solo las medidas: al añadir o cambiar un arma, un instrumento, un juguete, un gorro o una mochila

Medidas de los soportes en píxeles, 16 por bloque, desde el centro del suelo (o de la pared). El frente mira al norte. Dónde apoya el objeto en cada uno, también en Expositor.Soporte.
"""
import json
import sys

import numpy as np

import generar_iconos_objeto
from escultor import RES, giro
from liso import Liso, arco, girar

NOGAL, MARMOL, LATON = (98, 62, 40), (190, 184, 172), dict(c=(214, 168, 82), brillo=.45, metal=.5)
FIELTRO, VIDRIO = (30, 42, 84), (206, 228, 240)
DATOS = RES.parents[1] / "calvoscraft" / "expositor.json"


def veta(a, b, P):
    """A lo largo del lado más largo de cada cara."""
    largo, corto = (a, b) if np.ptp(a) >= np.ptp(b) else (b, a)
    return 1 - .13 * (np.sin(corto * 5.5 + np.sin(largo * .5 + P.sum(-1).mean()) * 1.1) > .45) - .07 * (np.sin(corto * 11 + largo * .25) > .7)


def vetas(a, b, P):
    """Las del mármol: pocas, grises y en diagonal."""
    t = P[..., 0] * .55 + P[..., 1] * .8 + P[..., 2] * .4
    return 1 - .12 * (np.abs(np.sin(t * .42 + np.sin(P[..., 1] * .6 + P[..., 0] * .35) * 1.2)) < .1) - .04 * (np.sin(t * 1.7) > .6)


def tela(a, b, P):
    return .94 + .06 * ((np.floor(a * 2) + np.floor(b * 2)) % 2)


MADERA, PIEDRA, PANO = dict(c=NOGAL, brillo=.14, pinta=veta), dict(c=MARMOL, brillo=.12, pinta=vetas), dict(c=FIELTRO, pinta=tela)


def placa(l, y, z):
    """La chapa del nombre: las letras las pone el juego."""
    l.caja((0, y, z), (4.6, 1.15, .2), dict(LATON, c=(150, 112, 50)), sin="s")
    l.caja((0, y, z - .12), (4.25, .82, .2), dict(c=(30, 28, 32), brillo=.2), sin="s")


def peana():
    """Una columna baja de mármol con zócalo de nogal y cojín de terciopelo."""
    l = Liso(2, "todos")
    l.caja((0, 1, 0), (7, 1, 7), MADERA, canto=.35, filo=.12)
    l.caja((0, 2.25, 0), (6.2, .3, 6.2), LATON, sin="b")
    l.caja((0, 6.4, 0), (5.2, 4, 5.2), PIEDRA, sin="ab")
    for x in (-1, 1):  # las esquinas, rematadas en latón
        for z in (-1, 1):
            l.caja((x * 5.1, 6.4, z * 5.1), (.35, 4, .35), LATON, sin="ab")
    l.caja((0, 10.6, 0), (6.1, .3, 6.1), LATON)
    l.caja((0, 11.6, 0), (6.7, .8, 6.7), PIEDRA, canto=.3, sin="")
    l.caja((0, 12.75, 0), (5.3, .5, 5.3), PANO, canto=.35, sin="b")
    for x in (-1, 1):
        for z in (-1, 1):
            l.bolita((x * 5.3, 12.75, z * 5.3), .5, LATON, px=3)
    placa(l, 6.6, -5.3)
    return l


#: Del suelo al techo de la vitrina, y lo que mide por dentro: también en Expositor.Soporte.
MUEBLE, TECHO = 9.4, 30.6


def vitrina():
    """Un mueble de nogal con los cantos de latón; encima, la urna."""
    l = Liso(2, "todos")
    l.caja((0, .7, 0), (6.6, .7, 6.6), dict(c=(38, 28, 24)), sin="a")
    l.caja((0, 4.9, 0), (7.4, 3.7, 7.4), MADERA, canto=.3, sin="a")
    l.caja((0, 4.9, -7.45), (6.3, 2.7, .12), dict(MADERA, c=(118, 76, 48)), sin="s", filo=.14)
    l.caja((0, 8.9, 0), (7.75, .5, 7.75), LATON, canto=.2)
    l.cara((0, 9.45, 0), (1, 0, 0), (0, 0, 1), 13.8, 13.8, PANO)
    for x in (-1, 1):
        for z in (-1, 1):
            l.caja((x * 7.2, (MUEBLE + TECHO) / 2, z * 7.2), (.3, (TECHO - MUEBLE) / 2, .3), LATON, sin="ab")
    for s in (-1, 1):  # el marco de arriba, abierto: por él entra la luz
        l.caja((0, TECHO, s * 7.2), (7.5, .4, .4), LATON)
        l.caja((s * 7.2, TECHO, 0), (.4, .4, 6.8), LATON, sin="ns")
    placa(l, 4.9, -7.62)
    return l


def cristal():
    """Los cuatro vidrios y el de arriba, en un modelo aparte: así el objeto de dentro se dibuja antes."""
    l = Liso(4, "todos")
    alto, medio = TECHO - MUEBLE, (TECHO + MUEBLE) / 2

    def brillo(a, b, P):
        t = a + b * .55
        k = np.exp(-((t + 2.6) / 1.1) ** 2) + .7 * np.exp(-((t - .4) / .45) ** 2)
        return np.dstack([np.full(a.shape, c, float) for c in VIDRIO] + [14 + 54 * k])

    def techo(a, b, P):
        return np.dstack([np.full(a.shape, c, float) for c in VIDRIO] + [np.full(a.shape, 24.)])

    m = dict(c=VIDRIO, luz=False, pinta=brillo)
    for n in ((0, 0, -1), (0, 0, 1), (1, 0, 0), (-1, 0, 0)):
        l.hoja(np.array(n) * 7.2 + (0, medio, 0), n, 13.8, alto - .8, m)
    l.hoja((0, TECHO, 0), (0, 1, 0), 13.6, 13.6, dict(m, pinta=techo))
    return l


def pared():
    """Un panel de nogal con las esquinas en chaflán, un filete de latón y el fondo de terciopelo. El centro es el de la pared; la pared, al sur."""
    l = Liso(2, "todos")

    def octogono(r, c):
        return [(r, -r + c), (r, r - c), (r - c, r), (-r + c, r), (-r, r - c), (-r, -r + c), (-r + c, -r), (r - c, -r)]

    l.plancha(octogono(7.6, 2.4), 6.6, 8, MADERA, canto=MADERA, sin="s", filo=.16, bisel=.7)
    l.plancha([octogono(6.5, 1.95), octogono(5.9, 1.75)[::-1]], 6.3, 6.7, LATON, sin="s")
    l.plancha(octogono(5.95, 1.77), 6.5, 6.6, PANO, sin="sc")
    return l


PIEZAS = {"peana": (peana, 16), "vitrina": (vitrina, 16), "vitrina_cristal": (cristal, 16), "pared": (pared, 0)}

#: Cómo se ven en los menús; el cristal solo no sale en ninguno.
MENU = {"peana": [24, 212, 0], "vitrina": [20, 212, 0], "pared": [12, 205, 0]}


# --- Las medidas ---------------------------------------------------------------------------------------------------

def modelos(m):
    """Los que se ven fuera de los menús y sin usar el objeto."""
    if not isinstance(m, dict):
        return
    if m.get("type") in ("minecraft:model", "model"):
        yield m["model"]
    elif m.get("type") in ("minecraft:select", "select"):
        yield from modelos(m.get("fallback"))
    elif m.get("type") in ("minecraft:condition", "condition"):
        yield from modelos(m["on_false"])
    elif m.get("type") in ("minecraft:composite", "composite"):
        for q in m["models"]:
            yield from modelos(q)
    elif m.get("type") in ("minecraft:range_dispatch", "range_dispatch"):
        yield from modelos(m.get("fallback") or m["entries"][0]["model"])


def medir(nombre):
    """Lo que ocupa, en píxeles desde su centro: x0, y0, z0, x1, y1 y z1. Nada, si no es una escultura."""
    lo, hi = np.full(3, np.inf), np.full(3, -np.inf)
    for m in modelos(json.loads((RES / f"items/{nombre}.json").read_text())["model"]):
        if not m.startswith("calvoscraft:"):
            continue
        for e in json.loads((RES / f"models/{m.split(':')[1]}.json").read_text()).get("elements", []):
            a, b = np.array(e["from"], float), np.array(e["to"], float)
            p = np.array([[(a, b)[i][0], (a, b)[j][1], (a, b)[k][2]] for i in (0, 1) for j in (0, 1) for k in (0, 1)])
            r = e.get("rotation")
            if r:
                o = np.array(r["origin"], float)
                p = (p - o) @ girar({k: v for k, v in r.items() if k in ("axis", "angle", "x", "y", "z")}).T + o
            lo, hi = np.minimum(lo, p.min(0)), np.maximum(hi, p.max(0))
    return None if np.isinf(lo[0]) else [round(float(v), 1) for v in (*(lo - 8), *(hi - 8))]


def medidas():
    salen = {}
    for f in sorted([*(RES / "items/arma").glob("*.json"), *(RES / "items").glob("gorro_*.json"), *(RES / "items/mochila").glob("*.json"), *(RES / "items/consumible").glob("*.json")]):
        n = str(f.relative_to(RES / "items"))[:-5]
        m = medir(n)
        if m:
            salen[n] = m
    return salen


def texto():
    return "{\n" + ",\n".join(f'\t"{n}": {json.dumps(m)}' for n, m in medidas().items()) + "\n}\n"


if __name__ == "__main__":
    if sys.argv[1:] == ["--comprobar"]:
        sys.exit(None if DATOS.read_text() == texto() else "Las medidas de expositor.json son de modelos anteriores. Ejecuta python3 herramientas/esculpir_expositor.py medidas")
    if sys.argv[1:] != ["medidas"]:
        for n, (f, eje) in PIEZAS.items():
            print("%s: %d rectángulos, textura de %s" % (n, *f().escribir(f"expositor/{n}", eje=(0, eje, 0))))
            if n in MENU:
                m = RES / f"models/item/expositor/{n}.json"
                m.write_text(json.dumps(json.loads(m.read_text()) | {"display": {"gui": {"rotation": MENU[n]}}}, separators=(",", ":")) + "\n")
        generar_iconos_objeto.main()
    DATOS.write_text(texto())
    print(len(json.loads(DATOS.read_text())), "medidas")
