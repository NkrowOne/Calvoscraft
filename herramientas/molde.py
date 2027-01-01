"""Criaturas de silueta lisa: se modelan con formas suaves, como en escultor.py, y después se envuelven en una malla de pocas caras con todo el detalle pintado.

Es lo que se hace en los videojuegos: una escultura muy fina, de la que salen los pliegues, las escamas y la luz, y una malla sencilla que la envuelve y los lleva dibujados. Así la silueta no tiene
escalones y cada pieza se dibuja con la mitad de rectángulos que una escultura de dados. Cada cara acaba siendo un rectángulo de liso.py, con las esquinas que sobran transparentes.

Medidas en píxeles de modelo (16 por bloque), con `y` hacia arriba y la cara de la criatura hacia z negativa. Cada pieza se hace con el origen en su articulación.
"""

import math

import numpy as np
from numba import njit, prange

from escultor import curva, giro
from liso import Liso, mirando, relleno, unitario

BOLA, HUESO, BLOQUE, DISCO, ARO = range(5)
PON, QUITA, TINTA = range(3)


# --- El campo: a qué distancia está cada punto de la superficie --------------------------------------------------------
@njit(fastmath=True, cache=True)
def _prima(t, q, x, y, z):
    if t == HUESO:
        ax, ay, az = x - q[0], y - q[1], z - q[2]
        bx, by, bz = q[3] - q[0], q[4] - q[1], q[5] - q[2]
        h = (ax * bx + ay * by + az * bz) / max(bx * bx + by * by + bz * bz, 1e-9)
        h = min(1.0, max(0.0, h))
        ax, ay, az = ax - bx * h, ay - by * h, az - bz * h
        return math.sqrt(ax * ax + ay * ay + az * az) - (q[6] + (q[7] - q[6]) * h)
    x, y, z = x - q[0], y - q[1], z - q[2]
    a = x * q[3] + y * q[6] + z * q[9]
    b = x * q[4] + y * q[7] + z * q[10]
    c = x * q[5] + y * q[8] + z * q[11]
    if t == BOLA:
        u, v, w = a / q[12], b / q[13], c / q[14]
        k0 = math.sqrt(u * u + v * v + w * w)
        u, v, w = u / q[12], v / q[13], w / q[14]
        k1 = math.sqrt(u * u + v * v + w * w)
        return k0 * (k0 - 1) / k1 if k1 > 1e-9 else -min(q[12], q[13], q[14])
    if t == BLOQUE:
        r = q[15]
        u, v, w = abs(a) - q[12] + r, abs(b) - q[13] + r, abs(c) - q[14] + r
        f = math.sqrt(max(u, 0.0) ** 2 + max(v, 0.0) ** 2 + max(w, 0.0) ** 2)
        return f + min(max(u, v, w), 0.0) - r
    if t == DISCO:
        r = q[15]
        u, v = math.sqrt(a * a + c * c) - q[12] + r, abs(b) - q[13] + r
        return math.sqrt(max(u, 0.0) ** 2 + max(v, 0.0) ** 2) + min(max(u, v), 0.0) - r
    u = math.sqrt(a * a + c * c) - q[12]
    return math.sqrt(u * u + b * b) - q[13]


@njit(fastmath=True, cache=True)
def _punto(x, y, z, tipo, dato, op, k, mat, ini, usa):
    d, m = 99.0, -1
    for s in range(len(op)):
        if not usa[s]:
            continue
        e = 99.0
        for i in range(ini[s], ini[s + 1]):
            f = _prima(tipo[i], dato[i], x, y, z)
            if f < e:
                e = f
        if op[s] == PON:
            if e < d:
                m = mat[s]
            if k[s] > 0 and d < 90:
                h = min(1.0, max(0.0, 0.5 + 0.5 * (e - d) / k[s]))
                d = e + (d - e) * h - k[s] * h * (1 - h)
            else:
                d = min(d, e)
        elif op[s] == QUITA:
            if k[s] > 0:
                h = min(1.0, max(0.0, 0.5 + 0.5 * (e + d) / k[s]))
                d = -e + (d + e) * h + k[s] * h * (1 - h)
            else:
                d = max(d, -e)
        elif e < 0:
            m = mat[s]
    return d, m


@njit(parallel=True, fastmath=True, cache=True)
def _campo(P, tipo, dato, op, k, mat, ini, usa):
    n = len(P)
    d, m = np.empty(n), np.empty(n, np.int64)
    for i in prange(n):
        d[i], m[i] = _punto(P[i, 0], P[i, 1], P[i, 2], tipo, dato, op, k, mat, ini, usa)
    return d, m


@njit(parallel=True, fastmath=True, cache=True)
def _llega(O, D, hasta, tipo, dato, op, k, mat, ini, usa):
    """Desde O hacia D, a cuánto está la superficie, o -1."""
    n = len(O)
    t = np.empty(n)
    for i in prange(n):
        s, hit = 0.0, False
        for _ in range(96):
            d, _m = _punto(O[i, 0] + D[i, 0] * s, O[i, 1] + D[i, 1] * s, O[i, 2] + D[i, 2] * s, tipo, dato, op, k, mat, ini, usa)
            if d < 0.01:
                hit = True
                break
            s += max(d * 0.85, 0.01)
            if s > hasta:
                break
        t[i] = s if hit else -1.0
    return t


@njit(parallel=True, fastmath=True, cache=True)
def _normal(P, e, tipo, dato, op, k, mat, ini, usa):
    n = len(P)
    g = np.empty((n, 3))
    for i in prange(n):
        x, y, z = P[i]
        a = _punto(x + e, y, z, tipo, dato, op, k, mat, ini, usa)[0] - _punto(x - e, y, z, tipo, dato, op, k, mat, ini, usa)[0]
        b = _punto(x, y + e, z, tipo, dato, op, k, mat, ini, usa)[0] - _punto(x, y - e, z, tipo, dato, op, k, mat, ini, usa)[0]
        c = _punto(x, y, z + e, tipo, dato, op, k, mat, ini, usa)[0] - _punto(x, y, z - e, tipo, dato, op, k, mat, ini, usa)[0]
        q = math.sqrt(a * a + b * b + c * c) + 1e-9
        g[i, 0], g[i, 1], g[i, 2] = a / q, b / q, c / q
    return g


@njit(fastmath=True, cache=True)
def _fundido(x, y, z, tipo, dato, op, k, mat, ini, usa, vecinas, funde):
    d = _punto(x, y, z, tipo, dato, op, k, mat, ini, usa)[0]
    e = _punto(x, y, z, tipo, dato, op, k, mat, ini, vecinas)[0]
    h = min(1.0, max(0.0, 0.5 + 0.5 * (e - d) / funde))
    return e + (d - e) * h - funde * h * (1 - h)


@njit(parallel=True, fastmath=True, cache=True)
def _normal_fundida(P, e, tipo, dato, op, k, mat, ini, usa, vecinas, funde):
    """Hacia dónde mira cada punto, como si la pieza se fundiera con las vecinas: así no se nota dónde se cortan.
    @return las normales y cuánto cuentan las vecinas ahí: nada en lo que queda metido dentro de otra, que solo se ve al moverse"""
    n = len(P)
    g, cerca = np.empty((n, 3)), np.empty(n)
    for i in prange(n):
        x, y, z = P[i]
        hondo = _punto(x, y, z, tipo, dato, op, k, mat, ini, vecinas)[0]
        t = min(1.0, max(0.0, 1 + hondo / funde))
        t = t * t * (3 - 2 * t)
        cerca[i] = t
        for v in range(3):
            dx, dy, dz = e * (v == 0), e * (v == 1), e * (v == 2)
            sola = _punto(x + dx, y + dy, z + dz, tipo, dato, op, k, mat, ini, usa)[0] - _punto(x - dx, y - dy, z - dz, tipo, dato, op, k, mat, ini, usa)[0]
            junta = 0.0
            if t > 0:
                junta = _fundido(x + dx, y + dy, z + dz, tipo, dato, op, k, mat, ini, usa, vecinas, funde) - _fundido(x - dx, y - dy, z - dz, tipo, dato, op, k, mat, ini, usa, vecinas, funde)
            g[i, v] = sola * (1 - t) + junta * t
        q = math.sqrt(g[i, 0] ** 2 + g[i, 1] ** 2 + g[i, 2] ** 2) + 1e-9
        g[i, 0] /= q
        g[i, 1] /= q
        g[i, 2] /= q
    return g, cerca


@njit(parallel=True, fastmath=True, cache=True)
def _hueco(P, N, alcance, tipo, dato, op, k, mat, ini, usa):
    """Cuánto cielo ve cada punto, de 0 a 1: se sale en varias direcciones y se mira cuánto se aleja de la figura."""
    dirs = np.array(((0.0, 0.0, 1.0), (0.75, 0.0, 0.66), (-0.37, 0.65, 0.66), (-0.37, -0.65, 0.66), (-0.9, 0.0, 0.43), (0.45, 0.78, 0.43), (0.45, -0.78, 0.43)))
    n = len(P)
    o = np.empty(n)
    for i in prange(n):
        nx, ny, nz = N[i]
        if abs(ny) < 0.9:
            tx, ty, tz = nz, 0.0, -nx
        else:
            tx, ty, tz = 0.0, -nz, ny
        q = math.sqrt(tx * tx + ty * ty + tz * tz)
        tx, ty, tz = tx / q, ty / q, tz / q
        bx, by, bz = ny * tz - nz * ty, nz * tx - nx * tz, nx * ty - ny * tx
        suma, peso = 0.0, 0.0
        # Lo que queda dentro de la figura, como un corte, se mide desde donde está: si no, saldría negro.
        aqui = min(0.0, _punto(P[i, 0], P[i, 1], P[i, 2], tipo, dato, op, k, mat, ini, usa)[0])
        for j in range(len(dirs)):
            a, b, c = dirs[j]
            dx, dy, dz = tx * a + bx * b + nx * c, ty * a + by * b + ny * c, tz * a + bz * b + nz * c
            # El cielo cuenta más que el suelo.
            w = c * (1.0 + 0.55 * dy)
            libre = 1.0
            for paso in (0.18, 0.45, 1.0):
                h = alcance * paso
                d = _punto(P[i, 0] + nx * 0.1 + dx * h, P[i, 1] + ny * 0.1 + dy * h, P[i, 2] + nz * 0.1 + dz * h, tipo, dato, op, k, mat, ini, usa)[0]
                libre = min(libre, max(0.0, (d - aqui) / (h * c * 0.9 + 0.05)))
            suma += w * min(1.0, libre)
            peso += w
        o[i] = suma / peso
    return o


# --- Ruidos, para pintar ------------------------------------------------------------------------------------------------
@njit(fastmath=True, cache=True)
def _azar(i, j, k, s):
    h = (i * 374761393 + j * 668265263 + k * 2147483647 + s * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = (h ^ (h >> 16)) * 2246822519 & 0xFFFFFFFF
    return ((h ^ (h >> 15)) & 0xFFFFFF) / 16777215.0


@njit(parallel=True, fastmath=True, cache=True)
def _ruido(P, octavas, s):
    n = len(P)
    r = np.zeros(n)
    for q in prange(n):
        a, f, v, t = 0.5, 1.0, 0.0, 0.0
        for o in range(octavas):
            x, y, z = P[q, 0] * f + 31.7 * o, P[q, 1] * f + 17.3 * o, P[q, 2] * f + 9.1 * o
            i, j, k = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
            x, y, z = x - i, y - j, z - k
            x, y, z = x * x * (3 - 2 * x), y * y * (3 - 2 * y), z * z * (3 - 2 * z)
            c = 0.0
            for di in range(2):
                for dj in range(2):
                    for dk in range(2):
                        c += _azar(i + di, j + dj, k + dk, s) * (x if di else 1 - x) * (y if dj else 1 - y) * (z if dk else 1 - z)
            v += a * c
            t += a
            a *= 0.5
            f *= 2.03
        r[q] = v / t
    return r


@njit(parallel=True, fastmath=True, cache=True)
def _celdas(P, s):
    """De un reparto al azar en celdas: la distancia a la semilla más cercana, a la segunda y un número propio de la celda."""
    n = len(P)
    r = np.empty((n, 3))
    for q in prange(n):
        x, y, z = P[q]
        i, j, k = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
        a, b, cual = 9.0, 9.0, 0.0
        for di in range(-1, 2):
            for dj in range(-1, 2):
                for dk in range(-1, 2):
                    u, v, w = i + di, j + dj, k + dk
                    dx, dy, dz = u + _azar(u, v, w, s) - x, v + _azar(u, v, w, s + 1) - y, w + _azar(u, v, w, s + 2) - z
                    d = dx * dx + dy * dy + dz * dz
                    if d < a:
                        b, a, cual = a, d, _azar(u, v, w, s + 3)
                    elif d < b:
                        b = d
        r[q, 0], r[q, 1], r[q, 2] = math.sqrt(a), math.sqrt(b), cual
    return r


def _plano(P):
    return np.ascontiguousarray(np.reshape(P, (-1, 3)), dtype=np.float64)


def ruido(P, lado, octavas=3, s=0):
    """Manchas suaves, de 0 a 1. @param lado lo que miden, en píxeles; puede ser distinto en cada eje"""
    P = np.asarray(P, float)
    return _ruido(_plano(P / np.array(lado, float)), octavas, s).reshape(P.shape[:-1])


def celdas(P, lado, s=0):
    """@return distancia a la semilla más cercana, a la segunda y un número de 0 a 1 por celda"""
    P = np.asarray(P, float)
    r = _celdas(_plano(P / np.array(lado, float)), s)
    return tuple(r[:, i].reshape(P.shape[:-1]) for i in range(3))


def tono(a, b, t):
    """De un color a otro."""
    t = np.clip(t, 0, 1)[..., None]
    return np.array(a, float) * (1 - t) + np.array(b, float) * t


def tonos(t, *paradas):
    """Un degradado con varias paradas: (0, color), (0.4, color)…"""
    x = [p for p, _ in paradas]
    return np.stack([np.interp(t, x, [c[i] for _, c in paradas]) for i in range(3)], -1)


def suave(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# --- La luz ---------------------------------------------------------------------------------------------------------------
#: De dónde viene la luz principal: de arriba y de delante. La criatura gira, así que por los dos lados se ve igual.
LUZ = unitario((0, 0.80, -0.46))
REFLEJO = unitario(LUZ + unitario((0, 0.25, -1)))


def iluminar(c, n, hueco, filo, m):
    """Sombras algo frías y luces algo cálidas, como pintadas a mano. @param hueco cuánto cielo ve @param filo de -1, en un pliegue, a 1, en una arista"""
    if m.get("luz"):
        return c * (0.92 + 0.10 * n[..., 1:2])
    lado = np.stack((-np.abs(n[..., 0]) * 0.55, n[..., 1], n[..., 2]), -1)
    directa = np.clip(lado @ LUZ, 0, 1) + 0.16 * np.abs(n[..., 0])
    cielo = 0.5 + 0.5 * n[..., 1]
    hondo = 1 - (1 - hueco) * m.get("hondo", 1.0)
    metal = m.get("metal", 0)
    f = (0.34 + 0.30 * cielo) * hondo + (0.56 + 0.2 * metal) * directa * (0.45 + 0.55 * hondo)
    f = f - metal * 0.16 * np.exp(-(((n[..., 1] + 0.1) / 0.22) ** 2))
    f = f * (1 + m.get("filo", 0.30) * np.where(filo > 0, filo, filo * 1.1))
    frio = np.clip(0.85 - f, 0, 1)[..., None]
    salida = c * f[..., None] * 1.12 * (1 + frio * np.array((-0.10, -0.06, 0.13))) + np.clip(f - 0.95, 0, 1)[..., None] * np.array((26, 20, 8))
    r = m.get("brillo", 0) * np.clip(lado @ REFLEJO, 0, 1) ** m.get("fino", 18) * (0.35 + 0.65 * hondo)
    return salida + 255 * r[..., None] * np.array(m.get("reflejo", (1, 1, 1)))


# --- El molde ---------------------------------------------------------------------------------------------------------------
class Molde:
    def __init__(self, paleta, px=3.2, hondo=7.0):
        """@param paleta material -> dict(c, pinta, bulto, brillo, fino, metal, luz, filo, hondo): pinta(P, N) da un color o un aclarado, y bulto(P), lo que sobresale cada punto, para los pliegues y las escamas
        @param px puntos del dibujo por píxel de modelo @param hondo hasta dónde se nota que algo cercano tapa la luz"""
        self.paleta, self.px, self.hondo = paleta, px, hondo
        self.materiales = list(paleta)
        #: Cuánto se funde cada pieza con las vecinas, cuánto cuenta la sombra de las demás y qué partes no se funden con nada.
        self.funde, self.ajena, self.sueltas = 3.0, 0.4, set()
        self.tipo, self.dato, self.op, self.k, self.mat, self.ini, self.parte = [], [], [], [], [], [0], []
        #: Lo que sale: por cada pieza, sus caras, con el origen en su articulación.
        self.piezas, self.ejes = {}, {}
        self.pieza("", (0, 0, 0))
        self._o, self._g, self._s = np.zeros(3), np.eye(3), 1.0
        self._hecho = None

    def pieza(self, nombre, eje):
        """Desde ahora las caras son de esta pieza. La escultura es una sola, así que donde se juntan dos piezas casan la forma, el dibujo y las sombras.
        @param eje dónde está su articulación"""
        self.piezas.setdefault(nombre, Liso(self.px))
        self.ejes[nombre] = np.array(eje, float)
        self.liso, self._eje = self.piezas[nombre], self.ejes[nombre]
        return self

    # --- Dónde se trabaja ---------------------------------------------------------------------------------------------------

    def en(self, lugar=(0, 0, 0), g=None, escala=1.0):
        """Lo que se haga con lo que devuelve queda puesto en ese sitio, con ese giro y ese tamaño."""
        return _Dentro(self, lugar, g, escala)

    def _p(self, p):
        return self._o + self._g @ (np.array(p, float) * self._s)

    def _con_giro(self, c, g):
        return (*self._p(c), *(self._g @ (np.eye(3) if g is None else g)).ravel())

    # --- Formas: cada una es una lista de piezas sencillas ---------------------------------------------------------------------

    def bola(self, c, r, g=None):
        r = np.ones(3) * np.array(r, float) * self._s
        return [(BOLA, (*self._con_giro(c, g), *r, 0))]

    def hueso(self, a, b, ra, rb=None):
        return [(HUESO, (*self._p(a), *self._p(b), ra * self._s, (ra if rb is None else rb) * self._s))]

    def tubo(self, puntos, radios):
        radios = radios if hasattr(radios, "__len__") else [radios] * len(puntos)
        return [q for i in range(len(puntos) - 1) for q in self.hueso(puntos[i], puntos[i + 1], radios[i], radios[i + 1])]

    def curva(self, puntos, radios, n=12):
        """Un tubo que pasa por esos puntos sin codos."""
        radios = radios if hasattr(radios, "__len__") else [radios] * len(puntos)
        q = curva(np.column_stack((np.array(puntos, float), radios)), n)
        return self.tubo(q[:, :3], np.maximum(q[:, 3], 0.05))

    def bloque(self, c, medio, canto=0.0, g=None):
        return [(BLOQUE, (*self._con_giro(c, g), *(np.array(medio, float) * self._s), canto * self._s))]

    def disco(self, c, r, medio, canto=0.0, g=None):
        """Un cilindro con el eje en su `y`."""
        return [(DISCO, (*self._con_giro(c, g), r * self._s, medio * self._s, 0, canto * self._s))]

    def aro(self, c, r, grueso, g=None):
        return [(ARO, (*self._con_giro(c, g), r * self._s, grueso * self._s, 0, 0))]

    # --- Juntarlas ---------------------------------------------------------------------------------------------------------------

    def _forma(self, op, piezas, material, suave, parte):
        for t, q in piezas:
            self.tipo.append(t)
            self.dato.append((*q, *([0.0] * (16 - len(q)))))
        self.op.append(op)
        self.k.append(suave * self._s)
        self.mat.append(self.materiales.index(material) if material else -1)
        self.ini.append(len(self.tipo))
        self.parte.append(parte)
        self._hecho = None
        return self

    def pon(self, piezas, material, suave=0.0, parte=""):
        """@param suave cuánto se funde con lo que ya hay @param parte a qué malla pertenece; lo que no se envuelve se queda pintado en la que se diga"""
        return self._forma(PON, piezas, material, suave, parte)

    def quita(self, piezas, suave=0.0, parte=""):
        return self._forma(QUITA, piezas, None, suave, parte)

    def tinta(self, piezas, material, parte=""):
        """Cambia el material de lo que quede dentro, sin tocar la forma."""
        return self._forma(TINTA, piezas, material, 0, parte)

    def _listo(self):
        if self._hecho is None:
            self._hecho = (np.array(self.tipo, np.int64), np.array(self.dato, float), np.array(self.op, np.int64), np.array(self.k, float), np.array(self.mat, np.int64), np.array(self.ini, np.int64))
        return self._hecho

    def _usa(self, partes):
        return np.ones(len(self.op), bool) if partes is None else np.array([p in partes for p in self.parte])

    def distancia(self, P, partes=None):
        return _campo(_plano(P), *self._listo(), self._usa(partes))[0].reshape(np.shape(P)[:-1])

    # --- La malla ------------------------------------------------------------------------------------------------------------------

    def funda(self, parte, eje, lados=10, anillos=None, puntas="ab", arriba=(0, 1, 0), desde=0.0, lejos=60.0, con=(), crece=0.55, px=None, entre=None, sin=(), sale=3.0):
        """Envuelve una parte: anillos de vértices alrededor de un eje, ajustados a la forma, y una cara entre cada cuatro.
        @param eje por dónde pasa el centro, de un extremo a otro @param anillos cuántos, o en qué puntos del eje de 0 a 1 @param puntas qué extremos se cierran: en minúscula, con una sola cara; en mayúscula, en punta
        @param con otras partes que salen pintadas en esta malla @param crece cuánto se separan las aristas para que mida lo mismo que la redonda @param entre los grados del contorno que se hacen @param sin caras que no hacen falta: (anillo, lado)"""
        eje = np.array([self._p(p) for p in eje])
        t = 0.5 - 0.5 * np.cos(np.linspace(0.16, 1 - 0.16, 9 if anillos is None else anillos) * np.pi) if anillos is None or np.ndim(anillos) == 0 else np.array(anillos, float)
        fino = curva(eje, 200) if len(eje) > 2 else np.linspace(eje[0], eje[1], 200)
        u = np.linspace(0, 1, 200)
        centro = np.stack([np.interp(t, u, fino[:, k]) for k in range(3)], -1)
        va = np.gradient(fino, axis=0)
        va = np.stack([np.interp(t, u, va[:, k]) for k in range(3)], -1)
        va /= np.linalg.norm(va, axis=1, keepdims=True)
        lado, sobre = _marcos(va, self._g @ np.array(arriba, float))
        suyas = {parte} if isinstance(parte, str) else set(parte)
        usa = self._usa(suyas)
        entero = entre is None
        a = np.radians(desde) + (np.arange(lados) * 2 * np.pi / lados if entero else np.radians(np.linspace(*entre, lados + 1)))
        m = len(a)
        V = np.empty((len(t), m, 3))
        D = np.empty_like(V)
        for i in range(len(t)):
            D[i] = np.cos(a)[:, None] * lado[i] + np.sin(a)[:, None] * sobre[i]
        O = centro[:, None] + D * lejos
        h = _llega(_plano(O), _plano(-D), lejos * 1.0, *self._listo(), usa).reshape(len(t), m)
        r = np.where(h < 0, 0.05, lejos - h)
        r = r * (1 + (1 / math.cos((a[1] - a[0]) / 2) - 1) * crece)
        V = centro[:, None] + D * r[..., None]
        filas = [V[i] for i in range(len(t))]
        polos = [None, None]
        for cual, letra in enumerate("AB"):
            if letra not in puntas:
                continue
            i = 0 if cual == 0 else -1
            d = -va[0] if cual == 0 else va[-1]
            q = _llega(_plano(centro[i] + d * lejos), _plano(-d), lejos, *self._listo(), usa)[0]
            polos[cual] = centro[i] + d * (lejos - q if q >= 0 else 0.05)
        if polos[0] is not None:
            filas.insert(0, np.repeat(polos[0][None], m, 0))
        if polos[1] is not None:
            filas.append(np.repeat(polos[1][None], m, 0))
        M = np.stack(filas)
        N = _normal(_plano(M), 0.35, *self._listo(), usa).reshape(M.shape)
        return self._malla(M, N, entero, polos[0] is not None, polos[1] is not None, suyas | set(con), px, sale, sin, "".join(x for x in puntas if x in "ab"))

    def cuerno(self, puntos, radios, material, lados=5, anillos=5, suave=0.0, parte=None, puntas="b", arriba=(0, 1, 0), desde=0.0, aplasta=(1.0, 1.0), con=(), px=None, sale=1.2, curvo=True):
        """Un cuerno, un colmillo, una garra, un mechón o un tramo de pata: la forma y su malla, de una vez.
        @param puntas los extremos que se cierran @param aplasta lo que mide de lado y de alto respecto al radio"""
        radios = np.array(radios if hasattr(radios, "__len__") else [radios] * len(puntos), float)
        q = np.column_stack((np.array(puntos, float), radios))
        fino = curva(q, 24) if curvo and len(q) > 2 else np.stack([np.interp(np.linspace(0, len(q) - 1, 24), np.arange(len(q)), q[:, k]) for k in range(4)], -1)
        t = np.linspace(0, 1, anillos) if np.ndim(anillos) == 0 else np.array(anillos, float)
        u = np.linspace(0, 1, 24)
        p = np.stack([np.interp(t, u, fino[:, k]) for k in range(4)], -1)
        centro = np.array([self._p(x[:3]) for x in p])
        va = np.gradient(np.array([self._p(x[:3]) for x in fino]), axis=0)
        va = np.stack([np.interp(t, u, va[:, k]) for k in range(3)], -1)
        va /= np.maximum(np.linalg.norm(va, axis=1, keepdims=True), 1e-9)
        lado, sobre = _marcos(va, self._g @ np.array(arriba, float))
        parte = parte if parte is not None else f"cuerno{len(self.op)}"
        if aplasta == (1.0, 1.0):
            self.pon(self.tubo(fino[:, :3], np.maximum(fino[:, 3], 0.05)), material, suave, parte)
        else:  # una tira de bolas aplastadas
            forma = []
            for k in range(0, 24):
                i = int(np.argmin(np.abs(t - u[k])))
                g = np.stack((lado[i], sobre[i], va[i]), -1)
                r = max(fino[k, 3], 0.08) * self._s
                forma.append((BOLA, (*self._p(fino[k, :3]), *g.ravel(), r * aplasta[0], r * aplasta[1], r, 0)))
            self.pon(forma, material, suave, parte)
        a = np.radians(desde) + np.arange(lados) * 2 * np.pi / lados
        crece = 1 + (1 / math.cos(math.pi / lados) - 1) * 0.6
        D = np.cos(a)[None, :, None] * lado[:, None] * aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] * aplasta[1]
        M = centro[:, None] + D * np.maximum(p[:, 3], 0.05)[:, None, None] * crece * self._s
        n0 = np.cos(a)[None, :, None] * lado[:, None] / aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] / aplasta[1]
        N = n0 / np.linalg.norm(n0, axis=-1, keepdims=True)
        cierra = [x in puntas for x in "ab"]
        for cual, i in ((0, 0), (1, -1)):
            if not cierra[cual]:
                continue
            d = va[i] * (1 if cual else -1)
            if p[i, 3] < 0.45:  # acaba en punta: el último anillo es un punto
                M[i], N[i] = centro[i] + d * p[i, 3] * self._s, d
            else:
                fila = np.repeat((centro[i] + d * p[i, 3] * 0.55 * self._s)[None, None], lados, 1)
                nf = np.repeat(d[None, None], lados, 1)
                M, N = (np.concatenate((M, fila)), np.concatenate((N, nf))) if cual else (np.concatenate((fila, M)), np.concatenate((nf, N)))
        return self._malla(M, N, True, cierra[0], cierra[1], {parte} | set(con), px, sale)

    def _malla(self, M, N, entero, polo_a, polo_b, partes, px=None, sale=3.0, sin=(), tapas=""):
        m = M.shape[1]
        M = _aplanar(M, entero, polo_a, polo_b)
        if "a" in tapas:
            self.cara(list(M[0][::-1]), list(N[0][::-1]), partes, px, sale)
        if "b" in tapas:
            self.cara(list(M[-1]), list(N[-1]), partes, px, sale)
        for i in range(len(M) - 1):
            for j in range(m if entero else m - 1):
                if (i, j) in sin:
                    continue
                j1 = (j + 1) % m
                e, n = [M[i, j], M[i, j1], M[i + 1, j1], M[i + 1, j]], [N[i, j], N[i, j1], N[i + 1, j1], N[i + 1, j]]
                if polo_a and i == 0:
                    e, n = e[1:], n[1:]
                elif polo_b and i == len(M) - 2:
                    e, n = e[:3], n[:3]
                if len(e) == 4:
                    d = np.cross(e[2] - e[0], e[3] - e[1])
                    alabeo = abs((e[1] - e[0]) @ d) / max(np.linalg.norm(d), 1e-9)
                    if alabeo > 0.35:  # no hay forma de que quede plana: dos triángulos
                        corta = np.linalg.norm(e[2] - e[0]) < np.linalg.norm(e[3] - e[1])
                        for k in ((0, 1, 2), (0, 2, 3)) if corta else ((0, 1, 3), (1, 2, 3)):
                            self.cara([e[x] for x in k], [n[x] for x in k], partes, px, sale)
                        continue
                self.cara(e, n, partes, px, sale)
        return self

    def cara(self, esquinas, normales, partes, px=None, sale=3.0):
        """Una cara de tres o cuatro esquinas, en sentido contrario al reloj vistas desde fuera, con el dibujo de lo que envuelve."""
        q, nq = [np.array(p, float) for p in esquinas], np.array(normales, float)
        c, n = np.mean(q, 0), np.zeros(3)
        for p, r in zip(q, [*q[1:], q[0]]):
            n += np.cross(p - c, r - c)
        if np.linalg.norm(n) < 1e-6:
            return self
        n = unitario(n)
        if n @ nq.mean(0) < 0:
            q, nq, n = q[::-1], nq[::-1], -n
        if len(q) > 4:  # una tapa: el centro mira hacia donde mira la cara
            nq = nq * 0.6 + n * 0.4
        px = px or self.px
        plano0 = None
        mejor = None
        for p, r in zip(q, [*q[1:], q[0]]):  # el rectángulo más pequeño de los que se apoyan en uno de sus lados
            u = r - p
            u = u - n * (u @ n)
            if np.linalg.norm(u) < 1e-6:
                continue
            u = unitario(u)
            v = np.cross(u, n)
            plano = np.array([((p - c) @ u, (p - c) @ v) for p in q])
            area = np.prod(plano.max(0) - plano.min(0))
            if mejor is None or area < mejor[0] - 1e-6:
                mejor = area, u, v, plano
        _, u, v, plano = mejor
        margen = 0.72 / px
        # Cada lado sale un poco, para que entre dos caras no quede una rendija.
        crece = _ensancha(plano, margen)
        (x0, y0), (x1, y1) = crece.min(0), crece.max(0)
        ancho, alto = x1 - x0, y1 - y0
        area = abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(crece, [*crece[1:], crece[0]]))) / 2
        recto = area > 0.985 * ancho * alto
        w, h = max(1, round(ancho * px)), max(1, round(alto * px))
        A, B = np.meshgrid(x0 + (np.arange(w) + 0.5) / w * ancho, y0 + (np.arange(h) + 0.5) / h * alto)
        hay = np.ones(A.shape, bool) if recto else relleno([[tuple(p) for p in crece]], A, B)
        if not hay.any():
            return self
        A, B = A[hay], B[hay]
        N = (_pesos(plano, A, B)[..., None] * nq).sum(-2)
        N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-9)
        color, da = self.pintar(c + A[:, None] * u + B[:, None] * v, N, partes, sale)
        im, brilla = np.zeros((h, w, 4)), np.zeros((h, w), bool)
        im[:] = (*color.mean(0), 0)
        im[hay, :3], im[hay, 3], brilla[hay] = color, 255, da
        self._guarda(c + u * (x0 + x1) / 2 + v * (y0 + y1) / 2 - self._eje, u, v, n, ancho, alto, im, brilla & hay, hay)
        return self

    def _guarda(self, centro, u, v, n, ancho, alto, im, brilla, hay):
        h, w = hay.shape
        entera = brilla.sum() > 0.9 * hay.sum()
        self.liso.caras.append(dict(c=centro, u=u, v=v, ancho=ancho, alto=alto, im=im, luz=bool(entera)))
        if brilla.any() and not entera:  # lo que da luz, en otra cara encima
            fy, fx = np.where(brilla)
            a, b, e, f = fx.min(), fx.max() + 1, fy.min(), fy.max() + 1
            im = im[e:f, a:b].copy()
            im[~brilla[e:f, a:b], 3] = 0
            self.liso.caras.append(dict(c=centro + n * 0.03 + u * ((a + b) / 2 / w - 0.5) * ancho + v * ((e + f) / 2 / h - 0.5) * alto, u=u, v=v, ancho=(b - a) / w * ancho, alto=(f - e) / h * alto, im=im, luz=True))

    def flecos(self, linea, hacia, alto, color, tramos=4, mechon=3.0, echado=0.0, raiz=0.25, dos=True, px=None, semilla=1, luz=None, hondo=0.55):
        """Pelo suelto: una tira recortada en mechones, que se ve por los dos lados.
        @param linea por dónde nace @param hacia hacia dónde crece: un vector o una función de 0 a 1 @param alto lo que mide, o una función @param color (altura de 0 a 1, hebra de 0 a 1) -> color
        @param mechon lo ancho que es cada uno @param echado cuánto se tumban a lo largo de la línea @param raiz hasta dónde es una tira entera @param hondo lo oscura que es la raíz"""
        px = px or self.px
        fino = curva(np.array([self._p(p) for p in linea]), 120) if len(linea) > 2 else np.linspace(self._p(linea[0]), self._p(linea[1]), 120)
        largo = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(fino, axis=0), axis=1))))
        en = lambda x: np.stack([np.interp(x, largo, fino[:, k]) for k in range(3)], -1)
        dir_ = hacia if callable(hacia) else lambda t: np.array(hacia, float)
        mide = alto if callable(alto) else lambda t: alto
        azar = np.random.default_rng(semilla)
        n = max(1, round(largo[-1] / (mechon * self._s)))
        toca, tuerce, brilla = azar.uniform(0.66, 1.0, n + 2), azar.uniform(-0.35, 0.35, n + 2), azar.uniform(0.86, 1.1, n + 2)
        cortes = np.linspace(0, largo[-1], tramos + 1)
        H = max(mide(t) for t in np.linspace(0, 1, 12)) * self._s
        for a, b in zip(cortes, cortes[1:]):
            p0, p1 = en(a), en(b)
            t = (a + b) / 2 / largo[-1]
            d = unitario(self._g @ unitario(dir_(t)))
            x = unitario(p1 - p0)
            d = unitario(d - x * (d @ x) * 0.999)
            sobra = H * abs(echado) + 1.0
            ancho, h = np.linalg.norm(p1 - p0) + 2 * sobra, H
            w, hh = max(2, round(ancho * px)), max(2, round(h * px))
            A, B = np.meshgrid((np.arange(w) + 0.5) / w * ancho - sobra, (np.arange(hh) + 0.5) / hh * h)
            s0 = (a + A - echado * H * (B / H) ** 1.5) / largo[-1] * n
            i = np.clip(np.floor(s0).astype(int), -1, n)
            sube = B / np.maximum(np.interp(np.clip((a + A) / largo[-1], 0, 1), np.linspace(0, 1, 12), [mide(q) * self._s for q in np.linspace(0, 1, 12)]), 0.05)
            f = sube / toca[i]
            lado = (s0 - i - 0.5 - tuerce[i] * f * f) * 2
            hay = ((np.abs(lado) < 1.04 * np.clip(1 - np.clip((f - raiz) / (1 - raiz), 0, 1), 0, 1) ** 0.75) | (f < raiz)) & (f < 1) & (s0 > 0) & (s0 < n)
            # Cada trozo dibuja lo que nace en él.
            nace = (a + A - echado * H * (B / H) ** 1.5)
            hay &= (nace >= a) & (nace < b) if tramos > 1 else True
            if not hay.any():
                continue
            hebra = ruido(np.stack((s0 * mechon * 1.7, sube * 1.1, np.full_like(s0, semilla * 7.7)), -1), 1.0, 2, semilla)
            c = color(np.clip(sube, 0, 1), hebra) * (brilla[i] * (1 - hondo * (1 - np.clip(sube * 1.6, 0, 1)) ** 1.5) * (0.84 + 0.3 * hebra) * (1 - 0.22 * np.abs(lado)))[..., None]
            im = np.zeros((hh, w, 4))
            im[..., :3], im[..., 3] = np.clip(c * (0.80 + 0.30 * max(d[1], 0) if luz is None else luz), 0, 255), np.where(hay, 255, 0)
            im[~hay, :3] = im[hay][:, :3].mean(0)
            y, xx = np.where(hay)
            y0, y1, x0, x1 = y.min(), y.max() + 1, xx.min(), xx.max() + 1
            im = im[y0:y1, x0:x1]
            c0 = p0 + x * ((x0 + x1) / 2 / w * ancho - sobra) + d * ((y0 + y1) / 2 / hh * h)
            nz = np.cross(x, d)
            medida = dict(ancho=(x1 - x0) / w * ancho, alto=(y1 - y0) / hh * h, luz=False)
            # u × v mira hacia atrás: la cara se ve desde v × u.
            self.liso.caras.append(dict(c=c0 - self._eje, u=x, v=-d, im=im[::-1].copy(), **medida))
            if dos:
                self.liso.caras.append(dict(c=c0 - self._eje, u=-x, v=-d, im=im[::-1, ::-1].copy(), **medida))
            del nz
        return self

    def pintar(self, P, N, partes, sale=3.0):
        """El color de cada punto: se busca la superficie fina desde fuera y se pinta con su material, su relieve y su luz."""
        forma, listo, usa, todas = P.shape[:-1], self._listo(), self._usa(partes), self._usa(None)
        p, n = _plano(P), _plano(N)
        t = _llega(p + n * sale, -n, sale * 2.2, *listo, usa)
        p = np.where((t >= 0)[:, None], p + n * (sale - t)[:, None], p)
        _, m = _campo(p - n * 0.02, *listo, usa)
        vecinas = ~usa & np.array([x not in self.sueltas for x in self.parte])
        g, cerca = _normal_fundida(p, 0.28, *listo, usa, vecinas, self.funde) if vecinas.any() else (_normal(p, 0.28, *listo, usa), 1.0)
        # Algo de la normal de la malla, para que dos caras seguidas casen.
        g = g * 0.85 + n * 0.15
        g /= np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-9)
        # Lo que tapan las demás piezas cuenta menos: se mueven, y una sombra muy marcada se quedaría fuera de sitio.
        hueco = _hueco(p, n, self.hondo, *listo, usa)
        if (~usa).any():
            hueco = hueco * (1 - self.ajena * cerca * (1 - _hueco(p, n, self.hondo, *listo, todas)))
        e = 0.9
        filo = np.clip((_campo(p + g * e, *listo, usa)[0] + _campo(p - g * e, *listo, usa)[0]) * -0.9, -1, 1)
        filo = np.clip(filo + self._arista(p, g, listo, usa), -1, 1)
        color, brilla = np.zeros((len(p), 3)), np.zeros(len(p), bool)
        for i, nombre in enumerate(self.materiales):
            w = m == i
            if not w.any():
                continue
            q = self.paleta[nombre]
            pw, gw, fw, hw = p[w], g[w], filo[w], hueco[w]
            if q.get("bulto") is not None:
                alto, e = q["bulto"], 0.22
                r = np.stack([(alto(pw + x * e) - alto(pw - x * e)) / (2 * e) for x in np.eye(3)], -1)
                r = r - (r * gw).sum(-1, keepdims=True) * gw
                gw = gw - r
                gw /= np.maximum(np.linalg.norm(gw, axis=1, keepdims=True), 1e-9)
            c = np.ones((len(pw), 3)) * np.array(q["c"], float)
            if q.get("pinta") is not None:
                f = np.asarray(q["pinta"](pw, gw), float)
                c = f if f.ndim == 2 else c * f[:, None]
            color[w] = iluminar(c, gw, hw, fw, q)
            brilla[w] = bool(q.get("luz"))
        return np.clip(color, 0, 255).reshape(*forma, 3), brilla.reshape(forma)

    def _arista(self, p, g, listo, usa):
        """Dónde la forma se dobla hacia fuera, que es donde más le da la luz."""
        e, s = 1.1, np.zeros(len(p))
        t = np.cross(g, np.where(np.abs(g[:, 1:2]) < 0.9, (0.0, 1.0, 0.0), (1.0, 0.0, 0.0)))
        t /= np.maximum(np.linalg.norm(t, axis=1, keepdims=True), 1e-9)
        b = np.cross(g, t)
        for d in (t, -t, b, -b):
            s += _campo(p + d * e, *listo, usa)[0]
        return np.clip(s * 0.42 - 0.18, -1, 1)


class _Dentro:
    def __init__(self, m, lugar, g, escala):
        self.m, self.nuevo = m, (lugar, g, escala)

    def __enter__(self):
        m, (lugar, g, escala) = self.m, self.nuevo
        self.antes = m._o, m._g, m._s
        m._o, m._g, m._s = m._p(lugar), m._g if g is None else m._g @ g, m._s * escala
        return m

    def __exit__(self, *_):
        self.m._o, self.m._g, self.m._s = self.antes


def _marcos(va, arriba):
    """A los lados y por encima de una curva, en cada punto, sin que se retuerza de uno a otro."""
    lado, sobre = np.empty_like(va), np.empty_like(va)
    x = np.cross(arriba, va[0])
    x = unitario(x) if np.linalg.norm(x) > 0.05 else unitario(np.cross((0.0, 0.0, 1.0), va[0]) if abs(va[0][2]) < 0.9 else np.cross((1.0, 0.0, 0.0), va[0]))
    for i in range(len(va)):
        if i:
            eje, cos = np.cross(va[i - 1], va[i]), va[i - 1] @ va[i]
            x = x * cos + np.cross(eje, x) + eje * (eje @ x) / (1 + max(cos, -0.9))
        x = unitario(x - va[i] * (x @ va[i]))
        lado[i], sobre[i] = x, np.cross(va[i], x)
    return lado, sobre


def _aplanar(M, entero, polo_a, polo_b, vueltas=120):
    """Mueve un poco los vértices para que cada cara de cuatro quede plana: así casan sin rendijas."""
    antes, M = M, M.copy()
    # Como mucho, una parte de lo que mide el anillo: si no, los tubos muy doblados se deforman.
    tope = np.clip(np.linalg.norm(antes - antes.mean(1, keepdims=True), axis=-1).mean(1) * 0.16, 0.02, 0.8)[:, None, None]
    a, b = (1 if polo_a else 0), len(M) - (1 if polo_b else 0)
    if b - a < 2:
        return M
    for _ in range(vueltas):
        Q = M[a:b]
        s = np.roll(Q, -1, 1)
        p, q, r, t = Q[:-1], s[:-1], s[1:], Q[1:]
        n = np.cross(r - p, t - q)
        n /= np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-9)
        h = ((p + r - q - t) * n).sum(-1, keepdims=True) / 4
        if not entero:
            h[:, -1] = 0
        c, k = np.zeros_like(Q), np.zeros((*Q.shape[:2], 1))
        c[:-1] -= h * n
        c[:-1] += np.roll(h * n, 1, 1)
        c[1:] += h * n
        c[1:] -= np.roll(h * n, 1, 1)
        k[:-1] += 2
        k[1:] += 2
        M[a:b] = Q + c / k
        va = M - antes
        lejos = np.linalg.norm(va, axis=-1, keepdims=True)
        M = antes + va * np.minimum(1, tope / np.maximum(lejos, 1e-9))
    return M


def _ensancha(q, margen):
    """Un polígono convexo con cada lado un poco más afuera."""
    n, salen = len(q), []
    area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(q, [*q[1:], q[0]]))
    for i in range(n):
        a, b, c = q[i - 1], q[i], q[(i + 1) % n]
        d, e = b - a, c - b
        ld, le = np.linalg.norm(d), np.linalg.norm(e)
        if ld < 1e-6 or le < 1e-6:
            salen.append(b)
            continue
        s = 1 if area > 0 else -1
        nd, ne = np.array((d[1], -d[0])) / ld * s, np.array((e[1], -e[0])) / le * s
        m = nd + ne
        k = margen * 2 / max(m @ m, 0.9)
        salen.append(b + m * k)
    return np.array(salen)


def _pesos(q, x, y):
    """Cuánto cuenta cada esquina en cada punto (coordenadas de valor medio)."""
    d = np.stack([np.stack((a - x, b - y), -1) for a, b in q], -2)
    r = np.linalg.norm(d, axis=-1) + 1e-6
    sig = np.roll(d, -1, -2)
    rs = np.roll(r, -1, -1)
    cruz = d[..., 0] * sig[..., 1] - d[..., 1] * sig[..., 0]
    punto = (d * sig).sum(-1)
    tan = (r * rs - punto) / np.where(np.abs(cruz) < 1e-9, 1e-9, cruz)
    w = (np.roll(tan, 1, -1) + tan) / r
    s = w.sum(-1, keepdims=True)
    w = np.where(np.abs(s) < 1e-9, 1.0 / len(q), w / np.where(np.abs(s) < 1e-9, 1, s))
    w = np.clip(w, 0, 1)
    return w / np.maximum(w.sum(-1, keepdims=True), 1e-9)
