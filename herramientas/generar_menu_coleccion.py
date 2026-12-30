#!/usr/bin/env python3
"""Dibuja «Mi perfil» (lo pendiente y el progreso) y «Mi colección», todo lo que un jugador gana o compra. Mismo sistema que generar_menu_monedas.py, del que toma las fotos y los iconos.

A la izquierda, las piezas; a la derecha, la elegida en grande. Las fotos salen de los modelos del juego: antes hay que generar esos.
Lo que falta por conseguir es el mismo dibujo, que el juego oscurece: aquí no se repite.
    python3 generar_menu_coleccion.py
"""
import json
import math
import re
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageFont

import generar_tarjetas as tarjetas
from generar_menu_ivy import BLANCO, CARTA, CARTA2, CIELO, CORAL, E, ESPACIOS, LILA, LINEA, NOCHE, ORO, RAIZ, RES, SUAVE, TITULO, VERDE, Lienzo, piezas
from generar_menu_misiones import BARRA_VACIA, DATOS, FINO, VECINOS
from generar_menu_monedas import ALTOS, ENTRADAS, LETRAS, OBRAS, calvo, foto, i_entrada, i_obra, i_titulo
from retrato_ivy import Foto

LETRAS = [*LETRAS, "’"]
GORROS = re.findall(r'gorro\(Rareza\.\w+, "(\w+)"', tarjetas.PREMIOS)
AURAS = {"musica": tarjetas.nota, "petalos": tarjetas.petalo, "amor": tarjetas.corazon, "fuego": tarjetas.llama, "brillo": None}
#: Las cinco líneas del principio, una por fila del cofre.
FILAS = [35.6 + 18 * n for n in range(5)]
#: Donde empieza cada fila de piezas, y las dos de las grandes.
CHICAS, GRANDES, PESTANAS = (34, 52, 70), (34, 70), 88
#: La foto de la elegida: sitio y medida.
VISTA = (118, 36, 53, 42)
#: Los colores de cada estado: borde y fondo. Falta, falta y elegida, la tiene, la tiene y elegida, en uso, en uso y elegida.
ESTADOS = ((40, 55, 90), (20, 30, 54)), (ORO, (30, 40, 64)), (LINEA, CARTA2), (ORO, (52, 66, 100)), (VERDE, (34, 66, 74)), (ORO, (34, 66, 74))
G = E * 3


def i_gorro(l, x, y):
    """Una chistera."""
    l.caja(x - 3.6, y - 5, 7.2, 8.6, 1, BLANCO)
    l.caja(x - 5.8, y + 2.4, 11.6, 2.2, 1.1, BLANCO)
    l.caja(x - 3.6, y + 0.2, 7.2, 1.6, 0, (186, 84, 92))


def i_aura(l, x, y):
    """Un destello grande y dos pequeños."""
    for cx, cy, r in ((x - 0.8, y + 0.6, 5.2), (x + 4.2, y - 4, 2.2), (x + 3.8, y + 4.2, 1.8)):
        l.forma([(cx + q * math.sin(a), cy - q * math.cos(a)) for a, q in ((math.pi * k / 4, r * 0.3 if k % 2 else r) for k in range(8))], BLANCO)


def i_mision(l, x, y):
    """Una hoja con su lista."""
    l.caja(x - 4.2, y - 5, 8.4, 10, 1.4, BLANCO)
    for k in range(3):
        l.trazo([(x - 1.2, y - 2.6 + 2.6 * k), (x + 2.4, y - 2.6 + 2.6 * k)], 1, (196, 138, 40))
        l.disco(x - 2.8, y - 2.6 + 2.6 * k, 0.6, (196, 138, 40))


def i_encargo(l, x, y):
    """Una diana."""
    for r, color in ((5.2, BLANCO), (3.7, (206, 84, 92)), (2.2, BLANCO), (0.9, (206, 84, 92))):
        l.disco(x, y, r, color)


def i_regalo(l, x, y):
    """Un paquete con su lazo."""
    lazo = (142, 108, 214)
    l.caja(x - 4.4, y - 0.8, 8.8, 5.8, 0.9, BLANCO)
    l.caja(x - 5.2, y - 2.8, 10.4, 2.8, 0.8, BLANCO)
    l.caja(x - 0.8, y - 2.8, 1.6, 7.8, 0, lazo)
    for d in (-1, 1):
        l.trazo([(x, y - 2.9), (x + 2.6 * d, y - 5.2), (x + 3 * d, y - 3.4), (x, y - 2.9)], 0.9, BLANCO)


def i_coleccion(l, x, y):
    """Una copa."""
    l.forma([(x - 3.4, y - 5), (x + 3.4, y - 5), (x + 2.8, y - 0.4), (x + 0.9, y + 1.4), (x - 0.9, y + 1.4), (x - 2.8, y - 0.4)], BLANCO)
    for d in (-1, 1):
        l.trazo([(x + 3.2 * d, y - 4), (x + 5 * d, y - 3.8), (x + 4.4 * d, y - 1.2), (x + 2.6 * d, y - 0.8)], 0.9, BLANCO)
    l.caja(x - 0.7, y + 1, 1.4, 2.6, 0, BLANCO)
    l.caja(x - 2.8, y + 3.2, 5.6, 1.8, 0.7, BLANCO)


def i_progreso(l, x, y):
    """Una montaña con su bandera."""
    l.forma([(x - 5.6, y + 4.6), (x - 0.4, y - 2.4), (x + 5.6, y + 4.6)], BLANCO)
    l.trazo([(x - 0.4, y - 2), (x - 0.4, y - 5.4)], 0.9, BLANCO)
    l.forma([(x - 0.4, y - 5.8), (x + 3.4, y - 4.5), (x - 0.4, y - 3.2)], (255, 226, 140))


def i_pico(l, x, y):
    l.trazo([(x - 3.8, y + 4.4), (x + 2, y - 1.8)], 1.6, BLANCO)
    l.trazo([(x - 2.6, y - 4.2), (x + 1.6, y - 3.4), (x + 3.8, y - 0.8), (x + 4.4, y + 3)], 1.7, BLANCO)


def i_llama(l, x, y):
    l.forma([(x, y - 5.6), (x + 2.6, y - 2), (x + 3.4, y - 3), (x + 4.4, y + 1.4), (x + 2.8, y + 4.4), (x, y + 5.2), (x - 2.8, y + 4.4), (x - 4.4, y + 1.4), (x - 2.6, y - 1.4)], BLANCO)
    l.forma([(x, y - 0.6), (x + 2, y + 2.4), (x + 0.9, y + 4.2), (x - 0.9, y + 4.2), (x - 2, y + 2.4)], (222, 96, 70))


def i_ojo(l, x, y):
    """El ojo de ender."""
    l.disco(x, y, 5, BLANCO)
    l.disco(x, y, 3.6, (70, 150, 130))
    l.forma([(x, y - 3), (x + 1.3, y), (x, y + 3), (x - 1.3, y)], (18, 40, 44))


def i_brujula(l, x, y):
    l.disco(x, y, 5.2, BLANCO)
    l.disco(x, y, 4, (52, 92, 150))
    l.forma([(x + 2.4, y - 2.4), (x + 0.9, y + 0.9), (x - 0.9, y - 0.9)], (240, 110, 104))
    l.forma([(x - 2.4, y + 2.4), (x + 0.9, y + 0.9), (x - 0.9, y - 0.9)], BLANCO)


def i_espiga(l, x, y):
    l.trazo([(x, y + 5), (x, y - 3)], 0.9, BLANCO)
    l.forma([(x, y - 6), (x + 1.4, y - 4), (x, y - 2), (x - 1.4, y - 4)], BLANCO)
    for k in range(3):
        for d in (-1, 1):
            l.forma([(x + 0.3 * d, y + 0.4 + 2 * k - 1), (x + 3.4 * d, y - 2.6 + 2 * k - 0.6), (x + 3 * d, y - 0.2 + 2 * k - 0.6)], BLANCO)


#: Los renglones de «Mi perfil» y los de los progresos del juego. El orden es el de MenuPerfil.java.
PERFIL = (("Misiones", (226, 160, 52), i_mision), ("Encargos", CORAL, i_encargo), ("Regalo de hoy", LILA, i_regalo), ("Mi colección", (72, 168, 120), i_coleccion), ("Progresos", CIELO, i_progreso))
PROGRESOS = (("Supervivencia", (150, 124, 92), i_pico), ("El Nether", (206, 78, 62), i_llama), ("El End", (70, 150, 130), i_ojo), ("Aventura", (74, 124, 196), i_brujula), ("Granja", (206, 158, 58), i_espiga))


def renglones(cuales):
    """Cinco renglones con sitio para un detalle, una cuenta y una barra."""
    l = Lienzo(4, 34, 168, 92)
    for y, (nombre, color, icono) in zip(FILAS, cuales):
        l.caja(5, y + 1, 166, 15.8, 5, (10, 16, 32))
        l.caja(5, y, 166, 15.8, 5, CARTA2)
        l.caja(5.8, y + 0.8, 164.4, 14.2, 4.3, CARTA)
        l.caja(7.4, y + 1.4, 13, 13, 3.6, color)
        icono(l, 13.9, y + 7.9)
        l.texto(nombre, 24, y + 7.4, 6.8, BLANCO)
        l.trazo([(163.6, y + 5.2), (166.2, y + 7.9), (163.6, y + 10.6)], 1.1, SUAVE)
    return l.lista()


def encargos():
    """Los mismos cinco, sin nombre: lo escribe el juego. Delante va el objeto de cada uno, que ocupa toda la altura."""
    l = Lienzo(4, 34, 168, 92)
    for y, color in zip(FILAS, (CORAL, *[(58, 78, 118)] * 3, (196, 150, 54))):
        l.caja(5, y + 1, 166, 15.8, 5, (10, 16, 32))
        l.caja(5, y, 166, 15.8, 5, color)
        l.caja(26, y, 145, 15.8, 5, CARTA2)
        l.caja(5.8, y + 0.8, 24, 14.2, 4.3, tuple(round(c * 0.42 + f * 0.58) for c, f in zip(color, CARTA)))
        l.caja(26.6, y + 0.8, 143.6, 14.2, 4.3, CARTA)
        l.trazo([(163.6, y + 5.2), (166.2, y + 7.9), (163.6, y + 10.6)], 1.1, SUAVE)
    return l.lista()


def barra(ancho, alto, n):
    """De 0 a 20 partes. Con algo hecho, siempre se ve."""
    l = Lienzo(0, 0, ancho, alto)
    l.caja(0, 0, ancho, alto, alto / 2, BARRA_VACIA)
    if n:
        l.caja(0, 0, max(alto, ancho * n / 20), alto, alto / 2, VERDE if n == 20 else ORO)
    return l.lista()


def aviso():
    """En la esquina del icono: hay algo que recoger."""
    l = Lienzo(0, 0, 8, 8)
    l.disco(4, 4, 3.6, CARTA)
    l.disco(4, 4, 2.8, (255, 92, 92))
    l.caja(3.5, 2.2, 1, 2.2, 0.4, BLANCO)
    l.disco(4, 5.5, 0.6, BLANCO)
    return l.lista()


def atras():
    """Volver, en la cabecera: del tamaño del ojo de la libreta."""
    l = Lienzo(0, 0, 18, 13)
    l.caja(0, 0.4, 18, 12, 6, (20, 26, 44, 235))
    l.trazo([(12.6, 6.4), (5.6, 6.4)], 1.3, BLANCO)
    l.trazo([(8.4, 3.6), (5.4, 6.4), (8.4, 9.2)], 1.3, BLANCO)
    return l.lista()


def logro(hecho):
    """La casilla de un progreso: encima va su objeto."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.5, 0.5, 17, 17, 3.6, VERDE if hecho else LINEA)
    l.caja(1.2, 1.2, 15.6, 15.6, 3, (34, 66, 74) if hecho else CARTA)
    return l.lista()


def inicio():
    l = Lienzo(4, 34, 168, 92)
    for y, nombre, color, icono in zip(FILAS, ("Títulos", "Gorros", "Auras", "Entradas", "Estatuas"), (LILA, CORAL, (236, 176, 62), VERDE, CIELO), (i_titulo, i_gorro, i_aura, i_entrada, i_obra)):
        l.caja(5, y + 1, 166, 15.8, 5, (10, 16, 32))
        l.caja(5, y, 166, 15.8, 5, CARTA2)
        l.caja(5.8, y + 0.8, 164.4, 14.2, 4.3, CARTA)
        l.caja(7.4, y + 1.4, 13, 13, 3.6, color)
        icono(l, 13.9, y + 7.9)
        l.texto(nombre, 25, y + 10.4, 7.4, BLANCO)
        l.trazo([(163.6, y + 5.2), (166.2, y + 7.9), (163.6, y + 10.6)], 1.1, SUAVE)
    return l.lista()


def panel():
    """La ficha de la derecha."""
    l = Lienzo(116, 34, 56, 72)
    l.caja(117, 34.5, 54, 70.5, 6, LINEA)
    l.caja(117.8, 35.3, 52.4, 68.9, 5.3, CARTA)
    return l.lista()


def disco():
    """Detrás de la foto, en blanco: el juego lo tiñe del color de su rareza."""
    l = Lienzo(*VISTA)
    l.disco(VISTA[0] + 26, VISTA[1] + 22, 19.4, BLANCO)
    return l.lista()


def marco(ancho, alto, estado):
    l = Lienzo(0, 0, ancho, alto)
    borde, fondo = ESTADOS[estado]
    l.caja(0.6, 0.9, ancho - 1.2, alto - 1.2, 4, borde)
    l.caja(1.4, 1.7, ancho - 2.8, alto - 2.8, 3.3, fondo)
    if estado > 3:
        l.disco(ancho - 3.9, 4.3, 2.9, VERDE)
        l.trazo([(ancho - 5.2, 4.4), (ancho - 4.2, 5.4), (ancho - 2.5, 3.4)], 0.8, BLANCO)
    return l.lista()


def pestana(ancho, elegida):
    l = Lienzo(0, 0, ancho, 18)
    if elegida:
        l.caja(0.6, 3, ancho - 1.2, 13, 6, (124, 92, 196))
    else:
        l.caja(0.6, 3, ancho - 1.2, 13, 6, LINEA)
        l.caja(1.3, 3.7, ancho - 2.6, 11.6, 5.3, NOCHE)
    return l.lista()


def bocadillo():
    """El fondo de un mensaje del chat: el título y el nombre los escribe el juego."""
    l = Lienzo(*VISTA)
    x, y = VISTA[:2]
    l.caja(x + 1.2, y + 1.6, 50, 17.4, 4.4, (10, 14, 28))
    l.forma([(x + 21, y + 18), (x + 26, y + 23), (x + 29, y + 18)], (10, 14, 28))
    f = Foto(20 * G, 40, -99, math.radians(-24), math.radians(-7))
    calvo(f)
    im = recorte(f.revelar())
    k = 20 * G / im.height
    im = im.resize((round(im.width * k), 20 * G), Image.Resampling.LANCZOS)
    l.im.alpha_composite(im, (26 * G - im.width // 2, l.im.height - im.height))
    return l.lista()


def recorte(im):
    return im.crop(im.getbbox())


def encajar(im, ancho, alto, abajo=False):
    """A ese tamaño como mucho, centrado; abajo, apoyado en el borde."""
    im = recorte(im)
    k = min(ancho * E / im.width, alto * E / im.height)
    im = im.resize((max(1, round(im.width * k)), max(1, round(im.height * k))), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (ancho * E, alto * E))
    hoja.alpha_composite(im, ((hoja.width - im.width) // 2, hoja.height - im.height if abajo else (hoja.height - im.height) // 2))
    return hoja


def retrato(cual, cuerpo=False):
    """Un calvo con eso puesto."""
    f = Foto(1000, 64, -99, math.radians(-24), math.radians(-7))
    if cuerpo:
        f = Foto(1000, 90, -99, math.radians(-24), math.radians(-7))
        f.modelo(cual[0], np.array((0, -30.6, 0)) - 8)
        calvo(f, cual[1], True)
    elif cual.startswith("obra/"):
        calvo(f, cual)
    else:
        calvo(f)
        f.modelo(cual, np.zeros(3) - 8)
    return f.revelar()


def solo(cual):
    """Eso, sin nadie debajo: en pequeño se distingue mejor."""
    f = Foto(700, 56, -99, math.radians(-24), math.radians(-14))
    f.modelo(cual, np.zeros(3) - 8)
    return f.revelar()


def brillo():
    im = Image.new("RGBA", (16, 16))
    for cx, cy, r in ((7, 8, 6), (13, 3, 2)):
        for d in range(-r, r + 1):
            for x, y in ((cx + d, cy), (cx, cy + d)):
                if 0 <= x < 16 and 0 <= y < 16:
                    im.putpixel((x, y), (255, 238, 150, 255) if abs(d) < r - 1 else (255, 206, 84, 255))
    for x, y in ((6, 7), (8, 7), (6, 9), (8, 9)):
        im.putpixel((x, y), (255, 238, 150, 255))
    return tarjetas.contorno(im, (120, 78, 20, 255))


def aura(clave, ancho, alto):
    """Un calvo con sus partículas flotando alrededor."""
    k = 4
    hoja = Image.new("RGBA", (ancho * E * k // 2, alto * E * k // 2))
    f = Foto(1000, 64, -99, math.radians(-24), math.radians(-7))
    calvo(f)
    im = recorte(f.revelar())
    h = round(hoja.height * 0.68)
    im = im.resize((round(im.width * h / im.height), h), Image.Resampling.LANCZOS)
    hoja.alpha_composite(im, ((hoja.width - im.width) // 2, hoja.height - h))
    dibujo = AURAS[clave]() if AURAS[clave] else brillo()
    for x, y, lado in ((0.2, 0.36, 0.25), (0.37, 0.13, 0.2), (0.63, 0.17, 0.26), (0.82, 0.42, 0.21), (0.14, 0.68, 0.16)):
        n = round(hoja.height * lado / 16) * 16
        d = dibujo.resize((n, n), Image.Resampling.NEAREST)
        hoja.alpha_composite(d, (max(0, round(hoja.width * x - n / 2)), max(0, round(hoja.height * y - n / 2))))
    return hoja.resize((ancho * E, alto * E), Image.Resampling.LANCZOS)


def titulo_chico():
    l = Lienzo(0, 0, 14, 14)
    i_titulo(l, 7, 7)
    return l.lista()


def dibujar(que):
    """Lo grande y lo pequeño de cada pieza. @param que su clave y de qué clase es"""
    clase, clave, cual = que
    an, al = VISTA[2:]
    if clase == "gorro":
        return encajar(retrato(cual), an - 3, al, True), encajar(solo(cual), 14, 14)
    if clase == "figura":
        return encajar(retrato(cual, True), an - 3, al, True), encajar(retrato(cual, True), 14, 14)
    if clase == "miniatura":
        im = foto(cual[0], an - 3, al, -24, -12, 60, *cual[1:])
        return encajar(im, an - 3, al, True), encajar(im, 14, 14)
    if clase == "entrada":
        im = foto(f"entrada/{clave}", an - 3, al, -24, -12)
        return encajar(im, an - 3, al), encajar(im, 32, 30)
    return aura(clave, an - 3, al), aura(clave, 32, 30)


class Hoja:
    """Dibujos del mismo tamaño en un solo archivo, que se pueden poner en varias alturas. El sitio a lo ancho lo pone el juego (Lamina.en)."""

    def __init__(self, nombre, dibujos, alturas, letras, prov, por_fila=16):
        w, h = dibujos[0].size
        filas = math.ceil(len(dibujos) / por_fila)
        hoja = Image.new("RGBA", (w * min(por_fila, len(dibujos)), h * filas))
        for i, d in enumerate(dibujos):
            d = d.copy()
            # El juego mide cada letra hasta su último píxel visible: así miden todas lo mismo.
            if d.getpixel((w - 1, 0))[3] == 0:
                d.putpixel((w - 1, 0), (0, 0, 0, 1))
            hoja.paste(d, (i % por_fila * w, i // por_fila * h))
        archivo = f"coleccion_{nombre}.png"
        hoja.save(RES / "textures/font" / archivo, optimize=True)
        self.letras = []
        for y in alturas:
            suyas = [chr(next(letras)) for _ in dibujos]
            relleno = suyas + ["\0"] * (-len(suyas) % por_fila if filas > 1 else 0)
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}", "height": h // E, "ascent": TITULO[1] - y, "chars": ["".join(relleno[k:k + por_fila]) for k in range(0, len(relleno), por_fila)]})
            self.letras.append(suyas)


def main():
    for viejo in (RES / "textures/font").glob("coleccion_*.png"):
        viejo.unlink()
    letras = iter(range(0xE800, 0xF000))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {n: piezas(im, x, y, letras, prov, f"coleccion_{n}") for n, im, x, y in (("inicio", inicio(), 4, 34), ("perfil", renglones(PERFIL), 4, 34), ("progresos", renglones(PROGRESOS), 4, 34), ("encargos", encargos(), 4, 34), ("panel", panel(), 116, 34))}
    que = [("gorro", f"gorro_{n}", f"gorro_{n}") for n in GORROS] + [("gorro", f"vecinos/{n}", f"vecinos/{n}") for n in VECINOS] + [("gorro", "obra/corona_creeper", "obra/corona_creeper")]
    for clave, (_, *cabeza, figura, miniatura) in OBRAS.items():
        que += [("gorro", c[0], c[0]) for c in cabeza] + [("figura", f"{clave}/figura", figura), ("miniatura", f"{clave}/miniatura", miniatura)]
    grandes = [("entrada", n, None) for n in ENTRADAS] + [("aura", n, None) for n in AURAS]
    with ProcessPoolExecutor(3) as e:
        hechos = list(e.map(dibujar, que + grandes))
    vistas = Hoja("vista", [v for v, _ in hechos], (VISTA[1],), letras, prov, 8).letras[0]
    chicos = Hoja("icono", [titulo_chico(), *(c for _, c in hechos[:len(que)])], [y + 2 for y in CHICAS], letras, prov).letras
    medianos = Hoja("mediano", [c for _, c in hechos[len(que):]], [y + 3 for y in GRANDES], letras, prov).letras
    trozos["vistas"] = {q[1]: v for q, v in zip(que + grandes, vistas)}
    trozos["iconos"] = {clave: [fila[i] for fila in chicos] for i, clave in enumerate(["titulo", *(q[1] for q in que)])}
    trozos["medianos"] = {q[1]: [fila[i] for fila in medianos] for i, q in enumerate(grandes)}
    trozos["disco"] = Hoja("disco", [disco()], (VISTA[1],), letras, prov).letras[0][0]
    trozos["bocadillo"] = Hoja("bocadillo", [bocadillo()], (VISTA[1],), letras, prov).letras[0][0]
    for nombre, ancho, alto, alturas in (("chico", 18, 18, CHICAS), ("ficha", 54, 18, CHICAS), ("grande", 36, 36, GRANDES)):
        trozos[f"marco_{nombre}"] = Hoja(f"marco_{nombre}", [marco(ancho, alto, n) for n in range(6)], alturas, letras, prov, 6).letras
    trozos["pestanas"] = {str(n): Hoja(f"pestana{n}", [pestana(108 // n, q) for q in (False, True)], (PESTANAS,), letras, prov).letras[0] for n in (2, 3)}
    trozos["barras"] = Hoja("barra", [barra(42, 3, n) for n in range(21)], [round(y + 10.4) for y in FILAS], letras, prov, 11).letras
    # Una letra del juego mide como mucho 256 píxeles: la barra larga va en dos mitades.
    enteras = [barra(126, 5, n) for n in range(21)]
    mitades = Hoja("barra_total", [b.crop((x * E, 0, (x + 63) * E, b.height)) for x in (0, 63) for b in enteras], (25,), letras, prov, 7).letras[0]
    trozos["barra"] = [[mitades[n], mitades[21 + n]] for n in range(21)]
    trozos["avisos"] = [x[0] for x in Hoja("aviso", [aviso()], [round(y - 1.4) for y in FILAS], letras, prov).letras]
    trozos["atras"] = Hoja("atras", [atras()], (18,), letras, prov).letras[0][0]
    trozos["logros"] = Hoja("logro", [logro(h) for h in (False, True)], (35, 53, 71, 89), letras, prov).letras
    fuentes = RES / "font"
    (fuentes / "coleccion_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (
        *((f"fila{i}", 6.2, y + 10.2) for i, y in enumerate(FILAS)), *((f"renglon{i}", 6.8, y + 7.4) for i, y in enumerate(FILAS)), *((f"detalle{i}", 5.6, y + 13.4) for i, y in enumerate(FILAS)), *((f"cuenta{i}", 5.8, y + 7.6) for i, y in enumerate(FILAS)), *((f"ficha{i}", 6.2, y + 11.4) for i, y in enumerate(CHICAS)), ("pestana", 5.8, PESTANAS + 11.6),
        ("nombre", 6.8, 87.6), ("nombre0", 6.4, 84.6), ("nombre1", 6.4, 91.6), ("pie", 5.8, 100.2), ("bocadillo0", 6, VISTA[1] + 9), ("bocadillo1", 5.4, VISTA[1] + 16),
    ):
        (fuentes / f"coleccion_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_coleccion.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
