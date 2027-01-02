"""Qué articulaciones de una criatura se retuercen al andar, girar y pararse a la vez: una pata que se va hacia arriba, una espada del revés.

    python3 herramientas/mezclas.py               # todas las de calvoscraft/esqueletos
    python3 herramientas/mezclas.py tejedora      # solo esas

Las marchas se mezclan sumando los grados de cada una (`Viva.avanza`, Esqueleto.java). Si un mismo giro está escrito de dos maneras, a medio camino
sale una postura que no pide ninguna. Se avisa de la articulación que se aparta de las marchas MALO grados más de lo que se apartan entre ellas.
"""
import itertools
import json
import math
import sys
from pathlib import Path

import numpy as np

from animador import Viva, giro

ESQUELETOS = Path(__file__).resolve().parent.parent / "mod/src/main/resources/calvoscraft/esqueletos"
#: Los grados que se dejan pasar, y los momentos que se miran de cada paso.
MALO, MOMENTOS = 25, 24


class _Guardada:
    """Un esqueleto ya exportado, para moverlo sin volver a esculpir la criatura."""

    def __init__(self, nombre):
        self._datos = json.loads((ESQUELETOS / f"{nombre}.json").read_text())

    def datos(self):
        return self._datos


def _entre(a, b):
    return math.degrees(math.acos(min(1, max(-1, (np.trace(a.T @ b) - 1) / 2))))


def retorcidas(nombre):
    """articulación -> (grados de más, a qué velocidad, qué marchas)"""
    viva = Viva(_Guardada(nombre))
    marchas, huesos = viva.d["marchas"], viva.d["huesos"]
    de = lambda rumbo: sorted(m["velocidad"] for m in marchas if m["rumbo"] == rumbo)
    frente = de("frente")
    adelante = [0, *(frente[0] * k for k in (0.2, 0.6, 1) if frente), *((a + b) / 2 for a, b in zip(frente, frente[1:])), *frente[1:]] if frente else [0]
    salen = {}
    for a, l, g in itertools.product(adelante, [0, *(v / 2 for v in de("lado"))], [0, *(v * k for v in de("giro") for k in (0.2, 0.6))]):
        if not (a or l or g):
            continue
        viva.velocidad, viva.peso, viva.fase = (a, l, g), {}, {}
        for _ in range(12):  # hasta que se asientan los pesos
            viva.avanza(0.1)
        for _ in range(MOMENTOS):
            viva.avanza(1 / MOMENTOS)
            andan = [(m, viva.peso[m["nombre"]]) for m in marchas if viva.peso.get(m["nombre"], 0) > 0.04]
            cada = np.zeros((len(andan), len(huesos), 7))
            for e, (m, _) in zip(cada, andan):
                Viva._lee(m["pistas"], viva.fase.get(m["rumbo"], 0), 1, e)
            # Con menos de 40 grados entre ellas no puede pasar.
            for h in np.where(np.ptp(cada[:, :, :3], axis=0).max(1) > 40)[0]:
                reposo = np.array(huesos[h]["reposo"])
                pide = [giro(*(reposo + e[h, :3])) for e in cada]
                queda = giro(*(reposo + sum(p * e[h, :3] for e, (_, p) in zip(cada, andan))))
                de_mas = max(_entre(queda, r) for r in pide) - max(_entre(r, s) for r, s in itertools.combinations(pide, 2))
                if de_mas > max(MALO, salen.get(huesos[h]["nombre"], (0,))[0]):
                    salen[huesos[h]["nombre"]] = de_mas, (a, l, g), [m["nombre"] for m, _ in andan]
    return salen


if __name__ == "__main__":
    mal = 0
    for nombre in sys.argv[1:] or sorted(f.stem for f in ESQUELETOS.glob("*.json")):
        for hueso, (grados, (a, l, g), cuales) in sorted(retorcidas(nombre).items(), key=lambda q: -q[1][0]):
            mal += 1
            print(f"{nombre}, {hueso}: {grados:.0f} grados de más al mezclar {' y '.join(cuales)} ({a:.1f} bloques/s, {l:.1f} de lado, {g:.0f} grados/s)")
    print(f"{mal or 'Ninguna'} {'articulación' if mal < 2 else 'articulaciones'} se {'retuerce' if mal < 2 else 'retuercen'} al mezclar las marchas")
    sys.exit(bool(mal))
