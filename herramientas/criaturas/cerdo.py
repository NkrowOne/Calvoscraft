"""Los seis cerdos de carreras del Casino: el cerdo de Minecraft con la piel, el paño y el gorro de cada uno, que dibuja cerdos.py, partido por donde se mueve."""
import math

import numpy as np
from PIL import Image

import cerdos
from cerdos import CARA, GORROS, MORRO
from criaturas.cajas import V, Cajas, Patas
from criaturas.criatura import montar

TORREZNO, SALCHICHON, PANCETA, LOMO, SECRETO, BUTIFARRA = range(6)
#: Las patas y dónde cuelgan: las manos, las de delante.
PATAS = {"mano0": (3, 6, -5), "mano1": (-3, 6, -5), "pie0": (3, 6, 7), "pie1": (-3, 6, 7)}
HUESOS = {"raiz": (None, (0, 0, 0)), "cuerpo": ("raiz", (0, 10, 1)), "cabeza": ("cuerpo", (0, 12, -6)), **{h: ("cuerpo", eje) for h, eje in PATAS.items()}}
#: El barro va en sus propias piezas, para enseñarlo o no.
SUCIAS = ("cuerpo", "cabeza", *PATAS)
HUESOS |= {f"barro_{h}": (h, HUESOS[h][1]) for h in SUCIAS}
#: Lo que sobresalen la piel, las patas y el barro de las cajas del cerdo. Las patas, algo menos, para que no asomen por el costado al recogerse.
PIEL, PATA, BARRO = 0.5, 0.25, 0.06
#: Lo que va suelto en la cabeza de cada uno. cajas: cuáles de GORROS; eje: por dónde se sujeta, visto de frente, desde la barbilla y el centro de la cabeza; vuela: los grados que gira cuando el cuerpo cae de golpe; alza: lo que se levanta; viento: los grados hacia atrás por cada bloque por segundo.
SUELTO = (
    dict(cajas=(5, 6), eje=(0, 6.3, 4.9), vuela=(-20, 0), alza=0, viento=-5),  # los cabos de la cinta
    dict(cajas=(1, 2, 3, 4), eje=(0, 6.2, 0.5), vuela=(-15, 0), alza=0, viento=-4),  # las orejeras
    dict(cajas=range(7), eje=(0, 8.1, 0), vuela=(3, 0), alza=0.9, viento=0.7),  # la pamela
    dict(cajas=range(7), eje=(0, 6.6, -4.8), vuela=(-4, 0), alza=0, viento=-0.6),  # la gorra, que se levanta por la visera
    dict(cajas=range(5), eje=(0, 7.5, 0), vuela=(4, 0), alza=0.8, viento=0.7),  # el sombrero
    dict(cajas=(3, 4, 5), eje=(3.4, 11.4, -0.5), vuela=(-4, -24), alza=0, viento=-4),  # la punta de la barretina
)


def huesos(cual=0):
    """nombre -> (padre, dónde está la articulación en la figura entera)"""
    x, y, z = SUELTO[cual]["eje"]
    return HUESOS | {"gorro": ("cabeza", (-x, 8 + y, z - 10))}


def _trozos(im):
    """lado -> dibujo de cada caja, recortado de una imagen con el reparto de la del cerdo de Minecraft."""
    k = im.width / 64
    q = lambda x, y, w, h: im.crop(tuple(round(v * k) for v in (x, y, x + w, y + h)))
    R = Image.Transpose
    cuerpo = dict(north=q(36, 8, 10, 8), south=q(46, 8, 10, 8), up=q(54, 16, 10, 16), down=q(36, 16, 10, 16), east=q(28, 16, 8, 16).transpose(R.ROTATE_270), west=q(46, 16, 8, 16).transpose(R.ROTATE_90))
    cabeza = dict(north=q(*CARA["frente"]), south=q(*CARA["nuca"]), east=q(*CARA["derecha"]), west=q(*CARA["izquierda"]), up=q(*CARA["coronilla"]).transpose(R.ROTATE_180), down=q(*CARA["papada"]))
    morro = {l: q(*MORRO[c]) for l, c in dict(north="frente", east="derecha", west="izquierda", up="arriba", down="abajo").items()}
    pata = dict(east=q(0, 20, 4, 6), north=q(4, 20, 4, 6), west=q(8, 20, 4, 6), south=q(12, 20, 4, 6), up=q(4, 20, 4, 4), down=q(8, 16, 4, 4))
    return cuerpo, cabeza, morro, pata


def _dentro(im):
    """Lo alto de la pata, que va por dentro del cuerpo y solo asoma al estirarse: el color de sus primeras filas."""
    return im.crop((0, 0, im.width, im.height // 3)).transpose(Image.Transpose.FLIP_TOP_BOTTOM)


def _vestir(m, im, sobra=0.0, prefijo=""):
    """Las piezas del cerdo con ese dibujo: la piel o, por encima, el barro."""
    cuerpo, cabeza, morro, pata = _trozos(im)
    m.pieza(prefijo + "cuerpo", HUESOS["cuerpo"][1]).caja((-5, 6, -8), (5, 14, 8), cuerpo, engorda=PIEL + sobra)
    m.pieza(prefijo + "cabeza", HUESOS["cabeza"][1]).caja((-4, 8, -14), (4, 16, -6), cabeza, engorda=PIEL + sobra)
    m.caja((-2, 9, -15), (2, 12, -14), morro, engorda=PIEL + sobra)
    for hueso, (x, y, z) in PATAS.items():
        if hueso != "mano0":
            m.repite(prefijo + hueso, f"{prefijo}mano0", (x, y, z))
            continue
        g = PATA + sobra
        m.pieza(prefijo + hueso, (x, y, z)).caja((x - 2 - g, 0, z - 2 - g), (x + 2 + g, 6, z + 2 + g), pata)
        if not prefijo:
            m.caja((x - 1.6, 6, z - 2), (x + 1.6, 7.3, z + 0.4), {l: _dentro(pata[l]) for l in ("north", "south", "east", "west")})


def esculpir(cual=0):
    m = Cajas()
    _vestir(m, cerdos.piel(cual))
    suelto = [GORROS[cual][i] for i in SUELTO[cual]["cajas"]]
    fijo = [c for i, c in enumerate(GORROS[cual]) if i not in SUELTO[cual]["cajas"]]
    for hueso, cajas in (("cabeza", fijo), ("gorro", suelto)):
        m.sigue("cabeza") if hueso == "cabeza" else m.pieza(hueso, huesos(cual)[hueso][1])
        elementos, im = cerdos.modelo(cajas) if cajas else ((), None)
        for e in elementos:
            a, b = (np.array(e[q], float) - 8 + (0, 8, -10) for q in ("from", "to"))
            g = e.get("rotation")
            m.caja(a, b, {l: im.crop(tuple(round(v * im.width / 16) for v in c["uv"])) for l, c in e["faces"].items()}, g and tuple(g["angle"] if eje == g["axis"] else 0 for eje in "xyz"))
    _vestir(m, cerdos.barro(), BARRO, "barro_")
    return m


# --- Cómo se mueven --------------------------------------------------------------------------------------------------------------------------------
#: El aire de cada uno. bota: lo que sube y baja; mece: lo que menea la grupa; testa: lo alta que lleva la cabeza, en grados; tarda: lo que dura su rato de reposo; paso: lo larga que es su zancada.
AIRE = (dict(bota=1.0, mece=0.8, testa=-5, tarda=6.0, paso=1.0), dict(bota=0.8, mece=1.1, testa=2, tarda=6.8, paso=0.88), dict(bota=1.1, mece=1.9, testa=5, tarda=7.2, paso=0.94), dict(bota=0.9, mece=1.3, testa=-2, tarda=7.6, paso=1.0), dict(bota=0.7, mece=0.6, testa=-3, tarda=6.4, paso=1.1), dict(bota=1.2, mece=1.4, testa=4, tarda=5.6, paso=0.96))
CUERPO = np.array(HUESOS["cuerpo"][1], float)
LARGO, SUELA = 6, 2 + PATA


def figura(molde, cual=0):
    f = montar(f"cerdo{cual + 1}", 1.0, 0.95, 1.2, huesos(cual), molde)
    aire, suelto = AIRE[cual], SUELTO[cual]
    patas = Patas(f, "cuerpo", {h: (LARGO, SUELA, SUELA) for h in PATAS})
    f.mira("cabeza", 0.8, 20, 44)
    # En la curva se tumban hacia dentro; lo que va suelto en la cabeza lo mueven el viento y los saltos.
    f.muelle("cuerpo", "gz", 90, 13, giro=3.6, tope=11).muelle("cabeza", "gy", 120, 14, giro=5, tope=20)
    f.muelle("gorro", "gx", 130, 8, frente=suelto["viento"], sube=-0.3 * suelto["vuela"][0], tope=28)
    if suelto["vuela"][1]:
        f.muelle("gorro", "gz", 110, 7, sube=-0.3 * suelto["vuela"][1], tope=28)
    f.onda("cabeza", "gx", 0.9, 0.55, 0.2, "quieto")
    # El barro, encogido del todo mientras no haya pasado por el charco: así no se dibuja.
    f.valor("limpio", [(0, {f"barro_{h}": dict(talla=1) for h in SUCIAS}), (1, {f"barro_{h}": dict(talla=0.01) for h in SUCIAS}, "lineal")])

    def c(y=0.0, z=0.0, gx=0.0, x=0.0, gy=0.0, gz=0.0, cadera=None, hombro=None):
        """El cuerpo. @param cadera, hombro lo que sube esa articulación desde donde está de pie, en vez de `y`; con las dos, también sale de ahí lo que se inclina"""
        if cadera is not None and hombro is not None:
            gx = math.degrees(math.asin((hombro - cadera) / 12))
        if cadera is not None or hombro is not None:
            d = np.array(PATAS["pie0" if hombro is None else "mano0"]) - CUERPO
            q = math.radians(gx)
            y = (cadera if hombro is None else hombro) + d[1] - (d[1] * math.cos(q) - d[2] * math.sin(q))
        return {"cuerpo": dict(sitio=(x, max(y, -5.0), z), giro=(gx, gy, gz))}

    def pies(**p):
        """Dónde van los pies, desde donde pisan de pie: m0, m1, p0, p1; m y p, los dos de delante y los dos de detrás."""
        return {("@mano" if h[0] == "m" else "@pie") + k: v for h, v in p.items() for k in h[1:] or "01"}

    def vuelan(**p):
        """Las patas que van por el aire, con el cuerpo: los grados que se adelanta cada una, los píxeles que se encoge y los grados que se abre."""
        return {h: V(*v) for h, v in pies(**p).items()}

    def gorro(cae=0.0, ladea=0.0):
        """Lo suelto de la cabeza. @param cae de -1 a 1: 1, aplastado porque el cuerpo sube de golpe; -1, por el aire, porque cae"""
        gx, gz = suelto["vuela"]
        k = -cae if cae < 0 else -0.25 * cae  # hacia abajo tropieza con la cabeza
        return {"gorro": dict(sitio=(0, suelto["alza"] * max(0.0, -cae), 0), giro=(gx * k, 0, gz * k + ladea))}

    cabeza = lambda gx, gy=0.0, gz=0.0: {"cabeza": (gx, gy, gz)}
    posa = pies(m=(0, 0, 0), p=(0, 0, 0))
    gesto = lambda nombre, claves, **mas: f.gesto(nombre, patas.claves(claves, mas.get("bucle", False)), **mas)
    B, G, T = aire["bota"], aire["mece"], aire["testa"]
    bota = lambda y: y * (B if y > 0 else max(B, 1.0))

    def marcha(nombre, zancada, velocidad, cae, claves, alto, apoyo, vuelo=None, **mas):
        f.marcha(nombre, zancada, velocidad, claves=patas.pasos(claves, zancada, apoyo, alto, cae, vuelo), **mas)

    # --- Las marchas ---------------------------------------------------------------------------------------------------------------------
    # De pie: respira, husmea, sacude la cabeza, mira a un lado y cambia el peso de pata.
    huele = lambda t0, gy: [(t0 + 0.018 * i, cabeza(-7 + (2.6 if i % 2 else -2.6), gy, 2)) for i in range(7)]
    f.marcha("reposo", aire["tarda"], rumbo="quieto", claves=patas.claves([
        (0, {**c(-0.1), **cabeza(T), **gorro(), **posa}), (0.10, {**c(0.2, gx=0.8), **cabeza(T + 2, 3)}), (0.20, {**c(-0.2, x=0.5, gz=-1.4), **cabeza(T - 3, 9, 1)}),
        (0.27, {**cabeza(-7, 14, 2), **gorro()}), *huele(0.285, 15), (0.43, {**c(0.1, x=0.65, gz=-1.8), **cabeza(T + 5, 12, 3), **gorro(-0.3)}),
        *[(0.455 + 0.014 * i, {**cabeza(T + 1, 11 * (-1) ** i * (1 - 0.14 * i), -9 * (-1) ** i * (1 - 0.14 * i)), **gorro(-0.25, 9 * (-1) ** i * (1 - 0.14 * i))}) for i in range(5)], (0.54, {**gorro(), **c(-0.15, x=0.3), **cabeza(T + 2, 2, -2)}),
        (0.60, {**c(0.0, x=-0.65 * G, gz=2.0, gy=2.3 * G), **cabeza(T, -9, -3)}), (0.66, pies(p0=(0, 0, 0))), (0.69, pies(p0=(0.15, 1.3, -0.5))), (0.72, pies(p0=(0, 0, 0))),
        (0.76, {**c(-0.3, x=-0.75 * G, gz=2.2, gy=1.8 * G), **cabeza(T - 2, -16, -2)}), (0.86, {**c(0.2, x=-0.3, gz=1), **cabeza(T + 4, -10)}), (1, {**c(-0.1), **cabeza(T)})], True, 1 / 240))
    # Al paso, pata a pata y meneando la grupa; al trote, en diagonal y a saltitos.
    p = lambda s, y, t: {**c(bota(y), x=0.37 * s * G, gz=-1.8 * s, gy=2.6 * s * G), **cabeza(T + t, -2.6 * s * G, 1.5 * s)}
    marcha("paso", 10.6 * aire["paso"], 1.1, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [
        (0, {**p(0.3, -0.6, -3), **gorro()}), (0.20, p(1, -0.1, 2)), (0.38, p(0.5, -0.6, -3)), (0.5, p(-0.3, -0.6, -3)), (0.70, p(-1, -0.1, 2)), (0.88, p(-0.5, -0.6, -3)), (1, {**p(0.3, -0.6, -3), **gorro()})], alto=1.7, apoyo=0.56, retraso={"cabeza": 0.03})
    q = lambda s, y, gx, t, o: {**c(bota(y), gx=gx, gz=-1.4 * s, gy=2.2 * s * G), **cabeza(T + t, -2.2 * s * G), **gorro(o)}
    marcha("trote", 15.4 * aire["paso"], 1.8, {"pie0": 0.0, "mano1": 0.02, "pie1": 0.5, "mano0": 0.52}, [
        (0, q(0.5, -0.5, 1, 1, -0.3)), (0.14, q(1, -1.1, 0, -4, 0.7)), (0.32, q(0.6, -0.3, -1, 0, 0.6)), (0.42, q(0, 0.7, 0, 4, -0.5)), (0.5, q(-0.5, -0.5, 1, 1, -0.3)), (0.64, q(-1, -1.1, 0, -4, 0.7)), (0.82, q(-0.6, -0.3, -1, 0, 0.6)), (0.92, q(0, 0.7, 0, 4, -0.5)), (1, q(0.5, -0.5, 1, 1, -0.3))],
        alto=2.1, apoyo=0.36, retraso={"cabeza": 0.02, "gorro": 0.03})
    # Al galope: empujan los pies, vuela estirado, caen las manos y vuela recogido, con la grupa por encima. Va en dos zancadas, la corta para el barro y la curva y la larga para la recta: pisan igual y se mezclan bien.
    for nombre, zancada, velocidad, apoyo, alto, k in (("galopito", 16.8, 2.5, 0.29, 2.1, 0.75), ("galope", 25, 4.2, 0.24, 2.6, 1.0)):
        g = lambda y, gx, t, o, z=0.0: {**c(bota(y) * (k if y > 0 else 1), gx=gx * k, z=z * k), **cabeza(T - gx * 0.55 * k + t, -1.5, 1), **gorro(o * k)}
        # En el vuelo estirado, las manos se alargan hacia delante antes de caer y los pies se quedan atrás después de empujar.
        atras, delante = [(apoyo + 0.10, 1.5, 2.1 * k), (apoyo + 0.28, 0.4, 0)], [(0.74, 0.4, 0), (0.89, 1.7, -2.1 * k)]
        marcha(nombre, zancada * aire["paso"], velocidad, {"pie0": 0.0, "pie1": 0.09, "mano0": 0.49, "mano1": 0.58}, [
            (0, g(-0.7, -6, 2, 0.9)), (0.14, g(-1.3, 0, -5, 0.6, 0.4)), (0.30, g(-0.2, 9, -3, 0.5, -0.25)), (0.40, g(1.0, 6, 3, -0.6, -0.5)), (0.49, g(-0.3, 0, 5, -0.9, -0.35)),
            (0.64, g(-1.2, -7, -3, 0.9, 0.25)), (0.80, g(-0.1, -10, -4, 0.4, 0.15)), (0.90, g(0.9, -8, 2, -0.7)), (1, g(-0.7, -6, 2, 0.9))], alto, apoyo, {"pie0": atras, "pie1": atras, "mano0": delante, "mano1": delante}, retraso={"cabeza": 0.02, "gorro": 0.03})

    # --- Los gestos ----------------------------------------------------------------------------------------------------------------------
    # La valla. La altura la pone el juego: aquí, el impulso, el cuerpo que se estira, las patas que se recogen arriba y la caída, de manos, con su rebote.
    gesto("salta", [
        (0, {}), (0.07, {**c(-1.9, 0.6, -4), **cabeza(T + 10), **gorro(0.6), **pies(p=(0, 0, -2.2), m=(0, 0.9, 0.4))}),
        (0.12, {**c(0.4, -0.5, 16), **vuelan(m=(38, 1.2)), **cabeza(T + 4), **gorro(1), **pies(p=(0, 0, 2.2))}, "golpe"),
        (0.28, {**c(0.6, -0.8, 17), **vuelan(m0=(52, 1.0), m1=(38, 1.9), p0=(-52, 0), p1=(-42, 0.5)), **cabeza(T - 6), **gorro(0.5)}),
        (0.52, {**c(0.8, 0, 1), **vuelan(m0=(34, 2.6), m1=(18, 3.1), p0=(-30, 2.7), p1=(-14, 3.1)), **cabeza(T - 12), **gorro(-0.5)}),
        (0.74, {**c(0.4, 0.3, -13), **vuelan(m0=(40, 0.6), m1=(28, 1.4), p0=(-44, 1.6), p1=(-32, 2.3)), **cabeza(T + 9), **gorro(-1.2)}),
        (0.92, {**c(-0.3, 0.2, -16), **vuelan(p0=(-36, 1.6), p1=(-24, 2.2)), **cabeza(T + 11), **gorro(-1.4), **pies(m0=(0, 0, -2.6), m1=(0, 0.6, -2.1))}, "lineal"),
        (0.99, {**c(-2.0, -0.5, -12), **vuelan(p0=(8, 2.4), p1=(18, 2.8)), **cabeza(T - 10), **gorro(1), **pies(m0=(0, 0, 0.3), m1=(0, 0, 0.7))}, "frena"),
        (1.07, {**c(-1.7, 0.2, 1), **cabeza(T - 4), **gorro(0.3), **pies(p0=(0, 0, -2.3), p1=(0, 0, -1.9), m0=(0, 0.5, 2.0), m1=(0, 0.9, 1.6))}),
        (1.18, {**c(0.6, 0, 8), **vuelan(m0=(30, 2.2), m1=(18, 2.0)), **cabeza(T + 2), **gorro(-0.5), **pies(p0=(0, 0, 1.5), p1=(0, 0, 1.8))})],
        marcas={"despega": 0.12, "cima": 0.52, "aterriza": 0.92}, entra=0.06, ondas=0.3, mirada=0.3)
    # Se come la caída: clava el morro con la grupa por el aire, se queda despatarrado, se sacude y arriba.
    sacude = [(0.40 + 0.055 * i, {**cabeza(-4, 28 * (-1) ** i, -17 * (-1) ** i), **gorro(-0.4, 14 * (-1) ** i)}) for i in range(5)]
    plano = lambda y, gx, gz: {**c(y, gx=gx, z=-0.9, gz=gz), **vuelan(m0=(93, 0, 12), m1=(88, 0, 15), p0=(-86, 0, 15), p1=(-92, 0, 12))}
    gesto("tropieza", [
        (0, {}), (0.09, {**c(hombro=-2.9, gx=-28, z=-1.6), **vuelan(m0=(112, 0, 9), m1=(104, 0, 12), p0=(-26, 0.6), p1=(-46, 0.2)), **cabeza(31, 0, 5), **gorro(-1.3)}, "golpe"),
        (0.22, {**plano(-3.6, -3, 4), **cabeza(9, -6, -12), **gorro(1)}, "golpe"), (0.31, {**plano(-3.1, -2, -2), **cabeza(-9, 4, 6), **gorro(-0.5)}, "frena"), (0.38, {**plano(-3.5, -2, 0), **cabeza(-5), **gorro()}), *sacude, (0.54, plano(-3.7, -2, 0)),
        (0.62, {**c(0.6, 0.2, -3), **vuelan(m=(42, 1.0, 5), p=(-42, 1.0, 5))}), (0.68, {**c(-1.6, 0.3, -2), **cabeza(T + 6), **gorro(-0.8), **posa}, "golpe"),
        (0.80, {**c(0.4, -0.2, 2), **cabeza(T), **gorro(0.4)}, "frena"), (0.92, {**c(), **gorro()})], marcas={"golpe": 0.09, "sacude": 0.40, "arriba": 0.68}, entra=0.05, ondas=0.2, mirada=0)
    # En el barro: la marcha sigue por debajo, pero la grupa se le va a un lado y a otro, hunde las patas y lleva el morro bien alto.
    r = lambda s, y, gx: {**c(y, x=0.9 * s, gy=-9 * s, gz=5.5 * s, gx=gx), **cabeza(12 - gx, 7 * s, -7 * s), "pie0": (0, 0, 6 + 6 * s), "pie1": (0, 0, -6 + 6 * s), "mano0": (0, 0, 5 - 4 * s), "mano1": (0, 0, -5 - 4 * s), **gorro(-0.3, 7 * s)}
    f.gesto("barro", [(0, r(0.2, -0.5, 2)), (0.16, r(1, -1.2, 5)), (0.24, r(0.9, -0.7, -2)), (0.45, r(-0.2, -0.5, 2)), (0.61, r(-1, -1.2, 5)), (0.69, r(-0.9, -0.7, -2)), (0.90, r(0.2, -0.5, 2))],
            marcas={"chapotea": 0.16, "chapotea2": 0.61}, bucle=True, anda=1, entra=0.15, ondas=0.6, mirada=0.3)

    # Gana: dos brincos, uno a cada lado, y se pone de manos pedaleando.
    def brinco(t0, s):
        arriba = {**c(5.4 * B, gx=3, gz=11 * s, gy=9 * s), **vuelan(**{f"m{int(s < 0)}": (42, 1.6, 8), f"m{int(s > 0)}": (-16, 1.2), f"p{int(s < 0)}": (-38, 1.0, 8), f"p{int(s > 0)}": (12, 1.8)})}
        return [(t0, {**c(-2.3, gx=-2, gz=-2 * s), **cabeza(T - 8), **gorro(0.6), **posa}), (t0 + 0.07, {**c(0.3, gx=4, gz=3 * s), **cabeza(T + 8, 0, -4 * s), **gorro(1), **posa}, "golpe"),
                (t0 + 0.21, {**arriba, **cabeza(T + 12, 8 * s, -12 * s), **gorro(-0.5)}, "frena"), (t0 + 0.36, {**c(-0.1, gx=0, gz=2 * s), **cabeza(T - 4), **gorro(-1.3), **posa}, "golpe")]

    def de_manos(y, gx, gz, a, b, **mas):
        """De pie sobre las patas de detrás, pedaleando con las otras."""
        return {**c(cadera=y, gx=gx, z=1.0, gz=gz), **vuelan(m0=(a, 0.8), m1=(b, 0.8)), **pies(p=(0, 0, -1.8)), **mas}

    patalea = [(1.16 + 0.11 * i, {**de_manos(-0.5, 47 + 2 * (-1) ** i, 3.5 * (-1) ** i, 34 + 30 * (-1) ** i, 34 - 30 * (-1) ** i), **cabeza(-20, 9 * (-1) ** i, 9 * (-1) ** i), **gorro(-0.3, 6 * (-1) ** i)}) for i in range(7)]
    gesto("celebra", [
        *brinco(0.0, 1), *brinco(0.44, -1), (0.88, {**c(-2.6, 1.0, -5), **cabeza(T - 10), **gorro(0.6), **posa}), (0.98, {**de_manos(-1.0, 22, 0, 40, 28), **cabeza(-4), **gorro(1)}, "golpe"), *patalea,
        (2.00, {**de_manos(0.0, 20, 0, 20, 30), **cabeza(-2), **gorro(-1)}), (2.10, {**c(-2.4, -0.5, -7), **cabeza(T - 12), **gorro(-1.3), **posa}, "golpe"), (2.24, {**c(0.3, gx=2), **cabeza(T + 6), **gorro(0.8)}, "frena"), (2.40, {**c(-2.3, gx=-2, gz=-2), **cabeza(T - 8), **gorro(0.6)})],
        marcas={"brinca": 0.07, "brinca2": 0.51, "de_manos": 0.98, "cae": 2.10}, bucle=True, planta=True, entra=0.15, ondas=0.5, mirada=0.3)
    # Pierde: se sienta de culo con las patas por delante, baja la cabeza, suspira y mira de reojo al del podio.
    sentado = lambda y=0.0, h=0.3, abre=11: {**c(cadera=SUELA - LARGO + y, hombro=h, z=0.6), **vuelan(p=(90 - math.degrees(math.asin((h - y + LARGO - SUELA) / 12)), 0, abre)), **pies(m=(0, 0, 0.6))}
    gesto("pierde", [
        (0, {}), (0.16, {**c(0.2, gx=5, z=0.3), **cabeza(T + 8), **gorro(-0.3)}), (0.25, {**c(cadera=-0.3, hombro=0.4, z=0.5), **vuelan(p=(50, 0, 5)), **cabeza(T + 2), **pies(m=(0, 0, 0.3))}), (0.34, {**sentado(), **cabeza(6), **gorro(-1.2)}, "golpe"), (0.46, {**sentado(0.9, 0.9), **cabeza(-6), **gorro(0.8)}, "frena"), (0.60, {**sentado(), **cabeza(-16, -4, -4), **gorro()}),
        (1.02, {**sentado(0.2, 0.9), **cabeza(-4, -4, -2)}), (1.42, {**sentado(0, -0.5), **cabeza(-40, 3, 4), **gorro(0.5)}), (1.70, {**cabeza(-42, 4, 5)}), (1.92, {**cabeza(-26, 26, 9), **gorro(0)}), (2.2, {**sentado(0, -0.2), **cabeza(-28, 24, 8)})],
        marcas={"sienta": 0.34, "suspira": 1.42}, entra=0.12, ondas=1, mirada=0)
    # Mientras espera, un brinco suelto de alegría.
    gesto("brinca", [(0, {}), *brinco(0.10, 1), (0.58, {**c(0.3, gx=2), **cabeza(T + 5, 4, -3), **gorro(0.6)}, "frena"), (0.80, {**c(0), **cabeza(T), **gorro(), **posa})], marcas={"brinca": 0.17, "cae": 0.46}, planta=True, entra=0.1, ondas=0.6, mirada=0.5)
    # En el cajón: resopla, se agacha, escarba dos veces y se queda con la grupa temblando, a punto de salir.
    escarba = lambda a: [(a, {**pies(m0=(0, 2.0, -3.0)), **cabeza(-15, 5, 4)}), (a + 0.09, pies(m0=(0, 0.6, -2.4)), "golpe"), (a + 0.21, {**pies(m0=(0, 1.0, 2.8)), **cabeza(-20, -3, -3)}, "frena")]
    gesto("prepara", [
        (0, {}), (0.14, {**c(0.1, 0.4, 4), **cabeza(T + 14), **gorro(-0.5)}, "frena"), (0.30, {**c(-1.4, 1.1, -6), **cabeza(-17), **gorro(0.4), **pies(m0=(0, 1.5, -1.0))}), *escarba(0.37), *escarba(0.67),
        (1.00, {**c(-2.2, 1.8, -6), **cabeza(-9), **gorro(), **pies(m0=(0, 0, 0))}), *[(1.08 + 0.07 * i, {**c(-2.4, 1.9, -6, x=0.4 * (-1) ** i, gy=5 * (-1) ** i), **cabeza(-7, -5 * (-1) ** i), **gorro(0, 3 * (-1) ** i)}) for i in range(4)], (1.40, {**c(-2.6, 2.1, -6), **cabeza(-5), **gorro()})],
        marcas={"escarba": 0.46, "escarba2": 0.76, "listo": 1.40}, entra=0.1, ondas=0.4, mirada=0.3)
    return f
