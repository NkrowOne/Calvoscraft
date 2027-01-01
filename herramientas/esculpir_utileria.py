"""Lo liso de los juegos: toldos y estandartes de la fortaleza, y botes, tubos, caballete y focos de las salas.

Lo escriben esculpir_juegos.py y esculpir_salas.py, cada uno en su tabla. Van con liso.py, porque son planchas, cilindros y conos: en dados salían en escalones y con el triple de rectángulos.
Medidas y sitio, los de siempre: quien los coloca no nota el cambio.
"""
import math

import numpy as np
from PIL import Image

from escultor import giro
from liso import Liso, relieve, unitario

V = lambda *v: np.array(v, float)
X, Y, Z = np.eye(3)

CREMA, ROJO, AZUL = (236, 222, 190), (186, 40, 44), (44, 84, 168)
HIERRO, ACERO = dict(c=(104, 110, 124), brillo=.3, metal=.5), dict(c=(190, 196, 208), brillo=.4, metal=.5)
ORO, MADERA = dict(c=(236, 182, 64), brillo=.45, metal=.5), (168, 112, 64)


def mezcla(si, a, b):
    return np.where(np.asarray(si)[..., None], np.array(a, float), np.array(b, float))


def veta(eje=1, junta=0):
    """Madera con la veta a lo largo de un eje."""
    o = [k for k in range(3) if k != eje]

    def f(a, b, P):
        u, v, w = P[..., o[0]], P[..., o[1]], P[..., eje]
        return 1 - .16 * (np.sin(u * 6 + v * 5 + np.sin(w * .35) * 1.3) > .5) - .08 * (np.sin(u * 11 - v * 7 + np.sin(w * .2 + 2)) > .7)

    return f


def toldo(color):
    """La lona a rayas de un taller, con la caída y el faldón de ondas. La pared queda detrás."""
    l, tinte, paso = Liso(2, "dos"), {"rojo": ROJO, "azul": AZUL}[color], 5.8
    lona = dict(c=CREMA, brillo=.05)
    raya = lambda x: np.floor((x + 23.2) / paso) % 2 == 0
    fondo = lambda u: 8 + 12 * u ** 1.25 - .5 * math.sin(u * math.pi)
    cortes = [(fondo(u), -9.5 + 19 * u) for u in (0, .3, .65, 1)]

    def tela(a, b, P):
        """Las costuras entre rayas y las arrugas de la lona, que cae entre varilla y varilla."""
        x = P[..., 0]
        k = ((x + 23.2) / paso) % 1
        return mezcla(raya(x), tinte, CREMA) * (1 - .2 * (np.minimum(k, 1 - k) < .05) - .07 * (np.sin(x * .7 + P[..., 2] * .5) > .8))[..., None]

    for (y0, z0), (y1, z1) in zip(cortes, cortes[1:]):
        v = unitario((0, y0 - y1, z0 - z1))
        for s in (1, -1):  # por encima y por debajo, que en sombra es más oscura
            u = X * -s
            comba = lambda P, n=np.cross(v, u): n + X * (.34 * np.sin((P[..., 0] + 23.2) * 2 * math.pi / paso))[..., None]
            l.cara((0, (y0 + y1) / 2, (z0 + z1) / 2), u, v, 46.4, math.hypot(y1 - y0, z1 - z0) + .05, lona if s > 0 else dict(c=(190, 176, 150)), tela if s > 0 else lambda a, b, P: tela(a, b, P) * .78, comba)
    bajo = lambda x: 5.2 - 2.0 * np.abs(np.sin((x + 23.2) * math.pi / paso)) ** .7

    def falda(a, b, P):
        return tela(a, b, P) * np.where(P[..., 1] - bajo(P[..., 0]) < .6, .74, 1)[..., None]

    for s in (1, -1):
        u = X * -s
        l.cara((0, 5.65, -9.5), u, -Y, 46.4, 5.1, lona, falda, None, lambda a, b, s=s: 5.65 - b > bajo(-a * s))
    l.tronco((-23.6, 8, -8.8), (23.6, 8, -8.8), .7, .7, dict(c=MADERA), 4, desde=45)
    for q in (-1, 1):
        l.tronco((q * 22.6, 7.6, -8.4), (q * 22.6, 4.6, 10), .55, .55, HIERRO, 4, "", desde=45)
        l.tronco((q * 22.6, 20, 9.2), (q * 22.6, 4, 9.6), .7, .7, HIERRO, 4, desde=45)
    return l


def estandarte():
    """Dos bloques de ancho y seis de largo, colgado de su barra: cae en pliegues y termina en dos puntas."""
    l, tela = Liso(2.5, "dos"), dict(c=ROJO, brillo=.06)
    onda = lambda x: .95 * np.sin(x * .8 + .6)
    d_onda = lambda x: .76 * np.cos(x * .8 + .6)
    pico = lambda x: 3 + 7 * np.abs(np.abs(x) - 8.4) / 8.4

    def dibujo(a, b, P):
        x, y = P[..., 0], P[..., 1]
        oro = ((np.abs(x) > 7) | (y < pico(x) + 1.5)) & ~((np.abs(x) > 8) | (y < pico(x) + .5))
        corona = (np.abs(y - 25.6) < 1.1) & (np.abs(x) < 4.8)
        for q in (-1, 0, 1):
            corona |= (np.abs(x - q * 3.9) < np.clip((32.2 + (q == 0) - y) * .42, -1, 1.9)) & (y > 26)
            corona |= np.hypot(x - q * 3.9, y - 32.6 - (q == 0)) < .8
        espadas = np.zeros(x.shape, bool)
        for q in (-1, 1):
            u, v = (x * q + (y - 17)) * .7071, (-x * q + (y - 17)) * .7071
            espadas |= ((np.abs(v) < .7) & (np.abs(u) < 6.4)) | ((np.abs(u + 3.6) < .6) & (np.abs(v) < 2.1))
        c = mezcla(oro | corona, ORO["c"], ROJO)
        c[espadas] = (240, 230, 206)
        c[corona & (np.abs(y - 25.6) < .45) & (np.abs(x % 2.4 - 1.2) < .45)] = ROJO
        hilo = .95 + .05 * ((np.floor(x * 2.5) + np.floor(y * 2.5)) % 2)
        return c * hilo[..., None]

    cortes = np.linspace(-8.4, 8.4, 9)
    for x0, x1 in zip(cortes, cortes[1:]):
        a, b = V(x0, 0, onda(x0)), V(x1, 0, onda(x1))
        for s in (1, -1):
            u = unitario(b - a) * -s
            normal = lambda P, s=s: np.stack((d_onda(P[..., 0]) * s, np.zeros(P.shape[:2]), np.full(P.shape[:2], -1.0 * s)), -1)
            borde = max(pico(x0), pico(x1)), min(pico(x0), pico(x1)) - 1.2
            # Arriba, la tela entera; abajo, el pico con su fleco.
            l.cara((a + b) / 2 + Y * (44.4 + borde[0]) / 2, u, -Y, np.linalg.norm(b - a) + .04, 44.4 - borde[0], tela, dibujo, normal)
            h = borde[0] - borde[1]
            m = (borde[0] + borde[1]) / 2

            def fleco(c, d, P):
                f = P[..., 1] < pico(P[..., 0])
                q = dibujo(c, d, P)
                q[f] = np.array(ORO["c"]) * (.82 + .3 * (np.floor(P[..., 0][f] * 3) % 2))[..., None]
                return q

            centro = (a + b) / 2
            l.cara(centro + Y * m, u, -Y, np.linalg.norm(b - a) + .04, h, tela, fleco, normal, lambda c, d, u=u, centro=centro, m=m: m - d > pico(centro[0] + c * u[0]) - 1.2)
    l.tronco((-10.6, 44.8, 0), (10.6, 44.8, 0), 1.2, 1.2, dict(c=(112, 70, 40)), 8, "", lambda v, h: 1 - .14 * (np.sin(v * 40 + h * 3) > .6))
    for q in (-1, 1):
        l.bola((q * 11.2, 44.8, 0), 1.9, ORO, 4, 8)
        l.tronco((q * 7, 45, 0), (q * 7, 45.6, 4), .7, .7, HIERRO, 4, desde=45)
    return l


def foco():
    """Un proyector con sus aletas, colgado y mirando hacia abajo. Seis bloques."""
    l, negro, n = Liso(1.5, "todos"), dict(c=(44, 44, 54), brillo=.35), 12
    aletas = lambda v, h: np.where((np.abs((h * 7) % 1 - .5) < .2) & (h > .3), 1.7, 1.0)
    with l.en((0, 20, 0), giro(x=-48)):
        l.tronco((0, 0, -7), (0, 0, 9), 9, 9, negro, n, "", aletas)
        l.tronco((0, 0, 9), (0, 0, 12), 9, 6, negro, n, "b", tapa=lambda u, v, P: np.where(np.hypot(u, v) % 2.2 < .8, 1.7, 1))
        l.tronco((0, 0, -9.4), (0, 0, -6.6), 10.4, 10.4, ORO, n, "b")
        corona = [[(r * math.cos(math.pi * (2 * i + 1) / n), r * math.sin(math.pi * (2 * i + 1) / n)) for i in range(n)] for r in (10.4, 8.6)]
        l.plancha(corona, -9.4, -9.4, ORO, sin="sc")
        l.tronco((0, 0, -9.4), (0, 0, -8.4), 8.6, 8.6, ORO, n, "", dentro=True)
        # La lente: un cristal encendido, con sus anillos.
        l.poligono((0, 0, -8.5), (0, 0, -1), X, corona[1], Y, dict(c=(255, 244, 206), luz=True), lambda u, v, P: 1 - .1 * (np.hypot(u, v) % 2.4 < .5) + .08 * (np.hypot(u, v) < 3))
        for k in range(4):  # las viseras, abiertas
            with l.en((0, 0, 0), giro(z=90 * k)):
                fuera, cerca = V(0, 13, -14.6), V(0, 9.9, -9)
                for s in (1, -1):
                    a, b = (cerca, fuera)
                    lado = lambda p, w: p + X * w
                    q = [lado(a, -6.2), lado(a, 6.2), lado(b, 8.2), lado(b, -8.2)]
                    l.cuadro(q[::s], negro, lambda u, v, P: 1 + .5 * (np.abs(P[..., 2] + 14.2) < .5))
    l.tubo([(-11.6, 20, 0), (-11.6, 36, 0), (11.6, 36, 0), (11.6, 20, 0)], 1.2, HIERRO, 4)
    for q in (-1, 1):
        l.tronco((q * 9, 20, 0), (q * 13.4, 20, 0), 2, 2, HIERRO, 6, "b" if q > 0 else "b")
    l.tronco((0, 36, 0), (0, 47, 0), 1.5, 1.5, HIERRO, 6, "b")
    return l


def bote(color, px=2.5):
    """Un bote de pintura abierto, con los churretes por fuera. Ocupa 2,6 bloques de radio y 3 de alto. @param color el de la pintura"""
    l, n, r, chapa_ = Liso(px, "todos"), 16, 20.6, dict(c=(142, 150, 166), brillo=.3, metal=.4)
    pintura, papel = dict(c=color, brillo=.45, fino=12), (212, 204, 186)
    m = np.random.default_rng(5)
    gotas = [(k / 9 + m.random() * .045, 4 + 13 * m.random(), 1.2 + 1.7 * m.random() ** 2) for k in range(9)]
    largo = 2 * math.pi * r
    alto = lambda P: (np.arctan2(P[..., 0], -P[..., 2]) / 2 / math.pi) % 1

    def gota(v, y):
        """Cuánto sobresale la pintura que ha caído por fuera: 0 donde no hay."""
        h = np.zeros(v.shape)
        for g, baja, w in gotas:
            x = ((v - g + .5) % 1 - .5) * largo
            fin = 23.4 - baja
            ancho = w * (1 + .5 * np.clip((y - 20.4) / 3, 0, 1) ** 2 + .15 * np.clip(1 - (y - fin) / 4, 0, 1))  # se abre al salir del borde y al final
            d = np.where(y > fin, np.abs(x) / ancho, np.hypot(x, y - fin) / (w * 1.15))
            h = np.maximum(h, np.sqrt(np.clip(1 - d ** 2, 0, 1)) * w)
        return h

    def chapa(a, b, P):
        v, y = alto(P), P[..., 1]
        x = ((v * 2) % 1 - .5) * largo / 2
        c = mezcla(np.abs(y - 11) < 7, papel, chapa_["c"])
        etiqueta = (np.abs(y - 11) < 7)
        c[etiqueta & (np.abs(np.abs(y - 11) - 5.6) < .4)] = np.array(color) * .8
        # En la etiqueta, una gota de la misma pintura.
        d = np.hypot(x, y - 9.7)
        c[etiqueta & ((d < 2.9) | ((y > 9.7) & (np.abs(x) < 2.75 * np.clip((15.4 - y) / 5.2, 0, 1))))] = color
        c[etiqueta & (np.hypot(x + 1.1, y - 9.2) < .8)] = papel
        c = c * np.where(~etiqueta & (np.abs((y - 2.3) % 18.9 - .1) < .35), .78, 1)[..., None]
        g = gota(v, y)
        c[g > 0] = color
        sombra = (g == 0) & (gota(v, y + .9) > 0)
        c[sombra] *= .72
        return c

    def normal(P):
        v, y, e = alto(P), P[..., 1], .25
        fuera = P * (1, 0, 1) / r
        g = gota(v, y)
        dx, dy = (gota(v + e / largo, y) - gota(v - e / largo, y)) / 2 / e, (gota(v, y + e) - gota(v, y - e)) / 2 / e
        lado = np.stack((-fuera[..., 2], np.zeros(v.shape), fuera[..., 0]), -1)
        return fuera - np.where(g > 0, np.clip(dx, -1, 1), 0)[..., None] * lado - np.where(g > 0, np.clip(dy, -1, 1), 0)[..., None] * Y

    t = [2 * math.pi * (k + .5) / n for k in range(n)]
    punto = lambda k, q, y: V(math.cos(t[k % n]) * q, y, math.sin(t[k % n]) * q)
    for k in range(n):
        l.cuadro((punto(k + 1, r, .1), punto(k, r, .1), punto(k, r, 23.4), punto(k + 1, r, 23.4)), chapa_, chapa, normal)
        l.cuadro((punto(k, r + 1, 22), punto(k + 1, r + 1, 22), punto(k + 1, r - .4, 24), punto(k, r - .4, 24))[::-1], chapa_, lambda a, b, P: mezcla(gota(alto(P), np.full(a.shape, 23.0)) > 0, color, chapa_["c"]), lambda P: P * (1, 0, 1) / r + Y * .7)
        l.cuadro((punto(k + 1, r - 2, 20.6), punto(k, r - 2, 20.6), punto(k, r - .4, 24), punto(k + 1, r - .4, 24))[::-1], chapa_, lambda a, b, P: mezcla(gota(alto(P), np.full(a.shape, 23.0)) > 0, color, chapa_["c"]), lambda P: Y - P * (1, 0, 1) / r)
    rizo = lambda P: .5 * np.sin(np.hypot(P[..., 0] - 5, P[..., 2] + 3) * .9) + .3 * np.sin(P[..., 0] * .35 + P[..., 2] * .2)
    l.poligono((0, 21, 0), Y, X, [(math.cos(a) * (r - 1.8), math.sin(a) * (r - 1.8)) for a in t], Z, pintura, lambda u, v, P: .82 + .1 * rizo(P), None, relieve(rizo, Y))
    for q in (-1, 1):
        l.tronco((q * (r - .6), 19, 0), (q * (r + 1.6), 19, 0), 2.1, 1.7, HIERRO, 6, "b")
    l.tubo([(-r - 1, 19, 0), (-19, 26.4, 8), (-10.4, 31, 14.6), (0, 32.4, 16.8), (10.4, 31, 14.6), (19, 26.4, 8), (r + 1, 19, 0)], .7, HIERRO, 4, "")
    l.tronco((-4.4, 32.5, 16.8), (4.4, 32.5, 16.8), 1.3, 1.3, dict(c=MADERA), 6)
    return l


def tubo_oleo(color):
    """Estrujado, con el tapón al lado y la pintura fuera. Nueve bloques."""
    l, n = Liso(2, "todos"), 10
    plomo, pintura = dict(c=(190, 194, 204), brillo=.4, metal=.5, fino=14), dict(c=color, brillo=.45, fino=12)
    anillo = lambda x, ancho, alto: [V(x, alto * (1 + math.sin(2 * math.pi * (k + .5) / n)) + .15, ancho * math.cos(2 * math.pi * (k + .5) / n)) for k in range(n)]
    cortes = [(-13, 6.2, 5.6), (-4, 6.8, 5), (5, 7.5, 3.9), (13, 8.2, 2.5), (19.6, 8.6, 1.3)]

    def piel(a, b, P):
        x, y, z = P[..., 0], P[..., 1], P[..., 2]
        c = mezcla(np.abs(x - .5) < 9.4, (240, 238, 230), plomo["c"])
        c[np.abs(x - .5) < 7.4] = color
        c[(np.abs(np.abs(x - .5) - 8.3) < .35)] = np.array(color) * .75
        letra = (np.abs(z) < 2.4) & (y > 3) & (np.abs(x - .5) < 5) & ~((np.abs(z) < 1.2) & (np.abs(x - .5) < 3.8))
        c[letra] = (240, 238, 230)
        return c

    def arruga(P):
        """Los pliegues de haberlo apretado, más marcados hacia la cola."""
        x, z = P[..., 0], P[..., 2]
        t = np.clip((x + 13) / 33, 0, 1)
        return .5 * t * np.sin(x * 1.25 + .5 * z + 1.5 * np.sin(z * .6)) + .25 * np.sin(x * .5 - z * .4)

    anillos = [anillo(*q) for q in cortes]
    for (a, b), (xa, _, ha) in zip(zip(anillos, anillos[1:]), cortes):
        for k in range(n):
            j = (k + 1) % n
            q = (a[k], a[j], b[j], b[k])
            centro = V(0, ha, 0)

            def normal(P, centro=centro, q=q):
                d = (P - centro) * (0, 1, 1) / (1, ha, 7)
                return relieve(arruga, (0, 0, 0))(P) * .9 + d / np.maximum(np.linalg.norm(d, axis=-1, keepdims=True), 1e-9)

            l.cuadro(q, plomo, piel, normal)
    l.caja((20.6, 1.55, 0), (1.5, 1.45, 9), plomo, "b", .08, .4)
    l.tronco((-13, 5.6, 0), (-15.2, 5.2, 0), 6, 2.7, plomo, n, "")
    l.tronco((-15.2, 5.2, 0), (-17.6, 5, 0), 2.4, 2.4, ACERO, 8, "b", lambda v, h: 1 - .25 * (np.abs(h * 3 % 1 - .5) < .2))
    l.tubo([(-16.8, 4.9, 0), (-19.4, 3.4, .6), (-19.2, 2.1, 4), (-20.4, 1.8, 7.2), (-16.4, 1.2, 9.4)], [1.9, 2.1, 1.9, 1.6, .6], pintura, 6, "b")
    l.tronco((-9, .1, -9.6), (-9, 3.7, -9.6), 2.6, 2.2, dict(c=(48, 48, 58), brillo=.3), 8, "b", lambda v, h: 1 + .35 * (np.floor(v * 16) % 2), lambda u, v, P: 1 + .3 * (np.hypot(u, v) < 1.2))
    return l


def pincel(l, a, p, r, color):
    """Con el mango en `a` y la punta en `p`."""
    a, p = V(*a), V(*p)
    en = lambda k: a + (p - a) * k
    l.tubo([a, en(.62), en(.76)], [r * .4, r, r * .75], dict(c=color, brillo=.4), 4, "a")
    l.tubo([en(.76), en(.86), p], [r * .9, r * 1.25, r * .2], dict(c=(206, 168, 112)), 4, "")
    l.tronco(en(.74), en(.85), r, r * 1.2, ACERO, 4, "")


def caballete(cuadro):
    """Con el gato a medio secar. Treinta y tres bloques de alto. @param cuadro (x, y) de -1 a 1 -> lo pintado"""
    l, madera = Liso(2, "todos"), dict(c=(184, 126, 74), brillo=.1)
    for pie, alto in ((V(-15, 0, -6), V(-3, 46, 5)), (V(15, 0, -6), V(3, 46, 5)), (V(0, 0, 20), V(0, 44, 5.6))):
        for u, v in ((.02, .25), (.25, 1)):  # en dos trozos: entera, se sale de lo que admite el juego
            l.tronco(pie + (alto - pie) * u, pie + (alto - pie) * v, 1.7, 1.7, madera, 4, "b" if v == 1 else "", desde=45, pinta=lambda v, h: 1 - .14 * (np.sin(v * 50 + np.sin(h * 8)) > .6))
        l.caja(pie + Y * .85, (2.1, .8, 2.1), dict(c=(112, 70, 40)), "", .1)
    l.caja((0, 12.4, -5), (17, 1.1, 2.6), madera, "", .12, pinta=veta(0))
    l.caja((0, 25, 3.4), (8.6, 1, .8), madera, "ab", pinta=veta(0))
    with l.en((0, 28.4, -1.2), giro(x=13.5)):
        w, h = 13.6, 15
        marco = [[(-w, -h), (w, -h), (w, h), (-w, h)], [(-w + 1.6, -h + 1.6), (w - 1.6, -h + 1.6), (w - 1.6, h - 1.6), (-w + 1.6, h - 1.6)]]
        l.plancha(marco, -1.5, .9, ORO, sin="s", bisel=.8, px=3)

        def gato(a, b, P):
            x, y = P[..., 0] / (w - 1.4), P[..., 1] / (h - 1.4)
            return cuadro(x.ravel(), y.ravel()).reshape(*x.shape, 3)

        def pincelada(P):
            return .05 * np.sin(P[..., 0] * 5 + 2 * np.sin(P[..., 1] * 1.4)) + .04 * np.sin(P[..., 1] * 6 + P[..., 0])

        l.cara((0, 0, -.9), -X, -Y, 2 * w - 3.2, 2 * h - 3.2, dict(c=(255, 255, 255), brillo=.05), gato, relieve(pincelada, -Z), None, 5)
        l.cara((0, 0, .9), X, -Y, 2 * w, 2 * h, dict(c=(214, 196, 162)), lambda a, b, P: np.where((np.abs(a) > w - 2.4) | (np.abs(b) > h - 2.4) | (np.abs(b) < 1.1), .78, 1) * (.96 + .05 * ((np.floor(a * 2) + np.floor(b * 2)) % 2)))
        l.caja((0, h + .6, .4), (2.6, 1.5, 2.3), dict(c=(112, 70, 40)), "", .12, .4)
    l.tronco((10, 13.5, -5.4), (10, 15.2, -5.4), 2, 2.2, ACERO, 8, "")
    l.poligono((10, 15, -5.4), Y, X, [(2.1 * math.cos(math.pi * (2 * i + 1) / 8), 2.1 * math.sin(math.pi * (2 * i + 1) / 8)) for i in range(8)], Z, dict(c=(52, 128, 210), brillo=.4))
    for k, c in enumerate((ROJO, AZUL, (112, 70, 40))):
        pincel(l, (4 + k * 1.4, 14.2, -5.6 - k * .7), (-9 + k * 2, 14.2, -5.2 - k * .6), .8, c)
    return l


def moneda(dibujo):
    """La que entra y cae de las tragaperras: redonda, con su canto estriado. @param dibujo la de los menús, recortada a su borde"""
    l, n, r = Liso(3, "todos"), 16, 6
    fondo = Image.new("RGBA", dibujo.size, (222, 156, 44, 255))
    fondo.alpha_composite(dibujo)
    im = np.asarray(fondo.convert("RGB").resize((72, 72)), float)
    borde = [(r * math.cos(math.pi * (2 * i + 1) / n), r * math.sin(math.pi * (2 * i + 1) / n)) for i in range(n)]

    def cara(u, v, P):
        """La copia tal cual: la sombra ya la trae."""
        return im[np.clip(((v / r + 1) * 36).astype(int), 0, 71), np.clip(((u / r + 1) * 36).astype(int), 0, 71)] / 1.42

    l.tronco((0, 0, -1.2), (0, 0, 1.2), r, r, dict(c=(222, 156, 44), brillo=.3, metal=.3), n, "", lambda vuelta, h: .8 + .4 * (np.floor(vuelta * n * 4) % 2))
    for s in (-1, 1):
        l.poligono((0, 0, 1.2 * s), (0, 0, s), X, borde, Y, dict(c=(255, 255, 255)), cara, 4)
    return l
