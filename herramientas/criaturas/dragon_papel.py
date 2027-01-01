"""El dragón de desfile de Gus: cartón piedra lacado en rojo y oro. El servidor lleva la cabeza y, detrás, diez tramos y la cola, cada uno por su lado; por eso son tres moldes: cabeza(), tramo() y cola()."""

import math

import numpy as np

from criaturas.caballito import Ondas, Talla, oro, rebote
from criaturas.criatura import montar
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import giro
from liso import mirando, unitario

CENTRO, ZOOM, MEDIDA = (0, 1, 0), 14.0, (460, 460)
ESCALA = 2
LADOS = ((0, 1), (1, -1))
#: El origen de la cabeza es el de siempre: el primer tramo queda a 9,2 píxeles por detrás.
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cabeza": ("raiz", (0, -0.6, 4.0)),
    "mandibula": ("cabeza", (0, -1.4, 0.4)),
    "bigote0": ("cabeza", (3.5, 0.6, -8.4)),
    "bigote1": ("cabeza", (-3.5, 0.6, -8.4)),
    "melena": ("cabeza", (0, 0.8, 1.6)),
}
#: La boca, en reposo, ya está entreabierta.
ABIERTA = giro(x=-15)
QUIJADA = np.array(HUESOS["mandibula"][1], float)


# --- Pintar ------------------------------------------------------------------------------------------------------------------
ROJO, GRANATE, VERDE, PANZA = (222, 38, 40), (128, 12, 26), (20, 164, 140), (255, 224, 152)


def escamas(w, z, paso=1.96, ancho=3.4):
    """Escamas de papel con el borde dorado, montadas unas sobre otras con la punta hacia la cola. @param w, z a lo ancho y hacia la cola, en píxeles @param paso, ancho lo que hay de una fila a otra y de una escama a otra @return el color y lo que sobresalen"""
    c, h, libre = np.ones((*w.shape, 3)) * np.array(GRANATE, float), np.zeros(w.shape), np.ones(w.shape, bool)
    medio, largo, fila = 0.54 * ancho, 1.95 * paso, np.floor(z / paso)
    for j in (1, 0):  # la fila de más adelante va encima
        k = fila - j
        a, b = ((w / ancho - (k % 2) / 2 + 0.5) % 1 - 0.5) * ancho, z - k * paso
        d = np.maximum(np.hypot(a / medio, b / largo), 1e-3)
        canto = (1 - d) * d / np.hypot(a / medio**2, b / largo**2)  # lo que falta hasta el borde, en píxeles
        aqui, t = libre & (d < 1), b / largo
        color = tonos(t + 0.06 * np.cos(a * 7), (0.30, (136, 12, 26)), (0.62, ROJO), (0.95, (255, 92, 62)))
        color = tono(color, (255, 150, 96), 0.35 * suave(0.13, 0.04, np.abs(a)) * suave(0.25, 0.5, t))  # el nervio
        color = np.where((canto < 0.36)[..., None], np.array((130, 14, 22), float), color)
        color = np.where((canto < 0.27)[..., None], np.array((255, 206, 84), float), color)
        c, h = np.where(aqui[..., None], color, c), np.where(aqui, 0.3 + 0.7 * np.clip(t, 0, 1), h)
        libre &= ~aqui
    return c, h


def _boca(P):
    """El paladar, con sus pliegues, y más oscuro hacia la garganta."""
    return tonos(-P[..., 2] + 0.5 * np.abs(np.sin(P[..., 2] * 3.2)), (0.5, (44, 4, 16)), (4.5, (112, 10, 30)), (9.5, (196, 44, 64)))


#: Los ojos: su centro y hacia dónde miran, para el de la izquierda.
OJO, MIRA = np.array((3.1, 4.5, -3.7)), unitario((0.42, 0.14, -0.90))


def _de_la_cara(P, N):
    """La cabeza lacada: escamas en la nuca, un caracol en cada mejilla, arrugas en el hocico, los hoyos de los bigotes y el labio dorado."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    c = np.ones((*x.shape, 3)) * np.array(ROJO, float) * (0.96 + 0.08 * ruido(P, 1.8, 2, 3))[..., None]
    nuca, _ = escamas(np.arctan2(x, y - 1.0) * 5.0, z, 1.5, 2.6)
    c = np.where((z > -0.9 + 0.3 * np.cos(y * 1.3))[..., None], nuca, c)
    # Las arrugas del hocico.
    u = (-z + 0.16 * x * x) / 1.15
    arruga = (N[..., 1] > 0.3) & (z > -8.3) & (z < -5.2) & (x < 2.7) & (y > 1)
    c = np.where((arruga & (np.abs(u % 1 - 0.5) < 0.17))[..., None], np.array((255, 196, 70), float), c)
    c = np.where((arruga & (np.abs(u % 1 - 0.78) < 0.11))[..., None], np.array(GRANATE, float), c)
    # El caracol de la mejilla.
    a, b = z + 2.1, y - 0.2
    r = np.hypot(a, b)
    lado = (x > 3.6) & (r < 2.35)
    vuelta = (r / 0.78 - np.arctan2(b, -a) / (2 * np.pi)) % 1
    c = np.where(lado[..., None], np.where((vuelta < 0.40)[..., None] | (r > 1.95)[..., None], np.array((255, 200, 76), float), np.array(VERDE, float)), c)
    # Alrededor del ojo.
    q = np.stack((x, y, z), -1) - OJO
    r = np.linalg.norm(q - (q @ MIRA)[..., None] * MIRA, axis=-1)
    cerca = (q @ MIRA > -2.6) & (z < -0.5)
    c = np.where((cerca & (r < 3.05))[..., None], np.array((255, 200, 76), float), c)
    c = np.where((cerca & (r < 2.75))[..., None], np.array((12, 112, 100), float), c)
    # Los belfos: la raya de en medio, la que los separa de la nariz y los hoyos.
    delante = z < -8.6
    c = np.where((delante & (x < 0.16) & (y < 1.5))[..., None], np.array(GRANATE, float), c)
    c = np.where((delante & (np.abs(y - 1.75 + 0.05 * x * x) < 0.17) & (x < 3.4))[..., None], np.array((255, 198, 72), float), c)
    for hx, hy, hz in ((1.7, 0.95, -10.2), (2.6, 0.35, -10.0), (3.6, 1.05, -9.0), (4.0, 0.35, -7.9)):
        r = np.linalg.norm(q + OJO - np.array((hx, hy, hz)), axis=-1)
        c = np.where(((r < 0.95) & (np.hypot(y - hy, np.where(hz < -9.5, x - hx, z - hz)) < 0.30))[..., None], np.array((72, 6, 18), float), c)
    # El labio y el paladar.
    labio = (z < -0.8) & (y < 0.0) & (N[..., 1] > -0.75)
    c = np.where((labio & (y < -0.22))[..., None], np.array((255, 198, 72), float), np.where(labio[..., None], np.array((14, 120, 106), float), c))
    c = np.where(((z < -0.4) & (N[..., 1] < -0.45) & (y < -0.75))[..., None], _boca(P), c)
    fondo = (y < -1.45) & (z < 2.2) & (x < 4.2)  # por detrás de la mandíbula: se ve al rugir
    c = np.where(fondo[..., None], tonos(np.hypot(x / 3.2, (y + 2.9) / 1.6), (0.3, (26, 2, 10)), (1.2, (104, 12, 30))), c)
    return np.where(((z > 2.4) & (N[..., 2] > 0.8))[..., None], np.array((70, 8, 20), float), c)


def _de_la_quijada(P, N):
    """La mandíbula: roja, con el labio dorado, la panza a franjas por debajo y oscura por dentro."""
    q, n = (P - QUIJADA) @ ABIERTA, N @ ABIERTA
    x, y, z = np.abs(q[..., 0]), q[..., 1], q[..., 2]
    c = np.ones((*x.shape, 3)) * np.array(ROJO, float)
    franja = np.abs((z + 0.10 * x * x) / 1.25 % 1 - 0.5) * 2
    c = np.where((n[..., 1] < -0.55)[..., None], tono(PANZA, (206, 146, 74), suave(0.72, 0.95, franja)), c)
    c = np.where((np.abs(n[..., 1] + 0.55) < 0.10)[..., None], np.array((255, 200, 76), float), c)
    c = np.where((y > -0.98)[..., None], np.array((14, 120, 106), float), c)
    c = np.where((y > -0.80)[..., None], np.array((255, 198, 72), float), c)
    return np.where((n[..., 1] > 0.5)[..., None], _boca(q), c)


def _cuerno(P, N):
    """Cuernos dorados, con sus anillos."""
    s = P[..., 1] * 0.85 + P[..., 2] * 0.5
    c = tonos(s, (4.0, (196, 92, 22)), (7.0, (246, 168, 44)), (12.0, (255, 208, 84)), (16.0, (255, 236, 160)))
    return tono(c, (150, 74, 20), suave(0.20, 0.05, np.abs(s / 1.25 % 1 - 0.5)) * suave(13.5, 11.0, s) * 0.85)


def _nariz(P, N):
    """Las narices: dos bolas de oro con su agujero."""
    r = np.hypot((np.abs(P[..., 0]) - 1.98) / 0.62, (P[..., 1] - 2.85) / 0.50)
    return np.where(((r < 1) & (N[..., 2] < -0.4))[..., None], np.array((60, 8, 18), float), oro(P, N))


def _bigote(P, N):
    """De oro viejo junto al hocico a casi blanco en la punta."""
    return tonos(np.abs(P[..., 0]), (3.0, (226, 134, 34)), (6.0, (255, 196, 66)), (11.0, (255, 240, 178)))


def _oreja(P, N):
    """Verde por fuera; por dentro, rosada y con el borde dorado."""
    x, y = np.abs(P[..., 0]), P[..., 1]
    d = np.abs((y - 2.6) - 0.52 * (x - 4.4)) / np.maximum(1.75 * np.sin(np.clip((x - 3.4) / 6.8, 0, 1) * np.pi) ** 0.8, 0.2)
    dentro = tono((196, 44, 64), (255, 158, 132), suave(0.1, 0.8, d))
    dentro = np.where((d > 0.62)[..., None], np.array((255, 200, 76), float), dentro)
    fuera = tono((12, 118, 104), (64, 206, 168), suave(0.0, 1.0, (x - 4) / 6))
    return np.where((N[..., 2] < 0)[..., None], dentro, fuera)


LACA = dict(brillo=0.42, fino=20, filo=0.34)
DORADO = dict(brillo=0.5, fino=16, metal=0.35, filo=0.4)
PELO = ((158, 148, 196), (262, 258, 262), (300, 298, 292))  # más que blanco, para que lo que mira hacia abajo no quede gris


#: Las mechas grandes: a cuántos grados de lo alto salen, lo largas que son y cuánto se tuercen.
MECHAS = ((0, 0.95, 8), *((s * g, l, s * v) for g, l, v in ((40, 1.12, 12), (80, 0.96, 13), (118, 1.08, -10), (156, 0.86, 8)) for s in (1, -1)))


def paleta():
    """Los materiales, y los tres juegos de mechones: el pelo blanco, la barba y las cejas de oro."""
    pelo, barba, cejas = Ondas(PELO), Ondas(PELO), Ondas(((186, 96, 24), (250, 180, 50), (255, 240, 168)))
    claro = 1.1, (1, 1, 1)  # la luz que les vuelve a lo blanco y a la panza: vuela por encima de quien lo mira
    suelto = lambda o, *luz, **m: dict(c=(1, 1, 1), pinta=rebote(o.pinta, *luz), bulto=lambda P: 0.45 * o.bulto(P), **m)
    return pelo, barba, cejas, {
        "cara": dict(c=(1, 1, 1), pinta=_de_la_cara, **LACA),
        "quijada": dict(c=(1, 1, 1), pinta=rebote(_de_la_quijada, *claro), **LACA),
        "pelo": suelto(pelo, *claro, brillo=0.06, filo=0.45, hondo=0.6),
        "barba": suelto(barba, *claro, brillo=0.06, filo=0.45, hondo=0.5),
        "ceja": suelto(cejas, **DORADO),
        "cuerno": dict(c=(1, 1, 1), pinta=rebote(_cuerno), **DORADO),
        "bigote": dict(c=(1, 1, 1), pinta=rebote(_bigote), hondo=0.4, **DORADO),
        "oreja": dict(c=(1, 1, 1), pinta=_oreja, **LACA),
        "oro": dict(c=(1, 1, 1), pinta=oro, **DORADO),
        "nariz": dict(c=(1, 1, 1), pinta=rebote(_nariz), **DORADO),
        "lengua": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(np.abs(P[..., 0]), (0.0, (196, 52, 84)), (0.35, (246, 104, 124)), (1.6, (255, 138, 150))), brillo=0.5, fino=16),
        "diente": dict(c=(390, 382, 362), brillo=0.3, filo=0.3, hondo=0.25),  # más que blancos: miran hacia delante y hacia abajo, donde da poca luz
        "perla": dict(c=(1, 1, 1), pinta=_perla, luz=True),
    }


#: La perla de la frente: su centro y hacia dónde mira.
PERLA, ALZA = np.array((0, 7.3, -3.9)), unitario((0, 0.42, -0.91))


def _perla(P, N):
    """Una perla encendida: blanca en medio, con un remolino celeste."""
    q = P - PERLA
    u, v = mirando(ALZA)
    a, b = q @ u, q @ v
    r = np.hypot(a, b)
    c = tonos(r, (0.0, (255, 255, 255)), (0.55, (196, 252, 255)), (1.05, (104, 226, 252)), (1.5, (36, 150, 226)))
    c = tono(c, (60, 176, 238), 0.55 * (np.abs((np.arctan2(b, a) / (2 * np.pi) + r * 0.9) % 1 - 0.5) < 0.16) * suave(0.35, 0.6, r))
    return np.where((np.hypot(a + 0.42, b + 0.45) < 0.30)[..., None], 255.0, c)


def _llama(a, b):
    """La llama dorada que rodea la perla: siete lenguas, la de en medio más alta."""
    r, g = np.hypot(a, b), np.degrees(np.arctan2(a, b))
    k = np.clip(np.round(g / 34), -3, 3)
    d = np.abs(g - 34 * k + 7 * np.sign(k) * np.clip((r - 2) / 2, 0, 1)) / 17
    alto = 1.9 + (2.3 - 0.35 * np.abs(k)) * np.clip(1 - d, 0, 1) ** 0.8
    hay = (r < alto) & (np.abs(g) < 122) | (r < 1.9)
    t = r / np.maximum(alto, 0.1)
    return tonos(t, (0.45, (255, 206, 84)), (0.68, (255, 170, 44)), (0.88, (244, 104, 30)), (1.0, (206, 44, 30))), hay, np.ones((*a.shape, 1)) * (0, 0.9, 0.45)  # alumbrada como si mirase hacia arriba: por detrás también arde


def _ojo(c, n, s):
    """Un ojo saltón: el blanco, el iris de oro y la pupila, con el borde negro y dorado y, por detrás, el párpado verde. @param s hacia qué lado queda la nuca, visto de frente"""
    u, v = mirando(n)

    def pinta(P, N, W):
        a, b = ((P - c) @ u) * s, -((P - c) @ v)
        x, y, h = a + 0.30, b - 0.02, (c - P) @ n  # h, lo que hay desde el frente del ojo hacia atrás
        k = tonos(b, (-1.9, (206, 196, 206)), (-0.3, (252, 250, 244)), (1.2, (255, 255, 255)))
        i = np.hypot(x, y)
        k = np.where((i < 1.12)[..., None], tonos(y, (-1.0, (255, 232, 96)), (0.1, (246, 160, 32)), (1.0, (188, 74, 16))), k)
        k = np.where((np.abs(i - 1.14) < 0.11)[..., None], np.array((60, 20, 12), float), k)
        k = np.where((i < 0.62)[..., None], np.array((20, 12, 20), float), k)
        k = np.where((np.hypot(x - 0.34, y - 0.44) < 0.34)[..., None] | (np.hypot(x + 0.40, y + 0.46) < 0.17)[..., None], 255.0, k)
        k = np.where((h > 1.30)[..., None], np.array((24, 14, 22), float), k)
        k = np.where((h > np.where((b > 0.5) & (a < 0.9), 1.30, 1.72))[..., None], np.array((240, 168, 48), float) * (0.8 + 0.25 * np.clip(N[..., 1:2], 0, 1)), k)
        return np.where((h > 2.45)[..., None], np.array((16, 128, 112), float) * (0.82 + 0.34 * N[..., 1:2]), k), np.zeros(len(P), bool)

    return pinta


def _dientes(n, arriba):
    """Una fila de dientes en punta, con su encía. @param n cuántos caben @param arriba si son los de arriba, que apuntan hacia abajo"""
    def pinta(w, t):
        y = (1 - w) / 2 if arriba else (1 + w) / 2  # de 0, en la encía, a 1, en la punta
        u = np.abs(t * n % 1 - 0.5) * 2
        hay = (u < 1.04 * np.clip(1 - y, 0, 1) ** 0.7) & (np.abs(t - 0.5) < 0.5 - arriba / n) | (y < 0.24)  # los dos de la comisura no: los taparía la mejilla a medias
        return np.where((y < 0.24)[..., None], np.array((206, 46, 68), float), tonos(y, (0.2, (226, 206, 176)), (0.5, (255, 250, 234)), (1.0, (255, 255, 252))) * (0.94 - 0.26 * u)[..., None]), hay & (y > 0), np.ones((*y.shape, 1)) * (0, 0.6, 0.8)  # alumbrados como si mirasen algo hacia arriba, para que se vean blancos

    return pinta


def _carrillo(s):
    """La tela oscura que cuelga por dentro de la encía y tapa la comisura. @param s de qué lado"""
    def pinta(a, b):
        t = (3.3 + s * a) / 6.6  # de 0, en la garganta, a 1, hacia el morro
        return tonos(t, (0.0, (44, 4, 16)), (1.0, (120, 18, 38))), b > 0.35 - 1.8 * np.clip(t, 0, 1)

    return pinta


def _flecos(m, *a, **k):
    """Como los del molde, pero para lo que cuelga: el juego los alumbra según hacia donde miran y no según hacia donde crecen, que es hacia abajo y quedaría a oscuras."""
    n = len(m.liso.caras)
    m.flecos(*a, **k)
    for q in m.liso.caras[n:]:
        q["hacia"] = np.tile(unitario(np.cross(q["v"], q["u"]) * (1, 0, 1)), (2, 2, 1))


# --- La cabeza -----------------------------------------------------------------------------------------------------------------
def cabeza(px=3.85):
    """La cabeza, en cinco piezas: ella, la mandíbula, los dos bigotes y la melena con las orejas."""
    pelo, barba, cejas, colores = paleta()
    m = Talla(colores, px, hondo=4.0)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    m.pon(m.bola((0, 1.0, -0.4), (5.0, 4.7, 5.0)), "cara", 0, "cabeza")
    m.pon(m.bloque((0, 0.7, -6.3), (3.5, 2.2, 4.0), 1.5), "cara", 1.6, "cabeza")
    m.pon(m.bola((0, 2.0, -9.2), (2.8, 1.5, 1.5)), "cara", 0.7, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 2.3, 0.2, -8.5), (1.9, 1.7, 2.1)), "cara", 0.6, "cabeza")
        m.pon(m.bola((s * 3.9, 0.2, -2.1), (2.0, 2.3, 2.6)), "cara", 0.8, "cabeza")
        m.pon(m.bola((s * 2.9, 4.2, -2.6), (2.3, 1.7, 2.4)), "cara", 0.8, "cabeza")
    with m.en(QUIJADA, ABIERTA):
        m.pon(m.bloque((0, -1.7, -4.4), (3.2, 1.2, 4.4), 0.8), "quijada", 0, "mandibula")
        m.pon(m.bola((0, -1.7, -7.8), (2.9, 1.4, 2.3)), "quijada", 0.7, "mandibula")
        m.quita(m.bloque((0, 0.5, -4.4), (5.0, 1.0, 8.0), 0.1), 0.2, "mandibula")
    # --- La cara -------------------------------------------------------------------------------------------------------------------
    m.pieza("cabeza", eje["cabeza"], (0, 1, -2))
    m.funda("cabeza", [(0, 1.2, 4.6), (0, 0.8, -10.9)], 10, (0.10, 0.30, 0.48, 0.66, 0.82, 0.95), puntas="ab", desde=18)
    for s in (1, -1):
        n = MIRA * (s, 1, 1)
        c, _ = m.toca({"cabeza"}, OJO * (s, 1, 1) + n * 12, -n)
        ojo = _ojo(c + n * 1.2, n, -s)
        m.tronco(c - n * 1.1, c + n * 1.2, 2.3, 1.45, "diente", 8, f"ojo{s}", px=px * 1.3, como=ojo)
        m.tronco(c - n * 2.9, c - n * 1.1, 1.3, 2.3, "diente", 8, f"parpado{s}", tapas="", como=ojo)
        l, r = [(s * 1.2, 5.4, -6.2), (s * 3.3, 7.2, -5.6), (s * 5.7, 7.7, -3.9), (s * 7.6, 9.4, -2.0)], (0.4, 1.05, 0.9, 0.1)
        cejas.mechon(l, r, 3, 0.2)
        m.cuerno(l, r, "ceja", 3, 4, puntas="", parte=f"ceja{s}", desde=90)
        m.tronco((s * 1.55, 2.5, -9.6), (s * 1.9, 2.95, -11.2), 1.15, 0.9, "nariz", 6, f"nariz{s}")
        m.cuerno([(s * 2.1, 4.6, 1.2), (s * 3.5, 8.8, 3.2), (s * 3.6, 11.9, 6.2), (s * 5.3, 13.9, 9.2)], (1.4, 1.2, 0.85, 0.1), "cuerno", 5, 5, puntas="", parte=f"cuerno{s}")
        m.cuerno([(s * 3.4, 8.8, 3.2), (s * 5.8, 10.8, 1.8)], (0.8, 0.1), "cuerno", 3, 2, puntas="", curvo=False, parte=f"punta{s}")
        m.cuerno([(s * 2.5, -1.0, -9.6), (s * 2.7, -4.0, -10.2)], (0.8, 0.1), "diente", 3, 2, puntas="", curvo=False, parte=f"colmillo{s}", arriba=(0, 0, -1), desde=90)
        m.lamina((s * 2.9, -2.9, -3.9), (s, 0, 0), 6.6, 3.8, _carrillo(s), px=px, dos=True)
    m.lamina(PERLA - ALZA * 0.9 + (0, 0.9, 0), ALZA, 9.8, 9.8, lambda a, b: _llama(a * 0.86, (b + 0.9) * 0.86), px=px, dos=True, brillo=0.2)
    m.tronco(PERLA - ALZA * 0.3, PERLA + ALZA * 0.5, 1.6, 1.45, "perla", 7, "perla", tapas="")
    m.tronco(PERLA + ALZA * 0.5, PERLA + ALZA * 1.2, 1.45, 0.75, "perla", 7, "perla")
    labio = [(3.5, -1.55, -1.4), (3.75, -1.55, -7.6), (2.5, -1.55, -10.1), (-2.5, -1.55, -10.1), (-3.75, -1.55, -7.6), (-3.5, -1.55, -1.4)]
    m.tira(labio, (0, 1, 0), 1.9, _dientes(17, True), px=px * 1.3, dos=(True, False, False, False, True), brillo=0.3)
    # --- La mandíbula ----------------------------------------------------------------------------------------------------------------
    m.pieza("mandibula", eje["mandibula"])
    with m.en(QUIJADA, ABIERTA):
        m.funda("mandibula", [(0, -1.5, 0.6), (0, -1.5, -10.3)], 8, (0.08, 0.42, 0.74, 0.94), puntas="ab", desde=22.5)
        for l in ([(2.8, 0.2, -2.0), (2.6, 0.2, -7.2), (1.6, 0.2, -9.0)], [(-1.6, 0.2, -9.0), (-2.6, 0.2, -7.2), (-2.8, 0.2, -2.0)]):  # delante no hay: por ahí sale la lengua
            m.tira(l, (0, 1, 0), 1.6, _dientes(6, False), px=px * 1.3, brillo=0.3)
        m.cuerno([(0, -0.5, -1.5), (0, 0.5, -5.0), (0, 0.4, -8.8), (0, -1.3, -11.6)], (1.3, 1.6, 1.45, 0.3), "lengua", 4, 4, puntas="", aplasta=(1.2, 0.42), parte="lengua", desde=45)
        for s in (1, -1):
            m.cuerno([(s * 2.1, -0.8, -8.5), (s * 2.3, 1.9, -9.0)], (0.7, 0.1), "diente", 3, 2, puntas="", curvo=False, parte=f"canino{s}", arriba=(0, 0, -1), desde=90)
        for t in (-1, 0, 1):
            l, r = [(t * 1.5, -1.9, -8.0), (t * 2.1, -4.0, -9.0), (t * 2.7, -6.6 + abs(t) * 0.9, -7.8)], (1.15, 1.15, 0.1)
            barba.mechon([m._p(p) for p in l], r, 3, 0.3)
            m.cuerno(l, r, "barba", 3, 3, puntas="", parte=f"barba{t}", desde=90)
    # --- Los bigotes -------------------------------------------------------------------------------------------------------------------
    for k, s in LADOS:
        m.pieza(f"bigote{k}", eje[f"bigote{k}"])
        m.cuerno([(s * 3.2, 0.7, -8.3), (s * 5.6, -0.8, -9.8), (s * 8.2, -0.2, -9.0), (s * 10.0, 2.0, -6.6), (s * 10.9, 3.1, -3.2), (s * 12.4, 2.2, -0.2)], (0.5, 0.47, 0.42, 0.36, 0.28, 0.05), "bigote", 3, 7, puntas="", parte=f"bigote{k}")
    # --- La melena, con las orejas --------------------------------------------------------------------------------------------------------
    m.pieza("melena", eje["melena"])
    for i, (g, largo, gira) in enumerate(MECHAS):
        va = lambda r, z, de=0.0: (r * math.sin(math.radians(g + de)), 0.8 + r * math.cos(math.radians(g + de)), z)
        l, r = [va(3.4, 0.8), va(5.8 * largo**0.5, 2.8), va(7.0 * largo, 5.4, gira * 0.3), va(9.3 * largo, 7.4 * largo, gira)], (1.6, 2.1, 1.5, 0.1)
        pelo.mechon(l, r, 6, 0.3)
        m.cuerno(l, r, "pelo", 3, 3, puntas="", parte=f"mecha{i}", arriba=(math.sin(math.radians(g)), math.cos(math.radians(g)), 0.01), desde=90, px=px * 0.8)
    for s in (1, -1):
        m.cuerno([(s * 4.2, 2.6, 1.2), (s * 7.2, 4.2, 1.4), (s * 10.0, 5.6, 3.2)], (0.9, 1.9, 0.1), "oreja", 4, 3, puntas="", aplasta=(0.4, 1.0), parte=f"oreja{s}")
    return m


esculpir = cabeza


# --- Los tramos y la cola ------------------------------------------------------------------------------------------------------
#: Se tallan al doble y se encogen al final: los relieves del molde están pensados para cosas más grandes.
AUMENTO = 2
#: Lo que hay de un tramo al siguiente, en píxeles. Las escamas casan de uno a otro.
PASO = 7.84
#: Dónde va, en cada tramo, la mitad del aro dorado.
AROS = 3.2


def _angulo(P):
    """Cuánto queda cada punto de lo alto del lomo, en grados, hacia los lados: negativo, hacia la derecha."""
    return np.degrees(np.arctan2(P[..., 0], P[..., 1]))


def _piel(P, N, borde=True):
    """La tela del cuerpo: escamas de papel, la panza a franjas y, al final de cada tramo, el aro dorado que tapa el principio del siguiente."""
    P = P / AUMENTO
    z, g = P[..., 2], _angulo(P - np.stack((0 * P[..., 2], _sube(P[..., 2]), 0 * P[..., 2]), -1) if not borde else P)
    c, _ = escamas(np.radians(g) * 3.4, z, PASO / 4)
    u = np.abs(g) - 122
    franja = np.abs(z / (PASO / 5) % 1 - 0.5) * 2
    c = np.where((u > 0)[..., None], tono(PANZA, (214, 150, 78), suave(0.60, 0.95, franja)), c)
    c = np.where((np.abs(u) < 5)[..., None], np.array((255, 200, 76), float), c)
    c = c * (1 - 0.62 * suave(-2.0, -4.0, z))[..., None]  # la sombra del tramo de delante
    if not borde:
        return c
    oros = oro(P * 2, N)
    k = np.abs(g / 36 % 1 - 0.5) * 36 / 57.3 * 3.9
    cuenta = np.hypot(k, z - AROS)
    aro = np.where((cuenta < 0.52)[..., None], tono((16, 130, 112), (150, 255, 220), suave(0.45, 0.0, np.hypot(k - 0.12, z - AROS + 0.14))), np.where((cuenta < 0.68)[..., None], np.array((150, 72, 18), float), oros))
    aro = np.where((np.abs(z - AROS + 0.77) < 0.16)[..., None], np.array((120, 10, 22), float), aro)
    c = np.where((z > AROS - 0.92)[..., None], aro, c)
    # La tapa de atrás: el canto del aro y, dentro, el forro de papel plisado, que asoma en las curvas.
    r = np.hypot(P[..., 0], P[..., 1])
    forro = tonos(r, (1.0, (70, 6, 18)), (2.9, (176, 24, 40)), (3.35, (112, 12, 26))) * (1 + 0.26 * np.cos(np.radians(g) * 20))[..., None]
    tapa = np.where((r > 3.35)[..., None], oros, forro)
    return np.where((N[..., 2] > 0.7)[..., None], tapa, c)


def _relieve(P):
    P = P / AUMENTO
    z, g = P[..., 2], np.abs(_angulo(P))
    h = escamas(np.radians(_angulo(P)) * 3.4, z, PASO / 4)[1]
    return np.where(g > 122, 0.5 * np.sqrt(np.abs(np.sin(np.pi * (z / (PASO / 5) + 0.5)))), np.where(z > AROS - 0.92, 0.4, 0.55 * h))


def _cresta(P, N):
    """Una punta de la cresta: verde, más clara hacia arriba y con el filo dorado."""
    return tono(tonos(P[..., 1] / AUMENTO, (3.0, (8, 96, 88)), (5.0, VERDE), (6.8, (120, 240, 190))), (255, 206, 84), suave(0.55, 0.8, np.abs(N[..., 2])))


def _paleta_cuerpo(borde=True):
    return {
        "piel": dict(c=(1, 1, 1), pinta=rebote(lambda P, N: _piel(P, N, borde), 1.0, (1.1, 0.95, 0.75)), bulto=_relieve, brillo=0.35, fino=16, filo=0.3),
        "cresta": dict(c=(1, 1, 1), pinta=_cresta, **LACA),
        "oro": dict(c=(1, 1, 1), pinta=rebote(oro), **DORADO),
    }


def _fleco(m, *puntos):
    """El fleco dorado que cuelga a cada lado de la panza."""
    for s in (1, -1):
        _flecos(m, [(s * x, y, z) for x, y, z in puntos], (s * 0.42, -1, 0), 2.1, lambda b, u: tonos(b, (0.0, (230, 130, 34)), (0.5, (310, 220, 74)), (1.0, (330, 300, 200))), tramos=len(puntos) - 1, mechon=0.62, raiz=0.3, hondo=0.3)


def tramo(px=2.4):
    """Un tramo del cuerpo: una campana de papel que tapa con su aro el principio de la siguiente. La cabeza queda hacia z negativa."""
    m = Talla(_paleta_cuerpo(), px, hondo=4.0)
    m.pieza("tramo", (0, 0, 0))
    with m.en((0, 0, 0), None, AUMENTO):
        m.pon(m.tubo([(0, 0, -6.2), (0, 0, -2.6), (0, 0, 2.1), (0, 0, 3.9)], (2.1, 3.1, 3.5, 3.9)), "piel", 0, "tramo")
        m.quita(m.bloque((0, 0, 8.2), (9, 9, 4)), 0, "tramo")
        m.funda("tramo", [(0, 0, -6.6), (0, 0, 4.4)], 10, [(z + 6.6) / 11 for z in (-6.1, -2.6, AROS - 0.92, 4.18)], puntas="b", desde=18)
        for z in (-2.05, 1.85):
            m.cuerno([(0, 3.0, z - 0.6), (0, 6.7, z + 1.9)], (1.55, 0.1), "cresta", 4, 2, puntas="", curvo=False, aplasta=(0.42, 1.0), parte=f"cresta{z}")
        _fleco(m, (2.42, -1.60, -3.3), (3.05, -2.05, 3.9))
    return m.encoge(AUMENTO)


def _sube(z):
    """Lo que se levanta la cola hacia la punta."""
    return 0.021 * np.clip(z, 0, None) ** 2


def _lengua_de_fuego(w, t):
    """Una lengua de las llamas de la cola, que se retuerce y echa un gancho a un lado. @param w a lo ancho, de -1 a 1 @param t de la raíz a la punta, de 0 a 1"""
    eje, medio = 0.30 * np.sin(t * 5.2) * t, 0.66 * np.clip(1 - t, 0, 1) ** 0.7 * (0.35 + 0.65 * suave(0.0, 0.42, t))
    d = medio - np.abs(w - eje)
    for lado, de, mide in ((-1, 0.20, 0.44), (1, 0.38, 0.40)):  # los ganchos
        q = (t - de) / mide
        d = np.where((q > 0) & (q < 1), np.maximum(d, 0.36 * np.clip(1 - q, 0, 1) ** 0.8 - np.abs(w - eje - lado * (0.25 + 0.62 * np.clip(q, 0, 1) ** 0.8))), d)
    c = tonos(d, (0.0, (255, 226, 112)), (0.10, (255, 190, 56)), (0.13, (8, 104, 92)), (0.28, VERDE), (0.44, (110, 230, 170)), (0.60, (255, 244, 150)))
    return c * 1.15, d > 0


def cola(px=2.2):
    """La cola: se afila, sube un poco y acaba en un abanico de llamas."""
    m = Talla(_paleta_cuerpo(False), px, hondo=4.0)
    m.pieza("cola", (0, 0, 0))
    eje = [(0, _sube(z), z) for z in (-6.2, -2.6, 1.4, 5.0, 8.4, 11.2)]
    with m.en((0, 0, 0), None, AUMENTO):
        m.pon(m.tubo(eje, (2.1, 3.1, 3.0, 2.2, 1.45, 0.9)), "piel", 0, "cola")
        m.funda("cola", eje, 8, (0.02, 0.21, 0.44, 0.66, 0.86, 0.99), puntas="", desde=22.5)
        for z, r in ((-2.05, 1.0), (1.85, 0.9), (5.4, 0.72), (8.5, 0.55)):
            y = _sube(z) + 3.0 * (1 - 0.072 * max(z, 0))
            m.cuerno([(0, y - 0.3, z - 0.6 * r), (0, y + 3.6 * r, z + 1.9 * r)], (1.5 * r, 0.1), "cresta", 4, 2, puntas="", curvo=False, aplasta=(0.42, 1.0), parte=f"cresta{z}")
        _fleco(m, (2.42, -1.60, -3.3), (2.15, -1.15, 3.6), (1.25, 0.55, 7.6))
        fin = np.array((0, _sube(11.0), 11.0))
        m.tronco(fin - (0, 0.4, 0.9), fin + (0, 0.45, 1.0), 1.25, 1.05, "oro", 6, "anilla")
        for k in range(-3, 4):  # las llamas, en abanico: una hacia un lado y la siguiente hacia el otro
            g, h = math.radians(23 * k + 14), math.radians(24 * (1 - 2 * (k % 2)) * (k != 0))
            v = np.array((math.sin(h) * math.cos(g), math.sin(g), math.cos(h) * math.cos(g)))
            fin = fin + np.array((math.cos(h), 0, -math.sin(h))) * 0.08 * np.sign(k)  # las del mismo lado, sin estar en el mismo plano
            m.tira([fin, fin + v * (10.2 - 0.85 * abs(k))], np.cross(v, (math.cos(h), 0, -math.sin(h))) * (1 if k >= 0 else -1), 6.2, _lengua_de_fuego, px=px * 0.85, brillo=0.25)
    return m.encoge(AUMENTO)


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
def figura(molde):
    """La cabeza. Los tramos y la cola no tienen gestos: los lleva el servidor."""
    f = montar("dragon_papel", ESCALA, 1.5, 2.0, HUESOS, molde)
    # Volando no para quieta: cabecea, mastica el aire y, de vez en cuando, castañetea.
    f.marcha("reposo", 5.0, rumbo="quieto", claves=[
        (0, {"mandibula": (0, 0, 0), "cabeza": (0, 0, 0)}),
        (0.16, {"mandibula": (-7, 0, 0), "cabeza": (4, 0, 0)}),
        (0.36, {"mandibula": (6, 0, 0), "cabeza": (-3, 0, 0)}),
        (0.52, {"mandibula": (-5, 0, 0), "cabeza": (1, 0, 0)}),
        (0.60, {"mandibula": (8, 0, 0)}, "golpe"),
        (0.66, {"mandibula": (-4, 0, 0)}),
        (0.72, {"mandibula": (8, 0, 0), "cabeza": (-2, 0, 0)}, "golpe"),
        (1, {"mandibula": (0, 0, 0), "cabeza": (0, 0, 0)}),
    ])
    for h, canal, cuanto, hz, fase in (("cabeza", "gz", 3.5, 0.34, 0), ("cabeza", "gy", 3.0, 0.43, 0.3), ("melena", "gx", 3.0, 0.9, 0), ("melena", "gz", 2.4, 0.63, 0.2), ("melena", "t", 0.018, 0.9, 0.3)):
        f.onda(h, canal, cuanto, hz, fase)
    for k, s in LADOS:
        for canal, cuanto, hz, fase in (("gy", 9 * s, 0.85, 0), ("gz", 8 * s, 0.85, 0.27), ("gx", 5, 1.37, 0.1)):
            f.onda(f"bigote{k}", canal, cuanto, hz, fase + 0.13 * k)
        f.muelle(f"bigote{k}", "gy", giro=-12, tope=18)
    f.muelle("melena", "gz", giro=8, tope=12)
    tiembla = [(0.40 + 0.05 * k, {"mandibula": (-31 + 4 * (k % 2), 0, 0), "cabeza": dict(giro=(21 - 0.7 * k, 0, 2.2 * (-1) ** k), sitio=(0, 0.5, -0.9)), "melena": dict(giro=(7, 0, 0), talla=1.11 - 0.02 * (k % 2))}) for k in range(9)]
    f.gesto("ruge", [
        (0, {}),
        (0.20, {"cabeza": dict(giro=(-13, 0, 0), sitio=(0, -0.3, 0.9)), "mandibula": (9, 0, 0), "melena": dict(giro=(-6, 0, 0), talla=0.93), "bigote0": (0, -16, -10), "bigote1": (0, 16, 10)}, "frena"),
        (0.35, {"cabeza": dict(giro=(22, 0, 0), sitio=(0, 0.6, -1.1)), "mandibula": (-31, 0, 0), "melena": dict(giro=(7, 0, 0), talla=1.12), "bigote0": (-6, 24, 20), "bigote1": (-6, -24, -20)}, "golpe"),
        *tiembla,
        (0.86, {"bigote0": (4, 8, 12), "bigote1": (4, -8, -12)}),
        (0.98, {"cabeza": dict(giro=(-5, 0, 0), sitio=(0, 0, 0.3)), "mandibula": (8, 0, 0), "melena": dict(giro=(-3, 0, 0), talla=0.97), "bigote0": (0, -6, -5), "bigote1": (0, 6, 5)}),
        (1.2, {"cabeza": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "mandibula": (0, 0, 0), "melena": dict(giro=(0, 0, 0), talla=1), "bigote0": (0, 0, 0), "bigote1": (0, 0, 0)}, "rebota"),
    ], marcas={"golpe": 0.35})
    return f
