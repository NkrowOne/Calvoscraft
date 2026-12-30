#!/usr/bin/env python3
"""Dibuja el aviso de reinicio: el mismo panel azul marino de los menús, arriba de la pantalla.

Va como letras propias en el nombre de una barra de jefe (juego/Reinicio.java). El panel lleva una ranura por la que se ve la barra de verdad, que el juego vacía poco a poco.
Mismo sistema de coordenadas que generar_menu_ivy.py: aquí el nombre de la barra empieza en (8, 13) y la barra cae en y = 15.
"""
import json

from PIL import Image, ImageChops, ImageDraw, ImageFont

from generar_menu_ivy import AZUL, AZUL2, E, ESPACIOS, FINO, LETRAS, LINEA, RAIZ, RES, SS, TITULO, Lienzo, piezas, tono

X, Y, ANCHO, ALTO = 8, 4, 200, 20
# La ranura, y dónde pone el juego su barra: siempre de 182 × 5 y en el centro.
RANURA = (31, 16.2, 167, 2.8)
BARRA = (X + (ANCHO - 182) // 2, 15, 182, 5)
CLARO, MEDIO, FONDO = (143, 190, 238), (74, 128, 200), (14, 24, 46)


def panel():
    l = Lienzo(X, Y, ANCHO, ALTO)
    l.caja(X, Y, ANCHO, ALTO, 6.4, (8, 13, 27))
    l.caja(X + .7, Y + .7, ANCHO - 1.4, ALTO - 1.4, 5.7, LINEA)
    l.caja(X + 1.3, Y + 1.3, ANCHO - 2.6, ALTO - 2.6, 5.1, tono(AZUL, AZUL2, Y, Y + ALTO))
    hueco = Image.new("L", l.im.size, 255)
    x, y, w, h = RANURA
    a, b = l._p(x, y), l._p(x + w, y + h)
    ImageDraw.Draw(hueco).rounded_rectangle((*a, b[0] - 1, b[1] - 1), h / 2 * E * SS, fill=0)
    l.im.putalpha(ImageChops.multiply(l.im.getchannel("A"), hueco))
    return l.lista()


def barra(arriba, abajo):
    """Solo se pinta detrás de la ranura, con algo de margen."""
    l = Lienzo(*BARRA)
    l.caja(RANURA[0] - .6, RANURA[1] - .6, RANURA[2] + 1.2, RANURA[3] + 1.2, 0, tono(arriba, abajo, RANURA[1], RANURA[1] + RANURA[3]))
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("reinicio_*.png"):
        viejo.unlink()
    prov = [{"type": "space", "advances": ESPACIOS}]
    fondo = piezas(panel(), X, Y, iter(range(0xE300, 0xE340)), prov, "reinicio_panel")
    # El reloj es el objeto de Minecraft, que cada jugador ya tiene.
    prov.append({"type": "bitmap", "file": "minecraft:item/clock_00.png", "ascent": TITULO[1] - 7, "height": 14, "chars": ["\ue340"]})
    fuentes = RES / "font"
    (fuentes / "reinicio.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (("texto", 7.4, 13.2), ("tiempo", 8, 13.4)):
        (fuentes / f"reinicio_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (RAIZ / "mod/src/main/resources/calvoscraft/aviso_reinicio.json").write_text(json.dumps({"panel": fondo, "reloj": "\ue340", "medidas": medidas}) + "\n")
    # El color morado de las barras de jefe no lo usa nada más del servidor.
    barras = RES.parent / "minecraft/textures/gui/sprites/boss_bar"
    barra(FONDO, FONDO).save(barras / "purple_background.png")
    barra(CLARO, MEDIO).save(barras / "purple_progress.png")


if __name__ == "__main__":
    main()
