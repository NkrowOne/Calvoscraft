# Fragmento de ciudad.py: repaso de todos los árboles, con la ciudad ya dibujada.
#
# Un paseo, una plaza o una fachada que se dibuja después de un árbol se lleva por delante parte de la copa. Aquí cada árbol se queda entero o se quita:
# 1. Si le falta el tronco, o está donde no puede haber copa, fuera sus ramas y sus hojas.
# 2. Si la copa choca con una parcela o con el sitio de una escultura, se recoge por ese lado hasta caber: queda redonda, y no cortada como un muro.
# 3. Donde se le quitaron hojas sin que nada ocupe su lugar, se reponen.
# 4. Las ramas solo se ven dentro de la copa: las que asoman por debajo o por los lados pasan a ser hoja, o se quitan.
# 5. Al final no queda ninguna hoja en el aire.
# 6. Ninguno toca los carteles de las lomas ni el globo terráqueo: el que los toque se quita entero, con el tronco, y el suelo se rellena.
azar_desde(990001)

vetado = es_parcela | bajo_arco  # columnas en las que no entra ninguna copa
for x0, z0, x1, z1 in [(cx - 9, cz - 9, cx + 8, cz + 8) for cx, cz, _ in ESCULTURAS] + [(-51, -300, -30, -279)]:  # la última, la Gran Calva
    (a, b), (c, d) = idx(x0, z0), idx(x1, z1)
    vetado[a:c + 1, b:d + 1] = True
sin_reponer = vetado | (D < 45)  # ni aquí se añade hoja alguna: la plaza, los edificios, la noria y delante de los rótulos
for e in meta["edificios"]:
    (a, b), (c, d) = idx(e["x0"], e["z0"]), idx(e["x1"], e["z1"])
    sin_reponer[a:c + 1, b:d + 1] = True
(a, b), (c, d) = idx(NORIA[0] - 18, NORIA[1] - 8), idx(NORIA[0] + 18, NORIA[1] + 8)
sin_reponer[a:c + 1, b:d + 1] = True
for q in meta["neones"]:
    a, b = idx(math.floor(q["x"]), math.floor(q["z"]))
    sin_reponer[a - 4:a + 5, b - 4:b + 5] = True

es_hoja = lambda n: n.split("[")[0].endswith("_leaves")
es_madera = lambda n: n.split("[")[0].endswith(("_log", "_wood")) and "stripped" not in n
junto_ = {(x + i, y + j, z + k) for x, y, z in letreros for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1)}
vivos, muertos, metidos = [], [], []
for pie_, bloques in L.arboles:
    x, y, z = pie_
    if junto_ & bloques.keys():
        metidos.append((pie_, bloques))
        continue
    tronco = sum(es_madera(L.ver(x, y + j, z)) for j in range(4))
    # Con el tronco donde no cabe la copa, el árbol no tiene arreglo.
    (vivos if tronco >= 3 and not (dentro(x, z) and vetado[idx(x, z)]) else muertos).append((pie_, bloques))

recogidas, copas_ = 0, []
for (x, y, z), bloques in vivos:
    hojas_a = {c: m for c, m in bloques.items() if es_hoja(m)}
    if not hojas_a:
        continue
    # Por cada lado, hasta dónde llega la copa y hasta dónde puede llegar.
    factor = {}
    for i, k in CUATRO:
        largo_c = max((c[0] - x) * i + (c[2] - z) * k for c in hojas_a)
        tope_c = next((t for t in range(1, largo_c + 1) if sum(dentro(x + i * t + k * v, z + k * t + i * v) and vetado[idx(x + i * t + k * v, z + k * t + i * v)] for v in (-1, 0, 1)) >= 2), None)
        if tope_c:
            factor[i, k] = (largo_c + 0.5) / (tope_c - 0.5)
    nueva_c = {}
    if factor:
        recogidas += 1
        reserva = next(iter(hojas_a.values()))
        for i in range(-12, 13):
            for k in range(-12, 13):
                oi, ok = round(i * factor.get((1 if i > 0 else -1, 0), 1)), round(k * factor.get((0, 1 if k > 0 else -1), 1))
                for j in {c[1] for c in hojas_a}:
                    if (x + oi, j, z + ok) in hojas_a:
                        nueva_c[x + i, j, z + k] = hojas_a.get((x + i, j, z + k), hojas_a.get((x + oi, j, z + ok), reserva))
    else:
        nueva_c = dict(hojas_a)
    copas_.append((hojas_a, {c: m for c, m in nueva_c.items() if dentro(c[0], c[2]) and not vetado[idx(c[0], c[2])]}))

quedan = set().union(*(n_ for _, n_ in copas_)) | {c for _, bl in vivos for c, m in bl.items() if es_madera(m)}
quitadas = repuestas = 0
for _, bloques in muertos:
    for c, m in bloques.items():
        if c not in quedan and L.ver(*c) == m and (es_hoja(m) or es_madera(m) and c[1] > s(c[0], c[2]) + (0 if vetado[idx(c[0], c[2])] else 1)):
            L.pon(*c, "air")
            quitadas += 1
for _, bloques in metidos:
    for c, m in bloques.items():
        if c not in quedan and L.ver(*c) == m:
            L.pon(*c, "air" if c[1] > s(c[0], c[2]) else "moss_block")
            quitadas += 1
for antes_c, nueva_c in copas_:
    for c, m in antes_c.items():
        if c not in quedan and L.ver(*c) == m:
            L.pon(*c, "air")
            quitadas += 1
for antes_c, nueva_c in copas_:
    for c, m in nueva_c.items():
        if not L.libre(*c) or sin_reponer[idx(c[0], c[2])]:
            continue
        y = s(c[0], c[2])
        if c[1] <= y + (5 if despejo[idx(c[0], c[2])] else 4 if ocupado[idx(c[0], c[2])] else 2):
            continue
        L.pon(*c, m)
        repuestas += 1

# Ramas a la vista. El tronco es la columna del pie, o cuatro si es grueso.
ramas_ = 0
for (x, y, z), bloques in vivos:
    tronco_ = {(x + i, z + k) for i in (0, 1) for k in (0, 1) if all(es_madera(bloques.get((x + i, y + j, z + k), "")) for j in range(3))}
    sueltas_ = sorted((c for c, m in bloques.items() if es_madera(m) and (c[0], c[2]) not in tronco_ and L.ver(*c) == m), key=lambda c: c[1])
    hoja_a = next((m for m in bloques.values() if es_hoja(m)), None)
    for _ in range(4):
        cambia = []
        for c in sueltas_:
            al_lado_ = [L.ver(c[0] + i, c[1] + j, c[2] + k) for i, j, k in ((0, -1, 0), (0, 1, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1))]
            tapan = [es_hoja(m) or es_madera(m) for m in al_lado_]
            if tapan[0] and sum(tapan) >= 5:
                continue
            cambia.append((c, hoja_a if hoja_a and sum(es_hoja(m) for m in al_lado_) >= 2 and c[1] > y + 2 and not sin_reponer[idx(c[0], c[2])] else "air"))
        for c, m in cambia:
            L.pon(*c, m)
            sueltas_.remove(c)
        ramas_ += len(cambia)

# Lo que no toca nada, fuera: hojas sueltas y ramas en el aire.
from scipy import ndimage

nombres = [b.split("[")[0] for b in L.paleta]
hoja_ = plano(lambda b, n: n.endswith("_leaves"))[W]
apoyo_ = plano(lambda b, n: not (n in ("air", "light", "water", "short_grass", "tall_grass", "fern", "vine", "glow_lichen") or n.endswith(("_leaves", "_petals", "chain", "lantern", "_carpet")) or "litter" in n))[W]
cara_ = ndimage.generate_binary_structure(3, 1)
grupo_, n_g = ndimage.label(hoja_, cara_)
sujeto_ = np.zeros(n_g + 1, bool)
sujeto_[np.unique(grupo_[ndimage.binary_dilation(apoyo_, cara_) & hoja_])] = True
al_aire = hoja_ & ~sujeto_[grupo_]
al_aire &= ndimage.sum_labels(np.ones_like(grupo_), grupo_, np.arange(n_g + 1))[grupo_] < 60
W[al_aire] = 0

# Que nadie se quede encerrado: junto a los puentes no quedan pozos, y una copa no cierra la única salida de un balcón o de una ladera.
paso_ = plano(lambda b, n: n in ("air", "cave_air", "light", "short_grass", "tall_grass", "fern", "bush", "vine", "leaf_litter") or n in pz.FLORES or n.endswith("_petals"))[W]
ocupa_ = ~paso_ & ~plano(lambda b, n: n in ("water", "seagrass", "kelp", "kelp_plant"))[W]
j_ = P - Y0
pozo_ = paso_[:, j_] & paso_[:, j_ - 1] & ocupa_[:, j_ - 2] & ocupa_[:, j_ - 3] & (sum(np.roll(ocupa_[:, j_], d, a) for d, a in ((1, 0), (-1, 0), (1, 1), (-1, 1))) >= 3) & (RAD < 219) & ~es_parcela
a_, b_ = np.nonzero(pozo_)
W[a_, j_ - 1, b_], W[a_, j_, b_] = L.id("dirt"), L.id("grass_block")
paso_[a_, j_ - 1, b_] = paso_[a_, j_, b_] = False
ocupa_[a_, j_ - 1, b_] = ocupa_[a_, j_, b_] = True
hoja_ = plano(lambda b, n: n.endswith("_leaves"))[W]
pie_ = np.zeros_like(paso_)
pie_[:, 1:-3] = ocupa_[:, :-4] & paso_[:, 1:-3] & paso_[:, 2:-2]
abiertas_ = 0
cerca_hoja = ndimage.binary_dilation(hoja_, ndimage.generate_binary_structure(3, 2))
for a, j, b in np.argwhere(pie_ & cerca_hoja):
    if not (1 <= a < W.shape[0] - 1 and 1 <= b < W.shape[2] - 1):
        continue
    salidas_ = []
    for i, k in CUATRO:
        salidas_ += [[(a + i, j, b + k), (a + i, j + 1, b + k)], [(a, j + 2, b), (a + i, j + 1, b + k), (a + i, j + 2, b + k)]]
    if any(all(paso_[q] for q in l) for l in salidas_):
        continue
    con_hojas = [[q for q in l if not paso_[q]] for l in salidas_ if all(paso_[q] or hoja_[q] for q in l)]
    if con_hojas:
        for q in min(con_hojas, key=len):
            W[q], paso_[q], hoja_[q], ocupa_[q] = 0, True, False, False
        abiertas_ += 1

# Donde el césped baja un escalón, el canto es musgo y no tierra.
canto_ = plano(lambda b, n: n in ("grass_block", "dirt", "podzol", "coarse_dirt", "rooted_dirt"))[W] & ~es_parcela[:, None, :] & (RAD < 222)[:, None, :]
canto_[:, :AGUA - Y0 + 1] = False
canto_ &= sum(np.roll(paso_, d, a) for d, a in ((1, 0), (-1, 0), (1, 2), (-1, 2))) > 0
W[canto_] = L.id("moss_block")

# Ni en la piedra ni delante de una puerta crece nada.
planta_ = plano(lambda b, n: n in pz.FLORES or n.endswith("_petals") or n in ("short_grass", "tall_grass", "fern", "bush", "large_fern", "leaf_litter", "wildflowers"))
piedra_ = plano(lambda b, n: n in ("smooth_stone", "polished_andesite", "polished_deepslate", "stone_bricks", "smooth_quartz"))
W[:, 1:][planta_[W[:, 1:]] & piedra_[W[:, :-1]]] = 0
for e in meta["entradas"]:
    for t in range(e["ancho"]):
        for n_ in range(1, e["libre"] + 1):
            x, z = e["x"] + (t if e["dz"] else 0) + e["dx"] * n_, e["z"] + (t if e["dx"] else 0) + e["dz"] * n_
            m = L.ver(x, e["y"], z).split("[")[0]
            if m in pz.FLORES or m.endswith("_petals") or m in ("short_grass", "tall_grass", "fern", "bush"):
                L.pon(x, e["y"], z, "air")
alta_ = plano(lambda b, n: "half=upper" in b and not n.endswith("_door"))
for n_ in {b.split("[")[0] for b, q in zip(L.paleta, alta_) if q}:  # la mitad de arriba de una planta alta que ha perdido la de abajo
    W[:, 1:][(alta_ & plano(lambda b, n: n == n_))[W[:, 1:]] & ~plano(lambda b, n: n == n_)[W[:, :-1]]] = 0
print("árboles:", len(vivos), "enteros,", recogidas, "recogidos,", len(muertos), "sin tronco,", len(metidos), "pegados a un cartel", [p for p, _ in metidos], "| hojas quitadas", quitadas, "| repuestas", repuestas, "| sueltas", int(al_aire.sum()), "| ramas a la vista", ramas_, "| pozos", int(pozo_.sum()), "| salidas abiertas", abiertas_, "| cantos de tierra", int(canto_.sum()))
