#!/usr/bin/env python3
"""Casas que se levantan solas en el tráiler: rodaje/casas/<nombre>.json, con los bloques en orden de obra.

Cuatro salen de web/portada/casas_de_muestra.py (rama de la portada) y la quinta es la villa de la cúpula.
Coordenadas desde la esquina noroeste de la parcela de 14x14; y = 0 es el primer bloque sobre el césped.
"""
import json
import math
from pathlib import Path

import numpy as np

SALIDA = Path(__file__).resolve().parent.parent / "casas"
LADO = 14
CRISTAL = "glass_pane"

# Fases de obra, en orden
CIMIENTOS, SUELO, MUROS, HUECOS, FORJADO, MUROS2, HUECOS2, TEJADO, REMATE, DETALLE, PLANTAS, LUCES = range(12)


class Obra:
    def __init__(self):
        self.b = {}  # (x, y, z) -> (estado, fase)

    def llenar(self, fase, x0, y0, z0, x1, y1, z1, bloque):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    if bloque == "air":
                        self.b.pop((x, y, z), None)
                    elif 0 <= x < LADO and 0 <= z < LADO:
                        self.b[x, y, z] = (bloque, fase)

    def poner(self, fase, x, y, z, bloque):
        self.llenar(fase, x, y, z, x, y, z, bloque)

    def puerta(self, fase, x, y, z, madera, bisagra="left"):
        for dy, mitad in ((0, "lower"), (1, "upper")):
            self.poner(fase, x, y + dy, z, f"{madera}_door[facing=north,half={mitad},hinge={bisagra},open=false]")

    def cerezo(self, x, z, alto, radio):
        rng = np.random.default_rng(x * 31 + z)
        for a in range(-radio, radio + 1):
            for c_y in range(-2, 3):
                for c in range(-radio, radio + 1):
                    if (a * a + c * c) / radio**2 + (c_y / 2.2) ** 2 <= 1.12 - 0.3 * rng.random():
                        self.poner(PLANTAS, x + a, alto + c_y, z + c, "cherry_leaves[persistent=true]")
        for y in range(alto):
            self.poner(DETALLE, x, y, z, "cherry_log[axis=y]")


def nombre(estado):
    return estado.split("[")[0]


def une(estado, tipo):
    """¿Se agarra a este vecino un cristal o una valla?"""
    n = nombre(estado)
    if tipo == "pane" and n.endswith("glass_pane") or tipo == "fence" and n.endswith("_fence"):
        return True
    no_llenos = ("_stairs", "_slab", "_door", "leaves", "torch", "_pane", "_fence", "water", "carpet", "farmland")
    plantas = ("tulip", "allium", "daisy", "cornflower", "azalea", "wheat", "carrots", "peony", "_bush", "poppy", "dandelion", "bluet")
    return not any(s in n for s in no_llenos + plantas) and n != "lantern"


def conectar(o):
    lados = (("east", 1, 0), ("north", 0, -1), ("south", 0, 1), ("west", -1, 0))
    for (x, y, z), (e, fase) in list(o.b.items()):
        n = nombre(e)
        tipo = "pane" if n.endswith("glass_pane") else "fence" if n.endswith("_fence") else None
        if tipo:
            p = ",".join(f"{l}={'true' if (x + dx, y, z + dz) in o.b and une(o.b[x + dx, y, z + dz][0], tipo) else 'false'}" for l, dx, dz in lados)
            o.b[x, y, z] = (f"{n}[{p}]", fase)


def ordenar(o, centro=(6.5, 6.5)):
    cx, cz = centro

    def clave(item):
        (x, y, z), (e, fase) = item
        if "half=upper" in e and ("_door" in e or "peony" in e or "rose_bush" in e or "lilac" in e):
            y, extra = y - 1, 1  # justo detrás de su mitad de abajo
        else:
            extra = 0
        giro = (math.atan2(z - cz, x - cx) - math.pi * 0.75) % (2 * math.pi)  # el recorrido empieza en la esquina suroeste
        anillo = max(abs(x - cx), abs(z - cz))
        if fase in (CIMIENTOS, SUELO):  # en serpentina, de norte a sur
            return (fase, y, z, x if z % 2 == 0 else -x, extra)
        if fase in (FORJADO, TEJADO):  # de fuera hacia dentro
            return (fase, y, -round(anillo), giro, extra)
        return (fase, y, giro, anillo, x, z, extra)

    return [[x, y, z, "minecraft:" + e] for (x, y, z), (e, _) in sorted(o.b.items(), key=clave)]


# --- Las de muestra ----------------------------------------------------------------------------------
# En el original el suelo es y = 0; aquí es y = -1.

def moderna():
    """Casa blanca con madera, terraza y piscina."""
    o = Obra()
    f = lambda fase, x0, y0, z0, x1, y1, z1, b: o.llenar(fase, x0, y0 - 1, z0, x1, y1 - 1, z1, b)
    s = lambda fase, x, y, z, b: o.poner(fase, x, y - 1, z, b)
    f(SUELO, 1, 0, 1, 9, 0, 8, "oak_planks")
    f(MUROS, 1, 1, 1, 9, 4, 8, "white_concrete")
    f(MUROS, 2, 1, 2, 8, 4, 7, "air")
    f(HUECOS, 2, 1, 8, 5, 3, 8, CRISTAL)
    f(HUECOS, 1, 1, 3, 1, 3, 6, CRISTAL)
    f(HUECOS, 9, 1, 3, 9, 3, 6, CRISTAL)
    f(MUROS, 6, 1, 8, 8, 4, 8, "stripped_oak_wood[axis=y]")
    o.puerta(HUECOS, 7, 0, 8, "dark_oak")
    f(FORJADO, 0, 5, 0, 10, 5, 9, "smooth_quartz")
    f(MUROS2, 4, 6, 1, 10, 9, 7, "white_concrete")
    f(MUROS2, 5, 6, 2, 9, 9, 6, "air")
    f(HUECOS2, 5, 6, 7, 9, 8, 7, CRISTAL)
    f(HUECOS2, 4, 6, 2, 4, 8, 5, CRISTAL)
    f(HUECOS2, 10, 6, 3, 10, 8, 6, CRISTAL)
    f(MUROS2, 10, 6, 1, 10, 9, 2, "stripped_oak_wood[axis=y]")
    f(TEJADO, 4, 10, 1, 10, 10, 7, "moss_block")
    for c in ((3, 0, 11, 0), (3, 8, 11, 8), (3, 0, 3, 8), (11, 0, 11, 8)):
        f(TEJADO, c[0], 10, c[1], c[2], 10, c[3], "smooth_quartz")
    for x, z in ((5, 2), (7, 3), (9, 2), (5, 6), (8, 6), (10, 4)):
        s(PLANTAS, x, 11, z, "flowering_azalea" if (x + z) % 2 else "azalea")
    f(DETALLE, 0, 6, 9, 10, 6, 9, CRISTAL)
    f(DETALLE, 0, 6, 0, 0, 6, 8, CRISTAL)
    for z in (2, 4, 6):
        s(PLANTAS, 1, 6, z, "flowering_azalea_leaves[persistent=true]")
    for x, y, z in ((3, 4, 4), (6, 4, 5), (7, 9, 4)):
        s(LUCES, x, y, z, "lantern[hanging=true]")
    s(DETALLE, 5, 1, 3, "bookshelf")
    s(DETALLE, 6, 1, 3, "bookshelf")
    f(SUELO, 10, 0, 1, 13, 0, 8, "smooth_quartz")
    f(CIMIENTOS, 11, -1, 2, 12, -1, 7, "light_blue_concrete")
    f(DETALLE, 11, 0, 2, 12, 0, 7, "water[level=0]")
    s(SUELO, 13, 0, 1, "moss_block")  # la azalea necesita tierra
    s(PLANTAS, 13, 1, 1, "flowering_azalea")
    s(LUCES, 13, 1, 8, "lantern[hanging=false]")
    f(SUELO, 6, 0, 9, 7, 0, 13, "smooth_stone")
    for x, z, b in ((1, 10, "pink_tulip"), (2, 11, "allium"), (3, 10, "oxeye_daisy"), (1, 12, "cornflower"), (4, 12, "pink_tulip"), (3, 13, "allium"), (9, 10, "oxeye_daisy"), (9, 13, "cornflower"), (13, 12, "oxeye_daisy")):
        s(PLANTAS, x, 1, z, b)
    s(LUCES, 5, 1, 10, "lantern[hanging=false]")
    s(LUCES, 8, 1, 12, "lantern[hanging=false]")
    o.cerezo(11, 11, 5, 3)
    return o


def tradicional(muro="white_terracotta", tejado="dark_oak", cumbrera="dark_oak_planks", puerta="cherry"):
    """Casita con entramado de madera, tejado a dos aguas, chimenea y huerto."""
    o = Obra()
    f = lambda fase, x0, y0, z0, x1, y1, z1, b: o.llenar(fase, x0, y0 - 1, z0, x1, y1 - 1, z1, b)
    s = lambda fase, x, y, z, b: o.poner(fase, x, y - 1, z, b)
    viga = "stripped_dark_oak_log[axis=%s]"
    f(SUELO, 2, 0, 1, 11, 0, 8, "cherry_planks")
    f(MUROS, 2, 1, 1, 11, 1, 8, "cobblestone")
    f(MUROS, 2, 2, 1, 11, 5, 8, muro)
    f(MUROS, 3, 1, 2, 10, 5, 7, "air")
    for x in (2, 5, 8, 11):
        for z in (1, 8):
            f(MUROS, x, 1, z, x, 5, z, viga % "y")
    f(MUROS, 2, 5, 8, 11, 5, 8, viga % "x")
    f(MUROS, 2, 5, 1, 11, 5, 1, viga % "x")
    f(HUECOS, 3, 2, 8, 4, 3, 8, CRISTAL)
    f(HUECOS, 9, 2, 8, 10, 3, 8, CRISTAL)
    f(HUECOS, 2, 2, 4, 2, 3, 5, CRISTAL)
    f(HUECOS, 11, 2, 4, 11, 3, 5, CRISTAL)
    o.puerta(HUECOS, 6, 0, 8, puerta)
    o.puerta(HUECOS, 7, 0, 8, puerta, "right")
    f(FORJADO, 3, 6, 4, 10, 6, 4, viga % "x")  # tirante del que cuelgan las luces
    for i in range(5):  # tejado, con la cumbrera de este a oeste
        f(TEJADO, 1, 5 + i, 9 - i, 12, 5 + i, 9 - i, f"{tejado}_stairs[facing=north,half=bottom,shape=straight]")
        f(TEJADO, 1, 5 + i, i, 12, 5 + i, i, f"{tejado}_stairs[facing=south,half=bottom,shape=straight]")
        if i < 3:
            for x in (2, 11):
                f(TEJADO, x, 6 + i, i + 2, x, 6 + i, 7 - i, muro)
    f(TEJADO, 1, 9, 4, 12, 9, 5, cumbrera)
    for x in (2, 11):
        f(TEJADO, x, 7, 4, x, 7, 5, "glass")
    f(REMATE, 10, 7, 2, 10, 12, 2, "bricks")
    s(LUCES, 5, 3, 9, "wall_torch[facing=south]")
    s(LUCES, 8, 3, 9, "wall_torch[facing=south]")
    s(LUCES, 6, 5, 4, "lantern[hanging=true]")
    s(LUCES, 4, 5, 4, "lantern[hanging=true]")
    f(SUELO, 6, 0, 9, 7, 0, 13, "gravel")
    f(SUELO, 1, 0, 11, 5, 0, 12, "farmland[moisture=7]")
    f(DETALLE, 1, 0, 13, 5, 0, 13, "water[level=0]")
    f(PLANTAS, 1, 1, 11, 5, 1, 11, "wheat[age=7]")
    f(PLANTAS, 1, 1, 12, 5, 1, 12, "carrots[age=7]")
    f(DETALLE, 1, 1, 10, 5, 1, 10, "cherry_fence")
    for x, z, b in ((9, 10, "pink_tulip"), (10, 11, "white_tulip"), (11, 12, "oxeye_daisy"), (9, 12, "allium"), (13, 12, "pink_tulip"), (12, 10, "allium")):
        s(PLANTAS, x, 1, z, b)
    s(LUCES, 13, 1, 13, "lantern[hanging=false]")
    return o


def teja():
    return tradicional("white_terracotta", "brick", "bricks", "spruce")


def azul():
    return tradicional("light_blue_terracotta", "spruce", "spruce_planks", "birch")


# --- La villa de la cúpula ---------------------------------------------------------------------------

def castillo_calvo():
    """Villa blanca de dos plantas con terraza, piscina, jardín y una calva reluciente por tejado."""
    o = Obra()
    f, s = o.llenar, o.poner
    blanco, cuarzo, madera = "white_concrete", "smooth_quartz", "stripped_dark_oak_wood[axis=y]"

    # suelo de la parcela
    f(SUELO, 2, -1, 0, 11, -1, 8, "birch_planks")
    f(SUELO, 6, -1, 9, 13, -1, 13, cuarzo)
    f(CIMIENTOS, 8, -2, 10, 12, -2, 12, "light_blue_concrete")
    for x, z in ((9, 11), (11, 11)):
        s(CIMIENTOS, x, -2, z, "sea_lantern")
    f(SUELO, 8, -1, 10, 12, -1, 12, "air")

    # planta baja
    f(MUROS, 2, 0, 0, 11, 3, 8, blanco)
    f(MUROS, 3, 0, 1, 10, 3, 7, "air")
    for x in (2, 5, 8, 11):
        f(MUROS, x, 0, 8, x, 3, 8, madera)
    for z in (0, 8):
        f(MUROS, 2, 0, z, 2, 3, z, madera)
        f(MUROS, 11, 0, z, 11, 3, z, madera)
    f(HUECOS, 3, 0, 8, 4, 2, 8, CRISTAL)
    f(HUECOS, 9, 0, 8, 10, 2, 8, CRISTAL)
    f(HUECOS, 2, 1, 2, 2, 2, 6, CRISTAL)
    f(HUECOS, 11, 1, 2, 11, 2, 6, CRISTAL)
    f(HUECOS, 4, 1, 0, 9, 2, 0, CRISTAL)
    f(HUECOS, 6, 2, 8, 7, 2, 8, CRISTAL)  # montante sobre la puerta
    o.puerta(HUECOS, 6, 0, 8, "dark_oak")
    o.puerta(HUECOS, 7, 0, 8, "dark_oak", "right")

    # forjado con vuelo y terraza
    f(FORJADO, 1, 4, 0, 12, 4, 9, cuarzo)

    # planta alta, retranqueada
    f(MUROS2, 3, 5, 1, 10, 7, 6, blanco)
    f(MUROS2, 4, 5, 2, 9, 7, 5, "air")
    f(HUECOS2, 4, 5, 6, 9, 7, 6, CRISTAL)
    f(MUROS2, 6, 5, 6, 7, 7, 6, madera)
    o.puerta(HUECOS2, 6, 5, 6, "birch")
    o.puerta(HUECOS2, 7, 5, 6, "birch", "right")
    f(HUECOS2, 3, 5, 3, 3, 6, 4, CRISTAL)
    f(HUECOS2, 10, 5, 3, 10, 6, 4, CRISTAL)
    for x in (2, 11):
        f(MUROS2, x, 5, 8, x, 7, 8, "quartz_pillar[axis=y]")

    # cubierta
    f(TEJADO, 2, 8, 0, 11, 8, 9, cuarzo)
    for z in (0, 9):
        f(TEJADO, 2, 8, z, 11, 8, z, "smooth_quartz_slab[type=top]")
    for x in (2, 11):
        f(TEJADO, x, 8, 0, x, 8, 9, "smooth_quartz_slab[type=top]")
        for z in (0, 9):
            s(TEJADO, x, 8, z, cuarzo)

    # la cúpula: media bola simétrica, con alturas de medio en medio bloque para que quede lisa
    medios = {}
    for x in range(2, 12):
        for z in range(0, 10):
            d = ((x - 6.5) ** 2 + (z - 4.5) ** 2) / 5.15**2
            if d < 1:
                medios[x, z] = max(2, round(2 * 5.2 * (1 - d) ** 0.5))
    for (x, z), h in medios.items():
        llenos, losa = divmod(h, 2)
        minimo = min(medios.get((x + dx, z + dz), 0) // 2 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        for k in range(min(minimo, llenos - 1), llenos):  # solo la cáscara
            s(REMATE, x, 9 + k, z, cuarzo)
        if losa:
            s(REMATE, x, 9 + llenos, z, "smooth_quartz_slab[type=bottom]")
    # el brillo de la calva: reflejo arriba, hacia la puerta y a un lado, a ras de la superficie
    enteros = sorted((c for c, h in medios.items() if h % 2 == 0), key=lambda c: (c[0] - 5) ** 2 + (c[1] - 6) ** 2)
    for x, z in enteros[:4]:
        s(REMATE, x, 8 + medios[x, z] // 2, z, "pearlescent_froglight[axis=y]")

    # barandilla de la terraza
    f(DETALLE, 1, 5, 9, 12, 5, 9, CRISTAL)
    f(DETALLE, 1, 5, 7, 1, 5, 8, CRISTAL)
    f(DETALLE, 12, 5, 7, 12, 5, 8, CRISTAL)
    for x in (4, 9):
        s(DETALLE, x, 5, 8, "quartz_stairs[facing=north,half=bottom,shape=straight]")  # tumbonas
    for x in (3, 10):
        s(PLANTAS, x, 5, 8, "flowering_azalea_leaves[persistent=true]")

    # interior
    for x in (3, 4):
        f(DETALLE, x, 0, 1, x, 1, 1, "bookshelf")
    for x in (8, 9, 10):
        s(DETALLE, x, 0, 1, cuarzo)
    s(DETALLE, 9, 1, 1, "flower_pot")
    for x in (6, 7):
        for z in (3, 4, 5, 6, 7):
            s(DETALLE, x, 0, z, "red_carpet")

    # piscina
    f(DETALLE, 8, -1, 10, 12, -1, 12, "water[level=0]")
    for x in (9, 11):
        s(DETALLE, x, 0, 9, "quartz_stairs[facing=north,half=bottom,shape=straight]")

    # jardín
    for x, z, b in ((0, 9, "pink_tulip"), (1, 9, "allium"), (3, 9, "white_tulip"), (4, 9, "oxeye_daisy"), (2, 10, "cornflower"), (3, 11, "pink_tulip"),
                    (4, 10, "allium"), (4, 12, "oxeye_daisy"), (2, 12, "white_tulip"), (0, 8, "cornflower"), (1, 6, "allium"), (0, 4, "pink_tulip"),
                    (1, 2, "oxeye_daisy"), (13, 7, "allium"), (12, 3, "pink_tulip")):
        s(PLANTAS, x, 0, z, b)
    for x, z in ((3, 12),):
        for dy, mitad in ((0, "lower"), (1, "upper")):
            s(PLANTAS, x, dy, z, f"peony[half={mitad}]")
    for x, z in [(0, z) for z in (0, 1, 3, 5, 7)] + [(13, z) for z in (0, 1, 2, 4, 6, 8)] + [(x, 13) for x in range(0, 6)]:
        s(PLANTAS, x, 0, z, "flowering_azalea_leaves[persistent=true]" if (x + z) % 3 == 0 else "azalea_leaves[persistent=true]")
    s(PLANTAS, 12, 0, 1, "moss_carpet")
    o.cerezo(1, 11, 4, 2)

    # luces
    for x in (5, 8):
        s(DETALLE, x, 0, 11 if x == 5 else 13, "dark_oak_fence")
        s(LUCES, x, 1, 11 if x == 5 else 13, "lantern[hanging=false]")
    for x in (5, 13):
        s(DETALLE, x, 0, 9, "dark_oak_fence")
        s(LUCES, x, 1, 9, "lantern[hanging=false]")
    for x, y, z in ((4, 3, 3), (9, 3, 3), (4, 3, 6), (9, 3, 6), (5, 7, 3), (8, 7, 3), (3, 3, 9), (10, 3, 9)):
        s(LUCES, x, y, z, "lantern[hanging=true]")
    return o


CASAS = {"moderna": moderna, "tradicional": tradicional, "teja": teja, "azul": azul, "castillo_calvo": castillo_calvo}

if __name__ == "__main__":
    SALIDA.mkdir(exist_ok=True)
    for n, hacer in CASAS.items():
        o = hacer()
        conectar(o)
        bloques = ordenar(o, (6.5, 4.5) if n == "castillo_calvo" else (6.5, 6.5))
        tam = [LADO, max(y for _, y, _, _ in bloques) + 1, LADO]
        cuerpo = ",\n".join(json.dumps(b, separators=(",", ":")) for b in bloques)
        (SALIDA / f"{n}.json").write_text(f'{{"tam":{json.dumps(tam, separators=(",", ":"))},"bloques":[\n{cuerpo}\n]}}\n')
        print(n, len(bloques), tam, "y mínima", min(y for _, y, _, _ in bloques))
