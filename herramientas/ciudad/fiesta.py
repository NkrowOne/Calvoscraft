"""La Sala de Fiestas por dentro, planta a planta. Fragmento de ciudad.py: no toca la fachada, las puertas ni la calle.

  sótano       La Pista: escenario, suelo que se enciende, barra y galería
  planta baja  vestíbulo, con guardarropa y la escalera que baja
  1.ª          coctelería
  2.ª          máquinas de baile y fotomatón
  3.ª          sala tranquila, con acuario
  4.ª          sala VIP
  5.ª y 6.ª    jardín de la sala VIP
  azotea       terraza de la sala VIP, con farolillos

`obra(L)` pone los bloques con L.pon(x, y, z, bloque), en coordenadas del mundo. `datos(o)` es lo que va a ciudad.json, en «fiesta»:
las piezas (modelos de generar_fiesta.py), la gente, lo que se toca, los asientos y qué música suena en cada sitio (Comercios, SalaFiestas y MusicaFiesta.java, y juego/Fiesta.java).
"""
import json
import math
import random
from pathlib import Path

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

    def persona(self, quien, x, y, z, mira, baila=False):
        self.gente.append({"quien": quien, "bedrock": DOBLES[quien], "x": x, "y": y, "z": z, "giro": GIROS.get(mira, mira), "baila": baila})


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
    o.persona("sunny", e + 3.0, S + 1, -15.0, "oeste")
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


# --- Planta baja: vestíbulo ----------------------------------------------------------------------------------------
def dentro(p):
    """Celdas libres de cada planta, de la fachada hacia dentro (ver moderno.diseno, «escalones»)."""
    ancho = {0: (-83, -74), 1: (-83, -74), 2: (-83, -76), 3: (-83, -77), 4: (-83, -78), 5: (-83, -80), 6: (-83, -80)}[p]
    a, b = ancho
    c = {(x, z) for x in range(a, b + 1) for z in range(-21, -15)} | {(x, z) for x in range(a + 1, b) for z in (-22, -15)}
    return {q for q in c if q not in ((-81, -19), (-81, -18), (-80, -19), (-80, -18))}


def suelo_de(p):
    return 74 if p == 0 else 79 + 4 * (p - 1)


def planta(o, p, suelo, techo=None, alto=None):
    """Vacía la planta y le pone suelo y techo."""
    y, alto = suelo_de(p), alto or (4 if p == 0 else 3)
    for x, z in dentro(p):
        o.pon(x, y, z, suelo(x, y, z) if callable(suelo) else suelo)
        for h in range(1, alto + 1):
            o.pon(x, y + h, z, "air")
        if techo:
            o.pon(x, y + alto + 1, z, techo)
    for z in (-19, -18):
        o.pon(-80, y, z, "ladder[facing=east,waterlogged=false]") if p else o.pon(-80, y, z, COBRE)


def nucleo(o, p, b):
    for z in (-19, -18):
        o.caja(-81, -81, suelo_de(p) + 1, suelo_de(p) + (4 if p == 0 else 3), z, z, b)


def vestibulo(o):
    planta(o, 0, lambda x, y, z: "polished_diorite" if (x + z) % 2 else "polished_deepslate")
    nucleo(o, 0, LISTON)
    y = 75
    for x in range(-79, -73):
        for z in (-19, -18):
            o.pon(x, y, z, "red_carpet")
    # Hueco de la escalera, con barandilla.
    for x in range(-80, -76):
        for z in (Z0, Z0 + 1):
            if x < -76:
                o.pon(x, 74, z, "air")
        o.pon(x, y, Z0 + 2, BARRA_COBRE)
    o.pon(-81, y, -21, BARRA_COBRE)
    o.pon(-81, y, -22, BARRA_COBRE)
    o.pon(-81, y, -20, BARRA_COBRE)
    # Guardarropa.
    for x in range(-79, -75):
        o.pon(x, y, -17, "stripped_dark_oak_wood[axis=x]")
    o.pon(-79, y + 1, -17, "candle[candles=3,lit=true,waterlogged=false]")
    o.pieza("perchero", -77.9, y, -14.45, "norte")
    o.persona("efe", -77.0, y, -15.6, "norte")
    o.tocar("taquilla", -79, -76, y, y + 1, -17, -17)
    for x in (-82, -76):
        o.pon(x, y + 3, -20, FAROL)
        o.pon(x, y + 3, -17, FAROL)
    o.pieza("cordon", -74.7, y, -20.0, "este")
    o.pieza("cartel_bola", -74.03, y + 1.0, -20.4, "oeste")


def cocteleria(o):
    planta(o, 1, "dark_oak_planks")
    nucleo(o, 1, LISTON)
    y = 80
    # La barra, en la pared del fondo de quien sube; los sofás, enfrente.
    for x in range(-81, -76):
        o.pon(x, y, -20, "stripped_dark_oak_wood[axis=x]")
    o.pieza("botellero", -79.6, y + 0.3, -21.97, "sur")
    o.persona("zuri", -79.2, y, -20.7, "sur")
    o.tocar("barra", -81, -77, y, y, -20, -20)
    for k in range(2):
        o.mueble("taburete", -78.5 + 1.0 * k, y, -18.5, "norte")
    o.mueble("sofa_granate", -77.6, y, -14.6, "norte")
    o.mueble("mesita", -77.6, y, -15.9, "norte")
    o.suelta("rotulo/jukebox", -74.75, y + 1.12, -20.4, "oeste", 0.75)
    for z in range(-18, -15):
        o.pon(-83, y, z, "red_carpet")
        o.pon(-82, y, z, "red_carpet")
    o.pieza("cartel_vinilo", -81.0, y + 0.7, -18.0, "oeste")
    for x, z in ((-76, -21), (-79, -16), (-75, -17), (-82, -21), (-82, -15)):
        o.pon(x, y + 2, z, FAROL)


def paredes(ver, p):
    """Las caras macizas de una planta, vistas desde dentro: por delante va el papel pintado, y la fachada no cambia."""
    y, d, hueco, caras = suelo_de(p), dentro(p), {(-81, -19), (-81, -18), (-80, -19), (-80, -18)}, []
    for x, z in sorted(d):
        for dx, dz, lado in ((1, 0, "izq"), (-1, 0, "der"), (0, 1, "dorso"), (0, -1, "frente")):
            c = (x + dx, z + dz)
            if c in d or c in hueco:
                continue
            b = [ver(c[0], y + h, c[1]) for h in (1, 2, 3)]
            if all(q != "air" and "glass" not in q and "light" not in q for q in b):
                caras.append([x + (0.97 if dx > 0 else 0.03 if dx < 0 else 0), z + (0.97 if dz > 0 else 0.03 if dz < 0 else 0), lado])
    return caras


def maquinas(o):
    planta(o, 2, "polished_deepslate")
    nucleo(o, 2, "polished_deepslate")
    y = 84
    # El centro de cada tarima es el de un bloque: ahí se queda quien juega (Baile.java).
    for k, (z, mira) in enumerate(((-20.85, "sur"), (-16.15, "norte"))):
        o.mueble("maquina", -77.5, y, z, mira, f"maquina{k}", fondo=(-1.12, -0.5), alto=3)
        for i in range(-1, 1):
            for v in (-0.2, 0.8):
                o.pon(math.floor(-77.5 + i + 0.5), y, math.floor(z + (v if k == 0 else -v)), "black_carpet")
    o.mueble("fotomaton", -81.6, y, -21.3, "sur", "fotomaton", alto=3)
    o.mueble("sofa_azul", -82.4, y, -16.6, "este")
    for x, z in ((-79, -22), (-79, -15), (-82, -19), (-82, -16)):
        o.pon(x, y + 2, z, FAROL)


def tranquila(o):
    planta(o, 3, "spruce_planks")
    nucleo(o, 3, "bookshelf")
    y = 88
    for x in range(-82, -77):  # acuario
        o.pon(x, y, -22, "sand")
        o.pon(x, y + 1, -22, "water")
        o.pon(x, y + 2, -22, "spruce_planks")
        o.pon(x, y, -21, "stripped_dark_oak_wood[axis=x]")
        o.pon(x, y + 1, -21, "glass")
        o.pon(x, y + 2, -21, COBRE)
    for x, b in ((-82, "tube_coral_fan[waterlogged=true]"), (-81, "sea_pickle[pickles=4,waterlogged=true]"), (-80, "fire_coral[waterlogged=true]"), (-79, "seagrass"), (-78, "horn_coral[waterlogged=true]")):
        o.pon(x, y + 1, -22, b)
    o.mueble("sofa_verde", -78.3, y, -16.1, "norte")
    o.mueble("mesita", -78.4, y, -18.0, "norte")
    for x in range(-82, -77):
        o.pon(x, y, -15, "bookshelf")
    for x in (-82, -79, -77):
        o.pon(x, y + 1, -15, "candle[candles=3,lit=true,waterlogged=false]") if x != -77 else None
    for x in range(-79, -77):
        for z in range(-20, -18):
            o.pon(x, y, z, "white_carpet")
    for x, z in ((-78, -20), (-82, -17)):
        o.pon(x, y + 2, z, FAROL)
    # El portero de la sala VIP, junto a la escalera de mano por la que se sube.
    o.persona("steve", -79.5, y, -20.5, "sur")
    o.pon(-80, y, -20, "calvoscraft:obra[material=hierro]")
    o.tocar("portero", -80, -80, y, y + 1, -20, -20)
    o.pon(-80, y + 1, -20, "calvoscraft:obra[material=hierro]")
    o.pieza("cartel_vip", -80.98, y + 1.1, -18.0, "este")


def vip(o):
    """Mármol blanco y verde, esmeralda y dorado, con barra propia."""
    planta(o, 4, lambda x, y, z: "smooth_quartz" if (x + z) % 2 else "dark_prismarine")
    nucleo(o, 4, "quartz_pillar[axis=y]")
    y = 92
    # La barra, al sur; los sofás, al norte.
    o.mueble("barra_vip", -80.5, y, -15.55, "norte", "barra_vip")
    o.pieza("botellero_vip", -80.5, y + 0.3, -14.03, "norte")
    o.persona("ari", -80.5, y, -14.7, "norte")
    o.mueble("sofa_vip", -80.6, y, -21.4, "sur")
    o.mueble("mesita_vip", -78.5, y, -21.5, "sur")
    o.suelta("rotulo/jukebox", -82.75, y + 1.12, -18.5, "este", 0.75)
    for x, z in ((-79.0, -19.0), (-81.6, -20.4)):
        o.pieza("arana", x, y + 3, z, "sur")
    for x, z in ((-82, -20), (-78, -17), (-81, -15)):
        o.pon(x, y + 2, z, "light[level=15]")


def jardin(o):
    """Dos plantas en una, también de la sala VIP: jardineras, un sofá y farolillos a distintas alturas."""
    planta(o, 5, "spruce_planks")
    planta(o, 6, "spruce_planks")
    y = 96
    nucleo(o, 5, "stripped_spruce_wood[axis=y]")
    nucleo(o, 6, "stripped_spruce_wood[axis=y]")
    for x, z in dentro(6):  # sin forjado entre las dos: queda un hueco de siete bloques
        if x < -81 or z not in (-20, -17):
            o.pon(x, 99, z, "air")
    for x, z in sorted(dentro(5)):
        if z in (-22, -21, -15):
            o.pon(x, y, z, "moss_block")
            q = o.rng.choice(["azalea", "flowering_azalea", "fern", "large_fern", "pink_tulip", "lily_of_the_valley", "large_fern", "flowering_azalea"])
            if q == "large_fern":
                o.pon(x, y + 1, z, "large_fern[half=lower]")
                o.pon(x, y + 2, z, "large_fern[half=upper]")
            else:
                o.pon(x, y + 1, z, q)
    for x, z, n in ((-83, -21, 1), (-82, -16, 3), (-83, -16, 1), (-81, -21, 3), (-82, -19, 2)):
        for k in range(n):
            o.pon(x, 102 - k, z, "iron_chain[axis=y,waterlogged=false]")
        o.pon(x, 102 - n, z, FAROL)
    o.mueble("sofa_vip", -81.5, y, -15.62, "norte")


def azotea(o):
    """Terraza: sofás alrededor de una hoguera y farolillos colgados de lado a lado."""
    y = 104
    for z0, z1 in ((-23, -21), (-16, -14)):
        for x in range(-83, -79):
            for z in range(z0, z1 + 1):
                o.pon(x, y - 1, z, "spruce_planks")
                for h in range(4):
                    o.pon(x, y + h, z, "air")
    o.pon(-82, y, -22, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    o.mueble("sofa_vip", -82.0, y, -14.2, "norte")
    o.mueble("mesita_vip", -80.4, y, -15.6, "norte")
    for z in (-23, -14):
        for x in (-84, -79):
            for h in range(1, 4):
                o.pon(x, y + h, z, "spruce_fence")
        for x in range(-83, -79):
            o.pon(x, y + 3, z, "iron_chain[axis=x,waterlogged=false]")
        for x in (-82, -80):
            o.pon(x, y + 2, z, FAROL)


#: Los nombres de los temas que se votan en la cabina.
TEMAS = {"tema_0": "Medianoche", "tema_1": "Bola de espejos", "tema_2": "Cortocircuito", "tema_3": "Plataformas"}


def zonas():
    """Qué suena en cada sitio: la lista de temas, la caja (hasta x1, y1 y z1 sin incluirlos), de dónde sale el sonido y a qué volumen."""
    q = lambda lista, x0, x1, y0, y1, z0, z1, fuente, volumen: {"lista": lista, "caja": [x0, y0, z0, x1, y1, z1], "fuente": fuente, "volumen": volumen}
    baile = [-70, S + 3, -15]
    return [
        q("pista", X0, X1 + 1, S - 1, 73, Z0, Z1 + 1, baile, 0.6),
        q("pista", -83, -73, 73, 79, -22, -14, baile, 0.75),
        q("copas", -83, -73, 79, 83, -22, -14, [-79, 82, -20], 0.45),
        q("pista", -83, -75, 83, 87, -22, -14, [-79, 86, -18], 0.4),
        q("calma", -83, -76, 87, 91, -22, -14, [-79, 90, -18], 0.4),
        q("vip", -86, -77, 91, 112, -25, -12, [-80, 96, -18], 0.5),
    ]


def datos(o):
    return {
        "toca": o.toca, "asientos": o.asientos, "gente": o.gente,
        "listas": {"pista": list(TEMAS), "copas": ["copas"], "calma": ["calma"], "vip": ["vip_0", "vip_1"]}, "temas": TEMAS, "zonas": zonas(),
        "maquinas": [{"x": -77.5, "y": 84, "z": -20.5, "giro": 180, "pantalla": [-77.5, 84, -21.39, 0]}, {"x": -77.5, "y": 84, "z": -16.5, "giro": 0, "pantalla": [-77.5, 84, -15.61, 180]}],
        "fotomaton": {"x": -81.6, "y": 84, "z": -19.6}, "taquilla": {"x": -77.5, "y": 75, "z": -18.5}, "vip": {"caja": [-86, 91, -25, -77, 112, -12], "fuera": [-78.5, 88, -19.5]},
    }


def obra(L):
    o = Obra(L)
    for p in range(5):
        o.pieza(f"papel_{p}", 0, suelo_de(p) + 1, 0, "sur", vista=0.3)
    pista(o)
    vestibulo(o)
    cocteleria(o)
    maquinas(o)
    tranquila(o)
    vip(o)
    jardin(o)
    azotea(o)
    escaleras(o)
    return o
