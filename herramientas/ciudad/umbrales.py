# Fragmento de ciudad.py: los únicos escalones de la ciudad.
#
# Las calles van llanas y las parcelas conservan su altura. En cada entrada, una grada blanca de lado a lado salva la diferencia, siempre
# entre el seto y el bordillo: la calle no se toca. Lo mismo en la plaza del Gran Cerezo y en las puertas de la muralla.
GRADA = "smooth_quartz"


def grada(x, z, y, sube):
    """Un peldaño que sube hacia `sube`, con el canto a la altura del bloque y."""
    losa(x, z, y - 1, "stone")
    L.pon(x, y, z, f"{GRADA}_stairs[facing={md.LADOS[sube]},half=bottom,shape=straight]")


gradas = 0
for filas_, n in UMBRALES:
    d = n - P
    for seto_, bordillo, _ in filas_:
        dentro_ = seto_[0] - bordillo[0], seto_[1] - bordillo[1]
        if not vale[idx(*seto_)] or not vale[idx(*bordillo)]:
            continue
        pegada = camina[idx(*bordillo)]  # junto al paseo de la muralla no hay bordillo: el peldaño va en la fila del seto
        if not pegada and (altura(*seto_) != n or L.ver(seto_[0], n, seto_[1]).split("[")[0] not in PASEABLE):
            losa(*seto_, n, "claro")
        if not pegada and d == 0:
            losa(*bordillo, P, "claro")
        elif d:
            baja, sube = (-dentro_[0], -dentro_[1]), dentro_
            grada(*(seto_ if pegada else bordillo), P + (d > 0), sube if d > 0 else baja)
            if d > 1:
                grada(*seto_, P + 2, sube)
            gradas += 1
# Los huecos que el seto deja en los otros lados, si dan al paseo de la muralla, igual.
for _, x0, z0, lado, g in RECINTOS:
    d = nivel[g] - P
    for t in range(lado):
        for (x, z), (i, k) in (((x0 + t, z0 - 1), (0, 1)), ((x0 - 1, z0 + t), (1, 0)), ((x0 + lado, z0 + t), (-1, 0)), ((x0 + t, z0 + lado), (0, -1))):
            if camina[idx(x - i, z - k)] and not umbral[idx(x, z)] and L.libre(x, nivel[g] + 1, z) and L.libre(x, nivel[g] + 2, z):
                if abs(d) == 1:
                    grada(x, z, P + (d > 0), (i, k) if d > 0 else (-i, -k))
                    gradas += 1
                elif d == 0:
                    losa(x, z, P, "claro")

# Las cuatro puertas de la muralla: dos peldaños, de lado a lado del arco, hasta el camino de fuera.
for ux, uz in CUATRO:
    norte_ = NORTE if uz < 0 else 0
    for w in range(-5, 5):
        for r in range(216, 226):
            x, z = (w, (r if uz > 0 else -r - 1 - norte_)) if uz else ((r if ux > 0 else -r - 1), w)
            if mojado[idx(x, z)]:
                continue
            canto = w in (-5, 4)
            if r < 220:
                if not RONDA[idx(x, z)]:
                    losa(x, z, P, "borde" if canto else "cuarzo" if w in (-1, 0) else "claro")
            elif r < 222:
                grada(x, z, P - (r - 220), (-ux, -uz))
            else:
                losa(x, z, P - 2, "borde" if canto else "cuarzo" if w in (-1, 0) else "claro")
print("umbrales:", gradas, "peldaños en las entradas")
