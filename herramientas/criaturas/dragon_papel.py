"""La cabeza del dragón de papel que vuela sobre su dueño: cartón rojo con escamas, cuernos y cejas de oro, y una melena de llamas de papel. La boca, las orejas, los bigotes y la melena van sueltos. Los tramos del cuerpo y la cola, que no se mueven solos, los lleva JuguetesGrandes.java por donde pasó ella (tramo y cola), y en la mano va entero, sobre dos varas (desfile): los escribe generar_juguetes.py."""
import numpy as np

from criaturas.criatura import montar, quieta
from criaturas.pelaje import madera, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, redondo, unitario_de
from escultor import Cuerda, giro
from liso import unitario
from molde import descontar

LADOS = ((0, 1), (1, -1))
K = 1.15
_en = lambda *p: tuple(K * v for v in p)
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cabeza": ("raiz", _en(0, 0, 2.4)),
    "melena": ("cabeza", _en(0, 0.6, 2.2)),
    "mandibula": ("cabeza", _en(0, -2.4, -0.6)),
    **{h: v for k, s in LADOS for h, v in {f"oreja{k}": ("cabeza", _en(s * 3.6, 0.9, 1.6)), f"bigote{k}": ("cabeza", _en(s * 2.5, 0.8, -7.6))}.items()},
}


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
ROJO, ORO, VERDE, GRANATE = (214, 34, 38), (250, 190, 54), (20, 160, 142), (112, 12, 26)
#: El centro de cada ojo, el del lado derecho, y sus radios.
OJO, GLOBO = np.array((2.75, 3.9, -3.0)), np.array((2.1, 2.1, 1.8))


def _papel(P, c, s=61):
    """Papel de seda sobre cartón: liso, con alguna arruga."""
    return np.array(c, float) * (0.93 + 0.14 * ruido(P, 2.6, 3, s))[..., None]


def _dorado(c, d, ancho, P):
    """Una raya dorada con el borde oscuro. @param d lo que hay de cada punto a su centro"""
    return tono(tono(c, (122, 16, 24), suave(ancho + 0.42, ancho + 0.18, d)), _papel(P, ORO, 62), suave(ancho + 0.1, ancho - 0.1, d))


def cara(P, N):
    """Roja, con las escamas del cuerpo por la nuca, el labio y el entrecejo de oro y el cielo de la boca oscuro."""
    x, y, z = (P / K).T
    c = _papel(P, ROJO)
    c = tono(c, c * 0.82, suave(0.5, 3.0, z + 9 - 0.6 * y) * suave(0.0, -0.9, N[..., 1]))
    # Escamas montadas unas sobre otras hacia la cola.
    w = np.arctan2(x, y - 0.9) * 6 / (2 * np.pi)
    for k in range(4, -2, -1):
        q = w - k % 2 / 2
        d = np.hypot((q - np.round(q)) * 4.05, z - k * 1.9)
        dentro = (d < 2.4) & (z > k * 1.9) & (z > -1.6)
        c[dentro] = _papel(P[dentro], ROJO) * (1.10 - 0.12 * d[dentro])[:, None]
        c[dentro & (d > 1.86)] = ORO
    # El borde del labio, y dos volutas a los lados del morro.
    c = np.where((z < 0.6)[..., None], _dorado(c, np.abs(y + 0.95 - 0.10 * np.maximum(-z - 7, 0)) + 9 * (N[..., 1] < -0.6), 0.34, P), c)
    r, t = np.hypot(z + 5.0, y - 0.95), np.arctan2(y - 0.95, z + 5.0)
    voluta = np.abs((r - 0.24 * (t + np.pi)) % 1.5 - 0.75) + 9 * (r > 1.5)
    c = np.where((np.abs(N[..., 0]) > 0.55)[..., None], _dorado(c, voluta, 0.16, P), c)
    c = np.where(((N[..., 1] > 0.3) & (z < -1))[..., None], _dorado(c, np.abs(np.abs(x) - 0.75 - 0.10 * (z + 9)) + 9 * (z < -7.4), 0.20, P), c)
    return np.where((N[..., 1] < -0.6)[..., None], _papel(P, GRANATE), c)


def escamas(w, z, P, talla=1.55):
    """La piel del cuerpo: escamas de borde dorado, montadas unas sobre otras hacia la cola, y la panza a franjas.
    @param w la vuelta, en octavos, desde el lomo @param z a lo largo, hacia la cola @param talla lo grandes que son: con menos, el borde mide menos de un punto y de lejos se rompe en cuadraditos"""
    w, z, P = w.ravel(), z.ravel(), P.reshape(-1, 3)
    rojo = _papel(P, ROJO)
    c, a, b = rojo, w / talla, z / talla
    for k in (np.floor(b / 1.4), np.floor(b / 1.4) - 1):
        q = a - k % 2 / 2
        d = np.hypot((q - np.round(q)) * 2.75, b - k * 1.4)
        c = np.where((d < 1.7)[:, None], tono(rojo * (1.12 - 0.20 * d)[:, None], ORO, suave(1.27, 1.35, d)), c)
    panza = tono(_papel(P, (255, 222, 150)), (214, 156, 84), suave(0.36, 0.18, np.abs(z % 2.4 - 1.2)))
    return tono(np.where((np.abs(w) > 2.75)[:, None], panza, c), ORO, suave(0.16, 0.08, np.abs(np.abs(w) - 2.75)))


def quijada(P, N):
    """Roja por fuera, con el labio de oro; por dentro, la boca."""
    _, y, z = (P / K).T
    c = _dorado(_papel(P, ROJO), np.abs(y + 3.35 - 0.40 * (-z - 3.8)), 0.36, P)
    return np.where((N[..., 1] > 0.55)[..., None], _papel(P, GRANATE), c)


def globo(P, N):
    """Blanco, con el iris de oro, la pupila hacia delante y el brillo arriba."""
    lado = np.sign(P[..., 0])[:, None]
    hacia = lambda x, y: (N * unitario_de(lado * (0.20, 0, 0) + (x, y - 0.10, -0.97))).sum(-1)
    k = hacia(0, 0)
    c = tono(_papel(P, (252, 250, 242)), (196, 190, 204), suave(0.55, -0.2, k) * 0.7)
    c = tono(c, ORO, suave(0.66, 0.70, k))
    c = tono(c, (26, 18, 26), suave(0.775, 0.80, k))
    return tono(c, (255, 255, 255), suave(0.950, 0.962, hacia(-0.24, 0.30)))


def llama(raiz, punta, centro=HUESOS["melena"][1], largo=8.5):
    """Papel que cambia de color de la raíz a la punta, con un nervio por el medio."""
    def pinta(P, N):
        t = np.linalg.norm(P - np.array(centro), axis=-1) / largo
        return tonos(t + 0.10 * ruido(P, 1.2, 2, 63), *((a, c) for a, c in zip((0.35, 0.72, 1.06), (raiz, (252, 248, 236), punta))))
    return pinta


def espiral(P, N):
    """Los carrillos: una espiral de oro sobre verde."""
    _, y, z = (P / K).T
    r, t = np.hypot(y + 0.3, z + 1.5), np.arctan2(y + 0.3, z + 1.5)
    return tono(_papel(P, VERDE), _papel(P, ORO, 62), np.maximum(suave(0.27, 0.15, np.abs((r - 1.05 * (t + np.pi) / (2 * np.pi)) % 1.05 - 0.5)), suave(1.5, 1.6, r)))


def nariz(P, N):
    """De oro, con el agujero por delante."""
    k = np.hypot(np.abs(N[..., 0]) * 1.0 - 0.10, N[..., 1] - 0.05) + 9 * (N[..., 2] > 0)
    return tono(_papel(P, ORO, 62), (74, 24, 24), suave(0.62, 0.5, k))


def _simple(c, s=64, **k):
    return dict(c=(1, 1, 1), pinta=lambda P, N: _papel(P, c, s), **{**dict(brillo=0.18, filo=0.3, parejo=0.45), **k})


CARTON = dict(c=(1, 1, 1), brillo=0.20, filo=0.2, parejo=0.42)
PALETA = {
    "cara": dict(CARTON, pinta=cara), "quijada": dict(CARTON, pinta=quijada), "globo": dict(CARTON, pinta=globo, brillo=0.35), "carrillo": dict(CARTON, pinta=espiral), "nariz": dict(CARTON, pinta=nariz),
    "oro": _simple(ORO, 62, brillo=0.34, filo=0.4), "verde": _simple(VERDE), "diente": _simple((252, 248, 234), parejo=0.6), "lengua": _simple((240, 104, 120)),
    "melena": dict(CARTON, pinta=llama((246, 176, 74), (236, 84, 56)), parejo=0.6), "barba": dict(CARTON, pinta=llama((246, 176, 74), (236, 84, 56), _en(0, -4.6, -6.4), 5.4), parejo=0.6),
    "gema": dict(c=(1, 1, 1), luz=True, pinta=lambda P, N: tonos(N @ unitario((-0.3, 0.7, -0.6)), (0.1, (30, 150, 190)), (0.6, (96, 226, 246)), (0.95, (232, 255, 255)))),
}


# --- Esculpir ------------------------------------------------------------------------------------------------------------------------
def tira(e, puntos, radios, material, n=5):
    """Un tubo con aristas que sigue esos puntos: un tramo por cada dos."""
    q = [np.array(p, float) for p in puntos]
    for a, b, ra, rb in zip(q, q[1:], radios, radios[1:]):
        d, largo = unitario(b - a), np.linalg.norm(b - a)
        w = unitario(np.array((0, 1.0, 0)) - d * d[1]) if abs(d[1]) < 0.9 else unitario(np.array((0, 0, 1.0)) - d * d[2])
        e.pisos(a, np.stack((np.cross(d, w), d, w), 1), redondo(1, n, 90), [(-0.15, 0, ra, 0), (largo + 0.15, 0, rb, 0)], material)


def _llama(e, p, hacia, largo, ancho, grueso, material, dobla=0.0, pisos=((0.0, 0.66), (0.34, 1.0), (1.0, 0.06))):
    """Una llama de papel: ancha y plana, que acaba en punta. @param dobla lo que se riza la punta hacia la cola"""
    e.pua(p, hacia, [(-ancho, 0), (0, -grueso), (ancho, 0), (0, grueso)], largo, material, (0, dobla), arriba=(0, 0, 1), pisos=pisos)


def esculpir(basta=False):
    """@param basta con menos caras, para la mano"""
    m, px = Redondas({}), 1.6 if basta else 2.2
    pon = lambda h, e: m.pon(h, e, PALETA, HUESOS[h][1])
    v, r = (lambda *p: K * np.array(p, float)), (lambda *p: K * np.array(p, float))
    e = Redonda((v(-9, -6, -13), v(9, 17, 11)), 0.4, px, basta)
    c = e.unir(e.cojin(v(0, 0.9, 0.2), r(4.7, 4.3, 4.7), 2.3), e.cojin(v(0, 0.5, -5.6), r(3.6, 2.4, 4.0), 2.5), 1.3)
    c = e.unir(c, e.cojin(v(0, 1.5, -8.5), r(2.9, 1.6, 1.5), 2.3), 0.7)
    e.forma(np.maximum(c, -1.6 * K - e.p[..., 1] - 9 * (e.p[..., 2] > 0.5)), "cara", 150)
    for s in (-1, 1):
        e.forma(e.cojin(v(s * 1.6, 2.35, -9.4), r(1.25, 1.05, 1.0), 2.3), "nariz", 24)
        e.forma(e.bola(OJO * (s, 1, 1) * K, tuple(GLOBO * K)), "globo", 36)
        # Las cejas: una llama de oro con tres puntas.
        tira(e, [v(s * 0.8, 4.9, -4.9), v(s * 2.5, 6.2, -4.6), v(s * 4.7, 6.3, -3.0)], [0.62 * K, 0.95 * K, 0.70 * K], "oro", 6)
        for p, d, h in (((2.6, 6.4, -4.5), (0.15, 0.95, 0.35), 2.0), ((4.0, 6.5, -3.5), (0.55, 0.80, 0.40), 2.5), ((4.9, 6.1, -2.7), (0.90, 0.38, 0.50), 2.8)):
            _llama(e, v(s * p[0], *p[1:]), (s * d[0], *d[1:]), h * K, 0.85 * K, 0.5 * K, "oro", 0.5)
        # Los cuernos, con una rama.
        tira(e, [v(s * 1.8, 4.3, 1.0), v(s * 2.9, 7.4, 2.5), v(s * 3.1, 9.8, 4.9), v(s * 3.9, 11.6, 7.2)], [1.20 * K, 1.0 * K, 0.78 * K, 0.50 * K], "oro", 6)
        e.pua(v(s * 3.8, 11.4, 7.0), (s * 0.55, 0.52, 0.66), redondo(0.52 * K, 6), 2.6 * K, "oro", pisos=((0.0, 1.0), (1.0, 0.10)), hondo=0.5)
        e.pua(v(s * 3.0, 8.2, 3.2), (s * 0.60, 0.72, -0.30), redondo(0.66 * K, 5), 3.0 * K, "oro", pisos=((0.0, 1.0), (1.0, 0.12)))
        e.forma(e.cojin(v(s * 3.95, -0.3, -1.5), r(1.0, 1.95, 1.95), 2.2), "carrillo", 26)
        for n, z in enumerate((-8.6, -6.9, -5.2, -3.5)):
            e.pua(v(s * (2.15 + 0.28 * n), -1.3, z), (s * 0.05, -1, 0), redondo((0.68 if n == 0 else 0.6) * K, 4), (2.9 if n == 0 else 1.35) * K, "diente", arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.14)), hondo=0.6)
    g = giro(x=-38) * (1, 1, -1)  # la gema de la frente, en su engaste
    e.pisos(v(0, 5.1, -3.0), g, redondo(1.65 * K, 6), [(-1.2, 0, 1, 0), (0.7, 0, 1, 0), (1.1, 0.35, 1, 0)], "oro")
    e.pisos(v(0, 5.1, -3.0), g, redondo(1.1 * K, 6), [(0.8, 0, 1, 0), (1.5, 0, 1, 0), (2.1, 0.5, 1, 0)], "gema")
    for y, z, h in ((5.0, 0.4, 2.6), (4.4, 3.0, 2.9)):  # sigue la cresta del lomo
        e.pua(v(0, y, z), (0, 0.84, 0.54), redondo(1.15 * K, 4), h * K, "verde", (0, 0.3), arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.10)))
    pon("cabeza", e)
    # La melena: dos coronas de llamas de papel, una por delante de la otra.
    e = Redonda((v(-13, -12, -1), v(13, 14, 11)), 0.45, px, basta)
    e.forma(e.cojin(v(0, 0.7, 2.9), r(4.4, 4.2, 1.5), 2.3), "melena", 24)
    for n, largo, z, atras, de in ((11, 7.0, 2.4, 0.42, 0.0), (10, 5.6, 3.9, 0.95, 0.5)):
        for i in range(n):
            a = 2 * np.pi * (i + de) / n
            d = np.array((np.sin(a), np.cos(a), 0))
            _llama(e, v(0, 0.6, z) + d * 3.0 * K, d + (0, 0, atras), largo * (1.0 if i % 2 else 0.86) * K, 1.55 * K, 0.5 * K, "melena", 1.1, ((0.0, 0.62), (0.34, 1.0), (0.70, 0.56), (1.0, 0.06)) if n == 11 else ((0.0, 0.66), (0.36, 1.0), (1.0, 0.06)))
    pon("melena", e)
    e = Redonda((v(-6, -13, -13), v(6, 2, 4)), 0.4, px, basta)
    g = giro(x=22)
    e.forma(e.cojin(v(0, -4.1, -3.8), r(3.1, 1.7, 4.7), 2.4, g), "quijada", 80)
    tira(e, [v(0, -3.4, -2.0), v(0, -2.9, -5.2), v(0, -2.6, -7.8), v(0, -1.7, -9.6)], [1.5, 1.45, 1.15, 0.5], "lengua", 6)
    for s in (-1, 1):
        for x, z, a, h in ((1.55, -7.2, 0.66, 1.9), (2.2, -5.6, 0.62, 1.2), (2.4, -4.0, 0.62, 1.1)):
            e.pua((s * x * K, e.techo(s * x * K, z * K), z * K), (0, 1, 0), redondo(a * K, 4), h * K, "diente", arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.16)), hondo=0.7)
    for x, z, h, d in ((0, -7.4, 5.0, (0, -1, -0.45)), (1.5, -6.6, 4.4, (0.30, -1, -0.25)), (-1.5, -6.6, 4.4, (-0.30, -1, -0.25)), (0.8, -5.2, 3.8, (0.15, -1, 0.05)), (-0.8, -5.2, 3.8, (-0.15, -1, 0.05))):
        _llama(e, v(x, -4.6, z), d, h * K, 1.0 * K, 0.45 * K, "barba", 0.8)
    pon("mandibula", e)
    e = Redonda((v(2, -3, -3), v(12, 9, 7)), 0.35, px, basta)
    for (x, y, z), d, h, a in (((3.9, 1.3, 1.6), (0.86, 0.50, 0.25), 5.2, 1.55), ((4.0, 0.4, 1.9), (0.92, 0.05, 0.40), 3.6, 1.2)):
        _llama(e, v(x, y, z), d, h * K, a * K, 0.55 * K, "verde", 0.8)
    pon("oreja0", e)
    e = Redonda((v(1, -3, -12), v(12, 6, -3)), 0.3, px, basta)
    tira(e, [v(*p) for p in ((2.6, 0.9, -7.6), (4.3, 0.1, -8.5), (5.8, 0.4, -8.8), (6.9, 1.7, -8.3), (8.0, 2.4, -7.4), (9.0, 2.2, -6.6))], [q * K for q in (0.50, 0.48, 0.44, 0.38, 0.30, 0.12)], "oro")
    pon("bigote0", e)
    for h in ("oreja", "bigote"):
        m.espeja(h + "1", h + "0", HUESOS[h + "1"][1])
    return m


# --- El cuerpo -----------------------------------------------------------------------------------------------------------------------
#: La cola acaba en llamas, como la melena.
COLA = {**PALETA, "punta": dict(CARTON, pinta=llama((246, 176, 74), (236, 84, 56), (0, 2.3, 9.9), 7.0), parejo=0.6)}


def _pua(e, p, hacia, r):
    """Una de las de la cresta, igual que las de la cabeza."""
    e.pua(p, hacia, redondo(1.25 * r, 4), 3.3 * r, "verde", (0, 0.3), arriba=(0, 0, 1), pisos=((0.0, 1.0), (1.0, 0.10)), hondo=0.6)


def _trozo(puntos, radios, puas, punta, encima=None):
    """Un trozo del cuerpo, con el morro hacia -z. @param puas (alto, a lo largo, tamaño)… @param punta la tapa del final, si se ve"""
    e = Redonda(((-8, -5, -9), (8, 12, 20)), 0.5, 2.2)
    for y, z, r in puas:
        _pua(e, (0, y, z), (0, 0.84, 0.54), r)
    if encima:
        encima(e)
    l = e.tallar(COLA)
    # El lomo sube hacia la punta de la cola.
    l.tubo(puntos, radios, dict(CARTON, pinta=lambda u, v, P: escamas(np.arctan2(P[..., 0], P[..., 1] - 0.02 * np.clip(P[..., 2], 0, 12) ** 2) * 4 / np.pi, P[..., 2], P).reshape(P.shape)), 11, punta)
    return descontar(l, (0, 1, 0))


def tramo():
    """Mide 8 y sobresale por los dos lados: así no se abren huecos en las curvas."""
    return _trozo([(0, 0, z) for z in (-7.3, -5.4, -3.2, 3.2, 5.4, 7.3)], [1.6, 3.0, 3.55, 3.55, 3.0, 1.6], ((3.1, -2.6, 1), (3.1, 1.4, 1)), "ab")


def cola():
    def abanico(e):
        for k in range(-2, 3):
            t = np.radians(k * 27)
            _llama(e, (0, 2.2, 9.6), (np.sin(t) * 1.0, 0.30, np.cos(t)), 7.4 - 0.7 * abs(k), 1.25, 0.42, "punta", 0.7)

    return _trozo([(0, 0, -7.3), (0, 0, -5.4), (0, 0, -3.2), (0, 0, 1), (0, 0.5, 5.4), (0, 1.5, 9), (0, 2.6, 11.4)], [1.6, 3.0, 3.55, 3.1, 2.1, 1.2, 0.6], ((3.1, -2.6, 1), (2.7, 1.4, 0.9), (2.1, 4.9, 0.7), (1.9, 7.8, 0.5)), "a", abanico)


def desfile():
    """El de la mano: la cabeza, más pequeña, y un cuerpo que ondula sobre dos varas."""
    molde = esculpir(True).acabar()
    l, g = quieta(figura(molde), molde, escala=0.98 / K), giro(y=-42)
    for q in l.caras:
        q["c"], q["u"], q["v"], q["hacia"] = g @ q["c"] + (12.0, 7.4, -1.4), g @ q["u"], g @ q["v"], q["hacia"] @ g.T
    c = Cuerda([(-17.4, 10.0, 1), (-15, 5.0, 1.2), (-10.6, 1.6, 1), (-6.6, 5.4, 0.4), (-2.4, 8.4, 0), (1.8, 4.4, 0.2), (5.0, 0.6, 0.6), (9.0, 1.8, 0.6), (11.6, 5.2, 0.2)], [0.5, 1.7, 2.5, 2.8, 2.9, 2.9, 3.0, 3.0, 3.0])
    e = Redonda(((-25, -22, -8), (16, 20, 8)), 0.5, 1.6, True)
    for k in range(1, 15):
        p, r, t, b, _ = c.en(c.largo[-1] * k / 15)
        _pua(e, p - b * r * 0.85, -b - t * 0.45, r / 3.2)
    for k in range(-1, 2):
        _llama(e, c.p[0], (-0.35 + 0.55 * k, 1, -0.25 * k), 6.2 - 1.2 * abs(k), 1.15, 0.40, "cola", 0.6)
    for x in (8.4, -10.4):
        e.pisos((x, -4.2, 0.8), np.eye(3), redondo(1.15, 6), [(0, 0, 1, 0), (1.3, 0, 1, 0)], "oro")
        e.forma(e.bola((x, -19.2, 0.8), 1.15), "oro", 24)
    r = e.tallar({**PALETA, "cola": dict(CARTON, pinta=llama((246, 176, 74), (236, 84, 56), c.p[0], 6.0), parejo=0.6)})

    def piel(u, v, P):
        cual = ((P[..., None, :] - c.p) ** 2).sum(-1).argmin(-1)
        q = P - c.p[cual]
        return escamas(np.arctan2((q * c.l[cual]).sum(-1), -(q * c.b[cual]).sum(-1)) * 4 / np.pi, (c.largo[-1] - c.largo[cual] - (q * c.t[cual]).sum(-1)) / 0.84, P, 1.8).reshape(P.shape)

    de = np.linspace(0, len(c.p) - 1, 17).round().astype(int)
    r.tubo(c.p[de], c.r[de], dict(CARTON, pinta=piel), 8, "")
    for x in (8.4, -10.4):
        r.tronco((x, -19, 0.8), (x, 1, 0.8), 0.62, 0.62, dict(c=(1, 1, 1), brillo=0.1, pinta=lambda u, v, P: madera(P.reshape(-1, 3), None).reshape(P.shape)), 6, "")
    l.caras += descontar(r, (0, 1, 0)).caras
    return l


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = montar("dragon_papel", 2, 1.5, 2.0, HUESOS, molde)
    # Volando no para quieta: cabecea, mastica el aire y, de vez en cuando, castañetea.
    f.marcha("reposo", 5.0, rumbo="quieto", claves=[
        (0, {"mandibula": (0, 0, 0), "cabeza": (0, 0, 0)}),
        (0.16, {"mandibula": (-9, 0, 0), "cabeza": (4, 0, 0)}),
        (0.36, {"mandibula": (7, 0, 0), "cabeza": (-3, 0, 0)}),
        (0.52, {"mandibula": (-8, 0, 0), "cabeza": (1, 0, 0)}),
        (0.60, {"mandibula": (11, 0, 0)}, "golpe"),
        (0.66, {"mandibula": (-6, 0, 0)}),
        (0.72, {"mandibula": (11, 0, 0), "cabeza": (-2, 0, 0)}, "golpe"),
        (1, {"mandibula": (0, 0, 0), "cabeza": (0, 0, 0)}),
    ])
    # Lo mismo cuando avanza, que es casi siempre: el vuelo no cambia lo que hace con la boca.
    f.marcha("vuelo", 320, 3.0, claves=[(t, dict(q), *c) for t, q, *c in f.marchas[0]["claves"]])
    for h, canal, cuanto, hz, fase in (("cabeza", "gz", 3.5, 0.34, 0), ("cabeza", "gy", 3.0, 0.43, 0.3), ("melena", "gx", 3.0, 0.9, 0), ("melena", "gz", 2.4, 0.63, 0.2), ("melena", "t", 0.018, 0.9, 0.3)):
        f.onda(h, canal, cuanto, hz, fase)
    for k, s in LADOS:
        for canal, cuanto, hz, fase in (("gy", 9 * s, 0.85, 0), ("gz", 8 * s, 0.85, 0.27), ("gx", 5, 1.37, 0.1)):
            f.onda(f"bigote{k}", canal, cuanto, hz, fase + 0.13 * k)
        f.onda(f"oreja{k}", "gz", 7 * s, 1.1, 0.07 * k).onda(f"oreja{k}", "gy", 6 * s, 1.1, 0.25 + 0.07 * k)
        f.muelle(f"bigote{k}", "gy", giro=-12, tope=18).muelle(f"oreja{k}", "gz", 60, 6, sube=-5 * s, tope=22)
    # El morro va hacia donde vuela: arriba al subir y abajo al bajar. En las curvas se tumba hacia dentro.
    f.muelle("raiz", "gx", 60, 13, sube=9, tope=46).muelle("raiz", "gz", 46, 11, giro=14, tope=24).muelle("melena", "gz", giro=8, tope=12)
    tiembla = [(0.40 + 0.05 * k, {"mandibula": (-26 + 4 * (k % 2), 0, 0), "cabeza": dict(giro=(21 - 0.7 * k, 0, 2.2 * (-1) ** k), sitio=(0, 0.5, -0.9)), "melena": dict(giro=(7, 0, 0), talla=1.11 - 0.02 * (k % 2)), "oreja0": (0, 0, 16 + 6 * (-1) ** k), "oreja1": (0, 0, -16 + 6 * (-1) ** k)}) for k in range(9)]
    f.gesto("ruge", [
        (0, {}),
        (0.20, {"cabeza": dict(giro=(-13, 0, 0), sitio=(0, -0.3, 0.9)), "mandibula": (14, 0, 0), "melena": dict(giro=(-6, 0, 0), talla=0.93), "bigote0": (0, -16, -10), "bigote1": (0, 16, 10), "oreja0": (0, 0, -18), "oreja1": (0, 0, 18)}, "frena"),
        (0.35, {"cabeza": dict(giro=(22, 0, 0), sitio=(0, 0.6, -1.1)), "mandibula": (-26, 0, 0), "melena": dict(giro=(7, 0, 0), talla=1.12), "bigote0": (-6, 24, 20), "bigote1": (-6, -24, -20), "oreja0": (0, 0, 20), "oreja1": (0, 0, -20)}, "golpe"),
        *tiembla,
        (0.86, {"bigote0": (4, 8, 12), "bigote1": (4, -8, -12)}),
        (0.98, {"cabeza": dict(giro=(-5, 0, 0), sitio=(0, 0, 0.3)), "mandibula": (10, 0, 0), "melena": dict(giro=(-3, 0, 0), talla=0.97), "bigote0": (0, -6, -5), "bigote1": (0, 6, 5), "oreja0": (0, 0, -5), "oreja1": (0, 0, 5)}),
        (1.2, {"cabeza": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "mandibula": (0, 0, 0), "melena": dict(giro=(0, 0, 0), talla=1), **{h: (0, 0, 0) for h in ("bigote0", "bigote1", "oreja0", "oreja1")}}, "rebota"),
    ], marcas={"golpe": 0.35})
    return f
