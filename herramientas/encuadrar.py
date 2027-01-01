#!/usr/bin/env python3
"""El icono del inventario: cada objeto, centrado y entero dentro de su casilla.

  python3 herramientas/encuadrar.py            corrige los de models/item/arma que se salen o quedan a un lado
  python3 herramientas/encuadrar.py --mirar    solo dice cuáles son

Lo llaman solos los generadores de armas, juguetes y aspectos. Los gorros de la Calvomática llevan aquí también su postura (generar_gorros.py).
"""
import json
import re
import sys
from functools import cache
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft"
ARMAS = RES / "models/item/arma"
#: Lo más que ocupa un objeto, de los 16 puntos de la casilla.
LADO = 15


def ejes(x, y, z):
    """El giro de una postura: primero z, después y, y por último x."""
    (a, b, c), (p, q, s) = np.cos(np.radians((x, y, z))), np.sin(np.radians((x, y, z)))
    return np.array(((1, 0, 0), (0, a, -p), (0, p, a))) @ np.array(((b, 0, q), (0, 1, 0), (-q, 0, b))) @ np.array(((c, -s, 0), (s, c, 0), (0, 0, 1)))


#: Las esquinas de cada cara, en el orden en que se le pone el dibujo: arriba a la izquierda, abajo a la izquierda y arriba a la derecha.
CARAS = {"down": ((0, 0, 1), (0, 0, 0), (1, 0, 1)), "up": ((0, 1, 0), (0, 1, 1), (1, 1, 0)), "north": ((1, 1, 0), (1, 0, 0), (0, 1, 0)),
         "south": ((0, 1, 1), (0, 0, 1), (1, 1, 1)), "west": ((0, 1, 0), (0, 0, 0), (0, 1, 1)), "east": ((1, 1, 1), (1, 0, 1), (1, 1, 0))}


@cache
def opaco(dibujo):
    return np.asarray(Image.open(RES / f"textures/{dibujo.split(':')[1]}.png").convert("RGBA"))[..., 3] > 25


def contorno(cara, dibujo):
    """El borde de lo que se ve en una cara: puntos de 0 a 1, a lo ancho y a lo alto. Lo transparente no cuenta."""
    entera = np.array(((0, 0), (1, 0), (0, 1), (1, 1)), float)
    if "uv" not in cara or cara.get("rotation") or not dibujo.startswith("calvoscraft:"):
        return entera
    alfa = opaco(dibujo)
    alto, ancho = alfa.shape
    u0, v0, u1, v1 = np.array(cara["uv"]) / 16 * (ancho, alto, ancho, alto)
    x, y = np.arange(int(min(u0, u1) + .01), max(int(np.ceil(max(u0, u1) - .01)), int(min(u0, u1)) + 1)), np.arange(int(min(v0, v1) + .01), max(int(np.ceil(max(v0, v1) - .01)), int(min(v0, v1)) + 1))
    trozo = alfa[y[0]:y[-1] + 1, x[0]:x[-1] + 1]
    filas = np.flatnonzero(trozo.any(1))
    if not len(filas) or u0 == u1 or v0 == v1:
        return entera[:0]
    izquierda, derecha = trozo[filas].argmax(1), trozo.shape[1] - trozo[filas][:, ::-1].argmax(1)
    p = np.array([(u, v + k) for q in (izquierda, derecha) for u, v in zip(q, filas) for k in (0, 1)], float)
    return np.clip((p + (x[0], y[0]) - (u0, v0)) / (u1 - u0, v1 - v0), 0, 1)


def puntos(modelo):
    """El borde de todas sus caras, ya giradas."""
    todos = []
    for e in modelo["elements"]:
        r, p = e.get("rotation"), []
        for lado, cara in e["faces"].items():
            o, baja, cruza = (np.array([(e["from"], e["to"])[q][j] for j, q in enumerate(c)], float) for c in CARAS[lado])
            q = contorno(cara, modelo["textures"][cara["texture"].lstrip("#")])
            p.append(o + q[:, :1] * (cruza - o) + q[:, 1:] * (baja - o))
        p = np.concatenate(p)
        if r:
            g = {"xyz".index(r["axis"]): r["angle"]} if "axis" in r else {j: r.get("xyz"[j], 0) for j in range(3)}
            # En una pieza, el orden es el contrario: primero x, después y, y por último z.
            m = ejes(0, 0, g.get(2, 0)) @ ejes(0, g.get(1, 0), 0) @ ejes(g.get(0, 0), 0, 0)
            p = (p - r["origin"]) @ m.T + r["origin"]
        todos.append(p)
    return np.concatenate(todos)


def caja(modelo, vista):
    """Lo que ocupa en la casilla, de 0 a 16: esquina de abajo a la izquierda y de arriba a la derecha."""
    p = (puntos(modelo) - 8) * vista.get("scale", [1] * 3) @ ejes(*vista.get("rotation", (0, 0, 0))).T + vista.get("translation", (0, 0, 0)) + 8
    return p.min(0)[:2], p.max(0)[:2]


def encuadrar(modelo, giro, lado=LADO, tope=None):
    """La postura con ese giro que lo deja en el centro y con ese tamaño. @param tope no ampliarlo más que esto"""
    vista = {"rotation": list(giro), "translation": [0, 0, 0], "scale": [1] * 3}
    menor, mayor = caja(modelo, vista)
    vista["scale"] = [round(float(min(lado / max(mayor - menor), tope or 4)), 4)] * 3
    menor, mayor = caja(modelo, vista)
    vista["translation"] = [*(round(float(v), 3) + 0.0 for v in 8 - (menor + mayor) / 2), 0]
    return vista


def descolocado(modelo, vista, fuera=.3, lejos=1.2):
    menor, mayor = caja(modelo, vista)
    return max(-menor.min(), mayor.max() - 16) > fuera or abs((menor + mayor) / 2 - 8).max() > lejos


def revisar(nombres=None, escribir=True):
    """Corrige los que haga falta. Las posturas de uso (espada_1, espada_2…) siguen a la del objeto en reposo, para que el icono no dé un salto al usarlo."""
    hechos = []
    for f in sorted(ARMAS.glob("*.json")):
        if re.search(r"_\d$", f.stem) or nombres and f.stem not in nombres:
            continue
        reposo = json.loads(f.read_text())
        vista = reposo.get("display", {}).get("gui")
        if not vista or "elements" not in reposo:
            continue
        nueva = encuadrar(reposo, vista["rotation"], tope=vista["scale"][0]) if descolocado(reposo, vista) else vista
        for g in [f, *sorted(f.parent.glob(f"{f.stem}_[0-9].json"))]:
            modelo = json.loads(g.read_text())
            antes = modelo.get("display", {}).get("gui")
            if not antes or "elements" not in modelo:
                continue
            suya = nueva if antes == vista else antes
            if g != f and descolocado(modelo, suya, 1, 9):
                suya = encuadrar(modelo, suya["rotation"], tope=suya["scale"][0])
            if suya == antes:
                continue
            for v in ("gui", "on_shelf"):
                if modelo["display"].get(v) == antes:
                    modelo["display"][v] = suya
            hechos.append(g.stem)
            if escribir:
                g.write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
    return hechos


if __name__ == "__main__":
    hechos = revisar(escribir="--mirar" not in sys.argv)
    print(len(hechos), *hechos)
