"""El Casero: el dueño de la mazmorra, un esqueleto flaco y encorvado que lleva tres siglos esperando el alquiler, apoyado en una llave de hierro tan alta como él."""

import numpy as np

from animador import M
from criaturas.criatura import montar
from criaturas.pelaje import hierro, ruido, suave, tono, tonos
from criaturas.vecinos import HUESO, Taller, anda, apunta, cadena, con_punta, de_pie, giro_de, habla, junta, mano_huesuda, pano, puno_huesudo, suelto, zapato
from escultor import giro

PALETA = {
    **HUESO,
    "ojo": dict(c=(255, 160, 36), luz=True), "brasa": dict(c=(255, 232, 140), luz=True),
    "levita": dict(c=(1, 1, 1), pinta=pano((104, 138, 110), (70, 104, 84), (46, 74, 64), 1, (13, (74, 62, 48))), filo=0.6),
    "solapa": dict(c=(1, 1, 1), pinta=pano((62, 84, 78), (42, 62, 60), (30, 46, 46), 2), filo=0.7, brillo=0.12),
    "forro": dict(c=(128, 56, 54), pinta=lambda P, N: 0.8 + 0.35 * ruido(P, 1.2, 2, 5)),
    "chaleco": dict(c=(1, 1, 1), pinta=lambda P, N: tono(pano((232, 182, 84), (204, 148, 58), (160, 108, 44), 3)(P, N), (128, 76, 38), 0.6 * (np.abs(((P[..., 0] * 0.95 + 0.5) % 1) - 0.5) < 0.12)), filo=0.45),
    "camisa": dict(c=(228, 218, 192), pinta=lambda P, N: 0.8 + 0.3 * ruido(P, 1.0, 2, 6), filo=0.4),
    "corbata": dict(c=(160, 42, 46), pinta=lambda P, N: 0.75 + 0.45 * ruido(P, 0.8, 2, 7), filo=0.5),
    "pantalon": dict(c=(1, 1, 1), pinta=lambda P, N: pano((120, 112, 116), (94, 88, 96), (68, 64, 74), 4, (5, (64, 54, 46)))(P, N) * (1 - 0.34 * (np.abs(((np.arctan2(P[..., 0] - 2.9 * np.sign(P[..., 0]), -P[..., 2]) * 1.3) % 1) - 0.5) < 0.17))[..., None], filo=0.5),
    "parche": dict(c=(150, 104, 62), pinta=lambda P, N: 0.8 + 0.35 * ruido(P, 0.8, 2, 9), filo=0.5),
    "cuero": dict(c=(86, 58, 44), pinta=lambda P, N: 0.78 + 0.42 * ruido(P, (1.1, 0.8, 1.1), 3, 10), brillo=0.25, filo=0.6),
    "suela": dict(c=(44, 34, 34), filo=0.5),
    "fieltro": dict(c=(1, 1, 1), pinta=pano((92, 82, 98), (64, 56, 74), (42, 38, 52), 5), filo=0.7, brillo=0.12),
    "banda": dict(c=(158, 50, 44), pinta=lambda P, N: 0.8 + 0.3 * ruido(P, (0.5, 2, 0.5), 2, 11), filo=0.4),
    "papel": dict(c=(238, 226, 194)),
    "hierro": dict(c=(1, 1, 1), pinta=hierro, metal=0.4, brillo=0.14, filo=0.6),
    "tapas": dict(c=(146, 46, 42), pinta=lambda P, N: 0.78 + 0.4 * ruido(P, 1.1, 3, 12), filo=0.7, brillo=0.1),
}

D, I = -1, 1  # su derecha, donde lleva la llave, y su izquierda
HUESOS = {
    "cuerpo": (None, (0, 0, 0)),
    "cadera": ("cuerpo", (0, 15.8, 1.2)),
    "torso": ("cadera", (0, 16.8, 1.4)),
    "cabeza": ("torso", (0, 26.6, -3.0)),
    "mandibula": ("cabeza", (0, 26.9, -5.2)),
    "brazo_a": ("torso", (-5.2, 24.9, -0.6)), "ante_a": ("brazo_a", (-7.6, 18.4, 1.8)), "mano_a": ("ante_a", (-8.2, 17.6, -5.4)), "llave": ("mano_a", (-8.2, 17.6, -5.4)),
    "brazo_b": ("torso", (5.2, 24.9, -0.6)), "ante_b": ("brazo_b", (7.4, 18.4, 1.9)), "mano_b": ("ante_b", (6.2, 20.0, -5.1)),
    "faldon": ("cadera", (0, 16.0, 1.6)),
    "libro": ("cadera", (4.4, 16.0, -1.4)),
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {"muslo": ("cadera", (s * 2.2, 15.6, 1.2)), "cana": (f"muslo{k}", (s * 3.0, 9.1, -2.1)), "pie": (f"cana{k}", (s * 3.2, 2.6, 1.3))}.items()},
}


def esculpir(px=4.0):
    m = Taller(PALETA, px)
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    # --- El tronco: la levita, abierta sobre el chaleco -------------------------------------------------------------------------
    m.pon(m.bola((0, 17.6, 1.1), (3.1, 4.4, 2.6)), "levita", 0, "torso")
    m.pon(m.bola((0, 22.2, 0.7), (4.0, 4.4, 3.5)), "levita", 3, "torso")
    m.pon(m.bola((0, 25.0, 1.5), (3.9, 2.7, 3.3)), "levita", 2, "torso")
    m.pon(m.tubo([(-4.4, 24.8, -0.6), (0, 25.4, 0.4), (4.4, 24.8, -0.6)], (1.5, 2.0, 1.5)), "levita", 1.5, "torso")
    m.pon(m.bola((0, 15.0, 1.3), (3.9, 2.0, 3.2)), "levita", 2.2, "torso")
    m.quita(m.tubo([(0, 12.4, -3.8), (0, 15.4, -3.4), (0, 18.2, -3.4), (0, 24.6, -5.0)], (4.6, 2.9, 2.2, 3.6)), 0.3, "torso")
    m.pon(m.bola((0, 18.6, 1.0), (2.7, 4.6, 2.7)), "chaleco", 0, "torso")
    m.pon(m.bola((0, 22.8, 0.2), (3.3, 3.4, 3.1)), "chaleco", 1.5, "torso")
    m.tinta(m.tubo([(0, 21.6, -4.2), (0, 26.0, -4.4)], (0.3, 2.3)), "camisa", "torso")
    for s in (D, I):
        m.pon(m.tubo([(s * 1.6, 17.2, -2.2), (s * 2.6, 20.4, -3.0), (s * 3.3, 23.6, -3.0), (s * 2.3, 26.0, -1.7)], (0.3, 0.8, 1.0, 0.8)), "solapa", 0.2, "torso")
        m.pon(m.bola((s * 1.2, 24.0, -3.6), (1.2, 0.8, 0.5), giro(z=-s * 16)), "corbata", 0.1, "torso")
    m.pon(m.bola((0, 24.0, -3.8), (0.5, 0.6, 0.5)), "corbata", 0.1, "torso")
    for y in (16.2, 18.7, 21.2):
        m.pon(m.bola((0, y, -1.75 - max(0, y - 16) * 0.24), 0.46), "oro", 0, "torso")
    m.pon(m.curva([(0.1, 18.7, -2.6), (0.9, 17.5, -2.6), (1.9, 17.7, -2.3), (2.5, 19.0, -2.2)], 0.24), "oro", 0, "torso")  # la cadena del reloj
    m.tinta(m.bloque((-2.5, 19.4, 4.0), (1.25, 1.5, 2.0), 0.3, giro(z=12)), "parche", "torso")
    for s in (D, I):
        m.pon(m.bola((s * 1.2, 16.6, 3.6), 0.48), "oro", 0, "torso")
    m.pieza("torso", eje["torso"])
    m.funda("torso", [(0, 14.2, 1.3), (0, 18, 1.2), (0, 23, 0.6), (0, 27.8, -0.4)], 12, (0.03, 0.2, 0.42, 0.64, 0.83, 0.95), puntas="b", arriba=(0, 0, -1))
    a = np.radians(np.linspace(-112, 112, 6))
    alza = lambda r, y, z, f: [(r * np.sin(q), y + f * np.cos(q * 0.8), z + r * 0.85 * np.cos(q)) for q in a]
    m.manto([alza(3.9, 27.0, -1.9, 1.7), alza(2.9, 24.9, -1.4, 0.3)], "solapa", "forro", oscuro=0.95)
    # --- Las piernas ------------------------------------------------------------------------------------------------------------------
    for k, s in ((0, 1), (1, -1)):
        r, c, p = eje[f"muslo{k}"], eje[f"cana{k}"], eje[f"pie{k}"]
        m.pon(m.tubo([r, (r + c) / 2 + (0, 0, 0.2), c], (1.6, 1.45, 1.2)), "pantalon", 0, f"muslo{k}")
        m.pon(m.tubo([c, (c + p) / 2 + (0, 0, 0.3), p + (0, 0.9, -0.1)], (1.25, 1.15, 1.4)), "pantalon", 0, f"cana{k}")
        m.pon(m.bola(c + (0, 0, -0.5), (1.1, 1.25, 1.1)), "pantalon", 0.6, f"cana{k}")
        m.pieza(f"muslo{k}", r)
        m.funda(f"muslo{k}", [r + (0, 2.0, -0.2), r, c, c + (c - r) * 0.2], 6, (0.03, 0.3, 0.62, 0.92), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"cana{k}", c)
        m.funda(f"cana{k}", [c + (c - p) * 0.17, c, p + (0, 0.1, -0.1)], 6, (0.03, 0.22, 0.6, 0.95), puntas="ab", arriba=(0, 0, -1))
        zapato(m, f"pie{k}", p, s, 8.2, 1.35, pico=0.3)
        m.estampa(p + (s * 0.16, 0.1, -2.75), (-1, 0, 0), (0, -0.62, -0.78), 2.0, 1.7, lambda x, y: (np.ones((*x.shape, 3)) * (240, 186, 66), (np.abs(x) > 0.5) | (np.abs(y) > 0.42)), "oro", False, px=5)
    # --- El faldón ------------------------------------------------------------------------------------------------------------------------
    m.pieza("faldon", eje["faldon"])
    m.pon(m.bola((0, 15.4, 1.2), (3.2, 2.5, 2.3)), "pantalon", 0, "pelvis")
    m.funda("pelvis", [(0, 17.6, 1.2), (0, 12.8, 1.2)], 6, (0.16, 0.56, 0.93), puntas="b", arriba=(0, 0, -1))
    a = np.radians(np.linspace(-118, 118, 8))
    vuelo = lambda rx, rz, y, z: [(rx * np.sin(q) * (1 - 0.1 * (np.cos(q) < 0)), y, z + rz * np.cos(q)) for q in a]
    siete = lambda P: (np.abs(P[..., 0] - 3.2 - 0.3 * np.sin(P[..., 1] * 1.7)) > 0.15 * (9.6 - P[..., 1])) | (P[..., 1] > 9.6) | (P[..., 2] < 0)  # un desgarrón
    largo = lambda P: 5.4 + 5.2 * suave(50, 118, np.degrees(np.abs(np.arctan2(P[..., 0], P[..., 2] - 1.4)))) + 1.0 * np.abs(((P[..., 0] * 0.55 + P[..., 2] * 0.4) % 1) - 0.5)
    raja = lambda P: (np.abs(P[..., 0]) > 0.16 + 0.05 * (12 - P[..., 1])) | (P[..., 1] > 11.6) | (P[..., 2] < 0)
    m.manto([vuelo(3.5, 2.9, 16.2, 1.4), vuelo(4.2, 3.9, 12.6, 1.5), vuelo(4.8, 4.5, 8.9, 1.7), vuelo(5.5, 5.4, 5.0, 2.0)], "levita", "forro", corte=lambda P: (P[..., 1] > largo(P)) & raja(P) & siete(P),
            bulto=lambda P: 0.34 * np.sin(np.arctan2(P[..., 0], P[..., 2] - 1.4) * 9) * suave(16, 7, P[..., 1]))
    # --- Los brazos -----------------------------------------------------------------------------------------------------------------------
    for n, s in (("a", D), ("b", I)):
        h, c, p = eje[f"brazo_{n}"], eje[f"ante_{n}"], eje[f"mano_{n}"]
        u = (p - c) / np.linalg.norm(p - c)
        m.pon(m.bola(h + (s * 0.2, 0.1, 0), (1.8, 1.9, 1.8)), "levita", 0, f"brazo_{n}")
        m.pon(m.tubo([h, c], (1.55, 1.25)), "levita", 0.8, f"brazo_{n}")
        m.tinta(m.bola(c + (s * 0.3, 0.2, 1.4), (1.5, 1.7, 1.2)), "parche", f"brazo_{n}")
        m.pon(m.tubo([c, c + u * 4.3], (1.3, 1.5)), "levita", 0, f"ante_{n}")
        m.tinta(m.bola(c + (s * 0.3, 0.1, 1.5), (1.5, 1.7, 1.2)), "parche", f"ante_{n}")
        m.pon(m.tubo([c + u * 3.4, c + u * 4.6], 1.75), "solapa", 0.1, f"ante_{n}")
        m.pon(m.tubo([c + u * 4.2, c + u * 5.1], 1.3), "camisa", 0, f"ante_{n}")
        m.pieza(f"brazo_{n}", h)
        m.funda(f"brazo_{n}", [h + (-s * 0.6, 2.7, 0), h, c, c + (c - h) * 0.2], 6, (0.04, 0.24, 0.62, 0.96), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"ante_{n}", c)
        m.funda(f"ante_{n}", [c - u * 1.9, c + u * 7.0], 6, (0.04, 0.22, 0.58, 0.8), puntas="ab", arriba=(0, 1, 0))
        m.cuerno([c + u * 4.6, c + u * 7.2], (0.8, 0.7), "hueso", 5, 2, puntas="", curvo=False, parte=f"muneca_{n}")
    # La izquierda, con una moneda entre los dedos.
    p, mano = eje["mano_b"], lambda *q: [eje["mano_b"] + (x, y, z) for x, y, z in q]
    mano_huesuda(m, "mano", p + (0.1, -0.2, 0.3), p + (-0.5, 0.7, -1.7), [
        mano((-1.1, 0.5, -0.6), (-1.9, 1.5, -1.9), (-1.4, 2.6, -2.9)), mano((-0.9, 0.9, -2.0), (-1.2, 2.2, -3.3), (-0.9, 3.0, -3.3)),
        mano((-0.3, 0.9, -2.2), (-0.1, 1.9, -3.9), (0.1, 3.1, -4.1)), mano((0.3, 0.8, -2.0), (0.8, 1.8, -3.6), (1.1, 3.0, -4.0)), mano((0.7, 0.6, -1.5), (1.7, 1.8, -2.7), (2.2, 3.2, -3.1))], 0.46, lados=3)
    m.torno([(-0.2, 1.4), (0.2, 1.4)], "oro", p + (-1.2, 3.9, -3.2), giro(x=82, y=14), 8, "ab", px=7, pinta=moneda)
    # --- La llave ---------------------------------------------------------------------------------------------------------------------------
    p = eje["llave"]
    m.pieza("llave", p)
    with m.en(p, giro(y=-4)):
        puno_huesudo(m, "puno", 0.85, px=4.6)
    with m.en((p[0], 0, p[2])):
        m.torno([(0.1, 0.75), (7.1, 0.8), (7.9, 1.45), (8.7, 0.8), (20.1, 0.8), (21.0, 1.6), (21.9, 0.9)], "hierro", lados=6, tapas="a")
        m.argolla((0, 24.9, 0), 2.9, 0.75, "hierro", giro(x=90), 9, 4)
        m.torno([(-0.6, 0.9), (0.9, 0.05)], "hierro", (0, 28.5, 0), lados=5)
        diente = [(0.4, 0.8), (6.2, 0.8), (6.2, 3.2), (4.4, 3.2), (4.4, 4.1), (6.2, 4.1), (6.2, 6.6), (3.4, 6.6), (3.4, 5.6), (2.2, 5.6), (2.2, 6.6), (0.4, 6.6)]
        m.plancha([diente, [(2.0, 2.2), (3.0, 2.2), (3.0, 4.4), (2.0, 4.4)]], -0.65, 0.65, "hierro", g=giro(y=90))
    # --- El libro de cuentas y las llaves ---------------------------------------------------------------------------------------------------
    m.pieza("libro", eje["libro"])
    c = np.array((5.5, 10.0, -2.3))
    g = giro(y=-38, z=-4)
    m.caja(c, (2.0, 2.7, 0.75), "tapas", g, pinta={"n": tapa, "s": tapa, "e": hojas, "a": hojas, "b": hojas})
    m.estampa((5.0, 14.4, -1.9), (1, 0, -0.6), (0.1, -1, 0), 1.3, 3.8, cadena(1.3, 0.95), "oro", px=6)
    m.estampa((3.4, 13.0, -3.3), (1, 0, 0.35), (0, -1, 0), 3.6, 5.6, manojo, "hierro", px=6)
    # --- La calavera -----------------------------------------------------------------------------------------------------------------
    with m.en((0, 29.0, -6.2), giro(x=-4), 0.86):
        m.pon(m.bola((0, 2.0, 1.6), (3.9, 3.7, 4.3)), "hueso", 0, "cabeza")
        m.pon(m.bloque((0, -0.5, -0.9), (2.9, 2.6, 2.0), 1.3), "hueso", 1.5, "cabeza")
        m.pon(m.bloque((0, -2.9, -1.7), (1.95, 1.4, 1.5), 0.8), "hueso", 1.0, "cabeza")
        for s in (D, I):
            m.pon(m.bola((s * 2.95, -1.5, -1.5), (1.2, 0.8, 1.5), giro(y=-s * 25)), "hueso", 0.7, "cabeza")
            m.quita(m.bola((s * 4.5, 0.7, 0.1), (1.1, 1.6, 1.9)), 0.9, "cabeza")
            m.quita(m.bola((s * 3.5, -3.1, -1.1), (1.35, 1.35, 2.2)), 0.7, "cabeza")
            m.quita(m.bola((s * 1.72, -0.2, -2.9), (1.35, 1.3, 1.6)), 0.4, "cabeza")
            m.tinta(m.bola((s * 1.72, -0.2, -2.6), (1.6, 1.5, 1.9)), "negro", "cabeza")
            m.pon(m.bola((s * 1.68, -0.3, -1.8), 0.95), "ojo", 0, "cabeza")
            m.tinta(m.bola((s * 1.68, -0.3, -2.6), (0.5, 0.5, 1.0)), "brasa", "cabeza")
            m.pon(m.tubo([(s * 0.3, 0.45, -3.2), (s * 1.7, 1.0, -3.0), (s * 3.3, 2.0, -1.6)], (0.72, 0.85, 0.7)), "hueso", 0.3, "cabeza")  # el ceño
            m.quita(m.bola((s * 0.42, -1.6, -3.2), (0.42, 0.75, 0.9), giro(z=s * 14)), 0.15, "cabeza")
            m.tinta(m.bola((s * 0.42, -1.6, -2.8), (0.5, 0.85, 1.1), giro(z=s * 14)), "negro", "cabeza")
        m.tinta(m.bloque((0, -3.75, -2.3), (2.2, 0.85, 1.6), 0.3), "diente", "cabeza")
        for x in (-1.5, -0.9, -0.3, 0.3, 0.9, 1.5):
            m.tinta(m.bloque((x, -4.0, -2.7), (0.09, 0.95, 1.2)), "negro", "cabeza")
        m.tinta(m.bloque((0.6, -3.9, -2.9), (0.24, 0.7, 1.2)), "oro", "cabeza")  # el diente de oro
        # La quijada, larga y en punta.
        m.pon(m.curva([(-2.5, -4.6, 1.4), (-2.05, -4.9, -1.0), (0, -5.3, -2.6), (2.05, -4.9, -1.0), (2.5, -4.6, 1.4)], (0.8, 0.95, 1.1, 0.95, 0.8)), "hueso", 0, "mandibula")
        m.pon(m.bola((0, -6.1, -2.7), (1.25, 1.3, 1.0)), "hueso", 0.7, "mandibula")
        m.pon(m.bloque((0, -4.5, -2.2), (1.75, 0.6, 1.1), 0.4), "diente", 0.2, "mandibula")
        for x in (-1.2, -0.6, 0, 0.6, 1.2):
            m.tinta(m.bloque((x, -4.25, -2.9), (0.09, 0.75, 1.4)), "negro", "mandibula")
        m.tinta(m.bola((0, -3.9, -0.1), (1.9, 1.1, 2.3)), "negro", "mandibula")
        m.pieza("cabeza", eje["cabeza"])
        m.funda("cabeza", [(0, -4.9, 0.0), (0, -0.5, 0.8), (0, 4.0, 1.4)], 12, (0.035, 0.15, 0.29, 0.42, 0.55, 0.65, 0.715), puntas="a", arriba=(0, 0, -1), px=5.4)
        m.pieza("mandibula", eje["mandibula"])
        m.funda("mandibula", [(0, -7.3, -1.9), (0, -3.95, -0.9)], 8, (0.05, 0.3, 0.62, 0.97), puntas="ab", arriba=(0, 0, -1), px=5.4)
        for s in (D, I):
            m.cuerno([(s * 2.35, -4.9, 1.0), (s * 2.75, -1.8, 1.5)], (0.85, 0.7), "hueso", 4, 2, puntas="", parte=f"rama{s}", aplasta=(0.6, 1.2), curvo=False, px=5)
    m.pieza("cabeza", eje["cabeza"])
    m.pon(m.tubo([(0, 28.6, -3.8), (0, 26.0, -2.4), (0, 23.4, -1.0)], (1.1, 0.95, 0.95)), "hueso", 0, "cuello")
    for t in (0.2, 0.45, 0.7, 0.95):
        m.pon(m.disco((0, 28.6 - 5.2 * t, -3.8 + 2.8 * t), 1.35, 0.3, 0.25, giro(x=28)), "hueso", 0.2, "cuello")
    m.funda("cuello", [(0, 28.8, -3.9), (0, 23.2, -0.9)], 6, (0.05, 0.95), puntas="")
    # --- La chistera, abollada ----------------------------------------------------------------------------------------------------------
    with m.en((0, 31.0, -5.35), giro(x=-4, z=5)):
        m.pon(m.disco((0, 1.2, 0), 3.75, 1.5, 0.3), "fieltro", 0, "chistera")
        m.pon(m.disco((0.25, 3.2, 0.1), 3.1, 1.2, 0.5, giro(z=6)), "fieltro", 0.6, "chistera")
        m.pon(m.disco((-0.2, 4.9, 0.3), 3.55, 0.95, 0.25, giro(z=-7, x=5)), "fieltro", 0.5, "chistera")
        m.quita(m.bola((2.9, 3.3, -2.6), (1.5, 1.1, 1.5)), 0.5, "chistera")
        m.quita(m.bola((-3.4, 2.9, 1.0), (1.2, 0.9, 1.6)), 0.5, "chistera")
        m.tinta(m.disco((0, 0.75, 0), 4.4, 0.72, 0.1), "banda", "chistera")
        m.sueltas.add("chistera")
        m.funda("chistera", [(0, -0.3, 0), (0.1, 3.2, 0.1), (0.3, 6.0, 0.3)], 10, (0.05, 0.27, 0.43, 0.58, 0.76, 0.9), puntas="b", arriba=(0, 0, -1), px=4.4)
        a = np.radians(np.linspace(0, 360, 12))
        ala = lambda r, y: [(r * np.sin(q), y + 0.085 * (r - 3) ** 2 * np.abs(np.sin(q)) ** 2, -r * np.cos(q)) for q in a]
        m.manto([ala(2.7, 0.1), ala(5.7, 0.0)], "fieltro", oscuro=0.7)
        m.estampa((-2.0, 2.0, -3.15), (-1, 0.2, -0.45), (0.2, -1, 0), 2.3, 3.0, boleto, "papel", px=6)
    for x, z, h, w in ((3.1, -4.6, 3.4, 1.4), (3.2, -2.6, 4.4, 1.6), (1.7, -1.3, 4.8, 1.8), (-0.4, -1.0, 5.2, 1.8), (-2.2, -1.5, 4.6, 1.8), (-3.2, -3.0, 4.2, 1.6), (-3.1, -4.9, 3.2, 1.4)):
        t = np.array((-(z + 5.2), 0, x)) / np.hypot(x, z + 5.2)
        r = np.array((x, 30.85 + 0.087 * x + 0.07 * (z + 5.35), z))  # por debajo del ala, que va ladeada
        a, b = r - t * w, r + t * w
        m.flecos([a, b], (x * 0.05, -1, (z + 5.2) * 0.07), h, canas, 1, 0.95, 0.1, raiz=0.35, semilla=int(50 + 7 * x), px=4.6, hondo=0.35)
    return m


def moneda(P, N):
    r, x, z = np.hypot(P[..., 0], P[..., 2]), P[..., 0], P[..., 2]
    k = np.where((r > 1.08) | ((np.abs(x) < 0.16) & (np.abs(z) < 0.62)) | ((np.abs(np.abs(z) - 0.55) < 0.13) & (np.abs(x) < 0.4)), 1.12, 0.78)
    return np.ones((len(P), 3)) * (244, 190, 66) * k[:, None]


def tapa(P, N):
    """La cubierta: cantoneras y una moneda, en oro."""
    x, y = P[..., 0], P[..., 1]
    c = np.ones((len(x), 3)) * (150, 46, 42) * (0.8 + 0.35 * ruido(P, 1.1, 3, 12))[:, None]
    oro = (np.abs(x) / 2.0 + np.abs(y) / 2.7 > 1.55) | (np.abs(np.hypot(x - 0.1, y - 0.2) - 0.85) < 0.2) | ((np.abs(x - 0.1) < 0.14) & (np.abs(y - 0.2) < 0.55))
    c[oro] = (236, 184, 66)
    c[np.abs(x + 1.55) < 0.12] *= 0.6
    return c


def hojas(P, N):
    return np.ones((len(P), 3)) * (234, 220, 184) * (0.72 + 0.35 * (np.sin(P[..., 2] * 16) > -0.2))[:, None]


def manojo(x, y):
    """Un aro con tres llaves que cuelgan."""
    c, hay = np.ones((*x.shape, 3)) * (168, 170, 182), np.abs(np.hypot(x, y + 1.7) - 0.85) < 0.2
    for a, largo, k in ((-24, 3.4, (214, 160, 58)), (2, 3.9, (176, 178, 190)), (26, 3.2, (190, 120, 70))):
        q = np.radians(a)
        u, v = x * np.cos(q) + (y + 0.9) * np.sin(q), -x * np.sin(q) + (y + 0.9) * np.cos(q)
        una = (np.abs(np.hypot(u, v - 0.5) - 0.42) < 0.19) | ((np.abs(u) < 0.2) & (v > 0.8) & (v < largo)) | ((u > 0) & (u < 0.75) & (np.abs(v - largo + 0.35) < 0.2)) | ((u > 0) & (u < 0.6) & (np.abs(v - largo + 0.95) < 0.17))
        c[una], hay = k, hay | una
    return c * (0.8 + 0.3 * (x > 0))[..., None], hay


def canas(alto, hebra):
    return tonos(alto * 0.8 + 0.4 * (hebra - 0.4), (0.0, (120, 116, 122)), (0.5, (176, 172, 172)), (1.0, (224, 222, 214)))


def boleto(x, y):
    """Un recibo sin pagar, sellado en rojo."""
    c = np.ones((*x.shape, 3)) * (238, 226, 194)
    c[(np.abs(((y + 0.1) / 0.55) % 1 - 0.5) < 0.18) & (np.abs(x) < 0.8) & (y < 0.3)] = (120, 104, 92)
    sello = np.abs(np.hypot(x - 0.15, y - 0.75) - 0.42) < 0.17
    c[sello] = (196, 44, 40)
    return c, np.ones(x.shape, bool)


def figura(molde):
    f = montar("casero", 1.25, 1.2, 2.95, HUESOS, molde, {"libro": dict(largo=(0.6, -7, -0.6), fuerza=90, freno=5, peso=0.7, suelo=2.8)})
    de_pie(f, HUESOS)
    f.mira("cabeza", 0.75, 25, 45).mira("torso", 0.2, 8, 14)
    f.muelle("faldon", "gx", 46, 5, frente=-3.2, sube=5, tope=26).muelle("faldon", "gy", 40, 5, giro=-9, tope=24)
    f.onda("torso", "gx", 0.9, 0.31, 0, "quieto").onda("mandibula", "gx", 1.1, 0.9, 0.2, "quieto").onda("mandibula", "gx", 2.2, 2.4, 0, "anda")
    L, Z = HUESOS["llave"][1], HUESOS["mano_b"][1]
    quieta = {"@mano_a": dict(en=L), "llave": M(0, 0, 0)}
    baston = lambda x, z, px, pz, y=0.1: con_punta((x, z), (px, y, pz), 17.5, "a", "llave")
    c = lambda x=0, y=0, z=0, gx=0, gy=0, gz=0: dict(sitio=(x, y, z), giro=(gx, gy, gz))
    nada = {"cadera": c(), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "mandibula": (0, 0, 0), "faldon": (0, 0, 0), **quieta, "@mano_b": dict(en=Z)}

    # Muerde la moneda para ver si es buena, la mira, mira de reojo a los lados y se la vuelve a guardar en la palma.
    f.marcha("reposo", 6.4, rumbo="quieto", claves=[
        (0, nada),
        (0.10, {"cadera": c(-0.5, -0.3, 0, 0, 0, -1), "torso": (1.5, -3, 1), "cabeza": (-2, 10, 3), "@mano_b": dict(en=(5.2, 20.8, -5.6))}),
        (0.20, {"cabeza": (0, 8, 5), "mandibula": (-20, 0, 0), "@mano_b": dict(en=(0.9, 20.4, -7.6))}),
        (0.25, {"cabeza": (-5, 9, 6), "mandibula": (-7, 0, 0), "@mano_b": dict(en=(-0.5, 20.6, -6.4))}, "golpe"),
        (0.29, {"cabeza": (-2, 6, 9), "mandibula": (-5, 0, 0)}), (0.32, {"cabeza": (-5, 9, 5), "mandibula": (-2, 0, 0)}),
        (0.40, {"cadera": c(-0.7, -0.2, 0.3, 0, 0, -1), "torso": (4, -4, 1), "cabeza": (4, 12, -6), "mandibula": (0, 0, 0), "@mano_b": dict(en=(5.6, 22.4, -7.0))}),
        (0.52, {"cabeza": (1, 14, -9), "@mano_b": dict(en=(5.8, 21.9, -7.2))}),
        (0.58, {"cabeza": (-4, -24, 0), "torso": (-2, -5, 0), "@mano_b": dict(en=(4.4, 20.2, -4.6))}, "frena"),
        (0.68, {"cadera": c(0.3, -0.5, 0, 0, 0, 1), "cabeza": (-5, -27, 2)}),
        (0.74, {"cabeza": (-5, 26, -2), "torso": (-3, 4, 0), "@mano_b": dict(en=(4.2, 19.9, -4.3))}, "frena"),
        (0.85, {"cadera": c(0.4, -0.3, 0, 0, 0, 1), "cabeza": (-4, 28, -3)}),
        (1, nada)], retraso={"cabeza": 0.02})
    # Anda con la llave de bastón: la apoya a la vez que el pie contrario y se sube sobre ella.
    paso = lambda s: {"cadera": c(0.4 * s, -1.25, 0, 0, 6 * s, 0), "torso": (-4, -10 * s, 1 * s), "cabeza": (-3, 5 * s, 0), "brazo_b": (-11 * s, 0, 3), "ante_b": (-4 * s, 0, 0), "faldon": (-5, 4 * s, 0)}
    alto = lambda s: {"cadera": c(1.2 * s, 0.25, 0, 0, 0, 2 * s), "torso": (-1, 0, -2 * s), "cabeza": (2, 0, 1 * s), "faldon": (-9, 0, 2 * s)}
    anda(f, "andar", 26, 2.5, [
        (0, {**paso(1), **baston(-8.0, -8.6, -9.0, -14.0)}), (0.14, baston(-8.3, -6.6, -9.0, -10.4)), (0.28, {**alto(1), **baston(-8.5, -4.6, -9.0, -6.8)}), (0.5, {**paso(-1), **baston(-8.4, -2.4, -9.0, -1.1)}),
        (0.62, baston(-8.6, -3.2, -9.2, 0.6, 2.6)), (0.78, {**alto(-1), **baston(-8.5, -6.0, -9.4, -7.5, 4.0)}), (0.92, baston(-8.1, -8.2, -9.1, -14.2, 1.6)), (1, {**paso(1), **baston(-8.0, -8.6, -9.0, -14.0)})],
        alto=3.0, apoyo=0.6, punta=24, bola=5.6, retraso={"cabeza": 0.05, "brazo_b": 0.06, "ante_b": 0.1})
    # Corre encorvado, con la mano por delante para que le paguen y la llave a rastras.
    lleva = lambda x, y, z, k: {"@mano_a": dict(en=(x, y, z)), "llave": apunta((-0.16, -0.52 + k, 0.86), (0.1, -0.8, -0.6))}
    corre = lambda s: {"cadera": c(0.3 * s, -2.9, -0.8, -5, 9 * s, 0), "torso": (-15, -13 * s, 0), "cabeza": (11, 5 * s, 0), "faldon": (-16, 5 * s, 0)}
    vuela = lambda s: {"cadera": c(0.5 * s, -0.2, -0.8, -4, 3 * s, 1 * s), "torso": (-18, -5 * s, 0), "cabeza": (15, 2 * s, 0), "faldon": (-26, 0, 0)}
    anda(f, "correr", 42, 4.5, [
        (0, {"@mano_b": dict(en=(6.0, 20.0, -15.0)), **lleva(-9.4, 14.0, 1.0, 0)}), (0.14, {**corre(1), "@mano_b": dict(en=(5.6, 18.4, -14.4)), "mandibula": (-14, 0, 0)}), (0.42, {**vuela(1), "@mano_b": dict(en=(6.2, 21.2, -15.6)), "mandibula": (-5, 0, 0), **lleva(-9.8, 14.9, 3.0, 0.07)}),
        (0.64, {**corre(-1), "@mano_b": dict(en=(5.6, 18.6, -14.0)), "mandibula": (-14, 0, 0)}), (0.92, {**vuela(-1), "@mano_b": dict(en=(6.2, 21.2, -15.4)), "mandibula": (-5, 0, 0), **lleva(-9.2, 14.7, 0.2, 0.05)}), (1, {"@mano_b": dict(en=(6.0, 20.0, -15.0)), **lleva(-9.4, 14.0, 1.0, 0)})],
        alto=5.0, apoyo=0.36, punta=38, bola=6.4, retraso={"cabeza": 0.03})
    f.marcha("girarse", 50, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, {**quieta, "cadera": c(1, -0.7)}), (0.25, {"cadera": c(0, -0.2)}), (0.5, {"cadera": c(-1, -0.7)}), (0.75, {"cadera": c(0, -0.2)}), (1, {**quieta, "cadera": c(1, -0.7)})], rumbo="giro", alto=2.4)

    # El golpe: la llave viene de atrás, rasando el suelo, y sube por delante.
    f.gesto("ataca", [
        (0, {}),
        (0.12, {"cadera": c(-1.2, -1.8, 1.6, 0, 14, 0), "torso": (-4, 26, 4), "cabeza": (2, -32, 0), "mandibula": (-6, 0, 0), "@mano_a": dict(en=(-11.5, 17.0, 5.6)), "llave": apunta((-0.35, 0.12, 0.93), (0, -1, 0.1)), "@mano_b": dict(en=(4.0, 20.0, -11.0)), "@pie0": (0.4, 1.6, -2.5), "faldon": (4, 8, 0)}, "frena"),
        (0.20, {"cadera": c(0, -2.6, -2.0, -3, -4, 0), "torso": (-14, 0, 0), "@mano_a": dict(en=(-9.6, 16.4, -5.0)), "llave": apunta((-0.25, -0.90, 0.12), (0.1, 0, -1)), "@pie0": (0.5, 0.0, -6.0)}, "golpe"),
        (0.25, {"cadera": c(0.8, -2.5, -4.2, -4, -14, 0), "torso": (-16, -20, -3), "cabeza": (16, 26, 0), "mandibula": (-24, 0, 0), "@mano_a": dict(en=(-5.0, 17.6, -12.4)), "llave": apunta((0.12, -0.24, -0.96), (0.1, 1, -0.2)), "@mano_b": dict(en=(9.6, 17.0, 2.0)), "faldon": (-14, -10, 0)}, "golpe"),
        (0.35, {"cadera": c(0.9, -2.0, -4.0, -2, -20, 0), "torso": (-8, -32, -3), "cabeza": (10, 40, 0), "mandibula": (-16, 0, 0), "@mano_a": dict(en=(0.6, 21.4, -12.4)), "llave": apunta((0.72, 0.42, -0.55), (-0.5, 0.8, 0)), "@mano_b": dict(en=(10.4, 17.6, 3.0)), "faldon": (-10, -14, 0), "@pie0": (0.5, 0, -6.0)}, "frena"),
        (0.47, {"cadera": c(0, -1.4, -2.0, 0, -8, 0), "torso": (-5, -14, 0), "cabeza": (4, 18, 0), "mandibula": (-4, 0, 0), "@mano_a": dict(en=(-7.6, 19.0, -11.0)), "llave": apunta((0.0, -0.6, -0.8), (0.2, 0.8, -0.5)), "@mano_b": dict(en=(7.6, 18.6, -3.0)), "@pie0": (0.2, 1.4, -2.6)}),
        (0.6, {**nada, "@pie0": (0, 0, 0)})],
        marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Echa la llave al suelo: busca el ojo de la cerradura, la levanta de puntillas, la hunde con todo el cuerpo y le da la vuelta.
    mano = lambda x, y, z: {"@mano_a": dict(en=(x, y, z))}
    otra = lambda x, y, z: {"@mano_b": dict(en=(x, y, z))}
    f.gesto("onda", [
        (0, {}),
        (0.17, {"cadera": c(-0.4, -0.8, 0, 0, 0, -1), "torso": (-6, 8, 0), "cabeza": (-16, 6, 0), "mandibula": (-3, 0, 0), **mano(-6.8, 19.6, -8.4), "llave": apunta((0.16, -1, -0.14)), **otra(6.6, 17.8, -6.0)}),
        (0.30, {**mano(-5.4, 17.5, -10.6), "llave": apunta((0.06, -1, -0.03)), "torso": (-10, 6, 0), "cabeza": (-18, -4, 0)}, "golpe"),
        (0.40, {**mano(-5.2, 18.3, -10.4), "llave": apunta((0.12, -1, -0.06))}), (0.50, {**mano(-5.0, 17.4, -10.6), "llave": apunta((0.02, -1, -0.02)), "cabeza": (-19, 2, 0), "cadera": c(0, -2.2, -0.6, 0, 0, 0), "torso": (-13, 6, 0)}, "golpe"),
        (0.60, {"cadera": c(0, -3.0, -0.6, 0, 0, 0), "torso": (-15, 6, 0)}),
        (0.98, {"cadera": c(0, 0.1, 1.8, 5, 4, 0), "torso": (16, 8, 2), "cabeza": (-18, -8, 4), "mandibula": (-14, 0, 0), **mano(-5.0, 26.5, -7.2), "llave": apunta((0.05, -1, 0.10)), **otra(8.6, 24.0, -7.6), "faldon": (6, 0, 0), "@pie0": dict(sitio=(0, 1.0, -0.6), giro=(-13, 0, 0)), "@pie1": dict(sitio=(0, 1.0, -0.6), giro=(-13, 0, 0))}, "frena"),
        *[(1.03 + 0.055 * i, {"torso": (17, 8, 2 + 1.3 * (-1) ** i), **mano(-5.0 + 0.3 * (-1) ** i, 26.5, -7.0), "cabeza": (-19, -8, 4 + 1.5 * (-1) ** i)}) for i in range(5)],
        (1.29, {"cadera": c(0, 0.2, 2.2, 5, 5, 0), "torso": (19, 9, 2), **mano(-5.0, 26.6, -6.6), "mandibula": (-24, 0, 0), **otra(9.4, 25.0, -6.6)}),
        (1.4, {"cadera": c(0, -6.8, -2.0, -6, 0, 0), "torso": (-26, 0, 0), "cabeza": (14, 0, 0), "mandibula": (-4, 0, 0), **mano(-3.4, 14.4, -11.6), "llave": apunta((0.0, -1, 0.0)), **otra(0.6, 20.6, -11.6), "faldon": (26, 0, 0), "@pie0": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "@pie1": dict(sitio=(0, 0, 0), giro=(0, 0, 0))}, "golpe"),
        (1.48, {"cadera": c(0, -7.4, -2.0, -6, 0, 0), "torso": (-30, 0, 0), "cabeza": (4, 0, 0), "faldon": (-12, 0, 0)}, "frena"),
        (1.58, {"cadera": c(0, -6.0, -1.6, -4, 0, 0), "torso": (-23, -8, 0), "cabeza": (12, 6, 0), "mandibula": (-8, 0, 0), "faldon": (5, 0, 0), **otra(1.4, 18.6, -12.0)}),
        (1.74, {"cadera": c(0.8, -6.4, -1.6, -4, 8, 0), "torso": (-24, 18, 4), "cabeza": (12, -14, 6), "mandibula": (-18, 0, 0), "llave": M(0, 88, 0), **otra(7.6, 17.0, -6.0)}, "golpe"),
        (1.84, {"llave": M(0, 84, 0), "torso": (-21, 14, 2), "cabeza": (12, -10, 2), "mandibula": (-4, 0, 0)}),
        (2.04, {"cadera": c(0, -1.6, 0, 0, 0, 0), "torso": (-4, 6, 0), "cabeza": (4, 0, 0), "llave": M(0, 30, 0), **mano(-6.4, 20.2, -8.4)}),
        (2.3, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # Da golpes en el techo con el ojo de la llave, como con la escoba a los vecinos de arriba, y les grita: toc, toc… y toc.
    sube = lambda y, z=-7.6, x=-6.2, k=0.0: {**mano(x, y, z), "llave": apunta((0.06 + k, -1, 0.06))}
    grita = otra(4.4, 22.0, -9.4)
    toc = lambda t, a: [(t - 0.15, {"cadera": c(0, -3.4, 0.6, 0, -4, 0), "torso": (6, -6, 0), "cabeza": (20, 8, -6), "mandibula": (-5, 0, 0), **sube(18.6)}),
                        (t, {"cadera": c(0, -0.6, 0, 0, 4, 0), "torso": (12, 8, -2), "cabeza": (26, -2, -5), "mandibula": (-a, 0, 0), **sube(27.0)}, "golpe"), (t + 0.06, {**sube(25.0), "cabeza": (21, -2, -5)}, "frena")]
    f.gesto("derrumbe", [
        (0, {}),
        (0.16, {"torso": (4, 0, 0), "cabeza": (24, 6, -6), "mandibula": (-8, 0, 0), **mano(-7.0, 20.4, -7.4), "llave": M(0, 0, 0), **grita}),
        *toc(0.48, 20), *toc(0.86, 24),
        (1.14, {"cadera": c(0, -5.6, 1.4, 0, -6, 0), "torso": (2, -10, 0), "cabeza": (30, 10, -4), "mandibula": (-8, 0, 0), **sube(18.0), "faldon": (8, 0, 0)}), (1.27, {"cadera": c(0, -6.2, 1.5, 0, -6, 0), **sube(17.7)}),
        (1.4, {"cadera": c(0, -0.3, -0.2, 0, 6, 0), "torso": (17, 12, -3), "cabeza": (28, -6, -5), "mandibula": (-30, 0, 0), **sube(26.8), **otra(6.8, 24.4, -9.0), "faldon": (-10, 0, 0)}, "golpe"),
        (1.48, {**sube(24.4, k=0.06), "torso": (12, 8, 0)}, "frena"),
        (1.66, {"cadera": c(0, -4.6, 1.0), "torso": (-14, -8, 0), "cabeza": (-16, -4, 6), "mandibula": (-3, 0, 0), **mano(-9.0, 17.7, -12.0), "llave": apunta((0.0, -1, 0.0)), **otra(2.6, 27.6, -9.6)}),
        (1.78, {"cadera": c(0.4, -4.9, 1.0), "cabeza": (-18, 6, 2)}), (1.92, {"cabeza": (-12, 10, -4), "cadera": c(0, -3.6, 0.8)}), (2.25, nada)],
        marcas={"golpe": 1.4}, entra=0.12, ondas=0.3, mirada=0.2)
    # «Tres siglos sin pagar el alquiler. Hoy cobro.»: se inclina, pide con la mano y remata con dos golpes de llave.
    f.gesto("presenta", junta([
        (0, {}),
        (0.30, {"cadera": c(-0.8, -0.2, 0.8, 0, 0, -1), "torso": (8, 6, 0), "cabeza": (6, -8, -6), **quieta, "@mano_b": dict(en=(7.0, 19.0, -5.0))}),
        (0.62, {"cadera": c(0.4, -2.2, -2.2, -3, -4, 0), "torso": (-16, -12, 0), "cabeza": (16, 6, 8), "@mano_b": dict(en=(4.4, 17.8, -16.0))}, "rebota"),
        (0.86, {"cabeza": (14, -8, -6), "@mano_b": dict(en=(4.4, 19.0, -16.2))}), (1.0, {"@mano_b": dict(en=(4.6, 17.4, -16.0))}), (1.12, {"cabeza": (15, 8, 7), "@mano_b": dict(en=(4.4, 18.8, -16.4))}), (1.26, {"@mano_b": dict(en=(4.6, 17.6, -15.8)), "torso": (-15, -10, 0), "cadera": c(0.4, -2.2, -2.0, -3, -4, 0), "@mano_a": dict(en=L), "llave": M(0, 0, 0)}),
        (1.42, {"cadera": c(-0.4, -0.2, 0.4), "torso": (4, 4, 0), "cabeza": (4, 0, 0), "@mano_a": dict(en=(-8.0, 22.4, -6.0)), "@mano_b": dict(en=(5.4, 20.4, -7.4))}),
        (1.52, {"cadera": c(-0.2, -1.6, 0), "torso": (-7, 2, 0), "cabeza": (10, 0, 0), "@mano_a": dict(en=L), "faldon": (8, 0, 0)}, "golpe"), (1.66, {"cadera": c(-0.2, -0.9, 0), "torso": (-3, 2, 0), "cabeza": (4, 0, 0), "faldon": (-3, 0, 0)}), (2.0, nada)],
        habla(0.34, 1.12, 5), habla(1.46, 1.8, 2)), entra=0.14, ondas=0.5, mirada=1.0)
    f.gesto("encaja", [(0, {}), (0.05, {"cadera": c(0, -0.2, 1.4), "torso": (8, -8, 4), "cabeza": (14, 12, -12), "mandibula": (-24, 0, 0), "brazo_b": (0, 0, 16), "faldon": (10, 0, 0)}, "frena"), (0.17, {"torso": (-4, 3, -2), "cabeza": (-6, -5, 5), "mandibula": (-4, 0, 0), "faldon": (-5, 0, 0)}),
                       (0.35, {"cadera": c(), **{h: (0, 0, 0) for h in ("torso", "cabeza", "mandibula", "brazo_b", "faldon")}})], suma=True)
    # Se desmonta: se le van las piernas, el cuerpo se pliega y la calavera cae delante con el sombrero puesto.
    monton = {"cadera": c(0, -11.2, 2.4, -8, 0, 0), "torso": (-66, 6, 8), "faldon": (-66, 0, 0)}
    cae = lambda p, x, y, z, g: {"cabeza": dict(sitio=suelto(f, p, "cabeza", (x, y, z)), giro=giro_de(f, p, "cabeza", g))}
    f.gesto("muere", [
        (0, {}),
        (0.10, {"cadera": c(0, -0.7, 1.0, 3, 0, 0), "torso": (10, -8, 5), "cabeza": dict(giro=(16, 12, -12), sitio=(0, 0.2, 0)), "mandibula": (-26, 0, 0), "@mano_a": dict(en=(-10.4, 20.0, -6.0)), "llave": apunta((0.1, -1, 0.1), (0, 0, -1)), "@mano_b": dict(en=(9.0, 21.0, -6.0))}, "frena"),
        (0.24, {"cadera": c(0, -1.6, 1.0, 0, 0, 0), "torso": (2, -4, 3), "cabeza": dict(giro=(4, 4, -4), sitio=(0, 1.2, 0))}), (0.38, {"@mano_a": dict(en=(-11.2, 15.4, -6.8)), "llave": apunta((0.17, -0.84, -0.42), (-0.2, 0.2, -1))}, "golpe"),
        (0.50, {**monton, "cadera": c(0, -11.8, 2.4, -8, 0, 0), "torso": (-30, 4, 8), "faldon": (-50, 0, 0), **cae({**monton, "torso": (-30, 4, 8)}, 0.6, 19.0, -9.0, (-14, 10, 6)), "mandibula": (-10, 0, 0), "@mano_a": dict(en=(-12.6, 6.0, -8.0)), "llave": apunta((0.25, -0.35, -0.9), (-0.8, 0.6, 0)), "@mano_b": dict(en=(11.0, 6.0, -6.4)), "@pie0": dict(sitio=(1.6, 0, -1.0), giro=(0, -24, 0)), "@pie1": dict(sitio=(-1.6, 0, -1.0), giro=(0, 24, 0))}, "golpe"),
        (0.64, {**monton, **cae(monton, 1.4, 4.2, -14.6, (-20, 16, 10)), "mandibula": (-2, 0, 0), "@mano_a": dict(en=(-12.4, 1.6, -9.0)), "llave": apunta((0.42, -0.01, -0.9), (-0.8, 0.7, 0)), "@mano_b": dict(en=(11.0, 1.9, -9.4))}, "golpe"),
        (0.74, {**cae(monton, 2.0, 7.0, -16.0, (8, 24, -4)), "mandibula": (-18, 0, 0), "llave": apunta((0.42, -0.04, -0.9), (-0.9, 0.5, 0))}, "frena"),
        (0.85, {**cae(monton, 2.5, 4.4, -17.0, (-3, 30, -10)), "mandibula": (-3, 0, 0)}, "golpe"), (0.92, {**cae(monton, 2.6, 4.9, -17.2, (2, 32, -5)), "mandibula": (-8, 0, 0)}, "frena"), (1.0, {**cae(monton, 2.6, 4.3, -17.2, (-2, 32, -8)), "mandibula": (-2, 0, 0)}, "golpe")],
        entra=0.06, ondas=0, mirada=0)
    return f
