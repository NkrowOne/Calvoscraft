"""Qué piezas de una criatura se meten dentro de otras al moverse: un puño que atraviesa el escudo, un hacha que pasa por la cabeza.

    python3 herramientas/cruces.py generar_esbirros alcaide             # en reposo, andando y en todos sus gestos
    python3 herramientas/cruces.py generar_esbirros alcaide maza gira   # solo en esos

El generador debe tener FIGURAS (nombre -> función que devuelve la Figura) y mallas(nombre) (modelo -> caras), como `generar_esbirros.py`.
Lo que ya se toca en reposo (el hombro y el torso, el mango y el puño) no cuenta: se avisa de lo que entra TOLERA píxeles más que entonces.
Entre un hueso y el que lo sujeta tampoco: ahí está la articulación.
"""
import importlib
import math
import sys

import numba
import numpy as np
from scipy import ndimage

from animador import Viva

#: Lado de cada celda y lo que se deja pasar, en píxeles del modelo; fotogramas por segundo que se miran.
PASO, TOLERA, RITMO = 0.5, 1.6, 24
MARCHAS = {"reposo": (0, 0, 0), "frente": (2.6, 0, 0), "atras": (-2.0, 0, 0), "lado": (0, 2.0, 0)}


@numba.njit(cache=True)
def _entradas(suma, o, c, u, v, dibujos, tam, eje):
    """Suma o resta uno donde una línea a lo largo de «eje» entra o sale por una cara."""
    i1, i2 = (eje + 1) % 3, (eje + 2) % 3
    for f in range(len(c)):
        ox, oy, oz, ux, uy, uz, vx, vy, vz = c[f, i1], c[f, i2], c[f, eje], u[f, i1], u[f, i2], u[f, eje], v[f, i1], v[f, i2], v[f, eje]
        d = ux * vy - uy * vx
        if abs(d) < 1e-9:
            continue
        x0, x1 = ox + min(0, ux) + min(0, vx), ox + max(0, ux) + max(0, vx)
        y0, y1 = oy + min(0, uy) + min(0, vy), oy + max(0, uy) + max(0, vy)
        for a1 in range(max(0, int((x0 - o[i1]) / PASO) - 1), min(suma.shape[i1], int((x1 - o[i1]) / PASO) + 2)):
            for a2 in range(max(0, int((y0 - o[i2]) / PASO) - 1), min(suma.shape[i2], int((y1 - o[i2]) / PASO) + 2)):
                px, py = o[i1] + (a1 + 0.5) * PASO - ox + 1.3e-4, o[i2] + (a2 + 0.5) * PASO - oy + 1.7e-4
                a, b = (px * vy - py * vx) / d, (ux * py - uy * px) / d
                if a < 0 or b < 0 or a >= 1 or b >= 1 or dibujos[f, int(b * tam[f, 0]), int(a * tam[f, 1])] < 26:
                    continue
                k = max(0, min(suma.shape[eje] - 1, int(math.ceil((oz + a * uz + b * vz - o[eje]) / PASO - 0.5))))
                s = 1 if d > 0 else -1
                if eje == 0:
                    suma[k, a1, a2] += s
                elif eje == 1:
                    suma[a2, k, a1] += s
                else:
                    suma[a1, a2, k] += s


class Solido:
    """Una pieza maciza: puntos de su superficie y a qué profundidad queda cualquier otro."""

    def __init__(self, caras):
        c = np.array([q["c"] - q["u"] * q["ancho"] / 2 - q["v"] * q["alto"] / 2 for q in caras])
        u, v = np.array([q["u"] * q["ancho"] for q in caras]), np.array([q["v"] * q["alto"] for q in caras])
        opaco = [np.asarray(q["im"])[..., 3] for q in caras]
        tam = np.array([a.shape for a in opaco])
        dibujos = np.zeros((len(opaco), *tam.max(0)), np.float32)
        puntos = []
        for k, a in enumerate(opaco):
            dibujos[k, :a.shape[0], :a.shape[1]] = a
            n, m = max(1, math.ceil(caras[k]["alto"] / 0.8)), max(1, math.ceil(caras[k]["ancho"] / 0.8))
            b, q = (g.ravel() for g in np.meshgrid((np.arange(n) + 0.5) / n, (np.arange(m) + 0.5) / m, indexing="ij"))
            ve = a[(b * a.shape[0]).astype(int), (q * a.shape[1]).astype(int)] >= 26
            puntos.append((c[k] + q[:, None] * u[k] + b[:, None] * v[k])[ve])
        self.puntos = np.concatenate(puntos)
        self.o = self.puntos.min(0) - 2
        n = np.ceil((self.puntos.max(0) + 2 - self.o) / PASO).astype(int)
        votos = np.zeros(n, np.int8)
        for eje in range(3):  # una malla con algún hueco engaña a una línea, pero no a las de dos ejes
            suma = np.zeros(n, np.int32)
            _entradas(suma, self.o, c, u, v, dibujos, tam, eje)
            votos += np.cumsum(suma, axis=eje) != 0
        self.hondo = ndimage.distance_transform_edt(votos >= 2) * PASO
        self.centro = (self.puntos.max(0) + self.puntos.min(0)) / 2
        self.radio = np.linalg.norm(self.puntos - self.centro, axis=1).max()

    def entra(self, p):
        """Lo más hondo que llega alguno de estos puntos."""
        i = np.floor((p - self.o) / PASO).astype(int)
        i = i[((i >= 0) & (i < self.hondo.shape)).all(1)]
        return self.hondo[i[:, 0], i[:, 1], i[:, 2]].max(initial=0)


def revisar(figura, mallas, gestos=None):
    """Escribe, gesto a gesto, qué pieza entra en cuál, entre qué segundos y cuántos píxeles."""
    datos = figura.datos()
    solidos = {n: Solido(q) for n, q in mallas.items()}
    nombres = [h["nombre"] for h in datos["huesos"]]
    hueso = [nombres[p["hueso"]] for p in datos["piezas"]]
    solido = [solidos[p["modelo"]] for p in datos["piezas"]]
    pares = [(i, j) for i, a in enumerate(hueso) for j, b in enumerate(hueso) if a != b and figura.huesos[a]["de"] != b and figura.huesos[b]["de"] != a]

    def mira(v):
        m = [q for _, q in v.piezas()]
        inversa = [np.linalg.inv(q) for q in m]
        sale = {}
        for i, j in pares:
            de = inversa[j] @ m[i]
            a, b = solido[i], solido[j]
            talla = np.linalg.norm(de[:3, 0])
            if np.linalg.norm(de[:3, :3] @ a.centro + de[:3, 3] - b.centro) < a.radio * talla + b.radio:
                sale[i, j] = b.entra(a.puntos @ de[:3, :3].T + de[:3, 3])
        return sale

    v = Viva(figura)
    v.avanza(0)
    quieta = mira(v)
    for g in gestos or (*MARCHAS, *datos["gestos"]):
        v = Viva(figura)
        for _ in range(10):
            v.avanza(1 / RITMO)
        q = datos["gestos"].get(g)
        if q:
            v.toca(g)
        else:
            v.velocidad = MARCHAS[g]
        sale = {}
        for k in range(1, round(RITMO * (q["dura"] * (2 if q["bucle"] else 1) if q else 2.4)) + 1):
            v.avanza(1 / RITMO)
            for par, n in mira(v).items():
                if n > quieta.get(par, 0) + TOLERA:
                    sale.setdefault(par, []).append((n, k / RITMO))
        print(f"{g:10}", "; ".join(f"{hueso[i]} en {hueso[j]}, {max(l)[0]:.1f} px a los {max(l)[1]:.2f} s ({l[0][1]:.2f}-{l[-1][1]:.2f})"
                                   for (i, j), l in sorted(sale.items(), key=lambda s: -max(s[1])[0])) or "bien", flush=True)


if __name__ == "__main__":
    generador = importlib.import_module(sys.argv[1])
    for c in sys.argv[2:3] or generador.FIGURAS:
        print(c)
        revisar(generador.FIGURAS[c](), generador.mallas(c), sys.argv[3:])
