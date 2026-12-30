#!/usr/bin/env python3
"""Dibuja la noria una sola vez y la escribe para Java (paquete del servidor) y para Bedrock (servidor/bedrock).

  python3 generar_noria.py

Medidas en bloques desde el eje: x a lo largo de la calle, y hacia arriba, z hacia el andén. Los giros son en grados: primero x, luego y, luego z.
Java la coloca Noria.java, que comparte con esto las medidas RADIO, COLGAR, ANDEN y ESCALA. En Bedrock la mueve la animación del paquete.
La rueda tiene que quedar igual al darle media vuelta: Noria.java la inclina de -90 a 90 grados y entonces la devuelve al principio.
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from modelador import RES, azar, mezcla, por

RAIZ = Path(__file__).resolve().parent.parent
BEDROCK = RAIZ / "servidor/bedrock"
LETRA = RAIZ / "herramientas/letras/fredoka.ttf"

RADIO, CABINAS = 16, 8
COLGAR = 2.37  # del suelo de la entidad de la cabina a su eje
ANDEN = -19.5  # altura a la que se pisa el andén
ESCALA = 12  # Java solo admite modelos de 3 bloques: se dibujan 12 veces más pequeños
LADO = 1.55  # de cada aro al centro de la rueda
PUNTOS = 48  # tramos de cada aro
FASES = 24  # fotogramas de las luces; el dibujo del aro se repite dos veces por vuelta

PINTURA = {
    "blanco": (236, 240, 245), "celeste": (58, 160, 222), "marino": (28, 48, 104), "amarillo": (250, 196, 44), "coral": (238, 98, 82),
    "acero": (150, 160, 174), "cable": (196, 208, 222), "madera": (164, 112, 68), "suelo": (58, 64, 78),
}
FILAS = list(PINTURA)
COLORES = ("amarillo", "celeste", "coral", "marino")
ANCHO, ALTO = 256, 512
DIBUJOS = {"letrero": (0, 320, 224, 48), "corona": (0, 368, 48, 48), **{f"n{i}": (64 + 16 * i, 368, 12, 16) for i in range(CABINAS)}}
CAPAS = ("chapa", "rotulo", "luz", "vidrio")  # en Bedrock cada una se dibuja a su manera
CARAS = ("north", "south", "east", "west", "up", "down")


class Pieza:
    def __init__(self):
        self.cajas = []

    def caja(self, x, y, z, a, b, c, pinta, giro=(0, 0, 0), sin="", luz=False, dibujo=None, brilla=False):
        """Caja de a x b x c centrada en (x, y, z). sin: caras que no se ven, por su inicial. dibujo: {cara: nombre}. brilla: se ve igual de noche que de día."""
        self.cajas.append(dict(p=(x, y, z), t=(a, b, c), pinta=pinta, giro=giro, caras=[q for q in CARAS if q[0] not in sin], luz=luz, dibujo=dibujo or {}, brilla=brilla))

    def viga(self, p, q, grueso, pinta, fondo=None, tramo=8, **k):
        """Barra recta de p a q, en tramos que quepan en el modelo."""
        d = [b - a for a, b in zip(p, q)]
        largo = math.dist(p, q)
        giro = (0, -math.degrees(math.asin(d[2] / largo)), math.degrees(math.atan2(d[1], d[0])))
        n = max(1, math.ceil(largo / tramo))
        for i in range(n):
            self.caja(*(a + v * (i + 0.5) / n for a, v in zip(p, d)), largo / n, grueso, fondo or grueso, pinta, giro, sin="ew" if n == 1 else "", **k)

    def arco(self, r, z, a, b, c, pinta, lados, desfase=0.5, **k):
        """Aro de cajas: a de ancho radial, b de fondo. c alarga cada tramo para que no queden rendijas."""
        largo = 2 * (r + a / 2) * math.tan(math.pi / lados) + c
        for i in range(lados):
            t = (i + desfase) * math.tau / lados
            self.caja(r * math.cos(t), r * math.sin(t), z, largo, a, b, pinta, (0, 0, math.degrees(t) + 90), sin="ew", **k)

    def disco(self, r, z, fondo, pinta, lados=16, **k):
        """Prisma de tantos lados. Cada caja sobresale una pizca más que la anterior para que sus caras no parpadeen."""
        for i in range(lados // 2):
            self.caja(0, 0, z, 2 * r * math.cos(math.pi / lados), 2 * r * math.sin(math.pi / lados), fondo + 0.012 * i, pinta, (0, 0, i * 360 / lados), sin="ud", **k)


def polar(r, grados, z=0):
    return r * math.cos(math.radians(grados)), r * math.sin(math.radians(grados)), z


# --- Las tres piezas ------------------------------------------------------------------------------------------


def rueda():
    m = Pieza()
    paso = 360 / PUNTOS
    fuera, dentro = RADIO + 0.35, RADIO - 1.15
    for s in (-1, 1):
        z = s * LADO
        m.arco(fuera, z, 0.36, 0.36, 0, "blanco", PUNTOS)
        m.arco(dentro, z, 0.26, 0.26, 0, "blanco", PUNTOS)
        for i in range(PUNTOS):
            # Celosía entre los dos tubos del aro.
            a, b = i * paso, (i + 1) * paso
            m.viga(polar(dentro if i % 2 else fuera, a, z), polar(fuera if i % 2 else dentro, b, z), 0.13, "celeste")
            # Tira de luz del aro y una bombilla en cada unión de dos.
            t = math.radians(a + paso / 2)
            m.caja(fuera * math.cos(t), fuera * math.sin(t), z + s * 0.2, 2 * fuera * math.tan(math.pi / PUNTOS), 0.24, 0.06, ("aro", i % FASES), (0, 0, a + paso / 2 + 90), sin="ew", luz=True)
            if i % 2 == 0:
                m.caja(*polar(dentro, a, z + s * 0.18), 0.42, 0.42, 0.24, ("bombilla", i % FASES), (0, 0, a + 45), luz=True)
        for i in range(CABINAS):
            a = i * 360 / CABINAS
            # Radios principales, con su línea de luz, y el soporte de la cabina.
            m.viga(polar(1.5, a, z), polar(dentro, a, z), 0.3, "blanco", 0.24, tramo=14)
            for j in range(12):
                r0 = 3.1 + j * (dentro - 3.4) / 12
                r1 = 3.1 + (j + 1) * (dentro - 3.4) / 12
                m.viga(polar(r0, a, z + s * 0.14), polar(r1, a, z + s * 0.14), 0.16, ("radio", 2 * j), 0.05, luz=True)
            m.caja(*polar(RADIO, a, z), 1.2, 0.62, 0.44, "marino", (0, 0, a))
            m.caja(*polar(RADIO, a, z + s * 0.24), 0.36, 0.36, 0.1, "amarillo", (0, 0, a + 45))
            # Tirantes cruzados: salen tangentes al buje y se encuentran en el aro.
            for d in (-1, 1):
                m.viga(polar(1.75, a + 22.5 + d * 62, z), polar(dentro, a + 22.5, z), 0.085, "cable", tramo=16)
        m.arco(RADIO / 2, z, 0.18, 0.18, 0, "celeste", 24)
        for i in range(24):
            t = (i + 0.5) * 15
            m.caja(*polar(RADIO / 2, t, z + s * 0.11), 16 * math.tan(math.pi / 24), 0.12, 0.05, ("aro", 2 * i % FASES), (0, 0, t + 90), sin="ew", luz=True)
        # Buje: dos platos, una corona de pétalos y la tapa.
        m.disco(2.05, z, 0.3, "marino")
        for i in range(16):
            m.caja(*polar(1.72, i * 22.5, z + s * 0.2), 0.42, 0.2, 0.12, "amarillo", (0, 0, i * 22.5))
        m.disco(1.25, z + s * 0.28, 0.3, "celeste")
    m.disco(0.95, 0, 2 * LADO, "blanco", 12)
    m.arco(1.0, 0, 0.12, 0.5, 0, "amarillo", 12)
    # Travesaños entre los dos aros. Junto a las cabinas no hay: las atravesarían al pasar.
    for i in range(CABINAS):
        for k in (2, 3, 4):
            a = i * 45 + k * paso
            for r in (fuera, dentro):
                m.caja(*polar(r, a), 0.16, 0.16, 2 * LADO, "blanco", (0, 0, a), sin="ns")
        for k in (2, 3):
            a, b = i * 45 + k * paso, i * 45 + (k + 1) * paso
            for s in (-1, 1):
                m.viga(polar(fuera, a, -s * LADO), polar(fuera, b, s * LADO), 0.09, "cable")
    return m


def soporte():
    """Lo que no gira: patas, eje, emblemas y los dos pórticos de entrada."""
    m = Pieza()
    m.disco(0.6, 0, 6.6, "acero", 12)
    pie, cabeza = ANDEN - 0.1, 0.2
    for s in (-1, 1):
        def punto(lado, t, d):
            """Punto de una pata: t de 0 (pie) a 1 (eje) y d a cada lado de su línea central."""
            ancho = 0.62 - 0.2 * t
            return lado * (11 - 9.7 * t) + d * ancho * 0.9, pie + (cabeza - pie) * t + lado * d * ancho * 0.44, s * (4.9 - 2 * t)
        for lado in (-1, 1):
            for d in (-1, 1):
                m.viga(punto(lado, 0, d), punto(lado, 1, d), 0.42, "blanco", 0.5)
            for i in range(13):
                a, b, d = i / 13, (i + 1) / 13, 1 if i % 2 else -1
                m.viga(punto(lado, a, d), punto(lado, b, -d), 0.18, "celeste")
            for i in range(24):
                a, b = 0.03 + 0.9 * i / 24, 0.03 + 0.9 * (i + 1) / 24
                p, q = (punto(lado, t, -lado) for t in (a, b))
                m.viga((p[0], p[1], p[2] + s * 0.27), (q[0], q[1], q[2] + s * 0.27), 0.18, ("radio", i), 0.05, luz=True)
            x, y, z = punto(lado, 0, 0)
            m.caja(x, y + 0.35, z, 2.3, 0.9, 1.5, "marino")
            m.caja(x, y + 0.86, z, 2.0, 0.14, 1.2, "amarillo", sin="d")
        # Travesaño entre las dos patas, por fuera de la rueda.
        for t, g in ((0.42, 0.3), (0.72, 0.24)):
            p, q = punto(-1, t, 0), punto(1, t, 0)
            m.viga((p[0], p[1], p[2]), (q[0], q[1], q[2]), g, "blanco", tramo=14)
        # Caja del eje y emblema de la corona, que no gira y siempre se lee.
        m.disco(1.45, s * 2.95, 0.7, "blanco")
        m.disco(1.75, s * 3.4, 0.24, "amarillo")
        m.disco(1.55, s * 3.5, 0.2, "marino")
        m.caja(0, 0, s * 3.665, 2.1, 2.1, 0.06, "marino", sin="udew" + ("n" if s > 0 else "s"), dibujo={"south" if s > 0 else "north": "corona"}, brilla=True)
        for i in range(16):
            m.caja(*polar(1.65, i * 22.5 + 11.25, s * 3.55), 0.14, 0.14, 0.08, ("fija", 0), (0, 0, i * 22.5 + 11.25), luz=True)
        # Pórtico de entrada.
        z, f = s * 4.9, ANDEN
        for lado in (-1, 1):
            m.caja(lado * 3.3, f + 0.2, z, 0.8, 0.4, 0.8, "marino", sin="d")
            m.caja(lado * 3.3, f + 2.2, z, 0.4, 3.8, 0.4, "blanco", sin="ud")
            m.caja(lado * 3.3, f + 0.5, z, 0.5, 0.2, 0.5, "amarillo")
            m.caja(lado * 3.07, f + 2.2, z, 0.06, 3.2, 0.12, ("fija", 0), sin="ud", luz=True)
            m.viga((lado * 3.15, f + 3.0, z), (lado * 2.2, f + 3.95, z), 0.18, "celeste")
            m.caja(lado * 3.3, f + 5.75, z, 0.42, 0.42, 0.42, ("fija", 0), (0, 45, 0), luz=True)
            m.caja(lado * 3.3, f + 5.5, z, 0.6, 0.14, 0.6, "amarillo")
        m.caja(0, f + 4.7, z, 7.2, 1.5, 0.5, "marino", dibujo={"north": "letrero", "south": "letrero"}, brilla=True)
        for y in (3.92, 5.48):
            m.caja(0, f + y, z, 7.4, 0.12, 0.62, "amarillo")
            m.caja(0, f + y + (0.09 if y < 4 else -0.09), z, 7.24, 0.07, 0.56, ("fija", 0), sin="ud", luz=True)
    return m


def cabina(n):
    """Góndola n, de pie y con el origen en el eje del que cuelga."""
    m = Pieza()
    color = COLORES[n % 4]
    borde = "blanco"
    y0 = -COLGAR
    m.caja(0, y0 - 0.86, 0, 1.5, 0.14, 1.3, "suelo")
    m.caja(0, y0 - 0.7, 0, 2.1, 0.2, 1.9, color)
    # Las paredes son cuatro chapas, para que por dentro se vean el suelo y los bancos.
    for s in (-1, 1):
        m.caja(0, y0 - 0.2, s * 1.1, 2.6, 0.84, 0.1, color, sin="u")
        m.caja(s * 1.25, y0 - 0.2, 0, 0.1, 0.84, 2.1, color, sin="uns")
        m.caja(0, y0 - 0.44, s * 1.155, 2.66, 0.12, 0.05, borde)
        m.caja(s * 1.305, y0 - 0.44, 0, 0.05, 0.12, 2.26, borde, sin="ns")
        m.caja(0, y0 + 0.24, s * 1.12, 2.7, 0.1, 0.16, borde)
        m.caja(s * 1.27, y0 + 0.24, 0, 0.16, 0.1, 2.08, borde, sin="ns")
    # Suelo y dos bancos enfrentados.
    m.caja(0, y0 - 0.54, 0, 2.4, 0.06, 2.1, "madera", sin="dnsew")
    for s in (-1, 1):
        m.caja(s * 0.93, y0 - 0.2, 0, 0.6, 0.12, 1.9, "madera")
        m.caja(s * 1.2, y0 + 0.12, 0, 0.1, 0.6, 1.9, "madera")
        # Puerta con su número a cada lado.
        d = "south" if s > 0 else "north"
        m.caja(0, y0 - 0.12, s * 1.17, 0.92, 0.6, 0.05, borde, sin="ud")
        m.caja(0, y0 - 0.12, s * 1.2, 0.36, 0.48, 0.03, borde, sin="udew", dibujo={d: f"n{n}"})
        for t in (-1, 1):
            m.caja(s * 1.22, y0 + 0.98, t * 1.07, 0.12, 1.4, 0.12, borde, sin="ud")
            m.caja(t * 0.46, y0 + 0.98, s * 1.08, 0.07, 1.4, 0.07, borde, sin="ud")
        m.caja(0, y0 + 0.98, s * 1.08, 2.32, 1.4, 0.03, "vidrio", sin="udew")
        m.caja(s * 1.23, y0 + 0.98, 0, 0.03, 1.4, 2.02, "vidrio", sin="udns")
    # Techo abombado con aro de luz.
    m.caja(0, y0 + 1.71, 0, 2.6, 0.1, 2.3, ("fija", 0), luz=True)
    m.caja(0, y0 + 1.82, 0, 2.76, 0.14, 2.46, borde)
    m.caja(0, y0 + 1.95, 0, 2.4, 0.16, 2.1, color, sin="d")
    m.caja(0, y0 + 2.08, 0, 1.7, 0.14, 1.4, color, sin="d")
    m.caja(0, y0 + 2.2, 0, 0.9, 0.14, 0.7, borde, sin="d")
    # La barra de la que cuelga, de un aro al otro.
    m.caja(0, 0, 0, 0.26, 0.26, 2 * LADO - 0.3, "acero", (0, 0, 45), sin="ns")
    for s in (-1, 1):
        m.caja(0, -0.05, s * 0.3, 0.3, 0.42, 0.14, "amarillo")
    return m


# --- Dibujos --------------------------------------------------------------------------------------------------
CORONA = (
    "........................", "...........oo...........", "...........oo...........", "..........oAAo..........", "..o.......oAAo.......o..", ".oAo.....oAAAAo.....oAo.",
    ".oAAo....oALLAo....oAAo.", ".oALAo..oAALLAAo..oALAo.", ".oALLAooAALLLLAAooALLAo.", ".oALLLAAALLLLLLAAALLLAo.", ".oALLLLLLLLLLLLLLLLLLAo.", ".oALLLLLLLLLLLLLLLLLLAo.",
    ".oAALLLLLLLLLLLLLLLLAAo.", ".oAAAAAAAAAAAAAAAAAAAAo.", ".oOOOBOOOOOBBOOOOOBOOOo.", ".oOOBBBOOOOBBOOOOBBBOOo.", ".oOOOBOOOOOBBOOOOOBOOOo.", ".oOOOOOOOOOOOOOOOOOOOOo.", "..oooooooooooooooooooo..",
)
ORO = {"o": (150, 92, 14), "A": (246, 178, 34), "L": (255, 222, 92), "O": (214, 140, 24), "B": (250, 252, 255)}


def pintura():
    """Todas las chapas en una imagen: una fila de 16 x 2 bloques por color, con juntas y remaches, y debajo los dibujos."""
    im = Image.new("RGBA", (ANCHO, ALTO))
    px = im.load()
    for f, c in enumerate(PINTURA.values()):
        for x in range(ANCHO):
            for y in range(32):
                k = 0.975 + 0.05 * azar(f, x // 2, y // 2) + 0.02 * azar(f, x, y, "fino")
                if FILAS[f] == "madera":
                    k = 0.84 + 0.2 * azar(f, y // 2) + 0.08 * azar(f, x // 7, y)
                elif x % 32 == 0:
                    k *= 0.88
                elif x % 32 == 1:
                    k *= 1.05
                elif x % 32 in (4, 28) and y % 8 == 4:
                    k *= 0.8
                px[x, 32 * f + y] = (*(max(0, min(255, round(v * k))) for v in c), 255)
    dib = ImageDraw.Draw(im)
    x, y, w, h = DIBUJOS["letrero"]
    im.paste((*PINTURA["marino"], 255), (x, y, x + w, y + h))
    dib.rectangle((x + 2, y + 2, x + w - 3, y + h - 3), outline=(74, 108, 190))
    letra = ImageFont.truetype(str(LETRA), 34)
    dib.fontmode = "1"
    dib.text((x + w / 2 + 1, y + h / 2 + 2), "LA NORIA", font=letra, fill=(12, 20, 52), anchor="mm")
    dib.text((x + w / 2, y + h / 2), "LA NORIA", font=letra, fill=(255, 255, 255), anchor="mm")
    for t in (20, w - 21):
        dib.regular_polygon((x + t, y + h / 2, 7), 4, 0, fill=PINTURA["amarillo"])
    x, y, w, h = DIBUJOS["corona"]
    im.paste((*PINTURA["marino"], 255), (x, y, x + w, y + h))
    for j, fila in enumerate(CORONA):
        for i, c in enumerate(fila):
            if c != ".":
                im.paste((*ORO[c], 255), (x + 2 * i, y + 5 + 2 * j, x + 2 * i + 2, y + 7 + 2 * j))
    numero = ImageFont.truetype(str(LETRA), 15)
    for n in range(CABINAS):
        x, y, w, h = DIBUJOS[f"n{n}"]
        im.paste((*PINTURA["blanco"], 255), (x, y, x + w, y + h))
        dib.text((x + w / 2, y + h / 2), str(n + 1), font=numero, fill=PINTURA["marino"], anchor="mm")
    return im


FILA_LUZ = {"aro": 0, "bombilla": 8, "radio": 16, "fija": 24}


def luces(noche):
    """Un fotograma debajo de otro. De día, los cristales apagados; de noche, un degradado que recorre el aro y destellos que salen del eje."""
    gama = [(255, 190, 40), (255, 244, 214), (96, 206, 255), (40, 110, 255), (96, 206, 255), (255, 244, 214)]

    def tono(t):
        t = t % 1 * len(gama)
        return mezcla(gama[int(t)], gama[(int(t) + 1) % len(gama)], t % 1)
    cuadros = FASES if noche else 1
    im = Image.new("RGBA", (4 * FASES, 32 * cuadros))
    for f in range(cuadros):
        for c in range(FASES):
            if noche:
                onda = (1 + math.cos(math.tau * (c - f) / FASES * 2)) / 2
                colores = tono((c - f) / FASES), (255, 250, 226) if (c + f // 4) % 2 else (255, 196, 84), mezcla((36, 104, 214), (214, 246, 255), onda ** 2), (255, 238, 186)
            else:
                colores = ((222, 238, 250), (255, 236, 176), (212, 232, 248), (255, 244, 214))
            for fila, color in enumerate(colores):
                im.paste((*(round(v) for v in color), 255), (4 * c, 32 * f + 8 * fila, 4 * c + 4, 32 * f + 8 * fila + 8))
    return im


def vidrio():
    im = Image.new("RGBA", (32, 32))
    for i in range(32):
        for j in range(32):
            brillo = (i + j) % 32 in (6, 7, 8, 11)
            im.putpixel((i, j), (232, 246, 255, 96) if brillo else (150, 206, 240, 58))
    return im


def uv(c, cara):
    """Trozo de su imagen que le toca a una cara, en partes de 0 a 1. Las piezas iguales llevan el mismo: así la rueda no cambia al darle media vuelta."""
    if cara in c["dibujo"]:
        x, y, w, h = DIBUJOS[c["dibujo"][cara]]
        return x / ANCHO, y / ALTO, (x + w) / ANCHO, (y + h) / ALTO
    if c["pinta"] == "vidrio":
        return 0, 0, 1, 1
    if c["luz"]:
        tipo, casilla = c["pinta"]
        x, y = casilla * 4, FILA_LUZ[tipo]
        return (x + 1) / (4 * FASES), (y + 2) / 32, (x + 3) / (4 * FASES), (y + 6) / 32
    a, b, d = c["t"]
    clave = [round(v, 2) for v in c["t"]]
    w, h = {"n": (a, b), "s": (a, b), "e": (d, b), "w": (d, b), "u": (a, d), "d": (a, d)}[cara[0]]
    w, h = max(1, min(ANCHO, round(w * 16))), max(1, min(32, round(h * 16)))
    # Lo pequeño cae siempre entre dos juntas; lo largo empieza donde toque.
    x = round(azar(clave, "x") * (ANCHO - w) / 32) * 32 if w > 24 else 5 + round(azar(clave, "x") * 7) * 32
    x = min(x, ANCHO - w)
    y = 32 * FILAS.index(c["pinta"]) + round(azar(clave, "y") * (32 - h))
    return x / ANCHO, y / ALTO, (x + w) / ANCHO, (y + h) / ALTO


# --- Java -----------------------------------------------------------------------------------------------------


def guardar(ruta, dato):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(dato, Image.Image):
        dato.save(ruta, optimize=True)
    else:
        ruta.write_text(json.dumps(dato, separators=(",", ":")) + "\n")


def java(nombre, m, escala, centro=(0, 0, 0), variantes=True):
    """centro: punto de la pieza que queda en mitad del modelo."""
    r = lambda v: round(v, 4) + 0.0
    k = 16 / escala
    elementos = []
    for c in m.cajas:
        p = [8 + (v - o) * k for v, o in zip(c["p"], centro)]
        medio = [v * k / 2 for v in c["t"]]
        capa = "#v" if c["pinta"] == "vidrio" else "#l" if c["luz"] else "#t"
        e = {"from": [r(a - b) for a, b in zip(p, medio)], "to": [r(a + b) for a, b in zip(p, medio)], "faces": {cara: {"uv": [r(16 * v) for v in uv(c, cara)], "texture": capa} for cara in c["caras"]}}
        if not all(-16 <= v <= 32 for v in e["from"] + e["to"]):
            raise SystemExit(f"{nombre}: una caja se sale del tamaño que admite el juego: {c}")
        if any(c["giro"]):
            e["rotation"] = {"origin": [r(v) for v in p], **{eje: r(g) for eje, g in zip("xyz", c["giro"])}}
        if c["luz"] or c["brilla"]:
            e["light_emission"] = 15
        if c["luz"]:
            e["shade_direction_override"] = "up"
        elementos.append(e)
    t = "calvoscraft:item/noria/"
    base = f"{t}{nombre}"
    guardar(RES / f"models/item/noria/{nombre}.json", {"textures": {"t": t + "pintura", "v": t + "vidrio", "l": t + "luces_dia", "particle": t + "pintura"}, "elements": elementos})
    for sufijo in ("dia", "noche"):
        guardar(RES / f"models/item/noria/{nombre}_{sufijo}.json", {"parent": base, "textures": {"l": f"{t}luces_{sufijo}"}})
        guardar(RES / f"items/noria/{nombre}_{sufijo}.json", {"model": {"type": "minecraft:model", "model": f"{base}_{sufijo}"}})
    print(f"Java {nombre}: {len(elementos)} cajas, {sum(len(c['caras']) for c in m.cajas)} caras")


# --- Bedrock --------------------------------------------------------------------------------------------------


def bedrock(piezas):
    """Todo en una sola entidad. En sus geometrías la z va al revés que en el mundo, y con ella los giros en y y en z."""
    r = lambda v: round(v, 3) + 0.0
    huesos = [{"name": "eje", "pivot": [0, 0, 0]}]
    for nombre, (m, padre, (ox, oy)) in piezas.items():
        if padre != nombre and nombre.startswith("cabina"):
            huesos.append({"name": nombre, "parent": padre, "pivot": [r(ox * 16), r(oy * 16), 0]})
            padre = nombre
        capas = {}
        for c in m.cajas:
            capa = "vidrio" if c["pinta"] == "vidrio" else "luz" if c["luz"] else "rotulo" if c["brilla"] else "chapa"
            x, y, z = (c["p"][0] + ox) * 16, (c["p"][1] + oy) * 16, -c["p"][2] * 16
            a, b, d = (v * 16 for v in c["t"])
            caras = {}
            for cara in c["caras"]:
                u0, v0, u1, v1 = uv(c, cara)
                if cara in ("up", "down"):
                    u0, v0, u1, v1 = u1, v1, u0, v0
                caras[{"north": "south", "south": "north"}.get(cara, cara)] = {"uv": [r(u0 * ANCHO), r(v0 * ALTO)], "uv_size": [r((u1 - u0) * ANCHO), r((v1 - v0) * ALTO)]}
            cubo = {"origin": [r(x - a / 2), r(y - b / 2), r(z - d / 2)], "size": [r(a), r(b), r(d)], "uv": caras}
            if any(c["giro"]):
                gx, gy, gz = c["giro"]
                cubo["pivot"], cubo["rotation"] = [r(x), r(y), r(z)], [r(gx), r(-gy), r(-gz)]
            capas.setdefault(capa, []).append(cubo)
        for capa, cubos in capas.items():
            hueso = {"name": f"{nombre}_{capa}", "pivot": [r(ox * 16), r(oy * 16), 0], "cubes": cubos}
            if padre:
                hueso["parent"] = padre
            huesos.append(hueso)
    guardar(BEDROCK / "models/entity/noria.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.calvoscraft.noria", "texture_width": ANCHO, "texture_height": ALTO, "visible_bounds_width": 42, "visible_bounds_height": 44, "visible_bounds_offset": [0, 0, 0]},
        "bones": huesos}]})
    guardar(BEDROCK / "animations/noria.animation.json", {"format_version": "1.8.0", "animations": {"animation.calvoscraft.noria.giro": {"loop": True, "bones": {
        "eje": {"rotation": [0, 0, "-v.giro"]}, **{f"cabina_{i + 1}": {"rotation": [0, 0, "v.giro"]} for i in range(CABINAS)}}}}})
    textura = lambda n: f"textures/entity/noria/{n}"
    noche = "(q.time_of_day < 0.23 || q.time_of_day > 0.77)"
    guardar(BEDROCK / "entity/noria.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
        "identifier": "calvoscraft:noria",
        "materials": {"chapa": "entity_alphatest", "vidrio": "entity_alphablend"},
        "textures": {"chapa": textura("pintura"), "vidrio": textura("vidrio"), "dia": textura("luces_dia"), "noche": textura("luces_noche")},
        "geometry": {"default": "geometry.calvoscraft.noria"},
        "animations": {"giro": "animation.calvoscraft.noria.giro"},
        "scripts": {
            "should_update_bones_and_effects_offscreen": True,
            "initialize": ["v.giro = 0;", "v.aviso = -1;", "v.rato = 0;"],
            # El servidor dice cada dos segundos por dónde va, en 256 partes de vuelta. Al aparecer se pone en su sitio de golpe; después sigue sola entre aviso y aviso y corrige la diferencia sin tirones.
            "pre_animation": [
                "t.fase = q.property('calvoscraft:fase') * 1.40625;",
                "t.nueva = v.aviso < 0;",
                "v.rato = t.fase == v.aviso ? math.min(v.rato + q.delta_time, 2.3) : 0;",
                "v.aviso = t.fase;",
                "t.falta = math.mod(t.fase + v.rato * 5.625 - v.giro + 540, 360) - 180;",
                "v.giro = math.mod(v.giro + (t.nueva || math.abs(t.falta) > 15 ? t.falta : t.falta * math.min(1, q.delta_time * 8)) + 360, 360);",
            ],
            "animate": ["giro"],
        },
        "render_controllers": [f"controller.render.calvoscraft.noria_{c}" for c in CAPAS],
    }}})
    ver = lambda capa: [{"*": True}] + [{f"*_{c}": False} for c in CAPAS if c != capa]
    guardar(BEDROCK / "render_controllers/noria.render_controllers.json", {"format_version": "1.10.0", "render_controllers": {
        "controller.render.calvoscraft.noria_chapa": {"geometry": "Geometry.default", "materials": [{"*": "Material.chapa"}], "textures": ["Texture.chapa"], "part_visibility": ver("chapa")},
        "controller.render.calvoscraft.noria_rotulo": {"geometry": "Geometry.default", "materials": [{"*": "Material.chapa"}], "textures": ["Texture.chapa"], "part_visibility": ver("rotulo"), "ignore_lighting": True},
        "controller.render.calvoscraft.noria_luz": {
            "arrays": {"textures": {"Array.luces": ["Texture.dia", "Texture.noche"]}},
            "geometry": "Geometry.default", "materials": [{"*": "Material.chapa"}], "textures": [f"Array.luces[{noche} ? 1 : 0]"], "part_visibility": ver("luz"), "ignore_lighting": True,
            "uv_anim": {"offset": [0, f"math.mod(math.floor(q.life_time * 10), {FASES}) / {FASES}"], "scale": [1, f"1 / {FASES}"]}},
        "controller.render.calvoscraft.noria_vidrio": {"geometry": "Geometry.default", "materials": [{"*": "Material.vidrio"}], "textures": ["Texture.vidrio"], "part_visibility": ver("vidrio")},
    }})
    print(f"Bedrock: {sum(len(h.get('cubes', ())) for h in huesos)} cajas en {len(huesos)} huesos")


if __name__ == "__main__":
    fija, gira, gondolas = soporte(), rueda(), [cabina(i) for i in range(CABINAS)]
    java("rueda", gira, ESCALA)
    java("soporte", fija, ESCALA, (0, -8, 0))
    for i, g in enumerate(gondolas):
        # La entidad de la cabina está donde se sienta el jugador, no en el eje del que cuelga.
        java(f"cabina_{i + 1}", g, 2, (0, -COLGAR, 0))
    dia, noche = luces(False), luces(True)
    imagenes = {"pintura": pintura(), "vidrio": vidrio(), "luces_dia": dia, "luces_noche": noche}
    for nombre, im in imagenes.items():
        guardar(RES / f"textures/item/noria/{nombre}.png", im)
    guardar(RES / "textures/item/noria/luces_noche.png.mcmeta", {"animation": {"width": 4 * FASES, "height": 32, "frametime": 2}})
    # Bedrock recorre las dos imágenes de luces igual, así que la de día también lleva todos los fotogramas.
    larga = Image.new("RGBA", noche.size)
    for f in range(FASES):
        larga.paste(dia, (0, 32 * f))
    for nombre, im in {**imagenes, "luces_dia": larga}.items():
        guardar(BEDROCK / f"textures/entity/noria/{nombre}.png", im)
    bedrock({"soporte": (fija, None, (0, 0)), "rueda": (gira, "eje", (0, 0)), **{f"cabina_{i + 1}": (g, "eje", polar(RADIO, i * 45)[:2]) for i, g in enumerate(gondolas)}})
