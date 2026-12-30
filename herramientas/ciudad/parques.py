# Fragmento de ciudad.py: los cuatro parques del barrio norte, las sendas de los parques de siempre y el campo de alrededor.


def solar_parque(nombre):
    i, j, n = PARQUES_N[nombre]
    x0, z0, y = i * CELDA - 16, j * CELDA - 16, NIVEL_PARQUE[nombre]
    x1, z1 = x0 + 31 + CELDA * (n - 1), z0 + 31
    llano(x0, z0, x1, z1, y)
    # Remate de piedra y setos, con una boca en el centro de cada lado.
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            b = min(x - x0, x1 - x, z - z0, z1 - z)
            if b != -1 or calle[idx(x, z)] or RONDA[idx(x, z)]:
                continue
            lado_b = (-1 if x < x0 else 1 if x > x1 else 0, -1 if z < z0 else 1 if z > z1 else 0)
            boca = min(abs(x + 0.5 - (x0 + x1 + 1) / 2), abs(z + 0.5 - (z0 + z1 + 1) / 2)) < 2.1 and lado_b not in SIN_BOCA.get(nombre, ())
            tierra(x, z, y)
            for yy in range(y - 2, y + 1):
                L.pon(x, yy, z, "stone_bricks" if yy < y else "polished_andesite" if not boca else "smooth_stone")
            if not boca:
                L.pon(x, y + 1, z, pz.mezcla(rng, SETO) + HOJA)
            ocupado[idx(x, z)] = True
    return x0, z0, x1, z1, y


# --- Ajedrez gigante ---------------------------------------------------------------------------------------------------
azar_desde(700500)
x0, z0, x1, z1, y = solar_parque("ajedrez")
for x in range(x0, x1 + 1):
    for z in range(z0, z1 + 1):
        i, k = x - x0 - 4, z - z0 - 4
        if 0 <= i < 24 and 0 <= k < 24:
            m = "smooth_quartz" if (i // 3 + k // 3) % 2 else "gray_concrete"
        elif i in (-1, 24) and -1 <= k <= 24 or k in (-1, 24) and -1 <= i <= 24:
            m = "stripped_oak_wood[axis=x]" if k in (-1, 24) else "stripped_oak_wood[axis=z]"
        else:
            m = "polished_andesite" if (x + z) % 2 else "smooth_stone"
        L.pon(x, y, z, m)


def ficha(tipo, col, fila, blancas):
    """Pieza de ajedrez sobre su casilla de 3 x 3. El rey, por supuesto, es calvo."""
    cx, cz = x0 + 4 + col * 3 + 1, z0 + 4 + fila * 3 + 1
    b, pie = ("white_concrete", "smooth_quartz") if blancas else ("black_concrete", "polished_blackstone")
    losa_ = f"{pie}_slab[type=bottom]"
    cruz = ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1))
    todo = [(i, k) for i in (-1, 0, 1) for k in (-1, 0, 1)]

    def capa(j, celdas, m):
        for i, k in celdas:
            L.pon(cx + i, y + j, cz + k, m)

    if tipo == "peon":
        capa(1, cruz, losa_)
        for j, m in ((1, b), (2, b), (3, pie)):
            capa(j, cruz[:1], m)
        return
    capa(1, todo, losa_)
    capa(1, cruz, pie)
    if tipo == "torre":
        for j in (2, 3, 4):
            capa(j, cruz, b)
        capa(5, todo, b)
        capa(6, [(i, k) for i, k in todo if i and k], losa_)
    elif tipo == "caballo":
        g = -1 if blancas else 1
        for j in (2, 3, 4):
            capa(j, [(0, 0), (0, -g)] if j < 4 else [(0, 0)], b)
        capa(5, [(0, 0), (0, g)], b)
        capa(4, [(0, g)], b)
        capa(6, [(0, 0)], losa_)
        capa(5, [(0, -g)], pie)
    elif tipo == "alfil":
        capa(2, cruz, b)
        for j in (3, 4, 5):
            capa(j, cruz[:1], b)
        capa(5, cruz[1:], losa_)
        capa(6, cruz[:1], pie)
    elif tipo == "dama":
        capa(2, cruz, b)
        for j in (3, 4, 5):
            capa(j, cruz[:1], b)
        capa(6, cruz, b)
        capa(7, cruz, "gold_block")
        capa(7, cruz[:1], b)
    else:
        capa(2, cruz, b)
        for j in (3, 4):
            capa(j, cruz[:1], b)
        capa(5, cruz, b)
        for j in (6, 7):
            capa(j, cruz, "white_terracotta")
        capa(6, [(0, -1 if blancas else 1)], "black_concrete")
        capa(8, cruz[:1], "white_terracotta")


for tipo_f_, col, fila in (("torre", 0, 7), ("rey", 6, 7), ("torre", 5, 7), ("dama", 3, 7), ("alfil", 2, 4), ("caballo", 5, 5), ("caballo", 2, 5), ("alfil", 2, 7),
                           ("peon", 0, 6), ("peon", 1, 6), ("peon", 5, 6), ("peon", 6, 6), ("peon", 7, 6), ("peon", 4, 4), ("peon", 3, 5)):
    ficha(tipo_f_, col, fila, True)
for tipo_f_, col, fila in (("torre", 0, 0), ("rey", 6, 0), ("torre", 5, 0), ("dama", 3, 0), ("alfil", 2, 3), ("caballo", 5, 2), ("caballo", 2, 2), ("alfil", 2, 0),
                           ("peon", 0, 1), ("peon", 1, 1), ("peon", 5, 1), ("peon", 6, 1), ("peon", 7, 1), ("peon", 4, 3), ("peon", 3, 2)):
    ficha(tipo_f_, col, fila, False)
for x, z in ((x0 + 1, z0 + 1), (x1 - 1, z0 + 1), (x0 + 1, z1 - 1), (x1 - 1, z1 - 1)):
    md.farola(L, x, y + 1, z)
for k in (6, 7, 8, 23, 24, 25):
    L.pon(x0 + 1, y + 1, z0 + k, "spruce_stairs[facing=west,half=bottom,shape=straight]")
    L.pon(x1 - 1, y + 1, z0 + k, "spruce_stairs[facing=east,half=bottom,shape=straight]")

# --- Jardín japonés -----------------------------------------------------------------------------------------------------
azar_desde(700600)
x0, z0, x1, z1, y = solar_parque("japones")
cx, cz = (x0 + x1 + 1) // 2, (z0 + z1 + 1) // 2
lago_j = lambda x, z: math.hypot((x + 0.5 - cx + 3) / 1.25, z + 0.5 - cz - 1) + 1.6 * math.sin(math.atan2(z - cz, x - cx) * 3 + 0.8) < 8.2
for x in range(x0, x1 + 1):
    for z in range(z0, z1 + 1):
        if lago_j(x, z):
            for q in range(y - 3, y + 1):
                L.pon(x, q, z, "water" if q > y - 3 + (1 if not all(lago_j(x + i, z + k) for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1))) else 0) else "gravel")
            L.pon(x, y, z, "water")
            if rng.random() < 0.09:
                L.pon(x, y + 1, z, "lily_pad")
        elif any(lago_j(x + i, z + k) for i in (-1, 0, 1) for k in (-1, 0, 1)):
            L.pon(x, y, z, rng.choice(["mossy_cobblestone", "andesite", "moss_block", "moss_block", "stone"]))
        elif x > x1 - 9 and 3 < z - z0 < 28:
            # Jardín seco: arena peinada alrededor de tres rocas.
            L.pon(x, y - 1, z, "smooth_sandstone")
            L.pon(x, y, z, "smooth_sandstone" if min(math.hypot(x - x1 + 4, z - z0 - p) for p in (9, 16, 24)) % 2 < 1 else "sandstone")
        elif rng.random() < 0.3:
            L.pon(x, y + 1, z, rng.choice(["short_grass", "fern", "pink_petals[flower_amount=3,facing=north]", "pink_petals[flower_amount=4,facing=east]"]))
for p, r in ((9, 1.7), (16, 1.3), (24, 1.8)):
    for i in range(-3, 4):
        for k in range(-3, 4):
            L.pon(x1 - 4 + i, y + 1, z0 + p + k, "air") if x1 - 4 + i <= x1 else None
    pz.roca(L, x1 - 4, y + 1, z0 + p, r, rng)
# Puente rojo en arco sobre el estanque.
for x in range(cx - 14, cx + 8):
    t = (x + 0.5 - cx + 3) / 11
    if abs(t) > 1:
        continue
    h = round((1 + 2.4 * (1 - t * t)) * 2) / 2
    q = y + int(h) - (0 if h % 1 else 1)
    for k in (-1, 0, 1):
        for jj in range(y + 1, y + 7):
            L.pon(x, jj, cz + k, "air")
        L.pon(x, q, cz + k, "mangrove_slab[type=bottom]" if h % 1 else "mangrove_slab[type=top]")
    for k in (-2, 2):
        L.pon(x, q, cz + k, "mangrove_planks")
        L.pon(x, q + 1, cz + k, "mangrove_fence")
for z in (z1 - 2, z0 + 2):  # dos toriis, a la entrada y a la salida
    for i in (-3, 3):
        for j in range(1, 7):
            L.pon(cx + i, y + j, z, "polished_blackstone" if j == 1 else "red_concrete")
    for i in range(-5, 6):
        L.pon(cx + i, y + 7, z, "red_concrete")
        L.pon(cx + i, y + 8, z, f"polished_blackstone_slab[type={'bottom'}]" if abs(i) < 5 else "polished_blackstone")
        if abs(i) < 4:
            L.pon(cx + i, y + 5, z, "red_concrete")
    L.pon(cx, y + 6, z, "red_concrete")
for z in list(range(z0, z0 + 7)) + list(range(z1 - 6, z1 + 1)):
    for i in (-1, 0):
        L.pon(cx + i, y, z, "smooth_stone" if (z + i) % 2 else "polished_andesite")
        L.pon(cx + i, y + 1, z, "air")
# Un sendero une los dos toriis con el extremo del puente.
for z in range(z0 + 5, z1 - 4):
    for x in range(cx - 1, cx + 10):
        if (z in (z0 + 5, z0 + 6, z1 - 6, z1 - 5) or x >= cx + 8) and not lago_j(x, z):
            limpiar(x, z, 4)
            L.pon(x, y, z, "smooth_stone" if (x + z) % 2 else "polished_andesite")
for x, z, t_, h, r in ((x0 + 4, z0 + 5, "otono", 7, 3.0), (x0 + 5, z1 - 5, "cerezo", 7, 3.0), (cx - 7, z0 + 4, "cerezo", 6, 2.5), (cx + 5, z1 - 4, "otono", 6, 2.4), (x0 + 3, cz - 2, "florido", 6, 2.3)):
    for jj in range(1, 3):
        L.pon(x, y + jj, z, "air")
    pz.arbol(L, x, y + 1, z, t_, h, r, rng)
for x, z in ((cx + 2, z1 - 3), (cx - 3, z0 + 4), (x1 - 10, cz + 3), (cx - 15, cz - 3)):  # faroles de piedra
    for j, b in enumerate(("stone_brick_wall", "smooth_stone", "lantern[hanging=false]")):
        L.pon(x, y + 1 + j, z, b)
for x in range(x0 + 1, x0 + 9):
    if x % 2:
        for z in (z0 + 1, z1 - 1):
            for j in range(1, rng.randint(6, 9)):
                L.pon(x, y + j, z, f"bamboo[age=1,leaves={'large' if j > 4 else 'small' if j > 3 else 'none'},stage=1]")

# --- Invernadero --------------------------------------------------------------------------------------------------------
azar_desde(700700)
x0, z0, x1, z1, y = solar_parque("invernadero")
cx, cz = (x0 + x1 + 1) // 2, (z0 + z1 + 1) // 2
RX, RY, F = 9.5, 11.0, 13  # media anchura, altura y media longitud
arco_i = lambda i, j: (abs(i + 0.5) / RX) ** 2.4 + (max(0, j) / RY) ** 2.4
for i in range(-10, 10):
    for k in range(-F, F):
        x, z = cx + i, cz + k
        for j in range(0, 13):
            v = arco_i(i, j)
            piel = v <= 1 and (arco_i(i + (1 if i >= 0 else -1), j) > 1 or arco_i(i, j + 1) > 1)
            frente = v <= 1 and k in (-F, F - 1)
            if j == 0:
                if v <= 1:
                    pinta(x, z, y, "polished_deepslate" if piel or frente else "moss_block")
            elif piel or frente:
                nervio = k % 5 == 3 if piel else abs(i + 0.5) in (2.5, 6.5) or j == 5
                L.pon(x, y + j, z, "white_concrete" if nervio or piel and frente else "glass" if j > 1 else "smooth_quartz")
    for k in (-F, F - 1):
        if abs(i + 0.5) < 2:
            for j in range(1, 5):
                L.pon(cx + i, y + j, cz + k, "air")
for k in range(-F - 3, F + 3):
    for i in (-2, -1, 0, 1):
        pinta(cx + i, cz + k, y, "smooth_quartz" if i in (-2, 1) else "smooth_stone" if (k // 2) % 2 else "polished_andesite")
for i in range(-8, 8):
    for k in range(-F + 1, F - 1):
        x, z = cx + i, cz + k
        if -2 <= i <= 1:
            continue
        if i in (4, 5) and abs(k) < 6:
            L.pon(x, y, z, "water")
            L.pon(x, y - 1, z, "sea_lantern" if k % 3 == 0 else "gravel")
            L.pon(x, y + 1, z, "lily_pad") if rng.random() < 0.2 else None
        elif L.libre(x, y + 1, z) and rng.random() < 0.75:
            f_ = rng.choice(["fern", "fern", "azalea", "flowering_azalea", "blue_orchid", "orange_tulip", "pink_tulip", "large_fern", "red_tulip", "moss_carpet"])
            if f_ == "large_fern":
                L.pon(x, y + 1, z, "large_fern[half=lower]")
                L.pon(x, y + 2, z, "large_fern[half=upper]")
            else:
                L.pon(x, y + 1, z, f_)
for i, k, h in ((-6, -8, 6), (5, -9, 5), (-6, 1, 7), (-5, 9, 5), (5, 9, 6)):
    for j in range(1, h):
        L.pon(cx + i, y + j, cz + k, "jungle_log[axis=y]")
    pz.copa(L, cx + i, y + h, cz + k, 2.8, 1.8, 2.8, lambda: rng.choice(["jungle_leaves", "jungle_leaves", "azalea_leaves"]) + HOJA, rng, 0.05)
for k in range(-10, 11, 5):
    L.pon(cx - 1, y + 10, cz + k, "iron_chain[axis=y]")
    L.pon(cx - 1, y + 9, cz + k, "iron_chain[axis=y]")
    L.pon(cx - 1, y + 8, cz + k, "lantern[hanging=true]")
for sg in (-1, 1):
    for x, t_ in ((cx - 13, "florido"), (cx + 12, "cerezo")):
        pz.arbol(L, x, y + 1, cz + sg * 9, t_, 6, 2.2, rng)
    for i in (-4, 3):
        md.farola(L, cx + i, y + 1, cz + (F + 1 if sg > 0 else -F - 2))
for x in range(x0, x1 + 1):
    for z in range(z0, z1 + 1):
        if L.ver(x, y, z) == "grass_block" and L.libre(x, y + 1, z) and rng.random() < 0.45:
            L.pon(x, y + 1, z, rng.choice(["short_grass", "fern", "oxeye_daisy", "allium", "short_grass"]))

# --- Lago y auditorio ------------------------------------------------------------------------------------------------------
azar_desde(700800)
x0, z0, x1, z1, y = solar_parque("lago")
cx, cz = x0 + 19, z0 + 16
for x in range(x0, x1 + 1):
    for z in range(z0, z1 + 1):
        q = math.hypot((x + 0.5 - cx) / 1.32, z + 0.5 - cz) + (float(onda[idx(x, z)]) - 0.5) * 3 + 0.8 * math.sin(math.atan2(z - cz, x - cx) * 3)
        if q < 9.6:
            for yy in range(y - 4, y):
                L.pon(x, yy, z, "water" if yy > y - (4 if q < 7 else 3) else "sand" if (x * 7 + z) % 3 else "gravel")
            L.pon(x, y, z, "air")
            SUELO[idx(x, z)], mojado[idx(x, z)] = y - 1, True
            if rng.random() < 0.05:
                L.pon(x, y, z, "lily_pad")
        elif q < 10.8:
            L.pon(x, y, z, "air")
            L.pon(x, y - 1, z, rng.choice(["sand", "moss_block", "moss_block", "gravel"]))
        elif 11.6 <= q < 14 and x < x0 + 38:
            L.pon(x, y, z, "polished_deepslate" if q < 12.2 else "smooth_stone" if (x + z) % 2 else "polished_andesite")
        elif q >= 14 and x < x0 + 42 and rng.random() < 0.4:
            L.pon(x, y + 1, z, rng.choice(["short_grass", "short_grass", "cornflower", "oxeye_daisy", "fern"]))
for x, z, t_ in ((x0 + 3, z0 + 4, "roble"), (x0 + 3, z1 - 4, "florido"), (x0 + 43, z0 + 3, "abedul"), (x0 + 43, z1 - 3, "abedul")):
    pz.arbol(L, x, y + 1, z, t_, 7, 2.8, rng)
# La senda del centro va de calle a calle, toca el paseo del lago y lleva a la platea del auditorio.
for x in range(x0 + 34, x0 + 48):
    for z in range(z0, z1 + 1):
        a_lo_ancho = x - x0 - 34 if x < x0 + 38 else z - z0 - 8  # entra entre el escenario y las gradas
        if x >= x0 + 38 and not 0 <= a_lo_ancho < 3 or x >= x0 + 38 and math.hypot(x + 0.5 - x0 - 56, z + 0.5 - z0 - 9) < 9:
            continue
        limpiar(x, z, 3)
        m = "medio" if a_lo_ancho in (0, 3 if x < x0 + 38 else 2) or (z if x < x0 + 38 else x) % 4 == 0 else "claro"
        pinta(x, z, y, LOSA[m])
for i in range(-3, 4):  # islita con un sauce
    for k in range(-3, 4):
        if math.hypot(i, k) < 3.1:
            for yy in range(y - 4, y + (1 if math.hypot(i, k) < 2.2 else 0)):
                L.pon(cx + i, yy, cz + k, "moss_block")
pz.arbol(L, cx, y + 1, cz, "roble", 7, 3.4, rng, 2)
for g in range(0, 360, 60):
    x, z = math.floor(cx + 14.6 * 1.32 * math.cos(math.radians(g + 30))), math.floor(cz + 14.6 * math.sin(math.radians(g + 30)))
    if z0 < z < z1 and L.ver(x, y, z) == "grass_block":
        md.farola(L, x, y + 1, z)
# Auditorio: escenario al norte, concha blanca y gradas en abanico que miran hacia él.
ax_, az_ = x0 + 56, z0 + 9
for x in range(x0 + 41, x1 + 1):
    for z in range(z0, z1 + 1):
        dx, dz = x + 0.5 - ax_, z + 0.5 - az_
        q = math.hypot(dx, dz)
        if q < 6.6 and dz < 3:
            L.pon(x, y, z, "spruce_planks")
            L.pon(x, y + 1, z, "stripped_oak_wood[axis=x]" if q < 5.8 else "smooth_quartz")
        elif q < 9 and dz > -2:
            L.pon(x, y, z, "smooth_stone" if (x + z) % 2 else "polished_andesite")
        elif 9 <= q < 20 and dz > 1.5 and abs(dx) < 14:
            n = int((q - 9) // 2)
            pasillo = abs(dx) < 1.1
            alto = min(n, 5)
            for j in range(0, alto + 1):
                L.pon(x, y + j, z, "stone_bricks")
            if (q - 9) % 2 < 1 or pasillo:
                L.pon(x, y + alto, z, "smooth_stone")
            else:
                L.pon(x, y + alto, z, "smooth_stone")
                L.pon(x, y + alto + 1, z, "spruce_slab[type=bottom]")
        elif rng.random() < 0.35 and L.libre(x, y + 1, z):
            L.pon(x, y + 1, z, rng.choice(["short_grass", "fern", "allium", "white_tulip", "short_grass"]))
for i in range(-9, 9):
    for k in range(-9, 1):
        for j in range(0, 11):
            q = math.sqrt((i + 0.5) ** 2 + (j * 0.95) ** 2 + (k * 1.15) ** 2)
            if 7.6 <= q < 8.7 and k <= -1 + j * 0.0:
                banda = int(math.degrees(math.atan2(j + 0.1, abs(i + 0.5))) // 18) % 2
                L.pon(ax_ + i, y + 1 + j, az_ + k, "white_concrete" if banda else "smooth_quartz")
for i in (-3, 0, 2):
    L.pon(ax_ + i, y + 6, az_ - 3, "lantern[hanging=true]")
    L.pon(ax_ + i, y + 7, az_ - 3, "iron_chain[axis=y]")
    L.pon(ax_ + i, y + 8, az_ - 3, "iron_chain[axis=y]")
for i in (-5, 4):
    L.pon(ax_ + i, y + 2, az_ - 1, "note_block")

for n_b, filas_ in enumerate(BOCAS_NORTE):
    abrir(filas_, P if n_b < len(BOCAS_NORTE) - 2 else PN)

# --- Sendas, bancos y farolas en los parques de siempre ------------------------------------------------------------------------
azar_desde(700900)
# Hasta dónde llega la senda desde el borde de la celda, según lo que haya en el centro de cada parque.
HASTA = {0: 12, 1: 4, 2: 15, 3: 0, 4: 6, 5: 16, 6: 0, 7: 15, 8: 16}
es_madera_s = lambda x, y, z: L.ver(x, y, z).split("[")[0].endswith(("_log", "_wood"))
for n_z, (i, j) in enumerate(ZONAS):
    cx, cz, t_ = i * CELDA, j * CELDA, n_z % 9
    if t_ == 0:
        # Alrededor del estanque, un paseo que une las cuatro sendas, como el del lago.
        d_est = np.full(mojado.shape, 99.0)
        (a0_, b0_), (a1_, b1_) = idx(cx - 16, cz - 16), idx(cx + 16, cz + 16)
        d_est[a0_:a1_, b0_:b1_] = ndimage.distance_transform_edt(~mojado[a0_:a1_, b0_:b1_])
        for a, b in zip(*np.nonzero((d_est > 2) & (d_est <= 5))):
            x, z = int(a) - R, int(b) - RZ
            limpiar(x, z, 5)
            for jj in range(1, 5):
                if es_madera_s(x, s(x, z) + jj, z):
                    L.pon(x, s(x, z) + jj, z, "air")
            losa(x, z, P, "claro" if 3 < d_est[a, b] <= 4 else "borde")
            ocupado[a, b] = True
        for i_, k_ in ((-12, -13), (11, -13), (-12, 12), (11, 12)):
            if all(L.libre(cx + i_, s(cx + i_, cz + k_) + jj, cz + k_) or jj < 3 for jj in range(1, 9)) and d_est[idx(cx + i_, cz + k_)] > 5.5:
                pz.arbol(L, cx + i_, s(cx + i_, cz + k_) + 1, cz + k_, ["abedul", "cerezo", "florido"][(i_ + k_) % 3], 7, 2.8, rng)
    for ux, uz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        if t_ in (2, 5, 7) and (ux, uz) != (0, 1) or t_ == 8:
            continue
        desde = HASTA[t_]
        if t_ == 0:  # hasta la orilla del estanque
            fila_o = lambda d: [(cx + w_, cz + (uz * d if uz > 0 else -d - 1)) if uz else (cx + (ux * d if ux > 0 else -d - 1), cz + w_) for w_ in (-2, -1, 0, 1)]
            desde = next(d for d in range(18, 0, -1) if any(d_est[idx(*c)] <= 5 for c in fila_o(d - 1)))
        fila_s = {}
        for d in range(desde, 19):
            fila_s[d] = [(cx + w_, cz + (uz * d if uz > 0 else -d - 1)) if uz else (cx + (ux * d if ux > 0 else -d - 1), cz + w_) for w_ in (-2, -1, 0, 1)]
        for d in fila_s:
            for w_, (x, z) in zip((-2, -1, 0, 1), fila_s[d]):
                a, b = idx(x, z)
                y = s(x, z)
                if es_madera_s(x, y + 1, z) or es_madera_s(x, y, z):  # un tronco en mitad del paso: el árbol entero lo retira arboledas.py
                    for jj in range(0, 5):
                        L.pon(x, y + jj, z, "air" if jj else "grass_block")
                if calle[a, b] or es_parcela[a, b] or mojado[a, b] or L.ver(x, y, z) not in ("grass_block", "moss_block", "dirt_path", "gravel", "smooth_stone", "sand") or "log" in L.ver(x, y + 1, z) or "wood" in L.ver(x, y + 1, z):
                    continue
                if "fence" not in L.ver(x, y + 1, z):
                    for jj in (1, 2, 3):
                        if "leaves" not in L.ver(x, y + jj, z) or jj < 3:
                            L.pon(x, y + jj, z, "air")
                m = "medio" if w_ in (-2, 1) or d % 4 == 0 else "claro"
                if "fence" in L.ver(x, y + 1, z):
                    L.pon(x, y, z, LOSA.get(m, m))
                else:
                    losa(x, z, P, m)
                ocupado[a, b] = True
        if t_ == 1 and (ux, uz) == (-1, 0):  # las cuatro sendas se juntan en una plazoleta, alrededor del banco
            for x in range(cx - 6, cx + 6):
                for z in range(cz - 6, cz + 6):
                    q = math.hypot(x + 0.5 - cx, z + 0.5 - cz)
                    if q < 5.4 and not any(w in L.ver(x, s(x, z) + 1, z) for w in ("log", "wood", "stairs", "slab")) and abs(s(x, z) - s(cx, cz)) <= 1:
                        L.pon(x, s(x, z), z, LOSA["borde" if q > 4.4 else "claro" if (x // 2 + z // 2) % 2 else "medio"])
                        if q < 4.4 and "leaves" not in L.ver(x, s(x, z) + 1, z):
                            L.pon(x, s(x, z) + 1, z, "air")
                        ocupado[idx(x, z)] = True
        # Arco de flores en la boca y una farola a cada lado.
        d = 16
        lado_ = lambda u: (cx + u, cz + (d - 1 if uz > 0 else -d)) if uz else (cx + (d - 1 if ux > 0 else -d), cz + u)
        if t_ not in (5,):
            ys_ = [s(*lado_(u)) for u in (-3, 2)]
            y = max(ys_)
            if all(not es_parcela[idx(*lado_(u))] and not mojado[idx(*lado_(u))] for u in (-3, 2)):
                for u in (-3, 2):
                    x, z = lado_(u)
                    for q in range(s(x, z) + 1, y + 5):
                        L.pon(x, q, z, "polished_deepslate" if q == s(x, z) + 1 else "quartz_pillar[axis=y]")
                for u in range(-3, 3):
                    x, z = lado_(u)
                    L.pon(x, y + 5, z, f"stripped_oak_log[axis={'x' if uz else 'z'}]")
                    L.si_libre(x, y + 6, z, hojas_de("florido"))
                x, z = lado_(-1)
                L.pon(x, y + 4, z, "lantern[hanging=true]")
        for u, d in ((-3, 9), (2, 9)):
            x, z = (cx + u + (1 if u > 0 else -1), cz + uz * d) if uz else (cx + ux * d, cz + u + (1 if u > 0 else -1))
            if t_ in (1, 3, 4, 6) and L.ver(x, s(x, z), z) == "grass_block" and all(L.libre(x, s(x, z) + q, z) or L.ver(x, s(x, z) + q, z) in (*pz.FLORES, "short_grass", "fern", "bush") for q in range(1, 6)):
                md.farola(L, x, s(x, z) + 1, z)

# --- Campo: hierba y flores en lo que siga siendo césped, árboles fuera de la muralla y luz de noche ----------------------------------
azar_desde(701000)
manchas = ruido(XC, ZC, 11, 61, 2)
tipo_f = ruido(XC, ZC, 26, 62, 2)
puestos = []
for _ in range(400):
    x, z = rng.randint(-250, 250), rng.randint(-RZ + 6, -224)
    if RAD[idx(x, z)] >= 232 and all((x - p) ** 2 + (z - q) ** 2 > 260 for p, q in puestos) and abs(x) > 14:
        puestos.append((x, z))
        pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["roble", "florido", "abedul"]), rng.randint(5, 8), rng.uniform(2.4, 3.4), rng)
for z in range(-RZ + 16, -222 - NORTE):
    for x in range(-5, 5):
        losa(x, z, s(x, z), "borde" if x in (-5, 4) else "claro" if (x // 2 + z // 2) % 2 else "medio")
for a, b in zip(*np.nonzero(nuevo & ~ocupado & ~mojado & ~es_parcela & ~camina)):
    x, z = int(a) - R, int(b) - RZ
    if L.ver(x, s(x, z), z) != "grass_block" or not L.libre(x, s(x, z) + 1, z):
        continue
    q, m = rng.random(), manchas[a, b]
    if m > 0.56 and q < 0.38:
        planta(x, z, pz.FLORES[int(tipo_f[a, b] * 19) % len(pz.FLORES)])
    elif q < 0.24:
        planta(x, z, "short_grass")
    elif q < 0.28:
        alta(x, z, "tall_grass")
    elif q < 0.295:
        planta(x, z, rng.choice(["fern", "bush"]))
for a in range(R - 216, R + 216, 9):
    for b in range(idx(0, -216 - NORTE)[1], idx(0, -216)[1], 9):
        if not es_parcela[a, b]:
            L.si_libre(a - R, int(SUELO[a, b]) + 5, b - RZ, "light[level=13]")
