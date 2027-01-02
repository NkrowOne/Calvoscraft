"""Los cuatro caballos del tiovivo de Gus: los mismos de esculpir_juguetes.py, partidos por donde se doblan. Dan la vuelta al galope, se encabritan al subir y agachan la cabeza al bajar."""
import math

from animador import _numeros
from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import junta, montar

#: Lo alta que va la silla sobre el centro de la escultura. Su origen es ella: ahí se sienta quien lo monta.
SILLA = 2
LADOS = ((0, 1), (1, -1))
_en = lambda x, y, z: (x, y - SILLA, z)
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, 0, 0)),
    "cuello": ("cuerpo", _en(0, 0.7, -1.8)),
    "cabeza": ("cuello", _en(0, 3.7, -3.0)),
    **{h: v for k, s in LADOS for h, v in {f"mano{k}a": ("cuerpo", _en(s * 0.8, -0.8, -1.9)), f"mano{k}b": (f"mano{k}a", _en(s * 0.8, -1.6, -3.6)),
                                           f"pie{k}a": ("cuerpo", _en(s * 0.8, -0.8, 1.9)), f"pie{k}b": (f"pie{k}a", _en(s * 0.8, -2.4, 2.6))}.items()},
    "cola0": ("cuerpo", _en(0, 0.6, 2.5)),
    "cola1": ("cola0", _en(0, 0.8, 4.2)),
}


def esculpir(cual=0):
    import esculpir_juguetes as juguetes

    m = Bloques()
    entera, paleta = juguetes.caballo(cual)
    entera = entera.tallar(paleta)
    for h in HUESOS:
        if h != "raiz":
            trozo = h if h[:-2] not in ("mano", "pie") else f"{h[:-2]}{dict(LADOS)[int(h[-2])]}{h[-1]}"
            m.pon(h, con_los_colores(juguetes.caballo(cual, (trozo,))[0].tallar(paleta), entera, 0.95, pareja=True), _en(0, 0, 0), HUESOS[h][1])
    return m


#: Una pata a lo largo de su tranco, de 0 a 1, desde que pisa: los grados de la cadera y de la rodilla. En la escultura, las de delante van recogidas y las de atrás, estiradas.
MANO = [(0, (-28, 72)), (0.18, (-62, 80)), (0.36, (-96, 78)), (0.50, (-78, 10)), (0.66, (-25, -8)), (0.80, (2, 4)), (0.91, (-8, 48)), (1, (-28, 72))]
PIE = [(0, (76, 0)), (0.18, (40, 2)), (0.36, (-6, 18)), (0.46, (-16, 12)), (0.60, (6, -40)), (0.76, (52, -58)), (0.90, (80, -26)), (1, (76, 0))]
#: En qué parte del galope pisa cada una: primero las de atrás y después las de delante, y de cada pareja, una tras otra.
PISAN = {"pie0": 0.0, "pie1": 0.10, "mano0": 0.44, "mano1": 0.55}


def figura(molde, cual=0):
    f = montar(f"caballo{cual}", 2.4, 0.6, 0.9, HUESOS, molde)
    c, s = (lambda u, tarde=0.0: math.cos(2 * math.pi * (u - tarde))), (lambda u, tarde=0.0: math.sin(2 * math.pi * (u - tarde)))
    patas = {h: [(*q, "suave") for q in (MANO if h[0] == "m" else PIE)] for h in PISAN}
    veces = [k / 20 for k in range(21)]
    f.marcha("reposo", 4.0, rumbo="quieto", claves=[(u, {"cuello": (1.5 * s(u), 0, 0), "cabeza": (-2.5 * s(u, 0.1), 0, 0)}) for u in veces[::5]])
    f.marcha("galope", 12, 1.07, claves=[(u, {
        "cuerpo": (4.5 * c(u, 0.02), 0, 0), "cuello": (-7 * c(u, 0.10), 0, 0), "cabeza": (5 * c(u, 0.20), 0, 0),
        "cola0": (-16 + 9 * c(u, 0.15), 0, 0), "cola1": (-8 + 15 * c(u, 0.32), 0, 0),
        **{f"{h}{n}": (_numeros(l, (u - PISAN[h]) % 1, True)[k], 0, 0) for h, l in patas.items() for k, n in enumerate("ab")},
    }) for u in veces])
    # Lo que sube y baja por la barra: al subir levanta el pecho, y el cuello llega un poco más tarde.
    f.muelle("cuerpo", "gx", 60, 11, sube=22, tope=11).muelle("cuello", "gx", 30, 7, sube=16, tope=10).muelle("cabeza", "gx", 24, 6, sube=-14, tope=9)
    f.muelle("cola0", "gx", 26, 6, sube=-26, tope=14).muelle("cola1", "gx", 18, 5, sube=-34, tope=18)
    f.onda("cola0", "gy", 9, 0.43).onda("cola1", "gy", 13, 0.43, -0.12).onda("cabeza", "gz", 2.5, 0.27).onda("cuello", "gy", 2.5, 0.19)
    # Cuando alguien lo monta: baja la cabeza, se encabrita y la sacude.
    f.gesto("relincha", junta(
        [(0, {h: (0, 0, 0) for h in ("cuerpo", "cuello", "cabeza", "cola0")}), (0.22, {"cuerpo": (-4, 0, 0), "cuello": (-15, 0, 0), "cabeza": (-12, 0, 0), "cola0": (8, 0, 0)}, "frena"),
         (0.50, {"cuerpo": (14, 0, 0), "cuello": (17, 0, 0), "cabeza": (20, 0, 0), "cola0": (-22, 0, 0)}, "golpe")],
        [(0.58 + 0.09 * k, {"cabeza": (20 - 3 * k, 9 * (-1) ** k * (1 - k / 7), 12 * (-1) ** k * (1 - k / 7)), "cuello": (17 - 2 * k, 0, 4 * (-1) ** k * (1 - k / 7))}) for k in range(6)],
        [(0.95, {"cuerpo": (9, 0, 0), "cola0": (-12, 0, 0)}), (1.25, {"cuerpo": (-3, 0, 0), "cuello": (-4, 0, 0), "cabeza": (-5, 0, 0), "cola0": (4, 0, 0)}), (1.6, {h: (0, 0, 0) for h in ("cuerpo", "cuello", "cabeza", "cola0")})]),
        anda=1.0, entra=0.15)
    return f
