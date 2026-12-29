# Fragmento de ciudad.py: el gran túnel de debajo de «Calvos.gg», con los motivos del logotipo de Calvos.
#
# De norte a sur: portada con el aro azul y la cabeza calva, galería de arcos de luz, cúpula con el cristal del escudo colgado
# y un guardián a cada lado, otra galería y la portada del sur, con el escudo. El suelo va llano, a la altura P, de punta a punta.
azar_desde(810001)
ZT = 101  # centro de la cúpula
ZN, ZS = 79, 130  # caras de las dos portadas
CLARO, FONDO, AZUL, CELESTE, LUZ_T = "smooth_quartz", "deepslate_tiles", "blue_concrete", "light_blue_concrete", "sea_lantern"
VIDRIO, PIEL, NEGRO_T, HIELO = "light_blue_stained_glass", "white_terracotta", "black_concrete", "packed_ice"
RT = 13.2  # radio de la cúpula


def arco(u, y, base=P + 4):
    """Distancia al eje de una bóveda de medio punto sobre muros rectos."""
    return math.hypot(u, max(0, y - base))


def pecho(u, y, radio, rib):
    """Revestimiento de una galería a la altura y: zócalo oscuro, línea de luz y bóveda, o un arco blanco."""
    if rib:
        return CLARO
    return "polished_deepslate" if y == P + 1 else VIDRIO if y == P + 3 else FONDO if abs(u) > 1 else LUZ_T


# --- Vaciado y revestimiento: primero la roca de detrás, después el revestimiento y al final el aire ---------------------------
def galeria(z0, z1):
    for z in range(z0, z1 + 1):
        rib = (z - z0) % 4 == 0
        for x in range(-9, 9):
            u = x + 0.5
            for y in range(P + 1, P + 13):
                q = arco(u, y)
                if q < 5.2 or q < 6.1 and not rib:
                    L.pon(x, y, z, "air")
                elif q < 7.1:
                    L.pon(x, y, z, pecho(u, y, q, rib))
                elif q < 8.4:
                    L.pon(x, y, z, LUZ_T if y == P + 3 and not rib and q < 8 else "stone_bricks")
        for x in range(-7, 7):
            a = abs(x + 0.5)
            for y in (P - 1, P - 2):
                L.pon(x, y, z, "stone")
            L.pon(x, P, z, "polished_deepslate" if a > 4 else CLARO if a < 1 else (LUZ_T if a < 3 and a > 2 else "polished_deepslate") if rib else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite")


galeria(ZN + 4, ZT - 12)
galeria(ZT + 12, ZS - 4)

estrella = lambda ang, puntas: abs((ang * puntas / (2 * math.pi)) % 1 * 2 - 1)  # 1 en la punta, 0 entre dos puntas
for x in range(-17, 17):
    for z in range(ZT - 17, ZT + 18):
        u, v = x + 0.5, z - ZT
        r, ang = math.hypot(u, v), math.atan2(v, u) + math.pi / 8
        rib = min(abs(r * math.sin(ang - math.pi / 8 * k)) for k in range(16) if math.cos(ang - math.pi / 8 * k) > 0) < 0.6
        for y in range(P + 1, P + 23):
            q = math.hypot(r, max(0, y - P - 6))
            if q < RT:
                L.pon(x, y, z, "air")
            elif q < RT + 1.25:
                t = (y - P - 6) / RT
                if y <= P + 5:
                    m = CLARO if rib else pecho(9, y, r, False)
                elif y == P + 6:
                    m = CLARO
                elif y == P + 7:
                    m = LUZ_T if not rib else CLARO
                elif rib and t < 0.8:
                    m = CLARO
                else:  # la estrella de hielo del escudo, con las puntas hacia abajo
                    punta = 0.86 - 0.62 * estrella(ang, 8)
                    m = "white_concrete" if t > punta + 0.3 else HIELO if t > punta + 0.15 else CELESTE if t > punta else LUZ_T if rng.random() < 0.05 else AZUL
                L.pon(x, y, z, m)
            elif q < RT + 2.5:
                L.pon(x, y, z, LUZ_T if y == P + 3 else "stone_bricks")
        if r < RT + 1:
            for y in (P - 2, P - 1):
                L.pon(x, y, z, "stone")
            canal_t = 9.4 < r < 10.9 and abs(u) > 5 and abs(v) > 5  # el aro del logotipo, partido en cuatro
            if canal_t:
                m = "water"
                L.pon(x, P - 1, z, LUZ_T if rng.random() < 0.3 else CELESTE)
            elif r > 10.9 or r > 9.4:
                m = "polished_deepslate" if r > 12.4 or r < 10 else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite"
            elif r > 8.4:
                m = CLARO
            else:
                punta = 2.4 + 5.6 * estrella(ang, 8)
                m = LUZ_T if r < 1 else "white_concrete" if r < punta - 2.2 else CELESTE if r < punta else AZUL
            L.pon(x, P, z, m)
# Los pasos de las galerías a la cúpula, sin pared en medio y con un arco blanco.
for z in list(range(ZT - 16, ZT - 11)) + list(range(ZT + 12, ZT + 17)):
    for x in range(-9, 9):
        for y in range(P + 1, P + 13):
            q = arco(x + 0.5, y)
            if q < 6.1:
                L.pon(x, y, z, "air")
            elif q < 7.1 and abs(z - ZT) in (12, 13):
                L.pon(x, y, z, CLARO)

# --- Los guardianes -----------------------------------------------------------------------------------------------------------
ESCUDO = ["iiiiiwiiiii", "icbbbwbbbci", "ibcbcwcbcbi", "ibbcwLwcbbi", "icwwLLLwwci", ".ibcwLwcbi.", "..ibcwcbi..", "...ibwbi...", "....iii...."]
TINTA = {"i": "iron_block", "b": CELESTE, "c": HIELO, "w": "white_concrete", "L": LUZ_T}


def cabeza(T, us, y0, k0):
    """Cabeza calva con cejas, bigote y brillo. T(u, y, k) pone un bloque; y0 = barbilla; k0 = fondo del centro de la cabeza."""
    par = us[0] % 1 != 0
    hw = 4.95 if par else 4.45
    dentro_c = lambda u, y, k: (abs(u) / hw) ** 2.7 + (abs(y - y0 - 5.4) / 6.3) ** 2.5 + (abs(k - k0) / 4.4) ** 2.5 <= 1
    for u in us:
        n = int(abs(u) + 0.5) + (0 if par else 1)
        for j in range(0, 13):
            y = y0 + j
            capas = [k for k in range(k0 - 6, k0 + 6) if dentro_c(u, y, k)]
            for k in capas:
                T(u, y, k, PIEL)
            if not capas:
                continue
            k = capas[0]
            if j == 7 and n in (3, 4) or j == 6 and n == 2:
                T(u, y, k - 1, NEGRO_T)  # cejas fruncidas
            elif j == 5 and n in (3, 4):
                T(u, y, k, NEGRO_T if n == 3 else "white_concrete")
            elif n == 1 and j in (3, 4, 5):
                T(u, y, k - 1, PIEL)  # nariz
            if j == 2 or j == 1 and 2 <= n <= 4:
                T(u, y, k - 1, NEGRO_T)  # bigote
            if j == 10 and u < 0 and n in (2, 3) or j == 9 and u < 0 and n == 4 or j == 11 and u < 0 and n == 2:
                T(u, y, k, "white_concrete")  # brillo de la calva
    borde_c = max(us)
    for sg in (-1, 1):
        T(sg * borde_c, y0 + 3, k0 - 3, NEGRO_T)  # puntas del bigote, hacia arriba
        T(sg * (borde_c + 1), y0 + 3, k0 - 2, NEGRO_T)
        for j in (3, 4, 5):
            T(sg * (borde_c + 1), y0 + j, k0, PIEL)  # orejas


def escudo(T, centro, y0, k):
    """El escudo del logotipo, de 11 de ancho y 9 de alto, con el cristal en relieve."""
    for f, fila_e in enumerate(ESCUDO):
        for c, ch in enumerate(fila_e):
            if ch != ".":
                T(c - 5 + centro, y0 + 8 - f, k, TINTA[ch])
                if ch == "L":
                    T(c - 5 + centro, y0 + 8 - f, k - 1, VIDRIO)


for lado in (-1, 1):
    # Hornacina: bóveda alta, oscura, con un marco blanco.
    for prof in range(11, 26):
        x = prof if lado > 0 else -prof - 1
        for z in range(ZT - 10, ZT + 11):
            v = z - ZT
            for y in range(P + 1, P + 24):
                q = arco(v, y, P + 11)
                r3 = math.hypot(math.hypot(x + 0.5, v), max(0, y - P - 6))
                if q < 7.6 and prof < 24:
                    L.pon(x, y, z, "air")
                elif r3 < RT:
                    continue
                elif q < 8.7:
                    # El fondo de la hornacina es un sol de rayos azules detrás de la cabeza.
                    rayo = estrella(math.atan2(y - P - 14, v), 12) if prof >= 24 and q < 7.6 else None
                    L.pon(x, y, z, CLARO if prof < 15 else pecho(9, y, q, False) if rayo is None else CELESTE if rayo > 0.5 else AZUL)
                elif q < 9.8:
                    L.pon(x, y, z, LUZ_T if y == P + 3 and prof > 14 else "stone_bricks")
            if abs(v) <= 7 and prof >= 13:
                for y in (P - 2, P - 1):
                    L.pon(x, y, z, "stone")
                L.pon(x, P, z, CLARO if prof < 15 else "polished_deepslate" if (prof + v) % 2 else FONDO)

    def T(i, y, k, b, lado=lado):
        x = int(16 + k)
        L.pon(x if lado > 0 else -x - 1, int(y), ZT + int(i), b)

    # Hombros y torso detrás del escudo.
    for i in range(-7, 8):
        for y in range(P + 1, P + 12):
            for k in range(0, 7):
                hombro = math.hypot(math.hypot(abs(i) - 5.4, (y - P - 8) * 0.95), (k - 3.2) * 0.9)
                if hombro < 2.6:
                    T(i, y, k, AZUL if y <= P + 6 else "iron_block" if y < P + 10 else "polished_diorite")
                elif abs(i) < 5.6 - max(0, P + 5 - y) * 0.25 and y < P + 10 and 1 <= k < 6:
                    T(i, y, k, "light_gray_concrete" if y > P + 2 else "gray_concrete")
    escudo(T, 0, P + 1, -1)
    for i in (-5, -4, 4, 5):  # las manos, sobre el borde del escudo
        T(i, P + 10, -1, PIEL)
        T(i, P + 10, 0, PIEL)
    cabeza(T, list(range(-4, 5)), P + 9, 4)
    for i in (-6, 6):  # focos a los pies
        T(i, P + 1, -2, "polished_deepslate")
        T(i, P + 2, -2, "soul_lantern[hanging=false]")

# --- El cristal colgado del centro de la cúpula y ocho esquirlas alrededor ---------------------------------------------------------
for x in range(-4, 4):
    for z in range(ZT - 4, ZT + 5):
        for y in range(P + 6, P + 20):
            s_ = abs(x + 0.5) / 3.1 + abs(z - ZT) / 3.1 + abs(y - P - 13) / 6.4
            if s_ <= 1:
                L.pon(x, y, z, LUZ_T if s_ < 0.62 else VIDRIO)
for k in range(8):
    g = math.pi / 8 + k * math.pi / 4
    x, z = int(math.floor(7.2 * math.cos(g))), ZT + int(round(7.2 * math.sin(g)))
    techo = next(y for y in range(P + 8, P + 24) if not L.libre(x, y, z))
    y1 = P + 11 + k % 2 * 2
    for y in range(y1 + 1, techo):
        L.pon(x, y, z, "iron_chain[axis=y]")
    for j, b in enumerate((VIDRIO, LUZ_T, VIDRIO)):
        L.pon(x, y1 - j, z, b)
# Jardineras junto a la pared, en los cuatro cuartos.
for x in range(-14, 14):
    for z in range(ZT - 14, ZT + 15):
        u, v = x + 0.5, z - ZT
        if 12 <= math.hypot(u, v) < RT and abs(abs(math.degrees(math.atan2(abs(v), abs(u)))) - 45) < 13:
            L.pon(x, P + 1, z, pz.mezcla(rng, [("azalea_leaves", 3), ("flowering_azalea_leaves", 2)]) + "[persistent=true]")


# --- Portadas ---------------------------------------------------------------------------------------------------------------------
def portada(z0, hacia, remate):
    """Portada de cuatro bloques de fondo: arco de luz, el aro azul del logotipo y, en la clave, `remate`. `hacia` = 1 si se entra yendo al sur."""
    for k in range(-1, 5):
        z = z0 + k * hacia
        for x in range(-14, 14):
            a = abs(x + 0.5)
            for y in range(P + 1, P + 19):
                q, g = arco(x + 0.5, y), math.degrees(math.atan2(max(0, y - P - 4), a))
                if q < 6.1:
                    L.pon(x, y, z, "air")
                    continue
                if k < 0:
                    if q < 12:
                        L.pon(x, y, z, "air")  # nada delante
                    continue
                if q < 7.1:
                    m = CLARO
                elif q < 8.1:
                    m = LUZ_T
                elif q < 10.6:
                    m = CELESTE if g > 9 else "polished_deepslate" if g > 0 or y == P + 1 else FONDO
                elif q < 11.8:
                    m = "polished_deepslate"
                elif a < 13.6 and y <= P + 9 and a > 10:
                    m = CLARO if y == P + 9 else "polished_deepslate" if y == P + 1 else "quartz_pillar[axis=y]"
                else:
                    continue
                L.pon(x, y, z, m)
        if k >= 0:
            for sg in (-1, 1):  # un farol de luz azul sobre cada pilar
                if k == 1:
                    x = 12 if sg > 0 else -13
                    L.pon(x, P + 10, z, "chiseled_quartz_block")
                    L.pon(x, P + 11, z, "soul_lantern[hanging=false]")
            for x in range(-7, 7):
                L.pon(x, P - 1, z, "stone")
                L.pon(x, P, z, "polished_deepslate" if k in (0, 4) else CLARO if abs(x + 0.5) < 1 else CELESTE if abs(x + 0.5) < 5 else "polished_deepslate")

    def T(u, y, k, b):
        L.pon(int(math.floor(u)), int(y), int(z0 + k * hacia), b)

    remate(T)
    # La colina se apoya en la portada: tierra por encima de la bóveda y a los lados, en pendiente.
    for d in range(4, 16):
        z = z0 + d * hacia
        for x in range(-17, 17):
            a = abs(x + 0.5)
            alto_t = P + 4 + math.sqrt(max(0, 11.4 ** 2 - a * a)) - 0.12 * d if a < 11.4 else P + 4 - (a - 11.4) * 1.6
            techo = max((y for y in range(P + 1, P + 26) if not L.libre(x, y, z) and L.ver(x, y, z).split("[")[0] in ("stone_bricks", "stone", "grass_block", "dirt", "moss_block", CLARO, LUZ_T)), default=P)
            for y in range(techo + 1, int(alto_t) + 1):
                if arco(x + 0.5, y) >= 7.1:
                    L.pon(x, y, z, "moss_block")


portada(ZN, 1, lambda T: cabeza(T, [n - 4.5 for n in range(10)], P + 9, 1))
portada(ZS, -1, lambda T: escudo(T, 0, P + 10, -1))

# --- Salida del sur: el suelo llega llano a la calle y dos muros bajos con seto sujetan la ladera ---------------------------------------
for z in range(ZS + 1, 138):
    for x in range(-7, 7):
        a = abs(x + 0.5)
        for y in range(P + 1, P + 9):
            if a < 5 or "leaves" not in L.ver(x, y, z) and "log" not in L.ver(x, y, z):
                L.pon(x, y, z, "air")
        if a < 5:
            for y in (P - 2, P - 1):
                L.pon(x, y, z, "stone")
            L.pon(x, P, z, "polished_deepslate" if a > 4 else CLARO if a < 1 else (LUZ_T if 2 < a < 3 else "polished_deepslate") if z % 8 == 0 else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite")
            SUELO[idx(x, z)] = P
        else:
            y1 = P + 4 - (z - ZS - 1) // 2
            for y in range(P - 1, y1):
                L.pon(x, y, z, "stone_bricks")
            L.pon(x, y1, z, "polished_andesite" if a < 6 else "moss_block")
            if a > 6:
                L.pon(x, y1 + 1, z, pz.mezcla(rng, SETO) + HOJA)
            SUELO[idx(x, z)] = y1
        ocupado[idx(x, z)] = True
# --- Terraza del norte: un mirador llano sobre el lago delante de la portada, igual a los dos lados del puente --------------------------
for x in range(-15, 15):
    a = abs(x + 0.5)
    if a < 5:
        continue
    for z in range(ZN - 5, ZN):
        hondo = next((y for y in range(P, P - 9, -1) if L.ver(x, y, z).split("[")[0] in ("stone", "dirt", "sand", "gravel", "clay")), P - 6)
        for y in range(P + 1, P + 9):
            L.pon(x, y, z, "air")
        for y in range(hondo, P):
            L.pon(x, y, z, "stone_bricks")
        filo = z == ZN - 5 or a > 14
        L.pon(x, P, z, "polished_deepslate" if filo or a < 6 else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite")
        SUELO[idx(x, z)] = P
        ocupado[idx(x, z)] = True
        if a > 14:  # el muro de los lados sujeta la ladera
            alto_l = max(P + 1, min(P + 4, s(x + (2 if x > 0 else -2), z)))
            for y in range(P, alto_l + 1):
                L.pon(x, y, z, "stone_bricks" if y < alto_l else "polished_andesite")
            SUELO[idx(x, z)] = alto_l
        elif z == ZN - 5:
            L.pon(x, P + 1, z, "chiseled_quartz_block" if int(a) in (5, 9, 13) else "stone_brick_wall[east=low,west=low]")
            if int(a) in (5, 9, 13):
                L.pon(x, P + 2, z, "soul_lantern[hanging=false]")
        elif z == ZN - 1 and 7 < a < 11:
            L.pon(x, P + 1, z, pz.mezcla(rng, [("azalea_leaves", 2), ("flowering_azalea_leaves", 3)]) + "[persistent=true]")
for x in (-6, 5):  # el pretil del puente llega a la terraza por los dos lados
    for y in range(P - 4, P + 1):
        L.si_libre(x, y, ZN - 6, "stone_bricks")
    L.pon(x, P, ZN - 6, "stone_bricks")
    L.pon(x, P + 1, ZN - 6, "stone_brick_wall[north=low,south=low]")
# La ladera llega hasta la portada, sin zanja delante de los pilares, y la piedra de la cúpula no asoma entre la hierba.
for x in list(range(-14, -7)) + list(range(7, 14)):
    alto_l = next(y for y in range(P + 9, P - 3, -1) if L.ver(x, y, ZS + 2).split("[")[0] == "moss_block")
    for y in range(P - 2, alto_l + 1):
        L.pon(x, y, ZS + 1, "moss_block")
    SUELO[idx(x, ZS + 1)] = alto_l
for x in range(-20, 20):
    for z in range(ZN + 5, ZS - 4):
        y = next((y for y in range(P + 27, P + 9, -1) if not L.libre(x, y, z)), None)
        if y and L.ver(x, y, z) == "stone_bricks":
            L.pon(x, y, z, "moss_block")
# Luz pareja por dentro, sin que se vea de dónde sale.
for z in range(ZN + 2, ZS - 1, 5):
    for x in (-4, 3):
        L.si_libre(x, P + 5, z, "light[level=15]")
for g in range(0, 360, 30):
    for r in (5, 10):
        L.si_libre(int(math.floor(r * math.cos(math.radians(g)))), P + 7, ZT + int(round(r * math.sin(math.radians(g)))), "light[level=15]")
for lado in (-1, 1):
    for v in (-5, 0, 5):
        for y in (P + 6, P + 13):
            L.si_libre(14 if lado > 0 else -15, y, ZT + v, "light[level=15]")
    for x, y, v in ((16, P + 13, -2), (16, P + 13, 2), (16, P + 17, 0), (18, P + 16, -6), (18, P + 16, 6), (14, P + 4, -3), (14, P + 4, 3)):  # la cara y el escudo
        L.si_libre(x if lado > 0 else -x - 1, y, ZT + v, "light[level=15]")
