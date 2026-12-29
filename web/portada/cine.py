"""Luz de cine para las imágenes de la web: sol bajo, luz rebotada, niebla con rayos, reflejos y nubes con volumen.

Sigue la luz como los shaders del juego, pero sin prisas: por cada punto lanza varios rayos y suaviza el resultado.
Los colores se calculan en luz real y al final se pasan a pantalla. El cielo queda transparente, salvo la niebla iluminada.
"""
import math
import sys
from pathlib import Path

import numpy as np
from numba import njit, prange
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "herramientas/ciudad"))
from visor import _rayo  # noqa: E402

NORMALES = np.array([[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]], np.float64)
HOJA, CRISTAL, LAMPARA, VELO = 2, -1, 1, -2


def unidad(v):
    return np.array(v, float) / np.linalg.norm(v)


# sol: hacia dónde está. color: de su luz. cenit, horizonte y brillo: del cielo. niebla: espesor. foco: cuánto mandan las farolas. viveza: del color.
# haces: de dónde salen en la imagen (de 0 a 1, puede ser fuera) y su fuerza.
LUCES = {
    "manana": dict(sol=unidad((-0.86, 0.42, 0.22)), color=(13.5, 12.0, 9.8), cenit=(0.02, 0.22, 1.05), horizonte=(0.42, 1.05, 1.9), brillo=(1.0, 1.0, 0.8), niebla=0.0046, foco=0.9, exposicion=0.215, viveza=1.16, haces=(0.02, -0.15, 0.58)),
    "noche": dict(sol=unidad((0.45, 0.5, 0.74)), color=(0.55, 0.8, 1.45), cenit=(0.004, 0.014, 0.07), horizonte=(0.03, 0.075, 0.22), brillo=(0.02, 0.03, 0.05), niebla=0.0032, foco=0.5, exposicion=0.42, viveza=1.12, haces=(0.9, -0.12, 0.3)),
    "dia": dict(sol=unidad((0.55, 0.72, 0.38)), color=(7.0, 6.3, 5.2), cenit=(0.42, 0.66, 1.15), horizonte=(0.80, 0.95, 1.10), brillo=(0.3, 0.3, 0.2), niebla=0.0, foco=0.12, exposicion=0.27, viveza=0.92, haces=None),
}
# El mismo cielo con el sol al suroeste, para ver con luz las fachadas que miran al sur.
LUCES["tarde"] = {**LUCES["manana"], "sol": unidad((-0.42, 0.50, 0.62))}
# Y con el sol al noroeste, para la cara norte de la noria. En el juego nunca está ahí.
LUCES["norte"] = {**LUCES["manana"], "sol": unidad((-0.42, 0.62, -0.40)), "color": (10.0, 8.9, 7.3)}


@njit(fastmath=True)
def _azar(s):
    s ^= (s << np.uint64(13)) & np.uint64(0xFFFFFFFFFFFFFFFF)
    s ^= s >> np.uint64(7)
    s ^= (s << np.uint64(17)) & np.uint64(0xFFFFFFFFFFFFFFFF)
    return s, float(s >> np.uint64(11)) / 9007199254740992.0


@njit(fastmath=True)
def _cielo(dx, dy, dz, sol, cenit, horizonte, brillo):
    h = max(0.0, min(1.0, dy)) ** 0.55
    c = max(0.0, dx * sol[0] + dy * sol[1] + dz * sol[2])
    q = 0.55 * c**4 + 1.6 * c**40
    s = 0.35 if dy < 0 else 1.0
    return (
        s * (horizonte[0] * (1 - h) + cenit[0] * h + brillo[0] * q),
        s * (horizonte[1] * (1 - h) + cenit[1] * h + brillo[1] * q),
        s * (horizonte[2] * (1 - h) + cenit[2] * h + brillo[2] * q),
    )


@njit(fastmath=True)
def _suavizar(V, x, y, z):
    """Valor de V en un punto, mezclando los ocho bloques de alrededor."""
    nx, ny, nz = V.shape
    i0, j0, k0 = int(math.floor(x - 0.5)), int(math.floor(y - 0.5)), int(math.floor(z - 0.5))
    fx, fy, fz, suma = x - 0.5 - i0, y - 0.5 - j0, z - 0.5 - k0, 0.0
    for q in range(8):
        qx, qy, qz = q & 1, q >> 1 & 1, q >> 2
        if 0 <= i0 + qx < nx and 0 <= j0 + qy < ny and 0 <= k0 + qz < nz:
            suma += (fx if qx else 1 - fx) * (fy if qy else 1 - fy) * (fz if qz else 1 - fz) * V[i0 + qx, j0 + qy, k0 + qz]
    return suma


@njit(fastmath=True)
def _que(W, clase, x, y, z):
    nx, ny, nz = W.shape
    i, j, k = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
    return clase[W[i, j, k]] if 0 <= i < nx and 0 <= j < ny and 0 <= k < nz else 0


@njit(fastmath=True)
def _sol_llega(W, x, y, z, s, M):
    return _rayo(W, x, y, z, s[0], s[1], s[2], 170.0, *M, True)[0] < 0


@njit(fastmath=True)
def _rebote(W, x, y, z, dx, dy, dz, lejos, sol, color, cenit, horizonte, brillo, luz, foco, clase, N, M):
    """Lo que se ve desde un punto en una dirección, con luz sencilla: sirve para la luz rebotada y los reflejos."""
    t, r, g, b, cara, _ = _rayo(W, x, y, z, dx, dy, dz, lejos, *M, False)
    if t < 0:
        return _cielo(dx, dy, dz, sol, cenit, horizonte, brillo)
    r, g, b = (r / 255) ** 2.2, (g / 255) ** 2.2, (b / 255) ** 2.2
    px, py, pz = x + t * dx, y + t * dy, z + t * dz
    if _que(W, clase, px + dx * 2e-3, py + dy * 2e-3, pz + dz * 2e-3) == LAMPARA:
        return 5.0 * foco * r, 3.6 * foco * g, 2.0 * foco * b
    n = N[cara]
    px, py, pz = px + n[0] * 3e-3, py + n[1] * 3e-3, pz + n[2] * 3e-3
    c = n[0] * sol[0] + n[1] * sol[1] + n[2] * sol[2]
    if c > 0 and not _sol_llega(W, px, py, pz, sol, M):
        c = 0.0
    c = max(c, 0.0)
    L = (_suavizar(luz, px, py, pz) / 15) ** 2.2 * 2.2 * foco
    a = 0.45
    return r * (c * color[0] + a * cenit[0] * 1.6 + L), g * (c * color[1] + a * cenit[1] * 1.3 + 0.6 * L), b * (c * color[2] + a * cenit[2] + 0.26 * L)


@njit(parallel=True, fastmath=True)
def _trazar(W, S, o, F, R, U, tan, sol, color, cenit, horizonte, brillo, niebla, foco, cristal, luz, clase, agua_y, N, M, base, luces, directo, vapor, guia):
    alto, ancho = base.shape[:2]
    for j in prange(alto):
        for i in range(ancho):
            s = np.uint64((j * 1973 + i * 9277 + 26699) | 1) * np.uint64(6364136223846793005)
            s |= np.uint64(1)
            for _ in range(4):
                s, u = _azar(s)
            for m in range(S):
                s, u = _azar(s)
                s, v = _azar(s)
                a, b = (2 * (i + u) / ancho - 1) * tan * ancho / alto, (1 - 2 * (j + v) / alto) * tan
                dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
                n = math.sqrt(dx * dx + dy * dy + dz * dz)
                dx, dy, dz = dx / n, dy / n, dz / n
                # Primer impacto; el cristal blanco deja ver lo de dentro.
                t, velo, que = 0.0, 0.0, 0
                while True:
                    h, r, g, bl, cara, agua = _rayo(W, o[0] + t * dx, o[1] + t * dy, o[2] + t * dz, dx, dy, dz, 6000.0, *M, False)
                    t = t + h if h >= 0 else -1.0
                    if t < 0:
                        break
                    que = _que(W, clase, o[0] + t * dx + dx * 2e-3, o[1] + t * dy + dy * 2e-3, o[2] + t * dz + dz * 2e-3)
                    if que != VELO or velo > 0.6:
                        break
                    velo += (1 - velo) * cristal * (1.0 if cara == 1 else 0.6)
                    t += 0.9
                # Sol con algo de tamaño: las sombras se difuminan con la distancia.
                s, u = _azar(s)
                s, v = _azar(s)
                s, w = _azar(s)
                q = 0.022
                sx, sy, sz = sol[0] + q * (u - 0.5), sol[1] + q * (v - 0.5), sol[2] + q * (w - 0.5)
                hacia = (sx, sy, sz)

                if niebla > 0:
                    # Niebla: por el camino, cada trozo que ve el sol brilla. Eso dibuja los rayos.
                    fin = min(t if t >= 0 else 330.0, 330.0)
                    c = dx * sol[0] + dy * sol[1] + dz * sol[2]
                    fase = 0.24 + 0.60 * 0.25 * (1 - 0.36) / (1 + 0.36 - 2 * 0.6 * c) ** 1.5
                    pasos = 4
                    s, u = _azar(s)
                    resta, vr, vg, vb = 1.0, 0.0, 0.0, 0.0
                    for k in range(pasos):
                        e0, e1 = k / pasos, (k + 1) / pasos
                        f0, f1 = fin * e0 * e0, fin * e1 * e1
                        f = f0 + (f1 - f0) * u
                        x, y, z = o[0] + f * dx, o[1] + f * dy, o[2] + f * dz
                        d = niebla * math.exp(-max(0.0, y - agua_y) / 46) * (f1 - f0)
                        paso = math.exp(-d)
                        ve = 1.0 if _sol_llega(W, x, y, z, hacia, M) else 0.0
                        L = (_suavizar(luz, x, y, z) / 15) ** 2 * 1.4 * foco
                        gana = resta * (1 - paso)
                        vr += gana * (ve * fase * color[0] * 0.52 + 0.05 * horizonte[0] + L)
                        vg += gana * (ve * fase * color[1] * 0.52 + 0.08 * horizonte[1] + 0.62 * L)
                        vb += gana * (ve * fase * color[2] * 0.52 + 0.20 * horizonte[2] + 0.28 * L)
                        resta *= paso
                    vapor[j, i, 0] += vr
                    vapor[j, i, 1] += vg
                    vapor[j, i, 2] += vb
                    vapor[j, i, 3] += resta
                else:
                    vapor[j, i, 3] += 1.0

                if velo > 0:
                    cr, cg, cb = _cielo(dx * 0.2, 0.7, -dz * 0.6, sol, cenit, horizonte, brillo)
                    directo[j, i, 0] += velo * (cr + 0.3 * color[0])
                    directo[j, i, 1] += velo * (cg + 0.3 * color[1])
                    directo[j, i, 2] += velo * (cb + 0.3 * color[2])
                    directo[j, i, 3] += velo
                if t < 0:
                    continue
                resto = 1 - velo
                r, g, bl = (r / 255) ** 2.2, (g / 255) ** 2.2, (bl / 255) ** 2.2
                x, y, z = o[0] + t * dx, o[1] + t * dy, o[2] + t * dz

                espejo, ex, ey, ez, nx, ny, nz = 0.0, x, y, z, 0.0, 1.0, 0.0
                if agua > 0 and dy < 0:
                    # Agua: la superficie refleja más cuanto más de lado se mira, con ondas pequeñas.
                    h = (agua_y - o[1]) / dy
                    if not 0 < h <= t + 1.5:
                        h = t
                    ex, ez = o[0] + h * dx, o[2] + h * dz
                    ey = o[1] + h * dy + 0.02
                    nx = 0.035 * (math.sin(ex * 2.1 + ez * 0.7) + math.sin(ez * 3.7 - ex * 1.3))
                    nz = 0.035 * (math.sin(ez * 2.3 - ex * 0.9) + math.sin(ex * 3.1 + ez * 1.9))
                    espejo = 0.05 + 0.95 * (1 - min(1.0, -dy)) ** 4
                    q = min(agua, 0.8)
                    r, g, bl = r * (1 - q) + 0.010 * q, g * (1 - q) + 0.055 * q, bl * (1 - q) + 0.115 * q
                elif que == CRISTAL:
                    nx, ny, nz = N[cara]
                    c = abs(dx * nx + dy * ny + dz * nz)
                    espejo = 0.14 + 0.80 * (1 - c) ** 4
                    ex, ey, ez = x + nx * 4e-3, y + ny * 4e-3, z + nz * 4e-3
                if espejo > 0:
                    c = 2 * (dx * nx + dy * ny + dz * nz)
                    mx, my, mz = dx - c * nx, dy - c * ny, dz - c * nz
                    n = math.sqrt(mx * mx + my * my + mz * mz)
                    er, eg, eb = _rebote(W, ex, ey, ez, mx / n, my / n, mz / n, 260.0, sol, color, cenit, horizonte, brillo, luz, foco, clase, N, M)
                    directo[j, i, 0] += resto * espejo * er
                    directo[j, i, 1] += resto * espejo * eg
                    directo[j, i, 2] += resto * espejo * eb
                    r, g, bl = r * (1 - espejo), g * (1 - espejo), bl * (1 - espejo)
                directo[j, i, 3] += resto

                if que == LAMPARA:
                    q = resto * (0.9 + 5.5 * foco)
                    directo[j, i, 0] += q * r
                    directo[j, i, 1] += q * 0.74 * g
                    directo[j, i, 2] += q * 0.42 * bl
                    continue

                nx, ny, nz = N[cara]
                x, y, z = x + nx * 3e-3, y + ny * 3e-3, z + nz * 3e-3
                c, lr, lg, lb = nx * sx + ny * sy + nz * sz, 0.0, 0.0, 0.0
                if que == HOJA and c < 0.35:
                    # Las hojas a contraluz se encienden.
                    if _sol_llega(W, x + sx * 1.3, y + sy * 1.3, z + sz * 1.3, hacia, M):
                        c = 0.42
                        lr, lg, lb = 0.95 * c * color[0], 1.15 * c * color[1], 0.7 * c * color[2]
                elif c > 0 and _sol_llega(W, x, y, z, hacia, M):
                    lr, lg, lb = c * color[0], c * color[1], c * color[2]
                # Luz rebotada: un rayo al azar por muestra.
                s, u = _azar(s)
                s, v = _azar(s)
                a, h = 2 * math.pi * u, 2 * v - 1
                q = math.sqrt(max(0.0, 1 - h * h))
                gx, gy, gz = nx + q * math.cos(a), ny + h, nz + q * math.sin(a)
                n = math.sqrt(gx * gx + gy * gy + gz * gz) + 1e-9
                er, eg, eb = _rebote(W, x, y, z, gx / n, gy / n, gz / n, 70.0, sol, color, cenit, horizonte, brillo, luz, foco, clase, N, M)
                L = (_suavizar(luz, x, y, z) / 15) ** 2.0 * 5.0 * foco
                base[j, i, 0] += resto * r
                base[j, i, 1] += resto * g
                base[j, i, 2] += resto * bl
                luces[j, i, 0] += resto * (lr + min(er, 6.0) + L)
                luces[j, i, 1] += resto * (lg + min(eg, 6.0) + 0.62 * L)
                luces[j, i, 2] += resto * (lb + min(eb, 6.0) + 0.27 * L)
                luces[j, i, 3] += resto
                guia[j, i, 0] += nx
                guia[j, i, 1] += ny
                guia[j, i, 2] += nz
                guia[j, i, 3] += t


@njit(parallel=True, fastmath=True)
def _limpiar(A, G, paso, dureza):
    """Quita el grano de la luz sin cruzar aristas: solo mezcla puntos de la misma cara y a parecida distancia."""
    alto, ancho = A.shape[:2]
    sal = np.empty_like(A)
    pesos = np.array([0.0625, 0.25, 0.375, 0.25, 0.0625])
    for j in prange(alto):
        for i in range(ancho):
            suma = np.zeros(3)
            total = 1e-9
            brillo = A[j, i, 0] + A[j, i, 1] + A[j, i, 2]
            for b in range(-2, 3):
                for a in range(-2, 3):
                    y, x = j + b * paso, i + a * paso
                    if not (0 <= y < alto and 0 <= x < ancho):
                        continue
                    n = max(0.0, G[j, i, 0] * G[y, x, 0] + G[j, i, 1] * G[y, x, 1] + G[j, i, 2] * G[y, x, 2]) ** 24
                    d = math.exp(-abs(G[j, i, 3] - G[y, x, 3]) / (0.4 * paso + 0.004 * G[j, i, 3] * paso + 1e-6))
                    l = math.exp(-abs(brillo - A[y, x, 0] - A[y, x, 1] - A[y, x, 2]) / (dureza * (0.35 + brillo)))
                    w = pesos[a + 2] * pesos[b + 2] * n * d * l
                    total += w
                    for c in range(3):
                        suma[c] += w * A[y, x, c]
            for c in range(3):
                sal[j, i, c] = suma[c] / total if total > 1e-6 else A[j, i, c]
    return sal


def desenfocar(img, radio):
    """Desenfoque gaussiano aproximado: tres pasadas de media en cada eje."""
    for _ in range(3):
        for eje in (0, 1):
            r = max(1, int(radio))
            ancho = [(0, 0)] * 3
            ancho[eje] = (r + 1, r)
            c = np.cumsum(np.pad(img, ancho, mode="edge"), axis=eje, dtype=np.float64)
            n = c.shape[eje]
            img = ((np.take(c, range(2 * r + 1, n), eje) - np.take(c, range(0, n - 2 * r - 1), eje)) / (2 * r + 1)).astype(np.float32)
    return img


def revelar(luz, exposicion, viveza):
    """De luz real a pantalla: curva de película, algo más de contraste y color."""
    x = np.maximum(luz, 0) * exposicion
    x = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14)
    x = np.clip(x, 0, 1) ** (1 / 2.2)
    gris = (x * [0.3, 0.59, 0.11]).sum(-1, keepdims=True)
    x = gris + (x - gris) * viveza
    return np.clip(x + 0.55 * (x - 0.46) * x * (1 - x) * 4 * 0.5 - 0.012, 0, 1)


def pintar(W, medida, camara, modelos, hora, luz, clase, agua_y, muestras=16, cristal=0.75, sol=(1, 1, 1), haces=True):
    """Devuelve la imagen RGBA, de 0 a 1. Sin haces, devuelve también lo que tapa la ciudad, para ponerlos aparte."""
    ancho, alto = medida
    h = LUCES[hora]
    base, luces, directo, vapor, guia = (np.zeros((alto, ancho, 4), np.float32) for _ in range(5))
    v = lambda c: np.array(c, np.float64)
    _trazar(W, muestras, *camara, h["sol"] * np.array(sol), v(h["color"]), v(h["cenit"]), v(h["horizonte"]), v(h["brillo"]), h["niebla"], h["foco"], cristal, luz, clase, agua_y, NORMALES, modelos, base, luces, directo, vapor, guia)
    toca = np.maximum(luces[..., 3:], 1e-6)
    E, G = luces[..., :3] / toca, guia / toca
    G[..., :3] /= np.maximum(np.linalg.norm(G[..., :3], axis=-1, keepdims=True), 1e-6)
    G[luces[..., 3] == 0] = 0
    for paso, dureza in ((1, 0.55), (2, 0.4), (4, 0.28)):
        E = _limpiar(E.astype(np.float32), G, paso, dureza)
    color = (base[..., :3] * E + directo[..., :3]) / muestras
    tapa = np.clip(directo[..., 3:] / muestras, 0, 1)
    niebla, pasa = desenfocar(vapor[..., :3] / muestras, ancho / 500), vapor[..., 3:] / muestras
    # Menos velo y más forma: a la niebla se le resta parte de su propia media.
    niebla = np.maximum(1.5 * niebla - 1.05 * desenfocar(niebla, ancho / 14), 0.12 * niebla)
    color = color * pasa + niebla
    # Resplandor de lo que brilla mucho.
    fuerte = np.clip(color - 1.1 * 0.215 / h["exposicion"] * 3, 0, 6)
    color += 0.10 * desenfocar(fuerte, ancho / 400) + 0.07 * desenfocar(fuerte, ancho / 90)
    # Donde solo hay niebla iluminada, la opacidad la pone su brillo.
    visto = revelar(color / np.maximum(tapa, 0.35 + 0.65 * tapa), h["exposicion"], h["viveza"])
    alfa = tapa + (1 - tapa) * 0.9 * visto.max(-1, keepdims=True)
    sal = np.concatenate([visto, alfa], -1)
    if not haces:
        return sal, tapa[..., 0]
    return poner_haces(sal, tapa[..., 0], *h["haces"]) if h["haces"] else sal


FRANJAS = ((0.5, 23, 1.0), (0.32, 41, 4.0), (0.24, 67, 2.2), (0.14, 113, 0.7))


def fuerza_haces(tapa, x, y, fuerza, ondas=FRANJAS):
    """Haces de sol como los de los shaders: salen de un punto y las siluetas de la ciudad los van cortando."""
    alto, ancho = tapa.shape
    cx, cy = x * ancho, y * alto
    luz = Image.fromarray(1 - tapa.astype(np.float32))
    # Emborronado en abanico: cada pasada mezcla la imagen con otra encogida hacia el punto, y dobla el alcance.
    d = 0.006
    for _ in range(7):
        k = 1 / (1 - d)
        otra = luz.transform(luz.size, Image.Transform.AFFINE, (1 / k, 0, cx * (1 - 1 / k), 0, 1 / k, cy * (1 - 1 / k)), Image.Resampling.BILINEAR, fillcolor=1.0)
        luz = Image.fromarray((np.asarray(luz) + np.asarray(otra)) / 2)
        d = min(0.45, d * 2)
    b, a = np.mgrid[0:alto, 0:ancho].astype(np.float32)
    a, b = a - cx, b - cy
    giro, lejos = np.arctan2(b, a), np.hypot(a, b) / ancho
    franjas = sum(q * np.sin(giro * f + s) for q, f, s in ondas)
    franjas = np.clip(0.42 + 0.85 * franjas, 0, 1) ** 1.5
    return (fuerza * (0.08 + 0.92 * np.asarray(luz) ** 1.6) * franjas * np.exp(-lejos * 1.15)).clip(0, 0.8)


def poner_haces(img, tapa, x, y, fuerza):
    I = fuerza_haces(tapa, x, y, fuerza)[..., None]
    alfa = img[..., 3:]
    sale = I + alfa * (1 - I)
    color = (I * np.array([1.0, 0.985, 0.94]) + img[..., :3] * alfa * (1 - I)) / np.maximum(sale, 1e-4)
    return np.concatenate([color, sale], -1).astype(np.float32)


# --- Cielo ---


@njit(fastmath=True)
def _ruido(x, y, z):
    i, j, k = int(math.floor(x)), int(math.floor(y)), int(math.floor(z))
    fx, fy, fz = x - i, y - j, z - k
    fx, fy, fz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
    suma = 0.0
    for q in range(8):
        a, b, c = q & 1, q >> 1 & 1, q >> 2
        n = ((i + a) * 73856093) ^ ((j + b) * 19349663) ^ ((k + c) * 83492791)
        n = ((n ^ (n >> 13)) * 1274126177) & 0x7FFFFFFF
        suma += (fx if a else 1 - fx) * (fy if b else 1 - fy) * (fz if c else 1 - fz) * ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
    return suma


@njit(fastmath=True)
def _nube(x, y, z, base, grueso):
    h = (y - base) / grueso
    if h <= 0 or h >= 1:
        return 0.0
    n = 0.55 * _ruido(x / 95, y / 60, z / 95) + 0.28 * _ruido(x / 38, y / 30, z / 38) + 0.17 * _ruido(x / 14, y / 12, z / 14)
    return max(0.0, n - 0.50 - 0.22 * h * h) * min(1.0, h * 9) * 1.1


@njit(parallel=True, fastmath=True)
def _nubes(img, F, R, U, tan, sol, color, cenit, horizonte):
    alto, ancho = img.shape[:2]
    base, grueso = 150.0, 75.0
    c1 = 0.80
    for j in prange(alto):
        for i in range(ancho):
            a, b = (2 * (i + 0.5) / ancho - 1) * tan * ancho / alto, (1 - 2 * (j + 0.5) / alto) * tan
            dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
            n = math.sqrt(dx * dx + dy * dy + dz * dz)
            dx, dy, dz = dx / n, dy / n, dz / n
            if dy < 0.035:
                continue
            t0, t1 = base / dy, (base + grueso) / dy
            pasos = 56
            paso = (t1 - t0) / pasos
            if t0 > 2600:
                continue
            c = dx * sol[0] + dy * sol[1] + dz * sol[2]
            fase = 0.62 + 0.70 * 0.25 * (1 - c1 * c1) / (1 + c1 * c1 - 2 * c1 * c) ** 1.5
            u = ((i * 73856093 ^ j * 19349663) & 1023) / 1023
            resta, r, g, bl = 1.0, 0.0, 0.0, 0.0
            for k in range(pasos):
                t = t0 + (k + u) * paso
                x, y, z = t * dx, t * dy, t * dz
                d = _nube(x, y, z, base, grueso)
                if d <= 0:
                    continue
                sombra = 0.0
                for m in range(5):
                    q = 7.0 * (m + 0.6)
                    sombra += _nube(x + sol[0] * q, y + sol[1] * q, z + sol[2] * q, base, grueso) * 7.0
                tapa = 1 - math.exp(-d * paso * 0.55)
                luz = math.exp(-sombra * 0.42) + 0.22 * math.exp(-sombra * 0.1)
                h = (y - base) / grueso
                r += resta * tapa * (luz * fase * color[0] * 0.62 + (0.35 + 0.4 * h) * (0.5 * cenit[0] + 0.5 * horizonte[0]))
                g += resta * tapa * (luz * fase * color[1] * 0.62 + (0.35 + 0.4 * h) * (0.5 * cenit[1] + 0.5 * horizonte[1]))
                bl += resta * tapa * (luz * fase * color[2] * 0.62 + (0.35 + 0.4 * h) * (0.5 * cenit[2] + 0.5 * horizonte[2]))
                resta *= 1 - tapa
                if resta < 0.02:
                    break
            lejos = math.exp(-t0 / 1500)
            a = (1 - resta) * lejos
            if a > 0:
                q = 1 - resta
                img[j, i, 0], img[j, i, 1], img[j, i, 2], img[j, i, 3] = r / q, g / q, bl / q, a


@njit(parallel=True, fastmath=True)
def _fondo(img, F, R, U, tan, sol, cenit, horizonte, brillo):
    alto, ancho = img.shape[:2]
    for j in prange(alto):
        for i in range(ancho):
            a, b = (2 * (i + 0.5) / ancho - 1) * tan * ancho / alto, (1 - 2 * (j + 0.5) / alto) * tan
            dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
            n = math.sqrt(dx * dx + dy * dy + dz * dz)
            img[j, i] = _cielo(dx / n, max(dy / n, 0.0), dz / n, sol, cenit, horizonte, brillo)


def cielo(medida, camara, hora):
    """El cielo de fondo (RGB) y las nubes sueltas (RGBA), de 0 a 1."""
    h, (ancho, alto) = LUCES[hora], medida
    v = lambda c: np.array(c, np.float64)
    fondo, nubes = np.zeros((alto, ancho, 3), np.float32), np.zeros((alto, ancho, 4), np.float32)
    _fondo(fondo, *camara[1:], h["sol"], v(h["cenit"]), v(h["horizonte"]), v(h["brillo"]))
    _nubes(nubes, *camara[1:], h["sol"], v(h["color"]), v(h["cenit"]), v(h["horizonte"]))
    a = desenfocar(nubes[..., 3:], 1)
    c = desenfocar(nubes[..., :3] * nubes[..., 3:], 1) / np.maximum(a, 1e-4)
    return revelar(fondo, h["exposicion"], h["viveza"]), np.concatenate([revelar(1.4 * c, h["exposicion"], h["viveza"]), a], -1)


def a_imagen(datos):
    return Image.fromarray((datos * 255 + 0.5).clip(0, 255).astype(np.uint8))
