#!/usr/bin/env python3
"""Decide qué dice cada cartel de la ciudad y dónde se pone, y lo guarda en senales.json (ver Senales.java y generar_senales.py).

  python3 senalizar.py

Las flechas no se escriben a mano: se mide a pie, por las calles de la ciudad ya dibujada, cuánto se tarda desde cada cruce hasta cada parcela
y cada lugar, y la flecha apunta hacia donde se llega antes. Por eso dibuja la ciudad dos veces: sin carteles, para medirla, y ya con ellos.
Después hay que ejecutar generar_senales.py, que hace los modelos.
"""
import json
import math
import subprocess
import sys
from pathlib import Path

import numpy as np
from scipy.sparse import csr_matrix
from scipy.sparse.csgraph import dijkstra

import comprobar as C

sys.path.append(str(C.AQUI.parent))
from plano_ciudad import NOMBRES, barrio  # noqa: E402

SALIDA = C.RECURSOS / "senales.json"
CESPED = ("grass_block", "moss_block", "dirt", "podzol", "sand", "coarse_dirt", "rooted_dirt", "farmland")
RUMBO = {"N": (0, -1), "E": (1, 0), "S": (0, 1), "O": (-1, 0)}
LEJOS, LEJOS_LUGAR, LEJOS_TIENDAS, CERCA_LUGAR = 112, 115, 80, 75  # hasta cuántos pasos se anuncian una parcela, un lugar y las tiendas, y hasta cuántos un lugar es de los de al lado

# Cruces con indicador, en la mitad este; en la oeste se repiten. Después se añaden todos los demás que no tengan uno a menos de treinta pasos,
# para que ningún cruce deje sin decir dónde se está ni se salte los números de al lado.
LINEAS_X, LINEAS_Z, SEPARADOS = range(-180, 181, 40), range(-300, 461, 40), 30
CRUCES = [(0, -300), (100, -300), (60, -260), (140, -260), (0, -220), (100, -220), (60, -180), (140, -180), (0, -140), (100, -140), (140, -100), (100, -60), (180, -60), (140, -20),
          (100, 20), (180, 20), (140, 60), (100, 100), (0, 140), (100, 140), (60, 180), (140, 180),
          (100, 220), (60, 260), (140, 260), (100, 300), (180, 340), (100, 380), (100, 420), (60, 460), (140, 460), (0, 496)]
# Donde los paseos del río cruzan las dos calles del centro no hay césped: van en la fila de los árboles, apartados del puente para que se vean los dos.
PASEOS = [((66 if a > 0 else -67, 10 if b > 0 else -11), [((x if a > 0 else -x - 1), (z if b > 0 else -z - 1)) for z in (7, 6) for x in (72, 71, 59, 60, 74, 75, 58)]) for b in (1, -1) for a in (1, -1)]
# Alrededor de la plaza las calles no van en cuadrícula: centro del cruce y hacia dónde sale cada una.
PLAZA = [((0, -41), [(0, -54), (14, -40), (0, -33), (-15, -40)]), ((0, 41), [(0, 54), (14, 40), (0, 33), (-15, 40)])] + [
    ((40 * a, 8 * b), [(54 * a, 10 * b), (41 * a, -4 * b), (37 * a, 20 * b), (30 * a, 12 * b)]) for b in (1, -1) for a in (1, -1)]
# Dentro de la plaza, uno al acabar cada puente, sobre las losas. Aquí la flecha apunta derecha a cada puesto.
ENTRADAS_PLAZA = [(5, 27), (-6, -28), (23, 15), (-24, 15), (23, -16), (-24, -16)]
PUESTOS = [("inmobiliaria", "Inmobiliaria", "casa"), ("mercado", "Mercado", "bolsa"), ("paqueteria", "Paquetería", "caja")]
PORTALES = (0.5, -20.5)
# A la plaza se llega por el puente más cercano, y con ella, a las tiendas.
BOCAS = [(0, 27), (0, -27), (26, 11), (26, -12), (-27, 11), (-27, -12)]
# Las puertas de la muralla, por el barrio del que se sale. En cada indicador se anuncia solo la más cercana.
SALIDAS = {"norte": [(x, -334) for x in (0, -140, 140)] + [(a, z) for a in (-214, 214) for z in (-260, -140)], "este": [(214, 0), (214, 140)], "oeste": [(-214, 0), (-214, 140)],
           "artes": [(x, 494) for x in (0, -140, 140)] + [(a, z) for a in (-214, 214) for z in (220, 320, 420)]}
CERCA_SALIDA = 60  # a menos pasos de una puerta, su flecha va siempre
# Lo que sirve para orientarse: dónde se llega, qué se lee en la flecha, qué icono lleva y de qué color es.
LUGARES = {
    "plaza": (BOCAS, "Plaza", "corona", "centro"), "tiendas": (BOCAS, "Tiendas", "bolsa", "centro"), "sastreria": ((-43, 33), "Sastrería", "bolsa", "centro"), "bazar": ((43, 48), "Bazar", "bolsa", "centro"), "armeria": ((43, -33), "Armería", "espada", "centro"), "taller": ((71, -41), "Taller", "yunque", "centro"), "comida": ((43, 18), "Comida", "bolsa", "centro"), "noria": ((-84, 58), "Noria", "noria", "oeste"), "cerezo": ((0, -262), "Gran Cerezo", "flor", "norte"),
    "japones": ((-120, -262), "Jardín japonés", "torii", "norte"), "ajedrez": ((120, -262), "Ajedrez", "ajedrez", "norte"), "auditorio": ((-160, -222), "Auditorio", "musica", "norte"),
    "invernadero": ((200, -222), "Invernadero", "hoja", "norte"), "futbol": ((-80, -182), "Fútbol", "balon", "norte"), "laberinto": ((200, -22), "Laberinto", None, "este"), "huerto": ((-200, 58), "Huerto", None, "oeste"),
    "lago_o": ((-178, 14), "Lago", "ola", "oeste"), "lago_e": ((178, 14), "Lago", "ola", "este"),
    **{f"salida_{b}": (puertas, "Salida", "salida", b) for b, puertas in SALIDAS.items()},
    "artes": ((0, 331), "Lago", "ola", "artes"), "palacio": ((0, 384), "Palacio", "palacio", "artes"), "naranjos": ((200, 338), "Naranjos", "arbol", "artes"), "lavanda": ((-200, 338), "Lavanda", "flor", "artes"),
    "juegos": ((120, 462), "Parque infantil", "columpio", "artes"), "cancha": ((-120, 462), "Baloncesto", "canasta", "artes"),
}
ENTRADA_BARRIO = {"norte": [(0, -142)], "sur": [(0, 140)], "artes": [(0, 222)], "este": [(100, -20), (100, 20)], "oeste": [(-100, -20), (-100, 20)]}
# Planos: centro de la base, hacia dónde miran (0 al sur, 90 al oeste, 180 al norte, 270 al este) y qué bloques ocupan de lado a lado.
PLANOS = [((8.5, 23), 90), ((-7.5, -145.5), 0), ((7.5, -257.5), 180), ((-15.5, 142.5), 180), ((97.5, 22.5), 270), ((-95.5, 20), 90), ((-12.5, 235), 270), ((12.5, 476), 90)]
# Placas de las esculturas: centro de la base, hacia dónde miran, título y datos.
PLACAS = [((0, 336.5), 180, "Diseño descartado de la Calvomática", [("ESTILO", "Arte pop"), ("MATERIALES", "Mármol, oro y cristal"), ("FECHA", "Diciembre de 2026")])]


class Calles:
    """La ciudad vista por quien va andando, sin saltar y sin pisar parcelas ni edificios. El césped cuenta más, para que se vaya por las calles."""

    def __init__(self, archivo):
        self.c = c = C.Ciudad(archivo)
        _, ny, nz = c.W.shape
        fuera = np.zeros((c.W.shape[0], nz), bool)
        for p in c.meta["parcelas"]:
            fuera[p["x"] + c.R:p["x"] + p["l"] + c.R, p["z"] + c.RZ:p["z"] + p["l"] + c.RZ] = True
        for e in c.meta["edificios"]:
            fuera[e["x0"] + c.R:e["x1"] + c.R + 1, e["z0"] + c.RZ:e["z1"] + c.RZ + 1] = True
        v = c.tipo == 0
        de, a = c.de[v], c.a[v]
        v = ~fuera[de // (ny * nz), de % nz] & ~fuera[a // (ny * nz), a % nz]
        de, a = de[v], a[v]
        self.celdas = np.flatnonzero(C._lejania(*C._csr(de, a, c.W.size), np.array([c.spawn])) >= 0)
        num = np.full(c.W.size, -1, np.int32)
        num[self.celdas] = np.arange(len(self.celdas))
        v = (num[de] >= 0) & (num[a] >= 0)
        de, a = num[de[v]], num[a[v]]
        x, y, z = np.unravel_index(self.celdas, c.W.shape)
        self.x, self.y, self.z = x - c.R, y + c.Y0, z - c.RZ
        cesped = np.array([b.split("[")[0] in CESPED for b in c.paleta])[c.W.ravel()[self.celdas - nz]]
        self.red = csr_matrix((np.where(cesped[a], 2.2, 1.0), (a, de)), (len(x), len(x)))  # del revés: cuánto falta para llegar
        self.camino = {}
        for i in np.flatnonzero(~cesped):
            self.camino.setdefault((int(self.x[i]), int(self.z[i])), []).append(int(i))

    def cerca(self, x, z, tope, y=None):
        d = (self.x - x) ** 2 + (self.z - z) ** 2 + (0 if y is None else 4 * (self.y - y) ** 2)
        i = int(d.argmin())
        if d[i] > tope * tope:
            raise SystemExit(f"no hay por dónde llegar a {(x, z)}")
        return i

    def en(self, x, z):
        """Las celdas de camino de alrededor de un punto, las más bajas de cada columna."""
        return [self.camino[x + i, z + j][0] for i in (-1, 0) for j in (-1, 0) if (x + i, z + j) in self.camino]

    def nombre(self, x, y, z):
        return self.c.bloque(x, y, z).split("[")[0]


# --- Dónde cabe cada cartel -------------------------------------------------------------------------------------------------

BLANDO = ("air", "cave_air", "light", "short_grass", "tall_grass", "fern", "bush", "large_fern", "leaf_litter", "pink_petals", "wildflowers", "firefly_bush")


class Sitio:
    def __init__(self, calles, ocupados):
        self.k, self.ocupados = calles, ocupados
        c = calles.c
        self.dentro = {(x, z) for p in c.meta["parcelas"] for x in range(p["x"], p["x"] + p["l"]) for z in (*range(p["z"], p["z"] + 3), *range(p["z"] + p["l"] - 3, p["z"] + p["l"]))}
        self.paseo = {(math.floor(q[0] + i), math.floor(q[-1] + j)) for r in c.meta["paseos"] for q in (r["puntos"] if isinstance(r, dict) else r) if isinstance(q, list) for i in (-0.6, 0, 0.6) for j in (-0.6, 0, 0.6)}

    def suelo(self, x, z, y):
        """A qué altura queda el pie sobre el césped o el jardín de esa columna, cerca de y, o None si ahí hay camino, agua o un mueble."""
        k = self.k
        if (x, z) in self.dentro or (x, z) in self.ocupados or (x, z) in k.camino or (x, z) in self.paseo:
            return None
        for h in (y, y + 1, y - 1):
            seto = "leaves" in k.nombre(x, h, z) and k.nombre(x, h - 1, z) not in BLANDO
            if (k.nombre(x, h - 1, z) in CESPED or seto) and self.quitable(k.nombre(x, h, z)):
                return h
        return None

    @staticmethod
    def quitable(b):
        """Flores, hierba y setos: lo que se puede cambiar por un cartel."""
        return b in BLANDO or b in C.SIN_CHOQUE or "leaves" in b or b in ("azalea", "flowering_azalea")

    def libre(self, x, z, y0, y1):
        return all(self.k.nombre(x, y, z) in BLANDO or self.k.nombre(x, y, z) in C.SIN_CHOQUE for y in range(y0, y1))


# --- Qué dice cada uno --------------------------------------------------------------------------------------------------------


def grupo(p, parcelas):
    """Las pequeñas van de cuatro en cuatro y se anuncian juntas."""
    if p["l"] != 14:
        return (p["id"],)
    # Las de cada ampliación van seguidas, detrás de las que ya había.
    primera = p["id"]
    while primera - 1 in parcelas and parcelas[primera - 1]["l"] == 14:
        primera -= 1
    i = primera + (p["id"] - primera) // 4 * 4
    return tuple(range(i, i + 4))


def tramos(numeros):
    return f"{numeros[0]}-{numeros[-1]}" if len(numeros) > 1 else str(numeros[0])


def dibujar(carteles):
    SALIDA.write_text(json.dumps({"senales": carteles}, ensure_ascii=False, separators=(",", ":")).replace('{"n"', '\n{"n"') + "\n")
    subprocess.run([sys.executable, C.AQUI / "ciudad.py"], check=True)


def main():
    dibujar([])
    k = Calles(C.RECURSOS / "ciudad.bin")
    parcelas = {p["id"]: p for p in k.c.meta["parcelas"]}
    grupos = sorted({grupo(p, parcelas) for p in parcelas.values()})
    destinos = [("p", g, [k.cerca(parcelas[i]["x"] + parcelas[i]["l"] // 2 - 1, parcelas[i]["z"] + parcelas[i]["l"] + 1, 4, parcelas[i]["y"] + 1) for i in g]) for g in grupos]
    destinos += [("l", n, [k.cerca(*s, 14) for s in (sitio if isinstance(sitio, list) else [sitio])]) for n, (sitio, *_) in LUGARES.items()]
    destinos += [("b", b, [k.cerca(*s, 6) for s in sitios]) for b, sitios in ENTRADA_BARRIO.items()]
    # A un grupo de cuatro se va contando las cuatro; a un barrio, por su entrada más cercana.
    todos = [i for _, _, l in destinos for i in l]
    uno = dijkstra(k.red, indices=todos)
    faltan, i = [], 0
    for t, _, l in destinos:
        m = uno[i:i + len(l)]
        faltan.append(m.mean(0) if t == "p" else m.min(0))
        i += len(l)
    faltan = np.stack(faltan)

    ocupados, carteles, avisos, hechos = set(), [], [], []
    sitio = Sitio(k, ocupados)

    def hojas(centro, brazos, plaza):
        """Las flechas de un cruce, de arriba abajo: (rumbo, barrio, partes)."""
        aqui = faltan[:, k.en(*centro)].min(1)
        lejos = np.stack([faltan[:, k.en(*b)].min(1) + math.dist(b, centro) for b in brazos])
        mejor = lejos.argmin(0)
        giro = [round(math.degrees(math.atan2(b[0] - centro[0], b[1] - centro[1]))) % 360 for b in brazos]
        giro = [round(g / 90) * 90 % 360 if min(g % 90, 90 - g % 90) < 12 else g for g in giro]
        salen, lugares, junto = {}, [], set() if plaza else set(al_lado(centro))
        salida = min((aqui[n], q) for n, (t, q, _) in enumerate(destinos) if t == "l" and q.startswith("salida"))
        for n in np.argsort(aqui):
            tipo, que, _ = destinos[n]
            toca = tipo == "p" and que in junto
            if lejos[mejor[n], n] > aqui[n] + 9 and not toca:
                continue  # Ya se está ahí.
            g = giro[mejor[n]]
            if tipo == "p" and not plaza and (toca or aqui[n] < LEJOS):
                salen.setdefault(g, []).append((tramos(que), barrio(parcelas[que[0]]), toca))
            elif tipo == "b" and (plaza or que == "artes" and 130 < centro[1] < 219 and abs(centro[0]) < 30):
                lugares.append((aqui[n], (g, que, [("Barrio " + NOMBRES[que], None)])))
            elif tipo == "l" and que.startswith("salida") and que != salida[1]:
                continue
            elif tipo == "l" and (que == "plaza" or aqui[n] < (LEJOS_TIENDAS if que == "tiendas" else LEJOS_LUGAR)):
                _, texto, icono, b = LUGARES[que]
                lugares.append((-1 if que == "plaza" else -2 if que == "tiendas" else aqui[n] + (200 if plaza else 0), (g, b, ([("@" + icono, b)] if icono else []) + [(texto, None)])))
        numeros = []
        for g, l in salen.items():
            l.sort(key=lambda p: not p[2])  # Antes que ninguna, las que tocan el cruce.
            numeros.append((g, l[0][1], [[t, b] for t, b, _ in sorted(l[:3], key=lambda p: int(p[0].split("-")[0]))]))
        lugares.sort(key=lambda q: q[0])
        if not plaza and salida[0] < CERCA_SALIDA:  # En el lado de la muralla, la puerta va antes que lo que quede más lejos.
            lugares.sort(key=lambda q: (q[0] >= 0 and q[1][2][-1][0] != "Salida", q[0]))
        abajo = [q for d, q in lugares if d < 0]
        cerca = [d for d, _ in lugares if d >= 0][:1]
        if centro[1] > 219 and cerca and cerca[0] < CERCA_LUGAR and len(abajo) + len(numeros) > 4:
            # En el barrio nuevo, junto a un parque o al lago siempre se anuncia: se quita la dirección con las parcelas más lejanas de las que no tocan el cruce.
            sobra = next((g for g in reversed(salen) if not salen[g][0][2]), None)
            numeros = [q for q in numeros if q[0] != sobra]
        arriba = [q for d, q in lugares if d >= 0][:max(5 - len(abajo) - len(numeros), not plaza and salida[0] < CERCA_SALIDA)]
        # Se reparten para que dos seguidas no apunten al mismo lado.
        orden, quedan = [], arriba + numeros
        while quedan:
            q = next((q for q in quedan if not orden or q[0] != orden[-1][0]), quedan[0])
            quedan.remove(q)
            orden.append(q)
        return orden + abajo

    def al_lado(centro):
        """Los grupos de parcelas que tocan ese cruce: siempre salen en sus flechas, por lejos que quede la entrada."""
        cx, cz = centro
        for g in grupos:
            ps = [parcelas[i] for i in g]
            dx = max(min(p["x"] for p in ps) - cx, cx - max(p["x"] + p["l"] for p in ps))
            dz = max(min(p["z"] for p in ps) - cz, cz - max(p["z"] + p["l"] for p in ps))
            if max(dx, dz) <= 6:
                yield g

    def poste(centro, brazos, plaza=False, fijo=None):
        cx, cz = centro
        y = int(k.y[k.en(cx, cz)[0]])
        h = hojas(centro, brazos, plaza)
        alto = 3 + math.ceil(len(h) / 2)
        mejor = None
        anillo = [(i, j) for i in range(-9, 9) for j in range(-9, 9)]
        for x, z in fijo or [(cx + i, cz + j) for i, j in anillo]:
            i, j = x - cx, z - cz
            pie = y if fijo else sitio.suelo(x, z, y)
            if pie is None or not sitio.libre(x, z, pie + 1, pie + alto + 1):
                continue
            if any(abs(x + 0.5 - q["x"] - q["l"] / 2) < 4.5 and 0 <= z - q["z"] - q["l"] < 4 for q in parcelas.values()):
                continue  # Taparía el pórtico de esa parcela.
            # Que se vea desde la calle y que ninguna flecha se meta en un árbol, en un seto alto o en una farola.
            pega = 0
            for g, *_ in h:
                ux, uz = math.sin(math.radians(g)), math.cos(math.radians(g))
                pega += sum(not sitio.libre(math.floor(x + 0.5 + ux * t), math.floor(z + 0.5 + uz * t), pie + 2, pie + alto) for t in (0.9, 1.6))
            calle = min(math.dist((x, z), q) for q in ((x + a, z + b) for a in range(-4, 5) for b in range(-4, 5)) if q in k.camino) if any((x + a, z + b) in k.camino for a in range(-4, 5) for b in range(-4, 5)) else 9
            nota = pega * 6 + (fijo.index((x, z)) if fijo else max(0, calle - 1) * 3 + math.dist((i + 0.5, j + 0.5), (0, 0)) + (i < 0) * 0.1 + abs(pie - y) * 3)
            if mejor is None or nota < mejor[0]:
                mejor = (nota, x, pie, z, pega)
        if not mejor:
            avisos.append(f"sin sitio para el indicador de {centro}")
            return
        _, x, pie, z, pega = mejor
        if pega:
            avisos.append(f"el indicador de {centro}, en {(x, pie, z)}, tiene {pega} choques")
        ocupados.add((x, z))
        carteles.append({"n": f"flechas_{len([q for q in carteles if q['n'].startswith('flechas')]) + 1}", "x": x, "y": pie, "z": z, "hojas": h})
        hechos.append(centro)

    def entrada(x, z):
        """El indicador que se encuentra al entrar en la plaza: los tres puestos y, si quedan lejos, los portales."""
        y = k.c.meta["spawn"]["y"]
        rumbo = lambda a, b: round(math.degrees(math.atan2(a - x - 0.5, b - z - 0.5))) % 360
        h = [(rumbo(k.c.meta[q]["x"], k.c.meta[q]["z"]), "centro", [["@" + icono, "centro"], [texto, None]]) for q, texto, icono in PUESTOS]
        h += [(rumbo(*PORTALES), "centro", [["@tunel", "centro"], ["Portales", None]])] if z > 0 else []
        for i in (-1, 0, 1):
            for j in (-1, 0, 1):
                if not sitio.libre(x + i, z + j, y + 1, y + 5) or (x, z) in sitio.paseo:
                    avisos.append(f"el indicador de la entrada {(x, z)} choca en {(x + i, z + j)}")
        ocupados.add((x, z))
        carteles.append({"n": f"flechas_{len([q for q in carteles if q['n'].startswith('flechas')]) + 1}", "x": x, "y": y, "z": z, "hojas": h})

    def pilar(p):
        ux, uy, uz = p["x"] + p["l"] // 2, p["y"] + 1, p["z"] + p["l"]
        for dx, dz in ((-5, 1), (-4, 1), (4, 1), (5, 1), (-5, 0), (-4, 0), (-6, 1), (5, 0), (6, 1), (-6, 0), (6, 0)):
            x, z = ux + dx, uz + dz
            pie = sitio.suelo(x, z, uy)
            if pie is not None and sitio.libre(x, z, pie + 1, pie + 3):
                ocupados.add((x, z))
                carteles.append({"n": f"hito_{p['id']}", "x": x, "y": pie, "z": z, "numero": str(p["id"]), "barrio": barrio(p)})
                return
        avisos.append(f"sin sitio para el número de la parcela {p['id']}")

    for (cx, cz), giro in PLANOS:
        # El panel mide tres bloques y medio: de lado a lado ocupa cuatro, o tres en diagonal.
        a = math.radians(giro)
        lx, lz = math.cos(a), math.sin(a)
        celdas = sorted({(math.floor(cx + lx * t), math.floor(cz + lz * t)) for t in ((-1.41, 0, 1.41) if giro % 90 else (-1.5, -0.5, 0.5, 1.5))}) if giro % 90 else sorted({(math.floor(cx + lx * t), math.floor(cz + lz * t)) for t in (-2, -1, 0, 1)})
        ys = [k.y[i] for i in np.flatnonzero((abs(k.x - cx) < 4) & (abs(k.z - cz) < 4))]
        y = int(np.median(ys))
        for x, z in celdas:
            debajo = k.nombre(x, y - 1, z)
            if (x, z) in sitio.paseo or not sitio.quitable(k.nombre(x, y, z)) or debajo in BLANDO:
                avisos.append(f"el plano de {(cx, cz)} choca en {(x, y, z)}: {k.nombre(x, y, z)} sobre {debajo}")
            for d in (1, 2, 3):
                delante = math.floor(x + 0.5 - math.sin(a) * d), math.floor(z + 0.5 + math.cos(a) * d)
                if delante not in celdas and not sitio.libre(*delante, y + 1, y + 3):
                    avisos.append(f"delante del plano de {(cx, cz)} hay algo que lo tapa, en {delante}")
        ocupados.update(celdas)
        carteles.append({"n": f"plano_{len(carteles) + 1}", "x": celdas[1][0], "y": y, "z": celdas[1][1], "celdas": celdas, "cx": cx if giro % 90 else sum(c[0] for c in celdas) / len(celdas) + 0.5, "cz": cz if giro % 90 else sum(c[1] for c in celdas) / len(celdas) + 0.5, "giro": giro})
    for i, ((cx, cz), giro, titulo, datos) in enumerate(PLACAS):
        # Ocupa cuatro bloques de lado a lado.
        z, x = math.floor(cz), math.floor(cx)
        celdas = [(x + t, z) for t in (-2, -1, 0, 1)]
        ocupados.update(celdas)
        carteles.append({"n": f"placa_{i + 1}", "x": celdas[1][0], "y": k.c.meta["spawn"]["y"], "z": z, "celdas": celdas, "cx": cx, "cz": cz, "giro": giro, "titulo": titulo, "datos": datos})
    for p in parcelas.values():
        pilar(p)
    salidas = lambda x, z: [(x + ux * 11, z + uz * 11) for ux, uz in RUMBO.values() if all(k.en(x + ux * t, z + uz * t) for t in (4, 7, 11))]
    for x, z in CRUCES:
        for s in (1, -1) if x else (1,):
            poste((s * x, z), salidas(s * x, z))
    for z in LINEAS_Z:
        for x in LINEAS_X:
            if k.en(x, z) and len(salidas(x, z)) > 2 and all(math.dist((x, z), q) >= SEPARADOS for q in hechos):
                poste((x, z), salidas(x, z))
    for (cx, cz), sitio_fijo in PASEOS:
        poste((cx, cz), [(cx + ux * 11, cz + uz * 11) for ux, uz in RUMBO.values() if all(k.en(cx + ux * t, cz + uz * t) for t in (4, 7, 11))], fijo=sitio_fijo)
    for centro, brazos in PLAZA:
        poste(centro, [b for b in brazos if k.en(*b)], True)
    for x, z in ENTRADAS_PLAZA:
        entrada(x, z)
    dibujar(carteles)
    for a in avisos:
        print("AVISO:", a)
    return carteles


if __name__ == "__main__":
    for q in main():
        if "hojas" in q:
            print(q["n"], (q["x"], q["y"], q["z"]))
            for g, b, partes in q["hojas"]:
                print("   ", {0: "S", 90: "E", 180: "N", 270: "O"}.get(g, g), b, " ".join(t for t, _ in partes))
        elif "giro" in q:
            print(q)
