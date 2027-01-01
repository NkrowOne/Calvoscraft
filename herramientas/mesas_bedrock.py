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
    return {f"{nombre}@{base}": {**casilla(c), "$item_collection_name": coleccion, "collection_name": coleccion, **en("top_left", x, y), **mas}}


def resultado(nombre, coleccion, c, x, y, base="common.container_item", **mas):
    """El hueco de lo que sale, con su marco dorado."""
    return [casillero(nombre, coleccion, c, x, y, base, **mas), {f"{nombre}_marco": puesto(x, y, imagen(f"{V}salida", c, c, layer=12))}]


def letra(texto, x, y, ancho, lado="center", **mas):
    return {"type": "label", "text": texto, "localize": False, "color": LETRA, "shadow": False, "font_scale_factor": 0.85, "layer": 3, "text_alignment": lado, "size": [ancho, "default"], **en("top_left", x, y), **mas}


def flecha(x, y):
    return puesto(x, y, imagen("textures/ui/arrow_inactive", 22, 15, layer=3))


def mesa(tema, figura, titulo, cuerpo, alto, c=LADO, pestanas=None, libro=None, siempre=False, rotulo=None):
    """@param cuerpo lo suyo, en un sitio de 9 huecos de ancho y «alto» puntos
    @param pestanas las del libro, a la izquierda
    @param libro lo que lleva el libro
    @param siempre si el libro está siempre abierto
    @param rotulo el nombre, si no es un texto fijo"""
    abajo = inventario(tema, c)
    todo = 4 + 26 + alto + abajo["size"][1]
    assert todo <= TOPE, (figura, todo)
    arriba = cabecera(tema, f"{V}figura_{figura}", titulo)
    if rotulo:
        arriba["controls"] = [rotulo if "titulo" in k else k for k in arriba["controls"]]
    marco = lambda ancho, dentro, **mas: {"size": [ancho, todo], "controls": [{"fondo": imagen(f"{V}lisa_{tema}", "100%", "100%", controls=[{"dentro": {"type": "panel", "size": ["100% - 4px", "100% - 4px"], "layer": 1, "controls": dentro}}])}], **mas}
    fila = []
    if pestanas:
        fila.append({f"pestanas@{pestanas}": {"size": [31, todo], "layer": 1}})
    if libro:
        abre = {} if siempre else {"bindings": [{"binding_type": "global", "binding_name": "(not #is_left_tab_inventory)", "binding_name_override": "#visible"}]}
        fila += [{"libro@common.root_panel": {**marco(LIBRO, [libro]), **abre, "layer": 2}}]
    fila.append({"mesa@common.root_panel": {**marco(9 * c + 14, [
        {"cabecera": {**arriba, **en("top_left")}},
        {"cuerpo": {"type": "panel", "size": [9 * c, alto], "layer": 1, **en("top_left", 5, 26), "controls": cuerpo}},
        {"inventario": {**abajo, **en("bottom_left")}}]), "layer": 2}})
    return {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", todo], "controls": fila}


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
    return con_mano(mesa("acero", "mesa", "Fabricación", cuerpo, 82, c, "crafting_pocket.left_tab_navigation_panel_pocket", {"recetas@crafting_pocket.recipe_book_tab_content": {"layer": 2}}), c)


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
    return mesa("bronce", "horno", "$container_title", cuerpo, 82, c, "furnace_pocket.left_tab_navigation_panel_pocket", {"recetas@furnace_pocket.recipes_scrolling_panel": {"layer": 2}})


def telar():
    c = LADO
    tapa = lambda cual: {"$cell_overlay_ref": f"loom.{cual}_empty_image", "layer": 2}
    cuerpo = [casillero("tela", "loom_input_items", c, 0, 9, **tapa("banner")), casillero("tinte", "loom_dye_items", c, c + 2, 9, **tapa("dye")),
              casillero("patron", "loom_material_items", c, 13, 9 + c + 8, **tapa("pattern_item"), **{"$item_renderer_binding_condition": "always_when_visible", "$background_images": "loom.container_cell_image",
                                                                                                     "$cell_images_binding_condition": "always_when_visible"}),
              {"hondo": puesto(54, 5, imagen("textures/ui/calvos/hundida", 102, 72, layer=1))},
              {"dibujos@loom.scroll_panel": {"size": [98, 68], **en("top_left", 56, 7), "layer": 2, "$grid_item_template": "pocket_containers.calvos_dibujo"}},
              {"vista": puesto(173, 5, imagen("textures/ui/Banners", 22, 44, layer=2, controls=[{"tela@loom.result_banner_renderer": {"layer": 1, "size": ["100% - 2px", "100% - 2px"]}}]))},
              *resultado("sale", "loom_result_items", c, 172, 53, layer=2, **{"$button_ref": "loom.result_slot_button"})]
    return mesa("rosa", "telar", "Telar", cuerpo, 82, c)


def cortapiedras():
    c = LADO
    cuerpo = [casillero("entra", "stonecutter_input_items", c, 4, 5 + 24, layer=2), {"hondo": puesto(40, 5, imagen("textures/ui/calvos/hundida", 112, 72, layer=1))},
              {"formas@stonecutter.scroll_panel": {"size": [108, 68], **en("top_left", 42, 7), "layer": 2, "$grid_item_template": "pocket_containers.calvos_piedra"}},
              {"flecha": puesto(156, 5 + 36 - 6, imagen("textures/ui/arrow_inactive", 18, 12, layer=3))}, *resultado("sale", "stonecutter_result_items", 32, 180, 5 + 36 - 16, layer=2, **{"$button_ref": "stonecutter.result_slot_button"})]
    return mesa("acero", "cortapiedras", "Cortapiedras", cuerpo, 82, c)


def cartografia():
    c = MENUDO
    cuerpo = [{"rotulo": letra("Nombre", 0, 9, 44, "left")}, {"nombre@cartography.text_edit_control": {"size": [9 * c - 46, 16], **en("top_left", 46, 5), "layer": 3}},
              casillero("mapa", "cartography_input_items", c, 8, 26, layer=2), {"mas": puesto(14, 26 + c + 3, {"type": "panel", "size": [10, 10], "controls": [{"signo@cartography.plus_sign_icon": {"size": [9, 9]}}]})},
              casillero("material", "cartography_additional_items", c, 8, 26 + c + 16, layer=2), {"flecha": puesto(36, 26 + 23, imagen("textures/ui/arrow_inactive", 20, 14, layer=3))},
              {"vista@cartography.map_image_panel": {"size": [60, 60], **en("top_left", 64, 26), "layer": 2}}, {"flecha2": puesto(130, 26 + 23, imagen("textures/ui/arrow_inactive", 20, 14, layer=3))},
              *resultado("sale", "cartography_result_items", 30, 158, 26 + 15, layer=2, **{"$button_ref": "cartography.cartography_output_slot_button"})]
    return mesa("verde", "cartografia", "Mesa de cartografía", cuerpo, 26 + 60 + 5, c)


def herreria():
    c = LADO
    cuerpo = [{"r1": letra("Molde", -4, 16, c + 12)}, {"r2": letra("Pieza", c + 4, 16, c + 12)}, {"r3": letra("Mineral", 2 * c + 12, 16, c + 12)}]
    for i, (nombre, cual, tapa) in enumerate((("molde", "template", "template"), ("pieza", "input", "input"), ("mineral", "material", "material"))):
        cuerpo.append(casillero(nombre, f"smithing_table_{cual}_items", c, 2 + i * (c + 8), 28, layer=2, **{"$cell_overlay_ref": f"smithing_table_2_pocket.{tapa}_overlay_image", "$hover_text_max_width": 500}))
    cuerpo += [{"flecha@smithing_table_2_pocket.crafting_arrow": {"size": [22, 15], **en("top_left", 102, 33), "layer": 3}},
               *resultado("sale", "smithing_table_result_items", c + 4, 130, 26, layer=2, **{"$button_ref": "smithing_table.smithing_table_output_slot_button"}),
               {"retrato": puesto(166, 5, imagen(f"{V}retrato_acero", 50, 72, layer=1))}, {"vista@smithing_table_2_pocket.result_item_preview": {"size": [44, 50], **en("top_left", 172, 16), "layer": 3}}]
    return mesa("acero", "herreria", "Mesa de herrería", cuerpo, 82, c)


def aldeano():
    c = LADO
    cuerpo = [{"experiencia@trade2.exp_progress_bar": {"size": ["100% - 8px", 5], **en("top_middle", 0, 5)}}, {"trato@trade2.item_slots_stack_panel": {"size": [110, "100%cm"], **en("top_middle", 0, 17), "layer": 2}},
              {"botones@trade2_pocket.trade_and_help_buttons": {"size": ["100% - 8px", 24], **en("bottom_middle", 0, -4), "layer": 2}}]
    nombre = {"titulo@trade2.villager_name_label": {**en("left_middle", 33, 0), "color": BLANCA, "size": ["100% - 56px", "default"], "text_alignment": "left", "layer": 2}}
    tratos = {"tratos@trade2.trade_scroll_panel": {"size": ["100% - 8px", "100% - 8px"], "layer": 2, "$toggle_size": ["100%", 32], "$item_renderer_size": [20, 20], "$toggle_content_control": "trade2_pocket.toggle_content"}}
    return mesa("verde", "aldeano", "", cuerpo, 82, c, None, tratos, True, nombre)


def montura():
    c = MENUDO
    cuerpo = [{"equipo@horse_pocket.equip_middle_screen": {**en("top_left", 0, 5), "size": [32, 66], "layer": 2}}, {"retrato": puesto(36, 5, imagen(f"{V}retrato_campo", 48, 66, layer=1))},
              {"caballo@horse_pocket.horse_renderer": {"$size": [26, 26], "$offset": [48, 36], "$visible_binding": "(not #is_camel)", **en("top_left")}}, {"camello@horse_pocket.horse_renderer": {"$size": [18, 18], "$offset": [52, 42], "$visible_binding": "#is_camel", **en("top_left")}},
              {"alforjas": {"type": "panel", "size": [5 * c, 3 * c], **en("top_right", 0, 5), "layer": 2, "bindings": [{"binding_name": "#is_chested", "binding_name_override": "#visible"}], "controls": [
                  {"rejilla": {"type": "grid", "size": [5 * c, 3 * c], **en("top_left"), "collection_name": "container_items", "$item_collection_name": "container_items", "grid_item_template": f"pocket_containers.calvos_casilla_{c}", "grid_dimension_binding": "#inv_grid_dimensions",
                               "bindings": [{"binding_name": "#inv_grid_dimensions"}]}}]}}]
    return mesa("campo", "montura", "$container_title", cuerpo, 3 * c + 10, c)


def fabricador():
    c = LADO
    cerradas = [{f"cerrada_{i}@crafter_pocket.crafter_disabled_slot": {"size": [c, c], **en("top_left", 27 + i % 3 * c, 5 + i // 3 * c), "$pressed_button_name": f"disabled_button{i}", "bindings": [{"binding_name": f"#button_visible{i}", "binding_name_override": "#visible"}]}} for i in range(9)]
    cuerpo = [{"fabrica": {**rejilla("container_items", 3, 3, c), "grid_item_template": "pocket_containers.calvos_hueco_fabricador", **en("top_left", 27, 5), "layer": 2}}, *cerradas,
              {"senal": puesto(112, 5 + 36 - 14, {"type": "image", "size": [28, 28], "layer": 3, "bindings": [{"binding_name": "#redstone_arrow_texture", "binding_name_override": "#texture"}]})},
              {"sale": puesto(152, 5 + 36 - 16, imagen("textures/ui/calvos/hundida", 32, 32, layer=2))}, {"vista@crafter_pocket.output_slot_hover_info": {**en("top_left", 159, 5 + 36 - 9), "layer": 3}}, {"marco": puesto(152, 5 + 36 - 16, imagen(f"{V}salida", 32, 32, layer=12))}]
    return mesa("acero", "fabricador", "Fabricador", cuerpo, 82, c)


#: Por cada ventana: el fichero, el panel que la lleva, lo que el juego pone dentro y se deja sin crear, y la nueva.
MESAS = {
    "horno": ("furnace_screen_pocket", "furnace_panel", ("root_panel", "hotbar_and_panels_stack_panel"), horno), "telar": ("loom_screen_pocket", "loom_panel", ("pocket_hotbar_and_content_panels",), telar),
    "cortapiedras": ("stonecutter_screen_pocket", "stonecutter_panel", ("pocket_hotbar_and_content_panels",), cortapiedras), "cartografia": ("cartography_screen_pocket", "cartography_panel", ("pocket_hotbar_and_content_panels",), cartografia),
    "herreria": ("smithing_table_2_screen_pocket", "smithing_table_panel", ("pocket_hotbar_and_content_panels",), herreria), "aldeano": ("trade_2_screen_pocket", "screen_panel", ("pocket_hotbar_and_content_panels",), aldeano),
    "montura": ("horse_screen_pocket", "horse_panel", ("base_panel",), montura), "fabricador": ("crafter_screen_pocket", "panel", ("header", "bg", "inventory", "container"), fabricador),
}
ESPACIOS = {"furnace_screen_pocket": "furnace_pocket", "loom_screen_pocket": "loom_pocket", "stonecutter_screen_pocket": "stonecutter_pocket", "cartography_screen_pocket": "cartography_pocket", "smithing_table_2_screen_pocket": "smithing_table_2_pocket",
            "trade_2_screen_pocket": "trade2_pocket", "horse_screen_pocket": "horse_pocket", "crafter_screen_pocket": "crafter_pocket", "inventory_screen_pocket": "crafting_pocket"}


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
    todo = "recipe_inventory_screen_content_pocket"
    d["inventory_screen_pocket"] = {todo: pone("$calvos_ventana"), f"{todo}/base_panel/root_panel": {"ignored": True}, f"{todo}/base_panel/hotbar_and_panels": {"ignored": True}, f"{todo}/flying_item_renderer": {"layer": 40},
                                    "crafting_screen_pocket": {"$calvos_ventana": "pocket_containers.calvos_mesa"}, "inventory_screen_pocket": {"$calvos_ventana": "pocket_containers.calvos_propio"}}
    return d
