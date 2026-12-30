# Fragmento de ciudad.py: lo que se planta en las calles del barrio del sur, el campo de fuera y el repaso final.
ALAMEDAS_S = {-180: "farolillos", -140: "abedul", -100: "olivo", -60: "pergola", -20: "naranjo", 20: "naranjo", 60: "pergola", 100: "olivo", 140: "cerezo", 180: "farolillos"}
for n_l, c in enumerate(LINEAS_X):
    for k in range(6, 13):
        calle_ns(n_l, c, k, ALAMEDAS_S[c])
ARBOLES_Z = ["florido", "naranjo", "olivo", "roble"]
for n_l, c in enumerate([220] + LINEAS_S):
    for k in range(-5, 6):
        calle_eo(20 + n_l, c, k)
esquinas([220] + LINEAS_S)
azar_desde(1030001)
junto_a_la_muralla(nuevo_s)

# --- Fuera de la muralla: el camino, árboles sueltos y hierba -------------------------------------------------------------------------------
azar_desde(1030101)
puestos = []
for _ in range(900):
    x, z = rng.randint(-250, 250), rng.randint(VIEJO_S + 14, RS - 7)
    if RAD[idx(x, z)] >= 232 and nuevo_s[idx(x, z)] and all((x - p) ** 2 + (z - q) ** 2 > 260 for p, q in puestos) and abs(x) > 14:
        puestos.append((x, z))
        pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["roble", "florido", "abedul"]), rng.randint(5, 8), rng.uniform(2.4, 3.4), rng)
for z in range(SUR + 226, RS - 16):
    for x in range(-5, 5):
        losa(x, z, s(x, z), "borde" if x in (-5, 4) else "claro" if (x // 2 + z // 2) % 2 else "medio")
manchas, tipo_f = ruido(XC, ZC, 11, 61, 2), ruido(XC, ZC, 26, 62, 2)
for a, b in zip(*np.nonzero(nuevo_s & ~ocupado & ~mojado & ~es_parcela & ~camina)):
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

# --- Repaso: los árboles nuevos, con las mismas reglas que los demás, y la ciudad de siempre, intacta -----------------------------------------
ARBOLES_CIUDAD += L.arboles
exec((Path(__file__).parent / "arboledas.py").read_text())
W[:, :, :VIEJA.shape[2]] = VIEJA
# Luz de noche en calles y jardines, y dentro del palacio.
for x in range(-216, 217, 9):
    for z in range(VIEJO_S + 3, SUR + 217, 9):
        if not es_parcela[idx(x, z)]:
            L.si_libre(x, s(x, z) + 5, z, "light[level=13]")
for u in (18, 25, 32, 38):
    for z in (390, 396, 403, 409):
        for x in (u, -1 - u):
            L.si_libre(x, P + 6, z, "light[level=14]")
for u in (3, 9):
    for z in (391, 400, 408):
        for y in (P + 7, P + 13, P + 21, P + 28):
            for x in (u, -1 - u):
                L.si_libre(x, y, z, "light[level=14]")
