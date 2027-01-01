"""El Cerril: un jabalí enorme, todo hombros, con la crin encendida y las lanzas de otras cacerías clavadas en el lomo."""

import numpy as np

from criaturas.criatura import montar, quieta
from criaturas.pelaje import hebras, hierro, hueso, madera, ruido, suave, tono, tonos
from escultor import giro
from generar_fieras import peana
from molde import Molde

ATRAS = (0.0, -0.42, 0.9)


def pelo(P, N):
    r = hebras(P, ATRAS, 0.75, 4.2, 2)
    q = hebras(P, ATRAS, 2.2, 8.0, 5)
    t = 0.55 * r + 0.45 * q
    c = tonos(t, (0.22, (58, 38, 32)), (0.45, (98, 66, 48)), (0.62, (134, 94, 66)), (0.82, (172, 128, 92)))
    # El lomo, más oscuro y rojizo; las patas, casi negras.
    c = tono(c, c * np.array((0.80, 0.60, 0.56)), suave(28, 37, P[..., 1]) * 0.9)
    return tono(c, c * np.array((0.50, 0.46, 0.50)), suave(11, 3.5, P[..., 1]))


def cara_(P, N):
    """La cabeza: el hocico, pelado y más oscuro; las mejillas, claras."""
    c = pelo(P, N)
    c = tono(c, c * 1.28 + 10, suave(3.5, 7.0, np.abs(P[..., 0])) * suave(-31, -25, P[..., 2]) * suave(27, 21, P[..., 1]))
    return tono(c, np.array((112, 74, 66)) * (0.8 + 0.4 * ruido(P, 1.2, 2, 8))[..., None], suave(-31.5, -37, P[..., 2]) * 0.75)


def oreja(P, N):
    return tono(pelo(P, N), np.array((176, 104, 92)) * (0.82 + 0.3 * ruido(P, 1.0, 2, 4))[..., None], suave(0.15, 0.5, -N[..., 2]))


def ojo(P, N):
    r = np.hypot(np.abs(P[..., 0]) - 6.3, P[..., 1] - 25.5)
    return tonos(r, (0.0, (255, 244, 170)), (0.55, (255, 176, 48)), (1.1, (255, 84, 28)), (1.7, (168, 26, 14)))


PALETA = {
    "piel": dict(c=(1, 1, 1), pinta=pelo, bulto=lambda P: 0.55 * hebras(P, ATRAS, 0.8, 3.6, 2)),
    "cara": dict(c=(1, 1, 1), pinta=cara_, bulto=lambda P: 0.42 * hebras(P, ATRAS, 0.8, 3.0, 2)),
    "oreja": dict(c=(1, 1, 1), pinta=oreja),
    "mechon": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(hebras(P, (0, 1, 0), 0.5, 5, 3) * 0.6 + suave(19, 11, P[..., 1]) * 0.5, (0.1, (70, 24, 22)), (0.5, (160, 52, 30)), (0.9, (240, 138, 60)))),
    "trapo": dict(c=(132, 40, 38), pinta=lambda P, N: 0.75 + 0.45 * ruido(P, 0.9, 2, 51)),
    "cuerda": dict(c=(176, 148, 100), pinta=lambda P, N: 0.72 + 0.4 * (np.sin(P[..., 1] * 5.5 + P[..., 0] * 3) > 0)),
    "hocico": dict(c=(186, 112, 102), pinta=lambda P, N: 0.84 + 0.3 * ruido(P, 0.9, 2, 12), brillo=0.22, filo=0.2),
    "negro": dict(c=(30, 22, 24), brillo=0.12),
    "parpado": dict(c=(70, 46, 38), pinta=lambda P, N: 0.8 + 0.4 * ruido(P, 0.9, 2, 9), filo=0.5),
    "boca": dict(c=(112, 34, 38), brillo=0.25),
    "pezuna": dict(c=(50, 42, 44), pinta=lambda P, N: 0.8 + 0.45 * ruido(P, (1.5, 0.5, 1.5), 2, 6), brillo=0.28, filo=0.5),
    "cicatriz": dict(c=(196, 132, 116), pinta=lambda P, N: 0.9 + 0.2 * ruido(P, 0.8, 2, 15), filo=0.1),
    "colmillo": dict(c=(1, 1, 1), pinta=hueso, brillo=0.3, filo=0.25),
    "hierro": dict(c=(1, 1, 1), pinta=hierro, metal=0.5, brillo=0.4, filo=0.5),
    "madera": dict(c=(1, 1, 1), pinta=madera, filo=0.35),
    "ojo": dict(c=(1, 1, 1), pinta=ojo, luz=True),
}


def crin(alto, hebra):
    return tonos(alto * 0.85 + 0.25 * (hebra - 0.5), (0.0, (58, 20, 20)), (0.35, (128, 36, 26)), (0.7, (206, 78, 34)), (1.0, (246, 148, 66)))


def barba(alto, hebra):
    return tonos(alto + 0.3 * (hebra - 0.5), (0.0, (78, 52, 42)), (0.6, (138, 98, 72)), (1.0, (190, 150, 114)))


HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", (0, 22, 3)),
    "pecho": ("tronco", (0, 24, 3)),
    "grupa": ("tronco", (0, 23, 4)),
    "cabeza": ("pecho", (0, 25, -16)),
    "mandibula": ("cabeza", (0, 20.5, -23)),
    "oreja0": ("cabeza", (5.6, 30.0, -19.5)),
    "oreja1": ("cabeza", (-5.6, 30.0, -19.5)),
    "cola": ("grupa", (0, 27.5, 23.0)),
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {
        "brazo": ("pecho", (s * 8.4, 21, -9)), "antebrazo": (f"brazo{k}", (s * 8.6, 11.4, -5.0)), "mano": (f"antebrazo{k}", (s * 8.2, 4.4, -9.0)),
        "muslo": ("grupa", (s * 7.2, 21, 14)), "pierna": (f"muslo{k}", (s * 7.6, 11.6, 10.6)), "pie": (f"pierna{k}", (s * 7.6, 6.0, 15.4))}.items()},
}


def esculpir(px=3.2, menos=1.0):
    m = Molde(PALETA, px)
    m.menos = menos
    eje = {h: e for h, (_, e) in HUESOS.items()}
    # --- El tronco -------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 23.5, -4), (11.6, 12.4, 13)), "piel", 0, "tronco")
    m.pon(m.bola((0, 30.6, -6.0), (8.6, 9.0, 10.8)), "piel", 6, "tronco")
    m.pon(m.bola((0, 19.8, 5), (10.4, 9.6, 13)), "piel", 6, "tronco")
    m.pon(m.bola((0, 22.4, 14.5), (9.2, 9.6, 9.4)), "piel", 6, "tronco")
    m.pon(m.tubo([(0, 26, -12), (0, 24.5, -21)], (10.2, 7.6)), "piel", 5, "tronco")
    for s in (1, -1):
        m.pon(m.bola((s * 8.8, 21.5, -9.5), (4.6, 9, 6.6)), "piel", 3.5, "tronco")
        m.pon(m.bola((s * 7.4, 21, 14), (4.2, 8.2, 7)), "piel", 3.5, "tronco")
    for dz in (0, 2.6, 5.2):  # las cicatrices de un zarpazo
        m.tinta(m.curva([(13.4, 29.4, 0 + dz), (13.6, 24, 1.6 + dz), (12.6, 17.6, 4.4 + dz)], (0.25, 0.75, 0.2)), "cicatriz", "tronco")
    # Las patas, para que su sombra quede pintada en el cuerpo.
    for k, s in ((0, 1), (1, -1)):
        m.pon(m.tubo([eje[f"brazo{k}"], eje[f"antebrazo{k}"]], (5.2, 3.7)), "piel", 0, f"brazo{k}")
        m.pon(m.bola((s * 8.9, 12.2, -4.4), (2.9, 3.0, 3.0)), "piel", 1.5, f"brazo{k}")
        m.pon(m.tubo([eje[f"antebrazo{k}"], eje[f"mano{k}"]], (3.3, 2.15)), "piel", 0, f"antebrazo{k}")
        m.pon(m.bola(eje[f"mano{k}"], 2.35), "piel", 0, f"mano{k}")
        m.pon(m.bloque((s * 8.2, 1.55, -10.4), (3.1, 1.55, 3.3), 1.3), "pezuna", 1.0, f"mano{k}")
        m.pon(m.tubo([eje[f"muslo{k}"], eje[f"pierna{k}"]], (6.4, 3.9)), "piel", 0, f"muslo{k}")
        m.pon(m.tubo([eje[f"pierna{k}"], eje[f"pie{k}"]], (3.5, 2.3)), "piel", 0, f"pierna{k}")
        m.pon(m.tubo([eje[f"pie{k}"], (s * 7.6, 2.4, 13.2)], (2.25, 2.2)), "piel", 0, f"pie{k}")
        m.pon(m.bloque((s * 7.6, 1.5, 12.0), (2.9, 1.5, 3.2), 1.2), "pezuna", 1.0, f"pie{k}")
        for donde, x, z in (("mano", 8.2, -13.6), ("pie", 7.6, 8.9)):  # la pezuña, partida
            m.tinta(m.bloque((s * x, 1.0, z), (0.42, 2.0, 3.0), 0.1), "negro", f"{donde}{k}")
    # --- La cabeza ---------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 24.4, -22), (8.0, 8.4, 8)), "cara", 0, "cabeza")
    m.pon(m.bola((0, 27.6, -25), (6.0, 3.8, 6)), "cara", 3, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 5.2, 21.2, -23.5), (4.4, 5.2, 5.6)), "cara", 3, "cabeza")
    m.pon(m.tubo([(0, 23.4, -26), (0, 20.2, -37)], (6.2, 4.3)), "cara", 3.5, "cabeza")
    m.pon(m.tubo([(0, 27.2, -27), (0, 22.6, -38)], (2.4, 2.0)), "cara", 2.5, "cabeza")
    for y, z in ((25.9, -30.6), (25.0, -32.8), (24.1, -35)):  # arrugas del hocico
        m.quita(m.tubo([(-3.4, y - 0.9, z + 0.4), (0, y + 0.5, z), (3.4, y - 0.9, z + 0.4)], (0.4, 0.42, 0.4)), 0.7, "cabeza")
    for s in (1, -1):
        m.pon(m.tubo([(s * 2.0, 27.6, -31), (s * 7.4, 29.6, -26)], (1.5, 1.9)), "cara", 1.2, "cabeza")           # el ceño
        m.quita(m.bola((s * 6.6, 25.4, -29.6), (2.0, 1.7, 2.0)), 0.8, "cabeza")
        m.tinta(m.bola((s * 6.4, 25.4, -28.8), (2.7, 2.2, 2.6)), "negro", "cabeza")
        m.pon(m.bola((s * 5.7, 25.5, -28.3), (1.6, 1.35, 1.6)), "ojo", 0, "cabeza")
        m.pon(m.tubo([(s * 4.4, 19.0, -30), (s * 4.0, 17.9, -36)], (2.0, 1.7)), "cara", 1.4, "cabeza")            # el belfo
        m.tinta(m.bloque((s * 5.6, 28.15, -29.0), (3.4, 1.55, 3.2), 0.3, giro(z=s * 20)), "parpado", "cabeza")
    m.tinta(m.curva([(3.6, 32, -27), (6.0, 27.4, -30.4), (7.4, 21.4, -30.0), (7.0, 18, -28)], (0.3, 0.7, 0.7, 0.25)), "cicatriz", "cabeza")
    m.pon(m.disco((0, 19.9, -39.3), 4.6, 1.35, 0.9, giro(x=78)), "hocico", 0.5, "cabeza")
    for s in (1, -1):
        m.quita(m.bola((s * 1.85, 20.1, -41.0), (0.95, 1.45, 1.3)), 0.4, "cabeza")
        m.tinta(m.bola((s * 1.85, 20.1, -40.3), (1.1, 1.6, 1.3)), "negro", "cabeza")
    m.tinta(m.bloque((0, 15.0, -32), (4.4, 1.9, 8)), "boca", "cabeza")
    # La quijada.
    m.pon(m.tubo([(0, 18.0, -23.5), (0, 15.7, -35.6)], (4.4, 2.6)), "cara", 0, "mandibula")
    m.pon(m.bola((0, 16.4, -25), (4.8, 3.2, 5)), "cara", 2, "mandibula")
    m.tinta(m.bloque((0, 18.6, -32), (2.6, 1.7, 6.5)), "boca", "mandibula")
    # --- Las mallas ---------------------------------------------------------------------------------------------------------------
    m.pieza("pecho", eje["pecho"], np.add(eje["pecho"], (0, 3, -9)))
    m.funda("tronco", [(0, 24.4, -22), (0, 25, -12), (0, 24, -3), (0, 22.5, 8)], 14, (0.08, 0.24, 0.39, 0.54, 0.69, 0.84, 1.0), puntas="a")
    m.pieza("grupa", eje["grupa"])
    m.funda("tronco", [(0, 22.5, 0), (0, 22, 9), (0, 22.4, 16), (0, 23.4, 24.4)], 14, (0, 0.22, 0.42, 0.6, 0.75, 0.875, 0.96), puntas="b")
    m.pieza("cabeza", eje["cabeza"], np.add(eje["cabeza"], (0, 0, -12)))
    m.funda("cabeza", [(0, 24.5, -15), (0, 24.6, -22), (0, 23.2, -29), (0, 20.3, -38), (0, 19.9, -41)], 12, (0.10, 0.22, 0.34, 0.45, 0.55, 0.66, 0.78, 0.89, 0.935, 0.978), puntas="b")
    m.pieza("mandibula", eje["mandibula"])
    m.funda("mandibula", [(0, 17.6, -20), (0, 16.6, -28), (0, 15.6, -38.4)], 8, (0.06, 0.28, 0.52, 0.76, 0.94), puntas="ab")
    for k, s in ((0, 1), (1, -1)):
        m.pieza(f"oreja{k}", eje[f"oreja{k}"])
        punta = (s * 13.0, 36.2, -15.2) if k == 0 else (s * 13.4, 32.0, -14.4)  # una, caída
        m.cuerno([eje[f"oreja{k}"], (s * 8.6, 33.0, -18.4), punta], (2.0, 3.1, 0.15), "oreja", 6, 5, puntas="b", aplasta=(1.0, 0.36), arriba=(0, 0.35, -1))
        m.pieza(f"brazo{k}", eje[f"brazo{k}"])
        m.funda(f"brazo{k}", [(s * 8.4, 25.4, -10.4), eje[f"brazo{k}"], eje[f"antebrazo{k}"], (s * 8.7, 8.4, -4.2)], 8, (0.12, 0.34, 0.56, 0.74, 0.9), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"antebrazo{k}", eje[f"antebrazo{k}"])
        m.funda(f"antebrazo{k}", [(s * 8.7, 13.8, -3.6), eje[f"antebrazo{k}"], eje[f"mano{k}"], (s * 8.1, 2.6, -10.0)], 7, (0.1, 0.34, 0.6, 0.84), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"mano{k}", eje[f"mano{k}"])
        m.funda(f"mano{k}", [(s * 8.2, 7.4, -8.8), (s * 8.2, 3.6, -9.6), (s * 8.2, 0, -10.4)], 8, (0.14, 0.46, 0.68, 0.995), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"muslo{k}", eje[f"muslo{k}"])
        m.funda(f"muslo{k}", [(s * 7.0, 25.6, 16), eje[f"muslo{k}"], eje[f"pierna{k}"], (s * 7.6, 8.2, 9.0)], 8, (0.12, 0.34, 0.56, 0.76, 0.92), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"pierna{k}", eje[f"pierna{k}"])
        m.funda(f"pierna{k}", [(s * 7.6, 12.2, 10.0), eje[f"pie{k}"], (s * 7.6, 5.0, 16.3)], 7, (0.1, 0.45, 0.8, 0.94), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"pie{k}", eje[f"pie{k}"])
        m.funda(f"pie{k}", [(s * 7.6, 8.8, 16.2), (s * 7.6, 3.8, 13.6), (s * 7.6, 0, 12.0)], 8, (0.1, 0.5, 0.72, 0.995), puntas="ab", arriba=(0, 0, -1))
    # --- Los colmillos -------------------------------------------------------------------------------------------------------------
    for s in (1, -1):
        m.pieza("cabeza", eje["cabeza"])
        m.cuerno([(s * 4.2, 18.6, -33), (s * 8.6, 17.4, -36.4), (s * 11.6, 21.4, -38.6), (s * 10.6, 28.4, -37.2)], (1.9, 1.95, 1.4, 0.12), "colmillo", 6, 7)
        m.pieza("mandibula", eje["mandibula"])
        m.cuerno([(s * 2.6, 16.2, -33.4), (s * 5.4, 17.0, -36.0), (s * 5.8, 21.0, -36.2)], (1.15, 1.05, 0.12), "colmillo", 5, 5)
    m.pieza("cabeza", eje["cabeza"])
    m.cuerno([(-7.4, 17.2, -35.4), (-9.0, 17.6, -36.8)], (2.45, 2.45), "hierro", 7, 2, puntas="")
    # --- El pelo suelto -------------------------------------------------------------------------------------------------------------
    atras = lambda t: (0, 0.86, 0.5)
    m.pieza("cabeza", eje["cabeza"])
    for x, h in ((0, 6.4), (2.5, 5.0), (-2.5, 5.0)):
        m.flecos([(x * 0.7, 29.4, -29.5), (x, 32.2, -24), (x * 1.2, 32.8, -16.5)], lambda t, x=x: (x * 0.12, 0.8, 0.6), lambda t, h=h: h * (0.45 + 0.6 * t), crin, 3, 2.5, 0.5, semilla=int(7 + x))
    m.pieza("pecho", eje["pecho"])
    for x, h in ((0, 9.5), (2.9, 7.6), (-2.9, 7.6), (5.6, 5.2), (-5.6, 5.2)):
        baja = abs(x) * 0.33
        m.flecos([(x, 32.0 - baja, -18), (x * 1.05, 37.0 - baja, -9), (x * 1.05, 36.0 - baja, -1), (x, 31.0 - baja, 6.5)], lambda t, x=x: (x * 0.1, 0.86, 0.5), lambda t, h=h: h * (0.72 + 0.4 * np.sin(np.pi * min(1, t * 1.25))), crin, 4, 2.9, 0.55, semilla=int(20 + x))
    m.pieza("grupa", eje["grupa"])
    for x, h in ((0, 6.6), (2.4, 4.6), (-2.4, 4.6)):
        m.flecos([(x, 31.6 - abs(x) * 0.3, 3), (x, 30.9 - abs(x) * 0.3, 11), (x * 0.6, 30.4 - abs(x) * 0.3, 20)], atras, lambda t, h=h: h * (1.05 - 0.5 * t), crin, 3, 2.7, 0.6, semilla=int(40 + x))
    for hueso, filas in (("cabeza", ((-29, 29.6, 2.6, 4.4), (-25, 31.8, 3.4, 5.6), (-20.5, 32.6, 4.2, 6.6))), ("pecho", ((-16, 33.2, 5.2, 8.4), (-11.5, 36.2, 6.0, 9.6), (-7, 37.0, 6.2, 9.8), (-2.5, 36.2, 5.8, 9.0), (2, 33.8, 5.0, 7.6))), ("grupa", ((6.5, 31.0, 4.0, 6.2), (11.5, 30.6, 3.6, 5.6), (16.5, 30.2, 3.0, 4.8)))):
        m.pieza(hueso, eje[hueso])
        for i, (z, y, x, h) in enumerate(filas):
            m.flecos([(-x, y - 1.9 - x * 0.16, z + 0.5), (0, y, z), (x, y - 1.9 - x * 0.16, z + 0.5)], lambda t: ((t - 0.5) * 0.9, 0.84, 0.54), lambda t, h=h: h * (0.55 + 0.45 * np.sin(np.pi * t)), crin, 2, 2.1, 0.0, raiz=0.12, semilla=int(100 + z * 3))
    m.pieza("mandibula", eje["mandibula"])
    for x, h in ((0, 1.0), (2.0, 0.8), (-2.0, 0.8)):
        m.flecos([(x * 0.6, 14.2, -35), (x, 13.4, -28), (x * 1.2, 14.4, -21)], (x * 0.12, -0.9, 0.35), lambda t, h=h: h * (2.8 + 3.4 * t), barba, 2, 1.7, 0.35, raiz=0.35, semilla=int(61 + x))
    m.pieza("cabeza", eje["cabeza"])
    for s in (1, -1):
        for d, h in ((0, 5.2), (2.6, 4.2)):
            m.flecos([(s * (7.4 - d * 0.1), 28.0, -19.4 - d), (s * (9.2 - d * 0.1), 22.0, -19.9 - d), (s * (7.0 - d * 0.1), 16.0, -21 - d), (s * 2.6, 14.2, -21.6 - d)], lambda t, s=s: (s * (0.6 - 0.5 * t), -0.25 - 0.5 * t, 0.75), h, barba, 3, 1.9, 0.12, raiz=0.35, semilla=int(64 + s + d * 3))
    m.pieza("pecho", eje["pecho"])
    for y, z, h in ((14.6, -15.0, 5.0), (12.9, -10.5, 4.4), (11.4, -4, 3.6)):
        m.flecos([(-6.2, y + 2.6, z + 0.6), (0, y, z), (6.2, y + 2.6, z + 0.6)], (0, -0.86, 0.45), lambda t, h=h: h * (0.6 + 0.4 * np.sin(np.pi * t)), barba, 3, 1.9, 0.0, raiz=0.35, semilla=int(80 + y))
    m.pieza("grupa", eje["grupa"])
    m.flecos([(0, 11.6, 3), (0, 11.4, 9), (0, 13.6, 16)], (0, -0.9, 0.3), lambda t: 3.4 - 1.2 * t, barba, 2, 1.9, 0.35, raiz=0.35, semilla=91)
    for k, s in ((0, 1), (1, -1)):
        m.pieza(f"brazo{k}", eje[f"brazo{k}"])
        m.flecos([(s * 8.8, 15.4, -2.2), (s * 8.8, 10.6, -2.0)], (0, -0.5, 0.85), 3.4, barba, 1, 1.5, 0.0, raiz=0.2, semilla=95 + k)
    # --- La cola y lo que lleva clavado ------------------------------------------------------------------------------------------------
    m.pieza("cola", eje["cola"])
    m.cuerno([(0, 27.0, 22.0), (0, 27.0, 25.4), (1.0, 23.0, 27.2), (1.4, 18.6, 26.6)], (1.25, 1.0, 0.8, 0.5), "piel", 5, 5, puntas="b")
    m.cuerno([(1.35, 19.4, 26.7), (1.6, 17.0, 26.6), (1.7, 14.4, 26.9), (1.9, 11.4, 27.6)], (0.5, 1.5, 1.15, 0.05), "mechon", 6, 5, puntas="b")
    m.pieza("pecho", eje["pecho"])
    for (a, b), r in ((((-7.0, 31.0, -6.0), (-14.5, 43.0, -1.5)), 0.72), (((6.6, 30.6, 0.0), (12.4, 41.4, 7.4)), 0.72)):
        a, b = np.array(a), np.array(b)
        m.cuerno([a, b], (r, r), "madera", 5, 2, puntas="b", curvo=False)
        m.cuerno([a + (b - a) * 0.80, a + (b - a) * 0.93], (1.05, 1.05), "cuerda", 6, 2, puntas="ab", curvo=False)
        m.flecos([a + (b - a) * 0.60, a + (b - a) * 0.84], (0.1, -0.55, 0.85), 6.0, lambda t, h: np.array((150, 44, 40)) * (0.72 + 0.45 * h)[..., None], 1, 1.2, 0.15, raiz=0.66, semilla=int(99 + b[0]))
    return m


def figura(molde):
    f = montar("jabali", 1.6, 2.8, 3.6, HUESOS, molde, {"cola": dict(largo=(0.4, -8, 4), fuerza=46, freno=3.6, peso=0.55)})
    for k in "01":
        f.pata(f"mano{k}", f"brazo{k}", f"antebrazo{k}", dobla=(0, 0, 1))
        f.pata(f"pie{k}", f"muslo{k}", f"pierna{k}", dobla=(0, 0, -1))
    f.mira("cabeza", 0.6, 22, 38).mira("pecho", 0.15, 5, 9)
    # Las orejas se echan atrás al correr y se retrasan al frenar; la quijada tiembla con el trote.
    f.muelle("oreja0", "gx", 90, 7, frente=2.6, sube=-5, tope=42).muelle("oreja1", "gx", 80, 6, frente=2.9, sube=-6, tope=46)
    f.onda("oreja1", "gz", 3, 0.55, 0.2, "quieto").onda("mandibula", "gx", 1.6, 2.2, 0, "anda")

    # Resopla, husmea el suelo y vuelve a mirar al frente.
    t = lambda y, x=0.0, z=0.0, gx=0.0: {"tronco": dict(sitio=(x, y, z), giro=(gx, 0, 0))}
    f.marcha("reposo", 6.4, rumbo="quieto", claves=[
        (0, {**t(0), "pecho": (0, 0, 0), "cabeza": (0, 0, 0), "mandibula": (0, 0, 0), "oreja0": (0, 0, 0), "oreja1": (0, 0, 0)}),
        (0.13, {**t(-0.5, 0.7), "pecho": (-1.2, 0, 0), "cabeza": (-3, 5, 2), "mandibula": (-3, 0, 0)}),
        (0.26, {**t(0.1, 0.3), "pecho": (0.8, 0, 0), "cabeza": (2, 9, 0), "mandibula": (0, 0, 0), "oreja0": (0, 0, 14)}),
        (0.30, {"oreja0": (0, 0, -6)}), (0.34, {"oreja0": (0, 0, 0)}),
        (0.44, {**t(-1.3, -0.6, -0.8, -2), "pecho": (-5, 0, 0), "cabeza": (-27, -8, 0), "mandibula": (0, 0, 0)}),
        (0.50, {"cabeza": (-24, -14, 0), "mandibula": (-3, 0, 0)}), (0.54, {"cabeza": (-28, -15, 2), "mandibula": (0, 0, 0)}), (0.58, {"cabeza": (-24, -4, 0), "mandibula": (-3, 0, 0)}), (0.62, {"cabeza": (-28, 3, -2), "mandibula": (0, 0, 0)}),
        (0.70, {**t(-0.9, -0.5, -0.2, 0), "pecho": (-2, 0, 0), "cabeza": (-12, 0, 0)}),
        (0.78, {**t(0.2, -0.2, 0.3, 1), "pecho": (2, 0, 0), "cabeza": (9, -4, 0), "mandibula": (-7, 0, 0), "oreja1": (0, 0, -12)}, "rebota"),
        (0.86, {**t(-0.2), "pecho": (0, 0, 0), "cabeza": (3, -2, 0), "mandibula": (0, 0, 0), "oreja1": (0, 0, 0)}),
        (1, {**t(0), "cabeza": (0, 0, 0)})])
    # El paso, pata a pata; el trote, en diagonal; el galope, con el lomo que se encoge y se estira.
    p = lambda s, y: {"tronco": dict(sitio=(0.9 * s, y, 0), giro=(0, 0, -1.5 * s)), "pecho": (0, 4 * s, 0), "grupa": (0, -4 * s, 2 * s)}
    f.marcha("paso", 21, 1.5, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [
        (0, {**p(1, -1.5), "cabeza": (-5, -3, 0)}), (0.25, {**p(0, -0.9), "cabeza": (-1, 0, 0)}), (0.5, {**p(-1, -1.5), "cabeza": (-5, 3, 0)}), (0.75, {**p(0, -0.9), "cabeza": (-1, 0, 0)}), (1, {**p(1, -1.5), "cabeza": (-5, -3, 0)})],
        alto=2.8, apoyo=0.64, punta=20, retraso={"cabeza": 0.05})
    q = lambda y, gx, c: {"tronco": dict(sitio=(0, y, 0), giro=(gx, 0, 0)), "pecho": (-gx, 0, 0), "cabeza": (c, 0, 0)}
    f.marcha("trote", 36, 4.2, {"pie0": 0.0, "mano1": 0.03, "pie1": 0.5, "mano0": 0.53}, [
        (0, {**q(-2.0, 1, -4), "grupa": (0, -3, 2)}), (0.14, q(-3.0, 0, -8)), (0.38, {**q(-0.7, -1, 1), "grupa": (0, 0, 0)}), (0.5, {**q(-2.0, 1, -4), "grupa": (0, 3, -2)}), (0.64, q(-3.0, 0, -8)), (0.88, {**q(-0.7, -1, 1), "grupa": (0, 0, 0)}), (1, {**q(-2.0, 1, -4), "grupa": (0, -3, 2)})],
        alto=4.4, apoyo=0.46, punta=34, retraso={"cabeza": 0.05})
    g = lambda y, z, gx, pe, gr, ca: {"tronco": dict(sitio=(0, y, z), giro=(gx, 0, 0)), "pecho": (pe, 0, 0), "grupa": (gr, 0, 0), "cabeza": (ca, 0, 0)}
    f.marcha("galope", 84, 14.5, {"pie0": 0.0, "pie1": 0.10, "mano0": 0.46, "mano1": 0.56}, [
        (0, g(-2.6, 0, 3, -5, 11, 3)), (0.2, g(-3.6, 0, 8, 0, 2, -5)), (0.42, g(-1.4, 0, 4, 6, -9, -9)), (0.64, g(-3.4, 0, -5, 2, -7, 2)), (0.84, g(-0.6, 0, -8, -6, 7, 9)), (1, g(-2.6, 0, 3, -5, 11, 3))],
        alto=6.0, apoyo=0.27, punta=52, retraso={"cabeza": 0.03})
    f.marcha("gira", 50, 90, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [(0, t(-1.2)), (0.5, t(-1.0)), (1, t(-1.2))], rumbo="giro", alto=2.6)

    # Una cornada: baja el colmillo y lo saca hacia arriba y de lado, con el cuerpo detrás.
    f.gesto("muerde", [
        (0, {}), (0.14, {"tronco": dict(sitio=(1, -2.2, 3.0), giro=(-3, 0, 0)), "pecho": (-8, 7, 3), "cabeza": (-26, 22, 14), "mandibula": (-8, 0, 0)}, "frena"),
        (0.25, {"tronco": dict(sitio=(-1, -1.0, -5.0), giro=(5, 0, 0)), "pecho": (9, -10, -4), "cabeza": (24, -26, -20), "mandibula": (-20, 0, 0), "@mano0": (0, 1.4, -4.5)}, "golpe"),
        (0.36, {"tronco": dict(sitio=(-1, -1.2, -4.4), giro=(4, 0, 0)), "pecho": (7, -8, -3), "cabeza": (30, -30, -16), "mandibula": (-12, 0, 0), "@mano0": (0, 0, -4.5)}, "frena"),
        (0.62, {h: (0, 0, 0) for h in ("pecho", "cabeza", "mandibula", "@mano0")} | t(0))],
        marcas={"golpe": 0.25}, entra=0.07, ondas=0.4, mirada=0.3)
    # Avisa: agacha la cabeza y escarba dos veces antes de arrancar.
    baja = {"tronco": dict(sitio=(0, -2.0, 2.6), giro=(-5, 0, 0)), "pecho": (-9, 0, 0), "cabeza": (-27, 0, 0)}
    escarba = lambda a: [(a, {"@mano0": dict(sitio=(0, 4.6, -4.6), giro=(20, 0, 0)), "cabeza": (-25, 7, 5), "pecho": (-8, 2, 1.5)}), (a + 0.12, {"@mano0": dict(sitio=(0, 0.2, -2.6), giro=(-8, 0, 0))}, "golpe"), (a + 0.26, {"@mano0": dict(sitio=(0, 0.5, 5.4), giro=(-46, 0, 0)), "cabeza": (-31, -4, -3), "pecho": (-10, -2, -1)}, "frena")]
    f.gesto("prepara", [
        (0, {}), (0.16, {"tronco": dict(sitio=(0, 0.5, 1.2), giro=(6, 0, 0)), "pecho": (6, 0, 0), "cabeza": (20, 0, 0), "mandibula": (-18, 0, 0)}, "frena"),
        (0.34, {**baja, "mandibula": (-4, 0, 0), "@mano0": dict(sitio=(0, 3.0, -2.0), giro=(10, 0, 0)), "oreja0": (-10, 0, 0), "oreja1": (-10, 0, 0)}), *escarba(0.40), *escarba(0.76),
        (1.08, {"@mano0": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "tronco": dict(sitio=(0, -3.6, 5.2), giro=(-4, 0, 0)), "grupa": (8, 0, 0), "cabeza": (-24, 0, 0)}), (1.25, {"tronco": dict(sitio=(0, -4.2, 6.4), giro=(-3, 0, 0)), "grupa": (11, 0, 0), "cabeza": (-20, 0, 0), "mandibula": (-10, 0, 0)})],
        marcas={"golpe": 1.25}, entra=0.1, ondas=0.3, mirada=0.3)
    # La embestida: el galope, con la cabeza gacha y los colmillos por delante.
    f.gesto("embiste", [(0, {"pecho": (-7, 0, 0), "cabeza": (-17, 0, 0), "mandibula": (-9, 0, 0), "oreja0": (16, 0, 0), "oreja1": (16, 0, 0)}), (0.2, {"cabeza": (-19, 4, 4), "mandibula": (-14, 0, 0)}), (0.4, {"cabeza": (-17, 0, 0), "mandibula": (-9, 0, 0)}), (0.6, {"cabeza": (-19, -4, -4), "mandibula": (-14, 0, 0)}), (0.8, {"cabeza": (-17, 0, 0), "mandibula": (-9, 0, 0)})],
            bucle=True, anda=1, entra=0.12, ondas=0, mirada=0)
    # Se estampa: se encoge contra el árbol, sale rebotado y se tambalea hasta que se sacude.
    v = lambda s, z: {"tronco": dict(sitio=(3.0 * s, -2.6, z), giro=(-2, 0, 5 * s)), "pecho": (-3, 6 * s, 4 * s), "grupa": (0, -6 * s, 0), "cabeza": (-13, 15 * s, 18 * s), "mandibula": (-13, 0, 0)}
    m = lambda z: {"tronco": dict(sitio=(0, -3.2, z), giro=(-3, 0, 0)), "cabeza": (-22, 0, 0), "mandibula": (-9, 0, 0)}
    sacude = [(2.38 + 0.07 * i, {"cabeza": (2, 20 * (-1) ** i, -24 * (-1) ** i), "pecho": (0, 5 * (-1) ** i, -5 * (-1) ** i), "oreja0": (0, 0, 34 * (-1) ** i), "oreja1": (0, 0, 34 * (-1) ** i)}) for i in range(6)]
    f.gesto("mareo", [
        (0, {"tronco": dict(sitio=(0, -2.5, -3), giro=(-8, 0, 0)), "pecho": (-10, 0, 0), "grupa": (-10, 0, 0), "cabeza": (-16, 0, 0)}),
        (0.07, {"tronco": dict(sitio=(0, -1.0, 1.5), giro=(-13, 0, 3)), "pecho": (-16, 0, 0), "grupa": (-16, 0, 0), "cabeza": (34, 0, 12), "mandibula": (-26, 0, 0), "@pie0": (0, 4, -2), "@pie1": (0, 5, -2)}, "golpe"),
        (0.3, {"tronco": dict(sitio=(0, -3.0, 5), giro=(7, 0, -3)), "pecho": (8, 0, 0), "grupa": (8, 0, 0), "cabeza": (20, -12, -18), "mandibula": (-20, 0, 0), "@pie0": (1, 0, 2), "@pie1": (-1, 0, 2), "@mano0": (1, 2, 3), "@mano1": (-1, 0, 2)}),
        (0.62, {**v(1, 3.5), "@mano0": (2.6, 0, 4)}), (0.84, {**m(3), "@mano1": (-1, 2.4, 0.5)}), (1.08, {**v(-1, 2.6), "@mano1": (-3, 0, -0.5)}), (1.3, {**m(2), "@pie0": (2, 2, 0)}), (1.54, {**v(1, 2), "@pie0": (2.6, 0, -1.5), "@mano0": (2.6, 0, 1)}), (1.78, {**m(1.6), "@pie1": (-1.5, 2, 0)}), (2.02, {**v(-0.8, 1), "@pie1": (-2, 0, -1)}),
        (2.3, {"tronco": dict(sitio=(0, -2.6, 1), giro=(-2, 0, 0)), "pecho": (-4, 0, 0), "grupa": (0, 0, 0), "cabeza": (-14, 0, 0), "mandibula": (-4, 0, 0), "@mano0": (0, 0, 0), "@mano1": (0, 0, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0)}), *sacude,
        (3.0, {**t(0), **{h: (0, 0, 0) for h in ("pecho", "grupa", "cabeza", "mandibula", "oreja0", "oreja1")}})], marcas={"golpe": 0.07}, entra=0.04, ondas=0.3, mirada=0)
    # Chilla con la cabeza en alto, de manos.
    f.gesto("ruge", [
        (0, {}), (0.3, {"tronco": dict(sitio=(0, -2.6, 3), giro=(-4, 0, 0)), "pecho": (-9, 0, 0), "cabeza": (-24, 0, 0)}), (0.56, {"tronco": dict(sitio=(0, 1.2, 4.6), giro=(18, 0, 0)), "pecho": (8, 0, 0), "cabeza": (20, 0, 0), "mandibula": (-28, 0, 0), "@mano0": (0, 6.5, -2), "@mano1": (0, 8, 0), "grupa": (-10, 0, 0)}, "frena"),
        *[(0.66 + 0.08 * i, {"cabeza": (20, 5 * (-1) ** i, 5 * (-1) ** i), "@mano0": (0, 6.5 + 1.5 * (-1) ** i, -2 - 1.5 * (-1) ** i), "@mano1": (0, 8 - 1.5 * (-1) ** i, 1.5 * (-1) ** i)}) for i in range(7)],
        (1.34, {"tronco": dict(sitio=(0, -3.4, -1.5), giro=(-4, 0, 0)), "pecho": (-8, 0, 0), "cabeza": (-16, 0, 0), "mandibula": (-10, 0, 0), "@mano0": (0, 0, -1), "@mano1": (0, 0, 0), "grupa": (0, 0, 0)}, "golpe"),
        (1.75, {**t(0), **{h: (0, 0, 0) for h in ("pecho", "cabeza", "mandibula", "@mano0", "@mano1")}})], marcas={"golpe": 1.34}, ondas=0.2, mirada=0.4)
    f.gesto("encaja", [(0, {}), (0.05, {"tronco": dict(sitio=(0, -0.9, 1.4)), "pecho": (4, -5, 3), "cabeza": (11, 9, -9), "mandibula": (-15, 0, 0), "oreja0": (-20, 0, 0), "oreja1": (-20, 0, 0)}, "frena"), (0.17, {"cabeza": (-4, -3, 3), "pecho": (-2, 2, -1)}),
                       (0.36, {"tronco": dict(sitio=(0, 0, 0)), **{h: (0, 0, 0) for h in ("pecho", "cabeza", "mandibula", "oreja0", "oreja1")}})], suma=True)
    # Se le doblan las manos, cae de morros y se vence de lado.
    caido = {"raiz": dict(giro=(0, 0, 84), sitio=(-9, 8.6, 0)), "tronco": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "pecho": (2, 0, 0), "grupa": (2, 0, 0), "cabeza": (-8, 4, 6), "mandibula": (-22, 0, 0), "brazo0": (20, 0, 10), "antebrazo0": (-24, 0, 0), "mano0": (-30, 0, 0), "brazo1": (34, 0, 2), "antebrazo1": (-30, 0, 0), "mano1": (-34, 0, 0),
             "muslo0": (-16, 0, 10), "pierna0": (20, 0, 0), "pie0": (-30, 0, 0), "muslo1": (-26, 0, 2), "pierna1": (34, 0, 0), "pie1": (-34, 0, 0)}
    f.gesto("muere", [
        (0, {}), (0.1, {"cabeza": (26, 12, 14), "mandibula": (-28, 0, 0), "tronco": dict(sitio=(0, 0.6, 2), giro=(6, 0, 0)), "pecho": (6, 0, 0)}, "frena"),
        (0.5, {"tronco": dict(sitio=(0, -5.5, -2), giro=(-17, 0, 0)), "pecho": (-6, 0, 0), "cabeza": (10, -6, -8), "mandibula": (-10, 0, 0), "brazo0": (78, 0, 4), "antebrazo0": (-136, 0, 0), "mano0": (-30, 0, 0), "brazo1": (70, 0, -4), "antebrazo1": (-130, 0, 0), "mano1": (-34, 0, 0), "muslo0": (22, 0, 0), "pierna0": (2, 0, 0), "pie0": (-6, 0, 0), "muslo1": (20, 0, 0), "pierna1": (2, 0, 0), "pie1": (-6, 0, 0)}, "golpe"),
        (0.85, {"raiz": dict(giro=(0, 0, 9), sitio=(0, 0, 0)), "tronco": dict(sitio=(0, -5, -2.6), giro=(-15, 0, 0)), "cabeza": (18, 8, 6)}),
        (1.24, {**caido, "muslo0": (-4, 0, 26), "brazo0": (34, 0, 26)}, "golpe"), (1.36, {"raiz": dict(giro=(0, 0, 76), sitio=(-9, 9.6, 0)), "cabeza": (8, 4, -10), "muslo0": (-20, 0, 2), "brazo0": (14, 0, 2)}, "frena"), (1.5, caido, "golpe"),
        (1.9, {"cabeza": (-3, 4, 6), "mandibula": (-28, 0, 0), "pecho": (4, 0, 0), "muslo0": (-22, 0, 8), "brazo0": (26, 0, 8)}), (2.3, caido)],
        marcas={"golpe": 1.24}, planta=False, entra=0.08, ondas=0, mirada=0)
    return f


def trofeo():
    """De manos y chillando, sobre la peana de los trofeos de caza: con menos caras, porque mide la tercera parte y en una parcela puede haber varios."""
    m = esculpir(1.9, 0.62)
    return quieta(figura(m), m, "ruge", 0.7, 0.70, (0, 8.6, -0.2)).escultura(peana())
