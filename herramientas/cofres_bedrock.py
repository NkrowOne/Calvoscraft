"""Las ventanas con objetos de Bedrock: cada tipo con su color y su figura, como en Java, y los cofres de un móvil en una ventana centrada, con lo suyo arriba y el inventario debajo.

Lo usa generar_contenedores_bedrock.py. Los colores son los de cliente/Tinte.java y el reparto, el de cliente/Estacion.java. Las figuras salen de generar_figuras_ventanas.py.
"""
import generar_menus_bedrock as g
import tintes

#: Los temas de estas ventanas, con los nombres de cliente/Tinte.java en minúsculas.
TEMAS = ("azul", "morado", "rosa", "bronce", "verde", "campo", "acero", "carton")
#: La carpeta de sus dibujos, dentro de textures/ui/calvos.
V = "textures/ui/calvos/v/"
LETRA, BLANCA = [0.90, 0.94, 1.0], [0.96, 0.97, 1.0]


def tinte(tema):
    """Los mismos colores que calcula el cliente de Java: si allí cambian, aquí también."""
    return tintes.tinte(tema.upper())


#: Lo que miden, en una ventana de ordenador, la cabecera que lleva pintada y la parte del inventario.
BANDA, INVENTARIO = 17, 93


def dibujos():
    """El marco de las ventanas, en cada color. Las casillas y los adornos son translúcidos: toman el de la suya."""
    blanco = (255, 255, 255)
    for tema in TEMAS:
        t = tinte(tema)

        def marco(alto, banda=0, pie=0):
            """Todo de una pieza: el dibujo se estira solo por el centro, así que la cabecera y la parte del inventario miden siempre lo mismo."""
            def pinta(d):
                g.caja(d, (0, 0, 24, alto), 5, t["hundida"])
                g.caja(d, (1, 1, 23, alto - 1), 4.2, t["filo"])
                g.caja(d, (2, 2, 22, alto - 2), 3.4, t["cuerpo"])
                k = g.P * g.FINO
                mezcla = lambda a, b, x: tuple(round(u + (v - u) * x) for u, v in zip(a, b))
                if banda:
                    g.caja(d, (2, 2, 22, 2 + 8), 3.4, t["cabecera"])
                    n = (banda - 1 - 5) * k
                    for y in range(n):
                        d.line([(2 * k, 5 * k + y), (22 * k - 1, 5 * k + y)], mezcla(t["cabecera"], t["cabecera2"], y / n))
                    d.rectangle([2 * k, (banda - 1) * k, 22 * k - 1, banda * k - 1], t["filo"])
                if pie:
                    g.caja(d, (2, alto - 10, 22, alto - 2), 3.4, t["pie2"])
                    y0, n = (alto - pie + 1) * k, (pie - 1 - 6) * k
                    for y in range(n):
                        d.line([(2 * k, y0 + y), (22 * k - 1, y0 + y)], mezcla(t["pie"], t["pie2"], y / n))
                    d.rectangle([2 * k, (alto - pie) * k, 22 * k - 1, (alto - pie + 1) * k - 1], t["filo"])
            return pinta
        # Ventanas de ordenador: lisa, con el inventario, y con cabecera e inventario. En un móvil, la mitad con el rótulo lleva solo la cabecera.
        g.dibujo(f"v/lisa_{tema}", 24, 24, marco(24), 7)
        g.dibujo(f"v/inventario_{tema}", 24, INVENTARIO + 12, marco(INVENTARIO + 12, pie=INVENTARIO), [7, 7, 7, INVENTARIO])
        g.dibujo(f"v/ventana_{tema}", 24, BANDA + INVENTARIO + 6, marco(BANDA + INVENTARIO + 6, BANDA, INVENTARIO), [7, BANDA, 7, INVENTARIO])
        g.dibujo(f"v/rotulada_{tema}", 24, BANDA + 14, marco(BANDA + 14, BANDA), [7, BANDA, 7, 7])
        # Piezas sueltas: la cabecera redonda por arriba, la parte del inventario redonda por abajo, y el fondo y la banda de las que son rectas.
        g.dibujo(f"v/cabecera_{tema}", 16, 26, lambda d: (g.caja(d, (0, 0, 16, 40), 3.4, blanco)), [5, 5, 5, 2], (t["cabecera"], t["cabecera2"], 1, 0, 26))
        g.dibujo(f"v/pie_{tema}", 16, 48, lambda d: (g.caja(d, (0, -12, 16, 48), 3.4, blanco)), [5, 2, 5, 5], (t["pie"], t["pie2"], 1, 0, 48))
        g.dibujo(f"v/fondo_{tema}", 4, 48, lambda d: g.caja(d, (0, 0, 4, 48), 0, blanco), None, (t["cuerpo"], t["cuerpo2"], 1, 0, 48))
        g.dibujo(f"v/banda_{tema}", 8, 28, lambda d: g.caja(d, (0, 0, 8, 28), 0, blanco), 2, (t["cabecera"], t["cabecera2"], 1, 0, 28))
        g.dibujo(f"v/retrato_{tema}", 24, 48, lambda d: g.caja(d, (0, 0, 24, 48), 2.6, blanco), 4, (t["cabecera"], t["pie2"], 1, 0, 48))
        g.dibujo(f"v/filo_{tema}", 2, 2, lambda d: g.caja(d, (0, 0, 2, 2), 0, t["filo"]))


    def marco_dorado(d):
        g.caja(d, (0, 0, 24, 24), 3.2, (0xE8, 0xB9, 0x4A))
        g.caja(d, (1, 1, 23, 23), 2.4, (0, 0, 0, 0))
    g.dibujo("v/salida", 24, 24, marco_dorado, 5)

    def boton(relleno, borde, baja=0):
        """Translúcido, para que tome el color de su ventana."""
        def pinta(d):
            k = g.P * g.FINO
            d.rounded_rectangle([baja * k, baja * k, (18 - baja) * k - 1, (18 - baja) * k - 1], 3.5 * k, borde)
            d.rounded_rectangle([(baja + 1) * k, (baja + 1) * k, (17 - baja) * k - 1, (17 - baja) * k - 1], 2.5 * k, relleno)
        return pinta
    rojo, oro = (0xC4, 0x4A, 0x52), (0xFF, 0xD6, 0x6D)
    for nombre, como in (("", boton((*blanco, 34), (*blanco, 84))), ("_encima", boton((*blanco, 66), (*blanco, 170))), ("_pulsado", boton((0, 0, 0, 80), (*blanco, 150), 0.5)), ("_cerrado", boton((0, 0, 0, 60), (*blanco, 34))),
                         ("_elegido", boton((*oro, 60), (*oro, 255))), ("_no", boton((*rojo, 96), (*rojo, 190))), ("_no_elegido", boton((*rojo, 130), (*oro, 255)))):
        g.dibujo(f"v/boton{nombre}", 18, 18, como, 5)
    g.dibujo("v/mas", 10, 10, lambda d: (g.caja(d, (4, 1, 6, 9), 1, (*blanco, 190)), g.caja(d, (1, 4, 9, 6), 1, (*blanco, 190))))


en = lambda cual, x=0, y=0: {"anchor_from": cual, "anchor_to": cual, "offset": [x, y]}
imagen = lambda cual, *mide, **mas: {"type": "image", "texture": cual, "size": list(mide), "keep_ratio": False, **mas}
hueco = lambda x, y: {"type": "panel", "size": [x, y]}
#: Lo que llevan en el nombre, sin que se vea, las casillas que no son huecos, como en Botonera.java: cualquiera de ellas, una cerrada, un botón y el botón principal.
ALGUNA, CERRADA, PULSABLE, PRINCIPAL = "§0§", "§0§1", "§0§2", "§0§3"
LADO = 92
#: Lo que se lee del nombre de un botón: detrás van su marca y lo que el juego añade por su cuenta. Como NOMBRE en Botonera.java.
NOMBRE = 30


def nombre_de(coleccion, como, **mas):
    return {"binding_type": "collection", "binding_collection_name": coleccion, "binding_name": "#hover_text", "binding_name_override": como, **mas}


def casilla(c):
    """La de siempre, de c puntos de lado."""
    dentro = max(16, c - 4)
    return {"size": [c, c], "$cell_image_size": [c, c], "$item_renderer_panel_size": [c, c], "$item_renderer_size": [dentro, dentro], "$durability_bar_size": [dentro - 4, 1], "$durability_bar_offset": [0, c // 2 - 5]}


def rejilla(coleccion, columnas, filas, c):
    return {"type": "grid", "size": [columnas * c, filas * c], "grid_dimensions": [columnas, filas], "grid_item_template": f"pocket_containers.calvos_casilla_{c}", "collection_name": coleccion, "$item_collection_name": coleccion}


def paisaje(tema, frase=None):
    """El de su color, a la derecha de la cabecera, sin estirar y a media luz, como en Java. Allí no se cruza con las letras; aquí, detrás de una frase larga, casi se apaga. Los dibujos los pone ventanas_bedrock.py."""
    escena, larga = tinte(tema)["escena"], frase and len(frase) > 22
    return [{"paisaje": {"type": "panel", "size": ["100%", "100% - 1px"], **en("top_left"), "clips_children": True, "layer": 1, "controls": [
        {"escena": imagen(f"textures/ui/calvos/e/{escena}_c", "808%y", "100%", **en("bottom_right", 24), alpha=0.25 if larga else 0.55)}]}}]


def cabecera(tema, figura, titulo, frase=None):
    """@param frase una línea pequeña debajo del nombre: un texto o, si lo escribe el juego, sus datos"""
    sube = -5 if frase else 0
    debajo = [{"frase": {"type": "label", "localize": False, "color": LETRA, "shadow": False, "font_scale_factor": 0.75, "layer": 2, "text_alignment": "left", "size": ["100% - 56px", "default"], "max_size": ["100% - 56px", 9],
                         **en("left_middle", 33, 6), **({"text": frase} if isinstance(frase, str) else frase)}}] if frase else []
    return imagen(f"{V}cabecera_{tema}", "100%", 26, layer=2, controls=[
        *paisaje(tema, frase), {"raya": imagen(f"{V}filo_{tema}", "100%", 1, **en("bottom_left"))},
        {"figura": imagen(figura, 22, 22, **{"keep_ratio": True}, layer=2, **en("left_middle", 5, 0))},
        {"titulo": {"type": "label", "text": titulo, "localize": titulo == "$container_title", "color": BLANCA, "shadow": False, "layer": 2, "text_alignment": "left", "line_padding": 1, "enable_profanity_filter": True,
                    "size": ["100% - 56px", "default"], "max_size": ["100% - 56px", 22], **en("left_middle", 33, sube)}}, *debajo,
        {"cerrar@common.legacy_pocket_close_button": {"layer": 4, "offset": [-4, 4]}}])


def inventario(tema, c):
    """La parte de abajo, igual en todas: «Tu inventario», tres filas y la barra de la mano."""
    return imagen(f"{V}pie_{tema}", "100%", 12 + 4 * c + 4 + 5, layer=1, controls=[
        {"raya": imagen(f"{V}filo_{tema}", "100%", 1, **en("top_left"))},
        {"rotulo": {"type": "label", "text": "Tu inventario", "localize": False, "color": LETRA, "shadow": False, "font_scale_factor": 0.85, "layer": 2, **en("top_left", 5, 3)}},
        {"mochila": {**rejilla("inventory_items", 9, 3, c), **en("bottom_middle", 0, -(c + 4 + 5)), "layer": 2}},
        {"mano": {**rejilla("hotbar_items", 9, 1, c), **en("bottom_middle", 0, -5), "layer": 2}}])


def ventana(tema, figura, titulo, cuerpo, c, lado=None):
    """Centrada, y tan alta como lo que lleva. «cuerpo»: lo que va entre la cabecera y el inventario, de arriba abajo."""
    ancho = 9 * c + 10
    columna = {"type": "stack_panel", "orientation": "vertical", "size": [ancho, "100%c"], "controls": [{"cuerpo": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%c"], "layer": 1, "controls": cuerpo}},
                                                                                                    {"inventario": inventario(tema, c)}]}
    if lado:
        columna = {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", "100%cm"], "controls": [{"izquierda": columna}, {"derecha": lado}]}
    pila = {"type": "stack_panel", "orientation": "vertical", "size": ["100% - 4px", "100%c"], "layer": 1, "controls": [{"cabecera": cabecera(tema, figura, titulo)}, {"resto": columna}]}
    return {"size": [ancho + 4 + (LADO if lado else 0), "100%cm"], "controls": [{"fondo": imagen(f"{V}lisa_{tema}", "100%", "100%cm + 4px", controls=[{"pila": pila}])}]}


def centro(c, alto, **rejilla_):
    """Una rejilla centrada, con aire arriba y abajo."""
    return [{"aire": hueco(0, 5)}, {"casillas": {"type": "panel", "size": ["100%", alto], "controls": [{"rejilla": rejilla_["rejilla"]}]}}, {"aire2": hueco(0, 5)}]


def cofre(filas, columnas, c):
    return centro(c, filas * c, rejilla=rejilla("container_items", columnas, filas, c))


def cofre_grande(tema, figura, titulo, c, filas=6):
    """Mide siempre lo mismo. En las pantallas donde no cabe entero, las filas del cofre se deslizan."""
    abajo = inventario(tema, c)
    alto = 4 + 26 + 8 + filas * c + abajo["size"][1]
    return {"size": [9 * c + 14, alto], "max_size": ["100%", "100%"], "controls": [{"fondo": imagen(f"{V}lisa_{tema}", "100%", "100%", controls=[{"dentro": {"type": "panel", "size": ["100% - 4px", "100% - 4px"], "layer": 1, "controls": [
        {"cabecera": {**cabecera(tema, figura, titulo), **en("top_left")}},
        {"filas@common.scrolling_panel": {"size": [9 * c + 8, f"100% - {26 + 8 + abajo['size'][1]}px"], **en("top_middle", 0, 30), "layer": 1, "$show_background": False, "$allow_scrolling_even_when_content_fits": False, "$scroll_size": [3, "100%"],
                                          "$scroll_bar_left_padding_size": [1, 0], "$scroll_bar_right_padding_size": [0, 0], "$view_port_size": ["100%", "100%"], "$scrolling_content": f"pocket_containers.calvos_filas_{c}"}},
        {"inventario": {**abajo, **en("bottom_left")}}]}}])}]}


def caja(cual, n, c):
    """Una caja del servidor (baúl, mochila o paquete): las filas que no se usan no ocupan sitio, y sus botones van a un lado, con su nombre.

    Los datos van aparte porque una pieza no puede ocultarse con un dato que recibe ella misma. El número de cada pieza solo vale si está justo dentro de la que lleva «collection_name»."""
    pie = n - 9
    datos, filas, botones = [], [], []
    dato = lambda i, como: {como: {"type": "panel", "size": [0, 0], "collection_index": i, "property_bag": {"#nombre": ""}, "bindings": [nombre_de("container_items", "#nombre")]}}
    ver = lambda quien, sin: {"visible": False, "bindings": [{"binding_type": "view", "source_control_name": quien, "source_property_name": f"((#nombre - '{sin}') = #nombre)", "target_property_name": "#visible"}]}
    for f in range(pie // 9):
        quien = f"calvos_{cual}_{n}_{c}_fila_{f}"
        datos.append(dato(f * 9, quien))
        celdas = [{f"hueco_{i}@pocket_containers.calvos_celda_{c}": {"collection_index": f * 9 + i}} for i in range(9)]
        filas.append({f"fila_{f}": {"type": "panel", "size": ["100%", c], **ver(quien, ALGUNA), "controls": [
            {"celdas": {"type": "stack_panel", "orientation": "horizontal", "collection_name": "container_items", "size": [9 * c, c], "controls": celdas}}]}})
    for k in range(6):
        quien = f"calvos_{cual}_{n}_{c}_boton_{k}"
        datos.append(dato(n - 6 + k, quien))
        botones.append({f"boton_{k}": {"type": "panel", "size": [LADO - 8, 29], "collection_index": n - 6 + k, **ver(quien, CERRADA), "controls": [{"uno@pocket_containers.calvos_boton": {}}]}})
    cuerpo = [{"aire": hueco(0, 5)}, {"filas": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%c"], "controls": filas}}, {"aire2": hueco(0, 5)}]
    lado = imagen("textures/ui/calvos/hundida", LADO, 0, inherit_max_sibling_height=True, controls=[
        {"botones": {"type": "stack_panel", "orientation": "vertical", "collection_name": "container_items", "size": [LADO - 8, "100%c"], **en("top_middle", 0, 5), "layer": 2, "controls": botones}}])
    return cuerpo, lado, {"type": "collection_panel", "collection_name": "container_items", "size": [0, 0], "controls": datos}


def piezas():
    """Las casillas de cada tamaño y el botón de las cajas."""
    d = {}
    for c in (18, 20, 22, 24):
        d[f"calvos_casilla_{c}@common.container_item"] = {"$item_collection_name|default": "container_items", **casilla(c)}
        d[f"calvos_celda_{c}"] = {"type": "panel", "size": [c, c], "$item_collection_name": "container_items", "controls": [
            {"dato": {"type": "panel", "size": [0, 0], "property_bag": {"#nombre": ""}, "bindings": [nombre_de("container_items", "#nombre")]}},
            {"vista": {"type": "panel", "size": ["100%", "100%"], "visible": False, "bindings": [
                {"binding_type": "view", "source_control_name": "dato", "resolve_sibling_scope": True, "source_property_name": f"((#nombre - '{ALGUNA}') = #nombre)", "target_property_name": "#visible"}],
                "controls": [{f"casilla@pocket_containers.calvos_casilla_{c}": {}}]}}]}
    ancho, alto = LADO - 8, 26
    si = lambda marca: {"type": "panel", "size": ["100%", "100%"], "visible": False, "bindings": [{"binding_type": "view", "source_control_name": "dato", "resolve_sibling_scope": True,
                                                                                               "source_property_name": f"(not ((#nombre - '{marca}') = #nombre))", "target_property_name": "#visible"}]}
    d["calvos_boton"] = {"type": "panel", "size": [ancho, alto], **en("top_left"), "$item_collection_name": "container_items", "controls": [
        {"dato": {"type": "panel", "size": [0, 0], "property_bag": {"#nombre": ""}, "bindings": [nombre_de("container_items", "#nombre")]}},
        {"corriente": {**si(PULSABLE), "controls": [{"fondo": imagen("textures/ui/calvos/cofre_boton", "100%", "100%")}]}},
        {"principal": {**si(PRINCIPAL), "controls": [{"fondo": imagen("textures/ui/calvos/cofre_principal", "100%", "100%")}]}},
        {"objeto@common.container_item": {"size": [ancho, alto], "layer": 2, "$cell_image_size": [ancho, alto], "$item_renderer_panel_size": [alto, alto], "$item_renderer_size": [18, 18], "$item_renderer_offset": [14 - ancho // 2, 0],
                                          "$background_images": "pocket_containers.calvos_nada", "$stack_count_required": False, "$durability_bar_required": False, "$storage_bar_required": False}},
        {"nombre": {"type": "label", "text": "#text", "localize": False, "color": BLANCA, "shadow": False, "font_scale_factor": 0.75, "layer": 12, "text_alignment": "left", "size": [ancho - 30, "default"],
                    "max_size": [ancho - 30, 20], **en("left_middle", 27, 0), "bindings": [
                        {"binding_type": "view", "source_control_name": "dato", "resolve_sibling_scope": True, "source_property_name": f"('%.{NOMBRE}s' * #nombre)", "target_property_name": "#text"}]}}]}
    d["calvos_nada"] = hueco(0, 0)
    for c in (18, 20):
        d[f"calvos_filas_{c}"] = {"type": "panel", "size": ["100%", 6 * c], "controls": [{"rejilla": rejilla("container_items", 9, 6, c)}]}
    return d


#: Las cajas del servidor que se abren como un cofre: lo que lleva su título (Baul, Mochila y MenuEnvio), su figura y su color.
CAJAS = {"baul": ("Mi ba", "textures/ui/calvos/figura-baul", "morado"), "mochila": ("para llevar contigo", "textures/ui/calvos/figura-perfil", "azul"), "paquete": ("Paquete para", "textures/ui/calvos/figura-paquetes", "carton")}
#: El de ender y el barril no se distinguen de otro cofre más que por el título.
ENDER, BARRIL = ("Ender", "de ender"), ("Barril",)


def lleva(textos, si=True):
    """El juego no opera con «$container_title», pero sí con una copia suya, «$titulo», que tiene que venir de la pieza de fuera: probado en un Bedrock real."""
    resto = "$titulo"
    for t in textos:
        resto = f"({resto} - '{t}')"
    igual = f"({resto} = $titulo)"
    return f"(not {igual})" if si else igual


def solo_si(textos, si=True):
    return {"ignored": lleva(textos, not si)}


#: El lado de las casillas en un móvil, donde se tocan con el dedo, y en un ordenador, como en Java: en un cofre pequeño, en uno grande y en una caja que ocupa uno grande.
MOVIL, ORDENADOR = (24, 20, 22), (18, 18, 18)


def cofres(medidas, sigla):
    """Las ventanas de los cofres y las cajas del servidor. Cuál se ve depende del título: las demás ni se crean."""
    chica, grande, media = medidas
    figura = lambda n: f"{V}figura_{n}"
    propias = [t for t, _, _ in CAJAS.values()]
    titulo = "$container_title"
    d = {}
    for n in (27, 54):
        abre = lambda textos, tema, fig: {**(cofre_grande(tema, fig, titulo, grande) if n == 54 else ventana(tema, fig, titulo, cofre(3, 9, chica), chica)), **textos}
        l = [{"corriente@common.root_panel": abre(solo_si([*propias, *ENDER, *BARRIL], False), "azul", figura("cofre"))}]
        if n == 27:
            l += [{"ender@common.root_panel": abre(solo_si(ENDER), "morado", figura("cofre_ender"))}, {"barril@common.root_panel": abre(solo_si(BARRIL), "azul", figura("barril"))}]
        for cual, (texto, fig, tema) in CAJAS.items():
            c = media if n == 54 else chica
            cuerpo, lado, datos = caja(cual, n, c)
            v = ventana(tema, fig, titulo, cuerpo, c, lado)
            l.append({f"{cual}@common.root_panel": {**v, "controls": [*v["controls"], {"datos": datos}], **solo_si([texto])}})
        d[f"calvos_cofre_{n}{sigla}"] = {"type": "panel", "$titulo": "$container_title", "controls": l}
    for cual, (tema, fig, filas, columnas) in {"shulker": ("morado", "shulker", 3, 9), "barril": ("azul", "barril", 3, 9), "tolva": ("azul", "tolva", 1, 5), "dispensador": ("azul", "dispensador", 3, 3)}.items():
        d[f"calvos_{cual}{sigla}"] = {"type": "panel", "controls": [{"unica@common.root_panel": ventana(tema, figura(fig), titulo, cofre(filas, columnas, chica), chica)}]}
    return d


#: La ventana de cada panel del juego.
PANELES = {"small_chest_panel": "cofre_27", "large_chest_panel": "cofre_54", "ender_chest_panel": "cofre_27", "shulker_box_panel": "shulker", "barrel_panel": "barril", "hopper_panel": "tolva", "dispenser_panel": "dispensador",
           "dropper_panel": "dispensador"}


def pone(*mas):
    return {"modifications": [{"array_name": "controls", "operation": "insert_front", "value": [{"ventana@$calvos_ventana": {"layer": 1}}]}, *({"array_name": "controls", "operation": "insert_back", "value": list(m)} for m in mas)]}


def moviles():
    d = {**piezas(), **cofres(MOVIL, ""), **{panel: {"$calvos_ventana": f"pocket_containers.calvos_{cual}"} for panel, cual in PANELES.items()}}
    d.update({f"panel/{p}": {"ignored": True} for p in ("header", "bg", "inventory", "container")})
    d["panel"] = pone()
    return d


def de_ordenador():
    """Las mismas, con las casillas del tamaño de siempre. Lo que va en la mano y el cursor del mando estaban dentro de la ventana del juego: se ponen otra vez.

    @return lo de cada fichero"""
    suelto = [{"calvos_espera@common.inventory_take_progress_icon_button": {}}, {"calvos_mano@common.inventory_selected_icon_button": {}}, {"calvos_cursor@common.gamepad_cursor_button": {}}]
    vuela = {"calvos_vuela@common.flying_item_renderer": {"layer": 21}}
    chest = cofres(ORDENADOR, "_ordenador")
    for panel in ("small_chest_panel", "large_chest_panel"):
        chest[panel] = {"$calvos_ventana|default": f"chest.calvos_{PANELES[panel]}_ordenador", **pone([*suelto, vuela])}
        chest[f"{panel}/root_panel"] = {"ignored": True}
    for panel in ("shulker_box_panel", "barrel_panel"):
        chest[panel] = {"$calvos_ventana": f"chest.calvos_{PANELES[panel]}_ordenador"}
    redstone = {"panel": pone(suelto), "panel/root_panel": {"ignored": True}}
    for pantalla, cual in (("hopper_screen", "tolva"), ("dispenser_screen", "dispensador"), ("dropper_screen", "dispensador")):
        redstone[pantalla] = {"$calvos_ventana": f"chest.calvos_{cual}_ordenador"}
    return {"chest_screen": chest, "redstone_screen": redstone}


#: Cada ventana del juego: su color, su figura, y por fichero qué pieza lleva el marco y cuál de ellos: «ventana», con cabecera e inventario; «inventario», sin cabecera, donde lo de dentro empieza arriba del todo;
#: «rotulada», la mitad de un móvil que lleva el nombre, y «lisa».
MARCOS = {
    "yunque": ("acero", {"anvil_screen": {"anvil_panel/root_panel/common_panel": "inventario"}}),
    "afiladora": ("acero", {"grindstone_screen": {"grindstone_panel/root_panel/common_panel": "ventana"}}),
    "pociones": ("morado", {"brewing_stand_screen": {"brewing_stand_panel/root_panel/common_panel": "inventario"}}),
    "encantar": ("morado", {"enchanting_screen": {"enchanting_panel/root_panel/common_panel": "inventario"}}),
    "faro": ("morado", {"beacon_screen": {"beacon_panel/root_panel/common_panel": "lisa"}}),
    "herreria": ("acero", {"smithing_table_screen": {"smithing_table_panel/root_panel/common_panel": "inventario"}, "smithing_table_screen_pocket": "cabecera", "smithing_table_2_screen": {"smithing_table_panel/root_panel/common_panel": "inventario"},
                           }),
    "horno": ("bronce", {"furnace_screen": {"right_panel/common_panel": "ventana", "recipe_book_panel/bg": "lisa"}}),
    "telar": ("rosa", {"loom_screen": {"right_panel/common_panel": "ventana", "pattern_book_panel/bg": "lisa"}}),
    "cortapiedras": ("acero", {"stonecutter_screen": {"right_panel/common_panel": "ventana", "stone_book_panel/bg": "lisa"}}),
    "cartografia": ("verde", {"cartography_screen": {"cartography_panel/root_panel/common_panel": "ventana"}}),
    "aldeano": ("verde", {"trade_2_screen": {"right_panel/common_panel": "ventana", "left_panel/bg": "lisa"}}),
    "montura": ("campo", {"horse_screen": {"horse_panel/root_panel/common_panel": "ventana"}}),
    "fabricador": ("acero", {"redstone_screen": {"panel_crafter/root_panel/common_panel": "ventana"}}),
}
#: El espacio de nombres de cada fichero que el paquete no traía todavía.
ESPACIOS = {"book_screen": "book", "cartography_screen_pocket": "cartography_pocket", "loom_screen_pocket": "loom_pocket", "stonecutter_screen_pocket": "stonecutter_pocket", "trade_2_screen_pocket": "trade2_pocket", "horse_screen": "horse", "horse_screen_pocket": "horse_pocket",
            "anvil_screen_pocket": "anvil_pocket", "brewing_stand_screen_pocket": "brewing_stand_pocket", "beacon_screen": "beacon", "furnace_screen_pocket": "furnace_pocket"}


def marcos():
    """@return lo de cada fichero, para todas las ventanas que no son cofres"""
    fig = lambda n, lado, **mas: {"calvos_figura": imagen(f"{V}figura_{n}", lado, lado, **{"keep_ratio": True}, **mas)}
    añade = lambda *l: {"modifications": [{"array_name": "controls", "operation": "insert_back", "value": list(l)}]}
    d = {"ui_common": {f"calvos_{forma}_{tema}@common.dialog_background_common": {"texture": f"{V}{forma}_{tema}"} for tema in TEMAS for forma in ("lisa", "inventario", "ventana", "rotulada")}}
    for figura, (tema, ficheros) in MARCOS.items():
        for fichero, partes in ficheros.items():
            f = d.setdefault(fichero, {})
            if partes == "cabecera":
                # Las que en un móvil ya van centradas: se redondean y llevan su figura en la cabecera.
                f["background_image"] = {"texture": f"{V}lisa_{tema}"}
                f["header/header_background"] = {"texture": f"{V}cabecera_{tema}", "size": ["100% - 4px", "100% - 2px"], **en("bottom_middle")}
                f["header"] = añade(fig(figura, 22, layer=3, **en("left_middle", 8, 1)))
                continue
            for pieza, forma in partes.items():
                f[pieza] = {"$dialog_background": f"common.calvos_{forma}_{tema}"}
                # En la afiladora el nombre llena la cabecera.
                if forma == "ventana" and figura != "afiladora":
                    f[pieza.rsplit("/", 1)[0]] = añade(fig(figura, 14, layer=6, **en("top_left", 5, 2)))
    d["horse_screen"]["horse_panel/root_panel/horse_section_label"] = {"offset": [22, 5]}
    # Lo que en español es más largo que en inglés: el nombre del yunque quedaba debajo del aspa y el de la afiladora, sobre la raya de la cabecera. El aspa de la mesa de encantamientos era la mitad que las demás.
    d["anvil_screen"]["title_label"] = {"offset": [-8, 3]}
    d["grindstone_screen"]["top_half_panel/title_label"] = {"offset": [4, -1]}
    d["enchanting_screen"]["enchanting_panel"] = {"$close_button_panel_size": [13, 13]}
    # El juego pinta de negro el aspa de los libros y de los atriles: con la nuestra quedaba un cuadrado negro.
    d["book_screen"] = {"close_button_default": {"color": [1, 1, 1]}}
    # Los tratos de un aldeano: translúcidos, en rojo los que no se pueden pagar y con el borde dorado el elegido.
    de = lambda *l: {f"${para}": f"{V}boton{cual}" for para, cual in l}
    d["trade_2_screen"].update({
        "trade_toggle": {**de(("default_texture", ""), ("pressed_texture", "_encima"), ("hover_texture", "_elegido"), ("pressed_no_hover_texture", "_elegido"), ("locked_texture", "_cerrado")), "$default_border_visible": False, "$hover_border_visible": False},
        "trade_toggle_unchecked/toggle_checked_red": {"$new_ui_button_texture": f"{V}boton_no"}, "trade_toggle_checked/toggle_checked_red": {"$new_ui_button_texture": f"{V}boton_no_elegido"},
        "trade_button": {**de(("default_button_texture", ""), ("hover_button_texture", "_encima"), ("pressed_button_texture", "_pulsado"), ("locked_button_texture", "_cerrado")), "$border_visible": False,
                         "$default_text_color": LETRA, "$hover_text_color": LETRA, "$pressed_text_color": LETRA, "$locked_text_color": [1, 1, 1, 0.45]},
    })
    return d
