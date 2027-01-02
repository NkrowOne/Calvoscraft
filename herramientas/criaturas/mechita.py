"""Mechita, la creeper con corona que se lleva en el hombro: la misma escultura de generar_armas.py, partida por donde se mueve."""
import numpy as np

from criaturas.bloques import Bloques, Escultura, con_los_colores
from criaturas.criatura import junta, montar

#: Dónde cae en la figura el centro del lienzo de la escultura: con las patas en el suelo.
ALTO = 11.8
#: Cada pata, y de qué lado y de qué fila es en la escultura: las dos primeras, delante.
PATAS = {f"pata{k}{j}": (s, w) for k, w in ((0, -1), (1, 1)) for j, s in ((0, 1), (1, -1))}
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    **{p: ("raiz", (s * 2.1, 4.4, w * 2.7)) for p, (s, w) in PATAS.items()},
    "cuerpo": ("raiz", (0, 3.0, 0)),
    "capa": ("cuerpo", (0, -1.6 + ALTO, 2.5)),
    "cabeza": ("cuerpo", (0, -1.5 + ALTO, -0.2)),
    "corona": ("cabeza", (1.2, 8.8 + ALTO, -0.3)),
    **{f"{p}{j}": ("cabeza", (s * 2.7, 4.2 + ALTO, -4.6)) for p in ("ojo", "parpado", "aprieta") for j, s in ((0, 1), (1, -1))},
}


def esculpir():
    import generar_armas as armas

    lienzo, dado = ((-10, -12, -10), (10, 16, 10)), 0.4
    paleta = armas.mechita(())[1]
    entera = armas.mechita()[0].tallar(paleta)
    m = Bloques()
    pon = lambda hueso, e, de=entera: m.pon(hueso, con_los_colores(e.tallar(paleta), de, 0.72), (0, ALTO, 0), HUESOS[hueso][1], (0, 0, 0))
    for p, (s, w) in PATAS.items():
        pon(p, armas.mechita((f"pata{s}{w}",))[0])
    for p in ("cuerpo", "capa", "corona"):
        pon(p, armas.mechita((p,))[0])
    # La cabeza, sin la sombra de la corona: al saltarle, se vería la marca.
    pon("cabeza", armas.mechita(("cabeza",))[0], armas.mechita(("cuerpo", "cabeza", "capa"))[0].tallar(paleta))
    # Lo único que no estaba: la raya de los ojos cerrados, contentos y apretados. Lo que no toca va encogido dentro de la cabeza.
    for j, s in ((0, 1), (1, -1)):
        pon(f"ojo{j}", armas.mechita((f"ojo{s}",))[0])
        for p in ("parpado", "aprieta"):
            e = Escultura(lienzo, dado)
            x, y = (e.p[..., 0] - s * 2.7) * s, e.p[..., 1] - 4.2
            raya = np.abs(y - 0.5 + 0.30 * x * x if p == "parpado" else np.abs(y) - 0.62 * (x + 1.3)) - 0.36
            e.pon(np.maximum.reduce([raya, np.abs(x) - 1.7, np.abs(e.p[..., 2] + 5.6) - 0.5]), "negro")
            pon(f"{p}{j}", e, e.tallar(paleta))
    return m


#: Los ojos: abiertos, cerrados de gusto y apretados.
ABRE, CIERRA, APRIETA = ({f"{p}{j}": dict(talla=1.0 if p == q else 0.01) for p in ("ojo", "parpado", "aprieta") for j in (0, 1)} for q in ("ojo", "parpado", "aprieta"))


def ojos(desde, hasta, como=CIERRA):
    """Abiertos, menos entre esos dos momentos."""
    return [(desde - 0.04, ABRE), (desde, como, "lineal"), (hasta, como), (hasta + 0.05, ABRE, "lineal")]


def cuerpo(y=0, giro=(0, 0, 0), talla=1.0, x=0):
    return {"cuerpo": dict(sitio=(x, y, 0), giro=giro, talla=talla)}


def cabeza(x=0, y=0, z=0, sube=0, talla=1.0):
    return {"cabeza": dict(giro=(x, y, z), sitio=(0, sube, 0), talla=talla)}


def corona(sube=0, z=0, x=0, y=0, lado=0):
    """@param lado hacia dónde se le ha resbalado"""
    return {"corona": dict(giro=(x, y, z), sitio=(lado, sube, 0))}


def capa(x=0, z=0):
    """@param x con menos de cero, se levanta por detrás"""
    return {"capa": (x, 0, z)}


def pata(cual, sube=0, x=0, z=0):
    return {cual: dict(giro=(x, 0, z), sitio=(0, sube, 0))}


def patas(**k):
    return {h: v for p in PATAS for h, v in pata(p, **k).items()}


def figura(molde):
    f = montar("mechita", 0.38, 0.5, 0.7, HUESOS, molde)
    f.mira("raiz", 0.6, 0, 30).mira("cabeza", 0.3, 20, 25)
    f.onda("cuerpo", "t", 0.009, 0.4).onda("capa", "gx", 1.6, 0.27)
    f.muelle("cuerpo", "gx", 70, 7, frente=-0.9, tope=9).muelle("cuerpo", "gz", 70, 6, lado=1.6, giro=3.5, tope=12)
    f.muelle("cabeza", "gz", 95, 6, lado=1.0, giro=2.5, tope=8)
    f.muelle("capa", "gx", 55, 6, frente=-5.5, sube=2.5, tope=46).muelle("capa", "gz", 60, 5, lado=2.5, giro=5, tope=16)
    # La corona le viene grande: se ladea en los giros y salta cuando se cae.
    f.muelle("corona", "gz", 130, 7, lado=1.5, giro=5, tope=10).muelle("corona", "y", 120, 7, sube=-0.07, tope=1.0)
    # La cabeza de quien la lleva le quita sitio al volverse: se echa hacia fuera y, si además mira abajo o arriba, da un paso atrás o adelante. Lo gradúan cliente/CriaturaPuesta.java y puesta.py.
    nada = {"raiz": dict(sitio=(0, 0, 0)), **cuerpo(), "cabeza": (0, 0, 0)}
    f.valor("aparta", [(0, nada), (1, {"raiz": dict(sitio=(-2.4, 0, 0)), **cuerpo(0, (0, 0, 13), 1.0, -1.4), "cabeza": (0, 0, -6)}, "lineal")])
    f.valor("atras", [(0, nada), (1, {"raiz": dict(sitio=(-0.8, 0, 4.4)), "cuerpo": dict(sitio=(0, 0, 1.2), giro=(7, 0, 3))}, "lineal")])
    f.valor("delante", [(0, nada), (1, {"raiz": dict(sitio=(-1.2, 0, -4.6)), "cuerpo": dict(sitio=(0, 0, -1.2), giro=(-7, 0, 3))}, "lineal")])
    quieto = {**cuerpo(), **cabeza(), **corona(), **capa(), **patas(), **ABRE}

    # Curiosea hacia fuera, mira a quien la lleva, se mece tan a gusto con los ojos cerrados, sin tocarle la cabeza, se le tuerce la corona, se la coloca de un cabezazo y zapatea.
    mece = lambda t, u: (t, {**cuerpo(0, (0, -3, 7 + 3.5 * u), 1.0, -0.8), **cabeza(-5, -12, -5 - 3.5 * u)})
    zapatea = lambda t, j: [(t, {**pata(f"pata0{j}"), **cuerpo(0, (0, 0, 0)), **cabeza()}), (t + 0.11, {**pata(f"pata0{j}", 1.5, 20), **cuerpo(0.25, (0, 0, 3 + (-1) ** j * 4)), **cabeza(-3, 0, -3 + (-1) ** j * -5)}), (t + 0.2, pata(f"pata0{j}"), "golpe")]
    f.marcha("reposo", 8.0, rumbo="quieto", claves=[(t / 8.0, *q) for t, *q in junta(
        [(0, quieto), (0.55, {**cuerpo(), **cabeza(), **corona()}), (0.72, {**cuerpo(0, (0, 10, 6), 1.0, -1.6), **cabeza(2, 40, 0)}, "rebota"), (0.74, corona(0, -6)), (0.95, corona(), "rebota"), (1.55, {**cuerpo(0, (0, 10, 7), 1.0, -1.6), **cabeza(4, 44, 0)}),
         (1.75, {**cuerpo(0, (0, -2, 7), 1.0, -1.2), **cabeza(-10, -14, -6)}, "rebota"), (1.77, corona(0, 5)), (1.98, corona(), "rebota"), (2.45, {**cuerpo(0, (0, -2, 6), 1.0, -0.8), **cabeza(-11, -16, -8), **corona()})],
        [mece(2.7, 0), mece(2.95, 1), mece(3.2, -1), mece(3.45, 1), mece(3.68, 0), (3.1, corona()), (3.6, corona(0, -13, 0, 0, 0.6))],
        ojos(2.7, 3.66),
        [(3.9, {**cuerpo(), **cabeza(0, 0, 0)}), (4.15, {**cabeza(-9, 4, 5), **corona(0, -13, 0, 0, 0.6)}), (4.35, {**cuerpo(), **cabeza(-9, 2, 5)}), (4.5, {**cuerpo(-0.5), **cabeza(11), **corona(0, -14, 0, 0, 0.7)}),
         (4.62, {**cuerpo(0.3), **cabeza(-9), **corona(1.6, -4, 0, 0, 0.3)}, "golpe"), (4.76, corona(2.5, 5), "frena"), (4.93, {**cuerpo(), **corona()}, "golpe"), (4.97, cabeza(4), "golpe"), (5.12, cabeza(), "rebota")],
        zapatea(5.5, 0), zapatea(5.75, 1), zapatea(6.0, 0), zapatea(6.25, 1), [(6.6, {**cuerpo(), **cabeza()}), (8.0, quieto)],
        ojos(0.62, 0.66), ojos(1.66, 1.70), ojos(4.16, 4.2), ojos(7.2, 7.24))])

    # Cuando quien la lleva anda: un trotecito, con la corona un poco por detrás de cada bote.
    def paso(t, s, y):
        cruzadas = {h: v for p in PATAS for h, v in pata(p, *((1.3, 20) if (p in ("pata00", "pata11")) == (s > 0) else (0, -16))).items()} if y else patas()
        return t, {"raiz": dict(sitio=(0, 0.9 * y, 0)), **cuerpo(0, (-3, 0, 2 + 4 * s * y)), **cabeza(3, 0, -2 - 3.5 * s * y, -0.3 * y), **cruzadas}

    f.marcha("paso", 100, 4.3, claves=junta([paso(0, 1, 0), paso(0.25, 1, 1), paso(0.5, -1, 0), paso(0.75, -1, 1), paso(1, 1, 0)], [(0, {**corona(0.35), **capa(), **ABRE}), (0.08, corona()), (0.35, corona(0.7, 3)), (0.58, corona()), (0.85, corona(0.7, -3)), (1, {**corona(0.35), **capa(), **ABRE})]))

    # Patalea mientras cae, las de delante hacia delante y las de atrás hacia atrás, con la corona en el aire.
    def cae(t, s):
        return t, {**{h: v for p, (_, w) in PATAS.items() for h, v in pata(p, 0, -w * (22 + (20 if (p in ("pata00", "pata11")) == (s > 0) else -20))).items()}, **cuerpo(0.6, (-7, 0, 6 + 4 * s), 1.0, -0.8), **cabeza(-9, 7 * s, -5 - 3 * s), **corona(2.0 + 0.3 * s, 7 * s), **capa(-46 - 7 * s, 4 * s)}

    f.gesto("patalea", junta([(0, ABRE), (0.48, ABRE)], [cae(0, 1), cae(0.12, -1), cae(0.24, 1), cae(0.36, -1), cae(0.48, 1)]), bucle=True, entra=0.14, ondas=0, mirada=0.3)

    # Amaga: se hincha temblando como cualquier creeper a punto de estallar y… nada. Se le escapa el aire, le salta la corona y disimula.
    hincha = lambda t: (t - 0.55) / 1.2
    tiembla = [(round(0.55 + 0.05 * i, 2), {**cuerpo(-0.4 + 0.6 * hincha(0.55 + 0.05 * i), (0, 3.2 * (-1) ** i, 7 + 2 * (-1) ** i), 0.97 + 0.22 * hincha(0.55 + 0.05 * i), -2.2), **cabeza(7 - 11 * hincha(0.55 + 0.05 * i), -3.5 * (-1) ** i, -4, 0, 1 + 0.05 * hincha(0.55 + 0.05 * i)),
                                          **corona(0.25 + 0.25 * (-1) ** i, 2.5 * (-1) ** i)}, "lineal") for i in range(25)]
    f.gesto("amaga", junta(
        [(0, quieto), (0.18, {**cuerpo(0.3, (0, 4, 2)), **cabeza(-6, 12, 3)}), (0.42, {**cuerpo(-0.7, (0, 0, 4), 0.95, -1.2), **cabeza(9), **capa(6), **corona()}, "frena")], tiembla,
        [(0.5, patas()), (0.9, patas(z=0)), (1.75, {**capa(-30), **{h: v for p, (s, w) in PATAS.items() for h, v in pata(p, 0, -6 * w, 8 * s).items()}})],
        # Aquí se desinfla.
        [(1.83, {**cuerpo(-0.9, (0, 0, 2), 0.88), **cabeza(-15, 0, 4, -0.5), **capa(10), **patas(), **corona(2.6, 14)}, "golpe"), (1.95, {**corona(4.2, 30), **capa(-16)}, "frena"), (2.0, {**cuerpo(0, (0, 0, 1), 1.03), **cabeza(-10, 0, 3)}, "rebota"),
         (2.16, {**corona(0, 15, 0, 0, -0.7), **capa()}, "golpe"), (2.2, {**cuerpo(-0.3), **cabeza(3)}), (2.3, {**cuerpo(), **cabeza(0)})],
        # Nadie ha visto nada.
        [(2.48, {**cuerpo(0, (0, 6, 6), 1.0, -1.6), **cabeza(1, 38, 0)}, "rebota"), (2.78, {**cuerpo(0, (0, 6, 6), 1.0, -1.6), **cabeza(1, 40, 0)}), (2.94, {**cuerpo(0, (0, 0, 6), 1.0, -0.8), **cabeza(-4, -14, -5)}, "rebota"), (3.2, {**cabeza(-4, -15, -4), **corona(0, 15, 0, 0, -0.7), **cuerpo(0, (0, 0, 5), 1.0, -0.6)}), (3.36, {**cabeza(9, 0, 0), **cuerpo(-0.4)}), (3.47, {**cabeza(-8), **corona(1.8, 2), **cuerpo(0.2)}, "golpe"),
         (3.66, {**corona(), **cuerpo()}, "golpe"), (3.7, cabeza(3), "golpe"), (3.9, quieto, "rebota")],
        ojos(0.4, 1.79, APRIETA), [(2.5, ABRE), (2.55, CIERRA, "lineal"), (2.6, CIERRA), (2.66, ABRE, "lineal")]), marcas={"mecha": 0.55, "pluf": 1.79}, entra=0.15, ondas=0.2, mirada=0.2)
    return f
