# Fragmento de ciudad.py: lo que se ve a pie de calle en el centro. Todo va pegado a bordillos y paredes para no estorbar.
azar_desde(1167440)
HOJA = "[persistent=true]"
MACETAS = ["potted_azalea_bush", "potted_flowering_azalea_bush", "potted_fern", "potted_cornflower", "potted_oxeye_daisy", "potted_blue_orchid", "potted_allium"]
SETO = [("azalea_leaves", 4), ("flowering_azalea_leaves", 3), ("oak_leaves", 3)]


def despejado(x, z, alto=3):
    y = s(x, z)
    return seco(x, z) and not despejo[idx(x, z)] and L.ver(x, y, z) != "air" and all(L.libre(x, y + j, z) for j in range(1, alto + 1))


def arbol_acera(x, z, tipo="oak", tronco=4, radio=2.3):
    """Árbol de calle: tronco de un bloque en su alcorque y copa por encima de la cabeza."""
    if not despejado(x, z, tronco + 1) or any(despejo[idx(x + i, z + k)] for i in (-2, 0, 2) for k in (-2, 0, 2)):
        return False
    y = s(x, z)
    L.pon(x, y, z, "grass_block")
    with L.arbol(x, y + 1, z):
        for j in range(1, tronco + 2):
            L.pon(x, y + j, z, f"{tipo}_log[axis=y]")
        for i in range(-3, 4):
            for k in range(-3, 4):
                for j in range(-1, 3):
                    q = math.sqrt(i * i + k * k + (j * 1.25) ** 2)
                    if q < radio + rng.uniform(-0.35, 0.3):
                        h = f"{tipo}_leaves" if tipo != "oak" else pz.mezcla(rng, [("oak_leaves", 5), ("azalea_leaves", 2), ("flowering_azalea_leaves", 1)])
                        L.si_libre(x + i, y + tronco + 1 + j, z + k, h + HOJA)
    return True


def seto(x, z):
    if despejado(x, z, 1):
        L.pon(x, s(x, z), z, "grass_block")
        L.pon(x, s(x, z) + 1, z, pz.mezcla(rng, SETO) + HOJA)


def maceta(x, z):
    if despejado(x, z, 1):
        L.pon(x, s(x, z) + 1, z, rng.choice(MACETAS))


def banco_a(x, z, mira, largo=3):
    """Banco de `largo` bloques en paralelo a la calle; `mira` = hacia dónde se sienta uno."""
    dx, dz = (0, 1) if mira in ("east", "west") else (1, 0)
    sitio = [(x + dx * t, z + dz * t) for t in range(largo)]
    if len({s(a, b) for a, b in sitio}) == 1 and all(despejado(a, b, 2) for a, b in sitio):
        for a, b in sitio:
            L.pon(a, s(a, b) + 1, b, f"spruce_stairs[facing={md.OPUESTO[mira]},half=bottom,shape=straight]")


def mesa_cafe(x, z, color, eje="x"):
    """Mesa con dos sillas; la mitad con sombrilla."""
    dx, dz = (1, 0) if eje == "x" else (0, 1)
    sitio = [(x - dx, z - dz), (x, z), (x + dx, z + dz)]
    if len({s(a, b) for a, b in sitio}) > 1 or not all(despejado(a, b, 3) for a, b in sitio):
        return
    y = s(x, z) + 1
    a, b = ("west", "east") if dx else ("north", "south")
    L.pon(x - dx, y, z - dz, f"oak_stairs[facing={a},half=bottom,shape=straight]")
    L.pon(x + dx, y, z + dz, f"oak_stairs[facing={b},half=bottom,shape=straight]")
    L.pon(x, y, z, "oak_fence")
    if rng.random() < 0.6:
        for j in (1, 2):
            L.pon(x, y + j, z, "oak_fence")
        for i in (-1, 0, 1):
            for k in (-1, 0, 1):
                L.si_libre(x + i, y + 3, z + k, f"{color if (i + k) % 2 else 'white'}_wool_slab[type=bottom]" if i or k else f"{color}_wool")
    else:
        L.pon(x, y + 1, z, "oak_pressure_plate")


def guirnalda(x0, z0, x1, z1, y):
    """Cadena con farolillos entre dos fachadas."""
    eje, n = ("x", x1 - x0) if x1 != x0 else ("z", z1 - z0)
    for t in range(n + 1):
        x, z = (x0 + t, z0) if eje == "x" else (x0, z0 + t)
        if L.libre(x, y, z):
            L.pon(x, y, z, f"iron_chain[axis={eje}]")
            if t % 3 == 1:
                L.si_libre(x, y - 1, z, "lantern[hanging=true]")
            elif rng.random() < 0.35:
                L.si_libre(x, y - 1, z, pz.mezcla(rng, SETO) + HOJA)


def parada_bus(x, z):
    y = s(x, z) + 1
    if not all(despejado(x, z + t, 3) for t in range(5)):
        return
    for t in range(5):
        for j in range(3):
            L.pon(x, y + j, z + t, "gray_concrete" if t in (0, 4) else "light_blue_stained_glass_pane" if j else "spruce_stairs[facing=%s,half=bottom,shape=straight]" % ("west" if x > 0 else "east"))
        L.pon(x, y + 3, z + t, "blue_concrete" if t == 2 else "white_concrete")


# --- Calles del centro: bordillo con árboles, setos y farolas; escaparates con macetas ---------------------
TIPOS = ["oak", "birch", "oak", "cherry"]
for sx in (-1, 1):
    borde_i, borde_d = (62, 69) if sx > 0 else (-63, -70)
    pared_i, pared_d = (61, 70) if sx > 0 else (-62, -71)
    n_a = 0
    for sz in (-1, 1):
        for z in range(14, 57):
            zz = sz * z
            for q, x in enumerate((borde_i, borde_d)):
                if z in (23, 43, 53) and L.libre(x, s(x, zz) + 1, zz):
                    n_a += 1
                    arbol_acera(x, zz, TIPOS[(n_a // 2) % 4], 5, 2.2)
                elif z % 7 in (4, 5) and (z // 7 + q) % 2:
                    seto(x, zz)
        for z in (23, 28, 45):
            guirnalda(min(pared_i, pared_d), sz * z, max(pared_i, pared_d), sz * z, max(s(borde_i, sz * z), s(borde_d, sz * z)) + 7)
        # Callejones entre edificios: farolillos arriba y macetas alternas junto a las paredes.
        for zc in (25, 40):
            for x in list(range(46, 61, 1)) + list(range(71, 86, 1)):
                xx = x if sx > 0 else -x - 1
                z0, z1 = (zc - 1, zc + 1) if sz > 0 else (-zc - 2, -zc)
                if x % 5 == 2:
                    guirnalda(xx, z0 - 1, xx, z1 + 1, s(xx, (z0 + z1) // 2) + 6)
                if x % 3 == 0 and 48 < x < 60 or x % 3 == 0 and 73 < x < 85:
                    maceta(xx, z0 if x % 2 else z1)

# --- Paseo del río: árboles, mesas y bancos en las tres filas del lado del agua; las cuatro de las fachadas quedan libres --------
colores_t = ["blue", "red", "green", "orange"]
for sx in (-1, 1):
    for sz in (-1, 1):
        z = 6 if sz > 0 else -7
        en_x = lambda x, largo=1: x if sx > 0 else -x - largo
        for x, zx in ((45, z), (54, z), (60, z), (73, z), (83, z), (90, z), (96, z), (88, 13 if sz > 0 else -14)):
            if arbol_acera(en_x(x), zx, TIPOS[(x // 6 + (sz > 0)) % 4], 8 if x == 73 else 5, 2 if x == 73 else 2.4) and zx == z:  # el del puente, más alto: debajo van las flechas
                for i in (-1, 1):
                    seto(en_x(x) + i, z)
        for x in (47, 57, 76, 86):
            mesa_cafe(en_x(x), z, colores_t[(x // 6 + sx + sz) % 4])
        banco_a(en_x(97, 3), z, "south" if sz > 0 else "north")
        banco_a(en_x(92, 3), 12 if sz > 0 else -13, "north" if sz > 0 else "south")
        # Flores y seto entre el paseo y los jardines.
        for x in range(46, 101):
            for q in (12, 13):
                xq, zq = en_x(x), q if sz > 0 else -q - 1
                if L.ver(xq, s(xq, zq), zq) in ("grass_block", "moss_block") and not ocupado[idx(xq, zq)] and L.libre(xq, s(xq, zq) + 1, zq):
                    if q == 13:
                        L.pon(xq, s(xq, zq) + 1, zq, pz.mezcla(rng, SETO) + HOJA)
                    else:
                        L.pon(xq, s(xq, zq) + 1, zq, rng.choice(["cornflower", "oxeye_daisy", "allium", "azure_bluet", "short_grass", "white_tulip"]))

azar_desde(1183111)
# --- Paseo que rodea la plaza: árboles por fuera (bajos donde taparían los carteles) y bancos ------------------
for g in range(0, 360, 9):
    ca, sa = math.cos(math.radians(g)), math.sin(math.radians(g))
    x, z = math.floor(46.5 * ca), math.floor(46.5 * sa)
    if abs(z) < 13 or abs(x) < 7 or ocupado[idx(x, z)] or despejo[idx(x, z)]:
        continue
    if abs(x) > 34:
        arbol_acera(x, z, TIPOS[(g // 9) % 4], 4, 2.5)
    else:
        for i in range(-1, 2):
            for k in range(-1, 2):
                if (i or k) and despejado(x + i, z + k, 1) and rng.random() < 0.8:
                    L.pon(x + i, s(x + i, z + k) + 1, z + k, pz.mezcla(rng, SETO) + HOJA)
        arbol_acera(x, z, "cherry" if g % 2 else "oak", 2, 1.7)
for g in range(22, 360, 45):
    ca, sa = math.cos(math.radians(g)), math.sin(math.radians(g))
    x, z = math.floor(43.4 * ca), math.floor(43.4 * sa)
    banco_a(x, z - 1 if abs(ca) > abs(sa) else z, ("west" if ca > 0 else "east") if abs(ca) > abs(sa) else ("north" if sa > 0 else "south"))

# --- Plaza: macizos de flores con un arbolito entre los radios del suelo ----------------------------------------
for g in range(0, 360, 15):
    for d_m in (23.3, 15.2):
        x, z = math.floor(d_m * math.cos(math.radians(g + 7.5))), math.floor(d_m * math.sin(math.radians(g + 7.5)))
        celdas = [(x + i, z + k) for i in range(-3, 4) for k in range(-3, 4) if math.hypot(i, k) < 3.2]
        if abs(x) < 8 or tapa_portal(x, z) or tapa_mercado(x, z) or 6 < abs(z) < 19 or any(not L.libre(a, P + j, b) or D[idx(a, b)] > 27 for a, b in celdas for j in (1, 2, 3)):
            continue
        for a, b in celdas:
            q = math.hypot(a - x, b - z)
            if q < 2.3:
                L.pon(a, P, b, "grass_block" if q < 1.5 else "stone_bricks")
                L.pon(a, P + 1, b, rng.choice(["azalea_leaves" + HOJA, "flowering_azalea_leaves" + HOJA, "cornflower", "oxeye_daisy", "allium", "white_tulip"]) if q < 1.5 else "stone_brick_slab[type=bottom]")
        L.pon(x, P + 1, z, "air")
        arbol_acera(x, z, "cherry" if g % 30 else "birch", 4, 1.9)

# --- Agua: nenúfares junto a las orillas ----------------------------------------------------------------------
cerca = distancia(~agua, 4)
for a, b in zip(*np.nonzero(agua & (cerca <= 2) & (np.abs(XC) < 160) & (np.abs(ZC) < 62))):
    x, z = int(a) - R, int(b) - R
    if rng.random() < 0.07 and L.libre(x, AGUA + 1, z) and L.ver(x, AGUA, z) == "water":
        L.pon(x, AGUA + 1, z, "lily_pad")
