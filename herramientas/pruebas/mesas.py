#!/usr/bin/env python3
"""Lo que devuelven la Veintiuna, la ruleta y la carrera de cerdos del Casino, con las cifras y las reglas de sus clases. Ninguna forma de jugar puede devolver más del 98 %: si pasa, termina con error.

  python3 mesas.py
"""
import re
import sys
from functools import lru_cache
from pathlib import Path

JUEGO = Path(__file__).resolve().parents[2] / "mod/src/main/java/gg/calvos/craft/juego"
lee = lambda c: (JUEGO / f"{c}.java").read_text()
numero = lambda t, n: int(re.search(rf"\b{n} = (\d+)", t)[1])
lista = lambda t, n: [int(v) for v in re.search(rf"\b{n} = (?:\{{|List\.of\(|Set\.of\()([\d, ]+)", t)[1].split(",")]
TOPE_DE_LA_CASA = 0.98
salen = []


def dice(que, devuelve, mas=""):
    salen.append(devuelve)
    print(f"  {que}: devuelve {devuelve:.2%}{mas}")


# --- La ruleta --------------------------------------------------------------------------------------------------------------------

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import tapete

R = lee("Tapete")
orden, reparte = lista(R, "ORDEN"), numero(R, "REPARTE")
casilla, tirada = numero(R, "POR_CASILLA"), numero(R, "POR_TIRADA")
cubren = [set(n) for n, *_ in tapete.casillas()]
assert sorted(orden) == list(range(37)) and len(tapete.ROJOS) == 18, "la ruleta no tiene los números que toca"
assert len(cubren) == numero(R, "CASILLAS") == len({frozenset(c) for c in cubren}), "el tapete no tiene las casillas que toca"
print("Ruleta")
for cuantos in sorted({len(c) for c in cubren}):
    dice(f"{cuantos} números" if cuantos > 1 else "un número", cuantos * (reparte // cuantos) / 37, f"; {reparte // cuantos} veces lo puesto")
# Las fichas más caras, en las casillas que más pagan de las que incluyen el mismo número.
mas = max(sum(sorted((casilla * (reparte // len(c)) for c in cubren if n in c), reverse=True)[:tirada // casilla]) for n in range(37))
print(f"  como mucho, ¤{casilla} en una casilla y ¤{tirada} en una tirada: lo más que se puede ganar de una vez son ¤{mas - tirada}")

# --- La carrera -------------------------------------------------------------------------------------------------------------------

C = lee("CarreraCerdos")
print("Carrera de cerdos")
pagan, ganan = lista(C, "PAGAN"), [int(v) for v in re.search(r"GANAN = \{([\d, ]+)", C)[1].split(",")]
assert sum(ganan) == 1000, "las probabilidades de los cerdos no suman uno"
for p, g in zip(pagan, ganan):
    dice(f"el que paga {p}", p * g / 1000, f"; gana {g / 10:g} de cada 100")

# --- La Veintiuna -----------------------------------------------------------------------------------------------------------------

V = lee("Veintiuna")
BARAJAS, PLANTA, SEIS, CINCO = (numero(V, n) for n in ("BARAJAS", "SE_PLANTA", "SEIS", "CINCO"))
MAZO = [4 * BARAJAS] * 9 + [16 * BARAJAS]  # del as al nueve, y los dieces


def suma(n, as_):
    return n + 10 if as_ and n <= 11 else n


def mejor(yo, tu, ve):
    """Lo que se recibe por moneda con esas dos cartas y esa a la vista, jugando lo mejor posible, si el crupier no tiene veintiuna de salida. Las cartas que ya están en la mesa no vuelven a salir."""
    quedan = list(MAZO)
    for c in (yo, tu, ve):
        quedan[c - 1] -= 1
    todas = sum(quedan)
    p = [q / todas for q in quedan]
    otra = {1: 10, 10: 1}.get(ve)
    # La tapada ya se sabe que no le da veintiuna.
    tapada = [0 if k + 1 == otra else q for k, q in enumerate(p)]
    tapada = [q / sum(tapada) for q in tapada]

    @lru_cache(None)
    def crupier(n, as_):
        s = suma(n, as_)
        if s >= PLANTA:
            return {min(s, 22): 1.0}
        d = {}
        for k in range(10):
            for f, q in crupier(n + k + 1, as_ or k == 0).items():
                d[f] = d.get(f, 0) + p[k] * q
        return d

    final = {}
    for k in range(10):
        for f, q in crupier(ve + k + 1, ve == 1 or k == 0).items():
            final[f] = final.get(f, 0) + tapada[k] * q

    @lru_cache(None)
    def plantarse(s):
        return 0 if s > 21 else sum(q * (2 if f > 21 or s > f else 1 if s == f else 0) for f, q in final.items())

    @lru_cache(None)
    def sigue(n, as_):
        s = suma(n, as_)
        return plantarse(s) if s >= 21 else max(plantarse(s), pedir(n, as_))

    def pedir(n, as_):
        return sum(p[k] * (sigue(n + k + 1, as_ or k == 0) if n + k + 1 <= 21 else 0) for k in range(10))

    n, as_ = yo + tu, 1 in (yo, tu)
    # Doblar es poner otra moneda: se resta para comparar lo que se gana, no lo que se recibe.
    doble = 2 * sum(p[k] * plantarse(suma(n + k + 1, as_ or k == 0)) for k in range(10)) - 1
    return max(sigue(n, as_), doble)


def reparto():
    recibe = natural = 0
    todas = sum(MAZO)
    for yo in range(1, 11):
        for tu in range(1, 11):
            for ve in range(1, 11):
                q, k = list(MAZO), 1
                for i, c in enumerate((yo, tu, ve)):
                    k *= q[c - 1] / (todas - i)
                    q[c - 1] -= 1
                otra = {1: 10, 10: 1}.get(ve)
                suya = q[otra - 1] / (todas - 3) if otra else 0
                mio = {yo, tu} == {1, 10}
                natural += k * mio
                recibe += k * ((suya + (1 - suya) * (1 + SEIS / CINCO)) if mio else (1 - suya) * mejor(yo, tu, ve))
    return recibe, natural


print("Veintiuna")
recibe, natural = reparto()
dice("jugando lo mejor posible", recibe, f"; veintiuna de salida, {natural:.1%}")

if max(salen) > TOPE_DE_LA_CASA:
    sys.exit(f"Hay una forma de jugar que devuelve el {max(salen):.2%}: más del {TOPE_DE_LA_CASA:.0%}")
