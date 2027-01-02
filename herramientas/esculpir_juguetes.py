#!/usr/bin/env python3
"""Los juguetes nuevos del bazar: su escultura. Los baratos («para todos») y los caros («de lujo»).

Mismas normas que generar_armas.py: de pie, la cara hacia z negativa y, en la foto, x positiva queda a la izquierda.
"""
import numpy as np

import escultor
from escultor import Escultura, giro
from generar_armas import ACERO, ACERO2, CARA, DADO, M, MAD, ORO, ORO2, xyz
from liso import Liso, Mixta, mirando, unitario

# --- Ayudas --------------------------------------------------------------------------------------------------------

LETRAS = {
    "P": ("1111 ", "1   1", "1   1", "1111 ", "1    ", "1    ", "1    "),
    "R": ("1111 ", "1   1", "1   1", "1111 ", "1 1  ", "1  1 ", "1   1"),
    "T": ("11111", "  1  ", "  1  ", "  1  ", "  1  ", "  1  ", "  1  "),
    "U": ("1   1", "1   1", "1   1", "1   1", "1   1", "1   1", " 111 "),
    "M": ("1   1", "11 11", "1 1 1", "1 1 1", "1   1", "1   1", "1   1"),
    "2": (" 111 ", "1   1", "    1", "   1 ", "  1  ", " 1   ", "11111"),
    "!": ("11", "11", "11", "11", "11", "  ", "11"),
    "¡": ("11", "  ", "11", "11", "11", "11", "11"),
}

def rotulo(u, v, texto, alto, ancho=None):
    """Distancia (negativa por dentro) a un rótulo de letras gruesas centrado en 0, con u hacia la derecha de quien mira y v hacia arriba."""
    p = alto / 7
    n = sum(len(LETRAS[c][0]) + 1 for c in texto) - 1
    k = p if ancho is None else ancho / n
    i = np.floor(u / k + n / 2).astype(int)
    j = np.floor(3.5 - v / p).astype(int)
    mapa = np.zeros((7, n), bool)
    x = 0
    for c in texto:
        for f, fila in enumerate(LETRAS[c]):
            for q, t in enumerate(fila):
                mapa[f, x + q] = t == "1"
        x += len(LETRAS[c][0]) + 1
    dentro = (i >= 0) & (i < n) & (j >= 0) & (j < 7)
    return np.where(dentro & mapa[np.clip(j, 0, 6), np.clip(i, 0, n - 1)], -1.0, 1.0)

def tri(e, a, b, c, g=0.45):
    """Una lámina triangular de grosor 2g."""
    a, b, c = (np.array(v, float) for v in (a, b, c))
    n = np.cross(b - a, c - a); n /= np.linalg.norm(n)
    p = e.p
    d = np.abs((p - a.astype(np.float32)) @ n.astype(np.float32)) - g
    for u, v, w in ((a, b, c), (b, c, a), (c, a, b)):
        m = np.cross(v - u, n); m /= np.linalg.norm(m)
        if m @ (w - u) > 0:
            m = -m
        d = np.maximum(d, (p - u.astype(np.float32)) @ m.astype(np.float32))
    return d

def torno(e, perfil, c=(0, 0, 0), g=None):
    """Una pieza de torno: perfil es una lista de (altura, radio)."""
    q = e._local(c, g)
    h, r = zip(*perfil)
    R = np.interp(q[..., 1], h, r)
    return np.maximum((np.hypot(q[..., 0], q[..., 2]) - R) * .72, np.maximum(h[0] - q[..., 1], q[..., 1] - h[-1]))

def lunares(paso, r, claro=1.35):
    return lambda x, y, z, g: np.where(np.hypot((x + y) % paso - paso / 2, (x - y) % paso - paso / 2) < r, claro, 1.)

MADERA = M((196, 138, 82), .3, dibujo=lambda x, y, z, g: np.where((y + .5 * np.sin(x * 1.4 + z)) % 1.9 < .4, .86, 1.))

# --- Para todos ----------------------------------------------------------------------------------------------------

def avion():
    """Avión de papel hecho con un examen suspendido: cuatro hojas dobladas."""
    l = Liso(3); morro, cola = -16, 14
    papel, sombra = M((232, 231, 224), .06, metal=0), M((186, 192, 204), .06)

    def examen(u, v, P):
        """Los renglones, el margen, la nota y el revés doblado sobre el morro."""
        x, z = P[..., 0], P[..., 2]; q = np.ones((*x.shape, 3)) * papel["c"]
        q[np.abs(z % 3 - 1.5) < .2] = (150, 186, 228); q[np.abs(x + 8.7) < .2] = (230, 104, 116)
        doblez = z + .6 + .55 * np.abs(x); q[doblez < 0] = (208, 211, 216); q[np.abs(doblez) < .22] = (150, 158, 176)
        r = np.hypot(x - 5.2, z - 9); q[r < 4.0] = papel["c"]; q[np.abs(r - 3.9) < .34] = (206, 14, 34)
        q[rotulo(x - 5.2, 9 - z, "2", 4.6, 3.3) < 0] = (206, 14, 34)
        return q

    for q in (-1, 1):
        ala = escultor.giro(z=9 * q); fuera, arriba = ala @ (q, 0, 0), ala @ (0, 1, 0)
        puntos = [(0, morro), (0, cola), (11.6, cola)]
        l.poligono((.45 * q, 1.2, 0), arriba, fuera, puntos, (0, 0, 1), papel, examen)
        l.poligono((.45 * q, 1.2, 0), -arriba, fuera, puntos, (0, 0, 1), sombra)
        # El pliegue de debajo, por donde se sujeta.
        baja = unitario((-.45 * q, -7.4, 0)); mira = np.cross(baja, (0, 0, 1)) * q
        for s in (1, -1):
            l.poligono((.45 * q, 1.2, 0), mira * s, baja, [(0, morro), (0, cola), (7.4, cola - 1.5)], (0, 0, 1), papel if s * mira[0] * q > 0 else sombra)
    return l, None

def cojin():
    """Cojín de goma con boquilla: el de toda la vida."""
    e = Escultura(((-14, -16, -6), (14, 15, 6)), DADO); x, y, z = xyz(e)
    r = np.hypot(x, y - 2)
    # Dos caras hinchadas y una costura alrededor.
    e.pon(e.bola((0, 2, 0), (11.4, 11.0, 4.6)), "goma")
    e.pon(np.maximum(np.abs(r - 11.3) - 1.0, np.abs(z) - .8), "borde", .5)
    # Cuello y boquilla, que se abre como una trompeta.
    e.pon(e.hueso((0, -7.4, 0), (0, -11.6, 0), 2.7, 1.6), "goma", 1.6)
    q = np.hypot(x, z * 1.5); h = np.clip((-11 - y) / 4, 0, 1)
    e.pon(np.maximum((q - (1.5 + 2.6 * h)) * .8, np.maximum(y + 11, -15.2 - y)), "borde"); e.quita(np.maximum(q - (.4 + 2.2 * h), y + 12.4))
    for k in (-1, 0, 1): e.pon(e.tubo([(k * 1.5, -7.0, -2.3), (k * 1.0, -10.2, -1.6)], [.45, .3]), "borde")
    frente = np.maximum(e.d, z)
    a = np.arctan2(y - 2.2, x)
    # Un estallido de tebeo con el ruido que hace.
    e.tinta(np.maximum(np.hypot(x * .78, (y - 2.2) * 1.2) - (7.2 + 1.2 * np.sign(np.sin(a * 12)) * np.abs(np.sin(a * 12)) ** .7), frente), "tinta")
    e.tinta(np.maximum(np.hypot(x * .78, (y - 2.2) * 1.2) - (6.3 + 1.1 * np.sign(np.sin(a * 12)) * np.abs(np.sin(a * 12)) ** .7), frente), "estallido")
    e.tinta(np.maximum(rotulo(-x, y - 2.2, "PRRT", 5.2, 11.5), frente), "tinta")
    return e, dict(goma=M((232, 72, 108), .7, fino=16), borde=M((178, 34, 78), .5), estallido=M((255, 222, 84), .3), tinta=M((74, 14, 44), .2))

def caja_sorpresa(abierta=True):
    """Caja con manivela: al abrirse sale un guante de boxeo."""
    lila, cian, rojo = (82, 44, 146), (40, 178, 178), M((214, 30, 40), .75, fino=14)

    def rombos(u, v, P):
        """Los paños de los lados, a rombos."""
        w = P[..., 1] + 9; lado = np.where(np.abs(P[..., 0]) > 7.2, P[..., 2], P[..., 0])
        return np.where(((np.floor((lado + w) / 3.7) + np.floor((lado - w) / 3.7)) % 2 == 0)[..., None], cian, lila)

    def tapa(u, v, P):
        """El tablero de la tapa: marco dorado y un rombo."""
        borde, r = np.maximum(np.abs(u), np.abs(v)), np.abs(u) + np.abs(v)
        return np.where((borde > 6.3)[..., None], ORO["c"], np.where((np.abs(r - 4.6) < .6)[..., None], ORO["c"], np.where((r < 4.6)[..., None], cian, lila)))

    def caja(l):
        pano, dentro = M((255, 255, 255), .35, pinta=rombos, px=3), M((46, 24, 84), .1)
        l.caja((0, -9, 0), (7.3, 5.4, 7.3), pano, "ab"); l.caja((0, -15, 0), (7.9, .85, 7.9), ORO)
        for a in (-1, 1):
            for b in (-1, 1): l.caja((a * 7.3, -8.9, b * 7.3), (.75, 5.3, .75), ORO, "ab")
        # La boca: cuatro listones y, si está abierta, el interior.
        if abierta:
            for a in (-1, 1): l.caja((0, -2.9, a * 6.95), (7.9, .85, .95), ORO); l.caja((a * 6.95, -2.9, 0), (.95, .85, 6), ORO, "ns")
            for a in (-1, 1): l.cara((a * 6, -7.4, 0), *mirando((-a, 0, 0)), 12, 7.4, dentro); l.cara((0, -7.4, a * 6), *mirando((0, 0, -a)), 12, 7.4, dentro)
            l.cara((0, -10.9, 0), *mirando((0, 1, 0)), 12, 12, dentro)
            # La tapa, abierta hacia atrás.
            with l.en((0, 4, 9.6), giro(x=-28)): l.caja((0, 0, 0), (7.9, 7.1, 1), ORO, pinta={"n": tapa, "s": tapa}, px=2.5)
        else:
            l.caja((0, -2.9, 0), (7.9, .85, 7.9), ORO, "ab"); l.caja((0, -1.1, 0), (7.9, .95, 7.9), ORO, pinta={"a": tapa}, px=2.5)
        # Manivela.
        l.tronco((-10.6, -9, 0), (-7.5, -9, 0), .8, .8, ORO, 6, "a"); l.tronco((-10, -9.5, .3), (-10, -4.6, -2.6), .7, .7, ORO, 6); l.tronco((-12.6, -5, -2.4), (-9.4, -5, -2.4), 1.15, 1.15, rojo, 8)

    if not abierta:
        l = Liso(2); caja(l)
        return l, None
    e = Escultura(((-9, -3, -12), (9, 19, 2)), DADO); x, y, z = xyz(e)
    e.pon(e.disco((0, 6.9, -2.8), 3.7, 1.7, .5, giro(x=-14)), "puno"); e.pon(e.aro((0, 8.2, -3.1), 3.5, .5, giro(x=-14)), "costura")
    e.pon(e.bola((.2, 12.9, -4.2), (5.2, 4.9, 4.7)), "rojo", .8); e.pon(e.bola((-.2, 12.0, -6.6), (4.4, 3.4, 2.6)), "rojo", 1.0)
    e.pon(e.tubo([(4.0, 9.4, -4.6), (5.8, 11.4, -6.0), (4.6, 14.0, -7.0)], [1.9, 1.95, 1.6]), "rojo", .35)
    e.tinta(np.maximum(np.abs(np.hypot(x - 5.0, (y - 11.6)) - 2.55) - .3, np.maximum(np.maximum(e.d, z + 5.2), 3.0 - x)), "costura")
    e.tinta(np.maximum(np.hypot((x + 2.0) * .8, (y - 15.4) * 1.35) - 1.15, np.maximum(e.d, z + 4)), "brillo")

    def resto(l):
        caja(l)
        # Muelle, inclinado hacia quien mira.
        t = np.linspace(0, 1, 30); an = t * 2 * np.pi * 3.6
        l.tubo(np.stack((3.0 * np.cos(an), -10.4 + 16.4 * t, .8 - 3.4 * t ** 2 + 3.0 * np.sin(an)), -1), .55, ACERO, 4, "")
    return Mixta(e, resto), dict(rojo=rojo, puno=M((250, 246, 238), .3), costura=M((140, 12, 26), .2), brillo=M((255, 178, 172), .3))

def tarta():
    """Tarta de nata para la cara de alguien."""
    e = Escultura(((-13, -8, -13), (13, 12, 13)), DADO); x, y, z = xyz(e); r = np.hypot(x, z); a = np.arctan2(z, x)
    # Molde de aluminio rizado y masa.
    e.pon(np.maximum((r - (8.8 + .34 * (y + 7) + .28 * np.sin(a * 30))) * .8, np.maximum(-7 - y, y + 1.8)), "molde")
    e.pon(e.aro((0, -1.7, 0), 11.2, 1.0), "masa"); e.tinta(np.maximum(np.where(np.sin(a * 22) > .1, -1., 1.), np.maximum(e.d, 9.8 - r)), "masa2") ; e.tinta(np.maximum(e.d, np.maximum(y + 2.6, 0 * y)), "molde")
    # Nata: un copete en espiral y rosetones alrededor.
    e.pon(e.bola((0, -2.0, 0), (10, 3.6, 10)), "nata")
    for k in range(9):
        t = k * 2 * np.pi / 9 + .35; p = np.array((np.cos(t) * 8.2, 0, np.sin(t) * 8.2))
        e.pon(e.bola(p + (0, -.2, 0), (2.5, 1.9, 2.5)), "nata", .25); e.pon(e.bola(p + (0, 1.4, 0), (1.7, 1.4, 1.7)), "nata", .2); e.pon(e.hueso(tuple(p + (0, 2.2, 0)), tuple(p * .97 + (0, 4.0, 0)), .95, .15), "nata", .2)
    n = 60; s = np.linspace(0, 1, n); an = s * 2 * np.pi * 3.1
    e.pon(e.tubo([(np.cos(q) * 5.0 * (1 - .93 * w), 1.4 + 6.2 * w, np.sin(q) * 5.0 * (1 - .93 * w)) for q, w in zip(an, s)], list(2.05 - .95 * s)), "nata", .3)
    surco = np.sin(a * 5 + y * 1.6); e.tinta(np.maximum(np.where((r > 6.4) & (np.sin((a - .35) * 9 + np.pi) > .93), -1., 1.), np.maximum(e.d, .6 - y)), "sombra")
    # Guinda y fideos de colores.
    e.pon(e.bola((0, 8.9, 0), (1.95, 1.85, 1.95)), "guinda"); e.pon(e.tubo([(0, 10.2, 0), (.5, 11.2, .1), (1.5, 11.9, .3)], [.35, .32, .3]), "rabo")
    az = np.random.default_rng(3)
    for k in range(17):
        t, d = az.random() * 6.28, 4.6 + az.random() * 4.4; p = np.array((np.cos(t) * d, 0, np.sin(t) * d)); v = az.normal(size=3) * (1, .1, 1); v /= np.linalg.norm(v)
        i = tuple(np.clip(((p - e.a) / DADO).astype(int), 0, np.array(e.n) - 1)); col = np.flatnonzero(e.d[i[0], :, i[2]] < 0)
        if len(col): h = e.a[1] + (col[-1] + 1.0) * DADO; e.pon(e.hueso(tuple(p + (0, h, 0) - v * .8), tuple(p + (0, h, 0) + v * .8), .4), ("f1", "f2", "f3")[k % 3])
    return e, dict(molde=ACERO, masa=M((214, 150, 78), .2), masa2=M((176, 110, 52), .15), nata=M((206, 200, 192), .16, hueco=1.25), sombra=M((196, 184, 176), .1), guinda=M((206, 16, 38), .8), rabo=M((96, 122, 44), .1), f1=M((244, 72, 132), .2), f2=M((52, 178, 232), .2), f3=M((250, 190, 40), .2))

def cometa():
    """Cometa con boca de tiburón, como el morro de un avión de combate."""
    e = Escultura(((-15, -22, -4), (15, 21, 4)), DADO); x, y, z = xyz(e)
    # Rombo un poco abombado: arriba 20, abajo -10, puntas a los lados en y=8.
    cy = 8.0; sube = np.where(y > cy, (20 - y) / 12, (y + 10) / 18); lado = np.abs(x) / 12.8 - sube
    f = 1.4 - 1.4 * (np.abs(x) / 12.8) ** 2
    tela = np.maximum(lado * 7.0, np.abs(z + f * .9) - .5); e.pon(tela, "tela")
    e.tinta(np.maximum(cy + 1.8 + .055 * x * x - y, e.d), "lomo")
    borde = np.maximum(-lado * 7.0 - .95, e.d); e.tinta(borde, "ribete")
    e.pon(e.hueso((0, 20.4, .4), (0, -10.4, .4), .5), "cana"); e.pon(e.tubo([(-13, cy, .9), (0, cy, .5), (13, cy, .9)], [.45] * 3), "cana")
    frente = np.maximum(e.d, z + .2)
    for q in (-1, 1):  # Ojos con el ceño fruncido.
        o = np.hypot((x - q * 4.4) / 2.5, (y - 9.4) / 2.2) - 1
        o = np.maximum(o, (y - 9.9 - .5 * (np.abs(x) - 4.4)) * .6)
        e.tinta(np.maximum(o, frente), "blanco"); e.tinta(np.maximum(np.maximum(np.hypot(x - q * 3.9, y - 9.0) - 1.1, o), frente), "negro")
        e.tinta(np.maximum(np.maximum(np.abs(y - 10.3 - .5 * (np.abs(x) - 4.4)) - .5, np.abs(np.abs(x) - 4.4) - 3.1), frente), "negro")
    # Boca abierta, con dos filas de dientes.
    m = np.hypot(x / 8.0, (y - 6.6) / 8.6); boca = np.maximum(m - 1, y - 5.6 + .035 * x * x)
    boca = np.maximum(boca, -lado * -1 * 7 + 1.7)
    e.tinta(np.maximum(boca, frente), "boca")
    arriba = (5.6 - .035 * x * x) - y; e.tinta(np.maximum(np.maximum(arriba - 2.7 * (1 - np.abs((x / 2.5) % 1 - .5) * 2), boca), frente), "blanco")
    abajo = (1 - m) * 8; e.tinta(np.maximum(np.maximum(abajo - 2.3 * (1 - np.abs(((x + 1.25) / 2.5) % 1 - .5) * 2), np.maximum(boca, y - 2.6)), frente), "blanco")
    # Cola con lazos.
    p = [(0, -10.4, .4), (1.8, -13, .4), (-.6, -16, .4), (-3.4, -18.4, .4), (-1.6, -21, .4)]; e.pon(e.tubo([tuple(v) for v in escultor.curva(p, 16)], [.36] * 16), "cana")
    for (a, b), c, t in (((1.7, -13.0), "lazo1", 24), ((-1.2, -16.6), "lazo2", -30), ((-2.6, -20.0), "lazo1", 30)):
        for q in (-1, 1): e.pon(e.bola((a + q * 1.9 * np.cos(np.radians(t)), b + q * 1.9 * np.sin(np.radians(t)), .2), (1.75, 1.05, .6), giro(z=t + q * 14)), c)
        e.pon(e.bola((a, b, -.1), (.75, .75, .7)), "ribete")
    return e, dict(tela=M((230, 58, 44), .22, dibujo=lambda x, y, z, g: np.stack((np.clip(250 - (8 - y) * 1.2, 200, 255), np.clip(62 + (8 - y) * 6.4, 40, 190), 0 * y + 40), -1)), lomo=M((34, 66, 134), .25), ribete=M((255, 214, 92), .25), cana=M((116, 78, 46), .15), blanco=M((252, 250, 242), .2), negro=M((22, 20, 32), .3), boca=M((104, 12, 30), .1), lazo1=M((52, 196, 206), .25), lazo2=M((255, 214, 92), .25))

def balon():
    """Balón de playa hinchable, de gajos."""
    e = Escultura(((-15, -15, -15), (15, 15, 15)), DADO); g = giro(z=-24, x=26); q = e._local((0, 0, 0), g)
    e.pon(e.bola((0, 0, 0), (9.4, 9.4, 9.4)), "g0"); a = np.arctan2(q[..., 0], -q[..., 2]) + np.pi / 6; r = np.hypot(q[..., 0], q[..., 2])
    for k in range(6): e.tinta(np.maximum(np.where(np.floor(a / (np.pi / 3)) % 6 == k, -1., 1.), e.d), f"g{k}")
    u = np.abs(((a / (np.pi / 3)) % 1) - .5); e.tinta(np.maximum(.5 - .22 / np.maximum(r, .5) - u, e.d), "costura")
    for s in (-1, 1): e.tinta(np.maximum(e.d, np.maximum(r - 2.5, -s * q[..., 1])), "tapon"); e.tinta(np.maximum(e.d, np.maximum(np.abs(r - 2.5) - .25, -s * q[..., 1])), "costura")
    v = tuple(np.array((0, 9.5, 0)) @ g.T); e.pon(e.disco(v, 1.15, .7, .2, g), "valvula")
    b = M((252, 250, 246), .5, fino=14)
    return e, dict(g0=M((236, 44, 54), .55, fino=14), g1=b, g2=M((255, 200, 40), .55, fino=14), g3=b, g4=M((24, 116, 222), .55, fino=14), g5=b, tapon=M((250, 248, 244), .5), costura=M((206, 206, 216), .3), valvula=M((232, 236, 244), .4))


def doblado(p, cuanto, hacia=0):
    """De qué punto de la figura recta viene cada uno de la doblada: se curva entera, como una ballesta. @param cuanto en radianes por punto @param hacia qué lado, en grados: 0, su izquierda; 90, hacia atrás"""
    c, s, y0 = np.cos(np.radians(hacia)), np.sin(np.radians(hacia)), -3.0
    u, w, r = p[..., 0] * c + p[..., 2] * s, p[..., 2] * c - p[..., 0] * s, 1 / cuanto
    a = np.arctan2(p[..., 1] - y0, (r - u) * np.sign(r)); d = r - np.sign(r) * np.hypot(p[..., 1] - y0, r - u)
    return np.stack((d * c - w * s, y0 + a * abs(r), d * s + w * c), -1).astype(np.float32)


def pollo(aprieta=0., dobla=0., vacio=0.):
    """El pollo de goma. @param aprieta de 0 a 1, lo que se le estruja la barriga: se hincha por los dos lados y se le salen los ojos @param dobla hacia qué lado y cuánto, al pegar con él @param vacio de 0 a 1, sin aire: chafado y con la cabeza colgando"""
    e = Escultura(((-14, -19, -11), (14, 20, 11)), DADO); recto, a, v = e.p, aprieta, vacio
    if dobla: e.p = doblado(e.p, .055 * dobla, 12)
    L = lambda p, q: tuple(np.array(p, float) * (1 - a) + np.array(q, float) * a)
    x, y, z = (e.p[..., k] for k in range(3))
    # La barriga: al estrujarla, la cintura se estrecha y el aire se va a los dos lados.
    e.pon(e.bola((0, -3.6, 0), (4.3 - 1.7 * a + .5 * v, 6.2 + .5 * a, 3.8 - 1.5 * a - 2.0 * v)), "goma")
    if a: e.pon(e.bola((0, -8.0 - .6 * a, 0), (2 + 2.9 * a, 1.5 + 1.7 * a, 2 + 2.4 * a)), "goma", 1.2); e.pon(e.bola((0, 1.4 + .6 * a, 0), (2 + 2.3 * a, 1.5 + 1.3 * a, 2 + 1.7 * a)), "goma", 1.2)
    # El cuello y la cabeza. Sin aire, la cabeza cae por delante.
    if v: cuello, h, g = [(0, 0, 0), (.2, 5.0, -.4), (.5, 8.0, -3.0), (.8, 7.0, -6.0)], np.array((1.0, 4.6, -7.2)), giro(x=-78, z=8)
    else: cuello, h, g = [(0, 0, 0), (-.5 * (1 - a), 4, 0), (.4 * (1 - a), 7.6 + .8 * a, 0), (0, 11 + 1.6 * a, -.2)], np.array((0, 12 + 1.7 * a, -.4)), np.eye(3)
    H = lambda p: tuple(h + g @ (np.array(p, float) - (0, 12, -.4)))
    k = 1 + .2 * a - .08 * v
    e.pon(e.tubo(cuello, [2.7 + .5 * a - .7 * v, 1.9 + .5 * a - .4 * v, 1.8 + .5 * a - .5 * v, 2.1 + .4 * a - .5 * v]), "goma", .8); e.pon(e.bola(tuple(h), (2.7 * k, 2.6 * k, 2.6 * k), g), "goma", .5)
    for i, (yy, r) in enumerate(((13.9, 1.2), (15.2, 1.35), (14.6, 1.15))): e.pon(e.bola(H((0, yy + .9 * a - .5 * v, (-2.0 + i * 1.7) * (1 + .25 * a))), (.75, r * (1 + .2 * a), 1.05), g), "cresta", .2)
    # El pico: se abre del todo para gritar.
    e.pon(e.hueso(H((0, 12.0 + .2 * a, -2.6)), H(L((0, 11.5, -5.6), (0, 13.1, -6.6))), 1.15 + .15 * a, .35), "pico"); e.pon(e.hueso(H((0, 10.9 - .2 * a, -2.4)), H(L((0, 10.1, -4.6), (0, 7.6, -5.4))), .8 + .3 * a, .3 + .15 * a), "pico" if a > .3 else "boca")
    if a > .3: e.pon(e.bola(H((0, 11.0, -2.9)), (1.25, 1.5 * a, .9), g), "boca"); e.pon(e.hueso(H((0, 10.3, -3.0)), H((0, 9.0 - .2 * a, -5.3)), .62, .5), "lengua")
    if v: e.pon(e.hueso(H((.3, 11.0, -3.0)), H((1.1, 9.0, -5.0)), .6, .5), "lengua")
    e.pon(e.bola(H((0, 9.2 - 1.5 * a, -2.7)), (.7, 1.3, .6), g), "cresta")
    for s in (-1, 1):
        # Los ojos: saltones al apretarlo, y a medio cerrar cuando no le queda aire.
        o = 1 + .75 * a
        e.pon(e.bola(H((s * (1.75 + .75 * a), 12.9 + .5 * a, -1.9 - .5 * a)), (1.05 * o, 1.15 * o, .9 * o), g), "blanco"); e.pon(e.bola(H((s * (1.9 + 1.0 * a), 12.8 + .4 * a, -2.75 - 1.4 * a)), (.5 + .12 * a, .55 + .12 * a, .4 + .1 * a), g), "negro")
        if v: e.pon(e.bola(H((s * 1.8, 13.5, -2.0)), (1.2, .85, 1.05), g), "goma")
        # Las alas suben y las patas se abren.
        e.pon(e.tubo([L((s * 3.6, .2, 0), (s * 3.9, 2.4, 0)), L((s * 6.2, -2.4, -.2), (s * 8.0, 4.6, -.3)), L((s * 6.6, -6, -.4), (s * 11.0, 7.8, -.6))], [1.5 - .4 * v, 1.25 - .4 * v, .5]), "goma", .5)
        t = np.array(L((s * 2.3, -14.4, 0), (s * 5.0, -14.6, -.4)))
        e.pon(e.hueso((s * (1.9 + .6 * a), -8.4 - .8 * a, 0), tuple(t), 1.25 - .3 * v, .75), "goma", .5); e.pon(e.aro(tuple(t + (-s * .1 * (1 + 4 * a), 2.0, 0)), .85, .35), "pico")
        for q in (-1, 0, 1): e.pon(e.hueso(tuple(t + (0, -.2, 0)), tuple(t + (q * (1.7 + .9 * a), -2.0 + .5 * a * abs(q), -1.9 - .4 * a)), .6, .35), "pico")
    for p, q in ((-1.6, -2.4), (1.4, -4.6), (-.6, -6.6), (2.2, -1.4), (-2.4, -5)): e.tinta(np.maximum(np.hypot(x - p * (1 - .4 * a), y - q) - .42, np.maximum(z, e.d)), "poro")
    e.p = recto
    return e, dict(goma=M((255, 206, 84), .55), cresta=M((228, 48, 52), .5), pico=M((255, 132, 40), .45), boca=M((150, 26, 36), .2), lengua=M((244, 112, 126), .4), blanco=M((250, 250, 246), .5), negro=M((24, 22, 30), .6), poro=M((226, 160, 52), .2))


# --- De lujo -------------------------------------------------------------------------------------------------------

def platillo(dado=DADO):
    """Platillo volante descapotable, con su marciano al volante."""
    e = Escultura(((-19, -9, -19), (19, 17, 19)), dado); x, y, z = xyz(e); r = np.hypot(x, z); a = np.arctan2(z, x)
    e.pon(torno(e, [(-4.4, 5.4), (-3.2, 8.4), (-1.4, 12.6), (-.2, 14.6), (.8, 14.6), (1.8, 12.4), (3.2, 9.0), (4.4, 7.4), (5.2, 6.8)]), "chapa")
    e.tinta(np.maximum(np.maximum(1.5 - y, np.abs(((a / (np.pi / 4)) % 1) - .5) - .16), np.maximum(e.d, 7.7 - r)), "crema")
    e.pon(e.aro((0, .3, 0), 14.5, .95), "cromo")
    for k in range(14):
        t = (k + .5) * 2 * np.pi / 14; e.pon(e.bola((np.cos(t) * 11.7, -2.0, np.sin(t) * 11.7), (1.25, 1.15, 1.25)), ("luz1", "luz2")[k % 2])
    e.pon(e.disco((0, -5.0, 0), 5.6, .9, .3), "cromo"); e.pon(e.disco((0, -5.9, 0), 4.4, .7, .2), "motor")
    # Cabina abierta, tapizada en rojo, con parabrisas.
    e.quita(e.bola((0, 6.2, 0), (5.7, 4.6, 5.7))); e.tinta(np.maximum(e.d, np.maximum(r - 6.2, 2 * 0 - y)), "cuero"); e.pon(e.aro((0, 5.2, 0), 6.5, .75), "cuero")
    e.pon(e.tubo([(-6.2, 5.4, -2.6), (-5.0, 8.6, -5.2), (0, 9.2, -7.4), (5.0, 8.6, -5.2), (6.2, 5.4, -2.6)], [.42] * 5), "cromo"); e.pon(e.hueso((0, 5.4, -6.4), (0, 9.2, -7.4), .3), "cromo")
    # Alerones con sus pilotos.
    for q in (-1, 1):
        f = np.maximum(np.abs(x - q * 7.6) - .75, np.maximum(np.maximum(5.6 - z, z - 15.0), np.maximum(-y, y - (1.8 + .52 * (z - 5.6))))); e.pon(f, "chapa")
        e.pon(e.hueso((q * 7.6, 1.8, 5.2), (q * 7.6, 6.9, 14.6), .55), "cromo"); e.pon(e.hueso((q * 7.6, 4.8, 14.6), (q * 7.6, 4.8, 16.0), 1.25, .8), "piloto")
    # El marciano, con gafas de sol y el codo por fuera.
    e.pon(e.hueso((0, 2.6, 1.0), (0, 6.4, .8), 2.4, 1.3), "traje"); e.pon(e.bola((0, 11.0, .3), (4.1, 3.9, 3.7)), "piel"); e.pon(e.bola((0, 8.8, -.3), (2.3, 2.2, 2.3)), "piel", 1.2)
    for q in (-1, 1): e.pon(e.bola((q * 1.95, 10.9, -2.9), (1.9, 1.35, 1.1), giro(z=q * 12)), "gafas"); e.pon(e.hueso((q * 3.4, 11.2, -2.4), (q * 4.0, 11.2, .4), .4), "gafas"); e.pon(e.tubo([(q * 1.4, 14.4, .4), (q * 2.3, 16.0, .4)], [.4, .35]), "piel"); e.pon(e.bola((q * 2.4, 16.1, .4), .8), "luz1")
    e.pon(e.hueso((-1, 11.2, -3.6), (1, 11.2, -3.6), .4), "gafas"); e.tinta(np.maximum(np.maximum(np.abs(x - y * .8 + 8.2) - .45, np.abs(y - 11.1) - 1.1), np.maximum(e.d, z + 3.1)), "reflejo"); e.tinta(np.maximum(np.maximum(np.abs(x - y * .8 + 4.3) - .45, np.abs(y - 11.1) - 1.1), np.maximum(e.d, z + 3.1)), "reflejo")
    e.tinta(np.maximum(np.maximum(np.abs(y - 8.6 - .22 * x) - .3, np.abs(x + .3) - 1.3), np.maximum(e.d, z)), "boca")
    e.pon(e.tubo([(2.2, 6.0, .4), (5.4, 6.8, .6), (7.4, 5.8, .2), (8.2, 4.4, -.4)], [.95, .85, .8, .75]), "piel"); e.pon(e.tubo([(-2.2, 6.0, .4), (-3.4, 6.0, -1.8), (-1.6, 6.4, -3.6)], [.95, .8, .75]), "piel")
    e.pon(e.aro((0, 6.3, -3.8), 1.9, .4, giro(x=62)), "gafas")
    return e, dict(chapa=M((26, 156, 164), .75, metal=.25, fino=16), crema=M((222, 212, 188), .4), cromo=M((150, 162, 184), .8, metal=.7), luz1=M((255, 214, 92), 0, luz=True), luz2=M((255, 112, 166), 0, luz=True), motor=M((150, 246, 255), 0, luz=True), cuero=M((190, 34, 46), .3), piloto=M((255, 70, 60), 0, luz=True), traje=M((238, 238, 244), .3), piel=M((136, 206, 88), .35), gafas=M((22, 22, 32), .7), reflejo=M((176, 190, 226), .2), boca=M((52, 92, 34), .1))

def bola_disco(dado=DADO, sola=False):
    """Bola de espejos con cadena."""
    e = Escultura(((-14, -14, -14), (14, 19, 14)), dado); x, y, z = xyz(e); R = 9.5
    e.pon(e.bola((0, -2, 0), (R,) * 3), "espejo")
    az = np.random.default_rng(11); tono = az.random((64, 128)); tinte = az.random((64, 128))
    def espejos(x, y, z, g):
        y = y + 2; la = np.arcsin(np.clip(y / R, -1, 1)); paso = 1.75 / R; f = np.floor(la / paso + .5).astype(int)
        n = np.maximum(np.round(2 * np.pi * np.cos(f * paso) / paso), 3); lo = (np.arctan2(z, x) / (2 * np.pi)) % 1 * n; c = lo.astype(int)
        t = tono[f + 32, c % 128]; k = tinte[f + 32, c % 128]
        luz = .22 + .5 * t + .5 * (t > .84)
        base = np.where((k < .13)[:, None], (255, 120, 196), np.where((k < .26)[:, None], (110, 214, 255), np.where((k < .34)[:, None], (255, 214, 110), (206, 214, 232))))
        junta = (np.abs((la / paso + .5) % 1 - .5) > .40) | (np.abs(lo % 1 - .5) > .5 - .10 * n / n.max() * 1.0)
        return base * (luz * np.where(junta, .5, 1.))[:, None]
    if not sola:
        e.pon(e.disco((0, 7.6, 0), 2.6, .9, .3), "oro"); e.pon(e.disco((0, 8.8, 0), 1.6, .7, .3), "oro"); e.pon(e.aro((0, 10.6, 0), 1.35, .45, CARA), "cromo")
        for k in range(3):
            g = giro(y=90 * ((k + 1) % 2)); q = e._local((0, 12.7 + k * 2.1, 0), g); e.pon(np.hypot(np.hypot(np.maximum(np.abs(q[..., 1]) - .7, 0), q[..., 0]) - .8, q[..., 2]) - .38, "cromo")
    # Destellos de cuatro puntas.
    for a, b, l in ((3.6, 3.2, 3.4), (-4.6, -4.4, 2.6)):
        c = -np.sqrt(max(R * R - a * a - b * b, 1)) - .5; u, v = np.abs(x - a), np.abs(y + 2 - b)
        e.pon(np.maximum(np.minimum(u * 3.4 + v, u + v * 3.4) - l, np.abs(z - c) - .45), "destello")
    return e, dict(espejo=dict(c=(255, 255, 255), brillo=.5, fino=14, dibujo=espejos), oro=ORO, cromo=M((206, 214, 228), .8, metal=.6), destello=M((255, 255, 250), 0, luz=True))

class Sitio:
    """Para montar una cabeza en cualquier postura: puntos y giros respecto a ella."""
    def __init__(self, c, g, k=1.0):
        self.c, self.g, self.k = np.array(c, float), g, k
    def __call__(self, *p): return tuple(self.c + self.g @ np.array(p, float) * self.k)
    def r(self, *r): return tuple(v * self.k for v in r)

TROZOS_DRAGON = ("melena", "cabeza", "mandibula", *(f"{p}{q}" for p in ("oreja", "bigote") for q in (1, -1)))

def cabeza_dragon(e, s, que=TROZOS_DRAGON):
    """Cabeza de dragón de fiesta: mira hacia -z de su sitio. @param que los trozos que se esculpen"""
    k, g, va = s.k, s.g, lambda t: t in que
    # Melena de pelo blanco, detrás.
    for t in np.arange(-150, 151, 30) if va("melena") else ():
        u = np.radians(t); p = np.array((np.sin(u) * 4.6, np.cos(u) * 4.4 + .4, 2.6)); e.pon(e.hueso(s(*(p * (.7, .7, 1))), s(p[0] * 1.5, p[1] * 1.45, 5.6), 1.7 * k, .5 * k), "pelo", .3 * k)
    if va("cabeza"):
        e.pon(e.bola(s(0, .8, 0), s.r(4.5, 4.2, 4.6), g), "rojo"); e.pon(e.bola(s(0, .4, -5.0), s.r(3.5, 2.2, 3.8), g), "rojo", 1.2 * k)
        e.pon(e.bola(s(0, 1.6, -8.0), s.r(2.7, 1.5, 1.5), g), "rojo", .5 * k)
    for q in (-1, 1):
        if va("cabeza"):
            e.pon(e.bola(s(q * 1.5, 2.2, -8.9), s.r(1.0, .85, .7), g), "oro"); e.pon(e.bola(s(q * 1.5, 2.2, -9.5), s.r(.45, .4, .35), g), "negro")
            # Ojos saltones, con ceja dorada.
            e.pon(e.bola(s(q * 2.6, 4.0, -2.8), s.r(1.9, 1.9, 1.6), g), "blanco"); e.pon(e.bola(s(q * 2.8, 3.9, -4.3), s.r(.95, 1.0, .5), g), "negro")
            e.pon(e.tubo([s(q * .9, 5.0, -4.2), s(q * 2.8, 6.4, -3.6), s(q * 5.0, 5.8, -1.8)], [.6 * k, .85 * k, .3 * k]), "oro")
            # Cuernos y orejas.
            e.pon(e.tubo([s(q * 1.8, 4.6, 1.2), s(q * 3.0, 8.0, 3.0), s(q * 3.0, 10.6, 6.0), s(q * 4.6, 12.0, 8.2)], [1.15 * k, .95 * k, .65 * k, .2 * k]), "oro")
        if va(f"oreja{q}"): e.pon(e.bola(s(q * 5.4, 1.8, 1.6), s.r(2.4, 1.1, .8), g @ giro(z=q * 32)), "verde")
        # Bigotes y mejillas.
        if va(f"bigote{q}"): e.pon(e.tubo([s(q * 2.6, .8, -7.6), s(q * 5.4, 0, -8.6), s(q * 7.0, 2.2, -8.0), s(q * 8.6, 2.0, -6.8)], [.42 * k, .4 * k, .32 * k, .15 * k]), "oro")
        if va("cabeza"):
            e.pon(e.bola(s(q * 3.5, -.4, -1.6), s.r(1.4, 1.5, 1.8), g), "verde")
            for n, zz in enumerate((-8.4, -6.6, -4.8, -3.0)): e.pon(e.hueso(s(q * (2.3 + .22 * n), -.6, zz), s(q * (2.3 + .22 * n), -2.4 - (n == 0) * .9, zz), .55 * k, .12 * k), "blanco")
    # Mandíbula abierta, lengua y barba.
    m = g @ giro(x=22)
    if va("mandibula"): e.pon(e.bola(s(0, -4.0, -3.6), s.r(2.9, 1.2, 4.4), m), "rojo"); e.pon(e.bola(s(0, -3.2, -4.0), s.r(2.2, .9, 3.7), m), "boca")
    if va("cabeza"): e.pon(e.bola(s(0, -1.4, -3.4), s.r(2.6, 1.0, 3.8), g), "boca")
    if va("mandibula"):
        e.pon(e.tubo([s(0, -2.8, -3.6), s(0, -3.6, -6.8), s(0, -3.2, -9.2)], [.95 * k, .9 * k, .4 * k]), "lengua")
        for t in (-1, 0, 1): e.pon(e.hueso(s(t * 1.3, -5.6, -6.0 + abs(t)), s(t * 2.0, -8.6 + abs(t), -6.6), .9 * k, .15 * k), "pelo")
        for q in (-1, 1): e.pon(e.hueso(s(q * 1.9, -4.6, -7.0), s(q * 2.0, -2.8, -7.3), .5 * k, .12 * k), "blanco")
    if va("cabeza"): e.pon(e.bola(s(0, 5.0, -2.6), s.r(1.0, 1.0, .9), g), "gema")

PAPEL_DRAGON = dict(rojo=M((214, 34, 38), .4), oro=M((250, 190, 54), .55, metal=.3), verde=M((20, 160, 142), .4), blanco=M((250, 248, 238), .4), negro=M((22, 16, 22), .5), pelo=M((236, 230, 220), .1), boca=M((112, 10, 26), .1), lengua=M((244, 92, 112), .4), gema=M((120, 240, 255), 0, luz=True), panza=M((255, 222, 150), .3), palo=ORO2)

def cuerpo_dragon(e, c, grueso):
    d, cual = c.distancia(e, 6); largo = c.largo[cual]; e.pon(d, "rojo")
    v = e.p - c.p[cual].astype(np.float32); abajo = np.einsum("...k,...k", v, c.b[cual].astype(np.float32)); lado = np.einsum("...k,...k", v, c.l[cual].astype(np.float32))
    e.tinta(np.maximum(e.d, np.where(((largo / grueso + .28 * np.abs(((lado / grueso * 2.2) % 1) - .5)) % .62) < .15, -1., 1.)), "oro")
    e.tinta(np.maximum(e.d, .58 * c.r[cual] - abajo), "panza")
    n = int(c.largo[-1] / (grueso * .9))
    for i in range(1, n):
        p, r, t, b, l = c.en(i * grueso * .9); q = p - b * r * .85; e.pon(e.hueso(tuple(q), tuple(q - b * grueso * .95 - t * grueso * .5), grueso * .42, .12), "verde")

def dragon(dado=DADO):
    """Dragón de papel de desfile, sobre dos varas."""
    e = Escultura(((-19, -20, -11), (19, 17, 12)), dado)
    c = escultor.Cuerda([(-17.4, 10.0, 1), (-15, 5.0, 1.2), (-10.6, 1.6, 1), (-6.6, 5.4, .4), (-2.4, 8.4, 0), (1.8, 4.4, .2), (5.0, .6, .6), (9.0, 1.8, .6), (11.6, 5.2, .2)], [.5, 1.7, 2.5, 2.8, 2.9, 2.9, 3.0, 3.0, 3.0])
    cuerpo_dragon(e, c, 2.8)
    for k in range(3): e.pon(e.hueso((-17.2, 9.4, 1), (-18 + k * 1.6, 13.6 - abs(k - 1) * .8, .4 + (k - 1) * 1.4), .8, .1), "verde")
    cabeza_dragon(e, Sitio((12.0, 7.4, -1.4), giro(y=-42, z=0), .98))
    for x0, y0 in ((8.4, 0), (-10.4, 0)): e.pon(e.hueso((x0, y0, .8), (x0, -19, .8), .62), "palo"); e.pon(e.bola((x0, -19.2, .8), .95), "oro"); e.pon(e.aro((x0, y0 - 3.0, .8), .8, .4), "oro")
    return e, PAPEL_DRAGON

#: Por dónde se mueve el disfraz. Las púas van con lo que tienen debajo.
TROZOS_DINO = ("cuerpo", "cabeza", "mandibula", "brazo1", "brazo-1", "pata1", "pata-1", "cola0", "cola1")

def dinosaurio(dado=DADO, puesto=False, que=TROZOS_DINO):
    """Disfraz hinchable de tiranosaurio. puesto: con las botas de quien lo lleva. @param que los trozos que se esculpen"""
    e = Escultura(((-14, -22, -17), (14, 25, 20)), dado); x, y, z = xyz(e); va = lambda t: t in que
    # Tripa, cuello, cabeza y cola: todo a gajos hinchados.
    if va("cuerpo"): e.pon(e.bola((0, -5.4, 0), (9.4, 10.6, 8.6)), "piel"); e.pon(e.hueso((0, 2, -.6), (0, 13, -2.0), 6.6, 5.2), "piel", 3)
    for t, l, r in (("cola0", [(0, -7.5, 5), (0, -9.4, 11)], [6.4, 4.4]), ("cola1", [(0, -9.4, 11), (0, -7.4, 16), (0, -3.6, 18.6)], [4.4, 2.6, .7])):
        if va(t) and not ("cola0" in que and "cola1" in que): e.pon(e.tubo(l, r), "piel", 2)
    if va("cola0") and va("cola1"): e.pon(e.tubo([(0, -7.5, 5), (0, -9.4, 11), (0, -7.4, 16), (0, -3.6, 18.6)], [6.4, 4.4, 2.6, .7]), "piel", 2)
    if va("cabeza"): e.pon(e.bola((0, 16.6, -4.2), (6.2, 5.6, 7.2)), "piel", 2); e.pon(e.bola((0, 16.4, -10.2), (4.9, 3.1, 5.0)), "piel", 1.5)
    # Quijada caída, boca y dientes.
    m = giro(x=16)
    if va("mandibula"): e.pon(e.bola((0, 11.4, -9.2), (4.2, 1.6, 5.4), m), "piel", .3); e.pon(e.bola((0, 12.6, -9.0), (3.6, 1.3, 5.0), m), "boca")
    if va("cabeza"): e.pon(e.bola((0, 13.9, -9.0), (4.1, 1.0, 5.2)), "boca")
    for q in (-1, 1):
        for k in range(5 * va("cabeza")): t = k / 4; e.pon(e.hueso((q * (2.0 + 2.3 * t), 14.3, -14.2 + 6.6 * t), (q * (2.0 + 2.3 * t), 12.5, -14.0 + 6.6 * t), .75, .12), "diente")
        for k in range(3 * va("mandibula")): t = k / 2; e.pon(e.hueso((q * (1.4 + 2.0 * t), 11.2 + .9 * t, -13.4 + 5.2 * t), (q * (1.4 + 2.0 * t), 13.0 + .6 * t, -13.4 + 5.2 * t), .65, .12), "diente")
        # Ojos pequeños, con el ceño, y narices.
        if va("cabeza"):
            e.pon(e.bola((q * 5.0, 18.6, -6.2), (1.4, 1.7, 1.7)), "blanco"); e.pon(e.bola((q * 5.9, 18.5, -7.0), (.7, 1.0, .95)), "negro"); e.pon(e.hueso((q * 4.6, 20.4, -8.4), (q * 5.4, 20.9, -4.4), .95), "raya")
            e.pon(e.bola((q * 1.9, 18.3, -14.0), (.65, .6, .6)), "negro")
        # Bracitos ridículos.
        if va(f"brazo{q}"):
            e.pon(e.tubo([(q * 6.6, 3.6, -4.0), (q * 7.4, 1.6, -7.4), (q * 6.2, 2.4, -10.0)], [1.7, 1.45, 1.1]), "piel", .6)
            for w in (-1, 1): e.pon(e.hueso((q * 6.2 + w * .7, 2.4, -10.2), (q * 6.2 + w * 1.0, 1.2, -12.0), .55, .2), "diente")
        # Patas.
        if not va(f"pata{q}"): continue
        e.pon(e.hueso((q * 5.0, -11, -.6), (q * 4.6, -18.2, -.4), 4.4, 2.9), "piel", 1.5)
        if puesto:
            e.pon(e.bloque((q * 4.0, -20.4, -.8), (1.9, 1.6, 2.4), .3), "bota")
        else:
            e.pon(e.bola((q * 4.7, -20.0, -2.0), (3.0, 1.9, 4.0)), "piel", .8)
            for w in (-1, 0, 1): e.pon(e.hueso((q * 4.7 + w * 1.7, -20.4, -5.0), (q * 4.7 + w * 1.9, -20.9, -7.0), .8, .25), "diente")
    d = e.d
    # Barriga clara a gajos, rayas en el lomo, costuras y púas.
    e.tinta(np.maximum(np.maximum(np.hypot(x / 6.4, (y + 5.0) / 11.0) - 1, z + 2.5), d), "tripa"); e.tinta(np.maximum(np.maximum(np.maximum(np.hypot(x / 6.4, (y + 5.0) / 11.0) - 1, z + 2.5), np.abs((y + .06 * x * x) % 3.4 - 1.7) - .28), d), "costura")
    lomo = np.maximum(d, np.maximum(-1.0 - z + .35 * np.abs(x), -12 - y)); e.tinta(np.maximum(lomo, np.abs(((y - .55 * z) % 6.2) - 3.1) - 1.0 + .10 * np.abs(x)), "raya")
    for t, yy, zz, r in (("cabeza", 21.6, .6, 1.6), ("cabeza", 17.0, 3.0, 1.9), ("cuerpo", 11.6, 3.8, 2.1), ("cuerpo", 5.6, 6.0, 2.3), ("cuerpo", 0.0, 8.4, 2.3), ("cola0", -4.4, 11.4, 1.9), ("cola1", -4.6, 15.2, 1.4)):
        if va(t): e.pon(e.hueso((0, yy, zz), (0, yy + 1.7 * (r / 2), zz + 1.9 * (r / 2) + .6), r * .8, .2), "pua")
    # Ventanilla del cuello: por ahí ve quien lo lleva. Y el ventilador que lo infla.
    v = np.maximum(np.maximum(np.abs(x) - 3.5, np.abs(y - 6.4) - 2.2), z); e.tinta(np.maximum(np.maximum(np.abs(x) - 4.2, np.abs(y - 6.4) - 2.9), np.maximum(z, d)), "costura"); e.tinta(np.maximum(v, d), "negro")
    for q in (-1, 1): e.tinta(np.maximum(np.maximum(np.abs(x - q * 1.7) - .85, np.abs(y - 6.8) - .55), np.maximum(z, d)), "blanco"); e.tinta(np.maximum(np.maximum(np.abs(x - q * 1.35) - .4, np.abs(y - 6.8) - .55), np.maximum(z, d)), "ojo")
    if va("cuerpo"): e.pon(e.disco((-8.9, -6.6, 1.0), 2.2, .9, .3, giro(z=90)), "negro"); e.pon(e.aro((-9.7, -6.6, 1.0), 1.7, .4, giro(z=90)), "gris")
    return e, dict(piel=M((58, 158, 84), .5, fino=12), tripa=M((240, 214, 128), .4), costura=M((186, 146, 70), .1), raya=M((24, 96, 68), .4), pua=M((246, 128, 42), .4), boca=M((132, 20, 40), .2), diente=M((252, 248, 232), .4), blanco=M((250, 250, 246), .4), negro=M((24, 26, 34), .3), ojo=M((52, 108, 190), .1), gris=M((130, 138, 152), .4, metal=.4), bota=M((84, 58, 44), .2))

#: Por dónde se dobla un caballo: las patas, de la cadera (a) a la rodilla y de ahí (b) al casco.
TROZOS_CABALLO = ("cuerpo", "cuello", "cabeza", "cola0", "cola1", *(f"{p}{q}{t}" for p in ("mano", "pie") for q in (1, -1) for t in "ab"))

def caballito(e, c, ang, sube, m, silla, barra=True, que=TROZOS_CABALLO):
    """Un caballo de tiovivo, que mira en el sentido de la vuelta. @param que los trozos que se esculpen"""
    s = Sitio((c[0], c[1] + sube, c[2]), giro(y=ang))
    if "cuerpo" in que: e.pon(e.bola(s(0, 0, 0), (1.35, 1.5, 2.9), s.g), m)
    if "cuello" in que: e.pon(e.hueso(s(0, .8, -2.0), s(0, 3.6, -3.2), 1.15, .85), m, .4)
    if "cabeza" in que: e.pon(e.hueso(s(0, 3.7, -3.1), s(0, 2.8, -5.2), .95, .6), m, .2)
    for q in (-1, 1):
        for n, l, r in (("mano", [(-.8, -1.9), (-1.6, -3.6), (-3.0, -3.2)], [.6, .5, .42]), ("pie", [(-.8, 1.9), (-2.4, 2.6), (-3.2, 4.0)], [.65, .5, .42])):
            for t, k in (("a", 0), ("b", 1)):
                if f"{n}{q}{t}" in que: e.pon(e.hueso(s(q * .8, *l[k]), s(q * .8, *l[k + 1]), r[k], r[k + 1]), m)
        if "cabeza" in que: e.pon(e.hueso(s(q * .5, 4.3, -2.8), s(q * .6, 5.2, -2.6), .35, .12), m)
    if "cuello" in que:
        for k in range(4): e.pon(e.bola(s(0, 4.2 - k * .95, -2.3 + k * .42), (.5, .8, .8), s.g), silla)
    if "cola0" in que: e.pon(e.hueso(s(0, .6, 2.6), s(0, .8, 4.2), .6, .75), silla)
    if "cola1" in que: e.pon(e.hueso(s(0, .8, 4.2), s(0, -1.2, 5.0), .75, .25), silla)
    if "cuerpo" in que: e.pon(e.bola(s(0, 1.1, .2), (1.45, .7, 1.4), s.g), silla); e.pon(e.aro(s(0, 0, .2), 1.45, .3, s.g @ giro(x=90)), "oro")
    if barra: e.pon(e.hilo((c[0], -11, c[2]), (c[0], 6.4, c[2]), .55), "oro")

CABALLOS = (("blanco", "azul"), ("negro", "fuego"), ("castano", "verde"), ("blanco", "rosa"))

def tiovivo(dado=DADO, solo=False):
    """Tiovivo de feria antigua con cuatro caballos. @param solo sin ellos, que en el mundo suben y bajan aparte"""
    e = Escultura(((-18, -18, -18), (18, 23, 18)), dado); x, y, z = xyz(e); r = np.hypot(x, z); a = np.arctan2(z, x)
    gajo = lambda n: np.abs(((a / (2 * np.pi / n)) % 1) - .5) * 2
    e.pon(e.disco((0, -15.6, 0), 15.6, 1.4, .3), "rojo"); e.pon(e.aro((0, -14.2, 0), 15.3, .6), "oro"); e.pon(e.disco((0, -13.2, 0), 14.2, 1.2, .3), "madera"); e.pon(e.aro((0, -16.6, 0), 15.6, .55), "oro")
    for k in range(20): t = k * np.pi / 10; e.pon(e.bola((np.cos(t) * 15.6, -15.3, np.sin(t) * 15.6), .7), "luz")
    # Columna de espejos.
    e.pon(e.disco((0, -2, 0), 3.3, 11, .2), "crema"); e.tinta(np.maximum(np.maximum(.38 - gajo(8) * 1.0 + .0, np.abs(y + 2) - 7.4), np.maximum(e.d, 2.6 - r)), "espejo")
    for yy in (-11.2, -2.4, 6.4): e.pon(e.aro((0, yy, 0), 3.4, .65), "oro")
    # Toldo a rayas, con faldón ondulado, bombillas y bandera.
    h = np.clip((y - 8.0) / 9.2, 0, 1); techo = 16.0 * (1 - h) ** .86 + .9
    e.pon(np.maximum((r - techo) * .6, np.maximum(8.0 - y, y - 17.2)), "rojo")
    onda = 5.6 + 1.5 * np.abs(np.cos(a * 8)) ** .7; e.pon(np.maximum(np.abs(r - 16.1) - .75, np.maximum(5.6 + (1 - np.abs(np.cos(a * 8)) ** .6) * 1.6 - y, y - 9.2)), "rojo")
    e.tinta(np.maximum(np.maximum(np.where((a / (np.pi / 8) + .5) % 2 < 1, -1., 1.), 5.0 - y), np.maximum(e.d, 2.6 - r)), "crema")
    e.pon(e.aro((0, 9.3, 0), 16.2, .62), "oro")
    for k in range(16): t = (k + .5) * np.pi / 8; e.pon(e.bola((np.cos(t) * 16.9, 9.3, np.sin(t) * 16.9), .75), "luz")
    e.pon(e.bola((0, 17.6, 0), 1.5), "oro"); e.pon(e.hueso((0, 18, 0), (0, 22, 0), .4), "oro"); e.pon(np.maximum(np.maximum(np.abs(z) - .4, np.abs(y - 20.9 + .12 * x) - 1.1 + .16 * -x), np.maximum(x, -5.0 - x)), "azul")
    for k, (m, s) in enumerate(CABALLOS):
        if solo:
            t = np.radians(-90 + 90 * k); e.pon(e.hilo((np.cos(t) * 10.2, -12, np.sin(t) * 10.2), (np.cos(t) * 10.2, 8.4, np.sin(t) * 10.2), .6), "oro")
            continue
        t = np.radians(-68 + 90 * k); caballito(e, (np.cos(t) * 10.2, -5.0, np.sin(t) * 10.2), -np.degrees(t) + 0, (1.6, -1.2, 1.2, -.6)[k], m, s)
    return e, dict(TIOVIVO)

TIOVIVO = dict(rojo=M((206, 36, 54), .4), crema=M((250, 238, 210), .3), oro=ORO, madera=M((176, 116, 68), .3, dibujo=lambda x, y, z, g: np.where(np.hypot(x, z) % 2.4 < .4, .8, 1.)), espejo=M((168, 222, 244), .8, fino=8), luz=M((255, 226, 130), 0, luz=True), azul=M((44, 104, 206), .4), blanco=M((236, 232, 226), .4), negro=M((52, 46, 60), .6), castano=M((168, 92, 46), .4), fuego=M((236, 60, 48), .4), verde=M((36, 160, 110), .4), rosa=M((240, 110, 168), .4))

def detonador(dado=DADO, abajo=False):
    """Detonador de dinamitero, conectado a los fuegos artificiales. @param abajo con la palanca bajada"""
    h = 5.2 if abajo else 14.4
    e = Escultura(((-14, -16, -11), (14, 18, 11)), dado); x, y, z = xyz(e)
    e.pon(e.bloque((0, -7, 0), (8.6, 7.6, 6.6), .3), "madera")
    e.tinta(np.maximum(np.abs((y + 7) % 5.0 - 2.5) * -1 + 2.25, np.maximum(e.d, 0 * y - 9)), "junta")
    for yy in (-13.6, -.4): e.pon(np.maximum(e.bloque((0, yy, 0), (9.0, 1.0, 7.0), .2), -e.bloque((0, yy, 0), (7.4, 3, 5.4))), "hierro")
    for q in (-1, 1):
        for w in (-1, 1):
            e.pon(e.bloque((q * 8.4, -7, w * 6.4), (.8, 7.4, .8), .2), "hierro")
            for yy in (-13.6, -.4): e.pon(e.bola((q * 8.0, yy, w * 7.1), .55), "remache"); e.pon(e.bola((q * 9.1, yy, w * 5.6), .55), "remache")
    e.pon(e.bloque((0, -.2, 0), (7.6, .8, 5.6)), "madera2")
    # Placa de aviso.
    e.pon(e.bloque((0, -7, -6.7), (6.6, 4.6, .4), .1), "amarillo"); f = np.maximum(e.d, np.maximum(z + 6.6, np.maximum(np.abs(x) - 6.6, np.abs(y + 7) - 4.6)))
    e.tinta(np.maximum(np.maximum(np.where((x + y) % 2.8 < 1.4, -1., 1.), 3.3 - np.abs(y + 7)), f), "negro")
    e.tinta(np.maximum(rotulo(-x, y + 7.0, "¡PUM!", 5.25, 11.5), f), "rojo")
    # Émbolo, con su mango en T.
    e.pon(e.disco((0, 1.2, 0), 2.4, .9, .3), "hierro"); e.pon(e.hueso((0, 0, 0), (0, h - .4, 0), .95), "acero"); e.pon(e.hueso((-7.6, h, 0), (7.6, h, 0), 1.55), "rojo"); e.pon(e.bola((0, h, 0), 2.1), "hierro")
    for q in (-1, 1): e.pon(e.bola((q * 8.2, h, 0), (1.0, 1.8, 1.8)), "hierro")
    # Bornes y cables.
    for q, c in ((-1, "cable1"), (1, "cable2")):
        e.pon(e.disco((q * 5.4, 1.2, -2.4), 1.1, .9, .2), "oro"); e.pon(e.bola((q * 5.4, 2.6, -2.4), .95), "oro")
    e.pon(e.tubo([(5.4, 2.0, -2.4), (8.6, 4.4, -3.8), (11.4, .4, -5.0), (11.0, -6.4, -6.0), (12.2, -13.0, -7.4), (9.4, -14.8, -9.4)], [.55] * 6), "cable2")
    e.pon(e.tubo([(-5.4, 2.0, -2.4), (-8.4, 4.8, -3.0), (-11.6, 1.4, -3.4), (-11.4, -6.0, -3.6), (-12.4, -12.6, -5.6), (-10.0, -14.8, -8.8)], [.55] * 6), "cable1")
    return e, dict(madera=M((162, 104, 58), .25, dibujo=lambda x, y, z, g: np.where((y * .9 + .7 * np.sin(x * .7 + z * .5)) % 1.7 < .36, .84, 1.)), madera2=M((112, 68, 40), .2), junta=M((84, 50, 32), .1), hierro=M((66, 72, 88), .45, metal=.45), remache=M((186, 194, 208), .6, metal=.4), acero=ACERO, amarillo=M((250, 200, 48), .3), negro=M((26, 24, 30), .2), rojo=M((214, 32, 38), .5), oro=ORO, cable1=M((214, 44, 48), .3), cable2=M((38, 120, 208), .3))

# --- Lo que solo se ve fuera de la mano ------------------------------------------------------------------------------

def caballo(k, que=TROZOS_CABALLO):
    """Uno de los cuatro del tiovivo, con ojos y riendas: aquí se ve de cerca."""
    e = Escultura(((-3, -5, -7), (3, 7, 7)), .25); caballito(e, (0, 0, 0), 0, 0, *CABALLOS[k], barra=False, que=que)
    for q in (-1, 1):
        if "cabeza" in que: e.pon(e.bola((q * .78, 3.75, -3.9), (.22, .3, .3)), "ojo")
        if "cuello" in que: e.pon(e.tubo([(q * .8, 3.0, -4.6), (q * 1.1, 2.6, -3.2), (q * 1.2, 2.2, -1.4)], [.17] * 3), "oro")
        for n, y, z in (("mano", -3.1, -3.2), ("pie", -3.3, 4.1)):
            if f"{n}{q}b" in que: e.pon(e.bola((q * .8, y, z), (.55, .4, .6)), "oro")
    return e, dict(TIOVIVO, ojo=M((20, 18, 26), .8))

def carrete():
    """El carrete del hilo: lo que queda en la mano mientras la cometa vuela."""
    e = Escultura(((-10, -5, -5), (10, 5, 5)), DADO); g = giro(z=90)
    e.pon(e.hueso((-8.6, 0, 0), (8.6, 0, 0), 1.35), "madera")
    for q in (-1, 1): e.pon(e.disco((q * 4.2, 0, 0), 4.2, .6, .2, g), "rojo"); e.pon(e.bola((q * 8.8, 0, 0), 1.7), "rojo")
    x, y, z = xyz(e); e.pon(e.disco((0, 0, 0), 3.3, 3.8, .3, g), "hilo"); e.tinta(np.maximum(e.d, np.maximum(np.abs(x) - 3.6, np.abs(x % 1.0 - .5) - .2)), "hilo2")
    return e, dict(madera=MADERA, rojo=M((206, 44, 48), .4), hilo=M((250, 226, 150), .15), hilo2=M((214, 180, 98), .1))

def nata():
    """Lo que queda en la cara de quien recibe la tarta. El centro es el de la cabeza, que mide 8."""
    e = Escultura(((-8, -10, -10), (8, 8, 2)), DADO); az = np.random.default_rng(5)
    e.pon(e.bola((0, .2, -4.7), (4.7, 4.5, 1.7)), "nata")
    for k in range(11):
        t = k * 2 * np.pi / 11 + .2; d = 4.3 + az.random() * 1.1; e.pon(e.bola((np.cos(t) * d, .2 + np.sin(t) * d, -4.7), (1.5 + az.random() * .7, 1.4 + az.random() * .6, 1.2)), "nata", .5)
    for a, b in ((-2.8, -7.4), (.6, -8.6), (3.0, -6.6)): e.pon(e.hueso((a, -3, -5.2), (a + .2, b, -5.0), 1.05, .8), "nata", .5)
    e.pon(e.bola((-1.0, 1.4, -6.3), (2.4, 2.0, 1.2)), "nata", .4); e.pon(e.bola((1.6, -1.2, -6.1), (1.9, 1.6, 1.0)), "nata", .4)
    e.pon(e.bola((1.9, 2.4, -6.9), 1.35), "guinda"); e.pon(e.tubo([(2.1, 3.5, -6.9), (2.6, 4.6, -7.0)], [.3, .28]), "rabo")
    for k in range(9):
        a, b = az.uniform(-3.6, 3.6), az.uniform(-3, 3); v = az.normal(size=2); v /= np.linalg.norm(v); e.pon(e.hueso((a - v[0] * .7, b - v[1] * .7, -6.7), (a + v[0] * .7, b + v[1] * .7, -6.7), .35), ("f1", "f2", "f3")[k % 3])
    return e, dict(nata=M((226, 220, 212), .16, hueco=1.1), guinda=M((206, 16, 38), .8), rabo=M((96, 122, 44), .1), f1=M((244, 72, 132), .2), f2=M((52, 178, 232), .2), f3=M((250, 190, 40), .2))

#: El dragón que vuela va por piezas, cada una con el morro hacia -z: el servidor las lleva una detrás de otra (JuguetesGrandes.java).
def dragon_cabeza(que=TROZOS_DRAGON):
    e = Escultura(((-13, -12, -14), (13, 17, 12)), DADO); cabeza_dragon(e, Sitio((0, 0, 0), giro(), 1.15), que)
    return e, PAPEL_DRAGON

def piel_dragon(u, v, P):
    """Escamas rojas con el borde dorado, montadas unas sobre otras hacia la cola, y la panza a franjas."""
    x, y, z = (P[..., k] for k in range(3)); w = np.arctan2(x, y - .02 * np.clip(z, 0, 12) ** 2) * 8 / (2 * np.pi); q = np.ones((*x.shape, 3)) * (214, 34, 38)
    for k in range(10, -8, -1):
        c = w - k % 2 / 2; d = np.hypot((c - np.round(c)) * 2.75, z - k * 1.4); dentro = (d < 1.7) & (z > k * 1.4)
        q[dentro] = (214, 34, 38); q[dentro & (d > 1.42)] = (250, 190, 54)
    panza = np.abs(w) > 2.75; q[panza] = (255, 222, 150); q[panza & (np.abs(z % 1.9 - .95) < .17)] = (214, 160, 90); q[np.abs(np.abs(w) - 2.75) < .1] = (250, 190, 54)
    return q

def cresta(l, *sitios):
    for y, z, r in sitios: l.tronco((0, y - .4, z), (0, y + 2.9 * r, z + 1.7 * r), 1.05 * r, .12, PAPEL_DRAGON["verde"], 4, "")

def dragon_tramo():
    """Mide 8 y sobresale por los dos lados: así no se abren huecos en las curvas. La cabeza queda hacia z negativa."""
    l = Liso(3); l.tubo([(0, 0, -7.3), (0, 0, -5.4), (0, 0, -3.2), (0, 0, 3.2), (0, 0, 5.4), (0, 0, 7.3)], [1.6, 3.0, 3.55, 3.55, 3.0, 1.6], M((255, 255, 255), .4, pinta=piel_dragon), 11)
    cresta(l, (3.5, -2.6, 1), (3.5, 1.4, 1))
    return l, None

def dragon_cola():
    l = Liso(3); l.tubo([(0, 0, -7.3), (0, 0, -5.4), (0, 0, -3.2), (0, 0, 1), (0, .5, 5.4), (0, 1.5, 9), (0, 2.6, 11.4)], [1.6, 3.0, 3.55, 3.1, 2.1, 1.2, .6], M((255, 255, 255), .4, pinta=piel_dragon), 11, "a")
    cresta(l, (3.5, -2.6, 1), (3.0, 1.4, .9), (2.6, 4.9, .7), (2.3, 7.8, .5))
    # El abanico de la cola, en llamas de papel.
    for k in range(5):
        t = np.radians((k - 2) * 25); v = unitario((np.sin(t) * 5.4, 1.6 + np.cos(t) * 2.6, 5.4 - abs(k - 2) * .8)); a = np.array((0, 2.3, 9.9)); lado = unitario(np.cross(v, (0, 1, 0))); largo = 6.2 - .5 * abs(k - 2)
        for s in (1, -1): l.poligono(a, np.cross(lado, v) * s, lado, [(-.35, 0), (-1.05, largo * .45), (-.5, largo * .75), (0, largo), (.5, largo * .75), (1.05, largo * .45), (.35, 0)], v, PAPEL_DRAGON["verde"], lambda i, j, P: np.where(np.abs(i) < .22, 1.35, 1.))
    return l, None
