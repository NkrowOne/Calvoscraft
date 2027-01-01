# Fragmento de ciudad.py: la casita de los pomelos, en el prado que hay entre la noria y la ladera de Calvos.gg, con el globo de la abeja por encima.
#
# Mira al este, hacia la calle. Los pomelos, los cajones, las contraventanas y la abeja son modelos de esculpir_casita.py; aquí van los bloques y el sitio de cada modelo.
# Medidas de la casa: `u` va hacia la derecha de quien la mira de frente, `w` sale hacia la calle e `y` es la altura. (0, 0) es el centro.
azar_desde(810600)
CASITA = (-87, 66)
#: La escala de cada modelo y a cuánto de su pie está el centro, en bloques. También las lee esculpir_casita.py.
MODELOS = {
    "frutos": (4, 0.8), "cajon": (2.1, 2.2), "frente": (3.4, 0.5), "lado": (2.3, 0.5), "buhardilla": (1.8, 1),
    "gigante": (1.3, 1.75), "monton": (1.4, 1.3), "abeja": (8.2, 1.4), "ala_cristal": (4.8, 0),
}


def casita(cx, cz):
    S = P + 2  # el suelo de tablas: se pisa encima
    CLARA, TABLA, VIGA = "stripped_oak_wood", "oak_planks", "stripped_oak_log"
    BASE = [("cobblestone", 5), ("andesite", 2), ("mossy_cobblestone", 1), ("stone_bricks", 1)]
    TEJA = [("spruce", 9), ("dark_oak", 2)]

    def pon(u, y, w, b, encima=True):
        (L.pon if encima else L.si_libre)(cx + w, y, cz - u, girar_estado(b, 3))

    def esc(b, mira, media="bottom"):
        return f"{b}_stairs[facing={mira},half={media},shape=straight]"

    def losa(b, media="bottom"):
        return f"{b}_slab[type={media}]"

    def figura(modelo, u, y, w, giro=0, modo="", vista=1.5, **mas):
        """`y`, la altura de su pie. Los modelos miran al norte: con 90 grados más, hacia donde mira la casa."""
        e, medio = MODELOS[modelo]
        meta["figuras"].append({"m": f"casita/{modelo}", "x": round(cx + 0.5 + w, 3), "y": round(y + medio, 3), "z": round(cz + 0.5 - u, 3), "giro": (giro + 90) % 360, "e": e, "modo": modo, "vista": vista, **mas})

    llano(cx - 8, cz - 15, cx + 14, cz + 10, P)
    # --- Zócalo de piedra, tarima y escalones ---
    for u in range(-8, 9):
        for w in range(-5, 9):
            canto = abs(u) == 8 or w in (-5, 8)
            pon(u, S - 1, w, pz.mezcla(rng, BASE) if canto else "cobblestone")
            pon(u, S, w, (CLARA + ("[axis=z]" if abs(u) == 8 else "[axis=x]")) if canto else TABLA)
    for u in range(-2, 3):
        pon(u, S, 9, esc("oak", "north"))
        pon(u, S - 1, 9, TABLA)
        pon(u, S - 1, 10, esc("oak", "north"))
    for s in (-3, 3):
        pon(s, S - 1, 9, TABLA)
        pon(s, S, 9, losa("oak"))
        pon(s, S - 1, 10, losa("oak"))
    # --- Paredes ---
    for u in range(-5, 6):
        for w in range(-5, 6):
            borde, esquina = max(abs(u), abs(w)) == 5, abs(u) == 5 == abs(w)
            for y in range(S + 1, S + 7):
                if esquina:
                    b = CLARA + "[axis=y]"
                elif borde and y == S + 6:
                    b = CLARA + ("[axis=x]" if abs(w) == 5 else "[axis=z]")
                elif borde:
                    b = "polished_diorite" if y == S + 1 else muro_casita(y)
                else:
                    b = TABLA if y == S + 6 else "air"
                pon(u, y, w, b)
    # Hastiales.
    for w in (-5, 5):
        for u in range(-4, 5):
            for y in range(S + 7, S + 12 - abs(u)):
                pon(u, y, w, muro_casita(y))
    # --- Tejado: dos aguas muy inclinadas y, alrededor, el porche ---
    for w in range(-6, 7):
        remate = abs(w) == 6
        for u in range(-6, 7):
            a = abs(u)
            if a == 0:
                continue
            mad = "oak" if remate else "dark_oak" if abs(w) == 5 else pz.mezcla(rng, TEJA)
            sube, baja = ("west", "east") if u > 0 else ("east", "west")
            y = S + 12 - a
            pon(u, y, w, esc(mad, sube))
            if remate and a < 6 and (a > 2 or w < 0):
                pon(u, y - 1, w, esc(mad, baja, "top"))
            elif not remate and a < 5 and abs(w) < 5:
                pon(u, y - 1, w, esc("spruce", baja, "top"))
    for w in range(-8, 9):
        if abs(w) <= 7:
            pon(0, S + 12, w, CLARA + "[axis=z]")
        if abs(w) >= 6:
            pon(0, S + 13, w, CLARA + "[axis=z]")
        if abs(w) == 8:
            pon(0, S + 14, w, CLARA + "[axis=z]")
    # El alero, a medio bloque por paso: por los lados y por delante, con las esquinas a dos aguas.
    for u in range(-9, 10):
        for w in range(-6, 10):
            lado, frente = (abs(u) - 6) if abs(u) > 6 else 0, (w - 5) if w > 5 else 0
            if not lado and not frente or abs(u) <= 6 and w <= 6 and lado == 0 and frente == 0:
                continue
            n = max(lado + 1 if lado else 0, frente)  # 1, pegado a la pared; 4, el borde
            alto = S + 7 - n / 2  # por dónde va la cara de arriba
            y = math.ceil(alto) - 1
            mad = "oak" if n == 4 or w == -6 else pz.mezcla(rng, TEJA)
            if n == 3:
                pon(u, y, w, mad + "_planks")
            else:
                pon(u, y, w, losa(mad, "top" if alto == int(alto) else "bottom"), encima=L.ver(cx + w, y, cz - u).split("_stairs")[0] not in ("oak",))
    # El tejadillo de la entrada.
    for w in range(7, 11):
        for u in range(-4, 5):
            alto = S + 8 - abs(u) / 2
            y = math.ceil(alto) - 1
            mad = "oak" if w == 10 or abs(u) == 4 else "spruce"
            if w == 10 or abs(u) < 4:
                pon(u, y, w, losa(mad, "top" if alto == int(alto) else "bottom"))
            if w == 9:
                for j in range(S + 5, y):
                    pon(u, j, w, CLARA + "[axis=x]" if j == S + 5 else muro_casita(j))
    # --- Porche: postes, vigas, barandilla y faroles ---
    for u in range(-8, 9):
        for w in range(-5, 9):
            canto = abs(u) == 8 or w == 8
            if not canto:
                continue
            poste = (abs(u), w) in ((8, 8), (3, 8), (8, 2), (8, -5))
            pon(u, S + 4, w, CLARA + ("[axis=x]" if w == 8 else "[axis=z]"))
            if poste:
                for y in range(S + 1, S + 4):
                    pon(u, y, w, VIGA + "[axis=y]")
            elif not (w == 8 and abs(u) < 3):
                pon(u, S + 1, w, "oak_fence")
    for s in (-1, 1):
        for u, w in ((6, 7), (7, 0), (7, -4)):
            pon(s * u, S + 4, w, "lantern[hanging=true]")
            pon(s * u, S + 5, w, losa("spruce", "top"), encima=False)
    # --- Puerta y ventanas ---
    for y in (S + 1, S + 2, S + 3):
        for s in (-1, 1):
            pon(s, y, 5, VIGA + "[axis=y]")
    pon(0, S + 3, 5, "glass_pane")
    for u in (-1, 0, 1):
        pon(u, S + 4, 5, CLARA + "[axis=x]")
    for y, mitad in ((S + 1, "lower"), (S + 2, "upper")):
        pon(0, y, 5, f"spruce_door[facing=north,half={mitad},hinge=left,open=false]")
    for y in (S + 2, S + 3):
        for s in (-1, 1):
            for u in (3, 4):
                pon(s * u, y, 5, "glass_pane")
            for w in (-3, -2, 1, 2):
                pon(5 * s, y, w, "glass_pane")
        for u in (-1, 0, 1):
            pon(u, y, -5, "glass_pane")
    for y in (S + 8, S + 9):
        for u in (-1, 0, 1):
            pon(u, y, 5, "glass_pane")
            pon(u, y, -5, "glass_pane")
    # --- Por dentro ---
    for u in range(-4, 5):
        for w in range(-4, 5):
            pon(u, S + 7, w, "light[level=13]", encima=False)
    for u, w in ((-2, 2), (2, 2), (-2, -2), (2, -2)):
        pon(u, S + 5, w, "lantern[hanging=true]")
    for w in (-3, -1, 1, 3):
        for u in range(-4, 5):
            pon(u, S + 6, w, CLARA + "[axis=x]")
    for u in range(-4, 5):  # cocina, al fondo
        pon(u, S + 1, -4, {-4: "barrel[facing=up,open=false]", -3: "smoker[facing=south,lit=false]", -2: "oak_planks", -1: "water_cauldron[level=3]", 0: "oak_planks", 1: "crafting_table", 2: "oak_planks", 3: "composter[level=5]", 4: "barrel[facing=up,open=false]"}[u])
    for u, b in ((-2, "potted_azalea_bush"), (0, "potted_orange_tulip"), (4, "barrel[facing=south,open=false]"), (-4, "barrel[facing=south,open=false]"), (2, "orange_candle[candles=3,lit=true,waterlogged=false]")):
        pon(u, S + 2, -4, b)
    for u, w, b in ((0, 1, "oak_fence"), (-1, 1, esc("spruce", "west")), (1, 1, esc("spruce", "east")), (-4, 3, "bookshelf"), (-4, 4, "bookshelf"), (4, 4, "hay_block[axis=y]"), (4, 3, "barrel[facing=up,open=false]")):
        pon(u, S + 1, w, b)
    pon(0, S + 2, 1, "orange_carpet")
    pon(-4, S + 2, 4, "potted_fern")
    for u in range(-2, 3):
        for w in (-1, 0, 2, 3):
            pon(u, S + 1, w, "orange_carpet" if abs(u) < 2 else "yellow_carpet", encima=False)
    # En el porche, un banco y macetas.
    for u in (-7, 7):
        pon(u, S + 1, 7, "potted_azalea_bush")
    for w in (-3, -2):
        pon(6, S + 1, w, "air")
    pon(-6, S + 1, 6, "barrel[facing=up,open=false]")
    pon(-6, S + 2, 6, "potted_flowering_azalea_bush")

    for u, w in ((-6, 3), (-6, -3), (6, 3), (6, -3), (-4, 7), (0, 7), (4, 7), (0, 10), (-8, 10), (8, 10)):
        pon(u, S + 3, w, "light[level=12]", encima=False)

    # --- Camino hasta la calle ---
    # La calle acababa aquí en un árbol con su seto, que tapaba la casa: ahora lleva hasta la puerta, y el árbol está al otro lado del camino.
    L.arboles[:] = [q for q in L.arboles if not (cx + 15 < q[0][0] < cx + 26 and cz - 9 < q[0][2] < cz - 3)]
    for x in range(cx + 14, cx + 27):
        for z in range(cz - 10, cz - 2):
            for y in range(P + 1, P + 20):
                if x > cx + 15 and z > cz - 9 or "leaves" in L.ver(x, y, z):
                    L.pon(x, y, z, "air")
            if z > cz - 9 and x > cx + 15:
                pinta(x, z, P, "grass_block")
    traza = [(cx + 20.5, cz - 10), (cx + 20, cz - 6.5), (cx + 17, cz - 2.5), (cx + 11, cz)]
    for x in range(cx + 11, cx + 25):
        for z in range(cz - 11, cz + 4):
            d = 9
            for (ax, az), (bx, bz) in zip(traza, traza[1:]):
                q = min(1, max(0, ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2)))
                d = min(d, math.hypot(x - ax - q * (bx - ax), z - az - q * (bz - az)))
            if (d <= 2.1 or x <= cx + 12 and abs(z - cz) <= 2) and L.ver(x, P, z) == "grass_block":
                pinta(x, z, P, pz.mezcla(rng, [("cobblestone", 5), ("andesite", 3), ("gravel", 1), ("mossy_cobblestone", 1)]))
                L.pon(x, P + 1, z, "air")
    pz.arbol(L, cx + 27, P + 1, cz + 3, "florido", 5, 2.3, rng)
    for x in range(cx - 8, cx + 27):  # un jardín de flores bajas
        for z in range(cz - 14, cz + 11):
            if L.ver(x, P, z) == "grass_block" and rng.random() < (0.3 if x < cx + 15 else 0.12):
                L.si_libre(x, P + 1, z, rng.choice(("short_grass", "short_grass", "fern", "orange_tulip", "oxeye_daisy", "azure_bluet", "dandelion")))

    # --- Árboles: la copa es siempre la misma, girada, y sus pomelos van en un solo modelo ---
    for x, z, giro in ((cx - 4, cz - 11, 1), (cx - 4, cz + 13, 2), (cx + 7, cz + 13, 0)):
        pomelero(x, z, giro)

    # --- Modelos ---
    figura("frente", 0, S + 2, 5.5)
    for s in (-1, 1):
        figura("lado", 5.5 * s, S + 2, -0.5, giro=-90 * s)
    figura("buhardilla", 0, S + 8, 5.5)

    def macizo(u0, u1, w0, w1, alto):
        """Lo que choca de un modelo."""
        for u in range(u0, u1 + 1):
            for w in range(w0, w1 + 1):
                for j in range(1, alto + 1):
                    pon(u, P + j, w, "barrier")

    for u in (-8, 8):
        figura("cajon", u + 0.5 * (u > 0), P + 1, 11, vista=2)
        macizo(u - 2, u + 2, 9, 12, 2)
    figura("monton", 4.4, P + 1, 11)
    macizo(5, 5, 11, 11, 1)
    for u, w, giro in ((11, 2, -30), (-11, 13, 140)):
        figura("gigante", u, P + 1, w, giro=giro)
        macizo(u - 1, u + 1, w, w, 2)
        macizo(u, u, w - 1, w + 1, 2)
    # El globo de la abeja: sube y baja despacio, y mueve las alas (Comercios.java).
    ALTO = S + 19
    VUELA = {"vista": 3, "lejos": 150, "calle": True, "tramo": 0.6}
    figura("abeja", 0, ALTO + 10.2, 0, modo="flota", **VUELA)
    for s in (-1, 1):
        figura("ala_cristal", 5.4 * s, ALTO + 10.2 + 9, 2.2, giro=180 if s > 0 else 0, modo="ala", **VUELA)
    for u, y, w in ((0, -3, 0), (8, 6, 0), (-8, 6, 0), (0, 6, 11), (0, 6, -11), (0, 15, 0), (0, -3, 5), (3, -3, -3)):
        pon(u, ALTO + 10 + y, w, "light[level=15]", encima=False)
    meta["edificios"].append({"n": "CASITA DE LOS POMELOS", "x0": cx - 5, "z0": cz - 5, "x1": cx + 5, "z1": cz + 5, "y0": P, "y1": S + 12})


def muro_casita(y):
    """El naranja vivo del cemento en polvo. No se cae: debajo de cada bloque hay otro, una viga o el cristal de una ventana."""
    return "orange_concrete_powder"


def copa_pomelero(i, j, k):
    """Cuánto falta para el borde de la copa en ese punto, medido desde su centro; negativo por dentro. La usa también esculpir_casita.py."""
    return min(math.sqrt((i - a) ** 2 / rx**2 + (j - b) ** 2 / ry**2 + (k - c) ** 2 / rz**2) - 1 for a, b, c, rx, ry, rz in COPA_POMELERO)


COPA_POMELERO = ((0, 0, 0, 3.9, 3.6, 3.9), (0.3, 2.6, -0.2, 2.9, 2.9, 2.9), (-1.2, -1.2, 1.1, 3.4, 2.4, 3.2), (1.3, -1, -1.2, 3.1, 2.4, 3.1))


def pomelero(x, z, giro):
    y = next(y for y in range(P + 20, P - 1, -1) if L.ver(x, y, z).split("[")[0] in ("grass_block", "moss_block", "dirt"))
    for i in range(-2, 3):  # el pie, llano: entre las raíces y la ladera no queda ningún hoyo
        for k in range(-2, 3):
            if i * i + k * k <= 5:
                for j in range(y - 4, y):
                    L.pon(x + i, j, z + k, "dirt")
                L.pon(x + i, y, z + k, "grass_block")
                for j in range(y + 1, y + 4):
                    L.pon(x + i, j, z + k, "air")
    with L.arbol(x, y + 1, z):
        for j in range(-1, 8):
            L.pon(x, y + j, z, "dark_oak_wood[axis=y]")
        for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            L.pon(x + i, y + 5, z + k, "dark_oak_wood[axis=y]")
        for i in range(-5, 6):
            for k in range(-5, 6):
                for j in range(-4, 7):
                    if copa_pomelero(i, j, k) <= 0:
                        a, c = i, k
                        for _ in range(giro):
                            a, c = -c, a
                        L.si_libre(x + a, y + 8 + j, z + c, pz.mezcla(rng, [("azalea_leaves", 5), ("oak_leaves", 3), ("jungle_leaves", 3)]) + "[persistent=true]")
    for i, k in ((1, 0), (0, -1)):  # las raíces, aparte del árbol: arboledas.py quita las ramas que se ven sueltas
        L.pon(x + i, y + 1, z + k, "dark_oak_wood[axis=y]")
    meta["figuras"].append({"m": "casita/frutos", "x": x + 0.5, "y": y + 8.5 + MODELOS["frutos"][1], "z": z + 0.5, "giro": giro * 90, "e": MODELOS["frutos"][0], "modo": "", "vista": 2})


casita(*CASITA)
