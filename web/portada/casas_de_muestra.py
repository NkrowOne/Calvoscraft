"""Casas de ejemplo en las parcelas, solo para las imágenes: en el juego están vacías hasta que alguien las reclama."""
import json
from pathlib import Path

import numpy as np

CIUDAD = Path(__file__).resolve().parents[2] / "mod/src/main/resources/calvoscraft/ciudad.json"
LADO = 14  # de una parcela pequeña
CRISTAL_X, CRISTAL_Z = "glass_pane[east=true,west=true]", "glass_pane[north=true,south=true]"


class Obra:
    """Pone bloques en una copia de la ciudad, con x y z desde la esquina de la parcela e y desde su suelo."""

    def __init__(self, W, paleta, origen, parcela):
        self.W, self.paleta, self.base = W, paleta, np.array([parcela["x"], parcela["y"], parcela["z"]]) - origen

    def llenar(self, x0, y0, z0, x1, y1, z1, bloque):
        if bloque not in self.paleta:
            self.paleta.append(bloque)
        a, b = self.base + (x0, y0, z0), self.base + (x1, y1, z1) + 1
        self.W[a[0] : b[0], a[1] : b[1], a[2] : b[2]] = self.paleta.index(bloque)

    def poner(self, x, y, z, bloque):
        self.llenar(x, y, z, x, y, z, bloque)

    def limpiar(self):
        self.llenar(0, 1, 0, LADO - 1, 18, LADO - 1, "air")
        self.llenar(0, 0, 0, LADO - 1, 0, LADO - 1, "grass_block[snowy=false]")

    def puerta(self, x, z, madera, bisagra="left"):
        for y, mitad in ((1, "lower"), (2, "upper")):
            self.poner(x, y, z, f"{madera}_door[facing=north,half={mitad},hinge={bisagra},open=false]")

    def cerezo(self, x, z, alto=5, radio=3):
        rng = np.random.default_rng(x * 31 + z)
        for a in range(-radio, radio + 1):
            for b in range(-2, 3):
                for c in range(-radio, radio + 1):
                    if (a * a + c * c) / radio**2 + (b / 2.2) ** 2 <= 1.12 - 0.3 * rng.random():
                        self.poner(x + a, alto + 1 + b, z + c, "cherry_leaves")
        self.llenar(x, 1, z, x, alto, z, "cherry_log[axis=y]")


def moderna(o):
    """Casa blanca con madera, terraza y piscina. La entrada de la parcela queda al sur."""
    f, s = o.llenar, o.poner
    o.limpiar()
    f(1, 0, 1, 9, 0, 8, "oak_planks")
    f(1, 1, 1, 9, 4, 8, "white_concrete")
    f(2, 1, 2, 8, 4, 7, "air")
    f(2, 1, 8, 5, 3, 8, CRISTAL_X)
    f(1, 1, 3, 1, 3, 6, CRISTAL_Z)
    f(9, 1, 3, 9, 3, 6, CRISTAL_Z)
    f(6, 1, 8, 8, 4, 8, "stripped_oak_wood[axis=y]")
    o.puerta(7, 8, "dark_oak")
    f(0, 5, 0, 10, 5, 9, "smooth_quartz")
    f(4, 6, 1, 10, 9, 7, "white_concrete")
    f(5, 6, 2, 9, 9, 6, "air")
    f(5, 6, 7, 9, 8, 7, CRISTAL_X)
    f(4, 6, 2, 4, 8, 5, CRISTAL_Z)
    f(10, 6, 3, 10, 8, 6, CRISTAL_Z)
    f(10, 6, 1, 10, 9, 2, "stripped_oak_wood[axis=y]")
    f(4, 10, 1, 10, 10, 7, "moss_block")
    f(3, 10, 0, 11, 10, 0, "smooth_quartz")
    f(3, 10, 8, 11, 10, 8, "smooth_quartz")
    f(3, 10, 0, 3, 10, 8, "smooth_quartz")
    f(11, 10, 0, 11, 10, 8, "smooth_quartz")
    for x, z in ((5, 2), (7, 3), (9, 2), (5, 6), (8, 6), (10, 4)):
        s(x, 11, z, "flowering_azalea" if (x + z) % 2 else "azalea")
    f(0, 6, 9, 10, 6, 9, CRISTAL_X)
    f(0, 6, 0, 0, 6, 8, CRISTAL_Z)
    for z in (2, 4, 6):
        s(1, 6, z, "flowering_azalea_leaves")
    for x, y, z in ((3, 4, 4), (6, 4, 5), (7, 9, 4)):
        s(x, y, z, "lantern[hanging=true]")
    s(5, 1, 3, "bookshelf")
    s(6, 1, 3, "bookshelf")
    f(10, 0, 1, 13, 0, 8, "smooth_quartz")
    f(11, 0, 2, 12, 0, 7, "water[level=0]")
    f(11, -1, 2, 12, -1, 7, "light_blue_concrete")
    s(13, 1, 1, "flowering_azalea")
    s(13, 1, 8, "lantern[hanging=false]")
    f(6, 0, 9, 7, 0, 13, "smooth_stone")
    for x, z, b in ((1, 10, "pink_tulip"), (2, 11, "allium"), (3, 10, "oxeye_daisy"), (1, 12, "cornflower"), (4, 12, "pink_tulip"), (3, 13, "allium"), (9, 10, "oxeye_daisy"), (9, 13, "cornflower"), (13, 12, "oxeye_daisy")):
        s(x, 1, z, b)
    s(5, 1, 10, "lantern[hanging=false]")
    s(8, 1, 12, "lantern[hanging=false]")
    o.cerezo(11, 11)


def tradicional(o, muro="white_terracotta", tejado="dark_oak", cumbrera="dark_oak_planks", puerta="cherry"):
    """Casita con entramado de madera, tejado a dos aguas, chimenea y huerto."""
    f, s = o.llenar, o.poner
    viga = "stripped_dark_oak_log[axis=%s]"
    o.limpiar()
    f(2, 0, 1, 11, 0, 8, "cherry_planks")
    f(2, 1, 1, 11, 1, 8, "cobblestone")
    f(2, 2, 1, 11, 5, 8, muro)
    f(3, 1, 2, 10, 5, 7, "air")
    for x in (2, 5, 8, 11):
        for z in (1, 8):
            f(x, 1, z, x, 5, z, viga % "y")
    f(2, 5, 8, 11, 5, 8, viga % "x")
    f(2, 5, 1, 11, 5, 1, viga % "x")
    f(3, 2, 8, 4, 3, 8, CRISTAL_X)
    f(9, 2, 8, 10, 3, 8, CRISTAL_X)
    f(2, 2, 4, 2, 3, 5, CRISTAL_Z)
    f(11, 2, 4, 11, 3, 5, CRISTAL_Z)
    o.puerta(6, 8, puerta)
    o.puerta(7, 8, puerta, "right")
    for i in range(5):  # tejado, con la cumbrera de este a oeste
        f(1, 5 + i, 9 - i, 12, 5 + i, 9 - i, f"{tejado}_stairs[facing=north,half=bottom,shape=straight]")
        f(1, 5 + i, i, 12, 5 + i, i, f"{tejado}_stairs[facing=south,half=bottom,shape=straight]")
        if i < 3:
            for x in (2, 11):
                f(x, 6 + i, i + 2, x, 6 + i, 7 - i, muro)
    f(1, 9, 4, 12, 9, 5, cumbrera)
    for x in (2, 11):
        f(x, 7, 4, x, 7, 5, "glass")
    f(10, 7, 2, 10, 12, 2, "bricks")
    s(5, 3, 9, "wall_torch[facing=south]")
    s(8, 3, 9, "wall_torch[facing=south]")
    s(6, 5, 4, "lantern[hanging=true]")
    s(4, 4, 4, "lantern[hanging=true]")
    f(6, 0, 9, 7, 0, 13, "gravel")
    f(1, 0, 11, 5, 0, 12, "farmland[moisture=7]")
    f(1, 1, 11, 5, 1, 11, "wheat[age=7]")
    f(1, 1, 12, 5, 1, 12, "carrots[age=7]")
    f(1, 0, 13, 5, 0, 13, "water[level=0]")
    f(1, 1, 10, 5, 1, 10, "cherry_fence[east=true,west=true]")
    for x, z, b in ((9, 10, "pink_tulip"), (10, 11, "white_tulip"), (11, 12, "oxeye_daisy"), (9, 12, "allium"), (13, 12, "pink_tulip"), (12, 10, "allium")):
        s(x, 1, z, b)
    s(13, 1, 13, "lantern[hanging=false]")


def teja(o):
    tradicional(o, "white_terracotta", "brick", "bricks", "spruce")


def azul(o):
    tradicional(o, "light_blue_terracotta", "spruce", "spruce_planks", "birch")


CASAS = {9: moderna, 10: tradicional, 11: azul, 12: moderna, 25: tradicional, 26: teja, 27: teja}


def construir(W, paleta, origen):
    """Añade las casas a W y a la paleta. Devuelve la ciudad cambiada; la original no se toca."""
    W, paleta = W.copy(), list(paleta)
    parcelas = {p["id"]: p for p in json.loads(CIUDAD.read_text())["parcelas"]}
    for n, casa in CASAS.items():
        assert parcelas[n]["l"] == LADO, f"La parcela {n} no es pequeña"
        casa(Obra(W, paleta, origen, parcelas[n]))
    return W, paleta
