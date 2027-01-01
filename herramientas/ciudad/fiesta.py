"""El Party Club Sahur por dentro, planta a planta. Fragmento de ciudad.py.

  sótano       La Pista: escenario, suelo que se enciende, barra y galería
  planta baja  vestíbulo, con guardarropa y la escalera que baja
  1.ª          coctelería, con acuario
  2.ª          máquinas de baile y fotomatón
  3.ª          sala VIP, con reservados y balcón
  azotea       terraza de la sala VIP, con piscina

El edificio (fachada, forjados, escalera y piscina) está en sahur.py.

`obra(L)` pone los bloques con L.pon(x, y, z, bloque), en coordenadas del mundo. `datos(o)` es lo que va a ciudad.json, en «fiesta»:
las piezas (modelos de generar_fiesta.py), la gente, lo que se toca, los asientos y qué música suena en cada sitio (Comercios, SalaFiestas y MusicaFiesta.java, y juego/Fiesta.java).
"""
import json
import math
import random
from pathlib import Path

import sahur

MEDIDAS = json.loads((Path(__file__).resolve().parents[2] / "mod/src/main/resources/calvoscraft/fiesta.json").read_text())
# La pista: por dentro, de X0 a X1, de Z0 a Z1 y de pie en S. La galería, de pie en G.
X0, X1, Z0, Z1, S, TECHO, G = -91, -66, -22, -8, 61, 71, 66
BAILE = (-82, -73, -20, -11)  # baldosas que se encienden
ESCENARIO = -71  # desde aquí hacia el este
OSCURO, LISTON, COBRE, BARRA_COBRE = "deepslate_tiles", "stripped_dark_oak_wood[axis=y]", "waxed_cut_copper", "waxed_copper_bars"
FAROL, CADENA = "lantern[hanging=true]", "waxed_copper_chain[axis=y]"
GIROS = {"sur": 0, "norte": 180, "oeste": 90, "este": -90}
#: Los que se ven en Java y su doble en Bedrock, que solo tiene los modelos de los vecinos.
DOBLES = {"alex": "lucia", "ari": "nuria", "kai": "iker", "steve": "chema", "makena": "lola", "sunny": "gus", "noor": "remedios", "efe": "candela", "zuri": "maruja"}
#: Altura del asiento y sitios de cada mueble en el que uno se sienta.
SIENTA = {"sofa": 0.46, "taburete": 0.86}


class Obra:
    def __init__(self, L):
        self.L, self.figuras, self.gente, self.toca, self.asientos, self.ambiente = L, [], [], [], [], []
        self.reservados, self.dj = [], None
        self.rng = random.Random(1231)

    def pon(self, x, y, z, b):
        self.L.pon(x, y, z, b)

    def caja(self, x0, x1, y0, y1, z0, z1, b):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.pon(x, y, z, b(x, y, z) if callable(b) else b)

    def pieza(self, nombre, x, y, z, mira, modo="", vista=0.5, **mas):
        """Una pieza de generar_fiesta.py con los pies en y, y de cara a `mira`."""
        m, g = MEDIDAS[nombre], GIROS.get(mira, mira)
        a = math.radians(g)
        # El centro del dibujo no siempre cae en el punto de apoyo.
        dx, dz = m["x"] * math.cos(a) - m["z"] * math.sin(a), m["x"] * math.sin(a) + m["z"] * math.cos(a)
        self.figuras.append({"m": f"fiesta/{nombre}", "x": round(x + dx, 3), "y": round(y + m["alza"], 3), "z": round(z + dz, 3), "giro": g, "e": m["e"], "modo": modo, "vista": vista, **mas})

    def mueble(self, nombre, x, y, z, mira, que=None, alto=None, fondo=None, material="hierro", **mas):
        """Una pieza con bloques invisibles debajo: no se atraviesa y se puede tocar. `que`: lo que pasa al tocarla. `fondo`: de dónde a dónde llegan los bloques, si no es la pieza entera."""
        self.pieza(nombre, x, y, z, mira, **mas)
        m, a = MEDIDAS[nombre], math.radians(GIROS.get(mira, mira))
        f0, f1 = fondo or (m["z"] - m["fondo"] / 2, m["z"] + m["fondo"] / 2)
        # Un mueble apunta siempre a un lado de los cuatro, o casi: basta con girar su caja.
        esquinas = [(x + u * math.cos(a) - v * math.sin(a), z + u * math.sin(a) + v * math.cos(a)) for u in (-m["ancho"] / 2, m["ancho"] / 2) for v in (f0, f1)]
        x0, x1, z0, z1 = min(q[0] for q in esquinas), max(q[0] for q in esquinas), min(q[1] for q in esquinas), max(q[1] for q in esquinas)
        celdas = [(i, k) for i in range(math.floor(x0), math.floor(x1) + 1) for k in range(math.floor(z0), math.floor(z1) + 1) if (min(i + 1, x1) - max(i, x0)) * (min(k + 1, z1) - max(k, z0)) >= 0.42]
        celdas = celdas or [(math.floor(x), math.floor(z))]
        for i, k in celdas:
            for h in range(alto or max(1, round(m["alto"]))):
                if "obra" in self.L.ver(i, math.floor(y) + h, k) or self.L.ver(i, math.floor(y) + h, k).split("[")[0] in ("air", "light") or "carpet" in self.L.ver(i, math.floor(y) + h, k):
                    self.pon(i, math.floor(y) + h, k, f"calvoscraft:obra[material={material}]")
                    if que:
                        self.toca.append([i, math.floor(y) + h, k, que])
        clase = nombre.split("_")[0]
        if clase in SIENTA:
            n = max(1, round((m["ancho"] - 0.2) / 0.95))
            for q in range(n):
                u = (q - (n - 1) / 2) * (m["ancho"] - 0.4) / n
                v = 0.12 if clase == "sofa" else 0
                self.asientos.append([round(x + u * math.cos(a) - v * math.sin(a), 3), round(y + SIENTA[clase], 3), round(z + u * math.sin(a) + v * math.cos(a), 3), GIROS.get(mira, mira)])
            self.toca += [[i, math.floor(y), k, "asiento"] for i, k in celdas]

    def tocar(self, que, x0, x1, y0, y1, z0, z1):
        self.toca += [[x, y, z, que] for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)]

    def suelta(self, modelo, x, y, z, mira, e, modo="", vista=0.5, **mas):
        self.figuras.append({"m": modelo, "x": x, "y": y, "z": z, "giro": GIROS.get(mira, mira), "e": e, "modo": modo, "vista": vista, **mas})

    def reservado(self, x, y, z):
        """Una mesa de la sala VIP: en ella se piden botellas (juego/Reservado.java)."""
        self.mueble("mesita_vip", x, y, z, "norte", f"reservado{len(self.reservados)}")
        self.reservados.append([x, round(y + 0.5, 3), z])  # en el tablero, entre las dos copas

    def persona(self, quien, x, y, z, mira, baila=False):
        self.gente.append({"quien": quien, "bedrock": DOBLES.get(quien, quien), "x": x, "y": y, "z": z, "giro": GIROS.get(mira, mira), "baila": baila})


# --- Sótano: La Pista -----------------------------------------------------------------------------------------------
def pared(x, y, z, k):
    """Zócalo de listones hasta la galería, friso de cobre y tejas de pizarra con pilastras."""
    if y == S:
        return "polished_blackstone_bricks"
    if y == G - 1:
        return COBRE
    if k % 6 == 0:
        return "polished_deepslate" if y < G - 1 else COBRE
    return LISTON if y < G - 1 else COBRE if y == TECHO - 1 else "purple_terracotta"


def pista(o):
    o.caja(X0 - 1, X1 + 1, S - 1, TECHO, Z0 - 1, Z1 + 1, lambda x, y, z: pared(x, y, z, z - Z0 + 1 if x in (X0 - 1, X1 + 1) else x - X0) if x in (X0 - 1, X1 + 1) or z in (Z0 - 1, Z1 + 1) else "air")
    o.caja(X0 - 1, X1 + 1, TECHO, TECHO, Z0 - 1, Z1 + 1, OSCURO)
    bx0, bx1, bz0, bz1 = BAILE

    def suelo(x, y, z):
        if bx0 <= x <= bx1 and bz0 <= z <= bz1:
            return "black_concrete"
        if bx0 - 1 <= x <= bx1 + 1 and bz0 - 1 <= z <= bz1 + 1:
            return COBRE
        return "polished_deepslate" if (x + z) % 2 else "polished_blackstone"
    o.caja(X0 - 1, X1 + 1, S - 1, S - 1, Z0 - 1, Z1 + 1, suelo)
    o.suelta("fiesta/pista", (bx0 + bx1 + 1) / 2, S + 0.02, (bz0 + bz1 + 1) / 2, "sur", (bx1 - bx0 + 1) / 3, vista=0.6)
    # Escenario, con los escalones a los lados.
    e = ESCENARIO
    o.caja(e, X1, S, S, Z0, Z1, "dark_oak_planks")
    for z in range(Z0, Z1 + 1):
        o.pon(e, S, z, "ochre_froglight[axis=y]" if (z - Z0) % 4 == 2 else COBRE)
    for z in (Z0, Z1):
        o.pon(e - 1, S, z, "dark_oak_stairs[facing=east,half=bottom,shape=straight]")
    # Telón a los lados del ecualizador.
    for z in range(Z0, Z1 + 1):
        lado = z < -19 or z > -12
        for y in range(S + 1, TECHO):
            o.pon(X1, y, z, ("purple_wool" if z % 2 else "purple_terracotta") if lado else "black_concrete" if y in (S + 1, TECHO - 1) else "air")
    for z in range(-19, -11):
        o.pon(X1, TECHO - 1, z, "purple_wool")
    o.suelta("fiesta/ecualizador", X1 + 0.94, S + 4.75, -15.0, "oeste", 2.66, vista=0.7)
    o.mueble("cabina", e + 1.6, S + 1, -15.0, "oeste", "cabina")
    o.mueble("altavoz", e + 1.0, S + 1, -20.4, 78)
    o.mueble("altavoz", e + 1.0, S + 1, -9.6, 102)
    # Quien pincha, sobre una tarima: se le ve desde la pista por encima de la cabina. El mismo sitio ocupa un jugador en su turno (juego/Cabina.java).
    o.caja(e + 2, e + 4, S + 1, S + 1, -17, -14, "dark_oak_slab[type=bottom]")
    o.dj = [e + 2.65, S + 1.5, -15.0]
    o.persona("sunny", *o.dj, "oeste")
    o.ambiente.append({"p": "notas", "x": e + 1.6, "y": S + 3.2, "z": -15.0})
    # Vigas con los focos. Cada haz sale de su lente e ilumina la pista.
    for x in (-74, -81):
        o.caja(x, x, TECHO - 1, TECHO - 1, Z0, Z1, "waxed_copper_grate")
    colores = ("coral", "ambar", "turquesa", "violeta")
    for i, x in enumerate((-74, -81)):
        for j, z in enumerate((-20, -17, -14, -11)):
            c = colores[(j + 2 * i) % 4]
            o.pieza(f"foco_{c}", x + 0.5, TECHO - 1, z + 0.5, "este" if i else "oeste")
            lado = (1 if i == 0 else -1) * (-1 if j % 2 else 1)
            haz(o, c, (x + 0.5, TECHO - 1.7, z + 0.5), [(-77 + 3.4 * v * lado, S, -15 + (z + 15.5) * (0.45 if v > 0 else -0.35)) for v in (1, -1)])
    o.pieza("bola", -77.0, TECHO - 2.0, -15.0, "sur", "giro")
    for z in (-16, -15):
        o.caja(-78, -77, TECHO - 1, TECHO - 1, z, z, "waxed_copper_grate")
    # Galería y barra de debajo.
    o.caja(X0, -85, G - 1, G - 1, Z0, Z1, lambda x, y, z: COBRE if x == -85 else "dark_oak_planks")
    for z in range(Z0 + 3, Z1 - 1):
        o.pon(-85, G, z, BARRA_COBRE)
    o.caja(-88, -88, S, S, -19, -11, "stripped_dark_oak_wood[axis=z]")
    for z in range(-19, -10):
        o.pon(-87, S, z, "dark_oak_trapdoor[facing=east,half=top,open=false,powered=false,waterlogged=false]")
    o.pieza("botellero", X0, S + 0.9, -17.4, "este")
    o.pieza("botellero", X0, S + 0.9, -12.6, "este")
    for k in range(5):
        o.mueble("taburete", -86.1, S, -18.2 + 1.7 * k, "oeste")
    for z in (-19, -15, -11):
        o.pon(-88, G - 2, z, FAROL)
    o.persona("noor", -89.4, S, -14.0, "este")
    o.tocar("barra", -88, -87, S, S, -19, -11)
    # Reservados: bajo la escalera y en la pared del río.
    for x in (-76.9, -80.4):
        o.mueble("sofa_granate" if x > -78 else "sofa_verde", x, S, -21.4, "sur")
    o.mueble("mesita", -78.7, S, -21.2, "sur")
    o.mueble("sofa_granate", -76.6, S, -7.6, "norte")
    o.mueble("mesita", -74.7, S, -7.9, "norte")
    # Galería: sofás que miran a la pista.
    for z in (-17.4, -12.6):
        o.mueble("sofa_azul", -88.2, G, z, "este")
    o.mueble("mesita", -88.0, G, -15.0, "este")
    o.pieza("cartel_vinilo", X0, G + 0.9, -17.4, "este")
    o.pieza("cartel_bola", X0, G + 0.9, -12.6, "este")
    for z in (-20, -15, -10):
        o.pon(-90, TECHO - 1, z, CADENA)
        o.pon(-90, TECHO - 2, z, FAROL)
    # Bombillas de cobre metidas en las pilastras.
    for k in range(6, X1 - X0, 6):
        for z in (Z0 - 1, Z1 + 1):
            o.pon(X0 + k, G + 2, z, "waxed_copper_bulb[lit=true,powered=false]")
    for x, z in ((-90, -20), (-90, -15), (-90, -10), (-86, -20), (-86, -10)):
        o.pon(x, 63, z, "light[level=11]")
    for quien, x, z, g in (("alex", -79.6, -17.2, 200), ("kai", -77.2, -18.4, 150), ("ari", -75.4, -13.6, 20), ("steve", -78.4, -12.6, -40), ("makena", -74.4, -16.8, 80)):
        o.persona(quien, x, S, z, g, True)
    for x, y, z in ((-77, 64, -15), (-81, 64, -19), (-73, 64, -19), (-81, 64, -11), (-73, 64, -11), (-68, 66, -15), (-68, 66, -20), (-68, 66, -10), (-79, 69, -12), (-74, 69, -19)):
        o.pon(x, y, z, "light[level=12]")
    escaleras(o)


def haz(o, color, lente, suelos, ancho=0.8):
    """Luz de un foco que barre la pista: de dónde sale y los puntos del suelo a los que apunta, por turnos (Comercios.Haz)."""
    puntos = [lente, *suelos]
    x, z = ((min(p[q] for p in puntos) + max(p[q] for p in puntos)) / 2 for q in (0, 2))
    lado = max(max(abs(p[0] - x), abs(p[2] - z)) for p in puntos)
    o.figuras.append({"m": f"fiesta/haz_{color}", "modo": "haz", "x": round(x, 3), "y": S, "z": round(z, 3), "e": ancho, "ancho": round(2 * lado + 3, 2), "vista": 0.6,
                      "lente": [round(v, 3) for v in lente], "suelos": [[round(v, 3) for v in p] for p in suelos]})


def escaleras(o):
    """Del vestíbulo a la galería, pegada a la pared, y de la galería a la pista."""
    for x in range(-76, -85, -1):
        y = 74 + (x + 76)
        for z in (Z0, Z0 + 1):
            o.pon(x, y, z, "dark_oak_stairs[facing=east,half=bottom,shape=straight]")
            o.pon(x, y - 1, z, "dark_oak_planks" if y - 1 > S else "dark_oak_planks")
            for h in range(1, 5):
                if y + h < 74 or (y + h == 74 and x >= -80):
                    o.pon(x, y + h, z, "air")
        if y <= TECHO:  # la zanca, por el lado de la pista
            o.pon(x, y, Z0 + 2, COBRE)
            o.pon(x, y - 1, Z0 + 2, "dark_oak_planks")
            for h in (1,):
                if y + h < TECHO:
                    o.pon(x, y + h, Z0 + 2, BARRA_COBRE)
        for z in (Z0 - 1, Z0 + 2):  # las paredes del hueco, entre el techo de la pista y el vestíbulo
            for q in (TECHO, 72, 73):
                if q > y + (1 if z == Z0 + 2 else -9):
                    o.pon(x, q, z, OSCURO)
    for z in (Z0, Z0 + 1):
        for q in (TECHO, 72, 73):
            o.pon(-75, q, z, OSCURO)
        for x in (-83, -84):
            o.pon(x, TECHO, z, OSCURO)
    for x in range(-84, -79):
        y = G - 1 + (-84 - x)
        for z in (Z1 - 1, Z1):
            o.pon(x, y, z, "dark_oak_stairs[facing=west,half=bottom,shape=straight]")
            o.caja(x, x, S, y - 1, z, z, "dark_oak_planks") if y > S else None
        o.caja(x, x, S, y, Z1 - 2, Z1 - 2, lambda a, b, c: COBRE if b == y else "dark_oak_planks")
        o.pon(x, y + 1, Z1 - 2, BARRA_COBRE)


def bajada(o):
    """El hueco de la escalera que baja, forrado de nogal, y un arco de luz como las franjas de la entrada."""
    o.caja(-84, -76, TECHO, 74, Z0 - 1, Z0 - 1, LISTON)
    o.caja(-85, -75, TECHO, 73, Z0 + 2, Z0 + 2, LISTON)
    o.caja(-81, -76, 74, 74, Z0 + 2, Z0 + 2, "stripped_dark_oak_wood[axis=x]")
    for x, y0, y1 in ((-75, TECHO, 73), (-82, 73, 73), (-83, 72, 72), (-84, TECHO, TECHO)):
        o.caja(x, x, y0, y1, Z0, Z0 + 1, LISTON)
    o.caja(-81, -81, 74, 74, Z0, Z0 + 1, "pearlescent_froglight[axis=z]")
    for z in (Z0 - 1, Z0 + 2):
        o.caja(-81, -81, TECHO, 74, z, z, sahur.LINEA)


# --- De la planta baja a la terraza ---------------------------------------------------------------------------------
def suelo_de(p):
    return sahur.SUELOS[p]


def planta(o, p, suelo):
    """El suelo de una planta. Las paredes, los forjados y la escalera son de sahur.py."""
    y = suelo_de(p)
    for x, z in sahur.celdas(p):
        o.pon(x, y, z, suelo(x, y, z) if callable(suelo) else suelo)


def luces(o, y, *sitios, b="lantern[hanging=true,waterlogged=false]"):
    for x, z in sitios:
        o.pon(x, y, z, b)


def vestibulo(o):
    planta(o, 0, lambda x, y, z: "polished_blackstone" if (x + z) % 2 else "polished_deepslate")
    y = 75
    o.caja(-80, -73, y, y + 3, -23, -23, LISTON)
    for z in (-19, -18):
        o.caja(-81, -73, y, y, z, z, "black_carpet")
    # Hueco de la escalera que baja, con barandilla.
    for x in range(-80, -76):
        for z in (Z0, Z0 + 1):
            o.pon(x, 74, z, "air")
        o.pon(x, y, Z0 + 2, BARRA_COBRE)
    # Guardarropa.
    for x in range(-79, -75):
        o.pon(x, y, -17, "stripped_dark_oak_wood[axis=x]")
    o.pon(-79, y + 1, -17, "candle[candles=3,lit=true,waterlogged=false]")
    o.pieza("perchero", -77.9, y, -14.45, "norte")
    o.persona("efe", -77.0, y, -15.6, "norte")
    o.tocar("taquilla", -79, -76, y, y + 1, -17, -17)
    luces(o, y + 3, (-78, -20), (-74, -20), (-78, -16), (-74, -16))
    o.pieza("cartel_bola", -72.03, y + 1.0, -15.5, "oeste")


def cocteleria(o):
    planta(o, 1, "dark_oak_planks")
    y = 80
    # La barra, al norte; el acuario, en la pared sin ventanas; los sofás, junto al cristal.
    for x in range(-79, -74):
        o.pon(x, y, -21, "stripped_dark_oak_wood[axis=x]")
    o.pieza("botellero", -77.0, y + 0.3, -22.97, "sur")
    o.persona("zuri", -76.6, y, -21.7, "sur")
    o.tocar("barra", -79, -75, y, y, -21, -21)
    for k in range(3):
        o.mueble("taburete", -78.5 + 1.0 * k, y, -19.5, "norte")
    for z in (-21, -15):
        o.caja(-73, -73, y, y + 3, z, z, LISTON)
    for z in range(-20, -15):
        o.pon(-74, y, z, "stripped_dark_oak_wood[axis=z]")
        o.pon(-74, y + 3, z, COBRE)
        o.pon(-73, y, z, "sand")
        o.pon(-73, y + 3, z, "stripped_dark_oak_wood[axis=z]")
        for h in (1, 2):
            o.pon(-74, y + h, z, "glass")
            o.pon(-73, y + h, z, "water")
    for z, b in ((-20, "tube_coral_fan[waterlogged=true]"), (-19, "sea_pickle[pickles=4,waterlogged=true]"), (-18, "fire_coral[waterlogged=true]"), (-17, "seagrass"), (-16, "horn_coral[waterlogged=true]")):
        o.pon(-73, y + 1, z, b)
        o.pon(-73, y + 2, z, "light[level=15,waterlogged=true]")
    o.mueble("sofa_verde", -76.0, y, -17.9, "este")
    o.mueble("sofa_granate", -78.3, y, -14.6, "norte")
    o.mueble("mesita", -78.3, y, -15.9, "norte")
    o.suelta("rotulo/jukebox", -83.4, y + 1.12, -15.5, "este", 0.75)
    luces(o, y + 3, (-79, -20), (-75, -20), (-80, -16), (-75, -15), (-83, -16))


def paredes(ver, p):
    """Las caras macizas de una planta, vistas desde dentro: por delante va el papel pintado, y la fachada no cambia."""
    y, d, caras = suelo_de(p), sahur.celdas(p), []
    for x, z in sorted(d):
        if ver(x, y + 1, z) in ("sand", LISTON):  # detrás del acuario no se ve
            continue
        for dx, dz, lado in ((1, 0, "izq"), (-1, 0, "der"), (0, 1, "dorso"), (0, -1, "frente")):
            c = (x + dx, z + dz)
            if c in d or c in sahur.HUECO:
                continue
            b = [ver(c[0], y + h, c[1]) for h in (1, 2, 3, 4)]
            if all(q != "air" and "glass" not in q and "light" not in q and "water" not in q and "sand" != q for q in b):
                caras.append([x + (0.97 if dx > 0 else 0.03 if dx < 0 else 0), z + (0.97 if dz > 0 else 0.03 if dz < 0 else 0), lado])
    return caras


#: Las máquinas de baile: el centro de cada una, a lo largo de la pared del este, y hacia dónde mira.
MAQUINAS = (-20.5, -17.5)


def maquinas(o):
    planta(o, 2, "polished_deepslate")
    y = 85
    # El centro de cada tarima es el de un bloque: ahí se queda quien juega (Baile.java).
    for k, z in enumerate(MAQUINAS):
        o.mueble("maquina", -73.15, y, z, "oeste", f"maquina{k}", fondo=(-1.12, -0.5), alto=3)
        for x in (-74, -75):
            for v in (-0.5, 0.5):
                o.pon(x, y, math.floor(z + v), "black_carpet")
    o.mueble("fotomaton", -77.5, y, -22.3, "sur", "fotomaton", alto=3)
    o.mueble("sofa_azul", -77.0, y, -14.6, "norte")
    o.pieza("cartel_vinilo", -83.97, y + 0.7, -15.5, "este")
    luces(o, y + 3, (-80, -21), (-76, -19), (-79, -16), (-74, -15), (-83, -16))
    # El portero de la sala VIP, al pie del último tramo de escalera.
    o.persona("portero", -79.5, y, -18.5, "este")
    for h in (0, 1):
        o.pon(-80, y + h, -19, "calvoscraft:obra[material=hierro]")
    o.tocar("portero", -80, -80, y, y + 1, -19, -19)
    o.pieza("cartel_vip", -79.98, y + 0.75, -20.9, "este")


def vip(o):
    """Mármol blanco y verde, esmeralda y dorado. Encima de la barra, el fondo de la piscina."""
    planta(o, 3, lambda x, y, z: "smooth_quartz" if (x + z) % 2 else "dark_prismarine")
    y = 90
    o.mueble("barra_vip", -76.5, y, -20.55, "sur", "barra_vip")
    o.pieza("botellero_vip", -76.5, y + 0.3, -22.97, "sur")
    o.persona("ari", -76.5, y, -21.6, "sur")
    # Dos reservados junto al cristal, con la ría delante.
    for x in (-82.2, -76.6):
        o.mueble("sofa_vip", x, y, -14.6, "norte")
        o.reservado(x, y, -15.95)
    for x in (-79.5,):
        o.pieza("cordon_vip", x, y, -15.2, "este")
    o.suelta("rotulo/jukebox", -79.25, y + 1.12, -20.6, "este", 0.75)
    for x, z in ((-78.5, -17.5), (-75.5, -17.5), (-82.5, -16.5)):
        o.pieza("arana", x, y + 4, z, "sur")
    luces(o, y + 3, (-80, -17), (-76, -17), (-76, -22), (-83, -16), b="light[level=14,waterlogged=false]")


def azotea(o):
    """La terraza de la sala VIP: sofás bajo la pérgola y junto a la piscina."""
    y = 95
    o.mueble("sofa_vip", -82.0, y, -14.75, "norte")
    o.reservado(-82.0, y, -16.0)
    o.mueble("sofa_vip", -76.4, y, -14.6, "norte")
    o.reservado(-74.4, y, -14.9)
    luces(o, y + 2, (-78, -16), (-74, -17), b="light[level=12,waterlogged=false]")


#: Los nombres de los temas que se votan en la cabina.
TEMAS = {"tema_0": "Medianoche", "tema_1": "Bola de espejos", "tema_2": "Cortocircuito", "tema_3": "Plataformas"}


def zonas():
    """Qué suena en cada sitio: la lista de temas, la caja (hasta x1, y1 y z1 sin incluirlos), de dónde sale el sonido en Bedrock y a qué volumen.

    `abre`: apagada en la puerta y entera en la pista (MusicaFiesta.java). Las tres cajas que la llevan son el mismo sitio: la pista, el vestíbulo y los pasos de la calle hasta la puerta.
    En Bedrock lo hace la distancia al foco, que por eso está debajo de la pista: ver `servidor/bedrock/sounds/sound_definitions.json`.
    """
    q = lambda lista, x0, x1, y0, y1, z0, z1, fuente, volumen, **mas: {"lista": lista, "caja": [x0, y0, z0, x1, y1, z1], "fuente": fuente, "volumen": volumen, **mas}
    foco = [-79, S - 9, -15]
    x0, x1, z0, z1 = sahur.U0, sahur.U1 + 1, sahur.V0, sahur.V1 + 1
    return [
        q("pista", X0, X1 + 1, S - 1, 73, Z0, Z1 + 1, foco, 1, abre=True),
        q("pista", x0, x1, 73, 79, z0, z1, foco, 1, abre=True),
        q("pista", x1, -66, 73, 79, z0, z1, foco, 1, abre=True),
        q("copas", x0, x1, 79, 84, z0, z1, [-78, 83, -19], 0.45),
        q("pista", x0, x1, 84, 89, z0, z1, [-78, 88, -19], 0.4),
        q("vip", sahur.X0, x1 + 2, 89, 94, z0 - 1, z1 + 2, [-78, 93, -18], 0.5),
        q("calma", sahur.X0, x1 + 2, 94, 112, z0 - 1, z1 + 2, [-79, 97, -17], 0.5),
    ]


def datos(o):
    return {
        "toca": o.toca, "asientos": o.asientos, "gente": o.gente,
        "dj": o.dj, "reservados": o.reservados,
        "listas": {"pista": list(TEMAS), "copas": ["copas"], "calma": ["calma"], "vip": ["vip_0", "vip_1"]}, "temas": TEMAS, "zonas": zonas(),
        "maquinas": [{"x": -73.5, "y": 85, "z": z, "giro": -90, "pantalla": [-72.61, 85, z, 90]} for z in MAQUINAS],
        "fotomaton": {"x": -77.5, "y": 85, "z": -20.6}, "taquilla": {"x": -77.5, "y": 75, "z": -18.5}, "vip": {"caja": [-86, 89, -25, -70, 112, -12], "fuera": [-78.5, 85, -17.5, 90]},
    }


def obra(L):
    o = Obra(L)
    sahur.edificio(o)
    for p in range(4):
        o.pieza(f"papel_{p}", 0, suelo_de(p) + 1, 0, "sur", vista=0.3)
    pista(o)
    vestibulo(o)
    cocteleria(o)
    maquinas(o)
    vip(o)
    azotea(o)
    escaleras(o)
    bajada(o)
    o.letras = sahur.rotulos(o)
    return o
