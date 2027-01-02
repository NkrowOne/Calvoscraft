"""El búho mensajero que se lleva en el hombro: formas redondeadas, sin cajas ni escalones (redondas.py)."""
import numpy as np

from criaturas.criatura import junta, montar
from criaturas.redondas import Redonda, Redondas
from escultor import giro

PARDO, OSCURO, CREMA, TOSTADO, AMBAR = (156, 108, 68), (108, 70, 46), (246, 228, 190), (206, 160, 110), (255, 184, 40)
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 1.4, 0)),
    "cabeza": ("cuerpo", (0, 12.2, 0)),
    **{h: v for j, s in ((0, 1), (1, -1)) for h, v in {
        f"ala{j}": ("cuerpo", (s * 4.3, 11.0, 0.6)), f"penacho{j}": ("cabeza", (s * 2.6, 19.2, -2.6)), **{f"{p}{j}": ("cabeza", (s * 2.45, 15.7, -4.2)) for p in ("ojo", "parpado")}}.items()},
}


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def uves(x, y, ancho, alto, abre, grueso):
    """Plumas marcadas en uve, en filas que se alternan."""
    fila = y / alto
    u = np.abs((x / ancho + 0.5 * (np.floor(fila) % 2)) % 1 - 0.5)
    return (np.abs(fila % 1 - 0.42 - 0.9 * u) < grueso) & (u < abre)


def lomo(P, n):
    x, y, z = P.T
    c = np.ones((len(x), 3)) * PARDO
    c[uves(x, y, 3.1, 2.9, 0.28, 0.12) & (n[:, 2] > 0.75) & (np.abs(x) < 4.4) & (y > 3) & (y < 19)] = (190, 142, 96)
    return c


def pecho(P, n):
    x, y, z = P.T
    c = np.ones((len(x), 3)) * CREMA
    c[uves(x, y - 1.2, 2.6, 2.5, 0.33, 0.13) & (y > 1.6) & (y < 9.0)] = TOSTADO
    return c


def ala(P, n):
    """Dos filas de plumas cortas y, debajo, las largas."""
    x, y, z = P.T
    c = np.ones((len(x), 3)) * OSCURO
    for alto, z0 in ((8.4, 0), (5.8, 1.15)):
        c[np.abs(y - alto - 0.9 * np.abs((((z - z0) / 2.3) % 1) * 2 - 1) ** 2) < 0.28] = (176, 126, 82)
    c[(y < 5.4) & (np.abs(((z + 0.5) / 2.3) % 1 - 0.5) > 0.42)] = (84, 54, 38)
    return c


def ojo(s):
    """Abierto: ámbar, con la pupila grande y un brillo. La sombra de la ceja cae por arriba."""
    def pinta(a, b):
        c = np.array(AMBAR, float) * (1.04 - 0.20 * np.clip((b + 0.2) / 2, 0, 1))[..., None]
        c[np.hypot(a, b) > 1.62] = (206, 120, 24)
        c[np.hypot(a + s * 0.25, b + 0.05) < 1.14] = (38, 27, 27)
        c[np.hypot(a + s * 0.25 + 0.45, b - 0.50) < 0.42] = (255, 255, 255)
        return c, np.hypot(a, b) < 1.95
    return pinta


def cerrado(a, b):
    return np.ones((*a.shape, 3)) * (74, 47, 35), (np.abs(b + 0.55 - 0.20 * a * a) < 0.26) & (np.abs(a) < 1.7)


PALETA = {
    "pluma": dict(c=(1, 1, 1), pinta=lomo), "pecho": dict(c=(1, 1, 1), pinta=pecho), "ala": dict(c=(1, 1, 1), pinta=ala),
    "oscuro": dict(c=OSCURO), "cara": dict(c=CREMA), "pico": dict(c=(246, 168, 56)), "punta": dict(c=TOSTADO),
}


def esculpir():
    m = Redondas()
    pon = lambda h, e: m.pon(h, e, PALETA, HUESOS[h][1])
    e = Redonda(((-5, -1, -6), (5, 4, 3)), 0.25)
    for s in (-1, 1):
        dedos = [e.cojin((s * 2.1 + k * 1.15, 0.62, -2.2 - 0.5 * (k == 0)), (0.72, 0.62, 1.9), 2.8) for k in (-1, 0, 1)]
        e.forma(e.unir(np.minimum.reduce(dedos), e.cojin((s * 2.1, 1.0, -0.6), (1.5, 1.0, 1.5), 2.6), 0.4), "pico", 48)
    pon("raiz", e)
    e = Redonda(((-7, -1, -7), (7, 16, 9)), 0.35, 2.5)
    e.forma(e.unir(e.cojin((0, 7.2, 0.2), (4.7, 6.8, 4.4), 2.7), e.cojin((0, 4.9, 0.1), (5.1, 4.3, 4.8), 2.6), 1.5), "pluma", 150, [(e.cojin((0, 6.0, -4.7), (3.9, 5.5, 3.4), 2.3), "pecho")])
    e.forma(np.minimum.reduce([e.cojin((k * 1.55, 1.9, 4.9), (1.0, 0.5, 2.4), 3, giro(x=-24, y=k * 9)) for k in (-1, 0, 1)]), "oscuro", 40)
    e.relleno((0, 7.0, 0.1), (3.0, 4.7, 2.8))
    pon("cuerpo", e)
    e = Redonda(((-7, 9, -8), (7, 22, 7)), 0.3, 2.5)
    e.forma(e.cojin((0, 15.6, -0.1), (5.7, 4.8, 5.0), 2.8), "pluma", 120)
    for s in (-1, 1):  # los dos discos de la cara, planos, para que los ojos asienten
        e.forma(e.cojin((s * 2.45, 15.7, -4.45), (3.05, 3.15, 1.0), 2.3), "cara", 40)
    e.forma(e.tubo([(0, 15.4, -5.2), (0, 14.0, -6.3), (0, 13.0, -6.2)], (0.9, 0.66, 0.25)), "pico", 30)
    e.relleno((0, 15.6, -0.1), (3.7, 3.2, 3.3))
    pon("cabeza", e)
    for j, s in ((0, 1), (1, -1)):
        e = Redonda(((min(s * 2, s * 9), 0, -5), (max(s * 2, s * 9), 14, 8)), 0.3, 2.5)
        g = giro(x=-9, z=s * 4)
        puntas = [e.cojin((s * 5.05, y + 1.2, z + 1.0), (0.7, 2.7, 1.3), 2.6, g) for z, y in ((-0.6, 3.7), (1.6, 3.0), (3.7, 3.1))]
        e.forma(e.unir(e.cojin((s * 4.9, 7.7, 0.9), (1.0, 4.6, 3.5), 2.7, g), np.minimum.reduce(puntas), 0.5), "ala", 90)
        pon(f"ala{j}", e)
        # El penacho nace junto al pico, como una ceja: de ahí, el gesto serio.
        e = Redonda(((min(0, s * 9), 15, -7), (max(0, s * 9), 26, 2)), 0.3)
        e.forma(e.tubo([(s * 0.9, 17.4, -5.4), (s * 2.6, 19.1, -4.5), (s * 4.3, 20.9, -2.9), (s * 5.3, 23.4, -2.0)], (0.45, 1.0, 1.25, 0.25)), "oscuro", 50, [(21.9 - e.p[..., 1], "punta")])
        pon(f"penacho{j}", e)
        # El ojo abierto y, justo detrás, el cerrado. El que no toca va encogido dentro de la cabeza.
        m.plano(f"ojo{j}", (s * 2.45, 15.7, -5.72), (0, 0, -1), (4.0, 4.0), ojo(s), HUESOS[f"ojo{j}"][1], trozos=(4, 3))
        m.plano(f"parpado{j}", (s * 2.45, 15.7, -5.58), (0, 0, -1), (3.6, 2.4), cerrado, HUESOS[f"parpado{j}"][1])
    return m


# --- Moverlo ----------------------------------------------------------------------------------------------------------------
#: Los ojos, abiertos y cerrados.
ABRE, CIERRA = ({f"{p}{j}": dict(talla=1.0 if p == q else 0.01) for p in ("ojo", "parpado") for j in (0, 1)} for q in ("ojo", "parpado"))


def parpadeo(t, queda=0.04, dura=1.0, cual="01"):
    """@param dura en una marcha, los segundos del ciclo @param cual si solo guiña uno: 0, el derecho, o 1"""
    return [((t + d) / dura, {h: v for h, v in q.items() if h[-1] in cual}, "lineal") for d, q in ((-0.04, ABRE), (0, CIERRA), (queda, CIERRA), (queda + 0.05, ABRE))]


def alas(z, y=0, x=0, junto=None):
    """Lo que abre las alas: 0, plegadas; 90, en cruz. @param junto lo que abre la del lado de la cabeza de quien lo lleva, que tiene menos sitio, si no es lo mismo"""
    return {"ala0": (x, y, z if junto is None else junto), "ala1": (x, -y, -z)}


def penachos(gx=0, abre=0):
    return {"penacho0": (gx, 0, -abre), "penacho1": (gx, 0, abre)}


def figura(molde):
    f = montar("buho", 0.36, 0.5, 0.6, HUESOS, molde)
    f.mira("raiz", 0.6, 0, 30).mira("cabeza", 0.5, 16, 45)
    f.onda("cuerpo", "t", 0.008, 0.34)
    # Se echa hacia el lado contrario al que lo llevan y entreabre las alas si cae.
    f.muelle("cuerpo", "gx", 70, 7, frente=-0.9, tope=9).muelle("cuerpo", "gz", 70, 6, lado=1.6, giro=3.5, tope=12)
    f.muelle("ala0", "gz", 80, 7, sube=-0.4, tope=4).muelle("ala1", "gz", 80, 7, sube=2.2, tope=26)
    f.muelle("penacho0", "gx", 90, 7, frente=3, sube=3, tope=24).muelle("penacho1", "gx", 80, 6, frente=3.3, sube=3.3, tope=26)
    cuerpo = lambda y=0, g=(0, 0, 0), t=1.0: {"cuerpo": dict(sitio=(0, y, 0), giro=g, talla=t)}
    cabeza = lambda x=0, y=0, z=0, sube=0: {"cabeza": dict(giro=(x, y, z), sitio=(0, sube, 0))}
    quieto = {**cuerpo(), **cabeza(), **alas(0), **penachos(), **ABRE}
    # La cabeza de quien lo lleva le quita sitio al volverse: se echa hacia fuera y, si además mira abajo o arriba, da un paso atrás o adelante. Lo gradúan cliente/CriaturaPuesta.java y puesta.py.
    f.valor("aparta", [(0, {"raiz": dict(sitio=(0, 0, 0)), **cuerpo()}), (1, {"raiz": dict(sitio=(-2.2, 0, 0)), "cuerpo": dict(sitio=(-1.4, 0, 0), giro=(0, 0, 15))}, "lineal")])
    f.valor("atras", [(0, {"raiz": dict(sitio=(0, 0, 0)), **cuerpo()}), (1, {"raiz": dict(sitio=(-0.6, 0, 4.2)), "cuerpo": dict(sitio=(0, 0, 1.4), giro=(8, 0, 4))}, "lineal")])
    f.valor("delante", [(0, {"raiz": dict(sitio=(0, 0, 0)), **cuerpo()}), (1, {"raiz": dict(sitio=(-1.0, 0, -4.6)), "cuerpo": dict(sitio=(0, 0, -1.6), giro=(-8, 0, 5))}, "lineal")])

    # Mira de golpe a un lado y al otro, ladea la cabeza y se ahueca como una bola.
    f.marcha("reposo", 6.5, rumbo="quieto", claves=[(t / 6.5, *q) for t, *q in junta(
        [(0, quieto), (0.80, {**cabeza(), **cuerpo()}), (0.94, cabeza(3, 62, -5), "rebota"), (1.0, cuerpo(0, (0, 4, 6))), (1.75, cabeza(5, 66, -6)),
         (1.92, cabeza(2, -52, -3), "rebota"), (2.0, cuerpo(0, (0, -4, 6))), (2.75, cabeza(0, -57, -4)),
         (2.92, cabeza(4, -6, 0), "rebota"), (3.0, cuerpo()), (3.14, {**cabeza(4, -6, 0), **penachos()}), (3.34, {**cabeza(2, -10, 32), **penachos(-10, 6)}, "rebota"), (4.05, {**cabeza(3, -8, 34), **penachos(-8, 5)}), (4.24, {**cabeza(0, 0, 0), **penachos()}, "rebota"),
         (4.42, {**cuerpo(), **alas(0), **ABRE, **penachos()}), (4.66, {**cuerpo(0.2, (0, 0, 0), 1.085), **cabeza(-7, 0, 0, -0.9), **alas(20, 0, 0, 5), **penachos(14, 16), **CIERRA}, "frena")],
        [(4.72 + 0.055 * i, {**cuerpo(0.2, (0, 6.5 * (-1) ** i, 0), 1.085 - 0.004 * i), **cabeza(-7, -9 * (-1) ** i, 0, -0.9), **alas(20 + 8 * (-1) ** i, 0, 0, 4 - 3 * (-1) ** i)}) for i in range(8)],
        [(5.24, {**cuerpo(0.2, (0, 0, 0), 1.05), **cabeza(-5, 0, 0, -0.7), **alas(12, 0, 0, 3), **CIERRA}), (5.5, {**CIERRA, **penachos(8, 10)}), (5.56, ABRE, "lineal"), (5.8, {**cuerpo(), **cabeza(2), **alas(0), **penachos()}), (6.5, quieto)],
        parpadeo(0.84), parpadeo(1.82), parpadeo(3.7, 0.12, 1.0, "0"), parpadeo(6.15))])

    # Cuando quien lo lleva corre: se bambolea de una pata a otra, con el ala de fuera abierta para no caerse y la cabeza quieta.
    p = lambda s, y, a: {"raiz": dict(sitio=(-0.8, y, 0)), **cuerpo(0, (-5, 3 * s, 8 + 5 * s)), **cabeza(5, -3 * s, -6 - 4.5 * s, -0.5 * y), **alas(a + 8 - 8 * s, 16, 0, 3), **penachos(6 + 4 * y, 3)}
    f.marcha("paso", 110, 4.3, claves=[(0, {**p(1, 0, 24), **ABRE}), (0.25, p(0, 0.9, 34)), (0.5, p(-1, 0, 24)), (0.75, p(0, 0.9, 34)), (1, {**p(1, 0, 24), **ABRE})])

    # Al caer, salta hacia fuera y aletea en el aire junto al hombro: tres golpes de ala por vuelta.
    golpe = lambda t, y: [(t, {**alas(80, -12, 6, 72), **cuerpo(0, (-3, 0, 6 + 2.5 * y)), "raiz": dict(sitio=(-7.5, 4.6, 0))}), (t + 0.17, {**alas(20, 16, -6, 14), **cuerpo(0, (-9, 0, 6 - 2.5 * y)), "raiz": dict(sitio=(-7.5, 7.0, 0))}, "golpe"), (t + 0.22, {**alas(14, 12, -4, 10)}, "frena")]
    f.gesto("aletea", junta([(0, {**ABRE, **cabeza(-9), **penachos(16, 8)})], golpe(0, 1), golpe(0.36, -1), golpe(0.72, 1), [(1.08, {**golpe(0, 1)[0][1], **ABRE, **cabeza(-9), **penachos(16, 8)}), (0.3, cabeza(-13, 14, 5)), (0.75, cabeza(-12, -14, -5))]), bucle=True, entra=0.1, ondas=0, mirada=0.3)

    # Ulula: coge aire, un «uh» corto y otro largo, con el pecho hinchado y los ojos cerrados.
    f.gesto("ulula", junta([
        (0, quieto), (0.26, {**cuerpo(0.5, (6, 0, 0), 1.05), **cabeza(10, 0, 0, 0.5), **alas(8, 0, 0, 2), **penachos(-8, 4)}, "frena"),
        (0.38, {**cuerpo(0, (-9, 0, 0), 1.0), **cabeza(-13, 0, 0, -0.7), **alas(18, 0, 0, 4), **penachos(12, 8)}, "golpe"), (0.50, {**cuerpo(0, (-7, 0, 0), 1.0), **cabeza(-9, 0, 0, -0.4)}),
        (0.70, {**cuerpo(0.6, (7, 0, 0), 1.075), **cabeza(12, 0, 0, 0.6), **alas(11, 0, 0, 2), **penachos(-10, 4)}, "frena"),
        (0.84, {**cuerpo(0, (-12, 0, 0), 1.03), **cabeza(-15, 0, 0, -0.9), **alas(28, 0, 0, 5), **penachos(16, 12)}, "golpe")],
        [(0.90 + 0.06 * i, {**cabeza(-15 + 1.5 * (-1) ** i, 0, 1.6 * (-1) ** i, -0.9)}) for i in range(6)],
        [(1.22, {**cuerpo(0, (-10, 0, 0), 0.985), **alas(20, 0, 0, 4), **penachos(12, 9)}), (1.42, {**cuerpo(0.2, (2, 0, 0)), **cabeza(4), **alas(0), **penachos()}, "rebota"), (1.8, quieto)],
        [(0.30, ABRE), (0.35, CIERRA), (1.28, CIERRA), (1.34, ABRE)]), marcas={"uh": 0.38, "uuh": 0.84}, entra=0.12, ondas=0.3, mirada=0.4)
    return f
