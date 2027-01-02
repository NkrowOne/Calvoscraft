"""El Botones: el robot que atiende la puerta de Calvos Inc., con su uniforme y su gorro, los cascos puestos, las monedas en una mano y el logotipo de Discord girando sobre la cabeza. Mira hacia z negativa."""
import math

import numpy as np

import logo_discord
from criaturas.criatura import junta, montar
from escultor import giro
from liso import Liso, mirando

#: La mano de las monedas es la suya derecha (0) y con la otra (1) saluda.
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 4.2, 0)),
    "cabeza": ("cuerpo", (0, 12.4, 0)),
    **{h: ("cabeza", (0, 17.0, -3.6)) for h in ("ojos", "cierra", "feliz")},
    "logo": ("cabeza", (0, 31.0, 0)),
    **{k: v for j, s in ((0, 1), (1, -1)) for k, v in {f"brazo{j}": ("cuerpo", (s * 5.5, 10.2, 0)), f"ante{j}": (f"brazo{j}", (s * 6.3, 7.0, 0)), f"mano{j}": (f"ante{j}", (s * 6.3, 3.4, 0))}.items()},
    "moneda": ("mano0", (6.3, 1.6, -3.0)),
}
AZUL = dict(c=(74, 86, 214), brillo=.25)
HIERRO, NEGRO = dict(c=(92, 98, 114), brillo=.3, metal=.3), dict(c=(34, 36, 48), brillo=.3)
ORO = dict(c=(206, 146, 38), brillo=.35, metal=.2)
GUANTE = dict(c=(146, 150, 162), brillo=.15)
CHAPA, TELA, TELA2, DORADO, PANTALLA, LUZ = (150, 156, 170), (38, 62, 118), (26, 42, 84), (206, 146, 38), (24, 26, 50), (150, 226, 255)
PAÑO = dict(c=TELA, brillo=.15)
#: Cuánto se mete detrás de la pantalla lo que no se ve.
DENTRO = 1.2


def grano(P, fuerza=0.05):
    """El punteado de las texturas de Minecraft: cada punto, un poco más claro o más oscuro."""
    q = np.floor(P + 1e-3).astype(int)
    h = (q[..., 0] * 73856093 ^ q[..., 1] * 19349663 ^ q[..., 2] * 83492791) & 0xFFFF
    return 1 + fuerza * ((h % 97) / 48 - 1)


def chapa(pinta=None):
    """Hierro, con las juntas del bloque de hierro. @param pinta (a, b, P, color) -> color, lo que lleva encima"""
    def f(a, b, P):
        c = np.ones((*a.shape, 3)) * CHAPA * grano(P)[..., None]
        c[np.abs((P[..., 1] - 12.9) % 2.75 - .25) < .25] *= .86
        return c if pinta is None else pinta(a, b, P, c)
    return f


def paño(pinta=None):
    def f(a, b, P):
        c = np.ones((*a.shape, 3)) * TELA * grano(P, .04)[..., None]
        y = P[..., 1]
        c[y < 6.1] = DORADO  # el cinturón
        c[y < 5.1] = TELA2
        return c if pinta is None else pinta(a, b, P, c)
    return f


def _redondo(x, y, medio_x, medio_y, r):
    """Cuánto se está dentro de un rectángulo de esquinas redondas: más de cero, dentro."""
    dx, dy = np.abs(x) - medio_x + r, np.abs(y) - medio_y + r
    return r - np.hypot(np.maximum(dx, 0), np.maximum(dy, 0)) - np.minimum(np.maximum(dx, dy), 0)


def cara(a, b, P, c):
    """La pantalla, con su marco y una sonrisa."""
    x, y = P[..., 0], P[..., 1] - 16.9
    d = _redondo(x, y, 4.75, 3.0, 1.2)
    c[d > -.5] = (122, 130, 150)
    c[d > 0] = PANTALLA
    c[(d > 0) & (x - y * .8 > 2.2) & (x - y * .8 < 3.4)] = (40, 44, 80)
    x = np.abs(x)
    c[(x < 1.2) & (np.abs(y + 2.0) < .26) | (np.abs(x - 1.45) < .26) & (np.abs(y + 1.5) < .26)] = LUZ
    return c


def pecho(a, b, P, c):
    """La pechera, con sus dos filas de botones, y la hebilla."""
    col, fila = (np.round(P[..., i] / k - q).astype(int) for i, k, q in ((0, .5077, 0), (1, .5091, 15.714)))  # la cuadrícula del dibujo, desde el centro
    c[(fila > -4) & (np.abs(col) == 5)] = TELA2
    boton = (np.abs(np.abs(col) - 2.5) < 1) & ((fila + 2) % 3 < 2) & (fila > -3)
    c[boton] = DORADO
    c[boton & ((fila + 2) % 3 == 1) & ((col == -2) | (col == 3))] = (226, 190, 100)
    c[(fila <= -4) & (np.abs(col) < 2)] = (222, 180, 84)
    c[(fila == -4) & (col == 0)] = TELA2
    return c


def moneda(l, c, r, grueso, z=(0, 0, 1), suelta=False):
    """Con el canto estriado y la corona de las monedas de la ciudad.
    @param suelta la que lanza: da vueltas, así que no tiene una cara a oscuras"""
    c, z = np.array(c, float), np.array(z, float)
    n, antes = 12, l._hacia
    l._hacia = lambda q: antes(np.stack((q[..., 0], np.abs(q[..., 2]) if suelta else -q[..., 2], q[..., 1]), -1))  # en la mano van tumbadas: la luz les da por la cara
    l.tronco(c - z * grueso / 2, c + z * grueso / 2, r, r, {**ORO, "c": (176, 116, 28), "brillo": .1}, n, "", lambda v, h: 0.92 + 0.2 * (np.floor(v * n * 2) % 2))

    def dibujo(u, v, P):
        d, k = np.hypot(u, v), np.ones((*u.shape, 3)) * (178, 112, 28)
        k[d > r * .74] = (204, 144, 38)
        x, y = u / r * 4, -v / r * 4
        corona = (np.abs(x) < 1.9) & (y > -1.4) & (y < np.select([np.abs(x) > 1.2, np.abs(x) < .45], [1.3, 1.9], .2)) & ~((y > -.85) & (y < -.45))
        k[corona] = (214, 172, 74)
        return k

    borde = [(r * math.cos(math.pi * (2 * i + 1) / n), r * math.sin(math.pi * (2 * i + 1) / n)) for i in range(n)]
    x = np.array((1.0, 0, 0))
    for s in (1, -1):
        l.poligono(c + z * grueso / 2 * s, z * s, x, borde, np.cross(z, x), dict(c=(255, 255, 255)), dibujo, 4)
    l._hacia = antes


#: Por dónde le da la luz del juego a cada pieza: por arriba, salvo a la mano de las monedas, que va tumbada, y a la otra, que se levanta para saludar. La moneda suelta da vueltas: cada cara la recibe cuando mira a la calle.
ARRIBA = {"ante0": (0, 0, -1), "mano0": (0, 0, -1), "moneda": None, "ante1": (-1, 0, 0), "mano1": (-1, 0, 0)}


class Trozo:
    """Lo que lleva un hueso: una figura lisa con la sombra ya pintada, como las de los comercios. El juego apenas la cambia: si no, la cara y el logotipo se quedarían a media luz al mirar a la calle (cliente/Suaves.java)."""

    def __init__(self, l, arriba):
        for q in l.caras:
            n = np.cross(q["v"], q["u"])
            n = n / np.linalg.norm(n)
            if arriba is None:
                h = .57 * n + .82 * np.array((0, -n[2], n[1]))
            else:
                d = np.array(arriba, float)
                h = d + .3 * n if n @ d > -.01 else d - n * (n @ d) + .3 * n  # nunca hacia dentro de la pieza
                if d[0]:  # de lado llega menos
                    c = q["im"][..., :3]
                    q["im"][..., :3] = c * np.minimum(1.2, 255 / np.maximum(c.max(-1, keepdims=True), 1))
            q["hacia"] = np.tile(h / np.linalg.norm(h), (2, 2, 1))
        self.liso, self.caras = l, l.caras

    def escribir(self, ruta, *_, **__):
        return self.liso.escribir(ruta, rumbos=True)


class Lisas:
    """Lo mismo que un Molde ya acabado: piezas, sus centros y sus articulaciones."""

    def __init__(self):
        self.piezas, self.ejes, self.articula = {}, {}, {}

    def pon(self, hueso, haz):
        """@param haz qué se modela, en la figura entera"""
        e, l = np.array(HUESOS[hueso][1], float), Liso(2, "todos")
        if hueso[-1] in "01":  # los brazos se levantan: su luz no puede depender de cómo cuelgan
            l._hacia = lambda n: (q := n * .45 + (0, .62, -.62)) / np.linalg.norm(q, axis=-1, keepdims=True)
        with l.en(-e):
            haz(l)
        self.piezas[hueso], self.ejes[hueso], self.articula[hueso] = Trozo(l, ARRIBA.get(hueso, (0, 1, 0))), e, e

    def acabar(self):
        return self


def esculpir():
    m = Lisas()

    def piernas(l):
        for s in (-1, 1):
            l.tronco((s * 2.3, 1.5, 0), (s * 2.3, 4.9, 0), 1.15, 1.15, HIERRO, 8, "", lambda v, h: np.where((h * 3.4) % 1 < .3, .72, 1.05))
            l.caja((s * 2.3, 1.05, -.5), (1.75, 1.05, 2.5), NEGRO, canto=.5)
    m.pon("raiz", piernas)

    def cuerpo(l):
        l.caja((0, 8.0, 0), (4.3, 3.8, 3.1), {**PAÑO, "pinta": paño()}, canto=1.0, pinta={"n": paño(pecho)})
        l.tronco((0, 11.7, 0), (0, 12.3, 0), 2.2, 2.2, ORO, 10, "b")
        l.tronco((0, 12.3, 0), (0, 13.2, 0), 1.5, 1.5, HIERRO, 8, "")
        for s in (-1, 1):  # las charreteras
            l.caja((s * 4.5, 11.4, 0), (1.5, .45, 1.6), ORO)
    m.pon("cuerpo", cuerpo)

    def cabeza(l):
        l.caja((0, 17.0, 0), (5.7, 4.0, 4.6), dict(c=CHAPA, brillo=.2, pinta=chapa()), canto=1.0, pinta={"n": chapa(cara)})
        # Los cascos, con su micrófono.
        for s in (-1, 1):
            l.tronco((s * 5.6, 16.9, .2), (s * 6.5, 16.9, .2), 2.5, 2.5, NEGRO, 10, "")
            l.tronco((s * 6.5, 16.9, .2), (s * 7.5, 16.9, .2), 2.8, 2.4, AZUL, 10, "b", None, lambda u, v, P: np.where((np.hypot(u, v) < 1.3)[..., None], (150, 160, 255), AZUL["c"]))
        l.tubo([(-7.0, 15.2, -1.2), (-6.9, 14.1, -3.6), (-6.0, 13.7, -5.6), (-4.6, 13.8, -6.1)], [.34, .32, .3, .3], HIERRO, 5)
        l.caja((-4.1, 13.85, -6.1), (.7, .55, .55), NEGRO)
        # El gorro, algo ladeado.
        with l.en((-.7, 20.9, .2), giro(z=7)):
            l.tronco((0, 0, 0), (0, 1.15, 0), 3.95, 4.0, ORO, 12, "a")
            l.tronco((0, 1.15, 0), (0, 3.5, 0), 3.8, 4.1, PAÑO, 12, "")
            l.tronco((0, 3.5, 0), (0, 4.0, 0), 4.1, 3.6, ORO, 12, "b", None, lambda u, v, P: np.where((np.hypot(u, v) > 3.0)[..., None], DORADO, TELA), px=4)
            l.tronco((0, 4.0, 0), (0, 4.8, 0), .9, .7, ORO, 8, "b")
    m.pon("cabeza", cabeza)

    def raya(dibujo, z=-4.67 + DENTRO):
        """Algo que brilla en la pantalla, una vez por ojo. Lo que no se ve espera detrás de ella."""
        def haz(l):
            for s in (-1, 1):
                u, v = mirando((0, 0, -1))
                l.cara((s * 2.2, 17.4, z), u, v, 3.0, 3.4, dict(c=LUZ), None, None, lambda a, b, s=s: dibujo(a, -b))
        return haz
    m.pon("ojos", raya(lambda x, y: _redondo(x, y, .85, 1.35, .5) > 0, -4.67))
    m.pon("cierra", raya(lambda x, y: (np.abs(x) < 1.1) & (np.abs(y + .3) < .28)))
    m.pon("feliz", raya(lambda x, y: (np.abs(np.hypot(x, y + .8) - 1.15) < .32) & (y > -.7)))

    def logo(l):
        im = np.asarray(logo_discord.logotipo()).astype(float)
        punto, grueso = 9.6 / 16, .62
        for s in (1, -1):
            u, v = mirando((0, 0, s))
            l.cara((0, 31.0, grueso * s), u, v, 9.6, 9.6, dict(c=(255, 255, 255)), lambda a, b, P: im, px=1 / punto)
        for que, x0, y0, x1, y1 in logo_discord.tramos(im[..., 3] > 0):
            n = {"up": (0, 1, 0), "down": (0, -1, 0), "east": (1, 0, 0), "west": (-1, 0, 0)}[que]
            c = ((x0 + x1) / 2 - 8) * punto, 31.0 + (8 - (y0 + y1) / 2) * punto, 0
            u, v = mirando(n, (0, 0, 1)) if que in ("up", "down") else mirando(n)
            largo = max(x1 - x0, y1 - y0) * punto
            l.cara(c, u, v, *((largo, 2 * grueso) if que in ("up", "down") else (2 * grueso, largo)), dict(c=(56, 64, 180)))
    m.pon("logo", logo)

    for j, s in ((0, 1), (1, -1)):
        m.pon(f"brazo{j}", lambda l: l.tubo([(s * 5.2, 10.9, 0), (s * 6.0, 9.2, 0), (s * 6.3, 7.0, 0)], [1.25, 1.25, 1.15], PAÑO, 8, ""))

        def ante(l):
            l.bolita((s * 6.3, 7.0, 0), 1.16, PAÑO)
            l.tronco((s * 6.3, 4.5, 0), (s * 6.3, 6.8, 0), 1.3, 1.15, PAÑO, 8, "")
            l.tronco((s * 6.3, 3.6, 0), (s * 6.3, 4.5, 0), 1.5, 1.5, ORO, 8, "ab")
        m.pon(f"ante{j}", ante)

        def mano(l):
            # Un guante: la palma y el pulgar, que da hacia el cuerpo. La palma mira hacia z negativa.
            l.caja((s * 6.3, 2.0, .1), (1.5, 1.6, .65), GUANTE, canto=.45)
            l.caja((s * 6.3 - s * 1.75, 2.5, -.2), (.5, .95, .55), GUANTE)
            if j == 0:
                for i, (x, y) in enumerate(((0, 0), (.22, .12), (-.12, -.1))):
                    moneda(l, (6.3 + x, 1.6 + y, -.9 - i * .72), 2.1, .66)
        m.pon(f"mano{j}", mano)
    m.pon("moneda", lambda l: moneda(l, (6.3, 1.6, -3.06), 2.1, .66, suelta=True))
    return m


# --- Mover -------------------------------------------------------------------------------------------------------------------
# Los ojos no se encogen: pasan detrás de la pantalla. Así un gesto puede sumarse al reposo, que es el que hace girar el logotipo, aunque justo entonces parpadee.
SALE, ENTRA, IGUAL = (dict(sitio=(0, 0, z)) for z in (-DENTRO, DENTRO, 0))
ABRE = dict(ojos=IGUAL, cierra=IGUAL, feliz=IGUAL)
GUIÑO, FELIZ = dict(ojos=ENTRA, cierra=SALE), dict(ojos=ENTRA, cierra=ENTRA, feliz=SALE)


def figura(molde):
    f = montar("bot", 1.0, 0.95, 2.2, HUESOS, molde, reposos={"brazo0": (22, 0, 12), "ante0": (68, 0, -12), "brazo1": (-4, 0, -14), "ante1": (18, 0, 6)})
    f.mira("cabeza", 0.9, 22, 55)
    f.onda("cuerpo", "y", 0.12, 0.45).onda("logo", "y", 0.4, 0.35, 0.3).onda("brazo1", "gz", 1.5, 0.45, 0.2)
    dura = 8.0
    parpadea = lambda t: [(t, GUIÑO, "salta"), (t + .13, dict(ojos=IGUAL, cierra=IGUAL), "salta")]
    al = lambda y=0.0, gira=0.0: {"moneda": dict(sitio=(0, 0, -y), giro=(gira, 0, 0))}
    cuerpo = lambda gx=0.0, gy=0.0, gz=0.0, y=0.0: {"cuerpo": dict(giro=(gx, gy, gz), sitio=(0, y, 0))}
    cabeza = lambda gx=0.0, gy=0.0, gz=0.0: {"cabeza": (gx, gy, gz)}
    brazo = lambda j, a=(0, 0, 0), b=(0, 0, 0), c=(0, 0, 0): {f"brazo{j}": a, f"ante{j}": b, f"mano{j}": c}

    # De pie: reparte el peso, mira alrededor y, una vez por vuelta, lanza la moneda de arriba y la recoge.
    reposo = junta(
        [(0, {**cuerpo(), **cabeza(), **brazo(0), **brazo(1), **al(), **ABRE}), (1.6, {**cuerpo(0, 3, 1), **cabeza(0, 9, -2)}), (3.4, {**cuerpo(0, -3, -1), **cabeza(1, -8, 3)}), (4.3, {**cuerpo(-1, -4, 0), **cabeza(-9, -24, 0)}),
         (5.0, {**cabeza(-7, -26, 0), **brazo(0), **al()}), (5.18, {**brazo(0, (-7, 0, 0), (2, 0, 0)), **al()}), (5.3, {**brazo(0, (9, 0, 0), (2, 0, 0)), **al(.3)}, "lineal"),
         (5.62, {**cabeza(6, -24, 0), **al(7.4, 360)}, "frena"), (5.94, {**brazo(0, (3, 0, 0)), **cabeza(-7, -25, 0), **al(.3, 720)}, "golpe"), (6.06, {**brazo(0, (-5, 0, 0), (1, 0, 0)), **al(0, 720)}), (6.4, {**brazo(0), **cuerpo(0, -2, 0), **cabeza(-3, -12, 5)}),
         (dura, {**cuerpo(), **cabeza(), **brazo(0), **brazo(1), **al(0, 720), **ABRE})],
        [(0, {"logo": (0, 0, 0)}), (dura, {"logo": (0, 720, 0)}, "lineal")], *(parpadea(t) for t in (1.1, 3.2, 3.5, 6.7)))
    f.marcha("reposo", dura, rumbo="quieto", claves=[(t / dura, *q) for t, *q in reposo])

    nada = {**cuerpo(), **cabeza(), **brazo(0), **brazo(1), **ABRE}
    mas = dict(anda=1.0, entra=0.15)
    # Saluda con la mano libre.
    arriba = lambda k=0: brazo(1, (0, 0, -84), (-18, 0, -62 + 22 * k), (0, 0, 8 * k))
    f.gesto("saluda", junta([(0, nada), (.28, {**arriba(-1), **cuerpo(0, 0, 3), **cabeza(3, 0, 7)}), *((.5 + .2 * i, arriba((1, -1)[i % 2])) for i in range(6)), (1.7, {**cuerpo(0, 0, 3), **cabeza(3, 0, 7)}), (2.1, nada)],
                            [(.18, FELIZ, "salta"), (1.72, ABRE, "salta")]), **mas)
    # Lo cuenta: señala el logotipo y ofrece las monedas.
    f.gesto("ofrece", junta([(0, nada), (.35, {**cuerpo(3, 4, 0), **cabeza(14, 0, -6), **brazo(1, (0, 0, -96), (-18, 0, -58))}), (.55, brazo(1, (0, 0, -90), (-18, 0, -52))), (.75, brazo(1, (0, 0, -96), (-18, 0, -58))), (1.15, {**cuerpo(3, 4, 0), **cabeza(12, 0, -5), **brazo(1, (0, 0, -94), (-18, 0, -56)), **brazo(0)}),
                             (1.6, {**cuerpo(-7, 7, 0), **cabeza(6, -6, 7), **brazo(0, (38, 0, -2), (-31, 0, 2)), **brazo(1, (0, 0, -14), (10, 0, 4))}, "rebota"), (2.9, {**cuerpo(-6, 6, 0), **cabeza(5, -5, 6), **brazo(0, (35, 0, -2), (-29, 0, 2)), **brazo(1, (0, 0, -12), (10, 0, 4))}), (3.4, nada)],
                            [(1.5, FELIZ, "salta"), (2.92, ABRE, "salta")]), **mas)
    # Da dos saltitos.
    salto = lambda y=0.0: {"raiz": dict(sitio=(0, y, 0))}
    f.gesto("contento", junta([(0, {**nada, **salto()}), (.14, {**cuerpo(-3, 0, 0, -.5), **salto()}), (.32, {**cuerpo(2, 5, 0), **salto(3.2), **brazo(1, (0, 0, -92), (-18, 0, -62)), **cabeza(5)}), (.5, {**cuerpo(-3, 0, 0, -.5), **salto()}), (.68, {**cuerpo(2, -5, 0), **salto(3.2), **cabeza(5)}),
                               (.86, {**cuerpo(-3, 0, 0, -.5), **salto(), **brazo(1, (0, 0, -80), (-18, 0, -50))}), (1.3, {**nada, **salto()})],
                              [(.1, FELIZ, "salta"), (1.12, ABRE, "salta")]), **mas)
    return f
