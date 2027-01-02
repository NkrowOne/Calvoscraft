"""El disfraz hinchable de tiranosaurio de Gus, para llevarlo puesto: plástico inflado a gajos, con sus costuras, el ventilador y la ventanilla por la que ve quien va dentro. Las piernas las pone el jugador."""

import math

import numpy as np

from criaturas.caballito import Talla, rebote
from criaturas.criatura import montar
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import giro
from liso import mirando, unitario
from molde import esquinado

CENTRO, ZOOM, MEDIDA = (0, 1, 0), 8.4, (460, 460)
LADOS = ((0, 1), (1, -1))
#: El origen es el de siempre: el jugador lo lleva con los pies a 22 píxeles por debajo.
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, -19, 0)),
    "cabeza": ("cuerpo", (0, 9.6, -0.6)),
    "mandibula": ("cabeza", (0, 13.3, -3.4)),
    **{f"brazo{k}": ("cuerpo", (s * 6.7, 3.6, -3.8)) for k, s in LADOS},
    "cola0": ("cuerpo", (0, -7.4, 5.6)),
    "cola1": ("cola0", (0, -8.9, 11.8)),
}


# --- Pintar ------------------------------------------------------------------------------------------------------------------
VERDE, RAYA, TRIPA, HILO, BOCA = (62, 166, 88), (22, 96, 66), (246, 218, 128), (188, 142, 62), (134, 20, 40)
#: Dónde se cosen los gajos del cuerpo y de las patas, de abajo arriba.
CINTURAS = (-18.6, -8.9, -1.7, 4.7, 9.9)


def _costuras(P):
    """Lo lejos que queda la costura más cercana, y por dónde va de ella, en vueltas."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    a = np.arctan2(x, -z)
    d, por = np.min([np.abs(y - c) for c in CINTURAS], 0), a * 3.4
    atras = z > 8.6  # en la cola van a lo ancho
    d = np.where(atras, np.minimum(np.abs(z + 0.22 * y - 9.8), np.abs(z + 0.25 * y - 13.9)), d)
    por = np.where(atras, np.arctan2(x, y + 8.6) * 1.6, por)
    return d, por


def _arrugas(P):
    """Los fruncidos del plástico junto a cada costura, y los gajos de la barriga."""
    d, por = _costuras(P)
    return 0.34 * np.sin(por * 2 * np.pi) * np.exp(-d / 1.1) - 0.5 * np.exp(-((d / 0.30) ** 2)) + 0.75 * np.where(_en_tripa(P) > 0, np.sqrt(np.abs(np.sin(np.pi * _gajo(P)))), 0)


def _en_tripa(P):
    """Lo metido que está cada punto en el peto claro; negativo, fuera."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    return np.where(z < -2, 1 - np.hypot(x / 6.5, (y + 6.2) / 10.2), -1) * 6.5


def _gajo(P):
    return (P[..., 1] + 0.05 * P[..., 0] ** 2 + 0.6) / 3.3


def _brillo(c, N, cuanto=0.85, punto=True):
    """Los reflejos del vinilo: una raya curva y, al lado, un punto, de borde nítido, en lo alto de cada bulto, por delante y por detrás."""
    gira, sube = np.degrees(np.arctan2(np.abs(N[..., 0]), np.abs(N[..., 2]))), np.degrees(np.arcsin(np.clip(N[..., 1], -1, 1)))
    r = np.hypot((gira - 32) / 24, (sube - 37 - 0.004 * (gira - 32) ** 2) / 9)
    if punto:
        r = np.minimum(r, np.hypot((gira - 68) / 7, (sube - 41) / 7))
    return tono(c, (255, 255, 255), suave(1.12, 0.72, r) * cuanto * np.where(N[..., 2] > 0, 0.45 * punto, 1))


def _plastico(P, N):
    """Verde, con el lomo a rayas."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    c = np.ones((*x.shape, 3)) * np.array(VERDE, float) * (0.97 + 0.06 * ruido(P, 3.0, 2, 3))[..., None]
    lomo = np.where(y > 9, z + 1.5 + 0.9 * (y - 12), z) - 0.45 * x
    raya = np.abs((y - 0.55 * z + 0.25 * x) % 6.2 - 3.1) - 1.35 + 0.16 * x
    return tono(c, RAYA, suave(0.15, -0.15, raya) * suave(0.2, 0.9, lomo))


#: Lo claro de la barriga y de debajo de la mandíbula.
_tripa = rebote(lambda P, N: np.array(TRIPA, float) * (0.97 + 0.06 * ruido(P, 2.0, 2, 4))[..., None], 0.9, (1.1, 1.0, 0.8))


def _cose(c, d, por, hilo):
    """Una costura: el surco, oscuro, y a un lado sus puntadas."""
    c = tono(c, np.asarray(c) * 0.50, np.exp(-((d / 0.34) ** 2)) * 0.9)
    return np.where(((np.abs(d - 0.62) < 0.16) & (por * 2.6 % 1 < 0.62))[..., None], np.array(hilo, float), c)


def piel(P, N):
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    d, por = _costuras(P)
    c = _brillo(_cose(_plastico(P, N), d, np.where(z > 8.6, 0.9, por), (104, 194, 120)), N, 0.85 * suave(0.5, 1.6, d))
    # El parche del muslo: pinchó una vez.
    u, v = z * 0.97 + (y + 11.5) * 0.24 + 1.4, (y + 11.5) * 0.97 - z * 0.24
    if ((x < -4) & (np.abs(u) < 2) & (np.abs(v) < 2)).any():
        m = np.maximum(np.abs(u), np.abs(v))
        parche = np.where((m < 1.35)[..., None], np.array((112, 204, 118), float), np.where(((m < 1.62) & ((u + v) * 1.1 % 1 < 0.55))[..., None], np.array((250, 250, 240), float), np.array((96, 188, 106), float)))
        c = np.where(((x < -4) & (m < 1.95))[..., None], _brillo(parche, N, 0.5), c)
    # El peto: gajos hinchados y cosidos.
    e = _en_tripa(P)
    g = np.abs(_gajo(P) % 1 - 0.5) * 2
    peto = _brillo(tono(_tripa(P, N), HILO, suave(0.80, 0.97, g) * 0.85), N, 0.75)
    c = np.where((e > 0)[..., None], peto, c)
    c = tono(c, np.array(HILO, float) * 0.62, np.exp(-((e / 0.26) ** 2)) * 0.95)
    return _ventana(P, c)


def _ventana(P, c):
    """El plástico transparente del cuello: dentro está oscuro y asoman los ojos de quien lo lleva."""
    x, y = P[..., 0], P[..., 1] - 6.9
    fuera = np.hypot(np.maximum(np.abs(x) - 2.9, 0), np.maximum(np.abs(y) - 1.3, 0))
    delante = P[..., 2] < -3
    dentro = tonos(y, (-2.2, (20, 24, 36)), (0.5, (36, 42, 60)), (2.2, (16, 18, 28)))
    for s in (1, -1):
        u = (x - s * 1.75) * s
        dentro = np.where(((np.abs(u) < 0.95) & (np.abs(y - 0.1) < 0.62))[..., None], np.array((250, 250, 246), float), dentro)
        dentro = np.where(((np.abs(u + 0.38) < 0.52) & (np.abs(y - 0.1) < 0.62))[..., None], np.array((58, 116, 204), float), dentro)
        dentro = np.where(((np.abs(u) < 1.1) & (np.abs(y - 1.05) < 0.20))[..., None], np.array((84, 62, 50), float), dentro)
    destello = (np.abs(x - 0.55 * y + 2.3) < 0.42) | (np.abs(x - 0.55 * y + 1.35) < 0.17) | (np.abs(x - 0.55 * y - 3.0) < 0.26)
    dentro = tono(dentro, (190, 214, 240), destello * 0.42)
    marco = tonos(np.abs(fuera - 1.35), (0.0, (255, 226, 130)), (0.5, (226, 176, 74)), (0.62, (120, 78, 30)))
    marco = np.where(((np.abs(fuera - 1.35) < 0.14) & ((x + y) * 1.5 % 1 < 0.5))[..., None], np.array((140, 92, 36), float), marco)
    c = np.where((delante & (fuera < 2.0))[..., None], marco, c)
    return np.where((delante & (fuera < 0.80))[..., None], dentro, c)


def _de_la_cara(P, N):
    """La cabeza: manchas oscuras en lo alto, las narices, el paladar por debajo y, en el cuello, lo que se ve al fondo de la boca cuando la abre."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    d = np.abs(y - 9.9)
    c = _cose(_plastico(P, N), d, np.arctan2(P[..., 0], -z) * 3.4, (104, 194, 120))
    mancha = np.minimum(np.hypot((z + 9.4) / 1.5, (x - 1.6) / 0.9), np.hypot((z + 6.0) / 1.2, x / 1.6))
    c = tono(c, RAYA, suave(1.12, 0.92, mancha) * (y > 18))
    c = np.where((np.abs(x) < 0.16)[..., None] & ((y > 17) & (z < -1))[..., None], np.array(VERDE, float) * 0.55, c)  # la costura de en medio
    c = _brillo(c, N, 0.85 * suave(0.5, 1.6, d), False)
    fondo = np.hypot(x / 3.0, (y - 12.3) / 1.9)
    c = np.where(((z < -4.0) & (x < 3.9) & (y > 10.3) & (y < 14.6) & (N[..., 2] < -0.3))[..., None], tonos(fondo + 0.10 * np.sin(y * 5), (0.25, (30, 2, 12)), (0.75, (92, 12, 30)), (1.3, (134, 24, 44))), c)
    nariz = np.hypot((x - 1.9) / 0.85, (y - 18.4) / 0.62)
    c = np.where(((nariz < 1.35) & (z < -13))[..., None], np.array(RAYA, float), c)
    c = np.where(((nariz < 0.92) & (z < -13))[..., None], np.array((20, 20, 28), float), c)
    dentro = (z < -3.4) & (N[..., 1] < -0.3) & (y > 13.2) & (y < 14.8)
    return np.where(dentro[..., None], _boca(P), c)


def _boca(P):
    """El paladar, con sus pliegues, y más oscuro hacia la garganta."""
    return tonos(-P[..., 2] + 0.8 * np.abs(np.sin(P[..., 2] * 2.4)), (3.5, (62, 8, 22)), (8.0, BOCA), (13.0, (190, 46, 62)))


def _de_la_quijada(P, N):
    """La mandíbula: verde por fuera, clara por debajo y, arriba, la lengua."""
    x, z = np.abs(P[..., 0]), P[..., 2]
    c = _brillo(tono(_plastico(P, N), _tripa(P, N) * 1.4, suave(-0.35, -0.55, N[..., 1])), N)
    t = np.hypot(x / 2.5, np.maximum(-z - 11.2, 0) / 2.2)
    lengua = tonos(t + 0.25 * np.exp(-((x / 0.35) ** 2)), (0.0, (255, 132, 146)), (0.7, (238, 92, 112)), (1.0, (170, 40, 66)))
    return np.where((N[..., 1] > 0.45)[..., None], np.where((t < 1)[..., None], lengua, _boca(P)), c)


def _rejilla(a, b):
    """El ventilador: las aspas detrás de una rejilla."""
    r, g = np.hypot(a, b), np.arctan2(b, a)
    c = tono((30, 32, 42), (92, 100, 116), (np.sin(g * 5 + r * 1.3) > 0.1) * suave(2.0, 0.6, r))
    c = np.where(((np.abs(r % 0.72 - 0.36) > 0.27) | (np.abs(a) < 0.11) | (np.abs(b) < 0.11))[..., None], np.array((170, 178, 192), float), c)
    c = np.where((r < 0.52)[..., None], np.array((214, 60, 48), float), c)
    return np.where((r > 1.86)[..., None], np.array((140, 148, 164), float), c), r < 2.64


VINILO = dict(brillo=0.35, fino=12, filo=0.32, hondo=0.9)
PALETA = {
    "piel": dict(c=(1, 1, 1), pinta=piel, bulto=_arrugas, **VINILO),
    "cara": dict(c=(1, 1, 1), pinta=_de_la_cara, bulto=lambda P: 0.34 * np.sin(np.arctan2(P[..., 0], -P[..., 2]) * 21) * np.exp(-np.abs(P[..., 1] - 9.9) / 1.1), **VINILO),
    "quijada": dict(c=(1, 1, 1), pinta=_de_la_quijada, **VINILO),
    "brazo": dict(c=(1, 1, 1), pinta=lambda P, N: _brillo(np.ones((*P.shape[:-1], 3)) * np.array(VERDE, float) * 1.04, N), **VINILO),
    "ceja": dict(c=(1, 1, 1), pinta=lambda P, N: np.ones((*P.shape[:-1], 3)) * np.array(RAYA, float) * 1.3, **VINILO),
    "pua": dict(c=(1, 1, 1), pinta=lambda P, N: _brillo(tonos(np.min([np.linalg.norm(P - np.array(p), axis=-1) / (1.8 * r) for p, _, r, _ in PUAS], 0), (0.1, (232, 96, 30)), (0.6, (255, 152, 48)), (1.0, (255, 214, 110))), N, 0.6), **{**VINILO, "hondo": 0.5}),
    "garra": dict(c=(252, 244, 220), brillo=0.4, filo=0.3),
    "bota": dict(c=(1, 1, 1), pinta=lambda P, N: np.array((98, 66, 48), float) * (np.where(P[..., 1] < -21.1, 0.55, 0.92) + 0.16 * ruido(P, 1.1, 2, 9))[..., None], brillo=0.15),
    "gris": dict(c=(128, 136, 152), brillo=0.4, metal=0.4),
}


def _ojo(c, n, s):
    """Un ojo saltón impreso en el plástico, que bizquea un poco. @param c, n su centro y hacia dónde mira @param s hacia qué lado queda la nuca, visto de frente"""
    u, v = mirando(n)

    def pinta(P, N, W):
        a, b = ((P - c) @ u) * s, -((P - c) @ v)
        r, x, y = np.hypot(a, b), a + 0.38, b + 0.05
        k = tonos(b, (-1.8, (214, 196, 150)), (-0.4, (250, 246, 226)), (1.0, (255, 255, 250)))
        k = np.where((np.hypot(x, y) < 1.02)[..., None], np.array((24, 22, 30), float), k)
        k = np.where((np.hypot(x - 0.34, y - 0.42) < 0.36)[..., None] | (np.hypot(x + 0.36, y + 0.40) < 0.18)[..., None], 255.0, k)
        return np.where((r > 1.80)[..., None], np.array(RAYA, float) * 0.8, k * (1 - 0.25 * suave(1.1, 1.8, r))[..., None]), np.zeros(len(P), bool)

    return pinta


def _carrillo(s):
    """Los carrillos: dos telas oscuras que cuelgan por dentro de las encías, para que no se vea el cielo de un lado a otro. Por detrás son más largas, y tapan la comisura al abrir la boca. @param s de qué lado"""
    def pinta(a, b):
        t = (4.5 + s * a) / 9  # de 0, en la garganta, a 1, hacia el morro
        return tonos(t + 0.10 * np.sin(b * 4), (0.0, (58, 8, 22)), (1.0, (128, 22, 42))), b > -2.25 + 2.6 * np.clip(t, 0, 1) ** 0.8

    return pinta


def _dientes(n, arriba):
    """Una tira de dientes de tela. @param n cuántos caben @param arriba si son los de arriba, que apuntan hacia abajo"""
    def pinta(w, t):
        y = (1 - w) / 2 if arriba else (1 + w) / 2  # de 0, en la encía, a 1, en la punta
        u = np.abs(t * n % 1 - 0.5) * 2
        hay = (u < 1.04 * np.clip(1 - y, 0, 1) ** 0.72) | (y < 0.16)
        return tonos(y, (0.0, (214, 196, 168)), (0.35, (250, 244, 228)), (1.0, (255, 255, 250))) * (0.92 - 0.26 * u)[..., None], hay & (y > 0), np.ones((*y.shape, 1)) * (0, 0.6, 0.8)  # alumbrados como si mirasen algo hacia arriba, para que se vean blancos

    return pinta


# --- La escultura --------------------------------------------------------------------------------------------------------------
#: Los gajos del cuerpo: altura, hacia dónde se va y lo que miden.
GAJOS = ((-12.0, 0.2, (8.9, 7.0, 8.0)), (-5.4, -0.2, (9.9, 7.4, 9.0)), (1.4, -0.3, (8.8, 6.4, 7.9)), (7.0, -0.7, (7.1, 5.6, 6.4)))
#: Las púas del lomo: dónde nacen, hacia dónde van, su tamaño y de qué pieza son.
PUAS = (((0, 22.4, -1.2), (0.0, 0.9, 0.5), 1.7, "cabeza"), ((0, 18.8, 2.6), (0.0, 0.5, 0.9), 1.9, "cabeza"), ((0, 12.4, 3.6), (0.0, 0.35, 0.95), 1.9, "cabeza"), ((0, 6.6, 5.0), (0.0, 0.35, 0.95), 2.1, "cuerpo"), ((0, 0.6, 7.0), (0.0, 0.4, 0.9), 2.3, "cuerpo"), ((0, -3.9, 9.0), (0.0, 0.85, 0.5), 2.0, "cola0"), ((0, -5.6, 14.0), (0.0, 0.9, 0.4), 1.5, "cola1"))


def esculpir(px=2.8):
    m = Talla(PALETA, px, hondo=6.0)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    m.sueltas |= {"bota0", "bota1", "ventilador"}
    # --- La forma ------------------------------------------------------------------------------------------------------------------
    for y, z, r in GAJOS:
        m.pon(m.bola((0, y, z), r), "piel", 0.7, "cuerpo")
    for k, s in LADOS:
        m.pon(m.bola((s * 4.8, -13.6, -0.5), (4.6, 5.2, 4.7)), "piel", 1.2, f"pata{k}")
        m.pon(m.hueso((s * 4.7, -15.0, -0.5), (s * 4.5, -17.4, -0.5), 3.7, 3.3), "piel", 0.8, f"pata{k}")
        m.pon(m.aro((s * 4.4, -18.9, -0.6), 2.3, 0.75), "piel", 0.3, f"pata{k}")
        m.pon(m.bloque((s * 4.0, -20.4, -0.8), (1.95, 1.6, 2.45), 0.35), "bota", 0, f"bota{k}")
    m.pon(m.hueso((0, -7.5, 5), (0, -9.2, 10.4), 6.3, 4.7), "piel", 1.0, "cola0")
    m.pon(m.hueso((0, -9.0, 11.8), (0, -7.9, 15.0), 4.1, 3.0), "piel", 0.5, "cola1")
    m.pon(m.tubo([(0, -7.6, 15.6), (0, -5.6, 17.6), (0, -3.2, 18.8)], (2.7, 1.8, 0.8)), "piel", 0.5, "cola1")
    m.pon(m.bola((0, 12.2, -1.2), (6.2, 5.2, 5.7)), "cara", 0, "cuello")
    m.pon(m.bola((0, 17.9, -3.2), (6.6, 5.7, 6.8)), "cara", 1.0, "cabeza")
    m.pon(m.bloque((0, 17.3, -9.8), (5.1, 3.2, 5.8), 2.6), "cara", 1.2, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 2.0, 19.3, -13.9), (1.8, 1.5, 1.7)), "cara", 0.9, "cabeza")
        m.pon(m.bola((s * 5.0, 15.9, -4.6), (2.0, 2.2, 3.2)), "cara", 0.9, "cabeza")
    with m.en(eje["mandibula"], giro(x=-4)):
        m.pon(m.bloque((0, -1.8, -3.8), (4.5, 1.9, 4.6), 1.6), "quijada", 0, "mandibula")
        m.pon(m.bola((0, -1.5, -7.0), (4.8, 2.3, 5.2)), "quijada", 1.0, "mandibula")
        m.quita(m.bloque((0, 1.2, -5.8), (6.0, 1.3, 8.0), 0.2), 0.4, "mandibula")
    # --- El cuerpo ---------------------------------------------------------------------------------------------------------------------
    alto = lambda a, b, *v: [(q - a) / (b - a) for q in v]
    metido = lambda n, cuanto: np.array([0.0] * (n - 1) + [cuanto])[:, None]  # el último anillo, por dentro de la pieza siguiente
    m.pieza("cuerpo", eje["cuerpo"], (0, -6, 0))
    m.tapan = (("cuerpo", 0.8),)
    for k, s in LADOS:
        m.funda(f"pata{k}", [(s * 4.9, -9, -0.5), (s * 4.4, -20, -0.5)], 8, alto(-9, -20, -12.6, -16.6, -19.3), puntas="b", con=("cuerpo",), arriba=(0, 0, -1), desde=22.5)
        m.funda(f"bota{k}", [(s * 4.0, -18, -0.8), (s * 4.0, -22.2, -0.8)], 4, alto(-18, -22.2, -19.2, -21.95), puntas="b", arriba=(0, 0, -1), angulos=esquinado(1.95, 2.45, 0.35, 1))
    m.tapan = ()
    m.detalle = lambda c: px * (1.5 if c[1] > 4.7 and c[2] < -3 else 1)  # la ventanilla, más fina
    m.funda("cuerpo", [(0, -18, -0.2), (0, 11, -0.6)], 12, alto(-18, 11, -16.6, -12.8, -8.9, -5.3, -1.7, 1.6, 4.7, 7.2, 10.3), puntas="ab", con=("pata0", "pata1", "cola0", "cuello"), arriba=(0, 0, -1), desde=15, mete=metido(9, 1.0))
    m.detalle = None
    m.tronco((-8.6, -6.2, 1.2), (-10.5, -6.3, 1.2), 2.9, 2.5, "gris", 6, "ventilador", desde=90, tapas="")
    m.lamina((-10.46, -6.3, 1.2), (-1, -0.05, 0), 5.4, 5.4, _rejilla, px=px * 1.9, brillo=0.3, fino=12)
    # --- La cabeza, con el cuello -------------------------------------------------------------------------------------------------------
    m.pieza("cabeza", eje["cabeza"], (0, 15, -4))
    m.funda("cuello", [(0, 7.6, -0.9), (0, 16, -1.6)], 10, alto(7.6, 16, 9.3, 11.0, 15.0), puntas="", con=("cabeza",), arriba=(0, 0, -1), desde=18, mete=metido(3, 0.9))
    m.funda("cabeza", [(0, 17.6, 4.8), (0, 17.3, -16.8)], 10, (0.06, 0.24, 0.44, 0.64, 0.84, 0.96), puntas="ab", con=("cuello",), desde=18)
    for s in (1, -1):
        c, n = np.array((s * 5.0, 19.5, -7.4)), unitario((s * 0.74, 0.10, -0.66))
        m.tronco(c - n * 1.4, c + n * 0.9, 2.15, 1.45, "garra", 7, f"ojo{s}", px=px * 1.5, como=_ojo(c + n * 0.9, n, -s))
        m.tronco((s * 2.0, 19.9, -11.7), (s * 5.7, 21.4, -6.9), 0.8, 1.3, "ceja", 5, f"ceja{s}", tapas="ab", desde=90, px=px * 1.2)
    labio = lambda y, dentro=0.0: [(x * (1 - dentro), y, z + dentro * 4) for x, z in ((4.9, -5.0), (4.75, -11.6), (3.0, -14.9), (-3.0, -14.9), (-4.75, -11.6), (-4.9, -5.0))]
    m.tira(labio(13.9), (0, 1, 0), 3.1, _dientes(13, True), px=px * 1.4, dos=(True, False, False, False, True), brillo=0.2)
    for s in (1, -1):
        m.lamina((s * 3.5, 12.5, -7.9), (s, 0, 0), 9, 4.5, _carrillo(s), px=px, dos=True)
        m.lamina((s * 2.9, 13.65, -13.3), (s * 0.87, 0, -0.5), 3.0, 1.7, lambda a, b: (np.ones((*a.shape, 3)) * (128, 22, 42), True), px=px, dos=True)  # y en la esquina del morro
    # --- La mandíbula --------------------------------------------------------------------------------------------------------------------
    m.pieza("mandibula", eje["mandibula"])
    with m.en(eje["mandibula"], giro(x=-4)):
        m.funda("mandibula", [(0, -1.8, 0.8), (0, -1.8, -12.1)], 8, (0.05, 0.40, 0.72, 0.93), puntas="ab", desde=22.5)
        m.tira([(4.1, 0.6, -5.0), (3.7, 0.6, -9.0), (1.9, 0.6, -11.1), (-1.9, 0.6, -11.1), (-3.7, 0.6, -9.0), (-4.1, 0.6, -5.0)], (0, 1, 0), 1.9, _dientes(11, False), px=px * 1.4, dos=(True, False, False, False, True), brillo=0.2)
    # --- Los brazos y la cola -------------------------------------------------------------------------------------------------------------
    for k, s in LADOS:
        m.pieza(f"brazo{k}", eje[f"brazo{k}"])
        m.cuerno([(s * 5.6, 3.7, -2.6), (s * 8.0, 1.9, -6.4), (s * 6.4, 2.3, -10.6)], (1.9, 2.0, 1.45), "brazo", 6, 3, puntas="b", parte=f"brazo{k}")
        for w in (-1, 1):
            m.cuerno([(s * 6.4 + w * 0.8, 2.2, -11.2), (s * 6.3 + w * 1.1, 0.6, -13.4)], (0.75, 0.1), "garra", 3, 2, puntas="", curvo=False, parte=f"una{k}{w}", desde=90)
    m.pieza("cola0", eje["cola0"])
    m.funda("cola0", [(0, -6.9, 3.0), (0, -9.5, 13.6)], 10, (0.10, 0.50, 0.86), puntas="b", con=("cuerpo",), desde=18)
    m.pieza("cola1", eje["cola1"])
    m.funda("cola1", [(0, -8.9, 9.6), (0, -8.2, 14.4), (0, -6.0, 17.6), (0, -2.0, 19.4)], 7, (0.10, 0.33, 0.56, 0.78), puntas="B", con=("cola0",), desde=90)
    # --- Las púas ------------------------------------------------------------------------------------------------------------------------
    for i, (p, va, r, h) in enumerate(PUAS):
        m.pieza(h, eje[h], m.ejes[h])
        p, va = np.array(p), unitario(va)
        m.cuerno([p - va * 0.7, p + va * r * 1.65 + (0, 0.25 * r, 0)], (r * 0.95, 0.25), "pua", 4, 2, puntas="", parte=f"pua{i}", curvo=False)
    return m


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
def _anda(t, ladeo, gira, bota, echado, cabeza, cola, brazos):
    """Cómo va a la parte t del ciclo, de 0 a 1: en 0 carga sobre el pie izquierdo y en 0,5, sobre el derecho. La cabeza y la cola llegan tarde, como todo lo que es aire.
    @param ladeo, gira grados que se bambolea @param bota píxeles que sube en cada paso @param echado grados que va inclinado hacia delante"""
    c, s = (lambda de=0.0, veces=1: math.cos(2 * math.pi * veces * (t - de))), (lambda de=0.0, veces=1: math.sin(2 * math.pi * veces * (t - de)))
    return {
        "cuerpo": dict(giro=(-echado + 1.4 * c(0.06, 2), -gira * s(), -ladeo * c()), sitio=(0, 0.095 * ladeo * abs(c()) + bota * (0.5 + 0.5 * c(0, 2)), 0), talla=1 + 0.011 * c(0.05, 2)),
        "cabeza": (0.5 * echado - 0.55 * cabeza * c(0.16, 2), gira * 0.9 * s(0.12), ladeo * 0.5 * c() + cabeza * c(0.17)),
        "mandibula": (-5 - 4.5 * c(0.20, 2), 0, 0),
        **{f"brazo{k}": (brazos * s(0.10 + 0.25 * k, 2), l * 0.5 * brazos * c(0.14), l * 0.7 * brazos * c(0.05 + 0.25 * k, 2)) for k, l in LADOS},
        "cola0": (-0.35 * cola * c(0.15, 2), cola * s(0.14), 0),
        "cola1": (-0.50 * cola * c(0.24, 2), 1.25 * cola * s(0.26), 0),
    }


def _ciclo(*medidas, n=12):
    return [(k / n, _anda(k / n, *medidas)) for k in range(n + 1)]


def _tiembla(de, a, cada=1 / 30):
    """El plástico vibra mientras ruge: cada vez menos."""
    n = round((a - de) / cada)
    for k in range(n + 1):
        s, q = (-1) ** k, 1 - 0.55 * k / n
        yield de + k * cada, {
            "cuerpo": dict(giro=(8.5 - 2.5 * k / n, 0, 0.9 * s * q), sitio=(0, 0.5, 0), talla=1.046 - 0.010 * k / n + 0.006 * s * q),
            "cabeza": (19 - 5 * k / n + 1.4 * s * q, 9 * math.sin(5.2 * k / n), 2.4 * s * q),
            "mandibula": (-35 + 5 * k / n + 3.4 * s * q, 0, 0),
            **{f"brazo{i}": (24 + 9 * s * q * (1 - 2 * i), l * -20, l * (10 + 5 * s * q)) for i, l in LADOS},
            "cola0": (12 + 2 * s * q, 5 * math.sin(6 * k / n), 0),
            "cola1": (16 - 4 * s * q, 9 * math.sin(6 * k / n - 0.8), 0),
        }


def figura(molde):
    f = montar("dinosaurio", 0.91875, 1.1, 2.6, HUESOS, molde)
    # Se hincha y se deshincha despacio, como un globo con el ventilador puesto; en una de esas, echa un vistazo y bosteza.
    lleno = lambda k, **mas: {"cuerpo": dict(giro=(1.2 * k, 0, 0), sitio=(0, 0, 0), talla=1 + 0.024 * k), "brazo0": (11 * k, -6 * k, 7 * k), "brazo1": (11 * k, 6 * k, -7 * k), "cola0": (3 * k, 0, 0), "cola1": (5 * k, 0, 0), "mandibula": (-2, 0, 0), "cabeza": (-2.5 * k, 0, 0), **mas}
    f.marcha("reposo", 6.0, rumbo="quieto", claves=[
        (0, lleno(0)),
        (0.22, lleno(1, cola0=(3, 7, 0), cola1=(5, 4, 0))),
        (0.46, lleno(0, cola0=(0, 1, 0), cola1=(0, 8, 0))),
        (0.56, lleno(0.5, cabeza=(2, 13, 5), cola0=(1, -5, 0), cola1=(2, -1, 0))),
        (0.72, lleno(1, cabeza=(5, 14, 6), mandibula=(-15, 0, 0), cola0=(3, -8, 0), cola1=(5, -7, 0))),
        (0.84, lleno(0.5, cabeza=(-4, 2, 0), mandibula=(0, 0, 0), cola0=(1, -3, 0), cola1=(2, -7, 0))),
        (1, lleno(0)),
    ])
    for h, canal, grados, hz, fase in (("brazo0", "gx", 1.3, 2.7, 0), ("brazo1", "gx", 1.3, 3.1, 0.4), ("cola1", "gy", 1.0, 2.2, 0.2)):  # el aire del ventilador
        f.onda(h, canal, grados, hz, fase)
    f.mira("cabeza", 0.5, 14, 26)
    f.marcha("paso", 41.3, 4.3, claves=_ciclo(6.5, 5, 0.7, 3, 4, 11, 13))
    f.marcha("carrera", 46, 5.6, claves=_ciclo(8.5, 7, 1.8, 7, 6, 16, 24))
    f.gesto("ruge", [
        (0, {}),
        (0.24, {"cuerpo": dict(giro=(-7, 0, 0), sitio=(0, -0.2, 0), talla=0.962), "cabeza": (-15, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-20, 14, -8), "brazo1": (-20, -14, 8), "cola0": (-9, 0, 0), "cola1": (-12, 0, 0)}, "frena"),
        *((t, p, "golpe" if i == 0 else "suave") for i, (t, p) in enumerate(_tiembla(0.42, 1.12))),
        (1.28, {"cuerpo": dict(giro=(-3.5, 0, 0), sitio=(0, 0, 0), talla=0.984), "cabeza": (-7, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-7, 4, -3), "brazo1": (-7, -4, 3), "cola0": (-5, 0, 0), "cola1": (-2, 0, 0)}),
        (1.5, {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) if h == "cuerpo" else (0, 0, 0) for h in HUESOS if h != "raiz"}, "rebota"),
    ], marcas={"golpe": 0.42}, anda=0.5)
    return f
