"""Fotos y vídeos de figuras animadas sin abrir el juego: dibuja las caras de liso.py y escultor.py tal como salen en el juego, con su textura y tapándose unas a otras. Necesita numba."""
import subprocess

import numba
import numpy as np
from PIL import Image, ImageDraw

from escultor import giro

FONDO = (138, 178, 232)


@numba.njit(cache=True, parallel=True)
def _pinta(alto, ancho, tira, q, tx, ty, tw, th, hoja, fondo, luz):
    """q: por cara, esquina y los dos lados, ya en la pantalla (x, y, fondo). luz: la de sus esquinas. Cada hilo, su franja."""
    im, z = np.empty((alto, ancho, 3), np.uint8), np.full((alto, ancho), 1e9, np.float32)
    n = (alto + tira - 1) // tira
    for f in numba.prange(n):
        y0, y1 = f * tira, min(alto, (f + 1) * tira)
        for y in range(y0, y1):
            for x in range(ancho):
                im[y, x, 0], im[y, x, 1], im[y, x, 2] = fondo
        for i in range(len(q)):
            ox, oy, oz, ux, uy, uz, vx, vy, vz = q[i]
            d = ux * vy - uy * vx
            if d <= 1e-6:
                continue
            ya, yb = oy + min(0, uy) + min(0, vy), oy + max(0, uy) + max(0, vy)
            if yb < y0 or ya > y1:
                continue
            xa, xb = ox + min(0, ux) + min(0, vx), ox + max(0, ux) + max(0, vx)
            for y in range(max(y0, int(ya)), min(y1, int(yb) + 2)):
                for x in range(max(0, int(xa)), min(ancho, int(xb) + 2)):
                    px, py = x + 0.5 - ox, y + 0.5 - oy
                    a, b = (px * vy - py * vx) / d, (ux * py - uy * px) / d
                    if a < 0 or b < 0 or a >= 1 or b >= 1:
                        continue
                    k = oz + a * uz + b * vz
                    if k >= z[y, x]:
                        continue
                    s, t = tx[i] + int(a * tw[i]), ty[i] + int(b * th[i])
                    if hoja[t, s, 3] < 26:
                        continue
                    z[y, x] = k
                    # Como la gráfica: cada cara, en dos triángulos.
                    w = luz[i, 0] + (b * (luz[i, 2] - luz[i, 0]) + a * (luz[i, 3] - luz[i, 2]) if b >= a else a * (luz[i, 1] - luz[i, 0]) + b * (luz[i, 3] - luz[i, 1]))
                    im[y, x, 0], im[y, x, 1], im[y, x, 2] = np.uint8(hoja[t, s, 0] * w), np.uint8(hoja[t, s, 1] * w), np.uint8(hoja[t, s, 2] * w)
    return im


def luz_del_juego(n):
    """Lo que alumbra el juego a lo que mira hacia ahí: dos luces altas, una por delante y otra por detrás."""
    a, b = np.array((0.2, 1, -0.7)) / 1.53 ** 0.5, np.array((-0.2, 1, 0.7)) / 1.53 ** 0.5
    return np.minimum(1, (np.maximum(0, n @ a) + np.maximum(0, n @ b)) * 0.6 + 0.4)


class Modelo:
    """Las caras de una pieza, listas para dibujarla muchas veces."""

    def __init__(self, caras):
        """@param caras las de un Liso ya tallado"""
        self.c = np.array([q["c"] - q["u"] * q["ancho"] / 2 - q["v"] * q["alto"] / 2 for q in caras], float).reshape(-1, 3)
        self.u = np.array([q["u"] * q["ancho"] for q in caras], float).reshape(-1, 3)
        self.v = np.array([q["v"] * q["alto"] for q in caras], float).reshape(-1, 3)
        self.n = np.array([q.get("hacia", np.tile(np.cross(q["v"], q["u"]), (2, 2, 1))) for q in caras], float).reshape(-1, 4, 3)
        self.ims = [np.clip(q["im"], 0, 255).astype(np.uint8) for q in caras]


class Camara:
    """@param modelos nombre -> Modelo"""

    def __init__(self, modelos):
        ims = [(n, i, im) for n, m in modelos.items() for i, im in enumerate(m.ims)]
        ancho = max([1024] + [im.shape[1] for _, _, im in ims])
        x = y = fila = 0
        sitio = {}
        for n, i, im in sorted(ims, key=lambda q: -q[2].shape[0]):
            h, w = im.shape[:2]
            if x + w > ancho:
                x, y, fila = 0, y + fila, 0
            sitio[n, i] = (x, y, w, h)
            x, fila = x + w, max(fila, h)
        self.hoja = np.zeros((y + fila, ancho, 4), np.uint8)
        for n, i, im in ims:
            x, y, w, h = sitio[n, i]
            self.hoja[y:y + h, x:x + w] = im
        self.modelos, self.sitio = modelos, {n: np.array([sitio[n, i] for i in range(len(m.ims))]).reshape(-1, 4) for n, m in modelos.items()}

    def foto(self, piezas, giro_y=28, alto=8, centro=(0, 28, 0), t=7.0, medida=(480, 560), suelo=True, fondo=FONDO, luz=True):
        """@param piezas lista de (modelo, matriz 4 × 4) @param luz si se ve con la del juego o solo con la pintada @param t puntos por píxel de modelo @param suelo una cuadrícula de un bloque, para ver si los pies resbalan; un número la desplaza"""
        r = giro(-alto) @ giro(0, giro_y).T
        W, H = (2 * v for v in medida)
        k = 2 * t
        pantalla = lambda p: np.stack((W / 2 - p[..., 0] * k, H / 2 - p[..., 1] * k, p[..., 2]), -1)
        todo, sit, luces = [], [], []
        for n, m in piezas:
            q = self.modelos[n]
            if not len(q.c):
                continue
            o = (q.c @ m[:3, :3].T + m[:3, 3] - centro) @ r.T
            u, v = q.u @ (r @ m[:3, :3]).T, q.v @ (r @ m[:3, :3]).T
            e = pantalla(o)
            s = np.array((-k, -k, 1))
            todo.append(np.concatenate((e, u * s, v * s), 1))
            sit.append(self.sitio[n])
            giro_de = m[:3, :3] / np.cbrt(np.linalg.det(m[:3, :3]))
            luces.append(luz_del_juego(q.n @ giro_de.T) if luz else np.ones((len(q.c), 4)))
        q, s = np.concatenate(todo), np.concatenate(sit)
        im = _pinta(H, W, 64, q, s[:, 0], s[:, 1], s[:, 2], s[:, 3], self.hoja, fondo, np.concatenate(luces))
        hay = (im != np.array(fondo, np.uint8)).any(-1)
        if suelo is not False:
            base = Image.new("RGB", (W, H), fondo)
            d = ImageDraw.Draw(base)
            corre = np.broadcast_to(np.array(suelo if suelo is not True else 0, float), (2,))
            for i in range(-5, 6):
                for a, b in (((i * 16 - corre[0] % 16, 0, -80), (i * 16 - corre[0] % 16, 0, 80)), ((-80, 0, i * 16 - corre[1] % 16), (80, 0, i * 16 - corre[1] % 16))):
                    p = pantalla((np.array((a, b), float) - centro) @ r.T)
                    d.line([tuple(p[0, :2]), tuple(p[1, :2])], fill=(112, 150, 204), width=2)
            f = np.asarray(base).copy()
            f[hay] = im[hay]
            im = f
        return Image.fromarray(im).resize(medida, Image.LANCZOS)


def video(ruta, fotos, fps=30):
    """De una lista de imágenes a un .mp4 que se abre en cualquier móvil."""
    fotos = iter(fotos)
    una = next(fotos)
    w, h = (v // 2 * 2 for v in una.size)
    p = subprocess.Popen(["ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{w}x{h}", "-r", str(fps), "-i", "-", "-c:v", "libx264", "-crf", "23", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(ruta)], stdin=subprocess.PIPE)
    while una is not None:
        p.stdin.write(una.crop((0, 0, w, h)).tobytes())
        una = next(fotos, None)
    p.stdin.close()
    if p.wait():
        raise RuntimeError("ffmpeg no ha podido hacer el vídeo")
