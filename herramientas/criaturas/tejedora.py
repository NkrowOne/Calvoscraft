"""La Tejedora: la araña gigante de la noche de caza. Coraza añil con filos de oro, vientre de terciopelo con galones, púas de hueso y patas peludas. Nunca está quieta del todo: siempre tiene algo entre los palpos."""
import numpy as np

from criaturas.criatura import junta, montar, quieta
from criaturas.pelaje import hebras, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, flecos, redondo
from escultor import giro
from generar_fieras import peana
from liso import unitario

#: Con qué nombre se guarda su trofeo de la noche de caza.
TROFEO = "arana"
ESCALA, ANCHO, ALTO = 1.7, 3.4, 2.9
TRONCO, VIENTRE = np.array((0, 21.0, 0)), np.array((0, 22.0, 8))
LADOS = (1, -1)  # el 0, el derecho, y el 1, el izquierdo
#: De la cadera a la rodilla, al tobillo, a la muñeca y a la punta del pie, con la pata hacia x positiva.
RODILLA, TOBILLO, TARSO, PIE = (np.array(q, float) for q in ((13, 11.5, 0), (20, -1.5, 0), (23.6, -13, 0), (25, -20.6, 0)))
#: pata -> dónde nace, los grados a los que sale y hacia dónde va. El primer número, de delante atrás; el segundo, el lado.
PATAS = {f"{k}{j}": (np.array((s * 7.0, 20.6, z)), a if s > 0 else 180 - a, giro(y=a if s > 0 else 180 - a) @ (1.0, 0, 0)) for k, (z, a) in enumerate(((-6, 48), (-2, 17), (2, -15), (6, -46))) for j, s in enumerate(LADOS)}
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", TRONCO),
    "abdomen": ("tronco", VIENTRE),
    **{h: v for j, s in enumerate(LADOS) for h, v in {
        f"quelicero{j}": ("tronco", TRONCO + (s * 2.9, -2.4, -13)), f"palpo{j}": ("tronco", TRONCO + (s * 6, -1.6, -11)),
        f"mano{j}": (f"palpo{j}", TRONCO + (s * 9.2, -1.2, -17)), f"dedo{j}": (f"mano{j}", TRONCO + (s * 7.6, -8, -20))}.items()},
    **{h: v for n, (c, _, _) in PATAS.items() for h, v in {f"cadera{n}": ("tronco", c), f"femur{n}": (f"cadera{n}", c), f"tibia{n}": (f"femur{n}", c + RODILLA), f"punta{n}": (f"tibia{n}", c + PIE)}.items()},
}
REPOSOS = {f"cadera{n}": (0, a, 0) for n, (_, a, _) in PATAS.items()}
CAMARA = dict(CENTRO=(0, 17, 0), ZOOM=5.2, MEDIDA=(520, 380))
CENTRO, ZOOM, MEDIDA = CAMARA.values()


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
NOCHE, MARFIL, TINTA = ((0.15, (50, 43, 84)), (0.5, (70, 61, 114)), (0.85, (100, 89, 152))), (244, 233, 206), (30, 24, 52)
#: Los ojos: dónde están los del lado derecho y su radio.
OJOS = (((2.7, 22.6, -15.9), 2.25), ((5.5, 24.3, -13.7), 1.5), ((2.1, 26.4, -13.9), 1.15), ((6.5, 21.0, -13.3), 1.05))
#: La panza: su centro, sus radios y lo que se inclina.
PANZA, RADIOS, CAIDA = np.array((0, 25.4, 20.3)), np.array((12.4, 11.2, 14.2)), giro(x=-12)
#: Las púas del lado derecho: hacia dónde salen desde el centro de la panza, lo que miden y su radio.
PUAS = (((0.62, 0.66, -0.62), 6.4, 1.5), ((0.72, 0.74, -0.16), 7.6, 1.75), ((0.72, 0.70, 0.30), 6.8, 1.6), ((0.60, 0.56, 0.70), 5.0, 1.3))

#: Los ocelos del costado, que de lejos parecen más ojos: hacia dónde quedan y su radio.
OCELOS = (((0.95, 0.26, -0.40), 1.6), ((0.95, 0.24, 0.07), 1.9), ((0.84, 0.22, 0.52), 1.6), ((0.42, 0.30, 0.90), 1.35))


def _oro(P, s=51):
    return tonos(ruido(P, 1.9, 3, s), (0.2, (196, 126, 34)), (0.5, (232, 168, 54)), (0.85, (255, 210, 104)))


def _sobre(v):
    """El punto de la panza que queda en esa dirección y hacia dónde mira ahí."""
    v = unitario(v)
    return PANZA + CAIDA @ (RADIOS * v), unitario(CAIDA @ (v / RADIOS))


def _filete(c, oro, d, ancho, orla=0.5):
    """Una raya de oro con el borde oscuro. @param d lo que hay de cada punto a su centro"""
    return tono(tono(c, TINTA, suave(ancho + orla + 0.15, ancho + orla - 0.15, d)), oro, suave(ancho + 0.1, ancho - 0.1, d))


def coraza(P, N):
    """El dorso, con surcos que van del centro a cada pata, un filo de oro alrededor y una uve hasta los ojos."""
    x, _, z = (P - TRONCO).T
    a = np.abs(x)
    c = tonos(0.72 * hebras(P, (0, 0.25, 1), 0.7, 4.0, 52) + 0.30 * ruido(P, 5.0, 2, 53), *NOCHE)
    r, vuelta = np.hypot(x / 9.0, (z - 0.6) / 9.0), np.degrees(np.arctan2(a, -(z - 1.5)))
    surco = np.min([np.abs(vuelta - w) for w in (62, 88, 114, 142)], 0) * r * 0.16
    c = tono(c, c * 0.62, suave(0.62, 0.2, surco) * suave(0.16, 0.30, r) * suave(0.95, 0.80, r) * (z > -6))
    arriba = N[..., 1] > 0.12
    c = np.where((arriba & (z > -7.2))[..., None], _filete(c, _oro(P), np.abs(r - 0.90) * 8.6, 0.55), c)
    uve = np.hypot(np.maximum(np.maximum(z - 1.5, -13.4 - z), 0), a - 0.5 - 3.9 * np.clip((1.5 - z) / 15, 0, 1) ** 1.3)
    c = np.where((arriba & (z < 3))[..., None], _filete(c, _oro(P), uve, 0.42), c)
    cerca = np.min([np.linalg.norm(P - np.array(q) * (np.sign(x)[:, None] * (1, 0, 0) + (0, 1, 1)), axis=-1) - k for q, k in OJOS], 0)
    return tono(c, TINTA, suave(0.85, 0.45, cerca))


def terciopelo(P, N):
    """El vientre: galones de oro y una cinta de marfil festoneada que se van afilando hacia atrás; cada púa, con su aro. Por debajo, un reloj de arena."""
    x, y, z = ((P - PANZA) @ CAIDA).T
    a, arriba = np.abs(x), y > -1.5
    c = tonos(0.62 * hebras(P, (0, -0.35, 1), 0.55, 3.4, 54) + 0.42 * ruido(P, 5.5, 2, 55), *NOCHE)
    c = tono(c, c * (1.10, 1.06, 1.12), suave(0.0, -0.8, N[..., 1]))
    ancho = np.sqrt(np.clip(1 - (z / 14.6) ** 2, 0, 1)) * 9.6
    paso, k = 5.4, np.clip(a / np.maximum(ancho, 0.1), 0, 1.2)
    galon = np.abs((z + 0.80 * a + 1.2) % paso - paso / 2)
    c = np.where((arriba & (z > -12.5))[..., None], _filete(c, _oro(P), galon + 9 * np.maximum(k - 0.96, 0), np.maximum(1.05 * np.sqrt(np.clip(1.02 - k, 0, 1)), 0)), c)
    cinta = a - (0.55 + (1.55 - 0.045 * (z + 12)) * (0.5 + 0.5 * np.cos(2 * np.pi * (z + 1.2) / paso)))
    dentro = arriba & (np.abs(z) < 12.6)
    c = np.where(dentro[..., None], tono(tono(c, TINTA, suave(0.75, 0.45, cinta)), np.array(MARFIL) * (0.90 + 0.14 * ruido(P, 1.4, 2, 56))[..., None], suave(0.12, -0.12, cinta)), c)
    lejos = lambda v: np.linalg.norm(np.stack((a, P[..., 1], P[..., 2]), -1) - _sobre(v)[0], axis=-1)
    for v, _, r in PUAS:
        c = _filete(c, _oro(P), np.abs(lejos(v) - r - 0.75), 0.42)
    for v, r in OCELOS:
        d = lejos(v) / r
        c = tono(c, tonos(d, (0.0, (255, 226, 130)), (0.34, (240, 140, 34)), (0.5, TINTA), (0.62, TINTA), (0.70, MARFIL), (0.86, MARFIL), (0.95, TINTA)), suave(1.12, 1.02, d))
    onda = np.abs(np.sin(np.pi * (z + 1.2) / paso))
    c = np.where((a > 4)[..., None], _filete(c, _oro(P), np.abs(y + 2.0 + 2.2 * onda) + 3 * np.maximum(z - 11.6, 0), 0.42), c)
    gota = np.hypot((z + 1.2) % paso - paso / 2, np.where(y > -5.8, 0.62, 1.1) * (y + 5.8)) - 0.85
    c = np.where(((a > 5) & (np.abs(z + 0.5) < 9.5))[..., None], tono(tono(c, TINTA, suave(0.65, 0.35, gota)), MARFIL, suave(0.12, -0.12, gota)), c)
    reloj = np.maximum(a - 0.35 - 0.46 * np.abs(z + 1.5), np.abs(z + 1.5) - 4.6)
    return np.where((y < -6)[..., None], tono(tono(c, TINTA, suave(0.7, 0.4, reloj)), (226, 84, 38), suave(0.12, -0.12, reloj)), c)


def _anillos(P, d, donde):
    """Pelo corto peinado hacia la punta y aros de oro. @param d hacia dónde va la pata @param donde a qué altura de ella va cada uno y lo ancho que es, a cada lado"""
    t, c = P @ d, tonos(0.78 * hebras(P, d, 0.6, 3.0, 57) + 0.26 * ruido(P, 4.0, 2, 58), *NOCHE)
    for a, ancho in donde:
        c = _filete(c, _oro(P), np.abs(t - a), ancho)
    return c


_HILO = {"femur": (np.zeros(3), RODILLA), "tibia": (RODILLA, TOBILLO), "metatarso": (TOBILLO, TARSO)}


def _pata(cual, *donde):
    """@param donde a qué parte de ese tramo, de 0 a 1, va cada aro y la mitad de lo que mide"""
    a, b = _HILO[cual]
    d, largo = unitario(b - a), np.linalg.norm(b - a)
    return lambda P, N: _anillos(P - PATAS["00"][0] - a, d, [(t * largo, w) for t, w in donde])


def quitina(P, N):
    return tonos(0.8 * ruido(P, (1.2, 3.0, 1.8), 3, 59) + 0.1 * N[..., 1], (0.15, (40, 34, 66)), (0.55, (58, 50, 94)), (0.9, (88, 78, 134)))


def colmillera(P, N):
    """Los quelíceros: pelo peinado hacia los colmillos, un aro y un galón de oro por delante."""
    x, y, _ = P.T
    a = np.abs(x) - 3.2
    c = tonos(0.78 * hebras(P, (0, -0.8, -0.6), 0.6, 3.0, 61) + 0.26 * ruido(P, 3.0, 2, 62), *NOCHE)
    return _filete(_filete(c, _oro(P), np.abs(y - 19.0 + 0.10 * P[..., 2] + 1.7 + 0.55 * np.abs(a)), 0.45), _oro(P), np.abs(y - 15.9 + 0.55 * np.abs(a)), 0.32)


def marfil(P, N):
    return tonos(ruido(P, (1.0, 2.6, 1.0), 2, 60), (0.15, (204, 182, 138)), (0.5, (238, 224, 190)), (0.85, (255, 249, 230)))


def ojo(P, N):
    """Ámbar encendido: más claro en el centro, oscuro por el borde y con un brillo."""
    k = N @ unitario((0, 0.12, -1))
    c = tonos(k, (0.0, (146, 52, 10)), (0.45, (224, 112, 16)), (0.78, (255, 178, 44)), (0.97, (255, 226, 120)))
    return tono(c, (255, 252, 230), suave(0.90, 0.95, N @ unitario((-0.35, 0.55, -0.75))))


PELO = dict(brillo=0.10, filo=0.22, parejo=0.42)
PALETA = {
    "coraza": dict(c=(1, 1, 1), pinta=coraza, bulto=lambda P: 0.16 * hebras(P, (0, 0.25, 1), 0.7, 4.0, 52), brillo=0.26, filo=0.25, parejo=0.35),
    "vientre": dict(c=(1, 1, 1), pinta=terciopelo, bulto=lambda P: 0.22 * hebras(P, (0, -0.35, 1), 0.55, 3.4, 54), **PELO),
    "femur": dict(c=(1, 1, 1), pinta=_pata("femur", (0.24, 0.55), (0.80, 1.0)), **PELO),
    "tibia": dict(c=(1, 1, 1), pinta=_pata("tibia", (0.40, 0.9), (0.78, 0.5)), **PELO),
    "metatarso": dict(c=(1, 1, 1), pinta=_pata("metatarso", (0.45, 0.8),), **PELO),
    "colmillera": dict(c=(1, 1, 1), pinta=colmillera, **PELO),
    "quitina": dict(c=(1, 1, 1), pinta=quitina, brillo=0.34, filo=0.3, parejo=0.35),
    "garra": dict(c=(1, 1, 1), pinta=lambda P, N: quitina(P, N) * 0.72, brillo=0.4, filo=0.35, parejo=0.35),
    "oro": dict(c=(1, 1, 1), pinta=lambda P, N: _oro(P), brillo=0.34, filo=0.4, parejo=0.4),
    "hueso": dict(c=(1, 1, 1), pinta=marfil, brillo=0.2, filo=0.3, parejo=0.5),
    "ojo": dict(c=(1, 1, 1), pinta=ojo, luz=True),
}


def cerda(alto, hebra):
    """El pelo suelto: oscuro en la raíz y dorado en la punta."""
    return tonos(alto + 0.35 * (hebra - 0.5), (0.0, (58, 50, 96)), (0.55, (98, 86, 146)), (1.0, (214, 168, 96)))


# --- Esculpir ------------------------------------------------------------------------------------------------------------------------
def tramo(e, a, b, radios, material, n=6, arco=0.0):
    """Un trozo de pata con aristas, que engorda y se afila. @param radios (parte de 0 a 1, radio)… @param arco lo que se comba hacia arriba"""
    a, b = np.array(a, float), np.array(b, float)
    d, largo = unitario(b - a), np.linalg.norm(b - a)
    w = np.array((0, 0, 1.0) if abs(d[2]) < 0.5 else (0, 1.0, 0))
    w = unitario(w - d * (w @ d))
    e.pisos(a, np.stack((np.cross(d, w), d, w), 1), redondo(1, n, 180 / n), [(t * largo, 0, r, (-arco * np.sin(np.pi * t), 0)) for t, r in radios], material)


def codo(e, p, antes, despues, r, n=7):
    """La pieza de oro que une dos tramos: un tonel con aristas, en la dirección que queda entre los dos."""
    d = unitario(unitario(antes) + unitario(despues))
    tramo(e, np.array(p) - d * r * 0.95, np.array(p) + d * r * 0.95, ((0, r * 0.66), (0.28, r), (0.72, r), (1, r * 0.66)), "oro", n)


def tronco(m, pon, px, basta):
    e = Redonda(((-14, 9, -23), (14, 36, 15)), 0.5, px, basta)
    e.forma(e.cojin((0, 19.4, -0.5), (8.3, 4.4, 9.4), 2.5), "quitina", 60, abierta=True)
    lomo = e.unir(e.cojin((0, 21.8, 0.6), (9.4, 5.0, 9.6), 2.3), e.cojin((0, 22.6, -9.6), (6.9, 5.4, 6.8), 2.5), 2.2)
    e.forma(np.maximum(lomo, 19.4 - e.p[..., 1]), "coraza", 170)
    for s in LADOS:  # de donde salen las patas
        bolas = [e.bola(PATAS[f"{k}{j}"][0] + PATAS[f"{k}{j}"][2] * 1.4, 2.7) for k in range(4) for j in (LADOS.index(s),)]
        caderas = bolas[0]
        for q in bolas[1:]:
            caderas = e.unir(caderas, q, 0.6)
        e.forma(caderas, "quitina", 56)
        # El ceño.
        e.forma(e.cojin((s * 3.6, 25.0, -15.6), (3.1, 0.85, 1.7), 2.4, giro(x=20, y=s * -24, z=s * 24)), "quitina", 26)
        for c, r in OJOS:
            e.forma(e.bola(np.array(c) * (s, 1, 1), r), "ojo", 30 if r > 2 else 14)
    for k, (z, h) in enumerate(((-7.6, 2.6), (-4.2, 3.8), (-0.6, 5.0), (3.0, 4.4), (6.2, 3.2))):  # la cresta
        y = np.interp(z, (-8, -3, 1, 7), (27.0, 26.4, 26.6, 25.4))
        e.pua((0, y, z), (0, 1, 0.42), [(-0.75, -1.5), (0.75, -1.5), (1.0, 0.3), (0, 1.7), (-1.0, 0.3)], h, "oro", (0, -1.0), arriba=(0, 0, -1), pisos=((0.0, 1.0), (0.5, 0.66), (1.0, 0.12)))

    def pelo(l):
        for s in LADOS:
            borde = [(s * 9.3 * np.sin(np.radians(a)), 20.9, 0.6 - 9.5 * np.cos(np.radians(a))) for a in (52, 80, 100, 128, 158)]
            for i in range(0, 4, 2):
                flecos(l, borde[i:i + 3], (s * 0.75, -0.55, 0.15 * i), 2.7, cerda, mechon=1.8, echado=0.25, raiz=0.1, semilla=60 + i, hondo=0.2)

    pon("tronco", e, pelo)


def abdomen(m, pon, px, basta):
    e = Redonda(((-19, 9, 3), (19, 48, 42)), 0.5, px, basta)
    e.forma(e.tubo([(0, 21.0, 5), (0, 22.0, 10)], (2.9, 4.0)), "quitina", 24, abierta=True)
    panza = e.unir(e.bola(PANZA, tuple(RADIOS), CAIDA), e.bola((0, 23.0, 30.6), (5.6, 5.0, 5.6)), 4)
    e.forma(panza, "vientre", 210)
    for s in LADOS:
        for v, largo, r in PUAS:
            p, n = _sobre(v)
            e.pua(p * (s, 1, 1), unitario(n + (0.10, 0.35, 0.20)) * (s, 1, 1), redondo(r, 5 if r < 1.5 else 6), largo, "hueso", (0, -largo * 0.34), arriba=(0, 0, -1), pisos=((0.0, 1.0), (0.40, 0.74), (0.75, 0.42), (1.0, 0.08)))
        # Por donde hila.
        for y, x, r, largo in ((23.6, 1.7, 1.35, 3.6), (21.4, 1.3, 1.0, 2.8)):
            e.pua((s * x, y, 35.2), (s * 0.20, -0.22, 1), redondo(r, 5), largo, "oro", arriba=(0, 1, 0), pisos=((0.0, 1.0), (1.0, 0.45)))

    def pelo(l):
        for s in LADOS:
            for i, (v, _, r) in enumerate(() if basta else PUAS):  # un mechón en la raíz de cada púa
                p, n = _sobre(v)
                p, n, d = p * (s, 1, 1), n * (s, 1, 1), unitario(np.cross(n * (s, 1, 1), (0, 0, 1)) * (s, 1, 1))
                q = p + (0, 0, r + 0.9)
                flecos(l, [q - d * 1.7, q + d * 1.7], unitario(n + (0, 0, 0.9)), 2.6, cerda, mechon=1.6, raiz=0.08, semilla=70 + i, hondo=0.2)
        for a in (-45, 45, 180) if basta else (-50, -17, 17, 50, 130, 180, 230):  # y una gorguera alrededor de la hilera
            a = np.radians(a)
            c, lado = np.array((np.sin(a) * 4.9, 22.6 + np.cos(a) * 4.4, 33.0)), np.array((np.cos(a), -np.sin(a), 0))
            flecos(l, [c - lado * 1.6, c + lado * 1.6], (np.sin(a) * 0.55, np.cos(a) * 0.55, 0.9), 3.0, cerda, mechon=1.6, raiz=0.08, semilla=round(a * 9) + 90, hondo=0.2)

    pon("abdomen", e, pelo)


def boca(m, pon, px, basta):
    """Los quelíceros, con sus colmillos, y los palpos: los de la derecha; los otros son los mismos en un espejo."""
    e = Redonda(((-3, 1, -24), (10, 24, -7)), 0.4, px, basta)
    e.forma(e.unir(e.hueso((2.9, 19.4, -13.4), (3.3, 15.4, -16.6), 2.9, 2.5), e.bola((3.5, 17.0, -16.4), (2.5, 2.9, 2.2)), 1.0), "colmillera", 56)
    e.pua((3.2, 14.0, -17.0), (-0.02, -1, -0.10), redondo(1.55, 6), 8.4, "hueso", (-1.5, -2.9), arriba=(0, 0, -1), pisos=((0.0, 1.0), (0.3, 0.88), (0.65, 0.58), (1.0, 0.08)))
    tramo(e, (3.3, 14.9, -16.85), (3.25, 13.1, -16.95), ((0, 2.1), (0.35, 2.3), (0.7, 2.2), (1, 1.6)), "oro", 8)

    def pelo(l):
        flecos(l, [(1.6, 15.4, -18.6), (5.0, 15.6, -18.1)], (0.05, -1, -0.42), 2.6, cerda, mechon=1.6, raiz=0.08, semilla=80, hondo=0.2)
        flecos(l, [(5.8, 15.0, -17.4), (5.7, 15.8, -14.0)], (0.45, -1, 0), 2.4, cerda, mechon=1.6, raiz=0.08, semilla=81, hondo=0.2)

    pon("quelicero0", e, pelo)
    a, b, c = (TRONCO + q for q in ((6, -1.6, -11), (9.2, -1.2, -17), (7.6, -8, -20)))
    e = Redonda(((2, 13, -24), (15, 26, -6)), 0.4, px, basta)
    tramo(e, a - (0.6, 0, -1.2), b, ((0, 1.5), (0.35, 2.0), (1, 1.5)), "quitina")
    codo(e, b, b - a, c - b, 2.1)
    pon("palpo0", e)
    e = Redonda(((2, 7, -27), (15, 25, -12)), 0.4, px, basta)
    tramo(e, b, c + (0.2, 1.0, 0.5), ((0, 1.2), (0.45, 1.75), (1, 1.2)), "quitina")
    e.pua(c + (0.2, 1.2, 0.5), c - b, redondo(0.95, 5), 2.2, "hueso", (0, -0.6), pisos=((0.0, 1.0), (1.0, 0.12)))
    pon("mano0", e, lambda l: flecos(l, [b + (0.5, -1.0, -1.6), c + (0.5, 2.4, -1.3)], (0.3, -0.45, -1), 1.9, cerda, mechon=1.6, raiz=0.08, semilla=83, hondo=0.2))
    for h in ("quelicero", "palpo", "mano"):
        m.espeja(h + "1", h + "0", HUESOS[h + "1"][1])


def zancas(m, pon, px, basta):
    """Una pata, y las otras siete, iguales: por eso lleva pocas caras."""
    o = PATAS["00"][0]
    d = unitario(RODILLA)
    fuera = np.array((-d[1], d[0], 0))
    e = Redonda((o - (6, 6, 7), o + (20, 22, 7)), 0.45, px, basta)
    tramo(e, o - d, o + RODILLA, ((0, 1.9), (0.14, 2.7), (0.55, 3.0), (0.90, 2.2), (1, 1.8)), "femur", arco=0.9)
    codo(e, o + RODILLA, d, TOBILLO - RODILLA, 2.6)
    e.pua(o + RODILLA + fuera * 1.4 + d * 0.6, fuera + d * 0.85, redondo(1.15, 5), 5.0, "hueso", (0, 0.9), arriba=-d, pisos=((0.0, 1.0), (0.5, 0.62), (1.0, 0.08)))
    e.pua(o + d * 7.4 + fuera * 3.0, fuera + d * 0.5, redondo(0.95, 5), 3.3, "hueso", (0, 0.4), arriba=-d, pisos=((0.0, 1.0), (1.0, 0.10)))

    def pelo(l, a, b, lado, r, alto, s, cuantos=(-1, 1)):
        for k in cuantos:
            z = np.array((0, 0, k * r * 0.62))
            flecos(l, [a + lado * r * 0.72 + z, b + lado * r * 0.72 + z], unitario(lado + unitario(b - a) * 0.7 + (0, 0, k * 0.55)), lambda t: alto * (0.75 + 0.5 * np.sin(np.pi * np.clip(t, 0, 1))), cerda, mechon=1.7, echado=0.35, raiz=0.05, semilla=s + k, hondo=0.2)

    def femur(l):
        pelo(l, o + d * 2.4, o + d * 13.6, fuera, 2.9, 2.2, 84)
        pelo(l, o + d * 4.0, o + d * 13.0, -fuera, 2.8, 2.0, 88, (0,))

    pon("femur00", e, femur)
    e = Redonda((o + (7, -23, -7), o + (30, 16, 7)), 0.45, px, basta)
    d1, d2 = unitario(TOBILLO - RODILLA), unitario(TARSO - TOBILLO)
    n1, n2 = np.array((-d1[1], d1[0], 0)), np.array((-d2[1], d2[0], 0))
    tramo(e, o + RODILLA, o + TOBILLO, ((0, 1.6), (0.18, 2.3), (0.50, 2.4), (0.92, 1.7), (1, 1.4)), "tibia", arco=-0.6)
    tramo(e, o + TOBILLO - d2 * 1.2, o + TARSO, ((0, 1.25), (0.22, 1.65), (1, 1.05)), "metatarso")
    tramo(e, o + TARSO - unitario(PIE - TARSO) * 0.8, o + PIE, ((0, 1.0), (0.30, 1.2), (1, 0.22)), "garra", 5)
    for p, n, h in ((RODILLA + d1 * 6.6 + n1 * 2.1, n1 + d1 * 0.55, 3.4), (TOBILLO + d2 * 2.6 + n2 * 1.4, n2 + d2 * 0.6, 2.9)):
        e.pua(o + p, n, redondo(0.9, 5), h, "hueso", (0, 0.4), arriba=-d1, pisos=((0.0, 1.0), (1.0, 0.10)))

    def tibia(l):
        pelo(l, o + RODILLA + d1 * 2.4, o + RODILLA + d1 * 13.6, n1, 2.2, 2.1, 92)
        pelo(l, o + TOBILLO + d2 * 0.6, o + TOBILLO + d2 * 10.6, n2, 1.4, 1.7, 96, (0,))
        pelo(l, o + RODILLA + d1 * 3.0, o + RODILLA + d1 * 13.0, -n1, 2.2, 1.8, 99, (0,))

    pon("tibia00", e, tibia)
    for n in PATAS:
        if n != "00":
            for h in ("femur", "tibia"):
                m.repite(h + n, h + "00", PATAS[n][0] - o, HUESOS[h + n][1])


def esculpir(basta=False):
    """@param basta con menos caras y menos dibujo, para el trofeo"""
    m, px = Redondas({}), 1.3 if basta else 2.0
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    for parte in (tronco, abdomen, boca, zancas):
        parte(m, pon, px, basta)
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def patas(sube, dobla, cuales=PATAS):
    """Las patas en el aire. @param sube, dobla los grados que se levantan desde la cadera y que se abren por la rodilla, o una función de la pata"""
    return {h + n: (0, 0, g(n) if callable(g) else g) for n in cuales for h, g in (("femur", sube), ("tibia", dobla))}


def firmes(y=0.0, gx=0.0, gz=0.0, cuales=PATAS):
    """Las mismas patas, sin que se despeguen del suelo ni lo atraviesen cuando el tronco se mueve así y nadie las planta."""
    sale = {}
    for n in cuales:
        x, _, z = PATAS[n][0] - TRONCO + PATAS[n][2] * PIE[0]
        sale["femur" + n] = (0, 0, -(y * 57.3 - z * gx + x * gz) / PIE[0])
    return sale


def figura(molde):
    f = montar("tejedora", ESCALA, ANCHO, ALTO, HUESOS, molde, reposos=REPOSOS)
    for n in PATAS:
        f.pata(f"punta{n}", f"femur{n}", f"tibia{n}", dobla=(0, 1, 0))
    for j in "01":
        f.pata(f"dedo{j}", f"palpo{j}", f"mano{j}", dobla=(0, 1, 0), planta=False)
    f.mira("tronco", 0.35, 14, 20)
    f.muelle("abdomen", "gx", 60, 5, frente=-1.6, sube=3.5, tope=22).muelle("abdomen", "gy", 50, 5, giro=-9, lado=-2, tope=20)
    f.onda("abdomen", "t", 0.018, 0.42).onda("quelicero0", "gz", 3, 0.9, 0.0, "quieto").onda("quelicero1", "gz", 3, 0.9, 0.5, "quieto")
    nada = {h: (0, 0, 0) for h in ("abdomen", "quelicero0", "quelicero1", "@dedo0", "@dedo1")}
    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    abre = lambda a, x=0.0: {"quelicero0": (x, 0, a), "quelicero1": (x, 0, -a)}
    vientre = lambda gx=0.0, gy=0.0, y=0.0, z=0.0: {"abdomen": dict(giro=(gx, gy, 0), sitio=(0, y, z))}
    quietas = {f"@punta{n}": (0, 0, 0) for n in PATAS}

    def con(postura, x=0.0, y=0.0, z=0.0):
        """Con los palpos siguiendo al tronco: si no, al echarse encima se quedan atrás y se doblan de golpe. @param x, y, z lo que además se apartan hacia fuera, arriba y atrás"""
        q, sale = postura["tronco"], {}
        for j, s in enumerate(LADOS):
            dedo = HUESOS[f"dedo{j}"][1]
            sale[f"@dedo{j}"] = tuple(giro(*q["giro"]) @ (dedo + (s * x, y, z) - TRONCO) + TRONCO + q["sitio"] - dedo)
        return {**postura, **sale}

    # Teje: un palpo pasa por encima del otro una y otra vez.
    def teje(t0, t1, veces):
        sale = []
        for i in range(veces * 2 + 1):
            t, s = t0 + (t1 - t0) * i / (veces * 2), 1 if i % 2 else -1
            sale.append((t, {"@dedo0": (-5.0, 4.6, -1.6) if s > 0 else (-1.4, 1.8, -0.6), "@dedo1": (1.4, 1.8, -0.6) if s > 0 else (5.0, 4.6, -1.6)}))
        return sale

    f.marcha("reposo", 7.2, rumbo="quieto", claves=junta(
        [(0, {**c(), **vientre(), **nada, **quietas}), (0.20, c(-0.9, 0.3)), (0.38, c(0.1)), (0.44, {"@dedo0": (0, 0, 0), "@dedo1": (0, 0, 0)})], teje(0.04, 0.40, 5),
        # Tantea el suelo con una pata delantera.
        [(0.46, {"@punta00": (0, 0, 0)}), (0.51, {**c(-0.3, 0.6, 3, -0.5), "@punta00": (-2, 9, -4)}), (0.55, {"@punta00": (-3.5, 2.0, -6)}), (0.575, {"@punta00": (-3.5, 5.0, -5.4)}), (0.60, {"@punta00": (-3.5, 2.0, -6)}), (0.625, {"@punta00": (-3.5, 5.5, -5)}), (0.68, {**c(-0.8, 0.2), "@punta00": (0, 0, 0)}),
         # Y se rasca el vientre con una de atrás.
         (0.72, {**vientre(), "@punta31": (0, 0, 0)}), (0.76, vientre(-9, 6)), (0.80, {**vientre(-7, -7), "@punta31": (-3, 4, 2)}), (0.84, {**vientre(-10, 6), "@punta31": (0, 0, 0)}), (0.90, vientre(2)), (1, {**c(), **vientre(), **nada, **quietas})]))
    # Ocho patas en dos tandas, con una ola de detrás adelante.
    fase = {f"punta{k}{j}": (0.5 * ((k + j) % 2) + 0.055 * (3 - k)) % 1 for k in range(4) for j in range(2)}
    va = lambda y, s: {**c(y, 0, 0, 0.5 * s, 1.6 * s, 1.5 * s), "abdomen": (0, -3.5 * s, -2 * s)}
    f.marcha("paso", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.25, va(0.2, 0)), (0.5, va(-0.6, -1)), (0.75, va(0.2, 0)), (1, va(-0.6, 1))], alto=5.5, apoyo=0.62, punta=0)
    f.marcha("carrera", 28, 5.1, fase, [(0, va(-2.6, 1.3)), (0.25, va(-1.2, 0)), (0.5, va(-2.6, -1.3)), (0.75, va(-1.2, 0)), (1, va(-2.6, 1.3))], alto=7.5, apoyo=0.48, punta=0)
    f.marcha("gira", 46, 90, fase, [(0, va(-0.8, 1)), (0.5, va(-0.8, -1)), (1, va(-0.8, 1))], rumbo="giro", alto=5.5)
    f.marcha("lado", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.5, va(-0.6, -1)), (1, va(-0.6, 1))], rumbo="lado", alto=5.5, apoyo=0.62, punta=0)

    alza = lambda a, b=0.0: {"@punta00": (4 * a, 30 * a, 7 * a + b), "@punta01": (-4 * a, 30 * a, 7 * a - b), "@punta10": (5 * a, 17 * a, -6 * a - b), "@punta11": (-5 * a, 17 * a, -6 * a + b)}
    # Muerde: se echa encima y cierra los colmillos.
    f.gesto("muerde", [
        (0, {}), (0.13, con({**c(3.0, 4.5, 12), **abre(20, 26), **vientre(-10), "@punta00": (0, 11, 3), "@punta01": (0, 11, 3)}, 4, 5, 2), "frena"),
        (0.25, con({**c(-4.6, -9.5, -11), **abre(-5, -22), **vientre(8), "@punta00": (4, 0, -9), "@punta01": (-4, 0, -9), "@punta10": (3, 0, -5), "@punta11": (-3, 0, -5)}, -2, 0.5, -3.5), "golpe"),
        (0.36, con({**c(-5.0, -8.5, -8), **abre(8, -6)}, -3, -1, 0.5), "frena"), (0.44, con({**c(-4.0, -6.5, -6), **abre(-4, -16)}, -2, 0, -1)),
        (0.64, {**c(), **vientre(), **nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Avisa de que va a saltar: se planta en alto, enseña los colmillos y se agacha como un muelle.
    f.gesto("prepara", [
        (0, {}), (0.22, con({**c(4.5, 3.0, 24), **alza(1.0), **abre(26, 20), **vientre(-14)}, 4, 4, 1), "rebota"),
        *[(0.30 + 0.07 * i, {**alza(1.0, 2.4 * (-1) ** i), **abre(26 + 6 * (-1) ** i, 20)}) for i in range(5)],
        (0.80, con({**c(-9.5, 6.5, 7), **quietas, **abre(10), **vientre(2)}, 0, 2, 3), "golpe"), (1.0, con({**c(-10.4, 8.5, 10), **vientre(-3)}, 0, 2.5, 4))],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.4)
    # En el aire: patas atrás al despegar y abiertas al frente para caer encima.
    f.gesto("salta", [
        (0, {**c(-4, 0, 16), **patas(-18, 26), **abre(8)}), (0.12, {**c(2, 0, 30), **patas(lambda n: -46 if n[0] in "23" else -20, lambda n: 58 if n[0] in "23" else 40), **vientre(16)}, "frena"),
        (0.48, {**c(3, 0, 4), **patas(lambda n: 16 if n[0] in "01" else -24, lambda n: 26 if n[0] in "01" else 30), **vientre(-6), **abre(24, 10)}), (0.86, {**c(2, 0, -12), **patas(lambda n: 2 if n[0] in "01" else -8, lambda n: 16 if n[0] in "01" else 10), **vientre(-20), **abre(28, 20)}), (1.1, {**c(2, 0, -14), **patas(-4, 8)})],
        marcas={"cae": 1.0}, planta=False, entra=0.05, ondas=0, mirada=0)
    f.gesto("cae", [
        (0, {**c(-4, 0, -8), **patas(8, -6)}), (0.07, con({**c(-9.6, 0, 5), **vientre(4), **abre(-4), **{f"@punta{n}": tuple(d * 3.0) for n, (_, _, d) in PATAS.items()}}, 3, 2.5), "golpe"),
        (0.22, con({**c(-7.6, 0, 0), **vientre(-12)}, 1, 1.5), "frena"), (0.34, con(c(-8.2, 0, 2), 0.5, 1.5)), (0.52, con({**vientre(4), **c(-3)})), (0.72, {**c(), **vientre(), **nada, **quietas})], marcas={"golpe": 0.07}, entra=0.03, ondas=0, mirada=0.2)
    # Lanza la telaraña: agacha la cabeza, levanta el vientre como un escorpión y da el latigazo.
    f.gesto("teje", [
        (0, {}), (0.2, {**c(-2.5, 1.5, -6), **vientre(-30, 0, 0.8, 0.8), "@dedo0": (-3, 5, 2), "@dedo1": (3, 5, 2)}), (0.5, con({**c(-4.0, 3.5, -18), **vientre(-76, 0, 2.6, 2.6), **abre(10)}, -3, 3, 2), "frena"),
        *[(0.56 + 0.07 * i, vientre(-76 + 4 * (-1) ** i, 7 * (-1) ** i, 2.6, 2.6)) for i in range(5)], (0.90, con({**c(-2.0, 6.0, -12), **vientre(-62, 0, 2.0, 2.4)}, -3, 2, 3)),
        (1.0, con({**c(-3.4, -4.0, -20), **vientre(-87, 0, 3.0, 2.6), **abre(22)}, 3, 4, -2), "golpe"), (1.14, con({**c(-3.2, -2.5, -17), **vientre(-80, 0, 2.8, 2.6)}, 2, 3, -1), "frena"), (1.45, con({**c(-2, 0, -3), **vientre(-18, 0, 0.4, 0.4), **abre(0)})), (1.7, {**c(), **vientre(), **nada})],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.3)
    # Se alza sobre las patas de atrás y chilla; al caer, pisa con todas.
    f.gesto("ruge", [
        (0, {}), (0.28, con({**c(-5, 3, -6), **vientre(8), **quietas}, 0, 1, 2)), (0.60, con({**c(9.0, 9.0, 44), **alza(1.25), **abre(34, 30), **vientre(-30)}, 5, 2, 0), "rebota"),
        *[(0.70 + 0.075 * i, con({**c(9.0, 9.0, 44), **alza(1.25, 3.4 * (-1) ** i), **abre(34 + 8 * (-1) ** i, 30)}, 5, 2 + 2 * (-1) ** i, 0)) for i in range(8)],
        (1.34, con({**c(-6.4, -4, -5), **quietas, **abre(6), **vientre(9)}, 2, 2, -1), "golpe"), (1.5, con({**c(-5.0, -3, -3), **vientre(-6)}, 0.5, 1), "frena"), (1.8, {**c(), **vientre(), **nada, **quietas})],
        marcas={"golpe": 1.34}, ondas=0.2, mirada=0.3)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.8, 2.4, 5, 0, 3), **firmes(-1.8, 5, 3), **abre(16, 8), "abdomen": (-12, 7, 0)}, "frena"), (0.18, {**c(0.5, -0.5, -2, 0, -1), **firmes(0.5, -2, -1), "abdomen": (5, -3, 0), **abre(-3)}), (0.36, {**c(), **firmes(), "abdomen": (0, 0, 0), **abre(0)})], suma=True)
    # Cae de bruces, intenta levantarse y se vuelca de lado: las patas de abajo quedan tendidas y las de arriba se le cierran. No llega a darse la vuelta porque panza arriba no le daría la luz.
    vuelca = lambda gz, y=0.0, gx=0.0: {"raiz": dict(sitio=(0, y, 0), giro=(gx, 0, gz))}
    yace = lambda sube, cierra: patas(lambda n: (15.5, 25, 25.5, 16.5)[int(n[0])] if n[1] == "1" else sube, lambda n: 91 if n[1] == "1" else 10 - cierra * (60 if n[0] in "03" else 43))
    f.gesto("muere", [
        (0, {}), (0.12, {**c(3, 2, 22), **patas(lambda n: 30 if n[0] in "01" else 6 if n[0] == "2" else 20, lambda n: -20 if n[0] in "01" else 0), **abre(30, 20)}, "frena"), (0.42, {**c(-8, 0, 3, 0, 5), **patas(24, 26), **abre(4), **vientre()}, "golpe"), (0.58, {**c(-6, 0, 4, 0, -5), **patas(18, 12)}),
        (0.84, {**vuelca(0), **c(-4, 0, 4, 0, -7), **patas(lambda n: 6 if n[1] == "1" else 20, lambda n: 0 if n[1] == "1" else 10), **abre(14, 14)}), (0.94, {**c(-4.6, 0, 3, 0, -4)}), (1.04, {**vuelca(12), **c(-4, 0, 4, 0, -2), **yace(8, 0.1)}),
        (1.30, {**vuelca(58, -1.5), **c(), **yace(26, -0.2), **vientre(-4), **abre(10, 24), "palpo1": (0, 0, 42)}, "golpe"), (1.40, {**vuelca(53, -0.6), **yace(18, 0.1), **vientre(5)}, "frena"), (1.52, {**vuelca(58, -1.5), **yace(8, 0.2), **vientre()}, "golpe"),
        # Se cierra poco a poco; dos patas dan el último tirón.
        (1.95, {**yace(-14, 0.85), **abre(6, 10)}), (2.06, {**yace(-14, 0.85), **patas(18, -14, ("10", "20"))}, "frena"), (2.28, yace(-20, 0.95)), (2.5, {**vuelca(58, -1.5), **c(), **yace(-22, 1), **abre(3, 6)})],
        marcas={"golpe": 1.3}, planta=False, entra=0.06, ondas=0, mirada=0)
    return f


def trofeo():
    """Al acecho, sobre la peana de los trofeos de caza."""
    m = esculpir(True)
    return quieta(figura(m), m, escala=0.62, lugar=(0, 8.0, -1.0)).escultura(peana())
