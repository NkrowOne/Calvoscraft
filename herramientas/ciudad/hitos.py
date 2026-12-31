# Fragmento de ciudad.py: un hito alto en cada barrio de parcelas, siempre en un jardín común.
#
# Noreste: la Torre del Reloj. Sureste: el molino, en el prado de los animales. Sur: una torre de viviendas con jardín. Suroeste: el gran roble, con mirador.
# Todos quedan a 9 bloques o más de cualquier parcela.
from lienzo import girar_estado
azar_desde(810500)
LOSA_H = [("smooth_stone", 5), ("polished_andesite", 4), ("stone_bricks", 2)]
FLORES_H = ["oxeye_daisy", "allium", "azure_bluet", "cornflower", "white_tulip", "short_grass", "short_grass", "fern"]


def solar_hito(cx, cz, r_plaza, paso=1):
    """Allana el jardín y lo cruza con dos sendas, de boca a boca, que se abren en una plazoleta redonda."""
    llano(cx - 14, cz - 14, cx + 14, cz + 14, P)
    for x in range(-16, 17):
        for z in range(-16, 17):
            senda_ = min(abs(x), abs(z)) <= paso and max(abs(x), abs(z)) <= 14
            q = math.hypot(x, z)
            if q <= r_plaza or senda_:
                pinta(cx + x, cz + z, P, "stone_bricks" if r_plaza - 1 < q <= r_plaza and not senda_ else pz.mezcla(rng, LOSA_H))
            elif max(abs(x), abs(z)) <= 13 and rng.random() < 0.22:
                L.si_libre(cx + x, P + 1, cz + z, rng.choice(FLORES_H))


# --- Torre de viviendas ------------------------------------------------------------------------------------------------
def torre_jardin(cx, cz):
    solar_hito(cx, cz, 0)
    w, x0, z0 = 15, cx - 7, cz - 7
    for x in range(-9, 10):
        for z in range(-9, 10):
            pinta(cx + x, cz + z, P, pz.mezcla(rng, LOSA_H))
            L.pon(cx + x, P + 1, cz + z, "air")
    pisos = 10
    alto = md.diseno(L, x0, z0, w, w, P, pisos, "ola", rng, cara=1, acento="green", verde=0.85)
    for atras in (False, True):
        puertas(md.en_marco(L, x0, z0, w, w, P, 1, atras), w, "TORRE JARDÍN", atras, "green", False)
    interiores.amueblar(md.en_marco(L, x0, z0, w, w, 0, 1), "TORRE JARDÍN", w, w, P, pisos, rng, meta["neones"])
    for p in range(pisos):  # luz en cada planta: de noche se ven las ventanas encendidas
        y = P + 3 if p == 0 else P + 7 + (p - 1) * 4
        for i in range(-6, 7, 4):
            for k in range(-6, 7, 4):
                L.si_libre(cx + i, y, cz + k, "light[level=15]")
    # Un árbol en una esquina de cada dos plantas, que asoma por encima de la barandilla.
    for p in range(1, pisos):
        y = P + 5 + (p - 1) * 4
        sx, sz = ((1, 1), (-1, 1), (-1, -1), (1, -1))[p % 4]
        for t in range(8, 2, -1):
            x, z = cx + sx * t, cz + sz * t
            if L.ver(x, y, z).startswith("white_concrete"):
                L.pon(x, y + 1, z, "oak_log[axis=y]")
                L.pon(x, y + 2, z, "oak_log[axis=y]")
                for i in (-1, 0, 1):
                    for k in (-1, 0, 1):
                        for j in (2, 3):
                            if abs(i) + abs(k) + (j == 3) < 3:
                                L.si_libre(x + i, y + j, z + k, pz.mezcla(rng, HOJAS_H) + "[persistent=true]")
                break
        for i, k in ((0, 7), (0, -7), (7, 0), (-7, 0)):
            L.si_libre(cx + i, y + 3, cz + k, "light[level=12]")
    for sx in (-1, 1):
        for sz in (-1, 1):
            pz.arbol(L, cx + 12 * sx, P + 1, cz + 12 * sz, "florido", 5, 2.2, rng)
            md.farola(L, cx + 3 * sx + (sx < 0), P + 1, cz + 11 * sz)
    meta["edificios"].append({"n": "TORRE JARDÍN", "x0": x0, "z0": z0, "x1": x0 + w - 1, "z1": z0 + w - 1, "y0": P, "y1": alto})


HOJAS_H = [("oak_leaves", 3), ("azalea_leaves", 2), ("flowering_azalea_leaves", 2)]
torre_jardin(80, 200)


# --- Gran roble con mirador --------------------------------------------------------------------------------------------
def gran_roble(cx, cz):
    solar_hito(cx, cz, 9)
    y0 = P + 1
    tronco_, luces_ = "oak_wood[axis=y]", []
    for j in range(-3, 27):
        r = 2.1 + 1.5 * math.exp(-max(j, 0) / 2.5) - max(0, j - 14) * 0.05
        for i in range(-5, 6):
            for k in range(-5, 6):
                g = math.atan2(k, i)
                if math.hypot(i, k) <= r + (0.5 * math.cos(5 * g) if j < 3 else 0.18 * math.cos(4 * g + j * 0.35)):
                    L.pon(cx + i, y0 + j, cz + k, tronco_)
    # Escalera de medio en medio bloque, que da una vuelta al tronco, y la tarima a la que lleva.
    N = 28
    for i in range(-9, 10):
        for k in range(-9, 10):
            q, n = math.hypot(i, k), int((math.atan2(k, i) + math.pi) / math.tau * N) % N
            x, z = cx + i, cz + k
            if 2.6 < q <= 6.2 and L.libre(x, y0 + 13, z):
                sup = (n + 1) / 2
                y = y0 + math.ceil(sup) - 1
                L.pon(x, y, z, f"spruce_slab[type={'top' if sup == int(sup) else 'bottom'}]")
                if q > 5.3:
                    L.pon(x, y + 1, z, "spruce_fence")
                    if n % 7 == 3 and q <= 5.9:
                        L.pon(x, y + 2, z, "lantern[hanging=false]")
            if q <= 8.4 and L.libre(x, y0 + 13, z) and n < 18:
                L.pon(x, y0 + 13, z, "spruce_planks" if q <= 7.5 else "stripped_oak_wood[axis=x]" if abs(k) > abs(i) else "stripped_oak_wood[axis=z]")
                if q > 7.5 or n == 17 or n == 0 and q > 6.2:
                    L.pon(x, y0 + 14, z, "spruce_fence")
                    if q > 7.5 and n % 6 == 2 and q <= 8.0:
                        L.pon(x, y0 + 15, z, "lantern[hanging=false]")
    # Tornapuntas: salen del tronco y sostienen la tarima por debajo.
    for a in range(5):
        g = (a + 0.5) * math.tau * 18 / 28 / 5 - math.pi
        for t in range(9):
            q = t / 8
            L.si_libre(cx + round(math.cos(g) * (2.4 + 4.4 * q)), y0 + 8 + round(4 * q), cz + round(math.sin(g) * (2.4 + 4.4 * q)), "stripped_oak_wood[axis=y]")
    puntas = []
    for a in range(11):
        g = a * math.tau / 11 * 1.0 + rng.uniform(-0.18, 0.18)
        bajo_, l = a % 2 == 0, rng.uniform(9, 10.2) if a % 2 == 0 else rng.uniform(5.8, 7.2)
        h0, h1 = (18, 22 + rng.uniform(-1, 1.5)) if bajo_ else (22, 28 + rng.uniform(-1, 2))
        for t in range(41):
            q = t / 40
            x, y, z = cx + math.cos(g) * l * q, y0 + h0 + (h1 - h0) * q**1.5, cz + math.sin(g) * l * q
            grosor = 1.25 - q * 0.75
            for i in (-1, 0, 1):
                for j in (-1, 0, 1):
                    for k in (-1, 0, 1):
                        if i * i + j * j + k * k <= grosor * grosor:
                            L.pon(round(x) + i, round(y) + j, round(z) + k, tronco_)
        puntas.append((round(x), round(y), round(z), 5.2 if bajo_ else 5.4))
    puntas.append((cx, y0 + 31, cz, 6.8))
    hojas = lambda: pz.mezcla(rng, [("oak_leaves", 7), ("azalea_leaves", 2), ("flowering_azalea_leaves", 1)]) + "[persistent=true]"
    for x, y, z, r in puntas:
        pz.copa(L, x, y + 1, z, r, r * 0.68, r, hojas, rng, 0.06)
    # Faroles colgados de la copa: iluminan la tarima y el jardín.
    for a in range(16):
        g = (a + 0.3) * math.tau / 16
        r = 5 if a % 4 == 1 else 8 if a % 4 == 3 else 11
        x, z = cx + round(math.cos(g) * r), cz + round(math.sin(g) * r)
        techo = next((y for y in range(y0 + 17, y0 + 34) if L.ver(x, y, z).split("[")[0].endswith(("_leaves", "_wood"))), None)
        if techo:
            largo = 2 if r == 5 else 2 + a % 3
            for j in range(1, largo):
                L.pon(x, techo - j, z, "iron_chain[axis=y]")
            L.pon(x, techo - largo, z, "lantern[hanging=true]")
    for x, y, z, r in puntas:
        for i, k in ((0, 0), (3, 0), (-3, 0), (0, 3), (0, -3)):
            L.si_libre(x + i, y - 4, z + k, "light[level=13]")
            L.si_libre(x + i * 2, y + 1, z + k * 2, "light[level=11]")
    for a in range(12):  # al pie, para que de noche se vea el tronco
        g = a * math.tau / 12
        for y, r in ((2, 9), (7, 9), (17, 9), (20, 13), (27, 13)):
            L.si_libre(cx + round(math.cos(g) * r), y0 + y, cz + round(math.sin(g) * r), "light[level=15]")
    for g in (0.25, 0.75, 1.25, 1.75):
        x, z = cx + round(math.cos(g * math.pi) * 11), cz + round(math.sin(g * math.pi) * 11)
        md.farola(L, x, P + 1, z)


gran_roble(-120, 160)


# --- Torre del Reloj ---------------------------------------------------------------------------------------------------
def torre_reloj(cx, cz):
    """Gótica, de arenisca y pizarra: bajo de arcos por el que se pasa, fuste de ventanas altas, las cuatro esferas, campanario con balcón, buhardillas y aguja."""
    solar_hito(cx, cz, 11)
    y0, LISA, TALLA, GRECA, TEJA = P + 1, "smooth_sandstone", "cut_sandstone", "chiseled_sandstone", "deepslate_tiles"
    BLANCA, CRISTAL, LUZ, ORO_ = "smooth_quartz", "gray_stained_glass_pane", "ochre_froglight[axis=y]", "gold_block"
    VARA = "waxed_lightning_rod[facing=up,powered=false,waterlogged=false]"

    def esc(b, mira, media="bottom"):
        return f"{b}_stairs[facing={mira},half={media},shape=straight]"

    def cara(t, j, r, b):
        """El mismo bloque en las cuatro caras: `t` a lo ancho, `r` hacia fuera; se escribe como si la cara diera al sur."""
        for k in range(4):
            x, z = t, r
            for _ in range(k):
                x, z = -z, x
            L.pon(cx + x, y0 + j, cz + z, girar_estado(b, k))

    def par(t, j, r, b, b2=None):
        cara(t, j, r, b)
        cara(-t, j, r, b2 or b)

    def lleno(r, j, b, hueco=-1):
        for i in range(-r, r + 1):
            for k in range(-r, r + 1):
                if max(abs(i), abs(k)) > hueco:
                    L.pon(cx + i, y0 + j, cz + k, b)

    def aro(r, j, b):
        for t in range(-r, r + 1):
            cara(t, j, r, b)

    def pinaculo(t, j, r, alto=2):
        for n, b in enumerate([BLANCA] * alto + ["deepslate_tiles", "deepslate_tile_wall", VARA]):
            par(t, j + n, r, b)

    fuera, dentro_ = "south", "north"  # en la cara sur
    # Bajo: cuatro pilares con contrafuertes y arcos apuntados.
    for j in range(11):
        paso = 2 if j < 7 else 1 if j == 7 else 0 if j == 8 else -1
        for i in range(-6, 7):
            for k in range(-6, 7):
                m, n = max(abs(i), abs(k)), min(abs(i), abs(k))
                L.pon(cx + i, y0 + j, cz + k, "air" if m < 4 or n <= paso else "stone_bricks" if j < 2 else BLANCA if n == 3 and m == 6 and j < 7 else LISA)
    for r in (4, 5, 6):
        b = BLANCA if r == 6 else LISA
        par(2, 6, r, esc(b, "east", "top"), esc(b, "west", "top"))
        par(1, 7, r, esc(b, "east", "top"), esc(b, "west", "top"))
    par(2, 7, 6, BLANCA)
    par(1, 8, 6, BLANCA)
    cara(0, 8, 6, "air")
    for t in (4, 5):
        for j in range(8):
            par(t, j, 7, "stone_bricks" if j < 2 else LISA if j < 7 else esc(LISA, dentro_))
        par(t, 0, 8, esc("stone_brick", dentro_))
    cara(0, 9, 7, GRECA)
    par(3, 9, 7, "lantern[hanging=true]")
    for j, r in ((9, 3), (8, 3), (9, 2)):  # nervios de la bóveda
        for i in (-r, r):
            for k in (-r, r):
                L.pon(cx + i, y0 + j, cz + k, TALLA if j == 9 else "sandstone_wall")
    aro(7, 10, esc(BLANCA, dentro_, "top"))
    lleno(7, 11, BLANCA)
    for t in range(-6, 7):
        cara(t, 12, 7, "sandstone_wall")
    pinaculo(7, 12, 7, 1)
    L.pon(cx, y0 + 10, cz, "iron_chain[axis=y]")
    L.pon(cx, y0 + 9, cz, "iron_chain[axis=y]")
    L.pon(cx, y0 + 8, cz, "lantern[hanging=true]")
    # Fuste: dos tramos de tres ventanas cada uno, con torrecillas en las esquinas.
    for j in range(12, 33):
        lleno(5, j, "air")
        for t in range(-5, 6):
            cara(t, j, 5, LISA if abs(t) > 3 else "air")
            if abs(t) < 5:
                cara(t, j, 4, TALLA)
        for t in (4, 5):
            par(t, j, 6, LISA)
    for b in (12, 22):
        for t in range(-3, 4):
            cara(t, b, 5, GRECA)
            cara(t, b + 1, 5, esc(BLANCA, dentro_))
            cara(t, b + 8, 5, esc(BLANCA, dentro_, "top"))
            cara(t, b + 9, 5, LISA)
            for j in range(b + 2, b + 8):
                cara(t, j, 5, "sandstone_wall") if t % 2 else cara(t, j, 4, CRISTAL if j < b + 7 else LISA)
        for t in (4, 5):
            par(t, b, 6, GRECA)
            par(t, b + 9, 6, GRECA)
    # Cuerpo del reloj: la esfera, metida un bloque en su marco.
    lleno(5, 32, LISA, 3)
    aro(6, 32, esc(BLANCA, dentro_, "top"))
    lleno(6, 33, "spruce_planks")
    aro(6, 33, GRECA)
    aro(7, 33, esc(BLANCA, dentro_, "top"))
    jc = 41
    for j in range(34, 49):
        lleno(5, j, "air")
        for t in range(-7, 8):
            if abs(t) < 7:
                q = math.hypot(t, j - jc)
                cara(t, j, 6, LISA if q > 7.1 else ORO_ if q > 6.9 else GRECA if q > 5.5 else (ORO_ if t == 0 or j == jc else "polished_blackstone") if q > 4.6 else LUZ)
            if abs(t) > 5:
                cara(t, j, 7, BLANCA if abs(t) == 6 and 34 < j < 48 else LISA)
            elif j in (34, 48):
                cara(t, j, 7, GRECA)
            elif j in (35, 47):
                cara(t, j, 7, esc(BLANCA, dentro_, "bottom" if j == 35 else "top"))
    aro(8, 49, esc(BLANCA, dentro_, "top"))
    lleno(7, 49, BLANCA)
    # Campanario, con un balcón alrededor.
    for t in range(-6, 7):
        cara(t, 50, 7, BLANCA if t % 3 == 0 else "sandstone_wall")
    for t in (-3, 3):
        cara(t, 51, 7, "lantern[hanging=false]")
    pinaculo(7, 50, 7, 3)
    for j in range(50, 59):
        for i in (-5, -4, 4, 5):
            for k in (-5, -4, 4, 5):
                L.pon(cx + i, y0 + j, cz + k, TALLA if abs(i) == abs(k) == 4 else LISA)
        for t in range(-3, 4):
            par(2, j, 5, "sandstone_wall")
    par(3, 55, 5, esc(BLANCA, "east", "top"), esc(BLANCA, "west", "top"))
    par(1, 56, 5, esc(BLANCA, "east", "top"), esc(BLANCA, "west", "top"))
    for t in range(-3, 4):
        if abs(t) > 1:
            cara(t, 56, 5, LISA)
        cara(t, 57, 5, GRECA if t % 2 == 0 else LISA)
    lleno(5, 58, LISA)
    aro(6, 58, esc(BLANCA, dentro_, "top"))
    for r, j, b in ((0, 57, "iron_chain[axis=y]"), (0, 56, "waxed_cut_copper"), (1, 55, "waxed_copper_block"), (1, 54, "waxed_copper_block"), (1, 53, "waxed_cut_copper")):
        lleno(r, j, b)
    for t in (-1, 0, 1):
        cara(t, 53, 2, "waxed_cut_copper_slab[type=bottom]")
    L.pon(cx, y0 + 52, cz, "waxed_lightning_rod[facing=down,powered=false,waterlogged=false]")
    for i in (-3, 3):
        for k in (-3, 3):
            L.pon(cx + i, y0 + 57, cz + k, "lantern[hanging=true]")
    # Tejado de pizarra, el doble de alto que de ancho, con una buhardilla en cada cara; encima, el farol y la aguja.
    aro(7, 59, "deepslate_tile_slab[type=bottom]")
    for n, r in enumerate((6, 5, 4, 3)):
        lleno(r, 59 + 2 * n, TEJA)
        lleno(r - 1, 60 + 2 * n, TEJA)
        aro(r, 60 + 2 * n, esc("deepslate_tile", dentro_))
    for r in (5, 6):
        for j in (60, 61):
            par(1, j, r, LISA)
            cara(0, j, r, LUZ if r == 5 else "yellow_stained_glass_pane")
        cara(0, 62, r, LISA)
    for r in (4, 5, 6, 7):
        par(1, 62, r, esc("deepslate_tile", "west"), esc("deepslate_tile", "east"))
        par(2, 61, r, esc("deepslate_tile", "west"), esc("deepslate_tile", "east")) if r > 5 else None
        cara(0, 63, r, "deepslate_tile_slab[type=bottom]")
    cara(0, 62, 7, ORO_)
    pinaculo(6, 60, 6, 1)
    lleno(2, 67, BLANCA)
    aro(3, 67, "smooth_quartz_slab[type=bottom]")
    for j in (68, 69, 70):
        lleno(1, j, LUZ)
        par(2, j, 2, "sandstone_wall")
        cara(0, j, 2, "sandstone_wall")
    lleno(2, 71, ORO_)
    aro(3, 72, "deepslate_tile_slab[type=bottom]")
    lleno(2, 72, TEJA)
    aro(2, 73, esc("deepslate_tile", dentro_))
    for j in range(73, 78):
        if j < 75:
            lleno(1, j, TEJA)
        L.pon(cx, y0 + j, cz, TEJA)
        cara(0, j, 1, TEJA if j < 77 else esc("deepslate_tile", dentro_))
    for i in (-1, 1):
        for k in (-1, 1):
            L.pon(cx + i, y0 + 75, cz + k, "deepslate_tile_slab[type=bottom]")
    for j in range(77, 82):
        L.pon(cx, y0 + j, cz, TEJA if j < 79 else "deepslate_tile_wall")
    L.pon(cx, y0 + 82, cz, ORO_)
    L.pon(cx, y0 + 83, cz, VARA)
    # Por dentro: escalera de mano hasta el entresuelo, de caracol hasta la maquinaria y otra de mano hasta las campanas.
    for j in range(12):
        L.pon(cx + 3, y0 + j, cz + 3, "ladder[facing=west]")
    ruta = [(i, 3) for i in range(2, -4, -1)] + [(-3, k) for k in range(2, -4, -1)] + [(i, -3) for i in range(-2, 4)] + [(3, k) for k in range(-2, 4)]
    for n in range(43):
        i, k = ruta[n % 24]
        sup = (n + 1) / 2
        j = 12 + math.ceil(sup) - 1
        L.pon(cx + i, y0 + j, cz + k, f"spruce_slab[type={'top' if sup == int(sup) else 'bottom'}]")
        if abs(i) != abs(k) and n > 2:  # los tres primeros peldaños, abiertos: por ahí se entra
            a, b = (i, 2 * (k > 0) - 2 * (k < 0)) if abs(k) == 3 else (2 * (i > 0) - 2 * (i < 0), k)
            for v in (0, 1):
                if j + v < 33:
                    L.pon(cx + a, y0 + j + v, cz + b, "iron_bars")
        if n > 36:
            L.pon(cx + i, y0 + 33, cz + k, "air") if j < 33 else None
    for j in (18, 28):
        for v in range(4):
            L.pon(cx, y0 + j + v, cz, "iron_chain[axis=y]" if v else "lantern[hanging=true]")
    for j in range(14, 33):
        if L.libre(cx, y0 + j, cz):
            L.pon(cx, y0 + j, cz, "iron_chain[axis=y]")
    for j in range(34, 50):
        L.pon(cx + 3, y0 + j, cz + 5, "ladder[facing=north]")
    for j in range(34, 41):
        L.pon(cx, y0 + j, cz, "waxed_cut_copper" if j in (34, 37) else "waxed_lightning_rod[facing=up,powered=false,waterlogged=false]")
    for i in range(-2, 3):
        for k in range(-2, 3):
            if 0 < math.hypot(i, k) < 2.5:
                L.pon(cx + i, y0 + 37, cz + k, "waxed_copper_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]")
    L.pon(cx, y0 + jc, cz, "waxed_chiseled_copper")
    for r in range(1, 6):
        cara(0, jc, r, "iron_chain[axis=z]" if r < 5 else "waxed_copper_grate")
    for i in (-4, 4):
        L.pon(cx + i, y0 + 34, cz - 4, "barrel[facing=up,open=false]")
        L.pon(cx + i, y0 + 35, cz - 4, "lantern[hanging=false]")
    for j in (13, 20, 27, 36, 45, 52):
        for i, k in ((1, 0), (-1, 0)):
            L.si_libre(cx + i, y0 + j, cz + k, "light[level=14]")
    # De noche, luz por fuera de abajo arriba.
    for j in (3, 14, 20, 26):
        cara(0, j, 8, "light[level=14]")
    for j in (36, 41, 46):
        for t in (-4, 4):
            cara(t, j, 9, "light[level=13]")
    for j in (56, 64, 73):
        cara(0, j, 8, "light[level=13]")
    # Las esferas y las agujas, que dan la hora del juego (Comercios.java).
    for giro_, dx, dz in ((180, 0, -1), (0, 0, 1), (90, -1, 0), (-90, 1, 0)):
        for cual, fuera_, e in (("esfera", 6.56, 11 / 3), ("horas", 6.66, 3.2), ("minutos", 6.78, 3.2)):
            meta["figuras"].append({"m": f"rotulo/hito_{cual}", "x": round(cx + 0.5 + dx * fuera_, 2), "y": y0 + jc + 0.5, "z": round(cz + 0.5 + dz * fuera_, 2), "giro": giro_, "e": round(e, 3),
                                    "modo": "" if cual == "esfera" else cual, "vista": 2, "lejos": 130})
    # Al pie: cuatro parterres, chopos y bancos.
    for sx in (-1, 1):
        for sz in (-1, 1):
            for i in range(6, 13):
                for k in range(6, 13):
                    q = math.hypot(i, k)
                    if 10.4 < q <= 13.6 and not (i == k == 11 or max(i, k) > 11):
                        x, z = cx + sx * i, cz + sz * k
                        pinta(x, z, P, "moss_block")
                        L.pon(x, P + 1, z, "azalea_leaves[persistent=true]" if q <= 11.5 else rng.choice(["allium", "cornflower", "white_tulip", "oxeye_daisy", "flowering_azalea"]))
            pz.chopo(L, cx + 11 * sx, P + 1, cz + 11 * sz, 10, rng, "roble")
            md.farola(L, cx + 9 * sx, P + 1, cz + 3 * sz)
            for t in (0, 1):
                L.pon(cx + 9 * sx, P + 1, cz + (5 + t) * sz, f"spruce_stairs[facing={'east' if sx > 0 else 'west'},half=bottom,shape=straight]")


torre_reloj(80, -200)


# --- Molino del prado --------------------------------------------------------------------------------------------------
def molino_prado(cx, cz):
    """Mira al sur, hacia el centro del prado. Las aspas, en cruz y a 45 grados."""
    llano(cx - 7, cz - 5, cx + 6, cz + 6, P)
    y = P + 1
    for j in range(-3, 18):
        r = 5.4 - max(0, j) * 0.11
        for i in range(-6, 7):
            for k in range(-6, 7):
                q = math.hypot(i, k)
                if q > r:
                    continue
                if q > r - 1.15 or j < 0:
                    b = pz.mezcla(rng, pz.PIEDRA) if j < 4 else "stripped_dark_oak_wood[axis=x]" if j in (4, 11) else pz.mezcla(rng, [("calcite", 7), ("diorite", 1)])
                else:
                    b = "spruce_planks" if j in (4, 11) else "air"
                L.pon(cx + i, y + j, cz + k, b)
    for j in range(18, 25):
        r = 4.5 - (j - 18) * 0.62
        for i in range(-6, 7):
            for k in range(-6, 7):
                if math.hypot(i, k) <= r:
                    L.pon(cx + i, y + j, cz + k, pz.mezcla(rng, [("dark_oak_planks", 5), ("spruce_planks", 1)]))
    for j in (7, 8, 14, 15):
        for i, k in ((1, 0), (-1, 0), (0, -1)):
            for a in range(6, 1, -1):
                if not L.libre(cx + i * a, y + j, cz + k * a):
                    L.pon(cx + i * a, y + j, cz + k * a, "glass_pane")
                    break
    for k in (4, 5, 6):
        for i in (-1, 0, 1):
            for j in (0, 1, 2):
                if k < 6 and i == 0 and j < 2:
                    L.pon(cx, y + j, cz + k, "air")
    L.pon(cx, y, cz + 5, "dark_oak_door[facing=north,half=lower,hinge=left,open=false]")
    L.pon(cx, y + 1, cz + 5, "dark_oak_door[facing=north,half=upper,hinge=left,open=false]")
    L.pon(cx, y + 2, cz + 6, "dark_oak_slab[type=bottom]")
    for i in (-1, 1):
        L.pon(cx + i, y + 2, cz + 6, "lantern[hanging=false]") if not L.libre(cx + i, y + 1, cz + 6) else None
    # Aspas.
    ye, ze = y + 16, cz + 6
    for k in (3, 4, 5):
        L.pon(cx, ye, cz + k, "dark_oak_log[axis=z]")
    meta["figuras"].append({"m": "rotulo/hito_aspas", "x": cx + 0.5, "y": ye + 0.5, "z": ze + 0.4, "giro": 0, "e": 5.8, "modo": "rueda", "vista": 2.5, "lejos": 150, "calle": True})
    # Sacos y barriles dentro; fuera, luz para que se vea de noche.
    for i, j, k, b in ((-3, 0, 0, "barrel[facing=up,open=false]"), (-3, 0, 1, "barrel[facing=up,open=false]"), (-3, 1, 0, "barrel[facing=east,open=false]"), (3, 0, 0, "hay_block[axis=y]"), (3, 0, -1, "hay_block[axis=x]"), (3, 1, 0, "hay_block[axis=x]"),
                       (0, 0, -3, "composter[level=7]"), (-1, 0, -3, "polydecorations:basket[facing=south]"), (0, 3, 0, "lantern[hanging=true]"), (0, 10, 0, "lantern[hanging=true]")):
        L.pon(cx + i, y + j, cz + k, b)
    for i, j, k in ((0, 5, 8), (-7, 6, 3), (7, 6, 3), (0, 6, -7), (-7, 14, 7), (7, 14, 7), (0, 13, 9), (0, 21, 8), (-6, 14, -4), (6, 14, -4)):
        L.si_libre(cx + i, y + j, cz + k, "light[level=14]")
    for x, z in ((cx - 7, cz + 5), (cx + 6, cz + 5)):
        L.pon(x, P + 1, z, "hay_block[axis=y]")


molino_prado(126, 152)
for z in range(158, 175):
    for x in range(119, 122):
        if z > 161 or x > 118:
            pinta(x, z, P, "dirt_path")
            if L.ver(x, P + 1, z).split("[")[0] != "spruce_fence_gate":
                L.pon(x, P + 1, z, "air")
for x in range(121, 128):
    for z in (158, 159, 160):
        pinta(x, z, P, "dirt_path")
        L.pon(x, P + 1, z, "air")
for q in meta["animales"]:
    if abs(q["x"] - 120) < 1 and abs(q["z"] - 160) < 1:
        q |= {"x": 114.5, "z": 165.5, "r": 6}
# Desde dónde se ve cada uno: hasta ahí lleva la flecha de «Descubre la ciudad» (Descubre.java).
meta["hitos"] = {"jardin": {"x": 80.5, "y": P + 1, "z": 188.5}, "roble": {"x": -119.5, "y": P + 1, "z": 172.5}, "reloj": {"x": 80.5, "y": P + 1, "z": -189.5}, "molino": {"x": 126.5, "y": P + 1, "z": 162.5}}
