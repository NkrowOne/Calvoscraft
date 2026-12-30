# Fragmento de ciudad.py: última pasada sobre el suelo de toda la ciudad.
#
# 1. Los caminos se recorren andando: donde dos suelos se unían con un escalón entero, se pone media losa por delante.
# 2. Junto a las parcelas, un zócalo de piedra a su altura.
# 3. Ningún corte de tierra a la vista: musgo en el césped, que es verde por todos lados, y piedra junto a caminos y parcelas.
CON_LOSA = {"smooth_stone", "polished_andesite", "polished_deepslate", "smooth_quartz", "andesite", "cobblestone", "polished_diorite", "smooth_sandstone", "polished_tuff"}
LOSA_DE = {"stone_bricks": "stone_brick", "mossy_stone_bricks": "mossy_stone_brick", "quartz_block": "quartz", "bricks": "brick", "deepslate_tiles": "deepslate_tile", "quartz_bricks": "smooth_quartz",
           "ochre_froglight": "smooth_quartz", "white_concrete": "smooth_quartz", "gray_concrete": "polished_deepslate", "light_gray_concrete": "polished_andesite", "spruce_planks": "spruce", "oak_planks": "oak", "dark_oak_planks": "dark_oak"}

# --- Chalés y canchas: el patio acaba en un muro de contención con seto, y no en la mitad de la calle antigua -----------------
azar_desde(655001)
for (x0, z0, x1, z1), n in zip(LATERALES, niveles_lat):
    hacia = 1 if x0 > 0 else -1
    xm = 98 if hacia > 0 else -99  # la última columna del patio; la siguiente ya es calle
    chale = z1 - z0 in (17, 18)
    for z in range(z0, z1 + 1):
        h = altura(xm + hacia, z)
        if n - h < 0.5 and not chale:
            continue  # canchas y juegos, a ras de calle
        if not L.libre(xm, n + 1, z) and not L.libre(xm, n + 3, z):
            for y in range(int(h) - 1, n):
                L.pon(xm, y, z, "stone_bricks")
            continue  # aquí la pared del chalé da a la calle
        for y in range(int(h) - 1, n):
            L.pon(xm, y, z, "stone_bricks")
        L.pon(xm, n, z, "polished_andesite")
        for y in range(n + 1, n + 4):
            L.pon(xm, y, z, "air")
        SUELO[idx(xm, z)] = n
        if abs(z - z0 - 11) <= 1:
            if n - h > 0.6:
                losa(xm, z, n - 0.5, "medio")
        elif abs(z - z0 - 11) == 2 or z == z1:
            L.pon(xm, n + 1, z, "stone_brick_wall")
            L.pon(xm, n + 2, z, "lantern[hanging=false]")
        else:
            L.pon(xm, n + 1, z, pz.mezcla(rng, SETO) + HOJA)

nombres = [b.split("[")[0] for b in L.paleta]
plano = lambda f: np.array([f(b, n) for b, n in zip(L.paleta, nombres)])
de_paseo = plano(lambda b, n: n in PASEABLE)
media = plano(lambda b, n: n.endswith("_slab") and "type=bottom" in b)
pasa = plano(lambda b, n: n in ("air", "light", "short_grass", "tall_grass", "fern", "large_fern") or n.endswith("_carpet") or "chain" in n or n == "lantern")

i_, k_ = np.indices(SUELO.shape)
capa_en = lambda y: W[i_, np.clip(y - Y0, 0, ALTO - 1), k_]
# Los embarcaderos van a ras de agua: desde la orilla se baja por medias losas.
tablas = (SUELO < AGUA + 1) & (W[:, AGUA + 1 - Y0, :] == I("spruce_planks"))
SUELO = np.where(tablas, AGUA + 1, SUELO)
sobre = capa_en(SUELO + 1)
hay_media = media[sobre]
altura_ = SUELO + 0.5 * hay_media
entero = capa_en(SUELO)
libre_ = (hay_media | pasa[sobre]) & pasa[capa_en(SUELO + 2)] & pasa[capa_en(SUELO + 3)]
senda_ = (de_paseo[entero] | hay_media) & libre_ & ~es_parcela & (~mojado | tablas) & ((RAD < 220) | (np.abs(XC) < 7) & (RAD < 226 + NORTE * nuevo))
# Lo que lleva escalones a propósito: el centro de la plaza, los pies de la noria y los escenarios.
senda_ &= (D > 44.6) & ~umbral & ~junto_parcela  # ni las entradas, que tienen sus peldaños en umbrales.py, ni el zócalo de las parcelas
borde_pn = (X >= PLAZA_N[0]) & (X <= PLAZA_N[2]) & (Z >= PLAZA_N[1]) & (Z <= PLAZA_N[3])
senda_ &= ~(borde_pn & ~((X > PLAZA_N[0]) & (X < PLAZA_N[2]) & (Z > PLAZA_N[1]) & (Z < PLAZA_N[3])))  # la plaza del Gran Cerezo acaba en un bordillo
(a, b), (c, d) = idx(NORIA[0] - 14, NORIA[1] - 11), idx(NORIA[0] + 15, NORIA[1] + 8)
senda_[a:c, b:d] = False
(a, b), (c, d) = idx(-26, ZN - 5), idx(26, 138)  # el gran túnel ya está nivelado
senda_[a:c, b:d] = False
nueva = altura_.copy()
# Un umbral un bloque más alto que la calle baja medio, y lo mismo la fila de detrás: queda un peldaño en cada una.
bajadas = np.zeros_like(senda_)
for _ in range(3):
    antes_, junto_calle = nueva.copy(), camina | bajadas
    for paso_, eje in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        vecina, es_calle = np.roll(antes_, paso_, eje), np.roll(junto_calle & senda_, paso_, eje)
        d_ = antes_ - vecina
        baja_ = senda_ & ~camina & es_calle & (d_ > 0.6) & (d_ < 1.1)
        nueva = np.where(baja_, np.minimum(nueva, vecina + 0.5), nueva)
        bajadas |= baja_
# Y en los demás caminos, ninguna baldosa suelta más alta o más baja que las de alrededor.
for _ in range(2):
    iguales, por_encima, por_debajo = (np.zeros(nueva.shape, int) for _ in range(3))
    for i in (-1, 0, 1):
        for k in (-1, 0, 1):
            if i or k:
                v_ = np.roll(nueva, (i, k), (0, 1)) - nueva
                en_ = np.roll(senda_, (i, k), (0, 1)) & (np.abs(v_) < 1.1)
                por_encima += en_ & (v_ > 0.1)
                por_debajo += en_ & (v_ < -0.1)
    suelto = senda_ & ~camina & ((por_encima >= 6) | (por_debajo >= 6))
    nueva = np.where(suelto, nueva + np.where(por_encima >= 6, 0.5, -0.5), nueva)
sueltas = int((nueva != altura_).sum())
for a, b in zip(*np.nonzero(nueva != altura_)):
    x, z = int(a) - R, int(b) - RZ
    m = L.ver(x, int(SUELO[a, b]), z).split("[")[0]
    if hay_media[a, b] and m == "stone":
        m = "smooth_stone"
    losa(x, z, float(nueva[a, b]), m if m in CON_LOSA else "medio")
altura_ = nueva.copy()
hay_media = altura_ % 1 > 0
for _ in range(6):
    antes_ = nueva.copy()
    for paso_, eje in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        vecina, es_senda = np.roll(antes_, paso_, eje), np.roll(senda_, paso_, eje)
        salto = vecina - antes_
        nueva = np.where(senda_ & ~camina & ~bajadas & es_senda & (salto > 0.6) & (salto < 2.1), np.maximum(nueva, vecina - 0.5), nueva)
subidas = 0
en_ribera = (np.abs(ZC) < 18) & (np.abs(np.abs(XC) - 66) < 9)
for a, b in zip(*np.nonzero(nueva > altura_)):
    x, z = int(a) - R, int(b) - RZ
    m = L.ver(x, int(SUELO[a, b]), z).split("[")[0]
    y, h = int(SUELO[a, b]), float(nueva[a, b])
    if hay_media[a, b]:
        m = {v_: k for k, v_ in LOSA_DE.items() if k in ("stone_bricks", "bricks")}.get(L.ver(x, y + 1, z).split("_slab")[0], L.ver(x, y + 1, z).split("_slab")[0])
    if en_ribera[a, b]:
        m = "smooth_stone"  # el paseo mezcla piedras: la rampa, de una sola
    base = int(math.floor(h))
    if base > y:
        for yy in range(y, base):
            L.pon(x, yy, z, "stone")
        L.pon(x, base, z, m)
    if h > base:
        L.pon(x, base + 1, z, f"{m if m in CON_LOSA else LOSA_DE.get(m, 'smooth_stone')}_slab[type=bottom]")
    elif base > y:
        L.pon(x, base + 1, z, "air")
    SUELO[a, b] = base
    subidas += 1

# En las faldas de los lados, las copas de los árboles no se apoyan en la ladera: se pasa por debajo.
falda_ = extender(loma_ancha) > 0.4
for a, b in zip(*np.nonzero(falda_ & (np.abs(XC) > 80) & (np.abs(XC) < 98) & ~ocupado)):
    x, z = int(a) - R, int(b) - RZ
    for j in (1, 2):
        if L.ver(x, int(SUELO[a, b]) + j, z).split("[")[0] in ("oak_leaves", "dark_oak_leaves", "birch_leaves", "azalea_leaves", "flowering_azalea_leaves", "cherry_leaves"):
            L.pon(x, int(SUELO[a, b]) + j, z, "air")

# Las escaleras de mano del canal llegan hasta el borde, aunque la calle haya subido.
for a, b in zip(*np.nonzero((W == I("water"))[:, AGUA - Y0, :])):
    x, z = int(a) - R, int(b) - RZ
    for y in range(AGUA + 1, AGUA + 6):
        m = L.ver(x, y, z)
        if m.startswith("ladder") and L.libre(x, y + 1, z) and "ladder" not in L.ver(x, y + 1, z):
            i, k = {"north": (0, 1), "south": (0, -1), "east": (-1, 0), "west": (1, 0)}[m.split("facing=")[1].split(",")[0].split("]")[0]]
            if L.ver(x + i, y + 1, z + k).split("[")[0] in PASEABLE:
                L.pon(x, y + 1, z, m)

# --- Zócalo de las parcelas ---------------------------------------------------------------------------------------------
verdes_ = ("grass_block", "dirt", "moss_block", "podzol", "coarse_dirt", "rooted_dirt")
zocalos = 0
for _, x0, z0, lado, g in RECINTOS:
    yp = nivel[g]
    orilla_ = [(x0 + t, z) for t in range(-1, lado + 1) for z in (z0 - 1, z0 + lado)] + [(x, z0 + t) for t in range(lado) for x in (x0 - 1, x0 + lado)]
    for x, z in orilla_:
        a, b = idx(x, z)
        y = int(SUELO[a, b])
        if mojado[a, b] or es_parcela[a, b] or not yp - 4 < y < yp or L.ver(x, y, z).split("[")[0] not in verdes_:
            continue
        planta_ = [L.ver(x, y + j, z) for j in (1, 2)]
        for yy in range(y, yp):
            L.pon(x, yy, z, "stone_bricks")
        L.pon(x, yp, z, "polished_andesite")
        if "leaves" in planta_[0]:
            for j, p_ in enumerate(planta_):
                if "leaves" in p_ or L.ver(x, yp + 1 + j, z).split("[")[0] in pz.FLORES:
                    L.pon(x, yp + 1 + j, z, p_ if "leaves" in p_ else "air")
        SUELO[a, b] = yp
        zocalos += 1

# El hueco del seto que da a un camino mucho más bajo se cierra: por ahí no se entra, y la entrada de cada parcela sigue libre.
cerrados = 0
for tam, x0, z0, lado, g in RECINTOS:
    yp = nivel[g]
    for t in range(lado):
        for (x, z), (i, k) in (((x0 + t, z0 - 1), (0, -1)), ((x0 - 1, z0 + t), (-1, 0)), ((x0 + lado, z0 + t), (1, 0))):
            if dentro(x + i, z + k) and L.libre(x, yp + 1, z) and camina[idx(x + i, z + k)] and yp - altura(x + i, z + k) > 1.4:
                L.pon(x, yp, z, "grass_block")
                L.pon(x, yp + 1, z, pz.mezcla(rng, SETO) + HOJA)
                cerrados += 1

# Los hoyos de césped de una o dos casillas, a la altura de lo que los rodea.
for _ in range(2):
    borde_h = np.minimum.reduce([np.roll(SUELO, paso_, eje) for paso_, eje in ((1, 0), (-1, 0), (1, 1), (-1, 1))])
    for a, b in zip(*np.nonzero((SUELO < borde_h) & (RAD < 221) & ~es_parcela & ~mojado & (D > 46))):
        x, z = int(a) - R, int(b) - RZ
        if L.ver(x, int(SUELO[a, b]), z) in ("grass_block", "moss_block", "dirt") and borde_h[a, b] - SUELO[a, b] < 4 and L.libre(x, int(borde_h[a, b]) + 1, z):
            tierra(x, z, int(borde_h[a, b]))

# Ningún tronco ni raíz pisa el pavimento de una calle.
for a, b in zip(*np.nonzero(calle & ~es_parcela)):
    x, z = int(a) - R, int(b) - RZ
    y = max((int(SUELO[a + i, b + k]) for i, k in ((1, 0), (-1, 0), (0, 1), (0, -1)) if calle[a + i, b + k]), default=P)
    if L.ver(x, y, z).split("[")[0].endswith("_wood"):
        L.pon(x, y, z, "polished_deepslate")
        for h in range(y + 1, y + 4):
            L.pon(x, h, z, "air")
        SUELO[a, b] = y

# --- Cortes de tierra ---------------------------------------------------------------------------------------------------
nombres = [b.split("[")[0] for b in L.paleta]
ES_AIRE = plano(lambda b, n: n in ("air", "light", "short_grass", "tall_grass", "fern", "large_fern", "bush", "firefly_bush", "leaf_litter", "wildflowers", "pink_petals", "lantern") or n in pz.FLORES or n.endswith(("_wall", "_fence", "_slab", "_stairs", "_leaves")))
aire_ = ES_AIRE[W]
al_lado = np.zeros_like(aire_)
for eje in (0, 2):
    for paso_ in (1, -1):
        al_lado |= np.roll(aire_, paso_, eje)
dentro_ = (RAD < 222) & ~es_parcela
cesped, barro = I("grass_block"), I("dirt")
junto_camino = np.zeros_like(calle)
de_paseo = plano(lambda b, n: n in PASEABLE)
pavimento = de_paseo[capa_en(SUELO)] | es_parcela
for eje in (0, 1):
    for paso_ in (1, -1):
        junto_camino |= np.roll(pavimento, paso_, eje)
corte = al_lado & dentro_[:, None, :]
en_loma = (loma > 0.4)[:, None, :]
W[:] = np.where(corte & (W == cesped), I("moss_block"), W)
W[:] = np.where(corte & (W == barro), np.where(junto_camino[:, None, :] & ~en_loma, I("stone_bricks"), I("moss_block")), W)
print("nivelado:", sueltas, "baldosas igualadas |", subidas, "rampas |", zocalos, "zócalos |", cerrados, "setos cerrados |", int((corte & np.isin(W, [cesped, barro])).sum()), "cortes sin cubrir")
