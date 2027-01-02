"""La Presidenta: la señora que manda en la comunidad desde antes de que hubiera mazmorra. Traje de chaqueta con hombreras, perlas, gafas con cadena, un cardado que no se mueve ni muerta, las actas en una mano y en la otra un mazo de juez."""

import numpy as np

from animador import M
from criaturas.criatura import montar
from criaturas.pelaje import hebras, ruido, suave, tonos
from criaturas.vecinos import HUESO, Taller, anda, apunta, de_pie, habla, junta, pano, puno_huesudo
from escultor import giro

D, I = -1, 1  # su derecha, donde lleva el mazo, y su izquierda


def tweed(P, N):
    c = pano((232, 78, 142), (196, 40, 108), (142, 22, 80), 1)(P, N)
    return c * (0.93 + 0.13 * ((np.floor(P[..., 0] * 2.2 + P[..., 2] * 2.2) + np.floor(P[..., 1] * 2.2)) % 2))[..., None]


def lacado(P, N):
    """El cardado: mechones peinados hacia arriba y hacia atrás, tiesos de laca."""
    r = 0.55 * hebras(P - (0, 30, 0), (0.0, 0.75, 0.66), 0.75, 7.0, 3) + 0.45 * ruido(P, 2.6, 2, 5)
    return tonos(r + 0.012 * (P[..., 1] - 30), (0.24, (132, 104, 170)), (0.5, (184, 156, 214)), (0.78, (232, 214, 244)))


def enaguas(P, N):
    """Por debajo de la falda: una puntilla y el forro, plisado, que se pierde en la sombra."""
    r, a = np.hypot(P[..., 0], P[..., 2] + 0.2), np.arctan2(P[..., 0], P[..., 2] + 0.2)
    pliegue = np.sin(a * 20)
    c = tonos(r + 0.22 * pliegue, (0.8, (62, 18, 50)), (2.4, (150, 42, 104)), (3.45, (206, 74, 150)), (3.55, (255, 244, 234)), (4.6, (255, 250, 240)))
    return c * (0.84 + 0.16 * pliegue)[..., None]


PALETA = {
    **HUESO,
    "ojo": dict(c=(52, 226, 206), luz=True), "brasa": dict(c=(214, 255, 244), luz=True),
    "traje": dict(c=(1, 1, 1), pinta=tweed, filo=0.5),
    "ribete": dict(c=(248, 236, 212), pinta=lambda P, N: 0.82 + 0.24 * (np.sin((P[..., 0] + P[..., 1] + P[..., 2]) * 5.5) > -0.2), filo=0.4),
    "blusa": dict(c=(88, 48, 122), pinta=lambda P, N: 0.84 + 0.3 * ruido(P, (0.6, 2.4, 0.6), 2, 6), filo=0.3),
    "forro": dict(c=(1, 1, 1), pinta=enaguas),
    "perla": dict(c=(244, 234, 222), brillo=0.55),
    "pelo": dict(c=(1, 1, 1), pinta=lacado, bulto=lambda P: 0.2 * np.sin(np.arctan2(P[..., 0], P[..., 1] - 27.5) * 15 + 0.35 * P[..., 2]) * suave(3.6, 1.0, P[..., 2]), brillo=0.3, filo=0.6),
    "ceja": dict(c=(66, 34, 92)), "sombra": dict(c=(164, 112, 214), filo=0.3), "carmin": dict(c=(214, 26, 66), brillo=0.5, filo=0.3),
    "charol": dict(c=(128, 18, 70), pinta=lambda P, N: 0.9 + 0.2 * ruido(P, 1.2, 2, 7), brillo=0.9, filo=0.8),
    "suela": dict(c=(250, 206, 92), metal=0.3, filo=0.3),
    "caoba": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(hebras(P, (0.1, 0.2, 1), 0.7, 6.0, 9), (0.25, (84, 30, 22)), (0.55, (138, 56, 34)), (0.85, (186, 92, 52))), brillo=0.5, filo=0.7),
    "mango": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(hebras(P, (0, 1, 0.05), 0.5, 7.0, 10), (0.25, (84, 30, 22)), (0.55, (138, 56, 34)), (0.85, (186, 92, 52))), brillo=0.4, filo=0.6),
    "carton": dict(c=(40, 98, 190), pinta=lambda P, N: 0.84 + 0.3 * ruido(P, 1.4, 3, 12), brillo=0.25, filo=0.7),
    "papel": dict(c=(246, 240, 222)),
}

MANO_A, MANO_B = (-8.8, 16.8, -5.0), (3.4, 16.2, -5.2)
AL_HOMBRO = apunta((-0.2, 0.84, 0.50), (0, 0.5, -0.86))
HUESOS = {
    "cuerpo": (None, (0, 0, 0)),
    "cadera": ("cuerpo", (0, 14.8, 0.4)),
    "torso": ("cadera", (0, 15.8, 0.4)),
    "cabeza": ("torso", (0, 25.2, -0.8)),
    "mandibula": ("cabeza", (0, 27.3, -2.0)),
    "cardado": ("cabeza", (0, 30.4, 0.4)),
    "gafas": ("cabeza", (0, 29.1, -5.2)),
    "brazo_a": ("torso", (-5.3, 22.6, 0.2)), "ante_a": ("brazo_a", (-8.4, 17.2, 1.7)), "mano_a": ("ante_a", MANO_A), "mazo": ("mano_a", MANO_A),
    "brazo_b": ("torso", (5.3, 22.6, 0.2)), "ante_b": ("brazo_b", (7.9, 16.9, 1.2)), "mano_b": ("ante_b", MANO_B), "carpeta": ("mano_b", MANO_B),
    "falda": ("cadera", (0, 14.6, 0.4)),
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {"muslo": ("cadera", (s * 1.9, 14.6, 0.4)), "cana": (f"muslo{k}", (s * 1.8, 9.0, -1.7)), "pie": (f"cana{k}", (s * 1.9, 3.3, 0.5))}.items()},
}


def esculpir(px=4.7):
    m = Taller(PALETA, px)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    # --- La chaqueta: cintura de avispa y hombreras --------------------------------------------------------------------------------
    m.pon(m.bola((0, 17.2, 0.4), (2.9, 3.4, 2.3)), "traje", 0, "torso")
    m.pon(m.bola((0, 20.9, 0.0), (3.9, 3.1, 2.9)), "traje", 1.6, "torso")
    m.pon(m.tubo([(-5.0, 23.0, 0.2), (0, 23.0, 0.3), (5.0, 23.0, 0.2)], (1.3, 1.5, 1.3)), "traje", 1.2, "torso")
    m.pon(m.bola((0, 13.2, 0.5), (4.4, 2.6, 3.9)), "traje", 1.2, "torso")
    for s in (D, I):
        m.pon(m.bloque((s * 5.5, 23.9, 0.2), (2.0, 1.0, 2.3), 0.8, giro(z=s * 9)), "traje", 0.7, "torso")
    m.quita(m.bloque((0, 10.4, 0), (9, 2.0, 9)), 0, "torso")
    m.tinta(m.tubo([(0, 19.0, -3.4), (0, 24.8, -2.0)], (0.3, 2.3)), "blusa", "torso")
    for s in (D, I):
        m.tinta(m.bloque((s * 2.5, 15.2, -2.6), (1.15, 0.24, 2.0)), "ribete", "torso")
    m.tinta(m.bloque((0, 15.4, -3.5), (0.2, 3.2, 2.0)), "ribete", "torso")
    m.tinta(m.bloque((0, 12.6, 0), (9, 0.42, 9)), "ribete", "torso")
    for y, z in ((18.0, -2.2), (16.1, -2.2)):
        m.pon(m.bola((-0.75, y, z), 0.6), "oro", 0, "torso")
    for t in np.linspace(-1, 1, 8):
        m.pon(m.bola((2.3 * np.sin(t * 1.45), 24.0 - 3.2 * np.cos(t * 1.45), -0.6 - 2.8 * np.cos(t * 1.25)), 0.56), "perla", 0, "torso")
    m.pon(m.bola((-3.0, 21.9, -2.5), (0.7, 0.7, 0.5)), "oro", 0, "torso")
    m.tinta(m.bola((-3.0, 21.9, -3.0), (0.36, 0.36, 0.5)), "ojo", "torso")
    m.pieza("torso", eje["torso"])
    m.funda("torso", [(0, 11.4, 0.4), (0, 17, 0.4), (0, 25.2, 0.2)], 12, (0.08, 0.24, 0.42, 0.62, 0.79, 0.885, 0.97), puntas="ab", arriba=(0, 0, -1))
    # --- La falda y las piernas ------------------------------------------------------------------------------------------------------
    m.pon(m.disco((0, 13.6, 0.4), 3.4, 1.4, 0.8), "traje", 0, "falda")
    m.pon(m.disco((0, 11.6, -0.1), 4.4, 1.0, 0.3), "traje", 1.4, "falda")
    m.pon(m.disco((0, 9.0, -0.3), 5.0, 1.3, 0.2), "traje", 1.4, "falda")
    m.tinta(m.bloque((0, 8.4, 0), (9, 0.75, 9)), "ribete", "falda")
    m.tinta(m.disco((0, 7.8, 0), 4.6, 0.6), "forro", "falda")
    m.pieza("falda", eje["falda"])
    m.funda("falda", [(0, 15.4, 0.4), (0, 7.6, 0.0)], 10, (0.04, 0.36, 0.88), puntas="b", arriba=(0, 0, -1))
    for k, s in ((0, 1), (1, -1)):
        c, p = eje[f"cana{k}"], eje[f"pie{k}"]
        m.pieza(f"cana{k}", c)
        m.cuerno([c + (0, 0.9, 0.5), c + (0, -0.3, 0), c + (0, -2.7, 0.95), p + (0, 0.2, 0)], (0.7, 1.05, 0.55, 0.74), "hueso", 5, 4, puntas="a", parte=f"cana{k}", arriba=(0, 0, -1))
        q = lambda x, y, z: (p[0] + s * x, y, p[2] + z)
        m.pon(m.tubo([p + (0, 0.5, 0), q(0, 2.6, 0.4)], (0.8, 0.95)), "hueso", 0, f"pie{k}")
        m.pon(m.curva([q(0, 2.5, 0.9), q(0, 2.1, -1.2), q(0.15, 1.1, -3.8), q(0.2, 0.55, -6.2)], (1.05, 0.95, 1.12, 0.35)), "charol", 0.4, f"pie{k}")
        m.tinta(m.bola(q(0.05, 3.2, -1.3), (0.72, 1.3, 1.7), giro(x=-24)), "hueso", f"pie{k}")
        m.quita(m.bloque(q(0, -2, -2), (5, 2.0, 9)), 0, f"pie{k}")
        m.quita(m.bola(q(0, -0.6, -0.3), (3, 1.9, 2.3)), 0.2, f"pie{k}")
        m.tinta(m.bloque(q(0, 0, -5), (4, 0.3, 4.5)), "suela", f"pie{k}")
        m.pieza(f"pie{k}", p)
        m.funda(f"pie{k}", [q(0, 2.6, 2.4), q(0, 2.1, -1.0), q(0.15, 1.0, -3.8), q(0.2, 0.55, -6.8)], 5, (0.06, 0.3, 0.52, 0.75, 0.95), puntas="ab", arriba=(0, 1, 0), desde=90)
        m.cuerno([q(0, 1.9, 1.3), q(0, 0.05, 1.7)], (0.62, 0.34), "charol", 4, 2, puntas="b", parte=f"tacon{k}", curvo=False, desde=45)
    # --- Los brazos ---------------------------------------------------------------------------------------------------------------------
    for n, s in (("a", D), ("b", I)):
        h, c, p = eje[f"brazo_{n}"], eje[f"ante_{n}"], eje[f"mano_{n}"]
        u = (p - c) / np.linalg.norm(p - c)
        m.pon(m.tubo([h, (h + c) / 2, c], (1.65, 1.5, 1.35)), "traje", 0, f"brazo_{n}")
        m.pon(m.tubo([c, c + u * 4.4], (1.35, 1.45)), "traje", 0, f"ante_{n}")
        m.tinta(m.tubo([c + u * 4.3, c + u * 7], 2.2), "ribete", f"ante_{n}")
        m.pieza(f"brazo_{n}", h)
        m.funda(f"brazo_{n}", [h + (-s * 0.5, 2.3, 0), h, c, c + (c - h) * 0.22], 6, (0.05, 0.25, 0.62, 0.95), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"ante_{n}", c)
        m.funda(f"ante_{n}", [c - u * 1.8, c + u * 6.6], 6, (0.04, 0.22, 0.68, 0.87), puntas="ab", arriba=(0, 1, 0))
        m.cuerno([c + u * 4.8, c + u * 6.9], (0.72, 0.66), "hueso", 5, 2, puntas="", curvo=False, parte=f"muneca_{n}")
    # La izquierda sujeta las actas y señala con el índice.
    with m.en(eje["mano_b"], giro(y=32)):
        m.pon(m.bloque((0.1, 0, 0.3), (0.95, 1.5, 1.3), 0.55), "hueso", 0, "mano")
        for y in (0.15, -0.85, -1.7):
            m.pon(m.tubo([(-0.6, y, -0.7), (-0.2, y, -1.9), (1.2, y, -1.9), (1.5, y, -0.7)], (0.5, 0.58, 0.5, 0.42)), "hueso", 0.1, "mano")
        for y in (-0.35, -1.28):
            m.tinta(m.bloque((0.4, y, -1.9), (2, 0.1, 1.2)), "negro", "mano")
        m.funda("mano", [(0.3, -2.5, -0.3), (0.3, 1.7, -0.3)], 7, (0.06, 0.45, 0.94), puntas="ab", arriba=(0, 0, -1), px=4.6)
        m.cuerno([(-0.3, 1.1, -0.9), (-0.5, 1.9, -2.8), (-0.6, 2.2, -4.6)], (0.56, 0.48, 0.42), "hueso", 4, 3, puntas="", parte="indice")
        m.cuerno([(-0.6, 2.2, -4.5), (-0.64, 2.28, -5.5)], (0.45, 0.12), "carmin", 4, 2, puntas="B", parte="una", curvo=False)
    # --- El mazo, boca abajo: la cabeza mira al suelo y en la figura se lo echa al hombro -------------------------------------------------
    m.pieza("mazo", eje["mazo"])
    with m.en(eje["mazo"], giro(z=180)):
        puno_huesudo(m, "puno", 0.8, s=1, px=4.6)
    with m.en(eje["mazo"]):
        m.torno([(-12, 0.95), (-10.2, 0.7), (-3, 0.8), (3.1, 0.75)], "mango", lados=6)
        m.torno([(2.9, 0.9), (3.9, 1.25), (5.0, 0.2)], "oro", lados=6, tapas="a")
        m.torno([(-5.4, 2.7), (-4.8, 3.45), (-3.1, 3.45), (-2.8, 3.0), (2.8, 3.0), (3.1, 3.45), (4.8, 3.45), (5.4, 2.7)], "caoba", (0, -14, 0), giro(x=90), 8, "ab", pinta=banda)
    # --- Las actas -----------------------------------------------------------------------------------------------------------------------
    m.pieza("carpeta", eje["carpeta"])
    g = giro(x=8, y=14, z=-7)
    c = eje["carpeta"] + (1.9, 4.3, 0.2)
    m.caja(c, (3.3, 4.3, 0.55), "carton", g, pinta={"n": cubierta, "s": lomo, "o": canto, "a": canto, "b": canto})
    m.estampa(c + g @ np.array((0, 1.2, -0.6)), g @ np.array((-1, 0, 0)), g @ np.array((0, -1, 0)), 5.25, 3.0, etiqueta, "papel", False, px=8)
    m.estampa(c + g @ np.array((-0.6, 4.6, 0.1)), g @ np.array((-1, 0.1, 0)), g @ np.array((-0.1, -1, 0)), 4.6, 2.6, hoja, "papel", px=5)
    # --- La calavera, maquillada -------------------------------------------------------------------------------------------------------------
    with m.en((0, 29.3, -2.2), None, 0.74):
        m.pon(m.bola((0, 1.8, 1.4), (3.8, 3.6, 4.1)), "hueso", 0, "cabeza")
        m.pon(m.bloque((0, -0.5, -0.9), (2.7, 2.6, 2.0), 1.3), "hueso", 1.5, "cabeza")
        m.pon(m.bloque((0, -2.9, -1.7), (1.75, 1.4, 1.5), 0.8), "hueso", 1.0, "cabeza")
        for s in (D, I):
            m.pon(m.bola((s * 2.85, -1.3, -1.6), (1.15, 0.8, 1.5), giro(y=-s * 25)), "hueso", 0.7, "cabeza")
            m.quita(m.bola((s * 3.4, -3.2, -1.1), (1.35, 1.3, 2.2)), 0.7, "cabeza")
            m.quita(m.bola((s * 1.72, 0.0, -2.9), (1.45, 1.45, 1.6)), 0.3, "cabeza")
            m.tinta(m.bola((s * 1.72, 0.0, -2.6), (1.7, 1.65, 1.9)), "negro", "cabeza")
            m.pon(m.bola((s * 1.66, -0.2, -1.8), 1.08), "ojo", 0, "cabeza")
            m.tinta(m.bola((s * 1.6, -0.25, -2.6), (0.5, 0.6, 1.0)), "brasa", "cabeza")
            m.pon(m.tubo([(s * 0.35, 1.0, -3.0), (s * 1.7, 1.15, -3.0), (s * 3.2, 0.75, -1.9)], (0.5, 0.66, 0.6)), "sombra", 0.25, "cabeza")  # los párpados, a media asta
            m.tinta(m.curva([(s * 0.5, 2.15, -3.4), (s * 1.8, 2.75, -3.0), (s * 3.2, 1.9, -1.8)], 0.34), "ceja", "cabeza")
            m.quita(m.bola((s * 0.4, -1.7, -3.2), (0.4, 0.7, 0.9), giro(z=s * 14)), 0.15, "cabeza")
            m.tinta(m.bola((s * 0.4, -1.7, -2.8), (0.46, 0.78, 1.1), giro(z=s * 14)), "negro", "cabeza")
        m.tinta(m.bloque((0, -3.9, -2.3), (1.9, 0.9, 1.7)), "diente", "cabeza")
        for x in (-1.05, -0.35, 0.35, 1.05):
            m.tinta(m.bloque((x, -4.2, -2.7), (0.09, 0.6, 1.2)), "negro", "cabeza")
        for s in (D, I):  # los labios, en corazón
            m.tinta(m.tubo([(0, -3.0, -3.2), (s * 0.7, -2.75, -3.2), (s * 1.7, -3.5, -2.3)], (0.42, 0.5, 0.3)), "carmin", "cabeza")
        m.pon(m.curva([(-2.35, -4.6, 1.4), (-1.9, -4.9, -1.0), (0, -5.2, -2.5), (1.9, -4.9, -1.0), (2.35, -4.6, 1.4)], (0.75, 0.9, 1.05, 0.9, 0.75)), "hueso", 0, "mandibula")
        m.pon(m.bola((0, -5.8, -2.5), (1.0, 1.0, 0.95)), "hueso", 0.7, "mandibula")
        m.pon(m.curva([(-1.5, -4.75, -2.3), (0, -4.95, -3.1), (1.5, -4.75, -2.3)], (0.3, 0.52, 0.3)), "carmin", 0.1, "mandibula")
        m.tinta(m.bola((0, -3.9, -0.1), (1.8, 1.1, 2.3)), "negro", "mandibula")
        m.pieza("cabeza", eje["cabeza"])
        m.funda("cabeza", [(0, -5.0, 0.0), (0, -0.5, 0.8), (0, 4.0, 1.4)], 12, (0.035, 0.15, 0.3, 0.44, 0.6, 0.845), puntas="a", arriba=(0, 0, -1), px=6)
        m.pieza("mandibula", eje["mandibula"])
        m.funda("mandibula", [(0, -7.0, -1.9), (0, -4.3, -1.0)], 8, (0.05, 0.34, 0.68, 0.97), puntas="ab", arriba=(0, 0, -1), px=6)
        for s in (D, I):
            m.cuerno([(s * 2.25, -4.9, 1.0), (s * 2.6, -1.8, 1.5)], (0.8, 0.65), "hueso", 4, 2, puntas="", parte=f"rama{s}", aplasta=(0.6, 1.2), curvo=False, px=5)
    m.pieza("cabeza", eje["cabeza"])
    m.cuerno([(0, 27.0, -0.9), (0, 24.6, -0.4), (0, 22.2, 0.0)], (0.95, 0.85, 0.95), "hueso", 6, 2, puntas="", parte="cuello")
    # --- El cardado ---------------------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 31.4, 0.9), (5.0, 4.0, 4.7)), "pelo", 0, "pelo")
    m.pon(m.bola((0, 33.4, 1.1), (4.3, 3.0, 4.1)), "pelo", 1.4, "pelo")
    m.pon(m.bola((0, 28.4, 2.8), (3.9, 3.4, 2.6)), "pelo", 1.4, "pelo")
    for s in (D, I):
        m.pon(m.bola((s * 4.0, 28.6, 0.7), (1.7, 3.0, 2.8)), "pelo", 1.2, "pelo")
        m.pon(m.curva([(s * 4.3, 27.6, 0.2), (s * 5.0, 26.0, -0.5), (s * 6.7, 26.3, -0.9)], (1.5, 1.2, 0.35)), "pelo", 0.6, "pelo")
    m.quita(m.bola((0, 28.0, -5.0), (3.25, 4.2, 4.0)), 0.5, "pelo")
    m.pon(m.curva([(-4.2, 30.6, -1.8), (-2.2, 32.9, -3.6), (1.4, 33.3, -3.9), (4.3, 31.0, -1.9)], (0.9, 1.35, 1.55, 0.9)), "pelo", 0.5, "pelo")
    m.sueltas.add("pelo")
    m.pieza("cardado", eje["cardado"])
    m.funda("pelo", [(0, 24.6, 1.0), (0, 30, 0.9), (0, 37, 1.0)], 12, (0.09, 0.2, 0.34, 0.5, 0.66, 0.79, 0.9), puntas="ab", arriba=(0, 0, -1), px=3.8)
    # --- Las gafas, con su cadena ------------------------------------------------------------------------------------------------------------------
    m.pieza("gafas", eje["gafas"])
    m.estampa((0, 29.25, -5.15), (-1, 0, 0), (0, -1, 0.06), 7.8, 3.4, montura, "oro", px=7)
    for s in (D, I):
        m.estampa((s * 3.55, 29.75, -2.9), (0, 0, 1), (0, -1, 0), 4.5, 0.5, lambda x, y: (np.ones((*x.shape, 3)) * (226, 172, 58), np.ones(x.shape, bool)), "oro", px=6)
        m.estampa((s * 3.5, 26.3, -3.0), (-1, 0, s * 0.5), (0, -1, 0), 1.6, 5.4, lambda x, y, s=s: cadenita(x * s, y), "oro", px=6)
    return m


def banda(P, N):
    """La caoba de la cabeza del mazo, con sus dos aros de oro."""
    c = tonos(hebras(P, (0, 1, 0.05), 0.7, 6.0, 9), (0.25, (92, 34, 24)), (0.55, (146, 60, 36)), (0.85, (194, 98, 56)))
    oro = (np.abs(P[..., 1]) > 3.0) & (np.abs(P[..., 1]) < 4.9)
    c[oro] = np.array((240, 186, 66)) * (0.86 + 0.24 * ruido(P[oro], 1.2, 2, 8))[:, None]
    return c


def cubierta(P, N):
    """La tapa de cartón, con sus gomas."""
    x, y = -P[..., 0], P[..., 1]
    c = np.ones((len(x), 3)) * (44, 104, 196) * (0.86 + 0.26 * ruido(P, 1.4, 3, 12))[:, None]
    goma = np.abs(np.abs(x) + y * 0.0 - 2.85) < 0.2
    c[goma] = (226, 52, 60)
    return c


def etiqueta(x, y):
    """Lo que pone en la carpeta: ACTAS."""
    c = np.ones((*x.shape, 3)) * (250, 244, 226)
    letras = {"A": (".X.", "X.X", "XXX", "X.X", "X.X"), "C": ("XXX", "X..", "X..", "X..", "XXX"), "T": ("XXX", ".X.", ".X.", ".X.", ".X."), "S": ("XXX", "X..", "XXX", "..X", "XXX")}
    i, f = np.floor(x / 0.25 + 9.5).astype(int), np.floor(y / 0.25 + 4.0).astype(int)
    for n, l in enumerate("ACTAS"):
        for a, fila in enumerate(letras[l]):
            for k, v in enumerate(fila):
                if v == "X":
                    c[(i == n * 4 + k) & (f == a)] = (44, 36, 66)
    c[(np.abs(x) < 2.0) & (f == 7)] = (150, 146, 164)
    c[(np.abs(x) > 2.5) | (np.abs(y) > 1.37)] = (206, 60, 74)
    return c, np.ones(x.shape, bool)


def lomo(P, N):
    x = P[..., 0]
    c = np.ones((len(x), 3)) * (40, 94, 180) * (0.84 + 0.26 * ruido(P, 1.4, 3, 12))[:, None]
    c[np.abs(np.abs(x) - 2.85) < 0.2] = (226, 52, 60)
    return c


def canto(P, N):
    """Entre las tapas asoman los papeles."""
    c = np.ones((len(P), 3)) * (244, 236, 214) * (0.74 + 0.32 * (np.sin(P[..., 2] * 17) > -0.1))[:, None]
    c[np.abs(P[..., 2]) > 0.36] = (40, 94, 180)
    return c


def hoja(x, y):
    c = np.ones((*x.shape, 3)) * (250, 244, 226)
    c[(np.abs(((y + 0.1) / 0.5) % 1 - 0.5) < 0.17) & (np.abs(x) < 1.8)] = (168, 160, 170)
    return c, np.ones(x.shape, bool)


def montura(x, y):
    """Unas gafas de ojo de gato, con los cristales limpios y un destello."""
    X = np.abs(x)
    d = ((X - 1.52) / 1.42) ** 2 + ((y + 0.12 * (X - 1.5)) / 1.16) ** 2
    ala = (X > 2.2) & (X < 3.75) & (np.abs(y + 0.66 + 0.42 * (X - 2.2)) < 0.5 * (3.9 - X) / 1.6 + 0.08)
    aro = ((d > 0.66) & (d < 1.22)) | (ala & (d > 0.66)) | ((X < 0.5) & (np.abs(y + 0.2) < 0.2))
    c = np.ones((*x.shape, 3)) * (246, 192, 70)
    c[y < -0.35] *= 1.06
    c[y > 0.5] *= 0.8
    piedra = np.hypot(X - 2.95, y + 0.95) < 0.22
    c[piedra] = (255, 255, 255)
    brillo = (np.abs((x - np.sign(x) * 1.5) + 0.55 - (-y) * 0.5) < 0.13) & (y < -0.15) & (d < 0.6)
    c[brillo] = (255, 255, 255)
    return np.clip(c, 0, 255), aro | piedra | brillo


def cadenita(x, y):
    """Cuentas de oro que caen de la patilla y se van hacia la nuca. @param x hacia fuera de la cara"""
    donde = 0.45 * np.cos((y + 0.4) * 0.62)
    cuenta = np.hypot(x + donde, ((y / 0.62) % 1 - 0.5) * 0.62) < 0.27
    hilo = np.abs(x + donde) < 0.1
    return np.ones((*x.shape, 3)) * (246, 194, 72), cuenta | hilo


def figura(molde):
    f = montar("presidenta", 1.25, 1.1, 2.85, HUESOS, molde)
    f.huesos["mazo"]["reposo"] = np.array(AL_HOMBRO)
    de_pie(f, HUESOS)
    f.mira("cabeza", 0.75, 25, 45).mira("torso", 0.2, 8, 14)
    f.muelle("cardado", "gx", 95, 3.6, frente=1.5, sube=-4, tope=14).muelle("cardado", "gz", 95, 3.6, lado=2, giro=-5, tope=12)
    f.onda("torso", "gx", 0.8, 0.28, 0, "quieto").onda("mandibula", "gx", 1.0, 0.8, 0.3, "quieto")
    A, B = MANO_A, MANO_B
    c = lambda x=0, y=0, z=0, gx=0, gy=0, gz=0: dict(sitio=(x, y, z), giro=(gx, gy, gz))
    mazo = lambda mano, hacia, cara=(0, 0, -1): {"@mano_a": dict(en=mano), "mazo": apunta(hacia, cara)}
    acta = lambda mano, g=(0, 0, 0): {"@mano_b": dict(en=mano), "carpeta": M(*g)}
    lentes = lambda y=0.0, z=0.0, g=0.0, x=0.0: {"gafas": dict(sitio=(x, y, z), giro=(g, 0, 0))}
    pelo = lambda x, z=0.0, k=1.0: {"cardado": dict(giro=(x, 0, z), talla=k)}
    falda = lambda k, y=0.0, z=0.0: {"falda": dict(giro=(k, y, z), sitio=(0, 0, -0.05 * max(0, k)))}  # se adelanta con las rodillas al agacharse
    nada = {"cadera": c(), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "mandibula": (0, 0, 0), **falda(0), **pelo(0), **lentes(), "@mano_a": dict(en=A), "mazo": M(*AL_HOMBRO), **acta(B)}
    nada["cadera"] = c(0.9, -0.1, 0, 0, 0, 2.6)
    nada["torso"] = (2, 0, -3)
    empuja = lambda y=0.0, z=0.0: acta((4.2, 24.0 + y, -7.0 + z), (8, -14, -72))

    # Niega con la cabeza, se le van cayendo las gafas, se las sube con el dedo y espera dando golpecitos con el tacón.
    golpecito = lambda a: [(a, {"@pie1": dict(sitio=(0, 0.1, 0), giro=(14, 0, 0))}, "frena"), (a + 0.022, {"@pie1": dict(sitio=(0, 0, 0), giro=(0, 0, 0))}, "golpe")]
    f.marcha("reposo", 6.4, rumbo="quieto", claves=junta([
        (0, nada),
        (0.07, {"cabeza": (4, 14, 2), **lentes(-0.1)}), (0.13, {"cabeza": (1, -13, -2), **lentes(-0.5, -0.15, 3), **pelo(0, 3)}), (0.19, {"cabeza": (1, 12, 2), **lentes(-0.9, -0.3, 6), **pelo(0, -3)}), (0.25, {"cabeza": (-3, -6, 0), **lentes(-1.5, -0.5, 9), **pelo(0, 2), "cadera": c(0.7, -0.3, 0, 0, 0, 2)}),
        (0.33, {"cabeza": (-9, 0, 2), **lentes(-1.7, -0.6, 10), **acta((4.6, 21.0, -8.4), (4, -8, -50)), **pelo(0)}),
        (0.40, {"cabeza": (-9, 2, 3), **empuja(-1.4)}), (0.44, {"cabeza": (3, 2, 2), **lentes(0.1, 0, 0), **empuja(0.2, 0.7), **pelo(-4)}, "golpe"), (0.49, {"cabeza": (5, 2, 1), **empuja(0.1, 0.6), **pelo(2)}),
        (0.58, {"cabeza": (4, 8, -2), **acta(B), **lentes(), "cadera": c(-0.6, -0.2, 0, 0, 0, -2.4), "torso": (2, 4, 3), **pelo(0)}),
        (0.72, {"cabeza": (3, 16, -4), "torso": (1, 5, 3)}), (0.86, {"cabeza": (3, 9, 3), "cadera": c(-0.5, -0.3, 0, 0, 0, -2.2)}), (1, nada)],
        *[golpecito(a) for a in (0.62, 0.68, 0.74, 0.80)]), retraso={"cardado": 0.05})
    # Taconea: pasos cortos, un pie delante del otro, y mucha cadera.
    paso = lambda s: {"cadera": c(0.3 * s, -0.9, 0, 0, 9 * s, -2 * s), "torso": (1, -11 * s, 2 * s), "cabeza": (2, 3 * s, 0), **falda(5, 5 * s, 0), "brazo_a": (4 * s, 0, 0), "mazo": tuple(np.array(AL_HOMBRO) * 0 + (3, 0, 0)), **pelo(-2.5)}
    alto = lambda s: {"cadera": c(1.2 * s, 0.15, 0, 0, 0, 5 * s), "torso": (2, 0, -6 * s), "cabeza": (2, 0, 2 * s), **falda(8, 0, -2 * s), "brazo_a": (0, 0, 0), "mazo": (-3, 0, 0), **pelo(2.5, -2 * s)}
    anda(f, "andar", 19, 2.5, [(0, paso(1)), (0.25, alto(1)), (0.5, paso(-1)), (0.75, alto(-1)), (1, paso(1))], alto=0.8, apoyo=0.58, punta=18, bola=4.0, talon=1.7, tobillo=3.3, mete=1.0, patea=(0.4, 1.8), retraso={"cabeza": 0.04, "cardado": 0.06, "mazo": 0.05})
    # Corre a pasitos, echada hacia delante, con el mazo ya en alto y las actas por delante.
    alza = lambda y, k: mazo((-9.6, 20.6 + y, -3.4), (-0.34, 0.74, 0.58 + k), (0, 0.6, -0.8))
    corre = lambda s: {"cadera": c(0.4 * s, -1.2, -0.6, -5, 8 * s, -3 * s), "torso": (-9, -13 * s, 2 * s), "cabeza": (11, 5 * s, 0), "mandibula": (-10, 0, 0), **falda(14, 7 * s, 0), **pelo(-5)}
    vuela = lambda s: {"cadera": c(0.5 * s, 0.1, -0.6, -4, 3 * s, 2 * s), "torso": (-12, -5 * s, -2 * s), "cabeza": (13, 2 * s, 0), "mandibula": (-4, 0, 0), **falda(10, 3 * s, 0), **pelo(5)}
    anda(f, "correr", 25, 4.5, [(0, {**alza(0, 0), **acta((5.0, 18.6, -9.4), (-8, 6, -12))}), (0.15, {**corre(1), **alza(-1.2, 0.1), **acta((4.6, 17.6, -8.8), (-4, 8, -10))}), (0.42, {**vuela(1), **alza(0.8, -0.1), **acta((5.2, 19.4, -10.0), (-12, 4, -14))}),
                                (0.65, {**corre(-1), **alza(-1.2, 0.1), **acta((4.6, 17.6, -8.8), (-4, 8, -10))}), (0.92, {**vuela(-1), **alza(0.8, -0.1), **acta((5.2, 19.4, -10.0), (-12, 4, -14))}), (1, {**alza(0, 0), **acta((5.0, 18.6, -9.4), (-8, 6, -12))})],
         alto=1.2, apoyo=0.37, punta=34, bola=4.0, talon=1.7, tobillo=3.3, mete=0.9, patea=(1.8, 5.2), retraso={"cabeza": 0.02, "cardado": 0.03})
    f.marcha("girarse", 44, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, {"cadera": c(0.9, -0.5, 0, 0, 0, 2), **falda(7)}), (0.25, {"cadera": c(0, -0.1), **falda(8)}), (0.5, {"cadera": c(-0.9, -0.5, 0, 0, 0, -2), **falda(7)}), (0.75, {"cadera": c(0, -0.1), **falda(8)}), (1, {"cadera": c(0.9, -0.5, 0, 0, 0, 2), **falda(7)})], rumbo="giro", alto=1.3)

    # Mazazo: de detrás del hombro a la cabeza del que esté delante.
    f.gesto("ataca", [
        (0, {}),
        (0.11, {"cadera": c(-1.0, -1.0, 1.8, 4, 14, 0), "torso": (11, 18, 4), "cabeza": (-6, -24, 0), "mandibula": (-8, 0, 0), **mazo((-10.6, 22.0, 3.6), (-0.42, 0.45, 0.80), (0, 0.8, -0.5)), **acta((6.0, 19.0, -9.0), (-6, -6, -18)), "@pie0": (0, 1.5, -2.4), **falda(21), **pelo(4)}, "frena"),
        (0.19, {"cadera": c(0, -2.0, -2.2, -3, 0, 0), "torso": (-8, 0, 0), **mazo((-9.0, 21.6, -7.4), (-0.58, 0.62, -0.5), (0, -0.5, -0.7)), "@pie0": (0, 0.2, -5.0), **falda(20)}, "golpe"),
        (0.25, {"cadera": c(0.6, -3.3, -4.4, -6, -12, 0), "torso": (-25, -16, -3), "cabeza": (22, 20, 0), "mandibula": (-24, 0, 0), **mazo((-5.2, 15.2, -13.0), (0.10, -0.20, -0.97), (0, -0.97, 0.2)), **acta((9.6, 17.6, -2.4), (0, -30, -30)), "@pie0": (0, 0, -5.0), **falda(34), **pelo(-15), **lentes(0.9, -0.5, -8)}, "golpe"),
        (0.32, {**mazo((-5.2, 16.6, -12.6), (0.10, 0.02, -0.99), (0, -0.99, 0)), "torso": (-20, -14, -3), **pelo(8), **lentes(0.2, -0.2, 4)}, "frena"),
        (0.44, {"cadera": c(0, -1.6, -2.0, 0, -4, 0), "torso": (-8, -4, 0), **falda(14), "cabeza": (8, 6, 0), "mandibula": (-4, 0, 0), **mazo((-8.6, 18.4, -8.4), (-0.3, 0.70, -0.64), (0, -0.64, -0.7)), **acta((5.0, 17.6, -6.0)), "@pie0": (0, 1.3, -2.6), **pelo(-3), **lentes()}),
        (0.6, {**nada, "@pie0": (0, 0, 0)})],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # «¡Orden!»: se echa el mazo atrás, se pone de puntillas y lo estampa en el suelo; saltan las gafas y el peinado.
    f.gesto("onda", [
        (0, {}),
        (0.14, {"cabeza": (4, 14, 0), "mandibula": (-14, 0, 0)}), (0.26, {"cadera": c(-0.6, -2.0, 0.6, 0, 10, 0), **falda(19), "torso": (-6, 16, 2), "cabeza": (2, -24, 0), "mandibula": (-3, 0, 0), **mazo((-11.0, 15.6, 2.0), (-0.42, -0.10, 0.90), (0, 0.9, 0.1)), **acta((5.6, 17.2, -7.4), (0, -6, -8))}),
        (0.44, {"cadera": c(-0.4, -2.8, 0.8, 0, 12, 0), **falda(27), "torso": (-8, 20, 2), **mazo((-10.8, 13.6, 3.4), (-0.34, -0.45, 0.83), (0, 0.83, 0.45)), "cabeza": (4, -18, 0)}),
        (0.86, {"cadera": c(0, 0.9, 1.8, 6, 2, 0), "torso": (17, 8, 2), "cabeza": (-16, -6, 0), "mandibula": (-16, 0, 0), **mazo((-8.6, 24.2, 1.8), (-0.30, 0.40, 0.87), (0, 0.86, -0.4)), **acta((7.6, 21.4, -8.6), (-10, -12, -34)), "@pie0": dict(sitio=(0, 0.9, -0.5), giro=(-12, 0, 0)), "@pie1": dict(sitio=(0, 0.9, -0.5), giro=(-12, 0, 0)), **lentes(-0.9, -0.3, 6), **pelo(5), **falda(0)}, "frena"),
        *[(0.94 + 0.06 * i, {"torso": (18 + 0.15 * i, 8, 2 + 1.2 * (-1) ** i), "cabeza": (-17, -6, 1.6 * (-1) ** i), **mazo((-8.6 + 0.25 * (-1) ** i, 24.4, 2.2), (-0.28, 0.36 + 0.03 * (-1) ** i, 0.88), (0, 0.86, -0.4)), **pelo(6, 1.6 * (-1) ** i)}) for i in range(5)],
        (1.27, {"cadera": c(0, 1.0, 2.3, 7, 2, 0), "torso": (21, 8, 2), **mazo((-8.4, 24.0, 3.0), (-0.26, 0.20, 0.95), (0, 0.94, -0.2)), "mandibula": (-26, 0, 0)}),
        (1.345, {"cadera": c(0, -1.6, -1.4, 0, 0, 0), "torso": (-6, 0, 0), **falda(24), **mazo((-8.4, 20.8, -7.6), (-0.52, 0.60, -0.60), (0, -0.60, -0.7))}, "golpe"),
        (1.4, {"cadera": c(0, -6.4, -3.4, -8, -4, 0), "torso": (-34, -6, 0), "cabeza": (20, 4, 0), "mandibula": (-6, 0, 0), **mazo((-4.0, 7.8, -13.6), (0.08, -0.17, -0.98), (0, -0.98, 0.17)), **acta((8.4, 13.6, -6.4), (-6, -20, -30)), "@pie0": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "@pie1": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), **pelo(-20, 0, 0.94), **lentes(0.3, -0.3, 0), **falda(58)}, "golpe"),
        (1.49, {"cadera": c(0, -6.9, -3.4, -8, -4, 0), "torso": (-37, -6, 0), "cabeza": (10, 4, 0), **lentes(3.0, -1.6, -26), **pelo(11, 2, 1.04)}, "frena"),
        (1.60, {"cadera": c(0, -6.0, -3.2, -7, -4, 0), "torso": (-31, -6, 0), "cabeza": (16, 4, 0), **lentes(-0.6, -0.4, 6), **pelo(-7, -2, 1.0), **mazo((-4.0, 8.4, -13.4), (0.08, -0.16, -0.98), (0, -0.98, 0.17))}, "golpe"), (1.70, {**pelo(4), **lentes(0.1, 0, 0), "cabeza": (12, 4, 0)}),
        (1.94, {"cadera": c(0, -2.4, -0.8, -2, 0, 0), **falda(24), "torso": (-10, 0, 0), "cabeza": (8, 0, 0), "mandibula": (0, 0, 0), **mazo((-8.8, 15.6, -9.2), (-0.2, 0.45, -0.86), (0, -0.86, -0.45)), **acta((4.6, 16.6, -6.4)), **pelo(-2), **lentes()}),
        (2.25, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # Riñe a los de arriba con el dedo en alto, suelta un mazazo contra el techo y se tapa el peinado con las actas.
    dedo = lambda y, z=0.0: acta((6.4, 26.6 + y, -5.4 + z), (-4, -6, -78))
    f.gesto("derrumbe", [
        (0, {}),
        (0.20, {"cadera": c(0.6, 0.2, 0.6, 2, 0, 2), "torso": (8, -6, 2), "cabeza": (24, 8, 4), "mandibula": (-6, 0, 0), **dedo(0), **lentes(0, 0.1)}),
        *[(0.28 + 0.1 * i, {**dedo(1.5 * (i % 2) - 0.6), "mandibula": (-20 * (i % 2) - 2, 0, 0), "cabeza": (24 + 3 * (i % 2), 8, 4)}) for i in range(5)],
        (0.86, {"cadera": c(-0.6, -2.6, 1.2, 0, 10, 0), **falda(29), "torso": (2, 20, 2), "cabeza": (22, -14, 0), "mandibula": (-4, 0, 0), **mazo((-11.0, 14.6, 1.6), (-0.36, -0.55, 0.75), (0, 0.75, 0.55)), **acta((7.0, 20.0, -8.0), (-4, -8, -40)), **pelo(-3)}),
        (1.12, {"cadera": c(-0.6, -4.2, 1.6, -2, 12, 0), **falda(46), "torso": (-2, 24, 2), "cabeza": (28, -18, 0), **mazo((-10.4, 13.2, 2.4), (-0.28, -0.46, 0.84), (0, 0.84, 0.46))}), (1.27, {"cadera": c(-0.6, -4.6, 1.7, -2, 13, 0), **falda(50), "torso": (-3, 26, 2), **mazo((-10.4, 12.9, 2.8), (-0.28, -0.42, 0.86), (0, 0.86, 0.42))}),
        (1.34, {**mazo((-9.6, 14.6, -6.0), (-0.24, -0.35, -0.9), (0, 0.9, -0.35)), "torso": (4, 6, 0)}, "golpe"),
        (1.4, {"cadera": c(0.4, 1.0, -0.4, 4, -10, 0), **falda(-4), "torso": (17, -14, -4), "cabeza": (22, 10, 0), "mandibula": (-28, 0, 0), **mazo((-6.6, 22.6, -7.6), (-0.10, 0.70, -0.70), (0, 0.7, 0.7)), **acta((9.0, 17.0, -2.0), (0, -30, -30)), "@pie0": dict(sitio=(0, 0.9, -0.5), giro=(-12, 0, 0)), "@pie1": dict(sitio=(0, 0.9, -0.5), giro=(-12, 0, 0)), **pelo(-10, 0, 0.96), **lentes(0.6, -0.2, -8)}, "golpe"),
        (1.48, {**mazo((-6.8, 21.0, -8.0), (-0.12, 0.60, -0.79), (0, 0.79, 0.6)), **pelo(6)}, "frena"),
        (1.66, {"cadera": c(0, -3.9, 1.0, 0, 0, 0), **falda(40), "torso": (-14, 0, 0), "cabeza": (-9, 0, 0), "mandibula": (-10, 0, 0), **mazo((-9.6, 15.4, -5.0), (-0.3, -0.1, -0.94), (0, 0.94, -0.1)), **acta((4.8, 31.0, -5.0), (-88, 74, 0)), "@pie0": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "@pie1": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), **pelo(-4, 0, 0.94), **lentes(-0.3)}),
        (1.78, {"cadera": c(0.3, -4.2, 1.0), "cabeza": (-11, 10, 2), **acta((4.8, 30.4, -5.0), (-82, 74, 0))}), (1.95, {"cabeza": (-4, -12, -2), **acta((4.8, 31.2, -5.0), (-92, 74, 0))}), (2.35, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # «Esta visita no se ha votado en la junta.»: dice que no con el dedo y con la cabeza, y se abraza a las actas.
    no = [(0.36 + 0.13 * i, {**acta((6.6 + 1.7 * (-1) ** i, 24.4, -8.8), (0, -6, -66 - 12 * (-1) ** i)), "cabeza": (3, -11 * (-1) ** i, -3 * (-1) ** i), **pelo(0, 4 * (-1) ** i)}) for i in range(7)]
    f.gesto("presenta", junta([
        (0, {}),
        (0.24, {"cadera": c(1.1, 0.1, 0.4, 0, -4, 3), "torso": (5, -6, -3), "cabeza": (7, 0, 0), **acta((6.0, 23.4, -8.4), (0, -6, -60)), **lentes()}), *no,
        (1.28, {"cadera": c(0.6, -0.6, 0, 0, 0, 2), "torso": (-2, -4, -2), "cabeza": (-5, 0, 0), **acta((5.6, 18.6, -9.6), (-14, 4, -6)), **pelo(0)}),
        (1.42, {"torso": (6, 2, -2), "cabeza": (10, 4, 3), **acta((3.0, 16.4, -5.0), (2, 0, 0)), **pelo(-8), **lentes(0.2)}, "golpe"), (1.54, {**pelo(5), **lentes(), "cabeza": (7, 4, 3)}), (1.68, {**pelo(-2)}), (2.0, nada)],
        habla(0.22, 1.24, 5)), entra=0.14, ondas=0.5, mirada=1.0)
    f.gesto("encaja", [(0, {}), (0.05, {"cadera": c(0, -0.1, 1.3), "torso": (9, -8, 4), "cabeza": (12, 12, -10), "mandibula": (-22, 0, 0), **lentes(1.6, -0.9, -16), **pelo(-14, 8)}, "frena"), (0.15, {"torso": (-4, 3, -2), "cabeza": (-5, -5, 4), "mandibula": (-4, 0, 0), **lentes(-0.4, -0.2, 4), **pelo(9, -5)}), (0.25, {**pelo(-4, 2), **lentes()}),
                       (0.35, {"cadera": c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "mandibula")}, **lentes(), **pelo(0)})], suma=True)
    # Un vahído: el dorso de la mano a la frente, se cae de espaldas, tiesa como una tabla, y los tacones al aire.
    tumba = lambda g, y, z: {"cuerpo": dict(giro=(g, 0, 0), sitio=(0, y, z))}
    piernas = lambda a, b: {"muslo0": (a, 0, 3), "cana0": (-b, 0, 0), "pie0": (-14, 0, 0), "muslo1": (a * 0.8, 0, -3), "cana1": (-b * 1.2, 0, 0), "pie1": (-10, 0, 0)}
    f.gesto("muere", [
        (0, {}),
        (0.14, {"cadera": c(0, 0.3, 1.0, 5, 0, 0), "torso": (12, 4, 4), "cabeza": (16, 10, 12), "mandibula": (-22, 0, 0), **acta((4.2, 28.6, -7.4), (10, -20, -96)), **mazo((-10.6, 17.0, -3.0), (-0.45, 0.72, 0.52), (0, 0.5, -0.86)), **lentes(0.4, -0.2, -6), **pelo(-5)}, "frena"),
        (0.28, {**tumba(8, 0, 0), **piernas(0, 0), "cadera": c(0, 0.2, 0.6, 3, 0, 0), "torso": (8, 0, 2), "cabeza": (12, 6, 8)}),
        (0.60, {**tumba(90, 4.6, -9.5), **piernas(4, 4), "cadera": c(), "torso": (2, 0, 0), "cabeza": (-12, 0, 4), "mandibula": (-8, 0, 0), **acta((11.0, 6.0, 14.0), (70, -20, 0)), **mazo((-12.6, 6.0, 6.0), (-0.45, 0.10, 0.9), (0, 0.9, -0.1)), **pelo(10), **lentes(1.0, -0.4, -10)}, "golpe"),
        (0.70, {**tumba(85, 6.2, -9.5), **piernas(66, 30), "cabeza": (4, 4, 0), "mandibula": (-20, 0, 0), **pelo(-12, 0, 0.95), **lentes(2.4, -1.8, -20), **acta((12.0, 4.6, 14.6), (84, -24, 0)), **mazo((-13.0, 4.0, 6.0), (-0.46, 0.04, 0.89), (0, 0.9, -0.1))}, "frena"),
        (0.84, {**tumba(90, 4.5, -9.5), **piernas(24, 12), "cabeza": (-16, 10, 4), "mandibula": (-10, 0, 0), **pelo(5), **lentes(0.9, -0.1, -4), **acta((12.0, 1.7, 15.0), (90, -26, 0)), **mazo((-13.0, 3.6, 6.0), (-0.46, 0.10, 0.88), (0, 0.9, -0.1))}, "golpe"),
        (1.0, {**piernas(-3, 2), "cabeza": (-17, 16, 6), "mandibula": (-16, 0, 0), **pelo(0), **lentes(1.1, 0.0, -4)}, "golpe")],
        planta=False, entra=0.06, ondas=0, mirada=0)
    return f
