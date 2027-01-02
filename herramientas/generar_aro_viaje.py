#!/usr/bin/env python3
"""El aro de luz de los teletransportes (ciudad/AroViaje.java): una línea fina en el suelo, con tres estelas que dejan ver que gira, y un velo que se eleva sobre ella.

Minecraft oscurece lo que mira hacia abajo o hacia los lados, también con luz propia, y una línea de luz se vería gris contra el cielo. Por eso solo se dibuja lo que mira hacia arriba:
la línea y su resplandor, por encima, y el velo, un poco inclinado hacia dentro, por fuera. Así, además, quien viaja no lo tiene delante de los ojos.

  python3 generar_aro_viaje.py [imagen de muestra]

El modelo mide un bloque de alto y 0,8 de radio; el tamaño, la altura y el giro los pone el juego. Después, generar_bedrock.py.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[1] / "mod/src/main/resources/assets/calvoscraft"
#: Puntos del dibujo del suelo, que mide dos bloques, y del velo desplegado.
SUELO, VELO = 128, (256, 32)
RADIO, LADOS, GRUESO, INCLINA = 0.8, 32, 0.026, 0.16
LUZ, HALO = np.array((244, 250, 255)), np.array((130, 192, 255))


def estela(a):
    """Cuánta luz hay en ese punto de la vuelta, de 0 a 1: tres cabezas brillantes con la cola por detrás."""
    k = (a / (2 * math.pi) * 3) % 1
    return np.where(k > 0.94, (1 - k) / 0.06, (k / 0.94) ** 2.2)


def suelo():
    """Solo el resplandor: la línea son láminas, para que se vea lisa de cerca y de lejos."""
    j, i = np.mgrid[0:SUELO, 0:SUELO]
    x, z = (i + 0.5) / SUELO * 2 - 1, (j + 0.5) / SUELO * 2 - 1
    r, e = np.hypot(x, z) - RADIO, estela(np.arctan2(z, x))
    return pintar(np.exp(-((r / np.where(r < 0, 0.13, 0.055)) ** 2)) * (0.14 + 0.42 * e), np.zeros_like(r))


def velo():
    """La fila de arriba del dibujo es lo más alto del velo. Cada lado se estrecha hacia arriba, porque se inclina: si no, se montaría sobre el de al lado y se verían las juntas."""
    ancho, alto = VELO
    j, i = np.mgrid[0:alto, 0:ancho]
    baja, e = (j + 0.5) / alto, estela((i + 0.5) / ancho * 2 * math.pi)
    medio = ancho / LADOS / 2
    cabe = np.clip(medio * (1 - (1 - baja) * INCLINA / RADIO) - np.abs((i + 0.5) % (2 * medio) - medio) + 0.7, 0, 1)  # el punto del borde, en la parte que le toca
    filo = j >= alto - 2  # de lado, la línea es este borde
    return pintar(np.where(filo, 0.55 + 0.45 * e, baja ** 1.6 * (0.22 + 0.6 * e)) * cabe, np.where(filo, 0.55 + 0.45 * e, 0.25 * baja ** 4))


def raya():
    """La línea, desplegada de arriba abajo."""
    e = estela((np.mgrid[0:SUELO, 0:2][0] + 0.5) / SUELO * 2 * math.pi)
    return pintar(0.55 + 0.45 * e, 0.55 + 0.45 * e)


def pintar(alfa, blanco):
    c = HALO + (LUZ - HALO) * np.clip(blanco, 0, 1)[..., None]
    return Image.fromarray(np.dstack((c, np.where(alfa < 0.012, 0, alfa * 255))).round().astype(np.uint8), "RGBA")


def caras():
    """Los lados del aro: (centro x, centro z, grados que gira, de qué punto a qué punto del dibujo, de 0 a 1)."""
    for n in range(LADOS):
        a = (n + 0.5) / LADOS * 2 * math.pi
        yield math.cos(a) * RADIO, math.sin(a) * RADIO, math.degrees(a), n / LADOS, (n + 1) / LADOS


def inclinado(grados):
    """El giro de ese lado con la parte de arriba hacia dentro, como lo pide un modelo: z, y, x."""
    a, b = math.radians(-grados), math.atan(INCLINA)
    r = np.array(((math.cos(a), 0, math.sin(a)), (0, 1, 0), (-math.sin(a), 0, math.cos(a)))) @ np.array(((math.cos(b), -math.sin(b), 0), (math.sin(b), math.cos(b), 0), (0, 0, 1)))
    return {q: round(math.degrees(v), 4) + 0.0 for q, v in (("x", math.atan2(r[2, 1], r[2, 2])), ("y", -math.asin(r[2, 0])), ("z", math.atan2(r[1, 0], r[0, 0])))}


#: Lo que mide cada lado, para que se toquen sin dejar hueco.
LADO = 2 * RADIO * math.tan(math.pi / LADOS)


def main():
    for c in ("models/item", "items", "textures/item"):
        (RES / c / "viaje").mkdir(parents=True, exist_ok=True)
    abajo, sube = suelo(), velo()
    abajo.save(RES / "textures/item/viaje/aro.png", optimize=True)
    sube.save(RES / "textures/item/viaje/velo.png", optimize=True)
    raya().save(RES / "textures/item/viaje/raya.png", optimize=True)
    elementos = [{"shade": False, "from": [-8, 8, -8], "to": [24, 8, 24], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#aro"}}}]
    for x, z, g, de, a in caras():
        cx, cz = round(8 + x * 16, 4), round(8 + z * 16, 4)
        lados = round(cz - LADO * 8, 4), round(cz + LADO * 8, 4)
        elementos.append({"shade": False, "from": [cx, 8, lados[0]], "to": [cx, 24, lados[1]], "rotation": {"origin": [cx, 8, cz], **inclinado(g)}, "faces": {"east": {"uv": [a * 16, 0, de * 16, 16], "texture": "#velo"}}})
        elementos.append({"shade": False, "from": [round(cx - GRUESO * 8, 4), 8.1, lados[0]], "to": [round(cx + GRUESO * 8, 4), 8.1, lados[1]], "rotation": {"origin": [cx, 8, cz], "axis": "y", "angle": round(-g, 4)}, "faces": {"up": {"uv": [0, de * 16, 16, a * 16], "texture": "#raya"}}})
    modelo = {"textures": {"aro": "calvoscraft:item/viaje/aro", "velo": "calvoscraft:item/viaje/velo", "raya": "calvoscraft:item/viaje/raya", "particle": "calvoscraft:item/viaje/aro"}, "elements": elementos}
    (RES / "models/item/viaje/aro.json").write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
    (RES / "items/viaje/aro.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "calvoscraft:item/viaje/aro"}}, separators=(",", ":")) + "\n")
    if len(sys.argv) > 1:
        m = Image.new("RGB", (1100, 540), (92, 120, 82))
        m.paste((206, 200, 190), (550, 0, 1100, 540))
        for q in (14, 564):
            g = abajo.resize((512, 512), Image.NEAREST)
            m.paste(g, (q, 14), g)
        m.save(sys.argv[1], quality=90)


if __name__ == "__main__":
    main()
