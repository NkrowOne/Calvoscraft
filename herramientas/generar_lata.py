#!/usr/bin/env python3
"""Dibuja el teléfono de lata, el adorno a juego de «Trae a un amigo» (ver Invitados.java): una diadema con una lata en cada oreja y su cordel.

  python3 generar_lata.py [--foto CARPETA]

Hay dos: el naranja es de quien invita y el azul, de quien llega. También, el cordel que los une. Después: generar_menu_coleccion.py, generar_bedrock.py y generar_precios.py.
"""
import json
import math
import sys

import numpy as np
from PIL import Image

from colocar_gorros import colocar
from escultor import Escultura, curva, giro
from modelador import RES

LATAS = {"naranja": (238, 118, 34), "azul": (40, 124, 226)}
CREMA = (244, 232, 206)
CORDEL = (226, 204, 158)
#: El centro de la cabeza y por dónde va cada lata.
MEDIO, FUERA, ANCHO = 12, 10.5, 3.75


def lata(color):
    e = Escultura(((-15, 0, -7), (15, 26, 7)), 0.5)
    # La diadema, de una oreja a la otra.
    q = np.abs(e.p[..., :2] - np.array((0, MEDIO))) - 4.4
    fuera = np.linalg.norm(np.maximum(q, 0), axis=-1) + np.minimum(q.max(-1), 0) - 3.3
    arco = np.maximum.reduce((np.abs(fuera - 0.55) - 0.62, np.abs(e.p[..., 2]) - 1.75, MEDIO - e.p[..., 1]))
    e.pon(arco, "tela")
    e.tinta(np.maximum(arco, np.abs(e.p[..., 2]) - 0.5), "crema")
    tumbada = giro(z=90)
    for q in (-1, 1):
        c = np.array((q * FUERA, MEDIO, 0.0))
        # La almohadilla de la oreja, la lata y sus dos bordes.
        e.pon(e.disco((q * 7.3, MEDIO, 0), 3.4, 0.7, 0.4, tumbada), "almohadilla")
        e.pon(e.disco(c, ANCHO, 2.75, 0.2, tumbada), "papel")
        for d in (-2.5, 2.6):
            e.pon(e.aro(c + (q * d, 0, 0), ANCHO - 0.15, 0.6, tumbada), "metal")
        # El fondo queda hundido, como en una lata de verdad.
        e.quita(e.disco(c + (q * 2.9, 0, 0), ANCHO - 0.8, 0.55, 0, tumbada))
        e.tinta(np.maximum(1.9 - q * (e.p[..., 0] - c[0]), e.d - 0.1), "metal")
        # El nudo del cordel, en el centro.
        e.pon(e.bola(c + (q * 2.7, 0, 0), 1.0), "cordel")
    # El cordel cuelga de una a la altura del hombro y termina en un lazo suelto.
    p = curva(((13.3, MEDIO, 0), (14.3, 10.4, 0), (13.9, 7.2, -0.4), (13.2, 4.6, -1.4), (13.2, 2.4, 0.2), (13.2, 3.4, 2.2), (13.2, 5.0, 0.9), (12.9, 3.2, -1.8), (12.6, 0.6, -2.6)), 48)
    e.pon(e.tubo(p, [0.5] * len(p)), "cordel")

    def papel(x, y, z, g):
        """Papel de color, con una banda crema en el centro."""
        return np.where((np.abs(np.abs(x) - FUERA) < 0.5)[:, None], np.array(CREMA, np.float32), np.array(color, np.float32))

    return e, {
        "tela": dict(c=color, fino=14), "crema": dict(c=CREMA), "almohadilla": dict(c=(46, 50, 64)), "papel": dict(c=color, brillo=0.25, dibujo=papel),
        "metal": dict(c=(184, 192, 204), brillo=0.5, metal=0.7, fino=16), "cordel": dict(c=CORDEL, fino=10),
    }


def cordel():
    """El que va de una cabeza a la otra, con su comba: mide casi tres bloques (Invitados.CORDEL) y el juego lo estira hasta lo que haga falta."""
    largo, comba, alto, ancho, n = 47, 5.0, 1.5, 0.9, 20  # Más alto que ancho: al acortarse, el juego lo aplana.
    im = Image.new("RGBA", (16, 8))
    for x in range(16):
        for y in range(8):  # Dos cabos retorcidos.
            k = (x + y) % 8
            im.putpixel((x, y), tuple(round(c * (0.74 if k == 0 else 0.9 if k in (1, 7) else 1.06 if k in (3, 4) else 1)) if c * 1.06 < 255 else c for c in CORDEL) + (255,))
    im.save(RES / "textures/item/cordel_lata.png", optimize=True)
    altura = lambda t: 8 - comba * 4 * t * (1 - t)
    cajas = []
    for k in range(n):
        (x0, y0), (x1, y1) = ((8 - largo / 2 + largo * t, altura(t)) for t in (k / n, (k + 1) / n))
        x, y, mide = (x0 + x1) / 2, (y0 + y1) / 2, math.hypot(x1 - x0, y1 - y0) + 0.06
        cara = {"uv": [0, 0, 16, 8], "texture": "#0"}
        cajas.append({
            "from": [round(x - mide / 2, 4), round(y - alto / 2, 4), 8 - ancho / 2], "to": [round(x + mide / 2, 4), round(y + alto / 2, 4), 8 + ancho / 2],
            "rotation": {"angle": round(math.degrees(math.atan2(y1 - y0, x1 - x0)), 3), "axis": "z", "origin": [round(x, 4), round(y, 4), 8]},
            "faces": {c: cara for c in ("north", "south", "up", "down")},
        })
    (RES / "models/item/cordel_lata.json").write_text(json.dumps({"texture_size": [16, 8], "textures": {"0": "calvoscraft:item/cordel_lata", "particle": "calvoscraft:item/cordel_lata"}, "elements": cajas}, separators=(",", ":")) + "\n")
    (RES / "items/cordel_lata.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "calvoscraft:item/cordel_lata"}}) + "\n")


def main():
    cordel()
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    for nombre, color in LATAS.items():
        e, paleta = lata(color)
        e.tallar(paleta)
        ruta = f"gorro_lata_{nombre}"
        print(nombre, *e.escribir(ruta, (0, MEDIO, 0)))
        colocar(RES / f"models/item/{ruta}.json")
        if fotos:
            for g in (25, 80):
                e.foto(g, 10, 14).save(f"{fotos}/{nombre}{g}.png")


if __name__ == "__main__":
    main()
