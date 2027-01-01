"""El inventario, los cofres, las mesas, los hornos, el yunque y las demás ventanas de Minecraft Bedrock, con el aspecto que tienen en Java.

  python3 herramientas/generar_contenedores_bedrock.py

Allí el juego coloca las casillas, distintas en el móvil y en el ordenador: aquí se cambian sus dibujos y el color de sus letras, con los mismos nombres que usa el juego. Los colores salen de
generar_contenedores.py. Lo que en el juego es un adorno gris (flechas, tubos, pestañas) se pasa a azul desde el original, que visor_bedrock.py baja de las muestras de Mojang.
Se mira con visor_bedrock.py, que también dibuja estas ventanas.
"""
import io
import json
import sys

from PIL import Image, ImageDraw

import generar_menus_bedrock as g
import visor_bedrock as visor
from generar_contenedores import ARTE, AZUL, AZUL2, BOTON, CASILLA, CHAPA, HONDO, LINEA, PANEL, TARJETA, VENTANA, al_azul

UI = g.BEDROCK / "textures/ui"
#: El color de las letras, que en el juego son gris oscuro.
LETRA = [0.90, 0.94, 1.0]
#: Los adornos grises del juego, según lo que son: superficies, dibujos, ventanas hundidas y botones.
SUPERFICIES = (
    "TabLeftBackTopMost TabLeftBack TabLeftBackBottomMost TabLeftFront TabLeftFrontTopMost TabLeftFrontBottomMost TabRightBackTopMost TabRightBack TabRightBackBottomMost TabRightFront "
    "TabRightFrontTopMost TabRightFrontBottomMost TabTopFrontRightMost TabTopBackRightMost TabTopFrontLeftMost TabTopBackLeftMost TabTopFront TabTopBack background_with_border middle_strip "
    "craft_toggle_off craft_toggle_off_hover craft_toggle_on craft_toggle_on_hover furnace_toggle_off furnace_toggle_off_hover furnace_toggle_on furnace_toggle_on_hover effect_background "
    "cell_image_darkgrey recipe_book_item_bg recipe_book_dark_button recipe_book_dark_button_pressed recipe_book_light_button player_preview_border dialog_background_opaque_overlap_bottom").split()
ADORNOS = (
    "arrow_large arrow arrow_active arrow_inactive arrow_down_large arrow_down_small arrow_dark_left_stretch arrow_dark_right_stretch brewing_arrow_empty brewing_arrow_large_empty brewing_pipes "
    "brewing_pipes_large brewing_fuel_pipes brewing_fuel_pipes_pocket brewing_fuel_bar_empty bubbles_empty bubbles_empty_pocket flame_empty_image anvil-plus smithing-table-plus arrow_down arrow_icon arrow_dark_right "
    "item_seperator beacon_item_seperator_pocket").split()
HUNDIDAS = "enchanting_dark_background crafter_item_border disabledButtonNoBorder".split()
#: Las siluetas de lo que va en una casilla vacía, que llevan la casilla dibujada.
SILUETAS = "lapis_image ingot_image lapis".split()
#: Las que se ponen encima de la casilla, sin ella: en un azul más oscuro que el suyo.
ENCIMA = (
    "loom_banner_empty loom_dye_empty loom_pattern_item_empty bottle_empty bottle_empty_pocket brewing_fuel_empty armors_and_tools_slot_overlay armors_slot_overlay smithing_material_slot_overlay "
    "templates_slot_overlay empty_armor_slot_boots empty_armor_slot_chestplate empty_armor_slot_helmet empty_armor_slot_leggings empty_armor_slot_shield empty_horse_slot_armor empty_horse_slot_saddle "
    "empty_llama_slot_carpet empty_nautilus_slot_armor").split()
SOMBRA = ((0, (34, 54, 94)), (0x60, (44, 68, 114)), (0xFF, (64, 92, 146)))
SILUETA = ((0, HONDO), (0x37, (50, 72, 115)), (0x8B, CASILLA), (0xC6, (120, 148, 200)), (0xFF, LINEA))
BOTONES = (
    "button_borderless_light button_borderless_lighthover button_borderless_lightpressed button_borderless_lightpressednohover pocket_button_default pocket_button_hover "
    "pocket_button_pressed recipe_book_button_borderless_lightpressednohover recipe_book_button_borderless_light recipe_book_button_borderless_lighthover beacon_button_default beacon_button_locked "
    "beacon_button_pressed beacon_default_button_pocket beacon_selected_button_pocket").split()
#: Por espacio de nombres y fichero, cómo se llama el rótulo que lleva el color de los diálogos del juego, que también usan otras: se cambia uno a uno.
ROTULOS = {
    ("common", "ui_common"): ["section_heading_label"],
    ("chest", "chest_screen"): ["chest_label"],
    ("pocket_containers", "pocket_containers"): ["pocket_inventory_panel/header/label_row/label"],
    ("crafting", "inventory_screen"): ["creative_label", "crafting_label", "inventory_label"],
    ("crafting_pocket", "inventory_screen_pocket"): ["output_grid_and_label/recipe_item_label", "pocket_armor_tab_content/label_and_renderer/label_panel/armor_label"],
    ("furnace", "furnace_screen"): ["tab_label", "furnace_label"],
    ("anvil", "anvil_screen"): ["generic_label"],
    ("brewing_stand", "brewing_stand_screen"): ["brewing_label"],
    ("enchanting", "enchanting_screen"): ["enchanting_label"],
    ("enchanting_pocket", "enchanting_screen_pocket"): ["header/panel/title_label"],
    ("beacon_pocket", "beacon_screen_pocket"): ["header/panel/title_label"],
    ("grindstone", "grindstone_screen"): ["title_label"],
    ("grindstone_pocket", "grindstone_screen_pocket"): ["repair_title_label"],
    ("loom", "loom_screen"): ["loom_label"],
    ("stonecutter", "stonecutter_screen"): ["stonecutter_label"],
    ("cartography", "cartography_screen"): ["title_label", "text_box_panel/map_name_label", "output_description_label"],
    ("smithing_table", "smithing_table_screen"): ["upgrade_label"],
    ("smithing_table_pocket", "smithing_table_screen_pocket"): ["upgrade_label"],
    ("smithing_table_2", "smithing_table_2_screen"): ["upgrade_label"],
    ("smithing_table_2_pocket", "smithing_table_2_screen_pocket"): ["upgrade_label"],
    ("trade2", "trade_2_screen"): ["villager_name_label"],
    ("trade_pocket", "trade_screen_pocket"): ["result_item_panel/output_item_name"],
    ("redstone", "redstone_screen"): ["item_dropper_label"],
    ("virtual_container", "virtual_container_screen"): ["container_label"],
    ("data_driven_container", "data_driven_container_screen"): ["container_label"],
}

#: Lo que el juego pinta con dibujos que ya tiene cargados antes de recibir el paquete, y por eso no cambian al sustituirlos: el fondo de las casillas que se deslizan, sus barras y la raya que divide el
#: fabricador. Se le da otro dibujo, con nombre propio.
PROPIOS = {
    ("common", "ui_common"): {"scroll_indent_image": "hundida", "scroll_box_indent": "hundida", "scrollbar_box_image": "tirador", "touch_scrollbar_box_image": "tirador", "new_touch_scrollbar_box_image": "tirador",
                              "container_touch_scrollbar_box_image": "tirador"},
    ("common-classic", "ui_common_classic"): {"button_state_default": "tirador"},
    ("crafter_pocket", "crafter_screen_pocket"): {"right_screen_background": "hundida"},
}


def original(nombre):
    """El dibujo del juego y lo que dice de él, o None."""
    for ext in (".png", ".tga"):
        datos = visor.bajar(f"textures/ui/{nombre}{ext}")
        if datos:
            j = visor.bajar(f"textures/ui/{nombre}.json")
            return Image.open(io.BytesIO(datos)).convert("RGBA"), j
    return None


def recolorear(nombres, rampa, todo=False):
    for n in nombres:
        o = original(n)
        if not o:
            print(f"no está en el juego: {n}", file=sys.stderr)
            continue
        al_azul(o[0], rampa, todo).save(UI / f"{n}.png", optimize=True)
        if o[1]:
            (UI / f"{n}.json").write_bytes(o[1])


def caja(relleno, borde=None, radio=3, ancho=24, alto=24, baja=0):
    return lambda d: g.caja(d, (baja, baja, ancho - baja, alto - baja), radio, relleno, borde)


def piezas():
    """Las que se ven en todas las ventanas, dibujadas de nuevo."""
    dibujo = lambda n, *a: g.dibujo(f"../{n}", *a)
    blanco = (255, 255, 255)

    def ventana(d):
        g.caja(d, (0, 0, 24, 24), 5, HONDO)
        g.caja(d, (1, 1, 23, 23), 4.2, LINEA)
        g.caja(d, (2, 2, 22, 22), 3.4, PANEL)
    dibujo("dialog_background_opaque", 24, 24, ventana, 7)
    dibujo("background_panel", 24, 24, caja(PANEL, radio=0), 4)
    for n in ("header_bar", "header_bar_2"):
        dibujo(n, 8, 24, lambda d: g.caja(d, (0, 0, 8, 24), 0, blanco), 2, (AZUL, AZUL2, 1, 0, 24))

    def casilla(relleno, borde):
        def pinta(d):
            g.caja(d, (0, 0, 18, 18), 0, TARJETA)
            g.caja(d, (0.75, 0.75, 17.25, 17.25), 3, borde)
            g.caja(d, (1.5, 1.5, 16.5, 16.5), 2.4, relleno)
        return pinta
    filo = tuple(round(a * 0.62) for a in CASILLA)
    for n, relleno, borde in (("cell_image", CASILLA, filo), ("cell_image_normal", CASILLA, filo), ("cell_image_invert", CASILLA, filo), ("item_cell", CASILLA, filo), ("cell_image_red", (0x9E, 0x46, 0x50), (0x5E, 0x22, 0x2C)),
                              ("slot_enabled", CASILLA, filo), ("slot_enabled_pocket", CASILLA, filo), ("slot_disabled", HONDO, filo), ("slot_disabled_pocket", HONDO, filo)):
        dibujo(n, 18, 18, casilla(relleno, borde), 5)
    for n in ("recipe_back_panel", "recipe_book_pane_bg", "panel_outline"):
        dibujo(n, 24, 24, caja(TARJETA, HONDO, 4), 6)
    dibujo("toolbar_background", 24, 24, caja(TARJETA, LINEA, 5), 7)
    dibujo("calvos/hundida", 4, 4, lambda d: g.caja(d, (0, 0, 4, 4), 0, TARJETA), 1)
    dibujo("calvos/tirador", 6, 12, lambda d: g.caja(d, (0.5, 0.5, 5.5, 11.5), 2, LINEA), [3, 3, 3, 3])
    dibujo("calvos/cofre_boton", 18, 18, casilla(AZUL2, LINEA), 5)
    dibujo("calvos/cofre_principal", 18, 18, casilla(AZUL, (0xFF, 0xD6, 0x6D)), 5)
    # El estandarte del telar, mientras está vacío.
    dibujo("Banners", 8, 8, lambda d: g.caja(d, (0, 0, 8, 8), 0, TARJETA, HONDO), 2)
    dibujo("recipe_book_red_button", 18, 18, casilla((0x9E, 0x46, 0x50), (0x5E, 0x22, 0x2C)), 5)

    def aspa(fondo):
        def pinta(d):
            k = g.P * g.FINO
            if fondo:
                g.caja(d, (0.5, 0.5, 17.5, 17.5), 4.5, fondo)
            for a, b in (((6, 6), (12, 12)), ((12, 6), (6, 12))):
                d.line([(a[0] * k, a[1] * k), (b[0] * k, b[1] * k)], blanco, round(1.7 * k))
                for x, y in (a, b):
                    d.ellipse([(x - .85) * k, (y - .85) * k, (x + .85) * k, (y + .85) * k], blanco)
        return pinta
    for base in ("close_button_default", "close_button_default_light", "close_button_default_compact", "legacy_pocket_close_button_default"):
        dibujo(base, 18, 18, aspa(HONDO))
    for base in ("close_button_hover", "close_button_hover_light", "close_button_hover_compact", "legacy_pocket_close_button_hover"):
        dibujo(base, 18, 18, aspa(AZUL))
    for base in ("close_button_pressed", "close_button_pressed_light", "close_button_pressed_compact", "legacy_pocket_close_button_pressed"):
        dibujo(base, 18, 18, aspa(AZUL2))


def letras():
    """Los rótulos, en claro. Cada espacio de nombres está en un fichero del juego, y lo del paquete se le suma."""
    g.BEDROCK.joinpath("ui/_global_variables.json").write_text(json.dumps({"$pocket_title_text_color": LETRA}) + "\n")
    for (espacio, fichero), rotulos in ROTULOS.items():
        ruta = g.BEDROCK / f"ui/{fichero}.json"
        ruta.write_text(json.dumps({"namespace": espacio, **{r: {"color": LETRA} for r in rotulos}}) + "\n")
    for (espacio, fichero), cambios in PROPIOS.items():
        ruta = g.BEDROCK / f"ui/{fichero}.json"
        ya = json.loads(ruta.read_text()) if (espacio, fichero) in ROTULOS else {"namespace": espacio}
        ruta.write_text(json.dumps({**ya, **{pieza: {"texture": f"textures/ui/calvos/{dibujo}"} for pieza, dibujo in cambios.items()}}) + "\n")


#: Las cajas del servidor que se abren como un cofre: lo que lleva su título (Baul, Mochila y MenuEnvio), su figura y el color de su menú, como en juego/Titulos.java.
CAJAS = {"baul": ("Mi ba", "baul", "7A4BB4"), "mochila": ("para llevar contigo", "perfil", "2F65AE"), "paquete": ("Paquete para", "paquetes", "A8703A")}


def es_caja(texto):
    """El juego no opera con «$container_title», pero sí con una copia suya: probado en un Bedrock real."""
    return f"(not (($titulo - '{texto}') = $titulo))"


def cajas():
    """Su cabecera, con figura y color, encima de la del cofre. Se reconocen por el título: si el juego no lo reconociera, se vería la ventana de un cofre, con su título.

    El nombre y la frase son los dos renglones del título. Dentro va otra vez el aspa, porque la cabecera tapa la del juego.
    """
    en = lambda cual, x=0, y=0: {"anchor_from": cual, "anchor_to": cual, "offset": [x, y]}
    titulo = {"type": "label", "text": "$container_title", "localize": False, "color": [0.96, 0.97, 1.0], "shadow": False, "layer": 2, "text_alignment": "left", "line_padding": 1, "enable_profanity_filter": False}

    def cabecera(cual, movil):
        texto, figura, color = CAJAS[cual]
        imagen = {"type": "image", "texture": f"textures/ui/calvos/figura-{figura}", "keep_ratio": True, "layer": 3}
        if movil:
            return {"type": "image", "texture": f"textures/ui/calvos/banda_{color}", "size": ["100%", 27], **en("top_left"), "layer": 8, "$titulo": "$container_title", "visible": es_caja(texto), "controls": [
                {"inventario": {"type": "panel", "size": ["50%", "100%"], **en("top_left"), "controls": [{"letras@pocket_containers.generic_label": {"text": "chestScreen.header.player", "localize": True}}]}},
                {"caja": {"type": "panel", "size": ["50%", "100%"], **en("top_right"), "controls": [
                    {"figura": {**imagen, "size": [24, 24], **en("left_middle", 28, 0)}}, {"titulo": {**titulo, "font_scale_factor": 0.9, "size": ["100% - 86px", "default"], "max_size": ["100% - 86px", 21], **en("left_middle", 58, 0)}}]}},
                {"cerrar@common.legacy_pocket_close_button": {"layer": 4}}]}
        return {"type": "image", "texture": f"textures/ui/calvos/cabecera_{color}", "size": ["100%", 38], **en("top_left", 0, -18), "layer": 8, "$titulo": "$container_title", "visible": es_caja(texto), "controls": [
            {"figura": {**imagen, "size": [32, 32], **en("left_middle", 7, 0)}},
            {"titulo": {**titulo, "font_scale_factor": 0.9, "size": ["100% - 68px", "default"], "max_size": ["100% - 68px", 32], **en("left_middle", 45, 0)}},
            {"cerrar@common.close_button": {"layer": 4, **en("top_right", -4, 4)}}]}
    return {f"calvos_{cual}{'_movil' if movil else ''}": cabecera(cual, movil) for cual in CAJAS for movil in (False, True)}


#: Lo que llevan en el nombre, sin que se vea, las casillas que no son huecos, como en Botonera.java: cualquiera de ellas, una cerrada, un botón y el botón principal.
ALGUNA, CERRADA, PULSABLE, PRINCIPAL = "§0§", "§0§1", "§0§2", "§0§3"
#: Los botones del pie en un móvil, por filas y de arriba abajo: cuál de las seis últimas casillas es cada uno, como en Baul.java, Mochila.java y MenuEnvio.java.
PIES = {"baul": ((3, 4), (0, 1, 2)), "mochila": ((0, 1), (2, 3)), "paquete": ((0, 1),)}


def botones():
    """Las casillas que no son huecos. Bedrock solo tiene cofres de 27 y de 54: las que sobran se tapan.

    En un móvil, los botones se dibujan al pie y con su nombre, porque no hay ratón que lo enseñe; son las mismas casillas, colocadas en otro sitio. En un ordenador se quedan en la suya, resaltada.
    """
    ui = "textures/ui/calvos/"
    en = lambda cual, x=0, y=0: {"anchor_from": cual, "anchor_to": cual, "offset": [x, y]}
    nombre = lambda como: {"binding_type": "collection", "binding_collection_name": "$item_collection_name", "binding_name": "#hover_text", "binding_name_override": como}
    dato = {"dato": {"type": "panel", "size": [0, 0], "property_bag": {"#nombre": ""}, "bindings": [nombre("#nombre")]}}
    si = lambda marca: {"visible": False, "bindings": [{"binding_type": "view", "source_control_name": "dato", "resolve_sibling_scope": True,
                                                       "source_property_name": f"(not ((#nombre - '{marca}') = #nombre))", "target_property_name": "#visible"}]}
    dibujo = lambda cual, marca, capa: {"type": "image", "texture": ui + cual, "size": ["100%", "100%"], "layer": capa, **si(marca)}
    resalte = [{"boton": dibujo("cofre_boton", PULSABLE, 2)}, {"principal": dibujo("cofre_principal", PRINCIPAL, 2)}]
    casilla = {"$background_images": "chest.calvos_fondo"}
    piezas = {
        "calvos_fondo": {"type": "panel", "controls": [dato, {"casilla@common.cell_image_panel": {}}, *resalte]},
        "calvos_fondo_boton": {"type": "panel", "controls": [dato, *resalte]},
        "calvos_tapa": {"type": "panel", "controls": [dato, {"tapa": dibujo("hundida", CERRADA, 40)}]},
        "calvos_tapa_movil": {"type": "panel", "controls": [dato, {"tapa": dibujo("hundida", ALGUNA, 40)}]},
        "chest_grid_item": {**casilla, "$cell_overlay_ref": "chest.calvos_tapa"},
    }
    alto, entre, total = 28, 3, 190

    def plaza(n, k, ancho, x, y):
        """El botón k de un cofre de n casillas. Solo se ve si en la suya hay un botón: así están a la vez los de 27 y los de 54."""
        boton = {"objeto@common.container_item": {
            "size": [ancho, alto], "$item_collection_name": "container_items", "$cell_image_size": [ancho, alto], "$item_renderer_panel_size": [alto, alto], "$item_renderer_size": [18, 18],
            "$item_renderer_offset": [14 - ancho // 2, 0], "$background_images": "chest.calvos_fondo_boton", "$stack_count_required": False, "$durability_bar_required": False, "$storage_bar_required": False}}
        rotulo = {"nombre": {"type": "label", "text": "#text", "localize": False, "color": [0.96, 0.97, 1.0], "shadow": False, "font_scale_factor": 0.75, "layer": 12, "text_alignment": "left",
                             "size": [ancho - 30, "default"], "max_size": [ancho - 30, 20], **en("left_middle", 27, 0), "bindings": [nombre("#text")]}}
        return {f"plaza_{n}_{k}": {"type": "panel", "size": [ancho, alto], **en("top_left", x, y), "collection_index": n - 6 + k, "$item_collection_name": "container_items", "controls": [
            dato, {"con_boton": {"type": "panel", "size": ["100%", "100%"], **si(PULSABLE), "controls": [boton, rotulo]}}, {"con_principal": {"type": "panel", "size": ["100%", "100%"], **si(PRINCIPAL), "controls": [boton, rotulo]}}]}}

    for cual, filas in PIES.items():
        plazas = []
        for f, fila in enumerate(filas):
            ancho = (total - entre * (len(fila) - 1)) // len(fila)
            plazas += [plaza(n, k, ancho, c * (ancho + entre), entre + f * (alto + entre)) for c, k in enumerate(fila) for n in (27, 54)]
        mide = entre + len(filas) * (alto + entre)
        piezas[f"calvos_pie_{cual}"] = {"type": "panel", "size": ["50%", "100% - 27px"], **en("bottom_right"), "layer": 50, "$titulo": "$container_title", "visible": es_caja(CAJAS[cual][0]), "controls": [
            {"hueco": {"type": "panel", "size": ["80%", "95%"], "controls": [{"pie": {"type": "image", "texture": ui + "hundida", "size": ["100%", mide], **en("bottom_middle"), "controls": [
                {"plazas": {"type": "collection_panel", "collection_name": "container_items", "size": [total, mide], "layer": 2, "controls": plazas}}]}}]}}]}
    return piezas


def poner_cajas():
    detras = lambda movil: {"modifications": [{"array_name": "controls", "operation": "insert_back", "value": [{f"{cual}@chest.calvos_{cual}{'_movil' if movil else ''}": {}} for cual in CAJAS]}]}
    de_pie = {"modifications": [{"array_name": "controls", "operation": "insert_back", "value": [{f"pie_{cual}@chest.calvos_pie_{cual}": {}} for cual in PIES]}]}
    movil = {"calvos_casilla@common.pocket_ui_container_item": {"$background_images": "chest.calvos_fondo", "$cell_overlay_ref": "chest.calvos_tapa_movil"},
             "inventory_grid": {"grid_item_template": "pocket_containers.calvos_casilla"}, "header_area": detras(True), "panel": de_pie}
    for fichero, nuevas in (("chest_screen", {**cajas(), **botones(), "small_chest_panel/root_panel": detras(False), "large_chest_panel/root_panel": detras(False)}), ("pocket_containers", movil)):
        ruta = g.BEDROCK / f"ui/{fichero}.json"
        ruta.write_text(json.dumps({**json.loads(ruta.read_text()), **nuevas}, ensure_ascii=False) + "\n")
    blanco = (255, 255, 255)
    mezcla = lambda a, b, k: tuple(round(x + (y - x) * k) for x, y in zip(a, b))
    for _, _, c in CAJAS.values():
        color = tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))
        g.dibujo(f"banda_{c}", 8, 27, lambda d: g.caja(d, (0, 0, 8, 27), 0, blanco), 2, (mezcla(color, blanco, 0.06), mezcla(color, (0, 0, 0), 0.32), 1, 0, 27))


if __name__ == "__main__":
    recolorear(SUPERFICIES, CHAPA)
    recolorear(ADORNOS, ARTE)
    recolorear(HUNDIDAS, VENTANA, True)
    recolorear(SILUETAS, SILUETA)
    recolorear(ENCIMA, SOMBRA, True)
    recolorear(BOTONES, BOTON)
    piezas()
    letras()
    poner_cajas()
