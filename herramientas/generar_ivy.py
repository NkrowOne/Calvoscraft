#!/usr/bin/env python3
"""Modelos de Ivy y de su zona de juego en la plaza, con sus texturas.

Ivy es la del bot (pelo verde larguísimo, ojos verdes, pecas, cascos al cuello y sudadera morada) con dos coletas.
Lleva las medidas de un jugador de brazos finos (cabeza de 8x8x8) y sus mismos píxeles, con la capa exterior, las coletas y los cascos en volumen.
Los ejes de giro van a calvoscraft/ivy.json, que es de donde los lee el juego.
"""
import json
import math

from PIL import Image, ImageDraw

from modelador import RES, Modelo, azar, dibujo, liso, mezcla, por

PIEL, PIEL2, RUBOR, PECA = (255, 226, 208), (250, 196, 178), (255, 150, 150), (226, 150, 124)
PELO0, PELO1, PELO2, PELO3 = (16, 100, 96), (30, 152, 126), (56, 196, 154), (188, 255, 222)
MORADO, MORADO2, MORADO3 = (166, 126, 196), (128, 92, 160), (196, 160, 222)
RIBETE = (72, 214, 154)
MENTA, ORO, CREMA, NEGRO, METAL = (92, 255, 200), (250, 204, 84), (244, 238, 226), (30, 30, 38), (88, 90, 104)
HOJA, HOJA2 = (92, 190, 84), (48, 132, 66)


def entero(c, alfa=255):
    return tuple(round(v) for v in c) + (alfa,)


# --- Pinturas ---------------------------------------------------------------------------------------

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


# --- Ivy, a medidas de Minecraft ----------------------------------------------------------------------

# Se mide en píxeles de skin: 32 de alto, con los pies en el 0. El juego dibuja a los jugadores algo más pequeños que un bloque por cada 16.
K = 0.9375
PELOS = (PELO0, PELO1, PELO2, mezcla(PELO2, PELO3, 0.45))
BANDAS = (1, 2, 1, 3, 2, 1, 2, 1, 0, 1, 3, 2)  # tono de cada columna de pelo
OSCURO, OSCURO2 = (34, 32, 42), (56, 54, 68)


def cubo(m, x0, y0, z0, x1, y1, z1, pinta, crece=0.0, giro=None, centro=None, **k):
    """Caja en píxeles de skin; crece la hincha como la capa exterior, sin cambiar sus píxeles."""
    x0, x1 = sorted((x0, x1))
    pix = tuple(max(1, round(q)) for q in (x1 - x0, y1 - y0, z1 - z0))
    e = lambda v: tuple(q * K for q in v)
    a, b = e((x0 - crece, y0 - crece, z0 - crece)), e((x1 + crece, y1 + crece, z1 + crece))
    m.caja(*a, *b, pinta, giro, e(centro) if centro else None, pix=pix, **k)


def pelo(columna=0, puntas=None):
    """Mechones de un píxel de ancho. puntas: hasta qué fila baja cada columna de cada cara; lo demás queda transparente."""
    def f(p):
        if puntas and p.cara in puntas and p.j >= puntas[p.cara][p.i % len(puntas[p.cara])]:
            return (0, 0, 0, 0)
        if p.cara == "down":
            return PELO0
        n = p.i + columna + {"north": 0, "east": 5, "west": 2, "south": 7, "up": 0, "down": 0}[p.cara]
        c = PELOS[BANDAS[n % len(BANDAS)]]
        if p.cara != "up" and p.j == 1 + n % 2 and BANDAS[n % len(BANDAS)] > 1:  # aro de brillo
            c = mezcla(c, PELO3, 0.55)
        return por(c, 0.86) if p.h > 4 and p.j >= p.h - 1 else c
    return f


def cara(ojos="abiertos", boca="sonrisa"):
    """Los 8x8 píxeles de delante de la cabeza."""
    pestana, iris, claro, blanco, gris = (30, 34, 38), (28, 140, 84), (104, 232, 132), (255, 255, 255), (214, 222, 228)
    im = Image.new("RGBA", (8, 8), (*PIEL, 255))
    p = lambda x, y, c: im.putpixel((x, y), entero(c))
    for x in range(8):
        for y in range(3):
            if y < 2 or x not in (2, 5):
                p(x, y, PELOS[BANDAS[x]] if y < 2 else PELOS[max(0, BANDAS[x] - 1)])
    for x, y in ((2, 2), (5, 2), (3, 3), (4, 3), (1, 3), (6, 3), (2, 3), (5, 3)):
        p(x, y, mezcla(PIEL, PIEL2, 0.8 if y == 2 else 0.35))
    for y in range(3, 8):  # patillas
        p(0, y, PELOS[1]), p(7, y, PELOS[1])
    for lado in (0, 1):
        fuera, dentro = (6, 5) if lado else (1, 2)
        modo = ojos if isinstance(ojos, str) else ojos[lado]
        if modo == "abiertos":
            p(fuera, 4, pestana), p(dentro, 4, pestana), p(fuera, 5, gris), p(dentro, 5, iris), p(fuera, 6, blanco), p(dentro, 6, claro)
        elif modo == "medio":
            p(fuera, 5, pestana), p(dentro, 5, pestana), p(fuera, 6, blanco), p(dentro, 6, claro)
        elif modo == "cerrados":
            p(fuera, 6, pestana), p(dentro, 6, pestana)
        else:  # felices
            p(fuera, 5, pestana), p(dentro, 5, pestana), p(fuera, 6, mezcla(PIEL, RUBOR, 0.7))
    p(1, 7, mezcla(PIEL, RUBOR, 0.4)), p(6, 7, mezcla(PIEL, RUBOR, 0.4))
    for x in (3, 4):
        p(x, 7, {"sonrisa": mezcla(PIEL, (226, 120, 120), 0.5), "abierta": (208, 86, 98), "media": mezcla(PIEL, (226, 120, 120), 0.6), "o": PIEL}[boca])
    if boca == "media":
        p(5, 7, mezcla(PIEL, (226, 120, 120), 0.45))
    elif boca == "o":
        p(4, 7, (208, 86, 98))
    return im


def cabeza():
    m = Modelo("cabeza", (0, 24 * K, 0))
    cubo(m, -4, 24, -4, 4, 32, 4, pelo(), caras=("south", "east", "west", "up"))
    cubo(m, -4, 24, -4, 4, 32, 4, lambda p: PIEL2, caras=("down",))
    cubo(m, -4, 24, -4, 4, 32, 4, "cara", caras=("north",))
    # Capa exterior: flequillo a picos, patillas largas y la nuca desigual.
    largo = {"north": (8, 5, 3, 4, 5, 3, 4, 8), "east": (6, 7, 8, 7, 6, 5, 7, 8), "west": (8, 7, 5, 6, 7, 8, 7, 6), "south": (8, 7, 8, 6, 8, 7, 8, 8)}
    cubo(m, -4, 24, -4, 4, 32, 4, pelo(1, largo), crece=0.5, caras=("north", "south", "east", "west", "up"))
    # Mechones que caen por delante, a los lados de la cara.
    for k in (1, -1):
        cubo(m, k * 3.6, 18, -4.9, k * 5.6, 26, -3.9, pelo(3, {"north": (8, 7), "south": (7, 8), "east": (8,), "west": (8,)}), giro=(0, 0, 3 * k), centro=(k * 4.5, 26, -4.4))
    # Gomas: cuadros oscuros con filo morado. De ahí salen las coletas.
    for k in (1, -1):
        cubo(m, k * 4.4, 27, 0, k * 6.4, 31, 4, lambda p: MORADO if p.borde else OSCURO, giro=(0, 0, -14 * k), centro=(k * 5, 29, 2))
    # Cascos puestos: diadema, almohadillas y su luz.
    cubo(m, -5, 32.4, -1.5, 5, 33.4, 0.5, lambda p: OSCURO2 if p.cara == "up" else OSCURO)
    for k in (1, -1):
        cubo(m, k * 4.5, 28, -1.5, k * 5.5, 33, 0.5, lambda p: OSCURO), cubo(m, k * 4.5, 25.4, -2.5, k * 6.1, 29.4, 1.5, lambda p: OSCURO if p.borde else OSCURO2)
        cubo(m, k * 6.05, 26.4, -1.5, k * 6.3, 28.4, 0.5, lambda p: MENTA, luz=14)
    # Hoja de hiedra prendida en el flequillo, a su izquierda.
    m.lamina("hoja", [dibujo([".a.a.", "abaab", ".abba", "aabab", "..o.."], {"a": (120, 226, 110), "b": (64, 176, 92), "o": (44, 140, 78)})])
    m.caja(-4.6 * K, 29.2 * K, -4.86 * K, -1.4 * K, 32.4 * K, -4.82 * K, "hoja", (0, 0, 12), luz=5, caras=("north", "south"))

    caras = {
        "normal": ([cara(), cara("medio"), cara("cerrados")], [(0, 62), (1, 1), (2, 2), (1, 1), (0, 44), (1, 1), (2, 2), (1, 1), (0, 4), (1, 1), (2, 2), (1, 1), (0, 90), (1, 1), (2, 2), (1, 1)]),
        "contenta": ([cara(boca="abierta"), cara("cerrados", "abierta")], [(0, 46), (1, 3), (0, 60), (1, 3)]),
        "feliz": ([cara("felices", "abierta")], None),
        "guino": ([cara(boca="media"), cara(("abiertos", "cerrados"), "media")], [(1, 16), (0, 60), (1, 3), (0, 50)]),
        "sueno": ([cara("medio"), cara("cerrados"), cara("cerrados", "o")], [(0, 50), (1, 5), (0, 30), (1, 12), (0, 60), (2, 26), (1, 6)]),
        "sorpresa": ([cara(boca="o"), cara("cerrados", "o")], [(0, 40), (1, 3)]),
    }
    for nombre, (fotos, tiempos) in caras.items():
        m.lamina("cara" if nombre == "normal" else nombre, fotos, tiempos)
        if nombre != "normal":
            m.variantes[nombre] = {"cara": nombre}
    return m


def coleta(lado):
    """Coleta larguísima en cinco tramos; va suelta para que se balancee desde la goma."""
    k = 1 if lado == "derecha" else -1
    eje = (k * 6, 29.5, 2)
    m = Modelo(f"coleta_{lado}", tuple(q * K for q in eje))

    def mecha(picos=None):
        """El mismo mechón de arriba abajo: el tono sale de su sitio en la coleta, no de cada tramo."""
        def f(p):
            if picos and p.cara not in ("up", "down") and p.j >= p.h - picos[p.i % len(picos)]:
                return (0, 0, 0, 0)
            if p.cara == "down":
                return PELO0
            n = math.floor(abs(p.x) / K) if p.cara in ("north", "south", "up") else math.floor(p.z / K) + 3
            c = (PELO1, PELO2, PELO1, PELOS[3], PELO2, PELO1)[n % 6]
            alto = p.y / K
            if 24 < alto < 25 + n % 2 and c != PELO1:
                c = mezcla(c, PELO3, 0.5)
            return mezcla(c, PELO0, 0.10 if alto > 27 else 0)
        return f

    f = lambda x0, y0, z0, x1, y1, z1, g, picos=None: cubo(m, k * x0, y0, z0, k * x1, y1, z1, mecha(picos), giro=(0, 0, g * k), centro=eje)
    f(5.5, 27, 0.5, 8.5, 31, 3.5, 3), f(5.3, 17, 0, 9.3, 28, 4, 5), f(5.3, 10, 0, 9.3, 18, 4, 5, (1, 0, 2, 0)), f(5.8, 6, 0.5, 8.8, 13, 3.5, 5, (0, 2, 1)), f(6.3, 4, 1, 8.3, 9, 3, 5, (1, 0))
    return m


def torso():
    m = Modelo("torso", (0, 12 * K, 0))

    def sudadera(p):
        """12 filas, de los hombros a la cintura."""
        if p.cara == "up":
            return MORADO3 if 2 <= p.i <= 5 else MORADO
        if p.cara == "down":
            return OSCURO
        c = MORADO3 if p.i in (2, 5) and p.cara != "north" else MORADO2 if p.i == 0 or p.i == p.w - 1 else MORADO
        if p.cara == "north":
            if p.j < 2 and p.i in (3, 4):
                return PIEL2 if p.j == 0 else MORADO2
            if p.j < 2 and p.i in (2, 5):
                return MORADO3
            if p.i in (2, 5) and 2 <= p.j <= 5:
                return CREMA if p.j < 5 else ORO
            if (p.i, p.j) in ((6, 3), (6, 4)):
                return ORO
            if 6 <= p.j <= 8 and 2 <= p.i <= 5:
                return MORADO3 if p.j == 6 else mezcla(MORADO3, MORADO, 0.5)
        if p.cara == "south" and p.j < 4 and 1 <= p.i <= 6:
            return MORADO2 if p.j == 3 else MORADO3
        return MORADO2 if p.j == 9 else c

    cubo(m, -4, 12, -2, 4, 24, 2, sudadera)
    # Falda tableada con ribete, algo salida, y el bajo de la sudadera por encima.
    tabla = lambda p: RIBETE if p.j == p.h - 1 and p.cara not in ("up", "down") else OSCURO if p.i % 2 or p.cara == "down" else OSCURO2
    cubo(m, -4, 11.4, -2, 4, 14.4, 2, tabla, crece=0.95)
    cubo(m, -4, 14, -2, 4, 16, 2, lambda p: MORADO2 if p.i % 2 else MORADO, crece=0.45)
    # Capucha caída a la espalda.
    cubo(m, -3, 20, 2, 3, 24, 4, lambda p: MORADO2 if p.j == p.h - 1 or p.cara == "down" else MORADO3)
    return m


def brazo(lado):
    """El derecho cuelga y saluda; el izquierdo va levantado hacia delante con el móvil en la mano."""
    s = 1 if lado == "derecho" else -1
    hombro = (s * 5, 22, 0)
    m = Modelo(f"brazo_{lado}", tuple(q * K for q in hombro))
    alza = dict(giro=(48, 0, 0), centro=hombro) if s < 0 else {}

    def manga(p):
        if p.cara == "up":
            return MORADO3
        if p.cara == "down":
            return PIEL2
        if p.j >= 11:
            return PIEL
        if p.j in (5, 10):
            return RIBETE
        if p.j > 5:
            return OSCURO2 if p.i == 1 else OSCURO
        return MORADO3 if p.i == 1 else MORADO

    cubo(m, s * 4, 12, -2, s * 7, 24, 2, manga, **alza)
    cubo(m, s * 4, 13.6, -2, s * 7, 18.6, 2, lambda p: RIBETE if p.j in (0, p.h - 1) else OSCURO2 if p.i == 1 else OSCURO, crece=0.3, caras=("north", "south", "east", "west"), **alza)
    cubo(m, s * 7.25, 15.5, -0.5, s * 7.4, 16.5, 0.5, lambda p: MENTA, luz=14, **alza)
    if s < 0:
        cubo(m, -7, 10, -2.9, -4, 15, -2.35, lambda p: OSCURO, crece=0.2, **alza)
        pantalla = []
        for n in range(4):
            im = Image.new("RGBA", (3, 5), (26, 30, 52, 255))
            for f in range(3):
                propio = (f + n) % 2
                for k in range(1 + int(azar("msj", (f + n) % 5) * 2)):
                    im.putpixel((2 - k if propio else k, 4 - f * 2), (*(MENTA if propio else (190, 160, 230)), 255))
            pantalla.append(im)
        m.lamina("movil", pantalla, [(0, 40), (1, 25), (2, 55), (3, 30)])
        m.caja(-7 * K, 10 * K, -3.16 * K, -4 * K, 15 * K, -3.12 * K, "movil", (48, 0, 0), tuple(q * K for q in hombro), luz=13, caras=("north",))
    return m


def pierna(lado):
    s = 1 if lado == "derecha" else -1
    m = Modelo(f"pierna_{lado}", (s * 2 * K, 12 * K, 0))

    # La columna de dentro va casi negra: separa las dos piernas y esconde donde se tocan.
    dentro = lambda p: p.cara in ("north", "south") and abs(p.x) < K
    HUECO = (14, 12, 18)

    def media(p):
        """Las medias; lo de abajo lo tapa la bota."""
        if p.cara in ("up", "down"):
            return RIBETE if p.cara == "down" else OSCURO
        return (56, 45, 76) if dentro(p) else (104, 84, 132) if p.i in (1, 2) else (84, 68, 110)

    def bota(p):
        """Bota con el borde y la suela en verde, y una luz a los lados."""
        if p.j == p.h - 1:
            return por(RIBETE, 0.55) if dentro(p) else RIBETE
        if dentro(p):
            return HUECO
        if p.j == 0:
            return CARBON2
        if p.cara in ("east", "west") and (p.i, p.j) == (1, 3):
            return MENTA
        return OSCURO2 if p.i in (1, 2) else OSCURO

    cubo(m, 0, 0, -2, s * 4, 12, 2, media)
    cubo(m, 0, 0, -2, s * 4, 6, 2, bota, crece=0.24, caras=("north", "south", "east", "west"))
    return m


# --- El regalo --------------------------------------------------------------------------------------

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
    piezas = [cabeza(), coleta("derecha"), coleta("izquierda"), torso(), brazo("derecho"), brazo("izquierdo"), pierna("derecha"), pierna("izquierda"), regalo(), suelo(), escritorio(), silla(), recreativa(), descanso()]
    for m in piezas:
        print(m.nombre, *m.escribir())
    ejes = {m.nombre: list(m.eje) for m in piezas}
    (RES.parent.parent / "calvoscraft/ivy.json").write_text(json.dumps(ejes) + "\n")


if __name__ == "__main__":
    main()
