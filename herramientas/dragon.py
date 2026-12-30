"""La escultura del dragón (ver generar_monumento.py): da casi dos vueltas a una torre de piedra, asoma por encima de las almenas y deja colgar la cola del pedestal.
Mide 48 puntos de lado y de alto, como las demás, y mira hacia z negativa.
"""

import numpy as np

from escultor import Cuerda, Escultura, curva, giro, marco
from gran_calva import ORO, YESO

ESCAMA = dict(c=(30, 112, 94), brillo=0.4, fino=16)
ESCAMA2 = dict(c=(18, 72, 70), brillo=0.35, fino=16)
PANZA = dict(c=(222, 178, 96), brillo=0.35)
MEMBRANA = dict(c=(168, 58, 44), brillo=0.12, hueco=0.8)
PIEDRA2 = dict(c=(120, 117, 114), brillo=0.05)
OJO = dict(c=(255, 190, 60), luz=True)
LUZ = dict(c=(255, 214, 132), luz=True)
FUEGO = dict(c=(255, 140, 48), luz=True)
NEGRO = dict(c=(26, 22, 26), brillo=0.4)
DIENTE = dict(c=(240, 234, 220), brillo=0.3)
BOCA = dict(c=(150, 40, 44), brillo=0.2)


def sillares(x, y, z, g):
    """Las piedras de la torre, a matajunta."""
    a = np.arctan2(x, -z) * 1.8
    fila = np.floor(y / 1.6)
    a = a + 0.5 * (fila % 2)
    tono = np.random.default_rng(5).random(4096)[((fila * 37 + np.floor(a) * 11).astype(int)) % 4096]
    junta = ((y / 1.6) % 1 < 0.24) | (a % 1 < 0.13)
    return np.where(junta, 0.66, 0.88 + 0.22 * tono)


PIEDRA = dict(c=(156, 152, 146), brillo=0.05, dibujo=sillares)


def torre(e):
    pon = e.pon
    x, y, z = (e.p[..., k] for k in range(3))
    pon(e.disco((0, 14.0, 0), 7.6, 1.2, 0.3), "piedra2")
    pon((np.maximum(np.hypot(x, z) - np.interp(y, (13, 18, 29), (6.6, 5.6, 5.2)), np.abs(y - 21) - 8.5) * 0.95).astype(np.float32), "piedra")
    pon(e.disco((0, 29.6, 0), 6.4, 0.8, 0.2), "piedra2")
    pon(e.disco((0, 31.2, 0), 6.9, 1.2, 0.2), "piedra")
    e.quita(e.disco((0, 33, 0), 5.7, 1.6))
    for k in range(8):
        g = giro(y=22.5 + 45 * k)
        pon(e.bloque(g @ np.array((0, 33.2, -6.2)), (1.35, 1.3, 0.8), 0.2, g), "piedra")
    # puerta y ventanas encendidas
    pon(e.bloque((0, 16.6, -6.1), (2.2, 2.6, 0.9), 0.3), "piedra2")
    pon(e.bola((0, 19.0, -6.0), (2.3, 1.6, 1.0)), "piedra2")
    pon(e.bloque((0, 16.2, -6.7), (1.4, 2.4, 0.6)), "negro")
    pon(e.bola((0, 18.5, -6.7), (1.4, 1.2, 0.6)), "negro")
    for a, alto in ((-62, 26.4), (150, 25), (100, 20.6), (215, 27)):
        g = giro(y=a)
        pon(e.bloque(g @ np.array((0, alto, -5.3)), (1.15, 1.9, 0.55), 0.2, g), "piedra2")
        pon(e.bloque(g @ np.array((0, alto, -5.7)), (0.6, 1.3, 0.5), 0.1, g), "luz")


def garra(e, p, frente, arriba, k):
    g, p = marco(arriba, frente), np.array(p, float)
    e.pon(e.bola(p, (1.7 * k, 1.2 * k, 1.9 * k), g), "escama", 0.4)
    for q in (-1.1, 0, 1.1):
        a = p + g @ np.array((q * k, 0, 1.2 * k))
        b = a + g @ np.array((q * 0.45 * k, 0.35 * k, 1.5 * k))
        e.pon(e.hueso(a, b, 0.72 * k, 0.55 * k), "escama", 0.2)
        e.pon(e.hueso(b, b + g @ np.array((q * 0.1 * k, -1.1 * k, 0.9 * k)), 0.5 * k, 0.15), "oro")


def hoja(e, o, a, b, comba, material="membrana", grueso=0.62):
    """La membrana entre dos dedos que salen de o, con el borde comido en arco."""
    o, a, b = (np.array(v, np.float32) for v in (o, a, b))
    n = np.cross(a - o, b - o)
    n /= np.linalg.norm(n)
    v = e.p - o
    alto = v @ n
    a, b, w = a - o, b - o, v - alto[..., None] * n
    aa, ab, bb, wa, wb = a @ a, a @ b, b @ b, w @ a, w @ b
    k = aa * bb - ab * ab
    u, t = (bb * wa - ab * wb) / k, (aa * wb - ab * wa) / k
    s = u + t
    f = np.clip(np.where(s > 1e-6, t / np.maximum(s, 1e-6), 0), 0, 1)
    borde = 1 - comba * 4 * f * (1 - f)
    fuera = np.maximum.reduce([-u * np.sqrt(aa), -t * np.sqrt(bb), (s - borde) * float(np.sqrt(max(aa, bb))) * 0.8])
    pliegue = alto + 0.9 * np.sin(np.pi * f) * np.clip(s, 0, 1)
    e.pon((np.maximum(np.abs(pliegue) - grueso, fuera) * 0.8).astype(np.float32), material)


def ala(e, q):
    """Cuatro dedos y la membrana entre ellos, abierta hacia un lado y un poco hacia atrás."""
    hombro, codo, pico = (np.array(v, float) for v in ((q * 4.4, 27.4, 6.4), (q * 11.4, 39.4, 9.4), (q * 13.0, 45.6, 7.4)))
    puntas = [np.array(v, float) for v in ((q * 23.2, 43.4, 8.4), (q * 23.2, 30.4, 10.8), (q * 17.4, 20.8, 12.0), (q * 8.6, 18.4, 10.6))]
    for a, b in zip(puntas, puntas[1:]):
        hoja(e, codo, a, b, 0.17)
    hoja(e, codo, puntas[3], hombro, 0.1)
    e.pon(e.tubo([hombro, (hombro + codo) / 2 + np.array((0, -0.8, 0.8)), codo], [2.3, 1.6, 1.3]), "escama", 0.8)
    e.pon(e.hueso(codo, pico, 1.0, 0.2), "oro")
    for p in puntas:
        e.pon(e.tubo([codo, (codo + p) / 2 + np.array((0, 0.9, -0.4)), p], [0.95, 0.7, 0.35]), "escama")


def cabeza(e, c, g, k):
    """Con la boca abierta. k es su tamaño."""
    def punto(x, y, z):
        return np.array(c) + g @ (np.array((x, y, z), float) * k)

    pon = e.pon
    pon(e.bola(punto(0, 0.4, 0.8), (3.3 * k, 2.7 * k, 3.6 * k), g), "escama", 0.8)
    # hocico y mandíbula
    pon(e.bloque(punto(0, 0.1, -4.6), (2.0 * k, 1.15 * k, 3.6 * k), 0.9 * k, g @ giro(x=4)), "escama", 0.9)
    pon(e.bola(punto(0, 0.7, -7.4), (1.9 * k, 1.25 * k, 1.4 * k), g), "escama", 0.5)
    pon(e.bloque(punto(0, -2.5, -3.4), (1.65 * k, 0.65 * k, 3.4 * k), 0.5 * k, g @ giro(x=-17)), "escama", 0.5)
    pon(e.bloque(punto(0, -1.3, -3.0), (1.4 * k, 0.9 * k, 2.6 * k), 0.3 * k, g @ giro(x=-8)), "boca")
    pon(e.bola(punto(0, -1.3, -1.8), (1.3 * k, 0.9 * k, 1.4 * k), g), "fuego")
    for q in (-1, 1):
        for n, z in enumerate((-7.6, -6.3, -5.0, -3.7)):
            pon(e.hueso(punto(q * 1.45, -0.75, z), punto(q * 1.45, -1.95 + 0.25 * (n > 0), z), 0.42 * k, 0.12), "diente")
            if n:
                pon(e.hueso(punto(q * 1.25, -2.9 + 0.32 * (6.6 + z), z + 0.6), punto(q * 1.25, -1.9 + 0.3 * (6.6 + z), z + 0.6), 0.36 * k, 0.12), "diente")
        pon(e.bola(punto(q * 0.85, 1.45, -8.0), (0.6 * k, 0.5 * k, 0.6 * k), g), "escama2")
        pon(e.bola(punto(q * 0.95, 1.5, -8.5), (0.32 * k, 0.3 * k, 0.3 * k), g), "negro")
        # ojo, ceja y cuernos
        pon(e.bola(punto(q * 2.35, 1.15, -1.9), (0.95 * k, 0.85 * k, 1.2 * k), g), "ojo")
        pon(e.bola(punto(q * 2.95, 1.15, -2.5), (0.45 * k, 0.75 * k, 0.35 * k), g), "negro")
        pon(e.hueso(punto(q * 1.1, 2.0, -4.0), punto(q * 3.0, 2.9, 0.2), 0.75 * k, 0.85 * k), "escama2", 0.3)
        cuerno = curva([punto(q * 1.9, 2.4, 1.8), punto(q * 3.0, 4.6, 4.6), punto(q * 4.1, 5.0, 7.6), punto(q * 4.6, 6.4, 10.0)], 14)
        pon(e.tubo(cuerno, np.linspace(1.15, 0.28, 14) * k), "oro")
        pon(e.hueso(punto(q * 3.0, -0.6, 2.0), punto(q * 5.0, -0.8, 5.2), 0.8 * k, 0.2), "oro")
        pon(e.hueso(punto(q * 2.8, -1.9, 1.2), punto(q * 4.0, -2.9, 3.8), 0.6 * k, 0.2), "oro")
    pon(e.hueso(punto(0, -3.3, -5.8), punto(0, -5.0, -6.4), 0.5 * k, 0.18), "oro")
    pon(e.hueso(punto(0, 1.5, -6.4), punto(0, 2.9, -6.2), 0.6 * k, 0.15), "oro")


def rodea(a, r, y):
    """El punto que está a a grados del frente, a r del eje de la torre."""
    return r * np.sin(np.radians(a)), y, -r * np.cos(np.radians(a))


def cuerpo(e):
    """De la punta de la cola a la nuca. La panza mira siempre hacia la torre o hacia abajo."""
    puntos = [(-21.0, 7.6, -12), (-19.6, 2.6, -15.4), (-15.6, 2.6, -17.4), (-12.8, 8.4, -14.4), (-9.8, 14.6, -9.6), rodea(18, 9.6, 15.6), rodea(75, 9.6, 17.2),
              rodea(130, 9.4, 19.0), rodea(185, 9.2, 20.6), rodea(240, 9.0, 22), rodea(295, 8.8, 23.2), rodea(345, 8.8, 24.6), rodea(395, 8.6, 26.6), rodea(440, 8.2, 29.4),
              rodea(485, 7.4, 32.8), (1.8, 37.4, 5.0), (-0.4, 40.0, 0.6), (-0.4, 39.0, -4.6), (0, 36.8, -7.6)]
    c = Cuerda(puntos, [0.3, 0.8, 1.2, 1.6, 2.0, 2.3, 2.6, 2.9, 3.1, 3.3, 3.45, 3.5, 3.4, 3.1, 2.7, 2.4, 2.2, 2.1, 2.3], 190)
    for k, p in enumerate(c.p):
        s = k / len(c.p)
        b = np.array((-p[0], 0, -p[2])) / max(np.hypot(p[0], p[2]), 1e-6) + np.array((0, -0.9, 0))
        if s > 0.86:
            b = np.array((0, -1, -1.2 if s < 0.93 else 0.2))
        elif s < 0.2:
            b = np.array((0.2, -1, 0.4))
        b = b - c.t[k] * (b @ c.t[k])
        c.b[k] = b / np.linalg.norm(b)
    c.b = np.stack([np.convolve(np.pad(c.b[:, k], 6, mode="edge"), np.ones(13) / 13, "valid") for k in range(3)], -1)
    c.b /= np.linalg.norm(c.b, axis=1, keepdims=True)
    c.l = np.cross(c.t, c.b)
    d, cual = c.distancia(e)
    e.pon(d, "escama", 0.35)
    # la panza y las escamas, en filas a lo largo del cuerpo
    v = e.p - c.p[cual].astype(np.float32)
    grueso = np.maximum(c.r[cual], 0.5)
    abajo = np.einsum("...k,...k->...", v, c.b[cual].astype(np.float32)) / grueso
    lado = np.einsum("...k,...k->...", v, c.l[cual].astype(np.float32)) / grueso
    piel = (np.abs(d - e.d) < 0.4) & (d < 0.8)
    fila = c.largo[cual] / 1.5
    e.tinta(np.where(piel & (abajo > 0.5), -1.0, 1.0), "panza")
    e.tinta(np.where(piel & (abajo <= 0.5) & ((np.floor(fila) + np.floor(lado * 3 + 0.5 * (np.floor(fila) % 2))) % 2 == 0) & (fila % 1 > 0.45), -1.0, 1.0), "escama2")
    # las púas del lomo
    s = 4
    while s < c.largo[-1] - 5:
        p, r, t, b, _ = c.en(s)
        alto = 1.9 * min(1, 0.35 + r / 3.2)
        a = p - b * r * 0.8
        e.pon(e.hueso(a, a - b * alto * 1.6 - t * alto * 0.7, 0.62 * alto, 0.18), "oro")
        s += 4.2 * max(0.5, min(1, r / 2.6))
    # la punta de la cola
    g = marco((0, 0.2, 1), (-0.3, 1, 0.2)) @ giro(y=45)
    e.pon(np.maximum(e.bloque(c.p[0] + np.array((-0.4, 2.4, 0.3)), (2.0, 0.55, 2.0), 0.1, g), 7.0 - e.p[..., 1]), "oro")


def dragon():
    e = Escultura()
    torre(e)
    cuerpo(e)
    for q in (-1, 1):
        ala(e, q)
        # las patas de delante, sobre las almenas
        e.pon(e.tubo([(q * 3.2, 33.8, 2.0), (q * 7.6, 33.8, -1.4), (q * 6.0, 34.8, -5.0)], [2.0, 1.6, 1.2]), "escama", 0.6)
        garra(e, (q * 5.7, 34.7, -6.2), (0, -0.6, -1), (0, 1, -0.3), 0.95)
    # las de detrás, agarradas al muro
    for pata, planta, frente, arriba in (
        ([rodea(300, 8.6, 23.2), rodea(322, 9.4, 20.6), rodea(338, 7.2, 18.8)], rodea(342, 6.6, 18.4), (0.6, -0.7, -0.2), (-0.4, 0, -1)),
        ([rodea(20, 8.6, 25.6), rodea(42, 9.6, 22.6), rodea(32, 7.4, 20.4)], rodea(30, 6.7, 19.8), (-0.4, -0.8, 0), (0.5, 0, -1)),
    ):
        e.pon(e.tubo(pata, [2.6, 1.9, 1.3]), "escama", 0.6)
        garra(e, planta, frente, arriba, 0.9)
    cabeza(e, (0, 36.8, -10.4), giro(x=-15), 1.22)
    e.quita(47.9 - e.p[..., 1])
    return e, dict(escama=ESCAMA, escama2=ESCAMA2, panza=PANZA, membrana=MEMBRANA, piedra=PIEDRA, piedra2=PIEDRA2, ojo=OJO, luz=LUZ, fuego=FUEGO, negro=NEGRO, diente=DIENTE, boca=BOCA, oro=ORO, yeso=YESO)
