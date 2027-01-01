"""Lo que comparten los tres jefes de mazmorra y el capitán de la fortaleza: el taller donde se hacen sus telas y sus armas, las partes de un esqueleto y lo que todos saben hacer sobre dos piernas."""

import math

import numpy as np

from animador import M, sueltos
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import curva, giro
from liso import esquinas as rumbos, relleno, unitario
from molde import Molde, _aplanar, _ensancha, _hueco, _marcos, _pesos, _plano, iluminar


class Taller(Molde):
    """Un Molde que, además de envolver formas suaves, hace lo que tiene canto vivo (armas, botones, libros) y lo que es fino (telas, cadenas, papeles).
    Lo suave toma la luz de la escultura; lo demás, de su propia cara, y de la escultura solo las sombras de lo que tiene cerca."""

    def __init__(self, paleta, px=3.6, hondo=6.0):
        super().__init__(paleta, px, hondo)
        self.funde = 1.6
        self._seco, self._van = None, 0

    # --- Pintar lo que no sale de la escultura ---------------------------------------------------------------------------
    def pintar(self, P, N, partes, sale=3.0):
        if self._seco is None:
            return super().pintar(P, N, partes, sale)
        s, p, n = self._seco, _plano(P), _plano(N)
        q = self.paleta[s["material"]]
        otras = np.array([x not in s["suyas"] for x in self.parte], bool)
        hueco = np.ones(len(p))
        if s["sombra"] and otras.any():
            hueco = 1 - s["sombra"] * (1 - _hueco(p + n * 0.12, n, self.hondo, *self._listo(), otras))
        if s["hondo"] is not None:
            hueco = hueco * np.asarray(s["hondo"](p), float)
        filo = np.zeros(len(p))
        for a, b in s["aristas"]:
            ab = b - a
            t = np.clip((p - a) @ ab / max(ab @ ab, 1e-9), 0, 1)
            filo = np.maximum(filo, np.clip(1.5 - np.linalg.norm(p - a - t[:, None] * ab, axis=1) / s["canto"], 0, 1))
        bulto = s["bulto"] or q.get("bulto")
        if bulto is not None:
            e = 0.2
            r = np.stack([(bulto(p + x * e) - bulto(p - x * e)) / (2 * e) for x in np.eye(3)], -1)
            n = n - (r - (r * n).sum(-1, keepdims=True) * n)
            n = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
        c = np.ones((len(p), 3)) * np.array(q["c"], float)
        pinta = s["pinta"] or q.get("pinta")
        if pinta is not None:
            k = np.asarray(pinta(p, n), float)
            c = k if k.ndim == 2 else c * k[:, None]
        color = np.clip(iluminar(c, n, hueco, filo, q), 0, 255)
        return color.reshape(P.shape), np.full(P.shape[:-1], bool(q.get("luz")))

    def _dura(self, esquinas, normales, material, suyas=(), pinta=None, corte=None, aristas=(), canto=0.32, sombra=0.5, hondo=None, bulto=None, px=None):
        """Una cara con su propia luz, vista desde donde dicen las normales. @param corte P -> qué se dibuja @param aristas pares de puntos donde el borde brilla"""
        q, nq, px = [np.array(p, float) for p in esquinas], np.array(normales, float), px or self.px
        c, n = np.mean(q, 0), np.zeros(3)
        for p, r in zip(q, [*q[1:], q[0]]):
            n += np.cross(p - c, r - c)
        if np.linalg.norm(n) < 1e-6:
            return self
        n, mejor = unitario(n), None
        if n @ nq.mean(0) < 0:
            q, nq, n = q[::-1], nq[::-1], -n
        for p, r in zip(q, [*q[1:], q[0]]):  # el rectángulo más pequeño de los que se apoyan en uno de sus lados
            u = r - p
            u = u - n * (u @ n)
            if np.linalg.norm(u) < 1e-6:
                continue
            u = unitario(u)
            plano = np.array([((x - c) @ u, (x - c) @ np.cross(u, n)) for x in q])
            area = np.prod(plano.max(0) - plano.min(0))
            if mejor is None or area < mejor[0] - 1e-6:
                mejor = area, u, plano
        _, u, plano = mejor
        v, doble = np.cross(u, n), abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(plano, [*plano[1:], plano[0]])))
        # Un rectángulo casa solo; lo demás sale un poco, para que entre dos caras no quede una rendija.
        recta = doble / 2 > 0.985 * np.prod(plano.max(0) - plano.min(0))
        crece = _ensancha(plano, 0.02 if recta else 0.6 / px)
        (x0, y0), (x1, y1) = crece.min(0), crece.max(0)
        w, h = max(1, round((x1 - x0) * px)), max(1, round((y1 - y0) * px))
        A, B = np.meshgrid(x0 + (np.arange(w) + 0.5) / w * (x1 - x0), y0 + (np.arange(h) + 0.5) / h * (y1 - y0))
        hay = np.ones(A.shape, bool) if recta else relleno([[tuple(p) for p in crece]], A, B)
        if corte is not None:
            hay &= corte(c + A[..., None] * u + B[..., None] * v)
        if not hay.any():
            return self
        fy, fx = np.where(hay)
        a, b, e, f = fx.min(), fx.max() + 1, fy.min(), fy.max() + 1
        x0, x1, y0, y1 = x0 + (x1 - x0) * a / w, x0 + (x1 - x0) * b / w, y0 + (y1 - y0) * e / h, y0 + (y1 - y0) * f / h
        A, B, hay = A[e:f, a:b], B[e:f, a:b], hay[e:f, a:b]
        N = (_pesos(plano, A[hay], B[hay])[..., None] * nq).sum(-2)
        N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-9)
        self._seco = dict(material=material, suyas=set(suyas), pinta=pinta, aristas=[(np.array(i, float), np.array(j, float)) for i, j in aristas], canto=canto, sombra=sombra, hondo=hondo, bulto=bulto)
        color, da = self.pintar(c + A[hay][:, None] * u + B[hay][:, None] * v, N, ())
        self._seco = None
        im, brilla = np.zeros((*hay.shape, 4)), np.zeros(hay.shape, bool)
        im[:] = (*color.mean(0), 0)
        im[hay, :3], im[hay, 3], brilla[hay] = color, 255, da
        self._guarda(c + u * (x0 + x1) / 2 + v * (y0 + y1) / 2 - self._eje, u, v, n, x1 - x0, y1 - y0, im, brilla, hay, rumbos(A[hay] - (x0 + x1) / 2, B[hay] - (y0 + y1) / 2, N, x1 - x0, y1 - y0))
        return self

    def _malla(self, M, N, entero, polo_a, polo_b, partes, px=None, sale=3.0, sin=(), tapas="", como=None):
        """Las tapas, en tiras: el contorno casi nunca es plano y con una sola cara asoman rendijas."""
        super()._malla(M, N, entero, polo_a, polo_b, partes, px, sale, sin, como=como)
        V, m = _aplanar(M, entero, polo_a, polo_b), M.shape[1]
        for letra, i, s in (("a", 0, -1), ("b", -1, 1)):
            if letra in tapas:
                fuera = sum(np.cross(V[i][k] - V[i].mean(0), V[i][k - m + 1] - V[i].mean(0)) for k in range(m)) * s
                plana = unitario(fuera)  # las normales del borde miran hacia los lados: la tapa mira hacia donde mira la tapa
                for k in range((m - 1) // 2):
                    j = list(dict.fromkeys((k, k + 1, m - 2 - k, m - 1 - k)))
                    e, n = [V[i][x] for x in j], [unitario(N[i][x] * 0.3 + plana) for x in j]
                    d = np.cross(e[2] - e[0], e[-1] - e[1])
                    if len(e) == 4 and abs((e[1] - e[0]) @ d) / max(np.linalg.norm(d), 1e-9) > 0.12:
                        for x in ((0, 1, 2), (0, 2, 3)):
                            self.cara([e[y] for y in x][::s], [n[y] for y in x][::s], partes, px, sale)
                    else:
                        self.cara(e[::s], n[::s], partes, px, sale)
        return self

    def _nueva(self, parte):
        """El nombre de una parte que no se funde con nada."""
        if parte is None:
            self._van += 1
            parte = f"seco{self._van}"
        self.sueltas.add(parte)
        return parte

    # --- Piezas de canto vivo ----------------------------------------------------------------------------------------------
    def caja(self, c, medio, material, g=None, sin="", pinta=None, parte=None, forma=True, **k):
        """@param sin las caras que no hacen falta, por su letra, como en liso.py: n (delante), s, e (x positiva), o, a (arriba) y b @param pinta (P, N) desde el centro de la caja, o un diccionario letra -> función"""
        parte = self._nueva(parte)
        g = np.eye(3) if g is None else g
        if forma:
            self.pon(self.bloque(c, medio, min(medio) * 0.2, g), material, 0, parte)
        m, c = np.array(medio, float), np.array(c, float)
        o, G = self._p(c), self._g @ g
        for letra, i, s in (("n", 2, -1), ("s", 2, 1), ("e", 0, 1), ("o", 0, -1), ("a", 1, 1), ("b", 1, -1)):
            if letra in sin:
                continue
            j, l = (i + 1) % 3, (i + 2) % 3
            q = []
            for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                e = np.zeros(3)
                e[i], e[j], e[l] = s * m[i], a * m[j], b * m[l]
                q.append(o + G @ e * self._s)
            n = np.zeros(3)
            n[i] = s
            suya = pinta.get(letra) if isinstance(pinta, dict) else pinta
            self._dura(q, [G @ n] * 4, material, {parte}, None if suya is None else lambda P, N, f=suya: f((P - o) @ G / self._s, N), aristas=list(zip(q, [*q[1:], q[0]])), **k)
        return self

    def torno(self, perfil, material, lugar=(0, 0, 0), g=None, lados=10, tapas="", pinta=None, parte=None, desde=0.0, forma=True, filos=True, entre=None, **k):
        """Alrededor de su `y`: pares de (altura, radio), de abajo arriba. @param tapas a (la de abajo) y b (la de arriba) @param pinta (P, N) desde su centro @param entre los grados que se hacen"""
        parte = self._nueva(parte)
        g = np.eye(3) if g is None else g
        o, G = self._p(lugar), self._g @ g
        if forma:
            for (h0, r0), (h1, r1) in zip(perfil, perfil[1:]):
                if abs(h1 - h0) > 0.05:
                    self.pon(self.disco(np.array(lugar, float) + g @ (0, (h0 + h1) / 2, 0), max((r0 + r1) / 2, 0.1), abs(h1 - h0) / 2, 0.05, g), material, 0, parte)
        suya = None if pinta is None else lambda P, N: pinta((P - o) @ G / self._s, N)
        a = np.radians(desde) + (np.arange(lados + 1) * 2 * np.pi / lados if entre is None else np.radians(np.linspace(*entre, lados + 1)))
        crece = 1 + (1 / math.cos((a[1] - a[0]) / 2) - 1) * 0.55
        punto = lambda h, r, t: o + G @ np.array((math.sin(t) * r * crece, h, math.cos(t) * r * crece)) * self._s
        for i, ((h0, r0), (h1, r1)) in enumerate(zip(perfil, perfil[1:])):
            sube = np.array((h1 - h0, r0 - r1), float)
            sube /= max(np.linalg.norm(sube), 1e-9)
            for t0, t1 in zip(a, a[1:]):
                n = [G @ np.array((math.sin(t) * sube[0], sube[1], math.cos(t) * sube[0])) for t in (t0, t1, t1, t0)]
                q = [punto(h0, r0, t0), punto(h0, r0, t1), punto(h1, r1, t1), punto(h1, r1, t0)]
                if r0 < 0.06:
                    e, ne = q[1:], n[1:]
                elif r1 < 0.06:
                    e, ne = q[:3], n[:3]
                else:
                    e, ne = q, n
                self._dura(e, ne, material, {parte}, suya, aristas=[(q[0], q[1]), (q[3], q[2])] if filos else (), **k)
        for letra, (h, r), s in (("a", perfil[0], -1), ("b", perfil[-1], 1)):
            if letra in tapas and r > 0.05:
                q = [punto(h, r, t) for t in (a[:-1] if entre is None else a)]
                self._dura(q if s > 0 else q[::-1], [G @ (0, s, 0)] * len(q), material, {parte}, suya, aristas=list(zip(q, [*q[1:], q[0]])) if filos else (), **k)
        return self

    def argolla(self, c, radio, grueso, material, g=None, lados=10, caras=4, entre=(0, 360), parte=None, forma=True, aplasta=1.0, pinta=None, **k):
        """Un anillo tumbado, o un trozo. @param aplasta lo alto que es su grosor respecto a lo ancho"""
        parte = self._nueva(parte)
        g = np.eye(3) if g is None else g
        if forma:
            self.pon(self.aro(c, radio, grueso, g), material, 0, parte)
        entero = entre[1] - entre[0] >= 360
        t = np.radians(np.linspace(*entre, lados + 1))
        o, G = self._p(c), self._g @ g
        w = np.radians(45 if caras == 4 else 0) + np.arange(caras) * 2 * np.pi / caras
        crece = 1 + (1 / math.cos(math.pi / caras) - 1) * 0.6
        fuera = np.stack((np.sin(t), 0 * t, np.cos(t)), -1)
        N = np.cos(w)[None, :, None] * fuera[:, None] + np.sin(w)[None, :, None] * np.array((0, 1.0, 0))
        V = fuera[:, None] * radio + (np.cos(w)[None, :, None] * fuera[:, None] + np.sin(w)[None, :, None] * np.array((0, aplasta, 0))) * grueso * crece
        V, N = o + V @ G.T * self._s, N @ G.T
        suya = None if pinta is None else lambda P, N: pinta((P - o) @ G / self._s, N)
        self._rejilla(V, N, material, parte, suya, True, **k)
        if not entero:
            for i, s in ((0, -1), (-1, 1)):
                d = G @ np.cross((0, 1.0, 0), fuera[i]) * s
                self._dura(list(V[i]), [d] * caras, material, {parte}, suya, **k)
        return self

    def palo(self, puntos, radios, material, lados=6, puntas="", curvo=True, anillos=None, parte=None, forma=True, pinta=None, aplasta=(1.0, 1.0), arriba=(0, 1, 0), desde=0.0, **k):
        """Un tubo con sus propias luces: cables, mangos, cadenas de una vuelta. @param puntas a y b: si acaban en punta o con tapa"""
        parte = self._nueva(parte)
        radios = np.array(radios if hasattr(radios, "__len__") else [radios] * len(puntos), float)
        q = np.column_stack((np.array(puntos, float), radios))
        fino = curva(q, 40) if curvo and len(q) > 2 else np.stack([np.interp(np.linspace(0, len(q) - 1, 40), np.arange(len(q)), q[:, i]) for i in range(4)], -1)
        t = np.linspace(0, 1, anillos or len(q)) if anillos is None or np.ndim(anillos) == 0 else np.array(anillos, float)
        p = np.stack([np.interp(t, np.linspace(0, 1, 40), fino[:, i]) for i in range(4)], -1)
        if forma:
            self.pon(self.tubo(fino[:, :3], np.maximum(fino[:, 3], 0.05)), material, 0, parte)
        centro = np.array([self._p(x[:3]) for x in p])
        va = np.gradient(np.array([self._p(x[:3]) for x in fino]), axis=0)
        va = np.stack([np.interp(t, np.linspace(0, 1, 40), va[:, i]) for i in range(3)], -1)
        va /= np.maximum(np.linalg.norm(va, axis=1, keepdims=True), 1e-9)
        lado, sobre = _marcos(va, self._g @ np.array(arriba, float))
        a = np.radians(desde) + np.arange(lados) * 2 * np.pi / lados
        crece = 1 + (1 / math.cos(math.pi / lados) - 1) * 0.6
        N = np.cos(a)[None, :, None] * lado[:, None] / aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] / aplasta[1]
        V = centro[:, None] + (np.cos(a)[None, :, None] * lado[:, None] * aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] * aplasta[1]) * np.maximum(p[:, 3], 0.02)[:, None, None] * crece * self._s
        N /= np.linalg.norm(N, axis=-1, keepdims=True)
        self._rejilla(V, N, material, parte, pinta, True, **k)
        for letra, i, s in (("a", 0, -1), ("b", -1, 1)):
            if letra in puntas and p[i, 3] > 0.1:
                e = list(V[i])
                self._dura(e, [va[i] * s] * lados, material, {parte}, pinta, aristas=list(zip(e, [*e[1:], e[0]])), **k)
        return self

    def _rejilla(self, V, N, material, parte, pinta, vuelta, **k):
        """Una cara entre cada cuatro vértices. Las que miden cero se saltan y las que no quedan planas se parten."""
        m = V.shape[1]
        for i in range(len(V) - 1):
            for j in range(m if vuelta else m - 1):
                l = (j + 1) % m
                e, n = [V[i, j], V[i, l], V[i + 1, l], V[i + 1, j]], [N[i, j], N[i, l], N[i + 1, l], N[i + 1, j]]
                sirve = [x for x in range(4) if np.linalg.norm(e[x] - e[x - 1]) > 0.02]
                e, n = [e[x] for x in sirve], [n[x] for x in sirve]
                if len(e) < 3:
                    continue
                partes = [range(len(e))]
                if len(e) == 4:
                    d = np.cross(e[2] - e[0], e[3] - e[1])
                    if abs((e[1] - e[0]) @ d) / max(np.linalg.norm(d), 1e-9) > 0.3:
                        partes = ((0, 1, 2), (0, 2, 3)) if np.linalg.norm(e[2] - e[0]) < np.linalg.norm(e[3] - e[1]) else ((0, 1, 3), (1, 2, 3))
                for x in partes:
                    self._dura([e[y] for y in x], [n[y] for y in x], material, {parte}, pinta, **k)
        return self

    def plancha(self, anillos, z0, z1, material, lugar=(0, 0, 0), g=None, canto_=None, pinta=None, sin="", parte=None, forma=None, **k):
        """Una silueta recortada, de `z0` (la que mira hacia delante) a `z1`: el borde, en x e y, y después sus huecos. @param sin n o s, si una cara no se ve, y c, sin canto"""
        parte = self._nueva(parte)
        anillos = [list(q) for q in (anillos if np.ndim(anillos[0][0]) else [anillos])]
        g = np.eye(3) if g is None else g
        o, G = self._p(lugar), self._g @ g
        todos = np.array(anillos[0], float)
        (x0, y0), (x1, y1) = todos.min(0), todos.max(0)
        if forma is not False:
            self.pon(self.bloque(np.array(lugar, float) + g @ ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), 0.1, g), material, 0, parte)
        sitio = lambda x, y, z: o + G @ np.array((x, y, z), float) * self._s
        suya = None if pinta is None else lambda P, N: pinta((P - o) @ G / self._s, N)

        def corte(P):
            L = (P - o) @ G / self._s
            return relleno(anillos, L[..., 0], L[..., 1])

        bordes = [(a, b) for q in anillos for a, b in zip(q, [*q[1:], q[0]])]
        for letra, z, s in (("n", z0, -1), ("s", z1, 1)):
            if letra not in sin:
                q = [sitio(x, y, z) for x, y in ((x0, y0), (x1, y0), (x1, y1), (x0, y1))]
                recta = len(anillos) == 1 and len(anillos[0]) <= 4
                if recta:
                    q = [sitio(x, y, z) for x, y in anillos[0]]
                self._dura(q, [G @ (0, 0, s)] * len(q), material, {parte}, suya, None if recta else corte, [(sitio(*a, z), sitio(*b, z)) for a, b in bordes], **k)
        if "c" not in sin:
            for i, q in enumerate(anillos):
                area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(q, [*q[1:], q[0]]))
                for a, b in zip(q, [*q[1:], q[0]]):
                    n = np.array((b[1] - a[1], a[0] - b[0], 0.0)) * (1 if (area > 0) == (i == 0) else -1)
                    if np.linalg.norm(n) < 1e-6:
                        continue
                    e = [sitio(*a, z0), sitio(*b, z0), sitio(*b, z1), sitio(*a, z1)]
                    self._dura(e, [G @ unitario(n)] * 4, canto_ or material, {parte}, suya, None, [(e[0], e[1]), (e[3], e[2])], **k)
        return self

    # --- Lo que es fino --------------------------------------------------------------------------------------------------------
    def manto(self, rejilla, material, forro=None, corte=None, bulto=None, hondo=None, oscuro=0.8, parte=None, dos=True, **k):
        """Una tela sin grosor, que se ve por los dos lados. @param rejilla filas de puntos, de arriba abajo; vistas desde fuera, de izquierda a derecha @param forro el material de dentro @param hondo P -> cuánta luz le llega"""
        parte = self._nueva(parte)
        V = np.array([[self._p(p) for p in f] for f in rejilla])
        dx, dy = np.gradient(V, axis=1), np.gradient(V, axis=0)
        N = np.cross(dx, -dy)
        N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-9)
        self._rejilla(V, N, material, parte, None, False, corte=corte, bulto=bulto, hondo=hondo, **k)
        if dos:
            dentro = (lambda P: oscuro * np.ones(len(P))) if hondo is None else (lambda P: oscuro * np.asarray(hondo(P), float))
            self._rejilla(V, -N, forro or material, parte, None, False, corte=corte, bulto=None if bulto is None else lambda P: -bulto(P), hondo=dentro, **k)
        return self

    def estampa(self, c, u, v, ancho, alto, pinta, material, dos=True, px=None, **k):
        """Un dibujo recortado: una cadena, un papel, unas gafas. @param u, v hacia la derecha y hacia abajo de quien lo mira @param pinta (x, y) desde el centro -> color y qué se dibuja"""
        u, v, c = np.array(u, float), np.array(v, float), np.array(c, float)
        u = unitario(u)
        v = unitario(v - u * (u @ v))
        o, U, W = self._p(c), self._g @ u, self._g @ v
        for s in (1, -1) if dos else (1,):
            q = [o + (U * a * ancho / 2 + W * b * alto / 2) * self._s for a, b in ((-1, 1), (1, 1), (1, -1), (-1, -1))]
            xy = lambda P: ((P - o) @ U / self._s, (P - o) @ W / self._s)
            self._dura(q[::s], [np.cross(W, U) * s] * 4, material, (), lambda P, N: pinta(*xy(P))[0], lambda P: pinta(*xy(P))[1], px=px, **k)
        return self


# --- Dibujos de las telas ------------------------------------------------------------------------------------------------------
def pano(claro, medio, oscuro, s=1, sucio=None):
    """Un paño: aguas anchas y una trama que apenas se nota. @param sucio (altura, color): desde ahí hacia abajo, el bajo manchado"""
    def pinta(P, N):
        r = 0.62 * ruido(P, (2.0, 3.4, 2.0), 3, 60 + s) + 0.38 * ruido(P, 0.55, 2, 70 + s)
        c = tonos(r, (0.26, oscuro), (0.5, medio), (0.78, claro))
        return c if sucio is None else tono(c, sucio[1], 0.7 * suave(sucio[0], 0, P[..., 1] + 2.5 * ruido(P, 1.4, 2, 80 + s)))
    return pinta


#: Lo que llevan los dos esqueletos.
HUESO = {
    "hueso": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(0.65 * ruido(P, 1.7, 3, 21) + 0.35 * ruido(P, 0.5, 2, 22), (0.2, (168, 146, 104)), (0.45, (214, 196, 152)), (0.75, (240, 228, 194))), brillo=0.16, filo=0.5),
    "diente": dict(c=(246, 236, 204), pinta=lambda P, N: 0.88 + 0.22 * ruido(P, 0.7, 2, 4), brillo=0.3, filo=0.3),
    "negro": dict(c=(26, 18, 22)),
    "oro": dict(c=(240, 184, 62), pinta=lambda P, N: 0.84 + 0.28 * ruido(P, 1.2, 2, 8), metal=0.5, brillo=0.45, filo=0.7),
}


def cadena(ancho, paso):
    """Eslabones para una estampa: de frente y de canto, uno sí y otro no."""
    def pinta(x, y):
        k = y / paso
        par, r = np.floor(k) % 2 < 1, (k % 1 - 0.5) * paso
        frente = np.abs(np.hypot(x * 1.25, r) - ancho * 0.55) < ancho * 0.24
        canto = (np.abs(x) < ancho * 0.2) & (np.abs(r) < paso * 0.62)
        return np.ones((*x.shape, 3)) * (236, 182, 62) * (0.75 + 0.35 * (x < 0))[..., None], np.where(par, frente, canto)
    return pinta


# --- Partes de un esqueleto ----------------------------------------------------------------------------------------------------
def puno_huesudo(m, parte, r=0.9, s=-1, material="hueso", px=None):
    """Una mano cerrada alrededor de un palo que va por `y`; la muñeca, detrás. Con m.en() se pone en su sitio. @param r el radio del palo @param s de qué lado queda el dorso"""
    m.pon(m.bloque((s * (r + 0.55), 0, 0.5), (0.8, 1.95, 1.5), 0.6), material, 0, parte)
    for k in range(4):
        y = 1.7 - 1.13 * k
        m.pon(m.tubo([(s * (r + 0.8), y, -0.6), (s * (r * 0.8 + 0.3), y, -r - 0.85), (-s * r * 0.5, y, -r - 0.85), (-s * (r + 0.65), y, -0.2), (-s * r, y, r * 0.8)], (0.6, 0.66, 0.56, 0.52, 0.4)), material, 0.1, parte)
    m.pon(m.tubo([(s * (r + 0.2), 1.9, 1.3), (-s * 0.2, 2.3, r + 0.8), (-s * (r + 0.7), 1.7, 0.7)], (0.65, 0.58, 0.45)), material, 0.3, parte)
    for k in range(3):
        m.tinta(m.disco((-s * 0.5, 1.13 - 1.13 * k, -0.6), r + 1.3, 0.13), "negro", parte)
    m.funda(parte, [(0, -2.6, 0), (0, 2.9, 0)], 8, (0.06, 0.28, 0.5, 0.74, 0.95), puntas="ab", arriba=(0, 0, -1), desde=22.5, px=px)
    return m


def zapato(m, pie, p, s, largo=7.6, ancho=1.45, tacon=2.2, alto=2.6, material="cuero", suela="suela", pico=0.4, px=None):
    """Un zapato de suela plana y empeine alto, con la puntera un poco hacia fuera. @param p el tobillo @param alto lo que levanta el tobillo del suelo @param pico lo ancha que es la puntera, respecto al resto"""
    x, y, z = p
    q = lambda a, h, d: (x + s * a, h, z + d)
    m.pon(m.tubo([q(0, alto + 1.2, 0.1), q(0, alto * 0.5, 0.1)], (ancho * 0.72, ancho * 0.95)), material, 0, pie)
    m.pon(m.curva([q(0, 1.0, tacon - ancho * 0.9), q(0.1, 1.15, -largo * 0.2), q(0.35, 0.85, -largo * 0.58), q(0.6, 0.55, -largo + ancho * pico)], (ancho * 0.92, ancho * 0.98, ancho, ancho * pico)), material, 0.5, pie)
    m.pon(m.tubo([q(0, alto * 0.9, -0.4), q(0.15, 1.3, -largo * 0.42)], (ancho * 0.7, ancho * 0.6)), material, 0.5, pie)
    m.quita(m.bloque(q(0, -2, 0), (ancho * 4, 2.0, largo * 3)), 0, pie)
    m.tinta(m.bloque(q(0, 0, 0), (ancho * 4, 0.62, largo * 3)), suela, pie)
    m.pieza(pie, p)
    m.funda(pie, [q(0, 1.0, tacon + 0.5), q(0, 1.0, 0), q(0.35, 0.9, -largo * 0.58), q(0.66, 0.6, -largo - 0.5)], 5, (0.05, 0.26, 0.52, 0.76, 0.95), puntas="ab", arriba=(0, 1, 0), desde=90, px=px)
    return m


def mano_huesuda(m, parte, muneca, palma, dedos, r=0.5, material="hueso", lados=4, px=None):
    """Una mano abierta. @param muneca, palma de dónde a dónde va la palma @param dedos por cada uno, los puntos por los que pasa; el primero, el pulgar"""
    m.cuerno([muneca, palma], (r * 1.25, r * 2.1), material, 6, 2, puntas="b", curvo=False, parte=parte, aplasta=(1.0, 0.6), px=px)
    for i, d in enumerate(dedos):
        m.cuerno(d, [r * 1.15] + [r] * (len(d) - 2) + [r * 0.55], material, lados, len(d), puntas="b", parte=f"{parte}_{i}", px=px)
        m.sueltas.add(f"{parte}_{i}")
    return m


# === Cómo se mueven ============================================================================================================
def de_pie(f, huesos):
    """Las dos piernas y los dos brazos se doblan solos, hacia donde los dobla la escultura."""
    def dobla(a, b, c):
        a, b, c = (np.array(huesos[h][1], float) for h in (a, b, c))
        d = unitario(c - a)
        return unitario((b - a) - d * ((b - a) @ d))

    for k in "01":
        f.pata(f"pie{k}", f"muslo{k}", f"cana{k}", dobla=dobla(f"muslo{k}", f"cana{k}", f"pie{k}"))
    for n in "ab":
        f.pata(f"mano_{n}", f"brazo_{n}", f"ante_{n}", dobla=dobla(f"brazo_{n}", f"ante_{n}", f"mano_{n}"), planta=False)
    return f


def apunta(abajo, frente=(0, 0, -1)):
    """Cómo queda un arma que se esculpió de pie. @param abajo hacia dónde va su extremo de abajo @param frente hacia dónde mira lo que tenía delante"""
    y = -unitario(np.array(abajo, float))
    z = -np.array(frente, float)
    z = unitario(z - y * (z @ y))
    return M(*sueltos(np.stack((np.cross(y, z), y, z), -1)))


def con_punta(mano, punta, largo, n="a", arma="arma", frente=(0, 0, -1)):
    """Una mano que se apoya en algo largo. @param mano (x, z): la altura sale de lo que mide @param punta dónde queda el extremo de abajo"""
    dx, dz = mano[0] - punta[0], mano[1] - punta[2]
    y = punta[1] + math.sqrt(max(1.0, largo * largo - dx * dx - dz * dz))
    return {f"@mano_{n}": dict(en=(mano[0], y, mano[1])), arma: apunta((-dx, punta[1] - y, -dz), frente)}


def codo(f, n, hacia, sitio=(0, 0, 0)):
    """Hacia dónde apunta un codo, respecto al tronco: para eso hay un hueso «hombro» que no se ve. @param sitio cuánto se adelanta o se encoge el hombro"""
    a, b = f.patas[f"mano_{n}"]["dobla"], unitario(np.array(hacia, float))
    e = np.cross(a, b)
    k = np.array(((0, -e[2], e[1]), (e[2], 0, -e[0]), (-e[1], e[0], 0)))
    return {f"hombro_{n}": dict(giro=tuple(sueltos(np.eye(3) + k + k @ k / max(1 + a @ b, 1e-3))), sitio=sitio)}


def junta(*claves):
    """Varias listas de claves, en orden."""
    return sorted((c for l in claves for c in l), key=lambda c: c[0])


def habla(a, b, veces):
    """La quijada, de un momento a otro, con sílabas más y menos abiertas."""
    return [(a + (b - a) * i / (2 * veces), {"mandibula": (-(3 + (11 + 5 * ((i * 7) % 3)) * (i % 2)), 0, 0)}) for i in range(2 * veces + 1)]


def _puesto(f, postura):
    """Dónde queda cada hueso en una postura, sin contar manos ni pies."""
    p = {h: v if isinstance(v, dict) else dict(giro=v) for h, v in postura.items() if h[0] != "@"}
    return f.poner({h: f.huesos[h]["reposo"] + np.array(v["giro"], float) for h, v in p.items() if "giro" in v and not isinstance(v["giro"], M)}, {h: np.array(v["sitio"], float) for h, v in p.items() if "sitio" in v})


def suelto(f, postura, hueso, en):
    """El `sitio` que hay que darle a un hueso para que, con esa postura, su articulación quede en ese punto de la figura."""
    o, m, _ = _puesto(f, {h: v for h, v in postura.items() if h != hueso})[f.huesos[hueso]["de"]]
    return tuple(m.T @ (np.array(en, float) - o) - f.huesos[hueso]["eje"])


def giro_de(f, postura, hueso, grados):
    """Los grados que hay que darle a un hueso para que, con esa postura, quede girado así respecto a la figura."""
    return tuple(sueltos(_puesto(f, {h: v for h, v in postura.items() if h != hueso})[f.huesos[hueso]["de"]][1].T @ giro(*grados)))


def anda(f, nombre, zancada, velocidad, claves, alto=3.0, apoyo=0.6, punta=24, retraso=None, bola=4.6, talon=1.9, tobillo=2.6, mete=0.0, patea=(0, 0), pies=None):
    """Una marcha de dos piernas en la que el pie rueda: llega de talón, se apoya entero y se despide con la puntera, sin hundirla. @param bola, talon, tobillo lo que hay del tobillo a donde dobla el pie, al talón y al suelo @param mete cuánto cruza cada pie hacia el centro @param patea cuánto levanta el talón por detrás y cuánto se lo lleva hacia atrás, para andar con falda"""
    pies = pies or {"pie0": 0.0, "pie1": 0.5}

    def rueda(u, x):
        y = z = 0.0
        if u < apoyo:
            w = u / apoyo
            a = punta * 0.6 * max(0, 1 - w * 6) - punta * max(0, w - 0.75) * 4
        else:
            w = (u - apoyo) / (1 - apoyo)
            a = -punta * (1 - w) ** 2 + punta * 0.6 * w * w
            y, z = (math.sin(math.pi * w ** 0.75) * k for k in patea)
        q = np.radians(abs(a))
        s, c = np.sin(q), 1 - np.cos(q)
        return (x, y + bola * s - tobillo * c, z - bola * c - tobillo * s) if a < 0 else (x, y + talon * s - tobillo * c, z + tobillo * s + talon * c)

    ruedan = [(t, {"@" + p: rueda((t - fase) % 1, -mete if p[-1] == "0" else mete) for p, fase in pies.items()}, "lineal") for t in np.linspace(0, 1, 41)]
    return f.marcha(nombre, zancada, velocidad, pies, junta(claves, ruedan), alto=alto, apoyo=apoyo, punta=punta, retraso=retraso)
