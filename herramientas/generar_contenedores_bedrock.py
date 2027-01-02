"""El inventario, los cofres, las mesas, los hornos, el yunque y las demás ventanas de Minecraft Bedrock, con el aspecto que tienen en Java.

  python3 herramientas/generar_contenedores_bedrock.py

Allí el juego coloca las casillas, distintas en el móvil y en el ordenador: aquí se cambian sus dibujos y el color de sus letras, con los mismos nombres que usa el juego. Los colores salen de
generar_contenedores.py. Lo que en el juego es un adorno gris (flechas, tubos, pestañas) se pasa a azul desde el original, que visor_bedrock.py baja de las muestras de Mojang.
Se mira con visor_bedrock.py, que también dibuja estas ventanas.
"""
import io
import json
import math
import sys

import numpy as np
from PIL import Image, ImageDraw

import cofres_bedrock as cofres
import mesas_bedrock as mesas
import generar_menus_bedrock as g
import visor_bedrock as visor
from generar_contenedores import ARTE, AZUL, AZUL2, BOTON, CASILLA, CHAPA, HONDO, LINEA, PANEL, TARJETA, VENTANA, al_azul

UI = g.BEDROCK / "textures/ui"
#: El color de las letras, que en el juego son gris oscuro.
LETRA = [0.90, 0.94, 1.0]
#: Los adornos grises del juego, según lo que son: superficies, dibujos, ventanas hundidas y botones.
PESTANAS = (
    "TabLeftBackTopMost TabLeftBack TabLeftBackBottomMost TabLeftFront TabLeftFrontTopMost TabLeftFrontBottomMost TabRightBackTopMost TabRightBack TabRightBackBottomMost TabRightFront "
    "TabRightFrontTopMost TabRightFrontBottomMost TabTopFrontRightMost TabTopBackRightMost TabTopFrontLeftMost TabTopBackLeftMost TabTopFront TabTopBack dialog_background_opaque_overlap_bottom").split()
#: Las mismas con el ratón encima, que en el juego son verdes.
PESTANAS_ENCIMA = [f"{p}Hover" for p in PESTANAS if p.startswith("Tab")]
SUPERFICIES = (
    "background_with_border middle_strip craft_toggle_off craft_toggle_off_hover craft_toggle_on craft_toggle_on_hover furnace_toggle_off furnace_toggle_off_hover furnace_toggle_on furnace_toggle_on_hover effect_background "
    "cell_image_darkgrey recipe_book_item_bg recipe_book_dark_button recipe_book_dark_button_pressed recipe_book_light_button player_preview_border").split()
ADORNOS = (
    "arrow_large arrow arrow_active arrow_inactive arrow_down_large arrow_down_small arrow_dark_left_stretch arrow_dark_right_stretch brewing_arrow_empty brewing_arrow_large_empty brewing_pipes "
    "brewing_pipes_large brewing_fuel_pipes brewing_fuel_pipes_pocket brewing_fuel_bar_empty bubbles_empty bubbles_empty_pocket flame_empty_image anvil-plus smithing-table-plus arrow_down arrow_icon arrow_dark_right "
    "item_seperator").split()
HUNDIDAS = "enchanting_dark_background crafter_item_border disabledButtonNoBorder".split()
#: Las siluetas de lo que va en una casilla vacía, que llevan la casilla dibujada.
SILUETAS = "lapis_image ingot_image lapis".split()
#: Las que se ponen encima de la casilla, sin ella: en un azul más oscuro que el suyo.
ENCIMA = (
    "loom_banner_empty loom_dye_empty loom_pattern_item_empty bottle_empty bottle_empty_pocket brewing_fuel_empty armors_and_tools_slot_overlay armors_slot_overlay smithing_material_slot_overlay "
    "templates_slot_overlay empty_armor_slot_boots empty_armor_slot_chestplate empty_armor_slot_helmet empty_armor_slot_leggings empty_armor_slot_shield empty_horse_slot_armor empty_horse_slot_saddle "
    "empty_llama_slot_carpet empty_nautilus_slot_armor").split()
#: La opacidad de una casilla arriba y abajo, donde va la cantidad: como en Java, más oscura, para que el número blanco se lea (4,5 a 1) en todos los colores.
ARRIBA, ABAJO = 72, 30
#: Cada gris del juego, en blanco o en azul noche y con su opacidad.
B, N = (255, 255, 255), (10, 17, 38)
CRISTAL = ((0, (*N, 230)), (0x37, (*N, 150)), (0x55, (*N, 120)), (0x8B, (*N, 60)), (0xB0, (*B, 0)), (0xC6, (*B, 22)), (0xFF, (*B, 120)))
TRAZO = ((0, (*N, 220)), (0x30, (*N, 150)), (0x37, (*B, 70)), (0x8B, (*B, 140)), (0xC6, (*B, 205)), (0xFF, (*B, 245)))
HUNDIDO = ((0, (*N, 150)), (0x8B, (*N, 130)), (0xC6, (*N, 60)), (0xFF, (*B, 90)))
SOMBRA = ((0, (*N, 140)), (0x60, (*N, 115)), (0xFF, (*N, 80)))
SILUETA = ((0, (*N, 150)), (0x37, (*N, 110)), (0x8B, (*B, 46)), (0xC6, (*B, 70)), (0xFF, (*B, 90)))
PULSADOR = ((0, (*N, 210)), (0x37, (*N, 120)), (0x55, (*B, 20)), (0x8B, (*B, 60)), (0xC6, (*B, 95)), (0xFF, (*B, 170)))
#: Las pestañas: las de detrás, oscuras, y la de delante, del mismo color que la ventana y con su mismo filo, para que no se vea dónde se juntan.
FUNDA = ((0, HONDO), (0x37, (18, 28, 56)), (0x55, (20, 31, 62)), (0x8B, (30, 44, 82)), (0xC4, (41, 64, 110)), (0xC6, PANEL), (0xFF, LINEA))
BOTONES = (
    "button_borderless_light button_borderless_lighthover button_borderless_lightpressed button_borderless_lightpressednohover").split()
#: Los que solo salen dentro de una ventana con objetos.
INTERIORES = (
    "pocket_button_default pocket_button_hover "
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


def recolorear(nombres, rampa, todo=False, pasa=al_azul):
    for n in nombres:
        o = original(n)
        if not o:
            print(f"no está en el juego: {n}", file=sys.stderr)
            continue
        pasa(o[0], rampa, todo).save(UI / f"{n}.png", optimize=True)
        if o[1]:
            (UI / f"{n}.json").write_bytes(o[1])


def pestanas(tema):
    """Las de las ventanas que no son del azul de serie. Ver mesas_bedrock.de_pestanas."""
    t = cofres.tinte(tema)
    mezcla = lambda x: tuple(round(a + (b - a) * x) for a, b in zip(t["hundida"], t["cuerpo"]))
    rampa = ((0, t["hundida"]), (0x55, mezcla(0.1)), (0x8B, mezcla(0.4)), (0xC4, mezcla(0.7)), (0xC6, t["cuerpo"]), (0xFF, t["filo"]))
    for n in mesas.LADOS_PESTANA:
        im, j = original(n)
        al_azul(im, rampa, True).save(UI / f"calvos/v/{n}_{tema}.png", optimize=True)
        (UI / f"calvos/v/{n}_{tema}.json").write_bytes(j)


def al_cristal(im, rampa, todo=False):
    """Como al_azul, pero translúcido: cada gris pasa a un blanco o a un azul noche con su opacidad, y el dibujo toma el color de la ventana donde está."""
    a = np.asarray(im.convert("RGBA")).astype(float)
    alto, bajo = a[..., :3].max(-1), a[..., :3].min(-1)
    gris = (alto - bajo <= 12) | (a[..., 2] == alto) & (abs(a[..., 0] - a[..., 1]) < 24) & (alto - bajo < 90) | todo
    xs = [x for x, _ in rampa]
    canal = lambda c: np.interp(alto, xs, [t[c] for _, t in rampa])
    opaco = canal(3) / 255 * a[..., 3]
    for c in range(3):
        a[..., c] = np.where(gris, canal(c), a[..., c])
    a[..., 3] = np.where(gris, opaco, a[..., 3])
    return Image.fromarray(a.round().astype("uint8"), "RGBA")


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

    def casilla(relleno, borde, fondo=None):
        def pinta(d):
            if fondo:
                g.caja(d, (0, 0, 18, 18), 0, fondo)
            g.caja(d, (0.75, 0.75, 17.25, 17.25), 3, borde)
            g.caja(d, (1.5, 1.5, 16.5, 16.5), 2.4, relleno)
            if relleno == clara[0]:
                # Cada renglón con su opacidad, sin salirse de las esquinas redondas, que miden 2,4.
                k = g.P * g.FINO
                x0, x1, r = round(1.5 * k), round(16.5 * k) - 1, 2.4 * k
                for y in range(x0, x1 + 1):
                    dentro = r - min(y - x0, x1 - y)
                    quita = math.ceil(r - math.sqrt(r * r - dentro * dentro)) if dentro > 0 else 0
                    baja = min(1, max(0, (y / k - 5) / 8))
                    d.line([(x0 + quita, y), (x1 - quita, y)], (*B, round(ARRIBA + (ABAJO - ARRIBA) * baja)))
        return pinta
    clara, apagada = ((*B, ARRIBA), (*B, 120)), ((*N, 90), (*B, 30))
    for n, (relleno, borde) in (("cell_image", clara), ("cell_image_normal", clara), ("cell_image_invert", clara), ("item_cell", clara), ("cell_image_red", ((0xB0, 0x48, 0x50, 170), (0xE8, 0x8A, 0x8A, 150))), ("slot_enabled", clara),
                                ("slot_enabled_pocket", clara), ("slot_disabled", apagada), ("slot_disabled_pocket", apagada)):
        dibujo(n, 18, 18, casilla(relleno, borde), 5)
    for n in ("recipe_back_panel", "recipe_book_pane_bg", "panel_outline"):
        dibujo(n, 24, 24, caja((*N, 105), (*N, 150), 4), 6)
    dibujo("toolbar_background", 24, 24, caja((*FUNDA[3][1], 240), (*B, 90), 5), 7)
    dibujo("calvos/hundida", 4, 4, lambda d: g.caja(d, (0, 0, 4, 4), 0, (*N, 105)), 1)
    dibujo("calvos/tirador", 6, 12, lambda d: g.caja(d, (0.5, 0.5, 5.5, 11.5), 2, LINEA), [3, 3, 3, 3])
    # Entre los pagos del faro, un punto: la raya del juego parece una letra.
    dibujo("beacon_item_seperator_pocket", 5, 18, lambda d: g.caja(d, (1.5, 8, 3.5, 10), 1, (*B, 110)))
    dibujo("calvos/cofre_boton", 18, 18, casilla((*B, 46), (*B, 120)), 5)
    dibujo("calvos/cofre_principal", 18, 18, casilla((*B, 62), (0xFF, 0xD6, 0x6D)), 5)
    # El estandarte del telar, mientras está vacío.
    dibujo("Banners", 8, 8, lambda d: g.caja(d, (0, 0, 8, 8), 0, (*N, 105), (*N, 150)), 2)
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
    # Las letras de los botones que en serie son grises: aquí son azules (BOTONES), también los del menú de pausa.
    boton = {f"$light_button_{como}_text_color": LETRA for como in ("default", "secondary_default", "secondary_hover", "secondary_pressed")}
    g.BEDROCK.joinpath("ui/_global_variables.json").write_text(json.dumps({"$pocket_title_text_color": LETRA, **boton, "$light_button_locked_text_color": [0.55, 0.62, 0.75]}) + "\n")
    # Estos dos rótulos van sobre una ventana clara del juego y usan el mismo color: se quedan en gris.
    gris = {pieza: {"color": [0.3, 0.3, 0.3]} for pieza in ("modal_checkbox_button/header_description_stack_panel/buffer_panel/label", "form_fit_screen_with_title_and_close/panel_content/header/header_content")}
    g.BEDROCK.joinpath("ui/popup_dialog.json").write_text(json.dumps({"namespace": "popup_dialog", **gris}) + "\n")
    for (espacio, fichero), rotulos in ROTULOS.items():
        ruta = g.BEDROCK / f"ui/{fichero}.json"
        ruta.write_text(json.dumps({"namespace": espacio, **{r: {"color": LETRA} for r in rotulos}}) + "\n")
    for (espacio, fichero), cambios in PROPIOS.items():
        ruta = g.BEDROCK / f"ui/{fichero}.json"
        ya = json.loads(ruta.read_text()) if (espacio, fichero) in ROTULOS else {"namespace": espacio}
        ruta.write_text(json.dumps({**ya, **{pieza: {"texture": f"textures/ui/calvos/{dibujo}"} for pieza, dibujo in cambios.items()}}) + "\n")


def poner_cofres():
    sumar("pocket_containers", cofres.moviles())
    for de_cada_uno in (cofres.de_ordenador(), cofres.marcos(), mesas.moviles()):
        for fichero, nuevas in de_cada_uno.items():
            sumar(fichero, nuevas, {**cofres.ESPACIOS, **mesas.ESPACIOS}.get(fichero))


def mapas():
    """El pergamino de la mesa de cartografía, sin la mesa que lleva pintada debajo: se ve sobre el fondo de la ventana."""
    de = lambda cual: np.asarray(original(f"cartography_table_{cual}")[0].convert("RGBA")).copy()
    mesa = de("empty")
    for cual in ("map", "copy", "zoom", "glass"):
        papel = de(cual)
        papel[(papel == mesa).all(axis=2)] = 0
        Image.fromarray(papel).save(UI / f"cartography_table_{cual}.png", optimize=True)
    Image.new("RGBA", (1, 1)).save(UI / "cartography_table_empty.png")


def sumar(fichero, nuevas, espacio=None):
    """Añade piezas a un fichero del paquete, sin perder lo que ya tuviera cada una."""
    ruta = g.BEDROCK / f"ui/{fichero}.json"
    ya = json.loads(ruta.read_text()) if ruta.exists() else {"namespace": espacio}
    for k, v in nuevas.items():
        ya[k] = {**ya.get(k, {}), **v}
    ruta.write_text(json.dumps(ya, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    recolorear(PESTANAS, FUNDA)
    recolorear(PESTANAS_ENCIMA, FUNDA, True)
    for tema in mesas.CON_PESTANAS:
        pestanas(tema)
    recolorear(SUPERFICIES, CRISTAL, pasa=al_cristal)
    recolorear(ADORNOS, TRAZO, pasa=al_cristal)
    recolorear(HUNDIDAS, HUNDIDO, True, al_cristal)
    recolorear(SILUETAS, SILUETA, pasa=al_cristal)
    recolorear(ENCIMA, SOMBRA, True, al_cristal)
    recolorear(INTERIORES, PULSADOR, pasa=al_cristal)
    recolorear(BOTONES, BOTON)
    mapas()
    piezas()
    letras()
    cofres.dibujos()
    poner_cofres()
