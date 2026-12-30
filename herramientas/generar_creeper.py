#!/usr/bin/env python3
"""El Rey Creeper, el jefe de la fortaleza de los juegos (mod/.../juego/Fortaleza.java): cabeza, cuerpo y pata.

Se esculpe por piezas (escultor.py) para poder moverlas. Escribe los modelos de Java y, con menos dados, la entidad del paquete de Bedrock.
Con --fotos CARPETA dibuja las piezas sin abrir el juego.
"""
import math
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura, giro

VERDE, VERDE2, CLARO = (92, 170, 70), (58, 124, 50), (150, 208, 112)
MEDIO = 24  # la altura del centro de cada pieza en su lienzo


def manchas(x, y, z, g):
    """El moteado del creeper, en cuadros de tres dados."""
    q = np.stack([np.floor(v / 3 + 40) for v in (x, y, z)], -1)
    r = np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
    return np.where(r < 0.22, 0.78, np.where(r < 0.5, 0.92, np.where(r > 0.88, 1.18, 1.0)))


def terciopelo(x, y, z, g):
    """La capa: pliegues oscuros y, abajo, una cenefa de rombos de oro."""
    a = np.arctan2(z / 0.78, x)
    c = np.array((96, 26, 74), np.float32) * (0.82 + 0.26 * (0.5 + 0.5 * np.sin(a * 9)))[:, None]
    baja = y - 12.5 - 1.0 * np.sin(a * 9 + 1)
    rombo = np.abs((np.degrees(a) / 7.5) % 2 - 1) * 2.4 + np.abs(baja - 5.4) < 2
    c[(baja < 2.2) | (np.abs(baja - 8.6) < 0.6) | rombo] = (226, 172, 58)
    return c


def armino(x, y, z, g):
    """Piel blanca con sus colas negras."""
    q = np.stack([np.floor(v / 2.6 + 40) for v in (x, y, z)], -1)
    r = np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
    c = np.empty((len(x), 3), np.float32)
    c[:] = (244, 240, 230)
    c[r > 0.86] = (40, 34, 38)
    return c


PALETA = {
    "piel": {"c": VERDE, "dibujo": manchas, "brillo": 0.05},
    "negro": {"c": (18, 22, 18), "brillo": 0.25, "fino": 40},
    "ojo": {"c": (255, 84, 60), "luz": True},
    "oro": {"c": (244, 190, 62), "metal": 0.8, "brillo": 0.7, "dibujo": lambda x, y, z, g: 0.9 + 0.14 * np.sin(np.abs(x) * 1.5 - y * 1.3)},
    "capa": {"c": (255, 255, 255), "dibujo": terciopelo, "brillo": 0.12},
    "armino": {"c": (244, 240, 230), "dibujo": armino},
    "gema": {"c": (40, 214, 104), "brillo": 0.9, "fino": 30},
    "rubi": {"c": (222, 38, 60), "brillo": 0.9, "fino": 30},
    "forro": {"c": (150, 28, 48), "brillo": 0.1},
    "hueso": {"c": (240, 230, 204), "brillo": 0.35},
    "pezuna": {"c": VERDE2, "dibujo": manchas},
    "una": {"c": (226, 214, 176), "brillo": 0.4},
}


def cabeza(dado):
    e = Escultura(dado=dado)
    e.pon(e.bloque((0, 21, 0), (13.2, 12.5, 13.2), 4.5), "piel")
    # La corona: aro con pedrería, ocho puntas rematadas en bola y el forro de terciopelo.
    e.pon(e.bola((0, 34.5, 0), (11.4, 8.4, 11.4)), "forro", 0.6)
    e.pon(e.bloque((0, 33.6, 0), (13.9, 1.5, 13.9), 5), "armino")
    aro = e.bloque((0, 36.6, 0), (13.4, 2.3, 13.4), 5)
    e.pon(aro, "oro")
    for y in (34.9, 38.4):
        e.pon(e.bloque((0, y, 0), (13.9, 0.5, 13.9), 5), "oro")
    for k in range(8):
        a = math.pi * k / 4
        q = 12.9 / max(abs(math.cos(a)), abs(math.sin(a))) * (1 if k % 2 == 0 else 0.86)
        x, z = q * math.cos(a), q * math.sin(a)
        alto = 47.5 if k == 6 else 45 if k % 2 == 0 else 42.8
        e.pon(e.hueso((x, 38, z), (x * 1.05, alto - 2, z * 1.05), 2.5, 0.8), "oro", 0.4)
        e.pon(e.bola((x * 1.05, alto - 0.6, z * 1.05), 1.35), "oro")
        e.pon(e.bola((x * 1.03, 36.6, z * 1.03), (1.6, 1.6, 1.6)), "gema" if k % 2 == 0 else "rubi")
    # Dos arcos que se cruzan arriba, con el orbe.
    for x, z in ((1, 0), (0, 1)):
        e.pon(e.tubo([(-11 * x, 39, -11 * z), (-7 * x, 45, -7 * z), (0, 46.6, 0), (7 * x, 45, 7 * z), (11 * x, 39, 11 * z)], (0.9, 0.9, 1, 0.9, 0.9)), "oro")
    e.pon(e.bola((0, 48.6, 0), 2.1), "gema")
    e.pon(e.bola((0, 46.8, 0), (1.7, 0.8, 1.7)), "oro")
    # La cara de creeper, hundida, y dentro de los ojos una chispa.
    for s in (-1, 1):
        e.quita(e.bloque((s * 6.1, 23.6, -13.6), (3.3, 3.3, 2.4), 0.8))
        e.tinta(e.bloque((s * 6.1, 23.6, -12.5), (3.6, 3.6, 2.6), 0.8), "negro")
        e.pon(e.bola((s * 5.6, 23.2, -11.2), (1.5, 1.5, 0.9)), "ojo")
        # Las cejas, de mal humor, y una cicatriz en un ojo.
        e.pon(e.hueso((s * 2.3, 26.6, -13.4), (s * 10.6, 30.4, -12.6), 1.7, 1.3), "pezuna", 0.4)
    e.quita(e.bloque((0, 13.2, -13.6), (3.2, 4.6, 2.2), 0.7))
    e.tinta(e.bloque((0, 13.2, -12.6), (3.5, 4.9, 2.6), 0.7), "negro")
    for s in (-1, 1):
        e.quita(e.bloque((s * 4.7, 11.0, -13.6), (1.9, 3.4, 2.2), 0.7))
        e.tinta(e.bloque((s * 4.7, 11.0, -12.6), (2.2, 3.7, 2.6), 0.7), "negro")
        # Los colmillos de abajo, que le asoman.
        e.pon(e.tubo([(s * 5.2, 7.6, -13), (s * 5.6, 10.4, -14.4), (s * 5.2, 13.2, -14.2)], (1.3, 1.0, 0.3)), "hueso")
    e.tinta(e.hueso((8.6, 32, -13.4), (5.2, 16.6, -13.6), 0.7), "negro")
    e.pon(e.tubo([(-13.2, 24, 2), (-15, 21.6, 1), (-14.6, 19.4, 0.4)], (1.0, 0.7, 0.8)), "oro")  # un pendiente
    return e


def cuerpo(dado):
    e = Escultura(dado=dado)
    e.pon(e.bloque((0, 14, 0), (10.8, 13.5, 6.6), 3.2), "piel")
    # La capa cae desde los hombros y se abre abajo, con pliegues.
    x, y, z = (e.p[..., k] for k in range(3))
    a = np.arctan2(z / 0.78, x)
    r = np.hypot(x, z / 0.78)
    t = np.clip((44 - y) / 32, 0, 1)
    borde = 8.8 + 8.2 * t**0.8 + (0.3 + 1.1 * t) * np.sin(a * 9)
    d = np.maximum((np.abs(r - borde + 1.1) - 1.1) * 0.75, np.maximum(y - 44, 12.5 + 1.0 * np.sin(a * 9 + 1) - y))
    e.pon(d.astype(np.float32), "capa")
    # El cuello de armiño, el collar y su medalla.
    e.pon(e.bola((0, 42.8, 0.4), (12.6, 3.8, 10.6)), "armino", 0.5)
    for k in range(9):
        a = math.radians(205 + 130 * k / 8)
        e.pon(e.bola((11.6 * math.cos(a), 41.4 - 3.4 * math.sin(math.pi * k / 8), 10.6 * math.sin(a)), 1.35), "oro")
    e.pon(e.bola((0, 36.6, -11.6), (2.5, 2.8, 1.2)), "oro")
    e.pon(e.bola((0, 36.6, -12.5), (1.4, 1.6, 0.9)), "rubi")
    return e


def pata(dado):
    e = Escultura(dado=dado)
    e.pon(e.bloque((0, 28, 0), (6.1, 9.6, 6.4), 2.4), "pezuna")
    e.pon(e.bloque((0, 21, -0.8), (6.6, 2.9, 7.4), 2.2), "piel", 1.5)
    for x in (-3.9, 0, 3.9):
        e.pon(e.bola((x, 19.8, -7.8), (1.5, 1.4, 1.6)), "una")
    return e


DADO = {"cabeza": 0.5, "cuerpo": 0.75, "pata": 0.75}
PIEZAS = {"cabeza": cabeza, "cuerpo": cuerpo, "pata": pata}


def tallada(nombre, dado):
    return PIEZAS[nombre](dado).tallar(PALETA)


# --- Bedrock ----------------------------------------------------------------------------------------------------------
# Las medidas y los movimientos son los de mod/.../ciudad/ReyCreeper.java: si cambian allí, aquí también.
ESCALA, PATA, CADERA, CUERPO, CUELLO, CABEZA = 0.95, 6, 18, 35.5, 55, 69.5
GORDO = {"cabeza": 1, "cuerpo": 1.5, "pata": 1.5}  # con menos dados: es un móvil


def cubos(nombre, atlas, escala, lugar, dado=None):
    """Las láminas de una pieza como cubos de Bedrock, donde la x va al revés que en Java. lugar: dónde cae el centro, en píxeles."""
    from generar_bedrock import r

    l, im = tallada(nombre, dado or GORDO.get(nombre, 1.5)).elementos((0, MEDIO, 0))
    y0, k, salen = atlas.poner(nombre, im), im.width / 16, []
    for e in l:
        a, b = ([(v - 8) * escala for v in e[q]] for q in ("from", "to"))
        (cara, c), = e["faces"].items()
        u0, v0, u1, v1 = c["uv"]
        if cara in ("up", "down"):
            u0, v0, u1, v1 = u1, v1, u0, v0
        salen.append({"origin": [r(lugar[0] - b[0]), r(lugar[1] + a[1]), r(lugar[2] + a[2])], "size": [r(b[i] - a[i]) for i in range(3)],
                      "uv": {cara: {"uv": [r(u0 * k), r(v0 * k + y0)], "uv_size": [r((u1 - u0) * k), r((v1 - v0) * k)]}}})
    return salen


def bedrock():
    from generar_bedrock import BEDROCK, Atlas, P, entidad, geometria, guardar, r

    u = lambda v: r(v * ESCALA)
    atlas = Atlas()
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "cuerpo", "parent": "todo", "pivot": [0, 0, 0], "cubes": cubos("cuerpo", atlas, ESCALA, (0, CUERPO * ESCALA, 0))},
              {"name": "cabeza", "parent": "todo", "pivot": [0, u(CUELLO), 0], "cubes": cubos("cabeza", atlas, ESCALA, (0, CABEZA * ESCALA, 0))}]
    for i, (x, z) in enumerate(((6.4, -8), (-6.4, -8), (6.4, 8), (-6.4, 8))):
        huesos.append({"name": f"pata{i}", "parent": "todo", "pivot": [u(x), u(CADERA), u(z)], "cubes": cubos("pata", atlas, ESCALA, (x * ESCALA, PATA * ESCALA, z * ESCALA))})
    print("Bedrock:", sum(len(h.get("cubes", ())) for h in huesos), "láminas")
    guardar(BEDROCK / "textures/entity/creeper/entero.png", atlas.imagen())
    guardar(BEDROCK / "models/entity/creeper.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("creeper.entero", atlas.ancho, atlas.alto, huesos, (8, 9, 3.5))]})
    h, g, t = f"({P('hincha')} / 20)", P("gesto"), "q.life_time"
    mareo, muere, embiste, anda = f"({g} == 2)", f"({g} == 4)", f"({g} == 3)", "math.min(1, q.ground_speed)"
    ancho = f"1 + 0.32 * {h} + ({h} > 0.3) * 0.03 * math.sin({t} * 1030)"
    pasos = {f"pata{i}": {"rotation": [f"{34 * (1 if i in (0, 3) else -1)} * {anda} * math.sin({t} * 630)", 0, 0]} for i in range(4)}
    entidad("creeper", ["entero"], ["entero"], {"todo": {"geometry": "Geometry.entero", "materials": [{"*": "Material.default"}], "textures": ["Texture.entero"]}},
            animaciones={"vida": {"loop": True, "bones": {
                "todo": {"scale": [ancho, f"1 + 0.12 * {h}", ancho], "rotation": [f"{embiste} * 22", 0, f"{mareo} * 9 * math.sin({t} * 344) + {muere} * 83"]},
                "cabeza": {"rotation": [f"{mareo} * 20 * math.cos({t} * 344) - {embiste} * 15 + 3 * math.sin({t} * 137)", f"{mareo} * 28 * math.sin({t} * 344) + 6 * math.sin({t} * 80)", 0]}, **pasos}}},
            scripts={"animate": ["vida"]})


def main():
    if "--fotos" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--fotos") + 1])
        for n in ("cabeza", "cuerpo", "pata"):
            tallada(n, DADO.get(n, 1)).foto(25, 14).save(d / f"{n}.png")
        return
    for n in PIEZAS:
        print(n, *tallada(n, DADO.get(n, 1)).escribir(f"creeper/{n}"))
    bedrock()


if __name__ == "__main__":
    main()
