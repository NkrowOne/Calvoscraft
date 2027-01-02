"""Criaturas de silueta lisa: se modelan con formas suaves, como en escultor.py, y después se envuelven en una malla de pocas caras con todo el detalle pintado.

Es lo que se hace en los videojuegos: una escultura muy fina, de la que salen los pliegues, las escamas y la luz, y una malla sencilla que la envuelve y los lleva dibujados. Así la silueta no tiene
escalones y cada pieza se dibuja con la mitad de rectángulos que una escultura de dados. Cada cara acaba siendo un rectángulo de liso.py, con las esquinas que sobran transparentes.

Medidas en píxeles de modelo (16 por bloque), con `y` hacia arriba y la cara de la criatura hacia z negativa. Cada pieza se hace con el origen en su articulación.
"""

import math

import numpy as np

from camara import luz_del_juego
from campo import ARO, BLOQUE, BOLA, DISCO, HUESO, PON, QUITA, TINTA, _campo, _celdas, _hueco, _llega, _normal, _normal_fundida, _ruido
from escultor import curva, giro
from liso import Liso, esquinas as rumbos, mirando, relleno, unitario
from piel import sangrar


def _plano(P):
    return np.ascontiguousarray(np.reshape(P, (-1, 3)), dtype=np.float64)


def ruido(P, lado, octavas=3, s=0):
    """Manchas suaves, de 0 a 1. @param lado lo que miden, en píxeles; puede ser distinto en cada eje"""
    P = np.asarray(P, float)
    return _ruido(_plano(P / np.array(lado, float)), octavas, s).reshape(P.shape[:-1])


def celdas(P, lado, s=0):
    """@return distancia a la semilla más cercana, a la segunda y un número de 0 a 1 por celda"""
    P = np.asarray(P, float)
    r = _celdas(_plano(P / np.array(lado, float)), s)
    return tuple(r[:, i].reshape(P.shape[:-1]) for i in range(3))


def tono(a, b, t):
    """De un color a otro."""
    t = np.clip(t, 0, 1)[..., None]
    return np.array(a, float) * (1 - t) + np.array(b, float) * t


def tonos(t, *paradas):
    """Un degradado con varias paradas: (0, color), (0.4, color)…"""
    x = [p for p, _ in paradas]
    return np.stack([np.interp(t, x, [c[i] for _, c in paradas]) for i in range(3)], -1)


def suave(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# --- La luz ---------------------------------------------------------------------------------------------------------------
#: De dónde viene la luz principal: de arriba y de delante. La criatura gira, así que por los dos lados se ve igual.
LUZ = unitario((0, 0.80, -0.46))
REFLEJO = unitario(LUZ + unitario((0, 0.25, -1)))


def iluminar(c, n, hueco, filo, m):
    """Sombras algo frías y luces algo cálidas, como pintadas a mano. @param hueco cuánto cielo ve @param filo de -1, en un pliegue, a 1, en una arista"""
    if m.get("luz"):
        return c * (0.92 + 0.10 * n[..., 1:2])
    lado = np.stack((-np.abs(n[..., 0]) * 0.55, n[..., 1], n[..., 2]), -1)
    directa = np.clip(lado @ LUZ, 0, 1) + 0.16 * np.abs(n[..., 0])
    cielo = 0.5 + 0.5 * n[..., 1]
    hondo = 1 - (1 - hueco) * m.get("hondo", 1.0)
    metal = m.get("metal", 0)
    f = (0.34 + 0.30 * cielo) * hondo + (0.56 + 0.2 * metal) * directa * (0.45 + 0.55 * hondo)
    f = f - metal * 0.16 * np.exp(-(((n[..., 1] + 0.1) / 0.22) ** 2))
    f = f * (1 + m.get("filo", 0.30) * np.where(filo > 0, filo, filo * 1.1))
    f = np.maximum(f, 0) ** (1 - m.get("plano", 0))  # lo blanco, casi sin sombra
    frio = np.clip(0.85 - f, 0, 1)[..., None]
    salida = c * f[..., None] * 1.12 * (1 + frio * np.array((-0.10, -0.06, 0.13))) + np.clip(f - 0.95, 0, 1)[..., None] * np.array((26, 20, 8))
    r = m.get("brillo", 0) * np.clip(lado @ REFLEJO, 0, 1) ** m.get("fino", 18) * (0.35 + 0.65 * hondo)
    return salida + 255 * r[..., None] * np.array(m.get("reflejo", (1, 1, 1)))


def _alumbra():
    """Lo que alumbra el juego a lo que mira más o menos hacia arriba, de media al dar la vuelta."""
    y, a = np.linspace(-1, 1, 65), np.linspace(0, 2 * np.pi, 72, endpoint=False)
    r = np.sqrt(1 - y * y)[:, None]
    return y, luz_del_juego(np.stack((r * np.sin(a), np.repeat(y[:, None], 72, 1), r * np.cos(a)), -1)).mean(1)


ALUMBRA = _alumbra()


def _levanta(hacia, y, n):
    """Las normales de las esquinas, con `y` de alto por lo menos, o lo más que se pueda sin pasar al otro lado de la cara."""
    lado = hacia * (1, 0, 1)
    largo = np.linalg.norm(lado, axis=-1, keepdims=True)
    plano = np.where(largo > 1e-6, lado / np.maximum(largo, 1e-6), unitario(n * (1, 0, 1) + (0, 0, -1e-6)))
    a = hacia[..., 1:2] + np.linspace(0, 1, 40) * np.maximum(0, min(y, 0.97) - hacia[..., 1:2])
    vale = np.sqrt(np.maximum(0, 1 - a * a)) * (plano @ n)[..., None] + a * n[1] > 0.08
    alza = np.where(vale, a, -2).max(-1, keepdims=True)
    return np.where(alza > -2, plano * np.sqrt(np.maximum(0, 1 - alza**2)) + np.array((0, 1, 0)) * alza, hacia)


def al_cielo(hacia, n, cenit):
    """La luz de lo muy claro. El juego solo alumbra del todo a lo que mira hacia arriba, y lo blanco, al moverse, se quedaba a manchas grises: así, cada esquina mira a medio camino entre la forma y el cielo,
    sin pasar al otro lado. Las sombras, suaves, van pintadas. @param n hacia dónde mira la cara @param cenit dónde le queda el cielo a esa pieza, de media entre todas sus posturas"""
    alto = (hacia @ cenit)[..., None]
    uno = lambda v: v / np.linalg.norm(v, axis=-1, keepdims=True)
    mira = uno(hacia + np.minimum(1.2, 0.95 / np.maximum(-alto, 1e-6)) * cenit)
    while (mira @ n).mean() < 0.02:  # en una cara muy doblada, las esquinas pueden quedar al otro lado de ella
        mira = uno(mira + 0.1 * n)
    return mira


def descontar(l, cenit=None):
    """Quita de lo pintado en las caras de un Liso la luz que les va a poner el juego cuando la criatura está de pie. @param cenit si es de un color muy claro: ver al_cielo()"""
    for q in l.caras:
        n = np.cross(q["v"], q["u"])
        if q["luz"]:  # lo que da luz no tiene sombra, mire hacia donde mire
            q["hacia"] = np.tile(unitario(n * 0.12 + (0, 1, 0)), (2, 2, 1))
            continue
        hay, hacia = q["im"][..., 3] > 0, q.setdefault("hacia", np.tile(n, (2, 2, 1)))
        claro = np.percentile(q["im"][hay, :3].max(-1), 97) / 255 if hay.any() else 0
        # Lo muy claro tiene que mirar hacia arriba: el juego no puede aclararlo más.
        hacia = q["hacia"] = _levanta(hacia, np.interp(min(claro, ALUMBRA[1][-1]), ALUMBRA[1], ALUMBRA[0]), n) if cenit is None else al_cielo(hacia, n, unitario(cenit))
        w = np.interp(hacia[..., 1], *ALUMBRA)
        h, k = q["im"].shape[:2]
        a, b = (np.arange(k) + 0.5) / k, ((np.arange(h) + 0.5) / h)[:, None]
        c = q["im"][..., :3] / ((w[0, 0] * (1 - a) + w[0, 1] * a) * (1 - b) + (w[1, 0] * (1 - a) + w[1, 1] * a) * b)[..., None]
        q["im"] = np.dstack((c * np.minimum(1, 255 / np.maximum(c.max(-1, keepdims=True), 1)), q["im"][..., 3]))
    return sangrar(l)


def encendidas(l):
    """Lo que da luz mira hacia arriba, para que nada lo oscurezca, pero nunca hacia el lado de atrás de su cara: el juego daría por mala la luz de toda la pieza (cliente/Suaves.java)."""
    for q in l.caras:
        n = np.cross(q["v"], q["u"])
        if q["luz"] and n[1] < 0.05:
            q["hacia"] = np.tile(unitario((0, 1, 0) - n * (n[1] - 0.05)), (2, 2, 1))
    return l


# --- El molde ---------------------------------------------------------------------------------------------------------------
class Molde:
    def __init__(self, paleta, px=3.2, hondo=7.0):
        """@param paleta material -> dict(c, pinta, bulto, brillo, fino, metal, luz, filo, hondo): pinta(P, N) da un color o un aclarado, y bulto(P), lo que sobresale cada punto, para los pliegues y las escamas; luz puede ser una función que diga en qué puntos la da
        @param px puntos del dibujo por píxel de modelo @param hondo hasta dónde se nota que algo cercano tapa la luz"""
        self.paleta, self.px, self.hondo = paleta, px, hondo
        self.materiales = list(paleta)
        #: Cuánto se funde cada pieza con las vecinas, cuánto cuenta la sombra de las demás y qué partes no se funden con nada.
        self.funde, self.ajena, self.sueltas = 3.0, 0.4, set()
        self.tipo, self.dato, self.op, self.k, self.mat, self.ini, self.parte = [], [], [], [], [], [0], []
        #: Lo que sale: por cada pieza, sus caras, con el origen en su centro; dónde cae ese centro y dónde, su articulación.
        self.piezas, self.ejes, self.articula = {}, {}, {}
        self.pieza("", (0, 0, 0))
        self._o, self._g, self._s = np.zeros(3), np.eye(3), 1.0
        self._hecho, self._acabado = None, False
        #: P -> los puntos que no se dibujan: un hueco de verdad en una cara, como el de una boca. Lo de dentro se hace con caja().
        self.abre = None
        #: Con cuántos lados, anillos y mechones salen las mallas, de 0 a 1: para tener la misma figura más pequeña y con menos caras.
        self.menos = 1.0

    def acabar(self):
        """Descuenta de lo pintado la luz que pone el juego, para que de pie se vea como se ha pintado y, al moverse o caer, se alumbre lo que queda hacia arriba. Solo la primera vez."""
        if not self._acabado:
            self._acabado = True
            for l in self.piezas.values():
                descontar(l)
        return self

    def pieza(self, nombre, eje, centro=None):
        """Desde ahora las caras son de esta pieza. La escultura es una sola, así que donde se juntan dos piezas casan la forma, el dibujo y las sombras.
        @param eje dónde está su articulación @param centro el de su modelo, si no es la articulación: ninguna cara puede pasar de 24 píxeles desde él. Basta con decirlo la primera vez"""
        self.piezas.setdefault(nombre, Liso(self.px))
        self.articula[nombre] = np.array(eje, float)
        self.ejes[nombre] = self.ejes.get(nombre, self.articula[nombre]) if centro is None else np.array(centro, float)
        self.liso, self._eje = self.piezas[nombre], self.ejes[nombre]
        return self

    # --- Dónde se trabaja ---------------------------------------------------------------------------------------------------

    def en(self, lugar=(0, 0, 0), g=None, escala=1.0):
        """Lo que se haga con lo que devuelve queda puesto en ese sitio, con ese giro y ese tamaño."""
        return _Dentro(self, lugar, g, escala)

    def _p(self, p):
        return self._o + self._g @ (np.array(p, float) * self._s)

    def _con_giro(self, c, g):
        return (*self._p(c), *(self._g @ (np.eye(3) if g is None else g)).ravel())

    # --- Formas: cada una es una lista de piezas sencillas ---------------------------------------------------------------------

    def bola(self, c, r, g=None):
        r = np.ones(3) * np.array(r, float) * self._s
        return [(BOLA, (*self._con_giro(c, g), *r, 0))]

    def hueso(self, a, b, ra, rb=None):
        return [(HUESO, (*self._p(a), *self._p(b), ra * self._s, (ra if rb is None else rb) * self._s))]

    def tubo(self, puntos, radios):
        radios = radios if hasattr(radios, "__len__") else [radios] * len(puntos)
        return [q for i in range(len(puntos) - 1) for q in self.hueso(puntos[i], puntos[i + 1], radios[i], radios[i + 1])]

    def curva(self, puntos, radios, n=12):
        """Un tubo que pasa por esos puntos sin codos."""
        radios = radios if hasattr(radios, "__len__") else [radios] * len(puntos)
        q = curva(np.column_stack((np.array(puntos, float), radios)), n)
        return self.tubo(q[:, :3], np.maximum(q[:, 3], 0.05))

    def bloque(self, c, medio, canto=0.0, g=None):
        return [(BLOQUE, (*self._con_giro(c, g), *(np.array(medio, float) * self._s), canto * self._s))]

    def disco(self, c, r, medio, canto=0.0, g=None):
        """Un cilindro con el eje en su `y`."""
        return [(DISCO, (*self._con_giro(c, g), r * self._s, medio * self._s, 0, canto * self._s))]

    def aro(self, c, r, grueso, g=None):
        return [(ARO, (*self._con_giro(c, g), r * self._s, grueso * self._s, 0, 0))]

    # --- Juntarlas ---------------------------------------------------------------------------------------------------------------

    def _forma(self, op, piezas, material, suave, parte):
        for t, q in piezas:
            self.tipo.append(t)
            self.dato.append((*q, *([0.0] * (16 - len(q)))))
        self.op.append(op)
        self.k.append(suave * self._s)
        self.mat.append(self.materiales.index(material) if material else -1)
        self.ini.append(len(self.tipo))
        self.parte.append(parte)
        self._hecho = None
        return self

    def pon(self, piezas, material, suave=0.0, parte=""):
        """@param suave cuánto se funde con lo que ya hay @param parte a qué malla pertenece; lo que no se envuelve se queda pintado en la que se diga"""
        return self._forma(PON, piezas, material, suave, parte)

    def quita(self, piezas, suave=0.0, parte=""):
        return self._forma(QUITA, piezas, None, suave, parte)

    def tinta(self, piezas, material, parte=""):
        """Cambia el material de lo que quede dentro, sin tocar la forma."""
        return self._forma(TINTA, piezas, material, 0, parte)

    def _listo(self):
        if self._hecho is None:
            self._hecho = (np.array(self.tipo, np.int64), np.array(self.dato, float), np.array(self.op, np.int64), np.array(self.k, float), np.array(self.mat, np.int64), np.array(self.ini, np.int64))
        return self._hecho

    def _usa(self, partes):
        return np.ones(len(self.op), bool) if partes is None else np.array([p in partes for p in self.parte])

    def distancia(self, P, partes=None):
        return _campo(_plano(P), *self._listo(), self._usa(partes))[0].reshape(np.shape(P)[:-1])

    # --- La malla ------------------------------------------------------------------------------------------------------------------

    def _pocos(self, n, menor):
        """Ese número de lados, o esos anillos, reducidos a los que pide «menos»."""
        if self.menos == 1 or n is None:
            return n
        if np.ndim(n) == 0:
            return max(menor, round(n * self.menos))
        return np.array(n)[np.unique(np.linspace(0, len(n) - 1, max(menor, round(len(n) * self.menos))).round().astype(int))]

    def funda(self, parte, eje, lados=10, anillos=None, puntas="ab", arriba=(0, 1, 0), desde=0.0, lejos=60.0, con=(), crece=0.55, px=None, entre=None, sin=(), sale=3.0, angulos=None, mete=0.0, como=None):
        """Envuelve una parte: anillos de vértices alrededor de un eje, ajustados a la forma, y una cara entre cada cuatro.
        @param eje por dónde pasa el centro, de un extremo a otro @param anillos cuántos, o en qué puntos del eje de 0 a 1 @param puntas qué extremos se cierran: en minúscula, con una sola cara; en mayúscula, en punta
        @param con otras partes que salen pintadas en esta malla @param crece cuánto se separan las aristas para que mida lo mismo que la redonda @param entre los grados del contorno que se hacen @param sin caras que no hacen falta: (anillo, lado)
        @param angulos a qué grados va cada vértice, para lo que tiene esquinas; véase esquinado() @param mete cuánto queda por dentro de la forma @param como otra forma de pintarla, como en cara()"""
        lados, anillos = self._pocos(lados, 5), self._pocos(anillos, 2)
        eje = np.array([self._p(p) for p in eje])
        t = 0.5 - 0.5 * np.cos(np.linspace(0.16, 1 - 0.16, 9 if anillos is None else anillos) * np.pi) if anillos is None or np.ndim(anillos) == 0 else np.array(anillos, float)
        fino = curva(eje, 200) if len(eje) > 2 else np.linspace(eje[0], eje[1], 200)
        u = np.linspace(0, 1, 200)
        centro = np.stack([np.interp(t, u, fino[:, k]) for k in range(3)], -1)
        va = np.gradient(fino, axis=0)
        va = np.stack([np.interp(t, u, va[:, k]) for k in range(3)], -1)
        va /= np.linalg.norm(va, axis=1, keepdims=True)
        lado, sobre = _marcos(va, self._g @ np.array(arriba, float))
        suyas = {parte} if isinstance(parte, str) else set(parte)
        usa = self._usa(suyas)
        entero = entre is None
        a = np.radians(desde) + (np.arange(lados) * 2 * np.pi / lados if entero else np.radians(np.linspace(*entre, lados + 1))) if angulos is None else np.radians(angulos)
        m = len(a)
        V = np.empty((len(t), m, 3))
        D = np.empty_like(V)
        for i in range(len(t)):
            D[i] = np.cos(a)[:, None] * lado[i] + np.sin(a)[:, None] * sobre[i]
        O = centro[:, None] + D * lejos
        h = _llega(_plano(O), _plano(-D), lejos * 1.0, *self._listo(), usa).reshape(len(t), m)
        r = np.where(h < 0, 0.05, lejos - h)
        r = r * (1 + (1 / math.cos((a[1] - a[0]) / 2) - 1) * crece if angulos is None else 1) - mete
        V = centro[:, None] + D * r[..., None]
        filas = [V[i] for i in range(len(t))]
        polos = [None, None]
        for cual, letra in enumerate("AB"):
            if letra not in puntas:
                continue
            i = 0 if cual == 0 else -1
            d = -va[0] if cual == 0 else va[-1]
            q = _llega(_plano(centro[i] + d * lejos), _plano(-d), lejos, *self._listo(), usa)[0]
            polos[cual] = centro[i] + d * (lejos - q if q >= 0 else 0.05)
        if polos[0] is not None:
            filas.insert(0, np.repeat(polos[0][None], m, 0))
        if polos[1] is not None:
            filas.append(np.repeat(polos[1][None], m, 0))
        M = np.stack(filas)
        N = _normal(_plano(M), 0.35, *self._listo(), usa).reshape(M.shape)
        return self._malla(M, N, entero, polos[0] is not None, polos[1] is not None, suyas | set(con), px, sale, sin, "".join(x for x in puntas if x in "ab"), como)

    def cuerno(self, puntos, radios, material, lados=5, anillos=5, suave=0.0, parte=None, puntas="b", arriba=(0, 1, 0), desde=0.0, aplasta=(1.0, 1.0), con=(), px=None, sale=1.2, curvo=True):
        """Un cuerno, un colmillo, una garra, un mechón o un tramo de pata: la forma y su malla, de una vez.
        @param puntas los extremos que se cierran @param aplasta lo que mide de lado y de alto respecto al radio"""
        lados, anillos = self._pocos(lados, 4), self._pocos(anillos, 2)
        radios = np.array(radios if hasattr(radios, "__len__") else [radios] * len(puntos), float)
        q = np.column_stack((np.array(puntos, float), radios))
        fino = curva(q, 24) if curvo and len(q) > 2 else np.stack([np.interp(np.linspace(0, len(q) - 1, 24), np.arange(len(q)), q[:, k]) for k in range(4)], -1)
        t = np.linspace(0, 1, anillos) if np.ndim(anillos) == 0 else np.array(anillos, float)
        u = np.linspace(0, 1, 24)
        p = np.stack([np.interp(t, u, fino[:, k]) for k in range(4)], -1)
        centro = np.array([self._p(x[:3]) for x in p])
        va = np.gradient(np.array([self._p(x[:3]) for x in fino]), axis=0)
        va = np.stack([np.interp(t, u, va[:, k]) for k in range(3)], -1)
        va /= np.maximum(np.linalg.norm(va, axis=1, keepdims=True), 1e-9)
        lado, sobre = _marcos(va, self._g @ np.array(arriba, float))
        parte = parte if parte is not None else f"cuerno{len(self.op)}"
        if aplasta == (1.0, 1.0):
            self.pon(self.tubo(fino[:, :3], np.maximum(fino[:, 3], 0.05)), material, suave, parte)
        else:  # una tira de bolas aplastadas
            forma = []
            for k in range(0, 24):
                i = int(np.argmin(np.abs(t - u[k])))
                g = np.stack((lado[i], sobre[i], va[i]), -1)
                r = max(fino[k, 3], 0.08) * self._s
                forma.append((BOLA, (*self._p(fino[k, :3]), *g.ravel(), r * aplasta[0], r * aplasta[1], r, 0)))
            self.pon(forma, material, suave, parte)
        a = np.radians(desde) + np.arange(lados) * 2 * np.pi / lados
        crece = 1 + (1 / math.cos(math.pi / lados) - 1) * 0.6
        D = np.cos(a)[None, :, None] * lado[:, None] * aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] * aplasta[1]
        M = centro[:, None] + D * np.maximum(p[:, 3], 0.05)[:, None, None] * crece * self._s
        n0 = np.cos(a)[None, :, None] * lado[:, None] / aplasta[0] + np.sin(a)[None, :, None] * sobre[:, None] / aplasta[1]
        N = n0 / np.linalg.norm(n0, axis=-1, keepdims=True)
        cierra = [x in puntas for x in "ab"]
        for cual, i in ((0, 0), (1, -1)):
            if not cierra[cual]:
                continue
            d = va[i] * (1 if cual else -1)
            if p[i, 3] < 0.45:  # acaba en punta: el último anillo es un punto
                M[i], N[i] = centro[i] + d * p[i, 3] * self._s, d
            else:
                fila = np.repeat((centro[i] + d * p[i, 3] * 0.55 * self._s)[None, None], lados, 1)
                nf = np.repeat(d[None, None], lados, 1)
                M, N = (np.concatenate((M, fila)), np.concatenate((N, nf))) if cual else (np.concatenate((fila, M)), np.concatenate((nf, N)))
        return self._malla(M, N, True, cierra[0], cierra[1], {parte} | set(con), px, sale)

    def _malla(self, M, N, entero, polo_a, polo_b, partes, px=None, sale=3.0, sin=(), tapas="", como=None):
        m = M.shape[1]
        M = _aplanar(M, entero, polo_a, polo_b)
        if "a" in tapas:
            self.cara(list(M[0][::-1]), list(N[0][::-1]), partes, px, sale, como)
        if "b" in tapas:
            self.cara(list(M[-1]), list(N[-1]), partes, px, sale, como)
        for i in range(len(M) - 1):
            for j in range(m if entero else m - 1):
                if (i, j) in sin:
                    continue
                j1 = (j + 1) % m
                e, n = [M[i, j], M[i, j1], M[i + 1, j1], M[i + 1, j]], [N[i, j], N[i, j1], N[i + 1, j1], N[i + 1, j]]
                if polo_a and i == 0:
                    e, n = e[1:], n[1:]
                elif polo_b and i == len(M) - 2:
                    e, n = e[:3], n[:3]
                if len(e) == 4:
                    d = np.cross(e[2] - e[0], e[3] - e[1])
                    alabeo = abs((e[1] - e[0]) @ d) / max(np.linalg.norm(d), 1e-9)
                    if alabeo > 0.35:  # no hay forma de que quede plana: dos triángulos
                        corta = np.linalg.norm(e[2] - e[0]) < np.linalg.norm(e[3] - e[1])
                        for k in ((0, 1, 2), (0, 2, 3)) if corta else ((0, 1, 3), (1, 2, 3)):
                            self.cara([e[x] for x in k], [n[x] for x in k], partes, px, sale, como)
                        continue
                self.cara(e, n, partes, px, sale, como)
        return self

    def cara(self, esquinas, normales, partes=(), px=None, sale=3.0, como=None):
        """Una cara de tres o cuatro esquinas, en sentido contrario al reloj vistas desde fuera, con el dibujo de lo que envuelve.
        @param como otra forma de pintarla: (puntos, hacia dónde miran, cuánto cuenta cada esquina) -> colores, dónde da luz y, si se recorta, dónde hay dibujo"""
        q, nq, orden = [np.array(p, float) for p in esquinas], np.array(normales, float), np.arange(len(esquinas))
        c, n = np.mean(q, 0), np.zeros(3)
        for p, r in zip(q, [*q[1:], q[0]]):
            n += np.cross(p - c, r - c)
        if np.linalg.norm(n) < 1e-6:
            return self
        n = unitario(n)
        if n @ nq.mean(0) < 0:
            q, nq, n, orden = q[::-1], nq[::-1], -n, orden[::-1]
        if len(q) > 4:  # una tapa: el centro mira hacia donde mira la cara
            nq = nq * 0.6 + n * 0.4
        px = px or self.px
        plano0 = None
        mejor = None
        for p, r in zip(q, [*q[1:], q[0]]):  # el rectángulo más pequeño de los que se apoyan en uno de sus lados
            u = r - p
            u = u - n * (u @ n)
            if np.linalg.norm(u) < 1e-6:
                continue
            u = unitario(u)
            v = np.cross(u, n)
            plano = np.array([((p - c) @ u, (p - c) @ v) for p in q])
            area = np.prod(plano.max(0) - plano.min(0))
            if mejor is None or area < mejor[0] - 1e-6:
                mejor = area, u, v, plano
        _, u, v, plano = mejor
        margen = 0.72 / px
        # Cada lado sale un poco, para que entre dos caras no quede una rendija.
        crece = _ensancha(plano, margen)
        (x0, y0), (x1, y1) = crece.min(0), crece.max(0)
        ancho, alto = x1 - x0, y1 - y0
        area = abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(crece, [*crece[1:], crece[0]]))) / 2
        recto = area > 0.985 * ancho * alto
        w, h = max(1, round(ancho * px)), max(1, round(alto * px))
        A, B = np.meshgrid(x0 + (np.arange(w) + 0.5) / w * ancho, y0 + (np.arange(h) + 0.5) / h * alto)
        hay = np.ones(A.shape, bool) if recto else relleno([[tuple(p) for p in crece]], A, B)
        if self.abre is not None:
            hay[hay] = ~self.abre(c + A[hay][:, None] * u + B[hay][:, None] * v)
        if not hay.any():
            return self
        A, B = A[hay], B[hay]
        W = _pesos(plano, A, B)
        N = (W[..., None] * nq).sum(-2)
        N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-9)
        if como is None:
            color, da = self.pintar(c + A[:, None] * u + B[:, None] * v, N, partes, sale)
        else:
            color, da, *queda = como(c + A[:, None] * u + B[:, None] * v, N, W[:, np.argsort(orden)])
            if queda:
                queda = queda[0]
                hay[hay] = queda
                if not hay.any():
                    return self
                A, B, N, color, da = A[queda], B[queda], N[queda], color[queda], da[queda]
        im, brilla = np.zeros((h, w, 4)), np.zeros((h, w), bool)
        im[:] = (*color.mean(0), 0)
        im[hay, :3], im[hay, 3], brilla[hay] = color, 255, da
        self._guarda(c + u * (x0 + x1) / 2 + v * (y0 + y1) / 2 - self._eje, u, v, n, ancho, alto, im, brilla & hay, hay, rumbos(A - (x0 + x1) / 2, B - (y0 + y1) / 2, N, ancho, alto))
        return self

    def _guarda(self, centro, u, v, n, ancho, alto, im, brilla, hay, hacia):
        """@param hacia hacia dónde mira cada esquina, para la luz del juego"""
        h, w = hay.shape
        entera = brilla.sum() > 0.9 * hay.sum()
        self.liso.caras.append(dict(c=centro, u=u, v=v, ancho=ancho, alto=alto, im=im, luz=bool(entera), hacia=hacia))
        if brilla.any() and not entera:  # lo que da luz, en otra cara encima
            fy, fx = np.where(brilla)
            a, b, e, f = fx.min(), fx.max() + 1, fy.min(), fy.max() + 1
            im = im[e:f, a:b].copy()
            im[~brilla[e:f, a:b], 3] = 0
            self.liso.caras.append(dict(c=centro + n * 0.03 + u * ((a + b) / 2 / w - 0.5) * ancho + v * ((e + f) / 2 / h - 0.5) * alto, u=u, v=v, ancho=(b - a) / w * ancho, alto=(f - e) / h * alto, im=im, luz=True))

    def caja(self, a, b, pinta, sin="", px=None):
        """Lo que se ve dentro de un hueco: las caras de una caja, vistas desde dentro. @param a, b dos esquinas opuestas @param pinta P -> color y dónde da luz @param sin las que no hacen falta: x, X, y, Y, z, Z, en minúscula la del lado negativo"""
        a, b = np.minimum(a, b).astype(float), np.maximum(a, b).astype(float)
        for i, letra in enumerate("xyz"):
            for s, l in ((0, letra), (1, letra.upper())):
                if l in sin:
                    continue
                j, k = (i + 1) % 3, (i + 2) % 3
                q = []
                for x, y in ((0, 0), (1, 0), (1, 1), (0, 1)):
                    p = np.empty(3)
                    p[i], p[j], p[k] = (a, b)[s][i], (a, b)[x][j], (a, b)[y][k]
                    q.append(self._p(p))
                n = np.zeros(3)
                n[i] = 1 - 2 * s
                self.cara(q, [self._g @ n] * 4, (), px, como=lambda P, N, W: pinta(P))
        return self

    def tela(self, S, us, vs, cara, reves=None, centro=(0, 0), px=None):
        """Una tela con dos caras: una superficie cortada en rejilla, con los pliegues grandes en la malla y los finos pintados.
        @param S (u, v) -> puntos; u va a lo ancho y v hacia abajo @param us, vs por dónde se corta, de 0 a 1 @param cara, reves (u, v, P, N, hondo) -> color ya con su luz; hondo va de -1, en el fondo de un pliegue, a 1, en lo que sobresale
        @param centro x y z de la línea vertical que queda por dentro"""
        def fina(u, v, e=0.004):
            a, b, p = S(u + e, v) - S(u - e, v), S(u, v + e) - S(u, v - e), S(u, v)
            n = np.cross(a, b)
            n /= np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-9)
            n *= np.where(((p - np.stack((np.full(p.shape[:-1], centro[0]), p[..., 1], np.full(p.shape[:-1], centro[1])), -1)) * n).sum(-1) < 0, -1, 1)[..., None]
            d = 0.02
            return p, n, np.clip(-((S(u + d, v) + S(u - d, v) - 2 * p) * n).sum(-1) * 2.2, -1, 1)

        U, V = np.meshgrid(us, vs)
        M, C = S(U, V), np.stack((U, V), -1)
        M = self._o + (M * self._s) @ self._g.T
        H, W = U.shape
        N = np.zeros_like(M)  # hacia dónde mira cada vértice: la media de las caras que lo tocan
        medio = self._o + (np.array((centro[0], 0, centro[1])) * self._s) @ self._g.T
        for i in range(H - 1):
            for j in range(W - 1):
                n = np.cross(M[i + 1, j + 1] - M[i, j], M[i + 1, j] - M[i, j + 1])
                n = n * (1 if n @ ((M[i, j] + M[i + 1, j + 1]) / 2 - medio) * 1.0 > 0 or abs(n[1]) > 0.999 * np.linalg.norm(n) else -1)
                N[i:i + 2, j:j + 2] += n
        N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-9)
        for lado, pinta in ((1, cara), (-1, reves)):
            if pinta is None:
                continue
            for i in range(H - 1):
                for j in range(W - 1):
                    k = [(i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j)]
                    e = [M[x] for x in k]
                    d = np.cross(e[2] - e[0], e[3] - e[1])
                    trozos = [(0, 1, 2, 3)] if abs((e[1] - e[0]) @ d) / max(np.linalg.norm(d), 1e-9) < 0.30 else [(0, 1, 2), (0, 2, 3)] if np.linalg.norm(e[2] - e[0]) < np.linalg.norm(e[3] - e[1]) else [(0, 1, 3), (1, 2, 3)]
                    for z in trozos:
                        c = np.array([C[k[x]] for x in z])

                        def como(P, n, w, c=c):
                            u, v = (w @ c).T
                            p, f, hondo = fina(u, v)
                            return np.clip(pinta(u, v, p, f @ self._g.T * lado, hondo * lado), 0, 255), np.zeros(len(P), bool)

                        self.cara([e[x] for x in z], [N[k[x]] * lado for x in z], (), px, como=como)
        return self

    def flecos(self, linea, hacia, alto, color, tramos=4, mechon=3.0, echado=0.0, raiz=0.25, dos=True, px=None, semilla=1, luz=None, hondo=0.55):
        """Pelo suelto: una tira recortada en mechones, que se ve por los dos lados.
        @param linea por dónde nace @param hacia hacia dónde crece: un vector o una función de 0 a 1 @param alto lo que mide, o una función @param color (altura de 0 a 1, hebra de 0 a 1) -> color
        @param mechon lo ancho que es cada uno @param echado cuánto se tumban a lo largo de la línea @param raiz hasta dónde es una tira entera @param hondo lo oscura que es la raíz"""
        px, tramos = px or self.px, self._pocos(tramos, 1)
        fino = curva(np.array([self._p(p) for p in linea]), 120) if len(linea) > 2 else np.linspace(self._p(linea[0]), self._p(linea[1]), 120)
        largo = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(fino, axis=0), axis=1))))
        en = lambda x: np.stack([np.interp(x, largo, fino[:, k]) for k in range(3)], -1)
        dir_ = hacia if callable(hacia) else lambda t: np.array(hacia, float)
        mide = alto if callable(alto) else lambda t: alto
        azar = np.random.default_rng(semilla)
        n = max(1, round(largo[-1] / (mechon * self._s)))
        toca, tuerce, brilla = azar.uniform(0.66, 1.0, n + 2), azar.uniform(-0.35, 0.35, n + 2), azar.uniform(0.86, 1.1, n + 2)
        cortes = np.linspace(0, largo[-1], tramos + 1)
        H = max(mide(t) for t in np.linspace(0, 1, 12)) * self._s
        for a, b in zip(cortes, cortes[1:]):
            p0, p1 = en(a), en(b)
            t = (a + b) / 2 / largo[-1]
            d = unitario(self._g @ unitario(dir_(t)))
            x = unitario(p1 - p0)
            d = unitario(d - x * (d @ x) * 0.999)
            sobra = H * abs(echado) + 1.0
            ancho, h = np.linalg.norm(p1 - p0) + 2 * sobra, H
            w, hh = max(2, round(ancho * px)), max(2, round(h * px))
            A, B = np.meshgrid((np.arange(w) + 0.5) / w * ancho - sobra, (np.arange(hh) + 0.5) / hh * h)
            s0 = (a + A - echado * H * (B / H) ** 1.5) / largo[-1] * n
            i = np.clip(np.floor(s0).astype(int), -1, n)
            sube = B / np.maximum(np.interp(np.clip((a + A) / largo[-1], 0, 1), np.linspace(0, 1, 12), [mide(q) * self._s for q in np.linspace(0, 1, 12)]), 0.05)
            f = sube / toca[i]
            lado = (s0 - i - 0.5 - tuerce[i] * f * f) * 2
            hay = ((np.abs(lado) < 1.04 * np.clip(1 - np.clip((f - raiz) / (1 - raiz), 0, 1), 0, 1) ** 0.75) | (f < raiz)) & (f < 1) & (s0 > 0) & (s0 < n)
            # Cada trozo dibuja lo que nace en él.
            nace = (a + A - echado * H * (B / H) ** 1.5)
            hay &= (nace >= a) & (nace < b) if tramos > 1 else True
            if not hay.any():
                continue
            hebra = ruido(np.stack((s0 * mechon * 1.7, sube * 1.1, np.full_like(s0, semilla * 7.7)), -1), 1.0, 2, semilla)
            c = color(np.clip(sube, 0, 1), hebra) * (brilla[i] * (1 - hondo * (1 - np.clip(sube * 1.6, 0, 1)) ** 1.5) * (0.84 + 0.3 * hebra) * (1 - 0.22 * np.abs(lado)))[..., None]
            im = np.zeros((hh, w, 4))
            im[..., :3], im[..., 3] = np.clip(c * (0.80 + 0.30 * max(d[1], 0) if luz is None else luz), 0, 255), np.where(hay, 255, 0)
            im[~hay, :3] = im[hay][:, :3].mean(0)
            y, xx = np.where(hay)
            y0, y1, x0, x1 = y.min(), y.max() + 1, xx.min(), xx.max() + 1
            im = im[y0:y1, x0:x1]
            c0 = p0 + x * ((x0 + x1) / 2 / w * ancho - sobra) + d * ((y0 + y1) / 2 / hh * h)
            nz = np.cross(x, d)
            medida = dict(ancho=(x1 - x0) / w * ancho, alto=(y1 - y0) / hh * h, luz=False)
            # u × v mira hacia atrás: la cara se ve desde v × u. La luz, la misma por los dos lados: la que le da a la punta del pelo.
            for s in (1, -1) if dos else (1,):
                self.liso.caras.append(dict(c=c0 - self._eje, u=x * s, v=-d, im=im[::-1, ::s].copy(), hacia=np.tile(unitario(d + nz * 0.2 * s), (2, 2, 1)), **medida))
        return self

    def estampa(self, c, mira, ancho, alto, pinta, arriba=(0, 1, 0), luz=False, px=None):
        """Un dibujo plano recortado, como un ojo. @param c su centro @param mira hacia dónde da @param pinta (a, b) -> color y dónde lo hay; a y b, desde el centro, hacia la derecha y hacia arriba de quien lo mira"""
        px = px or self.px
        n = self._g @ unitario(mira)
        u, v = mirando(n, self._g @ np.array(arriba, float))
        an, al = ancho * self._s, alto * self._s
        w, h = max(2, round(an * px)), max(2, round(al * px))
        color, hay = pinta(*np.meshgrid(((np.arange(w) + 0.5) / w - 0.5) * ancho, (0.5 - (np.arange(h) + 0.5) / h) * alto))
        im = np.dstack((np.clip(np.broadcast_to(np.asarray(color, float), (h, w, 3)), 0, 255), np.where(hay, 255.0, 0)))
        self.liso.caras.append(dict(c=self._p(c) - self._eje, u=u, v=v, ancho=an, alto=al, im=im, luz=luz))
        return self

    def pintar(self, P, N, partes, sale=3.0):
        """El color de cada punto: se busca la superficie fina desde fuera y se pinta con su material, su relieve y su luz."""
        forma, listo, usa, todas = P.shape[:-1], self._listo(), self._usa(partes), self._usa(None)
        p, n = _plano(P), _plano(N)
        t = _llega(p + n * sale, -n, sale * 2.2, *listo, usa)
        p = np.where((t >= 0)[:, None], p + n * (sale - t)[:, None], p)
        _, m = _campo(p - n * 0.02, *listo, usa)
        vecinas = ~usa & np.array([x not in self.sueltas for x in self.parte])
        g, cerca = _normal_fundida(p, 0.28, *listo, usa, vecinas, self.funde) if vecinas.any() else (_normal(p, 0.28, *listo, usa), 1.0)
        # Algo de la normal de la malla, para que dos caras seguidas casen.
        g = g * 0.85 + n * 0.15
        g /= np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-9)
        # Lo que tapan las demás piezas cuenta menos: se mueven, y una sombra muy marcada se quedaría fuera de sitio.
        hueco = _hueco(p, n, self.hondo, *listo, usa)
        if (~usa).any():
            hueco = hueco * (1 - self.ajena * cerca * (1 - _hueco(p, n, self.hondo, *listo, todas)))
        e = 0.9
        filo = np.clip((_campo(p + g * e, *listo, usa)[0] + _campo(p - g * e, *listo, usa)[0]) * -0.9, -1, 1)
        filo = np.clip(filo + self._arista(p, g, listo, usa), -1, 1)
        color, brilla = np.zeros((len(p), 3)), np.zeros(len(p), bool)
        for i, nombre in enumerate(self.materiales):
            w = m == i
            if not w.any():
                continue
            q = self.paleta[nombre]
            pw, gw, fw, hw = p[w], g[w], filo[w], hueco[w]
            if q.get("bulto") is not None:
                alto, e = q["bulto"], 0.22
                r = np.stack([(alto(pw + x * e) - alto(pw - x * e)) / (2 * e) for x in np.eye(3)], -1)
                r = r - (r * gw).sum(-1, keepdims=True) * gw
                gw = gw - r
                gw /= np.maximum(np.linalg.norm(gw, axis=1, keepdims=True), 1e-9)
            c = np.ones((len(pw), 3)) * np.array(q["c"], float)
            if q.get("pinta") is not None:
                f = np.asarray(q["pinta"](pw, gw), float)
                c = f if f.ndim == 2 else c * f[:, None]
            if callable(q.get("luz")):  # solo da luz una parte del dibujo, como unas grietas
                da = q["luz"](pw)
                color[w] = np.where(da[:, None], c * 1.0, iluminar(c, gw, hw, fw, {**q, "luz": False}))
                brilla[w] = da
                continue
            color[w] = iluminar(c, gw, hw, fw, q)
            brilla[w] = bool(q.get("luz"))
        return np.clip(color, 0, 255).reshape(*forma, 3), brilla.reshape(forma)

    def _arista(self, p, g, listo, usa):
        """Dónde la forma se dobla hacia fuera, que es donde más le da la luz."""
        e, s = 1.1, np.zeros(len(p))
        t = np.cross(g, np.where(np.abs(g[:, 1:2]) < 0.9, (0.0, 1.0, 0.0), (1.0, 0.0, 0.0)))
        t /= np.maximum(np.linalg.norm(t, axis=1, keepdims=True), 1e-9)
        b = np.cross(g, t)
        for d in (t, -t, b, -b):
            s += _campo(p + d * e, *listo, usa)[0]
        return np.clip(s * 0.42 - 0.18, -1, 1)


class _Dentro:
    def __init__(self, m, lugar, g, escala):
        self.m, self.nuevo = m, (lugar, g, escala)

    def __enter__(self):
        m, (lugar, g, escala) = self.m, self.nuevo
        self.antes = m._o, m._g, m._s
        m._o, m._g, m._s = m._p(lugar), m._g if g is None else m._g @ g, m._s * escala
        return m

    def __exit__(self, *_):
        self.m._o, self.m._g, self.m._s = self.antes


def esquinado(x, z, canto, n=3):
    """A qué grados van los vértices de algo cuadrado con las esquinas redondeadas, para funda(). @param x, z la mitad de lo que mide @param n cuántos en cada esquina"""
    l = []
    for i, (sx, sz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        for t in np.linspace(0, 90, n) if n > 1 else (45,):
            t = math.radians(t if i % 2 == 0 else 90 - t)
            l.append(math.degrees(math.atan2(sz * (z - canto + canto * math.sin(t)), sx * (x - canto + canto * math.cos(t)))) % 360)
    return sorted(l)


def _marcos(va, arriba):
    """A los lados y por encima de una curva, en cada punto, sin que se retuerza de uno a otro."""
    lado, sobre = np.empty_like(va), np.empty_like(va)
    x = np.cross(arriba, va[0])
    x = unitario(x) if np.linalg.norm(x) > 0.05 else unitario(np.cross((0.0, 0.0, 1.0), va[0]) if abs(va[0][2]) < 0.9 else np.cross((1.0, 0.0, 0.0), va[0]))
    for i in range(len(va)):
        if i:
            eje, cos = np.cross(va[i - 1], va[i]), va[i - 1] @ va[i]
            x = x * cos + np.cross(eje, x) + eje * (eje @ x) / (1 + max(cos, -0.9))
        x = unitario(x - va[i] * (x @ va[i]))
        lado[i], sobre[i] = x, np.cross(va[i], x)
    return lado, sobre


def _aplanar(M, entero, polo_a, polo_b, vueltas=120):
    """Mueve un poco los vértices para que cada cara de cuatro quede plana: así casan sin rendijas."""
    antes, M = M, M.copy()
    # Como mucho, una parte de lo que mide el anillo: si no, los tubos muy doblados se deforman.
    tope = np.clip(np.linalg.norm(antes - antes.mean(1, keepdims=True), axis=-1).mean(1) * 0.16, 0.02, 0.8)[:, None, None]
    a, b = (1 if polo_a else 0), len(M) - (1 if polo_b else 0)
    if b - a < 2:
        return M
    for _ in range(vueltas):
        Q = M[a:b]
        s = np.roll(Q, -1, 1)
        p, q, r, t = Q[:-1], s[:-1], s[1:], Q[1:]
        n = np.cross(r - p, t - q)
        n /= np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-9)
        h = ((p + r - q - t) * n).sum(-1, keepdims=True) / 4
        if not entero:
            h[:, -1] = 0
        c, k = np.zeros_like(Q), np.zeros((*Q.shape[:2], 1))
        c[:-1] -= h * n
        c[:-1] += np.roll(h * n, 1, 1)
        c[1:] += h * n
        c[1:] -= np.roll(h * n, 1, 1)
        k[:-1] += 2
        k[1:] += 2
        M[a:b] = Q + c / k
        va = M - antes
        lejos = np.linalg.norm(va, axis=-1, keepdims=True)
        M = antes + va * np.minimum(1, tope / np.maximum(lejos, 1e-9))
    return M


def _ensancha(q, margen):
    """Un polígono convexo con cada lado un poco más afuera."""
    n, salen = len(q), []
    area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(q, [*q[1:], q[0]]))
    for i in range(n):
        a, b, c = q[i - 1], q[i], q[(i + 1) % n]
        d, e = b - a, c - b
        ld, le = np.linalg.norm(d), np.linalg.norm(e)
        if ld < 1e-6 or le < 1e-6:
            salen.append(b)
            continue
        s = 1 if area > 0 else -1
        nd, ne = np.array((d[1], -d[0])) / ld * s, np.array((e[1], -e[0])) / le * s
        m = nd + ne
        k = margen * 2 / max(m @ m, 0.9)
        salen.append(b + m * k)
    return np.array(salen)


def _pesos(q, x, y):
    """Cuánto cuenta cada esquina en cada punto (coordenadas de valor medio)."""
    d = np.stack([np.stack((a - x, b - y), -1) for a, b in q], -2)
    r = np.linalg.norm(d, axis=-1) + 1e-6
    sig = np.roll(d, -1, -2)
    rs = np.roll(r, -1, -1)
    cruz = d[..., 0] * sig[..., 1] - d[..., 1] * sig[..., 0]
    punto = (d * sig).sum(-1)
    tan = (r * rs - punto) / np.where(np.abs(cruz) < 1e-9, 1e-9, cruz)
    w = (np.roll(tan, 1, -1) + tan) / r
    s = w.sum(-1, keepdims=True)
    w = np.where(np.abs(s) < 1e-9, 1.0 / len(q), w / np.where(np.abs(s) < 1e-9, 1, s))
    w = np.clip(w, 0, 1)
    return w / np.maximum(w.sum(-1, keepdims=True), 1e-9)
