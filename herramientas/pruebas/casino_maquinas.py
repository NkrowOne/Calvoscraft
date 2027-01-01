#!/usr/bin/env python3
"""Lo que devuelven la Megaloot, La Veta, La Caída, El Cohete, La Torre y La Garra, con las cifras de sus clases. Solo la Megaloot da objetos y aporta al bote.

  python3 casino_maquinas.py [tiradas de La Veta, en miles]

Todas menos La Veta se cuentan enteras. En La Veta un bloque roto trae otros al azar, así que se juega muchas veces: con 800, unos 40 segundos y un error de un punto.
"""
import math
import random
import re
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from tiradas import EN_TIRADAS

JUEGO = Path(__file__).resolve().parents[2] / "mod/src/main/java/gg/calvos/craft/juego"
LEE = {n: (JUEGO / f"{n}.java").read_text() for n in ("Megaloot", "Veta", "Caida", "Cohete", "Torre", "Garra", "Mercado", "Caja", "../ciudad/MaquinaCohete", "../ciudad/MaquinaTorre")}
lista = lambda j, n: [float(v) for v in re.search(r"\b" + n + r" = \{([-\d., ]+)\}", LEE[j])[1].split(",")]
numero = lambda j, n: float(re.search(r"\b" + n + r" = ([\d.]+)", LEE[j])[1])
#: Lo que va al bote de cada tirada de la Megaloot.
PARTE = numero("Caja", "AL_BOTE")


def megaloot():
    precio, seguro, todas = numero("Megaloot", "PRECIO"), int(numero("Megaloot", "SEGURO")), numero("Megaloot", "TODAS")
    venta = {i: int(p) / int(n) for i, n, p in re.findall(r"new Pedido\(Items\.(\w+), (\d+), (\d+)\)", LEE["Mercado"])}
    niveles = []
    for nombre, veces, monedas, objetos in re.findall(r'new Nivel\("([^"]+)", "&\w", 0x\w+, (\d+), (\d+), List\.of\((.+?)\)\)[,\n]', LEE["Megaloot"]):
        cosas = [(i, int(n), int(v)) for i, n, v in re.findall(r'new Premio\(Items\.(\w+), (\d+), "[^"]+", (\d+)\)', objetos)]
        niveles.append((nombre, int(veces) / todas, int(monedas), sum(v for _, _, v in cosas) / len(cosas), sum(n * venta.get(i, 0) for i, n, _ in cosas) / len(cosas)))
    assert len(niveles) == 5 and abs(sum(p for _, p, *_ in niveles) - 1) < 1e-9
    # Con el premio asegurado: de media, un épico o mejor cada tantas tiradas. Las que lo aseguran quitan sitio a los tres primeros y se lo dan al épico.
    raro = sum(p for _, p, *_ in niveles[3:])
    cada = (1 - (1 - raro) ** seguro) / raro
    salen = [p * (1 - 1 / cada) / (1 - raro) for _, p, *_ in niveles[:3]] + [1 / cada - niveles[4][1], niveles[4][1]]
    media = lambda f: sum(p * f(m, v, c) for p, (_, _, m, v, c) in zip(salen, niveles))
    valen, solo, candela = media(lambda m, v, c: (m + v) / 2), media(lambda m, v, c: m / 2), media(lambda m, v, c: (m + c) / 2)
    print(f"Megaloot: {(valen / precio + PARTE):.1%} con lo que valen los objetos; en monedas, {(solo / precio + PARTE):.1%}, y vendiendo a Candela lo que compra, {(candela / precio + PARTE):.1%}. Épico o legendario, uno cada {cada:.0f} tiradas")
    assert 0.85 < valen / precio + PARTE < 0.92 and solo / precio + PARTE < 0.6 and candela / precio + PARTE < 0.75


def caida():
    paga = lista("Caida", "PAGA")
    filas = len(paga) - 1
    vuelve = sum(math.comb(filas, i) * v for i, v in enumerate(paga)) / 2 ** filas
    print(f"La Caída: {vuelve:.1%} en monedas y {vuelve + EN_TIRADAS:.1%} con las tiradas de la Calvomática; recupera la apuesta o más, {sum(math.comb(filas, i) for i, v in enumerate(paga) if v >= 1) / 2 ** filas:.1%}")
    assert paga == paga[::-1] and 0.84 < vuelve and vuelve + EN_TIRADAS < 0.90


def cohete():
    """Cobrar en cualquier momento devuelve lo mismo: nadie gana más por saber cuándo."""
    precio, devuelve, desde, luna, sube = (*(numero("Cohete", n) for n in ("PRECIO", "DEVUELVE", "DESDE")), *(numero("../ciudad/MaquinaCohete", n) for n in ("LUNA", "SUBE")))
    veces = [luna ** (t / sube) for t in range(int(sube) + 1)]
    vuelve = [devuelve / v * math.floor(precio * v + 0.5) / precio for v in veces if v >= desde]
    print(f"El Cohete: de {min(vuelve):.1%} a {max(vuelve):.1%}, según dónde se cobre; llega a la Luna uno de cada {luna / devuelve:.0f}")
    assert 0.85 < min(vuelve) and max(vuelve) < 0.90


def torre():
    """Lo que vuelve a quien cobra siempre en la misma planta; quien cambia de idea queda entre la que menos y la que más."""
    precio, paga, cofres = numero("Torre", "PRECIO"), lista("Torre", "PAGA"), numero("../ciudad/MaquinaTorre", "COFRES")
    vuelve = [v * ((cofres - 1) / cofres) ** (f + 1) / precio for f, v in enumerate(paga)]
    print(f"La Torre: de {min(vuelve):.1%} a {max(vuelve):.1%}, según la planta; llega a la última uno de cada {(cofres / (cofres - 1)) ** len(paga):.0f}")
    assert 0.85 < min(vuelve) and max(vuelve) < 0.90


def garra():
    precio, paga, agarra = numero("Garra", "PRECIO"), lista("Garra", "PAGA"), lista("Garra", "AGARRA")
    vuelve = [v * p / precio for v, p in zip(paga, agarra, strict=True)]
    print(f"La Garra: de {min(vuelve):.1%} a {max(vuelve):.1%}, según el peluche; el mejor, uno de cada {1 / agarra[-1]:.0f}")
    assert 0.85 < min(vuelve) and max(vuelve) < 0.90


LADO = 5
AL_LADO = [[v for v, si in ((q - 1, q % LADO > 0), (q + 1, q % LADO < LADO - 1), (q - LADO, q >= LADO), (q + LADO, q < LADO * (LADO - 1))) if si] for q in range(LADO * LADO)]


def veta(semilla, veces):
    """Las mismas cuentas que Veta.sortear. Devuelve lo que suman los premios, sus cuadrados y cuántas tiradas dan algo."""
    azar = random.Random(semilla)
    salen, pagan, desde, tamano, caidas = (lista("Veta", n) for n in ("SALEN", "PAGAN", "DESDE", "TAMANO", "CAIDAS"))
    assert sum(salen) == 100
    minerales = [i for i, n in enumerate(salen) for _ in range(int(n))]
    total = cuadrados = dan = 0
    for _ in range(veces):
        hay, caida, gana = azar.choices(minerales, k=LADO * LADO), 0, 0
        while True:
            visto, rotos = set(), set()
            for i in range(LADO * LADO):
                if i not in visto:
                    visto.add(i)
                    suyas = [i]
                    for q in suyas:
                        for v in AL_LADO[q]:
                            if v not in visto and hay[v] == hay[i]:
                                visto.add(v)
                                suyas.append(v)
                    if len(suyas) >= desde[0]:
                        rotos.update(suyas)
                        gana += pagan[hay[i]] * tamano[sum(len(suyas) >= d for d in desde) - 1] * caidas[min(caida, len(caidas) - 1)]
            if not rotos:
                break
            for c in range(LADO):
                quedan = [hay[q] for q in range(c, LADO * LADO, LADO) if q not in rotos]
                hay[c::LADO] = quedan + azar.choices(minerales, k=LADO - len(quedan))
            caida += 1
        total += gana
        cuadrados += gana * gana
        dan += gana > 0
    return total, cuadrados, dan


if __name__ == "__main__":
    megaloot()
    caida()
    cohete()
    torre()
    garra()
    miles = int(sys.argv[1]) if len(sys.argv) > 1 else 800
    with ProcessPoolExecutor() as turno:
        q = list(turno.map(veta, range(16), [miles * 1000 // 16] * 16))
    n, precio = miles * 1000 // 16 * 16, numero("Veta", "PRECIO")
    total, cuadrados, dan = (sum(v) for v in zip(*q))
    media, error = total / n / precio, math.sqrt(cuadrados / n - (total / n) ** 2) / math.sqrt(n) / precio
    print(f"La Veta: {media:.1%} en monedas y {media + EN_TIRADAS:.1%} con las tiradas de la Calvomática, con un error de {2 * error:.1%} en {n} tiradas; dan algo, {dan / n:.1%}")
    assert 0.85 < media and media + EN_TIRADAS < 0.90
