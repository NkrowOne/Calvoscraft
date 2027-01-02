"""Las ventanas de Bedrock: la tienda con su ficha, «Mi perfil» con sus páginas, el tapete de la ruleta, el de las cartas, las tarjetas, la lista y la lista con su texto al lado. Las junta generar_menus_bedrock.py: ejecutar ese.

Un formulario de Bedrock solo trae un título, un texto y botones. juego/Aspecto.java escribe al principio del título cómo hay que enseñarlo, en campos que miden siempre
lo mismo, y aquí se leen con las expresiones del juego:

    tienda:lidgac|       13195f.textures/ui/calvos/m/cara-armeria____________Armería      ventana, color, si lleva monedas, monedas, paisaje, reparto, dibujo y lo que se lee

Visto en un Bedrock real (1.26): lo que parece un número no se escribe ni se puede componer con ello, aunque salga de un texto; por eso el color va en letras y las cifras llevan delante
un relleno que no se ve («§r» y espacios). Restar un texto fijo a algo ya recortado tampoco da nada. Un dato que no llega no cambia lo que depende de él: lo que puede faltar empieza oculto.
Los botones van en puestos fijos: cada pieza de la ventana sabe cuál es el suyo. Los que sobran llegan vacíos y no se enseñan.
En la tienda se elige un artículo sin preguntar al servidor: cada uno es un interruptor, y su ficha, con lo que se puede hacer con él, ya está puesta y se enseña al tocarlo.
"""
import colorsys
import json
import re
import shutil

from PIL import Image, ImageChops, ImageDraw, ImageFilter

import fotos_destinos

UI = "textures/ui/calvos/"
#: Lo que ocupa cada campo del título, con sus dos puntos.
VENTANA, COLOR, HAY_SALDO, SALDO, PAISAJE, REPARTO, FIGURA = 7, 6, 1, 24, 1, 1, 45
MARCA = VENTANA + COLOR + HAY_SALDO + SALDO + PAISAJE + REPARTO + FIGURA
#: Los puestos de los botones: las pestañas, con el de volver el último, y, en la tienda, cinco por artículo (la casilla, su ficha y tres cosas que hacer con él). El primero de ellos es el que sale al abrir.
PESTANAS, SALIDA, ARTICULOS, POR_ARTICULO, COLUMNAS = 8, 7, 48, 5, 4
#: Las tarjetas de las demás listas, que llevan delante el botón de volver.
SUELTAS, SUELTAS_POR_FILA = 50, 5
#: Por dónde se corta la foto cuadrada de cada estancia de «Muebles», de 0 (la izquierda) a 1, para que se vea entero lo que la distingue.
MUEBLE = {"adornos": .66, "almacenaje": .30, "asientos": .47, "bano": .42, "dormitorio": .03, "iluminacion": .47, "jardin": .72, "salon": .25}
VENTANAS = ("tienda", "perfil", "ruleta", "naipes", "fichas", "franja", "listas", "cortas", "partes")
#: Lo que va delante de lo que se lee en un botón: su papel, cómo lleva el precio («|», «.» o «u», ver boton_de_color), si es el que se acaba de tocar («t» o «n») y el precio.
PAPEL, HAY_PRECIO, FOCO, PRECIO = 1, 1, 1, 24
BOTON = PAPEL + HAY_PRECIO + FOCO + PRECIO
#: Lo mismo, en las listas que solo llevan texto: no se ve. Lo escribe Formularios.java.
TOCADO = "§k§r"
#: En «Mi perfil», además: si lleva foto, cuál, el nombre y lo que va a la derecha. Lo que queda es la explicación.
HAY_FOTO, FOTO, NOMBRADA, CUENTA = 1, 33, 40, 16
#: Los paisajes de las cabeceras (herramientas/generar_escenas.py), con la letra con la que los pide juego/Aspecto.java.
PAISAJES = {"a": "amanecer", "b": "barrio", "c": "ciudad", "m": "cumbres", "f": "feria", "n": "noche", "t": "taller", "s": "tesoro"}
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
paisaje_ = primeros(PAISAJE, sin(VENTANA + COLOR + HAY_SALDO + SALDO, T))
reparto_ = primeros(REPARTO, sin(VENTANA + COLOR + HAY_SALDO + SALDO + PAISAJE, T))
titulo_ = sin(MARCA, T)
papel_ = primeros(PAPEL, B)
hay_precio_ = f"({primeros(HAY_PRECIO, sin(PAPEL, B))} = '|')"
precio_ = primeros(PRECIO, sin(PAPEL + HAY_PRECIO + FOCO, B))
#: Si es el que se acaba de tocar. Con letras: Bedrock lee como un número un texto que lo parece. Lo pone Aspecto.conFoco.
es_tocado_, no_es_tocado_ = (f"({primeros(FOCO, sin(PAPEL + HAY_PRECIO, B))} = '{c}')" for c in "tn")
como_ = primeros(HAY_PRECIO, sin(PAPEL, B))
texto_ = sin(BOTON, B)
hay_foto_ = f"({primeros(HAY_FOTO, sin(BOTON, B))} = '|')"
foto_ = primeros(FOTO, sin(BOTON + HAY_FOTO, B))
nombrada_ = primeros(NOMBRADA, sin(BOTON + HAY_FOTO + FOTO, B))
cuenta_ = primeros(CUENTA, sin(BOTON + HAY_FOTO + FOTO + NOMBRADA, B))
detalle_ = sin(BOTON + HAY_FOTO + FOTO + NOMBRADA + CUENTA, B)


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
#: El título otra vez, con otro nombre: para lo que también lleva dentro datos de botones.
LEE_TITULO = {"leido": DEL_TITULO["dato"]}
DEL_BOTON = {"dato": {"type": "panel", "size": [0, 0], "property_bag": {B: ""}, "bindings": [de_la_lista(B)]}}


def dibujo(tam, **mas):
    """La imagen del botón."""
    return {"type": "image", "size": [tam, tam], "keep_ratio": True, "layer": 5, **mas, "bindings": [
        de_la_lista("#form_button_texture", "#texture"), de_la_lista("#form_button_texture_file_system", "#texture_file_system"),
        {"binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible"}]}


def tocar(normal, encima, pulsado, **mas):
    """Lo que se toca: solo el fondo cambia. Lo demás va encima, una vez. Necesita al lado DEL_BOTON. Va con pulsar(), que lo pone dos veces."""
    return {"$pressed_button_name": "button.form_button_click", "size": ["100%", "100%"], "layer": 2, "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
        "default_control": "default", "hover_control": "hover", "pressed_control": "pressed",
        "controls": [{"default": imagen(normal)}, {"hover": imagen(encima)}, {"pressed": imagen(pulsado)}], **mas}


#: Quién se queda el siguiente toque si el ratón no se ha movido o si se juega con un mando: el botón que se acaba de tocar; si ya no está, la pestaña abierta; si no hay, el primer artículo.
EL_TOCADO, LA_PESTANA, EL_PRIMERO = 9, 2, 1


def dos_veces(boton, tocado, suelto, de="dato"):
    """
    Cada toque trae otra ventana, y Bedrock da el siguiente al botón con más preferencia (default_focus_precedence), esté donde esté el ratón: sin esto, al primero de todos.
    La preferencia no se puede cambiar con un dato (#default_focus_precedence no hace nada aquí, visto en un Bedrock real): el botón está dos veces, y del que la tiene se decide si se ve.
    @param suelto lo contrario de «tocado», sin «not»: no es de fiar sobre un campo recortado
    """
    con = lambda b, cuando: {**b, "bindings": [*b["bindings"], vista(cuando, de=de)]}
    return {"boton@common.button": con(boton, suelto)}, {"tocado@common.button": {**con(boton, tocado), "default_focus_precedence": EL_TOCADO, "visible": False}}


def pulsar(normal, encima, pulsado, **mas):
    return dos_veces(tocar(normal, encima, pulsado, **mas), es_tocado_, no_es_tocado_)


def abierta(normal, **mas):
    """La pestaña en la que se está: se queda el foco, pero no manda nada."""
    return {"abierta@common.button": {"$pressed_button_name": "button.calvos_nada", "default_control": "default", "hover_control": "hover", "pressed_control": "pressed", "default_focus_precedence": LA_PESTANA, "layer": 2,
        "controls": [{n: imagen(normal) if normal else {"type": "panel", "size": ["100%", "100%"]}} for n in ("default", "hover", "pressed")], **mas}}


HAY = f"(not (({papel_} = 'z') or ({B} = '')))"


#: En «partes», los dos primeros botones van aparte: «Volver», en la cabecera, y el dibujo de lo que se trata, sobre el texto. Su papel es «~», y llevan precio si los hay.
APARTE = 2
HAY_APARTE = hay_precio_


def si_hay(dentro, cuando=HAY, **mas):
    """Lo de un botón, que no se ve si ese puesto está vacío. Lo que decide está fuera: lo que no se ve puede no estar al día."""
    return {"type": "panel", **mas, "controls": [DEL_BOTON, {"dentro": {"type": "panel", "size": ["100%", "100%"], "visible": False, "bindings": [vista(cuando)], "controls": [DEL_BOTON, *dentro]}}]}


#: Cómo lleva el precio un botón de color, en el sitio de «si lleva precio»: ninguno, al lado de lo que dice, o solo. Una letra para cada caso y una sola igualdad por pieza: con «and» entre dos campos, Bedrock no es de fiar.
SIN_PRECIO, AL_LADO, SOLO_PRECIO, NOMBRE_LARGO = ".", "|", "u", "l"


def boton_de_color(talla=1.0, botones=pulsar):
    """
    Un botón de texto que cambia de color según su papel. Si lleva precio, va aparte: a la derecha, sobre oscuro, con su moneda; si solo lleva precio, en el centro.
    @param botones con qué se hace: los de una ficha que no sale al abrir no necesitan quedarse el foco
    """
    grande = talla == 1
    ancho = 52 if grande else 41
    letras = lambda margen: [{c: letra(texto_, tinta, talla, max_size=[f"100% - {margen}px", 10], bindings=[vista(texto_, "#text"), vista(suyo)])}
                             for c, tinta, suyo in (("claro", BLANCO, f"(not ({papel_} = 'o'))"), ("oscuro", TINTA, f"({papel_} = 'o')"))]
    precio = lambda **donde: [{"capsula": imagen("capsula" if grande else "capsula_menor", (ancho, 15 if grande else 11), **donde, layer=1)},
                              {"cifra": {"type": "panel", "size": [ancho - 12, "100%"], **donde, "layer": 2, "controls": [DEL_BOTON, {"texto": letra(precio_, ORO, 0.95 * talla, layer=1)}]}}]
    return si_hay([
        *({f"fondo_{p}": {"type": "panel", "size": ["100%", "100%"], "bindings": [vista(f"({papel_} = '{p}')")], "controls": [DEL_BOTON, *botones(d, d + "_encima", d + "_pulsado")]}} for p, d in CLASES.items()),
        *({n: {"type": "panel", "size": ["100%", "100%"], "layer": 5, "visible": False, "bindings": [vista(f"({como_} = '{como}')")], "controls": dentro}} for n, como, dentro in (
            ("dice", SIN_PRECIO, [DEL_BOTON, *letras(8)]),
            ("dice_y_cuesta", AL_LADO, [{"al_lado": {"type": "panel", "size": [f"100% - {ancho + 6}px", "100%"], **en("left_middle", 2, 0), "controls": [DEL_BOTON, *letras(3)]}}, *precio(**en("right_middle", -5 if grande else -4, -1))]),
            ("cuesta", SOLO_PRECIO, precio(**en("center", 0, -1))))),
    ])


#: La letra del reparto de una tienda: con su toldo, o sin él, en lo que se enseña como una sin serlo. Las dos escritas: un «not» sobre un campo recortado tampoco es de fiar.
CON_TOLDO, SIN_TOLDO = "t", "s"


def monedero(*donde):
    """Lo que tiene quien mira. Crece con la cifra: con un ancho fijo, un millón se montaba en la moneda."""
    return {"monedero": {**imagen("monedero", ("100%cm + 26px", 15)), "min_size": [52, 15], "layer": 3, **en(*donde), "visible": False, "bindings": [vista(hay_saldo_)], "controls": [
        DEL_TITULO, {"monedas": letra(saldo_, ORO, **en("right_middle", -8, 0))}]}}


def marco(cual, tam, tope, dentro, toldo=False, frase=True, arriba=(), nombre=(1.25, "55%")):
    """El panel del color de la ventana, con su cabecera: figura, nombre, frase, monedas y el aspa. @param toldo si puede llevarlo: lo dice la letra de su reparto"""
    alto, con, sin_ = 36, *(vista(f"({reparto_} = '{r}')") for r in (CON_TOLDO, SIN_TOLDO))
    letras = lambda sufijo, y, yf, *cuando: [{f"nombre{sufijo}": letra(titulo_, BLANCO, nombre[0], **en("top_left", 44, y), max_size=[nombre[1], 13], bindings=[vista(titulo_, "#text"), *cuando])},
        *([{f"frase{sufijo}": letra(F, CLARO, 0.75, **en("top_left", 44, yf), max_size=["100% - 212px" if arriba else "62%", 8], bindings=[vista(F, "#text"), *cuando])}] if frase else [])]
    return {"type": "panel", "size": tam, "max_size": tope, "visible": False, "layer": 1, "bindings": [vista(es_ventana(cual))], "controls": [
        DEL_TITULO,
        {"fondo@server_form.calvos_fondo": {"layer": 0}},
        {"cabecera": {"type": "panel", "size": ["100%", alto], **en("top_middle"), "layer": 2, "controls": [
            DEL_TITULO,
            {"color@server_form.calvos_color": {}},
            {"paisaje": {**paisaje(tope[0]), **({"visible": False, "bindings": [sin_]} if toldo else {})}},
            *([{"toldo": {"type": "panel", "size": ["100% + 10px", 12], **en("top_middle", 0, -3), "layer": 2, "visible": False, "bindings": [con], "controls": [{"rayas@server_form.calvos_toldo": {}}]}}] if toldo else []),
            {"figura": {"type": "image", "size": [30, 30], "keep_ratio": True, "layer": 3, **en("left_middle", 8, 1), "bindings": [vista(figura_, "#texture")]}},
            *([*letras("", 11, 25, con), *letras("_liso", 7, 22, sin_)] if toldo else letras("", 7 if frase else 13, 22)),
            monedero("right_middle", -30, 2),
            {"cerrar@server_form.calvos_cerrar": {}}, *arriba,
        ]}},
        {"cuerpo": {"type": "panel", "size": ["100% - 16px", f"100% - {alto + 12}px"], **en("bottom_middle", 0, -7), "layer": 2, "controls": dentro}},
    ]}


def volver(puesto=0, cual="calvos_volver", **donde):
    """El de la cabecera, que solo está si se viene de otra ventana."""
    return {"volver": {"type": "stack_panel", "orientation": "horizontal", "size": [54, 17], **(donde or en("right_middle", -110, 2)), "layer": 4, "collection_name": "form_buttons",
        "controls": [{f"boton@server_form.{cual}": {"size": ["100%", "100%"], "collection_index": puesto}}]}}


def paisaje(ancho):
    """El de su tema, apoyado en el borde de abajo de la cabecera. Empieza a verse donde acaba el nombre, y nunca se estira. @param ancho lo que mide la ventana, si no es una medida suelta"""
    corto = isinstance(ancho, int) and ancho < 400
    return {"type": "panel", "size": ["100% - 2px", "100% - 1px"], **en("bottom_middle"), "clips_children": True, "layer": 1, "controls": [DEL_TITULO, *(
        {cual: {"type": "image", "texture": f"{UI}e/{cual}{'_c' if corto else ''}", "size": ["808%y" if corto else "1083%y", "100%"], **en("bottom_right"), "visible": False, "bindings": [vista(f"({paisaje_} = '{letra_}')")]}}
        for letra_, cual in PAISAJES.items())]}


def pestanas(cuantas):
    """En fila. La elegida, encendida, no se toca."""
    return {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 19], **en("top_middle"), "collection_name": "form_buttons", "controls": [
        {f"pestana_{k}@server_form.calvos_pestana": {"size": [f"{100 / cuantas:.2f}%", "100%"], "collection_index": k}} for k in range(cuantas)]}


def pestana():
    return si_hay([
        {"otra": {"type": "panel", "size": ["100% - 3px", "100%"], "bindings": [vista(f"(not ({papel_} = 's'))")], "controls": [DEL_BOTON, *pulsar("pestana", "pestana_encima", "pestana_pulsada")]}},
        {"esta": {"type": "panel", "size": ["100% - 3px", "100%"], "bindings": [vista(f"({papel_} = 's')")], "controls": [abierta("pestana_viva")]}},
        {"claro": letra(texto_, BLANCO, 0.9, max_size=["100% - 8px", 9], bindings=[vista(texto_, "#text"), vista(f"(not ({papel_} = 's'))")])},
        {"oro": letra(texto_, ORO, 0.9, max_size=["100% - 8px", 9], bindings=[vista(texto_, "#text"), vista(f"({papel_} = 's')")])},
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
        {f"calvos_art_{k}@server_form.calvos_interruptor": {"$toggle_group_forced_index": k, "size": ["100% - 3px", "100% - 3px"], "layer": 2, **({} if k else {"default_focus_precedence": EL_PRIMERO})}},
        {"lo_demas@server_form.calvos_articulo": {}},
        {"encendido": {"type": "panel", "size": ["100%", "100%"], "layer": 9, "visible": False, "bindings": [elegido(k)], "controls": [
            DEL_BOTON, {"precio": {"type": "panel", "size": ["100%", "100%"], "bindings": [vista(f"({papel_} = 'a')")], "controls": [DEL_BOTON, *etiqueta("a", "etiqueta_viva", TINTA)]}}]}},
    ], size=[f"{100 / COLUMNAS:g}%", "100%"])}}


def elegido(k):
    """Lo que se ve mientras está puesto el interruptor de ese artículo."""
    return {"binding_type": "view", "source_control_name": f"calvos_art_{k}", "source_property_name": "#toggle_state", "target_property_name": "#visible"}


def articulo():
    """Lo que se ve de él encima del interruptor. Los de papel «d», y los de papel «e», con algo debajo del nombre, no tienen ficha: avisan al servidor. Si no lleva nada debajo del nombre, su dibujo es mayor, y los dos van más centrados, salvo con un nombre de cuatro renglones."""
    return {"type": "panel", "size": ["100%", "100%"], "layer": 1, "controls": [
        DEL_BOTON,
        *({f"directo_{de}": {"type": "panel", "size": ["100% - 3px", "100% - 3px"], "bindings": [vista(f"({papel_} = '{de}')")], "layer": 3, "controls": [
            DEL_BOTON, *pulsar("casilla_directa", "casilla_directa_encima", "casilla_directa_encima")]}} for de in "de"),
        *(pieza for cual, suyo, tam, y, alto in (("", f"({como_} = '{AL_LADO}')", 28, 4, 24), ("_solo", f"({como_} = '{SIN_PRECIO}')", 36, 10, 24), ("_largo", f"({como_} = '{NOMBRE_LARGO}')", 28, 6, 32)) for pieza in (
            {f"ver{cual}": {"type": "panel", "size": ["100%", tam], **en("top_middle", 0, y), "bindings": [vista(suyo)], "layer": 4, "controls": [{"dibujo": dibujo(tam)}]}},
            {f"nombre{cual}": letra(texto_, BLANCO, 0.75, **en("top_middle", 0, y + tam + 2), size=["100% - 8px", "default"], max_size=["100% - 8px", alto], text_alignment="center", bindings=[vista(texto_, "#text"), vista(suyo)])})),
        *etiqueta("a", "etiqueta_precio", ORO), *etiqueta("r", "etiqueta_precio", [0.95, 0.60, 0.60]), *etiqueta("t", "etiqueta_tuyo", BLANCO), *etiqueta("x", "etiqueta", SUAVE), *etiqueta("e", "etiqueta", SUAVE),
    ]}


def puesto(k, cual=0):
    return PESTANAS + POR_ARTICULO * (k + 1) + cual


#: Lo que mide de alto la escena de un artículo en su ficha: con tres botones, en dos filas, debajo quedan cuatro renglones.
ESCENA = 62


def piezas_de_ficha():
    return {
        "calvos_ficha_fondo": {"type": "panel", "size": ["100%", "100%"], "controls": [{"fondo": imagen("ficha")}, {"escena": si_hay([{"foco": imagen("escena")}], size=["100% - 10px", ESCENA], **en("top_middle", 0, 5), layer=1)}]},
        "calvos_ficha_dibujo": {"type": "panel", "size": ["100%", ESCENA], **en("top_middle", 0, 5), "layer": 1, "controls": [{"dibujo": dibujo(44, **en("center", 0, -5))}]},
        # La imagen del segundo botón, si la lleva: una foto con su propio fondo (auras.foto_ancha), que tapa el dibujo y llena la escena.
        "calvos_ficha_foto": {"type": "panel", "size": ["100% - 10px", ESCENA], **en("top_middle", 0, 5), "clips_children": True, "layer": 9, "controls": [{"foto": dibujo(ESCENA, size=["267%y", "100%"])}]},
        "calvos_ficha_nombre": {"type": "panel", "size": ["100%", "100%c + 3px"], "controls": [DEL_BOTON, {"texto": letra(texto_, BLANCO, **en("top_left"), size=["100%", "default"], max_size=["100%", 20], text_alignment="left")}]},
        "calvos_ficha_que": {"type": "panel", "size": ["100%", "100%c"], "controls": [
            DEL_BOTON, {"texto": letra(texto_, SUAVE, 0.75, **en("top_left"), size=["100%", "default"], text_alignment="left", line_padding=1)}]},
    }


def ficha(k):
    """Lo que se ve de un artículo al tocarlo. Es opaca y lo tapa todo: debajo está la -1, la que sale al abrir."""
    mia, suelto = ({"layer": 1}, "") if k < 0 else ({"layer": 20, "visible": False, "bindings": [elegido(k)]}, "_de_ficha")
    return {f"ficha_{k}" if k >= 0 else "de_entrada": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["100%", "100%"], **mia, "controls": [
        {"fondo@server_form.calvos_ficha_fondo": {"collection_index": puesto(k)}},
        {"dibujo@server_form.calvos_ficha_dibujo": {"collection_index": puesto(k)}}, {"foto@server_form.calvos_ficha_foto": {"collection_index": puesto(k, 1)}},
        {"letras": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 16px", f"100% - {ESCENA + 9 + 54}px"], **en("top_middle", 0, ESCENA + 9), "collection_name": "form_buttons", "clips_children": True, "layer": 1, "controls": [
            {"nombre@server_form.calvos_ficha_nombre": {"collection_index": puesto(k)}}, {"que@server_form.calvos_ficha_que": {"collection_index": puesto(k, 1)}}]}},
        {f"boton@server_form.calvos_boton{suelto}": {"collection_index": puesto(k, 2), "size": ["100% - 10px", 25], **en("bottom_middle", 0, -5), "layer": 2}},
        # Encima, los otros dos en la misma fila: si solo hay uno, la ocupa entera.
        {"otros": {"type": "stack_panel", "orientation": "horizontal", "size": ["100% - 10px", 19], **en("bottom_middle", 0, -32), "layer": 2, "collection_name": "form_buttons", "controls": [
            {"tercero": {**DEL_BOTON["dato"], "collection_index": puesto(k, 4)}},
            {f"izquierda@server_form.calvos_boton_menor{suelto}": {"collection_index": puesto(k, 3), "size": ["fill", "100%"]}},
            {"derecha": {"type": "stack_panel", "orientation": "horizontal", "size": ["50%", "100%"], "collection_name": "form_buttons", "visible": False, "bindings": [vista(HAY, de="tercero")], "controls": [
                {"aire": hueco(2)}, {f"boton@server_form.calvos_boton_menor{suelto}": {"collection_index": puesto(k, 4), "size": ["fill", "100%"]}}]}},
        ]}},
    ]}}


#: De qué color va un botón según su papel.
CLASES = {"o": "enviar_oro", "v": "enviar_verde", "g": "enviar_gris", "n": "enviar", "r": "enviar_rojo"}


#: En una tienda, el puesto que no usa ninguna pestaña: lo que se lee en el estante cuando no hay nada.
ESTANTE_VACIO = 6


def tienda():
    filas = -(-ARTICULOS // COLUMNAS)
    return {
        "calvos_tienda": marco("tienda", ["96%", "96%"], [464, 266], [
            # Sin pestañas, su fila no se ve ni ocupa sitio: lo demás llega hasta la cabecera.
            {"todo": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%"], "collection_name": "form_buttons", "controls": [
                {"dato": {**DEL_BOTON["dato"], "collection_index": 0}},
                {"fila": {"type": "panel", "size": ["100%", 23], "visible": False, "bindings": [vista(HAY)], "controls": [{"pestanas": pestanas(6)}]}},
                {"resto": {"type": "panel", "size": ["100%", "fill"], "controls": [
                    {"estantes": con_scroll("server_form.calvos_estantes", ["60%", "100%"], **en("bottom_left"))},
                    {"sin_nada": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["60% - 10px", "100%"], **en("bottom_left"), "controls": [
                        {"aviso": si_hay([
                            {"dibujo": dibujo(44, **en("center", 0, -26), alpha=0.55)},
                            {"letras": letra(texto_, CLARO, 0.9, anchor_from="center", anchor_to="top_middle", offset=[0, 4], size=["70%", "default"], text_alignment="center", line_padding=2)},
                        ], size=["100%", "100%"], collection_index=ESTANTE_VACIO)}]}},
                    {"fichas": {"type": "panel", "size": ["40% - 4px", "100%"], **en("bottom_right"), "controls": [ficha(k) for k in range(-1, ARTICULOS)]}},
                ]}},
            ]}},
        ], toldo=True, arriba=[volver(SALIDA)]),
        "calvos_estantes": en_filas(76, filas, lambda f: (puesto(f * COLUMNAS), [casilla(k) for k in range(f * COLUMNAS, (f + 1) * COLUMNAS)])),
        "calvos_articulo": articulo(), "calvos_pestana": pestana(), **piezas_de_ficha(),
        **{f"calvos_boton{cual}{de}": boton_de_color(talla, botones) for cual, talla in (("", 1.0), ("_menor", 0.8)) for de, botones in (("", pulsar), ("_de_ficha", lambda *l: [{"boton@common.button": tocar(*l)}]))},
        "calvos_interruptor@common.toggle": {
            "$toggle_name": "calvos_articulos", "$radio_toggle_group": True, "$toggle_group_default_selected": -1, "$toggle_binding_type": "none", "$toggle_property_bag": {"#toggle_state": False},
            **{f"${a}_control": f"server_form.calvos_{'elegida' if a.startswith('checked') else 'casilla_encima' if a == 'unchecked_hover' else 'casilla'}"
                for a in ("unchecked", "checked", "unchecked_hover", "checked_hover", "unchecked_locked", "checked_locked", "unchecked_locked_hover", "checked_locked_hover")}},
        "calvos_casilla": imagen("casilla"), "calvos_casilla_encima": imagen("casilla_encima"), "calvos_elegida": {"type": "panel", "controls": [{"fondo": imagen("casilla_elegida")}, {"luz": imagen("casilla_luz", layer=1)}]},
    }


def tarjeta():
    """Una cosa con su figura, el nombre, lo que hay dentro y, si se cuenta, cuánto lleva."""
    es = lambda p: vista(f"({papel_} = '{p}')")
    return si_hay([
        *pulsar("casilla", "casilla_encima", "casilla_pulsada", size=["100% - 3px", "100% - 3px"]),
        {"avisa": imagen("casilla_elegida", ("100% - 3px", "100% - 3px"), layer=3, bindings=[es("s")])},
        {"dibujo": dibujo(28, **en("top_middle", 0, 4))},
        {"nombre": letra(texto_, SUAVE, 0.75, **en("top_middle", 0, 34), size=["100% - 7px", "default"], max_size=["100% - 7px", "100% - 38px"], text_alignment="center", line_padding=1)},
        {"barra": {"type": "image", "size": ["100% - 14px", 4], **en("bottom_middle", 0, -5), "layer": 5, "bindings": [vista(precio_, "#texture"), vista(hay_precio_)]}},
        {"apagada": imagen("casilla_apagada", ("100% - 3px", "100% - 3px"), layer=9, bindings=[es("x")])},
    ])


# --- «Mi perfil» --------------------------------------------------------------------------------------------------

#: Las pestañas, con el color de su página en Java (cliente/PerfilPropio.java). El último, el de «Fuera de la ciudad», que se abre desde Ciudad.
SOLAPAS, DE_FUERA = ("2F65AE", "94582C", "367A47", "4D409A", "9E426B", "2B7380"), "367A47"
#: Los puestos: las seis pestañas, la campana, el de volver, el botón de arriba de una página y, desde aquí, lo de cada una.
CAMPANA, ARRIBA, DENTRO = 6, 8, 9
#: Las filas de la lista de fichas, cada una con su rótulo y tres fichas.
FILAS = 14


def perfil():
    """Las mismas páginas que en Java, con el mismo reparto: el servidor dice cuál con una letra (juego/Aspecto.java)."""
    es = lambda p: f"({papel_} = '{p}')"
    hueco_ = ("100% - 3px", "100% - 3px")
    boton = pulsar("casilla", "casilla_encima", "casilla_pulsada", size=list(hueco_))
    avisa = {"avisa": imagen("casilla_elegida", hueco_, layer=3, bindings=[vista(es("s"))])}
    # La exclamación, como en Java: algo espera al jugador ahí o más adelante.
    bolita = {"bolita": {**imagen("globo", (12, 10)), **en("top_right", -4, 4), "layer": 8, "bindings": [vista(es("s"))], "controls": [{"signo": {"type": "label", "text": "!", "color": BLANCO, "font_scale_factor": 0.7, "shadow": False, "layer": 1}}]}}
    apagada = {"apagada": imagen("casilla_apagada", hueco_, layer=9, bindings=[vista(es("x"))])}
    nombre = lambda talla, x, y, ancho, **mas: letra(nombrada_, BLANCO, talla, **{**en("left_middle", x, y), "max_size": [ancho, 10 if talla > .8 else 9], **mas})
    detalle = lambda x, y, ancho, alto=8, **mas: letra(detalle_, SUAVE, 0.75, **{**en("left_middle", x, y), "max_size": [ancho, alto], "line_padding": 1, **mas})
    barra = lambda ancho, **mas: {"type": "image", "size": [ancho, 4], "keep_ratio": False, "layer": 6, "bindings": [vista(precio_, "#texture"), vista(hay_precio_)], **mas}

    def a_un_lado(ancho, x):
        """La foto, a la derecha, fundida por los dos lados."""
        return {"foto": {"type": "image", "size": ["190%y", "100% - 5px"], "max_size": [ancho, "100%"], **en("right_middle", x, 0), "layer": 3, "bindings": [vista(foto_, "#texture"), vista(hay_foto_)]}}

    def con_foto(figura, grande):
        """La foto llena la tarjeta, con su nombre abajo sobre lo oscuro."""
        x = 6 + figura + (5 if grande else 4)
        return si_hay([
            {"recorte": {"type": "panel", "size": ["100% - 5px", "100% - 5px"], "clips_children": True, "layer": 1, "controls": [
                DEL_BOTON, {"foto": {"type": "image", "size": ["320%y", "100%"], **en("center"), "layer": 1, "bindings": [vista(foto_, "#texture")]}},
                {"velo": imagen("velo", ("100%", 40 if grande else 34), **en("bottom_middle"), layer=2, keep_ratio=False)}]}},
            *pulsar("orla", "orla_encima", "orla_pulsada", size=list(hueco_), layer=4), bolita,
            {"dibujo": dibujo(figura, **en("bottom_left", 6, -5))},
            # La explicación sigue debajo si no cabe en una línea, y el nombre sube.
            {"letras": {"type": "stack_panel", "orientation": "vertical", "size": [f"100% - {x + 4}px", "100%c"], **en("bottom_left", x, -5 if grande else -4), "layer": 5, "controls": [
                {"arriba": {"type": "panel", "size": ["100%", 10 if grande else 8], "controls": [DEL_BOTON, {"nombre": nombre(1.0 if grande else 0.8, 0, 0, "100%")}]}},
                {"debajo": {"type": "panel", "size": ["100%", "100%c"], "controls": [DEL_BOTON, {"detalle": {
                    **detalle(0, 0, "100%", 18, size=["100%", "default"], text_alignment="left", **en("top_left"), color=CLARO), "font_scale_factor": 0.75 if grande else 0.68}}]}}]}},
            apagada,
        ])

    solapas = {}
    for k, c in enumerate(SOLAPAS):
        vivas = [c, DE_FUERA] if k == 3 else [c]
        solapas[f"calvos_solapa_{k}"] = si_hay([
            {"otra": {"type": "panel", "size": ["100% - 3px", 17], **en("top_middle", 0, 2), "bindings": [vista(f"(not {es('s')})")], "controls": [DEL_BOTON, *pulsar(f"solapa_{c}", f"solapa_{c}_encima", f"solapa_{c}_pulsada")]}},
            {"esta": {"type": "panel", "size": ["100% - 1px", 21], **en("top_middle", 0, 0), "layer": 2, "bindings": [vista(es("s"))], "controls": [LEE_TITULO, abierta(None, layer=3), *(
                {f"viva_{v.lower()}": imagen(f"viva_{v}", visible=False, bindings=[vista(f"({color_} = '{en_letras(v)}')", de="leido")])} for v in dict.fromkeys(vivas))]}},
            {"claro": letra(texto_, BLANCO, 0.9, max_size=["100% - 8px", 9], **en("center", 0, 0), bindings=[vista(texto_, "#text"), vista(f"(not {es('s')})")])},
            {"oro": letra(texto_, ORO, 0.9, max_size=["100% - 8px", 9], **en("center", 0, 1), bindings=[vista(texto_, "#text"), vista(es("s"))])},
            {"globo": {**imagen("globo", (12, 10)), **en("right_middle", -5, 0), "layer": 7, "bindings": [vista(hay_precio_)], "controls": [DEL_BOTON, {"cuantos": letra(precio_, BLANCO, 0.6, layer=1)}]}},
        ])

    def seccion(x="100%"):
        """El nombre de un grupo, con su raya hasta el borde."""
        return si_hay([{"fila": {"type": "stack_panel", "orientation": "horizontal", "size": ["100% - 2px", "100%"], "controls": [
            {"marca": {"type": "panel", "size": [7, "100%"], "controls": [{"oro": imagen("marca", (2, 8), **en("left_middle", 2, 0))}]}},
            {"texto": {"type": "panel", "size": ["100%c", "100%"], "controls": [DEL_BOTON, {"letras": letra(texto_, CLARO, 0.85, size=["default", "default"])}]}},
            {"aire": hueco(6)},
            {"linea": {"type": "panel", "size": ["fill", "100%"], "controls": [{"raya": imagen("raya", ("100%", 1), keep_ratio=False)}]}},
        ]}}])

    def renglon():
        """Una fila: a la izquierda, lo que es; a la derecha, su botón o lo que lleva."""
        return si_hay([
            *boton, avisa, bolita, a_un_lado("50%", -48), {"dibujo": dibujo(26, **en("left_middle", 6, 0))},
            # Con foto, la explicación no llega hasta ella: si no cabe en una línea, sigue debajo.
            *({f"letras_{k}": {"type": "stack_panel", "orientation": "vertical", "size": [f"100% - {deja}px", "100%c"], **en("left_middle", 38, 0), "layer": 5, "bindings": [vista(f"({hay_foto_} = {k})")], "controls": [
                {"arriba": {"type": "panel", "size": ["100%", 11], "controls": [DEL_BOTON, {"nombre": nombre(0.95, 0, 0, "100%")}]}},
                {"debajo": {"type": "panel", "size": ["100%", "100%c"], "controls": [DEL_BOTON, {"detalle": detalle(0, 0, "100%", 18, size=["100%", "default"], text_alignment="left", **en("top_left"))}]}}]}}
              for k, deja in (("true", 160), ("false", 100))),
            {"pastilla": {**imagen("casilla_encima", ("100%c + 12px", 15)), **en("right_middle", -8, 0), "layer": 5, "bindings": [vista(f"({como_} = 'p')")], "controls": [DEL_BOTON, {"letras": letra(cuenta_, BLANCO, 0.8, layer=2)}]}},
            {"cuenta": letra(cuenta_, ORO, 0.8, **en("right_middle", -10, -5), bindings=[vista(cuenta_, "#text"), vista(hay_precio_)])},
            {"barra": barra(46, **en("right_middle", -9, 5))},
            apagada,
        ])

    def medida():
        """Una ficha con su barra, y debajo, cuánto lleva."""
        return si_hay([
            *boton, avisa, bolita, {"dibujo": dibujo(26, **en("top_left", 7, 7))},
            {"nombre": nombre(0.95, 0, 0, "100% - 44px", **en("top_left", 39, 9))}, {"detalle": detalle(0, 0, "100% - 44px", 18, **en("top_left", 39, 20))},
            {"barra": barra("100% - 18px", **en("bottom_middle", 0, -15))},
            {"cuenta": letra(cuenta_, ORO, 0.8, **en("bottom_left", 9, -6), bindings=[vista(cuenta_, "#text"), vista(hay_precio_)])},
            {"puesto": letra(cuenta_, ORO, 1.25, **en("bottom_right", -10, -8), bindings=[vista(cuenta_, "#text"), vista(f"({como_} = 'c')")])},
            apagada,
        ])

    def ficha_():
        """Corta: figura, nombre y explicación, y a la derecha, si se enciende y se apaga, su interruptor."""
        return si_hay([
            *boton, avisa, bolita, {"dibujo": dibujo(24, **en("left_middle", 6, 0))},
            {"letras": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 42px", "100%c"], **en("left_middle", 36, 0), "layer": 5, "controls": [
                # En una línea o en dos; si lleva interruptor, en una y más pequeña, para que quepa a su lado.
                {"arriba": {"type": "panel", "size": ["100%", "100%cm"], "controls": [
                    DEL_BOTON, {"alto": {"type": "panel", "size": [0, 10]}},
                    {"nombre": nombre(0.95, 0, 0, "100%", size=["100%", "default"], max_size=["100%", 20], text_alignment="left", bindings=[vista(nombrada_, "#text"), vista(f"({como_} = '.')")])},
                    *({f"nombre_{k}": nombre(0.78, 0, 0, "100% - 18px", bindings=[vista(nombrada_, "#text"), vista(f"({como_} = '{k}')")])} for k in ("y", "n"))]}},
                {"debajo": {"type": "panel", "size": ["100%", "100%c"], "controls": [DEL_BOTON, {"detalle": detalle(0, 0, "100%", 18, size=["100%", "default"], text_alignment="left", **en("top_left"))}]}}]}},
            *({f"interruptor_{k}": {**imagen(f"interruptor_{k}", (19, 11)), **en("top_right", -7, 7), "layer": 6, "bindings": [vista(f"({como_} = '{k}')")]}} for k in ("y", "n")),
            apagada,
        ])

    def azulejo(conDetalle):
        """Un cuadrado con su figura y, debajo, el nombre."""
        return si_hay([
            *boton, avisa, bolita,
            {"pila": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 6px", "100%c"], "layer": 5, "controls": [
                {"figura": {"type": "panel", "size": ["100%", 30 if conDetalle else 26], "controls": [{"dibujo": dibujo(28 if conDetalle else 24, **en("top_middle"))}]}},
                {"letras": {"type": "panel", "size": ["100%", "100%c"], "controls": [DEL_BOTON, {"nombre": letra(nombrada_, BLANCO, 0.8, size=["100%", "default"], max_size=["100%", 18], text_alignment="center")}]}},
                *([{"debajo": {"type": "panel", "size": ["100%", "100%c + 1px"], "controls": [DEL_BOTON, {"detalle": letra(detalle_, SUAVE, 0.7, size=["100%", "default"], max_size=["100%", 15], text_alignment="center", **en("bottom_middle"))}]}}] if conDetalle else []),
            ]}},
            apagada,
        ])

    def puerta():
        """Lo que lleva a otra página."""
        return si_hay([
            *boton, bolita, a_un_lado("50%", -20), {"dibujo": dibujo(26, **en("left_middle", 7, 0))}, {"nombre": nombre(1.0, 40, -5, "60%")}, {"detalle": detalle(40, 6, "60%")},
            {"flecha": imagen("flecha", (7, 10), layer=5, **en("right_middle", -9, 0))},
        ])

    def parcela():
        """Una parcela: la tarjeta no se toca, sus botones sí."""
        return si_hay([
            {"fondo": imagen("casilla", hueco_, layer=2)}, {"dibujo": dibujo(30, **en("top_left", 7, 6))},
            {"nombre": nombre(0.95, 0, 0, "100% - 48px", **en("top_left", 43, 11))}, {"detalle": detalle(0, 0, "100% - 48px", 8, **en("top_left", 43, 22))},
        ])

    def orden(de):
        """Uno de sus botones."""
        return si_hay([*pulsar("casilla_encima", "casilla_directa_encima", "casilla_pulsada", size=["100% - 3px", "100%"]), {"letras": letra(de, BLANCO, 0.85, max_size=["100% - 8px", 9])},
            {"apagada": imagen("casilla_apagada", ("100% - 3px", "100%"), layer=9, bindings=[vista(es("x"))])}])

    # --- Las páginas ---
    def banda(puestos, plantilla, alto, ancho=None, de="100%"):
        """Varias seguidas en horizontal."""
        cada = f"{100 / len(puestos):.3f}%" if ancho is None else ancho
        return {"type": "stack_panel", "orientation": "horizontal", "size": [de, alto], "collection_name": "form_buttons", "controls": [
            {f"puesto_{k}@server_form.calvos_{plantilla}": {"size": [cada, "100%"], "collection_index": k}} for k in puestos]}

    titulo = lambda k, alto=12, ancho="100%": {"type": "stack_panel", "orientation": "vertical", "size": [ancho, alto], "collection_name": "form_buttons", "controls": [{f"seccion_{k}@server_form.calvos_seccion": {"size": ["100%", "100%"], "collection_index": k}}]}
    pagina = lambda letras, *que: {"type": "panel", "size": ["100%", "100%"], "visible": False, "bindings": [vista("(" + " or ".join(f"({reparto_} = '{x}')" for x in letras) + ")", de="leido")], "controls": list(que)}
    pila = lambda *que, **mas: {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%"], "controls": [{f"parte_{n}": x} for n, x in enumerate(que)], **mas}
    D = DENTRO

    def diario(azulejos):
        """Lo que se lee, a la izquierda; a la derecha, lo que solo se pulsa."""
        alto = f"{100 / azulejos:.3f}% - {12 / azulejos:g}px"
        return [
            {"izquierda": pila(titulo(D), *({"type": "stack_panel", "orientation": "vertical", "size": ["100%", "25% - 3px"], "collection_name": "form_buttons", "controls": [
                {f"fila_{k}@server_form.calvos_renglon": {"size": ["100%", "100%"], "collection_index": D + 2 + k}}]} for k in range(4)), size=["62%", "100%"], **en("top_left"))},
            {"derecha": pila(titulo(D + 1), *(banda([D + 6 + 2 * f, D + 7 + 2 * f], "azulejo", alto) for f in range(azulejos)), size=["38% - 5px", "100%"], **en("top_right"))},
        ]

    # Cada parcela ocupa dos puestos: ella con su primer botón y, al lado, el segundo.
    parcelas = [{f"parcela_{k}": {"type": "collection_panel", "collection_name": "form_buttons", "size": [f"{100 / 3:.3f}%", "100%"], "controls": [
        {"ficha@server_form.calvos_parcela": {"size": ["100%", "100%"], "collection_index": D + 1 + 2 * k}},
        {"ir@server_form.calvos_orden_propia": {"size": ["50% - 6px", 17], **en("bottom_left", 6, -9), "layer": 4, "collection_index": D + 1 + 2 * k}},
        {"opciones@server_form.calvos_orden_dentro": {"size": ["50% - 6px", 17], **en("bottom_right", -6, -9), "layer": 4, "collection_index": D + 2 + 2 * k}},
    ]}} for k in range(3)]
    casas, objetos = D + 9, D + 12
    hogar = pila(
        titulo(D), {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", "48% - 12px"], "controls": parcelas},
        {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 12], "controls": [{"casas": titulo(D + 7, ancho="42.857%")}, {"objetos": titulo(D + 8, ancho="57.143%")}]},
        banda(range(casas, objetos + 4), "azulejo_grande", "52% - 12px"),
    )

    filas = []
    for f in range(FILAS):
        k = D + 4 * f
        filas += [
            {f"dato_{f}": {**DEL_BOTON["dato"], "collection_index": k}}, {f"rotulo_{f}": {**titulo(k, 14 if f else 17), "visible": False, "bindings": [vista(HAY, de=f"dato_{f}")]}},
            {f"datos_{f}": {**DEL_BOTON["dato"], "collection_index": k + 1}}, {f"fila_{f}": {**banda(range(k + 1, k + 4), "ficha", 40), "visible": False, "bindings": [vista(HAY, de=f"datos_{f}")]}},
        ]

    cabeza = 33
    return {
        **solapas, "calvos_tarjeta": tarjeta(), "calvos_seccion": seccion(), "calvos_renglon": renglon(), "calvos_medida": medida(), "calvos_ficha": ficha_(), "calvos_azulejo": azulejo(False), "calvos_azulejo_grande": azulejo(True),
        "calvos_puerta": puerta(), "calvos_parcela": parcela(), "calvos_orden_propia": orden(cuenta_), "calvos_orden_dentro": orden(cuenta_), "calvos_portada": con_foto(26, True), "calvos_estampa": con_foto(20, False),
        "calvos_campana": si_hay([
            *pulsar("casilla", "casilla_encima", "casilla_pulsada"), {"esta": imagen("casilla_elegida", layer=3, bindings=[vista(es("s"))])}, {"figura": imagen("figura-campana", (15, 15), layer=4)},
            {"globo": {**imagen("globo", (12, 10)), **en("top_right", 4, -3), "layer": 7, "bindings": [vista(hay_precio_)], "controls": [DEL_BOTON, {"cuantos": letra(precio_, BLANCO, 0.6, layer=1)}]}},
        ]),
        "calvos_arriba": si_hay([*pulsar("casilla_encima", "casilla_directa_encima", "casilla_pulsada"), {"letras": letra(texto_, BLANCO, 0.85, max_size=["100% - 8px", 9])}]),
        "calvos_lista_de_perfil": {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 5px", "100%c"], **en("top_left"), "collection_name": "form_buttons", "controls": filas},
        "calvos_perfil": {"type": "panel", "size": ["96%", "96%"], "max_size": [500, 274], "visible": False, "layer": 1, "bindings": [vista(es_ventana("perfil"))], "controls": [
            DEL_TITULO,
            {"fondo@server_form.calvos_fondo": {"layer": 0}},
            {"cabecera": {"type": "panel", "size": ["100%", cabeza + 20], **en("top_middle"), "layer": 1, "controls": [
                DEL_TITULO,
                {"color@server_form.calvos_color": {}},
                {"cielo": {"type": "panel", "size": ["100%", cabeza], **en("top_middle"), "layer": 1, "controls": [{"paisaje": paisaje(500)}]}},
                # Una repisa oscura para las pestañas: así el paisaje no se mezcla con ellas.
                {"repisa": imagen("repisa", ("100% - 2px", 20), **en("bottom_middle"), layer=1, keep_ratio=False)},
                {"marco": {**imagen("retrato", (28, 28)), **en("top_left", 8, 3), "layer": 2, "controls": [{"cara@server_form.calvos_cara": {}}]}},
                {"nombre": letra(titulo_, BLANCO, 1.25, **en("top_left", 43, 5), max_size=["45%", 13])},
                {"rango": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", 8], **en("top_left", 43, 20), "layer": 3, "controls": [
                    {"letras": {"type": "panel", "size": ["100%c + 6px", "100%"], "controls": [DEL_TITULO, {"texto": letra(sin(PRECIO, F), CLARO, 0.75, size=["default", "default"], **en("left_middle"))}]}},
                    {"barra": {"type": "panel", "size": [64, "100%"], "controls": [DEL_TITULO, {"llena": {"type": "image", "size": [64, 4], "layer": 1, "bindings": [vista(primeros(PRECIO, F), "#texture")]}}]}}]}},
                monedero("top_right", -50, 9),
                {"avisos": {"type": "stack_panel", "orientation": "horizontal", "size": [20, 20], **en("top_right", -26, 7), "layer": 4, "collection_name": "form_buttons", "controls": [{"campana@server_form.calvos_campana": {"size": ["100%", "100%"], "collection_index": CAMPANA}}]}},
                volver(SALIDA, **en("top_right", -130, 8)),
                {"cerrar@server_form.calvos_cerrar": {**en("top_right", -2, 6)}},
                {"solapas": {"type": "stack_panel", "orientation": "horizontal", "size": ["100% - 14px", 21], **en("bottom_middle", 0, 1), "layer": 3, "collection_name": "form_buttons", "controls": [
                    {f"solapa_{k}@server_form.calvos_solapa_{k}": {"size": [f"{100 / len(SOLAPAS):.3f}%", "100%"], "collection_index": k}} for k in range(len(SOLAPAS))]}},
            ]}},
            {"cuerpo": {"type": "panel", "size": ["100% - 16px", f"100% - {cabeza + 20 + 12}px"], **en("bottom_middle", 0, -7), "layer": 2, "controls": [
                LEE_TITULO,
                {"ciudad": pagina("c", {"todo": pila(titulo(D), banda(range(D + 1, D + 4), "portada", "43% - 4px"), banda(range(D + 4, D + 8), "estampa", "32% - 4px"), banda(range(D + 8, D + 10), "puerta", "25% - 4px"))})},
                {"fuera": pagina("f", {"todo": pila(titulo(D, 18), banda(range(D + 1, D + 4), "portada", "57% - 9px"), banda(range(D + 4, D + 7), "estampa", "43% - 9px"))})},
                {"progreso": pagina("p", {"todo": pila(*(banda(range(D + 3 * f, D + 3 * f + 3), "medida", "33.333%") for f in range(3)))})},
                {"diario": pagina("d", *diario(3))}, {"diario_largo": pagina("e", *diario(4))},
                {"hogar": pagina("h", {"todo": hogar})},
                {"fichas": pagina("l", {"lista": con_scroll("server_form.calvos_lista_de_perfil", ["100%", "100% + 3px"], **en("bottom_left"))})},
                {"arriba": {"type": "stack_panel", "orientation": "horizontal", "size": [92, 15], **en("top_right", -5, 0), "layer": 8, "collection_name": "form_buttons", "controls": [{"boton@server_form.calvos_arriba": {"size": ["100%", "100%"], "collection_index": ARRIBA}}]}},
            ]}},
        ]},
        # La cara del propio jugador: el juego lo dibuja entero y se recorta.
        "calvos_cara": {"type": "panel", "size": ["100% - 2px", "100% - 2px"], "clips_children": True, "layer": 1, "controls": [
            {"jugador": {"type": "custom", "renderer": "live_player_renderer", "property_bag": {"#look_at_cursor": False}, "size": [50, 70], **en("top_middle", 0, -10), "layer": 2}}]},
    }


def fichas():
    """Cualquier lista en la que cada botón tiene su dibujo: el mismo cuadro, sin pestañas, con el texto del formulario encima y «Volver» en la cabecera."""
    filas = en_filas(86, SUELTAS // SUELTAS_POR_FILA, lambda f: (1 + f * SUELTAS_POR_FILA, [
        {f"tarjeta_{k}@server_form.calvos_tarjeta": {"collection_index": 1 + k, "size": [f"{100 / SUELTAS_POR_FILA:.2f}%", "100%"]}} for k in range(f * SUELTAS_POR_FILA, (f + 1) * SUELTAS_POR_FILA)]))
    filas["controls"] = [DEL_TITULO, {"texto": {"type": "panel", "size": ["100%", "100%c + 9px"], "bindings": [vista(f"(not ({F} = ''))")], "controls": [
        DEL_TITULO, {"letras": letra(F, BLANCO, 0.9, **en("top_left", 3, 2), size=["100% - 6px", "default"], line_padding=1, text_alignment="left")}]}}, *filas["controls"]]
    boton_de_volver = [*pulsar("volver", "volver_encima", "volver_encima"), {"letras": letra(texto_, BLANCO, 0.9, max_size=["100% - 8px", 9])}]
    return {
        # «franja», si son pocas: una sola fila, en una ventana más baja.
        **{f"calvos_{cual}": marco(cual, ["96%", "96%"], [500, alto], [{"tarjetas": con_scroll("server_form.calvos_lista_de_fichas", ["100%", "100% + 3px"], **en("bottom_left"))}], frase=False, arriba=[volver()])
            for cual, alto in (("fichas", 266), ("franja", 178))},
        "calvos_lista_de_fichas": filas,
        # Va sobre el paisaje de la cabecera: por eso es oscuro.
        "calvos_volver": si_hay(boton_de_volver), "calvos_volver_aparte": si_hay(boton_de_volver, HAY_APARTE),
        # La lista de siempre, en estrecho, con el color y la figura de su tema. «cortas», si cabe en menos sitio.
        **{f"calvos_{cual}": marco(cual, ["94%", "94%"], [320, alto], [{"dentro@server_form.long_form_panel": {}}], frase=False, nombre=(1.0, "100% - 74px")) for cual, alto in (("listas", 250), ("cortas", 168))},
        # La misma lista cuando su texto es largo: a la izquierda se lee y a la derecha están los botones, siempre a la vista. En un móvil sobra ancho y falta alto.
        "calvos_partes": marco("partes", ["96%", "96%"], [500, 266], [
            {"lectura": {"type": "panel", "size": ["54% - 6px", "100%"], **en("top_left"), "controls": [{"fondo": imagen("ficha", layer=0)}, {"dentro": {
                "type": "stack_panel", "orientation": "vertical", "size": ["100% - 8px", "100% - 8px"], **en("center"), "layer": 1, "collection_name": "form_buttons", "controls": [
                    {"dato_foto": {**DEL_BOTON["dato"], "collection_index": 1}},
                    {"foto": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["100%", 66], "visible": False, "bindings": [vista(HAY_APARTE, de="dato_foto")], "controls": [
                        {"foco": imagen("escena", (172, 62), **en("top_middle"))}, {"lo_suyo": {"type": "panel", "size": ["100%", 62], **en("top_middle"), "collection_index": 1, "controls": [{"dibujo": dibujo(44, **en("center", 0, -5))}]}}]}},
                    {"texto": con_scroll("server_form.calvos_lectura", ["100%", "fill"])}]}}]}},
            {"botones": con_scroll("server_form.calvos_botones", ["46%", "100%"], **en("top_right"))},
        ], frase=False, arriba=[volver(cual="calvos_volver_aparte")]),
        "calvos_lectura": {"type": "panel", "size": ["100% - 6px", "100%c + 8px"], **en("top_left"), "controls": [
            DEL_TITULO, {"letras": letra(F, CLARO, **en("top_left", 4, 4), size=["100% - 8px", "default"], line_padding=1, text_alignment="left")}]},
        "calvos_botones": {"type": "panel", "size": ["100% - 5px", "100%c"], **en("top_left"), "controls": [{"todos@server_form.long_form_dynamic_buttons_panel": {}}]},
    }


#: En cuántos pasos se llena la barra de una tarjeta: los mismos que MenuPerfil.parte.
BARRA = 20
#: Y la del tiempo de un aviso: los mismos que AvisosBedrock.
TIEMPO = 50
ROJOS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}
#: Los puestos de la ruleta: las casillas, en el orden de juego/Tapete.java; después, las cuatro fichas y los cuatro botones.
CASILLAS, FICHAS, ORDENES = 49, 4, 4


def ruleta():
    """El tapete, tumbado: en un móvil sobra ancho y falta alto."""
    lado, alto, fuera = 28, 27, 22
    #: Lo que lleva la casilla, en la letra que manda Aspecto.casilla: su ficha y las de las líneas de su izquierda, de debajo y de la esquina.
    lleva = lambda *cuales: "(" + " or ".join(f"({papel_} = '{chr(ord('a') + k)}')" for k in range(16) if any(k & q for q in cuales)) + ")"

    def casilla(n, x, y, ancho, alto, fondo, rotulo):
        return {f"casilla_{n}@server_form.calvos_de_ruleta_{'cero' if n == 0 else 'numero' if n < 37 else 'grupo' if n < 46 else 'fila'}": {"size": [ancho, alto], **en("top_left", x, y), "collection_index": n, "$rotulo": rotulo, "$fondo": UI + fondo, "$encima": UI + fondo + "_encima"}}

    def plantilla(esquina, x, y, lineas=False, talla=1.0):
        """Una casilla del tapete. Con una ficha encima (papel «b»), el rótulo se aparta a la esquina; lo que mide el hueco va escrito, porque el juego no admite variables en «offset»."""
        rotulo = {"type": "label", "text": "$rotulo", "color": BLANCO, "font_scale_factor": talla, "shadow": False, "localize": False, "layer": 5, "visible": False}
        propia = lleva(1) if lineas else f"({papel_} = 'b')"
        en_linea = lambda n, cual, x, y: {n: imagen("ruleta_ficha", (13, 13), **en("center", x, y), layer=7, visible=False, bindings=[vista(lleva(cual))])}
        return {"type": "panel", "controls": [
            DEL_BOTON,
            *pulsar("casilla", "casilla", "casilla", size=["100% - 2px", "100% - 2px"], controls=[
                {n: {"type": "image", "texture": t, "size": ["100%", "100%"]}} for n, t in (("default", "$fondo"), ("hover", "$encima"), ("pressed", "$encima"))]),
            {"rotulo": {**rotulo, "bindings": [vista(f"(not {propia})")]}},
            {"apartado": {**rotulo, **en(esquina, x, y), "bindings": [vista(propia)]}},
            {"ficha": imagen("ruleta_ficha", (18, 18), **en("bottom_right", 0, 0), layer=6, visible=False, bindings=[vista(propia)])},
            {"cuanto": letra(precio_, TINTA, 0.6, **en("bottom_right", 0, -4), layer=8, size=[18, 8], max_size=[18, 8], text_alignment="center")},
            *((en_linea("izquierda", 2, -lado // 2, 0), en_linea("debajo", 4, 0, alto // 2), en_linea("esquina", 8, -lado // 2, alto // 2)) if lineas else ()),
        ]}
    tapete = [casilla(0, 0, 0, lado, 3 * alto, "ruleta_verde", "0")]
    for n in range(1, 37):
        c, f = (n - 1) // 3, 2 - (n - 1) % 3
        tapete.append(casilla(n, lado + c * lado, f * alto, lado, alto, "ruleta_rojo" if n in ROJOS else "ruleta_negro", str(n)))
    for k, rotulo in enumerate(("Del 1 al 12", "Del 13 al 24", "Del 25 al 36")):
        tapete.append(casilla(37 + k, lado + 4 * lado * k, 3 * alto, 4 * lado, fuera, "ruleta_verde", rotulo))
    for k, (rotulo, fondo) in enumerate((("Par", "ruleta_verde"), ("Rojo", "ruleta_rojo"), ("Negro", "ruleta_negro"), ("Impar", "ruleta_verde"), ("1 a 18", "ruleta_verde"), ("19 a 36", "ruleta_verde"))):
        tapete.append(casilla(40 + k, lado + 2 * lado * (1, 2, 3, 4, 0, 5)[k], 3 * alto + fuera, 2 * lado, fuera, fondo, rotulo))
    for k in range(3):
        tapete.append(casilla(46 + k, 13 * lado, (2 - k) * alto, lado, alto, "ruleta_verde", "2 a 1"))
    ancho = 14 * lado
    fichas = [{f"ficha_{k}": {"type": "panel", "size": [33, 34], "collection_index": CASILLAS + k, "controls": [
        DEL_BOTON,
        *pulsar("casilla", "casilla_encima", "casilla_pulsada", size=["100% - 3px", "100%"]),
        {"elegida": imagen("casilla_elegida", ("100% - 3px", "100%"), layer=3, bindings=[vista(f"({papel_} = 's')")])},
        {"dibujo": dibujo(26)}]}} for k in range(FICHAS)]
    return {"calvos_de_ruleta_cero": plantilla("top_left", 4, 4), "calvos_de_ruleta_numero": plantilla("top_left", 4, 4, True), "calvos_de_ruleta_grupo": plantilla("left_middle", 5, 0), "calvos_de_ruleta_fila": plantilla("top_left", 3, 3, talla=0.75), "calvos_ruleta": marco("ruleta", [ancho + 24, "96%"], [ancho + 24, 266], [
        DEL_TITULO,
        {"tapete": {"type": "collection_panel", "collection_name": "form_buttons", "size": [ancho, 3 * alto + 2 * fuera], **en("top_middle", 0, 1), "controls": [{"pano": imagen("ruleta_pano", (ancho + 6, 3 * alto + 2 * fuera + 6), layer=0)}, *tapete]}},
        {"abajo": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 34], **en("bottom_middle", 0, 0), "collection_name": "form_buttons", "controls": [
            *fichas, *(x for k in range(ORDENES) for x in ({f"aire_{k}": hueco(4)}, {f"orden_{k}@server_form.calvos_boton": {"collection_index": CASILLAS + FICHAS + k, "size": [50 if k < 3 else "fill", 30]}}))]}},
        {"cuenta": letra(F, BLANCO, 0.9, **en("top_middle", 0, 3 * alto + 2 * fuera + 9), size=["100%", "default"], max_size=["100%", 40], text_alignment="center")},
    ], frase=False)}


#: Los puestos de la Veintiuna: el nombre y la suma de cada mano, las cartas de una y de otra, las reglas, las cuatro fichas y los tres botones. Los mismos que en Aspecto.naipes.
CARTAS, REGLAS = 8, 18
NAIPE, PASO = (46, 65), 32


def naipes():
    """La mesa de cartas: a la izquierda, el tapete con las dos manos; a la derecha, cómo va la apuesta y lo que se puede hacer."""
    es = lambda p: vista(f"({papel_} = '{p}')")

    def mano(quien, primera):
        cartas = []
        for k in range(CARTAS):
            cartas += [{f"dato_{k}": {**DEL_BOTON["dato"], "collection_index": primera + k}},
                       {f"carta_{k}@server_form.calvos_naipe": {"collection_index": primera + k, "size": [PASO, "100%"], "layer": 2 + 2 * k, "visible": False, "bindings": [vista(HAY, de=f"dato_{k}")]}}]
        return {"type": "collection_panel", "collection_name": "form_buttons", "size": ["100% - 14px", "50% - 4px"], "controls": [
            {"quien@server_form.calvos_mano": {"collection_index": quien, "size": ["100%", "100%"]}},
            {"cartas": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", NAIPE[1]], **en("bottom_middle", (PASO - NAIPE[0]) // 2, -4), "collection_name": "form_buttons", "controls": cartas}}]}
    cuantas = [{f"ficha_{k}@server_form.calvos_de_apostar": {"size": ["25%", "100%"], "collection_index": REGLAS + 1 + k}} for k in range(FICHAS)]
    return {
        "calvos_naipe": {"type": "panel", "controls": [{"naipe": {**dibujo(NAIPE[0]), "size": list(NAIPE), **en("left_middle"), "layer": 1}}]},
        "calvos_mano": si_hay([
            {"nombre": letra(texto_, ORO, 0.9, **en("top_left", 2, 3), max_size=["100% - 40px", 10])},
            {"suma": {"type": "panel", "size": [26, 16], **en("top_right", 0, 1), "visible": False, "bindings": [vista(hay_precio_)], "controls": [
                DEL_BOTON, *({f"fondo_{p}": imagen(f"suma_{p}", layer=1, bindings=[es(p)])} for p in "asx"),
                {"clara": letra(precio_, BLANCO, **en("center"), bindings=[vista(precio_, "#text"), vista(f"(not ({papel_} = 's'))")])},
                {"oscura": letra(precio_, TINTA, **en("center"), bindings=[vista(precio_, "#text"), vista(f"({papel_} = 's')")])}]}},
        ]),
        "calvos_de_apostar": si_hay([
            *pulsar("casilla", "casilla_encima", "casilla_pulsada", size=["100% - 3px", "100%"]),
            {"elegida": imagen("casilla_elegida", ("100% - 3px", "100%"), layer=3, bindings=[es("s")])},
            {"dibujo": dibujo(26)}]),
        "calvos_naipes": marco("naipes", ["96%", "96%"], [500, 266], [
            DEL_TITULO,
            {"mesa": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["62%", "100%"], **en("bottom_left"), "controls": [
                {"pano": imagen("ruleta_pano", layer=0)},
                {"suya": {**mano(0, 2), **en("top_middle", 0, 3), "layer": 2}}, {"mia": {**mano(1, 2 + CARTAS), **en("bottom_middle", 0, -3), "layer": 2}},
                {"raya": si_hay([{"raya": imagen("raya", layer=1, keep_ratio=False)}], size=["100% - 20px", 1], **en("center"), collection_index=1, layer=1)},
                {"reglas": si_hay([{"letras": letra(texto_, CLARO, 0.9, **en("center"), size=["100%", "default"], text_alignment="center", line_padding=3)}], size=["100% - 24px", "100%"], collection_index=REGLAS, layer=3)}]}},
            {"lado": {"type": "collection_panel", "collection_name": "form_buttons", "size": ["38% - 6px", "100%"], **en("bottom_right"), "controls": [
                {"cuenta": {"type": "panel", "size": ["100%", "100% - 84px"], **en("top_middle"), "clips_children": True, "controls": [{"fondo": imagen("ficha")}, DEL_TITULO, {"letras": letra(F, CLARO, 0.9, **en("top_left", 7, 6), size=["100% - 14px", "default"], text_alignment="left", line_padding=2)}]}},
                {"fichas": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 36], **en("bottom_middle", 0, -35), "collection_name": "form_buttons", "controls": cuantas}},
                *({f"orden_{k}@server_form.calvos_boton": {"collection_index": REGLAS + 1 + FICHAS + k, "size": ["100% - 2px", alto], **en("bottom_middle", 0, -sube)}} for k, (alto, sube) in enumerate(((30, 0), (22, 32), (22, 56)))),
            ]}},
        ], frase=False),
    }


# --- Los dibujos --------------------------------------------------------------------------------------------------

def colores(raiz):
    """Los de las cabeceras, tal como están en juego/Titulos.java."""
    titulos = (raiz / "mod/src/main/java/gg/calvos/craft/juego/Titulos.java").read_text()
    menus = (raiz / "mod/src/main/java/gg/calvos/craft/juego/MenuMisiones.java").read_text()
    azul = re.search(r"\bAZUL = 0x([0-9A-F]{6})", menus)[1]
    return sorted({azul, *re.findall(r"-> 0x([0-9A-F]{6})", re.search(r"static int color\(.*?\n\t}", titulos, re.S)[0])})


def de_tiendas(raiz):
    """Los de las que tienen quien atienda, que son las que llevan toldo."""
    from puesto import QUIENES
    titulos = (raiz / "mod/src/main/java/gg/calvos/craft/juego/Titulos.java").read_text()
    casos = re.findall(r"case ([^\n]+?) -> 0x([0-9A-F]{6})", re.search(r"static int color\(.*?\n\t}", titulos, re.S)[0])
    suyos = {c for cuales, c in casos for q in re.findall(r'"(\w+)"', cuales) if q in QUIENES}
    return sorted(suyos)


def mezcla(a, b, k):
    return tuple(round(x + (y - x) * k) for x, y in zip(a, b))


def del_tono(c):
    """Los colores de una ventana a partir del de su cabecera, como en cliente/Tinte.java: todo el panel va de ese tono, un poco hacia el azul marino."""
    tono_, viveza, _ = colorsys.rgb_to_hsv(*(int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)))
    viva = min(1, viveza / .55)
    de = lambda vivo, claro: tuple(round(x * 255) for x in colorsys.hsv_to_rgb(tono_, vivo * viva, claro))
    noche = lambda a, k: mezcla(a, (0x14, 0x1F, 0x40), k)
    return {"panel": noche(de(.62, .225), .30), "panel2": noche(de(.66, .15), .40), "filo": de(.44, .82), "boton": de(.60, .60), "boton2": de(.66, .44), "carta": noche(de(.55, .32), .22)}


def dibujos(g, raiz):
    """@param g generar_menus_bedrock, con sus pinceles"""
    blanco, P, FINO = (255, 255, 255), g.P, g.FINO
    texturas = raiz / "mod/src/main/resources/assets/calvoscraft/textures"
    for c in colores(raiz):
        color, t = tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)), del_tono(c)
        g.dibujo(f"panel_{c}", 32, 48, lambda d: g.caja(d, (1, 1, 31, 47), 6, blanco), 9, (t["panel"], t["panel2"], 1, 9, 39))
        con_filo = Image.open(g.BEDROCK / f"{UI}panel_{c}.png").convert("RGBA")
        g.dibujo(f"panel_{c}", 32, 48, lambda d: g.caja(d, (0, 0, 32, 48), 7, (*mezcla(t["filo"], t["panel"], .35), 255)), 9)
        debajo = Image.open(g.BEDROCK / f"{UI}panel_{c}.png").convert("RGBA")
        debajo.alpha_composite(con_filo)
        debajo.save(g.BEDROCK / f"{UI}panel_{c}.png", optimize=True)
        g.dibujo(f"cabecera_{c}", 80, 36, lambda d: g.caja(d, (1, 1, 79, 60), 6, blanco), [7, 9, 7, 2], (mezcla(color, blanco, 0.08), mezcla(color, (0, 0, 0), 0.30), 1, 0, 36))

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
    fondo("volver", (8, 14, 34, 200), (255, 255, 255, 120), radio=4)
    fondo("volver_encima", (38, 52, 92, 235), (255, 255, 255, 220), radio=4)
    fondo("casilla_elegida", (255, 255, 255, 44), (255, 255, 255, 92), radio=4)
    fondo("casilla_directa", (255, 255, 255, 34), (255, 255, 255, 72), radio=4)
    fondo("casilla_directa_encima", (255, 255, 255, 78), (255, 255, 255, 180), radio=4)
    fondo("casilla_apagada", (0x10, 0x12, 0x20, 150), radio=4)
    # Con nombres que miden siempre lo mismo: los manda el servidor enteros. Ver Aspecto y AvisosBedrock.
    for carpeta in ("b", "m"):
        shutil.rmtree(g.BEDROCK / UI / carpeta, ignore_errors=True)
        (g.BEDROCK / UI / carpeta).mkdir(parents=True)
    for n in range(TIEMPO + 1):
        tira = Image.new("RGBA", (TIEMPO * 2, 1), (0, 0, 0, 0))
        tira.paste((255, 255, 255, 255), (0, 0, n * 2, 1))
        tira.save(g.BEDROCK / f"{UI}b/t{n:02d}.png", optimize=True)
    for n in range(BARRA + 1):
        g.dibujo(f"b/b{n:02d}", 80, 4, lambda d: (g.caja(d, (0, 0, 80, 4), 2, (0x0B, 0x0D, 0x18)), n and g.caja(d, (0, 0, max(4, 80 * n / BARRA), 4), 2, (0x7F, 0xE0, 0x9A) if n == BARRA else (0xFF, 0xD6, 0x6E))))
    fondo("etiqueta", (8, 10, 20, 190), radio=3.5, alto=11, ancho=16, corte=[4, 4, 4, 4])
    fondo("etiqueta_tuyo", (0x2F, 0x96, 0x58, 255), radio=3.5, alto=11, ancho=16, corte=[4, 4, 4, 4])
    fondo("etiqueta_precio", (8, 10, 20, 190), radio=3.5, alto=11, ancho=24, corte=[14, 4, 4, 4])
    fondo("etiqueta_viva", (0xFF, 0xF6, 0xE0, 255), radio=3.5, alto=11, ancho=24, corte=[14, 4, 4, 4])
    # Las de los botones: más oscuras, para que la moneda luzca también sobre el dorado.
    fondo("capsula", (0x24, 0x0A, 0x14, 205), radio=5, alto=15, ancho=30, corte=[17, 6, 6, 6])
    fondo("capsula_menor", (0x24, 0x0A, 0x14, 205), radio=4, alto=11, ancho=24, corte=[13, 4, 5, 4])
    moneda = Image.open(raiz / "mod/src/main/resources/assets/calvoscraft/textures/item/premio_monedas.png").convert("RGBA")
    moneda = moneda.crop(moneda.getbbox())
    for nombre, lado, x in (("etiqueta_precio", 8, 3.5), ("etiqueta_viva", 8, 3.5), ("capsula", 10, 4), ("capsula_menor", 8, 3)):
        ruta = g.BEDROCK / f"{UI}{nombre}.png"
        im, chica = Image.open(ruta).convert("RGBA"), moneda.copy()
        chica.thumbnail((lado * P, lado * P), Image.Resampling.LANCZOS)
        im.alpha_composite(chica, (round(x * P), (im.height - chica.height) // 2))
        im.save(ruta, optimize=True)
    fondo("ficha", (0x10, 0x12, 0x1E, 255), (0x35, 0x3A, 0x52, 255), radio=5)
    fondo("pestana", (0, 0, 0, 80), (255, 255, 255, 52), radio=5)
    fondo("pestana_encima", (255, 255, 255, 40), (255, 255, 255, 130), radio=5)
    fondo("pestana_pulsada", (0, 0, 0, 120), (255, 255, 255, 80), radio=5)

    def viva_(d):
        caja_(d, (0, 0, 24, 19), 5, (255, 255, 255, 58), (255, 255, 255, 150))
        g.caja(d, (6, 15.4, 18, 16.8), 0.7, (0xFF, 0xD6, 0x6E))
    g.dibujo("pestana_viva", 24, 19, viva_, [7, 6, 7, 6])

    # Las pestañas de «Mi perfil», cada una con el color de su página, y la abierta, que es parte del panel.
    for c in dict.fromkeys((*SOLAPAS, DE_FUERA)):
        t = del_tono(c)
        for sufijo, luz in (("", 0), ("_encima", .16), ("_pulsada", -.2)):
            pasa = lambda x: mezcla(x, blanco if luz > 0 else (0, 0, 0), abs(luz))
            g.dibujo(f"solapa_{c}{sufijo}", 24, 17, lambda d: g.caja(d, (1, 1, 23, 16), 4, blanco), [6, 6, 6, 6], (pasa(t["boton"]), pasa(t["boton2"]), 1, 1, 16))
            dentro = Image.open(g.BEDROCK / f"{UI}solapa_{c}{sufijo}.png").convert("RGBA")
            g.dibujo(f"solapa_{c}{sufijo}", 24, 17, lambda d: g.caja(d, (0, 0, 24, 17), 5, pasa(mezcla(t["boton"], t["filo"], .45))), [6, 6, 6, 6])
            fuera = Image.open(g.BEDROCK / f"{UI}solapa_{c}{sufijo}.png").convert("RGBA")
            fuera.alpha_composite(dentro)
            fuera.save(g.BEDROCK / f"{UI}solapa_{c}{sufijo}.png", optimize=True)

        def viva(d, t=t):
            g.caja(d, (0, 0, 24, 30), 5, mezcla(t["filo"], t["panel"], .35))
            g.caja(d, (1, 1, 23, 30), 4, t["panel"])
            g.caja(d, (5, 1, 19, 3), 1, (0xFF, 0xD6, 0x6E))
        g.dibujo(f"viva_{c}", 24, 21, viva, [7, 6, 7, 4])
    g.dibujo("globo", 12, 10, lambda d: g.caja(d, (0, 0, 12, 10), 5, (0xF0, 0x50, 0x4C)), [5, 4, 5, 4])
    g.dibujo("marca", 2, 8, lambda d: g.caja(d, (0, 0, 2, 8), 1, (0xFF, 0xD6, 0x6E)))
    g.dibujo("raya", 4, 1, lambda d: g.caja(d, (0, 0, 4, 1), 0, (255, 255, 255, 46)))
    g.dibujo("repisa", 4, 4, lambda d: g.caja(d, (0, 0, 4, 4), 0, (0, 0, 0, 102)))
    fondo("retrato", (8, 14, 30, 150), (255, 255, 255, 110), radio=5)
    for cual, color in (("y", (0x58, 0xC8, 0x7C)), ("n", (0x10, 0x14, 0x22))):
        def interruptor(d, cual=cual, color=color):
            g.caja(d, (0, 0, 19, 11), 5.5, (0, 0, 0, 110))
            g.caja(d, (.5, .5, 18.5, 10.5), 5, color)
            x = 9.5 if cual == "y" else 1.5
            g.caja(d, (x, 1.5, x + 8, 9.5), 4, blanco if cual == "y" else (0xB4, 0xBC, 0xD0))
        g.dibujo(f"interruptor_{cual}", 19, 11, interruptor)
    for sufijo, borde in (("", (255, 255, 255, 96)), ("_encima", (255, 255, 255, 235)), ("_pulsada", (255, 255, 255, 170))):
        # Solo el borde: dentro está la foto.
        g.dibujo(f"orla{sufijo}", 24, 24, lambda d: caja_(d, (0, 0, 24, 24), 3, (0, 0, 0, 0), borde, 1.2), 6)
    velo = Image.new("RGBA", (4, 64))
    for y in range(64):
        velo.paste((0x0B, 0x0E, 0x24, round(236 * min(1, y / 46))), (0, y, 4, y + 1))
    velo.save(g.BEDROCK / f"{UI}velo.png", optimize=True)

    # Los paisajes de las cabeceras y las fotos de las tarjetas, los mismos de Java.
    for carpeta in ("e", "f", "l"):
        shutil.rmtree(g.BEDROCK / UI / carpeta, ignore_errors=True)
        (g.BEDROCK / UI / carpeta).mkdir(parents=True)
    for cual in PAISAJES.values():
        for corto in ("", "_c"):
            shutil.copyfile(texturas / f"gui/escena/{cual}{corto}.png", g.BEDROCK / f"{UI}e/{cual}{corto}.png")
    SOLO_JAVA = ("op_", "end", "nether")  # De las Opciones y de la ventana de amigos de Java: aquí no las pide nadie.
    for ruta in sorted((texturas / "gui/foto").glob("*.png")):
        # Las que no caben en su campo no las pide nadie: Aspecto.java las cambia por otra o va sin foto.
        largo = FOTO - len(f"{UI}f/")
        if ruta.stem.startswith(("mueble_", "juego_", *SOLO_JAVA)) or len(ruta.stem) > largo:
            continue
        nombre, foto = ruta.stem, Image.open(ruta).convert("RGB")
        foto.quantize(160, method=Image.Quantize.MEDIANCUT).save(g.BEDROCK / f"{UI}f/{nombre:_<{largo}}.png", optimize=True)
        # A un lado del texto: el centro, fundido por la izquierda y por la derecha.
        ancho = round(foto.height * 1.9)
        medio = foto.crop(((foto.width - ancho) // 2, 0, (foto.width + ancho) // 2, foto.height)).convert("RGBA")
        tira = Image.new("L", (ancho, 1))
        for x in range(ancho):
            k = min(1, x / (ancho * .45), (ancho - 1 - x) / (ancho * .22))
            tira.putpixel((x, 0), round(225 * k * k * (3 - 2 * k)))
        medio.putalpha(tira.resize(medio.size))
        medio.quantize(200, method=Image.Quantize.FASTOCTREE).save(g.BEDROCK / f"{UI}l/{nombre:_<{largo}}.png", optimize=True)
    # Las estancias de «Muebles» (MenuMuebles.foto): una ancha, para la ficha, y otra cuadrada, para el estante, como los destinos de los postes.
    shutil.rmtree(g.BEDROCK / UI / "mueble", ignore_errors=True)
    (g.BEDROCK / UI / "mueble").mkdir(parents=True)
    for cual, sale in [("cama", "casa"), *((r.stem, r.stem.removeprefix("mueble_")) for r in sorted((texturas / "gui/foto").glob("mueble_*.png")))]:
        foto = Image.open(texturas / f"gui/foto/{cual}.png").convert("RGB")
        ancho = round(foto.height * fotos_destinos.ANCHA[0] / fotos_destinos.ANCHA[1])
        ancha = foto.crop(((foto.width - ancho) // 2, 0, (foto.width + ancho) // 2, foto.height)).resize(fotos_destinos.ANCHA, Image.LANCZOS)
        ancha.quantize(192, dither=Image.Dither.FLOYDSTEINBERG).save(g.BEDROCK / f"{UI}mueble/{sale}.png", optimize=True)
        x = MUEBLE.get(sale, .5) * (foto.width - foto.height)
        cuadrada = foto.crop((round(x), 0, round(x) + foto.height, foto.height)).resize((fotos_destinos.CUADRADA,) * 2, Image.LANCZOS)
        fotos_destinos.redonda(cuadrada, fotos_destinos.ESQUINA).save(g.BEDROCK / f"{UI}mueble/{sale}_m.png", optimize=True)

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
    for papel, tono in (("a", (8, 14, 20, 210)), ("s", (0xFF, 0xD6, 0x6E, 255)), ("x", (0xC4, 0x3A, 0x3E, 255))):
        fondo(f"suma_{papel}", tono, (0xD9, 0xB0, 0x5C, 255), radio=6)
    # La baraja de la Veintiuna, la misma que en Java. La 52 es una carta boca abajo.
    from generar_menu_mesas import carta
    shutil.rmtree(g.BEDROCK / UI / "n", ignore_errors=True)
    (g.BEDROCK / UI / "n").mkdir(parents=True)
    for k in range(53):
        carta(k).convert("RGBA").quantize(128, method=Image.Quantize.FASTOCTREE).save(g.BEDROCK / f"{UI}n/c{k:02d}.png", optimize=True)

    def ficha_(d):
        k = P * FINO
        d.ellipse((0, 0, 18 * k - 1, 18 * k - 1), (0x8A, 0x5A, 0x1C))
        d.ellipse((k, k, 17 * k - 1, 17 * k - 1), (0xFF, 0xF3, 0xD6))
    g.dibujo("ruleta_ficha", 18, 18, ficha_)

    def toldo(d, color):
        """Las rayas, con su borde redondo y la barra de la que cuelgan."""
        k, tela = P * FINO, mezcla(color, blanco, .30)
        for n in range(29):
            x, c = n * 16 + 5, (0xF6, 0xF4, 0xEC) if n % 2 else tela
            d.rectangle((x * k, 2 * k, (x + 16) * k - 1, 6 * k), c)
            d.pieslice((x * k, 1 * k, (x + 16) * k - 1, 11.4 * k - 1), 0, 180, c)
            d.rectangle((x * k, 2 * k, (x + 16) * k - 1, 3.6 * k), mezcla(c, (0, 0, 0), .14))
        d.rounded_rectangle((0, 0, 474 * k - 1, 2.6 * k), 1.3 * k, mezcla(color, (0, 0, 0), .28))
        d.rounded_rectangle((.6 * k, .4 * k, 473.4 * k - 1, 1.3 * k), .5 * k, mezcla(color, blanco, .18))
    for c in de_tiendas(raiz):
        g.dibujo(f"toldo_{c}", 474, 12, lambda d: toldo(d, tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))))

    def monedero(d):
        g.caja(d, (0, 0, 74, 15), 7, (0xE9, 0xB2, 0x4A))
        g.caja(d, (1, 1, 73, 14), 6.2, (0x12, 0x12, 0x1C))
    g.dibujo("monedero", 74, 15, monedero, corte=[16, 7, 8, 7])
    ruta = g.BEDROCK / f"{UI}monedero.png"
    im = Image.open(ruta).convert("RGBA")
    chica = moneda.copy()
    chica.thumbnail((13 * P, 13 * P), Image.Resampling.LANCZOS)
    im.alpha_composite(chica, (2 * P, (im.height - chica.height) // 2))
    im.save(ruta, optimize=True)

    def foco(tam, arriba, abajo, suelo, fuerza, calida=(255, 244, 218)):
        """Un haz que cae desde arriba y se abre hasta el suelo, donde deja un charco de luz."""
        ancho, alto = tam
        luz = Image.new("L", (ancho * P, alto * P), 0)
        d, medio = ImageDraw.Draw(luz), ancho / 2
        d.polygon([((medio + x) * P, y * P) for x, y in ((-arriba / 2, -4), (arriba / 2, -4), (abajo / 2, suelo), (-abajo / 2, suelo))], fuerza)
        luz = luz.filter(ImageFilter.GaussianBlur(3 * P))
        tira = Image.new("L", (1, luz.height))
        for y in range(luz.height):
            tira.putpixel((0, y), round(255 - 120 * min(1, y / (suelo * P))))
        luz = ImageChops.multiply(luz, tira.resize(luz.size))
        charco = Image.new("L", luz.size, 0)
        ImageDraw.Draw(charco).ellipse([v * P for v in (medio - abajo * .46, suelo - 5, medio + abajo * .46, suelo + 5)], min(255, round(fuerza * 1.1)))
        luz = ImageChops.lighter(luz, charco.filter(ImageFilter.GaussianBlur(2.5 * P)))
        return Image.merge("RGBA", [*Image.new("RGB", luz.size, calida).split(), luz])

    def redonda(im, radio):
        mascara = Image.new("L", im.size, 0)
        ImageDraw.Draw(mascara).rounded_rectangle((0, 0, im.width - 1, im.height - 1), radio * P, 255)
        return Image.composite(im, Image.new("RGBA", im.size, (0, 0, 0, 0)), mascara)

    # La casilla elegida, sin marco: la ilumina un foco, como en Java.
    redonda(foco((66, 73), 20, 50, 29, 190), 4).save(g.BEDROCK / f"{UI}casilla_luz.png", optimize=True)

    # El sitio donde se enseña el artículo: de noche, con la ciudad al fondo, sobre la misma tarima que en Java.
    ancho, alto = 165, 62
    im = Image.new("RGBA", (ancho * P, alto * P))
    d = ImageDraw.Draw(im)
    for y in range(im.height):
        d.line((0, y, im.width, y), (*mezcla((0x1E, 0x2A, 0x52), (0x12, 0x18, 0x34), y / im.height), 255))
    escenas = texturas / "gui/escena"
    lejos = Image.open(escenas / "ciudad_c.png").convert("RGBA")
    lejos = lejos.resize((round(lejos.width * 30 * P / lejos.height), 30 * P), Image.Resampling.LANCZOS)
    im.alpha_composite(lejos.crop((lejos.width - im.width, 0, lejos.width, lejos.height)), (0, 21 * P))
    d.rectangle((0, 51 * P, im.width, im.height), (0x0D, 0x12, 0x28, 255))
    im.alpha_composite(foco((ancho, alto), 30, 92, 51, 105))
    tarima = Image.open(escenas / "tarima.png").convert("RGBA")
    tarima = tarima.resize((86 * P, round(86 * P * tarima.height / tarima.width)), Image.Resampling.LANCZOS)
    im.alpha_composite(tarima, ((im.width - tarima.width) // 2, 40 * P))
    brillo = Image.open(escenas / "tarima_luz.png").convert("RGBA").resize(tarima.size, Image.Resampling.LANCZOS)
    im.alpha_composite(brillo, ((im.width - tarima.width) // 2, 40 * P))
    redonda(im, 4).save(g.BEDROCK / f"{UI}escena.png", optimize=True)

    # Las figuras de las cabeceras: quien atiende en las tiendas y, en lo demás, la misma de Java.
    from puesto import QUIENES
    titulos = raiz / "mod/src/main/resources/assets/calvoscraft/textures/gui/titulo"
    for ruta in sorted(titulos.glob("*.png")):
        if not ruta.stem.startswith(("juego_", *SOLO_JAVA)):
            guardar(Image.open(ruta), g.BEDROCK / f"{UI}figura-{ruta.stem.replace('_', '-')}.png")
    for cual, quien in QUIENES.items():
        guardar(Image.open(raiz / f"herramientas/retrato_{quien}.png"), g.BEDROCK / f"{UI}cara-{cual}.png")
    # Las copas de la barra del Party Club Sahur.
    for ruta in sorted((raiz / "mod/src/main/resources/assets/calvoscraft/textures/item/fiesta").glob("copa_*.png")):
        guardar(Image.open(ruta), g.BEDROCK / f"{UI}{ruta.stem.replace('_', '-')}.png")
    # Lo que sirve la barra del Casino.
    for ruta in sorted((raiz / "mod/src/main/resources/assets/calvoscraft/textures/item/barra").glob("*.png")):
        guardar(Image.open(ruta), g.BEDROCK / f"{UI}barra-{ruta.stem}.png")
    # Lo plano que llevan los botones de la cabina y de la máquina de baile: la parte de su dibujo que se ve de frente.
    for cual in ("cartel_vinilo", "flecha_arriba", "flecha_der", "flecha_abajo"):
        im = Image.open(raiz / f"mod/src/main/resources/assets/calvoscraft/textures/item/fiesta/{cual}.png").convert("RGBA")
        piezas_ = json.loads((raiz / f"mod/src/main/resources/assets/calvoscraft/models/item/fiesta/{cual}.json").read_text())["elements"]
        u0, v0, u1, v1 = max((c["faces"][f]["uv"] for c in piezas_ for f in c["faces"]), key=lambda c: abs((c[2] - c[0]) * (c[3] - c[1])))
        im = im.crop((int(min(u0, u1) / 16 * im.width), int(min(v0, v1) / 16 * im.height), round(max(u0, u1) / 16 * im.width), round(max(v0, v1) / 16 * im.height)))
        im = im.crop(im.getbbox())
        cuadro = Image.new("RGBA", (max(im.size),) * 2, (0, 0, 0, 0))
        cuadro.paste(im, ((cuadro.width - im.width) // 2, (cuadro.height - im.height) // 2))
        cuadro.resize((cuadro.width * 2, cuadro.height * 2), Image.Resampling.NEAREST).save(g.BEDROCK / f"{UI}fiesta-{cual.replace('_', '-')}.png", optimize=True)
    # Las de las cabeceras, otra vez, con nombres de la misma medida: cuando ya están todas.
    for ruta in sorted([*(g.BEDROCK / UI).glob("figura-*.png"), *(g.BEDROCK / UI).glob("cara-*.png"), *(g.BEDROCK / "textures/calvoscraft").glob("*.png")]):
        nombre = ruta.stem if ruta.parent.name == "calvos" else f"vecino-{ruta.stem}"
        if "_" in ruta.stem:
            continue
        assert len(nombre) <= NOMBRE, f"{nombre}: no cabe en {NOMBRE} letras"
        shutil.copyfile(ruta, g.BEDROCK / f"{UI}m/{nombre:_<{NOMBRE}}.png")


def guardar(im, ruta, lado=120):
    im = im.convert("RGBA").convert("RGBa").resize((lado, lado), Image.Resampling.LANCZOS).convert("RGBA")
    im.quantize(96, method=Image.Quantize.FASTOCTREE).save(ruta, optimize=True)


def de_color(nombre, todos, **mas):
    """El fondo de la ventana, o el de su cabecera: una imagen por color, y se ve la suya. Con una sola que cambie de dibujo, Bedrock no la enseña."""
    return {"type": "panel", "size": ["100%", "100%"], "controls": [DEL_TITULO, *({c.lower(): imagen(f"{nombre}_{c}", visible=False, bindings=[vista(f"({color_} = '{en_letras(c)}')")], **mas)} for c in todos)]}


def piezas(todos, de_tiendas_):
    """@param todos los colores de las ventanas @param de_tiendas_ los de las que llevan toldo"""
    return {"calvos_fondo": de_color("panel", todos), "calvos_color": de_color("cabecera", todos), "calvos_toldo": de_color("toldo", de_tiendas_, keep_ratio=False), **tienda(), **perfil(), **fichas(), **ruleta(), **naipes()}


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
