"""La pantalla que sale al morir, en Bedrock: la misma ventana que en Java (cliente/MuertePropia.java). La escribe generar_menus_bedrock.py.

No lee nada del servidor: Bedrock solo le da la causa, y la tumba llega después de abrirse. Por eso la frase de los objetos vale también para quien no llevaba ninguno.
"""
from ventanas_bedrock import BLANCO, CLARO, SUAVE, TINTA, UI, en, imagen

#: El color y el paisaje de «Tu tumba», como en juego/Titulos.java.
COLOR, PAISAJE = "2D3975", "noche_c"
ANCHO, CABECERA, FILA = 290, 44, 34


def rotulo(texto, tinta, talla=1.0, **mas):
    return {"type": "label", "text": texto, "color": tinta, "font_scale_factor": talla, "shadow": False, "layer": 3, **mas}


def boton(nombre, texto, pulsa, clase, alto, tinta, **donde):
    """@param pulsa lo que dice Bedrock de este botón: si está a la vista y si ya se puede pulsar"""
    dibujo = UI + clase
    return {f"{nombre}@common_buttons.light_text_button": {
        "size": ["100%", alto], **donde, "$button_text": texto, "$pressed_button_name": f"button.{nombre}", "$border_visible": False,
        "$default_button_texture": dibujo, "$hover_button_texture": dibujo + "_encima", "$pressed_button_texture": dibujo + "_pulsado", "$locked_button_texture": UI + "enviar_gris",
        "$default_text_color": tinta, "$hover_text_color": tinta, "$pressed_text_color": tinta, "$locked_text_color": SUAVE,
        "bindings": [{"binding_name": f"#{pulsa}_enabled", "binding_name_override": "#enabled"}, {"binding_name": f"#{pulsa}_visible", "binding_name_override": "#visible"}],
    }}


def ventana():
    return {"type": "panel", "size": ["92%", 168], "max_size": [ANCHO, 168], **en("center", 0, -8), "controls": [
        {"fondo": imagen(f"panel_{COLOR}", layer=0)},
        {"cabecera": {"type": "panel", "size": ["100%", CABECERA], **en("top_middle"), "layer": 1, "controls": [
            {"color": imagen(f"cabecera_{COLOR}", layer=0)},
            {"cielo": {"type": "panel", "size": ["100% - 2px", "100% - 1px"], **en("bottom_middle"), "clips_children": True, "layer": 1, "controls": [
                {"paisaje": imagen(f"e/{PAISAJE}", ("808%y", "100%"), **en("bottom_right", 106))}]}},
            {"figura": imagen("figura-tumba", (36, 36), **en("left_middle", 9, 1), layer=3)},
            {"titulo": rotulo("¡Has muerto!", BLANCO, 1.4, **en("top_left", 54, 8), max_size=["100% - 62px", 14])},
            {"causa": rotulo("#death_reason_text", CLARO, 0.8, **en("top_left", 54, 24), size=["100% - 104px", "default"], max_size=["100% - 104px", 17], enable_profanity_filter=True,
                             bindings=[{"binding_name": "#death_reason_text"}])},
        ]}},
        {"objetos": {"type": "panel", "size": ["100% - 16px", FILA], **en("top_middle", 0, CABECERA + 8), "layer": 1, "controls": [
            {"hondo": imagen("hundida", layer=0)},
            {"brujula": {"type": "image", "texture": "textures/items/compass_item", "size": [20, 20], **en("left_middle", 9, 0), "layer": 3}},
            {"donde": rotulo("Si llevabas objetos, están en tu tumba", BLANCO, 0.9, **en("top_left", 38, 7), max_size=["100% - 44px", 10])},
            {"senal": rotulo("La brújula señala hacia ella", SUAVE, 0.8, **en("top_left", 38, 19), max_size=["100% - 44px", 9])},
        ]}},
        {"botones": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 16px", 64], **en("bottom_middle", 0, -9), "layer": 1, "controls": [
            boton("respawn_button", "Reaparecer", "respawn", "enviar_oro", 34, TINTA),
            {"aire": {"type": "panel", "size": ["100%", 5]}},
            boton("main_menu_button", "Salir al menú principal", "quit", "enviar", 25, BLANCO),
        ]}},
    ]}


def pantalla():
    return {
        "namespace": "death",
        "death_screen_content": {"controls": [
            {"muerte": {"type": "panel", "size": ["100%", "100%"], "bindings": [{"binding_name": "#buttons_and_deathmessage_visible", "binding_name_override": "#visible"}], "controls": [{"ventana": ventana()}]}},
            {"cargando": rotulo("Preparando el mundo…", BLANCO, **en("top_middle", 0, "85%"), bindings=[{"binding_name": "#loading_message_visible", "binding_name_override": "#visible"}])},
        ]},
        # Lo que oscurece el mundo: más cuanto más abajo, y con algo de rojo. El mismo velo de Java.
        "background_gradient": {"color1": [0.165, 0.039, 0.094, 0.54], "color2": [0.086, 0.027, 0.086, 0.83]},
    }
