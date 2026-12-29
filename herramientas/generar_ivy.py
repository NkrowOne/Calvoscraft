#!/usr/bin/env python3
"""Modelos de Ivy y de su zona de juego en la plaza, con sus texturas.

Ivy es la del bot (melena verde larga, ojos verdes, pecas, cascos al cuello y sudadera morada) dibujada al estilo anime:
colores planos con dos sombras, ojos grandes y el pelo por mechones acabados en punta.
La acompaña Brillito, una calva voladora. Los ejes de giro van a calvoscraft/ivy.json, que es de donde los lee el juego.
"""
import json
import math

from PIL import Image, ImageDraw

from modelador import RES, Modelo, azar, dibujo, liso, mezcla, por

PIEL, PIEL2, RUBOR, PECA = (255, 226, 208), (250, 196, 178), (255, 150, 150), (226, 150, 124)
PELO0, PELO1, PELO2, PELO3 = (14, 82, 92), (28, 136, 128), (72, 204, 160), (196, 255, 226)
MORADO, MORADO2, MORADO3 = (166, 126, 196), (128, 92, 160), (196, 160, 222)
FALDA, FALDA2, MEDIAS = (58, 52, 92), (40, 36, 68), (44, 40, 58)
MENTA, ORO, CREMA, NEGRO, METAL = (92, 255, 200), (250, 204, 84), (244, 238, 226), (30, 30, 38), (88, 90, 104)
HOJA, HOJA2 = (92, 190, 84), (48, 132, 66)


# --- Pinturas ---------------------------------------------------------------------------------------

def tono_pelo(y, u, claro=0.0):
    """Color del pelo a esa altura; u va de -1 a 1 de lado a lado del mechón."""
    base = mezcla(PELO1, PELO2, (24 - y) / 17)
    sombra = mezcla(PELO0, PELO1, (22 - y) / 22)
    if abs(u) > 0.8:
        return mezcla(base, sombra, 0.75)
    if u > 0.34:
        return mezcla(base, sombra, 0.38)
    if -0.6 < u < -0.15:
        return mezcla(base, PELO3, 0.16 + claro)
    return base


def pelo(claro=0.0, ancho=2.3):
    """Volumen del pelo: mechones de sombra plana y un aro de brillo arriba."""
    def f(p):
        k = p.lado / ancho + (0.35 if p.cara in ("east", "west") else 0)
        n, u = math.floor(k), (k % 1) * 2 - 1
        c = tono_pelo(p.y, u, claro)
        if p.cara not in ("up", "down") and abs(u) < 0.74 and 0 < 27.2 + 0.4 * math.sin(n * 2.1) - 0.9 * abs(u) - p.y < 0.75 - 0.4 * abs(u):
            c = mezcla(c, PELO3, 0.55)
        if p.cara == "up":
            c = mezcla(c, PELO3, 0.35) if abs(u) < 0.5 and -2.6 < p.z < -0.9 else c
        return por(c, 0.72) if p.cara == "down" else c
    return f


def mechones(ancho, alto, arriba, lista, detalle=4, aro=None):
    """Lámina de mechones acabados en punta. Cada uno: (x de salida, medio ancho, x de la punta, y de la punta, y de salida, curva).

    Las medidas van en unidades, con x de izquierda a derecha de la lámina y las alturas de personaje. Los últimos tapan a los primeros.
    """
    im = Image.new("RGBA", (round(ancho * detalle), round(alto * detalle)))
    for x0, medio, x1, y1, y0, curva in lista:
        for j in range(im.height):
            y = arriba - (j + 0.5) / detalle
            if not y1 <= y <= y0:
                continue
            t = (y0 - y) / (y0 - y1)
            centro, m = x0 + (x1 - x0) * t ** curva, medio * (1 + 0.25 * math.sin(math.pi * min(1, t * 1.3))) * (1 - t ** 2.6)
            for i in range(im.width):
                u = ((i + 0.5) / detalle - centro) / max(m, 0.01)
                if abs(u) <= 1:
                    c = tono_pelo(y, u)
                    if aro and abs(u) < 0.74 and 0 < aro + 0.4 * math.sin(x0 * 2.3) - 0.9 * abs(u) - y < 0.62 - 0.4 * abs(u):
                        c = mezcla(c, PELO3, 0.6)
                    im.putpixel((i, j), tuple(round(v) for v in c) + (255,))
    return im


def tela(c, c2=None, arruga=0.5):
    """Tela de dibujo animado: color plano, una sombra abajo y un par de pliegues limpios."""
    c2 = c2 or por(c, 0.8)

    def f(p):
        pliegue = math.sin(p.y * 1.05 + p.lado * 1.5) + math.sin(p.y * 0.5 - p.lado * 0.9)
        q = mezcla(c, c2, 0.75) if p.j >= p.h - max(1, p.h // 5) or pliegue > 2 - arruga else c
        return mezcla(q, (255, 255, 255), 0.10) if pliegue < -1.55 else q
    return f


def canale(c):
    """Punto elástico de puños y bajo."""
    return lambda p: por(c, (1.06 if p.i % 2 else 0.84) * (0.96 + 0.06 * azar(p.i, p.j)))


def brillo(c, claro=(255, 255, 255), fuerza=0.5):
    """Superficie pulida: reflejo arriba a la izquierda."""
    def f(p):
        d = math.hypot((p.i + 0.5) / p.w - 0.28, (p.j + 0.5) / p.h - 0.25)
        q = mezcla(c, claro, max(0, fuerza * (1 - d / 0.36)))
        return por(q, 1.04 - 0.16 * p.j / p.h) if p.cara != "down" else por(c, 0.75)
    return f


# --- Cara -------------------------------------------------------------------------------------------

OJO = ["...KKKK..", ".KKKKKKK.", "KKKDDDDKk", "K.WHHDDDW", "..WHHPDDW", "..WDPPPGW", "..WGPPGGW", "..wGGGGLw", "...LLLhL.", "...kLLk.."]
TINTA = {
    "K": (52, 34, 54), "k": (150, 100, 104), "D": (16, 100, 78), "P": (8, 48, 52), "G": (40, 186, 116), "L": (150, 250, 168), "H": (255, 255, 255), "h": (236, 255, 240),
    "W": (255, 255, 255), "w": (222, 232, 244),
}


def cara(ojos="abiertos", boca="sonrisa", cejas=0, mira=0):
    """32x36 píxeles, cuatro por unidad. Lo que se dibuja a la izquierda se refleja a la derecha."""
    im = Image.new("RGBA", (32, 36))

    def p(x, y, c, f=1.0):
        """Mezcla f del color con lo que haya debajo."""
        antes = im.getpixel((x, y))[:3]
        im.putpixel((x, y), tuple(round(max(0, min(255, v))) for v in mezcla(antes, c, f)) + (255,))

    def dos(x, y, c, f=1.0):
        p(x, y, c, f)
        p(31 - x, y, c, f)

    for x in range(32):
        for y in range(36):
            # Sombra plana del flequillo sobre la frente.
            sombra = y < 11 + round(1.5 * math.cos(x * 1.1))
            im.putpixel((x, y), tuple(round(v) for v in mezcla(PIEL, PIEL2, 0.6 if sombra else 0)) + (255,))
    for x in range(5, 11):
        for y, f in ((26, .30), (27, .42), (28, .24)):
            dos(x, y, RUBOR, f * (0.6 if x in (5, 10) else 1))
    for x in (6, 8):
        dos(x, 27, (240, 110, 120), 0.45), dos(x + 1, 26, (240, 110, 120), 0.45)
    for x, y in ((10, 26), (12, 27), (11, 28)):
        dos(x, y, PECA, 0.4)
    for lado in (0, 1):
        e = lambda x: 31 - x if lado else x
        alto = cejas if lado else max(0, cejas - 1)
        for x, y, f in ((5, 13, .5), (6, 12, .8), (7, 12, .9), (8, 11, .9), (9, 11, .8), (10, 12, .5)):
            p(e(x), y - alto, (40, 104, 100), f)
        modo = ojos if isinstance(ojos, str) else ojos[lado]
        if modo in ("abiertos", "medio"):
            for j, fila in enumerate(OJO):
                fila = fila if modo == "abiertos" or j > 4 else ("." * 9 if j < 3 else OJO[j - 2])
                iris = fila[3:8]
                if lado:
                    fila = fila[::-1]
                    if 3 <= j <= 8:  # el reflejo cae al mismo lado en los dos ojos
                        fila = fila[0] + iris + fila[6:]
                elif mira:
                    pass
                for i, c in enumerate(fila):
                    x = (19 if lado else 4) + i
                    if c != ".":
                        p(x, 15 + j, TINTA[c], 0.75 if c == "k" else 1)
            if modo == "abiertos":
                for x in (6, 7, 8, 9):
                    p(e(x), 13 if x in (7, 8) else 14, (214, 130, 130), 0.35)
        elif modo == "cerrados":
            for x, y in ((3, 20), (4, 21), (5, 22), (6, 23), (7, 23), (8, 23), (9, 23), (10, 22), (11, 21)):
                p(e(x), y, TINTA["K"], 0.95)
                if 4 < x < 10:
                    p(e(x), y - 1, TINTA["K"], 0.35)
            p(e(3), 22, TINTA["K"], 0.6), p(e(5), 24, TINTA["K"], 0.5)
        elif modo == "felices":
            for x, y in ((3, 22), (4, 21), (5, 20), (6, 19), (7, 19), (8, 19), (9, 20), (10, 21), (11, 22)):
                p(e(x), y, TINTA["K"], 0.95)
                p(e(x), y + 1, TINTA["K"], 0.4)
    p(16, 27, PIEL2, 0.9)
    linea, fondo, lengua = (196, 92, 100), (190, 70, 88), (255, 148, 150)
    if boca == "sonrisa":
        dos(13, 29, linea, 0.7), dos(14, 30, linea), dos(15, 30, linea)
        dos(15, 32, PIEL2, 0.7)
    elif boca == "abierta":
        for x in (13, 14, 15):
            dos(x, 29, linea)
        dos(12, 28, linea, 0.6)
        for x in (14, 15):
            dos(x, 30, fondo), dos(x, 31, lengua)
        dos(13, 30, linea, 0.8), dos(15, 32, linea, 0.7)
    elif boca == "media":  # boquita de gato
        dos(12, 29, linea, 0.8), dos(13, 30, linea), dos(14, 30, linea), dos(15, 29, linea)
    elif boca == "o":
        dos(15, 29, linea), dos(15, 30, fondo), dos(15, 31, linea, 0.8), dos(14, 30, linea, 0.6)
    return im


# --- Cuerpo -----------------------------------------------------------------------------------------

def cabeza():
    m = Modelo("cabeza", (0, 19.6, 0), detalle=3)
    piel = lambda p: PIEL2 if p.cara == "down" or p.y < 20.4 else PIEL
    # Las mejillas se estrechan hacia la barbilla.
    for x, y0, y1, z in ((4.0, 23.2, 28.6, 4.1), (3.75, 22.3, 23.2, 4.1), (3.35, 21.5, 22.3, 4.08), (2.75, 20.8, 21.5, 4.04), (2.0, 20.2, 20.8, 3.98), (1.1, 19.7, 20.2, 3.9)):
        m.caja(-x, y0, -z, x, y1, 3.6 - (23.2 - y0) * 0.5 if y0 < 23 else 3.8, piel, caras=("south", "east", "west", "up", "down"))
        u, v = lambda q: (4 + q) * 2, lambda q: (28.6 - q) / 9 * 16
        m.caja(-x, y0, -z - 0.02, x, y1, -z, "cara", caras=("north",), trozo=(u(-x), v(y1), u(x), v(y0)))
    # Casquete redondeado.
    p = pelo()
    m.caja(-4.7, 26.6, -4.3, 4.7, 28.3, 4.6, p).caja(-4.4, 28.2, -4.1, 4.4, 29.2, 4.3, p).caja(-3.8, 29.1, -3.7, 3.8, 29.9, 3.8, p).caja(-3.0, 29.8, -3.0, 3.0, 30.4, 3.0, p).caja(-1.9, 30.3, -2.0, 1.9, 30.8, 1.9, p)
    m.caja(-4.8, 18.6, 0.2, 4.8, 27.4, 4.7, p).caja(-4.2, 19.0, 4.6, 4.2, 28.4, 5.3, p).caja(-3.2, 20.0, 5.2, 3.2, 27.4, 5.8, p)
    m.par(4.1, 20.4, -2.6, 4.85, 27.6, 1.0, p)
    # Flequillo en dos capas: la de dentro da fondo y la de fuera abre desde la raya.
    dentro = [(1.4, 1.2, 0.7, 22.4, 28.4, 1.6), (9.4, 1.2, 10.1, 22.4, 28.4, 1.6), (3.0, 1.2, 2.2, 24.6, 29.2, 1.4), (7.8, 1.2, 8.6, 24.6, 29.2, 1.4), (4.6, 1.0, 4.2, 25.6, 29.8, 1.2), (6.3, 1.0, 6.7, 25.4, 29.8, 1.2)]
    fuera = [(1.7, 1.2, 0.5, 21.4, 28.6, 1.3), (9.1, 1.2, 10.3, 21.4, 28.6, 1.3), (2.6, 1.3, 1.7, 23.9, 29.5, 1.4), (8.2, 1.3, 9.1, 23.9, 29.5, 1.4),
             (3.9, 1.3, 3.3, 25.0, 30.1, 1.5), (6.9, 1.3, 7.5, 25.2, 30.1, 1.5), (5.2, 0.75, 5.0, 24.2, 30.3, 1.7), (5.9, 0.55, 6.2, 25.8, 30.3, 1.4)]
    m.lamina("dentro", [mechones(10.8, 9, 30.3, dentro)]).lamina("fuera", [mechones(10.8, 9, 30.3, fuera, aro=27.6)])
    dos = ("north", "south")
    m.caja(-5.4, 21.3, -4.62, 5.4, 30.3, -4.58, "dentro", caras=dos).caja(-5.4, 21.3, -5.12, 5.4, 30.3, -5.08, "fuera", (3, 0, 0), (0, 30, -5), caras=dos)
    m.caja(-3.4, 28.2, -4.95, 3.4, 29.7, -4.0, p, caras=("up", "east", "west"))
    # Dos mechones rebeldes en la coronilla.
    rebelde = mechones(4, 4, 4, [(0.9, 0.55, 3.6, 0.6, 3.9, 0.45), (1.0, 0.4, 2.6, 2.0, 3.9, 0.6)])
    m.lamina("rebelde", [rebelde.transpose(Image.Transpose.FLIP_TOP_BOTTOM)])
    m.caja(-0.6, 30.3, 0.0, 3.4, 34.3, 0.04, "rebelde", (0, 24, 0), (0, 30.4, 0), caras=dos)
    # Horquilla: una hoja de hiedra, a su izquierda.
    m.lamina("hoja", [dibujo(["....o....", "...oao...", ".o.oao.o.", "oaoabaoao", "oaabbbaao", ".oaabaao.", "..oabao..", "...obo...", "....o...."], {"a": (120, 226, 110), "b": (190, 255, 160), "o": (44, 140, 78)})])
    m.caja(-6.0, 25.2, -5.72, -2.8, 28.4, -5.68, "hoja", (0, 16, 18), luz=6, caras=dos).caja(-5.6, 25.6, -5.5, -3.2, 28, -5.2, liso((60, 160, 84), 0, 1), (0, 16, 63), caras=("north", "east", "west", "up", "down"))
    m.caja(-5.9, 23.8, -5.5, -3.9, 25.8, -5.46, "hoja", (0, 20, -30), luz=6, caras=dos)

    guino = ("abiertos", "cerrados")
    caras = {
        "normal": ([cara(), cara("medio"), cara("cerrados")], [(0, 62), (1, 1), (2, 2), (1, 1), (0, 44), (1, 1), (2, 2), (1, 1), (0, 4), (1, 1), (2, 2), (1, 1), (0, 90), (1, 1), (2, 2), (1, 1)]),
        "contenta": ([cara(boca="abierta", cejas=1), cara("cerrados", "abierta", 1)], [(0, 46), (1, 3), (0, 60), (1, 3)]),
        "feliz": ([cara("felices", "abierta", 1)], None),
        "guino": ([cara(boca="media", cejas=1), cara(guino, "media", 1)], [(1, 16), (0, 60), (1, 3), (0, 50)]),
        "sueno": ([cara("medio", "media"), cara("cerrados", "media"), cara("cerrados", "o", 1)], [(0, 50), (1, 5), (0, 30), (1, 12), (0, 60), (2, 26), (1, 6)]),
        "sorpresa": ([cara(boca="o", cejas=2), cara("cerrados", "o", 2)], [(0, 40), (1, 3)]),
    }
    for nombre, (fotos, tiempos) in caras.items():
        m.lamina("cara" if nombre == "normal" else nombre, fotos, tiempos)
        if nombre != "normal":
            m.variantes[nombre] = {"cara": nombre}
    return m


def melena():
    """La parte larga del pelo: va suelta para que se mueva aparte de la cabeza."""
    m = Modelo("melena", (0, 25, 3.6), detalle=3)
    dos = ("north", "south")
    # Por detrás: un cuerpo que se afina y tres capas de mechones en abanico.
    m.caja(-4.4, 14, 3.4, 4.4, 27, 5.4, pelo()).caja(-3.6, 9.5, 3.9, 3.6, 14.4, 5.3, pelo())
    largo = [(1.2, 1.3, 0.4, 7.6, 27, 1.6), (12.8, 1.3, 13.6, 8.4, 27, 1.6), (3.0, 1.5, 2.2, 5.0, 27, 1.5), (11.0, 1.5, 11.6, 5.8, 27, 1.5), (5.0, 1.5, 4.7, 6.6, 27, 1.3), (9.2, 1.5, 9.0, 6.0, 27, 1.3), (7.1, 1.6, 7.0, 4.2, 27, 1)]
    corto = [(1.6, 1.2, 1.0, 12.0, 28, 1.4), (12.4, 1.2, 13.0, 11.4, 28, 1.4), (3.8, 1.4, 3.3, 9.0, 28, 1.3), (10.4, 1.4, 10.8, 9.8, 28, 1.3), (6.0, 1.4, 5.8, 10.6, 28, 1), (8.2, 1.4, 8.3, 8.4, 28, 1)]
    m.lamina("largo", [mechones(14, 24, 28, largo, aro=26)]).lamina("corto", [mechones(14, 20, 28.4, corto, aro=26.4)])
    m.caja(-7, 4, 5.55, 7, 28, 5.6, "largo", (-3, 0, 0), (0, 27, 5), caras=dos)
    m.caja(-6, 8.4, 6.2, 6, 28.4, 6.25, "corto", (-4, 0, 0), (0, 27, 5), caras=dos)
    lado = [(0.9, 0.9, 0.6, 8.0, 27, 1.3), (3.2, 1.0, 3.6, 6.4, 27, 1.3), (2.0, 1.1, 1.9, 5.0, 27, 1)]
    m.lamina("lado", [mechones(4.4, 23, 27, lado, aro=25.6)])
    for s in (1, -1):
        m.caja(s * 4.95, 4, 1.4, s * 5.0, 27, 5.8, "lado", (0, 0, 3 * s), (s * 4.9, 27, 3), caras=("east", "west"))
        m.caja(s * 3.4, 4, 5.0, s * 7.8, 27, 5.05, "lado", (-2, 32 * s, 0), (s * 4.6, 27, 4.6), caras=dos)
    # Los dos mechones largos que caen por delante de los hombros.
    frente = [(0.7, 0.6, 0.5, 11.6, 27, 1.2), (2.2, 0.75, 2.7, 9.6, 27, 1.4), (1.4, 0.95, 1.3, 7.4, 27, 1)]
    m.lamina("frente", [mechones(3, 20, 27, frente, aro=25.4)])
    for s in (1, -1):
        m.caja(s * 3.5, 7, -4.75, s * 6.1, 27, -4.7, "frente", (1.5, 0, 1.5 * s), (s * 4.6, 27, -4.6), caras=dos)
        m.caja(s * 4.9, 7, -4.8, s * 4.95, 27, -1.8, "frente", (0, 0, 2 * s), (s * 4.9, 27, -3), caras=("east", "west"))
        m.caja(s * 3.95, 14, -4.5, s * 4.85, 27, -3.2, pelo(), (0, 0, 1.5 * s), (s * 4.6, 27, -4))
    return m


def torso():
    m = Modelo("torso", (0, 10.5, 0), detalle=3)
    t = tela(MORADO, MORADO2)

    def pecho(p):
        # Una calva sonriente bordada.
        x, y = p.x + 1.9, p.y - 15.6
        if p.cara == "north" and math.hypot(x, y) < 1.05:
            return (90, 60, 60) if 0.25 < abs(x) < 0.6 and 0.05 < y < 0.45 or abs(x) < 0.5 and -0.6 < y < -0.3 else ORO
        return t(p)

    # Falda tableada, que asoma bajo la sudadera.
    tabla = lambda p: FALDA2 if p.i % 4 == 3 or p.cara == "down" else mezcla(FALDA, (120, 110, 170), 0.35) if p.i % 4 == 0 else FALDA
    m.caja(-3.7, 9.4, -2.3, 3.7, 11, 2.3, tabla).caja(-4.2, 7.9, -2.8, 4.2, 9.6, 2.8, lambda p: MENTA if p.j == p.h - 2 and p.cara not in ("up", "down") else tabla(p))
    m.caja(-3.5, 11.0, -2.1, 3.5, 18.2, 2.1, pecho).caja(-3.0, 18.0, -1.8, 3.0, 18.8, 1.8, t)
    m.caja(-3.85, 10.2, -2.45, 3.85, 12.0, 2.45, t).caja(-3.6, 9.7, -2.25, 3.6, 10.4, 2.25, canale(MORADO2))
    m.caja(-2.3, 11.6, -2.75, 2.3, 13.7, -2.2, tela(MORADO3, MORADO))
    m.caja(-1.1, 18.2, -1.1, 1.1, 20.2, 1.1, lambda p: PIEL2)
    # Capucha caída a la espalda y cuello de la sudadera.
    m.caja(-3.0, 15.4, 1.9, 3.0, 19.0, 3.4, tela(MORADO3, MORADO2), (-10, 0, 0))
    m.par(0.9, 17.9, -2.4, 3.1, 19.0, -1.4, tela(MORADO3, MORADO), (0, 20, 16), (2.0, 18.4, -1.9)).par(2.4, 18.1, -1.9, 3.4, 19.2, 2.5, tela(MORADO3, MORADO), (0, 0, 12))
    m.par(0.75, 14.4, -2.5, 1.05, 17.8, -2.1, CREMA, (0, 0, 3)).par(0.7, 13.8, -2.55, 1.1, 14.5, -2.05, ORO, (0, 0, 3))
    # Cascos al cuello, con aro de luz.
    oscuro, forro = liso((48, 44, 60), 0), liso((86, 72, 100), 0)
    for s in (1, -1):
        g, c = (0, -34 * s, 12 * s), (2.5 * s, 18.0, -2.7)
        f = lambda x0, y0, z0, x1, y1, z1, q, luz=0: m.caja(s * x0, y0, z0, s * x1, y1, z1, q, g, c, luz=luz)
        f(1.6, 16.8, -2.9, 3.4, 19.2, -2.3, forro), f(1.4, 17.0, -3.5, 3.6, 19.0, -2.8, oscuro), f(1.7, 16.7, -3.4, 3.3, 19.3, -2.8, oscuro)
        f(1.7, 17.25, -3.65, 3.3, 18.75, -3.4, liso(MENTA, 0, 1), 15), f(2.0, 17.5, -3.75, 3.0, 18.5, -3.4, CREMA)
        m.caja(s * 3.0, 18.7, -2.3, s * 3.7, 19.5, 1.4, oscuro, (8, 0, 0))
    m.caja(-3.7, 19.0, 1.0, 3.7, 19.8, 1.9, oscuro)
    return m


def brazo(lado):
    """El derecho cuelga y saluda; el izquierdo va doblado con el móvil en la mano. Mangas anchas, que tapan media mano."""
    s = 1 if lado == "derecho" else -1
    m = Modelo(f"brazo_{lado}", (s * 4.0, 17.6, 0), detalle=3)
    t, claro, piel = tela(MORADO, MORADO2), tela(MORADO3, MORADO2), lambda p: PIEL2 if p.cara == "down" else PIEL
    c = lambda a, y0, z0, b, y1, z1, q, *k, **kk: m.caja(s * a, y0, z0, s * b, y1, z1, q, *k, **kk)
    c(3.4, 13.6, -1.45, 6.1, 18.3, 1.45, t), c(3.6, 18.1, -1.1, 5.5, 18.7, 1.1, t)
    if s == 1:
        c(3.3, 10.2, -1.7, 6.4, 14.2, 1.7, claro), c(3.6, 9.4, -1.4, 6.1, 10.4, 1.4, canale(MORADO2))
        c(3.9, 7.9, -0.9, 5.7, 9.6, 0.9, piel), c(4.0, 7.2, -0.85, 5.6, 8.0, 0.65, piel), c(3.5, 8.1, -1.3, 4.1, 9.1, -0.6, piel, (0, 0, 14))
        c(3.75, 9.15, -1.05, 5.85, 9.45, 1.05, liso(MENTA, 0, 1), luz=12)
    else:
        eje = (-4.7, 14.0, 0)
        d = lambda a, y0, z0, b, y1, z1, q, luz=0: m.caja(-b, y0, z0, -a, y1, z1, q, (10, -26, 0), eje, luz=luz)
        d(3.3, 12.4, -5.0, 6.3, 15.3, 1.3, claro), d(3.6, 12.7, -5.9, 6.0, 15.1, -4.8, canale(MORADO2)), d(3.9, 13.0, -7.4, 5.7, 14.6, -5.7, piel)
        d(3.7, 14.3, -7.9, 5.9, 14.8, -6.6, piel), d(3.4, 14.7, -9.6, 6.2, 15.15, -5.4, liso((60, 50, 84), 0))
        m.caja(-6.0, 15.17, -9.4, -3.6, 15.2, -5.6, "movil", (10, -26, 0), eje, luz=13, caras=("up",))
        d(3.5, 14.5, -9.7, 4.3, 14.75, -8.9, liso(HOJA), 6)
        pantalla = []
        for n in range(4):
            im = Image.new("RGBA", (6, 10), (26, 30, 52, 255))
            for f in range(5):
                largo = 2 + int(azar("msj", (f + n) % 5) * 4)
                propio = (f + n) % 2
                for k in range(largo):
                    im.putpixel((5 - k if propio else k, 9 - f * 2), (*(MENTA if propio else (190, 160, 230)), 255))
            pantalla.append(im)
        m.lamina("movil", pantalla, [(0, 40), (1, 25), (2, 55), (3, 30)])
    return m


def pierna(lado):
    s = 1 if lado == "derecha" else -1
    m = Modelo(f"pierna_{lado}", (s * 1.8, 10.3, 0), detalle=3)
    media = lambda p: mezcla(MEDIAS, (100, 92, 128), 0.5) if p.cara == "north" and p.i in (1, 2) else MEDIAS
    g, c = (0, -8 * s, 1.2 * s), (1.8 * s, 10.5, 0)
    f = lambda x0, y0, z0, x1, y1, z1, q, luz=0: m.caja(s * x0, y0, z0, s * x1, y1, z1, q, g, c, luz=luz)
    f(0.5, 6.0, -1.3, 3.1, 10.4, 1.3, media), f(0.65, 2.4, -1.15, 2.95, 6.2, 1.15, media)
    # Calentador caído y zapatillas altas con la suela iluminada.
    f(0.45, 2.6, -1.4, 3.15, 4.4, 1.4, canale(MORADO3)), f(0.4, 4.0, -1.45, 3.2, 4.4, 1.45, liso(CREMA, 0))
    f(0.45, 0.9, -2.7, 3.15, 2.7, 1.6, lambda p: CREMA if p.z < -1.7 or p.y < 1.4 else MORADO3)
    f(0.35, 0.0, -3.0, 3.25, 1.0, 1.8, lambda p: MENTA if p.j == 1 and p.cara not in ("up", "down") else CREMA, 6)
    f(0.95, 2.4, -2.3, 2.65, 3.0, -1.2, CREMA), f(1.1, 1.7, -2.85, 2.5, 2.0, -2.6, MORADO)
    return m


# --- Brillito y el regalo ---------------------------------------------------------------------------

def brillito():
    m = Modelo("brillito", (0, 0, 0), detalle=2)
    piel = (250, 206, 160)
    p = brillo(piel, (255, 252, 240), 0.95)
    m.caja(-3.0, -2.6, -2.6, 3.0, 2.6, 2.6, p).caja(-2.4, -3.0, -2.4, 2.4, 3.2, 2.4, p).caja(-2.4, -2.3, -3.1, 2.4, 2.3, 3.1, p)
    m.caja(-1.5, 3.0, -1.6, 1.5, 3.6, 1.4, brillo(piel, (255, 255, 255), 1))
    # Visor con los ojos, bigotillo, orejeras con luz y antena.
    m.caja(-2.75, -1.0, -3.45, 2.75, 1.5, -2.6, liso((26, 28, 44), 0.03))
    m.caja(-2.5, -0.75, -3.5, 2.5, 1.25, -3.45, "ojos", caras=("north",), luz=15)
    m.par(0.1, -1.9, -3.5, 1.5, -1.1, -2.9, liso((92, 58, 38)), (0, 0, -10)).par(1.3, -1.6, -3.4, 2.1, -0.9, -2.9, liso((92, 58, 38)), (0, 0, 24))
    m.par(2.9, -1.3, -1.3, 3.7, 1.3, 1.3, liso(METAL)).par(3.6, -0.8, -0.8, 3.95, 0.8, 0.8, liso(MENTA, 0.02, 1), luz=15)
    m.caja(-0.2, 3.5, -0.2, 0.2, 5.2, 0.2, METAL).caja(-0.55, 5.0, -0.55, 0.55, 6.1, 0.55, liso(MENTA, 0.02, 1), luz=15)
    m.caja(-1.6, -3.6, -1.6, 1.6, -2.9, 1.6, METAL).caja(-1.1, -4.0, -1.1, 1.1, -3.5, 1.1, liso((120, 220, 255), 0.02, 1), luz=15)
    c = {"o": (120, 240, 255), "n": (26, 28, 44), "r": (255, 130, 170)}
    ojos = {
        "ojos": [["nnnnnnnnnn", "nnoonnoonn", "nnoonnoonn", "nnnnnnnnnn"], ["nnnnnnnnnn", "nnnnnnnnnn", "nnoonnoonn", "nnnnnnnnnn"], ["nnnnnnnnnn", "nnnoonnoon", "nnnoonnoon", "nnnnnnnnnn"], ["nnnnnnnnnn", "noonnoonnn", "noonnoonnn", "nnnnnnnnnn"]],
        "fiesta": [["nnnnnnnnnn", "nnonnnnonn", "nononnonon", "nnnnnnnnnn"], ["nrnrnnrnrn", "nrrrnnrrrn", "nnrnnnnrnn", "nnnnnnnnnn"]],
    }
    m.lamina("ojos", [dibujo(f, c) for f in ojos["ojos"]], [(0, 50), (1, 3), (0, 34), (2, 24), (0, 10), (3, 24), (1, 3), (0, 30)])
    m.lamina("fiesta", [dibujo(f, c) for f in ojos["fiesta"]], [(0, 14), (1, 14)])
    m.variantes["fiesta"] = {"ojos": "fiesta"}
    return m


def regalo():
    m = Modelo("regalo", (0, 4, 0), detalle=1.5)
    papel = lambda p: MORADO3 if (p.i + p.j) % 4 else (214, 180, 226)
    m.caja(-3.6, 0, -3.6, 3.6, 5.6, 3.6, papel, luz=9).caja(-4.1, 5.4, -4.1, 4.1, 7.2, 4.1, lambda p: por(MORADO3, 1.12), luz=9)
    cinta = brillo(ORO, (255, 250, 210), 0.6)
    m.caja(-0.8, -0.05, -3.75, 0.8, 7.3, 3.75, cinta, luz=12).caja(-3.75, -0.05, -0.8, 3.75, 7.3, 0.8, cinta, luz=12)
    m.caja(-0.9, 5.35, -4.2, 0.9, 7.35, 4.2, cinta, luz=12).caja(-4.2, 5.35, -0.9, 4.2, 7.35, 0.9, cinta, luz=12)
    for g in (32, -32):
        m.caja(-0.5, 7.0, -0.8, 0.5, 9.8, 0.8, cinta, (0, 0, g), (0, 7, 0), luz=12)
        m.caja(-1.5 if g < 0 else -0.5, 9.0, -0.8, 0.5 if g < 0 else 1.5, 9.8, 0.8, cinta, (0, 0, g), (0, 7, 0), luz=12)
    m.caja(-0.8, 7.0, -0.8, 0.8, 8.2, 0.8, cinta, luz=12)
    return m


# --- La zona de juego -------------------------------------------------------------------------------

# Cuarto de juego de verdad: negro mate, nogal, acentos rojos y una sola luz, en el verde de Ivy.
ROJO, AZUL, VERDE, AMARILLO = (206, 44, 44), (48, 104, 200), (76, 214, 120), (244, 190, 52)
CARBON, CARBON2, ACERO, NOGAL, NOGAL2 = (38, 39, 43), (62, 64, 70), (150, 154, 162), (128, 82, 50), (100, 62, 38)
SUAVE = 4  # se dibuja a este tamaño y se reduce, para que las curvas salgan limpias
DOS = ("north", "south")


def entero(c, alfa=255):
    return tuple(round(v) for v in c) + (alfa,)


def reducir(im):
    return im.resize((im.width // SUAVE, im.height // SUAVE), Image.Resampling.LANCZOS)


def nogal(p):
    """Madera con la veta a lo largo de la pieza."""
    a, b = (p.i, p.j) if p.w >= p.h else (p.j, p.i)
    veta = 0.5 + 0.5 * math.sin(b * 1.9 + math.sin(a * 0.17 + b) * 1.6)
    return por(mezcla(NOGAL, NOGAL2, veta * 0.8), 0.96 + 0.07 * azar(a // 5, b, p.cara))


def cuero(c):
    return liso(c, 0.035, 0.86)


def lienzo(ancho, alto, fondo=(0, 0, 0, 0)):
    im = Image.new("RGBA", (ancho * SUAVE, alto * SUAVE), fondo)
    return im, ImageDraw.Draw(im)


def mando(d, x, y, s, color, hueco):
    """Silueta de un mando de consola."""
    d.rounded_rectangle((x - 1.5 * s, y - 0.8 * s, x + 1.5 * s, y + 0.55 * s), 0.65 * s, fill=color)
    for k in (-1, 1):
        d.polygon([(x + k * 1.5 * s, y - 0.1 * s), (x + k * 1.75 * s, y + 1.05 * s), (x + k * 1.2 * s, y + 1.15 * s), (x + k * 0.55 * s, y + 0.4 * s)], fill=color)
        d.ellipse((x + k * 1.47 * s - 0.3 * s, y + 0.78 * s, x + k * 1.47 * s + 0.3 * s, y + 1.32 * s), fill=color)
    d.rectangle((x - 1.05 * s, y - 0.25 * s, x - 0.35 * s, y - 0.03 * s), fill=hueco), d.rectangle((x - 0.81 * s, y - 0.49 * s, x - 0.59 * s, y + 0.21 * s), fill=hueco)
    for dx, dy in ((0.5, -0.14), (0.9, -0.14), (0.7, -0.36), (0.7, 0.08)):
        d.ellipse((x + (dx - 0.12) * s, y + (dy - 0.12) * s, x + (dx + 0.12) * s, y + (dy + 0.12) * s), fill=hueco)


def calvita(d, x, y, r):
    d.ellipse((x - r, y - r, x + r, y + r), fill=(255, 218, 176, 255))
    d.ellipse((x - r * 0.66, y - r * 0.78, x - r * 0.16, y - r * 0.4), fill=(255, 250, 240, 255))
    for s in (-1, 1):
        d.ellipse((x + s * r * 0.36 - r * 0.12, y - r * 0.12, x + s * r * 0.36 + r * 0.12, y + r * 0.18), fill=(70, 44, 60, 255))
    d.arc((x - r * 0.28, y + r * 0.05, x + r * 0.28, y + r * 0.5), 10, 170, (200, 84, 100, 255), max(1, round(r * 0.12)))


def suelo():
    """Alfombra redonda de pelo corto, gris oscuro, con ribete rojo y un mando tejido en el centro."""
    m = Modelo("suelo", (0, 0, 0), detalle=2)
    n = 176
    im, d = lienzo(n, n)
    c = n * SUAVE / 2
    lugar = lambda r: (c - r * c, c - r * c, c + r * c, c + r * c)
    d.ellipse(lugar(0.99), fill=(30, 31, 34, 255))
    d.ellipse(lugar(0.93), fill=(*ROJO, 255))
    d.ellipse(lugar(0.905), fill=(56, 58, 64, 255))
    d.ellipse(lugar(0.80), outline=(84, 87, 95, 255), width=2 * SUAVE)
    mando(d, c, c - 3 * SUAVE, 24 * SUAVE, (92, 95, 104, 255), (56, 58, 64, 255))
    im = reducir(im)
    for i in range(n):  # pelo de la alfombra
        for j in range(n):
            q = im.getpixel((i, j))
            if q[3]:
                k = 0.9 + 0.2 * azar("pelo", i, j)
                im.putpixel((i, j), tuple(min(255, round(v * k)) for v in q[:3]) + (q[3],))
    m.lamina("dibujo", [im])
    m.caja(-22, 0.35, -22, 22, 0.4, 22, "dibujo", caras=("up",))
    return m


def juego():
    """Partida de plataformas clásica: una calvita que salta peines por un prado que pasa en capas."""
    fotos = []
    for f in range(16):
        im, d = lienzo(112, 44, (104, 186, 248, 255))
        n, t = SUAVE, f / 16
        for i in range(-1, 4):  # nubes
            x = (i * 37 - t * 37 + 10) * n
            for dx, dy, q in ((0, 0, 3), (4, -1.6, 4), (8.5, 0, 3.2)):
                d.ellipse((x + (dx - q) * n, (9 + dy - q * 0.8) * n, x + (dx + q) * n, (9 + dy + q * 0.8) * n), fill=(255, 255, 255, 255))
        for color, vel, alto, ancho in (((110, 190, 120), 1, 13, 20), ((70, 160, 84), 2, 8, 14)):
            for i in range(-1, 6):
                x = (i * 28 - t * 28 * vel % 28) * n
                d.ellipse((x - ancho * n, (36 - alto) * n, x + ancho * n, (36 + alto) * n), fill=(*color, 255))
        d.rectangle((0, 35 * n, im.width, im.height), fill=(136, 88, 52, 255)), d.rectangle((0, 35 * n, im.width, 37 * n), fill=(96, 196, 76, 255))
        for i in range(-1, 9):
            x = (i * 14 - t * 28 % 14) * n
            d.rectangle((x + 3 * n, 39 * n, x + 6 * n, 40.4 * n), fill=(112, 70, 42, 255)), d.rectangle((x + 9 * n, 41.5 * n, x + 11 * n, 42.6 * n), fill=(112, 70, 42, 255))
        for i in range(-1, 5):
            x = (i * 28 - t * 28 + 20) * n
            d.rectangle((x, 29 * n, x + 8 * n, 31 * n), fill=(*ROJO, 255))
            for q in range(4):
                d.rectangle((x + q * 2.2 * n, 31 * n, x + (q * 2.2 + 1) * n, 35 * n), fill=(*ROJO, 255))
            d.ellipse((x + 12 * n, 17 * n, x + 15.4 * n, 21 * n), fill=(*AMARILLO, 255))
        # Salta justo cuando el peine pasa por debajo.
        falta = abs((t * 28 + 28 * 9 - 20 - 24 + 4) % 28 - 14)
        alto = 11 * max(0, math.sin((14 - falta) / 14 * math.pi / 2)) ** 2
        calvita(d, 28 * n, (29.5 - alto) * n, 5.2 * n)
        for q in range(3):
            x, y = (5 + q * 6) * n, 4.4 * n
            d.ellipse((x - 2.2 * n, y - 1.7 * n, x + 0.2 * n, y + 0.7 * n), fill=(*ROJO, 255)), d.ellipse((x - 0.2 * n, y - 1.7 * n, x + 2.2 * n, y + 0.7 * n), fill=(*ROJO, 255))
            d.polygon([(x - 2.1 * n, y), (x + 2.1 * n, y), (x, y + 2.6 * n)], fill=(*ROJO, 255))
        fotos.append(reducir(im))
    return fotos


def charla_directo():
    """El chat del directo, que va subiendo."""
    fotos = []
    for f in range(12):
        im, d = lienzo(26, 44, (24, 25, 28, 255))
        n = SUAVE
        d.rectangle((0, 0, im.width, 5 * n), fill=(44, 46, 52, 255)), d.ellipse((2 * n, 1.4 * n, 4.4 * n, 3.8 * n), fill=(255, 80, 100, 255))
        for q in range(-1, 8):
            k = (q + f // 2) % 6
            y = (40 - q * 6 - (f % 2) * 3) * n
            if y < 6 * n:
                continue
            c = (*(ROJO, AZUL, VERDE, AMARILLO, ACERO, (226, 130, 60))[k], 255)
            d.ellipse((2 * n, y, 5 * n, y + 3 * n), fill=c), d.rounded_rectangle((6.4 * n, y + 0.4 * n, (12 + 11 * azar("ch", k)) * n, y + 2.4 * n), n, fill=(210, 206, 230, 255))
        fotos.append(reducir(im))
    return fotos


def ventilador():
    fotos = []
    for f in range(8):
        im, d = lienzo(16, 48, (18, 18, 20, 255))
        n = SUAVE
        for v in range(3):
            cx, cy = 8 * n, (8 + 16 * v) * n
            d.ellipse((cx - 6.8 * n, cy - 6.8 * n, cx + 6.8 * n, cy + 6.8 * n), fill=(66, 16, 18, 255), outline=(236, 52, 48, 255), width=round(1.3 * n))
            for q in range(5):
                a = math.radians(q * 72 + f * 9)
                d.polygon([(cx, cy), (cx + 4.4 * n * math.cos(a), cy + 4.4 * n * math.sin(a)), (cx + 4.4 * n * math.cos(a + 0.75), cy + 4.4 * n * math.sin(a + 0.75))], fill=(150, 40, 38, 255))
            d.ellipse((cx - 1.6 * n, cy - 1.6 * n, cx + 1.6 * n, cy + 1.6 * n), fill=(26, 26, 28, 255))
        fotos.append(reducir(im))
    return fotos


def poster(cual):
    """Láminas enmarcadas: el castillo, el jefe calvo con corona y la nave de la recreativa."""
    n = SUAVE
    im, d = lienzo(30, 40, (18, 18, 20, 255))
    if cual == "castillo":
        d.rectangle((2 * n, 2 * n, 28 * n, 38 * n), fill=(236, 150, 70, 255)), d.rectangle((2 * n, 2 * n, 28 * n, 14 * n), fill=(200, 84, 60, 255)), d.ellipse((9 * n, 7 * n, 21 * n, 19 * n), fill=(252, 226, 150, 255))
        for x, w, y in ((7, 4, 17), (13, 4, 12), (19, 4, 17), (8, 14, 22)):
            d.rectangle((x * n, y * n, (x + w) * n, 32 * n), fill=(44, 34, 44, 255))
            for q in range(0, w, 2):
                d.rectangle(((x + q) * n, (y - 1.4) * n, (x + q + 1) * n, y * n), fill=(44, 34, 44, 255))
        d.rectangle((13.4 * n, 26 * n, 16.6 * n, 32 * n), fill=(252, 200, 90, 255)), d.rectangle((2 * n, 31 * n, 28 * n, 38 * n), fill=(30, 54, 44, 255))
    elif cual == "jefe":
        d.rectangle((2 * n, 2 * n, 28 * n, 38 * n), fill=(*ROJO, 255))
        for q in range(12):
            a = math.radians(q * 30)
            d.polygon([(15 * n, 21 * n), ((15 + 30 * math.cos(a)) * n, (21 + 30 * math.sin(a)) * n), ((15 + 30 * math.cos(a + 0.26)) * n, (21 + 30 * math.sin(a + 0.26)) * n)], fill=(178, 32, 34, 255))
        d.rectangle((0, 0, 30 * n, 2 * n), fill=(18, 18, 20, 255)), d.rectangle((0, 38 * n, 30 * n, 40 * n), fill=(18, 18, 20, 255)), d.rectangle((0, 0, 2 * n, 40 * n), fill=(18, 18, 20, 255)), d.rectangle((28 * n, 0, 30 * n, 40 * n), fill=(18, 18, 20, 255))
        calvita(d, 15 * n, 22 * n, 8.4 * n)
        d.polygon([(8.6 * n, 16 * n), (8 * n, 8.6 * n), (11.6 * n, 12 * n), (15 * n, 7 * n), (18.4 * n, 12 * n), (22 * n, 8.6 * n), (21.4 * n, 16 * n)], fill=(*AMARILLO, 255))
    else:
        d.rectangle((2 * n, 2 * n, 28 * n, 38 * n), fill=(16, 26, 58, 255))
        for k in range(30):
            x, y = 3 + 24 * azar("px", k), 3 + 34 * azar("py", k)
            d.rectangle((x * n, y * n, (x + 0.7) * n, (y + 0.7) * n), fill=(230, 236, 255, 255))
        d.ellipse((16 * n, 5 * n, 25 * n, 14 * n), fill=(224, 120, 60, 255)), d.ellipse((13.4 * n, 8.6 * n, 27.6 * n, 10.6 * n), outline=(250, 210, 150, 255), width=n // 2)
        d.polygon([(11 * n, 15 * n), (15 * n, 27 * n), (7 * n, 27 * n)], fill=(226, 230, 236, 255)), d.polygon([(7.6 * n, 23 * n), (4 * n, 29 * n), (8 * n, 27 * n)], fill=(*ROJO, 255)), d.polygon([(14.4 * n, 23 * n), (18 * n, 29 * n), (14 * n, 27 * n)], fill=(*ROJO, 255))
        d.ellipse((9.6 * n, 19 * n, 12.4 * n, 22 * n), fill=(90, 180, 240, 255)), d.polygon([(8.6 * n, 27 * n), (13.4 * n, 27 * n), (11 * n, 34 * n)], fill=(*AMARILLO, 255))
    return reducir(im)


def escritorio():
    """Su puesto: mesa de nogal, pantalla curva, chat del directo, torre, micrófono, pósters y balda."""
    m = Modelo("escritorio", (0, 20, 0), detalle=2)
    negro, gris = liso(CARBON, 0.02, 0.92), liso(CARBON2, 0.02, 0.92)
    # Panel de pared con el canto de nogal y una tira de luz verde por arriba.
    m.caja(-22, 0, 6.6, 22, 41, 7.4, lambda p: por(CARBON, 1.12 if p.cara == "north" and p.i % 11 == 0 else 1.0 + 0.05 * azar(p.i, p.j)), detalle=1)
    m.par(21.8, 0, 6.2, 22.8, 41.6, 7.8, nogal).caja(-22.8, 41, 6.2, 22.8, 42, 7.8, nogal).caja(-21.6, 40.6, 6.3, 21.6, 41, 6.6, liso(VERDE, 0, 1), luz=15)
    for nombre, x in (("castillo", -20.4), ("jefe", -10.2), ("nave", 0.0)):
        m.lamina(nombre, [poster(nombre)])
        m.caja(x, 28.4, 6.3, x + 8.6, 39.8, 6.6, liso((18, 18, 20), 0)).caja(x, 28.4, 6.26, x + 8.6, 39.8, 6.29, nombre, luz=6, caras=("north",))
    # Balda: planta, trofeo y una consola antigua con su cartucho.
    m.caja(9.4, 30.4, 2.6, 21.2, 31.3, 6.6, nogal)
    m.caja(10.0, 31.3, 3.4, 12.8, 33.4, 6.0, liso((206, 110, 72), 0.02, 0.92))
    m.lamina("hoja", [hoja_hiedra()]).lamina("hoja2", [hoja_hiedra(1)])
    for k in range(12):
        hiedra(m, 11.4 + 3.6 * (azar("ex", k) - 0.5), 33.4 + 3.0 * azar("ey", k), 4.4 + 2.2 * (azar("ez", k) - 0.5), 300 + k, 2.8)
    for k in range(5):
        hiedra(m, 9.8 + 0.5 * azar("ew", k), 32 - 1.8 * k, 2.4, 330 + k, 2.6)
    oro = brillo(ORO, (255, 252, 220), 0.6)
    m.caja(13.8, 31.3, 3.8, 15.8, 32.0, 5.8, liso((30, 30, 34))).caja(14.5, 32, 4.5, 15.1, 33.2, 5.1, oro).caja(13.6, 33.2, 3.8, 16.0, 35.4, 5.8, oro).caja(13.0, 33.8, 4.5, 16.6, 34.9, 5.1, oro)
    m.caja(16.9, 31.3, 3.2, 21.0, 32.7, 6.2, liso((188, 186, 178), 0.02, 0.92)).caja(16.9, 31.3, 3.1, 21.0, 31.8, 3.3, liso((96, 94, 92), 0.02)).caja(18.0, 32.6, 4.2, 19.9, 34.4, 4.9, liso((120, 120, 124), 0.02, 0.9)).caja(18.3, 33.2, 4.12, 19.6, 34.1, 4.2, ROJO)
    # Mesa de nogal con patas de acero negro.
    m.caja(-21, 11.2, -7, 21, 12.4, 6.4, nogal)
    for x in (-19.4, 18):
        m.caja(x, 0, -5.8, x + 1.4, 11.2, -4.4, negro).caja(x, 0, 4.4, x + 1.4, 11.2, 5.8, negro).caja(x, 0, -6.4, x + 1.4, 1, 6.2, negro)
    # Alfombrilla con pespunte rojo, teclado con las teclas de andar en rojo, y ratón.
    m.caja(-11.4, 12.4, -6.4, 9, 12.55, -0.6, lambda p: ROJO if p.borde and p.cara == "up" else (24, 24, 27))
    wasd = {(4, 1), (3, 3), (5, 3), (4, 3)}

    def tecla(p):
        if p.cara != "up" or p.i % 2 or p.j % 2 == 0:
            return (28, 28, 31)
        return ROJO if (p.i // 2, p.j) in wasd else (86, 88, 96)

    m.caja(-8.6, 12.55, -5.2, 2.6, 13.3, -1.6, tecla).caja(5, 12.55, -4.6, 6.8, 13.4, -1.8, liso((30, 30, 34))).caja(5.7, 13.35, -4.2, 6.1, 13.5, -3.2, liso(ROJO, 0, 1), luz=10)
    # Pantalla curva: tres tramos de la misma partida, y el chat al lado.
    m.lamina("juego", juego(), [(i, 2) for i in range(16)]).lamina("chat", charla_directo(), [(i, 7) for i in range(12)])
    m.caja(-4.4, 12.4, 2.0, 1.4, 12.9, 5, negro).caja(-2.1, 12.8, 3.6, -0.9, 18, 4.6, negro)
    for x0, x1, g, c, u0, u1 in ((-6.5, 3.5, 0, 0, 4.9, 11.1), (3.4, 11.6, -16, 3.5, 0, 4.9), (-14.6, -6.4, 16, -6.5, 11.1, 16)):
        eje = (c, 20, 3)
        m.caja(x0, 14.6, 2.7, x1, 27.6, 3.6, negro, (0, g, 0), eje).caja(x0 + 0.1, 15.1, 2.6, x1 - 0.1, 27.1, 2.68, "juego", (0, g, 0), eje, luz=15, caras=("north",), sombra=False, trozo=(u0, 0, u1, 16))
    m.caja(-20.2, 14.2, 1.4, -14.6, 25.6, 2.2, negro, (0, 24, 0), (-17.4, 20, 1.8)).caja(-19.9, 14.5, 1.3, -14.9, 25.3, 1.38, "chat", (0, 24, 0), (-17.4, 20, 1.8), luz=15, caras=("north",), sombra=False)
    m.caja(-18, 12.4, 1.2, -16.8, 14.4, 2.4, negro)
    # Torre negra con tres ventiladores rojos.
    m.lamina("aire", ventilador(), [(i, 2) for i in range(8)])
    m.caja(13.8, 12.4, -4.6, 19.6, 25.6, 4.6, negro).caja(14.2, 13, -4.72, 19.2, 25.2, -4.66, "aire", luz=13, caras=("north",), sombra=False).caja(13.7, 13, -4.2, 13.76, 25, 4.2, brillo((52, 26, 28), (150, 60, 60), 0.6), luz=5, caras=("west",))
    # Micrófono con brazo, lata de refresco y taza.
    m.caja(9.6, 12.4, 0.8, 11, 13.2, 2.2, negro).caja(10.0, 13, 1.2, 10.5, 21, 1.7, gris, (-16, 0, 0), (10.2, 13, 1.4)).caja(9.0, 19.6, -5.2, 9.5, 20.1, -0.6, gris, (0, 14, 0), (10.2, 20, -0.6))
    m.caja(8.2, 17.2, -6.4, 9.8, 20.2, -4.8, liso((28, 28, 31), 0.08)).caja(8.1, 18.3, -6.5, 9.9, 18.7, -4.7, liso(ACERO))
    m.caja(-13.6, 12.4, -4.4, -11.8, 15.6, -2.6, lambda p: (236, 236, 236) if abs(p.y - 14 - (p.i % 4) * 0.2) < 0.4 else ROJO).caja(-13.5, 15.5, -4.3, -11.9, 15.8, -2.7, ACERO)
    m.caja(-17.4, 12.4, -5.4, -14.8, 15.2, -2.8, liso((236, 232, 224), 0.01, 0.94)).caja(-17.0, 15.1, -5.0, -15.2, 15.25, -3.2, (70, 42, 28)).caja(-18.2, 13.1, -4.4, -17.3, 14.6, -3.8, liso((236, 232, 224)))
    return m


def silla():
    """Silla de carreras negra y roja: respaldo alto con alas, reposabrazos y ruedas."""
    m = Modelo("silla", (0, 14, 0), detalle=2)
    negro, rojo, plastico = cuero((40, 41, 46)), cuero(ROJO), liso((26, 26, 29), 0.02, 0.92)
    for k in range(5):
        g = (0, k * 72, 0)
        m.caja(-0.7, 0.9, 0, 0.7, 2.0, 5.8, plastico, g, (0, 1, 0)).caja(-0.7, 0, 4.8, 0.7, 1.2, 6.2, liso(CARBON2), g, (0, 1, 0))
    m.caja(-0.7, 1.8, -0.7, 0.7, 7.4, 0.7, METAL).caja(-1.4, 3.6, -1.4, 1.4, 6.4, 1.4, plastico)
    m.caja(-4.8, 7.2, -5, 4.8, 9.0, 4.8, negro).caja(-3.2, 8.9, -5.1, 3.2, 9.4, 4.4, negro).par(4.0, 8.4, -4.8, 5.4, 10.2, 4.2, rojo, (0, 0, -10))
    e = (0, 9, 4.2)
    f = lambda x0, y0, z0, x1, y1, z1, q: m.caja(x0, y0, z0, x1, y1, z1, q, (-9, 0, 0), e)
    f(-3.6, 8.8, 4.0, 3.6, 25, 5.8, negro), f(-1.0, 9.6, 3.7, 1.0, 21, 4.1, rojo), f(-2.9, 25, 4.0, 2.9, 29.4, 5.6, negro), f(-2.4, 10, 3.2, 2.4, 13.6, 4.2, cuero((52, 53, 60))), f(-2.0, 25.6, 3.3, 2.0, 28, 4.2, rojo)
    f(-0.6, 9.6, 5.7, 0.6, 28.8, 5.95, rojo)
    for s in (1, -1):
        m.caja(s * 3.2, 11, 2.9, s * 5.2, 24, 4.6, negro, (-9, 16 * s, 0), (s * 3.4, 9, 4.2)).caja(s * 4.5, 12, 2.7, s * 5.3, 23, 3.1, rojo, (-9, 16 * s, 0), (s * 3.4, 9, 4.2))
        m.caja(s * 5.2, 8.0, -0.6, s * 6.0, 13, 0.6, plastico).caja(s * 4.8, 12.8, -3.2, s * 6.6, 13.8, 3.0, plastico)
    return m


def recreativa():
    """Máquina recreativa con su partida en marcha."""
    m = Modelo("recreativa", (0, 16, 0), detalle=2)
    oscuro = liso((28, 28, 32), 0.02, 0.94)

    def lado(p):
        """Costado clásico: azul con tres franjas en diagonal y el canto amarillo."""
        if p.cara not in ("east", "west"):
            return AMARILLO
        k = p.y - p.z * 0.9 - 12
        return next((c for a, c in ((0, ROJO), (2.4, (238, 122, 40)), (4.8, AMARILLO)) if a < k < a + 1.9), (34, 70, 150))

    for s in (1, -1):
        m.caja(s * 6.6, 0, -3.6, s * 7.6, 31, 6, lado).caja(s * 6.6, 9, -6.6, s * 7.6, 14.6, -3.6, lado).caja(s * 6.6, 26.4, -5.6, s * 7.6, 31, -3.6, lado)
    m.caja(-6.6, 0, -2.8, 6.6, 12, 6, oscuro).caja(-6.6, 12, 1, 6.6, 31, 6, oscuro).caja(-6.6, 0, -3.0, 6.6, 1.2, -2.7, liso(ACERO))
    m.par(1.2, 3.6, -3.1, 4.4, 8.6, -2.7, liso(ACERO, 0.03)).par(2.4, 6.8, -3.3, 3.2, 8, -3.0, liso((236, 80, 50), 0, 1), luz=10)
    # Mandos.
    m.caja(-6.6, 11.4, -6.4, 6.6, 12.6, 0.6, liso((36, 37, 42), 0.02, 0.95), (-10, 0, 0), (0, 12, -3))
    m.caja(3.4, 12.2, -3.6, 3.9, 14.6, -3.1, METAL).caja(2.9, 14.4, -4.1, 4.4, 15.9, -2.6, brillo((220, 40, 40), fuerza=0.7))
    for i, c in enumerate((ROJO, AMARILLO, AZUL, (236, 236, 236))):
        m.caja(-1.0 - i % 2 * 2.2 - i // 2 * 0.6, 12.3 - (i // 2) * 0.35, -2.4 - (i // 2) * 2, 0.4 - i % 2 * 2.2 - i // 2 * 0.6, 13.0 - (i // 2) * 0.35, -1.0 - (i // 2) * 2, liso(c, 0, 1), luz=12)
    # Pantalla: naves con forma de peine contra una calvita.
    fotos = []
    for f in range(8):
        im, d = lienzo(52, 48, (4, 6, 12, 255))
        n = SUAVE
        for k in range(26):
            x, y = azar("sx", k) * 52, (azar("sy", k) * 48 + f * 6) % 48
            d.rectangle((x * n, y * n, (x + 0.8) * n, (y + 0.8) * n), fill=(210, 214, 230, 255))
        for j in range(2):
            for i in range(4):
                x, y = (6 + i * 11 + 3 * math.sin(f / 8 * math.tau)) * n, (6 + j * 8) * n
                c = ((96, 230, 96), (240, 90, 80))[j] + (255,)
                d.rectangle((x, y, x + 7 * n, y + 2 * n), fill=c)
                for q in range(4):
                    d.rectangle((x + q * 2 * n, y + 2 * n, x + (q * 2 + 1) * n, y + (4 + (f // 2 + q) % 2) * n), fill=c)
        x = (26 + 10 * math.sin(f / 8 * math.tau + 1)) * n
        calvita(d, x, 41 * n, 4.6 * n)
        d.rounded_rectangle((x - 0.7 * n, (33 - f * 3) * n, x + 0.7 * n, (36 - f * 3) * n), n // 2, fill=(255, 255, 255, 255))
        fotos.append(reducir(im))
    m.lamina("naves", fotos, [(i, 4) for i in range(8)])
    m.caja(-6.6, 13.4, 0.4, 6.6, 25.8, 0.9, "naves", (-12, 0, 0), (0, 13.4, 0.6), luz=15, caras=("north",), sombra=False)
    im, d = lienzo(52, 18)
    d.rectangle((0, 0, im.width, im.height), fill=(*ROJO, 255)), d.rectangle((0, 13.6 * SUAVE, im.width, 15.2 * SUAVE), fill=(*AMARILLO, 255)), d.rectangle((0, 15.2 * SUAVE, im.width, im.height), fill=(238, 122, 40, 255))
    mando(d, 26 * SUAVE, 6 * SUAVE, 5.4 * SUAVE, (255, 255, 255, 255), (*ROJO, 255))
    m.lamina("frontal", [reducir(im)])
    m.caja(-6.6, 26.6, -5.4, 6.6, 30.8, 1, oscuro).caja(-6.6, 26.6, -5.5, 6.6, 30.8, -5.42, "frontal", luz=15, caras=("north",), sombra=False)
    return m


def hoja_hiedra(tono=0.0):
    c = {"o": por((38, 112, 70), 1 - tono * 0.2), "a": mezcla((84, 176, 92), (54, 140, 86), tono), "b": mezcla((128, 214, 116), (88, 176, 104), tono), "v": (176, 236, 150)}
    return dibujo([".....o......", "....obo.....", "....obvo....", ".oo.obvao...", "obaooavaooo.", "obbavavabbao", ".oabbvvbbaao", "..oaavvaaoo.", "oabbavvabao.", "obaaoovoaao.", ".ooo.ovo.o..", "......o....."], {k: entero(v)[:3] for k, v in c.items()})


def hiedra(m, x, y, z, k, tamano=3.6):
    """Una hoja suelta, girada a su aire."""
    a, b = azar("ha", k), azar("hb", k)
    s = tamano * (0.75 + 0.5 * a) / 2
    m.caja(x - s, y - s, z, x + s, y + s, z + 0.04, ("hoja", "hoja2")[k % 2], (34 * (a - 0.5), 60 * (b - 0.5), 360 * azar("hc", k)), caras=DOS)


def redonda(m, x, y0, z, y1, radio, pinta):
    """Un disco hecho con cuatro cajas giradas."""
    w = radio * math.tan(math.pi / 8)
    for i in range(4):
        m.caja(x - radio, y0 + i * 0.01, z - w, x + radio, y1 + i * 0.01, z + w, pinta, (0, i * 45, 0), (x, y0, z))


def descanso():
    """Puf redondo con un mando encima y una nevera de refrescos."""
    m = Modelo("descanso", (0, 8, 0), detalle=2)
    t = tela((70, 78, 92), (52, 58, 70), 0.3)
    for y0, y1, r, z in ((0, 1.6, 6.2, 0), (1.4, 3.6, 7.2, 0), (3.4, 5.2, 6.9, 0.2), (5.0, 6.2, 5.8, 0.6)):
        redonda(m, 7.4, y0, z, y1, r, t)
    for y0, y1, r in ((6.0, 7.8, 4.6), (7.6, 9.4, 3.8), (9.2, 10.4, 2.6)):
        redonda(m, 7.4, y0, 3.2, y1, r, t)
    m.caja(5.4, 6.5, -3.4, 9.4, 7.3, -1.2, liso((30, 30, 34), 0.02, 0.9), (0, 18, 0))
    m.caja(4.9, 6.2, -4.2, 6.1, 7.2, -2.2, liso((30, 30, 34), 0.02, 0.9), (0, 18, 0), (7.4, 7, -2.3)).caja(8.7, 6.2, -4.2, 9.9, 7.2, -2.2, liso((30, 30, 34), 0.02, 0.9), (0, 18, 0), (7.4, 7, -2.3))
    m.caja(6.0, 7.25, -2.7, 6.6, 7.5, -2.1, liso(ROJO, 0, 1), (0, 18, 0), (7.4, 7, -2.3)).caja(8.2, 7.25, -2.7, 8.8, 7.5, -2.1, liso(AZUL, 0, 1), (0, 18, 0), (7.4, 7, -2.3))
    # Nevera con la puerta de cristal iluminada.
    casco = liso((34, 35, 39), 0.02, 0.95)
    m.caja(-12.6, 0, -4, -2.6, 15.4, 5, casco).caja(-13, 15.2, -4.4, -2.2, 16.2, 5.2, nogal)
    im, d = lienzo(36, 54, (196, 214, 226, 255))
    n = SUAVE
    for j in range(3):
        d.rectangle((0, (16 + 17 * j) * n, im.width, (17.4 + 17 * j) * n), fill=(120, 134, 146, 255))
        for i in range(5):
            x, y = (3 + i * 6.6) * n, (5 + 17 * j) * n
            d.rounded_rectangle((x, y, x + 4.6 * n, y + 11 * n), n, fill=(*(ROJO, AZUL, (40, 150, 74), (236, 128, 40), (30, 30, 34))[int(azar("lata", i, j) * 4.99)], 255)), d.rectangle((x + n, y + 3.4 * n, x + 3.6 * n, y + 7 * n), fill=(255, 255, 255, 230))
    m.lamina("latas", [reducir(im)])
    m.caja(-12, 1, -4.1, -3.2, 14.2, -4.02, "latas", luz=15, caras=("north",), sombra=False).caja(-3.6, 5, -4.7, -3.1, 10, -4.1, METAL)
    # Encima, una pila de juegos y un cactus.
    for i, c in enumerate(((36, 92, 176), (40, 140, 70), ROJO, (232, 232, 228))):
        m.caja(-11.8, 16.2 + i * 0.7, -2.6, -7.2, 16.85 + i * 0.7, 2.6, liso(c, 0.01, 0.9), (0, (i * 37) % 14 - 7, 0))
    m.caja(-6, 16.2, -1, -3.6, 18, 1.4, liso((226, 120, 90))).caja(-5.5, 18, -0.5, -4.1, 21.4, 0.9, lambda p: (70, 160, 100) if p.i % 2 else (104, 196, 122)).caja(-5.1, 21.4, -0.1, -4.5, 22, 0.5, (236, 90, 110))
    return m


def main():
    piezas = [cabeza(), melena(), torso(), brazo("derecho"), brazo("izquierdo"), pierna("derecha"), pierna("izquierda"), brillito(), regalo(), suelo(), escritorio(), silla(), recreativa(), descanso()]
    for m in piezas:
        print(m.nombre, *m.escribir())
    ejes = {m.nombre: list(m.eje) for m in piezas}
    (RES.parent.parent / "calvoscraft/ivy.json").write_text(json.dumps(ejes) + "\n")


if __name__ == "__main__":
    main()
