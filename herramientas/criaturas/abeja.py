"""La abeja gigante que da vueltas a la casita: la misma escultura de esculpir_casita.py, partida por donde se mueve."""
import numpy as np

from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import junta, montar

#: Píxeles por cada bloque de los que mide la abeja esculpida, y a qué altura lleva la panza: con las patas en el suelo.
K, ALTO = 16 * 0.25 / 2.05, 2.0
_en = lambda x, y, z: (x * K, (y + ALTO) * K, z * K)
HUESOS = {
    "raiz": (None, _en(0, 5.5, 0)),
    "cuerpo": ("raiz", _en(0, 5.5, 0)),
    **{h: v for j, s in ((0, 1), (1, -1)) for h, v in {f"ala{j}": ("cuerpo", _en(s * 1.2, 11.2, 0)), f"antena{j}": ("cuerpo", _en(s * 2, 10.5, -8))}.items()},
    **{f"patas{i}": ("cuerpo", _en(0, 0.1, 4.5 * (i - 1))) for i in range(3)},
}


def esculpir():
    import esculpir_casita as casita

    m, entera = Bloques(), casita.abeja()
    paleta = entera[1]
    entera = entera[0].tallar(paleta)
    pon = lambda hueso, que: m.pon(hueso, con_los_colores(casita.abeja((que,))[0].tallar(paleta), entera, 0.72), (0, ALTO * K, 0), HUESOS[hueso][1], (0, 5.5 * K, 0))
    pon("cuerpo", "cuerpo")
    for j, s in ((0, 1), (1, -1)):
        pon(f"antena{j}", f"antena{s}")
        e, paleta_alas = casita.alas_cristal((s,))
        m.pon(f"ala{j}", e.tallar(paleta_alas), (0, (ALTO + 11) * K, 0), HUESOS[f"ala{j}"][1], (0, 0, 0))
    for i in range(3):
        pon(f"patas{i}", f"patas{i - 1}")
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
