# Fragmento de ciudad.py: el barrio del sur. El lienzo crece y, de la muralla hacia dentro, lo que ya estaba dibujado no se mueve.
#
# Aquí van el terreno, la muralla, las calles y las parcelas; el parque de las Artes, la avenida y los jardines, en artes.py; y el repaso, en remate_sur.py.
# Todo el barrio va llano y a la altura de la plaza, parcelas incluidas: no hay ni un escalón.
SUR = 280  # siete filas de celdas más allá de la antigua puerta sur
VIEJO_S = 217  # desde aquí hacia el sur se dibuja todo de nuevo; aquí estaban la calle del borde y la muralla
L.ampliar_sur(SUR + 8)
W, RS = L.W, L.rs
X, Z = np.meshgrid(np.arange(-R, R), np.arange(-RZ, RS), indexing="ij")
XC, ZC = X + 0.5, Z + 0.5
D = np.hypot(XC, ZC)
RAD = np.maximum(np.where(X < 0, -X - 1, X), np.where(Z < 0, -Z - 1 - NORTE, Z - SUR))


def dentro(x, z):
    return -R <= x < R and -RZ <= z < RS


def mas_sur(m, v=0):
    return np.concatenate([m, np.full((2 * R, RS - R), v, m.dtype)], 1)


SUELO, H, loma = mas_sur(SUELO, 72), mas_sur(H, 72.0), mas_sur(loma)
mojado, ocupado, despejo, agua, rejilla, camino, en_puentes, es_parcela, umbral, vale, calle, camina, cruce, RONDA, bajo_arco = (
    mas_sur(m, False) for m in (mojado, ocupado, despejo, agua, rejilla, camino, en_puentes, es_parcela, umbral, vale, calle, camina, cruce, RONDA, bajo_arco))
nuevo_s = (Z >= VIEJO_S) & ((np.abs(XC) < 224) | (Z >= R))

# --- Fuera los árboles que había junto a la muralla y al otro lado; los que solo asoman por los lados se quedan y se repasan al final ---------
ARBOLES_CIUDAD = list(L.arboles)
ajenos = {c for pie_, bl in L.arboles if pie_[2] < VIEJO_S for c in bl}
for pie_, bl in L.arboles:
    if pie_[2] >= VIEJO_S and abs(pie_[0] + 0.5) < 224:
        for c in bl:
            if c not in ajenos and L.ver(*c).split("[")[0].endswith(("_leaves", "_log", "_wood")):
                L.pon(*c, "air")
L.arboles = [q for q in L.arboles if q[0][2] >= VIEJO_S - 6 and abs(q[0][0] + 0.5) >= 224]
VIEJA = W[:, :, :idx(0, VIEJO_S)[1]].copy()  # la ciudad de siempre, tal y como debe quedar

# --- Parcelas nuevas: 56 pequeñas, 16 medianas y 6 grandes. Van al final de la lista, porque el número de cada parcela dice de quién es. ------
PEQUENAS_S = [(1, 6), (3, 6), (2, 7), (3, 8), (3, 10), (1, 11), (2, 12)]
MEDIANAS_S = [(2, 6), (1, 7), (3, 7), (4, 8), (3, 9), (2, 11), (3, 11), (1, 12)]
GRANDES_S = [(4, 6), (4, 9), (4, 11)]
VERDES_S = {"naranjos": (5, 8), "lavanda": (-5, 8), "juegos": (3, 12), "cancha": (-3, 12)}
LINEAS_S = [260, 300, 340, 380, 420, 460]  # calles de este a oeste; la de z = 220 es la antigua ronda, ensanchada
ARTES = (-96, 304, 95, 415)  # el parque de las Artes: x0, z0, x1, z1
espejo_s = lambda celdas_: sorted(((i * sx, j) for i, j in celdas_ for sx in (1, -1)), key=lambda c: (c[0] ** 2 + c[1] ** 2, -c[0]))
NUEVAS_S = []
for i, j in espejo_s(PEQUENAS_S):
    x0, z0 = i * CELDA - 16, j * CELDA - 16
    NUEVAS_S += [(0, x0 + u, z0 + v, 14, (x0, z0, 32)) for v in (18, 0) for u in (0, 18)]
NUEVAS_S += [(1, i * CELDA - 16, j * CELDA - 16, 32, (i * CELDA - 16, j * CELDA - 16, 32)) for i, j in espejo_s(MEDIANAS_S)]
NUEVAS_S += [(2, (i if i > 0 else i - 1) * CELDA - 16, j * CELDA - 16, 72, ((i if i > 0 else i - 1) * CELDA - 16, j * CELDA - 16, 72)) for i, j in espejo_s(GRANDES_S)]
RECINTOS += NUEVAS_S
nivel.update({g: P for *_, g in NUEVAS_S})
for _, x0, z0, lado, _ in NUEVAS_S:
    a, b = idx(x0, z0)
    es_parcela[a:a + lado, b:b + lado] = True
    a, b = idx(x0 + lado // 2, z0 + lado)
    despejo[a - 4:a + 4, b:b + 7] = True  # delante de cada entrada no se planta nada: ahí se lee la placa y se abre el baúl

# --- Relieve: llano hasta la muralla ------------------------------------------------------------------------------------------------
H = np.where(nuevo_s, P + (72 - P) * suave(RAD, 219, 222), H)
SUELO = np.where(nuevo_s, np.round(H).astype(int), SUELO)
for m in (mojado, ocupado, agua, rejilla, camino, en_puentes, umbral, calle, camina, cruce, RONDA, bajo_arco):
    m[nuevo_s] = False
vale[nuevo_s] = ~es_parcela[nuevo_s]
for k, y in enumerate(range(Y0, Y0 + ALTO)):
    fondo = SUELO - y
    capa = np.where(fondo >= 5, I("stone"), np.where(fondo > 0, I("dirt"), I("grass_block"))).astype(np.uint16)
    W[:, k, :] = np.where(nuevo_s, np.where(fondo >= 0, capa, 0), W[:, k, :])

# --- Muralla y puerta sur --------------------------------------------------------------------------------------------------------------
azar_desde(1010001)
Z_PUERTA = SUR + 222
for a, b in zip(*np.nonzero(nuevo_s & (RAD >= BORDE + 1) & (RAD <= BORDE + 3))):
    x, z, r = int(a) - R, int(b) - RZ, int(RAD[a, b])
    al_sur = z - SUR >= BORDE + 1
    lado, g = x if al_sur else z, s(x, z)
    ocupado[a, b] = True
    if al_sur and abs(x + 0.5) < 6:
        continue
    if r == BORDE + 2:
        pilar = lado % 10 == 0 or al_sur and abs(x + 0.5) > BORDE
        for y in range(g - 2, g + 5 + pilar):
            L.pon(x, y, z, "polished_andesite" if pilar else pz.mezcla(rng, [("stone_bricks", 7), ("andesite", 1), ("mossy_stone_bricks", 1)]) if y < g + 3 else "iron_bars")
        if pilar:
            L.pon(x, g + 6, z, "lantern[hanging=false]")
    else:
        for y in range(g + 1, g + (3 if rng.random() < 0.6 else 2)):
            L.pon(x, y, z, pz.mezcla(rng, [("azalea_leaves", 3), ("oak_leaves", 3), ("flowering_azalea_leaves", 2)]))
for t in range(-9, 9):
    for y in range(-1, 14):
        q = math.hypot(t + 0.5, max(0, y - 4))
        if 5.6 < q <= 9.1 and not (y < 1 and q < 6):
            for k in range(-1, 2):
                L.pon(t, 72 + y, Z_PUERTA + k, ["polished_deepslate", "stone_bricks", "stone_bricks", "polished_andesite"][min(3, int(q - 5.6))])

# Muro que marca el límite de cada parcela bajo tierra.
for _, x0, z0, lado, g in NUEVAS_S:
    for t in range(lado + 2):
        for x, z in ((x0 - 1 + t, z0 - 1), (x0 - 1 + t, z0 + lado), (x0 - 1, z0 - 1 + t), (x0 + lado, z0 - 1 + t)):
            for y in range(Y0, P - 1):
                L.pon(x, y, z, "smooth_stone" if (P - y) % 5 else "sea_lantern" if t % 8 == 4 else "light_blue_concrete")

# --- Trazado de las calles --------------------------------------------------------------------------------------------------------------
sin_calle = np.abs(XC) < 18  # la avenida
sin_calle |= (X >= ARTES[0] - 2) & (X <= ARTES[2] + 2) & (Z >= ARTES[1] - 2) & (Z <= ARTES[3] + 2)
for t_, x0, z0, lado, _ in NUEVAS_S:
    if t_ == 2:
        sin_calle |= (X >= x0 - 1) & (X <= x0 + lado) & (Z >= z0 - 1) & (Z <= z0 + lado)
hasta_ronda = nuevo_s & (RAD <= 216) & vale
calle_s = np.zeros_like(calle)
for c in LINEAS_X:
    calle_s |= (np.abs(XC - c) < 2.1) & hasta_ronda & ~sin_calle & (Z >= 222)
for c in LINEAS_S:
    calle_s |= (np.abs(ZC - c) < 2.1) & hasta_ronda & (~sin_calle | (np.abs(XC) < 18) & (c not in (340, 380)))  # las que cortan la avenida pasan de lado a lado
calle_s |= hasta_ronda & (Z >= VIEJO_S) & (Z <= 221)
RONDA_S = nuevo_s & (RAD >= 217) & (RAD <= 219) & (Z > 221) | nuevo_s & (np.abs(XC) > 217) & (RAD >= 217) & (RAD <= 219)
calle |= calle_s
RONDA |= RONDA_S
camina |= calle_s | RONDA_S
for cx in LINEAS_X:
    for cz in [220] + LINEAS_S:
        a, b = idx(cx - 2, cz - 2)
        if calle[a:a + 4, b:b + 4].sum() > 11:
            cruce[a:a + 4, b:b + 4] = True


def baldosa_cruce(dx, dz):
    """Los cruces del barrio llevan una estrella blanca y azul."""
    return "cuarzo" if dx in (-1, 0) and dz in (-1, 0) else "blue_concrete" if dx in (-2, 1) and dz in (-2, 1) else "light_blue_concrete" if (dx in (-1, 0)) == (dz in (-1, 0)) else "claro"


for a, b in zip(*np.nonzero(calle_s)):
    x, z = int(a) - R, int(b) - RZ
    cx, cz = min(LINEAS_X, key=lambda c: abs(x + 0.5 - c)), min([220] + LINEAS_S, key=lambda c: abs(z + 0.5 - c))
    dx, dz = x - cx, z - cz
    largo_x = int(abs(x + 0.5)) + 4 if abs(x + 0.5) < 18 else x  # en la avenida, las luces van a los dos lados del eje
    if cruce[a, b]:
        m = baldosa_cruce(dx, dz)
    elif cz == 220 and dz < 2:  # cinco de ancho
        m = tono({-3: -2, 1: 1}.get(dz, 0), largo_x)
    else:
        m = tono(dx, z) if -2 <= dx <= 1 and not (abs(x + 0.5) < 18) else tono(dz, largo_x)
    losa(x, z, P, m)
for a, b in zip(*np.nonzero(RONDA_S)):
    x, z, r = int(a) - R, int(b) - RZ, int(RAD[a, b])
    t = z if abs(x + 0.5) > 217 else x
    losa(x, z, P, "borde" if r != 218 else LUZ_SUELO if t % 20 == 0 else "medio" if t % 4 == 0 else "claro")

# La puerta: dos peldaños, de lado a lado del arco, hasta el camino de fuera, igual que en las otras tres.
for w in range(-5, 5):
    for r in range(216, 226):
        z, canto = SUR + r, w in (-5, 4)
        if r < 220:
            if not RONDA[idx(w, z)]:
                losa(w, z, P, "borde" if canto else "cuarzo" if w in (-1, 0) else "claro")
        elif r < 222:
            grada(w, z, P - (r - 220), (0, -1))
        else:
            losa(w, z, P - 2, "borde" if canto else "cuarzo" if w in (-1, 0) else "claro")

# --- Parcelas: setos, faroles, entradas y pasajes -----------------------------------------------------------------------------------------
azar_desde(1010101)
TODOS, RECINTOS = RECINTOS, NUEVAS_S
cercar(NUEVAS_S)
RECINTOS = TODOS
for t_, x0, z0, lado, g in NUEVAS_S:
    m_, a_ = x0 + lado // 2, 1 if t_ == 0 else 2
    if t_ or z0 + lado == g[1] + 32:  # las pequeñas del norte de cada celda dan al pasaje
        for x in range(m_ - a_, m_ + a_):
            for z in (z0 + lado, z0 + lado + 1):
                if not camina[idx(x, z)]:
                    losa(x, z, P, "claro")
                    umbral[idx(x, z)] = True
for i, j in espejo_s(PEQUENAS_S):
    x0, z0 = i * CELDA - 16, j * CELDA - 16
    for t in range(-2, 34):
        for u in (14, 15, 16, 17) if t in (-2, -1, 32, 33) else (15, 16):
            for x, z in ((x0 + t, z0 + u), (x0 + u, z0 + t)):
                if not camina[idx(x, z)]:
                    limpiar(x, z, 5)
                    losa(x, z, P, "medio" if u in (14, 17) or t % 4 == 3 else "claro")
                    if t in (-2, -1, 32, 33):
                        umbral[idx(x, z)] = despejo[idx(x, z)] = True
    for t in (-3, 34):
        for u in range(14, 18):
            despejo[idx(x0 + t, z0 + u)] = despejo[idx(x0 + u, z0 + t)] = True
    pasaje(x0, z0, rng.choice(["florido", "cerezo"]))
