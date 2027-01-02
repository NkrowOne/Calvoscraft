"""El Capitán: manda la guardia de la fortaleza del Rey Creeper y sale el último, con su tropa. Coraza con el emblema de la casa, yelmo cerrado con dos ojos verdes dentro, penacho de centurión, capa corta, unos bigotes que no le caben en el casco y una alabarda de hoja dorada."""

import math

import numpy as np

from criaturas.criatura import montar
from criaturas.pelaje import hebras, ruido, suave, tono, tonos
from criaturas.vecinos import HUESO, Taller, anda, apunta, codo, con_punta, de_pie, junta, pano, puno_huesudo, zapato
from escultor import giro

D, I = -1, 1  # su derecha, donde lleva la alabarda, y su izquierda


def acero(P, N):
    """El hierro de los esbirros, pero bruñido: le queda algo de óxido en los rincones."""
    r = 0.6 * ruido(P, 2.4, 3, 11) + 0.4 * ruido(P, 0.5, 2, 12)
    c = tonos(r, (0.22, (96, 101, 118)), (0.5, (140, 146, 163)), (0.8, (190, 196, 210)))
    a = (P[..., 0] * 0.8 + P[..., 1] * 0.6 + P[..., 2] * 0.3) * 0.62
    c = tono(c, (232, 236, 246), 0.55 * ((np.abs(a % 1 - 0.5) < 0.035) & (ruido(P, 1.3, 1, 13) > 0.62)))
    return tono(c, (156, 90, 50), 0.7 * suave(0.69, 0.78, ruido(P, 1.5, 3, 14)))


def galones(P, N):
    """El faldón: ribete de oro y los tres galones de capitán."""
    x, y = np.abs(P[..., 0]), P[..., 1]
    c = pano((214, 46, 58), (172, 26, 40), (112, 14, 28), 3)(P, N)
    oro = (x > 1.95) | (y < bajo(x) + 0.62)
    for k in range(3):
        oro |= (np.abs(y - (12.9 - 1.5 * k) + 0.6 * x) < 0.34) & (x < 1.55)
    return np.where(oro[..., None], np.array((240, 184, 62)) * (0.86 + 0.24 * ruido(P, 1.0, 2, 8))[..., None], c)


def bajo(x):
    """Por dónde acaba el faldón: en pico."""
    return 5.6 + 0.85 * np.abs(x)


def ancho_capa(y):
    return 5.3 + 0.17 * (24.6 - y)


def capa(P, N):
    c = pano((212, 42, 54), (168, 24, 38), (104, 12, 26), 2, (11.0, (74, 22, 30)))(P, N)
    return np.where((np.abs(P[..., 0]) > ancho_capa(P[..., 1]) - 0.6)[..., None], np.array((240, 184, 62)) * (0.84 + 0.26 * ruido(P, 1.0, 2, 8))[..., None], c)


def emblema(P, N):
    """La cara del creeper, negra sobre oro, como la que llevan todos los de la fortaleza."""
    k = 0.52
    a, b = P[..., 0], P[..., 1]
    hueco = lambda b: np.any([(np.abs(a - u * k) < p * k) & (np.abs(b - v * k) < q * k) for u, v, p, q in ((-2, 1.2, 1, 1), (2, 1.2, 1, 1), (0, -0.8, 1, 1.3), (-1.5, -2, 0.5, 1.2), (1.5, -2, 0.5, 1.2))], 0)
    c = np.ones((*a.shape, 3)) * (240, 184, 62) * (0.88 + 0.2 * ruido(P, 1.2, 2, 8))[..., None]
    c[np.maximum(np.abs(a), np.abs(b)) > 2.05] = (255, 222, 120)
    c[hueco(b - 0.16)] = (150, 98, 30)
    c[hueco(b)] = (24, 26, 28)
    return c


PALETA = {
    **HUESO,
    "acero": dict(c=(1, 1, 1), pinta=acero, metal=0.3, brillo=0.5, filo=0.9),
    "hierro": dict(c=(70, 73, 86), pinta=lambda P, N: 0.84 + 0.34 * ruido(P, 1.2, 3, 15), metal=0.35, brillo=0.45, filo=0.9),
    "malla": dict(c=(62, 64, 78), pinta=lambda P, N: 0.72 + 0.56 * ((np.sin(P[..., 1] * 7.0) * np.sin((P[..., 0] + P[..., 2]) * 5.0 + np.floor(P[..., 1] * 2.2) * 1.6)) > 0.1), metal=0.3, filo=0.3),
    "pano": dict(c=(1, 1, 1), pinta=pano((210, 42, 54), (166, 24, 38), (106, 12, 26), 1), filo=0.4),
    "capa": dict(c=(1, 1, 1), pinta=capa, filo=0.3), "forro": dict(c=(86, 16, 30), pinta=lambda P, N: 0.84 + 0.3 * ruido(P, (0.8, 3.0, 0.8), 2, 6)),
    "faldon": dict(c=(1, 1, 1), pinta=galones, filo=0.3),
    "cuero": dict(c=(104, 66, 42), pinta=lambda P, N: 0.8 + 0.36 * ruido(P, 0.9, 3, 16), filo=0.6, brillo=0.15),
    "penacho": dict(c=(1, 1, 1)),
    "bigote": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(hebras(P, (1, -0.2, 0), 0.42, 6.0, 17), (0.25, (176, 160, 140)), (0.55, (222, 210, 190)), (0.85, (250, 244, 230))), filo=0.5),
    "ojo": dict(c=(126, 255, 96), luz=True), "pupila": dict(c=(228, 255, 200), luz=True),
    "suela": dict(c=(46, 46, 56), filo=0.4),
    "madera": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(hebras(P, (0, 1, 0.05), 0.5, 7.0, 10), (0.25, (70, 42, 28)), (0.55, (112, 70, 44)), (0.85, (152, 100, 62))), filo=0.5),
    "hoja": dict(c=(1, 1, 1), filo=0.8, metal=0.5, brillo=0.5),
}

MANO_A, MANO_B = (-10.6, 16.8, -5.4), (9.9, 12.4, -2.8)
HUESOS = {
    "cuerpo": (None, (0, 0, 0)),
    "cadera": ("cuerpo", (0, 15.4, 0.5)),
    "torso": ("cadera", (0, 16.8, 0.5)),
    "cabeza": ("torso", (0, 25.2, -0.3)),
    "hombro_a": ("torso", (-6.9, 23.4, 0.3)), "brazo_a": ("hombro_a", (-6.9, 23.4, 0.3)), "ante_a": ("brazo_a", (-9.8, 17.4, 2.0)), "mano_a": ("ante_a", MANO_A), "alabarda": ("mano_a", MANO_A),
    "hombro_b": ("torso", (6.9, 23.4, 0.3)), "brazo_b": ("hombro_b", (6.9, 23.4, 0.3)), "ante_b": ("brazo_b", (9.7, 17.3, 1.9)), "mano_b": ("ante_b", MANO_B),
    "capa": ("torso", (0, 24.4, 3.9)), "faldon": ("cadera", (0, 15.2, -4.0)),
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {"muslo": ("cadera", (s * 2.8, 15.0, 0.5)), "cana": (f"muslo{k}", (s * 3.7, 8.9, -1.0)), "pie": (f"cana{k}", (s * 4.0, 2.8, 0.9))}.items()},
}


def esculpir(px=4.2):
    m = Taller(PALETA, px)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    # --- La coraza, con quilla y cintura, la gorguera y el rollo de la capa ------------------------------------------------------------------
    m.pon(m.bola((0, 21.0, 0.2), (6.2, 4.6, 4.5)), "acero", 0, "torso")
    m.pon(m.bola((0, 17.6, 0.4), (4.5, 2.6, 3.5)), "acero", 1.4, "torso")
    m.pon(m.tubo([(-5.6, 23.8, 0.3), (0, 24.6, 0.3), (5.6, 23.8, 0.3)], (1.7, 2.4, 1.7)), "acero", 1.0, "torso")
    m.pon(m.tubo([(0, 24.0, -3.2), (0, 20.6, -4.6), (0, 16.8, -3.2)], (0.5, 0.7, 0.4)), "acero", 0.9, "torso")
    m.quita(m.bloque((0, 14.3, 0), (12, 2.0, 12)), 0, "torso")
    m.tinta(m.bloque((0, 16.5, 0), (12, 0.5, 12)), "oro", "torso")
    m.pon(m.disco((0, 25.2, -0.1), 3.5, 0.9, 0.5), "hierro", 0.3, "torso")
    m.tinta(m.disco((0, 26.1, -0.1), 4.2, 0.35, 0.1), "oro", "torso")
    m.pon(m.curva([(-5.2, 24.9, -1.2), (-4.2, 25.5, 2.2), (0, 25.6, 3.8), (4.2, 25.5, 2.2), (5.2, 24.9, -1.2)], (1.0, 1.25, 1.35, 1.25, 1.0)), "pano", 0.2, "torso")
    m.pieza("torso", eje["torso"])
    m.funda("torso", [(0, 15.9, 0.4), (0, 21, 0.3), (0, 26.9, 0.3)], 12, (0.045, 0.2, 0.37, 0.54, 0.7, 0.83, 0.955), puntas="ab", arriba=(0, 0, -1))
    m.caja((0, 21.5, -4.95), (2.35, 2.35, 0.4), "oro", giro(x=-3), sin="s", pinta=dict(n=emblema), px=5.5)
    for s in (D, I):
        m.torno([(0, 1.35), (0.5, 1.15)], "oro", (s * 4.5, 24.5, -2.9), giro(x=-64, y=s * 24), lados=6, tapas="b", px=5)
    # --- La escarcela: tres launas que se abren y el cinturón ----------------------------------------------------------------------------------
    m.pon(m.disco((0, 15.4, 0.4), 4.7, 1.1, 0.5), "cuero", 0, "cadera")
    for i, (y, x, z) in enumerate(((14.3, 4.9, 4.5), (13.0, 5.6, 5.0), (11.7, 6.1, 5.4))):
        m.pon(m.bloque((0, y, 0.2), (x, 0.75, z), 0.7), "acero" if i % 2 == 0 else "hierro", 0.1, "cadera")
    m.tinta(m.bloque((0, 11.1, 0), (9, 0.42, 9)), "oro", "cadera")
    m.pieza("cadera", eje["cadera"])
    m.funda("cadera", [(0, 10.8, 0.4), (0, 16.6, 0.4)], 12, (0.03, 0.36, 0.72, 0.96), puntas="a", arriba=(0, 0, -1))
    m.caja((0, 15.5, -4.5), (1.25, 1.05, 0.35), "oro", sin="s", px=5, pinta=dict(n=lambda P, N: np.where((np.maximum(np.abs(P[..., 0]) * 0.84, np.abs(P[..., 1])) < 0.55)[..., None], (62, 42, 34), (244, 190, 66))))
    # --- Las telas -------------------------------------------------------------------------------------------------------------------------------
    m.pieza("faldon", eje["faldon"])
    m.manto([[(x, y, z - 0.12 * (x * x)* -1) for x in (2.4, 0, -2.4)] for y, z in ((15.2, -4.5), (12.2, -5.9), (8.9, -6.1), (5.5, -6.0))], "faldon", "forro", corte=lambda P: P[..., 1] > bajo(P[..., 0]), px=5, bulto=lambda P: 0.16 * np.sin(P[..., 0] * 2.4 + 0.25 * P[..., 1]))
    m.pieza("capa", eje["capa"])
    filas = []
    for y, z, doblez in ((25.0, 4.3, 0), (22.4, 5.7, 0), (16.2, 6.6, 0.5), (8.0, 7.5, 1.1)):
        w = ancho_capa(y)
        filas.append([(u * w, y, z - 1.7 * u * u - (doblez if abs(u) == 0.5 else 0)) for u in (-1, -0.5, 0, 0.5, 1)])
    roto = lambda P: P[..., 1] > 8.6 + 0.9 * np.abs((P[..., 0] * 0.42 + 0.2) % 1 - 0.5) * 2 + 1.1 * ruido(P, 0.8, 1, 18)
    m.manto(filas, "capa", "forro", corte=roto, px=4, bulto=lambda P: 0.34 * np.sin(P[..., 0] * 1.9) * suave(24, 14, P[..., 1]))
    # --- Las piernas -------------------------------------------------------------------------------------------------------------------------------
    for k, s in ((0, 1), (1, -1)):
        r, c, p = eje[f"muslo{k}"], eje[f"cana{k}"], eje[f"pie{k}"]
        m.pon(m.tubo([r + (-s * 0.3, -0.5, 0), (r + c) / 2, c], (1.9, 2.05, 1.7)), "pano", 0, f"muslo{k}")
        m.tinta(m.bola((r + c) / 2 + (s * 0.5, -0.6, -2.4), (1.9, 2.8, 1.6)), "acero", f"muslo{k}")
        m.pon(m.tubo([c, (c + p) / 2 + (0, 0.4, 0.5), p + (0, 0.9, 0)], (1.75, 1.95, 1.5)), "acero", 0, f"cana{k}")
        m.pon(m.tubo([c + (0, -1, -1.2), p + (0, 1.5, -1.2)], (0.5, 0.4)), "acero", 0.6, f"cana{k}")
        m.pon(m.bola(c + (0, 0.1, -0.7), (1.9, 1.9, 1.6)), "acero", 0.25, f"cana{k}")
        m.tinta(m.bola(c + (0, 0.1, -2.3), (0.95, 0.95, 0.8)), "oro", f"cana{k}")
        m.tinta(m.bloque(p + (0, 1.0, 0), (4, 0.4, 4)), "oro", f"cana{k}")
        zapato(m, f"pie{k}", p, s, 6.8, 1.75, 2.3, 2.8, material="hierro", pico=0.5)
        m.pieza(f"muslo{k}", r)
        m.funda(f"muslo{k}", [r + (0, 2.0, 0), r, c, c + (c - r) * 0.25], 7, (0.08, 0.36, 0.66, 0.95), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"cana{k}", c)
        m.funda(f"cana{k}", [c + (c - p) * 0.36, c, p + (0, -0.2, 0)], 7, (0.04, 0.27, 0.46, 0.72, 0.96), puntas="a", arriba=(0, 0, -1))
    # --- Los brazos: hombrera de dos launas con su púa, codera y brazal ------------------------------------------------------------------------------
    for n, s in (("a", D), ("b", I)):
        h, c, p = eje[f"brazo_{n}"], eje[f"ante_{n}"], eje[f"mano_{n}"]
        u, v = (p - c) / np.linalg.norm(p - c), (c - h) / np.linalg.norm(c - h)
        m.pon(m.tubo([h, c], (1.9, 1.6)), "malla", 0, f"brazo_{n}")
        m.pon(m.bola(h + v * 2.0 + (s * 0.3, 0, 0), (2.9, 2.0, 3.0), giro(z=s * 24)), "hierro", 0, f"brazo_{n}")
        m.pon(m.bola(h + (s * 0.5, 0.5, 0), (3.3, 2.9, 3.5), giro(z=s * 18)), "acero", 0, f"brazo_{n}")
        m.tinta(m.bloque(h + (s * 0.5, 0.5, 0) + giro(z=s * 24) @ (0, -1.5, 0), (6, 0.36, 6), 0, giro(z=s * 24)), "oro", f"brazo_{n}")
        m.pon(m.tubo([c, c + u * 2.6, c + u * 5.2], (1.75, 1.95, 1.55)), "acero", 0, f"ante_{n}")
        m.pon(m.bola(c - u * 0.1 + (0, 0, 0.4), 2.0), "acero", 0.2, f"ante_{n}")
        m.tinta(m.disco(c + u * 4.5, 3, 0.34, 0, _hacia(u)), "oro", f"ante_{n}")
        m.pon(m.tubo([c + u * 4.8, p - u * 0.9], (1.3, 1.15)), "cuero", 0, f"ante_{n}")
        m.pieza(f"brazo_{n}", h)
        m.funda(f"brazo_{n}", [h - v * 3.4 + (s * 0.6, 0.6, 0), h, c, c + v * 1.6], 7, (0.06, 0.25, 0.44, 0.62, 0.95), puntas="ab", arriba=(0, 0, -1))
        m.cuerno([h + (s * 1.5, 2.6, 0), h + (s * 2.7, 4.3, 0), h + (s * 3.2, 6.2, 0)], (0.95, 0.6, 0.05), "diente", 5, 3, puntas="b", parte=f"pua{s}")
        m.pieza(f"ante_{n}", c)
        m.funda(f"ante_{n}", [c - u * 2.2, c, p - u * 0.6], 7, (0.04, 0.28, 0.52, 0.76, 0.98), puntas="a", arriba=(0, 1, 0))
    # La izquierda señala: sirve para dar órdenes y para atusarse el bigote.
    m.pieza("ante_b", eje["ante_b"])
    o = eje["mano_b"]
    u = (o - eje["ante_b"]) / np.linalg.norm(o - eje["ante_b"])
    al, ar = np.array((1.0, 0, 0)), np.cross((1.0, 0, 0), u)  # el canto de la mano y su dorso
    m.pon(m.tubo([o - u * 0.3 - al * 0.6, o - u * 0.3 + al * 0.6], 1.2), "cuero", 0, "palma")
    m.tinta(m.bloque(o - u * 0.5 + ar * 1.3, (1.3, 1.3, 1.0), 0, _hacia(u)), "acero", "palma")
    for x in (-0.35, 0.45, 1.2):
        m.pon(m.tubo([o + al * x + u * 0.4 + ar * 0.2, o + al * x + u * 1.7 - ar * 0.2, o + al * x + u * 1.5 - ar * 1.3, o + al * x + u * 0.4 - ar * 1.4], (0.6, 0.62, 0.55, 0.45)), "cuero", 0.1, "palma")
    m.funda("palma", [o - u * 1.8, o + u * 2.5], 7, (0.08, 0.4, 0.7, 0.95), puntas="ab", arriba=tuple(ar))
    m.cuerno([o - al * 1.15 + u * 0.3 + ar * 0.1, o - al * 1.25 + u * 1.7 + ar * 0.1, o - al * 1.2 + u * 3.2 - ar * 0.2], (0.72, 0.66, 0.44), "cuero", 4, 3, puntas="b", parte="indice")
    m.cuerno([o - al * 1.3 - u * 0.4 - ar * 0.4, o - al * 1.6 + u * 0.8 - ar * 1.2, o - al * 1.1 + u * 1.9 - ar * 1.3], (0.7, 0.64, 0.42), "cuero", 4, 3, puntas="b", parte="pulgar")
    # --- El yelmo: cerrado, con quilla, visera en te y dos ojos dentro ---------------------------------------------------------------------------------
    m.pon(m.bola((0, 29.7, -0.4), (4.0, 4.0, 4.4)), "acero", 0, "cabeza")
    m.pon(m.bloque((0, 27.4, -0.9), (3.5, 2.5, 3.7), 1.5), "acero", 1.0, "cabeza")
    m.pon(m.tubo([(0, 31.6, -4.0), (0, 29.0, -4.9), (0, 25.6, -5.2)], (0.5, 0.6, 0.45)), "acero", 0.8, "cabeza")
    m.pon(m.curva([(-3.7, 26.0, 0.6), (0, 25.6, 4.0), (3.7, 26.0, 0.6)], (0.7, 0.9, 0.7)), "acero", 0.8, "cabeza")
    m.pon(m.tubo([(-3.5, 30.6, -2.9), (0, 31.1, -5.2), (3.5, 30.6, -2.9)], (0.6, 0.75, 0.6)), "oro", 0.3, "cabeza")
    m.tinta(m.bloque((0, 29.2, -4.6), (3.45, 1.15, 2.8), 0.3), "oro", "cabeza")
    m.tinta(m.bloque((0, 27.0, -5.6), (1.25, 2.6, 1.6), 0.2), "oro", "cabeza")
    m.quita(m.bloque((0, 29.25, -5.6), (3.0, 0.72, 1.7), 0.2), 0.1, "cabeza")
    m.tinta(m.bloque((0, 29.25, -4.4), (3.05, 0.78, 2.6), 0.2), "negro", "cabeza")
    m.tinta(m.bloque((0, 27.0, -5.6), (0.8, 2.2, 1.5), 0.2), "negro", "cabeza")
    for s in (D, I):
        m.tinta(m.bola((s * 1.55, 29.25, -3.8), (0.92, 0.62, 1.4)), "ojo", "cabeza")
        m.tinta(m.bola((s * 1.4, 29.3, -4.2), (0.42, 0.34, 1.4)), "pupila", "cabeza")
        for y in (26.2, 27.2):
            m.tinta(m.bloque((s * 2.5, y, -3.6), (0.62, 0.16, 1.6), 0, giro(z=s * 12)), "negro", "cabeza")  # por donde respira
    m.tinta(m.bloque((0, 32.6, -0.3), (5, 2.2, 0.75)), "oro", "cabeza")
    m.pieza("cabeza", eje["cabeza"])
    m.funda("cabeza", [(0, 24.4, -0.4), (0, 34.0, -0.3)], 12, (0.035, 0.15, 0.3, 0.46, 0.56, 0.68, 0.83, 0.95), puntas="ab", arriba=(0, 0, -1), px=5)
    for s in (D, I):
        m.cuerno([(s * 0.25, 27.1, -5.4), (s * 2.2, 26.3, -6.0), (s * 4.0, 26.9, -5.3), (s * 4.9, 28.6, -4.6), (s * 4.2, 29.3, -4.5)], (0.7, 1.0, 0.7, 0.42, 0.12), "bigote", 4, 5, puntas="b", parte=f"bigote{s}", px=5, desde=45)
    cresta(m, (0, 29.5, -0.3), 3.9, 7.8)
    # --- La alabarda, con el puño que la agarra -------------------------------------------------------------------------------------------------------------
    m.pieza("alabarda", eje["alabarda"])
    with m.en(eje["alabarda"]):
        puno_huesudo(m, "puno", 0.62, D, "cuero", px=4.6)
        m.palo([(0, -16.0, 0), (0, 13.2, 0)], 0.6, "madera", 6, curvo=False, pinta=asta)
        m.palo([(0, -16.8, 0), (0, -15.4, 0)], (0.1, 0.9), "hierro", 4, curvo=False)
        m.torno([(9.0, 1.15), (10.4, 0.72)], "pano", lados=6, px=5)
        m.caja((0, 12.2, 0), (0.95, 1.9, 0.95), "hierro", px=5)
        m.plancha(HOJA, -0.28, 0.28, "hoja", (0, 12.2, 0), giro(y=90), "oro", pinta=filo, px=5)
        m.palo([(0, 13.8, 0), (0, 15.2, 0), (0, 18.8, 0)], (0.55, 1.15, 0.04), "acero", 4, curvo=False, aplasta=(0.45, 1.0), arriba=(0, 0, 1))
    return m


#: La hoja, con el pincho de atrás: x hacia delante, y hacia arriba.
HOJA = [(0.8, 1.5), (2.6, 1.7), (4.6, 3.6), (6.4, 4.4), (7.1, 1.4), (7.0, -1.2), (6.0, -4.2), (4.3, -3.4), (2.6, -1.6), (0.8, -1.4), (-0.8, -0.9), (-2.6, -1.0), (-5.0, -2.8), (-3.0, 1.0), (-0.8, 1.3)]


def filo(P, N):
    """Oro macizo, con el filo claro y la cara del creeper calada en la hoja."""
    x, y = P[..., 0], P[..., 1]
    c = np.ones((*x.shape, 3)) * (238, 178, 56) * (0.82 + 0.3 * ruido(P, 1.3, 2, 8))[..., None]
    borde = np.hypot((x - 1.2) * 0.96, y) 
    c = tono(c, (255, 240, 176), np.where(x > 0, suave(5.0, 5.5, borde), 0) * 0.85)
    return tono(c, (150, 96, 28), ((np.abs(borde - 4.5) < 0.16) & (x > 0)) * 0.7)


def asta(P, N):
    """La madera, con sus virolas de oro y el cuero de la empuñadura."""
    y = P[..., 1]
    c = tonos(hebras(P, (0, 1, 0.05), 0.5, 7.0, 10), (0.25, (70, 42, 28)), (0.55, (112, 70, 44)), (0.85, (152, 100, 62)))
    cuero = (np.abs(y) < 4.4)
    c = np.where(cuero[..., None], np.array((120, 30, 38)) * (0.8 + 0.4 * (((y * 1.3 + np.arctan2(P[..., 0], P[..., 2]) / 6.28) % 1) > 0.25))[..., None], c)
    oro = np.min([np.abs(y - k) for k in (-15.2, -9.0, -4.7, 4.7, 8.6)], 0) < 0.42
    return np.where(oro[..., None], (244, 190, 70), c)


def cresta(m, c, r0, r1, n=7, lado=78):
    """El penacho de centurión, de oreja a oreja: dos caras de cerdas y un canto un poco más bajo, para que las puntas asomen como las de un cepillo."""
    angulos = np.radians(np.linspace(-lado, lado, n + 1))
    grueso = lambda r: 0.95 - 0.35 * (r - r0) / (r1 - r0)
    punto = lambda a, r, z: (c[0] + math.sin(a) * r, c[1] + math.cos(a) * r, c[2] + z)

    def cerdas(P, N):
        x, y = P[..., 0] - c[0], P[..., 1] - c[1]
        r, a = np.hypot(x, y), np.arctan2(x, y) * 6.0
        v = ruido(np.stack((a / 0.34, r / 4.0, P[..., 2] * 0.2), -1), 1.0, 1, 19)
        return tonos(v * 0.7 + 0.5 * suave(r0, r1, r), (0.25, (108, 12, 28)), (0.6, (190, 28, 44)), (1.0, (244, 84, 76)))

    def corte(P):
        x, y = P[..., 0] - c[0], P[..., 1] - c[1]
        a = np.arctan2(x, y) * 6.0
        return np.hypot(x, y) < r1 - 0.15 - 0.75 * np.abs((a * 1.35) % 1 - 0.5) * 2 - 0.3 * ruido(np.stack((a, a * 0, a * 0), -1), 0.5, 1, 20)

    m.paleta["penacho"]["pinta"] = cerdas
    m.manto([[punto(a, r, -grueso(r)) for a in angulos[::-1]] for r in (r1 / math.cos(angulos[-1] / n), r0)], "penacho", corte=corte, dos=False, px=5.5)
    m.manto([[punto(a, r, grueso(r)) for a in angulos] for r in (r1 / math.cos(angulos[-1] / n), r0)], "penacho", corte=corte, dos=False, px=5.5)
    m.manto([[punto(a, r1 - 0.8, z) for a in angulos[::-1]] for z in (0.62, -0.62)], "penacho", dos=False, px=5.5)
    for a, s in ((angulos[0], 1), (angulos[-1], -1)):
        m.manto([[punto(a, r1 - 0.8, -0.62 * s), punto(a, r1 - 0.8, 0.62 * s)], [punto(a, r0, -0.95 * s), punto(a, r0, 0.95 * s)]], "penacho", dos=False, px=5.5)


def _hacia(u):
    """Un giro que lleva el eje `y` a esa dirección."""
    x = np.cross(u, (0.3, 0.1, 1))
    x /= np.linalg.norm(x)
    return np.stack((x, u, np.cross(x, u)), -1)


def figura(molde):
    f = montar("capitan", 1.25, 1.2, 2.95, HUESOS, molde, {"capa": dict(largo=(0, -15, 2.4), fuerza=58, freno=4.6, peso=0.28, suelo=0.5), "faldon": dict(largo=(0, -9, -1.4), fuerza=170, freno=13, peso=0.3, sigue=0.95)})
    de_pie(f, HUESOS)
    f.mira("cabeza", 0.85, 28, 60)
    f.muelle("capa", "gx", 40, 4.4, frente=-5.6, sube=7, tope=52).muelle("capa", "gy", 40, 5, giro=-8, tope=24).muelle("faldon", "gx", 60, 5, frente=-2.0, sube=5, tope=30)
    f.onda("capa", "gx", 3.4, 1.9, 0, "anda").onda("capa", "gz", 2.2, 1.3, 0.3, "anda").onda("capa", "gx", 1.3, 0.21, 0, "quieto").onda("torso", "gx", 0.9, 0.26, 0, "quieto")
    A, B = MANO_A, MANO_B
    LARGO = 16.8  # de la mano al regatón
    c = lambda x=0, y=0, z=0, gx=0, gy=0, gz=0: dict(sitio=(x, y, z), giro=(gx, gy, gz))
    arma = lambda en, punta, cara=(0, -1, 0): {"@mano_a": dict(en=en), "alabarda": apunta(-np.array(punta, float), cara)}  # hacia dónde van la punta y el filo
    apoya = lambda mano, punta: con_punta(mano, punta, LARGO, arma="alabarda")
    otra = lambda x, y, z: {"@mano_b": dict(en=(x, y, z))}
    sujeta = lambda en, punta, d: otra(*(np.array(en, float) + np.array(punta, float) / np.linalg.norm(punta) * d))  # la izquierda, en el asta
    tela = lambda k: {"faldon": (k, 0, 0)}
    jarras = {**otra(7.0, 15.4, -1.6), **codo(f, "b", (1, -0.1, 0.55))}
    planta = apoya((A[0], A[2]), (A[0], 0, A[2]))
    nada = {"cadera": c(0.5, 0, 0, 0, 0, 1.4), "torso": (3, 0, -1.6), "cabeza": (0, 0, 0), **planta, **jarras, **tela(0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0)}

    # Pasa revista, se atusa el bigote y pide silencio con dos golpes de alabarda.
    def atusa(k, a=0.0):
        """La mano, en la guía izquierda del bigote. @param a la vuelta que le lleva dada"""
        return {**otra(7.1 + 0.6 * math.cos(a) * k, 27.5 + 0.65 * math.sin(a) * k, -6.2), **codo(f, "b", (0.9, -0.8, -0.3))}

    bota = lambda y: apoya((A[0], A[2]), (A[0], y, A[2]))
    f.marcha("reposo", 7.0, rumbo="quieto", claves=junta([
        (0, nada), (0.06, {"cabeza": (2, 30, 0)}), (0.15, {"cabeza": (0, 34, 2), "torso": (4, 6, -1.6)}), (0.22, {"cabeza": (3, -24, 0)}), (0.30, {"cabeza": (0, -30, -2), "torso": (4, -5, -1.6)}),
        (0.37, {"cabeza": (4, -6, -5), "torso": (5, 0, -1), **atusa(0)})],
        [(0.39 + 0.0125 * i, atusa(1, i * math.pi / 2)) for i in range(13)], [
        (0.46, {"cabeza": (8, -10, -8), "torso": (7, 0, -1), "cadera": c(0.7, 0.1, 0, 0, 0, 1.8)}), (0.55, {"cabeza": (7, -5, -7), **atusa(0)}), (0.575, {**otra(9.8, 29.2, -7.4), "cabeza": (2, 2, 0)}, "golpe"), (0.60, {**otra(10.0, 28.6, -7.2), "cabeza": (4, 0, 0)}),
        (0.68, {**jarras, "cabeza": (2, 6, 0), "torso": (3, 0, -1.6), "cadera": c(0.5, 0, 0, 0, 0, 1.4)}),
        (0.74, {**bota(0)}), (0.765, {**bota(2.0), "cabeza": (5, 0, 0)}), (0.785, {**bota(0), "cabeza": (-4, 0, 0)}, "golpe"), (0.81, {**bota(0)}), (0.835, {**bota(2.4), "cabeza": (6, 0, 0)}), (0.855, {**bota(0), "cabeza": (-5, 0, 0), "torso": (1, 0, -1.6)}, "golpe"), (0.90, {"cabeza": (1, 0, 0), "torso": (4, 0, -1.6)}), (1, nada)]))
    # Desfila: pecho fuera, el brazo bien arriba y la alabarda marcando el paso como un bastón.
    paso = lambda s: {"cadera": c(0.4 * s, -1.0, 0, 0, 7 * s, 1 * s), "torso": (4, -12 * s, -1.5 * s), "cabeza": (1, 6 * s, 0), "brazo_b": (-34 * s + 4, 0, 5), "ante_b": (14 - 12 * s, 0, 0), **tela(12)}
    pasa = lambda s: {"cadera": c(1.0 * s, 0.25, 0, 0, 0, 2 * s), "torso": (5, 0, -2 * s), "cabeza": (0, 0, 0), **tela(7)}
    clava = lambda z, y=0.0, m=None: apoya((A[0], -5.8 if m is None else m), (A[0] - 0.4, y, z))
    anda(f, "andar", 21, 2.5, [(0, {**paso(1), **clava(-2.0, 1.2, -5.2)}), (0.25, {**pasa(1), **clava(-6.0, 1.7, -5.8)}), (0.42, clava(-9.6, 1.4, -7.0)), (0.5, {**paso(-1), **clava(-9.4, 0, -7.2)}, "golpe"), (0.75, pasa(-1)), (0.82, clava(-2.7, 0, -5.0), "lineal"), (1, {**paso(1), **clava(-2.0, 1.2, -5.2)})],
         alto=3.4, apoyo=0.58, punta=24, bola=4.2, talon=1.9, tobillo=2.8, retraso={"cabeza": 0.03, "ante_b": 0.05})
    # A la carga, con la alabarda en ristre.
    ristre = lambda x, y, z, k=0.0: arma((x, y, z), (0.14, 0.10 + k, -1), (-0.5, -0.86, 0))
    corre = lambda s: {"cadera": c(0.4 * s, -2.0, -0.6, -6, 9 * s, 1.5 * s), "torso": (-15, -8 * s + 8, 0), "cabeza": (16, 2 * s - 6, 0), "brazo_b": (-42 * s + 6, 0, 8), "ante_b": (52 - 10 * s, 0, 0), **tela(20)}
    vuela = lambda s: {"cadera": c(0.6 * s, 0.5, -0.6, -6, 3 * s, -1 * s), "torso": (-18, -3 * s + 8, 0), "cabeza": (19, -6, 0), **tela(30)}
    anda(f, "correr", 36, 4.5, [(0, {**corre(1), **ristre(-9.6, 15.0, -2.6)}), (0.14, {"cadera": c(0.6, -2.7, -0.4, -5, 6, 1.5), **ristre(-9.6, 14.2, -2.2, 0.05)}), (0.38, {**vuela(1), **ristre(-9.4, 16.0, -4.0, -0.05)}), (0.5, {**corre(-1), **ristre(-9.6, 15.0, -3.4)}), (0.64, {"cadera": c(-0.6, -2.7, -0.4, -5, -6, -1.5), **ristre(-9.6, 14.2, -3.0, 0.05)}), (0.88, {**vuela(-1), **ristre(-9.4, 16.0, -3.2, -0.05)}), (1, {**corre(1), **ristre(-9.6, 15.0, -2.6)})],
         alto=5.0, apoyo=0.36, punta=34, bola=5.0, talon=1.9, tobillo=2.8, retraso={"cabeza": 0.02, "ante_b": 0.03})
    alza = clava(-5.4, 1.4, -5.4)
    f.marcha("girarse", 46, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, {**alza, "cadera": c(0.8, -0.7, 0, 0, 0, 1.5), "torso": (4, 0, 0), **tela(6)}), (0.25, {"cadera": c(0, -0.2)}), (0.5, {"cadera": c(-0.8, -0.7, 0, 0, 0, -1.5)}), (0.75, {"cadera": c(0, -0.2)}), (1, {**alza, "cadera": c(0.8, -0.7, 0, 0, 0, 1.5), "torso": (4, 0, 0), **tela(6)})], rumbo="giro", alto=2.6)

    # Hachazo con las dos manos, de arriba abajo.
    def hacha(en, punta, cara, d=-6.5):
        return {**arma(en, punta, cara), **sujeta(en, punta, d)}

    f.gesto("ataca", [
        (0, {}),
        (0.11, {"cadera": c(-1.0, -1.0, 1.6, 3, 16, 0), "torso": (10, 24, 4), "cabeza": (-4, -34, 0), **hacha((-10.0, 21.4, -0.6), (-0.34, 0.60, 0.72), (-0.3, 0.72, -0.6)), **codo(f, "b", (0.3, -1, -0.2)), "@pie0": (0, 2.2, -3.0), **tela(8)}, "frena"),
        (0.165, {**hacha((-10.2, 20.8, -5.4), (-0.62, 0.74, -0.12), (-0.2, -0.3, -0.9))}, "golpe"),
        (0.205, {"cadera": c(0, -2.0, -2.0, -2, 0, 0), "torso": (-10, 0, 0), **hacha((-8.0, 19.4, -10.6), (-0.42, 0.42, -0.80), (0, -0.85, -0.45)), "@pie0": (0.2, 0.3, -6.0), **tela(22)}, "lineal"),
        (0.25, {"cadera": c(0.6, -3.4, -4.0, -6, -12, 0), "torso": (-26, -16, -2), "cabeza": (20, 22, 0), **hacha((-4.0, 15.0, -14.0), (0.10, -0.34, -0.94), (0, -0.94, 0.34)), "@pie0": (0.2, 0, -6.0), **tela(34)}, "golpe"),
        (0.32, {**hacha((-4.0, 16.2, -13.8), (0.10, -0.20, -0.98), (0, -0.98, 0.2)), "torso": (-21, -14, -2)}, "frena"),
        (0.45, {"cadera": c(0, -1.4, -1.6, 0, -4, 0), "torso": (-6, -4, 0), "cabeza": (6, 6, 0), **arma((-9.0, 18.8, -9.0), (0.05, 0.86, -0.50), (0, -0.5, -0.86)), **otra(5.0, 17.0, -7.0), "@pie0": (0.1, 1.5, -2.8), **tela(12)}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Estocada a fondo, como en la sala de armas: el brazo de atrás, en alto.
    f.gesto("ataca2", [
        (0, {}),
        (0.12, {"cadera": c(-0.6, -1.6, 2.4, 2, 24, 0), "torso": (2, 26, 2), "cabeza": (0, -46, 0), **arma((-10.2, 17.6, 3.6), (0.20, 0.06, -1), (-1, 0, -0.2)), **otra(4.4, 19.0, -10.4), **codo(f, "b", (0.6, -1, 0)), "@pie0": (-0.6, 2.6, -2.6), **tela(10)}, "frena"),
        (0.20, {"@pie0": (-0.8, 1.2, -7.4)}),
        (0.25, {"cadera": c(0.2, -4.6, -5.0, -3, -16, 0), "torso": (-14, -22, 0), "cabeza": (12, 34, 0), **arma((-6.8, 18.8, -17.0), (0.10, 0.02, -1), (-1, 0, 0)), **otra(12.6, 24.0, 4.0), **codo(f, "b", (0.4, 0.2, 1)), "@pie0": (-0.8, 0, -8.6), "@pie1": dict(sitio=(0, 0.6, 0.6), giro=(-14, 0, 0)), **tela(40)}, "golpe"),
        (0.33, {"cadera": c(0.2, -4.9, -5.2, -3, -17, 0), **arma((-6.7, 18.6, -17.5), (0.10, 0.0, -1), (-1, 0, 0)), **otra(12.2, 25.0, 4.4)}, "frena"),
        (0.47, {"cadera": c(0, -1.8, -1.8, 0, -4, 0), "torso": (-3, -4, 0), "cabeza": (4, 8, 0), **arma((-9.6, 18.0, -8.0), (0.05, 0.80, -0.60), (0, -0.6, -0.8)), **otra(9.0, 17.0, -2.0), "@pie0": (-0.2, 1.8, -3.4), "@pie1": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), **tela(12)}),
        (0.6, nada)],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # «¡A por ellos!»: un golpe de alabarda para que se callen, coge aire con el brazo en alto y señala a quién.
    manda = lambda y=0.0, z=0.0: {**otra(4.0, 24.0 + y, -19.0 + z), **codo(f, "b", (0.6, -1, 0))}
    f.gesto("presenta", [
        (0, {}),
        (0.16, {**bota(2.0), "cabeza": (8, 0, 0), "torso": (6, 0, 0)}), (0.26, {**bota(0), "cabeza": (-6, 0, 0), "torso": (-2, 0, 0), "cadera": c(0, -0.8, 0)}, "golpe"), (0.36, {"cabeza": (0, 0, 0), "torso": (2, 0, 0), "cadera": c()}),
        (0.72, {"cadera": c(-0.6, 0.3, 1.2, 4, 6, 0), "torso": (13, 10, -3), "cabeza": (12, -12, 0), **otra(8.8, 32.0, -1.6), **codo(f, "b", (1, -0.3, 0.2)), **tela(0)}, "frena"), (0.84, {"torso": (14, 11, -3), "cabeza": (13, -12, 0), **otra(8.9, 32.6, -1.0)}),
        (0.90, {"@pie0": (0, 2.0, -3.4)}), (0.96, {"cadera": c(0.4, -2.2, -3.0, -4, 9, 0), "torso": (-12, 15, 0), "cabeza": (14, -21, 0), **manda(), "@pie0": (0, 0, -5.4), **tela(24)}, "golpe"),
        *[(1.06 + 0.1 * i, {"torso": (-10 - 2.5 * (i % 2), 15, 0), "cabeza": (16 - 7 * (i % 2), -21, 0), **manda(0.5 - 0.9 * (i % 2), -0.3 * (i % 2))}) for i in range(6)],
        (1.78, {"cadera": c(0.2, -0.8, -1.0, 0, 2, 0), "torso": (-3, 4, 0), "cabeza": (4, -4, 0), **otra(8.6, 18.4, -6.0), "@pie0": (0, 1.4, -2.2), **tela(8)}), (2.0, nada)], entra=0.14, ondas=0.5, mirada=0.8)
    f.gesto("encaja", [(0, {}), (0.05, {"cadera": c(0, 0, 1.2), "torso": (8, -7, 4), "cabeza": (11, 12, -11), "brazo_b": (-10, 0, 14)}, "frena"), (0.16, {"torso": (-4, 3, -2), "cabeza": (-6, -5, 5)}),
                       (0.35, {"cadera": c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "brazo_b")}})], suma=True)
    # Encaja el golpe, se cuadra, saluda y se cae de espaldas, tieso como un soldadito de plomo.
    cae = lambda g, y, z: {"cuerpo": dict(giro=(g, 0, 0), sitio=(0, y, z))}
    patas = lambda a, b=0.0: {"muslo0": (a, 0, 3), "cana0": (-b, 0, 0), "pie0": (b - 8, -8, 0), "muslo1": (a, 0, -3), "cana1": (-b, 0, 0), "pie1": (b - 8, 8, 0)}
    def vence(grados, x=-10.8, z=-5.4):
        """La alabarda, que cae hacia atrás sobre el regatón."""
        a = math.radians(grados)
        sube = np.array((-0.06 * math.sin(a), math.cos(a), math.sin(a)))
        return arma(np.array((x, 1.0 * math.sin(a), z)) + sube * LARGO, sube, (-math.sin(a), 0, -math.cos(a)))

    fuera = codo(f, "a", (-1, -0.1, 0.05))
    f.gesto("muere", [
        (0, {}),
        (0.08, {"cadera": c(0, 0, 1.4, 4, 0, 0), "torso": (12, -8, 5), "cabeza": (16, 12, -14), **otra(12.4, 18.0, -4.0), **codo(f, "b", (1, -0.4, 0.3)), **vence(0)}, "frena"),
        (0.27, {**cae(0, 0, 0), "cadera": c(0, 0.3, 0), "torso": (6, 0, 0), "cabeza": (4, 0, 0), **otra(7.8, 27.6, -6.0), **codo(f, "b", (1, 0.1, -0.1)), **patas(0), "hombro_a": c()}, "rebota"),
        (0.44, {**cae(5, 0, 0), **otra(8.0, 27.9, -4.0), **vence(4)}), (0.64, vence(30), "golpe"), (0.71, vence(60), "lineal"),
        (0.76, {**cae(90, 5.9, -9.0), "torso": (2, 0, 0), "cabeza": (-6, 0, 0), **patas(2, 2), **otra(8.6, 11.9, 18.0), **vence(89.5, -12.0), **fuera}, "golpe"),
        (0.84, {**cae(84, 7.2, -9.0), "cabeza": (6, 6, 0), **patas(34, 8), **otra(12.0, 9.6, 14.0), **vence(88, -12.2)}, "frena"),
        (0.93, {**cae(90, 5.8, -9.0), "cabeza": (-9, 12, 0), **patas(0, 0), **otra(14.4, 3.0, 7.0), **codo(f, "b", (1, 0, 0.1)), **vence(89.5, -12.4)}, "golpe"),
        (1.0, {"cabeza": (-9, 20, 0), **patas(-2, 0), **otra(14.6, 2.2, 6.4)})],
        planta=False, entra=0.05, ondas=0, mirada=0)
    return f
