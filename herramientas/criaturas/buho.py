"""El búho mensajero que va posado en el hombro: cabezón, con ojos como platos, penachos y un zurrón con una carta."""

import numpy as np

from criaturas.criatura import montar
from criaturas.nube import claro, lamina, mechones, por_fuera, sin_luz, teje, unitarios
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import giro
from liso import unitario
from molde import Molde

PLUMA, ALA, CARA = (134, 92, 58), (96, 62, 42), (240, 224, 190)
CUERO = (122, 66, 36)


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def plumas(P, N):
    """Por detrás, escamas pardas de borde claro; por delante, la pechera con motas en uve; y la correa del zurrón cruzada."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    a = np.arctan2(x, -z) * 5.6
    t, q = mechones(-y + 0.3 * ruido(P, 3, 2, 4), a, 3.4, 2.6, 3, 0.5, 2.2)
    c = tonos(t, (0.0, (98, 64, 42)), (0.5, (142, 98, 62)), (0.82, (160, 114, 74)), (0.95, (200, 156, 108))) * (0.94 + 0.12 * q)[..., None]
    fila = -y / 2.2
    u = np.abs((a / 2.5 + 0.5 * (np.floor(fila) % 2)) % 1 - 0.5)
    frente = tonos(y, (-9, (236, 174, 112)), (-5, (244, 206, 152)), (2, (252, 234, 198)))
    frente = tono(frente, (150, 98, 60), 0.9 * suave(0.24, 0.14, np.abs(fila % 1 - 0.66 + 0.8 * u)) * suave(0.34, 0.26, u) * suave(0.5, -0.6, y))
    c = tono(c, frente, suave(1.04, 0.98, np.hypot(x / 4.9, (y + 4.0) / 7.2)) * (z < 0))
    d = np.abs((P - CORREA[0]) @ CORREA[1])
    correa = tono(np.broadcast_to(np.array(CUERO, float), c.shape), (206, 142, 86), suave(0.66, 0.5, d) * suave(0.30, 0.46, d))
    return tono(tono(c, (70, 45, 32), 0.7 * suave(1.25, 0.8, d)), correa, suave(0.80, 0.70, d))


#: Por dónde cruza la correa: un punto y hacia dónde mira el plano que la corta.
CORREA = np.array((0.4, -1.6, 0.0)), unitario((-0.60, 0.78, -0.10))


def cabeza_(P, N):
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    a = np.arctan2(P[..., 0], -z) * 5.6
    t, q = mechones((z + 5) * 0.55 - (y - 6) * 0.8 + 0.3 * ruido(P, 3, 2, 4), a, 2.7, 2.1, 5, 0.5, 2.0)
    c = tonos(t, (0.0, (98, 64, 42)), (0.5, (142, 98, 62)), (0.82, (162, 116, 76)), (1.0, (196, 150, 102))) * (0.94 + 0.12 * q)[..., None]
    # Los dos discos de la cara, con su cerco oscuro, y las cejas claras que salen del pico.
    r, w = np.hypot(x - 2.6, y - 5.3), np.arctan2(y - 5.3, x - 2.6)
    ceja = suave(0.95, 0.60, np.abs(x - 0.55 - 0.42 * np.maximum(y - 4.6, 0)) - 0.10 * np.maximum(y - 4.6, 0)) * suave(3.9, 4.6, y) * suave(10.2, 9.4, y)
    cara = tonos(r, (2.3, (222, 188, 138)), (2.9, CARA), (3.4, (255, 246, 222))) * (0.96 + 0.04 * np.cos(w * 20))[..., None]
    cara = sin_luz(calida(tono(cara, (255, 252, 238), ceja), N), N)
    delante = suave(-0.6, -1.4, z)
    c = tono(c, (64, 40, 30), suave(5.05, 4.65, np.hypot(r, z + 4.9) + 0.12 * np.cos(w * 13)) * delante)
    return tono(c, cara, np.maximum(suave(3.50, 3.30, r), ceja) * delante)


def calida(c, N):
    """Lo claro, con la sombra tostada en vez de gris."""
    k = np.clip((claro(N) - 0.42) / 0.46, 0, 1)[..., None]
    return np.asarray(c, float) * (np.array((0.88, 0.74, 0.55)) * (1 - k) + k)


PALETA = {
    "pluma": dict(c=(1, 1, 1), pinta=plumas, hondo=0.65, filo=0.12),
    "cabeza": dict(c=(1, 1, 1), pinta=cabeza_, hondo=0.4, filo=0.12),
    "ceja": dict(c=(1, 1, 1), pinta=lambda P, N: sin_luz(calida(np.broadcast_to(np.array((255, 246, 222), float), P.shape), N), N), hondo=0.15, filo=0.1),
}

HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, -10.0, 0)),
    "cabeza": ("cuerpo", (0, 1.8, 0.2)),
    "parpados": ("cabeza", (0, 5.6, -3.15)),
    "ala0": ("cuerpo", (5.2, 1.8, 0.4)),
    "ala1": ("cuerpo", (-5.2, 1.8, 0.4)),
}


# --- Lo que va pintado a mano -------------------------------------------------------------------------------------------------
def luce(c, N, fuerza=1.0):
    """La luz de molde.iluminar, para lo que no pasa por ella."""
    return c * (1 + fuerza * (claro(unitarios(N)) * 1.12 - 1))[..., None]


def ala(m, s):
    """El ala plegada: tres tablas largas que abrazan el costado, dobladas a la altura del codo, con las plumas recortadas abajo. Por dentro es clara."""
    codo = np.array([(4.9, -1.6, -3.9), (6.7, -1.6, -1.6), (6.9, -1.6, 2.0), (4.7, -1.6, 5.4)])
    sube, baja = np.array((-0.34, 0.94, 0.06)), np.array((-0.10, -0.94, 0.30))
    largos = np.array((4.6, 6.6, 8.2, 9.3, 8.6))  # de cada pluma grande, de delante atrás
    va = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(codo, axis=0), axis=1))))
    ancho = va[-1] / len(largos)
    lados = [unitario(np.cross(baja, b - a)) for a, b in zip(codo, codo[1:])]
    lados = [n if n[0] > 0 else -n for n in lados]
    filo = [lados[0], unitario(lados[0] + lados[1]), unitario(lados[1] + lados[2]), lados[2]]
    gira = np.array((s, 1, 1))

    def hoja(j, arriba, dentro):
        w, tope = (sube, 4.0) if arriba else (baja, 10.0)

        def sitio(P):
            """De delante atrás y de arriba abajo, a partir del codo."""
            P = P * gira
            l = (P[..., 1] + 1.6) / w[1]
            e = (P - l[..., None] * w - codo[j]) @ unitario(codo[j + 1] - codo[j])
            return va[j] + e, -l if arriba else l

        def hay(P):
            a, l = sitio(P)
            k = np.clip(np.floor(a / ancho), 0, len(largos) - 1).astype(int)
            u = (a / ancho - k - 0.5) * 2
            return (l < largos[k] - 1.3 * np.abs(u) ** 2.4) & (l > -4.0 + 2.6 * np.abs(a / va[-1] * 2 - 1) ** 3)

        def pinta(P, _):
            a, l = sitio(P)
            k = np.clip(np.floor(a / ancho), 0, len(largos) - 1).astype(int)
            u = (a / ancho - k - 0.5) * 2
            f = np.clip((a - va[j]) / (va[j + 1] - va[j]), 0, 1)[..., None]
            n = (filo[j] * (1 - f) + filo[j + 1] * f) * gira
            barra = suave(0.30, 0.42, np.abs((l / 1.9 + 0.25 * np.abs(u)) % 1 - 0.5))
            if dentro:
                c = tonos(l, (-3, (200, 166, 120)), (2.0, (180, 144, 102)), (8.0, (126, 88, 61)))
                c = tono(c, (120, 82, 56), 0.5 * barra * suave(1.0, 3.0, l))
                return luce(tono(c, (92, 60, 42), suave(0.78, 0.96, np.abs(u)) * suave(0.5, 2, l) * 0.7), n * (-1, 1, -1), 0.5)
            c = tono(np.broadcast_to(np.array(ALA, float), P.shape), (70, 44, 31), 0.75 * barra)
            c = tono(c, (160, 116, 76), suave(0.62, 0.86, u))  # el canto claro de cada pluma
            c = tono(c, (52, 32, 24), suave(-0.80, -0.96, u))
            # Las pequeñas, encima, como tejas; la última fila, una por cada pluma grande, acaba en claro.
            t, q = mechones(l + 4.4, a, 2.3, 1.9, 4, 0.5, 2.2)
            chicas = tonos(t, (0.0, (92, 60, 41)), (0.5, (132, 90, 58)), (0.8, (150, 106, 68)), (1.0, (186, 140, 94))) * (0.94 + 0.12 * q)[..., None]
            corte = 2.1 - 1.3 * np.abs(u) ** 2.2
            chicas = tono(chicas, tono(np.broadcast_to(np.array((140, 96, 62), float), P.shape), (244, 222, 180), suave(-1.05, -0.75, l - corte)), suave(-0.3, 0.1, l))
            c = tono(c, (50, 32, 24), 0.85 * suave(1.2, 0.2, l - corte))
            return luce(tono(c, chicas, suave(0.08, -0.08, l - corte)), n)

        return [x * gira for x in (codo[j], codo[j + 1], codo[j + 1] + w * tope, codo[j] + w * tope)], pinta, hay

    for dentro in (False, True):
        for j in range(3):
            for arriba in (True, False):
                e, pinta, hay = hoja(j, arriba, dentro)
                n = lados[j] * gira * (-1 if dentro else 1)
                lamina(m, [x + n * 0.12 for x in e], pinta, n, 3.1, recorta=hay)


def cola(m):
    """Cuatro plumas que asoman por detrás, en dos tablas."""
    a, b = np.array((0, -5.5, 4.4)), np.array((0, -13.2, 8.0))
    va = unitario(b - a)

    def pinta(P, _, dentro):
        x, l = P[..., 0], (P - a) @ va
        u = (np.abs(x) / 1.75 % 1 - 0.5) * 2
        c = tono(np.broadcast_to(np.array(PLUMA if not dentro else (196, 160, 114), float), P.shape), (72, 46, 32), 0.8 * suave(0.28, 0.40, np.abs((l / 2.3) % 1 - 0.5)))
        return luce(tono(c, (52, 33, 25), suave(0.8, 0.96, np.abs(u))), np.broadcast_to((0, 0.3, 0.9) if not dentro else (0, 0.2, -0.9), P.shape))

    def hay(P):
        x, l = P[..., 0], (P - a) @ va
        k = np.minimum(np.floor(np.abs(x) / 1.75), 1)
        u = (np.abs(x) / 1.75 - k - 0.5) * 2
        return l < 8.2 - 1.1 * k - 1.2 * np.abs(u) ** 2.4

    for s in (1, -1):
        e = [a, a + (s * 2.6, 0.2, -0.6), b + (s * 3.5, 0.6, -0.7), b]
        for d in (1, -1):  # separadas un pelo, para que no parpadeen
            lamina(m, [x + np.array((0, 0.02, 0.05)) * d for x in e], lambda P, N, d=d: pinta(P, N, d < 0), (0, 0.4 * d, d), recorta=hay)


def casquete(m, c, s, r, mira, ancho, alto, pinta, recorta, px=None):
    """Un trozo de bola en cuatro caras, para ojos y párpados. @param c el centro @param s a qué lado está @param mira grados que se vuelve hacia fuera @param ancho, alto lo que abarca a cada lado, en grados
    @param pinta, recorta reciben, de cada punto, de -1 a 1 lo que se va a los lados y arriba, y su sitio desde el centro"""
    c = np.array(c, float)
    a, b = np.radians(np.array((mira - ancho, mira, mira + ancho)) * s), np.radians((-alto, 0, alto))
    punto = lambda i, j: c + r * np.array((np.sin(a[i]), np.cos(a[i]) * np.sin(b[j]), -np.cos(a[i]) * np.cos(b[j])))

    def sitio(P):
        d = P - c
        return (np.arcsin(np.clip(d[..., 0] / np.linalg.norm(d, axis=-1), -1, 1)) * s - np.radians(mira)) / np.radians(ancho), np.arctan2(d[..., 1], -d[..., 2]) / np.radians(alto), d

    for i in (0, 1):
        for j in (0, 1):
            lamina(m, [punto(i, j), punto(i + 1, j), punto(i + 1, j + 1), punto(i, j + 1)], lambda P, N: pinta(*sitio(P)), punto(i, j) + punto(i + 1, j + 1) - 2 * c, px, recorta=lambda P: recorta(*sitio(P)))


#: El centro de la bola de cada ojo y los grados que mira hacia fuera.
OJO, FUERA = np.array((2.1, 5.6, -3.15)), 20


def ojo(m, s):
    """Un ojo como un plato, abombado y con más dibujo que el resto."""
    g = np.radians(FUERA)
    lado = np.array((-np.cos(g), 0, -s * np.sin(g)))  # a la derecha de quien lo mira

    def pinta(a, b, d):
        u, v = d @ lado, d[..., 1]
        r = np.hypot(u, v)
        q = tonos(r, (1.1, (255, 232, 110)), (1.6, (255, 188, 44)), (2.1, (240, 130, 22))) * (1 - 0.18 * suave(0.2, 2.2, v))[..., None]
        q = tono(q, (18, 16, 22), suave(1.42, 1.24, r))
        q = tono(q, (52, 30, 24), suave(2.16, 2.32, r))
        q = tono(q, (255, 255, 255), suave(0.66, 0.48, np.hypot(u + 0.62, v - 0.70)))
        return tono(q, (255, 244, 200), suave(0.38, 0.22, np.hypot(u - 0.66, v + 0.72)))

    casquete(m, OJO * (s, 1, 1), s, 3.9, FUERA, 43, 43, pinta, lambda a, b, d: np.hypot(d @ lado, d[..., 1]) < 2.6, 5)


def plumon(d):
    """El párpado, de plumón claro: más oscuro arriba, bajo la ceja."""
    a, l = np.degrees(np.arctan2(np.abs(d[..., 0]), -d[..., 2])) / 11, -np.degrees(np.arcsin(np.clip(d[..., 1], -1, 1))) / 13
    t, q = mechones(l, a, 1.0, 1.0, 6, 0.4, 2.2)
    return tonos(l, (-3, (176, 134, 92)), (-1, (226, 192, 146)), (1, (250, 228, 190)), (3, (238, 206, 160))) * (0.86 + 0.16 * suave(0, 0.6, t) + 0.06 * q)[..., None]


def parpado(m, s):
    """Un casquete que tapa el ojo: se hace cerrado y, al girar en x, queda escondido dentro de la cabeza. La línea de abajo son las pestañas."""
    tope = lambda u: 0.98 * np.clip(1 - np.abs(u) ** 2.2, 0, 1) ** 0.4
    casquete(m, OJO * (s, 1, 1), s, 4.12, FUERA, 46, 46, lambda u, v, d: tono(plumon(unitarios(d)), (54, 34, 28), suave(0.3, 0.16, v + tope(u)) * suave(0.25, 0.0, v)), lambda u, v, d: (v > -tope(u)) & (v < 0.98 * np.clip(1 - np.abs(u) ** 5, 0, 1) ** 0.4))


def penacho(m, s):
    """Un penacho: dos plumas, la de fuera más larga, claras por el centro y oscuras por el canto y la punta."""
    mira = unitario((s * 0.45, 0.15, -0.9))
    for raiz, punta, ancho in (((3.7, 9.0, -2.0), (6.6, 14.2, -0.4), 1.5), ((4.9, 7.9, -2.6), (9.2, 14.6, -1.0), 1.9)):
        raiz, punta = np.array(raiz) * (s, 1, 1), np.array(punta) * (s, 1, 1)
        va = unitario(punta - raiz)
        lado, largo = unitario(np.cross(va, mira)), np.linalg.norm(punta - raiz)

        def sitio(P, raiz=raiz, va=va, lado=lado, largo=largo, ancho=ancho):
            h, w = (P - raiz) @ va / largo, (P - raiz) @ lado
            return h, w / ancho, np.clip(1 - h, 0, 1) ** 0.72 * (0.62 + 0.9 * np.clip(h, 0, 1))

        def pinta(P, N, sitio=sitio, largo=largo):
            h, w, tope = sitio(P)
            delante = (N @ mira > 0).all()
            claras = tonos(h, (0.0, (176, 126, 80)), (0.45, (206, 158, 106) if delante else (150, 104, 66)), (0.8, (110, 72, 46)))
            c = tono(claras, claras * 0.70, suave(0.42, 0.58, (h * largo * 0.75 - np.abs(w) * 1.5) % 1))
            c = tono(c, (238, 206, 160), suave(0.16, 0.06, np.abs(w)) * suave(0.9, 0.6, h))
            c = tono(c, (62, 40, 30), np.maximum(suave(0.62, 0.86, np.abs(w) / np.maximum(tope, 0.01)), suave(0.72, 0.84, h)))
            return luce(c, np.broadcast_to(unitario((s * 0.3, 0.7, -0.6 if delante else 0.6)), P.shape), 0.6)

        for d in (1, -1):
            lamina(m, [x + mira * d * 0.05 for x in (raiz + lado * ancho, raiz - lado * ancho, punta - lado * ancho * 0.7, punta + lado * ancho * 0.7)], pinta, mira * d, 3.3, recorta=lambda P, sitio=sitio: np.abs(sitio(P)[1]) < sitio(P)[2])


def pico(m):
    alto, punta = np.array((0, 5.5, -5.6)), np.array((0, 1.9, -7.6))

    def pinta(P, N):
        c = tonos(P[..., 1], (1.9, (120, 74, 40)), (2.9, (222, 148, 44)), (4.6, (250, 196, 84)))
        return luce(tono(c, (255, 236, 168), suave(0.42, 0.2, np.abs(P[..., 0]) + 0.3 * np.abs(P[..., 1] - 4.2))), N, 0.8)

    for s in (1, -1):
        lamina(m, (alto, (s * 1.25, 3.7, -5.3), punta), pinta, (s, 0.3, -0.6), 5)
    lamina(m, ((1.25, 3.7, -5.3), (-1.25, 3.7, -5.3), punta), pinta, (0, -1, 0.1), 5)


def garras(m, s):
    """Tres dedos por pata, cada uno un tejadillo con la uña oscura en la punta."""
    def pinta(P, N):
        c = tonos(P[..., 2], (-6.1, (58, 40, 36)), (-5.5, (74, 50, 40)), (-5.2, (226, 150, 44)), (-3.0, (250, 190, 76)))
        return luce(c, N, 0.8)

    for k in (-1, 0, 1):
        atras, punta = np.array((s * 2.5 + k * 0.95, -9.1, -2.6)), np.array((s * 2.7 + k * 1.9, -10.6, -6.0 + 0.6 * abs(k)))
        for q in (1, -1):
            lamina(m, (atras, atras + (q * 0.8, -1.5, -0.6), punta), pinta, (q, 1.2, -0.5), 4)


def zurron(m):
    """El zurrón, pegado a la tripa por su lado de fuera, con la carta asomando."""
    n, sube = unitario((-0.56, 0.12, -0.82)), np.array((0, 1.0, 0))
    lado = unitario(np.cross(sube, n))
    sube = np.cross(n, lado)
    c = por_fuera(m, (0, -6.3, 0), n * (1, 0, 1), 0.7, {"cuerpo"})
    punto = lambda a, b, d: c + lado * a + sube * b + n * d
    W, H, D = 2.7, 2.0, 1.0

    def cuero(P, N):
        a, b = (P - c) @ lado, (P - c) @ sube
        q = np.broadcast_to(np.array(CUERO, float), P.shape) * (0.92 + 0.2 * ruido(P, 0.9, 2, 4))[..., None]
        solapa = -0.5 - 0.9 * np.sqrt(np.clip(1 - (a / W) ** 2, 0, 1))  # hasta dónde baja
        q = tono(q, (78, 40, 24), suave(0.45, 0.1, solapa - b) * (b < solapa))
        q = tono(q, (158, 92, 50), (b > solapa) * 0.75)
        q = tono(q, (222, 168, 108), suave(0.24, 0.12, np.abs(b - solapa - 0.36)))  # el pespunte
        q = tono(q, (252, 208, 96), suave(0.52, 0.4, np.maximum(np.abs(a), np.abs(b + 1.35))))  # la hebilla
        return luce(tono(q, (120, 78, 34), suave(0.3, 0.2, np.maximum(np.abs(a), np.abs(b + 1.35)))), N, 0.8)

    for e, mira in (((-1, -1, 1), (1, -1, 1), (1, 1, 1), (-1, 1, 1)), n), (((-1, -1, -1), (-1, -1, 1), (-1, 1, 1), (-1, 1, -1)), -lado), (((1, -1, -1), (1, -1, 1), (1, 1, 1), (1, 1, -1)), lado), (((-1, 1, -1), (1, 1, -1), (1, 1, 1), (-1, 1, 1)), sube), (((-1, -1, -1), (1, -1, -1), (1, -1, 1), (-1, -1, 1)), -sube):
        lamina(m, [punto(a * W, b * H, d * D) for a, b, d in e], cuero, mira, 4)

    def carta(P, N):
        a, b = (P - c) @ lado, (P - c) @ sube
        a, b = a * np.cos(0.2) + b * np.sin(0.2), b * np.cos(0.2) - a * np.sin(0.2)
        q = np.broadcast_to(np.array((250, 242, 222), float), P.shape)
        q = tono(q, (196, 176, 146), suave(0.26, 0.1, np.abs(b - 2.15 - 0.55 * np.abs(a))))  # el pico del sobre
        return luce(tono(q, (206, 44, 48), suave(0.78, 0.62, np.hypot(a, b - 2.95))), N, 0.5)

    sobre = [punto(a * np.cos(0.2) - b * np.sin(0.2), a * np.sin(0.2) + b * np.cos(0.2), 0.1) for a, b in ((-2.1, 0.5), (2.1, 0.5), (2.1, 3.9), (-2.1, 3.9))]
    lamina(m, sobre, carta, n, 4.5)
    lamina(m, [x - n * 0.1 for x in sobre], carta, -n, 4.5)


def esculpir(px=2.6):
    m = Molde(PALETA, px)
    # --- El cuerpo, como una pera, con calzones
    m.pon(m.bola((0, -4.2, 0.2), (6.3, 6.4, 5.7)), "pluma", 0, "cuerpo")
    m.pon(m.bola((0, 0.4, 0.2), (5.4, 4.2, 4.9)), "pluma", 2, "cuerpo")
    for s in (1, -1):
        m.pon(m.bola((s * 2.5, -8.4, -1.0), (2.3, 2.0, 2.7)), "pluma", 1, "cuerpo")
    # --- La cabeza, con la cara un poco hundida bajo las cejas
    m.pon(m.bola((0, 5.5, 0.0), (7.0, 5.5, 5.6)), "cabeza", 0, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 2.6, 5.3, -3.45), (3.5, 3.6, 1.9)), "cabeza", 0.8, "cabeza")
        m.pon(m.bola((s * 3.5, 8.95, -4.55), (3.2, 1.3, 2.6), giro(z=s * 3)), "ceja", 0.5, "cabeza")
    # --- Las mallas
    eje = {h: e for h, (_, e) in HUESOS.items()}
    m.pieza("cuerpo", eje["cuerpo"])
    m.funda("cuerpo", [(0, 4.6, 0.2), (0, -3, 0.2), (0, -11, 0)], 10, (0.12, 0.34, 0.58, 0.82, 0.96), puntas="b", arriba=(0, 0, -1))
    cola(m)
    for s in (1, -1):
        garras(m, s)
    zurron(m)
    m.pieza("cabeza", eje["cabeza"])
    m.funda("cabeza", [(0, 0, 0), (0, 11.2, 0)], 12, (0.04, 0.24, 0.48, 0.72, 0.94), puntas="ab", arriba=(0, 0, -1), px=2.6)
    pico(m)
    for s in (1, -1):
        ojo(m, s)
        penacho(m, s)
    m.pieza("parpados", eje["parpados"])
    for s in (1, -1):
        parpado(m, s)
    for k, s in ((0, 1), (1, -1)):
        m.pieza(f"ala{k}", eje[f"ala{k}"])
        ala(m, s)
    return m


#: Los párpados: recogidos dentro de la cabeza, entornados y cerrados.
ABRE, ENTORNA, CIERRA = ({"parpados": (g, 0, 0)} for g in (170, 50, 0))


def parpadeo(t, queda=ABRE):
    return [(t, ABRE), (t + 0.06, CIERRA, "golpe"), (t + 0.11, CIERRA), (t + 0.23, queda, "frena")]


def alas(z, y=0, x=0, otra=None):
    """Las dos alas igual de abiertas: 0, plegadas; 90, en cruz. @param otra lo que se abre la izquierda, si no es lo mismo"""
    return {"ala0": (x, y, z), "ala1": (x, -y, -(z if otra is None else otra))}


def figura(molde):
    f = montar("buho", 0.36, 0.5, 0.6, HUESOS, molde)
    f.mira("cabeza", 0.9, 30, 75)
    f.onda("cuerpo", "t", 0.007, 0.34)
    # Se echa hacia el lado contrario al que lo llevan y entreabre las alas si cae.
    f.muelle("cuerpo", "gx", 70, 7, frente=-0.9, tope=9).muelle("cuerpo", "gz", 70, 6, lado=1.6, giro=3.5, tope=12)
    f.muelle("ala0", "gz", 80, 7, sube=-2.2, tope=26).muelle("ala1", "gz", 80, 7, sube=2.2, tope=26)
    cuerpo = lambda y=0, g=(0, 0, 0), t=1.0: {"cuerpo": dict(sitio=(0, y, 0), giro=g, talla=t)}
    cabeza = lambda x=0, y=0, z=0, sube=0: {"cabeza": dict(giro=(x, y, z), sitio=(0, sube, 0))}
    quieto = {**cuerpo(), **cabeza(), **alas(0), **ABRE}

    # Mira de golpe a un lado y al otro, ladea la cabeza y se ahueca como una bola.
    f.marcha("reposo", 6.5, rumbo="quieto", claves=teje([
        (0, quieto), (0.80, {**cabeza(), **cuerpo()}), (0.94, cabeza(3, 62, -5), "rebota"), *parpadeo(0.78), (1.0, cuerpo(0, (0, 4, 1.5))), (1.75, cabeza(5, 66, -6)),
        (1.92, cabeza(2, -58, 4), "rebota"), *parpadeo(1.74), (2.0, cuerpo(0, (0, -4, -1.5))), (2.75, cabeza(0, -63, 6)),
        (2.92, cabeza(4, -6, 0), "rebota"), (3.0, cuerpo()), (3.14, cabeza(4, -6, 0)), (3.34, cabeza(2, -10, 30), "rebota"), (4.05, cabeza(3, -8, 32)), (4.24, cabeza(0, 0, 0), "rebota"), *parpadeo(4.05),
        (4.42, {**cuerpo(), **alas(0), **ABRE}), (4.66, {**cuerpo(0.2, (0, 0, 0), 1.085), **cabeza(-7, 0, 0, -0.9), **alas(15, 0, 0), **CIERRA}, "frena"),
        *[(4.72 + 0.055 * i, {**cuerpo(0.2, (0, 6.5 * (-1) ** i, 0), 1.085 - 0.004 * i), **cabeza(-7, -9 * (-1) ** i, 0, -0.9), **alas(15 + 7 * (-1) ** i, 0, 0, 15 - 7 * (-1) ** i)}) for i in range(8)],
        (5.24, {**cuerpo(0.2, (0, 0, 0), 1.05), **cabeza(-5, 0, 0, -0.7), **alas(9), **CIERRA}), (5.48, {**ENTORNA}), (5.8, {**cuerpo(), **cabeza(2), **alas(0), **ABRE}), (6.5, quieto)], 6.5))

    # Cuando quien lo lleva corre: se bambolea de una pata a otra con las alas un poco abiertas y la cabeza quieta.
    p = lambda s, y, a: {**cuerpo(y, (-5, 3 * s, 7 * s)), **cabeza(5, -3 * s, -6.5 * s, -0.5 * y), **alas(a + 5 * s, 16, 0, a - 5 * s)}
    f.marcha("paso", 110, 4.3, claves=[(0, {**p(1, -0.5, 24), **ABRE}), (0.25, p(0, 0.7, 34)), (0.5, p(-1, -0.5, 24)), (0.75, p(0, 0.7, 34)), (1, p(1, -0.5, 24))])

    # Aletea para no caerse: tres golpes de ala por vuelta.
    golpe = lambda t, y: [(t, {**alas(118, -14, 8), **cuerpo(0.2, (-3, 0, 2.5 * y))}), (t + 0.17, {**alas(28, 16, -6), **cuerpo(2.6, (-9, 0, -2.5 * y))}, "golpe"), (t + 0.22, {**alas(22, 12, -4)}, "frena")]
    f.gesto("aletea", teje([(0, {**ABRE, **cabeza(-9)}), *golpe(0, 1), *golpe(0.36, -1), *golpe(0.72, 1), (1.08, {**golpe(0, 1)[0][1], **ABRE, **cabeza(-9)}), (0.3, cabeza(-13, 14, 5)), (0.75, cabeza(-12, -14, -5))]), bucle=True, entra=0.08, ondas=0, mirada=0.3)

    # Ulula: coge aire, un «uh» corto y otro largo, con el pecho hinchado y los ojos cerrados.
    f.gesto("ulula", teje([
        (0, quieto), (0.26, {**cuerpo(0.5, (6, 0, 0), 1.05), **cabeza(10, 0, 0, 0.5), **ENTORNA, **alas(6)}, "frena"),
        (0.38, {**cuerpo(-0.5, (-9, 0, 0), 1.0), **cabeza(-13, 0, 0, -0.7), **CIERRA, **alas(13)}, "golpe"), (0.50, {**cuerpo(-0.3, (-7, 0, 0), 1.0), **cabeza(-9, 0, 0, -0.4)}),
        (0.70, {**cuerpo(0.6, (7, 0, 0), 1.075), **cabeza(12, 0, 0, 0.6), **CIERRA, **alas(8)}, "frena"),
        (0.84, {**cuerpo(-0.7, (-12, 0, 0), 1.03), **cabeza(-15, 0, 0, -0.9), **CIERRA, **alas(20)}, "golpe"),
        *[(0.90 + 0.06 * i, {**cabeza(-15 + 1.5 * (-1) ** i, 0, 1.6 * (-1) ** i, -0.9)}) for i in range(6)], (1.22, {**cuerpo(-0.6, (-10, 0, 0), 0.985), **alas(15), **CIERRA}),
        (1.42, {**cuerpo(0.2, (2, 0, 0)), **cabeza(4), **alas(0), **ABRE}, "rebota"), *parpadeo(1.5), (1.8, quieto)]), marcas={"uh": 0.38, "uuh": 0.84}, entra=0.12, ondas=0.3, mirada=0.4)
    return f
