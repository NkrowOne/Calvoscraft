"""El edificio del Party Club Sahur: lo que se ve desde fuera y la escalera. Lo de dentro, planta a planta, está en fiesta.py.

A la calle, un marco blanco del mismo canto que las terrazas y, dentro, una pared de lamas de nogal con la puerta y las letras; en las demás caras, las terrazas blancas con plantas del resto del centro; encima, la sala VIP, acristalada, y la terraza con la piscina.
La escalera va pegada a la pared del fondo, de la calle a la terraza, y deja libre el resto de cada planta.

Ocupa el solar de siempre (X0 a X1, Z0 a Z1) y un bloque más de acera por delante. Se levanta al final de ciudad.py y con su propio azar, así que no cambia nada de lo demás.
"""
import random

X0, X1, Z0, Z1 = -85, -72, -24, -13
FRENTE = X1 + 1  # el plano de las letras
NOGAL, BLANCO, LAMAS, CRISTAL = "stripped_dark_oak_wood[axis=y]", "white_concrete", "stripped_oak_wood[axis=y]", "light_blue_stained_glass"
LINEA = "pearlescent_froglight[axis=y]"  # la línea de luz de la torre, que también alumbra la escalera
PASO = "smooth_quartz"  # la escalera, clara sobre el nogal
SUELOS = (74, 79, 84, 89, 94)  # vestíbulo, coctelería, juegos, sala VIP y terraza
ALTO = 4  # lo que queda libre en cada planta
# Por dentro: de U0 a U1 y de V0 a V1. El hueco de la escalera, al fondo.
U0, U1, V0, V1 = -84, -73, -23, -15
HUECO = {(x, z) for x in range(-84, -80) for z in range(-23, -18)}
MATAS = ["azalea_leaves[persistent=true]"] * 4 + ["flowering_azalea_leaves[persistent=true]", "oak_leaves[persistent=true]"] * 2 + ["cherry_leaves[persistent=true]"]
FLORES = ["fern", "azalea", "flowering_azalea", "pink_tulip", "fern", "azalea"]


def celdas(p):
    """Lo que se pisa en cada planta, sin el hueco de la escalera. En el vestíbulo, la pared del norte es más gruesa; en la sala VIP, el cristal deja sitio al balcón."""
    return {(x, z) for x in range(U0, U1 + (p != 3)) for z in range(V0, V1 + 1)} - HUECO - ({(x, V0) for x in range(U0, U1 + 1)} if p == 0 else set())


def edificio(o):
    """Derriba lo de antes y levanta las paredes, los forjados, la escalera y la terraza."""
    rng = random.Random(1236)
    o.caja(X0 - 3, FRENTE + 1, 75, 114, Z0, Z1, "air")
    o.caja(X0, X1, 79, 114, Z0 - 1, Z1 + 1, lambda x, y, z: "air" if "leaves" in o.L.ver(x, y, z) or "vines" in o.L.ver(x, y, z) else o.L.ver(x, y, z))
    _terrazas(o, rng)
    _portico(o, rng)
    _puerta(o)
    _fondo(o)
    for p in range(4):
        _tramo(o, p)
    _azotea(o, rng)


def _terrazas(o, rng):
    """Las tres caras que no dan a la puerta: forjados blancos, cristal, lamas y plantas."""
    for p, y in enumerate(SUELOS):
        o.caja(X0, X1, y, y, Z0, Z1, "smooth_stone" if p == 0 else BLANCO)
    for p, y in enumerate(SUELOS[:4]):
        vip = p == 3
        for x in range(X0, X1 + 1):
            paso = (x - X0) % 4
            for h in range(1, ALTO + 1):
                pilar = paso == 0
                # Sur, a la ría: el cristal, un bloque hacia dentro, y delante el balcón.
                b = BLANCO if pilar else CRISTAL
                if not vip and not pilar and (x - X0) // 4 == p % 2:
                    b = LAMAS
                o.pon(x, y + h, Z1 - 1, "smooth_quartz" if p == 0 and h == ALTO else b)
                # Norte, a la calle estrecha: a ras.
                o.pon(x, y + h, Z0, BLANCO if pilar or h == ALTO and not vip else LAMAS if (x - X0) // 4 == (p + 1) % 2 and not vip else CRISTAL)
            if p:
                _jardinera(o, rng, x, y, Z1, 0.62 if not vip else 0.75)
        if p == 0:  # soportal: pilares que sujetan el primer balcón
            for x in range(X0, X1 - 4, 4):
                o.caja(x, x, y + 1, y + ALTO, Z1, Z1, BLANCO)
        if vip:  # la calle, desde la sala VIP: cristal de lado a lado y un balcón corrido
            o.caja(X1, FRENTE, y, y, Z0, Z1, BLANCO)
            for h in range(1, ALTO + 1):
                for z in range(Z0, Z1 + 1):
                    o.pon(X1, y + h, z, "air")
                    o.pon(U1, y + h, z, BLANCO if z in (Z0, Z1 - 1) else "air" if z == Z1 or z in (-19, -18) and h < 4 else CRISTAL)
            for x in (U1, X1):
                for z in (Z0, Z1):
                    _jardinera(o, rng, x, y, z, 0.8) if x == X1 or z == Z1 else None
            for z in range(Z0, Z1 + 1):
                _jardinera(o, rng, FRENTE, y, z, 0.8)


def _jardinera(o, rng, x, y, z, verde):
    """Barandilla de un balcón: plantas, que a veces cuelgan por delante, o cristal."""
    if random.Random(f"{y},{x // 3},{z // 3}").random() < verde:
        o.pon(x, y + 1, z, rng.choice(MATAS))
        if rng.random() < 0.2:
            o.pon(x, y + 2, z, rng.choice(MATAS))
    else:
        o.pon(x, y + 1, z, "light_gray_stained_glass_pane")


def _portico(o, rng):
    """Un marco blanco, del mismo canto que las terrazas, y dentro, un bloque más atrás, una pared de lamas de nogal con las letras. Entre la puerta y las letras, una marquesina fina con plantas."""
    alto = SUELOS[3] - 1
    o.caja(FRENTE, FRENTE, 75, alto, Z0, Z1, "air")
    o.caja(X1, X1, 75, alto, Z0, Z1, NOGAL)
    for z in (Z0, Z1):
        o.caja(X1, FRENTE, 75, alto, z, z, BLANCO)
    for z in range(Z0 + 1, Z1):
        o.caja(FRENTE, FRENTE, 75, alto, z, z, "spruce_trapdoor[facing=south,half=bottom,open=true,powered=false,waterlogged=false]")
    z0, z1 = -22, -15
    o.caja(FRENTE + 1, FRENTE + 1, 79, 79, z0, z1, "smooth_quartz_slab[type=top,waterlogged=false]")
    o.caja(FRENTE, FRENTE, 79, 79, z0, z1, "smooth_quartz")
    for z in range(z0, z1 + 1):
        o.pon(FRENTE, 80, z, rng.choice(MATAS))
    for z in range(z0 + 1, z1, 2):
        o.pon(FRENTE + 1, 80, z, "light[level=11,waterlogged=false]")


def _puerta(o):
    """Un hueco magenta detrás del marco de luz, y la alfombra hasta la calle."""
    M = "magenta_concrete"
    o.caja(FRENTE, FRENTE, 75, 78, -21, -16, "air")
    o.caja(X1, X1, 75, 78, -21, -16, NOGAL)
    o.caja(X1, X1, 75, 78, -20, -17, M)
    o.caja(X1, X1, 75, 77, -19, -18, "air")
    for z in (-19, -18):
        o.pon(X1, 77, z, "light[level=15,waterlogged=false]")
    o.caja(FRENTE, FRENTE + 6, 74, 74, -21, -16, "polished_blackstone")
    o.caja(X1, FRENTE + 6, 75, 75, -19, -18, "black_carpet")
    for y in (75, 77):
        for z in (-21, -16):
            o.pon(FRENTE, y, z, "light[level=12,waterlogged=false]")
    for y in (83, 86):
        for z in (-22, -18, -15):
            o.pon(FRENTE + 1, y, z, "light[level=11,waterlogged=false]")
    # Luz escondida que baña el marco blanco y las esquinas.
    for y in (77, 82, 87):
        for z in (Z0, Z1):
            o.pon(FRENTE + 1, y, z, "light[level=12,waterlogged=false]")


def _fondo(o):
    """La espalda, al paseo: la torre de la escalera, de nogal entre dos pilares blancos y con una línea de luz, y las terrazas a su lado."""
    alto = SUELOS[4] + ALTO
    o.caja(X0, X0, 75, alto, Z0 + 1, -20, NOGAL)
    for z in (Z0, -19):
        o.caja(X0, X0, 75, alto, z, z, BLANCO)
    o.caja(U0, U0 + 3, 75, alto, Z0, Z0, NOGAL)
    for y in range(77, 88):
        o.pon(X0, y, -22, LINEA)
    for p, y in enumerate(SUELOS[:4]):
        for z in range(-18, Z1):
            for h in range(1, ALTO + 1):
                o.pon(X0, y + h, z, BLANCO if z in (-18, Z1 - 1) else LAMAS if p == 1 else CRISTAL)


def rotulos(o):
    """Las letras de la fachada, con su luz por detrás, y las de la espalda. Los dibujos, en generar_rotulos.py (`sahur`)."""
    medio, plano = (Z0 + Z1 + 1) / 2, FRENTE + 1
    for n, x, y, z, ancho in (("sahur_halo", 0.03, 85.6, medio, 13.9), ("sahur_club", 0.1, 82.95, medio, 8), ("sahur_marco", -0.98, 77, medio, 6)):
        o.suelta(f"rotulo/{n}", plano + x, y, z, "este", round(ancho / 3, 4), vista=1.1, plena=True)
    for x in (-69.0, -67.2):
        for z in (-20.35, -15.65):
            o.pieza("cordon", x, 75, z, "este")
    # El texto sencillo lo ve quien juega sin los gráficos del servidor.
    return [{"t": "PARTY CLUB SAHUR", "x": x, "y": y, "z": z, "giro": giro, "e": e, "m": {"n": f"rotulo/{n}", "x": x, "y": y + 1, "z": z, "ancho": ancho, "plena": 1}}
            for n, x, y, z, giro, e, ancho in (("sahur", plano + 0.28, 84.6, medio, -90, 2.5, 9.6), ("sahur_torre", X0 - 0.12, 91.6, -21.0, 90, 1.5, 5))]


def _tramo(o, p):
    """De la planta p a la siguiente: sube hacia el norte junto a la sala, gira en el descansillo y vuelve junto a la pared."""
    y = SUELOS[p]
    sube = lambda cara: f"smooth_quartz_stairs[facing={cara},half=bottom,shape=straight]"
    o.caja(U0, U0 + 3, y + 1, y + 5, V0, -19, "air")
    for x in (-82, -81):
        for k, z in enumerate((-19, -20, -21), 1):
            o.pon(x, y + k, z, sube("north"))
            o.caja(x, x, y + (1 if p == 0 or x == -81 else max(1, k - 1)), y + k - 1, z, z, PASO) if k > 1 else None
    o.caja(U0, U0 + 3, y + 3, y + 3, V0, -22, PASO)
    for x in (-84, -83):
        o.pon(x, y + 4, -21, sube("south"))
        o.pon(x, y + 5, -20, sube("south"))
        o.pon(x, y + 3, -21, PASO)
        o.pon(x, y + 4, -20, PASO)
    if p == 0:
        o.caja(-84, -83, y + 1, y + 4, -20, -19, NOGAL)
        o.caja(U0, U0 + 3, y + 1, y + 2, V0, -21, NOGAL)
    # Hacia la sala, un panel de nogal con pasamanos.
    o.caja(-81, -81, y + 1, y + 2, V0, -22, NOGAL)
    o.pon(-81, y + 4, -22, "iron_bars")
    o.pon(-81, y + 4, V0, "iron_bars")
    o.caja(U0, U0 + 3, y + 5, y + 5, -19, -19, PASO)  # el rellano de la planta siguiente
    for z in (V0, -22):
        o.pon(-83, y + 7, z, "light[level=13,waterlogged=false]")
    o.pon(-82, y + 4, -19, "light[level=12,waterlogged=false]")


def _azotea(o, rng):
    """La terraza de la sala VIP: piscina con el fondo de cristal, pérgola, sofás y plantas, con la calle a un lado y la ría al otro."""
    y = SUELOS[4]
    o.caja(X0, FRENTE, y, y, Z0, Z1, BLANCO)
    o.caja(X0 + 1, X1 - 1, y, y, Z0 + 1, Z1 - 1, "spruce_planks")
    borde = [(x, z) for x in range(X0, FRENTE + 1) for z in (Z0, Z1)] + [(FRENTE, z) for z in range(Z0 + 1, Z1)] + [(X0, z) for z in range(-18, Z1)]
    for x, z in borde:
        o.pon(x, y + 1, z, rng.choice(MATAS))
        if rng.random() < 0.28:
            o.pon(x, y + 2, z, rng.choice(MATAS))
    for x, z in borde:  # lo que cuelga por delante
        if z == Z1 and rng.random() < 0.3 and x < FRENTE:
            o.pon(x, y - 1, z, rng.choice(MATAS))
    # La caseta de la escalera: la torre, que asoma.
    o.caja(X0, -80, y + 1, y + ALTO, Z0, -19, lambda x, y, z: BLANCO if (x in (X0, -80)) and z in (Z0, -19) or y == SUELOS[4] + ALTO else NOGAL)
    o.caja(U0, -81, y, y + ALTO - 1, V0, -20, "air")
    o.caja(-84, -83, y + 1, y + 3, -19, -19, "air")
    o.caja(-82, -82, y + 1, y + 1, -21, -20, "iron_bars")
    for x in (-84, -83):
        o.pon(x, y, -20, "smooth_quartz_stairs[facing=south,half=bottom,shape=straight]")
    o.pon(-83, y + 3, -22, "light[level=14,waterlogged=false]")
    # La piscina: el fondo es de cristal y se ve desde la sala.
    o.caja(-79, -73, y + 1, y + 1, V0, -19, "smooth_quartz")
    o.caja(-78, -74, y + 1, y + 1, -22, -20, "water")
    o.caja(-78, -74, y, y, -22, -20, "glass")
    for x, z in ((-78, -22), (-74, -22), (-78, -20), (-74, -20)):
        o.pon(x, y, z, "sea_lantern")
    o.caja(-77, -75, y + 1, y + 1, -18, -18, "smooth_quartz_stairs[facing=north,half=bottom,shape=straight]")
    # La pérgola, sobre los sofás.
    for x in (U0, -80):
        for z in (-17, Z1 - 1):
            o.caja(x, x, y + 1, y + 3, z, z, "stripped_dark_oak_wood[axis=y]")
    o.caja(U0, -80, y + 4, y + 4, -17, -17, "stripped_dark_oak_wood[axis=x]")
    o.caja(U0, -80, y + 4, y + 4, Z1 - 1, Z1 - 1, "stripped_dark_oak_wood[axis=x]")
    for x in range(U0, -79, 2):
        o.caja(x, x, y + 4, y + 4, -16, Z1 - 2, "stripped_dark_oak_wood[axis=z]")
    for x in (-83, -81):
        o.pon(x, y + 4, -15, "dark_oak_slab[type=top,waterlogged=false]")
        o.pon(x, y + 3, -15, "lantern[hanging=true,waterlogged=false]")
