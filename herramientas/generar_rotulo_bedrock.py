#!/usr/bin/env python3
"""El rótulo de los juegos y las barras de jefe en Bedrock, con el aspecto de los de Java (cliente/Rotulos.java).

Son piezas de hud_screen.json, que escribe generar_mapa_bedrock.py: ejecutar ese. El juego las junta con las suyas por su nombre.
De qué juego es un título lo dice una marca invisible al principio, dos códigos de color (Juegos.titulo): sin marca, el título sale como el de serie.
"""
import json

from PIL import Image

from generar_menus_bedrock import AZUL, AZUL2, BARRA, BEDROCK, PANEL, RAIZ, caja, dibujo

GUI = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui"
#: La marca de cada juego: la misma cifra que Juegos.MARCAS.
MARCAS = {"calva": ("1", "La calva resbaladiza"), "menu": ("2", "El menú del día"), "patata": ("3", "La patata caliente"),
          "creeper": ("4", "El Rey Creeper"), "dice": ("5", "Simón dice"), "brocha": ("6", "Brocha gorda"), "esbirros": ("7", "Los esbirros"), "guardia": ("8", "La guardia"), "contrarreloj": ("9", "Contrarreloj")}
# El que aún no tiene dibujo sale con el título de serie.
MARCAS = {k: v for k, v in MARCAS.items() if (GUI / f"titulo/juego_{k}.png").exists()}
#: En puntos del juego. TEXTO es donde empieza a leerse; ALZA, lo que queda libre debajo para la barra de objetos y la línea de encima.
ANCHO, ALTO, PESTANA, TEXTO, FIGURA, ALZA = 226, 36, 12, 48, 42, 74
#: Lo que el chat deja libre abajo: el rótulo y un poco de aire.
OCUPA = ALZA + ALTO + PESTANA + 4
#: De un cartel de arriba al siguiente: lo que mide el de dos renglones y un poco de aire.
CARTEL = 34


def dibujos():
    dibujo("rotulo", 24, 24, lambda d: caja(d, (0, 0, 24, 24), 6, (*PANEL, 205), (*BARRA, 120), 0.75), 8)
    dibujo("rotulo_pestana", 48, 14, lambda d: caja(d, (0, 0, 48, 22), 5, (255, 255, 255, 235)), 6, (AZUL, AZUL2, 0, 6, 42))
    dibujo("barra_jefe", 24, 22, lambda d: caja(d, (0, 0, 24, 22), 6, (*PANEL, 190), (*BARRA, 90), 0.75), 8)
    for cual in MARCAS:
        im = Image.open(GUI / f"titulo/juego_{cual}.png").convert("RGBA").convert("RGBa").resize((FIGURA * 3, FIGURA * 3), Image.Resampling.LANCZOS).convert("RGBA")
        im.quantize(64, method=Image.Quantize.FASTOCTREE).save(BEDROCK / f"textures/ui/calvos/juego_{cual}.png", optimize=True)
    logo = Image.open(GUI / "lista/logo.png").convert("RGBA")
    logo = logo.crop(logo.getbbox())
    logo = logo.resize((192, round(192 * logo.height / logo.width)), Image.Resampling.LANCZOS)
    logo.quantize(64, method=Image.Quantize.FASTOCTREE).save(BEDROCK / "textures/ui/calvos/rotulo_logo.png", optimize=True)
    return logo.width / logo.height


def piezas():
    logo = Image.open(BEDROCK / "textures/ui/calvos/rotulo_logo.png")
    global_ = lambda nombre, a: {"binding_name": nombre, "binding_name_override": a, "binding_type": "global"}
    # Una pieza no puede mirar dentro de un dato que recibe ella misma: lo recibe calvos_titulo y lo miran las demás.
    si = lambda que: {"binding_type": "view", "source_control_name": "calvos_titulo", "source_property_name": que, "target_property_name": "#visible"}
    falta = lambda marca: f"((#text - '§{marca}§r') = #text)"
    ninguno, alguno = falta("1"), f"(not {falta('1')})"
    for marca, _ in list(MARCAS.values())[1:]:
        # El juego se salta un «not» delante de varias condiciones unidas: hay que negarlas una a una.
        ninguno, alguno = f"({ninguno} and {falta(marca)})", f"({alguno} or (not {falta(marca)}))"
    centro = {"anchor_from": "top_middle", "anchor_to": "top_middle"}
    abajo = {"anchor_from": "bottom_middle", "anchor_to": "bottom_middle"}
    esquina = {"anchor_from": "top_left", "anchor_to": "top_left"}
    sombra = [{"requires": "(not $title_shadow)", "$show_shadow": False}, {"requires": "$title_shadow", "$show_shadow": True}]
    tarda = [{"requires": "$subtitle_initially_visible", "$anim_type": 1.0}, {"requires": "(not $subtitle_initially_visible)", "$anim_type": "@hud.anim_subtitle_text_alpha_in"}]
    color = "$title_command_text_color"
    comun = {"type": "label", "color": color, "enable_profanity_filter": True, "text": "#text", "layer": 31, "localize": False}

    # El de serie, para los títulos que no son de un juego. Como viene en Minecraft 1.26, salvo la capa y el fondo: el chat se dibujaba por encima y no se leía ninguno de los dos.
    fondo = "textures/ui/calvos/rotulo"
    lleno = lambda de: {"binding_type": "view", "source_control_name": de, "source_property_name": "(not (#text = ''))", "target_property_name": "#visible"}
    # El de encima lleva la animación que retira el título y se transparenta con el ajuste de cada uno; el que va dentro, no. Como vecinos, cada uno mediría al otro sin fin («%sm»).
    dentro = lambda de: [{"calvos_fondo": {"type": "image", "size": ["100%", "100%"], "texture": fondo, "bindings": [lleno(de)]}}]
    de_serie = {"type": "stack_panel", "orientation": "vertical", "offset": [0, -19], "layer": 40, "bindings": [si(ninguno)], "controls": [
        {"title_frame": {"type": "panel", "size": ["100%", "100%cm"], "controls": [
            {"title_background": {"type": "image", "size": ["100%sm + 30px", "100%sm + 6px"], "texture": fondo, "alpha": "@hud.anim_title_background_alpha_in", "controls": dentro("calvos_titulo")}},
            {"title": {**comun, **centro, "font_size": "extra_large", "variables": sombra, "shadow": "$show_shadow", "text_alignment": "center", "offset": [0, 6], "bindings": [global_("#hud_title_text_string", "#text")]}}]}},
        {"subtitle_frame": {"type": "panel", "size": ["100%", "100%cm"], "controls": [
            {"subtitle_background": {"type": "image", "size": ["100%sm + 20px", "100%sm + 5px"], "offset": [0, 16], "texture": fondo, "alpha": "$subtitle_bg", "controls": dentro("calvos_subtitulo"), "variables": [
                {"requires": "$subtitle_initially_visible", "$subtitle_bg": "@hud.anim_title_background_alpha_in"}, {"requires": "(not $subtitle_initially_visible)", "$subtitle_bg": "@hud.anim_subtitle_background_alpha_in"}]}},
            {"subtitle": {**comun, **centro, "font_size": "large", "variables": tarda + sombra, "shadow": "$show_shadow", "alpha": "$anim_type", "text_alignment": "center", "offset": [1, 19], "bindings": [global_("#hud_subtitle_text_string", "#text")]}}]}}]}

    def juego(cual, marca, nombre):
        return {f"juego_{cual}": {"type": "panel", "size": ["100%", "100%"], "layer": 3, "bindings": [si(f"(not {falta(marca)})")], "controls": [
            {"figura": {"type": "image", "texture": f"textures/ui/calvos/juego_{cual}", "size": [FIGURA, FIGURA], **esquina, "offset": [2, PESTANA + ALTO - FIGURA - 1], "layer": 3}},
            {"pestana": {"type": "image", "texture": "textures/ui/calvos/rotulo_pestana", "size": ["100%c + 14px", 14], **esquina, "offset": [TEXTO - 6, 0], "layer": 1, "controls": [
                {"nombre": {"type": "label", "text": nombre, "localize": False, "color": color, "font_scale_factor": 0.9, "shadow": False, "layer": 1}}]}}]}}

    rotulo = {"type": "panel", "size": [ANCHO, ALTO + PESTANA], "anchor_from": "bottom_middle", "anchor_to": "bottom_middle", "offset": [0, -ALZA], "bindings": [si(alguno)], "controls": [
        {"franja": {"type": "image", "texture": "textures/ui/calvos/rotulo", "size": [ANCHO, ALTO], **esquina, "offset": [0, PESTANA], "layer": 2}},
        *[juego(cual, *como) for cual, como in MARCAS.items()],
        # El logo, en su propia pestaña: dentro de la franja lo tapaban los títulos largos, como «¡Que no te muevas!».
        {"pestana_logo": {"type": "image", "texture": "textures/ui/calvos/rotulo_pestana", "size": [60, 14], "anchor_from": "top_right", "anchor_to": "top_right", "offset": [-6, 0], "layer": 1}},
        {"logo": {"type": "image", "texture": "textures/ui/calvos/rotulo_logo", "size": [48, round(48 * logo.height / logo.width, 1)], "anchor_from": "top_right", "anchor_to": "top_right", "offset": [-12, 1], "layer": 4}},
        {"aviso": {**comun, **esquina, "font_scale_factor": 1.5, "shadow": False, "offset": [TEXTO, PESTANA + 6], "bindings": [global_("#hud_title_text_string", "#text")]}},
        {"debajo": {**comun, **esquina, "shadow": False, "variables": tarda, "alpha": "$anim_type", "offset": [TEXTO, PESTANA + 22], "bindings": [global_("#hud_subtitle_text_string", "#text")]}}]}

    de_jefe = lambda nombre, a: {"binding_name": nombre, "binding_name_override": a, "binding_type": "collection", "binding_collection_name": "boss_bars"}
    return {
        "hud_title_text": {"type": "panel", "size": ["100%", "100%"], "offset": [0, 0], "layer": 1, "alpha": "@hud.anim_title_text_alpha_in", "propagate_alpha": True, "controls": [
            {"calvos_titulo": {"type": "label", "text": "#text", "alpha": 0, "size": [1, 1], "localize": False, "bindings": [global_("#hud_title_text_string", "#text")]}},
            {"calvos_subtitulo": {"type": "label", "text": "#text", "alpha": 0, "size": [1, 1], "localize": False, "bindings": [global_("#hud_subtitle_text_string", "#text")]}},
            {"de_serie": de_serie}, {"rotulo": rotulo}]},
        # Un renglón o dos, según el texto (TextosGeyser.cartel): el cartel mide lo que su letra y el carril queda siempre a cuatro puntos del borde.
        # Por delante del plano pequeño: si en una pantalla muy estrecha llegan a tocarse, la frase se lee entera.
        "boss_health_panel": {"type": "panel", "size": [182, CARTEL], "layer": 30, **centro, "$progress_bar_collection": "boss_bars", "bindings": [de_jefe("#bar_visible", "#visible")], "controls": [
            {"fondo": {"type": "image", "texture": "textures/ui/calvos/barra_jefe", "size": ["100%cm + 16px", "100%cm + 12px"], "min_size": [150, 22], **centro, "layer": 1, "controls": [
                {"boss_name": {"type": "label", "color": "$boss_name_text_color", "enable_profanity_filter": True, "text": "#bossName", "text_alignment": "center", **centro, "offset": [0, 4], "shadow": False, "layer": 1, "bindings": [de_jefe("#bossName", "#bossName")]}},
                {"carril": {"type": "image", "texture": "textures/ui/White", "color": [0.04, 0.07, 0.15], "size": [134, 3], **abajo, "offset": [0, -4], "layer": 3}},
                {"barra@common.filled_progress_bar_for_collections": {"texture": "textures/ui/White", "size": [134, 3], **abajo, "offset": [0, -4], "layer": 4}}]}}]},
    }
