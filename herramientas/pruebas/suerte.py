#!/usr/bin/env python3
"""Lo que devuelven la rueda y las tragaperras, contando todas las combinaciones con las cifras de Suerte.java.

  python3 suerte.py
"""
import re
from itertools import product

from tiradas import BOTE, BOTES, CALVOMATICA, CARRETES, CUANTOS, DOS, EN_TIRADAS, ENTERO, JUEGO, LINEAS, MONEDAS, PAGAN, PARTE, SORPRESA, TRAGAPERRAS, TRES, lista, numero, paga
from tiradas import SUERTE as J

GAJOS, PRECIO = lista("GAJOS"), numero("PRECIO_RUEDA")
total = len(LINEAS)
botes = round(BOTES * total)
gana = sum(paga(*l) > 0 or l == (0, 0, 0) for l in LINEAS)
print(f"Tragaperras: {total} combinaciones; con premio, {gana / total:.1%}; el bote, 1 de cada {total // botes}")
print(f"  devuelven {PAGAN:.1%} sin el bote, {MONEDAS:.1%} con él y {MONEDAS + EN_TIRADAS:.1%} con las tiradas de la Calvomática (una cada {SORPRESA:.0f} monedas apostadas), como poco")
otra = sum(g == -2 for g in GAJOS)
FICHAS = int(re.search(r"TIRADAS_FICHA = (\d+);", J)[1])
rueda = lambda vale: sum(FICHAS * vale if g == -1 else max(0, g) for g in GAJOS) / (len(GAJOS) - otra)
print(f"Tiradas gratis: la clásica de la Calvomática vale {CALVOMATICA:.1f} monedas de media, y la de las tragaperras, {TRAGAPERRAS:.1f}; premios por nivel, {CUANTOS}")
print(f"Rueda: {rueda(CALVOMATICA):.1f} monedas de cada {PRECIO:.0f}, el {rueda(CALVOMATICA) / PRECIO:.1%}; tiradas de la Calvomática, {GAJOS.count(-1)} de {len(GAJOS)} casillas; sin premio, {GAJOS.count(0)}")
assert BOTE / ENTERO > max(TRES), "tres coronas deben ser el premio mayor"
# Ni comprando las tiradas a su precio, 100, se recupera lo apostado en las tragaperras.
assert 0.85 < MONEDAS + EN_TIRADAS < 0.90 and MONEDAS + 100 / SORPRESA < 0.98
assert 0.80 < rueda(CALVOMATICA) / PRECIO < 0.90

# Las que dan objetos: lo que valdrían si se pudieran vender enteros a Candela y, donde hay, lo que cuestan en las tiendas.
M, A = ((JUEGO / f"{n}.java").read_text() for n in ("Mercado", "Armeria"))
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
