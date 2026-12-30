# Fragmento de ciudad.py: las puertas de la muralla y el campo que se ve al salir por ellas.
#
# Hay una puerta donde cada calle principal llega al paseo de la muralla. Fuera, un camino de tierra da la vuelta entera a la ciudad y las une
# todas: cada salida lleva a otra. A los lados del camino se alternan arboledas, praderas, lagunas y rocas. Más allá del dibujo sigue
# Alrededores.java, que repite estos mismos árboles sobre el terreno del mundo.
from lienzo import girar_estado

azar_desde(1100001)
LEJOS_N, LEJOS_S = NORTE + 222, SUR + 222  # hasta dónde llega la muralla al norte y al sur
# De cada lado: por dónde se sale (el centro de la calle) y cómo se pasa de «a lo largo, hacia fuera» a la cuadrícula. La primera de cada lista es la grande.
LADOS_M = {
    "e": ([0, -260, -140, 140, 220, 320, 420], lambda t, d: (222 + d, t), (1, 0), (-LEJOS_N - 1, LEJOS_S)),
    "o": ([0, -260, -140, 140, 220, 320, 420], lambda t, d: (-223 - d, t), (-1, 0), (-LEJOS_N - 1, LEJOS_S)),
    "n": ([0, -140, 140], lambda t, d: (t, -LEJOS_N - 1 - d), (0, -1), (-223, 222)),
    "s": ([0, -140, 140], lambda t, d: (t, LEJOS_S + d), (0, 1), (-223, 222)),
}
FUERA = RAD >= 224

# --- Fuera, se empieza de cero: el terreno, con alguna loma baja ------------------------------------------------------------------------
dx_, dz_ = np.abs(XC) - 222.5, np.where(ZC < 0, -ZC - NORTE, ZC - SUR) - 222.5
LEJANIA = np.hypot(np.maximum(dx_, 0), np.maximum(dz_, 0))  # a cuántos bloques queda la muralla
AL_FILO = np.minimum.reduce([XC + R, R - XC, ZC + RZ, RS - ZC])  # y a cuántos se acaba el dibujo
MONTES = np.maximum(suave(ZC, SUR + 5, SUR + 60), suave(-ZC, NORTE + 170, NORTE + 215))  # en los mundos de siempre, al norte y al sur hay montes: allí el camino va más cerca
SENDA = 15 - 4.5 * MONTES + (13 - 7 * MONTES) * (ruido(XC, ZC, 30, 1101, 1) - 0.5)  # por dónde va el camino
cerca_grande = np.minimum.reduce([np.hypot(np.abs(XC) - 240, ZC), np.hypot(XC, ZC - LEJOS_S - 18), np.hypot(XC, ZC + LEJOS_N + 18)])
SENDA = SENDA + (17.5 - 3 * MONTES - SENDA) * (1 - suave(cerca_grande, 10, 42))  # delante de las puertas grandes, algo más lejos
D_SENDA = np.abs(LEJANIA - SENDA)
lomas_f = np.zeros_like(H)
azar_desde(1100101)
HUECOS = []  # los trozos de campo entre puerta y puerta: lado, centro, media anchura
for lado, (cs, a_, _, (t0, t1)) in LADOS_M.items():
    cortes = [t0 - 12] + sorted(cs) + [t1 + 12]
    for c0, c1 in zip(cortes, cortes[1:]):
        n_ = max(1, round((c1 - c0 - 20) / 34))
        ancho_h = (c1 - c0 - 20) / n_
        HUECOS += [(lado, c0 + 10 + ancho_h * (i + 0.5), ancho_h / 2) for i in range(n_)]
CLASES = ["robledal", "laguna", "pradera", "laguna", "pinar", "rocas", "abedular", "girasoles", "otono", "merendero", "cerezos"]
que_hay = []
for i, _ in enumerate(HUECOS):
    libres = [c for c in CLASES if c not in que_hay[-4:]]
    que_hay.append(rng.choice(libres))
for (lado, t, m_), clase in zip(HUECOS, que_hay):
    if clase == "laguna":
        continue
    for _ in range(2 if clase in ("rocas", "pinar", "pradera") else 1):
        x, z = LADOS_M[lado][1](t + rng.uniform(-m_ * 0.6, m_ * 0.6), rng.uniform(24, 27))
        q = np.hypot(XC - x, ZC - z) / rng.uniform(8, 11)
        lomas_f = np.maximum(lomas_f, rng.uniform(2.2, 3.6) * (1 - suave(q, 0, 1)))
lomas_f *= suave(D_SENDA, 2.5, 7) * suave(AL_FILO, 0, 6) * suave(LEJANIA, 4, 10)
for lado, (cs, a_, _, _) in LADOS_M.items():  # la salida de cada puerta, llana
    for c in cs:
        de_este_lado = {"e": XC > 222, "o": XC < -222, "n": ZC < -LEJOS_N, "s": ZC > LEJOS_S}[lado]
        lomas_f *= np.where(de_este_lado, suave(np.abs((ZC if lado in "eo" else XC) - c), 8, 14), 1)
SUELO = np.where(FUERA, 72 + np.round(lomas_f).astype(int), SUELO)
for k, y in enumerate(range(Y0, Y0 + ALTO)):
    fondo = SUELO - y
    capa = np.where(fondo >= 5, I("stone"), np.where(fondo > 0, I("dirt"), I("grass_block"))).astype(np.uint16)
    W[:, k, :] = np.where(FUERA, np.where(fondo >= 0, capa, 0), W[:, k, :])
for m in (mojado, ocupado, despejo, en_puentes, umbral, camina, calle, agua):
    m[FUERA] = False


# --- Puertas --------------------------------------------------------------------------------------------------------------------------
def quitar_arbol(x, z):
    """Quita entero el árbol que tiene el pie en esa columna, sin tocar los de al lado."""
    for pie_, bl in ARBOLES_CIUDAD:
        if (pie_[0], pie_[2]) == (x, z):
            de_otros = {c for q, b2 in ARBOLES_CIUDAD if q != pie_ and math.dist((q[0], q[2]), (x, z)) < 14 for c in b2}
            for c in bl:
                if c not in de_otros and L.ver(*c).split("[")[0].endswith(("_leaves", "_log", "_wood")):
                    L.pon(*c, "air")
            return True
    return False


def puerta_muralla(lado, c):
    """La misma puerta de siempre, a la medida de una calle de cuatro bloques."""
    en, (ux, uz) = LADOS_M[lado][1], LADOS_M[lado][2]
    for d in (-3, -2, -1):
        for t in range(-7, 7):
            quitar_arbol(*en(c + t, d))
    for t in range(-6, 6):
        for d in range(-2, 2):
            x, z = en(c + t, d)
            for y in range(P + 1 if d == -2 else 72, 90):
                if y > 80 and "leaves" in L.ver(x, y, z):
                    continue
                L.pon(x, y, z, "air" if y > P or d > -2 else "stone")
            SUELO[idx(x, z)] = P if d == -2 else 72
            ocupado[idx(x, z)] = True
    for t in range(-6, 6):
        for y in range(-1, 11):
            q = math.hypot(t + 0.5, max(0, y - 4))
            for d in range(-1, 2):
                x, z = en(c + t, d)
                if q > 5.7:
                    if y < 1:
                        L.pon(x, 72 + y, z, "stone_bricks" if d == 0 else "grass_block" if y == 0 else "dirt")
                    elif y < 3 and d:
                        L.pon(x, 72 + y, z, pz.mezcla(rng, SETO) + HOJA)
                    elif not d and y < 5:
                        L.pon(x, 72 + y, z, "stone_bricks" if y < 3 else "iron_bars")
                elif q > 2.9:
                    luz = y == 4 and abs(t + 0.5) == 3.5 and d != 0
                    L.pon(x, 72 + y, z, "ochre_froglight[axis=y]" if luz else ["polished_deepslate", "stone_bricks", "polished_andesite"][min(2, int(q - 2.9))])
    for w in range(-3, 3):
        canto = w in (-3, 2)
        for d in range(-6, 12):
            x, z = en(c + w, d)
            if d < -2:
                if not RONDA[idx(x, z)] and not calle[idx(x, z)]:
                    losa(x, z, P, "borde" if canto else "claro")
            elif d < 0:
                grada(x, z, P - (d + 2), (-ux, -uz))
            elif d < 3 or not canto:
                losa(x, z, 72, "borde" if canto or w in (-2, 1) and d > 2 else "medio" if d % 4 == 0 else "claro")
                ocupado[idx(x, z)] = camina[idx(x, z)] = True
    # Lo que queda del seto de dentro, a los lados del hueco.
    for t in (-7, -6, -5, -4, 3, 4, 5, 6):
        x, z = en(c + t, -3 + 1)
        if L.libre(x, P + 1, z) and L.ver(x, P, z) in ("stone", "grass_block", "dirt"):
            L.pon(x, P, z, "grass_block")
            L.pon(x, P + 1, z, "flowering_azalea" if t in (-4, 3) else pz.mezcla(rng, SETO) + HOJA)


meta["puertas"] = []
for lado, (cs, en, (ux, uz), _) in LADOS_M.items():
    for i, c in enumerate(cs):
        if i:
            puerta_muralla(lado, c)
        else:  # el camino de las cuatro grandes, hasta el de tierra
            for w in range(-5, 5):
                for d in range(2, 12):
                    losa(*en(w, d), 72, "borde" if w in (-5, 4) else "cuarzo" if w in (-1, 0) else "claro")
                    ocupado[idx(*en(w, d))] = True
        x, z = en(c, 0)
        meta["puertas"].append({"x": x, "z": z, "ancho": 6 if i else 10})

# --- El camino de fuera -----------------------------------------------------------------------------------------------------------------
azar_desde(1100201)
FIRME = [("dirt_path", 16), ("coarse_dirt", 2), ("packed_mud", 1)]
senda = FUERA & (D_SENDA < 1.7)
# En cada salida, una rotonda de losas: tres anillos y, en la de las puertas grandes, un árbol en medio.
REDONDELES = []
for lado, (cs, en, (ux, uz), _) in LADOS_M.items():
    for i, c in enumerate(cs):
        x, z = en(c, 14)
        d_s = float(SENDA[idx(x, z)])
        x, z = en(c, int(round(d_s - 0.5)))
        REDONDELES.append((x + (0.5 if ux else 0), z + (0.5 if uz else 0), 4.6 if i else 8.2, not i, lado, c, d_s))
en_redondel = np.zeros_like(senda)
for cx, cz, r_, grande, lado, c, d_s in REDONDELES:
    q = np.hypot(XC - cx, ZC - cz)
    for a, b in zip(*np.nonzero(q < r_)):
        x, z, h_ = int(a) - R, int(b) - RZ, float(q[a, b])
        if RAD[a, b] < 224:
            continue
        m = "borde" if h_ > r_ - 1.1 else "cuarzo" if grande and 4.4 < h_ < 5.5 or not grande and h_ < 1.5 else "medio" if grande and h_ > 5.5 or not grande and h_ > 2.6 else "claro"
        losa(x, z, 72, m)
        en_redondel[a, b] = ocupado[a, b] = camina[a, b] = True
    en_ = LADOS_M[lado][1]
    # El tramo de losas llega justo hasta el redondel.
    for w in range(-5 if grande else -2, 5 if grande else 2):
        for d in range(11, int(d_s) + 1):
            x, z = en_(c + w, d)
            if not en_redondel[idx(x, z)]:
                losa(x, z, 72, "borde" if w in ((-5, 4) if grande else (-2, 1)) else "cuarzo" if grande and w in (-1, 0) else "claro")
                ocupado[idx(x, z)] = camina[idx(x, z)] = True
        for d in range(int(d_s) + 1, 13):  # y no asoma por detrás
            x, z = en_(c + w, d)
            if not en_redondel[idx(x, z)] and not senda[idx(x, z)] and ocupado[idx(x, z)] and d > d_s + r_ - 1:
                tierra(x, z, 72)
                ocupado[idx(x, z)] = False
for a, b in zip(*np.nonzero(senda & ~en_redondel & ~ocupado)):
    x, z = int(a) - R, int(b) - RZ
    L.pon(x, 72, z, pz.mezcla(rng, FIRME))
    ocupado[a, b] = camina[a, b] = True
for a, b in zip(*np.nonzero(FUERA & (D_SENDA >= 1.7) & (D_SENDA < 2.6) & ~ocupado)):  # el borde, comido por la hierba
    if rng.random() < 0.3:
        L.pon(int(a) - R, int(SUELO[a, b]), int(b) - RZ, pz.mezcla(rng, [("coarse_dirt", 2), ("moss_block", 2), ("dirt_path", 1)]))
CENTROS = []
for cx, cz, r_, grande, lado, c, d_s in REDONDELES:
    if grande:
        x0, z0 = math.floor(cx), math.floor(cz)
        for i in range(-3, 4):
            for k in range(-3, 4):
                q = math.hypot(i, k)
                if q < 3.5:
                    x, z = x0 + i, z0 + k
                    L.pon(x, 72, z, "grass_block" if q < 2.6 else "stone")
                    if q >= 2.6:
                        L.pon(x, 73, z, "polished_andesite_slab[type=bottom]")
                    elif q:
                        L.pon(x, 73, z, pz.mezcla(rng, [("azalea_leaves", 3), ("flowering_azalea_leaves", 3), ("oxeye_daisy", 2), ("allium", 2)]))
        CENTROS.append((x0, z0, {"n": "abedul", "s": "cerezo", "e": "florido", "o": "roble"}[lado]))

# Faroles bajos a los lados del camino, como los de las parcelas, y luz para que de noche no salga nada.
def libre_f(x, z, alto=2):
    a, b = idx(x, z)
    return dentro(x, z) and FUERA[a, b] and not ocupado[a, b] and not mojado[a, b] and all(L.libre(x, s(x, z) + j, z) for j in range(1, alto + 1))


for lado, (cs, en, _, (t0, t1)) in LADOS_M.items():
    for n_, t in enumerate(range(t0 + 6, t1, 12)):
        d_ = next((d for d in range(8, 24) if D_SENDA[idx(*en(t, d))] < 1.2), None)
        if d_ is None:
            continue
        L.si_libre(*(lambda q: (q[0], 75, q[1]))(en(t, d_ + 1)), "light[level=13]")
        if n_ % 2:
            for d in (range(d_ - 1, d_ - 5, -1) if n_ % 4 == 1 else range(d_ + 1, d_ + 7)):
                x, z = en(t, d)
                if D_SENDA[idx(x, z)] >= 1.9 and libre_f(x, z):
                    L.pon(x, s(x, z) + 1, z, "stone_brick_wall")
                    L.pon(x, s(x, z) + 2, z, "lantern[hanging=false]")
                    ocupado[idx(x, z)] = True
                    break


# --- Lo que hay entre puerta y puerta ----------------------------------------------------------------------------------------------------
PIES = []


def muestra(tipo, h, r=3.0):
    """Un árbol dibujado aparte, con las ramas escondidas dentro de la copa y sin hojas sueltas: {(i, j, k): bloque} desde el pie."""
    T, r_hojas = Lienzo(), "[persistent=true]"
    if tipo == "abeto":
        pz.abeto(T, 0, 73, 0, h, rng)
    elif tipo == "chopo":
        pz.chopo(T, 0, 73, 0, h, rng)
    else:
        pz.arbol(T, 0, 73, 0, tipo, h, r, rng)
    bl = {(i, j - 73, k): m for (i, j, k), m in T.arboles[0][1].items() if T.ver(i, j, k) == m and "petals" not in m}
    tronco_ = {(i, k) for i in (0, 1) for k in (0, 1) if all(not bl.get((i, j, k), "x_leaves").split("[")[0].endswith("_leaves") for j in range(3))}
    hojas_m = [m for m in bl.values() if "_leaves" in m]
    for _ in range(4):
        for c in sorted((c for c, m in bl.items() if "_leaves" not in m and (c[0], c[2]) not in tronco_), key=lambda c: c[1]):
            junto_ = [bl.get((c[0] + i, c[1] + j, c[2] + k)) for i, j, k in ((0, -1, 0), (0, 1, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1))]
            if junto_[0] and sum(map(bool, junto_)) >= 5:
                continue
            if c[1] > 2 and sum("_leaves" in (m or "") for m in junto_) >= 2:
                bl[c] = rng.choice(hojas_m)
            else:
                del bl[c]
    pila_ = [c for c in bl if (c[0], c[2]) in tronco_ and "_leaves" not in bl[c]]
    unidas = set(pila_)
    while pila_:
        i, j, k = pila_.pop()
        for c in ((i, j - 1, k), (i, j + 1, k), (i + 1, j, k), (i - 1, j, k), (i, j, k + 1), (i, j, k - 1)):
            if c in bl and c not in unidas:
                unidas.add(c)
                pila_.append(c)
    return {c: bl[c] for c in sorted(unidas) if "_leaves" not in bl[c] or c[1] > 1}


def girado(c, g):
    """Un cuarto de vuelta por cada unidad de g, como la rotación del juego: el este pasa al sur."""
    i, j, k = c
    for _ in range(g):
        i, k = -k, i
    return i, j, k


azar_desde(1100211)
MUESTRAS = []
for tipo, lista_ in {"roble": [(6, 2.8), (7, 3.1), (8, 3.4), (9, 3.5), (11, 4.6)], "florido": [(6, 2.7), (7, 3.0), (8, 3.3)], "abedul": [(7, 2.7), (8, 3.0), (9, 3.2)], "cerezo": [(6, 2.8), (7, 3.2), (8, 3.4), (11, 4.5)],
                     "otono": [(7, 2.8), (8, 3.2)], "chopo": [(8, 0), (10, 0), (11, 0)], "abeto": [(8, 0), (10, 0), (11, 0), (13, 0)]}.items():
    MUESTRAS += [(tipo, h, muestra(tipo, h, r)) for h, r in lista_]
PLANTADOS = []


def estampar(x, z, n, giro_):
    """Pone la muestra n con el pie en esa columna. Las hojas nunca bajan de dos bloques sobre el suelo."""
    y = s(x, z) + 1
    for c, m in MUESTRAS[n][2].items():
        i, j, k = girado(c, giro_)
        if "_leaves" not in m:
            L.pon(x + i, y + j, z + k, girar_estado(m, giro_))
        elif dentro(x + i, z + k) and y + j > s(x + i, z + k) + 2:
            L.si_libre(x + i, y + j, z + k, m)
    PLANTADOS.append((x, z, n, giro_))
    PIES.append((x, z))
    ocupado[idx(x, z)] = True


def cabe_arbol(x, z, sep):
    if not dentro(x, z) or not libre_f(x, z, 6) or AL_FILO[idx(x, z)] < 3 or D_SENDA[idx(x, z)] < 3.4 or LEJANIA[idx(x, z)] < 5.5:
        return False
    if any(math.dist((x, z), (cx, cz)) < r_ + 3 for cx, cz, r_, *_ in REDONDELES):
        return False
    if any(abs((z if lado in "eo" else x) + 0.5 - c) < (10 if not i else 7) and LEJANIA[idx(x, z)] < 20 and {"e": x > 0, "o": x < 0, "n": z < 0, "s": z > 0}[lado] and (abs(x) > 222) == (lado in "eo") for lado, (cs, *_) in LADOS_M.items() for i, c in enumerate(cs)):
        return False  # delante de las puertas se ve el campo
    return all(math.dist((x, z), p) >= sep for p in PIES)


def plantar(x, z, tipo, h, r, sep):
    x, z = int(round(x)), int(round(z))
    if not cabe_arbol(x, z, sep):
        return False
    n_ = min((n for n, q in enumerate(MUESTRAS) if q[0] == tipo), key=lambda n: abs(MUESTRAS[n][1] - h) + rng.random())
    estampar(x, z, n_, rng.randrange(4))
    return True


def corro(x, z, r, que, p=0.5, suelo_=None):
    """Una mancha de plantas, más tupida en el centro."""
    for i in range(-math.ceil(r), math.ceil(r) + 1):
        for k in range(-math.ceil(r), math.ceil(r) + 1):
            q = math.hypot(i, k) / r
            xx, zz = int(round(x)) + i, int(round(z)) + k
            if q > 1 or not dentro(xx, zz) or not libre_f(xx, zz) or rng.random() > p * (1.25 - q):
                continue
            if suelo_:
                L.pon(xx, s(xx, zz), zz, suelo_)
            b = pz.mezcla(rng, que) if isinstance(que, list) else que
            if b in ("sunflower", "lilac", "peony", "rose_bush", "tall_grass", "large_fern"):
                alta(xx, zz, b)
            elif b == "leaf_litter":
                planta(xx, zz, f"leaf_litter[segment_amount={rng.randint(1, 4)},facing={rng.choice(['north', 'south', 'east', 'west'])}]")
            else:
                planta(xx, zz, b)


def banco_campo(lado, t, d, hacia):
    """Banco de tres, junto al camino y mirando hacia fuera (1) o hacia la muralla (-1)."""
    en, (ux, uz) = LADOS_M[lado][1], LADOS_M[lado][2]
    sitio_ = [en(int(round(t)) + v, d) for v in (-1, 0, 1)]
    if all(libre_f(*q) and s(*q) == 72 for q in sitio_):
        for x, z in sitio_:
            L.pon(x, 73, z, f"spruce_stairs[facing={md.LADOS[-ux * hacia, -uz * hacia]},half=bottom,shape=straight]")
            ocupado[idx(x, z)] = True
        return True


def penasco(x, z, r):
    """Roca medio enterrada, con musgo por arriba."""
    x, z = int(round(x)), int(round(z))
    if D_SENDA[idx(x, z)] < r + 2.6 or AL_FILO[idx(x, z)] < r + 1 or LEJANIA[idx(x, z)] < r + 3 or any(math.dist((x, z), (cx, cz)) < r_ + r + 2 for cx, cz, r_, *_ in REDONDELES) or any(math.dist((x, z), p) < r + 2 for p in PIES):
        return False
    y, ex, ez = s(x, z), rng.uniform(0.8, 1.25), rng.uniform(0.8, 1.25)
    for i in range(-math.ceil(r * 1.3), math.ceil(r * 1.3) + 1):
        for k in range(-math.ceil(r * 1.3), math.ceil(r * 1.3) + 1):
            alto_ = r * 0.95 * math.sqrt(max(0, 1 - (i / r / ex) ** 2 - (k / r / ez) ** 2)) + rng.uniform(-0.3, 0.3)
            if alto_ < 0.5 or not libre_f(x + i, z + k):
                continue
            n_ = int(round(alto_))
            for j in range(s(x + i, z + k) - 1, y + n_ + 1):
                L.pon(x + i, j, z + k, pz.mezcla(rng, [("stone", 5), ("andesite", 4), ("tuff", 2), ("mossy_cobblestone", 1)]) if j < y + n_ or rng.random() < 0.45 else "moss_block")
            ocupado[idx(x + i, z + k)] = True
    return True


def laguna(lado, t, m_):
    """Laguna de orilla irregular al otro lado del camino, con juncos, nenúfares y un banco delante."""
    en = LADOS_M[lado][1]
    x, z = en(t, 26)
    a_t, a_d = min(m_ - 2, rng.uniform(8, 11)), 5.6
    u_, v_ = (ZC - z, XC - x) if lado in "eo" else (XC - x, ZC - z)
    q = np.hypot(u_ / a_t, v_ / a_d) + 0.35 * (ruido(XC, ZC, 6, 1102, 2) - 0.5)
    charco = (q < 1) & FUERA & (D_SENDA > 4) & (AL_FILO > 2.5) & ~ocupado
    for a, b in zip(*np.nonzero(charco)):
        xx, zz, hondo = int(a) - R, int(b) - RZ, 3 if q[a, b] < 0.55 else 2 if q[a, b] < 0.8 else 1
        for j in range(73, 78):
            L.pon(xx, j, zz, "air")
        L.pon(xx, 72, zz, "air")
        for j in range(1, hondo + 1):
            L.pon(xx, 72 - j, zz, "water")
        L.pon(xx, 71 - hondo, zz, pz.mezcla(rng, [("sand", 3), ("gravel", 2), ("clay", 1)]))
        L.pon(xx, 70 - hondo, zz, "stone")
        SUELO[a, b], mojado[a, b] = 71, True
        if q[a, b] > 0.45 and rng.random() < 0.12:
            L.pon(xx, 72, zz, "lily_pad")
        elif hondo > 1 and rng.random() < 0.3:
            L.pon(xx, 72 - hondo, zz, "seagrass")
    CHARCOS.append((x, z, math.ceil(a_t) + 5))
    orilla = ndimage.binary_dilation(charco, iterations=2) & ~charco & FUERA & ~ocupado
    pegada = ndimage.binary_dilation(charco) & ~charco
    for a, b in zip(*np.nonzero(orilla)):
        xx, zz = int(a) - R, int(b) - RZ
        SUELO[a, b] = 72
        L.pon(xx, 72, zz, pz.mezcla(rng, [("sand", 4), ("grass_block", 4), ("moss_block", 3), ("gravel", 1)]))
        for j in range(73, 77):
            L.pon(xx, j, zz, "air")
        if pegada[a, b] and rng.random() < 0.26 and v_[a, b] * (1 if lado in "es" else -1) > -2:
            for j in range(73, 73 + rng.randint(2, 3)):
                L.pon(xx, j, zz, "sugar_cane")
            ocupado[a, b] = True
    d_ = next(d for d in range(8, 30) if D_SENDA[idx(*en(int(t), d))] < 1.2)
    for d in range(d_, d_ + 6):
        if D_SENDA[idx(*en(int(t), d))] >= 1.7 and banco_campo(lado, t, d, 1):
            break
    for sg in (-1, 1):
        xx, zz = en(t + sg * (a_t + 3.5), rng.uniform(22, 27))
        plantar(xx, zz, rng.choice(["abedul", "cerezo", "roble"]), rng.randint(6, 8), 3.2, 4)
        corro(*en(t + sg * a_t, 21), 4, [("blue_orchid", 3), ("fern", 2), ("firefly_bush", 1), ("short_grass", 3)], 0.6)


for x, z, tipo in CENTROS:
    estampar(x, z, max(n for n, q in enumerate(MUESTRAS) if q[0] == tipo and q[1] < 10), 0)
CHARCOS = []
azar_desde(1100301)
for (lado, t, m_), clase in zip(HUECOS, que_hay):
    en = LADOS_M[lado][1]
    azar_t = lambda k=0.95: t + rng.uniform(-m_ * k, m_ * k)
    monte = {"robledal": ("roble", "florido"), "pinar": ("abeto", "abeto"), "abedular": ("abedul", "abedul"), "otono": ("otono", "chopo"), "cerezos": ("cerezo", "cerezo")}.get(clase)
    if clase == "laguna":
        laguna(lado, t, m_)
    if clase == "rocas":
        penasco(*en(azar_t(0.4), rng.uniform(24, 26)), rng.uniform(3, 3.8))
        for _ in range(6):
            penasco(*en(azar_t(), rng.uniform(5, 30)), rng.uniform(1.2, 2.4))
        for _ in range(12):
            plantar(*en(azar_t(), rng.uniform(20, 31)), rng.choice(["abeto", "abeto", "abedul"]), rng.randint(8, 11), 2.8, 5)
        for _ in range(4):
            corro(*en(azar_t(), rng.uniform(5, 30)), 3.5, [("fern", 4), ("large_fern", 2), ("short_grass", 2), ("bush", 1)], 0.7)
    if clase == "merendero":
        # Dos mesas de madera a la sombra de un árbol grande.
        plantar(*en(t, 26), "roble", 10, 4.2, 5)
        for sg in (-1, 1):
            c_ = int(round(t + sg * 7))
            mesa = [(v, d) for v in (-1, 0, 1) for d in (23, 24, 25)]
            if all(libre_f(*en(c_ + v, d), 3) and D_SENDA[idx(*en(c_ + v, d))] > 2.6 and s(*en(c_ + v, d)) == s(*en(c_, 24)) for v, d in mesa):
                y, (ux, uz) = s(*en(c_, 24)) + 1, LADOS_M[lado][2]
                for v, d in mesa:
                    x, z = en(c_ + v, d)
                    L.pon(x, y, z, "spruce_slab[type=top]" if d == 24 else f"spruce_stairs[facing={md.LADOS[(ux * (d - 24), uz * (d - 24))]},half=bottom,shape=straight]")
                    ocupado[idx(x, z)] = True
        for _ in range(8):
            plantar(*en(azar_t(), rng.uniform(26, 31)), rng.choice(["roble", "abedul", "florido"]), rng.randint(6, 8), 3, 6)
        for _ in range(5):
            corro(*en(azar_t(), rng.uniform(5, 30)), 4, rng.choice([[("oxeye_daisy", 3), ("poppy", 2), ("short_grass", 4)], [("azure_bluet", 3), ("short_grass", 3)]]), 0.55)
    if clase in ("pradera", "girasoles"):
        plantar(*en(azar_t(0.5), rng.uniform(25, 28)), rng.choice(["roble", "cerezo"]), 11, 4.6, 6)
        colores = rng.sample(["cornflower", "poppy", "allium", "oxeye_daisy", "red_tulip", "orange_tulip", "pink_tulip", "azure_bluet", "dandelion"], 4)
        for i in range(9 if clase == "pradera" else 6):
            corro(*en(azar_t(), rng.uniform(5, 30)), rng.uniform(3.5, 5.5), [(colores[i % 4], 5), ("short_grass", 2)], 0.75)
        if clase == "girasoles":
            for _ in range(3):
                corro(*en(azar_t(0.7), rng.uniform(22, 29)), 5, [("sunflower", 5), ("short_grass", 2)], 0.8)
            for _ in range(3):  # pacas de paja
                x, z = en(int(azar_t(0.8)), rng.randint(21, 29))
                if libre_f(x, z, 3) and libre_f(x + 1, z, 3) and s(x, z) == s(x + 1, z) and D_SENDA[idx(x, z)] > 3.4:
                    for i, j in ((0, 1), (1, 1), (0, 2)):
                        L.pon(x + i, s(x, z) + j, z, "hay_block[axis=z]")
                    ocupado[idx(x, z)] = ocupado[idx(x + 1, z)] = True
    if monte:
        for _ in range(46):
            tipo_ = rng.choice(monte)
            h_ = {"abeto": rng.randint(8, 13), "chopo": rng.randint(8, 11), "abedul": rng.randint(7, 9), "cerezo": rng.randint(6, 8)}.get(tipo_, rng.randint(6, 9))
            plantar(*en(azar_t(), rng.uniform(19, 31.5)), tipo_, h_, rng.uniform(2.6, 3.5), 4.6)
        bajo_ = {"robledal": [("fern", 3), ("leaf_litter", 4), ("bush", 1), ("short_grass", 2)], "pinar": [("fern", 5), ("large_fern", 2), ("leaf_litter", 2), ("brown_mushroom", 1)], "abedular": [("lily_of_the_valley", 3), ("fern", 2), ("short_grass", 3)],
                 "otono": [("leaf_litter", 7), ("bush", 1), ("short_grass", 2)], "cerezos": [("pink_tulip", 2), ("allium", 1), ("short_grass", 3)]}[clase]
        for _ in range(9):
            corro(*en(azar_t(), rng.uniform(18, 30)), 4.5, bajo_, 0.7, "podzol" if clase == "pinar" and rng.random() < 0.6 else None)
        penasco(*en(azar_t(0.7), rng.uniform(22, 27)), rng.uniform(1.4, 2.2))
        for _ in range(2):
            corro(*en(azar_t(), rng.uniform(5, 10)), 3.5, bajo_, 0.5)
    # Entre la muralla y el camino, poca cosa: algún árbol pequeño y matas de flores.
    for _ in range(2):
        plantar(*en(azar_t(), rng.uniform(6.5, 9)), rng.choice(monte if monte and "abeto" not in monte and "chopo" not in monte else ("abedul", "florido", "cerezo")), 6, 2.5, 9)
    for _ in range(3):
        corro(*en(azar_t(), rng.uniform(4, 9)), rng.uniform(2.5, 4), [(rng.choice(pz.FLORES), 4), ("short_grass", 3)], 0.6)
# Las esquinas: bosque mezclado y una roca grande.
for sx in (-1, 1):
    for sz in (-1, 1):
        cx, cz = sx * 241, (LEJOS_S + 19 if sz > 0 else -LEJOS_N - 20)
        penasco(cx + sx * 5, cz + sz * 5, 3.2)
        for _ in range(70):
            plantar(cx + rng.uniform(-14, 14), cz + rng.uniform(-15, 15), rng.choice(["roble", "abeto", "abedul", "florido"]), rng.randint(7, 10), rng.uniform(2.8, 3.6), 4.8)
        for _ in range(7):
            corro(cx + rng.uniform(-14, 14), cz + rng.uniform(-15, 15), 4.5, [("fern", 4), ("leaf_litter", 3), ("short_grass", 3), ("bush", 1)], 0.7)
# Y hierba en todo lo demás.
for a, b in zip(*np.nonzero(FUERA & ~ocupado & ~mojado)):
    x, z = int(a) - R, int(b) - RZ
    q = rng.random()
    if q < 0.3:
        planta(x, z, "short_grass")
    elif q < 0.35:
        alta(x, z, "tall_grass")
    elif q < 0.36:
        planta(x, z, "bush")

# Lo que Alrededores.java necesita para llevar todo esto a un mundo ya creado, con su relieve, y para seguir plantando más allá del dibujo.
estados_ = sorted({m for *_, bl in MUESTRAS for m in bl.values()})
(RECURSOS / "alrededores.json").write_text(json.dumps({
    "estados": ["minecraft:" + e if ":" not in e.split("[")[0] else e for e in estados_],
    "muestras": [{"clase": tipo, "alto": h, "bloques": [v for c, m in bl.items() for v in (*c, estados_.index(m))]} for tipo, h, bl in MUESTRAS],
    "arboles": [v for q in PLANTADOS for v in q],
    "charcos": [v for q in CHARCOS for v in q],
}, separators=(",", ":")))
print("alrededores:", len(meta["puertas"]), "puertas,", len(PLANTADOS), "árboles,", len(CHARCOS), "lagunas |", " ".join(que_hay))
