#!/usr/bin/env python3
"""Los iconos que salen en el minimapa cuando una flecha guía al jugador (juego/Seguimiento.java y cliente/GuiaMapa.java): uno para cada lugar, tienda o vecino.

Las tiendas llevan la misma figura que su menú (generar_iconos_titulo.py); los vecinos, su retrato; los demás lugares, una figura hecha aquí con las mismas cajas.
Van en textures/gui/guia, pequeños y con el filo más marcado, para que se distingan sobre el mapa. `python3 generar_iconos_guia.py /tmp/hoja.png` guarda además una hoja para revisarlos.
"""
import math
import sys
from multiprocessing import Pool

from PIL import Image, ImageFilter

from generar_iconos_titulo import (
    AZUL, BLANCO, CELESTE, CREMA, HIERRO, ICONOS, MADERA, MADERA2, MORADO, NEGRO, ORO, ORO2, PIEDRA, PIEDRA2, ROJO, ROJO2, ROSA, VERDE, VERDE2, Mini,
)
from generar_menu_ivy import RES
from retrato_candela import retrato

LADO = 48
DE_MENU = (
    "taller", "armeria", "arsenal", "mercado", "venta", "paquetes", "sastreria", "bazar", "instrumentos", "comida", "calvomatica", "poste", "ruleta", "clasificacion",
    "concurso", "estatuas", "ivy", "baul", "busca", "descubre", "libro", "monedas", "cama", "juego_contrarreloj",
)
PROPIOS = {}


def lugar(f):
    PROPIOS[f.__name__] = f
    return f


def redondo(m, y0, y1, r, color, z=0, x=0):
    """Un cilindro de pie, aproximado por tres cajas."""
    for w, d in ((r, r * 0.42), (r * 0.42, r), (r * 0.78, r * 0.78)):
        m.caja(x - w, y0, z - d, x + w, y1, z + d, color)


@lugar
def noria():
    m = Mini(25, 24, 8)
    m.caja(-7, 0, -3.5, 7, 1.6, 3.5, PIEDRA)
    for q in (-1, 1):
        m.caja(q * 3.6 - 0.8, 1, -2.2, q * 3.6 + 0.8, 12.6, -0.8, BLANCO, gira=(0, 0, 17 * q), centro=(q * 3.6, 6, -1.5))
    for k in range(4):
        m.caja(-9, 11.6, 0, 9, 12.4, 0.8, HIERRO, gira=(0, 0, 45 * k), centro=(0, 12, 0.4))
    for k in range(16):
        a = 2 * math.pi * k / 16
        x, y = 9 * math.sin(a), 12 + 9 * math.cos(a)
        m.caja(x - 2, y - 0.7, -0.6, x + 2, y + 0.7, 1.4, BLANCO, gira=(0, 0, 360 * k / 16), centro=(x, y, 0.4))
    m.caja(-1.6, 10.4, -1.6, 1.6, 13.6, 1.6, ORO)
    for k, c in enumerate((ROJO, ORO, CELESTE, MORADO, ROSA, VERDE, AZUL, (255, 150, 60))):
        a = 2 * math.pi * k / 8
        x, y = 9 * math.sin(a), 11 + 9 * math.cos(a)
        m.caja(x - 1.9, y - 2, -2, x + 1.9, y + 1.2, 1.8, c)
    return m


def arbol(copa, copa2, tronco, flores=None):
    m = Mini(23, 28, 14)
    redondo(m, 0, 1.6, 8, VERDE)
    m.caja(-1.8, 1.6, -1.8, 1.8, 10, 1.8, tronco)
    m.caja(-7.5, 8, -5.5, 7.5, 13, 5.5, copa)
    m.caja(-5.5, 8.6, -7.5, 5.5, 13.4, 7.5, copa2)
    m.caja(-5.6, 13, -5.4, 5.8, 17, 5.4, copa)
    m.caja(-3, 17, -3, 3.4, 19.4, 3, copa2)
    for x, y, z in flores or ():
        m.caja(x - 0.8, y - 0.8, z - 0.5, x + 0.8, y + 0.8, z + 0.5, BLANCO, liso=True)
    return m


@lugar
def cerezo():
    return arbol((250, 168, 200), (238, 138, 180), (112, 62, 66), ((-4, 11, -7.6), (2.5, 9.8, -7.6), (3.6, 15, -5.6), (-2.4, 14.6, -5.6)))


@lugar
def roble():
    m = arbol(VERDE, VERDE2, MADERA2)
    for k in range(5):  # la escalera que rodea el tronco
        a = math.radians(200 + 60 * k)
        m.caja(3 * math.sin(a) - 1.5, 1.8 + k * 1.4, 3 * math.cos(a) - 1.5, 3 * math.sin(a) + 1.5, 2.6 + k * 1.4, 3 * math.cos(a) + 1.5, MADERA)
    return m


@lugar
def auditorio():
    """El escenario, con el telón abierto y un foco."""
    m = Mini(23, 24, 16)
    m.caja(-9, 0, -6, 9, 3, 6, MADERA)
    m.caja(-9, 3, 4.6, 9, 15, 6, (70, 40, 110))
    for q in (-1, 1):
        a, b = sorted((9 * q, 5 * q))
        m.caja(a, 3, -1, b, 15, 4.6, ROJO, ["rRrRrR", "rRrRrR", "rRrRrR"])
        m.caja(min(9 * q, 10.4 * q), 0, -2, max(9 * q, 10.4 * q), 17, 6, CREMA)
    m.caja(-10.4, 15, -2.4, 10.4, 18.4, 6, ORO, ["OooooooooooO", "oyoyoyoyoyoy", "OooooooooooO"])
    m.caja(-0.5, 3, -3.4, 0.5, 9, -2.4, NEGRO)
    m.caja(-1.3, 8.6, -4.2, 1.3, 11.2, -1.6, HIERRO)
    return m


@lugar
def invernadero():
    m = Mini(24, 30, 18)
    vidrio, f = (176, 226, 236), ["wgwgwgw", "wgwgwgw", "wwwwwww", "wvwvwvw", "wvwvwvw"]
    m.caja(-8, 0, -6, 8, 1.8, 6, PIEDRA)
    m.caja(-7.4, 1.8, -5.4, 7.4, 9, 5.4, vidrio, f, f)
    for i in range(5):
        q = 1 - i / 5
        m.caja(-7.8, 9 + i * 1.3, -5.8 * q, 7.8, 10.3 + i * 1.3, 5.8 * q, vidrio if i % 2 else BLANCO)
    m.caja(-2, 1.8, -6, 2, 7, -5.4, VERDE2, ["wwww", "wvvw", "wvvw", "wvvw"])
    m.caja(-6.6, 1, -8, -3.4, 4, -6, (196, 104, 62))
    m.caja(-6.8, 4, -8.2, -3.2, 7, -5.8, VERDE)
    m.caja(-5.6, 6.6, -7.8, -4.2, 8, -6.4, ROSA)
    return m


@lugar
def pueblo():
    """La iglesia blanca con su campanario."""
    m = Mini(24, 30, 16)
    m.caja(-9, 0, -6, 9, 2, 6, VERDE)
    m.caja(-1, 2, -4, 8, 9, 4, BLANCO)
    for i in range(4):
        m.caja(-1.4, 9 + i * 1.1, -4.6 * (1 - i / 4), 8.4, 10.1 + i * 1.1, 4.6 * (1 - i / 4), (208, 98, 62))
    m.caja(-7, 2, -3.4, -1, 15, 3, BLANCO, ["wwwwww", "wwnnww", "wnoonw", "wnoonw", "wwwwww", "wwwwww", "wwwwww", "wwwwww", "wwbbww", "wwbbww", "wwbbww"])
    m.caja(-7.6, 15, -4, -0.4, 16.2, 3.6, CREMA)
    m.caja(-6, 16.2, -2.4, -2, 18.4, 2, (208, 98, 62))
    m.caja(-4.4, 18.4, -0.6, -3.6, 21.6, 0.2, NEGRO)
    m.caja(-5.3, 19.8, -0.6, -2.7, 20.6, 0.2, NEGRO)
    m.caja(2.4, 4, -4.5, 4.8, 7, -4, CELESTE)
    return m


@lugar
def reloj():
    """La torre, con la esfera a los dos lados."""
    m = Mini(27, 28, 12)
    ladrillo = (190, 104, 78)
    esfera = [".ooooo.", "ocnccco", "occnnco"[:7], "occnnno", "occccco", "occccco", ".ooooo."]
    esfera = [q.replace(".", "O") for q in esfera]
    m.caja(-5.4, 0, -5.4, 5.4, 2, 5.4, PIEDRA2)
    m.caja(-4, 2, -4, 4, 12, 4, ladrillo)
    m.caja(-1.4, 2, -4.4, 1.4, 6, -4, MADERA2)
    m.caja(-5, 12, -5, 5, 21, 5, CREMA)
    m.caja(-4, 12.6, -5.4, 4, 20.4, -5, CREMA, esfera, liso=True)
    m.caja(-5.4, 12.6, -4, -5, 20.4, 4, CREMA, None, esfera, liso=True)
    m.caja(5, 12.6, -4, 5.4, 20.4, 4, CREMA, None, esfera, liso=True)
    for i in range(4):
        q = 6 - i * 1.5
        m.caja(-q, 21 + i * 1.4, -q, q, 22.4 + i * 1.4, q, (62, 92, 140))
    m.caja(-0.5, 26.4, -0.5, 0.5, 29, 0.5, ORO)
    return m


@lugar
def jardin():
    """La torre con plantas en los balcones."""
    m = Mini(28, 30, 12)
    m.caja(-7, 0, -7, 7, 1.6, 7, PIEDRA)
    for i in range(5):
        y, s = 1.6 + i * 4.8, 0.8 if i % 2 else -0.8
        m.caja(-4.6, y, -4.6, 4.6, y + 4, 4.6, CELESTE, ["agaga", "agaga"], ["agaga", "agaga"])
        m.caja(-6 + s, y + 3.8, -6 - s, 6 + s, y + 4.8, 6 - s, BLANCO)
        m.caja(-5.8 + s, y + 4.4, -6.2 - s, -0.6 + s, y + 6.4, -4.4 - s, VERDE if i % 2 else VERDE2)
        m.caja(4.2 + s, y + 4.4, -4, 6.2 + s, y + 6.2, 2, VERDE2 if i % 2 else VERDE)
    m.caja(-3, 25.4, -3, 3, 29, 3, VERDE)
    return m


@lugar
def molino():
    m = Mini(27, 24, 10)
    redondo(m, 0, 1.6, 8, VERDE)
    for i in range(5):
        redondo(m, 1.6 + i * 3, 4.6 + i * 3, 5.6 - i * 0.45, BLANCO if i % 2 == 0 else CREMA, 1)
    for i in range(3):
        redondo(m, 16.6 + i * 1.6, 18.2 + i * 1.6, 4.8 - i * 1.6, (176, 78, 58), 1)
    m.caja(-1.5, 1.6, -5.2, 1.5, 6.2, -4, MADERA2)
    for k in range(4):
        g = dict(gira=(0, 0, 45 + 90 * k), centro=(0, 15, -6))
        m.caja(-0.4, 15, -6.4, 0.4, 25, -5.6, MADERA2, **g)
        m.caja(0.3, 17, -6.2, 3.2, 25, -5.8, CREMA, ["cMc", "MMM", "cMc", "cMc", "MMM", "cMc"], **g)
    m.caja(-1.1, 13.9, -7, 1.1, 16.1, -4, ORO)
    return m


@lugar
def artes():
    """Una paleta de pintor con su pincel."""
    m = Mini(23, 14, 52)
    for w, d, x, z in ((9, 5, 0, 0), (6, 7.4, 0.6, 0), (8, 6.4, 0.2, 0)):
        m.caja(x - w, 0, z - d, x + w, 1.6, z + d, (222, 176, 118))
    m.caja(3.6, 1.5, -4.6, 6.4, 1.8, -2, (96, 66, 44), liso=True)
    for x, z, c in ((-6, 1.6, ROJO), (-3.4, 4.8, ORO), (0.8, 5.2, VERDE), (4.8, 3.4, CELESTE), (-5.4, -2.6, MORADO)):
        m.caja(x - 1.6, 1.6, z - 1.4, x + 1.6, 2.8, z + 1.4, c)
    g = dict(gira=(0, 38, 0), centro=(0, 4, -2))
    m.caja(-0.6, 3.4, -9, 0.6, 4.6, 4, AZUL, **g)
    m.caja(-0.9, 3.1, 4, 0.9, 4.9, 6.4, HIERRO, **g)
    m.caja(-0.8, 3.2, 6.4, 0.8, 4.8, 9.6, ROJO, **g)
    return m


@lugar
def cafe():
    m = Mini(20, 26, 24)
    redondo(m, 0, 1, 8.4, BLANCO)
    redondo(m, 1, 9, 5.4, ROJO)
    redondo(m, 9, 9.8, 5.8, BLANCO)
    redondo(m, 9.5, 10, 4.7, (92, 54, 34))
    for a, b, c, d in ((5, 3, 8.6, 4.4), (7.4, 3, 8.8, 8), (5, 6.8, 8.8, 8.2)):
        m.caja(a, b, -0.9, c, d, 0.9, ROJO2)
    for x, y in ((-2, 11.6), (-1, 14), (1.6, 12), (2.6, 14.4)):
        m.caja(x - 0.6, y, -0.6, x + 0.6, y + 2.6, 0.6, BLANCO)
    return m


@lugar
def escuela():
    """La pizarra con una suma y su tiza."""
    m = Mini(22, 24, 12)
    for q in (-6, 6):
        m.caja(q - 0.8, 0, -0.8, q + 0.8, 6, 0.8, MADERA2)
    m.caja(-9.4, 4.6, -1, 9.4, 17.4, 1, MADERA)
    pizarra, viejo = (44, 104, 76), None
    d = ["............", "..w.......w.", ".ww..w...w.w", "..w.www....w", "..w..w....w.", ".www.....www", "............"]
    from generar_iconos_titulo import LETRA
    viejo, LETRA["."] = LETRA["."], pizarra
    m.caja(-8.2, 5.8, -1.5, 8.2, 16.2, -1, pizarra, d, liso=True)
    LETRA["."] = viejo
    m.caja(-8.2, 4.6, -2.6, 8.2, 5.4, -1, MADERA2)
    m.caja(2, 5.4, -2.4, 4.6, 6.2, -1.6, BLANCO)
    m.caja(5.4, 5.4, -2.4, 7, 6.2, -1.6, ROSA)
    return m


@lugar
def fuente():
    m = Mini(23, 28, 24)
    agua = (92, 178, 236)
    redondo(m, 0, 3.4, 9, PIEDRA)
    redondo(m, 3.4, 3.7, 7.8, agua)
    redondo(m, 3.4, 9, 1.6, PIEDRA2)
    redondo(m, 9, 10.8, 5, PIEDRA)
    redondo(m, 10.8, 11.1, 4.2, agua)
    redondo(m, 11, 14, 1.1, PIEDRA2)
    m.caja(-0.7, 14, -0.7, 0.7, 18, 0.7, (190, 230, 252))
    for q in range(4):
        x, z = ((2.4, 0), (-2.4, 0), (0, 2.4), (0, -2.4))[q]
        m.caja(x - 0.6, 13.4, z - 0.6, x + 0.6, 16.6, z + 0.6, (190, 230, 252))
        m.caja(x * 2.1 - 0.7, 3.8, z * 2.1 - 0.7, x * 2.1 + 0.7, 9.6, z * 2.1 + 0.7, (150, 210, 246))
    return m


@lugar
def museo():
    """El templo de las columnas, con el peine en el frontón."""
    m = Mini(24, 24, 14)
    m.caja(-10, 0, -6, 10, 1.6, 6, PIEDRA)
    m.caja(-9, 1.6, -5, 9, 3, 5, CREMA)
    m.caja(-7.6, 3, -2.6, 7.6, 11.6, 4.4, (214, 196, 164))
    for x in (-7, -2.4, 2.4, 7):
        m.caja(x - 1.1, 3, -4.6, x + 1.1, 11.6, -2.6, BLANCO)
    m.caja(-9, 11.6, -5, 9, 13.4, 5, CREMA)
    for i in range(4):
        m.caja(-9 + i * 2.2, 13.4 + i * 1.3, -5, 9 - i * 2.2, 14.7 + i * 1.3, 5, CREMA)
    m.caja(-3.4, 15.4, -5.6, 3.4, 16.8, -5, MORADO)
    for k in range(5):
        m.caja(-3.2 + k * 1.4, 13.6, -5.6, -2.4 + k * 1.4, 15.4, -5, MORADO)
    return m


@lugar
def peluqueria():
    """El poste de barbero."""
    m = Mini(25, 24, 12)
    redondo(m, 0, 1.8, 5.4, NEGRO)
    redondo(m, 1.8, 4, 4.2, HIERRO)
    franjas = ["rwwzzw", "rrwwzz", "wrrwwz", "wwrrwz"[:6], "zwwrrw", "zzwwrr", "wzzwwr", "rwzzww", "rrwwzz", "wrrwwz"]
    m.caja(-3, 4, -3, 3, 18, 3, BLANCO, franjas, franjas, liso=True)
    redondo(m, 18, 20.2, 4.2, HIERRO)
    redondo(m, 20.2, 22, 2.8, BLANCO)
    m.caja(-1.4, 22, -1.4, 1.4, 24, 1.4, ORO)
    return m


@lugar
def torre():
    """Un rascacielos con la azotea dorada."""
    m = Mini(28, 28, 10)
    v = ["agagag", "aagaga", "agagag", "gagaag"]
    m.caja(-7, 0, -7, 7, 2, 7, PIEDRA2)
    m.caja(-5.6, 2, -5.6, 5.6, 14, 5.6, AZUL, v, v, liso=True)
    m.caja(-6, 13.6, -6, 6, 14.8, 6, BLANCO)
    m.caja(-4.2, 14.8, -4.2, 4.2, 23, 4.2, AZUL, v[:3], v[:3], liso=True)
    m.caja(-4.8, 22.6, -4.8, 4.8, 24, 4.8, ORO)
    m.caja(-0.6, 24, -0.6, 0.6, 29, 0.6, HIERRO)
    m.caja(-0.9, 28.4, -0.9, 0.9, 30, 0.9, ROJO)
    return m


@lugar
def oficinas():
    """Un maletín."""
    m = Mini(21, 26, 16)
    cuero, cuero2 = (134, 84, 50), (98, 58, 36)
    m.caja(-9, 0, -3.4, 9, 12, 3.4, cuero)
    m.caja(-9.3, 6.4, -3.8, 9.3, 7.6, 3.8, cuero2)
    for x in (-9, 7.4):
        m.caja(x - 0.3, -0.2, -3.8, x + 1.9, 2, 3.8, ORO2)
    for x in (-5, 3.4):
        m.caja(x, 5.2, -4.3, x + 1.8, 8.4, -3.6, ORO)
    for a, b, c, d in ((-3.6, 12, -2.4, 15.4), (2.4, 12, 3.6, 15.4), (-3.6, 14.4, 3.6, 15.8)):
        m.caja(a, b, -0.9, c, d, 0.9, cuero2)
    return m


@lugar
def fiesta():
    """La bola de espejos sobre la pista de colores."""
    m = Mini(25, 26, 8)
    luces = (ROSA, CELESTE, ORO, MORADO)
    for i in range(4):
        for k in range(4):
            m.caja(-8 + i * 4, 0, -8 + k * 4, -4 + i * 4, 1.6, -4 + k * 4, luces[(i + 2 * k) % 4], liso=True)
    espejo = ["wGHwCG", "GwCGHw", "HGwHGw", "wHGwCG", "GCwGwH", "wGHCwG"]
    from generar_iconos_titulo import LETRA
    antes = {c: LETRA.get(c) for c in "CGH"}
    LETRA.update(C=(136, 206, 250), G=(214, 220, 236), H=(150, 160, 190))
    for y0, y1, r in ((6, 7.4, 3.4), (7.4, 9.6, 5.4), (9.6, 15, 6.6), (15, 17.2, 5.4), (17.2, 18.6, 3.4)):
        for w, d in ((r, r * 0.5), (r * 0.5, r), (r * 0.8, r * 0.8)):
            f = espejo if y1 - y0 > 3 else espejo[:2]
            m.caja(-w, y0, -d, w, y1, d, (196, 206, 226), f, f, liso=True)
    for c, q in antes.items():
        if q is None:
            del LETRA[c]
        else:
            LETRA[c] = q
    m.caja(-0.5, 18.6, -0.5, 0.5, 23, 0.5, HIERRO)
    return m


@lugar
def globo():
    m = Mini(28, 24, 6)
    for y0, y1, r in ((10, 12, 3.4), (12, 15, 5.8), (15, 22, 7.6), (22, 25, 5.8), (25, 26.6, 3.4)):
        for w, d in ((r, r * 0.5), (r * 0.5, r), (r * 0.8, r * 0.8)):
            f = ["rwrwr"] if w >= r * 0.8 else ["wrw"]
            m.caja(-w, y0, -d, w, y1, d, ROJO, f, f)
    for x in (-2.6, 2.6):
        for z in (-2.6, 2.6):
            m.caja(x - 0.3, 4.6, z - 0.3, x + 0.3, 10.4, z + 0.3, MADERA2)
    m.caja(-3.4, 0, -3.4, 3.4, 4.6, 3.4, MADERA, ["mMmMmM", "MmMmMm", "mMmMmM"], ["mMmMmM", "MmMmMm", "mMmMmM"])
    m.caja(-3.8, 4, -3.8, 3.8, 5.2, 3.8, MADERA2)
    return m


@lugar
def tesoro():
    """Un cofre abierto lleno de monedas."""
    m = Mini(22, 28, 18)
    m.caja(-8, 0, -5, 8, 7, 5, MADERA)
    for x in (-8.3, 6.5):
        m.caja(x, -0.2, -5.4, x + 1.8, 7.2, 5.4, ORO2)
    m.caja(-1.6, 3.4, -5.8, 1.6, 7.4, -5, ORO)
    m.caja(-6.8, 6.6, -4, 6.8, 7.6, 4, ORO)
    for x, y, z in ((-4, 7.4, -1.4), (1, 7.4, -2), (4, 7.4, 1), (-1.4, 8.6, 0.6)):
        m.moneda(x, y, z, 2.8)
    m.caja(3, 9, -2.4, 5, 11, -0.4, ROJO)
    g = dict(gira=(-62, 0, 0), centro=(0, 7, 5))
    m.caja(-8, 7, -5, 8, 11, 5, MADERA, **g)
    m.caja(-8.3, 7, -5.3, -6.5, 11.4, 5.3, ORO2, **g)
    m.caja(6.5, 7, -5.3, 8.3, 11.4, 5.3, ORO2, **g)
    return m


@lugar
def nube():
    """El gato blanco de Ivy."""
    m = Mini(15, 20, 8)
    pelo = (246, 246, 250)
    m.caja(-5, 0, -4, 5, 8, 4, pelo, ["wwwwwwwwww", "wwwwwwwwww", "wwwwwwwwww", "wvnwwwwvnw", "wvnwwwwvnw", "wwwwsswwww", "wwwnwwnwww", "wwwwwwwwww"], liso=True)
    m.caja(-2, 1, -5, 2, 3.4, -4, BLANCO, ["wssw", "wwww"], liso=True)
    for q in (-1, 1):
        a, b = sorted((q * 4.8, q * 1.8))
        m.caja(a, 8, -2, b, 9.6, 0.6, pelo)
        m.caja(a + 0.6, 9.6, -2, b - 0.6, 11, 0.2, pelo)
        m.caja(a + 0.7, 8.2, -2.3, b - 0.7, 9.8, -2, ROSA)
    return m


def vecino(quien):
    """Su retrato, el mismo de los menús, cortado por los hombros para que la cara se distinga en pequeño."""
    im = retrato(quien, 320)
    im = im.crop(im.getbbox())
    return im.crop((0, 0, im.width, round(im.height * 0.83)))


def revelar(m):
    """Como las de los menús, con un filo más oscuro y ancho: sobre el mapa hay de todos los colores."""
    grande = LADO * 4
    im = m if isinstance(m, Image.Image) else m.f.revelar()
    im = im.crop(im.getbbox())
    k = grande * 0.88 / max(im.size)
    im = im.resize((round(im.width * k), round(im.height * k)), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (grande, grande))
    hoja.alpha_composite(im, ((grande - im.width) // 2, (grande - im.height) // 2))
    filo = hoja.getchannel("A").filter(ImageFilter.MaxFilter(17)).filter(ImageFilter.GaussianBlur(3))
    fondo = Image.new("RGBA", hoja.size, (8, 14, 32, 0))
    fondo.putalpha(filo.point(lambda a: round(a * 0.92)))
    fondo.alpha_composite(hoja)
    return fondo.resize((LADO, LADO), Image.Resampling.LANCZOS)


def foto(cual):
    return revelar(ICONOS[cual]() if cual in DE_MENU else PROPIOS[cual]() if cual in PROPIOS else vecino(cual.removeprefix("vecino_")))


def main():
    destino = RES / "textures/gui/guia"
    destino.mkdir(parents=True, exist_ok=True)
    figuras = [*DE_MENU, *PROPIOS, *(p.stem for p in sorted((RES / "textures/entity").glob("vecino_*.png")))]
    with Pool() as varios:
        fotos = varios.map(foto, figuras)
    for viejo in destino.glob("*.png*"):
        viejo.unlink()
    for k, im in zip(figuras, fotos):
        im.save(destino / f"{k}.png", optimize=True)
        (destino / f"{k}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    if len(sys.argv) > 1:
        n = 12
        hoja = Image.new("RGB", (n * 100, math.ceil(len(figuras) / n) * 72), (86, 128, 74))
        for i, k in enumerate(figuras):
            im = Image.open(destino / f"{k}.png")
            hoja.paste(im, (i % n * 100, i // n * 72 + 4), im)
            chico = im.resize((26, 26), Image.Resampling.LANCZOS)
            hoja.paste(chico, (i % n * 100 + 68, i // n * 72 + 24), chico)
        hoja.save(sys.argv[1])


if __name__ == "__main__":
    main()
