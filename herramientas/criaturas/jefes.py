"""Lo que comparten los cuatro jefes con cuerpo de criatura de Minecraft: el Casero y la Presidenta, que son esqueletos, y el Portero y el Capitán, que son saqueadores.

Conservan el aspecto que tienen en el juego: citan sus mismos dibujos (del_juego.py), con las mismas medidas. Lo nuevo es que doblan los codos y las rodillas, apoyan los pies y abren la boca.
La mano y el pie que acaban en «a» y en «0» son los de su derecha, donde llevan el arma.
"""
import math

import numpy as np

from animador import M, _numeros, sueltos
from criaturas.bloques import LADOS
from criaturas.cajas import Cajas
from criaturas.criatura import junta, montar
from criaturas.del_juego import Hoja, Recorte, tramo
from escultor import giro
from liso import unitario

WITHER = Hoja("minecraft:entity/skeleton/wither_skeleton", "textures/entity/skeleton/wither_skeleton")
ESQUELETO = Hoja("minecraft:entity/skeleton/skeleton", "textures/entity/skeleton/skeleton")
SAQUEADOR = Hoja("minecraft:entity/illager/vindicator", "textures/entity/vindicator")
CASCO = Hoja("minecraft:entity/equipment/humanoid/gold", "textures/models/armor/gold_1")
ESPADA = Hoja("minecraft:item/iron_sword", "textures/items/iron_sword")
HACHA = Hoja("minecraft:item/iron_axe", "textures/items/iron_axe")
HACHA_DE_ORO = Hoja("minecraft:item/golden_axe", "textures/items/gold_axe")
#: Lo que encoge el juego los objetos que se llevan en la mano.
EN_LA_MANO = 0.85
#: Lo que mide el arma desde la mano hasta la punta, y de la mano al otro extremo.
PUNTA, POMO = 12 * math.sqrt(2) * EN_LA_MANO, 4 * math.sqrt(2) * EN_LA_MANO
OPUESTO = dict(north="south", south="north", east="west", west="east", up="down", down="up")


def _huesos(pierna, brazo, muneca, tronco, quijada):
    """@param pierna, brazo lo que se apartan del centro @param muneca a qué altura está @param tronco por dónde se dobla la cintura @param quijada por dónde se abre la boca"""
    l = {"cuerpo": (None, (0, 0, 0)), "cadera": ("cuerpo", (0, 12, 0)), "torso": ("cadera", tronco), "cabeza": ("torso", (0, 24, 0)), "mandibula": ("cabeza", quijada)}
    for n, s in (("a", brazo), ("b", -brazo)):
        l |= {f"brazo_{n}": ("torso", (s, 22, 0)), f"ante_{n}": (f"brazo_{n}", (s, 17, 0)), f"mano_{n}": (f"ante_{n}", (s, muneca, 0))}
    # El arma va en un hueso propio, para girarla sin torcer la mano; su dibujo está en diagonal, y el segundo lo endereza.
    l |= {"arma": ("mano_a", (brazo, muneca, 0)), "filo": ("arma", (brazo, muneca, 0))}
    for k, s in (("0", pierna), ("1", -pierna)):
        l |= {f"muslo{k}": ("cadera", (s, 12, 0)), f"cana{k}": (f"muslo{k}", (s, 6, 0)), f"pie{k}": (f"cana{k}", (s, 2, 0))}
    return l


DE_HUESO = _huesos(2, 5, 12.5, (0, 14, 2), (0, 25, 3))
DE_CARNE = _huesos(2, 6, 13, (0, 12, 0), (0, 26, 3))


# --- El cuerpo -----------------------------------------------------------------------------------------------------------------------------------
def _reves(q, lado):
    """Ese dibujo, para pintarlo en el lado contrario de una lámina y que case."""
    (_, u, v), (_, a, b) = LADOS[lado], LADOS[OPUESTO[lado]]
    return Recorte(q.hoja, q.x, q.y, q.w, q.h, bool(q.vx != (np.dot(u, a) < 0)), bool(q.vy != (np.dot(v, b) < 0)))


def doble(m, a, b, dibujos, fondo=0.02):
    """Una caja con huecos: se ve también por dentro, como las de los animales del juego."""
    m.caja(a, b, dibujos)
    for lado, q in dibujos.items():
        n = np.array(LADOS[lado][0], float)
        i = int(np.abs(n).argmax())
        p, r = np.array(a, float), np.array(b, float)
        p[i] = r[i] = (r if n[i] > 0 else p)[i] - n[i] * fondo
        m.caja(p, r, {OPUESTO[lado]: _reves(q, lado)})
    return m


def _punto(hoja, x, y):
    """Un solo punto de ese dibujo: un color liso."""
    return Recorte(hoja, x, y, 1, 1)


def _miembro(m, huesos, nombres, dibujos, ancho, cortes, tapa):
    """Un brazo o una pierna, que en el juego son de una sola pieza, partidos por donde se doblan. La de abajo entra en la de arriba, para que al doblarse no quede un hueco.
    @param nombres los huesos, de arriba abajo @param cortes a qué altura empieza y acaba cada uno @param tapa el dibujo de la punta que asoma al doblarse"""
    r, x = ancho / 2, huesos[nombres[0]][1][0]
    for i, h in enumerate(nombres):
        alto, bajo = cortes[i], cortes[i + 1]
        arriba = alto + (r if i == 1 else 0)
        abajo = bajo - (1 if i == 1 and len(nombres) == 3 else 0)
        q = tramo(dibujos, round(cortes[0] - arriba), round(cortes[0] - abajo))
        m.pieza(h, huesos[h][1]).caja((x - r, abajo, -r), (x + r, arriba, r), {"up": tapa, "down": tapa, **q}, engorda=-0.03 if i == 1 else 0)


def _cabeza(m, huesos, hoja, alto, quijada, boca):
    """@param quijada las filas que baja al abrir la boca @param boca el punto del dibujo que da su color por dentro"""
    d, dentro = hoja.caja(0, 0, 8, alto, 8), _punto(hoja, *boca)
    m.pieza("cabeza", huesos["cabeza"][1]).caja((-4, 24 + quijada, -4), (4, 24 + alto, 4), {"down": dentro, **tramo(d, 0, alto - quijada)})
    m.pieza("mandibula", huesos["mandibula"][1]).caja((-4, 24, -4), (4, 24 + quijada, 4), {"up": dentro, **tramo(d, alto - quijada, alto)})


def _arma(m, huesos, hoja):
    """Un objeto del juego, con su grosor, cogido por el mango: a cuatro puntos de la esquina de su dibujo."""
    lleno, k, o = np.pad(hoja.puntos[..., 3] > 8, 1), EN_LA_MANO, np.array(huesos["filo"][1], float)
    p = lambda x, y, z: o + ((x - 4) * k, (12 - y) * k, z * k)
    q = lambda lado, *a: Recorte(hoja, *a, bool(LADOS[lado][1] @ np.array((1, 0, 0)) < 0) and lado in ("north", "south", "up", "down"))
    m.pieza("filo", o).caja(p(0, 16, -0.5), p(16, 0, 0.5), {l: q(l, 0, 0, 16, 16) for l in ("north", "south")})
    for lado, (dx, dy) in dict(up=(0, -1), down=(0, 1), east=(1, 0), west=(-1, 0)).items():
        borde = (lleno & ~np.roll(lleno, (-dy, -dx), (0, 1)))[1:-1, 1:-1]
        for i in range(16):
            fila = borde[i] if dy else borde[:, i]
            j = 0
            while j < 16:
                n = 0
                while j + n < 16 and fila[j + n]:
                    n += 1
                if n:
                    x, y, w, h = (j, i, n, 1) if dy else (i, j, 1, n)
                    m.caja(p(x, y + h, -0.5), p(x + w, y, 0.5), {lado: q(lado, x, y, w, h)})
                j += n + 1


def esqueleto(hoja, arma, casco=None):
    m, h = Cajas(), DE_HUESO
    tronco = hoja.caja(16, 16, 8, 12, 4)
    doble(m.pieza("cadera", h["cadera"][1]), (-4, 12, -2), (4, 14, 2), tramo(tronco, 10, 12))
    doble(m.pieza("torso", h["torso"][1]), (-4, 14, -2), (4, 24, 2), tramo(tronco, 0, 10))
    _cabeza(m, h, hoja, 8, 1, (10, 14))
    for lado, otro in (("a", False), ("b", True)):
        d = hoja.caja(40, 16, 2, 12, 2, otro)
        _miembro(m, h, (f"brazo_{lado}", f"ante_{lado}"), d, 2, (24, 17, 12), d["down"])
    for lado, otro in (("0", False), ("1", True)):
        d = hoja.caja(0, 16, 2, 12, 2, otro)
        _miembro(m, h, (f"muslo{lado}", f"cana{lado}", f"pie{lado}"), d, 2, (12, 6, 2, 0), d["down"])
    _arma(m, h, arma)
    if casco:
        doble(m.pieza("casco", (0, 28, 0)), (-5, 23, -5), (5, 33, 5), casco.caja(0, 0, 8, 8, 8))
    return m


def saqueador(hoja, arma):
    m, h = Cajas(), DE_CARNE
    pernil = {k: hoja.caja(0, 22, 4, 12, 4, k == "1") for k in "01"}
    m.pieza("cadera", h["cadera"][1])
    for k, x in (("0", 2), ("1", -2)):  # lo que se ve de los pantalones cuando se inclina
        m.caja((x - 1.9, 10, -1.9), (x + 1.9, 14, 1.9), tramo(pernil[k], 0, 4))
    m.pieza("torso", h["torso"][1]).caja((-4, 12, -3), (4, 24, 3), hoja.caja(16, 20, 8, 12, 6))
    doble(m, (-4.5, 10.85, -3.5), (4.5, 24.5, 3.5), tramo(hoja.caja(0, 38, 8, 20, 6), 0, 13))  # el chaleco: trece filas con dibujo
    _cabeza(m, h, hoja, 10, 2, (11, 17))
    m.sigue("cabeza").caja((-1, 23, -6), (1, 27, -4), hoja.caja(24, 0, 2, 4, 2))
    for lado, otro in (("a", False), ("b", True)):
        d = hoja.caja(40, 46, 4, 12, 4, otro)
        _miembro(m, h, (f"brazo_{lado}", f"ante_{lado}"), d, 4, (24, 17, 12), d["north"].filas(3, 7))
    for k in "01":
        _miembro(m, h, (f"muslo{k}", f"cana{k}", f"pie{k}"), pernil[k], 4, (12, 6, 2, 0), pernil[k]["north"].filas(3, 7))
    _arma(m, h, arma)
    return m


# --- Moverlos -------------------------------------------------------------------------------------------------------------------------------------
def nace(nombre, escala, ancho, alto, molde, huesos):
    """Su figura: las piernas y los brazos se doblan solos, las rodillas hacia delante y los codos hacia atrás."""
    f = montar(nombre, escala, ancho, alto, huesos, molde, reposos={"filo": (0, 0, 45)})
    for k in "01":
        f.pata(f"pie{k}", f"muslo{k}", f"cana{k}", dobla=(0, 0, -1))
    for n in "ab":
        f.pata(f"mano_{n}", f"brazo_{n}", f"ante_{n}", dobla=(0, 0, 1), planta=False)
    return f


def c(x=0, y=0, z=0, gx=0, gy=0, gz=0):
    """La cadera: lo que se aparta y los grados que gira."""
    return {"cadera": dict(sitio=(x, y, z), giro=(gx, gy, gz))}


def hacia(punta, filo=(0, 0, -1)):
    """Cómo queda el arma. @param punta hacia dónde va su extremo @param filo hacia dónde corta"""
    y = unitario(np.array(punta, float))
    x = -np.array(filo, float)
    x = unitario(x - y * (x @ y))
    return M(*sueltos(np.stack((x, y, np.cross(x, y)), -1)))


def der(x, y, z, punta=None, filo=(0, 0, -1), codo=(0, 0, 1)):
    """La mano derecha, en ese punto de la figura, y el arma que lleva."""
    return {"@mano_a": dict(en=(x, y, z), codo=codo), **({} if punta is None else {"arma": hacia(punta, filo)})}


def izq(x, y, z, codo=(0, 0, 1)):
    """La izquierda. Su lado es el negativo."""
    return {"@mano_b": dict(en=(x, y, z), codo=codo)}


def dos(x, y, z, punta, filo=(0, 0, -1), d=-2.6, codos=((0.7, -0.5, 0.6), (-0.7, -0.5, 0.6))):
    """El arma, cogida con las dos manos. @param d a cuánto de la derecha va la izquierda, hacia la punta"""
    p = np.array((x, y, z)) + unitario(np.array(punta, float)) * d
    return {**der(x, y, z, punta, filo, codos[0]), **izq(*p, codos[1])}


def baston(x, z, px, pz, y=0.0, filo=(0, 0, -1), codo=(0.3, 0, 1)):
    """La derecha, apoyada en el arma. @param x, z dónde va la mano: la altura sale de lo que mide el arma @param px, pz, y dónde queda la punta"""
    dx, dz = px - x, pz - z
    alto = math.sqrt(max(1.0, PUNTA * PUNTA - dx * dx - dz * dz))
    return der(x, y + alto, z, (dx, -alto, dz), filo, codo)


def pies(a=None, b=None):
    """Lo que se aparta cada pie de donde pisa: una terna o (terna, grados)."""
    return {f"@pie{k}": dict(sitio=q[0], giro=q[1]) if isinstance(q[0], tuple) else dict(sitio=q, giro=(0, 0, 0)) for k, q in (("0", a), ("1", b)) if q is not None}


def habla(a, b, veces, abre=9):
    """La boca, de un momento a otro, con sílabas más y menos abiertas."""
    return [(a + (b - a) * i / (2 * veces), {"mandibula": (-(1 + (abre + abre * 0.45 * ((i * 7) % 3)) * (i % 2)), 0, 0)}) for i in range(2 * veces + 1)]


def _puesto(f, postura):
    """Dónde queda cada hueso en una postura, sin contar manos ni pies."""
    p = {h: v if isinstance(v, dict) else dict(giro=v) for h, v in postura.items() if h[0] != "@"}
    return f.poner({h: f.huesos[h]["reposo"] + np.array(v["giro"], float) for h, v in p.items() if "giro" in v and not isinstance(v["giro"], M)}, {h: np.array(v["sitio"], float) for h, v in p.items() if "sitio" in v})


def suelto(f, postura, hueso, en, grados):
    """Un hueso que se ha soltado, para que con esa postura quede en ese punto de la figura y girado así respecto a ella."""
    o, m, _ = _puesto(f, {h: v for h, v in postura.items() if h != hueso})[f.huesos[hueso]["de"]]
    return {hueso: dict(sitio=tuple(m.T @ (np.array(en, float) - o) - f.huesos[hueso]["eje"]), giro=tuple(sueltos(m.T @ giro(*grados), f.huesos[hueso].get("cerca", (0, 0, 0)))))}


# Los codos se buscan solos: en las claves basta decir hacia dónde tira cada uno.
_CODO = 90
#: El tronco y la cabeza, con la mitad del grueso de un brazo de más por cada lado.
CUERPO_DE_HUESO = [((-5, 13, -3), (5, 25, 3)), ((-5, 23, -5), (5, 33, 5))]
CUERPO_DE_CARNE = [((-6.5, 8.9, -5.5), (6.5, 26.5, 5.5)), ((-6, 22, -6), (6, 36, 6))]


def _brazos(f, claves, vuelve, **mas):
    """Por dónde pasan las manos de un gesto: mano -> [(momento, dónde queda desde el hombro, hacia dónde se pide el codo)], en los ejes del tronco."""
    visto, dobla = {}, f._dobla

    def apunta(mano, q, t, pistas, *otros):
        dobla(mano, q, t, pistas, *otros)
        if mano in ("mano_a", "mano_b"):
            locales, m, k = otros[4], otros[6], otros[8]
            r = locales[q["muslo"]][0]
            en = r @ (f.huesos[q["pierna"]]["eje"] + locales[q["pierna"]][0] @ f.huesos[mano]["eje"]) * k
            codo = pistas.get("@" + mano, {}).get("codo")
            visto.setdefault(mano, []).append((t, en, _numeros(codo, t, vuelve) if codo else q["dobla"]))

    f._dobla = apunta
    try:
        f._preparar(claves, vuelve, **mas)
    finally:
        del f._dobla
    return visto


def _camino(f, mano, visto, vuelve, cuerpo):
    """El camino del codo que menos se aparta de lo que se pide sin dar tirones ni meterse en el cuerpo: en cada momento puede estar en un círculo, y se elige el recorrido entero a la vez.
    @param cuerpo cajas que no debe tocar, en la figura en reposo. Devuelve hacia dónde va en cada momento"""
    la, lb = (np.linalg.norm(f.huesos[h]["eje"]) for h in (f.patas[mano]["pierna"], mano))
    hombro = f.poner()[f.patas[mano]["muslo"]][0]
    vueltas, n = 3 if vuelve else 1, len(visto)
    en, pide = (np.array([v[i] for v in visto], float) for i in (1, 2))
    largo = np.linalg.norm(en, axis=1, keepdims=True)
    d = en / largo
    cos = np.clip((la * la + largo * largo - lb * lb) / (2 * la * largo), -1, 1)
    u = np.cross(d, np.where(np.abs(d[:, :1]) < 0.9, (1.0, 0, 0), (0, 1.0, 0)))
    u /= np.linalg.norm(u, axis=1, keepdims=True)
    a = np.arange(_CODO) * 2 * math.pi / _CODO
    hacia_ = np.cos(a)[None, :, None] * u[:, None] + np.sin(a)[None, :, None] * np.cross(d, u)[:, None]  # momento, ángulo, xyz
    codo = (d * la * cos)[:, None] + hacia_ * (la * np.sqrt(1 - cos * cos))[:, None]
    polo = pide / np.linalg.norm(pide, axis=1, keepdims=True)
    polo = polo - d * (polo * d).sum(1, keepdims=True)  # cuanto más a lo largo del brazo, menos cuenta
    coste = np.linalg.norm(polo, axis=1, keepdims=True) - (hacia_ * polo[:, None]).sum(2)
    for parte in (codo * 0.55, codo, codo + (en[:, None] - codo) * 0.3, codo + (en[:, None] - codo) * 0.6):
        for (x0, y0, z0), (x1, y1, z1) in cuerpo:
            p = hombro + parte
            dentro = np.minimum(p - (x0, y0, z0), (x1, y1, z1) - p).min(2) - 0.6
            coste += 0.5 * np.maximum(0, dentro) ** 2
    # De atrás adelante: lo que cuesta llegar a cada sitio y desde dónde.
    total, vino = coste[0], []
    for i in range(1, vueltas * n):
        paso = total[:, None] + ((codo[(i - 1) % n][:, None] - codo[i % n][None]) ** 2).sum(2)
        vino.append(paso.argmin(0))
        total = paso.min(0) + coste[i % n]
    l = [int(total.argmin())]
    for v in reversed(vino):
        l.append(int(v[l[-1]]))
    l = l[::-1][n:2 * n] if vuelve else l[::-1]
    q = hacia_[np.arange(n), l]
    ancho = np.exp(-0.5 * (np.arange(-4, 5) / 1.6) ** 2)
    q = np.pad(q, ((4, 4), (0, 0)), mode="wrap" if vuelve else "edge")
    return np.stack([np.convolve(q[:, i], ancho / ancho.sum(), "valid") for i in range(3)], 1)


def codos(f, cuerpo):
    """Cambia en todos sus gestos y marchas lo que se pide a los codos por el camino que encuentra cada uno. Se llama cuando ya están todos.
    @param cuerpo [(esquina, esquina)] lo que no debe tocar un brazo, contando la mitad de lo que mide de grueso"""
    for q in (*f.gestos.values(), *f.marchas):
        if q.get("suma"):
            continue
        marcha, dura, mas = "zancada" in q, 1.0, {}
        if marcha:
            dura = q["zancada"] if q["rumbo"] == "quieto" else q["zancada"] / q["velocidad"] * (1 if q["rumbo"] == "giro" else f.escala / 16)
            mas = dict(pasos={p: (lambda t, g=g, dura=dura: g(t / dura)) for p, g in f._pasos(q).items()})
        else:
            mas = dict(agarra=q["agarra"], planta=q["planta"])
        claves = [(k[0] * dura, *k[1:]) for k in q["claves"]]
        sin = [(t, {h: {n: x for n, x in v.items() if n != "codo"} if isinstance(v, dict) else v for h, v in postura.items()}, *curva) for t, postura, *curva in q["claves"]]
        nuevas = []
        for mano, visto in _brazos(f, claves, marcha or q["bucle"], retraso=q["retraso"], **mas).items():
            for (t, _, _), v in zip(visto, _camino(f, mano, visto, marcha or q["bucle"], cuerpo)):
                nuevas.append((round(t / dura, 6), {"@" + mano: dict(codo=tuple(v))}, "lineal"))
        q["claves"] = sorted([*sin, *nuevas], key=lambda k: k[0])
    return f


def anda(f, nombre, zancada, velocidad, claves, alto=3.0, apoyo=0.6, punta=20, media=1.0, mete=0.0, patea=(0, 0), retraso=None):
    """Una marcha de dos piernas en la que el pie rueda: llega de talón, se apoya entero y se despide con la puntera, sin hundirla. @param media la mitad de lo que mide el pie @param mete cuánto cruza cada pie hacia el centro
    @param patea cuánto levanta el talón por detrás y cuánto se lo lleva hacia atrás"""
    fases, tobillo = {"pie0": 0.0, "pie1": 0.5}, 2.0

    def rueda(u, x):
        y = z = 0.0
        if u < apoyo:
            w = u / apoyo
            a = punta * 0.6 * max(0, 1 - w * 6) - punta * max(0, w - 0.75) * 4
        else:
            w = (u - apoyo) / (1 - apoyo)
            a = -punta * (1 - w) ** 2 + punta * 0.6 * w * w
            y, z = (math.sin(math.pi * w ** 0.75) * k for k in patea)
        q = math.radians(abs(a))
        s, k = math.sin(q), 1 - math.cos(q)
        return (x, y + media * s - tobillo * k, z + (-media * k - tobillo * s if a < 0 else media * k + tobillo * s))

    ruedan = [(t, {"@" + p: rueda((t - fase) % 1, -mete if p == "pie0" else mete) for p, fase in fases.items()}, "lineal") for t in np.linspace(0, 1, 41)]
    return f.marcha(nombre, zancada, velocidad, fases, sorted([*claves, *ruedan], key=lambda q: q[0]), alto=alto, apoyo=apoyo, punta=punta, retraso=retraso)


def gira(f, zancada, velocidad, claves, alto=2.0):
    return f.marcha("girarse", zancada, velocidad, {"pie0": 0.0, "pie1": 0.5}, claves, rumbo="giro", alto=alto)
