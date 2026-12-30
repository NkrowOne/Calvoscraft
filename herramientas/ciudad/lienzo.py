"""Lienzo de bloques: un volumen de 512x136x512 centrado en la plaza, que puede crecer hacia el norte y hacia el sur, con giros y conexiones automáticas."""
import contextlib

import numpy as np

R, Y0, ALTO = 256, 52, 136
GIRO = {"north": "east", "east": "south", "south": "west", "west": "north"}
DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPUESTO = {"north": "south", "south": "north", "east": "west", "west": "east"}


def girar_estado(b, r):
    """Gira un estado de bloque r cuartos de vuelta en el sentido del reloj visto desde arriba."""
    r %= 4
    if not r or "[" not in b:
        return b
    nombre, props = b[:-1].split("[")
    sal = []
    for p in props.split(","):
        k, v = p.split("=")
        if v in GIRO:
            for _ in range(r):
                v = GIRO[v]
        if k in GIRO:
            for _ in range(r):
                k = GIRO[k]
        if k == "axis" and r % 2 and v != "y":
            v = "z" if v == "x" else "x"
        if k == "rotation":
            v = str((int(v) + 2 * r) % 8 if nombre.startswith("tsa:") else (int(v) + 4 * r) % 16)
        sal.append(f"{k}={v}")
    return f"{nombre}[{','.join(sal)}]"


def ruido(x, z, escala, semilla, octavas=4):
    """Ruido suave en [0, 1]."""
    total, amp, suma = 0.0, 1.0, 0.0
    for o in range(octavas):
        rng = np.random.default_rng(semilla * 101 + o)
        malla = rng.random((257, 257))
        u, v = np.asarray(x) / escala * 2**o + 97.3 * o + 50, np.asarray(z) / escala * 2**o + 31.7 * o + 50
        i, j = np.floor(u).astype(int), np.floor(v).astype(int)
        fu, fv = u - i, v - j
        fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)
        i, j, i1, j1 = i % 257, j % 257, (i + 1) % 257, (j + 1) % 257
        n = (malla[i, j] * (1 - fu) + malla[i1, j] * fu) * (1 - fv) + (malla[i, j1] * (1 - fu) + malla[i1, j1] * fu) * fv
        total, suma, amp = total + n * amp, suma + amp, amp * 0.5
    return total / suma


def suave(v, a, b):
    t = np.clip((np.asarray(v, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


class Lienzo:
    def __init__(self):
        self.W = np.zeros((2 * R, ALTO, 2 * R), np.uint16)
        self.ids, self.paleta = {"air": 0}, ["air"]
        self.rz = R  # hasta dónde llega hacia el norte
        self.rs = R  # y hacia el sur
        self.arboles, self.apunta = [], None  # cada árbol: su pie y los bloques que quiso poner (arboledas.py)
        self.solos = set()  # postes que no se unen a lo que tengan al lado (farolas)

    @contextlib.contextmanager
    def arbol(self, x, y, z):
        """Lo que se dibuje dentro es un árbol con el pie en (x, y, z)."""
        antes, self.apunta = self.apunta, {}
        yield
        self.arboles.append(((int(x), int(y), int(z)), self.apunta))
        self.apunta = antes

    def ampliar_norte(self, n):
        """Añade n bloques vacíos por el norte (z negativa) sin mover lo ya dibujado."""
        self.W = np.concatenate([np.zeros((2 * R, ALTO, n), np.uint16), self.W], 2)
        self.rz += n

    def ampliar_sur(self, n):
        """Lo mismo por el sur."""
        self.W = np.concatenate([self.W, np.zeros((2 * R, ALTO, n), np.uint16)], 2)
        self.rs += n

    def id(self, b):
        if b not in self.ids:
            self.ids[b] = len(self.paleta)
            self.paleta.append(b)
        return self.ids[b]

    def dentro(self, x, y, z):
        return -R <= x < R and Y0 <= y < Y0 + ALTO and -self.rz <= z < self.rs

    def pon(self, x, y, z, b):
        x, y, z = int(x), int(y), int(z)
        if self.dentro(x, y, z):
            if "leaves" in b and "[" not in b:
                b += "[persistent=true]"
            if self.apunta is not None:
                self.apunta[x, y, z] = b
            self.W[x + R, y - Y0, z + self.rz] = self.id(b)

    def ver(self, x, y, z):
        x, y, z = int(x), int(y), int(z)
        return self.paleta[self.W[x + R, y - Y0, z + self.rz]] if self.dentro(x, y, z) else "air"

    def libre(self, x, y, z):
        return self.dentro(x, y, z) and self.W[int(x) + R, int(y) - Y0, int(z) + self.rz] == 0

    def si_libre(self, x, y, z, b):
        if self.libre(x, y, z):
            self.pon(x, y, z, b)
        elif self.apunta is not None:
            self.apunta.setdefault((int(x), int(y), int(z)), b)

    def cima(self, x, z):
        """Altura del bloque más alto de la columna."""
        c = np.flatnonzero(self.W[int(x) + R, :, int(z) + self.rz])
        return int(c[-1]) + Y0 if len(c) else Y0

    # --- Conexiones -----------------------------------------------------------------------------
    def _clases(self):
        """Por entrada de la paleta: lleno (cubo macizo) y familia de conexión."""
        no_lleno = ("slab", "stairs", "fence", "wall", "pane", "bars", "lantern", "trapdoor", "door", "leaves", "carpet", "grass", "fern", "flower", "tulip",
                    "torch", "chain", "candle", "water", "light", "sign", "button", "plate", "ladder", "vine", "potted", "bush", "petals", "litter", "bed", "banner",
                    "campfire", "daisy", "bluet", "allium", "cornflower", "lily", "rod", "chest", "bell", "head", "skull", "anvil", "cauldron", "lectern", "barrier",
                    "path", "farmland", "wheat", "carrots", "potatoes", "beetroots", "sapling", "dripleaf", "roots", "moss_carpet", "pickle", "grindstone", "stonecutter",
                    "rail", "scaffolding", "azalea", "peony", "lilac", "sunflower", "cane", "orchid", "poppy", "dandelion", "shrub", "mushroom", "air", "conduit",
                    "composter", "hopper", "brewing", "pumpkin", "melon", "eyeblossom", "lichen", "cobweb", "pot")
        llenos = ("grass_block", "mushroom_stem", "jack_o_lantern", "sea_lantern", "redstone_lamp", "lightning", "moss_block", "rooted_dirt", "flowering_azalea_leaves")
        ll, fam = [], []
        for b in self.paleta:
            n = b.split("[")[0]
            macizo = n in llenos or ":" not in n and not any(k in n for k in no_lleno)
            ll.append(macizo)
            f = ("valla" if n.endswith("_fence") and "nether" not in n else "vallab" if n == "nether_brick_fence" else "puerta" if n.endswith("fence_gate")
                 else "muro" if n.endswith("_wall") else "panel" if n.endswith(("_pane", "_bars")) else "escalera" if n.endswith("_stairs") else "")
            fam.append(f)
        return ll, fam

    def conectar(self):
        """Une vallas, muros y cristales con sus vecinos y dobla las escaleras en las esquinas, como haría el juego."""
        ll, fam = self._clases()
        conecta = {i for i, f in enumerate(fam) if f in ("valla", "vallab", "muro", "panel", "escalera")}
        pos = np.argwhere(np.isin(self.W, list(conecta)))
        nuevos = []
        n0 = len(ll)
        for i, k, j in pos:
            x, y, z = i - R, k + Y0, j - self.rz
            b = self.paleta[self.W[i, k, j]]
            f = fam[self.W[i, k, j]] if self.W[i, k, j] < n0 else ""
            nombre, _, props = b.partition("[")
            props = dict(p.split("=") for p in props[:-1].split(",")) if props else {}
            if f == "escalera":
                s = self._forma(x, y, z, props)
                if s != "straight":
                    nuevos.append((x, y, z, f"{nombre}[facing={props['facing']},half={props.get('half', 'bottom')},shape={s}]"))
                continue
            con = {}
            for d, (dx, dz) in DIRS.items():
                v = int(self.W[i + dx, k, j + dz]) if 0 <= i + dx < self.W.shape[0] and 0 <= j + dz < self.W.shape[2] else 0
                vf, vb = fam[v] if v < n0 else "", self.paleta[v]
                ok = ll[v] if v < n0 else False
                if f == "valla":
                    ok = ok or vf == "valla"
                elif f == "vallab":
                    ok = ok or vf == "vallab"
                else:
                    ok = ok or vf in ("muro", "panel")
                if vf == "puerta":
                    ok = f"facing={d}" not in vb and f"facing={OPUESTO[d]}" not in vb
                if vf == "escalera" and f"facing={OPUESTO[d]}" in vb:
                    ok = True
                con[d] = ok and (x, y, z) not in self.solos
            if f == "muro":
                arriba = self.ver(x, y + 1, z)
                alto = "tall" if ll[self.ids[arriba]] or arriba.split("[")[0].endswith("_wall") else "low"
                recto = (con["north"] and con["south"] and not con["east"] and not con["west"]) or (con["east"] and con["west"] and not con["north"] and not con["south"])
                poste = not recto or (arriba != "air" and not ll[self.ids[arriba]])
                p = ",".join(f"{d}={alto if c else 'none'}" for d, c in con.items()) + f",up={'true' if poste else 'false'}"
            else:
                p = ",".join(f"{d}={'true' if c else 'false'}" for d, c in con.items())
            nuevos.append((x, y, z, f"{nombre}[{p}]"))
        for n in nuevos:
            self.pon(*n)

    def _escalera(self, x, y, z):
        b = self.ver(x, y, z)
        if "_stairs" not in b:
            return None
        return dict(p.split("=") for p in b[:-1].split("[")[1].split(","))

    def _forma(self, x, y, z, p):
        f, mitad = p["facing"], p.get("half", "bottom")
        eje = lambda d: "z" if d in ("north", "south") else "x"
        izq = {"north": "west", "west": "south", "south": "east", "east": "north"}[f]

        def distinta(d):
            v = self._escalera(x + DIRS[d][0], y, z + DIRS[d][1])
            return v is None or v["facing"] != f or v.get("half", "bottom") != mitad

        dx, dz = DIRS[f]
        v = self._escalera(x + dx, y, z + dz)
        if v and v.get("half", "bottom") == mitad and eje(v["facing"]) != eje(f) and distinta(OPUESTO[v["facing"]]):
            return "outer_left" if v["facing"] == izq else "outer_right"
        v = self._escalera(x - dx, y, z - dz)
        if v and v.get("half", "bottom") == mitad and eje(v["facing"]) != eje(f) and distinta(v["facing"]):
            return "inner_left" if v["facing"] == izq else "inner_right"
        return "straight"


class Marco:
    """Coordenadas locales giradas: x a la derecha, z hacia el fondo; la fachada mira al norte local (z = 0)."""

    def __init__(self, L, x, y, z, giro=0):
        self.L, self.o, self.g = L, (x, y, z), giro % 4

    def abs(self, x, y, z):
        for _ in range(self.g):
            x, z = -z, x
        return self.o[0] + x, self.o[1] + y, self.o[2] + z

    def pon(self, x, y, z, b):
        self.L.pon(*self.abs(x, y, z), girar_estado(b, self.g))

    def ver(self, x, y, z):
        return girar_estado(self.L.ver(*self.abs(x, y, z)), 4 - self.g)

    def libre(self, x, y, z):
        return self.L.libre(*self.abs(x, y, z))

    def caja(self, x0, y0, z0, x1, y1, z1, b):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.pon(x, y, z, b() if callable(b) else b)
