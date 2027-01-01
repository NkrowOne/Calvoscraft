#!/usr/bin/env python3
"""Recorre la ciudad como un jugador (anda, salta 1, nada, trepa y cae) y falla si algo estorba o atrapa.

  python3 comprobar.py [ciudad.bin]

Comprueba que:
  1. cada puerta se alcanza desde el punto de aparición andando, sin saltar, y tiene despejado el paso de delante;
  2. de cualquier sitio público al que se pueda llegar, aunque sea cayendo o con un salto largo, se puede volver;
  3. el agua tiene una salida cerca;
  4. dentro de los edificios se cabe de pie en todas partes y cada escalera de mano lleva a una planta;
  5. no se ve tierra desde dentro ni colgando de un techo;
  6. las parcelas siguen siendo las del mundo ya creado (parcelas.npz);
  7. cada vecino recorre su paseo entero por suelo firme, sin agua, sin atravesar nada y sin entrar en una parcela.
"""
import json
import struct
import sys
import zlib
from collections import Counter
from pathlib import Path

import numpy as np
from numba import njit

import fachadas
import rutas
from lienzo import ALTO

AQUI = Path(__file__).resolve().parent
RECURSOS = AQUI.parents[1] / "mod/src/main/resources/calvoscraft"
TIERRA = ("dirt", "grass_block", "coarse_dirt", "rooted_dirt", "podzol", "farmland", "dirt_path", "mycelium")
LEJOS_DE_SALIDA = 20  # bloques a nado, como mucho, hasta poder salir del agua
AIRE, SOLIDO, AGUA, TREPA = 0, 1, 2, 3


def leer(archivo):
    """Bloques [x][y][z], paleta, hasta dónde llega (al este y al oeste, y al norte) y altura base. Al sur llega hasta donde acaban los bloques."""
    d = Path(archivo).read_bytes()
    firma, r, rz = struct.unpack(">III", d[:12])
    p = 12 if firma == 0xCA1706 else 16  # antes del barrio del sur llegaba igual de lejos por el sur que por los lados
    rs = r if firma == 0xCA1706 else struct.unpack(">I", d[12:16])[0]
    y0, alto, n = struct.unpack(">III", d[p:p + 12])
    p, paleta = p + 12, []
    for _ in range(n):
        k = struct.unpack(">H", d[p:p + 2])[0]
        paleta.append(d[p + 2:p + 2 + k].decode().removeprefix("minecraft:"))
        p += 2 + k
    nx, nz = r // 8, (rs + rz) // 16
    indice = [struct.unpack(">II", d[p + 8 * i:p + 8 * i + 8]) for i in range(nx * nz)]
    p += 8 * nx * nz
    W = np.zeros((2 * r, alto, rs + rz), np.uint16)
    for i, (o, m) in enumerate(indice):
        cx, cz = divmod(i, nz)
        t = np.frombuffer(zlib.decompress(d[p + o:p + o + m]), "<u2").reshape(alto, 16, 16)
        W[cx * 16:cx * 16 + 16, :, cz * 16:cz * 16 + 16] = t.transpose(2, 0, 1)
    return W, paleta, r, rz, y0


# --- Cómo choca cada bloque -----------------------------------------------------------------------------
SIN_CHOQUE = ("air", "light", "short_grass", "tall_grass", "fern", "large_fern", "bush", "firefly_bush", "torch", "wall_torch", "leaf_litter", "pink_petals", "wildflowers", "wheat", "carrots",
              "potatoes", "beetroots", "cornflower", "azure_bluet", "oxeye_daisy", "allium", "lily_of_the_valley", "blue_orchid", "peony", "dandelion", "poppy", "lilac", "sunflower", "sugar_cane",
              "white_tulip", "pink_tulip", "orange_tulip", "red_tulip", "cave_vines", "cave_vines_plant", "vine", "structure_void", "hanging_roots", "glow_lichen", "red_mushroom", "brown_mushroom",
              "redstone_wire", "tripwire", "spore_blossom", "pale_hanging_moss", "rail", "cobweb", "tsa:striped_towel")
SIN_CHOQUE_FINAL = ("_button", "_pressure_plate", "_sign", "_banner", "_rail", "_coral_fan")
MUEBLE_BAJO = {"polydecorations:long_flower_pot": 0.44, "polydecorations:basket": 0.44, "polydecorations:copper_campfire": 0.44}
MUEBLE_LIBRE = ("tsa:scattered_gold_coins", "tsa:small_gold_coin_piles", "tsa:document_stack", "tsa:striped_towel", "polydecorations:ghost_light", "polydecorations:burning_ghost_light",
                "polydecorations:copper_ghost_light", "polydecorations:rope")


def forma(estado):
    """(clase, base, alto): entre qué alturas del bloque choca un jugador que pasa por su centro."""
    n, _, p = estado.partition("[")
    p = dict(q.split("=") for q in p[:-1].split(",")) if p else {}
    if n in ("water", "bubble_column", "seagrass", "tall_seagrass", "kelp", "kelp_plant"):
        return AGUA, 0, 0
    if n in ("ladder", "scaffolding"):
        return TREPA, 0, 0
    if n in SIN_CHOQUE or n.endswith(SIN_CHOQUE_FINAL) or n in MUEBLE_LIBRE:
        return AIRE, 0, 0
    if n.endswith("sleeping_bag"):
        return SOLIDO, 0, 0.19
    if n in MUEBLE_BAJO:
        return SOLIDO, 0, MUEBLE_BAJO[n]
    if n.startswith("polydecorations:"):
        if n.endswith("wall_lantern"):
            return AIRE, 0, 0
        if n.endswith("_bench"):
            return SOLIDO, 0, 0.44
        if n.endswith("sign_post"):
            return SOLIDO, 0, 1.5
        if n.endswith("tool_rack"):
            return AIRE, 0, 0
        return SOLIDO, 0, 1
    if n.endswith(("_door", "_fence_gate")):
        return AIRE, 0, 0  # se abren
    if n.endswith("_trapdoor"):
        return (AIRE, 0, 0) if p.get("open") == "true" else (SOLIDO, 0.81, 1) if p.get("half") == "top" else (SOLIDO, 0, 0.19)
    if n.endswith("_slab"):
        t = p.get("type", "bottom")
        return SOLIDO, 0.5 if t == "top" else 0, 0.5 if t == "bottom" else 1
    if n.endswith("_stairs"):
        return SOLIDO, 0, 1  # la mitad baja se trata aparte, según por dónde se suba
    if n.endswith(("_fence", "_wall")):
        return SOLIDO, 0, 1.5
    if n.endswith("_carpet") or n == "moss_carpet":
        return SOLIDO, 0, 0.06
    if n.endswith("_bed"):
        return SOLIDO, 0, 0.56
    if n.endswith("lantern") and n not in ("sea_lantern", "jack_o_lantern"):
        return SOLIDO, 0.06 if p.get("hanging") == "true" else 0, 0.62
    if n.startswith("potted_") or n == "flower_pot":
        return SOLIDO, 0, 0.38
    fijos = {"lily_pad": 0.09, "dirt_path": 0.94, "farmland": 0.94, "campfire": 0.44, "soul_campfire": 0.44, "daylight_detector": 0.38, "stonecutter": 0.56, "enchanting_table": 0.75, "snow": 0.12,
             "chest": 0.88, "ender_chest": 0.88, "trapped_chest": 0.88, "cake": 0.5, "candle": 0.38, "sea_pickle": 0.38, "turtle_egg": 0.44, "honey_block": 0.94, "soul_sand": 0.88, "repeater": 0.12, "comparator": 0.12}
    if n in fijos or n.endswith("_candle"):
        return SOLIDO, 0, fijos.get(n, 0.38)
    return SOLIDO, 0, 1


def macizo(estado):
    """Cubo de obra: suelos, muros y techos, sin contar muebles, hojas ni cristales finos."""
    c, a, b = forma(estado)
    n = estado.split("[")[0]
    return c == SOLIDO and a == 0 and b == 1 and ":" not in n and not n.endswith(("leaves", "_stairs", "_pane", "_bars", "chain", "_rod", "azalea", "cauldron", "_shelf")) and n not in (
        "lectern", "composter", "barrel", "bookshelf", "bell", "anvil", "grindstone", "brewing_stand", "hopper", "decorated_pot", "barrier", "jukebox", "note_block", "loom", "smoker", "iron_bars")


# --- Red de pasos ----------------------------------------------------------------------------------------
@njit(cache=True)
def _suelo(cl, ba, al, x, y, z):
    """Altura de los pies en la celda y (relativa a y), o -1 si ahí no se puede estar de pie."""
    if y < 1 or y + 2 >= cl.shape[1]:
        return -1.0
    f = -1.0
    if cl[x, y, z] == 1:
        if ba[x, y, z] > 0 or al[x, y, z] >= 1:
            return -1.0
        f = al[x, y, z]
    elif cl[x, y - 1, z] == 1 and al[x, y - 1, z] >= 1:
        f = al[x, y - 1, z] - 1
    if f < 0:
        return -1.0
    return f if _cabe(cl, ba, x, y, z, f, 1.8) else -1.0


@njit(cache=True)
def _cabe(cl, ba, x, y, z, f, alto):
    """Hay sitio libre desde los pies (y + f) hasta `alto` más arriba. El bloque que se pisa no cuenta."""
    k = 1
    while k < f + alto - 1e-6:
        if y + k >= cl.shape[1]:
            return True
        if cl[x, y + k, z] == 1 and k + ba[x, y + k, z] < f + alto - 1e-6:
            return False
        k += 1
    return True


@njit(cache=True)
def _libre(cl, x, y, z):
    return cl[x, y, z] != 1


@njit(cache=True)
def pasos(cl, ba, al, esc, largo):
    """Todos los pasos posibles entre celdas, como pares (de, a) y su tipo: 0 andando, 1 con salto, 2 cayendo, 3 nadando o trepando, 4 salto largo."""
    nx, ny, nz = cl.shape
    F = np.full(cl.shape, -1.0, np.float32)
    for x in range(nx):
        for y in range(1, ny - 2):
            for z in range(nz):
                F[x, y, z] = _suelo(cl, ba, al, x, y, z)
    de, a, tipo = np.empty(largo, np.int32), np.empty(largo, np.int32), np.empty(largo, np.int8)
    n = 0
    DX, DZ = (1, -1, 0, 0), (0, 0, 1, -1)
    for x in range(1, nx - 1):
        for y in range(1, ny - 3):
            for z in range(1, nz - 1):
                c, f = cl[x, y, z], F[x, y, z]
                if c != 2 and c != 3 and f < 0:
                    continue
                yo = (x * ny + y) * nz + z
                if c == 2 or c == 3:
                    # Dentro del agua o de una escalera se sube y se baja.
                    for d in (1, -1):
                        if cl[x, y + d, z] in (2, 3) or cl[x, y + d, z] == 0 and (d < 0 or c == 3):
                            yy = y + d
                            if cl[x, yy, z] == 0 and F[x, yy, z] < 0:
                                if d < 0:
                                    continue
                                # Encima de la escalera: de ahí se pasa a un suelo a la misma altura.
                                for q in range(4):
                                    X, Z = x + DX[q], z + DZ[q]
                                    if 0 <= F[X, yy, Z] <= 0.1 and cl[x, yy + 1, z] != 1:
                                        de[n], a[n], tipo[n] = yo, (X * ny + yy) * nz + Z, 3
                                        n += 1
                                continue
                            de[n], a[n], tipo[n] = yo, (x * ny + yy) * nz + z, 3
                            n += 1
                for q in range(4):
                    X, Z = x + DX[q], z + DZ[q]
                    if c == 2 or c == 3:
                        if cl[X, y, Z] in (2, 3):
                            de[n], a[n], tipo[n] = yo, (X * ny + y) * nz + Z, 3
                            n += 1
                        elif F[X, y, Z] >= 0 and (c == 3 or F[X, y, Z] <= 0.5 or cl[x, y + 1, z] == 0):
                            de[n], a[n], tipo[n] = yo, (X * ny + y) * nz + Z, 3
                            n += 1
                        if c == 2 and cl[x, y + 1, z] == 0 and 0 <= F[X, y + 1, Z] <= 0.5:
                            de[n], a[n], tipo[n] = yo, (X * ny + y + 1) * nz + Z, 3
                            n += 1
                        if f < 0:
                            continue
                    # A pie: mismo nivel, subir o caer.
                    hecho = False
                    for dy in (0, 1, 2):
                        g = F[X, y + dy, Z]
                        if g < 0:
                            continue
                        sube = dy + g - f
                        if sube > 1.25 or sube < -1.0:
                            continue
                        if not _cabe(cl, ba, x, y, z, f, 1.8 + max(0.0, sube)):
                            continue
                        medio = esc[X, y + dy - 1, Z] if dy + g >= 1 and y + dy >= 1 else 0
                        suave = sube <= 0.6 or sube <= 1.01 and medio == q + 1
                        de[n], a[n], tipo[n] = yo, (X * ny + y + dy) * nz + Z, 0 if suave else 1
                        n += 1
                        hecho = dy == 0 or hecho
                    if not hecho and _libre(cl, X, y, Z) and _libre(cl, X, y + 1, Z) and (f < 0.21 or _libre(cl, X, y + 2, Z)):
                        for yy in range(y, 0, -1):
                            if cl[X, yy, Z] in (2, 3) or F[X, yy, Z] >= 0:
                                baja = y + f - yy - max(0.0, F[X, yy, Z])
                                medio = esc[x, y - 1, z]  # bajar por una escalera también es andar
                                contrario = (2, 1, 4, 3)[q]
                                andando = cl[X, yy, Z] != 2 and (baja <= 0.6 or baja <= 1.01 and medio == contrario)
                                de[n], a[n], tipo[n] = yo, (X * ny + yy) * nz + Z, 0 if andando else 2
                                n += 1
                                break
                            if cl[X, yy, Z] == 1:
                                break
                    # Salto largo por encima de un hueco: solo sirve para saber hasta dónde se puede llegar.
                    if f >= 0 and _cabe(cl, ba, x, y, z, f, 3.0):
                        for t in (2, 3, 4):
                            XX, ZZ = x + DX[q] * t, z + DZ[q] * t
                            if not (0 < XX < nx - 1 and 0 < ZZ < nz - 1):
                                break
                            Xm, Zm = XX - DX[q], ZZ - DZ[q]
                            if not (_libre(cl, Xm, y + 1, Zm) and _libre(cl, Xm, y + 2, Zm) and (_libre(cl, Xm, y, Zm) or al[Xm, y, Zm] <= 1)):
                                break
                            for dy in (0, 1):
                                g = F[XX, y + dy, ZZ]
                                if g >= 0 and dy + g - f <= (1.25 if t < 4 else 0.1):
                                    de[n], a[n], tipo[n] = yo, (XX * ny + y + dy) * nz + ZZ, 4
                                    n += 1
                if n > largo - 64:
                    return de[:0], a[:0], tipo[:0], F
    return de[:n], a[:n], tipo[:n], F


@njit(cache=True)
def _csr(de, a, total):
    ini = np.zeros(total + 1, np.int64)
    for i in de:
        ini[i + 1] += 1
    for i in range(total):
        ini[i + 1] += ini[i]
    pos, sal = ini.copy(), np.empty(len(de), np.int32)
    for i in range(len(de)):
        sal[pos[de[i]]] = a[i]
        pos[de[i]] += 1
    return ini, sal


@njit(cache=True)
def _lejania(ini, sal, origen):
    """Pasos desde los orígenes hasta cada celda; -1 si no se llega."""
    d = np.full(len(ini) - 1, -1, np.int32)
    cola = np.empty(len(ini), np.int32)
    n = 0
    for o in origen:
        if d[o] < 0:
            d[o] = 0
            cola[n] = o
            n += 1
    i = 0
    while i < n:
        p = cola[i]
        i += 1
        for k in range(ini[p], ini[p + 1]):
            q = sal[k]
            if d[q] < 0:
                d[q] = d[p] + 1
                cola[n] = q
                n += 1
    return d


class Ciudad:
    def __init__(self, archivo):
        self.W, self.paleta, self.R, self.RZ, self.Y0 = leer(archivo)
        self.meta = json.loads(Path(archivo).with_suffix(".json").read_text())
        fs = [forma(b) for b in self.paleta]
        tabla = lambda i, t: np.array([f[i] for f in fs], t)[self.W]
        self.cl, self.ba, self.al = tabla(0, np.int8), tabla(1, np.float32), tabla(2, np.float32)
        lado = {"east": 1, "west": 2, "south": 3, "north": 4}
        esc = [lado[b.split("facing=")[1].split(",")[0].rstrip("]")] if "_stairs[" in b and "half=top" not in b else 0 for b in self.paleta]
        self.esc = np.array(esc, np.int8)[self.W]
        self.macizo = np.array([macizo(b) for b in self.paleta])[self.W]
        self.tierra = np.array([b.split("[")[0] in TIERRA for b in self.paleta])[self.W]
        self.de, self.a, self.tipo, self.F = pasos(self.cl, self.ba, self.al, self.esc, 24_000_000)
        assert len(self.de), "faltan huecos para los pasos"
        s = self.meta["spawn"]
        self.spawn = self.num(s["x"], s["y"], s["z"])

    def num(self, x, y, z):
        _, ny, nz = self.W.shape
        return ((int(np.floor(x)) + self.R) * ny + int(np.floor(y)) - self.Y0) * nz + int(np.floor(z)) + self.RZ

    def pos(self, n):
        x, y, z = np.unravel_index(n, self.W.shape)
        return int(x) - self.R, int(y) + self.Y0, int(z) - self.RZ

    def red(self, tipos, reves=False):
        v = np.isin(self.tipo, tipos)
        a, b = (self.a[v], self.de[v]) if reves else (self.de[v], self.a[v])
        return _csr(a, b, self.W.size)

    def bloque(self, x, y, z):
        return self.paleta[self.W[x + self.R, y - self.Y0, z + self.RZ]]


def grupos(c, celdas):
    """Reúne celdas cercanas para que el informe sea corto."""
    cuenta = Counter()
    ejemplo = {}
    for n in celdas:
        x, y, z = c.pos(n)
        k = (x // 12, z // 12)
        cuenta[k] += 1
        ejemplo.setdefault(k, (x, y, z))
    return [f"{ejemplo[k]} y {v - 1} más" if v > 1 else f"{ejemplo[k]}" for k, v in cuenta.most_common()]


def parcelas_guardadas():
    """Las parcelas tal y como están en el mundo ya creado: (id, tamaño, x, y, z, lado), nombres de bloque y qué nombre va en cada celda."""
    d = np.load(AQUI / "parcelas.npz")
    paleta, celdas, ini = d["paleta"].tolist(), d["bloques"], 0
    for p in d["datos"].tolist():
        n = p[5] * ALTO * p[5]
        yield p, paleta, celdas[ini:ini + n].reshape(p[5], ALTO, p[5])
        ini += n


def comprobar(archivo):
    c = Ciudad(archivo)
    fallos = {}
    anotar = lambda que, donde: fallos.setdefault(que, []).append(donde)
    andando = _lejania(*c.red([0]), np.array([c.spawn]))
    vuelta_andando = _lejania(*c.red([0], True), np.array([c.spawn]))
    llega = _lejania(*c.red([0, 1, 2, 3, 4]), np.array([c.spawn]))
    vuelve = _lejania(*c.red([0, 1, 2, 3], True), np.array([c.spawn]))
    canto = np.ones(c.W.shape, bool)
    canto[1:-1, :, 1:-1] = False  # en el borde del boceto sigue el mundo
    llega[canto.ravel()] = -1

    # 1. Puertas.
    for e in c.meta["entradas"]:
        x, y, z, dx, dz = e["x"], e["y"], e["z"], e["dx"], e["dz"]
        for t in range(e["ancho"]):
            px, pz = x + (t if dz else 0), z + (t if dx else 0)
            n = c.num(px, y, pz)
            if andando[n] < 0 or vuelta_andando[n] < 0:
                anotar("puertas a las que no se llega andando", f"{e['n']} {(px, y, pz)}")
            for k in (1, 2, 3):
                if andando[c.num(px - dx * k, y, pz - dz * k)] < 0:
                    anotar("puertas que no dejan pasar adentro", f"{e['n']} {(px - dx * k, y, pz - dz * k)}")
            alto = y
            for k in range(1, e["libre"] + 1):
                qx, qz = px + dx * k, pz + dz * k
                sitio = [j for j in (alto + 1, alto, alto - 1) if c.F[qx + c.R, j - c.Y0, qz + c.RZ] >= 0]
                if not sitio:
                    anotar("puertas con algo delante", f"{e['n']} {(qx, alto, qz)} {c.bloque(qx, alto, qz)}")
                    break
                alto = sitio[0]
                for j in range(alto, alto + 3):
                    b = c.bloque(qx, j, qz)
                    if b.split("[")[0] not in ("air", "light") and not (j == alto and b.endswith(("_slab[type=bottom]", "_carpet"))) and not (j == alto + 2 and b.startswith("lantern")):
                        anotar("puertas con algo delante", f"{e['n']} {(qx, j, qz)} {b}")
    for p in c.meta["parcelas"]:
        n = c.num(p["x"] + p["l"] // 2 - 1, p["y"] + 1, p["z"] + p["l"] + 1)
        if llega[n] < 0 and llega[n + c.W.shape[2]] < 0 and llega[n - c.W.shape[2]] < 0:
            anotar("parcelas a las que no se llega", str(p["id"]))

    # Todas las plantas del Party Club Sahur: se llega a cada asiento por su escalera.
    for x, y, z, _ in c.meta.get("fiesta", {}).get("asientos", ()):
        x, y, z = (int(np.floor(v)) for v in (x, y, z))
        if all(andando[c.num(x + i, y + h, z + k)] < 0 for i in (-1, 0, 1) for k in (-1, 0, 1) for h in (-1, 0, 1)):
            anotar("asientos a los que no se llega", str((x, y, z)))

    # 2. Sitios de los que no se sale.
    for g in grupos(c, np.flatnonzero((llega >= 0) & (vuelve < 0))):
        anotar("sitios de los que no se puede salir", g)

    # 3. Salidas del agua cercanas.
    agua, plano = (c.cl == AGUA).ravel(), c.cl.ravel()
    nada = np.isin(c.tipo, [3])
    sale = nada & agua[c.de] & (plano[c.a] != AGUA)
    dentro = nada & agua[c.de] & agua[c.a]
    lejos = _lejania(*_csr(c.a[dentro], c.de[dentro], c.W.size), np.unique(c.de[sale]))
    mal = agua & (llega >= 0) & ((lejos < 0) | (lejos > LEJOS_DE_SALIDA))
    for g in grupos(c, np.flatnonzero(mal)):
        anotar(f"agua a más de {LEJOS_DE_SALIDA} bloques de una salida", g)

    # 4. Interiores: altura libre y escaleras.
    F3, llega3 = c.F, llega.reshape(c.W.shape)
    bajo_techo = np.flip(np.cumsum(np.flip(c.macizo, 1), 1), 1)
    for e in c.meta["edificios"]:
        ax, bx, az, bz = e["x0"] + c.R, e["x1"] + c.R, e["z0"] + c.RZ, e["z1"] + c.RZ
        if e["n"] in fachadas.SALTOS:  # sus muros tienen dos bloques de grueso: lo que queda en ellos es el hueco de una ventana, que se ve desde fuera
            ax, bx, az, bz = ax + 2, bx - 2, az + 2, bz - 2
        for y in range(e["y0"] - c.Y0, e["y1"] - c.Y0 + 1):
            pie = (F3[ax:bx + 1, y, az:bz + 1] >= 0) & (llega3[ax:bx + 1, y, az:bz + 1] >= 0) & (bajo_techo[ax:bx + 1, y + 1, az:bz + 1] > 0)
            for i, k in zip(*np.nonzero(pie & ~c.macizo[ax:bx + 1, y, az:bz + 1])):
                x, z = ax + i, az + k
                bajo_pie = slice(max(0, y - 3), y)  # si al lado se está más abajo, esto es la parte de arriba de un mueble
                encima_de_mueble = max(llega3[x + i, bajo_pie, z + k].max() for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1))) >= 0
                if c.macizo[x, y - 1, z] and c.macizo[x, y + 1:y + 3, z].any() and not encima_de_mueble:
                    anotar("techos bajos dentro de un edificio", f"{e['n']} {(int(x) - c.R, y + c.Y0, int(z) - c.RZ)}")
            # Rincones sin sitio para estar de pie pegados a donde sí se está.
            hueco = c.macizo[ax:bx + 1, y - 1, az:bz + 1] & (c.cl[ax:bx + 1, y, az:bz + 1] == AIRE) & c.macizo[ax:bx + 1, y + 1, az:bz + 1]
            for i, k in zip(*np.nonzero(hueco)):
                x, z = ax + i, az + k
                if max(llega3[x + 1, y, z], llega3[x - 1, y, z], llega3[x, y, z + 1], llega3[x, y, z - 1]) >= 0:
                    anotar("techos bajos dentro de un edificio", f"{e['n']} {(int(x) - c.R, y + c.Y0, int(z) - c.RZ)}")
    trepa = c.cl == TREPA
    for x, y, z in np.argwhere(trepa & ~np.roll(trepa, -1, 1)):
        n = (x * c.W.shape[1] + y) * c.W.shape[2] + z
        vecinos = [(x + i, y + j, z + k) for j in (0, 1) for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        if llega[n] < 0:
            anotar("escaleras de mano a las que no se llega", str(c.pos(n)))
        elif not any(F3[v] >= 0 and llega3[v] >= 0 and (v[1] == y + 1 or not trepa[x, y - 1, z]) for v in vecinos):
            anotar("escaleras de mano que no llevan a ningún sitio", str(c.pos(n)))

    # 5. Tierra a la vista.
    vacio = ~c.macizo & (c.cl != AGUA)
    dentro_e = np.zeros_like(vacio)
    for e in c.meta["edificios"]:
        dentro_e[e["x0"] + c.R:e["x1"] + c.R + 1, e["y0"] - c.Y0:e["y1"] - c.Y0 + 1, e["z0"] + c.RZ:e["z1"] + c.RZ + 1] = True
    interior = vacio & dentro_e & (bajo_techo > 0)
    ve = np.zeros_like(vacio)
    for eje in (0, 1, 2):
        for s in (1, -1):
            ve |= np.roll(interior, s, eje)
    ve |= np.roll(vacio, 1, 1)  # colgando: con aire justo debajo
    for g in grupos(c, np.flatnonzero((c.tierra & ve).ravel())):
        anotar("tierra a la vista en un interior o en un techo", g)

    # 6. Parcelas intactas: las del mundo ya creado, idénticas; las nuevas, después de ellas, llanas y vacías.
    ids = {b: i for i, b in enumerate(c.paleta)}
    viejas = list(parcelas_guardadas())
    if [p["id"] for p in c.meta["parcelas"]] != list(range(1, len(c.meta["parcelas"]) + 1)):
        anotar("parcelas cambiadas", "los números no van seguidos")
    for p in c.meta["parcelas"][len(viejas):]:
        x, z, l, y = p["x"] + c.R, p["z"] + c.RZ, p["l"], p["y"] - c.Y0
        if (c.W[x:x + l, y, z:z + l] != ids["grass_block"]).any() or c.W[x:x + l, y + 1:, z:z + l].any():
            anotar("parcelas nuevas con algo dentro", str(p["id"]))
    for p, (q, nombres, celdas) in zip(c.meta["parcelas"], viejas):
        x, z, l = p["x"] + c.R, p["z"] + c.RZ, p["l"]
        if [p[k] for k in ("id", "t", "x", "y", "z", "l")] != q or (c.W[x:x + l, :, z:z + l] != np.array([ids.get(b, -1) for b in nombres])[celdas]).any():
            anotar("parcelas cambiadas", str(p["id"]))

    # 7. Paseos de los vecinos.
    paseos, van = c.meta["paseos"], rutas.quien_va(RECURSOS)
    for r in sorted(van):
        if r >= len(paseos):
            anotar("vecinos sin ruta", " y ".join(van[r]))
    for r, que, donde in rutas.revisar(c.bloque, paseos, c.meta["parcelas"]):
        anotar("vecinos que no pueden andar por su ruta", f"ruta {r} ({' y '.join(van.get(r, ['nadie']))}): {que} en {donde}")
    publico = int((llega >= 0).sum())
    print(f"{publico} sitios a los que se llega, {len(c.meta['entradas'])} puertas, {len(c.meta['edificios'])} edificios, {len(c.meta['paseos'])} paseos de vecinos, salida del agua más lejana a {int(lejos[agua & (llega >= 0)].max())} bloques")
    for que, donde in fallos.items():
        print(f"\nMAL · {que}: {len(donde)}")
        for d in donde[:25]:
            print("   ", d)
    return not fallos


if __name__ == "__main__":
    archivo = sys.argv[1] if len(sys.argv) > 1 else RECURSOS / "ciudad.bin"
    if not comprobar(archivo):
        sys.exit(1)
    print("Todo bien: se entra, se sale y se cabe en todas partes.")
