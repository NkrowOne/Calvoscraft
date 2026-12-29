# Fragmento de ciudad.py: última pasada sobre el suelo de toda la ciudad.
#
# 1. Los caminos se recorren andando: donde dos suelos se unían con un escalón entero, se pone media losa por delante.
# 2. Junto a las parcelas, un zócalo de piedra a su altura.
# 3. Ningún corte de tierra a la vista: musgo en el césped, que es verde por todos lados, y piedra junto a caminos y parcelas.
PASEABLE = {"smooth_stone", "polished_andesite", "polished_deepslate", "stone_bricks", "smooth_quartz", "andesite", "cobblestone", "mossy_stone_bricks", "quartz_block", "quartz_bricks",
            "ochre_froglight", "smooth_sandstone", "polished_diorite", "gray_concrete", "white_concrete", "stone", "polished_tuff", "bricks", "dirt_path", "gravel", "deepslate_tiles", "light_gray_concrete", "spruce_planks", "oak_planks", "dark_oak_planks"}
CON_LOSA = {"smooth_stone", "polished_andesite", "polished_deepslate", "smooth_quartz", "andesite", "cobblestone", "polished_diorite", "smooth_sandstone", "polished_tuff"}
LOSA_DE = {"stone_bricks": "stone_brick", "mossy_stone_bricks": "mossy_stone_brick", "quartz_block": "quartz", "bricks": "brick", "deepslate_tiles": "deepslate_tile", "quartz_bricks": "smooth_quartz",
           "ochre_froglight": "smooth_quartz", "white_concrete": "smooth_quartz", "gray_concrete": "polished_deepslate", "light_gray_concrete": "polished_andesite", "spruce_planks": "spruce", "oak_planks": "oak", "dark_oak_planks": "dark_oak"}

# --- Puentes del canal: el pretil deja paso a los dos paseos de la orilla -------------------------------------------------


def piso(x, z):
    """Lo que se pisa de verdad en un puente o un embarcadero: bloque entero más alto y si lleva media losa encima."""
    for y in range(82, 68, -1):
        n = L.ver(x, y, z)
        if n.split("[")[0] in PASEABLE:
            return y, "_slab[type=bottom]" in L.ver(x, y + 1, z)
    return s(x, z), False


pasos_puente = 0
for xc, medio_p in ((-66, 4), (66, 4), (-120, 3), (120, 3), (-140, 3), (140, 3)):
    z0 = int(float(zrio[idx(xc, 0)]))
    for x in range(xc - medio_p + 1, xc + medio_p - 1):
        for z in range(z0 - 13, z0 + 14):
            SUELO[idx(x, z)] = piso(x, z)[0]
    for canto, fuera_p in ((xc - medio_p, -1), (xc + medio_p - 1, 1)):
        for orilla_p in (-1, 1):
            hechas = 0
            for k in range(13, 6, -1):  # desde el arranque del puente hacia el agua, hasta tres filas
                z = z0 + orilla_p * k
                x1, x2 = canto + fuera_p, canto - fuera_p
                y, con_media = piso(x2, z)
                if hechas == 3 or not any("stone_brick_wall" in L.ver(canto, y + j, z) for j in (0, 1, 2)):
                    continue
                if mojado[idx(x1, z)] or L.ver(x1, s(x1, z), z).split("[")[0] not in PASEABLE or not all(L.libre(x1, s(x1, z) + j, z) or "_slab" in L.ver(x1, s(x1, z) + j, z) for j in (1, 2)):
                    continue
                if y + 0.5 * con_media - altura(x1, z) > 2:
                    continue
                for yy in range(s(x1, z), y):
                    L.pon(canto, yy, z, "stone_bricks")
                L.pon(canto, y, z, L.ver(x2, y, z))
                L.pon(canto, y + 1, z, L.ver(x2, y + 1, z) if con_media else "air")
                for j in (2, 3):
                    L.pon(canto, y + j, z, "air")
                SUELO[idx(canto, z)] = y
                hechas += 1
                pasos_puente += 1

# Entrada del laberinto: del césped del parque al sendero, a medio bloque.
for x in (199, 200):
    L.pon(x, 73, -25, "polished_andesite")
    L.pon(x, 74, -25, "polished_andesite_slab[type=bottom]")
    L.pon(x, 75, -25, "air")
    SUELO[idx(x, -25)] = 73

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
senda_ &= D > 44.6
(a, b), (c, d) = idx(NORIA[0] - 14, NORIA[1] - 11), idx(NORIA[0] + 15, NORIA[1] + 8)
senda_[a:c, b:d] = False
nueva = altura_.copy()
for _ in range(6):
    antes_ = nueva.copy()
    for paso_, eje in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
        vecina, es_senda = np.roll(antes_, paso_, eje), np.roll(senda_, paso_, eje)
        salto = vecina - antes_
        nueva = np.where(senda_ & es_senda & (salto > 0.6) & (salto < 2.1), np.maximum(nueva, vecina - 0.5), nueva)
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
print("nivelado:", pasos_puente, "pasos en los puentes |", subidas, "rampas |", zocalos, "zócalos |", int((corte & np.isin(W, [cesped, barro])).sum()), "cortes sin cubrir")
