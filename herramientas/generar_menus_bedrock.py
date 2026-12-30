#!/usr/bin/env python3
"""El aspecto de los menús de Bedrock: el mismo azul noche de los de Java, en lugar del marco gris de serie.

Escribe servidor/bedrock/ui/server_form.json y sus dibujos. El juego junta ese archivo con el suyo pieza a pieza: aquí solo van las que cambian.
Las medidas son puntos del juego; los dibujos van a 4×.
"""
import json
from pathlib import Path

from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
BEDROCK = RAIZ / "servidor/bedrock"
LETRAS = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/font"
P, FINO = 4, 4
FONDO, BORDE, SOMBRA = (17, 26, 48), (54, 75, 118), (8, 13, 27)
FILA, FILA_BORDE, HONDO = (28, 41, 71), (44, 62, 102), (12, 19, 37)
MORADO, ORO, VERDE = (96, 70, 158), (255, 205, 74), (52, 168, 102)
CLARO, BLANCO = [0.80, 0.85, 0.95], [1.0, 1.0, 1.0]


def caja(d, xy, radio, relleno, borde=None, grueso=1.0):
    k = P * FINO
    x0, y0, x1, y1 = (v * k for v in xy)
    d.rounded_rectangle((x0, y0, x1 - 1, y1 - 1), radio * k, relleno if borde is None else borde)
    if borde is not None:
        g = grueso * k
        d.rounded_rectangle((x0 + g, y0 + g, x1 - 1 - g, y1 - 1 - g), max(0, radio - grueso) * k, relleno)


def dibujo(nombre, ancho, alto, pinta, corte=None):
    g = Image.new("RGBA", (ancho * P * FINO, alto * P * FINO), (0, 0, 0, 0))
    pinta(ImageDraw.Draw(g))
    # Se reduce con el color ya multiplicado por su opacidad: sin esto, los bordes salen con un cerco oscuro.
    im = g.convert("RGBa").resize((ancho * P, alto * P), Image.Resampling.BOX).convert("RGBA")
    ruta = BEDROCK / f"textures/ui/calvos/{nombre}.png"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    im.save(ruta, optimize=True)
    if corte:
        ruta.with_suffix(".json").write_text(json.dumps({"nineslice_size": corte, "base_size": [ancho, alto]}) + "\n")


def dibujos():
    def panel(d):
        caja(d, (0, 0, 32, 32), 7, FONDO, SOMBRA, 1)
        caja(d, (1, 1, 31, 31), 6, FONDO, BORDE, 0.75)
    dibujo("panel", 32, 32, panel, 9)

    def cabecera(d):
        # Redonda arriba y recta abajo.
        caja(d, (0, 0, 24, 40), 5, MORADO)
    dibujo("cabecera", 24, 24, cabecera, 7)

    def fila(relleno, borde, grueso=0.75, baja=0):
        def pinta(d):
            caja(d, (0, 1 + baja, 24, 24), 5, SOMBRA)
            caja(d, (0, baja, 24, 23 + baja / 2), 5, relleno, borde, grueso)
        return pinta
    dibujo("fila", 24, 24, fila(FILA, FILA_BORDE), 7)
    dibujo("fila_encima", 24, 24, fila((38, 54, 92), ORO, 1), 7)
    dibujo("fila_pulsada", 24, 24, fila((22, 32, 58), ORO, 1, 1), 7)
    dibujo("enviar", 24, 24, fila(VERDE, (92, 206, 140)), 7)
    dibujo("enviar_encima", 24, 24, fila((64, 190, 118), (255, 255, 255), 1), 7)
    dibujo("enviar_pulsado", 24, 24, fila((40, 140, 84), (255, 255, 255), 1, 1), 7)
    dibujo("hueco", 24, 24, lambda d: caja(d, (0, 0, 24, 24), 4, HONDO), 6)
    dibujo("barra", 4, 12, lambda d: caja(d, (0.5, 0, 3.5, 12), 1.5, (92, 116, 170)), [1, 3, 1, 3])
    dibujo("carril", 4, 12, lambda d: caja(d, (1, 0, 3, 12), 1, HONDO), [1, 3, 1, 3])

    def aspa(fondo):
        def pinta(d):
            caja(d, (0, 0, 14, 14), 4, fondo)
            k = P * FINO
            for a, b in (((4.6, 4.6), (9.4, 9.4)), ((9.4, 4.6), (4.6, 9.4))):
                d.line([(a[0] * k, a[1] * k), (b[0] * k, b[1] * k)], (255, 255, 255), round(1.5 * k))
                for x, y in (a, b):
                    d.ellipse([(x - .75) * k, (y - .75) * k, (x + .75) * k, (y + .75) * k], (255, 255, 255))
        return pinta
    dibujo("cerrar", 14, 14, aspa((70, 50, 122)))
    dibujo("cerrar_encima", 14, 14, aspa((214, 78, 92)))
    dibujo("cerrar_pulsado", 14, 14, aspa((160, 52, 66)))

    def flecha(d):
        k = P * FINO
        d.line([(1.5 * k, 1.5 * k), (5 * k, 5 * k), (1.5 * k, 8.5 * k)], (128, 148, 192), round(1.4 * k), joint="curve")
        for x, y in ((1.5, 1.5), (1.5, 8.5)):
            d.ellipse([(x - .7) * k, (y - .7) * k, (x + .7) * k, (y + .7) * k], (128, 148, 192))
    dibujo("flecha", 7, 10, flecha)

    # Los iconos de los menús de Java, recortados de sus láminas.
    def lamina(nombre, filas, columnas):
        trozos = [[Image.open(LETRAS / f"{nombre}_{f}{c}.png").convert("RGBA") for c in range(columnas)] for f in range(filas)]
        im = Image.new("RGBA", (sum(t.width for t in trozos[0]), sum(f[0].height for f in trozos)))
        y = 0
        for f in trozos:
            x = 0
            for t in f:
                im.paste(t, (x, y))
                x += t.width
            y += f[0].height
        return im
    perfil, ivy = lamina("coleccion_perfil", 2, 3), lamina("menu_ivy", 4, 3)
    for im, nombre, x, y in (*((perfil, n, 38, 38 + 72 * i) for i, n in enumerate(("misiones", "encargo", "regalo", "coleccion", "progresos"))),
                             (ivy, "recado", 82, 394), (ivy, "parcelas", 308, 394), (ivy, "curacion", 534, 394)):
        recorte(im, x, y).save(BEDROCK / f"textures/ui/calvos/icono_{nombre}.png", optimize=True)


def recorte(im, x, y):
    """El icono cuadrado que hay alrededor de ese punto, con las esquinas transparentes."""
    fondo = {FILA}
    parecido = lambda c: any(sum(abs(a - b) for a, b in zip(c[:3], f)) < 14 for f in fondo) or c[3] < 200
    lados = []
    for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        # Por la orilla del icono, donde no hay dibujo.
        n = 0
        while not parecido(im.getpixel((x + dx * n, y + dy * n))):
            n += 1
        lados.append(n)
    caja_ = (x - lados[0] + 1, y - lados[2] + 1, x + lados[1], y + lados[3])
    t = im.crop(caja_).convert("RGB")
    w, h = t.size
    m = Image.new("L", (w * 4, h * 4))
    ImageDraw.Draw(m).rounded_rectangle((2, 2, w * 4 - 3, h * 4 - 3), w * 0.22 * 4, 255)
    t.putalpha(m.resize((w, h), Image.Resampling.LANCZOS))
    return t.resize((96, 96), Image.Resampling.LANCZOS)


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
                            "type": "label", "text": "#form_button_text", "color": CLARO, "size": ["100%", "default"], "max_size": ["100%", 31], "shadow": False, "layer": 2,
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
        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
        "controls": [{"default": estado("fila")}, {"hover": estado("fila_encima")}, {"pressed": estado("fila_pulsada", 1)}],
    }


def marco(dentro):
    return {
        "size": ["94%", "92%"], "max_size": [300, 236], "$show_close_button": False, "$title_text_color": BLANCO,
        "controls": [
            {"fondo": imagen("panel", layer=0)},
            {"cabecera": {
                "type": "panel", "size": ["100% - 4px", 24], "offset": [0, 2], "anchor_from": "top_middle", "anchor_to": "top_middle", "layer": 1,
                "controls": [
                    {"color": imagen("cabecera", layer=0)},
                    {"titulo": {
                        "type": "label", "text": "#title_text", "color": BLANCO, "size": ["default", 10], "max_size": ["100% - 50px", 10], "shadow": True, "layer": 2, "offset": [10, 1],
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
            "size": [22, 22], "offset": [-2, 0], "anchor_from": "right_middle", "anchor_to": "right_middle", "layer": 6,
            "controls": [{n: {"type": "panel", "size": ["100%", "100%"], "controls": [{"aspa": imagen(t, (14, 14), layer=1)}]}} for n, t in (("default", "cerrar"), ("hover", "cerrar_encima"), ("pressed", "cerrar_pulsado"))],
        },
        "long_form": marco("server_form.long_form_panel"),
        "custom_form": marco("server_form.custom_form_panel"),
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
            "factory": {"name": "buttons", "control_ids": {"button": "server_form.calvos_fila", "label": "@server_form.dynamic_label", "header": "@server_form.dynamic_header", "divider": "@settings_common.option_group_section_divider"}},
        },
        "calvos_fila": {"type": "panel", "size": ["100%", 40], "controls": [{"boton@common.button": fila()}]},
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
#: Lo que mide una línea de texto: lo que lleva dentro no puede ser más alto.
LINEA = 9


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
    propias = json.loads((RAIZ / "mod/src/main/resources/assets/calvoscraft/lang/en_us.json").read_text())
    iconos, caras = Image.open(LETRAS / "chat/iconos.png").convert("RGBA"), Image.open(LETRAS / "chat/caras.png").convert("RGBA")
    for prefijo, tira, alto, filtro in (("calvoscraft.icono.", iconos, LINEA, Image.Resampling.LANCZOS), ("calvoscraft.cara.", caras, 8, Image.Resampling.NEAREST)):
        claves = [k for k in propias if k.startswith(prefijo)]
        ancho = tira.width // len(claves)
        for i, k in enumerate(claves):
            textos[k] = poner(tira.crop((i * ancho, 0, (i + 1) * ancho, tira.height)), CHICA, alto, filtro) + " "
    for k in propias:
        if k.startswith("calvoscraft.titulo."):
            textos[k] = poner(Image.open(LETRAS / f"chat/titulo_{k.rsplit('.', 1)[1]}.png"), CHICA, LINEA) + " "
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
    print("Menús de Bedrock:", ruta.relative_to(RAIZ))


if __name__ == "__main__":
    main()
