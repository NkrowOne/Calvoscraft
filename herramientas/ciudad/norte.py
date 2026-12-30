# Fragmento de ciudad.py: barrio nuevo al norte. El lienzo crece y lo que ya estaba dibujado no se mueve.
NORTE = 120  # tres filas de celdas más allá de la antigua puerta norte
VIEJO_N = -218  # desde aquí hacia el norte se dibuja todo de nuevo; aquí estaban la calle del borde y la muralla
L.ampliar_norte(128)
W, RZ = L.W, L.rz
X, Z = np.meshgrid(np.arange(-R, R), np.arange(-RZ, R), indexing="ij")
XC, ZC = X + 0.5, Z + 0.5
D = np.hypot(XC, ZC)
RAD = np.maximum(np.where(X < 0, -X - 1, X), np.where(Z < 0, -Z - 1 - NORTE, Z))
RAD = np.maximum(RAD, np.where(X < 0, -X - 1, X))


def idx(x, z):
    return int(x) + R, int(z) + RZ


def dentro(x, z):
    return -R <= x < R and -RZ <= z < R


def s(x, z):
    x, z = math.floor(x), math.floor(z)
    return int(SUELO[idx(x, z)]) if dentro(x, z) else 72


def seco(x, z):
    x, z = math.floor(x), math.floor(z)
    return dentro(x, z) and not mojado[idx(x, z)]


def extender(m, v=0):
    return np.concatenate([np.full((2 * R, RZ - R), v, m.dtype), m], 1)


SUELO, H, loma = extender(SUELO, 72), extender(H, 72.0), extender(loma)
mojado, ocupado, despejo, agua, rejilla, camino, en_puentes = (extender(m, False) for m in (mojado, ocupado, despejo, agua, rejilla, camino, en_puentes))
zrio = 5.5 * np.sin(XC / 34) * suave(np.abs(XC), 78, 112)
onda = ruido(XC, ZC, 62, 5, 3)
nuevo = Z <= VIEJO_N

# --- Parcelas nuevas: 15 medianas y 2 grandes. Van al final de la lista, porque el número de cada parcela dice de quién es. -----
MEDIANAS_N = [(i * sx, j) for i, j in ((1, -6), (2, -6), (3, -6), (2, -7), (1, -8), (2, -8), (3, -8)) for sx in (1, -1)] + [(4, -6)]
GRANDES_N = [(4, -8), (-5, -8)]
PARQUES_N = {"ajedrez": (3, -7, 1), "japones": (-3, -7, 1), "invernadero": (5, -6, 1), "lago": (-5, -6, 2)}  # celda y cuántas ocupa a lo largo
cerca_n = lambda c: (c[0] ** 2 + c[1] ** 2, -c[0])
NUEVAS = [(1, i * CELDA - 16, j * CELDA - 16, 32) for i, j in sorted(MEDIANAS_N, key=cerca_n)] + [(2, i * CELDA - 16, j * CELDA - 16, 72) for i, j in GRANDES_N]
NUEVAS = [(t, x0, z0, lado, (x0, z0, lado)) for t, x0, z0, lado in NUEVAS]
# La altura de cada una, en el orden de NUEVAS: es la del mundo ya creado y no puede cambiar, porque hay casas encima.
NIVEL_NUEVAS = {g: y for (*_, g), y in zip(NUEVAS, (73, 74, 73, 73, 74, 73, 74, 74, 74, 75, 75, 74, 74, 75, 74, 75, 73))}
PLAZA_N = (-57, -298, 56, -263)  # x0, z0, x1, z1

# --- Relieve -----------------------------------------------------------------------------------------------
H = np.where(nuevo, P + (72 - P) * suave(RAD, 219, 222), H)


def allanar(x0, z0, x1, z1, n=None, falda=5.0):
    """Como `explanar`, pero sin salir del barrio nuevo; si no se dice la altura, la media."""
    global H
    a, b = idx(x0, z0)
    n = int(round(float(H[a:a + x1 - x0 + 1, b:b + z1 - z0 + 1].mean()))) if n is None else n
    antes = H.copy()
    explanar(x0, z0, x1, z1, n, falda)
    H = np.where(nuevo, H, antes)
    return n


for _, x0, z0, lado, g in NUEVAS:
    nivel[g] = NIVEL_NUEVAS[g]
    allanar(x0, z0, x0 + lado - 1, z0 + lado - 1, nivel[g])
NIVEL_PARQUE = {}
for n_p, (i, j, largo) in PARQUES_N.items():
    NIVEL_PARQUE[n_p] = P
PN = allanar(*PLAZA_N, P + 1)  # un bloque más alta que las calles: ahí está la Gran Calva
RECINTOS += NUEVAS

SUELO = np.where(nuevo, np.round(H).astype(int), SUELO)
for m in (mojado, ocupado, agua, rejilla, camino, despejo):
    m[nuevo] = False
for k, y in enumerate(range(Y0, Y0 + ALTO)):
    fondo = SUELO - y
    capa = np.where(fondo >= 5, I("stone"), np.where(fondo > 0, I("dirt"), I("grass_block"))).astype(np.uint16)
    W[:, k, :] = np.where(nuevo, np.where(fondo >= 0, capa, 0), W[:, k, :])


# --- Muralla y puerta norte ------------------------------------------------------------------------------------
azar_desde(510233)
for a, b in zip(*np.nonzero(nuevo & (RAD >= BORDE + 1) & (RAD <= BORDE + 3))):
    x, z, r = int(a) - R, int(b) - RZ, int(RAD[a, b])
    al_norte = -z - 1 - NORTE >= BORDE + 1
    lado, g = x if al_norte else z, s(x, z)
    ocupado[a, b] = True
    if al_norte and abs(x + 0.5) < 6:
        continue
    if r == BORDE + 2:
        pilar = lado % 10 == 0 or al_norte and abs(x + 0.5) > BORDE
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
                L.pon(t, 72 + y, -222 - NORTE + k, ["polished_deepslate", "stone_bricks", "stone_bricks", "polished_andesite"][min(3, int(q - 5.6))])

# Muro que marca el límite de cada parcela bajo tierra.
for _, x0, z0, lado, g in NUEVAS:
    px, pz_, n = x0 - 1, z0 - 1, nivel[g]
    for t in range(lado + 2):
        for x, z in ((px + t, pz_), (px + t, pz_ + lado + 1), (px, pz_ + t), (px + lado + 1, pz_ + t)):
            for y in range(Y0, min(n, s(x, z)) - 1):
                L.pon(x, y, z, "smooth_stone" if (n - y) % 5 else "sea_lantern" if t % 8 == 4 else "light_blue_concrete")
cercar(NUEVAS)
