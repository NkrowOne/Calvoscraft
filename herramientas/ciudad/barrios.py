# Fragmento de ciudad.py: rellena las zonas verdes, plazoletas de parcelas y vegetación suelta.


def pintar(x, z, b):
    if seco(x, z):
        L.pon(x, s(x, z), z, b)


def planta(x, z, b):
    y = s(x, z)
    if seco(x, z) and not despejo[idx(x, z)] and L.ver(x, y, z) in ("grass_block", "podzol", "moss_block") and L.libre(x, y + 1, z):
        L.pon(x, y + 1, z, b)
        return True
    return False


def alta(x, z, b):
    y = s(x, z)
    if L.libre(x, y + 2, z) and planta(x, z, f"{b}[half=lower]"):
        L.pon(x, y + 2, z, f"{b}[half=upper]")


def disco(cx, cz, r):
    for x in range(int(cx - r) - 1, int(cx + r) + 2):
        for z in range(int(cz - r) - 1, int(cz + r) + 2):
            if math.hypot(x - cx, z - cz) <= r:
                yield x, z


def estanque(cx, cz, r):
    n = min(s(x, z) for x, z in disco(cx, cz, r + 1))
    for x, z in disco(cx, cz, r + 2):
        q = math.hypot(x - cx, z - cz) + (float(onda[idx(x, z)]) - 0.5) * 5
        a, b = idx(x, z)
        if q <= r:
            for y in range(n - 3, int(SUELO[a, b]) + 1):
                L.pon(x, y, z, "water" if n - (2 if q < r - 2 else 1) < y <= n - 1 + 0 else "gravel" if y < n else "air")
            L.pon(x, n - 1, z, "water")
            for y in range(n, int(SUELO[a, b]) + 1):
                L.pon(x, y, z, "air")
            SUELO[a, b] = n - 1
            mojado[a, b] = True
            if rng.random() < 0.12:
                L.pon(x, n, z, "lily_pad")
        elif q <= r + 1.6:
            # La orilla queda a ras del agua para poder salir a pie.
            for y in range(n, int(SUELO[a, b]) + 1):
                L.pon(x, y, z, "air")
            L.pon(x, n - 1, z, "moss_block")
            SUELO[a, b] = n - 1
            if rng.random() < 0.3:
                L.pon(x, s(x, z), z, rng.choice(["mossy_cobblestone", "sand", "gravel"]))
            elif rng.random() < 0.4:
                alta(x, z, rng.choice(["tall_grass", "large_fern"]))


def zona_bosque(cx, cz):
    for _ in range(9):
        x, z = cx + rng.randint(-13, 13), cz + rng.randint(-13, 13)
        rng.choice([lambda: pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["roble", "oscuro", "florido"]), rng.randint(6, 9), rng.uniform(2.8, 4), rng),
                    lambda: pz.abeto(L, x, s(x, z) + 1, z, rng.randint(9, 15), rng)])()
    pz.roca(L, cx + 5, s(cx + 5, cz) + 1, cz, 2.4, rng)


def zona_otono(cx, cz):
    for _ in range(10):
        x, z = cx + rng.randint(-13, 13), cz + rng.randint(-13, 13)
        pz.chopo(L, x, s(x, z) + 1, z, rng.randint(9, 14), rng) if rng.random() < 0.6 else pz.arbol(L, x, s(x, z) + 1, z, "otono", rng.randint(6, 8), 3.2, rng)
    for _ in range(120):
        planta(cx + rng.randint(-15, 15), cz + rng.randint(-15, 15), f"leaf_litter[segment_amount={rng.randint(1, 4)},facing=north]")


def zona_estanque(cx, cz):
    estanque(cx, cz, 9)
    for a in range(5):
        g = a * 72 + rng.randint(-15, 15)
        x, z = round(cx + 13 * math.cos(math.radians(g))), round(cz + 13 * math.sin(math.radians(g)))
        pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["abedul", "cerezo", "florido"]), rng.randint(6, 8), 3.0, rng)
    y = s(cx + 12, cz) + 1
    for x in range(cx + 2, cx + 12):
        for z in (cz - 1, cz, cz + 1):
            L.pon(x, y - 1, z, "spruce_planks") if abs(z - cz) <= 1 else None
    L.pon(cx + 2, y, cz - 1, "spruce_fence")
    L.pon(cx + 2, y + 1, cz - 1, "lantern[hanging=false]")


def zona_cerezos(cx, cz):
    for i in (-9, 0, 9):
        for j in (-9, 0, 9):
            if i or j:
                x, z = cx + i + rng.randint(-1, 1), cz + j + rng.randint(-1, 1)
                pz.arbol(L, x, s(x, z) + 1, z, "cerezo", rng.randint(6, 8), 3.3, rng, 1)
    pz.banco(L, cx - 1, s(cx, cz) + 1, cz, 0)


def zona_huerto(cx, cz):
    n = nivel[(cx // 40 if cx % 40 == 0 else round(cx / 40)), round(cz / 40)]
    for x in range(cx - 14, cx + 15):
        for z in range(cz - 14, cz + 15):
            a, b = idx(x, z)
            for y in range(n, n + 6):
                L.pon(x, y, z, "air") if y > n else None
            for y in range(n - 4, n):
                L.pon(x, y, z, "dirt")
            SUELO[a, b] = n
            orilla_h = abs(x - cx) == 14 or abs(z - cz) == 14
            if orilla_h:
                L.pon(x, n, z, "grass_block")
                if not (abs(x - cx) < 2 and z > cz):
                    L.pon(x, n + 1, z, "oak_fence")
            elif abs(x - cx) < 2 or abs(z - cz) < 2:
                L.pon(x, n, z, "dirt_path")
            elif (x - cx) % 5 == 0:
                L.pon(x, n, z, "water")
            else:
                L.pon(x, n, z, "farmland[moisture=7]")
                c = {(True, True): "wheat[age=7]", (True, False): "carrots[age=7]", (False, True): "beetroots[age=3]", (False, False): "wheat[age=6]"}[x > cx, z > cz]
                L.pon(x, n + 1, z, c)
            ocupado[a, b] = True
    # Espantapájaros calvo.
    L.pon(cx, n, cz, "coarse_dirt")
    for j, b in enumerate(("spruce_fence", "hay_block[axis=y]", "carved_pumpkin[facing=south]")):
        L.pon(cx, n + 1 + j, cz, b)
    for i in (-1, 1):
        L.pon(cx + i, n + 2, cz, "spruce_fence")


def zona_prado(cx, cz):
    for i in range(-14, 15):
        for x, z in ((cx + i, cz - 14), (cx + i, cz + 14), (cx - 14, cz + i), (cx + 14, cz + i)):
            if abs(i) > 1 or z != cz + 14:
                L.si_libre(x, s(x, z) + 1, z, "spruce_fence")
            else:
                L.si_libre(x, s(x, z) + 1, z, "spruce_fence_gate[facing=south,open=false]")
    for _ in range(3):
        x, z = cx + rng.randint(-10, 10), cz + rng.randint(-10, 10)
        for i in range(2):
            for j in range(2):
                L.si_libre(x + i, s(x, z) + 1 + j, z, "hay_block[axis=y]") if rng.random() < 0.8 else None
    pz.arbol(L, cx - 7, s(cx - 7, cz - 6) + 1, cz - 6, "roble", 8, 4, rng)
    meta["animales"].append({"x": cx + 0.5, "y": s(cx, cz) + 1, "z": cz + 0.5, "r": 9, "tipos": ["sheep", "cow", "chicken", "sheep", "pig"]})


def zona_laberinto(cx, cz):
    """Laberinto de setos con premio visual en el centro."""
    n = 15
    m = [[1] * n for _ in range(n)]
    pila = [(7, 7)]
    m[7][7] = 0
    while pila:
        i, j = pila[-1]
        ops = [(di, dj) for di, dj in ((2, 0), (-2, 0), (0, 2), (0, -2)) if 0 < i + di < n - 1 and 0 < j + dj < n - 1 and m[i + di][j + dj]]
        if ops:
            di, dj = rng.choice(ops)
            m[i + di // 2][j + dj // 2] = m[i + di][j + dj] = 0
            pila.append((i + di, j + dj))
        else:
            pila.pop()
    m[7][n - 1] = 0
    y0 = nivel[round(cx / 40), round(cz / 40)]
    for i in range(n):
        for j in range(n):
            for u_ in range(2):
                for v_ in range(2):
                    x, z = cx - 15 + i * 2 + u_, cz - 15 + j * 2 + v_
                    a, b = idx(x, z)
                    for y in range(y0 - 3, y0):
                        L.pon(x, y, z, "dirt")
                    L.pon(x, y0, z, "grass_block" if m[i][j] else rng.choice(["dirt_path", "dirt_path", "gravel"]))
                    for y in range(y0 + 1, y0 + 9):
                        L.pon(x, y, z, (rng.choice(["azalea_leaves", "oak_leaves", "oak_leaves", "flowering_azalea_leaves"]) + "[persistent=true]") if m[i][j] and y < y0 + 4 else "air")
                    SUELO[a, b] = y0
                    ocupado[a, b] = True
    L.pon(cx, y0 + 1, cz, "gold_block")
    L.pon(cx, y0 + 2, cz, "lantern[hanging=false]")


def zona_deporte(cx, cz):
    """Campo de fútbol."""
    n = nivel[round(cx / 40), round(cz / 40)]
    for x in range(cx - 15, cx + 16):
        for z in range(cz - 15, cz + 16):
            a, b = idx(x, z)
            i, k = x - cx, z - cz
            campo = abs(i) <= 10
            for y in range(n - 3, n):
                L.pon(x, y, z, "dirt")
            for y in range(n + 1, n + 9):
                L.pon(x, y, z, "air")
            linea = campo and (abs(i) == 10 or abs(k) == 14 or k == 0 or 3.4 < math.hypot(i, k) <= 4.3 or abs(i) == 5 and abs(k) >= 10 or abs(k) == 10 and abs(i) <= 5)
            L.pon(x, n, z, "white_concrete" if linea and abs(k) <= 14 else ("green_concrete_powder" if (k // 3) % 2 else "green_concrete") if campo and abs(k) <= 14 else "terracotta" if abs(i) <= 12 else "grass_block")
            SUELO[a, b], ocupado[a, b] = n, True
    for sg in (-1, 1):
        for i in range(-3, 4):
            for y in range(1, 4):
                if abs(i) == 3 or y == 3:
                    L.pon(cx + i, n + y, cz + sg * 14, "white_concrete")
                L.pon(cx + i, n + y, cz + sg * 15, "iron_bars")
        for k in range(-9, 10):
            for q in range(3):
                L.pon(cx + sg * (13 + q), n + 1 + q, cz + k, "light_gray" + f"_concrete_stairs[facing={'east' if sg > 0 else 'west'},half=bottom,shape=straight]")
                for y in range(1, 1 + q):
                    L.pon(cx + sg * (13 + q), n + y, cz + k, "white_concrete")


def zona_flores(cx, cz):
    tonos = [["cornflower", "blue_orchid", "allium"], ["white_tulip", "oxeye_daisy", "azure_bluet"], ["pink_tulip", "allium", "peony"], ["dandelion", "orange_tulip", "poppy"]]
    for x in range(cx - 15, cx + 16):
        for z in range(cz - 15, cz + 16):
            q = math.hypot(x - cx, z - cz)
            g = int((math.atan2(z - cz, x - cx) + math.pi) / math.tau * 8 + q / 6) % 4
            if q < 3:
                continue
            if abs(q % 6 - 5.4) < 0.7:
                pintar(x, z, rng.choice(["dirt_path", "gravel"]))
            elif q < 15 and rng.random() < 0.75:
                f = rng.choice(tonos[g])
                alta(x, z, "peony") if f == "peony" else planta(x, z, f)
    pz.arbol(L, cx, s(cx, cz) + 1, cz, "cerezo", 9, 4.8, rng, 4)


TIPOS = [zona_estanque, zona_cerezos, zona_prado, zona_bosque, zona_flores, zona_laberinto, zona_otono, zona_huerto, zona_deporte]
for n_z, (i, j) in enumerate(ZONAS):
    TIPOS[n_z % len(TIPOS)](i * CELDA, j * CELDA)

# Setos, farolas y entrada de cada parcela.
azar_desde(296948)
for x0, z0, lado in GRUPOS:
    if any(q[0] == 0 and q[4] == (x0, z0, lado) for q in RECINTOS):
        # Paso en cruz entre las cuatro parcelas pequeñas.
        for t in range(-2, lado + 2):
            for u in (15, 16):
                for x, z in ((x0 + t, z0 + u), (x0 + u, z0 + t)):
                    if s(x, z) >= nivel[x0, z0, lado] - 1:
                        pintar(x, z, pz.mezcla(rng, ACERA))
                        ocupado[idx(x, z)] = True

def cercar(recintos):
    """Setos, faroles de esquina y camino de entrada de cada parcela."""
    for tam, x0, z0, lado, g in RECINTOS:
        n = nivel[g]
        paso = {0: 1.6, 1: 3.6, 2: 4.6}[tam]
        for t in range(-1, lado + 1):
            for x, z in ((x0 + t, z0 - 1), (x0 + t, z0 + lado), (x0 - 1, z0 + t), (x0 + lado, z0 + t)):
                esquina = t in (-1, lado)
                if esquina or tam == 2 and t in (17, 54):
                    L.pon(x, n + 1, z, "stone_brick_wall")
                    L.pon(x, n + 2, z, "lantern[hanging=false]")
                elif abs(t + 0.5 - lado / 2) > paso and s(x, z) >= n - 1:
                    L.pon(x, n, z, "grass_block")
                    L.pon(x, n + 1, z, rng.choice(["oak_leaves", "oak_leaves", "azalea_leaves", "flowering_azalea_leaves"]) + "[persistent=true]")
                if not esquina:
                    ocupado[idx(x, z)] = True
        medio = lado // 2
        for x in range(x0 + medio - (1 if tam == 0 else 2), x0 + medio + (1 if tam == 0 else 2)):
            for z in range(z0 + lado, z0 + lado + (1 if tam == 0 else 3)):
                pintar(x, z, "smooth_stone")
                ocupado[idx(x, z)] = True
        a, b = idx(x0, z0)
        ocupado[a:a + lado, b:b + lado] = True


cercar(RECINTOS)

# Farolas y árboles por las calles.
for k in range(-5, 5):
    c = 40 * k + 20
    for t in range(-200, 201, 20):
        for x, z, br in ((c + 3, t + 8, "west"), (t + 8, c + 3, "north")):
            a, b = idx(x, z)
            if not (abs(x) < 101 and abs(z) < 141) and seco(x, z) and not ocupado[a, b] and L.libre(x, s(x, z) + 1, z):
                md.farola(L, x, s(x, z) + 1, z, brazo=br)
                ocupado[a, b] = True
for lado in (-1, 1):
    for t in range(46, 206, 9):
        x = lado * t
        for q in (-13, 13):
            z = int(round(float(zrio[idx(x, 0)]))) + q
            a, b = idx(x, z)
            if seco(x, z) and not ocupado[a, b] and not camino[a, b] and L.libre(x, s(x, z) + 1, z) and abs(t - 66) > 5:
                if t % 2 == 0:
                    md.farola(L, x, s(x, z) + 1, z, brazo="north" if q > 0 else "south")
                elif t > 98:
                    pz.arbol(L, x, s(x, z) + 1, z, "cerezo" if lado > 0 else "roble", 6, 2.8, rng)
                ocupado[a, b] = True
    for t in range(146, 214, 9):
        z = lado * t
        for x in (-8, 7):
            if t % 2 == 0:
                md.farola(L, x, s(x, z) + 1, z, brazo="east" if x < 0 else "west")
            else:
                pz.arbol(L, x + (3 if x > 0 else -3), s(x, z) + 1, z, "abedul" if lado > 0 else "florido", 7, 3, rng)
# Farolas y árboles de las aceras del centro.
for sx in (-1, 1):
    for z in (-56, -38, -28, -13, 13, 28, 38, 56):
        for q, br in ((62, "east"), (70, "west")):
            x = sx * q if sx > 0 else -q - 1
            a, b = idx(x, z)
            if seco(x, z) and not despejo[idx(x, z)] and L.libre(x, s(x, z) + 1, z):
                md.farola(L, x, s(x, z) + 1, z, brazo=br if sx > 0 else {"east": "west", "west": "east"}[br])

# Lomas: arboledas sueltas, sin tapar los carteles desde la plaza.
azar_desde(400719)
ma, mb = np.nonzero((loma > 2) & ~ocupado & ~mojado)
orden = list(range(len(ma)))
rng.shuffle(orden)
puestos = []
for o in orden:
    x, z = int(ma[o]) - R, int(mb[o]) - R
    if len(puestos) > 110:
        break
    tapa = abs(x) < 66 and -95 < z < 0 or abs(x) < 80 and 0 < z < 108 or abs(x) < 13
    if tapa or any((x - p) ** 2 + (z - q) ** 2 < 42 for p, q in puestos):
        continue
    puestos.append((x, z))
    pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["roble", "florido", "abedul", "roble", "oscuro"]), rng.randint(6, 9), rng.uniform(2.8, 4), rng)
# Setos floridos al pie de los carteles.
for x in range(-72, 73):
    for z in (TZ + 2, TZ + 3, CZ - 5, CZ - 4, CZ + 5):
        if abs(x) < (60 if z < 0 else 72) and rng.random() < 0.55 and not ocupado[idx(x, z)] and L.libre(x, s(x, z) + 1, z):
            L.pon(x, s(x, z) + 1, z, rng.choice(["azalea_leaves", "flowering_azalea_leaves", "oak_leaves"]))

azar_desde(811617)
sueltos = [(43, 25, "florido", 7, 3), (-43, 25, "roble", 7, 3), (42, -26, "abedul", 7, 2.6), (-42, -26, "roble", 6, 2.6), (36, -44, "roble", 8, 3.6), (-36, -44, "cerezo", 8, 3.6), (36, 44, "cerezo", 7, 3),
           (22, -44, "florido", 6, 2.6), (-101, 34, "roble", 7, 3.4), (-66, 62, "florido", 7, 3), (64, 62, "roble", 7, 3.2), (64, -61, "abedul", 7, 3), (-64, -61, "florido", 7, 3)]
for x, z, t, h, r in sueltos:
    if seco(x, z) and not any(ocupado[idx(x + i, z + k)] for i in (-2, 0, 2) for k in (-2, 0, 2)):
        pz.arbol(L, x, s(x, z) + 1, z, t, h, r, rng, 3 if h > 7 else 0)
azar_desde(848754)
for _ in range(420):
    x, z = rng.randint(-250, 250), rng.randint(-250, 250)
    a, b = idx(x, z)
    if RAD[a, b] < 230 or ocupado[a, b]:
        continue
    pz.arbol(L, x, s(x, z) + 1, z, rng.choice(["roble", "florido", "abedul"]), rng.randint(5, 8), rng.uniform(2.4, 3.4), rng) if rng.random() < 0.5 else None

# Hierba y flores en todo lo que siga siendo césped.
manchas = ruido(XC, ZC, 11, 61, 2)
tipo_f = ruido(XC, ZC, 26, 62, 2)
for a in range(2 * R):
    for b in range(2 * R):
        if ocupado[a, b] or mojado[a, b] or D[a, b] < 44:
            continue
        x, z = a - R, b - R
        q, m = rng.random(), manchas[a, b]
        if m > 0.56 and q < 0.38:
            planta(x, z, pz.FLORES[int(tipo_f[a, b] * 19) % len(pz.FLORES)])
        elif q < 0.24:
            planta(x, z, "short_grass")
        elif q < 0.28:
            alta(x, z, "tall_grass")
        elif q < 0.295:
            planta(x, z, rng.choice(["fern", "bush", "firefly_bush"]))
# Luz tenue por el pueblo: que de noche se vea sin llenarlo todo de farolas.
for a in range(R - 104, R + 104, 9):
    for b in range(R - 60, R + 61, 9):
        L.si_libre(a - R, int(SUELO[a, b]) + 3, b - R, "light[level=9]")

exec((Path(__file__).parent / "detalles.py").read_text())

# Paseos de los vecinos: bucles de puntos (x, y, z) a paso de medio bloque.
def bucle(puntos):
    sal_p = []
    for (xa, za), (xb, zb) in zip(puntos, puntos[1:] + puntos[:1]):
        n = max(1, int(math.hypot(xb - xa, zb - za) * 2))
        for t in range(n):
            sal_p.append((xa + (xb - xa) * t / n, za + (zb - za) * t / n))
    return sal_p


meta["_paseos"] = [
    bucle([(42 * math.cos(math.radians(g)), 42 * math.sin(math.radians(g))) for g in range(0, 360, 6)]),
    bucle([(41.4 * math.cos(math.radians(-g)), 41.4 * math.sin(math.radians(-g))) for g in range(0, 360, 6)]),
    bucle([(2.5, 25), (2.5, 44), (-2.5, 44), (-2.5, 25)]),
    bucle([(2.5, -24), (2.5, -52), (-2.5, -52), (-2.5, -24)]),
    bucle([(61.3, -56), (61.3, -13), (70.6, -13), (70.6, -56)]),
    bucle([(61.3, 13), (61.3, 56), (70.6, 56), (70.6, 13)]),
    bucle([(-61.3, -56), (-61.3, -13), (-70.6, -13), (-70.6, -56)]),
    bucle([(-61.3, 13), (-61.3, 56), (-70.6, 56), (-70.6, 13)]),
    bucle([(46, 7.6), (60, 7.6), (60, 7), (46, 7)]),
    bucle([(-74, -7.4), (-98, -7.4), (-98, -8), (-74, -8)]),
    bucle([(7.5 * math.cos(math.radians(g)), 7.7 + 5.2 * math.sin(math.radians(g))) for g in range(0, 360, 15)]),
]
for camino_v in meta.pop("_paseos"):
    lista = []
    for x, z in camino_v:
        for y in range(s(x, z) + 4, s(x, z) - 3, -1):
            b = L.ver(math.floor(x), y, math.floor(z))
            if b != "air" and not any(k in b for k in ("light[", "grass[", "short", "tall", "flower", "lantern", "leaves")):
                lista.append([round(x, 2), y + (0.5 if "_slab[type=bottom]" in b else 1), round(z, 2)])
                break
    meta["paseos"].append(lista)
