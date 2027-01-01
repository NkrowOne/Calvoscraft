"""El Rey Creeper, el jefe de la fortaleza: bloques de creeper con corona, cuello de armiño y manto de terciopelo.

Se esculpe de una pieza y después se parte por donde se articula, con cada trozo metido dentro del de al lado: así, en reposo no se nota y, al moverse, no se abre ningún hueco.
"""
import math

import numpy as np

from criaturas.bloques import Bloques, Escultura, con_los_colores, giro
from criaturas.criatura import montar

CENTRO, ZOOM, MEDIDA = (0, 48, 0), 4.3, (460, 460)
LADOS = ((0, 1), (1, -1))
PATAS = ("00", "01", "10", "11")
#: El lado de un dado: en la cabeza y la corona, más fino.
FINO, GRUESO = 0.5, 0.75
#: Dónde cae en la figura el suelo del lienzo de la cabeza, del cuerpo y de cada pata.
CABEZA, CUERPO, PATA = 45.5, 11.5, -18.0
#: De dónde cuelga el manto, debajo del cuello de armiño, y su cenefa, que se balancea más; en la figura.
HOMBROS, CENEFA = 52.0, 33.2
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "cadera": ("raiz", (0, 18, 0)),
    "tronco": ("cadera", (0, 19, 0)),
    "pecho": ("tronco", (0, 38, 0)),
    "capa1": ("pecho", (0, HOMBROS, 0)),
    "capa2": ("capa1", (0, CENEFA, 0)),
    "cabeza": ("pecho", (0, 55, 0)),
    "corona": ("cabeza", (0, 78.5, 0)),
    **{h: v for j, s in LADOS for h, v in {f"ojo{j}": ("cabeza", (s * 5.6, 23.2 + CABEZA, -11.0)), f"ceja{j}": ("cabeza", (s * 6.4, 28.5 + CABEZA, -13.0))}.items()},
    # La pata es un bloque que no se dobla, como las de un creeper: gira arriba y, al levantarla, se mete en el cuerpo. El muslo, que no se ve, es una palanca larga hacia el otro lado: por eso sube casi recta.
    **{h: v for k, z, d in ((0, -8, 16), (1, 8, -16)) for j, s in LADOS for h, v in {f"muslo{k}{j}": ("cadera", (s * 6.4, 18, z + d)), f"pierna{k}{j}": (f"muslo{k}{j}", (s * 6.4, 18, z)), f"pie{k}{j}": (f"pierna{k}{j}", (s * 6.4, 4, z))}.items()},
}

VERDE, VERDE2 = (92, 170, 70), (58, 124, 50)


# --- Los dibujos ------------------------------------------------------------------------------------------------------------------
def manchas(x, y, z, g):
    """El moteado del creeper, en cuadros de tres dados."""
    q = np.stack([np.floor(v / 3 + 40) for v in (x, y, z)], -1)
    r = np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
    return np.where(r < 0.22, 0.78, np.where(r < 0.5, 0.92, np.where(r > 0.88, 1.18, 1.0)))


def terciopelo(x, y, z, g):
    """El manto: pliegues oscuros y, abajo, una cenefa de rombos de oro."""
    a = np.arctan2(z / 0.78, x)
    c = np.array((96, 26, 74), np.float32) * (0.82 + 0.26 * (0.5 + 0.5 * np.sin(a * 9)))[:, None]
    baja = y - 12.5 - 1.0 * np.sin(a * 9 + 1)
    rombo = np.abs((np.degrees(a) / 7.5) % 2 - 1) * 2.4 + np.abs(baja - 5.4) < 2
    c[(baja < 2.2) | (np.abs(baja - 8.6) < 0.6) | rombo] = (226, 172, 58)
    return c


def armino(x, y, z, g):
    """Piel blanca con sus colas negras."""
    q = np.stack([np.floor(v / 2.6 + 40) for v in (x, y, z)], -1)
    r = np.abs(np.sin(q @ np.array((12.9898, 78.233, 37.719))) * 43758.5453) % 1
    c = np.empty((len(x), 3), np.float32)
    c[:] = (244, 240, 230)
    c[r > 0.86] = (40, 34, 38)
    return c


PALETA = {
    "piel": {"c": VERDE, "dibujo": manchas, "brillo": 0.05},
    "negro": {"c": (18, 22, 18), "brillo": 0.25, "fino": 40},
    "ojo": {"c": (255, 84, 60), "luz": True},
    "oro": {"c": (244, 190, 62), "metal": 0.8, "brillo": 0.7, "dibujo": lambda x, y, z, g: 0.9 + 0.14 * np.sin(np.abs(x) * 1.5 - y * 1.3)},
    "capa": {"c": (255, 255, 255), "dibujo": terciopelo, "brillo": 0.12},
    "armino": {"c": (244, 240, 230), "dibujo": armino},
    "gema": {"c": (40, 214, 104), "brillo": 0.9, "fino": 30},
    "rubi": {"c": (222, 38, 60), "brillo": 0.9, "fino": 30},
    "forro": {"c": (150, 28, 48), "brillo": 0.1},
    "hueso": {"c": (240, 230, 204), "brillo": 0.35},
    "pezuna": {"c": VERDE2, "dibujo": manchas},
    "una": {"c": (226, 214, 176), "brillo": 0.4},
}


# --- Las formas -------------------------------------------------------------------------------------------------------------------
def _corona(e):
    """Aro con pedrería, ocho puntas rematadas en bola, el forro de terciopelo y dos arcos que se cruzan arriba, con el orbe."""
    e.pon(e.bola((0, 34.5, 0), (11.4, 8.4, 11.4)), "forro", 0.6)
    e.pon(e.bloque((0, 33.6, 0), (13.9, 1.5, 13.9), 5), "armino")
    e.pon(e.bloque((0, 36.6, 0), (13.4, 2.3, 13.4), 5), "oro")
    for y in (34.9, 38.4):
        e.pon(e.bloque((0, y, 0), (13.9, 0.5, 13.9), 5), "oro")
    for k in range(8):
        a = math.pi * k / 4
        q = 12.9 / max(abs(math.cos(a)), abs(math.sin(a))) * (1 if k % 2 == 0 else 0.86)
        x, z = q * math.cos(a), q * math.sin(a)
        alto = 47.5 if k == 6 else 45 if k % 2 == 0 else 42.8
        e.pon(e.hueso((x, 38, z), (x * 1.05, alto - 2, z * 1.05), 2.5, 0.8), "oro", 0.4)
        e.pon(e.bola((x * 1.05, alto - 0.6, z * 1.05), 1.35), "oro")
        e.pon(e.bola((x * 1.03, 36.6, z * 1.03), (1.6, 1.6, 1.6)), "gema" if k % 2 == 0 else "rubi")
    for x, z in ((1, 0), (0, 1)):
        e.pon(e.tubo([(-11 * x, 39, -11 * z), (-7 * x, 45, -7 * z), (0, 46.6, 0), (7 * x, 45, 7 * z), (11 * x, 39, 11 * z)], (0.9, 0.9, 1, 0.9, 0.9)), "oro")
    e.pon(e.bola((0, 48.6, 0), 2.1), "gema")
    e.pon(e.bola((0, 46.8, 0), (1.7, 0.8, 1.7)), "oro")
    return e


def _cabeza(e, que=("cara", "ojos", "cejas", "corona")):
    """@param que lo que se esculpe, para sacar cada trozo suelto"""
    if "cara" in que:
        e.pon(e.bloque((0, 21, 0), (13.2, 12.5, 13.2), 4.5), "piel")
    if "corona" in que:
        _corona(e)
        if "cara" not in que:  # lo que se mete en la cabeza solo asoma un poco cuando le salta
            e.quita(e.p[..., 1] - 31.4)
    for s in (-1, 1):
        if "cara" in que:  # los ojos, hundidos
            e.quita(e.bloque((s * 6.1, 23.6, -13.6), (3.3, 3.3, 2.4), 0.8))
            e.tinta(e.bloque((s * 6.1, 23.6, -12.5), (3.6, 3.6, 2.6), 0.8), "negro")
        if "ojos" in que or f"ojo{s}" in que:  # y dentro, una chispa
            e.pon(e.bola((s * 5.6, 23.2, -11.2), (1.5, 1.5, 0.9)), "ojo")
        if "cejas" in que or f"ceja{s}" in que:  # de mal humor
            e.pon(e.hueso((s * 2.3, 26.6, -13.4), (s * 10.6, 30.4, -12.6), 1.7, 1.3), "pezuna", 0.4)
    cicatriz = lambda: e.tinta(e.hueso((8.6, 32, -13.4), (5.2, 16.6, -13.6), 0.7), "negro")  # le cruza un ojo, con su ceja
    if "cara" not in que:
        return cicatriz() if "ceja1" in que else e
    e.quita(e.bloque((0, 13.2, -13.6), (3.2, 4.6, 2.2), 0.7))
    e.tinta(e.bloque((0, 13.2, -12.6), (3.5, 4.9, 2.6), 0.7), "negro")
    for s in (-1, 1):
        e.quita(e.bloque((s * 4.7, 11.0, -13.6), (1.9, 3.4, 2.2), 0.7))
        e.tinta(e.bloque((s * 4.7, 11.0, -12.6), (2.2, 3.7, 2.6), 0.7), "negro")
        e.pon(e.tubo([(s * 5.2, 7.6, -13), (s * 5.6, 10.4, -14.4), (s * 5.2, 13.2, -14.2)], (1.3, 1.0, 0.3)), "hueso")  # los colmillos de abajo, que le asoman
    cicatriz()
    e.pon(e.tubo([(-13.2, 24, 2), (-15, 21.6, 1), (-14.6, 19.4, 0.4)], (1.0, 0.7, 0.8)), "oro")  # un pendiente
    return e


def _tronco(e, holgado=False):
    """@param holgado más estrecho por dentro del manto, donde no se ve, para que al balancearse no asome"""
    p = e.p
    if holgado:
        u = np.clip((p[..., 1] - 13.5) / 6, 0, 1)
        e.p = p * np.stack((1 + 0.42 * u, np.ones_like(u), 1 + 0.55 * u), -1).astype(np.float32)
    d = e.bloque((0, 14, 0), (10.8, 13.5, 6.6), 3.2)
    e.p = p
    return e.pon(d, "piel")


def _manto(e, que="todo"):
    """Una campana con pliegues que cae desde los hombros. @param que «todo», «paño» o «cenefa», que se separan justo por encima del galón de oro, donde no se nota"""
    x, y, z = (e.p[..., k] for k in range(3))
    a = np.arctan2(z / 0.78, x)
    r = np.hypot(x, z / 0.78)
    t = np.clip((44 - y) / 32, 0, 1)
    onda = np.sin(a * 9 + 1)
    borde = 8.8 + 8.2 * t**0.8 + (0.3 + 1.1 * t) * np.sin(a * 9)
    tela = lambda mete, grueso=2.2: (np.abs(r - borde + mete + grueso / 2) - grueso / 2) * 0.75
    bajo, galon = 12.5 + onda - y, 12.5 + onda + 9.2 - y
    d = np.maximum(tela(0), np.maximum(y - 44, bajo))
    if que == "paño":
        d = np.maximum(d, galon)
    elif que == "cenefa":  # y sigue un poco por dentro del paño, para que al balancearse no se abra
        d = np.minimum(np.maximum(d, -galon), np.maximum(tela(1.7, 1.3), np.maximum(-galon - 4.5, galon - 1.5)))
    return e.pon(d.astype(np.float32), "capa")


def _cuello(e):
    """El cuello de armiño, el collar y su medalla."""
    e.pon(e.bola((0, 42.8, 0.4), (12.6, 3.8, 10.6)), "armino", 0.5)
    for k in range(9):
        a = math.radians(205 + 130 * k / 8)
        e.pon(e.bola((11.6 * math.cos(a), 41.4 - 3.4 * math.sin(math.pi * k / 8), 10.6 * math.sin(a)), 1.35), "oro")
    e.pon(e.bola((0, 36.6, -11.6), (2.5, 2.8, 1.2)), "oro")
    e.pon(e.bola((0, 36.6, -12.5), (1.4, 1.6, 0.9)), "rubi")
    return e


def _pata(e, que="todo"):
    """La pata, un bloque, y el pie, con sus uñas."""
    pata, pie = e.bloque((0, 28, 0), (6.1, 9.6, 6.4), 2.4), e.bloque((0, 21, -0.8), (6.6, 2.9, 7.4), 2.2)
    y = e.p[..., 1]
    if que != "pie":
        e.pon(pata if que == "todo" else np.maximum(pata, 21.0 - y), "pezuna")
    else:  # lo que lo une con la pata se va con él
        e.pon(np.where(y < 23.9, pata, 9), "pezuna")
        junto = e.unir(pata, pie, 1.5)
        e.pon(np.where((pata > 0) & (y < 27), junto, 9), "piel")
    if que != "pata":
        e.pon(pie, "piel", 1.5 if que == "todo" else 0)
        for x in (-3.9, 0, 3.9):
            e.pon(e.bola((x, 19.8, -7.8), (1.5, 1.4, 1.6)), "una")
    return e


def esculpir(px=None, fino=FINO, grueso=GRUESO):
    """@param fino, grueso el lado de los dados: en Bedrock, más grandes"""
    m = Bloques()
    eje = {h: np.array(e, float) for h, (_, e) in HUESOS.items()}
    nueva = lambda dado: Escultura(dado=dado)
    # La cabeza y lo que lleva.
    entera = _cabeza(nueva(fino)).tallar(PALETA)
    pon = lambda hueso, e, entera, lugar: m.pon(hueso, con_los_colores(e.tallar(PALETA), entera), lugar, eje[hueso])
    pon("cabeza", _cabeza(nueva(fino), ("cara",)), entera, (0, CABEZA, 0))
    pon("corona", _cabeza(nueva(fino), ("corona",)), entera, (0, CABEZA, 0))
    for j, s in LADOS:
        pon(f"ojo{j}", _cabeza(nueva(fino), (f"ojo{s}",)), entera, (0, CABEZA, 0))
        pon(f"ceja{j}", _cabeza(nueva(fino), (f"ceja{s}",)), entera, (0, CABEZA, 0))
    # El cuerpo, el cuello y el manto.
    entera = _cuello(_manto(_tronco(nueva(grueso)))).tallar(PALETA)
    pon("tronco", _tronco(nueva(grueso), True), entera, (0, CUERPO, 0))
    pon("pecho", _cuello(nueva(grueso)), entera, (0, CUERPO, 0))
    pon("capa1", _manto(nueva(grueso), "paño"), entera, (0, CUERPO, 0))
    pon("capa2", _manto(nueva(grueso), "cenefa"), entera, (0, CUERPO, 0))
    # Las cuatro patas, iguales.
    entera = _pata(nueva(grueso)).tallar(PALETA)
    for n in PATAS:
        k, j = int(n[0]), int(n[1])
        lugar = ((6.4, -6.4)[j], PATA, (-8, 8)[k])
        for h, que in ((f"pierna{n}", "pata"), (f"pie{n}", "pie")):
            if n == "00":
                pon(h, _pata(nueva(grueso), que), entera, lugar)
            else:
                m.repite(h, h[:-2] + "00", lugar, eje[h])
    return m


# --- Moverlo --------------------------------------------------------------------------------------------------------------------
def _guina(claves, cuando, dura=1.0):
    """Las mismas claves, y en esos momentos se le apagan los ojos un instante. @param dura en una marcha, los segundos que dura el ciclo"""
    ojos = lambda v: {f"ojo{j}": dict(talla=v) for j, _ in LADOS}
    sale = [*claves, (claves[0][0], ojos(1)), (claves[-1][0], ojos(1))]
    for t in cuando:
        sale += [(t + d / dura, ojos(v)) for d, v in ((-0.05, 1), (0, 0.05), (0.06, 0.05), (0.12, 1))]
    return sorted(sale, key=lambda q: q[0])


def figura(molde):
    f = montar("rey_creeper", 0.95, 2.7, 5.4, HUESOS, molde)
    for n in PATAS:
        f.pata(f"pie{n}", f"muslo{n}", f"pierna{n}", dobla=(0, 1, -1 if n[0] == "0" else 1))
    f.mira("cabeza", 0.80, 24, 48).mira("pecho", 0.20, 5, 14)
    # El manto llega tarde, con poco recorrido: es una campana, y si se balancea de más asoma el cuerpo.
    f.muelle("capa1", "gx", 46, 5.5, frente=-1.5, sube=0.8, tope=6).muelle("capa2", "gx", 30, 4.2, frente=-1.9, sube=1.0, tope=8)
    f.muelle("capa1", "gz", 44, 5, lado=1.5, giro=2.6, tope=5).muelle("capa2", "gz", 28, 4, lado=1.9, giro=3.6, tope=7)
    f.muelle("corona", "gx", 120, 8, frente=-0.35, sube=0.5, tope=3.5).muelle("corona", "gz", 120, 8, lado=0.6, giro=1.2, tope=3.5)
    # Al hincharse crece entero, el cuerpo más que la cabeza, y cada vez tiembla más.
    f.valor("hincha", [(0, {"raiz": dict(talla=1), "tronco": dict(talla=1), "cabeza": dict(talla=1)}), (1, {"raiz": dict(talla=1.07), "tronco": dict(talla=1.19), "cabeza": dict(talla=0.95)}, "lineal")])
    f.onda("tronco", "t", 0.008, 0.30).onda("capa2", "t", 0.010, 0.30, 0.15)
    f.onda("tronco", "gz", 1.8, 9.0, 0.0, "hincha").onda("tronco", "t", 0.022, 6.5, 0.0, "hincha").onda("cabeza", "gx", 2.2, 10.0, 0.25, "hincha").onda("cabeza", "gz", 2.2, 8.3, 0.1, "hincha").onda("corona", "gz", 1.6, 9.7, 0.3, "hincha")

    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"cadera": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    t = lambda gx=0.0, gy=0.0, gz=0.0, talla=1.0: {"tronco": dict(giro=(gx, gy, gz), talla=talla)}
    k = lambda gx=0.0, gy=0.0, gz=0.0, talla=1.0: {"cabeza": dict(giro=(gx, gy, gz), talla=talla)}
    # Las cejas: cuánto suben y cuánto se inclinan; hacia dentro, enfado, y hacia fuera, susto.
    cejas = lambda sube=0.0, pena=0.0: {f"ceja{j}": dict(sitio=(0, sube, 0), giro=(0, 0, -s * pena)) for j, s in LADOS}
    capas = lambda a=0.0, b=0.0, az=0.0, bz=0.0, abre=1.0: {"capa1": (a, 0, az), "capa2": dict(giro=(b, 0, bz), talla=abre)}
    corona = lambda y=0.0, gx=0.0, gz=0.0: {"corona": dict(sitio=(0, y, 0), giro=(gx, 0, gz))}
    nada = {**c(), **t(), **k(), **cejas(), **capas(), **corona()}
    quietas = {f"@pie{n}": (0, 0, 0) for n in PATAS}
    abiertas = {f"@pie{n}": ((1 if n[1] == "0" else -1) * 1.8, 0, -1.6 if n[0] == "0" else 1.6) for n in PATAS}

    # En reposo respira, pasa el peso de un lado a otro, vigila y se recoloca la corona de un cabezazo.
    f.marcha("reposo", 8.0, rumbo="quieto", claves=_guina([
        (0, nada), (0.10, {**c(-0.7), **k(-2)}), (0.20, {**c(-0.3, 0, 0, 0.9, 1.2), **t(0, 4, -1), **k(-3, 14, -2), **cejas(-0.2)}), (0.32, {**k(-2, 24, -3), **cejas(0.5)}), (0.42, {**c(-0.8, 0, 0, 0.9, 1.2), **k(-3, 22, -3), **cejas(-0.2)}),
        (0.52, {**c(-0.3, 0, 0, -0.9, -1.2), **t(0, -4, 1), **k(-3, -14, 2)}), (0.62, {**k(-1, -24, 3), **cejas(0.5)}), (0.70, {**c(-0.5), **t(), **k(-9, -4, 5), **cejas(-0.5), **corona(0, 0, 2.5)}),
        (0.745, {**c(0.5), **k(7, 0, -6), **cejas(0.8), **corona(1.2, 0, 3)}, "golpe"), (0.775, {**c(-0.4), **k(-1, 0, 2), **cejas(-0.3), **corona(0, 0, -1)}, "golpe"), (0.81, {**k(2, 0, 0), **corona()}), (0.90, {**c(-0.7), **k(-2), **cejas(-0.3)}), (1, nada)], (0.12, 0.38, 0.505, 0.68, 0.86), 8.0))
    # Anda balanceando la barriga: se apoya entero en las dos patas de un lado mientras adelanta las dos del otro. En diagonal, como los creepers pequeños, las de delante y las de detrás se atravesarían.
    lados = {"pie00": 0.0, "pie10": 0.0, "pie01": 0.5, "pie11": 0.5}
    # vuelca: hacia el lado en que se apoya; tuerce: hacia el que adelanta.
    va = lambda y, vuelca, tuerce, gx, g: {**c(y, 0, gx, 1.9 * vuelca * g, -2.4 * vuelca * g, 3.0 * tuerce * g), **t(0, -5.0 * tuerce * g, -1.4 * vuelca * g), **capas(0, 0, 1.2 * vuelca * g, 2.4 * vuelca * g)}
    ciclo = lambda baja, sube, gx, g, cab: [(0, {**va(baja, -0.15, 1, gx, g), **k(cab - 2, 1.5 * g, -0.6 * g)}), (0.25, {**va(sube, 1, 0.1, gx * 0.8, g), **k(cab + 2, 0, 3.0 * g), **corona(0.4)}), (0.5, {**va(baja, 0.15, -1, gx, g), **k(cab - 2, -1.5 * g, 0.6 * g), **corona()}),
        (0.75, {**va(sube, -1, -0.1, gx * 0.8, g), **k(cab + 2, 0, -3.0 * g), **corona(0.4)}), (1, {**va(baja, -0.15, 1, gx, g), **k(cab - 2, 1.5 * g, -0.6 * g), **corona()})]
    f.marcha("paso", 18, 1.0, lados, ciclo(-0.9, 0.4, 0, 1.0, -2), alto=3.0, apoyo=0.62, punta=10)
    f.marcha("andar", 28, 3.2, lados, ciclo(-1.7, 0.9, -2, 1.3, -2), alto=4.0, apoyo=0.54, punta=16)
    f.marcha("prisa", 44, 7.5, lados, ciclo(-2.4, 1.6, -6, 1.4, 3), alto=5.0, apoyo=0.38, punta=20)
    f.marcha("estampida", 76, 17.0, lados, ciclo(-2.6, 2.2, -4, 1.2, 0), alto=6.0, apoyo=0.24, punta=22)
    f.marcha("gira", 24, 70, lados, ciclo(-0.8, 0.3, 0, 0.7, -1), rumbo="giro", alto=3.0)
    f.marcha("lado", 16, 1.2, {"pie00": 0.0, "pie01": 0.0, "pie10": 0.5, "pie11": 0.5}, [(0, c(-0.9)), (0.25, c(0.4, 0, 1)), (0.5, c(-0.9)), (0.75, c(0.4, 0, -1)), (1, c(-0.9))], rumbo="lado", alto=3.0)

    # --- Lo que hace ---------------------------------------------------------------------------------------------------------------
    tarde = {"capa1": 0.04, "capa2": 0.09, "corona": 0.03}
    # Coge aire, se planta con las patas abiertas y se va hinchando sin poder estarse quieto.
    tiembla = lambda i, a: {**c(-1.2 - a, 0, 0, 0.45 * a * (-1) ** i), **t(3), **k(3 + 2 * a, 0, 1.4 * a * (-1) ** i), **cejas(0.6 + a, 8 * a), **capas(0, 0, 0, 0, 1.0 + 0.03 * a)}
    f.gesto("hincha", [(0, {**nada, **quietas}), (0.26, {**c(-2.6, 0, -4), **t(-6, 0, 0, 0.94), **k(-11), **cejas(-1.0), **capas(3, 4), **quietas}), (0.58, {**c(1.0, 0, 2), **t(5, 0, 0, 1.06), **k(13, 0, 0, 1.03), **cejas(1.6, 6), **capas(-3, -4, 0, 0, 1.02), **abiertas}, "frena"), (0.78, {**tiembla(0, 0.1), **abiertas}, "golpe"),
        *[(round(0.90 + 0.1 * i, 2), {**tiembla(i, 0.2 + 0.05 * i), **abiertas}) for i in range(17)]], entra=0.1, ondas=0.5, mirada=0.5, retraso=tarde)
    # La explosión lo deja sin aire: rebota, la corona le salta y el manto se le levanta; después se sacude.
    f.gesto("revienta", _guina([(0, {**c(2.0), **t(6, 0, 0, 1.12), **k(15, 0, 0, 1.05), **cejas(2.0, 10), **capas(-3, -4, 0, 0, 1.04), **corona(1.0), **abiertas}), (0.13, {**c(-4.6), **t(-7, 0, 0, 0.88), **k(-15, 0, 0, 0.96), **cejas(1.2, 12), **capas(4, 7, 0, 0, 1.04), **corona(1.3, 3, -3)}, "golpe"),
        (0.28, {**c(0.6, 0, 1), **t(3, 0, 0, 1.03), **k(6, 0, 4), **cejas(1.4, 12), **capas(-2, -4, 0, 0, 1), **corona(0, 0, 4)}, "golpe"), (0.44, {**c(-1.8, 0, 0, 0.9, 2.5), **t(-2), **k(-7, 9, 6), **capas(0, 0, -2, -4), **corona(0, 0, 3)}), (0.60, {**c(-1.4, 0, 0, -0.9, -2.5), **k(-6, -10, -6), **cejas(0.8, 8), **capas(0, 0, 2, 4)}), (0.76, {**c(-0.8, 0, 0, 0.5, 1.2), **k(-4, 8, 4), **capas(0, 0, -1, -2)}),
        (0.96, {**c(-0.6), **t(), **k(-10, 0, -4), **cejas(-0.6, 0), **capas(), **corona(0, 0, 2)}), (1.25, {**nada, **quietas})], (0.20, 0.90)), entra=0.03, ondas=0.4, mirada=0.2)
    # Antes de embestir: baja la corona como un ariete y escarba con una pata.
    escarba = lambda z, y: {"@pie00": dict(sitio=(0, y, z), giro=(-10 if y else 0, 0, 0))}
    f.gesto("apunta", [(0, {**nada, **quietas}), (0.20, {**c(0.8, 1.0, 4), **t(3), **k(8), **cejas(1.0), **quietas}), (0.44, {**c(-2.0, 2.0, -7), **t(-6), **k(-14), **cejas(-1.0, -5), **capas(2, 3)}), (0.55, escarba(-4.6, 3.0)), (0.69, {**escarba(2.6, 0), **c(-2.3, 2.3, -8), **k(-11, 0, 3)}, "golpe"), (0.81, {**escarba(-4.6, 3.0), **c(-2.0, 2.1, -7), **k(-9, 0, -2)}), (0.95, {**escarba(2.6, 0), **c(-2.4, 2.5, -9), **k(-11, 0, 3)}, "golpe"), (1.07, escarba(-1.0, 1.6)),
        (1.21, {**c(-3.2, 3.2, -10), **t(-8), **k(-7), **cejas(-1.3, -8), **quietas}), (1.40, {**c(-3.5, 3.6, -11), **t(-9), **k(-5), **cejas(-1.3, -8), **capas(3, 4)})], entra=0.12, ondas=0.3, mirada=0.5, retraso=tarde)
    f.gesto("embiste", [(0, {**c(-1.0, -1.0, -13), **t(-9), **k(6), **cejas(-1.3, -8), **capas(-4, -6)}), (0.25, {**c(-0.6, -1.0, -14), **t(-10), **k(9, 0, 2), **capas(-5, -8)}), (0.5, {**c(-1.0, -1.0, -13), **t(-9), **k(6), **cejas(-1.3, -8), **capas(-4, -6)})], bucle=True, anda=1.0, entra=0.12, ondas=0.2, mirada=0)
    # Se estampa, sale rebotado, cae sentado sobre las patas y después todo le da vueltas.
    vueltas = []
    for i in range(12):
        a, b = i * np.pi / 2, 1.0 - 0.04 * i
        vueltas.append((round(0.66 + 0.235 * i, 3), {**c(-1.6, 1.0 * np.cos(a) * b, 3.2 * np.cos(a) * b, 1.5 * np.sin(a) * b, 3.8 * np.sin(a) * b), **t(3.5 * np.cos(a) * b, 0, 4 * np.sin(a) * b), **k(-5 + 9 * np.cos(a + 0.5) * b, 15 * np.sin(a + 0.5) * b, 11 * np.sin(a + 0.5) * b), **cejas(1.6, 14),
            **capas(-3 * np.cos(a - 0.6) * b, -4 * np.cos(a - 1.1) * b, -3 * np.sin(a - 0.6) * b, -5 * np.sin(a - 1.1) * b), **corona(0, 2 * np.cos(a), 4 + 2 * np.sin(a))}))
    f.gesto("mareo", _guina([(0, {**c(-1.4, -2.0, -12), **t(-9), **k(-8), **cejas(-1.3, -8)}), (0.06, {**c(-3.4, 1.0, -4), **t(-10, 0, 0, 0.90), **k(-16, 0, 0, 0.93), **cejas(1.8, 14), **capas(5, 8, 0, 0, 1.03), **corona(0.8, -4, 0)}, "golpe"),
        (0.22, {**c(1.4, 4.4, 11), **t(8, 0, 0, 1.05), **k(14, 0, -7), **capas(-5, -8), **corona(1.3, 4, 4), "@pie00": dict(sitio=(0, 5, 1), giro=(14, 0, 0)), "@pie01": dict(sitio=(0, 4, 1), giro=(12, 0, 0))}, "frena"), (0.42, {**c(-3.0, 2.6, 2), **t(-2, 0, 0, 0.96), **k(-9, -6, 8), **capas(2, 4, 0, 0, 1.02), **corona(0, 0, 5), **quietas}, "golpe"), *vueltas,
        (3.46, {**c(-0.8), **t(), **k(-9), **cejas(-0.4, 0), **capas(), **corona(0, 0, 3)}), *[(round(3.50 + 0.05 * i, 2), k(-6, 13 * (-1) ** i, 6 * (-1) ** i)) for i in range(3)], (3.75, {**nada, **quietas})], (0.9, 1.5, 2.1, 2.7, 3.3)), marcas={"golpe": 0.06}, entra=0.04, ondas=0, mirada=0)
    # Se recoge, levanta la corona y, al estirarse, deslumbra.
    f.gesto("brilla", [(0, {**nada, **quietas}), (0.34, {**c(-3.0, 0.4, -5), **t(-8, 0, 0, 0.95), **k(-20), **cejas(-1.0), **capas(2, 3)}), *[(round(0.50 + 0.1 * i, 2), {**c(-3.0 + 0.10 * i, 0.4, -5 + 0.3 * i, 0.25 * (-1) ** i), **k(-20 + 0.9 * i, 0, 0.8 * (-1) ** i), **corona(0, 0, 0.8 * (-1) ** i)}) for i in range(12)], (1.72, {**c(-3.4, 0.6, -5), **t(-8, 0, 0, 0.94), **k(-16), **cejas(-1.3, -6)}),
        (1.90, {**c(1.6, -0.6, 3), **t(5, 0, 0, 1.07), **k(13, 0, 0, 1.03), **cejas(1.6), **capas(-4, -6, 0, 0, 1.04), **corona(1.0)}, "golpe")], marcas={"golpe": 1.9}, entra=0.1, ondas=0.4, mirada=0.5, retraso=tarde)
    # Y se queda posando, encantado de haberse conocido.
    f.gesto("posa", _guina([(0, {**c(1.6, -0.6, 3), **t(5, 0, 0, 1.07), **k(13, 0, 0, 1.03), **cejas(1.6), **capas(-4, -6, 0, 0, 1.04), **corona(1.0)}), (0.32, {**c(0.3, 0, 2), **t(5, 7), **k(9, 18, 0), **cejas(1.0), **capas(-1, -2), **corona()}, "frena"), (0.70, {**c(0.5, 0, 2, 0.5, 1.2), **t(5, 9, -1.5), **k(10, 22, -5), **cejas(1.3)}), (1.00, {**c(-0.3, 0, 2), **t(4, 2), **k(4, 4), **cejas(0)}), (1.30, {**c(0.5, 0, 2, -0.5, -1.2), **t(5, -9, 1.5), **k(10, -22, 5), **cejas(1.3)}), (1.72, {**k(11, -24, 6)}),
        (2.0, {**c(-0.7), **t(1), **k(-6), **cejas(-0.5), **capas()}), (2.5, {**nada, **quietas})], (0.86, 1.52, 1.88)), entra=0.04, ondas=0.6, mirada=0.1)
    # Coge impulso y escupe los cartuchos, uno tras otro, de un cabezazo cada uno.
    f.gesto("dinamita", [(0, {**nada, **quietas}), (0.24, {**c(-1.8, 1.0, -4), **t(-7, 0, 0, 0.95), **k(-14), **cejas(-0.8)}), (0.42, {**c(-2.4, 1.4, -4), **k(-18), **cejas(-1.2)}, "golpe"), (0.62, {**c(-1.0, 1.8, 2), **t(2, 0, 0, 1.05), **k(4), **cejas(0.6), **capas(-1, -2, 0, 0, 1.01)}), (0.82, {**c(-2.4, 2.4, 4), **t(5, 0, 0, 1.08), **k(12, 0, 0, 1.03), **cejas(1.0)}), (1.0, {**c(0.4, -2.0, -5), **t(-7, 0, 0, 0.94), **k(-12, 0, 0, 1.0), **cejas(-1.2, -6), **capas(3, 5), **corona(0.6, -3, 0)}, "golpe"),
        *[e for i in range(4) for e in ((round(1.05 + 0.1 * i, 2), {**c(-0.8, -0.4, 0), **t(-2), **k(3, 8 * (-1) ** i)}), (round(1.10 + 0.1 * i, 2), {**c(0.2, -1.6, -4), **t(-6), **k(-10, 11 * (-1) ** (i + 1))}, "golpe"))], (1.60, {**c(-1.0), **t(), **k(5), **cejas(0.4), **capas(), **corona()}), (1.85, {**nada, **quietas})], marcas={"golpe": 1.0}, entra=0.1, ondas=0.3, mirada=0.6)
    # Llama a su guardia a voces y se encierra en sí mismo hasta que acaban con ella.
    f.gesto("llama", [(0, {**nada, **quietas}), (0.28, {**c(-2.8, 1.0, -5), **t(-7, 0, 0, 0.94), **k(-18), **cejas(-1.0)}), (0.52, {**c(1.6, -0.6, 4), **t(6, 0, 0, 1.07), **k(20, 0, 0, 1.05), **cejas(1.8), **capas(-3, -5, 0, 0, 1.03), **corona(1.2)}, "golpe"), *[(round(0.62 + 0.07 * i, 2), {**c(1.6, 0, 4, 0, 0.7 * (-1) ** i), **k(20, 4 * (-1) ** i, 0, 1.05 - 0.02 * (i % 2)), **corona(0.3 * (i % 2))}) for i in range(10)],
        (1.50, {**c(-1.4), **t(-2), **k(-7), **cejas(-0.8), **capas(), **corona()}), (1.80, {**c(-3.4), **t(-5, 0, 0, 0.96), **k(-11), **cejas(-1.0)})], marcas={"golpe": 0.52}, entra=0.1, ondas=0.3, mirada=0.3, retraso=tarde)
    en_guardia = {**c(-3.4), **t(-5, 0, 0, 0.96), **k(-11), **cejas(-1.0), **quietas}
    rie = lambda i: {**c(-3.4 + 0.9 * (i % 2)), **t(-5 + 3 * (i % 2), 0, 0, 0.96 + 0.02 * (i % 2)), **k(-9 + 6 * (i % 2)), **cejas(0.4)}
    f.gesto("guardia", _guina([(0, en_guardia), (0.6, {**c(-3.1), **k(-9, 15), **cejas(-0.4)}), (1.2, {**c(-3.5), **k(-11, -15), **cejas(-1.0)}), (1.6, k(-8)), *[(round(1.72 + 0.09 * i, 2), rie(i)) for i in range(8)], (2.6, {**c(-3.5), **t(-5, 0, 0, 0.96), **k(-12), **cejas(-1.0)}), (3.2, en_guardia)], (0.9, 1.5, 2.8)), bucle=True, entra=0.25, ondas=0.5, mirada=0.3)
    f.gesto("ruge", [(0, {**nada, **quietas}), (0.34, {**c(-2.8, 1.2, -6), **t(-8, 0, 0, 0.94), **k(-19), **cejas(-1.2, -6)}), (0.60, {**c(0.6, -2.0, -2), **t(3, 0, 0, 1.08), **k(15, 0, 0, 1.06), **cejas(1.8), **capas(-4, -6, 0, 0, 1.04), **corona(1.0)}, "golpe"), *[(round(0.68 + 0.07 * i, 2), {**c(0.6, -2.0, -2, 0, 0.8 * (-1) ** i), **k(15 - 0.9 * i, 5 * (-1) ** i, 0, 1.06 - 0.02 * (i % 2)), **corona(0.3 * (i % 2))}) for i in range(13)],
        (1.70, {**c(-1.0), **t(), **k(-6), **cejas(-0.5), **capas(), **corona()}), (2.0, {**nada, **quietas})], marcas={"golpe": 0.6}, entra=0.1, ondas=0.3, mirada=0.5)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-0.6, 0.8, 2, 0, 1.2), **t(3, 0, 0, 0.98), **k(6, 5, 4), **cejas(1.2, 8), **corona(0.9, 2, -3)}, "frena"), (0.17, {**c(0.2), **t(-1, 0, 0, 1.01), **k(-2, -2, -1), **cejas(-0.4), **corona(0, 0, 1)}), (0.38, nada)], suma=True)
    # Encaja el último golpe, se tambalea, gira sobre una pata y cae de lado como un árbol, con un bote al llegar al suelo.
    ejes = {n: f.poner()[f"pie{n}"][0] for n in PATAS}

    def caido(a, alza=0.0, rueda=0.0):
        """Entero, volcado a grados sobre el borde de los pies. Las patas van con él."""
        borde, r = np.array((-13.0, 0, 0)), giro(0, rueda, 0) @ giro(0, 0, a)
        return {"raiz": dict(sitio=tuple(borde - r @ borde + (0, alza, 0)), giro=(0, rueda, a)), **{f"@pie{n}": dict(en=tuple(borde + r @ (p - borde) + (0, alza, 0)), giro=(0, rueda, a)) for n, p in ejes.items()}}

    cae = [(0.92 + 0.46 * u, {**caido(-4 + 92 * u ** 2.3)}, "lineal") for u in np.linspace(0, 1, 12)]
    bote = [(1.38 + 0.26 * u, {**caido(88 - 9 * math.sin(math.pi * u), 0)}, "lineal") for u in np.linspace(0, 1, 9)[1:]]
    f.gesto("muere", sorted([(0, {**nada, **quietas, "raiz": dict(sitio=(0, 0, 0), giro=(0, 0, 0))}), (0.10, {**c(0.4, 1.4, 7), **t(6), **k(14, -9, -7), **cejas(2.0, 14), **corona(1.2, 3, -3)}, "frena"), (0.34, {**c(-1.8, 0.6, -2, 1.5, 4.5), **t(-3, 4, 3), **k(-8, 11, 8), **corona(0, 0, 4)}), (0.60, {**c(-1.4, 1.0, 2, -1.5, -4.5), **t(-1, -4, -3), **k(-4, -13, -9), **corona(0, 0, -3)}), (0.84, {**c(-0.8, 0, 0, 1.0, 3), **t(1), **k(4, 0, 6), **corona(0, 0, 3)}),
        *cae, *bote, (1.38, {**c(), **t(0, 0, 6, 0.95), **k(0, 0, 9, 0.96), **corona(0.6, 0, 5)}, "golpe"), (1.50, {**t(0, 0, -3, 1.02), **k(0, 0, -5)}, "frena"), (1.66, {**t(), **k(0, 0, 3), **corona(0, 0, 4)}), (2.2, {**caido(88), **k(-6, 0, 4), **cejas(1.0, 12)}), (2.6, {**k(4, 0, 2), **cejas(-1.2, 4)}), (3.2, {**caido(88), **t(), **k(3, 0, 2), **cejas(-1.2, 4), **corona(0, 0, 4)}),
        *[(a, {f"ojo{j}": dict(talla=v) for j, _ in LADOS}) for a, v in ((0, 1), (1.90, 1), (1.96, 0.05), (2.04, 0.05), (2.10, 1), (2.44, 1), (2.52, 0.05), (2.60, 0.6), (2.72, 0.05), (3.2, 0.05))]], key=lambda q: q[0]), marcas={"golpe": 1.38}, entra=0.08, ondas=0, mirada=0)
    return f
