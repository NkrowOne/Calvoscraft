"""Las mesas de trabajo, los hornos y el inventario de Bedrock en un móvil, como en Java: una ventana centrada, con cabecera, lo suyo arriba y el inventario debajo. El libro de recetas se abre a la izquierda con sus pestañas, y la pestaña
del cofre lo cierra. El juego pone aquí dos mitades que llenan la pantalla: no se tocan, se dejan sin crear, y los datos y los botones son los suyos.

Lo usa generar_contenedores_bedrock.py. El reparto es el de cliente/Estacion.java.
"""
from cofres_bedrock import BLANCA, LETRA, V, cabecera, casilla, en, hueco, imagen, inventario, rejilla

#: Lo que mide la pantalla más baja: una ventana no puede pasar de aquí.
TOPE = 240
#: El ancho del libro de recetas: cuatro columnas y la barra.
LIBRO = 138
#: El lado de los huecos del inventario, y el de los que recortan un poco para que quepa lo suyo.
LADO, MENUDO = 24, 22


def puesto(x, y, pieza):
    """Una pieza en su sitio, contando desde la esquina de arriba a la izquierda."""
    return {**pieza, **en("top_left", x, y)}


def casillero(nombre, coleccion, c, x, y, base="common.container_item", **mas):
    return {f"{nombre}@{base}": {**casilla(c), "$item_collection_name": coleccion, **en("top_left", x, y), **mas}}


def resultado(nombre, coleccion, c, x, y, base="common.container_item", **mas):
    """El hueco de lo que sale, con su marco dorado."""
    return [casillero(nombre, coleccion, c, x, y, base, **mas), {f"{nombre}_marco": puesto(x, y, imagen(f"{V}salida", c, c, layer=12))}]


def letra(texto, x, y, ancho, lado="center", **mas):
    return {"type": "label", "text": texto, "localize": False, "color": LETRA, "shadow": False, "font_scale_factor": 0.85, "layer": 3, "text_alignment": lado, "size": [ancho, "default"], **en("top_left", x, y), **mas}


def flecha(x, y, tachada=False):
    """@param tachada si el juego la tacha cuando lo que hay no vale"""
    return puesto(x, y, imagen("textures/ui/arrow_inactive", 22, 15, layer=3, **({"controls": [{"tachada": imagen("textures/ui/crossout", "100%", "100%", layer=1, bindings=[{"binding_name": "#cross_out_icon", "binding_name_override": "#visible"}])}]} if tachada else {})))


def mas(x, y):
    return puesto(x, y, imagen("textures/ui/calvos/v/mas", 10, 10, layer=3))


def hondo(x, y, ancho, alto):
    """El fondo de una lista. El que pone el juego se quita con SIN_FONDO."""
    return puesto(x, y, imagen("textures/ui/calvos/hundida", ancho, alto, layer=1))


SIN_FONDO = {"$scroll_background_image_control": "pocket_containers.calvos_nada"}


def mesa(tema, figura, titulo, cuerpo, alto, c=LADO, pestanas=None, libro=None, siempre=False, rotulo=None, frase=None, ancho=None):
    """@param cuerpo lo suyo, en un sitio de «alto» puntos
    @param ancho lo que mide de ancho ese sitio, si no es lo que los 9 huecos del inventario
    @param pestanas las del libro, a la izquierda
    @param libro lo que lleva el libro
    @param siempre si el libro está siempre abierto
    @param rotulo el nombre, si no es un texto fijo
    @param frase la línea de debajo del nombre, que dice qué hacer"""
    abajo, ancho = inventario(tema, c), ancho or 9 * c
    todo = 4 + 26 + alto + abajo["size"][1]
    abajo["controls"][1]["rotulo"]["offset"][0] += (ancho - 9 * c) // 2  # Donde empieza la primera casilla.
    assert todo <= TOPE, (figura, todo)
    arriba = cabecera(tema, f"{V}figura_{figura}", titulo, frase)
    if rotulo:
        arriba["controls"] = [rotulo if "titulo" in k else k for k in arriba["controls"]]
    marco = lambda ancho, dentro, **mas: {"size": [ancho, todo], "controls": [{"fondo": imagen(f"{V}lisa_{tema}", "100%", "100%", controls=[{"dentro": {"type": "panel", "size": ["100% - 4px", "100% - 4px"], "layer": 1, "controls": dentro}}])}], **mas}
    fila = []
    if pestanas:
        fila.append({f"pestanas@{pestanas}": {"size": [31, todo], "layer": 1, **{f"$calvos_{n[7:]}": f"{V}{n}_{tema}" for n in LADOS_PESTANA if n.startswith("TabLeft")}}})
    if libro:
        abre = {} if siempre else {"bindings": [{"binding_type": "global", "binding_name": "(not #is_left_tab_inventory)", "binding_name_override": "#visible"}]}
        fila += [{"libro@common.root_panel": {**marco(LIBRO, [libro]), **abre, "layer": 2}}]
    fila.append({"mesa@common.root_panel": {**marco(ancho + 14, [
        {"cabecera": {**arriba, **en("top_left")}},
        {"cuerpo": {"type": "panel", "size": [ancho, alto], "layer": 1, **en("top_left", 5, 26), "controls": cuerpo}},
        {"inventario": {**abajo, **en("bottom_left")}}]), "layer": 2}})
    return {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", todo], "controls": fila}


#: Los temas de las ventanas con pestañas, y los dibujos de las del lado y de las de arriba, que hace generar_contenedores_bedrock.py para cada uno.
CON_PESTANAS = ("azul", "acero", "bronce")
LADOS_PESTANA = [f"Tab{lado}{cual}{sitio}{encima}" for lado, sitios in (("Left", ("", "TopMost", "BottomMost")), ("Top", ("", "RightMost"))) for cual, encima in (("Front", ""), ("Back", ""), ("Back", "Hover")) for sitio in sitios]


def de_pestanas(lado, sitio="", tema=None):
    """Los dibujos de una pestaña. Sin tema, los que diga la ventana donde está: el libro de recetas es el mismo en el inventario y en la mesa de trabajo, que son de otro color."""
    cual = lambda n: f"{V}Tab{lado}{n.format(sitio)}_{tema}" if tema else f"$calvos_{n.format(sitio)}"
    delante, detras, encima = cual("Front{}"), cual("Back{}"), cual("Back{}Hover")
    return {"$checked_default_image": delante, "$checked_hover_image": delante, "$checked_locked_image": delante, "$checked_locked_hover_image": delante,
            "$unchecked_default_image": detras, "$unchecked_hover_image": encima, "$unchecked_locked_image": detras, "$unchecked_locked_hover_image": detras}


def pestanas_del_lado():
    """Lo que se cambia en los dos libros, el de fabricar y el del horno. Las de los extremos dejan de elegir solas el dibujo de serie."""
    sitios = ("", "TopMost", "BottomMost")
    serie = {f"$calvos_{n.format(s)}|default": f"textures/ui/TabLeft{n.format(s)}" for n in ("Front{}", "Back{}", "Back{}Hover") for s in sitios}
    return {"left_tab": {**serie, **de_pestanas("Left")}, "search_tab": {"$is_top_most_tab": False, **de_pestanas("Left", "TopMost")}, "inventory_tab": {"$is_bottom_most_tab": False, **de_pestanas("Left", "BottomMost")}}


def mano(c):
    """Las casillas de la mesa de trabajo y del inventario llevan sus propios botones."""
    return {f"calvos_mano_{c}@crafting.inventory_container_item": {"$item_collection_name|default": "inventory_items", **casilla(c)}}


def con_mano(ventana, c):
    """Cambia las casillas del inventario por las de la mesa de trabajo."""
    def anda(x):
        if isinstance(x, dict):
            if x.get("grid_item_template") == f"pocket_containers.calvos_casilla_{c}":
                x["grid_item_template"] = f"pocket_containers.calvos_mano_{c}"
            for v in x.values():
                anda(v)
        elif isinstance(x, list):
            for v in x:
                anda(v)
    anda(ventana)
    return ventana


def fabrica(c, filas, x, y):
    """Los huecos de fabricar, en cuadro."""
    return {"fabrica": {**rejilla("crafting_input_items", filas, filas, c), "grid_item_template": f"pocket_containers.calvos_fabrica_{c}", **en("top_left", x, y), "layer": 2}}


SALE = {"$button_ref": "crafting.output_no_coalesce_container_slot_button", "$background_images": "crafting.crafting_container_cell_images", "$item_renderer_binding_condition": "always", "$stack_count_binding_condition": "always"}


def sale(c, x, y):
    return [{"sale": {"type": "grid", "grid_dimensions": [1, 1], "collection_name": "crafting_output_items", "size": [c, c], "layer": 2, **en("top_left", x, y), "controls": [
        {"uno@crafting.inventory_container_item": {**casilla(c), "grid_position": [0, 0], "$item_collection_name": "crafting_output_items", **SALE}}]}},
        {"sale_marco": puesto(x, y, imagen(f"{V}salida", c, c, layer=14))}]


def falta_mesa(si, pieza):
    """La flecha deja su sitio a una mesa de trabajo si la receta elegida no cabe en los cuatro huecos."""
    return {**pieza, "bindings": [{"binding_name": "#needs_crafting_table"}, {"binding_type": "view", "source_property_name": "(#needs_crafting_table)" if si else "(not #needs_crafting_table)", "target_property_name": "#visible"}]}


def fabricacion():
    c = LADO
    cuerpo = [fabrica(c, 3, 27, 5), {"flecha": flecha(114, 5 + 36 - 7)}, *sale(32, 152, 5 + 36 - 16)]
    return con_mano(mesa("acero", "mesa", "Fabricación", cuerpo, 82, c, "crafting_pocket.left_tab_navigation_panel_pocket", {"recetas@crafting_pocket.recipe_book_tab_content": {"layer": 2}}, frase="Coloca los materiales"), c)


def propio():
    """El inventario: la armadura, el muñeco, el escudo y los cuatro huecos de fabricar."""
    c = MENUDO
    dentro = lambda pieza, overlay, i: {f"{pieza}@common.container_item": {**casilla(c), "grid_position": [0, i], "$item_collection_name": "armor_items", "$cell_overlay_ref": f"crafting.{overlay}", "$armor_overlay_size": [c - 4, c - 4],
                                                                            "$button_ref": "crafting.no_coalesce_container_slot_button"}}
    vivo = {"type": "custom", "renderer": "live_player_renderer", "property_bag": {"#look_at_cursor": True}, "layer": 8, "animation_reset_name": "screen_animation_reset",
            "anims": [f"@common.screen_{q}_size_animation_{p}" for q in ("exit", "entrance") for p in ("push", "pop")], **en("center")}
    cuerpo = [
        {"armadura": {"type": "grid", "size": [c, 4 * c], "grid_dimensions": [1, 4], "collection_name": "armor_items", "$item_collection_name": "armor_items", "layer": 2, **en("top_left", 0, 5), "controls": [
            dentro("casco", "armor_overlay_helmet", 0), dentro("peto", "armor_overlay_chest", 1), dentro("grebas", "armor_overlay_legs", 2), dentro("botas", "armor_image_feet", 3)]}},
        {"retrato": puesto(c + 3, 5, imagen(f"{V}retrato_azul", 60, 4 * c, layer=2, controls=[
            {"sitio": {"type": "panel", "size": [34, 34], "offset": [0, -18], "controls": [{"jugador": vivo}]}},
            {"ocultar@crafting.hide_armor_control": {"size": [24, 20], **en("bottom_left", 2, -2), "$hide_armor_hover_text_ignored": True}}]))},
        {"escudo": {"type": "grid", "size": [c, c], "grid_dimensions": [1, 1], "collection_name": "offhand_items", "$item_collection_name": "offhand_items", "layer": 2, **en("top_left", c + 66, 5 + 3 * c), "controls": [
            {"uno@common.container_item": {**casilla(c), "grid_position": [0, 0], "$item_collection_name": "offhand_items", "$cell_overlay_ref": "crafting.armor_overlay_shield", "$offhand_overlay_size": [c - 4, c - 4],
                                            "$button_ref": "crafting.no_coalesce_container_slot_button"}}]}},
        {"rotulo": letra("Fabricación", 5 * c - 6, 9, 2 * c + 20)}, fabrica(c, 2, 5 * c + 4, 21),
        {"flecha": falta_mesa(False, puesto(7 * c + 7, 21 + c - 6, imagen("textures/ui/arrow", 16, 13, layer=3)))},
        {"falta": falta_mesa(True, {**hueco(16, 16), **en("top_left", 7 * c + 7, 21 + c - 8), "controls": [{"mesa@crafting.item_renderer": {"property_bag": {"#item_id_aux": 3801088}}}]})},
        *sale(c, 8 * c, 21 + c // 2)]
    return con_mano(mesa("azul", "cofre", "Inventario", cuerpo, 4 * c + 10, c, "crafting_pocket.left_tab_navigation_panel_pocket", {"recetas@crafting_pocket.recipe_book_tab_content": {"layer": 2}}), c)


def horno():
    c = LADO
    dice = lambda global_: {"$tts_header_binding_type": "global", "$tts_control_header": global_}
    llama = lambda cual: {**en("top_left", 90, 5 + 24 + 5), "size": [14, 14], "layer": 3 if cual == "empty" else 4}
    cuerpo = [{"material": letra("Material", 0, 5 + 8, 80, "right")}, {"combustible": letra("Combustible", 0, 5 + 48 + 8, 80, "right")},
              casillero("entra", "furnace_ingredient_items", c, 85, 5, layer=2, **{"$background_images": "furnace.container_cell_images"}, **dice("#furnace_ingredient_tts_header")),
              {"llama@furnace.flame_empty_image": llama("empty")}, {"fuego@furnace.flame_full_image": llama("full")},
              casillero("quema", "furnace_fuel_items", c, 85, 5 + 48, layer=2, **dice("#furnace_fuel_tts_header")),
              {"flecha@furnace.furnace_arrow_empty_image": en("top_left", 122, 5 + 36 - 7)}, {"avance@furnace.furnace_arrow_full_image": {**en("top_left", 122, 5 + 36 - 7), "layer": 4}},
              *resultado("sale", "furnace_output_items", 32, 158, 5 + 36 - 16, layer=2, **{"$background_images": "crafting.crafting_container_cell_images"}, **dice("#furnace_result_tts_header"))]
    return mesa("bronce", "horno", "$container_title", cuerpo, 82, c, "furnace_pocket.left_tab_navigation_panel_pocket", {"recetas@furnace_pocket.recipes_scrolling_panel": {"layer": 2}}, frase="Coloca material y combustible")


def telar():
    c = LADO
    tapa = lambda cual: {"$cell_overlay_ref": f"loom.{cual}_empty_image", "layer": 2}
    cuerpo = [*({f"r{i}": letra(texto, c + 3, 5 + i * c + 8, 54, "left")} for i, texto in enumerate(("Estandarte", "Tinte", "Patrón"))),
              casillero("tela", "loom_input_items", c, 0, 5, **tapa("banner")), casillero("tinte", "loom_dye_items", c, 0, 5 + c, **tapa("dye")),
              casillero("patron", "loom_material_items", c, 0, 5 + 2 * c, **tapa("pattern_item"), **{"$item_renderer_binding_condition": "always_when_visible", "$background_images": "loom.container_cell_image",
                                                                                                     "$cell_images_binding_condition": "always_when_visible"}),
              {"hondo": hondo(83, 5, 102, 72)},
              {"dibujos@loom.scroll_panel": {"size": [98, 68], **en("top_left", 85, 7), "layer": 2, **SIN_FONDO, "$grid_item_template": "pocket_containers.calvos_dibujo"}},
              {"vista": puesto(190, 5, imagen("textures/ui/Banners", 22, 44, layer=2, controls=[{"tela@loom.result_banner_renderer": {"layer": 1, "size": ["100% - 2px", "100% - 2px"]}}]))},
              *resultado("sale", "loom_result_items", c, 189, 53, layer=2, **{"$button_ref": "loom.result_slot_button"})]
    return mesa("rosa", "telar", "Telar", cuerpo, 82, c, frase="Coloca un estandarte y un tinte")


def cortapiedras():
    c = LADO
    cuerpo = [{"rotulo": letra("Bloque", 0, 5 + 14, 36)}, casillero("entra", "stonecutter_input_items", c, 6, 5 + 24, layer=2), {"hondo": hondo(40, 5, 112, 72)},
              {"formas@stonecutter.scroll_panel": {"size": [108, 68], **en("top_left", 42, 7), "layer": 2, **SIN_FONDO, "$grid_item_template": "pocket_containers.calvos_piedra"}},
              {"flecha": puesto(156, 5 + 36 - 6, imagen("textures/ui/arrow_inactive", 18, 12, layer=3))}, *resultado("sale", "stonecutter_result_items", 32, 180, 5 + 36 - 16, layer=2, **{"$button_ref": "stonecutter.result_slot_button"})]
    return mesa("acero", "cortapiedras", "Cortapiedras", cuerpo, 82, c, frase="Coloca un bloque y elige la forma")


def cartografia():
    c = MENUDO
    cuerpo = [{"rotulo": letra("Nombre", 0, 9, 44, "left")}, {"nombre@cartography.text_edit_control": {"size": [9 * c - 46, 16], **en("top_left", 46, 5), "layer": 3}},
              casillero("mapa", "cartography_input_items", c, 8, 26, layer=2), {"mas": mas(14, 26 + c + 3)},
              casillero("material", "cartography_additional_items", c, 8, 26 + c + 16, layer=2), {"flecha": puesto(36, 26 + 23, imagen("textures/ui/arrow_inactive", 20, 14, layer=3))},
              {"hondo": hondo(64, 26, 60, 60)}, {"vista@cartography.map_image_panel": {"size": [60, 60], **en("top_left", 64, 26), "layer": 2}}, {"flecha2": puesto(130, 26 + 23, imagen("textures/ui/arrow_inactive", 20, 14, layer=3))},
              *resultado("sale", "cartography_result_items", 30, 158, 26 + 15, layer=2, **{"$button_ref": "cartography.cartography_output_slot_button"})]
    return mesa("verde", "cartografia", "Mesa de cartografía", cuerpo, 26 + 60 + 5, c, frase="Amplía, copia o bloquea un mapa")


def herreria():
    c = LADO
    cuerpo = [{"r1": letra("Molde", -4, 16, c + 12)}, {"r2": letra("Pieza", c + 4, 16, c + 12)}, {"r3": letra("Mineral", 2 * c + 12, 16, c + 12)}]
    for i, (nombre, cual, tapa) in enumerate((("molde", "template", "template"), ("pieza", "input", "input"), ("mineral", "material", "material"))):
        cuerpo.append(casillero(nombre, f"smithing_table_{cual}_items", c, 2 + i * (c + 8), 28, layer=2, **{"$cell_overlay_ref": f"smithing_table_2_pocket.{tapa}_overlay_image", "$hover_text_max_width": 500}))
    cuerpo += [{"flecha@smithing_table_2_pocket.crafting_arrow": {"size": [22, 15], **en("top_left", 102, 33), "layer": 3}},
               *resultado("sale", "smithing_table_result_items", c + 4, 130, 26, layer=2, **{"$button_ref": "smithing_table.smithing_table_output_slot_button"}),
               {"retrato": puesto(166, 5, imagen(f"{V}retrato_acero", 50, 72, layer=1))}, {"vista@smithing_table_2_pocket.result_item_preview": {"size": [38, 42], **en("top_left", 173, 14), "layer": 3}}]
    return mesa("acero", "herreria", "Mesa de herrería", cuerpo, 82, c, frase="Coloca molde, pieza y mineral")


def aldeano():
    c = LADO
    cuerpo = [{"experiencia@trade2.exp_progress_bar": {"size": ["100% - 8px", 5], **en("top_middle", 0, 5)}}, {"trato@trade2.item_slots_stack_panel": {"size": [110, "100%cm"], **en("top_middle", 0, 23), "layer": 2}},
              {"das": letra("Tú das", 53, 13, 50)}, {"recibes": letra("Recibes", 126, 13, 50)},
              {"boton@trade2.trade_button": {"size": ["100% - 8px", 22], **en("bottom_middle", 0, -5), "layer": 2}}]
    nombre = {"titulo@trade2.villager_name_label": {**en("left_middle", 33, 0), "color": BLANCA, "size": ["100% - 56px", "default"], "text_alignment": "left", "layer": 2}}
    tratos = {"lista": {"type": "panel", "size": ["100%", "100%"], "layer": 2, "controls": [{"rotulo": letra("Intercambios", 5, 5, 100, "left")}, {"tratos@trade2.trade_scroll_panel": {"size": ["100% - 8px", "100% - 20px"], **en("bottom_middle", 0, -4), "$toggle_size": ["100%", 32], "$item_renderer_size": [20, 20]}}]}}
    return mesa("verde", "aldeano", "", cuerpo, 82, c, None, tratos, True, nombre)


def montura():
    c = MENUDO
    cuerpo = [{"equipo@horse_pocket.equip_middle_screen": {**en("top_left", 0, 5), "size": [32, 66], "layer": 2}}, {"retrato": puesto(36, 5, imagen(f"{V}retrato_campo", 48, 66, layer=1))},
              {"caballo@horse_pocket.horse_renderer": {"$size": [32, 32], **en("top_left", 40, 42), "$visible_binding": "(not #is_camel)"}}, {"camello@horse_pocket.horse_renderer": {"$size": [22, 22], **en("top_left", 47, 40), "$visible_binding": "#is_camel"}},
              {"alforjas": {"type": "panel", "size": [5 * c, 3 * c], **en("top_right", 0, 5), "layer": 2, "bindings": [{"binding_name": "#is_chested", "binding_name_override": "#visible"}], "controls": [
                  {"rejilla": {"type": "grid", "size": [5 * c, 3 * c], **en("top_left"), "collection_name": "container_items", "$item_collection_name": "container_items", "grid_item_template": f"pocket_containers.calvos_casilla_{c}", "grid_dimension_binding": "#inv_grid_dimensions",
                               "bindings": [{"binding_name": "#inv_grid_dimensions"}]}}]}}]
    return mesa("campo", "montura", "$container_title", cuerpo, 3 * c + 10, c)


def fabricador():
    c = LADO
    cerradas = [{f"cerrada_{i}@crafter_pocket.crafter_disabled_slot": {"size": [c, c], **en("top_left", 27 + i % 3 * c, 5 + i // 3 * c), "$pressed_button_name": f"disabled_button{i}", "bindings": [{"binding_name": f"#button_visible{i}", "binding_name_override": "#visible"}]}} for i in range(9)]
    cuerpo = [{"fabrica": {**rejilla("container_items", 3, 3, c), "grid_item_template": "pocket_containers.calvos_hueco_fabricador", **en("top_left", 27, 5), "layer": 2}}, *cerradas,
              {"flecha": flecha(114, 5 + 36 - 7)}, *(
                  # El juego solo dice si hay señal con el nombre de un dibujo.
                  {f"senal_{k}": letra(texto, 138, 64, 60, color=color, bindings=[{"binding_name": "#redstone_arrow_texture"}, {"binding_type": "view", "source_property_name": f"{no}((#redstone_arrow_texture - 'unpowered') = #redstone_arrow_texture){fin}",
                                                                                                                                "target_property_name": "#visible"}])}
                  for k, (texto, color, no, fin) in enumerate((("Con señal", [1.0, 0.62, 0.56], "", ""), ("Sin señal", LETRA, "(not ", ")")))),
              {"sale": puesto(152, 5 + 36 - 16, imagen("textures/ui/cell_image", 32, 32, layer=2))}, {"vista@crafter_pocket.output_slot_hover_info": {**en("top_left", 159, 5 + 36 - 9), "layer": 3}}, {"marco": puesto(152, 5 + 36 - 16, imagen(f"{V}salida", 32, 32, layer=12))}]
    return mesa("acero", "fabricador", "Fabricador", cuerpo, 82, c, frase="Fabrica al recibir señal de redstone")


def yunque():
    c, y = LADO, 37
    cuesta = lambda cual, color: {f"cuesta_{cual}": letra("#text", 0, 68, 9 * c, "right", color=color, bindings=[{"binding_name": "#cost_text", "binding_name_override": "#text"}, {"binding_name": f"#cost_text_{cual}", "binding_name_override": "#visible"}])}
    cuerpo = [{"rotulo": letra("Nombre", 0, 9, 44, "left")}, {"nombre@anvil_pocket.text_edit_control": {"size": [9 * c - 46, 16], **en("top_left", 46, 5), "layer": 3}},
              {"r1": letra("Objeto", 6, y - 10, 40)}, {"r2": letra("Material", 54, y - 10, 52)},
              casillero("entra", "anvil_input_items", c, 14, y, layer=2), {"mas": mas(47, y + 7)}, casillero("material", "anvil_material_items", c, 68, y, layer=2), {"flecha": flecha(112, y + 4, True)},
              *resultado("sale", "anvil_result_items", 32, 158, y - 6, layer=2, **{"$button_ref": "anvil.anvil_output_slot_button"}), cuesta("red", [1.0, 0.62, 0.58]), cuesta("green", [0.66, 1.0, 0.66])]
    return mesa("acero", "yunque", "Yunque", cuerpo, 82, c, frase="Repara, une y renombra objetos")


def afiladora():
    c = LADO
    cuerpo = [{"r1": letra("Objeto", 0, 5 + 8, 80, "right")}, {"r2": letra("Otro igual", 0, 5 + 48 + 8, 80, "right")}, casillero("entra", "grindstone_input_items", c, 85, 5, layer=2), {"mas": mas(92, 5 + 31)},
              casillero("otro", "grindstone_additional_items", c, 85, 5 + 48, layer=2), {"flecha": flecha(122, 5 + 36 - 7, True)}, *resultado("sale", "grindstone_result_items", 32, 158, 5 + 36 - 16, layer=2, **{"$button_ref": "grindstone.grindstone_output_slot_button"})]
    return mesa("acero", "afiladora", "Piedra de afilar", cuerpo, 82, c, frase="Desencanta o repara objetos")


def pociones():
    """Del ingrediente bajan los tubos a los tres frascos: los dibujos del juego, a tres cuartos."""
    c, x = LADO, 108
    frascos = [{f"sitio_{i}": {"type": "collection_panel", "collection_name": "brewing_result_items", "size": [c, c], **en("top_left", fx, fy), "layer": 2, "controls": [
        {f"frasco_{i}@common.container_item": {**casilla(c), "collection_index": i, "$item_collection_name": "brewing_result_items", "$cell_overlay_ref": "brewing_stand_pocket.bottle_empty_image"}}]}}
        for i, (fx, fy) in enumerate(((x - 37, 43), (x, 53), (x + 37, 43)))]
    en_sitio = lambda x, y, ancho, alto, capa: {**en("top_left", x, y), "size": [ancho, alto], "layer": capa}
    cuerpo = [{"r1": letra("Combustible", -4, 16, 62)}, casillero("combustible", "brewing_fuel_item", c, 15, 27, layer=2, **{"$cell_overlay_ref": "brewing_stand.fuel_empty_image"}),
              {"barra@brewing_stand.brewing_fuel_bar_empty_image": en_sitio(15, 55, 24, 6, 2)}, {"queda@brewing_stand.brewing_fuel_bar_full_image": en_sitio(16, 56, 22, 4, 3)},
              {"tubos": puesto(x + 12 - 26, 29, imagen("textures/ui/brewing_pipes_large", 51, 24, layer=2))}, casillero("ingrediente", "brewing_input_item", c, x, 5, layer=3),
              {"burbujas@brewing_stand_pocket.bubbles_empty_image": en_sitio(x - 13, 5, 9, 23, 2)}, {"hierve@brewing_stand_pocket.bubbles_full_image": en_sitio(x - 13, 5, 9, 23, 3)},
              {"flecha@brewing_stand.brewing_arrow_empty_image": {**en_sitio(x + 29, 8, 7, 32, 2), "texture": "textures/ui/brewing_arrow_large_empty"}},
              {"avance@brewing_stand.brewing_arrow_full_image": {**en_sitio(x + 29, 8, 7, 32, 3), "texture": "textures/ui/brewing_arrow_large_full"}},
              {"r2": letra("Ingrediente", x + 41, 12, 64, "left")}, {"r3": letra("Frascos", x + 64, 51, 44, "left")}, *frascos]
    return mesa("morado", "pociones", "$container_title", cuerpo, 82, c, frase="Coloca frascos con agua y un ingrediente")


#: Las runas de las opciones, que no dicen nada, más apagadas que los textos; y el precio que no se puede pagar.
RUNAS, FALTA = [0.78, 0.72, 0.92], [1.0, 0.62, 0.56]


def encantar():
    c, x = MENUDO, 58
    cuerpo = [{"libro@enchanting_pocket.enchanting_book_contents_panel": {**en("top_left", 6, 8), "layer": 2}}, casillero("objeto", "enchanting_input_items", c, 2, 62, layer=2),
              {"nivel": letra("Nivel", 0, 46, 29, "right")},
              casillero("lapis", "enchanting_lapis_items", c, 4 + c, 62, layer=2, **{"$cell_overlay_ref": "enchanting_pocket.lapis_image"}),
              {"opciones@enchanting_pocket.enchant_selection_panel": {"size": [9 * c - x, 72], **en("top_left", x, 5), "layer": 2}}, {"aceptar@enchanting_pocket.enchanting_confirm_button": {"size": [9 * c - x, 20], **en("top_left", x, 77), "layer": 2}},
              {"pista": {"type": "label", "text": "#text", "localize": False, "color": LETRA, "shadow": False, "font_scale_factor": 0.6, "layer": 3, "text_alignment": "center", "size": [x - 6, "default"], "max_size": [x - 6, 14], **en("top_left", 0, 86),
                         "bindings": [{"binding_name": "#enchant_hint", "binding_name_override": "#text"}]}}]
    return mesa("morado", "encantar", "$container_title", cuerpo, 101, c, frase="Coloca un objeto y lapislázuli")


#: Los cinco minerales con los que se paga el faro, como los nombra Bedrock en su ventana. La fila de Minecraft, con sus puntos en medio, es más ancha y pisa la casilla.
PAGO_FARO = (("netherite", 48627712), ("emerald", 25427968), ("diamond", 17301504), ("gold", 17432576), ("iron", 17367040))


#: Los poderes, como los llama Minecraft en español. En un móvil no se puede pasar por encima para ver el nombre.
PODERES = {"speed": "Velocidad", "haste": "Prisa minera", "resist": "Resistencia", "jump": "Supersalto", "strength": "Fuerza", "regen": "Regeneración"}


def faro():
    """Más ancha que su inventario, para que cada poder lleve su nombre al lado."""
    c, principal, ancho = 20, 164, 250
    nombre = lambda texto, x, y, sitio, **mas: letra(texto, x + 26, y + 9, sitio, "left", font_scale_factor=0.7, **mas)
    poder = lambda cual, x, y, sitio, dibujo=None: [
        {f"poder_{cual}@beacon_pocket.panel_template": {**en("top_left", x, y), "$image_texture": f"textures/ui/{dibujo or cual}_effect", "$button_name": cual, "layer": 2}}, {f"nombre_{cual}": nombre(PODERES[cual], x, y, sitio)}]
    nivel = lambda n, x, y: {f"nivel_{n}@beacon_pocket.pyramid_panel": {**en("top_left", x, y), "$image_texture": f"textures/ui/pyramid_level_{n}"}}
    otro = principal + 3
    cuerpo = [{"hondo": hondo(0, 3, principal, 83)}, {"hondo2": hondo(otro, 3, ancho - otro, 83)}, {"r1": letra("Poder principal", 0, 5, principal, font_scale_factor=0.75)}, {"r2": letra("Secundario", otro, 5, ancho - otro, font_scale_factor=0.75)},
              nivel(1, 5, 13), *poder("speed", 27, 13, 40), *poder("haste", 92, 13, 46), nivel(2, 5, 37), *poder("resist", 27, 37, 40, "resistance"), *poder("jump", 92, 37, 46, "jump_boost"), nivel(3, 5, 61), *poder("strength", 27, 61, 40),
              nivel(4, otro + 32, 13), *poder("regen", otro + 2, 37, 54, "regeneration"),
              {"poder_extra@beacon_pocket.panel_template": {**en("top_left", otro + 2, 61), "$button_name": "extra", "$image_control": "beacon_pocket.secondary_effect_images", "layer": 2}},
              # El principal otra vez, más fuerte: el juego dice cuál por el mismo camino que su dibujo.
              *({f"nombre_{cual}_2": nombre(f"{PODERES[cual]} II", otro + 2, 61, 54, bindings=[{"binding_name": "#extra_image_selection", "binding_name_override": "#visible", "binding_collection_name": cual, "binding_type": "collection"}])} for cual in PODERES if cual != "regen"),
              {"r3": letra("Pago", 2, 93, 26, "left")},
              {"vale": {"type": "panel", "size": [100, 18], **en("top_left", 30, 88), "layer": 2, "controls": [
                  {f"{n}@beacon_pocket.item_renderer": {"offset": [2 + 20 * i, 0], "property_bag": {"#item_id_aux": cual}, **({"bindings": [{"binding_name": "#supports_netherite", "binding_name_override": "#visible"}]} if n == "netherite" else {})}}
                  for i, (n, cual) in enumerate(PAGO_FARO)]}}, {"paga@beacon_pocket.confirm_panel": {"size": [68, 20], **en("top_right", 0, 87), "layer": 2}}]
    return mesa("morado", "faro", "Faro", cuerpo, 109, c, frase="Elige un poder y coloca el pago", ancho=ancho)


#: Por cada ventana: el fichero, el panel que la lleva, lo que el juego pone dentro y se deja sin crear, y la nueva.
MESAS = {
    "horno": ("furnace_screen_pocket", "furnace_panel", ("root_panel", "hotbar_and_panels_stack_panel"), horno), "telar": ("loom_screen_pocket", "loom_panel", ("pocket_hotbar_and_content_panels",), telar),
    "cortapiedras": ("stonecutter_screen_pocket", "stonecutter_panel", ("pocket_hotbar_and_content_panels",), cortapiedras), "cartografia": ("cartography_screen_pocket", "cartography_panel", ("pocket_hotbar_and_content_panels",), cartografia),
    "herreria": ("smithing_table_2_screen_pocket", "smithing_table_panel", ("pocket_hotbar_and_content_panels",), herreria), "aldeano": ("trade_2_screen_pocket", "screen_panel", ("pocket_hotbar_and_content_panels",), aldeano),
    "montura": ("horse_screen_pocket", "horse_panel", ("base_panel",), montura), "fabricador": ("crafter_screen_pocket", "panel", ("header", "bg", "inventory", "container"), fabricador),
    **{cual: (f"{juego}_screen_pocket", f"{juego}_panel", ("bg", "root_panel", "header_and_content_stack_panel"), hace) for cual, juego, hace in (
        ("yunque", "anvil", yunque), ("afiladora", "grindstone", afiladora), ("pociones", "brewing_stand", pociones), ("encantar", "enchanting", encantar), ("faro", "beacon", faro))},
}
ESPACIOS = {"furnace_screen_pocket": "furnace_pocket", "loom_screen_pocket": "loom_pocket", "stonecutter_screen_pocket": "stonecutter_pocket", "cartography_screen_pocket": "cartography_pocket", "smithing_table_2_screen_pocket": "smithing_table_2_pocket",
            "trade_2_screen_pocket": "trade2_pocket", "horse_screen_pocket": "horse_pocket", "crafter_screen_pocket": "crafter_pocket", "inventory_screen_pocket": "crafting_pocket",
            "anvil_screen_pocket": "anvil_pocket", "grindstone_screen_pocket": "grindstone_pocket", "brewing_stand_screen_pocket": "brewing_stand_pocket", "enchanting_screen_pocket": "enchanting_pocket", "beacon_screen_pocket": "beacon_pocket"}


def pone(cual, *mas):
    return {"modifications": [{"array_name": "controls", "operation": "insert_front", "value": [{f"calvos@{cual}": {"layer": 1}}]}, *({"array_name": "controls", "operation": "insert_back", "value": [m]} for m in mas)]}


def piezas():
    """Las casillas que solo usan estas ventanas."""
    d = {**mano(LADO), **mano(MENUDO)}
    for c in (LADO, MENUDO):
        d[f"calvos_fabrica_{c}@crafting.inventory_container_item"] = {**casilla(c), "$item_collection_name": "crafting_input_items", "$background_images": "crafting.crafting_container_cell_images", "$item_renderer_binding_condition": "always"}
    d["calvos_dibujo@loom.pattern_button"] = {"size": [22, 22], "$banner_pattern_ref": "pocket_containers.calvos_dibujo_tela"}
    d["calvos_dibujo_tela@loom.banner_pattern"] = {"size": [9, 18]}
    d["calvos_piedra@stonecutter.stone_button"] = {"size": [24, 24], "$item_renderer_panel_size": [24, 24], "$item_renderer_size": [20, 20]}
    d["calvos_hueco_fabricador@crafter_pocket.crafter_enabled_slot_template"] = {**casilla(LADO), "$background_images": "pocket_containers.calvos_hueco_fondo"}
    d["calvos_hueco_fondo@crafter_pocket.cell_image"] = {"size": [LADO, LADO]}
    return d


def moviles():
    """@return lo de cada fichero"""
    d = {"pocket_containers": piezas()}
    for cual, (fichero, panel, sobra, hace) in MESAS.items():
        f = d.setdefault(fichero, {})
        d["pocket_containers"][f"calvos_{cual}"] = hace()
        f[panel] = pone(f"pocket_containers.calvos_{cual}")
        f.update({f"{panel}/{s}": {"ignored": True} for s in sobra})
        f[f"{panel}/flying_item_renderer"] = {"layer": 40}
    d["pocket_containers"].update(calvos_mesa=fabricacion(), calvos_propio=propio())
    # Las opciones de encantar y el botón de aceptar eran los de serie, de color arena: ahora son como los demás botones, con el borde dorado en la elegida. Debajo del libro queda solo el nivel, sin las runas que lo tapaban.
    pinta = lambda cual: {"texture": f"{V}{cual}"}
    d["enchanting_screen"] = {"active_background": pinta("boton"), "active_background_with_hover_text": pinta("boton_encima"), "dark_background": pinta("boton_cerrado"), "dark_background_with_hover_text": pinta("boton_cerrado"),
                              "fail_runes": {"color": RUNAS}, "fail_cost": {"color": FALTA}}
    d["enchanting_screen_pocket"].update({
        "inactive_background": pinta("boton_cerrado"), "enchant_text_runes": {"color": RUNAS}, "show_highlighted_slot_control": {**pinta("salida"), "size": ["100%", "100%"]}, "enchant_button_panel/highlight": {"layer": 30},
        "enchant_button_panel/dust": {"offset": [4, 0]}, "enchant_button_panel/rune_text": {"offset": [22, 2]},
        "confirm_default_control": pinta("boton"), "enchanting_confirm_button/hover": pinta("boton_encima"), "enchanting_confirm_button/pressed": pinta("boton_pulsado"),
        "enchanting_book_contents_panel/player_level_label": {"ignored": True}, "enchanting_book_contents_panel/level_label": {**en("bottom_left", 27, 7)}})
    # El nombre de la pestaña del libro, para que quepa entero junto al botón de «solo lo que puedo hacer».
    d["inventory_screen"] = {"creative_label": {"font_scale_factor": 0.8}}
    d["furnace_screen"] = {"tab_label": {"font_scale_factor": 0.8}, "top_tab": de_pestanas("Top", "", "bronce"), "search_tab": {"$is_right_most_tab": False, **de_pestanas("Top", "RightMost", "bronce")}}
    todo = "recipe_inventory_screen_content_pocket"
    d["inventory_screen_pocket"] = {todo: pone("$calvos_ventana"), f"{todo}/base_panel/root_panel": {"ignored": True}, f"{todo}/base_panel/hotbar_and_panels": {"ignored": True}, f"{todo}/flying_item_renderer": {"layer": 40},
                                    "crafting_screen_pocket": {"$calvos_ventana": "pocket_containers.calvos_mesa"}, "inventory_screen_pocket": {"$calvos_ventana": "pocket_containers.calvos_propio"}, **pestanas_del_lado()}
    d["furnace_screen_pocket"].update(pestanas_del_lado())
    return d
