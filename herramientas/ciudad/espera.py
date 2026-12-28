#!/usr/bin/env python3
"""Sala de espera de quien aún no ha entrado: una azotea ajardinada al atardecer frente a la ciudad iluminada.

Se dibuja mirando al norte; el servidor la coloca girada para que el sol se ponga detrás del logo.
Escribe la estructura calvoscraft:espera. El jugador está en (0, SUELO + 1, 0).
"""
import gzip
import hashlib
import json
import random
import struct
from pathlib import Path

import numpy as np

import moderno as md
import piezas as pz
from lienzo import R, Y0, Lienzo

SALIDA = Path(__file__).resolve().parents[2] / "mod/src/main/resources/resourcepacks/servidor/data/calvoscraft/structure/espera.nbt"
META = Path(__file__).resolve().parents[2] / "mod/src/main/resources/calvoscraft/espera.json"
SUELO = 116
VERSION = 5023  # número interno de Minecraft 26.3
rng = random.Random(33)
L = Lienzo()


def torre(cx, cz, w, d, alto, muro, franja, encendidas=0.5, paso=3):
    """Torre lejana, solo la cáscara: pilares, forjados y ventanas, unas con luz y otras no."""
    x0, z0, base = cx - w // 2, cz - d // 2, Y0 + 2
    for i in range(w):
        for k in range(d):
            borde = i in (0, w - 1) or k in (0, d - 1)
            if not borde:
                L.pon(x0 + i, alto, z0 + k, "smooth_stone")
                if rng.random() < 0.3:
                    L.pon(x0 + i, alto + 1, z0 + k, pz.mezcla(rng, md.PLANTAS_BALCON))
                continue
            u = i if k in (0, d - 1) else k
            n = w if k in (0, d - 1) else d
            for y in range(base, alto + 1):
                p, h = divmod(y - base, 4)
                pilar = u in (0, n - 1) or u % paso == 0
                if y >= alto - 1:
                    b = franja
                elif h == 0:
                    b = franja
                elif pilar:
                    b = muro
                else:
                    r = random.Random((u // paso) * 7919 + p * 104729 + cx * 31 + cz * 17 + (k == 0) * 5 + (i == 0) * 3).random()
                    b = "ochre_froglight[axis=y]" if r < encendidas * 0.8 else "pearlescent_froglight[axis=y]" if r < encendidas else "blue_concrete" if r < 0.72 else "cyan_terracotta" if r < 0.8 else "black_concrete"
                L.pon(x0 + i, y, z0 + k, b)


def antena(x, z, y, h):
    for j in range(1, h):
        L.pon(x, y + j, z, "iron_bars" if j < h // 2 else "iron_chain[axis=y]")
    L.pon(x, y + h, z, "redstone_lamp[lit=true]")


# --- Ciudad de fondo ---------------------------------------------------------------------------------------
S = SUELO
for cx, cz, w, d, alto, muro, franja, luz in (
    (-66, -52, 20, 16, S + 22, "light_gray_concrete", "white_concrete", 0.5), (-88, -30, 16, 18, S + 38, "gray_concrete", "polished_deepslate", 0.45),
    (-62, -22, 14, 14, S - 6, "smooth_quartz", "smooth_quartz", 0.6), (-98, -74, 18, 18, S + 50, "white_concrete", "light_gray_concrete", 0.5),
    (68, -50, 18, 18, S + 30, "white_concrete", "smooth_quartz", 0.55), (90, -28, 18, 16, S + 14, "gray_concrete", "gray_concrete", 0.5),
    (60, -20, 13, 15, S - 10, "light_gray_concrete", "white_concrete", 0.6), (100, -72, 16, 18, S + 44, "light_gray_concrete", "polished_deepslate", 0.45),
    (-30, -88, 18, 14, S + 10, "gray_concrete", "polished_deepslate", 0.5), (26, -92, 20, 14, S + 14, "white_concrete", "light_gray_concrete", 0.5),
    (-78, 14, 16, 16, S + 12, "white_concrete", "smooth_quartz", 0.55), (76, 16, 16, 16, S + 24, "light_gray_concrete", "white_concrete", 0.5),
    (-36, -24, 13, 12, S - 22, "white_concrete", "smooth_quartz", 0.6), (34, -26, 12, 13, S - 18, "light_gray_concrete", "white_concrete", 0.6),
):
    torre(cx, cz, w, d, alto, muro, franja, luz)
antena(-98, -74, S + 50, 14)
antena(68, -50, S + 30, 12)
antena(90, -28, S + 14, 8)

# --- Edificio largo con el logo encima ---------------------------------------------------------------------
lineas = (Path(__file__).parent / "titulo.txt").read_text().split("\n")
corte = lineas.index("---")
clave = {l[0]: l.split(":")[1] for l in lineas[:corte] if l}
filas = [f for f in lineas[corte + 1:] if f]
ancho, LZ, LY = len(filas[0]), -62, S + 6
torre(0, LZ - 6, ancho + 9, 14, S, "white_concrete", "smooth_quartz", 0.5)
for f, fila in enumerate(filas):
    for c, ch in enumerate(fila):
        if ch != ".":
            for k in range(2):
                L.pon(c - ancho // 2, LY + len(filas) - 1 - f, LZ - k, clave[ch])
for x in range(-ancho // 2 + 3, ancho // 2, 7):  # andamio del rótulo y focos
    for y in range(S + 1, LY + 1):
        L.si_libre(x, y, LZ - 1, "iron_bars")
    L.si_libre(x, S + 1, LZ, "sea_lantern")
    for y in (LY + 3, LY + 13, LY + 22):
        L.si_libre(x, y, LZ + 3, "light[level=15]")

# --- Azotea ------------------------------------------------------------------------------------------------
AX, AZ0, AZ1 = 13, -11, 11
torre(0, 0, AX * 2 + 3, AZ1 - AZ0 + 3, S - 1, "white_concrete", "smooth_quartz", 0.5)
for x in range(-AX - 1, AX + 2):
    for z in range(AZ0 - 1, AZ1 + 2):
        borde = max(abs(x) - AX, AZ0 - z, z - AZ1)
        if borde == 1:
            L.pon(x, S, z, "smooth_quartz")
            L.pon(x, S + 1, z, "light_blue_stained_glass_pane")
            for y in (S + 2, S + 3):
                L.pon(x, y, z, "barrier")
        else:
            camino = abs(x) <= 2 or abs(z) <= 1
            L.pon(x, S, z, "smooth_quartz" if borde == 0 else "polished_diorite" if camino else f"stripped_oak_wood[axis={'x' if (x // 4 + z // 4) % 2 else 'z'}]")
            L.pon(x, S + 1, z, "air")
for x, z in ((-3, -6), (3, -6), (-3, 3), (3, 3), (0, -9)):
    L.pon(x, S, z, "sea_lantern")


def jardinera(x0, z0, x1, z1, tipo=None, h=0, r=0):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                L.pon(x, S + 1, z, "smooth_quartz")
                L.pon(x, S + 2, z, "smooth_quartz_slab[type=bottom]")
            else:
                L.pon(x, S + 1, z, "grass_block")
                L.pon(x, S + 2, z, pz.mezcla(rng, md.JARDIN))
    if tipo:
        pz.arbol(L, (x0 + x1) // 2, S + 2, (z0 + z1) // 2, tipo, h, r, rng, 3)


jardinera(-13, -11, -7, -5, "cerezo", 6, 3.4)
jardinera(7, -11, 13, -5, "cerezo", 6, 3.4)
jardinera(-13, 5, -8, 11, "roble", 7, 3.4)
jardinera(8, 5, 13, 11, "roble", 7, 3.4)
for x in range(-5, 6):  # setos bajos delante, sin tapar la vista
    if abs(x) > 1:
        L.pon(x, S + 1, -11, pz.mezcla(rng, md.PLANTAS_BALCON))
for sg in (-1, 1):  # sofás, mesa baja y faroles
    f = "east" if sg > 0 else "west"
    for z in (-2, -1, 0, 1, 2):
        L.pon(sg * 9, S + 1, z, f"smooth_quartz_stairs[facing={f},half=bottom,shape=straight]")
    for z in (-1, 0, 1):
        L.pon(sg * 6, S + 1, z, "oak_slab[type=bottom]")
    for z in (-4, 4):
        L.pon(sg * 9, S + 1, z, "potted_azalea_bush" if z < 0 else "potted_flowering_azalea_bush")
    for z in (-4, 4):  # postes de la guirnalda
        for y in range(1, 5):
            L.si_libre(sg * 11, S + y, z, "dark_oak_fence")
        L.pon(sg * 11, S + 5, z, "lantern[hanging=false]")
L.conectar()


# --- Salida ------------------------------------------------------------------------------------------------
def nbt():
    """Estructura vanilla: tamaño, paleta y bloques (sin el aire)."""
    pos = np.argwhere(L.W > 0)
    ini = pos.min(0)
    tam = pos.max(0) - ini + 1
    usados = sorted(set(L.W[tuple(pos.T)].tolist()))
    nuevo = {v: i for i, v in enumerate(usados)}
    s = lambda t: struct.pack(">H", len(t.encode())) + t.encode()
    entero = lambda k, v: b"\x03" + s(k) + struct.pack(">i", v)
    lista = lambda k, tipo, n: b"\x09" + s(k) + bytes([tipo]) + struct.pack(">i", n)
    o = bytearray(b"\x0a" + s(""))
    o += entero("DataVersion", VERSION)
    o += lista("size", 3, 3) + struct.pack(">3i", *tam) + lista("entities", 0, 0)
    o += lista("palette", 10, len(usados))
    for v in usados:
        nombre, _, props = L.paleta[v].partition("[")
        o += b"\x08" + s("id") + s("minecraft:" + nombre)
        if props:
            o += b"\x0a" + s("properties")
            for p in props[:-1].split(","):
                k, val = p.split("=")
                o += b"\x08" + s(k) + s(val)
            o += b"\x00"
        o += b"\x00"
    o += lista("blocks", 10, len(pos))
    for p in pos:
        o += entero("state", nuevo[int(L.W[tuple(p)])]) + lista("pos", 3, 3) + struct.pack(">3i", *(p - ini)) + b"\x00"
    o += b"\x00"
    SALIDA.parent.mkdir(parents=True, exist_ok=True)
    SALIDA.write_bytes(gzip.compress(bytes(o), 9, mtime=0))
    origen = [int(-(ini[0] - R)), int(SUELO - (ini[1] + Y0)), int(-(ini[2] - R))]
    META.write_text(json.dumps({"origen": origen, "version": hashlib.sha256(bytes(o)).hexdigest()[:12]}) + "\n")
    print("espera:", len(pos), "bloques |", tam.tolist(), "| origen", origen, "|", SALIDA.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    nbt()
