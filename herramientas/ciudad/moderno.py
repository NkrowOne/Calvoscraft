"""Piezas de la ciudad moderna: edificios de colores, mobiliario, letras gigantes y globo terráqueo."""
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageOps

from lienzo import Marco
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


def edificio(L, x0, z0, w, d, y, pisos, estilo, rng, unidad=3, balcones=False, toldo="blue", retranqueos=(), bajo=5, azotea="terraza", cara=1):
    """Edificio rectangular. Las ventanas van hundidas un bloque; `retranqueos` = pisos en los que la planta mengua uno por lado."""
    mezcla_muro, pilar, forjado, cornisa, cristal, tejado_t = ESTILOS[estilo]
    muro = lambda: mezcla(rng, mezcla_muro)
    alt = lambda p: y + (0 if p == 0 else bajo + (p - 1) * 4)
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
    # Con mansarda la escalera acaba en la última planta: debajo del tejado no se cabe.
    M = en_marco(L, x0, z0, w, d, y, cara)
    if tejado_t == "mansarda":
        escalera(M, d, w, alt(pisos - 1) - y, pilar)
    else:
        escalera(M, d, w, top - y, pilar, caseta=forjado)
    return top


def _terraza(L, ax, az, bx, bz, y, ancho, pilar, cornisa, rng):
    for x in range(ax, bx + 1):
        for z in range(az, bz + 1):
            i = min(x - ax, bx - x, z - az, bz - z)
            if i < ancho:
                L.pon(x, y, z, pilar if i == 0 else "spruce_planks")
                L.pon(x, y + 1, z, f"{cornisa}_slab[type=bottom]" if i == 0 else mezcla(rng, TERRAZA))


def _azotea(L, ax, az, bx, bz, top, tipo, color, rng):
    """Azotea transitable: tarima en el centro y jardineras de musgo en los costados."""
    cx, cz = (ax + bx + 1) // 2, (az + bz + 1) // 2
    for x in range(ax + 1, bx):
        for z in range(az + 1, bz):
            L.pon(x, top, z, "spruce_planks")
            if abs(z - cz) > 2 and min(x - ax, bx - x) > 1 and (z - az == 1 or bz - z == 1):
                L.pon(x, top + 1, z, "moss_block")
                L.si_libre(x, top + 2, z, mezcla(rng, JARDIN))
    if bx - ax > 11:
        for x in (ax + 3, bx - 3):
            sombrilla(L, x, top + 1, cz + 2, color)


PLANTAS_BALCON = [("azalea_leaves[persistent=true]", 5), ("flowering_azalea_leaves[persistent=true]", 3), ("oak_leaves[persistent=true]", 4), ("jungle_leaves[persistent=true]", 2)]
JARDIN = [("short_grass", 5), ("fern", 3), ("azalea_leaves[persistent=true]", 3), ("flowering_azalea_leaves[persistent=true]", 2), ("oxeye_daisy", 1), ("cornflower", 1), ("air", 4)]
# Lo que se planta sobre una terraza sin echar tierra: el suelo es de madera y es el techo de la planta de abajo.
TERRAZA = [("moss_carpet", 7), ("azalea_leaves[persistent=true]", 2), ("flowering_azalea_leaves[persistent=true]", 2), ("air", 3)]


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


def diseno(L, x0, z0, w, d, y, pisos, forma, rng, acento="light_blue", madera="stripped_oak_wood[axis=y]", verde=0.5, azotea="jardin", cara=1, bajo=5, muro="white_concrete", puerta=None):
    """Edificio de diseño: forjados blancos que vuelan, cristal retranqueado, lamas de madera y plantas en los balcones.

    forma: curva, ola (cada planta ondula), escalones (terrazas hacia `cara` en x) o cubos (volúmenes desplazados).
    puerta: (Marco, ancho, fondo) si la entrada no da a `cara`.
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
                        L.pon(x, a1, z, "spruce_planks")
                        if p + 1 < pisos:
                            L.pon(x, a1 + 1, z, mezcla(rng, TERRAZA))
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
    dentro = util & ~_vecinas(util)
    puerta = puerta or (en_marco(L, x0, z0, w, d, y, cara), d, w)
    nucleo = zona_nucleo(*puerta)
    celdas = [(int(i), int(k)) for i, k in zip(*np.nonzero(dentro)) if (x0 + i, z0 + k) not in nucleo]
    if azotea == "piscina":
        # Piscina elevada: el vaso se apoya en la azotea y no roba altura a la planta de abajo.
        mk = np.mean([c[1] for c in celdas])
        vaso = np.zeros_like(M)
        for i, k in celdas:
            vaso[i, k] = k > mk and (cara > 0) == (i < w / 2)
        agua = vaso & ~_vecinas(vaso)
        for i, k in zip(*np.nonzero(vaso)):
            L.pon(x0 + i, top + 1, z0 + k, "water" if agua[i, k] else "smooth_quartz")
            if agua[i, k]:
                L.pon(x0 + i, top, z0 + k, "sea_lantern" if (i + k) % 4 == 0 else "light_blue_concrete")
        for i, k in celdas:
            if k == int(mk) - 2 and i % 5 == 1:
                sombrilla(L, x0 + i, top + 1, z0 + k, acento)
    else:
        # Jardineras altas de musgo junto a la barandilla, con algún arbolito; el centro queda de paseo.
        orilla = util & ~_vecinas(M & ~util) & (_vecinas(util) | _vecinas(dentro))
        macizos = [(int(i), int(k)) for i, k in zip(*np.nonzero(orilla)) if (x0 + i, z0 + k) not in nucleo and abs(k - (d - 1) / 2) > 2]
        for i, k in macizos:
            L.pon(x0 + i, top + 1, z0 + k, "moss_block")
            L.pon(x0 + i, top + 2, z0 + k, mezcla(rng, JARDIN))
        for i, k in rng.sample(macizos, min(len(macizos), 3)):
            _arbolito(L, x0 + i, top + 2, z0 + k, rng)
    escalera(*puerta, top - y, muro, caseta=forjado)
    return top


def esquina(x0, z0, w, d, y, cara, atras=False):
    """Origen y giro del Marco de un edificio: x a lo largo de la fachada, z hacia dentro y la puerta en z = 0."""
    return (x0, y, z0 + d - 1, 3) if (cara > 0) != atras else (x0 + w - 1, y, z0, 1)


def en_marco(L, *sitio):
    return Marco(L, *esquina(*sitio))


def centro(ancho):
    """Columnas del eje de la fachada: dos si el ancho es par, tres si es impar."""
    return (ancho // 2 - 1, ancho // 2 if ancho % 2 == 0 else ancho // 2 + 1)


def fondo_escalera(fondo):
    """A qué distancia de la puerta está el muro de la escalera."""
    return fondo - 5 if fondo > 12 else fondo - 3


def zona_nucleo(M, ancho, fondo):
    """Columnas de la azotea que quedan libres alrededor de la salida de la escalera."""
    (c0, c1), k = centro(ancho), fondo_escalera(fondo)
    return {(p[0], p[2]) for i in range(c0 - 1, c1 + 2) for j in range(k - 4, k + 2) for p in [M.abs(i, 0, j)]}


def escalera(M, ancho, fondo, top, muro, caseta=None):
    """Escaleras de mano anchas en el eje, de cara a la puerta, desde el bajo hasta `top`. `caseta` = material del tejadillo si sale a la azotea."""
    (c0, c1), k = centro(ancho), fondo_escalera(fondo)
    for i in range(c0, c1 + 1):
        for j in range(1, top + 1):
            M.pon(i, j, k, muro)
            M.pon(i, j, k - 1, "ladder[facing=north]")
        for j in (1, 2, 3):
            M.pon(i, top + j, k - 1, "air")
    if caseta:
        for i in range(c0 - 1, c1 + 2):
            for j in (1, 2, 3):
                M.pon(i, top + j, k, caseta if i in (c0 - 1, c1 + 1) else "light_blue_stained_glass")
            for q in (k - 1, k):
                M.pon(i, top + 4, q, caseta)
            for q in range(k - 4, k - 1):
                for j in (1, 2, 3):
                    M.pon(i, top + j, q, "air")
        M.pon(c0, top + 3, k - 1, "lantern[hanging=true]")


ARCOIRIS = ("red", "orange", "yellow", "lime", "light_blue", "purple")


def fachada(M, ancho, tipo, a, b, fondo=None):
    """Lo que sobresale encima de la puerta de un comercio y el panel en el que se apoya su rótulo, de dos de alto (oficios.py)."""
    fondo = fondo or b
    for i in range(1, ancho - 1):
        for j in (4, 5, 6, 7):  # nada delante del rótulo
            for k in (-2, -3):
                if M.ver(i, j, k).split("[")[0].endswith(("_leaves", "chain", "lantern", "vine", "vines_plant", "vines")):
                    M.pon(i, j, k, "air")
        for j in (5, 6):
            M.pon(i, j, -1, fondo + ("[axis=y]" if fondo.endswith("_wood") else ""))
        if tipo == "toldo":  # de lona, a rayas, en tres escalones
            c = ARCOIRIS[(i - 1) % 6] if a == "arcoiris" else a if i % 2 else b
            M.pon(i, 4, -1, f"{c}_wool")
            M.pon(i, 4, -2, f"{c}_wool_slab[type=top]")
            M.pon(i, 4, -3, f"{c}_wool_slab[type=bottom]")
        elif tipo == "alero":  # de madera
            M.pon(i, 4, -1, f"{a}_planks")
            M.pon(i, 4, -2, f"{a}_slab[type=top]")
        elif tipo == "marquesina":  # con luces por debajo
            M.pon(i, 4, -1, "ochre_froglight[axis=y]" if i % 3 == 2 else a)
            M.pon(i, 4, -2, f"{a}_slab[type=top]")
        elif tipo == "cornisa":  # de obra
            M.pon(i, 4, -1, a)
            M.pon(i, 4, -2, f"{'brick' if a == 'bricks' else a}_slab[type=top]")


def portal_edificio(M, ancho, acento, rotulo=True, frente=None, marco=None, visera=None):
    """Entrada a ras de suelo: hueco de 2 o 3 de ancho, marco, marquesina con luz y dos macetones a los lados. `marco` y `visera`: los bloques, si no van del color del acento."""
    c0, c1 = centro(ancho)
    for i in range(c0, c1 + 1):
        for k in range(-2, 3):
            if k >= 0:
                M.pon(i, 0, k, "polished_diorite")
            for j in (1, 2, 3):
                M.pon(i, j, k, "air")
    for i in (c0 - 1, c1 + 1):
        for k in (0, 1):
            for j in (1, 2, 3):
                M.pon(i, j, k, marco or f"{acento}_concrete")
    vuelo = range(1, ancho - 1) if rotulo else range(c0 - 1, c1 + 2)
    for i in vuelo:
        if rotulo:
            M.pon(i, 4, -1, "gray_concrete")
            if "wool" in M.ver(i, 3, -1):
                M.pon(i, 3, -1, "air")  # el toldo del escaparate sobra donde va la marquesina
            for k in (-1, -2):
                if not frente:
                    M.pon(i, 5, k, f"{acento}_concrete_slab[type=bottom]")
            if M.ver(i, 4, 0) == "air":
                M.pon(i, 4, 0, "gray_concrete")
        else:
            M.pon(i, 4, -1, visera or f"{acento}_concrete_slab[type=bottom]")
    if frente:
        fachada(M, ancho, *frente)
    for i in (c0 - 2, c1 + 2):
        if rotulo:
            M.pon(i, 3, -1, "lantern[hanging=true]")
        # Macetón con bloques normales: en la calle todo se ve bien aunque alguien rechace el paquete gráfico.
        M.pon(i, 1, -1, "moss_block")
        M.pon(i, 2, -1, "flowering_azalea")
        for di, dk, f in ((0, -1, "north"), (-1, 0, "west"), (1, 0, "east")):
            if M.libre(i + di, 1, -1 + dk):
                M.pon(i + di, 1, -1 + dk, f"spruce_trapdoor[facing={f},half=bottom,open=true]")
    for i in (c0, c1):
        M.pon(i, 3, 0, "light[level=15]")
    return c0, c1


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
                    piso = j > 1 and (j - (1 if n == 0 else 0)) % 4 == 0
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
    # Remate: una caseta con puerta por la que se sale a la azotea y, encima, la aguja.
    c, azotea = 9, a
    for r, h in ((3, 3), (2, 3), (1, 4)):
        for i in range(-r, r):
            for k in range(-r, r):
                for j in range(h):
                    borde = i in (-r, r - 1) or k in (-r, r - 1)
                    L.pon(x0 + c + i, a + j + 1, z0 + c + k, "smooth_quartz" if borde else "air" if r == 3 else "sea_lantern")
        a += h
    for j in range(1, 9):
        L.pon(x0 + c, a + j, z0 + c, "iron_bars" if j < 4 else "end_rod[facing=up]" if j == 8 else "iron_chain[axis=y]")
    for x in (x0 + 8, x0 + 9):
        for yy in range(y + 1, azotea + 1):
            L.pon(x, yy, z0 + 8, "smooth_quartz")
            L.pon(x, yy, z0 + 9, "ladder[facing=south]")
        for j in (1, 2, 3):
            L.pon(x, azotea + j, z0 + 11, "air")
    return azotea


# --- Calle ---------------------------------------------------------------------------------------------------
def farola(L, x, y, z):
    """Farola de hierro negro con el farol en lo alto. Todas son iguales: las de brazo, entre los árboles, parecían ramas."""
    L.pon(x, y, z, "polished_blackstone_wall")
    for j in range(1, 4):
        L.pon(x, y + j, z, "dark_oak_fence")
    L.solos.update((x, y + j, z) for j in range(4))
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


def coche(L, x, y, z, color):
    """Utilitario de 5 x 2 aparcado a lo largo de z: morro y maletero bajos, cabina de cristal con techo y ruedas."""
    c = f"{color}_concrete"
    for t in range(5):
        for a in (0, 1):
            L.pon(x + a, y, z + t, c)
            L.pon(x + 3 * a - 1, y, z + t, f"polished_blackstone_button[face=wall,facing={'east' if a else 'west'},powered=false]" if t in (0, 4) else "air")
            if 0 < t < 4:
                L.pon(x + a, y + 1, z + t, "light_blue_stained_glass")
                L.pon(x + a, y + 2, z + t, f"{color}_carpet")
    for a in (0, 1):
        L.pon(x + a, y + 1, z, f"{color}_carpet")
        L.pon(x + a, y + 1, z + 4, f"{color}_carpet")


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
                for j in range(1, 8):
                    L.pon(x, y + j, z, "air")
    # Tobogán.
    for j in range(1, 6):
        for a, b in ((0, 0), (2, 0), (0, 2), (2, 2)):
            L.pon(cx - 1 + a, y + j, cz - 4 + b, "pale_oak_fence")
    for a in range(3):
        for b in range(3):
            L.pon(cx - 1 + a, y + 3, cz - 4 + b, "spruce_planks")
            L.pon(cx - 1 + a, y + 6, cz - 4 + b, "dark_oak_slab[type=bottom]" if (a, b) != (1, 1) else "dark_oak_planks")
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


def noria_base(L, cx, y, cz, r):
    """Andén de la noria: tarima con escalones, dos estanques bajo la rueda, taquilla y jardineras. La rueda, las patas y los pórticos son un modelo (generar_noria.py)."""
    P = lambda dx, dy, dz, b: L.pon(cx + dx, y + dy, cz + dz, b)
    for dx in range(3 - r, r - 2):
        for dz in range(-6, 7):
            P(dx, -1, dz, "smooth_stone" if (cx + dx + cz + dz) % 2 else "polished_andesite")
    # La tarima: borde celeste, franja central hacia la cabina y luces a ras de suelo.
    for dx in range(-8, 9):
        for dz in range(-5, 6):
            if abs(dz) < 2 and abs(dx) > 2:
                continue
            borde = abs(dx) == 8 or abs(dz) == 5 or abs(dz) == 2 and abs(dx) > 2
            luz = abs(dz) == 5 and abs(dx) in (4, 8) or abs(dx) == 8 and abs(dz) == 2 or abs(dx) == 2 and abs(dz) == 1
            P(dx, 0, dz, "sea_lantern" if luz else "light_blue_concrete" if borde else "white_concrete" if abs(dx) < 2 else "smooth_quartz")
    # Escalones por los cuatro lados y, junto a los de delante, setos con flores.
    for s in (-1, 1):
        for dx in range(-8, 9):
            if abs(dx) < 5:
                P(dx, 0, 6 * s, f"smooth_quartz_stairs[facing={'south' if s < 0 else 'north'},half=bottom,shape=straight]")
            else:
                P(dx, 0, 6 * s, "flowering_azalea_leaves[persistent=true]" if dx % 2 else "azalea_leaves[persistent=true]")
        for dz in (2, 3, 4, 5):
            for t in (-1, 1):
                # Donde apoyan las patas no hay escalón.
                if dz < 4:
                    P(9 * s, 0, dz * t, f"smooth_quartz_stairs[facing={'west' if s > 0 else 'east'},half=bottom,shape=straight]")
        # Los estanques, con luz en el fondo y barandilla de cristal hacia la tarima.
        for dx in range(3, 10):
            for dz in (-1, 0, 1):
                P(dx * s, -2, dz, "sea_lantern" if dz == 0 and dx % 3 == 0 else "prismarine_bricks")
                P(dx * s, -1, dz, "water[level=0]")
        for dx in range(3, 9):
            for t in (-1, 1):
                P(dx * s, 1, 2 * t, "light_blue_stained_glass_pane")
        for dz in (-1, 0, 1):
            P(3 * s, 1, dz, "light_blue_stained_glass_pane")
        # Pedestales de las patas.
        for t in (-1, 1):
            for dx in (10, 11, 12):
                for dz in (4, 5, 6):
                    P(dx * s, 0, dz * t, "smooth_quartz")
    # Taquilla, a la izquierda de quien llega desde el museo.
    for dx in (5, 6, 7):
        for dz in (-4, -3):
            P(dx, 4, dz, "yellow_concrete" if dx != 6 else "white_concrete")
            if dz == -4:
                P(dx, 1, dz, "light_blue_concrete")
                P(dx, 3, dz, "sea_lantern" if dx == 6 else "white_concrete")
            else:
                for j in (1, 2, 3):
                    P(dx, j, dz, "white_concrete")
    for dx in (5, 7):
        P(dx, 2, -4, "white_concrete")
    P(6, 2, -4, "light_blue_stained_glass")
    for dx in (5, 6, 7):
        P(dx, 4, -5, "smooth_quartz_slab[type=bottom]")
    # Bancos y jardineras en las otras tres esquinas.
    for sx, sz in ((-1, -1), (-1, 1), (1, 1)):
        for dx in (5, 6):
            P(dx * sx, 1, 4 * sz, f"birch_stairs[facing={'south' if sz > 0 else 'north'},half=bottom,shape=straight]")
        P(7 * sx, 1, 4 * sz, "moss_block")
        P(7 * sx, 2, 4 * sz, "flowering_azalea")
    return cx + 0.5, y + r + 4.5, cz + 0.5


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


def respaldo(contorno, base, alto):
    """Lo que se rellena detrás de las letras para que por sus huecos no se vea lo que haya al otro lado: de la línea base a `alto` filas más arriba, de la primera a la última; por encima, solo los rincones."""
    r = 6
    n = [(a, b) for a in range(-r, r + 1) for b in range(-r, r + 1) if a * a + b * b <= r * r]
    m = np.pad(contorno, 2 * r)
    mueve = lambda q: [np.roll(q, d, (0, 1)) for d in n]
    m = np.logical_and.reduce(mueve(np.logical_or.reduce(mueve(m))))[2 * r:-2 * r, 2 * r:-2 * r] | contorno
    for j in range(base - alto, base + 1):
        c = np.flatnonzero(contorno[j])
        m[j, c[0]:c[-1] + 1] = True
    m[base + 1:] &= contorno[base + 1:]
    return m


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
    placa = respaldo(contorno, base + 1, 17)
    for j in range(-1, f + 1):
        for i in range(-1, w + 1):
            if contorno[j + 1, i + 1]:
                for t in (1, 2):
                    L.pon(X(u0 + i), y + base - j, z - t * cara, fondo)
            elif placa[j + 1, i + 1]:
                L.pon(X(u0 + i), y + base - j, z - 2 * cara, fondo)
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
