"""Las monedas que vale de media una tirada gratis, con las cifras de Premios.java y Suerte.java. Lo usan suerte.py, casino_maquinas.py y economia.py.

La Calvomática da tiradas de las tragaperras, y las tragaperras, tiradas de la Calvomática: cada una se calcula contando la otra.
Solo cuentan las monedas. Los gorros, las auras y los materiales no se venden a Candela.
"""
import re
from itertools import product
from pathlib import Path

JUEGO = Path(__file__).resolve().parents[2] / "mod/src/main/java/gg/calvos/craft/juego"
SUERTE, PREMIOS = ((JUEGO / f"{n}.java").read_text() for n in ("Suerte", "Premios"))
lista = lambda n: [int(v) for v in re.search(r"\b" + n + r" = \{([-\d, ]+)\}", SUERTE)[1].split(",")]
numero = lambda n: float(re.search(r"\b" + n + r" = ([\d.]+)", SUERTE)[1])
CARRETES = [[int(v) for v in f.split(",")] for f in re.findall(r"\{([\d, ]+)\}", re.search(r"CARRETES = \{(.+?)\};", SUERTE, re.S)[1])]
TRES, DOS, BOTE, PARTE, ENTERO, SORPRESA = lista("TRES"), lista("DOS"), numero("BOTE"), numero("AL_BOTE"), numero("ENTERO"), numero("SORPRESA")
LINEAS = list(product(*CARRETES))


def paga(a, b, c):
    """Cuántas veces la apuesta, sin el bote."""
    return TRES[a] if a == b == c else DOS[a] if a in (b, c) else DOS[b] if b == c else 0


PAGAN = sum(paga(*l) for l in LINEAS) / len(LINEAS)
BOTES = sum(l == (0, 0, 0) for l in LINEAS) / len(LINEAS)
#: Lo que devuelven las tragaperras en monedas. Entre bote y bote entra una parte de cada apuesta: a la larga se devuelven esa parte y el fondo del principio.
MONEDAS = PAGAN + PARTE + BOTE * BOTES / ENTERO

PESO = {r: int(q) for r, q in re.findall(r'(\w+)\("[^"]+", "[^"]+", "&\w", 0x\w+, (\d+), \d+\)', PREMIOS)}
CLASICA = PREMIOS[PREMIOS.index("List<Premio> lista()"):PREMIOS.index("for (Aura a : AURAS)")]
CUANTOS = {r: len(re.findall(rf"(?:objeto|gorro|new Premio|tragaperras)\(Rareza\.{r},", CLASICA)) + len(re.findall(rf"new Aura\([^)]*Rareza\.{r},", PREMIOS)) for r in PESO}
sale = lambda r: PESO[r] / 100 / CUANTOS[r]
monedas = sum(sale(r) * int(v) for r, v in re.findall(r'new Premio\(Rareza\.(\w+), "[^"]*¤(\d+)"', CLASICA))
fichas = sum(sale(r) * int(v) for r, v in re.findall(r'new Premio\(Rareza\.(\w+), "[^"¤]*", .+?, null, 0, (\d+)\)', CLASICA))
vales = sum(sale(r) * int(v) for r, v in re.findall(r"tragaperras\(Rareza\.(\w+), (\d+)\)", CLASICA))
assert fichas > 0 < vales
#: Lo que vale una tirada clásica y lo que vale una de las tragaperras, usada en las de 50, que es donde más vale.
CALVOMATICA = (monedas + vales * 50 * MONEDAS) / (1 - fichas - vales * 50 / SORPRESA)
TRAGAPERRAS = 50 * (MONEDAS + CALVOMATICA / SORPRESA)
#: La parte de cada apuesta que se devuelve en tiradas de la Calvomática, donde hay sorpresa.
EN_TIRADAS = CALVOMATICA / SORPRESA
