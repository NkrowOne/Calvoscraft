# Fragmento de ciudad.py: la salida del túnel del norte a la avenida y las tres plazas donde irán las próximas esculturas.
azar_desde(820001)

# --- Salida del norte: del túnel a la avenida, a todo lo ancho y de medio en medio bloque ---------------------------------------------
Z_CALLE = -139  # primera fila de la calle a la que sale
for z in range(Z_CALLE + 1, -126):
    h = 76 - 0.5 * ((z - Z_CALLE - 1) // 3)
    for x in range(-5, 5):
        if z == Z_CALLE + 1 and x in (-5, -4, 4):
            continue  # el seto y los dos árboles que enmarcan la salida
        losa(x, z, h, "borde" if x in (-5, 4) else "cuarzo" if x in (-1, 0) else "claro" if (x // 2 + z // 2) % 2 else "medio")

# --- Plazas de las esculturas ---------------------------------------------------------------------------------------------------
# Dos, a los lados del lago del sur, delante de «Calvos.gg»; la tercera, en un jardín del Barrio Sur. Las tres miran al norte.
# En cada una cabe una obra de 12 x 12 y 18 de alto, con cuatro peanas. Hasta que se haga, son una plaza llana sin nada encima, con la corona de la ciudad en el suelo, del derecho para quien llega de la plaza.
ESCULTURAS = [(36, 67, 74), (-36, 67, 74), (-80, 201, 73)]  # centro y altura del suelo
JARDIN = ESCULTURAS[2]
# El jardín ocupa el prado que había detrás de la parcela 60: fuera la valla, la paja y los animales.
for x in range(JARDIN[0] - 15, JARDIN[0] + 15):
    for z in range(JARDIN[1] - 16, JARDIN[1] + 14):
        limpiar(x, z, 18, True)
meta["animales"] = [a for a in meta["animales"] if math.dist((a["x"], a["z"]), JARDIN[:2]) > 16]
CORONA_SUELO = ["............", "............", "..#..##..#..", "..#..##..#..", "..##.##.##..", "..########..", "..########..", "..########..", "............", "..########..", "............", "............"]
for cx, cz, G_ESC in ESCULTURAS:
    x0, x1, z0, z1 = cx - 9, cx + 8, cz - 19, cz + 8  # 18 de ancho; al norte, 10 más de frente
    lado_i = 1 if cx < 0 else -1  # hacia dónde queda el lago
    # Al otro lado del lago están el Arcade y los juguetes: el frente es más estrecho para no comerse su acera.
    en_plaza = lambda x, z: z0 <= z <= z1 and x0 <= x <= x1 and (z >= cz - 9 or (abs(x + 0.5 - cx) < 3 if cz == JARDIN[1] else lado_i * (x + 0.5 - cx) > -2))
    # El césped de alrededor sube o baja de bloque en bloque hasta la plaza.
    for d in range(1, 7):
        for x in range(x0 - d, x1 + d + 1):
            for z in range(z0 - d, z1 + d + 1):
                cerca_p = lambda n_: any(en_plaza(x + a, z + b) for a in range(-n_, n_ + 1) for b in range(-n_, n_ + 1))
                if not cerca_p(d) or cerca_p(d - 1) or L.ver(x, s(x, z), z) not in ("grass_block", "moss_block") or mojado[idx(x, z)]:
                    continue
                y = max(G_ESC - d, min(G_ESC + d - 1, s(x, z)))
                if y != s(x, z) and not any("log" in L.ver(x, s(x, z) + k, z) for k in (0, 1, 2)):
                    tierra(x, z, y, L.ver(x, s(x, z), z))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not en_plaza(x, z):
                continue
            limpiar(x, z, 18, True)
            i, k = x - (cx - 6), z - (cz - 6)
            borde = next(n_ for n_ in range(20) if not all(en_plaza(x + a * (n_ + 1), z + b * (n_ + 1)) for a in (-1, 0, 1) for b in (-1, 0, 1)))
            if borde == 0:
                m = "polished_deepslate"
            elif borde == 1 and (z1 - z) % 8 == 1 and (z < z1 - 1 or min(x - x0, x1 - x) == 1):
                m = "ochre_froglight"
            elif 0 <= i < 12 and 0 <= k < 12:
                m = "yellow_concrete" if CORONA_SUELO[11 - k][i] == "#" else "smooth_quartz" if min(i, k, 11 - i, 11 - k) == 0 else "deepslate_tiles"
            else:
                m = LOSA["claro" if (x // 2 + z // 2) % 2 else "medio"]
            antes = s(x, z)
            for y in range(min(antes, G_ESC - 3), G_ESC):
                L.pon(x, y, z, "stone")
            for y in range(G_ESC + 1, max(antes, G_ESC) + 18):
                L.pon(x, y, z, "air")
            L.pon(x, G_ESC, z, m)
            SUELO[idx(x, z)], ocupado[idx(x, z)] = G_ESC, True
    if cz == JARDIN[1]:
        continue
    # El paseo hasta el anillo de la plaza, por el lado del lago.
    xa = cx + lado_i * 5 - 2
    for z in range(z0 - 1, 24, -1):
        fila_p = [(x, z) for x in range(xa, xa + 4)]
        if any(L.ver(x, s(x, z), z).split("[")[0] in PASEABLE for x, z in fila_p):
            break
        h = G_ESC if z > z0 - 5 else max(G_ESC, min(round(2 * float(np.median([altura(*c) for c in fila_p]))) / 2, 75))
        for n_, (x, z) in enumerate(fila_p):
            losa(x, z, h, "borde" if n_ in (0, 3) else "claro" if (x // 2 + z // 2) % 2 else "medio")

# --- El jardín de la tercera ----------------------------------------------------------------------------------------------------
cx, cz, G_ESC = JARDIN
# Por detrás, una senda hasta el arco que da al paseo de la muralla.
for z in range(cz + 9, cz + 15):
    for x in range(cx - 2, cx + 2):
        losa(x, z, G_ESC, "borde" if x in (cx - 2, cx + 1) else "claro" if (x // 2 + z // 2) % 2 else "medio")
# Árboles a los lados y al fondo. Las ramas que asoman sobre la plaza se quitan: ahí va la obra.
for i, k, tipo, h, r in ((-13, -9, "roble", 9, 3.4), (12, -9, "roble", 9, 3.4), (-14, 0, "abedul", 9, 3), (13, 0, "abedul", 9, 3), (-13, 9, "roble", 10, 3.6), (12, 9, "roble", 10, 3.6), (-6, 13, "abedul", 9, 3), (5, 13, "abedul", 9, 3)):
    if L.ver(cx + i, G_ESC, cz + k) in ("grass_block", "moss_block", "dirt"):
        pz.arbol(L, cx + i, s(cx + i, cz + k) + 1, cz + k, tipo, h, r, rng)
for x in range(cx - 9, cx + 9):
    for z in range(cz - 9, cz + 9):
        limpiar(x, z, 18, True)
# Alrededor, un seto bajo; delante de él, amapolas, helechos y alguna piedra con musgo.
for x in range(cx - 15, cx + 15):
    for z in range(cz - 16, cz + 14):
        if L.ver(x, s(x, z), z) not in ("grass_block", "moss_block") or not L.libre(x, s(x, z) + 1, z):
            continue
        y = s(x, z)
        fuera = max(cx - 9 - x, x - cx - 8, cz - 9 - z, z - cz - 8)  # a cuántos bloques queda de la plaza
        senda = min(abs(x - cx + 3), abs(x - cx - 3)) if z < cz - 9 else 9
        if x in (cx - 15, cx + 14) or z in (cz - 16, cz + 13) and abs(x + 0.5 - cx) > 3:
            L.pon(x, y + 1, z, pz.mezcla(rng, SETO) + HOJA)
            continue
        q = rng.random()
        if (fuera == 1 or senda == 0) and q < 0.8:
            L.pon(x, y + 1, z, "poppy" if q < 0.42 else "fern" if q < 0.6 else "oxeye_daisy" if q < 0.7 else "short_grass")
        elif q < 0.03:
            L.pon(x, y + 1, z, "mossy_cobblestone" if q < 0.018 else "mossy_stone_bricks")
        elif q < 0.12:
            L.pon(x, y, z, "moss_block")
        elif q < 0.2:
            L.pon(x, y + 1, z, "poppy")
        elif q < 0.4:
            L.pon(x, y + 1, z, "fern" if q < 0.28 else "short_grass")
        elif q < 0.42:
            L.pon(x, y + 1, z, "firefly_bush")
for i, k, mira in ((-4, -13, "east"), (3, -13, "west")):
    banco_paseo([(cx + i, cz + k), (cx + i, cz + k + 1), (cx + i, cz + k + 2)], mira)
for i, k in ((-4, -10), (3, -10), (-4, 11), (3, 11)):
    md.farola(L, cx + i, s(cx + i, cz + k) + 1, cz + k)
