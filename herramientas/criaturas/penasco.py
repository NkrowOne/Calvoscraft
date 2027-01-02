"""El Peñasco: la tortuga gigante de la noche de caza, con la misma escultura de generar_fieras.py partida por sus articulaciones. Se mueve despacio y pesa: todo le llega un poco después, del caparazón a la punta de la cola."""
import numpy as np

import generar_fieras as fieras
from criaturas.bloques import Bloques, con_los_colores
from criaturas.criatura import junta, montar

FIERA = fieras.FIERAS["tortuga"]
MONTA = {papel: (np.array(eje, float), a) for _, papel, eje, a in FIERA["monta"]}
TRONCO, CABEZA = MONTA["cuerpo"][0], MONTA["cabeza"][0]
#: pata -> dónde nace y los grados a los que mira. El primer número, delante o detrás; el segundo, el lado: 0, el derecho, y 1, el izquierdo.
PATAS = {f"{k // 2}{k % 2}": MONTA[f"pata{k}"] for k in range(4)}
HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", TRONCO),
    "cuello": ("tronco", CABEZA + (0, -0.6, 5)),
    "cabeza": ("cuello", CABEZA + (0, 3.6, -9)),
    "mandibula": ("cabeza", CABEZA + (0, 1.6, -11.5)),
    "cola": ("tronco", TRONCO + (0, -3, 20.5)),
    **{h: v for n, (c, _) in PATAS.items() for h, v in {f"muslo{n}": ("tronco", c + (0, 2, 0)), f"pierna{n}": (f"muslo{n}", c + (0, -3.4, 0)), f"pie{n}": (f"pierna{n}", c + (0, -8, 0))}.items()},
}
REPOSOS = {f"muslo{n}": (0, a, 0) for n, (_, a) in PATAS.items()}
CAMARA = dict(CENTRO=(0, 16, -3), ZOOM=6.0, MEDIDA=(520, 380))
CENTRO, ZOOM, MEDIDA = CAMARA.values()


def esculpir():
    m, enteras, centro = Bloques(), {}, (0, 24, 0)

    def pon(hueso, pieza, eje, que):
        """@param eje la articulación de esa pieza de FIERAS, en la figura"""
        entera = enteras.setdefault(pieza, fieras.pieza("tortuga", pieza))
        m.pon(hueso, con_los_colores(fieras.pieza("tortuga", pieza, que=(que,)), entera, 0.84, pareja=True), eje + np.array(FIERA["piezas"][pieza][2]) - centro, HUESOS[hueso][1], centro)

    pon("tronco", "cuerpo", TRONCO, "concha")
    pon("cola", "cuerpo", TRONCO, "cola")
    for h, que in (("cuello", "cuello"), ("cabeza", "cabeza"), ("mandibula", "pico")):
        pon(h, "cabeza", CABEZA, que)
    for n, (cadera, _) in PATAS.items():
        for h in ("muslo", "pierna", "pie"):
            if n == "00":
                pon(h + n, "pata", cadera, h)
            else:
                m.repite(h + n, f"{h}00", cadera + FIERA["piezas"]["pata"][2] - centro, HUESOS[h + n][1])
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = montar("penasco", FIERA["escala"], FIERA["ancho"], FIERA["alto"], HUESOS, molde, reposos=REPOSOS)
    lado = lambda n: 1 if n[1] == "0" else -1
    for n in PATAS:
        f.pata(f"pie{n}", f"muslo{n}", f"pierna{n}", dobla=(lado(n), 0.2, -0.5 if n[0] == "0" else 0.5))
    f.mira("cuello", 0.45, 14, 30).mira("cabeza", 0.45, 16, 34)
    f.muelle("cola", "gy", 34, 4, giro=-16, lado=-3, tope=30)
    f.onda("tronco", "t", 0.008, 0.16)

    def c(y=0.0, z=0.0, gx=0.0, x=0.0, gz=0.0, gy=0.0, hombros=0.75):
        """El caparazón. @param hombros cuánto de lo que baja lo absorben las caderas, metiéndose en él, y no las rodillas"""
        return {"tronco": dict(sitio=(x, y, z), giro=(gx, gy, gz)), **{f"muslo{n}": dict(sitio=(0, max(-y, 0) * hombros, 0)) for n in PATAS}}

    cara = lambda a=0.0, b=0.0, boca=0.0, gy=0.0, gz=0.0, sale=0.0: {"cuello": dict(giro=(a, gy * 0.5, gz * 0.4), sitio=(0, 0, -sale)), "cabeza": (b, gy * 0.5, gz * 0.6), "mandibula": (-boca, 0, 0)}
    rabo = lambda a=0.0, b=0.0: {"cola": (a, b, 0)}
    quietas = {f"@pie{n}": (0, 0, 0) for n in PATAS}
    nada = {**c(), **cara(), **rabo()}

    # Mastica con calma, mira a un lado y a otro y se sacude las hojas.
    f.marcha("reposo", 8.0, rumbo="quieto", claves=junta(
        [(0, nada), (0.08, {**c(-0.6), **cara(-4, -4, 7)}), (0.12, cara(-5, -4, 0)), (0.16, cara(-4, -5, 8)), (0.20, cara(-5, -4, 0)), (0.24, {**c(0), **cara(-3, -3, 7)}), (0.28, cara(-2, -2, 0)),
         (0.38, {**c(-0.5, 0, 0, 0.4), **cara(6, 4, 0, 26), **rabo(0, -14)}), (0.50, cara(7, 3, 0, 28, 4)), (0.62, {**c(-0.1, 0, 0, -0.4), **cara(4, 2, 0, -24), **rabo(0, 14)}), (0.70, cara(4, 3, 0, -25, -4)),
         (0.78, {**c(-1.2, 0.4), **cara(-6, -6)}), (0.80, c(-0.9, 0.4, 0, 0, 2.2)), (0.82, c(-0.9, 0.4, 0, 0, -2.2)), (0.84, {**c(-0.9, 0.4, 0, 0, 1.8), **cara(-8, -4, 0, 0, 8)}), (0.86, {**c(-0.9, 0.4, 0, 0, -1.4), **cara(-8, -4, 0, 0, -8)}), (0.90, {**c(0), **cara(6, 8, 16)}), (0.95, cara(3, 3, 0)),
         (1, nada)]))
    va = lambda y, s, gx=0.0: {**c(y, 0, gx, 1.5 * s, 2.5 * s, 2.2 * s, hombros=0), **rabo(0, -12 * s)}
    paso = {"pie00": 0.25, "pie10": 0.0, "pie01": 0.75, "pie11": 0.5}
    f.marcha("paso", 14, 0.7, paso, [(0, {**va(-2.0, 1), **cara(-5, 4)}), (0.25, {**va(-1.2, 0.3), **cara(1, -1)}), (0.5, {**va(-2.0, -1), **cara(-5, 4)}), (0.75, {**va(-1.2, -0.3), **cara(1, -1)}), (1, {**va(-2.0, 1), **cara(-5, 4)})], alto=2.3, apoyo=0.70, punta=8)
    f.marcha("prisa", 16, 1.9, paso, [(0, {**va(-2.6, 1.2, 1), **cara(-7, 5, 6)}), (0.25, {**va(-1.3, 0.3, -1), **cara(1, -1, 10)}), (0.5, {**va(-2.6, -1.2, 1), **cara(-7, 5, 6)}), (0.75, {**va(-1.3, -0.3, -1), **cara(1, -1, 10)}), (1, {**va(-2.6, 1.2, 1), **cara(-7, 5, 6)})], alto=3.0, apoyo=0.60, punta=12)
    f.marcha("gira_paso", 30, 60, paso, [(0, va(-1.4, 0.6)), (0.5, va(-1.4, -0.6)), (1, va(-1.4, 0.6))], rumbo="giro", alto=2.3)

    # El cuello sale disparado y el pico se cierra.
    f.gesto("muerde", [
        (0, {}), (0.14, {**c(-1.2, 2.2, 2), **cara(10, 10, 32, sale=-3.5)}, "frena"), (0.25, {**c(-2.0, -3.0, -3, hombros=0.2), **cara(-6, -1, 32, sale=7.5), "@pie00": (0, 0, -1.5), "@pie01": (0, 0, -1.5)}, "golpe"), (0.30, cara(-8, -3, 0, sale=6.5), "golpe"),
        (0.38, {**c(-1.6, -2.4, -2), **cara(-7, 2, 0, 9, 10, sale=4.5)}), (0.64, {**nada, **quietas})], marcas={"golpe": 0.25}, entra=0.06, ondas=0.3, mirada=0.3)
    # El pisotón: se levanta sobre las patas de atrás y cae con todo el peso.
    arriba = lambda k: {"@pie00": (-1, 12 + k, 2), "@pie01": (1, 12 - k, 2)}
    f.gesto("pisoton", [
        (0, quietas), (0.28, {**c(-3.6, 2.4, -3), **quietas, **cara(-8, -4), **rabo(10)}), (0.78, {**c(5.0, 3.2, 25), **arriba(0), **cara(14, 18, 26), **rabo(-20)}, "frena"), (0.92, {**c(5.5, 3.4, 27), **arriba(1.6)}), (1.06, {**c(5.7, 3.2, 28), **arriba(-1.6), **cara(18, 22, 32)}), (1.18, {**c(5.5, 2.8, 27), **arriba(0)}),
        (1.35, {**c(-4.4, -1.6, -4), **quietas, **cara(-10, -2, 6), **rabo(18)}, "golpe"), (1.47, {**c(-2.4, -1.0, -2), **cara(2, 4, 10), **rabo(-10)}, "frena"), (1.62, {**c(-3.0, -0.6, -2), **rabo(4)}), (2.0, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.2)
    # Mete el pico debajo de una piedra y la lanza de un cabezazo.
    f.gesto("lanza", [
        (0, {}), (0.30, {**c(-2.4, -2.0, -4), **cara(-8, -5, 22, sale=3)}), *[(0.42 + 0.14 * i, {**c(-2.6, -2.0 - 0.9 * (-1) ** i, -5), **cara(-9, -5, 26, 7 * (-1) ** i, 5 * (-1) ** i, sale=3.6)}) for i in range(4)],
        (1.02, {**c(-3.2, 2.6, -4), **cara(-9, -5, 30, sale=-1), **rabo(12)}), (1.18, {**c(-3.6, 3.0, -4), **quietas}), (1.35, {**c(-0.6, -2.8, 13, hombros=0), **cara(30, 32, 36, sale=4), **rabo(-20), "@pie00": (0, 3, -1), "@pie01": (0, 3, -1)}, "golpe"), (1.50, {**c(-0.6, -2.2, 8, hombros=0), **cara(26, 28, 22, sale=3.5)}, "frena"), (1.9, {**nada, **quietas})],
        marcas={"golpe": 1.35}, entra=0.12, ondas=0.2, mirada=0.3)

    # Dentro del caparazón: la panza en el suelo, y la cabeza, las patas y la cola, encogidas dentro de la roca. Parece una colina más.
    def metida(y=-5.7, gx=0.0, gz=0.0, x=0.0):
        sale = {**c(y, 0, gx, x, gz, hombros=0), "cuello": dict(giro=(0, 0, 0), sitio=(0, 2.0, 17.0), talla=0.58), "cabeza": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "mandibula": (0, 0, 0), "cola": dict(giro=(0, 0, 0), sitio=(0, 2, -11), talla=0.5)}
        for n in PATAS:
            sale |= {f"muslo{n}": dict(giro=(0, 0, 0), sitio=(-lado(n) * 6.5, -0.5, 5.5 if n[0] == "0" else -5.5), talla=0.5), f"pierna{n}": (0, 0, 0), f"pie{n}": (0, 0, 0)}
        return sale

    fuera = {h: dict(giro=(0, 0, 0), sitio=(0, 0, 0), talla=1) for h in HUESOS if h not in ("raiz", "tronco")}
    f.gesto("esconde", [(0, fuera), (0.10, {**c(0, 0, 2), **cara(8, 8, 18)}, "frena"), (0.32, metida(-5.9), "golpe"), (0.40, metida(-4.8, gz=3), "frena"), (0.48, metida()), *[(0.54 + 0.05 * i, metida(-5.3, gz=1.6 * (-1) ** i, x=0.5 * (-1) ** i)) for i in range(6)], (0.90, metida())],
            marcas={"golpe": 0.9}, planta=False, entra=0.08, ondas=0, mirada=0)
    f.gesto("gira", [(0, metida(-5.0, gx=2.2)), (0.1, metida(-4.9, gz=2.2)), (0.2, metida(-5.0, gx=-2.2)), (0.3, metida(-4.9, gz=-2.2)), (0.4, metida(-5.0, gx=2.2))], bucle=True, planta=False, entra=0.1, ondas=0, mirada=0)
    # Ahí metida, respira y, cada dos segundos, tiembla, da un bote y hace retumbar el suelo.
    f.gesto("escondida", [(0, metida()), (0.5, metida(-5.4)), (0.96, metida(-5.9)), *[(1.02 + 0.06 * i, metida(-5.7, gz=1.1 * (-1) ** i, x=0.4 * (-1) ** i)) for i in range(4)], (1.36, metida(3.4, gx=6), "frena"), (1.5, metida(-6.1), "golpe"), (1.62, metida(-4.5, gz=2.4), "frena"), (1.74, metida(-5.9), "golpe"), (2.0, metida())],
            marcas={"golpe": 1.5}, bucle=True, planta=False, entra=0.4, ondas=0, mirada=0)
    asoma = lambda p: {**fuera, **{h: {**fuera.get(h, {}), **v} if isinstance(v, dict) else v for h, v in p.items()}}
    f.gesto("sale", [(0, metida()), (0.16, metida(-6.0)), (0.38, asoma({**c(1.5, 0, 3), **cara(14, 12, 30, sale=3)}), "rebota"), (0.54, {**c(-1.8), **cara(-6, -3)}), (0.75, nada)], planta=False, entra=0.05, ondas=0, mirada=0.2)
    # Mareada de tanto girar: se bambolea y la cabeza da vueltas por su cuenta.
    vueltas = []
    for i in range(9):
        a = i * np.pi * 0.5
        vueltas.append((round(0.55 + 0.24 * i, 3), {**c(-2.6, 0, 3.0 * np.cos(a), 2.0 * np.sin(a), 4.0 * np.sin(a)), **cara(4 + 12 * np.cos(a), 6 * np.cos(a), 14, 20 * np.sin(a), 20 * np.sin(a)), **rabo(0, -20 * np.sin(a))}))
    f.gesto("mareo", [(0, metida()), (0.12, metida(-6.0)), (0.38, asoma({**c(-3.2), **cara(-8, -6, 16)}), "golpe"), *vueltas, (2.62, {**c(-1.6), **cara(-8, -6, 6)}), *[(2.68 + 0.06 * i, cara(-4, -4, 8, 18 * (-1) ** i, 22 * (-1) ** i)) for i in range(4)], (3.0, {**nada, **quietas})], entra=0.08, ondas=0, mirada=0)
    # Alarga el cuello y brama; el monte que lleva encima tiembla.
    f.gesto("ruge", [
        (0, {}), (0.30, {**c(-3.0, 2.0, -3), **cara(-12, -6, 0, sale=-3)}), (0.62, {**c(-1.9, -1.0, 7, hombros=0), **cara(24, 16, 40, sale=4.5), **rabo(-14)}, "frena"),
        *[(0.70 + 0.07 * i, {**c(-1.9, -1.0, 7, 0, 1.0 * (-1) ** i, hombros=0), **cara(25, 17, 40 - 6 * (i % 2), 5 * (-1) ** i, 0, sale=4.5)}) for i in range(12)], (1.60, {**c(-2.2, 0, -1), **cara(-5, -3, 10), **rabo(6)}), (1.95, nada)],
        marcas={"golpe": 0.62}, ondas=0.2, mirada=0.4)
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.4, 1.0, 1, 0, 2), **cara(4, 6, 14, 6, sale=-3.5), **rabo(-10)}, "frena"), (0.18, {**c(0, 0, -0.5, 0, -1), **cara(-2, -2, 3, -2)}), (0.38, nada)], suma=True)
    # Las patas ceden de una en una, el caparazón cae a plomo y la cabeza se queda en el suelo.
    def ceden(**cuanto):
        """@param cuanto pata -> los píxeles que se le va hacia fuera"""
        return {f"@pie{n}": (lado(n) * cuanto.get(f"p{n}", 0), 0, (-0.25 if n[0] == "0" else 0.25) * cuanto.get(f"p{n}", 0)) for n in PATAS}

    tendidas = ceden(p00=8, p01=8, p10=8, p11=8)
    f.gesto("muere", [
        (0, quietas), (0.12, {**c(0, 1.2, 4), **quietas, **cara(16, 14, 32, -8)}, "frena"), (0.46, {**c(-2.6, 0, -4, 1.8, -6, hombros=0.3), **ceden(p00=5), **cara(-2, 0, 12, 12)}), (0.72, {**c(-2.8, 0, -4, -1.4, 5, hombros=0.3), **ceden(p00=5, p01=6), **cara(4, 8, 20, -14)}),
        (1.02, {**c(-5.9, 0, 0, hombros=0.1), **tendidas, **cara(-4, 6, 8), **rabo(6)}, "golpe"), (1.14, {**c(-4.9, 0, 1, 0, 1.5, hombros=0.1), **cara(8, 12, 18)}, "frena"), (1.28, {**c(-5.8, 0, 0, hombros=0.1), **cara(0, 4, 10), **rabo(8)}, "golpe"),
        (1.62, {**c(-5.6, 0, -0.5, hombros=0.1), **cara(3, 8, 14, 6)}), (2.02, {**c(-5.8, 0, 0, hombros=0.1), **cara(-9, 4, 18, 10, 14, sale=2)}, "golpe"), (2.14, cara(-7, 5, 16, 10, 14, sale=2)), (2.5, {**c(-5.9, 0, 0, hombros=0.1), **tendidas, **cara(-9, 4, 14, 10, 15, sale=2), **rabo(9, 6)})],
        marcas={"golpe": 1.02}, entra=0.08, ondas=0, mirada=0)
    return f
