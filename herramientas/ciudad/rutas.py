"""Rutas de los vecinos: las busca sobre la ciudad ya dibujada y comprueba que se puedan andar.

El juego mueve a los vecinos de punto en punto sin mirar qué hay delante (Vecinos.java), así que la ruta debe
ir entera por suelo firme, sin agua, sin atravesar nada y sin subir más de medio bloque de una vez.
"""
import heapq
import json
import math
from functools import lru_cache
from pathlib import Path

PASO = 0.5  # distancia entre dos puntos de la ruta; de ella depende lo rápido que andan
ESCALON = 0.6  # lo que se sube o se baja de una vez sin saltar
CUERPO, PIE = 0.3, 0.15  # medio ancho del cuerpo y de lo que apoya
ALTO = 2.0  # con el gorro puesto
BLANDO = ("air", "light", "structure_void", "leaf_litter", "pink_petals", "wildflowers", "short_grass", "moss_carpet")
AGUA = ("water", "bubble_column", "seagrass", "tall_seagrass", "kelp", "kelp_plant", "lily_pad")
NATURAL = ("grass_block", "moss_block", "dirt", "coarse_dirt", "rooted_dirt", "podzol", "sand", "mycelium", "clay", "mud")


def _anillo(radio, cada=10):
    return [(radio * math.cos(math.radians(g)), 75, radio * math.sin(math.radians(g))) for g in range(0, 360, cada)]


def _ovalo(k):
    return [(k * 7.5 * math.cos(math.radians(g)), 75, 7.7 + k * 5.2 * math.sin(math.radians(g))) for g in range(0, 360, 20)]


def _corro(cx, y, cz, radio, cada=15):
    return [(cx + radio * math.cos(math.radians(g)), y, cz + radio * math.sin(math.radians(g))) for g in range(0, 360, cada)]


# Por dónde pasea cada vecino, a grandes rasgos: `trazar` ajusta cada bucle al terreno. Están repartidos por toda la ciudad, cada uno en un sitio que le pega.
# vecinos.json los nombra por su número, así que los nuevos van al final. Hay misiones con tiempo: Anselmo no puede quedar lejos de Toño, ni Pura y Chema de la plaza.
GUIAS = [
    _anillo(42.6),  # 0, Paco: ronda de la plaza
    [(29.5, 75, 48.5), (35.5, 75, 48.5), (35.5, 75, 55.5), (29.5, 75, 55.5)],  # 1, Anselmo: delante de la obra del kraken, sin entrar en su sitio
    [(147, 75, 1.5), (162, 75, 1.5), (162, 75, 3.5), (147, 75, 3.5)],  # 2, Lucía: la orilla del lago del este
    _corro(-0.5, 75, -281, 13.5),  # 3, Remedios: alrededor del Gran Cerezo
    [(63, 75, -53), (63, 75, -12), (69, 75, -12), (69, 75, -53)],  # 4, Iker: la calle del gimnasio
    [(186, 75, -21.5), (212, 75, -21.5), (212, 75, -19.5), (186, 75, -19.5)],  # 5, Berto: a la entrada del laberinto
    [(-63, 75, -53), (-63, 75, -12), (-69, 75, -12), (-69, 75, -53)],  # 6: la calle de la peluquería
    [(-136, 75, 18.5), (-103, 75, 18.5), (-103, 75, 20.5), (-136, 75, 20.5)],  # 7, Pura: calle del Barrio Oeste
    [(46, 75, -9.5), (59, 75, -9.5), (59, 75, -11.5), (46, 75, -11.5)],  # 8, Toño: delante del Café Brillo
    [(-94.5, 75, 47.5), (-79.5, 75, 47.5), (-79.5, 75, 49.5), (-94.5, 75, 49.5)],  # 9, Nuria: al pie de la noria
    _ovalo(1),  # 10, Fermín: delante de la fuente
    [(-63, 75, -51), (-63, 75, -13), (-69, 75, -13), (-69, 75, -51)],  # 11, Maruja: la calle de la peluquería
    [(-20, 75, 140), (-20, 75, 178), (-4, 75, 178), (-4, 75, 140)],  # 12, Chema: entre las parcelas del Barrio Sur
    [(-167, 75, -243.5), (-155, 75, -243.5), (-157, 75, -240.5), (-165, 75, -240.5)],  # 13, Gus: delante del escenario del auditorio
]


# --- Los bloques --------------------------------------------------------------------------------------------
@lru_cache(None)
def cajas(estado):
    """(clase, cajas) de un bloque. Clases: libre, agua, suelo (se puede pisar) y estorbo."""
    from comprobar import AIRE, SOLIDO, forma

    n, _, p = estado.partition("[")
    p = dict(q.split("=") for q in p[:-1].split(",")) if p else {}
    if n in BLANDO or n.endswith("_pressure_plate"):
        return "libre", ()
    if n in AGUA:
        return "agua", ()
    entero = (0, 0, 0, 1, 1, 1)
    if n.endswith("_stairs"):
        return "suelo", _escalon(p.get("facing", "north"), p.get("half", "bottom"), p.get("shape", "straight"))
    c, a, b = forma(estado)
    if n.endswith("_slab") or n.endswith("_carpet") or n in ("dirt_path", "farmland"):
        return "suelo", ((0, a, 0, 1, b, 1),)
    if c != SOLIDO:
        return "estorbo", (entero,)  # flores, letreros, puertas…: no chocan, pero se vería al vecino atravesarlos
    if (a, b) != (0, 1) or ":" in n or n.endswith(("leaves", "_pane", "_bars", "chain", "_rod", "azalea", "cauldron", "_shelf")) or n in ("barrier", "magma_block", "cactus", "campfire"):
        return "estorbo", ((0, a, 0, 1, max(b, a + 0.1), 1),)
    return "suelo", (entero,)


def _escalon(mira, mitad, forma_):
    """La losa de una escalera más los cuartos altos que le tocan."""
    baja, sube = ((0, 0.5), (0.5, 1)) if mitad == "bottom" else ((0.5, 1), (0, 0.5))
    dentro = {"north": lambda x, z: z == 0, "south": lambda x, z: z == 1, "west": lambda x, z: x == 0, "east": lambda x, z: x == 1}
    izq = {"north": "west", "west": "south", "south": "east", "east": "north"}
    der = {v: k for k, v in izq.items()}
    lado = (izq if forma_.endswith("left") else der)[mira]
    sal = [(0, baja[0], 0, 1, baja[1], 1)]
    for x in (0, 1):
        for z in (0, 1):
            f, s = dentro[mira](x, z), dentro[lado](x, z)
            if f if forma_ == "straight" else f and s if forma_.startswith("outer") else f or s:
                sal.append((x / 2, sube[0], z / 2, x / 2 + 0.5, sube[1], z / 2 + 0.5))
    return tuple(sal)


class Andador:
    """Coloca a un vecino sobre un dibujo; `ver(x, y, z)` da el bloque de ese sitio."""

    def __init__(self, ver, holgura=0.0):
        self.cuerpo = CUERPO + holgura
        self.ver = lru_cache(None)(ver)
        self.columna = lru_cache(None)(self._columna)

    def _columna(self, x, z, base):
        """Lo que hay en una columna de cinco bloques, desde uno por debajo de `base`."""
        sal = []
        for y in range(base - 2, base + 4):
            clase, cs = cajas(self.ver(x, y, z))
            if clase == "agua":
                sal.append((clase, x, y, z, x + 1, y + 1, z + 1))
            for a in cs:
                sal.append((clase, x + a[0], y + a[1], z + a[2], x + a[3], y + a[4], z + a[5]))
        return sal

    def toca(self, x, z, y, medio):
        """Todo lo que coincide, visto desde arriba, con un cuadrado alrededor de (x, z)."""
        base, m = math.floor(y + 1e-6), medio - 1e-6
        for bx in range(math.floor(x - m), math.floor(x + m) + 1):
            for bz in range(math.floor(z - m), math.floor(z + m) + 1):
                for c in self.columna(bx, bz, base):
                    if c[1] < x + m and c[4] > x - m and c[3] < z + m and c[6] > z - m:
                        yield c

    def apoyo(self, x, z, y):
        """Altura del suelo al que se llega desde `y` sin saltar, o None."""
        mejor = None
        for c in self.toca(x, z, y, PIE):
            if c[0] == "suelo" and y - ESCALON <= c[5] <= y + ESCALON and (mejor is None or c[5] > mejor):
                mejor = c[5]
        return mejor

    def pega(self, x, z, y):
        """Qué le impide estar ahí con los pies a la altura `y`, o None."""
        for c in self.toca(x, z, y, self.cuerpo):
            if c[0] == "agua":
                if c[5] > y - 1.6:
                    return "agua"
            elif c[5] > y + 0.02 and c[2] < y + ALTO:
                escalon = c[0] == "suelo" and c[5] <= y + ESCALON
                if not escalon or c[1] < x + PIE and c[4] > x - PIE and c[3] < z + PIE and c[6] > z - PIE:
                    return "bloque"
        # Con el cuerpo entero sobre firme: nada de andar por el canto de un muelle.
        for i in (-self.cuerpo, self.cuerpo):
            for k in (-self.cuerpo, self.cuerpo):
                if not any(c[0] != "agua" and y - 1.05 <= c[5] <= y + ESCALON for c in self.toca(x + i, z + k, y, 1e-3)):
                    return "vacío"
        return None

    def tramo(self, a, b, y, fino=0.2):
        """Altura al terminar de andar de a hasta b en línea recta, o None si algo lo impide."""
        n = max(1, math.ceil(math.dist(a, b) / fino))
        for t in range(1, n + 1):
            x, z = a[0] + (b[0] - a[0]) * t / n, a[1] + (b[1] - a[1]) * t / n
            y = self.apoyo(x, z, y)
            if y is None or self.pega(x, z, y):
                return None
        return y

    def piso(self, x, z, y):
        return self.ver(math.floor(x), math.ceil(y - 1e-6) - 1, math.floor(z)).split("[")[0]


# --- Buscar el camino ---------------------------------------------------------------------------------------
def _al_segmento(p, a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    l = dx * dx + dz * dz
    t = 0 if l == 0 else min(1, max(0, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dz) / l))
    return math.dist(p, (a[0] + t * dx, a[1] + t * dz))


def _coste(an, x, z, y, usados, vetado):
    if vetado(x, z):
        return None
    c = 1.0
    n = an.piso(x, z, y)
    if n in NATURAL:
        c += 2.5
    cerca = 0
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        h = an.apoyo(x + dx, z + dz, y)
        if h is None or an.pega(x + dx, z + dz, h):
            cerca += 1
    c += 0.5 * cerca
    k = (math.floor(x), math.floor(z))
    if any((k[0] + i, k[1] + j) in usados for i in (-1, 0, 1) for j in (-1, 0, 1)):
        c += 4
    return c


def _busca(an, a, b, ya, usados, vetado, guia):
    """El camino más cómodo entre dos casillas (A*). Devuelve [(x, z, y)…]."""
    memo = {}

    def coste(x, z, y):
        k = (x, z, y)
        if k not in memo:
            memo[k] = _coste(an, x, z, y, usados, vetado)
        return memo[k]

    ini = (a[0], a[1], ya)
    cola, g, de = [(0, ini)], {ini: 0}, {}
    while cola:
        _, p = heapq.heappop(cola)
        if (p[0], p[1]) == b:
            sal = [p]
            while p in de:
                p = de[p]
                sal.append(p)
            return sal[::-1]
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            x, z = p[0] + dx, p[1] + dz
            lejos = _al_segmento((x, z), *guia)
            if lejos > 40:
                continue
            y = an.tramo((p[0], p[1]), (x, z), p[2])
            if y is None:
                continue
            c = coste(x, z, y)
            if c is None:
                continue
            q, l = (x, z, y), math.hypot(dx, dz)
            n = g[p] + l * (c + 0.25 * min(lejos, 8)) + abs(y - p[2])
            if n < g.get(q, 1e18):
                g[q], de[q] = n, p
                heapq.heappush(cola, (n + math.dist((x, z), b), q))
    return None


def _casilla(an, x, y, z, vetado):
    """La casilla transitable más cercana a un punto de la guía."""
    cx, cz = math.floor(x) + 0.5, math.floor(z) + 0.5
    sitios = sorted((math.hypot(i, k) + abs(j), i, j, k) for i in range(-4, 5) for k in range(-4, 5) for j in (0, 1, -1, 2, -2, 3, -3))
    for _, i, j, k in sitios:
        a = (cx + i, cz + k)
        h = an.apoyo(*a, y + j)
        if h is not None and not vetado(*a) and not an.pega(*a, h):
            return a, h
    raise ValueError(f"no hay suelo firme cerca de {(x, y, z)}")


def trazar(ver, guia, vetado=lambda x, z: False):
    """Un paseo cerrado que sigue los puntos (x, y, z) de la guía y rodea lo que estorbe, con un punto cada medio bloque."""
    an = Andador(ver, 0.07)
    hitos = []
    for p in guia:
        c, h = _casilla(an, *p, vetado)
        propio = not vetado(p[0], p[2]) and an.tramo(c, (p[0], p[2]), h, 0.06)
        hitos.append((c, h, (p[0], p[2]), propio) if propio else (c, h, c, h))
    camino, usados = [], set()
    for (a, ya, pa, ha), (b, _, pb, hb) in zip(hitos, hitos[1:] + hitos[:1]):
        if an.tramo(pa, pb, ha, 0.06) == hb:
            n = max(1, round(math.dist(pa, pb)))
            t, y = [], ha
            for k in range(n):
                q = (pa[0] + (pb[0] - pa[0]) * k / n, pa[1] + (pb[1] - pa[1]) * k / n)
                y = an.tramo(t[-1][:2], q, y, 0.06) if t else y
                t.append((*q, y))
        else:
            t = _busca(an, a, b, ya, usados, vetado, (a, b))
            if t is None:
                raise ValueError(f"no se puede ir andando de {a} a {b}")
            t = [(*pa, ha)] * (pa != a) + t[:len(t) - (pb == b)]
        camino += t
        usados |= {(math.floor(p[0]), math.floor(p[1])) for p in t[3:-3]}
    # Quita las idas y vueltas sobre el mismo punto.
    k = 0
    while k < len(camino) and len(camino) > 8:
        if camino[k - 1][:2] == camino[(k + 1) % len(camino)][:2]:
            for j in sorted({k, (k + 1) % len(camino)}, reverse=True):
                camino.pop(j)
            k = max(0, k - 2)
        else:
            k += 1
    return _alturas(an, _suavizar(an, camino))


def _suavizar(an, camino):
    """Redondea las esquinas siempre que el vecino siga cabiendo."""
    pts = []
    for a, b in zip(camino, camino[1:] + camino[:1]):
        pts += [[a[0], a[1], a[2]], [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, a[2]]]
    n = len(pts)
    for i in range(1, n, 2):
        pts[i][2] = an.apoyo(pts[i][0], pts[i][1], pts[i][2])
    for _ in range(10):
        for i in range(n):
            a, p, b = pts[i - 1], pts[i], pts[(i + 1) % n]
            q = ((a[0] + 2 * p[0] + b[0]) / 4, (a[1] + 2 * p[1] + b[1]) / 4)
            y = an.tramo(a[:2], q, a[2], 0.06)
            if y is not None and an.tramo(q, b[:2], y, 0.06) == b[2]:
                pts[i] = [*q, y]
    return pts


def _alturas(an, pts):
    """Reparte los puntos cada medio bloque, a la altura del suelo más alto que se pisa hasta medio camino del siguiente."""
    n = len(pts)
    largo = [0.0]
    for a, b in zip(pts, pts[1:] + pts[:1]):
        largo.append(largo[-1] + math.dist(a[:2], b[:2]))
    fino = 10
    m = math.ceil(largo[-1] / PASO)
    xz, j = [], 0
    for i in range(m * fino):
        d = largo[-1] * i / (m * fino)
        while largo[j + 1] < d:
            j += 1
        a, b, f = pts[j], pts[(j + 1) % n], (d - largo[j]) / max(1e-9, largo[j + 1] - largo[j])
        xz.append((a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f))
    puntos = [(round(x, 2), round(z, 2)) for x, z in xz[::fino]]
    y, ys = pts[0][2], []
    for vuelta in range(2):
        ys = []
        for i in range(m):
            a, b = puntos[i], puntos[(i + 1) % m]
            for t in range(fino):
                f = t / fino
                h = an.apoyo(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, y)
                y = y if h is None else h
                ys.append(y)
    mitad = fino // 2
    return [[x, max(ys[(i * fino + t) % len(ys)] for t in range(-mitad, mitad + 1)), z] for i, (x, z) in enumerate(puntos)]


# --- Comprobar -----------------------------------------------------------------------------------------------
def revisar(ver, paseos, parcelas=()):
    """Anda cada paseo igual que el juego y devuelve los fallos: [(ruta, qué, dónde)…]."""
    an, mal = Andador(ver), []
    for r, ruta in enumerate(paseos):
        vistos = set()

        def anotar(que, p):
            if que not in vistos:
                vistos.add(que)
                mal.append((r, que, tuple(round(v, 1) for v in p)))

        if len(ruta) < 20:
            anotar("es demasiado corta", (0, 0, 0))
            continue
        for a, b in zip(ruta, ruta[1:] + ruta[:1]):
            if abs(a[1] - b[1]) > ESCALON:
                anotar("sube o baja de golpe", a)
            if math.dist((a[0], a[2]), (b[0], b[2])) > PASO * 1.4:
                anotar("da un salto", a)
            for t in range(10):
                f = t / 10
                # Las mismas cuentas que Vecinos.colocar().
                x, y, z = a[0] + (b[0] - a[0]) * f, a[1] if f < 0.5 else b[1], a[2] + (b[2] - a[2]) * f
                que = an.pega(x, z, y)
                if que:
                    anotar({"agua": "va por el agua", "bloque": "atraviesa un bloque", "vacío": "va por el aire"}[que], (x, y, z))
                h = an.apoyo(x, z, y)
                if h is None or h < y - 0.55:
                    anotar("no pisa el suelo", (x, y, z))
                if any(p["x"] - 0.5 < x < p["x"] + p["l"] + 0.5 and p["z"] - 0.5 < z < p["z"] + p["l"] + 0.5 for p in parcelas):
                    anotar("entra en una parcela", (x, y, z))
    return mal


def quien_va(recursos):
    """Nombre de quienes andan por cada ruta, según vecinos.json."""
    sal = {}
    for v in json.loads((Path(recursos) / "vecinos.json").read_text())["vecinos"]:
        sal.setdefault(v["ruta"], []).append(v["nombre"])
    return sal
