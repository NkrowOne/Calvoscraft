#!/usr/bin/env python3
"""Las ventanas que mandan los mods del servidor con dibujo propio (olla, estanterías, buzón, cubo de basura y mesa de carpintería), con el aspecto de las demás. Las pone VentanasDeMods.java.

  python3 herramientas/generar_ventanas_mods.py [ver.png]

Las casillas están donde las pone cada mod: si uno cambia de sitio las suyas, cambiarlas aquí. Los botones y las flechas son objetos del mod, y sus dibujos se guardan en resourcepacks/servidor/data para sustituir a los suyos.
"""
import json
import sys

import numpy as np
from PIL import Image

from generar_contenedores import ARTE, AZUL, AZUL2, BOTON, CASILLA, CHAPA, HONDO, LINEA, PANEL, TARJETA
from generar_menu_ivy import BLANCO, CLARO, E, ESPACIOS, ORO2, RAIZ, RES, TITULO, Lienzo, piezas, tono

SERVIDOR = RAIZ / "mod/src/main/resources/resourcepacks/servidor/data"


def tinte(rampa, gris):
    """El color que le toca a ese gris en una rampa de generar_contenedores.py: así, si allí cambia el tono, cambia también aquí."""
    return tuple(round(float(np.interp(gris, [g for g, _ in rampa], [c[k] for _, c in rampa]))) for k in range(3))


#: Las siluetas que dicen qué va en cada sitio, lo que está apagado y el contorno.
SILUETA, APAGADO, FILO = tinte(ARTE, 0x60), tinte(ARTE, 0x37), tinte(ARTE, 0)
#: La letra de las explicaciones, que va sobre el panel.
SUAVE = (206, 219, 243)
#: Los botones: el filo y la cara, de arriba abajo.
FILO_BOTON, CARA_BOTON = (tinte(BOTON, 0xE0), tinte(BOTON, 0x90)), (tinte(BOTON, 0xC6), tinte(BOTON, 0x55))


def columna(c):
    return 8 + 18 * c


def fila(f):
    return 18 + 18 * f


def tarjeta(l, c, f, w=1, h=1, color=TARJETA):
    """La que va detrás de unas casillas."""
    l.caja(columna(c) - 2.2, fila(f) - 2.2, 18 * w + 2.4, 18 * h + 2.4, 3.6, color)


def casilla(l, c, f, color=CASILLA):
    l.caja(columna(c) - 0.3, fila(f) - 0.3, 16.6, 16.6, 2.6, color)


def cuadricula(l, c, f, w, h, fondo=TARJETA, color=CASILLA):
    tarjeta(l, c, f, w, h, fondo)
    for i in range(w * h):
        casilla(l, c + i % w, f + i // w, color)


def ventana(filas):
    """El panel de un cofre de tantas filas, con la franja del título y el inventario. Sobresale dos puntos, para que no asome por las esquinas el cofre que tapa."""
    h = 113 + 18 * filas
    l = Lienzo(-4, -4, 184, h + 8)
    l.caja(-2, -2, 180, h + 4, 8.6, FILO)
    l.caja(-1.3, -1.3, 178.6, h + 2.6, 8, LINEA)
    l.caja(-0.5, -0.5, 177, h + 1, 7.3, PANEL)
    l.caja(-0.5, -0.5, 177, 20, 7.3, tono(AZUL, AZUL2, 1, 15))
    l.caja(-0.5, 14, 177, 8, 0, PANEL)
    l.caja(-0.5, 14, 177, 0.7, 0, tinte(CHAPA, 0x37))
    y = 31 + 18 * filas
    l.caja(5.8, y - 2.2, 164.4, 56.4, 3.6, TARJETA)
    l.caja(5.8, y + 55.8, 164.4, 20.4, 3.6, TARJETA)
    for f in range(4):
        for c in range(9):
            l.caja(columna(c) - 0.3, y + 18 * f + (4 if f == 3 else 0) - 0.3, 16.6, 16.6, 2.6, CASILLA)
    return l


def llama(l, x, y, s, fuera, dentro, centro):
    """Una llama con la base en ese punto."""
    for k, color in ((1, fuera), (0.66, dentro), (0.36, centro)):
        q = s * k
        l.disco(x, y - 2.7 * q, 2.7 * q, color)
        l.forma([(x - 2.55 * q, y - 3.6 * q), (x - 1.9 * q, y - 6 * q), (x - 0.7 * q, y - 5.2 * q), (x + 0.5 * q, y - 9 * q), (x + 1.7 * q, y - 6 * q), (x + 2.6 * q, y - 3.4 * q)], color)


def fuego(l, x, y, encendido):
    """Tres llamas sobre un leño: lo que hay debajo de la olla."""
    tonos = ((236, 104, 32), (252, 176, 52), (255, 236, 160)) if encendido else (SILUETA,) * 3
    llama(l, x - 4.6, y - 1.6, 0.62, *tonos)
    llama(l, x + 4.6, y - 1.6, 0.62, *tonos)
    llama(l, x, y - 1.6, 0.98, *tonos)
    l.caja(x - 7, y - 1.9, 14, 2.9, 1.4, (122, 84, 46) if encendido else SILUETA)
    if encendido:
        l.caja(x - 6, y - 1.5, 9, 0.9, 0.4, (164, 118, 68))


def flecha(l, x, y, w, color):
    """Hacia la derecha, con la punta a la altura y."""
    l.caja(x, y - 1.7, w - 5, 3.4, 1.2, color)
    l.forma([(x + w - 7.4, y - 5.6), (x + w, y), (x + w - 7.4, y + 5.6)], color)


def cuenco(l, x, y, color, dentro):
    l._capa(lambda d: d.pieslice((*l._p(x - 5.2, y - 6), *l._p(x + 5.2, y + 5)), 0, 180, fill=255), color)
    l._capa(lambda d: d.ellipse((*l._p(x - 5.2, y - 2.6), *l._p(x + 5.2, y + 1.4)), fill=255), color)
    l._capa(lambda d: d.ellipse((*l._p(x - 4, y - 1.8), *l._p(x + 4, y + 0.6)), fill=255), dentro)


def olla():
    l = ventana(3)
    cuadricula(l, 1, 0, 3, 2)
    fuego(l, 52, 68.8, False)
    # La flecha que se llena, debajo de la dorada.
    flecha(l, 85, 26.5, 22, APAGADO)
    # La olla, con sus asas, alrededor del plato que se está haciendo.
    x = columna(6) + 8
    l.caja(x - 16.4, 23, 32.8, 4.6, 2.3, LINEA)
    for m, color in ((0, LINEA), (0.8, TARJETA)):
        l.caja(x - 13.4 + m, 16.2 + m, 26.8 - 2 * m, 25 - 2 * m, 7 - m, color)
        l.caja(x - 13.4 + m, 16.2 + m, 26.8 - 2 * m, 12, 2 - m, color)
    casilla(l, 6, 0)
    l.trazo([(x - 5.4, 37.6), (x + 5.4, 37.6)], 1, LINEA)
    # Servir: el cuenco vacío a la izquierda y el plato servido a la derecha.
    for c in (5, 7):
        cuadricula(l, c, 2, 1, 1)
    cuenco(l, columna(5) + 8, 62.4, SILUETA, CASILLA)
    l.trazo([(x, 44.6), (x, 49.4)], 1.5, APAGADO)
    l.forma([(x - 3.2, 48.4), (x + 3.2, 48.4), (x, 52)], APAGADO)
    flecha(l, x - 7, 62.2, 14, APAGADO)
    return l


def balda(filas):
    l = ventana(filas)
    cuadricula(l, 3, 0, 3, filas)
    return l


def buzon():
    l = ventana(4)
    cuadricula(l, 0, 0, 9, 3)
    return l


def cubo():
    l = ventana(4)
    cuadricula(l, 0, 0, 9, 4)
    l.caja(5.8, 15.8, 164.4, 20.2, 3.6, (176, 74, 88))
    l.caja(6.5, 16.5, 163, 18.8, 3, (88, 30, 46))
    for c in range(9):
        casilla(l, c, 0, (154, 62, 78))
    l.texto("La fila roja se vacía cuando el cubo se llena.", 88, 98.6, 5.8, SUAVE, "ms")
    return l


def carpinteria():
    l = ventana(6)
    l.texto("Tablas cortadas,", 5.8, 24.6, 5.6, SUAVE)
    l.texto("clavos y adorno", 5.8, 31.2, 5.6, SUAVE)
    cuadricula(l, 0, 1, 3, 1)
    y = fila(1) + 8
    for k in range(3):
        l.caja(columna(0) + 2.6, y - 5 + 3.6 * k, 10.8, 2.8, 0.8, SILUETA)
    for k, d in ((-2.6, 0.8), (2.4, -0.8)):
        a = columna(1) + 8 + k
        l.trazo([(a - 1.5, y - 3.6 + d), (a + 1.5, y - 3.6 + d)], 1.4, SILUETA)
        l.forma([(a - 0.7, y - 3.6 + d), (a + 0.7, y - 3.6 + d), (a + 0.5, y + 2.8 + d), (a, y + 4.6 + d), (a - 0.5, y + 2.8 + d)], SILUETA)
    a = columna(2) + 8
    l.forma([(a - 3, y - 3.4), (a + 3, y - 3.4), (a + 5, y + 3.4), (a - 5, y + 3.4)], SILUETA)
    x = columna(1) + 8
    l.caja(x - 1.7, 58, 3.4, 13, 1.2, APAGADO)
    l.forma([(x - 6.4, 69), (x + 6.4, 69), (x, 77)], APAGADO)
    l.caja(x - 12, 86, 24, 24, 4.6, LINEA)
    l.caja(x - 11.2, 86.8, 22.4, 22.4, 3.9, TARJETA)
    casilla(l, 1, 4)
    cuadricula(l, 4, 0, 4, 6)
    # La barra: arriba y abajo, sus dos botones.
    y = columna(8) + 8
    for f, s in ((0, -1), (5, 1)):
        l.caja(y - 7.2, fila(f) + 0.8, 14.4, 14.4, 3.6, tinte(BOTON, 0x37))
        l.caja(y - 6.5, fila(f) + 1.5, 13, 13, 3, tinte(BOTON, 0x8B))
        m = fila(f) + 8
        l.trazo([(y - 3.2, m - 1.6 * s), (y, m + 1.6 * s), (y + 3.2, m - 1.6 * s)], 1.6, BLANCO)
    l.caja(y - 4.4, 35.4, 8.8, 73.2, 3.4, HONDO)
    return l


def elegido():
    """El mueble elegido en la mesa de carpintería."""
    l = Lienzo(0, 0, 20, 20)
    l.caja(0.6, 0.6, 18.8, 18.8, 4, ORO2)
    l.caja(1.9, 1.9, 16.2, 16.2, 2.8, (112, 84, 40))
    return l.lista()


def tirador(vale):
    l = Lienzo(0, 0, 8, 15)
    l.caja(0.5, 0, 7, 15, 2.8, tinte(BOTON, 0xFF) if vale else APAGADO)
    l.caja(1.2, 0.7, 5.6, 13.6, 2.2, tinte(BOTON, 0xC6) if vale else tinte(CHAPA, 0xC6))
    return l.lista()


# --- Los botones y las flechas, que son objetos -----------------------------------------------------------------------

def objeto(mod, nombre, l):
    donde = SERVIDOR / mod / f"textures/sgui/elements/{nombre}.png"
    donde.parent.mkdir(parents=True, exist_ok=True)
    im = l.lista()
    im.save(donde, optimize=True)
    return im


def tecla(lado, w, h, dentro):
    """Un botón azul centrado en un dibujo de ese lado."""
    l = Lienzo(0, 0, lado, lado)
    x, y = (lado - w) / 2, (lado - h) / 2
    l.caja(x, y + 0.8, w, h, 4, FILO)
    l.caja(x, y, w, h, 4, tono(*FILO_BOTON, y, y + h))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 3.3, tono(*CARA_BOTON, y, y + h))
    dentro(l, lado / 2, lado / 2)
    return l


def libro(l, x, y):
    for s in (-1, 1):
        l.forma([(x, y - 3.6), (x + s * 2.6, y - 5.2), (x + s * 7, y - 4.6), (x + s * 7, y + 4), (x + s * 2.6, y + 3.4), (x, y + 5)], BLANCO)
        for k in (-1.7, 0.7):
            l.trazo([(x + s * 1.9, y + k - 0.5), (x + s * 5.3, y + k - 0.6)], 0.8, FILO_BOTON[0])
    l.trazo([(x, y - 3), (x, y + 4.6)], 0.8, FILO_BOTON[1])


def punta(s):
    return lambda l, x, y: l.trazo([(x - 1.7 * s, y - 3.4), (x + 1.7 * s, y), (x - 1.7 * s, y + 3.4)], 1.7, BLANCO)


def objetos():
    m = "farmers-delight-patch"
    l = Lienzo(0, 0, 16, 16)
    fuego(l, 8, 14.8, True)
    objeto(m, "heated", l)
    objeto(m, "polydex", tecla(32, 20, 20, libro))
    l = Lienzo(0, 0, 32, 32)
    flecha(l, 4, 16.5, 22, tono(CLARO, ORO2, 10, 23))
    entera = l.lista()
    for n in range(4, 26):
        im = Image.new("RGBA", entera.size)
        im.paste(entera.crop((0, 0, (n + 1) * E, entera.height)))
        donde = SERVIDOR / m / f"textures/sgui/elements/gen/progress_cooking_pot_{n}.png"
        donde.parent.mkdir(parents=True, exist_ok=True)
        im.save(donde, optimize=True)
    m = "polydecorations"
    objeto(m, "next_page", tecla(16, 15, 14, punta(1)))
    objeto(m, "previous_page", tecla(16, 15, 14, punta(-1)))
    objeto(m, "back", tecla(16, 15, 14, punta(-1)))
    return entera


VENTANAS = {"olla": olla, "balda": lambda: balda(1), "balda2": lambda: balda(2), "buzon": buzon, "cubo": cubo, "carpinteria": carpinteria}


def main():
    for viejo in (RES / "textures/font").glob("ventanas_mods_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE4FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    dibujos = {k: f().lista() for k, f in VENTANAS.items()}
    trozos = {k: piezas(im, -4, -4, letras, prov, f"ventanas_mods_{k}") for k, im in dibujos.items()}
    # Las casillas de la mesa de carpintería que se pueden elegir, por filas, y las alturas de su barra.
    hoja = RES / "textures/font"

    def suelta(im, nombre, alturas):
        for x in (0, im.width - 1):
            if im.getpixel((x, 0))[3] == 0:
                im.putpixel((x, 0), (0, 0, 0, 1))
        im.save(hoja / f"ventanas_mods_{nombre}.png", optimize=True)
        l = []
        for y in alturas:
            c = chr(next(letras))
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/ventanas_mods_{nombre}.png", "height": im.height // E, "ascent": TITULO[1] - y, "chars": [c]})
            l.append(c)
        return l

    trozos["elegido"] = suelta(elegido(), "elegido", [16 + 18 * f for f in range(6)])
    trozos["barra"] = suelta(tirador(True), "barra", [36 + 2 * n for n in range(29)])
    trozos["quieta"] = suelta(tirador(False), "quieta", [36])[0]
    (RES / "font/ventanas_mods.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (RAIZ / "mod/src/main/resources/calvoscraft/ventanas_mods.json").write_text(json.dumps(trozos) + "\n")
    entera = objetos()
    if len(sys.argv) > 1:
        pone = lambda im, que, x, y: im.alpha_composite(que, (round((x + 4) * E), round((y + 4) * E)))
        elem = lambda m, n: Image.open(SERVIDOR / m / f"textures/sgui/elements/{n}.png").convert("RGBA")
        pone(dibujos["olla"], entera, 81, 10)
        pone(dibujos["olla"], elem("farmers-delight-patch", "heated"), 44, 54)
        pone(dibujos["olla"], elem("farmers-delight-patch", "polydex"), 0, 46)
        pone(dibujos["balda2"], elem("polydecorations", "back"), 152, 36)
        pone(dibujos["buzon"], elem("polydecorations", "next_page"), 80, 72)
        pone(dibujos["carpinteria"], elegido(), 96, 34)
        pone(dibujos["carpinteria"], tirador(True), 156, 50)
        ver = Image.new("RGBA", (3 * 740, 2 * 920), (110, 150, 90, 255))
        for i, im in enumerate(dibujos.values()):
            ver.alpha_composite(im, (i % 3 * 740, i // 3 * 920))
        ver.convert("RGB").save(sys.argv[1])


if __name__ == "__main__":
    main()
