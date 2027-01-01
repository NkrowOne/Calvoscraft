# Fragmento de ciudad.py: la ladera sur de «Calvos.gg». Tapa el revés del rótulo sin que, desde la plaza, cambie nada.
def despejar_ladera(x0, z0, x1, z1):
    """Quita los árboles y las flores de antes, y aparta la zona para que nadie más plante en ella."""
    quedan_ = []
    for pie_, bl in L.arboles:
        if x0 <= pie_[0] <= x1 and z0 <= pie_[2] <= z1:
            for c, m in bl.items():
                if L.ver(*c) == m:
                    L.pon(*c, "air")
        else:
            quedan_.append((pie_, bl))
    L.arboles[:] = quedan_
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in (s(x, z) + 1, s(x, z) + 2):
                if L.ver(x, y, z).split("[")[0] in ("short_grass", "tall_grass", "fern", "bush", "firefly_bush", "flowering_azalea", "azalea", "poppy", "pink_petals", "leaf_litter", *pz.FLORES):
                    L.pon(x, y, z, "air")
            if z < 135 and abs(x) > 14:
                ocupado[idx(x, z)] = True


despejar_ladera(-98, 103, 72, 137)

# --- La loma de delante de «.gg» ----------------------------------------------------------------------------------------
# Tapaba el pie de la última «g», que desde la avenida parecía una «r». Se rebaja hasta la línea de la vista y el roble que tenía encima pasa al pie de la cuesta.
rng_loma = random.Random(810702)


def mudar_arbol(de, a):
    """Lleva entero un árbol de un sitio a otro; los dos son el bloque (x, z) del tronco."""
    for n, (pie_, bl) in enumerate(L.arboles):
        if (pie_[0], pie_[2]) == de:
            d = (a[0] - de[0], s(*a) + 1 - pie_[1], a[1] - de[1])
            for c, m in bl.items():
                if L.ver(*c) == m:
                    L.pon(*c, "air")
            nuevo = {(c[0] + d[0], c[1] + d[1], c[2] + d[2]): m for c, m in bl.items()}
            for c, m in nuevo.items():
                L.si_libre(*c, m)
            L.arboles[n] = ((a[0], s(*a) + 1, a[1]), nuevo)
            return
    raise ValueError(f"no hay ningún árbol en {de}")


mudar_arbol((-81, 92), (-85, 80))
for x in range(-96, -61):
    for z in range(82, CZ):
        tope, alto_ = min(CS, int(P + 1.6 + 17.4 * (z - 40) / 60 - 1.4)), s(x, z)
        ocupado[idx(x, z)] = True
        if alto_ <= tope:
            continue
        cesped = L.ver(x, alto_, z)
        for y in range(tope + 1, alto_ + 4):
            if not L.ver(x, y, z).startswith(("white_concrete", "black_concrete")) and "leaves" not in L.ver(x, y, z):
                L.pon(x, y, z, "air")
        L.pon(x, tope, z, cesped if cesped in ("moss_block", "grass_block") else "grass_block")
        SUELO[idx(x, z)] = tope
        t = rng_loma.random()
        if t < 0.42:
            L.si_libre(x, tope + 1, z, "short_grass" if t < 0.24 else "oxeye_daisy" if t < 0.3 else "azure_bluet" if t < 0.35 else "allium" if t < 0.39 else "cornflower")


# --- El pueblo de la ladera ---------------------------------------------------------------------------------------------
# Detrás de «Calvos.gg», por el sur: tres calles escalonadas de casas encaladas que tapan el revés del rótulo. Por encima no asoma nada que se vea desde la plaza.
CAL = [("calcite", 1)]
MUROS_L = [[("smooth_quartz", 1)], [("white_concrete", 1)], [("smooth_quartz", 1)], [("white_concrete", 1)], [("smooth_sandstone", 1)], [("calcite", 1)], [("white_terracotta", 1)]]
ZOCALOS = [None, "blue_concrete", None, "terracotta", "light_blue_concrete", None, "yellow_terracotta"]
TEJAS_L = ["brick", "waxed_cut_copper", "brick"]
MADERAS_L = ["warped", "spruce", "dark_oak", "warped", "mangrove"]
FLOR_L = ["flowering_azalea_leaves[persistent=true]", "cherry_leaves[persistent=true]", "azalea_leaves[persistent=true]"]
CASAS_L = []
HUECOS = {5: (1, 3), 6: (1, 4), 7: (1, 3, 5), 8: (1, 4, 6), 9: (1, 4, 7), 10: (1, 4, 8), 11: (1, 3, 5, 7, 9)}


def casa_blanca(x0, zf, y, w, d, pisos, techo, muro, zoc, mad, teja, puerta=True):
    """Fachada al sur en zf; y es el primer bloque de aire."""
    CASAS_L.append((x0, x0 + w - 1, zf - d + 1, zf, y, pisos))
    x1, z0, alto = x0 + w - 1, zf - d + 1, y + 4 * pisos
    m = lambda: pz.mezcla(rng, muro)
    contras = rng.random() < 0.6
    for x in range(x0, x1 + 1):
        for z in range(z0, zf + 1):
            borde = x in (x0, x1) or z in (z0, zf)
            for yy in range(min(s(x, z), y) - 1, y):
                L.pon(x, yy, z, "stone_bricks" if yy < y - 1 or borde else "terracotta")
            for yy in range(y, alto + 9):
                j = yy - y
                L.pon(x, yy, z, "air" if yy >= alto else (zoc if j == 0 and zoc else m()) if borde else f"{mad}_planks" if j % 4 == 3 else "air")
    huecos = HUECOS[w]
    hp = huecos[len(huecos) // 2] if len(huecos) % 2 else huecos[0]
    for p in range(pisos):
        b = y + 4 * p
        for i in huecos:
            x = x0 + i
            if p == 0 and i == hp and puerta:
                L.pon(x, b, zf, f"{mad}_door[facing=north,half=lower,hinge=left,open=false]")
                L.pon(x, b + 1, zf, f"{mad}_door[facing=north,half=upper,hinge=left,open=false]")
                L.pon(x, b + 2, zf, f"stripped_{mad}_{'stem' if mad == 'warped' else 'log'}[axis=x]")
                continue
            balcon = p and (i == hp or rng.random() < 0.22)
            for j in (0, 1, 2) if balcon else (1, 2):
                L.pon(x, b + j, zf, "glass_pane")
            if balcon:
                for i2 in (-1, 0, 1):
                    L.pon(x + i2, b - 1, zf + 1, f"{mad}_slab[type=top]")
                    L.pon(x + i2, b, zf + 1, "iron_bars" if i2 == 0 or rng.random() < 0.6 else rng.choice(FLOR_L))
                if rng.random() < 0.5:
                    L.si_libre(x + rng.choice((-1, 1)), b - 2, zf + 1, "lantern[hanging=true]")
            else:
                for i2, f in ((-1, 0), (1, 0)):
                    if contras and x0 <= x + i2 <= x1:
                        for j in (1, 2):
                            L.si_libre(x + i2, b + j, zf + 1, f"{mad}_trapdoor[facing=south,half=bottom,open=true,powered=false,waterlogged=false]")
                if p and rng.random() < 0.65:
                    L.si_libre(x, b, zf + 1, rng.choice(FLOR_L))
        for z in range(z0 + 2, zf, 3):  # a los lados, ventanas pequeñas
            for x in (x0, x1):
                L.pon(x, b + 2, z, "glass_pane")
        for x, z in ((x0 + w // 2, z0 + d // 2),):
            L.pon(x, b + 2, z, "lantern[hanging=true]")
            L.si_libre(x - 1, b + 1, z, "light[level=14]")
        if p % 2 == 0:
            L.si_libre(x0 + 1, b, z0 + 1, rng.choice(["barrel[facing=up,open=false]", "bookshelf", "crafting_table", "loom[facing=south]"]))
            L.si_libre(x1 - 1, b, z0 + 1, rng.choice(["potted_fern", "barrel[facing=up,open=false]", "potted_cornflower"]))
    e = lambda mira, media="bottom": f"{teja}_stairs[facing={mira},half={media},shape=straight]"
    macizo_t = {"brick": "bricks"}.get(teja, teja)
    if techo == "x":  # la cumbrera, a lo largo de la calle
        n = (d + 2) // 2
        for k in range(n):
            for x in range(x0, x1 + 1):
                L.pon(x, alto + k, zf + 1 - k, e("north"))
                L.pon(x, alto + k, z0 - 1 + k, e("south"))
                for z in range(z0 + k, zf - k + 1):
                    L.pon(x, alto + k, z, m() if x in (x0, x1) else f"{mad}_planks" if k == 0 else "air")
        if (d + 2) % 2:
            for x in range(x0, x1 + 1):
                L.pon(x, alto + n - 1, zf + 1 - n, macizo_t)
                L.pon(x, alto + n, zf + 1 - n, f"{teja}_slab[type=bottom]")
    elif techo == "z":  # el hastial, a la calle
        n = w // 2
        for k in range(n + w % 2):
            for z in range(z0, zf + 2):
                a, b2 = x0 + k, x1 - k
                if a == b2:
                    L.pon(a, alto + k - 1, z, macizo_t) if z <= zf else None
                    L.pon(a, alto + k, z, f"{teja}_slab[type=bottom]")
                    continue
                L.pon(a, alto + k, z, e("east"))
                L.pon(b2, alto + k, z, e("west"))
                if z in (z0, zf):
                    for x in range(a + 1, b2):
                        L.pon(x, alto + k, z, m())
                elif z < zf and k == 0:
                    for x in range(a + 1, b2):
                        L.pon(x, alto, z, f"{mad}_planks")
        if w >= 7:
            L.pon(x0 + w // 2, alto + 1, zf, "glass_pane")
    else:  # azotea, con pretil, macetas y a veces una parra
        for x in range(x0, x1 + 1):
            for z in range(z0, zf + 1):
                borde = x in (x0, x1) or z in (z0, zf)
                L.pon(x, alto - 1, z, m() if borde else "terracotta")
                if borde:
                    L.pon(x, alto, z, m())
        for x in range(x0, x1 + 1):
            for z in (z0, zf):
                if (x - x0) % 3 != 1:
                    L.pon(x, alto + 1, z, "smooth_quartz_slab[type=bottom]")
        for x in (x0 + 1, x1 - 1):
            L.pon(x, alto, zf - 1, rng.choice(FLOR_L))
        if rng.random() < 0.7:
            for x in (x0 + 1, x1 - 1):
                for yy in (0, 1, 2):
                    L.pon(x, alto + yy, z0 + 1, "spruce_fence")
                    L.pon(x, alto + yy, z0 + 3, "spruce_fence")
            for x in range(x0 + 1, x1):
                for z in range(z0 + 1, z0 + 4):
                    L.pon(x, alto + 3, z, "oak_leaves[persistent=true]" if rng.random() < 0.7 else "flowering_azalea_leaves[persistent=true]")
    if techo in "xz" and rng.random() < 0.6:  # chimenea encalada
        x, z = (x0 + 1 + rng.randrange(max(1, w - 2)), z0 + 2) if techo == "x" else (x0 + 1, z0 + 2)
        for yy in range(alto, alto + (d + 2) // 2 + 1 if techo == "x" else alto + 4):
            L.pon(x, yy, z, "calcite")
        L.pon(x, yy + 1, z, "brick_slab[type=bottom]")
    if rng.random() < 0.45:  # una buganvilla que trepa por una esquina
        x, tope = rng.choice((x0, x1)), rng.randint(3, 4 * pisos - 1)
        for yy in range(y, y + tope):
            if rng.random() < 0.8:
                L.si_libre(x, yy, zf + 1, "cherry_leaves[persistent=true]" if rng.random() < 0.75 else "azalea_leaves[persistent=true]")
    return alto


def bajar_planta(x0, x1, z0, zf, y, pisos):
    """Quita la última planta: el tejado o la azotea bajan cuatro bloques con lo que llevan encima. Se hace después para no cambiar el azar de las demás casas."""
    quita, sube = y + 4 * (pisos - 1) - 1, y + 4 * pisos - 1
    for x in range(x0, x1 + 1):
        for z in range(z0 - 1, zf + 2):
            for j in range(13):
                L.pon(x, quita + j, z, L.ver(x, sube + j, z))
            for j in range(13, 17):
                L.pon(x, quita + j, z, "air")


def cipres(x, y, z, h):
    for j in range(-2, h - 1):
        L.pon(x, y + j, z, "spruce_log[axis=y]")
    for j in range(1, h + 1):
        r = 1.35 * math.sin(math.pi * min(1, (j / h) ** 0.75 * 0.95 + 0.05)) ** 0.6 + 0.2
        for i in (-1, 0, 1):
            for k in (-1, 0, 1):
                if math.hypot(i, k) <= r:
                    L.si_libre(x + i, y + j, z + k, "spruce_leaves[persistent=true]")


SUELO_L = [("smooth_stone", 4), ("polished_andesite", 4), ("stone_bricks", 3), ("andesite", 1)]
PIEDRA_L = [("stone_bricks", 6), ("andesite", 3), ("cobblestone", 3), ("mossy_stone_bricks", 2), ("mossy_cobblestone", 1)]


def bancal(x0, x1, z0, z1, y):
    """Rellena la ladera hasta y - 1 y la pavimenta."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for yy in range(min(s(x, z), y) - 1, y):
                L.pon(x, yy, z, pz.mezcla(rng, SUELO_L if yy == y - 1 else PIEDRA_L))
            for yy in range(y, y + 6):
                L.pon(x, yy, z, "air")


def pretil(x0, x1, z, y):
    """Muro bajo encalado, con macetas y faroles."""
    for x in range(x0, x1 + 1):
        L.pon(x, y, z, "calcite")
        L.pon(x, y + 1, z, "lantern[hanging=false]" if (x - x0) % 9 == 4 else rng.choice(FLOR_L) if (x - x0) % 9 in (0, 8) else "smooth_quartz_slab[type=bottom]")


def fila_casas(x, fin, zf, y, d, pisos, techos=("x", "z", "x", "a"), ultima=[None]):
    while fin - x + 1 >= 5:
        w = rng.choice((6, 7, 7, 8, 9))
        if fin - x + 1 - w < 5:
            w = min(11, fin - x + 1)
            if w > 9:
                w = 5 if w == 10 else 6
        while True:
            muro, zoc, mad, teja, techo = rng.choice(MUROS_L), rng.choice(ZOCALOS), rng.choice(MADERAS_L), rng.choice(TEJAS_L), rng.choice(techos)
            if (id(muro), mad) != ultima[0] and (not ultima[0] or ultima[0][0] != id(muro)):
                break
        ultima[0] = (id(muro), mad)
        casa_blanca(x, zf, y, w, d, pisos(x + w // 2, techo), techo, muro, zoc, mad, teja)
        x += w
    return x


def iglesia(cx, zf, y):
    """Encalada, con la portada al sur, la cúpula de azulejo azul y el campanario al este, detrás de la «l»."""
    z0, M, S = zf - 8, "smooth_quartz", "smooth_sandstone"
    for x in range(-6, 7):
        for z in range(z0, zf + 1):
            borde = abs(x) == 6 or z in (z0, zf)
            for yy in range(y, y + 22):
                j = yy - y
                L.pon(cx + x, yy, z, "air" if j > 11 else S if j == 11 or borde and (abs(x) == 6 and z in (z0, zf) or j == 0) else M if borde else "air")
            L.pon(cx + x, y - 1, z, "polished_andesite" if abs(x) == 1 else "smooth_quartz" if x == 0 else "smooth_stone")
    # Portada: pilastras, puerta en arco, rosetón y remate curvo con espadaña.
    for x in (-6, -3, 3, 6):
        for j in range(12):
            L.pon(cx + x, y + j, zf + 1, S if j in (0, 11) else M)
    for x in range(-6, 7):
        L.pon(cx + x, y + 12, zf + 1, "smooth_sandstone_slab[type=bottom]")
        L.pon(cx + x, y + 11, zf + 1, S)
        L.pon(cx + x, y + 6, zf + 1, "smooth_sandstone_slab[type=top]")
    for j in range(5):
        for x in (-1, 0, 1):
            if j < 4 or x == 0:
                L.pon(cx + x, y + j, zf, "air")
        for x in (-2, 2):
            L.pon(cx + x, y + j, zf, S)
    for x, f in ((-1, "west"), (1, "east")):
        L.pon(cx + x, y + 4, zf, f"smooth_sandstone_stairs[facing={f},half=top,shape=straight]")
    L.pon(cx, y + 5, zf, "chiseled_sandstone")
    for x in range(-2, 3):
        for j in range(7, 12):
            q = math.hypot(x, j - 9)
            if q < 2.5:
                L.pon(cx + x, y + j, zf, S if q > 1.7 else "blue_stained_glass" if q > 0.9 else "yellow_stained_glass")
                L.pon(cx + x, y + j, zf + 1, "air") if abs(x) < 3 and j < 11 else None
    for j, w in ((12, 5), (13, 4), (14, 3), (15, 2), (16, 2), (17, 2), (18, 1)):
        for x in range(-w, w + 1):
            hueco = j in (14, 15, 16) and x == 0
            if hueco:
                continue
            L.pon(cx + x, y + j, zf, M)
            L.pon(cx + x, y + j, zf - 1, M) if j < 14 else None
        for x, f in ((-w - 1, "east"), (w + 1, "west")):
            if j in (12, 13, 14, 17):
                L.pon(cx + x, y + j, zf, f"smooth_sandstone_stairs[facing={f},half=bottom,shape=straight]")
    L.pon(cx, y + 16, zf, "bell[attachment=ceiling,facing=north,powered=false]")
    L.pon(cx, y + 19, zf, "smooth_sandstone")
    L.pon(cx, y + 20, zf, "waxed_lightning_rod[facing=up,powered=false,waterlogged=false]")
    # Cúpula.
    zc = zf - 4
    for j in range(12, 22):
        for i in range(-5, 6):
            for k in range(-4, 5):
                q = math.hypot(i, k)
                if j < 15:
                    if q <= 4.3:
                        L.pon(cx + i, y + j, zc + k, ("light_blue_stained_glass" if j == 13 and (i + k) % 2 == 0 else M) if q > 3.3 else "air")
                else:
                    r = math.hypot(q, (j - 14.6) * 0.95)
                    if r <= 4.4:
                        L.pon(cx + i, y + j, zc + k, ("light_blue_concrete" if min(abs(i), abs(k)) == 0 or abs(i) == abs(k) else "blue_concrete") if r > 3.3 else "air")
    for j, b in ((19, "smooth_quartz"), (20, "smooth_quartz"), (21, "gold_block")):
        L.pon(cx, y + j, zc, b)
    for x in (-4, -3, 3, 4):  # bancos
        for z in (zf - 2, zf - 4, zf - 6):
            L.pon(cx + x, y, z, "spruce_stairs[facing=south,half=bottom,shape=straight]")
    for x in (-1, 0, 1):
        L.pon(cx + x, y, z0 + 1, "smooth_quartz")
        L.pon(cx + x, y + 1, z0 + 1, "candle[candles=3,lit=true]" if x else "potted_white_tulip")
    for j in (2, 7):
        for i in (-3, 3):
            L.si_libre(cx + i, y + j, zc, "light[level=15]")
    for i in (-5, 0, 5):  # de noche, la fachada iluminada
        for j in (5, 12, 17):
            L.si_libre(cx + i, y + j, zf + 3, "light[level=15]")


def campanario(x0, zf, y, w=9, alto=17):
    """El de la iglesia: justo detrás de la «l», para que desde la plaza no se vea."""
    x1, z0, M, S = x0 + w - 1, zf - w + 1, "smooth_quartz", "smooth_sandstone"
    cx, cz = x0 + w // 2, zf - w // 2
    for x in range(x0, x1 + 1):
        for z in range(z0, zf + 1):
            i, k = abs(x - cx), abs(z - cz)
            m_ = max(i, k)
            for j in range(0, 30):
                if j < alto:
                    b = "air" if m_ < 4 else S if j in (0, alto // 2, alto - 1) or i == k == 4 else M
                elif j < alto + 7:
                    # Cuerpo de campanas: dos arcos por cara.
                    n = min(i, k)
                    arco_ = n in (1, 2) and j < alto + 5 and not (j == alto and n == 0)
                    b = "air" if m_ < 4 or arco_ and j > alto else S if j == alto + 6 or i == k == 4 else M
                else:
                    b = "air"
                L.pon(x, y + j, z, b)
            if m_ < 4:
                L.pon(x, y + alto, z, S)
    for t in (-3, -2, -1, 1, 2, 3):
        for x, z in ((cx + t, cz + 4), (cx + t, cz - 4), (cx + 4, cz + t), (cx - 4, cz + t)):
            if abs(t) < 3:
                f = {(True, True): "east", (True, False): "west"}.get((x != cx + 4 and x != cx - 4, t > 0)) if z in (cz + 4, cz - 4) else ("south" if t > 0 else "north")
                L.pon(x, y + alto + 5, z, f"smooth_quartz_stairs[facing={f},half=top,shape=straight]") if abs(t) == 2 else None
    for z in (zf, z0):
        for j in (2, 3, 4, alto - 5, alto - 4, alto - 3):
            L.pon(cx, y + j, z, "light_blue_stained_glass_pane")
    L.pon(cx, y + alto + 6, cz, S)
    L.pon(cx, y + alto + 5, cz, "bell[attachment=ceiling,facing=north,powered=false]")
    for i in (-2, 2):
        L.si_libre(cx + i, y + alto + 3, cz, "light[level=15]")
    for j in (4, alto - 6, alto + 1):
        L.si_libre(cx, y + j, zf + 3, "light[level=15]")
    for j, r in enumerate((4.4, 3.6, 2.5, 1.2)):
        for i in range(-4, 5):
            for k in range(-4, 5):
                if max(abs(i), abs(k)) <= r:
                    L.pon(cx + i, y + alto + 7 + j, cz + k, "light_blue_concrete" if abs(i) == abs(k) or min(abs(i), abs(k)) == 0 else "blue_concrete")


def torreon(cx, cz, y, alto):
    """Remate de piedra en la punta del pueblo. Se entra desde la calle y se sube por dentro hasta las almenas."""
    for i in range(-5, 6):
        for k in range(-5, 6):
            q = math.hypot(i, k)
            if q > 5.3:
                continue
            for yy in range(s(cx + i, cz + k) - 1, y):
                L.pon(cx + i, yy, cz + k, pz.mezcla(rng, PIEDRA_L))
            for j in range(alto + 3):
                almena = j == alto + 1 and int((math.atan2(k, i) + math.pi) / math.tau * 16) % 2
                b = ("air" if q < 4.1 else "smooth_sandstone" if j in (alto - 1,) else pz.mezcla(rng, PIEDRA_L)) if j < alto else "stone_bricks" if j == alto and q > 4.1 or almena and q > 4.1 else "air"
                L.pon(cx + i, y + j, cz + k, b)
            if q < 4.1:
                L.pon(cx + i, y + alto - 1, cz + k, "spruce_planks")
    for j in (5, 6, 11, 12):
        for i, k in ((0, 5), (-5, 0), (3, 4), (-3, 4)):
            L.pon(cx + i, y + j, cz + k, "iron_bars")
    for i, k in ((3, 2), (4, 2), (5, 2)):
        for j in (0, 1):
            L.pon(cx + i, y + j, cz + k, "air")
    L.pon(cx + 4, y + 2, cz + 2, "smooth_sandstone")
    for j in range(alto):
        L.pon(cx, y + j, cz - 4, "ladder[facing=south]")
    L.pon(cx, y + alto - 2, cz, "lantern[hanging=true]")
    L.pon(cx - 2, y, cz + 2, "barrel[facing=up,open=false]")
    L.pon(cx - 3, y, cz + 1, "barrel[facing=up,open=false]")
    L.pon(cx - 2, y + 1, cz + 2, "lantern[hanging=false]")
    for i, k in ((3, 0), (-3, 0), (0, 3)):
        L.si_libre(cx + i, y + 7, cz + k, "light[level=13]")
        L.si_libre(cx + i, y + alto + 1, cz + k, "light[level=12]")


def escalinata(x0, x1, z_abajo, y_abajo, n, b="stone_brick", paso=-1):
    """Sube hacia el norte n peldaños; el primero, en z_abajo."""
    lleno_ = {"stone_brick": "stone_bricks", "smooth_quartz": "smooth_quartz", "andesite": "andesite"}[b]
    for t in range(n):
        for x in range(x0, x1 + 1):
            z, y = z_abajo - t, y_abajo + t
            for yy in range(s(x, z) - 1, y):
                L.pon(x, yy, z, "stone_bricks")
            L.pon(x, y, z, f"{b}_stairs[facing=north,half=bottom,shape=straight]")
            for yy in range(y + 1, y + 5):
                L.pon(x, yy, z, "air")


def naranjo(x, y, z):
    """Naranjo de plaza, en su alcorque."""
    L.pon(x, y - 1, z, "rooted_dirt")
    for j in range(3):
        L.pon(x, y + j, z, "oak_log[axis=y]")
    pz.copa(L, x, y + 4, z, 2.2, 1.7, 2.2, lambda: "azalea_leaves[persistent=true]" if rng.random() < 0.85 else "orange_poplar_leaves[persistent=true]", rng, 0.05)


def muro_visto(x0, x1, z, y0, y1):
    """La cara de un bancal: hornacinas en arco cada siete bloques y plantas que cuelgan del pretil."""
    for x in range(x0, x1 + 1):
        t = (x - x0) % 8
        for y in range(y0, y1):
            if t in (2, 3, 4) and y < y0 + (5 if t == 3 else 4):
                L.pon(x, y, z, "air")
                L.pon(x, y, z - 1, "mossy_stone_bricks" if rng.random() < 0.5 else "stone_bricks")
        if t == 3:
            L.pon(x, y0 + 4, z, "lantern[hanging=true]")
            L.pon(x, y0, z, rng.choice(FLOR_L))
        if t in (0, 1, 5, 6, 7) and rng.random() < 0.55:
            for j in range(1, rng.randint(2, 4)):
                L.si_libre(x, y1 - j + 1, z + 1, rng.choice(FLOR_L + ["azalea_leaves[persistent=true]"]))


Y3, Y2, Y1 = 99, 91, 83
azar_desde(810700)
rng_seto = random.Random(810701)
# Calle alta: casas a los dos lados de la iglesia.
bancal(-92, 66, 103, 114, Y3)
pretil(-92, 66, 114, Y3)
fila_casas(-87, -7, 110, Y3, 7, lambda x, t: 5 if t == "a" else 4)
fila_casas(7, 13, 110, Y3, 7, lambda x, t: 4)
fila_casas(23, 65, 110, Y3, 7, lambda x, t: 5 if x > 43 or t == "a" else 4)
# Una planta menos las más altas: desde la plaza asomaban por encima de las letras. Las de cuatro tapan el revés del rótulo.
for c in CASAS_L:
    if c[5] > 4:
        bajar_planta(*c)
# Lo que aún se veía junto a las letras: el muro del bancal, debajo del punto, y la pared de la última casa, entre la «C» y la Tierra.
for x in range(-64, -33):
    for y in range(CS, CS + 9):
        L.si_libre(x, y, CZ + 1, "moss_block")
for x in range(57, 70):
    for y in range(Y3, Y3 + 9 - abs(x - 62) // 3):
        L.si_libre(x, y, 103, rng_seto.choice(("oak_leaves", "azalea_leaves", "oak_leaves", "flowering_azalea_leaves")))
iglesia(0, 111, Y3)
campanario(14, 111, Y3, alto=13)
# El hueco entre las letras y las casas, macizo: con el fondo negro ya no se sale por ahí.
for x in range(-90, 58):
    for y in range(Y3, Y3 + 16):
        if L.ver(x, y, 104) != "air":
            L.si_libre(x, y, 103, "stone_bricks")
torreon(-93, 109, Y3, 16)
# Calle media, con una plaza en el centro.
bancal(-76, 60, 115, 124, Y2)
pretil(-76, 60, 124, Y2)
for a, b in ((-75, -48), (-44, -15), (16, 36), (40, 59)):
    fila_casas(a, b, 121, Y2, 7, lambda x, t: rng.choice((1, 2, 2)))
escalinata(-3, 3, 122, Y2, 8, "smooth_quartz")
for x in (-4, 4):
    for t in range(8):
        for yy in range(Y2, Y2 + t + 2):
            L.pon(x, yy, 122 - t, "smooth_quartz")
    L.pon(x, Y2 + 2, 122, "lantern[hanging=false]")
for x in range(-3, 4):
    L.pon(x, Y3, 114, "air")
    L.pon(x, Y3 + 1, 114, "air")
for a in (-47, 37):
    escalinata(a, a + 2, 122, Y2, 8)
    for x in range(a, a + 3):
        for yy in (Y3, Y3 + 1):
            L.pon(x, yy, 114, "air")
for sx in (-1, 1):
    for x, z in ((8, 118), (12, 122)):
        naranjo(sx * x, Y2, z)
    for x in (10, 11):
        L.pon(sx * x, Y2, 116, "spruce_stairs[facing=north,half=bottom,shape=straight]")
# Calle baja, a los dos lados del túnel.
for a, b, h in ((-58, -18, -38), (18, 50, 33)):
    bancal(a, b, 125, 134, Y1)
    pretil(a, b, 134, Y1)
    fila_casas(a + 1, h - 1, 130, Y1, 6, lambda x, t: rng.choice((1, 1, 2)))
    fila_casas(h + 3, b - 1, 130, Y1, 6, lambda x, t: rng.choice((1, 1, 2)))
    escalinata(h, h + 2, 131, Y1, 8)
    for x in range(h, h + 3):
        for yy in (Y2, Y2 + 1):
            L.pon(x, yy, 124, "air")
    muro_visto(a, b, 134, P + 1, Y1)
    # Subida desde el paseo, pegada al muro.
    sx = 1 if a > 0 else -1
    pie = 28
    for t in range(8):
        for z in (135, 136):
            x = sx * (pie - t)
            for yy in range(P, P + 1 + t):
                L.pon(x, yy, z, "stone_bricks")
            L.pon(x, P + 1 + t, z, f"stone_brick_stairs[facing={'west' if sx > 0 else 'east'},half=bottom,shape=straight]")
            for yy in range(P + 2 + t, P + 7 + t):
                L.pon(x, yy, z, "air")
    for t in (8, 9, 10):
        for z in (135, 136):
            x = sx * (pie - t)
            for yy in range(P, Y1):
                L.pon(x, yy, z, "stone_bricks" if yy < Y1 - 1 else "smooth_stone")
            for yy in (Y1, Y1 + 1):
                L.pon(x, yy, 134, "air")
        L.pon(sx * (pie - t), Y1, 136, "calcite")
    for z in (135, 136, 137):
        for x in (pie + 1, pie + 2):
            L.pon(sx * x, P, z, "smooth_stone")
            for yy in (P + 1, P + 2):
                L.pon(sx * x, yy, z, "air")
for x in (-17, 17):  # un hueco entre el bancal y el túnel
    for y in range(P + 1, P + 4):
        L.pon(x, y, 131, "moss_block")
# Cipreses en los remates y al pie de los muros.
for x, z, y, h in ((-79, 118, 0, 12), (-62, 128, 0, 11), (-65, 122, 0, 13), (54, 128, 0, 11), (57, 133, 0, 9), (64, 119, 0, 12), (68, 112, 0, 13), (70, 107, 0, 11), (-61, 134, 0, 9), (53, 135, 0, 8)):
    cipres(x, s(x, z) + 1, z, h)
for x in list(range(-56, -30, 8)) + list(range(36, 50, 8)):
    cipres(x, P + 1, 136, rng.randint(6, 8))
for x, z, y in ((-14, 123, Y2), (15, 123, Y2)):
    cipres(x, y, z, 8)
meta["hitos"]["pueblo"] = {"x": 0.5, "y": Y3, "z": 114.5}  # delante de la iglesia
