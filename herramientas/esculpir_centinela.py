#!/usr/bin/env python3
"""El Centinela que protege una base del mundo libre (ver PiezaBase.java): un pedestal con el escudo y, encima, una cabeza con un foco que gira.

    python3 herramientas/esculpir_centinela.py

Mira al norte. El cuerpo está quieto; la cabeza y su haz se giran aparte, alrededor de EJE. Después: generar_atril.py (el icono y la mano) y generar_bedrock.py.
"""
import math

import numpy as np

from escultor import giro
from liso import Liso, arco

#: La altura a la que gira la cabeza, desde el suelo, en píxeles. En PiezaBase.EJE_CABEZA, en bloques.
EJE = 17.5
#: Hasta dónde llega el haz desde el eje. No más: atravesaría una pared de un bloque y delataría dónde está.
HAZ = 21.5

def gastado(a, b, P):
    """Manchas suaves y algún arañazo, siempre los mismos."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    return 1 + 0.05 * np.sin(x * 1.7 + 2.1 * np.sin(y * 0.9 + z)) + 0.04 * np.sin(z * 2.3 + y * 1.4)

def envejecido(a, b, P):
    """El latón, más oscuro y verdoso donde no se toca."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    k = np.clip(0.5 + 0.6 * np.sin(x * 1.1 + 1.7 * np.sin(z * 0.8 + y * 0.6)) * np.sin(y * 1.3 + z * 0.7), 0, 1)[..., None]
    return np.array((146, 106, 56)) * k + np.array((110, 86, 52)) * (1 - k)

ACERO = dict(c=(88, 95, 110), brillo=0.35, metal=0.5, pinta=gastado)
OSCURO = dict(c=(36, 40, 50), brillo=0.25, metal=0.35, pinta=gastado)
AZUL = dict(c=(25, 50, 98), brillo=0.45, metal=0.35, pinta=gastado)
LATON = dict(c=(150, 104, 50), brillo=0.5, metal=0.6, pinta=envejecido)
ORO = dict(c=(196, 142, 54), brillo=0.55, metal=0.5)
PIZARRA = dict(c=(74, 78, 90), grano=0.09, pinta=gastado)
PIZARRA2 = dict(c=(54, 57, 69), grano=0.09, pinta=gastado)
RUBI = dict(c=(186, 34, 58), brillo=0.7)


def luz(modo, k=1.0):
    c = {"ronda": (92, 208, 255), "alerta": (255, 66, 52), "roto": (40, 46, 56)}[modo]
    return dict(c=tuple(min(255, v * k) for v in c), luz=modo != "roto")


def corona(l, r, alto, puntas, m):
    """De pie alrededor de `y`: un aro y sus puntas."""
    l.tronco((0, 0, 0), (0, alto * 0.42, 0), r, r, m, 10, "")
    l.tronco((0, 0, 0), (0, alto * 0.42, 0), r - 0.45, r - 0.45, m, 10, "", dentro=True)
    for i in range(puntas):
        with l.en(g=giro(y=360 * i / puntas)):
            w = r * math.sin(math.pi / puntas) * 0.92
            l.plancha([(-w, alto * 0.4), (w, alto * 0.4), (w * 0.5, alto * 0.62), (0, alto), (-w * 0.5, alto * 0.62)], -r * 0.98, -r * 0.98 + 0.5, m)


def silueta(w, y0, y1):
    """Un escudo: recto por arriba, con las esquinas cortadas, y en punta."""
    m = y0 + (y1 - y0) * 0.5
    lado = [(w * math.cos(t) ** 0.8, m + (y0 - m) * math.sin(t)) for t in np.radians(np.linspace(0, 88, 6))]
    der = [(w * 0.78, y1), (w, y1 - w * 0.2), *lado[:-1]]
    return [*der, (0, y0), *[(-x, y) for x, y in reversed(der)]]


def escudo(l, modo):
    l.plancha(silueta(5.3, -7, 7), -0.7, 0.7, ORO if modo != "roto" else LATON, LATON, bisel=0.8)
    campo = dict(AZUL, c=(26, 55, 112))
    l.plancha(silueta(4.15, -5.6, 5.9), -1.15, -0.6, campo, AZUL, pinta=lambda x, y, P: np.where(x > 0, 0.72, 1.12) * (1 + 0.03 * y), sin="s", bisel=0.5)
    c = [(-2.7, -0.9), (2.7, -0.9), (3.1, 3.1), (1.45, 1.4), (0, 4), (-1.45, 1.4), (-3.1, 3.1)]
    l.plancha(c, -1.85, -1.1, ORO, LATON, sin="s", bisel=0.5)
    l.caja((0, -1.75, -1.5), (2.7, 0.45, 0.4), ORO, sin="s", filo=0.15)
    l.caja((0, 0.55, -1.95), (0.55, 0.55, 0.2), RUBI, sin="s")


def cuerpo(modo="ronda"):
    l = Liso(2, "todos")
    losa = lambda a, b, P: gastado(a, b, P) * np.where((np.hypot(P[..., 0], P[..., 2]) % 2.6) < 0.35, 0.8, 1.0)
    # El pedestal, de ocho lados y en tres alturas.
    l.tronco((0, 0, 0), (0, 2, 0), 7.9, 7.7, PIZARRA, 8, "", desde=22.5, suave=False)
    l.tronco((0, 2, 0), (0, 2.5, 0), 7.7, 7.1, PIZARRA, 8, "b", desde=22.5, suave=False, tapa=losa)
    l.tronco((0, 2.5, 0), (0, 3.9, 0), 6.2, 5.9, PIZARRA2, 8, "b", desde=22.5, suave=False)
    l.tronco((0, 2.5, 0), (0, 2.95, 0), 6.5, 6.5, LATON, 8, "b", desde=22.5, suave=False)
    # Cuatro garras de latón que lo sujetan al suelo y suben hasta la columna.
    for a in (45, 135, 225, 315):
        with l.en(g=giro(y=a)):
            perfil = [(4.0, 3.9), (6.1, 3.9), (6.6, 2.5), (7.9, 2.5), (8.5, 1.6), (8.5, 0), (7.2, 0), (7.2, 1.2), (5.5, 2.4), (4.0, 2.4)]
            with l.en(g=giro(y=90)):
                l.plancha(perfil, -0.9, 0.9, LATON, LATON, bisel=0.4)
            nervio = [(2.4, 13.6), (3.3, 13.6), (3.7, 9.4), (4.6, 6.3), (6.0, 3.9), (3.4, 3.9)]
            with l.en(g=giro(y=90)):
                l.plancha(nervio, -0.55, 0.55, ACERO, OSCURO, bisel=0.4)
    # La columna, con una ranura de luz en cada costado.
    l.tronco((0, 3.9, 0), (0, 14, 0), 4.1, 2.9, OSCURO, 8, "", desde=22.5, suave=False)
    l.tronco((0, 3.9, 0), (0, 5.2, 0), 4.6, 4.45, LATON, 8, "b", desde=22.5, suave=False)
    for a in (90, 180, 270):
        with l.en((0, 9.3, 0), giro(y=a)), l.en((0, 0, -3.25), giro(x=6.8)):
            l.caja((0, 0, 0), (0.85, 3.3, 0.3), ACERO, sin="s", filo=0.2)
            l.caja((0, 0, -0.35), (0.35, 2.7, 0.08), luz(modo), sin="s")
    # El cojinete sobre el que gira la cabeza, con su corona dentada.
    l.tronco((0, 13.4, 0), (0, 15, 0), 3.1, 4.6, ACERO, 12, "")
    l.tronco((0, 15, 0), (0, 16.3, 0), 4.6, 4.6, LATON, 12, "b")
    for i in range(12):
        with l.en(g=giro(y=30 * i + 15)):
            l.caja((0, 15.65, -4.75), (0.55, 0.5, 0.45), LATON, sin="s")
    l.tronco((0, 16.3, 0), (0, 16.75, 0), 3.9, 3.9, luz(modo), 12, "")
    l.tronco((0, 16.75, 0), (0, 17.3, 0), 4.2, 4.0, OSCURO, 12, "ab")
    # El escudo, por delante.
    with l.en((0, 9.6, -5.4), giro(x=8, z=0 if modo != "roto" else 9)):
        l.caja((0, 0, 1.6), (1.6, 2.4, 1.4), ACERO, sin="n")
        escudo(l, modo)
    return l


def iris(modo):
    """El cristal del foco: un punto blanco, anillos y el borde oscuro."""
    c = np.array(luz(modo)["c"], float)

    def pinta(a, b, P):
        r = np.hypot(a, b)[..., None] / 2.55
        anillos = 0.78 + 0.22 * np.cos(r * 15)
        base = c * (0.68 + 0.6 * np.clip(1 - r, 0, 1)) * anillos
        blanco = np.clip(1.25 - r * 3.1, 0, 1) if modo != "roto" else 0 * r
        return np.clip(base * (1 - blanco) + 255 * blanco, 0, 255)
    return pinta


def cabeza(l, modo="ronda"):
    """Alrededor de su eje: el suelo es la corona dentada."""
    l.tronco((0, -0.2, 0), (0, 1.6, 0), 2.6, 2.2, OSCURO, 10, "")
    C = (0, 5.6, 0)
    # El casco: la mitad de arriba, azul; la de abajo, de acero, y un aro de latón en medio.
    l.bola(C, (4.7, 4.4, 4.9), ACERO, 2, 12, entre=(-72, -6))
    l.bola(C, (4.9, 4.5, 5.1), AZUL, 3, 12, entre=(5, 72))
    l.tronco((0, 5.15, 0), (0, 6.1, 0), 5.3, 5.3, LATON, 12, "ab")
    # Una cresta que lo cruza de delante atrás.
    with l.en(C, giro(y=90)):
        l.plancha([*arco(0, 0, 5.35, 48, 176, 9, 4.95), *arco(0, 0, 4.5, 176, 48, 9, 4.1)], -0.65, 0.65, LATON, LATON, bisel=0.3)
    # El foco, hacia el norte, con su visera.
    F = (0, 5.3, 0)
    with l.en(F):
        l.tronco((0, 0, -3.4), (0, 0, -6.2), 3.5, 3.3, ACERO, 12, "")
        l.tronco((0, 0, -6.2), (0, 0, -7.4), 3.75, 3.75, LATON, 12, "a")
        l.tronco((0, 0, -7.4), (0, 0, -6.7), 3.1, 2.7, OSCURO, 12, "", dentro=True)
        # El frente del aro.
        anillo = lambda r: [(r * math.cos(t), r * math.sin(t)) for t in np.radians(np.arange(12) * 30 + 15)]
        l.plancha([anillo(3.75), anillo(3.1)], -7.42, -7.3, LATON, sin="sc", bisel=0.3)
        l.cara((0, 0, -6.75), (-1, 0, 0), (0, -1, 0), 5.5, 5.5, luz(modo), iris(modo), None, lambda a, b: np.hypot(a, b) < 2.75, 4)
        for i in (-1, 0, 1):
            with l.en(g=giro(z=i * 30)):
                l.caja((0, 3.95, -7.2), (1.06, 0.28, 2.0), AZUL, filo=0.18)
    # A los lados, dos orejeras con su piloto; la antena, en una.
    for s in (-1, 1):
        l.tronco((s * 4.2, 5.6, 0.4), (s * 6.1, 5.6, 0.4), 2.5, 2.2, ACERO, 8, "b")
        l.tronco((s * 6.1, 5.6, 0.4), (s * 6.5, 5.6, 0.4), 1.5, 1.5, LATON, 8, "b")
        l.tronco((s * 6.5, 5.6, 0.4), (s * 6.65, 5.6, 0.4), 0.8, 0.8, luz(modo), 6, "b")
    l.tronco((5.4, 7.3, 1.2), (5.9, 12.2, 2), 0.32, 0.2, ACERO, 5, "")
    l.caja((5.95, 12.5, 2.05), (0.42, 0.42, 0.42), luz(modo))
    # Detrás, la rejilla de ventilación.
    with l.en((0, 5.2, 4.3)):
        l.caja((0, 0, 0.5), (2.3, 1.9, 0.6), OSCURO, sin="n", filo=0.25)
        for y in (-1, 0, 1):
            l.caja((0, y * 1.05, 1.15), (1.7, 0.28, 0.1), luz(modo, 0.8), sin="n")
    with l.en((0, 9.7, 0.2)):
        corona(l, 2.35, 3.0, 5, ORO)
        l.tronco((0, -0.1, 0), (0, 0.9, 0), 1.7, 0.9, RUBI if modo != "roto" else OSCURO, 8, "b")
    return l


def solo_cabeza(modo):
    return cabeza(Liso(2, "todos"), modo)


def apagado(l):
    """Con hollín y casi sin color."""
    for q in l.caras:
        gris = q["im"][..., :3].mean(-1, keepdims=True)
        q["im"][..., :3] = (q["im"][..., :3] * 0.45 + gris * 0.55) * 0.6
    return l


def cabeza_rota():
    """Pirateado: la cabeza, apagada y vencida hacia delante."""
    l = Liso(2, "todos")
    with l.en((0, -0.6, -0.6), giro(y=24) @ giro(x=24, z=10)):
        cabeza(l, "roto")
    return apagado(l)


def haz(modo):
    """El rayo del foco: un hilo claro, con un resplandor fino alrededor, que se pierde al alejarse."""
    l = Liso(2, "todos")
    c = np.array(luz(modo)["c"], float)
    cerca, lejos = 6.9, HAZ

    def pinta(fuerza, blanco):
        def una(vuelta, t):
            alfa = fuerza * (1 - t) ** 1.2
            return np.concatenate((np.broadcast_to(c * (1 - blanco) + 255 * blanco, (*t.shape, 3)), alfa[..., None]), -1)
        return una

    with l.en((0, 5.3, 0)):
        for r, fuerza, blanco in HILOS:
            for dentro in (False, True):
                l.tronco((0, 0, -cerca), (0, 0, -lejos), r, r, dict(c=(0, 0, 0), luz=True), 16, "", pinta(fuerza, blanco), dentro=dentro, suave=False)
    return l


#: De fuera adentro: radio, cuánto tapa (de 0 a 255) y cuánto tira a blanco.
HILOS = ((0.8, 42, 0), (0.48, 72, 0.25), (0.22, 235, 0.85))


def metido(anillo, d):
    """El mismo borde, `d` píxeles hacia dentro."""
    q = np.array(anillo, float)
    if np.sum(q[:, 0] * np.roll(q[:, 1], -1) - np.roll(q[:, 0], -1) * q[:, 1]) < 0:
        q = q[::-1]
    lado = np.roll(q, -1, 0) - q
    n = np.stack((-lado[:, 1], lado[:, 0]), -1) / np.linalg.norm(lado, axis=1)[:, None]
    antes = np.roll(n, 1, 0)
    return [tuple(p) for p in q + d * (n + antes) / (1 + (n * antes).sum(1))[:, None]]


def disco(r, x=0, y=6.2, n=16):
    return [(x + r * math.cos(t), y + r * math.sin(t)) for t in 2 * math.pi * (np.arange(n) + 0.5) / n]


def senal(formas, borde, abajo, arriba, encima=()):
    """Lo que el Centinela enseña sobre la cabeza: figuras planas con el borde oscuro y el frente de color, iguales por delante y por detrás. Van centradas a 6,2 píxeles de altura, como MEDIA en PiezaBase.Aviso.
    @param abajo y arriba los colores entre los que cambia el frente @param encima lo que lleva dibujado: borde y color, de fuera adentro"""
    l = Liso(5, "todos")
    color = lambda x, y, P: np.array(abajo) + np.clip((P[..., 1:2] - 1) / 10.5, 0, 1) * (np.array(arriba, float) - abajo)
    for forma in formas:
        l.plancha(forma, -0.75, 0.75, dict(c=borde, luz=True), bisel=0.3)
    for s in (-1, 1):
        cara = "s" if s < 0 else "n"
        for forma in formas:
            l.plancha(metido(forma, 0.5), *sorted((s * 0.7, s * 1.05)), dict(c=arriba, luz=True), pinta=color, sin=cara, bisel=0.25)
        for i, (forma, c) in enumerate(encima):
            l.plancha(forma, *sorted((s * 1.0, s * (1.15 + 0.1 * i))), dict(c=c, luz=True), sin=cara)
    return l


def aviso():
    """La exclamación: da la alarma."""
    palo = [(-1.05, 4.5), (-0.55, 4.05), (0.55, 4.05), (1.05, 4.5), (1.95, 11.1), (1.75, 11.9), (1.0, 12.4), (-1.0, 12.4), (-1.75, 11.9), (-1.95, 11.1)]
    return senal((disco(1.55, y=1.6), palo), (58, 16, 22), (255, 50, 38), (255, 134, 48))


def ojo():
    """El ojo: vigila a un extraño."""
    parpado = [(7.4 * math.cos(t), 6.2 + (4.3 if math.sin(t) > 0 else 3.9) * np.sign(math.sin(t)) * abs(math.sin(t)) ** 1.35) for t in np.radians(np.arange(28) * 360 / 28)]
    return senal((parpado,), (62, 34, 14), (255, 226, 178), (255, 246, 222), ((disco(3.1), (62, 34, 14)), (disco(2.65), (255, 158, 28)), (disco(1.35), (40, 20, 12)), (disco(0.62, 0.95, 7.3, 10), (255, 255, 255))))


def amigo():
    """La marca: es el dueño o un amigo suyo. Se ve desde el norte, así que la x va al revés."""
    return senal(([(6.1, 6.3), (4.2, 8.2), (1.7, 5.7), (-4.3, 11.5), (-6.2, 9.6), (1.7, 1.9)],), (12, 52, 34), (36, 196, 96), (126, 240, 120))


def pirateado():
    """La cruz: lo han pirateado."""
    a, b = 1.45, 5.0
    brazo = [(a, a), (b, a), (b, -a), (a, -a), (a, -b), (-a, -b), (-a, -a), (-b, -a), (-b, a), (-a, a), (-a, b), (a, b)]
    k = math.sqrt(0.5)
    return senal(([(k * (x - y), 6.2 + k * (x + y)) for x, y in brazo],), (10, 48, 58), (22, 168, 186), (112, 240, 232))


#: Lo que acaba en «_cristal» se ve a través, también en Bedrock.
PIEZAS = {
    "atril": cuerpo, "atril_roto": lambda: apagado(cuerpo("roto")),
    "atril_cabeza": lambda: solo_cabeza("ronda"), "atril_cabeza_alerta": lambda: solo_cabeza("alerta"), "atril_cabeza_rota": cabeza_rota,
    "atril_haz_cristal": lambda: haz("ronda"), "atril_haz_alerta_cristal": lambda: haz("alerta"),
    "atril_aviso": aviso, "atril_ojo": ojo, "atril_amigo": amigo, "atril_pirateado": pirateado,
}

if __name__ == "__main__":
    for n, f in PIEZAS.items():
        print(n, *f().escribir(f"base/{n}"))
