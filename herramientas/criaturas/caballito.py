"""Los cuatro caballos del tiovivo de Gus: tallas de feria de madera lacada, con la crin y la cola en ondas. Cada uno es una sola pieza, que sube y baja con el tiovivo."""

import math

import numpy as np

from campo import DISCO, PON
from criaturas.criatura import montar
from criaturas.pelaje import celdas, ruido, suave, tono, tonos
from escultor import curva, giro
from liso import mirando, unitario
from molde import LUZ, Molde, _ensancha, _llega, _marcos, _plano, iluminar

CENTRO, ZOOM, MEDIDA = (0, 1, 0), 30.0, (460, 460)
#: Se talla cuatro veces más grande y se encoge al final: los pliegues y las sombras del molde están pensados para algo de cuarenta píxeles, y el caballo mide diez.
AUMENTO = 4
BLANCO, NEGRO, CASTANO, ROSA = range(4)
HUESOS = {"raiz": (None, (0, 0, 0)), "caballo": ("raiz", (0, 0, 0))}


# --- El taller ------------------------------------------------------------------------------------------------------------------
def _al_bies(q, px):
    """Cuánto hay que sacar cada lado de una cara para que se dibujen todos los puntos que toca."""
    l = np.roll(q, -1, 0) - q
    l = l / np.maximum(np.linalg.norm(l, axis=1), 1e-9)[:, None]
    caja = lambda e: np.ptp(np.stack((q @ e, q @ (-e[1], e[0]))), axis=1)
    e = min((x for x in l if x.any()), key=lambda e: np.prod(caja(e)))  # el lado en que el molde apoya el rectángulo
    lado = caja(e) + 1.2 / px
    punto = lado / np.maximum(np.round(lado * px), 1)
    m = 0.5 * (punto[0] * np.abs(l @ (-e[1], e[0])) + punto[1] * np.abs(l @ e))
    return np.maximum(m, np.roll(m, 1))


class Talla(Molde):
    """Un molde para figuras pequeñas que se ven de cerca: las caras casan sin rendijas y sin bordes de sierra, las que nadie ve no se hacen, y se le pueden pegar calcomanías y cintas."""

    def __init__(self, paleta, px, hondo=5.0):
        super().__init__(paleta, px, hondo)
        #: Lo que tapa a lo demás: (parte, cuánto hay que estar metido en ella para no verse).
        self.tapan = ()
        #: Centro de una cara -> puntos de dibujo por píxel, para lo que se mira más de cerca.
        self.detalle = None

    def cara(self, esquinas, normales, partes=(), px=None, sale=3.0, como=None):
        q = np.array(esquinas, float)
        c = q.mean(0)
        px = px or (self.detalle(c) if self.detalle else self.px)
        for parte, hondo in self.tapan:
            if self.distancia(np.concatenate((q, c[None], (q + c) / 2)), {parte}).max() < -hondo:
                return self
        # El molde saca cada lado 0,72 puntos de dibujo, y los bordes quedan erizados. Aquí, solo lo justo para que no falte ningún punto de los que toca la cara: medio si el lado va con la cuadrícula y algo más si va al bies.
        n = sum(np.cross(r - c, s - c) for r, s in zip(q, np.roll(q, -1, 0)))
        if np.linalg.norm(n) > 1e-6:
            n = unitario(n)
            u = unitario(q[1] - q[0]) if np.linalg.norm(q[1] - q[0]) > 1e-6 else unitario(q[2] - q[1])
            v = np.cross(n, u)
            plano = np.stack(((q - c) @ u, (q - c) @ v), -1)
            alabeo = np.minimum(1.2 * np.abs((q - c) @ n), 0.5)  # una esquina que no está en el plano de su cara tiene que salir más
            d = (_ensancha(plano, 1.0) - plano) * (_al_bies(plano, px) + alabeo - 0.72 / px)[:, None]
            q = q + d[:, :1] * u + d[:, 1:] * v
        antes = len(self.liso.caras)
        super().cara(list(q), normales, partes, px, sale, como)
        for x in self.liso.caras[antes:]:
            self._cuadra(x)
        return self

    def _cuadra(self, c, tope=0.34):
        """Una cara que es casi un rectángulo se dibuja entera: así su borde es recto y no va en dientes de sierra."""
        hay = c["im"][..., 3] > 0
        if hay.all() or not hay.any(1).all() or self.abre is not None:
            return
        a, b = hay.argmax(1), hay.shape[1] - 1 - hay[:, ::-1].argmax(1)
        if max(a.max(), (hay.shape[1] - 1 - b).max()) / hay.shape[1] * c["ancho"] > tope:
            return
        j = np.arange(hay.shape[1])
        c["im"] = np.take_along_axis(c["im"], np.clip(j[None], a[:, None], b[:, None])[..., None], 1)

    def tronco(self, a, b, ra, rb, material, lados=5, parte=None, tapas="b", desde=0.0, arriba=(0, 1, 0), px=None, como=None):
        """Un trozo de cono con la base plana: un casco, un botón, un tapón. @param tapas qué extremos se cierran"""
        a, b = self._p(a), self._p(b)
        eje = unitario(b - a)
        lado, sobre = (q[0] for q in _marcos(eje[None], self._g @ np.array(arriba, float)))
        parte = parte or f"tronco{len(self.op)}"
        self._forma(PON, [(DISCO, (*(a + b) / 2, *np.stack((lado, eje, -sobre), -1).ravel(), (ra + rb) / 2 * self._s, np.linalg.norm(b - a) / 2, 0, 0.15 * self._s))], material, 0, parte)
        t = np.radians(desde) + np.arange(lados) * 2 * np.pi / lados
        D = np.cos(t)[:, None] * lado + np.sin(t)[:, None] * sobre
        crece = 1 + (1 / math.cos(math.pi / lados) - 1) * 0.6
        M = np.stack([p + D * r * crece * self._s for p, r in ((a, ra), (b, rb))])
        return self._malla(M, np.stack((D - eje * 0.05, D + eje * 0.05)), True, False, False, {parte}, px, 1.2, tapas=tapas, como=como)

    def lamina(self, c, mira, ancho, alto, pinta, px=5.0, arriba=(0, 1, 0), dos=False, **material):
        """Una calcomanía: un rectángulo plano que solo se ve donde tiene dibujo. @param pinta (a, b) -> color, dónde lo hay y, si no es plana, hacia dónde mira; a y b, desde el centro, hacia la derecha y hacia arriba
        @param dos si se ve también por detrás"""
        n = self._g @ unitario(mira)
        u, v = mirando(n, self._g @ np.array(arriba, float))
        an, al = ancho * self._s, alto * self._s
        w, h = max(1, round(an * px)), max(1, round(al * px))
        A, B = np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, (0.5 - (np.arange(h) + 0.5) / h) * alto)
        for detras in (False, True)[: 1 + dos]:
            color, hay, N = (*pinta(-A if detras else A, B), None)[:3]
            hay, uu, nn = np.broadcast_to(hay, A.shape), -u if detras else u, -n if detras else n
            if not hay.any():
                continue
            N = np.broadcast_to(nn, (*A.shape, 3)) if N is None else N[..., :1] * (-uu if detras else uu) - N[..., 1:2] * v + N[..., 2:3] * nn
            im = np.zeros((h, w, 4))
            im[..., :3] = np.clip(iluminar(np.broadcast_to(np.asarray(color, float), (*A.shape, 3)), N, np.ones(A.shape), np.zeros(A.shape), material), 0, 255)
            im[..., 3] = np.where(hay, 255, 0)
            im[~hay, :3] = im[hay][:, :3].mean(0)
            y, x = np.where(hay)
            x0, x1, y0, y1 = x.min(), x.max() + 1, y.min(), y.max() + 1
            self.liso.caras.append(dict(c=self._p(c) + uu * ((x0 + x1) / 2 / w - 0.5) * an + v * ((y0 + y1) / 2 / h - 0.5) * al - self._eje, u=uu, v=v, ancho=(x1 - x0) / w * an, alto=(y1 - y0) / h * al, im=im[y0:y1, x0:x1].copy(), luz=False))
        return self

    def tira(self, puntos, lado, ancho, pinta, px=5.0, dos=True, **material):
        """Una cinta que pasa por esos puntos. @param lado hacia dónde queda su anchura @param pinta (a lo ancho, de -1 a 1; a lo largo, de 0 a 1) -> color y dónde lo hay @param dos si se ve por los dos lados; puede darse tramo a tramo"""
        q = np.array(puntos, float)
        largos = np.linalg.norm(np.diff(q, axis=0), axis=1)
        for i, (a, b) in enumerate(zip(q, q[1:])):
            d = (b - a) / largos[i]
            w = unitario(np.array(lado, float) - d * (np.array(lado, float) @ d))
            self.lamina((a + b) / 2, np.cross(d, w), largos[i] + 0.15, ancho, lambda x, y, i=i: pinta(y / ancho * 2, (largos[:i].sum() + largos[i] / 2 + x) / largos.sum()), px, w, dos if isinstance(dos, bool) else dos[i], **material)
        return self

    def posa(self, c, mira, ancho, alto, arriba=(0, 1, 0), aire=0.06, ladea=0.3, hasta=4.0):
        """Dónde poner una calcomanía para que quede pegada a la malla que ya está hecha y no se hunda en ninguna parte: prueba inclinaciones y se queda con la que menos aire deja.
        @param mira hacia dónde da, más o menos @param ladea lo que puede apartarse de ahí @param hasta cuánto puede subir o bajar: lo que quede más lejos no cuenta @return el centro y hacia dónde mira"""
        n = self._g @ unitario(mira)
        u, v = mirando(n, self._g @ np.array(arriba, float))
        o = self._p(c) - self._eje
        A, B = (q.ravel() for q in np.meshgrid(np.linspace(-1, 1, 13), np.linspace(-1, 1, 13)))
        dentro = np.hypot(A, B) <= 1
        A, B = A[dentro] * ancho * self._s / 2, B[dentro] * alto * self._s / 2
        P = o + A[:, None] * u + B[:, None] * v
        H = np.full(len(P), -4.0)
        for f in self.liso.caras:
            nf = np.cross(f["u"], f["v"])
            if abs(nf @ n) < 0.15:
                continue
            h = (f["c"] - P) @ nf / (nf @ n)
            q = P + h[:, None] * n - f["c"]
            i, j = (((q @ np.array(f[k])) / f[m] + 0.5) * d for k, m, d in (("v", "alto", f["im"].shape[0]), ("u", "ancho", f["im"].shape[1])))
            ok = (i >= 0) & (j >= 0) & (i < f["im"].shape[0]) & (j < f["im"].shape[1]) & (np.abs(h) < hasta)
            ok[ok] = f["im"][i[ok].astype(int), j[ok].astype(int), 3] > 0
            H[ok] = np.maximum(H[ok], h[ok])
        mejor = min(((H - x * A - y * B).max(), x, y) for x in np.linspace(-ladea, ladea, 13) for y in np.linspace(-ladea, ladea, 13))
        return self._g.T @ (o + self._eje + n * (mejor[0] + aire) - self._o) / self._s, self._g.T @ unitario(n - mejor[1] * u - mejor[2] * v)

    def toca(self, partes, desde, hacia=(0, 0, 1)):
        """Dónde da en esas partes una línea recta que llega desde fuera, y hacia dónde mira la superficie ahí. Con las medidas de donde se esté trabajando."""
        o, d = self._p(desde), self._g @ unitario(hacia)
        t = _llega(_plano(o[None]), _plano(d[None]), 60.0, *self._listo(), self._usa(partes))[0]
        p = o + d * max(t, 0)
        e = np.eye(3) * 0.3
        return self._g.T @ (p - self._o) / self._s, self._g.T @ unitario(self.distancia(p + e, partes) - self.distancia(p - e, partes))

    def aligera(self):
        """En una figura rígida, quita las caras que otras tapan del todo, se mire desde donde se mire."""
        k = np.arange(60) + 0.5
        f, g = np.arccos(1 - 2 * k / 60), np.pi * (1 + 5**0.5) * k
        rumbos = np.stack((np.sin(f) * np.cos(g), np.cos(f), np.sin(f) * np.sin(g)), -1)
        for l in (l for l in self.piezas.values() if l.caras):
            C, U, V = (np.array([q[c] for q in l.caras]) for c in "cuv")
            N, mide = np.cross(V, U), np.array([(q["ancho"], q["alto"]) for q in l.caras])
            hay = [q["im"][..., 3] > 0 for q in l.caras]
            forma = np.array([a.shape for a in hay])
            hoja, desde = np.concatenate([a.ravel() for a in hay]), np.concatenate(([0], np.cumsum(forma.prod(1))[:-1]))
            quedan = []
            for i, q in enumerate(l.caras):
                y, x = np.where(hay[i])
                cual = np.linspace(0, len(y) - 1, min(len(y), 90)).astype(int)
                P = C[i] + ((x[cual] + 0.5) / forma[i, 1] - 0.5)[:, None] * mide[i, 0] * U[i] + ((y[cual] + 0.5) / forma[i, 0] - 0.5)[:, None] * mide[i, 1] * V[i] + N[i] * 0.02
                D = rumbos[rumbos @ N[i] > 0.05]
                da = N @ D.T  # solo tapan las que miran hacia quien mira
                libre = np.ones((len(P), len(D)), bool)
                for j in np.flatnonzero(((C - C[i]) @ N[i] + np.abs(U @ N[i]) * mide[:, 0] / 2 + np.abs(V @ N[i]) * mide[:, 1] / 2 > 0.02) & (np.arange(len(C)) != i)):
                    t = ((C[j] - P) @ N[j])[:, None] / np.where(da[j] > 1e-3, da[j], 1)
                    d = P[:, None] + t[..., None] * D - C[j]
                    a, b = (d @ U[j] / mide[j, 0] + 0.5) * forma[j, 1], (d @ V[j] / mide[j, 1] + 0.5) * forma[j, 0]
                    da_en = (da[j] > 1e-3) & (t > 0) & (a >= 0) & (b >= 0) & (a < forma[j, 1]) & (b < forma[j, 0])
                    da_en[da_en] = hoja[desde[j] + b[da_en].astype(int) * forma[j, 1] + a[da_en].astype(int)]
                    libre &= ~da_en
                    if not libre.any():
                        break
                if libre.any():
                    quedan.append(q)
            l.caras = quedan
        return self

    def encoge(self, k):
        """Lo deja todo k veces más pequeño."""
        for l in self.piezas.values():
            for q in l.caras:
                q["c"], q["ancho"], q["alto"] = q["c"] / k, q["ancho"] / k, q["alto"] / k
        return self


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
#: El pelo de cada uno, y sus arreos: en la sombra, el suyo y donde les da la luz.
PELOS = ((228, 225, 224), (62, 54, 72), (178, 98, 50), (232, 226, 225))
ARREOS = (((14, 44, 128), (40, 100, 212), (124, 188, 255)), ((132, 14, 26), (232, 52, 44), (255, 196, 84)), ((8, 84, 62), (30, 156, 108), (132, 236, 164)), ((156, 28, 92), (240, 92, 160), (255, 178, 212)))
LACA = dict(brillo=0.42, fino=22, filo=0.34)
DORADO = dict(brillo=0.55, fino=16, metal=0.4, filo=0.45)
#: La cabeza: dónde se une al cuello y cuánto la baja. En su sitio, el hocico queda hacia z negativa.
NUCA, BAJA = np.array((0, 15.6, -12.0)), giro(x=-34)


def oro(P, N):
    """Pan de oro: anaranjado en la sombra y casi blanco donde le da la luz."""
    t = 0.50 + 0.36 * N[..., 1] + 0.14 * np.abs(N[..., 0]) + 0.30 * (ruido(P, 1.5, 3, 61) - 0.5)
    return tonos(t, (0.05, (182, 98, 24)), (0.40, (242, 168, 44)), (0.70, (255, 208, 86)), (1.0, (255, 246, 186)))


def rebote(pinta, cuanto=0.9, tinte=(1.2, 0.95, 0.5)):
    """Lo mismo, con la luz que devuelve el suelo en lo que mira hacia abajo o hacia atrás: sin ella, a la sombra, el oro se ve verdoso y el blanco, gris. @param tinte de qué color es esa luz"""
    return lambda P, N: pinta(P, N) * (1 + cuanto * np.clip(-(N @ LUZ), 0, 1)[..., None] * np.array(tinte))


class Ondas:
    """Pelo y plumas tallados: cada mechón tiene su línea, y los surcos la siguen retorciéndose."""

    def __init__(self, colores):
        self.colores, self.lineas = colores, []

    def mechon(self, puntos, radios, surcos=4, vuelta=0.6, claro=1.0):
        """@param surcos cuántos lleva alrededor @param vuelta cuántas da de la raíz a la punta @param claro hasta dónde llega el color de la punta"""
        q = curva(np.column_stack((np.array(puntos, float), radios)), 28)
        q, r = q[:, :3], np.maximum(q[:, 3], 0.3)
        d = np.gradient(q, axis=0)
        largo = np.linalg.norm(d, axis=1)
        d /= largo[:, None]
        lado = np.cross(d, (0.0, 1.0, 0.0)) + np.array((1e-3, 0, 0))
        lado /= np.linalg.norm(lado, axis=1, keepdims=True)
        self.lineas.append((q, r, d, lado, np.cross(lado, d), largo, surcos, vuelta, claro))

    def _donde(self, P):
        """Cuánto lleva recorrido de su mechón, de 0 a 1, y lo alto que queda en los surcos: 0, en el fondo; 1, en el lomo."""
        lejos, t, h = (np.empty((len(self.lineas), len(P))) for _ in range(3))
        for k, (q, radio, d, lado, sobre, largo, surcos, vuelta, claro) in enumerate(self.lineas):
            i = ((P[:, None] - q[None]) ** 2).sum(-1).argmin(1)
            r = P - q[i]
            va = (r * d[i]).sum(-1)
            x, y = (r * lado[i]).sum(-1), (r * sobre[i]).sum(-1)
            lejos[k] = np.hypot(np.hypot(x, y), np.maximum(np.abs(va) - largo[i], 0)) / radio[i]
            u = (i + np.clip(va / largo[i], -0.5, 0.5)) / (len(q) - 1)
            t[k], h[k] = u * claro, np.abs(np.sin(np.arctan2(x, y) * surcos / 2 + np.pi * vuelta * u)) ** 0.7
        w = np.exp(-9 * (lejos - lejos.min(0)))
        entre = np.sort(lejos, 0)[:2]  # donde se tocan dos mechones, un surco
        return (w * t).sum(0) / w.sum(0), (w * h).sum(0) / w.sum(0) * (0.25 + 0.75 * suave(0.0, 0.22, entre[-1] - entre[0]) if len(lejos) > 1 else 1)

    def bulto(self, P):
        return 0.75 * self._donde(_plano(P))[1]

    def pinta(self, P, N):
        t, h = self._donde(_plano(P))
        a, b, c = self.colores
        return tonos(-0.06 + 0.66 * t + 0.42 * h + 0.16 * (ruido(P, 1.4, 2, 12) - 0.5), (0.0, a), (0.45, b), (1.0, c))


def _en_manta(P):
    """Cuánto se mete cada punto en la manta desde su borde; negativo, fuera."""
    baja = -2.8 + 0.050 * (P[..., 2] - 0.6) ** 2
    a, b = P[..., 1] - baja, 6.3 - np.abs(P[..., 2] - 0.6)
    k = np.clip(0.5 + 0.5 * (b - a) / 1.8, 0, 1)
    return b * (1 - k) + a * k - 1.8 * k * (1 - k)


def _correas(P):
    """A qué distancia queda del centro de la correa más cercana: el petral, que rodea el pecho; la grupera, que llega a la cola; y la cincha."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    petral = np.where(z < -4.5, np.abs(y - (2.0 - 0.040 * (z + 4.5) ** 2)), 9)
    grupa = np.where(z > 5.0, np.minimum(np.abs(y - (1.4 - 0.030 * (z - 6.0) ** 2)), np.where(y > 2, x, 9)), 9)
    return petral, grupa, np.where(y < 1, np.abs(z - 0.6), 9)


def _pelo(cual):
    """La capa de cada caballo, sin arreos."""
    base = np.array(PELOS[cual], float)

    def pinta(P, N):
        y, z = P[..., 1], P[..., 2]
        c = base * (0.98 + 0.05 * ruido(P, 2.6, 2, 3))[..., None]
        if cual in (BLANCO, ROSA):  # lo que no mira hacia arriba, más claro: en el blanco, la sombra se hace gris enseguida
            c = c * (1.10 + 0.55 * np.clip(-(N @ LUZ), 0, 1) - 0.12 * np.clip(N[..., 1], 0, 1))[..., None]
            a, _, _ = celdas(P, 2.3, 5)  # rodado: lunares claros sobre un tono muy suave, en la grupa
            c = tono(c, (164, 176, 208) if cual == BLANCO else (240, 176, 198), suave(4.0, 8.0, z) * suave(-6.0, -1.0, y) * suave(0.22, 0.42, a) * 0.62)
        elif cual == NEGRO:
            c = tono(c, (110, 88, 140), np.clip(N[..., 1], 0, 1) * 0.35)
        else:
            c = tono(c, (232, 164, 96), suave(-0.1, -0.9, N[..., 1]) * 0.5)
        return c

    return pinta


def _cuerpo(cual):
    """El cuerpo y el cuello con todos los arreos: la manta con su cenefa y sus flecos, el petral, la grupera y la cincha."""
    pelo, (oscuro, suyo, claro) = _pelo(cual), (np.array(q, float) for q in ARREOS[cual])

    def pinta(P, N):
        z = P[..., 2]
        c, d, dorado = pelo(P, N), _en_manta(P), oro(P, N)
        petral, grupa, cincha = _correas(P)
        correa = np.minimum(petral, grupa)
        c = tono(c, c * 0.55, suave(1.9, 1.0, correa) * 0.7)
        c = np.where((correa < 1.15)[..., None], dorado, c)
        c = np.where((correa < 0.72)[..., None], tono(oscuro, suyo, 0.75), c)
        c = np.where((cincha < 1.5)[..., None], dorado, c)
        c = np.where((cincha < 1.1)[..., None], tono(oscuro, suyo, 0.35), c)
        # Los flecos, que cuelgan de la manta por abajo.
        hebra = np.abs((z * 1.15) % 1 - 0.5) * 2
        cuelga = (d <= 0) & (d > -1.6 + 0.5 * hebra) & (np.abs(z - 0.6) < 5.8)
        c = tono(c, c * 0.5, suave(-2.7, -1.0, d) * (d <= 0) * 0.7)
        c = np.where(cuelga[..., None], dorado * (0.62 + 0.45 * (1 - hebra))[..., None], c)
        manta = tonos(0.42 + 0.20 * (ruido(P, 1.2, 2, 8) - 0.5) + 0.10 * N[..., 1], (0.0, oscuro), (0.45, suyo), (1.0, claro))
        manta = _motivo(cual, P, d, manta, dorado)
        manta = np.where((d < 1.05)[..., None], dorado, manta)
        manta = np.where((np.abs(d - 1.75) < 0.17)[..., None], dorado, manta)
        return np.where((d > 0)[..., None], manta, c)

    return pinta


def _motivo(cual, P, d, c, dorado):
    """Lo que lleva bordado la manta de cada uno: estrellas, llamas, tréboles o corazones."""
    u, v = (P[..., 2] - 0.6 + 1.8) % 3.6 - 1.8, P[..., 1] - 0.75
    if cual == BLANCO:
        hay = np.hypot(u, v) < 0.74 + 0.48 * np.cos(5 * (np.arctan2(v, u) - np.pi / 2))
    elif cual == NEGRO:
        w = P[..., 2] - 0.6
        k = np.round(w / 1.9)
        t = (P[..., 1] + 1.2 - 0.05 * w * w) / (2.5 + 1.1 * (k % 2 == 0))
        hay = (d > 1.9) & (t < 1) & (np.abs(w - k * 1.9 + 0.35 * np.sin(t * 5)) < 1.0 * np.clip(1 - t, 0, 1) ** 0.7)
        return np.where(hay[..., None], tonos(t, (0.0, (255, 236, 140)), (0.5, (255, 186, 62)), (1.0, (255, 128, 44))), c)
    elif cual == CASTANO:
        hay = np.minimum.reduce([np.hypot(u - 0.62 * math.sin(k), v - 0.62 * math.cos(k)) for k in (0, 2.1, 4.2)]) < 0.60
        hay |= (np.abs(u - 0.12 * v) < 0.17) & (v < 0) & (v > -1.5)
    else:
        hay = (np.hypot(np.abs(u) - 0.66, v - 0.45) < 0.78) | (v < 0.5) & (np.abs(u) < (v + 1.3) * 0.82)
    return np.where((hay & (d > 2.0) & (np.abs(P[..., 2] - 0.6) < 5.2))[..., None], dorado, c)


def _relieve(P):
    """Lo que sobresalen la manta y las correas."""
    a, b, c = _correas(P)
    return 0.55 * suave(-0.15, 0.35, _en_manta(P)) + 0.45 * suave(1.35, 0.95, np.minimum(a, b)) + 0.3 * suave(1.7, 1.3, c) - 0.10 * suave(0.22, 0.05, np.abs(_en_manta(P) - 1.15))


def _de_la_cara(cual):
    """La cabeza: el pelo, el hocico de otro tono, la boca con sus dientes y la cabezada. Con las medidas de su sitio."""
    pelo, (oscuro, suyo, _) = _pelo(cual), (np.array(q, float) for q in ARREOS[cual])
    hocico = ((204, 172, 184), (120, 92, 118), (118, 66, 44), (252, 170, 184))[cual]

    def pinta(P, N):
        q, n = (P - NUCA) @ BAJA, N @ BAJA
        x, y, z = np.abs(q[..., 0]), q[..., 1], q[..., 2]
        c = pelo(P, N)
        if cual == CASTANO:  # el lucero
            c = np.where(((x < 0.85 + 0.35 * np.sin(z * 0.9)) & (n[..., 1] > 0.15))[..., None], np.array((252, 242, 228), float), c)
        c = tono(c, hocico, suave(-7.4, -9.2, z + 0.25 * y) * 0.85)
        raya = -2.35 - 0.10 * (z + 7)
        boca = (np.abs(y - raya) < 0.46) & (z < -5.6) & (y < 0)
        c = np.where(boca[..., None], np.where((y > raya)[..., None], np.array((470, 456, 430), float), np.array((170, 36, 54), float)), c)  # los dientes, más que blancos: quedan a la sombra del hocico
        c = np.where((np.hypot(x - 1.35, (y + 0.35) * 0.8) < 0.52)[..., None] & (z < -9)[..., None], np.array((52, 26, 34), float), c)
        # La cabezada: muserola, frontalera, y de una a otra, la carrillera.
        t = np.clip(((y - 1.0) * -2.3 + (z + 1.7) * -4.7) / (2.3**2 + 4.7**2), 0, 1)
        correa = np.minimum.reduce([np.abs(z + 6.3 - 0.12 * y), np.where(y > 0.2, np.abs(z + 1.7 - 0.2 * (y - 1)), 9), np.where(x > 1.2, np.hypot(y - 1.0 + 2.3 * t, z + 1.7 + 4.7 * t), 9)])
        c = tono(c, c * 0.6, suave(1.0, 0.5, correa) * 0.6)
        c = np.where((correa < 0.46)[..., None], tono(oscuro, suyo, 0.8), c)
        boton = np.minimum(np.hypot(y - 1.0, z + 1.7), np.hypot(y + 1.3, z + 6.4))
        return np.where(((boton < 0.92) & (x > 1.0))[..., None], oro(P, N) * (1.6 - 0.6 * (np.abs(boton - 0.52) < 0.12))[..., None], c)

    return pinta


def _de_la_pata(cual):
    """Las patas: más oscuras hacia abajo, y los calcetines blancos del castaño."""
    pelo = _pelo(cual)

    def pinta(P, N):
        c = pelo(P, N)
        baja = suave(-4.0, -10.0, P[..., 1])
        sube = np.min([np.linalg.norm(P - np.array(p[3]), axis=-1) for par in _patas(cual) for p in par], 0)
        if cual == NEGRO:  # llamas que le suben desde los cascos
            d = sube / (2.2 + 4.0 * suave(0.30, 0.75, ruido(P, (0.9, 2.6, 0.9), 2, 18)))
            return np.where((d < 1)[..., None], tonos(d, (0.0, (255, 236, 150)), (0.35, (255, 176, 60)), (0.75, (236, 74, 36)), (1.0, (150, 20, 26))), c)
        if cual == CASTANO:
            return tono(tono(c, (96, 48, 30), suave(7.5, 2.5, sube) * 0.8), (250, 240, 228), suave(3.3, 2.9, sube - 0.5 * ruido(P, 1.0, 2, 6)))
        return tono(c, (150, 162, 198) if cual == BLANCO else (240, 170, 190), baja * 0.55)

    return pinta


def _silla(cual):
    """Terciopelo acolchado, con un botón dorado en cada punto donde se cosen los rombos, y el aro por el que entra la barra."""
    oscuro, suyo, claro = ARREOS[cual]

    def rombos(P):
        return np.abs(np.sin(np.pi * (P[..., 0] + P[..., 2]) / 2.9)) * np.abs(np.sin(np.pi * (P[..., 0] - P[..., 2]) / 2.9))

    def pinta(P, N):
        x, z = P[..., 0], P[..., 2]
        c = tonos(0.18 + 0.30 * rombos(P) + 0.16 * (ruido(P, 1.1, 2, 10) - 0.5), (0.0, oscuro), (0.5, suyo), (1.0, claro))
        u, v = (x + z) / 2.9, (x - z) / 2.9
        boton, r = np.hypot(u - np.round(u), v - np.round(v)) < 0.16, np.hypot(x, z)
        return np.where(((boton | (r > 2.3) & (r < 3.0)) & (N[..., 1] > 0.72))[..., None], oro(P, N), c)

    return dict(c=(1, 1, 1), pinta=pinta, bulto=lambda P: 0.55 * np.sqrt(rombos(P)), brillo=0.25, fino=8, filo=0.4)


def _borren(cual):
    """El respaldo y el borrén: terciopelo con el canto dorado."""
    oscuro, suyo, _ = ARREOS[cual]
    alto = lambda P: np.where(P[..., 2] > 0, 1 - np.hypot(P[..., 0] / 4.4, (P[..., 1] - 5.4) / 4.1), 1 - np.hypot(P[..., 0] / 3.0, (P[..., 1] - 5.4) / 3.4))
    return dict(c=(1, 1, 1), pinta=lambda P, N: np.where(((alto(P) < 0.20) | (np.abs(N[..., 2]) < 0.5))[..., None], oro(P, N), tono(oscuro, suyo, 0.35 + 0.5 * ruido(P, 1.2, 2, 15))), bulto=lambda P: 0.4 * suave(0.24, 0.16, alto(P)), brillo=0.25, fino=12, metal=0.25, filo=0.45)


def paleta(cual):
    ondas, plumas = Ondas(ARREOS[cual]), Ondas(ARREOS[cual])
    de_la_oreja = _pelo(cual)
    return ondas, plumas, {
        "cuerpo": dict(c=(1, 1, 1), pinta=_cuerpo(cual), bulto=_relieve, **LACA),
        "cabeza": dict(c=(1, 1, 1), pinta=_de_la_cara(cual), **LACA),
        "pata": dict(c=(1, 1, 1), pinta=_de_la_pata(cual), **LACA),
        "crin": dict(c=(1, 1, 1), pinta=ondas.pinta, bulto=ondas.bulto, brillo=0.25, fino=10, filo=0.5),
        "pluma": dict(c=(1, 1, 1), pinta=plumas.pinta, bulto=plumas.bulto, brillo=0.25, fino=10, filo=0.5),
        "oreja": dict(c=(1, 1, 1), pinta=lambda P, N: tono(de_la_oreja(P, N), (214, 120, 130) if cual != NEGRO else (130, 70, 96), suave(-0.35, -0.6, N[..., 2]) * 0.8), **LACA),
        "silla": _silla(cual),
        "borren": _borren(cual),
        "oro": dict(c=(1, 1, 1), pinta=rebote(oro), **DORADO),
    }


# --- Calcomanías ------------------------------------------------------------------------------------------------------------------------
def _ojo(cual, s):
    """Un ojo pintado, con su párpado y sus pestañas. @param s 1 o -1: hacia qué lado queda la nuca, visto de frente"""
    iris, lid = ((40, 104, 190), (226, 120, 30), (70, 130, 66), (150, 76, 150))[cual], ARREOS[cual][1]

    def pinta(a, b):
        x, y = a * s, b
        arriba = 1.15 * np.sqrt(np.clip(1 - (np.abs(x + 0.1) / 1.72) ** 2.2, 0, 1)) + 0.12 * x
        abajo = -0.85 * np.sqrt(np.clip(1 - (np.abs(x + 0.1) / 1.72) ** 2, 0, 1)) + 0.12 * x
        c = np.ones((*a.shape, 3)) * np.array((255, 252, 246), float)
        r = np.hypot(x + 0.28, y - 0.10)
        c = np.where((r < 0.95)[..., None], tonos(y, (-0.9, tuple(min(255, q * 1.5 + 40) for q in iris)), (0.1, iris), (0.9, tuple(q * 0.4 for q in iris))), c)
        c = np.where((r < 0.56)[..., None], np.array((18, 12, 20), float), c)
        c = np.where((np.hypot(x - 0.02, y - 0.48) < 0.30)[..., None], 255.0, c)
        c = np.where((y > arriba - 0.42)[..., None], np.array(lid, float) * 1.1, c)
        c = np.where((np.abs(y - arriba + 0.42) < 0.13)[..., None], np.array((26, 16, 24), float), c)
        dentro = (y < arriba) & (y > abajo)
        fuera = (y < arriba + 0.24) & (y > abajo - 0.16) & (np.abs(x + 0.1) < 1.9)
        hay = dentro | fuera
        c = np.where(dentro[..., None], c, np.array((26, 16, 24), float))
        for g, largo in ((34, 1.15), (62, 1.10), (92, 0.95)):  # las pestañas
            q = math.radians(g)
            ox, oy = 1.45 * math.cos(q) - 0.1, 1.05 * math.sin(q) + 0.17 * math.cos(q)
            d, w = (x - ox) * math.cos(q * 0.9) + (y - oy) * math.sin(q * 0.9), np.abs((y - oy) * math.cos(q * 0.9) - (x - ox) * math.sin(q * 0.9))
            pelo = (d > -0.2) & (d < largo) & (w < 0.24 * (1.12 - d / largo))
            c, hay = np.where(pelo[..., None], np.array((26, 16, 24), float), c), hay | pelo
        return c, hay

    return pinta


def _roseta(cual, petalos=8):
    """Una flor de pan de oro con una piedra en medio."""
    piedra = np.array(ARREOS[cual][1], float)

    def pinta(a, b):
        r, g = np.hypot(a, b), np.arctan2(b, a)
        onda = np.abs(np.cos(g * petalos / 2))
        N = np.stack((a * 0.55 / np.maximum(r, 0.2) * np.cos(r * 2.6), b * 0.55 / np.maximum(r, 0.2) * np.cos(r * 2.6), np.full(a.shape, 0.8)), -1)
        c = oro(np.stack((a * 3, b * 3, r), -1), N) * (0.72 + 0.34 * onda)[..., None]
        c = np.where((r < 0.72)[..., None], tono(piedra * 0.7, (255, 255, 255), suave(0.5, 0.0, np.hypot(a + 0.2, b - 0.25))), c)
        c = np.where((np.abs(r - 0.80) < 0.12)[..., None], np.array((150, 84, 26), float), c)
        return c, r < 1.45 + 0.35 * onda, N

    return pinta


def _borla(a, b):
    """Una borla de hilo de oro, colgada de su cordón."""
    ancho = np.where(b > 1.0, 0.24, np.where(b > 0.1, 0.72 * np.sqrt(np.clip(1 - ((b - 0.5) / 0.52) ** 2, 0, 1)) + 0.1, 0.55 + 0.20 * (0.1 - b)))
    hilo = np.abs((a * 2.6) % 1 - 0.5) * 2
    c = oro(np.stack((a, b, a * 0), -1), np.stack((a * 0.6, 0.35 + 0 * a, 0.7 + 0 * a), -1)) * (0.74 + 0.36 * hilo * (b < 0.1) + 0.30 * (b >= 0.1))[..., None]
    return np.where((np.abs(b - 0.06) < 0.14)[..., None], np.array((140, 76, 24), float), c), (np.abs(a) < ancho) & (b > -1.75 - 0.25 * hilo)


# --- La talla ------------------------------------------------------------------------------------------------------------------------
#: Las patas: hombro, codo, rodilla, menudillo y casco; las de detrás, cadera, babilla, corvejón, menudillo y casco. Las de delante van recogidas y las de detrás, estiradas; de cada par, una llega más lejos que la otra.
DELANTE = (((2.4, 0.4, -6.0), (3.2, -3.4, -9.4), (3.2, -5.7, -14.2), (3.1, -10.9, -11.8), (3.1, -12.8, -12.2)), ((-2.4, 0.4, -6.0), (-3.2, -2.6, -9.8), (-3.2, -3.5, -15.0), (-3.1, -8.6, -12.8), (-3.1, -10.5, -12.6)))
DETRAS = (((2.3, 0.4, 6.0), (3.3, -4.2, 8.6), (3.3, -7.6, 13.0), (3.2, -12.0, 15.4), (3.2, -13.6, 16.6)), ((-2.3, 0.4, 6.0), (-3.3, -3.8, 9.2), (-3.3, -6.4, 14.2), (-3.2, -10.2, 17.4), (-3.2, -11.5, 18.9)))


def _patas(cual):
    """Las cuatro, por pares. Dos de los caballos galopan con la otra mano: así no van los cuatro iguales."""
    s = 1 - 2 * (cual % 2)
    return [[[(x * s, y, z) for x, y, z in pata] for pata in par] for par in (DELANTE, DETRAS)]


CUELLO = [(0, -1.6, -7.4), (0, 3.6, -8.4), (0, 9.4, -10.8), (0, 14.2, -11.8), (0, 16.4, -12.0)]
CRESTA = [np.array(p, float) for p in ((0, 18.2, -10.8), (0, 15.4, -8.7), (0, 12.2, -7.2), (0, 9.2, -5.6))]


def esculpir(px=2.6, cual=BLANCO):
    ondas, plumas, colores = paleta(cual)
    m = Talla(colores, px)
    m.pieza("caballo", (0, 0, 0))
    # --- La escultura --------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 0.4, -6.8), (4.6, 5.6, 5.2)), "cuerpo", 0, "cuerpo")
    m.pon(m.bola((0, 0.0, 0.4), (5.0, 5.4, 8.0)), "cuerpo", 3, "cuerpo")
    m.pon(m.bola((0, 0.9, 7.2), (5.1, 5.5, 5.0)), "cuerpo", 3, "cuerpo")
    m.pon(m.bola((0, 4.3, 0.5), (4.5, 2.9, 5.0)), "silla", 0.3, "cuerpo")
    for atras, r in ((-1.2, (3.3, 3.6, 2.7, 2.1, 1.8)), (1.2, (3.3, 3.6, 2.9, 2.3, 1.8))):  # más estrecho que hondo
        m.pon(m.curva([np.array(p) + (0, atras * 0.4, atras) for p in CUELLO], r, 40), "cuerpo", 2.5, "cuello")
    with m.en(NUCA, BAJA):
        m.pon(m.bola((0, 0.1, 0), (2.9, 3.0, 3.4)), "cabeza", 0, "cabeza")
        m.pon(m.bola((0, -1.8, -0.8), (2.5, 2.7, 2.9)), "cabeza", 1.0, "cabeza")
        m.pon(m.hueso((0, 0.3, -2.4), (0, -0.8, -8.2), 2.35, 1.75), "cabeza", 1.5, "cabeza")
        m.pon(m.bola((0, -0.9, -8.9), (2.0, 1.8, 2.0)), "cabeza", 0.8, "cabeza")
        m.pon(m.hueso((0, -2.5, -3.0), (0, -3.2, -7.8), 1.6, 1.25), "cabeza", 0.6, "cabeza")
        m.quita(m.bloque((0, -2.45, -8.6), (4, 0.20, 3.0), 0.1, giro(x=6)), 0.2, "cabeza")
        for s in (1, -1):
            m.quita(m.bola((s * 1.35, -0.3, -10.3), (0.5, 0.65, 0.6)), 0.3, "cabeza")
    # La crin: por los lados del cuello, en relieve, y por detrás, en mechones sueltos.
    m.pon(m.curva([p + (0, -2.2, -1.2) for p in CRESTA], (2.4, 2.9, 3.0, 2.6)), "crin", 0.6, "cuello")
    for i, p in enumerate(CRESTA):
        for s in (1, -1):
            k = s * (0.62, 0.86, 1, 1)[i]  # junto a la cara, más recogida
            l, r = [p + (k * 0.8, -0.2, -0.6), p + (k * 3.0, -2.0, -1.8), p + (k * 3.5, -5.0, -1.9), p + (k * 3.3, -7.2, 0.4)], (1.6, 1.7, 1.4, 0.3)
            m.pon(m.curva(l, r), "crin", 0.4, "cuello")
            ondas.mechon(l, r, 4, 0.4, 0.7)
    # --- Las mallas ----------------------------------------------------------------------------------------------------------------
    m.funda("cuerpo", [(0, 0.3, -12.0), (0, 0.3, 12.6)], 8, (0.045, 0.16, 0.32, 0.60, 0.80, 0.965), puntas="ab", con=("cuello",), desde=22.5, px=px * 1.12)
    m.funda("cuello", CUELLO, 8, (0.02, 0.32, 0.62, 0.98), puntas="", con=("cuerpo",), arriba=(0, 0, 1), desde=22.5)
    with m.en(NUCA, BAJA):
        m.funda("cabeza", [(0, -0.6, 3.6), (0, -1.6, -11.2)], 8, (0.10, 0.36, 0.56, 0.78, 0.95), puntas="ab", con=("cuello",), desde=22.5, px=px * 1.5)
        for s in (1, -1):
            p, n = m.toca({"cabeza"}, (s * 20, 0.75, -3.5), (-s, 0, 0))
            p, n = m.posa(p, unitario(n + np.array((0, 0, -0.25))), 3.2, 2.4)
            m.lamina(p, n, 5.6, 4.6, _ojo(cual, s), px=px * 2.6, brillo=0.3, fino=14)
    for i, (p, largo) in enumerate(zip(CRESTA, (7.0, 6.8, 5.8, 3.4))):
        l, r = [p + (0, -0.6, -0.8), p + (0, 0.2, 0.28 * largo), p + (0, -2.0, 0.62 * largo), p + (0, -1.0, largo)], (2.2, 2.4, 1.9, 0.15)
        ondas.mechon(l, r, 4, 0.5)
        m.cuerno(l, r, "crin", 3, 4 - (i == 3), puntas="", aplasta=(0.75, 1.0), desde=90, parte=f"crin{i}")
    cola, r = [(0, 3.4, 10.4), (0, 6.2, 13.4), (0, 5.2, 17.0), (0, 0.4, 18.8), (0, -4.8, 18.0), (0, -7.8, 20.6)], (1.3, 2.2, 2.7, 2.8, 2.1, 0.15)
    ondas.mechon(cola, r, 6, 1.2)
    m.cuerno(cola, r, "crin", 5, 7, puntas="", aplasta=(0.85, 1.0), parte="cola", desde=90)
    rizo, r = [(0, 2.0, 18.4), (0, -2.6, 20.4), (0, -3.6, 23.0)], (2.2, 1.6, 0.15)
    ondas.mechon(rizo, r, 4, 0.5)
    m.cuerno(rizo, r, "crin", 3, 3, puntas="", aplasta=(0.75, 1.0), parte="rizo", desde=90)
    for j, (par, gordo) in enumerate(zip(_patas(cual), ((2.4, 2.4, 1.55, 1.15), (2.9, 2.8, 1.45, 1.15)))):
        for i, (*pata, casco) in enumerate(par):
            m.cuerno(pata, gordo, "pata", 5, 4, puntas="", parte=f"pata{j}{i}", curvo=False, px=px * 0.9)
            m.tronco(np.array(pata[-1]) * 0.9 + np.array(pata[-2]) * 0.1, casco, 0.84, 1.95, "oro", parte=f"casco{j}{i}", px=px)
    for s in (1, -1):
        m.cuerno([(s * 1.5, 16.8, -11.4), (s * 2.4, 20.8, -11.8)], (1.3, 0.15), "oreja", 3, 2, puntas="", curvo=False, aplasta=(1.0, 0.7), desde=90)
    # El borrén de delante y el respaldo.
    m.pon(m.bola((0, 5.4, -4.9), (3.0, 3.4, 0.9)), "borren", 0, "borren")
    m.pon(m.bola((0, 5.4, 5.6), (4.4, 4.1, 0.9), giro(x=10)), "borren", 0, "respaldo")
    m.funda("borren", [(0, 5.4, -6.0), (0, 5.4, -3.8)], 8, (0.30, 0.70), puntas="ab", desde=22.5)
    m.funda("respaldo", [(0, 5.4, 4.5), (0, 5.4, 6.7)], 8, (0.30, 0.70), puntas="ab", desde=22.5)
    # El penacho: una pluma alta y otra a cada lado.
    for s, l, r in ((0, [(0, 17.8, -12.0), (0, 20.6, -13.0), (0, 23.2, -12.8), (0, 24.9, -10.8), (0, 24.4, -8.4)], (0.8, 1.7, 1.7, 0.95, 0.12)), *((s, [(s * 0.6, 17.8, -12.0), (s * 2.2, 21.0, -12.2), (s * 3.9, 22.2, -10.2)], (0.8, 1.3, 0.15)) for s in (1, -1))):
        plumas.mechon(l, r, 6, 0.2)
        m.cuerno(l, r, "pluma", 3 if s else 4, len(l), puntas="", parte=f"pluma{s}", aplasta=(1.0, 0.75), desde=90 if s else 45)
    # --- Lo que va pegado ------------------------------------------------------------------------------------------------------------
    for p, mira, mide in (((0, 0.1, -20), (0, 0, 1), 4.2), ((20, 1.9, -5.9), (-1, 0, 0), 3.4), ((-20, 1.9, -5.9), (1, 0, 0), 3.4), ((20, 1.2, 8.6), (-1, 0, 0), 3.0), ((-20, 1.2, 8.6), (1, 0, 0), 3.0)):
        q, n = m.toca({"cuerpo", "cuello"}, p, mira)
        q, n = m.posa(q, n, mide * 0.8, mide * 0.8)
        m.lamina(q, n, mide, mide, lambda a, b, k=3.6 / mide, f=_roseta(cual): f(a * k, b * k), px=px * 1.8, **DORADO)
    for s in (1, -1):
        for z in (-4.4, 5.6):
            m.lamina((s * 4.9, -3.0, z), (s, 0, 0), 1.9, 4.4, _borla, px=px * 1.8, **DORADO)
        bocado = NUCA + BAJA @ np.array((s * 2.3, -1.3, -6.4))
        rienda = lambda w, t: (oro(np.stack((w, t * 9, w * 0), -1), np.stack((w * 0, 0.3 + w * 0.5, w * 0 + 0.8), -1)) * 1.3, np.abs(w) < 1)
        m.tira([bocado, (s * 5.2, 8.4, -11.4), (s * 4.3, 7.6, -4.7)], (0, 1, 0), 0.8, rienda, px=px * 1.2, **DORADO)
    return m.aligera().encoge(AUMENTO)


# --- Moverlo ------------------------------------------------------------------------------------------------------------------------
def figura(molde):
    """Solo para verlo con los mismos guiones que a las demás: quien lo mueve es el tiovivo."""
    return montar("caballito", 2.4, 0.5, 1.6, HUESOS, molde)
