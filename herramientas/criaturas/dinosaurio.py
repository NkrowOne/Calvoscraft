"""El disfraz hinchable de tiranosaurio, para llevarlo puesto: la misma escultura de esculpir_juguetes.py, partida por donde se mueve. Es un globo: todo rebota, y la cabeza, los bracitos y la cola llegan siempre tarde."""
import math

from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import junta, montar

LADOS = ((0, 1), (1, -1))
#: El origen es el de la escultura: los pies quedan 22 píxeles por debajo.
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cuerpo": ("raiz", (0, -12, 0)),
    "cabeza": ("cuerpo", (0, 11.6, -1.8)),
    "mandibula": ("cabeza", (0, 12.6, -4.6)),
    **{f"brazo{k}": ("cuerpo", (s * 6.4, 3.6, -3.8)) for k, s in LADOS},
    **{f"pata{k}": ("raiz", (s * 5.0, -11.5, -0.6)) for k, s in LADOS},
    "cola0": ("cuerpo", (0, -7.6, 5.2)),
    "cola1": ("cola0", (0, -9.3, 11)),
}


def esculpir():
    import esculpir_juguetes as juguetes

    m = Bloques()
    entera, paleta = juguetes.dinosaurio(0.6, True)
    entera = entera.tallar(paleta)
    for h in HUESOS:
        if h != "raiz":
            trozo = f"{h[:-1]}{dict(LADOS)[int(h[-1])]}" if h[:-1] in ("brazo", "pata") else h
            m.pon(h, con_los_colores(juguetes.dinosaurio(0.6, True, (trozo,))[0].tallar(paleta), entera, 0.84, pareja=h[:4] in ("pata", "cola")), (0, 0, 0), HUESOS[h][1])
    return m


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
def _anda(t, ladeo, gira, bota, echado, cabeza, cola, brazos, paso):
    """Cómo va a la parte t del ciclo, de 0 a 1: en 0 carga sobre el pie izquierdo y en 0,5, sobre el derecho. La cabeza y la cola llegan tarde, como todo lo que es aire.
    @param ladeo, gira grados que se bambolea @param bota píxeles que sube en cada paso @param echado grados que va inclinado hacia delante @param paso grados que abre las patas"""
    c, s = (lambda de=0.0, veces=1: math.cos(2 * math.pi * veces * (t - de))), (lambda de=0.0, veces=1: math.sin(2 * math.pi * veces * (t - de)))
    sube = bota * (0.5 + 0.5 * c(0.25, 2))
    return {
        "raiz": dict(sitio=(0, 0.6 * sube, 0)),
        "cuerpo": dict(giro=(-echado + 1.4 * c(0.06, 2), -gira * s(), -ladeo * c()), sitio=(0.35 * ladeo / 6.5 * -c(), 0.5 * sube - 0.5, 0), talla=1 + 0.014 * c(0.30, 2)),
        "cabeza": (0.5 * echado - 0.55 * cabeza * c(0.16, 2), gira * 0.9 * s(0.12), ladeo * 0.5 * c() + cabeza * c(0.17)),
        "mandibula": (-5 - 5.5 * c(0.20, 2), 0, 0),
        **{f"brazo{k}": (brazos * s(0.10 + 0.25 * k, 2), l * 0.5 * brazos * c(0.14), l * 0.7 * brazos * c(0.05 + 0.25 * k, 2)) for k, l in LADOS},
        # Pisa la que carga el peso: la otra va hacia delante, levantada.
        **{f"pata{k}": dict(giro=(-l * paso * s(0.02), 0, l * 2), sitio=(0, 1.9 * max(0.0, l * c(0.02)), 0)) for k, l in LADOS},
        "cola0": (-0.35 * cola * c(0.15, 2), cola * s(0.14), 0),
        "cola1": (-0.50 * cola * c(0.24, 2), 1.25 * cola * s(0.26), 0),
    }


def _ciclo(*medidas, n=12):
    return [(k / n, _anda(k / n, *medidas)) for k in range(n + 1)]


def _tiembla(de, a, cada=1 / 30):
    """El plástico vibra mientras ruge: cada vez menos."""
    n = round((a - de) / cada)
    for k in range(n + 1):
        s, q = (-1) ** k, 1 - 0.55 * k / n
        yield de + k * cada, {
            "cuerpo": dict(giro=(8.5 - 2.5 * k / n, 0, 0.9 * s * q), sitio=(0, 0.5, 0), talla=1.046 - 0.010 * k / n + 0.006 * s * q),
            "cabeza": (19 - 5 * k / n + 1.4 * s * q, 9 * math.sin(5.2 * k / n), 2.4 * s * q),
            "mandibula": (-27 + 4 * k / n + 3.0 * s * q, 0, 0),
            **{f"brazo{i}": (24 + 9 * s * q * (1 - 2 * i), l * -20, l * (10 + 5 * s * q)) for i, l in LADOS},
            "cola0": (12 + 2 * s * q, 5 * math.sin(6 * k / n), 0),
            "cola1": (16 - 4 * s * q, 9 * math.sin(6 * k / n - 0.8), 0),
        }


def figura(molde):
    f = montar("dinosaurio", 0.98, 1.1, 2.6, HUESOS, molde)
    nada = {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) if h == "cuerpo" else (0, 0, 0) for h in HUESOS if h != "raiz"}
    # Se hincha y se deshincha despacio, como un globo con el ventilador puesto; en una de esas, echa un vistazo y bosteza.
    lleno = lambda k, **mas: {"cuerpo": dict(giro=(1.2 * k, 0, 0), sitio=(0, 0, 0), talla=1 + 0.024 * k), "brazo0": (11 * k, -6 * k, 7 * k), "brazo1": (11 * k, 6 * k, -7 * k), "cola0": (3 * k, 0, 0), "cola1": (5 * k, 0, 0),
                              "mandibula": (-2 * k, 0, 0), "cabeza": (1.5 * k, 0, 0), **mas}
    f.marcha("reposo", 6.0, rumbo="quieto", claves=[
        (0, lleno(0)),
        (0.22, lleno(1, cola0=(3, 7, 0), cola1=(5, 4, 0))),
        (0.46, lleno(0, cola0=(0, 1, 0), cola1=(0, 8, 0))),
        (0.56, lleno(0.5, cabeza=(2, 13, 5), cola0=(1, -5, 0), cola1=(2, -1, 0))),
        (0.72, lleno(1, cabeza=(5, 14, 6), mandibula=(-15, 0, 0), cola0=(3, -8, 0), cola1=(5, -7, 0))),
        (0.84, lleno(0.5, cabeza=(-4, 2, 0), mandibula=(0, 0, 0), cola0=(1, -3, 0), cola1=(2, -7, 0))),
        (1, lleno(0)),
    ])
    for h, canal, grados, hz, fase in (("brazo0", "gx", 1.3, 2.7, 0), ("brazo1", "gx", 1.3, 3.1, 0.4), ("cola1", "gy", 1.0, 2.2, 0.2)):  # el aire del ventilador
        f.onda(h, canal, grados, hz, fase)
    f.mira("cabeza", 0.5, 14, 26)
    f.marcha("paso", 41.3, 4.3, claves=_ciclo(6.5, 5, 1.6, 3, 4, 11, 13, 30))
    f.marcha("carrera", 46, 5.6, claves=_ciclo(8.5, 7, 3.2, 7, 6, 16, 24, 38))
    # Al saltar se estira y al caer se aplasta; los brazos y la cola van por su cuenta.
    f.muelle("cuerpo", "y", 130, 8, sube=-0.10, tope=1.6)
    for k, s in LADOS:
        f.muelle(f"brazo{k}", "gz", 90, 6, sube=-3.4 * s, tope=40)
    f.muelle("cola0", "gx", 50, 6, sube=2.2, tope=18).muelle("cola1", "gx", 36, 5, sube=3.0, tope=26).muelle("cola0", "gy", 40, 6, giro=-6, tope=16).muelle("cola1", "gy", 28, 5, giro=-9, tope=24)
    f.muelle("cabeza", "gx", 70, 7, sube=-1.4, tope=14)
    # Agachado: se aplasta sobre las patas.
    f.valor("agachado", [(0, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "cabeza": (0, 0, 0), "cola0": (0, 0, 0)}), (1, {"cuerpo": dict(giro=(-9, 0, 0), sitio=(0, -3.0, 0.6)), "cabeza": (11, 0, 0), "cola0": (-12, 0, 0)}, "lineal")])
    f.gesto("ruge", [
        (0, {}),
        (0.24, {"cuerpo": dict(giro=(-7, 0, 0), sitio=(0, -0.2, 0), talla=0.962), "cabeza": (-15, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-20, 14, -8), "brazo1": (-20, -14, 8), "cola0": (-9, 0, 0), "cola1": (-12, 0, 0)}, "frena"),
        *((t, p, "golpe" if i == 0 else "suave") for i, (t, p) in enumerate(_tiembla(0.42, 1.12))),
        (1.28, {"cuerpo": dict(giro=(-3.5, 0, 0), sitio=(0, 0, 0), talla=0.984), "cabeza": (-7, 0, 0), "mandibula": (1, 0, 0), "brazo0": (-7, 4, -3), "brazo1": (-7, -4, 3), "cola0": (-5, 0, 0), "cola1": (-2, 0, 0)}),
        (1.5, {h: q for h, q in nada.items() if h[:4] != "pata"}, "rebota"),
    ], marcas={"golpe": 0.42}, anda=0.5)
    # Al ponérselo se hincha desde el suelo: primero, un saco arrugado; los brazos, la cola y la cabeza se levantan los últimos, de golpe.
    lleno_a = lambda k: {"raiz": dict(sitio=(0, -22 * (1 - k), 0), talla=k)}
    flojo = {"cuerpo": dict(giro=(-9, 0, 5), sitio=(0, 0, 0), talla=0.93), "cabeza": (-46, 8, 10), "mandibula": (4, 0, 0), "brazo0": (-58, 0, -10), "brazo1": (-58, 0, 10), "cola0": (22, 0, 0), "cola1": (26, 0, 0)}
    f.gesto("hincha", junta(
        [(0, lleno_a(0.26)), (0.16, lleno_a(0.46), "frena"), (0.24, lleno_a(0.43)), (0.44, lleno_a(0.80), "frena"), (0.52, lleno_a(0.77)), (0.74, lleno_a(1.07), "frena"), (0.88, lleno_a(0.97)), (1.02, lleno_a(1.02)), (1.2, lleno_a(1))],
        [(0, flojo), (0.16, {"cuerpo": dict(giro=(-6, 0, -7), sitio=(0, 0, 0), talla=0.95)}), (0.44, {"cuerpo": dict(giro=(-3, 0, 6), sitio=(0, 0, 0), talla=0.97), "cabeza": (-38, -6, -9), "brazo0": (-50, 0, 0), "brazo1": (-50, 0, 0), "cola0": (18, 6, 0), "cola1": (22, 10, 0)}),
         (0.74, {"cuerpo": dict(giro=(4, 0, -3), sitio=(0, 0, 0), talla=1.04), "cabeza": (14, 0, 0), "mandibula": (-16, 0, 0), "brazo0": (30, -14, 18), "brazo1": (30, 14, -18), "cola0": (-10, 0, 0), "cola1": (-12, 0, 0)}, "golpe"),
         (0.94, {"cuerpo": dict(giro=(-2, 0, 2), sitio=(0, 0, 0), talla=0.98), "cabeza": (-6, 0, 3), "mandibula": (1, 0, 0), "brazo0": (-10, 4, -5), "brazo1": (-10, -4, 5), "cola0": (5, 0, 0), "cola1": (7, 0, 0)}),
         (1.2, {h: q for h, q in nada.items() if h[:4] != "pata"})]), anda=0.6, entra=0.01, mirada=0.2)
    # Cae: manotea con los bracitos, con la boca abierta.
    mano = lambda k, i: {"brazo0": (30 * (-1) ** i, -16, 26 + 16 * (-1) ** i), "brazo1": (-30 * (-1) ** i, 16, -26 + 16 * (-1) ** i), "pata0": (18 * (-1) ** i, 0, 0), "pata1": (-18 * (-1) ** i, 0, 0)}
    f.gesto("cae", junta([(0.1 * i, mano(0, i)) for i in range(7)], [(0, {"cabeza": (10, 0, 0), "mandibula": (-20, 0, 0), "cola0": (10, 0, 0)}), (0.3, {"cabeza": (13, 4, 3), "mandibula": (-24, 0, 0), "cola0": (13, 0, 0)}), (0.6, {"cabeza": (10, 0, 0), "mandibula": (-20, 0, 0), "cola0": (10, 0, 0)})]), bucle=True, entra=0.12, mirada=0.3)
    # Harto de esperar: se mira la barriga, le da unas palmaditas que no llegan y suelta un bostezo.
    f.gesto("bosteza", junta([
        (0, {h: nada[h] for h in ("cuerpo", "cabeza", "mandibula", "brazo0", "brazo1", "cola0", "cola1")}),
        (0.45, {"cabeza": (-24, 0, 0), "cuerpo": dict(giro=(-3, 0, 0), sitio=(0, 0, 0), talla=1), "brazo0": (-26, 22, 0), "brazo1": (-26, -22, 0)})],
        [(0.62 + 0.13 * i, {"brazo0": (-26 - 15 * (i % 2), 26, 0), "brazo1": (-41 + 15 * (i % 2), -26, 0), "cabeza": (-24 - 2 * (i % 2), 6 * (-1) ** i, 0)}) for i in range(6)],
        [(1.55, {"cabeza": (-6, 0, 0), "brazo0": (-8, 4, 0), "brazo1": (-8, -4, 0), "mandibula": (0, 0, 0), "cola0": (0, 0, 0)}),
         (2.05, {"cabeza": (17, 0, 5), "cuerpo": dict(giro=(5, 0, 0), sitio=(0, 0.3, 0), talla=1.035), "mandibula": (-25, 0, 0), "brazo0": (34, -12, 16), "brazo1": (34, 12, -16), "cola0": (8, 6, 0), "cola1": (12, 8, 0)}),
         (2.65, {"cabeza": (19, 0, 8), "cuerpo": dict(giro=(6, 0, 0), sitio=(0, 0.4, 0), talla=1.04), "mandibula": (-28, 0, 0), "brazo0": (38, -14, 18), "brazo1": (38, 14, -18), "cola0": (9, -6, 0), "cola1": (13, -8, 0)}),
         (2.95, {"cabeza": (-5, 0, 0), "cuerpo": dict(giro=(-2, 0, 0), sitio=(0, -0.2, 0), talla=0.985), "mandibula": (1, 0, 0), "brazo0": (-6, 0, 0), "brazo1": (-6, 0, 0)}, "golpe"),
         (3.3, {h: nada[h] for h in ("cuerpo", "cabeza", "mandibula", "brazo0", "brazo1", "cola0", "cola1")}, "rebota")]), anda=0.6, entra=0.2)
    return f
