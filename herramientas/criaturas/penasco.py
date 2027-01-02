"""El Peñasco, la tortuga gigante de la noche de caza: una colina de losas redondeadas, con musgo, setas y cristales que dan luz (redondas.py). Se mueve despacio y pesa: todo le llega un poco después, del caparazón a la punta de la cola."""
import numpy as np

from criaturas.criatura import junta, montar, quieta
from criaturas.redondas import Redonda, Redondas, cristal, estampa
from escultor import giro, marco
from generar_fieras import peana
from liso import unitario

#: Con qué nombre se guarda su trofeo de la noche de caza.
TROFEO = "tortuga"
ESCALA, ANCHO, ALTO = 1.75, 3.4, 3.4
CAMARA = dict(CENTRO=(0, 16, -3), ZOOM=6.0, MEDIDA=(520, 380))
CENTRO, ZOOM, MEDIDA = CAMARA.values()
CIAN = (96, 226, 236)
PALETA = {
    "junta": dict(c=(104, 142, 66)), "piedra": dict(c=(152, 159, 174)), "clara": dict(c=(180, 186, 198)), "oscura": dict(c=(132, 139, 156)), "musgo": dict(c=(128, 178, 74)), "piel": dict(c=(190, 156, 106)), "crema": dict(c=(238, 222, 184)),
    "poro": dict(c=(150, 120, 84)), "una": dict(c=(248, 238, 212)), "boca": dict(c=(168, 84, 74)), "seta": dict(c=(214, 66, 54)), "lunar": dict(c=(250, 240, 226)), "tallo": dict(c=(240, 230, 206)),
}
#: pata -> dónde nace y los grados a los que mira. El primer número, delante o detrás; el segundo, el lado: 0, el derecho, y 1, el izquierdo.
PATAS = {f"{k // 2}{k % 2}": (np.array((x, 0, z), float), g) for k, (x, z, g) in enumerate(((14, -13, -16), (-14, -13, 16), (14, 13, -164), (-14, 13, 164)))}
HUESOS = {
    "raiz": (None, (0, 0, 0)), "tronco": ("raiz", (0, 13, 0)), "cuello": ("tronco", (0, 12.5, -15)), "cabeza": ("cuello", (0, 15, -25.5)), "mandibula": ("cabeza", (0, 12.6, -28.5)), "cola": ("tronco", (0, 11, 20.5)),
}
for n, (p, _) in PATAS.items():
    HUESOS |= {f"{h}{n}": (de + n * (de != "tronco"), p + (0, y, 0)) for h, de, y in (("muslo", "tronco", 13.5), ("pierna", "muslo", 8.1), ("pie", "pierna", 3.5))}
REPOSOS = {f"muslo{n}": (0, g, 0) for n, (_, g) in PATAS.items()}

#: Las losas del caparazón: dónde caen sobre la cúpula (vuelta y altura, en grados), cuánto miden a lo ancho y a lo largo, y de qué color.
LOSAS = [(0, 90, 7.4, 7.2, "clara"), *((a, 50, 7.0, 6.0, c) for a, c in zip(range(30, 390, 60), ("piedra", "oscura", "clara", "piedra", "clara", "oscura"))),
         *((a, 18, 6.3, 5.4, c) for a, c in zip(range(0, 360, 36), ("oscura", "piedra", "clara", "piedra", "oscura") * 2)), *((a, -2.5, 5.6, 2.3, c) for a, c in zip(range(18, 378, 36), ("piedra", "clara", "oscura", "piedra", "clara") * 2))]


def esculpir(basta=False):
    """@param basta con menos caras y menos dibujo, para el trofeo"""
    m, fino, lados = Redondas(), 0.6 if basta else 1.0, 4 if basta else 5
    pon = lambda h, e, encima=None: m.pon(h, e, PALETA, HUESOS[h][1], encima)
    # El caparazón: una cúpula de losas redondeadas, con musgo entre ellas y en las de arriba.
    e = Redonda(((-25, 4, -26), (25, 40, 28)), 0.5, 1.5 * fino, basta)
    C, R = np.array((0, 12.5, 1.0)), np.array((18.9, 17.4, 20.5))
    e.forma(np.maximum(e.cojin(C, R, 2.5), 10.5 - e.p[..., 1]), "junta", 80, abierta=True)
    e.losa((0, 10.4, 1), (17.0, 3.2, 18.5), 2.6, "crema", None, 1, "a")
    sitios = []
    for k, (a, h, ancho, largo, color) in enumerate(LOSAS):
        a, h = np.radians(a), np.radians(h)
        d = np.array((np.sin(a) * np.cos(h), np.sin(h), np.cos(a) * np.cos(h)))
        p = C + R * d / (np.abs(d) ** 2.5).sum() ** (1 / 2.5)
        n = unitario(np.sign(d) * np.abs((p - C) / R) ** 1.5 / R)
        g = marco(n, (0, 0, -1) if k == 0 else (0, 1, 0))
        sitios.append((p, n, g))
        alto = 2.9 + 0.4 * (k % 3) if k < 17 else 2.3
        e.losa(p - n * 1.1, (ancho, alto, largo), 2.0 if k < 17 else 1.4, color, g, 1, "b")
    for k, lista in {0: ((0, 0, 6.2, 5.6), (3.8, -3.2, 3.4, 3.0)), 1: ((0, 0.6, 4.8, 4.0), (-3.6, 2.4, 2.6, 2.4)), 6: ((0.4, 0, 5.0, 4.2),), 3: ((-1, -1, 3.8, 3.4), (2.4, 1.2, 2.4, 2.6)), 10: ((0, -1.4, 3.4, 2.8),)}.items():
        p, n, g = sitios[k]
        d = None
        for u, w, a, b in lista:
            q = e.cojin(p + n * 1.5 + g[:, 0] * u + g[:, 2] * w, (a, 1.5, b), 2.5, g)
            d = q if d is None else e.unir(d, q, 1.0)
        e.forma(d, "musgo", 34)
    for k, u, w, alto, r in ((0, 3.0, -1.6, 3.6, 2.5), (1, 1.2, 1.2, 2.6, 2.1), (0, 0.2, -3.6, 2.4, 1.8))[: 2 if basta else 3]:  # setas
        p, n, g = sitios[k]
        p = p + n * 2.4 + g[:, 0] * u + g[:, 2] * w
        n = unitario(n + (0, 0.5, 0))
        e.forma(e.hueso(p, p + n * alto, 0.85, 0.75), "tallo", 12)
        f = marco(n, (0, 0, -1))
        e.forma(np.maximum(e.cojin(p + n * alto, (r, r * 0.78, r), 2.3, f), -((e.p - (p + n * (alto - 0.3)).astype(np.float32)) @ n.astype(np.float32))), "seta", 30,
                [(e.bola(p + n * alto + f[:, 0] * x * r * 0.62 + f[:, 2] * z * r * 0.62 + n * r * 0.55, r * 0.26), "lunar") for x, z in ((0.1, 0.2), (-0.9, 0.5), (0.9, 0.7), (0.3, -1))])

    def cristales(l):
        for k, lista in {2: (((0, 0), 11, 2.3, 0.1), ((3.2, 1.0), 7, 1.7, 0.5), ((-2.6, 1.8), 6, 1.5, -0.5)), 5: (((0, 0), 9.5, 2.1, -0.1), ((-2.8, 1.2), 6.5, 1.5, -0.5), ((2.4, -1.6), 5.5, 1.4, 0.5)), 8: (((0, 0), 6, 1.6, 0.2), ((2.0, 1.0), 4, 1.2, 0.6))}.items():
            p, n, g = sitios[k]
            for (u, w), largo, r, echa in lista:
                cristal(l, p + n * 1.2 + g[:, 0] * u + g[:, 2] * w, n + g[:, 0] * echa * 0.7 + np.array((0, 0.25, 0)), largo, r, CIAN, lados)

    pon("tronco", e, cristales)
    # La cola, con un canto rodado en la punta.
    e = Redonda(((-6, 2, 14), (6, 18, 34)), 0.5, 1.5 * fino, basta)
    e.forma(e.tubo([(0, 11.5, 18), (0, 9.8, 23.5), (0, 8.2, 27)], (3.6, 2.5, 1.9)), "piel", 40)
    e.losa((0, 7.9, 28.6), (3.0, 2.6, 3.0), 1.6, "piedra", giro(x=12), 1)
    pon("cola", e)
    e = Redonda(((-9, 3, -32), (9, 22, -8)), 0.5, 1.5 * fino, basta)
    e.forma(e.tubo([(0, 12.3, -13), (0, 12.8, -20), (0, 14.4, -26)], (6.4, 5.7, 5.2)), "piel", 44)
    pon("cuello", e)
    # La cabeza: cráneo, pico ganchudo y, encima, una losa con dos más que le hacen de ceño.
    e = Redonda(((-12, 4, -46), (12, 30, -18)), 0.5, 2.0 * fino, basta)
    e.losa((0, 16.9, -30.4), (7.7, 5.9, 7.4), 3.6, "piel", pasos=1 if basta else 2, bisel=False)
    pico = e.unir(e.cojin((0, 15.4, -37.0), (5.3, 3.9, 4.6), 2.6), e.cojin((0, 13.4, -40.6), (2.0, 3.4, 1.7), 2.3, giro(x=14)), 1.6)
    e.forma(np.maximum(pico, 12.2 - e.p[..., 1] - 9 * (e.p[..., 2] < -39)), "crema", 84, [(e.bola((s * 1.9, 17.1, -41.0), (0.7, 0.6, 1.2)), "poro") for s in (-1, 1)])
    e.losa((0, 21.9, -30.2), (7.0, 2.2, 6.4), 1.6, "piedra", giro(x=-5), 1)
    for s in (-1, 1):
        e.losa((s * 4.3, 20.4, -35.5), (3.9, 1.6, 2.9), 1.2, "oscura", giro(x=18, y=s * 26, z=s * 22), 1)
        e.forma(e.cojin((s * 5.9, 17.0, -35.7), (3.0, 2.7, 1.5), 2.3, marco((s * 0.72, 0, -0.69), (0, 1, 0))[:, [0, 2, 1]]), "piel", 26)
    e.forma(e.unir(e.cojin((0.5, 23.8, -28.4), (4.6, 1.4, 4.4), 2.5), e.cojin((-3.2, 23.5, -31.2), (2.3, 1.3, 2.3), 2.5), 1), "musgo", 34)

    def cara(l):
        for s in (-1, 1):
            def ojo(a, b, s=s):
                r = np.hypot(a / 2.45, b / 2.15)
                c = np.array((96, 236, 244), float) * (1.05 - 0.16 * np.clip(b / 2, 0, 1))[..., None]
                c[r > 0.86] = (34, 132, 152)
                c[(np.abs(a) / 0.72) ** 2 + (b / 1.7) ** 2 < 1] = (22, 40, 54)
                c[np.hypot(a + 0.85, b - 0.55) < 0.52] = (255, 255, 255)
                return c, r < 1
            estampa(l, (s * 7.05, 17.0, -36.8), (s * 0.72, 0.0, -0.69), (5.0, 4.4), ojo, 5, luz=True)
        cristal(l, (0.8, 24.2, -26.0), (0.1, 1, 0.4), 8, 1.9, CIAN, lados)
        cristal(l, (-2.6, 23.6, -24.6), (-0.45, 1, 0.5), 5, 1.4, CIAN, lados)

    pon("cabeza", e, cara)
    e = Redonda(((-9, 4, -44), (9, 16, -22)), 0.5, 2.0 * fino, basta)
    e.losa((0, 10.5, -31.4), (5.6, 2.0, 6.6), 1.7, "piel", None, 1)
    e.forma(e.cojin((0, 10.5, -37.2), (4.4, 1.9, 3.4), 2.6), "crema", 40, [(np.maximum(e.cojin((0, 12.3, -36.6), (3.2, 0.9, 2.6), 2.6), 11.8 - e.p[..., 1]), "boca")])
    pon("mandibula", e)
    # Una pata, que llevan las cuatro: una columna gruesa, con una losa en la rodilla y tres uñas.
    x, _, z = PATAS["00"][0]
    e = Redonda(((x - 9, 2, z - 9), (x + 9, 22, z + 9)), 0.5, 1.5 * fino, basta)
    e.losa((x, 12.6, z), (6.7, 6.2, 6.7), 4.2, "piel")
    e.losa((x, 12.7, z - 6.0), (4.5, 4.0, 1.9), 1.4, "piedra", giro(x=-4), 1, "s")
    pon("muslo00", e)
    e = Redonda(((x - 9, -1, z - 9), (x + 9, 14, z + 9)), 0.5, 1.5 * fino, basta)
    e.losa((x, 5.9, z), (5.6, 5.4, 5.6), 3.6, "piel", None, 2, "ab")
    pon("pierna00", e)
    e = Redonda(((x - 9, -2, z - 11), (x + 9, 8, z + 9)), 0.5, 1.5 * fino, basta)
    e.losa((x, 2.2, z - 0.3), (6.4, 2.2, 6.6), 1.7, "piel", None, 1, "b" * basta)
    for k in (-1, 0, 1):
        e.losa((x + k * 3.9, 1.35, z - 6.2 + 0.6 * abs(k)), (1.6, 1.3, 1.9), 1.0, "una", giro(y=-k * 14), 1, "s" + "b" * basta)
    pon("pie00", e)
    for n in ("01", "10", "11"):
        for h in ("muslo", "pierna", "pie"):
            m.repite(h + n, h + "00", PATAS[n][0] - PATAS["00"][0], HUESOS[h + n][1])
    return m


# --- Moverla --------------------------------------------------------------------------------------------------------------------
def figura(molde):
    f = montar("penasco", ESCALA, ANCHO, ALTO, HUESOS, molde, reposos=REPOSOS)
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
        (0, {}), (0.14, {**c(-1.2, 2.2, 2), **cara(10, 10, 32, sale=-2)}, "frena"), (0.25, {**c(-2.0, -3.0, -3, hombros=0.2), **cara(-6, -1, 32, sale=7.5), "@pie00": (0, 0, -1.5), "@pie01": (0, 0, -1.5)}, "golpe"), (0.30, cara(-8, -3, 0, sale=6.5), "golpe"),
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
    f.gesto("encaja", [(0, {}), (0.05, {**c(-1.4, 1.0, 1, 0, 2), **cara(4, 6, 14, 6, sale=-2), **rabo(-10)}, "frena"), (0.18, {**c(0, 0, -0.5, 0, -1), **cara(-2, -2, 3, -2)}), (0.38, nada)], suma=True)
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


def trofeo():
    """Plantada, sobre la peana de los trofeos de caza."""
    m = esculpir(True)
    return quieta(figura(m), m, escala=0.60, lugar=(0, 8.5, 3.0)).escultura(peana())
