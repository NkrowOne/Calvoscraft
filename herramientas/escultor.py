"""Esculturas con volumen: se modelan con formas suaves, se convierten en dados pequeños y la luz va pintada en ellos.

Mismas medidas que modelador.py: x hacia la izquierda de quien mira de frente a la figura con signo contrario, y hacia arriba y la cara hacia z negativa.
Cada pieza es una función que da la distancia a su superficie; se juntan con suavidad y se pinta cada dado con el material de la pieza más cercana.
"""

import json
import math

import numpy as np
from PIL import Image

from modelador import RES

CARAS = (("east", 0, 1), ("west", 0, -1), ("up", 1, 1), ("down", 1, -1), ("south", 2, 1), ("north", 2, -1))
SOL = np.array((-0.42, 0.74, -0.52)) / np.linalg.norm((-0.42, 0.74, -0.52))


def _v(*a):
    return np.array(a, dtype=np.float32)


def giro(x=0, y=0, z=0):
    """Matriz de giro en grados: primero z, después x y por último y."""
    x, y, z = np.radians((x, y, z))
    rx = np.array(((1, 0, 0), (0, np.cos(x), -np.sin(x)), (0, np.sin(x), np.cos(x))))
    ry = np.array(((np.cos(y), 0, np.sin(y)), (0, 1, 0), (-np.sin(y), 0, np.cos(y))))
    rz = np.array(((np.cos(z), -np.sin(z), 0), (np.sin(z), np.cos(z), 0), (0, 0, 1)))
    return ry @ rx @ rz


def marco(arriba, frente):
    """Giro cuyas columnas son lado, arriba y frente."""
    a = np.array(arriba, float)
    a /= np.linalg.norm(a)
    f = np.array(frente, float)
    f = f - a * (f @ a)
    f /= np.linalg.norm(f)
    return np.stack((np.cross(a, f), a, f), -1)


def curva(puntos, n):
    """Catmull-Rom: n puntos de una curva suave que pasa por todos los dados."""
    p = np.array(puntos, float)
    q = np.vstack((2 * p[0] - p[1], p, 2 * p[-1] - p[-2]))
    m = len(p) - 1
    t = np.linspace(0, m, n)
    i = np.minimum(t.astype(int), m - 1)
    u = (t - i)[:, None]
    a, b, c, d = q[i], q[i + 1], q[i + 2], q[i + 3]
    return 0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u**3)


def alrededor(radios, alturas, n):
    """Puntos en círculo alrededor del eje, para aligerar."""
    return [(r * np.sin(a), h, -r * np.cos(a)) for r in radios for h in alturas for a in np.arange(n) * 2 * np.pi / n]


class Cuerda:
    """Un cuerpo largo, como un tentáculo o una cola: por dónde pasa, su grosor y hacia dónde queda la panza."""

    def __init__(self, puntos, radios, n=90, panza=(0, -1, 0)):
        self.p = curva(puntos, n)
        self.r = np.maximum(curva(np.array(radios, float)[:, None], n)[:, 0], 0.25)
        t = np.gradient(self.p, axis=0)
        self.t = t / np.linalg.norm(t, axis=1, keepdims=True)
        b, panzas = np.array(panza, float), []
        for k in range(n):
            b = b - self.t[k] * (b @ self.t[k])
            b /= np.linalg.norm(b)
            panzas.append(b)
        self.b = np.array(panzas)
        self.l = np.cross(self.t, self.b)
        self.largo = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(self.p, axis=0), axis=1))))

    def en(self, largo):
        """Lo que hay a esa distancia del principio: punto, grosor, dirección, panza y lado."""
        def f(v):
            return np.array([np.interp(largo, self.largo, v[:, k]) for k in range(3)])

        return f(self.p), float(np.interp(largo, self.largo, self.r)), f(self.t), f(self.b), f(self.l)

    def distancia(self, e, margen=4, aplasta=1.0):
        """Distancia a la superficie y tramo más cercano, solo cerca de ella. aplasta: grosor de la panza al lomo respecto al de los lados."""
        d, cual = np.full(e.n, 99, np.float32), np.zeros(e.n, np.int32)
        n = len(self.p)
        for i in range(0, n - 1, 5):
            j = min(n - 1, i + 5)
            q, r = self.p[i : j + 1], self.r[i : j + 1].max() + margen
            a = np.clip(np.floor((q.min(0) - r - e.a) / e.dado).astype(int), 0, e.n)
            b = np.clip(np.ceil((q.max(0) + r - e.a) / e.dado).astype(int), 0, e.n)
            if (b <= a).any():
                continue
            w = tuple(slice(a[k], b[k]) for k in range(3))
            p = e.p[w]
            for k in range(i, j):
                de, hasta, panza = (v.astype(np.float32) for v in (self.p[k], self.p[k + 1], self.b[k]))
                ab, v = hasta - de, p - de
                t = np.clip((v @ ab) / max(float(ab @ ab), 1e-6), 0, 1)
                h = v - t[..., None] * ab
                if aplasta != 1:
                    h = h + ((h @ panza) * (1 / aplasta - 1))[..., None] * panza
                m = np.linalg.norm(h, axis=-1) - (self.r[k] + (self.r[k + 1] - self.r[k]) * t)
                g = m < d[w]
                d[w] = np.where(g, m, d[w])
                cual[w] = np.where(g, k, cual[w])
        return d, cual


class Escultura:
    #: Al aligerar, cuántos dados que no se ven puede llevar de más un rectángulo.
    DE_SOBRA = 300
    #: Cuántos dados vacíos, que se dejan transparentes, puede abarcar un rectángulo. Con 0 no abarca ninguno.
    #: El juego tarda en dibujar una escultura lo que tarda en repasar sus rectángulos, uno a uno y en cada fotograma: con huecos salen varias veces menos.
    HUECOS = 600
    #: Si todo es opaco. Lo decide tallar().
    maciza = False

    def __init__(self, caja=((-24, 0, -24), (24, 48, 24)), dado=0.5):
        self.a, self.b, self.dado = np.array(caja[0], float), np.array(caja[1], float), dado
        self.n = tuple(int(round(v)) for v in (self.b - self.a) / dado)
        e = [self.a[k] + dado * (np.arange(self.n[k]) + 0.5) for k in range(3)]
        self.p = np.stack(np.meshgrid(*e, indexing="ij"), -1).astype(np.float32)
        self.d = np.full(self.n, 99, np.float32)
        self.m = np.zeros(self.n, np.int16)
        self.materiales = []
        #: Si se dice, solo se dibuja lo de dentro: para trozos que siguen en la pieza vecina, sin que la luz note el corte.
        self.recorte = None

    # --- Las formas: distancia a la superficie, negativa por dentro ---------------------------------------

    def _local(self, c, g):
        q = self.p - _v(*c)
        return q if g is None else q @ g.astype(np.float32)

    def bola(self, c, r, g=None):
        """Elipsoide de radios r."""
        r = _v(*(r if hasattr(r, "__len__") else (r, r, r)))
        q = self._local(c, g)
        k0, k1 = np.linalg.norm(q / r, axis=-1), np.linalg.norm(q / (r * r), axis=-1)
        return k0 * (k0 - 1) / np.maximum(k1, 1e-6)

    def hueso(self, a, b, ra, rb=None):
        """De a a b, con el grosor que va de ra a rb."""
        a, b, rb = _v(*a), _v(*b), ra if rb is None else rb
        ab = b - a
        t = np.clip(((self.p - a) @ ab) / float(ab @ ab), 0, 1)
        return np.linalg.norm(self.p - a - t[..., None] * ab, axis=-1) - (ra + (rb - ra) * t)

    def hilo(self, a, b, r=0.0):
        """Una cuerda, un cordel o una varilla fina. Con menos grosor que este, al ir en diagonal se quedaría en dados sueltos."""
        return self.hueso(a, b, max(r, 0.9 * self.dado))

    def tubo(self, puntos, radios):
        d = np.full(self.n, 99, np.float32)
        for i in range(len(puntos) - 1):
            d = np.minimum(d, self.hueso(puntos[i], puntos[i + 1], radios[i], radios[i + 1]))
        return d

    def bloque(self, c, medio, canto=0.0, g=None):
        q = np.abs(self._local(c, g)) - (_v(*medio) - canto)
        return np.linalg.norm(np.maximum(q, 0), axis=-1) + np.minimum(q.max(-1), 0) - canto

    def disco(self, c, r, medio, canto=0.0, g=None):
        """Cilindro con el eje en su y."""
        q = self._local(c, g)
        w = np.stack((np.linalg.norm(q[..., (0, 2)], axis=-1) - (r - canto), np.abs(q[..., 1]) - (medio - canto)), -1)
        return np.linalg.norm(np.maximum(w, 0), axis=-1) + np.minimum(w.max(-1), 0) - canto

    def aro(self, c, r, grueso, g=None):
        q = self._local(c, g)
        return np.hypot(np.linalg.norm(q[..., (0, 2)], axis=-1) - r, q[..., 1]) - grueso

    # --- Juntar -------------------------------------------------------------------------------------------

    @staticmethod
    def unir(a, b, k):
        h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
        return b + (a - b) * h - k * h * (1 - h)

    def pon(self, d, material, suave=0.0):
        """Añade una pieza. suave: cuánto se funde con lo que ya hay."""
        if material not in self.materiales:
            self.materiales.append(material)
        gana = d < self.d
        self.d = self.unir(self.d, d, suave) if suave else np.minimum(self.d, d)
        self.m[gana] = self.materiales.index(material)
        return self

    def quita(self, d, suave=0.0):
        self.d = -self.unir(-self.d, d, suave) if suave else np.maximum(self.d, -d)
        return self

    def tinta(self, d, material):
        """Cambia el material de lo que quede dentro, sin tocar la forma."""
        if material not in self.materiales:
            self.materiales.append(material)
        self.m[d < 0] = self.materiales.index(material)
        return self

    # --- Pintar -------------------------------------------------------------------------------------------

    @staticmethod
    def _borroso(o, r):
        """Media en un cubo de radio r."""
        for eje in range(3):
            s = np.cumsum(np.pad(o, [(r + 1, r) if e == eje else (0, 0) for e in range(3)], mode="edge"), axis=eje)
            n = s.shape[eje]
            o = (np.take(s, range(2 * r + 1, n), eje) - np.take(s, range(0, n - 2 * r - 1), eje)) / (2 * r + 1)
        return o

    def tallar(self, paleta, hasta=None, solo=None, dos_caras=False):
        """@param paleta material -> dict(c, brillo, metal, luz, veta, alfa, dibujo, hueco) @param dos_caras se ve igual por delante y por detrás @param hasta corta por esa altura @param solo un único material para todo"""
        lleno = self.d < 0
        if self.recorte is not None:
            lleno = lleno & self.recorte
        if hasta is not None:
            lleno = lleno & (self.p[..., 1] < hasta)
        g = np.stack(np.gradient(self._borroso(self._borroso(np.minimum(self.d, 4), 1), 1), self.dado), -1)
        g /= np.maximum(np.linalg.norm(g, axis=-1, keepdims=True), 1e-6)
        # Lo que tapa el cielo a cada punto: cuánto se aleja de verdad de la figura al salir hacia fuera.
        hueco = np.ones(self.n, np.float32)
        for paso, peso in ((1.2, 0.22), (2.6, 0.24), (5, 0.2)):
            i = np.clip(np.round((self.p + g * paso - self.a) / self.dado - 0.5).astype(int), 0, np.array(self.n) - 1)
            hueco -= peso * (1 - np.clip((self.d[i[..., 0], i[..., 1], i[..., 2]] - self.d) / paso, 0, 1))
        if dos_caras:
            g[..., 2] = -np.abs(g[..., 2])
        luz = np.clip(g @ SOL, -1, 1)
        mira = np.array((0, 0.12, -1)) / np.linalg.norm((0, 0.12, -1))
        medio = (SOL + mira) / np.linalg.norm(SOL + mira)
        reflejo = np.clip(g @ medio, 0, 1)
        color, self.alfa = np.zeros((*self.n, 3), np.float32), np.full(self.n, 255, np.float32)
        ruido = np.random.default_rng(7).random(self.n).astype(np.float32)
        x, y, z = (self.p[..., k] for k in range(3))
        for i, nombre in enumerate(self.materiales):
            q = paleta[solo or nombre]
            w = lleno & (self.m == i)
            if not w.any():
                continue
            c = np.array(q["c"], np.float32) * np.ones((int(w.sum()), 1), np.float32)
            if q.get("dibujo"):
                k = np.asarray(q["dibujo"](x[w], y[w], z[w], g[w]), np.float32)
                c = c * k[:, None] if k.ndim == 1 else k
            self.alfa[w] = q.get("alfa", 255)
            if q.get("luz"):
                f = 0.86 + 0.22 * luz[w] + 0.06 * ruido[w]
                color[w] = c * f[:, None]
                continue
            if q.get("veta"):
                v = np.abs(np.sin(0.33 * x[w] + 0.21 * y[w] + 0.27 * z[w] + 1.5 * np.sin(0.19 * y[w] + 0.23 * x[w])))
                c *= (0.86 + 0.14 * np.clip(v * 9, 0, 1))[:, None]
            if q.get("patina"):
                t = np.clip((1.0 - hueco[w]) * 1.15 + 0.2 * (ruido[w] - 0.5) - 0.06, 0, 0.5)[:, None]
                c = c * (1 - t) + np.array(q["patina"], np.float32) * t
            metal = q.get("metal", 0)
            f = (0.62 - 0.12 * metal) + (0.42 + 0.16 * metal) * luz[w]
            # En el metal, una franja oscura a la altura del horizonte, como si reflejara el suelo.
            f -= metal * 0.2 * np.exp(-(((g[w][:, 1] + 0.12) / 0.2) ** 2))
            f = np.maximum(f, 0.24) * (1 - (1 - hueco[w]) * q.get("hueco", 1)) * (0.985 + 0.03 * ruido[w]) + 0.1
            r = q.get("brillo", 0) * reflejo[w] ** q.get("fino", 24)
            color[w] = c * f[:, None] * 1.42 + 255 * r[:, None]
        self.lleno, self.color = lleno, np.concatenate((np.clip(color, 0, 255), self.alfa[..., None]), -1)
        #: Sin nada translúcido: lo de dentro no se ve desde fuera.
        self.maciza = bool((self.alfa[lleno] == 255).all())
        self.brilla = np.isin(self.m, [i for i, n in enumerate(self.materiales) if paleta[solo or n].get("luz")]) & lleno
        return self

    # --- Escribir -----------------------------------------------------------------------------------------

    def aligerar(self, miradas, opaco=None):
        """Aparta las caras que no se ven desde ninguno de esos puntos, para que el modelo pese menos. opaco: otra escultura que también tapa."""
        lleno = self.lleno if opaco is None else self.lleno | opaco.lleno
        self.oculta, n = {}, np.array(self.n)
        for cara, eje, s in CARAS:
            v = np.argwhere(self.lleno & ~self._detras(self.lleno, eje, s))
            de = v + 0.5
            de[:, eje] += s * 0.55
            sin_ver = np.ones(len(v), bool)
            for ojo in (np.array(miradas, float) - self.a) / self.dado:
                k = np.flatnonzero(sin_ver & ((ojo[eje] - de[:, eje]) * s > 0))
                if not len(k):
                    continue
                va = ojo - de[k]
                lejos = np.linalg.norm(va, axis=1)
                va /= lejos[:, None]
                libre, p = np.ones(len(k), bool), de[k].copy()
                for paso in range(1, int(n.max() * 1.8)):
                    p += va
                    c = np.floor(p).astype(int)
                    dentro = ((c >= 0) & (c < n)).all(1) & (paso < lejos)
                    if not (dentro & libre).any():
                        break
                    q = np.flatnonzero(dentro & libre)
                    libre[q] = ~lleno[c[q, 0], c[q, 1], c[q, 2]]
                sin_ver[k[libre]] = False
            m = np.zeros(self.n, bool)
            m[tuple(v[sin_ver].T)] = True
            self.oculta[cara] = m
        return self

    @staticmethod
    def _detras(o, eje, s):
        """Lo mismo, un dado más allá en esa dirección."""
        o, f = np.moveaxis(o, eje, 0), np.zeros_like(np.moveaxis(o, eje, 0))
        if s > 0:
            f[:-1] = o[1:]
        else:
            f[1:] = o[:-1]
        return np.moveaxis(f, 0, eje)

    def laminas(self, tramo=None):
        """Cada plano de caras a la vista, partido en rectángulos: (cara, eje, plano, u0, v0, u1, v1, brilla). tramo: solo lo que hay entre esas dos alturas."""
        alto = self.p[..., 1]
        dentro = np.ones_like(self.lleno) if tramo is None else (alto > tramo[0]) & (alto < tramo[1])
        for cara, eje, s in CARAS:
            lleno = np.moveaxis(self.lleno, eje, 0)
            fuera = np.zeros_like(lleno)
            if s > 0:
                fuera[:-1] = lleno[1:]
            else:
                fuera[1:] = lleno[:-1]
            vista = lleno & ~fuera & np.moveaxis(dentro, eje, 0)
            if self.HUECOS:
                yield from self._con_huecos(cara, eje, s, vista)
                continue
            if hasattr(self, "oculta"):
                yield from self._amplias(cara, eje, s, vista, lleno & np.moveaxis(dentro, eje, 0))
                continue
            brilla = np.moveaxis(self.brilla, eje, 0)
            for k in range(vista.shape[0]):
                for b in (False, True):
                    v = vista[k] & (brilla[k] == b)
                    while v.any():
                        i, j = np.unravel_index(np.argmax(v), v.shape)
                        w = 1
                        while j + w < v.shape[1] and v[i, j + w]:
                            w += 1
                        h = 1
                        while i + h < v.shape[0] and v[i + h, j : j + w].all():
                            h += 1
                        v[i : i + h, j : j + w] = False
                        yield cara, eje, k + (s > 0), k, i, j, i + h, j + w, b

    def _amplias(self, cara, eje, s, vista, lleno):
        """Como en laminas, pero cada rectángulo puede pasar también por debajo de lo que está tapado: así salen menos y más grandes."""
        oculta, brilla = np.moveaxis(self.oculta[cara], eje, 0), np.moveaxis(self.brilla, eje, 0)
        for k in range(vista.shape[0]):
            for b in (False, True):
                falta = vista[k] & ~oculta[k] & (brilla[k] == b)
                # Lo tapado por la propia escultura y lo que nadie ve.
                vale = falta | lleno[k] & (~vista[k] | oculta[k])
                while falta.any():
                    i, j = np.unravel_index(np.argmax(falta), falta.shape)
                    mejor = None
                    for por in (vale, falta):
                        for alto_antes in (False, True):
                            i1, j1 = i + 1, j + 1
                            for _ in range(2):
                                if alto_antes:
                                    while i1 < por.shape[0] and por[i1, j:j1].all():
                                        i1 += 1
                                else:
                                    while j1 < por.shape[1] and por[i:i1, j1].all():
                                        j1 += 1
                                alto_antes = not alto_antes
                            # Sin lo que sobra por los bordes.
                            q = falta[i:i1, j:j1]
                            i1, j1 = i + np.flatnonzero(q.any(1))[-1] + 1, j + np.flatnonzero(q.any(0))[-1] + 1
                            j0 = j + np.flatnonzero(q.any(0))[0]
                            n = falta[i:i1, j0:j1].sum()
                            # Uno casi vacío ahorra poco y ocupa mucho dibujo.
                            if (i1 - i) * (j1 - j0) - n <= self.DE_SOBRA and (mejor is None or n > mejor[0]):
                                mejor = n, j0, i1, j1
                    _, j, i1, j1 = mejor
                    falta[i:i1, j:j1] = False
                    yield cara, eje, k + (s > 0), k, i, j, i1, j1, b

    def _hace_falta(self, cara, eje, vista):
        """Las caras de ese lado que alguien puede ver."""
        return vista & ~np.moveaxis(self.oculta[cara], eje, 0) if hasattr(self, "oculta") else vista

    def _con_huecos(self, cara, eje, s, vista):
        """Pocos rectángulos grandes por plano: cada uno abarca también dados vacíos, que en el dibujo van transparentes."""
        falta, brilla = self._hace_falta(cara, eje, vista), np.moveaxis(self.brilla, eje, 0)
        for k in range(vista.shape[0]):
            for b in (False, True):
                v = falta[k] & (brilla[k] == b)
                pendientes = [(0, 0, *v.shape)] if v.any() else []
                while pendientes:
                    i, j, i1, j1 = pendientes.pop()
                    q = v[i:i1, j:j1]
                    if not q.any():
                        continue
                    filas, columnas = np.flatnonzero(q.any(1)), np.flatnonzero(q.any(0))
                    i, i1, j, j1 = i + filas[0], i + filas[-1] + 1, j + columnas[0], j + columnas[-1] + 1
                    q = v[i:i1, j:j1]
                    if q.size - q.sum() <= self.HUECOS:
                        yield cara, eje, k + (s > 0), k, i, j, i1, j1, b
                        continue
                    # Se parte por la fila o la columna vacía más cercana al centro; si no hay ninguna, por la mitad del lado largo.
                    mejor = None
                    for lado in (0, 1):
                        cuenta = q.sum(1 - lado)
                        vacias = np.flatnonzero(cuenta == 0)
                        if len(vacias):
                            corte = vacias[np.argmin(np.abs(vacias - len(cuenta) / 2))]
                            nota = (0, abs(corte - len(cuenta) / 2) / len(cuenta))
                        else:
                            corte, nota = len(cuenta) // 2, (1, -len(cuenta))
                        if len(cuenta) > 1 and (mejor is None or nota < mejor[0]):
                            mejor = nota, lado, max(corte, 1)
                    _, lado, corte = mejor
                    pendientes += [(i, j, i + corte, j1), (i + corte, j, i1, j1)] if lado == 0 else [(i, j, i1, j + corte), (i, j + corte, i1, j1)]

    def _dibujo(self, cara, eje, k, i, j, i1, j1, brilla=False):
        """Los colores de un rectángulo, tal como los pide esa cara en el juego."""
        c = np.moveaxis(self.color, eje, 0)[k, i:i1, j:j1]
        if self.HUECOS:
            aqui = np.moveaxis(self.lleno, eje, 0)
            delante = np.moveaxis(self._detras(self.lleno, eje, 1 if cara in ("east", "up", "south") else -1), eje, 0)
            cual = (k, slice(i, i1), slice(j, j1))
            pedida = self._hace_falta(cara, eje, aqui & ~delante)[cual] & (np.moveaxis(self.brilla, eje, 0)[cual] == brilla)
            # Lo que queda entre dos dados llenos puede ir pintado: nadie lo ve, ni por delante ni por detrás, y así los bordes no clarean de lejos.
            # En una pieza translúcida se vería a través de ella: ahí solo se pintan las caras pedidas.
            tapado = aqui[cual] & delante[cual] if self.maciza else np.zeros_like(pedida)
            c = np.where(pedida[..., None], c, np.where(tapado[..., None], c[pedida].mean(0), 0))
        elif hasattr(self, "oculta"):
            # Lo que queda por dentro, de un solo color: el archivo pesa mucho menos.
            nadie = np.moveaxis(self._detras(self.lleno, eje, 1 if cara in ("east", "up", "south") else -1), eje, 0)[k, i:i1, j:j1]
            if nadie.any():
                c = np.where(nadie[..., None], c[~nadie].mean(0), c)
        return {
            "east": lambda: c[::-1, ::-1],
            "west": lambda: c[::-1],
            "up": lambda: c.transpose(1, 0, 2),
            "down": lambda: c.transpose(1, 0, 2)[::-1],
            "south": lambda: c.transpose(1, 0, 2)[::-1],
            "north": lambda: c.transpose(1, 0, 2)[::-1, ::-1],
        }[cara]()

    @staticmethod
    def _justo(medidas):
        """Reparte los dibujos, ya ordenados por altura, en la lámina cuadrada más pequeña que los admita, de 16 en 16 puntos. Cada uno va donde quede más arriba."""
        lado = -(-max(max(w for _, w in medidas), math.isqrt(sum(h * w for h, w in medidas))) // 16) * 16
        while True:
            cielo, sitios = np.zeros(lado, int), []
            for h, w in medidas:
                altos = np.lib.stride_tricks.sliding_window_view(cielo, w).max(1)
                x = int(np.argmin(altos))
                sitios.append((x + 1, int(altos[x]) + 1))
                cielo[x : x + w] = altos[x] + h
            if cielo.max() <= lado:
                return lado, sitios
            lado += 16

    def elementos(self, eje_modelo, tramo=None, justo=False):
        """@param justo ahorra sitio en la lámina del dibujo, que entonces no mide una potencia de dos"""
        trozos = [(q, self._dibujo(q[0], q[1], *q[3:9])) for q in self.laminas(tramo)]
        trozos.sort(key=lambda t: (-t[1].shape[0], -t[1].shape[1]))
        lado, sitios = 64, None
        if justo:
            lado, sitios = self._justo([(c.shape[0] + 2, c.shape[1] + 2) for _, c in trozos])
        while sitios is None:
            sitios, x, y, fila = [], 0, 0, 0
            for _, c in trozos:
                h, w = c.shape[0] + 2, c.shape[1] + 2
                if x + w > lado:
                    x, y, fila = 0, y + fila, 0
                if w > lado or y + h > lado:
                    sitios = None
                    break
                sitios.append((x + 1, y + 1))
                x, fila = x + w, max(fila, h)
            if sitios is None:
                lado *= 2
        im = np.zeros((lado, lado, 4), np.uint8)
        l = []
        for ((cara, eje, plano, k, i, j, i1, j1, brilla), c), (x, y) in zip(trozos, sitios):
            h, w = c.shape[:2]
            # Con un borde de su mismo color: sin él, en las juntas se colaría lo que hay detrás.
            im[y - 1 : y + h + 1, x - 1 : x + w + 1] = np.pad(np.round(c / 3) * 3, ((1, 1), (1, 1), (0, 0)), mode="edge")
            otros = [e for e in range(3) if e != eje]
            a, b = np.zeros(3), np.zeros(3)
            a[eje] = b[eje] = plano
            a[otros[0]], a[otros[1]], b[otros[0]], b[otros[1]] = i, j, i1, j1
            # Las esquinas, en la cuadrícula exacta. Con un margen, por pequeño que sea, cada lámina asoma por delante de su vecina: líneas y puntos sueltos.
            a, b = (self.a + v * self.dado - np.array(eje_modelo) + 8 for v in (a, b))
            if a.min() < -16.001 or b.max() > 32.001:
                raise ValueError(f"La escultura se sale de lo que admite el juego, de -16 a 32: {a.round(2)} a {b.round(2)}")
            q = 16 / lado
            e = {
                "from": [round(float(v), 3) for v in a],
                "to": [round(float(v), 3) for v in b],
                "shade_direction_override": "up",
                "faces": {cara: {"uv": [x * q, y * q, (x + w) * q, (y + h) * q], "texture": "#t"}},
            }
            if brilla:
                e["light_emission"] = 15
            l.append(e)
        return l, Image.fromarray(im)

    def escribir(self, ruta, eje=(0, 24, 0), tramo=None):
        l, im = self.elementos(eje, tramo)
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
        return len(l), im.size[0]

    def foto(self, giro_y=25, alto=8, t=8):
        """Vista de prueba, sin abrir el juego."""
        r = giro(0, giro_y).T
        r = giro(-alto) @ r
        caras = []
        for cara, eje, s in CARAS:
            n = np.zeros(3)
            n[eje] = s
            if (r @ n)[2] >= -0.02:
                continue
            fuera = np.roll(self.lleno, -s, eje)
            v = self.lleno & ~fuera
            idx = np.argwhere(v)
            o = [e for e in range(3) if e != eje]
            esq = np.zeros((4, 3))
            esq[:, eje] = s > 0
            esq[1, o[0]] = esq[2, o[0]] = esq[2, o[1]] = esq[3, o[1]] = 1
            p = (idx[:, None] + esq[None]) * self.dado + self.a - np.array((0, (self.a[1] + self.b[1]) / 2, 0))
            q = p @ r.T
            caras.append((q, self.color[v]))
        q, c = np.concatenate([a for a, _ in caras]), np.concatenate([b for _, b in caras])
        from PIL import ImageDraw

        lado = int(62 * t)
        im = Image.new("RGB", (lado, lado), (138, 178, 232))
        d = ImageDraw.Draw(im)
        for k in np.argsort(-q[:, :, 2].mean(1)):
            d.polygon([(lado / 2 - a[0] * t, lado / 2 - a[1] * t) for a in q[k]], fill=tuple(int(v) for v in c[k][:3]))
        return im
