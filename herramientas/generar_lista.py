#!/usr/bin/env python3
"""Lo que necesita la lista de jugadores (cliente/ListaJugadores.java): los iconos de cada lugar, el logotipo y las letras.

Los iconos son blancos: el juego los tiñe. Se dibujan al doble de lo que ocupan en una pantalla de 1080 líneas y el juego los suaviza.
"""
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

from generar_menu_coleccion import i_coleccion, i_llama, i_ojo
from generar_menu_ivy import BLANCO, RAIZ, RES, Lienzo

#: Letra y tamaños que usa la lista, y a cuántos píxeles de pantalla equivale cada unidad. Una letra dibujada a su tamaño exacto no se emborrona.
TAMANOS = {"fina": (10,), "gruesa": (8, 10, 13, 26)}
ESCALAS = (1, 1.5, 2, 2.5, 3, 3.5, 4)


def i_ciudad(l, x, y):
    l.caja(x - 5.4, y - 1.4, 5, 6.6, 0.6, BLANCO)
    l.caja(x + 0.4, y - 5.4, 5, 10.6, 0.6, BLANCO)
    for a, b in ((-3.7, 0.4), (-3.7, 2.6), (2.1, -3.4), (2.1, -1), (2.1, 1.4)):
        hueco(l, x + a, y + b, 1.6, 1.3)


def hueco(l, x, y, w, h):
    a, b = l._p(x, y), l._p(x + w, y + h)
    ImageDraw.Draw(l.im).rectangle((*a, *b), (255, 255, 255, 0))


def i_parcela(l, x, y):
    l.forma([(x - 6, y + 0.2), (x, y - 5.4), (x + 6, y + 0.2)], BLANCO)
    l.caja(x - 4.2, y - 0.6, 8.4, 5.8, 0.6, BLANCO)
    hueco(l, x - 1.2, y + 1.8, 2.4, 3.6)


def i_salvaje(l, x, y):
    l.forma([(x - 3.6, y - 1), (x, y - 6), (x + 3.6, y - 1)], BLANCO)
    l.forma([(x - 5, y + 3.2), (x, y - 3), (x + 5, y + 3.2)], BLANCO)
    l.caja(x - 0.9, y + 3, 1.8, 2.6, 0.2, BLANCO)


def i_ausente(l, x, y):
    l.disco(x, y, 5.2, BLANCO)
    a, b = l._p(x + 2.4 - 4.4, y - 1.8 - 4.4), l._p(x + 2.4 + 4.4, y - 1.8 + 4.4)
    ImageDraw.Draw(l.im).ellipse((*a, *b), (255, 255, 255, 0))


def i_corona(l, x, y):
    l.forma([(x - 5.4, y + 3), (x - 5.8, y - 3.2), (x - 2.6, y - 0.4), (x, y - 4.8), (x + 2.6, y - 0.4), (x + 5.8, y - 3.2), (x + 5.4, y + 3)], BLANCO)
    l.caja(x - 5.4, y + 3.4, 10.8, 1.6, 0.5, BLANCO)


def i_amigo(l, x, y):
    """Dos personas: la de atrás asoma por la derecha."""
    l.disco(x + 2.9, y - 2.6, 2.1, BLANCO)
    l.caja(x - 0.2, y + 0.4, 6.4, 4.6, 2.2, BLANCO)
    for r, w in ((3.4, 9.2), (2.6, 7.6)):
        a, b = l._p(x - 2.2 - r, y - 2.4 - r), l._p(x - 2.2 + r, y - 2.4 + r)
        if r == 3.4:
            ImageDraw.Draw(l.im).ellipse((*a, *b), (255, 255, 255, 0))
            hueco(l, x - 2.2 - w / 2, y + 0.4, w, 5.4)
        else:
            l.disco(x - 2.2, y - 2.4, r, BLANCO)
            l.caja(x - 2.2 - w / 2, y + 1, w, 4.6, 2.2, BLANCO)


ICONOS = {"amigo": i_amigo, "ciudad": i_ciudad, "parcela": i_parcela, "salvaje": i_salvaje, "nether": i_llama, "end": i_ojo, "juegos": i_coleccion, "ausente": i_ausente, "corona": i_corona}


def main():
    hoja = RES / "textures/gui/lista"
    hoja.mkdir(parents=True, exist_ok=True)
    dibujos = {}
    for nombre, pintar in ICONOS.items():
        l = Lienzo(0, 0, 13, 13)
        pintar(l, 6.5, 6.5)
        # Las partes de color de un icono pasan a ser medio transparentes.
        alfa = ImageChops.multiply(l.im.getchannel("A"), l.im.convert("L").point(lambda v: v * v // 255)).resize((64, 64), Image.Resampling.LANCZOS)
        dibujos[nombre] = Image.merge("RGBA", [Image.new("L", alfa.size, 255)] * 3 + [alfa])
    logo = Image.open(RES.parent / "minecraft/textures/gui/title/minecraft.png").convert("RGBA")
    logo = logo.crop(logo.getbbox())
    dibujos["logo"] = logo.resize((round(logo.width * 128 / logo.height), 128), Image.Resampling.LANCZOS)
    # Los del pie van con su color: la corona del logotipo y la marca oficial de Discord (discord.png, del trazado de simple-icons). El libro de la ayuda es el de Minecraft.
    corona = logo.crop((int(logo.width * 0.42), 0, int(logo.width * 0.58), int(logo.height * 0.34)))
    dibujos["servidor"] = corona.crop(corona.getchannel("A").point(lambda a: 255 * (a > 100)).getbbox())
    dibujos["discord"] = Image.open(Path(__file__).with_name("discord.png"))
    print({n: dibujos[n].size for n in ("logo", "servidor", "discord")})
    for nombre, im in dibujos.items():
        im.save(hoja / f"{nombre}.png", optimize=True)
        (hoja / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    fuentes = RES / "font/lista"
    fuentes.mkdir(exist_ok=True)
    for clase, archivo in {"fina": "fredoka_fina", "gruesa": "fredoka"}.items():
        for tam in TAMANOS[clase]:
            for e in ESCALAS:
                (fuentes / f"{clase}_{tam}_{round(e * 2)}.json").write_text(json.dumps({"providers": [
                    {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": tam, "oversample": e, "shift": [0, 0]}, {"type": "reference", "id": "minecraft:default"}]}) + "\n")


if __name__ == "__main__":
    main()
