"""Muebles de los edificios: cada local según lo que es, con un pasillo libre desde la puerta hasta la escalera y la salida trasera.

Un local tiene dos alas, a los lados del pasillo: «i» (derecha al entrar) y «d» (izquierda). Dentro de un ala,
u cuenta desde la fachada lateral hacia el pasillo y v desde la puerta hacia el fondo.
Hacia dónde mira algo: d = al pasillo, f = a la fachada lateral, n = a la puerta, s = al fondo.
Los muebles son de PolyDecorations y Toms Server Additions: se ven sin instalar nada.
"""
import re

import moderno as md

GIRO_TSA = {"north": 0, "east": 2, "south": 4, "west": 6}
RELOJ = {"north": "east", "east": "south", "south": "west", "west": "north"}
PASO = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
# Muebles de más de un bloque: (ancho, alto).
TAMANO = {"dresser": (2, 2), "large_cabinet": (2, 3), "cabinet": (2, 2), "shelf": (2, 2), "slim_shelf": (1, 2), "small_dresser": (1, 2), "bench": (2, 1), "park_bench": (2, 1), "sidetable": (2, 1)}


# Lo que se ve en los escaparates (Estantes.java) y las tiendas en las que se compra, con el sitio de quien atiende (Vecinos.java y Mostrador.java).
ESTANTES, PIEZAS, TIENDAS = [], [], {}


def nombre_tsa(mueble, madera):
    if mueble.startswith(("large_", "slim_", "small_")):
        talla, resto = mueble.split("_", 1)
        return f"tsa:{talla}_{madera}_{resto}"
    return f"tsa:{madera}_{mueble}"


class Local:
    """Una planta de un edificio, en coordenadas de su Marco. `y` es la altura del suelo y `techo` lo que hay libre."""

    def __init__(self, M, ancho, fondo, y, techo, madera, rng, neones, reserva=()):
        self.M, self.ancho, self.y, self.techo, self.madera, self.rng, self.neones = M, ancho, y, techo, madera, rng, neones
        self.c0, self.c1 = md.centro(ancho)
        k = md.fondo_escalera(fondo)
        self.pared = 0 if M.libre(1, y + 3, fondo // 2) else 1  # grosor de la fachada lateral
        dentro, cola = set(), [(self.c0, k - 2)]
        while cola:
            x, z = cola.pop()
            if (x, z) in dentro or not (1 < x < ancho - 2 and 1 < z < fondo - 2) or not self.M.libre(x, y + 1, z) or not self.M.libre(x, y + 2, z):
                continue
            dentro.add((x, z))
            cola += [(x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)]
        self.todo = dentro
        # Se deja libre el pasillo central y la vuelta a la escalera.
        self.dentro = {(x, z) for x, z in dentro if not self.c0 <= x <= self.c1 and not (self.c0 - 1 <= x <= self.c1 + 1 and z >= k - 2) and (x, z) not in reserva}

    def sitio(self, ala, u, v):
        """En los pisos de arriba u cuenta desde el cristal de cada fila, porque las fachadas ondulan."""
        fila = [x for x, z in self.todo if z == 2 + v] if self.techo < 4 else []
        a, b = (min(fila), max(fila)) if fila else (2, self.ancho - 3)
        return (a + u if ala == "i" else b - u), 2 + v

    @staticmethod
    def lado(ala, mira):
        return {"n": "north", "s": "south", "d": "east" if ala == "i" else "west", "f": "west" if ala == "i" else "east"}[mira]

    def pon(self, ala, u, v, h, b):
        """Pone un bloque; `$d`, `$f`, `$n` y `$s` se cambian por el lado que toque."""
        x, z = self.sitio(ala, u, v)
        if (x, z) in self.dentro and h <= self.techo and self.M.libre(x, self.y + h, z):
            self.M.pon(x, self.y + h, z, re.sub(r"\$([nsdf])", lambda m: self.lado(ala, m[1]), b))

    def fila(self, ala, us, vs, h, b):
        for u in us:
            for v in vs:
                self.pon(ala, u, v, h, self.rng.choice(b) if isinstance(b, list) else b)

    def mueble(self, ala, u, v, tipo, mira="d", madera=None, h=1):
        """Mueble de Toms Server Additions. (u, v) es su celda menor; las demás llevan un relleno (ver Muebles.java)."""
        ancho, alto = TAMANO.get(tipo, (1, 1))
        lado = self.lado(ala, mira)
        a_lo_largo = lado in ("east", "west")
        celdas = [self.sitio(ala, u + (0 if a_lo_largo else i), v + (i if a_lo_largo else 0)) for i in range(ancho)]
        if not all(c in self.dentro and all(self.M.libre(c[0], self.y + h + j, c[1]) for j in range(alto)) for c in celdas):
            return
        pieza = next(p for p in ("bench", "shelf", "table", "cabinet") if p in tipo or p == "cabinet")
        dx, dz = PASO[RELOJ[lado]]
        origen = min(celdas, key=lambda c: c[0] * dx + c[1] * dz)
        for x, z in celdas:
            for j in range(alto):
                self.M.pon(x, self.y + h + j, z, f"calvoscraft:relleno[pieza={pieza},madera={self.madera_poly(madera)},facing={lado}]")
        n = tipo if ":" in tipo else nombre_tsa(tipo, madera or self.madera)
        self.M.pon(origen[0], self.y + h, origen[1], f"{n}[rotation={GIRO_TSA[lado]}]")

    def silla(self, ala, u, v, mira, madera=None):
        self.mueble(ala, u, v, "chair_with_cushion", mira, madera)

    def mesa(self, ala, v, encima="candle[candles=3,lit=true]", u=1):
        """Mesa con una silla delante y otra detrás."""
        self.pon(ala, u, v + 1, 1, f"polydecorations:{self.madera_poly()}_table")
        if encima:
            self.pon(ala, u, v + 1, 2, encima)
        self.silla(ala, u, v, "s")
        self.silla(ala, u, v + 2, "n")

    def madera_poly(self, madera=None):
        """El nombre de la madera en Minecraft y en PolyDecorations; Toms Server Additions junta las dos palabras."""
        madera = madera or self.madera
        return {"darkoak": "dark_oak", "paleoak": "pale_oak"}.get(madera, madera)

    def planta(self, ala, u, v, flor="flowering_azalea"):
        self.pon(ala, u, v, 1, "polydecorations:large_flower_pot")
        self.pon(ala, u, v, 2, flor)

    def mostrador(self, ala, vs, base, tapa, u=1):
        self.fila(ala, [u], vs, 1, base)
        self.fila(ala, [u], vs, 2, tapa) if tapa else None

    def suelo(self, a, b=None):
        for x, z in self.todo:
            self.M.pon(x, self.y, z, b if b and (x + z) % 2 else a)

    def alfombra(self, ala, us, vs, color):
        self.fila(ala, us, vs, 1, f"{color}_carpet")

    def lampara(self, ala, u, v, b="lantern[hanging=true]"):
        self.pon(ala, u, v, self.techo, b)

    def aviso(self, ala, v, texto):
        """Cartel de tres bloques en la fachada lateral, a la altura de los ojos y mirando al pasillo."""
        x = self.pared if ala == "i" else self.ancho - 1 - self.pared
        for t in range(3):
            self.M.pon(x, self.y + 3, 2 + v + t, "gray_concrete")
        lineas = texto.split("\n")
        e = round(min(1.5, 2.75 / (0.165 * max(map(len, lineas))), 0.9 / (0.25 * len(lineas))), 2)
        self.neones.append({"t": texto, "e": e, **self.punto(ala, v + 1, 3.5 - 0.125 * e * len(lineas))})

    def balda(self, ala, u, v, h, objetos, mira="d", madera="birch"):
        """Estante con tres cosas a la vista."""
        x, z = self.sitio(ala, u, v)
        self.pon(ala, u, v, h, f"{madera}_shelf[facing=${mira},powered=false,side_chain=unconnected,waterlogged=false]")
        if "_shelf" in self.M.ver(x, self.y + h, z):
            xe, ye, ze = self.M.abs(x, self.y + h, z)
            ESTANTES.append({"x": xe, "y": ye, "z": ze, "objetos": objetos})

    def vitrina(self, madera, cosas):
        """Los dos escaparates de la calle: cristal limpio de lado a lado, sin jardineras, y en cada columna un estante bajo con una pieza grande encima.

        Las piezas las pone Esculpidas.java; quien no ve los modelos propios ve lo de los estantes."""
        for x in range(1, self.ancho - 1):
            for h in range(1, 4):
                for z in (-2, -1, 0):
                    if self.M.ver(x, self.y + h, z).split("[")[0] in ("moss_block", "flowering_azalea", "lantern", "spruce_trapdoor"):
                        self.M.pon(x, self.y + h, z, "air")
                if not self.c0 - 1 <= x <= self.c1 + 1:
                    self.M.pon(x, self.y + h, 0, "air")
                    detras = self.M.ver(x, self.y + h, 2)
                    if detras == "white_concrete" and x in (2, self.ancho - 3):  # la esquina de las fachadas que retranquean
                        self.M.pon(x, self.y + h, 2, "air")
                        self.M.pon(x, self.y, 2, self.M.ver(self.c0, self.y, 2))
                        self.dentro.add((x, 2))
                        self.todo.add((x, 2))
                    self.M.pon(x, self.y + h, 1, "white_concrete" if detras == "white_concrete" and x in (1, self.ancho - 2) else "glass")
        for (ala, u), (objetos, modelo, escala) in cosas.items():
            self.balda(ala, u, 0, 1, objetos, "n", madera)
            x, z = self.sitio(ala, u, 0)
            (a, y, b), (c, _, d) = self.M.abs(x, self.y + 2, z), self.M.abs(x, 0, z - 1)
            giro = {(-1, 0): 90, (1, 0): -90, (0, 1): 0, (0, -1): 180}[c - a, d - b]
            PIEZAS.append({"modelo": modelo, "x": a + 0.5, "y": y + (0.55 if modelo.startswith("minecraft:") else 0.85), "z": b + 0.5, "giro": giro, "e": escala})

    def atiende(self, clave, ala, v):
        """Quien despacha, detrás de un mostrador puesto en u = 1, y el sitio de los clientes, en el pasillo."""
        (x, z), (xl, _) = self.sitio(ala, 0, v), self.sitio(ala, 3, v)
        (a, y, b), (c, _, d) = self.M.abs(x, self.y + 1, z), self.M.abs(xl, 0, z)
        giro = {(-1, 0): 90, (1, 0): -90, (0, 1): 0, (0, -1): 180}[(c > a) - (c < a), (d > b) - (d < b)]
        TIENDAS[clave] = {"x": a + 0.5, "y": y, "z": b + 0.5, "giro": giro, "llegada": {"x": c + 0.5, "y": y, "z": d + 0.5, "giro": giro + 180 if giro <= 0 else giro - 180}}

    def punto(self, ala, v, h):
        """Punto pegado a la cara interior de la fachada lateral y giro para mirar al pasillo."""
        x, dx = (self.pared, 1) if ala == "i" else (self.ancho - 1 - self.pared, -1)
        px, py, pz = self.M.abs(x + 0.56 * dx, self.y + h, 2 + v)
        qx, _, qz = self.M.abs(x + 1.56 * dx, 0, 2 + v)
        giro = {(-1, 0): 90, (1, 0): -90, (0, 1): 0, (0, -1): 180}[round(qx - px), round(qz - pz)]
        return {"x": round(px + 0.5, 2), "y": round(py, 2), "z": round(pz + 0.5, 2), "giro": giro}


# --- Locales a pie de calle ----------------------------------------------------------------------------------
def banco(s):
    s.suelo("polished_diorite", "smooth_quartz")
    s.mostrador("i", range(1, 7), "smooth_quartz", None)
    for v in range(1, 7):
        s.pon("i", 1, v, 2, "tsa:document_stack[rotation=2]" if v in (2, 5) else "iron_bars")
    s.fila("i", [0], (2, 4, 6), 1, "tsa:pile_of_gold_ingots[rotation=2]")
    s.fila("i", [0], (3, 5), 1, "polydecorations:cardboard_box[facing=$d]")
    s.aviso("i", 3, "COMPRAMOS PELO\nPAGAMOS EN ORO")
    # Cámara acorazada: balas de pelo y tres lingotes.
    s.fila("d", [2], (3, 4, 6, 7), 1, "iron_bars")
    s.fila("d", [2], range(3, 8), 3, "iron_block")
    s.fila("d", [2], (3, 4, 6, 7), 2, "iron_bars")
    s.fila("d", [0], range(3, 8), 1, ["brown_wool", "black_wool", "yellow_wool", "orange_wool"])
    s.fila("d", [0], (3, 5, 6), 2, ["brown_wool", "black_wool"])
    s.pon("d", 1, 3, 1, "tsa:pile_of_gold_ingots[rotation=1]")
    s.pon("d", 1, 7, 1, "tsa:pile_of_iron_ingots[rotation=3]")
    s.pon("d", 1, 5, 1, "tsa:scattered_gold_coins[rotation=0]")
    s.aviso("d", 3, "CÁMARA ACORAZADA\nHAY TRES PELOS")
    s.mueble("d", 0, 1, "bench")
    s.planta("d", 0, 0)


def libreria(s):
    s.suelo("spruce_planks")
    for ala in "id":
        s.fila(ala, [0], range(0, 9), 1, "bookshelf")
        s.fila(ala, [0], range(0, 9), 2, ["bookshelf", "bookshelf", f"chiseled_bookshelf[facing=$d,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=true]"])
    s.alfombra("i", [1, 2], range(1, 6), "blue")
    s.pon("i", 2, 0, 1, "lectern[facing=$d,has_book=true]")
    for v in (2, 5):
        s.mueble("d", 2, v, "slim_shelf", "d")
    s.mesa("d", 0, "polydecorations:globe[facing=$d]")
    s.mesa("i", 6, "lantern[hanging=false]")
    s.aviso("i", 3, "«CALVO Y FELIZ»\nTOMOS I A XII")
    s.aviso("d", 3, "SILENCIO: SE OYE\nBRILLAR LA CALVA")


def juguetes(s):
    s.suelo("white_concrete", "light_blue_concrete")
    vivos = ["red_wool", "yellow_wool", "lime_wool", "light_blue_wool", "orange_wool", "pink_wool"]
    s.fila("i", [0], range(1, 9), 1, vivos)
    s.fila("i", [0], (1, 3, 4, 6, 8), 2, ["polydecorations:cardboard_box[facing=$d]", "slime_block", "red_glazed_terracotta[facing=$d]", "yellow_glazed_terracotta[facing=$d]", "creeper_head[rotation=0]"])
    # Tren de juguete.
    s.fila("i", [2], range(2, 7), 1, "rail[shape=north_south]")
    for v, h, b in ((2, 1, "red_concrete"), (3, 1, "yellow_concrete"), (4, 1, "lime_concrete"), (2, 2, "yellow_concrete"), (3, 2, "red_concrete"), (2, 3, "light_blue_concrete")):
        s.pon("d", 1, v, h, b)  # castillo de bloques
    s.fila("d", [0], range(0, 9, 2), 1, "polydecorations:display_case[facing=$d]")
    s.fila("d", [0], range(1, 9, 2), 1, vivos)
    s.mueble("d", 1, 6, "sidetable", "d", "birch")
    s.pon("d", 2, 0, 1, "polydecorations:basket[facing=$d]")
    s.aviso("i", 3, "MUÑECOS CALVOS\nDE SERIE")
    s.aviso("d", 3, "EL PELO SE VENDE\nPOR SEPARADO")


def bazar(s):
    """Instrumentos, armas raras y cosas de medio mundo. Despacha Gus."""
    s.suelo("spruce_planks", "dark_oak_planks")
    # El mostrador, y detrás, la pared de instrumentos.
    s.mostrador("d", range(2, 7), "dark_oak_planks", None)
    s.pon("d", 1, 2, 2, "polydecorations:globe[facing=$d]")
    s.pon("d", 1, 6, 2, "potted_flowering_azalea_bush")
    s.pon("d", 1, 1, 1, "jukebox[has_record=true]")
    s.pon("d", 0, 7, 1, "note_block")
    s.pon("d", 0, 7, 2, "note_block")
    s.pon("d", 1, 7, 1, "note_block")
    for v, cosas in ((2, ["goat_horn", "clock", "spyglass"]), (6, ["music_disc_cat", "music_disc_pigstep", "music_disc_blocks"])):
        s.balda("d", 0, v, 2, cosas, madera="dark_oak")
        s.pon("d", 0, v, 1, "bookshelf")
    s.fila("d", [1, 2], [9, 10], 1, "purple_carpet")
    s.pon("d", 0, 9, 1, "chiseled_bookshelf[facing=$d,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=false]")
    s.pon("d", 0, 9, 2, "lantern[hanging=false]")
    s.pon("d", 0, 10, 1, "polydecorations:basket[facing=$d]")
    s.vitrina("dark_oak", {
        ("i", 1): (["note_block@arma/guitarra", "goat_horn@arma/trompeta", "iron_sword@arma/medianoche"], "arma/guitarra", 0.75), ("i", 0): (["cooked_porkchop@arma/jamon", "crossbow@arma/pistola", "note_block@arma/tambor"], "arma/trompeta", 0.75),
        ("d", 1): (["iron_sword@arma/medianoche", "note_block@arma/guitarra", "goat_horn@arma/trompeta"], "arma/medianoche", 0.75), ("d", 0): (["goat_horn@arma/gaita", "lantern@arma/farol", "iron_shovel@arma/sarten"], "arma/jamon", 0.75)})
    # La pared de las rarezas, para curiosear.
    for v, cosas in ((3, ["note_block@arma/tambor", "iron_hoe@arma/guadana", "goat_horn@arma/gaita"]), (5, ["trident", "totem_of_undying", "nautilus_shell"]), (7, ["recovery_compass", "brush", "echo_shard"])):
        s.pon("i", 0, v, 1, "stripped_dark_oak_wood[axis=y]")
        s.balda("i", 0, v, 2, cosas, madera="dark_oak")
    for v, b in ((2, "decorated_pot[cracked=false,facing=$d,waterlogged=false]"), (4, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]"), (6, "bell[attachment=floor,facing=$d,powered=false]"), (8, "enchanting_table")):
        s.pon("i", 0, v, 1, "chiseled_bookshelf[facing=$d,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=false,slot_5_occupied=true]" if v != 8 else b)
        s.pon("i", 0, v, 2, b) if v != 8 else None
    s.fila("i", [1, 2], range(3, 8), 1, "purple_carpet")
    s.pon("i", 0, 10, 1, "polydecorations:cardboard_box[facing=$d]")
    s.pon("i", 0, 10, 2, "polydecorations:cardboard_box[facing=$n]")
    s.pon("i", 1, 10, 1, "polydecorations:basket[facing=$n]")
    s.atiende("bazar", "d", 4)
    s.aviso("i", 4, "SI HACE RUIDO,\nLO VENDEMOS")
    s.aviso("d", 4, "RAREZAS DE\nMEDIO MUNDO")


def cafeteria(s, base="spruce_planks", aviso="CAFÉ SOLO:\nCOMO TU ÚLTIMO PELO", otro="HOY INVITA IVY\n(MENTIRA)"):
    s.suelo("birch_planks", "stripped_birch_wood[axis=y]")
    s.mostrador("i", range(1, 8), base, None)
    for v, b in ((1, "cake[bites=0]"), (2, "potted_oxeye_daisy"), (4, "candle[candles=2,lit=true]"), (6, "cake[bites=3]"), (7, "potted_allium")):
        s.pon("i", 1, v, 2, b)
    for v, b in ((1, "smoker[facing=$d,lit=true]"), (2, "barrel[facing=up]"), (3, "brewing_stand"), (5, "water_cauldron[level=3]"), (7, "barrel[facing=up]")):
        s.pon("i", 0, v, 1, b)
    for v in (0, 4):
        s.mesa("d", v)
    s.mueble("d", 0, 7, "bench")
    s.planta("d", 2, 7, "fern")
    s.aviso("i", 3, aviso)
    s.aviso("d", 3, otro)


def restaurante(s, color, avisos, mesa="candle[candles=3,lit=true]"):
    """Cocina a la vista a un lado y mesas al otro."""
    s.suelo("polished_diorite", f"{color}_terracotta" if color in ("white", "light_gray") else "smooth_quartz")
    s.mostrador("i", range(1, 8), f"{color}_concrete", None)
    s.fila("i", [1], (1, 3, 5, 7), 2, ["cake[bites=0]", "polydecorations:basket[facing=$d]", "potted_red_tulip", "tsa:small_gold_coin_piles[rotation=2]"])
    for v in range(1, 8):
        s.pon("i", 0, v, 1, ["smoker[facing=$d,lit=true]", "barrel[facing=up]", "furnace[facing=$d,lit=true]"][v % 3])
    for v in (0, 3, 6):
        s.mesa("d", v, mesa)
    s.fila("d", [0], (0, 4, 8), 1, "polydecorations:long_flower_pot[axis=z]")
    for ala, t in zip("id", avisos):
        s.aviso(ala, 3, t)


def sushi(s):
    s.suelo("bamboo_planks", "bamboo_mosaic")
    for ala in "id":
        for v in (1, 5):
            s.alfombra(ala, [1, 2], (v, v + 1), "red")
            s.pon(ala, 0, v, 1, "polydecorations:bamboo_table")
            s.pon(ala, 0, v, 2, "candle[candles=1,lit=true]")
            s.pon(ala, 0, v + 1, 1, "polydecorations:bamboo_table")
            s.pon(ala, 0, v + 1, 2, "polydecorations:basket[facing=$d]")
        s.pon(ala, 0, 3, 1, "barrel[facing=up]")
        s.pon(ala, 0, 3, 2, "potted_bamboo")
        s.mueble(ala, 0, 7, "small_dresser", "d", "bamboo")
    for ala in "id":
        s.silla(ala, 1, 3, "f", "bamboo")
    s.aviso("i", 3, "PESCADO CRUDO,\nCALVA PULIDA")
    s.aviso("d", 3, "MAKI SIN ALGA:\nCALVO TAMBIÉN")


def sastreria(s):
    """Mochilas, telas y complementos."""
    s.suelo("birch_planks", "stripped_birch_wood[axis=y]")
    # El mostrador, con rollos de tela, y detrás, lo que está por entregar.
    s.mostrador("d", range(2, 7), "pink_terracotta", None)
    s.pon("d", 1, 2, 2, "magenta_wool")
    s.pon("d", 1, 6, 2, "polydecorations:basket[facing=$d]")
    s.pon("d", 1, 5, 2, "candle[candles=2,lit=true]")
    for v, cosas in ((2, ["brown_bundle@mochila/explorador_1", "red_bundle@mochila/mercader_1", "blue_bundle@mochila/montana_1"]), (6, ["string", "shears", "leather"])):
        s.pon("d", 0, v, 1, "stripped_birch_wood[axis=y]")
        s.balda("d", 0, v, 2, cosas)
    s.pon("d", 0, 8, 1, "loom[facing=$d]")
    s.silla("d", 1, 8, "f", "birch")
    s.pon("d", 0, 7, 1, "loom[facing=$d]")
    s.vitrina("birch", {
        ("i", 1): (["brown_bundle@mochila/explorador_2", "blue_bundle@mochila/montana_2", "red_bundle@mochila/mercader_2"], "mochila/explorador_2", 1.4), ("i", 0): (["red_bundle@mochila/mercader_0", "brown_bundle@mochila/explorador_0", "blue_bundle@mochila/montana_0"], "mochila/mercader_0", 1.4),
        ("d", 1): (["blue_bundle@mochila/montana_1", "red_bundle@mochila/mercader_1", "brown_bundle@mochila/explorador_1"], "mochila/montana_2", 1.4), ("d", 0): (["leather_chestplate", "leather_helmet", "leather_boots"], "mochila/explorador_1", 1.4)})
    # La pared de las telas: por colores, de suelo a techo.
    colores = ("red", "orange", "yellow", "lime", "cyan", "blue", "purple")
    for v, c in zip(range(2, 9), colores):
        s.pon("i", 0, v, 1, f"{c}_wool")
        if v % 2:
            s.balda("i", 0, v, 2, [f"{c}_bundle", f"{c}_dye", f"{c}_bundle"])
        else:
            s.pon("i", 0, v, 2, f"{c}_wool")
    s.alfombra("i", [1, 2], range(3, 8), "pink")
    s.atiende("sastreria", "d", 4)
    s.aviso("i", 4, "TELAS DE TODOS\nLOS COLORES")
    s.aviso("d", 4, "MOCHILAS\nA MEDIDA")


def bar(s):
    s.suelo("dark_oak_planks")
    s.mostrador("i", range(1, 8), "stripped_dark_oak_wood[axis=z]", None)
    s.fila("i", [1], (1, 3, 6), 2, ["candle[candles=2,lit=true]", "potted_poppy", "lantern[hanging=false]"])
    s.fila("i", [0], range(1, 8), 1, ["barrel[facing=$d]", "barrel[facing=$d]", "brewing_stand"])
    s.fila("i", [0], (1, 2, 5, 7), 2, "barrel[facing=$d]")
    for v in (1, 3, 5, 7):
        s.silla("i", 2, v, "f", "darkoak")
    for v in (0, 4):
        s.mesa("d", v)
    s.pon("d", 0, 7, 1, "jukebox[has_record=true]")
    s.pon("d", 0, 3, 1, "polydecorations:brazier[lit=true]")
    s.aviso("i", 3, "LA CAÑA, FRÍA\nLA CALVA, AL AIRE")
    s.aviso("d", 3, "NO SE FÍA\nA MELENUDOS")


def armeria(s):
    """Armas, armaduras y kits. La forja, a la derecha; quien despacha, a la izquierda."""
    s.suelo("polished_deepslate", "deepslate_tiles")
    s.mostrador("d", range(2, 7), "polished_blackstone_bricks", None)
    s.pon("d", 1, 2, 2, "anvil[facing=$n]")
    s.pon("d", 1, 6, 2, "lantern[hanging=false]")
    for v, cosas in ((2, ["diamond_sword", "crossbow", "iron_axe"]), (6, ["iron_helmet", "iron_chestplate", "iron_boots"])):
        s.pon("d", 0, v, 1, "stripped_dark_oak_wood[axis=y]")
        s.balda("d", 0, v, 2, cosas, madera="dark_oak")
    s.pon("d", 0, 8, 1, "barrel[facing=up,open=false]")
    s.pon("d", 0, 9, 1, "barrel[facing=$d,open=false]")
    s.pon("d", 0, 9, 2, "barrel[facing=$d,open=false]")
    s.vitrina("dark_oak", {
        ("i", 1): (["iron_sword", "golden_sword", "diamond_sword"], "minecraft:diamond_sword", 0.95), ("i", 0): (["iron_helmet", "iron_leggings", "iron_boots"], "minecraft:iron_chestplate", 0.95),
        ("d", 1): (["bow", "arrow", "crossbow"], "minecraft:bow", 0.95), ("d", 0): (["iron_axe", "shield", "trident"], "minecraft:diamond_axe", 0.95)})
    # La forja, en fila contra la pared.
    for v, b in ((2, "smithing_table"), (3, "blast_furnace[facing=$d,lit=true]"), (4, "lava_cauldron"), (5, "blast_furnace[facing=$d,lit=true]"), (6, "grindstone[face=floor,facing=$d]"), (8, "target[power=0]")):
        s.pon("i", 0, v, 1, b)
    s.pon("i", 0, 8, 2, "target[power=0]")
    s.pon("i", 1, 4, 1, "anvil[facing=$n]")
    s.atiende("armeria", "d", 4)
    s.aviso("i", 3, "SE AFILA CASI\nDE TODO")
    s.aviso("d", 4, "ARMAS, ESCUDOS\nY KITS")


def comida(s):
    """La pizzería, que también vende comida para llevar: el horno y quien despacha a un lado, y mesas al otro."""
    for _ in range(4):
        s.rng.choice(range(4))  # el azar de restaurante(), para que el resto de la ciudad no cambie
    s.suelo("polished_diorite", "smooth_quartz")
    s.mostrador("i", range(2, 8), "red_concrete", None)
    s.pon("i", 1, 2, 2, "cake[bites=0]")
    s.pon("i", 1, 6, 2, "polydecorations:basket[facing=$d]")
    s.pon("i", 1, 7, 2, "potted_red_tulip")
    for v, cosas in ((2, ["bread", "cookie", "pumpkin_pie"]), (6, ["cooked_beef", "cooked_chicken", "baked_potato"])):
        s.pon("i", 0, v, 1, "smoker[facing=$d,lit=true]")
        s.balda("i", 0, v, 2, cosas, madera="spruce")
    s.pon("i", 0, 7, 1, "furnace[facing=$d,lit=true]")
    s.pon("i", 0, 8, 1, "barrel[facing=up,open=false]")
    for v in (2, 6):
        s.mesa("d", v)
    s.pon("d", 0, 5, 1, "polydecorations:long_flower_pot[axis=z]")
    s.vitrina("spruce", {
        ("i", 1): (["bread", "cookie", "bread"], "minecraft:bread", 0.95), ("i", 0): (["apple", "golden_apple", "carrot"], "minecraft:golden_apple", 0.95),
        ("d", 1): (["pumpkin_pie", "cookie", "melon_slice"], "minecraft:pumpkin_pie", 0.95), ("d", 0): (["cooked_beef", "cooked_porkchop", "cooked_chicken"], "minecraft:cooked_beef", 0.95)})
    s.atiende("comida", "i", 4)
    s.aviso("i", 4, "COMIDA\nPARA LLEVAR")
    s.aviso("d", 3, "BORDE RELLENO\nDE MÁS BORDE")


def cine(s):
    s.suelo("red_terracotta", "black_concrete")
    x = s.ancho - 2  # la pantalla ocupa la pared derecha
    for v in range(1, 8):
        for h in (1, 2, 3):
            s.M.pon(x, s.y + h, 2 + v, "white_concrete" if v in (1, 7) or h == 1 else "black_concrete")
    s.fila("d", [0], (1, 7), 1, "sea_lantern")
    for u in (0, 2):
        for v in (1, 2, 3, 5, 6, 7):
            s.silla("i", u, v, "d", "crimson")
    s.pon("d", 2, 0, 1, "polydecorations:trashcan[facing=$d]")
    s.neones.append(dict(s.punto("d", 4, 2.35), t="HOY: EL PLANETA\nDE LOS CALVOS", e=1.15))


def hotel(s):
    s.suelo("polished_diorite", "light_blue_terracotta")
    s.mostrador("i", range(2, 7), "stripped_oak_wood[axis=z]", None)
    s.pon("i", 1, 2, 2, "bell[attachment=floor,facing=$d]")
    s.pon("i", 1, 4, 2, "tsa:document_stack[rotation=2]")
    s.pon("i", 1, 6, 2, "potted_white_tulip")
    s.mueble("i", 0, 2, "shelf")
    s.mueble("i", 0, 5, "shelf")
    s.alfombra("d", [1, 2], range(1, 7), "light_blue")
    s.mueble("d", 0, 1, "bench")
    s.mueble("d", 0, 5, "bench")
    s.mueble("d", 0, 4, "end_table_cabinet")
    s.planta("d", 0, 3)
    s.planta("i", 0, 0)
    s.fila("d", [0], (7, 8), 1, "polydecorations:cardboard_box[facing=$d]")
    s.aviso("i", 3, "HABITACIONES\nSIN SECADOR")
    s.aviso("d", 3, "DESAYUNO: 8 A 11\nPEINE: NUNCA")


def mercado(s):
    s.suelo("stone_bricks", "polished_andesite")
    for ala, frutas in (("i", ["melon", "pumpkin", "hay_block[axis=y]", "composter[level=7]"]), ("d", ["barrel[facing=up]", "composter[level=8]", "sponge", "dried_kelp_block"])):
        for v in (1, 2, 4, 5, 7, 8):
            s.pon(ala, 0, v, 1, s.rng.choice(frutas))
            s.pon(ala, 1, v, 1, s.rng.choice(["composter[level=6]", "barrel[facing=up]"]))
            if v % 3 == 1:
                s.pon(ala, 0, v, 2, s.rng.choice(["polydecorations:basket[facing=$d]", "polydecorations:cardboard_box[facing=$d]"]))
        for v in (1, 4, 7):
            c = {1: "green", 4: "white", 7: "green"}[v]
            s.fila(ala, [0, 1], (v, v + 1), 4, f"{c}_wool")
    s.aviso("i", 3, "SANDÍAS CALVAS\nA 2 MONEDAS")
    s.aviso("d", 3, "CHAMPÚ: 0 VENTAS\nEN 12 AÑOS")


def radio(s):
    s.suelo("spruce_planks", "gray_concrete")
    s.mostrador("i", range(2, 7), "gray_concrete", None)
    for v, b in ((2, "note_block"), (3, "tsa:document_stack[rotation=2]"), (4, "end_rod[facing=up]"), (6, "jukebox[has_record=true]")):
        s.pon("i", 1, v, 2, b)
    s.silla("i", 0, 3, "d")
    s.silla("i", 0, 5, "d")
    s.silla("i", 2, 4, "f")
    s.mueble("d", 0, 1, "cabinet")
    s.fila("d", [0], (4, 6), 1, "note_block")
    s.fila("d", [0], (4, 6), 2, "note_block")
    s.pon("d", 0, 5, 1, "jukebox[has_record=true]")
    s.alfombra("d", [1, 2], range(3, 8), "cyan")
    s.silla("d", 1, 7, "n")
    s.planta("d", 0, 0)
    s.aviso("i", 3, "EN ANTENA:\nCALVOS FM")
    s.aviso("d", 3, "HILO MUSICAL\nPARA CABEZAS LISAS")


def peluqueria(s):
    s.suelo("white_terracotta", "light_gray_concrete")
    x = 1  # espejos
    for v in (1, 4, 7):
        for h in (2, 3):
            s.M.pon(x, s.y + h, 2 + v, "light_blue_stained_glass")
        s.mueble("i", 0, v, "end_table_cabinet")
        s.silla("i", 1, v, "f")
        s.pon("i", 0, v, 2, "candle[candles=1,lit=false]")
    s.fila("i", [2], (2, 6), 1, "cobweb")
    s.fila("d", [0], (0, 1, 5), 1, "polydecorations:cardboard_box[facing=$d]")
    s.pon("d", 0, 1, 2, "polydecorations:cardboard_box[facing=$d]")
    s.mueble("d", 0, 3, "bench")
    s.fila("d", [0, 1], (7, 8), 1, "cobweb")
    s.pon("d", 0, 7, 2, "cobweb")
    s.pon("d", 1, 2, 1, "potted_dead_bush")
    s.aviso("d", 3, "CERRADO POR FALTA\nDE CLIENTELA")


def escuela(s):
    s.suelo("birch_planks", "oak_planks")
    x = s.ancho - 2  # la pizarra, en la pared derecha
    for v in range(2, 8):
        for h in (1, 2, 3):
            s.M.pon(x, s.y + h, 2 + v, "stripped_oak_wood[axis=z]" if h == 1 else "green_terracotta")
    s.neones.append(dict(s.punto("d", 4.5, 2.45), t="1 PELO - 1 PELO = CALVO", e=1.0))
    for v in (1, 3, 5, 7):
        s.pon("i", 2, v, 1, "polydecorations:oak_table")
        s.pon("i", 2, v, 2, "tsa:document_stack[rotation=2]")
        s.silla("i", 1, v, "d", "oak")
    s.pon("d", 1, 2, 1, "lectern[facing=$d,has_book=true]")
    s.pon("d", 0, 8, 1, "polydecorations:globe[facing=$d]")
    s.mueble("d", 0, 0, "shelf")
    s.fila("i", [0], (0, 8), 1, "bookshelf")
    s.aviso("i", 3, "PROHIBIDO TIRARSE\nDE LOS PELOS")


def fiesta(s):
    s.suelo("black_concrete", "blue_concrete")
    colores = ["magenta", "cyan", "yellow", "lime", "blue"]
    for x, z in s.dentro:
        s.M.pon(x, s.y, z, "sea_lantern" if (x + z) % 4 == 0 else f"{colores[(x * 2 + z) % 5]}_concrete")
    s.fila("i", [0], (3, 5), 1, "note_block")
    s.fila("i", [0], (3, 5), 2, "note_block")
    s.pon("i", 0, 4, 1, "jukebox[has_record=true]")
    s.mostrador("d", range(5, 9), "blue_concrete", None, u=0)
    s.fila("d", [0], (5, 7), 2, "candle[candles=3,lit=true]")
    s.mueble("d", 0, 1, "bench")
    for ala in "id":
        s.lampara(ala, 1, 3, "shroomlight")
        s.lampara(ala, 1, 6, "verdant_froglight[axis=y]" if ala == "i" else "pearlescent_froglight[axis=y]")
    s.aviso("i", 3, "NOCHE DEL BRILLO\nSIN FOCOS: SOBRAN")
    s.aviso("d", 3, "GORRAS, EN\nEL GUARDARROPA")


def oficina(s):
    s.suelo("smooth_stone", "light_gray_concrete")
    s.mostrador("i", range(2, 6), "cyan_concrete", None)
    s.pon("i", 1, 2, 2, "tsa:document_stack[rotation=2]")
    s.pon("i", 1, 5, 2, "potted_fern")
    s.silla("i", 0, 3, "d", "paleoak")
    s.mueble("i", 0, 7, "cabinet", "d", "paleoak")
    s.fila("d", [1], range(2, 6), 1, "polydecorations:pale_oak_table")
    s.fila("d", [1], (2, 4), 2, "tsa:document_stack[rotation=0]")
    for v in range(2, 6):
        s.silla("d", 0, v, "d", "paleoak")
    s.silla("d", 1, 1, "s", "paleoak")
    s.silla("d", 1, 6, "n", "paleoak")
    s.planta("i", 0, 0 + 1)
    s.planta("d", 0, 8)
    s.aviso("i", 3, "EMPLEADO DEL MES:\nEL MÁS BRILLANTE")
    s.aviso("d", 3, "REUNIÓN: MÁS CALVOS\nANTES DEL VIERNES")


def spa(s):
    s.suelo("stripped_birch_wood[axis=x]", "birch_planks")
    for v in (1, 5):
        s.fila("i", [0], (v, v + 1), 1, "tsa:striped_towel[rotation=2]")
        s.pon("i", 0, v + 2, 1, "potted_bamboo")
        s.pon("d", 0, v, 1, "water_cauldron[level=3]")
        s.mueble("d", 0, v + 1, "bench", "d", "birch")
    s.pon("d", 2, 4, 1, "polydecorations:copper_campfire[facing=north,lit=true,signal_fire=false]")
    s.mueble("i", 0, 8, "small_dresser", "d", "birch")
    s.planta("d", 0, 8, "fern")
    s.fila("i", [2], (1, 5), 1, "candle[candles=4,lit=true]")
    s.aviso("i", 3, "MASAJE DE CALVA\nCON ABRILLANTADO")
    s.aviso("d", 3, "SAUNA: NO SE TE\nVA A RIZAR NADA")


def museo(s):
    s.suelo("smooth_quartz", "polished_diorite")
    for ala in "id":
        for v in (1, 4, 7):
            s.pon(ala, 0, v, 1, "gold_block" if v == 4 else "smooth_quartz")
            s.pon(ala, 0, v, 2, "iron_bars" if v != 4 or ala == "d" else "lightning_rod[facing=up]")  # un peine, visto así
            if v != 4:
                s.pon(ala, 0, v, 3, "smooth_quartz_slab[type=bottom]")
            s.pon(ala, 1, v, 1, "red_carpet")
        s.fila(ala, [0], (2, 6), 1, "polydecorations:display_case[facing=$d]")
        s.mueble(ala, 2, 2, "bench", "f", "darkoak")
    s.aviso("i", 3, "PEINE DEL AÑO 1998\n(SIN ESTRENAR)")
    s.aviso("d", 3, "PEINE DE UN SOLO\nPELO. DESIERTO.")


def salon(s):
    """Chalé: sofá, comedor y estantería."""
    s.suelo("oak_planks", "stripped_oak_wood[axis=x]")
    s.alfombra("i", [1], range(1, 5), "light_blue")
    s.mueble("i", 0, 1, "bench")
    s.mueble("i", 0, 3, "end_table_cabinet")
    s.planta("i", 0, 4, "fern")
    s.mesa("d", 0, "potted_cornflower", u=0)
    s.mueble("d", 0, 3, "slim_shelf")


def torre(s):
    """Vestíbulo del rascacielos: recepción, sofás y mucha planta."""
    s.suelo("polished_diorite", "smooth_quartz")
    for ala in "id":
        s.alfombra(ala, [1, 2, 3], range(1, 6), "light_blue")
        for v in (1, 4):
            s.mueble(ala, 0, v, "park_bench", "d", "paleoak")
        s.mueble(ala, 2, 3, "small_table", "d", "paleoak")
        for v in (0, 6, 12):
            s.planta(ala, 0, v)
        s.mueble(ala, 0, 8, "shelf", "d", "paleoak")
        s.mueble(ala, 0, 10, "shelf", "d", "paleoak")
        s.mostrador(ala, range(8, 12), "smooth_quartz", None, u=2)
        s.pon(ala, 2, 9, 2, "tsa:document_stack[rotation=2]")
        s.pon(ala, 2, 11, 2, "potted_white_tulip")
        s.silla(ala, 1, 9, "d", "paleoak")
    s.aviso("i", 2, "21 PLANTAS\nY NI UN PELO")
    s.aviso("d", 2, "MIRADOR: ARRIBA\nSOMBRERO: NO CABE")


LOCALES = {
    "BANCO DE PELO": ("oak", banco), "LIBRERÍA": ("spruce", libreria), "JUGUETES": ("birch", juguetes), "EL BAZAR": ("darkoak", bazar), "CAFÉ BRILLO": ("spruce", cafeteria),
    "PIZZA CALVA": ("spruce", comida),
    "CALVOBURGER": ("birch", lambda s: restaurante(s, "yellow", ("DOBLE DE CARNE\nCERO DE PELO", "PATATAS PELADAS\nCOMO TÚ"), "polydecorations:basket[facing=north]")),
    "SUSHI": ("bamboo", sushi), "SASTRERÍA": ("birch", sastreria), "BAR IVY": ("darkoak", bar), "ARMERÍA": ("darkoak", armeria), "CINE CALVO": ("crimson", cine), "HOTEL IVY": ("oak", hotel),
    "MERCADO": ("spruce", mercado), "RADIO CALVOS": ("darkoak", radio), "PELUQUERÍA (CERRADA)": ("spruce", peluqueria), "ESCUELA": ("oak", escuela), "SALA DE FIESTAS": ("warped", fiesta),
    "CALVOS INC.": ("paleoak", oficina), "SPA": ("birch", spa), "MUSEO DEL PEINE": ("darkoak", museo), "TORRE CALVA": ("paleoak", torre),
}


# --- Plantas de arriba --------------------------------------------------------------------------------------
def piso_hotel(s):
    for ala in "id":
        for v in (1, 5):
            s.pon(ala, 0, v, 1, "light_blue_bed[facing=$f,part=head]")
            s.pon(ala, 1, v, 1, "light_blue_bed[facing=$f,part=foot]")
            s.pon(ala, 0, v + 1, 1, "barrel[facing=up]")
            s.pon(ala, 0, v + 1, 2, "lantern[hanging=false]")
        s.mueble(ala, 0, 3, "small_dresser")
        s.pon(ala, 0, 7, 1, "potted_fern")


def piso_oficina(s):
    for ala in "id":
        for v in (1, 4, 7):
            s.pon(ala, 0, v, 1, f"polydecorations:{s.madera_poly()}_table")
            s.pon(ala, 0, v, 2, s.rng.choice(["tsa:document_stack[rotation=1]", "potted_cactus", "lantern[hanging=false]"]))
            s.silla(ala, 1, v, "f")
        s.pon(ala, 0, 3, 1, "bookshelf")
        s.pon(ala, 0, 3, 2, "bookshelf")


def piso_vivienda(s):
    color = s.rng.choice(["white", "light_blue", "yellow", "green", "red"])
    s.alfombra("i", [1, 2], range(2, 6), color)
    s.mueble("i", 0, 2, "bench")
    s.pon("i", 0, 5, 1, "bookshelf")
    s.pon("i", 0, 5, 2, "potted_azalea_bush")
    s.pon("i", 0, 7, 1, f"{color}_bed[facing=$f,part=head]")
    s.pon("i", 1, 7, 1, f"{color}_bed[facing=$f,part=foot]")
    s.mesa("d", 2, "potted_oxeye_daisy")
    for v, b in ((5, "smoker[facing=$d,lit=false]"), (6, "barrel[facing=up]"), (7, "water_cauldron[level=3]")):
        s.pon("d", 0, v, 1, b)


def piso_almacen(s):
    for ala in "id":
        for v in range(1, 9):
            if s.rng.random() < 0.6:
                s.pon(ala, 0, v, 1, s.rng.choice(["barrel[facing=up]", "polydecorations:cardboard_box[facing=$d]", "polydecorations:cardboard_box[facing=$d]", "bookshelf"]))
                if s.rng.random() < 0.4:
                    s.pon(ala, 0, v, 2, "polydecorations:cardboard_box[facing=$d]")


ARRIBA = {"HOTEL IVY": [piso_hotel], "SPA": [piso_hotel], "CALVOS INC.": [piso_oficina], "BANCO DE PELO": [piso_oficina], "RADIO CALVOS": [piso_oficina, piso_vivienda], "ESCUELA": [piso_oficina],
          "MERCADO": [piso_almacen, piso_vivienda], "JUGUETES": [piso_almacen, piso_vivienda], "LIBRERÍA": [piso_almacen, piso_vivienda], "MUSEO DEL PEINE": [piso_almacen, piso_oficina]}


def amueblar(M, nombre, ancho, fondo, y, pisos, rng, neones, reserva=()):
    """M = Marco de la puerta a altura cero; `y` = suelo del bajo."""
    madera, local = LOCALES.get(nombre, ("oak", salon))
    local(Local(M, ancho, fondo, y, 4, madera, rng, neones, reserva))
    plantas = ARRIBA.get(nombre, [piso_vivienda])
    for p in range(1, pisos):
        plantas[(p - 1) % len(plantas)](Local(M, ancho, fondo, y + 5 + (p - 1) * 4, 3, madera, rng, neones, reserva))
