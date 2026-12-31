"""La Calvomática, la máquina de premios de la plaza (ver Calvomatica.java y Esculpidas.java). 4 puntos son un bloque: mide 18 bloques de alto y apoya en las losas.
Mira hacia z negativa. La máquina va en dos piezas, una encima de la otra, porque un modelo no admite más de 12 bloques; el cristal va aparte porque es transparente.
"""

import numpy as np

from escultor import Escultura, alrededor, giro

ORO = dict(c=(236, 178, 66), brillo=0.75, metal=1, fino=18)
MARMOL = dict(c=(238, 234, 226), brillo=0.12, veta=True)
NEGRO = dict(c=(26, 28, 40), brillo=0.45, fino=22)
HONDO = dict(c=(14, 14, 22), brillo=0.0)
BOMBILLA = dict(c=(255, 228, 156), luz=True)
CRISTAL = dict(c=(190, 226, 246), alfa=112, luz=True)
REFLEJO = dict(c=(255, 255, 255), alfa=215, luz=True)
BLANCO = dict(c=(246, 244, 238), brillo=0.5, fino=20)
#: Los colores de las cápsulas: los de la ciudad.
TAPAS = dict(
    rojo=(222, 62, 58), amarillo=(250, 196, 52), azul=(52, 132, 220), verde=(74, 178, 98), morado=(142, 84, 200), celeste=(104, 206, 240),
)
CAPSULAS = {n: dict(c=c, brillo=0.6, fino=22) for n, c in TAPAS.items()}
ALTO = 72


def _nueva():
    return Escultura(((-24, 0, -24), (24, ALTO, 24)))


def capsula(e, c, r, color, g):
    """Media de color y media blanca, con su junta."""
    d = e.bola(c, r)
    e.pon(d, color)
    q = (e.p - np.array(c, np.float32)) @ g.astype(np.float32)
    e.tinta(np.maximum(d - 0.4, q[..., 1]), "blanco")


def monton(e, dentro, base, alto, r=3.0, semilla=3):
    """Cápsulas apiladas: por capas, cada una en los huecos de la de abajo, y hasta una altura que baja hacia los lados."""
    azar = np.random.default_rng(semilla)
    colores, n = list(TAPAS), 0
    for k in range(14):
        y = base + r + k * r * 1.62
        for i in range(-5, 6):
            for j in range(-5, 6):
                x = (i + 0.5 * (j % 2) + 0.5 * (k % 2)) * r * 2.02
                z = (j + 0.58 * (k % 2)) * r * 1.76
                x, z = x + azar.normal(0, 0.22), z + azar.normal(0, 0.22)
                c = (x, y + azar.normal(0, 0.3), z)
                if not dentro(*c, r) or c[1] > alto - 0.18 * np.hypot(x, z) + azar.normal(0, 0.8):
                    continue
                capsula(e, c, r, colores[int(azar.integers(len(colores)))], giro(azar.uniform(-65, 40), azar.uniform(-180, 180), azar.uniform(-50, 50)))
                n += 1
    return n


def torno(e, alturas, radios, y0, y1):
    """Cuerpo redondo: el radio a cada altura."""
    y = e.p[..., 1]
    r = np.hypot(e.p[..., 0], e.p[..., 2])
    return np.maximum((r - np.interp(y, alturas, radios).astype(np.float32)) * 0.93, np.maximum(y0 - y, y - y1))


def peana(e):
    e.pon(e.disco((0, 1.2, 0), 23.2, 1.2, 0.4), "marmol")
    e.pon(e.aro((0, 2.5, 0), 21.6, 0.45), "oro")
    e.pon(e.disco((0, 3.4, 0), 20.6, 1.2, 0.4), "marmol")


def bombillas(e, y, r, cuantas, gordo=0.95):
    for k in range(cuantas):
        a = 2 * np.pi * (k + 0.5) / cuantas
        e.pon(e.bola((r * np.sin(a), y, r * np.cos(a)), gordo), "bombilla")


def corona(e, y, r=5.2):
    """La corona de CalvosCraft."""
    x, yy, z = (e.p[..., k] for k in range(3))
    q, a = np.hypot(x, z), np.arctan2(x, -z)
    picos = 3.1 + 4.2 * np.abs(((a / (2 * np.pi) * 6 + 0.5) % 1) - 0.5) * -2 + 4.2
    fuera = r + 0.12 * (yy - y)
    e.pon(np.maximum.reduce([np.abs(q - fuera) - 0.7, y - yy, (yy - y - picos) * 0.55]).astype(np.float32), "oro")
    e.pon(e.aro((0, y + 0.6, 0), r + 0.1, 1.0), "oro")
    for k in range(6):
        t = 2 * np.pi * k / 6
        rr = r + 0.9
        e.pon(e.bola((rr * np.sin(t), y + 7.9, -rr * np.cos(t)), 1.05), "oro")
        e.pon(e.bola((-(r + 1.0) * np.sin(t + np.pi / 6), y + 1.9, -(r + 1.0) * np.cos(t + np.pi / 6)), 0.75), "rojo" if k % 2 else "celeste")


def bigote(e, y, z, k=1.0):
    for q in (-1, 1):
        p = [(0.4, 0.4, 0), (2.8, 0, -0.2), (5.6, -0.5, 0.9), (8.0, 0.6, 2.3), (9.2, 3.0, 3.2)]
        e.pon(e.tubo([(q * a * k, y + b * k, z + c * k) for a, b, c in p], [v * k for v in (1.3, 1.9, 1.6, 1.05, 0.55)]), "oro")


def reflejos(e, c, r, d):
    """Los dos brillos curvos de una bola de cristal, arriba a la derecha de quien mira, y uno pequeño abajo."""
    x, y, z = ((e.p[..., k] - c[k]) / (r[k] if hasattr(r, "__len__") else r) for k in range(3))
    ang, alto = np.degrees(np.arctan2(x, -z)), np.degrees(np.arcsin(np.clip(y, -1, 1)))
    for a0, a1, h0, h1 in ((26, 40, 14, 58), (46, 51, 24, 50), (-52, -40, -34, -16)):
        am, hm = (a0 + a1) / 2, (h0 + h1) / 2
        q = ((ang - am) / ((a1 - a0) / 2)) ** 2 + ((alto - hm) / ((h1 - h0) / 2)) ** 4 - 1
        e.tinta(np.where(d > -1.2, q, 1), "reflejo")


def maquina():
    """Máquina de bolas de toda la vida: esmalte azul, latón, bola de cristal y la corona. La manivela y el bigote hacen de cara."""
    e = _nueva()
    pon = e.pon
    peana(e)
    # cuerpo de esmalte, con nervios de latón
    perfil = (4.4, 7, 12, 20, 25, 27.5), (18.2, 17.4, 15.4, 14.2, 15.2, 17.0)
    cuerpo = torno(e, *perfil, 4.2, 27.5)
    pon(cuerpo, "esmalte")
    a = np.degrees(np.arctan2(e.p[..., 0], -e.p[..., 2]))
    nervio = np.abs(((a + 15) % 30) - 15) / 57.3 * np.hypot(e.p[..., 0], e.p[..., 2])
    pon(np.maximum(cuerpo - 0.55, np.where(np.abs(a) < 44, 9, nervio - 0.42)).astype(np.float32), "oro")
    pon(e.aro((0, 4.9, 0), 18.2, 0.95), "oro")
    # cuello con bombillas
    pon(e.disco((0, 27.6, 0), 17.8, 1.7, 0.5), "esmalte2")
    pon(e.aro((0, 26.1, 0), 17.4, 0.7), "oro")
    pon(e.aro((0, 29.3, 0), 17.2, 0.9), "oro")
    bombillas(e, 27.7, 17.9, 24)
    # frente: chapa de latón con la manivela
    pon(e.bloque((0, 19.0, -13.4), (6.6, 6.0, 2.6), 1.6), "oro")
    pon(e.bloque((0, 19.0, -14.2), (5.7, 5.1, 2.3), 1.2), "crema")
    delante = giro(90)
    pon(e.disco((0, 19.2, -16.8), 4.3, 0.75, 0.4, delante), "oro")
    pon(e.disco((0, 19.2, -17.4), 3.3, 0.6, 0.2, delante), "esmalte2")
    sesgo = giro(0, 0, 28)
    pon(e.bloque((0, 19.2, -18.4), (4.6, 1.15, 0.9), 0.7, sesgo), "oro")
    pon(e.bola((0, 19.2, -19.2), 1.35), "oro")
    for q in (-1, 1):
        pon(e.bola((q * 4.7, 23.0, -16.5), 0.55), "oro")
        pon(e.bola((q * 4.7, 15.2, -16.5), 0.55), "oro")
    # ranura de la moneda
    pon(e.bloque((0, 25.6, -16.2), (2.9, 1.5, 1.2), 0.5), "oro")
    e.quita(e.bloque((0, 25.6, -17.6), (1.7, 0.4, 1.2)))
    pon(e.disco((0, 26.6, -17.3), 1.7, 0.32, 0.1, delante), "moneda")
    # boca por donde sale la cápsula
    pon(e.bloque((0, 8.6, -15.9), (7.6, 5.0, 2.6), 1.4), "oro")
    pon(e.bloque((0, 8.6, -16.2), (6.9, 4.4, 2.9), 1.2), "esmalte2")
    e.quita(e.bloque((0, 8.6, -17.0), (5.4, 3.2, 6.0), 1.2))
    e.tinta(np.maximum(e.bloque((0, 8.6, -14.0), (5.9, 3.7, 4.0), 1.2), e.p[..., 2] * -1 - 17.4), "hondo")
    pon(e.bloque((0, 5.4, -19.2), (6.4, 0.7, 3.0), 0.6), "oro")
    pon(e.bloque((0, 6.2, -21.9), (7.2, 1.7, 0.6), 0.5), "oro")
    capsula(e, (1.4, 8.6, -18.4), 2.6, "rojo", giro(20, 0, 24))
    bigote(e, 13.0, -19.4, 1.0)
    # copa en la que descansa la bola
    pon(torno(e, (29, 31, 34.4), (15.6, 14.4, 13.9), 28.6, 34.2), "esmalte")
    pon(e.aro((0, 34.0, 0), 13.7, 0.8), "oro")
    centro, radio = (0, 44.4, 0), 16.6
    e.quita(np.maximum(e.bola(centro, radio), 30.4 - e.p[..., 1]))
    # tapa y corona
    pon(e.disco((0, 60.0, 0), 7.4, 0.9, 0.5), "oro")
    pon(e.disco((0, 58.9, 0), 5.6, 0.5, 0.2), "esmalte")
    pon(e.bola((0, 60.6, 0), (6.6, 3.6, 6.6)), "esmalte")
    corona(e, 62.2, 4.7)
    dentro = lambda x, y, z, r: np.hypot(np.hypot(x, z), y - centro[1]) + r < radio - 0.5
    monton(e, dentro, 29.4, 48.5)
    v = _nueva()
    d = v.bola(centro, radio)
    v.pon(d, "cristal")
    reflejos(v, centro, radio, d)
    v.quita(v.p[..., 1] - 33.0)
    paleta = dict(
        oro=ORO, marmol=MARMOL, esmalte=dict(c=(43, 92, 158), brillo=0.6, fino=26), esmalte2=dict(c=(28, 58, 112), brillo=0.5, fino=26), crema=dict(c=(248, 240, 220), brillo=0.25),
        bombilla=BOMBILLA, hondo=HONDO, moneda=dict(c=(255, 210, 84), brillo=0.8, metal=0.6), blanco=BLANCO, cristal=CRISTAL, reflejo=REFLEJO, **CAPSULAS,
    )
    return e, v, paleta


PIEZAS = dict(base=((0, 24, 0), (0, 48)), tapa=((0, 56, 0), (48, ALTO)))
CRISTAL_EJE = (0, 45, 0)


def main():
    e, v, paleta = maquina()
    e.tallar(paleta)
    v.tallar(paleta)
    fuera = alrededor((34, 90), (7, 30, 60, 90), 16) + alrededor((60,), (220,), 8)
    e.aligerar(fuera)
    v.aligerar(fuera)
    for n, (eje, tramo) in PIEZAS.items():
        print(n, *e.escribir(f"calvomatica/{n}", eje, tramo))
    print("cristal", *v.escribir("calvomatica/cristal", CRISTAL_EJE))
    # Las que se revuelven dentro de la bola durante una tirada (ver Ruleta.java).
    for color in TAPAS:
        una = Escultura(((-4, -4, -4), (4, 4, 4)))
        capsula(una, (0, 0, 0), 3.0, color, giro())
        print(color, *una.tallar(paleta).escribir(f"calvomatica/capsula_{color}", (0, 0, 0)))


if __name__ == "__main__":
    main()
