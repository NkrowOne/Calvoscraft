"""El estilo común de las criaturas: ni cajas ni escalones. Las formas de Minecraft con los cantos redondeados, los colores lisos y una sola sombra, suave.

La forma básica es el cojín, entre el cubo y la bola. Cada hueso lleva una Redonda: unas cuantas formas, cada una con su propia malla de pocas caras lisas, hecha como la piel de los esbirros (piel.py).
Donde una se mete en otra queda un corte limpio. Se pinta con la luz ya puesta y se descuenta la que le va a dar el juego: así ninguna cara se queda en negro por mirar hacia otro lado.
"""
import copy

import numpy as np

from criaturas.bloques import Bloques
from liso import Liso, mirando, unitario
from molde import Molde, descontar, iluminar
from piel import Piel

#: Hasta dónde llega la sombra de lo que tapa la luz, en píxeles de modelo, y cuánto cuenta cada distancia.
TAPA = ((1.0, 0.10), (2.4, 0.13), (5.0, 0.12))
#: Lo que está más hondo que esto dentro de otra forma no se dibuja.
HUNDIDO = 0.4


def unitario_de(v):
    """Lo mismo que unitario(), de muchos a la vez."""
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def mete_lados(planta, cuanto):
    """Un polígono convexo con cada lado esa distancia hacia dentro. Lo que mete no puede pasar de lo que da de sí el lado más corto."""
    q = np.array(planta, float)
    if not cuanto:
        return q
    lados = np.roll(q, -1, 0) - q
    n = unitario_de(np.stack((-lados[:, 1], lados[:, 0]), -1))
    n *= np.sign(((q.mean(0) - q) * n).sum(-1, keepdims=True))
    sale = []
    for k in range(len(q)):  # donde se cruzan los dos lados que llegan a esa esquina
        a, b = n[k - 1], n[k]
        sale.append(np.linalg.solve((a, b), (a @ q[k - 1] + cuanto, b @ q[k] + cuanto)) if abs(a[0] * b[1] - a[1] * b[0]) > 1e-3 else q[k] + b * cuanto)
    return np.array(sale)


def redondo(r, n, desde=0.0, tosco=0):
    """Un polígono regular o, con `tosco`, algo torcido, como una piedra: cada número da uno distinto. @param desde los grados que se gira"""
    azar = np.random.default_rng(tosco)
    a = np.radians(desde) + 2 * np.pi * (np.arange(n) + (azar.uniform(-0.20, 0.20, n) if tosco else 0)) / n
    r = r * (azar.uniform(0.90, 1.12, n) if tosco else np.ones(n))
    return np.stack((np.cos(a) * r, np.sin(a) * r), 1)


class Redonda(Piel):
    """Lo que lleva un hueso. Las medidas, en la figura: con los pies en y = 0 y la cara hacia z negativa."""

    def __init__(self, caja, dado=0.4, px=2.0, basta=False, parejo=False):
        """@param px puntos del dibujo por píxel de modelo @param basta con menos caras, para lo que se ve pequeño, como un trofeo
        @param parejo si los rectángulos enteros llevan el dibujo igual de fino que lo recortado: para lo que tiene textura, como la piedra"""
        super().__init__(caja, dado, 0, px)
        self.formas, self.rellenos, self.basta, self.parejo, self._apunta, self._hecho = [], [], basta, parejo, None, []

    def cojin(self, c, r, p=3.0, g=None):
        """Entre la bola (p = 2) y la caja (p muy alto), con esos radios."""
        r = np.array(r, np.float32) * np.ones(3, np.float32)
        q = np.abs(self._local(c, g)) / r + 1e-4
        k = (q**p).sum(-1) ** (1 / p)
        return (k - 1) / np.linalg.norm(k[..., None] ** (1 - p) * q ** (p - 1) / r, axis=-1)

    def forma(self, d, material, caras=60, pinta=(), abierta=False):
        """Lo orgánico. @param d la forma, ya fundida con las que lleve @param caras cuántos triángulos quedan antes de juntar los que están en el mismo plano @param pinta (zona, material)…, lo que va de otro color
        @param abierta si por debajo no lleva nada, porque lo tapa otra forma"""
        self.formas.append((d.astype(np.float32), material, caras if isinstance(caras, tuple) else round(caras * (0.5 if self.basta else 1)), pinta, abierta))
        self.d = np.minimum(self.d, d)
        for q in (material, *(q for _, q in pinta)):
            if q not in self.materiales:
                self.materiales.append(q)
        return self

    def losa(self, c, medio, canto, material, g=None, pasos=2, sin="", pinta=(), bisel=None):
        """Una caja de cantos redondeados, hecha con rectángulos enteros: es la forma más limpia y la que menos caras lleva. @param medio lo que mide desde el centro @param canto el radio de los cantos
        @param pasos en cuántas franjas se redondea cada uno @param sin los lados que quedan tapados, por su letra: n, s, e, o, a (arriba) y b (abajo) @param bisel si solo se biselan los cantos de arriba y de abajo; si no se dice, en las bastas"""
        medio, g = np.array(medio, float), np.eye(3) if g is None else g
        canto = min(canto, medio.min() - 0.01)
        return self.forma(self.bloque(c, medio, canto, g), material, (np.array(c, float), medio, canto, g, pasos, sin, self.basta if bisel is None else bisel), pinta)

    def pisos(self, c, g, planta, niveles, material, pinta=()):
        """Una piedra de planta poligonal que sube por pisos: una placa biselada, un risco, una uña. Cada lado de cada piso es una cara lisa.
        @param c su origen @param g sus ejes, en columnas: a lo ancho, hacia arriba y a lo largo @param planta los puntos de la base, convexa, en los ejes primero y tercero
        @param niveles (alto, cuánto se mete cada lado, por cuánto se multiplica, cuánto se corre)…, de abajo arriba. Lo de debajo no se dibuja"""
        c, pisos = np.array(c, float), []
        if self.basta:  # de lejos no se ven ni los biseles ni las curvas de un cuerno
            niveles = [*niveles[:-1:2], niveles[-1]]
        for alto, mete, por, corre in niveles:
            q = mete_lados(planta, mete)
            q = (q - q.mean(0)) * por + q.mean(0) + corre
            pisos.append(c + q[:, :1] * g[:, 0] + alto * g[:, 1] + q[:, 1:] * g[:, 2])
        caras = [np.array((a[i], a[(i + 1) % len(a)], b[(i + 1) % len(a)], b[i])) for a, b in zip(pisos, pisos[1:]) for i in range(len(a))] + [pisos[-1]]
        # La forma, que da las sombras y los cantos: cada piso es lo que queda por dentro de todos sus lados.
        todo = np.concatenate(pisos)
        i = np.clip(np.floor((todo.min(0) - 6 - self.a) / self.dado).astype(int), 0, self.n)
        j = np.clip(np.ceil((todo.max(0) + 6 - self.a) / self.dado).astype(int), 0, self.n)
        corte = tuple(slice(a, b) for a, b in zip(i, j))
        p, d = self.p[corte], np.full(tuple(j - i), 99, np.float32)
        for a, b in zip(pisos, pisos[1:]):
            medio, e = np.concatenate((a, b)).mean(0), np.full(d.shape, -99, np.float32)
            for q in [np.array((a[k], a[(k + 1) % len(a)], b[k])) for k in range(len(a))] + [a[:3], b[:3]]:
                n = np.cross(q[1] - q[0], q[2] - q[0])
                if np.linalg.norm(n) > 1e-6:
                    n = unitario(n * np.sign(n @ (q[0] - medio)))
                    np.maximum(e, (p - q[0].astype(np.float32)) @ n.astype(np.float32), out=e)
            np.minimum(d, e, out=d)
        lleno = np.full(self.n, 6, np.float32)
        lleno[corte] = np.minimum(d, 6)
        return self.forma(lleno, material, tuple(caras), pinta)

    def pua(self, p, hacia, planta, largo, material, dobla=(0, 0), arriba=(0, 1, 0), pisos=((0.0, 1.0), (0.42, 0.80), (0.78, 0.46), (1.0, 0.14)), hondo=1.2):
        """Un cuerno, una uña, un diente o una púa: se afila y se va doblando. @param dobla lo que se corre la punta, a lo ancho y a lo largo de su base @param hondo lo que se mete en lo que tiene debajo"""
        n = unitario(hacia)
        w = unitario(np.array(arriba, float) - n * (n @ np.array(arriba, float)))
        dobla = np.array(dobla, float)
        return self.pisos(p, np.stack((np.cross(n, w), n, w), 1), np.array(planta, float), [(-hondo, 0, 1, 0), *((t * largo, 0, k, dobla * t * t) for t, k in pisos)], material)

    def techo(self, x, z):
        """A qué altura acaba por arriba lo que ya lleva la pieza en ese sitio: para plantar encima un diente o una púa."""
        i, k = (int(round((v - self.a[q]) / self.dado - 0.5)) for v, q in ((x, 0), (z, 2)))
        dentro = np.flatnonzero(self.d[i, :, k] < 0)
        return float(self.a[1] + (dentro.max() + 1) * self.dado) if len(dentro) else None

    def relleno(self, c, medio):
        """Una caja escondida bajo la superficie de lo orgánico: por la rendija que quede entre dos caras se ve ella, del mismo color, y no lo que haya detrás."""
        self.rellenos.append((np.array(c, float), np.array(medio, float)))
        return self

    def tallar(self, paleta, **_):
        self.entera, self.paleta = (self.a, self.d), paleta
        l = Liso(self.px, self.luz)
        for d, material, caras, pinta, abierta in self.formas:
            i = np.argwhere(d < 2)
            i, j = np.maximum(i.min(0) - 2, 0), np.minimum(i.max(0) + 3, self.n)
            e, corte = copy.copy(self), tuple(slice(a, b) for a, b in zip(i, j))
            e.a, e.n, e.d = self.a + i * self.dado, tuple(j - i), d[corte]
            e.pasos = [("pon", e.d, material, 0), *(("tinta", z[corte].astype(np.float32), q, 0) for z, q in pinta)]
            e._g = np.gradient(e._borroso(e._borroso(np.minimum(e.d, 4), 1), 1), self.dado)
            # Primero se apuntan todos los puntos, después se pintan de una vez, que es mucho más rápido, y por último se hacen las caras.
            e._apunta = []
            e._caras(Liso(self.px, self.luz), caras, abierta)
            n = np.cumsum([0, *(len(P) for P, _ in e._apunta)])
            color, brilla = e._pinta(*(np.concatenate(q) for q in zip(*e._apunta))) if n[-1] else (None, None)
            e._hecho, e._apunta = [(color[a:b], brilla[a:b]) for a, b in zip(n, n[1:])], None
            e._caras(l, caras, abierta)
        for c, medio in self.rellenos:
            self._g = np.gradient(self.d, self.dado)
            for i, u, v in ((0, 1, 2), (1, 2, 0), (2, 0, 1)):
                for s in (-1, 1):
                    self._recta(l, c + np.eye(3)[i] * s * medio[i], np.eye(3)[u], np.eye(3)[v] * -s, 2 * medio[u], 2 * medio[v], escondida=True)
        return l

    def _caras(self, l, caras, abierta):
        """Las de una sola forma."""
        if isinstance(caras, tuple):
            if np.ndim(caras[0]) == 1:
                return self._losa(l, *caras)
            medio = np.concatenate(caras).mean(0)
            for q in caras:
                self._plana(l, q, medio)
            return
        self.caras = caras
        v, c, n, area = self._malla()
        # Fuera los triángulos que quedan dentro de otra forma.
        w = np.array([(a, b, 1 - a - b) for a, b in ((1, 0), (0, 1), (0, 0), (1 / 3, 1 / 3), (0.5, 0.5), (0.5, 0), (0, 0.5), (0.6, 0.2), (0.2, 0.6), (0.2, 0.2))])
        ve = self._tapado(np.einsum("kj,ijl->ikl", w, v[c]).reshape(-1, 3)).reshape(len(c), -1).max(1) > -HUNDIDO
        if abierta:
            ve &= n[:, 1] > -0.9
        for g, u in self._grupos(v, c[ve], n[ve], area[ve]) if ve.any() else ():
            self._cara(l, v[c[ve][g]], u)

    def _losa(self, l, c, medio, canto, g, pasos, sin, bisel):
        dentro, ejes = medio - canto, np.eye(3)
        if bisel:
            return self._bisel(l, c, medio, dentro, canto, g, sin)
        fuera = {("eoabsn".index(q) // 2, 1 - 2 * ("eoabsn".index(q) % 2)) for q in sin}
        pon = lambda p, u, v, ancho, alto: self._recta(l, c + g @ p, g @ u, g @ v, ancho, alto)
        # Por el lado que no se hace, lo demás llega hasta el borde, sin redondear: si no, se vería una rendija.
        de, a = (np.array([t * (medio[i] if (i, t) in fuera else dentro[i]) for i in range(3)]) for t in (-1, 1))
        centro, largo = (a + de) / 2, a - de
        for i in range(3):
            j, k = (i + 1) % 3, (i + 2) % 3
            for s in (-1, 1):
                if (i, s) not in fuera:
                    pon(ejes[i] * s * medio[i] + ejes[j] * centro[j] + ejes[k] * centro[k], ejes[j], ejes[k] * -s, largo[j], largo[k])
            # Los cantos que van a lo largo de i.
            for s, t in ((s, t) for s in (-1, 1) for t in (-1, 1)):
                if (j, s) in fuera or (k, t) in fuera:
                    continue
                for q in range(pasos):
                    pa, pb = (np.cos(w) * s * ejes[j] + np.sin(w) * t * ejes[k] for w in (np.pi / 2 * q / pasos, np.pi / 2 * (q + 1) / pasos))
                    u = unitario(pb - pa)
                    v = np.cross(u, unitario(pa + pb))
                    pon(ejes[j] * s * dentro[j] + ejes[k] * t * dentro[k] + ejes[i] * centro[i] + canto * (pa + pb) / 2, u, v, canto * np.linalg.norm(pb - pa) + 0.03, largo[i])
        for s in np.array(np.meshgrid((-1, 1), (-1, 1), (-1, 1))).reshape(3, -1).T:
            if any((i, s[i]) in fuera for i in range(3)):
                continue
            t = ejes * s[:, None]
            medios = [unitario(t[i] + t[(i + 1) % 3]) for i in range(3)]
            for q in [t] if pasos == 1 else [(t[0], medios[0], medios[2]), (t[1], medios[1], medios[0]), (t[2], medios[2], medios[1]), medios]:
                q = np.array(q) * canto + s * dentro
                if (self._tapado(c + np.vstack((q, q.mean(0))) @ g.T) > -HUNDIDO).any():
                    self._cara(l, (c + q @ g.T)[None], g @ unitario(np.cross(q[1] - q[0], q[2] - q[0]) * np.sign(np.cross(q[1] - q[0], q[2] - q[0]) @ s)))

    def _bisel(self, l, c, medio, dentro, canto, g, sin):
        """La misma losa, con las esquinas de arriba y de abajo biseladas y los lados rectos: nueve caras, o catorce con las de debajo."""
        ejes, abajo, arriba = np.eye(3), "b" not in sin, "a" not in sin
        alto = np.array((-dentro[1] if abajo else -medio[1], dentro[1] if arriba else medio[1]))
        for t, hay in ((-1, abajo), (1, arriba)):
            if hay:
                self._recta(l, c + g @ (ejes[1] * t * medio[1]), g @ ejes[2], g @ ejes[0] * -t, 2 * dentro[2], 2 * dentro[0])
        for i, k, s in ((i, k, s) for i, k in ((0, 2), (2, 0)) for s in (-1, 1)):
            if "eoabsn"[2 * i + (s < 0)] in sin:
                continue
            fuera = ejes[i] * s
            lado = np.cross(ejes[1], fuera)
            self._recta(l, c + g @ (fuera * medio[i] + ejes[1] * alto.mean()), g @ lado, g @ -ejes[1], 2 * medio[k], np.ptp(alto))
            for t, hay in ((-1, abajo), (1, arriba)):
                if hay:
                    u, largo = lado * t, dentro[k] + canto / 2
                    self._recta(l, c + g @ (fuera * (medio[i] - canto / 2) + ejes[1] * t * (medio[1] - canto / 2)), g @ u, g @ unitario(fuera - ejes[1] * t), 2 * medio[k], canto * 2**0.5 + 0.03,
                                lambda a, b, r=canto * 2**0.5: np.abs(a) <= largo + b / r * canto + 0.25)

    def _recta(self, l, c, u, v, ancho, alto, corta=None, escondida=False):
        """Un rectángulo entero, si asoma algo. @param corta (a, b) -> lo que se dibuja de él, desde su centro"""
        if min(ancho, alto) < 0.05:
            return
        w, h = (max(1, round(q * self.px * (l.CORTE if self.parejo else 1))) for q in (ancho, alto))
        a, b = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, ((np.arange(h) + 0.5) / h - 0.5) * alto)
        P = (c + a[..., None] * u + b[..., None] * v).reshape(-1, 3)
        bordes = c + np.array([(x * ancho, y * alto) for x in (-0.5, 0, 0.5) for y in (-0.5, 0, 0.5)]) @ np.stack((u, v))
        if not escondida and max(self._tapado(P).max(), self._tapado(bordes).max()) < -HUNDIDO:
            return
        n = np.cross(v, u)
        mira = lambda P: np.where((self._rumbo(P) @ n < 0.1)[:, None], n, self._rumbo(P))
        color, brilla = self._color(P, l._hacia(mira(P)))
        esquina = mira(c + np.array([(-ancho, -alto), (ancho, -alto), (-ancho, alto), (ancho, alto)]) / 2 @ np.stack((u, v)))
        hay = np.ones((h, w), bool) if corta is None else corta(a, b)
        l.caras.append(dict(c=c, u=u, v=v, ancho=ancho, alto=alto, im=np.dstack((color.reshape(h, w, 3), np.where(hay, 255.0, 0))), luz=bool(brilla.all()), hacia=esquina.reshape(2, 2, 3)))

    def _plana(self, l, q, medio):
        """Una cara lisa y convexa, recortada por su borde. @param q sus puntos, en orden @param medio un punto de dentro de la pieza"""
        lados = np.roll(q, -1, 0) - q
        largo = np.linalg.norm(lados, axis=1)
        n = np.cross(q[1] - q[0], q[-1] - q[0]) if len(q) < 5 else sum(np.cross(a - q[0], b - q[0]) for a, b in zip(q[1:], q[2:]))
        if largo.max() < 0.1 or np.linalg.norm(n) < 1e-3:
            return
        n = unitario(n)
        n = n * (np.sign(n @ (q.mean(0) - medio)) or 1)
        u = lados[largo.argmax()] / largo.max()
        v = np.cross(u, n)
        t = (q - q.mean(0)) @ np.stack((u, v), 1)
        lo, hi = t.min(0), t.max(0)
        vuelta = np.roll(t, -1, 0)
        area = abs((t[:, 0] * vuelta[:, 1] - vuelta[:, 0] * t[:, 1]).sum()) / 2
        recta = area > 0.985 * np.prod(hi - lo)
        px = self.px * l.CORTE
        borde = 0.02 if recta else 0.5 / px + 0.03
        lo, hi = lo - borde, hi + borde
        (ancho, alto), c = hi - lo, q.mean(0) + np.stack((u, v), 1) @ ((lo + hi) / 2)
        w, h = max(1, round(ancho * px)), max(1, round(alto * px))
        a, b = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, ((np.arange(h) + 0.5) / h - 0.5) * alto)
        hay, t = np.ones((h, w), bool), t - (lo + hi) / 2
        if not recta:
            gira = np.sign((t[:, 0] * np.roll(t, -1, 0)[:, 1] - np.roll(t, -1, 0)[:, 0] * t[:, 1]).sum())
            for p, e in zip(t, np.roll(t, -1, 0) - t):
                if np.linalg.norm(e) > 1e-3:
                    e = e * gira / np.linalg.norm(e)
                    sobra = np.minimum(e[0] * (b - p[1]) - e[1] * (a - p[0]), 0)
                    hay &= sobra > -borde
                    # Lo que asoma por debajo de la vecina lleva el color del canto: si siguiera su degradado, se vería una raya.
                    a, b = a + sobra * e[1], b - sobra * e[0]
        P = (c + a[..., None] * u + b[..., None] * v)
        if not hay.any() or self._tapado(np.vstack((P[hay][:: max(1, int(hay.sum()) // 60)], q * 0.96 + q.mean(0) * 0.04))).max() < -HUNDIDO:
            return
        mira = lambda P: np.where((self._rumbo(P) @ n < 0.1)[:, None], n, self._rumbo(P))
        color, brilla = self._color(P.reshape(-1, 3), l._hacia(mira(P.reshape(-1, 3))))
        esquina = mira(c + np.array([(-ancho, -alto), (ancho, -alto), (-ancho, alto), (ancho, alto)]) / 2 @ np.stack((u, v)))
        l.caras.append(dict(c=c, u=u, v=v, ancho=ancho, alto=alto, im=np.dstack((color.reshape(h, w, 3), np.where(hay, 255.0, 0))), luz=bool(brilla.all()), hacia=esquina.reshape(2, 2, 3)))

    def _tapado(self, P):
        """A qué distancia queda de la superficie de toda la pieza."""
        from scipy.ndimage import map_coordinates

        a, d = self.entera
        return map_coordinates(d, ((P - a) / self.dado - 0.5).T, order=1, mode="nearest")

    def _color(self, P, n):
        """Cada vez que una cara pide sus colores: o se apunta, o ya están hechos."""
        if self._apunta is not None:
            self._apunta.append((P, n))
            return np.zeros((len(P), 3)), np.zeros(len(P), bool)
        return self._hecho.pop(0) if self._hecho else self._pinta(P, n)

    def _pinta(self, P, n):
        """@param n hacia dónde mira cada punto. Un material puede llevar, como los de molde.py, pinta(P, N), que da el color o un aclarado, y bulto(P), lo que sobresale cada punto: su luz queda pintada"""
        hueco = np.ones(len(P), np.float32)
        for paso, peso in TAPA:
            hueco -= peso * (1 - np.clip(self._tapado(P + n * paso) / paso, 0, 1))
        m, color, brilla = self._material(P), np.zeros((len(P), 3)), np.zeros(len(P), bool)
        for i, nombre in enumerate(self.materiales):
            w = m == i
            if w.any():
                q, p, g = self.paleta[nombre], P[w], n[w]
                c, filo = np.array(q["c"], float) * np.ones((len(p), 1)), np.zeros(len(p))
                if q.get("filo"):  # el canto: lo que tiene aire a los dos lados
                    filo = np.clip(1 + self._tapado(p - g * 1.1) / 1.1, 0, 1) ** 1.5
                if q.get("pinta"):
                    k = np.asarray(q["pinta"](p, g), float)
                    c = c * k[:, None] if k.ndim == 1 else k
                if q.get("bulto"):
                    e, alto = 0.22, q["bulto"]
                    r = np.stack([(alto(p + x * e) - alto(p - x * e)) / (2 * e) for x in np.eye(3)], -1)
                    g = unitario_de(g - (r - (r * g).sum(-1, keepdims=True) * g))
                color[w], brilla[w] = iluminar(c, g, hueco[w], filo, {"filo": 0, **q}), bool(q.get("luz"))
                if q.get("parejo"):  # cuánto pesa una luz igual por todas partes: lo que mira hacia atrás o hacia abajo no se queda a oscuras
                    color[w] += (c * (0.86 + 0.24 * hueco[w])[:, None] - color[w]) * q["parejo"]
        return np.clip(color, 0, 255), brilla


def estampa(l, c, mira, medida, pinta, px=6.0, arriba=(0, 1, 0), luz=False, trozos=(1, 1)):
    """Un dibujo plano y recortado encima de una pieza: un ojo, una boca, una grieta. Es una sola cara.
    @param c su centro @param mira hacia dónde da @param medida su ancho y su alto @param pinta (a, b) -> sus colores y dónde los hay, o cuánto tapan, de 0 a 1: a, hacia la derecha de quien lo mira, y b, hacia arriba, desde el centro
    @param trozos en cuántas caras se parte, a lo ancho y a lo alto. Lo que se lleva puesto necesita doce en cada hueso para tener luz suave (MINIMO, en cliente/Mallas.java)"""
    (u, v), n = mirando(unitario(mira), arriba), unitario(mira)
    w, h = (max(2, round(q * px)) for q in medida)
    a, b = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * medida[0], (0.5 - (np.arange(h) + 0.5) / h) * medida[1])
    color, hay = pinta(a, b)
    im = np.zeros((h, w, 4))
    im[..., :3], im[..., 3] = color, np.asarray(hay, float) * 255
    (nx, ny), (ancho, alto) = trozos, medida
    for i in range(nx):
        for j in range(ny):
            x0, x1, y0, y1 = w * i // nx, w * (i + 1) // nx, h * j // ny, h * (j + 1) // ny
            l.caras.append(dict(c=np.array(c, float) + u * ((x0 + x1) / 2 / w - 0.5) * ancho + v * ((y0 + y1) / 2 / h - 0.5) * alto, u=u, v=v, ancho=ancho * (x1 - x0) / w, alto=alto * (y1 - y0) / h, im=im[y0:y1, x0:x1].copy(), luz=luz,
                                hacia=np.tile(n, (2, 2, 1))))


def cristal(l, a, hacia, largo, r, color, n=5):
    """Un prisma con punta que da luz, clavado en la piedra: más oscuro en la raíz, casi blanco en la punta y con las aristas claras."""
    a, h, c, m = np.array(a, float), unitario(hacia), np.array(color, float), dict(c=(1, 1, 1), luz=True)
    b, tonos_de = a + h * largo * 0.68, (0.42, 0.78, 1.0, 1.18)

    def pinta(baja, sube, k):
        def color_de(vuelta, alto):
            t, arista = baja + (sube - baja) * alto, np.abs(((vuelta * n + 0.5) % 1) * 2 - 1)
            f = np.interp(t, (0, 0.35, 0.7, 1), tonos_de)[..., None] * k
            q = np.minimum(c * f + np.array((60, 30, 20)) * np.clip(t - 0.6, 0, 1)[..., None] * 2, 255)
            return q + (255 - q) * (0.34 * np.clip((arista - 0.72) / 0.28, 0, 1) * np.clip(t * 1.6 - 0.3, 0, 1))[..., None]

        return color_de

    for i in range(n):
        k = (1.0, 0.84, 0.95, 0.78, 1.0, 0.88)[i % 6]
        l.tronco(a - h * 2, b, r, r * 0.92, m, n, "", pinta(0, 0.66, k), lados=[i], px=l.px)
        l.tronco(b, a + h * largo, r * 0.92, 0.1, m, n, "", pinta(0.66, 1, k), lados=[i], px=l.px)


def flecos(l, linea, hacia, alto, color, **k):
    """Una tira recortada en briznas o mechones, que se ve por los dos lados: hierba, musgo que cuelga. Lo mismo que flecos() de molde.py."""
    m = Molde({"": dict(c=(1, 1, 1))}, l.px * l.CORTE)
    m.flecos(linea, hacia, alto, color, 1, **k)
    l.caras += iguala(m.liso.caras)


def iguala(caras):
    """Lo fino, con la misma luz por los dos lados, cuelgue o crezca."""
    for q in caras:
        n = np.cross(q["v"], q["u"])
        q["hacia"] = np.tile(unitario((0, 1, 0) + n * max(0.2, 0.05 - n[1])), (2, 2, 1))
    return caras


def espejada(l):
    """La misma pieza, vista en un espejo: la de la izquierda a partir de la de la derecha."""
    s, k = copy.copy(l), np.array((-1, 1, 1))
    s.caras = [{**q, "c": q["c"] * k, "u": -q["u"] * k, "v": q["v"] * k, "im": q["im"][:, ::-1].copy(), "hacia": q["hacia"][:, ::-1] * k} for q in l.caras]
    return s


def _cabe(q):
    """La cara, en dos si es tan grande que el juego no la admite: desde el centro del modelo, 24 píxeles."""
    largo = max(q["ancho"], q["alto"]) / 2
    if np.abs(q["c"]).max() + largo < 24 or largo < 4:
        return [q]
    h, w = q["im"].shape[:2]
    n, sale = q["hacia"], []
    for k in (0, 1):
        if q["ancho"] > q["alto"]:
            m = w // 2
            ancho, x = (m, m / 2) if k == 0 else (w - m, (w + m) / 2)
            f = m / w
            lado = n[:, :1] * (1 - f) + n[:, 1:] * f
            p = dict(c=q["c"] + q["u"] * (x / w - 0.5) * q["ancho"], ancho=q["ancho"] * ancho / w, im=q["im"][:, :m] if k == 0 else q["im"][:, m:], hacia=np.concatenate((n[:, :1], lado) if k == 0 else (lado, n[:, 1:]), 1))
        else:
            m = h // 2
            alto, y = (m, m / 2) if k == 0 else (h - m, (h + m) / 2)
            f = m / h
            lado = n[:1] * (1 - f) + n[1:] * f
            p = dict(c=q["c"] + q["v"] * (y / h - 0.5) * q["alto"], alto=q["alto"] * alto / h, im=q["im"][:m] if k == 0 else q["im"][m:], hacia=np.concatenate((n[:1], lado) if k == 0 else (lado, n[1:]), 0))
        sale += _cabe({**q, **p})
    return sale


class Redondas(Bloques):
    """Lo mismo que Bloques, con piezas lisas: se escriben y se miden igual."""

    def __init__(self, cenit=None):
        """@param cenit solo para las muy claras, que si no se ven a manchas grises al moverse: hacia dónde le queda el cielo a cada hueso, a medio camino entre todas sus posturas; el que falta, arriba (molde.al_cielo)"""
        super().__init__()
        self.cenit = cenit

    def _guarda(self, hueso, l, c, articula):
        for q in descontar(l, None if self.cenit is None else self.cenit.get(hueso, (0, 1, 0))).caras:  # lo que da luz mira hacia arriba, para que nada lo oscurezca, pero nunca hacia el lado de atrás de su cara: el juego daría por mala la luz de toda la pieza (cliente/Suaves.java)
            n = np.cross(q["v"], q["u"])
            if q["luz"] and n[1] < 0.05:
                q["hacia"] = np.tile(unitario((0, 1, 0) - n * (n[1] - 0.05)), (2, 2, 1))
        mal = sum(np.cross(q["v"], q["u"]) @ q["hacia"].reshape(-1, 3).sum(0) < 0 for q in l.caras)
        if mal > len(l.caras) // 20:
            raise ValueError(f"{hueso}: {mal} de sus {len(l.caras)} caras miran hacia atrás, y el juego no le pondría la luz suave")
        self.piezas[hueso], self.ejes[hueso], self.articula[hueso] = l, np.array(c, float), np.array(articula, float)
        return self

    def pon(self, hueso, forma, paleta, articula, encima=None):
        """@param articula la articulación de ese hueso, en la figura @param encima Liso -> lo que se añade ya recto o recortado, en los mismos píxeles"""
        l = forma.tallar(paleta)
        if encima:
            encima(l)
        esquinas = np.concatenate([q["c"] + np.array([(a * q["ancho"], b * q["alto"]) for a in (-0.5, 0.5) for b in (-0.5, 0.5)]) @ np.stack((q["u"], q["v"])) for q in l.caras])
        medio = (esquinas.max(0) + esquinas.min(0)) / 2
        for q in l.caras:
            q["c"] = q["c"] - medio
        l.caras = [p for q in l.caras for p in _cabe(q)]
        return self._guarda(hueso, l, medio, articula)

    def plano(self, hueso, c, mira, medida, pinta, articula, **k):
        """Un hueso que solo lleva un dibujo: un ojo abierto o la raya de uno cerrado."""
        return self.planos(hueso, articula, dict(c=c, mira=mira, medida=medida, pinta=pinta, **k))

    def planos(self, hueso, articula, *dibujos):
        """Un hueso que solo lleva dibujos: los dos ojos. @param dibujos lo que pide estampa()"""
        l, medio = Liso(), np.mean([np.array(q["c"], float) for q in dibujos], 0)
        for q in dibujos:
            estampa(l, **{**q, "c": np.array(q["c"], float) - medio})
        return self._guarda(hueso, l, medio, articula)

    def repite(self, hueso, de, corre, articula):
        """Otro hueso con el modelo de uno que ya está. @param corre cuánto más allá que el otro"""
        self.piezas[hueso], self.igual[hueso] = self.piezas[de], de
        self.ejes[hueso], self.articula[hueso] = self.ejes[de] + corre, np.array(articula, float)
        return self

    def espeja(self, hueso, de, articula):
        """Otro hueso con la pieza de uno que ya está, vista en un espejo."""
        self.piezas[hueso], self.articula[hueso] = espejada(self.piezas[de]), np.array(articula, float)
        self.ejes[hueso] = self.articula[hueso] + (self.ejes[de] - self.articula[de]) * (-1, 1, 1)
        return self


__all__ = ["Redonda", "Redondas", "cristal", "estampa", "flecos", "mete_lados", "redondo"]
