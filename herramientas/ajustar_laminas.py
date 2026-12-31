#!/usr/bin/env python3
"""Lleva a la cuadrícula exacta las esculturas hechas con el escultor de antes, sin esculpirlas otra vez.

Aquel agrandaba cada lámina 0,03 dados por lado, pero no su dibujo: los colores quedaban corridos y asomaban por delante de la cara vecina, como líneas y puntos sueltos.
El resultado es el mismo que al volver a ejecutar su herramienta. Se puede pasar las veces que haga falta: lo que ya está bien no cambia.

    ajustar_laminas.py              corrige todos los modelos
    ajustar_laminas.py --comprobar  dice cuáles faltan, sin tocar nada
"""

import json
import struct
import sys

import numpy as np

from modelador import RES

ANTES = 0.03
EJES = {"east": 0, "west": 0, "up": 1, "down": 1, "south": 2, "north": 2}


def medida(id_):
    """El tamaño de una imagen; si es animada, el de cada fotograma."""
    espacio, ruta = id_.split(":")
    imagen = RES.parent / espacio / "textures" / f"{ruta}.png"
    with open(imagen, "rb") as f:
        w, h = struct.unpack(">II", f.read(24)[16:])
    datos = imagen.with_name(imagen.name + ".mcmeta")
    q = json.loads(datos.read_text()).get("animation") if datos.exists() else None
    if q is None:
        return w, h
    return (q.get("width", w), q.get("height", h)) if "width" in q or "height" in q else (min(w, h),) * 2


def laminas(d):
    """Las láminas de un modelo del escultor: (elemento, eje, los otros dos ejes, cuántos dados ocupa en cada uno)."""
    l, medidas = [], {}
    for e in d.get("elements") or []:
        if e.get("shade_direction_override") != "up" or len(e["faces"]) != 1 or "rotation" in e:
            continue
        (cara, f), = e["faces"].items()
        eje = EJES[cara]
        t = d["textures"][f["texture"][1:]]
        if e["from"][eje] != e["to"][eje] or not t.startswith("calvoscraft:"):
            continue
        w, h = medidas.setdefault(t, None) or medidas.setdefault(t + "*", medida(t))
        u = f["uv"]
        dados = [(u[2] - u[0]) * w / 16, (u[3] - u[1]) * h / 16]
        if min(dados) < 0.99 or max(abs(v - round(v)) for v in dados) > 0.01:
            continue
        # A lo ancho y a lo alto de la imagen.
        l.append((e, eje, ((2, 1), (0, 2), (0, 1))[eje], [round(v) for v in dados]))
    return l


def ajustar(d):
    """Pone las esquinas en su sitio. Devuelve cuántos lados ha movido y qué láminas están cortadas."""
    l, cortadas = laminas(d), []
    if len(l) < 6:
        return 0, cortadas
    # Los modelos pueden llevar además pantallas y dibujos sueltos, con puntos de otro tamaño: el de los dados es el que más se repite.
    dado = np.median([(e["to"][k] - e["from"][k]) / (n + 2 * ANTES) for e, _, otros, dados in l for k, n in zip(otros, dados)])
    dado = round(round(float(dado) / 0.05) * 0.05, 2)
    movidas = 0
    for e, _, otros, dados in l:
        nuevas = {}
        for k, n in zip(otros, dados):
            a, b = e["from"][k], e["to"][k]
            puntas = (a > -16) + (b < 32)
            if abs(b - a - (n + ANTES * puntas) * dado) > 0.004:
                if puntas < 2 and 0.004 < abs(b - a - n * dado) < 4 * dado:
                    cortadas.append(f"una lámina de {n} dados mide {(b - a) / dado:.2f}")
                break
            nuevas[k] = [v if v in (-16, 32) else v + s * ANTES * dado for v, s in ((a, 1), (b, -1))]
        else:
            for k, puntos in nuevas.items():
                # Las láminas vecinas necesitan exactamente el mismo número: se quita lo que se perdió al guardar tres decimales.
                puntos = [round(v * 20) / 20 if abs(v * 20 - round(v * 20)) < 0.04 else round(v, 3) for v in puntos]
                movidas += puntos != [e["from"][k], e["to"][k]]
                e["from"][k], e["to"][k] = puntos
    return movidas, cortadas


def main():
    comprobar, faltan, cortados = "--comprobar" in sys.argv, [], []
    for f in sorted((RES / "models/item").rglob("*.json")):
        d = json.loads(f.read_text())
        movidas, mal = ajustar(d)
        if mal:
            cortados.append(f"{f.relative_to(RES / 'models/item')} ({mal[0]})")
        if movidas:
            faltan.append(str(f.relative_to(RES / "models/item")))
            if not comprobar:
                f.write_text(json.dumps(d, separators=(",", ":")) + "\n")
    print(f"{len(faltan)} modelos " + ("con las láminas de antes" if comprobar else "corregidos") + (": " + ", ".join(faltan[:12]) + ("…" if len(faltan) > 12 else "") if faltan else ""))
    for c in cortados:
        print("Se sale del límite del juego y está cortado; hay que esculpirlo más pequeño:", c)
    if comprobar and faltan:
        sys.exit(1)


if __name__ == "__main__":
    main()
