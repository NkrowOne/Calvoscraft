"""Piezas de la ciudad moderna: edificios de colores, mobiliario, letras gigantes y globo terráqueo."""
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageOps

from piezas import mezcla

AQUI = Path(__file__).parent
# Un puñado de materiales que casan entre sí: ladrillo, piedra clara, hormigón, madera y cristal.
ESTILOS = {
    #           muro (mezcla)                                     pilares/zócalo           forjado                 cornisa (escaleras)      cristal                       remate del tejado
    "ladrillo": ([("bricks", 1)], "stone_bricks", "smooth_stone", "stone_brick", "light_gray_stained_glass", "plano"),
    "crema": ([("smooth_sandstone", 1)], "cut_sandstone", "smooth_quartz", "smooth_quartz", "light_gray_stained_glass", "mansarda"),
    "blanco": ([("white_concrete", 1)], "smooth_quartz", "smooth_stone", "smooth_quartz", "light_blue_stained_glass", "plano"),
    "madera": ([("stripped_spruce_wood[axis=y]", 1)], "white_concrete", "white_concrete", "spruce", "gray_stained_glass", "plano"),
    "piedra": ([("stone_bricks", 8), ("cracked_stone_bricks", 1)], "polished_andesite", "polished_andesite", "polished_andesite", "light_gray_stained_glass", "mansarda"),
    "oficina": ([("light_gray_concrete", 1)], "gray_concrete", "gray_concrete", "polished_deepslate", "light_blue_stained_glass", "plano"),
    "pizarra": ([("deepslate_tiles", 1)], "polished_deepslate", "spruce_planks", "spruce", "gray_stained_glass", "plano"),
}
LADOS = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}
OPUESTO = {"east": "west", "west": "east", "north": "south", "south": "north"}


def vanos(largo, unidad):
    """Qué posiciones de un muro llevan ventana, repartidas con simetría."""
    m = (largo - 1) // unidad
    ini = (largo - (m * unidad - 1)) // 2
    return [ini <= u < ini + m * unidad - 1 and (u - ini) % unidad < unidad - 1 for u in range(largo)]


def edificio(L, x0, z0, w, d, y, pisos, estilo, rng, unidad=3, balcones=False, toldo="blue", retranqueos=(), bajo=5, azotea="terraza"):
    """Edificio rectangular. Las ventanas van hundidas un bloque; `retranqueos` = pisos en los que la planta mengua uno por lado."""
    mezcla_muro, pilar, forjado, cornisa, cristal, tejado_t = ESTILOS[estilo]
    muro = lambda: mezcla(rng, mezcla_muro)
    alt = lambda p: y + (0 if p == 0 else bajo + (p - 1) * 4)
    cx, cz = x0 + w // 2, z0 + d // 2
    mengua = lambda p: sum(1 for r in retranqueos if p >= r) * 2
    for p in range(pisos):
        m = mengua(p)
        ax, az, bx, bz = x0 + m, z0 + m, x0 + w - 1 - m, z0 + d - 1 - m
        lw, ld = bx - ax + 1, bz - az + 1
        a0, a1 = alt(p), alt(p + 1)
        vx, vz = vanos(lw, unidad), vanos(ld, unidad)
        corrido = estilo == "oficina" and p
        for x in range(ax, bx + 1):
            for z in range(az, bz + 1):
                i, k = x - ax, z - az
                capa = min(i, k, lw - 1 - i, ld - 1 - k)
                lado = None
                if capa <= 1:
                    dists = {(-1, 0): i, (1, 0): lw - 1 - i, (0, -1): k, (0, 1): ld - 1 - k}
                    lado = min(dists, key=dists.get)
                esquina = capa <= 1 and sum(v <= 1 for v in (i, k, lw - 1 - i, ld - 1 - k)) >= 2
                # Suelo del piso.
                if capa == 0:
                    L.pon(x, a0, z, forjado if p else pilar)
                else:
                    L.pon(x, a0, z, ("ochre_froglight[axis=y]" if i % 4 == 2 and k % 4 == 2 and capa > 1 else "spruce_planks" if estilo in ("madera", "pizarra", "crema") else "smooth_stone") if p else
                          ("polished_andesite" if (i + k) % 2 else "smooth_stone"))
                if p == 0:
                    for j in range(1, 4):
                        L.pon(x, a0 - j, z, "stone")
                u = k if lado and lado[0] else i
                hueco = lado is not None and not esquina and (vz[u] if lado[0] else vx[u])
                for yy in range(a0 + 1, a1):
                    h = yy - a0
                    b = "air"
                    if capa == 0:
                        if p == 0:
                            b = "air" if hueco and h < bajo - 1 else pilar if h < bajo - 1 else "dark_oak_planks" if hueco else pilar
                        elif not hueco:
                            b = muro()
                        elif balcones and (u // unidad + p) % 2 == 0:
                            b = "iron_bars" if h == 1 else "air"
                        elif corrido:
                            b = cristal
                        else:
                            b = f"{cornisa}_slab[type=bottom]" if h == 1 else "air"
                    elif capa == 1 and lado is not None:
                        b = (cristal if h < bajo - 1 else "dark_oak_planks") if p == 0 and hueco else pilar if p == 0 else cristal if hueco and not corrido else "air" if corrido else muro()
                    L.pon(x, yy, z, b)
                # Jardineras en algunas ventanas.
                if capa == 0 and p and hueco and not corrido and not (balcones and (u // unidad + p) % 2 == 0) and rng.random() < 0.16:
                    L.pon(x, a0 + 1, z, rng.choice(["flowering_azalea_leaves[persistent=true]", "azalea_leaves[persistent=true]", "oak_leaves[persistent=true]"]))
        sig = mengua(p + 1) if p + 1 < pisos else None
        if sig is not None and sig > m:
            _terraza(L, ax, az, bx, bz, a1, sig - m, pilar, cornisa, rng)
        # Imposta entre el bajo y los pisos, y toldos sobre los escaparates.
        if p == 0:
            for (dx, dz), nom in LADOS.items():
                largo = ld if dx else lw
                v = vz if dx else vx
                for u in range(largo):
                    x, z = (bx + 1 if dx > 0 else ax - 1 if dx < 0 else ax + u), (bz + 1 if dz > 0 else az - 1 if dz < 0 else az + u)
                    if v[u]:
                        c = toldo if (u // 1) % 2 else "white"
                        L.si_libre(x, a0 + bajo - 2, z, f"{c}_wool_stairs[facing={OPUESTO[nom]},half=bottom,shape=straight]")
    top = alt(pisos)
    m = mengua(pisos - 1)
    ax, az, bx, bz = x0 + m, z0 + m, x0 + w - 1 - m, z0 + d - 1 - m
    for x in range(ax - 1, bx + 2):
        for z in range(az - 1, bz + 2):
            fuera = [(-1, 0)] * (x < ax) + [(1, 0)] * (x > bx) + [(0, -1)] * (z < az) + [(0, 1)] * (z > bz)
            if fuera:
                L.pon(x, top, z, f"{cornisa}_stairs[facing={OPUESTO[LADOS[fuera[0]]]},half=top,shape=straight]")
            else:
                L.pon(x, top, z, forjado if x in (ax, bx) or z in (az, bz) else "smooth_stone")
    if tejado_t == "mansarda":
        for n in range(4):
            for x in range(ax + n, bx - n + 1):
                for z in range(az + n, bz - n + 1):
                    cant = [("east", x == ax + n), ("west", x == bx - n), ("south", z == az + n), ("north", z == bz - n)]
                    f = next((c for c, v in cant if v), None)
                    if n < 3 and f:
                        L.pon(x, top + 1 + n, z, f"deepslate_tile_stairs[facing={f},half=bottom,shape=straight]")
                        if n:
                            L.pon(x, top + n, z, "deepslate_tiles")
                    elif n == 3:
                        L.pon(x, top + 3, z, "deepslate_tiles" if not f else "deepslate_tiles")
        for sx, sz in ((ax + 3, az + 2), (bx - 3, bz - 2)):
            for j in range(1, 7):
                L.pon(sx, top + j, sz, "bricks" if j < 6 else "brick_wall")
        # Buhardillas.
        for x in range(ax + 3, bx - 2, 4):
            for z, f in ((az, "north"), (bz, "south")):
                s_ = 1 if f == "north" else -1
                L.pon(x, top + 1, z, pilar)
                L.pon(x, top + 2, z + s_, cristal)
                L.pon(x, top + 2, z, f"{cristal}_pane")
                L.pon(x, top + 3, z + s_, "deepslate_tiles")
                L.pon(x, top + 3, z, "deepslate_tile_slab[type=bottom]")
    else:
        for x in range(ax, bx + 1):
            for z in range(az, bz + 1):
                if x in (ax, bx) or z in (az, bz):
                    L.pon(x, top + 1, z, muro())
                    L.pon(x, top + 2, z, f"{cornisa}_slab[type=bottom]")
        _azotea(L, ax, az, bx, bz, top, azotea, toldo, rng)
    # Escalera de mano interior hasta arriba.
    fin = top + (3 if tejado_t == "mansarda" else 0)
    for yy in range(y + 1, fin + 1):
        L.pon(cx, yy, cz, "smooth_stone")
        L.pon(cx, yy, cz + 1, "ladder[facing=south]")
    L.pon(cx, fin + 1, cz + 1, "air")
    # Entradas centradas en los cuatro lados.
    for (dx, dz), nom in LADOS.items():
        for t in (0, 1):
            for prof in (0, 1):
                x = (x0 + w - 1 - prof if dx > 0 else x0 + prof) if dx else cx + t
                z = (z0 + d - 1 - prof if dz > 0 else z0 + prof) if dz else cz + t
                for yy in range(y + 1, y + 4):
                    L.pon(x, yy, z, "air")
    _tienda(L, x0, z0, w, d, y, rng, cx, cz)
    return top


def _terraza(L, ax, az, bx, bz, y, ancho, pilar, cornisa, rng):
    for x in range(ax, bx + 1):
        for z in range(az, bz + 1):
            i = min(x - ax, bx - x, z - az, bz - z)
            if i < ancho:
                L.pon(x, y, z, pilar if i == 0 else "grass_block")
                L.pon(x, y + 1, z, f"{cornisa}_slab[type=bottom]" if i == 0 else rng.choice(["azalea_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]", "short_grass", "fern"]))


def _tienda(L, x0, z0, w, d, y, rng, cx, cz):
    """Mobiliario del bajo: mostrador, mesas, estanterías."""
    for x in range(x0 + 3, x0 + w - 3):
        for z in range(z0 + 3, z0 + d - 3):
            if abs(x - cx) < 2 or abs(z - cz) < 2:
                continue
            q = rng.random()
            if z == z0 + 3 and q < 0.85:
                L.si_libre(x, y + 1, z, "spruce_planks")
                if q < 0.4:
                    L.si_libre(x, y + 2, z, rng.choice(["potted_azalea_bush", "candle[candles=3,lit=true]", "flower_pot", "lantern[hanging=false]"]))
            elif q < 0.12:
                L.si_libre(x, y + 1, z, "dark_oak_fence")
                L.si_libre(x, y + 2, z, "spruce_pressure_plate")
            elif q < 0.2:
                L.si_libre(x, y + 1, z, "bookshelf")
                L.si_libre(x, y + 2, z, "bookshelf")


def _azotea(L, ax, az, bx, bz, top, tipo, color, rng):
    cx, cz = (ax + bx + 1) // 2, (az + bz + 1) // 2
    if tipo == "terraza":
        for x in range(ax + 1, bx):
            for z in range(az + 1, bz):
                L.pon(x, top, z, "spruce_planks" if z > cz else "grass_block" if x < cx - 2 or x > cx + 2 else "smooth_stone")
                if z <= cz - 1 and abs(x - cx) > 2 and rng.random() < 0.7:
                    L.pon(x, top + 1, z, rng.choice(["short_grass", "azalea_leaves[persistent=true]", "oxeye_daisy", "azure_bluet", "fern", "flowering_azalea_leaves[persistent=true]"]))
        for x in (cx - 3, cx + 3):
            sombrilla(L, x, top + 1, bz - 3, color)
    elif tipo == "piscina":
        for x in range(ax + 1, bx):
            for z in range(az + 1, bz):
                dentro = ax + 2 < x < bx - 2 and cz + 1 < z < bz - 1
                L.pon(x, top, z, "water" if dentro else "spruce_planks")
                if dentro:
                    L.pon(x, top - 1, z, "light_blue_concrete" if (x + z) % 4 else "sea_lantern")
        for x in (cx - 3, cx + 3):
            sombrilla(L, x, top + 1, az + 3, color)
    else:
        for x in range(ax + 1, bx):
            for z in range(az + 1, bz):
                L.pon(x, top, z, mezcla(rng, [("gravel", 3), ("smooth_stone", 1), ("andesite", 2)]))
        if tipo == "solar":
            for x in range(ax + 2, bx - 1):
                for z in range(az + 2, bz - 1):
                    if (z - az) % 3 and (x - ax) % 5 and abs(x - cx) + abs(z - cz) > 3:
                        L.pon(x, top + 1, z, "daylight_detector[inverted=true]")
        elif tipo == "maquinas":
            for x, z in ((ax + 3, az + 3), (bx - 4, az + 3)):
                for i in range(3):
                    for k in range(2):
                        L.pon(x + i, top + 1, z + k, "light_gray_concrete")
                        L.pon(x + i, top + 2, z + k, "iron_trapdoor[facing=north,half=bottom,open=false]")
            # Depósito de agua de madera.
            for i in range(-2, 3):
                for k in range(-2, 3):
                    q = math.hypot(i, k)
                    x, z = bx - 4 + i, bz - 4 + k
                    if abs(i) == abs(k) == 1:
                        for j in range(1, 4):
                            L.pon(x, top + j, z, "spruce_fence")
                    if q < 2.4:
                        for j in range(4, 8):
                            L.pon(x, top + j, z, "spruce_planks" if j != 6 else "stripped_spruce_wood[axis=y]")
                        L.pon(x, top + 8, z, "dark_oak_slab[type=bottom]" if q > 1.2 else "dark_oak_planks")


PLANTAS_BALCON = [("azalea_leaves[persistent=true]", 5), ("flowering_azalea_leaves[persistent=true]", 3), ("oak_leaves[persistent=true]", 4), ("jungle_leaves[persistent=true]", 2)]
JARDIN = [("short_grass", 5), ("fern", 3), ("azalea_leaves[persistent=true]", 3), ("flowering_azalea_leaves[persistent=true]", 2), ("oxeye_daisy", 1), ("cornflower", 1), ("air", 4)]


def _vecinas(m):
    """Celdas de la máscara que tocan el exterior, también en diagonal, para que los muros cierren."""
    g = np.pad(m, 1)
    dentro = np.ones_like(g)
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            dentro &= np.roll(np.roll(g, i, 0), k, 1)
    return m & ~dentro[1:-1, 1:-1]


def _arbolito(L, x, y, z, rng):
    h = rng.choice((2, 3))
    for j in range(h):
        L.pon(x, y + j, z, "oak_log[axis=y]")
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            for j in (h - 1, h, h + 1):
                if abs(i) + abs(k) + (j == h + 1) < 3 and rng.random() < 0.9:
                    L.si_libre(x + i, y + j, z + k, mezcla(rng, PLANTAS_BALCON))


def diseno(L, x0, z0, w, d, y, pisos, forma, rng, acento="light_blue", madera="stripped_oak_wood[axis=y]", verde=0.5, azotea="jardin", cara=1, bajo=5, muro="white_concrete"):
    """Edificio de diseño: forjados blancos que vuelan, cristal retranqueado, lamas de madera y plantas en los balcones.

    forma: curva, ola (cada planta ondula), escalones (terrazas hacia `cara` en x) o cubos (volúmenes desplazados).
    """
    forjado = "white_concrete" if muro != "white_concrete" else "smooth_quartz"
    cristal = "light_blue_stained_glass"
    U, V = np.meshgrid(np.arange(w) + 0.5 - w / 2, np.arange(d) + 0.5 - d / 2, indexing="ij")

    def planta(p):
        hx, hz, rr, dx, dz = w / 2, d / 2, 4.0, 0.0, 0.0
        if forma == "cubos":
            rr = 0.5
            if p:
                t = (p - 1) // 2
                hx, hz = hx - 1, hz - 1.5
                dx, dz = (1 if t % 2 else -1), (1.5 if t % 2 else -1.5)
        elif forma == "escalones":
            rr = 2.5
            m = min(max(0, p - 1) * 1.5, w - 8)
            hx, dx = hx - m / 2, cara * m / 2
        elif forma == "ola" and p:
            hx, hz = hx - 0.9, hz - 0.9
        q = np.hypot(np.maximum(np.abs(U - dx) - hx + rr, 0), np.maximum(np.abs(V - dz) - hz + rr, 0)) - rr
        if forma == "ola" and p:
            q = q - 0.95 * np.sin(3 * np.arctan2(V, U) + p * 0.75)
        return q < 0

    masas = [planta(p) for p in range(pisos)]
    alt = lambda p: y + (0 if p == 0 else bajo + (p - 1) * 4)
    cx, cz = x0 + w // 2, z0 + d // 2
    for p, M in enumerate(masas):
        a0, a1 = alt(p), alt(p + 1)
        borde = _vecinas(M)
        pared = _vecinas(M & ~borde)
        encima = masas[p + 1] if p + 1 < pisos else np.zeros_like(M)
        for i in range(w):
            for k in range(d):
                if not M[i, k]:
                    continue
                x, z = x0 + i, z0 + k
                if p == 0:
                    for j in range(1, 4):
                        L.pon(x, a0 - j, z, "stone")
                # Suelo.
                if borde[i, k] or pared[i, k]:
                    L.pon(x, a0, z, forjado if p else "polished_andesite")
                else:
                    L.pon(x, a0, z, "ochre_froglight[axis=y]" if p and i % 4 == 2 and k % 4 == 2 else "spruce_planks" if p else "smooth_stone")
                # Posición a lo largo de la fachada para repartir paños iguales.
                largo = k if min(i, w - 1 - i) < min(k, d - 1 - k) else i
                lado = (min(i, w - 1 - i) < min(k, d - 1 - k), i < w / 2, k < d / 2)
                pano = random.Random(f"{x0},{z0},{p},{lado},{largo // 4}")
                panel, planta_b = pano.random(), pano.random() < verde
                for yy in range(a0 + 1, a1):
                    h, b = yy - a0, "air"
                    if pared[i, k]:
                        if largo % 4 == 0:
                            b = muro
                        elif p == 0:
                            b = cristal if h < bajo - 1 else muro
                        elif panel < 0.24:
                            b = madera
                        elif panel < 0.36:
                            b = f"{acento}_concrete"
                        else:
                            b = cristal
                    elif borde[i, k]:
                        if p == 0:
                            b = madera if h == bajo - 1 else muro if (largo % 4 == 0 and i in (0, w - 1) or largo % 4 == 0 and k in (0, d - 1)) and h < bajo - 1 else "air"
                        elif h == 1:
                            b = mezcla(rng, PLANTAS_BALCON) if planta_b and rng.random() < 0.85 else "light_gray_stained_glass_pane"
                        elif h == 2 and planta_b and rng.random() < 0.18 * verde:
                            b = mezcla(rng, PLANTAS_BALCON)
                    L.pon(x, yy, z, b)
                # Terraza en lo que la planta de arriba no cubre.
                if not encima[i, k]:
                    if borde[i, k]:
                        L.pon(x, a1, z, forjado)
                        L.pon(x, a1 + 1, z, mezcla(rng, PLANTAS_BALCON) if planta_b else "light_gray_stained_glass_pane")
                    else:
                        cesped = azotea != "piscina" or p + 1 < pisos
                        L.pon(x, a1, z, "grass_block" if cesped else "spruce_planks")
                        if cesped:
                            L.pon(x, a1 + 1, z, mezcla(rng, JARDIN))
        # Plantas que cuelgan del forjado de arriba.
        if p + 1 < pisos and p:
            for i in range(w):
                for k in range(d):
                    if borde[i, k] and encima[i, k] and rng.random() < 0.16 * verde:
                        L.pon(x0 + i, a1 - 1, z0 + k, mezcla(rng, PLANTAS_BALCON))
                    elif borde[i, k] and encima[i, k] and rng.random() < 0.1:
                        L.pon(x0 + i, a1 - 1, z0 + k, "cave_vines_plant[berries=true]")
                        L.pon(x0 + i, a1 - 2, z0 + k, "cave_vines[age=25,berries=true]")
    top, M = alt(pisos), masas[-1]
    util = M & ~_vecinas(M)
    util &= ~_vecinas(util)
    celdas = [(int(i), int(k)) for i, k in zip(*np.nonzero(util))]
    mi, mk = np.mean([c[0] for c in celdas]), np.mean([c[1] for c in celdas])
    if azotea == "piscina":
        for i, k in celdas:
            if k > mk and _vecinas(util)[i, k] == 0:
                L.pon(x0 + i, top, z0 + k, "water")
                L.pon(x0 + i, top - 1, z0 + k, "sea_lantern" if (i + k) % 4 == 0 else "light_blue_concrete")
        for i, k in celdas:
            if k == int(mk) - 2 and i % 5 == 1:
                sombrilla(L, x0 + i, top + 1, z0 + k, acento)
    else:
        lejos = [c for c in celdas if abs(x0 + c[0] - cx) > 2 or abs(z0 + c[1] - cz) > 2]
        for i, k in rng.sample(lejos, min(len(lejos), 3)):
            _arbolito(L, x0 + i, top + 1, z0 + k, rng)
    # Hueco de escalera: solo hasta donde el núcleo sigue dentro del edificio.
    for p, M in enumerate(masas):
        if not (M[cx - x0, cz - z0] and M[cx - x0, cz + 1 - z0]):
            break
        for yy in range(alt(p) + 1, alt(p + 1) + 1):
            L.pon(cx, yy, cz, muro)
            L.pon(cx, yy, cz + 1, "ladder[facing=south]")
            L.pon(cx, yy + 1, cz + 1, "air")
    for (dx, dz) in LADOS:
        for t in (0, 1):
            for prof in (0, 1):
                x = (x0 + w - 1 - prof if dx > 0 else x0 + prof) if dx else cx + t
                z = (z0 + d - 1 - prof if dz > 0 else z0 + prof) if dz else cz + t
                for yy in range(y + 1, y + 4):
                    L.pon(x, yy, z, "air")
    _tienda(L, x0, z0, w, d, y, rng, cx, cz)
    return top


def rascacielos(L, x0, z0, y, rng):
    """Torre escalonada de 18 x 18: pilares verticales de piedra clara, cristal y aguja."""
    tramos = [(0, 9), (2, 7), (4, 5)]  # (retranqueo, pisos)
    a = y
    for n, (m, pisos) in enumerate(tramos):
        lado = 18 - 2 * m
        h = pisos * 4 + (1 if n == 0 else 0)
        for i in range(lado):
            for k in range(lado):
                x, z = x0 + m + i, z0 + m + k
                capa = min(i, k, lado - 1 - i, lado - 1 - k)
                u = k if i in (0, lado - 1) else i
                pil = u % 3 == 0 or u in (0, lado - 1) or (lado - 1 - u) % 3 == 0 and False
                ang = capa == 0 and i in (0, lado - 1) and k in (0, lado - 1)
                for j in range(h + 1):
                    yy = a + j
                    piso = (j - (1 if n == 0 else 0)) % 4 == 0
                    if ang:
                        continue
                    if capa == 0:
                        b = "smooth_quartz" if pil or j >= h - 1 else "gray_concrete" if piso else "light_blue_stained_glass"
                    elif piso or j == 0:
                        b = "ochre_froglight[axis=y]" if i % 5 == 2 and k % 5 == 2 else "smooth_stone"
                    else:
                        b = "air"
                    L.pon(x, yy, z, b)
                if n == 0:
                    for j in range(1, 4):
                        L.pon(x, y - j, z, "stone")
        for i in range(lado):
            for k in range(lado):
                capa = min(i, k, lado - 1 - i, lado - 1 - k)
                x, z = x0 + m + i, z0 + m + k
                L.pon(x, a + h, z, "smooth_quartz" if capa == 0 else "smooth_stone")
                if capa == 0:
                    L.pon(x, a + h + 1, z, mezcla(rng, PLANTAS_BALCON))
        a += h
    c = 9
    for n, (r, h) in enumerate(((3, 3), (2, 3), (1, 4))):
        for i in range(-r, r):
            for k in range(-r, r):
                for j in range(h):
                    borde = i in (-r, r - 1) or k in (-r, r - 1)
                    L.pon(x0 + c + i, a + j + 1, z0 + c + k, "smooth_quartz" if borde else "sea_lantern")
        a += h
    for j in range(1, 9):
        L.pon(x0 + c, a + j, z0 + c, "iron_bars" if j < 4 else "end_rod[facing=up]" if j == 8 else "iron_chain[axis=y]")
    # Vestíbulo: dos puertas por lado, marquesina y ascensor de mano.
    for t in (8, 9):
        for u, v in ((t, 0), (t, 17), (0, t), (17, t)):
            for j in range(1, 4):
                L.pon(x0 + u, y + j, z0 + v, "air")
    for i in range(5, 13):
        for x, z in ((x0 + i, z0 - 1), (x0 + i, z0 + 18), (x0 - 1, z0 + i), (x0 + 18, z0 + i)):
            L.pon(x, y + 5, z, "smooth_quartz_slab[type=top]")
    for yy in range(y + 1, a - 8):
        L.pon(x0 + 9, yy, z0 + 8, "smooth_quartz")
        L.pon(x0 + 9, yy, z0 + 9, "ladder[facing=south]")
    return a


# --- Calle ---------------------------------------------------------------------------------------------------
def farola(L, x, y, z, brazo=None):
    """Farola de hierro negro, con brazo o de bola."""
    L.pon(x, y, z, "polished_blackstone_wall")
    for j in range(1, 4):
        L.pon(x, y + j, z, "dark_oak_fence")
    dx, dz = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}.get(brazo, (0, 0))
    if brazo:
        L.pon(x, y + 4, z, "dark_oak_fence")
        L.pon(x + dx, y + 4, z + dz, "dark_oak_fence")
        L.pon(x + dx, y + 3, z + dz, "lantern[hanging=true]")
    else:
        L.pon(x, y + 4, z, "lantern[hanging=false]")


def sombrilla(L, x, y, z, color, mesa=True):
    for j in range(3):
        L.si_libre(x, y + j, z, "dark_oak_fence")
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            c = color if (i + k) % 2 == 0 else "white"
            L.si_libre(x + i, y + 3, z + k, f"{c}_wool_slab[type=bottom]" if i or k else f"{color}_wool")
    if mesa:
        L.si_libre(x + 1, y, z, "spruce_stairs[facing=east,half=bottom,shape=straight]")
        L.si_libre(x - 1, y, z, "spruce_stairs[facing=west,half=bottom,shape=straight]")


def coche(L, x, y, z, color, eje="z"):
    """Coche de 4 x 2 aparcado."""
    c = f"{color}_concrete"
    for t in range(4):
        for a in range(2):
            px, pz = (x + a, z + t) if eje == "z" else (x + t, z + a)
            f = {("z", 0): "south", ("z", 3): "north", ("x", 0): "east", ("x", 3): "west"}.get((eje, t))
            L.pon(px, y, pz, f"{c}_stairs[facing={f},half=bottom,shape=straight]" if f else c)
            if t in (1, 2):
                L.pon(px, y + 1, pz, "gray_stained_glass" if t == 1 else f"{c}_slab[type=bottom]")
    return


def furgoneta(L, x, y, z, color, cara=1):
    """Camión de comida: ventanilla con toldo hacia ±z."""
    for i in range(6):
        for k in range(3):
            L.pon(x + i, y, z + k, "gray_concrete_slab[type=top]" if i in (1, 4) else f"{color}_concrete")
            for j in (1, 2):
                if i == 5:
                    L.pon(x + i, y + j, z + k, "light_blue_stained_glass" if j == 2 else "white_concrete")
                elif i == 0 or k == (0 if cara > 0 else 2) or (j == 1):
                    L.pon(x + i, y + j, z + k, "white_concrete" if j == 1 else f"{color}_concrete")
            L.pon(x + i, y + 3, z + k, f"{color}_concrete" if (i % 2) else "white_concrete")
    kf = z + 2 if cara > 0 else z
    for i in range(1, 5):
        L.pon(x + i, y + 2, kf, "air" if i in (2, 3) else f"{color}_concrete")
        L.si_libre(x + i, y + 3, kf + cara, f"{color if i % 2 else 'white'}_wool_slab[type=bottom]")
    L.pon(x + 2, y + 2, z + 1, "lantern[hanging=true]")


def cancha(L, x0, z0, y, w=11, d=19):
    for i in range(w):
        for k in range(d):
            linea = i in (0, w - 1) or k in (0, d - 1) or k == d // 2 or 2.2 < math.hypot(i - w // 2, k - d // 2) <= 3.1
            zona = abs(i - w // 2) <= 2 and (k < 5 or k >= d - 5)
            L.pon(x0 + i, y, z0 + k, "white_concrete" if linea else "blue_concrete" if zona else "cyan_terracotta")
            for j in range(1, 6):
                L.pon(x0 + i, y + j, z0 + k, "air")
    for k, s in ((0, 1), (d - 1, -1)):
        x, z = x0 + w // 2, z0 + k
        for j in range(1, 5):
            L.pon(x, y + j, z, "light_gray_concrete" if j == 4 else "pale_oak_fence")
        for i in (-1, 0, 1):
            for j in (4, 5):
                L.pon(x + i, y + j, z, "white_concrete" if (i, j) != (0, 4) else "red_concrete")
        L.pon(x, y + 4, z + s, "iron_trapdoor[facing=north,half=bottom,open=false]")


def parque_infantil(L, cx, cz, y, rng):
    colores = ["red", "yellow", "light_blue", "lime", "pink", "orange"]
    for x in range(cx - 5, cx + 6):
        for z in range(cz - 6, cz + 7):
            q = math.hypot((x - cx) / 5.6, (z - cz) / 6.6)
            if q <= 1:
                L.pon(x, y, z, "green_wool" if q > 0.75 else "sand")
                for j in range(1, 7):
                    L.pon(x, y + j, z, "air")
    # Tobogán.
    for j in range(1, 5):
        for a, b in ((0, 0), (2, 0), (0, 2), (2, 2)):
            L.pon(cx - 1 + a, y + j, cz - 4 + b, "pale_oak_fence" if j < 3 or j == 4 else "spruce_planks")
    for a in range(3):
        for b in range(3):
            L.pon(cx - 1 + a, y + 3, cz - 4 + b, "spruce_planks")
            L.pon(cx - 1 + a, y + 5, cz - 4 + b, "dark_oak_slab[type=bottom]" if (a, b) != (1, 1) else "dark_oak_planks")
    for t in range(3):
        L.pon(cx, y + 3 - t, cz - 1 + t, "light_blue_concrete_stairs[facing=north,half=bottom,shape=straight]")
    for j in range(1, 4):
        L.pon(cx - 2, y + j, cz - 3, "ladder[facing=west]")
    # Columpios.
    for b in (0, 4):
        for j in range(1, 4):
            L.pon(cx - 3 + b + 1, y + j, cz + 4, "pale_oak_fence")
    for b in range(5):
        L.pon(cx - 2 + b, y + 4, cz + 4, "dark_oak_slab[type=bottom]")
    for b in (1, 3):
        L.pon(cx - 2 + b, y + 3, cz + 4, "iron_chain[axis=y]")
        L.pon(cx - 2 + b, y + 2, cz + 4, "iron_chain[axis=y]")
        L.pon(cx - 2 + b, y + 1, cz + 4, "birch_slab[type=top]")


def noria_base(L, cx, y, cz, r, color="light_blue"):
    """Patas y andén de la noria; la rueda la mueve el servidor."""
    alto = r + 4
    for s in (-1, 1):
        for j in range(alto + 1):
            q = 1 - j / alto
            for m in (-1, 1):
                x = cx + round(m * q * r * 0.62)
                L.pon(x, y + j, cz + s * 3, "white_concrete")
                L.pon(x + m, y + j, cz + s * 3, "light_gray_concrete")
        for i in range(-1, 2):
            for j in (-1, 0, 1):
                L.pon(cx + i, y + alto + j, cz + s * 3, "gold_block" if i == j == 0 else f"{color}_concrete")
    for x in range(cx - r + 3, cx + r - 2):
        for z in range(cz - 5, cz + 6):
            L.pon(x, y - 1, z, "smooth_stone" if (x + z) % 2 else "polished_andesite")
    return cx + 0.5, y + alto + 0.5, cz + 0.5


# --- Carteles gigantes ----------------------------------------------------------------------------------------
FUENTE = Path("/home/user/ia-calva-ivy/src/web/assets/fonts/bricolage-grotesque-latin.woff2")


def rotulo(texto, alto):
    """Máscara al doble de resolución (dos celdas por bloque) del texto con la letra de la web."""
    guardado = AQUI / "rotulo.txt"
    if not guardado.exists():
        f = ImageFont.truetype(str(FUENTE), 400)
        f.set_variation_by_axes([14 if "optical" in str(a["name"]).lower() else 100 if "width" in str(a["name"]).lower() else 800 for a in f.get_variation_axes()])
        # Letra a letra, para dejar aire entre ellas aunque el trazo engorde.
        caja, grosor = f.getbbox(texto), 9
        im = Image.new("L", (caja[2] - caja[0] + 60 + 26 * len(texto), caja[3] - caja[1] + 40))
        dib, x = ImageDraw.Draw(im), 20
        for t in texto:
            dib.text((x, 20 - caja[1]), t, font=f, fill=255, stroke_width=grosor, stroke_fill=255)
            x += f.getlength(t) + 24
        im = im.crop(im.getbbox())
        im = ImageOps.expand(im, 4)
        e = 2 * alto / (f.getbbox("C")[3] - f.getbbox("C")[1])
        im = im.resize((round(im.width * e / 2) * 2, round(im.height * e / 2) * 2), Image.LANCZOS)
        m = np.array(im) > 127
        guardado.write_text("\n".join("".join("#" if c else "." for c in f_) for f_ in m) + "\n")
    return np.array([[c == "#" for c in f] for f in guardado.read_text().split()])


def pieza(material, llenas):
    """Bloque visto de frente (desde el norte) con solo esas esquinas llenas: ai, ad, bi, bd."""
    n = len(llenas)
    if n == 4:
        return material
    if n == 3:
        falta = ({"ai", "ad", "bi", "bd"} - llenas).pop()
        return f"{material}_stairs[facing={'west' if falta[1] == 'i' else 'east'},half={'bottom' if falta[0] == 'a' else 'top'},shape=straight]"
    if n == 2 and llenas == {"bi", "bd"}:
        return f"{material}_slab[type=bottom]"
    if n == 2 and llenas == {"ai", "ad"}:
        return f"{material}_slab[type=top]"
    return material if n >= 2 else None


def globo_terraqueo(L, cx, cy, cz, r, lon0=-12.0, lat0=22.0, cara=-1):
    """Tierra de bloques: océanos, continentes de verdad y polos. `cara` = hacia qué lado de z se ve Europa y África."""
    mapa = (AQUI / "tierra.txt").read_text().split()
    a0, b0 = math.radians(lon0), math.radians(lat0)
    n = int(r) + 1
    for i in range(-n, n + 1):
        for j in range(-n, n + 1):
            for k in range(-n, n + 1):
                q = math.sqrt(i * i + j * j + k * k)
                if not r - 1.6 < q <= r + 0.15:
                    continue
                # Ejes vistos por quien mira: derecha, arriba y hacia el espectador.
                der, arr, fre = i * (1 if cara > 0 else -1) / q, j / q, k * cara / q
                fre2, arr2 = fre * math.cos(b0) - arr * math.sin(b0), arr * math.cos(b0) + fre * math.sin(b0)
                lat, lon = math.degrees(math.asin(max(-1, min(1, arr2)))), math.degrees(math.atan2(der, fre2) + a0)
                f, c = min(89, int((90 - lat) / 2)), int((lon + 180) / 2) % 180
                if mapa[f][c] == "#":
                    desierto = 14 < lat < 31 and -18 < lon < 58 or -32 < lat < -18 and 116 < lon < 145
                    b = "snow_block" if abs(lat) > 68 else "smooth_sandstone" if desierto else "green_concrete" if abs(lat) < 14 else "moss_block"
                else:
                    b = "white_concrete" if abs(lat) > 80 else "light_blue_concrete" if any(mapa[max(0, min(89, f + u))][(c + v) % 180] == "#" for u in (-1, 0, 1) for v in (-1, 0, 1)) else "blue_concrete"
                L.pon(cx + i, cy + j, cz + k, b)


def cartel(L, texto, cx, y, z, alto, cara=-1, frente="yellow_concrete", marca="white_concrete", fondo="black_concrete"):
    """Tierra + «Calvos.gg» de pie. `y` es la línea base; cara -1 mira al norte."""
    m = rotulo(texto, alto)
    # Línea base: última fila de la «C».
    col = np.flatnonzero(m.any(0))
    c_ancho = next(i for i in range(col[0], m.shape[1]) if not m[:, i].any())
    base = np.flatnonzero(m[:, :c_ancho].any(1))[-1] // 2
    f, w = m.shape[0] // 2, m.shape[1] // 2
    r = alto * 0.55
    total = int(2 * r + 6 + w)
    u0 = -total // 2 + int(2 * r) + 6
    # Dónde empieza «.gg»: el hueco anterior al punto.
    vacias = [i for i in range(1, m.shape[1]) if not m[:, i].any() and m[:, i - 1].any()]
    corte = vacias[5] if len(vacias) >= 7 else int(m.shape[1] * 0.68)
    X = lambda u: cx + (u if cara > 0 else -u - 1)
    lleno = m.reshape(f, 2, w, 2).any((1, 3))
    contorno = np.pad(lleno, 1)
    contorno = contorno | np.roll(contorno, 1, 0) | np.roll(contorno, -1, 0) | np.roll(contorno, 1, 1) | np.roll(contorno, -1, 1)
    for j in range(-1, f + 1):
        for i in range(-1, w + 1):
            if contorno[j + 1, i + 1]:
                for t in (1, 2):
                    L.pon(X(u0 + i), y + base - j, z - t * cara, fondo)
    for j in range(f):
        for i in range(w):
            sub = m[2 * j:2 * j + 2, 2 * i:2 * i + 2]
            ll = {n for n, v in zip(("ai", "ad", "bi", "bd"), sub.flat) if v}
            b = pieza(marca if 2 * i > corte else frente, ll) if ll else None
            if b and cara > 0:
                b = b.replace("facing=west", "facing=#").replace("facing=east", "facing=west").replace("#", "east")
            if b:
                L.pon(X(u0 + i), y + base - j, z, b)
    rr = r + 0.5
    globo_terraqueo(L, X(-total // 2 + int(r)), int(y + alto / 2), z - cara, rr, cara=cara)
    return total
