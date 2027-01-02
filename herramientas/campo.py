"""Las cuentas de molde.py: a qué distancia está cada punto de una forma, hacia dónde mira, cuánto cielo ve y los ruidos para pintar. Van aparte porque se compilan: así, tocar el molde no obliga a volver a hacerlo."""

import math

import numpy as np
from numba import njit, prange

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
