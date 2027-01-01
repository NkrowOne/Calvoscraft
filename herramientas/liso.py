"""Figuras de caras lisas: prismas, conos, planchas recortadas y cajas de canto suave, puestas en cualquier ángulo.

Es el compañero de escultor.py. Aquel esculpe en dados y va bien para lo orgánico (criaturas, telas, follaje). Lo que es recto o redondo de verdad (un dado, una moneda, un poste, un avión de papel)
sale de ahí en escalones: a rayas, con los círculos deformados y con muchos más rectángulos. Aquí cada cara es un solo rectángulo con su dibujo y la luz ya puesta, la misma que da escultor.py.

Medidas en píxeles de modelo (16 por bloque), con `y` hacia arriba. Un `Liso` se usa igual que una `Escultura` en los generadores: tallar(), elementos(), escribir() y foto().
"""

import json
import math
from contextlib import contextmanager

import numpy as np
from PIL import Image, ImageDraw

import escultor
from escultor import RES, giro

#: Las esquinas de cada cara tal como las recorre el juego: (u0, v0), (u0, v1), (u1, v1) y (u1, v0). Cada una, 0 si es la de «from» y 1 si es la de «to».
ESQUINAS = {
    "down": ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)), "up": ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)),
    "north": ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)), "south": ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
    "west": ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), "east": ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
}


def _bases():
    for cara, q in ESQUINAS.items():
        q = np.array(q, float)
        u, v = q[3] - q[0], q[1] - q[0]
        yield cara, np.stack((u, v, np.cross(v, u)), 1)


BASES = tuple(_bases())
X, Y, Z = np.eye(3)


NORMAL = {"down": -Y, "up": Y, "north": -Z, "south": Z, "west": -X, "east": X}


def vueltas(R):
    """Un giro, tal como se escribe en un modelo: un eje y su ángulo o, si son varios, x, y, z. Nada, si no hay giro."""
    a = math.atan2(R[2, 1], R[2, 2]), math.asin(-np.clip(R[2, 0], -1, 1)), math.atan2(R[1, 0], R[0, 0])
    a = {n: round(math.degrees(v), 3) for n, v in zip("xyz", a)}
    hay = [n for n, v in a.items() if abs(v) > 0.01]
    return {} if not hay else {"axis": hay[0], "angle": a[hay[0]]} if len(hay) == 1 else {n: a[n] if n in hay else 0 for n in "xyz"}


def girar(r):
    """Lo contrario: la matriz de la «rotation» de un modelo."""
    a = {r["axis"]: r["angle"]} if "axis" in r else r
    return giro(0, 0, a.get("z", 0)) @ giro(0, a.get("y", 0)) @ giro(a.get("x", 0))


def unitario(v):
    v = np.array(v, float)
    return v / np.linalg.norm(v)


def mirando(n, arriba=(0, 1, 0)):
    """Ejes de una cara que mira hacia `n`: a la derecha y hacia abajo, tal como la ve quien la tiene delante."""
    n, a = unitario(n), np.array(arriba, float)
    if abs(n @ unitario(a)) > 0.999:
        a = np.array((0, 0, 1.0 if n[1] > 0 else -1.0))
    a = unitario(a - n * (a @ n))
    return np.cross(a, n), -a


def luces(c, n, m):
    """La luz de escultor.py sobre unos colores. @param m el material: brillo, metal, fino, luz"""
    ruido = np.random.default_rng(7).random(c.shape[:2])
    luz = np.clip(n @ escultor.SOL, -1, 1)
    if m.get("luz"):
        return c * (0.86 + 0.22 * luz + 0.06 * ruido)[..., None]
    mira = unitario((0, 0.12, -1))
    metal = m.get("metal", 0)
    f = (0.62 - 0.12 * metal) + (0.42 + 0.16 * metal) * luz - metal * 0.2 * np.exp(-(((n[..., 1] + 0.12) / 0.2) ** 2))
    f = np.maximum(f, 0.24) * (1 - m.get("grano", 0.03) / 2 + m.get("grano", 0.03) * ruido) + 0.1
    r = m.get("brillo", 0) * np.clip(n @ unitario(escultor.SOL + mira), 0, 1) ** m.get("fino", 24)
    return c * f[..., None] * 1.42 + 255 * r[..., None]


def relleno(anillos, x, y):
    """Qué puntos quedan dentro de un polígono. Con varios anillos, los de dentro son huecos."""
    dentro = np.zeros(x.shape, bool)
    for q in anillos:
        for (x0, y0), (x1, y1) in zip(q, [*q[1:], q[0]]):
            if y0 != y1:
                dentro ^= ((y0 > y) != (y1 > y)) & (x < (x1 - x0) * (y - y0) / (y1 - y0) + x0)
    return dentro


def distancia(anillos, x, y):
    """Lo que hay de cada punto al borde más cercano."""
    d = np.full(x.shape, 1e9)
    for q in anillos:
        for (x0, y0), (x1, y1) in zip(q, [*q[1:], q[0]]):
            ex, ey = x1 - x0, y1 - y0
            t = np.clip(((x - x0) * ex + (y - y0) * ey) / max(ex * ex + ey * ey, 1e-9), 0, 1)
            d = np.minimum(d, np.hypot(x - x0 - t * ex, y - y0 - t * ey))
    return d


def esquinas(a, b, n, ancho, alto):
    """Hacia dónde mirarían las esquinas de una cara para que, entre ellas, salga lo que mira cada punto: [arriba, abajo][izquierda, derecha]. Así la luz del juego pasa de una cara a otra sin que se note la arista.
    @param a, b dónde está cada punto, desde el centro @param n hacia dónde mira"""
    m = np.stack((np.ones(len(a)), a, b), 1)
    k = np.linalg.lstsq(m, n, rcond=None)[0] if len(a) > 3 else np.stack((n.mean(0), np.zeros(3), np.zeros(3)))
    q = np.array([[(1, x * ancho / 2, y * alto / 2) for x in (-1, 1)] for y in (-1, 1)]) @ k
    return q / np.maximum(np.linalg.norm(q, axis=-1, keepdims=True), 1e-9)


def relieve(alto, n, e=0.06):
    """Hacia dónde mira cada punto de una cara plana para que parezca grabada. @param alto P -> cuánto sobresale @param n hacia dónde mira la cara"""
    n = np.array(n, float)

    def normal(P):
        g = np.stack([(alto(P + q * e) - alto(P - q * e)) / (2 * e) for q in np.eye(3)], -1)
        return n - (g - (g @ n)[..., None] * n)

    return normal


def arco(cx, cy, r, a, b, n, ry=None):
    """Puntos de un arco, de `a` a `b` grados."""
    return [(cx + r * math.cos(t), cy + (ry or r) * math.sin(t)) for t in np.radians(np.linspace(a, b, n))]


class Liso:
    """px: puntos del dibujo por píxel de modelo; 2 es lo de las esculturas."""

    #: Lo recortado en diagonal o en curva va con puntos más finos: si no, el borde asoma en escalones junto al canto, que es recto.
    CORTE = 2

    def __init__(self, px=2.0, luz="n"):
        """@param luz desde dónde se mira: n, por el norte, como lo que se lleva en la mano; s, por el sur, como los rótulos; dos, por delante y por detrás, como lo que gira; todos, por cualquier lado"""
        self.px, self.luz, self.caras = px, luz, []
        self._g, self._t, self._k = np.eye(3), np.zeros(3), 1.0

    @contextmanager
    def en(self, lugar=(0, 0, 0), g=None, escala=1.0):
        """Lo que se haga dentro se hace derecho y en el centro, y queda puesto en ese sitio, con ese giro y ese tamaño."""
        antes = self._g, self._t, self._k
        self._t = self._t + self._g @ np.array(lugar, float) * self._k
        self._g = self._g if g is None else self._g @ g
        self._k *= escala
        yield self
        self._g, self._t, self._k = antes

    def _hacia(self, n):
        if self.luz == "n":
            return n
        if self.luz == "todos":
            return np.stack((-np.abs(n[..., 0]) * 0.8, n[..., 1], -np.abs(n[..., 2])), -1)
        return n * (-1, 1, -1) if self.luz == "s" else np.stack((n[..., 0] * np.where(n[..., 2] > 0, -1, 1), n[..., 1], -np.abs(n[..., 2])), -1)

    def cara(self, c, u, v, ancho, alto, m, pinta=None, normal=None, corte=None, px=None):
        """Un rectángulo con centro en `c`. @param u, v sus ejes, a la derecha y hacia abajo @param m material o color @param pinta (u, v, P) -> colores o aclarado; u y v, desde el centro
        @param normal P -> hacia dónde mira cada punto, para que lo redondo se vea redondo @param corte (u, v) -> qué se dibuja"""
        if ancho < 1e-3 or alto < 1e-3:
            return self
        m = m if isinstance(m, dict) else dict(c=m)
        px = (px or m.get("px") or self.px) * self._k * (self.CORTE if corte is not None else 1)
        w, h = max(1, round(ancho * px)), max(1, round(alto * px))
        c, u, v = np.array(c, float), np.array(u, float), np.array(v, float)
        a, b = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, ((np.arange(h) + 0.5) / h - 0.5) * alto)
        P = c + a[..., None] * u + b[..., None] * v
        color = np.ones((h, w, 3)) * np.array(m["c"], float)
        pinta = pinta or m.get("pinta")
        if pinta is not None:
            k = np.asarray(pinta(a, b, P), float)
            color = color * k[..., None] if k.ndim == 2 else k
        n = np.broadcast_to(np.cross(v, u), P.shape) if normal is None else normal(P)
        n = n / np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-9)
        im = np.empty((h, w, 4))
        im[..., 3] = color[..., 3] if color.shape[-1] == 4 else m.get("alfa", 255)
        im[..., :3] = luces(color[..., :3], self._hacia(n @ self._g.T), m)
        if corte is not None:
            hay = corte(a, b)
            if not hay.any():
                return self
            im[~hay] = (*im[hay][:, :3].mean(0), 0)
        ve = np.ones(a.shape, bool) if corte is None else hay
        self.caras.append(dict(c=self._t + self._g @ c * self._k, u=self._g @ u, v=self._g @ v, ancho=ancho * self._k, alto=alto * self._k, im=np.clip(im, 0, 255), luz=bool(m.get("luz")),
                               hacia=np.tile(np.cross(v, u) @ self._g.T, (2, 2, 1)) if normal is None else esquinas(a[ve], b[ve], n[ve] @ self._g.T, ancho, alto)))
        return self

    # --- Formas ------------------------------------------------------------------------------------------------

    def caja(self, c, medio, m, sin="", filo=0.0, canto=0.0, pinta=None, px=None, alto=None):
        """@param sin las caras que no hacen falta, por su letra: n, s, e, o, a (arriba) y b (abajo) @param filo cuánto se aclara el borde @param canto lo que se redondean las esquinas
        @param pinta una función para todas las caras o un diccionario, letra -> función @param alto letra -> (P -> cuánto sobresale), para lo grabado"""
        c, medio = np.array(c, float), np.array(medio, float)
        suave = (lambda P: P - np.clip(P, c - medio + canto, c + medio - canto)) if canto else None
        for letra, n in zip("nseoab", (-Z, Z, X, -X, Y, -Y)):
            if letra in sin:
                continue
            u, v = mirando(n)
            ancho, largo = 2 * (abs(u) @ medio) - 2 * canto, 2 * (abs(v) @ medio) - 2 * canto
            suya = pinta.get(letra) if isinstance(pinta, dict) else pinta
            if filo:
                def suya(a, b, P, suya=suya, ancho=ancho, largo=largo):
                    q = np.ones(a.shape) if suya is None else np.asarray(suya(a, b, P), float)
                    borde = np.minimum(ancho / 2 - np.abs(a), largo / 2 - np.abs(b)) < 0.55
                    k = np.where(borde, 1 + filo, 1.0)
                    return q * (k if q.ndim == 2 else k[..., None])
            self.cara(c + n * (abs(n) @ medio), u, v, ancho, largo, m, suya, relieve(alto[letra], n) if alto and letra in alto else None, None, px)
        if canto:
            for i, j in ((0, 1), (0, 2), (1, 2)):
                k = 3 - i - j
                for a in (-1, 1):
                    for b in (-1, 1):
                        ejes = np.eye(3)
                        n = unitario(ejes[i] * a + ejes[j] * b)
                        if any(q in sin for q in (self._letra(ejes[i] * a), self._letra(ejes[j] * b))):
                            continue
                        u, v = mirando(n, ejes[k])
                        self.cara(c + ejes[i] * a * (medio[i] - canto / 2) + ejes[j] * b * (medio[j] - canto / 2), u, v, canto * math.sqrt(2) + 0.04, 2 * (medio[k] - canto), m, None, suave, None, px)
            for a in (-1, 1):
                for b in (-1, 1):
                    for d in (-1, 1):
                        s = np.array((a, b, d), float)
                        if any(q in sin for q in (self._letra(X * a), self._letra(Y * b), self._letra(Z * d))):
                            continue
                        u, v = mirando(s)
                        lado = canto * math.sqrt(2)
                        sube = lado * math.sqrt(3) / 2
                        cima = b > 0  # el triángulo tiene la punta hacia arriba o hacia abajo
                        p = c + s * (medio - canto * 2 / 3)
                        self.cara(p - v * (sube / 6) * (1 if cima else -1), u, v, lado + 0.1, sube + 0.1, m, None, suave, lambda x, y, k=cima: np.abs(x) <= (sube / 2 + (y if k else -y)) / sube * lado / 2 + 0.12, 4)
        return self

    @staticmethod
    def _letra(n):
        return "nseoab"[int(np.argmax([n @ q for q in (-Z, Z, X, -X, Y, -Y)]))]

    def tronco(self, a, b, ra, rb, m, n=12, tapas="ab", pinta=None, tapa=None, desde=0.0, lados=None, suave=True, dentro=False, px=None):
        """Un cilindro o un cono entre dos puntos, de `n` lados. @param tapas a (la de `a`) y b (la de `b`) @param pinta (vuelta de 0 a 1, altura de 0 a 1) -> aclarado o color
        @param tapa (u, v, P) -> lo mismo, en las tapas @param desde los grados que se gira @param lados cuáles se hacen @param suave si se sombrea redondo @param dentro si se ve por dentro"""
        a, b = np.array(a, float), np.array(b, float)
        eje, largo = unitario(b - a), np.linalg.norm(b - a)
        x = unitario(np.cross(eje, Z if abs(eje @ Z) < 0.9 else X)) if abs(eje @ Y) < 0.999 else -Z * np.sign(eje @ Y)
        y = np.cross(eje, x)
        s = -1 if dentro else 1
        for i in lados if lados is not None else range(n):
            q = math.radians(desde) + 2 * math.pi * i / n
            fuera = x * math.cos(q) + y * math.sin(q)
            k = math.cos(math.pi / n)
            abajo, arriba = a + fuera * ra * k, b + fuera * rb * k
            sube = unitario(arriba - abajo)
            ancho_a, ancho_b = 2 * ra * math.sin(math.pi / n), 2 * rb * math.sin(math.pi / n)
            u, v, alto, ancho = np.cross(sube, unitario(np.cross(np.cross(sube, fuera), sube))) * s, -sube, np.linalg.norm(arriba - abajo), max(ancho_a, ancho_b)
            baja = (ra - rb) / largo

            def normal(P, s=s):
                d = P - a
                d = d - (d @ eje)[..., None] * eje
                return (d / np.maximum(np.linalg.norm(d, axis=-1, keepdims=True), 1e-9) + eje * baja) * s

            def suya(c, d, P, i=i):
                r = P - a
                vuelta = (np.arctan2(r @ y, r @ x) / 2 / math.pi - math.radians(desde) / 2 / math.pi) % 1
                return pinta(vuelta, np.clip(0.5 - d / alto, 0, 1))

            recto = abs(ancho_a - ancho_b) * (px or self.px) < 0.8
            margen = 0.5 / (px or self.px) / self.CORTE
            self.cara((abajo + arriba) / 2, u, v, ancho, alto, m, suya if pinta else None, normal if suave else None,
                      None if recto else lambda c, d: np.abs(c) <= (ancho_a + (ancho_b - ancho_a) * (0.5 - d / alto)) / 2 + margen, px)
        for letra, p, r, d in (("a", a, ra, -eje), ("b", b, rb, eje)):
            if letra in tapas and r > 0.05:
                self.poligono(p, d, x, [(r * math.cos(math.radians(desde) + math.pi * (2 * i + 1) / n), r * math.sin(math.radians(desde) + math.pi * (2 * i + 1) / n)) for i in range(n)], y, m, tapa, px)
        return self

    def torno(self, perfil, m, n=12, **k):
        """Una pieza de torno alrededor de `y`: pares de (altura, radio), de abajo arriba. Sin tapas."""
        for (h0, r0), (h1, r1) in zip(perfil, perfil[1:]):
            self.tronco((0, h0, 0), (0, h1, 0), r0, r1, m, n, "", **k)
        return self

    def aro(self, c, radio, grueso, m, g=None, n=12, lados=6, entre=(0, 360), **k):
        """Un anillo tumbado, o un trozo. @param g cómo se gira"""
        with self.en(c, g):
            t = np.radians(np.linspace(*entre, n + 1))
            puntos = [np.array((math.sin(q) * radio, 0, math.cos(q) * radio)) for q in t]
            entero = entre[1] - entre[0] >= 360
            d = radio * math.radians((entre[1] - entre[0]) / n) * 0.5 * grueso / radio if entero else 0
            for a, b in zip(puntos, puntos[1:]):
                u = unitario(b - a)
                self.tronco(a - u * d, b + u * d, grueso, grueso, m, lados, "" if entero else "ab", **k)
        return self

    def poligono(self, c, mira, x, puntos, y, m, pinta=None, px=None, normal=None):
        """Una tapa plana recortada. Los puntos, en los ejes `x` e `y`."""
        u, v = mirando(mira)
        x, y = np.array(x, float), np.array(y, float)
        q = [((x * i + y * j) @ u, (x * i + y * j) @ v) for i, j in puntos]
        x0, x1, y0, y1 = min(i for i, _ in q), max(i for i, _ in q), min(j for _, j in q), max(j for _, j in q)
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        return self.cara(np.array(c, float) + u * cx + v * cy, u, v, x1 - x0, y1 - y0, m, None if pinta is None else lambda a, b, P: pinta(a + cx, b + cy, P), normal, lambda a, b: relleno([q], a + cx, b + cy), px)

    def bola(self, c, r, m, anillos=6, n=12, pinta=None, px=None, entre=(-90, 90)):
        """Una esfera (o un huevo, con tres radios) de `anillos` por `n` caras. @param entre las latitudes que se hacen @param pinta (P - c) -> aclarado o color"""
        c, r = np.array(c, float), np.ones(3) * np.array(r, float)
        crece = 1 + (1 / math.cos(math.pi / n) - 1) / 2  # las aristas, un poco por fuera: así mide lo mismo que la redonda
        alturas = np.radians(np.linspace(*entre, anillos + 1))
        punto = lambda w, g: c + np.array((math.cos(w) * math.sin(g) * crece, math.sin(w), -math.cos(w) * math.cos(g) * crece)) * r
        suya, redonda = None if pinta is None else lambda a, b, P: pinta(P - c), lambda P: (P - c) / r ** 2
        for p, q in zip(alturas, alturas[1:]):
            for i in range(n):
                g0, g1 = 2 * math.pi * (i - 0.5) / n, 2 * math.pi * (i + 0.5) / n
                e = [punto(p, g1), punto(p, g0), punto(q, g0), punto(q, g1)]
                if math.cos(p) < 1e-6:
                    e.pop(1)
                elif math.cos(q) < 1e-6:
                    e.pop(2)
                self.cuadro(e, m, suya, redonda, px)
        return self

    def bolita(self, c, r, m, pinta=None, px=None):
        """Una bola pequeña con 26 caras: 18 cuadrados y 8 triángulos, con la sombra de una bola."""
        c, lado = np.array(c, float), r * 0.781
        suya, redonda = None if pinta is None else lambda x, y, P: pinta(P - c), lambda P: P - c
        for a in np.ndindex(3, 3, 3):
            n = np.array(a, float) - 1
            cuantos = np.abs(n).sum()
            if not cuantos:
                continue
            u, v = mirando(n)
            if cuantos < 3:
                self.cara(c + unitario(n) * r * 0.943, u, v, lado + 0.04, lado + 0.04, m, suya, redonda, None, px)
                continue
            alto, cima = lado * math.sqrt(3) / 2, n[1] > 0
            self.cara(c + unitario(n) * r * 0.99 - v * (alto / 6) * (1 if cima else -1), u, v, lado + 0.1, alto + 0.1, m, suya, redonda, lambda x, y, k=cima: np.abs(x) <= (alto / 2 + (y if k else -y)) / alto * lado / 2 + 0.1, px)
        return self

    def cuadro(self, puntos, m, pinta=None, normal=None, px=None):
        """Una cara de cuatro esquinas (o tres) que no tiene por qué ser un rectángulo. Las esquinas, vistas de frente, en sentido contrario al reloj."""
        q = [np.array(p, float) for p in puntos]
        c, n = np.mean(q, 0), np.zeros(3)
        for p, r in zip(q, [*q[1:], q[0]]):
            n += np.cross(p - c, r - c)
        n = unitario(n)
        largos = [r - p for p, r in zip(q, [*q[1:], q[0]])]
        u = max(largos, key=np.linalg.norm)
        u = unitario(u - n * (u @ n))
        v = np.cross(u, n)  # u × v apunta hacia dentro: así la cara mira hacia n
        plano = np.array([((p - c) @ u, (p - c) @ v) for p in q])
        (x0, y0), (x1, y1) = plano.min(0), plano.max(0)
        mx, my = (x0 + x1) / 2, (y0 + y1) / 2
        margen = 0.5 / (px or self.px) / self.CORTE / self._k
        crece = plano + margen * np.sign(plano - (mx, my))
        recto = abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(plano, [*plano[1:], plano[0]]))) / 2 > 0.97 * (x1 - x0) * (y1 - y0)
        return self.cara(c + u * mx + v * my, u, v, x1 - x0 + margen, y1 - y0 + margen, m, pinta, normal, None if recto else lambda a, b: relleno([crece], a + mx, b + my), px)

    def tubo(self, puntos, radios, m, n=6, puntas="ab", pinta=None, px=None):
        """Una cuerda, un cable o un brazo que pasa por esos puntos, con los codos a inglete. @param pinta (vuelta de 0 a 1, altura de 0 a 1 en cada tramo) -> aclarado o color"""
        puntos = [np.array(p, float) for p in puntos]
        radios = list(radios) if np.ndim(radios) else [radios] * len(puntos)
        d = [unitario(b - a) for a, b in zip(puntos, puntos[1:])]
        x = unitario(np.cross(d[0], Z if abs(d[0] @ Z) < 0.9 else X))
        for i, (a, b) in enumerate(zip(puntos, puntos[1:])):
            if i:  # el mismo giro que da el tubo: así las aristas casan de un tramo a otro
                eje, cos = np.cross(d[i - 1], d[i]), d[i - 1] @ d[i]
                x = x * cos + np.cross(eje, x) + eje * (eje @ x) / (1 + max(cos, -0.9))
                x = unitario(x - d[i] * (x @ d[i]))
            y, largo, baja = np.cross(d[i], x), np.linalg.norm(b - a), (radios[i] - radios[i + 1]) / np.linalg.norm(b - a)
            corta = [unitario(d[k] + d[k + 1]) if 0 <= k < len(d) - 1 else d[i] for k in (i - 1, i)]

            def esquina(t, extremo):
                fuera = x * math.cos(t) + y * math.sin(t)
                c, r, w = (a, radios[i], corta[0]) if extremo == 0 else (b, radios[i + 1], corta[1])
                return c + fuera * r + d[i] * np.clip(-(fuera * r) @ w / max(d[i] @ w, 0.3), -largo * 0.9 if extremo else -2 * r, 2 * r if extremo else largo * 0.9)

            def normal(P, a=a, eje=d[i], baja=baja):
                q = P - a
                q = q - (q @ eje)[..., None] * eje
                return q / np.maximum(np.linalg.norm(q, axis=-1, keepdims=True), 1e-9) + eje * baja

            def suya(c, e, P, a=a, x=x, y=y, eje=d[i], largo=largo):
                q = P - a
                return pinta((np.arctan2(q @ y, q @ x) / 2 / math.pi) % 1, np.clip(q @ eje / largo, 0, 1))

            for k in range(n):
                t0, t1 = 2 * math.pi * (k - 0.5) / n, 2 * math.pi * (k + 0.5) / n
                self.cuadro((esquina(t0, 0), esquina(t1, 0), esquina(t1, 1), esquina(t0, 1)), m, suya if pinta else None, normal, px)
            for letra, hay, c, r, mira in (("a", i == 0, a, radios[0], -d[0]), ("b", i == len(d) - 1, b, radios[-1], d[-1])):
                if hay and letra in puntas and r > 0.05:
                    self.poligono(c, mira, x, [(r * math.cos(2 * math.pi * (k + 0.5) / n), r * math.sin(2 * math.pi * (k + 0.5) / n)) for k in range(n)], y, m, None, px)
        return self

    def plancha(self, anillos, z0, z1, m, canto=None, pinta=None, sin="", px=None, lados=None, filo=0.0, bisel=0.0, alto=None):
        """Una silueta recortada, de `z0` (la que mira al norte) a `z1`. @param anillos el borde, en x e y, y después sus huecos @param sin n o s, si una cara no se ve, y c, sin canto
        @param lados qué tramos del borde llevan canto @param filo cuánto se aclara el borde de la cara @param bisel lo ancho que es el chaflán pintado del borde @param alto (x, y) -> cuánto sobresale cada punto"""
        anillos = [list(q) for q in (anillos if np.ndim(anillos[0][0]) else [anillos])]
        todos = np.array([p for q in anillos for p in q], float)
        (x0, y0), (x1, y1) = todos.min(0), todos.max(0)
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2

        def altura(P):
            x, y = P[..., 0], P[..., 1]
            return (np.minimum(distancia(anillos, x, y), bisel) * 0.9 if bisel else 0) + (alto(x, y) if alto else 0)

        for letra, n, z in (("n", -Z, z0), ("s", Z, z1)):
            if letra in sin:
                continue
            u, v = mirando(n)
            s = u[0]

            def suya(a, b, P):
                q = np.ones(a.shape) if pinta is None else np.asarray(pinta(P[..., 0], P[..., 1], P), float)
                if filo:
                    k = np.where(distancia(anillos, P[..., 0], P[..., 1]) < 0.6, 1 + filo, 1.0)
                    q = q * (k if q.ndim == 2 else k[..., None])
                return q

            self.cara((cx, cy, z), u, v, x1 - x0, y1 - y0, m, suya if pinta or filo else None, relieve(altura, n) if bisel or alto else None, lambda a, b, s=s: relleno(anillos, cx + a * s, cy - b), px)
        if "c" in sin:
            return self
        i = -1
        for k, q in enumerate(anillos):
            area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(q, [*q[1:], q[0]]))
            for p0, p1 in zip(q, [*q[1:], q[0]]):
                i += 1
                if lados is not None and i not in lados:
                    continue
                d = np.array((p1[0] - p0[0], p1[1] - p0[1], 0), float)
                largo = np.linalg.norm(d)
                if largo < 1e-6:
                    continue
                n = np.array((d[1], -d[0], 0)) / largo * (1 if (area > 0) == (k == 0) else -1)
                u, v = mirando(n, Z)
                self.cara(((p0[0] + p1[0]) / 2, (p0[1] + p1[1]) / 2, (z0 + z1) / 2), u, v, largo, z1 - z0, canto or m, None, None, None, px)
        return self

    def hoja(self, c, mira, ancho, alto, m, pinta=None, corte=None, arriba=(0, 1, 0), dos=True, px=None):
        """Una lámina sin grosor que se ve por los dos lados."""
        for s in (1, -1) if dos else (1,):
            u, v = mirando(np.array(mira, float) * s, arriba)
            self.cara(c, u, v, ancho, alto, m, None if pinta is None else lambda a, b, P, s=s: pinta(a * s, b, P), None, None if corte is None else lambda a, b, s=s: corte(a * s, b), px)
        return self

    def escultura(self, e, eje=(0, 0, 0)):
        """Añade una Escultura ya tallada: lo orgánico, en dados; lo recto, liso."""
        l, im = e.elementos(eje)
        a = np.asarray(im, float)
        for q in l:
            (cara, f), = q["faces"].items()
            x0, y0, x1, y1 = (round(k * im.width / 16) for k in f["uv"])
            B = dict(BASES)[cara]
            p, s = np.array(q["from"]) - 8 + eje, np.array(q["to"]) - 8 + eje
            self.caras.append(dict(c=self._t + self._g @ ((p + s) / 2) * self._k, u=self._g @ B[:, 0], v=self._g @ B[:, 1], ancho=abs(B[:, 0]) @ (s - p) * self._k, alto=abs(B[:, 1]) @ (s - p) * self._k, im=a[y0:y1, x0:x1].copy(), luz=q.get("light_emission", 0) > 0))
        return self

    # --- Escribir ----------------------------------------------------------------------------------------------

    def tallar(self, paleta=None, **_):
        """Nada que hacer: cada cara se pinta al ponerla. Está para usarse igual que una Escultura."""
        return self

    def aligerar(self, miradas):
        """Quita las caras que dan la espalda a todos esos puntos."""
        self.caras = [q for q in self.caras if any((np.array(o, float) - q["c"]) @ np.cross(q["v"], q["u"]) > 0 for o in miradas)]
        return self

    def elementos(self, eje=(0, 0, 0)):
        """Como en escultor.py: la lista de piezas y su dibujo."""
        distintos, salen, self.giros = {}, [], []
        for q in self.caras:
            T, modos = np.stack((q["u"], q["v"], np.cross(q["v"], q["u"])), 1), []
            for cara, B in BASES:
                U, V = T[:, 0], T[:, 1]
                for k in range(4):
                    R = np.stack((U, V, T[:, 2]), 1) @ B.T
                    modos.append((round(-np.trace(R), 6), len(modos), cara, k, R, B))
                    U, V = V, -U
            # El giro más pequeño; si así no cabe, el siguiente.
            for _, _, cara, k, R, B in sorted(modos, key=lambda m: m[:2]):
                ancho, alto = (q["alto"], q["ancho"]) if k % 2 else (q["ancho"], q["alto"])
                medio = (abs(B[:, 0]) * ancho + abs(B[:, 1]) * alto) / 2
                c = q["c"] - np.array(eje, float) + 8
                a, b = c - medio, c + medio
                if a.min() >= -16.001 and b.max() <= 32.001:
                    break
            else:
                raise ValueError(f"La figura se sale de lo que admite el juego, de -16 a 32: {a.round(2)} a {b.round(2)}")
            self.giros.append(k)
            im = np.round(np.rot90(q["im"], k) / 3).clip(0, 85).astype(np.uint8) * 3
            e = {"from": [round(float(v), 3) for v in a], "to": [round(float(v), 3) for v in b]}
            vuelta = vueltas(R)
            if vuelta:
                e["rotation"] = {"origin": [round(float(v), 3) for v in c], **vuelta}
            e["shade_direction_override"] = "up"
            if q["luz"]:
                e["light_emission"] = 15
            clave = (im.shape, im.tobytes())
            distintos.setdefault(clave, im)
            salen.append((e, cara, clave))
        orden = sorted(distintos, key=lambda q: (-q[0][0], -q[0][1]))
        mejor = None
        for w in (16, 32, 64, 128, 256, 512):
            sitios, x, y, fila, hondo = {}, 0, 0, 0, 0
            for q in orden:
                h, l = q[0][0] + 2, q[0][1] + 2
                if l > w:
                    break
                if x + l > w:
                    x, y, fila = 0, y + fila, 0
                sitios[q] = (x + 1, y + 1)
                x, fila, hondo = x + l, max(fila, h), max(hondo, y + h)
            else:
                alto = next((v for v in (16, 32, 48, 64, 96, 128, 192, 256, 384, 512, 768, 1024) if v >= hondo), 9999)
                if max(w, alto) <= 4 * min(w, alto) and (mejor is None or w * alto < mejor[0] * mejor[1]):
                    mejor = w, alto, sitios
        w, alto, sitios = mejor
        im = np.zeros((alto, w, 4), np.uint8)
        for q, (x, y) in sitios.items():
            im[y - 1:y + q[0][0] + 1, x - 1:x + q[0][1] + 1] = np.pad(distintos[q], ((1, 1), (1, 1), (0, 0)), mode="edge")
        l = []
        for e, cara, q in salen:
            x, y = sitios[q]
            e["faces"] = {cara: {"uv": [round(v, 5) for v in (x * 16 / w, y * 16 / alto, (x + q[0][1]) * 16 / w, (y + q[0][0]) * 16 / alto)], "texture": "#t"}}
            l.append(e)
        return l, Image.fromarray(im)

    def rumbos(self, giros):
        """Hacia dónde mira cada esquina de cada pieza, en el orden de elementos(): las de arriba, de izquierda a derecha según su dibujo, y las de abajo. @param giros los cuartos de vuelta que se dio a cada dibujo"""
        n = [np.rot90(q.get("hacia", np.tile(np.cross(q["v"], q["u"]), (2, 2, 1))), k).reshape(4, 3) for q, k in zip(self.caras, giros)]
        return np.round(np.array(n) * 127).astype(np.int8).tobytes()

    def _seguir(self):
        """Pone cada cara detrás de la que mira hacia un lado más parecido: de una criatura, el juego solo copia las que están a la vista, y si van seguidas las copia de una vez (cliente/Mallas.java)."""
        n = np.array([np.cross(q["v"], q["u"]) for q in self.caras]).reshape(-1, 3)
        quedan, orden = np.ones(len(n), bool), []
        while quedan.any():
            i = int(np.where(quedan, n @ n[orden[-1]], -9).argmax()) if orden else 0
            quedan[i] = False
            orden.append(i)
        self.caras = [self.caras[i] for i in orden]

    def escribir(self, ruta, eje=(0, 0, 0), rumbos=False, **_):
        """@param rumbos si se guarda también hacia dónde mira cada esquina, para la luz suave de cliente/Suaves.java"""
        if rumbos:
            self._seguir()
        l, im = self.elementos(eje)
        if rumbos:
            f = RES / f"rumbos/item/{ruta}.bin"
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_bytes(self.rumbos(self.giros))
        f = RES / f"textures/item/{ruta}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        im.save(f, optimize=True)
        for carpeta, dato in (
            ("models/item", {"textures": {"t": f"calvoscraft:item/{ruta}", "particle": f"calvoscraft:item/{ruta}"}, "elements": l}),
            ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}}),
        ):
            f = RES / carpeta / f"{ruta}.json"
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(json.dumps(dato, separators=(",", ":")) + "\n")
        return len(l), f"{im.width} × {im.height}"

    def foto(self, giro_y=25, alto=8, t=8):
        """Vista de prueba, sin abrir el juego, del mismo tamaño y desde el mismo sitio que la de una Escultura."""
        r = giro(-alto) @ giro(0, giro_y).T
        piezas = []
        medio = np.mean([q["c"][1] for q in self.caras])
        for q in self.caras:
            if (r @ np.cross(q["v"], q["u"]))[2] >= -0.02:
                continue
            h, w = q["im"].shape[:2]
            a, b = np.meshgrid(np.arange(w) / w - 0.5, np.arange(h) / h - 0.5)
            p = np.stack([q["c"] + (a + i / w)[..., None] * q["ancho"] * q["u"] + (b + j / h)[..., None] * q["alto"] * q["v"] for i, j in ((0, 0), (1, 0), (1, 1), (0, 1))], 2) - (0, medio, 0)
            hay = q["im"][..., 3] > 25
            piezas += zip((p[hay] @ r.T), q["im"][hay])
        lado = int(62 * t)
        im = Image.new("RGB", (lado, lado), (138, 178, 232))
        d = ImageDraw.Draw(im)
        for p, c in sorted(piezas, key=lambda q: -q[0][:, 2].mean()):
            d.polygon([(lado / 2 - v[0] * t, lado / 2 - v[1] * t) for v in p], fill=tuple(int(v) for v in c[:3]))
        return im


class Mixta:
    """Una Escultura a la que se le añaden piezas lisas: lo orgánico, en dados; las cuerdas y lo que va en diagonal, liso. @param poner l -> lo que se añade"""

    def __init__(self, e, poner, px=2.0):
        self.e, self.poner, self.px = e, poner, px

    def tallar(self, paleta, **k):
        self.e.tallar(paleta, **k)
        l = Liso(self.px)
        l.escultura(self.e)
        self.poner(l)
        return l
