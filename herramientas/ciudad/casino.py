# Fragmento de ciudad.py: el Casino, en el edificio del parque de las Artes (Suerte.java, Casino.java). Aquí, la obra, lo que choca y dónde va cada juego;
# las máquinas, las mesas y los rótulos son esculturas (herramientas/esculpir_suerte.py y herramientas/esculpir_casino.py).
#
# Planta baja: en la rotonda, las dos Megaloot, la rueda, el bote y La Caída; al oeste, las tragaperras, con La Veta en el centro, y detrás, el Salón del Jardín,
# con El Cohete, La Torre y La Garra; al este, las mesas y la barra; en el jardín del este, la carrera de cerdos. Las máquinas iguales van por parejas, una al lado de la otra. Planta alta: dos escaleras junto a la entrada suben a los balcones de la rotonda y, de ahí, a las terrazas de las alas.
#
# Para que sea ligero de dibujar: cristal de contorno (no de color) y solo en las ventanas, muros macizos entre salas y ni un bloque con entidad.
azar_desde(1040001)
GRANA, ORO, TABLA, NEGRO_ = "red_concrete", "gold_block", "dark_oak_planks", "polished_blackstone"
VIGA = lambda eje: f"stripped_dark_oak_log[axis={eje}]"
VACIO = ("air", "light")
hay = lambda x, y, z: L.ver(x, y, z).split("[")[0] not in VACIO
lado_x = lambda sg, u: u if sg > 0 else -1 - u
espejo_z = lambda b: b.replace("facing=north", "facing=@").replace("facing=south", "facing=north").replace("facing=@", "facing=south")


def uno(sg, u, y, z, b):
    L.pon(lado_x(sg, u), y, z, b if sg > 0 else reflejar(b))


def choca_giro(x0, z0, giro, ancho_, fondo_, alto_, material, base=P + 1):
    """Lo que choca de una pieza girada: ancho y fondo, en bloques, alrededor de su centro."""
    g, r = math.radians(giro), int(max(ancho_, fondo_)) + 2
    for x in range(math.floor(x0) - r, math.ceil(x0) + r):
        for z in range(math.floor(z0) - r, math.ceil(z0) + r):
            dx, dz = x + 0.5 - x0, z + 0.5 - z0
            if abs(dx * math.cos(g) + dz * math.sin(g)) <= ancho_ / 2 and abs(-dx * math.sin(g) + dz * math.cos(g)) <= fondo_ / 2:
                for y in range(alto_):
                    if not hay(x, base + y, z):
                        L.pon(x, base + y, z, f"calvoscraft:obra[material={material}]")


# --- Por fuera: el mismo edificio, con los frisos y los azulejos en granate -----------------------------------------------------------------------
for x in range(-43, 43):
    for z in range(385, 415):
        for y in range(P + 1, P + 18):
            b = L.ver(x, y, z)
            if b == AZUL:
                L.pon(x, y, z, GRANA)
            elif b.startswith("blue_glazed"):
                L.pon(x, y, z, GRANA)  # ahí van las pantallas de los ganadores
            elif b.startswith("light_blue_stained_glass") and abs(x + 0.5) > 14:
                L.pon(x, y, z, "air")

# --- Las dos alas: los soportales pasan a ser parte de la sala -----------------------------------------------------------------------------------
SEIS = {"corazon": (".#..#.", "######", "######", ".####.", "..##.."), "diamante": ("..##..", ".####.", "######", ".####.", "..##..")}
LINEA = [(c - 2, c - 1, c, c + 1) for c in ARCOS_ALA]
vano = {u: c for c in ARCOS_ALA for u in range(c - 2, c + 2)}  # las columnas de bloques que caen delante de una ventana
PILARES = (22, 27, 33)  # al oeste, pilastras pegadas al muro, entre máquina y máquina: el centro queda libre
pilares = lambda sg, z: PILARES if sg < 0 or z < 400 else (25, 34)  # al este dejan sitio a las mesas


def suelo_sala(u, z, oeste=False):
    """Alfombra granate con rombos en el centro, filete dorado y tarima oscura junto a los muros. Al oeste, toda la tarima es clara."""
    d = min(u - 15, 39 - u, z - 389, 410 - z)
    if 397 <= z <= 402:
        rombo = abs((u - 15) % 6 - 2.5) + abs(z - 399.5)
        return "yellow_terracotta" if z in (397, 402) or rombo == 1 else "red_wool" if rombo in (2, 3) and 398 <= z <= 401 else GRANA
    if d == 0:
        return NEGRO_
    if oeste:
        return VIGA("x") if z in (396, 403) else "stripped_oak_log[axis=x]" if z in (392, 407) else "oak_planks"
    if 392 <= z <= 395 or 404 <= z <= 407:
        return "polished_blackstone" if (u + z) % 2 else "polished_deepslate"
    if z in (396, 403):
        return NEGRO_
    return "dark_oak_planks" if u % 4 == 0 or z in (389, 410) else "spruce_planks"


for sg in (1, -1):
    X_ = lambda u: lado_x(sg, u)
    for u in range(15, 40):
        for z in range(389, 411):
            for y in range(P + 1, P + 9):
                L.pon(X_(u), y, z, "air")
            L.pon(X_(u), P, z, suelo_sala(u, z, sg < 0))
            # Techo de madera con vigas; en el centro de cada casetón, un paño granate. Al oeste, los casetones son claros.
            viga_x, viga_z = z in ((391, 396, 403, 408) if sg < 0 else (392, 395, 404, 407)), u in (16, *pilares(sg, z), 38)
            L.pon(X_(u), P + 9, z, GRANA if 396 < z < 403 and not any(abs(u - q) < 2 for q in (16, *pilares(sg, z), 38)) else CREMA if sg < 0 else TABLA)
            if viga_x or viga_z:
                L.pon(X_(u), P + 8, z, VIGA("x" if viga_x else "z"))
    # Forro de los muros: zócalo de madera, listón y tela granate. Se interrumpe en las ventanas y en los pasos.
    zocalo = "spruce_planks" if sg < 0 else TABLA
    for z, muro in ((389, 388), (410, 411)):
        for u in range(15, 40):
            c = vano.get(u)
            if c is None:
                for y in range(P + 1, P + 9):
                    L.pon(X_(u), y, z, zocalo if y < P + 3 else VIGA("x") if y in (P + 3, P + 8) else GRANA)
                continue
            puerta = c == 25 and muro == 388
            ciega = sg > 0 and muro == 411 and c >= 31  # detrás de la barra no hay ventana
            for y in range(P + 1, P + 8):
                if hay(X_(u), y, muro):
                    continue
                if ciega:
                    L.pon(X_(u), y, muro, TABLA if y != P + 4 else VIGA("x"))
                elif not puerta:
                    L.pon(X_(u), y, muro, zocalo if y < P + 3 else VIGA("x") if y == P + 3 else "glass_pane")
            L.pon(X_(u), P + 8, z, VIGA("x"))
            L.pon(X_(u), P + 7, z, "red_wool")  # cortinas recogidas a los lados
            if u in (c - 2, c + 1):
                for y in (P + 6, P + 5) if puerta else (P + 6, P + 5, P + 4):
                    L.pon(X_(u), y, z, "red_wool")
    # Los testeros: el de fuera, con su puerta y sus dos ventanas; el de dentro, con el paso a la rotonda.
    for z in range(389, 411):
        for y in range(P + 1, P + 9):
            if z in (389, 390, 391, 408, 409, 410) and not hay(X_(40), y, z):
                L.pon(X_(40), y, z, CREMA)
            tela = zocalo if y < P + 3 else VIGA("z") if y in (P + 3, P + 8) else GRANA
            hueco_o = 397 <= z <= 402 and math.hypot(z + 0.5 - 400, max(0, y + 0.5 - P - 5)) < 3
            hueco_e = 398 <= z <= 401 and y < P + 7 or z in (394, 395, 404, 405) and P + 4 <= y < P + 8
            if not hueco_e:
                L.pon(X_(39), y, z, tela)
            elif z in (394, 395, 404, 405) and not hay(X_(40), y, z):
                L.pon(X_(40), y, z, "glass_pane")
            if not hueco_o:
                L.pon(X_(15), y, z, tela)
        if z in (394, 395, 404, 405) and not hay(X_(40), P + 3, z):
            L.pon(X_(40), P + 3, z, VIGA("z"))
        if sg < 0 and (391 <= z <= 396 or 403 <= z <= 408):  # a los lados del paso a la rotonda, sobre los sofás, un palo de la baraja en un paño claro
            for j, fila in enumerate(reversed(SEIS["corazon" if z < 400 else "diamante"])):
                L.pon(X_(15), P + 3 + j, z, GRANA if fila[(z - 391) % 12] == "#" else CREMA)
    # Pilares de madera con basa y capitel dorados, en las dos filas que separan la sala de las galerías.
    for u, z in [(u, z) for u in PILARES for z in (390, 409)] if sg < 0 else ():
        for y in range(P + 1, P + 9):
            L.pon(X_(u), y, z, ORO if y in (P + 1, P + 7) else VIGA("y"))
    for u, tramo in [(u, range(392, 396)) for u in pilares(sg, 392)] + [(u, range(404, 408)) for u in pilares(sg, 404)] if sg > 0 else ():
        for z in tramo:
            if z in (394, 405):
                for y in range(P + 1, P + 9):
                    L.pon(X_(u), y, z, ORO if y in (P + 1, P + 7) else VIGA("y"))
            else:
                L.pon(X_(u), P + 1, z, TABLA)
                L.pon(X_(u), P + 2, z, ("flowering_azalea_leaves" if z % 2 else "azalea_leaves") + HOJA)
    # Lámparas: un plafón dorado con cuatro faroles, pegado al techo para que no tape la sala.
    for u in (18, 24, 30, 36):
        for i in (0, 1):
            for k in (0, 1):
                L.pon(X_(u + i), P + 8, 399 + k, ORO)
        for i, k in ((-1, 0), (2, 1), (1, -1), (0, 2)):
            L.pon(X_(u + i), P + 8, 399 + k, VIGA("x" if i in (-1, 2) else "z"))
            L.pon(X_(u + i), P + 7, 399 + k, "lantern[hanging=true]")


def panel(sg, u0, u1, z, alto_=5, base=P):
    """Mampara de madera y tela con marco dorado: el fondo de una mesa. A los dos lados se ve igual."""
    for u in range(u0, u1 + 1):
        for j in range(1, alto_ + 1):
            canto = u in (u0, u1) or j == alto_
            uno(sg, u, base + j, z, (ORO if u in (u0, u1) and j == alto_ else VIGA("x") if j == alto_ else VIGA("y")) if canto else TABLA if j == 1 else GRANA)


def macetero(sg, u, z, alto_=2):
    """Maceta de madera de dos por dos con una planta grande."""
    for i in (0, 1):
        for k in (0, 1):
            uno(sg, u + i, P + 1, z + k, TABLA)
            for j in range(alto_):
                uno(sg, u + i, P + 2 + j, z + k, ("flowering_azalea_leaves" if (i + k + j) % 2 else "azalea_leaves") + HOJA)


def banco(u0, z0, estrecho=False):
    """Un banco de cuatro por cuatro con plantas en medio, para sentarse mirando a cualquier lado. Bajo: no tapa la sala. `estrecho`: solo las dos filas de en medio, con asientos en las puntas."""
    for i in range(1, 3) if estrecho else range(4):
        for k in range(4):
            dentro_, hacia = i in (1, 2) and k in (1, 2), "east" if i == 0 and k in (1, 2) else "west" if i == 3 and k in (1, 2) else "north" if k == 0 else "south"
            uno(-1, u0 + i, P + 1, z0 + k, TABLA if dentro_ else f"mangrove_stairs[facing={md.OPUESTO[hacia]},half=bottom,shape=straight]")
            if dentro_:
                uno(-1, u0 + i, P + 2, z0 + k, ("flowering_azalea_leaves" if (i + k) % 2 else "azalea_leaves") + HOJA)
            camina[idx(-1 - u0 - i, z0 + k)] = False


def sofa(sg, u0, u1, z, mira):
    for u in range(u0, u1 + 1):
        uno(sg, u, P + 1, z, f"mangrove_stairs[facing={md.OPUESTO[mira]},half=bottom,shape=straight]")


# --- Ala oeste: las tragaperras, en dos filas pegadas a los muros, con un bloque entre una y otra y las iguales juntas; en el centro, La Veta ----------
apuestas = {t: int(a) for t, a in re.findall(r'new Tema\("(\w+)", (\d+)', (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Suerte.java").read_text())}
MATERIAL = {"clasica": ("azul", "oro"), "animales": ("rojo", "oro"), "materiales": ("oro", "oro"), "objetos": ("luz", "luz"), "creeper": ("luz", "luz"), "oceano": ("azul", "luz"), "nether": ("rojo", "rojo")}
meta["suerte"] = {"maquinas": []}
for z, giro, temas in ((391, 0, ("animales", "animales", "oceano", "oceano", "materiales", "materiales")), (409, 180, ("clasica", "clasica", "creeper", "creeper", "objetos", "nether"))):
    for u, tema in zip((18, 21, 29, 32, 35, 38), temas):
        for x in (-u - 1, -u):
            for k in (z - 1, z):
                for y in range(3):
                    L.pon(x, P + 1 + y, k, f"calvoscraft:obra[material={MATERIAL[tema][y == 2]}]")
        L.pon(-u, P + 5, z, "light[level=13]")
        meta["suerte"]["maquinas"].append({"x": -u, "y": P + 1, "z": z, "giro": giro, "tema": tema, "apuesta": apuestas[tema]})
casino = meta["casino"] = {"megaloot": [], "veta": [], "caidas": [], "cohetes": [], "torres": [], "garras": [], "veintiuna": [], "ruletas": []}


def maquina(cual, x, y, z, giro, fondo_=None):
    """La Veta («veta»), La Caída («caidas») o una recreativa («cohetes», «torres» o «garras»). `x`, `z`: su centro. `giro`: 0, mira al sur; 90, al oeste; 180, al norte; 270, al este. `fondo_`: la fila de la mampara que lleva detrás, si la lleva."""
    alto_, hondo = (4, 2) if cual == "veta" else (5, 1.42) if cual == "caidas" else (5, 2)
    if fondo_ is not None:
        panel(1 if x > 0 else -1, abs(x) - 2, abs(x) + 1, fondo_, alto_ + 2, y - 1)
    choca_giro(x, z, giro, 4, hondo, alto_, "tablas", y)
    casino[cual].append({"x": x, "y": y, "z": z, "giro": giro})
    dx, dz = {0: (0, 2), 90: (-3, 0), 180: (0, -3), 270: (2, 0)}[giro]
    L.pon(math.floor(x + dx), y + alto_ + 1, math.floor(z + dz), "light[level=14]")


# En el centro, una mampara con las dos La Veta de cara a la entrada y las dos La Caída de cara al fondo. Alrededor quedan cinco bloques libres por cada lado.
for z in range(395, 405):
    for j in range(1, 6):
        canto = z in (395, 404)
        L.pon(-26, P + j, z, (ORO if canto and j in (1, 5) else VIGA("z") if j == 5 else VIGA("y")) if canto or j == 5 else TABLA if j == 1 else GRANA)
for i in (-1, 1):
    maquina("veta", -23.85, P + 1, 400 + 2.75 * i, 270)
    maquina("caidas", -26.55, P + 1, 400 + 2.25 * i, 90)
choca_giro(-24.1, 400, 270, 2, 2, 2, "tablas")  # entre las dos La Veta, la vagoneta con la azalea (ver los adornos)
banco(32, 398)
for z0, z1 in ((392, 396), (404, 408)):  # a los lados de la entrada, para mirar cómo juegan los demás
    for z in range(z0, z1):
        L.pon(-17, P + 1, z, "mangrove_stairs[facing=east,half=bottom,shape=straight]")
sofa(-1, 23, 26, 409, "north")  # bajo la ventana, frente a la puerta
for u in range(17, 39, 3):  # luz baja y repartida: la de los faroles no llega al suelo, y con sombreadores las dos alas quedaban a oscuras
    for z in (394, 399, 405):
        L.si_libre(-1 - u, P + 3, z, "light[level=15]")
    for z in (397, 402):
        L.si_libre(u, P + 3, z, "light[level=15]")

# --- Ala este: tres mesas de Veintiuna, una ruleta y la barra; hay más mesas en las terrazas ------------------------------------------------------------
def veintiuna(x, y, z, giro, lejos_=1.65):
    """Una mesa con su crupier detrás. `giro` 0: los jugadores, al sur."""
    s = 1 if giro == 0 else -1
    choca_giro(x, z, giro, 4, 2, 1, "verde", y)
    casino["veintiuna"].append({"x": x, "y": y, "z": z, "giro": giro, "crupier": {"x": x, "y": y, "z": round(z - s * lejos_, 2), "giro": giro}})


def ruleta(x, y, z, giro):
    s = 1 if giro == 0 else -1
    choca_giro(x, z, giro, 6, 2, 1, "verde", y)
    casino["ruletas"].append({"x": x, "y": y, "z": z, "giro": giro, "crupier": {"x": x, "y": y, "z": z - s * 2, "giro": giro}})


for u, u0, u1 in ((19, 16, 21), (30, 28, 32), (36.5, 34, 38)):
    panel(1, u0, u1, 391)
    veintiuna(u, P + 1, 394.25, 0)
    L.pon(int(u), P + 5, 394, "light[level=14]")
panel(1, 17, 22, 408)
ruleta(20, P + 1, 405, 180)
L.pon(20, P + 5, 404, "light[level=14]")
for u in range(28, 39):
    L.pon(u, P + 1, 405, TABLA if u % 3 else VIGA("y"))
    L.pon(u, P + 2, 405, "polished_blackstone_slab[type=bottom]")
    for y in range(P + 1, P + 8):  # la botellería: baldas sobre un fondo de madera; las botellas son un adorno
        L.pon(u, y, 410, TABLA if y != P + 7 else VIGA("x"))
        if y < P + 7:
            L.pon(u, y, 409, TABLA if y == P + 1 else VIGA("y") if u % 5 == 3 else ORO if y == P + 6 else "air" if y in (P + 2, P + 4) else "dark_oak_slab[type=top]")
    if u % 2 and u < 38:
        L.pon(u, P + 1, 404, "mangrove_slab[type=bottom]")
meta["barra"] = {"x": 32.5, "y": P + 1.5, "z": 406.5, "giro": 180}  # quien atiende, entre dos taburetes (Barra.java)
for z in (405, 406):
    L.pon(28, P + 1, z, VIGA("y"))
    L.pon(28, P + 2, z, "polished_blackstone_slab[type=bottom]")
for u in (30, 33, 36):
    L.pon(u, P + 7, 406, "iron_chain[axis=y]")
    L.pon(u, P + 6, 406, "lantern[hanging=true]")

for u in (17, 21, 25, 29, 33, 37):  # luz pareja, sin rincones oscuros
    for z in (390, 398, 401, 409):
        for x in (u, -1 - u):
            L.si_libre(x, P + 5, z, "light[level=14]")
for u in (30, 34, 38):
    L.si_libre(u, P + 4, 407, "light[level=14]")

# --- La rotonda ----------------------------------------------------------------------------------------------------------------------------------
for x in range(-15, 15):
    for z in range(385, 415):
        d = math.hypot(x + 0.5, z + 0.5 - ZP)
        if d < 13.1:
            for y in range(P + 1, P + 19):
                b = L.ver(x, y, z)
                if d >= 11.9 and b == CREMA:
                    L.pon(x, y, z, TABLA if y < P + 3 else VIGA("y") if y == P + 3 else GRANA)
                elif d >= 11.9 and b.startswith("quartz_pillar"):
                    L.pon(x, y, z, VIGA("y"))
                elif d >= 11.9 and b == GRANA and y == P + 10:
                    L.pon(x, y, z, TABLA)
                elif d >= 11.9 and b == "smooth_quartz" and y in (P + 9, P + 15):
                    L.pon(x, y, z, ORO)
        if d < 12:
            rayo = abs((math.degrees(math.atan2(z + 0.5 - ZP, x + 0.5)) + 11.25) % 22.5 - 11.25) * math.pi / 180 * d
            L.pon(x, P, z, NEGRO_ if d < 5.6 or d > 10.8 else "yellow_terracotta" if d < 6.6 or d > 9.8 else "red_terracotta" if rayo < 0.55 else GRANA)
        elif abs(x + 0.5) < 5:
            L.pon(x, P, z, GRANA if abs(x + 0.5) < 3 else "yellow_terracotta" if abs(x + 0.5) < 4 else NEGRO_)
        elif abs(z + 0.5 - ZP) < 3 and abs(x + 0.5) < 15:
            L.pon(x, P, z, GRANA if abs(z + 0.5 - ZP) < 2 else "yellow_terracotta")
for z, giro in ((398, 180), (402, 0)):  # las dos Megaloot, espalda con espalda
    choca_giro(0, z, giro, 6, 4, 5, "oro")
    L.pon(0, P + 7, z + (4 if giro == 0 else -5), "light[level=14]")
    casino["megaloot"].append({"x": 0, "y": P + 1, "z": z, "giro": giro})
for clave, x0, giro in (("rueda", 8, 135), ("bote", -8, 225)):  # en diagonal contra la pared; los cuatro pasos quedan libres
    g = math.radians(giro)
    for x in range(-13, 13):
        for z in range(401, 413):
            dx, dz = x + 0.5 - x0, z + 0.5 - 408
            de_lado, delante = dx * math.cos(g) + dz * math.sin(g), -dx * math.sin(g) + dz * math.cos(g)
            if abs(delante) > 0.71 or abs(de_lado) > 3.4:
                continue
            for y in range(7):
                if not (clave == "bote" and 1 < y < 3 and abs(de_lado) < 2) and not hay(x, P + 1 + y, z):
                    L.pon(x, P + 1 + y, z, f"calvoscraft:obra[material={'oro' if y in (0, 6) or abs(de_lado) > 2.6 else 'azul'}]")
    L.pon(round(x0 + -math.sin(g) * 2), P + 9, round(408 + math.cos(g) * 2), "light[level=14]")
    meta["suerte"][clave] = {"x": x0, "y": P + 1, "z": 408, "giro": giro}
for clave, x0, giro in (("caidas", 8, 45), ("premios", -8, 315)):
    choca_giro(x0, 392, giro, 4.2, 1.42, 5, "tablas")
    sitio_ = {"x": x0, "y": P + 1, "z": 392, "giro": giro}
    if clave == "caidas":
        casino[clave].insert(0, sitio_)
    else:
        casino[clave] = sitio_
    L.pon(round(x0 * 0.75), P + 7, 394, "light[level=14]")
# La lámpara: el aro de luz, ahora con cerco dorado y faroles.
for u in range(0, 7):
    for z in range(ZP - 7, ZP + 7):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        if 4.2 <= d < 5.2:
            par(u, P + 16, z, ORO)
            if (u, z - ZP) in ((4, 1), (4, -2), (1, 4), (1, -5), (3, 3), (3, -4)):
                par(u, P + 15, z, "lantern[hanging=true]")
        elif d < 3 and (u == 0 or z in (ZP - 1, ZP)):
            par(u, P + 16, z, ORO)

# --- Planta alta: escaleras dentro de los macizos del norte, balcones y salida a las terrazas -----------------------------------------------------------
PA = P + 11  # suelo de la planta alta: el mismo que el de las cubiertas
hueco_alto = set()
for i in range(6):  # primer tramo, hacia fuera
    for z in (387, 388):
        for y in range(P + 1, P + 1 + i):
            par(6 + i, y, z, TABLA)
        par(6 + i, P + 1 + i, z, "mangrove_stairs[facing=east,half=bottom,shape=straight]")
        hueco_alto.update((6 + i, y, z) for y in range(P + 2 + i, P + 7 + i))
for u in (12, 13):  # descansillo
    for z in (387, 388):
        par(u, P + 6, z, TABLA)
        hueco_alto.update((u, y, z) for y in range(P + 7, P + 12))
    for j in range(5):  # segundo tramo, hacia el sur
        par(u, P + 7 + j, 389 + j, "mangrove_stairs[facing=south,half=bottom,shape=straight]")
        hueco_alto.update((u, y, 389 + j) for y in range(P + 8 + j, min(P + 15, P + 12 + j) + 1))
    for z in range(394, 407):
        par(u, PA, z, GRANA if u == 12 else TABLA)
        hueco_alto.update((u, y, z) for y in range(PA + 1, PA + 5))
hueco_alto.update((5, y, z) for y in (P + 1, P + 2, P + 3) for z in (387, 388))  # la puerta, en el arco de la entrada
for u in range(7, 13):  # el balcón, en media luna
    for z in range(394, 406):
        d = math.hypot(u + 0.5, z + 0.5 - ZP)
        if d < 8.6:
            continue
        borde_b = d < 9.6
        par(u, PA, z, ORO if borde_b else TABLA if d < 12 else GRANA)
        if d < 12:
            par(u, PA - 1, z, "dark_oak_slab[type=top]")
        if borde_b:
            par(u, PA + 1, z, "dark_oak_fence")
        elif d >= 12:
            hueco_alto.update((u, y, z) for y in range(PA + 1, PA + 5))
for z in (394, 405):  # barandilla en los costados del balcón
    for u in range(7, 12):
        if 8.6 <= math.hypot(u + 0.5, z + 0.5 - ZP) < 12:
            par(u, PA + 1, z, "dark_oak_fence")
hueco_alto.update((14, y, z) for y in (PA + 1, PA + 2, PA + 3) for z in range(398, 402))
for u, y, z in hueco_alto:
    par(u, y, z, "air")
for u, y, z in hueco_alto:  # lo que queda a la vista se forra
    for i, j, k in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
        q = (u + i, y + j, z + k)
        if L.ver(*q) == CREMA and q[2] not in (386, 413):
            par(*q, TABLA if j == 1 else GRANA)
for z in (396, 403):  # columnas entre el pasillo y el balcón
    for y in range(PA + 1, PA + 5):
        par(12, y, z, ORO if y == PA + 4 else VIGA("y"))
for z in (397, 402):
    for y in range(PA + 1, PA + 4):
        par(14, y, z, VIGA("y"))
for z in (387, 388):  # el dintel y la luz de cada escalera
    par(5, P + 4, z, ORO)
par(6, P + 5, 388, "light[level=14]")
par(10, P + 9, 388, "light[level=14]")
par(13, P + 13, 390, "light[level=14]")
for u, y, z in ((9, P + 8, 387), (12, P + 11, 388), (12, PA + 4, 391), (13, PA + 4, 394), (13, PA + 4, 405)):
    par(u, y, z, "lantern[hanging=true]")
for z in (393, 400, 406):
    par(13, PA + 3, z, "light[level=13]")

# --- Terrazas de las alas: mesas de juego bajo toldos y rincones con sombra; al este, además, el palco de la carrera ---------------------------------------
def toldo(sg, u0, u1, z0, z1):
    """Toldo a rayas sobre postes, con faroles por dentro. La primera y la última fila bajan medio bloque."""
    for u in range(u0, u1 + 1):
        for z in range(z0, z1 + 1):
            orilla = z in (z0, z1)
            uno(sg, u, PA + 5, z, f"{'red' if (u - u0) // 2 % 2 == 0 else 'white'}_wool" + ("_slab[type=bottom]" if orilla else "_slab[type=top]"))
    for u in (u0, u1):
        for z in (z0, z1):
            for y in range(PA + 1, PA + 5):
                uno(sg, u, y, z, "dark_oak_fence")
    for u in range(u0 + 3, u1 - 1, 4):
        uno(sg, u, PA + 5, (z0 + z1) // 2, "red_wool")
        uno(sg, u, PA + 4, (z0 + z1) // 2, "lantern[hanging=true]")


for sg in (1, -1):
    X_ = lambda u: lado_x(sg, u)
    for u in range(15, 40):
        for z in range(389, 411):
            borde_t = u in (15, 39) or z in (389, 410)
            L.pon(X_(u), PA, z, "polished_andesite" if borde_t else ("yellow_terracotta" if z in (397, 402) else GRANA) if 397 <= z <= 402 else "spruce_planks" if (u // 2 + z // 2) % 2 else "dark_oak_planks")
    for u in (17, 23, 29, 35):  # jardineras junto a la balaustrada, y una bola recortada en cada una
        for z, k in ((390, 1), (409, -1)):
            for i in range(0, 3):
                L.pon(X_(u + i), PA + 1, z, "spruce_planks")
                L.pon(X_(u + i), PA + 2, z, ("flowering_azalea_leaves" if i == 1 else "azalea_leaves") + HOJA)
            L.pon(X_(u + 1), PA + 3, z, "azalea_leaves" + HOJA)
    for u, z in ((34, 405),) if sg < 0 else ((20, 394), (27, 394)):
        md.sombrilla(L, X_(u), PA + 1, z, "red")
        for i, mira in ((-2, "west"), (2, "east")):
            L.si_libre(X_(u) + i, PA + 1, z, f"mangrove_stairs[facing={mira},half=bottom,shape=straight]")
maquina("veta", -35, PA + 1, 393, 0, 391)  # la otra La Veta, al aire libre
toldo(-1, 17, 30, 391, 396)
for u in (20, 27):
    veintiuna(-1 - u, PA + 1, 393.75, 0)
for sg in (-1, 1):
    toldo(sg, 18, 27, 403, 408)
    ruleta(23 if sg > 0 else -23, PA + 1, 405, 180)
for z in range(391, 409):  # el palco: dos filas en alto y, en vez de balaustrada, cristal, para ver la pista desde el asiento
    L.pon(40, PA + 1, z, "glass_pane")
    if not 397 <= z <= 402:
        for x, sube in ((39, 1), (38, 1), (37, 2), (36, 1)):
            for y in range(sube):
                L.pon(x, PA + 1 + y, z, "smooth_quartz")
        for x, y in ((39, PA + 2), (37, PA + 3)):
            L.pon(x, y, z, "mangrove_stairs[facing=west,half=bottom,shape=straight]")
        L.pon(35, PA + 1, z, "smooth_quartz_slab[type=bottom]")
for sg in (1, -1):
    for u in (18, 26, 34):
        for z in (393, 400, 406):
            L.si_libre(lado_x(sg, u), PA + 4, z, "light[level=14]")
    for u in (18, 24, 30):  # faroles bajos a los dos lados de la alfombra
        for z in (396, 403):
            if L.libre(lado_x(sg, u), PA + 1, z):
                L.pon(lado_x(sg, u), PA + 1, z, "dark_oak_fence")
                L.pon(lado_x(sg, u), PA + 2, z, "lantern[hanging=false]")

# --- Entrada: alfombra desde el puente y setos con los palos de la baraja ------------------------------------------------------------------------------
for z in (*range(362, 386), *range(414, 418)):
    for x in range(-3, 3):
        if L.libre(x, P + 1, z) and hay(x, P, z) and "water" not in L.ver(x, P, z):
            L.pon(x, P, z, GRANA if abs(x + 0.5) < 2 else "yellow_terracotta")
PALOS = {"corazon": ("##...##", "###.###", "#######", "#######", ".#####.", "..###..", "...#..."), "diamante": ("...#...", "..###..", ".#####.", "#######", ".#####.", "..###..", "...#..."),
         "pica": ("...#...", "..###..", ".#####.", "#######", "#######", "##.#.##", "..###.."), "trebol": ("..###..", "..###..", "##.#.##", "#######", "##.#.##", "...#...", "..###..")}
HOJA_PALO = {"corazon": "red_poplar_leaves", "diamante": "red_poplar_leaves", "pica": "dark_oak_leaves", "trebol": "dark_oak_leaves"}
# Los mismos palos, más pequeños, para los setos que se ven de frente: solo los rojos, que un trébol de hoja verde parece un árbol.
FRENTE = {"corazon": (".#.#.", "#####", "#####", ".###.", "..#.."), "diamante": ("..#..", ".###.", "#####", ".###.", "..#..")}
for u in (13, 22, 31, 40):  # la terraza se planta de nuevo: fuera palmeras y cipreses que tapaban la fachada
    for x in (u, -1 - u):
        for i in range(-5, 6):
            for k in range(-4, 5):
                for y in range(P + 1, P + 14):
                    if 375 <= 379 + k <= 384 and L.ver(x + i, y, 379 + k).split("[")[0].endswith(("_leaves", "_log", "tulip", "azalea")):
                        L.pon(x + i, y, 379 + k, "air")
                if abs(i) < 2 and abs(k) < 2:
                    L.pon(x + i, P, 379 + k, LOSA["medio" if x % 4 == 0 or (379 + k) % 4 == 0 else "claro"])
                    camina[idx(x + i, 379 + k)] = True
for u, palo in ((22, "corazon"), (34, "diamante")):  # delante de los machones, para no tapar las ventanas
    for i in range(-5, 6):
        for k in (-1, 0, 1):
            canto = abs(i) == 5 or k
            for x in (u + i, -1 - u - i):
                L.pon(x, P, 379 + k, "smooth_quartz" if canto else "grass_block")
                L.pon(x, P + 1, 379 + k, "smooth_quartz_slab[type=bottom]" if canto else "grass_block")
                camina[idx(x, 379 + k)] = False
                if not canto:
                    L.pon(x, P + 2, 379, "azalea_leaves" + HOJA if abs(i) < 3 else "red_tulip" if i % 2 else "white_tulip")
    for j, fila in enumerate(reversed(FRENTE[palo])):
        for i, q in enumerate(fila):
            if q == "#":
                for x in (u - 2 + i, -1 - u + 2 - i):
                    L.pon(x, P + 3 + j, 379, "red_poplar_leaves" + HOJA)
for x in (41, -42):
    cipres(x, 379, 9)
for u, y in ((5, P + 5), (14, P + 5), (5, P + 11), (14, P + 11), (22, P + 5), (28, P + 5), (34, P + 5)):  # la fachada, encendida de noche
    par(u, y, 383, "light[level=15]")
    par(u, y, 416, "light[level=14]")

# --- Jardín del oeste: los cuatro palos, dibujados con setos para verlos desde la terraza ---------------------------------------------------------------
for x0, z0, palo in ((-56, 386, "corazon"), (-56, 403, "pica"), (-72, 386, "trebol"), (-72, 403, "diamante")):
    for i in range(11):
        for k in range(11):
            x, z, b = x0 + i, z0 + k, min(i, k, 10 - i, 10 - k)
            for y in range(P + 1, P + 12):
                if L.ver(x, y, z).split("[")[0] != "light":
                    L.pon(x, y, z, "air")
            L.pon(x, P, z, "grass_block")
            dibujo = PALOS[palo][i - 2][8 - k] if 2 <= i <= 8 and 2 <= k <= 8 else "."  # se lee desde la terraza, al este
            if b == 0:
                L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
            elif dibujo == "#":
                L.pon(x, P + 1, z, HOJA_PALO[palo] + HOJA)
            else:
                L.pon(x, P + 1, z, "white_tulip" if (i + k) % 2 else "oxeye_daisy")
    for i in (0, 10):
        for k in (0, 10):
            L.pon(x0 + i, P + 1, z0 + k, "stone_brick_wall")
            L.pon(x0 + i, P + 2, z0 + k, "lantern[hanging=false]")

# --- El Salón del Jardín: la ampliación del ala oeste, para las recreativas. Más bajo que el ala y con una cúpula de cristal en el centro ------------------
# Quita los dos cuadros del jardín más cercanos; la fuente pasa a los dos que quedan. Los palos de la baraja de aquellos setos adornan ahora los arcos ciegos.
# Dentro, seis recreativas en tres parejas: El Cohete, La Torre y, al fondo, de cara a quien entra, La Garra.
SALA_U, SALA_Z = range(41, 55), range(391, 409)  # por dentro
MURO_U, ALTO_S = 56, 7  # el muro de fuera, al oeste; lo que hay del suelo al techo
CU, RC = 48, 5.6  # el centro de la cúpula, en el eje de la alfombra, y su radio
o = lambda u, y, z, b: uno(-1, u, y, z, b)
pisa = lambda u, z: idx(-1 - u, z)
for u in range(41, 73):
    for z in range(386, 415):
        if u < 61 or 394 < z < 405:
            for y in range(P + 1, P + 14):
                if L.ver(-1 - u, y, z).split("[")[0] != "air":
                    o(u, y, z, "air")
            ocupado[pisa(u, z)], SUELO[pisa(u, z)], mojado[pisa(u, z)], camina[pisa(u, z)] = True, P, False, True
            o(u, P, z, LOSA["borde"] if u in (57, 60) or z in (386, 413) else LOSA["claro"] if (u // 2 + z // 2) % 2 else LOSA["medio"])
# Los muros: una fila por fuera, con arcos ciegos, y otra por dentro, forrada como el ala.
ARCOS_S = ((45, "corazon"), (51, "diamante"))
entero = lambda u, y: "polished_deepslate" if y == P + 1 else "smooth_quartz" if y == P + 7 else CREMA
for z, sale in ((389, -1), (410, 1)):
    arco_s = lambda p, h: any(abs(p - c - 0.5) < 2.5 and (h < P + 5 or math.hypot(p - c - 0.5, h - P - 5) < 2.5) for c, _ in ARCOS_S) and h > P + 2
    fachada(lambda u: (-1 - u, z), range(41, MURO_U + 1), range(P + 1, P + 8), lambda p, h: True, lambda u, y: "smooth_quartz" if y == P + 7 or not arco_s(u + 0.5, y + 0.5) and y > P + 1 else entero(u, y), "smooth_quartz", AL_X)
    for c, palo in ARCOS_S:
        for j in range(5):
            for i in range(5):
                if (FRENTE[palo][4 - j][i] == "#" or arco_s(c - 2 + i + 0.5, P + 2 + j + 0.5)):
                    o(c - 2 + i, P + 2 + j, z, GRANA if FRENTE[palo][4 - j][i] == "#" else CREMA)
    for u in (42, 48, 54):  # las pilastras, que dan relieve y sostienen la cornisa
        for y in range(P + 1, P + 9):
            o(u, y, z + sale, "polished_deepslate" if y == P + 1 else "chiseled_quartz_block" if y in (P + 2, P + 8) else "quartz_pillar[axis=y]")
PUERTAS_S = (393.5, 406.5)  # las dos salidas al jardín, a los lados de La Garra
fachada(lambda u: (-1 - MURO_U, u), range(390, 410), range(P + 1, P + 8), lambda p, h: not any(en_arco(p, h, c, 1.5, P + 4) for c in PUERTAS_S),
        lambda u, y: "smooth_quartz" if y > P + 1 and any(math.hypot(u + 0.5 - c, max(0, y + 0.5 - P - 4)) < 2.5 for c in PUERTAS_S) else "quartz_pillar[axis=y]" if u in (390, 409) and P + 1 < y < P + 7 else entero(u, y), "smooth_quartz", AL_Z)
for j, fila in enumerate(reversed(SEIS["corazon"])):  # entre las dos, por fuera, un corazón
    for i, q in enumerate(fila):
        o(MURO_U, P + 2 + j, 397 + i, GRANA if q == "#" else CREMA)
paso_s = lambda z: 392 <= z <= 394 or 405 <= z <= 407
for u in range(41, MURO_U):
    for z in range(390, 410):
        if u in SALA_U and z in SALA_Z:
            continue
        for y in range(P + 1, P + 8):
            if u == 55 and paso_s(z) and (y < P + 5 or y == P + 5 and z in (393, 406)):
                continue
            liso = 43 <= u <= 52 if z in (390, 409) else 396 <= z <= 403  # detrás de cada pareja, un paño claro entre dos listones
            liston = u in (42, 53) if z in (390, 409) else z in (395, 404)
            o(u, y, z, VIGA("x" if z in (390, 409) else "z") if y == P + 7 else VIGA("y") if liston else CREMA if liso else "spruce_planks" if y < P + 3 else VIGA("z") if y == P + 3 else GRANA)
# El techo y la cornisa, dos bloques por debajo de la del ala.
for u in range(41, MURO_U + 1):
    for z in range(389, 411):
        d, fuera = math.hypot(u - CU, z + 0.5 - ZP), u == MURO_U or z in (389, 410)
        if fuera:
            o(u, P + 8, z, GRANA)
            o(u, P + 9, z, "smooth_quartz")
            continue
        if d >= RC:
            o(u, P + 9, z, "smooth_quartz" if d < RC + 1 or u in (41, 55) or z in (390, 409) else "smooth_stone" if (u + z) % 2 else "polished_andesite")
            o(u, P + 8, z, VIGA("z") if u in (41, 55) else VIGA("x") if z in (390, 409) else ORO if d < RC + 1 else VIGA("x") if z in (393, 406) else VIGA("z") if u in (43, 53) else CREMA)
for u in range(41, MURO_U + 2):
    for z in (388, 411):
        o(u, P + 9, z, "smooth_quartz_slab[type=top]")
for z in range(388, 412):
    o(MURO_U + 1, P + 9, z, "smooth_quartz_slab[type=top]")
for u, z in ((MURO_U, 389), (MURO_U, 410), (48, 389), (48, 410), (MURO_U, 395), (MURO_U, 404)):
    o(u, P + 10, z, "chiseled_quartz_block")
    o(u, P + 11, z, "lantern[hanging=false]")
# La cúpula: cristal de contorno entre nervios de cuarzo, como la grande pero pequeña.
for i in range(-7, 7):
    for k in range(-7, 7):
        u, z, d = CU + i, ZP + k, math.hypot(i + 0.5, k + 0.5)
        nervio = min(abs(i + 0.5), abs(k + 0.5)) < 1
        for y in range(P + 9, P + 16):
            h = y - P - 10
            if y == P + 9 or h == 0:
                if RC - 1 <= d < RC + (1 if h == 0 else 0.4):
                    o(u, y, z, TABLA if h < 0 else "smooth_quartz")
                continue
            e = math.sqrt(d * d + ((h - 0.5) * 1.25) ** 2)
            if RC - 1 <= e < RC:
                o(u, y, z, "smooth_quartz" if nervio else "glass")
for i in (-1, 0):
    for k in (-1, 0):
        o(CU + i, P + 15, ZP + k, ORO)
        o(CU + i, P + 14, ZP + k, ORO)
# El paso desde las tragaperras: se abre el testero en tres huecos, entre dos pilares.
for u in (39, 40):
    for z in range(393, 407):
        for y in range(P + 1, P + 9):
            o(u, y, z, (ORO if y in (P + 1, P + 6) else VIGA("y")) if z in (396, 403) and y < P + 7 else VIGA("z") if y == P + 7 else GRANA if y == P + 8 else "air")
for z in (391, 392, 407, 408):  # las jambas, forradas por el lado del salón
    for y in range(P + 1, P + 8):
        o(40, y, z, VIGA("y") if z in (392, 407) else "spruce_planks" if y < P + 3 else VIGA("z") if y in (P + 3, P + 7) else GRANA)
# El suelo: la tarima clara del ala y la alfombra, que se abre en un medallón bajo la cúpula.
for u in range(39, MURO_U + 1):
    for z in range(390, 410):
        d, k = math.hypot(u - CU + 0.5, z + 0.5 - ZP), abs(z + 0.5 - ZP)
        d = math.hypot(u + 0.5 - CU, z + 0.5 - ZP)
        if u < 41 and not 393 <= z <= 406:
            continue
        if u == MURO_U and not paso_s(z):
            continue
        rayo = abs((math.degrees(math.atan2(z + 0.5 - ZP, u + 0.5 - CU)) + 22.5) % 45 - 22.5) * math.pi / 180 * d
        o(u, P, z, "yellow_terracotta" if d < 2.9 or 5.8 <= d < 6.8 else ("red_terracotta" if rayo < 0.55 else GRANA) if d < 5.8 else
          GRANA if k < 2 else "yellow_terracotta" if k < 3 else NEGRO_ if z in (391, 408) or u in (54, 55) else "stripped_oak_log[axis=x]" if z in (393, 406) else "oak_planks")
banco(CU - 2, ZP - 2, True)
# La lámpara: cuatro faroles que cuelgan del centro de la cúpula.
for i, k, baja_ in ((-1, -1, 11), (0, -1, 10), (-1, 0, 10), (0, 0, 11)):
    for y in range(P + baja_ + 1, P + 14):
        o(CU + i, y, ZP + k, "iron_chain[axis=y]")
    o(CU + i, P + baja_, ZP + k, "lantern[hanging=true]")
# Plantas en los rincones y faroles de pared.
for u, z in ((41, 391), (54, 391), (41, 408), (54, 408)):
    o(u, P + 1, z, TABLA)
    o(u, P + 2, z, "flowering_azalea_leaves" + HOJA)
    o(u, P + 3, z, "azalea_leaves" + HOJA)
for z in (392, 400, 407):
    for u in (42, 48, 53):
        L.si_libre(-1 - u, P + (3 if z != 400 else 5), z, "light[level=15]")
        L.si_libre(-1 - u, P + 6, z, "light[level=14]")
# El jardín que queda: la fuente, entre los dos cuadros de setos, y farolas en la puerta.
fuente(-66, 400)
for u in range(59, 73):
    for z in range(394, 406):
        if 4 <= math.hypot(-1 - u + 66.5, z + 0.5 - 400) < 5.2 and 396 < z < 403:
            o(u, P, z, LOSA["borde"])
for z in (396, 403):  # entre las dos puertas
    o(58, P + 1, z, "smooth_quartz")
    o(58, P + 2, z, "azalea_leaves" + HOJA)
    o(58, P + 3, z, "flowering_azalea_leaves" + HOJA)
    camina[pisa(58, z)] = False
for i, x in enumerate((-45.75, -50.25)):  # con la espalda en la pared: el mueble sobresale entero, dos bloques, y se ve también de lado
    maquina("cohetes", x, P + 1, 392.2, 0)
    maquina("torres", x, P + 1, 407.8, 180)
    maquina("garras", -53.8, P + 1, 397.75 + 4.5 * i, 270)

# --- Jardín del este: la pista de la carrera de cerdos ----------------------------------------------------------------------------------------------------
# Salen junto a la meta, bajo el palco; saltan dos vallas y cruzan el barro, dan la vuelta a su poste y vuelven.
META_X, FONDO_X, CALLE0 = 48, 74, 394
VALLAS, BARRO, VUELTA = (56, 66), range(60, 63), 72.5
for x in range(43, 78):
    for z in range(386, 416):
        for y in range(P + 1, P + 14):
            if hay(x, y, z):
                L.pon(x, y, z, "air")
        a, b = idx(x, z)
        ocupado[a, b], SUELO[a, b], mojado[a, b] = True, P, False
        jardin_ = z < 388 or z > 412 or x > 74 and 393 < z < 406 and x < 76
        L.pon(x, P, z, "grass_block" if jardin_ else "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite")
        camina[a, b] = not jardin_
        if z in (386, 415):
            L.pon(x, P + 1, z, pz.mezcla(rng, SETO) + HOJA)
        elif z in (387, 413, 414):
            macizo_flores(x, z, ["red_tulip", "white_tulip"])
TINTE_CALLE = ("red", "blue", "yellow", "lime", "orange", "purple")
for x in range(META_X - 3, FONDO_X + 2):
    for k in range(12):
        paja, tinte = META_X - 2 <= x < META_X, f"{TINTE_CALLE[k // 2]}_concrete"  # esperan sobre paja, con el color de su calle delante
        L.pon(x, P, CALLE0 + k, "hay_block[axis=y]" if paja else tinte if x == META_X - 3 else "soul_soil" if x in BARRO or x in (BARRO[0] - 1, BARRO[-1] + 1) and (7 * k + 3 * x) % 5 < 2 else ("coarse_dirt", "packed_mud")[(k // 2) % 2])
    for z in (CALLE0 - 1, CALLE0 + 12):
        L.pon(x, P, z, "red_concrete" if x // 2 % 2 else "white_concrete")  # el piano, como en los circuitos
        if x > META_X:  # detrás de la meta queda un paso de tres a cada lado: quien caiga a la pista puede salir
            L.pon(x, P + 1, z, "pale_oak_fence")
for k in range(12):
    for x in (META_X, META_X + 1):
        L.pon(x, P, CALLE0 + k, "white_concrete" if (x + k) % 2 else "black_concrete")
    for x in VALLAS:
        L.pon(x, P + 1, CALLE0 + k, "smooth_quartz_slab[type=bottom]" if k % 2 else "red_nether_brick_slab[type=bottom]")
    L.pon(META_X - 4, P + 1, CALLE0 + k, "pale_oak_fence")
for z in (CALLE0 - 1, CALLE0 + 12):  # la meta: dos postes a cuadros y sin travesaño, que taparía la llegada desde el palco
    for y in range(P + 1, P + 5):
        L.pon(META_X, y, z, "quartz_pillar[axis=y]")
    for x in (META_X, META_X + 1):
        for y in (P + 5, P + 6):
            L.pon(x, y, z, "white_concrete" if (x + y) % 2 else "black_concrete")
        L.pon(x, P + 7, z, ORO)
    L.pon(META_X + 1, P + 1, z, "quartz_pillar[axis=y]")
    for y in range(P + 2, P + 5):
        L.pon(META_X + 1, y, z, "quartz_pillar[axis=y]")
for k in range(13):  # el muro del fondo: el color de cada calle
    z = CALLE0 - 1 + k
    L.pon(FONDO_X + 2, P + 1, z, "smooth_quartz")
    L.pon(FONDO_X + 2, P + 2, z, f"{TINTE_CALLE[min(k // 2, 5)]}_concrete")
    L.pon(FONDO_X + 2, P + 3, z, "smooth_quartz_slab[type=bottom]")
# Sobre el muro, un cerdo con gorra de carreras que asoma: se ve desde el palco, la grada y la puerta del Casino. Cada letra, un bloque.
CERDO = ("..rrwrrwrr..", "..rrwrrwrr..", ".OOOOOOOOOO.", "oppppppppppo", "oWNppppppNWo", ".pppssssppp.", ".pppnssnppp.", ".pppssssppp.", ".pppppppppp.")
CARA = {"r": "red_wool", "w": "white_wool", "O": ORO, "p": "cherry_planks", "o": "stripped_cherry_log[axis=y]", "W": "white_concrete", "N": "black_concrete", "s": "stripped_cherry_log[axis=y]", "n": "mangrove_planks"}
for j, fila in enumerate(CERDO):
    for i, c in enumerate(fila):
        y, z = P + 3 + len(CERDO) - 1 - j, CALLE0 + i
        if c == ".":
            continue
        for x in (FONDO_X + 2, FONDO_X + 3):
            L.pon(x, y, z, CARA[c] if x == FONDO_X + 2 or c in "rwOo" else "cherry_planks")
        if c in "sn":  # el hocico sale un bloque
            L.pon(FONDO_X + 1, y, z, CARA[c])
        if c == "O" and 1 < i < 10:  # la visera
            L.pon(FONDO_X + 1, y, z, "red_wool_slab[type=bottom]")
# La grada, con un toldo que deja ver el cartel entero de pie en la última fila. Entre ella y la valla quedan tres bloques libres, sin ningún pilar en las puntas.
GRADA_Z, BOCA = CALLE0 + 16, range(56, 60)  # la primera fila y el pasadizo que la cruza, a continuación del camino del sur
MURO_Z = GRADA_Z + 4
for k in range(4):
    for x in range(51, 72):
        for y in range(P + 1, P + 1 + k):
            L.pon(x, y, GRADA_Z + k, "smooth_quartz")
        L.pon(x, P + 1 + k, GRADA_Z + k, "mangrove_stairs[facing=south,half=bottom,shape=straight]")
for x in range(50, 73):
    for y in range(P + 1, P + 6):
        L.pon(x, y, MURO_Z, TABLA if y < P + 5 else "smooth_quartz")
    for n, (y, z) in enumerate(((P + 9, 0), (P + 9, 1), (P + 10, 2), (P + 10, 3), (P + 11, 4), (P + 11, 5))):
        L.pon(x, y, GRADA_Z - 1 + z, "red_wool" if (x // 2) % 2 else "white_wool")
for x in (50, 57, 65, 72):
    for y in range(P + 6, P + 11):
        L.pon(x, y, MURO_Z, "quartz_pillar[axis=y]")
    for y in range(P + 1, P + 9) if x in (50, 72) else ():
        L.pon(x, y, GRADA_Z, "quartz_pillar[axis=y]")
# El pasadizo: se abre en las dos primeras filas, pasa por debajo de las otras dos y sale al camino por el seto.
for x in range(BOCA[0] - 1, BOCA[-1] + 2):
    for z in range(GRADA_Z, MURO_Z + 2):
        if x in BOCA:
            for y in range(P + 1, P + (3 if z == GRADA_Z + 2 else 4)):
                L.pon(x, y, z, "air")
            L.pon(x, P, z, "smooth_stone" if (x // 2 + z // 2) % 2 else "polished_andesite")
            camina[idx(x, z)] = True
    if x not in BOCA:  # las jambas
        for y in range(P + 1, P + 4):
            L.pon(x, y, MURO_Z, "quartz_pillar[axis=y]")
    L.pon(x, P + 4, MURO_Z, "chiseled_quartz_block" if x in (BOCA[0] - 1, BOCA[-1] + 1) else "smooth_quartz")
    L.pon(x, P + 4, MURO_Z + 1, f"{'white' if x in BOCA[1:3] else 'red'}_wool_slab[type=bottom]")
for x in (BOCA[0] - 1, BOCA[-1] + 1):
    L.pon(x, P + 1, MURO_Z + 1, "smooth_quartz")
    L.pon(x, P + 2, MURO_Z + 1, "lantern[hanging=false]")
L.pon(BOCA[1], P + 3, GRADA_Z + 3, "light[level=14]")
for x, z in ((43, 390), (77, 387)):
    md.farola(L, x, P + 1, z)
# Enfrente de la grada, el cartel: el dibujo lo hace cartel_carrera.py y lo mueve el juego (MarcadorCarrera.java). Detrás se pasa andando.
MARCA, CARTEL = (54, 68), range(P + 8, P + 15)
for x in range(MARCA[0] - 1, MARCA[1] + 2):
    borde_x = x in (MARCA[0] - 1, MARCA[1] + 1)
    for y in CARTEL:
        L.pon(x, y, 390, ORO if borde_x and y in (CARTEL[0], CARTEL[-1]) else VIGA("y") if borde_x else "black_concrete")
        L.pon(x, y, 389, VIGA("y") if borde_x else VIGA("x") if y in (CARTEL[0], CARTEL[-1]) else TABLA)  # la espalda, de madera
    for z in (389, 390, 391):  # el toldo; por delante va la cornisa del cartel
        L.pon(x, CARTEL[-1] + 1, z, f"{'red' if x // 2 % 2 else 'white'}_wool_slab[type=bottom]")
    for y in range(P + 1, CARTEL[0]):  # el telón del podio y, encima, sus bombillas
        L.pon(x, y, 390, VIGA("y") if borde_x else GRANA if y == CARTEL[0] - 1 and x % 2 else "ochre_froglight[axis=y]" if y == CARTEL[0] - 1 else "red_wool" if x % 2 else "red_concrete")
    camina[idx(x, 390)] = False
casino["marcador"] = {"x": (MARCA[0] + MARCA[1] + 1) / 2, "y": CARTEL[0], "z": 391.03, "giro": 0, "ancho": MARCA[1] - MARCA[0] + 1, "alto": len(CARTEL)}
# El podio, debajo: oro, plata y cobre, más altos que la valla para que se vean desde cualquier asiento.
PODIO = ((60, 4, ORO), (57, 3, "iron_block"), (63, 2, "waxed_copper_block"))
for x0, alto, tapa in PODIO:
    for x in range(x0, x0 + 3):
        for z in (391, 392):
            for y in range(alto):
                L.pon(x, P + 1 + y, z, tapa if y == alto - 1 else "smooth_quartz")
            camina[idx(x, z)] = False
for x in range(56, 67):  # delante, cristal en vez de valla, para que se vean los tres escalones
    L.pon(x, P + 1, CALLE0 - 1, "glass_pane" if 56 < x < 66 else "smooth_quartz")
for lado in (-1, 1):
    for dx, z, y, b in ((7, 391, 1, "hay_block[axis=y]"), (7, 391, 2, "hay_block[axis=x]"), (6, 391, 1, "hay_block[axis=x]"), (7, 392, 1, "hay_block[axis=z]"), (7, 392, 2, "lantern[hanging=false]"), (6, 392, 1, "potted_red_tulip")):
        L.pon(61 + lado * dx, P + y, z, b)
        camina[idx(61 + lado * dx, z)] = False
    L.si_libre(61 + lado * 5, P + 6, 392, "light[level=15]")
# Banderas con el color de cada calle, y balas de paja para mirar desde la valla.
for k, x in enumerate((50, 52, 54, 68, 70, 72)):
    L.pon(x, P + 2, CALLE0 - 1, "pale_oak_fence")
    L.pon(x, P + 3, CALLE0 - 1, f"{TINTE_CALLE[k]}_banner[rotation=0]")
for x, y, b in ((71, 1, "hay_block[axis=x]"), (72, 1, "hay_block[axis=x]"), (73, 1, "hay_block[axis=z]"), (72, 2, "hay_block[axis=z]"), (74, 1, "barrel[facing=up]"), (74, 2, "lantern[hanging=false]"),
                (45, 1, "hay_block[axis=x]"), (46, 1, "hay_block[axis=z]"), (45, 2, "lantern[hanging=false]")):
    L.pon(x, P + y, 391, b)
for x in range(46, 77, 6):
    for z in (390, 396, 402, 407):
        L.si_libre(x, P + 6, z, "light[level=13]")
for x in (54, 61, 68):  # faroles bajo el toldo de la grada
    L.pon(x, P + 9, GRADA_Z + 1, "lantern[hanging=true]")
    L.pon(x, P + 8, GRADA_Z + 2, "light[level=14]")
for z in (396, 403):
    L.si_libre(FONDO_X, P + 6, z, "light[level=14]")
# La taquilla, en la pared del ala, bajo un toldo: se apuesta donde se corre.
choca_giro(41.6, 408, -90, 3.9, 1.2, 1, "tablas")
casino["taquilla"] = {"x": 41.6, "y": P + 1, "z": 408, "giro": -90, "tablero": {"x": 40.9, "y": P + 2, "z": 408, "giro": -90}}
for z in range(405, 411):
    for x in (41, 42, 43):
        L.pon(x, P + 7 - (x == 43), z, f"{'red' if z // 2 % 2 else 'white'}_wool_slab[type={'top' if x == 43 else 'bottom'}]")
    L.pon(42, P + 5, z, "light[level=14]")
# El paseo cubierto de al lado (artes.py) pasaba por donde está la pista: aquí recupera las columnas, el larguero y las flores de ese lado, copiados de su gemelo del oeste.
# Entre columna y columna se entra a las carreras. Donde está el cerdo, las costillas descansan en su espalda.
CERDO_Z = range(CALLE0 - 1, CALLE0 + 12)
for z in range(386, 409):
    for x in range(74, 78) if z not in CERDO_Z else ():
        for y in range(P + 1 if z in COSTILLAS else P + 4, P + 12):
            b = L.ver(-1 - x, y, z)
            if "quartz" in b or y > P + 3 and b != "air":  # las plantas del suelo, no: por aquí se pasa
                L.pon(x, y, z, reflejar(b))
                if y == P + 1:
                    camina[idx(x, z)] = False
# El último arco es la portada del paseo y cae delante de la grada: con las patas rectas, bajo el larguero, deja libre la entrada.
for pata, fuera in ((76, (74, 75)), (86, (87, 88))):
    for y in range(P + 1, P + 9):
        for x in fuera:
            L.pon(x, y, COSTILLAS[-1], "air")
        L.pon(pata, y, COSTILLAS[-1], "smooth_quartz" if y in (P + 1, P + 8) else "quartz_pillar[axis=y]")
    camina[idx(pata, COSTILLAS[-1])] = False
camina[idx(74, COSTILLAS[-1])] = camina[idx(75, COSTILLAS[-1])] = True
L.pon(88, P + 1, COSTILLAS[-1], "flowering_azalea")
for z in range(386, 409):
    L.pon(78, P, z, LOSA.get("borde", "borde"))
for z in CERDO_Z:
    L.pon(78, P + 9, z, "quartz_pillar[axis=z]")
    L.pon(77, P, z, "grass_block")
    L.pon(77, P + 1, z, ("azalea", "fern", "flowering_azalea", "fern")[z % 4])
    camina[idx(77, z)] = False
    if z in COSTILLAS:
        for y in range(P + 1, P + 9):
            L.pon(78, y, z, "smooth_quartz" if y == P + 1 else "quartz_pillar[axis=y]")
        camina[idx(78, z)] = False
for j, fila in enumerate(("sss..", "s.s..", "..sss")):  # el rabo
    for i, c in enumerate(fila):
        if c == "s":
            L.pon(78, P + 7 - j, 398 + i, "stripped_cherry_log[axis=y]")
casino["podio"] = [{"x": x0 + 1.5, "y": P + 1 + alto, "z": 392, "alto": alto} for x0, alto, _ in PODIO]
casino["pista"] = {"y": P + 1, "casa": 46.5, "meta": 49, "vuelta": VUELTA, "vallas": [x + 0.5 for x in VALLAS], "alto": 0.5, "barro": [BARRO[0], BARRO[-1] + 1], "z": CALLE0 + 1, "entre": 2, "calles": 6, "grada": GRADA_Z}

# --- Los adornos: esculturas quietas (AdornosCasino.java) --------------------------------------------------------------------------------------------------
adornos = casino["adornos"] = []


def adorno(modelo, x, y, z, giro, escala, lejos=1.5, de_pie=True):
    """`y`: la altura de su base si va de pie o la de su centro si va colgado; en los datos, siempre la del centro del modelo. A escala 1 mide tres bloques."""
    adornos.append({"modelo": modelo, "x": x, "y": round(y + (1.5 * escala if de_pie else 0), 3), "z": round(z, 3), "giro": giro, "escala": escala, "lejos": lejos})


casino["pantallas"] = []
for z, frente, giro in ((386, -1, 180), (414, 1, 0)):  # las dos entradas: a la izquierda de quien llega, los mejores premios; a la derecha, los últimos
    adorno("letrero", 0, P + 16.5, z + frente * 1.02, giro, 4.4, 4, False)
    for x, cual in ((-10 * frente, "mejores"), (10 * frente, "ultimos")):
        adorno(f"pantalla_{cual}", x, P + 1.6, z + frente * 0.52, giro, 3.15, 2.5)
        casino["pantallas"].append({"cual": cual, "x": x, "y": round(P + 1.6, 3), "z": round(z + frente * 0.52, 3), "giro": giro, "escala": 3.15})
for x in (-17, 17):
    adorno("dados", x, P + 1, 385.4, 180 + (18 if x < 0 else -18), 1.1, 1.5)
adorno("vagoneta", -24.1, P + 1, 400, 270, 1.05, 0.8)  # entre las dos La Veta
for x, giro in ((-4.6, 90), (4.6, -90)):
    adorno("cordon", x, P + 1, 382.5, giro, 1.45, 1)
for sg, cual in ((-1, "maquinas"), (1, "mesas")):  # en el canto de cada balcón, mirando al centro
    adorno(cual, sg * 7.86, P + 10.95, 400, 90 if sg > 0 else -90, 1.5, 1, False)
adorno("carreras", 41.3, P + 9.6, 400, -90, 4, 2.5, False)  # sobre la puerta que da a la pista
# A la espalda del marcador, hacia el paseo, el cartel de la carrera: el panel, las letras sobre la cornisa y el cerdo que sale de la herradura (esculpir_cartel_cerdos.py, de donde vienen las escalas).
cx, cy = (MARCA[0] + MARCA[1] + 1) / 2, CARTEL[0]
for pieza, alto, sale, escala, lejos in (("", 3.75, 0.625, 2 / 0.34, 4), ("_casino", 8.85, 0.625, 2 / 0.46, 4), ("_cabeza", 4.565, 2.41, 2.55, 3)):
    adorno(f"cartel_cerdos{pieza}", cx, cy + alto, 389 - sale, 180, round(escala, 3), lejos, False)
for x in (31, 36):
    adorno("botellas", x, P + 2, 409.55, 180, 4 / 3, 0.6)
q_ = casino["premios"]  # la vitrina con los premios mayores de la Megaloot
adorno("expositor", q_["x"], q_["y"], q_["z"], q_["giro"], 1.6, 1.2)
q_["escala"] = 1.6
q_["objetos"] = ["elytra", "netherite_block", "totem_of_undying", "enchanted_golden_apple"]
for sg in (-1, 1):
    adorno("terrazas", sg * 4.94, P + 4.5, 388, 90 if sg > 0 else -90, 0.72, 0.8, False)
