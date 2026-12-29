"""Proyección ortográfica con z-buffer de rectángulos de color: para revisar skins y casas en lámina."""
import math

import numpy as np
from PIL import Image


def vista(giro, alza):
    """Matriz que lleva (x, y, z) a (pantalla_x, pantalla_y hacia abajo, profundidad: mayor es más cerca)."""
    a, b = math.radians(giro), math.radians(alza)
    gy = np.array([[math.cos(a), 0, -math.sin(a)], [0, 1, 0], [math.sin(a), 0, math.cos(a)]])
    gx = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]])
    return np.diag([1, -1, 1]) @ gx @ gy


class Lienzo:
    def __init__(self, ancho, alto, fondo):
        self.rgb = np.zeros((alto, ancho, 3)) + fondo
        self.z = np.full((alto, ancho), -1e18)

    def quad(self, o, u, v, color, alfa=1.0):
        """Paralelogramo en pantalla: origen o y lados u, v (cada uno x, y, profundidad)."""
        det = u[0] * v[1] - u[1] * v[0]
        if abs(det) < 1e-6:
            return
        xs = [o[0], o[0] + u[0], o[0] + v[0], o[0] + u[0] + v[0]]
        ys = [o[1], o[1] + u[1], o[1] + v[1], o[1] + u[1] + v[1]]
        x0, x1 = max(0, math.floor(min(xs))), min(self.z.shape[1], math.ceil(max(xs)))
        y0, y1 = max(0, math.floor(min(ys))), min(self.z.shape[0], math.ceil(max(ys)))
        if x0 >= x1 or y0 >= y1:
            return
        px, py = np.meshgrid(np.arange(x0, x1) + 0.5 - o[0], np.arange(y0, y1) + 0.5 - o[1])
        s = (px * v[1] - py * v[0]) / det
        t = (py * u[0] - px * u[1]) / det
        z = o[2] + s * u[2] + t * v[2]
        dentro = (s >= -1e-4) & (s <= 1.0001) & (t >= -1e-4) & (t <= 1.0001) & (z > self.z[y0:y1, x0:x1])
        zona = self.rgb[y0:y1, x0:x1]
        zona[dentro] = zona[dentro] * (1 - alfa) + np.array(color[:3]) * alfa
        if alfa >= 1:
            self.z[y0:y1, x0:x1][dentro] = z[dentro]

    def imagen(self, reduccion=1):
        im = Image.fromarray(self.rgb.clip(0, 255).astype(np.uint8))
        return im.resize((im.width // reduccion, im.height // reduccion), Image.LANCZOS) if reduccion > 1 else im
