#!/usr/bin/env python3
"""El taller con el que se esculpen figuras de dados a cualquier tamaño, y la peana de los trofeos de la noche de caza.

Las criaturas están en herramientas/criaturas/: la araña, en tejedora.py; el jabalí, en jabali.py, y la tortuga, en penasco.py. Cada una escribe también su trofeo.
"""
import numpy as np

from escultor import Escultura


# --- El taller: la misma figura a cualquier tamaño ---------------------------------------------------------------------
class Taller:
    """Dibuja en una escultura con otra escala, otro origen y otro giro. Así las piezas sirven para la criatura y para su trofeo."""

    def __init__(self, e, paleta, clave="", k=1.0, o=(0, 24, 0), g=None):
        self.e, self.pinta, self.clave, self.k, self.o, self.g = e, paleta, clave, k, np.array(o, float), np.eye(3) if g is None else g
        self.usada = {}

    def v(self, p):
        return tuple(self.o + self.g @ (np.array(p, float) * self.k))

    def r(self, r):
        return tuple(np.array(r, float) * self.k) if hasattr(r, "__len__") else r * self.k

    def bola(self, c, r, g=None):
        return self.e.bola(self.v(c), self.r(r), self.g @ (np.eye(3) if g is None else g))

    def bloque(self, c, medio, canto=0.0, g=None):
        return self.e.bloque(self.v(c), self.r(medio), canto * self.k, self.g @ (np.eye(3) if g is None else g))

    def disco(self, c, r, medio, canto=0.0, g=None):
        return self.e.disco(self.v(c), r * self.k, medio * self.k, canto * self.k, self.g @ (np.eye(3) if g is None else g))

    def aro(self, c, r, grueso, g=None):
        return self.e.aro(self.v(c), r * self.k, grueso * self.k, self.g @ (np.eye(3) if g is None else g))

    def tubo(self, puntos, radios):
        return self.e.tubo([self.v(p) for p in puntos], [max(r * self.k, 0.28 * self.e.dado) for r in radios])

    def _m(self, material):
        n = self.clave + material
        if n not in self.usada:
            q = dict(self.pinta[material])
            if q.get("dibujo"):
                f = q["dibujo"]
                q["dibujo"] = lambda x, y, z, g, f=f: f(*(((np.stack((x, y, z), -1) - self.o) @ self.g) / self.k).T, g @ self.g)
            self.usada[n] = q
        return n

    def pon(self, d, material, suave=0.0):
        self.e.pon(d, self._m(material), suave * self.k)

    def quita(self, d, suave=0.0):
        self.e.quita(d, suave * self.k)

    def tinta(self, d, material):
        self.e.tinta(d, self._m(material))


# --- Dibujos de la piel --------------------------------------------------------------------------------------------------
def azar(x, y, z, lado):
    q = np.stack([np.floor(v / lado + 40) for v in (x, y, z)], -1)
    return np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1


def mezcla(a, b, t):
    t = np.clip(t, 0, 1)[:, None]
    return np.array(a, np.float32) * (1 - t) + np.array(b, np.float32) * t


HUESO = {"c": (238, 226, 198), "brillo": 0.4, "dibujo": lambda x, y, z, g: 0.9 + 0.16 * azar(x, y * 3, z, 1.5)}


# --- Trofeos -------------------------------------------------------------------------------------------------------------------
PEANA = {
    "madera": {"c": (112, 72, 42), "veta": True, "brillo": 0.25},
    "oscura": {"c": (74, 46, 28), "veta": True, "brillo": 0.25},
    "oro": {"c": (226, 172, 58), "metal": 0.7, "brillo": 0.6},
}


def peana():
    """La de todos los trofeos."""
    e = Escultura(((-24, 0, -24), (24, 12, 24)), 0.75)
    e.pon(e.bloque((0, 1.6, 0), (21.5, 1.7, 21.5), 0.9), "oscura")
    e.pon(e.bloque((0, 5.6, 0), (19.5, 2.9, 19.5), 1.2), "madera")
    e.pon(e.bloque((0, 3.7, 0), (20.4, 0.6, 20.4), 0.4), "oro")
    e.pon(e.bloque((0, 5.9, -19.6), (8.5, 1.7, 0.8), 0.4), "oro")
    return e.tallar(PEANA)
