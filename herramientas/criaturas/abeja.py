"""La abeja gigante que da vueltas a la casita: rechoncha y peluda, con el collar de pelo, las rayas, los ojos grandes y el polen en las patas de atrás (redondas.py)."""
import numpy as np

from criaturas.criatura import junta, montar
from criaturas.pelaje import hebras, ruido, suave, tono, tonos
from criaturas.redondas import Redonda, Redondas, flecos, redondo
from escultor import giro
from liso import unitario

#: Píxeles por cada bloque de los que mide la abeja de Minecraft, y a qué altura lleva la panza: con las patas en el suelo.
K, ALTO = 16 * 0.25 / 2.05, 2.0
_en = lambda x, y, z: (x * K, (y + ALTO) * K, z * K)
HUESOS = {
    "raiz": (None, _en(0, 5.5, 0)),
    "cuerpo": ("raiz", _en(0, 5.5, 0)),
    **{h: v for j, s in ((0, 1), (1, -1)) for h, v in {f"ala{j}": ("cuerpo", _en(s * 1.2, 11.2, 0)), f"antena{j}": ("cuerpo", _en(s * 2, 10.5, -8))}.items()},
    **{f"patas{i}": ("cuerpo", _en(0, 0.1, 4.5 * (i - 1))) for i in range(3)},
}
MIEL, NARANJA, PARDO, CREMA = (255, 204, 48), (246, 142, 30), (74, 46, 38), (255, 240, 198)
#: Dónde empieza y dónde acaba cada raya, a lo largo.
RAYAS = ((1.4, 5.2), (8.2, 11.6), (14.0, 40.0))


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def pelo(P, N):
    """Peinado hacia atrás: dorado, con la barbilla naranja y las rayas de borde deshilachado."""
    x, y, z = P.T
    h, punta = hebras(P, (0, -0.25, 1), 0.9, 4.5, 81), hebras(P, (0, 0, 1), 0.55, 30, 82)
    c = tonos(h, (0.2, np.array(MIEL) * 0.88), (0.5, MIEL), (0.85, (255, 226, 104)))
    c = tono(c, NARANJA, suave(9.5, 5.2, y + 2.4 * (punta - 0.5)) * 0.9)
    z = z + 2.6 * (punta - 0.5)
    raya = np.maximum.reduce([np.minimum(suave(a - 0.25, a + 0.25, z), suave(b + 0.25, b - 0.25, z)) for a, b in RAYAS])
    return tono(c, tonos(h, (0.2, (58, 36, 32)), (0.55, PARDO), (0.85, (104, 68, 52))), raya)


def cara(P, N):
    """Más lisa, con los carrillos rosados y la boca."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    c = tono(pelo(P, N), (255, 140, 92), suave(1.0, 0.45, np.hypot((x - 5.3) / 1.9, (y - 8.1) / 1.25)) * 0.9)
    boca = np.abs(np.hypot(x / 2.1, (y - 9.9) / 1.9) - 1)
    return tono(c, (104, 50, 30), suave(0.15, 0.08, boca) * (y < 9.3) * (N[..., 2] < -0.4))


def collar(P, N):
    return tonos(hebras(P - (0, 14, 0), (0, 1, 0.4), 0.9, 3.5, 83), (0.2, (236, 204, 142)), (0.55, CREMA), (0.9, (255, 250, 228)))


def mechones(t, hebra):
    """Los sueltos, más claros hacia la punta."""
    return tonos(t + 0.25 * (np.sin(hebra * 17.0) * 0.5), (0.0, (232, 198, 134)), (0.5, CREMA), (1.0, (255, 252, 236)))


def pardo(P, N):
    return tonos(hebras(P, (0, 1, 0.2), 0.7, 3.0, 84), (0.2, (56, 35, 31)), (0.55, PARDO), (0.9, (108, 72, 56)))


def polen(P, N):
    return tonos(ruido(P, 0.9, 2, 85), (0.25, (238, 150, 34)), (0.55, (255, 186, 58)), (0.85, (255, 222, 120)))


def ojo(P, N):
    """Grande y brillante: casi negro, con el fondo rojizo y el brillo celeste."""
    x, y, z = np.abs(P[..., 0]), P[..., 1], P[..., 2]
    c = tonos((y - 8.2) / 7.0, (0.0, (168, 72, 46)), (0.34, (92, 38, 36)), (0.62, (38, 26, 34)), (1.0, (30, 22, 32)))
    c = tono(c, (150, 246, 255), suave(1.0, 0.82, np.hypot((x - 7.0) / 1.15, (y - 13.1) / 1.35)))
    return tono(c, (255, 255, 255), np.maximum(suave(1.0, 0.75, np.hypot((x - 6.8) / 0.62, (y - 13.4) / 0.75)), suave(1.0, 0.7, np.hypot((x - 9.0) / 0.55, (y - 10.2) / 0.6)) * 0.7))


PALETA = {n: dict(c=(1, 1, 1), pinta=f) for n, f in dict(pelo=pelo, cara=cara, collar=collar, pardo=pardo, polen=polen, ojo=ojo).items()} | {"naranja": dict(c=NARANJA)}


def ala(largo, ancho, nervios, lado, debajo):
    """De cristal, con los nervios marcados. Por arriba, más de medio opaca, porque Bedrock no dibuja lo que no llega. @param nervios los que salen de la raíz: los grados y lo que se curvan @param lado 1 si la raíz queda a la izquierda de quien la mira, o -1 @param debajo la cara de abajo, casi transparente: recibe poca luz y se vería gris. En Bedrock no sale y se ve la de arriba, que allí tiene dos lados"""
    def pinta(a, b):
        u = a * lado / largo + 0.5
        canto = 0.5 * ancho * np.sqrt(1 - np.abs(2 * np.clip(u, 0, 1) ** 1.35 - 1) ** 2.4) - np.abs(b)
        raya = np.maximum.reduce([suave(0.32, 0.14, np.abs(b - np.tan(np.radians(g)) * u * largo - curva * u * u * largo)) for g, curva in nervios]
                                 + [suave(0.26, 0.12, np.abs((u - q) * largo + 0.10 * b * b)) * 0.8 for q in (0.40, 0.64, 0.84)] + [suave(0.60, 0.34, canto)])
        return tono(np.ones((*a.shape, 3)) * (206, 236, 255), (255, 255, 255), raya), (canto > 0) * (0.12 + 0.34 * raya if debajo else 0.53 + 0.40 * raya)
    return pinta


# --- Esculpir ---------------------------------------------------------------------------------------------------------------
#: La grande y la pequeña: el largo, el ancho, los grados que van hacia atrás, de dónde nacen, a lo largo, y los nervios.
ALAS = ((19.0, 10.5, -7, -1.2, ((0, 0), (15, -0.16), (-15, 0.16))), (13.0, 8.0, 33, 1.6, ((0, 0), (16, -0.16), (-16, 0.16))))


def esculpir():
    m = Redondas({})
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    planta = lambda w: [(-w, 0), (0, -0.55 * w), (w, 0), (0, 0.45 * w)]
    e = Redonda(((-15, 1, -21), (15, 31, 27)), 0.6, 1.4)
    c = e.unir(e.cojin((0, 14.2, -7.5), (10.4, 9.8, 9.4), 2.7), e.cojin((0, 14.8, 5.5), (11.2, 10.9, 13.2), 2.5), 1.6)
    e.forma(c, "pelo", 170, [(e.p[..., 2] + 3.6, "cara")])
    for s in (-1, 1):
        e.forma(e.cojin((s * 7.5, 11.6, -14.0), (2.7, 3.7, 1.9), 2.3, giro(y=-s * 34)), "ojo", 44)
    e.forma(e.cojin((0, 14.4, -3.8), (11.6, 10.9, 3.1), 2.4), "collar", 80)
    for x, h, g in ((0, 4.6, 0), (1.7, 3.6, 0.35), (-1.7, 3.6, -0.35)):  # el flequillo
        e.pua((x, 23.2, -10.6), (g, 1, 0.25), planta(1.3), h, "collar", (0, 1.4), arriba=(0, 0, 1), pisos=((0.0, 0.9), (0.45, 0.9), (1.0, 0.12)), hondo=1.2)
    e.pua((0, 13.6, 17.8), (0, 0.10, 1), redondo(1.9, 6), 6.0, "pardo", (0, 0.8), pisos=((0.0, 1.0), (0.4, 0.72), (1.0, 0.07)), hondo=1.5)  # el aguijón

    def pelusa(l):
        """Dos vueltas de mechones sobre el collar, peinados hacia atrás."""
        vuelta = lambda i, n, r: np.array([np.array((np.sin(t), np.cos(t), 0)) * r / (abs(np.sin(t)) ** 2.5 + abs(np.cos(t)) ** 2.5) ** 0.4 for t in [2 * np.pi * (i + k) / n for k in (-0.06, 0.5, 1.06)]])
        for z, r, abre, alto, giro0 in ((-2.6, 10.9, 0.30, 4.6, 0.0), (-4.3, 11.2, 0.62, 3.8, 0.5)):
            for i in range(12):
                p = vuelta(i + giro0, 12, r)
                flecos(l, p[[0, 2]] * (1, 0.94, 1) + (0, 14.4, z), unitario(p[1]) * abre + (0, 0, 1), alto, mechones, mechon=1.9, echado=0.12, raiz=0.16, semilla=i + 20 * (giro0 > 0), hondo=0.12)

    pon("cuerpo", e, pelusa)
    for j, s in ((0, 1), (1, -1)):
        x, y, z = HUESOS[f"antena{j}"][1]
        e = Redonda(((min(0, s * 12), 20, -28), (max(0, s * 12), 34, -11)), 0.3, 1.6)
        e.forma(e.tubo([(x, y - 2.2, z + 2.0), (x + s * 0.6, y + 2.6, z - 1.0), (x + s * 1.3, y + 4.6, z - 4.2)], (0.8, 0.66, 0.62)), "pardo", 30)
        e.forma(e.bola((x + s * 1.5, y + 4.6, z - 5.4), (1.5, 1.5, 1.5)), "pardo", 30)
        pon(f"antena{j}", e)
        dibujos = []
        for largo, ancho, g, z0, nervios in ALAS:
            a_lo_largo = np.array((s * np.cos(np.radians(20)) * np.cos(np.radians(g)), np.sin(np.radians(20)), np.sin(np.radians(g))))
            n = unitario(np.cross((0, 0, 1), a_lo_largo) * s)
            delante = np.cross(a_lo_largo, n) * s
            dibujos += [dict(c=np.array(HUESOS[f"ala{j}"][1]) + (0, 0.1 * z0, z0) + a_lo_largo * (largo / 2 - 0.6), mira=n * lado, medida=(largo, ancho), pinta=ala(largo, ancho, nervios, s * lado, lado < 0), px=3.5, arriba=delante) for lado in (1, -1)]
        m.planos(f"ala{j}", HUESOS[f"ala{j}"][1], *dibujos)
        for q in m.piezas[f"ala{j}"].caras:  # la cara de abajo toma la luz a lo largo del ala, para no quedarse a oscuras
            n, punta = np.cross(q["v"], q["u"]), q["u"] * np.sign(q["u"][0] * s)
            q["hacia"] = np.tile(unitario(punta + 0.1 * n if n[1] < 0 else n * 0.2 + (0, 1, 0)), (2, 2, 1))
    for i in range(3):
        z = HUESOS[f"patas{i}"][1][2]
        e = Redonda(((-9, -1, z - 5), (9, 8, z + 5)), 0.35, 1.6)
        for s in (-1, 1):
            e.forma(e.unir(e.tubo([(s * 4.6, 5.6, z + 0.3), (s * 5.3, 2.8, z + 0.2), (s * 5.5, 1.1, z - 0.6)], (1.15, 1.0, 0.85)), e.cojin((s * 5.5, 0.75, z - 1.0), (1.05, 0.75, 1.5), 2.4), 0.4), "pardo", 40)
            if i == 2:  # las de atrás llevan el polen
                e.forma(e.bola((s * 6.1, 3.1, z + 0.4), (1.9, 2.1, 2.1)), "polen", 36)
        pon(f"patas{i}", e)
    return m


def patas(gx, gz=0.0, tarde=6.0):
    """Las seis, por parejas: las de atrás, un poco más dobladas."""
    return {f"patas{i}": (gx * (1 + 0.16 * i) - tarde * (i - 1) * 0.3, 0, gz) for i in range(3)}


def antenas(gx, abre=0.0):
    return {"antena0": (gx, 0, -abre), "antena1": (gx, 0, abre)}


def figura(molde):
    f = montar("abeja", 2.05, 3.0, 3.2, HUESOS, molde)
    # Las alas, a diez golpes por segundo: más deprisa, a sesenta fotogramas, ya no se leen.
    for j, s in ((0, 1), (1, -1)):
        f.onda(f"ala{j}", "gz", 30 * s, 10).onda(f"ala{j}", "gy", 9 * s, 10, 0.25)
    f.onda("cuerpo", "y", 0.12, 10, 0.5)
    # Se tumba hacia dentro en las curvas; lo que cuelga se queda atrás.
    f.muelle("cuerpo", "gz", 45, 6, giro=45, lado=-3, tope=20).muelle("cuerpo", "gx", 50, 6, sube=2.5, tope=14)
    for i in range(3):
        f.muelle(f"patas{i}", "gz", 40 - 4 * i, 4, giro=-15, lado=3, tope=16).muelle(f"patas{i}", "gx", 50 - 6 * i, 4, sube=-3, tope=14)
    for j in (0, 1):
        f.muelle(f"antena{j}", "gx", 90 - 12 * j, 6, sube=-2, tope=12)
    f.mira("cuerpo", 0.5, 16, 40)
    cuerpo = lambda x=0, y=0, z=0, g=(0, 0, 0): {"cuerpo": dict(sitio=(x, y, z), giro=g)}
    onda = lambda t, periodo, tarde=0.0: np.sin(2 * np.pi * (t - tarde) / periodo)

    # Se queda en el sitio, sube y baja y, de pronto, se vuelve a mirar a otro lado.
    vira = [(0, 0, 0), (0.9, 0, 0), (1.12, 20, -9), (1.5, 17, 2), (2.35, 17, 2), (2.57, -14, 11), (2.95, -11, -2), (3.5, -4, -1), (4.0, 0, 0)]
    f.marcha("reposo", 4.0, rumbo="quieto", claves=[(t / 4, *q) for t, *q in junta(
        [(t, {"raiz": dict(sitio=(0, 1.9 * onda(t, 2), 0)), **patas(9 * onda(t, 2, 0.45), 3 * onda(t, 4))}) for t in np.linspace(0, 4, 17)],
        [(t, cuerpo(0.06 * y, 0, 0, (3, y, z))) for t, y, z in vira],
        [(t, {"antena0": (8 * onda(t, 2, 0.3), 0, 4 * onda(t, 1.3333)), "antena1": (8 * onda(t, 2, 0.42), 0, 4 * onda(t, 1.3333, 0.2))}) for t in np.linspace(0, 4, 33)])])

    # Vuela inclinada, con las patas y las antenas hacia atrás, meciéndose un poco.
    f.marcha("vuelo", 23, 3.7, claves=junta(
        [(t, {**cuerpo(0, 1.1 * onda(t, 1), 0, (-13 + 2 * onda(t, 1, -0.25), 0, 1.5 * onda(t, 1, 0.1))), **patas(-15 + 5 * onda(t, 1, 0.2), 1.5 * onda(t, 1, 0.3)), **antenas(16 + 5 * onda(t, 1, 0.15), 2 * onda(t, 1))}) for t in np.linspace(0, 1, 9)]))

    # Saluda: toma impulso, sube dando una vuelta sobre sí misma y menea el culo.
    vuelta = [(0.30 + 0.62 * k / 8, k / 8) for k in range(9)]
    f.gesto("saluda", junta(
        [(0, {**cuerpo(), **patas(0), **antenas(0)}), (0.26, {**cuerpo(0, -3.2, 1.5, (-15, 0, 0)), **patas(14), **antenas(-16)}, "frena")],
        [(t, {"raiz": dict(giro=(0, 360 * k, 14 * np.sin(np.pi * k)), sitio=(0, 9 * np.sin(np.pi * k), 0))}, "lineal") for t, k in vuelta],
        [(0.44, {**cuerpo(0, 0, 0, (8, 0, 0)), **patas(-22), **antenas(22, 6)}), (0.80, {**patas(-16), **antenas(20, 6)}), (0.98, {**cuerpo(0, 1.6, 0, (10, 0, 0)), **patas(18), **antenas(-18)})],
        [(1.10 + 0.07 * k, cuerpo(0, 0.4, 0, (6, 15 * (-1) ** k * (1 - k / 9), 7 * (-1) ** k * (1 - k / 9)))) for k in range(8)],
        [(1.20, {**patas(-8), **antenas(10)}), (1.40, {**patas(5), **antenas(-6)}), (1.75, {**cuerpo(), **patas(0), **antenas(0)})]), marcas={"meneo": 1.10}, entra=0.12, mirada=0)
    return f
