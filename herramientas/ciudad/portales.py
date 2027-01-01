"""Los dos portales de la plaza. El hueco es el mismo en los dos, 5 de ancho y 5 de alto, y se cruza sin saltar: el servidor viaja con quien llega a su centro (Portales.java).
Son pequeños a propósito: el dueño quiere que las letras de CALVOSCRAFT se lean desde la plaza. Ninguno pasa de TOPE: por encima taparían su base a quien acaba de aparecer.

Lo que se ve dentro, por capas, y los rótulos en relieve son modelos: herramientas/generar_portales.py y generar_rotulos.py.
Cada portal usa su propio azar: cambiarlos no mueve nada más de la ciudad.
"""
import math
import random

CENTRO, HUECO = 2.5, 2.7  # altura a la que arranca el medio punto y su radio
TOPE = 8  # la casilla más alta que puede ocupar un portal


def lejania(x, y):
    """A cuánto está una casilla del eje del arco: por debajo del arranque, las jambas."""
    return abs(x) if y <= CENTRO else math.hypot(x, y - CENTRO)


class Sitio:
    """El lienzo visto desde el portal: x a la derecha, y desde el suelo (1, lo primero que se pisa), z hacia quien llega."""

    def __init__(self, L, cx, cz, suelo, semilla):
        self.L, self.cx, self.cz, self.suelo, self.azar = L, cx, cz, suelo, random.Random(semilla)

    def pon(self, x, y, z, b):
        if y <= TOPE:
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
        return lejania(x, y) <= HUECO and y >= 1 and -4 <= z <= 5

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
    for x in range(-6, 7):
        for z in range(-3, 5):
            q = (abs(x) / 6.2) ** 2 + ((z - 0.5) / 4) ** 2
            if q > 1:
                continue
            ancho = 1.5 + 0.5 * math.sin(z * 1.3)
            s.pon(x, 0, z, s.uno(centro if abs(x + 0.3 * math.sin(z)) <= ancho else orilla if q < 0.72 or s.azar.random() < 0.45 else borde))


# --- Mundo Salvaje: la puerta de piedra que el bosque se ha quedado --------------------------------------------------
PIEDRA = [("stone_bricks", 6), ("mossy_stone_bricks", 3), ("cracked_stone_bricks", 1)]
DOVELA = [("smooth_sandstone", 1)]
CLAVE = [("cut_sandstone", 1)]
MUSGO = [("mossy_cobblestone", 3), ("mossy_stone_bricks", 3), ("moss_block", 2)]
HOJAS = [("oak_leaves", 7), ("jungle_leaves", 3), ("azalea_leaves", 7), ("flowering_azalea_leaves", 3)]
MATAS = [("fern", 5), ("short_grass", 4), ("bush", 2), ("cornflower", 2), ("lily_of_the_valley", 2), ("blue_orchid", 2), ("oxeye_daisy", 1), ("firefly_bush", 2)]


def esquinas(s, escalera, z0, z1):
    """Peldaños del revés en los rincones del medio punto: así la curva sale redonda."""
    for z in range(z0, z1 + 1):
        s.pon(2, 5, z, f"{escalera}[facing=east,half=top,shape=straight]")
        s.pon(-2, 5, z, f"{escalera}[facing=west,half=top,shape=straight]")


def arco_antiguo(s):
    for x in range(-5, 6):
        for y in range(1, 8):
            d = lejania(x, y)
            if d <= HUECO:
                continue
            alto = y > CENTRO
            paso = math.atan2(y - CENTRO, x) * 4 if alto else y  # de dovela en dovela
            clara = math.floor(paso / 1.55) % 2 == 0
            if d <= HUECO + 1:  # el arco de dentro, rehundido: piedra clara
                for z in range(-1, 1):
                    s.pon(x, y, z, "chiseled_sandstone" if y == 3 else s.uno(DOVELA if clara else CLAVE))
            elif d <= HUECO + 2:  # el de fuera, con más fondo: piedra gris con musgo
                for z in range(-2, 2):
                    s.pon(x, y, z, s.uno(PIEDRA if clara else MUSGO))
    esquinas(s, "smooth_sandstone_stairs", -1, 0)
    for z in (-3, 2):  # la clave, que sobresale, y el zócalo
        s.pon(0, 6, z, "chiseled_sandstone")
        for x in (-4, 4):
            s.pon(x, 1, z, f"mossy_stone_brick_stairs[facing={'north' if z > 0 else 'south'},half=bottom,shape=straight]")
            s.pon(x, 3, z, "stone_brick_slab[type=top]")  # la imposta: donde la jamba pasa a ser arco


def salvaje(s):
    alfombra(s, [("rooted_dirt", 4), ("coarse_dirt", 3), ("mossy_cobblestone", 1)], [("moss_block", 7), ("grass_block", 2), ("mossy_cobblestone", 1)], [("mossy_stone_bricks", 3), ("stone_bricks", 3), ("polished_andesite", 2)])
    arco_antiguo(s)
    corteza = lambda i, j, k: "moss_block" if j <= 5 and s.azar.random() < 0.05 else "oak_wood[axis=y]"
    # Dos robles jóvenes que nacen a los lados y se dan la mano por encima.
    s.rama([(5.6, 0, 0, 1.2), (5.9, 2, -0.2, 0.95), (5.7, 4, -0.4, 0.85), (4.4, 5.9, 0, 0.8), (2.4, 7.3, -0.3, 0.75), (0.2, 7.8, -0.4, 0.6)], corteza)
    s.rama([(-5.5, 0, 0.1, 1.1), (-5.9, 2, 0.1, 0.9), (-5.6, 4, -0.3, 0.8), (-4.2, 6, -0.3, 0.75), (-2.2, 7.4, -0.5, 0.65)], corteza)
    for puntos in ([(5.4, 1, 1, 0.65), (5.2, 0.6, 2.2, 0.5)], [(6.6, 1, 0.4, 0.6), (7.2, 0.6, 1.2, 0.5)], [(-5.6, 1, 1, 0.65), (-5.4, 0.6, 2.2, 0.5)], [(-5.8, 1, -1, 0.6), (-5.6, 0.6, -2, 0.5)]):  # raíces
        s.rama(puntos, corteza)
    for x, y, z, rx, ry, rz in ((4.8, 7, -0.4, 2.6, 1.5, 2.5), (1.4, 7.6, -0.5, 2.6, 1.1, 2.3), (-2, 7.5, -0.5, 2.6, 1.1, 2.3), (-5, 6.8, 0, 2.5, 1.5, 2.4), (6.7, 5.9, -0.6, 1.9, 1.4, 2), (-6.7, 5.6, 0.4, 1.8, 1.3, 1.8)):
        s.copa(x, y, z, rx, ry, rz, HOJAS)
    for x in range(-3, 4):  # delante y detrás, sitio para el rótulo
        for y in range(6, 9):
            for z in (-5, -4, -3, 2, 3, 4):
                if s.ver(x, y, z).split("[")[0].endswith("_leaves"):
                    s.pon(x, y, z, "air")
    # Cortinas de hojas y bayas que cuelgan de la copa por los lados; por el centro queda libre el rótulo.
    for x in range(-9, 10):
        for z in range(-4, 5):
            techo = next((y for y in range(4, 9) if s.ver(x, y, z).split("[")[0].endswith("_leaves")), None)
            if techo is None or abs(x) <= 4 and z > 0 or s.hueco(x, techo - 1, z):
                continue
            t = s.azar.random()
            if t < 0.14:
                largo = s.azar.randint(1, 2)
                for j in range(1, largo + 1):
                    if not s.libre(x, techo - j, z):
                        break
                    s.pon(x, techo - j, z, f"cave_vines[age=25,berries=true]" if j == largo or not s.libre(x, techo - j - 1, z) else "cave_vines_plant[berries=false]")
            elif t < 0.18:
                s.si_libre(x, techo - 1, z, "spore_blossom")
            elif t < 0.36:
                s.si_libre(x, techo - 1, z, s.uno(HOJAS) + "[persistent=true]")
    # Al pie: helechos y flores, sin estrechar la senda.
    for x in range(-7, 8):
        for z in range(-3, 5):
            if abs(x) > 2 and s.ver(x, 0, z).split("[")[0] in ("moss_block", "grass_block") and s.libre(x, 1, z) and s.azar.random() < 0.55:
                s.pon(x, 1, z, s.uno(MATAS))
    for x, z in ((-4, 3), (4, 3)):
        if s.ver(x, 0, z).split("[")[0] in ("moss_block", "grass_block"):
            s.pon(x, 1, z, "flowering_azalea" if x < 0 else "azalea")
    # Faroles que cuelgan de la copa, y luz entre las hojas para que de noche se vea el arco.
    for x, z in ((-5, 2), (5, 2), (-5, -3), (5, -3)):
        techo = next((y for y in range(5, 9) if s.ver(x, y, z).split("[")[0].endswith(("_leaves", "_wood"))), None)
        if techo:
            for j in range(5, techo):
                s.pon(x, j, z, "iron_chain[axis=y]")
            s.pon(x, 4, z, "lantern[hanging=true]")
    for x, y, z in ((0, 8, 3), (-5, 5, 3), (5, 5, 3), (0, 7, -4), (-4, 5, -4), (4, 5, -4), (-3, 2, 4), (3, 2, 4)):
        s.si_libre(x, y, z, "light[level=13]")


# --- Tu Parcela: una casita blanca con la puerta siempre abierta -------------------------------------------------------
VIGA = "stripped_oak_wood"
ROSAL = [("azalea_leaves", 4), ("flowering_azalea_leaves", 5), ("cherry_leaves", 3)]
JARDIN = [("allium", 2), ("oxeye_daisy", 3), ("pink_tulip", 3), ("white_tulip", 3), ("cornflower", 2), ("azure_bluet", 2), ("short_grass", 2)]


def parcela(s):
    alfombra(s, [("smooth_sandstone", 2), ("cut_sandstone", 2)], [("grass_block", 6), ("moss_block", 1)], [("polished_andesite", 2), ("smooth_stone", 1)])
    for x in range(-5, 6):
        for y in range(1, 5 + (6 - abs(x)) // 2):  # hasta la teja: el tejado sube medio bloque por cada uno
            d = lejania(x, y)
            if d <= HUECO:
                continue
            for z in range(-2, 2):
                if d <= HUECO + 1:  # el arco de dentro, rehundido, con marco de madera
                    if z in (-1, 0):
                        s.pon(x, y, z, "stone_bricks" if y == 1 else VIGA + ("[axis=y]" if y <= CENTRO + 1 else "[axis=x]"))
                elif abs(x) == 4 and y == 3:  # ventanas
                    s.pon(x, y, z, "light[level=14]" if z in (-1, 0) else "glass_pane")
                else:
                    s.pon(x, y, z, "stone_bricks" if y == 1 else f"{VIGA}[axis=y]" if abs(x) == 5 and z in (-2, 1) else "white_concrete")
    esquinas(s, "oak_stairs", -1, 0)
    for lado in (-1, 1):
        for i in range(6):  # las dos aguas: teja y, en el alero, tabla
            x, y = lado * (6 - i), 5 + i // 2
            for z in range(-3, 3):
                fuera = z in (-3, 2)
                if i % 2 == 0:
                    s.pon(x, y, z, f"{'oak' if fuera else 'brick'}_slab[type=bottom]")
                    if fuera:
                        s.pon(x, y - 1, z, "oak_slab[type=top]")
                else:
                    s.pon(x, y, z, "oak_planks" if fuera else "bricks")
        for z, cara in ((2, "south"), (-3, "north")):  # una jardinera bajo cada ventana
            s.pon(lado * 4, 2, z, "moss_block")
            s.pon(lado * 4, 1, z, f"{VIGA}[axis=y]")
            s.pon(lado * 4, 3, z, s.uno([("pink_tulip", 2), ("allium", 1), ("oxeye_daisy", 2)]))
    for z in range(-3, 3):  # la cumbrera
        s.pon(0, 8, z, f"{'oak' if z in (-3, 2) else 'brick'}_slab[type=bottom]")
        s.pon(0, 7, z, "oak_planks" if z in (-3, 2) else "white_concrete")
    for y in range(6, 9):  # la chimenea
        s.pon(4, y, -1, "bricks" if y < 8 else "stone_brick_slab[type=bottom]")
    # El rosal: sube por una esquina y asoma en la otra.
    for z in (2, -3):
        m = 1 if z > 0 else -1
        for x in range(-6, 7):
            for y in range(1, 6):
                lado, d = x * m, lejania(x, y)
                if (lado <= -5 and y <= 4 or lado < 0 and 3.4 < d <= 4.5 and y >= 4 or lado >= 5 and 3 <= y <= 4) and s.azar.random() < 0.85:
                    s.si_libre(x, y, z, s.uno(ROSAL) + "[persistent=true]")
    # El jardín de la entrada: valla, flores y dos faroles.
    for lado in (-1, 1):
        for x in range(4, 7):
            for z in range(2, 5):
                if s.libre(lado * x, 1, z):
                    s.pon(lado * x, 0, z, "grass_block")
                    s.pon(lado * x, 1, z, s.uno(JARDIN) if x < 6 and z < 4 else "birch_fence")
        s.pon(lado * 3, 1, 4, "birch_fence")
        s.pon(lado * 3, 2, 4, "lantern[hanging=false]")
    for x, y, z in ((0, 6, 3), (-5, 4, 3), (5, 4, 3), (0, 6, -4), (-5, 4, -4), (5, 4, -4)):
        s.si_libre(x, y, z, "light[level=13]")


#: Nombre, altura a la que va el centro del rótulo, cuánto se separa del centro por delante y por detrás, y su ancho.
ROTULOS = {"salvaje": ("MUNDO SALVAJE", 6.75, 2.1, 3.1, 5.6), "parcela": ("TU PARCELA", 6.0, 3.0, 4.0, 4.5)}
ESCALA = 5 / 7  # el paisaje está pintado para un hueco de 7 x 7 (generar_portales.py)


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
        meta["figuras"].append({"m": f"portal/{tipo}{modelo}", "x": x, "y": round(y + 4.5 * ESCALA, 2), "z": round(z - (0.59 if modelo else 0), 2), "giro": 0, "e": round(3 * ESCALA, 3), "modo": modo, "vista": 1.6, **({"tramo": 0.6} if modelo else {})})
