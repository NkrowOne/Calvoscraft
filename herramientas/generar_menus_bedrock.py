#!/usr/bin/env python3
"""El aspecto de los menús de Bedrock: el mismo panel de los de Java (cliente/VentanaPropia.java), en lugar del marco gris de serie.

Escribe servidor/bedrock/ui/server_form.json y sus dibujos. El juego junta ese archivo con el suyo pieza a pieza: aquí solo van las que cambian.
Las medidas son puntos del juego; los dibujos van a 4×.
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

import carga_bedrock
import cerdos
import muerte_bedrock
import ventanas_bedrock as ventanas
from generar_chat import TITULO
from plano_ciudad import BARRIOS

RAIZ = Path(__file__).resolve().parent.parent
BEDROCK = RAIZ / "servidor/bedrock"
LETRAS = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/font"
OBJETOS = LETRAS.parent / "item"
P, FINO = 4, 4
# Los colores de VentanaPropia.
PANEL, PANEL2, CARTA, CARTA2, HUNDIDA = (0x13, 0x1D, 0x38), (0x0F, 0x17, 0x2D), (0x1C, 0x29, 0x47), (0x26, 0x39, 0x63), (0x17, 0x22, 0x3D)
AZUL, AZUL2, BARRA, BARRA2 = (0x2B, 0x5C, 0x9E), (0x1C, 0x3F, 0x75), (0x7F, 0xB0, 0xE6), (0x3F, 0x74, 0xBD)
HONDO, APAGADO = (0x0B, 0x12, 0x25), (0x72, 0x83, 0xAB)
CLARO, SUAVE, BLANCO = [0.80, 0.85, 0.95], [0.65, 0.71, 0.83], [0.96, 0.97, 1.0]


def caja(d, xy, radio, relleno, borde=None, grueso=1.0):
    k = P * FINO
    x0, y0, x1, y1 = (v * k for v in xy)
    d.rounded_rectangle((x0, y0, x1 - 1, y1 - 1), radio * k, relleno if borde is None else borde)
    if borde is not None:
        g = grueso * k
        d.rounded_rectangle((x0 + g, y0 + g, x1 - 1 - g, y1 - 1 - g), max(0, radio - grueso) * k, relleno)


def dibujo(nombre, ancho, alto, pinta, corte=None, tinte=None):
    """tinte: (color, color, eje, desde, hasta). Lo pintado en blanco toma ese degradado, que va de un punto a otro del dibujo."""
    g = Image.new("RGBA", (ancho * P * FINO, alto * P * FINO), (0, 0, 0, 0))
    pinta(ImageDraw.Draw(g))
    # Se reduce con el color ya multiplicado por su opacidad: sin esto, los bordes salen con un cerco oscuro.
    im = g.convert("RGBa").resize((ancho * P, alto * P), Image.Resampling.BOX).convert("RGBA")
    if tinte:
        de, a, eje, desde, hasta = tinte
        color = Image.new("RGB", im.size)
        for i in range(im.size[eje]):
            k = min(1, max(0, ((i + 0.5) / P - desde) / (hasta - desde)))
            color.paste(tuple(round(x + (y - x) * k) for x, y in zip(de, a)), (i, 0, i + 1, im.height) if eje == 0 else (0, i, im.width, i + 1))
        color.putalpha(im.getchannel("A"))
        im = color
    ruta = BEDROCK / f"textures/ui/calvos/{nombre}.png"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    im.save(ruta, optimize=True)
    if corte:
        ruta.with_suffix(".json").write_text(json.dumps({"nineslice_size": corte, "base_size": [ancho, alto]}) + "\n")


def dibujos():
    blanco = (255, 255, 255)
    dibujo("panel", 32, 48, lambda d: caja(d, (0, 0, 32, 48), 7, blanco), 9, (PANEL, PANEL2, 1, 9, 39))
    # Redonda arriba y recta abajo.
    dibujo("cabecera", 80, 24, lambda d: caja(d, (0, 0, 80, 40), 7, blanco), 7, (AZUL, AZUL2, 0, 7, 73))

    def fila(relleno, borde=None, baja=0):
        return lambda d: caja(d, (baja, baja, 24 - baja, 24 - baja), 5, relleno, borde)
    # Translúcidas: toman el color de la ventana.
    def clara(relleno, borde, baja=0):
        def pinta(d):
            k = P * FINO
            d.rounded_rectangle([baja * k, baja * k, (24 - baja) * k - 1, (24 - baja) * k - 1], 5 * k, borde)
            d.rounded_rectangle([(baja + 1) * k, (baja + 1) * k, (23 - baja) * k - 1, (23 - baja) * k - 1], 4 * k, relleno)
        return pinta
    dibujo("fila", 24, 24, clara((*blanco, 22), (*blanco, 34)), 7)
    dibujo("fila_encima", 24, 24, clara((*blanco, 46), (*blanco, 130)), 7)
    dibujo("fila_pulsada", 24, 24, clara((0, 0, 0, 70), (*blanco, 130), 1), 7)
    dibujo("enviar", 24, 24, fila(AZUL), 7)
    dibujo("enviar_encima", 24, 24, fila((0x3A, 0x72, 0xBE), BARRA), 7)
    dibujo("enviar_pulsado", 24, 24, fila(AZUL2, BARRA, 1), 7)
    dibujo("barra", 4, 24, lambda d: caja(d, (0.5, 0, 3.5, 24), 1.5, blanco), [1, 3, 1, 3], (BARRA, BARRA2, 1, 3, 21))
    # Las casillas de escribir del juego, que son grises: con estos nombres se cambian en todas sus pantallas.
    dibujo("../edit_box_indent", 24, 24, clara((6, 8, 18, 205), (*blanco, 74)), 7)
    dibujo("../edit_box_indent_hover", 24, 24, clara((6, 8, 18, 205), (*blanco, 190)), 7)
    dibujo("carril", 4, 12, lambda d: caja(d, (1, 0, 3, 12), 1, HONDO), [1, 3, 1, 3])

    # El cristal que flota en cada poste para viajar, del color de su barrio y con la mitad izquierda más clara, como en el menú de Java.
    for barrio, color in BARRIOS.items():
        def cristal(d, color=color):
            k = P * FINO
            punta = lambda r, m: (m[0] * r * k + 12 * k, m[1] * r * 1.35 * k + 12 * k)
            for r, tinta in ((8.6, HONDO), (7.8, color)):
                d.polygon([punta(r, m) for m in ((0, -1), (1, 0), (0, 1), (-1, 0))], fill=tinta)
            d.polygon([punta(7.8, m) for m in ((0, -1), (0, 1), (-1, 0))], fill=tuple(round(v + (255 - v) * 0.36) for v in color))
        dibujo(f"cristal_{barrio}", 24, 24, cristal)

    def aspa(fondo):
        def pinta(d):
            caja(d, (0, 0, 14, 14), 4, fondo)
            k = P * FINO
            for a, b in (((4.6, 4.6), (9.4, 9.4)), ((9.4, 4.6), (4.6, 9.4))):
                d.line([(a[0] * k, a[1] * k), (b[0] * k, b[1] * k)], blanco, round(1.3 * k))
                for x, y in (a, b):
                    d.ellipse([(x - .65) * k, (y - .65) * k, (x + .65) * k, (y + .65) * k], blanco)
        return pinta
    dibujo("cerrar", 14, 14, aspa((8, 16, 36, 150)))
    dibujo("cerrar_encima", 14, 14, aspa((255, 255, 255, 90)))
    dibujo("cerrar_pulsado", 14, 14, aspa((0, 0, 0, 190)))

    def flecha(d):
        k = P * FINO
        d.line([(1.5 * k, 1.5 * k), (5 * k, 5 * k), (1.5 * k, 8.5 * k)], APAGADO, round(1.2 * k), joint="curve")
        for x, y in ((1.5, 1.5), (1.5, 8.5)):
            d.ellipse([(x - .6) * k, (y - .6) * k, (x + .6) * k, (y + .6) * k], APAGADO)
    dibujo("flecha", 7, 10, flecha)
    # Los objetos propios que llevan algunos botones.
    for nombre in ("tirada", "tragaperras", "monedas"):
        Image.open(OBJETOS / f"premio_{nombre}.png").convert("RGBA").save(BEDROCK / f"textures/ui/calvos/icono_{nombre}.png", optimize=True)
    # Los de la web y Discord, centrados en un cuadrado. La corona es blanca: en Java también se tiñe al dibujarla.
    lista = LETRAS.parent / "gui/lista"
    corona = Image.new("RGBA", (64, 64), (0xFF, 0xCC, 0x4D, 0))
    corona.putalpha(Image.open(lista / "corona.png").convert("RGBA").getchannel("A"))
    corona.save(BEDROCK / "textures/ui/calvos/icono_corona.png", optimize=True)
    discord = Image.open(lista / "discord.png").convert("RGBA").resize((96, 73), Image.Resampling.LANCZOS)
    fondo = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    fondo.paste(discord, (0, 11))
    fondo.save(BEDROCK / "textures/ui/calvos/icono_discord.png", optimize=True)
    # Bedrock no tiene un dibujo plano del escudo.
    colores = {"H": (0xD8, 0xDC, 0xE2), "h": (0x9A, 0xA1, 0xAC), "M": (0xB0, 0x82, 0x4C), "m": (0x8C, 0x63, 0x36), "o": (0x6B, 0x49, 0x27)}
    escudo = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, linea in enumerate(ESCUDO):
        for x, c in enumerate(linea):
            if c in colores:
                escudo.putpixel((x, y), (*colores[c], 255))
    escudo.save(BEDROCK / "textures/ui/calvos/icono_escudo.png", optimize=True)
    # El del farol del mar es una tira animada, que en un botón sale entera: este está quieto.
    farol = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            borde, dentro = min(x, y, 15 - x, 15 - y), max(abs(x - 7.5), abs(y - 7.5))
            c = (0x7F, 0xA8, 0xA2) if borde == 0 else (0xA9, 0xC9, 0xC0) if borde == 1 else (0xF4, 0xFB, 0xF6) if dentro < 3 else (0xD3, 0xE8, 0xDF)
            if borde > 1 and x in (4, 11) and y in (4, 11) or borde > 1 and (x + 3 * y) % 11 == 0 and dentro >= 3:
                c = (0xB4, 0xD6, 0xCC)
            farol.putpixel((x, y), (*c, 255))
    farol.save(BEDROCK / "textures/ui/calvos/icono_farol_mar.png", optimize=True)
    # El cuero lo tiñe el juego en la mano, pero en un botón sale gris; y las cabezas no tienen dibujo plano.
    cuero = {"h": (0xCB, 0x86, 0x5A), "B": (0xA9, 0x67, 0x42), "b": (0x84, 0x4D, 0x30), "d": (0x4F, 0x2B, 0x1A), "s": (0xE0, 0xBC, 0x86)}
    for nombre, lineas in CUERO.items():
        prenda = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y, linea in enumerate(lineas.split(), (16 - len(lineas.split())) // 2):
            for x, c in enumerate(linea):
                if c in cuero:
                    prenda.putpixel((x, y), (*cuero[c], 255))
        prenda.save(BEDROCK / f"textures/ui/calvos/icono_cuero_{nombre}.png", optimize=True)
    for nombre, (tintas, cara) in CABEZAS.items():
        cabeza(tintas, cara.split()).save(BEDROCK / f"textures/ui/calvos/icono_cabeza_{nombre}.png", optimize=True)

    def volver(d):
        k = P * FINO
        for tinta, grueso in ((HONDO, 7), (blanco, 3.6)):
            d.line([(6 * k, 12 * k), (19 * k, 12 * k)], tinta, round(grueso * k))
            d.line([(11.5 * k, 6.5 * k), (6 * k, 12 * k), (11.5 * k, 17.5 * k)], tinta, round(grueso * k), joint="curve")
            for x, y in ((6, 12), (19, 12), (11.5, 6.5), (11.5, 17.5)):
                r = grueso / 2
                d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], tinta)
    dibujo("icono_volver", 24, 24, volver)
    ventanas.dibujos(sys.modules[__name__], RAIZ)


def cabeza(tintas, cara):
    """Un cubo visto de esquina, como los bloques en el inventario, con esa cara de 8 por 8."""
    lado, im = 64, Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    plana = Image.new("RGBA", (8, 8))
    for y, linea in enumerate(cara):
        for x, c in enumerate(linea):
            plana.putpixel((x, y), (*tintas[c], 255))
    piel = [tintas[cara[y][x]] for y in range(2) for x in range(8)]
    lisa = Image.new("RGBA", (8, 8))
    for y in range(8):
        for x in range(8):
            lisa.putpixel((x, y), (*piel[(x * 3 + y * 5) % 16], 255))
    # Cada cara: dónde cae su esquina, hacia dónde van su ancho y su alto, y cuánta luz recibe.
    for dibujo_, (x0, y0), (ax, ay), (bx, by), luz in ((lisa, (32, 3), (28, 14), (-28, 14), 1.0), (plana, (4, 17), (28, 14), (0, 30), .86), (lisa, (32, 31), (28, -14), (0, 30), .62)):
        det = ax * by - ay * bx
        for y in range(lado):
            for x in range(lado):
                px, py = x + .5 - x0, y + .5 - y0
                u, v = (px * by - py * bx) / det, (ax * py - ay * px) / det
                if 0 <= u < 1 and 0 <= v < 1:
                    r, g, b, _ = dibujo_.getpixel((int(u * 8), int(v * 8)))
                    im.putpixel((x, y), (round(r * luz), round(g * luz), round(b * luz), 255))
    return im


CUERO = {
    "casco": "....dddddddd.... ...dhhBBBBBBd... ..dhhBBBBBBBbd.. ..dhBBBBBBBBbd.. ..dhBBBBBBBBbd.. ..dBBssssssBbd.. ..dBBddddddBbd.. ..dBbd....dBbd.. ..dBbd....dbbd.. ..dddd....dddd..",
    "peto": "..ddd......ddd.. .dhBBd....dBBbd. .dhBBBddddBBBbd. .dhBBBBssBBBBbd. .dBBBBBssBBBBbd. .ddBBBBssBBBbdd. ...dhBBssBBbd... ...dhBBBBBBbd... ...dhBBBBBBbd... ...dssssssssd... ...dBBBBBBbbd... ...dBBBBBBbbd... ....dddddddd....",
    "grebas": "..dddddddddddd.. ..dssssssssssd.. ..dhBBBBBBBBbd.. ..dhBBBBBBBBbd.. ..dhBBbddBBBbd.. ..dhBbd..dBBbd.. ..dhBbd..dBBbd.. ..dhBbd..dBBbd.. ..dBBbd..dBBbd.. ..dBBbd..dBbbd.. ..dssbd..dssbd.. ..dBbbd..dBbbd.. ..ddddd..ddddd..",
    "botas": "..ddddd..ddddd.. ..dssbd..dssbd.. ..dhBbd..dhBbd.. ..dhBbd..dhBbd.. ..dhBbd..dhBbd.. ddhBBbd..dhBBbdd dhBBBbd..dhBBBbd dBBBBbd..dBBBBbd ddddddd..ddddddd",
}
CABEZAS = {
    "creeper": ({"g": (0x5F, 0xB8, 0x53), "G": (0x86, 0xD4, 0x78), "k": (0x12, 0x1A, 0x12)}, "gGggGggg ggGgggGg gkkggkkg gkkggkkg gggkkggg ggkkkkgg ggkkkkgg ggkggkgg"),
    "zombi": ({"g": (0x53, 0x8C, 0x4A), "G": (0x66, 0xA3, 0x5B), "k": (0x10, 0x12, 0x1A), "n": (0x3C, 0x6A, 0x36)}, "gggGgggg gGggggGg gggggggg gGgggggg gkkggkkg gggnnggg ggnggngg gggGgggg"),
    "esqueleto": ({"g": (0xC9, 0xC9, 0xC9), "G": (0xDF, 0xDF, 0xDF), "k": (0x2E, 0x2E, 0x32), "n": (0x86, 0x86, 0x8A)}, "ggGggggg gGggggGg gggggggg ggGggGgg gkkggkkg gggnnggg gkkkkkkg ggggGggg"),
    "wither": ({"g": (0x2E, 0x2F, 0x33), "G": (0x3E, 0x3F, 0x45), "k": (0x08, 0x08, 0x0A), "n": (0x18, 0x18, 0x1C)}, "ggGggggg gGggggGg gggggggg ggGggGgg gkkggkkg gggnnggg gkkkkkkg ggggGggg"),
    "dragon": ({"g": (0x1C, 0x1A, 0x22), "G": (0x36, 0x32, 0x42), "p": (0xE0, 0x79, 0xFA), "P": (0x8E, 0x35, 0xB8), "n": (0x52, 0x4C, 0x60)}, "GgGggGgG gggggggg gGggggGg gPpggpPg gggggggg gGnnnnGg gGgnngGg gGGGGGGg"),
    "piglin": ({"g": (0xE8, 0x9C, 0x86), "G": (0xF2, 0xB0, 0x9B), "k": (0x2A, 0x1C, 0x1A), "w": (0xF6, 0xF0, 0xEA), "n": (0xC4, 0x70, 0x5E), "t": (0xF4, 0xE2, 0xA8)}, "ggGggggg gGggggGg gkwggwkg gggggggg ggnnnngg gtnkkntg gtnnnntg gggGgggg"),
}


ESCUDO = (
    "................", "..HHHHHHHHHHHh..", "..HMMMMMMmMMmh..", "..HMMmMMMmMMmh..", "..HMMmMMMMMMmh..", "..HMMmMHhMMomh..", "..HMMMMHhMMomh..", "..HMmMHHhhMomh..",
    "..HMmMHHhhMmmh..", "..HMMMMHhMMmmh..", "..HMMmMMMmMmoh..", "...HMmMMMmMmh...", "...HMMMmMMmoh...", "....HMMmMmoh....", ".....HhMmhh.....", ".......hh.......",
)

UI = "textures/ui/calvos/"


def imagen(textura, tam=("100%", "100%"), **mas):
    return {"type": "image", "texture": UI + textura, "size": list(tam), **mas}


def de_la_lista(nombre, como=None):
    return {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": nombre, **({"binding_name_override": como} if como else {})}


def fila():
    """Un botón de la lista: dibujo, texto a la izquierda y flecha."""
    def estado(textura, baja=0):
        return {
            "type": "panel", "size": ["100%", "100%"],
            "controls": [
                {"fondo": imagen(textura, layer=1)},
                {"dentro": {
                    "type": "stack_panel", "orientation": "horizontal", "size": ["100% - 16px", "100%"], "offset": [1, baja], "layer": 2, "anchor_from": "left_middle", "anchor_to": "left_middle",
                    "controls": [
                        {"margen": {"type": "panel", "size": [5, "100%"]}},
                        {"hueco": {
                            "type": "panel", "size": [30, "100%"],
                            "bindings": [{"binding_type": "view", "source_control_name": "dibujo", "resolve_sibling_scope": True, "source_property_name": "(not (#texture = ''))", "target_property_name": "#visible"}],
                            "controls": [{"dibujo": {
                                "type": "image", "layer": 2, "size": [24, 24], "offset": [-2, 0], "keep_ratio": True,
                                "bindings": [
                                    de_la_lista("#form_button_texture", "#texture"), de_la_lista("#form_button_texture_file_system", "#texture_file_system"),
                                    {"binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible"},
                                ],
                            }}],
                        }},
                        {"letra": {"type": "panel", "size": ["fill", "100%"], "controls": [{"texto": {
                            "type": "label", "text": "#form_button_text", "color": SUAVE, "size": ["100%", "default"], "max_size": ["100%", 34], "shadow": False, "layer": 2,
                            "text_alignment": "left", "anchor_from": "left_middle", "anchor_to": "left_middle", "line_padding": 1, "bindings": [de_la_lista("#form_button_text")],
                        }}]}},
                    ],
                }},
                {"flecha": imagen("flecha", (7, 10), layer=2, offset=[-7, baja], anchor_from="right_middle", anchor_to="right_middle")},
            ],
        }
    return {
        "size": ["100%", "100% - 3px"], "anchor_from": "top_middle", "anchor_to": "top_middle", "$pressed_button_name": "button.form_button_click",
        "default_control": "default", "hover_control": "hover", "pressed_control": "pressed",
        # Como en ventanas_bedrock.tocar().
        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}, ventanas.vista(f"(not (({ventanas.B} - '{ventanas.TOCADO}') = {ventanas.B}))", "#default_focus_precedence", de="suyo")],
        "controls": [{"default": estado("fila")}, {"hover": estado("fila_encima")}, {"pressed": estado("fila_pulsada", 1)}],
    }


def marco(dentro):
    return {
        "type": "panel", "size": ["94%", "92%"], "max_size": [300, 236],
        "controls": [
            {"fondo": imagen("panel", layer=0)},
            {"cabecera": {
                "type": "panel", "size": ["100%", 26], "anchor_from": "top_middle", "anchor_to": "top_middle", "layer": 1,
                "controls": [
                    {"color": imagen("cabecera", layer=0)},
                    {"titulo": {
                        "type": "label", "text": "#title_text", "color": BLANCO, "size": ["default", 10], "max_size": ["100% - 50px", 10], "shadow": False, "layer": 2, "offset": [12, 0],
                        "anchor_from": "left_middle", "anchor_to": "left_middle", "bindings": [{"binding_name": "#title_text"}],
                    }},
                    {"cerrar@server_form.calvos_cerrar": {}},
                ],
            }},
            {"cuerpo": {"type": "panel", "size": ["100% - 12px", "100% - 34px"], "offset": [0, 29], "anchor_from": "top_middle", "anchor_to": "top_middle", "layer": 2, "controls": [{"dentro@" + dentro: {}}]}},
        ],
    }


def aspecto():
    barra = {
        "$scroll_size": [4, "100% - 4px"], "$scrolling_pane_size": ["100%", "100%"], "$scrolling_pane_offset": [0, 0], "$scroll_bar_right_padding_size": [0, 0], "$show_background": False,
        "$scroll_box_mouse_image_control": "server_form.calvos_barra", "$scroll_track_image_control": "server_form.calvos_carril",
    }
    boton = {
        "$default_button_texture": UI + "enviar", "$hover_button_texture": UI + "enviar_encima", "$pressed_button_texture": UI + "enviar_pulsado", "$border_visible": False,
        "$default_text_color": BLANCO, "$hover_text_color": BLANCO, "$pressed_text_color": BLANCO,
    }
    return {
        "namespace": "server_form",
        "main_screen_content": {"size": ["100%", "100%"]},
        "calvos_barra": imagen("barra", (4, "100%"), layer=4),
        "calvos_carril": imagen("carril", (4, "100%"), layer=3),
        "calvos_cerrar@common.close_button": {
            "size": [22, 22], "offset": [-3, 0], "anchor_from": "right_middle", "anchor_to": "right_middle", "layer": 6,
            "controls": [{n: {"type": "panel", "size": ["100%", "100%"], "controls": [{"aspa": imagen(t, (14, 14), layer=1)}]}} for n, t in (("default", "cerrar"), ("hover", "cerrar_encima"), ("pressed", "cerrar_pulsado"))],
        },
        "long_form": {"size": ["100%", "100%"], "$show_close_button": False, "$title_text_color": BLANCO, "controls": [
            ventanas.DEL_TITULO, {"lista": {**marco("server_form.long_form_panel"), "visible": False, "bindings": [ventanas.vista(ventanas.ninguna())]}}, *ventanas.ventanas()]},
        "custom_form": {**ventanas.escribir(marco("server_form.custom_form_panel")), "$show_close_button": False, "$title_text_color": BLANCO},
        **ventanas.piezas(ventanas.colores(RAIZ)),
        "long_form_panel": {"controls": [{"scrolling_panel@common.scrolling_panel": {"anchor_to": "top_left", "anchor_from": "top_left", "size": ["100%", "100%"], "$scrolling_content": "server_form.long_form_scrolling_content", **barra}}]},
        "custom_form_panel": barra,
        "long_form_scrolling_content": {
            "size": ["100% - 4px", "100%c"],
            "controls": [
                {"texto": {
                    "type": "panel", "size": ["100%", "100%cm + 8px"],
                    "bindings": [{"binding_name": "#form_text"}, {"binding_type": "view", "source_property_name": "(not (#form_text = ''))", "target_property_name": "#visible"}],
                    "controls": [{"main_label": {"type": "label", "offset": [4, 3], "color": CLARO, "size": ["100% - 8px", "default"], "anchor_from": "top_left", "anchor_to": "top_left", "text": "#form_text", "line_padding": 1}}],
                }},
                {"botones": {"type": "panel", "size": ["100%", "100%c"], "controls": [{"long_form_dynamic_buttons_panel@server_form.long_form_dynamic_buttons_panel": {}}]}},
            ],
        },
        "long_form_dynamic_buttons_panel": {
            "size": ["100%", "100%c"], "offset": [0, 0],
            # En las otras ventanas la lista no se ve: así tampoco se crean sus botones, que pueden ser cientos.
            "bindings": [{"binding_name": "#form_button_contents", "binding_name_override": "#collection_length", "binding_condition": "visible"}],
            "factory": {"name": "buttons", "control_ids": {"button": "server_form.calvos_fila", "label": "@server_form.dynamic_label", "header": "@server_form.dynamic_header", "divider": "@settings_common.option_group_section_divider"}},
        },
        # Los que empiezan por «~» están en otro sitio de la ventana: aquí no se ven ni ocupan. Ver ventanas_bedrock.APARTE.
        # El dato no se llama como los demás: quien mirase el título desde fuera de la lista encontraría este.
        "calvos_fila": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%c"], "controls": [
            {"suyo": ventanas.DEL_BOTON["dato"]}, {"fila": {"type": "panel", "size": ["100%", 40], "bindings": [ventanas.vista(f"(not ({ventanas.papel_} = '~'))", de="suyo")], "controls": [{"suyo": ventanas.DEL_BOTON["dato"]}, {"boton@common.button": fila()}]}}]},
        "custom_form_scrolling_content": {
            "controls": [
                {"generated_form@server_form.generated_contents": {}},
                {"hueco": {"type": "panel", "size": ["100%", 6]}},
                {"submit_button@common_buttons.light_text_button": {
                    "$pressed_button_name": "button.submit_custom_form", "anchor_from": "top_left", "anchor_to": "top_left", "size": ["100%", 32], "$button_text": "#submit_text",
                    "$button_text_binding_type": "global", "$button_binding_condition": "once", "bindings": [{"binding_name": "#submit_button_visible", "binding_name_override": "#visible"}], **boton,
                }},
            ],
        },
    }


# --- Los dibujos que van entre las letras ---------------------------------------------------------------------

# Bedrock lee las letras U+E500 a U+E5FF de font/glyph_E5.png, una por casilla, y las dibuja a su tamaño: un píxel de la hoja es uno del menú,
# así que cada casilla mide lo que se vaya a ver. El centro de la casilla queda a la altura del centro de las letras. Minecraft no usa estas dos hojas.
GRANDE, CHICA = (0xE500, 32), (0xE600, 16)


#: Los iconos de los avisos, a nueve puntos, el tamaño con el que se ven: los de Java, encogidos hasta ahí, no se reconocen.
COLORES = {
    "g": (255, 205, 74), "G": (214, 146, 30), "l": (255, 240, 170), "r": (240, 72, 72), "R": (178, 36, 44), "v": (96, 224, 128), "V": (42, 150, 82),
    "a": (120, 196, 255), "p": (176, 188, 212), "P": (112, 124, 152), "b": (246, 249, 255), "n": (34, 42, 66), "m": (150, 104, 60), "M": (104, 68, 38), "d": (110, 124, 255), "i": (52, 132, 246), "I": (30, 88, 186),
}
ICONOS = {
    "aviso": "....l.... g..lgl..g gg.ggg.gg lgggggggl ggggggggg grgglggrg GGGGGGGGG",
    "error": "...... rr..rr.. rrRrrR.. .rrrR... .rrrR... rrRrrR.. rr..rr..",
    "hecho": ".......vv ......vvV vv...vvV. vvV.vvV.. .vvvvV... ..vvV.... ...V.....",
    "entra": "....vv... ....vvv.. vvvvvvvv. vvvvvvvvv VVVVvvvvV ....vvvV. ....VVV..",
    "sale": "...pp.... ..ppp.... .pppppppp ppppppppp PppppPPPP .Pppp.... ..PPP....",
    "muerte": ".bbbbbbb. bbbbbbbbb bnnbbbnnb bnnbbbnnb bbbbnbbbb .bbbbbbb. ..bnbnb.. ..bbbbb..",
    "privado": "bbbbbbbbb bPbbbbbPb bbPbbbPbb bbbPbPbbb bbbbPbbbb bbbbbbbbb ppppppppp",
    "discord": "..d...d.. .ddddddd. ddddddddd ddbdddbdd ddbdddbdd ddddddddd .dd...dd.",
    "evento": "....l.... ...ggG... ..lgggG.. ..lgggG.. ..lgggG.. .lgggggG. GGGGGGGGG ....m....",
    "obra": "...pppp.. ....ppppp ......mpp .....mMpp ....mM.pp ...mM..p. ..mM..... .mM...... mM.......",
    "reinicio": "..ggggg.. .gbbrbbg. gbbbrbbbg gbbbrbbbg gbbbrrrbG gbbbbbbbG .gbbbbbG. ..gGGGG..",
    "lugar": "..ppppp.. .pnnnrnp. pnnnrrnnp pnnrrrnnp pnnbbbnnP pnnbbnnnP .PnbnnnP. ..PPPPP..",
    "novedades": "......rrr .....rrbr ....rrbrr ...brrrr. ..bbbrr.. .pbbb.... ..pb..... .m.p..... m........",
    "consejo": ".mmmmmm.. .mbbbbbp. .mbpppbp. .mbbbbbp. .mbpppbp. .mbbbbbp. .mbbbbbp. .mmmmmm..",
    "info": "..iiiii.. .iiibiii. iiiibiiii iiiiiiiii iiibbiiiI iiiibiiiI iiiibiiII .iibbbII. ..iIIII..",
    "nuevo": "....l.... ....l.... ...lgl... .llgggll. lggggggGG .GGgggGG. ...GgG... ....G.... ....G....",
}

MONEDA = "..ggggg.. .gllllgG. gllGlGlgG glGgGgGgG glGGGGGgG glGGGGGgG glggggggG .gggggGG. ..GGGGG.."


#: Los colores con los que el juego puede escribir.
DEL_JUEGO = {"6": (255, 170, 0), "a": (85, 255, 85), "b": (85, 255, 255), "c": (255, 85, 85), "d": (255, 85, 255), "e": (255, 255, 85)}


def pinta(texto):
    filas = texto.split()
    im = Image.new("RGBA", (max(map(len, filas)), len(filas)))
    im.putdata([(*COLORES[c], 255) if c in COLORES else (0, 0, 0, 0) for f in filas for c in f.ljust(im.width, ".")])
    return im


def letras():
    hojas, sigue, textos = {h: Image.new("RGBA", (16 * h[1], 16 * h[1]), (0, 0, 0, 0)) for h in (GRANDE, CHICA)}, {GRANDE: 0, CHICA: 0}, {}

    def poner(im, h, alto, filtro=Image.Resampling.LANCZOS):
        """Un dibujo en tantas casillas seguidas como haga falta. Devuelve sus letras."""
        primera, casilla = h
        im = im.convert("RGBA").resize((round(im.width * alto / im.height), alto), filtro)
        n = -(-im.width // casilla)
        if sigue[h] % 16 + n > 16:
            sigue[h] = (sigue[h] // 16 + 1) * 16
        hojas[h].alpha_composite(im, (sigue[h] % 16 * casilla, sigue[h] // 16 * casilla + (casilla - alto) // 2))
        s = "".join(chr(primera + sigue[h] + i) for i in range(n))
        sigue[h] += n
        return s

    logo = Image.open(LETRAS / "logo.png").convert("RGBA")
    # Es más alto que una línea: las que siguen, en blanco, le hacen sitio.
    textos["calvoscraft.logo"] = textos["calvoscraft.logo_menor"] = poner(logo.crop(logo.getbbox()), GRANDE, 32) + "\n\n"
    textos["calvoscraft.alerta"] = poner(Image.open(LETRAS / "alerta.png"), GRANDE, 32) + "\n\n"
    propias = json.loads((RAIZ / "mod/src/main/resources/assets/calvoscraft/lang/en_us.json").read_text())
    for k in propias:
        if k.startswith("calvoscraft.icono."):
            im = pinta(ICONOS[k.rsplit(".", 1)[1]])
            textos[k] = poner(im, CHICA, im.height) + " "
    # La moneda de las cantidades: a nueve puntos, la de los menús sería una mancha.
    im = pinta(MONEDA)
    # Con un espacio que no se parte: la cifra no se queda sola en la línea siguiente.
    textos["calvoscraft.moneda"] = poner(im, CHICA, im.height) + "\u00a0"
    textos["calvoscraft.monedas"] = textos["calvoscraft.moneda"] + "%1$s"
    caras, claves = Image.open(LETRAS / "chat/caras.png").convert("RGBA"), [k for k in propias if k.startswith("calvoscraft.cara.")]
    lado = caras.height
    assert caras.width == lado * len(claves), "Las caras de caras.png no son las de los textos."
    for i, k in enumerate(claves):
        textos[k] = poner(caras.crop((i * lado, 0, (i + 1) * lado, lado)), CHICA, 8, Image.Resampling.NEAREST) + " "
    # Las caras de la carrera de cerdos, para la barra de arriba (TiraCarrera.java).
    for i in range(6):
        textos[f"calvoscraft.cerdo.{i + 1}"] = poner(cerdos.cabeza(i, 96), CHICA, 12)
    # Hacia dónde hay que ir: dieciséis flechas, como las de Java (font/rumbo.json) y con su celeste. Son más finas: a este tamaño, en las anchas no se sabe cuál es la punta.
    for i in range(16):
        giro, medio, lado = math.radians(22.5 * i), 104, 208
        punta = [(medio + 100 * (x * math.cos(giro) - y * math.sin(giro)), medio + 100 * (x * math.sin(giro) + y * math.cos(giro))) for x, y in ((0, -1), (0.56, 0.78), (0, 0.4), (-0.56, 0.78))]
        f = Image.new("RGBA", (lado, lado), (0x55, 0xFF, 0xFF, 0))
        ImageDraw.Draw(f).polygon(punta, (0x55, 0xFF, 0xFF, 255))
        textos[f"calvoscraft.rumbo.{i}"] = poner(f, CHICA, 13, Image.Resampling.BOX)
    # Los títulos, con la letra del juego: dibujados a nueve puntos no se leen.
    for clave, (titulo, color) in TITULO.items():
        rgb = [color >> n & 255 for n in (16, 8, 0)]
        cercano = min("6abcde", key=lambda c: sum((a - b) ** 2 for a, b in zip(rgb, DEL_JUEGO[c])))
        textos[f"calvoscraft.titulo.{clave}"] = f"§8[§{cercano}{titulo}§8]§r "
    textos["calvoscraft.chat.habla"] = "%1$s%3$s %2$s§7»§r %4$s"
    (BEDROCK / "font").mkdir(exist_ok=True)
    for (primera, _), hoja in hojas.items():
        hoja.save(BEDROCK / f"font/glyph_{primera >> 8:X}.png", optimize=True)
    (RAIZ / "mod/src/main/resources/calvoscraft/letras_bedrock.json").write_text(json.dumps(textos, ensure_ascii=True, indent=1) + "\n")
    print(f"Letras de Bedrock: {len(textos)}")


def main():
    dibujos()
    letras()
    ruta = BEDROCK / "ui/server_form.json"
    ruta.parent.mkdir(exist_ok=True)
    ruta.write_text(json.dumps(aspecto(), ensure_ascii=False, separators=(",", ":")) + "\n")
    carga_bedrock.dibujos(BEDROCK, LETRAS.parents[2])
    for nombre, otra in (("death_screen", muerte_bedrock), ("progress_screen", carga_bedrock)):
        ruta.with_name(f"{nombre}.json").write_text(json.dumps(otra.pantalla(), ensure_ascii=False, separators=(",", ":")) + "\n")
    print("Menús de Bedrock:", ruta.relative_to(RAIZ))


if __name__ == "__main__":
    main()
