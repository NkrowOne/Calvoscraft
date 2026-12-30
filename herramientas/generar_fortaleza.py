"""El escenario del Rey Creeper (mod/.../juego/Fortaleza.java): una fortaleza gótica en ruinas, sobre un cerro y entre montañas.

Lo escribe generar_juegos.py. El combate es en el patio de armas; al norte está el portón del rey, al pie de la torre del homenaje,
y en los otros tres lados, las puertas por las que salen sus tropas. Las rejas de las cuatro se abren durante el combate: sus bloques
van aparte, en juegos.json («rejas»), en el orden norte, este, sur y oeste.

El patio y la muralla (NUCLEO) se colocan antes de cada partida. Lo de fuera, donde no llega nadie, va en rebanadas (juegos/entorno/N)
y se coloca una sola vez. Aquí no van figuras ni dibujos hechos con bloques: solo arquitectura y paisaje.
"""
import math

import numpy as np

M, ALTO = 128, 128  # media anchura y altura del lienzo
NUCLEO, REBANADA = 48, 16
S = 30  # el suelo del patio
PATIO, MURO, FUERA = 25.5, 26, 33  # hasta dónde se anda, y la muralla por dentro y por fuera
ADARVE = S + 11  # el suelo del paso de ronda
PUERTAS = (0, 90, 180)
F = -24  # la fachada del portón del rey
AGUA = 4
RIO = ((-60, -40), (-70, -12), (-66, 24), (-46, 60), (-4, 64), (38, 72), (70, 64), (92, 78))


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

    # Los materiales. Son pocos y siempre los mismos: así se lee como un solo edificio.
    def piedra(self, donde, musgo=True):
        """Sillares viejos: oscuros y con musgo abajo, claros y gastados arriba."""
        donde = self.lleno(donde)
        alto = (self.Y - S) / 30 + (self.n1 - 0.5) * 1.3
        self.pinta(donde, ("stone_bricks", 8), ("cracked_stone_bricks", 1.5), ("stone", 1))
        self.pinta(donde & (alto > 0.75), ("stone_bricks", 5), ("andesite", 1.5), ("polished_andesite", 1))
        self.pinta(donde & (self.n2 > 0.8), ("tuff_bricks", 4), ("stone_bricks", 2), ("polished_tuff", 1))
        self.pinta(donde & (alto < 0.05), ("deepslate_bricks", 4), ("cracked_deepslate_bricks", 1), ("stone_bricks", 2), ("cobbled_deepslate", 1))
        if musgo:
            self.pinta(donde & (alto < 0.32) & (self.n2 < 0.42), ("mossy_stone_bricks", 4), ("mossy_cobblestone", 2), ("moss_block", 0.5))

    def labrada(self, donde):
        """La piedra buena: arcos, cornisas y esquinas."""
        self.pinta(donde, ("smooth_stone", 5), ("polished_andesite", 2.5), ("polished_diorite", 0.7))

    def oscura(self, donde):
        self.pinta(donde, ("deepslate_bricks", 5), ("cracked_deepslate_bricks", 1.5), ("deepslate_tiles", 2), ("polished_deepslate", 1))

    def teja(self, donde):
        """Pizarra, con hiladas más claras y musgo donde da la sombra."""
        donde = self.lleno(donde)
        self.pinta(donde, ("deepslate_tiles", 6), ("cracked_deepslate_tiles", 1.2), ("deepslate_bricks", 1))
        self.pinta(donde & (self.Y % 4 == 0), ("polished_deepslate", 3), ("deepslate_tiles", 1))
        self.pinta(donde & (self.n2 > 0.74), ("cobbled_deepslate", 2), ("tuff", 1), ("deepslate_tiles", 2))
        self.pinta(donde & (self.n1 < 0.24), ("moss_block", 1), ("mossy_cobblestone", 1), ("deepslate_tiles", 3))

    def madera(self, donde):
        self.pinta(donde, ("dark_oak_planks", 3), ("spruce_planks", 2), ("stripped_dark_oak_wood", 1))

    # Las formas que se repiten.
    def cono(self, x, z, r, y, alto, curva=1.3):
        d, t = np.hypot(self.X - x, self.Z - z), (self.Y - y) / alto
        self.teja(superficie(self.lleno((t >= 0) & (t <= 1) & (d < r * (1 - np.clip(t, 0, 1)) ** curva + 0.45))))
        for h in range(4):
            self.o.pon(x, y + alto + h, z, "polished_deepslate" if h < 1 else "oxidized_cut_copper" if h == 1 else "lightning_rod[facing=up]" if h == 3 else "polished_blackstone_wall")

    def viga(self, a, b, r, *que):
        """Un tronco recto de un punto a otro."""
        a, b = np.array(a, float), np.array(b, float)
        ab = b - a
        t = np.clip(((self.X - a[0]) * ab[0] + (self.Y - a[1]) * ab[1] + (self.Z - a[2]) * ab[2]) / (ab @ ab), 0, 1)
        self.pinta((self.X - a[0] - t * ab[0]) ** 2 + (self.Y - a[1] - t * ab[1]) ** 2 + (self.Z - a[2] - t * ab[2]) ** 2 < r * r, *que)


def ojiva(lado, y, ancho, arranque):
    """Lo que queda dentro de un arco apuntado."""
    l = np.abs(lado)
    return np.where(y < arranque, l < ancho, (l + ancho * 0.6) ** 2 + (y - arranque) ** 2 < (1.6 * ancho) ** 2)


def ventana(v, fondo, lado, y0, ancho, arranque, luz=True):
    """Una ventana apuntada: marco labrado, el vidrio metido hacia dentro y la lumbre detrás. fondo: cuánto se entra en el muro."""
    dentro = ojiva(lado, v.Y, ancho, arranque) & (v.Y >= y0)
    marco = ojiva(lado, v.Y, ancho + 1, arranque) & (v.Y >= y0 - 1) & ~dentro
    v.labrada(marco & (fondo >= -0.2) & (fondo < 1))
    v.pinta(dentro & (fondo >= -1) & (fondo < 1), "air")
    parteluz = (np.abs(lado) < 0.51) & (ancho > 1.4)
    v.pinta(dentro & (fondo >= 1) & (fondo < 2), "yellow_stained_glass") if luz else v.pinta(dentro & (fondo >= 1) & (fondo < 2), "black_concrete")
    if luz:
        v.pinta(dentro & (fondo >= 1) & (fondo < 2) & parteluz, "dark_oak_planks")
        v.pinta(dentro & (fondo >= 2) & (fondo < 3), "shroomlight")


def sitio(g, r, lado=0):
    a = math.radians(g)
    return r * math.cos(a) - lado * math.sin(a), r * math.sin(a) + lado * math.cos(a)


# --- El paisaje --------------------------------------------------------------------------------------------------
def al_rio(x, z):
    """A cuánto queda el río."""
    d = np.full(np.broadcast(x, z).shape, 999.0)
    puntos = []
    p = np.array(RIO, float)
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
    # Las montañas, en anillo: más altas detrás de la torre del homenaje, más bajas al sureste, por donde se ve el boquete.
    fuerza = np.interp(g, (0, 40, 62, 95, 130, 180, 220, 270, 320, 360), (0.72, 0.55, 0.42, 0.5, 0.74, 0.85, 1, 1.1, 0.95, 0.72))
    nace = np.interp(g, (0, 90, 180, 225, 270, 315, 360), (68, 74, 72, 66, 54, 62, 68)) + 8 * (p2 - 0.5)
    cresta = (1 - np.abs(2 * p1 - 1)) ** 1.6 * 0.75 + p3 * 0.55
    anillo = suave((r - nace) / 34) * (1 - 0.75 * suave((r - 108) / 20))
    h = valle + anillo * fuerza * (14 + 92 * cresta) + anillo * 14 * (p2 - 0.5)
    # El cerro, con dos lenguas llanas: la del este, para la sala grande, y la del oeste, para la abadía.
    pie = 42 + 14 * np.exp(-(((g + 180) % 360 - 180 + 4) / 17) ** 2) + 14 * np.exp(-((g - 164) / 17) ** 2) + 14 * np.exp(-((g - 270) / 24) ** 2) + 4 * (p2 - 0.5)
    cerro = suave(1 - (r - pie) / (9 + 9 * p1))
    h = np.maximum(h, h * (1 - cerro) + S * cerro)
    # El bancal de la aldea y el espolón donde acaba el puente.
    for cx, cz, alto, ancho, cae in ((27, 49, S - 8, 15, 9), (0, 88, S, 13, 14)):
        k = suave(1 - (np.hypot(x - cx, z - cz) - ancho + 5 * (p2 - 0.5)) / cae)
        h = np.maximum(h, h * (1 - k) + alto * k)
    # El cortado de la cascada.
    a, l = -58 - x, np.abs(z + 46 + (x + 60) * 0.25)
    corte = suave(1 - (l - 9 - 6 * p2) / 9) * suave((a - 17) / 1.5) * suave((132 - r) / 20)
    h = h * (1 - corte) + np.maximum(h, 61) * corte
    rio = al_rio(x, z)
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
    roca = np.where((v.R < 40) & (v.Y >= S), False, roca | (v.R < 40) & (v.Y < S) & (v.Y > S - 6))
    # El canal de la cascada y su poza.
    eje = v.lleno(np.abs(v.Z + 46 + (v.X + 60) * 0.25))
    ancho = 3 + (o.n1 - 0.5)
    canal = (eje < 7) & (v.X < -75.5) & (v.X > -100)
    roca |= canal & (v.Y >= 44) & (v.Y < 60) | canal & ((eje >= ancho) | (v.X < -97)) & (v.Y >= 60) & (v.Y < 62 + o.n2 * 3)
    roca &= ~((eje < 6.5) & (v.X < -76) & (v.X > -97) & (v.Y >= 60) & ((eje < ancho) | (v.Y > 65)))
    roca &= ~((eje < 6.5) & (v.X > -76) & (v.X < -62) & (v.Y > 0))
    piel = superficie(roca)
    piel[:, 0] = False
    estrato = np.floor((v.Y + o.n1 * 9) / 4) % 4
    v.pinta(piel, ("stone", 5), ("andesite", 2), ("cobblestone", 0.6))
    v.pinta(piel & (estrato == 1), ("andesite", 4), ("stone", 1.5), ("polished_andesite", 0.4))
    v.pinta(piel & (estrato == 3), ("tuff", 4), ("stone", 1.5))
    v.pinta(piel & (o.n1 + (S - v.Y) / 70 > 0.76), ("deepslate", 4), ("cobbled_deepslate", 2), ("tuff", 1))
    arriba = np.zeros(roca.shape, bool)
    arriba[:, :-1] = roca[:, :-1] & ~roca[:, 1:]
    llano = arriba & (col(cuesta) < 1.7 + (o.n2 - 0.5) * 2)
    v.pinta(llano, ("grass_block", 6), ("podzol", 1.5), ("coarse_dirt", 1))
    v.pinta(llano & (o.n2 > 0.66), ("podzol", 3), ("coarse_dirt", 2), ("grass_block", 2))
    v.pinta(llano & (o.n2 < 0.3), ("moss_block", 2), ("grass_block", 2))
    v.pinta(arriba & ~llano & (o.n1 < 0.6) & (v.Y < 56), ("mossy_cobblestone", 1), ("moss_block", 1.5), ("grass_block", 5))
    v.pinta(llano & (v.R < 60) & (v.Y > S - 3) & (o.n1 > 0.62), ("gravel", 1), ("coarse_dirt", 2), ("cobblestone", 1))
    # Nieve en lo alto; más abajo, solo en los rellanos.
    nieve = v.Y + (o.n1 - 0.5) * 26 - col(cuesta) * 3
    v.pinta(arriba & (nieve > 56), "snow_block")
    v.pinta(piel & ~arriba & (nieve > 64) & (col(cuesta) < 3) & (o.n2 > 0.3), "snow_block")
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


def abeto(o, x, y, z, alto, rng, seco=False):
    for h in range(alto - 1):
        o.pon(x, y + h, z, "spruce_log")
    if seco:
        for h in range(3, alto - 1, 2):
            a = rng.uniform(0, 7)
            for k in range(1, 2 + (alto - h) // 4):
                o.pon(x + k * math.cos(a), y + h + k * 0.4, z + k * math.sin(a), "spruce_wood")
        return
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
    libres = [(46, -4, 13), (-46, 12, 14), (27, 47, 15), (0, 62, 9), (0, 80, 13), (-70, -46, 17)]
    puestos = []
    for _ in range(16000):
        x, z = rng.uniform(-118, 118, 2)
        i, k = int(x + M), int(z + M)
        h, r = o.h[i, k], math.hypot(x, z)
        if not 38 < r < 118 or h > 74 or h < AGUA + 3 or o.cuesta[i, k] > 2.1 or o.rio[i, k] < 6 or abs(z + 14) < 6 and x < -30 or abs(x) < 5 and z > 30:
            continue
        if any(math.hypot(x - a, z - b) < q for a, b, q in libres) or r < 52 and rng.random() < 0.8:
            continue
        if any(abs(x - a) + abs(z - b) < 5 for a, b in puestos) or rng.random() > 0.35 + o.n1[i, 10, k]:
            continue
        y = math.floor(h)
        while y > 1 and not o.roca[i, y - 1, k]:
            y -= 1
        if y < AGUA + 2:
            continue
        puestos.append((x, z))
        abeto(o, x, y, z, int(rng.integers(8, 19) * (0.75 if h > 55 else 1)), rng, rng.random() < 0.12)
        if len(puestos) >= 420:
            break
    print("abetos:", len(puestos))


# --- Los edificios ----------------------------------------------------------------------------------------------
def suelo(o):
    """Losas grandes a rompejunta, gastadas y comidas por la hierba. Sin dibujos."""
    v = o.en(-28, 28, -28, 28, S - 4, S + 1)
    p = v.lleno((v.R < PATIO + 1.6) & (v.Y == S))
    v.pinta((v.R < PATIO + 1.6) & (v.Y == S - 1), "stone")
    fila = np.floor(v.Z / 3)
    tono = (np.floor((v.X + fila * 2.3) / 4) * 13 + fila * 7) % 5
    tono = np.broadcast_to(tono, p.shape)
    for k, (a, b) in enumerate((("stone_bricks", "cracked_stone_bricks"), ("stone", "stone_bricks"), ("tuff_bricks", "polished_tuff"), ("polished_andesite", "stone_bricks"), ("stone_bricks", "andesite"))):
        v.pinta(p & (tono == k), (a, 5), (b, 2))
    v.pinta(p & (v.n1 > 0.62), ("cobblestone", 2), ("cracked_stone_bricks", 2), ("tuff", 1), ("andesite", 1))
    v.pinta(p & (v.n1 > 0.72), ("gravel", 2), ("coarse_dirt", 3), ("packed_mud", 1))
    v.pinta(p & (v.n1 < 0.36), ("mossy_stone_bricks", 4), ("mossy_cobblestone", 2), ("stone_bricks", 1))
    v.pinta(p & (v.n1 < 0.24), ("moss_block", 3), ("mossy_cobblestone", 2), ("grass_block", 1))
    v.pinta(p & (np.abs(v.X) < 3.6 + (v.n2 - 0.5) * 3) & (v.Z < -7 + (v.n2 - 0.5) * 6), ("deepslate_tiles", 2), ("polished_deepslate", 2), ("cracked_deepslate_tiles", 1), ("stone_bricks", 1))
    # Brasas en las grietas de los impactos.
    rng = np.random.default_rng(12)
    for g, r in ((28, 18), (112, 19), (158, 16), (207, 18), (333, 17), (65, 14)):
        x, z = sitio(g, r)
        d = np.hypot(v.X - x, v.Z - z)
        v.pinta(p & (d < 2.6 + (v.n2 - 0.5) * 3), ("blackstone", 3), ("basalt", 1), ("gravel", 1), ("cobbled_deepslate", 2))
        for _ in range(4):
            a = rng.uniform(0, 7)
            for k in range(1, 5):
                a += rng.uniform(-0.5, 0.5)
                o.pon(x + k * math.cos(a), S, z + k * math.sin(a), "magma_block" if k < 3 else "blackstone")
    # A los lados del portón, dos fosos de lava; encima se anda, sobre bloques que no se ven.
    for g in (236, 304):
        fuera, lado = v.hacia(g)
        foso = (np.abs(lado) < 6.5) & (v.R > 20.5) & (v.R < 25)
        orilla = (np.abs(lado) < 7.6) & (v.R > 19.4) & (v.R < 26) & ~foso & (fuera > 0)
        foso = foso & (fuera > 0)
        v.oscura(orilla & (v.Y == S))
        v.pinta(foso & (v.Y == S - 3), "blackstone")
        v.pinta(foso & (v.Y == S - 2), "lava")
        v.pinta(foso & (v.Y == S - 1), "air")
        v.pinta(foso & (v.Y == S), "barrier")
        v.pinta(orilla & ((v.Y == S - 1) | (v.Y == S - 2)), ("blackstone", 2), ("magma_block", 1))


def muralla(o):
    v = o.en(-36, 36, -36, 36, S - 8, ADARVE + 16)
    r, y = v.R, v.Y
    base = FUERA + np.maximum(0, S + 4 - y) * 0.28  # por fuera, el muro se ensancha abajo
    lienzo = v.lleno((r >= MURO) & (r < base) & (y >= S - 7) & (y < ADARVE))
    v.pinta(lienzo & (np.abs((v.A - 62 + 180) % 360 - 180) < 22), ("cobblestone", 3), ("stone", 2), ("andesite", 1))
    v.piedra(lienzo & ((r < MURO + 1.6) | (r > FUERA - 1.4) | (y == ADARVE - 1) | (y == S - 1)))
    for h, w in ((S - 1, 0.7), (S + 7, 0.4)):
        v.labrada((r >= FUERA) & (r < base + w) & (y == h) & (h > S))
    # Por dentro, una arquería apuntada, adosada al muro, que sostiene el paso de ronda.
    q = (v.A % 15) - 7.5
    lado = np.radians(q) * 25.5
    k = np.abs(np.radians((v.A + 7.5) % 15 - 7.5) * 25)
    banda = v.lleno((r >= 24.6) & (r < MURO) & (y > S) & (y < ADARVE))
    arco = ojiva(lado, y, 2.35, S + 5)
    v.piedra(banda & ~arco)
    v.labrada(banda & ~arco & ojiva(lado, y, 3.1, S + 5) & (r < 25.6) & (y >= S + 5))
    pilar = v.lleno((k < 0.9) & (r >= 23.7) & (r < 25) & (y > S) & (y < S + 6))
    v.piedra(pilar)
    v.labrada((k < 1.4) & (r >= 23.5) & (r < 25) & ((y == S + 1) | (y == S + 6)))
    # Al fondo de cada arco, un zócalo y un hueco más oscuro; en uno de cada dos, un farol.
    fondo = lienzo & arco & (r < MURO + 1.2)
    v.oscura(fondo & (y > S))
    v.pinta(lienzo & ojiva(lado, y, 1.3, S + 5) & (y > S + 2) & (r < MURO + 0.9), "air")
    v.oscura(lienzo & ojiva(lado, y, 1.3, S + 5) & (y > S + 2) & (r >= MURO + 0.9) & (r < MURO + 2.2))
    # La cornisa, los canes y los dos petos.
    v.labrada((r >= 24.1) & (r < 25) & (y == ADARVE - 1))
    v.piedra((r >= 24.1) & (r < 25) & (y == ADARVE - 2) & (np.floor(v.A / 2.5) % 2 == 0), False)
    paso = v.lleno((r >= 24.4) & (r < FUERA) & (y == ADARVE))
    v.pinta(paso, ("stone_bricks", 3), ("cobblestone", 2), ("andesite", 2), ("mossy_cobblestone", 1))
    v.pinta(paso & (np.abs(r - 29.5) < 1.3), ("polished_andesite", 1), ("stone", 2), ("stone_bricks", 2))
    diente = np.floor(v.A / 3.6) % 2 == 0
    dentro, fuera = (r >= 24.4) & (r < 25.5), (r >= FUERA - 0.6) & (r < FUERA + 1.1)
    v.piedra(dentro & (y == ADARVE + 1), False)
    v.piedra(dentro & (y == ADARVE + 2) & (np.floor(v.A / 3.6) % 3 == 0), False)
    v.piedra((r >= FUERA) & (r < FUERA + 1.1) & ((y == ADARVE - 1) | (y == ADARVE) | (y == ADARVE - 2) & (np.floor(v.A / 2) % 2 == 0)), False)
    v.piedra(fuera & (y == ADARVE + 1), False)
    v.piedra(fuera & (y >= ADARVE + 2) & (y < ADARVE + 4) & diente, False)
    v.pinta(fuera & (y == ADARVE + 4) & diente, "stone_brick_slab[type=bottom]")
    v.pinta(v.aire() & fuera & (y > ADARVE + 1) & (y < ADARVE + 7), "barrier")


def boquete(o):
    """El derrumbe del sureste: falta un trozo de muro, por él se ve el valle, y lo que cayó hace rampa."""
    v = o.en(0, 28, 10, 42, S - 6, ADARVE + 9)
    fuera, lado = v.hacia(62)
    r, y = v.R, v.Y
    m = (np.abs(lado + (v.n1 - 0.5) * 4) < 3.4 + np.maximum(0, y - S - 2) * 0.42) & (r > 23) & (r < 36) & (y > S + 1 + (v.n2 - 0.5) * 3)
    m = v.lleno(m)
    v.pinta(m, "air")
    v.pinta(m & (np.abs(r - 29.5) < 1.7) & (y == ADARVE), ("oak_planks", 3), ("spruce_planks", 2))
    v.pinta(m & (np.abs(r - 29.5) < 2) & (y == ADARVE - 1) & (np.floor(lado) % 3 == 0), "stripped_oak_wood")
    v.pinta(m & (np.abs(np.abs(r - 29.5) - 2) < 0.5) & (y == ADARVE + 1), "spruce_fence")
    v.pinta(m & v.aire() & (r >= 32) & (y > ADARVE) & (y < ADARVE + 7), "barrier")
    d = np.hypot((fuera - 27.5) / 6, lado / 7)
    monton = (y > S - 5) & (y < S + 1 + 3.6 * np.clip(1 - d, 0, 1) + (v.n2 - 0.5) * 3) & (d < 1) & (y > S)
    d2 = np.hypot((fuera - 36) / 6, lado / 6)
    monton = monton | (d2 < 1) & (y >= S - 4) & (y < S + 2.4 * (1 - d2) + (v.n2 - 0.5) * 3)
    v.pinta(monton, ("cobblestone", 3), ("stone_bricks", 3), ("cracked_stone_bricks", 2), ("mossy_cobblestone", 2), ("andesite", 1))


def puerta(o, g):
    """Una puerta de la tropa: torre con dos cubos, arco en gradas, reja y tejado. El paso de ronda la cruza por dentro."""
    x, z = sitio(g, 29)
    v = o.cerca(x, z, 12, S - 6, ADARVE + 30)
    fuera, lado = v.hacia(g)
    y = v.Y
    arco = lambda r, y0: np.hypot(lado, np.maximum(0, y - y0)) < r
    cuerpo = v.lleno((np.abs(lado) < 6.4) & (fuera > 23.9) & (fuera < FUERA + 1.4) & (y >= S - 5) & (y < ADARVE + 9))
    v.piedra(superficie(cuerpo))
    v.pinta(cuerpo & (np.abs(lado) < 5.4) & (fuera > 24.9) & (fuera < FUERA + 0.4) & (y > S), "air")
    v.piedra(cuerpo & (fuera < 27) & (y < ADARVE))
    v.pinta(cuerpo & (y == ADARVE) & (fuera > 25), ("stone_bricks", 2), ("andesite", 1))
    v.madera(cuerpo & (y == ADARVE + 5) & (np.abs(lado) < 5.4) & (fuera > 24.9) & (fuera < FUERA + 0.4))
    # El arco de paso del adarve, de lado a lado, y la ventana que da al patio.
    v.pinta(cuerpo & (np.hypot(fuera - 29.5, np.maximum(0, y - ADARVE - 2.4)) < 2.4) & (y > ADARVE) & (np.abs(lado) > 5), "air")
    for m in (-2.5, 0, 2.5):
        ventana(v, fuera - 23.9, lado - m, ADARVE + 1, 0.55, ADARVE + (5 if m == 0 else 4))
        ventana(v, FUERA + 1.4 - fuera, lado - m, ADARVE + 1, 0.55, ADARVE + (5 if m == 0 else 4))
    v.pinta((np.abs(lado) < 5) & (fuera > 26) & (fuera < 32) & (y > ADARVE) & (y < ADARVE + 5) & (v.W == o.id("shroomlight")), "air")
    v.labrada((np.abs(lado) < 6.9) & (fuera > 23.2) & (fuera < FUERA + 2) & ~cuerpo & ((y == ADARVE + 8) | (y == ADARVE - 1)))
    # El tejado, a cuatro aguas y muy empinado.
    t = y - ADARVE - 9
    copa = v.lleno((t >= 0) & (np.abs(fuera - 28.7) < 6 - t * 0.55) & (np.abs(lado) < 7.4 - t * 0.42))
    v.teja(superficie(copa))
    # Los dos cubos que flanquean el arco.
    for m in (-1, 1):
        cx, cz = sitio(g, 25.4, m * 6.4)
        d = np.hypot(v.X - cx, v.Z - cz)
        alto = ADARVE + 11
        cubo = v.lleno((d < 2.7 + np.maximum(0, S + 3 - y) * 0.2) & (y > S - 2) & (y < alto) & (np.abs(lado) > 4.1))
        v.piedra(cubo)
        for h in (S + 5, ADARVE, alto - 1):
            v.labrada((d < 3.3) & (y == h) & (np.abs(lado) > 4.1))
        v.cono(cx, cz, 3.7, alto, 10)
        for h in (S + 8, ADARVE + 5):
            ventana(v, fuera - 22.8, lado - m * 6.4, h, 0.6, h + 2.6)
    # El hueco, el arco de dovelas y la bóveda oscura; por detrás no se ve la salida.
    v.pinta((fuera > MURO - 1) & (fuera < FUERA) & arco(3.9, S + 4.5) & (y > S) & (y < ADARVE - 1), "deepslate_bricks")
    v.labrada((fuera > 23.8) & (fuera < 25) & arco(5, S + 4.5) & ~arco(4, S + 4.5) & (y > S) & (np.abs(lado) < 4.9))
    v.oscura((fuera >= 25) & (fuera < 26) & arco(4.2, S + 4.5) & (y > S))
    v.pinta((fuera > 23.2) & (fuera < 25) & arco(4, S + 4.5) & (y > S), "air")
    v.pinta((fuera > 24.4) & (fuera < FUERA - 1.5) & arco(3, S + 4.5) & (y > S), "air")
    v.pinta((fuera > 23.4) & (fuera < FUERA) & (np.abs(lado) < 4) & (y == S), ("polished_deepslate", 3), ("deepslate_tiles", 2))
    v.pinta((fuera >= FUERA - 1.5) & (fuera < FUERA) & arco(3.4, S + 4.5) & (y > S), "black_concrete")
    # Por fuera, el portón de madera cerrado.
    v.labrada((fuera >= FUERA) & (fuera < FUERA + 1.6) & arco(4.4, S + 4.5) & (y > S))
    v.pinta((fuera >= FUERA + 0.4) & (fuera < FUERA + 2) & arco(3.3, S + 4.5) & (y > S), "air")
    v.pinta((fuera >= FUERA) & (fuera < FUERA + 1) & arco(3.3, S + 4.5) & (y > S), ("dark_oak_planks", 4), ("stripped_dark_oak_wood", 1))
    for m in (-1, 1):
        px, pz = sitio(g, 22.9, m * 4.4)
        o.pon(px, S + 7, pz, "lantern[hanging=false]")
        o.pon(px, S + 6, pz, "polished_blackstone_wall")
    # La reja: siempre los mismos bloques, los de la partida.
    reja = v.lleno((fuera > MURO - 1.1) & (fuera < MURO - 0.05) & arco(3, S + 4.5) & (y > S))
    i, h, k = np.nonzero(reja)
    return [[int(v.X.flat[a] - 0.5), int(v.Y.flat[b]), int(v.Z.flat[c] - 0.5)] for a, b, c in zip(i, h, k)]


def torre(o, x, z, r, alto, techo=17, rota=False, campanas=False, pie=S - 14):
    """Una torre redonda: pie en talud, pilastras, cordones, saeteras, matacanes y chapitel."""
    v = o.cerca(x, z, r + 6, pie, S + alto + techo + 12)
    d, a, y = np.hypot(v.X - x, v.Z - z), np.degrees(np.arctan2(v.Z - z, v.X - x)) % 360, v.Y
    y1 = S + alto
    cima = y1 if not rota else y1 - 6 + 6 * np.sin(np.radians(a * 2 + 60)) + (v.n2 - 0.5) * 10
    k = np.abs(np.radians((a + 22.5) % 45 - 22.5) * r)
    radio = r + np.maximum(0, S + 5 - y) * 0.22 + np.where((k < 0.9) & (y < y1 - 5), 0.8, 0)
    fuste = v.lleno((d < radio) & (y >= pie) & (y < cima))
    v.piedra(superficie(fuste))
    v.pinta(fuste & (d < r - 1.4) & (y > S), "air")
    for h in (S + 5, S + 14, S + 23):
        v.labrada((d > r - 0.5) & (d < r + 1.1) & (y == h) & (y < cima - 1))
    # Saeteras con luz dentro, entre pilastra y pilastra.
    for h in (S + 8, S + 17, S + 26):
        for g in range(8):
            if h + 6 > y1:
                continue
            f, l = v.hacia(g * 45 + 22.5, x, z)
            ventana(v, r - 0.2 - f, l, h, 0.55, h + 2.6, (g + h) % 3 != 0)
    if rota:
        for g, h in ((20, 14), (95, 16), (170, 11), (260, 17)):  # vigas quemadas que asoman
            b = math.radians(g)
            v.viga((x - 3 * math.cos(b), S + h - 1, z - 3 * math.sin(b)), (x + 6 * math.cos(b), S + h + 2, z + 6 * math.sin(b)), 0.6, ("stripped_dark_oak_wood", 2), ("coal_block", 1))
        return
    # Los matacanes: dos hiladas de canes, y encima el cuerpo que vuela.
    can = np.floor(a / 11.25) % 2 == 0
    v.piedra((d > r - 0.5) & (d < r + 0.8) & (y == y1 - 3) & can, False)
    v.piedra((d > r - 0.5) & (d < r + 1.5) & (y == y1 - 2) & can, False)
    v.labrada((d > r - 1) & (d < r + 2.1) & (y == y1 - 1))
    v.madera((d < r + 1) & (y == y1 - 1) & (d < r - 1))
    v.piedra((d > r + 0.9) & (d < r + 2.1) & (y >= y1) & (y < y1 + 2), False)
    v.piedra((d > r + 0.9) & (d < r + 2.1) & (y >= y1 + 2) & (y < y1 + 4) & (np.floor((a + 5) / 22.5) % 2 == 0), False)
    # Más adentro, el último cuerpo, con ventanas; en el campanario, abierto.
    r2 = r - 0.4
    y2 = y1 + (9 if campanas else 7)
    v.piedra((d > r2 - 1.2) & (d < r2) & (y >= y1) & (y < y2), False)
    v.labrada((d > r2 - 1) & (d < r2 + 0.9) & (y == y2 - 1))
    for g in range(4 if campanas else 6):
        f, l = v.hacia(g * (90 if campanas else 60) + 30, x, z)
        if campanas:
            hueco = v.lleno(ojiva(l, y, 1.7, y1 + 4.4) & (y > y1 + 1) & (f > 1) & (y < y2 - 1))
            v.pinta(hueco & (d > r2 - 1.5) & (d < r2 + 0.3), "air")
        else:
            ventana(v, r2 - 0.2 - f, l, y1 + 2, 0.8, y1 + 3.6)
    if campanas:
        v.madera((d < r2 - 1) & ((np.abs(v.X - x) < 0.8) | (np.abs(v.Z - z) < 0.8)) & (y == y1 + 7))
        for h, w in ((6, 0.8), (5, 1.3), (4, 1.4), (3, 1.9)):
            v.pinta((d < w) & (y == y1 + h), ("weathered_cut_copper", 2), ("oxidized_cut_copper", 1))
        o.pon(x, y1 + 2, z, "polished_blackstone_wall")
        for q in (0, 90, 180, 270):
            px, pz = x + 3.2 * math.cos(math.radians(q + 45)), z + 3.2 * math.sin(math.radians(q + 45))
            o.pon(px, y1, pz, "lantern[hanging=false]")
    v.madera((d < r2 + 2) & (d > r2 - 0.6) & (y == y2))
    v.cono(x, z, r2 + 2.4, y2 + 1, techo)
    for g in (45, 165, 285):  # las buhardillas del chapitel
        f, l = v.hacia(g, x, z)
        b = v.lleno((np.abs(l) < 1.6) & (f > 0) & (f < r2 + 0.9) & (y > y2 + 1) & (y < y2 + 4.5 - np.maximum(0, np.abs(l) - 0.4) * 1.0))
        v.madera(b & (d > 2))
        v.pinta(b & (np.abs(l) < 0.6) & (f > r2 - 0.2) & (y < y2 + 4), "yellow_stained_glass")


def tejado(v, m, a, medio, y0, pende, borde=1):
    """Dos aguas: m, la planta; a, la distancia a la cumbrera; medio, media anchura."""
    y = y0 + (medio + borde - np.abs(a)) * pende
    v.teja(m & (np.abs(a) < medio + borde) & (v.Y < y) & (v.Y >= y - max(1.5, pende + 0.6)) & (v.Y >= y0))
    v.pinta(m & (np.abs(a) < 0.8) & (v.Y >= y0 + (medio + borde) * pende - 0.5) & (v.Y < y0 + (medio + borde) * pende + 0.6), ("polished_deepslate", 3), ("oxidized_cut_copper", 1))


def nave(o, x, z, largo, medio, alto, pende, eje, y0=S, pie=S - 4, luces=True, ruina=False, paso=5):
    """Una nave con contrafuertes, ventanas apuntadas y tejado a dos aguas. eje: hacia dónde va su largo."""
    q = max(largo, medio) + 4
    v = o.cerca(x, z, q, pie, y0 + alto + int(medio * pende) + 10)
    a, l = v.X - x, v.Z - z
    if eje == "z":
        a, l = l, a
    y = v.Y
    tope = y0 + alto if not ruina else y0 + alto * np.clip(0.55 + (v.n1 - 0.4) * 2.2, 0.25, 1)
    caja = v.lleno((np.abs(a) < largo) & (np.abs(l) < medio) & (y >= pie) & (y < tope))
    dentro = (np.abs(a) < largo - 1.2) & (np.abs(l) < medio - 1.2) & (y >= y0)
    v.pinta(caja & dentro, "air")
    v.piedra(caja & ~dentro & ((np.abs(a) > largo - 2.6) | (np.abs(l) > medio - 2.6) | (y == y0 - 1)))
    hastial = v.lleno((np.abs(a) < largo) & (np.abs(a) > largo - 1.2) & (y >= y0 + alto) & (y < y0 + alto + (medio - np.abs(l)) * pende))
    v.piedra(hastial if not ruina else hastial & (a < 0) & (v.n1 < 0.62), False)
    n = max(1, int((2 * largo - 3) // paso))
    for i in range(n + 1):
        b = -largo + 1.5 + i * (2 * largo - 3) / n
        for m in (-1, 1):
            s = m * l - medio
            v.piedra((np.abs(a - b) < 0.8) & (s >= -0.2) & (s < 2.1 - np.maximum(0, y - y0 - alto * 0.55) * 0.5) & (y >= pie) & (y < np.minimum(tope, y0 + alto - 1)))
            if i < n:
                c = b + (2 * largo - 3) / n / 2
                h = (y0 + 2, y0 + alto - 4)
                if ruina:
                    v.labrada(caja & ojiva(a - c, y, 2.1, h[1]) & (s > -1.3) & (s < 0) & (y > h[0] - 1))
                    v.pinta(ojiva(a - c, y, 1.2, h[1]) & (np.abs(s + 0.6) < 0.9) & (y >= h[0]), "air")
                else:
                    ventana(v, -0.2 - s, a - c, h[0], 0.9, h[1], luces)
    for m in (-1, 1):  # el ventanal de cada hastial
        s = largo - m * a
        if ruina:
            v.labrada((caja | hastial) & ojiva(l, y, 3.1, y0 + alto - 3) & (s > 0) & (s < 1.3) & (y > y0 + 2))
            v.pinta(ojiva(l, y, 2.2, y0 + alto - 3) & (s > -0.3) & (s < 1.4) & (y > y0 + 3), "air")
        else:
            ventana(v, s, l, y0 + 4, 1.6, y0 + alto - 2, luces)
    if not ruina:
        v.labrada((np.abs(a) < largo + 0.5) & (np.abs(l) < medio + 0.9) & (np.abs(l) > medio - 0.6) & (y == y0 + alto - 1))
        tejado(v, v.lleno(np.abs(a) < largo + 0.9), l, medio, y0 + alto, pende)


def homenaje(o):
    """La casa del rey: portada apuntada en gradas entre dos torres, y detrás, la torre del homenaje."""
    v = o.en(-32, 31, -62, -14, S - 8, ALTO)
    x, z, y = v.X, v.Z, v.Y
    # La torre del homenaje, detrás y mucho más alta.
    zc, hx, hz, y1 = -42, 10.5, 8.5, S + 45
    planta = (np.abs(x) < hx) & (np.abs(z - zc) < hz)
    fuste = v.lleno(planta & (y >= S - 6) & (y < y1))
    v.piedra(superficie(fuste))
    v.pinta(fuste & (np.abs(x) < hx - 2) & (np.abs(z - zc) < hz - 2) & (y > S + 14), "air")
    for b in (-10, -3.4, 3.4, 10):  # pilastras
        v.piedra((np.abs(x - b) < 1) & (z - zc > 0) & (np.abs(z - zc) < hz + 1.1) & (y >= S - 6) & (y < y1 - 5))
        v.piedra((np.abs(x - b) < 1) & (z - zc < 0) & (np.abs(z - zc) < hz + 1.1) & (y >= S - 6) & (y < y1 - 5))
    for b in (-7.5, 0, 7.5):
        v.piedra((np.abs(z - zc - b) < 1) & (np.abs(x) < hx + 1.1) & (y >= S - 6) & (y < y1 - 5))
    for h in (S + 22, S + 31):
        v.labrada((np.abs(x) < hx + 1.3) & (np.abs(z - zc) < hz + 1.3) & ~planta & (y == h))
    for h in (S + 25, S + 34):
        for b in (-6.7, 0, 6.7):
            ventana(v, zc + hz - z, x - b, h, 1.2, h + 3)
            ventana(v, z - zc + hz, x - b, h, 1.2, h + 3)
        for b in (-3.8, 3.8):
            for m in (-1, 1):
                ventana(v, hx - m * x, z - zc - b, h, 1.2, h + 3)
    # Matacanes y almenas.
    vuela = lambda q: (np.abs(x) < hx + q) & (np.abs(z - zc) < hz + q)
    can = (np.floor(x) + np.floor(z)) % 2 == 0
    v.piedra(vuela(1.1) & ~planta & (y == y1 - 5) & can, False)
    v.piedra(vuela(2.1) & ~planta & (y == y1 - 4) & can, False)
    v.labrada(vuela(2.6) & ~vuela(-1) & (y == y1 - 3))
    v.madera(vuela(-1) & (y == y1 - 3))
    corona = vuela(2.6) & ~vuela(1.4)
    v.piedra(corona & (y >= y1 - 2) & (y < y1), False)
    v.piedra(corona & (y >= y1) & (y < y1 + 2) & (np.floor((x + z + 60) / 2) % 2 == 0), False)
    # El tejado, a cuatro aguas, con la cumbrera de cobre viejo.
    v.piedra(vuela(-0.5) & ~vuela(-1.7) & (y >= y1 - 2) & (y < y1 + 3), False)
    t = y - y1 - 3
    copa = v.lleno((t >= 0) & (np.abs(x) < hx + 0.8 - t * 0.36) & (np.abs(z - zc) < hz + 0.8 - t * 0.46))
    v.teja(superficie(copa))
    v.madera(vuela(0.8) & ~vuela(-1) & (y == y1 + 2))
    for b in range(-3, 4):
        o.pon(b, y1 + 23, zc, "oxidized_cut_copper")
        o.pon(b, y1 + 24, zc, "lightning_rod[facing=up]" if abs(b) == 3 else "polished_blackstone_wall")
    for b in (-4, 4):  # buhardillas
        for m in (-1, 1):
            s = m * (z - zc)
            c = v.lleno((np.abs(x - b) < 1.9) & (s > 2) & (s < hz - 0.6) & (y >= y1 + 3) & (y < y1 + 9 - np.abs(x - b) * 1.4))
            v.piedra(c, False)
            v.teja(c & (y >= y1 + 7.4 - np.abs(x - b) * 1.4))
            v.pinta(c & (np.abs(x - b) < 0.7) & (s > hz - 1.7) & (y > y1 + 3) & (y < y1 + 6), "yellow_stained_glass")
    # Cuatro garitas en las esquinas.
    for mx in (-1, 1):
        for mz in (-1, 1):
            cx, cz = mx * (hx + 0.8), zc + mz * (hz + 0.8)
            d = np.hypot(x - cx, z - cz)
            v.piedra((d < np.clip((y - y1 + 13) * 0.45, 0, 2.7)) & (y < y1 + 5) & (y > y1 - 13), False)
            v.labrada((d < 3.2) & ((y == y1 - 5) | (y == y1 + 4)))
            for q in range(4):
                o.pon(cx + 2.4 * math.cos(q * math.pi / 2), y1 + 1, cz + 2.4 * math.sin(q * math.pi / 2), "orange_stained_glass")
            v.cono(cx, cz, 3.6, y1 + 5, 11)
    # El cuerpo del portón, delante.
    frente = v.lleno((np.abs(x) < 11) & (z < F + 1) & (z > -35) & (y >= S - 5) & (y < S + 31))
    v.piedra(superficie(frente))
    v.pinta(frente & (np.abs(x) < 10) & (z < F - 2) & (z > -34) & (y > S + 14) & (y < S + 30), "air")
    v.labrada((np.abs(x) < 11) & (z >= F + 1) & (z < F + 2) & (y == S + 28))
    for b, h, w in ((-5.3, 17, 1.5), (0, 21, 1.6), (5.3, 17, 1.5)):  # tres ventanas altas
        ventana(v, F + 1 - z, x - b, S + h, w, S + h + 4)
    peto = (np.abs(x) < 8) & (z >= F + 1) & (z < F + 2.4)
    v.piedra(peto & (y == S + 27) & (np.floor(x) % 2 == 0), False)
    v.piedra(peto & (y >= S + 28) & (y < S + 31) & ((y < S + 30) | (np.floor(x / 2) % 2 == 0)), False)
    # La portada: cuatro arcos, cada uno más hondo, bajo un gablete.
    gablete = v.lleno((np.abs(x) < 7.8) & (z >= F + 1) & (z < F + 4) & (y > S) & (y < S + 20 - np.abs(x) * 1.05))
    v.piedra(gablete)
    v.labrada(gablete & (y >= S + 18.4 - np.abs(x) * 1.05))
    for k in range(4):
        w, y0 = 3.05 + k * 0.95, S + 7 + k * 0.4
        capa = (z >= F + k) & (z < F + k + 1)
        aro = v.lleno(ojiva(x, y, w + 0.95, y0) & ~ojiva(x, y, w, y0) & capa & (y > S))
        v.labrada(aro) if k % 2 else v.oscura(aro)
        v.pinta(ojiva(x, y, w, y0) & capa & (y > S), "air")
    for m in (-1, 1):  # los pináculos de los lados
        cx = m * 8.2
        d = np.maximum(np.abs(x - cx), np.abs(z - F - 2.6))
        v.piedra((d < 1.6) & (y > S) & (y < S + 15))
        v.labrada((d < 2.1) & ((y == S + 1) | (y == S + 8) | (y == S + 15)))
        v.labrada((y > S + 15) & (d < 1.5 - (y - S - 16) * 0.22))
    # El túnel del rey: seis de ancho y nueve de alto, con la reja en la fachada.
    v.pinta((np.abs(x) < 4.2) & (y >= S) & (y < S + 11) & (z > F - 18) & (z < F), "deepslate_bricks")
    v.pinta((np.abs(x) < 3.1) & (y > S) & (y < S + 10) & (z > F - 17) & (z < F + 1), "air")
    v.oscura((np.abs(x) < 4) & (y >= S + 10) & (z >= F) & (z < F + 1) & ojiva(x, y, 4, S + 7))
    v.pinta((np.abs(x) < 4.1) & (y == S) & (z > F - 18) & (z < F + 4), ("polished_deepslate", 3), ("deepslate_tiles", 2))
    v.pinta((np.abs(x) < 3.1) & (y > S) & (y < S + 10) & (z > F - 18) & (z < F - 17), "black_concrete")
    for q in range(F - 14, F - 2, 4):
        for m in (-4, 3):
            o.pon(m, S + 5, q, "shroomlight")
    # Los contrafuertes de los lados, rematados en pináculo, con un brasero.
    for m in (-1, 1):
        cx, cz = m * 19, -17
        d = np.maximum(np.abs(x - cx), np.abs(z - cz))
        v.piedra((d < 2.6 - np.floor((y - S) / 6) * 0.5) & (y > S) & (y < S + 17))
        for h in (S + 1, S + 6, S + 12):
            v.labrada((d < 3 - (h - S) // 6 * 0.5) & (y == h))
        v.labrada((y >= S + 17) & (d < 1.6 - (y - S - 17) * 0.22))
    for m in (-1, 1):
        torre(o, m * 12.5, -27, 4.6, 36, 17)
        nave(o, m * 20.5, -38, 6.5, 4.5, 19, 1.5, "x", paso=5, pie=S - 8)


def garitas(o):
    """Torrecillas que vuelan del muro por fuera: rompen la línea de las almenas."""
    for g in (24, 66 + 14, 112, 160, 200):
        if g == 80:
            continue
        x, z = sitio(g, FUERA + 1.2)
        v = o.cerca(x, z, 5, S, ADARVE + 24)
        d, y = np.hypot(v.X - x, v.Z - z), v.Y
        v.piedra((d < np.clip((y - ADARVE + 6) * 0.5, 0, 2.6)) & (y < ADARVE + 7), False)
        v.labrada((d < 3.1) & ((y == ADARVE) | (y == ADARVE + 6)))
        v.pinta((d < 1.6) & (y > ADARVE + 1) & (y < ADARVE + 6), "shroomlight")
        for q in range(4):
            f, l = v.hacia(g + 90 * q, x, z)
            v.pinta((np.abs(l) < 0.6) & (f > 1.5) & (y > ADARVE + 2) & (y < ADARVE + 5) & (d < 2.7), "orange_stained_glass")
        v.cono(x, z, 3.5, ADARVE + 7, 9)


def casa(o, x, z, y0, medio, largo, alto, eje, ruina):
    """Una casa de la aldea: zócalo de piedra, entramado de madera y tejado empinado."""
    v = o.cerca(x, z, largo + 4, y0 - 5, y0 + 22)
    a, l = (v.X - x, v.Z - z) if eje == "x" else (v.Z - z, v.X - x)
    y = v.Y
    tope = y0 + alto if not ruina else y0 + 2 + (v.n1 - 0.3) * 12
    caja = v.lleno((np.abs(a) < largo) & (np.abs(l) < medio) & (y >= y0 - 5) & (y < np.minimum(tope, y0 + alto)))
    pared = caja & ((np.abs(a) > largo - 1.1) | (np.abs(l) > medio - 1.1))
    v.piedra(caja & (y < y0))
    v.pinta(caja & ~pared & (y >= y0), "air")
    v.pinta(pared & (y >= y0), ("white_terracotta", 1), ("calcite", 2), ("mushroom_stem", 2))
    v.piedra(pared & (y >= y0) & (y < y0 + 2))
    poste = (np.floor(a + largo) % 3 == 0) & (np.abs(l) > medio - 1.1) | (np.abs(l) < 0.6) | (np.abs(a) > largo - 1.1) & (np.abs(l) > medio - 1.1) | (y == y0 + alto - 1) | (y == y0 + 2)
    v.madera(pared & (y >= y0 + 2) & poste)
    if ruina:
        return
    hueco = pared & (np.floor(a + largo) % 3 == 1) & (y == y0 + 3) & (np.abs(l) > medio - 1.1)
    v.pinta(hueco, "yellow_stained_glass")
    v.pinta(caja & ~pared & (y == y0 + 3) & (np.abs(l) > medio - 2.1), "shroomlight")
    v.pinta((np.abs(a) < largo) & (np.abs(a) > largo - 1.1) & (y >= y0 + alto) & (y < y0 + alto + (medio - np.abs(l)) * 1.3), "spruce_planks")
    tejado(v, v.lleno(np.abs(a) < largo + 0.9), l, medio, y0 + alto, 1.3)


def aldea(o):
    for x, z, medio, largo, alto, eje, ruina in ((20, 45, 3.5, 5, 5, "x", True), (31, 41, 3.5, 5.5, 5, "z", False), (22, 56, 3.5, 5, 6, "x", False), (36, 53, 3, 4.5, 5, "z", True), (31, 60, 3, 4, 5, "x", False)):
        casa(o, x, z, S - 8, medio, largo, alto, eje, ruina)
    v = o.cerca(27, 49, 4, S - 9, S)  # el pozo
    d = np.hypot(v.X - 27, v.Z - 49)
    v.piedra((d < 2.2) & (d > 1) & (v.Y >= S - 8) & (v.Y < S - 6))
    for m in (-1.6, 1.6):
        for h in range(3):
            o.pon(27 + m, S - 6 + h, 49, "spruce_fence")
    v.teja((np.abs(v.X - 27) < 2.6) & (np.abs(v.Z - 49) < 2) & (v.Y == S - 3))


def puente(o):
    """Del portón del sur al otro lado del valle: arcos altos, el del medio hundido, y una barbacana al final."""
    v = o.en(-14, 13, 34, 104, 0, S + 34)
    x, z, y = v.X, v.Z, v.Y
    t = (z - 40) % 11 - 5.5
    hueco = ojiva(t, y, 3.9, S - 14) & (y < S - 3)
    tramo = (z > 35) & (z < 82)
    cuerpo = v.lleno(tramo & (np.abs(x) < 3.4) & (y >= 1) & (y < S) & ~hueco)
    roto = (np.abs(z - 62 + (v.n1 - 0.5) * 6) < 3.6 + (y - S) * 0.12) & (y > 9)
    v.piedra(superficie(cuerpo) & ~roto)
    v.pinta(cuerpo & ~superficie(cuerpo) & ~roto & (np.abs(z - 62) < 6), ("cobblestone", 2), ("stone", 1))
    pila = v.lleno(tramo & (np.abs(np.abs(t) - 5.5) < 1.8) & (np.abs(x) < 4.8 - np.maximum(0, y - 12) * 0.12) & (y >= 1) & (y < S - 5))
    v.piedra(pila & ~roto)
    v.labrada(tramo & (np.abs(x) < 3.9) & (np.abs(x) > 3) & (y == S - 1) & ~roto)
    v.pinta(tramo & (np.abs(x) < 3.2) & (y == S - 1) & ~roto, ("cobblestone", 3), ("stone_bricks", 2), ("gravel", 1), ("mossy_cobblestone", 1))
    v.piedra(tramo & (np.abs(x) < 3.9) & (np.abs(x) > 3) & (y >= S) & ((y < S + 1) | (np.floor(z / 2) % 3 == 0) & (y < S + 2)) & ~roto, False)
    v.madera(v.lleno((np.abs(z - 62) < 6) & (np.abs(x) < 1.6) & (y == S - 1)) & v.aire() & (v.azar < 0.85))
    for k in (40, 51, 73):  # faroles
        for m in (-4, 3):
            o.pon(m, S + 1, k, "polished_blackstone_wall")
            o.pon(m, S + 2, k, "lantern[hanging=false]")
    # La barbacana.
    for m in (-1, 1):
        torre(o, m * 7.5, 87, 3.6, 13 if m > 0 else 16, 11, rota=m > 0, pie=S - 12)
    muro = v.lleno((np.abs(x) < 7) & (np.abs(z - 87) < 1.9) & (y >= S - 6) & (y < S + 11))
    v.piedra(muro)
    v.labrada(muro & ojiva(x, y, 4.1, S + 4) & (y >= S))
    v.pinta(muro & ojiva(x, y, 3.1, S + 4) & (y >= S), "air")
    v.piedra((np.abs(x) < 7) & (np.abs(z - 87) < 2.6) & (y >= S + 11) & (y < S + 13) & ((y < S + 12) | (np.floor(x / 2) % 2 == 0)) & (np.abs(z - 87) > 1.4), False)


def acueducto(o):
    """Traía el agua de la montaña del oeste: dos órdenes de arcos, rotos por el medio."""
    v = o.en(-112, -36, -20, -8, 0, S + 14)
    x, z, y = v.X, v.Z + 14, v.Y
    t = (x + 200) % 12 - 6
    alto = S + 9
    cuerpo = (np.abs(z) < 2) & (y >= 1) & (y < alto)
    arcos = ojiva(t, y, 4.2, S - 14) & (y < S - 6) | ojiva(t, y, 4.2, S + 1) & (y > S - 5) & (y < S + 8)
    roto = (np.abs(x + 72 + (v.n1 - 0.5) * 8) < 5 + (y - 14) * 0.24) & (y > 12 + (v.n2 - 0.5) * 8)
    m = v.lleno(cuerpo & ~arcos & ~roto)
    v.piedra(superficie(m))
    v.piedra((np.abs(np.abs(t) - 6) < 1.7) & (np.abs(z) < 3) & (y >= 1) & (y < S - 5) & ~roto)
    v.labrada((np.abs(z) < 2.7) & ((y == S - 5) | (y == alto - 1)) & ~roto)
    v.pinta((np.abs(z) < 1) & (y == alto - 1) & ~roto, ("moss_block", 2), ("mossy_cobblestone", 1))


def verdor(o):
    """Hiedra que baja por los muros."""
    rng = np.random.default_rng(9)
    hoja = lambda: "oak_leaves[persistent=true]" if rng.random() < 0.6 else "azalea_leaves[persistent=true]"
    for r, y0, n in ((23.8, ADARVE - 1, 38), (FUERA + 1.6, ADARVE - 3, 60)):
        for _ in range(n):
            g, y = rng.uniform(0, 360), y0 - rng.integers(0, 3)
            if min(abs((g - q + 180) % 360 - 180) for q in PUERTAS) < 19 or abs(g - 270) < 38 or 48 < g < 76:
                continue
            for h in range(int(rng.integers(3, 10))):
                x, z = sitio(g + rng.uniform(-1.6, 1.6), r)
                if o.ver(x, y - h, z) == "air":
                    o.pon(x, y - h, z, hoja())


def trastos(o):
    """Lo que ha quedado de otras batallas. Da cobertura en el borde y deja libre el centro."""
    # Restos de un claustro: dos arcos en pie y columnas partidas.
    v = o.en(-27, 27, -27, 27, S, S + 20)
    y = v.Y
    for g in (20, 200):
        x, z = sitio(g, 20)
        f, l = v.hacia(g, x, z)
        m = v.lleno((np.abs(f) < 1.1) & (np.abs(l) < 4.6) & (y > S) & (y < S + 11 + (v.n2 - 0.5) * 5) & ~ojiva(l, y, 2.6, S + 5))
        v.piedra(m)
        v.labrada(m & ojiva(l, y, 3.5, S + 5) & (y > S + 4))
        v.labrada((np.abs(f) < 1.7) & (np.abs(np.abs(l) - 3.6) < 1.6) & (y == S + 1))
    for g, h in ((48, 4), (118, 7), (146, 3), (338, 8)):
        x, z = sitio(g, 20.5)
        d, c = np.maximum(np.abs(v.X - x), np.abs(v.Z - z)), np.hypot(v.X - x, v.Z - z)
        v.labrada((d < 1.9) & (y == S + 1))
        v.piedra((c < 1.5) & (y > S + 1) & (y < S + 1 + h + (v.n2 - 0.5) * 4))
        if h > 7:
            v.labrada((d < 1.9) & (y >= S + 1 + h) & (y < S + 3 + h))
        else:  # el trozo que falta, tumbado al lado
            a = math.radians(g + 78)
            v.viga((x + 2.6 * math.cos(a), S + 1.6, z + 2.6 * math.sin(a)), (x + 6 * math.cos(a), S + 1.6, z + 6 * math.sin(a)), 1.4, ("stone_bricks", 3), ("cracked_stone_bricks", 2), ("mossy_stone_bricks", 1))
    # Lienzos de tapia, derruidos: sirven de parapeto.
    for g, n in ((36, 4), (165, 4.5), (78, 3), (195, 3.5)):
        x, z = sitio(g, 16.5)
        f, l = v.hacia(g, x, z)
        m = v.lleno((np.abs(f) < 1) & (np.abs(l) < n) & (y > S) & (y < S + 1.4 + (v.n1 - 0.3) * 5 - np.abs(l) * 0.35))
        v.piedra(m)
        v.piedra((np.hypot(f - 1.6, l - n + 1) < 1.3) & (y == S + 1))
    # Una catapulta a medio desmontar, al suroeste.
    cx, cz = sitio(128, 21)
    for m in (-2, 2):
        for k in range(-4, 5):
            o.pon(cx + k, S + 2, cz + m, "stripped_oak_wood")
        for h in range(3, 8):
            o.pon(cx + 0.5 + (h - 7) * 0.5, S + h, cz + m, "stripped_dark_oak_wood")
            o.pon(cx + 0.5 - (h - 7) * 0.5, S + h, cz + m, "stripped_dark_oak_wood")
        for r in (-3, 3):
            for q in range(12):
                b = q * math.pi / 6
                o.pon(cx + r + 1.5 * math.cos(b), S + 2.4 + 1.5 * math.sin(b), cz + m * 1.5, "dark_oak_planks")
            o.pon(cx + r, S + 2, cz + m * 1.5, "iron_block")
    for k in range(-2, 3):
        o.pon(cx + 0.5, S + 7, cz + k, "iron_block" if abs(k) == 2 else "dark_oak_planks")
    for k in range(12):
        o.pon(cx - 3 + k * 0.72, S + 3 + k * 0.68, cz, "stripped_oak_wood")
    v.pinta((((v.X - cx - 6.6) / 1.7) ** 2 + ((y - S - 11.4) / 1.3) ** 2 + ((v.Z - cz) / 1.7) ** 2) < 1, "dark_oak_planks")
    v.pinta((((v.X - cx - 6.6)) ** 2 + ((y - S - 12.4)) ** 2 + ((v.Z - cz)) ** 2) < 1.5, ("cobblestone", 1), ("magma_block", 1))
    # Provisiones, armas y lumbre.
    for g, r, cosas in (
        (12, 22.4, ((0, 1, 0, "barrel[facing=up]"), (1, 1, 0, "barrel[facing=up]"), (0, 2, 0, "barrel[facing=up]"), (0, 1, 1, "hay_block[axis=y]"), (1, 1, 1, "spruce_slab[type=bottom]"))),
        (105, 22.6, ((0, 1, 0, "hay_block[axis=x]"), (1, 1, 0, "hay_block[axis=x]"), (0, 2, 0, "hay_block[axis=z]"), (-1, 1, 0, "barrel[facing=up]"))),
        (168, 22.4, ((0, 1, 0, "smithing_table"), (0, 1, 1, "anvil[facing=east]"), (0, 1, -1, "grindstone[face=floor,facing=east]"), (-1, 1, 1, "barrel[facing=up]"))),
        (345, 22.4, ((0, 1, 0, "hay_block[axis=x]"), (0, 2, 0, "hay_block[axis=y]"), (0, 1, 1, "spruce_fence"), (0, 1, -1, "spruce_fence"))),
        (195, 24, ((0, 1, 0, "bone_block[axis=x]"), (0, 1, 1, "skeleton_skull[rotation=6]"), (1, 1, 0, "bone_block[axis=z]"), (1, 2, 0, "skeleton_skull[rotation=11]"))),
    ):
        x, z = sitio(g, r)
        for a, b, c, que in cosas:
            o.pon(math.floor(x) + a, S + b, math.floor(z) + c, que)
    for g in (30, 60, 120, 150, 210, 330):
        x, z = sitio(g, 24.2)
        for h, que in ((1, "polished_blackstone"), (2, "polished_blackstone_wall"), (3, "polished_blackstone"), (4, "campfire[lit=true]")):
            o.pon(x, S + h, z, que)
    # Faroles por la vía del rey.
    for z in (-11, -15, -19):
        for m in (-1, 1):
            for h, que in ((1, "polished_deepslate"), (2, "polished_deepslate_wall"), (3, "polished_deepslate_wall"), (4, "lantern[hanging=false]")):
                o.pon(m * 5 - 0.5, S + h, z, que)


def unir(e):
    """Las rejas, las vallas y los muretes, enganchados a lo que tienen al lado: la estructura se coloca tal cual, sin que el juego los retoque."""
    def clase(b):
        return "reja" if b.startswith("iron_bars") else "valla" if "_fence" in b else "murete" if b.split("[")[0].endswith("_wall") else None

    def macizo(b):
        n = b.split("[")[0]
        return not any(q in n for q in ("air", "barrier", "slab", "torch", "lantern", "chain", "skull", "campfire", "leaves", "dripstone", "lava", "anvil", "grindstone", "_wall", "fence", "bars")) or n == "barrier"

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
    puente(o)
    acueducto(o)
    nave(o, 47, -4, 12.5, 6.5, 14, 1.5, "z")
    nave(o, -47, 13, 12.5, 6, 15, 1.4, "z", ruina=True)
    aldea(o)
    bosque(o)
    suelo(o)
    muralla(o)
    garitas(o)
    torre(o, 27.1, 24.4, 5.2, 29, 18, campanas=True)
    torre(o, -27.1, 24.4, 5.2, 27, rota=True)
    for m in (-1, 1):
        torre(o, m * 27.6, -24.8, 5.2, 34, 19)
    boquete(o)
    homenaje(o)
    rejas = [None] + [puerta(o, g) for g in PUERTAS]
    trastos(o)
    verdor(o)
    rejas[0] = [[x, y, F] for x in range(-3, 3) for y in range(S + 1, S + 10)]
    for q in rejas:
        for x, y, z in q:
            o.pon(x, y, z, "iron_bars")
    unir(o)
    o.rejas = rejas
    return o, S, 13
