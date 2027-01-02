#!/usr/bin/env python3
"""Los soportes con los que cada uno expone sus objetos en su parcela (ver Expositor.java), y la postura de cada objeto en cada uno.

    python3 herramientas/esculpir_expositor.py            los soportes y las posturas
    python3 herramientas/esculpir_expositor.py --comprobar    dice si las posturas son de modelos anteriores
    python3 herramientas/esculpir_expositor.py medidas    solo las posturas: al añadir o cambiar un arma, un instrumento, un juguete, un gorro o una mochila

Lo importante es el objeto: los soportes llevan solo piedra clara, latón fino y una sombra debajo, y ninguno es más ancho que un bloque. Lo alargado se cuelga derecho, en un marco de dos bloques.
Medidas en píxeles, 16 por bloque, desde el centro del suelo (o de la pared). El frente mira al norte.
"""
import json
import sys

import numpy as np

import generar_iconos_objeto
from escultor import RES, giro
from liso import Liso, girar

PIEDRA, LATON, CHAPA = dict(c=(196, 178, 150), grano=0), dict(c=(168, 126, 66), brillo=.35, metal=.45, grano=0), dict(c=(190, 148, 84), brillo=.35, metal=.45, grano=0)
SOMBRA, NOGAL, LINO = dict(c=(34, 29, 27), grano=0), dict(c=(58, 38, 27), brillo=.12, grano=0), dict(c=(246, 226, 188), luz=True)
FOCO, VIDRIO = dict(c=(255, 240, 206), luz=True), (112, 126, 136)
DATOS = RES.parents[1] / "calvoscraft" / "expositor.json"


def travertino(P):
    """Capas tumbadas, casi del mismo tono, y algún poro."""
    x, y = P[..., 0] + P[..., 2], P[..., 1]
    t = y + .35 * np.sin(x * .5 + y * .2) + .2 * np.sin(x * 1.3)
    capas = np.sin(t * 2.1) + .6 * np.sin(t * 4.7 + 1) + .4 * np.sin(t * 9.1 + 2)
    return 1 + .035 * capas - .1 * ((np.sin(t * 3.3 + 1.3 * np.sin(x * .9)) > .93) & (np.sin(x * 1.9 + t * 3) > .2))


def piedra(y0, y1, baja=.16):
    """Un poco más oscura hacia el suelo."""
    return lambda a, b, P: travertino(P) * (1 - baja * np.clip((y1 - P[..., 1]) / (y1 - y0), 0, 1) ** 1.5)


def tapa(r):
    """La cara de arriba, con la sombra de lo que tiene encima."""
    return lambda a, b, P: .8 * travertino(P) * (1 - .3 * np.exp(-(np.hypot(P[..., 0], P[..., 2]) / r) ** 2))


def zocalo(l, r, y):
    """De la peana y de la vitrina: un bloque de piedra que no llega a tocar el suelo."""
    l.caja((0, .5, 0), (r - .8, .5, r - .8), SOMBRA, sin="ab")
    l.caja((0, (1 + y) / 2, 0), (r, (y - 1) / 2, r), PIEDRA, canto=.2, sin="a", pinta=piedra(1, y))


def placa(l, y, z, w):
    """La chapa del nombre: las letras las pone el juego (Expositor.Vista.placa)."""
    l.caja((0, y, z), (w, .8, .14), CHAPA, sin="s", px=5, pinta={"n": lambda a, b, P: np.where(np.minimum(w - np.abs(a), .8 - np.abs(b)) < .16, 1.22, .98 + .05 * np.sin(b * 9))})


PEANA, R_PEANA = 17, 4.9


def peana():
    l = Liso(2, "todos")
    zocalo(l, R_PEANA, PEANA - 1.9)
    l.caja((0, PEANA - 1.65, 0), (R_PEANA - .3, .25, R_PEANA - .3), LATON, sin="ab")
    losa = piedra(0, 1, 0)
    l.caja((0, PEANA - .7, 0), (R_PEANA, .7, R_PEANA), PIEDRA, canto=.2, pinta={k: losa for k in "nsoeb"} | {"a": tapa(4)})
    placa(l, PEANA - 4.4, -R_PEANA - .08, 4.4)
    return l


MUEBLE, TECHO, R_VITRINA = 9.2, 31.4, 6.9


def vitrina():
    """El mismo zócalo, más ancho, y una urna con la luz en el techo."""
    l = Liso(2, "todos")
    r = R_VITRINA
    zocalo(l, r, MUEBLE - .7)
    l.caja((0, MUEBLE - .45, 0), (r - .3, .25, r - .3), SOMBRA, sin="ab")
    l.caja((0, MUEBLE - .12, 0), (r, .16, r), LATON, sin="a")
    l.cara((0, MUEBLE + .04, 0), (1, 0, 0), (0, 0, 1), 2 * r, 2 * r, dict(c=(1, 1, 1), luz=True), lambda a, b, P: np.array((88, 74, 58.)) * (1.5 - .95 * np.clip(np.hypot(a, b) / 8.2, 0, 1))[..., None])
    l.caja((0, TECHO - .4, 0), (r, .4, r), LATON, canto=.12, pinta={"a": lambda a, b, P: .55 + .1 * np.clip((a - b) / 14, -1, 1)})
    l.cara((0, TECHO - .84, 0), (1, 0, 0), (0, 0, -1), 2 * r - 2.4, 2 * r - 2.4, FOCO)
    for x in (-1, 1):
        for z in (-1, 1):
            l.caja((x * (r - .16), (MUEBLE + TECHO - .8) / 2, z * (r - .16)), (.13, (TECHO - .8 - MUEBLE) / 2, .13), LATON, sin="ab")
    placa(l, 4.75, -r - .08, 5.2)
    return l


def cristal():
    """Los cuatro vidrios, en un modelo aparte: así el objeto de dentro se dibuja antes. Arriba recogen la luz del techo.

    El juego no dibuja lo que tiene menos de 26 de opacidad: lo más transparente es 27, y el color oscuro hace que apenas se note."""
    l = Liso(3, "todos")
    a, b = MUEBLE + .04, TECHO - .8

    def brillo(u, v, P):
        luz = np.clip((P[..., 1] - a) / (b - a), 0, 1) ** 2.2
        reflejo = np.exp(-((u + v * .42 + 2.2) / 1.5) ** 2) * .35
        k = np.clip(luz + reflejo, 0, 1)
        return np.dstack([c * k + d * (1 - k) for c, d in zip((255, 244, 216), VIDRIO)] + [27 + 24 * luz])

    for n in ((0, 0, -1), (0, 0, 1), (1, 0, 0), (-1, 0, 0)):
        l.hoja(np.array(n) * 6.72 + (0, (a + b) / 2, 0), n, 13.2, b - a, dict(c=VIDRIO, luz=True, pinta=brillo))
    return l


def pie():
    """Donde se sujeta lo que acaba en punta."""
    l = Liso(3, "todos")
    l.torno([(0, 2.2), (.35, 2.1), (.55, 1.6), (.7, 1.25), (1.4, 1.25)], dict(LATON, c=(136, 102, 54)), 12)
    l.tronco((0, 1.39, 0), (0, 1.4, 0), 1.25, 1.25, LATON, 12, "b", tapa=lambda a, b, P: np.full(a.shape, .45))
    return l


#: El ancho de los marcos y el fondo de lino: lo que hay del centro del bloque a la pared son 8.
MARCO, FONDO = 15, 6.9


def marco(alto):
    """De nogal oscuro con un filete de latón; dentro, lino claro, para que se vea cualquier objeto, y una lámpara encima. El centro es el del bloque (o el de los dos); la pared, al sur."""
    l = Liso(2, "todos")
    w, h, g, z = MARCO / 2, alto / 2, .9, 5.4
    for s in (-1, 1):
        l.caja((0, s * (h - g / 2), (z + 8) / 2), (w, g / 2, (8 - z) / 2), NOGAL, sin="s", filo=.1)
        l.caja((s * (w - g / 2), 0, (z + 8) / 2), (g / 2, h - g, (8 - z) / 2), NOGAL, sin="sab", filo=.1)
        l.caja((0, s * (h - g - .18), (z + 8.5) / 2), (w - g, .18, (7.5 - z) / 2), LATON, sin="s")
        l.caja((s * (w - g - .18), 0, (z + 8.5) / 2), (.18, h - g - .36, (7.5 - z) / 2), LATON, sin="sab")

    def lino(a, b, P):
        lejos = np.hypot(a / (MARCO * .62), (h - 1 + b) / (alto * .95))  # del foco
        borde, arriba = np.minimum(w - 1.25 - np.abs(a), h - 1.25 - np.abs(b)), np.clip(h - 1.25 + b, 0, 9)
        luz = 1.06 - .36 * np.clip(lejos, 0, 1.3) ** 1.25
        return luz * (1 - .16 * np.exp(-np.clip(borde, 0, 9) / .9)) * (1 - .22 * np.exp(-arriba / .7)) * (.985 + .015 * ((np.floor(a * 2) + np.floor(b * 2)) % 2))

    l.cara((0, 0, FONDO), (-1, 0, 0), (0, -1, 0), 2 * (w - g), 2 * (h - g), LINO, lino)
    l.tronco((-3.6, h + .2, 3), (3.6, h + .2, 3), .55, .55, LATON, 10, "ab")
    l.tubo([(0, h - .4, 6.2), (0, h + .6, 5.3), (0, h + .45, 3.2)], .24, LATON, 6, "")
    l.cara((0, h - .36, 3), (1, 0, 0), (0, 0, -1), 6.4, .6, FOCO)
    placa(l, 2.5 - h, FONDO - .1, 4.6)
    return l


#: Los de pie ocupan dos bloques, y el marco alto también.
PIEZAS = {"peana": (peana, 16), "vitrina": (vitrina, 16), "vitrina_cristal": (cristal, 16), "pie": (pie, 0), "pared": (lambda: marco(15), 0), "pared_alta": (lambda: marco(30), 0)}

#: Cómo se ven en los menús; los demás no salen en ninguno.
MENU = {"peana": [20, 212, 0], "vitrina": [20, 212, 0], "pared": [12, 205, 0]}


# --- Las posturas --------------------------------------------------------------------------------------------------

#: Lo que se apoya al revés de como se lleva: la trompeta, sobre la campana.
DEL_REVES = {"arma/trompeta"}
#: De pie en el suelo, a mayor tamaño; lo demás no pasa de 19 píxeles de ancho.
GRANDES = {"arma/piano": 33}
#: Un objeto de Minecraft es un dibujo plano, en diagonal: esto ocupa al ponerlo derecho. Y lo que no está en la lista.
OTROS = {"plano": (-3.5, -10.5, -.5, 3.5, 10.5, .5), "otro": (-8, -8, -8, 8, 8, 8)}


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


def puntos(nombre):
    """Las esquinas de cada pieza de su escultura, en píxeles desde su centro y tal como las gira el juego. Nada, si no es una escultura."""
    l = []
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
            l.append((p - 8) * (-1, 1, -1))
    return np.concatenate(l) if l else None


def cabe(d, ancho, alto, hondo, tope):
    return min(tope, ancho / d[0], alto / d[1], hondo / d[2])


def postura(p, punta=False, grande=19, reves=False):
    """Dónde va en cada soporte: x, y, z, lo que se gira (180 o 0) y la escala. @param punta si es una espada, que va con la punta hacia abajo"""
    if punta or reves:
        p = p * (-1, -1, 1)
    lo, hi = p.min(0), p.max(0)
    d, medio = np.maximum(hi - lo, .5), (lo + hi) / 2
    pisa = p[p[:, 1] < lo[1] + max(.5, d[1] * .03)]
    suelo, ancho = (pisa.min(0) + pisa.max(0)) / 2, np.ptp(pisa, 0)
    l, gira = {}, 180 if punta or reves else 0
    for n, base, r, alto in (("peana", PEANA, 5.6, 14.5), ("vitrina", MUEBLE, 5.3, 19)):
        e = cabe(d, 2 * r, alto, 2 * r, 1.05)
        # En el centro, lo que pisa; lo que asome por un lado, hasta el borde.
        c = [float(np.clip(-suelo[i] * e, -r - lo[i] * e, r - hi[i] * e)) for i in (0, 2)]
        en_pie = max(ancho[0], ancho[2]) * e < 2.3 or punta
        l[n] = [c[0], base + (.7 if en_pie else 0) - lo[1] * e, c[1], gira, e]
        if en_pie:
            l[n + "_pie"] = [c[0] + suelo[0] * e, base, c[1] + suelo[2] * e]
    e = cabe(d, 11.4, 21.5, 9, 1.05)
    alta = d[1] > 1.35 * d[0] and d[1] * e > 13
    e = e if alta else cabe(d, 11, 9.1, 9, 1.05)
    l["alta"] = bool(alta)
    l["pared"] = [-medio[0] * e, (1 if alta else 1.2) - medio[1] * e, -FONDO + .15 - lo[2] * e, gira, e]
    e = cabe(d, grande, 30, grande, .8)
    l["suelo"] = [-medio[0] * e, -lo[1] * e, -medio[2] * e, gira, e]
    return {k: v if k == "alta" else [round(float(x), 3) for x in v] for k, v in l.items()}


def posturas():
    salen = {}
    for n, m in OTROS.items():
        p = np.array([[m[i], m[j], m[k]] for i in (0, 3) for j in (1, 4) for k in (2, 5)], float)
        salen[n], salen[n + "|punta"] = postura(p), postura(p, True)
    for f in sorted([*(RES / "items/arma").glob("*.json"), *(RES / "items").glob("gorro_*.json"), *(RES / "items/mochila").glob("*.json")]):
        n = str(f.relative_to(RES / "items"))[:-5]
        p = puntos(n)
        if p is not None:
            salen[n] = postura(p, False, GRANDES.get(n, 19), n in DEL_REVES)
            if n.startswith("arma/"):
                salen[n + "|punta"] = postura(p, True)
    return salen


def texto():
    return "{\n" + ",\n".join(f'\t"{n}": {json.dumps(m, separators=(",", ":"))}' for n, m in posturas().items()) + "\n}\n"


if __name__ == "__main__":
    if sys.argv[1:] == ["--comprobar"]:
        sys.exit(None if DATOS.read_text() == texto() else "Las posturas de expositor.json son de modelos anteriores. Ejecuta python3 herramientas/esculpir_expositor.py medidas")
    if sys.argv[1:] != ["medidas"]:
        for n, (f, eje) in PIEZAS.items():
            print("%s: %d rectángulos, textura de %s" % (n, *f().escribir(f"expositor/{n}", eje=(0, eje, 0))))
            if n in MENU:
                m = RES / f"models/item/expositor/{n}.json"
                m.write_text(json.dumps(json.loads(m.read_text()) | {"display": {"gui": {"rotation": MENU[n]}}}, separators=(",", ":")) + "\n")
        generar_iconos_objeto.main()
    DATOS.write_text(texto())
    print(len(json.loads(DATOS.read_text())), "posturas")
