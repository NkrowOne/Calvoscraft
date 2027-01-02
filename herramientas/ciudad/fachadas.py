"""Los edificios del centro: cada uno con la arquitectura de su oficio.

Un edificio tiene los muros de dos bloques de grueso (capas 0 y 1), así que una ventana queda hundida y su marco hace sombra; lo de dentro empieza en la capa 2 y lo pone interiores.py.
Las alturas son siempre las mismas: el bajo, de 5, y cada planta, de 4. Entre las alturas 4 y 7 de la puerta y de la trasera va el rótulo: ahí no se pone nada que sobresalga.
A los lados, hasta la altura 3 tampoco sobresale nada: son el paseo del río y los callejones.
"""
import math
import random

import moderno as md
from lienzo import Marco
from piezas import mezcla

HIEDRA = [("azalea_leaves[persistent=true]", 6), ("oak_leaves[persistent=true]", 4), ("flowering_azalea_leaves[persistent=true]", 2)]
TIESTOS = ["potted_red_tulip", "potted_fern", "potted_white_tulip", "potted_azalea_bush", "potted_pink_tulip", "potted_oxeye_daisy", "potted_cornflower", "potted_flowering_azalea_bush"]


def esc(mat, mira="south", media="top"):
    """Escalera; mirando al sur y del revés es una ménsula o una cornisa pegada al muro."""
    return f"{mat}_stairs[facing={mira},half={media},shape=straight]"


def losa(mat, tipo="bottom"):
    return f"{mat}_slab[type={tipo}]"


def hoja(mat, mira="north"):
    """Trampilla abierta pegada al muro: una contraventana."""
    return f"{mat}_trapdoor[facing={mira},half=bottom,open=true]"


def bloque(mat):
    """El cubo del que salen las escaleras de ese nombre."""
    if mat in ("brick", "deepslate_tile", "stone_brick", "mud_brick", "deepslate_brick", "nether_brick", "resin_brick", "tuff_brick"):
        return mat + "s"
    return mat + "_planks" if mat in MADERAS else mat


MADERAS = ("oak", "spruce", "birch", "dark_oak", "cherry", "mangrove", "jungle", "acacia", "pale_oak", "poplar", "bamboo", "crimson", "warped")
TEJA, COBRE = "waxed_cut_copper", "waxed_weathered_cut_copper"  # teja árabe y cobre con pátina: los encerados no cambian de color


class Cara(Marco):
    """Una fachada: u a lo largo, j la altura sobre la calle y k hacia dentro; k = -1 es lo que sobresale."""

    def __init__(self, L, x, y, z, giro, largo):
        super().__init__(L, x, y, z, giro)
        self.largo = largo


class Obra:
    def __init__(self, L, x0, z0, w, d, y, pisos, cara, rng):
        self.L, self.rng, self.pisos, self.y, self.A, self.F = L, rng, pisos, y, d, w
        self.f = Cara(L, *md.esquina(x0, z0, w, d, y, cara), d)
        self.t = Cara(L, *md.esquina(x0, z0, w, d, y, cara, True), d)
        n, s = Cara(L, x0, y, z0, 0, w), Cara(L, x0 + w - 1, y, z0 + d - 1, 2, w)
        self.lados = [n, s]
        self.rio, self.otro = (n, s) if z0 > 0 else (s, n)  # el lado que da al río, o a la plaza, y el contrario
        self.caras = [self.f, self.t, n, s]
        self.al_frente = {id(n): cara > 0, id(s): cara < 0}  # si u = 0 es la esquina de la puerta
        self.top = self.alt(pisos)

    @staticmethod
    def alt(p):
        return 0 if p == 0 else 5 + (p - 1) * 4

    def q(self, c, u):
        """En un lado, la columna que está a `u` de la esquina de la puerta."""
        return u if self.al_frente[id(c)] else c.largo - 1 - u

    # --- Lo macizo ---
    def cascaron(self, muro, canto=None, suelo="spruce_planks", bajo=None, pisos=None, techo="smooth_stone"):
        """Cimientos, forjados y muros lisos. `muro`, `canto` (el borde de cada forjado) y `bajo`: un bloque, una mezcla o una función de la altura."""
        A, F, M = self.A, self.F, self.f
        da = lambda m, j: m(j) if callable(m) else mezcla(self.rng, m) if isinstance(m, list) else m
        for p in range(pisos or self.pisos):
            a0, a1 = self.alt(p), self.alt(p + 1)
            for u in range(A):
                for k in range(F):
                    capa = min(u, k, A - 1 - u, F - 1 - k)
                    if p == 0:
                        for j in range(1, 4):
                            M.pon(u, -j, k, "stone")
                        M.pon(u, 0, k, "polished_andesite" if capa < 2 or (u + k) % 2 else "smooth_stone")
                    else:
                        M.pon(u, a0, k, da(canto or muro, a0) if capa < 2 else "ochre_froglight[axis=y]" if u % 4 == 2 and k % 4 == 2 else suelo)
                    for j in range(a0 + 1, a1):
                        M.pon(u, j, k, da(bajo or muro if p == 0 else muro, j) if capa < 2 else "air")
        top = self.alt(pisos or self.pisos)
        for u in range(A):
            for k in range(F):
                M.pon(u, top, k, da(canto or muro, top) if min(u, k, A - 1 - u, F - 1 - k) < 2 else techo)

    def escalera(self, azotea=True, muro="smooth_quartz", caseta="smooth_quartz"):
        """Hasta la azotea, con su caseta, o hasta la última planta si encima hay tejado."""
        md.escalera(self.f, self.A, self.F, self.top if azotea else self.alt(self.pisos - 1), muro, caseta=caseta if azotea else None)

    def anillo(self, j, b, k=-1, caras=None, sin=()):
        """La misma pieza alrededor del edificio, a la altura j. Con k < 0 rodea también las esquinas."""
        for c in caras or self.caras:
            if c not in sin:
                for u in range(k if k < 0 else 0, c.largo + (-k if k < 0 else 0)):
                    c.pon(u, j, k, b(u) if callable(b) else b)

    def cornisa(self, j, mat, k=-1, caras=None):
        self.anillo(j, esc(mat), k, caras)

    def esquinas(self, j0, j1, b, ancho=2, k=0, dientes=None):
        """Refuerza las esquinas. `dientes`: cada cuántas hiladas alternan el ancho, como las cadenas de sillares."""
        for c in self.caras:
            for j in range(j0, j1 + 1):
                a = ancho if not dientes or (j // dientes) % 2 else ancho - 1
                for u in range(a):
                    c.pon(u, j, k, b)
                    c.pon(c.largo - 1 - u, j, k, b)

    # --- Huecos ---
    def ventana(self, c, u0, u1, j0, j1, cristal="glass_pane", hondo=1, arco=None, alfeizar=None, dintel=None, hojas=None, tiestos=0.0, peto=None):
        """Hueco de u0 a u1 y de j0 a j1. `hondo`: en qué capa va el cristal; `arco`: la escalera que redondea las esquinas de arriba; `hojas`: la madera de las contraventanas."""
        for u in range(u0, u1 + 1):
            for j in range(j0, j1 + 1):
                for k in range(2):
                    c.pon(u, j, k, cristal(u - u0, j - j0) if k == hondo and callable(cristal) else cristal if k == hondo else "air")
            if peto and hondo:
                c.pon(u, j0, 0, peto)
            if alfeizar:
                c.pon(u, j0 - 1, -1, losa(alfeizar, "top"))
                if self.rng.random() < tiestos and (u < u1 or u0 == u1 or any(c.libre(v, j0, -1) for v in range(u0, u1))):  # siempre queda un sitio por donde salir
                    c.pon(u, j0, -1, self.rng.choice(TIESTOS))
            if dintel:
                c.pon(u, j1 + 1, -1, dintel)
        if arco:
            for k in range(hondo + 1 if hondo == 0 else hondo):
                c.pon(u0, j1, k, esc(arco, "west"))
                c.pon(u1, j1, k, esc(arco, "east"))
                for u in range(u0 + 1, u1):
                    if u1 - u0 > 2:
                        c.pon(u, j1, k, losa(arco, "top"))
        if hojas:
            for j in range(j0, j1 + 1):
                c.pon(u0 - 1, j, -1, hoja(hojas))
                c.pon(u1 + 1, j, -1, hoja(hojas))

    def balcon(self, c, u0, u1, j, suelo="smooth_quartz", baranda="iron_bars", mensula="smooth_quartz", verde=0.0):
        """Balcón de un bloque: la losa en la hilada del forjado j, la baranda encima y una ménsula en cada punta."""
        for u in range(u0, u1 + 1):
            c.pon(u, j, -1, losa(suelo, "top"))
            c.pon(u, j + 1, -1, mezcla(self.rng, HIEDRA) if self.rng.random() < verde else baranda)
        if mensula:
            for u in {u0, u1}:
                c.pon(u, j - 1, -1, esc(mensula))

    def enreda(self, c, u, j0, j1, ancho=1.6, k=-1, tupida=0.85):
        """Hiedra que sube por la fachada alrededor de la columna u y se va abriendo."""
        for j in range(j0, j1 + 1):
            q = (j - j0) / max(1, j1 - j0)
            m = u + math.sin(j * 0.7 + u) * 0.8
            a = ancho * (1 - 0.55 * q) * (0.8 + 0.4 * self.rng.random())
            for v in range(math.floor(m - a), math.ceil(m + a) + 1):
                if 0 <= v < c.largo and abs(v - m) <= a and self.rng.random() < tupida and c.ver(v, j, 0) != "air" and "pane" not in c.ver(v, j, 0) and c.libre(v, j, k):
                    c.pon(v, j, k, mezcla(self.rng, HIEDRA))

    # --- Tejados ---
    def dos_aguas(self, j, teja, hastial, relleno="spruce_planks", a_la_calle=True, vuelo=1, paso=1, alero=None, cumbre=None, lleno=None):
        """Tejado a dos aguas. `a_la_calle`: el hastial da a la puerta. `paso`: cuánto sube por bloque (1 o 2). Devuelve la altura de la cumbrera."""
        M, A, F = (self.f, self.A, self.F) if a_la_calle else (self.lados[0], self.F, self.A)
        lleno = lleno or bloque(teja)
        dentro = lambda v, k, y: 1 < v < A - 2 and 1 < k < F - 2 and y < self.top  # la última planta, si queda bajo el tejado
        for v in range(A):
            for k in range(F):
                for y in range(j, self.top + 2):
                    if not dentro(v, k, y):
                        M.pon(v, y, k, "air")
        n = 0
        while True:
            u = n - vuelo
            if u > (A - 1) / 2:
                break
            y = j + n * paso
            for k in range(-vuelo, F + vuelo):
                for v, m in ((u, "east"), (A - 1 - u, "west")):
                    for i in range(paso - 1):
                        M.pon(v, y + i, k, lleno)
                    M.pon(v, y + paso - 1, k, esc(teja, m, "bottom") if v != (A - 1) / 2 else losa(teja))
                if 0 <= k < F:
                    for v in range(u + 1, A - 1 - u):
                        for i in range(paso):
                            if not dentro(v, k, y + i):
                                M.pon(v, y + i, k, (hastial(v, y + i - j) if callable(hastial) else hastial) if k in (0, 1, F - 1, F - 2) else relleno)
            if alero and u >= -1:  # el canto de la teja, visto desde la calle
                for k, mira in ((-vuelo, "south"), (F - 1 + vuelo, "north")):
                    for v, m in ((u + 1, "west"), (A - 2 - u, "east")):
                        if u + 1 < A - 2 - u and paso == 1:
                            M.pon(v, y, k, esc(alero, m))
            n += 1
        y = j + n * paso
        if A % 2 == 0:
            for k in range(-vuelo, F + vuelo):
                for v in (A // 2 - 1, A // 2):
                    M.pon(v, y, k, losa(cumbre or teja))
        return y

    def cuatro_aguas(self, j, teja, vuelo=1, lleno="spruce_planks", hasta=99, mete=0, alero=None):
        """Tejado a cuatro aguas que empieza `mete` bloques hacia dentro. Devuelve la altura a la que acaba."""
        n = 0
        while True:
            m = mete - vuelo + n
            if m * 2 > min(self.A, self.F) - 1 or n >= hasta:
                break
            for c in self.caras:
                for u in range(m, c.largo - m):
                    c.pon(u, j + n, m, esc(teja, "south", "bottom"))
                    if alero and n == 0:
                        c.pon(u, j - 1, m, esc(alero))
            for u in range(m + 1, self.A - m - 1):
                for k in range(m + 1, self.F - m - 1):
                    self.f.pon(u, j + n, k, lleno)
            n += 1
        return j + n

    def azotea(self, tarima="spruce_planks", peto=None, baranda=None, mete=0, verde=0.0):
        """Terraza pisable: tarima, peto en el borde y, encima o en su lugar, baranda."""
        for u in range(mete, self.A - mete):
            for k in range(mete, self.F - mete):
                capa = min(u, k, self.A - 1 - u, self.F - 1 - k) - mete
                if capa:
                    self.f.pon(u, self.top, k, tarima)
                elif peto or baranda:
                    self.f.pon(u, self.top + 1, k, peto or (mezcla(self.rng, HIEDRA) if self.rng.random() < verde else baranda))
                    if peto and baranda:
                        self.f.pon(u, self.top + 2, k, mezcla(self.rng, HIEDRA) if self.rng.random() < verde else baranda)

    def macizos(self, j=None, mete=1, cada=1, arboles=2, hueco=None):
        """Jardineras pegadas al peto, sin tapar la salida de la escalera ni el paso del centro."""
        j = j or self.top
        nucleo = md.zona_nucleo(self.f, self.A, self.F)
        sitios = []
        for u in range(mete, self.A - mete):
            for k in range(mete, self.F - mete):
                if min(u, self.A - 1 - u) == mete and (not hueco or hueco(u, k)):
                    x, _, z = self.f.abs(u, 0, k)
                    if (x, z) not in nucleo:
                        sitios.append((u, k))
        for u, k in sitios:
            self.f.pon(u, j + 1, k, "moss_block")
            self.f.pon(u, j + 2, k, mezcla(self.rng, md.JARDIN))
        for u, k in self.rng.sample(sitios, min(len(sitios), arboles)):
            x, y, z = self.f.abs(u, j + 2, k)
            md._arbolito(self.L, x, y, z, self.rng)

    def sombrillas(self, sitios, color):
        for u, k in sitios:
            x, y, z = self.f.abs(u, self.top + 1, k)
            md.sombrilla(self.L, x, y, z, color)


HUECOS = {9: ((2, 3), (5, 6)), 10: ((1, 2), (4, 5), (7, 8)), 12: ((2, 3), (5, 6), (8, 9)), 13: ((2, 3), (5, 7), (9, 10)), 14: ((2, 3), (6, 7), (10, 11)), 15: ((2, 3), (6, 8), (11, 12)), 16: ((2, 3), (5, 6), (9, 10), (12, 13))}


def escaparates(o, c, pilar, zocalo, cristal="light_gray_stained_glass", dintel=None, alto=3):
    """El bajo de una tienda: pilares, zócalo y cristal de lado a lado. El cristal va en la capa 1."""
    A = c.largo
    for u in range(A):
        es_pilar = u in (0, A - 1) or u in (o_ for a, b in HUECOS[A] for o_ in (a - 1, b + 1))
        for j in range(1, 5):
            if j > alto:
                c.pon(u, j, 0, dintel or pilar)
                continue
            if es_pilar:
                c.pon(u, j, 0, pilar)
            else:
                c.pon(u, j, 0, zocalo if j == 1 and zocalo else "air")
                c.pon(u, j, 1, cristal)


# --- Los edificios -------------------------------------------------------------------------------------------
BUHARDILLAS = {12: ((2, 3), (8, 9)), 13: ((3, 4), (8, 9)), 14: ((3, 4), (9, 10)), 15: ((3, 4), (10, 11)), 16: ((3, 4), (11, 12))}


def mansarda(o, j, teja="deepslate_tile", marco="smooth_quartz", cristal="glass_pane"):
    """La última planta, de j a j + 4, con los muros de teja inclinados y buhardillas. Arriba queda una azotea con baranda de hierro."""
    for c in o.caras:
        n = c.largo
        for u in range(n):
            c.pon(u, j + 1, 0, bloque(teja))
            c.pon(u, j + 2, 0, bloque(teja))
            c.pon(u, j + 3, 0, esc(teja, "south", "bottom"))
            c.pon(u, j + 4, 0, "air")
        for u in range(1, n - 1):
            for i in (1, 2, 3):
                c.pon(u, j + i, 1, bloque(teja))
            c.pon(u, j + 4, 1, marco)
            c.pon(u, j + 5, 1, "iron_bars")
        for a, b in BUHARDILLAS[n]:
            for u in range(a - 1, b + 2):
                for i in (1, 2):
                    c.pon(u, j + i, 0, marco)
            o.ventana(c, a, b, j + 1, j + 2, cristal)
            c.pon(a - 1, j + 3, 0, esc(teja, "east", "bottom"))
            c.pon(b + 1, j + 3, 0, esc(teja, "west", "bottom"))
            for u in range(a, b + 1):
                c.pon(u, j + 3, 0, marco)
                c.pon(u, j + 4, 0, losa(teja))
    for u in range(2, o.A - 2):
        for k in range(2, o.F - 2):
            o.f.pon(u, j + 4, k, "spruce_planks")


# --- Los edificios -------------------------------------------------------------------------------------------
def cafe(o):
    """Café de París: bajo de madera, balcones de hierro y mansarda de pizarra con una terraza en lo alto."""
    o.cascaron("white_concrete", canto="smooth_quartz", bajo="dark_oak_wood[axis=y]")
    for c in o.caras:
        escaparates(o, c, "dark_oak_wood[axis=y]", "dark_oak_planks")
        for a, b in HUECOS[c.largo]:
            o.ventana(c, a, b, 7, 8, arco="white_concrete")
            o.ventana(c, a, b, 10, 12, hojas="spruce")
            o.balcon(c, a, b, 9, verde=0.25)
    o.esquinas(6, 12, "quartz_bricks", 2, dientes=1)
    o.cornisa(13, "smooth_quartz")
    mansarda(o, 13)
    o.escalera(True)
    o.sombrillas([(3, 4), (8, 4), (3, o.F - 4), (8, o.F - 4)], "brown")
    for c in o.lados:  # chimeneas
        u = o.q(c, o.F - 5)
        for v in (u, u + 1):
            for j in range(17, 21):
                c.pon(v, j, 1, "bricks")
            c.pon(v, 21, 1, "brick_wall")


def armeria(o):
    """Torreón: sillares abajo, entramado de madera en medio y, arriba, una planta que vuela sobre ménsulas, con almenas."""
    P = [("stone_bricks", 7), ("cracked_stone_bricks", 1), ("andesite", 1), ("mossy_stone_bricks", 1)]
    o.cascaron("white_concrete", canto="dark_oak_wood[axis=y]", bajo=P)
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "polished_andesite", "stone_bricks")
        for u in range(n):
            for j in (4, 5, 6, 7, 8):
                c.pon(u, j, 0, mezcla(o.rng, P))
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, "iron_bars", arco="stone_brick")
            o.ventana(c, a, b, 10, 11, hojas="dark_oak", alfeizar="dark_oak")
            o.ventana(c, a, b, 14, 15, hojas="dark_oak", alfeizar="dark_oak", tiestos=0.5)
        entramado(o, c, (9, 13), (10, 15))
        for u in (0, n - 1):  # estribos de las esquinas
            for j in range(5, 9):
                c.pon(u, j, -1, "stone_bricks" if j < 8 else esc("stone_brick", "south", "bottom"))
    for c in o.caras:
        n = c.largo
        pies = {-1, n, *(q for a, b in HUECOS[n] for q in (a - 1, b + 1))}
        for u in range(-1, n + 1):
            c.pon(u, 16, -1, esc("dark_oak") if u in pies else "air")
            c.pon(u, 17, -1, "dark_oak_wood[axis=x]")
            c.pon(u, 17, 0, "dark_oak_wood[axis=x]")
            for j in (18, 19, 20):
                c.pon(u, j, -1, "stripped_dark_oak_wood[axis=y]" if u in pies else "white_concrete")
            c.pon(u, 21, -1, "stone_bricks")
            almena = u in (-1, 0, n - 1, n) or (u - 3) % 4 < 2
            c.pon(u, 22, -1, "stone_bricks")
            c.pon(u, 23, -1, "stone_bricks" if almena else "air")
            if almena:
                c.pon(u, 24, -1, losa("stone_brick"))
        for a, b in HUECOS[n]:
            for u in (a, b):
                for j in (18, 19):
                    c.pon(u, j, -1, "glass_pane")
                    c.pon(u, j, 0, "air")
                    c.pon(u, j, 1, "glass_pane")
    for c in (o.f, o.t):  # estandartes
        for u in (1, 10):
            for j, b in ((15, "red_wool"), (14, "red_wool"), (13, "yellow_wool"), (12, "red_wool"), (11, esc("red_wool"))):
                c.pon(u, j, -1, b)
    for u in range(o.A):
        for k in range(o.F):
            o.f.pon(u, 21, k, "spruce_planks")
    o.escalera(True, "stone_bricks", "stone_bricks")
    for u, k in ((1, 1), (o.A - 2, 1), (1, o.F - 2), (o.A - 2, o.F - 2)):
        o.f.pon(u, 22, k, "stone_brick_wall")
        o.f.pon(u, 23, k, "lantern[hanging=false]")


def entramado(o, c, durmientes, alto, madera="dark_oak"):
    """Vigas a la vista: los durmientes en las hiladas dichas y pies derechos a los lados de cada ventana."""
    n = c.largo
    for u in range(n):
        for j in durmientes:
            c.pon(u, j, 0, f"{madera}_wood[axis=x]")
    for u in {0, n - 1, *(a - 1 for a, _ in HUECOS[n]), *(b + 1 for _, b in HUECOS[n])}:
        for j in range(alto[0], alto[1] + 1):
            if j not in durmientes:
                c.pon(u, j, 0, f"stripped_{madera}_wood[axis=y]")


def cine(o):
    """Cine de los años treinta: aletas verticales que suben por escalones hasta el centro, con bombillas."""
    o.cascaron("smooth_quartz", canto="smooth_quartz", bajo="red_nether_bricks")
    for c in o.caras:
        escaparates(o, c, "smooth_quartz", "red_nether_bricks")
    alto = (14, 15, 16, 18, 21, 23)
    for c in (o.f, o.t):
        for u in range(12):
            m = min(u, 11 - u)
            h = alto[m]
            for j in range(5, h + 1):
                for k in (0, 1) if j <= 13 or m > 2 else (0,):
                    c.pon(u, j, k, "smooth_quartz" if m in (0, 2, 4) else "red_concrete" if m < 5 else "smooth_quartz")
                if m in (0, 2, 4) and j > 7:
                    c.pon(u, j, -1, "smooth_quartz" if j < h else losa("smooth_quartz"))
            if m == 5:  # el eje, con luz
                for j in range(8, h):
                    c.pon(u, j, 0, "ochre_froglight[axis=y]" if (j - 8) % 4 < 3 else "gold_block")
                c.pon(u, h + 1, 0, losa("smooth_quartz"))
                c.pon(u, h + 1, 1, losa("smooth_quartz"))
            if m in (1, 3):
                for j in range(9, h, 3):
                    c.pon(u, j, 0, "ochre_froglight[axis=y]")
    for c in o.lados:
        n = c.largo
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 11, "light_gray_stained_glass_pane", alfeizar="smooth_quartz")
            for u in (a, b):
                for k in (0, 1):
                    c.pon(u, 9, k, "red_concrete")
        for u in range(n):
            c.pon(u, 12, 0, "red_concrete")
            c.pon(u, 13, -1, esc("smooth_quartz"))
            c.pon(u, 14, 0, "smooth_quartz")
            c.pon(u, 15, 0, losa("smooth_quartz"))
    o.azotea()
    o.escalera(True)
    for u, k in ((3, o.F - 4), (8, o.F - 4)):
        for v in (u, u + 1):
            o.f.pon(v, 14, k, esc("red_concrete", "south", "bottom"))


def hotel(o):
    """Gran hotel: balcones con toldo, pilastras de madera, hiedra en las esquinas y piscina en la azotea, entre cuatro templetes de cobre."""
    o.cascaron("white_concrete", canto="smooth_quartz", bajo="quartz_bricks")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "quartz_bricks", "smooth_quartz")
        for u in range(n):
            for j in (5, 6, 7, 8):
                c.pon(u, j, 0, "quartz_bricks")
        H = HUECOS[n]
        for i, (a, b) in enumerate(H):
            o.ventana(c, a, b, 7, 8, arco="smooth_quartz")
            centro = n in (12, 13, 14) and i == 1
            for p in range(2, 8):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, peto=None if centro else "smooth_quartz")
                if centro:
                    o.balcon(c, a - 1, b + 1, j, verde=0.35)
                else:
                    for u in (a, b):
                        c.pon(u, j + 3, -1, esc("blue_wool", "south", "bottom"))
                        if o.rng.random() < 0.7:
                            c.pon(u, j + 2, 0, o.rng.choice(TIESTOS))
            if centro:
                for u in (a - 1, b + 1):
                    for j in range(10, 33):
                        if c.ver(u, j, 0) != "smooth_quartz":
                            c.pon(u, j, 0, "stripped_oak_wood[axis=y]")
    o.cornisa(9, "smooth_quartz")
    o.cornisa(29, "smooth_quartz")
    for c in o.caras:  # los balcones del centro cruzan las cornisas
        if c.largo in (12, 14):
            a, b = HUECOS[c.largo][1]
            for j in (9, 29):
                for u in range(a - 1, b + 2):
                    c.pon(u, j, -1, losa("smooth_quartz", "top"))
    for c in o.caras:
        o.enreda(c, 0.5, 9, 31, 1.7)
        o.enreda(c, c.largo - 1.5, 5 if c in o.lados else 9, 24, 1.5)
    o.cornisa(33, "smooth_quartz")
    o.azotea(baranda="light_gray_stained_glass_pane", verde=0.35)
    o.escalera(True)
    for u in (0, o.A - 3):
        for k in (0, o.F - 3):
            templete(o, u, k, 33)
    for u in range(3, o.A - 3):  # la piscina, asomada a la calle
        for k in range(0, 4):
            if k == 0 or u in (3, o.A - 4):
                o.f.pon(u, 34, k, "light_blue_stained_glass" if k == 0 else "smooth_quartz")
                if k == 0:
                    o.f.pon(u, 35, k, "glass_pane")
            else:
                o.f.pon(u, 34, k, "water")
                o.f.pon(u, 33, k, "sea_lantern" if (u + k) % 3 == 0 else "light_blue_concrete")
    for u in range(3, o.A - 3):  # el bordillo de dentro: sin él, el agua se sale por la azotea
        o.f.pon(u, 34, 4, "smooth_quartz" if u in (3, o.A - 4) else losa("smooth_quartz", "bottom"))
    o.sombrillas([(3, o.F - 2), (8, o.F - 2)], "blue")


def templete(o, u0, k0, j, teja="waxed_oxidized_cut_copper", poste="smooth_quartz"):
    """Quiosco de 3 x 3 con cuatro postes y tejado de cobre en punta."""
    M = o.f
    for u in range(3):
        for k in range(3):
            esquina = u != 1 and k != 1
            for i in (1, 2, 3):
                M.pon(u0 + u, j + i, k0 + k, poste if esquina else "air")
            M.pon(u0 + u, j + 4, k0 + k, poste)
            if u != 1 or k != 1:
                mira = "east" if u == 0 else "west" if u == 2 else "south" if k == 0 else "north"
                M.pon(u0 + u, j + 5, k0 + k, esc(teja, mira, "bottom"))
            else:
                for i in (5, 6):
                    M.pon(u0 + u, j + i, k0 + k, teja)
                M.pon(u0 + u, j + 7, k0 + k, "lightning_rod[facing=up]")
                M.pon(u0 + u, j + 3, k0 + k, "lantern[hanging=true]")


def taller(o):
    """Nave de ladrillo: ventanales de acero, tejado en dientes de sierra, chimenea y la viga con la que se suben los motores."""
    o.cascaron("bricks", canto="gray_concrete", bajo="bricks")
    GRANDES = {12: ((1, 4), (7, 10)), 14: ((1, 5), (8, 12))}
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "bricks", "polished_blackstone_bricks")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, "light_gray_stained_glass_pane")
        for a, b in GRANDES[n]:
            for p in (2, 3):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, "light_gray_stained_glass")
                for u in range(a, b + 1):
                    for i in (1, 2, 3):
                        if (u - a) % 2 == 0 or i == 2:
                            c.pon(u, j + i, 0, "iron_bars")
        for u in (0, *((5, 6) if n == 12 else (6, 7)), n - 1):  # pilastras
            for j in range(8, 18):
                c.pon(u, j, -1, "bricks" if j < 17 else losa("brick"))
    for t in range(3):  # cada diente: cristal a un lado y pizarra que baja hacia el otro
        for k in range(o.F):
            tapa = k in (0, o.F - 1)
            for i in range(4):
                u, h = t * 4 + i, 4 - i
                for j in range(1, h + 1):
                    if i == 0:
                        b = "bricks" if tapa or j == 1 else "gray_concrete" if j == 4 else "light_gray_stained_glass"
                    else:
                        b = esc("deepslate_tile", "west", "bottom") if j == h else "bricks" if tapa else "deepslate_tiles"
                    o.f.pon(u, 17 + j, k, b)
    o.cornisa(17, "gray_concrete", caras=o.lados)
    o.escalera(False, "smooth_stone")
    c = o.otro  # la chimenea, en el lado de dentro
    u = o.q(c, o.F - 4)
    for j in range(18, 29):
        for v in (u, u + 1):
            for k in (1, 2):
                c.pon(v, j, k, "bricks" if j % 5 != 2 else "polished_andesite")
    for v in (u, u + 1):
        for k in (1, 2):
            c.pon(v, 29, k, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]" if (v, k) == (u, 1) else "brick_wall")
    for k in range(-3, 2):  # la viga, en el eje de la fachada
        for u in (5, 6):
            o.f.pon(u, 18, k, "stripped_spruce_wood[axis=z]")
    for u in (5, 6):
        o.f.pon(u, 17, -1, "bricks")
    for j in (17, 16, 15):
        o.f.pon(5, j, -3, "iron_chain[axis=y]")
    o.f.pon(5, 14, -3, "barrel[facing=up,open=false]")


def tendido(o, j, teja=TEJA, vuelo=1, lleno=None, hasta=99, caja=None):
    """Tejado a cuatro aguas tendido, como los de teja árabe: sube medio bloque por cada bloque. `caja`: (u0, k0, u1, k1), si no cubre toda la planta. Devuelve la altura del último bloque."""
    u0, k0, u1, k1 = caja or (0, 0, o.A - 1, o.F - 1)
    lleno, alto = lleno or bloque(teja), j
    for u in range(u0 - vuelo, u1 + vuelo + 1):
        for k in range(k0 - vuelo, k1 + vuelo + 1):
            m = min(u - u0, u1 - u, k - k0, k1 - k) + vuelo
            m = min(m, hasta)
            for i in range(m // 2):
                o.f.pon(u, j + i, k, lleno)
            o.f.pon(u, j + m // 2, k, lleno if m % 2 else losa(teja))
            alto = max(alto, j + m // 2)
    return alto


def pizza(o):
    """Palacete italiano: enlucido cálido, contraventanas verdes, una galería de arcos arriba y tejado de teja con su torrecilla."""
    o.cascaron("white_terracotta", canto="smooth_sandstone", bajo="bricks")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "bricks", "bricks", dintel="smooth_sandstone")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, arco="smooth_sandstone")
            o.ventana(c, a, b, 10, 12, hojas="waxed_oxidized_copper", dintel=losa("smooth_sandstone"))
            if n % 2 == 0 and a == 5:
                o.balcon(c, a - 1, b + 1, 9, "smooth_sandstone", mensula="smooth_sandstone", verde=0.3)
            else:
                for u in (a, b):
                    c.pon(u, 9, -1, losa("smooth_sandstone", "top"))
                    c.pon(u, 10, -1, o.rng.choice(TIESTOS))
            o.ventana(c, a, b, 14, 16, arco="smooth_sandstone", peto="sandstone_wall")
        for u in range(n):
            if c.ver(u, 15, 0) == "white_terracotta":
                for j in (14, 15, 16):
                    c.pon(u, j, 0, "smooth_sandstone")
    o.esquinas(5, 12, "smooth_sandstone", 2, dientes=1)
    o.cornisa(13, "smooth_sandstone")
    o.cornisa(17, "smooth_sandstone")
    o.escalera(False, "smooth_quartz")
    tendido(o, 18)
    a = o.A // 2
    for u in range(a - 2, a + 2):  # la torrecilla
        for k in range(o.F // 2 - 2, o.F // 2 + 2):
            canto = u in (a - 2, a + 1), k in (o.F // 2 - 2, o.F // 2 + 1)
            for j in range(19, 26):
                o.f.pon(u, j, k, "smooth_sandstone" if all(canto) or j in (21, 25) and any(canto) else "white_terracotta" if j < 21 else "air")
    for j in (22,):
        for t in (a - 1, a):
            for u, k in ((t, o.F // 2 - 2), (t, o.F // 2 + 1)):
                o.f.pon(u, j, k, "sandstone_wall")
        for t in (o.F // 2 - 1, o.F // 2):
            for u, k in ((a - 2, t), (a + 1, t)):
                o.f.pon(u, j, k, "sandstone_wall")
    o.f.pon(a - 1, 24, o.F // 2, "bell[attachment=ceiling,facing=north,powered=false]")
    tendido(o, 26, caja=(a - 2, o.F // 2 - 2, a + 1, o.F // 2 + 1))
    c = o.otro
    u = o.q(c, o.F - 4)
    for j in range(18, 23):  # el horno
        c.pon(u, j, 2, "bricks")
        c.pon(u + 1, j, 2, "bricks")
    c.pon(u, 23, 2, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    c.pon(u + 1, 23, 2, losa("brick"))


def musicalvos(o):
    """La fachada es un órgano: caja de madera, teclado, tres torres de tubos blancos y ventanas altas entre ellas."""
    o.cascaron("white_concrete", canto="white_concrete", bajo="dark_oak_wood[axis=y]")
    tecla = lambda u: "black_concrete" if (u - 1) % 7 in (1, 2, 4, 5, 6) and u % 2 else "smooth_quartz"
    TUBO = {0: 19, 1: 22, 4: 26, 5: 29}  # hasta dónde llega cada tubo, contando desde la esquina
    for c in o.caras:
        escaparates(o, c, "dark_oak_wood[axis=y]", "cyan_terracotta")
    for c in (o.f, o.t):
        for u in range(12):
            m = min(u, 11 - u)
            alto = TUBO.get(m, 24)
            for j in range(5, max(25, alto - 1) + 1):
                for k in (0, 1) if j < 26 else (0,):
                    c.pon(u, j, k, "stripped_spruce_wood[axis=y]" if k == 0 else "dark_oak_planks")
            c.pon(u, 8, -1, "dark_oak_planks")
            c.pon(u, 8, 0, "dark_oak_planks")
            if m in TUBO:
                for j in range(9, alto + 1):
                    c.pon(u, j, -1, "sandstone_wall")
                    o.L.solos.add(c.abs(u, j, -1))
                c.pon(u, 11, -1, "waxed_cut_copper")
        for a, b in ((2, 3), (8, 9)):
            o.ventana(c, a, b, 10, 15, arco="dark_oak")
            o.ventana(c, a, b, 18, 23, arco="dark_oak")
            for u in (a, b):
                for j in (13, 21):
                    c.pon(u, j, 0, "dark_oak_planks")
                    c.pon(u, j, 1, "dark_oak_planks")
                c.pon(u, 16, -1, esc("dark_oak"))
                c.pon(u, 17, -1, "dark_oak_planks")
                c.pon(u, 18, -1, o.rng.choice(TIESTOS))
                c.pon(u, 25, -1, esc("dark_oak"))
        for u in range(1, 11):  # el teclado, encima del rótulo
            c.pon(u, 8, -1, tecla(u))
            c.pon(u, 7, -1, esc("dark_oak"))
    for c in o.lados:
        n = c.largo
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            for p in range(2, 6):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, alfeizar="dark_oak", tiestos=0.35)
            for u in (a - 1, b + 1):
                for j in range(9, 25):
                    c.pon(u, j, 0, "stripped_dark_oak_wood[axis=y]")
        for u in range(n):  # y otro, de lado a lado, en el peto
            c.pon(u, 26, 0, "smooth_quartz")
            c.pon(u, 27, 0, tecla(u + 1))
    o.cornisa(9, "dark_oak", caras=o.lados)
    o.cornisa(25, "dark_oak", caras=o.lados)
    for u in range(1, o.A - 1):
        for k in range(1, o.F - 1):
            o.f.pon(u, 25, k, "spruce_planks")
    o.escalera(True)
    o.sombrillas([(3, 3), (8, 3), (3, o.F - 3), (8, o.F - 3)], "cyan")


def bazar(o):
    """Zoco: portada con un gran arco, celosías de madera, frisos de azulejo, almenas en escalera y toldos en la azotea."""
    o.cascaron("white_concrete", canto="smooth_sandstone", bajo="cut_sandstone")
    AZUL = lambda u: ("light_blue_glazed_terracotta", "blue_glazed_terracotta")[u % 2] + "[facing=north]"
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "cut_sandstone", "blue_terracotta")
        for u in range(n):
            c.pon(u, 9, 0, AZUL(u))
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, arco="smooth_sandstone")
            for j in (10, 14):
                o.ventana(c, a, b, j, j + 2, arco="smooth_sandstone", dintel=losa("smooth_sandstone"))
                for u in (a, b):
                    c.pon(u, j, 0, "dark_oak_fence")
        for u in range(n):
            m = min(u, n - 1 - u)
            c.pon(u, 18, 0, "white_concrete")
            if m % 4 != 3:
                c.pon(u, 19, 0, "white_concrete" if m % 4 == 1 else esc("white_concrete", "east" if (m % 4 == 0) == (u < n / 2) else "west", "bottom"))
            if m % 4 == 1:
                c.pon(u, 20, 0, losa("white_concrete"))
    o.cornisa(17, "smooth_sandstone")
    for c in (o.f, o.t):  # la portada
        for u in range(2, 10):
            m = min(u, 11 - u)
            for j in range(7, 23):
                for k in (-1, 0, 1):
                    if k == 1 and j > 17:
                        continue
                    c.pon(u, j, k, AZUL(u + j) if k == -1 and (m == 2 or j == 21) else "cut_sandstone" if j == 22 else "white_concrete" if k < 1 else "dark_oak_planks")
            c.pon(u, 23, 0, losa("smooth_sandstone") if m % 2 == 0 else "smooth_sandstone")
        for j in range(8, 18):
            for u in range(4, 8):
                m = min(u, 11 - u)
                for k in (-1, 0):
                    mira = "west" if u < 6 else "east"
                    c.pon(u, j, k, esc("smooth_sandstone", mira) if (j, m) in ((16, 4), (17, 5)) else "white_concrete" if (j, m) == (17, 4) else "air")
                c.pon(u, j, 1, "dark_oak_planks" if j in (9, 13, 17) else "glass_pane")
            for u in (3, 8):
                c.pon(u, j, -1, "smooth_sandstone")
        for u in range(4, 8):  # el mirador de celosía, dentro del arco
            c.pon(u, 8, -1, AZUL(u))
            c.pon(u, 8, 0, AZUL(u))
            c.pon(u, 9, 0, "dark_oak_planks")
            c.pon(u, 10, 0, "dark_oak_fence")
            c.pon(u, 13, 0, "dark_oak_planks")
            c.pon(u, 14, 0, "dark_oak_fence")
        c.pon(5, 19, -1, "gold_block")
        c.pon(6, 19, -1, "gold_block")
        for u in (4, 7):
            c.pon(u, 19, -1, AZUL(0))
    for u in range(1, o.A - 1):
        for k in range(1, o.F - 1):
            o.f.pon(u, 17, k, "spruce_planks")
    o.escalera(True, "smooth_quartz", "smooth_sandstone")
    for (u0, u1, k0, k1), col in (((1, 3, 3, 6), ("purple", "white")), ((8, 10, 3, 6), ("orange", "white")), ((8, 10, 9, 12), ("cyan", "white")), ((1, 3, 9, 12), ("red", "white"))):
        for u in (u0, u1):
            for k in (k0, k1):
                for j in (18, 19, 20):
                    o.f.pon(u, j, k, "dark_oak_fence")
        for u in range(u0, u1 + 1):
            for k in range(k0, k1 + 1):
                o.f.pon(u, 21, k, losa(f"{col[k % 2]}_wool"))
        for k in range(k0 + 1, k1):
            o.f.pon(u0 if u0 < 5 else u1, 18, k, f"{col[0]}_wool_slab[type=bottom]")


def banco(o):
    """Banco: un templo de columnas y frontón y, detrás, la torre de oficinas con su cúpula dorada."""
    o.cascaron("smooth_quartz", canto="quartz_bricks", bajo="polished_andesite")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "polished_andesite", "polished_diorite")
        for u in range(n):
            for j in (5, 6, 7, 8):
                c.pon(u, j, 0, "quartz_bricks")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            o.ventana(c, a, b, 10, 15, dintel=None)
            for u in (a, b):
                for k in (0, 1):
                    c.pon(u, 13, k, "polished_diorite")
            for p in (5, 6, 7):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, peto="iron_bars")
        pies = sorted({0, n - 1, *(a - 1 for a, _ in HUECOS[n]), *(b + 1 for _, b in HUECOS[n])})
        for u in pies:  # el orden gigante
            c.pon(u, 8, -1, "smooth_quartz")
            for j in range(9, 16):
                c.pon(u, j, -1, "quartz_pillar[axis=y]")
            c.pon(u, 16, -1, "chiseled_quartz_block")
            for j in range(21, 33):  # y las pilastras de la torre
                c.pon(u, j, 0, "quartz_pillar[axis=y]")
    o.anillo(17, "smooth_quartz")
    o.anillo(18, losa("smooth_quartz"))
    o.cornisa(33, "smooth_quartz")
    for c in (o.f, o.t):  # el frontón
        for u in range(-1, 13):
            m = min(u, 11 - u) + 1
            for j in range(18, 18 + m // 2 + 1):
                arriba = j == 18 + m // 2
                c.pon(u, j, -1, (losa("smooth_quartz") if m % 2 == 0 else "smooth_quartz") if arriba else "quartz_bricks")
        for u, j in ((5, 18), (6, 18), (5, 19), (6, 19)):
            c.pon(u, j, -1, "gold_block")
        for u in (2, 3, 5, 6, 8, 9):  # las ventanas que tapa
            for j in (18, 19, 20):
                for k in (0, 1):
                    c.pon(u, j, k, "quartz_bricks")
    for c in o.lados:
        for a, b in HUECOS[c.largo]:
            o.ventana(c, a, b, 18, 20)
    o.escalera(False, "smooth_stone")
    cu, ck = (o.A - 1) / 2, (o.F - 1) / 2
    for u in range(o.A):
        for k in range(o.F):
            capa = min(u, k, o.A - 1 - u, o.F - 1 - k)
            r = math.hypot(u - cu, k - ck)
            if capa == 0:
                o.f.pon(u, 34, k, "smooth_quartz" if (u + k) % 3 == 0 or min(u, o.A - 1 - u) + min(k, o.F - 1 - k) == 0 else "diorite_wall")
                o.f.pon(u, 35, k, losa("smooth_quartz"))
            if r < 4.6:
                for j in range(34, 38):  # el tambor
                    o.f.pon(u, j, k, ("quartz_pillar[axis=y]" if (u + k) % 2 or j == 37 else "light_gray_stained_glass") if r >= 3.6 else "ochre_froglight[axis=y]" if j < 37 else "smooth_quartz")
                for j in range(38, 44):
                    d = math.sqrt(r * r + ((j - 37.5) * 0.95) ** 2)
                    if d < 4.6:
                        o.f.pon(u, j, k, "gold_block")
    for u in (o.A // 2 - 1, o.A // 2):
        for k in (o.F // 2 - 1, o.F // 2):
            o.f.pon(u, 42, k, "smooth_quartz")
            o.f.pon(u, 43, k, losa("smooth_quartz"))
    o.f.pon(o.A // 2, 43, o.F // 2, "smooth_quartz")
    for j in (44, 45):
        o.f.pon(o.A // 2, j, o.F // 2, "lightning_rod[facing=up]" if j == 45 else "iron_bars")


def bar(o):
    """Taberna: bajo verde, plantas de entramado que van volando una sobre otra y un tejado muy empinado."""
    o.cascaron("white_concrete", canto="dark_oak_wood[axis=x]", bajo="stone_bricks")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "dark_oak_wood[axis=y]", "green_terracotta")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            o.ventana(c, a, b, 10, 12, hojas="dark_oak", alfeizar="dark_oak", tiestos=0.6)
        entramado(o, c, (5, 9), (6, 12))
    # Desde la tercera planta, un bloque hacia fuera.
    for c in o.caras:
        n = c.largo
        pies = {-1, n, *(q for a, b in HUECOS[n] for q in (a - 1, b + 1))}
        for u in range(-1, n + 1):
            c.pon(u, 12, -1, esc("dark_oak") if u in pies else c.ver(u, 12, -1))
            for j in range(13, 21):
                durm = j in (13, 17)
                c.pon(u, j, -1, "dark_oak_wood[axis=x]" if durm else "stripped_dark_oak_wood[axis=y]" if u in pies else "white_concrete")
        for a, b in HUECOS[n]:
            for j in (14, 15, 18, 19):
                for u in (a, b):
                    c.pon(u, j, -1, "glass_pane")
                    c.pon(u, j, 0, "air")
                    c.pon(u, j, 1, "air")
        for u in (0, 1, n - 2, n - 1):  # riostras en aspa junto a las esquinas
            for j0 in (14, 18):
                v = u if u < 2 else n - 1 - u
                c.pon(u, j0 + v, -1, esc("dark_oak", "west" if u < 2 else "east", "bottom"))
    def hastial(v, h):
        x = abs(v - 5.5)
        return "stripped_dark_oak_wood[axis=y]" if x < 1 and h > 4 or h == 4 or x == 2.5 else "white_concrete"
    o.escalera(False, "smooth_stone")
    j = o.dos_aguas(21, "deepslate_tile", hastial, vuelo=2, alero="dark_oak")
    for c, k in ((o.f, 0), (o.t, 0)):
        for u in (4, 5, 6, 7):  # la ventana de la buhardilla
            for i in (22, 23):
                if u in (5, 6):
                    c.pon(u, i, 0, "glass_pane")
                    c.pon(u, i, 1, "air")
        for u in range(-1, 13):
            if c.ver(u, 21, -1) == "air":
                c.pon(u, 21, -1, "dark_oak_wood[axis=x]")
    c = o.otro
    u = o.q(c, 4)
    for i in range(21, 31):
        for v in (u, u + 1):
            c.pon(v, i, 1, "bricks")
            c.pon(v, i, 2, "bricks")
    for v in (u, u + 1):
        c.pon(v, 31, 1, "brick_wall")
        c.pon(v, 31, 2, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]" if v == u else "brick_wall")
    for c in o.caras:
        o.enreda(c, 0.5, 5, 12, 1.4)
    o.enreda(o.f, 11, 8, 19, 1.2, k=-2)


def libreria(o):
    """Biblioteca: ventanales de arco de dos plantas entre contrafuertes, frisos de libros y un tejado empinado de cobre."""
    o.cascaron("white_concrete", canto="spruce_planks", bajo="spruce_wood[axis=y]")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "spruce_wood[axis=y]", "spruce_planks")
        for u in range(n):
            for j in (5, 6, 7):
                c.pon(u, j, 0, "white_concrete")
            c.pon(u, 8, 0, "bookshelf")
            c.pon(u, 17, 0, "bookshelf")
            c.pon(u, 7, 0, "spruce_planks")
            for j in (9, 16, 18):
                c.pon(u, j, 0, "smooth_quartz")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 10, 15, arco="smooth_quartz", alfeizar="smooth_quartz", tiestos=0.3)
            o.ventana(c, a, b, 19, 20)
            for u in range(a, b + 1):
                c.pon(u, 13, 0, "spruce_trapdoor[facing=north,half=top,open=false]")
                c.pon(u, 13, 1, "spruce_planks")
        for u in {0, n - 1, *(a - 1 for a, _ in HUECOS[n]), *(b + 1 for _, b in HUECOS[n])}:  # contrafuertes
            for j in range(8, 17):
                c.pon(u, j, -1, "smooth_quartz" if j < 13 else "smooth_quartz" if j < 16 else esc("smooth_quartz", "south", "bottom"))
    o.cornisa(21, "spruce")
    o.escalera(False, "smooth_quartz")

    def hastial(v, h):
        r = math.hypot(v - 6, h - 3)
        return "light_blue_stained_glass" if r < 1.1 else "smooth_quartz" if r < 2.3 else "bookshelf" if h == 0 else "white_concrete"
    j = o.dos_aguas(22, COBRE, hastial, vuelo=1, alero=COBRE, lleno=COBRE)
    for k in (-1, o.F):
        o.f.pon(6, 29, k, "lightning_rod[facing=up]")
    for c in o.lados:  # buhardillas
        n = c.largo
        for a in (3, n - 5):
            for u in (a, a + 1):
                for h in (23, 24):
                    c.pon(u, h, 0, "glass_pane")
                c.pon(u, 25, 0, losa(COBRE))
                c.pon(u, 25, 1, COBRE)
            for u in (a - 1, a + 2):
                for h in (23, 24):
                    c.pon(u, h, 0, "smooth_quartz")
                    c.pon(u, h, 1, "smooth_quartz")
                c.pon(u, 25, 0, esc(COBRE, "east" if u < a else "west", "bottom"))


def peluqueria(o):
    """Barbería de los cincuenta, cerrada: azulejo blanco y celeste, dos postes gigantes en las esquinas y tablones en las ventanas."""
    o.cascaron("white_concrete", canto="light_blue_concrete", bajo="quartz_bricks")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "quartz_bricks", "light_blue_concrete")
        for u in range(n):
            for j in range(5, 21):
                if j in (5, 9, 13, 17):
                    c.pon(u, j, 0, "light_blue_concrete")
                elif j < 9:
                    c.pon(u, j, 0, "quartz_bricks")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            for p in (2, 3, 4):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, "light_gray_stained_glass_pane", alfeizar="smooth_quartz")
                if p == 2 or o.rng.random() < 0.3:  # tapiada con tablones
                    for i, tipo in ((1, "top"), (2, "bottom"), (3, "bottom" if p == 2 else "top")):
                        for u in (a, b):
                            if o.rng.random() < 0.85:
                                c.pon(u, j + i, 0, losa("spruce", tipo))
    o.cornisa(21, "smooth_quartz")
    ANILLO = [(-1, -1), (0, -1), (1, -1), (1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0)]
    for c in (o.f, o.t):
        for cu in (0, c.largo - 1):  # el poste: una espiral roja, blanca y azul entre dos remates
            for i, (du, dk) in enumerate(ANILLO):
                u, k = cu + du, dk
                m = "south" if dk < 0 else "north" if dk > 0 else "east" if du < 0 else "west"
                c.pon(u, 7, k, esc("smooth_quartz", m))
                c.pon(u, 8, k, "smooth_quartz")
                for j in range(9, 20):
                    c.pon(u, j, k, ("red_concrete", "white_concrete", "blue_concrete", "white_concrete")[((j + i) // 2) % 4])
                c.pon(u, 20, k, "smooth_quartz")
                c.pon(u, 21, k, esc("smooth_quartz", m, "bottom"))
            for j in (21, 22):
                c.pon(cu, j, 0, "ochre_froglight[axis=y]" if j == 22 else "smooth_quartz")
            c.pon(cu, 23, 0, losa("smooth_quartz"))
    for c in (o.f, o.t):  # el remate
        for u in range(3, 9):
            c.pon(u, 22, 0, "smooth_quartz")
            c.pon(u, 23, 0, "light_blue_concrete")
            c.pon(u, 24, 0, losa("smooth_quartz"))
    o.azotea(baranda="iron_bars")
    o.escalera(True)
    for u, k in ((2, 3), (9, 3), (2, 11), (9, 12)):
        o.f.pon(u, 22, k, o.rng.choice(["cobweb", "potted_dead_bush", "barrel[facing=up,open=false]"]))


def sushi(o):
    """Ryokan: celosías de papel, aleros de pizarra en cada planta y un tejado de dos aguas sobre cuatro, con farolillos."""
    o.cascaron("white_concrete", canto="dark_oak_wood[axis=x]", bajo="dark_oak_wood[axis=y]")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "dark_oak_wood[axis=y]", "stripped_bamboo_block[axis=y]")
        for u in range(n):
            for j in (5, 6, 7, 8):
                c.pon(u, j, 0, "white_concrete")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            for p in (2, 3, 4):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, "white_stained_glass")
                for u in range(a, b + 1):
                    c.pon(u, j + 1, 0, "stripped_bamboo_block[axis=y]" if p != 3 else "mangrove_fence")
                    c.pon(u, j + 2, 0, "dark_oak_fence")
                    c.pon(u, j + 3, 0, "dark_oak_fence")
        entramado(o, c, (9, 13, 17), (6, 20))
        if c in (o.f, o.t):  # el mirador rojo de la segunda planta
            for u in range(3, 9):
                c.pon(u, 13, -1, "stripped_mangrove_wood[axis=x]")
                c.pon(u, 14, -1, "mangrove_fence")
            for u in (3, 8):
                c.pon(u, 12, -1, esc("mangrove"))

    def alero(j, vuelos, mat="deepslate_tile"):
        """Falda de tejas con las puntas levantadas."""
        for c in o.caras:
            n, v = c.largo, vuelos[0 if c in (o.f, o.t) else 1]
            for u in range(-vuelos[1] if c in (o.f, o.t) else -vuelos[0], n + (vuelos[1] if c in (o.f, o.t) else vuelos[0])):
                for k in range(1, v + 1):
                    if k == v:
                        c.pon(u, j, -k, losa(mat, "top"))
                    else:
                        c.pon(u, j, -k, esc(mat, "south", "bottom"))
        for c, (a, b) in ((o.f, vuelos), (o.t, vuelos)):
            for u, m in ((-b, "east"), (c.largo - 1 + b, "west")):
                c.pon(u, j + 1, -a, losa(mat))
    alero(9, (2, 1))
    alero(17, (2, 1))
    for c in o.caras:  # pegada al muro, la parte alta de la falda
        for u in range(c.largo):
            for j in (10, 18):
                if c.libre(u, j, -1):
                    c.pon(u, j, -1, losa("deepslate_tile"))
    o.escalera(False, "smooth_quartz")
    j = o.cuatro_aguas(21, "deepslate_tile", vuelo=1, hasta=3, lleno="dark_oak_planks")
    for c in (o.f, o.t):
        for u in range(-1, 13):
            c.pon(u, 21, -2, losa("deepslate_tile", "top"))
        for u in (-1, 12):
            c.pon(u, 22, -2, losa("deepslate_tile"))
    # Arriba, el remate a dos aguas.
    for n in range(5):
        for k in range(1, o.F - 1):
            for u, m in ((1 + n, "east"), (10 - n, "west")):
                o.f.pon(u, 24 + n, k, esc("deepslate_tile", m, "bottom"))
            for u in range(2 + n, 10 - n):
                o.f.pon(u, 24 + n, k, "white_concrete" if k in (2, o.F - 3) else "air" if k in (1, o.F - 2) else "dark_oak_planks")
    for k in range(1, o.F - 1):
        for u in (5, 6):
            o.f.pon(u, 29, k, losa("deepslate_tile"))
    for k in (1, o.F - 2):
        for u in (5, 6):
            o.f.pon(u, 29, k, "deepslate_tiles")
            o.f.pon(u, 30, k, losa("waxed_cut_copper"))
    for c in (o.f, o.t):
        for u in (-1, 12):
            for j in (8, 16):
                c.pon(u, j, -2, "lantern[hanging=true]")
        for u, h in ((5, 25), (6, 25)):
            c.pon(u, h, 2, "dark_oak_planks")


def escuela(o):
    """Escuela de ladrillo con ventanas altas, tejado de pizarra y un campanario en el eje."""
    o.cascaron("bricks", canto="bricks", bajo="bricks")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "bricks", "smooth_quartz")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, arco="brick")
            o.ventana(c, a, b, 10, 12, alfeizar="smooth_quartz", dintel=losa("smooth_quartz"), tiestos=0.4, arco="brick")
        for u in range(n):
            c.pon(u, 5, 0, "smooth_quartz")
    o.esquinas(1, 12, "smooth_quartz", 1)
    o.cornisa(13, "smooth_quartz")
    o.anillo(13, "smooth_quartz", 0)
    o.escalera(False, "smooth_quartz")
    o.cuatro_aguas(14, "deepslate_tile", vuelo=1, hasta=6, lleno="deepslate_tiles")
    for c, alto in ((o.f, 22), (o.t, 17)):  # el campanario, delante; detrás, un hastial
        for u in range(4, 8):
            for j in range(8, alto + 1):
                for k in range(-1, 3):
                    if j < 14 and k > -1:
                        continue
                    canto = u in (4, 7) and k in (-1, 2)
                    c.pon(u, j, k, "smooth_quartz" if canto or j in (8, 13, 18, 22) else "bricks")
        for u in (5, 6):
            for j in (10, 11, 12):
                c.pon(u, j, -1, "glass_pane" if j < 12 else esc("brick", "west" if u == 5 else "east"))
                c.pon(u, j, 0, "air")
                c.pon(u, j, 1, "air")
            for j in (15, 16):
                c.pon(u, j, -1, "light_blue_stained_glass")
    c = o.f
    for j in (19, 20, 21):  # donde cuelga la campana
        for u in range(4, 8):
            for k in range(-1, 3):
                if not (u in (4, 7) and k in (-1, 2)):
                    c.pon(u, j, k, "iron_bars" if j == 19 and (u in (4, 7) or k in (-1, 2)) else "air")
    c.pon(5, 21, 0, "bell[attachment=ceiling,facing=north,powered=false]")
    for n in range(4):  # la aguja, que sube de dos en dos
        for u in range(3 + n, 9 - n):
            for k in range(-2 + n, 4 - n):
                m = next((q for v, q in ((u == 3 + n, "east"), (u == 8 - n, "west"), (k == -2 + n, "south"), (k == 3 - n, "north")) if v), None)
                if n < 3:
                    j = 23 + (0 if n == 0 else 2 * n - 1)
                    if n:
                        c.pon(u, j, k, "deepslate_tiles")
                        j += 1
                    c.pon(u, j, k, esc("deepslate_tile", m, "bottom") if m else "deepslate_tiles")
    c.pon(5, 28, 0, "lightning_rod[facing=up]")
    c = o.t
    for n in range(3):
        for k in range(-2, 4):
            for u, m in ((3 + n, "east"), (8 - n, "west")):
                c.pon(u, 18 + n, k, esc("deepslate_tile", m, "bottom"))
            for u in range(4 + n, 8 - n):
                c.pon(u, 18 + n, k, "deepslate_tiles" if k > -1 else "bricks" if k == -1 else "air")


def inc(o):
    """La sede de Calvos Inc.: una torre de costillas blancas, esquinas de cristal y petos de madera, con dos jardines colgantes de doble altura."""
    o.cascaron("light_blue_stained_glass", canto="smooth_quartz", bajo="light_gray_concrete")
    PIES = {12: (1, 4, 7, 10), 14: (1, 5, 8, 12)}
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "smooth_quartz", "smooth_quartz")
        for u in range(n):
            for j in (5, 6, 7, 8):
                c.pon(u, j, 0, "stripped_oak_wood[axis=y]")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
        for j in range(9, 50):
            forj, peto = (j - 1) % 4 == 0, (j - 1) % 4 == 1
            for u in range(n):
                esquina = u in (0, n - 1)
                c.pon(u, j, 0, "smooth_quartz" if forj or u in PIES[n] else "stripped_oak_wood[axis=x]" if peto and not esquina else "light_blue_stained_glass")
                c.pon(u, j, 1, "smooth_quartz" if forj or u in PIES[n] else "stripped_oak_wood[axis=x]" if peto and not esquina else "air")
            for u in PIES[n]:  # las costillas
                c.pon(u, j, -1, "smooth_quartz")
        for p in range(2, 12):  # jardineras delante de los petos
            j = o.alt(p)
            for a, b in zip(PIES[n], PIES[n][1:]):
                if o.rng.random() < 0.55:
                    for u in range(a + 1, b):
                        c.pon(u, j, -1, losa("smooth_quartz", "top"))
                        c.pon(u, j + 1, -1, mezcla(o.rng, HIEDRA) if o.rng.random() < 0.8 else o.rng.choice(TIESTOS))
    for c in (o.f, o.t):  # los jardines: dos plantas abiertas en el centro de la fachada
        for p in (4, 8):
            j0 = o.alt(p)
            for u in range(0, 12):
                for j in range(j0 + 1, j0 + 8):
                    for k in (-1, 0, 1):
                        c.pon(u, j, k, "air")
                    if 1 < u < 10:
                        c.pon(u, j, 2, "stripped_oak_wood[axis=y]" if u in (4, 7) else "smooth_quartz" if j == j0 + 4 else "light_blue_stained_glass")
                    elif u in (1, 10):
                        for k in (0, 1):
                            c.pon(u, j, k, "smooth_quartz")
                c.pon(u, j0, -1, "smooth_quartz")
                c.pon(u, j0, 0, "smooth_quartz")
                c.pon(u, j0 + 1, -1, mezcla(o.rng, HIEDRA) if o.rng.random() < 0.7 else "light_gray_stained_glass_pane")
                if 1 < u < 10:
                    c.pon(u, j0 + 1, 0, "moss_block" if u in (2, 3, 8, 9) else "air")
                    c.pon(u, j0 + 1, 1, "moss_block" if u in (2, 9) else "air")
                    c.pon(u, j0 + 8, 1, "stripped_oak_wood[axis=x]")
                    c.pon(u, j0 + 8, 0, "stripped_oak_wood[axis=x]")
                    if o.rng.random() < 0.4:
                        c.pon(u, j0 + 7, 0, "cave_vines_plant[berries=true]")
                        c.pon(u, j0 + 6, 0, "cave_vines[age=25,berries=true]")
                if o.rng.random() < 0.4 and c.libre(u, j0 - 1, -1):
                    c.pon(u, j0 - 1, -1, mezcla(o.rng, HIEDRA))
            for u in (2, 9):
                x, y, z = c.abs(u, j0 + 2, 0)
                md._arbolito(o.L, x, y, z, o.rng)
    for c in o.caras:  # arriba, las costillas siguen y sujetan una pérgola
        n = c.largo
        for u in PIES[n]:
            for j in range(50, 54):
                c.pon(u, j, -1, "smooth_quartz")
        for u in range(-1, n + 1):
            c.pon(u, 54, -1, "smooth_quartz")
    o.azotea(baranda="light_gray_stained_glass_pane", verde=0.4)
    o.macizos(arboles=3)
    o.escalera(True)
    for k in range(0, o.F):
        for u in range(0, o.A):
            if k % 2 == 0 and not 5 <= u <= 6:
                o.f.pon(u, 54, k, "stripped_oak_wood[axis=x]")
            elif u in (4, 7):
                o.f.pon(u, 54, k, "stripped_oak_wood[axis=z]")
        for u in (1, 2, 9, 10):
            if k % 2 == 0 and o.rng.random() < 0.5:
                o.f.pon(u, 55, k, mezcla(o.rng, HIEDRA))


def spa(o):
    """Balneario: listones de abedul, terrazas con plantas y una cascada de cristal que baja desde la piscina de la azotea."""
    o.cascaron("white_concrete", canto="smooth_quartz", bajo="stripped_birch_wood[axis=y]")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "stripped_birch_wood[axis=y]", "smooth_quartz")
        for u in range(n):
            for j in (5, 6, 7, 8):
                c.pon(u, j, 0, "stripped_birch_wood[axis=y]")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
            for p in range(2, 6):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, "light_blue_stained_glass_pane")
                if c in o.lados:
                    o.balcon(c, a, b, j, baranda="birch_fence", verde=0.4)
        pies = {0, n - 1, *(a - 1 for a, _ in HUECOS[n]), *(b + 1 for _, b in HUECOS[n])}
        for u in pies:  # los listones
            for j in range(10, 25):
                c.pon(u, j, 0, "stripped_birch_wood[axis=y]")
    for c in (o.f, o.t):
        n = c.largo
        for u in range(5, 8):  # la cascada
            for j in range(8, 26):
                c.pon(u, j, 0, "light_blue_stained_glass")
                c.pon(u, j, 1, "sea_lantern" if (u + j) % 3 == 0 else "light_blue_concrete")
        for u in (4, 8):
            for j in range(8, 27):
                c.pon(u, j, 0, "smooth_quartz")
                c.pon(u, j, -1, "smooth_quartz")
        for a, b in ((1, 3), (9, 11)):  # terrazas a los lados, alternas
            for p in range(2, 6):
                j = o.alt(p)
                for u in range(a, b + 1):
                    for i in (1, 2, 3):
                        c.pon(u, j + i, 0, "air")
                        c.pon(u, j + i, 1, "light_blue_stained_glass_pane" if u != (a if a == 1 else b) else "stripped_birch_wood[axis=y]")
                    for k in (1,):
                        c.pon(u, j, -k, "smooth_quartz")
                    c.pon(u, j + 1, -1, mezcla(o.rng, HIEDRA) if (u + p) % 3 == 0 else "birch_fence")
                u = a if a == 1 else b
                c.pon(u, j + 1, 0, "moss_block")
                c.pon(u, j + 2, 0, o.rng.choice(["fern", "flowering_azalea", "azalea"]))
                if o.rng.random() < 0.6:
                    c.pon(u, j - 1, -1, mezcla(o.rng, HIEDRA))
    o.cornisa(25, "smooth_quartz", caras=o.lados)
    o.azotea(tarima="birch_planks", baranda="birch_fence", verde=0.25)
    o.escalera(True)
    nucleo = md.zona_nucleo(o.f, o.A, o.F)
    for k0, k1 in ((0, 3),):  # la piscina, asomada a la cascada
        for u in range(1, o.A - 1):
            for k in range(k0, k1 + 1):
                x, _, z = o.f.abs(u, 0, k)
                if (x, z) in nucleo:
                    continue
                if k == 0 or u in (1, o.A - 2) or k == k1:
                    o.f.pon(u, 26, k, "light_blue_stained_glass" if k == 0 and 4 < u < 8 else "smooth_quartz")
                    if k == 0:
                        o.f.pon(u, 27, k, "glass_pane")
                else:
                    o.f.pon(u, 26, k, "water")
                    o.f.pon(u, 25, k, "sea_lantern" if (u + k) % 3 == 0 else "light_blue_concrete")
    for u in range(0, o.A):  # la pérgola de detrás
        for k in (o.F - 4, o.F - 1):
            if u in (0, 4, 8, 12):
                for j in (26, 27, 28):
                    o.f.pon(u, j, k, "stripped_birch_wood[axis=y]")
            o.f.pon(u, 29, k, "stripped_birch_wood[axis=x]")
        for k in range(o.F - 5, o.F + 1):
            if u % 2 == 0:
                o.f.pon(u, 30, k, losa("birch"))
            elif u in (1, 11) and o.rng.random() < 0.7:
                o.f.pon(u, 30, k, mezcla(o.rng, HIEDRA))
    for u in (2, 10):
        for k in (o.F - 3, o.F - 2):
            o.f.pon(u, 26, k, esc("birch", "east" if u < 6 else "west", "bottom"))


def burger(o):
    """Hamburguesería de carretera: franjas rojas y blancas, ventanas corridas, damero y un pilono con bombillas."""
    o.cascaron("white_concrete", canto="red_concrete", bajo="white_concrete")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "white_concrete", "red_concrete")
        for u in range(n):
            for j in (7, 8):
                c.pon(u, j, 0, "black_concrete" if (u + j) % 2 else "white_concrete")
            c.pon(u, 5, 0, "red_concrete")
            c.pon(u, 6, 0, "white_concrete")
            for p in (2, 3):
                j = o.alt(p)
                c.pon(u, j + 1, 0, "yellow_concrete" if p == 2 else "white_concrete")
        for p in (2, 3):  # ventanas corridas de esquina a esquina
            j = o.alt(p)
            for u in range(1, n - 1):
                for i in (2, 3):
                    c.pon(u, j + i, 0, "air")
                    c.pon(u, j + i, 1, "light_gray_stained_glass" if u % 3 else "iron_block")
            c.pon(0, j + 2, 0, "light_gray_stained_glass")
            c.pon(0, j + 3, 0, "light_gray_stained_glass")
            c.pon(n - 1, j + 2, 0, "light_gray_stained_glass")
            c.pon(n - 1, j + 3, 0, "light_gray_stained_glass")
        for j, b in ((9, "red_concrete"), (13, "red_concrete"), (17, "red_concrete")):  # viseras finas, que dan la vuelta
            for u in range(-1, n + 1):
                c.pon(u, j, -1, losa(b, "top") if j != 9 else losa("white_concrete", "top"))
    o.azotea(tarima="smooth_stone", peto="white_concrete", baranda=None)
    for c in o.caras:
        for u in range(c.largo):
            c.pon(u, 18, 0, "red_concrete" if u % 2 else "white_concrete")
            c.pon(u, 19, 0, losa("smooth_quartz"))
    o.escalera(True, caseta="red_concrete")
    for c, lado in ((o.f, 1), (o.t, 1)):  # el pilono, en la esquina del río
        u0 = 0 if c.abs(0, 0, 0)[2] ** 2 < c.abs(c.largo - 1, 0, 0)[2] ** 2 else c.largo - 2
        for j in range(8, 29):
            for u in (u0, u0 + 1):
                c.pon(u, j, -1, "red_concrete" if j < 27 else "white_concrete")
                if j > 18:
                    c.pon(u, j, 0, "red_concrete" if j < 27 else "white_concrete")
            if j % 2 == 0 and 9 < j < 27:
                c.pon(u0 if u0 else u0 + 1, j, -1, "ochre_froglight[axis=y]")
        for u in (u0, u0 + 1):
            c.pon(u, 29, -1, losa("red_concrete"))
            c.pon(u, 29, 0, losa("red_concrete"))
    o.sombrillas([(3, 4), (8, o.F - 3), (3, o.F - 3)], "red")


def sastreria(o):
    """Casa de costura: mirador de madera de cerezo, frontón curvo y telas de colores colgadas a secar."""
    o.cascaron("white_concrete", canto="smooth_quartz", bajo="stripped_cherry_wood[axis=y]")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "stripped_cherry_wood[axis=y]", "cherry_planks")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, arco="smooth_quartz")
            for p in (2, 3, 4, 5):
                j = o.alt(p)
                o.ventana(c, a, b, j + 1, j + 3, hojas="cherry" if p < 5 else None, alfeizar="cherry", tiestos=0.45)
    o.cornisa(21, "cherry")
    for c in (o.f, o.t):  # el mirador, en el centro
        for u in range(4, 8):
            for j in range(9, 21):
                forj = (j - 1) % 4 == 0
                c.pon(u, j, -1, "cherry_planks" if forj else "stripped_cherry_wood[axis=y]" if u in (4, 7) else "cherry_planks" if (j - 1) % 4 == 1 else "glass_pane")
                if not forj and u in (5, 6):
                    c.pon(u, j, 0, "air")
                    c.pon(u, j, 1, "air")
            c.pon(u, 8, -1, esc("cherry"))
            c.pon(u, 21, -1, "cherry_planks")
            c.pon(u, 22, -1, mezcla(o.rng, HIEDRA) if u in (4, 7) else "cherry_fence")
        for u, cols, j1, n in ((1, ("magenta", "pink"), 20, 7), (10, ("light_blue", "white"), 20, 9), (2, ("yellow", "white"), 20, 4), (9, ("orange", "yellow"), 20, 5)):
            for i in range(n):
                c.pon(u, j1 - i, -1, f"{cols[i // 2 % 2]}_wool" if i < n - 1 else esc(f"{cols[i // 2 % 2]}_wool"))
    # La última planta es una mansarda de pizarra, con el frontón curvo delante.
    mansarda(o, 21, marco="smooth_quartz")
    for c in (o.f, o.t):
        perfil = {1: 23, 2: 24, 3: 26, 4: 28, 5: 29}
        for u in range(1, 11):
            m = min(u, 11 - u)
            for j in range(22, perfil[m] + 1):
                for k in (0, 1):
                    c.pon(u, j, k, "white_concrete" if j < perfil[m] else "smooth_quartz")
            c.pon(u, perfil[m] + 1, 0, losa("smooth_quartz"))
            if m < 5:
                c.pon(u, perfil[m] + 1, 0, esc("smooth_quartz", "east" if u < 6 else "west", "bottom"))
        for u, j in ((4, 25), (7, 25), (5, 26), (6, 26), (5, 23), (6, 23), (4, 24), (7, 24)):  # un botón de cuatro agujeros
            c.pon(u, j, 0, "pink_concrete")
        for u in (5, 6):
            for j in (24, 25):
                c.pon(u, j, 0, "magenta_concrete")
                c.pon(u, j, -1, "air")
    o.escalera(True)


def juguetes(o):
    """Juguetería: cuatro lápices por pilastras, postigos de colores, torrecillas de castillo en las esquinas y cubos de construcción en la azotea."""
    o.cascaron("white_concrete", canto="white_concrete", bajo="birch_planks")
    COLOR = ("red", "yellow", "lime", "light_blue", "orange", "purple")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "stripped_birch_wood[axis=y]", "light_blue_concrete")
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8, arco="birch")
            o.ventana(c, a, b, 10, 12, arco="birch", alfeizar="birch", tiestos=0.5)
        for u in range(n):  # una cenefa de cubos de colores, y el peto
            c.pon(u, 9, 0, f"{COLOR[u % 6]}_concrete")
            c.pon(u, 14, 0, "white_concrete")
            c.pon(u, 15, 0, "white_concrete" if u % 2 else losa("white_concrete"))
    o.cornisa(13, "birch")
    o.cornisa(8, "birch", caras=o.lados)
    for c in (o.f, o.t):
        for u, col in ((1, "red"), (4, "yellow"), (7, "lime"), (10, "light_blue")):  # los lápices
            for j in range(8, 17):
                c.pon(u, j, -1, "pink_concrete" if j == 8 else "light_gray_concrete" if j == 9 else f"{col}_concrete")
            c.pon(u, 17, -1, "stripped_birch_wood[axis=y]")
            c.pon(u, 18, -1, losa(f"{col}_concrete"))
            for j in (16, 17):
                c.pon(u, j, 0, "air")
    for u in range(1, o.A - 1):
        for k in range(1, o.F - 1):
            o.f.pon(u, 13, k, "birch_planks")
    o.escalera(True)
    for c, col in ((o.f, ("red", "blue")), (o.t, ("lime", "orange"))):  # torrecillas en las esquinas, sobre ménsulas
        for cu, tejado in ((0, col[0]), (c.largo - 1, col[1])):
            for du in (-1, 0, 1):
                for dk in (-1, 0, 1):
                    u, canto = cu + du, du and dk
                    for j in range(12, 20):
                        if du == dk == 0 and j > 14:
                            b = "ochre_froglight[axis=y]" if j == 17 else "white_concrete"
                        elif j == 12:
                            b = esc("birch", "south" if dk < 0 else "north" if dk > 0 else "east" if du < 0 else "west") if du or dk else "birch_planks"
                        elif j in (13, 19):
                            b = "birch_planks"
                        elif canto:
                            b = "white_concrete"
                        else:
                            b = "glass_pane" if j in (16, 17) else "white_concrete"
                        c.pon(u, j, dk, b)
                    m = "east" if du < 0 else "west" if du > 0 else "south" if dk < 0 else "north"
                    c.pon(u, 21, dk, esc(f"{tejado}_concrete", m, "bottom") if du or dk else f"{tejado}_concrete")
            for du in range(-2, 3):
                for dk in range(-2, 3):
                    m = "east" if du == -2 else "west" if du == 2 else "south" if dk == -2 else "north" if dk == 2 else None
                    c.pon(cu + du, 20, dk, esc(f"{tejado}_concrete", m, "bottom") if m else f"{tejado}_concrete")
            c.pon(cu, 22, 0, f"{tejado}_concrete")
            c.pon(cu, 23, 0, losa(f"{tejado}_concrete"))
    for (u, k), cols in (((3, 3), ("red", "yellow")), ((7, 3), ("lime", "orange")), ((3, 12), ("light_blue", "purple")), ((7, 12), ("yellow", "red"))):  # los cubos
        for du in (0, 1):
            for dk in (0, 1):
                o.f.pon(u + du, 14, k + dk, f"{cols[0]}_concrete")
        o.f.pon(u, 15, k, f"{cols[1]}_concrete")


def museo(o):
    """Museo del Peine: el edificio es un peine. Arriba, el lomo de madera; abajo, las púas, con cristal entre ellas."""
    o.cascaron("light_blue_stained_glass", canto="smooth_quartz", bajo="smooth_quartz")
    for c in o.caras:
        n = c.largo
        escaparates(o, c, "smooth_quartz", "red_terracotta")
        for u in range(n):
            m = min(u, n - 1 - u)
            pua = m % 2 == 0
            for j in range(5, 9):
                c.pon(u, j, 0, "quartz_bricks")
            for j in range(9, 24):
                forj = (j - 1) % 4 == 0
                c.pon(u, j, 0, "smooth_quartz" if pua else "air")
                c.pon(u, j, 1, "red_terracotta" if u in (0, n - 1) or forj else "light_gray_stained_glass")
                c.pon(u, j, -1, "air" if not pua else "smooth_quartz" if j > 9 else esc("smooth_quartz"))
            for j in range(24, 30):  # el lomo, entre dos molduras blancas
                for k in (0, 1):
                    c.pon(u, j, k, "smooth_quartz" if j == 24 else "stripped_spruce_wood[axis=x]")
                c.pon(u, j, -1, "smooth_quartz" if j == 24 else "stripped_spruce_wood[axis=x]" if j < 29 else esc("spruce", "south", "bottom"))
            c.pon(u, 30, 0, losa("spruce"))
        for a, b in HUECOS[n]:
            o.ventana(c, a, b, 7, 8)
        for u in range(2, n - 2):  # una fila de remaches dorados
            if min(u, n - 1 - u) % 3 == 2:
                c.pon(u, 27, -1, "waxed_cut_copper")
    for c in o.caras:  # las esquinas del lomo, redondas
        for j in range(24, 30):
            c.pon(-1, j, -1, "smooth_quartz" if j == 24 else "stripped_spruce_wood[axis=y]" if j < 29 else losa("spruce"))
    for u in range(2, o.A - 2):
        for k in range(2, o.F - 2):
            o.f.pon(u, 29, k, "smooth_stone")
    o.escalera(True)
    nucleo = md.zona_nucleo(o.f, o.A, o.F)
    for u in (2, 3, o.A - 4, o.A - 3):  # lucernarios y un jardín de esculturas
        for k in range(3, o.F - 3):
            x, _, z = o.f.abs(u, 0, k)
            if (x, z) not in nucleo:
                o.f.pon(u, 30, k, "smooth_quartz" if k in (3, o.F - 4) else "light_blue_stained_glass")
                if k not in (3, o.F - 4):
                    o.f.pon(u, 29, k, "ochre_froglight[axis=y]" if k % 3 == 0 else "smooth_quartz")


# --- La torre ------------------------------------------------------------------------------------------------
PILARES = {18: (0, 1, 6, 11, 16, 17), 14: (0, 1, 4, 9, 12, 13), 10: (0, 2, 7, 9)}
NERVIOS = {18: (6, 11), 14: (4, 9), 10: (2, 7)}  # los dos ejes que suben sin cortarse de la calle a la corona


def arco(c, u0, u1, j, mat, k=0):
    """Redondea por arriba un hueco de u0 a u1."""
    c.pon(u0, j, k, esc(mat, "west"))
    c.pon(u1, j, k, esc(mat, "east"))


def torre(L, x0, z0, y, rng):
    """Torre Calva: tres cuerpos escalonados de pilares blancos, antepechos de madera y cristal hundido, con jardines en los retranqueos, mirador y corona de arcos de cobre. Devuelve la altura del mirador."""
    BLANCO, MADERA, CRISTAL = "smooth_quartz", "stripped_oak_wood[axis=y]", "light_blue_stained_glass"
    a = y
    for n, (m, pisos) in enumerate(((0, 9), (2, 7), (4, 5))):
        lado, h = 18 - 2 * m, pisos * 4 + (n == 0)
        o = Obra(L, x0 + m, z0 + m, lado, lado, a, 1, 1, rng)
        M, pil = o.f, PILARES[lado]
        forjado = lambda j: j == 0 or j > 1 and (j - (n == 0)) % 4 == 0
        for u in range(lado):
            for k in range(lado):
                capa = min(u, k, lado - 1 - u, lado - 1 - k)
                for j in range(h + 1):
                    M.pon(u, j, k, BLANCO if capa < 2 else "air" if not forjado(j) else "ochre_froglight[axis=y]" if u % 5 == 2 and k % 5 == 2 else "smooth_stone")
                if n == 0:
                    for j in range(1, 4):
                        M.pon(u, -j, k, "stone")
        for c in o.caras:
            for u in range(lado):
                if u in pil:
                    continue
                v0, v1 = max(q for q in pil if q < u) + 1, min(q for q in pil if q > u) - 1
                for j in range(1 if n == 0 else 0, h - 1):
                    if forjado(j):
                        c.pon(u, j, 0, MADERA)
                        continue
                    c.pon(u, j, 0, BLANCO if j == 1 and n == 0 else "air")
                    c.pon(u, j, 1, CRISTAL)
                    if j > 5 and j < h - 3 and forjado(j - 1) and rng.random() < 0.5:  # jardinera sobre el antepecho
                        c.pon(u, j, 0, mezcla(rng, HIEDRA))
                if u == v0 and v1 > v0:
                    arco(c, v0, v1, h - 2, BLANCO)
            if n == 0 and c is o.lados[0]:  # a un paso está el Taller: por ese lado no sobresale nada
                continue
            for u in NERVIOS[lado]:
                base = 8 if n == 0 else 4
                for j in range(base, h + 2):
                    c.pon(u, j, -1, esc(BLANCO) if j == base else BLANCO)
                c.pon(u, h + 2, -1, losa(BLANCO))
            for u in range(lado):  # imposta que corona el cuerpo
                if u not in NERVIOS[lado] and n < 2:
                    c.pon(u, h, -1, esc(BLANCO))
        if n == 0:  # esquinas en chaflán
            for c in o.caras:
                for j in range(8, h):
                    c.pon(0, j, 0, "air")
        a += h
        if n < 2:  # el jardín del retranqueo: suelo de madera, seto en el borde, lianas
            for u in range(lado):
                for k in range(lado):
                    if 0 < min(u, k, lado - 1 - u, lado - 1 - k) < 4:
                        M.pon(u, h, k, "spruce_planks")
            for c in o.caras:
                for u in range(lado):
                    c.pon(u, h + 1, 0, mezcla(rng, HIEDRA))
                    if u not in pil and rng.random() < 0.6 and not (n == 0 and c is o.lados[0]):
                        for i in range(1, rng.randrange(3, 10)):
                            c.pon(u, h - i, -1, mezcla(rng, HIEDRA))
        flores.torre(o, n, h, o.lados[0] if n == 0 else None)
    # Las salidas a los jardines: una puerta ancha en el centro de cada lado.
    for m, j, cuantos in ((2, 37, 4), (4, 65, 4)):
        lado = 18 - 2 * m
        o = Obra(L, x0 + m, z0 + m, lado, lado, y + j, 1, 1, rng)
        for c in o.caras:
            q = c.largo // 2
            for u in (q - 1, q):
                for i in (1, 2, 3):
                    for k in (0, 1):
                        c.pon(u, i, k, "air")
        for u, k in ((-1, -1), (lado, lado), (-1, lado), (lado, -1)):
            o.f.pon(u, 1, k, "moss_block")
            md._arbolito(L, *o.f.abs(u, 2, k), rng)
    mirador(L, x0 + 4, z0 + 4, a, rng)
    nucleo_torre(L, x0, z0, y, a)
    return a


def mirador(L, x0, z0, y, rng):
    """Corona de la torre: un mirador abierto de arcos y, encima, tres cuerpos de cobre que menguan, cada uno con su arco encendido, y una aguja."""
    BLANCO, LUZ = "smooth_quartz", "ochre_froglight[axis=y]"
    for lado, j0, alto, m, pil in ((10, 0, 6, 0, (0, 2, 7, 9)), (8, 7, 6, 1, (0, 1, 6, 7)), (6, 14, 5, 2, (0, 5)), (4, 20, 4, 3, (0, 3))):
        o = Obra(L, x0 + m, z0 + m, lado, lado, y + j0, 1, 1, rng)
        muro = COBRE if m else BLANCO
        for c in o.caras:
            for u in range(lado):
                for j in range(1, alto + 1):
                    if u in pil or j == alto:
                        c.pon(u, j, 0, muro)
                    elif m == 0:
                        c.pon(u, j, 0, "iron_bars" if j == 1 else "air")
                    else:
                        c.pon(u, j, 0, "glass")
                        c.pon(u, j, 1, LUZ)
            v0, v1 = (3, 6) if m == 0 else (pil[len(pil) // 2 - 1] + 1, pil[len(pil) // 2] - 1)
            arco(c, v0, v1, alto - 1, BLANCO)
            for u in range(v0 - 1, v1 + 2):  # la arquivolta blanca, que sobresale
                if m and (u < v0 or u > v1):
                    for j in range(1, alto):
                        c.pon(u, j, -1, BLANCO)
                elif m:
                    c.pon(u, alto, -1, BLANCO)
            if m:
                c.pon(v0 - 1, alto, -1, esc(BLANCO, "east", "bottom"))
                c.pon(v1 + 1, alto, -1, esc(BLANCO, "west", "bottom"))
            else:
                for u in (2, 7):
                    for j in range(1, alto + 2):
                        c.pon(u, j, -1, BLANCO)
                    c.pon(u, alto + 2, -1, losa(BLANCO))
                for u in range(lado):
                    if u not in (2, 7):
                        c.pon(u, alto, -1, esc(BLANCO))
        for u in range(lado):  # techo, y encima el faldón de cobre
            for k in range(lado):
                capa = min(u, k, lado - 1 - u, lado - 1 - k)
                o.f.pon(u, alto, k, LUZ if m == 0 and capa > 0 and u % 3 == 1 and k % 3 == 1 else BLANCO if m == 0 else COBRE)
                mira = "south" if k == 0 else "north" if k == lado - 1 else "east" if u == 0 else "west"
                o.f.pon(u, alto + 1, k, COBRE if capa else esc(COBRE, mira, "bottom"))
    for i in (4, 5):
        for k in (4, 5):
            for j in range(26, 31):
                L.pon(x0 + i, y + j, z0 + k, COBRE if j < 28 else BLANCO)
    for j, b in enumerate(["waxed_cut_copper"] + ["iron_chain[axis=y]"] * 5 + ["end_rod[facing=up]"]):
        L.pon(x0 + 5, y + 31 + j, z0 + 5, b)


def nucleo_torre(L, x0, z0, y, a):
    """En el centro, la escalera de mano de siempre y, a cada lado, un ascensor de burbujas: uno sube y el otro baja."""
    for x in range(x0 + 6, x0 + 12):
        for yy in range(y + 1, a + 1):
            if x in (x0 + 8, x0 + 9):
                L.pon(x, yy, z0 + 8, "smooth_quartz")
                L.pon(x, yy, z0 + 9, "ladder[facing=south]")
                continue
            sube = x > x0 + 9
            if x in (x0 + 7, x0 + 10):
                L.pon(x, yy, z0 + 9, f"bubble_column[drag={str(not sube).lower()}]")
                L.pon(x, yy, z0 + 8, "smooth_quartz")
                L.pon(x, yy, z0 + 10, "light_blue_stained_glass")
            else:
                L.pon(x, yy, z0 + 9, "lime_stained_glass" if sube else "orange_stained_glass")
    L.pon(x0 + 10, y, z0 + 9, "soul_sand")
    L.pon(x0 + 7, y, z0 + 9, "magma_block")


# --- Los chalés ----------------------------------------------------------------------------------------------
class Chale(Obra):
    """Casa de 10 x 9 con la puerta hacia la piscina (z creciente). Dos plantas."""

    def __init__(self, L, x0, z0, y, rng):
        super().__init__(L, x0, z0, 10, 9, y, 2, 1, rng)
        self.A, self.F = 10, 9
        self.f, self.t = Cara(L, x0 + 9, y, z0 + 8, 2, 10), Cara(L, x0, y, z0, 0, 10)
        o, e = Cara(L, *md.esquina(x0, z0, 10, 9, y, 1), 9), Cara(L, *md.esquina(x0, z0, 10, 9, y, -1), 9)
        self.lados = [o, e]
        self.caras = [self.f, self.t, o, e]
        self.al_frente = {id(o): True, id(e): False}


def porche(o, poste, viga, techo, hondo=3, huecos=(0, 9)):
    """Emparrado delante de la casa: postes en la orilla de la terraza y vigas hasta el muro. La puerta queda libre."""
    for u in range(10):
        for k in range(1, hondo + 1):
            b = viga if k == hondo or u in huecos else techo(u, k)
            if b:
                o.f.pon(u, 4, -k, b)
    for u in huecos:
        for j in (1, 2, 3):
            o.f.pon(u, j, -hondo, poste)


def casa_ibicenca(o):
    """Cubos encalados, sabinas a la vista, emparrado con buganvilla y solárium."""
    CAL, VIGA = "white_concrete", "stripped_spruce_wood[axis=y]"
    BUGA = [("cherry_leaves[persistent=true]", 7), ("flowering_azalea_leaves[persistent=true]", 3)]
    o.cascaron(CAL, suelo="stripped_birch_wood[axis=y]", techo="smooth_stone")
    for c in o.caras:
        n = c.largo
        for a, b in HUECOS[n]:
            if c is o.f:
                if a != 4:
                    o.ventana(c, a, b, 1, 3, "light_gray_stained_glass")
                o.ventana(c, a, b, 6, 8 if a == 4 else 7, "light_gray_stained_glass")
                if a != 4:
                    o.ventana(c, a, b, 6, 7, alfeizar="spruce", tiestos=0.6)
            else:
                o.ventana(c, a, b, 2, 3, arco=None)
                o.ventana(c, a, b, 7, 8, alfeizar="spruce", tiestos=0.5)
        for u in range(1, n - 1, 2):  # las cabezas de las vigas
            c.pon(u, 9 if c is not o.f else 9, -1, VIGA)
    o.balcon(o.f, 3, 6, 5, suelo="spruce", baranda="spruce_fence", mensula=None)
    o.ventana(o.f, 4, 5, 6, 8, "air")
    porche(o, CAL, VIGA, lambda u, k: VIGA if u % 3 == 0 else mezcla(o.rng, BUGA) if o.rng.random() < (0.75 if u < 5 else 0.2) else None)
    for j in range(1, 11):  # la buganvilla, que trepa por la esquina
        for u in range(-1, 3):
            if o.rng.random() < (0.9 if j > 3 else 0.55) * (1 - 0.22 * max(0, u)) and o.f.libre(u, j, -1) and (u < 1 or "glass" not in o.f.ver(u, j, 1)):
                o.f.pon(u, j, -1, mezcla(o.rng, BUGA))
    for c in o.caras:  # peto
        for u in range(c.largo):
            c.pon(u, 10, 0, CAL)
    o.escalera(True, CAL, CAL)
    for u in range(3):  # un cubo más pequeño con arco, en una esquina de la azotea
        for k in range(3):
            o.f.pon(7 + u, 13, 6 + k, CAL)
            if u != 1 and k != 1:
                for j in (11, 12):
                    o.f.pon(7 + u, j, 6 + k, CAL)
    o.f.pon(8, 14, 7, losa("smooth_quartz"))
    for j in range(11, 14):  # chimenea
        o.f.pon(1, j, 7, CAL)
    o.f.pon(1, 14, 7, "brick_wall")
    for u in (2, 7):  # hamacas
        o.f.pon(u, 10, 1, "white_wool_slab[type=bottom]")
        o.f.pon(u, 10, 2, "birch_stairs[facing=south,half=bottom,shape=straight]")


def casa_andaluza(o):
    """Cortijo blanco con cercos de albero, macetas en la pared, balcón de hierro, torreón y teja."""
    CAL, ALBERO = "white_concrete", "smooth_sandstone"
    o.cascaron(CAL, suelo="granite", bajo=lambda j: ALBERO if j == 1 else CAL)
    for c in o.caras:
        n = c.largo
        for u in range(n):
            c.pon(u, 5, 0, ALBERO)
        for a, b in HUECOS[n]:
            if c is o.f and a == 4:
                continue
            for j0, j1 in ((2, 3), (7, 8)):
                o.ventana(c, a, b, j0, j1, alfeizar="sandstone" if c is not o.f or j0 > 5 else None, tiestos=0.8)
                if j0 == 2:
                    for u in (a, b):
                        for j in (2, 3):
                            c.pon(u, j, 0, "iron_bars")
    o.esquinas(1, 8, ALBERO, 1)
    o.ventana(o.f, 4, 5, 6, 8, "air", arco=ALBERO)
    o.balcon(o.f, 3, 6, 5, suelo="sandstone", baranda="iron_bars", mensula=None)
    o.f.pon(3, 6, -1, "iron_bars"), o.f.pon(6, 6, -1, "iron_bars")
    for c in (o.f, o.lados[0], o.lados[1]):  # macetas colgadas en la cal, como en los patios de Córdoba
        for u in range(c.largo):
            for j in (3, 7):
                if c.ver(u, j, 0) == CAL and c.libre(u, j, -1) and o.rng.random() < 0.7:
                    c.pon(u, j, -1, o.rng.choice(("potted_red_tulip", "potted_pink_tulip", "potted_fern")))
                    c.pon(u, j - 1, -1, "iron_trapdoor[facing=north,half=top,open=false]")
    o.cornisa(9, "sandstone")
    o.escalera(False, CAL)
    alto = tendido(o, 10, TEJA)
    for u in range(3):  # el torreón, con su tejadillo y arcos abiertos
        for k in range(3):
            for j in range(9, 15):
                hueco = (u == 1 or k == 1) and j in (12, 13)
                o.f.pon(7 + u, j, 6 + k, "air" if hueco else ALBERO if j == 11 or (u != 1 and k != 1 and j > 11) else CAL)
    for u in range(5):
        for k in range(5):
            m = min(u, k, 4 - u, 4 - k)
            o.f.pon(6 + u, 15, 5 + k, TEJA if m else losa(TEJA))
            if m == 2:
                o.f.pon(6 + u, 16, 5 + k, losa(TEJA))
    o.f.pon(8, 14, 7, "bell[attachment=ceiling,facing=north,powered=false]")
    for j in range(11, alto + 2):  # chimenea encalada
        o.f.pon(2, j, 6, CAL)
    o.f.pon(2, alto + 2, 6, losa(TEJA))


def casa_nordica(o):
    """Cabaña escandinava de tablas rojas y cercos blancos, con el tejado muy inclinado y el hastial acristalado."""
    ROJO, BLANCO, NEGRO = "mangrove_planks", "smooth_quartz", "deepslate_tile"
    o.cascaron(ROJO, suelo="spruce_planks", bajo=lambda j: "cobblestone" if j == 1 else ROJO)
    for c in o.caras:
        n = c.largo
        for a, b in HUECOS[n]:
            for j0, j1 in ((2, 3), (7, 8)):
                if c is o.f and a == 4 and j0 == 2:
                    continue
                for u in range(a - 1, b + 2):
                    for j in range(j0 - 1, j1 + 2):
                        if j > 1 and (c is o.t or c is o.f or j < 9) and 0 < u < n - 1:
                            c.pon(u, j, 0, ROJO if u in (a - 1, b + 1) else BLANCO if j in (j0 - 1, j1 + 1) else "air")
                o.ventana(c, a, b, j0, j1, alfeizar="birch", tiestos=0.6)
    o.esquinas(2, 9, BLANCO, 1)

    def hastial(v, i):
        return BLANCO if v in (3, 6) and i < 4 else ROJO
    cima = o.dos_aguas(9, NEGRO, hastial, alero="smooth_quartz")
    for c in (o.f, o.t):  # el hastial, de cristal entre dos montantes
        for u in (4, 5):
            for j in range(10, 13):
                c.pon(u, j, 0, "air")
                c.pon(u, j, 1, "glass_pane" if j < 12 else "light_blue_stained_glass")
            c.pon(u, 13, 0, BLANCO)
        c.pon(4, 12, 0, esc(BLANCO, "west"))
        c.pon(5, 12, 0, esc(BLANCO, "east"))
    o.escalera(False, "stone_bricks")
    for j in range(11, cima + 2):  # chimenea de piedra
        o.f.pon(7, j, 6, "cobblestone")
    o.f.pon(7, cima + 2, 6, "cobblestone_wall")
    porche(o, "stripped_birch_wood[axis=y]", "birch_planks", lambda u, k: None, hondo=3)
    for u in range(10):  # el porche, con tejadillo de pizarra
        for k in range(1, 4):
            o.f.pon(u, 5, -k, "air")
            o.f.pon(u, 4 if k == 3 else 5, -k, losa(NEGRO, "bottom" if k > 1 else "top") if k < 3 else "birch_planks")
        o.f.pon(u, 4, -2, "air")
        o.f.pon(u, 4, -1, "air")


def casa_moderna(o):
    """Villa de los años sesenta: dos planos blancos que vuelan, cristal entre lamas de madera y azotea ajardinada."""
    BLANCO, LAMA = "white_concrete", "stripped_oak_wood[axis=y]"
    o.cascaron(BLANCO, suelo="oak_planks", bajo="stone_bricks", techo="oak_planks")
    for c in o.caras:
        n = c.largo
        for u in range(n):
            lama = u % 2 == 0
            frente = c is o.f or c is o.t
            for j in range(6, 9):
                if 0 < u < n - 1:
                    c.pon(u, j, 0, "air")
                    c.pon(u, j, 1, LAMA if c is o.t and u % 3 or not frente and lama else "light_gray_stained_glass")
            for j in (1, 2, 3, 4):
                if c is o.f:
                    if 0 < u < n - 1 and j < 4:
                        c.pon(u, j, 0, "air")
                        c.pon(u, j, 1, LAMA if u in (2, 7) else "light_gray_stained_glass")
                    else:
                        c.pon(u, j, 0, LAMA)
                elif not frente and 1 < u < n - 2 and j in (3,):
                    c.pon(u, j, 0, "air")
                    c.pon(u, j, 1, "light_gray_stained_glass")
        for u in range(-1, n + 1):  # los dos planos
            for j in (5, 9):
                c.pon(u, j, -1, BLANCO)
        for j in (6, 7, 8):  # marco de las esquinas, abierto hacia la piscina
            c.pon(-1, j, -1, BLANCO)
    for u in range(-1, 11):
        for j in (5, 9):
            o.f.pon(u, j, -2, BLANCO)
    for u in (-1, 10):
        for j in (6, 7, 8):
            o.f.pon(u, j, -2, BLANCO)
    for u in range(0, 10):  # terraza de arriba, a todo lo ancho
        for j in (6, 7, 8):
            o.f.pon(u, j, -1, "air")
        o.f.pon(u, 6, -2, "light_gray_stained_glass_pane" if u not in (0, 1, 8, 9) else mezcla(o.rng, HIEDRA))
        o.f.pon(u, 5, -1, "oak_planks")
        o.f.pon(u, 9, -1, "oak_planks")
    for u in (4, 5):
        for j in (6, 7):
            for k in (0, 1):
                o.f.pon(u, j, k, "air")
    o.escalera(True, "stone_bricks", BLANCO)
    for c in o.caras:
        for u in range(c.largo):
            c.pon(u, 10, 0, mezcla(o.rng, HIEDRA))
            if o.rng.random() < 0.3 and c is not o.f:
                for i in range(o.rng.randrange(1, 4)):
                    if c.libre(u, 8 - i, -1):
                        c.pon(u, 8 - i, -1, mezcla(o.rng, HIEDRA))
    for u, k in ((8, 7), (1, 7)):
        o.f.pon(u, 10, k, "moss_block")
        md._arbolito(o.L, *o.f.abs(u, 11, k), o.rng)
    o.sombrillas([(2, 2)], "orange")


CHALES = (casa_ibicenca, casa_andaluza, casa_nordica, casa_moderna)


import flores  # noqa: E402  (usa lo de arriba)


def chale(L, n, x0, z0, y, rng):
    o = Chale(L, x0, z0, y, rng)
    CHALES[n](o)
    flores.vestir(o, f"CHALÉ {n + 1}")
    return y + o.top


# El marco de la puerta y, en las casas, la visera: del material del edificio.
MARCOS = {"CAFÉ BRILLO": ("stripped_dark_oak_wood[axis=y]",), "ARMERÍA": ("stripped_dark_oak_wood[axis=y]",), "HOTEL IVY": ("smooth_quartz",), "TALLER": ("polished_deepslate",), "PIZZA CALVA": ("smooth_sandstone",),
          "MUSICALVOS": ("stripped_dark_oak_wood[axis=y]",), "EL BAZAR": ("smooth_sandstone",), "BANCO DE PELO": ("smooth_quartz",), "BAR IVY": ("stripped_spruce_wood[axis=y]",), "LIBRERÍA": ("stripped_spruce_wood[axis=y]",),
          "SUSHI": ("stripped_dark_oak_wood[axis=y]",), "ESCUELA": ("smooth_quartz",), "CALVOS INC.": ("stripped_oak_wood[axis=y]",), "SPA": ("stripped_birch_wood[axis=y]",), "SASTRERÍA": ("stripped_cherry_wood[axis=y]",),
          "MUSEO DEL PEINE": ("stripped_spruce_wood[axis=y]",), "TORRE CALVA": ("stripped_oak_wood[axis=y]",), "CHALÉ 1": ("stripped_spruce_wood[axis=y]", losa("spruce")), "CHALÉ 2": ("smooth_sandstone", losa("sandstone")),
          "CHALÉ 3": ("smooth_quartz", losa("deepslate_tile")), "CHALÉ 4": ("stripped_oak_wood[axis=y]", losa("white_concrete"))}
OBRAS = {"CAFÉ BRILLO": cafe, "ARMERÍA": armeria, "CINE CALVO": cine, "HOTEL IVY": hotel, "TALLER": taller, "PIZZA CALVA": pizza, "MUSICALVOS": musicalvos, "EL BAZAR": bazar, "BANCO DE PELO": banco, "BAR IVY": bar,
         "LIBRERÍA": libreria, "PELUQUERÍA (CERRADA)": peluqueria, "SUSHI": sushi, "ESCUELA": escuela, "CALVOS INC.": inc,
         "SPA": spa, "CALVOBURGER": burger, "SASTRERÍA": sastreria, "JUGUETES": juguetes, "MUSEO DEL PEINE": museo}


# Números al azar que gastaba cada edificio antes del rediseño (1 de enero de 2027). Se saltan, y así los árboles, las flores y los detalles que se dibujan después salen igual que estaban.
SALTOS = {"CAFÉ BRILLO": 1210, "ARMERÍA": 1404, "CINE CALVO": 547, "HOTEL IVY": 1796, "TALLER": 1141, "PIZZA CALVA": 749, "MUSICALVOS": 1878, "EL BAZAR": 1134, "BANCO DE PELO": 1017, "BAR IVY": 1958, "LIBRERÍA": 1627,
          "PELUQUERÍA (CERRADA)": 1507, "SUSHI": 1394, "ESCUELA": 568, "CALVOS INC.": 4806, "SPA": 1688, "CALVOBURGER": 1321, "SASTRERÍA": 2132, "JUGUETES": 1051, "MUSEO DEL PEINE": 2241, "TORRE CALVA": 312,
          "CHALÉ 1": 384, "CHALÉ 2": 400, "CHALÉ 3": 483, "CHALÉ 4": 424}


def azar(rng, nombre):
    """El azar propio de un edificio: cambiarlo no altera el resto de la ciudad. Los que no están en SALTOS usan el común."""
    if nombre not in SALTOS:
        return rng
    rng.getrandbits(32 * SALTOS[nombre])
    return random.Random(nombre)


def construir(L, nombre, x0, z0, w, d, y, pisos, cara, rng):
    o = Obra(L, x0, z0, w, d, y, pisos, cara, rng)
    OBRAS[nombre](o)
    flores.vestir(o, nombre)
    return y + o.top
