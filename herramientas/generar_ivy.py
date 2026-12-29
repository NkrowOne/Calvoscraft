#!/usr/bin/env python3
"""Modelos de Ivy y de su rincón de la plaza, con sus texturas.

Ivy es la del bot (melena verde larga, ojos verdes, pecas, cascos al cuello y sudadera morada) dibujada al estilo anime:
colores planos con dos sombras, ojos grandes y el pelo por mechones acabados en punta.
La acompaña Brillito, una calva voladora. Los ejes de giro van a calvoscraft/ivy.json, que es de donde los lee el juego.
"""
import json
import math

from PIL import Image, ImageDraw, ImageFilter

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


def piernas():
    m = Modelo("piernas", (0, 0, 0), detalle=3)
    media = lambda p: mezcla(MEDIAS, (100, 92, 128), 0.5) if p.cara == "north" and p.i in (1, 2) else MEDIAS
    for s in (1, -1):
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


# --- El rincón --------------------------------------------------------------------------------------

def alfombra():
    n = 96
    im = Image.new("RGBA", (n, n))
    luz = Image.new("RGBA", (n, n))
    for i in range(n):
        for j in range(n):
            x, y = i - n / 2 + 0.5, j - n / 2 + 0.5
            r, a = math.hypot(x, y) / (n / 2), math.atan2(y, x)
            if r > 1:
                continue
            g = 0.95 + 0.08 * azar(i, j)
            if r > 0.93:
                c = MORADO2 if int((a + 4) * 40) % 2 else (206, 196, 204)  # flecos
            elif 0.86 < r <= 0.9:
                luz.putpixel((i, j), (*MENTA, 255))
                c = MENTA
            elif r > 0.62:
                c = (74, 56, 92)
                # Corona de hojas de hiedra.
                k = (a / math.tau * 14) % 1 - 0.5
                d = r - 0.74
                if abs(d) < 0.09 and abs(k) < 0.34 - abs(d) * 2.6:
                    c = (44, 112, 66) if abs(k) < 0.04 else (72, 148, 80)
                elif abs(d - 0.02 * math.sin(a * 14)) < 0.012:
                    c = HOJA2
            elif 0.59 < r:
                c = (206, 166, 84)
            else:
                c = (110, 82, 122) if (int((x + y) // 6) + int((x - y) // 6)) % 2 else (102, 75, 114)
            im.putpixel((i, j), tuple(round(min(255, v * g)) for v in c) + (255,))
    m = Modelo("alfombra", (0, 0, 0))
    m.caja(-24, 0, -24, 24, 0.3, 24, "suelo", caras=("up",)).caja(-24, 0.3, -24, 24, 0.34, 24, "luz", caras=("up",), luz=15, sombra=False)
    m.lamina("suelo", [im]).lamina("luz", [luz])
    return m


def hoja_plana():
    return dibujo(["...aa...", ".a.ab.a.", "aabaabaa", "abaabaab", ".aabbaa.", "..abba..", "...bb...", "...b...."], {"a": HOJA, "b": HOJA2})


def neon():
    """«Ivy» en letra ligada, como un tubo de luz doblado a mano, con su resplandor y una hojita por punto."""
    k = 4
    ancho, alto = 96 * k, 45 * k
    trazos = [
        [(17, 11), (22, 6), (31, 7), (35, 10)], [(27, 8), (26, 18), (22, 28), (21, 36)], [(12, 35), (17, 39), (27, 38), (32, 34)],
        [(32, 34), (37, 30), (38, 24), (40, 19)], [(40, 19), (42, 27), (43, 32), (46, 36)], [(46, 36), (52, 31), (54, 24), (55, 19)], [(55, 19), (60, 23), (63, 23), (66, 19)],
        [(66, 19), (64, 28), (68, 35), (74, 30)], [(74, 30), (78, 26), (79, 22), (80, 19)], [(80, 19), (79, 30), (76, 44), (66, 42)], [(66, 42), (61, 40), (70, 34), (88, 31)],
    ]
    puntos = []
    for a, b, c, d in trazos:
        for i in range(61):
            t = i / 60
            puntos.append(tuple(k * ((1 - t) ** 3 * a[q] + 3 * (1 - t) ** 2 * t * b[q] + 3 * (1 - t) * t * t * c[q] + t ** 3 * d[q]) for q in (0, 1)))

    def capa(radio):
        im = Image.new("L", (ancho, alto))
        d = ImageDraw.Draw(im)
        for x, y in puntos:
            d.ellipse((x - radio * k, y - radio * k, x + radio * k, y + radio * k), fill=255)
        return im

    im = Image.new("RGBA", (ancho, alto))
    for mascara, color, fuerza in ((capa(3.0).filter(ImageFilter.GaussianBlur(3.2 * k)), (60, 240, 190), 0.95), (capa(1.9), (96, 255, 206), 1), (capa(0.85), (255, 255, 255), 1)):
        im.alpha_composite(Image.merge("RGBA", (*(Image.new("L", im.size, v) for v in color), mascara.point(lambda v: round(v * fuerza)))))
    borde = Image.new("RGBA", im.size)
    d = ImageDraw.Draw(borde)
    d.rounded_rectangle((2.5 * k, 2.5 * k, ancho - 2.5 * k, alto - 2.5 * k), 5 * k, outline=(255, 130, 214, 255), width=round(1.3 * k))
    im = Image.alpha_composite(Image.alpha_composite(borde.filter(ImageFilter.GaussianBlur(2 * k)), borde), im)
    return im.resize((96, 45), Image.Resampling.LANCZOS)


def arco():
    """Marco con hiedra y el nombre en neón."""
    m = Modelo("arco", (0, 20, 0), detalle=1)
    madera = lambda p: por((236, 232, 240), 0.95 + 0.07 * azar(p.i // 2, p.j, p.cara))
    m.par(17.0, 0, -1, 18.8, 38, 1, madera).caja(-18.8, 38, -1, 18.8, 39.8, 1, madera).par(15.8, 0, -2, 20.0, 1.2, 2, NEGRO)
    # Rótulo de neón: el nombre a mano sobre una tabla oscura, igual por los dos lados.
    m.caja(-12, 25.8, -0.4, 12, 37, 0.4, lambda p: None if (p.cara in ("north", "south") and p.borde and (p.i in (0, p.w - 1)) and (p.j in (0, p.h - 1))) else (48, 34, 66))
    m.par(8.6, 36.8, -0.3, 9.2, 38.2, 0.3, METAL)
    m.lamina("neon", [neon()])
    m.caja(-12, 25.8, -0.65, 12, 37, -0.6, "neon", luz=15, caras=("north",), sombra=False).caja(-12, 25.8, 0.6, 12, 37, 0.65, "neon", luz=15, caras=("south",), sombra=False)
    # Hiedra que trepa por los postes y cuelga del travesaño.
    for s in (1, -1):
        for k in range(13 if s == 1 else 7):
            a = azar("h", s, k)
            y = 1.0 + k * 2.7
            m.caja(s * 17.9 - 2.4 + a * 2 - 1, y, -1.3 - a, s * 17.9 + 2.4 + a * 2 - 1, y + 4.8, -1.25 - a, "hoja", (20 * a, 40 * (a - 0.5), 120 * (a - 0.5)), caras=("north", "south"))
            if k % 2:
                m.caja(s * 17.9 - 2.4, y, 1.2 + a, s * 17.9 + 2.4, y + 4.8, 1.25 + a, "hoja", (-18 * a, 0, 90 * (a - 0.5)), caras=("north", "south"))
    for k in range(14):
        x = 17.5 - k * 2.7
        tira = 4 if k == 0 else 3 if k in (1, 12) else 5 if k == 13 else 1
        for q in range(tira):
            a = azar("t", k, q)
            y = 37.0 - q * 3.0
            m.caja(x - 2.4, y, -1.5 - a, x + 2.4, y + 4.8, -1.45 - a, "hoja", (24 * (a - 0.5), 50 * (a - 0.5), 100 * (a - 0.5)), caras=("north", "south"))
        if k % 3 == 0:
            m.caja(x - 2.4, 38.6, 1.1, x + 2.4, 43.4, 1.15, "hoja", (-50, 0, 180 + 60 * azar(k)), caras=("north", "south"))
            m.caja(x - 2.4, 36.6, 1.3, x + 2.4, 41.4, 1.35, "hoja", (10, 0, 90 * azar(k)), caras=("north", "south"))
    m.lamina("hoja", [hoja_plana()])
    return m


def mesa():
    """Su mesa de directo: monitor con un calvo que bota, teclado, taza y maceta."""
    m = Modelo("mesa", (0, 16, 0), detalle=1)
    tabla = lambda p: por((206, 166, 124), 0.92 + 0.1 * azar(p.j // 1, round(p.lado / 5)))
    m.caja(-15, 14.4, -7, 15, 16, 7, tabla).caja(-15, 14.0, -7.1, 15, 14.5, -6.7, liso(MENTA, 0.01, 1), luz=15)
    m.par(12.6, 0, -5.6, 14, 14.4, -4.2, NEGRO).par(12.6, 0, 4.2, 14, 14.4, 5.6, NEGRO).par(12.8, 1.5, -5, 13.8, 2.7, 5, NEGRO)
    # Monitor.
    m.caja(-3, 16, 1.6, 3, 16.6, 5, NEGRO).caja(-0.8, 16.4, 3.4, 0.8, 21, 4.4, NEGRO).caja(-10.4, 18.4, 2.2, 10.4, 31, 3.6, liso((38, 36, 48)))
    m.caja(-9.8, 19.2, 2.1, 9.8, 30.4, 2.2, "pantalla", caras=("north",), luz=14, sombra=False)
    m.caja(-6, 22, 3.6, 6, 28, 3.9, MORADO).caja(-1.6, 23.4, 3.9, 1.6, 26.6, 4.0, ORO, luz=8)
    # Teclado de colores, ratón, taza de calvo y maceta.
    m.caja(-6.4, 16, -4.6, 4, 16.7, -1.2, lambda p: (NEGRO if (p.i % 2 or p.j % 2) and p.cara == "up" else [(255, 120, 170), MENTA, (130, 170, 255), ORO][p.i // 2 % 4]), luz=6, detalle=2)
    m.caja(6, 16, -4, 7.6, 16.8, -1.6, CREMA)
    m.caja(-12.4, 16, -3.6, -9.4, 19.4, -0.6, brillo((250, 206, 160), (255, 255, 255), 0.7)).caja(-9.5, 16.8, -2.6, -8.5, 18.8, -1.6, (250, 206, 160)).caja(-12, 19.3, -3.2, -9.8, 19.5, -1.0, (96, 58, 40))
    m.caja(10, 16, 0.6, 13.4, 18.8, 4, liso((226, 120, 90)))
    for k in range(7):
        a = azar("m", k)
        m.caja(9.6, 18, 2.2 + a, 14, 22.6, 2.25 + a, "hoja", (30 * (a - 0.5), 51 * k, 70 * (a - 0.5)), (11.7, 18, 2.3), caras=("north", "south"))
    # Silla de jugar, girada como si se acabara de levantar.
    g, c = (0, 32, 0), (2, 8, -15)
    f = lambda x0, y0, z0, x1, y1, z1, q, luz=0: m.caja(2 + x0, y0, -15 + z0, 2 + x1, y1, -15 + z1, q, g, c, luz=luz)
    cuero, lila = lambda p: por((46, 42, 56), 0.94 + 0.1 * azar(p.i, p.j)), tela(MORADO3, MORADO)
    f(-6, 0.6, -0.9, 6, 1.8, 0.9, NEGRO), f(-0.9, 0.6, -6, 0.9, 1.8, 6, NEGRO), f(-0.8, 1.8, -0.8, 0.8, 7.4, 0.8, METAL)
    f(-5, 7.4, -5, 5, 9.4, 5, cuero), f(-3, 9.2, -4.8, 3, 9.8, 4.6, lila)
    f(-4.6, 9.4, -6.6, 4.6, 24, -4.8, cuero), f(-2.6, 10.4, -4.9, 2.6, 23, -4.4, lila), f(-3.2, 23.6, -6.4, 3.2, 27.4, -4.6, cuero), f(-2, 24.4, -4.7, 2, 26.6, -4.2, ORO)
    f(-5.2, 12, -6.2, -4.5, 21, -4.4, liso(MENTA, 0.02, 1), 10), f(4.5, 12, -6.2, 5.2, 21, -4.4, liso(MENTA, 0.02, 1), 10)
    f(-6.4, 12.4, -4, -5, 13.4, 2.4, NEGRO), f(5, 12.4, -4, 6.4, 13.4, 2.4, NEGRO), f(-6, 9, -1.4, -5.2, 12.4, -0.4, NEGRO), f(5.2, 9, -1.4, 6, 12.4, -0.4, NEGRO)
    m.lamina("hoja", [hoja_plana()])
    fotos = []
    for f in range(12):
        im = Image.new("RGBA", (40, 23), (34, 26, 58, 255))
        for i in range(40):
            for j in range(23):
                if (i + j + f) % 10 == 0:
                    im.putpixel((i, j), (44, 34, 74, 255))
        for i in range(28):
            h = 2 + int(3 * abs(math.sin(i * 0.9 + f * math.tau / 12 * (1 + i % 3))))
            for j in range(h):
                im.putpixel((i, 22 - j), tuple(round(v) for v in mezcla(MENTA, (190, 110, 240), i / 28)) + (255,))
        for j in range(23):
            im.putpixel((28, j), (20, 16, 36, 255))
        for q in range(6):  # el chat sube
            largo = 3 + int(azar("chat", (q + f // 2) % 6) * 7)
            for i in range(largo):
                im.putpixel((30 + i, 20 - q * 3), ((255, 170, 200, 255), (*MENTA, 255), (150, 180, 255, 255))[(q + f // 2) % 6 % 3])
        cx, cy = 14, 10 - 3 * abs(math.sin(f / 12 * math.tau))
        for i in range(28):
            for j in range(19):
                d = math.hypot(i - cx + 0.5, j - cy + 0.5)
                if d < 5.2:
                    c = (250, 206, 160)
                    dx, dy = i - cx + 0.5, j - cy + 0.5
                    if 1.4 < abs(dx) < 2.6 and -1.6 < dy < 0.4 or abs(dx) < 2.2 and 1.8 < dy < 2.8:
                        c = (60, 40, 40)
                    elif -3.6 < dx < -1.4 and -4 < dy < -2.4:
                        c = (255, 255, 255)
                    im.putpixel((i, j), (*c, 255))
        fotos.append(im)
    m.lamina("pantalla", fotos, [(i, 3) for i in range(12)])
    return m


def main():
    piezas = [cabeza(), melena(), torso(), brazo("derecho"), brazo("izquierdo"), piernas(), brillito(), regalo(), alfombra(), arco(), mesa()]
    for m in piezas:
        print(m.nombre, *m.escribir())
    ejes = {m.nombre: list(m.eje) for m in piezas}
    (RES.parent.parent / "calvoscraft/ivy.json").write_text(json.dumps(ejes) + "\n")


if __name__ == "__main__":
    main()
