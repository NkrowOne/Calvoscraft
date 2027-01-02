#!/usr/bin/env python3
"""La escultura de la araña gigante de la noche de caza, su trofeo y la peana de todos. El jabalí está en criaturas/jabali.py, y la tortuga, en criaturas/penasco.py.

Aquí se esculpe y se dice cómo se arma. De partirla por sus articulaciones, moverla y llevarla al juego se encarga criaturas/tejedora.py.

    generar_fieras.py                    escribe su trofeo
    generar_fieras.py --fotos CARPETA    dibuja la criatura y el trofeo, sin abrir el juego
"""
import math
import sys
from pathlib import Path

import numpy as np

from escultor import Escultura, giro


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


def coraza(x, y, z, g):
    """El dorso negro azulado de la araña, con una línea dorada que rodea el tórax."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (42, 38, 58)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.4))[:, None]
    borde = np.abs(np.hypot(x / 6.6, (z + 1) / 8.2) - 1) < 0.1
    raya = (np.abs(x) < 0.7) & (z > -7) & (z < 7) | (np.abs(np.abs(x) - (z + 9) * 0.32) < 0.55) & (z > -8) & (z < 5)
    c[(borde | raya) & (g[:, 1] > 0.25)] = (222, 160, 52)
    return c


def abdomen(x, y, z, g):
    """Un dibujo de tejedora: galones dorados y manchas de marfil sobre negro azulado."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (38, 34, 54)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.6))[:, None]
    arriba = g[:, 1] > -0.15
    ancho = 9.5 - np.abs(z - 11) * 0.36
    galon = (np.mod(z + np.abs(x) * 0.75, 6.2) < 2.1) & (np.abs(x) < ancho)
    c[arriba & galon] = (226, 158, 46)
    c[arriba & (np.abs(x) < 1.2) & (z > 0) & (z < 24)] = (236, 226, 200)
    for zz in (4, 10, 16):
        c[arriba & (np.hypot(np.abs(x) - ancho[0] * 0 - (11.2 - abs(zz - 10) * 0.25), (z - zz)) < 1.5)] = (236, 226, 200)
    return c


def anillos(x, y, z, g):
    """Las patas, con un anillo dorado en cada articulación."""
    c = np.empty((len(x), 3), np.float32)
    c[:] = (46, 41, 62)
    c *= (0.86 + 0.3 * azar(x, y, z, 1.3))[:, None]
    for a, b in ((5.4, 7.0), (12.2, 14.2), (19.4, 20.8), (23.2, 24.2)):
        c[(x > a) & (x < b)] = (216, 150, 44)
    return c


HUESO = {"c": (238, 226, 198), "brillo": 0.4, "dibujo": lambda x, y, z, g: 0.9 + 0.16 * azar(x, y * 3, z, 1.5)}
ARANA = {
    "torax": {"c": (255, 255, 255), "dibujo": coraza, "brillo": 0.35, "fino": 20},
    "abdomen": {"c": (255, 255, 255), "dibujo": abdomen, "brillo": 0.3, "fino": 16},
    "pata": {"c": (255, 255, 255), "dibujo": anillos, "brillo": 0.3, "fino": 20},
    "negro": {"c": (30, 27, 42), "brillo": 0.4, "fino": 30},
    "oro": {"c": (222, 158, 50), "brillo": 0.5},
    "colmillo": HUESO,
    "ojo": {"c": (255, 176, 40), "luz": True},
    "pupila": {"c": (255, 236, 150), "luz": True},
}

# --- La araña ------------------------------------------------------------------------------------------------------------
#: Los trozos en los que se parten para moverlas (ver criaturas/tejedora.py). El número es el lado.
TROZOS = {"arana_cuerpo": ("torax", *(f"{h}{s}" for s in (-1, 1) for h in ("quelicero", "palpo", "mano"))), "arana_pata": ("femur", "tibia")}


def arana_cuerpo(t, que=TROZOS["arana_cuerpo"]):
    if "torax" in que:
        t.pon(t.bola((0, 0, 0), (9.2, 6.2, 10)), "torax")
        t.pon(t.bola((0, 0.8, -10), (7.2, 5.6, 6.2)), "torax", 2.5)
    for s in (-1, 1):
        if f"quelicero{s}" in que:
            t.pon(t.tubo([(s * 2.9, -2.4, -13), (s * 3.3, -6.2, -16)], (2.7, 2.1)), "negro", 0.8)
            t.pon(t.tubo([(s * 3.3, -6.6, -16), (s * 3.0, -10, -16.6), (s * 1.2, -13, -14.6)], (1.7, 1.2, 0.35)), "colmillo")
        brazo, suyo = ((s * 6, -1.6, -11), (s * 9.2, -1.2, -17), (s * 7.6, -8, -20)), (1.7, 1.5, 0.9)
        if f"palpo{s}" in que and f"mano{s}" in que:
            t.pon(t.tubo(brazo, suyo), "negro", 0.6)
        elif f"palpo{s}" in que:
            t.pon(t.tubo(brazo[:2], suyo[:2]), "negro")
        elif f"mano{s}" in que:
            t.pon(t.tubo(brazo[1:], suyo[1:]), "negro")
        if f"palpo{s}" in que:
            t.pon(t.bola((s * 9.2, -1.0, -17), 1.9), "oro")
        if "torax" in que:
            for x, y, z, r in ((2.6, 2.0, -15.6, 1.9), (5.4, 3.0, -13.6, 1.25), (2.0, 5.0, -13.6, 1.0), (6.8, 0.6, -12.6, 0.95)):
                t.pon(t.bola((s * x, y, z), r + 0.5), "negro")
                t.pon(t.bola((s * x, y, z - 0.7), r), "ojo")
            t.pon(t.bola((s * 2.4, 2.4, -17.1), 0.7), "pupila")
    for k in range(5) if "torax" in que else ():  # la cresta
        z = -5 + k * 2.6
        t.pon(t.tubo([(0, 5.2, z), (0, 8.6 - abs(k - 2) * 0.5, z + 1.6)], (1.1, 0.25)), "oro")


def arana_abdomen(t):
    t.pon(t.tubo([(0, -1, -2), (0, 0, 4)], (3.2, 4.2)), "negro")
    g = giro(x=-12)
    t.pon(t.bola((0, 3.6, 12.5), (12.4, 11.2, 14.6), g), "abdomen", 2)
    for s in (-1, 1):
        t.pon(t.tubo([(s * 1.8, 1.4, 25), (s * 2.3, 0.4, 28.4)], (1.5, 0.6)), "oro", 0.4)
        for z, y, x in ((3, 10.6, 6.4), (9, 13.6, 7.2), (15.5, 12.6, 6.8)):  # púas
            t.pon(t.tubo([(s * x, y, z), (s * (x + 1.8), y + 4.0, z + 1.6)], (1.3, 0.25)), "colmillo")


def arana_pata(t, que=TROZOS["arana_pata"]):
    if "femur" in que:
        t.pon(t.tubo([(-1, 0, 0), (5.5, 5.4, 0), (13, 11.5, 0)], (2.6, 2.9, 2.2)), "pata")
    if "tibia" in que:
        t.pon(t.tubo([(13, 11.5, 0), (20, -1.5, 0)], (2.2, 1.6)), "pata")
        t.pon(t.tubo([(20, -1.5, 0), (23.6, -13, 0), (25, -20.6, 0)], (1.6, 1.1, 0.5)), "pata")
    for x, y, trozo in ((6, 7.6, "femur"), (13.2, 13.4, "femur"), (17.4, 6, "tibia"), (21.8, -4.4, "tibia")):
        if trozo in que:
            t.pon(t.tubo([(x, y, 0), (x + 2.6, y + 3.0, 0)], (0.9, 0.2)), "colmillo")


# --- Cómo se arman ---------------------------------------------------------------------------------------------------------
#: escala: lo que crece la criatura; piezas: nombre -> (función, paleta, centro de su lienzo respecto a la articulación, dado); monta: (pieza, papel, articulación, giro).
FIERAS = {
    "arana": {
        "escala": 1.7, "ancho": 3.4, "alto": 2.9,
        "piezas": {"cuerpo": (arana_cuerpo, ARANA, (0, -2, -3), 0.5), "abdomen": (arana_abdomen, ARANA, (0, 4, 12), 0.75), "pata": (arana_pata, ARANA, (12, -4, 0), 0.5)},
        "monta": [("cuerpo", "cuerpo", (0, 21, 0), 0), ("abdomen", "abdomen", (0, 22, 8), 0)]
        + [("pata", f"pata{k}", (s * 7.0, 20.6, z), a if s > 0 else 180 - a) for k, (s, z, a) in enumerate((s, z, a) for z, a in ((-6, 48), (-2, 17), (2, -15), (6, -46)) for s in (1, -1))],
    },
}


def pieza(cual, nombre, dado=None, que=None):
    """@param que solo esos trozos, de los de TROZOS"""
    f, paleta, centro, fino = FIERAS[cual]["piezas"][nombre]
    e = Escultura(dado=dado or fino)
    t = Taller(e, paleta, o=np.array((0, 24, 0)) - centro)
    f(t, *(() if que is None else (que,)))
    return e.tallar(t.usada)


def entera(cual, k, caja, dado, lugar=(0, 0, 0)):
    """La criatura completa en una sola escultura."""
    q, e, usada = FIERAS[cual], Escultura(caja, dado), {}
    for i, (nombre, _, donde, a) in enumerate(q["monta"]):
        f, paleta, *_ = q["piezas"][nombre]
        t = Taller(e, paleta, f"{nombre}.", k, np.array(donde) * k + lugar, giro(y=a))
        t.usada = usada
        if nombre == "pata":
            t.clave = f"pata{i}."
        f(t)
    return e, usada


def fotos(d, giro_y=38):
    for cual in FIERAS:
        e, usada = entera(cual, 0.72, ((-26, 0, -34), (26, 34, 30)), 0.4)
        e.tallar(usada)
        e.foto(giro_y, 14, 10).save(d / f"{cual}.png")


# --- Trofeos -------------------------------------------------------------------------------------------------------------------
PEANA = {
    "madera": {"c": (112, 72, 42), "veta": True, "brillo": 0.25},
    "oscura": {"c": (74, 46, 28), "veta": True, "brillo": 0.25},
    "oro": {"c": (226, 172, 58), "metal": 0.7, "brillo": 0.6},
}
#: Cuánto se reduce la criatura y lo que se retrasa para que quepa entera.
TROFEOS = {"arana": (0.74, -0.5)}


def peana(e=None, usada=None):
    """La de todos los trofeos. @param e la escultura que va encima, sin tallar; si no se da, sale sola @param usada la paleta de esa escultura"""
    e = e or Escultura(((-24, 0, -24), (24, 12, 24)), 0.75)
    e.pon(e.bloque((0, 1.6, 0), (21.5, 1.7, 21.5), 0.9), "oscura")
    e.pon(e.bloque((0, 5.6, 0), (19.5, 2.9, 19.5), 1.2), "madera")
    e.pon(e.bloque((0, 3.7, 0), (20.4, 0.6, 20.4), 0.4), "oro")
    e.pon(e.bloque((0, 5.9, -19.6), (8.5, 1.7, 0.8), 0.4), "oro")
    return e.tallar({**(usada or {}), **PEANA})


def trofeo(cual):
    k, atras = TROFEOS[cual]
    return peana(*entera(cual, k, ((-24, 0, -24), (24, 40, 24)), 0.75, (0, 8.2, atras)))


def main():
    if "--fotos" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--fotos") + 1])
        fotos(d)
        for n in FIERAS:
            trofeo(n).foto(32, 16, 8).save(d / f"trofeo_{n}.png")
        return
    for n in FIERAS:
        print("trofeo", n, *trofeo(n).escribir(f"trofeo/{n}"))


if __name__ == "__main__":
    main()
