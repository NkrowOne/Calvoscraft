"""Los cuatro caballos del tiovivo de Gus: de madera tallada y pintada, con la silla, la manta y los arreos de feria. Dan la vuelta al galope, se encabritan al subir y agachan la cabeza al bajar."""
import math

import numpy as np

from animador import _numeros
from criaturas.criatura import junta, montar
from criaturas.pelaje import celdas, hebras, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, estampa, redondo
from liso import unitario

#: Lo alta que va la silla sobre el centro de la escultura. Su origen es ella: ahí se sienta quien lo monta.
SILLA = 2
LADOS = ((0, 1), (1, -1))
_en = lambda x, y, z: (x, y - SILLA, z)
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 0, 0)),
    "cuello": ("cuerpo", _en(0, 0.7, -1.8)),
    "cabeza": ("cuello", _en(0, 3.7, -3.0)),
    **{h: v for k, s in LADOS for h, v in {f"mano{k}a": ("cuerpo", _en(s * 0.8, -0.8, -1.9)), f"mano{k}b": (f"mano{k}a", _en(s * 0.8, -1.6, -3.6)),
                                           f"pie{k}a": ("cuerpo", _en(s * 0.8, -0.8, 1.9)), f"pie{k}b": (f"pie{k}a", _en(s * 0.8, -2.4, 2.6))}.items()},
    "cola0": ("cuerpo", _en(0, 0.6, 2.5)),
    "cola1": ("cola0", _en(0, 0.8, 4.2)),
}
#: El pelo, lo claro o lo oscuro de sus manchas, la crin, la manta y su adorno.
COLORES = (
    dict(pelo=(246, 243, 238), mancha=(206, 208, 220), crin=(56, 118, 214), manta=(40, 88, 178), pluma=(104, 178, 250)),
    dict(pelo=(62, 58, 78), mancha=(88, 84, 110), crin=(232, 76, 42), manta=(190, 38, 40), pluma=(255, 168, 62)),
    dict(pelo=(160, 98, 58), mancha=(192, 130, 84), crin=(40, 138, 96), manta=(28, 108, 80), pluma=(140, 214, 120)),
    dict(pelo=(250, 240, 236), mancha=(240, 206, 214), crin=(236, 110, 164), manta=(206, 66, 130), pluma=(255, 188, 216)),
)
ORO, MARFIL = (246, 192, 70), (255, 246, 222)


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
def paleta(cual):
    q = COLORES[cual]
    mezcla = lambda c, k, r, P, s: np.array(c, float) * (1 - k + 2 * k * ruido(P, r, 2, s))[..., None]
    oro = lambda P: mezcla(ORO, 0.10, 0.8, P, 71)

    def pelo(P, N):
        """Madera lacada, con rodales en la grupa y las pezuñas aparte."""
        a, b, _ = celdas(P, 0.85, 72)
        c = mezcla(q["pelo"], 0.05, 1.2, P, 73)
        return tono(c, q["mancha"], suave(0.02, 0.22, b - a) * suave(0.2, 1.6, P[..., 2]) * suave(-3.6, -2.2, P[..., 1]) * 0.85)

    def casco(P, N):
        """De oro, con la herradura alrededor de la planta."""
        delante = (P[..., 2] < 0)[..., None]
        planta = suave(0.80, 0.92, (N * np.where(delante, unitario((0, -0.70, 0.20)), unitario((0, -0.42, 0.71)))).sum(-1))
        dentro = np.linalg.norm(np.abs(P * (1, 0, 0)) + P * (0, 1, 1) - np.where(delante, _en(0.8, -3.42, -3.08), _en(0.8, -3.42, 4.38)), axis=-1)
        return tono(oro(P), (104, 62, 30), planta * suave(0.44, 0.36, dentro))

    def cuerpo(P, N):
        """Con la cincha y el petral de oro."""
        x, y, z = P.T
        c = pelo(P, N)
        c = tono(c, oro(P), suave(0.26, 0.18, np.abs(z - 0.2)))
        petral = np.abs(y + 1.35 - 0.22 * (z + 3)) + 9 * (z > -0.9)
        return tono(tono(c, q["manta"], suave(0.34, 0.26, petral)), oro(P), suave(0.16, 0.08, petral))

    def cabeza(P, N):
        """Con el morro más claro y la cabezada de oro."""
        x, y, z = P.T
        largo = -(z + 3.0) * 0.90 - (y - 1.9) * 0.42
        c = tono(pelo(P, N), np.array(q["pelo"]) * 0.5 + np.array((236, 196, 186)) * 0.5, suave(1.9, 2.3, largo) * 0.7)
        c = tono(c, oro(P), suave(0.15, 0.08, np.abs(largo - 1.45)))
        c = tono(c, oro(P), suave(0.14, 0.07, np.abs(largo + 0.10)) * (N[..., 2] > -0.7))
        alto = (y - 0.72) * 0.90 - (z + 5.35) * 0.42
        c = tono(c, (122, 74, 76), suave(0.07, 0.03, np.abs(alto + 0.20 - 0.12 * np.abs(x))) * suave(1.80, 1.86, largo))
        return tono(c, (70, 44, 48), suave(0.17, 0.11, np.hypot(np.abs(x) - 0.34, largo - 2.35)) * (alto > 0))

    def crin(P, N):
        c = tonos(hebras(P, (0, -1, 0.5), 0.28, 1.6, 74), (0.1, np.array(q["crin"]) * 0.72), (0.5, q["crin"]), (0.9, np.minimum(np.array(q["crin"]) * 1.12 + 26, 255)))
        return c

    def manta(P, N):
        """La manta, ribeteada de oro y con un rombo a cada lado."""
        x, y, z = P.T
        z, y = z - 0.25, y + 1.75
        borde = np.maximum(np.abs(z) - 1.72, -0.72 - y)
        rombo = np.abs(z) * 0.9 + np.abs(y - 0.18) * 1.25
        c = tono(mezcla(q["manta"], 0.08, 0.9, P, 75), oro(P), suave(-0.34, -0.26, borde))
        c = tono(c, MARFIL, suave(0.50, 0.42, rombo))
        return tono(c, oro(P), np.maximum(suave(0.24, 0.16, rombo), suave(0.10, 0.04, np.abs(rombo - 0.56))))

    liso = lambda c, **k: dict(c=(1, 1, 1), pinta=lambda P, N: mezcla(c, 0.07, 0.9, P, 76), **{**dict(brillo=0.3, filo=0.2, parejo=0.4), **k})
    laca = dict(c=(1, 1, 1), brillo=0.34, filo=0.16, parejo=0.4)
    return {
        "pelo": dict(laca, pinta=pelo), "cuerpo": dict(laca, pinta=cuerpo), "cabeza": dict(laca, pinta=cabeza), "crin": dict(laca, pinta=crin, filo=0.3), "manta": dict(laca, pinta=manta, brillo=0.12),
        "cuero": liso((122, 66, 40)), "oro": dict(laca, pinta=lambda P, N: oro(P), filo=0.35), "casco": dict(laca, pinta=casco, filo=0.35), "pluma": liso(q["pluma"], filo=0.35), "oreja": liso(q["pelo"]),
    }


def ojo(s):
    """Castaño, con el brillo y las pestañas. @param s su lado"""
    def pinta(a, b):
        a = a * s
        r = np.hypot(a / 0.40, b / 0.48)
        c = tono(np.ones((*a.shape, 3)) * (30, 20, 24), (150, 88, 48), suave(0.10, 0.85, -b / 0.48) * suave(1.05, 0.7, r))
        c = tono(c, (255, 255, 255), suave(0.15, 0.11, np.hypot(a - 0.12, b - 0.18)))
        pestana = (np.abs(b - 0.46 + 0.55 * a * a - 0.42 * np.maximum(-a - 0.2, 0)) < 0.05) & (np.abs(a + 0.08) < 0.44)
        return np.where(pestana[..., None], (26, 18, 22), c), (r < 1) | pestana
    return pinta


# --- Esculpir ------------------------------------------------------------------------------------------------------------------------
def tramo(e, a, b, radios, material, n=6, ancho=1.0):
    """Un trozo torneado, con aristas. @param radios (parte de 0 a 1, radio)… @param ancho cuánto de ancho es por cada uno de fondo"""
    a, b = np.array(_en(*a), float), np.array(_en(*b), float)
    d, largo = unitario(b - a), np.linalg.norm(b - a)
    w = np.cross(unitario(np.cross(d, (1.0, 0, 0))), d)
    e.pisos(a, np.stack((np.cross(d, w), d, w), 1), redondo(1, n, 180 / n) * (1, ancho), [(t * largo, 0, r, 0) for t, r in radios], material)


def mecha(e, p, hacia, largo, ancho, material, dobla=0.0, grueso=0.3, arriba=(0, 0, 1)):
    """Un mechón tallado, que acaba en punta. @param dobla lo que se riza"""
    e.pua(_en(*p), hacia, [(-ancho, 0), (0, -grueso), (ancho, 0), (0, grueso)], largo, material, (0, dobla), arriba=arriba, pisos=((0.0, 0.8), (0.42, 1.0), (1.0, 0.06)), hondo=0.25)


def esculpir(cual=0, basta=False):
    """@param basta con menos caras, para el tiovivo que se lleva en la mano"""
    m, px, color = Redondas({}), 3.0 if basta else 5.0, paleta(cual)
    pon = lambda h, e, encima=None: m.pon(h, e, color, HUESOS[h][1], encima)
    caja = lambda a, b: Redonda((_en(*a), _en(*b)), 0.16, px, basta)
    e = caja((-2.6, -2.6, -4.4), (2.6, 3.6, 4.4))
    c = e.unir(e.cojin(_en(0, -0.02, 0.1), (1.40, 1.48, 2.9), 2.3), e.cojin(_en(0, 0.28, -1.75), (1.30, 1.55, 1.45), 2.2), 0.7)
    e.forma(e.unir(c, e.cojin(_en(0, 0.28, 1.85), (1.45, 1.50, 1.45), 2.2), 0.7), "cuerpo", 90)
    e.forma(np.maximum(e.cojin(_en(0, 0.12, 0.25), (1.66, 1.62, 1.85), 3.2), _en(0, -0.62, 0)[1] - e.p[..., 1]), "manta", 44)
    e.forma(e.cojin(_en(0, 1.78, 0.25), (0.98, 0.34, 1.25), 2.5), "cuero", 24)
    e.forma(e.cojin(_en(0, 2.10, -0.95), (0.50, 0.46, 0.30), 2.4), "oro", 14)
    e.forma(e.cojin(_en(0, 2.12, 1.42), (0.86, 0.52, 0.28), 2.4), "cuero", 16)

    def roseta(l):
        """En el petral."""
        def flor(a, b):
            r, t = np.hypot(a, b), np.arctan2(b, a)
            c = tono(np.ones((*a.shape, 3)) * color["pluma"]["pinta"](np.zeros((1, 3)), None)[0], MARFIL, suave(0.1, 0.5, np.abs(np.cos(t * 3))) * 0.6)
            return tono(c, ORO, suave(0.24, 0.18, r)), r < 0.62 + 0.10 * np.cos(t * 6)
        estampa(l, _en(0, 0.02, -3.28), (0, 0.05, -1), (1.5, 1.5), flor, 9)

    pon("cuerpo", e, roseta)
    e = caja((-1.9, -0.8, -5.0), (1.9, 6.2, 0.4))
    cuello = e.unir(e.hueso(_en(0, 0.5, -1.85), _en(0, 3.55, -3.05), 1.28, 0.80), e.hueso(_en(0, 1.0, -1.3), _en(0, 4.1, -2.75), 0.62, 0.46), 0.5)
    e.forma(cuello, "cuerpo", 48)
    for k, (y, z, h) in enumerate(((4.5, -2.60, 1.7), (3.75, -2.10, 1.9), (2.95, -1.65, 1.6))):  # la crin, al viento
        mecha(e, (0.12 * (-1) ** k, y, z), (0.16 * (-1) ** k, -0.40 + 0.10 * k, 1.0), h, 0.62, "crin", 0.35, 0.34, (0, 1, 0))
    for s in (-1, 1):  # las riendas
        for a, b in (((s * 0.66, 2.75, -4.55), (s * 1.10, 2.15, -3.05)), ((s * 1.10, 2.15, -3.05), (s * 1.22, 1.95, -1.35))):
            tramo(e, a, b, ((0, 0.13), (1, 0.13)), "oro", 4)
    pon("cuello", e)
    e = caja((-1.8, 1.4, -6.6), (1.8, 7.4, -1.2))
    c = e.unir(e.hueso(_en(0, 3.80, -3.15), _en(0, 2.85, -5.15), 0.90, 0.58), e.bola(_en(0, 3.45, -3.25), (0.82, 0.95, 0.95)), 0.4)
    e.forma(e.unir(c, e.cojin(_en(0, 2.72, -5.35), (0.60, 0.55, 0.50), 2.5), 0.3), "cabeza", 64)
    for s in (-1, 1):
        e.pua(_en(s * 0.48, 4.45, -2.85), (s * 0.20, 1, 0.12), [(-0.30, 0), (0, -0.20), (0.30, 0), (0, 0.20)], 1.15, "oreja", arriba=(0, 0, 1), pisos=((0.0, 0.8), (0.4, 1.0), (1.0, 0.08)), hondo=0.3)
    mecha(e, (0, 4.45, -3.25), (0, 0.12, -1), 1.5, 0.46, "crin", -0.55, 0.26, (0, 1, 0))
    for h, ancho, x in ((2.5, 0.52, 0.0), (1.8, 0.40, 0.26), (1.8, 0.40, -0.26)):  # el penacho
        mecha(e, (x * 0.4, 4.6, -2.75), (x, 1, 0.20), h, ancho, "pluma", 0.55, 0.22)

    def cara(l):
        for s in (-1, 1):
            estampa(l, _en(s * 0.90, 3.72, -3.82), (s * 0.93, 0.10, -0.34), (1.2, 1.2), ojo(s), 15)

    pon("cabeza", e, cara)
    e = caja((-0.5, -5, -5), (2.2, 0.6, -0.4))
    tramo(e, (0.8, -0.55, -1.75), (0.8, -1.6, -3.6), ((0, 0.78), (0.35, 0.74), (0.85, 0.46), (1, 0.50)), "pelo")
    pon("mano0a", e)
    e = caja((-0.5, -5, -5), (2.2, 0.2, -1.6))
    tramo(e, (0.8, -1.45, -3.66), (0.8, -2.85, -3.24), ((0, 0.28), (0.22, 0.49), (0.60, 0.34), (1, 0.44)), "pelo")
    tramo(e, (0.8, -2.72, -3.28), (0.8, -3.42, -3.08), ((0, 0.44), (0.25, 0.50), (1, 0.62)), "casco")
    pon("mano0b", e)
    e = caja((-0.5, -5, 0.2), (2.4, 0.8, 4.2))
    tramo(e, (0.8, -0.45, 1.75), (0.8, -2.4, 2.6), ((0, 0.95), (0.35, 0.86), (0.85, 0.48), (1, 0.50)), "pelo")
    pon("pie0a", e)
    e = caja((-0.5, -5.2, 1.2), (2.2, -0.8, 6))
    tramo(e, (0.8, -2.3, 2.43), (0.8, -3.08, 3.80), ((0, 0.28), (0.22, 0.49), (0.60, 0.34), (1, 0.44)), "pelo")
    tramo(e, (0.8, -3.0, 3.67), (0.8, -3.42, 4.38), ((0, 0.44), (0.25, 0.50), (1, 0.62)), "casco")
    pon("pie0b", e)
    for h in ("manoZa", "manoZb", "pieZa", "pieZb"):
        m.espeja(h.replace("Z", "1"), h.replace("Z", "0"), HUESOS[h.replace("Z", "1")][1])
    e = caja((-2, -1.6, 1.0), (2, 3, 6.4))
    tramo(e, (0, 0.55, 2.55), (0, 0.85, 4.25), ((0, 0.42), (0.20, 0.50), (0.28, 0.40), (1, 0.74)), "crin")
    tramo(e, (0, 0.60, 2.90), (0, 0.66, 3.20), ((0, 0.50), (0.2, 0.60), (1, 0.60)), "oro")
    pon("cola0", e)
    e = caja((-2.2, -4.2, 2.6), (2.2, 2.6, 7.4))
    tramo(e, (0, 0.95, 3.95), (0, -0.55, 4.95), ((0, 0.52), (0.25, 0.80), (1, 0.62)), "crin")
    for x, d, h in ((0, 0.10, 2.3), (0.34, 0.45, 1.9), (-0.34, 0.45, 1.9)):
        mecha(e, (x, -0.1, 4.75), (x * 0.7, -1, d), h, 0.56, "crin", 0.5, 0.42)
    pon("cola1", e)
    return m


# --- Moverlos --------------------------------------------------------------------------------------------------------------------
#: Una pata a lo largo de su tranco, de 0 a 1, desde que pisa: los grados de la cadera y de la rodilla. En la escultura, las de delante van recogidas y las de atrás, estiradas.
MANO = [(0, (-28, 72)), (0.18, (-62, 80)), (0.36, (-96, 78)), (0.50, (-78, 10)), (0.66, (-25, -8)), (0.80, (2, 4)), (0.91, (-8, 48)), (1, (-28, 72))]
PIE = [(0, (76, 0)), (0.18, (40, 2)), (0.36, (-6, 18)), (0.46, (-16, 12)), (0.60, (6, -40)), (0.76, (52, -58)), (0.90, (80, -26)), (1, (76, 0))]
#: En qué parte del galope pisa cada una: primero las de atrás y después las de delante, y de cada pareja, una tras otra.
PISAN = {"pie0": 0.0, "pie1": 0.10, "mano0": 0.44, "mano1": 0.55}


def figura(molde, cual=0):
    f = montar(f"caballo{cual}", 2.4, 0.6, 0.9, HUESOS, molde)
    c, s = (lambda u, tarde=0.0: math.cos(2 * math.pi * (u - tarde))), (lambda u, tarde=0.0: math.sin(2 * math.pi * (u - tarde)))
    patas = {h: [(*q, "suave") for q in (MANO if h[0] == "m" else PIE)] for h in PISAN}
    veces = [k / 20 for k in range(21)]
    f.marcha("reposo", 4.0, rumbo="quieto", claves=[(u, {"cuello": (1.5 * s(u), 0, 0), "cabeza": (-2.5 * s(u, 0.1), 0, 0)}) for u in veces[::5]])
    f.marcha("galope", 12, 1.07, claves=[(u, {
        "cuerpo": (4.5 * c(u, 0.02), 0, 0), "cuello": (-7 * c(u, 0.10), 0, 0), "cabeza": (5 * c(u, 0.20), 0, 0),
        "cola0": (-16 + 9 * c(u, 0.15), 0, 0), "cola1": (-8 + 15 * c(u, 0.32), 0, 0),
        **{f"{h}{n}": (_numeros(l, (u - PISAN[h]) % 1, True)[k], 0, 0) for h, l in patas.items() for k, n in enumerate("ab")},
    }) for u in veces])
    # Lo que sube y baja por la barra: al subir levanta el pecho, y el cuello llega un poco más tarde.
    f.muelle("cuerpo", "gx", 60, 11, sube=22, tope=11).muelle("cuello", "gx", 30, 7, sube=16, tope=10).muelle("cabeza", "gx", 24, 6, sube=-14, tope=9)
    f.muelle("cola0", "gx", 26, 6, sube=-26, tope=14).muelle("cola1", "gx", 18, 5, sube=-34, tope=18)
    f.onda("cola0", "gy", 9, 0.43).onda("cola1", "gy", 13, 0.43, -0.12).onda("cabeza", "gz", 2.5, 0.27).onda("cuello", "gy", 2.5, 0.19)
    # Cuando alguien lo monta: baja la cabeza, se encabrita y la sacude.
    f.gesto("relincha", junta(
        [(0, {h: (0, 0, 0) for h in ("cuerpo", "cuello", "cabeza", "cola0")}), (0.22, {"cuerpo": (-4, 0, 0), "cuello": (-15, 0, 0), "cabeza": (-12, 0, 0), "cola0": (8, 0, 0)}, "frena"),
         (0.50, {"cuerpo": (14, 0, 0), "cuello": (17, 0, 0), "cabeza": (20, 0, 0), "cola0": (-22, 0, 0)}, "golpe")],
        [(0.58 + 0.09 * k, {"cabeza": (20 - 3 * k, 9 * (-1) ** k * (1 - k / 7), 12 * (-1) ** k * (1 - k / 7)), "cuello": (17 - 2 * k, 0, 4 * (-1) ** k * (1 - k / 7))}) for k in range(6)],
        [(0.95, {"cuerpo": (9, 0, 0), "cola0": (-12, 0, 0)}), (1.25, {"cuerpo": (-3, 0, 0), "cuello": (-4, 0, 0), "cabeza": (-5, 0, 0), "cola0": (4, 0, 0)}), (1.6, {h: (0, 0, 0) for h in ("cuerpo", "cuello", "cabeza", "cola0")})]),
        anda=1.0, entra=0.15)
    return f
