"""Muebles de los edificios: cada local según lo que es, con un pasillo libre desde la puerta hasta la escalera y la salida trasera.

Un local tiene dos alas, a los lados del pasillo: «i» (derecha al entrar) y «d» (izquierda). Dentro de un ala,
u cuenta desde la fachada lateral hacia el pasillo y v desde la puerta hacia el fondo.
Hacia dónde mira algo: d = al pasillo, f = a la fachada lateral, n = a la puerta, s = al fondo.
Los muebles son de PolyDecorations y Toms Server Additions: se ven sin instalar nada.
"""
import re

import moderno as md
import oficios

GIRO_TSA = {"north": 0, "east": 2, "south": 4, "west": 6}
RELOJ = {"north": "east", "east": "south", "south": "west", "west": "north"}
PASO = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
# Muebles de más de un bloque: (ancho, alto).
TAMANO = {"dresser": (2, 2), "large_cabinet": (2, 3), "cabinet": (2, 2), "shelf": (2, 2), "slim_shelf": (1, 2), "small_dresser": (1, 2), "bench": (2, 1), "park_bench": (2, 1), "sidetable": (2, 1)}


# Lo que se ve en los escaparates (Estantes.java) y las tiendas en las que se compra, con el sitio de quien atiende (Vecinos.java y Mostrador.java).
ESTANTES, PIEZAS, TIENDAS = [], [], {}
# Las figuras de los locales y lo que sale de ellas: vaho, humo, notas... (Comercios.java).
FIGURAS, AMBIENTE, BAILES = [], [], []


def nombre_tsa(mueble, madera):
    if mueble.startswith(("large_", "slim_", "small_")):
        talla, resto = mueble.split("_", 1)
        return f"tsa:{talla}_{madera}_{resto}"
    return f"tsa:{madera}_{mueble}"


class Local:
    """Una planta de un edificio, en coordenadas de su Marco. `y` es la altura del suelo y `techo` lo que hay libre."""

    def __init__(self, M, ancho, fondo, y, techo, madera, rng, neones, reserva=(), oficio=None):
        self.oficio, self.muro = oficio, "gray_concrete"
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

    def viste(self, muro, lleno="", techo=None, nucleo=None, frente=True):
        """Paredes de dentro. `lleno`: las alas en las que también se tapan las ventanas, para colgar cosas; `frente`: también lo macizo de la fachada, por dentro."""
        self.muro = muro
        hondo = max(z for _, z in self.todo)
        for ala, x in (("i", self.pared), ("d", self.ancho - 1 - self.pared)):
            for z in range(1, hondo + 2):
                for h in range(1, 5):
                    b = self.M.ver(x, self.y + h, z)
                    if b == "air" or b.startswith("light["):
                        continue
                    if "glass" not in b or ala in lleno and 1 < z <= hondo:
                        self.M.pon(x, self.y + h, z, muro)
        k = max(z for x, z in self.todo if x == self.c0 and all((x, q) in self.todo for q in range(2, z + 1))) + 1
        for x in (self.c0, self.c1):
            for z in range(2, hondo + 1):  # el muro de la escalera
                if self.M.ver(x, self.y + 2, z) in ("white_concrete", "cut_sandstone", "gray_concrete", "stone_bricks", "polished_andesite", "smooth_quartz", "smooth_stone") and "ladder" in self.M.ver(x, self.y + 2, z - 1):
                    for h in range(1, 5):
                        self.M.pon(x, self.y + h, z, nucleo or muro)
        if techo:
            for x, z in self.todo:
                if self.M.ver(x, self.y + 5, z) in ("spruce_planks", "smooth_quartz", "smooth_stone"):
                    self.M.pon(x, self.y + 5, z, techo)

    def cartel(self, ala, v, n=None, sube=0):
        """Uno de los dos carteles del comercio (oficios.py), en la fachada lateral, a la altura de los ojos y mirando al pasillo. `sube`, si algo lo taparía."""
        n = "id".index(ala) if n is None else n
        c = self.oficio["carteles"][n]
        x = self.pared if ala == "i" else self.ancho - 1 - self.pared
        largo = 6 if c[0] == "encerado" else 3
        for t in range(largo):
            for h in (3,):
                if "glass" in self.M.ver(x, self.y + h, 2 + v + t) or self.M.ver(x, self.y + h, 2 + v + t) == "air":
                    self.M.pon(x, self.y + h, 2 + v + t, self.muro)
        texto = oficios.texto(c) or "12 x 12 = 144"
        lineas = texto.split("\n")
        e = round(min(1.5, 2.75 / (0.165 * max(map(len, lineas))), 0.9 / (0.25 * len(lineas))), 2)
        q = self.punto(ala, v + (largo - 1) / 2, 3.5) if largo % 2 else self.punto2(ala, v + largo // 2, 3.0)
        q["y"] = round(q["y"] + sube, 2)
        self.neones.append({"t": texto, "e": e, **q, "y": round(q["y"] - 0.125 * e * len(lineas), 2), "m": {"n": f"rotulo/{self.oficio['id']}_{'id'[n]}", "y": q["y"], "ancho": largo if largo == 3 else 6, "dentro": True}})

    def punto2(self, ala, v, h):
        """Como `punto`, pero en la raya entre dos bloques."""
        a, b = self.punto(ala, v - 1, h), self.punto(ala, v, h)
        return {**a, "x": (a["x"] + b["x"]) / 2, "z": (a["z"] + b["z"]) / 2}

    def figura(self, modelo, ala, u, v, h, e, mira="d", modo="", fuera=0.0, vista=0.4, **mas):
        """Una pieza suelta, con el centro a `h` del suelo del local. `modo`: giro (da vueltas), vaiven o tren."""
        x, z = self.sitio(ala, u, v)
        a, y, b = self.M.abs(int(x), self.y, int(z))
        dx, dz = PASO[self.lado(ala, mira)]
        (c, _, d) = self.M.abs(int(x) + dx, 0, int(z) + dz)
        giro = {(-1, 0): 90, (1, 0): -90, (0, 1): 0, (0, -1): 180}[c - a, d - b]
        FIGURAS.append({"m": modelo, "x": round(a + 0.5 + (c - a) * fuera, 3), "y": round(y + h, 3), "z": round(b + 0.5 + (d - b) * fuera, 3), "giro": giro, "e": e, "modo": modo, "vista": vista, **mas})

    def sale(self, que, ala, u, v, h):
        """Partículas, solo con alguien cerca."""
        x, z = self.sitio(ala, u, v)
        a, y, b = self.M.abs(x, self.y, z)
        AMBIENTE.append({"p": que, "x": a + 0.5, "y": round(y + h, 2), "z": b + 0.5})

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
    s.viste("chiseled_quartz_block", nucleo="quartz_pillar[axis=y]", techo="smooth_quartz")
    s.suelo("polished_diorite", "smooth_quartz")
    s.mostrador("i", range(1, 7), "smooth_quartz", None)
    for v in range(1, 7):
        s.pon("i", 1, v, 2, "tsa:document_stack[rotation=2]" if v in (2, 5) else "iron_bars")
    s.fila("i", [0], (2, 4, 6), 1, "tsa:pile_of_gold_ingots[rotation=2]")
    s.fila("i", [0], (3, 5), 1, "polydecorations:cardboard_box[facing=$d]")
    s.cartel("i", 3)
    # Cámara acorazada: balas de pelo y tres lingotes.
    s.fila("d", [2], (3, 4, 6, 7), 1, "iron_bars")
    s.fila("d", [2], range(3, 8), 3, "iron_block")
    s.fila("d", [2], (3, 4, 6, 7), 2, "iron_bars")
    s.fila("d", [0], range(3, 8), 1, ["brown_wool", "black_wool", "yellow_wool", "orange_wool"])
    s.fila("d", [0], (3, 5, 6), 2, ["brown_wool", "black_wool"])
    s.pon("d", 1, 3, 1, "tsa:pile_of_gold_ingots[rotation=1]")
    s.pon("d", 1, 7, 1, "tsa:pile_of_iron_ingots[rotation=3]")
    s.pon("d", 1, 5, 1, "tsa:scattered_gold_coins[rotation=0]")
    s.cartel("d", 3)
    s.mueble("d", 0, 1, "bench")
    s.planta("d", 0, 0)
    s.fila("i", [0], (1, 7), 1, "gold_block")
    s.fila("i", [0], (1, 7), 2, "lantern[hanging=false]")
    s.sale("oro", "d", 1, 5, 1.5)


def libreria(s):
    s.viste("bookshelf", "", nucleo="spruce_planks")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    for ala in "id":
        s.lampara(ala, 1, 2)
        s.lampara(ala, 1, 6)
    s.sale("letras", "i", 2, 0, 2.6)


def juguetes(s):
    s.viste("light_blue_concrete", "", nucleo="yellow_concrete", techo="white_concrete")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    # El tren da paseos por su vía.
    s.figura("rotulo/tren", "i", 2, 4, 1.42, 0.4, "s", "tren", tramo=2)
    for v, c in ((1, "red"), (4, "lime"), (7, "orange")):  # globos en el techo
        s.pon("d", 1, v, 4, f"{c}_concrete")
        s.pon("d", 1, v, 3, "iron_chain[axis=y]")


def bazar(s):
    """Juguetes, objetos raros y cosas de medio mundo. Despacha Gus."""
    s.viste("dark_oak_planks", "", nucleo="purple_terracotta")
    s.suelo("spruce_planks", "dark_oak_planks")
    # El mostrador, y detrás, la pared de los tesoros.
    s.mostrador("d", range(2, 7), "dark_oak_planks", None)
    s.pon("d", 1, 2, 2, "polydecorations:globe[facing=$d]")
    s.pon("d", 1, 6, 2, "potted_flowering_azalea_bush")
    s.pon("d", 1, 1, 1, "polydecorations:cardboard_box[facing=$d]")
    s.pon("d", 0, 7, 1, "bookshelf")
    s.pon("d", 0, 7, 2, "decorated_pot[cracked=false,facing=$d,waterlogged=false]")
    s.pon("d", 1, 7, 1, "polydecorations:basket[facing=$d]")
    for v, cosas in ((2, ["clock", "spyglass", "compass"]), (6, ["amethyst_shard", "heart_of_the_sea", "goat_horn"])):
        s.balda("d", 0, v, 2, cosas, madera="dark_oak")
        s.pon("d", 0, v, 1, "bookshelf")
    s.fila("d", [1, 2], [9, 10], 1, "purple_carpet")
    s.pon("d", 0, 9, 1, "chiseled_bookshelf[facing=$d,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=false]")
    s.pon("d", 0, 9, 2, "lantern[hanging=false]")
    s.pon("d", 0, 10, 1, "polydecorations:basket[facing=$d]")
    s.vitrina("dark_oak", {
        ("i", 1): (["firework_rocket@arma/traca", "snowball@arma/bola_nieve", "bone_block@arma/dado"], "arma/bola_nieve", 0.75), ("i", 0): (["blaze_rod@arma/bengala", "crossbow@arma/pistola", "feather@arma/pollo_goma"], "arma/traca", 0.75),
        ("d", 1): (["ender_eye@arma/bola_cristal", "blaze_rod@arma/bengala", "bone_block@arma/dado"], "arma/lampara", 0.75), ("d", 0): (["feather@arma/paraguas", "lantern@arma/farol", "ender_eye@arma/bola_cristal"], "arma/pollo_goma", 0.75)})
    # La pared de las rarezas, para curiosear.
    for v, cosas in ((3, ["crossbow@arma/confeti", "feather@arma/pollo_goma", "snowball@arma/bola_nieve"]), (5, ["trident", "totem_of_undying", "nautilus_shell"]), (7, ["recovery_compass", "brush", "echo_shard"])):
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
    s.cartel("i", 4)
    s.cartel("d", 4)
    for ala in "id":
        for v, c in ((2, "soul_lantern"), (5, "lantern"), (8, "soul_lantern")):
            s.pon(ala, 2, v, 4, f"{c}[hanging=true]")


def cafeteria(s, base="spruce_planks"):
    s.viste("bricks", "i", nucleo="spruce_planks")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    s.balda("i", 0, 2, 2, ["brown_dye", "cookie", "brown_dye"], madera="spruce")
    s.balda("i", 0, 7, 2, ["cookie", "cake", "cookie"], madera="spruce")
    for v in (1, 4, 7):
        s.lampara("i", 1, v)
    for v in (1, 5):
        s.lampara("d", 1, v)
    s.sale("vaho", "i", 0, 3, 2.1)


def restaurante(s, color, mesa="candle[candles=3,lit=true]"):
    """Cocina a la vista a un lado y mesas al otro."""
    s.viste("red_concrete", "i", nucleo="white_concrete", techo="white_concrete")
    s.suelo("polished_diorite", f"{color}_terracotta" if color in ("white", "light_gray") else "smooth_quartz")
    s.mostrador("i", range(1, 8), f"{color}_concrete", None)
    s.fila("i", [1], (1, 3, 5, 7), 2, ["cake[bites=0]", "polydecorations:basket[facing=$d]", "potted_red_tulip", "tsa:small_gold_coin_piles[rotation=2]"])
    for v in range(1, 8):
        s.pon("i", 0, v, 1, ["smoker[facing=$d,lit=true]", "barrel[facing=up]", "furnace[facing=$d,lit=true]"][v % 3])
    for v in (0, 3, 6):
        s.mesa("d", v, mesa)
    s.fila("d", [0], (0, 4, 8), 1, "polydecorations:long_flower_pot[axis=z]")
    for ala in "id":
        s.cartel(ala, 3)
    for ala in "id":  # zócalo de cuadros, como en los de carretera
        x = s.pared if ala == "i" else s.ancho - 1 - s.pared
        for z in range(2, 11):
            if "glass" not in s.M.ver(x, s.y + 1, z):
                s.M.pon(x, s.y + 1, z, "black_concrete" if z % 2 else "white_concrete")
    s.sale("humo", "i", 0, 1, 2.1)
    s.sale("humo", "i", 0, 4, 2.1)


def sushi(s):
    s.viste("stripped_bamboo_block[axis=y]", "", nucleo="red_concrete", techo="bamboo_mosaic")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    # Farolillos de papel y cortinillas.
    for ala in "id":
        for v in (2, 6):
            s.pon(ala, 1, v, 4, "red_wool" if ala == "i" else "white_wool")
        s.pon(ala, 0, 8, 1, "potted_cherry_sapling")
    s.sale("vaho", "i", 0, 1, 2.4)
    s.sale("vaho", "d", 0, 5, 2.4)


def sastreria(s):
    """Mochilas, telas y complementos."""
    s.viste("stripped_birch_wood[axis=y]", "", nucleo="pink_terracotta")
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
    s.cartel("i", 4)
    s.cartel("d", 4)
    for ala in "id":
        for v in (3, 7):
            s.lampara(ala, 2, v)


def bar(s):
    s.viste("spruce_planks", "i", nucleo="stripped_spruce_wood[axis=y]")
    s.suelo("dark_oak_planks")
    s.mostrador("i", range(1, 8), "stripped_dark_oak_wood[axis=z]", None)
    s.fila("i", [1], (1, 3, 6), 2, ["candle[candles=2,lit=true]", "potted_poppy", "lantern[hanging=false]"])
    s.fila("i", [0], range(1, 8), 1, ["barrel[facing=$d]", "barrel[facing=$d]", "brewing_stand"])
    s.fila("i", [0], (1, 2, 5, 7), 2, "barrel[facing=$d]")
    for v in (1, 3, 5, 7):
        s.silla("i", 2, v, "f", "darkoak")
    for v in (0, 4):
        s.mesa("d", v)
    s.pon("d", 0, 7, 1, "barrier")
    s.pon("d", 0, 3, 1, "polydecorations:brazier[lit=true]")
    s.cartel("i", 3)
    s.cartel("d", 3)
    s.figura("rotulo/jukebox", "d", 0, 7, 2.12, 0.75, fuera=0.0)
    s.sale("notas", "d", 0, 7, 3.5)
    for v in (1, 4, 7):
        s.lampara("i", 1, v)
    s.lampara("d", 1, 5)


def armeria(s):
    """Armas, armaduras y kits, con Casilda a un lado; al otro, las armas especiales de Fausto y su forja."""
    s.viste("deepslate_bricks", "id", techo="dark_oak_planks", nucleo="dark_oak_planks")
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
    # El mostrador de los inventos, con la forja detrás.
    s.mostrador("i", range(2, 7), "polished_blackstone_bricks", None)
    s.pon("i", 1, 2, 2, "lantern[hanging=false]")
    s.pon("i", 1, 6, 2, "grindstone[face=floor,facing=$d]")
    for v, cosas in ((2, ["iron_sword@arma/brasa", "bow@arma/enredadera", "mace@arma/campanazo"]), (6, ["crossbow@arma/ballesta", "iron_sword@arma/jamon", "iron_hoe@arma/guadana"])):
        s.pon("i", 0, v, 1, "blast_furnace[facing=$d,lit=true]")
        s.balda("i", 0, v, 2, cosas, madera="dark_oak")
    s.pon("i", 0, 7, 1, "lava_cauldron")
    s.pon("i", 0, 8, 1, "target[power=0]")
    s.pon("i", 0, 8, 2, "target[power=0]")
    s.atiende("arsenal", "i", 4)
    s.atiende("armeria", "d", 4)
    s.cartel("i", 3, sube=0.25)
    s.cartel("d", 3, sube=0.25)
    s.figura("rotulo/panoplia", "i", 0, 4, 4.5, 5 / 3, fuera=-0.42)
    s.figura("rotulo/panoplia_clasica", "d", 0, 4, 4.5, 5 / 3, fuera=-0.42)
    for ala, v in (("i", 2), ("i", 7), ("d", 1), ("d", 7)):
        s.pon(ala, 1, v, 4, "lantern[hanging=true]")
    s.sale("chispas", "i", 0, 7, 2.1)


def comida(s):
    """La pizzería, que también vende comida para llevar: el horno y quien despacha a un lado, y mesas al otro."""
    for _ in range(4):
        s.rng.choice(range(4))  # el azar de restaurante(), para que el resto de la ciudad no cambie
    s.viste("bricks", "i", nucleo="bricks")
    s.suelo("red_terracotta", "white_concrete")
    s.fila("i", [1], (2, 4, 6), 1, "red_concrete")
    s.fila("i", [1], (3, 5, 7), 1, "white_concrete")
    s.pon("i", 1, 6, 2, "polydecorations:basket[facing=$d]")
    s.pon("i", 1, 7, 2, "potted_red_tulip")
    for v, cosas in ((2, ["bread", "cookie", "pumpkin_pie"]), (6, ["cooked_beef", "cooked_chicken", "baked_potato"])):
        s.pon("i", 0, v, 1, "smoker[facing=$d,lit=true]")
        s.balda("i", 0, v, 2, cosas, madera="spruce")
    s.pon("i", 0, 7, 1, "furnace[facing=$d,lit=true]")
    # El horno de leña.
    s.pon("i", 0, 8, 1, "bricks")
    s.pon("i", 0, 8, 2, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    s.pon("i", 0, 8, 3, "brick_slab[type=top]")
    s.pon("i", 0, 8, 4, "brick_wall")
    s.pon("i", 0, 9, 1, "bricks")
    s.pon("i", 0, 9, 2, "bricks")
    s.pon("i", 0, 9, 3, "brick_slab[type=bottom]")
    for v in (2, 6):
        s.mesa("d", v)
    s.pon("d", 0, 5, 1, "polydecorations:long_flower_pot[axis=z]")
    s.vitrina("spruce", {
        ("i", 1): (["bread", "cookie", "bread"], "minecraft:bread", 0.95), ("i", 0): (["apple", "golden_apple", "carrot"], "minecraft:golden_apple", 0.95),
        ("d", 1): (["pumpkin_pie", "cookie", "melon_slice"], "minecraft:pumpkin_pie", 0.95), ("d", 0): (["cooked_beef", "cooked_porkchop", "cooked_chicken"], "minecraft:cooked_beef", 0.95)})
    s.atiende("comida", "i", 4)
    s.cartel("i", 4)
    s.cartel("d", 3)
    s.figura("arma/pizza_picante", "i", 1, 2, 2.08, 0.85, tumbada=True)
    for v in (2, 7):
        s.lampara("d", 1, v)
    s.lampara("i", 2, 5)


def cine(s):
    s.viste("red_terracotta", "i", nucleo="black_concrete", techo="black_concrete")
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
    s.neones.append(dict(s.punto("d", 4, 2.35), t="3...", e=1.15, m={"n": "rotulo/pantalla", "y": round(s.punto("d", 4, 3.0)["y"], 2), "ancho": 5.2, "dentro": True}))
    s.pon("i", 1, 8, 1, "polydecorations:cardboard_box[facing=$n]")
    s.cartel("i", 1, 0)
    s.cartel("i", 5, 1)


def hotel(s):
    s.viste("stripped_oak_wood[axis=y]", "i", nucleo="blue_terracotta", techo="smooth_quartz")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    for ala in "id":
        s.lampara(ala, 1, 2)
        s.lampara(ala, 1, 6)


def taller(s):
    """La forja de Roque: a la derecha, el fuego, el temple y las herramientas; a la izquierda, su mostrador con el yunque y lo que espera a que lo recojan."""
    for ala in range(2):
        for v in (1, 2, 4, 5, 7, 8):
            for n in (4, 2, 2)[:3 if v % 3 == 1 else 2]:
                s.rng.choice(range(n))  # el azar del mercado que había aquí, para que el resto de la ciudad no cambie
    s.viste("bricks", "id", techo="spruce_planks", nucleo="stripped_spruce_wood[axis=y]")
    s.suelo("cobbled_deepslate", "polished_andesite")
    # El mostrador, con el yunque a mano.
    s.mostrador("d", range(2, 7), "spruce_planks", None)
    s.pon("d", 1, 3, 2, "anvil[facing=$n]")
    s.pon("d", 1, 6, 2, "grindstone[face=floor,facing=$d]")
    s.pon("d", 1, 2, 2, "lantern[hanging=false]")
    for v, cosas in ((2, ["iron_pickaxe", "diamond_axe", "iron_shovel"]), (6, ["shield", "golden_helmet", "diamond_boots"])):
        s.pon("d", 0, v, 1, "barrel[facing=$d,open=false]")
        s.balda("d", 0, v, 2, cosas, madera="spruce")
    s.pon("d", 0, 8, 1, "smithing_table")
    s.pon("d", 0, 9, 1, "enchanting_table")
    # La fragua: dos hornos, el hierro fundido en medio y la campana que se lleva el humo.
    for v, b in ((1, "raw_iron_block"), (2, "blast_furnace[facing=$d,lit=true]"), (3, "lava_cauldron"), (4, "blast_furnace[facing=$d,lit=true]"), (6, "water_cauldron[level=3]"), (8, "coal_block"), (9, "raw_iron_block")):
        s.pon("i", 0, v, 1, b)
    s.pon("i", 0, 8, 2, "raw_copper_block")
    for v in (2, 4):
        s.pon("i", 0, v, 2, "bricks")
    for v in (2, 3, 4):
        s.pon("i", 0, v, 3, "brick_stairs[facing=$f,half=top,shape=straight,waterlogged=false]" if v == 3 else "bricks")
        s.pon("i", 0, v, 4, "bricks")
    s.pon("i", 1, 3, 1, "damaged_anvil[facing=$n]")
    s.pon("i", 1, 6, 4, "iron_chain[axis=y]")
    s.vitrina("spruce", {
        ("i", 1): (["iron_pickaxe", "iron_axe", "iron_shovel"], "minecraft:diamond_pickaxe", 0.95), ("i", 0): (["iron_helmet", "iron_chestplate", "iron_boots"], "minecraft:iron_chestplate", 0.95),
        ("d", 1): (["diamond_sword", "enchanted_book", "diamond_axe"], "minecraft:mace", 0.95), ("d", 0): (["name_tag", "iron_ingot", "diamond"], "minecraft:enchanted_book", 0.85)})
    s.atiende("taller", "d", 4)
    s.cartel("i", 6)
    s.cartel("d", 4)
    s.figura("rotulo/herramientas", "d", 0, 4, 4.5, 5 / 3, fuera=-0.42)
    for ala, v in (("i", 8), ("d", 1), ("d", 7)):
        s.pon(ala, 1, v, 4, "lantern[hanging=true]")
    s.sale("chispas", "i", 0, 3, 2.1)
    s.sale("chispas", "d", 1, 3, 3.1)


def radio(s):
    """Musicalvos, la tienda de instrumentos: Lola tras el mostrador y, enfrente, los que se pueden probar (juego/Instrumentos.java)."""
    s.viste("stripped_birch_wood[axis=y]", "", nucleo="cyan_concrete")
    s.suelo("spruce_planks", "stripped_spruce_wood[axis=x]")
    un = lambda *cuales: [f"note_block@arma/{c}" for c in cuales]
    # El mostrador, con el micrófono, las partituras y los discos.
    s.mostrador("i", range(2, 7), "gray_concrete", None)
    for v, b in ((2, "note_block"), (3, "tsa:document_stack[rotation=2]"), (5, "waxed_oxidized_lightning_rod[facing=up]"), (6, "jukebox[has_record=true]")):
        s.pon("i", 1, v, 2, b)
    for v, cosas in ((2, un("triangulo", "castanuelas", "cencerro")), (6, ["music_disc_cat", "music_disc_otherside", "music_disc_blocks"])):
        s.pon("i", 0, v, 1, "bookshelf")
        s.balda("i", 0, v, 2, cosas, madera="spruce")
    s.fila("i", [0], (8, 9), 1, "note_block")
    s.pon("i", 0, 8, 2, "note_block")
    # La pared de los instrumentos, sobre los altavoces.
    for v, cosas in ((1, un("guitarra", "electrica", "violin")), (3, un("keytar", "acordeon", "gaita")), (5, un("trompeta", "saxofon", "silbato")), (7, un("tambor", "maracas", "pandereta"))):
        s.pon("d", 0, v, 1, "note_block")
        s.balda("d", 0, v, 2, cosas, madera="spruce")
    for v in (2, 4, 6):
        s.pon("d", 0, v, 1, "gray_concrete")
        if v != 4:  # Ahí está el cartel.
            s.pon("d", 0, v, 2, "lantern[hanging=false]")
    s.alfombra("d", [1, 2], range(2, 8), "cyan")
    s.planta("d", 0, 9)
    s.vitrina("spruce", {
        ("i", 1): (un("electrica", "guitarra", "violin"), "arma/electrica", 0.8), ("i", 0): (un("trompeta", "saxofon", "gaita"), "arma/saxofon", 0.8),
        ("d", 1): (un("acordeon", "keytar", "electrica"), "arma/acordeon", 0.75), ("d", 0): (un("tambor", "maracas", "pandereta"), "arma/tambor", 0.75)})
    s.atiende("instrumentos", "i", 4)
    s.cartel("i", 3, sube=0.4)
    s.cartel("d", 3, sube=0.4)
    s.sale("notas", "d", 0, 4, 2.4)
    for ala in "id":
        for v in (2, 7):
            s.lampara(ala, 2, v)


def peluqueria(s):
    s.viste("white_concrete", "", nucleo="light_blue_concrete", techo="smooth_quartz")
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
    s.cartel("d", 1, 1)
    s.cartel("d", 5, 0)


def escuela(s):
    s.viste("white_terracotta", "", nucleo="oak_planks")
    s.suelo("birch_planks", "oak_planks")
    x = s.ancho - 2  # la pizarra, en la pared derecha
    for v in range(2, 8):
        for h in (1, 2, 3):
            s.M.pon(x, s.y + h, 2 + v, "stripped_oak_wood[axis=z]" if h == 1 else "green_terracotta")
    s.cartel("d", 2)
    for v in (1, 3, 5, 7):
        s.pon("i", 2, v, 1, "polydecorations:oak_table")
        s.pon("i", 2, v, 2, "tsa:document_stack[rotation=2]")
        s.silla("i", 1, v, "d", "oak")
    s.pon("d", 1, 2, 1, "lectern[facing=$d,has_book=true]")
    s.pon("d", 0, 8, 1, "polydecorations:globe[facing=$d]")
    s.mueble("d", 0, 0, "shelf")
    s.fila("i", [0], (0, 8), 1, "bookshelf")
    s.cartel("i", 3)


def fiesta(s):
    """La pista: suelo de luces, bola de espejos, tocadiscos y barra."""
    s.viste("black_concrete", "id", nucleo="black_concrete", techo="black_concrete")
    s.suelo("black_concrete")
    colores = ["magenta", "purple", "blue", "light_blue", "pink"]
    for x, z in s.dentro:
        if (x * 3 + z * 5) % 4:
            s.M.pon(x, s.y, z, f"{colores[(x * x + z * 3) % 5]}_stained_glass")
            s.M.pon(x, s.y - 1, z, "sea_lantern")
    for v in (2, 6):
        s.fila("i", [0], [v], 1, "note_block")
        s.fila("i", [0], [v], 2, "note_block")
    s.pon("i", 0, 4, 1, "barrier")
    s.figura("rotulo/jukebox", "i", 0, 4, 2.12, 0.75)
    s.sale("notas", "i", 0, 4, 3.5)
    s.mostrador("d", range(5, 9), "blue_concrete", None, u=0)
    s.pon("d", 0, 6, 1, "sea_lantern")
    s.pon("d", 0, 8, 1, "sea_lantern")
    s.fila("d", [0], (5, 7), 2, "candle[candles=3,lit=true]")
    s.pon("d", 0, 6, 2, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=true]")
    s.mueble("d", 0, 1, "bench")
    s.figura("rotulo/gira_bola", "i", 1, 4, 4.45, 0.36, modo="giro")
    s.figura("rotulo/haz", "i", 1, 4, 4.3, 1.45, modo="giro")
    for ala, u, v, quien, doble in (("i", 2, 2, "efe", "candela"), ("i", 2, 6, "kai", "iker"), ("d", 1, 3, "zuri", "nuria")):
        x, z = s.sitio(ala, u, v)
        a, y, b = s.M.abs(x, s.y + 1, z)
        BAILES.append({"x": a + 0.5, "y": y, "z": b + 0.5, "giro": 60 * v, "quien": quien, "bedrock": doble})
    s.cartel("i", 3)
    s.cartel("d", 3)


def oficina(s):
    s.viste("white_concrete", "", nucleo="cyan_terracotta", techo="smooth_quartz")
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
    s.cartel("i", 3)
    s.cartel("d", 3)


def spa(s):
    s.viste("bamboo_mosaic", "", nucleo="stripped_birch_wood[axis=y]")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    for v in (1, 5):
        s.sale("vaho", "d", 0, v, 2.0)
    s.fila("d", [1], (1, 5), 1, "potted_azalea_bush")
    for ala in "id":
        s.lampara(ala, 1, 3)


def museo(s):
    s.viste("red_terracotta", "", nucleo="red_terracotta", techo="smooth_quartz")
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
    s.cartel("i", 3)
    s.cartel("d", 3)
    # La joya de la colección, en el centro de la sala.
    s.pon("i", 2, 5, 1, "gold_block")
    s.figura("rotulo/gira_peine", "i", 2, 5, 2.75, 0.36, modo="giro")
    for ala in "id":
        s.lampara(ala, 1, 4)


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
    s.muro = "gray_concrete"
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
    s.cartel("i", 2)
    s.cartel("d", 2)


LOCALES = {
    "BANCO DE PELO": ("oak", banco), "LIBRERÍA": ("spruce", libreria), "JUGUETES": ("birch", juguetes), "EL BAZAR": ("darkoak", bazar), "CAFÉ BRILLO": ("spruce", cafeteria),
    "PIZZA CALVA": ("spruce", comida),
    "CALVOBURGER": ("birch", lambda s: restaurante(s, "yellow", "polydecorations:basket[facing=north]")),
    "SUSHI": ("bamboo", sushi), "SASTRERÍA": ("birch", sastreria), "BAR IVY": ("darkoak", bar), "ARMERÍA": ("darkoak", armeria), "CINE CALVO": ("crimson", cine), "HOTEL IVY": ("oak", hotel),
    "TALLER": ("spruce", taller), "MUSICALVOS": ("darkoak", radio), "PELUQUERÍA (CERRADA)": ("spruce", peluqueria), "ESCUELA": ("oak", escuela), "SALA DE FIESTAS": ("warped", fiesta),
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


ARRIBA = {"HOTEL IVY": [piso_hotel], "SPA": [piso_hotel], "CALVOS INC.": [piso_oficina], "BANCO DE PELO": [piso_oficina], "MUSICALVOS": [piso_oficina, piso_vivienda], "ESCUELA": [piso_oficina],
          "TALLER": [piso_almacen, piso_vivienda], "JUGUETES": [piso_almacen, piso_vivienda], "LIBRERÍA": [piso_almacen, piso_vivienda], "MUSEO DEL PEINE": [piso_almacen, piso_oficina]}


def amueblar(M, nombre, ancho, fondo, y, pisos, rng, neones, reserva=()):
    """M = Marco de la puerta a altura cero; `y` = suelo del bajo."""
    madera, local = LOCALES.get(nombre, ("oak", salon))
    local(Local(M, ancho, fondo, y, 4, madera, rng, neones, reserva, oficios.COMERCIOS.get(nombre)))
    plantas = ARRIBA.get(nombre, [piso_vivienda])
    for p in range(1, pisos):
        plantas[(p - 1) % len(plantas)](Local(M, ancho, fondo, y + 5 + (p - 1) * 4, 3, madera, rng, neones, reserva))
