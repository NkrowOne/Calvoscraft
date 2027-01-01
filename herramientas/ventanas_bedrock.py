"""Las ventanas de Bedrock: la tienda con su ficha, el cuadro de tarjetas del perfil, el tapete de la ruleta, las tarjetas, la lista y la lista con su texto al lado. Las junta generar_menus_bedrock.py: ejecutar ese.

Un formulario de Bedrock solo trae un título, un texto y botones. juego/Aspecto.java escribe al principio del título cómo hay que enseñarlo, en campos que miden siempre
lo mismo, y aquí se leen con las expresiones del juego:

    tienda:lidgac|       13195textures/ui/calvos/m/cara-armeria____________Armería      ventana, color, si lleva monedas, monedas, dibujo y lo que se lee

Visto en un Bedrock real (1.26): lo que parece un número no se escribe ni se puede componer con ello, aunque salga de un texto; por eso el color va en letras y las cifras llevan delante
un relleno que no se ve («§r» y espacios). Restar un texto fijo a algo ya recortado tampoco da nada. Un dato que no llega no cambia lo que depende de él: lo que puede faltar empieza oculto.
Los botones van en puestos fijos: cada pieza de la ventana sabe cuál es el suyo. Los que sobran llegan vacíos y no se enseñan.
En la tienda se elige un artículo sin preguntar al servidor: cada uno es un interruptor, y su ficha, con lo que se puede hacer con él, ya está puesta y se enseña al tocarlo.
"""
import re
import shutil

from PIL import Image, ImageDraw, ImageFilter

UI = "textures/ui/calvos/"
#: Lo que ocupa cada campo del título, con sus dos puntos.
VENTANA, COLOR, HAY_SALDO, SALDO, FIGURA = 7, 6, 1, 24, 45
MARCA = VENTANA + COLOR + HAY_SALDO + SALDO + FIGURA
#: Los puestos de los botones: las pestañas y, en la tienda, cinco por artículo (la casilla, su ficha y tres cosas que hacer con él). El primero de ellos es el que sale al abrir.
PESTANAS, ARTICULOS, POR_ARTICULO, COLUMNAS, TARJETAS, POR_FILA = 7, 48, 5, 4, 48, 6
#: Las tarjetas de las demás listas, que llevan delante el botón de volver.
SUELTAS, SUELTAS_POR_FILA = 50, 5
VENTANAS = ("tienda", "cuadro", "ruleta", "fichas", "franja", "listas", "partes")
#: Lo que va delante de lo que se lee en un botón: su papel, si lleva precio («|» o «.») y el precio.
PAPEL, HAY_PRECIO, PRECIO = 1, 1, 24
BOTON = PAPEL + HAY_PRECIO + PRECIO
#: Lo que mide el nombre de un dibujo de la cabecera, con su relleno.
NOMBRE = FIGURA - len("textures/ui/calvos/m/")

T, B, F = "#title_text", "#form_button_text", "#form_text"
CLARO, SUAVE, BLANCO, ORO, TINTA = [0.80, 0.85, 0.95], [0.72, 0.77, 0.88], [0.96, 0.97, 1.0], [1.0, 0.84, 0.43], [0.23, 0.14, 0.03]


# --- Expresiones ------------------------------------------------------------------------------------------------

def primeros(n, de):
    return f"('%.{n}s' * {de})"


def sin(n, de):
    """Lo que queda al quitar los primeros n."""
    return f"({de} - {primeros(n, de)})"


def es_ventana(cual):
    return f"(not (({T} - '{cual}:') = {T}))"


color_ = primeros(COLOR, sin(VENTANA, T))
hay_saldo_ = f"({primeros(HAY_SALDO, sin(VENTANA + COLOR, T))} = '|')"
saldo_ = primeros(SALDO, sin(VENTANA + COLOR + HAY_SALDO, T))
figura_ = primeros(FIGURA, sin(MARCA - FIGURA, T))
titulo_ = sin(MARCA, T)
papel_ = primeros(PAPEL, B)
hay_precio_ = f"({primeros(HAY_PRECIO, sin(PAPEL, B))} = '|')"
precio_ = primeros(PRECIO, sin(PAPEL + HAY_PRECIO, B))
texto_ = sin(BOTON, B)


def en_letras(color):
    """Un color con una letra por cada cifra: como Aspecto.enLetras."""
    return "".join(chr(ord("a") + int(c, 16)) for c in color)


# --- Piezas -----------------------------------------------------------------------------------------------------

def vista(que, a="#visible", de="dato"):
    return {"binding_type": "view", "source_control_name": de, "resolve_sibling_scope": True, "source_property_name": que, "target_property_name": a}


def de_la_lista(nombre, como=None):
    return {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": nombre, **({"binding_name_override": como} if como else {})}


def imagen(textura, tam=("100%", "100%"), **mas):
    return {"type": "image", "texture": UI + textura, "size": list(tam), **mas}


def en(cual, x=0, y=0):
    return {"anchor_from": cual, "anchor_to": cual, "offset": [x, y]}


def hueco(ancho, alto="100%"):
    return {"type": "panel", "size": [ancho, alto]}


def letra(que, tinta, talla=1.0, **mas):
    """Con «localize», que es lo que vuelve a dejar en uno los «%%» que manda FormulariosGeyser."""
    return {"type": "label", "text": "#text", "color": tinta, "font_scale_factor": talla, "shadow": False, "localize": True, "layer": 6, "bindings": [vista(que, "#text")], **mas}


#: Lo que se lee del formulario. Una pieza no puede mirar dentro de un dato que recibe ella misma: lo recibe esta y lo miran sus hermanas.
DEL_TITULO = {"dato": {"type": "panel", "size": [0, 0], "bindings": [{"binding_name": T}, {"binding_name": F}]}}
DEL_BOTON = {"dato": {"type": "panel", "size": [0, 0], "property_bag": {B: ""}, "bindings": [de_la_lista(B)]}}


def dibujo(tam, **mas):
    """La imagen del botón."""
    return {"type": "image", "size": [tam, tam], "keep_ratio": True, "layer": 5, **mas, "bindings": [
        de_la_lista("#form_button_texture", "#texture"), de_la_lista("#form_button_texture_file_system", "#texture_file_system"),
        {"binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible"}]}


def tocar(normal, encima, pulsado, **mas):
    """Lo que se toca: solo el fondo cambia. Lo demás va encima, una vez."""
    return {"$pressed_button_name": "button.form_button_click", "size": ["100%", "100%"], "layer": 2, "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
        "default_control": "default", "hover_control": "hover", "pressed_control": "pressed",
        "controls": [{"default": imagen(normal)}, {"hover": imagen(encima)}, {"pressed": imagen(pulsado)}], **mas}


HAY = f"(not (({papel_} = 'z') or ({B} = '')))"


def si_hay(dentro, **mas):
    """Lo de un botón, que no se ve si ese puesto está vacío. Lo que decide está fuera: lo que no se ve puede no estar al día."""
    return {"type": "panel", **mas, "controls": [DEL_BOTON, {"dentro": {"type": "panel", "size": ["100%", "100%"], "visible": False, "bindings": [vista(HAY)], "controls": [DEL_BOTON, *dentro]}}]}


def boton_de_color():
    """Un botón de texto que cambia de color según su papel."""
    return si_hay([
        *({f"fondo_{p}": {"type": "panel", "size": ["100%", "100%"], "bindings": [vista(f"({papel_} = '{p}')")], "controls": [{"boton@common.button": tocar(d, d + "_encima", d + "_pulsado")}]}} for p, d in CLASES.items()),
        {"claro": letra(texto_, BLANCO, max_size=["100% - 8px", 10], bindings=[vista(texto_, "#text"), vista(f"(not ({papel_} = 'o'))")])},
        {"oscuro": letra(texto_, TINTA, max_size=["100% - 8px", 10], bindings=[vista(texto_, "#text"), vista(f"({papel_} = 'o')")])},
    ])


def marco(cual, tam, tope, dentro, toldo=False, frase=True, arriba=(), nombre=(1.25, "55%")):
    """El panel del color de la ventana, con su cabecera: figura, nombre, frase, monedas y el aspa."""
    alto = 36
    return {"type": "panel", "size": tam, "max_size": tope, "visible": False, "layer": 1, "bindings": [vista(es_ventana(cual))], "controls": [
        DEL_TITULO,
        {"fondo@server_form.calvos_fondo": {"layer": 0}},
        {"cabecera": {"type": "panel", "size": ["100%", alto], **en("top_middle"), "layer": 2, "controls": [
            DEL_TITULO,
            {"color@server_form.calvos_color": {}},
            *([{"toldo": {"type": "panel", "size": ["100% - 2px", 9], **en("top_middle"), "clips_children": True, "layer": 1, "controls": [{"rayas": imagen("toldo", (480, 9), **en("top_left"), layer=1)}]}}] if toldo else []),
            {"figura": {"type": "image", "size": [30, 30], "keep_ratio": True, "layer": 3, **en("left_middle", 8, 1), "bindings": [vista(figura_, "#texture")]}},
            {"nombre": letra(titulo_, BLANCO, nombre[0], **en("top_left", 44, 11 if toldo else 7 if frase else 13), max_size=[nombre[1], 13])},
            *([{"frase": letra(F, CLARO, 0.75, **en("top_left", 44, 25 if toldo else 22), max_size=["62%", 8])}] if frase else []),
            {"monedero": {**imagen("monedero", (74, 15)), "layer": 3, **en("right_middle", -30, 2), "visible": False, "bindings": [vista(hay_saldo_)]}},
            {"monedas": letra(saldo_, ORO, **en("right_middle", -40, 2))},
            {"cerrar@server_form.calvos_cerrar": {}}, *arriba,
        ]}},
        {"cuerpo": {"type": "panel", "size": ["100% - 16px", f"100% - {alto + 12}px"], **en("bottom_middle", 0, -7), "layer": 2, "controls": dentro}},
    ]}


def pestanas(cuantas):
    """En fila. La elegida, en oro, no se toca."""
    return {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 19], **en("top_middle"), "collection_name": "form_buttons", "controls": [
        {f"pestana_{k}@server_form.calvos_pestana": {"size": [f"{100 / cuantas:.2f}%", "100%"], "collection_index": k}} for k in range(cuantas)]}


def pestana():
    return si_hay([
        {"otra": {"type": "panel", "size": ["100% - 3px", "100%"], "bindings": [vista(f"(not ({papel_} = 's'))")], "controls": [{"boton@common.button": tocar("pestana", "pestana_encima", "pestana_pulsada")}]}},
        {"esta": imagen("enviar_oro", ("100% - 3px", "100%"), layer=2, bindings=[vista(f"({papel_} = 's')")])},
        {"claro": letra(texto_, BLANCO, 0.9, max_size=["100% - 8px", 9], bindings=[vista(texto_, "#text"), vista(f"(not ({papel_} = 's'))")])},
        {"oscuro": letra(texto_, TINTA, 0.9, max_size=["100% - 8px", 9], bindings=[vista(texto_, "#text"), vista(f"({papel_} = 's')")])},
    ])


def en_filas(alto, filas, dentro):
    """Las filas de una lista con scroll. La que tiene vacío su primer puesto no se ve ni ocupa sitio. @param dentro (fila) -> su primer puesto y lo que lleva"""
    controles = []
    for f in range(filas):
        primero, piezas_ = dentro(f)
        controles += [{f"dato_{f}": {**DEL_BOTON["dato"], "collection_index": primero}}, {f"fila_{f}": {
            "type": "stack_panel", "orientation": "horizontal", "size": ["100%", alto], "collection_name": "form_buttons", "visible": False, "bindings": [vista(HAY, de=f"dato_{f}")], "controls": piezas_}}]
    return {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 5px", "100%c"], **en("top_left"), "collection_name": "form_buttons", "controls": controles}


def con_scroll(contenido, tam, **mas):
    return {"type": "panel", "size": tam, **mas, "controls": [{"lista@common.scrolling_panel": {
        "anchor_to": "top_left", "anchor_from": "top_left", "size": ["100%", "100%"], "$scrolling_content": contenido, "$scroll_size": [4, "100% - 4px"], "$scrolling_pane_size": ["100%", "100%"],
        "$scrolling_pane_offset": [0, 0], "$scroll_bar_right_padding_size": [0, 0], "$show_background": False,
        "$scroll_box_mouse_image_control": "server_form.calvos_barra", "$scroll_track_image_control": "server_form.calvos_carril"}}]}


def etiqueta(papel, fondo, tinta):
    """Lo de abajo de un artículo: su precio o, en siete letras como mucho y sin acentos, cómo está."""
    return {f"etiqueta_{papel}": imagen(fondo, ("100% - 12px", 11), **en("bottom_middle", 0, -5), layer=5, bindings=[vista(f"({papel_} = '{papel}')")])}, \
        {f"precio_{papel}": letra(precio_, tinta, 0.75, **en("bottom_middle", 0, -7), layer=7, bindings=[vista(precio_, "#text"), vista(f"({papel_} = '{papel}')")])}


def casilla(k):
    """Un artículo en su estante. Al tocarlo sale su ficha, que lo busca por su nombre: el interruptor va aquí y no en la plantilla, porque el juego no cambia una variable en el nombre de una pieza."""
    return {f"casilla_{k}": {"collection_index": puesto(k), **si_hay([
        {f"calvos_art_{k}@server_form.calvos_interruptor": {"$toggle_group_forced_index": k, "size": ["100% - 3px", "100% - 3px"], "layer": 2}},
        {"lo_demas@server_form.calvos_articulo": {}},
    ], size=[f"{100 / COLUMNAS:g}%", "100%"])}}


def articulo():
    """Lo que se ve de él encima del interruptor. Los de papel «d» no tienen ficha: avisan al servidor."""
    return {"type": "panel", "size": ["100%", "100%"], "layer": 1, "controls": [
        DEL_BOTON,
        {"directo": {"type": "panel", "size": ["100% - 3px", "100% - 3px"], "bindings": [vista(f"({papel_} = 'd')")], "layer": 3, "controls": [
            {"boton@common.button": tocar("casilla_directa", "casilla_directa_encima", "casilla_directa_encima")}]}},
        {"dibujo": dibujo(28, **en("top_middle", 0, 4))},
        {"nombre": letra(texto_, BLANCO, 0.75, **en("top_middle", 0, 34), size=["100% - 8px", "default"], max_size=["100% - 8px", 24], text_alignment="center")},
        *etiqueta("a", "etiqueta", ORO), *etiqueta("r", "etiqueta", [0.95, 0.60, 0.60]), *etiqueta("t", "etiqueta_tuyo", BLANCO), *etiqueta("x", "etiqueta", SUAVE),
    ]}


def puesto(k, cual=0):
    return PESTANAS + POR_ARTICULO * (k + 1) + cual


def piezas_de_ficha():
    return {
        "calvos_ficha_fondo": {"type": "panel", "size": ["100%", "100%"], "controls": [{"fondo": imagen("ficha")}, {"escena": imagen("escena", ("100% - 10px", 62), **en("top_middle", 0, 5), layer=1)}]},
        "calvos_ficha_dibujo": {"type": "panel", "size": ["100%", 62], **en("top_middle", 0, 5), "layer": 1, "controls": [{"dibujo": dibujo(44, **en("center", 0, -5))}]},
        "calvos_ficha_nombre": {"type": "panel", "size": ["100%", "100%c + 3px"], "controls": [DEL_BOTON, {"texto": letra(texto_, BLANCO, **en("top_left"), size=["100%", "default"], max_size=["100%", 20], text_alignment="left")}]},
        "calvos_ficha_que": {"type": "panel", "size": ["100%", "100%c"], "controls": [
            DEL_BOTON, {"texto": letra(texto_, SUAVE, 0.75, **en("top_left"), size=["100%", "default"], text_alignment="left", line_padding=1)}]},
    }


def ficha(k):
    """Lo que se ve de un artículo al tocarlo. Es opaca y lo tapa todo: debajo está la -1, la que sale al abrir."""
    mia = {"layer": 1} if k < 0 else {"layer": 20, "visible": False, "bindings": [
        {"binding_type": "view", "source_control_name": f"calvos_art_{k}", "source_property_name": "#toggle_state", "target_property_name": "#visible"}]}
    return {f"ficha_{k}" if k >= 0 else "de_entrada": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["100%", "100%"], **mia, "controls": [
        {"fondo@server_form.calvos_ficha_fondo": {}},
        {"dibujo@server_form.calvos_ficha_dibujo": {"collection_index": puesto(k)}},
        {"letras": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 16px", f"100% - {71 + 54}px"], **en("top_middle", 0, 71), "collection_name": "form_buttons", "clips_children": True, "layer": 1, "controls": [
            {"nombre@server_form.calvos_ficha_nombre": {"collection_index": puesto(k)}}, {"que@server_form.calvos_ficha_que": {"collection_index": puesto(k, 1)}}]}},
        *({f"boton_{n}@server_form.calvos_boton": {"collection_index": puesto(k, 2 + n), "size": ["100% - 10px", alto], **en("bottom_middle", 0, -5 - sube), "layer": 2}} for n, (alto, sube) in enumerate(((25, 0), (19, 27), (19, 48)))),
    ]}}


#: De qué color va un botón según su papel.
CLASES = {"o": "enviar_oro", "v": "enviar_verde", "g": "enviar_gris", "n": "enviar", "r": "enviar_rojo"}


def tienda():
    filas = -(-ARTICULOS // COLUMNAS)
    return {
        "calvos_tienda": marco("tienda", ["96%", "96%"], [464, 266], [
            {"pestanas": pestanas(6)},
            {"estantes": con_scroll("server_form.calvos_estantes", ["60%", "100% - 23px"], **en("bottom_left"))},
            {"fichas": {"type": "panel", "size": ["40% - 4px", "100% - 23px"], **en("bottom_right"), "controls": [ficha(k) for k in range(-1, ARTICULOS)]}},
        ], toldo=True),
        "calvos_estantes": en_filas(76, filas, lambda f: (puesto(f * COLUMNAS), [casilla(k) for k in range(f * COLUMNAS, (f + 1) * COLUMNAS)])),
        "calvos_articulo": articulo(), "calvos_pestana": pestana(), **piezas_de_ficha(), "calvos_boton": boton_de_color(),
        "calvos_interruptor@common.toggle": {
            "$toggle_name": "calvos_articulos", "$radio_toggle_group": True, "$toggle_group_default_selected": -1, "$toggle_binding_type": "none", "$toggle_property_bag": {"#toggle_state": False},
            **{f"${a}_control": f"server_form.calvos_{'elegida' if a.startswith('checked') else 'casilla_encima' if a == 'unchecked_hover' else 'casilla'}"
                for a in ("unchecked", "checked", "unchecked_hover", "checked_hover", "unchecked_locked", "checked_locked", "unchecked_locked_hover", "checked_locked_hover")}},
        "calvos_casilla": imagen("casilla"), "calvos_casilla_encima": imagen("casilla_encima"), "calvos_elegida": imagen("casilla_elegida"),
    }


def cuadro():
    """Las tarjetas de «Mi perfil»: seis por fila, con su figura, el nombre, lo que hay dentro y, si se cuenta, cuánto lleva."""
    es = lambda p: vista(f"({papel_} = '{p}')")
    tarjeta = si_hay([
        {"boton@common.button": tocar("casilla", "casilla_encima", "casilla_pulsada", size=["100% - 3px", "100% - 3px"])},
        {"avisa": imagen("casilla_elegida", ("100% - 3px", "100% - 3px"), layer=3, bindings=[es("s")])},
        {"dibujo": dibujo(28, **en("top_middle", 0, 4))},
        {"nombre": letra(texto_, SUAVE, 0.75, **en("top_middle", 0, 34), size=["100% - 7px", "default"], max_size=["100% - 7px", "100% - 38px"], text_alignment="center", line_padding=1)},
        {"barra": {"type": "image", "size": ["100% - 14px", 4], **en("bottom_middle", 0, -5), "layer": 5, "bindings": [vista(precio_, "#texture"), vista(hay_precio_)]}},
        {"apagada": imagen("casilla_apagada", ("100% - 3px", "100% - 3px"), layer=9, bindings=[es("x")])},
    ])
    return {
        "calvos_tarjeta": tarjeta,
        "calvos_cuadro": marco("cuadro", ["96%", "96%"], [500, 266], [
            {"pestanas": pestanas(PESTANAS)},
            {"tarjetas": con_scroll("server_form.calvos_tarjetas", ["100%", "100% - 23px"], **en("bottom_left"))},
        ]),
        "calvos_tarjetas": en_filas(83, -(-TARJETAS // POR_FILA), lambda f: (PESTANAS + f * POR_FILA, [
            {f"tarjeta_{k}@server_form.calvos_tarjeta": {"collection_index": PESTANAS + k, "size": [f"{100 / POR_FILA:.2f}%", "100%"]}} for k in range(f * POR_FILA, (f + 1) * POR_FILA)])),
    }


def fichas():
    """Cualquier lista en la que cada botón tiene su dibujo: el mismo cuadro, sin pestañas, con el texto del formulario encima y «Volver» en la cabecera."""
    filas = en_filas(86, SUELTAS // SUELTAS_POR_FILA, lambda f: (1 + f * SUELTAS_POR_FILA, [
        {f"tarjeta_{k}@server_form.calvos_tarjeta": {"collection_index": 1 + k, "size": [f"{100 / SUELTAS_POR_FILA:.2f}%", "100%"]}} for k in range(f * SUELTAS_POR_FILA, (f + 1) * SUELTAS_POR_FILA)]))
    filas["controls"] = [DEL_TITULO, {"texto": {"type": "panel", "size": ["100%", "100%c + 9px"], "bindings": [vista(f"(not ({F} = ''))")], "controls": [
        DEL_TITULO, {"letras": letra(F, BLANCO, 0.9, **en("top_left", 3, 2), size=["100% - 6px", "default"], line_padding=1, text_alignment="left")}]}}, *filas["controls"]]
    volver = {"type": "stack_panel", "orientation": "horizontal", "size": [54, 17], **en("right_middle", -110, 2), "layer": 4, "collection_name": "form_buttons",
        "controls": [{"boton@server_form.calvos_pestana": {"size": ["100%", "100%"], "collection_index": 0}}]}
    return {
        # «franja», si son pocas: una sola fila, en una ventana más baja.
        **{f"calvos_{cual}": marco(cual, ["96%", "96%"], [500, alto], [{"tarjetas": con_scroll("server_form.calvos_lista_de_fichas", ["100%", "100% + 3px"], **en("bottom_left"))}], frase=False, arriba=[{"volver": volver}])
            for cual, alto in (("fichas", 266), ("franja", 178))},
        "calvos_lista_de_fichas": filas,
        # La lista de siempre, en estrecho, con el color y la figura de su tema.
        "calvos_listas": marco("listas", ["94%", "94%"], [320, 250], [{"dentro@server_form.long_form_panel": {}}], frase=False, nombre=(1.0, "100% - 74px")),
        # La misma lista cuando su texto es largo: a la izquierda se lee y a la derecha están los botones, siempre a la vista. En un móvil sobra ancho y falta alto.
        "calvos_partes": marco("partes", ["96%", "96%"], [500, 266], [
            {"lectura": {"type": "panel", "size": ["54% - 6px", "100%"], **en("top_left"), "controls": [{"fondo": imagen("ficha", layer=0)}, {"texto": con_scroll("server_form.calvos_lectura", ["100% - 8px", "100% - 8px"], **en("center"), layer=1)}]}},
            {"botones": con_scroll("server_form.calvos_botones", ["46%", "100%"], **en("top_right"))},
        ], frase=False),
        "calvos_lectura": {"type": "panel", "size": ["100% - 6px", "100%c + 8px"], **en("top_left"), "controls": [
            DEL_TITULO, {"letras": letra(F, CLARO, **en("top_left", 4, 4), size=["100% - 8px", "default"], line_padding=1, text_alignment="left")}]},
        "calvos_botones": {"type": "panel", "size": ["100% - 5px", "100%c"], **en("top_left"), "controls": [{"todos@server_form.long_form_dynamic_buttons_panel": {}}]},
    }


#: En cuántos pasos se llena la barra de una tarjeta: los mismos que MenuPerfil.parte.
BARRA = 20
#: Y la del tiempo de un aviso: los mismos que AvisosBedrock.
TIEMPO = 50
ROJOS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}
#: Los puestos de la ruleta: las casillas, en el orden de juego/MesaRuleta.java; después, las cuatro fichas y los tres botones.
CASILLAS, FICHAS, ORDENES = 44, 4, 3


def ruleta():
    """El tapete, tumbado: en un móvil sobra ancho y falta alto."""
    lado, alto, fuera = 30, 27, 23

    def casilla(n, x, y, ancho, alto, fondo, rotulo):
        return {f"casilla_{n}@server_form.calvos_de_ruleta_{'numero' if n < 37 else 'grupo'}": {"size": [ancho, alto], **en("top_left", x, y), "collection_index": n, "$rotulo": rotulo, "$fondo": UI + fondo, "$encima": UI + fondo + "_encima"}}

    def plantilla(esquina, x, y):
        """Una casilla del tapete. Con una ficha encima (papel «b»), el rótulo se aparta a la esquina; lo que mide el hueco va escrito, porque el juego no admite variables en «offset»."""
        rotulo = {"type": "label", "text": "$rotulo", "color": BLANCO, "shadow": False, "localize": False, "layer": 5, "visible": False}
        con = lambda p: [vista(f"({papel_} = '{p}')")]
        return {"type": "panel", "controls": [
            DEL_BOTON,
            {"boton@common.button": {**tocar("casilla", "casilla", "casilla", size=["100% - 2px", "100% - 2px"]), "controls": [
                {n: {"type": "image", "texture": t, "size": ["100%", "100%"]}} for n, t in (("default", "$fondo"), ("hover", "$encima"), ("pressed", "$encima"))]}},
            {"rotulo": {**rotulo, "bindings": con("a")}},
            {"apartado": {**rotulo, **en(esquina, x, y), "bindings": con("b")}},
            {"ficha": imagen("ruleta_ficha", (18, 18), **en("bottom_right", 0, 0), layer=6, visible=False, bindings=con("b"))},
            {"cuanto": letra(precio_, TINTA, 0.6, **en("bottom_right", 0, -4), layer=8, size=[18, 8], max_size=[18, 8], text_alignment="center")},
        ]}
    tapete = [casilla(0, 0, 0, lado, 3 * alto, "ruleta_verde", "0")]
    for n in range(1, 37):
        c, f = (n - 1) // 3, 2 - (n - 1) % 3
        tapete.append(casilla(n, lado + c * lado, f * alto, lado, alto, "ruleta_rojo" if n in ROJOS else "ruleta_negro", str(n)))
    for k, rotulo in enumerate(("Del 1 al 12", "Del 13 al 24", "Del 25 al 36")):
        tapete.append(casilla(37 + k, lado + 4 * lado * k, 3 * alto, 4 * lado, fuera, "ruleta_verde", rotulo))
    for k, (rotulo, fondo) in enumerate((("Par", "ruleta_verde"), ("Rojo", "ruleta_rojo"), ("Negro", "ruleta_negro"), ("Impar", "ruleta_verde"))):
        tapete.append(casilla(40 + k, lado + 3 * lado * k, 3 * alto + fuera, 3 * lado, fuera, fondo, rotulo))
    ancho = 13 * lado
    fichas = [{f"ficha_{k}": {"type": "panel", "size": [40, 34], "collection_index": CASILLAS + k, "controls": [
        DEL_BOTON,
        {"boton@common.button": tocar("casilla", "casilla_encima", "casilla_pulsada", size=["100% - 3px", "100%"])},
        {"elegida": imagen("casilla_elegida", ("100% - 3px", "100%"), layer=3, bindings=[vista(f"({papel_} = 's')")])},
        {"dibujo": dibujo(26)}]}} for k in range(FICHAS)]
    return {"calvos_de_ruleta_numero": plantilla("top_left", 4, 4), "calvos_de_ruleta_grupo": plantilla("left_middle", 8, 0), "calvos_ruleta": marco("ruleta", [ancho + 24, "96%"], [ancho + 24, 266], [
        DEL_TITULO,
        {"tapete": {"type": "collection_panel", "collection_name": "form_buttons", "size": [ancho, 3 * alto + 2 * fuera], **en("top_middle", 0, 1), "controls": [{"pano": imagen("ruleta_pano", (ancho + 6, 3 * alto + 2 * fuera + 6), layer=0)}, *tapete]}},
        {"abajo": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 34], **en("bottom_middle", 0, 0), "collection_name": "form_buttons", "controls": [
            *fichas, *(x for k in range(ORDENES) for x in ({f"aire_{k}": hueco(4)}, {f"orden_{k}@server_form.calvos_boton": {"collection_index": CASILLAS + FICHAS + k, "size": [58 if k < 2 else "fill", 30]}}))]}},
        {"cuenta": letra(F, BLANCO, 0.9, **en("top_middle", 0, 3 * alto + 2 * fuera + 9), size=["100%", "default"], max_size=["100%", 22], text_alignment="center")},
    ], frase=False)}


# --- Los dibujos --------------------------------------------------------------------------------------------------

def colores(raiz):
    """Los de las cabeceras, tal como están en juego/Titulos.java."""
    titulos = (raiz / "mod/src/main/java/gg/calvos/craft/juego/Titulos.java").read_text()
    menus = (raiz / "mod/src/main/java/gg/calvos/craft/juego/MenuMisiones.java").read_text()
    azul = re.search(r"\bAZUL = 0x([0-9A-F]{6})", menus)[1]
    return sorted({azul, *re.findall(r"-> 0x([0-9A-F]{6})", re.search(r"static int color\(.*?\n\t}", titulos, re.S)[0])})


def dibujos(g, raiz):
    """@param g generar_menus_bedrock, con sus pinceles"""
    blanco, P, FINO = (255, 255, 255), g.P, g.FINO
    mezcla = lambda a, b, k: tuple(round(x + (y - x) * k) for x, y in zip(a, b))
    for c in colores(raiz):
        color = tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))
        noche = mezcla((0x0C, 0x10, 0x20), color, 0.17)
        g.dibujo(f"panel_{c}", 32, 48, lambda d: g.caja(d, (0, 0, 32, 48), 7, blanco), 9, (mezcla(noche, blanco, 0.035), mezcla(noche, (0, 0, 0), 0.25), 1, 9, 39))
        g.dibujo(f"cabecera_{c}", 80, 36, lambda d: g.caja(d, (0, 0, 80, 60), 7, blanco), [7, 9, 7, 2], (mezcla(color, blanco, 0.06), mezcla(color, (0, 0, 0), 0.32), 1, 0, 36))

    # Claros y transparentes: valen sobre el color de cualquier ventana.
    def fondo(nombre, relleno, borde=None, baja=0, radio=5, ancho=24, alto=24, corte=7):
        g.dibujo(nombre, ancho, alto, lambda d: caja_(d, (baja, baja, ancho - baja, alto - baja), radio, relleno, borde), corte)

    def caja_(d, xy, radio, relleno, borde=None, grueso=1.0):
        k = P * FINO
        x0, y0, x1, y1 = (v * k for v in xy)
        d.rounded_rectangle((x0, y0, x1 - 1, y1 - 1), radio * k, relleno if borde is None else borde)
        if borde is not None:
            n = grueso * k
            d.rounded_rectangle((x0 + n, y0 + n, x1 - 1 - n, y1 - 1 - n), max(0, radio - grueso) * k, relleno)
    fondo("casilla", (255, 255, 255, 22), (255, 255, 255, 34), radio=4)
    fondo("casilla_encima", (255, 255, 255, 46), (255, 255, 255, 120), radio=4)
    fondo("casilla_pulsada", (0, 0, 0, 70), (255, 255, 255, 90), radio=4)
    fondo("casilla_elegida", (255, 214, 110, 46), (0xFF, 0xD6, 0x6E, 255), radio=4)
    fondo("casilla_directa", (255, 214, 110, 20), (255, 214, 110, 90), radio=4)
    fondo("casilla_directa_encima", (255, 214, 110, 56), (255, 214, 110, 190), radio=4)
    fondo("casilla_apagada", (0x10, 0x12, 0x20, 150), radio=4)
    # Con nombres que miden siempre lo mismo: los manda el servidor enteros. Ver Aspecto y AvisosBedrock.
    for carpeta in ("b", "m"):
        shutil.rmtree(g.BEDROCK / UI / carpeta, ignore_errors=True)
        (g.BEDROCK / UI / carpeta).mkdir(parents=True)
    for n in range(TIEMPO + 1):
        tira = Image.new("RGBA", (TIEMPO * 2, 1), (0, 0, 0, 0))
        tira.paste((255, 255, 255, 255), (0, 0, n * 2, 1))
        tira.save(g.BEDROCK / f"{UI}b/t{n:02d}.png", optimize=True)
    for ruta in sorted([*(g.BEDROCK / UI).glob("figura-*.png"), *(g.BEDROCK / UI).glob("cara-*.png"), *(g.BEDROCK / "textures/calvoscraft").glob("*.png")]):
        nombre = ruta.stem if ruta.parent.name == "calvos" else f"vecino-{ruta.stem}"
        if "_" in ruta.stem:
            continue
        assert len(nombre) <= NOMBRE, f"{nombre}: no cabe en {NOMBRE} letras"
        shutil.copyfile(ruta, g.BEDROCK / f"{UI}m/{nombre:_<{NOMBRE}}.png")
    for n in range(BARRA + 1):
        g.dibujo(f"b/b{n:02d}", 80, 4, lambda d: (g.caja(d, (0, 0, 80, 4), 2, (0x0B, 0x0D, 0x18)), n and g.caja(d, (0, 0, max(4, 80 * n / BARRA), 4), 2, (0x7F, 0xE0, 0x9A) if n == BARRA else (0xFF, 0xD6, 0x6E))))
    fondo("etiqueta", (8, 10, 20, 190), radio=3.5, alto=11, ancho=16, corte=[4, 4, 4, 4])
    fondo("etiqueta_tuyo", (0x2F, 0x96, 0x58, 255), radio=3.5, alto=11, ancho=16, corte=[4, 4, 4, 4])
    fondo("ficha", (0x10, 0x12, 0x1E, 255), (0x35, 0x3A, 0x52, 255), radio=5)
    fondo("pestana", (0, 0, 0, 80), (255, 255, 255, 52), radio=5)
    fondo("pestana_encima", (255, 255, 255, 40), (255, 255, 255, 130), radio=5)
    fondo("pestana_pulsada", (0, 0, 0, 120), (255, 255, 255, 80), radio=5)

    def con_canto(nombre, arriba, abajo, canto):
        """Un botón con relieve, como los de Java: degradado y un canto oscuro debajo. Pulsado, baja y pierde el canto."""
        for sufijo, claro, baja in (("", 0, 0), ("_encima", 0.16, 0), ("_pulsado", -0.12, 1.5)):
            tono = (lambda c: mezcla(c, blanco, claro)) if claro >= 0 else (lambda c: mezcla(c, (0, 0, 0), -claro))
            ruta = g.BEDROCK / f"{UI}{nombre}{sufijo}.png"
            g.dibujo(nombre + sufijo, 24, 24, lambda d: g.caja(d, (0, baja, 24, 24), 5, tono(canto)))
            base = Image.open(ruta).convert("RGBA")
            g.dibujo(nombre + sufijo, 24, 24, lambda d: g.caja(d, (0, baja, 24, 22 if not baja else 23.2), 5, blanco), 8, (tono(arriba), tono(abajo), 1, 1, 21))
            base.alpha_composite(Image.open(ruta).convert("RGBA"))
            base.save(ruta, optimize=True)
    con_canto("enviar_oro", (0xFF, 0xDF, 0x8A), (0xF0, 0xAC, 0x34), (0x9A, 0x5E, 0x16))
    con_canto("enviar_verde", (0x5C, 0xC8, 0x80), (0x2F, 0x96, 0x58), (0x1A, 0x5E, 0x36))
    con_canto("enviar_gris", (0x5B, 0x63, 0x7A), (0x46, 0x4D, 0x62), (0x2B, 0x30, 0x40))
    con_canto("enviar_rojo", (0xD8, 0x5A, 0x5A), (0xA8, 0x34, 0x38), (0x66, 0x1C, 0x20))
    for nombre, tono, luz in (("rojo", (0xC4, 0x2C, 0x36), 0.22), ("negro", (0x24, 0x25, 0x31), 0.2), ("verde", (0x1C, 0x6B, 0x40), 0.2)):
        fondo(f"ruleta_{nombre}", (*tono, 255), (0xD9, 0xB0, 0x5C, 255), radio=3)
        fondo(f"ruleta_{nombre}_encima", (*mezcla(tono, blanco, luz), 255), (0xFF, 0xE2, 0x9A, 255), radio=3)
    fondo("ruleta_pano", (0x12, 0x4A, 0x2C, 255), (0x0A, 0x2E, 0x1B, 255), radio=5)

    def ficha_(d):
        k = P * FINO
        d.ellipse((0, 0, 18 * k - 1, 18 * k - 1), (0x8A, 0x5A, 0x1C))
        d.ellipse((k, k, 17 * k - 1, 17 * k - 1), (0xFF, 0xF3, 0xD6))
    g.dibujo("ruleta_ficha", 18, 18, ficha_)

    def toldo(d):
        k = P * FINO
        for n in range(30):
            x, c = n * 16, blanco if n % 2 else (255, 255, 255, 70)
            d.rectangle((x * k, 0, (x + 16) * k - 1, 4 * k), c)
            d.pieslice((x * k, -1 * k, (x + 16) * k - 1, 9 * k - 1), 0, 180, c)
    g.dibujo("toldo", 480, 9, toldo)

    def monedero(d):
        g.caja(d, (0, 0, 74, 15), 7, (0xE9, 0xB2, 0x4A))
        g.caja(d, (1, 1, 73, 14), 6.2, (0x12, 0x12, 0x1C))
    g.dibujo("monedero", 74, 15, monedero)
    moneda = Image.open(raiz / "mod/src/main/resources/assets/calvoscraft/textures/item/premio_monedas.png").convert("RGBA")
    ruta = g.BEDROCK / f"{UI}monedero.png"
    im = Image.open(ruta).convert("RGBA")
    chica = moneda.crop(moneda.getbbox())
    chica.thumbnail((13 * P, 13 * P), Image.Resampling.LANCZOS)
    im.alpha_composite(chica, (2 * P, (im.height - chica.height) // 2))
    im.save(ruta, optimize=True)

    # El sitio donde se enseña el artículo: un foco sobre una tarima.
    ancho, alto = 160, 62
    im = Image.new("RGBA", (ancho * P, alto * P), (0, 0, 0, 0))
    luz = Image.new("L", im.size, 0)
    ImageDraw.Draw(luz).polygon([(68 * P, 0), (92 * P, 0), (122 * P, 52 * P), (38 * P, 52 * P)], 70)
    im.paste((255, 255, 255, 255), (0, 0), Image.new("L", im.size, 12))
    im.alpha_composite(Image.merge("RGBA", [*Image.new("RGB", im.size, (255, 236, 190)).split(), luz.filter(ImageFilter.GaussianBlur(3 * P))]))
    d = ImageDraw.Draw(im)
    for baja, c in ((3, (0x7A, 0x47, 0x12, 255)), (0, (0xE8, 0xA9, 0x3E, 255))):
        d.ellipse((44 * P, (45 + baja) * P, 116 * P, (57 + baja) * P), c)
    d.ellipse((47 * P, 46.2 * P, 113 * P, 55.6 * P), (0x5A, 0x36, 0x18, 255))
    mascara = Image.new("L", im.size, 0)
    ImageDraw.Draw(mascara).rounded_rectangle((0, 0, im.width - 1, im.height - 1), 4 * P, 255)
    vacio = Image.new("RGBA", im.size, (0, 0, 0, 0))
    Image.composite(im, vacio, mascara).save(g.BEDROCK / f"{UI}escena.png", optimize=True)

    # Las figuras de las cabeceras: quien atiende en las tiendas y, en lo demás, la misma de Java.
    from puesto import QUIENES
    titulos = raiz / "mod/src/main/resources/assets/calvoscraft/textures/gui/titulo"
    for ruta in sorted(titulos.glob("*.png")):
        if not ruta.stem.startswith("juego_"):
            guardar(Image.open(ruta), g.BEDROCK / f"{UI}figura-{ruta.stem.replace('_', '-')}.png")
    for cual, quien in QUIENES.items():
        guardar(Image.open(raiz / f"herramientas/retrato_{quien}.png"), g.BEDROCK / f"{UI}cara-{cual}.png")
    # Las copas de la barra de la Sala de Fiestas.
    for ruta in sorted((raiz / "mod/src/main/resources/assets/calvoscraft/textures/item/fiesta").glob("copa_*.png")):
        guardar(Image.open(ruta), g.BEDROCK / f"{UI}{ruta.stem.replace('_', '-')}.png")


def guardar(im, ruta, lado=120):
    im = im.convert("RGBA").convert("RGBa").resize((lado, lado), Image.Resampling.LANCZOS).convert("RGBA")
    im.quantize(96, method=Image.Quantize.FASTOCTREE).save(ruta, optimize=True)


def de_color(nombre, todos):
    """El fondo de la ventana, o el de su cabecera: una imagen por color, y se ve la suya. Con una sola que cambie de dibujo, Bedrock no la enseña."""
    return {"type": "panel", "size": ["100%", "100%"], "controls": [DEL_TITULO, *({c.lower(): imagen(f"{nombre}_{c}", visible=False, bindings=[vista(f"({color_} = '{en_letras(c)}')")])} for c in todos)]}


def piezas(todos):
    """@param todos los colores de las ventanas"""
    return {"calvos_fondo": de_color("panel", todos), "calvos_color": de_color("cabecera", todos), **tienda(), **cuadro(), **fichas(), **ruleta()}


def ventanas():
    """Las que se añaden a la lista de siempre en long_form."""
    return [{f"{n}@server_form.calvos_{n}": {}} for n in VENTANAS]


def escribir(lisa):
    """La de escribir (custom_form): el mismo marco que «listas». Sus casillas están una sola vez, y cambia lo de detrás. @param lisa la de siempre, para lo que mandan Geyser u otros mods"""
    sin_cuerpo = {**{k: v for k, v in lisa.items() if k != "max_size"}, "size": ["100%", "100%"], "visible": False, "bindings": [vista(f"(({T} - 'campos:') = {T})")], "controls": [c for c in lisa["controls"] if "cuerpo" not in c]}
    cuerpo = next(c["cuerpo"] for c in lisa["controls"] if "cuerpo" in c)
    return {"type": "panel", "size": ["94%", "94%"], "max_size": [320, 250], "controls": [
        DEL_TITULO, {"lisa": sin_cuerpo}, {"tema": marco("campos", ["100%", "100%"], ["100%", "100%"], [], frase=False, nombre=(1.0, "100% - 74px"))},
        {"cuerpo": {**cuerpo, "size": ["100% - 16px", "100% - 46px"], **en("bottom_middle", 0, -6), "layer": 4}},
    ]}


def ninguna():
    """La lista de siempre: cuando el título no trae ninguna marca. Un «no» delante de varias condiciones no se aplica: se niega cada una."""
    return "(" + " and ".join(f"(({T} - '{n}:') = {T})" for n in VENTANAS) + ")"
