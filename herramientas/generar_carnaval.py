#!/usr/bin/env python3
"""Dibuja lo del Carnaval (fiestas.json): los adornos de la plaza, la máscara que se consigue al terminar su historia y la sardina con su entierro.

  python3 generar_carnaval.py [--foto CARPETA] [PIEZA...]

Después: generar_bedrock.py y generar_precios.py.
"""
import json
import sys

import numpy as np
from PIL import Image

from colocar_gorros import colocar
from escultor import Escultura, giro
from modelador import RES

MAGENTA, AMARILLO, TURQUESA, MORADO, LIMA = (214, 44, 122), (250, 196, 52), (38, 176, 178), (116, 66, 176), (134, 190, 62)
COLORES = dict(magenta=MAGENTA, amarillo=AMARILLO, turquesa=TURQUESA, morado=MORADO, lima=LIMA)
CUERDA = dict(c=(92, 70, 52))
ORO = dict(c=(232, 178, 62), brillo=0.35, metal=0.6, fino=16)
#: Lo que cuelga una cuerda de 48 puntos en el centro.
COMBA = 6


def cuelga(x):
    return 20 - COMBA * (1 - (x / 24) ** 2)


def cuerda(e):
    xs = np.linspace(-24, 24, 17)
    for a, b in zip(xs, xs[1:]):
        e.pon(e.hilo((a, cuelga(a), 0), (b, cuelga(b), 0), 0.3), "cuerda")


def guirnalda():
    """Banderines de papel, cada uno un poco vuelto hacia un lado."""
    e = Escultura(((-24, 5.8, -1.8), (24, 22, 1.8)), 0.3)
    orden, n = list(COLORES), 13
    for i in range(n):
        x = -21.6 + 43.2 * i / (n - 1)
        y = cuelga(x)
        g = giro(x=(9, -7, 4, -10, 7)[i % 5], z=np.degrees(np.arctan(2 * COMBA * x / 576)))
        q = e._local((x, y, 0), g)
        # Un triángulo: más estrecho cuanto más abajo.
        d = np.maximum(np.abs(q[..., 0]) - (1.45 + 0.42 * q[..., 1]), np.maximum(q[..., 1] - 0.1, np.abs(q[..., 2]) - 0.28))
        d = np.maximum(d, -3.5 - q[..., 1])
        e.pon(d.astype(np.float32), orden[i * 2 % 5])
        # Una franja blanca arriba, como el papel doblado sobre la cuerda.
        e.tinta(np.maximum(d, -0.75 - q[..., 1]).astype(np.float32), "papel")
    cuerda(e)
    return e, {**{k: dict(c=c, hueco=0.4) for k, c in COLORES.items()}, "papel": dict(c=(246, 240, 228), hueco=0.4), "cuerda": CUERDA}, 14


def gajos(c, centro):
    """Las varillas de un farolillo de papel: de un gajo a otro, más claro y más oscuro."""
    def f(x, y, z, _):
        a = np.arctan2(z - centro[2], x - centro[0])
        claro = np.cos(a * 8) > 0
        k = np.where(claro, 1.0, 0.8) * (1.08 - 0.02 * np.abs(y - centro[1]) ** 2)
        return np.array(c, np.float32) * k[:, None]
    return f


def farolillos():
    e, paleta = Escultura(((-24, 4, -3), (24, 22, 3)), 0.25), {"cuerda": CUERDA, "oro": ORO}
    orden = ["magenta", "amarillo", "turquesa", "morado", "lima"]
    for i, k in enumerate(orden):
        x = -18 + 9 * i
        y = cuelga(x)
        c = (x, y - 3.5, 0)
        e.pon(e.hilo((x, y, 0), (x, y - 1.6, 0), 0.25), "cuerda")
        e.pon(e.bola(c, (2.5, 2.1, 2.5)), k)
        for s in (1, -1):
            e.pon(e.disco((x, c[1] + s * 2.0, 0), 1.0, 0.3), "oro")
        e.pon(e.hueso((x, c[1] - 2.2, 0), (x, c[1] - 3.6, 0), 0.32, 0.5), "oro")
        paleta[k] = dict(c=COLORES[k], luz=True, dibujo=gajos(COLORES[k], c))
    # Entre uno y otro, un lazo de serpentina.
    for i in range(4):
        x, k = -13.5 + 9 * i, orden[(i + 2) % 5]
        y = cuelga(x)
        puntos = [(x + 0.7 * np.sin(t * 1.9), y - t * 0.8, 0.7 * np.cos(t * 1.9)) for t in np.linspace(0, 4.2, 12)]
        e.pon(e.tubo(puntos, [0.3] * 12), f"cinta{i}")
        paleta[f"cinta{i}"] = dict(c=COLORES[k], hueco=0.3)
    cuerda(e)
    return e, paleta, 13


def globos():
    """El racimo que sujeta los extremos de una cuerda que no llega a ningún árbol. El nudo queda 11 puntos por debajo del centro."""
    e = Escultura(((-9, -12, -9), (9, 14, 9)), 0.35)
    orden = [("magenta", (-4.1, 3.2, -1.6)), ("amarillo", (3.9, 2.2, -2.8)), ("turquesa", (0.6, 1.4, 4.2)), ("morado", (0.2, 8.8, 0.4))]
    for k, c in orden:
        c = np.array(c, float)
        g = giro(x=c[2] * 2.4, z=-c[0] * 2.4)
        e.pon(e.bola(c, (3.5, 4.1, 3.5), g), k, 0.1)
        bajo = c + g @ np.array((0, -4.4, 0))
        e.pon(e.hueso(bajo + g @ np.array((0, 0.5, 0)), bajo, 0.3, 0.8), k)
        e.pon(e.hilo(bajo, (0, -11, 0), 0.24), "cuerda")
    e.pon(e.bola((0, -11, 0), 0.9), "cuerda")
    return e, {**{k: dict(c=COLORES[k], brillo=0.5, fino=14) for k, _ in orden}, "cuerda": CUERDA}, 0


def mascara():
    """La que se lleva en la cabeza: blanca y dorada, con rombos de arlequín a un lado y tres plumas."""
    e = Escultura(((-10, 0, -12), (10, 30, 9)), 0.5)
    cara = e.bloque((0, 12, -0.6), (7.8, 8.0, 7.9), 1.5)
    # La barbilla, más estrecha que la frente.
    barbilla = np.abs(e.p[..., 0]) - (6.9 + 0.3 * (e.p[..., 1] - 4))
    cara = np.maximum(cara, barbilla * 0.95)
    dentro = e.bloque((0, 12, -0.4), (6.5, 7.0, 6.6), 0.2)
    cascara = np.maximum(np.maximum(cara, -dentro), e.p[..., 2] + 2.4)
    e.pon(cascara, "blanco")
    e.pon(e.hueso((0, 14.2, -8.0), (0, 10.9, -9.3), 0.8, 1.25), "blanco", 0.8)
    # Media cara de arlequín.
    lado = np.maximum(e.d, 0.25 - e.p[..., 0])
    e.tinta(lado - 0.05, "rombos")
    # El canto, ribeteado.
    e.tinta(np.maximum(cascara, -3.6 - e.p[..., 2]), "oro")
    for q in (-1, 1):
        ojo = e.bola((q * 3.1, 13.5, -8.4), (2.0, 1.15, 1.9), giro(z=q * 12))
        e.pon(e.bola((q * 3.1, 13.5, -7.9), (2.75, 1.85, 1.2), giro(z=q * 12)), "oro", 0.3)
        e.pon(e.hueso((q * 4.9, 14.5, -7.8), (q * 7.3, 16.6, -6.4), 0.7, 0.35), "oro")
        e.quita(ojo)
        e.pon(e.bola((q * 3.1, 13.5, -6.9), (2.1, 1.25, 0.8), giro(z=q * 12)), "negro")
        e.pon(e.hueso((q * 1.2, 7.9, -8.7), (q * 0.1, 8.1, -9.0), 0.5, 0.62), "labios")
        # La cinta que la sujeta por detrás.
        e.pon(e.bloque((q * 7.1, 13.4, 1.4), (0.4, 0.8, 5.4)), "cinta")
    e.pon(e.bloque((0, 13.4, 6.9), (7.1, 0.8, 0.4)), "cinta")
    e.pon(e.hueso((-0.9, 7.55, -8.8), (0.9, 7.55, -8.8), 0.5), "labios")
    # El remate de la frente, con una piedra.
    for a in np.linspace(-62, 62, 11):
        x, y = 7.0 * np.sin(np.radians(a)), 13.4 + 6.0 * np.cos(np.radians(a))
        e.pon(e.bola((x, y, -7.4 + 0.05 * abs(x) ** 1.6), 0.85), "oro", 0.4)
    e.pon(e.bola((0, 18.4, -8.4), (1.35, 1.7, 0.9)), "piedra")
    for k, (giro_z, largo, color) in enumerate(((-34, 10.5, "magenta"), (34, 10.5, "turquesa"), (0, 12.5, "amarillo"))):
        g = giro(x=-16, z=giro_z)
        base = np.array((0, 18.6, -6.9 + 0.2 * k))
        medio = base + g @ np.array((0, largo * 0.52, 0))
        e.pon(e.bola(medio, (2.15, largo * 0.5, 0.7), g), color)
        e.pon(e.hueso(base, base + g @ np.array((0, largo * 0.78, -0.75)), 0.45, 0.3), "oro")
    rombo = lambda x, y, z, g: np.where((np.floor((x + y) / 2.9) + np.floor((x - y) / 2.9))[:, None] % 2 == 0, np.array(MAGENTA, np.float32), np.array(MORADO, np.float32))
    barbas = lambda c: (lambda x, y, z, g: np.array(c, np.float32) * (0.86 + 0.14 * (np.floor(y * 1.0 + np.abs(x) * 0.7) % 2))[:, None])
    return e, {
        "blanco": dict(c=(206, 198, 184), brillo=0.18, fino=18), "rombos": dict(c=MAGENTA, brillo=0.2, dibujo=rombo), "oro": ORO, "negro": dict(c=(20, 16, 28)),
        "labios": dict(c=(186, 32, 62), brillo=0.3), "cinta": dict(c=(54, 30, 84)), "piedra": dict(c=(40, 190, 200), brillo=0.8, fino=10),
        "magenta": dict(c=MAGENTA, dibujo=barbas(MAGENTA)), "turquesa": dict(c=TURQUESA, dibujo=barbas(TURQUESA)), "amarillo": dict(c=AMARILLO, dibujo=barbas(AMARILLO)),
    }, 12


#: Dónde se parte la sardina: el centro de cada trozo. Mira a z negativa y mide 60 puntos.
TROZOS = {"cabeza": -20, "lomo": 0, "cola": 20}


def sardina(trozo):
    """De masa de pizza, con escamas marcadas a cuchillo. En tres trozos que encajan."""
    e = Escultura(((-9, 0, -32), (9, 22, 32)), 1)
    y = 10
    cuerpo = e.tubo([(0, y, -27), (0, y + 0.4, -18), (0, y + 0.6, -4), (0, y + 0.3, 10), (0, y, 20)], [3.0, 5.2, 6.4, 4.8, 2.0])
    # Aplastada por los lados.
    q = e.p.copy()
    cuerpo = np.maximum(cuerpo, np.abs(q[..., 0]) - (4.9 - 0.06 * np.maximum(q[..., 2], 0)))
    e.pon(cuerpo, "masa")
    e.tinta(np.maximum(cuerpo - 0.2, q[..., 1] - 7.2), "panza")
    e.pon(e.bola((0, y - 1.6, -28.6), (2.4, 1.1, 1.8)), "tostada", 0.5)
    for s in (1, -1):
        g = giro(x=-s * 34)
        e.pon(np.maximum(e.bola((0, y + s * 4.6, 25.4), (1.5, 2.6, 6.2), g), 19 - q[..., 2]), "tostada", 0.6)
        e.pon(e.bola((s * 4.5, y - 1.8, -11), (1.0, 1.7, 4.0), giro(x=-24, y=s * 16)), "tostada")
        e.pon(e.disco((s * 4.3, y + 2.0, -22.4), 2.1, 0.9, 0.2, giro(z=90)), "queso")
        e.pon(e.disco((s * 5.0, y + 2.0, -22.6), 1.2, 0.7, 0.2, giro(z=90)), "aceituna")
        # Las agallas.
        for z in (-17.4, -15.6):
            e.tinta(np.maximum(np.abs(np.hypot(q[..., 1] - y, q[..., 2] - z + 5) - 5.6) - 0.6, np.maximum(-s * q[..., 0], q[..., 2] * 0 + z - 1 - q[..., 2])), "tostada")
    e.pon(np.maximum(e.bola((0, y + 6.6, -2), (1.1, 3.0, 7.2)), y + 4 - q[..., 1]), "tostada")
    # Por dentro, miga: se ve donde está partida.
    e.tinta(np.maximum(cuerpo + 1.6, 1.6 - np.minimum(np.abs(q[..., 2] + 10) + 0, np.abs(q[..., 2] - 10) + 0) * -1 - 3.2), "miga")
    c = TROZOS[trozo]
    e.recorte = np.abs(q[..., 2] - c) < (10 if c == 0 else 13)
    if c:
        e.recorte &= (q[..., 2] - np.sign(c) * 10) * np.sign(c) > 0
    escamas = lambda x, yy, z, g: np.array((226, 164, 92), np.float32) * np.where(((z + 3 * (np.floor(yy / 3) % 2)) % 6 < 1.2) & (z > -13) | (np.floor(yy) % 3 == 0) & ((z + 3 * (np.floor(yy / 3) % 2)) % 6 < 3.4) & (z > -13), 0.72, 1.0)[:, None]
    return e, {
        "masa": dict(c=(226, 164, 92), brillo=0.12, dibujo=escamas), "panza": dict(c=(246, 212, 150)), "tostada": dict(c=(168, 96, 42)), "queso": dict(c=(252, 240, 206)),
        "aceituna": dict(c=(34, 30, 38), brillo=0.5), "miga": dict(c=(250, 230, 184)),
    }, (0, 10, c)


def andas():
    """Donde se lleva la sardina a hombros: paño negro, flecos dorados, cuatro velas y una corona de flores."""
    e, paleta = Escultura(((-13, 0, -24), (13, 20, 24)), 1), {}
    for s in (1, -1):
        e.pon(e.hueso((s * 8.4, 2.2, -23.2), (s * 8.4, 2.2, 23.2), 1.0), "madera")
    e.pon(e.bloque((0, 4.2, 0), (10.2, 1.6, 18.4), 0.6), "pano")
    e.pon(e.bloque((0, 2.4, 0), (10.5, 1.9, 18.7), 0.3), "pano")
    e.pon(e.bloque((0, 0.9, 0), (10.8, 0.7, 19.0), 0.2), "fleco")
    e.pon(e.bloque((0, 5.9, 0), (8.6, 0.4, 16.8), 0.2), "oro")
    e.pon(e.bloque((0, 6.2, 0), (7.8, 0.4, 16.0), 0.2), "pano")
    for x in (-8.5, 8.5):
        for z in (-16.5, 16.5):
            e.pon(e.disco((x, 6.6, z), 1.5, 0.6, 0.2), "oro")
            e.pon(e.disco((x, 9.4, z), 0.85, 2.8, 0.2), "cera")
            e.pon(e.bola((x, 13.5, z), (0.9, 1.8, 0.9)), "llama")
    # La corona, apoyada delante.
    g = giro(x=78)
    e.pon(e.aro((0, 7.4, -20.6), 5.0, 1.5, g), "hoja")
    flores = ("magenta", "amarillo", "papel", "morado")
    for i in range(12):
        a = np.pi * 2 * i / 12
        e.pon(e.bola(np.array((0, 7.4, -20.6)) + g @ np.array((5.0 * np.cos(a), -1.2, 5.0 * np.sin(a))), 1.25), flores[i % 4])
    flecos = lambda x, y, z, g: np.array((232, 178, 62), np.float32) * np.where(np.floor((x + z) * 1.0) % 2 == 0, 1.0, 0.62)[:, None]
    paleta |= {
        "madera": dict(c=(96, 62, 38), veta=True), "pano": dict(c=(44, 34, 58), brillo=0.12), "fleco": dict(c=(232, 178, 62), dibujo=flecos), "oro": ORO, "cera": dict(c=(246, 238, 214)),
        "llama": dict(c=(255, 202, 92), luz=True), "hoja": dict(c=(62, 120, 58)), "papel": dict(c=(246, 240, 228)), **{k: dict(c=COLORES[k]) for k in ("magenta", "amarillo", "morado")},
    }
    return e, paleta, 10


def hoguera():
    e = Escultura(((-16, 0, -16), (16, 20, 16)), 1)
    e.pon(e.disco((0, 0.6, 0), 13.6, 0.9, 0.3), "ceniza")
    for i in range(10):
        a = np.pi * 2 * i / 10
        e.pon(e.bola((13.4 * np.cos(a), 1.2, 13.4 * np.sin(a)), (2.4, 1.9, 2.4)), "piedra")
    for i in range(3):
        for s in (-1, 1):
            a, b = ((s * 4.6, 3.0 + i * 3.6, -11 + i), (s * 4.6, 3.0 + i * 3.6, 11 - i))
            c = ((-11 + i, 4.8 + i * 3.6, s * 4.6), (11 - i, 4.8 + i * 3.6, s * 4.6))
            for p, q in (a, b), c:
                e.pon(e.hueso(p, q, 1.5), "tronco")
                for v in (p, q):
                    e.tinta(e.bola(v, 1.7) - 0.05, "corte")
    e.pon(e.bola((0, 2.4, 0), (4.6, 2.2, 4.6)), "brasa")
    ascuas = lambda x, y, z, g: np.where((np.sin(x * 2.1 + z) + np.sin(z * 1.7 - y * 2) > 0.1)[:, None], np.array((255, 148, 44), np.float32), np.array((150, 40, 22), np.float32))
    return e, {"ceniza": dict(c=(86, 82, 84)), "piedra": dict(c=(138, 136, 142)), "tronco": dict(c=(112, 74, 44), veta=True), "corte": dict(c=(206, 162, 104)), "brasa": dict(c=(255, 120, 40), luz=True, dibujo=ascuas)}, 10


def harina():
    """Tres bloques del rastro de harina y tomate, visto desde arriba: un arrastre con las marcas de los tacones a un lado. Es un dibujo plano, a 16 puntos por bloque."""
    n, azar = 48, np.random.default_rng(7)
    z, x = np.mgrid[0:n, 0:n]
    # El arrastre serpentea y vuelve al mismo sitio en los dos extremos, para que un trozo siga a otro.
    centro = 23.5 + 2.2 * np.sin(z * 2 * np.pi / n)
    ancho = 7.5 + 1.6 * np.sin(z * 4 * np.pi / n + 1)
    lejos = np.abs(x - centro) / ancho
    ruido = azar.random((n, n))
    hay = (ruido > lejos ** 2.2) | (ruido > 0.985) & (lejos < 2.3)
    # Surcos de haberla llevado a rastras.
    surco = np.isin(np.round(x - centro).astype(int), (-4, 1, 5)) & (azar.random((n, n)) > 0.3)
    for k in range(4):  # Un pie, el otro: la punta y, detrás, el agujero del tacón.
        a, b = 6 + 12 * k, int(centro[6 + 12 * k, 0]) + (-3 if k % 2 else 3)
        hay[a:a + 4, b:b + 3], hay[a + 5:a + 7, b + 1:b + 3] = False, False
    color = np.where(surco, 206, 250) - (azar.random((n, n)) * 12).astype(int)
    px = np.dstack([color, color - 4, color - 16, np.where(hay, 255, 0)])
    # El borde tostado y las gotas de tomate la separan del cuarzo blanco de la plaza.
    borde = hay & ~(np.roll(hay, 1, 0) & np.roll(hay, -1, 0) & np.roll(hay, 1, 1) & np.roll(hay, -1, 1)) & (lejos > 0.45)
    px[borde, :3] = (206, 170, 118)
    for k in range(9):
        a, b, r = 3 + 5 * k, int(centro[3 + 5 * k, 0] + azar.choice((-9, -6, -1, 3, 7, 10))), azar.choice((1.0, 1.5, 2.3))
        gota = (z - a) ** 2 + (x - b) ** 2
        px[gota <= r * r + 0.3] = (176, 38, 26, 255)
        px[gota < (r - 0.6) ** 2] = (222, 66, 42, 255)
    px = px.clip(0, 255).astype(np.uint8)
    for d in ("textures/item", "models/item", "items"):
        (RES / d / "carnaval").mkdir(parents=True, exist_ok=True)
    Image.fromarray(px, "RGBA").save(RES / "textures/item/carnaval/harina.png", optimize=True)
    cara = dict(uv=[0, 0, 16, 16], texture="#a")
    (RES / "models/item/carnaval/harina.json").write_text(json.dumps(dict(
        textures=dict(a="calvoscraft:item/carnaval/harina", particle="calvoscraft:item/carnaval/harina"),
        elements=[{"from": [-16, 8, -16], "to": [32, 8, 32], "shade": False, "faces": dict(up=cara)}])) + "\n")
    (RES / "items/carnaval/harina.json").write_text(json.dumps(dict(model=dict(type="minecraft:model", model="calvoscraft:item/carnaval/harina"))) + "\n")
    print("harina", 1, n)


PIEZAS = {"guirnalda": guirnalda, "farolillos": farolillos, "globos": globos, "mascara": mascara, **{f"sardina_{t}": (lambda t=t: sardina(t)) for t in TROZOS}, "andas": andas, "hoguera": hoguera}


def main():
    if len(sys.argv) == 1 or "harina" in sys.argv:
        harina()
        if sys.argv[1:] == ["harina"]:
            return
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    pide = [a for a in sys.argv[1:] if a in PIEZAS]
    for nombre, f in PIEZAS.items():
        if pide and nombre not in pide:
            continue
        e, paleta, eje = f()
        e.tallar(paleta)
        # Los gorros van sueltos: generar_bedrock.py los busca por su nombre.
        ruta = "gorro_mascara2027" if nombre == "mascara" else f"carnaval/{nombre}"
        print(nombre, *e.escribir(ruta, eje if isinstance(eje, tuple) else (0, eje, 0)))
        if nombre == "mascara":
            colocar(RES / f"models/item/{ruta}.json")
        if fotos:
            e.foto(25, 10, 14).save(f"{fotos}/{nombre}.png")


if __name__ == "__main__":
    main()
