"""El búho mensajero que se lleva en el hombro: la misma escultura de generar_armas.py, partida por donde se mueve."""
import numpy as np

from criaturas.bloques import Bloques, Escultura, con_los_colores
from criaturas.criatura import junta, montar

#: Dónde cae en la figura el centro del lienzo de la escultura: con las garras en el suelo.
ALTO = 10.6
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 1.4, 0)),
    "cabeza": ("cuerpo", (0, 2.4 + ALTO, 0)),
    **{h: v for j, s in ((0, 1), (1, -1)) for h, v in {
        f"ala{j}": ("cuerpo", (s * 4.7, 2.0 + ALTO, 0.8)), f"penacho{j}": ("cabeza", (s * 3.3, 8.2 + ALTO, -1.5)), f"parpado{j}": ("cabeza", (s * 2.45, 5.5 + ALTO, -3.9))}.items()},
}


def esculpir():
    import generar_armas as armas

    paleta = armas.buho(())[1]
    paleta["parpado"] = armas.M((186, 138, 92), 0.1)
    entera = armas.buho()[0].tallar(paleta)
    m = Bloques()
    pon = lambda hueso, e, paleta=paleta: m.pon(hueso, con_los_colores(e.tallar(paleta), entera, 0.72), (0, ALTO, 0), HUESOS[hueso][1], (0, 0, 0))
    pon("raiz", armas.buho(("garras",))[0])
    pon("cuerpo", armas.buho(("cuerpo",))[0])
    pon("cabeza", armas.buho(("cabeza",))[0])
    for j, s in ((0, 1), (1, -1)):
        pon(f"ala{j}", armas.buho((f"ala{s}",))[0])
        pon(f"penacho{j}", armas.buho((f"penacho{s}",))[0])
        # Lo único que no estaba: un párpado, con la raya del ojo cerrado. Abierto, va encogido dentro de la cabeza.
        e = Escultura(((-11, -12, -10), (11, 13, 10)), armas.DADO)
        e.pon(e.bola((s * 2.45, 5.4, -4.8), (1.8, 1.8, 1.8)), "parpado")
        e.tinta(np.maximum(np.abs(e.p[..., 1] - 4.55 - 0.22 * (e.p[..., 0] - s * 2.45) ** 2) - 0.3, e.d), "negro")
        pon(f"parpado{j}", e)
    return m


#: Los ojos, abiertos y cerrados.
ABRE, CIERRA = ({f"parpado{j}": dict(talla=v) for j in (0, 1)} for v in (0.01, 1.0))


def parpadeo(t, queda=0.04, dura=1.0, *cuales):
    """@param dura en una marcha, los segundos del ciclo @param cuales si solo guiña uno"""
    return [((t + d) / dura, {h: v for h, v in q.items() if not cuales or h in cuales}, "lineal") for d, q in ((-0.04, ABRE), (0, CIERRA), (queda, CIERRA), (queda + 0.05, ABRE))]


def alas(z, y=0, x=0, otra=None):
    """Las dos alas igual de abiertas: 0, plegadas; 90, en cruz. @param otra lo que se abre la izquierda, si no es lo mismo"""
    return {"ala0": (x, y, z), "ala1": (x, -y, -(z if otra is None else otra))}


def penachos(gx=0, abre=0):
    return {"penacho0": (gx, 0, -abre), "penacho1": (gx, 0, abre)}


def figura(molde):
    f = montar("buho", 0.36, 0.5, 0.6, HUESOS, molde)
    f.mira("cabeza", 0.9, 30, 75)
    f.onda("cuerpo", "t", 0.008, 0.34)
    # Se echa hacia el lado contrario al que lo llevan y entreabre las alas si cae.
    f.muelle("cuerpo", "gx", 70, 7, frente=-0.9, tope=9).muelle("cuerpo", "gz", 70, 6, lado=1.6, giro=3.5, tope=12)
    f.muelle("ala0", "gz", 80, 7, sube=-2.2, tope=26).muelle("ala1", "gz", 80, 7, sube=2.2, tope=26)
    f.muelle("penacho0", "gx", 90, 7, frente=3, sube=3, tope=24).muelle("penacho1", "gx", 80, 6, frente=3.3, sube=3.3, tope=26)
    cuerpo = lambda y=0, g=(0, 0, 0), t=1.0: {"cuerpo": dict(sitio=(0, y, 0), giro=g, talla=t)}
    cabeza = lambda x=0, y=0, z=0, sube=0: {"cabeza": dict(giro=(x, y, z), sitio=(0, sube, 0))}
    quieto = {**cuerpo(), **cabeza(), **alas(0), **penachos(), **ABRE}

    # Mira de golpe a un lado y al otro, ladea la cabeza y se ahueca como una bola.
    f.marcha("reposo", 6.5, rumbo="quieto", claves=[(t / 6.5, *q) for t, *q in junta(
        [(0, quieto), (0.80, {**cabeza(), **cuerpo()}), (0.94, cabeza(3, 62, -5), "rebota"), (1.0, cuerpo(0, (0, 4, 1.5))), (1.75, cabeza(5, 66, -6)),
         (1.92, cabeza(2, -58, 4), "rebota"), (2.0, cuerpo(0, (0, -4, -1.5))), (2.75, cabeza(0, -63, 6)),
         (2.92, cabeza(4, -6, 0), "rebota"), (3.0, cuerpo()), (3.14, {**cabeza(4, -6, 0), **penachos()}), (3.34, {**cabeza(2, -10, 32), **penachos(-10, 6)}, "rebota"), (4.05, {**cabeza(3, -8, 34), **penachos(-8, 5)}), (4.24, {**cabeza(0, 0, 0), **penachos()}, "rebota"),
         (4.42, {**cuerpo(), **alas(0), **ABRE, **penachos()}), (4.66, {**cuerpo(0.2, (0, 0, 0), 1.085), **cabeza(-7, 0, 0, -0.9), **alas(15, 0, 0), **penachos(14, 16), **CIERRA}, "frena")],
        [(4.72 + 0.055 * i, {**cuerpo(0.2, (0, 6.5 * (-1) ** i, 0), 1.085 - 0.004 * i), **cabeza(-7, -9 * (-1) ** i, 0, -0.9), **alas(15 + 7 * (-1) ** i, 0, 0, 15 - 7 * (-1) ** i)}) for i in range(8)],
        [(5.24, {**cuerpo(0.2, (0, 0, 0), 1.05), **cabeza(-5, 0, 0, -0.7), **alas(9), **CIERRA}), (5.5, {**CIERRA, **penachos(8, 10)}), (5.56, ABRE, "lineal"), (5.8, {**cuerpo(), **cabeza(2), **alas(0), **penachos()}), (6.5, quieto)],
        parpadeo(0.84), parpadeo(1.82), parpadeo(3.7, 0.12, 1.0, "parpado0"), parpadeo(6.15))])

    # Cuando quien lo lleva corre: se bambolea de una pata a otra con las alas un poco abiertas y la cabeza quieta.
    p = lambda s, y, a: {"raiz": dict(sitio=(0, y, 0)), **cuerpo(0, (-5, 3 * s, 7 * s)), **cabeza(5, -3 * s, -6.5 * s, -0.5 * y), **alas(a + 5 * s, 16, 0, a - 5 * s), **penachos(6 + 4 * y, 3)}
    f.marcha("paso", 110, 4.3, claves=[(0, {**p(1, 0, 24), **ABRE}), (0.25, p(0, 0.9, 34)), (0.5, p(-1, 0, 24)), (0.75, p(0, 0.9, 34)), (1, {**p(1, 0, 24), **ABRE})])

    # Aletea para no caerse: tres golpes de ala por vuelta.
    golpe = lambda t, y: [(t, {**alas(80, -12, 6), **cuerpo(0, (-3, 0, 2.5 * y)), "raiz": dict(sitio=(0, 0, 0))}), (t + 0.17, {**alas(20, 16, -6), **cuerpo(0, (-9, 0, -2.5 * y)), "raiz": dict(sitio=(0, 2.4, 0))}, "golpe"), (t + 0.22, {**alas(14, 12, -4)}, "frena")]
    f.gesto("aletea", junta([(0, {**ABRE, **cabeza(-9), **penachos(16, 8)})], golpe(0, 1), golpe(0.36, -1), golpe(0.72, 1), [(1.08, {**golpe(0, 1)[0][1], **ABRE, **cabeza(-9), **penachos(16, 8)}), (0.3, cabeza(-13, 14, 5)), (0.75, cabeza(-12, -14, -5))]), bucle=True, entra=0.08, ondas=0, mirada=0.3)

    # Ulula: coge aire, un «uh» corto y otro largo, con el pecho hinchado y los ojos cerrados.
    f.gesto("ulula", junta([
        (0, quieto), (0.26, {**cuerpo(0.5, (6, 0, 0), 1.05), **cabeza(10, 0, 0, 0.5), **alas(6), **penachos(-8, 4)}, "frena"),
        (0.38, {**cuerpo(0, (-9, 0, 0), 1.0), **cabeza(-13, 0, 0, -0.7), **alas(13), **penachos(12, 8)}, "golpe"), (0.50, {**cuerpo(0, (-7, 0, 0), 1.0), **cabeza(-9, 0, 0, -0.4)}),
        (0.70, {**cuerpo(0.6, (7, 0, 0), 1.075), **cabeza(12, 0, 0, 0.6), **alas(8), **penachos(-10, 4)}, "frena"),
        (0.84, {**cuerpo(0, (-12, 0, 0), 1.03), **cabeza(-15, 0, 0, -0.9), **alas(20), **penachos(16, 12)}, "golpe")],
        [(0.90 + 0.06 * i, {**cabeza(-15 + 1.5 * (-1) ** i, 0, 1.6 * (-1) ** i, -0.9)}) for i in range(6)],
        [(1.22, {**cuerpo(0, (-10, 0, 0), 0.985), **alas(15), **penachos(12, 9)}), (1.42, {**cuerpo(0.2, (2, 0, 0)), **cabeza(4), **alas(0), **penachos()}, "rebota"), (1.8, quieto)],
        [(0.30, ABRE), (0.35, CIERRA), (1.28, CIERRA), (1.34, ABRE)]), marcas={"uh": 0.38, "uuh": 0.84}, entra=0.12, ondas=0.3, mirada=0.4)
    return f
