"""Los dos portales de la plaza. El hueco es el mismo en los dos, 7 de ancho y 7 de alto, y se cruza sin saltar: el servidor viaja con quien llega a su centro (Portales.java).
Ninguno pasa de 12 bloques de alto: por encima taparían el letrero de CALVOSCRAFT a quien acaba de aparecer.

Lo que se ve dentro, por capas, y los rótulos en relieve son modelos: herramientas/generar_portales.py y generar_rotulos.py.
Cada portal usa su propio azar: cambiarlos no mueve nada más de la ciudad.
"""
import math
import random

CENTRO, HUECO = 3.5, 3.7  # altura a la que arranca el medio punto y su radio


def lejania(x, y):
    """A cuánto está una casilla del eje del arco: por debajo del arranque, las jambas."""
    return abs(x) if y <= CENTRO else math.hypot(x, y - CENTRO)


class Sitio:
    """El lienzo visto desde el portal: x a la derecha, y desde el suelo (1, lo primero que se pisa), z hacia quien llega."""

    def __init__(self, L, cx, cz, suelo, semilla):
        self.L, self.cx, self.cz, self.suelo, self.azar = L, cx, cz, suelo, random.Random(semilla)

    def pon(self, x, y, z, b):
        self.L.pon(self.cx + x, self.suelo + y, self.cz + z, b)

    def ver(self, x, y, z):
        return self.L.ver(self.cx + x, self.suelo + y, self.cz + z)

    def libre(self, x, y, z):
        return self.L.libre(self.cx + x, self.suelo + y, self.cz + z)

    def si_libre(self, x, y, z, b):
        if self.libre(x, y, z):
            self.pon(x, y, z, b)
            return True
        return False

    def uno(self, lista):
        nombres, pesos = zip(*lista)
        return self.azar.choices(nombres, pesos)[0]

    def hueco(self, x, y, z):
        return lejania(x, y) <= HUECO and y >= 1 and -4 <= z <= 6

    def rama(self, puntos, madera):
        """Un tronco que pasa por esos puntos: (x, y, z, radio)."""
        for (x0, y0, z0, r0), (x1, y1, z1, r1) in zip(puntos, puntos[1:]):
            n = max(2, round(math.dist((x0, y0, z0), (x1, y1, z1)) * 3))
            for t in range(n + 1):
                q = t / n
                x, y, z, r = (a + (b - a) * q for a, b in zip((x0, y0, z0, r0), (x1, y1, z1, r1)))
                m = math.ceil(r)
                for i in range(round(x) - m, round(x) + m + 1):
                    for j in range(round(y) - m, round(y) + m + 1):
                        for k in range(round(z) - m, round(z) + m + 1):
                            # Con surcos que suben en espiral: sin ellos, un tronco gordo parece una pared.
                            surco = 0.22 * r * math.cos(4 * math.atan2(k - z, i - x) + j * 0.55) if r > 1 else 0
                            if math.dist((i, j, k), (x, y, z)) <= r + surco and j >= 1 and not self.hueco(i, j, k):
                                self.pon(i, j, k, madera(i, j, k))

    def copa(self, x, y, z, rx, ry, rz, hojas, claro=0.08):
        """Una mata de hojas, redonda por arriba y casi plana por abajo."""
        for i in range(math.floor(x - rx), math.ceil(x + rx) + 1):
            for j in range(math.floor(y - ry), math.ceil(y + ry) + 1):
                for k in range(math.floor(z - rz), math.ceil(z + rz) + 1):
                    h = (j - y) / (ry if j >= y else ry * 0.55)
                    q = ((i - x) / rx) ** 2 + h * h + ((k - z) / rz) ** 2
                    if q <= 1 - 0.28 * self.azar.random() and not (q > 0.6 and self.azar.random() < claro):
                        self.si_libre(i, j, k, self.uno(hojas) + "[persistent=true]")


def alfombra(s, centro, orilla, borde):
    """El suelo de delante: una elipse que se deshace por los bordes, con la senda que entra en el arco."""
    for x in range(-8, 9):
        for z in range(-4, 7):
            q = (abs(x) / 8.2) ** 2 + ((z - 1) / 5.4) ** 2
            if q > 1:
                continue
            ancho = 2.3 + 0.5 * math.sin(z * 1.3)
            s.pon(x, 0, z, s.uno(centro if abs(x + 0.4 * math.sin(z)) <= ancho else orilla if q < 0.72 or s.azar.random() < 0.45 else borde))


# --- Mundo Salvaje: la puerta de piedra que el bosque se ha quedado --------------------------------------------------
PIEDRA = [("stone_bricks", 6), ("mossy_stone_bricks", 3), ("cracked_stone_bricks", 1)]
DOVELA = [("smooth_sandstone", 1)]
CLAVE = [("cut_sandstone", 1)]
MUSGO = [("mossy_cobblestone", 3), ("mossy_stone_bricks", 3), ("moss_block", 2)]
HOJAS = [("oak_leaves", 7), ("jungle_leaves", 3), ("azalea_leaves", 7), ("flowering_azalea_leaves", 3)]
MATAS = [("fern", 5), ("short_grass", 4), ("bush", 2), ("cornflower", 2), ("lily_of_the_valley", 2), ("blue_orchid", 2), ("oxeye_daisy", 1), ("firefly_bush", 2)]


def esquinas(s, escalera, z0, z1):
    """Peldaños del revés en los rincones del medio punto: así la curva sale redonda."""
    for x, y in ((3, 6), (2, 7)):
        for z in range(z0, z1 + 1):
            s.pon(x, y, z, f"{escalera}[facing=east,half=top,shape=straight]")
            s.pon(-x, y, z, f"{escalera}[facing=west,half=top,shape=straight]")


def arco_antiguo(s):
    for x in range(-7, 8):
        for y in range(1, 11):
            d = lejania(x, y)
            if d <= HUECO:
                continue
            alto = y > CENTRO
            paso = math.atan2(y - CENTRO, x) * 5.2 if alto else y  # de dovela en dovela
            clara = math.floor(paso / 1.55) % 2 == 0
            if d <= HUECO + 1:  # el arco de dentro, rehundido: piedra clara
                for z in range(-2, 2):
                    s.pon(x, y, z, "chiseled_sandstone" if y == 3 else s.uno(DOVELA if clara else CLAVE))
            elif d <= HUECO + 2.1:  # el de fuera, con más fondo: piedra gris con musgo
                for z in range(-3, 3):
                    s.pon(x, y, z, s.uno(PIEDRA if clara else MUSGO))
    esquinas(s, "smooth_sandstone_stairs", -2, 1)
    for z in (-4, 3):  # la clave, que sobresale, y el zócalo
        s.pon(0, 8, z, "chiseled_sandstone")
        for x in (-5, 5):
            s.pon(x, 1, z, "mossy_stone_bricks")
            s.pon(x, 2, z, f"mossy_stone_brick_stairs[facing={'north' if z > 0 else 'south'},half=bottom,shape=straight]")
    for x in (-5, 5):  # la imposta: donde la jamba pasa a ser arco
        for z in (-4, 3):
            s.pon(x, 4, z, "stone_brick_slab[type=top]")


def salvaje(s):
    alfombra(s, [("rooted_dirt", 4), ("coarse_dirt", 3), ("mossy_cobblestone", 1)], [("moss_block", 7), ("grass_block", 2), ("mossy_cobblestone", 1)], [("mossy_stone_bricks", 3), ("stone_bricks", 3), ("polished_andesite", 2)])
    arco_antiguo(s)
    corteza = lambda i, j, k: "moss_block" if j <= 7 and s.azar.random() < 0.05 else "oak_wood[axis=y]"
    # Dos robles que nacen a los lados y se dan la mano por encima.
    s.rama([(7.3, 0, 0, 1.75), (7.9, 2, -0.2, 1.35), (7.9, 4.5, -0.5, 1.15), (7, 7, 0.1, 1.1), (5, 9, 0.5, 1.05), (2, 10, 0.3, 0.95), (-1.5, 10.6, -0.2, 0.8)], corteza)
    s.rama([(-7.1, 0, 0.2, 1.6), (-7.8, 2, 0.2, 1.25), (-7.6, 4.5, -0.3, 1.05), (-6.7, 6.8, -0.5, 1), (-4.8, 8.8, 0.1, 0.95), (-1.8, 9.9, 0.7, 0.85), (1.6, 10.7, 0.4, 0.7)], corteza)
    s.rama([(7.6, 5.4, 0, 0.9), (9.2, 7.4, -0.6, 0.8), (9.6, 9, -1, 0.65)], corteza)
    s.rama([(-7.3, 5.4, -0.3, 0.85), (-9, 7.2, 0.4, 0.75), (-9.4, 8.6, 0.8, 0.6)], corteza)
    # Raíces que asoman alrededor del tronco.
    for puntos in (
        [(6.6, 1.4, 1, 0.8), (6, 0.7, 2.8, 0.7), (6.4, 0.1, 4.2, 0.55)], [(8.4, 1.4, 1, 0.8), (9.2, 0.5, 2.6, 0.6), (9, 0, 3.6, 0.5)], [(8, 1.4, -1.2, 0.8), (7.4, 0.4, -3, 0.6)],
        [(-6.6, 1.4, 1.2, 0.8), (-6.2, 0.6, 2.8, 0.7), (-7, 0, 4.2, 0.5)], [(-8.4, 1.3, 0.8, 0.7), (-9.2, 0.3, 2.2, 0.55)], [(-7.6, 1.4, -1.2, 0.8), (-7, 0.4, -3, 0.6)],
    ):
        s.rama(puntos, corteza)
    for x in (-3, 3):  # dos brazos salen de la rama y sujetan el rótulo
        for z in range(0, 3):
            s.pon(x, 11, z, "oak_wood[axis=z]")
    for x, y, z, rx, ry, rz in ((6.2, 10, -0.5, 3.7, 2.1, 3.6), (1.8, 10.7, -0.7, 3.7, 1.8, 3.6), (-2.8, 10.6, -0.6, 3.6, 1.8, 3.5), (-6.5, 9.4, 0, 3.5, 2.2, 3.4), (9.6, 8.4, -0.9, 2.7, 2, 2.8), (-9.5, 7.9, 0.6, 2.5, 1.9, 2.6), (6.6, 9.6, 2.6, 2.4, 1.5, 1.8), (-6.8, 9, 2.8, 2.2, 1.4, 1.7)):
        s.copa(x, y, z, rx, ry, rz, HOJAS)
    for x in range(-4, 5):  # delante y detrás, sitio para el rótulo
        for y in range(9, 11):
            for z in (-6, -5, -4, 3, 4, 5):
                if s.ver(x, y, z).split("[")[0].endswith("_leaves"):
                    s.pon(x, y, z, "air")
    # Cortinas de hojas, bayas y musgo que cuelgan de la copa por los lados; por el centro queda libre el rótulo.
    for x in range(-12, 13):
        for z in range(-5, 6):
            techo = next((y for y in range(5, 13) if s.ver(x, y, z).split("[")[0].endswith("_leaves")), None)
            if techo is None or abs(x) <= 5 and z > 0 or s.hueco(x, techo - 1, z):
                continue
            t = s.azar.random()
            if t < 0.16:
                largo = s.azar.randint(1, 3)
                for j in range(1, largo + 1):
                    if not s.libre(x, techo - j, z):
                        break
                    s.pon(x, techo - j, z, f"cave_vines[age=25,berries=true]" if j == largo or not s.libre(x, techo - j - 1, z) else f"cave_vines_plant[berries={'true' if s.azar.random() < 0.4 else 'false'}]")
            elif t < 0.24:
                s.si_libre(x, techo - 1, z, "spore_blossom")
            elif t < 0.5:
                for j in range(1, s.azar.randint(2, 4)):
                    if not s.si_libre(x, techo - j, z, s.uno(HOJAS) + "[persistent=true]"):
                        break
    # Al pie: helechos, flores y setas, sin estrechar la senda.
    for x in range(-10, 11):
        for z in range(-4, 7):
            if abs(x) > 3 and s.ver(x, 0, z).split("[")[0] in ("moss_block", "grass_block") and s.libre(x, 1, z) and s.azar.random() < 0.62:
                s.pon(x, 1, z, s.uno(MATAS))
    for x, z in ((-5, 4), (5, 4), (8, 5), (-8, 3)):
        if s.ver(x, 0, z).split("[")[0] in ("moss_block", "grass_block"):
            s.pon(x, 1, z, s.uno([("flowering_azalea", 2), ("azalea", 1)]))
    # Faroles que cuelgan de la copa, y luz entre las hojas para que de noche se vea el arco.
    for x, z in ((-6, 4), (6, 4), (-6, -4), (6, -4)):
        techo = next((y for y in range(6, 13) if s.ver(x, y, z).split("[")[0].endswith(("_leaves", "_wood"))), None)
        if techo:
            for j in range(6, techo):
                s.pon(x, j, z, "iron_chain[axis=y]")
            s.pon(x, 5, z, "lantern[hanging=true]")
    for x, y, z in ((0, 11, 4), (-4, 11, 4), (4, 11, 4), (-7, 7, 4), (7, 7, 4), (0, 9, -5), (-6, 7, -5), (6, 7, -5), (-4, 3, 5), (4, 3, 5)):
        s.si_libre(x, y, z, "light[level=14]")


# --- Tu Parcela: una casita blanca con la puerta siempre abierta -------------------------------------------------------
VIGA = "stripped_oak_wood"
ROSAL = [("azalea_leaves", 4), ("flowering_azalea_leaves", 5), ("cherry_leaves", 3)]
JARDIN = [("allium", 2), ("oxeye_daisy", 3), ("pink_tulip", 3), ("white_tulip", 3), ("cornflower", 2), ("azure_bluet", 2), ("short_grass", 2)]


def parcela(s):
    alfombra(s, [("smooth_sandstone", 2), ("cut_sandstone", 2)], [("grass_block", 6), ("moss_block", 1)], [("polished_andesite", 2), ("smooth_stone", 1)])
    cubierta = lambda x: 7 + (9 - abs(x)) // 2  # la casilla más alta bajo la teja: el tejado sube medio bloque por cada uno
    for x in range(-7, 8):
        for y in range(1, cubierta(x) + 1):
            d = lejania(x, y)
            if d <= HUECO:
                continue
            for z in range(-3, 3):
                if d <= HUECO + 1:  # el arco de dentro, rehundido, con marco de madera por las dos caras
                    if z not in (-3, 2):
                        s.pon(x, y, z, "stone_bricks" if y == 1 else VIGA + ("[axis=y]" if y <= CENTRO else "[axis=x]") if z in (-2, 1) else "smooth_quartz")
                    continue
                if abs(x) == 6 and y in (3, 4):  # ventanas
                    s.pon(x, y, z, "light[level=14]" if z not in (-3, 2) else "glass_pane")
                    continue
                s.pon(x, y, z, "stone_bricks" if y == 1 else f"{VIGA}[axis=y]" if abs(x) == 5 or abs(x) == 7 and z in (-3, 2) else f"{VIGA}[axis=x]" if y == 7 and abs(x) == 6 else "white_concrete")
    esquinas(s, "oak_stairs", -2, 1)
    for lado in (-1, 1):
        for i in range(10):  # las dos aguas, con alero: teja y, en los hastiales, una tabla
            x, y = lado * (9 - i), 8 + i // 2
            for z in range(-5, 5):
                fuera = z in (-5, -4, 3, 4)  # el alero, de tabla; sobre la casa, teja
                if i % 2 == 0:
                    s.pon(x, y, z, f"{'oak' if fuera else 'brick'}_slab[type=bottom]")
                    if fuera and i != 6:  # bajo la sexta fila se mete la esquina del rótulo
                        s.pon(x, y - 1, z, "oak_slab[type=top]")
                else:
                    s.pon(x, y, z, "oak_planks" if fuera else "bricks")
        for z, cara in ((3, "south"), (-4, "north")):
            for x in (5, 7):  # contraventanas
                for y in (3, 4):
                    s.pon(lado * x, y, z, f"oak_trapdoor[facing={cara},half=bottom,open=true,powered=false,waterlogged=false]")
            for x in (5, 7):  # jardinera bajo la ventana
                s.pon(lado * x, 2, z, f"oak_trapdoor[facing={cara},half=top,open=false,powered=false,waterlogged=false]")
            s.pon(lado * 6, 2, z, "moss_block")
            s.pon(lado * 6, 1, z, f"{VIGA}[axis=y]")
            s.pon(lado * 6, 3, z, s.uno([("pink_tulip", 2), ("allium", 1), ("oxeye_daisy", 2)]))
    for z in range(-5, 5):  # la cumbrera
        s.pon(0, 13, z, "air")
        s.pon(0, 12, z, "oak_planks" if z in (-5, -4, 3, 4) else "bricks")
        s.pon(0, 11, z, f"{VIGA}[axis=z]")
    for y in range(9, 14):  # la chimenea
        for x in (5, 6):
            for z in (-3, -2):
                s.pon(x, y, z, "bricks" if y < 13 else "stone_brick_slab[type=bottom]")
    # El rosal: sube por una esquina, asoma bajo el rótulo y cae por la otra.
    for z in (3, -4):
        m = 1 if z > 0 else -1
        for x in range(-8, 9):
            for y in range(1, 9):
                lado, d = x * m, lejania(x, y)
                sube = lado <= -7 and y <= 7
                cruza = 4.7 < d <= 5.9 and y >= 5 and abs(lado) <= 5 and (lado < 0 or y >= 6)
                cae = lado >= 7 and 5 <= y <= 7
                if (sube or cruza or cae) and s.azar.random() < 0.85:
                    s.si_libre(x, y, z, s.uno(ROSAL) + "[persistent=true]")
    for lado in (-1, 1):  # entre la casa y el pretil de la plaza quedaba un hueco del que no se podía salir
        for z in (1, 2):
            s.si_libre(lado * 8, 1, z, s.uno(ROSAL) + "[persistent=true]")
    # El jardín de la entrada: valla, flores y dos faroles.
    for lado in (-1, 1):
        for x in range(5, 9):
            for z in range(3, 6):
                if s.libre(lado * x, 1, z):
                    s.pon(lado * x, 0, z, "grass_block")
                    s.pon(lado * x, 1, z, s.uno(JARDIN) if x < 8 and z < 5 else "birch_fence")
        s.pon(lado * 4, 1, 5, "birch_fence")
        s.pon(lado * 4, 2, 5, "lantern[hanging=false]")
    for x, y, z in ((0, 7, 4), (-7, 6, 4), (7, 6, 4), (-5, 9, 5), (5, 9, 5), (0, 7, -5), (-7, 6, -5), (7, 6, -5)):
        s.si_libre(x, y, z, "light[level=13]")


#: Nombre, altura a la que va el centro del rótulo, cuánto se separa del centro por delante y por detrás, y su ancho.
ROTULOS = {"salvaje": ("MUNDO SALVAJE", 9.15, 3.1, 4.1, 8), "parcela": ("TU PARCELA", 8.85, 3.0, 4.0, 7)}


def construir(L, tipo, cx, cz, suelo, meta):
    """Levanta el portal y anota sus rótulos y el paisaje que se ve dentro. Su centro, `portal_<tipo>`, es donde se viaja."""
    (salvaje if tipo == "salvaje" else parcela)(Sitio(L, cx, cz, suelo, 20270 if tipo == "salvaje" else 20271))
    x, y, z = cx + 0.5, suelo + 1, cz + 0.5
    meta[f"portal_{tipo}"] = {"x": x, "y": y, "z": z}
    nombre, alto, delante, detras, ancho = ROTULOS[tipo]
    for fuera, giro in ((delante, 0), (-detras, 180)):
        meta["neones"].append({"t": nombre, "x": x, "y": round(y + alto - 0.5, 2), "z": round(z + fuera + (0.2 if giro == 0 else -0.2), 2), "giro": giro, "e": 4,
                              "m": {"n": f"rotulo/portal_{tipo}", "x": x, "y": round(y + alto, 2), "z": round(z + fuera, 2), "ancho": ancho}})
    for modelo, modo in (("", ""), ("_nubes", "deriva")):
        meta["figuras"].append({"m": f"portal/{tipo}{modelo}", "x": x, "y": y + 4.5, "z": round(z - (0.95 if modelo else 0), 2), "giro": 0, "e": 3, "modo": modo, "vista": 1.6, **({"tramo": 0.9} if modelo else {})})
