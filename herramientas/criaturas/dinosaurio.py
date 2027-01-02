"""El disfraz hinchable de tiranosaurio, para llevarlo puesto: de lona verde, con la tripa a gajos, ventanilla y ventilador (redondas.py). Es un globo: todo rebota, y la cabeza, los bracitos y la cola llegan siempre tarde."""
import math

import numpy as np

from criaturas.criatura import junta, montar, quieta
from criaturas.pelaje import celdas, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, estampa, redondo
from escultor import giro

LADOS = ((0, 1), (1, -1))
#: El origen es el de la escultura: los pies quedan 22 píxeles por debajo.
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, -12, 0)),
    "cabeza": ("cuerpo", (0, 11.6, -1.8)),
    "mandibula": ("cabeza", (0, 12.6, -4.6)),
    **{f"brazo{k}": ("cuerpo", (s * 6.4, 3.6, -3.8)) for k, s in LADOS},
    **{f"pata{k}": ("raiz", (s * 5.0, -11.5, -0.6)) for k, s in LADOS},
    "cola0": ("cuerpo", (0, -7.6, 5.2)),
    "cola1": ("cola0", (0, -9.3, 11)),
}


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
TRIPA, COSTURA = (246, 222, 142), (196, 154, 76)


def lona(P, N):
    """Lona verde con escamas, y rayas oscuras por el lomo."""
    x, y, z = P.T
    a, b, suya = celdas(P, 1.9, 31)
    c = tonos(0.55 * ruido(P, 5.0, 2, 32) + 0.25 * suya + 0.10 * N[..., 1], (0.15, (48, 142, 76)), (0.40, (62, 164, 88)), (0.70, (84, 188, 102)))
    c = tono(c, c * 0.90, suave(0.14, 0.04, b - a))
    lomo = (z > 0.35 * np.abs(x) - 1.0) & (y > -12)
    return tono(c, (26, 100, 70), lomo * suave(0.12, -0.12, np.abs((y - 0.55 * z) % 6.2 - 3.1) - 1.05 + 0.10 * np.abs(x)))


def barriga(P, N):
    """La misma lona y, por delante, la tripa clara, a gajos y con el borde cosido."""
    x, y, z = P.T
    t, delante = np.hypot(x / 6.5, (y + 5.0) / 11.0) - 1, z < -2.0
    claro = tonos(ruido(P, 4.0, 2, 33), (0.2, (238, 208, 124)), (0.7, TRIPA), (1.0, (252, 236, 172)))
    c = tono(lona(P, N), tono(claro, COSTURA, suave(0.34, 0.16, np.abs((y + 0.06 * x * x + 3.0) % 3.4 - 1.7))), delante * suave(0.02, -0.02, t))
    return tono(c, COSTURA, delante * suave(0.035, 0.015, np.abs(t)))


def hocico(P, N):
    """La misma lona, con los agujeros de la nariz y el cielo de la boca."""
    x, y, z = P.T
    c = tono(lona(P, N), (20, 62, 46), (np.hypot((np.abs(x) - 1.9) / 0.78, (y - 18.35 + 0.25 * (z + 14)) / 0.52) < 1) & (z < -12))
    return tono(c, np.array((146, 30, 48)) * (0.82 + 0.3 * ruido(P, 2.4, 2, 43))[..., None], (y < 14.5) & (N[..., 1] < 0) & (np.hypot(x / 3.7, (z + 9.7) / 4.5) < 1))


def quijada(P, N):
    x, _, z = P.T
    return tono(lona(P, N), np.array((146, 30, 48)) * (0.82 + 0.3 * ruido(P, 2.4, 2, 43))[..., None], (N[..., 1] > 0.5) & (np.hypot(x / 3.3, (z + 8.6) / 4.7) < 1))


def ventanilla(a, b):
    """Por donde ve quien lo lleva: plástico oscuro, con un reflejo, y los ojos detrás."""
    c = tono(np.ones((*a.shape, 3)) * (26, 25, 34), (62, 64, 84), (np.abs(a - 0.8 * b - 2.0) < 0.42) | (np.abs(a - 0.8 * b - 3.0) < 0.16))
    for q in (-1, 1):
        ojos = np.abs(b - 0.1) < 0.72
        c[ojos & (np.abs(a - q * 1.75) < 0.96)] = (248, 248, 252)
        c[ojos & (np.abs(a - q * 1.27) < 0.48)] = (52, 120, 214)
    return c, np.hypot(np.maximum(np.abs(a) - 2.7, 0), np.maximum(np.abs(b) - 1.4, 0)) < 0.9


def escamas(P):
    a, b, _ = celdas(P, 1.9, 31)
    return 0.13 * suave(0.0, 0.3, b - a)


def gajos(P):
    """Lo que se hincha cada gajo de la tripa."""
    x, y, z = P.T
    return np.where((np.hypot(x / 6.5, (y + 5.0) / 11.0) < 1) & (z < -2.0), 0.75 * suave(0.0, 1.1, np.abs((y + 0.06 * x * x + 3.0) % 3.4 - 1.7)), escamas(P))


def ojo(q):
    """Blanco, con la pupila hacia delante y un brillo; la sombra de la ceja cae por arriba."""
    def pinta(a, b):
        c = tono(np.ones((*a.shape, 3)) * (252, 252, 248), (176, 190, 196), suave(0.5, 1.5, b) * 0.9)
        c[np.hypot(a / 1.9, b / 1.75) > 0.87] = (30, 74, 56)
        c[np.hypot(a - q * 0.30, b + 0.15) < 1.02] = (22, 22, 28)
        c[np.hypot(a - q * 0.30 + 0.42, b - 0.34) < 0.36] = (255, 255, 255)
        return c, np.hypot(a / 1.9, b / 1.75) < 1
    return pinta


liso = lambda c, r=0.10: lambda P, N: np.array(c, float) * (1 - r + 2 * r * ruido(P, 2.4, 2, 41))[..., None]
PLASTICO = dict(brillo=0.34, fino=14, parejo=0.35)
PALETA = {
    **{n: dict(c=(1, 1, 1), pinta=p, bulto=b, **PLASTICO) for n, p, b in (("lona", lona, escamas), ("barriga", barriga, gajos), ("hocico", hocico, escamas), ("quijada", quijada, escamas))},

    "ceja": dict(c=(1, 1, 1), pinta=liso((28, 104, 72)), **PLASTICO), "pua": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(ruido(P, 2.2, 2, 42), (0.2, (236, 108, 34)), (0.8, (255, 158, 62))), filo=0.3, **PLASTICO),
    "lengua": dict(c=(1, 1, 1), pinta=liso((232, 104, 120)), **PLASTICO), "diente": dict(c=(252, 246, 226), parejo=0.5), 
    "bota": dict(c=(1, 1, 1), pinta=liso((112, 76, 52)), filo=0.3, parejo=0.3), "suela": dict(c=(58, 42, 34), parejo=0.3), "goma": dict(c=(1, 1, 1), pinta=liso((226, 176, 84)), parejo=0.3), "negro": dict(c=(40, 40, 50), parejo=0.4),
}


def esculpir(suelto=False):
    """@param suelto sin nadie dentro: con sus pies, de tres uñas, en vez de las botas, y menos caras, porque se ve pequeño"""
    m, px = Redondas({}), 1.3 if suelto else 1.8
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    # Tripa y cuello, como una pera hinchada; a un lado, el ventilador que lo infla.
    e = Redonda(((-12, -19, -12), (12, 18, 14)), 0.5, px, suelto)
    e.forma(e.unir(e.bola((0, -5.4, 0), (9.6, 10.6, 8.8)), e.hueso((0, 2, -0.6), (0, 13, -2.0), 6.6, 5.2), 3), "barriga", 190)
    e.losa((0, 6.4, -6.2), (4.5, 3.1, 1.3), 0.8, "goma", sin="s")
    for y, z, r in ((11.4, 3.2, 2.1), (5.4, 5.4, 2.4), (-0.6, 7.6, 2.4)):
        e.pua((0, y, z), (0, 0.66, 0.75), redondo(r * 0.82, 6), r * 1.5, "pua", (0, 0.5))

    def ventilador(l):
        l.tronco((-8.4, -6.6, 1.0), (-10.1, -6.6, 1.0), 2.5, 2.3, PALETA["negro"], 10, "")

        def aspas(a, b):
            r, w = np.hypot(a, b), np.arctan2(b, a)
            c = tono(np.ones((*a.shape, 3)) * (40, 40, 50), (122, 126, 140), np.abs(((w + 0.5 * r) * 5 / (2 * np.pi)) % 1 - 0.5) < 0.24)
            c = tono(c, (188, 192, 204), (np.abs(r - 2.05) < 0.22) | (r < 0.5))
            return c, r < 2.34
        estampa(l, (-10.1, -6.6, 1.0), (-1, 0, 0), (4.7, 4.7), aspas, 4.5)
        estampa(l, (0, 6.4, -7.56), (0, 0, -1), (7.3, 4.7), ventanilla, 5)

    pon("cuerpo", e, ventilador)
    # La cabeza: cráneo y hocico en una pieza, el ceño fruncido y los dientes de arriba.
    e = Redonda(((-9, 8, -18), (9, 27, 8)), 0.45, px, suelto)
    e.forma(e.unir(e.bola((0, 16.6, -4.2), (6.3, 5.6, 7.2)), e.bola((0, 16.5, -10.2), (5.0, 3.2, 5.1)), 1.6), "hocico", 160)
    for q in (-1, 1):
        e.forma(e.bola((q * 4.7, 18.4, -6.5), (1.4, 2.0, 2.0)), "lona", 20)
        e.forma(e.cojin((q * 5.2, 20.3, -7.0), (1.3, 0.85, 2.9), 2.4, giro(x=-16, y=q * 24, z=q * 10)), "ceja", 26)
        for w, r, h in ((20, 0.60, 1.7), (43, 0.52, 1.2), (68, 0.55, 1.4), (92, 0.48, 1.1)):
            w = np.radians(w)
            e.pua((q * 3.6 * np.sin(w), 14.3, -10.1 - 3.75 * np.cos(w)), (q * 0.1 * np.sin(w), -1, 0), redondo(r, 5), h, "diente", arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.16)), hondo=0.7)
    for y, z, r in ((21.3, 0.0, 1.7), (16.6, 2.4, 2.0)):
        e.pua((0, y, z), (0, 0.66, 0.75), redondo(r * 0.82, 6), r * 1.5, "pua", (0, 0.5))

    def cara(l):
        for q in (-1, 1):
            estampa(l, (q * 6.25, 18.4, -7.85), (q * 0.80, 0.04, -0.60), (3.8, 3.5), ojo(q), 6)

    pon("cabeza", e, cara)
    e = Redonda(((-7, 7, -17), (7, 16, 0)), 0.4, px, suelto)
    g = giro(x=16)
    e.forma(np.maximum(e.bola((0, 11.5, -9.0), (4.5, 2.2, 5.6), g), e.p[..., 1] - 12.1 - 0.29 * (e.p[..., 2] + 9.0)), "quijada", 70)
    e.forma(e.cojin((0, 12.0, -8.9), (1.9, 0.75, 3.7), 2.4, g), "lengua", 22)
    for q in (-1, 1):
        for w, r, h in ((14, 0.52, 1.2), (48, 0.50, 1.1), (80, 0.46, 0.9)):
            w = np.radians(w)
            z = -9.0 - 4.05 * np.cos(w)
            e.pua((q * 3.45 * np.sin(w), 12.1 + 0.29 * (z + 9.0), z), (0, 1, 0), redondo(r, 5), h, "diente", arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.16)), hondo=0.3)
    pon("mandibula", e)
    # Los bracitos, ridículos, con dos uñas.
    e = Redonda(((3, -2, -15), (11, 8, -1)), 0.35, px, suelto)
    e.forma(e.unir(e.tubo([(6.6, 3.6, -4.0), (7.4, 1.6, -7.4), (6.3, 2.3, -9.8)], (1.8, 1.5, 1.2)), e.bola((6.2, 2.3, -10.0), (1.45, 1.35, 1.5)), 0.6), "lona", 56)
    for w in (-1, 1):
        e.pua((6.2 + w * 0.75, 2.2, -11.0), (w * 0.10, -0.35, -1), redondo(0.55, 5), 1.9, "diente", (0, -0.5), pisos=((0.0, 1.0), (1.0, 0.2)))
    pon("brazo0", e)
    # Las patas acaban en una goma, y por debajo asoman las botas de quien lo lleva.
    e = Redonda(((-1, -24, -6), (11, -5, 6)), 0.4, px, suelto)
    pierna = e.hueso((5.0, -11, -0.6), (4.5, -18.6, -0.4), 4.5, 3.0)
    if suelto:
        e.forma(e.unir(pierna, e.cojin((4.7, -19.9, -2.0), (3.1, 2.0, 4.1), 2.4), 0.8), "lona", 84)
        for w in (-1, 0, 1):
            e.pua((4.7 + w * 1.75, -20.5, -5.2), (w * 0.12, -0.12, -1), redondo(0.95, 5), 2.3, "diente", (0, -0.4), pisos=((0.0, 1.0), (1.0, 0.2)))
    else:
        e.forma(np.maximum(pierna, -18.7 - e.p[..., 1]), "lona", 64)
        e.forma(e.cojin((4.5, -18.7, -0.4), (3.25, 0.75, 3.25), 2.6), "goma", 34)
        e.forma(e.cojin((4.3, -20.3, -0.9), (2.2, 1.5, 2.9), 4), "bota", 34)
        e.losa((4.3, -21.5, -1.0), (2.35, 0.5, 3.1), 0.35, "suela", sin="a", bisel=True)
    pon("pata0", e)
    for k, l, r, n, puas in ((0, [(0, -7.5, 5), (0, -9.4, 11)], (6.4, 4.4), 70, ((-4.0, 9.6, 2.0),)), (1, [(0, -9.4, 11), (0, -7.4, 16), (0, -3.6, 18.9)], (4.4, 2.6, 0.7), 64, ((-5.4, 13.0, 1.6), (-4.4, 16.0, 1.2)))):
        e = Redonda(((-8, -18, -3), (8, 3, 22)), 0.45, px, suelto)
        e.forma(e.tubo(l, r), "lona", n)
        for y, z, a in puas:
            e.pua((0, y - 0.5, z), (0, 0.92, 0.40), redondo(a * 0.82, 6), a * 1.5, "pua", (0, 0.4))
        pon(f"cola{k}", e)
    for h in ("brazo", "pata"):
        m.espeja(h + "1", h + "0", HUESOS[h + "1"][1])
    return m


def entero(suelto):
    """De una pieza y quieto, con los mismos ejes: suelto, para la mano, o con las botas, para quien juega sin el modpack."""
    molde = esculpir(suelto).acabar()
    return quieta(figura(molde), molde, lugar=HUESOS["raiz"][1])


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
def _anda(t, ladeo, gira, bota, echado, cabeza, cola, brazos, paso):
    """Cómo va a la parte t del ciclo, de 0 a 1: en 0 carga sobre el pie izquierdo y en 0,5, sobre el derecho. La cabeza y la cola llegan tarde, como todo lo que es aire.
    @param ladeo, gira grados que se bambolea @param bota píxeles que sube en cada paso @param echado grados que va inclinado hacia delante @param paso grados que abre las patas"""
    c, s = (lambda de=0.0, veces=1: math.cos(2 * math.pi * veces * (t - de))), (lambda de=0.0, veces=1: math.sin(2 * math.pi * veces * (t - de)))
    sube = bota * (0.5 + 0.5 * c(0.25, 2))
    return {
        "raiz": dict(sitio=(0, 0.6 * sube, 0)),
        "cuerpo": dict(giro=(-echado + 1.4 * c(0.06, 2), -gira * s(), -ladeo * c()), sitio=(0.35 * ladeo / 6.5 * -c(), 0.5 * sube - 0.5, 0), talla=1 + 0.014 * c(0.30, 2)),
        "cabeza": (0.5 * echado - 0.55 * cabeza * c(0.16, 2), gira * 0.9 * s(0.12), ladeo * 0.5 * c() + cabeza * c(0.17)),
        "mandibula": (-5 - 5.5 * c(0.20, 2), 0, 0),
        **{f"brazo{k}": (brazos * s(0.10 + 0.25 * k, 2), l * 0.5 * brazos * c(0.14), l * 0.7 * brazos * c(0.05 + 0.25 * k, 2)) for k, l in LADOS},
        # Pisa la que carga el peso: la otra va hacia delante, levantada.
        **{f"pata{k}": dict(giro=(-l * paso * s(0.02), 0, l * 2), sitio=(0, 1.9 * max(0.0, l * c(0.02)), 0)) for k, l in LADOS},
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
            "mandibula": (-27 + 4 * k / n + 3.0 * s * q, 0, 0),
            **{f"brazo{i}": (24 + 9 * s * q * (1 - 2 * i), l * -20, l * (10 + 5 * s * q)) for i, l in LADOS},
            "cola0": (12 + 2 * s * q, 5 * math.sin(6 * k / n), 0),
            "cola1": (16 - 4 * s * q, 9 * math.sin(6 * k / n - 0.8), 0),
        }


def figura(molde):
    f = montar("dinosaurio", 0.98, 1.1, 2.6, HUESOS, molde)
    nada = {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) if h == "cuerpo" else (0, 0, 0) for h in HUESOS if h != "raiz"}
    # Se hincha y se deshincha despacio, como un globo con el ventilador puesto; en una de esas, echa un vistazo y bosteza.
    lleno = lambda k, **mas: {"cuerpo": dict(giro=(1.2 * k, 0, 0), sitio=(0, 0, 0), talla=1 + 0.024 * k), "brazo0": (11 * k, -6 * k, 7 * k), "brazo1": (11 * k, 6 * k, -7 * k), "cola0": (3 * k, 0, 0), "cola1": (5 * k, 0, 0),
                              "mandibula": (-2 * k, 0, 0), "cabeza": (1.5 * k, 0, 0), **mas}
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
    f.marcha("paso", 41.3, 4.3, claves=_ciclo(6.5, 5, 1.6, 3, 4, 11, 13, 30))
    f.marcha("carrera", 46, 5.6, claves=_ciclo(8.5, 7, 3.2, 7, 6, 16, 24, 38))
    # Al saltar se estira y al caer se aplasta; los brazos y la cola van por su cuenta.
    f.muelle("cuerpo", "y", 130, 8, sube=-0.10, tope=1.6)
    for k, s in LADOS:
        f.muelle(f"brazo{k}", "gz", 90, 6, sube=-3.4 * s, tope=40)
    f.muelle("cola0", "gx", 50, 6, sube=2.2, tope=18).muelle("cola1", "gx", 36, 5, sube=3.0, tope=26).muelle("cola0", "gy", 40, 6, giro=-6, tope=16).muelle("cola1", "gy", 28, 5, giro=-9, tope=24)
    f.muelle("cabeza", "gx", 70, 7, sube=-1.4, tope=14)
    # Agachado: se aplasta sobre las patas.
    f.valor("agachado", [(0, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "cabeza": (0, 0, 0), "cola0": (0, 0, 0)}), (1, {"cuerpo": dict(giro=(-9, 0, 0), sitio=(0, -3.0, 0.6)), "cabeza": (11, 0, 0), "cola0": (-12, 0, 0)}, "lineal")])
    f.gesto("ruge", [
        (0, {}),
        (0.24, {"cuerpo": dict(giro=(-7, 0, 0), sitio=(0, -0.2, 0), talla=0.962), "cabeza": (-15, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-20, 14, -8), "brazo1": (-20, -14, 8), "cola0": (-9, 0, 0), "cola1": (-12, 0, 0)}, "frena"),
        *((t, p, "golpe" if i == 0 else "suave") for i, (t, p) in enumerate(_tiembla(0.42, 1.12))),
        (1.28, {"cuerpo": dict(giro=(-3.5, 0, 0), sitio=(0, 0, 0), talla=0.984), "cabeza": (-7, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-7, 4, -3), "brazo1": (-7, -4, 3), "cola0": (-5, 0, 0), "cola1": (-2, 0, 0)}),
        (1.5, {h: q for h, q in nada.items() if h[:4] != "pata"}, "rebota"),
    ], marcas={"golpe": 0.42}, anda=0.5)
    # Al ponérselo se hincha desde el suelo: primero, un saco arrugado; los brazos, la cola y la cabeza se levantan los últimos, de golpe.
    lleno_a = lambda k: {"raiz": dict(sitio=(0, -22 * (1 - k), 0), talla=k)}
    flojo = {"cuerpo": dict(giro=(-9, 0, 5), sitio=(0, 0, 0), talla=0.93), "cabeza": (-46, 8, 10), "mandibula": (4, 0, 0), "brazo0": (-58, 0, -10), "brazo1": (-58, 0, 10), "cola0": (22, 0, 0), "cola1": (26, 0, 0)}
    f.gesto("hincha", junta(
        [(0, lleno_a(0.26)), (0.16, lleno_a(0.46), "frena"), (0.24, lleno_a(0.43)), (0.44, lleno_a(0.80), "frena"), (0.52, lleno_a(0.77)), (0.74, lleno_a(1.07), "frena"), (0.88, lleno_a(0.97)), (1.02, lleno_a(1.02)), (1.2, lleno_a(1))],
        [(0, flojo), (0.16, {"cuerpo": dict(giro=(-6, 0, -7), sitio=(0, 0, 0), talla=0.95)}), (0.44, {"cuerpo": dict(giro=(-3, 0, 6), sitio=(0, 0, 0), talla=0.97), "cabeza": (-38, -6, -9), "brazo0": (-50, 0, 0), "brazo1": (-50, 0, 0), "cola0": (18, 6, 0), "cola1": (22, 10, 0)}),
         (0.74, {"cuerpo": dict(giro=(4, 0, -3), sitio=(0, 0, 0), talla=1.04), "cabeza": (14, 0, 0), "mandibula": (-16, 0, 0), "brazo0": (30, -14, 18), "brazo1": (30, 14, -18), "cola0": (-10, 0, 0), "cola1": (-12, 0, 0)}, "golpe"),
         (0.94, {"cuerpo": dict(giro=(-2, 0, 2), sitio=(0, 0, 0), talla=0.98), "cabeza": (-6, 0, 3), "mandibula": (1, 0, 0), "brazo0": (-10, 4, -5), "brazo1": (-10, -4, 5), "cola0": (5, 0, 0), "cola1": (7, 0, 0)}),
         (1.2, {h: q for h, q in nada.items() if h[:4] != "pata"})]), anda=0.6, entra=0.01, mirada=0.2)
    # Cae: manotea con los bracitos, con la boca abierta.
    mano = lambda k, i: {"brazo0": (30 * (-1) ** i, -16, 26 + 16 * (-1) ** i), "brazo1": (-30 * (-1) ** i, 16, -26 + 16 * (-1) ** i), "pata0": (18 * (-1) ** i, 0, 0), "pata1": (-18 * (-1) ** i, 0, 0)}
    f.gesto("cae", junta([(0.1 * i, mano(0, i)) for i in range(7)], [(0, {"cabeza": (10, 0, 0), "mandibula": (-20, 0, 0), "cola0": (10, 0, 0)}), (0.3, {"cabeza": (13, 4, 3), "mandibula": (-24, 0, 0), "cola0": (13, 0, 0)}), (0.6, {"cabeza": (10, 0, 0), "mandibula": (-20, 0, 0), "cola0": (10, 0, 0)})]), bucle=True, entra=0.12, mirada=0.3)
    # Harto de esperar: se mira la barriga, le da unas palmaditas que no llegan y suelta un bostezo.
    f.gesto("bosteza", junta([
        (0, {h: nada[h] for h in ("cuerpo", "cabeza", "mandibula", "brazo0", "brazo1", "cola0", "cola1")}),
        (0.45, {"cabeza": (-24, 0, 0), "cuerpo": dict(giro=(-3, 0, 0), sitio=(0, 0, 0), talla=1), "brazo0": (-26, 22, 0), "brazo1": (-26, -22, 0)})],
        [(0.62 + 0.13 * i, {"brazo0": (-26 - 15 * (i % 2), 26, 0), "brazo1": (-41 + 15 * (i % 2), -26, 0), "cabeza": (-24 - 2 * (i % 2), 6 * (-1) ** i, 0)}) for i in range(6)],
        [(1.55, {"cabeza": (-6, 0, 0), "brazo0": (-8, 4, 0), "brazo1": (-8, -4, 0), "mandibula": (0, 0, 0), "cola0": (0, 0, 0)}),
         (2.05, {"cabeza": (17, 0, 5), "cuerpo": dict(giro=(5, 0, 0), sitio=(0, 0.3, 0), talla=1.035), "mandibula": (-25, 0, 0), "brazo0": (34, -12, 16), "brazo1": (34, 12, -16), "cola0": (8, 6, 0), "cola1": (12, 8, 0)}),
         (2.65, {"cabeza": (19, 0, 8), "cuerpo": dict(giro=(6, 0, 0), sitio=(0, 0.4, 0), talla=1.04), "mandibula": (-28, 0, 0), "brazo0": (38, -14, 18), "brazo1": (38, 14, -18), "cola0": (9, -6, 0), "cola1": (13, -8, 0)}),
         (2.95, {"cabeza": (-5, 0, 0), "cuerpo": dict(giro=(-2, 0, 0), sitio=(0, -0.2, 0), talla=0.985), "mandibula": (1, 0, 0), "brazo0": (-6, 0, 0), "brazo1": (-6, 0, 0)}, "golpe"),
         (3.3, {h: nada[h] for h in ("cuerpo", "cabeza", "mandibula", "brazo0", "brazo1", "cola0", "cola1")}, "rebota")]), anda=0.6, entra=0.2)
    return f
