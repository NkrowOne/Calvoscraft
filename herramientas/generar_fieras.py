#!/usr/bin/env python3
"""La escultura de dos de las criaturas gigantes de la noche de caza, la araña y la tortuga, y sus trofeos. El jabalí está en criaturas/jabali.py.

Aquí se esculpen y se dice cómo se arman. De partirlas por sus articulaciones, moverlas y llevarlas al juego se encargan criaturas/tejedora.py y penasco.py.

    generar_fieras.py                    escribe los dos trofeos
    generar_fieras.py --fotos CARPETA    dibuja las criaturas y los trofeos, sin abrir el juego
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


def roca(x, y, z, g):
    """Placas de piedra con grietas y, en lo alto, musgo."""
    a, h = np.arctan2(z, x), np.hypot(x, z)
    fila = np.floor(h / 7.4)
    paso = np.where(fila < 1, 7.0, np.where(fila < 2, 2 * np.pi / 8, 2 * np.pi / 12))
    junta = (np.abs(np.mod(h, 7.4) - 3.7) > 3.25) | (fila >= 1) & (np.abs(np.mod(a, paso) - paso / 2) * h > paso / 2 * h - 0.5)
    r = azar(x, y, z, 1.7)
    c = mezcla((112, 116, 126), (148, 150, 154), azar(x, y, z, 4.5)) * (0.86 + 0.24 * r)[:, None]
    c[junta] *= 0.55
    musgo = np.sin(x * 0.31 + 1.7) + np.sin(z * 0.27 + 0.6) + np.sin((x + z) * 0.19) + 1.3 * (g[:, 1] - 0.45) + 0.6 * (r - 0.5)
    m = (musgo > 0.75) & (g[:, 1] > 0.2)
    c[m] = (mezcla((66, 104, 48), (112, 148, 62), r))[m]
    return c


def escama(x, y, z, g):
    r = azar(x, y, z, 2.2)
    return mezcla((96, 98, 84), (132, 130, 104), r) * (0.88 + 0.2 * azar(x, y, z, 1.1))[:, None]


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
TORTUGA = {
    "roca": {"c": (255, 255, 255), "dibujo": roca},
    "piedra": {"c": (128, 131, 140), "dibujo": lambda x, y, z, g: 0.84 + 0.3 * azar(x, y, z, 1.8)},
    "piel": {"c": (255, 255, 255), "dibujo": escama, "brillo": 0.12},
    "panza": {"c": (188, 168, 122), "dibujo": lambda x, y, z, g: np.where((np.mod(z + 40, 8) < 0.8) | (np.abs(x) < 0.5), 0.6, 0.9 + 0.16 * azar(x, y, z, 2))},
    "cristal": {"c": (92, 226, 232), "luz": True, "dibujo": lambda x, y, z, g: 0.8 + 0.3 * azar(x, y, z, 1.4)},
    "seta": {"c": (206, 74, 52), "brillo": 0.3},
    "tallo": {"c": (232, 222, 200)},
    "pico": {"c": (92, 80, 62), "brillo": 0.35},
    "una": HUESO,
    "lengua": {"c": (132, 58, 56), "brillo": 0.3, "dibujo": lambda x, y, z, g: np.where(np.abs(x) < 0.5, 0.72, 0.9 + 0.16 * azar(x, y, z, 1.6))},
    "ojo": {"c": (120, 244, 240), "luz": True},
}


# --- La araña ------------------------------------------------------------------------------------------------------------
#: Los trozos en los que se parten para moverlas (ver criaturas/tejedora.py y penasco.py). El número es el lado.
TROZOS = {"arana_cuerpo": ("torax", *(f"{h}{s}" for s in (-1, 1) for h in ("quelicero", "palpo", "mano"))), "arana_pata": ("femur", "tibia"),
          "tortuga_cuerpo": ("concha", "cola"), "tortuga_cabeza": ("cuello", "cabeza", "pico"), "tortuga_pata": ("muslo", "pierna", "pie")}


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


# --- La tortuga ----------------------------------------------------------------------------------------------------------
def tortuga_cuerpo(t, que=TROZOS["tortuga_cuerpo"]):
    if "concha" in que:
        t.pon(t.bola((0, 0, 0), (19, 18.4, 21)), "roca")
        t.quita(t.bloque((0, -21, 0), (30, 20, 30)))
        t.pon(t.bola((0, 0.2, 0), (21.4, 3.3, 23.4)), "piedra", 1.0)
        t.pon(t.bloque((0, -4.2, 0), (13.5, 3.0, 17), 2.4), "panza")
        for x, y, z, r in ((12.6, 10.4, 7.5, 4.6), (-13.4, 8.6, 9, 4.2), (2, 16.4, 9.6, 4.4), (-7.4, 14.6, -8, 4.0), (9.4, 12, -10.6, 3.6)):  # peñascos
            t.pon(t.bloque((x, y, z), (r, r * 0.8, r), 1.0, giro(x * 3, y * 9, z * 4)), "roca", 0.8)
        for (x, y, z), q in (((4, 16.2, -3), 1.0), ((-12.4, 11.4, 0.4), 0.85), ((13.6, 9.6, -1.6), 0.7), ((-4, 14.6, 12), 0.75)):  # cristales
            n = np.array((x / 19, y / 18, z / 21))
            n /= np.linalg.norm(n)
            for dx, dz, a in ((0, 0, 8.6), (2.4, 1.0, 5.8), (-2.0, 1.8, 5.0), (0.6, -2.4, 5.4)):
                p = np.array((x + dx * q, y, z + dz * q))
                d = n + np.array((dx, 0, dz)) * 0.13
                t.pon(t.tubo([p - n * 2, p + d * a * q * 0.7, p + d * a * q], (1.7 * q, 1.45 * q, 0.2)), "cristal")
        for x, y, z, r in ((8, 15.6, 3.4, 2.5), (10.8, 13.6, 5.2, 1.7), (-9.6, 13.2, -4.6, 2.1)):  # setas
            t.pon(t.tubo([(x, y - 2, z), (x, y + 2.4, z)], (0.85, 0.75)), "tallo")
            t.pon(t.bola((x, y + 2.8, z), (r, r * 0.62, r)), "seta")
    if "cola" in que:
        t.pon(t.tubo([(0, -3, 21), (0, -5, 25), (0, -7.6, 27)], (2.6, 1.7, 0.5)), "piel")


def tortuga_cabeza(t, que=TROZOS["tortuga_cabeza"]):
    if "cuello" in que:
        t.pon(t.tubo([(0, -0.6, 5), (0, 1.6, -6), (0, 4, -10)], (5.6, 5.0, 5.0)), "piel")
    if "cabeza" in que:
        t.pon(t.bola((0, 5.0, -13.4), (7.4, 6.4, 8)), "piel", 2)
        t.pon(t.bloque((0, 10.0, -12.8), (5.6, 1.6, 6.4), 1.2, giro(x=-6)), "piedra", 0.8)
        t.pon(t.tubo([(0, 4.8, -19), (0, 3.6, -22.4), (0, 0.8, -22.8)], (4.0, 2.4, 0.6)), "pico", 1.0)
    if "pico" in que:
        t.pon(t.bola((0, 0.6, -16.4), (5.2, 2.2, 5.4)), "pico", 0.6)
        if "cabeza" not in que:  # por dentro, que solo se ve al abrir la boca
            t.quita(t.bloque((0, 3.7, -16), (8, 2, 9)))
            t.pon(t.bola((0, 1.4, -15.8), (3.7, 1.0, 4.2)), "lengua")
    t.tinta(t.bloque((0, 2.1, -18), (8, 0.45, 7)), "pico")
    for s in (-1, 1) if "cabeza" in que else ():
        t.pon(t.bola((s * 5.8, 6.2, -17), (1.8, 1.9, 1.8)), "pico")
        t.pon(t.bola((s * 6.4, 6.2, -17.9), (1.2, 1.3, 1.1)), "ojo")
        t.pon(t.bloque((s * 5.8, 9.0, -16.6), (2.6, 1.2, 2.9), 0.8, giro(z=-s * 16)), "piedra", 0.4)
    if "cabeza" in que:
        t.pon(t.tubo([(0, 10.6, -14), (0.6, 15.4, -12.6)], (1.5, 0.2)), "cristal")
        t.pon(t.tubo([(2.6, 10.4, -11), (4.4, 13.6, -9.8)], (1.1, 0.2)), "cristal")


def tortuga_pata(t, que=TROZOS["tortuga_pata"]):
    if len(que) == 3:
        t.pon(t.tubo([(0, 1, 0), (0, -8.8, 0)], (5.9, 5.3)), "piel")
    else:  # cada trozo acaba en una bola algo más estrecha, metida en el siguiente
        for trozo, alturas, radios in (("muslo", (2, -2.4, -3.6), (5.9, 5.7, 5.0)), ("pierna", (-3.4, -6.4, -7.4), (5.63, 5.45, 3.6)), ("pie", (-8, -8.8), (5.35, 5.3))):
            if trozo in que:
                t.pon(t.tubo([(0, y, 0) for y in alturas], radios), "piel")
    if "pie" in que:
        t.pon(t.disco((0, -10.0, 0), 5.9, 1.5, 0.9), "piel", 0.8)
        if "muslo" not in que:  # al levantarlo se ve la planta
            t.quita(t.bloque((0, -14.5, 0), (9, 3, 9)))
    if "muslo" in que:
        t.pon(t.bloque((0, -2.6, -4.6), (4.2, 3.4, 1.8), 1.0), "piedra", 0.4)
    for x in (-3.4, 0, 3.4) if "pie" in que else ():
        t.pon(t.tubo([(x, -10.2, -4.6), (x * 1.15, -11.0, -7.6)], (1.35, 0.5)), "una")


# --- Cómo se arman ---------------------------------------------------------------------------------------------------------
#: escala: lo que crece la criatura; piezas: nombre -> (función, paleta, centro de su lienzo respecto a la articulación, dado); monta: (pieza, papel, articulación, giro).
FIERAS = {
    "arana": {
        "escala": 1.7, "ancho": 3.4, "alto": 2.9,
        "piezas": {"cuerpo": (arana_cuerpo, ARANA, (0, -2, -3), 0.5), "abdomen": (arana_abdomen, ARANA, (0, 4, 12), 0.75), "pata": (arana_pata, ARANA, (12, -4, 0), 0.5)},
        "monta": [("cuerpo", "cuerpo", (0, 21, 0), 0), ("abdomen", "abdomen", (0, 22, 8), 0)]
        + [("pata", f"pata{k}", (s * 7.0, 20.6, z), a if s > 0 else 180 - a) for k, (s, z, a) in enumerate((s, z, a) for z, a in ((-6, 48), (-2, 17), (2, -15), (6, -46)) for s in (1, -1))],
    },
    "tortuga": {
        "escala": 1.75, "ancho": 3.4, "alto": 3.4,
        "piezas": {"cuerpo": (tortuga_cuerpo, TORTUGA, (0, 8, 2), 0.75), "cabeza": (tortuga_cabeza, TORTUGA, (0, 4, -9), 0.5), "pata": (tortuga_pata, TORTUGA, (0, -4, 0), 0.5)},
        "monta": [("cuerpo", "cuerpo", (0, 13, 0), 0), ("cabeza", "cabeza", (0, 11.5, -19), 0)]
        + [("pata", f"pata{k}", (x, 11.5, z), g) for k, (x, z, g) in enumerate(((14, -13, -16), (-14, -13, 16), (14, 13, -164), (-14, 13, 164)))],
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
TROFEOS = {"arana": (0.74, -0.5), "tortuga": (0.64, 4.2)}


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
