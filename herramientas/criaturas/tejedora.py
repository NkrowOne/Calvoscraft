"""La Tejedora: una araña enorme con un tapiz bordado en el lomo. Nunca está quieta del todo: siempre tiene algo entre los palpos."""

import numpy as np

from animador import sueltos
from criaturas.criatura import espejo, montar
from criaturas.pelaje import hebras, hueso, ruido, suave, tono, tonos
from escultor import giro
from liso import unitario
from molde import Molde

NOCHE, ORO, MARFIL, GRANA = (48, 42, 78), (240, 172, 48), (242, 230, 200), (190, 36, 54)
#: Las patas de un lado, de delante atrás: hacia dónde salen, en grados desde el frente, y a qué distancia están la cadera, la rodilla y el pie, en horizontal.
PATAS = ((36, 6.0, 18.5, 35), (71, 6.4, 18.0, 32), (106, 6.4, 18.0, 32), (143, 6.0, 20.5, 38))
RODILLA = (32.5, 31.0, 30.0, 31.5)
MEDIO = np.array((0, 18.5, -3.0))  # el del tórax, de donde salen
VIENTRE, TUMBA = np.array((0, 24.5, 19.0)), giro(x=-12)
CAMARA = dict(CENTRO=(0, 17, 0), ZOOM=5.2, MEDIDA=(520, 380))
CENTRO, ZOOM, MEDIDA = CAMARA.values()


def _patas():
    for k, (a, r0, r1, r2) in enumerate(PATAS):
        for j, s in enumerate((1, -1)):
            d = np.array((s * np.sin(np.radians(a)), 0, -np.cos(np.radians(a))))
            cadera, rodilla, pie = (MEDIO * (1, 0, 1) + d * r + (0, y, 0) for r, y in ((r0, 18.2), (r1, RODILLA[k]), (r2, 0.5)))
            yield f"{k}{j}", s, d, cadera, rodilla, pie


#: n -> lado, hacia dónde sale, cadera, rodilla y pie.
LEG = {n: (s, d, a, b, c) for n, s, d, a, b, c in _patas()}
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", (0, 18.5, -3)),
    "abdomen": ("tronco", (0, 20.0, 5.5)),
    **{f"quelicero{j}": ("tronco", (s * 2.5, 18.0, -15.0)) for j, s in enumerate((1, -1))},
    **{h: v for j, s in enumerate((1, -1)) for h, v in {f"palpo{j}": ("tronco", (s * 5.4, 15.8, -13.2)), f"mano{j}": (f"palpo{j}", (s * 9.6, 17.6, -19.0)), f"dedo{j}": (f"mano{j}", (s * 7.4, 7.0, -23.0))}.items()},
    **{h: v for n, (s, d, a, b, c) in LEG.items() for h, v in {f"femur{n}": ("tronco", a), f"tibia{n}": (f"femur{n}", b), f"punta{n}": (f"tibia{n}", c)}.items()},
}


# --- Pintar ------------------------------------------------------------------------------------------------------------------
def quitina(P, N):
    """Azul casi negro, con reflejos morados y una pelusa fina."""
    r = ruido(P, 3.5, 3, 3)
    c = tonos(r, (0.2, (30, 27, 52)), (0.55, NOCHE), (0.85, (76, 62, 116)))
    return c * (0.86 + 0.28 * hebras(P, (0, -0.3, 1), 0.5, 2.4, 4))[..., None]


def hilo(P, hacia, s=1):
    """Lo que brilla un bordado: puntadas cortas, una junto a otra."""
    return 0.80 + 0.42 * hebras(P, hacia, 0.34, 1.9, s)


def _lomo(P):
    """Por dónde del vientre cae cada punto: a lo largo, de delante atrás, y lo que se baja desde el espinazo."""
    q = (P - VIENTRE) @ TUMBA
    return q[..., 2], np.abs(np.arctan2(q[..., 0], q[..., 1])) * 11.0, q


def _bordado(P):
    """Qué hilo lleva cada punto: 0 nada, 1 oro, 2 marfil, 3 grana; y de qué lado va la puntada."""
    s, a, q = _lomo(P)
    k = np.clip(np.round((s + 1.6) / 6.4), -2, 2)
    dentro = (s + 1.6 - k * 6.4) / 3.2
    ancho = 4.9 - 0.75 * np.abs(k)
    r = np.abs(dentro) + a / ancho
    cual = np.select([r < 0.36, r < 0.52, r < 0.80, r < 1.0], [3, 1, 2, 1], 0)
    # A los lados, galones que bajan hacia atrás y, abajo, la orla con sus picos.
    baja = (s - 0.62 * a + 60) % 6.4
    lado = (a > ancho * (1 - np.abs(dentro)) + 1.3) & (a < 17.6)
    galon = np.select([np.abs(baja - 1.2) < 0.78, np.abs(baja - 2.9) < 0.30], [1, 2], 0)
    rombo = np.abs((s + 0.38 * a + 60) % 6.4 - 3.2) / 1.25 + np.abs(a - 11.4) / 1.7
    galon = np.where((rombo < 1) & (galon == 0), np.where(rombo < 0.55, 2, 3), galon)
    cual = np.where(lado & (cual == 0), galon, cual)
    cual = np.where(np.abs(a - 18.6) < 0.72, 1, cual)
    pico = np.abs((s + 60) % 3.2 - 1.6) * 1.5
    cual = np.where((a > 19.3) & (a - 19.3 < 2.4 - pico), 2, cual)
    return np.where((np.abs(s) > 13.2) & (cual > 0), 1, cual), s, a, q


def tapiz(P, N):
    cual, s, a, q = _bordado(P)
    c = quitina(P, N) * 0.95
    for i, color in ((1, ORO), (2, MARFIL), (3, GRANA)):
        c = np.where((cual == i)[..., None], np.array(color) * hilo(P, (0.5, -0.5, 0.7) if i != 2 else (0.3, 0.6, 0.6), 10 + i)[..., None], c)
    # En la panza, el reloj de arena de las viudas.
    reloj = (q[..., 1] < 0) & (np.abs(q[..., 0]) < 0.7 + 0.72 * np.abs(s - 1)) & (np.abs(s - 1) < 4.4)
    return np.where(reloj[..., None], np.array((214, 44, 50)) * hilo(P, (0, 0, 1), 15)[..., None], c)


def coraza(P, N):
    """El tórax: rayos de oro desde el centro y un ribete."""
    c = quitina(P, N)
    x, z = P[..., 0], P[..., 2] + 1.0
    a, r = np.degrees(np.arctan2(np.abs(x), -z)), np.hypot(x, z)
    rayo = np.abs((a + 18) % 36 - 18) * np.radians(1) * r
    oro = suave(0.55, 0.30, rayo) * suave(1.6, 2.4, r) * suave(6.4, 5.4, r) * (N[..., 1] > 0.1)
    borde = suave(0.55, 0.35, np.abs(P[..., 1] - 17.4)) * (P[..., 2] > -11)
    # Entre los ojos, tres gotas.
    frente = np.minimum(np.hypot(x / 0.7, (P[..., 2] + 12.6) / 1.7), np.hypot((np.abs(x) - 2.0) / 0.55, (P[..., 2] + 11.8) / 1.3))
    oro = np.maximum(np.maximum(oro, borde), suave(1.1, 0.8, frente) * (P[..., 1] > 21))
    return tono(c, np.array(ORO) * hilo(P, (1, 0, 0.3), 21)[..., None], oro)


def pata(a, b, bandas, afila=False):
    """La piel de un tramo de pata, con sus vueltas de hilo. @param bandas (dónde, de 0 a 1, lo anchas que son en píxeles, color)"""
    a, b = np.array(a, float), np.array(b, float)
    largo = np.linalg.norm(b - a)
    va = (b - a) / largo

    def pinta(P, N):
        d = (P - a) @ va
        c = quitina(P, N) * (0.9 + 0.25 * hebras(P, va, 0.4, 3.2, 6))[..., None]
        d = d + 0.7 * (hebras(P, va, 0.45, 9.0, 7) - 0.5)  # el borde, a hebras
        for t, ancho, color in bandas:
            c = np.where((np.abs(d - t * largo) < ancho / 2)[..., None], np.array(color) * hilo(P, np.cross(va, (0.2, 0.3, 1)), 31)[..., None], c)
        return tono(c, np.array((226, 206, 158)) * (0.9 + 0.2 * ruido(P, 1, 2, 5))[..., None], suave(largo - 4.6, largo - 2.6, d)) if afila else c

    return pinta


def ojo(a, b):
    """Ámbar, con el borde oscuro, un brillo arriba y otro, apagado, abajo. Con el radio por medida."""
    r = np.hypot(a, b)
    c = tonos(np.hypot(a * 0.95, b + 0.12), (0.0, (255, 206, 72)), (0.35, (255, 164, 34)), (0.62, (226, 96, 16)), (0.82, (140, 38, 10)))
    c = tono(c, (255, 222, 120), suave(0.34, 0.12, np.abs(np.hypot(a, b) - 0.58)) * suave(0.1, 0.5, a * 0.6 - b * 0.8) * 0.9)
    c = tono(c, (255, 253, 240), suave(0.30, 0.22, np.hypot(a + 0.30, b - 0.36)))
    return tono(c, (26, 14, 24), suave(0.80, 0.90, r)), r < 1.0


#: Centro, radio y hacia dónde miran: dos grandes al frente y seis menudos.
OJOS = [(np.array((s * x, y, z)), r, unitario((s * a, b, -1))) for s in (1, -1) for x, y, z, r, a, b in ((2.35, 20.6, -16.5, 2.2, 0.18, 0.12), (5.3, 21.2, -14.2, 1.35, 1.0, 0.2), (1.6, 23.9, -14.9, 1.0, 0.15, 0.6), (4.3, 23.9, -12.6, 0.95, 1.0, 0.7))]

PALETA = {
    "quitina": dict(c=(1, 1, 1), pinta=quitina, brillo=0.30, fino=14, bulto=lambda P: 0.16 * hebras(P, (0, -0.3, 1), 0.5, 2.0, 4)),
    "coraza": dict(c=(1, 1, 1), pinta=coraza, brillo=0.28, fino=16, bulto=lambda P: 0.16 * hebras(P, (0, -0.3, 1), 0.5, 2.0, 4)),
    "tapiz": dict(c=(1, 1, 1), pinta=tapiz, brillo=0.16, fino=16, bulto=lambda P: 0.22 * (_bordado(P)[0] > 0)),
    "negro": dict(c=(20, 16, 32), brillo=0.35),
    "quelicero": dict(c=(1, 1, 1), brillo=0.55, fino=22, pinta=lambda P, N: tono(quitina(P, N) * 0.9, np.array(ORO) * hilo(P, (1, 0, 0), 41)[..., None], suave(0.62, 0.45, np.abs(P[..., 1] - 15.4)) + suave(0.4, 0.25, np.abs(P[..., 1] - 13.9)))),
    "marfil": dict(c=(1, 1, 1), pinta=lambda P, N: hueso(P, N), brillo=0.4, filo=0.25),
    "oro": dict(c=ORO, pinta=lambda P, N: hilo(P, (1, 0.2, 0), 51), brillo=0.25),
}
for _n, (_s, _d, _a, _b, _c) in LEG.items():
    PALETA[f"femur{_n}"] = dict(c=(1, 1, 1), brillo=0.22, pinta=pata(_a, _b, ((0.30, 0.9, ORO), (0.42, 0.5, MARFIL), (0.90, 2.0, ORO))))
    PALETA[f"tibia{_n}"] = dict(c=(1, 1, 1), brillo=0.22, pinta=pata(_b, _c, ((0.02, 1.4, ORO), (0.33, 2.6, ORO), (0.385, 0.6, MARFIL), (0.60, 1.9, ORO), (0.65, 0.5, MARFIL)), True))
for _j, _s in enumerate((1, -1)):
    PALETA[f"mano{_j}"] = dict(c=(1, 1, 1), brillo=0.22, pinta=pata(HUESOS[f"mano{_j}"][1], HUESOS[f"dedo{_j}"][1], ((0.14, 1.8, ORO), (0.5, 0.7, MARFIL), (0.62, 1.4, ORO))))


def esculpir(px=3.2):
    m = Molde(PALETA, px)
    eje = {h: e for h, (_, e) in HUESOS.items()}
    # --- El cuerpo ---------------------------------------------------------------------------------------------------------------
    m.pon(m.bola((0, 18.6, -2.6), (7.4, 4.6, 8.6)), "coraza", 0, "tronco")
    m.pon(m.bola((0, 20.4, -12.0), (6.0, 4.7, 4.9)), "coraza", 3.0, "tronco")
    m.quita(m.bola((0, 23.8, -1.0), (1.1, 1.2, 1.8)), 1.0, "tronco")
    m.pon(m.tubo([(0, 19, 3), (0, 20.0, 8)], (3.0, 2.4)), "quitina", 1.5, "tronco")
    for c, r, d in OJOS:
        m.pon(m.bola(c - d * r * 0.55, r * 1.22), "negro", 0.7, "tronco")
    for n, (s, d, a, b, c) in LEG.items():
        m.pon(m.hueso(a - d * 2.5, a + d * 0.5, 2.4, 2.2), "quitina", 1.2, "tronco")
    with m.en(VIENTRE, TUMBA):
        m.pon(m.bola((0, 0, 0), (11.0, 10.4, 14.4)), "tapiz", 0, "abdomen")
        m.pon(m.bola((0, 1.2, 5.0), (10.6, 10.0, 9.0)), "tapiz", 3, "abdomen")
        m.pon(m.hueso((0, -2.6, 12.6), (0, -3.4, 15.6), 2.6, 1.3), "quitina", 1.5, "abdomen")
    for n, (s, d, a, b, c) in LEG.items():
        m.pon(m.tubo([a, a + (b - a) * 0.45, b], (1.75, 2.2, 1.6)), f"femur{n}", 0, f"femur{n}")
        m.pon(m.tubo([b, b + (c - b) * 0.38, b + (c - b) * 0.72, c], (1.75, 1.6, 0.95, 0.12)), f"tibia{n}", 0, f"tibia{n}")
    # --- Las mallas -----------------------------------------------------------------------------------------------------------------
    m.pieza("tronco", eje["tronco"])
    m.funda("tronco", [(0, 20.4, -18.6), (0, 20.2, -12), (0, 18.8, -4), (0, 19.6, 8.6)], 12, (0.045, 0.14, 0.26, 0.38, 0.52, 0.68, 0.82, 0.95), puntas="ab")
    for c, r, d in OJOS:
        m.estampa(c + d * (r * 0.66 + 0.30), d, r * 2.3, r * 2.3, lambda a, b, r=r * 1.12: ojo(a / r, b / r), luz=True, px=6)
    m.pieza("abdomen", eje["abdomen"], tuple(VIENTRE))
    with m.en(VIENTRE, TUMBA):
        m.funda("abdomen", [(0, 0, -14.6), (0, 0, 0), (0, -2.2, 16.6)], 16, (0.03, 0.12, 0.26, 0.42, 0.58, 0.72, 0.84, 0.93, 0.99), puntas="ab")
        # La corona de púas, con su engaste.
        for s in (1, -1):
            for z, x, y, l in ((-7.0, 6.2, 6.6, 5.0), (0.2, 8.0, 7.0, 6.4), (7.2, 7.6, 6.2, 5.6), (12.2, 4.0, 5.0, 4.4)):
                p, d = np.array((s * x, y, z)), unitario((s * x * 0.75, y, z * 0.5))
                m.cuerno([p - d * 0.6, p + d * 0.9], (1.9, 1.5), "oro", 6, 2, puntas="b", curvo=False, parte="engaste", px=4.5)
                m.cuerno([p + d * 0.4, p + d * l * 0.55, p + d * l + (0, 0.5, 1.3)], (1.05, 0.72, 0.06), "marfil", 5, 3, puntas="b", parte="pua", px=5.5)
    for n, (s, d, a, b, c) in LEG.items():
        m.pieza(f"femur{n}", eje[f"femur{n}"])
        m.funda(f"femur{n}", [a - (b - a) * 0.10, b + (b - a) * 0.05], 6, (0.02, 0.30, 0.64, 0.95), puntas="ab", arriba=d)
        m.cuerno([b - d * 0.4 + (0, 0.6, 0), b + d * 1.6 + (0, 3.0, 0), b + d * 4.0 + (0, 5.4, 0)], (1.0, 0.68, 0.05), "marfil", 4, 3, puntas="b", parte="pua", px=5.5)
        m.pieza(f"tibia{n}", eje[f"tibia{n}"], tuple((np.array(b) + c) / 2))
        m.funda(f"tibia{n}", [b - (c - b) * 0.045, c], 5, (0.02, 0.22, 0.42, 0.72, 0.90), puntas="aB", arriba=d)
        # Los cepillos, como los de las arañas de seda.
        for t, h in ((0.27, 4.6), (0.54, 3.8)):
            p, q = b + (c - b) * t, b + (c - b) * (t + 0.16)
            m.flecos([p + d * 0.9, q + d * 0.7], unitario(d + (0, -1.1, 0)), h, lambda t, h: tonos(t, (0, (110, 64, 26)), (0.5, (226, 150, 40)), (1, (255, 214, 110))), 1, 1.25, 0.2, raiz=0.05, px=5, semilla=int(n) + 9)
    for j, s in enumerate((1, -1)):
        m.pieza(f"quelicero{j}", eje[f"quelicero{j}"])
        m.cuerno([(s * 2.4, 18.8, -14.2), (s * 2.7, 16.6, -17.4), (s * 2.9, 12.0, -17.8)], (2.4, 2.7, 1.75), "quelicero", 7, 4, puntas="b", parte=f"quelicero{j}", con=("quelicero",))
        m.cuerno([(s * 2.9, 12.2, -18.2), (s * 3.3, 8.6, -19.0), (s * 1.6, 5.2, -17.2)], (1.15, 0.92, 0.06), "marfil", 5, 4, puntas="b", parte="colmillo", px=5.5)
        m.pieza(f"palpo{j}", eje[f"palpo{j}"])
        p, q, r = (np.array(eje[f"{h}{j}"]) for h in ("palpo", "mano", "dedo"))
        m.cuerno([p, (p + q) / 2, q], (1.45, 1.6, 1.25), "quitina", 5, 3, puntas="ab", parte=f"palpo{j}", curvo=False)
        m.pieza(f"mano{j}", eje[f"mano{j}"])
        m.cuerno([q, q + (r - q) * 0.45, q + (r - q) * 0.78, r], (1.35, 1.25, 1.5, 0.35), f"mano{j}", 5, 5, puntas="ab", parte=f"mano{j}", curvo=False)
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def _gira(eje, grados):
    """Los grados x, y, z de dar esa vuelta alrededor de un eje."""
    x, a = unitario(eje), np.radians(grados)
    k = np.array(((0, -x[2], x[1]), (x[2], 0, -x[0]), (-x[1], x[0], 0)))
    return tuple(sueltos(np.eye(3) + np.sin(a) * k + (1 - np.cos(a)) * k @ k))


def _patas_a(sube, dobla, cuales=LEG):
    """Las patas, levantadas desde la cadera y dobladas por la rodilla, cada una hacia su lado. @param sube, dobla grados, o una función de la pata"""
    sale = {}
    for n in cuales:
        d = LEG[n][1]
        e = np.cross((0, 1, 0), d)
        for h, g in (("femur", sube), ("tibia", dobla)):
            sale[h + n] = _gira(e, -(g(n) if callable(g) else g))
    return sale


def figura(molde):
    f = montar("tejedora", 1.7, 3.4, 2.9, HUESOS, molde)
    for n, (s, d, *_) in LEG.items():
        f.pata(f"punta{n}", f"femur{n}", f"tibia{n}", dobla=(0, 1, 0))
    for j in "01":
        f.pata(f"dedo{j}", f"palpo{j}", f"mano{j}", dobla=(0, 1, 0), planta=False)
    f.mira("tronco", 0.35, 14, 20)
    f.muelle("abdomen", "gx", 60, 5, frente=-1.6, sube=3.5, tope=22).muelle("abdomen", "gy", 50, 5, giro=-9, lado=-2, tope=20)
    f.onda("abdomen", "t", 0.018, 0.42).onda("quelicero0", "gz", 3, 0.9, 0.0, "quieto").onda("quelicero1", "gz", 3, 0.9, 0.5, "quieto")
    nada = {h: (0, 0, 0) for h in ("abdomen", "quelicero0", "quelicero1", "@dedo0", "@dedo1")}
    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    abre = lambda a, x=0.0: {"quelicero0": (x, 0, a), "quelicero1": (x, 0, -a)}

    # Teje: un palpo pasa por encima del otro una y otra vez.
    def teje(t0, t1, veces):
        sale = []
        for i in range(veces * 2 + 1):
            t, s = t0 + (t1 - t0) * i / (veces * 2), 1 if i % 2 else -1
            a, b = (-4.8, 5.0 + 1.6 * s, -1.8 * s), (4.8, 5.0 - 1.6 * s, 1.8 * s)
            sale.append((round(t, 4), {"@dedo0": a if s > 0 else (-1.2, 2.2, -0.6), "@dedo1": b if s < 0 else (1.2, 2.2, -0.6)}))
        return sale

    f.marcha("reposo", 7.2, rumbo="quieto", claves=[
        (0, {**c(0), **nada}), *teje(0.04, 0.40, 5), (0.20, c(-0.9, 0.3)), (0.38, c(0.1)), (0.44, {"@dedo0": (0, 0, 0), "@dedo1": (0, 0, 0)}),
        # Tantea el suelo con una pata delantera.
        (0.46, {"@punta00": (0, 0, 0)}), (0.51, {**c(-0.3, 0.6, 3, -0.5), "@punta00": (-2, 9, -4)}), (0.55, {"@punta00": (-3.5, 2.5, -6)}), (0.575, {"@punta00": (-3.5, 5.5, -5.4)}), (0.60, {"@punta00": (-3.5, 2.5, -6)}), (0.625, {"@punta00": (-3.5, 6.0, -5)}), (0.68, {**c(-0.8, 0.2, 0), "@punta00": (0, 0, 0)}),
        (0.72, {"abdomen": (0, 0, 0)}), (0.76, {"abdomen": (-9, 6, 0), "@punta31": (0, 0, 0)}), (0.80, {"abdomen": (-7, -7, 0), "@punta31": (-3, 4, 2)}), (0.84, {"abdomen": (-10, 6, 0), "@punta31": (0, 0, 0)}), (0.90, {"abdomen": (2, 0, 0)}),
        (1, {**c(0), **nada})])
    # Ocho patas en dos tandas, con una ola de detrás adelante.
    fase = {f"punta{k}{j}": (0.5 * ((k + j) % 2) + 0.055 * (3 - k)) % 1 for k in range(4) for j in range(2)}
    va = lambda y, s: {**c(y, 0, 0, 0.5 * s, 1.6 * s, 1.5 * s), "abdomen": (0, -3.5 * s, -2 * s)}
    f.marcha("paso", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.25, va(0.2, 0)), (0.5, va(-0.6, -1)), (0.75, va(0.2, 0)), (1, va(-0.6, 1))], alto=5.5, apoyo=0.62, punta=0)
    f.marcha("carrera", 30, 5.1, fase, [(0, va(-2.6, 1.3)), (0.25, va(-1.2, 0)), (0.5, va(-2.6, -1.3)), (0.75, va(-1.2, 0)), (1, va(-2.6, 1.3))], alto=8.0, apoyo=0.48, punta=0)
    f.marcha("gira", 46, 90, fase, [(0, va(-0.8, 1)), (0.5, va(-0.8, -1)), (1, va(-0.8, 1))], rumbo="giro", alto=5.5)
    f.marcha("lado", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.5, va(-0.6, -1)), (1, va(-0.6, 1))], rumbo="lado", alto=5.5, apoyo=0.62, punta=0)

    alza = lambda a, b=0.0: {"@punta00": (4 * a, 30 * a, 7 * a + b), "@punta01": (-4 * a, 30 * a, 7 * a - b), "@punta10": (5 * a, 17 * a, -6 * a - b), "@punta11": (-5 * a, 17 * a, -6 * a + b)}
    quietas = {f"@punta{n}": (0, 0, 0) for n in LEG}
    # Muerde: se echa encima y cierra los colmillos.
    f.gesto("muerde", [
        (0, {}), (0.13, {**c(3.0, 4.5, 12), **abre(20, 26), "abdomen": (-10, 0, 0), "@punta00": (0, 11, 3), "@punta01": (0, 11, 3)}, "frena"),
        (0.25, {**c(-5.0, -9.5, -12), **abre(-5, -22), "abdomen": (8, 0, 0), "@punta00": (4, 0, -11), "@punta01": (-4, 0, -11), "@punta10": (3, 0, -5), "@punta11": (-3, 0, -5)}, "golpe"),
        (0.36, {**c(-5.4, -8.5, -9), **abre(8, -6)}, "frena"), (0.44, {**c(-4.2, -6.5, -6), **abre(-4, -16)}),
        (0.64, {**c(0), **nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Avisa de que va a saltar: se planta en alto, enseña los colmillos y se agacha como un muelle.
    f.gesto("prepara", [
        (0, {}), (0.22, {**c(4.5, 3.0, 24), **alza(1.0), **abre(26, 20), "abdomen": (-14, 0, 0)}, "rebota"),
        *[(0.30 + 0.07 * i, {**alza(1.0, 2.4 * (-1) ** i), **abre(26 + 6 * (-1) ** i, 20)}) for i in range(5)],
        (0.80, {**c(-9.0, 6.5, 7), **quietas, **abre(10), "abdomen": (2, 0, 0)}, "golpe"), (1.0, {**c(-10.5, 8.5, 9), "abdomen": (-3, 0, 0)})],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.4)
    # En el aire: patas atrás al despegar y abiertas al frente para caer encima.
    f.gesto("salta", [
        (0, {**c(-4, 0, 16), **_patas_a(-18, 26), **abre(8)}), (0.12, {**c(2, 0, 30), **_patas_a(lambda n: -46 if n[0] in "23" else -20, lambda n: 58 if n[0] in "23" else 40), "abdomen": (16, 0, 0)}, "frena"),
        (0.48, {**c(3, 0, 4), **_patas_a(lambda n: 16 if n[0] in "01" else -24, lambda n: 26 if n[0] in "01" else 30), "abdomen": (-6, 0, 0), **abre(24, 10)}), (0.86, {**c(2, 0, -12), **_patas_a(lambda n: 2 if n[0] in "01" else -8, lambda n: 16 if n[0] in "01" else 10), "abdomen": (-20, 0, 0), **abre(28, 20)}), (1.1, {**c(2, 0, -14), **_patas_a(-4, 8)})],
        marcas={"cae": 1.0}, planta=False, entra=0.05, ondas=0, mirada=0)
    f.gesto("cae", [
        (0, {**c(-4, 0, -8), **_patas_a(8, -6)}), (0.07, {**c(-12.0, 0, 2), "abdomen": (4, 0, 0), **abre(-4), **{f"@punta{n}": tuple(LEG[n][1] * 3.0) for n in LEG}}, "golpe"),
        (0.22, {**c(-9.5, 0, -2), "abdomen": (-12, 0, 0)}, "frena"), (0.34, c(-10.4, 0, 0)), (0.52, {"abdomen": (4, 0, 0), **c(-3, 0, 0)}), (0.72, {**c(0), **nada, **quietas})], marcas={"golpe": 0.07}, entra=0.03, ondas=0, mirada=0.2)
    # Lanza la telaraña: dobla el vientre por encima de la cabeza y da el latigazo.
    f.gesto("teje", [
        (0, {}), (0.2, {**c(-2.5, 1.5, -6), "abdomen": (-34, 0, 0), "@dedo0": (-3, 5, 2), "@dedo1": (3, 5, 2)}), (0.5, {**c(-5.0, 2.5, -14), "abdomen": (-92, 0, 0), **abre(10)}, "frena"),
        *[(0.56 + 0.07 * i, {"abdomen": (-92 + 4 * (-1) ** i, 7 * (-1) ** i, 0)}) for i in range(5)], (0.90, {**c(-3.0, 4.5, -8), "abdomen": (-74, 0, 0)}),
        (1.0, {**c(-7.5, -5.0, -22), "abdomen": (-122, 0, 0), **abre(22)}, "golpe"), (1.14, {**c(-6.5, -3.5, -18), "abdomen": (-112, 0, 0)}, "frena"), (1.45, {**c(-2, 0, -3), "abdomen": (-18, 0, 0), **abre(0)}), (1.7, {**c(0), **nada})],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.3)
    # Se alza sobre las patas de atrás y chilla; al caer, pisa con todas.
    f.gesto("ruge", [
        (0, {}), (0.28, {**c(-5, 3, -6), "abdomen": (8, 0, 0)}), (0.60, {**c(9.0, 9.0, 46), **alza(1.25), **abre(34, 30), "abdomen": (-30, 0, 0), "@dedo0": (5, 12, 6), "@dedo1": (-5, 12, 6)}, "rebota"),
        *[(0.70 + 0.075 * i, {**alza(1.25, 3.4 * (-1) ** i), **abre(34 + 8 * (-1) ** i, 30), "@dedo0": (5, 12 + 2 * (-1) ** i, 6), "@dedo1": (-5, 12 - 2 * (-1) ** i, 6)}) for i in range(8)],
        (1.34, {**c(-8.5, -4, -8), **quietas, **abre(6), "abdomen": (9, 0, 0), "@dedo0": (0, 0, 0), "@dedo1": (0, 0, 0)}, "golpe"), (1.5, {**c(-5.5, -3, -3), "abdomen": (-6, 0, 0)}, "frena"), (1.8, {**c(0), **nada, **quietas})],
        marcas={"golpe": 1.34}, ondas=0.2, mirada=0.3)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.8, 2.4, 5, 0, 3), **abre(16, 8), "abdomen": (-12, 7, 0)}, "frena"), (0.18, {**c(0.5, -0.5, -2, 0, -1), "abdomen": (5, -3, 0), **abre(-3)}), (0.36, {**c(0), **nada})], suma=True)
    # Salta del golpe, cae panza arriba y las patas se le cierran.
    tumbo = lambda y, gz, gx=0.0: {"raiz": dict(sitio=(0, y, 0), giro=(gx, 0, gz))}
    f.gesto("muere", [
        (0, {}), (0.12, {**c(3, 2, 22), **_patas_a(lambda n: 30 if n[0] in "01" else 0, -20), **abre(30, 20)}, "frena"), (0.42, {**c(-9, 0, -4, 0, 6), **_patas_a(20, 26), **abre(4)}, "golpe"), (0.62, {**c(-7, 0, 3, 0, -5), **_patas_a(14, 10)}),
        (0.80, {**tumbo(0, 0), **c(-10, 0, 0), **_patas_a(18, 20)}), (1.06, {**tumbo(33, 100), **c(0), **_patas_a(-10, 26), "abdomen": (-8, 0, 0)}, "frena"),
        (1.30, {**tumbo(33.5, 180, 8), **c(0), **_patas_a(-4, 6), "abdomen": (0, 0, 0)}, "golpe"), (1.40, {**tumbo(35.5, 184, 5), **_patas_a(-14, 16)}, "frena"), (1.50, {**tumbo(33.5, 180, 9), **_patas_a(-10, 0)}, "golpe"),
        # Se cierra como un puño; dos patas dan el último tirón.
        (1.95, {**_patas_a(lambda n: -46 - 4 * int(n[1]), lambda n: -34 - 4 * int(n[0])), **abre(14, 10)}), (2.06, {**_patas_a(lambda n: -22 if n in ("10", "21") else -48, lambda n: 4 if n in ("10", "21") else -40)}, "frena"), (2.24, {**_patas_a(-54, -48), **abre(4)}), (2.5, {**tumbo(33.5, 180, 9), **_patas_a(-57, -54), **abre(2)})],
        marcas={"golpe": 1.3}, planta=False, entra=0.06, ondas=0, mirada=0)
    return f


__all__ = ["HUESOS", "esculpir", "espejo", "figura"]
