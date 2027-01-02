"""La cabeza del dragón de papel que vuela sobre su dueño: la misma escultura de esculpir_juguetes.py, con la boca, las orejas, los bigotes y la melena sueltos. Los tramos del cuerpo y la cola los lleva JuguetesGrandes.java por donde pasó ella."""
from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import montar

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


def esculpir():
    import esculpir_juguetes as juguetes

    m = Bloques()
    entera, paleta = juguetes.dragon_cabeza()
    entera = entera.tallar(paleta)
    for h in HUESOS:
        if h != "raiz":
            trozo = f"{h[:-1]}{dict(LADOS)[int(h[-1])]}" if h[-1] in "01" else h
            m.pon(h, con_los_colores(juguetes.dragon_cabeza((trozo,))[0].tallar(paleta), entera, 0.84), (0, 0, 0), HUESOS[h][1])
    return m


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
