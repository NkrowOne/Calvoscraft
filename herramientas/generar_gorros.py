#!/usr/bin/env python3
"""Los gorros de la Calvomática, de caras lisas (liso.py), cada uno con su dibujo.

La cabeza del jugador ocupa de -6,4 a 6,4 en los tres ejes y es cuadrada: lo redondo debe pasar de 9,05 de radio o sus esquinas asoman. La cara mira al norte (z negativa).
Después: generar_escaparate.py, generar_bedrock.py y, si cambia el aspecto, generar_tarjetas.py y web/portada/dibujar_gorros.py.
"""
import json
import math

import numpy as np
from PIL import Image

import generar_iconos_objeto
from encuadrar import encuadrar
from escultor import RES, giro
from liso import Liso, arco, mirando, relleno, unitario

M = lambda c, b=0.3, **k: dict(c=c, brillo=b, **k)
ORO, ORO2, NEGRO = M((244, 192, 62), .6, metal=.5), M((206, 146, 36), .4, metal=.5), M((30, 32, 42), .45)
ROJO, AZUL, AMARILLO = (214, 56, 60), (52, 128, 222), (252, 208, 66)


def tono(hay, si, no):
    return np.where(hay[..., None], si, no)


def cupula(l, niveles, m, pinta=None, centro=(0, 1, 0), dentro=False):
    """Una copa de ocho lados, para que quepan las esquinas de la cabeza. @param niveles (altura, mitad del ancho, lo que se achaflana cada esquina) de abajo arriba @param pinta (lado, u, v, P) -> color"""
    def esquinas(y, a, b):
        return [np.array(p, float) for p in ((a - b, y, -a), (a, y, -a + b), (a, y, a - b), (a - b, y, a), (-a + b, y, a), (-a, y, a - b), (-a, y, -a + b), (-a + b, y, -a))]
    for p, q in zip(niveles, niveles[1:]):
        p, q = esquinas(*p), esquinas(*q)
        for i in range(8):
            j = (i + 1) % 8
            l.cuadro([p[j], p[i], q[i], q[j]][::-1 if dentro else 1], m, (lambda u, v, P, i=i: pinta(i, u, v, P)) if pinta else None, None if centro is None else lambda P: P - centro)
    y, a, b = niveles[-1]
    if not dentro:
        l.poligono((0, y, 0), (0, 1, 0), (1, 0, 0), [(p[0], p[2]) for p in esquinas(y, a, b)], (0, 0, 1), m, (lambda u, v, P: pinta(8, u, v, P)) if pinta else None, None, None if centro is None else lambda P: P - centro)


def ducha():
    """De plástico fino, con lunares y el volante fruncido por la goma."""
    l = Liso(2.5)

    k = np.arange(56) + .5  # repartidos por igual alrededor de toda la copa
    alto, vuelta = 1 - 2 * k / 56, k * math.pi * (1 + math.sqrt(5))
    puntos = np.stack((np.cos(vuelta) * np.sqrt(1 - alto ** 2), alto, np.sin(vuelta) * np.sqrt(1 - alto ** 2)), -1)

    def lunares(i, u, v, P):
        q = P - (0, 3.4, 0)
        q = q / np.linalg.norm(q, axis=-1, keepdims=True)
        return tono((q @ puntos.T).max(-1) > math.cos(.105), (226, 236, 246), (88, 158, 214))

    cupula(l, [(3.6, 7.5, 2.1), (5.0, 8.3, 2.6), (7.4, 8.2, 2.8), (9.4, 6.6, 2.6), (10.4, 4.0, 1.7)], M((124, 190, 234), .25, fino=20), lunares, (0, 4, 0))
    frunce = lambda i, u, v, P: .82 + .24 * np.abs(np.sin(u * 2.4)) - .1 * (np.abs(P[..., 1] - 3.6) < .22)
    cupula(l, [(2.0, 8.6, 2.5), (3.7, 7.4, 2.1)], M((168, 190, 212)), frunce, None)
    l.caras.pop()  # la tapa del volante queda dentro
    cupula(l, [(2.0, 8.6, 2.5), (3.7, 7.4, 2.1)], M((150, 190, 216), .1), frunce, None, True)
    return l


def pato():
    """De goma, el de la bañera."""
    l = Liso(2.5)
    goma = M(AMARILLO, .7, fino=16)

    def plumas(p):
        """El ala, marcada a cada lado, y la cola más clara."""
        x, y, z = (p[..., k] for k in range(3))
        d = np.hypot((z - .8) / 2.9, (y - .2 - .12 * z) / 1.55)
        return tono((np.abs(d - 1) < .09) & (np.abs(x) > 1.6), (222, 158, 32), tono((d < 1) & (np.abs(x) > 1.6), (255, 220, 96), AMARILLO))

    def ojos(p):
        x, y, z = (p[..., k] for k in range(3))
        u = (np.abs(x) + z) / math.sqrt(2)
        return tono((np.hypot(u + .2, y - .5) < .24) & (z < -1), (255, 255, 255), tono((np.hypot(u, y - .3) < .66) & (z < -1), (28, 26, 34), AMARILLO))

    l.bola((0, 8.7, .5), (3.7, 2.7, 4.7), goma, 5, 9, plumas, entre=(-62, 90))
    for s in (-1, 1):  # la colita, respingona
        l.cuadro([(0, 9.0, 4.9), (1.3 * s, 10.2, 3.6), (0, 11.7, 6.3)][::-s], goma)
        l.cuadro([(0, 10.9, 2.9), (1.3 * s, 10.2, 3.6), (0, 11.7, 6.3)][::s], goma)
    with l.en((0, -1, .2)):  # la cabeza, metida en el cuello
        l.bolita((0, 13.1, -2.6), 2.75, goma, ojos, 4)
        pico = M((240, 128, 36), .5)
        with l.en((0, 12.5, -5.3), giro(x=-8)):
            l.caja((0, .28, -.3), (1.35, .3, 1.5), pico, "s")
        with l.en((0, 12.3, -5.1), giro(x=14)):
            l.caja((0, -.25, 0), (1.1, .25, 1.2), M((210, 96, 26), .4), "s")
    return l


def peine():
    """Uno de carey, clavado de lado."""
    l = Liso(3)
    borde = [(-6.6, 6.0), (-6.6, 0), (-5.6, -.6)]
    for i in range(9):
        x = -4.85 + i * 1.13
        borde += [(x - .2, 5.6), (x, 5.6), (x + .12, -.4), (x + .75, -.4)]
    borde += [(5.5, 5.6), (5.7, -.6), (6.6, 0), (6.6, 6.0), *arco(0, 6.0, 6.6, 0, 180, 9, 2.5)[1:-1]]
    carey = lambda x, y, P: np.where((np.sin(x * 1.7 + np.sin(y * 1.3) * 1.5) + np.sin(y * 1.9 - x * .6) > .55)[..., None], (74, 38, 22), (156, 88, 38))
    with l.en((0, 7.0, 0), giro(z=22.5)):
        l.plancha(borde, -.55, .55, M((156, 88, 38), .7, fino=14), M((112, 62, 30), .5), carey, bisel=.3)
    return l


def gafas():
    """Gafas de sol de pasta, con los cristales ahumados."""
    l = Liso(4)
    lente = [(-.95, 1.35), (-5.9, 1.55), (-6.3, .9), (-5.9, -.9), (-5.0, -1.75), (-2.4, -1.75), (-1.3, -.9)]
    media = [(0, 1.5), (-6.9, 1.95), (-7.25, 1.5), (-7.0, .6), (-6.4, -1.3), (-5.3, -2.2), (-2.1, -2.2), (-.8, -1.1), (-.55, .1), (0, .45)]
    borde = media + [(-x, y) for x, y in media[1:-1]][::-1]

    def frente(x, y, P):
        q = np.ones((*x.shape, 3)) * (30, 32, 42)
        a = -np.abs(x)
        dentro = relleno([lente], a, y)
        q[dentro] = (np.array((34, 46, 84)) + (y[dentro][:, None] + 1.8) * np.array((6, 16, 26)))
        raya = (np.abs((x % 7.2) - 3.2 - y * .55) < .5) | (np.abs((x % 7.2) - 4.6 - y * .55) < .2)
        q[dentro & raya & (y > -1.2)] = (168, 220, 250)
        q[(np.hypot(np.abs(x) - 6.65, y - 1.3) < .3)] = (244, 192, 62)
        return q

    l.plancha(borde, -7.6, -6.9, M((255, 255, 255), .5), NEGRO, frente)
    for s in (-1, 1):
        l.caja((7.0 * s, 1.25, -2.1), (.35, .45, 4.8), NEGRO, "n")
    return l


def afro():
    """Una melena redonda de rizos, con su peine de púas."""
    l = Liso(2)
    r, c = np.array((11, 9.6, 11)), np.array((0, 5.8, 1.6))  # por delante, lo justo para que no asomen las esquinas de la frente
    az = np.random.default_rng(4)
    rizos = az.normal(size=(260, 3))
    rizos /= np.linalg.norm(rizos, axis=1, keepdims=True)

    def pelo(p):
        """Cada rizo, un caracol con su luz."""
        u = p / r
        u = u / np.linalg.norm(u, axis=-1, keepdims=True)
        k = u @ rizos.T
        i = k.argmax(-1)
        d = np.sqrt(np.clip(2 - 2 * np.take_along_axis(k, i[..., None], -1)[..., 0], 0, 9)) * 10
        h = 1.1 - .07 * d + .1 * np.sin(d * 4.2)
        return (np.array((86, 54, 36)) * np.clip(h, .5, 1.4)[..., None])

    l.bola(c, r, M((86, 54, 36), .12, fino=8), 6, 13, pelo, entre=(-64, 90))
    # El hueco de la cara, con la línea del pelo en arco.
    for q in l.caras:
        h, w = q["im"].shape[:2]
        x, y, z = (q["c"][k] + ((np.arange(w) + .5) / w - .5) * q["ancho"] * q["u"][k] + (((np.arange(h) + .5) / h - .5) * q["alto"] * q["v"][k])[:, None] for k in range(3))
        q["im"][(z < 0) & (np.abs(x) < 6.5) & (y < 3.6 - .03 * x * x), 3] = 0
    l.caras = [q for q in l.caras if q["im"][..., 3].any()]
    l.cuadro([(-6.5, 2.9, -6.2), (6.5, 2.9, -6.2), (6.5, 2.9, -7.2), (3, 3.2, -8.9), (-3, 3.2, -8.9), (-6.5, 2.9, -7.2)], M((52, 32, 22)))
    with l.en((6.6, 13, 2.4), giro(z=-34) @ giro(y=90)):
        m = M((226, 60, 66), .5)
        l.plancha([(-1.7, 0), *arco(0, 2.2, 1.7, 180, 0, 6, 1.9), (1.7, 0), (1.2, 0), (1.2, -2.6), (.8, -2.6), (.8, 0), (.2, 0), (.2, -2.6), (-.2, -2.6), (-.2, 0), (-.8, 0), (-.8, -2.6), (-1.2, -2.6), (-1.2, 0)], -.25, .25, m, m, bisel=.3, lados=range(0, 9))
    return l


def copa():
    """Chistera de seda, con la cinta azul y su hebilla."""
    l, n = Liso(2), 14
    seda = M((34, 36, 48), .75, fino=10)
    l.torno([(7.0, 6.5), (16.8, 7.1)], seda, n)
    l.tronco((0, 16.8, 0), (0, 17.6, 0), 7.1, 6.5, seda, n, "b", None, lambda u, v, P: np.where(np.hypot(u, v) > 5.9, 1.25, 1.))
    l.torno([(7.1, 6.85), (9.5, 6.95)], M((44, 112, 208), .5, pinta=None), n, pinta=lambda vuelta, h: np.where(np.abs(h - .5) > .4, .8, 1.))
    # El ala: dos caras planas y el ribete.
    for s in (-1, 1):
        l.poligono((0, 6.4 + .42 * s, 0), (0, s, 0), (1, 0, 0), arco(0, 0, 10, 180 / n, 360 + 180 / n, n + 1)[:-1], (0, 0, 1), seda)
    l.tronco((0, 5.95, 0), (0, 6.85, 0), 10, 10, M((60, 64, 82), .6), n, "")
    l.caja((0, 8.3, -6.95), (1.5, 1.25, .3), ORO, "s", pinta={"n": lambda u, v, P: tono((np.abs(u) < .85) & (np.abs(v) < .6), (36, 92, 176), ORO["c"])})
    return l


def helice():
    """Gorra a gajos, con visera y una hélice."""
    l = Liso(2.5)

    marino = (24, 62, 132)

    def gajos(i, u, v, P):
        """Un color por gajo, con su costura."""
        if i == 8:
            i = np.floor(np.arctan2(P[..., 0], -P[..., 2]) / math.pi * 4 + .5) % 2
            return tono(i == 1, AMARILLO, AZUL)
        return tono(P[..., 1] < 3.9, marino, np.array(AMARILLO if i % 2 == 0 else AZUL))

    cupula(l, [(3.0, 7.9, 3.0), (6.2, 7.8, 3.0), (8.3, 5.7, 2.3), (9.2, 2.6, 1.05)], M(AZUL, .35), gajos)
    visera = [(-6.9, -6.9), *arco(0, -6.9, 6.9, 180, 360, 9, 4.6)[1:-1], (6.9, -6.9)]
    with l.en((0, 3.3, 0), giro(x=7)):
        l.poligono((0, .55, 0), (0, 1, 0), (1, 0, 0), visera, (0, 0, 1), M((30, 74, 152), .5))
        l.poligono((0, 0, 0), (0, -1, 0), (1, 0, 0), visera, (0, 0, 1), M((20, 46, 98), .2))
        for (x0, z0), (x1, z1) in zip(visera, visera[1:]):
            l.cuadro([(x1, 0, z1), (x0, 0, z0), (x0, .55, z0), (x1, .55, z1)], M((24, 62, 132), .4))
    l.tronco((0, 8.5, 0), (0, 9.2, 0), 1.5, 1.1, M((24, 62, 132), .4), 8, "b")
    l.tronco((0, 9, 0), (0, 11.2, 0), .32, .32, M((168, 176, 190), .6, metal=.5), 5, "")
    pala = [(.5, -.35), (3, -1.15), (7.6, -1.35), (8.5, -.6), (8.5, .6), (7.6, 1.35), (3, 1.15), (.5, .35)]
    for s, c in ((1, ROJO), (-1, AMARILLO)):
        with l.en((0, 11.6, 0), giro(y=90 - 90 * s) @ giro(x=24)):
            for k in (1, -1):
                l.poligono((0, 0, 0), (0, k, 0), (1, 0, 0), pala, (0, 0, 1), M(c, .5), lambda u, v, P, c=c: tono(P[..., 0] > 6.9, (250, 250, 250), c))
    l.tronco((0, 11, 0), (0, 12.3, 0), 1.05, .7, M((236, 240, 246), .6), 8, "ab")
    return l


def corona():
    """De oro repujado: un aro ancho, ocho lados con su punta y las piedras engastadas."""
    l = Liso(3)
    a, b = 7.9, 2.3  # la mitad del ancho y lo que se achaflana cada esquina
    esquinas = [(a - b, -a), (a, -a + b), (a, a - b), (a - b, a), (-a + b, a), (-a, a - b), (-a, -a + b), (-a + b, -a)]
    for i, (p, q) in enumerate(zip(esquinas, [*esquinas[1:], esquinas[0]])):
        ancho, medio, chaflan = math.dist(p, q), np.array(((p[0] + q[0]) / 2, 0, (p[1] + q[1]) / 2)), i % 2 == 0
        n = unitario(medio)
        u = unitario((q[0] - p[0], 0, q[1] - p[1]))
        if chaflan:
            puntas = [(0, 8.2, .42)]
        else:
            puntas = [(0, 10.6, .55)] + [(s * ancho * .31, 7.6, .34) for s in (-1, 1)]

        def dentro(x, y, puntas=puntas, ancho=ancho):
            """El perfil: lo que queda por debajo de las puntas, cada una con su bola."""
            h = np.full(x.shape, 5.0)
            bolas = np.zeros(x.shape, bool)
            for c, alto, r in puntas:
                h = np.maximum(h, alto - np.abs(x - c) * (alto - 4.9) / (ancho * (.2 if len(puntas) > 1 else .5)))
                bolas |= np.hypot(x - c, y - alto) < r + .25
            return (y < h) | bolas

        def oro(x, y, P, puntas=puntas):
            q = np.ones((*x.shape, 3)) * ORO["c"]
            for c, alto, r in puntas:
                q[np.hypot(x - c, y - alto) < r + .25] = (255, 226, 130)
            q[~dentro(x, y - .0) | ~dentro(x, y + .35) & (y > 5)] = (255, 222, 122)
            return q

        y0, y1 = 4.2, max(p[1] for p in puntas) + .8
        for s in (1, -1):
            w, v = mirando(n * s)
            g = 1 if w @ u > 0 else -1
            l.cara(medio + n * .1 * s + (0, (y0 + y1) / 2, 0), w, v, ancho + .1, y1 - y0, ORO if s > 0 else ORO2,
                   lambda e, f, P, g=g, y=(y0 + y1) / 2: oro(e * g, y - f, P), None, lambda e, f, g=g, y=(y0 + y1) / 2: dentro(e * g, y - f))
        # El aro, con su cordón.
        banda = lambda e, f, P: np.where(np.abs(np.abs(f) - .95) < .22, 1.3, np.where(np.abs(f) > 1.17, .8, .92 + .12 * (np.sin(e * 5) > .3) * (np.abs(f) < .5)))
        w, v = mirando(n)
        l.cara(medio + n * .55 + (0, 5.1, 0), w, v, ancho + .45, 2.7, ORO, banda)
        l.cara(medio + n * .25 + (0, 6.45, 0), *mirando((0, 1, 0), -n), ancho + .45, .62, ORO)
        l.cara(medio + n * .25 + (0, 3.75, 0), *mirando((0, -1, 0), -n), ancho + .45, .62, ORO2)
        # Las piedras: una grande delante y otra en cada lado.
        if not chaflan:
            c, r = ((58, 132, 240), 1.35) if n[2] < -.9 else ((224, 44, 66), 1.0)
            with l.en(medio + n * .55 + (0, 5.1, 0), np.stack((w, -v, n), 1)):
                l.tronco((0, 0, 0), (0, 0, .7), r, r * .62, M(c, .9, fino=10), 6, "b", lambda vuelta, h: .8 + .35 * (np.floor(vuelta * 6) % 2), suave=False)
    return l


def halo():
    """Un aro de luz."""
    l = Liso(2)
    l.aro((0, 12, 0), 7.6, .95, dict(c=(255, 232, 140), luz=True), None, 16, 5)
    return l


#: nombre: (escultura, la altura a la que queda su centro). La altura coloca el gorro en la mano, en el suelo y en la vitrina.
GORROS = {"ducha": (ducha, 6.4), "pato": (pato, 11.4), "peine": (peine, 10.6), "gafas": (gafas, 0), "afro": (afro, 6.5), "copa": (copa, 11.9), "helice": (helice, 7.6), "corona": (corona, 8.8), "halo": (halo, 12)}
#: Cómo se ve cada uno en el inventario: de tres cuartos, y de frente los que solo así se reconocen en pequeño.
VISTA = {"ducha": (18, 200, 0), "pato": (18, 215, 0), "peine": (4, 180, 22.5), "gafas": (4, 190, 0), "afro": (10, 190, 0), "copa": (14, 190, 0), "helice": (24, 205, 0), "corona": (14, 190, 0), "halo": (38, 205, 0)}


def retrato(nombre, giro_y=28, alto=20, t=12, en_cabeza=False):
    """El gorro suelto, sin fondo, para las tarjetas y la web. @param en_cabeza sin recortar: 32 x 32 unidades con la cabeza (de -6,4 a 6,4) en el centro y abajo"""
    l = GORROS[nombre][0]()
    im = l.foto(giro_y, alto, t).convert("RGBA")
    im.putalpha(Image.fromarray((np.abs(np.asarray(im.convert("RGB"), int) - (138, 178, 232)).sum(-1) > 6).astype(np.uint8) * 255))
    if not en_cabeza:
        return im.crop(im.getbbox())
    x, y = im.width // 2 - 16 * t, round(im.height / 2 - (21 - np.mean([q["c"][1] for q in l.caras])) * t)
    return im.crop((x, y, x + 32 * t, y + 32 * t))


def main():
    for nombre, (f, medio) in GORROS.items():
        print(nombre, *f().escribir(f"gorro_{nombre}"))
        ruta = RES / f"models/item/gorro_{nombre}.json"
        modelo = json.loads(ruta.read_text()) | {"gui_light": "front"}
        modelo["display"] = {
            "gui": encuadrar(modelo, VISTA[nombre]),
            "ground": {"translation": [0, round(3 - medio * 0.35, 2), 0], "scale": [0.4] * 3},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, round(-medio * 0.8, 2), 0], "scale": [0.8] * 3},
            "firstperson_righthand": {"rotation": [0, 200, 0], "translation": [0, round(2 - medio * 0.4, 2), 0], "scale": [0.4] * 3},
            "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 2.5, round(-medio * 0.3, 2)], "scale": [0.375] * 3},
        }
        ruta.write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
    generar_iconos_objeto.main()


if __name__ == "__main__":
    main()
