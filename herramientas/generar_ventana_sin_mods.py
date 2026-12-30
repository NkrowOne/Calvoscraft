#!/usr/bin/env python3
"""El panel azul marino de las ventanas para quien entra sin el modpack (juego/VentanaDibujada.java).

Con el modpack las dibuja cliente/VentanaPropia.java. Sin él, el panel va como letras propias en el texto de la ventana de Minecraft, igual que en los cofres.
Las alturas se cuentan desde arriba de la primera línea de texto; las de la base, desde arriba de la última.
"""
import json

from PIL import Image, ImageDraw, ImageFont

from generar_menu_ivy import AZUL, AZUL2, E, ESPACIOS, FINO, RAIZ, RES, SS, TITULO, Lienzo, piezas

PANEL = (19, 29, 56)
#: Los anchos que puede tener. El servidor elige el menor en el que caben los botones.
ANCHOS = (240, 272, 324, 404)
ARRIBA, CABECERA, RADIO = 2, 25, 7
#: Trozos lisos de 64 × 16, en blanco para poder teñirlos, y dónde empieza cada uno.
LOSA, LOSAS = (64, 16), 48
#: Lo que pone Minecraft debajo del texto: su margen y la separación; cada casilla con su nombre; cada fila de botones.
HUECO, CASILLA, FILA, PIE, BASE = 23, 43, 22, 9, 24
CASILLAS, FILAS = 4, 20
LETRAS = (("titulo", "fredoka", 12, 11.2), ("fina", "fredoka_fina", 8, 0), ("gruesa", "fredoka", 8.5, 0), ("cifra", "fredoka", 10, .4), ("boton", "fredoka", 9, .2),
          # Los nombres de los temas, entre dos filas de botones: sin nada encima o con una fila.
          *((f"tema{f}", "fredoka", 8.5, HUECO + FILA * f + 8) for f in range(2)))
HOJA = RES / "textures/font"


def cabecera(ancho):
    l = Lienzo(0, ARRIBA, ancho, CABECERA)
    l.caja(0, ARRIBA, ancho, CABECERA + RADIO * 2, RADIO, (255, 255, 255))
    forma = l.im.getchannel("A")
    # De izquierda a derecha, como en las ventanas del modpack.
    l.im = Image.merge("RGB", [Image.linear_gradient("L").rotate(90).resize(l.im.size).point([round(a + (b - a) * i / 255) for i in range(256)]) for a, b in zip(AZUL, AZUL2)]).convert("RGBA")
    l.im.putalpha(forma)
    return l.lista()


def base():
    """Las dos esquinas de abajo y el trozo que va entre ellas."""
    im = Image.new("RGBA", (LOSA[0] * 3 * E, BASE * E))
    for i, (izquierda, derecha) in enumerate(((True, False), (False, False), (False, True))):
        l = Lienzo(0, 0, LOSA[0], BASE)
        l.caja(0 if izquierda else -20, -20, LOSA[0] + (0 if izquierda else 20) + (0 if derecha else 20), BASE + 20, RADIO, PANEL)
        im.paste(l.lista(), (i * LOSA[0] * E, 0))
    return im


def main():
    for viejo in HOJA.glob("ventana_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xF000))
    prov = [{"type": "space", "advances": ESPACIOS}]
    datos = {"cabecera": {str(a): piezas(cabecera(a), 8, 6 + ARRIBA, letras, prov, f"ventana_cabecera{a}") for a in ANCHOS}}

    def suelto(archivo, alto, arriba, cuantas=1):
        cs = "".join(chr(next(letras)) for _ in range(cuantas))
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}.png", "height": alto, "ascent": 7 - arriba, "chars": [cs]})
        return cs

    Image.new("RGBA", LOSA, "white").save(HOJA / "ventana_losa.png")
    datos["losas"] = "".join(suelto("ventana_losa", LOSA[1], ARRIBA + CABECERA + LOSA[1] * k) for k in range(LOSAS))
    base().save(HOJA / "ventana_base.png", optimize=True)
    datos["bases"] = [[suelto("ventana_base", BASE, HUECO + CASILLA * c + FILA * f - 2 + PIE - BASE, 3) for f in range(1, FILAS + 1)] for c in range(CASILLAS)]
    # Las barras se componen con trozos de 1, 2, 4... píxeles.
    datos["tiras"] = ""
    for i in range(8):
        Image.new("RGBA", (2 ** i, 4), "white").save(HOJA / f"ventana_tira{i}.png")
        datos["tiras"] += suelto(f"ventana_tira{i}", 4, 3)
    (RES / "font/ventana.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")

    medidas = {}
    for nombre, archivo, tam, baja in LETRAS:
        (RES / f"font/ventana_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": tam, "oversample": FINO, "shift": [0, baja]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / f"herramientas/letras/{archivo}.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        falta = f.getmask("\uffff").getbbox(), f.getlength("\uffff")
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in map(chr, [*range(32, 127), *range(161, 384), *range(0x2010, 0x2040), 0x20AC, 0x2022, 0x2192, 0x2190, 0x25A0])
                                    if c == " " or (f.getmask(c).getbbox(), f.getlength(c)) != falta}
    # Los logos que ya usan las ventanas: cuánto ocupa cada uno (los pone generar_recursos.py).
    # Van en dos mitades, y el juego no cuenta las columnas vacías de la derecha.
    logo = Image.open(HOJA / "logo.png").convert("RGBA")
    mitades = [logo.crop((x, 0, x + logo.width // 2, logo.height)).getchannel("A").getbbox()[2] for x in (0, logo.width // 2)]
    datos["logos"] = {k: sum(int(.5 + m * alto / logo.height) + 1 for m in mitades) - 1 for k, alto in (("calvoscraft.logo", 48), ("calvoscraft.logo_menor", 32))}
    datos |= {"filas": FILAS, "medidas": medidas}
    (RAIZ / "mod/src/main/resources/calvoscraft/ventana.json").write_text(json.dumps(datos) + "\n")

    # El botón de aviso que pone Minecraft en toda ventana de un servidor: el mismo, en nuestros colores.
    botones = RES.parent / "minecraft/textures/gui/sprites/dialog"
    botones.mkdir(parents=True, exist_ok=True)
    for sufijo, fondo, tinta in (("", (28, 41, 71), (165, 180, 212)), ("_highlighted", (43, 92, 158), (255, 255, 255)), ("_disabled", (23, 34, 61), (61, 77, 120))):
        l = Lienzo(0, 0, 20, 20)
        l.caja(2, 2, 16, 16, 5, fondo)
        l.forma([(10, 4.8), (15.6, 14.8), (4.4, 14.8)], tinta)
        l.caja(9.3, 8, 1.4, 3.6, .7, fondo)
        l.disco(10, 13.1, .85, fondo)
        l.lista().save(botones / f"warning_button{sufijo}.png", optimize=True)

    # La barra de desplazamiento de Minecraft, en los mismos azules: sale al lado del panel si la ventana es larga.
    barra = botones.parent / "widget"
    for nombre, fondo, tinta in (("scroller_background", (15, 23, 45), None), ("scroller", None, (74, 128, 200))):
        im = Image.new("RGBA", (6, 32), (0, 0, 0, 0))
        ImageDraw.Draw(im).rectangle((1, 0, 4, 31), fill=(fondo or tinta) + (255 if tinta else 190,))
        im.save(barra / f"{nombre}.png")
        (barra / f"{nombre}.png.mcmeta").write_text('{"gui": {"scaling": {"type": "nine_slice", "width": 6, "height": 32, "border": 1}}}\n')


if __name__ == "__main__":
    main()
