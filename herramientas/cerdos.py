#!/usr/bin/env python3
"""La carrera de cerdos del Casino, salvo los propios cerdos, que se esculpen y se animan en criaturas/cerdo.py: el color y el paño de cada calle, los retratos de los menús, el público de la grada, las banderas y la flecha.

  python3 cerdos.py hoja.png     los retratos y el público, para revisarlos

Lo que va a cajas está en puntos del modelo, visto de frente: x hacia la derecha, y hacia arriba y z hacia el fondo.
"""
import sys
from functools import lru_cache

import numpy as np
from PIL import Image, ImageDraw

from esculpir_suerte import texto

#: El color de cada calle: el de su cajón en herramientas/ciudad/casino.py.
CALLES = ((214, 52, 52), (56, 104, 224), (244, 198, 48), (112, 196, 60), (240, 130, 40), (150, 74, 206))
CREMA, NEGRO, BLANCO = (255, 246, 222), (30, 26, 32), (252, 252, 250)


def oscuro(c, cuanto=0.55):
    return tuple(round(v * cuanto) for v in c)


def mezcla(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


# --- El paño -------------------------------------------------------------------------------------------------------------------

def pano(i, w, h):
    """El paño de un cerdo: su color, un ribete y el número."""
    im = Image.new("RGBA", (w, h), CALLES[i])
    d = ImageDraw.Draw(im)
    g = max(2, round(min(w, h) * 0.05))
    d.rectangle((0, 0, w - 1, h - 1), outline=oscuro(CALLES[i]), width=g)
    d.rectangle((g, g, w - 1 - g, h - 1 - g), outline=CREMA, width=g)
    r = min(w, h) * 0.38
    d.ellipse((w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r), fill=(255, 252, 244), outline=oscuro(CALLES[i]), width=g)
    texto(d, (w / 2, h / 2), str(i + 1), r * 1.75, (34, 28, 34), grosor=800)
    return im


def espejo(*cajas):
    """Esas cajas y las mismas al otro lado."""
    return [q for c in cajas for q in (c, (-c[3], c[1], c[2], -c[0], c[4], c[5], *c[6:]))]


# --- Los retratos ----------------------------------------------------------------------------------------------------------------

@lru_cache
def _posa(i):
    """El cerdo de criaturas/cerdo.py, quieto y sin barro: la cámara que lo dibuja y sus piezas, cada una en su sitio."""
    from animador import Viva
    from camara import Camara, Modelo
    from generar_criaturas import CERDOS, figura, mallas

    v = Viva(figura(CERDOS[i]))
    v.avanza(0)
    return Camara({n: Modelo(q) for n, q in mallas(CERDOS[i]).items()}), [q for q in v.piezas() if "_barro_" not in q[0]]


def recortada(camara, piezas, **como):
    """Una foto sin fondo: la misma sobre negro y sobre blanco, y lo que cambia de una a otra es lo que se transparenta."""
    negro, blanco = (np.asarray(camara.foto(piezas, suelo=False, fondo=(q,) * 3, **como)).astype(float) for q in (0, 255))
    hay = np.clip(1 - (blanco - negro).mean(-1, keepdims=True) / 255, 0, 1)
    return Image.fromarray(np.dstack([np.clip(negro / np.maximum(hay, 1e-3), 0, 255), hay * 255]).round().astype("uint8"))


#: Lo que se gira cada uno hacia la derecha, en grados: solo la cabeza y entero. Al cuarto, que es muy ancho de pecho, hay que girarlo más para que se lea su número. La cabeza del sexto se dibuja hacia el otro lado y se le da la vuelta a la foto, porque si no su barretina esconde la punta.
VUELTA = ((26, 48), (26, 48), (26, 48), (26, 60), (26, 48), (-26, 44))


@lru_cache
def foto(i, solo_cabeza=False):
    """Grande y recortado, para reducirlo después."""
    camara, piezas = _posa(i)
    if solo_cabeza:
        piezas = [q for q in piezas if q[0].rsplit("_", 1)[1] in ("cabeza", "oreja0", "oreja1")]
        como = dict(alto=8, centro=(0, 14, -6), t=34)
    else:
        como = dict(alto=12, centro=(0, 11, 0), t=26)
    vuelta = VUELTA[i][not solo_cabeza]
    im = recortada(camara, piezas, giro_y=-vuelta, medida=(1000, 1000), luz=False, **como)
    im = im.crop(im.getbbox())
    return im if vuelta > 0 else im.transpose(Image.Transpose.FLIP_LEFT_RIGHT)


@lru_cache
def cabeza(i, lado, solo_cabeza=True):
    from generar_iconos_titulo import Criatura

    return Criatura(foto(i, solo_cabeza)).revelar(lado)


def entero(i, lado):
    return cabeza(i, lado, False)


# --- El público ------------------------------------------------------------------------------------------------------------------

def cara(filas, base, **colores):
    """La de un muñeco: ocho por ocho letras sobre su color."""
    return base, tuple(filas), dict(n=NEGRO, w=BLANCO, **colores)


OJOS = ("........", "........", ".wn..nw.", ".wn..nw.")
#: Los que animan en la grada: color de la cabeza con su cara, color de la ropa y lo que llevan de más, desde lo alto del asiento.
OVEJA, VACA, RANA, ZORRO, CONEJO, PANDA = (240, 236, 226), (120, 78, 52), (104, 172, 76), (232, 134, 52), (206, 178, 148), (246, 246, 242)
PIEL, PIEL2 = (232, 180, 142), (150, 100, 70)
PUBLICO = (
    # Un carnicero con mucho interés, una rana y una oveja.
    ((cara((*OJOS, "..mmmm..", ".mm..mm.", "........", "........"), PIEL, m=(74, 44, 30)), 0, [(-4.4, 16.6, -4.4, 4.4, 20.4, 4.4, BLANCO), (-4.7, 16.2, -4.7, 4.7, 17.4, 4.7, (226, 226, 230)), (-2.8, 0, -3, 2.8, 7.4, -2.4, BLANCO), (5.9, 15, -0.4, 6.7, 21, 0.4, (200, 206, 214)), (5, 20.4, -0.4, 7.6, 21.2, 0.4, (200, 206, 214)), *((x, 21.2, -0.4, x + 0.6, 23, 0.4, (200, 206, 214)) for x in (5, 6, 7))]),
     (cara(("........", "........", "........", "........", "nnnnnnnn", ".rrrrrr.", "........", "........"), RANA, r=(220, 90, 100)), 3, [*espejo((1.2, 16.4, -3.4, 4, 19, -0.6, RANA), (1.7, 17, -3.8, 3.5, 18.6, -3.3, BLANCO), (2.2, 17.2, -4, 3, 18.4, -3.7, NEGRO))]),
     (cara(("oooooooo", "oo....oo", "o.n..n.o", "o.n..n.o", "o..ss..o", "o......o", "oo.rr.oo", "oooooooo"), (222, 190, 170), o=OVEJA, s=(236, 150, 160), r=(190, 70, 80)), 1, [(-4.6, 15.6, -3.4, 4.6, 18.6, 4.6, OVEJA), *espejo((4, 12, -1, 5.8, 14.4, 1, (222, 190, 170)))])),
    # Una vaca, un zorro y un aficionado con gorra.
    ((cara(("..wwww..", "..wwww..", "wn.ww.nw", "wn.ww.nw", ".pppppp.", ".pnppnp.", ".pppppp.", "..pppp.."), VACA, p=(238, 176, 170)), 2, [*espejo((4, 15.6, -1, 5.4, 17, 0.6, (236, 224, 196)), (4.6, 17, -1, 5.4, 19, 0.6, (236, 224, 196)))]),
     (cara(("........", "........", ".wn..nw.", ".wn..nw.", "w......w", "ww.nn.ww", "wwwwwwww", ".wwwwww."), ZORRO), 4, [*espejo((1.6, 16.6, -1, 4.2, 20, 0.6, ZORRO), (2.2, 17, -1.2, 3.6, 18.8, -0.9, (60, 40, 40)))]),
     (cara((*OJOS, "...ss...", "........", ".rrrrrr.", "..rrrr.."), PIEL, s=(206, 146, 110), r=(140, 40, 44)), 0, [(-4.4, 14.8, -4.4, 4.4, 18, 4.4, CALLES[0]), (-3.6, 14.8, -7.6, 3.6, 15.6, -4.4, oscuro(CALLES[0], 0.75))])),
    # Un conejo, una aficionada con moño y un panda.
    ((cara(("........", "........", ".wn..nw.", ".wn..nw.", "...ss...", "...nn...", "...ww...", "...ww..."), CONEJO, s=(240, 150, 160)), 5, [*espejo((0.8, 16.8, -0.8, 2.8, 24, 0.6, CONEJO), (1.2, 17.6, -1, 2.4, 23, -0.7, (240, 180, 180)))]),
     (cara((*OJOS, "........", ".s....s.", "..rrrr..", "...rr..."), PIEL2, s=(196, 110, 90), r=(190, 40, 60)), 2, [(-4.4, 14.4, -4.3, 4.4, 17.6, 4.6, (52, 32, 28)), *espejo((3.6, 9.6, -1, 4.6, 16, 4.6, (52, 32, 28))), (-2, 17.6, -0.6, 2, 21, 3.4, (52, 32, 28))]),
     (cara(("........", "........", "nnn..nnn", "nwn..nwn", ".nn..nn.", "...nn...", "..n..n..", "........"), PANDA), 3, [*espejo((2.4, 16.2, -1.2, 5, 18.8, 1, NEGRO))])),
)


def grupo(n):
    """Tres del público, sentados uno al lado de otro, con los brazos en alto y un banderín de su cerdo."""
    cajas = []
    for k, (rostro, calle, extras) in enumerate(PUBLICO[n]):
        x, c, piel_ = 14.6 * (k - 1), CALLES[calle], rostro[0]
        suyo = [(-3.6, 0, -2.4, 3.6, 8.8, 2.6, c), (-3.6, 0, -6, 3.6, 2.8, -2.4, (52, 60, 84)), (-4, 8.8, -4, 4, 16.8, 4, rostro), *espejo((3.4, 6.4, -1.2, 5.6, 13, 1.2, c)), (3.6, 13, -1, 5.4, 15, 1, piel_), (-5.4, 13, -1, -3.6, 15, 1, piel_)]
        if not (n == 0 and k == 0):  # el carnicero ya lleva su tenedor
            suyo += [(4.2, 15, -0.3, 4.8, 24, 0.3, (240, 226, 196)), (4.8, 19.4, -0.2, 8.4, 23.8, 0.2, c), (8.4, 20.5, -0.2, 9.3, 22.7, 0.2, c)]
        cajas += [(q[0] + x, q[1], q[2], q[3] + x, *q[4:]) for q in suyo + extras]
    return cajas


def postes(entre, calles):
    """Las banderas donde dan la vuelta: una por calle. A escala 4, con el centro entre la tercera y la cuarta."""
    cajas = []
    for i, c in enumerate(CALLES[:calles]):
        x = (i - (calles - 1) / 2) * entre * 4  # vistas desde la meta, la primera queda a la izquierda
        cajas += [(x - 0.55, 0, -0.55, x + 0.55, 0.35, 0.55, c), (x - 0.16, 0, -0.16, x + 0.16, 8.2, 0.16, (250, 246, 236)), (x - 0.22, 8.2, -0.22, x + 0.22, 8.6, 0.22, (250, 204, 74)), (x + 0.16, 5.6, -0.08, x + 2.4, 8, 0.08, c), (x + 2.4, 6.1, -0.08, x + 3, 7.5, 0.08, c)]
    return cajas


def flecha():
    """La que señala el cerdo por el que ha apostado cada uno. Plana, porque siempre mira a quien la ve, y con el borde oscuro para que se distinga sobre la tierra y sobre los cerdos."""
    oro, claro, sombra, borde = (255, 200, 40), (255, 240, 160), (232, 148, 24), (64, 30, 12)
    cajas = [(-3.6, 7, -1, 3.6, 16, 1, borde), (-2.4, 7.2, -1.4, 2.4, 14.8, 1.4, oro), (-2.4, 8.4, -1.5, -1.2, 14.8, 1.5, claro), (-2.4, 13.6, -1.5, 1.2, 14.8, 1.5, claro), (1.2, 8.4, -1.5, 2.4, 13.6, 1.5, sombra)]
    for k in range(7):
        ancho, y = 8.4 - 1.2 * k, 7.2 - 1.2 * k
        cajas.append((-ancho, y, -1, ancho, y + 1.2, 1, borde))
        if 0 < k < 6:
            cajas += [(-ancho + 1.2, y, -1.4, ancho - 1.2, y + 1.2, 1.4, oro if k > 1 else claro), (ancho - 2.4, y, -1.5, ancho - 1.2, y + 1.2, 1.5, sombra)]
    return cajas


# --- Lo mismo, como modelo de Minecraft -------------------------------------------------------------------------------------------

def modelo(cajas, eje=(0, 0, 0)):
    """Los rectángulos y su imagen: un cuadro de ocho por ocho por color o por cara dibujada. @param eje el punto de las cajas que queda en el centro del modelo"""
    azar, cuadros = np.random.default_rng(11), {}

    def cuadro(c):
        if c not in cuadros:
            base = c if isinstance(c[0], int) else c[0]
            a = np.array(base) * (1 + azar.uniform(-0.045, 0.045, (8, 8, 1)))
            if base is not c:
                for f, fila in enumerate(c[1]):
                    for k, q in enumerate(fila):
                        if q != ".":
                            a[f, k] = dict(c[2])[q]
            cuadros[c] = len(cuadros), np.clip(a, 0, 255).astype("uint8")
        return cuadros[c][0]

    elementos = []
    for x0, y0, z0, x1, y1, z1, c, *g in cajas:
        a, b = (-x1, y0, z0), (-x0, y1, z1)
        dibujada = not isinstance(c[0], int)
        clave = (c[0], c[1], tuple(sorted(c[2].items()))) if dibujada else c
        w, h, d = (q - p for p, q in zip(a, b))
        caras = {}
        for lado, (u, v) in dict(north=(w, h), south=(w, h), east=(d, h), west=(d, h), up=(w, d), down=(w, d)).items():
            n = cuadro(clave if dibujada and lado == "north" else c[0] if dibujada else c)
            u, v = (8, 8) if dibujada and lado == "north" else (min(8, max(1, round(u))), min(8, max(1, round(v))))
            caras[lado] = [n, u, v]
        e = {"from": [round(p - q + 8, 3) for p, q in zip(a, eje)], "to": [round(p - q + 8, 3) for p, q in zip(b, eje)], "faces": caras}
        if g:
            e["rotation"] = {"origin": [round((p + q) / 2 - r + 8, 3) for p, q, r in zip(a, b, eje)], "axis": g[0][0], "angle": -g[0][1]}
        elementos.append(e)
    lado = 32 if len(cuadros) <= 16 else 64
    im, por = Image.new("RGBA", (lado, lado)), lado // 8
    for n, a in cuadros.values():
        im.paste(Image.fromarray(a), (n % por * 8, n // por * 8))
    m = 16 / lado
    for e in elementos:
        e["faces"] = {q: {"uv": [n % por * 8 * m, n // por * 8 * m, (n % por * 8 + u) * m, (n // por * 8 + v) * m], "texture": "#t"} for q, (n, u, v) in e["faces"].items()}
    return elementos, im


if __name__ == "__main__":
    from generar_iconos_titulo import Mini

    hoja = Image.new("RGBA", (6 * 330, 1310), (58, 34, 34, 255))
    for i in range(6):
        hoja.alpha_composite(entero(i, 320), (i * 330 + 5, 5))
        hoja.alpha_composite(cabeza(i, 320), (i * 330 + 5, 335))
    for n in range(len(PUBLICO)):  # tal como lo ha dejado esculpir_mesas.py
        f = Mini(52, 24, 12)
        f.f.modelo(f"suerte/publico_{n}", np.zeros(3) - 8)
        hoja.alpha_composite(f.revelar(640), (n * 660 + 5, 660))
    hoja.convert("RGB").save(sys.argv[1])
