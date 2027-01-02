"""Las casillas de la ruleta, en el mismo orden y en los mismos sitios que en juego/Tapete.java: si cambian allí, repetir esto."""

import re
from pathlib import Path

JAVA = Path(__file__).resolve().parents[1] / "mod/src/main/java/gg/calvos/craft/juego/Tapete.java"
ROJOS = {int(n) for n in re.search(r"ROJOS = Set\.of\(([\d, ]+)", JAVA.read_text())[1].split(",")}
#: Las que tienen su propio recuadro. Las demás se ponen en las líneas, entre varios números.
CON_RECUADRO = 49


def casillas():
    """Los números que cubre cada una y dónde va su ficha, en medias casillas: el 3 es (1, 1); el cero, (-1, 3)."""
    fila = lambda n: 2 - (n - 1) % 3
    todos = range(1, 37)
    salen = [((0,), -1, 3)] + [((n,), 2 * ((n - 1) // 3) + 1, 2 * fila(n) + 1) for n in todos]
    salen += [(tuple(range(12 * i + 1, 12 * i + 13)), 8 * i + 4, 7) for i in range(3)]
    sencillas = ((2, lambda n: n % 2 == 0), (3, lambda n: n in ROJOS), (4, lambda n: n not in ROJOS), (5, lambda n: n % 2 == 1), (1, lambda n: n <= 18), (6, lambda n: n > 18))
    salen += [(tuple(filter(es, todos)), 4 * puesto - 2, 9) for puesto, es in sencillas]
    salen += [(tuple(range(i, 37, 3)), 25, 2 * fila(i) + 1) for i in (1, 2, 3)]
    for c in range(12):
        a = 3 * c + 1
        salen += [((0, n) if c == 0 else (n - 3, n), 2 * c, 2 * fila(n) + 1) for n in range(a, a + 3)]
        for n in (a, a + 1):
            salen += [((0, n, n + 1) if c == 0 else (n - 3, n - 2, n, n + 1), 2 * c, 2 * fila(n)), ((n, n + 1), 2 * c + 1, 2 * fila(n))]
        salen += [((0, 1, 2, 3) if c == 0 else tuple(range(a - 3, a + 3)), 2 * c, 6), ((a, a + 1, a + 2), 2 * c + 1, 6)]
    return salen
