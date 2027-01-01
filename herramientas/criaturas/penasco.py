"""El Peñasco: una tortuga tan vieja que le ha crecido el monte encima. Lleva un dolmen en lo alto, musgo, setas y cristales que dan luz, y cuando se mete en el caparazón parece una colina más."""

import numpy as np

from criaturas.criatura import montar, parpadea
from criaturas.pelaje import celdas, hueso, ruido, suave, tono, tonos
from escultor import giro
from liso import unitario
from molde import Molde

CENTRO, ZOOM, MEDIDA = (0, 18, -2), 6.6, (540, 420)
#: La cúpula del caparazón: su centro y sus radios.
CUPULA, RADIOS = np.array((0, 15.0, 2.0)), np.array((19.5, 17.5, 21.5))
LADOS = ((0, 1), (1, -1))
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", (0, 13.5, 1)),
    "cuello": ("tronco", (0, 12.5, -15)),
    "cabeza": ("cuello", (0, 14.5, -23.5)),
    "ojos": ("cabeza", (0, 16.3, -30.4)),
    "mandibula": ("cabeza", (0, 12.2, -26.0)),
    "cola": ("tronco", (0, 10.5, 20)),
    "maza": ("cola", (0, 7.6, 28.5)),
    **{h: v for k, z, d in ((0, -12.0, -3.0), (1, 13.0, 2.5)) for j, s in LADOS for h, v in {f"muslo{k}{j}": ("tronco", (s * 11.5, 13.5, z)), f"pierna{k}{j}": (f"muslo{k}{j}", (s * 17.2, 9.6, z + d)), f"pie{k}{j}": (f"pierna{k}{j}", (s * 16.6, 3.6, z + d))}.items()},
}


# --- Pintar ------------------------------------------------------------------------------------------------------------------
def _placas():
    """Hacia dónde cae el centro de cada placa: la fila del espinazo, dos a cada lado y las del borde."""
    r = np.radians
    l = [(0.05 * (-1) ** i, np.cos(r(a)), np.sin(r(a))) for i, a in enumerate((-64, -33, -2, 29, 59))]
    l += [(s * np.sin(r(53)) * np.cos(r(b + 3 * s)), np.cos(r(53)), np.sin(r(53)) * np.sin(r(b + 3 * s))) for s in (1, -1) for b in (-56, -19, 17, 53)]
    l += [(np.sin(r(c)) * 0.995, 0.10, np.cos(r(c)) * 0.995) for c in np.arange(9, 369, 18)]
    return np.array([unitario(q) for q in l])


PLACAS = _placas()


def _placa(P):
    """A cuánto queda de la juntura más cercana, en píxeles, y qué placa es."""
    q = (P - CUPULA) / RADIOS
    q = q / np.maximum(np.linalg.norm(q, axis=-1, keepdims=True), 1e-6)
    q = q + 0.035 * np.stack([ruido(P, 4.0, 2, 60 + i) - 0.5 for i in range(3)], -1)
    d = np.linalg.norm(q[..., None, :] - PLACAS, axis=-1) * 19
    i = np.argsort(d, -1)[..., :2]
    a, b = (np.take_along_axis(d, i[..., k:k + 1], -1)[..., 0] for k in (0, 1))
    return b - a, i[..., 0]


def _musgo(P):
    """Cuánto musgo hay: más arriba y hacia atrás, y por las junturas."""
    alto = suave(14, 33, P[..., 1]) * 0.20 + suave(-10, 22, P[..., 2]) * 0.08
    return suave(0.56, 0.62, ruido(P, 8.5, 3, 71) + alto)


def piedra(P, N, t=0.5, s=1):
    """Granito con vetas y líquenes. @param t lo claro que es"""
    r, q = ruido(P, 2.2, 3, 30 + s), ruido(P, (6, 1.3, 6), 3, 33 + s)
    c = tonos(0.55 * r + 0.45 * q + (np.asarray(t) - 0.5), (0.15, (78, 78, 90)), (0.45, (124, 122, 130)), (0.7, (160, 156, 156)), (0.95, (198, 192, 184)))
    return tono(c, (176, 158, 96), suave(0.70, 0.76, ruido(P, 2.6, 2, 37 + s)) * 0.55)


def verde(P):
    """Musgo mullido, con alguna flor blanca."""
    a, b, _ = celdas(P, 1.15, 7)
    c = tonos(ruido(P, 3.6, 3, 73) * 0.85 + 0.30 * (b - a), (0.2, (50, 84, 36)), (0.45, (88, 130, 48)), (0.7, (128, 166, 62)), (0.9, (170, 198, 90)))
    d, _, z = celdas(P, 3.4, 74)
    return tono(c, (246, 242, 222), ((d < 0.16) & (z > 0.62)) * 0.95)


def _grietas(P):
    """Las junturas de las placas que quedan cerca de los cristales, por donde se ve la luz de dentro."""
    g, _ = _placa(P)
    cerca = np.min([np.linalg.norm(P - _sobre(v)[0], axis=-1) / (0.9 * alto + 2.2) for v, alto, _ in VETAS], 0)
    return (g < 0.62 * np.clip(1.25 - cerca, 0, 1)) & (P[..., 1] > 13)


def losa(P, N):
    g, i = _placa(P)
    azar = np.abs(np.sin(i * 12.9898 + 4.1) * 43758.5453) % 1
    c = piedra(P, N, 0.38 + 0.24 * azar + 0.06 * np.sin(g * 2.6 + 3 * ruido(P, 3, 2, 39)))
    c = tono(c, c * np.array((1.07, 0.99, 0.88)), (azar > 0.55) * 0.8)
    c = tono(c, (46, 44, 52), suave(0.75, 0.25, g))
    m = np.maximum(_musgo(P), suave(0.9, 0.3, g) * suave(0.50, 0.58, ruido(P, 5, 2, 75) + 0.1 * suave(14, 30, P[..., 1])))
    c = tono(c, verde(P), m * suave(-0.5, 0.05, N[..., 1]))
    return np.where(_grietas(P)[..., None], tonos(g, (0.0, (214, 255, 252)), (0.35, (88, 224, 236)), (0.7, (28, 132, 166))), c)


def _relieve(P):
    g, _ = _placa(P)
    m = _musgo(P)
    return 1.25 * suave(0.1, 1.5, g) + 0.17 * np.sin(g * 2.6) * (1 - m) + 0.5 * ruido(P, 2.0, 2, 77) + m * (0.7 + 0.5 * ruido(P, 1.1, 2, 78))


def canto(P, N):
    """Roca partida en lascas, cada una de un tono, con musgo en lo de arriba."""
    a, b, z = celdas(P, 2.9, 92)
    c = piedra(P, N, 0.34 + 0.30 * z, 2)
    c = tono(c * 0.55, c, suave(0.03, 0.16, b - a))
    return tono(c, verde(P), suave(0.57, 0.63, ruido(P, 4, 3, 91)) * suave(0.2, 0.7, N[..., 1]))


def cuero(P, N):
    """Piel de tortuga: escamas grandes en la cara de fuera y arrugas en los pliegues."""
    a, b, z = celdas(P, (2.1, 1.7, 2.1), 81)
    c = tonos(ruido(P, 3.4, 3, 82) * 0.6 + z * 0.4, (0.2, (82, 80, 62)), (0.5, (116, 112, 84)), (0.8, (152, 146, 110)))
    return tono(c * 0.72, c * 1.06, suave(0.05, 0.28, b - a))


def panza(P, N):
    x, z = P[..., 0], P[..., 2] - 1
    junta = np.minimum(np.abs(x), np.abs((z + 30) % 7.5 - 3.75))
    c = tonos(ruido(P, (3, 3, 1.4), 3, 84), (0.2, (150, 122, 78)), (0.6, (196, 168, 112)), (0.9, (222, 200, 148)))
    return tono(c, (86, 66, 46), suave(0.55, 0.2, junta))


def facetas(P, N):
    """Cristal: cada cara, de un tono, y la punta casi blanca."""
    t = np.clip(0.5 + 0.35 * N[..., 1] + 0.25 * np.sin(np.arctan2(N[..., 0], N[..., 2]) * 2 + 1), 0, 1)
    return tonos(t + 0.2 * (ruido(P, (0.8, 3, 0.8), 2, 86) - 0.5), (0.0, (18, 104, 140)), (0.4, (48, 186, 212)), (0.75, (130, 240, 244)), (1.0, (236, 255, 252)))


def seta(P, N):
    a, _, z = celdas(P, 1.25, 88)
    return np.where(((a < 0.34) & (N[..., 1] > -0.1))[..., None], (250, 240, 222), np.array((206, 46, 38)) * (0.85 + 0.3 * ruido(P, 1.5, 2, 89))[..., None])


PALETA = {
    "losa": dict(c=(1, 1, 1), pinta=losa, bulto=_relieve, filo=0.25, brillo=0.06, luz=_grietas),
    "roca": dict(c=(1, 1, 1), pinta=canto, bulto=lambda P: (lambda q: 0.9 * suave(0.02, 0.30, q[1] - q[0]) + 1.3 * q[2])(celdas(P, 2.9, 92)), filo=0.5, brillo=0.06),
    "dolmen": dict(c=(1, 1, 1), pinta=lambda P, N: tono(piedra(P, N, 0.72, 3), verde(P), suave(0.60, 0.66, ruido(P, 3.5, 3, 93) + 0.10 * (N[..., 1] > 0.6))), bulto=lambda P: 0.45 * ruido(P, 1.6, 3, 94), filo=0.5),
    "cuero": dict(c=(1, 1, 1), pinta=cuero, bulto=lambda P: (lambda q: 0.5 * suave(0.05, 0.35, q[1] - q[0]))(celdas(P, (2.1, 1.7, 2.1), 81)), brillo=0.10),
    "panza": dict(c=(1, 1, 1), pinta=panza, brillo=0.08),
    "negro": dict(c=(22, 20, 24)),
    "boca": dict(c=(140, 62, 60), pinta=lambda P, N: 0.8 + 0.35 * ruido(P, 1.2, 2, 95), brillo=0.25),
    "pico": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(ruido(P, (1.1, 4.5, 1.1), 3, 96) + 0.30 * suave(13.5, 10.5, P[..., 1]), (0.2, (52, 42, 40)), (0.5, (84, 68, 56)), (0.8, (142, 118, 86)), (1.05, (226, 206, 160))), brillo=0.45, fino=12, filo=0.45),
    "una": dict(c=(1, 1, 1), pinta=hueso, brillo=0.3, filo=0.3),
    "cristal": dict(c=(1, 1, 1), pinta=facetas, luz=True),
    "seta": dict(c=(1, 1, 1), pinta=seta, brillo=0.3),
    "pie_seta": dict(c=(228, 214, 186), pinta=lambda P, N: 0.85 + 0.25 * ruido(P, (0.5, 3, 0.5), 2, 97)),
}


def ojo(a, b, cierra=0.25):
    """Un ojo de cristal, con el párpado de piedra caído hacia el hocico."""
    r = np.hypot(a, b)
    c = tonos(np.hypot(a, b + 0.1), (0.0, (240, 255, 255)), (0.34, (146, 246, 250)), (0.66, (34, 180, 214)), (0.95, (10, 78, 116)))
    c = tono(c, (8, 26, 40), suave(0.17, 0.09, np.abs(a)) * suave(0.72, 0.6, np.abs(b)))
    c = tono(c, (255, 255, 255), suave(0.26, 0.16, np.hypot(a + 0.34, b - 0.12)))
    return c, (r < 1) & (b < cierra)


def hierba(t, h):
    return tonos(t + 0.3 * (h - 0.5), (0.0, (52, 84, 34)), (0.55, (110, 156, 58)), (1.0, (190, 214, 96)))


def _sobre(v, sale=0.0):
    """El punto de la cúpula que queda en esa dirección, y hacia dónde mira ahí."""
    v = unitario(v)
    n = unitario(v / RADIOS)
    return CUPULA + v * RADIOS + n * sale, n


#: Dónde crecen los cristales: dirección en la cúpula, lo altos que son y cuántos.
VETAS = (((-0.62, 0.70, -0.30), 8.6, 4), ((0.72, 0.60, 0.34), 7.6, 4), ((0.30, 0.66, 0.78), 6.4, 3), ((-0.70, 0.50, 0.62), 5.2, 3))


def _cristales(m, p, n, alto, cuantos, s=1, grueso=0.20):
    azar = np.random.default_rng(s)
    lado = unitario(np.cross(n, (0.3, 0.1, 1)))
    otro = np.cross(n, lado)
    for i in range(cuantos):
        a, k = 2 * np.pi * (i + azar.uniform(0, 0.5)) / max(cuantos - 1, 1), 1.0 if i == 0 else azar.uniform(0.45, 0.72)
        d = n if i == 0 else unitario(n + (lado * np.cos(a) + otro * np.sin(a)) * azar.uniform(0.45, 0.75))
        q = p + (0 if i == 0 else 1) * (lado * np.cos(a) + otro * np.sin(a)) * alto * 0.17
        r, l = alto * grueso * (0.55 + 0.45 * k), alto * k
        m.cuerno([q - d * 1.5, q + d * l * 0.72, q + d * l], (r * 0.86, r, 0.05), "cristal", 5, (0, 0.72, 1), puntas="b", curvo=False, parte="cristal", desde=azar.uniform(0, 72), px=3.2)


def esculpir(px=2.9):
    m = Molde(PALETA, px)
    m.sueltas |= {"cristal", "seta", "dolmen"}
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    # --- El caparazón --------------------------------------------------------------------------------------------------------------
    m.pon(m.bola(CUPULA, RADIOS - 1.0), "losa", 0, "caparazon")
    for v in PLACAS[:5]:  # el espinazo, con un bulto en cada placa
        p, n = _sobre(v, -2.6)
        m.pon(m.bola(p, (5.6, 3.6, 4.6), giro(x=np.degrees(np.arctan2(n[2], n[1])))), "losa", 3.5, "caparazon")
    for v in PLACAS[5:13]:
        m.pon(m.bola(_sobre(v, -3.4)[0], 4.9), "losa", 4.0, "caparazon")
    m.pon(m.bola((0, 14.6, 2.0), (21.6, 3.4, 23.4)), "losa", 2.2, "caparazon")
    m.quita(m.bloque((0, 4.0, 2), (40, 8.0, 40)), 0.8, "caparazon")
    m.quita(m.bola((0, 10.5, -22), (8.6, 6.4, 7)), 2.0, "caparazon")
    # --- El cuerpo y el cuello -------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 12.6, 2), (16.4, 7.2, 18.6)), "cuero", 0, "cuerpo")
    m.quita(m.bloque((0, 0.8, 2), (40, 4.6, 40)), 2.0, "cuerpo")
    m.tinta(m.bloque((0, 4, 1), (11.5, 3.4, 15.5), 3), "panza", "cuerpo")
    m.quita(m.bola((0, 11.4, -20.5), (8.4, 5.0, 10.5)), 0.8, "cuerpo")
    m.tinta(m.bola((0, 11.6, -20), (9.4, 5.8, 11.0)), "negro", "cuerpo")
    m.pon(m.tubo([(0, 11.4, -7), (0, 12.6, -14), (0, 13.4, -20), (0, 14.6, -25.5)], (5.0, 5.4, 5.2, 5.0)), "cuero", 0, "cuello")
    for z in (-17.4, -20.0, -22.6):  # los pliegues
        m.quita(m.aro((0, 13.2 + (-15 - z) * 0.14, z), 5.6, 0.55, giro(x=90)), 0.9, "cuello")
    # --- La cabeza --------------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 15.4, -27.6), (6.9, 5.8, 6.4)), "cuero", 0, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 4.7, 13.8, -26.6), (3.3, 3.6, 4.4)), "cuero", 2.5, "cabeza")
    m.pon(m.tubo([(0, 15.6, -30), (0, 15.4, -34.6), (0, 14.2, -37.2)], (4.9, 3.9, 2.5)), "pico", 1.6, "cabeza")
    m.pon(m.tubo([(0, 14.6, -37.2), (0, 12.2, -38.9), (0, 9.9, -38.9)], (2.1, 1.3, 0.25)), "pico", 1.2, "cabeza")
    m.pon(m.hueso((0, 18.6, -31), (0, 15.8, -38.0), 1.5, 1.0), "pico", 1.4, "cabeza")
    for s in (1, -1):
        m.quita(m.bola((s * 2.0, 16.3, -37.0), (0.8, 0.5, 0.9), giro(0, s * 30, 0)), 0.3, "cabeza")
        m.quita(m.bola((s * 6.3, 16.2, -30.6), (2.6, 2.3, 2.3)), 0.8, "cabeza")
    m.quita(m.bloque((0, 8.9, -31), (9, 3.7, 6.6)), 0.5, "cabeza")
    m.tinta(m.bloque((0, 11.9, -31), (3.4, 1.4, 5.6)), "boca", "cabeza")
    # El yelmo de piedra, con las cejas echadas sobre los ojos.
    m.pon(m.bola((0, 20.4, -25.8), (7.2, 2.6, 7.0), giro(x=-9)), "roca", 0.6, "cabeza")
    for s in (1, -1):
        m.pon(m.hueso((s * 1.8, 18.7, -34.0), (s * 7.4, 20.3, -29.2), 1.6, 2.0), "roca", 1.0, "cabeza")
        m.pon(m.hueso((s * 7.2, 20.2, -28.8), (s * 8.8, 20.6, -20.6), 1.9, 0.9), "roca", 1.0, "cabeza")
        m.pon(m.bola((s * 7.4, 13.6, -24.6), (1.9, 3.0, 3.2)), "roca", 0.6, "cabeza")
    m.pon(m.hueso((0, 19.2, -34.0), (0, 22.4, -24), 1.5, 2.1), "roca", 0.9, "cabeza")
    m.pon(m.tubo([(0, 10.9, -25), (0, 10.0, -35.0), (0, 11.0, -36.6)], (4.3, 2.6, 1.0)), "pico", 0, "mandibula")
    m.pon(m.bola((0, 10.8, -25.6), (5.0, 2.5, 3.8)), "cuero", 1.5, "mandibula")
    m.quita(m.bloque((0, 14.9, -31), (9, 2.6, 9)), 0.4, "mandibula")
    m.tinta(m.bloque((0, 12.0, -31), (2.7, 0.9, 5.2)), "boca", "mandibula")
    # --- La cola y las patas --------------------------------------------------------------------------------------------------------------
    m.pon(m.tubo([(0, 11, 17), (0, 9.4, 24), (0, 7.6, 29)], (4.6, 3.6, 2.6)), "cuero", 0, "cola")
    for z, y, r in ((21.5, 12.6, 2.6), (25.4, 10.8, 2.2)):
        m.pon(m.bola((0, y, z), (r, 1.9, 1.8)), "roca", 0.5, "cola")
    m.pon(m.bola((0, 7.0, 32.0), (5.0, 4.6, 5.4)), "roca", 0, "maza")
    for x, y, z in ((3.6, 8.8, 31), (-3.6, 8.4, 33.4), (2.4, 4.8, 34.2), (-2.6, 5.0, 30)):
        m.pon(m.bola((x, y, z), 2.5), "roca", 0.9, "maza")
    for k in (0, 1):
        for j, s in LADOS:
            n, (x, _, z) = f"{k}{j}", eje[f"pie{k}{j}"]
            rodilla = eje[f"pierna{n}"]
            m.pon(m.tubo([(s * 9.6, 15.0, z * 0.90), rodilla * (0.88, 1, 1)], (5.0, 5.6)), "cuero", 0, f"muslo{n}")
            m.pon(m.tubo([rodilla * (0.88, 1, 1), (x, 3.0, z)], (5.5, 4.7)), "cuero", 0, f"pierna{n}")
            d = unitario((s * 0.72, 0.0, -0.7 if k == 0 else 0.25))  # las placas de delante
            m.pon(m.bola((x, 12.0, z) + d * 3.7, (2.7, 2.3, 2.7)), "roca", 0.8, f"muslo{n}")
            m.pon(m.bola((x, 6.4, z) + d * 4.3, (2.6, 2.2, 2.6)), "roca", 0.6, f"pierna{n}")
            m.pon(m.disco((x, 2.0, z), 5.3, 2.0, 1.5), "cuero", 0, f"pie{n}")
    # --- Las mallas -------------------------------------------------------------------------------------------------------------------------
    m.pieza("tronco", eje["tronco"], (0, 19.5, 2))
    m.funda("caparazon", [(0, 11.9, 2), (0, 34.6, 2)], 20, (0.0, 0.09, 0.21, 0.36, 0.52, 0.68, 0.82, 0.93), puntas="B", arriba=(0, 0, -1), con=("cuerpo",))
    m.funda("cuerpo", [(0, 15.5, 2), (0, 5.2, 2)], 16, (0.0, 0.30, 0.62, 0.84, 0.985), puntas="b", arriba=(0, 0, -1))
    # Lo que le ha crecido encima.
    for i, (v, alto, n) in enumerate(VETAS):
        p, d = _sobre(v, -0.6)
        _cristales(m, p, d, alto, n, i + 5)
    top = np.array((0.4, 33.4, 3.4))
    for x, z, a, alto in ((-3.3, 0.5, 4, 5.6), (3.2, -0.4, -6, 5.2)):
        g = giro(0, 12, a)
        q = top + (x, alto / 2 - 1.0, z)
        m.pon(m.bloque(q, (1.35, alto / 2 + 0.6, 1.5), 0.6, g), "dolmen", 0, f"d{x:.0f}")
        m.sueltas.add(f"d{x:.0f}")
        m.funda(f"d{x:.0f}", [q - g @ (0, alto / 2 + 0.9, 0), q + g @ (0, alto / 2 + 0.6, 0)], 6, (0.12, 0.55, 0.95), puntas="", arriba=(0, 0, -1), px=3.4, desde=30)
    g, q = giro(5, 14, -5), top + (0, 5.7, 0)
    m.pon(m.bloque(q, (6.0, 1.15, 2.5), 0.8, g), "dolmen", 0, "dintel")
    m.sueltas.add("dintel")
    m.funda("dintel", [q - g @ (6.0, 0, 0), q + g @ (6.0, 0, 0)], 6, (0.03, 0.35, 0.7, 0.97), puntas="ab", px=3.4, desde=30)
    for v, alto, r in (((0.34, 0.80, -0.56), 3.0, 2.3), ((0.50, 0.74, -0.44), 2.0, 1.5), ((-0.36, 0.84, 0.46), 3.2, 2.5), ((-0.20, 0.82, 0.58), 2.1, 1.6)):
        p, d = _sobre(v, 0.2)
        d = unitario(d + (0, 0.8, 0))
        m.cuerno([p - d, p + d * alto], (r * 0.40, r * 0.34), "pie_seta", 5, 2, puntas="", curvo=False, parte="seta")
        m.cuerno([p + d * (alto - r * 0.15), p + d * (alto + r * 0.35), p + d * (alto + r * 0.85)], (r, r * 0.86, r * 0.30), "seta", 7, 3, puntas="ab", curvo=False, parte="seta", px=4)
    azar = np.random.default_rng(4)
    for v in ((0.16, 0.95, -0.25), (-0.30, 0.90, -0.10), (0.52, 0.80, 0.05), (-0.10, 0.90, 0.42), (-0.55, 0.78, 0.25), (0.28, 0.88, 0.40), (-0.14, 0.86, -0.50)):
        p, d = _sobre(v, -0.2)
        a = azar.uniform(0, np.pi)
        u = unitario(np.cross(d, (np.cos(a), 0, np.sin(a))))
        alto = azar.uniform(3.6, 5.0)
        m.flecos([p - u * 2.4 - d * 0.9, p + u * 2.4 - d * 0.9], unitario(d + (0, 1.0, 0)), lambda t, alto=alto: alto * (1 - 1.5 * (t - 0.5) ** 2), hierba, 1, 0.8, azar.uniform(-0.25, 0.25), raiz=0.0, px=4.5, semilla=int(100 + 50 * a), hondo=0.35)
    m.pieza("cuello", eje["cuello"])
    m.funda("cuello", [(0, 11.5, -7.5), (0, 13.2, -18), (0, 14.6, -26)], 10, (0.0, 0.36, 0.68, 1.0), puntas="b")
    m.pieza("cabeza", eje["cabeza"])
    m.funda("cabeza", [(0, 17.0, -19.4), (0, 17.0, -27), (0, 15.6, -34), (0, 12.6, -40)], 12, (0.03, 0.17, 0.32, 0.46, 0.57, 0.68, 0.80, 0.92), puntas="aB")
    _cristales(m, np.array((0, 21.6, -27.6)), unitario((0, 1, -0.25)), 7.0, 3, 21)
    m.pieza("ojos", eje["ojos"])
    for s in (1, -1):
        d = unitario((s * 0.84, 0.06, -0.60))
        m.estampa(np.array((s * 4.6, 16.3, -30.4)) + d * 1.9, d, 4.0, 4.0, lambda a, b, s=s: ojo(a / 1.95, b / 1.95, 0.44 - 0.40 * a * s / 1.95), luz=True, px=6)
    m.pieza("mandibula", eje["mandibula"])
    m.funda("mandibula", [(0, 10.6, -22.4), (0, 10.4, -38)], 8, (0.05, 0.3, 0.62, 0.9), puntas="ab")
    m.pieza("cola", eje["cola"])
    m.funda("cola", [(0, 11, 15), (0, 9.4, 24), (0, 7.4, 30)], 8, (0.06, 0.36, 0.68, 0.94), puntas="")
    m.pieza("maza", eje["maza"])
    m.funda("maza", [(0, 7.4, 26.6), (0, 7.0, 37.8)], 9, (0.06, 0.28, 0.55, 0.82), puntas="aB")
    _cristales(m, np.array((0, 10.0, 33.0)), unitario((0, 0.9, 0.5)), 6.0, 3, 33)
    for k in (0, 1):
        for j, s in LADOS:
            n, (x, _, z) = f"{k}{j}", eje[f"pie{k}{j}"]
            rodilla = eje[f"pierna{n}"] * (0.88, 1, 1)
            m.pieza(f"muslo{n}", eje[f"muslo{n}"])
            fuera = unitario(rodilla - (s * 9.6, 15.0, z * 0.90))
            m.funda(f"muslo{n}", [np.array((s * 9.6, 15.0, z * 0.90)) - fuera * 5.0, rodilla + fuera * 5.4], 9, (0.10, 0.40, 0.68, 0.90), puntas="b", arriba=(0, 0, -1), con=(f"pierna{n}",))
            m.pieza(f"pierna{n}", eje[f"pierna{n}"])
            m.funda(f"pierna{n}", [rodilla + (0, 4.6, 0), (x, 1.6, z)], 9, (0.05, 0.28, 0.58, 0.92), puntas="a", arriba=(0, 0, -1), con=(f"muslo{n}",))
            m.pieza(f"pie{n}", eje[f"pie{n}"])
            m.funda(f"pie{n}", [(x, 4.6, z), (x, 0, z)], 9, (0.14, 0.45, 0.99), puntas="ab", arriba=(0, 0, -1))
            for a in (-38, 0, 38):
                d = giro(0, a + (s * -24 if k == 0 else s * -38)) @ (0, 0, -1.0)
                m.cuerno([(x, 1.8, z) + d * 4.0, (x, 1.3, z) + d * 6.6, (x, 0.35, z) + d * 8.0], (1.5, 1.2, 0.1), "una", 4, 3, puntas="b", parte="una", desde=45, px=3.6)
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
PATAS = ("00", "01", "10", "11")


def figura(molde):
    f = montar("penasco", 1.75, 3.4, 3.4, HUESOS, molde)
    for n in PATAS:
        s = 1 if n[1] == "0" else -1
        f.pata(f"pie{n}", f"muslo{n}", f"pierna{n}", dobla=(s, 0.35, -0.3 if n[0] == "0" else 0.3))
    f.mira("cuello", 0.45, 16, 30).mira("cabeza", 0.45, 18, 34)
    f.muelle("cola", "gy", 34, 4, giro=-16, lado=-3, tope=30).muelle("maza", "gy", 26, 3, giro=-18, lado=-4, tope=30)
    f.onda("tronco", "t", 0.008, 0.16)
    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    cara = lambda a=0.0, b=0.0, boca=0.0, gy=0.0, gz=0.0, sale=0.0: {"cuello": dict(giro=(a, gy * 0.5, gz * 0.4), sitio=(0, 0, -sale)), "cabeza": (b, gy * 0.5, gz * 0.6), "mandibula": (-boca, 0, 0)}
    rabo = lambda a=0.0, b=0.0, c_=0.0: {"cola": (a, b, 0), "maza": (a * 0.5, b * 0.8, c_)}
    quietas = {f"@pie{n}": (0, 0, 0) for n in PATAS}
    nada = {**c(), **cara(), **rabo()}

    # Mastica con calma, mira a un lado y a otro y se sacude las hojas.
    f.marcha("reposo", 8.0, rumbo="quieto", claves=parpadea([
        (0, nada), (0.08, {**c(-0.5), **cara(-4, -4, 5)}), (0.12, cara(-5, -4, 0)), (0.16, cara(-4, -5, 6)), (0.20, cara(-5, -4, 0)), (0.24, {**c(0.1), **cara(-3, -3, 5)}), (0.28, cara(-2, -2, 0)),
        (0.38, {**c(-0.3, 0, 0, 0.4), **cara(6, 4, 0, 26), **rabo(0, -9)}), (0.50, {**cara(7, 3, 0, 28, 4)}), (0.62, {**c(0.1, 0, 0, -0.4), **cara(4, 2, 0, -24), **rabo(0, 9)}), (0.70, cara(4, 3, 0, -25, -4)),
        (0.78, {**c(-1.2, 0.4), **cara(-6, -6)}), (0.80, c(-0.8, 0.4, 0, 0, 2.2)), (0.82, c(-0.8, 0.4, 0, 0, -2.2)), (0.84, {**c(-0.8, 0.4, 0, 0, 1.8), **cara(-8, -4, 0, 0, 8)}), (0.86, {**c(-0.8, 0.4, 0, 0, -1.4), **cara(-8, -4, 0, 0, -8)}), (0.90, {**c(0.2), **cara(6, 8, 12)}), (0.95, cara(3, 3, 0)),
        (1, nada)], 0.21, 0.50, 0.535, 0.81, 0.925, dura=8.0))
    va = lambda y, s, gx=0.0: {**c(y, 0, gx, 1.5 * s, 3.4 * s, 2.2 * s), **rabo(0, -8 * s)}
    paso = {"pie00": 0.25, "pie10": 0.0, "pie01": 0.75, "pie11": 0.5}
    f.marcha("paso", 14, 0.7, paso, [(0, {**va(-0.9, 1), **cara(-5, 4)}), (0.25, {**va(0.1, 0.3), **cara(1, -1)}), (0.5, {**va(-0.9, -1), **cara(-5, 4)}), (0.75, {**va(0.1, -0.3), **cara(1, -1)}), (1, {**va(-0.9, 1), **cara(-5, 4)})], alto=2.6, apoyo=0.70, punta=10)
    f.marcha("prisa", 16, 1.9, paso, [(0, {**va(-1.8, 1.2, 1), **cara(-7, 5, 4)}), (0.25, {**va(-0.3, 0.3, -1), **cara(1, -1, 7)}), (0.5, {**va(-1.8, -1.2, 1), **cara(-7, 5, 4)}), (0.75, {**va(-0.3, -0.3, -1), **cara(1, -1, 7)}), (1, {**va(-1.8, 1.2, 1), **cara(-7, 5, 4)})], alto=3.6, apoyo=0.60, punta=14)
    f.marcha("gira_paso", 30, 60, paso, [(0, va(-0.8, 0.6)), (0.5, va(-0.8, -0.6)), (1, va(-0.8, 0.6))], rumbo="giro", alto=2.6)

    # El cuello sale disparado y el pico se cierra.
    f.gesto("muerde", [
        (0, {}), (0.14, {**c(-0.8, 2.2, 2), **cara(10, 10, 30, sale=-3.5)}, "frena"), (0.25, {**c(-1.4, -3.6, -3), **cara(-10, -6, 34, sale=8.5), "@pie00": (0, 0, -1.5), "@pie01": (0, 0, -1.5)}, "golpe"), (0.30, cara(-12, -8, 0, sale=7.5), "golpe"),
        (0.38, {**c(-1.2, -3, -2), **cara(-8, 2, 0, 9, 10, sale=5)}), (0.64, {**nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # El pisotón: se levanta sobre las patas de atrás y cae con todo el peso.
    arriba = lambda k: {"@pie00": (-1, 12 + k, 2), "@pie01": (1, 12 - k, 2)}
    f.gesto("pisoton", [
        (0, quietas), (0.28, {**c(-3.2, 2.4, -3), **quietas, **cara(-10, -6), **rabo(8)}), (0.78, {**c(7.0, 3.6, 25), **arriba(0), **cara(14, 18, 24), **rabo(-22)}, "frena"), (0.92, {**c(7.6, 3.8, 27), **arriba(1.6)}), (1.06, {**c(8.0, 3.6, 28), **arriba(-1.6), **cara(18, 22, 30)}), (1.18, {**c(7.6, 3.2, 27), **arriba(0)}),
        (1.35, {**c(-4.6, -1.6, -6), **quietas, **cara(-20, -14, 4), **rabo(16)}, "golpe"), (1.47, {**c(-2.4, -1.0, -2), **cara(2, 4, 8), **rabo(-8)}, "frena"), (1.62, {**c(-3.0, -0.6, -2), **rabo(4)}), (2.0, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.2)
    # Mete el pico debajo de una piedra y la lanza de un cabezazo.
    f.gesto("lanza", [
        (0, {}), (0.30, {**c(-1.6, -2.0, -4), **cara(-9, -8, 20, sale=3)}), *[(0.42 + 0.14 * i, {**c(-1.8, -2.2 - 0.9 * (-1) ** i, -5), **cara(-11, -9, 24, 7 * (-1) ** i, 5 * (-1) ** i, sale=3.6)}) for i in range(4)],
        (1.02, {**c(-3.6, 2.6, -6), **cara(-16, -16, 30, sale=-1), **rabo(10)}), (1.18, {**c(-4.0, 3.0, -6), **quietas}), (1.35, {**c(1.6, -3.2, 13), **cara(34, 34, 34, sale=5), **rabo(-20), "@pie00": (0, 3, -1), "@pie01": (0, 3, -1)}, "golpe"), (1.50, {**c(0.6, -2.4, 8), **cara(28, 30, 20, sale=4)}, "frena"), (1.9, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.3)
    # Dentro del caparazón: la panza en el suelo, los ojos brillan al fondo del hueco y las patas quedan recogidas debajo del borde.
    def metida(y=-5.5, gx=0.0, gz=0.0, x=0.0, mira=0.0, asoma=0.0, patas=0.52):
        sale = {**c(y, 0, gx, x, gz), "cuello": dict(giro=(0, 0, 0), sitio=(0, -3.0, 11.0 - asoma), talla=0.60), "cabeza": dict(giro=(3, mira, 0), sitio=(0, 0, 0)), "mandibula": (0, 0, 0), "cola": dict(giro=(10, 0, 0), sitio=(0, 0, -9), talla=0.5), "maza": (0, 0, 0)}
        for n in PATAS:
            s, k = (1 if n[1] == "0" else -1), (1 if n[0] == "0" else -1)
            sale |= {f"muslo{n}": dict(giro=(0, 0, 0), sitio=(-s * (2.0 + 12 * (0.60 - patas)), 0.2 + 6 * (0.60 - patas), k * (1.2 + 16 * (0.60 - patas))), talla=patas), f"pierna{n}": (k * 6, 0, s * -10), f"pie{n}": (0, 0, 0)}
        return sale

    fuera = {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) for h in HUESOS if h not in ("raiz", "tronco")}
    asoma = lambda p: {**fuera, **p, "cuello": {**p["cuello"], "talla": 1}}
    f.gesto("esconde", [(0, fuera), (0.10, {**c(1.2, 0, 2), **cara(8, 8, 14)}, "frena"), (0.32, metida(-6.0), "golpe"), (0.40, metida(-4.6, gz=3), "frena"), (0.48, metida()), *[(0.54 + 0.05 * i, metida(gz=1.8 * (-1) ** i, x=0.5 * (-1) ** i)) for i in range(6)], (0.90, metida())],
            marcas={"golpe": 0.9}, planta=False, entra=0.08, ondas=0, mirada=0)
    vuelta = dict(patas=0.40)
    f.gesto("gira", [(0, metida(-5.2, gx=2.5, **vuelta)), (0.1, metida(-4.9, gz=2.5, **vuelta)), (0.2, metida(-5.2, gx=-2.5, **vuelta)), (0.3, metida(-4.9, gz=-2.5, **vuelta)), (0.4, metida(-5.2, gx=2.5, **vuelta))], bucle=True, planta=False, entra=0.1, ondas=0, mirada=0)
    # Ahí metida, mira a los lados y, cada dos segundos, da un bote que hace temblar el suelo.
    f.gesto("escondida", [(0, metida()), (0.22, metida(mira=24, asoma=0.8)), (0.48, metida(mira=26, asoma=0.8)), (0.66, metida(mira=-24, asoma=0.8)), (0.92, metida(mira=-26, asoma=0.8)), (1.06, metida(-6.0)), (1.13, metida(-6.0, gz=1.5)), (1.20, metida(-6.0, gz=-1.5)), (1.36, metida(3.4, gx=6), "frena"), (1.5, metida(-6.1), "golpe"), (1.62, metida(-4.3, gz=2.4), "frena"), (1.74, metida(-5.8)), (2.0, metida())],
            marcas={"golpe": 1.5}, bucle=True, planta=False, entra=0.4, ondas=0, mirada=0)
    f.gesto("sale", [(0, metida()), (0.16, metida(-6.0)), (0.38, asoma({**c(3.0, 0, 3), **cara(14, 12, 28, sale=3)}), "rebota"), (0.54, {**c(-1.6), **cara(-8, -4)}), (0.75, nada)], planta=False, entra=0.05, ondas=0, mirada=0.2)
    # Mareada de tanto girar: se bambolea y la cabeza da vueltas por su cuenta.
    vueltas = []
    for i in range(9):
        a = i * np.pi * 0.5
        vueltas.append((round(0.55 + 0.24 * i, 3), {**c(-2.4, 0, 3.0 * np.cos(a), 2.4 * np.sin(a), 4.0 * np.sin(a)), **cara(4 + 12 * np.cos(a), 6 * np.cos(a), 12, 20 * np.sin(a), 20 * np.sin(a)), **rabo(0, -14 * np.sin(a))}))
    f.gesto("mareo", [(0, metida()), (0.12, metida(-6.0)), (0.38, asoma({**c(-3.2), **cara(-12, -8, 14)}), "golpe"), *vueltas, (2.62, {**c(-1.6), **cara(-10, -8, 4)}), *[(2.68 + 0.06 * i, cara(-4, -4, 6, 18 * (-1) ** i, 22 * (-1) ** i)) for i in range(4)], (3.0, nada)], planta=False, entra=0.08, ondas=0, mirada=0)
    # Alarga el cuello y brama; el monte que lleva encima tiembla.
    f.gesto("ruge", [
        (0, {}), (0.30, {**c(-2.6, 2.0, -3), **cara(-16, -8, 0, sale=-3)}), (0.62, {**c(1.4, -1.0, 7), **cara(24, 16, 36, sale=5), **rabo(-14)}, "frena"),
        *[(0.70 + 0.07 * i, {**c(1.4, -1.0, 7, 0, 1.0 * (-1) ** i), **cara(25, 17, 36 - 5 * (i % 2), 5 * (-1) ** i, 0, sale=5)}) for i in range(12)], (1.60, {**c(-1.8, 0, -1), **cara(-6, -4, 8), **rabo(6)}), (1.95, nada)],
        marcas={"golpe": 0.62}, ondas=0.2, mirada=0.4)
    f.gesto("encaja", [(0, {"ojos": dict(talla=1)}), (0.05, {**c(-1.2, 1.0, 1, 0, 2), **cara(4, 6, 12, 6, sale=-3.5), **rabo(-8), "ojos": dict(talla=0.7)}, "frena"), (0.15, {"ojos": dict(talla=0.7)}), (0.18, {**c(0.3, 0, -0.5, 0, -1), **cara(-2, -2, 2, -2)}), (0.24, {"ojos": dict(talla=1)}), (0.38, nada)], suma=True)
    # Las patas ceden de una en una, el caparazón cae a plomo y la cabeza se queda en el suelo.
    suelto = {n: {f"pierna{n}": (0, 0, (1 if n[1] == "0" else -1) * 62), f"muslo{n}": dict(giro=(0, 0, 0), sitio=(0, 3.5, 0)), f"pie{n}": (0, 0, (1 if n[1] == "0" else -1) * 8)} for n in PATAS}
    f.gesto("muere", [
        (0, {}), (0.12, {**c(0.6, 1.2, 4), **cara(16, 14, 30, -8)}, "frena"), (0.46, {**c(-1.8, 0, -6, 2.2, 7), **cara(-6, 0, 10, 12), "pierna00": (0, 0, 22)}), (0.72, {**c(-1.2, 0, -3, -1.6, -5), **cara(6, 8, 18, -14), "pierna01": (0, 0, -22)}),
        (1.02, {**c(-7.4, 0, -2), **cara(-14, 10, 6), **{k: v for n in PATAS for k, v in suelto[n].items()}, **rabo(6)}, "golpe"), (1.14, {**c(-6.0, 0, 1, 0, 1.5), **cara(8, 12, 16)}, "frena"), (1.28, {**c(-7.3, 0, -1), **cara(-10, 2, 8), **rabo(8)}, "golpe"),
        (1.62, {**c(-7.0, 0, -0.5), **cara(2, 8, 12, 6)}), (2.02, {**c(-7.3, 0, -1), **cara(-26, 20, 16, 10, 14, sale=3)}, "golpe"), (2.06, {"ojos": dict(talla=1)}), (2.16, {"ojos": dict(talla=0.84)}), (2.28, {"ojos": dict(talla=0.95)}), (2.44, {"ojos": dict(talla=0.60)}), (2.5, {**c(-7.5, 0, -1), **cara(-27, 20, 12, 10, 15, sale=3), **rabo(9, 6)})],
        marcas={"golpe": 1.02}, planta=False, entra=0.08, ondas=0, mirada=0)
    return f


