"""El Portero: un gorila de discoteca en el sentido más literal. Piel gris, traje negro que le revienta por las costuras, corbata roja, gafas de sol, pinganillo y un poste dorado con su cordón de terciopelo, que lo mismo le sirve para hacer cola que para deshacerla."""

import math

import numpy as np

from animador import M
from criaturas.criatura import montar
from criaturas.pelaje import ruido, suave, tono, tonos
from criaturas.vecinos import Taller, anda, apunta, codo, de_pie, habla, junta, pano, zapato
from escultor import giro

D, I = -1, 1  # su derecha, donde lleva el poste, y su izquierda


def pellejo(P, N):
    r = 0.6 * ruido(P, 2.4, 3, 31) + 0.4 * ruido(P, 0.6, 2, 32)
    return tonos(r, (0.25, (104, 112, 128)), (0.5, (140, 148, 162)), (0.78, (176, 182, 192)))


def cristal(P, N):
    """Gafas de sol: casi negras, más claras por abajo y con dos destellos."""
    x, y = P[..., 0], P[..., 1]
    c = tonos(suave(0.9, -1.0, y), (0, (22, 22, 34)), (0.7, (44, 46, 78)), (1, (92, 84, 146)))
    c[np.abs(x + y * 0.7 + 0.5) < 0.26] = (236, 246, 255)
    c[np.abs(x + y * 0.7 - 0.25) < 0.11] = (196, 214, 240)
    return c


def cepillo(P, N):
    """El pelo, de punta y cortado a ras: más claro en las puntas."""
    r = ruido(P, (0.34, 2.2, 0.34), 1, 9)
    return tonos(r + 0.1 * suave(33.0, 34.8, P[..., 1]), (0.2, (24, 22, 32)), (0.55, (44, 42, 58)), (0.95, (78, 76, 98)))


PALETA = {
    "piel": dict(c=(1, 1, 1), pinta=pellejo, filo=0.55, brillo=0.12),
    "sombra": dict(c=(84, 88, 106)), "labio": dict(c=(92, 84, 100), filo=0.3),
    "rapado": dict(c=(1, 1, 1), pinta=lambda P, N: tono(pellejo(P, N), (42, 40, 54), np.clip(1.15 * suave(29.2, 33.2, P[..., 1]) + 0.5 * (ruido(P, 0.34, 1, 8) - 0.5), 0, 0.96)), filo=0.15),
    "oreja": dict(c=(1, 1, 1), pinta=lambda P, N: 0.8 * pellejo(P, N), filo=0.15),
    "pelo": dict(c=(1, 1, 1), pinta=cepillo, filo=0.25),
    "gafa": dict(c=(26, 26, 38), brillo=0.6, filo=0.9), "cristal": dict(c=(1, 1, 1), filo=0.35),
    "traje": dict(c=(1, 1, 1), pinta=pano((96, 98, 124), (64, 66, 88), (42, 43, 60), 1), filo=0.8, bulto=lambda P: 0.16 * np.sin(np.arctan2(P[..., 1] - 16.2, P[..., 0]) * 9) * suave(4.6, 0.8, np.hypot(P[..., 0], P[..., 1] - 16.2)) * (P[..., 2] < 0)),
    "raso": dict(c=(1, 1, 1), pinta=pano((70, 70, 96), (46, 46, 66), (30, 30, 46), 2), filo=0.9, brillo=0.5),
    "camisa": dict(c=(255, 255, 255), pinta=lambda P, N: 0.93 + 0.14 * ruido(P, (0.8, 2.0, 0.8), 2, 6), filo=0.3, hondo=0.5),
    "corbata": dict(c=(214, 34, 44), pinta=lambda P, N: 0.84 + 0.24 * ((np.floor((P[..., 1] + P[..., 0]) * 0.9) % 2)), filo=0.5, brillo=0.25),
    "boton": dict(c=(22, 20, 28), brillo=0.6, filo=0.8),
    "charol": dict(c=(38, 36, 48), pinta=lambda P, N: 0.9 + 0.25 * ruido(P, 1.2, 2, 7), brillo=0.9, filo=0.9), "suela": dict(c=(20, 18, 26), filo=0.4),
    "oro": dict(c=(244, 188, 62), pinta=lambda P, N: 0.84 + 0.28 * ruido(P, 1.4, 2, 8), metal=0.5, brillo=0.5, filo=0.8),
    "goma": dict(c=(52, 48, 60), filo=0.5),
    "terciopelo": dict(c=(1, 1, 1), pinta=pano((226, 40, 62), (176, 20, 42), (112, 10, 32), 5), filo=0.6),
    "diente": dict(c=(248, 240, 212), pinta=lambda P, N: 0.9 + 0.15 * ruido(P, 0.7, 2, 4), brillo=0.4, filo=0.4),
    "cable": dict(c=(236, 240, 250)),
}

MANO_A, MANO_B = (-11.8, 13.6, -6.0), (11.6, 11.4, -3.4)
HUESOS = {
    "cuerpo": (None, (0, 0, 0)),
    "cadera": ("cuerpo", (0, 12.6, 0.6)),
    "torso": ("cadera", (0, 13.8, 0.6)),
    "cabeza": ("torso", (0, 26.0, -1.6)),
    "mandibula": ("cabeza", (0, 27.0, -2.4)),
    "hombro_a": ("torso", (-8.6, 24.4, 0.4)), "brazo_a": ("hombro_a", (-8.6, 24.4, 0.4)), "ante_a": ("brazo_a", (-11.6, 17.0, 2.2)), "mano_a": ("ante_a", MANO_A),
    "hombro_b": ("torso", (8.6, 24.4, 0.4)), "brazo_b": ("hombro_b", (8.6, 24.4, 0.4)), "ante_b": ("brazo_b", (11.9, 17.0, 2.2)), "mano_b": ("ante_b", MANO_B),
    "poste": ("cuerpo", MANO_A), "cordon": ("poste", (-11.8, 17.4, -7.4)),
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {"muslo": ("cadera", (s * 3.2, 12.4, 0.6)), "cana": (f"muslo{k}", (s * 4.4, 7.4, -1.9)), "pie": (f"cana{k}", (s * 4.7, 2.8, 0.8))}.items()},
}


def esculpir(px=4.0):
    m = Taller(PALETA, px)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    # --- El tronco: un armario con el traje dos tallas más pequeño ----------------------------------------------------------------------
    m.pon(m.bola((0, 21.4, 0.6), (7.7, 5.4, 4.8)), "traje", 0, "torso")
    m.pon(m.bola((0, 15.2, 0.6), (5.3, 4.4, 4.0)), "traje", 2.4, "torso")
    m.pon(m.tubo([(-6.6, 24.8, 0.6), (0, 26.8, 0.4), (6.6, 24.8, 0.6)], (2.1, 2.9, 2.1)), "traje", 1.8, "torso")
    m.pon(m.bola((0, 12.6, 0.5), (6.3, 2.7, 4.7)), "traje", 1.6, "torso")
    for s in (D, I):
        m.pon(m.bola((s * 3.3, 21.3, -3.0), (3.7, 2.9, 2.3)), "traje", 1.2, "torso")
    m.quita(m.bloque((0, 8.6, 0), (12, 2.0, 12)), 0, "torso")
    m.quita(m.tubo([(0, 9.8, -4.6), (0, 14.8, -4.4)], (2.0, 0.2)), 0.2, "torso")  # los picos de la chaqueta
    m.tinta(m.tubo([(0, 16.6, -6.2), (0, 20.6, -6.6), (0, 27.0, -4.6)], (0.5, 2.9, 3.7)), "camisa", "torso")
    m.tinta(m.tubo([(0, 11.2, -4.4), (0, 15.6, -4.6)], (2.1, 0.3)), "camisa", "torso")  # por debajo del botón se le ven la camisa y el cinturón
    m.tinta(m.bloque((0, 12.5, -4.4), (1.9, 0.55, 1.9)), "boton", "torso")
    m.tinta(m.bloque((0, 12.5, -4.4), (0.7, 0.55, 1.9)), "oro", "torso")
    m.tinta(m.bloque((0, 11.0, -4.4), (2.1, 0.95, 1.9)), "traje", "torso")
    for s in (D, I):
        m.pon(m.curva([(s * 0.7, 16.9, -3.9), (s * 2.9, 20.2, -5.2), (s * 4.0, 23.2, -4.3), (s * 3.1, 26.4, -2.0)], (0.4, 0.85, 1.0, 0.8)), "raso", 0.15, "torso")
        m.tinta(m.bloque((s * 3.4, 14.6, -3.0), (1.3, 0.3, 3.0), 0, giro(z=s * 8)), "raso", "torso")
    m.pon(m.curva([(0, 25.4, -4.3), (0.1, 22.8, -5.9), (0.25, 19.6, -5.9), (0.3, 18.2, -5.2)], (0.5, 0.85, 1.05, 0.3)), "corbata", 0.1, "torso")
    m.pon(m.bola((0, 25.5, -4.6), (0.9, 0.75, 0.7)), "corbata", 0.1, "torso")
    m.pon(m.bola((0.1, 16.2, -3.9), 0.62), "boton", 0, "torso")
    m.tinta(m.bloque((5.3, 21.6, -4.4), (0.9, 0.5, 1.6), 0, giro(z=-10)), "corbata", "torso")
    m.tinta(m.bola((0, 10.8, 3.6), (1.15, 3.4, 3.0)), "camisa", "torso")  # y por detrás se le abren las costuras
    m.tinta(m.bola((0.2, 21.2, 5.4), (0.85, 3.0, 1.6), giro(z=5)), "camisa", "torso")
    for i in range(4):
        m.tinta(m.bloque((0.2, 19.6 + 1.1 * i, 5.4), (1.25 - 0.3 * abs(i - 1.5), 0.13, 1.6), 0, giro(z=14 * (-1) ** i)), "raso", "torso")
    m.pieza("torso", eje["torso"])
    m.funda("torso", [(0, 9.6, 0.4), (0, 16, 0.6), (0, 28.6, 0.4)], 14, (0.07, 0.22, 0.37, 0.52, 0.67, 0.81, 0.91), puntas="ab", arriba=(0, 0, -1))
    # --- Las piernas ------------------------------------------------------------------------------------------------------------------------
    for k, s in ((0, 1), (1, -1)):
        r, c, p = eje[f"muslo{k}"], eje[f"cana{k}"], eje[f"pie{k}"]
        m.pon(m.tubo([r + (0, 0.6, 0), (r + c) / 2, c], (2.7, 2.5, 2.1)), "traje", 0, f"muslo{k}")
        m.pon(m.tubo([c, (c + p) / 2 + (0, 0, 0.3), p + (0, 0.9, -0.1)], (2.1, 2.0, 2.15)), "traje", 0, f"cana{k}")
        zapato(m, f"pie{k}", p, s, 7.4, 2.15, 2.8, 2.8, material="charol", pico=0.72)
        m.pieza(f"muslo{k}", r)
        m.funda(f"muslo{k}", [r + (0, 2.6, 0), r, c, c + (c - r) * 0.3], 7, (0.06, 0.34, 0.66, 0.93), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"cana{k}", c)
        m.funda(f"cana{k}", [c + (c - p) * 0.4, c, p + (0, -0.2, -0.1)], 7, (0.05, 0.3, 0.66, 0.95), puntas="ab", arriba=(0, 0, -1))
    # --- Los brazos ----------------------------------------------------------------------------------------------------------------------------
    for n, s in (("a", D), ("b", I)):
        h, c, p = eje[f"brazo_{n}"], eje[f"ante_{n}"], eje[f"mano_{n}"]
        u = (p - c) / np.linalg.norm(p - c)
        m.pon(m.bola(h + (s * 0.3, 0.2, 0), (3.1, 3.2, 3.1)), "traje", 0, f"brazo_{n}")
        m.pon(m.tubo([h, (h + c) / 2 + (s * 0.3, 0, -0.3), c], (2.7, 2.9, 2.3)), "traje", 1.0, f"brazo_{n}")
        m.pon(m.tubo([c, c + u * 2.6, c + u * 5.6], (2.3, 2.6, 2.1)), "traje", 0, f"ante_{n}")
        m.pon(m.tubo([c + u * 5.0, c + u * 6.3], 1.95), "camisa", 0, f"ante_{n}")
        m.pon(m.tubo([c + u * 5.8, c + u * 8.2], (1.6, 1.5)), "piel", 0, f"ante_{n}")
        m.pieza(f"brazo_{n}", h)
        m.funda(f"brazo_{n}", [h + (-s * 0.6, 4.0, 0), h, c, c + (c - h) * 0.3], 7, (0.07, 0.26, 0.5, 0.74, 0.95), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"ante_{n}", c)
        m.funda(f"ante_{n}", [c - u * 2.7, c, c + u * 7.8], 7, (0.05, 0.3, 0.56, 0.78, 0.98), puntas="ab", arriba=(0, 1, 0))
    m.pieza("mano_a", eje["mano_a"])
    with m.en(eje["mano_a"]):
        manaza(m, "puno", 0.75, px=4.4)
    # La izquierda, abierta: sirve para parar a cualquiera y para apretarse el pinganillo.
    m.pieza("ante_b", eje["ante_b"])
    u = (eje["mano_b"] - eje["ante_b"]) / np.linalg.norm(eje["mano_b"] - eje["ante_b"])
    o = eje["mano_b"]
    al, ar = np.array((1.0, 0, 0)), np.cross((1.0, 0, 0), u)  # el canto de la mano y su dorso
    m.pon(m.tubo([o - u * 0.4 - al * 0.7, o - u * 0.4 + al * 0.7], 1.45), "piel", 0, "palma")
    for i, x in enumerate((-1.5, -0.5, 0.5, 1.5)):
        l = (3.1, 3.7, 3.5, 2.8)[i]
        m.pon(m.tubo([o + al * x * 0.85 + u * 0.2, o + al * x + u * l * 0.6 - ar * 0.1, o + al * x * 0.96 + u * l - ar * 0.7], (0.8, 0.72, 0.58)), "piel", 0.12, "palma")
    for x in (-1.0, 0, 1.0):
        m.tinta(m.bloque(o + al * x + u * 2.3 - ar * 0.4, (0.13, 2, 3)), "sombra", "palma")
    m.funda("palma", [o - u * 2.2, o + u * 4.4], 8, (0.1, 0.36, 0.62, 0.86), puntas="ab", arriba=tuple(ar), desde=22.5, px=4.4)
    m.cuerno([o - al * 1.3 - u * 0.5, o - al * 2.3 + u * 0.8 - ar * 0.2, o - al * 2.4 + u * 2.2 - ar * 0.5], (0.85, 0.8, 0.5), "piel", 5, 3, puntas="b", parte="pulgar")
    # --- La cabeza ------------------------------------------------------------------------------------------------------------------------------
    m.pon(m.bloque((0, 29.6, -2.6), (3.7, 3.6, 3.5), 1.5), "piel", 0, "cabeza")
    m.pon(m.bola((0, 27.2, 0.2), (3.9, 3.0, 2.6)), "piel", 1.4, "cabeza")
    m.pon(m.tubo([(-2.9, 31.2, -5.4), (0, 31.1, -6.1), (2.9, 31.2, -5.4)], (0.85, 1.0, 0.85)), "piel", 0.8, "cabeza")
    for s in (D, I):
        m.pon(m.bola((s * 2.7, 28.4, -5.0), (1.3, 1.0, 1.2)), "piel", 0.8, "cabeza")
    m.pon(m.curva([(0, 30.4, -6.0), (0, 28.9, -7.3), (0, 27.7, -7.6)], (0.75, 0.95, 1.3)), "piel", 0.5, "cabeza")
    for s in (D, I):
        m.pon(m.bola((s * 1.05, 27.7, -6.9), (0.85, 0.8, 0.9)), "piel", 0.4, "cabeza")
    m.pon(m.bloque((0, 32.9, -2.35), (3.75, 1.95, 3.65), 0.6), "pelo", 0.3, "cabeza")
    m.tinta(m.bloque((0, 31.5, -0.4), (6, 2.3, 4.4)), "rapado", "cabeza")
    m.tinta(m.bloque((0, 34.9, -2), (6, 1.9, 6)), "pelo", "cabeza")
    m.tinta(m.bola((0, 32.3, -6.4), (3.0, 1.15, 1.6)), "piel", "cabeza")
    m.tinta(m.tubo([(-2.7, 31.7, -6.0), (0, 31.35, -6.9), (2.7, 31.7, -6.0)], 0.42), "pelo", "cabeza")  # una sola ceja
    m.pieza("cabeza", eje["cabeza"])
    m.funda("cabeza", [(0, 25.6, -1.6), (0, 35.0, -2.5)], 12, (0.05, 0.18, 0.33, 0.48, 0.63, 0.76, 0.955), puntas="ab", arriba=(0, 0, -1), px=4.8)
    for s in (D, I):
        m.caja((s * 1.95, 29.95, -6.75), (1.75, 1.0, 0.3), "cristal", giro(y=s * 11), px=7, canto=0.22, pinta=cristal)
        m.caja((s * 3.95, 30.45, -3.8), (0.22, 0.34, 2.9), "gafa", sin="eb" if s < 0 else "ob")
        m.cuerno([(s * 3.4, 29.0, -1.9), (s * 4.7, 29.3, -1.4)], (1.15, 1.3), "oreja", 6, 2, puntas="ab", parte=f"oreja{s}", curvo=False, aplasta=(1.1, 0.8), arriba=(0, 1, 0))
    m.caja((0, 30.3, -7.0), (0.5, 0.3, 0.25), "gafa", sin="sb")
    m.estampa((4.75, 26.6, -3.1), (0.72, 0, 0.69), (-0.08, -1, -0.3), 1.5, 4.6, rizo, "cable", px=7.5, sombra=0.2)
    # --- La quijada, con dos dientes de abajo por fuera ---------------------------------------------------------------------------------------------
    m.pon(m.bloque((0, 25.6, -4.0), (3.5, 1.5, 3.1), 1.1), "piel", 0, "mandibula")
    m.pon(m.bola((0, 25.2, -6.6), (2.0, 1.3, 1.1)), "piel", 0.7, "mandibula")
    m.pon(m.curva([(-2.5, 26.5, -5.8), (0, 26.75, -7.3), (2.5, 26.5, -5.8)], (0.4, 0.5, 0.4)), "labio", 0.2, "mandibula")
    m.tinta(m.bloque((0, 27.2, -3.6), (3.0, 0.5, 3.0)), "sombra", "mandibula")
    m.pieza("mandibula", eje["mandibula"])
    m.funda("mandibula", [(0, 23.7, -3.9), (0, 27.5, -3.9)], 10, (0.08, 0.34, 0.66, 0.93), puntas="ab", arriba=(0, 0, -1), px=4.8)
    for s in (D, I):
        m.cuerno([(s * 1.75, 26.6, -6.6), (s * 1.85, 28.1, -7.0)], (0.55, 0.16), "diente", 4, 2, puntas="b", parte=f"colmillo{s}", curvo=False, desde=45)
    # --- El poste y su cordón -----------------------------------------------------------------------------------------------------------------------
    p = eje["poste"]
    m.pieza("poste", p)
    with m.en((p[0], 0, p[2])):
        m.torno([(0.0, 3.3), (0.7, 3.4), (1.3, 2.7), (2.0, 1.0)], "oro", lados=10, tapas="a", pinta=base)
        m.torno([(1.9, 0.72), (16.4, 0.72)], "oro", lados=7)
        m.torno([(16.0, 1.15), (18.0, 1.15)], "oro", lados=7, tapas="ab")
        m.torno([(17.9, 0.6), (18.7, 1.45), (19.9, 1.45), (20.8, 0.3)], "oro", lados=7, tapas="b")
    m.pieza("cordon", eje["cordon"])
    q = eje["cordon"]
    m.palo([q + (0, 0.1, 0.5), q + (0, 0, -0.5)], 0.42, "oro", 4, "b", False)
    m.palo([q + (0, -0.3, -0.5), q + (0, -1.9, -0.6)], (0.8, 0.95), "oro", 6, "a", False)
    m.palo([q + (0, -1.8, -0.6), q + (0.5, -5.0, -1.0), q + (0.2, -8.4, -0.5), q + (0, -10.4, -0.4)], 0.78, "terciopelo", 6, anillos=5)
    m.palo([q + (0, -10.3, -0.4), q + (0, -11.9, -0.4), q + (0, -12.5, -0.4)], (0.95, 0.9, 0.3), "oro", 6, "b", False)
    return m


def manaza(m, parte, r, px=None):
    """Su puño derecho, alrededor de un palo que va por `y`."""
    m.pon(m.bloque((-r - 0.7, 0, 0.4), (1.1, 2.5, 1.9), 0.8), "piel", 0, parte)
    for k in range(4):
        y = 2.1 - 1.4 * k
        m.pon(m.tubo([(-r - 1.1, y, -0.8), (-r * 0.8 - 0.4, y, -r - 1.2), (r * 0.5, y, -r - 1.2), (r + 0.95, y, -0.2), (r + 0.3, y, r + 0.3)], (0.8, 0.86, 0.76, 0.7, 0.55)), "piel", 0.15, parte)
    m.pon(m.tubo([(-r - 0.2, 2.2, 1.6), (0.2, 2.8, r + 1.0), (r + 0.9, 2.1, 0.9)], (0.9, 0.82, 0.62)), "piel", 0.3, parte)
    for k in range(3):
        m.tinta(m.disco((0.5, 1.4 - 1.4 * k, -0.6), r + 1.8, 0.14), "sombra", parte)
    return m.funda(parte, [(-0.2, -3.3, 0), (-0.2, 3.7, 0)], 8, (0.07, 0.28, 0.5, 0.74, 0.94), puntas="ab", arriba=(0, 0, -1), desde=22.5, px=px)


def base(P, N):
    """La peana, con su junta de goma y, por debajo, el plato y la tuerca: es lo que se ve venir."""
    r, abajo = np.hypot(P[..., 0], P[..., 2]), P[..., 1] < 0.12
    c = np.ones((len(P), 3)) * (244, 188, 62) * (0.84 + 0.28 * ruido(P, 1.4, 2, 8))[:, None]
    c[abajo] = (64, 58, 74)
    plato = abajo & (r < 2.55)
    c[plato] = np.array((236, 178, 66)) * (0.72 + 0.3 * (r[plato] / 2.55))[:, None]
    c[abajo & ((np.abs(r - 2.55) < 0.16) | (np.abs(r - 0.95) < 0.16))] = (70, 46, 30)
    c[abajo & (r < 0.8)] = (255, 226, 130)
    return c


def rizo(x, y):
    """El cable del pinganillo, enroscado como el de un teléfono. De arriba abajo."""
    v = y + 2.3
    vueltas = np.abs(x - 0.4 * np.sin(v * 5.2)) < 0.21
    auricular = np.hypot(x, v - 0.5) < 0.5
    return np.ones((*x.shape, 3)) * np.where((np.cos(v * 5.2) > 0)[..., None], (250, 252, 255), (186, 194, 216)), (vueltas & (v > 0.5)) | auricular


def figura(molde):
    f = montar("portero", 1.25, 1.5, 2.75, HUESOS, molde, {"cordon": dict(largo=(0, -11, 0), fuerza=40, freno=3.0, peso=0.95, suelo=0.9)})
    de_pie(f, HUESOS)
    f.mira("cabeza", 0.9, 28, 55)
    f.onda("torso", "gx", 0.9, 0.24, 0, "quieto").onda("mandibula", "gx", 1.6, 1.1, 0, "quieto")
    A, B = MANO_A, MANO_B
    c = lambda x=0, y=0, z=0, gx=0, gy=0, gz=0: dict(sitio=(x, y, z), giro=(gx, gy, gz))
    clava = lambda en, abajo=(0, -1, 0), frente=(0, 0, -1): {"poste": dict(giro=apunta(abajo, frente), sitio=tuple(np.subtract(en, A)))}
    poste = lambda en, abajo=(0, -1, 0), frente=(0, 0, -1): {"@mano_a": dict(en=en), "mano_a": apunta(abajo, frente), **clava(en, abajo, frente)}
    otra = lambda x, y, z: {"@mano_b": dict(en=(x, y, z))}
    nada = {"cadera": c(-0.5, 0, 0, 0, 0, -1), "torso": (2, 0, 1), "cabeza": (0, 0, 0), "mandibula": (0, 0, 0), **poste(A), **otra(*B), "hombro_a": c(), "hombro_b": c(), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0)}

    # Suelta el poste, que se queda solo, se cruza de brazos, cruje el cuello a un lado y al otro y contesta por el pinganillo.
    cruza = {"@mano_a": dict(en=(3.9, 18.2, -8.6)), "mano_a": M(-6, -88, 0), **otra(-4.6, 20.9, -8.9), **codo(f, "a", (-0.6, -1, -0.7), (2.0, -0.6, -3.0)), **codo(f, "b", (0.6, -1, -1.1), (-2.0, -0.6, -3.2)), "torso": (7, 0, 0), "cadera": c(0, -0.3, 0.6)}
    oye = {**otra(7.6, 27.4, -4.8), **codo(f, "b", (0.8, -0.7, -0.3), (0, 0, -0.8))}
    f.marcha("reposo", 7.0, rumbo="quieto", claves=[
        (0, nada), (0.05, {"cabeza": (-2, 16, 0)}), (0.09, {"cabeza": (-2, 18, 0), "@mano_a": dict(en=(-13.0, 15.0, -7.6)), "mano_a": M(-8, 14, 0), **clava(A), **otra(12.4, 13.0, -7.0)}),
        (0.15, {**cruza, "cabeza": (4, 0, 0)}), (0.24, {"cabeza": (5, -10, 0), "torso": (8, 0, 0)}),
        (0.285, {"cabeza": (2, 0, 15)}), (0.305, {"cabeza": (0, 0, 32), "torso": (7, 0, 3)}, "golpe"), (0.345, {"cabeza": (0, 0, 29)}),
        (0.375, {"cabeza": (-5, 0, -8)}), (0.395, {"cabeza": (0, 0, -32), "torso": (7, 0, -3)}, "golpe"), (0.435, {"cabeza": (0, 0, -29)}),
        (0.475, {"cabeza": (4, 0, 0), "torso": (7, 0, 0)}), (0.54, {**cruza, "cabeza": (4, 8, 0)}),
        (0.59, {"@mano_a": dict(en=(-12.8, 15.4, -8.2)), "mano_a": M(-6, 10, 0), "hombro_a": c(), **otra(10.6, 22.0, -9.4), "cabeza": (0, 6, 4)}), (0.63, {**poste(A), **oye, "cabeza": (-3, 14, 9), "torso": (2, 4, -2)}),
        (0.66, {"mandibula": (-10, 0, 0)}), (0.675, {"mandibula": (-2, 0, 0)}), (0.69, {"mandibula": (-12, 0, 0), "cabeza": (-5, 15, 10)}), (0.705, {"mandibula": (-3, 0, 0)}), (0.72, {"mandibula": (-8, 0, 0)}), (0.74, {"mandibula": (0, 0, 0), "cabeza": (-1, 14, 8)}),
        (0.78, {"cabeza": (-12, 12, 8)}, "golpe"), (0.81, {"cabeza": (0, 10, 6), **oye}), (0.90, {**otra(12.6, 13.0, -6.0), "hombro_b": c(), "cabeza": (0, -8, 0), "torso": (2, 0, 1)}), (1, nada)])
    # Anda con los hombros, abriéndose paso, con el poste en la mano.
    lleva = lambda z, y, k: poste((-12.2, y, z), (0.05, -1, k))
    paso = lambda s: {"cadera": c(0.7 * s, -1.3, 0, -2, 8 * s, 2 * s), "torso": (-4, -15 * s, -3 * s), "cabeza": (4, 8 * s, 0), "brazo_b": (-24 * s, 0, 4), "ante_b": (10 - 10 * s, 0, 0)}
    alto = lambda s: {"cadera": c(1.5 * s, 0.15, 0, -2, 0, 3 * s), "torso": (-2, 0, 4 * s), "cabeza": (2, 0, -4 * s)}
    anda(f, "andar", 21, 2.5, [(0, {**paso(1), **lleva(-10.0, 17.2, -0.24)}), (0.12, lleva(-9.4, 16.4, -0.16)), (0.28, {**alto(1), **lleva(-7.0, 17.2, 0.02)}), (0.5, {**paso(-1), **lleva(-3.6, 17.0, 0.26)}), (0.62, lleva(-3.8, 16.4, 0.20)), (0.78, {**alto(-1), **lleva(-7.0, 17.2, -0.04)}), (1, {**paso(1), **lleva(-10.0, 17.2, -0.24)})],
         alto=3.0, apoyo=0.6, punta=20, bola=4.4, talon=2.2, tobillo=2.8, retraso={"cabeza": 0.05, "ante_b": 0.05})
    # Corre como lo que es: a zancadas, apoyando los nudillos.
    arrastra = lambda x, y, z, k: poste((x, y, z), (-0.16, -0.30 + k, 0.94), (0, -0.94, -0.3))
    gal = lambda y, z, gx, tx, cx, r=0: {"cadera": c(0, y, z, gx, r, 0), "torso": (tx, -r * 1.6, 0), "cabeza": (cx, 0, 0)}
    anda(f, "correr", 42, 4.5, [
        (0, {**gal(-2.6, 2.0, -4, -30, 30, 0), **otra(9.8, 9.6, -12.0), **arrastra(-12.0, 13.6, -4.0, 0), "mandibula": (-4, 0, 0)}), (0.16, {**gal(-3.9, 1.0, 0, -28, 28, 5), **otra(10.4, 13.0, -9.0), **arrastra(-12.0, 12.4, -3.0, 0.05)}), (0.34, {**gal(-1.9, -1.0, -8, -26, 30, 6), **otra(10.0, 13.4, -14.0), **arrastra(-12.2, 14.6, -4.4, -0.06), "mandibula": (-12, 0, 0)}),
        (0.50, {**gal(-1.7, -2.0, -14, -28, 36, 3), **otra(9.6, 6.2, -17.4), **arrastra(-12.0, 15.0, -5.4, -0.1)}, "lineal"), (0.56, {**otra(9.4, 4.4, -16.6), "mandibula": (-4, 0, 0)}, "lineal"), (0.68, {**gal(-3.0, -1.0, -16, -30, 38, -2), **otra(9.4, 4.4, -11.6), **arrastra(-11.8, 13.4, -5.0, 0.02)}, "lineal"), (0.80, {**gal(-3.0, 0.6, -12, -32, 36, -3), **otra(9.4, 4.4, -6.6)}, "lineal"), (0.88, {**otra(9.6, 6.6, -5.0)}),
        (1, {**gal(-2.6, 2.0, -4, -30, 30, 0), **otra(9.8, 9.6, -12.0), **arrastra(-12.0, 13.6, -4.0, 0), "mandibula": (-4, 0, 0)})],
         alto=4.2, apoyo=0.32, punta=34, bola=5.8, talon=2.2, tobillo=2.8, pies={"pie0": 0.0, "pie1": 0.10})
    f.marcha("girarse", 46, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, {**poste((-11.9, 14.8, -6.2)), "cadera": c(1.2, -0.9, 0, 0, 0, 2)}), (0.25, {"cadera": c(0, -0.3)}), (0.5, {"cadera": c(-1.2, -0.9, 0, 0, 0, -2)}), (0.75, {"cadera": c(0, -0.3)}), (1, {**poste((-11.9, 14.8, -6.2)), "cadera": c(1.2, -0.9, 0, 0, 0, 2)})], rumbo="giro", alto=2.6)

    # Barre la entrada con el poste cogido por arriba: la peana pasa a la altura del pecho.
    f.gesto("ataca", [
        (0, {}),
        (0.11, {"cadera": c(-1.4, -1.8, 1.0, 0, 16, 0), "torso": (-4, 30, 4), "cabeza": (4, -42, 0), "mandibula": (-6, 0, 0), **poste((-14.4, 16.4, 3.0), (-0.62, -0.18, 0.76), (0.3, 0.9, 0.3)), **otra(9.0, 17.0, -11.0), "@pie0": (0.6, 2.0, -2.6)}, "frena"),
        (0.19, {"cadera": c(0, -2.6, -1.6, -2, -2, 0), "torso": (-12, 2, 0), **poste((-13.4, 14.4, -7.0), (-0.92, -0.10, -0.38), (0, 1, -0.2)), "@pie0": (0.8, 0.2, -5.0)}, "golpe"),
        (0.25, {"cadera": c(1.0, -2.8, -3.0, -3, -14, 0), "torso": (-15, -18, -3), "cabeza": (16, 24, 0), "mandibula": (-22, 0, 0), **poste((-6.6, 14.6, -13.2), (-0.10, -0.05, -0.99), (0, 1, -0.05)), **otra(14.4, 16.6, 2.0), "@pie0": (0.8, 0, -5.0)}, "golpe"),
        (0.33, {"cadera": c(1.4, -2.4, -2.8, -2, -24, 0), "torso": (-10, -34, -4), "cabeza": (10, 46, 0), "mandibula": (-14, 0, 0), **poste((1.6, 16.4, -13.0), (0.82, 0.06, -0.57), (0, 1, 0.1)), **otra(14.0, 17.4, 4.0)}, "frena"),
        (0.47, {"cadera": c(0, -1.4, -1.4, 0, -8, 0), "torso": (-5, -12, 0), "cabeza": (4, 18, 0), "mandibula": (-2, 0, 0), **poste((-8.4, 16.8, -10.6), (0.16, -0.86, -0.48), (0, 0.5, -0.86)), **otra(12.6, 13.6, -3.4), "@pie0": (0.3, 1.5, -2.4)}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # «Derecho de admisión»: levanta el poste con las dos manos y lo planta con tanta fuerza que tiembla el suelo.
    dos = lambda x, y, z, k=0.0: {**poste((x, y, z), (0.02, -1, k)), **otra(x + 3.4, y - 4.4, z + 0.6)}
    f.gesto("onda", [
        (0, {}),
        (0.20, {"cadera": c(0, -1.4, 0, 0, 0, 0), "torso": (-6, 10, 0), "cabeza": (-6, -6, 0), **dos(-9.0, 14.0, -9.0)}), (0.34, {**dos(-6.6, 14.4, -11.0, -0.06), "cadera": c(0, -2.6, -0.4), "torso": (-12, 4, 0), "cabeza": (4, 0, 0), "mandibula": (-4, 0, 0)}),
        (0.92, {"cadera": c(0, 0.5, 1.6, 4, 0, 0), "torso": (15, 0, 0), "cabeza": (-8, 0, 0), "mandibula": (-16, 0, 0), **dos(-6.4, 26.4, -9.2, 0.14), "@pie0": dict(sitio=(1.0, 0.6, -0.4), giro=(-8, 0, 0)), "@pie1": dict(sitio=(-1.0, 0.6, -0.4), giro=(-8, 0, 0))}, "frena"),
        *[(0.98 + 0.06 * i, {"torso": (16, 0, 1.3 * (-1) ** i), **dos(-6.4 + 0.3 * (-1) ** i, 26.6, -9.0, 0.15), "cabeza": (-9, 0, -1.5 * (-1) ** i)}) for i in range(5)],
        (1.28, {"cadera": c(0, 0.6, 2.0, 5, 0, 0), "torso": (18, 0, 0), **dos(-6.4, 27.0, -8.6, 0.17), "mandibula": (-26, 0, 0)}),
        (1.4, {"cadera": c(0, -4.6, -2.0, -5, 0, 0), "torso": (-24, 0, 0), "cabeza": (16, 0, 0), "mandibula": (-5, 0, 0), **dos(-2.6, 13.2, -14.0, 0.0), "@pie0": dict(sitio=(1.6, 0, 0), giro=(0, 0, 0)), "@pie1": dict(sitio=(-1.6, 0, 0), giro=(0, 0, 0))}, "golpe"),
        (1.47, {"cadera": c(0, -5.2, -2.0, -5, 0, 0), "torso": (-28, 0, 0), "cabeza": (4, 0, 0)}, "frena"), (1.58, {"cadera": c(0, -3.8, -1.7, -4, 0, 0), "torso": (-20, 0, 0), "cabeza": (14, 0, 0), "mandibula": (-12, 0, 0), **dos(-2.6, 13.7, -14.0)}),
        (1.84, {"cabeza": (10, 0, 0), "mandibula": (-2, 0, 0), "torso": (-16, 0, 0), "cadera": c(0, -3.0, -1.4, -3, 0, 0), **poste((-3.4, 14.2, -13.4))}), (2.04, {**poste((-9.6, 15.8, -9.6)), **otra(9.4, 13.4, -7.0), "cadera": c(0, -1.0, -0.4), "torso": (-4, 4, 0), "cabeza": (3, 0, 0)}), (2.3, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # Pisotón de sumo: abre las piernas, sube la izquierda hasta donde le da el pantalón y la deja caer; mira el techo y se sacude el polvo.
    f.gesto("derrumbe", [
        (0, {}),
        (0.18, {"cadera": c(-1.2, -1.2, 0, 0, 0, 3), "torso": (0, 0, 3), "@pie0": dict(sitio=(1.4, 2.4, 0), giro=(0, 0, 0)), **otra(13.0, 15.0, -6.0)}),
        (0.32, {"cadera": c(0.4, -3.4, 0, 0, 0, 0), "torso": (-12, 0, 0), "cabeza": (12, 0, 0), "@pie0": dict(sitio=(3.0, 0, 0), giro=(0, -16, 0)), "@pie1": dict(sitio=(-1.4, 0, 0), giro=(0, 16, 0)), **otra(10.6, 9.6, -8.6), "mandibula": (-10, 0, 0)}, "golpe"),
        (0.50, {"cadera": c(0.4, -3.9, 0, 0, 0, 0), "torso": (-14, 0, 0)}),
        (0.94, {"cadera": c(-4.4, 0.2, 0.4, 2, 0, 11), "torso": (4, 0, 12), "cabeza": (4, 0, -14), "@pie0": dict(sitio=(5.4, 8.0, -2.0), giro=(6, -24, 30)), **otra(17.4, 20.4, -4.4), "mandibula": (-14, 0, 0)}, "frena"),
        *[(1.0 + 0.06 * i, {"torso": (4, 0, 12.5 + 0.8 * (-1) ** i), "@pie0": dict(sitio=(5.5, 8.3 + 0.3 * (-1) ** i, -2.0), giro=(6, -24, 31))}) for i in range(4)],
        (1.27, {"cadera": c(-4.6, 0.3, 0.4, 2, 0, 12), "torso": (5, 0, 14), "@pie0": dict(sitio=(5.5, 8.9, -2.0), giro=(6, -24, 33)), **otra(17.4, 21.6, -4.0), "mandibula": (-26, 0, 0)}),
        (1.4, {"cadera": c(1.2, -4.4, -0.6, -3, 0, -2), "torso": (-16, 0, -4), "cabeza": (10, 0, 3), "@pie0": dict(sitio=(3.6, 0, -0.6), giro=(0, -18, 0)), **otra(14.0, 9.4, -7.4), "mandibula": (-4, 0, 0)}, "golpe"),
        (1.47, {"cadera": c(1.2, -5.0, -0.6, -3, 0, -2), "torso": (-20, 0, -4), "cabeza": (0, 0, 2)}, "frena"), (1.56, {"cadera": c(1.0, -3.8, -0.4, -2, 0, -1), "torso": (-13, 0, -2), "cabeza": (8, 0, 0)}),
        (1.74, {"cadera": c(0.6, -2.6, 0, 0, 0, 0), "torso": (2, 0, 0), "cabeza": (26, 8, 0), "mandibula": (-8, 0, 0), **otra(12.0, 13.0, -7.0)}),
        (1.92, {"cabeza": (6, -24, -6), "torso": (2, -6, 0), **otra(-0.6, 24.0, -9.6), "mandibula": (0, 0, 0), "@pie0": dict(sitio=(1.6, 1.6, 0), giro=(0, 0, 0))}), (1.99, {**otra(-3.6, 24.6, -8.4)}, "golpe"), (2.06, {**otra(-0.4, 24.4, -10.2), "@pie0": dict(sitio=(0, 0, 0), giro=(0, 0, 0))}), (2.13, {**otra(-3.4, 24.8, -8.4)}, "golpe"),
        (2.45, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # «Con esas botas no entras.»: le mira los pies, dice que no, enseña la palma y planta el poste por medio.
    alto = {**otra(10.8, 28.6, -8.4), **codo(f, "b", (0.2, -1, -0.4))}
    f.gesto("presenta", junta([
        (0, {}),
        (0.26, {"cadera": c(0, -0.6, -0.6, 0, 0, 0), "torso": (-9, 0, 0), "cabeza": (-24, 0, 4), **poste(A)}),
        (0.42, {"cabeza": (-25, 15, 2)}), (0.57, {"cabeza": (-25, -15, -2)}), (0.72, {"cabeza": (-24, 14, 2)}), (0.87, {"cabeza": (-20, -12, -2), "torso": (-8, 0, 0), **otra(*B)}),
        (1.06, {"cadera": c(0.6, 0, 0.4, 0, 0, 1), "torso": (5, -4, 0), "cabeza": (4, 0, 0), **alto}, "rebota"), (1.24, {**poste((-10.6, 17.6, -9.6), (0.1, -1, -0.12)), **alto}), (1.38, {**poste((-7.4, 18.8, -12.0), (0.06, -1, -0.04))}),
        (1.50, {"cadera": c(0, -1.8, -1.0, 0, 0, 0), "torso": (-10, -6, 0), "cabeza": (10, 4, 0), **poste((-6.0, 13.5, -13.4))}, "golpe"), (1.60, {"cadera": c(0, -1.2, -0.8, 0, 0, 0), "torso": (-7, -5, 0), "cabeza": (7, 4, 0)}),
        (1.72, {**poste((-6.0, 13.6, -13.4)), **alto}), (2.0, nada)],
        habla(0.30, 0.90, 3), habla(1.04, 1.44, 2)), entra=0.14, ondas=0.5, mirada=0.7)
    f.gesto("encaja", [(0, {}), (0.05, {"cadera": c(0, -0.2, 1.0), "torso": (6, -6, 3), "cabeza": (11, 12, -12), "mandibula": (-20, 0, 0), "brazo_b": (0, 0, 12)}, "frena"), (0.17, {"torso": (-3, 2, -1), "cabeza": (-5, -5, 5), "mandibula": (-4, 0, 0)}),
                       (0.35, {"cadera": c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "mandibula", "brazo_b")}})], suma=True)
    # Cae de rodillas, se queda un instante pensándolo y se estampa de bruces. El poste, que ya no lo sujeta nadie, se vence hacia atrás.
    roto = lambda y, z, g: {"@pie0": dict(sitio=(0.4, y, z), giro=(g, -6, 0)), "@pie1": dict(sitio=(-0.4, y, z), giro=(g, 6, 0))}

    def vence(grados, hacia=np.array((-0.22, 0, 0.975))):
        """El poste, apoyado en el canto de la peana."""
        a = math.radians(grados)
        sube = hacia * math.sin(a) + (0, math.cos(a), 0)
        pie = np.array((A[0], 0, A[2])) + hacia * 3.3
        centro = pie - (hacia * math.cos(a) - np.array((0, math.sin(a), 0))) * 3.3
        return clava(centro + sube * A[1], -sube, -np.cross(np.cross((0, 0, 1), sube), sube) * -1)

    f.gesto("muere", [
        (0, {**vence(0)}),
        (0.10, {"cadera": c(0, -0.4, 1.2), "torso": (10, -6, 4), "cabeza": (18, 8, -12), "mandibula": (-24, 0, 0), **otra(14.0, 15.6, -5.0), "@mano_a": dict(en=(-12.6, 13.0, -6.6)), "mano_a": M(-10, 10, 0), **vence(0)}, "frena"),
        (0.22, {**roto(4.2, 4.8, -62)}), (0.30, {**roto(2.6, 7.4, -118)}), (0.34, {**vence(3)}),
        (0.36, {"cadera": c(0, -5.4, 0.6, 2, 0, 0), "torso": (2, 0, 0), "cabeza": (-14, 0, 4), "mandibula": (-6, 0, 0), **roto(-0.5, 9.0, -160), **otra(11.0, 8.4, -4.0), "@mano_a": dict(en=(-11.6, 8.4, -3.6)), "mano_a": M(-20, 0, 0)}, "golpe"),
        (0.50, {"cadera": c(0, -5.0, 0.4, 0, 0, 0), "torso": (-6, 0, 2), "cabeza": (-6, 0, -6)}), (0.60, {**vence(16)}), (0.74, {**vence(44)}, "lineal"),
        (0.76, {"cadera": c(0, -6.8, 1.6, -14, 0, 0), "torso": (-73, 0, 0), "cabeza": (46, 0, 0), "mandibula": (-14, 0, 0), **roto(-0.4, 10.6, -166), **otra(13.0, 3.6, -11.0), "@mano_a": dict(en=(-12.4, 3.4, -9.6)), "mano_a": M(-10, 30, 60)}, "golpe"),
        (0.85, {"cadera": c(0, -6.0, 1.6, -12, 0, 0), "torso": (-70, 0, 0), "cabeza": (40, 0, 7), "mandibula": (-4, 0, 0)}, "frena"), (0.88, {**vence(95)}, "lineal"), (0.93, {**vence(87)}, "frena"),
        (1.0, {"cadera": c(0, -6.9, 1.6, -14, 0, 0), "torso": (-74, 0, 0), "cabeza": (42, 0, 12), "mandibula": (-6, 0, 0), **vence(95)}, "golpe")],
        entra=0.06, ondas=0, mirada=0)
    return f
