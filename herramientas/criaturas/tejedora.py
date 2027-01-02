"""La Tejedora: la araña gigante de la noche de caza, con la misma escultura de generar_fieras.py partida por sus articulaciones. Nunca está quieta del todo: siempre tiene algo entre los palpos."""
import numpy as np

import generar_fieras as fieras
from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import junta, montar
from escultor import giro

FIERA = fieras.FIERAS["arana"]
MONTA = {papel: (np.array(eje, float), a) for _, papel, eje, a in FIERA["monta"]}
TRONCO, VIENTRE = MONTA["cuerpo"][0], MONTA["abdomen"][0]
LADOS = (1, -1)  # el 0, el derecho, y el 1, el izquierdo
#: De la cadera a la rodilla y a la punta del pie, con la pata hacia x positiva.
RODILLA, PIE = np.array((13, 11.5, 0)), np.array((25, -20.6, 0))
#: pata -> dónde nace, los grados a los que sale y hacia dónde va. El primer número, de delante atrás; el segundo, el lado.
PATAS = {f"{k // 2}{k % 2}": (*MONTA[f"pata{k}"], giro(y=MONTA[f"pata{k}"][1]) @ (1.0, 0, 0)) for k in range(8)}
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", TRONCO),
    "abdomen": ("tronco", VIENTRE),
    **{h: v for j, s in enumerate(LADOS) for h, v in {
        f"quelicero{j}": ("tronco", TRONCO + (s * 2.9, -2.4, -13)), f"palpo{j}": ("tronco", TRONCO + (s * 6, -1.6, -11)),
        f"mano{j}": (f"palpo{j}", TRONCO + (s * 9.2, -1.2, -17)), f"dedo{j}": (f"mano{j}", TRONCO + (s * 7.6, -8, -20))}.items()},
    **{h: v for n, (c, _, _) in PATAS.items() for h, v in {f"cadera{n}": ("tronco", c), f"femur{n}": (f"cadera{n}", c), f"tibia{n}": (f"femur{n}", c + RODILLA), f"punta{n}": (f"tibia{n}", c + PIE)}.items()},
}
REPOSOS = {f"cadera{n}": (0, a, 0) for n, (_, a, _) in PATAS.items()}
CAMARA = dict(CENTRO=(0, 17, 0), ZOOM=5.2, MEDIDA=(520, 380))
CENTRO, ZOOM, MEDIDA = CAMARA.values()


def esculpir():
    m, enteras = Bloques(), {}

    def pon(hueso, pieza, eje, que=None):
        """@param eje la articulación de esa pieza de FIERAS, en la figura"""
        centro = (0, 24, 0)
        entera = enteras.setdefault(pieza, fieras.pieza("arana", pieza))
        m.pon(hueso, entera if que is None else con_los_colores(fieras.pieza("arana", pieza, que=que), entera, 0.72), eje + np.array(FIERA["piezas"][pieza][2]) - centro, HUESOS[hueso][1], centro)

    pon("tronco", "cuerpo", TRONCO, ("torax",))
    pon("abdomen", "abdomen", VIENTRE)
    for j, s in enumerate(LADOS):
        for h in ("quelicero", "palpo", "mano"):
            pon(f"{h}{j}", "cuerpo", TRONCO, (f"{h}{s}",))
    for n, (cadera, _, _) in PATAS.items():
        for h in ("femur", "tibia"):
            if n == "00":
                pon(f"{h}00", "pata", cadera, (h,))
            else:
                m.repite(f"{h}{n}", f"{h}00", cadera + FIERA["piezas"]["pata"][2] - (0, 24, 0), HUESOS[h + n][1])
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def patas(sube, dobla, cuales=PATAS):
    """Las patas en el aire. @param sube, dobla los grados que se levantan desde la cadera y que se abren por la rodilla, o una función de la pata"""
    return {h + n: (0, 0, g(n) if callable(g) else g) for n in cuales for h, g in (("femur", sube), ("tibia", dobla))}


def firmes(y=0.0, gx=0.0, gz=0.0, cuales=PATAS):
    """Las mismas patas, sin que se despeguen del suelo ni lo atraviesen cuando el tronco se mueve así y nadie las planta."""
    sale = {}
    for n in cuales:
        x, _, z = PATAS[n][0] - TRONCO + PATAS[n][2] * PIE[0]
        sale["femur" + n] = (0, 0, -(y * 57.3 - z * gx + x * gz) / PIE[0])
    return sale


def figura(molde):
    f = montar("tejedora", FIERA["escala"], FIERA["ancho"], FIERA["alto"], HUESOS, molde, reposos=REPOSOS)
    for n in PATAS:
        f.pata(f"punta{n}", f"femur{n}", f"tibia{n}", dobla=(0, 1, 0))
    for j in "01":
        f.pata(f"dedo{j}", f"palpo{j}", f"mano{j}", dobla=(0, 1, 0), planta=False)
    f.mira("tronco", 0.35, 14, 20)
    f.muelle("abdomen", "gx", 60, 5, frente=-1.6, sube=3.5, tope=22).muelle("abdomen", "gy", 50, 5, giro=-9, lado=-2, tope=20)
    f.onda("abdomen", "t", 0.018, 0.42).onda("quelicero0", "gz", 3, 0.9, 0.0, "quieto").onda("quelicero1", "gz", 3, 0.9, 0.5, "quieto")
    nada = {h: (0, 0, 0) for h in ("abdomen", "quelicero0", "quelicero1", "@dedo0", "@dedo1")}
    c = lambda y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0: {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz))}
    abre = lambda a, x=0.0: {"quelicero0": (x, 0, a), "quelicero1": (x, 0, -a)}
    vientre = lambda gx=0.0, gy=0.0, y=0.0, z=0.0: {"abdomen": dict(giro=(gx, gy, 0), sitio=(0, y, z))}
    quietas = {f"@punta{n}": (0, 0, 0) for n in PATAS}

    def con(postura, x=0.0, y=0.0, z=0.0):
        """Con los palpos siguiendo al tronco: si no, al echarse encima se quedan atrás y se doblan de golpe. @param x, y, z lo que además se apartan hacia fuera, arriba y atrás"""
        q, sale = postura["tronco"], {}
        for j, s in enumerate(LADOS):
            dedo = HUESOS[f"dedo{j}"][1]
            sale[f"@dedo{j}"] = tuple(giro(*q["giro"]) @ (dedo + (s * x, y, z) - TRONCO) + TRONCO + q["sitio"] - dedo)
        return {**postura, **sale}

    # Teje: un palpo pasa por encima del otro una y otra vez.
    def teje(t0, t1, veces):
        sale = []
        for i in range(veces * 2 + 1):
            t, s = t0 + (t1 - t0) * i / (veces * 2), 1 if i % 2 else -1
            sale.append((t, {"@dedo0": (-5.0, 4.6, -1.6) if s > 0 else (-1.4, 1.8, -0.6), "@dedo1": (1.4, 1.8, -0.6) if s > 0 else (5.0, 4.6, -1.6)}))
        return sale

    f.marcha("reposo", 7.2, rumbo="quieto", claves=junta(
        [(0, {**c(), **vientre(), **nada, **quietas}), (0.20, c(-0.9, 0.3)), (0.38, c(0.1)), (0.44, {"@dedo0": (0, 0, 0), "@dedo1": (0, 0, 0)})], teje(0.04, 0.40, 5),
        # Tantea el suelo con una pata delantera.
        [(0.46, {"@punta00": (0, 0, 0)}), (0.51, {**c(-0.3, 0.6, 3, -0.5), "@punta00": (-2, 9, -4)}), (0.55, {"@punta00": (-3.5, 2.0, -6)}), (0.575, {"@punta00": (-3.5, 5.0, -5.4)}), (0.60, {"@punta00": (-3.5, 2.0, -6)}), (0.625, {"@punta00": (-3.5, 5.5, -5)}), (0.68, {**c(-0.8, 0.2), "@punta00": (0, 0, 0)}),
         # Y se rasca el vientre con una de atrás.
         (0.72, {**vientre(), "@punta31": (0, 0, 0)}), (0.76, vientre(-9, 6)), (0.80, {**vientre(-7, -7), "@punta31": (-3, 4, 2)}), (0.84, {**vientre(-10, 6), "@punta31": (0, 0, 0)}), (0.90, vientre(2)), (1, {**c(), **vientre(), **nada, **quietas})]))
    # Ocho patas en dos tandas, con una ola de detrás adelante.
    fase = {f"punta{k}{j}": (0.5 * ((k + j) % 2) + 0.055 * (3 - k)) % 1 for k in range(4) for j in range(2)}
    va = lambda y, s: {**c(y, 0, 0, 0.5 * s, 1.6 * s, 1.5 * s), "abdomen": (0, -3.5 * s, -2 * s)}
    f.marcha("paso", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.25, va(0.2, 0)), (0.5, va(-0.6, -1)), (0.75, va(0.2, 0)), (1, va(-0.6, 1))], alto=5.5, apoyo=0.62, punta=0)
    f.marcha("carrera", 28, 5.1, fase, [(0, va(-2.6, 1.3)), (0.25, va(-1.2, 0)), (0.5, va(-2.6, -1.3)), (0.75, va(-1.2, 0)), (1, va(-2.6, 1.3))], alto=7.5, apoyo=0.48, punta=0)
    f.marcha("gira", 46, 90, fase, [(0, va(-0.8, 1)), (0.5, va(-0.8, -1)), (1, va(-0.8, 1))], rumbo="giro", alto=5.5)
    f.marcha("lado", 15, 1.3, fase, [(0, va(-0.6, 1)), (0.5, va(-0.6, -1)), (1, va(-0.6, 1))], rumbo="lado", alto=5.5, apoyo=0.62, punta=0)

    alza = lambda a, b=0.0: {"@punta00": (4 * a, 30 * a, 7 * a + b), "@punta01": (-4 * a, 30 * a, 7 * a - b), "@punta10": (5 * a, 17 * a, -6 * a - b), "@punta11": (-5 * a, 17 * a, -6 * a + b)}
    # Muerde: se echa encima y cierra los colmillos.
    f.gesto("muerde", [
        (0, {}), (0.13, con({**c(3.0, 4.5, 12), **abre(20, 26), **vientre(-10), "@punta00": (0, 11, 3), "@punta01": (0, 11, 3)}, 4, 5, 2), "frena"),
        (0.25, con({**c(-4.6, -9.5, -11), **abre(-5, -22), **vientre(8), "@punta00": (4, 0, -9), "@punta01": (-4, 0, -9), "@punta10": (3, 0, -5), "@punta11": (-3, 0, -5)}, -2, 0.5, -3.5), "golpe"),
        (0.36, con({**c(-5.0, -8.5, -8), **abre(8, -6)}, -3, -1, 0.5), "frena"), (0.44, con({**c(-4.0, -6.5, -6), **abre(-4, -16)}, -2, 0, -1)),
        (0.64, {**c(), **vientre(), **nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # Avisa de que va a saltar: se planta en alto, enseña los colmillos y se agacha como un muelle.
    f.gesto("prepara", [
        (0, {}), (0.22, con({**c(4.5, 3.0, 24), **alza(1.0), **abre(26, 20), **vientre(-14)}, 4, 4, 1), "rebota"),
        *[(0.30 + 0.07 * i, {**alza(1.0, 2.4 * (-1) ** i), **abre(26 + 6 * (-1) ** i, 20)}) for i in range(5)],
        (0.80, con({**c(-9.5, 6.5, 7), **quietas, **abre(10), **vientre(2)}, 0, 2, 3), "golpe"), (1.0, con({**c(-10.4, 8.5, 10), **vientre(-3)}, 0, 2.5, 4))],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.4)
    # En el aire: patas atrás al despegar y abiertas al frente para caer encima.
    f.gesto("salta", [
        (0, {**c(-4, 0, 16), **patas(-18, 26), **abre(8)}), (0.12, {**c(2, 0, 30), **patas(lambda n: -46 if n[0] in "23" else -20, lambda n: 58 if n[0] in "23" else 40), **vientre(16)}, "frena"),
        (0.48, {**c(3, 0, 4), **patas(lambda n: 16 if n[0] in "01" else -24, lambda n: 26 if n[0] in "01" else 30), **vientre(-6), **abre(24, 10)}), (0.86, {**c(2, 0, -12), **patas(lambda n: 2 if n[0] in "01" else -8, lambda n: 16 if n[0] in "01" else 10), **vientre(-20), **abre(28, 20)}), (1.1, {**c(2, 0, -14), **patas(-4, 8)})],
        marcas={"cae": 1.0}, planta=False, entra=0.05, ondas=0, mirada=0)
    f.gesto("cae", [
        (0, {**c(-4, 0, -8), **patas(8, -6)}), (0.07, con({**c(-9.6, 0, 5), **vientre(4), **abre(-4), **{f"@punta{n}": tuple(d * 3.0) for n, (_, _, d) in PATAS.items()}}, 3, 2.5), "golpe"),
        (0.22, con({**c(-7.6, 0, 0), **vientre(-12)}, 1, 1.5), "frena"), (0.34, con(c(-8.2, 0, 2), 0.5, 1.5)), (0.52, con({**vientre(4), **c(-3)})), (0.72, {**c(), **vientre(), **nada, **quietas})], marcas={"golpe": 0.07}, entra=0.03, ondas=0, mirada=0.2)
    # Lanza la telaraña: agacha la cabeza, levanta el vientre como un escorpión y da el latigazo.
    f.gesto("teje", [
        (0, {}), (0.2, {**c(-2.5, 1.5, -6), **vientre(-30, 0, 0.8, 0.8), "@dedo0": (-3, 5, 2), "@dedo1": (3, 5, 2)}), (0.5, con({**c(-4.0, 3.5, -18), **vientre(-76, 0, 2.6, 2.6), **abre(10)}, -3, 3, 2), "frena"),
        *[(0.56 + 0.07 * i, vientre(-76 + 4 * (-1) ** i, 7 * (-1) ** i, 2.6, 2.6)) for i in range(5)], (0.90, con({**c(-2.0, 6.0, -12), **vientre(-62, 0, 2.0, 2.4)}, -3, 2, 3)),
        (1.0, con({**c(-3.4, -4.0, -20), **vientre(-87, 0, 3.0, 2.6), **abre(22)}, 3, 4, -2), "golpe"), (1.14, con({**c(-3.2, -2.5, -17), **vientre(-80, 0, 2.8, 2.6)}, 2, 3, -1), "frena"), (1.45, con({**c(-2, 0, -3), **vientre(-18, 0, 0.4, 0.4), **abre(0)})), (1.7, {**c(), **vientre(), **nada})],
        marcas={"golpe": 1.0}, entra=0.1, ondas=0.2, mirada=0.3)
    # Se alza sobre las patas de atrás y chilla; al caer, pisa con todas.
    f.gesto("ruge", [
        (0, {}), (0.28, con({**c(-5, 3, -6), **vientre(8), **quietas}, 0, 1, 2)), (0.60, con({**c(9.0, 9.0, 44), **alza(1.25), **abre(34, 30), **vientre(-30)}, 5, 2, 0), "rebota"),
        *[(0.70 + 0.075 * i, con({**c(9.0, 9.0, 44), **alza(1.25, 3.4 * (-1) ** i), **abre(34 + 8 * (-1) ** i, 30)}, 5, 2 + 2 * (-1) ** i, 0)) for i in range(8)],
        (1.34, con({**c(-6.4, -4, -5), **quietas, **abre(6), **vientre(9)}, 2, 2, -1), "golpe"), (1.5, con({**c(-5.0, -3, -3), **vientre(-6)}, 0.5, 1), "frena"), (1.8, {**c(), **vientre(), **nada, **quietas})],
        marcas={"golpe": 1.34}, ondas=0.2, mirada=0.3)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.8, 2.4, 5, 0, 3), **firmes(-1.8, 5, 3), **abre(16, 8), "abdomen": (-12, 7, 0)}, "frena"), (0.18, {**c(0.5, -0.5, -2, 0, -1), **firmes(0.5, -2, -1), "abdomen": (5, -3, 0), **abre(-3)}), (0.36, {**c(), **firmes(), "abdomen": (0, 0, 0), **abre(0)})], suma=True)
    # Cae de bruces, intenta levantarse y se vuelca de lado: las patas de abajo quedan tendidas y las de arriba se le cierran. No llega a darse la vuelta porque panza arriba no le daría la luz.
    vuelca = lambda gz, y=0.0, gx=0.0: {"raiz": dict(sitio=(0, y, 0), giro=(gx, 0, gz))}
    yace = lambda sube, cierra: patas(lambda n: (15.5, 25, 25.5, 16.5)[int(n[0])] if n[1] == "1" else sube, lambda n: 91 if n[1] == "1" else 10 - cierra * (60 if n[0] in "03" else 43))
    f.gesto("muere", [
        (0, {}), (0.12, {**c(3, 2, 22), **patas(lambda n: 30 if n[0] in "01" else 6 if n[0] == "2" else 20, lambda n: -20 if n[0] in "01" else 0), **abre(30, 20)}, "frena"), (0.42, {**c(-8, 0, 3, 0, 5), **patas(24, 26), **abre(4), **vientre()}, "golpe"), (0.58, {**c(-6, 0, 4, 0, -5), **patas(18, 12)}),
        (0.84, {**vuelca(0), **c(-4, 0, 4, 0, -7), **patas(lambda n: 6 if n[1] == "1" else 20, lambda n: 0 if n[1] == "1" else 10), **abre(14, 14)}), (0.94, {**c(-4.6, 0, 3, 0, -4)}), (1.04, {**vuelca(12), **c(-4, 0, 4, 0, -2), **yace(8, 0.1)}),
        (1.30, {**vuelca(58, -1.5), **c(), **yace(26, -0.2), **vientre(-4), **abre(10, 24), "palpo1": (0, 0, 42)}, "golpe"), (1.40, {**vuelca(53, -0.6), **yace(18, 0.1), **vientre(5)}, "frena"), (1.52, {**vuelca(58, -1.5), **yace(8, 0.2), **vientre()}, "golpe"),
        # Se cierra poco a poco; dos patas dan el último tirón.
        (1.95, {**yace(-14, 0.85), **abre(6, 10)}), (2.06, {**yace(-14, 0.85), **patas(18, -14, ("10", "20"))}, "frena"), (2.28, yace(-20, 0.95)), (2.5, {**vuelca(58, -1.5), **c(), **yace(-22, 1), **abre(3, 6)})],
        marcas={"golpe": 1.3}, planta=False, entra=0.06, ondas=0, mirada=0)
    return f
