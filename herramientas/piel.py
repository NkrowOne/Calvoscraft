"""Esculturas sin escalones: las mismas formas de escultor.py, con la superficie en caras planas giradas en vez de dados.

escultor.py convierte la figura en dados y asoman escalones. Aquí la forma se convierte en una malla, se queda en pocas caras grandes y cada una es un rectángulo girado
con su dibujo, su luz y el borde recortado, como las de liso.py. La forma, los materiales y el aspecto son los mismos: basta con cambiar `Escultura` por `Piel`.

    p = Piel(caras=420)                 # cuántos triángulos quedan antes de juntar los que están en el mismo plano
    p.pon(p.bola((0, 20, 0), 9), "piel")
    p.tallar(PALETA).escribir("carpeta/pieza")

Para las piezas lisas que se añaden encima (armas, hebillas, remaches), `p.encima(lambda l: l.caja(...))`. Necesita scikit-image, scipy y fast-simplification.
"""
import numpy as np

import escultor
from escultor import Escultura
from liso import Liso, esquinas, unitario

#: Lo que se separan dos caras para contarse como una: grados entre ellas y distancia, en píxeles de modelo.
GRADOS, HOLGURA = 10.0, 0.17


def sangrar(l):
    """Lo recortado de cada cara lleva el color del borde. La gráfica lo mezcla al alejarse, y con otro color se ve una raya en la arista."""
    from scipy.ndimage import distance_transform_edt

    for q in l.caras:
        no = q["im"][..., 3] < 128
        if no.any() and not no.all():
            d, (y, x) = distance_transform_edt(no, return_indices=True)
            cerca = no & (d < 3.5)
            q["im"][cerca, :3] = q["im"][y[cerca], x[cerca], :3]
    return l


class Piel(Escultura):
    """Una Escultura que se escribe en caras lisas."""

    def __init__(self, caja=((-24, 0, -24), (24, 48, 24)), dado=0.5, caras=400, px=2.0, luz="n"):
        super().__init__(caja, dado)
        self.caras, self.px, self.luz, self.pasos, self.sobre = caras, px, luz, [], []

    # Lo que se hace, para saber después de qué material es cada punto sin contar en dados.
    def pon(self, d, material, suave=0.0):
        super().pon(d, material, suave)
        self.pasos.append(("pon", d.astype(np.float32), material, suave))
        return self

    def quita(self, d, suave=0.0):
        super().quita(d, suave)
        self.pasos.append(("quita", d.astype(np.float32), None, suave))
        return self

    def tinta(self, d, material):
        super().tinta(d, material)
        self.pasos.append(("tinta", d.astype(np.float32), material, 0))
        return self

    def encima(self, poner):
        """Añade piezas de liso.py. @param poner l -> lo que se añade"""
        self.sobre.append(poner)
        return self

    def _en(self, campo, P):
        """Lo que vale ese campo en esos puntos, sin saltos de un dado a otro."""
        from scipy.ndimage import map_coordinates

        return map_coordinates(campo, ((P - self.a) / self.dado - 0.5).T, order=1, mode="nearest")

    def _material(self, P):
        d, m = np.full(len(P), 99, np.float32), np.zeros(len(P), np.int16)
        for que, campo, material, suave in self.pasos:
            c = self._en(campo, P)
            if que == "pon":
                m[c < d] = self.materiales.index(material)
                d = self.unir(d, c, suave) if suave else np.minimum(d, c)
            elif que == "quita":
                d = -self.unir(-d, c, suave) if suave else np.maximum(d, -c)
            else:
                m[c < 0] = self.materiales.index(material)
        return m

    def _color(self, P, n):
        """El mismo color que da Escultura.tallar. @param n hacia dónde mira cada punto"""
        hueco = np.ones(len(P), np.float32)
        aqui = self._en(self.d, P)
        for paso, peso in ((1.2, 0.22), (2.6, 0.24), (5, 0.2)):
            hueco -= peso * (1 - np.clip((self._en(self.d, P + n * paso) - aqui) / paso, 0, 1))
        luz = np.clip(n @ escultor.SOL, -1, 1)
        reflejo = np.clip(n @ unitario(escultor.SOL + unitario((0, 0.12, -1))), 0, 1)
        m, color, brilla = self._material(P), np.zeros((len(P), 3)), np.zeros(len(P), bool)
        ruido = np.abs(np.sin(np.floor(P * self.px) @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
        for i, nombre in enumerate(self.materiales):
            w = m == i
            if not w.any():
                continue
            q = self.paleta[nombre]
            c = np.array(q["c"], float) * np.ones((int(w.sum()), 1))
            if q.get("dibujo"):
                k = np.asarray(q["dibujo"](*P[w].T, n[w]), float)
                c = c * k[:, None] if k.ndim == 1 else k
            if q.get("luz"):
                color[w], brilla[w] = c * (0.86 + 0.22 * luz[w] + 0.06 * ruido[w])[:, None], True
                continue
            if q.get("veta"):
                x, y, z = P[w].T
                v = np.abs(np.sin(0.33 * x + 0.21 * y + 0.27 * z + 1.5 * np.sin(0.19 * y + 0.23 * x)))
                c *= (0.86 + 0.14 * np.clip(v * 9, 0, 1))[:, None]
            metal = q.get("metal", 0)
            f = (0.62 - 0.12 * metal) + (0.42 + 0.16 * metal) * luz[w] - metal * 0.2 * np.exp(-(((n[w][:, 1] + 0.12) / 0.2) ** 2))
            f = np.maximum(f, 0.24) * (1 - (1 - hueco[w]) * q.get("hueco", 1)) * (0.985 + 0.03 * ruido[w]) + 0.1
            color[w] = c * f[:, None] * 1.42 + 255 * (q.get("brillo", 0) * reflejo[w] ** q.get("fino", 24))[:, None]
        return np.clip(color, 0, 255), brilla

    def _malla(self):
        """La superficie en pocos triángulos: vértices y caras."""
        import fast_simplification
        from skimage.measure import marching_cubes

        v, c, _, _ = marching_cubes(np.pad(np.clip(self.d, -4, 4), 1, constant_values=4), 0)
        v = (v - 1 + 0.5) * self.dado + self.a
        if len(c) > self.caras:
            v, c = fast_simplification.simplify(v.astype(np.float32), c.astype(np.int32), target_count=self.caras, agg=7)
        n = np.cross(v[c[:, 1]] - v[c[:, 0]], v[c[:, 2]] - v[c[:, 0]])
        area = np.linalg.norm(n, axis=1) / 2
        c, n, area = c[area > 1e-4], n[area > 1e-4], area[area > 1e-4]
        n /= 2 * area[:, None]
        # Que miren hacia fuera.
        if (np.einsum("ij,ij->i", n, self._rumbo(v[c].mean(1))) * area).sum() < 0:
            c, n = c[:, ::-1], -n
        return v.astype(float), c, n, area

    def _rumbo(self, P):
        g = np.stack([self._en(q, P) for q in self._g], -1)
        return g / np.maximum(np.linalg.norm(g, axis=-1, keepdims=True), 1e-6)

    def _grupos(self, v, c, n, area):
        """Junta los triángulos vecinos que están casi en el mismo plano."""
        from collections import defaultdict

        lados = defaultdict(list)
        for i, t in enumerate(c):
            for a, b in ((0, 1), (1, 2), (2, 0)):
                lados[tuple(sorted((int(t[a]), int(t[b]))))].append(i)
        vecinos = defaultdict(set)
        for q in lados.values():
            for a in q:
                vecinos[a].update(b for b in q if b != a)
        libre, grupos, cos = np.ones(len(c), bool), [], np.cos(np.radians(GRADOS))
        for i in np.argsort(-area):
            if not libre[i]:
                continue
            g, suma, libre[i], frente = [i], n[i] * area[i], False, set(vecinos[i])
            while frente:
                j = max(frente, key=lambda k: n[k] @ suma)
                frente.discard(j)
                if not libre[j]:
                    continue
                nueva = suma + n[j] * area[j]
                u, todos = nueva / max(np.linalg.norm(nueva), 1e-9), g + [j]
                h = v[c[todos]].reshape(-1, 3) @ u
                if (n[todos] @ u < cos).any() or h.max() - h.min() > 2 * HOLGURA:
                    continue
                g, suma, libre[j] = todos, nueva, False
                frente |= {k for k in vecinos[j] if libre[k]}
            grupos.append((np.array(g), unitario(suma)))
        return grupos

    def tallar(self, paleta, **_):
        self.paleta = paleta
        suave = self._borroso(self._borroso(np.minimum(self.d, 4), 1), 1)
        self._g = np.gradient(suave, self.dado)
        l = Liso(self.px, self.luz)
        v, c, n, area = self._malla()
        for g, u in self._grupos(v, c, n, area):
            self._cara(l, v[c[g]], u)
        for f in self.sobre:
            f(l)
        return sangrar(l)

    def _cara(self, l, triangulos, n):
        """Un rectángulo, el más pequeño que los abarca, recortado por su borde."""
        from scipy.spatial import ConvexHull

        centro = triangulos.reshape(-1, 3).mean(0)
        x = unitario(np.cross(n, (0, 1, 0) if abs(n[1]) < 0.9 else (1, 0, 0)))
        y = np.cross(n, x)
        q = (triangulos - centro) @ np.stack((x, y), 1)
        puntos = q.reshape(-1, 2)
        try:
            h = puntos[ConvexHull(puntos).vertices]
        except Exception:
            return
        mejor = None
        for a, b in zip(h, np.roll(h, -1, 0)):
            e = (b - a) / max(np.linalg.norm(b - a), 1e-9)
            r = np.array((e, (-e[1], e[0])))
            w = puntos @ r.T
            s = np.ptp(w, 0)
            if mejor is None or s[0] * s[1] < mejor[0]:
                mejor = s[0] * s[1], r, w.min(0), w.max(0)
        _, r, lo, hi = mejor
        px = self.px * l.CORTE
        borde = 0.5 / px + 0.03  # lo que asoma por debajo de la vecina, para que no queden rendijas
        t, u3, v3 = q @ r.T, r[0] @ np.stack((x, y)), r[1] @ np.stack((x, y))
        if np.cross(v3, u3) @ n < 0:
            v3, t, lo, hi = -v3, t * (1, -1), np.array((lo[0], -hi[1])), np.array((hi[0], -lo[1]))
        lo, hi = lo - borde, hi + borde
        medio, (ancho, alto) = (lo + hi) / 2, hi - lo
        c = centro + u3 * medio[0] + v3 * medio[1]
        w, h = max(1, round(ancho * px)), max(1, round(alto * px))
        a, b = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, ((np.arange(h) + 0.5) / h - 0.5) * alto)
        hay = np.zeros(a.shape, bool)
        for s in t - medio:
            e = np.roll(s, -1, 0) - s
            if e[0][0] * e[1][1] - e[0][1] * e[1][0] < 0:
                s = s[::-1]
                e = np.roll(s, -1, 0) - s
            dentro = np.ones(a.shape, bool)
            for p, k in zip(s, e):
                dentro &= (k[0] * (b - p[1]) - k[1] * (a - p[0])) / max(np.linalg.norm(k), 1e-9) > -borde
            # Las puntas muy afiladas no se alargan más allá de su triángulo.
            dentro &= (a > s[:, 0].min() - borde) & (a < s[:, 0].max() + borde) & (b > s[:, 1].min() - borde) & (b < s[:, 1].max() + borde)
            hay |= dentro
        if not hay.any():
            return
        P = (c + a[..., None] * u3 + b[..., None] * v3)[hay]
        # Al punto de la forma que le toca: la cara es plana, pero la luz y el dibujo son los de la curva.
        for _ in range(2):
            P = P - self._rumbo(P) * np.clip(self._en(self.d, P), -0.6, 0.6)[:, None]
        g = self._rumbo(P)
        g = np.where((g @ n < 0.1)[:, None], n, g)
        color, brilla = self._color(P, l._hacia(g))
        hacia = esquinas(a[hay], b[hay], g, ancho, alto)
        for luz in (False, True):
            k = brilla == luz
            if not k.any():
                continue
            im = np.zeros((h, w, 4))
            im[..., :3] = color[k].mean(0)
            cual = np.zeros(a.shape, bool)
            cual[hay] = k
            im[cual] = np.concatenate((color[k], np.full((int(k.sum()), 1), 255.0)), 1)
            l.caras.append(dict(c=c, u=u3, v=v3, ancho=ancho, alto=alto, im=im, luz=luz, hacia=hacia))
