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
rueda = sum(100 if g == -1 else max(0, g) for g in GAJOS) / (len(GAJOS) - otra)
print(f"Rueda: {rueda:.1f} monedas de cada {PRECIO:.0f}, el {rueda / PRECIO:.1%}, con la tirada de la Calvomática a 100")
assert 0.85 < float(base) + PARTE + BOTE * botes / total / ENTERO < 0.97 and 0.85 < rueda / PRECIO < 0.97
