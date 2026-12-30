# Fragmento de ciudad.py: avenida, pasajes de las parcelas pequeñas, paseo del lago, plaza del Gran Cerezo y parques nuevos.


def llano(x0, z0, x1, z1, y, arriba="grass_block"):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for j in range(1, 24):
                if not L.libre(x, y + j, z):
                    L.pon(x, y + j, z, "air")
            tierra(x, z, y, arriba)
            ocupado[idx(x, z)] = True


def pinta(x, z, y, b):
    L.pon(x, y, z, b)
    ocupado[idx(x, z)] = True


def bola(cx, cy, cz, r, hojas):
    """Arbusto recortado en bola."""
    for i in range(-3, 4):
        for j in range(-3, 4):
            for k in range(-3, 4):
                if i * i + j * j + k * k <= r * r:
                    L.si_libre(cx + i, cy + j, cz + k, hojas() if callable(hojas) else hojas)


# --- Avenida: acequias con luz, árboles, parterres y bancos a los dos lados ---------------------------------------------------
for n_t, (z0, z1) in enumerate(TRAMOS):
    azar_desde(700100 + n_t)
    y = P
    tipo = "cerezo" if z0 < 0 else "otono"
    llano(-16, z0, -6, z1, y)
    llano(5, z0, 15, z1, y)
    for sg in (-1, 1):
        col = lambda d: d if sg > 0 else -1 - d  # d = distancia al eje, desde 5
        for v in range(32):
            z, medio = z0 + v, 13 <= v <= 18
            # Una acequia ancha entre dos bordillos, pegada al paseo y cortada en el centro para poder cruzar.
            if 2 <= v <= 29 and not medio:
                punta = v in (2, 12, 19, 29)
                for d in (5, 6, 7, 8):
                    if d in (6, 7) and not punta:
                        L.pon(col(d), y - 1, z, "sea_lantern" if v % 4 == 0 and d == 6 else "light_blue_concrete")
                        pinta(col(d), z, y, "water")
                    else:
                        pinta(col(d), z, y, "smooth_quartz")
            elif medio:
                for d in range(5, 16):
                    if d <= 15:
                        pinta(col(d), z, y, LOSA["borde"] if v in (13, 18) else LOSA["claro" if (d // 2 + v // 2) % 2 else "medio"])
            if v in (0, 31):
                continue
            if not medio:
                for d in (10, 11, 12):
                    if d == 11 and v in (5, 10, 21, 26):
                        continue
                    L.pon(col(d), y + 1, z, pz.mezcla(rng, SETO) + HOJA if d != 11 and v % 11 in (4, 5, 6, 10) else pz.FLORES[(v // 4 + d) % len(pz.FLORES)])
        for v in (5, 10, 21, 26):
            pz.arbol(L, col(11), y + 1, z0 + v, tipo, 6, 2.5, rng)
        for v in (2, 12, 19, 29):
            md.farola(L, col(6), y + 1, z0 + v)
        for d in (11, 12, 13):
            L.pon(col(d), y + 1, z0 + 13, "spruce_stairs[facing=north,half=bottom,shape=straight]")
            L.pon(col(d), y + 1, z0 + 18, "spruce_stairs[facing=south,half=bottom,shape=straight]")

    # Los dos extremos, si la calle queda más baja, se rematan con piedra en vez de tierra.
    for z, fuera_ in ((z0, z0 - 1), (z1, z1 + 1)):
        for x in range(-16, 16):
            if not -5 <= x <= 4 and s(x, fuera_) < y:
                for yy in range(y - 2, y + 1):
                    L.pon(x, yy, z, "stone_bricks" if yy < y else "polished_andesite")

# --- Pasajes entre las parcelas pequeñas: un arco de flores en cada boca y una pérgola en el centro ---------------------------------
def pasaje(x0, z0, tipo):

    def arco(ns, t):
        sitio = lambda u: (x0 + u, z0 + t) if ns else (x0 + t, z0 + u)
        y = max(s(*sitio(15)), s(*sitio(16)))
        for u in (14, 17):
            x, z = sitio(u)
            for q in range(s(x, z) + 1, y + 5):
                L.pon(x, q, z, "polished_deepslate" if q == s(x, z) + 1 else "quartz_pillar[axis=y]")
        for u in range(14, 18):
            x, z = sitio(u)
            L.pon(x, y + 5, z, f"stripped_oak_log[axis={'x' if ns else 'z'}]")
            L.si_libre(x, y + 6, z, hojas_de(tipo))
        x, z = sitio(15)
        L.pon(x, y + 4, z, "lantern[hanging=true]")

    for ns in (True, False):
        for t in (0, 31):
            arco(ns, t)
    arco(True, 7)
    arco(True, 24)
    y = max(s(x0 + 15, z0 + 15), s(x0 + 16, z0 + 16))
    for u in range(14, 18):
        for v in range(14, 18):
            x, z = x0 + u, z0 + v
            if u in (14, 17) and v in (14, 17):
                for q in range(s(x, z) + 1, y + 5):
                    L.pon(x, q, z, "polished_deepslate" if q == s(x, z) + 1 else "quartz_pillar[axis=y]")
            elif u in (15, 16) and v in (15, 16):
                L.pon(x, s(x, z), z, "smooth_quartz" if "_slab" not in L.ver(x, s(x, z) + 1, z) else L.ver(x, s(x, z), z))
            if u in (14, 17) or v in (14, 17):
                L.pon(x, y + 5, z, f"stripped_oak_log[axis={'z' if u in (14, 17) else 'x'}]")
                L.si_libre(x, y + 6, z, hojas_de(tipo))
            else:
                L.pon(x, y + 5, z, hojas_de(tipo))
    L.pon(x0 + 15, y + 4, z0 + 15, "lantern[hanging=true]")


azar_desde(700200)
for i, j in espejo(PEQUENAS):
    pasaje(i * CELDA - 16, j * CELDA - 16, rng.choice(["florido", "cerezo"]))

# --- Paseo del lago: un camino continuo que bordea el río y los dos lagos hasta las puertas -------------------------------------------
azar_desde(700300)
from scipy import ndimage

d_rio2 = distancia(agua, 9)
franja = (np.abs(XC) > 104) & (np.abs(XC) < 214) & (Z >= -17) & (Z <= 16) & ~en_puentes & ~es_parcela
for a, b in zip(*np.nonzero(franja & ~agua)):
    x, z = int(a) - R, int(b) - RZ
    y, d = s(x, z), int(d_rio2[a, b])
    if calle[a, b] or es_parcela[a, b]:
        continue
    limpiar(x, z, 14, True)
    if d >= 2:
        tierra(x, z, y)
    ocupado[a, b] = False
# Tres losas de ancho, a dos bloques del agua. La distancia es la real, en línea recta: así el dibujo también sigue las curvas.
d_paseo = ndimage.distance_transform_edt(~agua)
borde_l = franja & ~agua & (d_paseo > 2.4) & (d_paseo <= 5.4) & ~calle
for a, b in zip(*np.nonzero(borde_l)):
    losa(int(a) - R, int(b) - RZ, P, "claro" if 3.4 < d_paseo[a, b] <= 4.4 else "borde")
# Los dos puentes de en medio llegan hasta la calle, y de cada puerta de la muralla sale un paso hasta la orilla.
enlace = np.zeros_like(calle)
for a, b in zip(*np.nonzero(franja & ~agua & ~borde_l & ~calle)):
    x, z = int(a) - R, int(b) - RZ
    if -2 <= abs(x + 0.5) - 120 < 2 and d_paseo[a, b] > 5 or -3 <= z <= 2 and abs(x + 0.5) > 190 and d_paseo[a, b] > 5:
        enlace[a, b] = True
enlace |= (np.abs(XC) > 213) & (np.abs(XC) < 217) & (Z >= -3) & (Z <= 2) & ~camina
for a, b in zip(*np.nonzero(enlace)):
    x, z = int(a) - R, int(b) - RZ
    limpiar(x, z, 14, True)
    if abs(x) > 180:
        m = "borde" if z in (-3, 2) else "cuarzo" if z in (-1, 0) else "claro"
    else:
        m = "borde" if abs(abs(x + 0.5) - 120) > 1 else "medio" if z % 4 == 0 else "claro"
    losa(x, z, P, m)
for a, b in zip(*np.nonzero(franja & ~agua & ~borde_l & ~calle)):
    x, z, d = int(a) - R, int(b) - RZ, int(d_rio2[a, b])
    if ocupado[a, b] or es_parcela[a, b]:
        continue
    if d == 1:
        if rng.random() < 0.16 and L.ver(x, s(x, z), z) in ("sand", "moss_block", "gravel"):
            L.pon(x, s(x, z), z, "moss_block")
            L.pon(x, s(x, z) + 1, z, "short_grass")
    elif d == 2:
        L.pon(x, s(x, z) + 1, z, rng.choice(["short_grass", "fern", "blue_orchid", "cornflower", "short_grass", "azure_bluet"])) if rng.random() < 0.7 else None
    elif d == 6 and x % 13 == 6:
        md.farola(L, x, s(x, z) + 1, z)
        ocupado[a, b] = True
    elif d == 6 and x % 13 in (1, 2, 3) and abs(z) < 15:
        L.pon(x, s(x, z) + 1, z, f"spruce_stairs[facing={'south' if z > 0 else 'north'},half=bottom,shape=straight]")
        ocupado[a, b] = True
    elif rng.random() < 0.55:
        L.pon(x, s(x, z) + 1, z, rng.choice(["short_grass", "short_grass", pz.FLORES[(x // 9) % len(pz.FLORES)], pz.FLORES[(x // 9) % len(pz.FLORES)]]))
for lado in (-1, 1):
    tipo, puestos = ("cerezo", []) if lado > 0 else ("abedul", [])
    for a, b in zip(*np.nonzero(franja & ~agua & (d_rio2 >= 7) & ~calle & (X * lado > 0))):
        x, z = int(a) - R, int(b) - RZ
        if abs(z) <= 14 and all((x - p) ** 2 + (z - q) ** 2 > 150 for p, q in puestos) and not any(en_puentes[idx(x + i, z)] for i in range(-4, 5)) and not any(enlace[idx(x + i, z + k)] or borde_l[idx(x + i, z + k)] for i in (-2, 0, 2) for k in (-2, 0, 2)):
            puestos.append((x, z))
            for i in (-1, 0, 1):
                for k in (-1, 0, 1):
                    L.pon(x + i, s(x + i, z + k) + 1, z + k, "air") if L.ver(x + i, s(x + i, z + k) + 1, z + k) not in ("air",) and "stairs" not in L.ver(x + i, s(x + i, z + k) + 1, z + k) else None
            pz.arbol(L, x, s(x, z) + 1, z, tipo, rng.randint(6, 7), 2.7, rng)


def templete(cx, cz, y):
    """Mirador sobre el lago: tarima de madera, ocho columnas blancas y cubierta de cobre, con una pasarela hasta la orilla."""
    for x in range(-6, 7):
        for z in range(-6, 7):
            q = math.hypot(x, z)
            if q <= 5.6:
                L.pon(cx + x, y, cz + z, "smooth_quartz" if q > 4.7 else "spruce_planks")
                L.pon(cx + x, y - 1, cz + z, "sea_lantern" if q < 1 else "spruce_planks") if q < 5 else None
                for j in range(1, 9):
                    L.pon(cx + x, y + j, cz + z, "air")
            for j, r in ((5, 6.0), (6, 4.8), (7, 3.4), (8, 1.9)):
                if q <= r and (j == 5 or q > r - 1.7):
                    L.pon(cx + x, y + j, cz + z, "smooth_quartz" if j == 5 and q > 5 else "waxed_oxidized_cut_copper" if j < 8 else "waxed_cut_copper")
    for g in range(0, 360, 45):
        x, z = round(4.9 * math.cos(math.radians(g + 22.5))), round(4.9 * math.sin(math.radians(g + 22.5)))
        for j in range(1, 5):
            L.pon(cx + x, y + j, cz + z, "quartz_pillar[axis=y]")
    for x in range(-6, 7):
        for z in range(-6, 7):
            if 4.7 < math.hypot(x, z) <= 5.6 and L.libre(cx + x, y + 1, cz + z) and abs(z) > 1:
                L.pon(cx + x, y + 1, cz + z, "dark_oak_fence")
    L.pon(cx, y + 9, cz, "lightning_rod[facing=up]")
    L.pon(cx, y + 4, cz, "lantern[hanging=true]")
    SUELO[idx(cx, cz)] = y


for lado in (-1, 1):
    cx = 178 if lado > 0 else -179
    cz = int(round(float(zrio[idx(cx, 0)])))
    # La barca que había en el centro del lago se cambia de sitio.
    for x in range(cx - 9, cx + 10):
        for z in range(cz - 9, cz + 10):
            if agua[idx(x, z)]:
                for y in range(AGUA + 1, AGUA + 12):
                    L.pon(x, y, z, "air")
                L.pon(x, AGUA, z, "water")
    templete(cx, cz, AGUA + 1)
    for sg in (lado,):  # la pasarela sale hacia la puerta de la muralla
        x = cx + sg * 5
        while agua[idx(x, cz)] or d_rio2[idx(x, cz)] < 3:
            for k in (-1, 0, 1):
                y = AGUA + 1
                L.pon(x, y, cz + k, "spruce_planks")
                for j in range(1, 4):
                    L.pon(x, y + j, cz + k, "air")
                if x % 4 == 0 and k:
                    for q in range(AGUA - 3, y):
                        L.pon(x, q, cz + k, "spruce_log[axis=y]")
            if (x - cx) % 5 == 0 and abs(x - cx) > 6:
                for k in (-2, 2):
                    if agua[idx(x, cz + k)]:
                        for q in range(AGUA - 3, AGUA + 2):
                            L.pon(x, q, cz + k, "spruce_log[axis=y]")
                        L.pon(x, AGUA + 2, cz + k, "lantern[hanging=false]")
            x += sg
    pz.barca(L, cx + 2, AGUA + 1, cz + 9, 0, "light_blue" if lado > 0 else "white")


# --- Plaza del Gran Cerezo ------------------------------------------------------------------------------------------------
azar_desde(700400)
px0, pz0, px1, pz1 = PLAZA_N
PZ = -280  # el centro de la plaza está en (0, -280)
llano(px0, pz0, px1, pz1, PN)
for x in range(px0, px1 + 1):
    for z in range(pz0, pz1 + 1):
        dx, dz = x + 0.5, z + 0.5 - PZ
        q = math.hypot(dx, dz)
        ang = (math.degrees(math.atan2(dz, dx)) + 360) % 45
        if q < 4.4:
            alto = 1 if q < 3.2 else 0
            for j in range(alto + 1):
                L.pon(x, PN + j, z, "moss_block" if j == alto else "dirt")
        elif 5.2 <= q < 8.8:
            L.pon(x, PN - 2, z, "sea_lantern" if (x + z) % 5 == 0 else "light_blue_concrete")
            L.pon(x, PN - 1, z, "water")
            L.pon(x, PN, z, "water")
        elif q < 9.8:
            L.pon(x, PN, z, "smooth_quartz")
            if q >= 8.8:
                L.pon(x, PN + 1, z, "smooth_quartz_slab[type=bottom]")
        elif q < 17.6 or -5 <= x <= 4 or -282 <= z <= -279:
            if q >= 17.6 and -5 <= x <= 4:
                d = min(x + 5, 4 - x)
                m = "polished_deepslate" if d == 0 else "smooth_quartz" if d == 4 else "stone_bricks" if d == 1 else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite"
            elif q >= 17.6:
                m = "polished_deepslate" if z in (-282, -279) else LUZ_SUELO if x % 8 == 0 and z == -281 else "smooth_stone" if (x // 2) % 2 else "polished_andesite"
            elif q < 10.8 or q >= 16.6:
                m = "polished_deepslate"
            elif 13.2 <= q < 14.2:
                m = "pink_concrete"
            elif min(ang, 45 - ang) * math.pi / 180 * q < 0.7:
                m = "smooth_quartz"
            else:
                m = "smooth_stone" if int(q) % 2 else "polished_andesite"
            L.pon(x, PN, z, m)
# Los cantos de la plaza, donde la calle queda más baja, se rematan con piedra.
for x in range(px0, px1 + 1):
    for z in range(pz0, pz1 + 1):
        if L.ver(x, PN, z) == "grass_block" and any(not (px0 <= x + i <= px1 and pz0 <= z + k <= pz1) and s(x + i, z + k) < PN for i, k in CUATRO):
            for yy in range(PN - 2, PN + 1):
                L.pon(x, yy, z, "stone_bricks" if yy < PN else "polished_andesite")


def gran_cerezo(cx, cz, y):
    """El árbol de la plaza: raíces, tronco que se estrecha, nueve ramas y farolillos colgados."""
    for j in range(-1, 14):
        r = 2.6 - 0.11 * j + (1.3 * (1 - j / 3) if j < 3 else 0)
        ox, oz = 0.9 * math.sin(j / 4.5), 0.7 * math.sin(j / 6 + 1) - 0.6
        for i in range(-5, 5):
            for k in range(-5, 5):
                a_ = math.atan2(k + 0.5, i + 0.5)
                if math.hypot(i + 0.5 - ox, k + 0.5 - oz) < r * (1 + (0.22 * math.cos(5 * a_) if j < 3 else 0)):
                    L.pon(cx + i, y + j, cz + k, "cherry_wood[axis=y]")
    puntas = []
    for n in range(9):
        a_ = n * math.tau / 9 + 0.2
        l = 8.4 if n % 3 else 6.2
        ini, fin = (cx + round(math.cos(a_)), y + 8 + n % 3, cz + round(math.sin(a_))), (cx + math.cos(a_) * l, y + (13 if n % 3 else 16) + rng.uniform(-0.6, 0.8), cz + math.sin(a_) * l)
        pz.rama(L, ini, fin, "cherry")
        pz.rama(L, (ini[0], ini[1] - 1, ini[2]), fin, "cherry")
        puntas.append(tuple(round(v) for v in fin))
    hojas = lambda: "cherry_leaves" + HOJA
    for p in puntas:
        pz.copa(L, p[0], p[1] + 1, p[2], 5.2, 3.3, 5.2, hojas, rng, 0.05)
    pz.copa(L, cx, y + 18, cz, 7.5, 4.6, 7.5, hojas, rng, 0.05)
    pz.copa(L, cx, y + 21, cz, 4.6, 3.6, 4.6, hojas, rng, 0.05)
    for n in range(12):
        a_ = n * math.tau / 12
        for r in (6.5, 10.5) if n % 2 else (8.5,):
            x, z = round(cx + r * math.cos(a_)), round(cz + r * math.sin(a_))
            for yy in range(y + 7, y + 16):
                if "leaves" in L.ver(x, yy, z):
                    largo = rng.randint(1, 3)
                    for q in range(1, largo + 1):
                        L.pon(x, yy - q, z, "iron_chain[axis=y]")
                    L.pon(x, yy - largo - 1, z, "lantern[hanging=true]")
                    break


gran_cerezo(0, PZ, PN + 1)
for x, z in ((-3, PZ + 2), (2, PZ + 3), (3, PZ - 3), (-4, PZ - 2), (-2, PZ - 4), (3, PZ + 1)):
    L.si_libre(x, PN + 2 if L.ver(x, PN + 1, z) == "moss_block" else PN + 1, z, rng.choice(["pink_tulip", "allium", "fern"]))
for g in range(0, 360, 15):
    x, z = math.floor(7 * math.cos(math.radians(g))), math.floor(PZ + 7 * math.sin(math.radians(g)))
    if L.ver(x, PN, z) == "water" and rng.random() < 0.45:
        L.si_libre(x, PN + 1, z, "lily_pad")
for g in range(0, 360, 45):
    a_ = math.radians(g + 22.5)
    x, z = math.floor(15.4 * math.cos(a_)), math.floor(PZ + 15.4 * math.sin(a_))
    md.farola(L, x, PN + 1, z)
    for t in (-1, 0, 1):
        ex, ez = math.floor(17.2 * math.cos(a_) - t * math.sin(a_) * 1.2), math.floor(PZ + 17.2 * math.sin(a_) + t * math.cos(a_) * 1.2)
        mira = md.LADOS[(1 if math.cos(a_) > 0 else -1, 0) if abs(math.cos(a_)) > abs(math.sin(a_)) else (0, 1 if math.sin(a_) > 0 else -1)]
        L.pon(ex, PN, ez, "smooth_stone")
        L.pon(ex, PN + 1, ez, f"spruce_stairs[facing={mira},half=bottom,shape=straight]")
# Alrededor del anillo, un seto que abraza los bancos, un cerco de tulipanes y pradera hasta los jardines.
for x in range(-20, 20):
    for z in range(pz0 + 1, pz1):
        q = math.hypot(x + 0.5, z + 0.5 - PZ)
        if q < 18.4 or L.ver(x, PN, z) != "grass_block" or not L.libre(x, PN + 1, z):
            continue
        if q < 19.4:
            L.pon(x, PN + 1, z, pz.mezcla(rng, SETO) + HOJA)
        elif q < 21.2:
            L.pon(x, PN + 1, z, "pink_tulip" if q < 20.3 else "white_tulip")
        elif rng.random() < 0.6:
            L.pon(x, PN + 1, z, rng.choice(["short_grass", "short_grass", "fern", "allium", "oxeye_daisy"]))


def cuadro(x0, z0, w, d, y, tonos_):
    """Jardín recortado: seto bajo, flores por color, esquinas en bola y un arbolito en el centro."""
    for i in range(w):
        for k in range(d):
            x, z, b = x0 + i, z0 + k, min(i, k, w - 1 - i, d - 1 - k)
            medio = abs(i - (w - 1) / 2) < 1 or abs(k - (d - 1) / 2) < 1
            if b == 0 and not medio:
                L.pon(x, y + 1, z, pz.mezcla(rng, SETO) + HOJA)
            elif medio and b < min(w, d) // 2 - 2:
                pinta(x, z, y, "smooth_stone")
            elif b >= 1:
                L.pon(x, y + 1, z, tonos_[(b - 1) % len(tonos_)])
    for i in (0, w - 1):
        for k in (0, d - 1):
            L.pon(x0 + i, y + 1, z0 + k, "stone_brick_wall")
            L.pon(x0 + i, y + 2, z0 + k, "lantern[hanging=false]")
    cx, cz = x0 + w // 2, z0 + d // 2
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            L.pon(cx + i, y, cz + k, "grass_block")
            L.pon(cx + i, y + 1, cz + k, "air" if i or k else "cherry_log[axis=y]")
    for j in (2, 3):
        L.pon(cx, y + j, cz, "cherry_log[axis=y]")
    bola(cx, y + 5, cz, 2.3, lambda: "cherry_leaves" + HOJA)


for x0 in (20, 32, 44):
    cuadro(x0, -276, 11, 12, PN, {20: ["pink_tulip", "white_tulip"], 32: ["allium", "oxeye_daisy"], 44: ["cornflower", "azure_bluet"]}[x0])
    cuadro(-x0 - 12, -276, 11, 12, PN, {20: ["orange_tulip", "white_tulip"], 32: ["red_tulip", "oxeye_daisy"], 44: ["blue_orchid", "azure_bluet"]}[x0])

# Café de cristal al noreste, con su terraza.
kx, kz = 40, -295
for x in range(kx, kx + 14):
    for z in range(kz, kz + 9):
        i, k = x - kx, z - kz
        borde_k = i in (0, 13) or k in (0, 8)
        pinta(x, z, PN, "birch_planks" if not borde_k else "smooth_quartz")
        if i in (0, 13) and k in (0, 8) or k in (0, 8) and i in (4, 9):
            for j in range(1, 5):
                L.pon(x, PN + j, z, "white_concrete")
        elif borde_k and not (k == 8 and 5 <= i <= 8):
            L.pon(x, PN + 1, z, "stripped_oak_wood[axis=y]")
            for j in (2, 3, 4):
                L.pon(x, PN + j, z, "light_blue_stained_glass_pane")
for x in range(kx - 1, kx + 15):
    for z in range(kz - 1, kz + 11):
        orilla_k = x in (kx - 1, kx + 14) or z in (kz - 1, kz + 10)
        L.pon(x, PN + 5, z, "white_concrete" if orilla_k else "smooth_quartz")
        if orilla_k:
            L.pon(x, PN + 6, z, "smooth_quartz_slab[type=bottom]")
        else:
            L.pon(x, PN + 6, z, "moss_block" if (x + z) % 7 else "moss_block")
            if rng.random() < 0.5:
                L.pon(x, PN + 7, z, rng.choice(["azalea", "flowering_azalea", "short_grass", "fern", "oxeye_daisy", "allium"]))
for i in range(2, 12):
    L.pon(kx + i, PN + 1, kz + 3, "stripped_oak_wood[axis=x]" if i % 3 else "barrel[facing=up]")
    if i in (3, 6, 9):
        L.pon(kx + i, PN + 4, kz + 5, "lantern[hanging=true]")
    if i % 3 == 2:
        L.pon(kx + i, PN + 1, kz + 5, "spruce_stairs[facing=south,half=bottom,shape=straight]")
for i, b in ((2, "smoker[facing=south,lit=false]"), (3, "barrel[facing=south]"), (4, "cake[bites=0]"), (5, "barrel[facing=south]"), (8, "water_cauldron[level=3]"), (10, "barrel[facing=south]")):
    L.pon(kx + i, PN + 1, kz + 1, b)
for x in range(20, 57):
    for z in range(-285, -282):
        pinta(x, z, PN, "stripped_oak_wood[axis=x]" if 38 <= x <= 55 else "smooth_stone" if (x + z) % 3 else "polished_andesite")
for x, c_ in ((40, "pink"), (45, "white"), (50, "light_blue"), (54, "pink")):
    ocupado[idx(x, -284)] = False
    mesa_cafe(x, -284, c_ if c_ != "white" else "blue")
for x in range(20, 38):  # un pequeño bosque entre el café y el árbol
    for z in range(-297, -286):
        if rng.random() < 0.5:
            L.pon(x, PN + 1, z, rng.choice(["short_grass", "fern", "allium", "oxeye_daisy", "short_grass"]))
for x, z, t_ in ((23, -293, "abedul"), (30, -290, "florido"), (35, -295, "abedul"), (24, -287, "florido")):
    pz.arbol(L, x, PN + 1, z, t_, 7, 2.8, rng)

# Solar de la ciudad, al noroeste: 16 x 16 reservados para una obra entre todos.
sx0, sz0 = -48, -297
for i in range(-1, 17):
    for k in range(-1, 17):
        x, z = sx0 + i, sz0 + k
        if z < pz0:
            continue
        if k == 16:  # la fila de delante es el paseo: el cerco se queda antes, sin pisarlo
            continue
        if i in (-1, 16) or k in (-1, 15):
            pinta(x, z, PN, "smooth_quartz")
            if k != 15 or not 5 <= i <= 10:
                if (i in (-1, 16) and k % 4 == 0) or (k in (-1, 15) and i % 4 == 0):
                    L.pon(x, PN + 1, z, "stone_brick_wall")
                    L.pon(x, PN + 2, z, "lantern[hanging=false]") if (i + k) % 8 == 0 else None
                else:
                    L.pon(x, PN + 1, z, "stone_brick_wall")
for x in range(-56, -18):
    for z in range(-297, -282):
        if L.ver(x, PN, z) == "grass_block" and L.libre(x, PN + 1, z) and not (sx0 <= x < sx0 + 16 and sz0 <= z < sz0 + 16) and rng.random() < 0.5:
            L.pon(x, PN + 1, z, rng.choice(["short_grass", "fern", "cornflower", "oxeye_daisy", "short_grass"]))
for x, z, t_ in ((-53, -292, "florido"), (-27, -293, "cerezo"), (-22, -287, "abedul"), (-53, -285, "roble")):
    pz.arbol(L, x, PN + 1, z, t_, 7, 2.7, rng)
