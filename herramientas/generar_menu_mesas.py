#!/usr/bin/env python3
"""Los menús de las mesas del Casino (MenuVeintiuna, MenuRuleta y MenuCarrera), con las cartas y las fichas, que también salen en la mesa de verdad.

  python3 herramientas/generar_menu_mesas.py [hoja.png]   con una ruta, guarda además una hoja con los tres para revisarlos

Después hay que ejecutar generar_precios.py: pone la moneda en estas letras. El orden del plato y los cerdos se leen de Tapete.java y de CarreraCerdos.java.
"""
import json
import math
import re
import sys

import numpy as np
from PIL import Image

import cerdos as dibujos
from cerdos import CALLES
from esculpir_mesas import cerdos, leer
from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, E, ESPACIOS, ORO, ORO2, RAIZ, RES, SS, TINTA, TITULO, Lienzo, corona, piezas, tono
from puesto import suelta

GRANATE, GRANATE2, OSCURO = (134, 34, 50), (84, 20, 34), (34, 14, 20)
PANO, PANO2, HILO = (24, 108, 72), (12, 66, 46), (236, 190, 96)
CREMA, SUAVE = (246, 239, 226), (217, 198, 180)
ROJO, NEGRO, VERDE = (190, 34, 46), (34, 32, 42), (26, 138, 78)
VALORES = ["A", *map(str, range(2, 11)), "J", "Q", "K"]
#: Lo que mide una carta en el menú y a qué altura van la del crupier y la del jugador; en la mesa, lo que mide como letra.
CARTA, FILAS_CARTAS, EN_MESA = (26, 37), (38, 83), (28, 25)
#: Lo que asoma, en la mesa, una carta que tiene otra encima. La que está boca abajo.
ASOMA, TAPADA = 12, 52
#: Las cuatro fichas: su color y el de sus muescas.
FICHAS = {10: ((52, 104, 206), CREMA), 25: ((40, 150, 82), CREMA), 50: ((206, 48, 52), CREMA), 100: ((36, 34, 44), HILO)}
PIE = ((5, 53), (61.5, 53), (118, 53), (61.5, 109.5))


# --- Las cartas ----------------------------------------------------------------------------------------------------------

def palo(l, cual, x, y, r, c):
    """Picas, corazones, tréboles y diamantes, centrados."""
    if cual == 3:
        l.forma([(x, y - r * 1.15), (x + r * 0.82, y), (x, y + r * 1.15), (x - r * 0.82, y)], c)
        return
    if cual == 2:
        for dx, dy in ((0, -0.5), (-0.52, 0.22), (0.52, 0.22)):
            l.disco(x + dx * r, y + dy * r, r * 0.5, c)
        l.disco(x, y + 0.05 * r, r * 0.3, c)
    else:
        q = 1 if cual == 1 else -1
        for s in (-1, 1):
            l.disco(x + s * r * 0.46, y - q * r * 0.32, r * 0.5, c)
        l.forma([(x - r * 0.93, y - q * r * 0.14), (x + r * 0.93, y - q * r * 0.14), (x, y + q * r * 1.05)], c)
    if cual != 1:
        l.forma([(x, y + r * 0.1), (x + r * 0.42, y + r * 1.05), (x - r * 0.42, y + r * 1.05)], c)


def carta(n):
    w, h = CARTA
    l = Lienzo(0, 0, w, h)
    l.caja(0, 0, w, h, 3.2, (70, 58, 62))
    l.caja(0.5, 0.5, w - 1, h - 1, 2.8, tono((255, 253, 247), (236, 228, 214), 0, h))
    if n == 52:
        l.caja(2, 2, w - 4, h - 4, 1.8, HILO)
        l.caja(2.7, 2.7, w - 5.4, h - 5.4, 1.4, tono((156, 36, 54), (96, 20, 36), 2, h))
        for k in range(-6, 9):
            for s in (-1, 1):
                a = Lienzo(0, 0, w, h)
                a.trazo([(13 + k * 5 - s * 20, -2), (13 + k * 5 + s * 20, 38)], 0.5, (222, 142, 92, 120))
                m = Lienzo(0, 0, w, h)
                m.caja(3.4, 3.4, w - 6.8, h - 6.8, 1, BLANCO)
                a.im.putalpha(Image.fromarray(np.minimum(np.asarray(a.im.getchannel("A")), np.asarray(m.im.getchannel("A")))))
                l.im.alpha_composite(a.im)
        l.disco(13, 18.5, 6.4, (96, 20, 36))
        l.disco(13, 18.5, 5.7, HILO)
        l.disco(13, 18.5, 5, (120, 26, 44))
        corona(l, 13, 18.8, 3.4, HILO)
        return l.lista()
    p, v = n // 13, n % 13
    c = (200, 30, 44) if p % 2 else (36, 32, 42)
    l.texto(VALORES[v], 6.1 if v != 9 else 7.4, 11.4, 11.4 if v != 9 else 10.4, c, "ms")
    palo(l, p, 6.2, 16.6, 3.1, c)
    if 10 <= v:
        # Las figuras, con su corona sobre un escudo del palo.
        l.caja(10.6, 14.4, 12.8, 20, 2.4, tuple(round(q * 0.22 + 246 * 0.78) for q in c))
        corona(l, 17, 19.8, 4.2, (226, 160, 44))
        palo(l, p, 17, 28, 4.6, c)
    else:
        palo(l, p, 16.4, 25.6, 6.6 if v else 8, c)
    return l.lista()


def baraja():
    """Las cincuenta y dos y la que está boca abajo, en una sola imagen."""
    w, h = (v * E for v in CARTA)
    hoja = Image.new("RGBA", (13 * w, 5 * h))
    for n in range(53):
        hoja.paste(carta(n), (n % 13 * w, n // 13 * h))
    return hoja


def tiras(ancho):
    """Lo que asoma de cada carta cuando lleva otra encima: así, en la mesa, no hay dos dibujos en el mismo plano. @param ancho en puntos de la imagen"""
    w, h = (v * E for v in CARTA)
    esquina = np.asarray(carta(TAPADA).getchannel("A"))
    # Junto a las esquinas redondeadas de la carta de encima también se ve la de debajo.
    radio = int((esquina[:, : w // 3] < 128).sum(1).max())
    hoja = Image.new("RGBA", (13 * (ancho + radio), 5 * h))
    for n in range(53):
        t = np.asarray(carta(n).crop((0, 0, ancho + radio, h))).copy()
        t[:, ancho:][esquina[:, :radio] >= 128] = 0
        hoja.paste(Image.fromarray(t), (n % 13 * (ancho + radio), n // 13 * h))
    return hoja, ancho + radio


# --- Las fichas -------------------------------------------------------------------------------------------------------------

def ficha(l, x, y, r, valor, letra=0.0):
    base, muesca = FICHAS[valor]
    l.disco(x, y + r * 0.1, r, tuple(round(v * 0.42) for v in base))
    l.disco(x, y, r, tono(tuple(min(255, round(v * 1.25 + 14)) for v in base), base, y - r, y + r))
    for k in range(6):
        a = k * math.pi / 3 + math.pi / 6
        p = lambda q, b: (x + r * q * math.sin(a + b), y - r * q * math.cos(a + b))
        l.forma([p(0.99, -0.2), p(0.99, 0.2), p(0.74, 0.2), p(0.74, -0.2)], muesca)
    l.disco(x, y, r * 0.72, tuple(round(v * 0.6) for v in base))
    l.disco(x, y, r * 0.66, muesca)
    if letra:
        l.texto(str(valor), x, y + letra * 0.35, letra, TINTA if valor == 100 else tuple(round(v * 0.8) for v in base), "ms")


def fichas_sueltas():
    l = Lienzo(0, 0, 36, 9)
    for k, v in enumerate(FICHAS):
        ficha(l, 9 * k + 4.4, 4.3, 4.2, v)
    im = l.lista()
    for k in range(4):
        if im.getpixel((36 * k + 35, 0))[3] == 0:
            im.putpixel((36 * k + 35, 0), (0, 0, 0, 1))
    return im


#: Dónde empieza cada ficha del selector. Los mismos que en MenuMesa.java.
SITIOS = (7, 49, 92, 134)


def selector(l, y, r, letra, alto):
    """Las cuatro, para elegir. @param y dónde empieza su casilla"""
    for x, v in zip(SITIOS, FICHAS):
        x += 0.4
        l.caja(x, y, 34.4, alto, 6, (0, 0, 0, 60))
        ficha(l, x + 17.2, y + alto / 2 - 0.4, r, v, letra)


def elegida(alto, ancho=34.4):
    # En píxeles enteros: si no, el juego la encoge un poco y corre lo que se dibuja detrás.
    marco = 0, 0, math.ceil(ancho) + 1, math.ceil(alto) + 2
    l = Lienzo(*marco)
    l.caja(0.2, 0.8, ancho + 0.8, alto + 0.6, 6.3, HILO)
    im = l.lista()
    dentro = Lienzo(*marco)
    dentro.caja(1, 1.6, ancho - 0.8, alto - 1, 5.5, BLANCO)
    im.putalpha(Image.fromarray((np.asarray(im.getchannel("A")).astype(int) * (255 - np.asarray(dentro.lista().getchannel("A"))) // 255).astype("uint8")))
    return im


# --- Lo común ------------------------------------------------------------------------------------------------------------------

def cuerpo(l):
    """Tapa las casillas del inventario, que aquí no se ven."""
    l.caja(-2.2, 33, 180.4, 180, 0, tono((66, 22, 34), OSCURO, 33, 200))
    l.caja(-2.2, 200, 180.4, 20.2, 5, OSCURO)


def pano(l, y, h, r=6):
    l.caja(5, y, 166, h, r, HILO)
    l.caja(5.8, y + 0.8, 164.4, h - 1.6, r - 0.7, tono(PANO, PANO2, y, y + h))


def madera(l, y, h):
    l.caja(5, y, 166, h, 5, (146, 92, 52))
    l.caja(5.7, y + 0.7, 164.6, h - 1.4, 4.4, tono((76, 42, 30), (50, 27, 22), y, y + h))


#: Borde y relleno de cada botón. El gris queda para lo que no se puede pulsar.
CLASES = {"oro": ((255, 236, 160), ORO, ORO2), "otro": ((214, 120, 118), (152, 48, 62), (104, 28, 42)), "gris": ((104, 84, 84), (74, 56, 58), (58, 42, 46))}


def boton(ancho, clase):
    l = Lienzo(0, 0, ancho, 16)
    borde, a, b = CLASES[clase]
    return l, borde, a, b


def pie(clase, x, w):
    l = Lienzo(int(x), 198, math.ceil(x + w) - int(x), 16)
    borde, a, b = CLASES[clase]
    l.caja(x, 199, w, 14.4, 6, tuple(round(v * 0.45) for v in b))
    l.caja(x, 198, w, 14.6, 6, borde)
    l.caja(x + 0.7, 198.7, w - 1.4, 13.2, 5.3, tono(a, b, 198, 212))
    return l.lista()


def reloj(x, y, fondo=True):
    """La esfera que acompaña a los segundos que faltan. El número lo pone el juego, abajo a la derecha de su casilla."""
    l = Lienzo(x, y, 18, 18)
    if fondo:
        l.caja(x + 0.4, y + 0.6, 17.2, 16.6, 4, (0, 0, 0, 110))
    l.disco(x + 6.4, y + 6.4, 4.6, HILO)
    l.disco(x + 6.4, y + 6.4, 3.7, (60, 24, 32))
    l.trazo([(x + 6.4, y + 4), (x + 6.4, y + 6.6), (x + 8.2, y + 7.6)], 0.8, CREMA)
    return l.lista()


# --- Veintiuna -------------------------------------------------------------------------------------------------------------------

def tapete():
    l = Lienzo(-4, 33, 184, 188)
    cuerpo(l)
    pano(l, 34.5, 90.5)
    l.trazo([(12, 79.4), (164, 79.4)], 0.5, (236, 190, 96, 120))
    madera(l, 139, 54)
    return l.lista()


REGLAS = ("Acércate a 21 sin pasarte", ("Si ganas, recibes el doble de tu apuesta", "Veintiuna con dos cartas paga 6 a 5", "Si empatas, recuperas la apuesta", "La casa se planta con 17"))


def reglas():
    l = Lienzo(5, 50, 166, 76)
    l.texto(REGLAS[0], 88, 67, 9.6, HILO, "ms")
    for k, t in enumerate(REGLAS[1]):
        l.texto(t, 88, 91 + 9.8 * k, 7.4, CREMA, "ms")
    return l.lista()


def fichas_medio():
    l = Lienzo(5, 139, 166, 55)
    selector(l, 141.4, 14.4, 11, 49)
    return l.lista()


def total(clase):
    l = Lienzo(0, 0, 17, 17)
    c = {"normal": (24, 34, 38), "pasado": (178, 36, 46), "natural": HILO}[clase]
    l.disco(8.5, 8.7, 8.2, (0, 0, 0, 90))
    l.disco(8.5, 8.3, 8.1, HILO if clase != "natural" else (255, 240, 190))
    l.disco(8.5, 8.3, 7.2, c)
    return l.lista()


def renglon(n):
    l = Lienzo(5, 140, 166, 54)
    l.caja(8, 141.4 + 12.6 * n, 160, 11.4, 4, (0, 0, 0, 70))
    return l.lista()


# --- La ruleta -------------------------------------------------------------------------------------------------------------------

def rojos():
    return {int(v) for v in leer("Tapete", "ROJOS").split(",")}


def casilla(l, x, y, w, h, c, borde=HILO):
    l.caja(x, y, w, h, 6, borde)  # las esquinas, como las del contorno del modpack
    l.caja(x + 0.6, y + 0.6, w - 1.2, h - 1.2, 5.4, tono(tuple(min(255, round(v * 1.18 + 6)) for v in c), c, y, y + h))


#: El tapete: cada docena es un bloque de tres números por fila, con su botón pegado debajo. Las mismas medidas que en MenuRuleta.java: dónde empieza, lo que avanza cada bloque y cada número, y lo que mide.
BLOQUE, NUMERO, FILA = (9, 54), (17, 16.2), (36, 18, 17.2)
DOCENAS, SENCILLAS_Y = (109, 50.2, 20.8), (133, 20.8)
#: El verde de los botones, más claro que el del paño.
BOTON = (22, 98, 66)
#: Par, rojo, negro e impar en el orden del tapete: su nombre, su color, dónde empieza y lo que mide. Delante va el cero.
CERO = ("0", VERDE, 9, 16.2)
#: Las cuatro fichas, una por columna, y a su derecha el botón de apostar a varios números: dónde empieza y lo que mide.
FICHA_ANCHO, VARIOS = 17.2, (80, 88.4)
SENCILLAS = tuple((t, c, 26 + 35.5 * k, 34.7) for k, (t, c) in enumerate((("Par", BOTON), ("Rojo", ROJO), ("Negro", NEGRO), ("Impar", BOTON))))


def numero(l, x, y, c):
    """Sin filo dorado: así destacan las docenas, que sí lo llevan."""
    casilla(l, x, y, NUMERO[1], FILA[2], c, tuple(min(255, round(v * 1.5 + 30)) for v in c))


def ruleta():
    l = Lienzo(-4, 33, 184, 188)
    cuerpo(l)
    l.caja(4, 34, 168, 122, 8, HILO)
    l.caja(4.6, 34.6, 166.8, 120.8, 7.4, tono(PANO, PANO2, 34, 156))
    raya = (*HILO, 170)
    for k in (1, 2):
        l.caja(6.85 + BLOQUE[1] * k, 34.6, 0.5, 96.8, 0, raya)
    l.caja(4.6, 131.2, 166.8, 0.5, 0, raya)
    for n in range(36):
        x, y = BLOQUE[0] + BLOQUE[1] * (n // 12) + NUMERO[0] * (n % 3), FILA[0] + FILA[1] * (n % 12 // 3)
        numero(l, x, y, ROJO if n + 1 in rojos() else NEGRO)
        l.texto(str(n + 1), x + NUMERO[1] / 2, y + 11.9, 8.8, BLANCO, "ms")
    for k in range(3):
        x = BLOQUE[0] + BLOQUE[1] * k
        casilla(l, x, *DOCENAS, BOTON)
        l.texto(f"Del {12 * k + 1} al {12 * k + 12}", x + DOCENAS[1] / 2, DOCENAS[0] + 13.4, 8.6, BLANCO, "ms")
    for t, c, x, w in (CERO, *SENCILLAS):
        casilla(l, x, SENCILLAS_Y[0], w, SENCILLAS_Y[1], c)
        l.texto(t, x + w / 2, SENCILLAS_Y[0] + 13.4, 8.6, BLANCO, "ms")
    for k, v in enumerate(FICHAS):
        x = 7.4 + 18 * k
        l.caja(x, 158, FICHA_ANCHO, 16.6, 6, (0, 0, 0, 60))
        ficha(l, x + FICHA_ANCHO / 2, 165.9, 7.4, v, 6.2)
    casilla(l, VARIOS[0], 158, VARIOS[1], 16.6, (96, 30, 40))
    madera(l, 176.4, 18)
    return l.lista()


def varios():
    """El mismo botón mientras se eligen los números."""
    l = Lienzo(80, 157, 90, 19)
    l.caja(VARIOS[0], 158, VARIOS[1], 16.6, 6, (255, 240, 190))
    l.caja(VARIOS[0] + 0.7, 158.7, VARIOS[1] - 1.4, 15.2, 5.3, tono(*CLASES["oro"][1:], 158, 175))
    return l.lista()


def primero():
    """El filo del número por el que se ha empezado."""
    l, dentro = Lienzo(0, 0, 18, 19), Lienzo(0, 0, 18, 19)
    l.caja(0.2, 0.2, 17.6, 18.6, 6.6, (255, 240, 190))
    dentro.caja(1.8, 1.8, 14.4, 15.4, 5, BLANCO)
    im = l.lista()
    im.putalpha(Image.fromarray((np.asarray(im.getchannel("A")).astype(int) * (255 - np.asarray(dentro.lista().getchannel("A"))) // 255).astype("uint8")))
    return im


def tapada(ancho, alto, c, x=0.0, borde=HILO):
    """La misma casilla sin su nombre, para escribirlo apartado de la ficha. @param x lo que se corre dentro de su píxel, para caer justo encima"""
    l = Lienzo(0, 0, math.ceil(x + ancho), math.ceil(alto))
    if borde:
        casilla(l, x, 0, ancho, alto, c)
    else:
        numero(l, x, 0, c)
    return l.lista()


def con_ficha(c=(255, 244, 214), borde=HILO):
    """La ficha que lleva escrito lo que hay puesto: clara la que se está poniendo, dorada la que ya está en la mesa."""
    l = Lienzo(0, 0, 11, 11)
    l.disco(5.5, 5.9, 5.2, (0, 0, 0, 120))
    l.disco(5.5, 5.3, 5.2, borde)
    l.disco(5.5, 5.3, 4.5, c)
    return l.lista()


def salido(c):
    l = Lienzo(0, 0, 16, 15)
    l.caja(0.4, 0.3, 15.2, 14, 3, tono(tuple(min(255, round(v * 1.2 + 8)) for v in c), c, 0, 14))
    return l.lista()


# --- La carrera ------------------------------------------------------------------------------------------------------------------

def retrato(i, lado, cabeza=False):
    return (dibujos.cabeza if cabeza else dibujos.entero)(i, round(lado * E * SS))


def carrera():
    l = Lienzo(-4, 33, 184, 188)
    cuerpo(l)
    for i, nombre in enumerate(cerdos()):
        x, y = 5 + 56.5 * (i % 3), 35 + 36 * (i // 3)
        c = CALLES[i]
        l.caja(x, y, 53, 34, 6, tuple(round(v * 0.85) for v in c))
        l.caja(x + 0.8, y + 0.8, 51.4, 32.4, 5.2, tono(dibujos.mezcla((58, 32, 30), c, 0.3), dibujos.mezcla((38, 21, 24), c, 0.08), y, y + 34))
        l.pegar(retrato(i, 26, True), x + 0.4, y - 0.6)
        l.texto(nombre, x + 26.5, y + 31, 6.4, CREMA, "ms")
    madera(l, 139, 54)
    l.caja(64, 172.6, 104, 0.6, 0.3, (150, 104, 62))
    return l.lista()


def marco(x=0):
    """El filo del cerdo elegido. @param x medio píxel en la columna del medio, que es donde empieza su casilla"""
    l = Lienzo(0, 0, 56, 36)
    l.caja(x, 0, 55, 36, 7, HILO)
    dentro = Lienzo(0, 0, 56, 36)
    dentro.caja(x + 1.8, 1.8, 51.4, 32.4, 5.2, BLANCO)
    im = l.lista()
    im.putalpha(Image.fromarray((np.asarray(im.getchannel("A")).astype(int) * (255 - np.asarray(dentro.lista().getchannel("A"))) // 255).astype("uint8")))
    return im


def fichas_arriba():
    l = Lienzo(5, 107, 166, 18)
    selector(l, 107.6, 7.6, 6.6, 16.6)
    return l.lista()


def grande(i):
    l = Lienzo(0, 0, 56, 52)
    l.pegar(retrato(i, 55), 0.5, -1.5)
    return l.lista()


def ganador(i):
    l = Lienzo(0, 0, 13, 14)
    l.pegar(retrato(i, 12.6, True), 0.2, 0.4)
    return l.lista()


def en_bedrock():
    """Las fichas y los cerdos de los botones de Bedrock, que no llevan menú dibujado."""
    carpeta = RAIZ / "servidor/bedrock/textures/ui/calvos"
    for v in FICHAS:
        l = Lienzo(0, 0, 16, 16)
        ficha(l, 8, 7.6, 7.4, v, 5.8)
        l.lista().resize((64, 64), Image.Resampling.LANCZOS).save(carpeta / f"ficha_{v}.png", optimize=True)
    for i in range(6):
        l = Lienzo(0, 0, 24, 24)
        l.pegar(retrato(i, 24, True), 0, 0)
        l.lista().resize((64, 64), Image.Resampling.LANCZOS).save(carpeta / f"cerdo_{i + 1}.png", optimize=True)


# --- Las letras ------------------------------------------------------------------------------------------------------------------

#: A qué altura va la ficha en cada fila del tapete: las cuatro de números, las docenas, las sencillas y las cinco líneas que hay por encima, entre medias y por debajo de las de números.
FICHAS_Y = (42, 60, 78, 96, DOCENAS[0] + 9, SENCILLAS_Y[0] + 9, 32, 48, 66, 84, 99)
TEXTOS = [
    ("mesas_crupier", 7, 45.6), ("mesas_tu", 7, 90.6), ("mesas_total_a", 9, 59.8), ("mesas_total_b", 9, 104.8), ("mesas_banda", 8.4, 135),
    *((f"mesas_lista{n}", 7, 149.6 + 12.6 * n) for n in range(4)), ("mesas_pie", 7.4, 207.9), ("mesas_pie_chico", 6, 207.4),
    *((f"mesas_ficha{f}", 5.4, y + 7) for f, y in enumerate(FICHAS_Y)), *((f"mesas_numero{f}", 6.4, FILA[0] + FILA[1] * f + 7.1) for f in range(4)),
    ("mesas_salidos", 7.4, 188), ("mesas_docena", 7, DOCENAS[0] + 7.9), ("mesas_sencilla", 7, SENCILLAS_Y[0] + 7.9), *((f"mesas_paga{f}", 12, 49 + 36 * f) for f in range(2)), *((f"mesas_gana{f}", 5.8, 56 + 36 * f) for f in range(2)),
    ("mesas_varios", 7.4, 168.6), ("mesas_llevas", 7.4, 118.6), ("mesas_detalle0", 6.4, 149.6), ("mesas_detalle1", 6.4, 157), ("mesas_detalle2", 6.8, 168.6), ("mesas_detalle3", 11, 169.6), ("mesas_detalle4", 5.6, 182.4), ("mesas_detalle5", 5.6, 189),
]


def main():
    hoja = RES / "textures/font"
    for viejo in hoja.glob("mesas_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE4FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    pieza = lambda im, x, y, nombre: piezas(im, x, y, letras, prov, f"mesas_{nombre}")
    sola = lambda im, y, nombre: suelta(im, y, letras, prov, f"mesas_{nombre}")
    trozos = {
        "tapete": pieza(tapete(), -4, 33, "tapete"), "reglas_veintiuna": pieza(reglas(), 5, 50, "reglas"), "reloj_veintiuna": pieza(reloj(151, 35), 151, 35, "reloj_a"),
        "fichas_medio": pieza(fichas_medio(), 5, 139, "fichas_medio"), "elegida_medio": [sola(elegida(49), 140, "elegida_medio")],
        "renglon": [pieza(renglon(n), 5, 140, f"renglon{n}") for n in range(4)],
        "ruleta": pieza(ruleta(), -4, 33, "ruleta"), "elegida": [sola(elegida(16.6, FICHA_ANCHO), 157, "elegida")], "varios": pieza(varios(), 80, 157, "varios"), "primero": [sola(primero(), FILA[0] + FILA[1] * f - 1, f"primero{f}") for f in range(4)], "reloj_ruleta": pieza(reloj(151, 176, False), 151, 176, "reloj_b"),
        "tapada": [[sola(tapada(NUMERO[1], FILA[2], c, borde=None), FILA[0] + FILA[1] * f, f"tapada{f}{k}") for k, c in enumerate((ROJO, NEGRO))] for f in range(4)],
        "tapada_docena": [sola(tapada(*DOCENAS[1:], BOTON), DOCENAS[0], "tapada_docena")], "tapada_sencilla": [sola(tapada(w, SENCILLAS_Y[1], c, x % 1), SENCILLAS_Y[0], f"tapada_sencilla{k}") for k, (_, c, x, w) in enumerate((CERO, *SENCILLAS))],
        "ficha": [sola(con_ficha(), y, f"ficha{f}") for f, y in enumerate(FICHAS_Y)], "ficha_mesa": [sola(con_ficha(HILO, (122, 76, 22)), y, f"ficha_mesa{f}") for f, y in enumerate(FICHAS_Y)],
        "salido": [sola(salido(c), 178, f"salido{k}") for k, c in enumerate((VERDE, ROJO, NEGRO))],
        "carrera": pieza(carrera(), -4, 33, "carrera"), "marco_cerdo": [sola(marco(x), 34 + 36 * f, f"marco{f}{'b' if x else 'a'}") for f in range(2) for x in (0, 0.5)], "retrato": [sola(grande(i), 140, f"retrato{i}") for i in range(6)], "ganador": [sola(ganador(i), 176, f"ganador{i}") for i in range(6)],
        "fichas_arriba": pieza(fichas_arriba(), 5, 107, "fichas_arriba"), "elegida_arriba": [sola(elegida(16.6), 107, "elegida_arriba")], "reloj_carrera": pieza(reloj(151, 140, False), 151, 140, "reloj_c"),
    }
    for clase in CLASES:
        trozos[f"pie_{clase}"] = [pieza(pie(clase, x, w), int(x), 198, f"pie_{clase}{n}") for n, (x, w) in enumerate(PIE)]
    for f, cual in enumerate(("total_a", "total_b")):
        trozos[cual] = [sola(total(c), FILAS_CARTAS[f] + 10, f"{cual}_{c}") for c in ("normal", "pasado", "natural")]
    # Una sola imagen para todas las cartas: las dos filas del menú y las de la mesa.
    im = baraja()
    im = im.quantize(255, Image.Quantize.FASTOCTREE)
    p = im.getpalette("RGBA")
    im.putpalette([255 if k % 4 == 3 and v > 247 else v for k, v in enumerate(p)], "RGBA")
    im.save(hoja / "mesas_cartas.png", optimize=True)
    for f, cual in enumerate(("naipes", "naipes_tuyos")):
        cs = [chr(next(letras)) for _ in range(53)]
        trozos[cual] = cs
        prov.append({"type": "bitmap", "file": "calvoscraft:font/mesas_cartas.png", "height": CARTA[1], "ascent": TITULO[1] - FILAS_CARTAS[f], "chars": ["".join(cs[k:k + 13]).ljust(13, "\0") for k in range(0, 53, 13)]})
    fuentes = RES / "font"
    (fuentes / "mesas.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    cs = [chr(0xE000 + k) for k in range(53)]
    escala = EN_MESA[0] / (CARTA[1] * E)
    tira, ancho = tiras(round(ASOMA / escala))
    tira = tira.quantize(255, Image.Quantize.FASTOCTREE)
    tira.save(hoja / "mesas_tiras.png", optimize=True)
    (fuentes / "cartas.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": {"\ue0f0": ASOMA - int(ancho * escala + 0.5) - 1}},
        {"type": "bitmap", "file": "calvoscraft:font/mesas_cartas.png", "height": EN_MESA[0], "ascent": EN_MESA[1], "chars": ["".join(cs[k:k + 13]).ljust(13, "\0") for k in range(0, 53, 13)]},
        {"type": "bitmap", "file": "calvoscraft:font/mesas_tiras.png", "height": EN_MESA[0], "ascent": EN_MESA[1], "chars": ["".join(chr(ord(c) + 0x40) for c in cs[k:k + 13]).ljust(13, "\0") for k in range(0, 53, 13)]},
    ]}, indent=1) + "\n")
    fichas_sueltas().save(hoja / "mesas_fichas.png", optimize=True)
    (fuentes / "fichas.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": {"\ue0f0": 10}},
        {"type": "bitmap", "file": "calvoscraft:font/mesas_fichas.png", "height": 9, "ascent": 8, "chars": ["".join(chr(0xE000 + k) for k in range(4))]},
    ]}, indent=1) + "\n")
    en_bedrock()
    medidas = dict(escritura(*t) for t in TEXTOS)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_mesas.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (3 * 184 * E, 187 * E), (90, 90, 100, 255))
        for n, im in enumerate((tapete(), ruleta(), carrera())):
            todo.alpha_composite(im, (n * 184 * E, 0))
        en = lambda im, n, x, y: todo.alpha_composite(im, (round((n * 184 + x + 4) * E), round((y - 33) * E)))
        for k, c in enumerate((0, 23, 52)):
            en(carta(c), 0, 40 + 17 * k, 38)
        for k, c in enumerate((12, 9 + 13 * 3, 36)):
            en(carta(c), 0, 40 + 17 * k, 83)
        en(fichas_medio(), 0, 5, 139)
        en(elegida(49), 0, 49, 140)
        en(total("normal"), 0, 103, 48)
        en(total("natural"), 0, 103, 93)
        en(reloj(0, 0), 0, 151, 35)
        en(tapada(NUMERO[1], FILA[2], ROJO, borde=None), 1, 9, 36)
        en(con_ficha(), 1, 15, 42)
        en(tapada(*DOCENAS[1:], BOTON), 1, 63, DOCENAS[0])
        en(con_ficha(HILO, (122, 76, 22)), 1, 83, DOCENAS[0] + 9)
        en(elegida(16.6), 1, 7, 157)
        en(reloj(0, 0, False), 1, 151, 176)
        en(salido(ROJO), 1, 8, 178)
        en(marco(), 2, 4, 34)
        en(fichas_arriba(), 2, 5, 107)
        en(grande(0), 2, 6, 140)
        en(ganador(1), 2, 100, 176)
        for n in range(3):
            en(pie("otro", 5, 53), n, 5, 198)
            en(pie("oro", *PIE[3]) if n != 1 else pie("oro", *PIE[2]), n, 61 if n != 1 else 118, 198)
        todo.convert("RGB").save(sys.argv[1])
