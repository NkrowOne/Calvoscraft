# Fragmento de ciudad.py: la salida del túnel del norte a la avenida y las dos plazas donde irán las próximas esculturas.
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
# A los dos lados del lago del sur, delante de «Calvos.gg» y mirando a la plaza. En cada una cabe una obra de 12 x 12 y 16 de alto, con cuatro peanas.
# Hasta que se haga, son una plaza llana sin nada encima, con la corona de la ciudad en el suelo, del derecho para quien llega de la plaza.
G_ESC = 74
ESCULTURAS = [(36, 67), (-36, 67)]
CORONA_SUELO = ["............", "............", "..#..##..#..", "..#..##..#..", "..##.##.##..", "..########..", "..########..", "..########..", "............", "..########..", "............", "............"]
for cx, cz in ESCULTURAS:
    x0, x1, z0, z1 = cx - 9, cx + 8, cz - 19, cz + 8  # 18 de ancho; al norte, 10 más de frente
    lado_i = 1 if cx < 0 else -1  # hacia dónde queda el lago
    # Al otro lado del lago están el Arcade y los juguetes: el frente es más estrecho para no comerse su acera.
    en_plaza = lambda x, z: z0 <= z <= z1 and x0 <= x <= x1 and (z >= cz - 9 or lado_i * (x + 0.5 - cx) > -2)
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
    # El paseo hasta el anillo de la plaza, por el lado del lago.
    xa = cx + lado_i * 5 - 2
    for z in range(z0 - 1, 24, -1):
        fila_p = [(x, z) for x in range(xa, xa + 4)]
        if any(L.ver(x, s(x, z), z).split("[")[0] in PASEABLE for x, z in fila_p):
            break
        h = G_ESC if z > z0 - 5 else max(G_ESC, min(round(2 * float(np.median([altura(*c) for c in fila_p]))) / 2, 75))
        for n_, (x, z) in enumerate(fila_p):
            losa(x, z, h, "borde" if n_ in (0, 3) else "claro" if (x // 2 + z // 2) % 2 else "medio")
