"""Las plantas de los edificios del centro: jardineras de madera en las ventanas, hiedra en los muros, ramas que cuelgan y azoteas verdes.

Se ponen encima del edificio ya terminado (fachadas.py) y solo por fuera, así que no cambian ni su forma ni su interior.
Cada edificio tiene sus propias flores. Delante del rótulo no se pone nada y, a los lados, por debajo de la altura 4 solo hay hiedra plana, que no estorba al pasar.
"""
import math
import random

import moderno as md
from fachadas import HIEDRA, HUECOS, NERVIOS, PILARES, TIESTOS, hoja, losa
from piezas import mezcla

VERDE = [("fern", 3), ("azalea", 2), ("flowering_azalea", 2), ("short_grass", 2)]
ROJAS = [("poppy", 4), ("red_tulip", 5), ("white_tulip", 1), ("fern", 1)]
BLANCAS = [("oxeye_daisy", 5), ("white_tulip", 4), ("lily_of_the_valley", 2), ("fern", 1)]
AZULES = [("cornflower", 5), ("azure_bluet", 2), ("allium", 3), ("fern", 1)]
ROSAS = [("pink_tulip", 4), ("allium", 2), ("white_tulip", 1), ("flowering_azalea", 2), ("fern", 1)]
CALIDAS = [("orange_tulip", 5), ("dandelion", 3), ("red_tulip", 2), ("fern", 1)]
MORADAS = [("allium", 4), ("orange_tulip", 2), ("pink_tulip", 2), ("fern", 1)]
COLORES = [("red_tulip", 2), ("orange_tulip", 2), ("dandelion", 2), ("cornflower", 2), ("allium", 2), ("pink_tulip", 2)]
SILVESTRES = [("short_grass", 5), ("fern", 4), ("dandelion", 1), ("azure_bluet", 1), ("azalea", 2)]
BUGANVILLA = [("cherry_leaves[persistent=true]", 5), ("flowering_azalea_leaves[persistent=true]", 3), ("azalea_leaves[persistent=true]", 2)]
SETO = [("azalea_leaves[persistent=true]", 5), ("flowering_azalea_leaves[persistent=true]", 3), ("oak_leaves[persistent=true]", 2)]

_HUECO = ("slab", "stairs", "pane", "bars", "fence", "wall", "trapdoor", "leaves", "glass", "potted", "vine", "lantern", "chain", "rod", "water", "light", "ladder", "campfire", "candle", "cobweb", "azalea", "tulip", "fern")


def macizo(b):
    """Si en la cara de este bloque se agarra una enredadera."""
    n = b.split("[")[0]
    return n != "air" and not any(x in n for x in _HUECO) and n not in ("bell", "barrel")


class Jardinero:
    def __init__(self, o, nombre, cartel=True):
        self.o, self.rng, self.cartel = o, random.Random(nombre + ", flores"), cartel

    def rotulo(self, c, u, j):
        """El sitio del rótulo y de la puerta, delante y detrás."""
        return self.cartel and c in (self.o.f, self.o.t) and j < 8 and 0 < u < c.largo - 1

    def cuelga(self, c, u, j, largo, k=-1, bayas=0.25):
        """Ramas que cuelgan desde la altura j hacia abajo. Necesitan un bloque encima."""
        n = 0
        while n < largo and c.libre(u, j - n, k) and not self.rotulo(c, u, j - n) and j - n > 3:
            n += 1
        for i in range(n):
            b = "true" if self.rng.random() < bayas else "false"
            c.pon(u, j - i, k, f"cave_vines_plant[berries={b}]" if i < n - 1 else f"cave_vines[age=25,berries={b}]")

    def jardinera(self, c, u0, u1, j, flores, k=-1, madera="spruce", ramas=0.5, largo=3, puntas=True):
        """Cajón de madera con tierra a la altura j, las flores encima y ramas que asoman por debajo."""
        sitios = []
        for u in range(u0, u1 + 1):
            b = c.ver(u, j, k)
            if (b == "air" or any(x in b for x in ("slab", "stairs", "trapdoor", "leaves", "vine"))) and not self.rotulo(c, u, j) and not macizo(c.ver(u, j + 1, k)):
                sitios.append(u)
        for u in sitios:
            c.pon(u, j, k, "moss_block")
            c.pon(u, j + 1, k, mezcla(self.rng, flores))
            if c.libre(u, j, k - 1):
                c.pon(u, j, k - 1, hoja(madera))
            if self.rng.random() < ramas:
                self.cuelga(c, u, j - 1, self.rng.randint(1, largo), k)
        if puntas:
            for u, m in ((u0 - 1, "west"), (u1 + 1, "east")):
                if (u0 if m == "west" else u1) in sitios and c.libre(u, j, k):
                    c.pon(u, j, k, hoja(madera, m))

    def ventanas(self, c, j, flores, cuales=None, **kw):
        """Una jardinera debajo de cada ventana de esa planta."""
        for i, (a, b) in enumerate(HUECOS[c.largo]):
            if cuales is None or i in cuales:
                self.jardinera(c, a, b, j, flores, **kw)

    def hiedra(self, c, u, j, hojas=0.0, mata=HIEDRA):
        """Hiedra plana agarrada a lo que sobresalga más; de vez en cuando, una mata con volumen."""
        if self.rotulo(c, u, j) or not 0 <= u < c.largo:
            return
        for k in (-2, -1):
            if c.libre(u, j, k) and macizo(c.ver(u, j, k + 1)):
                c.pon(u, j, k, mezcla(self.rng, mata) if j > 4 and self.rng.random() < hojas else "vine[south=true]")
                return

    def trepa(self, c, u, j0, j1, ancho=3, hojas=0.18, tupida=0.92, mata=HIEDRA):
        """Una enredadera que nace en la columna u y se abre y se aclara al subir hasta j1."""
        for v in range(c.largo):
            d = abs(v - u)
            if d > ancho:
                continue
            tope = j1 - (j1 - j0) * (d / (ancho + 1)) ** 0.8 * self.rng.uniform(0.75, 1.1)
            pie = j0 + (0 if d < 2 else self.rng.randint(0, 2 * d))
            for j in range(pie, math.floor(tope) + 1):
                if self.rng.random() < tupida - 0.35 * max(0, (j - pie) / max(1, tope - pie) - 0.5):
                    self.hiedra(c, v, j, hojas * (1.6 if d == 0 else 1), mata)

    def cae(self, c, us, j, largos, hojas=0.15, mata=HIEDRA):
        """Hiedra que baja por el muro desde la altura j."""
        for u in us:
            for i in range(self.rng.randint(*largos)):
                self.hiedra(c, u, j - i, hojas if i else max(hojas, 0.4), mata)

    def seto(self, c, us, j, k=0, mata=SETO, prob=1.0, alto=0.0):
        """Un seto sobre lo que haya a la altura j - 1."""
        for u in us:
            b = c.ver(u, j, k)
            if self.rng.random() < prob and (b == "air" or any(x in b for x in ("slab", "bars", "pane", "stairs", "fence"))):
                c.pon(u, j, k, mezcla(self.rng, mata))
                if self.rng.random() < alto and c.libre(u, j + 1, k):
                    c.pon(u, j + 1, k, mezcla(self.rng, mata))

    def macetas(self, c, u, j, k=-1, flores=TIESTOS):
        if c.libre(u, j, k):
            c.pon(u, j, k, self.rng.choice(flores))

    def azotea(self, suelo, flores=VERDE, arboles=2, mete=1, filas=1):
        """Arriates pegados al peto de la azotea, a los lados, con algún arbolito; el centro y la salida de la escalera quedan libres."""
        o = self.o
        nucleo = md.zona_nucleo(o.f, o.A, o.F)
        sitios = [(u, k) for u in range(mete, o.A - mete) for k in range(mete, o.F - mete) if min(u, o.A - 1 - u) < mete + filas
                  and (lambda p: (p[0], p[2]) not in nucleo)(o.f.abs(u, 0, k)) and o.f.libre(u, suelo + 1, k) and o.f.libre(u, suelo + 2, k) and macizo(o.f.ver(u, suelo, k))]
        for u, k in sitios:
            o.f.pon(u, suelo + 1, k, "moss_block")
            o.f.pon(u, suelo + 2, k, mezcla(self.rng, SETO) if self.rng.random() < 0.35 else mezcla(self.rng, flores))
        for u, k in self.rng.sample(sitios, min(arboles, len(sitios))):
            md._arbolito(o.L, *o.f.abs(u, suelo + 2, k), self.rng)


# --- Cada edificio -------------------------------------------------------------------------------------------
def museo(o, g):
    for c in o.caras:
        n = c.largo
        huecos = [u for u in range(n) if min(u, n - 1 - u) % 2]
        for p, j in enumerate((9, 13, 17, 21)):  # entre las púas, un arriate en cada forjado
            for u in huecos:
                if g.rng.random() < 0.8:
                    c.pon(u, j, 0, "moss_block")
                    c.pon(u, j + 1, 0, mezcla(g.rng, VERDE if g.rng.random() < 0.5 else BLANCAS))
                    if g.rng.random() < 0.6:
                        g.cuelga(c, u, j - 1, g.rng.randint(1, 3), 0)
    for c in (o.f, o.t):  # bandejas de madera que cruzan las púas, a alturas distintas
        for (a, b), j in (((1, 4), 13), ((7, 10), 17), ((1, 5), 21)):
            g.jardinera(c, a, b, j, ROJAS, k=-2, ramas=0.75, largo=4)
        for u in (1, 3, 5, 6, 8, 10):  # y flores al pie de las púas, encima del rótulo
            c.pon(u, 8, -1, "moss_block")
            c.pon(u, 9, -1, mezcla(g.rng, ROJAS))
    for c in o.lados:
        n = c.largo
        for (a, b), j in (((2, 5), 17), ((8, 11), 13), ((7, 10), 21)):
            g.jardinera(c, a, b, j, ROJAS, k=-2, ramas=0.7)
    for c in o.caras:  # el lomo, con la azotea desbordada como una melena
        n = c.largo
        g.seto(c, range(n), 30, prob=0.75, alto=0.25)
        g.cae(c, [u for u in range(n) if g.rng.random() < 0.6], 28, (1, 4), hojas=0.35)
        g.cae(c, (0, 1, 2, n - 1) if c in (o.f, o.rio) else (0, n - 3, n - 2, n - 1), 28, (5, 12), hojas=0.3)
    g.trepa(o.f, 11, 1, 14, 2, hojas=0.25)
    g.trepa(o.rio, o.q(o.rio, 0), 1, 9, 2, hojas=0.2)
    g.trepa(o.rio, o.q(o.rio, 13), 1, 17, 3, hojas=0.25)
    g.trepa(o.otro, o.q(o.otro, 13), 1, 15, 3, hojas=0.25)
    for c in o.lados:
        g.ventanas(c, 6, ROJAS, ramas=0.5, largo=2)


def banco(o, g):
    for c in o.caras:
        n = c.largo
        for p in (21, 25, 29):
            g.ventanas(c, p, BLANCAS if p == 25 else ROSAS, ramas=0.45)
        g.seto(c, range(-1, n + 1), 18, k=-1, prob=0.8)
        for u in range(n):  # desborda la cornisa del templo
            if g.rng.random() < 0.3 and c in o.lados:
                g.cae(c, [u], 17, (1, 4), hojas=0.1)
        g.seto(c, range(n), 35, prob=0.6)
        g.cae(c, [u for u in range(n) if g.rng.random() < 0.3], 34, (1, 2), hojas=0.5)
    for c in o.lados:
        g.ventanas(c, 9, BLANCAS, ramas=0.6)
    for c, u in ((o.f, 0), (o.t, 11), (o.rio, o.q(o.rio, 13)), (o.otro, o.q(o.otro, 13))):
        g.trepa(c, u, 1, 15, 1, hojas=0.15)


def libreria(o, g):
    for c in o.caras:
        g.ventanas(c, 9, ROJAS if c in (o.f, o.t) else AZULES, puntas=False, ramas=0.6)
        g.ventanas(c, 18, AZULES if c in (o.f, o.t) else ROJAS, ramas=0.35, largo=2)
    g.trepa(o.f, 0, 1, 20, 3)
    g.trepa(o.t, 11, 1, 17, 3)
    g.trepa(o.rio, o.q(o.rio, 0), 1, 20, 4)
    g.trepa(o.rio, o.q(o.rio, 12), 1, 15, 2)
    g.trepa(o.otro, o.q(o.otro, 12), 1, 19, 4)


def inc(o, g):
    PIES = {12: (1, 4, 7, 10), 14: (1, 5, 8, 12)}
    for c in o.caras:
        n = c.largo
        for p in range(2, 12):
            j = o.alt(p)
            for a, b in zip(PIES[n], PIES[n][1:]):
                if c.ver(a + 1, j + 1, 0) != "stripped_oak_wood[axis=x]" and "stripped_oak" not in c.ver(a + 1, j + 1, 0):
                    continue
                if g.rng.random() < 0.8:
                    g.jardinera(c, a + 1, b - 1, j, g.rng.choice((BLANCAS, VERDE, SETO, ROSAS)), ramas=0.6, largo=3, puntas=False, madera="oak")
    for c in o.lados:  # en las esquinas, la hiedra sube por las costillas
        g.trepa(c, PIES[c.largo][0], 5, 21, 1, hojas=0.2)
        g.trepa(c, PIES[c.largo][-1], 5, 29, 1, hojas=0.2)


def torre(o, n, h, pegada):
    """Un cuerpo de la Torre Calva, de h de alto: balcones de flores entre los pilares, macetas en los antepechos y hiedra en los nervios. `pegada`: la cara del cuerpo de abajo que queda a un paso del Taller, donde no sobresale nada."""
    g = Jardinero(o, f"TORRE CALVA {n}", n == 0)
    lado, pil = o.A, PILARES[o.A]
    tramos = [(a + 1, b - 1) for a, b in zip(pil, pil[1:]) if b - a > 1]
    for i, c in enumerate(o.caras):
        for u in range(lado):
            for j in range(6, h - 3):
                if "leaves" in c.ver(u, j, 0) and g.rng.random() < 0.25:
                    c.pon(u, j, 0, g.rng.choice(TIESTOS))
        if c is pegada:
            continue
        for p, j in enumerate(range(9 if n == 0 else 4, h - 5, 4)):
            a, b = tramos[(p + i) % len(tramos)]
            g.jardinera(c, a, b, j, (ROSAS, BLANCAS, AZULES)[(p + i) % 3], madera="oak", ramas=0.55, puntas=False)
        for q, u in enumerate(NERVIOS[lado]):
            g.trepa(c, u, 8 if n == 0 else 2, h - 4 - 9 * ((q + i) % 2), 1, hojas=0.25)


def cine(o, g):
    for c in o.lados:
        g.ventanas(c, 6, ROJAS, ramas=0.5, largo=2)
        g.seto(c, range(1, c.largo - 1), 15, prob=0.85, alto=0.2)
        g.cae(c, [u for u in range(c.largo) if g.rng.random() < 0.35], 12, (1, 4), hojas=0.25)
    for c in (o.f, o.t):  # entre las aletas, plantas que bajan desde cada escalón
        for m, largo in ((1, 8), (3, 7)):
            for u in (m, 11 - m):
                alto = max(j for j in range(5, 30) if macizo(c.ver(u, j, 0)))
                c.pon(u, alto + 1, 0, mezcla(g.rng, SETO))
                for i in range(largo + g.rng.randint(-3, 1)):
                    if c.libre(u, alto - i, -1):
                        c.pon(u, alto - i, -1, mezcla(g.rng, SETO) if i < 3 or g.rng.random() < 0.45 else "vine[south=true]")
        for u in (0, 11):
            c.pon(u, 15, 0, mezcla(g.rng, SETO))
        for u in (1, 3, 8, 10):  # y flores al pie, justo encima del rótulo
            c.pon(u, 8, -1, "moss_block")
            c.pon(u, 9, -1, mezcla(g.rng, ROJAS))
    g.azotea(13, ROJAS, 1)


def peluqueria(o, g):
    for c in (o.f, o.t):  # entre los dos postes, la maleza lo ha ido cubriendo
        g.trepa(c, 4, 8, 21, 2, hojas=0.22)
        g.cae(c, range(3, 10), 20, (1, 7), hojas=0.25)
        g.seto(c, range(3, 9), 24, prob=0.6)
        g.seto(c, range(2, 10), 22, prob=0.5)
    for c in o.lados:
        n = c.largo
        g.trepa(c, o.q(c, n - 3), 1, 20, 4, hojas=0.2)
        g.trepa(c, o.q(c, 3), 1, 12, 2, hojas=0.15)
        g.cae(c, range(1, n - 1), 20, (0, 5), hojas=0.25)
        g.seto(c, range(1, n - 1), 22, prob=0.55, alto=0.15)
        for j in (9, 13, 17):
            g.ventanas(c, j, SILVESTRES, (g.rng.randrange(3),), ramas=0.6)
    for j in (9, 13, 17):
        g.ventanas(o.f, j, SILVESTRES, (1,) if j != 13 else (0, 2), ramas=0.5)
    g.azotea(21, SILVESTRES, 2, filas=2)


def burger(o, g):
    for c in o.caras:
        n = c.largo
        for j, tramos in ((13, ((1, 3), (n - 5, n - 3))), (9, ((n // 2 - 2, n // 2 + 1),))):
            for a, b in tramos:
                for u in range(a, b + 1):  # las jardineras van encima de la visera
                    if c.libre(u, j + 1, -1):
                        c.pon(u, j + 1, -1, "moss_block")
                        c.pon(u, j + 2, -1, mezcla(g.rng, CALIDAS))
                        if c.libre(u, j + 1, -2):
                            c.pon(u, j + 1, -2, hoja("birch"))
        g.seto(c, range(n), 19, prob=0.7)
        g.cae(c, [u for u in range(n) if g.rng.random() < 0.3], 18, (1, 1), hojas=0.8)
    for c in o.lados:
        g.ventanas(c, 6, CALIDAS, ramas=0.5, largo=2, madera="birch")
    g.azotea(17, CALIDAS, 2)


def armeria(o, g):
    for c in o.caras:
        g.ventanas(c, 9, ROJAS, madera="dark_oak", ramas=0.5)
        for a, b in HUECOS[c.largo]:
            g.jardinera(c, a, b, 17, ROJAS, k=-2, madera="dark_oak", ramas=0.35, largo=2)
    g.trepa(o.f, 0, 1, 14, 2, hojas=0.15)
    g.trepa(o.t, 11, 1, 16, 3, hojas=0.15)
    g.trepa(o.rio, o.q(o.rio, 1), 1, 18, 4, hojas=0.2)
    g.trepa(o.otro, o.q(o.otro, 13), 1, 20, 4, hojas=0.2)
    g.trepa(o.rio, o.q(o.rio, 13), 1, 9, 3, hojas=0.1)
    g.cae(o.f, [u for u in range(12) if g.rng.random() < 0.4], 23, (1, 4), hojas=0.1)


def taller(o, g):
    for c in o.caras:
        for a, b in {12: ((1, 4), (7, 10)), 14: ((1, 5), (8, 12))}[c.largo]:
            for j in (9, 13):
                g.jardinera(c, a, b, j, CALIDAS if j == 9 else BLANCAS, madera="dark_oak", ramas=0.45, puntas=False)
    g.trepa(o.f, 0, 1, 19, 2, hojas=0.25)
    g.trepa(o.f, 11, 8, 16, 1, hojas=0.2)
    g.trepa(o.t, 11, 1, 20, 4, hojas=0.25)
    g.trepa(o.rio, o.q(o.rio, 1), 1, 20, 4, hojas=0.25)
    g.trepa(o.rio, o.q(o.rio, 13), 1, 13, 3, hojas=0.2)
    g.trepa(o.otro, o.q(o.otro, 12), 1, 17, 4, hojas=0.2)


def musicalvos(o, g):
    for c in (o.f, o.t):
        for a, b in ((2, 3), (8, 9)):
            g.jardinera(c, a, b, 17, ROSAS, k=-2, madera="dark_oak", ramas=0.6)
            g.jardinera(c, a, b, 9, BLANCAS, madera="dark_oak", ramas=0, puntas=False)
            g.cae(c, (a, b), 24, (1, 3), hojas=0.6)
    for c in o.lados:
        for j, f in ((9, ROSAS), (13, BLANCAS), (17, ROSAS), (21, BLANCAS)):
            g.ventanas(c, j, f, (0, 2) if j in (9, 17) else (1,), madera="dark_oak", ramas=0.5)
        g.trepa(c, o.q(c, c.largo - 2), 1, 20, 3, hojas=0.2)
        g.seto(c, range(c.largo), 28, prob=0.45)
    g.azotea(25, ROSAS, 2)


def bazar(o, g):
    for c in o.caras:
        g.ventanas(c, 13, MORADAS, None if c in o.lados else (0, 2), ramas=0.5)
    for c in o.lados:
        g.trepa(c, o.q(c, 0), 1, 21, 4, hojas=0.75, mata=BUGANVILLA)
        g.trepa(c, o.q(c, c.largo - 1), 1, 15, 3, hojas=0.7, mata=BUGANVILLA)
        g.seto(c, [u for u in range(c.largo) if u % 4 == 3 or u % 4 == 0], 19, prob=0.6, mata=BUGANVILLA)
    for c, u in ((o.f, 10), (o.t, 1)):  # por un lado de la portada
        for j in range(8, 23):
            for v in (u - 1, u, u + 1):
                if g.rng.random() < (0.85 if v == u else 0.5) and c.libre(v, j, -1) and macizo(c.ver(v, j, 0)):
                    c.pon(v, j, -1, mezcla(g.rng, BUGANVILLA))


def hotel(o, g):
    for c in o.lados:
        for p in (3, 5, 7):
            g.ventanas(c, o.alt(p), ROSAS, (0, 2), ramas=0.4, largo=2, madera="birch")
    for c in (o.f, o.t):
        for p in (2, 4, 6):
            g.ventanas(c, o.alt(p), ROSAS, (0, 2), ramas=0.4, largo=2, madera="birch")


def cafe(o, g):
    for c in o.lados:
        g.ventanas(c, 6, BLANCAS, ramas=0.5, largo=2)
    for c in o.caras:
        for a, b in BUH[c.largo]:  # en las buhardillas
            g.jardinera(c, a, b, 13, ROSAS, ramas=0.5, largo=2)
        for u in range(c.largo):
            if "iron_bars" in c.ver(u, 10, -1) and g.rng.random() < 0.45:
                c.pon(u, 10, -1, mezcla(g.rng, SETO))
        for u in range(1, c.largo - 1):
            if "iron_bars" in c.ver(u, 18, 1) and g.rng.random() < 0.4:
                c.pon(u, 18, 1, mezcla(g.rng, SETO))
    g.trepa(o.f, 0, 1, 16, 2, hojas=0.3)
    g.trepa(o.rio, o.q(o.rio, 0), 1, 17, 3, hojas=0.3)
    g.trepa(o.t, 11, 1, 14, 2, hojas=0.3)
    g.trepa(o.otro, o.q(o.otro, 14), 1, 16, 3, hojas=0.3)


BUH = {12: ((2, 3), (8, 9)), 13: ((3, 4), (8, 9)), 14: ((3, 4), (9, 10)), 15: ((3, 4), (10, 11)), 16: ((3, 4), (11, 12))}


def pizza(o, g):
    for c in o.lados:
        g.ventanas(c, 6, ROJAS, ramas=0.5, largo=2)
        g.trepa(c, o.q(c, c.largo - 1), 1, 16, 3, hojas=0.5, mata=BUGANVILLA)
    for c in o.caras:  # en la galería, ramas entre los arcos
        for a, b in HUECOS[c.largo]:
            for u in (a, b):
                c.pon(u, 14, 0, g.rng.choice(TIESTOS) if g.rng.random() < 0.4 else c.ver(u, 14, 0))
        for u in range(c.largo):
            if g.rng.random() < 0.22:
                g.cuelga(c, u, 16, g.rng.randint(1, 3))
    for c in (o.f, o.t):
        g.ventanas(c, 9, ROJAS, (0, 2), ramas=0.5, largo=1)
        for u in range(4, 8):
            if "iron_bars" in c.ver(u, 10, -1):
                c.pon(u, 10, -1, mezcla(g.rng, SETO))
    g.trepa(o.f, 0, 8, 17, 2, hojas=0.6, mata=BUGANVILLA)
    g.trepa(o.t, 11, 1, 17, 2, hojas=0.6, mata=BUGANVILLA)


def bar(o, g):
    for c in o.caras:
        for j in (13, 17):
            for a, b in HUECOS[c.largo]:
                g.jardinera(c, a, b, j, ROJAS if j == 13 else CALIDAS, k=-2, madera="dark_oak", ramas=0.45, largo=2)
    g.trepa(o.rio, o.q(o.rio, 12), 1, 19, 3, hojas=0.3)


def sushi(o, g):
    CEREZO = [("cherry_leaves[persistent=true]", 1)]
    for c in o.lados:
        g.ventanas(c, 11 + 2, ROSAS, ramas=0.4, madera="dark_oak")
    for c in (o.f, o.t):  # sobre los aleros, arbustos recortados; en una punta, un cerezo
        for j in (10, 18):
            for u in (0, 1, 2, 9, 10, 11):
                if g.rng.random() < 0.6 and ("slab" in c.ver(u, j, -1) or c.libre(u, j, -1)):
                    c.pon(u, j, -1, mezcla(g.rng, [("azalea_leaves[persistent=true]", 2), ("flowering_azalea_leaves[persistent=true]", 2), ("cherry_leaves[persistent=true]", 3)]))
    for c, u0, j0 in ((o.rio, o.q(o.rio, 1), 11), (o.otro, o.q(o.otro, 12), 19)):
        for v in range(-3, 4):
            for j in range(-1, 4):
                r = math.hypot(v, (j - 1) * 1.3)
                if r < 3.1 and g.rng.random() < 1.15 - r * 0.2:
                    for k in (-1, -2):
                        if c.libre(u0 + v, j0 + j, k) and (k == -1 or r < 2):
                            c.pon(u0 + v, j0 + j, k, mezcla(g.rng, CEREZO))
    for c in o.lados:
        for u in range(c.largo):  # glicinias debajo de los aleros
            if g.rng.random() < 0.28:
                g.cuelga(c, u, 8, g.rng.randint(1, 3), bayas=0.1)


def escuela(o, g):
    for c in o.caras:
        g.ventanas(c, 9, COLORES, ramas=0.45)
    for c in o.lados:
        g.ventanas(c, 6, COLORES, ramas=0.4, largo=2)
    g.trepa(o.rio, o.q(o.rio, 13), 1, 13, 5, hojas=0.15)
    g.trepa(o.rio, o.q(o.rio, 1), 1, 11, 3, hojas=0.15)
    g.trepa(o.otro, o.q(o.otro, 2), 1, 13, 5, hojas=0.15)
    g.trepa(o.t, 11, 1, 13, 4, hojas=0.15)
    g.trepa(o.f, 1, 8, 13, 2, hojas=0.15)
    g.trepa(o.f, 11, 1, 13, 2, hojas=0.2)


def spa(o, g):
    for c in (o.f, o.t):
        for p, (a, b) in ((2, (9, 11)), (3, (1, 3)), (4, (9, 11)), (5, (1, 3))):
            g.jardinera(c, a, b, o.alt(p), ROSAS if p % 2 else BLANCAS, k=-2, madera="birch", ramas=0.6)
    for c in o.lados:
        for u in range(c.largo):
            for p in range(2, 6):
                j = o.alt(p)
                if "birch_fence" in c.ver(u, j + 1, -1) and g.rng.random() < 0.3:
                    c.pon(u, j + 1, -1, mezcla(g.rng, SETO))
                if "slab" in c.ver(u, j, -1) and g.rng.random() < 0.4:
                    c.pon(u, j, -1, "smooth_quartz")
                    g.cuelga(c, u, j - 1, g.rng.randint(1, 2))


def sastreria(o, g):
    for c in o.caras:
        for p, f in ((2, ROSAS), (3, BLANCAS), (4, ROSAS), (5, BLANCAS)):
            g.ventanas(c, o.alt(p), f, (0, 2) if c in o.lados and p % 2 == 0 else (1,) if c in o.lados else (), madera="cherry", ramas=0.5)
        g.seto(c, range(c.largo), 26, k=1, prob=0.4)
    g.trepa(o.rio, o.q(o.rio, 0), 1, 21, 3, hojas=0.6, mata=BUGANVILLA)
    g.trepa(o.otro, o.q(o.otro, 14), 1, 21, 4, hojas=0.6, mata=BUGANVILLA)
    for c in (o.f, o.t):  # un rosal que enmarca el mirador
        for u, tope in ((3, 20), (8, 16)):
            for j in range(8, tope):
                if c.libre(u, j, -1) and g.rng.random() < 0.85:
                    c.pon(u, j, -1, mezcla(g.rng, BUGANVILLA))


def juguetes(o, g):
    for c in o.caras:
        g.ventanas(c, 9, COLORES, None if c in o.lados else (1,), madera="birch", ramas=0.45)
        g.seto(c, range(3, c.largo - 3), 15, prob=0.5)
    for c in o.lados:
        g.ventanas(c, 6, COLORES, madera="birch", ramas=0.4, largo=2)
        g.trepa(c, o.q(c, c.largo // 2 + 1), 9, 14, 2, hojas=0.3)
    for c in (o.f, o.t):
        g.cae(c, (0, 11), 11, (2, 6), hojas=0.3)


def casa_ibicenca(o, g):
    for c in o.lados:
        g.ventanas(c, 6, ROSAS, (0,), ramas=0.5, largo=2)


def casa_andaluza(o, g):
    g.trepa(o.lados[1], o.q(o.lados[1], 8), 1, 9, 3, hojas=0.5, mata=BUGANVILLA)
    g.trepa(o.t, 9, 1, 9, 3, hojas=0.5, mata=BUGANVILLA)


def casa_nordica(o, g):
    for c in o.caras:
        g.ventanas(c, 6, BLANCAS, None if c is not o.f else (0, 2), madera="birch", ramas=0.5, largo=2)
    for c in o.lados:
        g.trepa(c, o.q(c, c.largo - 1), 1, 8, 2, hojas=0.25)


def casa_moderna(o, g):
    for u in range(0, 10):  # el borde de la terraza, todo con flores
        if u not in (4, 5):
            o.f.pon(u, 6, -2, mezcla(g.rng, SETO))
    for a, b in ((0, 2), (7, 9)):
        g.jardinera(o.f, a, b, 5, ROSAS, k=-3, madera="oak", ramas=0.7, largo=2)
    g.jardinera(o.f, 3, 6, 5, ROSAS, k=-3, madera="oak", ramas=0, puntas=False)
    for c in o.lados:
        g.seto(c, range(c.largo), 10, k=-1, prob=0.45)
        for u in range(c.largo):
            if g.rng.random() < 0.4:
                for i in range(g.rng.randint(1, 3)):
                    if c.libre(u, 8 - i, -1):
                        c.pon(u, 8 - i, -1, mezcla(g.rng, SETO))
    o.f.pon(0, 10, -1, mezcla(g.rng, SETO))


VESTIR = {"CAFÉ BRILLO": cafe, "ARMERÍA": armeria, "CINE CALVO": cine, "HOTEL IVY": hotel, "TALLER": taller, "PIZZA CALVA": pizza, "MUSICALVOS": musicalvos, "EL BAZAR": bazar, "BANCO DE PELO": banco, "BAR IVY": bar,
          "LIBRERÍA": libreria, "PELUQUERÍA (CERRADA)": peluqueria, "SUSHI": sushi, "ESCUELA": escuela, "CALVOS INC.": inc, "SPA": spa, "CALVOBURGER": burger, "SASTRERÍA": sastreria, "JUGUETES": juguetes, "MUSEO DEL PEINE": museo,
          "CHALÉ 1": casa_ibicenca, "CHALÉ 2": casa_andaluza, "CHALÉ 3": casa_nordica, "CHALÉ 4": casa_moderna}


def vestir(o, nombre):
    VESTIR[nombre](o, Jardinero(o, nombre, "CHALÉ" not in nombre))
