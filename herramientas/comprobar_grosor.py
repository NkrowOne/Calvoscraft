#!/usr/bin/env python3
"""Ningún rótulo ni letra con relieve hace su grosor repitiendo el dibujo: de lado se ven las láminas con huecos entre ellas.

  python3 herramientas/comprobar_grosor.py

Busca en los modelos dos o más láminas recortadas que miren al mismo lado, una detrás de otra y con la misma silueta. Lo correcto es un canto liso que la siga: `generar_rotulos.plancha` o `esculpir_casino.rotulo`.
"""
import json
import sys
from collections import defaultdict
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft"
EJE = {"east": 0, "west": 0, "up": 1, "down": 1, "south": 2, "north": 2}
CERCA = 4  # puntos entre una lámina y la siguiente: más lejos ya son dos dibujos, no el grosor de uno
IGUAL = 0.98  # parte de la silueta que comparten
AIRE = 3  # puntos que puede salirse un canto de la silueta que cierra


@lru_cache(None)
def dibujo(ruta):
    """La transparencia de un dibujo; de los animados, el primer fotograma. None si no tiene huecos."""
    f = RES / f"textures/{ruta.split(':')[-1]}.png"
    if not f.exists():
        return None
    im = Image.open(f).convert("RGBA").getchannel("A")
    if im.getextrema()[0] > 100:
        return None
    if Path(f"{f}.mcmeta").exists():
        im = im.crop((0, 0, im.width, json.loads(Path(f"{f}.mcmeta").read_text()).get("animation", {}).get("height", im.width)))
    return im


@lru_cache(None)
def silueta(ruta, uv):
    """Lo pintado del trozo de dibujo de una cara, en una cuadrícula; None si no tiene huecos, o solo le faltan las esquinas: los escalones de un borde redondeado."""
    im = dibujo(ruta)
    if im is None:
        return None
    x0, y0, x1, y1 = (v / 16 * t for v, t in zip(uv, im.size * 2))
    a = np.asarray(im.transform((48, 48), Image.Transform.EXTENT, (x0, y0, x1, y1))) > 100
    return a if 0.03 < a.mean() < 0.9 else None


def repetidas(modelo):
    """Cuántas láminas recortadas tienen otra igual justo detrás y nada que cierre el hueco entre las dos. En una escultura lo cierran las caras de los lados."""
    grupos, cantos = defaultdict(list), [[], [], []]
    for e in modelo.get("elements", ()):
        a, b = e["from"], e["to"]
        for cara, q in e["faces"].items():
            n = EJE[cara]
            lado = [(round(a[i]), round(b[i])) for i in range(3) if i != n]
            if min(y - x for x, y in lado) >= 2:
                grupos[cara, *lado, json.dumps(e.get("rotation"), sort_keys=True)].append((b[n] if cara in ("east", "up", "south") else a[n], q))
            for m in range(3):
                if m != n and b[m] - a[m] > 0.02:
                    cantos[m].append((*a, *b))
    cantos = [np.array(c).reshape(-1, 6) for c in cantos]
    total = 0
    for (cara, (x0, x1), (y0, y1), _), capas in grupos.items():
        n = EJE[cara]
        i, j = (k for k in range(3) if k != n)
        capas.sort(key=lambda c: c[0])
        for (z, p), (w, q) in zip(capas, capas[1:]):
            if 0.02 < w - z <= CERCA:
                a, b = (silueta(modelo["textures"].get(c["texture"].lstrip("#"), ""), tuple(c.get("uv", (0, 0, 16, 16)))) for c in (p, q))
                if a is not None and b is not None and (a & b).sum() > IGUAL * (a | b).sum():
                    c, m = cantos[n], (z + w) / 2
                    total += not ((c[:, n] < m) & (c[:, n + 3] > m) & (c[:, i] >= x0 - AIRE) & (c[:, i + 3] <= x1 + AIRE) & (c[:, j] >= y0 - AIRE) & (c[:, j + 3] <= y1 + AIRE)).any()
    return total


def main():
    mal = [(f.relative_to(RES / "models").with_suffix(""), n) for f in sorted((RES / "models").rglob("*.json")) if (n := repetidas(json.loads(f.read_text())))]
    for f, n in mal:
        print(f"✗ {f}: {n} láminas repetidas detrás de otra igual. Dale grosor con un canto liso.")
    if not mal:
        print("✓ Ninguna letra ni figura hace su grosor repitiendo el dibujo.")
    return bool(mal)


if __name__ == "__main__":
    sys.exit(main())
