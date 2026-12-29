# Fragmento de ciudad.py: calles, pasajes y paseos entre parcelas, en toda la ciudad.
#
# Entre dos celdas hay ocho bloques: seto, bordillo, cuatro de camino, bordillo y seto. Contados desde el eje c de la calle
# son -4, -3, -2..1, 2 y 3. Todo lo que se planta va en los bordillos y las copas nunca entran en una parcela.
LINEAS_X = [40 * k + 20 for k in range(-5, 5)]  # calles de norte a sur
LINEAS_Z = [40 * k + 20 for k in range(-8, 5)]  # calles de este a oeste
LOSA = {"claro": "smooth_stone", "medio": "polished_andesite", "borde": "polished_deepslate", "ladrillo": "stone_bricks", "cuarzo": "smooth_quartz"}
MEDIA = {**LOSA, "ladrillo": "stone_brick"}
es_parcela = np.zeros_like(mojado)
for _, x0, z0, lado, _ in RECINTOS:
    a, b = idx(x0, z0)
    es_parcela[a:a + lado, b:b + lado] = True
# Delante de cada entrada no se planta nada: ahí se lee la placa y se abre el baúl.
for _, x0, z0, lado, _ in RECINTOS:
    a, b = idx(x0 + lado // 2, z0 + lado)
    despejo[a - 4:a + 4, b:b + 7] = True


def boca(cx, cz, ux, uz, medio=16):
    """Paso de un pasaje, un parque o la plaza a la calle de al lado: cuatro filas de (dentro, seto, bordillo, calle)."""
    sitio = lambda w, d: (cx + w, cz + (d if uz > 0 else -d - 1)) if uz else (cx + (d if ux > 0 else -d - 1), cz + w)
    return [[sitio(w, d) for d in range(medio - 1, medio + 3)] for w in (-2, -1, 0, 1)]


CUATRO = ((0, 1), (0, -1), (1, 0), (-1, 0))
BOCAS_PASAJE = [boca(i * CELDA, j * CELDA, *u) for i, j in espejo(PEQUENAS) for u in CUATRO]
BOCAS_PARQUE = [boca(i * CELDA, j * CELDA, *u) for n_z, (i, j) in enumerate(ZONAS) for u in CUATRO if n_z % 9 not in (2, 5, 7, 8) or n_z % 9 != 8 and u == (0, 1)]
BOCAS_NORTE = [boca(i * CELDA + CELDA // 2 * (n - 1), j * CELDA, *u, 16 + CELDA // 2 * (n - 1) * (u[0] != 0)) for i, j, n in PARQUES_N.values() for u in CUATRO] + [boca(0, -280, sg, 0, 56) for sg in (1, -1)]
for filas_ in BOCAS_PASAJE + BOCAS_PARQUE + BOCAS_NORTE:
    for x, z in (q for fila in filas_ for q in fila[1:]):
        despejo[idx(x, z)] = True


def altura(x, z):
    """Altura a la que se pisa, contando las medias losas."""
    y = s(x, z)
    return y + 0.5 * ("_slab[type=bottom]" in L.ver(x, y + 1, z))


def limpiar(x, z, hasta=9, hojas=False):
    """Quita lo que haya sobre el suelo; las copas de los árboles vecinos se respetan."""
    y = s(x, z)
    for j in range(1, hasta + 1):
        if hojas or j < 4 or "leaves" not in L.ver(x, y + j, z):
            L.pon(x, y + j, z, "air")


def losa(x, z, h, m):
    """Pone el suelo a la altura h (de medio en medio bloque) con el material m."""
    limpiar(x, z, 4)
    y, antes = math.floor(h), s(x, z)
    for yy in range(y - 3, y):
        L.pon(x, yy, z, "stone")
    for yy in range(y + 1, max(y + 4, antes) + 1):
        L.pon(x, yy, z, "air")
    L.pon(x, y, z, LOSA.get(m, m))
    if h > y:
        L.pon(x, y + 1, z, f"{MEDIA.get(m, 'smooth_stone')}_slab[type=bottom]")
    SUELO[idx(x, z)], ocupado[idx(x, z)] = y, True


def tierra(x, z, y, arriba="grass_block"):
    limpiar(x, z, 8)
    antes = s(x, z)
    for yy in range(min(y - 3, antes), y):
        L.pon(x, yy, z, "dirt")
    for yy in range(y + 1, max(y + 3, antes) + 1):
        L.pon(x, yy, z, "air")
    L.pon(x, y, z, arriba)
    SUELO[idx(x, z)] = y


# --- Trazado: qué celdas son calle --------------------------------------------------------------------------
calle = np.zeros_like(mojado)
vale = ~mojado & ~en_puentes & ~es_parcela
for x0, z0, x1, z1 in LATERALES:  # los chalés y las canchas llegan hasta la calle de al lado
    vale &= ~((X >= x0) & (X <= x1) & (Z >= z0) & (Z <= z1))
antigua = rejilla & (RAD < 215)
borde_viejo = np.zeros_like(calle)  # la calle que iba junto a la muralla norte, que ahora es un bordillo
borde_viejo[:, idx(0, -217)[1]:idx(0, -214)[1]] = True
for c in LINEAS_X:
    borde_viejo &= ~(np.abs(XC - c) < 2.1)
antigua &= ~borde_viejo
en_norte = nuevo & (RAD < 215)
for x0, z0, x1, z1 in [PLAZA_N] + [(i * CELDA - 18, j * CELDA - 17, i * CELDA + 17 + CELDA * (n - 1), j * CELDA + 16) for i, j, n in PARQUES_N.values()] + [(x0 - 1, z0 - 1, x0 + l, z0 + l) for t, x0, z0, l, _ in NUEVAS if t == 2]:
    en_norte &= ~((X >= x0) & (X <= x1) & (Z >= z0) & (Z <= z1))
for eje, lineas in ((XC, LINEAS_X), (ZC, LINEAS_Z)):
    for c in lineas:
        calle |= (np.abs(eje - c) < 2.1) & en_norte
calle |= antigua & ~nuevo
calle &= vale
RONDA = (RAD >= 217) & (RAD <= 219) & vale  # paseo junto a la muralla
avenida = (X >= -5) & (X <= 4) & ((Z >= 143) & (Z <= 217) | (Z <= -143) & (Z >= -217 - NORTE)) & ~((Z >= PLAZA_N[1]) & (Z <= PLAZA_N[3]))

# Tramos de avenida entre calles: cada uno, de 32 x 32, queda a una sola altura.
TRAMOS = [(144 + 40 * k, 175 + 40 * k) for k in (0, 1)] + [(-176, -145), (-216, -185), (-256, -225), (-336, -305)]
nivel_tramo = {}
for z0, z1 in TRAMOS:
    a, b = idx(-5, z0)
    nivel_tramo[z0] = int(round(float(np.mean([altura(x, z) for x in (-3, 0, 2) for z in range(z0, z1 + 1, 4)]))))

# --- Alturas: a lo ancho, la calle es llana; a lo largo sube medio bloque como mucho ---------------------------------------
camina = calle | RONDA | avenida
A = np.zeros(SUELO.shape)
for a, b in zip(*np.nonzero(camina)):
    A[a, b] = altura(int(a) - R, int(b) - RZ)
fija = np.zeros_like(camina)
for z0, z1 in TRAMOS:
    a, b = idx(-5, z0)
    A[a:a + 10, b:b + z1 - z0 + 1] = nivel_tramo[z0]
    fija[a:a + 10, b:b + z1 - z0 + 1] = True
# Junto a cada entrada, a la altura de la parcela.
for _, x0, z0, lado, g in RECINTOS:
    a, b = idx(x0 + lado // 2 - 2, z0 + lado + 1)
    m = (calle | RONDA)[a:a + 4, b:b + 4]
    A[a:a + 4, b:b + 4][m] = nivel[g]
    fija[a:a + 4, b:b + 4] |= m
# Delante de los chalés y de las canchas, a medio bloque de su suelo.
for (x0, z0, x1, z1), n in zip(LATERALES, niveles_lat):
    a, b = idx(98 if x0 > 0 else -102, z0 + 1)
    trozo = (slice(a, a + 4), slice(b, b + z1 - z0 - 1))
    m = calle[trozo] & ~fija[trozo]
    A[trozo] = np.where(m, n - 0.5, A[trozo])
    fija[trozo] |= m


def allanar_ancho():
    global A
    for c in LINEAS_X:
        a = c - 2 + R
        m = calle[a:a + 4].all(0)
        A[a:a + 4] = np.where(m, A[a:a + 4].mean(0), A[a:a + 4])
    for c in LINEAS_Z:
        b = c - 2 + RZ
        m = calle[:, b:b + 4].all(1)
        A[:, b:b + 4] = np.where(m[:, None], A[:, b:b + 4].mean(1, keepdims=True), A[:, b:b + 4])


A0 = A.copy()
for _ in range(60):
    suma, n_v = A * camina, camina.astype(float)
    for d, eje in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        suma = suma + np.roll(A * camina, d, eje)
        n_v = n_v + np.roll(camina, d, eje)
    A = np.where(camina & ~fija, suma / np.maximum(n_v, 1), A)
    allanar_ancho()
    A = np.where(fija, A0, A)
A = np.round(A * 2) / 2

# --- Pavimento ------------------------------------------------------------------------------------------------
azar_desde(610001)
LUZ_SUELO = "ochre_froglight[axis=y]"
cruce = np.zeros_like(calle)
for cx in LINEAS_X:
    for cz in LINEAS_Z:
        a, b = idx(cx - 2, cz - 2)
        if calle[a:a + 4, b:b + 4].all() or calle[a:a + 4, b:b + 4].sum() > 11:
            cruce[a:a + 4, b:b + 4] = True


def tono(d, t, ns):
    """Dibujo de la calle: d, a lo ancho (-2..1); t, a lo largo. Pasajes de norte a sur, con franjas; calles con entradas, a cuadros."""
    fuera = d in (-2, 1)
    if ns:
        if t % 8 == 0:
            return LUZ_SUELO if fuera and t % 16 == 0 else "borde"
        return "medio" if fuera else "claro"
    if fuera:
        return "borde"
    return "claro" if (t // 2 + (d >= 0)) % 2 else "medio"


for a, b in zip(*np.nonzero(calle)):
    x, z, h = int(a) - R, int(b) - RZ, A[a, b]
    cx, cz = min(LINEAS_X, key=lambda c: abs(x + 0.5 - c)), min(LINEAS_Z, key=lambda c: abs(z + 0.5 - c))
    dx, dz = x - cx, z - cz
    if cruce[a, b]:
        m = "cuarzo" if dx in (-1, 0) and dz in (-1, 0) else "borde"
    else:
        m = tono(dx, z, True) if -2 <= dx <= 1 else tono(dz, x, False)
    if h % 1 and m == LUZ_SUELO:
        m = "borde"
    losa(x, z, h, m)

for a, b in zip(*np.nonzero(borde_viejo & rejilla & vale & (RAD < 215))):
    x, z = int(a) - R, int(b) - RZ
    if "leaves" not in L.ver(x, s(x, z) + 1, z) and "wall" not in L.ver(x, s(x, z) + 1, z):
        tierra(x, z, s(x, z))
        if z == -217 and es_parcela[a, b + 1]:
            L.pon(x, s(x, z) + 1, z, pz.mezcla(rng, SETO) + HOJA)
# Donde la parcela queda más alta que la calle, el seto se apoya en un zócalo de piedra en vez de enseñar la tierra.
junto_parcela = ~es_parcela & (np.roll(es_parcela, 1, 0) | np.roll(es_parcela, -1, 0) | np.roll(es_parcela, 1, 1) | np.roll(es_parcela, -1, 1))
for a, b in zip(*np.nonzero(junto_parcela & vale & ~calle)):
    x, z = int(a) - R, int(b) - RZ
    y = s(x, z)
    if L.ver(x, y, z) == "grass_block" and min(s(x + i, z + k) for i, k in ((3, 0), (-3, 0), (0, 3), (0, -3)) if not es_parcela[idx(x + i, z + k)]) < y:
        for yy in range(y - 2, y + 1):
            L.pon(x, yy, z, "stone_bricks" if yy < y else "polished_andesite")

# --- Paseo de la muralla y avenida ---------------------------------------------------------------------------------
for a, b in zip(*np.nonzero(RONDA & ~calle)):
    x, z, r = int(a) - R, int(b) - RZ, int(RAD[a, b])
    t = z if X[a, b] in (-220, -219, -218, 217, 218, 219) else x
    m = "claro" if r == 218 else "medio"
    if t % 10 == 0:
        m = LUZ_SUELO if r == 218 and t % 20 == 0 and not A[a, b] % 1 else "borde"
    losa(x, z, A[a, b], m)
for a, b in zip(*np.nonzero(avenida)):
    x, z = int(a) - R, int(b) - RZ
    d = min(x + 5, 4 - x)  # 0 en el canto, 4 en el eje
    if d == 0:
        m = "borde"
    elif z % 8 == 0:
        m = LUZ_SUELO if d == 2 and not A[a, b] % 1 else "borde" if d < 4 else "cuarzo"
    else:
        m = "cuarzo" if d == 4 else "ladrillo" if d == 1 else "claro" if (x // 2 + z // 2) % 2 else "medio"
    losa(x, z, A[a, b], m)


# --- Lo que se planta en los bordillos --------------------------------------------------------------------------------
def es_borde(x, z):
    a, b = idx(x, z)
    return bool(vale[a, b]) and not camina[a, b]


def libre_borde(x, z):
    return es_borde(x, z) and not despejo[idx(x, z)]


def contener(x, z, y):
    """Muro bajo de piedra donde el terreno de detrás del bordillo queda más alto; si queda más bajo, se rellena."""
    if not es_borde(x, z):
        return
    alto = s(x, z)
    if alto > y:
        for yy in range(y - 1, alto + 1):
            if L.ver(x, yy, z) in ("dirt", "grass_block", "moss_block", "stone"):
                L.pon(x, yy, z, "stone_bricks" if yy < alto else "polished_andesite" if alto - y < 3 else "moss_block")
    elif alto < y and L.ver(x, alto, z) in ("grass_block", "moss_block"):
        encima = L.ver(x, alto + 1, z)
        tierra(x, z, y)
        if "leaves" in encima:
            L.pon(x, y + 1, z, encima)


def hojas_de(tipo):
    return pz.mezcla(rng, pz.HOJAS[tipo]) + HOJA


def arbol_paseo(x, z, ux, uz, tipo, tronco=5, largo=3.5, ancho=2.6):
    """Árbol de alineación: tronco fino en el bordillo y copa echada sobre el paseo, hacia (ux, uz), sin entrar en las parcelas."""
    y = s(x, z)
    if any(m in L.ver(x + i, y + j, z + k) for i in range(-2, 3) for k in range(-2, 3) for j in (2, 5, 8) for m in ("_log", "_wood")):
        return False  # ya hay un árbol al lado
    tierra(x, z, y)
    for j in range(1, tronco + 3):
        L.pon(x, y + j, z, f"{pz.MADERA[tipo]}_log[axis=y]")
    cx, cz = x + ux, z + uz
    for i in range(-4, 5):
        for k in range(-4, 5):
            a_lo_largo, a_lo_ancho = (k, i) if ux else (i, k)
            for j in range(-2, 4):
                q = (a_lo_largo / largo) ** 2 + (a_lo_ancho / ancho) ** 2 + (j / 2.4) ** 2
                if q < 1 + rng.uniform(-0.28, 0.12) and dentro(cx + i, cz + k) and not es_parcela[idx(cx + i, cz + k)]:
                    L.si_libre(cx + i, y + tronco + 2 + j, cz + k, hojas_de(tipo))
    return True


def colgar(x, z, y):
    """Farolillo colgado de lo que haya encima, a una altura que no estorba."""
    for j in range(y + 4, y + 10):
        if not L.libre(x, j, z):
            for jj in range(y + 5, j):
                L.pon(x, jj, z, "iron_chain[axis=y]")
            if j > y + 4:
                L.pon(x, y + 4, z, "lantern[hanging=true]")
            return


def parterre(x, z, i):
    """Seto bajo y flores, en grupos."""
    y = s(x, z)
    if i % 6 in (0, 1, 2):
        L.pon(x, y + 1, z, pz.mezcla(rng, SETO) + HOJA)
    else:
        L.pon(x, y + 1, z, pz.FLORES[(i // 6 + x // 40 + z // 40) % len(pz.FLORES)])


def banco_paseo(celdas, mira):
    if all(libre_borde(x, z) for x, z in celdas) and len({s(x, z) for x, z in celdas}) == 1:
        for x, z in celdas:
            L.pon(x, s(x, z), z, "smooth_stone")
            L.pon(x, s(x, z) + 1, z, f"spruce_stairs[facing={md.OPUESTO[mira]},half=bottom,shape=straight]")
        return True


def pergola(celda, desde, hasta, y, tipo):
    """Pérgola blanca con vigas de madera y flores. celda(d, v) da el sitio: d a lo ancho y v a lo largo."""
    ns = celda(0, 0)[0] == celda(0, 1)[0]
    largo_, ancho_ = ("z", "x") if ns else ("x", "z")
    for v in range(desde, hasta + 1):
        for d in (-3, 2):
            x, z = celda(d, v)
            if (v - desde) % 4 == 0:
                for j in range(s(x, z) + 1, y + 5):
                    L.pon(x, j, z, "polished_deepslate" if j == s(x, z) + 1 else "quartz_pillar[axis=y]")
            L.pon(x, y + 5, z, f"stripped_oak_log[axis={largo_}]")
        for d in range(-2, 2):
            x, z = celda(d, v)
            if (v - desde) % 2 == 0:
                L.pon(x, y + 5, z, f"stripped_oak_log[axis={ancho_}]")
            if (v - desde) % 8 == 4 and d == 0:
                L.pon(x, y + 4, z, "lantern[hanging=true]")
        for d in range(-3, 3):
            x, z = celda(d, v)
            if rng.random() < (0.85 if d in (-3, 2) else 0.45) and not L.libre(x, y + 5, z):
                L.si_libre(x, y + 6, z, hojas_de(tipo))
                if d in (-3, 2) and (v - desde) % 4 in (1, 3) and rng.random() < 0.6:
                    L.si_libre(x, y + 4, z, hojas_de(tipo))


ALAMEDAS = {-180: "farolillos", -140: "abedul", -100: "roble", -60: "pergola", -20: "florido", 20: "florido", 60: "pergola", 100: "roble", 140: "cerezo", 180: "farolillos"}
for n_l, c in enumerate(LINEAS_X):
    for k in range(-8, 6):
        azar_desde(620000 + 100 * n_l + k + 50)
        celda = lambda d, v: (c + d, 40 * k + v)
        filas_ = [v for v in range(-16, 16) if -RZ < 40 * k + v < R and calle[idx(c - 2, 40 * k + v)] and calle[idx(c + 1, 40 * k + v)]]
        if len(filas_) < 20:
            continue
        for v in [min(filas_) - 1] + filas_ + [max(filas_) + 1]:  # una más por cada punta, para que las esquinas no se queden hundidas
            for d, junto_ in ((-3, -2), (2, 1)):
                x, z = celda(d, v)
                if es_borde(x, z):
                    tierra(x, z, s(*celda(junto_, v)))
                    contener(*celda(d + (-1 if d < 0 else 1), v), s(x, z))
        tipo = ALAMEDAS[c]
        hueco = {}
        for d, u in ((-3, 1), (2, -1)):
            for v in filas_:
                hueco[d, v] = libre_borde(*celda(d, v))
        if tipo == "pergola":
            cabe = lambda v0, v1: all(hueco.get((d, v)) for d in (-3, 2) for v in range(v0, v1 + 1))
            for v0, v1 in [(-12, 12)] if cabe(-12, 12) else [q for q in ((-12, -4), (4, 12)) if cabe(*q)]:  # si hay un paso en el centro, dos más cortas
                pergola(celda, v0, v1, max(s(*celda(0, v)) for v in range(v0, v1 + 1)), "florido" if c > 0 else "cerezo")
                hueco.update({(d, v): False for d in (-3, 2) for v in range(v0, v1 + 1, 4)})
        elif tipo == "farolillos":
            for v in (-12, -4, 4, 12):
                if hueco.get((-3, v)) and hueco.get((2, v)):
                    y = s(*celda(0, v))
                    for d in (-3, 2):
                        x, z = celda(d, v)
                        L.pon(x, y + 1, z, "polished_blackstone_wall")
                        for j in range(2, 7):
                            L.pon(x, y + j, z, "dark_oak_fence")
                        hueco[d, v] = False
                    for d in range(-2, 2):
                        x, z = celda(d, v)
                        L.pon(x, y + 6, z, "iron_chain[axis=x]")
                        if d in (-1, 0):
                            L.pon(x, y + 5, z, "lantern[hanging=true]")
        else:
            for v in (-12, -4, 4, 12):
                for d, u in ((-3, 1), (2, -1)):
                    if hueco.get((d, v)):
                        hueco[d, v] = not arbol_paseo(*celda(d, v), u, 0, tipo)
            for v in (-8, 8):
                if (0, v) and calle[idx(*celda(0, v))]:
                    colgar(*celda(-1 if v < 0 else 0, v), s(*celda(0, v)))
        for d, vs, mira in ((-3, (-9, -8, -7), "east"), (2, (7, 8, 9), "west")):
            if tipo != "pergola" and all(hueco.get((d, v)) for v in vs) and banco_paseo([celda(d, v) for v in vs], mira):
                hueco.update({(d, v): False for v in vs})
        for (d, v), ok in hueco.items():
            if ok:
                parterre(*celda(d, v), v + 16 + d)

# Calles con entradas: los árboles, los bancos y las farolas van en la acera de enfrente.
ARBOLES_Z = ["florido", "cerezo", "abedul", "roble"]
for n_l, c in enumerate(LINEAS_Z):
    for k in range(-5, 6):
        azar_desde(640000 + 100 * n_l + k + 50)
        celda = lambda d, v: (40 * k + v, c + d)
        filas_ = [v for v in range(-16, 16) if calle[idx(40 * k + v, c - 2)] and calle[idx(40 * k + v, c + 1)] and not cruce[idx(40 * k + v, c)]]
        if len(filas_) < 16:
            continue
        for v in [min(filas_) - 1] + filas_ + [max(filas_) + 1]:  # una más por cada punta, para que las esquinas no se queden hundidas
            for d, junto_ in ((-3, -2), (2, 1)):
                x, z = celda(d, v)
                if es_borde(x, z):
                    tierra(x, z, s(*celda(junto_, v)))
                    contener(*celda(d + (-1 if d < 0 else 1), v), s(x, z))
        hueco = {(d, v): libre_borde(*celda(d, v)) for d in (-3, 2) for v in filas_}
        for v in (-12, -4, 4, 12):
            if hueco.get((2, v)):
                hueco[2, v] = not arbol_paseo(*celda(2, v), 0, -1, ARBOLES_Z[(n_l + k) % 4], 5, 2.6, 2.3)
        for v in (-15, 14):
            if hueco.get((-3, v)):
                x, z = celda(-3, v)
                md.farola(L, x, s(x, z) + 1, z, brazo="south")
                hueco[-3, v] = False
        for vs in ((-9, -8, -7), (-1, 0, 1), (7, 8, 9)):
            if all(hueco.get((2, v)) for v in vs) and banco_paseo([celda(2, v) for v in vs], "north"):
                hueco.update({(2, v): False for v in vs})
                break
        for (d, v), ok in hueco.items():
            if ok:
                parterre(*celda(d, v), v + 16 + d)
# Esquinas de los cruces: farola en dos y arbusto en flor en las otras dos.
for cx in LINEAS_X:
    for cz in LINEAS_Z:
        if not cruce[idx(cx, cz)]:
            continue
        for dx, dz, que in ((-3, -3, "farola"), (2, 2, "farola"), (-3, 2, "flor"), (2, -3, "flor")):
            x, z = cx + dx, cz + dz
            if libre_borde(x, z):
                y = s(cx, cz)
                tierra(x, z, y)
                if que == "farola":
                    md.farola(L, x, y + 1, z)
                else:
                    L.pon(x, y + 1, z, "flowering_azalea")
                ocupado[idx(x, z)] = True

# Junto a la muralla: un árbol cada diez bloques, entre pilares, con bancos y farolas alternos.
azar_desde(660001)
for a, b in zip(*np.nonzero((RAD == 220) & vale)):
    x, z = int(a) - R, int(b) - RZ
    este_oeste = x in (-221, 220)
    if not libre_borde(x, z):
        continue
    if este_oeste and z in (-221 - NORTE, 220):  # las esquinas, con un arbusto para que no quede un hueco
        L.pon(x, s(x, z) + 1, z, "flowering_azalea")
        continue
    t, lejos = (z, abs(z)) if este_oeste else (x, abs(x))
    if lejos < 13:
        continue
    ux, uz = ((1 if x < 0 else -1), 0) if este_oeste else (0, (1 if z < 0 else -1))
    if s(x + ux, z + uz) != s(x, z):
        tierra(x, z, s(x + ux, z + uz))
    q = t % 20
    if q in (5, 15):
        arbol_paseo(x, z, ux, uz, ["roble", "cerezo", "abedul", "florido"][(t // 20) % 4], 4, 2.8, 2.2)
    elif q == 0:
        md.farola(L, x, s(x, z) + 1, z)
    elif q in (9, 10, 11):
        L.pon(x, s(x, z) + 1, z, f"spruce_stairs[facing={md.LADOS[-ux, -uz]},half=bottom,shape=straight]")
    elif L.libre(x, s(x, z) + 1, z):
        parterre(x, z, t)


def abrir(filas_):
    """Quita el seto y las flores de una boca y une los dos suelos con el mismo pavimento, a medios bloques."""
    for n_f, (dentro_, seto, bordillo, fuera_) in enumerate(filas_):
        if not camina[idx(*fuera_)] or not vale[idx(*bordillo)] or not vale[idx(*seto)]:
            continue
        h0, h1 = altura(*dentro_), altura(*fuera_)
        for q, p_ in ((seto, 1 / 3), (bordillo, 2 / 3)):
            for j in range(1, 6):
                if "leaves" not in L.ver(q[0], s(*q) + j, q[1]) or j < 4:
                    L.pon(q[0], s(*q) + j, q[1], "air")
            losa(*q, math.floor(2 * (h0 + (h1 - h0) * p_) + 0.5) / 2, "medio" if n_f in (0, 3) else "claro")


for filas_ in BOCAS_PASAJE:
    abrir(filas_)
