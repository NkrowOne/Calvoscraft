"""El escenario del Rey Creeper (mod/.../juego/Fortaleza.java): una fortaleza de planta octogonal, sobre un cerro y entre montañas.

Lo escribe generar_juegos.py. El combate es en el patio de armas; al norte está el portón del rey, al pie de la torre del homenaje,
y en los otros tres lados, las puertas por las que salen sus tropas. Las rejas de las cuatro se abren durante el combate: sus bloques
van aparte, en juegos.json («rejas»), en el orden norte, este, sur y oeste.

El patio y la muralla (NUCLEO) se colocan antes de cada partida. Lo de fuera, donde no llega nadie, va en rebanadas (juegos/entorno/N)
y se coloca una sola vez. Aquí no van figuras ni dibujos hechos con bloques: solo arquitectura y paisaje.

Lo que la mantiene unida: todo está en pie y alineado con los ejes, lo de un lado se repite en el otro, cada camino lleva a algún sitio y los
materiales son siempre los mismos (ladrillo de piedra, andesita pulida en arcos y cornisas, pizarra en zócalos y tejados, roble oscuro).
"""
import math

import numpy as np

M, ALTO = 128, 128  # media anchura y altura del lienzo
NUCLEO, REBANADA = 48, 16
OBRA = "calvoscraft:obra[material={}]"  # macizo e invisible: lo que se ve es la pieza esculpida que lleva encima
GIRO = {"south": 0, "west": 90, "north": 180, "east": 270}
S = 30  # el suelo del patio
PATIO, MURO, FUERA = 25.5, 26, 33  # hasta dónde se anda, y la muralla por dentro y por fuera
ADARVE = S + 11  # el suelo del paso de ronda
PUERTAS = (0, 90, 180)
F = -24  # la fachada del portón del rey
AGUA = 4
RIO = ((-60, -40), (-70, -12), (-68, 26), (-50, 62), (-4, 68), (40, 74), (70, 66), (92, 78))
CAMINO = ((0, 84), (0, 110), (5, 119), (3, 130))  # del final del puente al collado


# --- El lienzo -------------------------------------------------------------------------------------------------
def ruido(escala, semilla, octavas=3):
    """Ruido suave de 0 a 1 en todo el lienzo, para que la piedra envejezca a manchas y no a puntos."""
    f, suma = np.zeros((2 * M, ALTO, 2 * M), np.float32), 0
    rng = np.random.default_rng(semilla)
    for k in range(octavas):
        q, peso = escala / 2**k, 0.5**k
        g = rng.random([int(n / q) + 3 for n in f.shape]).astype(np.float32)
        for eje, n in enumerate(f.shape):
            t = np.arange(n) / q
            i = t.astype(int)
            u = (t - i).astype(np.float32)
            u = (u * u * (3 - 2 * u)).reshape([-1 if a == eje else 1 for a in range(3)])
            g = np.take(g, i, eje) * (1 - u) + np.take(g, i + 1, eje) * u
        f += g * peso
        suma += peso
    f /= suma
    return np.clip(0.5 + (f - f.mean()) / f.std() * 0.2, 0, 1)


def plano(escala, semilla, octavas=4):
    """Lo mismo, pero solo a lo largo y a lo ancho."""
    f, suma = np.zeros((2 * M, 2 * M)), 0
    rng = np.random.default_rng(semilla)
    for k in range(octavas):
        q, peso = escala / 2**k, 0.5**k
        t = np.arange(2 * M) / q
        i, u = t.astype(int), t - t.astype(int)
        u = u * u * (3 - 2 * u)
        g = rng.random((int(t[-1]) + 3,) * 2)
        g = g[i] * (1 - u)[:, None] + g[i + 1] * u[:, None]
        f += (g[:, i] * (1 - u) + g[:, i + 1] * u) * peso
        suma += peso
    return f / suma


def suave(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def superficie(lleno):
    """Lo que toca el aire por algún lado."""
    m = np.pad(lleno, 1)
    dentro = m[2:, 1:-1, 1:-1] & m[:-2, 1:-1, 1:-1] & m[1:-1, 2:, 1:-1] & m[1:-1, :-2, 1:-1] & m[1:-1, 1:-1, 2:] & m[1:-1, 1:-1, :-2]
    return lleno & ~dentro


class Lienzo:
    """Todo el escenario. «en» da un trozo, que se pinta igual y no cuesta lo que el conjunto."""

    def __init__(self, semilla):
        self.W = np.zeros((2 * M, ALTO, 2 * M), np.uint16)
        self.paleta, self.ids, self.M = ["air"], {"air": 0}, M
        self.azar = np.random.default_rng(semilla).random(self.W.shape, np.float32)
        self.n1, self.n2 = ruido(9, 1), ruido(4, 2, 2)
        self.piezas = []  # las de esculpir_juegos.py: cuál, el centro de su base y hacia dónde mira

    def id(self, b):
        if b not in self.ids:
            self.ids[b] = len(self.paleta)
            self.paleta.append(b)
        return self.ids[b]

    def pon(self, x, y, z, b):
        x, y, z = math.floor(x), math.floor(y), math.floor(z)
        if -M <= x < M and 0 <= y < ALTO and -M <= z < M:
            self.W[x + M, y, z + M] = self.id(b)

    def ver(self, x, y, z):
        return self.paleta[self.W[math.floor(x) + M, math.floor(y), math.floor(z) + M]]

    def en(self, x0, x1, z0, z1, y0=0, y1=ALTO):
        return Trozo(self, x0, x1, z0, z1, y0, y1)

    def cerca(self, x, z, r, y0=0, y1=ALTO):
        return self.en(x - r, x + r, z - r, z + r, y0, y1)


class Trozo:
    def __init__(self, o, x0, x1, z0, z1, y0, y1):
        x0, x1, z0, z1 = (int(max(-M, min(M, math.floor(v)))) for v in (x0, x1 + 1, z0, z1 + 1))
        y0, y1 = int(max(0, y0)), int(min(ALTO, y1))
        q = np.s_[x0 + M : x1 + M, y0:y1, z0 + M : z1 + M]
        self.o, self.W, self.azar, self.n1, self.n2 = o, o.W[q], o.azar[q], o.n1[q], o.n2[q]
        self.X, self.Y, self.Z = np.ogrid[x0:x1, y0:y1, z0:z1]
        self.X, self.Y, self.Z = self.X + 0.5, self.Y + 0.0, self.Z + 0.5
        self.R = np.hypot(self.X, self.Z)
        self.A = np.degrees(np.arctan2(self.Z, self.X)) % 360

    def lleno(self, m):
        return np.broadcast_to(m, self.W.shape)

    def aire(self):
        return self.W == 0

    def hacia(self, g, x=0.0, z=0.0):
        """Hacia fuera y de lado, desde ese punto, en esa dirección."""
        a = math.radians(g)
        c, s = round(math.cos(a), 9), round(math.sin(a), 9)
        return (self.X - x) * c + (self.Z - z) * s, -(self.X - x) * s + (self.Z - z) * c

    def pinta(self, donde, *bloques):
        """bloques: uno, o varios con su parte: ("a", 0.7), ("b", 0.3)."""
        donde = self.lleno(donde)
        if len(bloques) == 1 and isinstance(bloques[0], str):
            self.W[donde] = self.o.id(bloques[0])
            return
        total, suma = sum(p for _, p in bloques), 0.0
        azar = self.azar[donde]
        ids = np.zeros(azar.shape, np.uint16)
        for b, p in bloques:
            ids[azar >= suma / total] = self.o.id(b)
            suma += p
        self.W[donde] = ids

    # Los materiales. Son pocos y de tono parecido: el desgaste va por manchas grandes y la piedra se oscurece hacia el suelo.
    def piedra(self, donde):
        donde = self.lleno(donde)
        self.pinta(donde, ("stone_bricks", 14), ("cracked_stone_bricks", 1))
        self.pinta(donde & (self.n2 > 0.6), ("stone_bricks", 5), ("cracked_stone_bricks", 2), ("andesite", 1), ("tuff_bricks", 2))
        self.pinta(donde & (self.n2 < 0.34), ("stone_bricks", 5), ("tuff_bricks", 3), ("cobblestone", 1))
        self.pinta(donde & (self.n1 + (self.Y - S) / 18 < 0.46), ("mossy_stone_bricks", 4), ("stone_bricks", 2), ("mossy_cobblestone", 1))
        for k, parte in ((3, 3), (4, 1.4), (5, 0.6)):  # el zócalo oscuro se deshace hacia arriba
            self.pinta(donde & (self.Y == S + k) & (self.azar > 1 - parte / 5), ("deepslate_bricks", 2), ("tuff_bricks", 1))

    def labrada(self, donde):
        """La piedra buena: arcos, cornisas y esquinas."""
        donde = self.lleno(donde)
        self.pinta(donde, "polished_andesite")
        self.pinta(donde & (self.n2 > 0.56), ("polished_andesite", 3), ("andesite", 1), ("polished_tuff", 1))

    def oscura(self, donde):
        self.pinta(donde, ("deepslate_bricks", 6), ("cracked_deepslate_bricks", 1), ("polished_deepslate", 1), ("cobbled_deepslate", 1))

    def teja(self, donde):
        self.pinta(donde, ("deepslate_tiles", 6), ("cracked_deepslate_tiles", 2), ("deepslate_bricks", 1))

    def madera(self, donde):
        self.pinta(donde, "dark_oak_planks")

    def peldano(self, donde, que, cara, mitad="bottom"):
        """Escaleras: cara, hacia dónde suben. La forma de las esquinas la pone «unir»."""
        self.pinta(donde, f"{que}_stairs[facing={cara},half={mitad}]")

    def cornisa(self, caja, y, que="stone_brick"):
        """Una hilada de escaleras del revés, que vuela un bloque alrededor de una planta rectangular (x0, x1, z0, z1)."""
        x0, x1, z0, z1 = caja
        x, z, h = self.X, self.Z, self.Y == y
        for donde, cara in (((x > x1) & (x < x1 + 1), "west"), ((x < x0) & (x > x0 - 1), "east"), ((z > z1) & (z < z1 + 1), "north"), ((z < z0) & (z > z0 - 1), "south")):
            self.peldano(donde & h & (x > x0 - 1) & (x < x1 + 1) & (z > z0 - 1) & (z < z1 + 1), que, cara, "top")

    def chapitel(self, x, z, r, y0, alto):
        """El tejado de una torre redonda: ancho en el alero, y luego se afila."""
        k = np.clip((self.Y - y0) / alto, 0, 1)
        ancho = r * (0.3 * (1 - k) ** 6 + 0.7 * (1 - k) ** 1.05)
        d = np.hypot(self.X - x, self.Z - z)
        self.teja((self.Y >= y0) & (self.Y < y0 + alto) & (d < np.maximum(ancho, 0.8)) & (d > ancho - 2.4))

    def tejado(self, caja, y0, pende=2, eje=None, que="deepslate_tile"):
        """Pizarra a cuatro aguas o, con eje, a dos (la cumbrera va por ese eje). La planta ya cuenta con el alero."""
        x0, x1, z0, z1 = caja
        x, z, y = self.X, self.Z, self.Y
        dentro = (x > x0) & (x < x1) & (z > z0) & (z < z1)
        lejos = 999.0
        lados = [np.broadcast_to(q, dentro.shape) for q in (x - x0 if eje != "x" else lejos, x1 - x if eje != "x" else lejos, z - z0 if eje != "z" else lejos, z1 - z if eje != "z" else lejos)]
        lados = np.stack(lados)
        cual, k = lados.argmin(0), np.floor(lados.min(0))
        base = y0 + pende * k
        for i, cara in enumerate(("east", "west", "south", "north")):
            aqui = self.lleno(dentro & (cual == i))
            macizo = aqui & (y >= base - 1) & (y < base + pende - 1) & (y >= y0)
            self.teja(macizo) if que == "deepslate_tile" else self.pinta(macizo, f"{que}_planks")
            borde = aqui & (y == base + pende - 1)
            self.peldano(borde, que, cara)
            if que == "deepslate_tile":
                self.peldano(borde & (self.azar > 0.86), "deepslate_brick", cara)
                self.peldano(borde & (self.azar < 0.07), "cobbled_deepslate", cara)
        cima = int(y0 + pende * k[dentro].max() + pende)
        cresta = self.lleno(dentro & (k == k[dentro].max()) & (y == cima - 1))
        self.pinta(cresta, "deepslate_tiles" if que == "deepslate_tile" else f"{que}_planks")
        self.pinta(self.lleno(dentro & (k == k[dentro].max()) & (y == cima)), f"{que}_slab[type=bottom]")
        return cima


def ojiva(lado, y, ancho, arranque):
    """Lo que queda dentro de un arco apuntado."""
    l = np.abs(lado)
    return np.where(y < arranque, l < ancho, (l + ancho * 0.6) ** 2 + (y - arranque) ** 2 < (1.6 * ancho) ** 2)


CARAS = {0: "east", 90: "south", 180: "west", 270: "north"}


def ventana(v, fondo, lado, y0, alto, g, luz=True, flores=False):
    """Dos de ancho, con el dintel en arco, alféizar volado y la lumbre detrás del vidrio. fondo: cuánto se entra en el muro; g: hacia dónde mira."""
    y, hueco = v.Y, (np.abs(lado) < 1) & (fondo > 0)
    alza = (y >= y0) & (y < y0 + alto)
    v.labrada((np.abs(lado) < 2) & (fondo > 0) & (fondo < 1) & (y >= y0 - 1) & (y <= y0 + alto))
    v.pinta(hueco & (fondo < 1) & alza, "air")
    for m, giro in ((-1, 270), (1, 90)):
        v.peldano(hueco & (fondo < 1) & (y == y0 + alto - 1) & (lado * m > 0), "stone_brick", CARAS[(g + giro) % 360], "top")
    v.peldano((np.abs(lado) < 2) & (fondo > -1) & (fondo < 0) & (y == y0 - 1), "stone_brick", CARAS[(g + 180) % 360], "top")
    v.pinta(hueco & (fondo > 1) & (fondo < 2) & alza, "yellow_stained_glass" if luz else "black_concrete")
    if luz:
        v.pinta(hueco & (fondo > 2) & (fondo < 3) & alza, "shroomlight")
    if flores:
        v.pinta((np.abs(lado) < 2) & (fondo > -1) & (fondo < 0) & (y == y0), ("potted_red_tulip", 2), ("potted_azalea_bush", 2), ("potted_oxeye_daisy", 1), ("potted_fern", 1))


def sitio(g, r, lado=0):
    a = math.radians(g)
    return r * math.cos(a) - lado * math.sin(a), r * math.sin(a) + lado * math.cos(a)


# --- El paisaje --------------------------------------------------------------------------------------------------
def al_paso(por, x, z):
    """A cuánto queda una línea que pasa por esos puntos."""
    d = np.full(np.broadcast(x, z).shape, 999.0)
    puntos = []
    p = np.array(por, float)
    q = np.vstack((2 * p[0] - p[1], p, 2 * p[-1] - p[-2]))
    for i in range(len(p) - 1):
        for u in np.linspace(0, 1, 9)[:-1]:
            a, b, c, e = q[i : i + 4]
            puntos.append(0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - e) * u * u + (3 * b - a - 3 * c + e) * u**3))
    for (ax, az), (bx, bz) in zip(puntos, puntos[1:]):
        t = np.clip(((x - ax) * (bx - ax) + (z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2), 0, 1)
        d = np.minimum(d, np.hypot(x - ax - t * (bx - ax), z - az - t * (bz - az)))
    return d


def relieve():
    """La altura del terreno en cada punto."""
    x, z = np.mgrid[-M:M, -M:M] + 0.5
    r, g = np.hypot(x, z), np.degrees(np.arctan2(z, x)) % 360
    p1, p2, p3 = plano(34, 5), plano(13, 6), plano(60, 7, 2)
    valle = 7 + 9 * p2 + suave((r - 62) / 30) * 10 * p1
    # Las montañas, en anillo: más altas detrás de la torre del homenaje, más bajas al sureste, por donde baja el río.
    fuerza = np.interp(g, (0, 40, 62, 95, 130, 180, 220, 270, 320, 360), (0.72, 0.55, 0.42, 0.5, 0.74, 0.85, 1, 1.1, 0.95, 0.72))
    nace = np.interp(g, (0, 90, 180, 225, 270, 315, 360), (68, 74, 72, 66, 54, 62, 68)) + 8 * (p2 - 0.5)
    cresta = (1 - np.abs(2 * p1 - 1)) ** 1.6 * 0.75 + p3 * 0.55
    anillo = suave((r - nace) / 34) * (1 - 0.75 * suave((r - 108) / 20))
    h = valle + anillo * fuerza * (14 + 92 * cresta) + anillo * 14 * (p2 - 0.5)
    # El cerro, llano y con sitio para las dos murallas; por el norte se une a la montaña.
    pie = 53 + 6 * np.exp(-((g - 270) / 24) ** 2) + 3 * (p2 - 0.5)
    cerro = suave(1 - (r - pie) / (7 + 5 * p1))
    h = np.maximum(h, h * (1 - cerro) + S * cerro)
    # El llano de la aldea, al otro lado del puente, y el camino que sale de ella hacia el collado.
    k = suave(1 - (np.hypot(x * 0.8, z - 94) - 21 + 3 * (p2 - 0.5)) / 9)
    h = h * (1 - k) + S * k
    k = suave(1 - (al_paso(CAMINO, x, z) - 4) / 9)
    h = h * (1 - k) + (S + np.clip((z - 113) * 0.4, 0, 6)) * k
    # El cortado de la cascada.
    a, l = -58 - x, np.abs(z + 46 + (x + 60) * 0.25)
    corte = suave(1 - (l - 9 - 6 * p2) / 9) * suave((a - 17) / 1.5) * suave((132 - r) / 20)
    h = h * (1 - corte) + np.maximum(h, 61) * corte
    rio = al_paso(RIO, x, z)
    cauce = 1.6 + np.maximum(0, rio - 3.5 - 3 * p2) ** 1.22
    h = np.minimum(h, cauce + (58 + np.maximum(0, a - 17) * 1.5) * suave((a - 17) / 1.5) * suave((26 - l - 6 * p1) / 16))
    return x, z, r, h, rio


def terreno(o):
    v = o.en(-M, M - 1, -M, M - 1)
    x, z, r, h, rio = relieve()
    gx, gz = np.gradient(h)
    cuesta = np.hypot(gx, gz)
    o.h, o.cuesta, o.rio = h, cuesta, rio
    col = lambda a: a[:, None, :]
    roca = (v.Y < col(h) + (o.n1 - 0.5) * 9 * col(np.clip(cuesta - 0.7, 0, 1.4)) + (o.n2 - 0.5) * 3 * col(np.clip(cuesta - 0.9, 0, 1))) & (v.R < 126.5)
    # Un cerro macizo bajo el patio, y nada de tierra por encima de él.
    roca = np.where((v.R < 50) & (v.Y >= S), False, roca | (v.R < 50) & (v.Y < S) & (v.Y > S - 6))
    # El canal de la cascada y su poza.
    eje = v.lleno(np.abs(v.Z + 46 + (v.X + 60) * 0.25))
    ancho = 3 + (o.n1 - 0.5)
    canal = (eje < 7) & (v.X < -75.5) & (v.X > -100)
    roca |= canal & (v.Y >= 44) & (v.Y < 60) | canal & ((eje >= ancho) | (v.X < -97)) & (v.Y >= 60) & (v.Y < 62 + o.n2 * 3)
    roca &= ~((eje < 6.5) & (v.X < -76) & (v.X > -97) & (v.Y >= 60) & ((eje < ancho) | (v.Y > 65)))
    roca &= ~((eje < 6.5) & (v.X > -76) & (v.X < -62) & (v.Y > 0))
    piel = superficie(roca)
    piel[:, 0] = False
    for _ in range(3):  # los materiales siguen la pendiente general, no la de cada bloque
        q = np.pad(cuesta, 1, mode="edge")
        cuesta = (q[1:-1, 1:-1] * 2 + q[2:, 1:-1] + q[:-2, 1:-1] + q[1:-1, 2:] + q[1:-1, :-2]) / 6
    v.pinta(piel, "stone")
    v.pinta(piel & (o.n2 > 0.62), "andesite")
    v.pinta(piel & (o.n1 + (S - v.Y) / 70 > 0.76), ("deepslate", 5), ("cobbled_deepslate", 1))
    arriba = np.zeros(roca.shape, bool)
    arriba[:, :-1] = roca[:, :-1] & ~roca[:, 1:]
    llano = arriba & (col(cuesta) < 2.2 + (o.n1 - 0.5) * 3)
    v.pinta(llano, "grass_block")
    v.pinta(llano & (o.n2 > 0.72) & (v.R > 54), ("podzol", 3), ("coarse_dirt", 1))
    v.pinta(llano & (o.n2 < 0.22), "moss_block")
    paso = v.lleno(col(al_paso(CAMINO, x, z)) < 2.6 + (o.n2 - 0.5) * 1.2)
    v.pinta(arriba & paso, ("gravel", 5), ("cobblestone", 1))
    # Nieve en lo alto; más abajo, solo en los rellanos.
    nieve = v.Y + (o.n1 - 0.5) * 26 - col(cuesta) * 3
    v.pinta(arriba & (nieve > 56), "snow_block")
    v.pinta(piel & ~arriba & (nieve > 62) & (col(cuesta) < 3.4), "snow_block")
    # El agua del río, con la orilla de grava.
    v.pinta(arriba & (v.Y <= AGUA + 1) & (col(rio) < 14), ("gravel", 3), ("sand", 1), ("coarse_dirt", 1), ("mossy_cobblestone", 1))
    cauce = ~roca & (v.Y <= AGUA) & (v.Y > 0) & (v.R < 122) & (col(h) <= AGUA + 1)
    v.pinta(cauce, "water")
    v.pinta(roca & (v.Y == 0) & (col(h) < AGUA + 3), "stone")
    v.pinta((v.Y == 0) & (v.R < 126) & (col(h) < 3), "gravel")
    o.roca = roca


def cascada(o):
    """El agua cae desde la montaña del noroeste. Todo el canal va encajado en la roca."""
    v = o.en(-104, -60, -62, -24, 0, 70)
    eje = v.Z + 46 + (v.X + 60) * 0.25
    ancho = 3 + (v.n1 - 0.5)
    v.pinta((np.abs(eje) < ancho) & (v.X < -76) & (v.X > -97) & (v.Y == 60), "water")
    v.pinta((np.abs(eje) < ancho) & (v.X > -76) & (v.X < -74) & (v.Y <= 60) & (v.Y > AGUA), "water[level=8]")
    v.pinta(v.aire() & (np.abs(eje) < 6.5) & (v.X > -76) & (v.X < -62) & (v.Y <= AGUA) & (v.Y > 0), "water")
    v.pinta((np.abs(eje) < 7) & (v.X > -77) & (v.X < -60) & (v.Y == 0), "gravel")


def abeto(o, x, y, z, alto, rng):
    for h in range(alto - 1):
        o.pon(x, y + h, z, "spruce_log")
    base = max(2, alto // 5)
    for h in range(base, alto + 1):
        k = alto - h  # desde la punta
        r = 0.4 + k * 0.17 + (k % 3) * 0.55
        n = math.ceil(r)
        for dx in range(-n, n + 1):
            for dz in range(-n, n + 1):
                d = math.hypot(dx, dz)
                if d <= r + 0.15 and (d < r - 0.8 or rng.random() < 0.82) and o.ver(x + dx, y + h, z + dz) == "air":
                    o.pon(x + dx, y + h, z + dz, "spruce_leaves[persistent=true]")


def bosque(o):
    rng = np.random.default_rng(21)
    libres = [(0, 94, 22), (0, 72, 10), (6, 110, 6), (6, 120, 6), (-70, -46, 17)]
    puestos = []
    for _ in range(16000):
        x, z = rng.uniform(-118, 118, 2)
        i, k = int(x + M), int(z + M)
        h, r = o.h[i, k], math.hypot(x, z)
        if not 57 < r < 118 or h > 74 or h < AGUA + 3 or o.cuesta[i, k] > 2.1 or o.rio[i, k] < 6 or abs(z + 19) < 7 and x < -30 or abs(x) < 5 and z > 30:
            continue
        if any(math.hypot(x - a, z - b) < q for a, b, q in libres):
            continue
        if any(abs(x - a) + abs(z - b) < 5 for a, b in puestos) or rng.random() > 0.35 + o.n1[i, 10, k]:
            continue
        y = math.floor(h)
        while y > 1 and not o.roca[i, y - 1, k]:
            y -= 1
        if y < AGUA + 2:
            continue
        puestos.append((x, z))
        abeto(o, x, y, z, int(rng.integers(8, 19) * (0.75 if h > 55 else 1)), rng)
        if len(puestos) >= 420:
            break
    print("abetos:", len(puestos))


# --- Los edificios ----------------------------------------------------------------------------------------------
def octogono(v):
    """La distancia al centro medida como un octógono, con lados al norte, al este, al sur y al oeste."""
    x, z = np.abs(v.X), np.abs(v.Z)
    return np.maximum(np.maximum(x, z), (x + z) * 0.7071)


def a_lo_largo(v):
    """Por dónde va uno dentro de su lado del octógono, desde el centro del lado; y si ese lado es de los inclinados."""
    x, z = np.abs(v.X), np.abs(v.Z)
    inclinado = (x + z) * 0.7071 > np.maximum(x, z)
    return np.where(inclinado, (x - z) * 0.7071, np.minimum(x, z)), inclinado


def suelo(o):
    """Caminos de losa que unen las cuatro puertas y, entre ellos, empedrado y hierba."""
    v = o.en(-30, 29, -30, 29, S - 1, S + 1)
    d, y = octogono(v), v.Y
    x, z = np.abs(v.X), np.abs(v.Z)
    p = v.lleno((d < 28) & (y == S))
    v.pinta((d < 28) & (y == S - 1), "stone")
    v.pinta(p, ("cobblestone", 5), ("andesite", 2), ("gravel", 1), ("tuff", 1))
    v.pinta(p & (v.n1 > 0.42), ("cobblestone", 2), ("mossy_cobblestone", 4), ("moss_block", 1))
    v.pinta(p & (v.n1 > 0.6), "grass_block")
    borde = 0.6 * (v.n2 - 0.5)
    v.piedra(p & ((x < 4 + borde) | (z < 4 + borde) | (d > 22.4 + borde) | (np.hypot(v.X, v.Z) < 9 + borde)))


def muralla(o):
    """Ocho lados iguales. En los inclinados, tres arcos apuntados sostienen el paso de ronda."""
    v = o.en(-40, 39, -40, 39, S - 10, ADARVE + 7)
    d, y = octogono(v), v.Y
    lado, inclinado = a_lo_largo(v)
    norte = (v.Z < -24) & (np.abs(v.X) < 11)
    base = FUERA + np.clip(np.floor((S + 5 - y) / 2) * 0.5, 0, 4)
    lienzo = v.lleno((d >= MURO) & (d < base) & (y < ADARVE) & ~norte)
    v.piedra(lienzo & ((d < MURO + 3) | (d > FUERA - 1.5) | (y == ADARVE - 1)))
    v.labrada((d >= FUERA) & (d < FUERA + 0.8) & (y == S + 7) & ~norte)
    # La arquería.
    t = np.abs((lado + 3.4) % 6.8 - 3.4)
    arco = ojiva(t, y, 2.35, S + 4.5) & inclinado & (np.abs(lado) < 10)
    delante = v.lleno((d >= 24.6) & (d < MURO) & (y > S) & (y < ADARVE) & ~norte)
    v.piedra(delante & ~arco)
    v.labrada(delante & ~arco & ojiva(t, y, 3.3, S + 4.5) & inclinado & (np.abs(lado) < 10.4) & (y >= S + 4))
    v.oscura(delante & ~arco & (y < S + 3))
    v.pinta(lienzo & arco & (d < 27.6) & (y > S), "air")
    v.oscura(lienzo & arco & (d >= 27.6) & (d < 29) & (y > S))
    v.piedra(v.lleno((d >= 24.6) & (d < 27.6) & (y == S) & ~norte))
    v.labrada((d >= 24) & (d < 24.7) & (y == ADARVE - 1) & ~norte & ~inclinado)
    # El paso de ronda, con su peto por dentro y sus almenas por fuera.
    v.piedra((d >= 24.6) & (d < FUERA) & (y == ADARVE) & ~norte)
    v.pinta((d >= 27) & (d < 31.6) & (y == ADARVE) & ~norte, ("stone_bricks", 2), ("andesite", 1))
    v.piedra((d >= 24.6) & (d < 25.9) & (y == ADARVE + 1) & ~norte)
    v.pinta((d >= 24.6) & (d < 25.9) & (y == ADARVE + 2) & ~norte, "stone_brick_slab[type=bottom]")
    v.piedra((d >= 24.6) & (d < 25.9) & (y == ADARVE + 2) & ~norte & (np.floor(lado + 0.5) % 4 < 2))
    vuelo = (d >= FUERA - 0.6) & (d < FUERA + 1) & ~norte
    v.labrada(vuelo & (d >= FUERA) & (y == ADARVE - 1))
    v.piedra(vuelo & ((y == ADARVE) | (y == ADARVE + 1)))
    v.piedra(vuelo & (y >= ADARVE + 2) & (y < ADARVE + 4) & (np.floor(lado + 0.5) % 4 < 2))
    v.pinta(v.aire() & vuelo & (y > ADARVE + 1) & (y < ADARVE + 7), "barrier")
    # Un farol colgado en cada arco.
    for mx in (-1, 1):
        for mz in (-1, 1):
            for q in (-6.8, 0, 6.8):
                a, b = (26.4 + q) * 0.7071, (26.4 - q) * 0.7071
                x, z = math.floor(mx * a), math.floor(mz * b)
                for h in range(S + 9, S + 5, -1):
                    if o.ver(x, h, z) == "air":
                        o.pon(x, h, z, "lantern[hanging=true]" if h == S + 6 else "iron_chain[axis=y]")


def torre(o, x, z, h, alto, y0=S, pie=S - 12, bandera=False):
    """Una torre redonda: zócalo, cordones, ventanas, un último piso volado sobre ménsulas y el chapitel. h: su radio."""
    r = h + 0.6
    fin = math.ceil(4.4 * r)
    v = o.cerca(x, z, h + 4, pie, y0 + alto + fin + 9)
    y, d = v.Y, np.hypot(v.X - x, v.Z - z)
    vuelta = np.degrees(np.arctan2(v.Z - z, v.X - x)) % 360
    y1 = y0 + alto
    v.piedra((d < r) & (d > r - 2.6) & (y >= pie) & (y < y1))
    v.pinta((d < r - 2.6) & (y >= pie) & (y < y1), "stone")
    v.oscura((d < r + 0.9) & (y >= pie) & (y < y0 + 2) & (d > r - 1.2))
    v.oscura((d < r + 0.4) & (y == y0 + 2) & (d > r - 1.2))
    if alto > 18:
        v.labrada((d < r + 0.45) & (d > r - 1) & (y == y0 + 12))
    # El piso volado: ménsulas de una en una, cordón, muro con ventanas y otro cordón.
    volado = (d < r + 1) & (d > r - 1.6)
    v.labrada(volado & (y == y1 - 8) & (np.floor(vuelta / 15) % 2 == 0))
    v.labrada(volado & (y == y1 - 7))
    v.piedra(volado & (y > y1 - 7) & (y < y1 - 1))
    v.labrada((d < r + 1.6) & (d > r - 1.6) & (y == y1 - 1))
    for g in CARAS:
        f, l = v.hacia(g, x, z)
        ventana(v, r + 0.9 - f, l, y1 - 5, 3, g, flores=alto > 18)
        if alto > 18:
            ventana(v, r - 0.1 - f, l, y0 + 15 if alto < 30 else y0 + 17, 3, g)
    v.chapitel(x, z, r + 2.4, y1, fin)
    if bandera:
        ondea(o, x, y1 + fin, z)
    else:
        o.pon(x, y1 + fin, z, "lightning_rod[facing=up]")


def ondea(o, x, y, z):
    """Una bandera al viento, con su mástil."""
    for h in range(6):
        o.pon(x, y + h, z, "dark_oak_fence")
    for i, (dy, dz) in enumerate(((0, 0), (0, 0), (0, 1), (-1, 1), (-1, 1))):
        for h in (3, 4, 5):
            o.pon(x + 1 + i, y + h + dy, z + dz, "yellow_wool" if h == 3 else "red_wool")


def chimenea(o, x, z, y0, y1):
    """Con la lumbre hundida en la boca: solo se ve el humo."""
    v = o.cerca(x, z, 2, y0, y1 + 2)
    d = np.maximum(np.abs(v.X - x - 0.5), np.abs(v.Z - z - 0.5))
    v.pinta((d < 1.1) & (v.Y < y1), ("cobblestone", 3), ("stone_bricks", 2), ("andesite", 1))
    v.labrada((d < 1.1) & (v.Y == y1) & (d > 0.5))
    o.pon(x, y1, z, "air")
    o.pon(x, y1 - 1, z, "campfire[lit=true]")


def buhardilla(v, fondo, lado, y0, g):
    """Una ventana que asoma del tejado, con su tejadillo."""
    y, l = v.Y, np.abs(lado)
    dentro = (fondo > 0) & (fondo < 5)
    v.piedra(dentro & (l < 2) & (y >= y0) & (y < y0 + 3))
    v.pinta(dentro & (fondo < 1) & (l < 1) & (y > y0) & (y < y0 + 3), "yellow_stained_glass")
    v.pinta(dentro & (fondo > 1) & (fondo < 2) & (l < 1) & (y > y0) & (y < y0 + 3), "shroomlight")
    alero = (fondo > -1) & (fondo < 6)
    for m, giro in ((-1, 90), (1, 270)):
        cara = CARAS[(g + giro) % 360]
        for k in range(3):
            v.peldano(alero & (lado * m > 2 - k) & (lado * m < 3 - k) & (y == y0 + 2 + k), "deepslate_tile", cara)
    v.teja(alero & (l < 1) & (y == y0 + 3) & (fondo > 0))
    v.teja(alero & (l < 2) & (y == y0 + 3) & (fondo > 0) & (l > 1))


def puerta(o, g):
    """Una puerta de la tropa: cuerpo macizo entre dos pilares, arco, reja, ventanas iguales y tejado. El paso de ronda la cruza por dentro."""
    x, z = sitio(g, 29)
    v = o.cerca(x, z, 14, S - 6, ADARVE + 26)
    fuera, lado = v.hacia(g)
    y, l = v.Y, np.abs(lado)
    arco = lambda r, y0: np.hypot(lado, np.maximum(0, y - y0)) < r
    y1 = ADARVE + 8
    cuerpo = v.lleno((l < 8) & (fuera > 25) & (fuera < 35) & (y >= S - 5) & (y < y1))
    v.pinta(cuerpo, "air")
    v.piedra(cuerpo & ((l > 7) | (fuera < 27) | (fuera > 33) | (y < ADARVE + 1)))
    v.oscura(cuerpo & (y < S + 3) & ((l > 7) | (fuera < 26) | (fuera > 34)))
    v.madera(cuerpo & (y == y1 - 1) & (l < 7) & (fuera > 26) & (fuera < 34))
    # El arco de paso del adarve, de lado a lado, con la sala alumbrada.
    v.labrada(cuerpo & (l > 7) & (np.abs(fuera - 29.5) < 3) & (y > ADARVE) & (y < ADARVE + 5))
    v.pinta(cuerpo & (l > 7) & (np.abs(fuera - 29.5) < 2) & (y > ADARVE) & (y < ADARVE + 4), "air")
    for m in (-5, 0, 5):
        ventana(v, fuera - 25, lado - m, ADARVE + 3, 3, (g + 180) % 360, flores=True)
        ventana(v, 35 - fuera, lado - m, ADARVE + 3, 3, g)
    v.pinta((l < 7) & (fuera > 27) & (fuera < 33) & (y > ADARVE) & (y < y1 - 1), "air")
    for m in (-4, 4):
        px, pz = sitio(g, 29.5, m)
        o.pon(px, y1 - 2, pz, "lantern[hanging=true]")
    # Los pilares que enmarcan el arco, y la cornisa que los une.
    pilar = v.lleno((l > 5) & (l < 8) & (fuera > 23) & (fuera <= 25) & (y > S) & (y < ADARVE))
    v.piedra(pilar)
    v.oscura(pilar & (y < S + 3))
    v.labrada(pilar & ((y == S + 3) | (y == ADARVE - 1)))
    v.labrada((l < 8) & (fuera > 24) & (fuera < 25) & (y == ADARVE))
    v.labrada(cuerpo & ((fuera < 26) | (fuera > 34) | (l > 7)) & (y == ADARVE + 1) & ~((l > 7) & (np.abs(fuera - 29.5) < 2)))
    a, b = sorted((sitio(g, 25)[0 if g % 180 == 0 else 1], sitio(g, 35)[0 if g % 180 == 0 else 1]))
    caja = (round(a), round(b), -8, 8) if g % 180 == 0 else (-8, 8, round(a), round(b))
    v.cornisa(caja, y1 - 1)
    v.tejado((caja[0] - 1, caja[1] + 1, caja[2] - 1, caja[3] + 1), y1)
    for m in (-3.5, 3.5):
        buhardilla(v, fuera - 25, lado - m, y1 + 1, (g + 180) % 360)
        buhardilla(v, 35 - fuera, lado - m, y1 + 1, g)
    px, pz = sitio(g, 32.5, 5.5)
    chimenea(o, math.floor(px), math.floor(pz), y1 + 1, y1 + 11)
    # El hueco, el arco de dovelas y la bóveda oscura; por detrás no se ve la salida.
    v.oscura((fuera > 25) & (fuera < FUERA) & arco(4, S + 4.5) & (y > S) & (y < ADARVE - 1))
    v.labrada((fuera > 24) & (fuera < 25) & arco(5, S + 4.5) & (y > S) & (l < 5))
    v.pinta((fuera > 24) & (fuera < 25) & arco(4, S + 4.5) & (y > S), "air")
    v.pinta((fuera > 25) & (fuera < FUERA - 1.5) & arco(3, S + 4.5) & (y > S), "air")
    v.pinta((fuera > 24) & (fuera < FUERA) & (l < 4) & (y == S), "stone_bricks")
    v.pinta((fuera >= FUERA - 1.5) & (fuera < FUERA) & arco(3.4, S + 4.5) & (y > S), "black_concrete")
    # Por fuera, el portón de madera cerrado, con el mismo arco.
    v.labrada((fuera > 34) & (fuera < 35) & arco(4.1, S + 4.5) & (y >= S))
    v.pinta((fuera > 34) & (fuera < 35) & arco(3.1, S + 4.5) & (y >= S), "air")
    v.pinta((fuera > 33) & (fuera < 34) & arco(3.1, S + 4.5) & (y >= S), ("dark_oak_planks", 1))
    v.pinta((fuera > 33) & (fuera < 34) & arco(3.1, S + 4.5) & ((y == S + 1) | (y == S + 5)), "stripped_dark_oak_wood")
    for m in (-7, 5):
        px, pz = sitio(g, 22.5, m + 0.5)
        estandarte(o, px if g % 180 == 0 else min(sitio(g, 22.5, m + 0.5)[0], sitio(g, 22.5, m + 1.5)[0]), ADARVE - 1, pz if g % 180 else min(sitio(g, 22.5, m + 0.5)[1], sitio(g, 22.5, m + 1.5)[1]), CARAS[(g + 180) % 360])
    # La reja: siempre los mismos bloques, los de la partida.
    reja = v.lleno((fuera > MURO - 1.1) & (fuera < MURO - 0.05) & arco(3, S + 4.5) & (y > S))
    i, h, k = np.nonzero(reja)
    return [[int(v.X.flat[a] - 0.5), int(v.Y.flat[b]), int(v.Z.flat[c] - 0.5)] for a, b, c in zip(i, h, k)]


def homenaje(o):
    """La casa del rey ocupa el lado norte: la portada, el cuerpo de las tres ventanas y, detrás, la torre del homenaje."""
    v = o.en(-24, 23, -64, -14, S - 12, ALTO)
    x, z, y = v.X, v.Z, v.Y
    ax = np.abs(x)
    # La torre del homenaje.
    zc, h, y1 = -46, 10, S + 48
    a, b = ax, np.abs(z - zc)
    d = np.maximum(a, b)
    v.piedra((d < h) & (d > h - 3) & (y >= S - 12) & (y < y1))
    v.pinta((d < h - 3) & ((y == S + 30) | (y == y1 - 1)), "dark_oak_planks")
    v.oscura((d < h + 1) & (d > h - 1) & (y >= S - 12) & (y < S + 3))
    v.labrada((a > h - 1) & (b > h - 1) & (d < h) & (y >= S + 3) & (np.floor((y - S) / 2) % 2 == 0) & (y < y1))
    for k in (S + 12, S + 32, S + 41):
        v.labrada((d < h) & (d > h - 1) & (y == k))
    for g in CARAS:
        f, l = v.hacia(g, 0, zc)
        for m in (-5, 0, 5):
            ventana(v, h - f, l - m, S + 35, 4, g)
            ventana(v, h - f, l - m, S + 43, 3, g)
            if g != 90:
                ventana(v, h - f, l - m, S + 17, 4, g)
    v.cornisa((-h, h, zc - h, zc + h), y1 - 1)
    cima = v.tejado((-h - 1, h + 1, zc - h - 1, zc + h + 1), y1, 3)
    ondea(o, 0, cima + 1, zc)
    for m in (-h, h):  # una garita redonda en cada esquina
        for n in (-h, h):
            garita(o, m, zc + n, S + 33, y1 + 1)
    for m in (-1, 0):
        for n in (-1, 0):
            o.pon(m, cima, zc + n, "polished_deepslate")
    # El cuerpo de delante, tan ancho como el lado de la muralla.
    y1 = S + 28
    frente = v.lleno((ax < 11) & (z > -37) & (z < F + 1) & (y >= S - 6) & (y < y1))
    hondo = np.minimum(np.minimum(11 - ax, F + 1 - z), z + 37)
    v.piedra(frente & (hondo < 3))
    v.pinta(frente & (hondo > 3) & (y > S + 12), "air")
    v.oscura(frente & (hondo < 1) & (y < S + 3))
    v.labrada(frente & (ax > 10) & (z > F) & (y >= S + 3) & (np.floor((y - S) / 2) % 2 == 0))
    v.labrada(frente & (hondo < 1) & (y == S + 18))
    for m in (-6, 0, 6):
        ventana(v, F + 1 - z, x - m, S + 20, 6, 90)
    # Contrafuertes entre las ventanas, hasta la cornisa.
    for m in (-10, -3, 3, 10):
        pie = v.lleno((np.abs(x - m) < 1) & (z > F + 1) & (z < F + 2) & (y > (S + 18 if abs(m) < 7 else S)) & (y < y1 - 1))
        v.piedra(pie)
        v.oscura(pie & (y < S + 3))
        v.labrada(pie & ((y == S + 18) | (y == y1 - 2) | (y == S + 9)))
    for m in (-6, 0, 6):  # el arco que corona cada ventana
        aro = v.lleno(ojiva(x - m, y, 2.6, S + 24) & ~ojiva(x - m, y, 1.6, S + 24) & (z > F + 1) & (z < F + 2) & (y > S + 23) & (y < y1))
        v.labrada(aro)
    v.oscura(frente & (hondo < 1) & (y == S + 13) & (ax > 7))
    for m in (-1, 1):
        estandarte(o, m * 8 - 1 + (m < 0), S + 17, F + 1, "south")
    for m in (-10, -3, 3, 10):
        gargola(o, m, S + 22, F + 2)
    for m in (-15, 15):
        gargola(o, m, S + 26, -29)
    v.cornisa((-11, 11, -37, F + 1), y1 - 1)
    v.tejado((-12, 12, -38, F + 2), y1)
    for m in (-6, 0, 6):
        buhardilla(v, F + 1 - z, x - m, y1 + 1, 90)
        cristal = (np.abs(x - m) < 1) & (z > F - 1) & (z < F)
        v.pinta(cristal & (y == S + 25), "red_stained_glass")
        v.pinta(cristal & ((y == S + 22) | (y == S + 24)), "orange_stained_glass")
    for m in (-9, 8):
        chimenea(o, m, -33, y1 + 2, y1 + 13)
    # La portada: cuatro arcos, cada uno más hondo, bajo su propio tejado a dos aguas.
    porche = v.lleno((ax < 7) & (z > F + 1) & (z < F + 4) & (y > S) & (y < S + 10 + (7 - ax)))
    v.piedra(porche)
    v.oscura(porche & (y < S + 3) & (ax > 6))
    v.labrada(porche & (ax > 6) & (y == S + 9))
    for k in range(4):
        w = 3.05 + k * 0.98
        capa = (z > F + k) & (z < F + k + 1)
        aro = v.lleno(ojiva(x, y, w + 1, S + 5.5) & ~ojiva(x, y, w, S + 5.5) & capa & (y > S))
        v.labrada(aro) if k % 2 else v.oscura(aro)
        v.pinta(ojiva(x, y, w, S + 5.5) & capa & (y > S), "air")
    v.tejado((-8, 8, F + 1, F + 5), S + 10, 1, "z")
    # El túnel del rey: seis de ancho y nueve de alto, con la reja en la fachada.
    v.oscura((ax < 4.2) & (y >= S) & (y < S + 11) & (z > F - 18) & (z < F + 1))
    v.pinta((ax < 3.1) & (y > S) & (y < S + 10) & (z > F - 17) & (z < F + 1), "air")
    v.pinta((ax < 4.1) & (y == S) & (z > F - 18) & (z < F + 4), "stone_bricks")
    v.pinta((ax < 3.1) & (y > S) & (y < S + 10) & (z > F - 18) & (z < F - 17), "black_concrete")
    for q in range(F - 14, F - 2, 4):
        for m in (-4, 3):
            o.pon(m, S + 5, q, "shroomlight")
    # Dos braseros a los lados de la entrada y las puertas del paso de ronda.
    for m in (-1, 1):
        brasero(o, m * 9, -19)
        v.labrada((m * x > 11) & (m * x < 12) & (np.abs(z + 29.5) < 2) & (y > ADARVE) & (y < ADARVE + 5))
        v.madera((m * x > 11) & (m * x < 12) & (np.abs(z + 29.5) < 1) & (y > ADARVE) & (y < ADARVE + 4))


def garita(o, x, z, y0, y1):
    """Una torrecilla redonda que vuela de una esquina."""
    v = o.cerca(x, z, 6, y0 - 5, y1 + 16)
    d, y = np.hypot(v.X - x, v.Z - z), v.Y
    v.labrada((d < 0.9 + (y - y0 + 5) * 0.45) & (y >= y0 - 5) & (y < y0))
    v.piedra((d < 3) & (y >= y0) & (y < y1))
    v.labrada((d < 3.5) & ((y == y0) | (y == y1 - 1)))
    for g in CARAS:
        f, l = v.hacia(g, x, z)
        v.pinta((f > 2) & (f < 3.4) & (np.abs(l) < 1) & (y > y1 - 6) & (y < y1 - 2), "yellow_stained_glass")
        v.pinta((f > 1) & (f < 2) & (np.abs(l) < 1) & (y > y1 - 6) & (y < y1 - 2), "shroomlight")
    v.chapitel(x, z, 4.4, y1, 14)
    o.pon(x, y1 + 14, z, "lightning_rod[facing=up]")


def estandarte(o, x, y, z, cara):
    """Una colgadura con la corona y las espadas, pegada al muro y por encima de las cabezas. Ocupa dos bloques de ancho. cara: hacia dónde mira."""
    x, z = math.floor(x), math.floor(z)
    de_lado = cara in ("north", "south")
    o.piezas.append(("estandarte", x + (1 if de_lado else 0.5), y - 5.1, z + (0.5 if de_lado else 1), GIRO[cara]))


def gargola(o, x, y, z):
    """Mira al sur, con la espalda en el muro que hay en esa z."""
    o.piezas.append(("gargola", x, y, z + 2, 0))


def brasero(o, x, z):
    v = o.cerca(x, z, 3, S, S + 6)
    d, y = np.maximum(np.abs(v.X - x), np.abs(v.Z - z)), v.Y
    v.pinta((d < 1.6) & (y == S + 1), OBRA.format("piedra"))
    v.pinta((d < 1.1) & ((y == S + 2) | (y == S + 3)), OBRA.format("hierro"))
    v.pinta((d < 1.1) & (y == S + 4), "campfire[lit=true]")
    o.piezas.append(("brasero", x, S + 1, z, 0))


def patio(o):
    """Lo justo para cubrirse, en las cuatro esquinas del empedrado: dos pozos y dos pilas de provisiones. El centro, libre."""
    for x, z in ((14, 14), (-14, -13)):
        v = o.cerca(x, z, 4, S - 1, S + 8)
        a, b, y = np.abs(v.X - x), np.abs(v.Z - z), v.Y
        d = np.maximum(a, b)
        v.pinta((d < 2) & (y > S) & (y < S + 3), OBRA.format("piedra"))
        v.pinta((d < 1) & (y >= S) & (y < S + 2), "water")
        v.pinta((d < 1) & (y == S + 2), "air")
        v.pinta((d < 3) & (y >= S + 6) & (y < S + 8) & (d < 3 - (y - S - 6)), OBRA.format("hierro"))
        o.piezas.append(("pozo", x, S + 1, z, 0 if z < 0 else 180))
    for x, z in ((14, -13), (-14, 14)):
        for i, k, h, que in ((-2, -1, 2, "tablas"), (-1, -1, 1, "tablas"), (-2, 0, 1, "tablas"), (0, 0, 2, "oro"), (1, 0, 1, "oro"), (0, 1, 1, "oro"), (1, 1, 1, "crema"), (-1, 0, 1, "crema")):
            for q in range(h):
                # El frente de la pieza mira al norte: girada, los bloques giran con ella.
                a, b = (x + i, z + k) if z > 0 else (x - 1 - i, z - k)
                o.pon(a, S + 1 + q, b, OBRA.format(que))
        o.piezas.append(("provisiones", x, S + 1, z + 0.5, 180 if z > 0 else 0))
    talleres(o)
    for x, z in ((9, 21), (-9, 21), (21, 9), (21, -9), (-21, 9), (-21, -9)):
        brasero(o, x, z)


#: Las tribunas: a cuántos bloques del centro están la barandilla, los asientos y los pasillos, medidos hacia el lado inclinado.
TRAMO = 5.6


def tribunas(o):
    """El sitio del público: cuatro galerías de madera colgadas de los lados inclinados, al nivel del paso de ronda y sobre los talleres. Desde cada asiento se ve el patio (pruebas/vista_gradas.py)."""
    v = o.en(-34, 33, -34, 33, S, ADARVE + 9)
    lado, inclinado = a_lo_largo(v)
    d, y, q = (np.abs(v.X) + np.abs(v.Z)) * 0.7071, v.Y, np.abs(lado)
    ancho = inclinado & (q < TRAMO * 1.5 + 0.2)
    v.pinta(ancho & (d >= 21.7) & (d < 26.6) & (y > ADARVE) & (y < ADARVE + 7), "air")  # el peto
    v.pinta(ancho & (d >= 21.7) & (d < 24.7) & (y == ADARVE), OBRA.format("tablas"))
    fuera = inclinado & (q < TRAMO * 1.5 + 1.2) & (d < 24.7) & ((d >= 20.9) & (d < 21.7) | (d >= 21.7) & ~ancho)
    v.pinta(v.aire() & fuera & (y > ADARVE) & (y < ADARVE + 3), "barrier")
    v.pinta(ancho & (d >= 22.3) & (d < 23.3) & (y == ADARVE + 1), "spruce_slab[type=bottom]")
    o.asientos = []
    for mx, mz in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
        sitio = lambda d, q: (mx * (d + q) * 0.7071, mz * (d - q) * 0.7071)
        giro = math.degrees(math.atan2(mx, -mz))
        for k in (-1, 0, 1):
            x, z = sitio(24, k * TRAMO)
            o.piezas.append(("tribuna_roja" if mx * mz > 0 else "tribuna_azul", x, ADARVE + 1.02 - 14 * TRAMO / 48, z, giro))
            for h in (-17.4, -5.8, 5.8, 17.4):
                w = k * TRAMO + h * TRAMO / 48
                (a, b), (c, e) = sitio(22.65, w), sitio(24.6, w)
                o.asientos.append([round(t, 2) for t in (a, ADARVE + 1.56, b, c, ADARVE + 1, e)])


def talleres(o):
    """Cada arco de la muralla es un taller, con su toldo: la gente de la fortaleza ha salido corriendo, pero sus cosas siguen ahí."""
    v = o.en(-26, 25, -26, 25, S, ADARVE)
    d, y = octogono(v), v.Y
    cosas = (("fragua", "hierro"), ("armero", "tablas"), ("fruteria", "tablas"), ("panaderia", "piedra"), ("escribania", "tablas"), ("telas", "crema"))
    n = 0
    for mx, mz in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
        for q in (-6.8, 0, 6.8):
            cual, material = cosas[n % 6]
            x, z = mx * (26.9 + q) * 0.7071, mz * (26.9 - q) * 0.7071
            o.piezas.append((cual, x, S + 1, z, math.degrees(math.atan2(mx, -mz))))
            hondo, ancho = ((v.X - x) * mx + (v.Z - z) * mz) * 0.7071, ((v.X - x) * mx - (v.Z - z) * mz) * 0.7071
            v.pinta(v.lleno((np.abs(hondo) < 0.75) & (np.abs(ancho) < 2.2) & (y > S) & (y < S + 3) & v.aire()), OBRA.format(material))
            a, b = (24.6 - 1.2 + q) * 0.7071, (24.6 - 1.2 - q) * 0.7071
            o.piezas.append(("toldo_rojo" if mx * mz > 0 else "toldo_azul", mx * a, S + 7.2, mz * b, math.degrees(math.atan2(mx, -mz))))
            n += 1


def frutal(o, x, z, alto, rng, hojas="cherry_leaves[persistent=true]", tronco="cherry_log[axis=y]"):
    """Un árbol de copa redonda, con las ramas dentro."""
    y = S
    while y > S - 6 and o.ver(x, y - 1, z) == "air":
        y -= 1
    for h in range(alto):
        o.pon(x, y + h, z, tronco)
    for cx, cy, cz, r in [(0, alto + 0.6, 0, 2.6)] + [(rng.uniform(-1.8, 1.8), alto - rng.uniform(0, 1.2), rng.uniform(-1.8, 1.8), rng.uniform(1.5, 2.3)) for _ in range(4)]:
        for i in range(-5, 6):
            for k in range(-5, 6):
                for h in range(-4, 5):
                    d = math.sqrt((i - cx) ** 2 + (k - cz) ** 2 + (h * 1.1) ** 2)
                    if d < r and rng.random() < 0.95 and o.ver(x + i, y + round(cy) + h, z + k) == "air":
                        o.pon(x + i, y + round(cy) + h, z + k, hojas)


def huerto(o, x0, x1, z0, z1, siembra):
    """Un bancal cercado, con el agua en medio."""
    v = o.en(x0, x1, z0, z1, S - 4, S + 3)
    x, z, y = np.floor(v.X), np.floor(v.Z), v.Y
    borde = (x == x0) | (x == x1) | (z == z0) | (z == z1)
    v.pinta(y < S - 1, "dirt")
    v.pinta(y >= S, "air")
    v.pinta((y == S - 1) & borde, "coarse_dirt")
    v.pinta((y == S - 1) & ~borde, "farmland[moisture=7]")
    v.pinta((y == S) & borde, "spruce_fence")
    v.pinta((y == S) & ~borde, *[(b, 1) for b in siembra])
    o.pon((x0 + x1) // 2, S - 1, (z0 + z1) // 2, "water")
    o.pon((x0 + x1) // 2, S, (z0 + z1) // 2, "air")


def hiedra(o):
    """Enredaderas por manchas, siempre pegadas a un muro. En el patio empiezan altas, para que nadie trepe."""
    v = o.en(-56, 56, -66, 56, S - 12, S + 34)
    d, y = octogono(v), v.Y
    muros = np.isin(v.W, [i for i, b in enumerate(o.paleta) if b in ("stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "tuff_bricks", "deepslate_bricks", "andesite", "polished_andesite", "cobblestone", "mossy_cobblestone")])
    campo = (v.n1 * 0.55 + v.n2 * 0.45) + (v.azar - 0.5) * 0.1 - np.clip((y - S - 14) / 90, 0, 1)
    sitio_ = v.aire() & (campo > 0.585) & np.where(d < 24.6, y >= S + 7, d > FUERA)
    puestas = np.zeros(v.W.shape, bool)
    for eje, paso, cara in ((0, 1, "east"), (0, -1, "west"), (2, 1, "south"), (2, -1, "north")):
        vecino = np.roll(muros, -paso, eje)
        aqui = sitio_ & vecino & ~puestas
        v.pinta(aqui, f"vine[{cara}=true]")
        puestas |= aqui


def flora(o):
    """Hierba, helechos y flores donde hay tierra, a corros."""
    tierra = np.isin(o.W, [o.id("grass_block"), o.id("moss_block")])
    libre = np.zeros(o.W.shape, bool)
    libre[:, 1:] = tierra[:, :-1] & (o.W[:, 1:] == 0)
    x, z = np.mgrid[-M:M, -M:M] + 0.5
    corro, color = plano(11, 41)[:, None, :], plano(19, 42)[:, None, :]
    lejos = np.hypot(x, z)[:, None, :]
    azar = np.random.default_rng(43).random(o.W.shape)
    cual = np.random.default_rng(44).random(o.W.shape)
    denso = np.where(lejos < 58, 0.34, 0.2) + (corro - 0.5) * 0.5
    pon = lambda m, b: o.W.__setitem__(m & libre & (azar < denso), o.id(b))
    pon(cual < 2, "short_grass")
    pon(cual < 0.16, "fern")
    flor = corro > 0.52
    for i, b in enumerate(("poppy", "oxeye_daisy", "cornflower", "dandelion", "allium")):
        pon(flor & (color > 0.3 + i * 0.09) & (color <= 0.39 + i * 0.09) & (cual > 0.55), b)
    pon((cual > 0.965) & (lejos > 34), "bush")
    pon((cual > 0.94) & (cual <= 0.965) & (lejos > 34), "firefly_bush")


def contramuralla(o):
    """La segunda muralla, más baja, con su camino por dentro y su puerta al puente."""
    v = o.en(-54, 53, -54, 53, S - 16, S + 9)
    d, y = octogono(v), v.Y
    lado, _ = a_lo_largo(v)
    fuera, dentro, alto = 48, 45.4, S + 5
    casa = (np.abs(v.X) < 10) & (v.Z < 0)
    v.piedra((d >= dentro) & (d < fuera + np.clip((S - y) * 0.12, 0, 2)) & (y >= S - 14) & (y < alto) & ~casa)
    v.pinta((d >= dentro) & (d < fuera - 1) & (y == alto - 1) & ~casa, ("stone_bricks", 2), ("andesite", 1))
    v.labrada((d >= fuera) & (d < fuera + 0.8) & (y == alto - 1) & ~casa)
    v.piedra((d >= fuera - 1) & (d < fuera) & (y == alto) & ~casa)
    v.piedra((d >= fuera - 1) & (d < fuera) & (y > alto) & (y < alto + 2) & (np.floor(lado + 0.5) % 4 < 2) & ~casa)
    # El camino que la recorre, y el que baja de cada puerta.
    tierra = (y == S - 1) & (d > FUERA + 2)
    v.pinta(tierra & (d > 38) & (d < 42) & ~casa, ("gravel", 5), ("cobblestone", 1))
    v.pinta(tierra & (d < 42) & ((np.abs(v.X) < 3) & (v.Z > 0) | (np.abs(v.Z) < 3)), ("gravel", 5), ("cobblestone", 1))
    v.pinta(tierra & (d < 50) & (np.abs(v.X) < 3) & (v.Z > 0), ("cobblestone", 1), ("stone_bricks", 2))
    # Cobertizos contra el muro, en los lados este y oeste.
    for m in (-1, 1):
        x = m * v.X
        for z0, z1 in ((-15, -5), (5, 15)):
            w = (v.Z > z0) & (v.Z < z1)
            for k in range(3):
                v.peldano(w & (x > 42 + k) & (x < 43 + k) & (y == S + 3 + k), "deepslate_tile", "east" if m > 0 else "west")
            for q in range(z0, z1, 3):
                v.pinta((v.Z > q) & (v.Z < q + 1) & (x > 43) & (x < 44) & (y >= S) & (y < S + 4), "stripped_dark_oak_log")
            v.pinta((v.Z > z0 + 1) & (v.Z < z1 - 1) & (x > 44) & (x < 45.4) & (y == S) & (np.floor(v.Z) % 4 < 2), "hay_block[axis=y]")
    for x, z in ((47, 20), (47, -20), (-47, 20), (-47, -20), (20, 47), (-20, 47), (20, -47), (-20, -47)):
        torre(o, x, z, 3, 14, pie=S - 16)
    rng = np.random.default_rng(12)
    for mx in (-1, 1):
        for mz in (-1, 1):
            for q in (-10, -3, 4, 11):
                frutal(o, math.floor(mx * (43.4 + q) * 0.7071), math.floor(mz * (43.4 - q) * 0.7071), int(rng.integers(4, 7)), rng)
    huerto(o, 8, 15, 41, 44, ("wheat[age=7]", "wheat[age=6]", "carrots[age=7]"))
    huerto(o, -16, -9, 41, 44, ("beetroots[age=3]", "potatoes[age=7]", "carrots[age=7]"))
    # La puerta del puente.
    v = o.en(-10, 9, 40, 54, S - 14, S + 30)
    x, z, y = np.abs(v.X), v.Z, v.Y
    cuerpo = v.lleno((x < 7) & (z > 43) & (z < 51) & (y >= S - 14) & (y < S + 13))
    v.piedra(cuerpo)
    v.oscura(cuerpo & (y >= S) & (y < S + 3) & ((x > 6) | (z < 44) | (z > 50)))
    v.labrada(cuerpo & (x > 6) & ((z < 44) | (z > 50)) & (y >= S + 3) & (np.floor((y - S) / 2) % 2 == 0))
    v.labrada(cuerpo & np.asarray(np.hypot(v.X, np.maximum(0, y - S - 3.5)) < 4) & (y >= S))
    v.pinta(cuerpo & (np.hypot(v.X, np.maximum(0, y - S - 3.5)) < 3) & (y >= S), "air")
    v.oscura(cuerpo & (z > 44) & (z < 50) & (np.hypot(v.X, np.maximum(0, y - S - 3.5)) < 4) & (np.hypot(v.X, np.maximum(0, y - S - 3.5)) >= 3) & (y >= S))
    v.piedra(cuerpo & (x < 3) & (y == S - 1))
    ventana(v, z - 43, v.X, S + 9, 3, 270)
    ventana(v, 51 - z, v.X, S + 9, 3, 90)
    v.cornisa((-7, 7, 43, 51), S + 12)
    v.tejado((-8, 8, 42, 52), S + 13)


def puente(o):
    """Entero, de la puerta de la contramuralla a la aldea: cuatro arcos iguales."""
    v = o.en(-8, 7, 48, 88, 0, S + 4)
    x, z, y = np.abs(v.X), v.Z, v.Y
    t = (z - 51) % 9 - 4.5
    tramo = (z > 50) & (z < 87)
    hueco = ojiva(t, y, 3, S - 12) & (y < S - 3)
    cuerpo = v.lleno(tramo & (x < 4) & (y >= 1) & (y < S) & ~hueco)
    v.piedra(superficie(cuerpo))
    v.piedra(tramo & (np.abs(t) > 3) & (x < 5) & (y >= 1) & (y < S - 4))
    v.oscura(tramo & (np.abs(t) > 3) & (x < 6) & (y >= 1) & (y < AGUA + 4))
    v.labrada(cuerpo & (x > 3) & ojiva(t, y, 4, S - 12) & (y >= S - 12))
    v.labrada(tramo & (x > 3) & (x < 5) & (y == S - 1))
    v.pinta(tramo & (x < 3) & (y == S - 1), ("cobblestone", 1), ("stone_bricks", 2))
    v.piedra(tramo & (x > 3) & (x < 4) & (y == S))
    v.pinta(tramo & (x > 3) & (x < 4) & (y == S + 1) & (np.abs(t) < 4), "stone_brick_slab[type=bottom]")
    v.labrada(tramo & (x > 3) & (x < 4) & (y == S + 1) & (np.abs(t) > 4))
    for q in range(51, 88, 9):
        for m in (-4, 3):
            o.pon(m, S + 2, q, "lantern[hanging=false]")


def acueducto(o):
    """Trae el agua de la montaña del oeste a la torre de la contramuralla: dos órdenes de arcos, enteros."""
    v = o.en(-112, -50, -24, -15, 0, S + 6)
    x, z, y = v.X, np.abs(v.Z + 20), v.Y
    t = (x + 50) % 10 - 5
    alto = S + 3
    arcos = ojiva(t, y, 3.2, S - 17) & (y < S - 10) | ojiva(t, y, 3.2, S - 4) & (y > S - 9) & (y < alto - 2)
    m = v.lleno((z < 2) & (y >= 1) & (y < alto) & ~arcos)
    roca = v.lleno(np.isin(v.W, [o.id(b) for b in ("stone", "andesite", "tuff", "deepslate", "cobbled_deepslate")]))
    v.piedra(superficie(m))
    v.piedra((np.abs(t) > 3.4) & (z < 3) & (y >= 1) & (y < S - 9))
    v.labrada((z < 3) & ((y == S - 9) | (y == alto - 1)))
    v.pinta((z < 1) & (y == alto - 1), "water")
    v.piedra((z < 2) & (z > 1) & (y == alto))


def casa(o, x, z, medio, largo, eje, muros="calcite", teja="spruce"):
    """Una casa de la aldea: bajo de piedra, piso de entramado y tejado empinado, igual en todas."""
    v = o.cerca(x, z, largo + 3, S - 4, S + 22)
    a, l = (v.X - x, v.Z - z) if eje == "x" else (v.Z - z, v.X - x)
    y, A, L = v.Y, np.abs(a), np.abs(l)
    caja = v.lleno((A < largo) & (L < medio) & (y >= S - 3) & (y < S + 6))
    muro = caja & ((A > largo - 1) | (L > medio - 1))
    v.pinta(caja, "air")
    v.piedra(caja & (y < S))
    v.piedra(muro & (y >= S) & (y < S + 3))
    v.pinta(muro & (y >= S + 3), muros)
    v.pinta(muro & (y >= S + 3) & ((y == S + 3) | (y == S + 5) | (A > largo - 1) & (L > medio - 1) | (np.floor(a) % 3 == 0) & (L > medio - 1)), "stripped_dark_oak_wood")
    v.pinta(muro & (y == S + 4) & (np.floor(a) % 3 == 1) & (L > medio - 1), "yellow_stained_glass")
    v.pinta(caja & ~muro & (y == S + 4) & (np.floor(a) % 3 == 1) & (L > medio - 2), "shroomlight")
    hastial = v.lleno((A < largo) & (A > largo - 1) & (y >= S + 6) & (y < S + 6 + (medio - L) * 2))
    v.pinta(hastial, "dark_oak_planks")
    v.pinta(muro & (A < 1) & (y >= S) & (y < S + 2) & (L > medio - 1), "dark_oak_planks")
    q = (x - largo - 1, x + largo + 1, z - medio - 1, z + medio + 1) if eje == "x" else (x - medio - 1, x + medio + 1, z - largo - 1, z + largo + 1)
    v.tejado(q, S + 5, 2, eje, teja)
    v.pinta((y == S + 2) & (L > medio) & (L < medio + 1) & (A < largo - 1) & (np.floor(a) % 3 == 1), ("potted_red_tulip", 1), ("potted_azalea_bush", 1), ("potted_dandelion", 1))
    v.pinta((y == S + 1) & (L > medio) & (L < medio + 1) & (A < largo - 1) & (np.floor(a) % 3 == 1), "spruce_slab[type=top]")
    chimenea(o, *((x + 1, z - 3) if eje == "x" else (x - 3, z + 1)), S + 6, S + 16)


def aldea(o):
    """A los dos lados del camino, donde acaba el puente."""
    v = o.en(-6, 5, 85, 111, S - 3, S + 8)
    x, y = np.abs(v.X), v.Y
    libre = (v.Z > 87) & (x < 6)
    v.pinta(libre & (y >= S), "air")
    v.pinta(libre & (y < S - 1), "stone")
    v.pinta(libre & (y == S - 1), "grass_block")
    v.pinta(libre & (y == S - 1) & (x < 2.6 + (v.n2 - 0.5) * 1.2), ("gravel", 5), ("cobblestone", 1))
    for x, z, eje in ((10, 90, "z"), (-10, 90, "z"), (10, 104, "z"), (-10, 104, "z")):
        casa(o, x, z, 4, 5, eje, "calcite" if x * (z - 97) < 0 else "smooth_sandstone", "spruce" if x * (z - 97) < 0 else "dark_oak")
    huerto(o, 16, 21, 86, 94, ("wheat[age=7]", "wheat[age=6]"))
    huerto(o, -22, -17, 86, 94, ("pumpkin", "potatoes[age=7]", "carrots[age=7]", "potatoes[age=7]"))
    for m in (-1, 1):  # dos puestos de mercado, entre las casas
        v = o.en(-10, 9, 94, 100, S, S + 6)
        x, z, y = v.X * m, v.Z, v.Y
        dentro = (x > 5) & (x < 9) & (z > 95) & (z < 99)
        v.pinta(dentro & (y < S + 3) & ((x < 6) | (x > 8)) & ((z < 96) | (z > 98)), "spruce_fence")
        franja = np.floor(z) % 2 == 0
        v.pinta(dentro & (y == S + 3) & franja, "white_wool")
        v.pinta(dentro & (y == S + 3) & ~franja, "red_wool" if m > 0 else "blue_wool")
        v.pinta(dentro & (y == S) & (x < 6) & (z > 96) & (z < 98), "barrel[facing=up]")
        v.pinta(dentro & (y == S) & (x > 7), ("pumpkin", 1), ("melon", 1), ("hay_block[axis=y]", 1))
        v.pinta(dentro & (y == S + 1) & (x < 6) & (z > 96) & (z < 98), ("potted_red_tulip", 1), ("lantern[hanging=false]", 1))
    rng = np.random.default_rng(5)
    for x, z in ((15, 98), (-15, 99), (8, 115), (-8, 116)):
        frutal(o, x, z, 5, rng)
    for m in (-1, 1):
        for z in (87, 97, 107):
            x = m * 4
            for h in range(3):
                o.pon(x, S + h, z, "dark_oak_fence")
            o.pon(x, S + 3, z, "lantern[hanging=false]")


def escaleras(e):
    """Las esquinas de los tejados y las cornisas: las mismas reglas que aplica el juego al colocarlas."""
    giro = ("north", "east", "south", "west")
    paso = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
    datos = {i: (b.split("facing=")[1].split(",")[0], "top" if "half=top" in b else "bottom") for i, b in enumerate(e.paleta) if "_stairs[" in b}
    W = e.W.copy()
    mira = lambda x, y, z: datos.get(int(W[x, y, z])) if 0 <= x < 2 * M and 0 <= z < 2 * M else None
    for x, y, z in np.argwhere(np.isin(W, list(datos))):
        cara, mitad = mira(x, y, z)
        n = giro.index(cara)
        izquierda, contra = giro[n - 1], giro[(n + 2) % 4]

        def vecino(d):
            return mira(x + paso[d][0], y, z + paso[d][1])

        def libre(d):
            return vecino(d) != (cara, mitad)

        forma = "straight"
        a, b = vecino(cara), vecino(contra)
        if a and a[1] == mitad and giro.index(a[0]) % 2 != n % 2 and libre(giro[(giro.index(a[0]) + 2) % 4]):
            forma = "outer_left" if a[0] == izquierda else "outer_right"
        elif b and b[1] == mitad and giro.index(b[0]) % 2 != n % 2 and libre(b[0]):
            forma = "inner_left" if b[0] == izquierda else "inner_right"
        if forma != "straight":
            e.W[x, y, z] = e.id(e.paleta[W[x, y, z]][:-1] + f",shape={forma}]")


def sostener(e):
    """La grava y la arena caen si debajo no hay nada: el terreno es hueco por dentro."""
    caen = np.isin(e.W, [e.id(b) for b in ("gravel", "sand")])
    vacio = np.zeros(e.W.shape, bool)
    vacio[:, :-1] = caen[:, 1:] & (e.W[:, :-1] == e.id("air"))
    e.W[vacio] = e.id("stone")


def unir(e):
    """Las rejas, las vallas y los muretes, enganchados a lo que tienen al lado: la estructura se coloca tal cual, sin que el juego los retoque."""
    def clase(b):
        return "reja" if b.startswith("iron_bars") else "valla" if "_fence" in b else "murete" if b.split("[")[0].endswith("_wall") else None

    def macizo(b):
        n = b.split("[")[0]
        return not any(q in n for q in ("air", "barrier", "slab", "torch", "lantern", "chain", "skull", "campfire", "leaves", "dripstone", "lava", "anvil", "grindstone", "_wall", "fence", "bars", "stairs", "vine", "grass", "fern", "potted", "bush", "carpet", "cake", "candle")) or n == "barrier"

    clases = {i: clase(b) for i, b in enumerate(e.paleta) if clase(b)}
    for x, y, z in np.argwhere(np.isin(e.W, list(clases))):
        x, y, z = int(x) - M, int(y), int(z) - M
        b = e.ver(x, y, z).split("[")[0]
        une = {}
        for cara, dx, dz in (("north", 0, -1), ("east", 1, 0), ("south", 0, 1), ("west", -1, 0)):
            v = e.ver(x + dx, y, z + dz) if abs(x + dx) < M and abs(z + dz) < M else "air"
            une[cara] = clase(v) == clase(b) or clase(b) != "valla" and {clase(v), clase(b)} == {"reja", "murete"} or macizo(v)
        if clase(b) == "murete":
            recto = une["north"] == une["south"] and une["east"] == une["west"] and une["north"] != une["east"]
            e.pon(x, y, z, b + "[" + ",".join(f"{c}={'low' if v else 'none'}" for c, v in une.items()) + f",up={'false' if recto else 'true'}]")
        else:
            e.pon(x, y, z, b + "[" + ",".join(f"{c}={'true' if v else 'false'}" for c, v in une.items()) + "]")


def fortaleza():
    o = Lienzo(77)
    terreno(o)
    cascada(o)
    bosque(o)
    puente(o)
    acueducto(o)
    aldea(o)
    contramuralla(o)
    muralla(o)
    suelo(o)
    for x, z in ((34, 14), (34, -14), (-34, 14), (-34, -14), (14, 34), (-14, 34)):
        torre(o, x, z, 4, 24)
    for x in (-15, 15):
        torre(o, x, -34, 5, 34, bandera=True)
    homenaje(o)
    rejas = [None] + [puerta(o, g) for g in PUERTAS]
    patio(o)
    tribunas(o)
    rejas[0] = [[x, y, F] for x in range(-3, 3) for y in range(S + 1, S + 10)]
    for q in rejas:
        for x, y, z in q:
            o.pon(x, y, z, "iron_bars")
    hiedra(o)
    flora(o)
    sostener(o)
    escaleras(o)
    unir(o)
    o.rejas = rejas
    return o, S, 13
