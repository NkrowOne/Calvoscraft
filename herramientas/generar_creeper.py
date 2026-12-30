#!/usr/bin/env python3
"""El Creeper calvo, el jefe de «La barbería» (mod/.../juego/Barberia.java): cabeza, cuerpo, pata y los tres peluquines.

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


def rayas(x, y, z, g):
    """La capa del barbero: las del poste, en espiral."""
    k = np.floor((np.degrees(np.arctan2(z, x)) + y * 3.2) / 30) % 4
    c = np.empty((len(x), 3), np.float32)
    c[:] = (240, 240, 236)
    c[k == 0], c[k == 2] = (206, 48, 52), (48, 84, 178)
    return c


def mechas(claro, oscuro):
    def f(x, y, z, g):
        k = 0.5 + 0.5 * np.sin(x * 1.7 + 1.6 * np.sin(z * 0.35) + y * 0.4)
        return np.array(oscuro, np.float32) + (np.array(claro, np.float32) - np.array(oscuro, np.float32)) * k[:, None]
    return f


PALETA = {
    "piel": {"c": VERDE, "dibujo": manchas, "brillo": 0.05},
    "calva": {"c": CLARO, "brillo": 0.85, "fino": 26},
    "negro": {"c": (18, 22, 18), "brillo": 0.25, "fino": 40},
    "ojo": {"c": (255, 84, 60), "luz": True},
    "pelo": {"c": (40, 62, 30), "dibujo": mechas((58, 84, 40), (26, 44, 22))},
    "oro": {"c": (244, 190, 62), "metal": 0.8, "brillo": 0.7, "dibujo": lambda x, y, z, g: 0.9 + 0.14 * np.sin(np.abs(x) * 1.5 - y * 1.3)},
    "capa": {"c": (255, 255, 255), "dibujo": rayas},
    "cuello": {"c": (246, 246, 242)},
    "pezuna": {"c": VERDE2, "dibujo": manchas},
    "una": {"c": (226, 214, 176), "brillo": 0.4},
    "tirita": {"c": (206, 140, 98)},
    "gasa": {"c": (250, 236, 220)},
}
PELUQUINES = {"moreno": ((74, 46, 30), (38, 22, 16)), "rubio": ((250, 212, 104), (196, 142, 44)), "pelirrojo": ((232, 104, 40), (150, 52, 22))}


def cabeza(dado):
    e = Escultura(dado=dado)
    e.pon(e.bloque((0, 21, 0), (13.2, 12.5, 13.2), 4.5), "piel")
    e.pon(e.bola((0, 29, 0.5), (12.8, 13.5, 12.8)), "calva", 2.5)
    # Una corona de pelo alrededor: lo poco que le queda.
    for k in range(17):
        a = math.radians(-32 + 244 * k / 16)
        x, z = 13.4 * math.cos(a), 13.4 * math.sin(a)
        x, z = np.clip(x * 1.22, -13.6, 13.6), np.clip(z * 1.22, -13.6, 13.6)
        e.pon(e.bola((x, 25.5 + 1.2 * math.sin(k * 2.1), z), (3.4, 4.4 + 0.8 * math.sin(k * 1.3), 3.4)), "pelo", 0.8)
    # Tres pelos, tiesos, que no piensa cortarse.
    for x, z, dx, dz in ((-1.5, 0, -2.6, 0.5), (0.4, 1, 0.6, 2), (1.8, -0.5, 3.4, -0.6)):
        e.pon(e.tubo([(x, 41, z), (x + dx * 0.4, 44.5, z + dz * 0.4), (x + dx, 47, z + dz)], (0.75, 0.6, 0.45)), "pelo")
    # La cara de creeper, hundida, y dentro de los ojos una chispa.
    for s in (-1, 1):
        e.quita(e.bloque((s * 6.1, 23.6, -13.6), (3.3, 3.3, 2.4), 0.8))
        e.tinta(e.bloque((s * 6.1, 23.6, -12.5), (3.6, 3.6, 2.6), 0.8), "negro")
        e.pon(e.bola((s * 5.6, 23.2, -11.2), (1.5, 1.5, 0.9)), "ojo")
        # Las cejas, de mal humor.
        e.pon(e.hueso((s * 2.3, 27.2, -13.6), (s * 10.4, 30.2, -12.8), 1.5, 1.15), "oro")
    e.quita(e.bloque((0, 13.2, -13.6), (3.2, 4.6, 2.2), 0.7))
    e.tinta(e.bloque((0, 13.2, -12.6), (3.5, 4.9, 2.6), 0.7), "negro")
    for s in (-1, 1):
        e.quita(e.bloque((s * 4.7, 11.0, -13.6), (1.9, 3.4, 2.2), 0.7))
        e.tinta(e.bloque((s * 4.7, 11.0, -12.6), (2.2, 3.7, 2.6), 0.7), "negro")
        # El bigote, con las puntas hacia arriba.
        e.pon(e.tubo([(s * 0.6, 18.4, -14.2), (s * 4.5, 16.6, -15.4), (s * 9, 16.8, -15), (s * 12.4, 19.6, -14.2), (s * 12.6, 22.4, -13.8)], (1.7, 2.2, 1.7, 1.1, 0.5)), "oro", 0.6)
    # Una tirita en la calva, de un mal afeitado.
    for de, hasta in (((3.6, 39.8, -5.6), (8.6, 37.2, -6.0)), ((5.0, 40.2, -3.4), (7.0, 36.6, -8.4))):
        e.tinta(e.hueso(de, hasta, 1.5), "tirita")
    e.tinta(e.bola((6.1, 38.7, -6), 1.6), "gasa")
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
    e.pon(e.bloque((0, 43.4, 0), (9.6, 1.7, 7.4), 1.6), "cuello")
    # La pajarita.
    for s in (-1, 1):
        e.pon(e.bola((s * 3.2, 42.4, -9.4), (3.1, 2.3, 1.4)), "negro")
    e.pon(e.bola((0, 42.4, -10), 1.4), "oro")
    return e


def pata(dado):
    e = Escultura(dado=dado)
    e.pon(e.bloque((0, 28, 0), (6.1, 9.6, 6.4), 2.4), "pezuna")
    e.pon(e.bloque((0, 21, -0.8), (6.6, 2.9, 7.4), 2.2), "piel", 1.5)
    for x in (-3.9, 0, 3.9):
        e.pon(e.bola((x, 19.8, -7.8), (1.5, 1.4, 1.6)), "una")
    return e


def peluquin(dado):
    """Media melena con raya al lado: vista de lejos parece un bicho, y se mueve como uno."""
    e = Escultura(dado=dado)
    e.pon(e.bola((0, 19, 1), (13.4, 12.5, 14)), "peluca")
    e.quita(e.bloque((0, 11, 0), (24, 6, 24)))
    e.quita(e.bola((0, 14, 0), (9.6, 9, 10)))
    rng = np.random.default_rng(5)
    for k in range(46):
        a = 2 * math.pi * k / 46 + rng.uniform(-0.05, 0.05)
        cae = 9 if math.sin(a) > -0.55 else 3.2
        p = [(11.4 * math.cos(a) * f, 26.5 - h, 1 + 12 * math.sin(a) * f) for f, h in ((0.75, 0), (1.07, 5), (1.18 + rng.uniform(0, 0.12), 5 + cae + rng.uniform(-1, 1.6)))]
        e.pon(e.tubo(p, (2.3, 2.1, 0.8)), "peluca", 0.5)
    # El tupé, echado a un lado.
    for k in range(9):
        z = -11 + k * 0.9
        e.pon(e.tubo([(-5 + k * 0.5, 28, z + 4), (2 + k * 0.5, 33.5 - k * 0.35, z), (10, 29 - k * 0.3, z + 1)], (1.8, 2.5, 0.9)), "peluca", 0.6)
    # Dos ojos entre el pelo.
    for s in (-1, 1):
        e.pon(e.bola((s * 4, 20, -13.4), (2.3, 2.6, 1.5)), "blanco")
        e.pon(e.bola((s * 3.6, 19.8, -14.5), (1.1, 1.3, 0.9)), "negro")
    return e


# Los peluquines salen a docenas: llevan dados más gordos.
DADO = {"cabeza": 0.5, "cuerpo": 0.75, "pata": 0.75}
PIEZAS = {"cabeza": cabeza, "cuerpo": cuerpo, "pata": pata, **{"peluquin_" + n: peluquin for n in PELUQUINES}}


def tallada(nombre, dado):
    paleta = dict(PALETA, blanco={"c": (250, 250, 250), "brillo": 0.4})
    if nombre.startswith("peluquin_"):
        claro, oscuro = PELUQUINES[nombre.split("_")[1]]
        paleta["peluca"] = {"c": claro, "dibujo": mechas(claro, oscuro), "brillo": 0.14}
    return PIEZAS[nombre](dado).tallar(paleta)


# --- Bedrock ----------------------------------------------------------------------------------------------------------
# Las medidas y los movimientos son los de mod/.../ciudad/CreeperCalvo.java: si cambian allí, aquí también.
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
    for i in range(4):
        y = CUELLO + 38.5 + 8 * i
        huesos.append({"name": f"peluca{i}", "parent": "cabeza", "pivot": [0, u(y), 0], "rotation": [0, round(-45.8 * i), 6 if i % 2 else -6],
                       "cubes": cubos("peluquin_" + list(PELUQUINES)[i % 3], atlas, ESCALA * 1.12, (0, y * ESCALA, 0), 2)})
    print("Bedrock:", sum(len(h.get("cubes", ())) for h in huesos), "láminas")
    guardar(BEDROCK / "textures/entity/creeper/entero.png", atlas.imagen())
    guardar(BEDROCK / "models/entity/creeper.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("creeper.entero", atlas.ancho, atlas.alto, huesos, (8, 9, 3.5))]})
    h, g, t = f"({P('hincha')} / 20)", P("gesto"), "q.life_time"
    mareo, muere, embiste, anda = f"({g} == 2)", f"({g} == 4)", f"({g} == 3)", "math.min(1, q.ground_speed)"
    ancho = f"1 + 0.32 * {h} + ({h} > 0.3) * 0.03 * math.sin({t} * 1030)"
    pasos = {f"pata{i}": {"rotation": [f"{34 * (1 if i in (0, 3) else -1)} * {anda} * math.sin({t} * 630)", 0, 0]} for i in range(4)}
    entidad("creeper", ["entero"], ["entero"], {"todo": {"geometry": "Geometry.entero", "materials": [{"*": "Material.default"}], "textures": ["Texture.entero"],
                                                        "part_visibility": [{"*": True}] + [{f"peluca{i}": f"{P('pelucas')} > {i}"} for i in range(4)]}},
            animaciones={"vida": {"loop": True, "bones": {
                "todo": {"scale": [ancho, f"1 + 0.12 * {h}", ancho], "rotation": [f"{embiste} * 22", 0, f"{mareo} * 9 * math.sin({t} * 344) + {muere} * 83"]},
                "cabeza": {"rotation": [f"{mareo} * 20 * math.cos({t} * 344) - {embiste} * 15 + 3 * math.sin({t} * 137)", f"{mareo} * 28 * math.sin({t} * 344) + 6 * math.sin({t} * 80)", 0]}, **pasos}}},
            scripts={"animate": ["vida"]})
    formas, colores = [], list(PELUQUINES)
    for n in colores:
        atlas = Atlas()
        c = cubos("peluquin_" + n, atlas, 0.62, (0, 0.42 * 16, 0))
        guardar(BEDROCK / f"textures/entity/peluquin/{n}.png", atlas.imagen())
        if not formas:
            formas.append(geometria("peluquin.entero", atlas.ancho, atlas.alto, [{"name": "todo", "pivot": [0, 0, 0], "cubes": c}], (3, 3, 0.8)))
    guardar(BEDROCK / "models/entity/peluquin.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    entidad("peluquin", ["entero"], colores, {"todo": {"arrays": {"textures": {"Array.dibujos": [f"Texture.{n}" for n in colores]}}, "geometry": "Geometry.entero",
                                                      "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{P('cual')}]"]}},
            animaciones={"botar": {"loop": True, "bones": {"todo": {"position": [0, f"6.4 * math.abs(math.sin({t} * 367))", 0], "rotation": [f"14 * math.cos({t} * 367)", 0, 0]}}}},
            scripts={"animate": ["botar"]})


def main():
    if "--fotos" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--fotos") + 1])
        for n in ("cabeza", "cuerpo", "pata", "peluquin_moreno"):
            tallada(n, DADO.get(n, 1)).foto(25, 14).save(d / f"{n}.png")
        return
    for n in PIEZAS:
        print(n, *tallada(n, DADO.get(n, 1)).escribir(f"creeper/{n}"))
    bedrock()


if __name__ == "__main__":
    main()
