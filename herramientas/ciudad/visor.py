"""Visor rápido: dibuja la ciudad con las texturas del juego sin abrir Minecraft.

Necesita los assets del cliente descomprimidos (variable CALVOS_ASSETS, carpeta que contiene assets/minecraft).
"""
import json
import math
import os
from functools import lru_cache
from pathlib import Path

import numpy as np
from numba import njit, prange
from PIL import Image

A = Path(os.environ.get("CALVOS_ASSETS", "assets")) / "assets/minecraft"
TINTES = {"grass": (121, 192, 90), "hoja": (89, 174, 48), "agua": (63, 118, 228), "abedul": (128, 167, 85), "abeto": (97, 153, 97)}
CARAS = ["down", "up", "north", "south", "west", "east"]


@lru_cache(None)
def _json(p):
    return json.loads((A / p).read_text())


@lru_cache(None)
def modelo(nombre):
    nombre = nombre.split(":")[-1]
    m = _json(f"models/{nombre}.json")
    tex, elems = {}, None
    if "parent" in m and not m["parent"].endswith(("block/block", "generated")):
        tex, elems = modelo(m["parent"])
        tex = dict(tex)
    tex = {**tex, **{k: (v["sprite"] if isinstance(v, dict) else v) for k, v in m.get("textures", {}).items()}}
    return tex, m.get("elements", elems)


def _tex(tex, ref):
    for _ in range(9):
        if not ref.startswith("#"):
            return ref.split(":")[-1]
        ref = tex.get(ref[1:], "block/stone")
    return "block/stone"


def partir(estado):
    nombre, _, props = estado.partition("[")
    return nombre, dict(p.split("=") for p in props.rstrip("]").split(",")) if props else {}


def _casa(cond, props):
    if "OR" in cond:
        return any(_casa(c, props) for c in cond["OR"])
    if "AND" in cond:
        return all(_casa(c, props) for c in cond["AND"])
    return all(props.get(k, "false" if v in ("true", "false") else "none") in str(v).split("|") for k, v in cond.items())


def modelos_de(estado):
    nombre, props = partir(estado)
    bs = _json(f"blockstates/{nombre}.json")
    if "variants" in bs:
        mejor, puntos = None, -1
        for k, v in bs["variants"].items():
            c = dict(p.split("=") for p in k.split(",")) if k else {}
            if all(props.get(a, b) == b for a, b in c.items()):
                n = sum(a in props for a in c)
                if n > puntos:
                    mejor, puntos = v, n
        v = mejor
        return [v[0] if isinstance(v, list) else v]
    sal = []
    for p in bs["multipart"]:
        if "when" not in p or _casa(p["when"], props):
            a = p["apply"]
            sal.append(a[0] if isinstance(a, list) else a)
    return sal


class Atlas:
    def __init__(self):
        self.ids, self.imgs = {}, []

    def id(self, nombre):
        if nombre not in self.ids:
            f = A / "textures" / f"{nombre}.png"
            im = Image.open(f).convert("RGBA") if f.exists() else Image.new("RGBA", (16, 16), (255, 0, 255, 255))
            im = im.crop((0, 0, im.width, im.width)).resize((16, 16), Image.NEAREST)
            self.ids[nombre] = len(self.imgs)
            self.imgs.append(np.asarray(im))
        return self.ids[nombre]


def girar(caja, tex, rx, ry):
    """Gira caja y caras en pasos de 90 grados (x y luego y), como los blockstates."""
    (x0, y0, z0, x1, y1, z1), t = caja, list(tex)
    for _ in range(int(rx) // 90 % 4):
        y0, y1, z0, z1 = z0, z1, 16 - y1, 16 - y0
        d, u, n, s, w, e = t
        t = [n, s, u, d, w, e]
    for _ in range(int(ry) // 90 % 4):
        x0, x1, z0, z1 = 16 - z1, 16 - z0, x0, x1
        d, u, n, s, w, e = t
        t = [d, u, w, e, s, n]
    return (x0, y0, z0, x1, y1, z1), t


def tinte(nombre, tex):
    if nombre == "water":
        return TINTES["agua"]
    if "birch_leaves" in nombre:
        return TINTES["abedul"]
    if "spruce_leaves" in nombre:
        return TINTES["abeto"]
    if nombre in ("oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "vine"):
        return TINTES["hoja"]
    if nombre in ("short_grass", "tall_grass", "fern", "large_fern", "sugar_cane", "bush") or tex.endswith("grass_block_top"):
        return TINTES["grass"]
    if nombre == "lily_pad":
        return (32, 128, 48)
    return None


def preparar(paleta):
    atlas, cajas, ini, tipo = Atlas(), [], [], []
    for e in paleta:
        nombre, props = partir(e)
        ini.append(len(cajas))
        if nombre in ("air", "light", "barrier", "structure_void", "cave_air"):
            tipo.append(0)
            continue
        if nombre in ("water", "seagrass", "tall_seagrass", "kelp", "kelp_plant", "bubble_column"):
            t = atlas.id("block/water_still")
            alto = 14 if props.get("level", "0") == "0" else 16
            cajas.append(((0, 0, 0, 16, alto, 16), [t] * 6, TINTES["agua"], 0))
            tipo.append(2)
            continue
        if nombre == "calvoscraft:relleno":
            tipo.append(0)
            continue
        if ":" in nombre:  # muebles de otros mods: una caja de madera
            t = atlas.id("block/spruce_planks")
            cajas.append(((2, 0, 2, 14, 14, 14), [t] * 6, None, 0))
            tipo.append(1)
            continue
        if nombre.endswith(("banner", "bed", "chest", "skull", "head", "sign")):
            # Entidades de bloque: caja aproximada.
            base = next((c for c in ("light_blue", "white", "blue", "yellow", "black", "cyan", "gray", "red", "orange", "pink") if nombre.startswith(c)), None)
            t = atlas.id(f"block/{base}_wool" if base else "block/oak_planks")
            cz = (0, 0, 0, 16, 9, 16) if "bed" in nombre else (1, 0, 1, 15, 14, 15) if "chest" in nombre else (1, 0, 13, 15, 16, 15) if "banner" in nombre else (2, 4, 7, 14, 12, 9)
            ry = {"north": 0, "east": 90, "south": 180, "west": 270}.get(props.get("facing", "north"), 0)
            c, tx = girar(cz, [t] * 6, 0, ry)
            cajas.append((c, tx, None, 0))
            tipo.append(1)
            continue
        opaco = 1
        for v in modelos_de(e):
            tex, elems = modelo(v["model"])
            for el in elems or []:
                f, t = el["from"], el["to"]
                refs = [_tex(tex, el["faces"][c]["texture"]) if c in el["faces"] else None for c in CARAS]
                con = next((r for r in refs if r), "block/stone")
                rot = el.get("rotation")
                ti = None
                for c in CARAS:
                    if c in el["faces"] and "tintindex" in el["faces"][c]:
                        ti = tinte(nombre, _tex(tex, el["faces"][c]["texture"]))
                        break
                if con.endswith("grass_block_side_overlay"):
                    continue
                if nombre == "grass_block":
                    ti = TINTES["grass"]
                cruz = 1 if rot and abs(rot.get("angle", 0)) == 45 and "cross" in str(v["model"]) + str(_json(f"models/{v['model'].split(':')[-1]}.json").get("parent", "")) else 0
                if cruz:
                    cajas.append(((0, 0, 0, 16, 16, 16), [atlas.id(con)] * 6, ti, 1))
                    break
                ids = [atlas.id(r) if r else -1 for r in refs]
                c, ids = girar((*f, *t), ids, v.get("x", 0), v.get("y", 0))
                cajas.append((c, ids, ti, 2 if nombre == "grass_block" else 0))
        tipo.append(opaco)
    ini.append(len(cajas))
    n = len(cajas)
    B = np.zeros((n, 6), np.float32)
    T = np.zeros((n, 6), np.int32)
    C = np.ones((n, 3), np.float32)
    K = np.zeros(n, np.int32)
    for i, (c, t, ti, k) in enumerate(cajas):
        B[i] = np.array(c, np.float32) / 16
        T[i] = t
        K[i] = k
        if ti:
            C[i] = np.array(ti) / 255
    return B, T, C, K, np.array(ini, np.int32), np.array(tipo, np.int32), np.stack(atlas.imgs).astype(np.float32)


@njit(fastmath=True)
def _tocar(p, lx, ly, lz, dx, dy, dz, B, T, C, K, ini, tex, sombra):
    """Primer impacto dentro de un bloque; posición local en [0,1]. Devuelve t, r, g, b, cara (t<0 = nada)."""
    mejor, r, g, b, cara = 1e9, 0.0, 0.0, 0.0, 0
    for k in range(ini[p], ini[p + 1]):
        if K[k] == 1:
            for s in range(2):
                # Planos x=z y x=1-z.
                if s == 0:
                    den, num = dx - dz, lz - lx
                else:
                    den, num = dx + dz, 1 - lx - lz
                if abs(den) < 1e-6:
                    continue
                t = num / den
                if t < 0 or t >= mejor:
                    continue
                x, y, z = lx + t * dx, ly + t * dy, lz + t * dz
                if x < 0 or x > 1 or y < 0 or y > 1 or z < 0 or z > 1:
                    continue
                q = tex[T[k, 0], min(15, int((1 - y) * 16)), min(15, int(x * 16))]
                if q[3] > 100:
                    mejor, cara = t, 1
                    r, g, b = q[0] * C[k, 0], q[1] * C[k, 1], q[2] * C[k, 2]
            continue
        t0, t1, c0 = -1e9, 1e9, 0
        fuera = False
        for e in range(3):
            o = lx if e == 0 else ly if e == 1 else lz
            d = dx if e == 0 else dy if e == 1 else dz
            lo, hi = B[k, e], B[k, e + 3]
            if abs(d) < 1e-9:
                if o < lo or o > hi:
                    fuera = True
                    break
                continue
            a, c = (lo - o) / d, (hi - o) / d
            ca = 4 if e == 0 else 0 if e == 1 else 2
            if a > c:
                a, c = c, a
                ca += 1
            if a > t0:
                t0, c0 = a, ca
            if c < t1:
                t1 = c
        if fuera or t0 > t1 or t1 < 0:
            continue
        t = max(t0, 0.0)
        if t >= mejor or T[k, c0] < 0:
            continue
        x, y, z = lx + t * dx, ly + t * dy, lz + t * dz
        if c0 < 2:
            u, v = x, z
        elif c0 < 4:
            u, v = x, 1 - y
        else:
            u, v = z, 1 - y
        q = tex[T[k, c0], min(15, max(0, int(v * 16))), min(15, max(0, int(u * 16)))]
        if q[3] < 100:
            continue
        mejor, cara = t, c0
        if K[k] == 2 and c0 != 1:
            r, g, b = q[0], q[1], q[2]
        else:
            r, g, b = q[0] * C[k, 0], q[1] * C[k, 1], q[2] * C[k, 2]
    return (mejor if mejor < 1e8 else -1.0), r, g, b, cara


@njit(fastmath=True)
def _rayo(W, ox, oy, oz, dx, dy, dz, tmax, B, T, C, K, ini, tipo, tex, sombra):
    nx, ny, nz = W.shape
    # Entra en la caja del mundo.
    t0 = 0.0
    for o, d, n in ((ox, dx, nx), (oy, dy, ny), (oz, dz, nz)):
        if abs(d) > 1e-9:
            a, c = (0 - o) / d, (n - o) / d
            t0 = max(t0, min(a, c))
    t = t0 + 1e-4
    x, y, z = ox + t * dx, oy + t * dy, oz + t * dz
    ix, iy, iz = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
    sx, sy, sz = (1 if dx > 0 else -1), (1 if dy > 0 else -1), (1 if dz > 0 else -1)
    adx, ady, adz = 1 / max(abs(dx), 1e-9), 1 / max(abs(dy), 1e-9), 1 / max(abs(dz), 1e-9)
    tx = t + ((ix + (sx > 0)) - x) / dx if abs(dx) > 1e-9 else 1e9
    ty = t + ((iy + (sy > 0)) - y) / dy if abs(dy) > 1e-9 else 1e9
    tz = t + ((iz + (sz > 0)) - z) / dz if abs(dz) > 1e-9 else 1e9
    agua = 0.0
    while t < tmax:
        if ix < 0 or iy < 0 or iz < 0 or ix >= nx or iy >= ny or iz >= nz:
            break
        p = W[ix, iy, iz]
        if tipo[p]:
            if tipo[p] == 2:
                if not sombra:
                    agua = min(agua + 0.22, 1.0) if agua > 0 else 0.45
                    if agua >= 0.95:
                        return t, 40.0, 84.0, 165.0, 1, 0.0
            else:
                h, r, g, b, c = _tocar(p, ox + t * dx - ix, oy + t * dy - iy, oz + t * dz - iz, dx, dy, dz, B, T, C, K, ini, tex, sombra)
                if h >= 0 and t + h <= min(tx, ty, tz) + 1e-3:
                    return t + h, r, g, b, c, agua
        if tx < ty and tx < tz:
            t, ix, tx = tx, ix + sx, tx + adx
        elif ty < tz:
            t, iy, ty = ty, iy + sy, ty + ady
        else:
            t, iz, tz = tz, iz + sz, tz + adz
    return -1.0, 0.0, 0.0, 0.0, 0, agua


@njit(parallel=True, fastmath=True)
def _dibujar(W, img, ox, oy, oz, F, R, U, tan, B, T, C, K, ini, tipo, tex, sol):
    h, w = img.shape[:2]
    luz = np.array([0.55, 1.0, 0.82, 0.82, 0.65, 0.65])
    for j in prange(h):
        for i in range(w):
            a = (2 * (i + 0.5) / w - 1) * tan * w / h
            b = (1 - 2 * (j + 0.5) / h) * tan
            dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
            n = math.sqrt(dx * dx + dy * dy + dz * dz)
            dx, dy, dz = dx / n, dy / n, dz / n
            t, r, g, bl, c, agua = _rayo(W, ox, oy, oz, dx, dy, dz, 520.0, B, T, C, K, ini, tipo, tex, False)
            cielo = max(0.0, min(1.0, 0.5 + dy))
            sr, sg, sb = 190 - 70 * cielo, 214 - 46 * cielo, 255.0
            if t < 0:
                r, g, bl = sr, sg, sb
            else:
                l = luz[c]
                x, y, z = ox + t * dx - dx * 2e-3, oy + t * dy - dy * 2e-3, oz + t * dz - dz * 2e-3
                s = -1.0 if c in (2, 3) and False else _rayo(W, x, y + 1e-3, z, sol[0], sol[1], sol[2], 90.0, B, T, C, K, ini, tipo, tex, True)[0]
                if s >= 0:
                    l *= 0.62
                f = min(1.0, max(0.0, (t - 160) / 400))
                r, g, bl = r * l * (1 - f) + sr * f, g * l * (1 - f) + sg * f, bl * l * (1 - f) + sb * f
            if agua > 0:
                q = min(agua, 0.8)
                r, g, bl = r * (1 - q) + 50 * q, g * (1 - q) + 105 * q, bl * (1 - q) + 205 * q
            img[j, i, 0], img[j, i, 1], img[j, i, 2] = r, g, bl


class Visor:
    def __init__(self, W, paleta, origen):
        self.W, self.o = W, origen
        self.datos = preparar(paleta)

    def foto(self, archivo, pos, yaw, pitch, fov=70, tam=(1280, 720)):
        """Posición del ojo y ángulos como en Minecraft (yaw 180 = norte)."""
        y, p = math.radians(yaw), math.radians(pitch)
        F = np.array([-math.sin(y) * math.cos(p), -math.sin(p), math.cos(y) * math.cos(p)])
        R = np.array([-math.cos(y), 0.0, -math.sin(y)])
        U = np.cross(R, F)
        sol = np.array([0.45, 0.8, -0.32])
        sol /= np.linalg.norm(sol)
        img = np.zeros((tam[1], tam[0], 3), np.float32)
        _dibujar(self.W, img, *(np.array(pos, float) - self.o), F, R, U, math.tan(math.radians(fov) / 2), *self.datos, sol)
        Image.fromarray(img.clip(0, 255).astype(np.uint8)).save(archivo)
