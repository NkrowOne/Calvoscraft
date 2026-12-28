"""Piezas de construcción reutilizables: casas entramadas, árboles, faroles, puestos, molino, globo..."""
import math

from lienzo import DIRS, Marco

PIEDRA = [("stone_bricks", 6), ("cobblestone", 3), ("andesite", 2), ("mossy_stone_bricks", 2), ("cracked_stone_bricks", 1), ("tuff_bricks", 2)]
FLORES = ["cornflower", "azure_bluet", "oxeye_daisy", "allium", "lily_of_the_valley", "white_tulip", "blue_orchid"]


def mezcla(rng, lista):
    return rng.choices([b for b, _ in lista], [p for _, p in lista])[0]


# (tejado: mezcla de escaleras/losas, remate, madera, muro, piedra)
ESTILOS = {
    "azul": dict(tejado=[("light_blue_concrete", 5), ("cyan_concrete", 2)], remate="dark_oak", madera="dark_oak", muro=[("calcite", 5), ("white_terracotta", 0), ("diorite", 1)]),
    "marino": dict(tejado=[("deepslate_tile", 6), ("deepslate_brick", 2)], remate="spruce", madera="spruce", muro=[("calcite", 5), ("polished_diorite", 1)]),
    "mar": dict(tejado=[("dark_prismarine", 6), ("prismarine_brick", 1)], remate="dark_oak", madera="dark_oak", muro=[("mushroom_stem", 5), ("smooth_sandstone", 1)]),
    "ladrillo": dict(tejado=[("deepslate_tile", 5), ("polished_deepslate", 1)], remate="dark_oak", madera="dark_oak", muro=[("bricks", 6), ("granite", 1)]),
    "dorada": dict(tejado=[("light_blue_concrete", 4), ("blue_concrete", 3)], remate="poplar", madera="spruce", muro=[("smooth_sandstone", 4), ("sandstone", 0), ("birch_planks", 0)]),
}


def _lleno(b):
    """Bloque macizo que corresponde a una familia de escaleras."""
    return {"deepslate_tile": "deepslate_tiles", "deepslate_brick": "deepslate_bricks", "prismarine_brick": "prismarine_bricks", "stone_brick": "stone_bricks",
            "mossy_stone_brick": "mossy_stone_bricks", "tuff_brick": "tuff_bricks", "polished_deepslate": "polished_deepslate", "brick": "bricks"}.get(b, b if any(k in b for k in ("concrete", "prismarine", "sandstone", "deepslate", "copper")) else b + "_planks")


def tejado(M, x0, x1, z0, z1, y, est, rng, eje="z", vuelo=1, muro=None):
    """Tejado a dos aguas. eje = dirección de la cumbrera. Devuelve la altura de la cumbrera."""
    def P(a, h, l, b):
        # a = a lo ancho, l = a lo largo de la cumbrera
        if eje == "z":
            M.pon(a, h, l, b)
        else:
            M.pon(l, h, a, b)
    (a0, a1, l0, l1) = (x0, x1, z0, z1) if eje == "z" else (z0, z1, x0, x1)
    izq, der = ("east", "west") if eje == "z" else ("south", "north")
    i, cumbre = 0, y
    while a0 - vuelo + i <= a1 + vuelo - i:
        ai, ad, h = a0 - vuelo + i, a1 + vuelo - i, y + i
        for l in range(l0 - vuelo, l1 + vuelo + 1):
            borde = l in (l0 - vuelo, l1 + vuelo)
            m = est["remate"] if borde else mezcla(rng, est["tejado"])
            if ai == ad:
                P(ai, h, l, f"{m}_slab[type=bottom]")
                P(ai, h - 1, l, _lleno(m))
            else:
                P(ai, h, l, f"{m}_stairs[facing={izq},half=bottom,shape=straight]")
                P(ad, h, l, f"{m}_stairs[facing={der},half=bottom,shape=straight]")
                if ad - ai == 1:
                    pass
                if borde and i > 0:
                    P(ai, h - 1, l, f"{m}_stairs[facing={der},half=top,shape=straight]")
                    P(ad, h - 1, l, f"{m}_stairs[facing={izq},half=top,shape=straight]")
        # Hastiales.
        for l in (l0, l1):
            for a in range(ai + 1, ad):
                P(a, h, l, muro() if muro else _lleno(est["remate"]))
        cumbre = h
        i += 1
    if (a1 - a0) % 2 == 1:
        m = est["remate"]
        for l in range(l0 - vuelo, l1 + vuelo + 1):
            c = (a0 + a1) // 2
            for a in (c, c + 1):
                P(a, cumbre + 1, l, f"{m}_slab[type=bottom]")
        cumbre += 1
    return cumbre


def ventana(M, x, y, z, est, rng, alto=2, ancho=1, contras=True, flores=True, cara="north"):
    """Ventana en un muro que mira a -z (north) o a los lados; cristal hundido, contraventanas y jardinera."""
    dx, dz = DIRS[cara]
    lat = (1, 0) if dz else (0, 1)
    mad = est["madera"]
    for i in range(ancho):
        for j in range(alto):
            M.pon(x + lat[0] * i, y + j, z + lat[1] * i, "glass_pane")
    fx, fz = x + dx, z + dz
    if contras:
        for i in (-1, ancho):
            px, pz = fx + lat[0] * i, fz + lat[1] * i
            for j in range(alto):
                if M.libre(px, y + j, pz):
                    # Hoja abierta pegada a la pared.
                    M.pon(px, y + j, pz, f"{mad}_trapdoor[facing={cara},half=bottom,open=true]")
    if flores:
        for i in range(ancho):
            px, pz = fx + lat[0] * i, fz + lat[1] * i
            if M.libre(px, y - 1, pz):
                M.pon(px, y - 1, pz, rng.choice(["flowering_azalea_leaves[persistent=true]", "azalea_leaves[persistent=true]", "cherry_leaves[persistent=true]"]))


def casa(L, x, y, z, giro, w, d, pisos, estilo, rng, eje="z", chimenea=True):
    """Casa entramada con la puerta al norte local. (x, y, z) = esquina frontal izquierda a ras de suelo."""
    M = Marco(L, x, y, z, giro)
    est = ESTILOS[estilo]
    mad = est["madera"]
    tronco, viga = f"stripped_{mad}_log", f"{mad}_log"
    muro = lambda: mezcla(rng, est["muro"])
    piedra = lambda: mezcla(rng, PIEDRA)
    H = 4
    for i in range(-1, w + 1):
        for k in range(-1, d + 1):
            for j in range(1, pisos * H + w + d):
                M.pon(i, j, k, "air")
    for i in range(w):
        for k in range(d):
            for j in range(-5, 1):
                M.pon(i, j, k, piedra() if j < 0 or i in (0, w - 1) or k in (0, d - 1) else f"{mad}_planks")
    px = w // 2
    f0, b0 = 0, d - 1
    for piso in range(pisos):
        base = piso * H
        sal = 1 if piso and eje == "z" else 0
        z0, z1 = f0 - sal, b0
        if piso:
            for i in range(w):
                for k in range(z0, z1 + 1):
                    orilla = i in (0, w - 1) or k in (z0, z1)
                    M.pon(i, base, k, (f"{viga}[axis={'x' if k in (z0, z1) else 'z'}]" if orilla else f"{mad}_planks"))
            if sal:
                for i in range(0, w, max(2, (w - 1) // 2)):
                    M.pon(i, base - 1, z0, f"{mad}_stairs[facing=south,half=top,shape=straight]")
        for j in range(1, H):
            for i in range(w):
                for k in range(z0, z1 + 1):
                    if i not in (0, w - 1) and k not in (z0, z1):
                        continue
                    esq = i in (0, w - 1) and k in (z0, z1)
                    lado = i in (0, w - 1)
                    n, tot = (k - z0, z1 - z0) if lado else (i, w - 1)
                    pilar = tot >= 6 and n % 3 == 0 and piso > 0
                    if esq:
                        b = f"{viga}[axis=y]"
                    elif piso == 0:
                        b = piedra() if j == 1 or estilo in ("ladrillo",) and j < 2 else muro()
                    elif pilar:
                        b = f"{tronco}[axis=y]"
                    else:
                        b = muro()
                    M.pon(i, base + j, k, b)
        # Ventanas.
        for i in range(1, w - 1):
            if (i % 3 == (px + 1) % 3 if piso == 0 else i % 3 == 1) and i != px + (99 if piso else 0) and 1 <= i <= w - 2:
                ventana(M, i, base + 2, z0, est, rng, 2 if piso else 1 + (rng.random() < 0.5), 1, cara="north", contras=w > 5 or piso > 0)
                if rng.random() < 0.7:
                    ventana(M, i, base + 2, z1, est, rng, 1, 1, cara="south", flores=False)
        for k in range(z0 + 2, z1 - 1, 3):
            ventana(M, 0, base + 2, k, est, rng, 1 + (piso > 0), 1, cara="west", flores=rng.random() < 0.5)
            ventana(M, w - 1, base + 2, k, est, rng, 1 + (piso > 0), 1, cara="east", flores=rng.random() < 0.5)
    # Puerta con marco, escalón y farol.
    M.pon(px, 1, 0, f"{mad}_door[facing=south,half=lower,hinge=left,open=false]")
    M.pon(px, 2, 0, f"{mad}_door[facing=south,half=upper,hinge=left,open=false]")
    M.pon(px, 3, 0, f"{tronco}[axis=x]")
    for i in (-1, 1):
        M.pon(px + i, 1, 0, f"{tronco}[axis=y]")
        M.pon(px + i, 2, 0, f"{tronco}[axis=y]")
    if pisos > 1 and eje == "z":
        M.pon(px + 1, 3, -1, "lantern[hanging=true]")
    else:
        for i in (-1, 0, 1):
            M.pon(px + i, 4, -1, f"{est['tejado'][0][0]}_stairs[facing=south,half=bottom,shape=straight]")
        M.pon(px - 1, 3, -1, "lantern[hanging=true]")
    alto = pisos * H
    sal = 1 if pisos > 1 and eje == "z" else 0
    # Viga de remate y tejado.
    for i in range(w):
        for k in range(f0 - sal, b0 + 1):
            if i in (0, w - 1) or k in (f0 - sal, b0):
                M.pon(i, alto, k, f"{viga}[axis={'x' if k in (f0 - sal, b0) else 'z'}]")
            else:
                M.pon(i, alto, k, f"{mad}_planks")
    cumbre = tejado(M, 0, w - 1, f0 - sal, b0, alto, est, rng, eje, muro=muro)
    if eje == "z" and w >= 5:
        c = w // 2
        for k, cara in ((f0 - sal, "north"), (b0, "south")):
            M.pon(c, alto + 2, k, "glass_pane")
        M.pon(c, alto + 1, f0 - sal - 1, "flowering_azalea_leaves[persistent=true]")
    if chimenea:
        cx, cz = (w - 2, d - 3) if eje == "z" else (w - 3, d - 2)
        for j in range(alto - 1, cumbre + 2):
            M.pon(cx, j, cz, mezcla(rng, [("bricks", 4), ("stone_bricks", 1)]))
        M.pon(cx, cumbre + 2, cz, "campfire[facing=north,lit=true]")
        for dx, dz, f in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            M.pon(cx + dx, cumbre + 2, cz + dz, f"dark_oak_trapdoor[facing={OP[f]},half=bottom,open=true]")
    interior(M, w, d, pisos, H, mad, rng, px)
    return cumbre


OP = {"north": "south", "south": "north", "east": "west", "west": "east"}


def interior(M, w, d, pisos, H, mad, rng, px):
    for piso in range(pisos):
        y = piso * H + 1
        M.pon(w // 2, y + 2, d // 2, "lantern[hanging=true]")
        esquinas = [(1, d - 2), (w - 2, d - 2), (1, 1), (w - 2, 1)]
        rng.shuffle(esquinas)
        cosas = [["bookshelf", "bookshelf"], ["barrel[facing=up]", "potted_cornflower"], ["crafting_table"], [f"{mad}_planks", "candle[candles=3,lit=true]"], ["composter[level=8]"], ["loom[facing=south]"], ["cartography_table"]]
        for (cx, cz), c in zip(esquinas, rng.sample(cosas, 4)):
            if abs(cx - px) + abs(cz) < 2:
                continue
            for j, b in enumerate(c):
                M.pon(cx, y + j, cz, b)
        col = rng.choice(["light_blue", "blue", "white", "cyan"])
        for i in range(2, w - 2):
            for k in range(2, d - 2):
                if M.libre(i, y, k):
                    M.pon(i, y, k, f"{col}_carpet")


# --- Vegetación ------------------------------------------------------------------------------------
def copa(L, x, y, z, rx, ry, rz, hojas, rng, hueco=0.12):
    for i in range(-int(rx) - 1, int(rx) + 2):
        for j in range(-int(ry) - 1, int(ry) + 2):
            for k in range(-int(rz) - 1, int(rz) + 2):
                q = (i / rx) ** 2 + (j / ry) ** 2 + (k / rz) ** 2
                if q <= 1 - rng.random() * 0.35 and (q < 0.5 or rng.random() > hueco):
                    L.si_libre(x + i, y + j, z + k, hojas() if callable(hojas) else hojas)


def rama(L, a, b, madera):
    n = int(max(abs(b[i] - a[i]) for i in range(3))) + 1
    for t in range(n + 1):
        q = t / n
        # Curva: sale en horizontal y sube al final.
        p = [a[0] + (b[0] - a[0]) * q, a[1] + (b[1] - a[1]) * q**1.4, a[2] + (b[2] - a[2]) * q]
        L.pon(round(p[0]), round(p[1]), round(p[2]), f"{madera}_wood[axis=y]")


HOJAS = {
    "roble": [("oak_leaves", 6), ("azalea_leaves", 2)], "florido": [("oak_leaves", 3), ("azalea_leaves", 2), ("flowering_azalea_leaves", 2)],
    "cerezo": [("cherry_leaves", 1)], "otono": [("orange_poplar_leaves", 4), ("yellow_poplar_leaves", 3), ("red_poplar_leaves", 1)],
    "oscuro": [("dark_oak_leaves", 4), ("oak_leaves", 2)], "abedul": [("birch_leaves", 5), ("azalea_leaves", 1)],
}
MADERA = {"roble": "oak", "florido": "oak", "cerezo": "cherry", "otono": "poplar", "oscuro": "dark_oak", "abedul": "birch"}


def arbol(L, x, y, z, tipo, h, r, rng, faroles=0):
    """Árbol a mano: raíces, tronco grueso, ramas que se abren y varias copas."""
    mad = MADERA[tipo]
    hojas = lambda: mezcla(rng, HOJAS[tipo]) + "[persistent=true]"
    grueso = h >= 10
    for j in range(-2, h):
        L.pon(x, y + j, z, f"{mad}_wood[axis=y]")
        if grueso and j < h * 0.7:
            for dx, dz in ((1, 0), (0, 1), (1, 1)):
                L.pon(x + dx, y + j, z + dz, f"{mad}_wood[axis=y]")
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        if rng.random() < 0.75:
            k = 2 if grueso and (dx + dz) > 0 else 1
            for j in range(-2, rng.randint(1, 2 + grueso)):
                L.pon(x + dx * k, y + j, z + dz * k, f"{mad}_wood[axis=y]")
    puntas = [(x, y + h, z)]
    n = 3 + int(r > 3) + int(r > 4) * 2
    giro = rng.random() * math.tau
    for i in range(n):
        a = giro + i * math.tau / n + rng.uniform(-0.3, 0.3)
        l = r * rng.uniform(0.75, 1.1)
        ini = (x, y + int(h * rng.uniform(0.45, 0.8)), z)
        fin = (x + math.cos(a) * l, y + h * rng.uniform(0.75, 1.02), z + math.sin(a) * l)
        rama(L, ini, fin, mad)
        puntas.append(tuple(round(v) for v in fin))
    for i, p in enumerate(puntas):
        q = r * (0.62 if i else 0.8)
        copa(L, p[0], p[1] + 1, p[2], q + 0.6, max(1.8, q * 0.62), q + 0.6, hojas, rng)
    if faroles:
        for p in puntas[1:1 + faroles]:
            for j in range(p[1], y, -1):
                if L.libre(p[0], j, p[2]):
                    L.pon(p[0], j, p[2], "iron_chain[axis=y]")
                    L.pon(p[0], j - 1, p[2], "lantern[hanging=true]")
                    break
    if tipo == "cerezo":
        for _ in range(int(r * r * 3)):
            a, l = rng.random() * math.tau, r * 1.7 * math.sqrt(rng.random())
            px, pz = round(x + math.cos(a) * l), round(z + math.sin(a) * l)
            for j in range(y + 2, y - 3, -1):
                if L.ver(px, j, pz) == "grass_block" and L.libre(px, j + 1, pz):
                    L.pon(px, j + 1, pz, f"pink_petals[flower_amount={rng.randint(1, 4)},facing=north]")
                    break


def abeto(L, x, y, z, h, rng):
    for j in range(-2, h):
        L.pon(x, y + j, z, "spruce_log[axis=y]")
    r0 = h * 0.3
    for j in range(2, h + 2):
        q = (h + 1 - j) / (h - 1)
        r = r0 * q * (1.0 if j % 2 else 0.62) + 0.4
        for i in range(-int(r) - 1, int(r) + 2):
            for k in range(-int(r) - 1, int(r) + 2):
                if i * i + k * k <= r * r + rng.random() * 0.8:
                    L.si_libre(x + i, y + j, z + k, "spruce_leaves[persistent=true]")
    L.si_libre(x, y + h + 2, z, "spruce_leaves[persistent=true]")


def chopo(L, x, y, z, h, rng, tipo="otono"):
    hojas = lambda: mezcla(rng, HOJAS[tipo]) + "[persistent=true]"
    for j in range(-1, h - 1):
        L.pon(x, y + j, z, f"{MADERA[tipo]}_log[axis=y]")
    for j in range(2, h + 2):
        q = (j - 2) / (h - 1)
        r = 0.5 + 1.7 * math.sin(math.pi * min(1, q * 0.92 + 0.08)) ** 0.7
        for i in range(-2, 3):
            for k in range(-2, 3):
                if i * i + k * k <= r * r + rng.random() * 0.4:
                    L.si_libre(x + i, y + j, z + k, hojas())


def roca(L, x, y, z, r, rng, musgo=True):
    for i in range(-int(r) - 1, int(r) + 2):
        for j in range(-int(r) - 1, int(r) + 2):
            for k in range(-int(r) - 1, int(r) + 2):
                q = (i / r) ** 2 + (j / (r * 0.75)) ** 2 + (k / r) ** 2
                if q <= 1 - rng.random() * 0.25:
                    b = mezcla(rng, [("stone", 4), ("andesite", 4), ("cobblestone", 2), ("mossy_cobblestone", 2 if musgo else 0), ("tuff", 2)])
                    L.pon(x + i, y + j, z + k, b)


# --- Mobiliario ------------------------------------------------------------------------------------
def farola(L, x, y, z, rng=None, brazo=None):
    """y = bloque sobre el suelo."""
    L.pon(x, y, z, "polished_deepslate_wall")
    for j in (1, 2, 3):
        L.pon(x, y + j, z, "dark_oak_fence")
    if brazo:
        dx, dz = DIRS[brazo]
        L.pon(x, y + 4, z, "dark_oak_fence")
        L.pon(x + dx, y + 4, z + dz, "dark_oak_fence")
        L.pon(x + dx, y + 3, z + dz, "lantern[hanging=true]")
        L.pon(x, y + 5, z, "dark_oak_slab[type=bottom]")
        L.pon(x + dx, y + 5, z + dz, "dark_oak_slab[type=bottom]")
    else:
        L.pon(x, y + 4, z, "lantern[hanging=false]")
        L.pon(x, y + 5, z, "dark_oak_slab[type=bottom]") if False else None


def banco(L, x, y, z, giro):
    M = Marco(L, x, y, z, giro)
    for i in range(3):
        M.pon(i, 0, 0, "spruce_stairs[facing=south,half=bottom,shape=straight]")
    M.pon(-1, 0, 0, "spruce_trapdoor[facing=west,half=bottom,open=true]")
    M.pon(3, 0, 0, "spruce_trapdoor[facing=east,half=bottom,open=true]")


def puesto(L, x, y, z, giro, color, genero, rng):
    """Puesto de mercado de 5x4 que mira al norte local."""
    M = Marco(L, x, y, z, giro)
    for i in (0, 4):
        for k in (0, 3):
            for j in range(0, 3 if k == 0 else 4):
                M.pon(i, j, k, "spruce_fence")
    for i in range(-1, 6):
        c = color if i % 2 else "white"
        M.pon(i, 3, -1, f"{c}_wool_slab[type=bottom]")
        M.pon(i, 3, 0, f"{c}_wool_stairs[facing=south,half=bottom,shape=straight]")
        M.pon(i, 4, 1, f"{c}_wool_stairs[facing=south,half=bottom,shape=straight]")
        M.pon(i, 4, 2, f"{c}_wool")
        M.pon(i, 4, 3, f"{c}_wool_stairs[facing=north,half=bottom,shape=straight]")
    for i in range(1, 4):
        M.pon(i, 0, 0, "barrel[facing=north]" if i != 2 else "spruce_planks")
        M.pon(i, 1, 0, genero[(i - 1) % len(genero)])
    M.pon(1, 0, 3, "barrel[facing=up]")
    M.pon(3, 0, 3, "composter[level=6]")
    M.pon(3, 1, 3, rng.choice(["potted_cornflower", "potted_oxeye_daisy"]))
    M.pon(2, 3, 2, "lantern[hanging=true]")


def globo(L, x, y, z, r, colores, rng):
    """Globo aerostático: gajos de lana y cesta colgada. y = centro de la esfera."""
    for i in range(-r - 1, r + 2):
        for j in range(-r - 6, r + 2):
            for k in range(-r - 1, r + 2):
                if j >= -r * 0.35:
                    q = math.sqrt(i * i + (j * 0.95) ** 2 + k * k)
                    dentro = r - 1.3 < q <= r + 0.2
                else:
                    t = (-r * 0.35 - j) / (r * 0.95)
                    rr = r * 0.94 * (1 - t) ** 0.75 + 2 * t if t <= 1 else 0
                    dentro = t <= 1 and rr - 1.4 < math.hypot(i, k) <= rr + 0.2
                if dentro:
                    g = int((math.atan2(k + 0.01, i + 0.01) + math.pi) / math.tau * 12) % len(colores)
                    franja = -0.12 * r < j < 0.12 * r
                    L.pon(x + i, y + j, z + k, "yellow_wool" if franja else colores[g] + "_wool")
    b = y - r - 9
    for i in (-2, 2):
        for k in (-2, 2):
            for j in range(b + 2, y - r - 2):
                L.pon(x + i, j, z + k, "iron_chain[axis=y]")
    for i in range(-2, 3):
        for k in range(-2, 3):
            L.pon(x + i, b, z + k, "spruce_planks")
            if abs(i) == 2 or abs(k) == 2:
                L.pon(x + i, b + 1, z + k, "spruce_planks" if abs(i) == 2 and abs(k) == 2 else "spruce_trapdoor[facing=north,half=bottom,open=false]" if False else "stripped_spruce_wood[axis=x]")
                if (i + k) % 2 == 0:
                    L.pon(x + i, b, z + k, "stripped_spruce_wood[axis=x]")
    L.pon(x, y - r - 5, z, "campfire[facing=north,lit=true]")
    L.pon(x, y - r - 6, z, "iron_bars")


def molino(L, x, y, z, rng):
    """Torre del molino; las aspas las pone y gira el servidor. Devuelve el centro del eje (cara norte)."""
    for j in range(-6, 17):
        r = 4.6 - max(0, j) * 0.095
        for i in range(-5, 6):
            for k in range(-5, 6):
                q = math.hypot(i, k)
                if q <= r:
                    if q > r - 1.15 or j <= 0:
                        b = mezcla(rng, PIEDRA) if j < 5 else mezcla(rng, [("calcite", 6), ("diorite", 1)])
                        if j in (5, 11):
                            b = "stripped_dark_oak_wood[axis=x]"
                        L.pon(x + i, y + j, z + k, b)
                    else:
                        L.pon(x + i, y + j, z + k, "spruce_planks" if j in (5, 11) else "air")
    for j in range(17, 23):
        r = 4.6 - (j - 17) * 0.85
        for i in range(-5, 6):
            for k in range(-5, 6):
                if math.hypot(i, k) <= r:
                    L.pon(x + i, y + j, z + k, mezcla(rng, [("light_blue_concrete", 4), ("cyan_concrete", 1)]))
    L.pon(x, y + 23, z, "lightning_rod[facing=up]")
    for j in (7, 8, 13, 14):
        for i, k in ((4, 0), (-4, 0), (0, 4)):
            for a in range(5, 1, -1):
                b = (x + (a if i > 0 else -a if i < 0 else 0), y + j, z + (a if k else 0))
                if not L.libre(*b):
                    L.pon(*b, "glass_pane")
                    break
    for j in (1, 2):
        L.pon(x, y + j, z - 4, "air")
        L.pon(x, y + j, z - 5, "air")
    L.pon(x, y + 1, z - 4, "dark_oak_door[facing=south,half=lower,hinge=left,open=false]")
    L.pon(x, y + 2, z - 4, "dark_oak_door[facing=south,half=upper,hinge=left,open=false]")
    for k in (-4, -5):
        L.pon(x, y + 14, z + k, "dark_oak_log[axis=z]")
    return x + 0.5, y + 14.5, z - 5.6


def torre_reloj(L, x, y, z, rng):
    """Torre alta con reloj y chapitel azul; esquina en (x, z), 7x7."""
    w = 7
    for j in range(-6, 30):
        for i in range(w):
            for k in range(w):
                orilla = i in (0, w - 1) or k in (0, w - 1)
                esq = i in (0, w - 1) and k in (0, w - 1)
                if not orilla:
                    L.pon(x + i, y + j, z + k, "spruce_planks" if j in (0, 20) else "air" if j > 0 else "stone")
                    continue
                if j < 8:
                    b = mezcla(rng, PIEDRA)
                elif esq:
                    b = "stone_bricks"
                else:
                    b = mezcla(rng, [("calcite", 6), ("diorite", 1), ("polished_diorite", 1)])
                if j in (8, 19, 29):
                    b = "polished_deepslate"
                L.pon(x + i, y + j, z + k, b)
        if j in (9, 20, 29):
            for i in range(-1, w + 1):
                for k in range(-1, w + 1):
                    if i in (-1, w) or k in (-1, w):
                        L.pon(x + i, y + j, z + k, "stone_brick_slab[type=top]")
    for c, (ax, az, ux, uz) in enumerate(((0, -1, 1, 0), (0, w, 1, 0), (-1, 0, 0, 1), (w, 0, 0, 1))):
        for a in range(1, 6):
            for j in range(22, 27):
                r = math.hypot(a - 3, j - 24)
                px, pz = x + ax + ux * a, z + az + uz * a
                if r < 2.9:
                    b = "gold_block" if r > 1.9 else "white_concrete"
                    if (a, j) in ((3, 24), (3, 25), (4, 24)):
                        b = "black_concrete"
                    L.pon(px, j + y, pz, b)
        for j in (12, 13, 15, 16):
            L.pon(x + (3 if ux else (0 if ax < 0 else w - 1)), y + j, z + (3 if uz else (0 if az < 0 else w - 1)), "light_blue_stained_glass_pane")
    # Campanario abierto.
    for j in range(30, 34):
        for i in range(w):
            for k in range(w):
                esq = i in (0, w - 1) and k in (0, w - 1)
                L.pon(x + i, y + j, z + k, "stripped_dark_oak_log[axis=y]" if esq else "air")
    L.pon(x + 3, y + 33, z + 3, "bell[attachment=ceiling,facing=north]")
    n = 0
    j = 34
    while n <= 4:
        a, b = -1 + n, w - n
        for rep in range(1 if n < 1 else 2 if n < 3 else 3):
            for i in range(a, b + 1):
                for k in range(a, b + 1):
                    if i in (a, b) or k in (a, b) or rep == 0 and n == 0:
                        L.pon(x + i, y + j, z + k, mezcla(rng, [("light_blue_concrete", 5), ("cyan_concrete", 2)]))
            j += 1
        n += 1
    L.pon(x + 3, y + j - 1, z + 3, "gold_block")
    L.pon(x + 3, y + j, z + 3, "gold_block")
    L.pon(x + 3, y + j + 1, z + 3, "lightning_rod[facing=up]")
    for i in (3,):
        L.pon(x + i, y + 1, z, "dark_oak_door[facing=south,half=lower,hinge=left,open=false]")
        L.pon(x + i, y + 2, z, "dark_oak_door[facing=south,half=upper,hinge=left,open=false]")


def barca(L, x, y, z, giro, color="light_blue"):
    """Barquita de vela de bloques; y = primer bloque sobre el agua."""
    M = Marco(L, x, y, z, giro)
    for k in range(-3, 4):
        a = 1 if abs(k) < 3 else 0
        for i in range(-a, a + 1):
            M.pon(i, -1, k, "spruce_planks")
        if a:
            M.pon(-2, 0, k, "dark_oak_slab[type=bottom]") if abs(k) < 2 else None
            M.pon(2, 0, k, "dark_oak_slab[type=bottom]") if abs(k) < 2 else None
            M.pon(-1, 0, k, "dark_oak_trapdoor[facing=east,half=bottom,open=true]") if abs(k) == 2 else None
            M.pon(1, 0, k, "dark_oak_trapdoor[facing=west,half=bottom,open=true]") if abs(k) == 2 else None
    for j in range(0, 7):
        M.pon(0, j, 0, "dark_oak_fence")
    for j in range(2, 7):
        for k in range(1, 7 - j):
            M.pon(0, j, k, f"{color if j % 2 else 'white'}_wool")
    M.pon(0, 0, 2, "barrel[facing=up]")
    M.pon(0, 1, 2, "lantern[hanging=false]")
