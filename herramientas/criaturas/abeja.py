"""La abeja de la casita de los pomelos: gorda, peluda, con las alas de cristal y las patas colgando."""

import numpy as np

from criaturas.criatura import montar
from criaturas.nube import azar, claro, falda, lamina, mechones, por_fuera, sin_luz, teje, unitarios, vaiven
from criaturas.pelaje import ruido, suave, tono, tonos
from liso import unitario
from molde import Molde

AMARILLA, PARDA, MIEL, CREMA = (255, 204, 44), (74, 44, 35), (246, 158, 40), (255, 240, 184)
#: De la cara al aguijón, de qué color es el pelo de cada franja y dónde acaba.
FRANJAS = ((AMARILLA, -5.2), (CREMA, 0.6), (PARDA, 4.8), (AMARILLA, 9.0), (PARDA, 12.8), (AMARILLA, 99))


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def lana(N, c, t, fuerza=0.34):
    """El color que se tiene que ver, con la luz suave y la sombra cálida. @param t lo claro que es cada punto, de 0 a 1"""
    k = np.clip((claro(unitarios(N * 0.75 + (0, 0.28, -0.16))) - 0.42) / 0.54, 0, 1)
    c = np.asarray(c, float) * (0.76 + 0.32 * k + fuerza * (t - 0.5))[..., None]
    return tono(c, c * (1.02, 0.84, 0.74), 0.6 * (1 - k))


def borde(P, z0, largo, semilla, vueltas=14):
    """Cuánto queda cada punto por detrás de una franja, que acaba en mechones."""
    a, fin = np.arctan2(P[..., 0], P[..., 1]) / (2 * np.pi) * vueltas, 0
    for corre, mide in ((0, 1.0), (0.5, 0.75)):
        k = np.floor(a + corre)
        u = (a + corre - k - 0.5) * 2
        z = azar(k % vueltas, corre, semilla)
        fin = np.maximum(fin, mide * (0.65 + 0.35 * z) * np.clip(1 - np.abs(u + 0.5 * (z - 0.5)), 0, 1) ** 0.75)
    return P[..., 2] - z0 - largo * (fin - 0.55)


def pelo(P, N):
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    t, q = mechones(z + 0.7 * ruido(P, 5, 2, 4), np.arctan2(x, y) * 9.5, 4.0, 3.1, 3, 0.55)
    brillo = 0.42 + 0.30 * suave(0, 0.5, t) + 0.25 * (q - 0.5)
    c, sombra, filo = np.broadcast_to(np.array(FRANJAS[-1][0], float), P.shape), 0.0, 0.0
    for i, (color, z0) in reversed(list(enumerate(FRANJAS[:-1]))):
        s = borde(P, z0, 3.0 if i < 3 else 2.2, i + 1)
        delante = s < 0
        c = np.where(delante[..., None], np.array(color, float), c)
        sombra = np.where(delante, 0.0, np.maximum(sombra, suave(1.5, 0.2, s)))
        filo = np.where(delante, suave(-2.4, 0.0, s), filo)
    cara = suave(-7.2, -8.6, z)
    c = tono(c, MIEL, 0.75 * suave(0.1, 0.8, -N[..., 1]) * (c[..., 0] > 200))
    c = tono(c, CREMA, 0.6 * cara * suave(6.0, 1.5, np.abs(x)) * suave(5.5, 1.5, np.abs(y + 2.2)))
    c = lana(N, c, (brillo + 0.3 * filo) * (1 - cara) + 0.62 * cara, np.where(c[..., 0] < 120, 0.9, 0.34))  # en lo oscuro, el pelo se nota menos
    c = tono(c, c * (0.74, 0.52, 0.36), 0.8 * sombra)
    moflete = np.exp(-(((np.abs(x) - 7.0) / 1.8) ** 2 + ((y + 3.3) / 1.4) ** 2)) * (z < -8)
    return sin_luz(tono(c, (255, 128, 96), 0.85 * moflete), N)


def pata(P, N):
    return tonos(P[..., 1], (-15, (98, 62, 48)), (-11, (70, 43, 35)), (-8, (54, 33, 28)))


def polen(P, N):
    bola = suave(-8.6, -9.4, P[..., 1]) * suave(-13.8, -13.0, P[..., 1])
    c = lana(N, np.broadcast_to(np.array((255, 176, 44), float), P.shape), 0.1 + 0.9 * ruido(P, 0.8, 2, 4), 0.5)
    return tono(pata(P, N), sin_luz(c, N), bola)


PALETA = {
    "pelo": dict(c=(1, 1, 1), pinta=pelo, hondo=0.35, filo=0.06),
    "pata": dict(c=(1, 1, 1), pinta=pata, brillo=0.25, filo=0.2),
    "polen": dict(c=(1, 1, 1), pinta=polen, filo=0.2),
    "aguijon": dict(c=(78, 48, 38), brillo=0.5, filo=0.3),
}

HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 0, 0)),
    "antenas": ("cuerpo", (0, 8.4, -9.6)),
    "patas": ("cuerpo", (0, -7.6, 0.6)),
    "ala0": ("cuerpo", (3.4, 9.2, -1.0)),
    "ala1": ("cuerpo", (-3.4, 9.2, -1.0)),
}


# --- Lo que va pintado a mano -------------------------------------------------------------------------------------------------
def ojo(m, s):
    """Un ojo grande, negro y brillante, más alto que ancho: cuatro caras abombadas, pegadas a la cabeza."""
    n = unitario((s * 0.53, 0.11, -0.84))
    c = por_fuera(m, (0, 0.2, -6.4), (s * 4.9, 1.2, -7.46), 1.2, {"cuerpo"})
    u = unitario(np.cross(n, (0, -1, 0)))  # a la derecha de quien lo mira
    v = np.cross(u, n) * np.sign(np.cross(u, n)[1])
    punto = lambda i, j: c + u * i * 2.6 + v * j * 3.5 - n * (1.05 * abs(i) + 1.25 * abs(j))

    def pinta(P, _):
        x, y = (P - c) @ u, (P - c) @ v
        q = tonos(y, (-3.3, (206, 112, 50)), (-2.1, (122, 64, 48)), (-0.8, (46, 28, 38)), (0.8, (26, 18, 32)))
        q = tono(q, (28, 18, 30), suave(0.80, 0.90, np.hypot(x / 2.5, y / 3.4)))
        q = tono(q, (255, 255, 255), suave(1.1, 0.9, np.hypot((x + 0.75) / 1.0, (y - 1.35) / 1.25)))
        return tono(q, (255, 244, 220), suave(1.1, 0.8, np.hypot((x - 0.95) / 0.6, (y + 1.2) / 0.62)))

    for i in (-1, 1):
        for j in (-1, 1):
            lamina(m, [c, punto(i, 0), punto(i, j), punto(0, j)], pinta, n, 3.4, recorta=lambda P: np.hypot((P - c) @ u / 2.5, (P - c) @ v / 3.4) < 1)


def boca(m):
    """La sonrisa, con la lengua asomando."""
    z = -15.35

    def sitio(P):
        x, y = P[..., 0], P[..., 1] + 2.6
        return x, y, y - 0.16 * x ** 2 + 0.5, np.hypot(x / 2.2, (y - 0.3) / 2.1)

    def pinta(P, _):
        x, y, _, r = sitio(P)
        c = tono(np.broadcast_to(np.array((112, 40, 44), float), P.shape), (244, 124, 124), suave(1.05, 0.9, np.hypot(x / 1.5, (y + 1.9) / 1.0)))
        return tono(c, (70, 30, 30), suave(0.80, 0.92, r))

    e = [(x, y, z) for x, y in ((-2.8, -5.2), (2.8, -5.2), (2.8, -1.8), (-2.8, -1.8))]
    lamina(m, e, pinta, (0, 0, -1), 5, recorta=lambda P: (sitio(P)[2] < 0) & (sitio(P)[3] < 1))


def cristal(m, s):
    """Un ala de cristal, con sus nervios y el canto más claro: la grande y, detrás, la pequeña."""
    nace = np.array((s * 3.4, 9.2, -1.0))
    for largo, ancho, sube, atras, cabeceo in ((20.5, 5.0, 34, -4, 32), (13.5, 3.7, 22, 34, 22)):
        a, b = np.radians(sube), np.radians(atras)
        va = np.array((s * np.cos(a) * np.cos(b), np.sin(a), np.cos(a) * np.sin(b)))
        hondo = unitario(np.cross(va, np.cross((0, np.sin(np.radians(-cabeceo)), np.cos(np.radians(cabeceo))), va)))  # del borde de delante al de detrás

        def sitio(P):
            h, w = (P - nace) @ va / largo, (P - nace) @ hondo / ancho
            return h, w, np.sqrt(np.clip(1 - (2 * np.clip(h, 0, 1) ** 0.72 - 1) ** 2, 0, 1)) * (0.86 + 0.14 * h)

        def pinta(P, _):
            h, w, tope = sitio(P)
            canto = suave(0.24, 0.10, np.minimum((tope - np.abs(w)) * ancho / 5, (1 - h) * 2.5))
            nervio = np.zeros(h.shape)
            for k in (-0.55, -0.1, 0.4):
                nervio = np.maximum(nervio, suave(0.10, 0.05, np.abs(w - k * np.sqrt(np.clip(h, 0, 1)) * 1.15)) * suave(0.95, 0.7, h))
            nervio = np.maximum(nervio, suave(0.030, 0.016, np.abs(h - 0.62 - 0.10 * w)) * (np.abs(w) < tope))
            reflejo = suave(0.16, 0.05, np.abs(w + 0.30 - 0.5 * (h - 0.5))) * suave(0.25, 0.4, h) * suave(0.95, 0.75, h)
            c = tono(tonos(h, (0.0, (206, 226, 246)), (0.6, (226, 236, 248)), (1.0, (240, 246, 255))), (255, 255, 255), np.maximum(canto, reflejo))
            c = tono(c, (168, 190, 222), nervio * 0.8 * (1 - canto))
            alfa = 128 + 50 * nervio + 84 * canto + 60 * reflejo * (1 - canto)
            return np.concatenate((c, np.clip(alfa, 0, 235)[..., None]), -1)

        e = [nace + va * largo * h + hondo * ancho * w for h, w in ((0, -1), (1, -1), (1, 1), (0, 1))]
        n = unitario(np.cross(va, hondo))
        for d in (1, -1):
            lamina(m, [x + n * d * 0.05 for x in e], pinta, n * d, 1.95, recorta=lambda P, sitio=sitio: (lambda h, w, tope: (np.abs(w) < tope) & (h > 0) & (h < 1))(*sitio(P)))


def flor(m):
    """Una flor de azahar junto a la antena: la de los pomelos de la casita."""
    n, c = unitario((-0.50, 0.72, -0.48)), por_fuera(m, (0, 0, -6), (-0.52, 0.74, -0.46), 0.7, {"cuerpo"})
    u = unitario(np.cross(n, (0, 0, 1)))
    v = np.cross(n, u)

    def sitio(P):
        x, y = (P - c) @ u, (P - c) @ v
        return np.hypot(x, y), np.abs(((np.arctan2(y, x) / (2 * np.pi) * 5) % 1) - 0.5) * 2

    def pinta(P, _):
        r, k = sitio(P)
        q = tonos(r, (0.8, (255, 214, 220)), (1.8, (255, 250, 246)), (3.0, (255, 255, 255)))
        q = tono(q, (232, 206, 214), suave(0.78, 0.98, k) * suave(0.6, 1.2, r))
        return tono(q, (255, 190, 46), suave(1.05, 0.85, r))

    lamina(m, [c + u * a + v * b for a, b in ((-3.2, -3.2), (3.2, -3.2), (3.2, 3.2), (-3.2, 3.2))], pinta, n, 3.2, recorta=lambda P: sitio(P)[0] < 3.1 * (1 - 0.42 * sitio(P)[1] ** 2.5))


def gorguera(m, z0, z1, alto, color, semilla, mechon=4.8):
    """Una vuelta de pelo largo por encima del lomo, que acaba en mechones sobre la franja siguiente."""
    vuelta = np.arange(12) * np.pi / 6
    fila = lambda z, sale: [por_fuera(m, (0, 0.1, z), (np.sin(a), np.cos(a), 0), sale, {"cuerpo"}) for a in vuelta]
    falda(m, fila(z0, 0.12), fila(z1, alto), mechon, 0.36, True, semilla, (0.50, 1.0), tinta=lambda g, k: lana(g, color, k))


def esculpir(px=1.9):
    m = Molde(PALETA, px)
    eje = {h: e for h, (_, e) in HUESOS.items()}
    # --- El cuerpo: la cabeza, grande, y el culo, redondo
    m.pon(m.bola((0, 0.2, -6.4), (9.6, 9.0, 8.8)), "pelo", 0, "cuerpo")
    m.pon(m.bola((0, 0.2, 4.0), (10.6, 10.2, 10.8)), "pelo", 2.5, "cuerpo")
    m.pon(m.bola((0, -0.2, 10.0), (7.6, 7.2, 5.8)), "pelo", 3, "cuerpo")
    # --- Las mallas
    m.pieza("cuerpo", eje["cuerpo"])
    m.funda("cuerpo", [(0, 0.1, -15.2), (0, 0.1, 0), (0, -0.1, 15.8)], 12, (0.035, 0.15, 0.33, 0.60, 0.83, 0.96), puntas="ab")
    for s in (1, -1):
        ojo(m, s)
    boca(m)
    gorguera(m, -4.4, 2.0, 2.1, CREMA, 5)
    gorguera(m, 5.4, 10.4, 1.5, AMARILLA, 3)
    flor(m)
    m.pon(m.tubo([(0, -0.3, 14.0), (0, -0.1, 17.6)], (2.0, 0.7)), "aguijon", 0, "aguijon")
    m.funda("aguijon", [(0, -0.3, 14.0), (0, -0.1, 18.3)], 5, (0, 0.92), puntas="b")
    m.pieza("antenas", eje["antenas"])
    for s in (1, -1):
        m.cuerno([(s * 2.5, 7.2, -9.8), (s * 3.5, 12.2, -12.6), (s * 5.4, 14.0, -18.6)], (0.50, 0.40, 0.36), "pata", 3, 3, parte=f"antena{s}", puntas="", px=2.6)
        m.pon(m.bola((s * 5.6, 13.9, -20.0), 2.0), "pata", 0, f"bola{s}")
        m.funda(f"bola{s}", [(s * 5.0, 14.1, -18.1), (s * 6.2, 13.7, -21.9)], 5, (0, 0.5, 0.92), puntas="b", px=2.6)
    m.pieza("patas", eje["patas"])
    for s in (1, -1):
        for k, (base, rodilla, pie) in enumerate((((3.4, -6.6, -5.4), (5.0, -10.2, -7.4), (4.2, -12.8, -6.4)), ((4.4, -6.6, 0.4), (7.2, -10.6, 0.2), (6.6, -13.6, 1.2)), ((4.0, -6.6, 5.4), (6.0, -11.0, 7.0), (5.0, -14.6, 9.0)))):
            q = [np.array(p) * (s, 1, 1) for p in (base, rodilla, pie)]
            m.pon(m.tubo(q, (0.6, 0.65, 0.85) if k < 2 else (0.8, 2.2, 0.8)), "pata" if k < 2 else "polen", 0, f"pata{s}{k}")
            m.funda(f"pata{s}{k}", [q[0], q[1], q[2] + unitario(q[2] - q[1])], 3 if k < 2 else 4, (0, 0.5, 0.93) if k < 2 else (0, 0.38, 0.66, 0.94), puntas="b", desde=90)
    for k, s in ((0, 1), (1, -1)):
        m.pieza(f"ala{k}", eje[f"ala{k}"])
        cristal(m, s)
    return m


def figura(molde):
    f = montar("abeja", 2.05, 3.0, 3.0, HUESOS, molde)
    # Las alas, a diez golpes por segundo: más deprisa, a sesenta fotogramas, ya no se leen.
    for k, s in ((0, 1), (1, -1)):
        f.onda(f"ala{k}", "gz", 30 * s, 10).onda(f"ala{k}", "gy", 9 * s, 10, 0.25)
    # Se tumba hacia dentro en las curvas; lo que cuelga se queda atrás.
    f.muelle("cuerpo", "gz", 45, 6, giro=45, lado=-3, tope=20).muelle("cuerpo", "gx", 50, 6, sube=2.5, tope=14)
    f.muelle("patas", "gz", 40, 4, giro=-15, lado=3, tope=16).muelle("patas", "gx", 50, 4, sube=-3, tope=14).muelle("antenas", "gx", 90, 6, sube=-2, tope=12)
    cuerpo = lambda x=0, y=0, z=0, g=(0, 0, 0): {"cuerpo": dict(sitio=(x, y, z), giro=g)}

    # Se queda en el sitio, sube y baja y, de pronto, se vuelve a mirar a otro lado.
    sube = lambda t: 1.9 * np.sin(2 * np.pi * t / 2)
    vira = [(0, 0, 0), (0.9, 0, 0), (1.12, 20, -9), (1.5, 17, 2), (2.35, 17, 2), (2.57, -14, 11), (2.95, -11, -2), (3.5, -4, -1), (4.0, 0, 0)]
    f.marcha("reposo", 4.0, rumbo="quieto", claves=teje([
        *[(t, {"raiz": dict(sitio=(0, sube(t), 0))}) for t in np.linspace(0, 4, 17)],
        *[(t, cuerpo(0.06 * y, 0, 0, (3, y, z))) for t, y, z in vira],
        *vaiven("patas", (-8, 0, -3), (9, 0, 3), 4.0, 2.0, 0.45), *vaiven("antenas", (7, 0, 2), (-8, 0, -2), 4.0, 2.0, 0.30)], 4.0))

    # Vuela inclinada, con las patas y las antenas hacia atrás, meciéndose un poco.
    f.marcha("vuelo", 23, 3.7, claves=teje([
        *[(t, cuerpo(0, 1.1 * np.sin(2 * np.pi * t), 0, (-13 + 2 * np.cos(2 * np.pi * t), 0, 0))) for t in np.linspace(0, 1, 9)],
        *vaiven("patas", (-19, 0, 2), (-10, 0, -2), 1.0, 1.0, 0.2), *vaiven("antenas", (20, 0, 0), (11, 0, 0), 1.0, 1.0, 0.15)]))

    # Saluda: toma impulso, da una voltereta hacia atrás y menea el culo.
    vuelta = [(0.30 + 0.62 * k / 8, k / 8) for k in range(9)]
    f.gesto("saluda", teje([
        (0, {**cuerpo(), "patas": (0, 0, 0), "antenas": (0, 0, 0)}), (0.26, {**cuerpo(0, -3.2, 1.5, (-15, 0, 0)), "patas": (14, 0, 0), "antenas": (-16, 0, 0)}, "frena"),
        *[(t, {"raiz": dict(giro=(360 * k, 0, 0), sitio=(0, 7 * np.sin(np.pi * k), 5 * np.sin(2 * np.pi * k)))}, "lineal") for t, k in vuelta],
        (0.44, {**cuerpo(0, 0, 0, (8, 0, 0)), "patas": (-22, 0, 0), "antenas": (22, 0, 0)}), (0.80, {"patas": (-16, 0, 0), "antenas": (20, 0, 0)}),
        (0.98, {**cuerpo(0, 1.6, 0, (10, 0, 0)), "patas": (18, 0, 0), "antenas": (-18, 0, 0)}),
        *[(1.10 + 0.07 * k, cuerpo(0, 0.4, 0, (6, 15 * (-1) ** k * (1 - k / 9), 7 * (-1) ** k * (1 - k / 9)))) for k in range(8)],
        (1.20, {"patas": (-8, 0, 0), "antenas": (10, 0, 0)}), (1.40, {"patas": (5, 0, 0), "antenas": (-6, 0, 0)}), (1.75, {**cuerpo(), "patas": (0, 0, 0), "antenas": (0, 0, 0)})]), marcas={"meneo": 1.10}, entra=0.12, mirada=0)
    return f
