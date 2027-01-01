#!/usr/bin/env python3
"""Los dibujos pequeños de los botones: el de cada menú, tienda o lugar es el mismo de su cabecera, de «Mi perfil» y del minimapa (juego/Dibujo.java dice cuál lleva cada botón).

Salen de generar_iconos_titulo.py y generar_iconos_guia.py; aquí solo se hacen los de las acciones que se repiten en muchos menús: buscar, borrar, escribir...
Van en textures/gui/boton para Java y en textures/ui/calvos/boton para los formularios de Bedrock. `python3 generar_iconos_boton.py /tmp/hoja.png` guarda además una hoja para revisarlos.
"""
import math
import sys
from multiprocessing import Pool

from PIL import Image

from generar_iconos_guia import PROPIOS
from generar_iconos_titulo import BLANCO, CREMA, HIERRO, ICONOS, MADERA, MADERA2, NEGRO, ORO, ORO2, PIEDRA, PIEDRA2, ROJO, ROJO2, Mini
from generar_menu_ivy import RES

LADO, BEDROCK = 96, 96  # con la escala de una pantalla 4K, un botón los enseña a 96; en un iPhone, las tarjetas de Bedrock también
SERVIDOR = RES.parents[5] / "servidor/bedrock/textures/ui/calvos/boton"
# Los que no lleva ningún botón: solo hacen de cabecera o van en tarjetas.
SOBRAN = ("mapa_", "lola", "vito", "gus", "libreta", "pasaporte_oro")
LLEVAN = ("mapa_correo", "mapa_mensaje")  # los del mapa que sí lleva un botón de «Mi perfil»
ACCIONES = {}


def recorte(m, x, y, z0, z1, dibujo, color, px=1.0, liso=False, **giro):
    """Un dibujo con grosor, recortado por su silueta: cada fila, de una o varias cajas. x, y: su esquina de abajo a la izquierda."""
    for f, fila in enumerate(reversed(dibujo)):
        k = 0
        while k < len(fila):
            if fila[k] == ".":
                k += 1
                continue
            fin = k
            while fin < len(fila) and fila[fin] != ".":
                fin += 1
            m.caja(x + k * px, y + f * px, z0, x + fin * px, y + (f + 1) * px, z1, color, [fila[k:fin]], liso=liso, **giro)
            k = fin


def accion(f):
    ACCIONES[f.__name__] = f
    return f


@accion
def buscar():
    """Una lupa inclinada."""
    m = Mini(20, 18, 10)
    g = dict(gira=(0, 0, 45), centro=(0, 9, 0))
    m.caja(-1.5, -4.5, -1.2, 1.5, 4, 1.2, MADERA, **g)
    m.caja(-1.8, 2.6, -1.5, 1.8, 4.6, 1.5, ORO, **g)
    recorte(m, -5, 4.6, -0.2, 0.2, ["...aaaa...", ".aawwaaaa.", ".awwaaaaa.", "awwaaaaaaa", "awaaaaaaaa", "aaaaaaaaaa", "aaaaaaaawa", ".aaaaaaww.", ".aaaaawwa.", "...aaaa..."], (150, 214, 248), liso=True, **g)
    recorte(m, -6, 3.6, -1.2, 1.2, ["....oooo....", "..oooooooo..", ".ooo....ooo.", ".oo......oo.", "oo........oo", "oo........oo", "oo........oo", "oo........oo", ".oo......oo.", ".ooo....ooo.", "..oooooooo..", "....oooo...."], ORO, **g)
    return m


@accion
def borrar():
    """Una papelera con la tapa abierta."""
    m = Mini(20, 28, 18)
    lado = ["hhhhhhhhhh", "hPhhPPhhPh", "hPhhPPhhPh", "hPhhPPhhPh", "hPhhPPhhPh", "hPhhPPhhPh", "hPhhPPhhPh", "hhhhhhhhhh"]
    m.caja(-4.6, 0, -4, 4.6, 9.4, 4, HIERRO, lado, lado)
    m.caja(-5.4, 9.4, -4.8, 5.4, 10.6, 4.8, PIEDRA)
    m.caja(-4.4, 10.61, -3.8, 4.4, 10.7, 3.8, NEGRO)
    g = dict(gira=(0, 0, 24), centro=(-5.4, 12, 0))
    m.caja(-5.8, 12, -5, 5.8, 13.8, 5, ROJO, **g)
    m.caja(-2, 13.8, -1, 2, 15.4, 1, ROJO2, **g)
    return m


@accion
def brujula():
    """Una brújula de bolsillo."""
    m = Mini(19, 24, 14)
    recorte(m, -7, 0, -1, 2, ["....oooooo....", "..oooooooooo..", ".ooooccccoooo.", ".oocccccccroo.", "oocccccccrrcoo", "ooccccccrrccoo", "occcccrrrcccco", "occccazrrcccco", "ooccaaazccccoo", "oocaaaccccccoo", ".ooacccccccoo.", ".ooooccccoooo.", "..oooooooooo..", "....oooooo...."], ORO)
    m.caja(-1.4, 14, -0.2, 1.4, 15.6, 1.2, ORO2)
    return m


@accion
def cofre():
    """El de madera, para recoger o guardar objetos."""
    m = Mini(20, 28, 18)
    m.caja(-7, 0, -5.4, 7, 7.4, 5.4, MADERA, ["MmmmmmmmmmmmmM"] * 3 + ["MMMMMMMMMMMMMM"] + ["MmmmmmmmmmmmmM"] * 2 + ["MMMMMMMMMMMMMM"])
    m.caja(-7.2, 7.4, -5.6, 7.2, 12, 5.6, (196, 140, 84), ["MMMMMMMMMMMMMM", "MmmmmmmmmmmmmM", "MmmmmmmmmmmmmM", "MMMMMMMMMMMMMM"])
    m.caja(-1.5, 5.4, -6.6, 1.5, 9.2, -5.4, HIERRO, ["hhh", "hnh", "hhh"])
    return m


@accion
def escribir():
    """Una hoja y un lápiz."""
    m = Mini(20, 22, 26)
    hoja = ["wwwwwwwwww", "wzzzzzzwww", "wwwwwwwwww", "wPPPPPPPPw", "wwwwwwwwww", "wPPPPPPwww", "wwwwwwwwww", "wPPPPPPPww", "wwwwwwwwww", "wPPPPwwwww", "wwwwwwwwww"]
    g = dict(gira=(-28, 0, 0), centro=(0, 6, 0))
    m.caja(-6, 0, 0, 6, 13, 0.8, CREMA, hoja, **g)
    q = dict(gira=(-10, 0, 38), centro=(5, 6, -3))
    m.caja(4, 3.4, -4, 6, 13, -2, ORO, **q)
    m.caja(4, 13, -4, 6, 14.6, -2, (244, 140, 150), **q)
    m.caja(4.3, 1.8, -3.7, 5.7, 3.4, -2.3, CREMA, **q)
    m.caja(4.7, 0.8, -3.3, 5.3, 1.8, -2.7, NEGRO, **q)
    return m


@accion
def hora():
    """Un despertador."""
    m = Mini(20, 20, 12)
    recorte(m, -7, 1.4, -1.4, 2, ["....rrrrrr....", "..rrrrrrrrrr..", ".rrrwwwwwwrrr.", ".rrwwwnnwwwrr.", "rrwwwwnnwwwwrr", "rrwwwwnnwwwwrr", "rrwwwwnnwwwwrr", "rrwwwwnnnnnwrr", "rrwwwwnnnnnwrr", "rrwwwwwwwwwwrr", ".rrwwwwwwwwrr.", ".rrrwwwwwwrrr.", "..rrrrrrrrrr..", "....rrrrrr...."], ROJO)
    for q in (-1, 1):
        a, b = sorted((q * 2.2, q * 6.6))
        m.caja(a, 14.6, -0.8, b, 17, 1.6, ORO, gira=(0, 0, 32 * q), centro=(q * 4.6, 15, 0.4))
        a, b = sorted((q * 3, q * 4.8))
        m.caja(a, 0, -0.6, b, 2.8, 1.4, PIEDRA2)
    m.caja(-0.8, 15.4, -0.4, 0.8, 17.6, 1.2, PIEDRA)
    return m


def foto(cual):
    f = ICONOS.get(cual) or PROPIOS.get(cual) or ACCIONES[cual]
    return f().revelar(LADO * 2).resize((LADO, LADO), Image.Resampling.LANCZOS)


def ligera(im):
    """Con 256 colores pesa un tercio y no se nota: son cubos de pocos tonos."""
    return im.quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)


def main():
    pide = "".join((RES.parents[4] / f"src/main/{f}").read_text() for f in ("java/gg/calvos/craft/juego/Dibujo.java", "java/gg/calvos/craft/juego/Descubre.java", "resources/calvoscraft/novedades.json"))
    figuras = sorted({c for c in ICONOS if c in LLEVAN or not c.startswith(SOBRAN)} | {c for c in PROPIOS if f'"{c}"' in pide} | set(ACCIONES))
    destino = RES / "textures/gui/boton"
    with Pool() as varios:
        fotos = varios.map(foto, figuras)
    for carpeta in (destino, SERVIDOR):
        carpeta.mkdir(parents=True, exist_ok=True)
        for viejo in carpeta.glob("*.png*"):
            viejo.unlink()
    for k, im in zip(figuras, fotos):
        ligera(im).save(destino / f"{k}.png", optimize=True)
        (destino / f"{k}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
        ligera(im.resize((BEDROCK, BEDROCK), Image.Resampling.LANCZOS)).save(SERVIDOR / f"{k}.png", optimize=True)
    if len(sys.argv) > 1:
        n = 14
        hoja = Image.new("RGB", (n * 104, math.ceil(len(figuras) / n) * 104), (30, 62, 116))
        for i, k in enumerate(figuras):
            im = Image.open(destino / f"{k}.png")
            hoja.paste(im, (i % n * 104 + 4, i // n * 104 + 4), im.convert("RGBA"))
        hoja.save(sys.argv[1])


if __name__ == "__main__":
    main()
