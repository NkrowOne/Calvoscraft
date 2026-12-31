#!/usr/bin/env python3
"""Lo que devuelven la rueda y las tragaperras, contando todas las combinaciones con las cifras de Suerte.java.

  python3 suerte.py
"""
import re
from fractions import Fraction
from itertools import product
from pathlib import Path

J = (Path(__file__).resolve().parents[2] / "mod/src/main/java/gg/calvos/craft/juego/Suerte.java").read_text()
lista = lambda n: [int(v) for v in re.search(n + r" = \{([-\d, ]+)\}", J)[1].split(",")]
numero = lambda n: float(re.search(r"\b" + n + r" = ([\d.]+)", J)[1])
CARRETES = [[int(v) for v in f.split(",")] for f in re.findall(r"\{([\d, ]+)\}", re.search(r"CARRETES = \{(.+?)\};", J, re.S)[1])]
TRES, DOS, GAJOS = lista("TRES"), lista("DOS"), lista("GAJOS")
PRECIO, BOTE, PARTE, ENTERO = numero("PRECIO_RUEDA"), numero("BOTE"), numero("AL_BOTE"), numero("ENTERO")

total, premios, botes, gana = 0, 0, 0, 0
for a, b, c in product(*CARRETES):
    total += 1
    if a == b == c:
        v = TRES[a]
        botes += a == 0
    else:
        v = DOS[a] if a in (b, c) else DOS[b] if b == c else 0
    premios += v
    gana += v > 0 or a == b == c == 0
base = Fraction(premios, total)
# De media, entre bote y bote entra una parte de cada apuesta: lo que se devuelve a la larga es esa parte y el fondo del principio.
apuesta = 25
print(f"Tragaperras: {total} combinaciones; con premio, {gana / total:.1%}; el bote, 1 de cada {total // botes}")
print(f"  devuelven {float(base):.1%} sin el bote y {float(base) + PARTE + BOTE * botes / total / ENTERO:.1%} con él, como poco")
otra = sum(g == -2 for g in GAJOS)
# Una tirada de la Calvomática vale las monedas que da de media, contando las de las tragaperras. Lo demás son adornos y materiales que Candela no compra.
P = (Path(__file__).resolve().parents[2] / "mod/src/main/java/gg/calvos/craft/juego/Premios.java").read_text()
PESO = {r: int(q) for r, q in re.findall(r'(\w+)\("[^"]+", "[^"]+", "&\w", 0x\w+, (\d+), \d+\)', P)}
CLASICA = P[P.index("List<Premio> lista()"):P.index("for (Aura a : AURAS)")]
cuantos = {r: len(re.findall(rf"(?:objeto|gorro|new Premio)\(Rareza\.{r},", CLASICA)) + len(re.findall(rf'new Aura\([^)]*Rareza\.{r},', P)) for r in PESO}
comun = PESO["PELUSILLA"] / 100 / cuantos["PELUSILLA"]
tirada = (sum(PESO[r] / 100 / cuantos[r] * int(v) for r, v in re.findall(r'new Premio\(Rareza\.(\w+), "[^"]*¤(\d+)"', CLASICA)) + comun * 2 * 25) / (1 - comun)
FICHAS = int(re.search(r"TIRADAS_FICHA = (\d+);", J)[1])
rueda = lambda vale: sum(FICHAS * vale if g == -1 else max(0, g) for g in GAJOS) / (len(GAJOS) - otra)
print(f"Calvomática: cada tirada clásica devuelve {tirada:.1f} monedas de media; premios por nivel, {cuantos}")
print(f"Rueda: {rueda(tirada):.1f} monedas de cada {PRECIO:.0f}, el {rueda(tirada) / PRECIO:.1%}; con las tiradas de la Calvomática a su precio, {rueda(100):.1f}; sin premio, {GAJOS.count(0)} de {len(GAJOS)} casillas")
assert BOTE / ENTERO > max(TRES), "tres coronas deben ser el premio mayor"
assert 0.80 < float(base) + PARTE + BOTE * botes / total / ENTERO < 0.97 and 0.80 < rueda(tirada) / PRECIO < 0.95

# Las que dan objetos: lo que valdrían si se pudieran vender enteros a Candela y, donde hay, lo que cuestan en las tiendas.
M, A = ((Path(__file__).resolve().parents[2] / f"mod/src/main/java/gg/calvos/craft/juego/{n}.java").read_text() for n in ("Mercado", "Armeria"))
VENTA = {i: int(p) / int(n) for i, n, p in re.findall(r"new Pedido\(Items\.(\w+), (\d+), (\d+)\)", M)}
COMPRA = {i: int(p) / int(n) for p, i, n in re.findall(r'uno\("\w+", (\d+), [^)]*?Items\.(\w+), (\d+)\)', A)} | {i: int(p) / int(n) for i, n, p in re.findall(r'objeto\(l, "\w+", Items\.(\w+), (\d+), (\d+)\)', M)}
APUESTAS = {t: int(a) for t, a in re.findall(r'new Tema\("(\w+)", (\d+)', J)}
sale = {(a, n): 0 for a in range(6) for n in (2, 3)}
for l in product(*CARRETES):
    for a in range(6):
        if l.count(a) > 1:
            sale[a, l.count(a)] += 1
for tema, tres, dos in re.findall(r'"(\w+)", new Premio\[\]\[\] \{\s*\{(.+?)\},\s*\{(.+?)\}', J):
    q = APUESTAS[tema]
    premios = {(i, n): p for n, f in ((3, tres), (2, dos)) for i, p in enumerate(re.findall(r"null|premio\(Items\.(\w+), (\d+)", f))}
    coronas = sale[0, 2] / total * DOS[0] * q + q * PARTE + BOTE * min(q, ENTERO) / ENTERO * botes / total
    vale = lambda tabla: sum(sale[k] / total * int(p[1]) * tabla.get(p[0], 0) for k, p in premios.items() if p[0])
    print(f"{tema.capitalize()}: de cada {q} monedas vuelven {coronas:.1f} en monedas; los objetos, vendidos a Candela, {vale(VENTA):.1f}; comprados en las tiendas, {vale(COMPRA):.1f}")
    mayor = max(int(p[1]) * VENTA.get(p[0], 0) for p in premios.values() if p[0])
    print(f"  tres coronas, {BOTE * min(q, ENTERO) / ENTERO:.0f} monedas o más; el mejor de los objetos, vendido a Candela, {mayor:.0f}")
    assert BOTE * min(q, ENTERO) / ENTERO > mayor
    assert coronas + vale(VENTA) < 0.6 * q and coronas + vale({**VENTA, **COMPRA}) < 0.95 * q
