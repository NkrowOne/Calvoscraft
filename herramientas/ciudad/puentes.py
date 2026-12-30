# Fragmento de ciudad.py: el aspecto de los puentes. Lo que se pisa, su altura y sus entradas ya están hechos; aquí se les da la forma.
#
# Todos son de la misma familia: cara blanca, ojo en arco con el borde oscuro, barandilla entre pilares con farol, luz bajo el arco y flores por fuera.
# Los cambios de altura de la barandilla coinciden siempre con un pilar.
meta["puentes"] = []  # lo que ocupa cada uno, para que Retoques.java no deje ninguno a medias
BLANCO, CARA, OSCURO = "smooth_quartz", "quartz_bricks", "polished_deepslate"
RUMBO_P = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}


def pieza(q, m, rumbo):
    """El bloque de material m que llena esos cuartos (abajo izquierda, abajo derecha, arriba izquierda, arriba derecha), vistos de frente a lo largo de u."""
    if sum(q) >= 3:
        if all(q):
            return None
        i = q.index(False)
        return f"{m}_stairs[facing={rumbo(-1 if i % 2 else 1, 0)},half={'top' if i < 2 else 'bottom'},shape=straight]"
    if sum(q) == 2 and q[0] == q[1]:
        return f"{m}_slab[type={'bottom' if q[0] else 'top'}]"
    if sum(q) == 2:
        return f"{m}_stairs[facing={rumbo(-1 if q[2] else 1, 0)},half=top,shape=straight]"
    return "air"


def puente(celda, us, va, vb, pie=None, arriba=0, flores=True):
    """celda(u, v): u, a lo largo del paso; v, a lo ancho, de va a vb, que son los dos cantos. pie(u, v): dibujo del suelo. arriba: lo que sube el arco blanco de encima, o 0 si no lleva."""
    rumbo = lambda i, k: RUMBO_P[tuple(b - a for a, b in zip(celda(0, 0), celda(i, k)))]
    en = lambda u, y, v: L.ver(celda(u, v)[0], y, celda(u, v)[1])
    pon_ = lambda u, y, v, b: L.pon(celda(u, v)[0], y, celda(u, v)[1], b)
    eje_v = (va + vb) // 2
    esquinas = celda(us[0] - 1, va - 1), celda(us[-1] + 1, vb + 1)
    meta["puentes"].append([min(q[0] for q in esquinas), min(q[1] for q in esquinas), max(q[0] for q in esquinas), max(q[1] for q in esquinas)])
    agua_u = [u for u in us if en(u, AGUA, eje_v) == "water"]
    centro, medio_a = (agua_u[0] + agua_u[-1] + 1) / 2, len(agua_u) / 2
    suelo_ = {u: piso(*celda(u, eje_v)) for u in us}
    alto = max(y for y, _ in suelo_.values())

    # El ojo: medio punto igual a todo lo ancho, redondeado de medio en medio bloque.
    flecha = alto - 0.5 - AGUA - 1
    vacio = lambda p, y: y >= AGUA + 1 and ((p - centro) / medio_a) ** 2 + ((y - AGUA - 1) / flecha) ** 2 < 1
    hueco = set()
    for u in agua_u:
        for y in range(AGUA + 1, suelo_[u][0]):
            cuartos = [not vacio(u + i, y + j) for j in (0.25, 0.75) for i in (0.25, 0.75)]
            for v in range(va, vb + 1):
                pon_(u, y, v, pieza(cuartos, "polished_deepslate" if va < v < vb else "smooth_quartz", rumbo) or (OSCURO if va < v < vb else CARA))
            if not all(cuartos):
                hueco.add((u, y))
    for u in {math.floor(centro - 0.5), math.ceil(centro - 0.5)}:
        for v in (va + 1, vb - 1) if vb - va < 6 else (va + 1, eje_v, vb - 1):
            pon_(u, alto - 1, v, "ochre_froglight[axis=y]")

    # En las orillas el puente se apoya en un estribo macizo: debajo no quedan huecos donde meterse.
    for u in us:
        if u not in agua_u:
            for v in range(va, vb + 1):
                for y in range(AGUA + 1, suelo_[u][0]):
                    if en(u, y, v).split("[")[0] in ("air", "cave_air", "short_grass", "fern", "bush", *pz.FLORES):
                        pon_(u, y, v, "stone_bricks" if va < v < vb else CARA)

    # El pretil de cada lado va por trozos: se abre donde cruzan los paseos de la orilla.
    trozos = []
    con_pretil = {v: [u for u in us if any("stone_brick_wall" in en(u, suelo_[u][0] + j, v) for j in (0, 1, 2))] for v in (va, vb)}
    for v, fuera_v in ((va, -1), (vb, 1)):
        for u in us:
            # El del norte y el del sur de la plaza solo lo tenían en un lado.
            if u in (con_pretil[v] or con_pretil[va + vb - v]):
                if trozos and trozos[-1][0] == v and trozos[-1][2][-1] == u - 1:
                    trozos[-1][2].append(u)
                else:
                    trozos.append((v, fuera_v, [u]))
    for v, fuera_v, pretil in trozos:
        con_arco = arriba and pretil[0] <= centro <= pretil[-1]
        base = {u: suelo_[u][0] for u in pretil}
        for u in pretil:
            for y in range(base[u] + 1, base[u] + 6):
                if en(u, y, v).split("[")[0] in ("stone_brick_wall", "lantern"):
                    pon_(u, y, v, "air")
            for y in range(AGUA + 1, base[u] + 1):
                if (u, y) in hueco or en(u, y, v) in ("dirt", "stone", "grass_block"):
                    continue
                if y > AGUA + 1 or u in agua_u:
                    aro = any((u + i, y + j) in hueco for i, j in ((-1, 0), (1, 0), (0, -1)))
                    pon_(u, y, v, BLANCO if y == base[u] or aro and u in agua_u else CARA)
        # Un pilar en cada punta y en cada cambio de altura; entre dos, la barandilla va a nivel.
        pilares = {u: base[u] for i, u in enumerate(pretil) if i in (0, len(pretil) - 1) or u + 1 not in base or u - 1 not in base}
        for u in pretil:
            for w in (u - 1, u + 1):
                if w in base and base[w] > base[u]:
                    pilares[u] = base[w]
        for u in pretil:
            if u in pilares:
                y1 = pilares[u] + 1
                for y in range(base[u] + 1, y1 + 1):
                    pon_(u, y, v, "quartz_pillar[axis=y]")
                pon_(u, y1 + 1, v, "chiseled_quartz_block" if not con_arco else "smooth_quartz_slab[type=bottom]")
                if not con_arco:
                    pon_(u, y1 + 2, v, "lantern[hanging=false]")
            else:
                pon_(u, base[u] + 1, v, "iron_bars")
                pon_(u, base[u] + 2, v, "smooth_quartz_slab[type=bottom]")
        # Cornisa a lo largo de la cara, con jardineras a los dos lados de la clave.
        for u in pretil:
            q = abs(u + 0.5 - centro)
            if en(u, base[u], v + fuera_v) in ("air", "cave_air") and u not in (pretil[0], pretil[-1]):
                pon_(u, base[u], v + fuera_v, "smooth_quartz_slab[type=top]")
                if flores and 1 <= q < 3 and u not in pilares:
                    pon_(u, base[u] + 1, v + fuera_v, ("flowering_azalea_leaves" if int(q * 2) % 4 < 3 else "azalea_leaves") + HOJA)
        if con_arco:
            # Un arco blanco por cada lado, del que cuelga el paso.
            largo_a = (pretil[-1] + 1 - pretil[0]) / 2
            c_a = (pretil[-1] + 1 + pretil[0]) / 2
            curva = lambda p: base[pretil[0]] + 1 + arriba * (1 - (abs(p - c_a) / largo_a) ** 2.2)
            for u in pretil:
                for y in range(base[u] + 1, base[u] + 12):
                    def lleno(p, h):
                        q = abs(p - c_a) / largo_a
                        return curva(p) - 1.5 * math.hypot(1, arriba * 2.2 / largo_a * q ** 1.2) <= h <= curva(p)
                    cu = [lleno(u + i, y + j) for j in (0.25, 0.75) for i in (0.25, 0.75)]
                    if any(cu):
                        m = pieza(cu, "smooth_quartz", rumbo) or BLANCO
                        if m != "air":
                            pon_(u, y, v, m)
                techo_a = next((y for y in range(base[u] + 3, base[u] + 12) if en(u, y, v).startswith("smooth_quartz")), None)
                if techo_a and u not in pilares and int(abs(u + 0.5 - c_a)) % 2 == 1 and abs(u + 0.5 - c_a) < largo_a - 3:
                    for y in range(base[u] + 3, techo_a):
                        pon_(u, y, v, "iron_chain[axis=y]")
    if arriba:
        for u in (math.floor(centro - 0.5) - 2, math.ceil(centro - 0.5) + 2):
            y = next(y for y in range(alto + 12, alto, -1) if en(u, y, va).startswith("smooth_quartz"))
            for v in range(va + 1, vb):
                pon_(u, y, v, BLANCO)
            for v in (va + 2, vb - 2):
                pon_(u, y - 1, v, "lantern[hanging=true]")
    if pie:
        for u in us:
            y, media_ = suelo_[u]
            for v in range(va + 1, vb):
                m = pie(u, v)
                if m and L.ver(celda(u, v)[0], y, celda(u, v)[1]).split("[")[0] in PASEABLE:
                    pon_(u, y, v, LOSA.get(m, m))
                    if media_:
                        pon_(u, y + 1, v, f"{MEDIA.get(m, m)}_slab[type=bottom]")
    return next((q for _, _, q in trozos if arriba and q[0] <= centro <= q[-1]), None)


tablero = lambda va, vb: lambda u, v: "borde" if v in (va + 1, vb - 1) else "medio" if u % 4 == 0 else "claro"
# Todos bajos y llanos, para que se vea el río de punta a punta. Solo llevan arco los dos de los extremos, a 280 bloques uno del otro.
bajo_arco = np.zeros_like(mojado)
for xc in (-140, -120, -66, 66, 120, 140):
    ancho_p, z0 = (4, 0) if abs(xc) == 66 else (3, int(math.floor(float(zrio[idx(xc, 0)]))))
    zs = range(-8, 8) if ancho_p == 4 else range(z0 - 12, z0 + 13)
    arco = puente(lambda u, v, xc=xc: (xc + v, u), zs, -ancho_p, ancho_p - 1, (lambda u, v: calle_tiendas(abs(v + 0.5), u)) if ancho_p == 4 else tablero(-3, 2), arriba=6.5 if abs(xc) == 140 else 0)
    if arco:
        (a, b), (c, d) = idx(xc - ancho_p - 1, arco[0]), idx(xc + ancho_p, arco[-1])
        bajo_arco[a:c + 1, b:d + 1] = True

# Los cuatro de la plaza, algo más pequeños: el del norte y el del sur, y los dos pares que siguen la acera del río.
for sz in (-1, 1):
    puente(lambda u, v, sz=sz: (v, u if sz > 0 else -u - 1), range(28, 39), -4, 3, tablero(-4, 3))
for sx in (-1, 1):
    for va in (8, -16):
        puente(lambda u, v, sx=sx: (u if sx > 0 else -u - 1, v), range(26, 37), va, va + 7, tablero(va, va + 7))

# --- Puente del lago: arcos entre pilas, con la misma cara y la misma barandilla -----------------------------------------------------
lago_z = [z for z in range(44, 80) if L.ver(-6, P + 1, z).split("[")[0] in ("stone_brick_wall", "lantern") and L.ver(-6, P, z) == "stone_bricks"]
meta["puentes"].append([-7, lago_z[0] - 1, 6, lago_z[-1] + 1])
pila = {z for z in lago_z if z % 9 < 2} | {lago_z[0], lago_z[-1]}
rumbo_z = lambda i, k: RUMBO_P[k, i]
for z in lago_z:
    if z in pila:
        for x in (-6, 5):
            for y in range(63, P):
                L.pon(x, y, z, CARA if y > AGUA else "stone_bricks")
        continue
    z0 = max(q for q in pila if q < z) + 1
    z1 = min(q for q in pila if q > z)
    vacio = lambda p, h: ((p - (z0 + z1) / 2) / ((z1 - z0) / 2)) ** 2 + ((h - AGUA - 1) / 1.6) ** 2 < 1
    for y in (AGUA + 1, AGUA + 2):
        cu = [not vacio(z + i, y + j) for j in (0.25, 0.75) for i in (0.25, 0.75)]
        for x in range(-6, 6):
            L.pon(x, y, z, pieza(cu, "smooth_quartz" if x in (-6, 5) else "polished_deepslate", rumbo_z) or (CARA if x in (-6, 5) else OSCURO))
for x, fx in ((-6, -7), (5, 6)):
    for z in lago_z:
        L.pon(x, P, z, BLANCO)
        L.pon(x, P + 3, z, "air")
        if z in pila:
            L.pon(x, P + 1, z, "quartz_pillar[axis=y]")
            L.pon(x, P + 2, z, "chiseled_quartz_block")
            L.pon(x, P + 3, z, "lantern[hanging=false]")
        else:
            L.pon(x, P + 1, z, "iron_bars")
            L.pon(x, P + 2, z, "smooth_quartz_slab[type=bottom]")
        if L.libre(fx, P, z):
            L.pon(fx, P, z, "smooth_quartz_slab[type=top]")
            if z not in pila and z % 9 in (4, 5, 6):
                L.pon(fx, P + 1, z, ("azalea_leaves" if z % 9 == 5 else "flowering_azalea_leaves") + HOJA)

# --- Calles de tiendas: ya no hay asfalto. En el eje, macizos de flores a ras de suelo, que no estorban a quien pasa ----------------------
azar_desde(870001)
for sx in (-1, 1):
    # Entre portal y portal: delante de cada puerta el paso queda libre.
    portales_ = {z + i for e in meta["entradas"] if e["dx"] and abs(e["x"] + 0.5) < 90 and (e["x"] > 0) == (sx > 0) for z in range(e["z"], e["z"] + e["ancho"]) for i in (-1, 0, 1)}
    for tramo in ((13, 22), (28, 37), (43, 52)):
        for sz in (-1, 1):
            libres_ = [z for z in range(tramo[0], tramo[1] + 1) if (z if sz > 0 else -z - 1) not in portales_]
            grupos_ = []
            for z in libres_:
                if grupos_ and grupos_[-1][-1] == z - 1:
                    grupos_[-1].append(z)
                else:
                    grupos_.append([z])
            mayor = max(grupos_, key=len, default=[])
            if len(mayor) < 4:
                continue
            z0, z1 = mayor[0], mayor[-1]
            color_m = [pz.FLORES[(z0 + sx + sz) % 7], pz.FLORES[(z0 + sx + sz + 3) % 7], "oxeye_daisy"]
            for z in range(z0, z1 + 1):
                for x in (65, 66):
                    xx, zz = x if sx > 0 else -x - 1, z if sz > 0 else -z - 1
                    y = s(xx, zz)
                    if L.ver(xx, y, zz) != "smooth_quartz" or not L.libre(xx, y + 1, zz) or altura(xx, zz) != altura(xx, zz + sz) or altura(xx, zz) != altura(xx, zz - sz):
                        continue
                    if z in (z0, z1):
                        L.pon(xx, y, zz, "polished_deepslate")
                        continue
                    L.pon(xx, y, zz, "grass_block")
                    L.pon(xx, y + 1, zz, rng.choice(color_m))

# --- El murete de la plaza ----------------------------------------------------------------------------------------------------------
# En las curvas va en diagonal y sus piezas solo se tocaban por la esquina: parecían piedras sueltas. Con una más por dentro, el murete es seguido.
murete = {(x, z) for x in range(-32, 32) for z in range(-32, 32) if 29.5 < math.hypot(x + 0.5, z + 0.5) <= 30.5 and L.ver(x, P + 1, z) == "stone_brick_wall"}
for x, z in sorted(murete):
    for dx, dz in ((1, 1), (1, -1)):
        if (x + dx, z + dz) in murete and not {(x + dx, z), (x, z + dz)} & murete:
            nx, nz = min((x + dx, z), (x, z + dz), key=lambda q: math.hypot(q[0] + 0.5, q[1] + 0.5))
            if L.ver(nx, P + 1, nz) == "air" and L.ver(nx, P, nz) not in ("air", "water", "sea_lantern"):
                L.pon(nx, P + 1, nz, "stone_brick_wall")
