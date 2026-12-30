"""El escenario del Rey Creeper (mod/.../juego/Fortaleza.java): el patio de armas de una fortaleza en ruinas, sobre una isla que flota.

Lo escribe generar_juegos.py. Al norte, el portón del rey, con forma de cara de creeper; en los otros tres lados, las puertas por las que salen sus tropas.
Las rejas de las cuatro se abren durante el combate: sus bloques van aparte, en juegos.json («rejas»), en el orden norte, este, sur y oeste.
"""
import math

import numpy as np

S = 30  # el suelo del patio
PATIO, MURO, FUERA = 25.5, 26, 33  # hasta dónde se anda, y la muralla por dentro y por fuera
ADARVE = S + 11  # el suelo del paso de ronda
PUERTAS = (0, 90, 180)
TORRES = ((42, 27, "punta"), (138, 25, "rota"), (222, 33, "punta"), (318, 33, "punta"))


def ondas(j, escala, semilla):
    """Ruido suave de 0 a 1, para que la piedra envejezca a manchas y no a puntos."""
    f = np.zeros(j.X.shape, np.float32)
    rng = np.random.default_rng(semilla)
    for _ in range(7):
        d = rng.normal(size=3)
        d *= rng.uniform(0.6, 1.7) / np.linalg.norm(d) / escala
        f += np.sin(j.XC * d[0] + j.Y * d[1] + j.ZC * d[2] + rng.uniform(0, 7))
    return 0.5 + f / 7


class Obra:
    def __init__(self, j):
        self.j = j
        self.e = j.Escena(77)
        self.n1, self.n2 = ondas(j, 3.2, 1), ondas(j, 1.6, 2)

    def piedra(self, donde, musgo=True):
        """Sillares viejos: oscuros y con musgo abajo, claros y agrietados arriba."""
        e, j, n1, n2 = self.e, self.j, self.n1, self.n2
        alto = (j.Y - S) / 26 + (n1 - 0.5) * 1.1
        e.pinta(donde, ("stone_bricks", 8), ("cracked_stone_bricks", 2), ("stone", 1))
        e.pinta(donde & (alto > 0.62), ("stone_bricks", 4), ("andesite", 3), ("polished_andesite", 2), ("cracked_stone_bricks", 1))
        e.pinta(donde & (n2 > 0.68), ("tuff_bricks", 4), ("polished_tuff", 1), ("tuff", 1))
        e.pinta(donde & (alto < 0.12), ("deepslate_bricks", 4), ("cracked_deepslate_bricks", 1), ("stone_bricks", 2), ("cobbled_deepslate", 1))
        if musgo:
            e.pinta(donde & (alto < 0.3) & (n2 < 0.45), ("mossy_stone_bricks", 4), ("mossy_cobblestone", 2), ("moss_block", 0.6))

    def oscura(self, donde):
        self.e.pinta(donde, ("deepslate_tiles", 6), ("cracked_deepslate_tiles", 1.5), ("deepslate_bricks", 2), ("polished_deepslate", 1))

    def polar(self, g):
        """Hacia fuera y de lado, desde el centro, en esa dirección."""
        a, j = math.radians(g), self.j
        return j.XC * math.cos(a) + j.ZC * math.sin(a), -j.XC * math.sin(a) + j.ZC * math.cos(a)

    def sitio(self, g, r, lado=0):
        a = math.radians(g)
        return r * math.cos(a) - lado * math.sin(a), r * math.sin(a) + lado * math.cos(a)


def isla(o):
    e, j = o.e, o.j
    borde = 43 + 3 * np.sin(np.radians(j.ANG * 5 + 40)) + 2 * np.sin(np.radians(j.ANG * 11)) + (o.n1 - 0.5) * 5
    fondo = S - 1 - 25 * np.clip(1 - (j.RAD / borde) ** 1.6, 0, 1) - 5 * (o.n2 - 0.35)
    # Las agujas de roca que cuelgan.
    rng = np.random.default_rng(4)
    for _ in range(26):
        a, r, k = rng.uniform(0, 2 * math.pi), 34 * math.sqrt(rng.random()), rng.uniform(3, 7)
        d = np.hypot(j.XC - r * math.cos(a), j.ZC - r * math.sin(a))
        fondo = np.minimum(fondo, S - 9 - (1 - d / k) * k * 2.7 * (1 - r / 60) + np.where(d < k, 0, 99))
    roca = (j.RAD < borde) & (j.Y < S) & (j.Y >= fondo)
    m = j.superficie(roca)
    e.pinta(m, ("stone", 5), ("andesite", 2), ("cobblestone", 1))
    e.pinta(m & (o.n1 + (S - j.Y) / 40 > 0.8), ("deepslate", 4), ("cobbled_deepslate", 2), ("tuff", 1))
    e.pinta(m & (o.n2 > 0.72), ("tuff", 3), ("stone", 1))
    # Fuera de la muralla, hierba rala.
    fuera = roca & (j.Y == S - 1) & (j.RAD > FUERA - 1)
    e.pinta(fuera, ("coarse_dirt", 2), ("grass_block", 5), ("podzol", 1), ("moss_block", 1))
    e.pinta(fuera & (o.n2 > 0.6), ("cobblestone", 1), ("mossy_cobblestone", 2), ("gravel", 1))
    e.pinta(roca & (j.Y == S - 2) & (j.RAD > borde - 2.5), ("dirt", 2), ("rooted_dirt", 1))


def suelo(o):
    e, j = o.e, o.j
    p = (j.RAD < PATIO + 1) & (j.Y == S)
    e.pinta((j.RAD < PATIO + 1) & (j.Y == S - 1), "stone")
    # Losas en anillos, a hiladas de ancho desigual, comidas por la tierra.
    anillo = np.floor((j.RAD + 0.8) / 3).astype(int)
    losa = np.floor(j.ANG / np.where(anillo < 3, 24, np.where(anillo < 6, 12, 8)) + anillo * 0.37).astype(int)
    tono = (losa * 7 + anillo * 5) % 6
    for k, b in enumerate((("stone_bricks", "cracked_stone_bricks"), ("tuff_bricks", "polished_tuff"), ("stone_bricks", "cracked_stone_bricks"), ("stone", "stone_bricks"), ("tuff_bricks", "tuff"), ("stone_bricks", "stone"))):
        e.pinta(p & (tono == k), (b[0], 5), (b[1], 2))
    junta = ((j.RAD + 0.8) % 3 < 0.75) & (j.RAD > 7)
    e.pinta(p & junta, ("tuff", 3), ("cobbled_deepslate", 1), ("mossy_cobblestone", 1))
    e.pinta(p & (o.n1 > 0.69) & (j.RAD > 9), ("cracked_stone_bricks", 2), ("cobblestone", 2), ("tuff", 1))
    e.pinta(p & (o.n1 > 0.8) & (j.RAD > 9), ("gravel", 2), ("coarse_dirt", 3), ("packed_mud", 1))
    e.pinta(p & (o.n1 < 0.32) & (j.RAD > 9), ("mossy_stone_bricks", 4), ("mossy_cobblestone", 2))
    e.pinta(p & (o.n1 < 0.2) & (j.RAD > 9), ("moss_block", 3), ("mossy_cobblestone", 2))
    # El camino del rey, del portón al centro.
    via = p & (np.abs(j.XC + 0.5) < 3.6) & (j.ZC < -8)
    e.pinta(via, ("polished_deepslate", 4), ("deepslate_tiles", 3), ("cracked_deepslate_tiles", 1))
    e.pinta(via & (np.abs(j.XC + 0.5) > 2.6), ("polished_blackstone_bricks", 3), ("cracked_polished_blackstone_bricks", 1))
    # El escudo del centro: una cara de creeper, en cobre viejo sobre pizarra.
    e.pinta(p & (j.RAD < 8.6), ("polished_deepslate", 5), ("deepslate_tiles", 3))
    e.pinta(p & (np.abs(j.RAD - 8.2) < 0.75), ("chiseled_tuff_bricks", 2), ("polished_tuff", 1))
    cara = p & (np.maximum(np.abs(j.XC + 0.5), np.abs(j.ZC + 0.5)) < 5.6) & (j.RAD < 7.5)
    e.pinta(cara, ("oxidized_cut_copper", 5), ("weathered_cut_copper", 2), ("oxidized_copper", 2))
    for x0, x1, z0, z1 in ((-4, -2, -4, -2), (1, 3, -4, -2), (-1, 0, -1, 3), (-2, 1, 0, 2), (-3, -2, 1, 4), (1, 2, 1, 4)):
        e.pinta(p & (j.XC >= x0) & (j.XC <= x1) & (j.ZC >= z0) & (j.ZC <= z1), "black_concrete")
    # Brasas en las grietas de los impactos.
    rng = np.random.default_rng(12)
    for g, r in ((28, 18), (112, 19), (158, 16), (207, 18), (333, 17), (65, 14)):
        x, z = o.sitio(g, r)
        d = np.hypot(j.XC - x, j.ZC - z)
        e.pinta(p & (d < 2.6 + (o.n2 - 0.5) * 2), ("blackstone", 3), ("basalt", 1), ("gravel", 1), ("cobbled_deepslate", 2))
        for _ in range(4):
            a = rng.uniform(0, 7)
            for k in range(1, 5):
                a += rng.uniform(-0.5, 0.5)
                e.pon(x + k * math.cos(a), S, z + k * math.sin(a), "magma_block" if k < 3 else "blackstone")
    # A los lados del portón, dos fosos de lava; encima se anda, sobre bloques que no se ven.
    for g in (236, 304):
        fuera, lado = o.polar(g)
        foso = (np.abs(lado) < 6.5) & (j.RAD > 20.5) & (j.RAD < 25)
        orilla = (np.abs(lado) < 7.6) & (j.RAD > 19.4) & (j.RAD < 26) & ~foso
        o.oscura(orilla & (j.Y == S))
        e.pinta(orilla & (j.Y == S) & (np.floor(j.XC + j.ZC) % 4 == 0), "gilded_blackstone")
        e.pinta(foso & (j.Y == S - 3), "blackstone")
        e.pinta(foso & (j.Y == S - 2), "lava")
        e.pinta(foso & (j.Y == S - 1), "air")
        e.pinta(foso & (j.Y == S), "barrier")
        e.pinta(orilla & ((j.Y == S - 1) | (j.Y == S - 2)), ("blackstone", 2), ("magma_block", 1))


def muralla(o):
    e, j = o.e, o.j
    lienzo = (j.RAD >= MURO) & (j.RAD < FUERA) & (j.Y >= S - 1) & (j.Y < ADARVE)
    cara = lienzo & ((j.RAD < MURO + 1.3) | (j.RAD > FUERA - 1.3) | (j.Y == ADARVE - 1) | (j.Y == S - 1))
    o.piedra(cara)
    # Contrafuertes, con su remate en talud, y entre ellos arcos ciegos.
    k = (j.ANG + 7.5) % 15 - 7.5
    arco = np.abs(np.radians(k) * 26)
    contra = (arco < 1.3) & (j.RAD >= MURO - 1.2 + np.maximum(0, (j.Y - S - 6) * 0.3)) & (j.RAD < MURO + 1) & (j.Y > S - 1) & (j.Y < ADARVE - 1)
    q = (j.ANG % 15) - 7.5
    ciego = np.abs(np.radians(q) * 26)
    hueco = (j.RAD < MURO + 0.9) & (j.RAD >= MURO - 0.2) & (j.Y > S + 1) & (np.hypot(ciego, np.maximum(0, j.Y - S - 6.2)) < 2.1) & (j.Y < S + 9)
    e.pinta(hueco & lienzo, "air")
    o.oscura(lienzo & (np.hypot(ciego, np.maximum(0, j.Y - S - 6.2)) < 2.1) & (j.Y > S + 1) & (j.Y < S + 9) & (j.RAD >= MURO + 0.9) & (j.RAD < MURO + 2.2))
    o.piedra(contra)
    # La imposta y los canes que sostienen el paso de ronda.
    e.pinta((j.RAD >= MURO - 1) & (j.RAD < MURO + 0.5) & (j.Y == ADARVE - 1), ("polished_andesite", 3), ("stone_bricks", 2))
    canes = (j.RAD >= MURO - 0.9) & (j.RAD < MURO + 0.3) & (j.Y == ADARVE - 2) & (np.floor(j.ANG / 2.5) % 2 == 0)
    o.piedra(canes)
    # El paso de ronda y sus dos petos almenados.
    paso = (j.RAD >= MURO - 0.6) & (j.RAD < FUERA) & (j.Y == ADARVE)
    e.pinta(paso, ("stone_bricks", 3), ("cobblestone", 2), ("andesite", 2), ("mossy_cobblestone", 1))
    e.pinta(paso & (np.abs(j.RAD - 29.5) < 1.2), ("spruce_planks", 5), ("stripped_spruce_wood", 1))
    diente = np.floor(j.ANG / 3.6) % 2 == 0
    for r0, r1 in ((MURO - 0.6, MURO + 0.7), (FUERA - 1.3, FUERA)):
        peto = (j.RAD >= r0) & (j.RAD < r1)
        o.piedra(peto & (j.Y == ADARVE + 1), False)
        if r0 < MURO:  # por este lado se mira: las almenas, bajas y separadas
            o.piedra(peto & (j.Y == ADARVE + 2) & (np.floor(j.ANG / 3.6) % 3 == 0), False)
            continue
        o.piedra(peto & (j.Y == ADARVE + 2) & diente, False)
        e.pinta(peto & (j.Y == ADARVE + 3) & diente, "stone_brick_slab[type=bottom]")
    e.pinta((j.RAD >= FUERA - 1.3) & (j.RAD < FUERA) & (j.Y > ADARVE + 2) & (j.Y < ADARVE + 7) & (e.W == 0), "barrier")
    # El derrumbe del sureste: falta un trozo de muro, y lo que cayó hace rampa.
    fuera, lado = o.polar(62)
    boquete = (fuera > 20) & (np.abs(lado + (o.n1 - 0.5) * 3) < 2.6 + np.maximum(0, j.Y - S - 3) * 0.42) & (j.RAD > MURO - 1.5) & (j.RAD < FUERA + 0.5) & (j.Y > S + 1 + (o.n2 - 0.5) * 3)
    andamio = (np.abs(j.RAD - 29.5) < 1.6) & (j.Y == ADARVE)
    e.pinta(boquete, "air")
    e.pinta(boquete & andamio, ("oak_planks", 3), ("spruce_planks", 2))
    e.pinta(boquete & (np.abs(j.RAD - 29.5) < 1.9) & (j.Y == ADARVE - 1) & (np.floor(lado) % 3 == 0), "stripped_oak_wood")
    e.pinta(boquete & (np.abs(np.abs(j.RAD - 29.5) - 1.9) < 0.5) & (j.Y == ADARVE + 1), "spruce_fence")
    monton = (j.Y > S) & (j.Y < S + 1 + 4.6 * np.clip(1 - np.hypot((fuera - 26.5) / 5, lado / 6), 0, 1) + (o.n2 - 0.5) * 2) & (fuera > 20) & (np.hypot((fuera - 26.5) / 5, lado / 6) < 1)
    e.pinta(monton, ("cobblestone", 4), ("stone_bricks", 2), ("cracked_stone_bricks", 2), ("mossy_cobblestone", 2), ("gravel", 1))


def puerta(o, g):
    """Una puerta de la tropa: túnel con arco, reja y dos antorchas; por detrás no se ve la salida."""
    e, j = o.e, o.j
    fuera, lado = o.polar(g)
    lado = lado + (0.5 if g in (0, 90) else -0.5 if g == 180 else 0)
    arco = lambda r, y0: np.hypot(lado, np.maximum(0, j.Y - y0)) < r
    marco = (fuera > MURO - 2) & (fuera < FUERA + 0.5) & (j.Y >= S) & (j.Y < ADARVE + 5)
    torreta = marco & (np.abs(lado) < 6.2)
    o.piedra(torreta & ((np.abs(lado) > 5) | (fuera < MURO) | (fuera > FUERA - 1) | (j.Y == ADARVE - 1)) & (j.Y < ADARVE))
    e.pinta(torreta & (fuera < MURO - 0.6) & (j.Y >= ADARVE) & (j.Y < ADARVE + 2), ("stone_bricks", 3), ("cracked_stone_bricks", 1))
    e.pinta(torreta & (fuera < MURO - 0.6) & (j.Y >= ADARVE + 2) & (j.Y < ADARVE + 4) & (np.floor(lado + 0.5) % 4 < 2), ("stone_bricks", 3), ("mossy_stone_bricks", 1))
    # El hueco, el arco de dovelas y la bóveda oscura.
    e.pinta(marco & arco(3.9, S + 4.5) & (j.Y > S) & (fuera < FUERA) & (j.Y < ADARVE - 1), "deepslate_bricks")
    e.pinta((fuera > MURO - 2) & (fuera < MURO - 0.9) & arco(4.2, S + 4.5) & ~arco(3, S + 4.5) & (j.Y > S), ("polished_andesite", 1), ("chiseled_stone_bricks", 1))
    e.pinta((fuera > MURO - 2.6) & (fuera < FUERA - 1.5) & arco(3, S + 4.5) & (j.Y > S), "air")
    e.pinta((fuera > MURO - 2) & (fuera < FUERA) & (np.abs(lado) < 4) & (j.Y == S), ("polished_deepslate", 3), ("deepslate_tiles", 2))
    e.pinta((fuera >= FUERA - 1.5) & (fuera < FUERA) & arco(3.4, S + 4.5) & (j.Y > S), "black_concrete")
    # Una calavera de creeper sobre la clave.
    for x in range(-3, 4):
        for h in range(6):
            negro = h in (3, 4) and abs(x) in (1, 2) or h == 2 and x == 0 or h == 1 and abs(x) < 2 or h == 0 and abs(x) == 1
            a, b = o.sitio(g, MURO - 2.6, x)
            e.pon(math.floor(a + 1e-6), ADARVE - 2 + h, math.floor(b + 1e-6), "black_concrete" if negro else "green_terracotta" if (x + h) % 3 else "moss_block")
    for m in (-1, 1):
        for h, b in ((1, "polished_blackstone_wall"), (2, "polished_blackstone_wall"), (3, "polished_blackstone"), (4, "campfire[lit=true]")):
            x, z = o.sitio(g, MURO - 3.2, m * 5.4)
            e.pon(math.floor(x), S + h, math.floor(z), b)
    reja = (fuera > MURO - 1.1) & (fuera < MURO - 0.05) & arco(3, S + 4.5) & (j.Y > S)
    return [[int(v) for v in (x - j.M, y, z - j.M)] for x, y, z in np.argwhere(reja)]


def torre(o, g, alto, como):
    e, j = o.e, o.j
    x, z = o.sitio(g, 36.5)
    d, a = np.hypot(j.XC - x, j.ZC - z), np.degrees(np.arctan2(j.ZC - z, j.XC - x)) % 360
    r, y1 = 5.2, S + alto
    cima = y1 if como != "rota" else y1 - 7 + 6 * np.sin(np.radians(a * 2 + 60)) + 3 * (o.n2 - 0.5) * 4
    fuste = (d < r + np.maximum(0, S + 4 - j.Y) * 0.3) & (j.Y >= S - 6) & (j.Y < cima)
    o.piedra(j.superficie(fuste))
    e.pinta(fuste & (d < r - 1.2) & (j.Y > S), "air")
    for y in (S + 13, S + 21):  # cordones
        e.pinta((np.abs(d - r) < 0.7) & (j.Y == y) & (j.Y < cima - 1), ("polished_andesite", 2), ("polished_tuff", 1))
    # Saeteras con luz dentro.
    for y in (S + 15, S + 18.5, S + 23):
        for q in range(0, 360, 45):
            b = math.radians(q + (22 if y == S + 18.5 else 0))
            for h in range(2):
                p = (x + (r - 0.6) * math.cos(b), y + h, z + (r - 0.6) * math.sin(b))
                if e.ver(*(math.floor(v) for v in p)) != "air":
                    e.pon(*p, "yellow_stained_glass")
                    e.pon(x + (r - 1.7) * math.cos(b), y + h, z + (r - 1.7) * math.sin(b), "shroomlight")
    if como == "rota":
        # Vigas quemadas que asoman, y un estandarte medio caído.
        for q, h in ((20, 14), (95, 16), (170, 11), (260, 17)):
            b = math.radians(q)
            for k in range(-3, 7):
                e.pon(x + k * math.cos(b), S + h + k * 0.3, z + k * math.sin(b), "stripped_dark_oak_log" if k < 4 else "coal_block")
        return
    # El cuerpo de arriba vuela sobre canes, con sus almenas.
    vuelo = (d < r + 1.6) & (d > r - 1) & (j.Y >= y1 - 1) & (j.Y < y1 + 5)
    e.pinta((d < r + 1.4) & (d > r - 0.4) & (j.Y == y1 - 2) & (np.floor(a / 15) % 2 == 0), "stone_bricks")
    o.piedra(vuelo, False)
    e.pinta(vuelo & (j.Y >= y1 + 1) & (j.Y < y1 + 4) & (np.floor((a + 7.5) / 15) % 3 == 0) & (d > r), "air")
    e.pinta((d < r + 1) & (j.Y == y1), "spruce_planks")
    e.pinta((np.abs(d - r) < 0.6) & (j.Y == y1 + 1) & (np.floor(a / 45) % 2 == 0), "lantern[hanging=false]")
    # El tejado, un cono con la caída algo curva y tejas de dos tonos.
    t = (j.Y - y1 - 5) / 15
    cono = (t >= 0) & (t <= 1) & (d < (r + 2.9) * (1 - np.clip(t, 0, 1)) ** 1.25 + 0.5)
    teja = j.superficie(cono)
    e.pinta(teja, ("deepslate_tiles", 3), ("dark_prismarine", 3))
    e.pinta(teja & ((j.Y + np.floor(a / 20)) % 4 == 0), ("polished_deepslate", 1))
    e.pinta(teja & (o.n2 > 0.74), ("warped_planks", 1), ("dark_prismarine", 1))
    e.pinta((d < r + 3.2) & (d > r + 1.4) & (j.Y == y1 + 4), ("dark_oak_planks", 1))
    for h in range(20, 27):
        e.pon(x, y1 + h, z, "gold_block" if h in (20, 26) else "iron_bars" if h < 23 else "polished_blackstone_wall")
    for k in range(1, 8):  # el gallardete, al viento
        for h in range(3 if k < 4 else 2 if k < 6 else 1):
            e.pon(x + k * 0.9, y1 + 25 - h - math.sin(k * 0.8) * 0.8, z + k * 0.45, "lime_wool" if (k + h) % 5 else "green_wool")


def estandarte(o, g, r, y, ancho=5, alto=9):
    """Tela verde con la cara del creeper, deshilachada por abajo."""
    e = o.e
    dibujo = ("#..#", "#..#", ".##.", "####", "#..#") if ancho == 4 else ("##.##", "##.##", "..#..", ".###.", ".#.#.")
    x, z = o.sitio(g, r)
    for i in range(-1, ancho + 1):
        a, b = o.sitio(g, r, i - ancho / 2 + 0.5)
        e.pon(math.floor(a), y + 1, math.floor(b), "stripped_dark_oak_wood")
    for i in range(ancho):
        largo = alto - (0, 2, 1, 3, 0)[i % 5]
        a, b = o.sitio(g, r, i - ancho / 2 + 0.5)
        for h in range(largo):
            negro = 2 <= h < 7 and dibujo[h - 2][i] == "#"
            e.pon(math.floor(a), y - h, math.floor(b), "black_wool" if negro else "green_wool" if i in (0, ancho - 1) else "lime_wool")


def torreon(o):
    """La casa del rey: una cara de creeper de piedra musgosa, y su boca es el portón."""
    e, j = o.e, o.j
    x = j.XC + 0.5
    f = -24  # por dónde va la fachada
    bloque = (np.abs(x) < 13) & (j.ZC <= f) & (j.ZC > f - 19) & (j.Y >= S - 3) & (j.Y < S + 27)
    # La cabeza no es una caja: los cantos van achaflanados y la frente se echa hacia delante.
    chaflan = np.abs(x) + np.maximum(0, j.ZC - f + 4) * 1.0 < 13.6
    ceja = (np.abs(x) < 12) & (j.ZC > f) & (j.ZC <= f + 2) & (j.Y >= S + 20) & (j.Y < S + 23)
    todo = bloque & chaflan | ceja
    piel = j.superficie(todo)
    o.piedra(piel, False)
    verde = piel & (j.ZC > f - 5)
    e.pinta(verde, ("mossy_stone_bricks", 4), ("mossy_cobblestone", 3), ("green_terracotta", 4), ("moss_block", 2))
    e.pinta(verde & (o.n2 > 0.63), ("lime_terracotta", 2), ("green_terracotta", 3), ("moss_block", 1))
    e.pinta(verde & (o.n1 > 0.74), ("stone_bricks", 2), ("cracked_stone_bricks", 2), ("mossy_stone_bricks", 2))
    e.pinta(todo & ~piel, "air")
    # Los sillares de las esquinas.
    esquina = piel & (np.abs(x) > 11) & (np.floor(j.Y / 2) % 2 == 0)
    e.pinta(esquina, ("polished_deepslate", 2), ("deepslate_bricks", 2))
    e.pinta((np.abs(x) < 14) & (j.ZC <= f + 1) & (j.ZC > f - 20) & (j.Y >= S - 1) & (j.Y < S + 1) & (np.abs(x) > 3.6) & chaflan, ("deepslate_bricks", 3), ("cobbled_deepslate", 1))
    # Los ojos: hondos, con lumbre verde al fondo y la pupila rasgada.
    for m in (-1, 1):
        cuenca = (np.abs(x - m * 6.5) < 3.1) & (j.Y >= S + 14) & (j.Y < S + 20)
        e.pinta(cuenca & (j.ZC > f - 4) & (j.ZC <= f + 2), "air")
        e.pinta(cuenca & (j.ZC == f - 4), "black_concrete")
        lumbre = cuenca & (np.abs(x - m * 6) < 2.1) & (j.Y >= S + 15) & (j.Y < S + 19)
        e.pinta(lumbre & (j.ZC == f - 4), ("verdant_froglight[axis=y]", 3), ("sea_lantern", 1))
        e.pinta(lumbre & (j.ZC == f - 3), "lime_stained_glass")
        e.pinta(lumbre & (np.abs(x - m * 5.5) < 0.6) & (j.ZC == f - 3), "black_concrete")
        marco = (np.abs(x - m * 6.5) < 4.1) & (j.Y >= S + 13) & (j.Y < S + 21) & ~cuenca & (j.ZC == f)
        e.pinta(marco, ("deepslate_tiles", 3), ("polished_deepslate", 2))
        # La ceja, inclinada hacia dentro: está de mala leche.
        for k in range(9):
            for h in range(2):
                for q in range(3):
                    e.pon(m * (2.5 + k) - 0.5, S + 19.4 + k * 0.42 + h, f + q, ("polished_deepslate", "deepslate_tiles")[(k + h) % 2])
    # La boca, con su forma: el hueco del medio es el portón y los lados bajan más.
    ancho = np.where(j.Y < S + 7, 4, np.where(j.Y < S + 10, 3, 0))
    tunel = (np.abs(x) < 3.1) & (j.Y > S) & (j.Y < S + 10) & (j.ZC > f - 17) & (j.ZC <= f + 1)
    boca = ((np.abs(x) < 3.1) & (j.Y > S) & (j.Y < S + 12) | (np.abs(x) < 6.1) & (np.abs(x) > 2) & (j.Y > S) & (j.Y < S + 8)) & (j.ZC > f - 3) & (j.ZC <= f + 1)
    rodea = ((np.abs(x) < 4.1) & (j.Y > S) & (j.Y < S + 13) | (np.abs(x) < 7.1) & (j.Y > S) & (j.Y < S + 9)) & (j.ZC == f) & ~boca
    e.pinta((np.abs(x) < 4.2) & (j.Y >= S) & (j.Y < S + 11) & (j.ZC > f - 18) & (j.ZC <= f - 2), "deepslate_bricks")
    o.oscura(rodea)
    e.pinta(boca, "air")
    e.pinta(((np.abs(x) < 6.1) & (j.Y > S) & (j.Y < S + 12)) & (j.ZC == f - 3) & bloque, "black_concrete")
    e.pinta(tunel, "air")
    e.pinta((np.abs(x) < 3.1) & (j.Y == S) & (j.ZC > f - 18) & (j.ZC <= f + 1), ("polished_deepslate", 3), ("deepslate_tiles", 2))
    e.pinta((np.abs(x) < 3.1) & (j.Y > S) & (j.Y < S + 10) & (j.ZC == f - 17), "black_concrete")
    for z in range(f - 14, f - 2, 4):  # faroles verdes por dentro
        for m in (-1, 1):
            e.pon(m * 3.5 - 0.5, S + 5, z, "verdant_froglight[axis=y]")
    for m in (-1, 1):  # colmillos, en los lados de la boca
        for k, (px, largo) in enumerate(((5.5, 3), (4.5, 2))):
            for h in range(largo):
                e.pon(m * px - 0.5, S + 7 - h, f - 1, "bone_block[axis=y]" if h < largo - 1 else "pointed_dripstone[vertical_direction=down,thickness=tip]")
    # La corona de piedra: almenas altas en punta, con oro.
    cinta = (np.abs(x) < 14) & (j.ZC <= f + 1) & (j.ZC > f - 20) & (j.Y >= S + 26) & (j.Y < S + 29) & (np.abs(x) + np.maximum(0, j.ZC - f + 4) < 15) & ((np.abs(x) > 12) | (j.ZC > f - 1) | (j.ZC < f - 17))
    e.pinta(cinta, ("polished_blackstone_bricks", 3), ("deepslate_tiles", 2))
    e.pinta(cinta & (j.Y == S + 27), ("gold_block", 3), ("raw_gold_block", 1))
    e.pinta((np.abs(x) < 13) & (j.ZC <= f) & (j.ZC > f - 19) & (j.Y == S + 26) & ~cinta, ("stone_bricks", 2), ("cobblestone", 1))
    for px, pz, h in [(q, f + 0.5, 9 if q == 0 else 6) for q in (-9, 0, 9)] + [(m * 13, f - q, 6) for m in (-1, 1) for q in (6, 15)]:
        d = np.maximum(np.abs(x - px), np.abs(j.ZC - pz))
        punta = (j.Y >= S + 29) & (d < 2.6 * (1 - (j.Y - S - 29) / h) + 0.3) & (j.Y < S + 29 + h)
        e.pinta(punta, ("gold_block", 2), ("raw_gold_block", 1), ("polished_blackstone_bricks", 3))
        for k in range(2):
            e.pon(px - 0.5, S + 29 + h + k, pz, "gold_block")
        e.pon(px - 0.5, S + 30, pz + 2 if pz > f - 2 else pz, "emerald_block")
    # Braseros a los lados de la frente y cadenas con faroles que cuelgan de la corona.
    for m in (-1, 1):
        for h in range(1, 7 if m > 0 else 5):
            e.pon(m * 10.5 - 0.5, S + 26 - h, f + 3, "iron_chain[axis=y]")
        for q in range(3):
            e.pon(m * 10.5 - 0.5, S + 26, f + 1 + q, "dark_oak_planks")
        e.pon(m * 10.5 - 0.5, S + (19 if m > 0 else 21), f + 3, "copper_lantern[hanging=true]")


def guardian(o, m):
    """Uno de los dos colosos de piedra que flanquean el portón, apoyado en su espada."""
    e, j = o.e, o.j
    cx, cz = m * 17.5, -19.5
    y = S + 3
    peana = (np.abs(j.XC - cx) < 4.2) & (np.abs(j.ZC - cz) < 3.8) & (j.Y > S) & (j.Y <= S + 3)
    o.piedra(peana)
    e.pinta((np.abs(j.XC - cx) < 4.8) & (np.abs(j.ZC - cz) < 4.4) & (j.Y == S + 1), ("polished_andesite", 2), ("stone_bricks", 1))
    b = j.bola
    faldon = (np.abs(j.XC - cx) < 3.3 - (j.Y - y) * 0.09) & (np.abs(j.ZC - cz) < 2.6 - (j.Y - y) * 0.07) & (j.Y > y) & (j.Y <= y + 8)
    torso = b((cx, y + 11.4, cz), (3.8, 4.4, 2.9), 2.6) < 1
    hombros = (b((cx - 4, y + 13.6, cz), (2.3, 2, 2.3)) < 1) | (b((cx + 4, y + 13.6, cz), (2.3, 2, 2.3)) < 1)
    brazos = j.tubo([(cx - 4.6, y + 13, cz + 0.4), (cx - 4.2, y + 10, cz + 2.4), (cx - 0.7, y + 9.2, cz + 4)], [1.4, 1.35, 1.2]) | j.tubo([(cx + 4.6, y + 13, cz + 0.4), (cx + 4.2, y + 10, cz + 2.4), (cx + 0.7, y + 9.2, cz + 4)], [1.4, 1.35, 1.2])
    yelmo = b((cx, y + 18, cz + 0.2), (2.5, 3, 2.7), 2.6) < 1
    capa = (np.abs(j.XC - cx) < 4.2) & (np.abs(j.ZC - cz + 2.8 + np.sin(j.XC * 1.3) * 0.5) < 0.9) & (j.Y > y) & (j.Y < y + 14)
    cuerpo = j.superficie(faldon | torso | hombros | brazos | yelmo | capa)
    e.pinta(cuerpo, ("stone", 4), ("andesite", 4), ("polished_andesite", 2), ("cobblestone", 1))
    e.pinta(cuerpo & (hombros | yelmo), ("polished_tuff", 3), ("tuff_bricks", 2), ("tuff", 1))
    e.pinta(cuerpo & (o.n2 < 0.3), ("mossy_cobblestone", 2), ("moss_block", 1), ("andesite", 1))
    e.pinta(cuerpo & faldon & (np.floor(j.XC - cx) % 2 == 0) & (j.Y < y + 7), ("tuff", 2), ("stone", 1))
    e.pinta(cuerpo & (j.Y == y + 8), "polished_deepslate")
    # La ranura del yelmo, encendida, y la cresta.
    for k in range(-1, 2):
        e.pon(cx + k, y + 18, cz + 3, "black_concrete" if k == 0 else "verdant_froglight[axis=y]")
    e.pon(cx, y + 17, cz + 3, "black_concrete")
    e.pon(cx, y + 16, cz + 3, "black_concrete")
    for k in range(-2, 4):
        e.pon(cx, y + 21 + (k < 2), cz - k, "green_terracotta")
    # La espada, clavada en la peana.
    for h in range(-1, 9):
        for k in ((0,) if h < 0 else (-1, 0)):
            e.pon(cx + k + 0.5, y + h, cz + 5, "polished_andesite" if k else "iron_block")
    for k in range(-3, 4):
        e.pon(cx + k, y + 9, cz + 5, "gold_block" if abs(k) == 3 else "polished_blackstone")
    for h in (10, 11):
        e.pon(cx, y + h, cz + 5, "stripped_dark_oak_wood")
    e.pon(cx, y + 12, cz + 5, "gold_block")


def trastos(o):
    """Lo que ha quedado de otras batallas. Da cobertura en el borde y deja libre el centro."""
    e, j = o.e, o.j
    # Columnas de lo que fue un claustro, unas en pie y otras no.
    for g, h in ((22, 9), (52, 4), (118, 7), (148, 3), (202, 6), (338, 8)):
        x, z = o.sitio(g, 20.5)
        d = np.maximum(np.abs(j.XC - x), np.abs(j.ZC - z))
        e.pinta((d < 1.9) & (j.Y == S + 1), ("polished_andesite", 2), ("stone_bricks", 1))
        c = (np.hypot(j.XC - x, j.ZC - z) < 1.45) & (j.Y > S + 1) & (j.Y < S + 1 + h + (o.n2 - 0.5) * 4)
        o.piedra(c)
        if h > 7:
            e.pinta((d < 1.9) & (j.Y >= S + 1 + h) & (j.Y < S + 3 + h), ("chiseled_stone_bricks", 1), ("polished_andesite", 2))
        else:  # el trozo que falta, tumbado al lado
            a = math.radians(g + 78)
            p = j.tubo([(x + 2.6 * math.cos(a), S + 2, z + 2.6 * math.sin(a)), (x + 6 * math.cos(a), S + 2, z + 6 * math.sin(a))], [1.35, 1.35])
            o.piedra(p & (j.Y > S))
    # Empalizadas de estacas.
    for g, n in ((38, 5), (165, 5), (75, 4), (248 - 53, 4)):
        for k in range(n):
            x, z = o.sitio(g, 16.5, (k - n / 2) * 1.5)
            a = math.radians(g + 180)
            for h in range(3):
                e.pon(x + h * 0.7 * math.cos(a), S + 1 + h, z + h * 0.7 * math.sin(a), "stripped_spruce_wood" if h < 2 else "spruce_fence")
        for k in range(int(n * 1.5)):
            x, z = o.sitio(g, 17.2, k - n * 0.75)
            e.pon(x, S + 1, z, "spruce_log[axis=x]" if 45 < g % 180 < 135 else "spruce_log[axis=z]")
    # Una catapulta a medio desmontar, al suroeste.
    cx, cz = o.sitio(128, 21)
    for m in (-2, 2):
        for k in range(-4, 5):
            e.pon(cx + k, S + 2, cz + m, "stripped_oak_wood")
        for h in range(3, 8):
            e.pon(cx + 0.5 + (h - 7) * 0.5, S + h, cz + m, "stripped_dark_oak_wood")
            e.pon(cx + 0.5 - (h - 7) * 0.5, S + h, cz + m, "stripped_dark_oak_wood")
        for r in (-3, 3):
            for q in range(12):
                b = q * math.pi / 6
                e.pon(cx + r + 1.5 * math.cos(b), S + 2.4 + 1.5 * math.sin(b), cz + m * 1.5, "dark_oak_planks")
            e.pon(cx + r, S + 2, cz + m * 1.5, "iron_block")
    for k in range(-2, 3):
        e.pon(cx + 0.5, S + 7, cz + k, "iron_block" if abs(k) == 2 else "dark_oak_planks")
    for k in range(12):
        e.pon(cx - 3 + k * 0.72, S + 3 + k * 0.68, cz, "stripped_oak_wood")
    e.pinta(j.bola((cx + 6.6, S + 11.4, cz), (1.7, 1.3, 1.7)) < 1, "dark_oak_planks")
    e.pinta(j.bola((cx + 6.6, S + 12.4, cz), (1.2, 1.2, 1.2)) < 1, ("cobblestone", 1), ("magma_block", 1))
    # Provisiones, armas y lumbre.
    for g, r, cosas in (
        (12, 23, ((0, 1, 0, "barrel[facing=up]"), (1, 1, 0, "barrel[facing=up]"), (0, 2, 0, "barrel[facing=up]"), (0, 1, 1, "hay_block[axis=y]"), (1, 1, 1, "spruce_slab[type=bottom]"))),
        (105, 23.5, ((0, 1, 0, "hay_block[axis=x]"), (1, 1, 0, "hay_block[axis=x]"), (0, 2, 0, "hay_block[axis=z]"), (-1, 1, 0, "barrel[facing=up]"))),
        (168, 23, ((0, 1, 0, "smithing_table"), (0, 1, 1, "anvil[facing=east]"), (0, 1, -1, "grindstone[face=floor,facing=east]"), (-1, 1, 1, "barrel[facing=up]"))),
        (345, 23.5, ((0, 1, 0, "target"), (0, 2, 0, "target"), (0, 1, 1, "spruce_fence"), (0, 1, -1, "spruce_fence"))),
        (195, 23.5, ((0, 1, 0, "bone_block[axis=x]"), (0, 1, 1, "skeleton_skull[rotation=6]"), (1, 1, 0, "bone_block[axis=z]"), (1, 2, 0, "skeleton_skull[rotation=11]"))),
    ):
        x, z = o.sitio(g, r)
        for a, b, c, que in cosas:
            e.pon(math.floor(x) + a, S + b, math.floor(z) + c, que)
    for g in (30, 60, 120, 150, 210, 330):
        x, z = o.sitio(g, 24.2)
        for h, que in ((1, "polished_blackstone"), (2, "polished_blackstone_wall"), (3, "polished_blackstone"), (4, "campfire[lit=true]")):
            e.pon(x, S + h, z, que)
    # Antorchas verdes por la vía del rey.
    for z in (-11, -15, -19):
        for m in (-1, 1):
            for h, que in ((1, "polished_deepslate"), (2, "polished_deepslate_wall"), (3, "polished_deepslate_wall"), (4, "copper_torch")):
                e.pon(m * 5 - 0.5, S + h, z, que)


def verdor(o):
    """Hiedra que baja por los muros, zarzas y árboles secos fuera."""
    e, j = o.e, o.j
    rng = np.random.default_rng(9)
    for _ in range(46):
        g, y = rng.uniform(0, 360), ADARVE - rng.integers(0, 3)
        if min(abs((g - q + 180) % 360 - 180) for q in (*PUERTAS, 270)) < 17 or 50 < g < 74:
            continue
        for h in range(int(rng.integers(3, 9))):
            x, z = o.sitio(g + rng.uniform(-1.5, 1.5) + h * 0.2, MURO - 0.6)
            if e.ver(math.floor(x), y - h, math.floor(z)) == "air":
                e.pon(math.floor(x), y - h, math.floor(z), "oak_leaves[persistent=true]" if rng.random() < 0.6 else "azalea_leaves[persistent=true]")
    for g, r, alto in ((70, 39, 13), (100, 41, 10), (165, 40, 12), (200, 39.5, 9), (350, 40, 12), (20, 40.5, 10)):
        x, z = o.sitio(g, r)
        a = rng.uniform(0, 7)
        cima = (x + 2 * math.cos(a), S + alto, z + 2 * math.sin(a))
        tronco = j.tubo([(x, S - 2, z), (x + 0.6, S + alto * 0.5, z - 0.5), cima], [1.5, 1, 0.6])
        for k in range(5):
            b = a + k * 1.3
            y = S + alto * (0.5 + 0.1 * k)
            tronco |= j.tubo([(x + 0.8 * math.cos(a), y, z + 0.8 * math.sin(a)), (x + 3 * math.cos(b), y + 2, z + 3 * math.sin(b)), (x + 4.6 * math.cos(b + 0.4), y + 4.4, z + 4.6 * math.sin(b + 0.4))], [0.7, 0.6, 0.55])
        e.pinta(tronco & (e.W == 0), ("stripped_dark_oak_wood", 2), ("dark_oak_wood", 3))


def unir(e, j):
    """Las rejas, las vallas y los muretes, enganchados a lo que tienen al lado: la estructura se coloca tal cual, sin que el juego los retoque."""
    def clase(b):
        return "reja" if b.startswith("iron_bars") else "valla" if "_fence" in b else "murete" if b.split("[")[0].endswith("_wall") else None

    def macizo(b):
        n = b.split("[")[0]
        return not any(q in n for q in ("air", "barrier", "slab", "torch", "lantern", "chain", "skull", "campfire", "leaves", "dripstone", "lava", "anvil", "grindstone", "_wall", "fence", "bars")) or n == "barrier"

    clases = {i: clase(b) for i, b in enumerate(e.paleta) if clase(b)}
    for x, y, z in np.argwhere(np.isin(e.W, list(clases))):
        x, y, z = int(x) - j.M, int(y), int(z) - j.M
        b = e.ver(x, y, z).split("[")[0]
        une = {}
        for cara, dx, dz in (("north", 0, -1), ("east", 1, 0), ("south", 0, 1), ("west", -1, 0)):
            v = e.ver(x + dx, y, z + dz) if abs(x + dx) < j.M and abs(z + dz) < j.M else "air"
            une[cara] = clase(v) == clase(b) or clase(b) != "valla" and {clase(v), clase(b)} == {"reja", "murete"} or macizo(v)
        if clase(b) == "murete":
            recto = une["north"] == une["south"] and une["east"] == une["west"] and une["north"] != une["east"]
            e.pon(x, y, z, b + "[" + ",".join(f"{c}={'low' if v else 'none'}" for c, v in une.items()) + f",up={'false' if recto else 'true'}]")
        else:
            e.pon(x, y, z, b + "[" + ",".join(f"{c}={'true' if v else 'false'}" for c, v in une.items()) + "]")


def fortaleza(j):
    o = Obra(j)
    e, S1 = o.e, S
    isla(o)
    suelo(o)
    muralla(o)
    for t in TORRES:
        torre(o, *t)
    for g in (18, 34, 78, 104, 122, 158, 196, 210, 342):
        estandarte(o, g, MURO - 1.5, ADARVE - 2)
    rejas = [None] + [puerta(o, g) for g in PUERTAS]
    torreon(o)
    for m in (-1, 1):
        guardian(o, m)
    trastos(o)
    verdor(o)
    rejas[0] = [[x, y, -24] for x in range(-3, 3) for y in range(S + 1, S + 10)]
    for q in rejas:
        for x, y, z in q:
            e.pon(x, y, z, "iron_bars")
    unir(e, j)
    e.rejas = rejas
    return e, S1, 13
