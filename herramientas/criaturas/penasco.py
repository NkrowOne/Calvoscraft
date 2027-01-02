"""El Peñasco, la tortuga gigante de la noche de caza: un risco con patas. Lleva a cuestas un caparazón de placas de piedra, con picos, musgo, setas y cristales que dan luz, y los cuernos y la maza de las tortugas de hace un millón de años.

Las formas son las de redondas.py, sin escalones, y la piedra y la piel van pintadas como el pelo del Cerril, con sus vetas, sus grietas y sus escamas. Se mueve despacio y pesa: todo le llega un poco después, del caparazón a la punta de la cola."""
import numpy as np

from criaturas.criatura import junta, montar, quieta
from criaturas.pelaje import celdas, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, cristal, estampa, flecos
from escultor import giro, marco
from generar_fieras import peana
from liso import unitario

#: Con qué nombre se guarda su trofeo de la noche de caza.
TROFEO = "tortuga"
ESCALA, ANCHO, ALTO = 1.75, 3.4, 3.4
CAMARA = dict(CENTRO=(0, 18, -3), ZOOM=5.6, MEDIDA=(520, 400))
CENTRO, ZOOM, MEDIDA = CAMARA.values()
CIAN = (92, 222, 236)
#: pata -> dónde nace y los grados a los que mira. El primer número, delante o detrás; el segundo, el lado: 0, el derecho, y 1, el izquierdo.
PATAS = {f"{k // 2}{k % 2}": (np.array((x, 0, z), float), g) for k, (x, z, g) in enumerate(((14, -13, -16), (-14, -13, 16), (14, 13, -164), (-14, 13, 164)))}
HUESOS = {
    "raiz": (None, (0, 0, 0)), "tronco": ("raiz", (0, 13, 0)), "cuello": ("tronco", (0, 12.5, -15)), "cabeza": ("cuello", (0, 15, -25.5)), "mandibula": ("cabeza", (0, 12.6, -28.5)), "cola": ("tronco", (0, 11, 20.5)),
}
for n, (p, _) in PATAS.items():
    HUESOS |= {f"{h}{n}": (de + n * (de != "tronco"), p + (0, y, 0)) for h, de, y in (("cadera", "tronco", 13.5), ("muslo", "cadera", 13.5), ("pierna", "muslo", 8.1), ("pie", "pierna", 3.5))}
#: Hacia dónde mira cada pata. Lo gira la cadera y no el muslo: así, al doblarse, la rodilla no da media vuelta sobre sí misma.
REPOSOS = {f"cadera{n}": (0, g, 0) for n, (_, g) in PATAS.items()}


# --- Pintar ------------------------------------------------------------------------------------------------------------------------
def verde(P):
    """Musgo mullido, con alguna flor blanca."""
    a, b, _ = celdas(P, 1.3, 7)
    c = tonos(0.75 * ruido(P, 3.6, 3, 73) + 0.35 * (b - a), (0.2, (60, 88, 44)), (0.45, (82, 114, 50)), (0.7, (106, 138, 58)), (0.9, (138, 162, 78)))
    d, _, z = celdas(P, 3.6, 74)
    return tono(c, (250, 246, 226), ((d < 0.15) & (z > 0.70)) * 0.95)


def _musgo(P, N):
    """Cuánto musgo hay ahí: crece en lo que mira hacia arriba y escurre por los cantos."""
    return ruido(P, (4.6, 6.5, 4.6), 3, 71) + 0.20 * N[..., 1] + 0.004 * (P[..., 1] - 22)


def _grietas(P, s):
    """Lo que hay de cada punto a la grieta más cercana, en píxeles; muy lejos donde no las hay."""
    a, b, _ = celdas(P + 1.2 * (ruido(P, 2.2, 2, 60 + s) - 0.5)[..., None], 6.4, 20 + s)
    return (b - a) * 3.2 + 9 * suave(0.52, 0.46, ruido(P, 5.5, 2, 64 + s))


def roca(t, s, verdor=0.64):
    """Granito: manchas, vetas tumbadas, grietas finas, líquenes y musgo. @param t lo claro que es @param verdor desde dónde le crece el musgo: cuanto más alto, menos"""
    def pinta(P, N):
        c = tonos(t + 0.44 * (ruido(P, 3.4, 2, 30 + s) - 0.5) + 0.24 * (ruido(P, (8, 2.4, 8), 2, 40 + s) - 0.5), (0.0, (82, 86, 100)), (0.35, (108, 113, 128)), (0.6, (132, 137, 150)), (0.85, (156, 160, 169)), (1.1, (178, 181, 186)))
        c = tono(c, c * np.array((1.06, 1.0, 0.90)), suave(0.50, 0.66, ruido(P, 6.0, 2, 44 + s)))
        c = tono(c, (196, 184, 122), suave(0.70, 0.75, ruido(P, 2.0, 2, 50 + s)) * 0.35)
        c = tono(c, c * 0.66, suave(0.42, 0.10, _grietas(P, s)))
        m = _musgo(P, N)
        return tono(tono(c, c * 0.74, suave(verdor - 0.05, verdor - 0.01, m)), verde(P), suave(verdor - 0.012, verdor + 0.012, m))

    def bulto(P):
        return 0.16 * ruido(P, 1.5, 2, 77 + s) + 0.50 * suave(0.05, 0.75, _grietas(P, s)) + 0.22 * ruido(P, (8, 2.4, 8), 2, 40 + s)

    return dict(c=(1, 1, 1), pinta=pinta, bulto=bulto, filo=0.36, brillo=0.03, parejo=0.38)


def _escama(P):
    """De 0, entre dos escamas, a 1, en lo alto de una."""
    a, b, _ = celdas(P, (2.3, 1.9, 2.3), 81)
    return suave(0.66, 0.12, a) * suave(0.0, 0.16, b - a)


def cuero(P, N):
    """Piel de tortuga vieja: escamas redondas, más oscura por arriba y más clara por la garganta y la panza."""
    z = celdas(P, (2.3, 1.9, 2.3), 81)[2]
    c = tonos(0.62 * ruido(P, 4.4, 3, 82) + 0.26 * z - 0.16 * N[..., 1], (0.05, (118, 102, 70)), (0.35, (142, 124, 86)), (0.6, (162, 143, 101)), (0.9, (186, 167, 124)))
    return tono(c * 0.80, c * 1.08, _escama(P))


def panza(P, N):
    x, z = P[..., 0], P[..., 2] - 1
    lejos = np.minimum(np.abs(x + 0.8 * np.sin(z * 0.7)), np.abs((z + 30) % 7.4 - 3.7))
    c = tonos(ruido(P, (3, 3, 1.4), 3, 84), (0.2, (160, 136, 96)), (0.6, (190, 166, 120)), (0.9, (212, 192, 148)))
    return tono(c, (120, 94, 64), suave(0.6, 0.15, lejos))


def cuerno(P, N):
    """El pico y las uñas: vetas que siguen su largo, oscuras en la raíz y claras en el filo."""
    c = tonos(ruido(P, (1.1, 5.0, 1.6), 3, 96) + 0.22 * suave(14.5, 11.0, P[..., 1]), (0.15, (104, 82, 60)), (0.45, (150, 124, 90)), (0.75, (196, 170, 126)), (1.05, (236, 218, 178)))
    return c


def seta(P, N):
    return np.array((214, 58, 46)) * (0.88 + 0.24 * ruido(P, 1.5, 2, 89))[..., None]


TONOS = {"piedra": (0.54, 1), "clara": (0.68, 2), "oscura": (0.40, 3), "pico": (0.62, 4)}
PALETA = {
    **{n: roca(t, s, 0.68 if n != "pico" else 0.86) for n, (t, s) in TONOS.items()}, "desnuda": roca(0.50, 5, 0.78),
    "tierra": dict(c=(1, 1, 1), pinta=lambda P, N: tono(tonos(ruido(P, 2.0, 3, 21), (0.2, (74, 66, 54)), (0.8, (116, 102, 78))), verde(P) * 0.84, suave(0.44, 0.50, ruido(P, 4, 2, 22))), parejo=0.5),
    "musgo": dict(c=(1, 1, 1), pinta=lambda P, N: verde(P), bulto=lambda P: 0.5 * ruido(P, 1.2, 2, 78), filo=0.25, parejo=0.3),
    "cuero": dict(c=(1, 1, 1), pinta=cuero, bulto=lambda P: 0.34 * _escama(P), brillo=0.06, filo=0.15, parejo=0.35),
    "cuenca": dict(c=(1, 1, 1), pinta=lambda P, N: cuero(P, N) * 0.60, parejo=0.3),
    "panza": dict(c=(1, 1, 1), pinta=panza, brillo=0.06, filo=0.2),
    "cuerno": dict(c=(1, 1, 1), pinta=cuerno, bulto=lambda P: 0.35 * ruido(P, (0.9, 4, 1.2), 2, 97), brillo=0.28, filo=0.35),
    "poro": dict(c=(74, 56, 44)),
    "una": dict(c=(1, 1, 1), pinta=lambda P, N: tonos(ruido(P, (0.8, 2.4, 2.4), 2, 98), (0.2, (186, 162, 120)), (0.6, (226, 208, 166)), (0.9, (248, 238, 208))), brillo=0.22, filo=0.25),
    "boca": dict(c=(1, 1, 1), pinta=lambda P, N: np.array((158, 72, 66)) * (0.85 + 0.3 * ruido(P, 1.2, 2, 95))[..., None], brillo=0.2),
    "seta": dict(c=(1, 1, 1), pinta=seta, brillo=0.25, filo=0.2), "lunar": dict(c=(250, 242, 228)), "tallo": dict(c=(1, 1, 1), pinta=lambda P, N: np.array((236, 224, 198)) * (0.86 + 0.2 * ruido(P, (0.6, 3, 0.6), 2, 99))[..., None]),
}


def hierba(alto, hebra):
    return tonos(alto + 0.3 * (hebra - 0.5), (0.0, (92, 134, 54)), (0.5, (134, 178, 70)), (1.0, (204, 226, 118)))


def barba(alto, hebra):
    return tonos(alto + 0.4 * (hebra - 0.5), (0.0, (104, 142, 60)), (0.5, (134, 170, 74)), (1.0, (182, 204, 112)))


# --- El caparazón ----------------------------------------------------------------------------------------------------------------------
#: La cúpula: su centro, sus radios y lo cuadrada que es, de 2, que es una bola, en adelante.
C, R, CURVA = np.array((0, 12.0, 1.0)), np.array((17.0, 16.6, 18.8)), 2.3


def _sobre(v, sale=0.0):
    """El punto del caparazón que queda en esa dirección y hacia dónde mira ahí."""
    v = unitario(v)
    p = v / (np.abs(v) ** CURVA).sum() ** (1 / CURVA)
    n = unitario(np.sign(p) * np.abs(p) ** (CURVA - 1) / R)
    return C + R * p + n * sale, n


def _semillas():
    """Hacia dónde cae cada placa, como en una tortuga de verdad: cinco por el espinazo, cuatro a cada costado y veinte por el borde."""
    r, azar = np.radians, np.random.default_rng(5)
    l = [(0, np.cos(r(a)), np.sin(r(a))) for a in (-59, -30, 0, 30, 59)]
    l += [(s * np.sin(r(53)) * np.cos(r(b)), np.cos(r(53)), np.sin(r(53)) * np.sin(r(b))) for s in (1, -1) for b in (-55, -18, 19, 56)]
    l = [unitario(q + azar.uniform(-0.05, 0.05, 3)) for q in np.array(l)]
    return np.array([*l, *(unitario((np.sin(r(a)), 0.15, -np.cos(r(a)))) for a in np.arange(0, 360, 18))])


SEMILLAS = _semillas()


def _recorta(q, e, k):
    """Lo que queda de un polígono convexo del lado de esa raya hacia el que mira `e`."""
    d, sale = q @ e - k, []
    for i in range(len(q)):
        j = (i + 1) % len(q)
        if d[i] >= 0:
            sale.append(q[i])
        if (d[i] >= 0) != (d[j] >= 0):
            sale.append(q[i] + (q[j] - q[i]) * d[i] / (d[i] - d[j]))
    return np.array(sale)


def _planta(i, hueco=1.2):
    """Dónde va una placa, sus ejes y su planta: lo que queda más cerca de su semilla que de las demás, menos la juntura."""
    p, n = _sobre(SEMILLAS[i])
    falda = i >= 13
    if falda:  # se abre hacia fuera
        n = unitario(n * (1, 0, 1) + (0, 0.36, 0))
    w = np.array((0, 1.0, 0)) if n[1] < 0.9 else np.array((0, 0, -1.0))
    w = unitario(w - n * (w @ n))
    u = np.cross(n, w)
    q = np.array(((-30, -30), (30, -30), (30, 30), (-30, 30)), float)
    for s in np.delete(SEMILLAS, i, 0):
        m = (SEMILLAS[i] - s) / R
        e = np.array((m @ u, m @ w))
        largo = np.linalg.norm(e)
        if largo > 1e-6:
            q = _recorta(q, e / largo, hueco / 2 - m @ (p - C) / largo)
    if falda:  # por abajo acaba en punta y deja sitio a las patas, al cuello y a la cola
        vuelta = abs(np.degrees(np.arctan2(p[0], -(p[2] - C[2]))))
        suelo = np.interp(vuelta, (0, 22, 45, 68, 90, 112, 133, 157, 180), (16.4, 15.8, 15.0, 10.6, 9.0, 10.6, 15.0, 13.4, 12.6))
        for s in (-1, 1):
            e = np.array((s * 0.30, w[1]))
            q = _recorta(q, e / np.linalg.norm(e), (suelo - p[1]) / np.linalg.norm(e))
    while len(q) > 4:  # sin lados diminutos
        largo = np.linalg.norm(np.roll(q, -1, 0) - q, axis=1)
        k = largo.argmin()
        if largo[k] > 2.4:
            break
        q[k] = (q[k] + q[(k + 1) % len(q)]) / 2
        q = np.delete(q, (k + 1) % len(q), 0)
    return p, np.stack((u, n, w), 1), q


#: placa -> lo que sube su pico, cuánto se echa hacia atrás y hacia un lado. Las cinco primeras son las del espinazo, de delante a atrás.
PICOS = {0: (2.6, 1.2, 0), 1: (4.6, 1.8, 0.4), 2: (8.6, 2.2, -0.6), 3: (6.0, 1.8, 0.6), 4: (3.4, 1.2, 0), 6: (3.2, 1.0, 0.8), 8: (3.0, 1.0, 0.6), 9: (3.0, 1.0, -0.6), 11: (3.6, 1.0, -0.8)}


#: placa -> las rocas pequeñas que le nacen al lado: a lo ancho, a lo largo, su radio y lo que suben.
ROCAS = {2: ((5.4, -1.6, 2.4, 4.4), (-4.6, 2.6, 2.0, 3.0)), 3: ((4.4, 1.0, 1.9, 2.8),), 1: ((-4.6, -1.0, 1.9, 2.4),)}


def _redondo(r, n, desde=0.0, tosco=0):
    """Un polígono regular o, con `tosco`, algo torcido, como una piedra: cada número da uno distinto. @param desde los grados que se gira"""
    azar = np.random.default_rng(tosco)
    a = np.radians(desde) + 2 * np.pi * (np.arange(n) + (azar.uniform(-0.20, 0.20, n) if tosco else 0)) / n
    r = r * (azar.uniform(0.90, 1.12, n) if tosco else np.ones(n))
    return np.stack((np.cos(a) * r, np.sin(a) * r), 1)


def caparazon(m, px, basta):
    e = Redonda(((-25, 4, -26), (25, 46, 28)), 0.5, px, basta, True)
    p = (e.p - C.astype(np.float32)) / (R - 1.4).astype(np.float32)
    k = (np.abs(p) ** CURVA).sum(-1) ** (1 / CURVA)
    e.forma(np.maximum((k - 1) * 15, 11.0 - e.p[..., 1]), "tierra", 70, abierta=True)
    e.forma(np.maximum(e.cojin((0, 12.0, 1), (15.2, 5.6, 17.4), 2.6), e.p[..., 1] - 16.5), "cuero", 56, abierta=True)
    if not basta:  # la del trofeo no se ve
        e.losa((0, 8.9, 1), (11.6, 2.6, 15.6), 1.8, "panza", None, 1, "a", bisel=True)
    sitios, azar = [], np.random.default_rng(8)
    for i in range(len(SEMILLAS)):
        p, g, q = _planta(i)
        alto = (2.6 + azar.uniform(-0.5, 0.9)) if i < 13 else 1.9 + 0.5 * (i % 2)
        color = ("piedra", "clara", "oscura")[int(azar.integers(3))] if i < 13 else ("oscura", "piedra")[i % 2]
        canto = 1.1 if i < 13 else 0.9
        e.pisos(p, g, q, [(-3.0, 0, 1, 0), (alto - canto, 0, 1, 0), (alto, canto, 1, 0)], color)
        if i in PICOS:
            h, atras, lado = PICOS[i]
            d = np.array((lado, (g.T @ np.array((0, 0, 1.0)))[2])) * (1, atras)
            e.pisos(p, g, q, [(alto - 0.5, 2.0, 1, 0), (alto + h * 0.30, 2.0, 0.84, d * 0.25), (alto + h * 0.72, 2.0, 0.52, d * 0.7), (alto + h, 2.0, 0.24, d)], "pico")
        for u, w, r, h in ROCAS.get(i, ()):
            e.pisos(p + g[:, 0] * u + g[:, 2] * w, g, _redondo(r, 5, 20 * i, 3 + i), [(alto - 1, 0, 1, 0), (alto + h * 0.55, 0, 0.84, (0, -0.3)), (alto + h, 0, 0.42, (0, -0.9))], "pico")
        sitios.append((p + g[:, 1] * alto, g))
    return e, sitios


#: Las placas de las que salen los cristales, las de las setas y las del musgo que cuelga, por su número.
CRISTALES, SETAS, CUELGA = (7, 10), (5, 12), {13: 4.4, 14: 3.6, 32: 3.8, 17: 4.6, 19: 3.6, 27: 3.8, 28: 4.8, 23: 4.0}
#: Dónde crece la hierba: placa, a lo ancho y a lo largo de ella, y lo alta que es.
HIERBAS = ((0, -4.5, 0.5, 3.4), (1, 5.4, -1, 4.0), (1, -5.6, 1.5, 3.2), (2, -6.0, -2.0, 3.6), (3, -5.4, 1.4, 4.2), (3, 5.2, 2.2, 3.4), (4, 4.6, 0, 3.6), (5, 3.0, 3.2, 3.8), (12, -3.4, 2.4, 4.0), (6, -3.6, 3.4, 3.2), (9, 3.8, 2.8, 3.6), (11, 4.0, -2.2, 3.4))


def _racimo(l, p, n, largo, cuantos, s, r=0.2, lados=6):
    """Un racimo de cristales: uno grande y los demás, más bajos, abiertos a su alrededor."""
    azar, lado = np.random.default_rng(s), unitario(np.cross(n, (0.3, 0.1, 1)))
    otro = np.cross(n, lado)
    for i in range(cuantos):
        a, k = 2 * np.pi * (i + azar.uniform(0, 0.5)) / max(cuantos - 1, 1), 1.0 if i == 0 else azar.uniform(0.42, 0.70)
        fuera = lado * np.cos(a) + otro * np.sin(a)
        d = n if i == 0 else unitario(n + fuera * azar.uniform(0.45, 0.75))
        cristal(l, p + fuera * (i > 0) * largo * 0.17, d, largo * k, largo * r * (0.5 + 0.5 * k), CIAN, lados if i == 0 else lados - 1)


def _dentro(planta, p):
    e = np.roll(planta, -1, 0) - planta
    lado = e[:, 0] * (p[1] - planta[:, 1]) - e[:, 1] * (p[0] - planta[:, 0])
    return (lado > 0).all() or (lado < 0).all()


def _raja(planta, desde, hacia, s):
    """Las grietas encendidas de una placa: entran por donde están los cristales de la de al lado y se afilan. @param desde por dónde entran @param hacia hacia dónde van"""
    azar, rayas = np.random.default_rng(s), []
    for k in (-1, 0, 1):
        a, q = np.arctan2(hacia[1], hacia[0]) + k * 0.95 + azar.uniform(-0.2, 0.2), [np.array(desde, float)]
        for _ in range(4 - abs(k)):
            a += azar.uniform(-0.6, 0.6)
            q.append(q[-1] + np.array((np.cos(a), np.sin(a))) * azar.uniform(1.6, 2.6))
        rayas.append(q)

    def pinta(a, b):
        d = np.full(a.shape, 9.0)
        for q in rayas:
            for k, (p, r) in enumerate(zip(q, q[1:])):
                e = r - p
                t = np.clip(((a - p[0]) * e[0] + (b - p[1]) * e[1]) / (e @ e), 0, 1)
                d = np.minimum(d, np.hypot(a - p[0] - t * e[0], b - p[1] - t * e[1]) / (1.0 - 0.66 * (k + t) / (len(q) - 1)))
        dentro, medio = np.ones(a.shape, bool), planta.mean(0)
        for p, r in zip(planta, np.roll(planta, -1, 0)):
            e = r - p
            dentro &= (e[0] * (b - p[1]) - e[1] * (a - p[0])) * np.sign(e[0] * (medio[1] - p[1]) - e[1] * (medio[0] - p[0])) > 0.5 * np.linalg.norm(e)
        return tonos(d, (0.25, (196, 252, 255)), (0.55, CIAN), (0.8, (52, 160, 184)), (1.0, (40, 84, 104))), (d < 1) & dentro

    return pinta


def _seta(l, p, n, alto, r, lados=8):
    """Una seta de sombrero redondo, con lunares."""
    n = unitario(n + (0, 0.9, 0))
    b, f = p + n * alto, marco(n, (0, 0, -1))
    l.tronco(p - n, b, r * 0.40, r * 0.32, dict(c=(206, 192, 164)), lados - 2, "", lambda u, v: 0.78 + 0.24 * v)
    lunares = [(0.06, 0.34), (0.31, 0.40), (0.56, 0.30), (0.81, 0.42), (0.18, 0.80), (0.68, 0.80)]

    def rojo(baja, sube):
        def pinta(u, v):
            t = baja + (sube - baja) * v
            lunar = np.min([np.hypot(((u - x + 0.5) % 1 - 0.5) * 6.2 * (1.05 - 0.55 * t), (t - y) * 1.35) for x, y in lunares], 0) < 0.25
            return np.where(lunar[..., None], np.array((232, 224, 206.0)), np.array((176, 46, 38.0)) * (0.80 + 0.35 * t)[..., None])
        return pinta

    l.tronco(b - n * r * 0.18, b + n * r * 0.34, r, r * 0.86, dict(c=(1, 1, 1)), lados, "a", rojo(0, 0.5), lambda u, v, P: np.ones((*u.shape, 3)) * (176, 160, 132), px=l.px * 1.5)
    l.tronco(b + n * r * 0.34, b + n * r * 0.78, r * 0.86, r * 0.34, dict(c=(1, 1, 1)), lados, "b", rojo(0.5, 1.0), lambda u, v, P: np.ones((*u.shape, 3)) * (186, 52, 43), px=l.px * 1.5)


def _plantas(sitios, basta):
    """Lo que le ha crecido encima: cristales, setas, hierba y musgo que cuelga."""
    def encima(l):
        azar = np.random.default_rng(4)
        for k, i in enumerate(CRISTALES):
            p, g = sitios[i]
            _racimo(l, p - g[:, 1] * 0.6, unitario(g[:, 1] + (0, 0.35, 0)), (11.5, 10.5)[k], *((4, 11 + k, 0.22, 4) if basta else (6, 11 + k)))
            # La roca se abre a su alrededor y por las grietas se ve la luz de dentro.
            for j in sorted((j for j in range(13) if j != i), key=lambda j: np.linalg.norm(sitios[j][0] - p))[:4]:
                c, h = sitios[j]
                q, hacia = _planta(j)[2] * (-1, 1), unitario(((c - p) @ h)[[0, 2]] * (-1, 1))  # una estampa se mira de frente: lo ancho va al revés
                entra = -hacia * min(t for t in np.linspace(0, 14, 90) if not _dentro(q, -hacia * t))
                estampa(l, c + h[:, 1] * 0.14, h[:, 1], np.abs(q).max(0) * 2, _raja(q, entra, hacia, 31 * k + j), l.px * 2.6, h[:, 2], luz=True)
        for k, i in enumerate(SETAS):
            p, g = sitios[i]
            for u, w, alto, r in (((-0.6, 0.4, 3.6, 2.9), (3.2, -2.0, 2.4, 2.0), (-3.4, -2.2, 1.8, 1.6)), ((0.8, 0, 3.8, 2.8), (-2.6, -2.2, 2.2, 1.8)))[k][:2 - k if basta else 3]:
                _seta(l, p + g[:, 0] * u + g[:, 2] * w, g[:, 1], alto, r, 6 if basta else 8)
        for i, u, w, alto in HIERBAS:
            p, g = sitios[i]
            c, n = p + g[:, 0] * u + g[:, 2] * w - g[:, 1] * 0.5, unitario(g[:, 1] + (0, 1.1, 0))
            a = azar.uniform(0, np.pi)
            for giro_ in (a, a + np.pi / 2)[: 1 if basta else 2]:
                d = unitario(np.cross(n, (np.cos(giro_), 0, np.sin(giro_))))
                flecos(l, [c - d * 1.9, c + d * 1.9], n, lambda t, alto=alto: alto * (1 - 1.3 * (t - 0.5) ** 2), hierba, mechon=0.75, echado=azar.uniform(-0.3, 0.3), raiz=0.0, semilla=int(azar.integers(999)), hondo=0.15)
        for i, largo in CUELGA.items():
            p, g = sitios[i]
            c, d = p + g[:, 1] * 0.25 - g[:, 2] * 0.5, g[:, 0]
            flecos(l, [c - d * 2.6, c + d * 2.6], unitario(-g[:, 2] + g[:, 1] * 0.10), lambda t, largo=largo: largo * (1 - 0.9 * (t - 0.5) ** 2), barba, mechon=1.25, raiz=0.22, semilla=i, hondo=0.1, dos=False)

    return encima


def _pua(e, p, hacia, planta, largo, material, dobla=(0, 0), arriba=(0, 1, 0), pisos=((0.0, 1.0), (0.42, 0.80), (0.78, 0.46), (1.0, 0.14))):
    """Un cuerno, una uña o una púa: se afila y se va doblando. @param dobla lo que se corre la punta, a lo ancho y a lo largo de su base"""
    n = unitario(hacia)
    w = unitario(np.array(arriba, float) - n * (n @ np.array(arriba, float)))
    dobla = np.array(dobla, float)
    return e.pisos(p, np.stack((np.cross(n, w), n, w), 1), np.array(planta, float), [(-1.2, 0, 1, 0), *((t * largo, 0, k, dobla * t * t) for t, k in pisos)], material)


def cabeza(m, pon, px, basta):
    e = Redonda(((-19, 4, -47), (19, 36, -16)), 0.5, px, basta, True)
    y, z = e.p[..., 1], e.p[..., 2]
    craneo = e.unir(e.cojin((0, 17.0, -28.8), (7.3, 5.8, 6.6), 2.6), e.cojin((0, 15.8, -34.0), (5.9, 4.6, 4.8), 2.4), 2.0)
    for s in (-1, 1):
        craneo = e.unir(craneo, e.cojin((s * 5.4, 14.2, -27.4), (3.3, 3.8, 4.6), 2.3), 1.6)
        craneo = -e.unir(-craneo, e.bola((s * 7.5, 16.9, -35.4), (2.4, 2.5, 2.7)), 0.7)
    e.forma(np.maximum(craneo, 11.7 - y), "cuero", 150, [(e.bola((s * 6.4, 16.9, -35.3), (2.7, 2.5, 2.6)), "cuenca") for s in (-1, 1)])
    pico = e.unir(e.cojin((0, 15.5, -37.2), (4.9, 4.0, 4.4), 2.5), e.cojin((0, 13.0, -41.3), (1.9, 3.9, 1.7), 2.3, giro(x=14)), 1.6)
    pico = e.unir(pico, e.hueso((0, 18.9, -35.6), (0, 16.8, -41.4), 1.5, 0.9), 1.2)
    for s in (-1, 1):
        pico = e.unir(pico, e.hueso((s * 3.5, 13.0, -38.4), (s * 3.3, 10.3, -38.8), 1.2, 0.2), 0.7)
    e.forma(np.maximum(pico, 12.1 - y - 9 * (z < -37.6)), "cuerno", 120, [(e.bola((s * 2.0, 17.3, -40.6), (0.75, 0.6, 1.6)), "poro") for s in (-1, 1)])
    # El yelmo de piedra, con las cejas echadas sobre los ojos.
    yelmo = np.array([(x * s, w) for s, l in ((1, ((2.7, 6.0), (5.9, 3.0), (6.9, -3.0), (4.2, -6.6))), (-1, ((4.2, -6.6), (6.9, -3.0), (5.9, 3.0), (2.7, 6.0)))) for x, w in l])
    g = giro(x=-11) * (1, 1, -1)
    e.pisos((0, 21.3, -29.2), g, yelmo, [(-2.4, 0, 1, 0), (0.6, 0, 1, 0), (1.6, 1.0, 1, 0)], "piedra")
    for z, y, r, h in ((-32.6, 21.6, 1.7, 2.6), (-29.4, 22.4, 2.3, 4.2), (-25.8, 23.0, 2.5, 5.4)):  # la cresta
        _pua(e, (0, y, z), (0, 1, 0.34), _redondo(r, 6, 30, round(-z)), h, "pico", (0, -0.8), arriba=(0, 0, -1), pisos=((0.0, 1.0), (0.45, 0.82), (1.0, 0.34)))
    for s in (-1, 1):
        q = np.array(((-3.4, 3.6), (2.6, 3.8), (4.2, 0.6), (3.0, -3.8), (-3.0, -3.4))) * (s, 1)
        e.pisos((s * 4.9, 20.0, -34.2), giro(x=-17, y=s * -20, z=s * 25) * (1, 1, -1), q, [(-1.3, 0, 1, 0), (0.7, 0, 1, 0), (1.5, 0.8, 1, 0)], "oscura")
        # Los cuernos; el izquierdo se lo partió en otra pelea.
        roto = s < 0
        _pua(e, (s * 6.6, 19.0, -25.4), (s * 0.95, 0.20, 0.06), _redondo(2.6, 6), 11.0, "una", (0, 4.6), pisos=((0.0, 1.0), (0.34, 0.84), (0.50, 0.74)) if roto else ((0.0, 1.0), (0.34, 0.84), (0.70, 0.52), (1.0, 0.10)))
        _pua(e, (s * 7.4, 14.0, -24.8), (s * 0.92, -0.05, 0.30), _redondo(1.7, 5), 4.6, "una", (0, 0.8), pisos=((0.0, 1.0), (0.5, 0.72), (1.0, 0.12)))

    def cara(l):
        for s in (-1, 1):
            def ojo(a, b, s=s):
                r = np.hypot(a / 1.95, b / 1.75)
                c = tonos(np.hypot(a, b + 0.1) / 1.95, (0.0, (236, 255, 255)), (0.36, (136, 244, 250)), (0.70, (40, 184, 212)), (0.96, (16, 92, 126)))
                c = tono(c, (14, 34, 50), suave(0.36, 0.22, np.abs(a)) * suave(1.45, 1.2, np.abs(b)))
                c = tono(c, (255, 255, 255), suave(0.55, 0.38, np.hypot(a + 0.72, b - 0.42)))
                return c, (r < 1) & (b < 0.95 + 0.42 * a * s)
            estampa(l, (s * 6.15, 16.9, -35.6), (s * 0.82, 0.02, -0.57), (3.9, 3.5), ojo, 7, luz=True)
        _racimo(l, np.array((-11.0, 20.6, -25.1)), unitario((-0.86, 0.50, -0.10)), 6.0, *((3, 21, 0.25, 4) if basta else (5, 21, 0.25, 6)))  # en el cuerno roto le ha crecido un cristal

    pon("cabeza", e, cara)
    e = Redonda(((-9, 2, -45), (9, 17, -21)), 0.5, px, basta, True)
    e.forma(np.maximum(e.unir(e.cojin((0, 10.4, -29.8), (5.4, 2.5, 6.2), 2.6), e.cojin((0, 10.2, -34.6), (4.5, 2.0, 4.0), 2.4), 1.0), e.p[..., 1] - 12.0), "cuero", 60, [(np.maximum(e.cojin((0, 12.0, -33.4), (3.6, 0.9, 5.6), 2.4), 11.5 - e.p[..., 1]), "boca")])
    bajo = e.unir(e.cojin((0, 10.4, -37.6), (3.9, 2.1, 3.0), 2.4), e.hueso((0, 10.2, -39.6), (0, 11.9, -40.6), 1.4, 0.6), 1.0)
    e.forma(np.maximum(bajo, -e.cojin((0, 12.9, -36.6), (2.7, 1.5, 3.4), 2.4)), "cuerno", 60)
    e.forma(e.cojin((0, 11.9, -34.4), (2.0, 0.7, 3.4), 2.3), "boca", 20)
    def pelo(l):
        for a, b, largo, k in (((-2.9, 8.5, -38.3), (2.9, 8.5, -38.3), 5.2, 3), ((3.1, 8.5, -38.0), (3.7, 8.4, -29.5), 5.6, 5), ((-3.1, 8.5, -38.0), (-3.7, 8.4, -29.5), 5.6, 8)):
            flecos(l, [a, b], (0, -1, 0.05), lambda t, largo=largo, k=k: largo * (1 - (1.2 * (t - 0.5) ** 2 if k == 3 else 0.55 * t)), barba, mechon=1.15, raiz=0.18, semilla=k, hondo=0.1)

    pon("mandibula", e, pelo)


def patas(m, pon, px, basta):
    """Dos delanteras, una como la otra en un espejo; cada trasera es la delantera del otro lado, dada la vuelta."""
    x, _, z = PATAS["00"][0]
    fuera = unitario((0.52, 0.0, -0.85))
    lado = np.array((-fuera[2], 0, fuera[0]))
    e = Redonda(((x - 15, 2, z - 11), (x + 11, 25, z + 15)), 0.5, px, basta, True)
    e.forma(e.unir(e.cojin((x - 1.6, 13.2, z + 1.6), (6.0, 4.9, 6.0), 2.3), e.cojin((x, 10.2, z), (6.3, 5.6, 6.3), 2.4), 2.0), "cuero", 66)
    for (u, h, k), r, n, alto, sube in (((0, 11.9, 5.5), 4.4, 6, 1.7, 0), ((5.2, 13.4, 1.4), 3.7, 6, 1.5, 3.4), ((-4.7, 9.4, 4.4), 2.7, 5, 1.1, 0)):
        d = unitario(fuera * k + lado * u * 0.8 + np.array((0, sube, 0)))
        w = unitario(np.array((0, 1, 0)) - d * d[1])
        g = np.stack((np.cross(d, w), d, w), 1)
        e.pisos(np.array((x, h, z)) + fuera * k + lado * u, g, _redondo(r, n, 90, 6 + round(u)), [(-2.0, 0, 1, 0), (alto - 0.8, 0, 1, 0), (alto, 0.8, 1, 0), *([(alto + 1.3, 0.8, 0.5, (0, 0.5))] if n == 6 else [])], "piedra" if n == 6 else "oscura")
    pon("muslo00", e)
    e = Redonda(((x - 10, -1, z - 11), (x + 10, 16, z + 10)), 0.5, px, basta, True)
    e.forma(np.maximum(e.hueso((x, 9.4, z), (x, 2.0, z), 5.6, 5.1), 1.0 - e.p[..., 1]), "cuero", 44, abierta=True)
    g = np.stack((np.cross(fuera, (0, 1, 0)), fuera, (0, 1, 0)), 1)
    e.pisos(np.array((x, 6.4, z)) + fuera * 4.8, g, _redondo(3.0, 5, 90, 12), [(-1.6, 0, 1, 0), (0.4, 0, 1, 0), (1.1, 0.7, 1, 0)], "oscura")
    pon("pierna00", e)
    e = Redonda(((x - 11, -2, z - 13), (x + 11, 9, z + 10)), 0.5, px, basta, True)
    e.forma(np.maximum(e.cojin((x, 1.9, z - 0.3), (6.3, 3.0, 6.5), 2.5), 0.05 - e.p[..., 1]), "cuero", 46, abierta=True)
    for a in (-42, 0, 42):
        a = np.radians(a)
        d = np.array((np.sin(a), 0, -np.cos(a)))
        _pua(e, np.array((x, 1.75, z - 0.3)) + d * (5.3, 0, 5.6), d + (0, -0.06, 0), [(-1.7, -1.5), (1.7, -1.5), (1.25, 1.35), (-1.25, 1.35)], 4.4, "una", (0, -0.75), pisos=((1.0, 0.22),) if basta else ((0.0, 1.0), (0.45, 0.80), (1.0, 0.22)))
    pon("pie00", e)
    for h in ("muslo", "pierna", "pie"):
        m.espeja(h + "01", h + "00", HUESOS[h + "01"][1])
        m.repite(h + "11", h + "00", PATAS["11"][0] - PATAS["00"][0], HUESOS[h + "11"][1])
        m.repite(h + "10", h + "01", PATAS["10"][0] - PATAS["01"][0], HUESOS[h + "10"][1])


def esculpir(basta=False):
    """@param basta con menos caras y menos dibujo, para el trofeo"""
    m, px = Redondas(), 1.2 if basta else 1.7
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    e, sitios = caparazon(m, px, basta)
    pon("tronco", e, _plantas(sitios, basta))
    # La cola, con una maza de piedra.
    e = Redonda(((-9, 0, 14), (9, 20, 39)), 0.5, px, basta, True)
    e.forma(e.tubo([(0, 11.5, 17), (0, 9.8, 23), (0, 8.0, 28)], (4.2, 3.0, 2.2)), "cuero", 50)
    for y, z, r in ((13.6, 21.0, 2.0), (11.9, 24.6, 1.6)):
        _pua(e, (0, y, z), (0, 0.9, 0.45), _redondo(r, 5), 2.6, "una", pisos=((0.0, 1.0), (0.5, 0.7), (1.0, 0.14)))
    e.forma(e.cojin((0, 7.6, 31.2), (4.3, 3.8, 4.4), 2.6), "piedra", 44)
    for d in ((0.95, 0.25, 0.1), (-0.95, 0.25, 0.1), (0.1, 0.9, 0.25), (0, 0.1, 1.0), (0.55, -0.35, 0.75), (-0.6, -0.3, 0.7)):
        d = unitario(d)
        _pua(e, np.array((0, 7.6, 31.2)) + d * (3.7, 3.2, 3.8), d, _redondo(1.7, 5), 3.6, "pico", arriba=(0.1, 0.3, 1) if abs(d[1]) > 0.8 else (0, 1, 0), pisos=((0.0, 1.0), (1.0, 0.16)))
    pon("cola", e)
    e = Redonda(((-10, 2, -33), (10, 23, -7)), 0.5, px, basta, True)
    cuello = e.tubo([(0, 12.0, -12), (0, 12.6, -20), (0, 14.4, -27)], (5.8, 5.0, 4.7))
    for k, (y, z) in enumerate(((12.3, -15.5), (12.6, -18.3), (13.2, -21.1), (14.0, -23.8))):
        cuello = e.unir(cuello, e.cojin((0, y, z), (6.5 - 0.25 * k, 6.1 - 0.25 * k, 1.5), 2.3, giro(x=6 + 5 * k)), 0.5)
    e.forma(cuello, "cuero", 120)
    pon("cuello", e)
    cabeza(m, pon, px, basta)
    patas(m, pon, px, basta)
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = montar("penasco", ESCALA, ANCHO, ALTO, HUESOS, molde, reposos=REPOSOS)
    lado = lambda n: 1 if n[1] == "0" else -1
    for n in PATAS:
        f.pata(f"pie{n}", f"muslo{n}", f"pierna{n}", dobla=giro(y=-PATAS[n][1]) @ (lado(n), 0.2, -0.5 if n[0] == "0" else 0.5))
    f.mira("cuello", 0.45, 14, 30).mira("cabeza", 0.45, 16, 34)
    f.muelle("cola", "gy", 34, 4, giro=-16, lado=-3, tope=30)
    f.onda("tronco", "t", 0.008, 0.16)

    def c(y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0, hombros=0.75):
        """El caparazón. @param hombros cuánto de lo que baja lo absorben las caderas, metiéndose en él, y no las rodillas"""
        return {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz)), **{f"cadera{n}": dict(sitio=(0, max(-y, 0) * hombros, 0)) for n in PATAS}}

    cara = lambda a=0.0, b=0.0, boca=0.0, gy=0.0, gz=0.0, sale=0.0: {"cuello": dict(giro=(a, gy * 0.5, gz * 0.4), sitio=(0, 0, -sale)), "cabeza": (b, gy * 0.5, gz * 0.6), "mandibula": (-boca, 0, 0)}
    rabo = lambda a=0.0, b=0.0: {"cola": (a, b, 0)}
    quietas = {f"@pie{n}": (0, 0, 0) for n in PATAS}
    nada = {**c(), **cara(), **rabo()}

    # Mastica con calma, mira a un lado y a otro y se sacude las hojas.
    f.marcha("reposo", 8.0, rumbo="quieto", claves=junta(
        [(0, nada), (0.08, {**c(-0.6), **cara(-4, -4, 7)}), (0.12, cara(-5, -4, 0)), (0.16, cara(-4, -5, 8)), (0.20, cara(-5, -4, 0)), (0.24, {**c(0), **cara(-3, -3, 7)}), (0.28, cara(-2, -2, 0)),
         (0.38, {**c(-0.5, 0, 0, 0.4), **cara(6, 4, 0, 26), **rabo(0, -14)}), (0.50, cara(7, 3, 0, 28, 4)), (0.62, {**c(-0.1, 0, 0, -0.4), **cara(4, 2, 0, -24), **rabo(0, 14)}), (0.70, cara(4, 3, 0, -25, -4)),
         (0.78, {**c(-1.2, 0.4), **cara(-6, -6)}), (0.80, c(-0.9, 0.4, 0, 0, 2.2)), (0.82, c(-0.9, 0.4, 0, 0, -2.2)), (0.84, {**c(-0.9, 0.4, 0, 0, 1.8), **cara(-8, -4, 0, 0, 8)}), (0.86, {**c(-0.9, 0.4, 0, 0, -1.4), **cara(-8, -4, 0, 0, -8)}), (0.90, {**c(0), **cara(6, 8, 16)}), (0.95, cara(3, 3, 0)),
         (1, nada)]))
    va = lambda y, s, gx=0.0: {**c(y, 0, gx, 1.5 * s, 2.5 * s, 2.2 * s, hombros=0), **rabo(0, -12 * s)}
    paso = {"pie00": 0.25, "pie10": 0.0, "pie01": 0.75, "pie11": 0.5}
    f.marcha("paso", 14, 0.7, paso, [(0, {**va(-2.0, 1), **cara(-5, 4)}), (0.25, {**va(-1.2, 0.3), **cara(1, -1)}), (0.5, {**va(-2.0, -1), **cara(-5, 4)}), (0.75, {**va(-1.2, -0.3), **cara(1, -1)}), (1, {**va(-2.0, 1), **cara(-5, 4)})], alto=2.3, apoyo=0.70, punta=8)
    f.marcha("prisa", 16, 1.9, paso, [(0, {**va(-2.6, 1.2, 1), **cara(-7, 5, 6)}), (0.25, {**va(-1.3, 0.3, -1), **cara(1, -1, 10)}), (0.5, {**va(-2.6, -1.2, 1), **cara(-7, 5, 6)}), (0.75, {**va(-1.3, -0.3, -1), **cara(1, -1, 10)}), (1, {**va(-2.6, 1.2, 1), **cara(-7, 5, 6)})], alto=3.0, apoyo=0.60, punta=12)
    f.marcha("gira_paso", 30, 60, paso, [(0, va(-1.4, 0.6)), (0.5, va(-1.4, -0.6)), (1, va(-1.4, 0.6))], rumbo="giro", alto=2.3)

    # El cuello sale disparado y el pico se cierra.
    f.gesto("muerde", [
        (0, {}), (0.14, {**c(-1.2, 2.2, 2), **cara(10, 10, 32, sale=-2)}, "frena"), (0.25, {**c(-2.0, -3.0, -3, hombros=0.2), **cara(-6, -1, 32, sale=7.5), "@pie00": (0, 0, -1.5), "@pie01": (0, 0, -1.5)}, "golpe"), (0.30, cara(-8, -3, 0, sale=6.5), "golpe"),
        (0.38, {**c(-1.6, -2.4, -2), **cara(-7, 2, 0, 9, 10, sale=4.5)}), (0.64, {**nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # El pisotón: se levanta sobre las patas de atrás y cae con todo el peso.
    arriba = lambda k: {"@pie00": (-1, 12 + k, 2), "@pie01": (1, 12 - k, 2)}
    f.gesto("pisoton", [
        (0, quietas), (0.28, {**c(-3.6, 2.4, -3), **quietas, **cara(-8, -4), **rabo(10)}), (0.78, {**c(5.0, 3.2, 25), **arriba(0), **cara(14, 18, 26), **rabo(-20)}, "frena"), (0.92, {**c(5.5, 3.4, 27), **arriba(1.6)}), (1.06, {**c(5.7, 3.2, 28), **arriba(-1.6), **cara(18, 22, 32)}), (1.18, {**c(5.5, 2.8, 27), **arriba(0)}),
        (1.35, {**c(-4.4, -1.6, -4), **quietas, **cara(-10, -2, 6), **rabo(18)}, "golpe"), (1.47, {**c(-2.4, -1.0, -2), **cara(2, 4, 10), **rabo(-10)}, "frena"), (1.62, {**c(-3.0, -0.6, -2), **rabo(4)}), (2.0, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.2)
    # Mete el pico debajo de una piedra y la lanza de un cabezazo.
    f.gesto("lanza", [
        (0, {}), (0.30, {**c(-2.4, -2.0, -4), **cara(-8, -5, 22, sale=3)}), *[(0.42 + 0.14 * i, {**c(-2.6, -2.0 - 0.9 * (-1) ** i, -5), **cara(-9, -5, 26, 7 * (-1) ** i, 5 * (-1) ** i, sale=3.6)}) for i in range(4)],
        (1.02, {**c(-3.2, 2.6, -4), **cara(-9, -5, 30, sale=-1), **rabo(12)}), (1.18, {**c(-3.6, 3.0, -4), **quietas}), (1.35, {**c(-0.6, -2.8, 13, hombros=0), **cara(30, 32, 36, sale=4), **rabo(-20), "@pie00": (0, 3, -1), "@pie01": (0, 3, -1)}, "golpe"), (1.50, {**c(-0.6, -2.2, 8, hombros=0), **cara(26, 28, 22, sale=3.5)}, "frena"), (1.9, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.3)

    # Dentro del caparazón: la panza en el suelo, y la cabeza, las patas y la cola, encogidas dentro de la roca. Parece una colina más.
    def metida(y=-5.7, gx=0.0, gz=0.0, x=0.0):
        sale = {**c(y, 0, gx, x, gz, hombros=0), "cuello": dict(giro=(0, 0, 0), sitio=(0, 2.0, 17.0), talla=0.58), "cabeza": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "mandibula": (0, 0, 0), "cola": dict(giro=(0, 0, 0), sitio=(0, 2, -11), talla=0.5)}
        for n in PATAS:
            sale |= {f"cadera{n}": dict(sitio=(-lado(n) * 6.5, -0.5, 5.5 if n[0] == "0" else -5.5)), f"muslo{n}": dict(giro=(0, 0, 0), talla=0.5), f"pierna{n}": (0, 0, 0), f"pie{n}": (0, 0, 0)}
        return sale

    fuera = {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) for h in HUESOS if h not in ("raiz", "tronco")}
    f.gesto("esconde", [(0, fuera), (0.10, {**c(0, 0, 2), **cara(8, 8, 18)}, "frena"), (0.32, metida(-5.9), "golpe"), (0.40, metida(-4.8, gz=3), "frena"), (0.48, metida()), *[(0.54 + 0.05 * i, metida(-5.3, gz=1.6 * (-1) ** i, x=0.5 * (-1) ** i)) for i in range(6)], (0.90, metida())],
            marcas={"golpe": 0.9}, planta=False, entra=0.08, ondas=0, mirada=0)
    f.gesto("gira", [(0, metida(-5.0, gx=2.2)), (0.1, metida(-4.9, gz=2.2)), (0.2, metida(-5.0, gx=-2.2)), (0.3, metida(-4.9, gz=-2.2)), (0.4, metida(-5.0, gx=2.2))], bucle=True, planta=False, entra=0.1, ondas=0, mirada=0)
    # Ahí metida, respira y, cada dos segundos, tiembla, da un bote y hace retumbar el suelo.
    f.gesto("escondida", [(0, metida()), (0.5, metida(-5.4)), (0.96, metida(-5.9)), *[(1.02 + 0.06 * i, metida(-5.7, gz=1.1 * (-1) ** i, x=0.4 * (-1) ** i)) for i in range(4)], (1.36, metida(3.4, gx=6), "frena"), (1.5, metida(-6.1), "golpe"), (1.62, metida(-4.5, gz=2.4), "frena"), (1.74, metida(-5.9), "golpe"), (2.0, metida())],
            marcas={"golpe": 1.5}, bucle=True, planta=False, entra=0.4, ondas=0, mirada=0)
    asoma = lambda p: {**fuera, **{h: {**fuera.get(h, {}), **v} if isinstance(v, dict) else v for h, v in p.items()}}
    f.gesto("sale", [(0, metida()), (0.16, metida(-6.0)), (0.38, asoma({**c(1.5, 0, 3), **cara(14, 12, 30, sale=3)}), "rebota"), (0.54, {**c(-1.8), **cara(-6, -3)}), (0.75, nada)], planta=False, entra=0.05, ondas=0, mirada=0.2)
    # Mareada de tanto girar: se bambolea y la cabeza da vueltas por su cuenta.
    vueltas = []
    for i in range(9):
        a = i * np.pi * 0.5
        vueltas.append((round(0.55 + 0.24 * i, 3), {**c(-2.6, 0, 3.0 * np.cos(a), 2.0 * np.sin(a), 4.0 * np.sin(a)), **cara(4 + 12 * np.cos(a), 6 * np.cos(a), 14, 20 * np.sin(a), 20 * np.sin(a)), **rabo(0, -20 * np.sin(a))}))
    f.gesto("mareo", [(0, metida()), (0.12, metida(-6.0)), (0.38, asoma({**c(-3.2), **cara(-8, -6, 16)}), "golpe"), *vueltas, (2.62, {**c(-1.6), **cara(-8, -6, 6)}), *[(2.68 + 0.06 * i, cara(-4, -4, 8, 18 * (-1) ** i, 22 * (-1) ** i)) for i in range(4)], (3.0, {**nada, **quietas})], entra=0.08, ondas=0, mirada=0)
    # Alarga el cuello y brama; el monte que lleva encima tiembla.
    f.gesto("ruge", [
        (0, {}), (0.30, {**c(-3.0, 2.0, -3), **cara(-12, -6, 0, sale=-3)}), (0.62, {**c(-1.9, -1.0, 7, hombros=0), **cara(24, 16, 40, sale=4.5), **rabo(-14)}, "frena"),
        *[(0.70 + 0.07 * i, {**c(-1.9, -1.0, 7, 0, 1.0 * (-1) ** i, hombros=0), **cara(25, 17, 40 - 6 * (i % 2), 5 * (-1) ** i, 0, sale=4.5)}) for i in range(12)], (1.60, {**c(-2.2, 0, -1), **cara(-5, -3, 10), **rabo(6)}), (1.95, nada)],
        marcas={"golpe": 0.62}, ondas=0.2, mirada=0.4)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.4, 1.0, 1, 0, 2), **cara(4, 6, 14, 6, sale=-2), **rabo(-10)}, "frena"), (0.18, {**c(0, 0, -0.5, 0, -1), **cara(-2, -2, 3, -2)}), (0.38, nada)], suma=True)
    # Las patas ceden de una en una, el caparazón cae a plomo y la cabeza se queda en el suelo.
    def ceden(**cuanto):
        """@param cuanto pata -> los píxeles que se le va hacia fuera"""
        return {f"@pie{n}": (lado(n) * cuanto.get(f"p{n}", 0), 0, (-0.25 if n[0] == "0" else 0.25) * cuanto.get(f"p{n}", 0)) for n in PATAS}

    tendidas = ceden(p00=8, p01=8, p10=8, p11=8)
    f.gesto("muere", [
        (0, quietas), (0.12, {**c(0, 1.2, 4), **quietas, **cara(16, 14, 32, -8)}, "frena"), (0.46, {**c(-2.6, 0, -4, 1.8, -6, hombros=0.3), **ceden(p00=5), **cara(-2, 0, 12, 12)}), (0.72, {**c(-2.8, 0, -4, -1.4, 5, hombros=0.3), **ceden(p00=5, p01=6), **cara(4, 8, 20, -14)}),
        (1.02, {**c(-5.9, 0, 0, hombros=0.1), **tendidas, **cara(-4, 6, 8), **rabo(6)}, "golpe"), (1.14, {**c(-4.9, 0, 1, 0, 1.5, hombros=0.1), **cara(8, 12, 18)}, "frena"), (1.28, {**c(-5.8, 0, 0, hombros=0.1), **cara(0, 4, 10), **rabo(8)}, "golpe"),
        (1.62, {**c(-5.6, 0, -0.5, hombros=0.1), **cara(3, 8, 14, 6)}), (2.02, {**c(-5.8, 0, 0, hombros=0.1), **cara(-9, 4, 18, 10, 14, sale=2)}, "golpe"), (2.14, cara(-7, 5, 16, 10, 14, sale=2)), (2.5, {**c(-5.9, 0, 0, hombros=0.1), **tendidas, **cara(-9, 4, 14, 10, 15, sale=2), **rabo(9, 6)})],
        marcas={"golpe": 1.02}, entra=0.08, ondas=0, mirada=0)
    return f


def trofeo():
    """Plantada, sobre la peana de los trofeos de caza."""
    m = esculpir(True)
    return quieta(figura(m), m, escala=0.54, lugar=(0, 8.5, 2.6)).escultura(peana())
