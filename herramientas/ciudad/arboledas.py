# Fragmento de ciudad.py: repaso de todos los árboles, con la ciudad ya dibujada.
#
# Un paseo, una plaza o una fachada que se dibuja después de un árbol se lleva por delante parte de la copa. Aquí cada árbol se queda entero o se quita:
# 1. Si le falta el tronco, o está donde no puede haber copa, fuera sus ramas y sus hojas.
# 2. Si la copa choca con una parcela o con el sitio de una escultura, se recoge por ese lado hasta caber: queda redonda, y no cortada como un muro.
# 3. Donde se le quitaron hojas sin que nada ocupe su lugar, se reponen.
# 4. Al final no queda ninguna hoja en el aire.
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
vivos, muertos = [], []
for pie_, bloques in L.arboles:
    x, y, z = pie_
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
print("árboles:", len(vivos), "enteros,", recogidas, "recogidos,", len(muertos), "sin tronco | hojas quitadas", quitadas, "| repuestas", repuestas, "| sueltas", int(al_aire.sum()))
