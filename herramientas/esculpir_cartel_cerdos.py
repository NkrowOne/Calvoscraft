#!/usr/bin/env python3
"""El cartel que anuncia la carrera de cerdos del Casino, a la espalda del marcador: un cerdo de bronce que sale de una herradura de oro, con laureles, y las letras sueltas sobre la cornisa.

  python3 esculpir_cartel_cerdos.py              # las tres esculturas
  python3 esculpir_cartel_cerdos.py muestra.png  # y una imagen para revisarlas

Se modela en octavos de bloque, con el centro de la pared en x = 0, su pie en y = 0 y su cara en z = 0. Dónde va cada pieza lo dice ciudad/casino.py.
Este cerdo es solo del cartel: los que corren son los de cerdos.py.
"""
import math
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import distance_transform_edt

from escultor import Escultura, curva, giro
from esculpir_suerte import guardar

LETRA = Path(__file__).parent / "letras/oficios/AlfaSlabOne-Regular.ttf"
#: pieza -> centro del modelo y cuánto se encoge para caber en las 48 unidades que admite el juego. En casino.py, su escala es 2 / encoge.
PIEZAS = {"cartel_cerdos": ((0, 30, -5), 0.34), "cartel_cerdos_casino": ((0, 9, -1), 0.46), "cartel_cerdos_cabeza": ((0, 21, -14), 0.8)}
PALETA = dict(
    bronce=dict(c=(158, 92, 42), brillo=0.6, metal=0.8, fino=16, patina=(44, 22, 14)),
    oro=dict(c=(240, 178, 66), brillo=0.75, metal=0.8, fino=20, patina=(120, 64, 20)),
    oro_viejo=dict(c=(176, 116, 40), brillo=0.5, metal=0.7, patina=(80, 40, 16)),
    granate=dict(c=(92, 14, 28), brillo=0.3),
    correa=dict(c=(104, 18, 32), brillo=0.25),
    fondo=dict(c=(40, 24, 26), brillo=0.35, veta=True),
    hierro=dict(c=(40, 26, 22), brillo=0.3),
    luz=dict(c=(255, 226, 150), luz=True),
    bombilla=dict(c=(255, 214, 128), luz=True),
    ojo=dict(c=(255, 214, 120), luz=True),
)
#: Desde dónde se mira: el paseo, a los lados y desde lo alto. Lo que no se ve desde ahí no se dibuja.
CALLE = [(x, y, z) for x, z in ((0, -90), (-110, -60), (110, -60), (-200, -20), (200, -20), (-50, -200), (60, -40)) for y in (-36, 40, 150)]


def caja(e, x0, x1, y0, y1, z0, z1, canto=0.3):
    return e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), (abs(x1 - x0) / 2, abs(y1 - y0) / 2, abs(z1 - z0) / 2), canto)


def macizas(e, texto, cy, alto, ancho, z0, z1, bisel, junta=0.0):
    """La distancia a unas letras con grosor: se dibujan grandes, se miden y se sacan del plano."""
    k = 16
    w, h, cuerpo = int(ancho * k * 1.2), int(alto * k * 1.9), alto * k * 1.4
    im = Image.new("L", (w, h))
    d = ImageDraw.Draw(im)
    while True:
        f = ImageFont.truetype(str(LETRA), int(cuerpo))
        q = d.textbbox((0, 0), texto, font=f)
        if q[3] - q[1] <= alto * k and q[2] - q[0] <= ancho * k:
            break
        cuerpo *= 0.97
    d.text((w / 2 - (q[0] + q[2]) / 2, h / 2 - (q[1] + q[3]) / 2), texto, font=f, fill=255)
    dentro = np.asarray(im) > 127
    mide = (distance_transform_edt(~dentro) - distance_transform_edt(dentro)) / k
    u = np.clip((-e.p[..., 0] * k + w / 2).astype(int), 0, w - 1)
    v = np.clip((-(e.p[..., 1] - cy) * k + h / 2).astype(int), 0, h - 1)
    plano, z = mide[v, u] - junta, e.p[..., 2]
    return np.maximum.reduce([plano, z0 - z, z - z1, (plano + z0 - z) * 0.7 + bisel * 0.7])


def panel():
    e = Escultura(((-70, -2, -12), (70, 63, 2)), 0.5)
    x, y, z = (e.p[..., k] for k in range(3))
    e.pon(caja(e, -68, 68, 0, 56, -2, 2), "fondo")
    # El zócalo, con el nombre.
    for q, m in (((-69, 69, -1, 1.6, -7, 2), "oro"), ((-68, 68, 1, 12.6, -5, 2), "granate"), ((-69, 69, 12, 14.4, -7, 2), "oro"), ((-68.5, 68.5, 14, 15.4, -5.6, 2), "oro_viejo")):
        e.pon(caja(e, *q), m)
    e.pon(macizas(e, "CARRERA DE CERDOS", 6.9, 7.4, 122, -7.4, -4, 0.4), "oro")
    # La cornisa, con las bombillas que alumbran el cartel.
    for q, m in (((-69, 69, 52.5, 54.6, -6, 2), "oro_viejo"), ((-69.5, 69.5, 54.4, 57, -9, 2), "granate"), ((-70, 70, 56.8, 58.6, -11.5, 2), "oro"), ((-69, 69, 58.4, 61, -10, 2), "oro_viejo"), ((-70, 70, 60.6, 61.8, -11.5, 2), "oro")):
        e.pon(caja(e, *q), m)
    for i in range(27):
        e.pon(e.bola(((i - 13) * 5, 55.6, -9.3), (1.25, 1.25, 1.1)), "bombilla")
    for s in (-1, 1):
        e.pon(caja(e, s * 65.5, s * 68.5, 14, 54, -5, 2), "oro")
        # El laurel
        c = curva([(s * a, b, -3.0) for a, b in ((23, 18.5), (36, 18), (48, 23), (55, 33), (56.5, 46))], 60)
        e.pon(e.tubo([tuple(v) for v in c[::6]], [0.9] * 10), "oro", 0.1)
        for i in range(4, 60, 6):
            t = c[min(i + 1, 59)] - c[i - 1]
            rumbo, largo = math.degrees(math.atan2(t[1], t[0])), 5.2 * (1 - 0.35 * i / 60)
            for lado in (-1, 1):
                g = rumbo + lado * 38
                a = math.radians(g)
                e.pon(e.bola((c[i][0] + math.cos(a) * largo * 0.8, c[i][1] + math.sin(a) * largo * 0.8, -4), (largo * 0.95, 1.5, 1.1), giro(z=g)), "oro" if lado == 1 else "oro_viejo", 0.1)
    # El medallón y la herradura, con la abertura hacia arriba para que no se escape la suerte.
    cy = 35
    r = np.hypot(x, y - cy)
    e.pon(np.maximum.reduce([r - 20.5, -4.5 - z, z]), "granate")
    herradura = np.maximum(np.maximum.reduce([np.abs(r - 19.4) - 3.6, -7.4 - z, z + 1]), np.minimum(8.5 - np.abs(x), y - cy))
    e.pon(herradura, "oro")
    e.tinta(np.maximum(herradura - 0.1, np.abs(r - 19.4) - 1) + np.where(z < -6.6, 0, 9), "oro_viejo")
    for a in np.radians((-160, -135, -112, -68, -45, -20, 8, 172, 30, 150)):
        e.pon(e.bola((19.4 * math.cos(a), cy + 19.4 * math.sin(a), -7.6), (1.1, 1.1, 0.9)), "hierro")
    return e.tallar(PALETA).aligerar(CALLE)


def casino():
    e = Escultura(((-51.5, -1, -5), (51.5, 19, 3.5)), 0.5)
    e.pon(macizas(e, "CASINO", 9.2, 17.5, 98, -4, 2.5, 0.4), "oro")
    e.tinta(np.maximum(macizas(e, "CASINO", 9.2, 17.5, 98, -5, -3.3, 0, -1.3), e.p[..., 2] + 3.2), "luz")
    e.pon(caja(e, -51, 51, -0.8, 1, -4.6, 3), "oro")
    return e.tallar(PALETA).aligerar(CALLE + [(x, y, z) for x, y, z in ((0, -30, 120), (-120, 0, 90), (120, 0, 90))])


def cabeza():
    """El cerdo, de medio cuerpo. Se inclina hacia la calle, que queda cinco bloques por debajo."""
    e = Escultura(((-26, -6, -39), (26, 47, 9)), 0.5)
    recto = e.p
    c = np.array((0, 20, 0), np.float32)
    e.p = (recto - c) @ giro(x=-34).astype(np.float32) + c
    b, h, p = e.bola, e.hueso, e.pon
    # Pecho, cruz, cabeza y carrillos.
    p(b((0, 17, 2), (15.5, 14, 9)), "bronce")
    p(b((0, 24, -3), (12, 10.5, 8)), "bronce", 4)
    for s in (-1, 1):
        p(b((s * 11, 16, -2), (6.6, 9, 7.5)), "bronce", 2)
    p(b((0, 26, -10), (9.6, 8.6, 8.6)), "bronce", 3)
    p(b((0, 31, -11), (7.4, 4.4, 6.4)), "bronce", 2)
    for s in (-1, 1):
        p(b((s * 6.6, 21.5, -11.5), (4.2, 5, 5)), "bronce", 2)
    # El hocico, con sus arrugas.
    p(h((0, 24.4, -15), (0, 20.6, -25), 6, 4.7), "bronce", 2.4)
    p(b((0, 16.6, -18), (4.2, 2.4, 5.4)), "bronce", 1.2)
    p(e.disco((0, 20.4, -26.6), 5.3, 1.3, 0.7, giro(x=76)), "bronce", 0.5)
    for i in range(4):
        v = 1.5 * i
        p(e.tubo([(-4 + 0.3 * i, 25.2 - v, -20.6 - v), (0, 26.4 - v, -20.9 - v), (4 - 0.3 * i, 25.2 - v, -20.6 - v)], [0.35, 0.5, 0.35]), "bronce", 0.5)
    for s in (-1, 1):
        e.quita(b((s * 1.9, 20.6, -28.4), (1.05, 1.6, 1.6)), 0.3)
        p(e.tubo([(s * 4.4, 16.4, -20.5), (s * 7, 16.6, -22.6), (s * 8.2, 20, -23.4), (s * 7.8, 23.6, -22.4)], [1.7, 1.6, 1.2, 0.4]), "oro")  # colmillo
        e.quita(b((s * 5.3, 28.4, -18.6), (2.6, 1.5, 2.4), giro(z=s * 16)), 0.6)
        p(b((s * 5, 28, -16.9), (1.9, 1.15, 1.5), giro(z=s * 16)), "ojo")
        p(h((s * 1.6, 29.4, -18.9), (s * 8.4, 31.8, -16), 1.5, 1.5), "bronce", 0.9)  # ceño
        p(b((s * 11, 35.2, -6), (3.2, 6.6, 1.8), giro(z=-s * 38, x=14)), "bronce", 1)
        e.quita(b((s * 11.3, 35.4, -7.9), (1.9, 4.8, 1.1), giro(z=-s * 38, x=14)), 0.4)
    for i in range(7):  # la crin
        t = i / 6
        y = 2.4 * math.sin(t * 2.4)
        p(h((0, 33 + y, -16 + 17 * t), (0, 37.4 + y, -13.5 + 17 * t), 1.8, 0.35), "bronce", 0.8)
    # La cabezada de carreras, granate con los bordes de oro.
    d, y, z = e.d.copy(), e.p[..., 1], e.p[..., 2]
    tira = np.abs(z + 19.8 + 0.25 * (y - 24))
    p(np.maximum.reduce([d - 0.5, tira - 0.95, 18.5 - y]), "correa")
    e.tinta(np.maximum.reduce([d - 0.55, np.abs(tira - 0.95) - 0.28, 18.5 - y]), "oro")
    # Las manos, al galope.
    for q in ([(-11, 13, -3), (-16, 12.6, -12), (-15.6, 11, -18), (-14.4, 9, -21)], [(11, 14, -3), (16.6, 18.5, -11), (17.6, 15, -17), (16.6, 11.5, -17.4)]):
        for i, (ra, rb) in enumerate(((5.6, 3.6), (3.5, 2.3), (2.2, 2.2))):
            p(h(q[i], q[i + 1], ra, rb), "bronce", 2 if i == 0 else 1)
        v = np.subtract(q[3], q[2]) / np.linalg.norm(np.subtract(q[3], q[2]))
        p(h(q[3], tuple(q[3] + v * 3), 2.5, 3), "hierro")
    e.p = recto
    # Lo que queda dentro del medallón no se ve.
    e.recorte = recto[..., 2] < 1.5
    return e.tallar(PALETA).aligerar([(x, y - 15, z) for x, y, z in CALLE])


def encoge(e, eje, f):
    """Pasa la escultura, ya tallada, a la medida que admite el juego."""
    e.a, e.b, e.dado, e.HUECOS = e.a * f, e.b * f, e.dado * f, 200
    return e.elementos(tuple(v * f for v in eje), justo=True)


def hace(pieza):
    e = {"cartel_cerdos": panel, "cartel_cerdos_casino": casino, "cartel_cerdos_cabeza": cabeza}[pieza]()
    a, b, dado = e.a, e.b, e.dado
    l, im = encoge(e, *PIEZAS[pieza])
    guardar(f"casino/{pieza}", l, {"t": im})
    e.a, e.b, e.dado = a, b, dado
    return e


if __name__ == "__main__":
    with ProcessPoolExecutor(3) as turno:
        hechas = list(turno.map(hace, PIEZAS))
    if len(sys.argv) > 1:
        fotos = [e.foto(0, -14, 6).convert("RGB") for e in hechas]
        o = Image.new("RGB", (max(f.width for f in fotos), sum(f.height for f in fotos)))
        y = 0
        for f in fotos:
            o.paste(f, (0, y))
            y += f.height
        o.save(sys.argv[1])
