# Fragmento de ciudad.py: la avenida del sur, el parque de las Artes (lago, isla, palacio y paseos cubiertos) y los cuatro jardines del barrio.
#
# Todo es simétrico respecto al eje de la avenida: u es la distancia al eje, y cada pieza se pone a los dos lados.
azar_desde(1020001)
pz.HOJAS.update(naranjo=[("oak_leaves", 9), ("azalea_leaves", 4), ("orange_poplar_leaves", 1)], olivo=[("acacia_leaves", 5), ("azalea_leaves", 1)])
pz.MADERA.update(naranjo="oak", olivo="acacia")
CREMA, AZUL, CELESTE = "smooth_sandstone", "blue_concrete", "light_blue_concrete"


def reflejar(b):
    """El mismo bloque visto en un espejo que cambia el este por el oeste."""
    return b.replace("facing=east", "facing=@").replace("facing=west", "facing=east").replace("facing=@", "facing=west")


def par(u, y, z, b):
    L.pon(u, y, z, b)
    L.pon(-1 - u, y, z, reflejar(b))


def pavimentar(x, z, m):
    if s(x, z) != P or not L.libre(x, P + 1, z):
        limpiar(x, z, 6)
    L.pon(x, P, z, LOSA.get(m, m))
    SUELO[idx(x, z)], ocupado[idx(x, z)], camina[idx(x, z)] = P, True, True


def alberca(x, z, hondo, fondo_):
    """Agua a ras de suelo: de cualquier punto se sale nadando hasta el borde."""
    for y in range(P - hondo + 1, P + 1):
        L.pon(x, y, z, "water")
    L.pon(x, P - hondo, z, fondo_)
    a, b = idx(x, z)
    SUELO[a, b], mojado[a, b], ocupado[a, b], vale[a, b] = P, True, True, False


def fondo_mosaico(x, z):
    return "sea_lantern" if x % 6 == 0 and z % 6 == 0 else CELESTE if (x + z) % 4 == 0 or (x - z) % 4 == 0 else "smooth_quartz"


ROSETON = ["YAAAQQB", "AAAQQCB", "AAQQCCB", "AQQACB.", "QQCCB..", "QCCB...", "BBB...."]  # un cuarto; los otros tres, en espejo


def roseton(cx, cz):
    """Mosaico redondo de catorce bloques con una estrella; cx y cz caen entre dos bloques."""
    for x in range(-7, 7):
        for z in range(-7, 7):
            m = ROSETON[min(max(z, -1 - z), 6)][min(max(x, -1 - x), 6)]
            if m != ".":
                pavimentar(cx + x, cz + z, {"Y": "yellow_terracotta", "A": AZUL, "Q": "cuarzo", "C": CELESTE, "B": "borde"}[m])


def palmera(x, z, h=8):
    """Tronco recto y ocho hojas que caen hacia fuera."""
    y = s(x, z)
    L.pon(x, y, z, "grass_block")
    for j in range(1, h + 1):
        L.pon(x, y + j, z, "jungle_log[axis=y]")
    for j in (1, 2):
        L.si_libre(x, y + h + j, z, "jungle_leaves" + HOJA)
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            if i or k:
                for t, j in ((1, 1), (2, 1), (3, 0), (4, -1)) if not (i and k) else ((1, 1), (2, 0), (3, -1)):
                    L.si_libre(x + i * t, y + h + j, z + k * t, "jungle_leaves" + HOJA)
                    if t == 3 and not (i and k):
                        L.si_libre(x + i * t, y + h + 1, z + k * t, "jungle_leaves" + HOJA)
    ocupado[idx(x, z)] = True


def cipres(x, z, h=9):
    y = s(x, z)
    L.pon(x, y, z, "grass_block")
    with L.arbol(x, y + 1, z):
        for j in range(1, h - 1):
            L.pon(x, y + j, z, "spruce_log[axis=y]")
        for j in range(2, h + 1):
            r = 1.5 * math.sin(math.pi * min(1, 0.2 + 0.8 * (j - 1) / (h - 0.4))) ** 0.7
            for i in (-1, 0, 1):
                for k in (-1, 0, 1):
                    if math.hypot(i, k) <= r:
                        L.si_libre(x + i, y + j, z + k, "spruce_leaves" + HOJA)
    ocupado[idx(x, z)] = True


def arbolito(x, z, tipo, alto=3, r=2.2):
    """Árbol bajo de copa redonda."""
    y = s(x, z)
    L.pon(x, y, z, "grass_block")
    with L.arbol(x, y + 1, z):
        for j in range(1, alto + 2):
            L.pon(x, y + j, z, f"{pz.MADERA[tipo]}_log[axis=y]")
        for i in range(-3, 4):
            for j in range(-2, 3):
                for k in range(-3, 4):
                    if i * i + k * k + (j * 1.2) ** 2 <= r * r + rng.uniform(-0.6, 0.5):
                        L.si_libre(x + i, y + alto + 2 + j, z + k, hojas_de(tipo))
    ocupado[idx(x, z)] = True


def fuente(cx, cz, r=4, baja=False):
    """Fuente de dos tazas de mármol: la de abajo guarda el agua un bloque por encima del suelo; la de arriba, un farol. baja: solo la de abajo, con el farol en medio."""
    for x in range(-r - 1, r + 1):
        for z in range(-r - 1, r + 1):
            d = math.hypot(x + 0.5, z + 0.5)
            if d < r:
                a, b = idx(cx + x, cz + z)
                L.pon(cx + x, P, cz + z, "sea_lantern" if 1 < d < 2 else "smooth_quartz")
                L.pon(cx + x, P + 1, cz + z, "smooth_quartz" if d > r - 1 else "quartz_pillar[axis=y]" if d < 1 else "water")
                ocupado[a, b], camina[a, b], vale[a, b] = True, False, False
            if baja:
                if d < 1:
                    L.pon(cx + x, P + 2, cz + z, "ochre_froglight[axis=y]")
                    L.pon(cx + x, P + 3, cz + z, "smooth_quartz_slab[type=bottom]")
            elif d < 1:
                L.pon(cx + x, P + 2, cz + z, "quartz_pillar[axis=y]")
                L.pon(cx + x, P + 3, cz + z, "smooth_quartz")
                L.pon(cx + x, P + 4, cz + z, "ochre_froglight[axis=y]")
                L.pon(cx + x, P + 5, cz + z, "smooth_quartz_slab[type=bottom]")
            elif d < 2:  # el vuelo de la taza de arriba
                hacia = "west" if x == 1 else "east" if x == -2 else "north" if z == 1 else "south"
                L.pon(cx + x, P + 3, cz + z, f"smooth_quartz_stairs[facing={hacia},half=top,shape=straight]")


def macizo_flores(x, z, tonos_):
    """Una mata: el color va por manchas y no planta por planta."""
    y = s(x, z)
    if L.ver(x, y, z) != "grass_block":
        L.pon(x, y, z, "grass_block")
    L.pon(x, y + 1, z, tonos_[int(ruido(np.array([x]), np.array([z]), 7, 91, 1)[0] * 97) % len(tonos_)])
    ocupado[idx(x, z)] = True


def fachada(celda, us, ys, lleno, m, fino, rumbo):
    """Muro con los arcos redondeados de medio en medio bloque. lleno(p, h): si en ese punto hay muro; m(u, y): bloque de lo que va entero."""
    for u in us:
        for y in ys:
            cu = [lleno(u + i, y + j) for j in (0.25, 0.75) for i in (0.25, 0.75)]
            x, z = celda(u)
            L.pon(x, y, z, m(u, y) if all(cu) else pieza(cu, fino, rumbo))


def azulejo(u, y, color="blue", mira=0):
    """Azulejo: cuatro piezas giradas hacen un dibujo completo."""
    return f"{color}_glazed_terracotta[facing={('north', 'east', 'west', 'south')[(u % 2 + 2 * (y % 2) + mira) % 4]}]"


AL_X = lambda i, k: "east" if i > 0 else "west"
AL_Z = lambda i, k: "south" if i > 0 else "north"
en_arco = lambda p, h, c, semi, arranque: abs(p - c) < semi and (h < arranque or math.hypot(p - c, h - arranque) < semi)

# --- Avenida: un canal en el centro, dos paseos y jardín a los lados -----------------------------------------------------------------------
for c0 in (224, 264, 424, 464):
    for v in range(-2, 34):
        z = c0 + v
        for d in range(0, 18):
            for x in (d, -1 - d):
                if camina[idx(x, z)]:
                    continue
                paso_c = 13 <= v <= 18
                if v in (*range(1, 12), *range(20, 31)) and d < 4:
                    alberca(x, z, 2, fondo_mosaico(d, z))
                elif d <= 4 and 0 <= v <= 31 and not (paso_c and d < 4) and not 13 < v < 18:
                    pavimentar(x, z, "cuarzo")
                elif d <= 10 and not (paso_c and d < 5):
                    m = "borde" if d == 10 else (LUZ_SUELO if v % 8 == 4 else "ladrillo") if d == 9 else "claro" if (d // 2 + z // 2) % 2 else "medio"
                    pavimentar(x, z, m if 0 <= v <= 31 or d < 9 else "claro")
                elif paso_c and d < 5:
                    q = abs(d % 4 - 1.5) + abs(v - 15.5)
                    pavimentar(x, z, "borde" if v in (13, 18) else AZUL if q <= 1 else CELESTE if q <= 2 else "cuarzo")
                elif 14 <= v <= 17:
                    pavimentar(x, z, "borde" if v in (14, 17) else "claro")
                    despejo[idx(x, z)] = True
    for sg in (-1, 1):
        col = lambda d: d if sg > 0 else -1 - d
        for v in range(-1, 33):
            z = c0 + v
            for d in range(11, 17):
                x = col(d)
                if camina[idx(x, z)]:
                    continue
                if d == 16 or v in (-1, 32, 13, 18):
                    L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
                    ocupado[idx(x, z)] = True
                elif d == 11 and v in (5, 6, 7, 24, 25, 26):
                    L.pon(x, P, z, "smooth_stone")
                    L.pon(x, P + 1, z, f"spruce_stairs[facing={'east' if sg > 0 else 'west'},half=bottom,shape=straight]")
                    ocupado[idx(x, z)] = True
                else:
                    macizo_flores(x, z, ["allium", "oxeye_daisy", "cornflower", "white_tulip"] if (v // 8) % 2 else ["pink_tulip", "white_tulip", "allium"])
        for v in (3, 9, 22, 28):
            cipres(col(13), c0 + v, 9 if v in (3, 28) else 8)
        for v in (6, 25):
            palmera(col(13), c0 + v, 8)
        for v in (0, 12, 19, 31):
            md.farola(L, col(4), P + 1, c0 + v)

# --- Parque de las Artes: trazado ---------------------------------------------------------------------------------------------------------
ax0, az0, ax1, az1 = ARTES
U, V = np.abs(XC), ZC - 345  # V: distancia al centro del lago; el palacio va centrado en z = 400
en_artes = (X >= ax0 - 2) & (X <= ax1 + 2) & (Z >= az0 - 2) & (Z <= az1 + 2) & ~camina
sup = lambda a, b: (U / a) ** 2.6 + (np.abs(V) / b) ** 2.6 < 1
isla = np.hypot(XC, V) < 17
pasarela = (U < 4) & (np.abs(V) < 34) | (np.abs(V) < 3) & (U < 60)
lago_a = sup(56, 30) & ~isla & ~pasarela
brocal = sup(57.4, 31.4) & ~lago_a & ~isla & ~pasarela
PU = 81.5  # eje de los paseos cubiertos
pav = sup(64, 38) | (U < 10) & (Z >= 302) & (Z <= 314) | (U < 88) & (Z >= 305) & (Z <= 310)
pav |= (np.abs(V) < 3) & (U > 60) & (U < 98)
pav |= (np.abs(U - PU) < 3.5) & (Z >= 302) & (Z <= 417)
pav |= (U < 44) & (Z >= 376) & (Z <= 385) | (U < 78) & (Z >= 379) & (Z <= 384)  # terraza del palacio
pav |= (U < 44) & (Z >= 386) & (Z <= 415) | (U < 11) & (Z >= 416) & (Z <= 417)
pav |= (U > 56) & (U < 60) & (Z >= 379) & (Z <= 417) | (np.abs(ZC - 400) < 2) & (U > 40) & (U < 80)
pav &= en_artes
seco_a = pav & ~lago_a
canto_a = seco_a & ~brocal & ~(np.roll(pav, 1, 0) & np.roll(pav, -1, 0) & np.roll(pav, 1, 1) & np.roll(pav, -1, 1) | camina)
junto_calle = np.roll(camina, 1, 0) | np.roll(camina, -1, 0) | np.roll(camina, 1, 1) | np.roll(camina, -1, 1)
canto_a &= ~(junto_calle & ((np.abs(XC) < 9) | (np.abs(U - PU) < 2.5) | (np.abs(V) < 2) | (U > 57) & (U < 59)))
for a, b in zip(*np.nonzero(lago_a)):
    x, z = int(a) - R, int(b) - RZ
    alberca(x, z, 4 if U[a, b] < 52 and abs(V[a, b]) < 26 else 2, "sea_lantern" if x % 8 == 4 and z % 8 == 4 else "sand" if rng.random() < 0.7 else "gravel")
for a, b in zip(*np.nonzero(seco_a)):
    x, z = int(a) - R, int(b) - RZ
    u, v = int(U[a, b]), int(abs(V[a, b]))
    if brocal[a, b]:
        m = "cuarzo"
    elif canto_a[a, b]:
        m = LUZ_SUELO if (u % 9 == 4 and v % 9 == 4) else "borde"
    elif pasarela[a, b] and not isla[a, b] and sup(57.4, 31.4)[a, b]:
        ancho_, eje_ = (3, u) if abs(XC[a, b]) < 4 else (2, v)
        largo_ = v if abs(XC[a, b]) < 4 else u
        m = "cuarzo" if eje_ == ancho_ else "claro" if largo_ % 4 else "medio"
    else:
        m = "medio" if u % 4 == 0 or z % 4 == 0 else "claro"
    pavimentar(x, z, m)
roseton(0, 307)
roseton(0, 380)

# --- La isla: un anillo para pasear, un cerco de flores y, en medio, el sitio del monumento --------------------------------------------------
for x in range(-17, 17):
    for z in range(328, 362):
        i, k = x + 0.5, z + 0.5 - 345
        d, ang = math.hypot(i, k), math.atan2(k, i)
        if d >= 17:
            continue
        radio = abs((ang / (math.pi / 4) + 0.5) % 1 - 0.5) * (math.pi / 4) * d
        if d > 16:
            m = "cuarzo"
        elif d > 15 or 9.2 < d <= 10:
            m = "borde"
        elif 12 < d <= 13:
            m = CELESTE if radio > 1 else AZUL
        elif d > 10:
            m = "cuarzo" if radio < 1 else "claro" if (x // 2 + z // 2) % 2 else "medio"
        elif d > 7.4:
            m = "claro" if abs(i) < 3 and k < 0 else None  # delante, el paso hasta la placa
        elif d > 6.4:
            m = "cuarzo"
        else:
            m = "deepslate_tiles"
        if m:
            pavimentar(x, z, m)
        else:
            macizo_flores(x, z, ["white_tulip", "cornflower", "allium", "oxeye_daisy"])
# El monumento: el diseño de la Calvomática que no salió elegido (herramientas/descartada.py). Mira al norte, a la avenida; aquí va lo que choca y la luz.
choca = lambda x, y, z, material: L.pon(x, y, z, f"calvoscraft:obra[material={material}]")
for y in range(17):
    centro_y = y + 0.5
    if y == 0:
        ancho_, fondo_ = 5.7, 5.7
    elif y < 11:
        ancho_, fondo_ = (4.3, 4.1) if y < 10 else (4.6, 4.6)
    else:
        q = max(0, 1 - ((centro_y - 11.25) / 5.25) ** 2) ** 0.5
        ancho_, fondo_ = 4.25 * q, 4.2 * q
    for x in range(-6, 6):
        for z in range(339, 351):
            i, k = x + 0.5, z + 0.5 - 345
            e = 2 if y in (0, 10) or y > 10 else 2.7
            if ancho_ < 0.6 or abs(i / ancho_) ** e + abs(k / fondo_) ** e > 1:
                continue
            if y > 10 and abs(i / max(0.1, ancho_ - 1)) ** 2 + abs(k / max(0.1, fondo_ - 1)) ** 2 < 1:
                if y == 11:
                    choca(x, P + 1 + y, z, ("rojo", "oro", "azul", "marmol", "verde")[(x * 3 + z * 5) % 5])
                elif y < 15:
                    L.pon(x, P + 1 + y, z, "light[level=15]")
                continue
            m = "marmol" if y == 0 else "oro" if y == 10 else "cristal" if y > 10 else "tablas" if y < 4 and k < 1 else "azul" if y in (6, 7) and k < -3 else "crema"
            choca(x, P + 1 + y, z, m)
for x in (-1, 0):
    choca(x, P + 2, 340, "rojo")  # la lengua
meta["descartada"] = {"x": 0, "y": P + 1, "z": 345, "giro": 180}
for u in (5, 6, 7):
    for z, mira in ((331, "north"), (358, "south")):
        par(u, P + 1, z, f"spruce_stairs[facing={mira},half=bottom,shape=straight]")
for u, z in ((11, 334), (11, 355), (4, 329), (4, 360), (15, 341), (15, 348)):
    par(u, P + 1, z, "air")
    for x in (u, -1 - u):
        md.farola(L, x, P + 1, z)
# Farolas a lo largo de las pasarelas y del paseo del lago, y una fuente en cada cuarto.
for x in (3, -4):
    for z in (315, 322, 368, 374):
        md.farola(L, x, P + 1, z)
for u in (24, 32, 40, 48, 56):
    for z in (342, 347):
        for x in (u, -1 - u):
            if u % 16 == 8:
                md.farola(L, x, P + 1, z)
for sx in (-1, 1):
    for cz in (329, 361):
        fuente(sx * 33, cz)
for _ in range(90):
    a, b = rng.randrange(R - 56, R + 56), rng.randrange(idx(0, 315)[1], idx(0, 375)[1])
    if lago_a[a, b] and (U[a, b] / 56) ** 2.6 + (abs(V[a, b]) / 30) ** 2.6 > 0.72:
        L.si_libre(a - R, P + 1, b - RZ, "lily_pad")
pz.barca(L, 46, P + 1, 336, 0, "light_blue")
pz.barca(L, -44, P + 1, 356, 0, "white")

# --- Palacio de las Artes: dos alas con soportales, un cuerpo central abierto de lado a lado y la cúpula de cristal ---------------------------
azar_desde(1020101)
ZP = 400  # eje del palacio, de este a oeste
PIEDRA_F = P + 1
ARCOS_ALA = (19, 25, 31, 37)  # centro de cada arco; el eje de la avenida es 0


def ala(z, hacia):
    """Fachada de las dos alas, en la fila z; `hacia` = 1 si mira al sur y -1 si mira al norte."""
    hueco = lambda p, h: any(en_arco(p, h, c, 2, P + 5) for c in ARCOS_ALA) and h < P + 8

    def m(u, y):
        if y == P + 1:
            return "polished_deepslate"
        if y >= P + 9:
            return {P + 9: "smooth_quartz", P + 10: AZUL, P + 11: "smooth_quartz"}[y]
        if y == P + 5:
            return "chiseled_quartz_block"
        if y < P + 5:
            return "quartz_pillar[axis=y]"
        return "smooth_quartz" if any(math.hypot(u + 0.5 - c, y + 0.5 - P - 5) < 3 for c in ARCOS_ALA) else CREMA

    for lado in (1, -1):
        fachada(lambda u: (u if lado > 0 else -1 - u, z), range(15, 41), range(P + 1, P + 12), lambda p, h: not hueco(p, h), m, "smooth_quartz", AL_X if lado > 0 else lambda i, k: "west" if i > 0 else "east")
    for u in range(15, 41):
        par(u, P + 11, z + hacia, "smooth_quartz_slab[type=top]")
        par(u, P + 12, z, "chiseled_quartz_block" if (u - 16) % 6 == 0 else "smooth_quartz" if (u - 16) % 3 == 0 else "diorite_wall")
        if (u - 16) % 6 == 0:
            par(u, P + 13, z, "lantern[hanging=false]")


def despejar(u0, u1, y0, y1, z0, z1):
    for u in range(u0, u1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y1 + 1):
                par(u, y, z, "air")


for z in range(388, 412):  # suelo, techo y cubierta de las alas
    for u in range(15, 41):
        a, b = idx(u, z)
        dentro_g = 393 <= z <= 406
        for x in (u, -1 - u):
            pavimentar(x, z, ("polished_diorite" if (u // 2 + z // 2) % 2 else "polished_andesite") if dentro_g else "cuarzo" if z in (392, 407) else "claro" if (u // 2 + z // 2) % 2 else "medio")
        par(u, P + 9, z, "smooth_quartz" if not dentro_g else "stripped_oak_log[axis=z]" if u % 4 == 0 else "stripped_oak_wood[axis=z]")
        par(u, P + 10, z, "smooth_quartz")
        par(u, P + 11, z, "smooth_stone" if (u + z) % 2 else "polished_andesite")
ala(388, -1)
ala(411, 1)
# Muros de la galería, detrás de los soportales: arcos con cristal y, en el segundo, el paso.
for z in (392, 407):
    for lado in (1, -1):
        hueco_g = lambda p, h: any(en_arco(p, h, c, 2 if c == 25 else 1.5, P + 5) and (c == 25 or h > P + 2) for c in ARCOS_ALA)
        fachada(lambda u: (u if lado > 0 else -1 - u, z), range(15, 41), range(P + 1, P + 9), lambda p, h: not hueco_g(p, h),
                lambda u, y: "polished_deepslate" if y == P + 1 else "smooth_quartz" if any(math.hypot(u + 0.5 - c, max(0, y + 0.5 - P - 5)) < 3 for c in ARCOS_ALA) else CREMA, "smooth_quartz", AL_X if lado > 0 else lambda i, k: "west" if i > 0 else "east")
    for c in ARCOS_ALA:
        for u in range(c - 2, c + 2):
            for y in range(P + 2, P + 8):
                if c != 25 and L.libre(u, y, z):
                    par(u, y, z, "light_blue_stained_glass_pane")
# Testeros: el de fuera, con un arco por el que la galería sale al jardín.
for lado in (1, -1):
    x = 40 if lado > 0 else -41
    hueco_t = lambda p, h: en_arco(p, h, ZP, 2, P + 5) or any(en_arco(p, h, c, 1, P + 6) and h > P + 2 for c in (395, 405)) or any(en_arco(p, h, c, 1, P + 5) for c in (390.5, 409.5))
    fachada(lambda u: (x, u), range(389, 411), range(P + 1, P + 9), lambda p, h: not hueco_t(p, h),
            lambda u, y: "polished_deepslate" if y == P + 1 else "smooth_quartz" if math.hypot(u + 0.5 - ZP, max(0, y + 0.5 - P - 5)) < 3 else CREMA, "smooth_quartz", AL_Z)
    for z in range(388, 412):
        L.pon(x, P + 9, z, "smooth_quartz")
        L.pon(x, P + 10, z, AZUL)
        L.pon(x, P + 11, z, "smooth_quartz")
        L.pon(x, P + 12, z, "chiseled_quartz_block" if z in (388, 411) else "smooth_quartz" if (z - 388) % 4 == 0 else "diorite_wall")
        L.pon(x + lado, P + 11, z, "smooth_quartz_slab[type=top]")
    for c in (395, 405):
        for z in (c - 1, c):
            for y in range(P + 3, P + 8):
                if L.libre(x, y, z):
                    L.pon(x, y, z, "light_blue_stained_glass_pane")

# Cuerpo central. Por dentro, una sala redonda bajo la cúpula; por fuera, un arco grande entre columnas.
RS_ = 12  # radio de la sala
for u in range(0, 15):
    for z in range(386, 414):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        for y in range(P + 1, P + 19):
            if d < RS_:
                m = "air"
            elif d < RS_ + 1.1:
                ang = math.degrees(math.atan2(abs(z + 0.5 - ZP), u + 0.5))
                m = "smooth_quartz" if y in (P + 1, P + 9, P + 15) else AZUL if y == P + 10 else "quartz_pillar[axis=y]" if min(abs(ang - g) for g in (22, 40, 50, 66)) < 2.6 else CREMA
            else:
                m = CREMA
            par(u, y, z, m)
        for x in (u, -1 - u):
            pavimentar(x, z, "borde" if 10.8 < d < 12 else "claro" if (u // 2 + z // 2) % 2 else "medio") if d < 12 else L.pon(x, P, z, "smooth_quartz")
for z in range(386, 414):  # los pasos: de norte a sur, el arco grande; de este a oeste, el de las galerías
    if abs(z + 0.5 - ZP) > 10:
        for u in range(0, 6):
            for lado in (1, -1):
                x = u if lado > 0 else -1 - u
                cu = [not en_arco(u + i, y_ + j, 0, 5, P + 9) for y_ in (0,) for j in (0.25, 0.75) for i in (0.25, 0.75)]
                for y in range(P + 1, P + 16):
                    cu = [not en_arco(u + i, y + j, 0, 5, P + 9) for j in (0.25, 0.75) for i in (0.25, 0.75)]
                    b = "smooth_quartz" if all(cu) else pieza(cu, "smooth_quartz", AL_X if lado > 0 else lambda i, k: "west" if i > 0 else "east")
                    if math.hypot(u + 0.5, z + 0.5 - ZP) >= RS_ or b == "air":
                        L.pon(x, y, z, b)
                pavimentar(x, z, "cuarzo" if u < 1 else "borde" if u == 4 else "claro" if z % 4 else "medio") if u < 5 else None
for u in range(10, 15):
    for z in range(396, 404):
        for lado in (1, -1):
            x = u if lado > 0 else -1 - u
            for y in range(P + 1, P + 9):
                cu = [not en_arco(z + i, y + j, ZP, 3, P + 5) for j in (0.25, 0.75) for i in (0.25, 0.75)]
                b = "smooth_quartz" if all(cu) else pieza(cu, "smooth_quartz", AL_Z)
                if math.hypot(u + 0.5, z + 0.5 - ZP) >= RS_ or b == "air":
                    L.pon(x, y, z, b)
            if 397 <= z <= 402:
                pavimentar(x, z, "cuarzo" if z in (399, 400) else "claro")
roseton(0, ZP)
for z, hacia in ((386, -1), (413, 1)):  # fachadas del cuerpo central
    for u in range(5, 15):
        for y in range(P + 1, P + 19):
            if y == P + 1:
                m = "polished_deepslate"
            elif u in (6, 13) and y < P + 14:
                m = "quartz_pillar[axis=y]"
            elif u in (6, 13) and y == P + 14:
                m = "chiseled_quartz_block"
            elif 8 <= u <= 11 and P + 3 <= y <= P + 10:  # panel de azulejo
                m = azulejo(u, y)
            elif u in (7, 12) and P + 2 <= y <= P + 11 or 8 <= u <= 11 and y in (P + 2, P + 11):
                m = "smooth_quartz"
            elif y == P + 15 or y >= P + 17:
                m = "smooth_quartz"
            elif y == P + 16:
                m = AZUL
            else:
                m = "smooth_quartz" if math.hypot(u + 0.5, max(0, y + 0.5 - P - 9)) < 6.2 else CREMA
            par(u, y, z, m)
        for q in (6, 13):  # las columnas sobresalen de la fachada
            if u == q:
                for y in range(P + 1, P + 15):
                    par(u, y, z + hacia, "smooth_quartz" if y in (P + 1,) else "chiseled_quartz_block" if y == P + 14 else "quartz_pillar[axis=y]")
    for u in range(0, 16):
        for y, m in ((P + 15, "smooth_quartz"), (P + 16, AZUL), (P + 17, "smooth_quartz"), (P + 18, "smooth_quartz")):
            if u < 15:
                par(u, y, z, m)
        if u in (6, 13):
            par(u, P + 15, z + hacia, "smooth_quartz_slab[type=bottom]")
        par(u, P + 18, z + hacia, "smooth_quartz_slab[type=top]")
for z in range(385, 415):
    par(15, P + 18, z, "smooth_quartz_slab[type=top]")
    for y, m in ((P + 15, "smooth_quartz"), (P + 16, AZUL), (P + 17, "smooth_quartz")):
        if 386 <= z <= 413:
            par(14, y, z, m)
# Tambor con ventanas y cúpula de cristal con nervios blancos.
for u in range(0, 16):
    for z in range(385, 415):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        ang = math.degrees(math.atan2(abs(z + 0.5 - ZP), u + 0.5))
        nervio = min(abs(math.sin(math.radians(ang - g))) * d for g in (0, 30, 60, 90)) < 0.75
        if 386 <= z <= 413 and u < 15 and d >= RS_ + 1.1:
            par(u, P + 19, z, "smooth_quartz" if d < 14.2 or u == 14 or z in (386, 413) else "smooth_stone")
            if u == 14 or z in (386, 413):
                par(u, P + 20, z, "chiseled_quartz_block" if (u == 14 and z in (386, 413)) else "diorite_wall")
            if u == 14 and z in (386, 413):
                par(u, P + 21, z, "lantern[hanging=false]")
        if RS_ <= d < RS_ + 1.1:
            for y in range(P + 19, P + 24):
                par(u, y, z, "smooth_quartz" if y in (P + 19, P + 23) or nervio else "light_blue_stained_glass")
        if RS_ - 0.6 <= d < RS_ + 2:
            par(u, P + 24, z, "smooth_quartz" if d < RS_ + 1.1 else "smooth_quartz_slab[type=bottom]")
en_cupula = lambda i, j, k: (i * i + k * k) / 12.6 ** 2 + j * j / 11.5 ** 2 < 1
for u in range(0, 14):
    for z in range(386, 414):
        i, k = u + 0.5, z + 0.5 - ZP
        d, ang = math.hypot(i, k), math.degrees(math.atan2(abs(k), i))
        for y in range(P + 25, P + 38):
            j = y - (P + 25) + 0.5
            if en_cupula(i, j, k) and not all(en_cupula(i + a, j + c, k + b) for a, c, b in ((1, 0, 0), (0, 1, 0), (0, 0, 1), (0, 0, -1), (-1, 0, 0))):
                nervio = min(abs(math.sin(math.radians(ang - g))) * d for g in (0, 30, 60, 90)) < 0.6
                par(u, y, z, "smooth_quartz" if nervio or d < 2.4 or y == P + 25 else "light_blue_stained_glass")
for u in (0, 1, 2):
    for z in range(ZP - 3, ZP + 3):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        if d < 2.4:
            for y in range(P + 37, P + 43):
                par(u, y, z, "smooth_quartz" if y == P + 37 else "smooth_quartz" if y == P + 41 else ("quartz_pillar[axis=y]" if d > 2 else "ochre_froglight[axis=y]" if d < 1 and y == P + 38 else "air") if y < P + 41 else "gold_block")
        if d < 1:
            par(u, P + 43, z, "gold_block")

# Por dentro: la lámpara de la sala redonda, los cuadros y las vitrinas de las galerías.
for y in range(P + 17, P + 37):
    L.pon(0, y, ZP, "iron_chain[axis=y]")
for u in range(0, 5):
    for z in range(ZP - 5, ZP + 5):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        if 3 <= d < 4.2:
            par(u, P + 16, z, "ochre_froglight[axis=y]")
            par(u, P + 17, z, "smooth_quartz_slab[type=bottom]")
        elif d < 3 and (u == 0 or z in (ZP - 1, ZP)):
            par(u, P + 16, z, "smooth_quartz")
CUADROS = [  # lienzos de cinco por tres; cada letra, un color
    ("NNNYN", "NNYYY", "BBBYB"), ("CCWCC", "CWWWG", "GGGGG"), ("RRROO", "ROOYY", "OOYYW"), ("WKWKW", "RWBWY", "WKWKW"), ("PPWPP", "MPPPM", "GGMGG"), ("BCBCB", "CWCWC", "BCBCB")]
TINTA = {"N": "blue", "Y": "yellow", "B": "black", "C": "light_blue", "W": "white", "G": "green", "R": "red", "O": "orange", "K": "black", "P": "pink", "M": "magenta"}
PIEZAS_EXPO = ["decorated_pot[facing=south]", "amethyst_cluster[facing=up]", "bell[attachment=floor,facing=south]", "potted_blue_orchid", "brewing_stand", "potted_flowering_azalea_bush", "conduit", "potted_allium"]
for lado in (1, -1):
    X_ = lambda u: u if lado > 0 else -1 - u
    for n_v, (u, z) in enumerate(((20, 396), (20, 403), (30, 396), (30, 403), (35, 396), (35, 403))):  # vitrinas
        L.pon(X_(u), P + 1, z, "smooth_quartz")
        L.pon(X_(u), P + 2, z, PIEZAS_EXPO[(n_v + (lado < 0) * 3) % len(PIEZAS_EXPO)])
        L.pon(X_(u), P + 3, z, "glass")
    for u in (20, 25, 30, 35):
        for z in (396, 403):
            L.pon(X_(u), P + 8, z, "lantern[hanging=true]")
    for n_q, z0_ in enumerate((394, 402)):  # en el muro de la sala, un cuadro a cada lado del paso
        dib = CUADROS[(n_q + (lado < 0) * 2) % len(CUADROS)]
        for j in range(-1, 4):
            for k in range(-1, 6):
                z = z0_ - 1 + k
                if 393 <= z <= 406 and not 397 <= z <= 402:
                    L.pon(X_(15), P + 3 + j, z, "dark_oak_planks" if j in (-1, 3) or z in (393, 396, 403, 406) else TINTA[dib[2 - j][(z - 394) % 5]] + "_concrete")
    for u in (22, 23, 24, 31, 32, 33):  # bancos en el centro de la galería
        for z in (399, 400):
            L.pon(X_(u), P + 1, z, "spruce_slab[type=bottom]")
    for u in range(17, 39, 6):  # faroles de los soportales
        for z in (390, 409):
            L.pon(X_(u + 2), P + 8, z, "lantern[hanging=true]")

# --- Paseos cubiertos: costillas blancas como las de un barco, jardín a los dos lados y flores por el techo ------------------------------------
azar_desde(1020201)
costilla = lambda p, h, a, b: (abs(p - PU) / a) ** 2.4 + (max(0, h - P - 1) / b) ** 2.4 < 1
COSTILLAS = [z for z in range(312, 409, 4) if z not in (344, 400)]  # sin costilla donde cruzan los paseos
for z in range(312, 409):
    pared_ = z in COSTILLAS
    for u in range(74, 89):
        for y in range(P + 1, P + 12):
            if pared_:
                cu = [costilla(u + i, y + j, 7.5, 10) and not costilla(u + i, y + j, 6.5, 8.9) for j in (0.25, 0.75) for i in (0.25, 0.75)]
                b = "smooth_quartz" if all(cu) else pieza(cu, "smooth_quartz", AL_X)
                if b != "air":
                    par(u, y, z, b)
    for u in (76, 81, 86):  # largueros
        y = max(y for y in range(P + 1, P + 12) if costilla(u + 0.5, y + 0.5, 7.5, 10))
        if not pared_:
            par(u, y, z, "quartz_pillar[axis=z]" if u != 81 else "smooth_quartz")
        if z % 4 != 0:
            for i in (-1, 0, 1):
                if rng.random() < 0.55:
                    x_ = u + i
                    L.si_libre(x_, y + (1 if u == 81 else 0), z, pz.mezcla(rng, [("flowering_azalea_leaves", 3), ("azalea_leaves", 2), ("cherry_leaves", 1)]) + HOJA)
                    L.si_libre(-1 - x_, y + (1 if u == 81 else 0), z, pz.mezcla(rng, [("flowering_azalea_leaves", 3), ("azalea_leaves", 2), ("cherry_leaves", 1)]) + HOJA)
    if z % 8 == 2:
        par(81, P + 9, z, "lantern[hanging=true]") if not pared_ else None
    for u in (*range(74, 78), *range(85, 89)):
        for x in (u, -1 - u):
            if camina[idx(x, z)] or not L.libre(x, P + 1, z):
                continue
            if u in (77, 85) and z % 16 in (5, 6, 7):
                L.pon(x, P, z, "smooth_stone")
                L.pon(x, P + 1, z, f"spruce_stairs[facing={'west' if (u == 77) == (x > 0) else 'east'},half=bottom,shape=straight]")
                ocupado[idx(x, z)] = True
            elif u in (77, 85):
                macizo_flores(x, z, ["white_tulip", "pink_tulip", "oxeye_daisy"])
            else:
                L.pon(x, P + 1, z, rng.choice(["fern", "azalea", "flowering_azalea", "fern", "bush"]))
                ocupado[idx(x, z)] = True

# --- Jardines del parque ------------------------------------------------------------------------------------------------------------------
azar_desde(1020301)
for z0_, tonos_ in ((386, ["red_tulip", "white_tulip"]), (403, ["allium", "oxeye_daisy"])):  # junto al palacio, cuatro cuadros a cada lado y una fuente
    for u0, otros in ((45, tonos_), (61, ["orange_tulip", "white_tulip"] if z0_ == 386 else ["cornflower", "azure_bluet"])):
        for x0 in (u0, -u0 - 11):
            cuadro(x0, z0_, 11, 11, P, otros)
for sx in (-1, 1):
    fuente(sx * 58, 400)
for u in range(53, 63):  # la plazoleta de la fuente
    for z in range(395, 405):
        d = math.hypot(u + 0.5 - 58, z + 0.5 - 400)
        if 4 <= d < 6.6:
            for x in (u, -1 - u):
                for j in range(1, 4):
                    L.pon(x, P + j, z, "air")
                pavimentar(x, z, "borde" if d > 5.7 else "claro")


def jardinera(x, z, que):
    """Alcorque de tres por tres a ras de suelo, con un cerco de flores."""
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            a, b = idx(x + i, z + k)
            camina[a, b] = False
            L.pon(x + i, P, z + k, "grass_block")
            if i or k:
                L.pon(x + i, P + 1, z + k, "white_tulip" if i and k else "azalea")
    que(x, z)


for u in (13, 22, 31, 40):  # terraza del palacio
    for x in (u, -1 - u):
        jardinera(x, 379, palmera if u in (13, 31) else cipres)
for u in (12, 27, 42, 57):  # paseo de la entrada
    for x in (u, -1 - u):
        jardinera(x, 308, palmera)
for u in (15, 36, 51):
    for x in (u, -1 - u):
        for z in (305, 384) if u != 15 else (305,):
            if camina[idx(x, z)]:
                md.farola(L, x, P + 1, z)
# Entre el lago y los paseos cubiertos, una fila de palmeras; por fuera, cipreses. En las esquinas del lago, árboles de sombra.
for z in [*range(315, 341, 8), *range(351, 376, 8)]:
    for x in (69, -70):
        if not camina[idx(x, z)]:
            palmera(x, z, 9)
for z in range(308, 414, 8):
    for x in (92, -93):
        if not any(camina[idx(x + i, z + k)] for i in (-1, 0, 1) for k in (-1, 0, 1)):
            cipres(x, z)
for u, z, t_ in ((61, 316, "olivo"), (53, 313, "naranjo"), (61, 373, "olivo"), (62, 324, "naranjo"), (62, 366, "naranjo")):
    for x in (u, -1 - u):
        if not any(camina[idx(x + i, z + k)] for i in (-1, 0, 1) for k in (-1, 0, 1)):
            arbolito(x, z, t_, 4, 2.6)
en_artes_ = (X >= ax0 - 2) & (X <= ax1 + 2) & (Z >= az0 - 2) & (Z <= az1 + 2)
cerca_pav = distancia(camina | mojado, 5)
for a, b in zip(*np.nonzero(en_artes_ & ~camina & ~mojado & ~ocupado)):
    x, z = int(a) - R, int(b) - RZ
    if L.ver(x, P, z) != "grass_block" or not L.libre(x, P + 1, z):
        continue
    if z in (az0 - 1, az1 + 1) or x in (ax0 - 1, ax1 + 1):  # el seto de alrededor
        if az0 - 1 <= z <= az1 + 1 and ax0 - 1 <= x <= ax1 + 1:
            L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
            ocupado[a, b] = True
    elif az0 <= z <= az1 and ax0 <= x <= ax1 and cerca_pav[a, b] == 2:
        macizo_flores(x, z, ["white_tulip", "allium", "cornflower", "pink_tulip"])
    elif az0 <= z <= az1 and ax0 <= x <= ax1 and cerca_pav[a, b] == 1 and rng.random() < 0.5:
        L.pon(x, P + 1, z, "short_grass")

# --- Los cuatro jardines del barrio --------------------------------------------------------------------------------------------------------
azar_desde(1020401)


def jardin(nombre, trozos):
    """Entradas de cuatro de ancho en el centro de cada lado, seto alrededor y los paseos que se piden: (u0, v0, u1, v1) dentro de la celda."""
    i, j = VERDES_S[nombre]
    x0, z0 = i * CELDA - 16, j * CELDA - 16
    for t in range(-1, 33):
        for u, v in ((t, -1), (t, 32), (-1, t), (32, t)):
            x, z = x0 + u, z0 + v
            if not 14 <= t <= 17 and not camina[idx(x, z)]:
                L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
                ocupado[idx(x, z)] = True
    for u0, v0, u1, v1 in trozos:
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                x, z = x0 + u, z0 + v
                if not camina[idx(x, z)]:
                    limpiar(x, z, 6)
                    canto = (u in (u0, u1) if u1 - u0 < v1 - v0 else v in (v0, v1))
                    pavimentar(x, z, "borde" if canto else "claro" if (u + v) % 4 else "medio")
                    if not (0 <= u <= 31 and 0 <= v <= 31):
                        despejo[idx(x, z)] = True
    return x0, z0


CRUZ = [(14, -2, 17, 33), (-2, 14, 33, 17)]
banco_en = lambda x, z, mira: (pavimentar(x, z, "claro"), L.pon(x, P + 1, z, f"spruce_stairs[facing={md.OPUESTO[mira]},half=bottom,shape=straight]"))

# Patio de los naranjos: la fuente, con naranjos a los lados, y detrás la casita de los pomelos (casita.py), que ocupa la mitad del sur.
x0, z0 = jardin("naranjos", [(14, -2, 17, 1)])
FUENTE_N = (x0 + 16, z0 + 8)
for x in range(x0 + 7, x0 + 25):
    for z in range(z0, z0 + 17):
        d = math.hypot(x + 0.5 - FUENTE_N[0], z + 0.5 - FUENTE_N[1])
        if d < 8:
            pavimentar(x, z, "borde" if d > 7 else CELESTE if 5.2 < d < 6 else "claro")
# El paseo entra por los dos lados y se abre hacia la fuente: pasa por delante de la casita, de la calle a la puerta de la muralla.
TRAZA_N = [(-18, 16), (-13.5, 16), (-8, 9.5), (-5, 8.5)]
for u in range(-2, 34):
    for v in range(4, 19):
        m, d = -abs(u + 0.5 - 16), 9
        for (ax, az), (bx, bz) in zip(TRAZA_N, TRAZA_N[1:]):
            q = min(1, max(0, ((m - ax) * (bx - ax) + (v + 0.5 - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2)))
            d = min(d, math.hypot(m - ax - q * (bx - ax), v + 0.5 - az - q * (bz - az)))
        x, z = x0 + u, z0 + v
        if d <= 2 and not camina[idx(x, z)]:
            pavimentar(x, z, "borde" if d > 1.2 else "claro" if (u + v) % 4 else "medio")
            if not 0 <= u <= 31:
                despejo[idx(x, z)] = True
fuente(*FUENTE_N, baja=True)  # baja, para que no tape la puerta de la casita
for t in range(14, 18):  # por el sur ya no se entra: ahí está la espalda de la casita
    if not camina[idx(x0 + t, z0 + 32)]:
        L.pon(x0 + t, P + 1, z0 + 32, pz.mezcla(rng, SETO) + HOJA)
        ocupado[idx(x0 + t, z0 + 32)] = True
for u0 in (1, 23):
    for u in range(8):
        for v in range(12):
            x, z = x0 + u0 + u, z0 + 1 + v
            if camina[idx(x, z)]:
                continue
            if u in (0, 7) or v in (0, 11) or any(camina[idx(x + i, z + k)] for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
            elif (u, v) in ((3, 3), (4, 3), (3, 8), (4, 8)) and (u == 3) == (u0 == 1):
                arbolito(x, z, "naranjo", 3, 2.4)
            elif L.libre(x, P + 1, z):
                macizo_flores(x, z, ["oxeye_daisy", "white_tulip"])
for u, v, mira in ((12, 1, "south"), (19, 1, "south"), (9, 5, "east"), (22, 5, "west")):
    banco_en(x0 + u, z0 + v, mira)
    f = (x0 + u + (-2 if u < 16 else 2), z0 + v) if mira == "south" else (x0 + u, z0 + v - 2)
    md.farola(L, f[0], P + 1, f[1]) if camina[idx(*f)] else None

# Campo de lavanda, con un templete en el centro.
x0, z0 = jardin("lavanda", CRUZ)
for u in range(1, 31):
    for v in range(1, 31):
        x, z = x0 + u, z0 + v
        if not camina[idx(x, z)] and math.hypot(u - 15.5, v - 15.5) > 8.5 and u % 4 != 1:
            L.pon(x, P + 1, z, "allium" if u % 4 == 3 else "cornflower" if u % 8 == 2 else "allium")
            ocupado[idx(x, z)] = True
for x in range(x0 + 7, x0 + 26):
    for z in range(z0 + 7, z0 + 26):
        d = math.hypot(x - x0 - 16, z - z0 - 16)
        if d < 8.4:
            pavimentar(x, z, "borde" if d > 7.4 else "claro")
templete(x0 + 16, z0 + 16, P)
for k in (-6, -5, 5, 6):  # se entra por los cuatro lados
    for i in (-2, -1, 0, 1):
        for q in ((x0 + 16 + i, z0 + 16 + k), (x0 + 16 + k, z0 + 16 + i)):
            if "fence" in L.ver(q[0], P + 1, q[1]):
                L.pon(q[0], P + 1, q[1], "air")
for u, v in ((3, 3), (28, 3), (3, 28), (28, 28)):
    cipres(x0 + u, z0 + v, 10)

# Zona de juegos: un anillo de paseo, los columpios en medio y mesas a la sombra.
x0, z0 = jardin("juegos", [(14, -2, 17, 5), (14, 26, 17, 33), (-2, 14, 5, 17), (26, 14, 33, 17), (6, 6, 25, 8), (6, 23, 25, 25), (6, 6, 8, 25), (23, 6, 25, 25)])
for t in range(6, 26):
    for q in ((t, 6), (t, 25), (6, t), (25, t), (max(9, min(t, 22)), 8), (max(9, min(t, 22)), 23), (8, max(9, min(t, 22))), (23, max(9, min(t, 22)))):
        pavimentar(x0 + q[0], z0 + q[1], "claro" if 14 <= t <= 17 and (q[0] in (6, 25) or q[1] in (6, 25)) else "borde")
for u in (7, 24):
    for v in range(6, 26):
        pavimentar(x0 + u, z0 + v, "borde" if v in (6, 25) else "claro" if (u + v) % 4 else "medio")
for v in (7, 24):
    for u in range(6, 26):
        pavimentar(x0 + u, z0 + v, "borde" if u in (6, 25) else "claro" if (u + v) % 4 else "medio")
md.parque_infantil(L, x0 + 16, z0 + 16, P, rng)
for u in range(10, 23):
    for v in range(9, 24):
        if L.ver(x0 + u, P, z0 + v) in ("sand", "green_wool"):
            ocupado[idx(x0 + u, z0 + v)] = True
for u, v, t_ in ((3, 3, "roble"), (28, 3, "olivo"), (3, 28, "olivo"), (28, 28, "roble"), (3, 10, "naranjo"), (28, 21, "naranjo"), (10, 28, "naranjo"), (21, 3, "naranjo")):
    arbolito(x0 + u, z0 + v, t_, 4, 2.6)
for u, v in ((10, 3), (21, 28)):
    for k, b in ((-1, "spruce_stairs[facing=west,half=bottom,shape=straight]"), (0, "spruce_slab[type=top]"), (1, "spruce_stairs[facing=east,half=bottom,shape=straight]")):
        L.pon(x0 + u + k, P + 1, z0 + v, b)
        ocupado[idx(x0 + u + k, z0 + v)] = True
for u, v in ((9, 9), (22, 9), (9, 22), (22, 22)):
    md.farola(L, x0 + u, P + 1, z0 + v)

# Cancha de baloncesto.
x0, z0 = jardin("cancha", [(14, -2, 17, 5), (14, 26, 17, 33), (-2, 14, 8, 17), (22, 14, 33, 17), (8, 4, 22, 27)])
md.cancha(L, x0 + 10, z0 + 6, P, 11, 19)
for u in range(8, 23):
    for v in range(4, 28):
        x, z = x0 + u, z0 + v
        if not (10 <= u <= 20 and 6 <= v <= 24):
            pavimentar(x, z, "borde" if u in (8, 22) or v in (4, 27) else "claro")
        ocupado[idx(x, z)] = camina[idx(x, z)] = True
for v in (*range(8, 13), *range(19, 24)):  # bancos a los dos lados
    for u, mira in ((8, "east"), (22, "west")):
        banco_en(x0 + u, z0 + v, mira)
for u, v, t_ in ((3, 4, "olivo"), (3, 11, "naranjo"), (3, 21, "naranjo"), (3, 28, "olivo"), (28, 4, "olivo"), (28, 11, "naranjo"), (28, 21, "naranjo"), (28, 28, "olivo")):
    arbolito(x0 + u, z0 + v, t_, 4, 2.6)
for u, v in ((7, 5), (23, 5), (7, 26), (23, 26)):
    md.farola(L, x0 + u, P + 1, z0 + v)
