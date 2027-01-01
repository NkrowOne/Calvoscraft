#!/usr/bin/env python3
"""Las tarjetas de aviso de Bedrock, con el aspecto de las de Java (cliente/Tarjetas.java): azul para lo que se contesta y dorada para lo que solo informa.

Son piezas de hud_screen.json, que escribe generar_mapa_bedrock.py: ejecutar ese. Lo que dicen lo manda juego/AvisosBedrock.java en un solo texto, por el canal de los
consejos (TIP), que el paquete de Geyser usa también para el indicador de ataque: se distingue por cómo empieza. Cada campo ocupa siempre los mismos bytes.
Los campos, sus medidas y las figuras se leen de ese archivo: aquí no se repiten.
"""
import re

from PIL import Image

from generar_menus_bedrock import AZUL, AZUL2, BEDROCK, BLANCO, FINO, HONDO, P, PANEL, PANEL2, RAIZ, caja, dibujo

MANDA = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/AvisosBedrock.java").read_text()
MINIATURAS = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui/titulo"
PREFIJO = re.search(r'PREFIJO = "([^"]+)"', MANDA)[1]
CAMPOS = {nombre: int(mide) for nombre, mide in re.findall(r"\b([A-Z_]+)\((\d+)\)", re.search(r"enum Campo \{(.*?);", MANDA, re.S)[1])}
FIGURAS = re.findall(r'"(\w+)"', re.search(r"FIGURAS = Set\.of\((.*?)\);", MANDA, re.S)[1])
#: En puntos del juego. ARRIBA deja libre la fila del hambre, que en un móvil está en esa esquina; EFECTOS, los iconos de las pociones.
ANCHO, MARGEN, DIBUJO, ARRIBA, EFECTOS = 212, 7, 32, 14, 26
#: Lo que bajan las tarjetas con cada barra de jefe: en una pantalla estrecha llegan hasta esta esquina.
BARRAS = 32, 25, 25
#: Los colores de cliente/Tarjetas.java que no están en los menús.
ORO, ORO2, BRILLO = (0xF8, 0xD0, 0x6A), (0xE5, 0xA6, 0x30), (0xFF, 0xF3, 0xC4)
MARINO = {"titulo": BLANCO, "texto": (0xB4, 0xC1, 0xDC), "apartado": (0xC9, 0xDB, 0xF5), "pie": (0xFF, 0xE0, 0x8A), "linea": (0x2B, 0x3C, 0x66)}
DORADO = {"titulo": (0x2B, 0x1B, 0x04), "texto": (0x55, 0x3A, 0x0A), "apartado": (0x55, 0x3A, 0x0A), "pie": (0x2B, 0x1B, 0x04), "linea": (0xB9, 0x82, 0x22)}


def dibujos():
    blanco = (255, 255, 255)
    # El degradado tiñe el dibujo entero: el borde se pinta aparte y se le pone encima.
    for nombre, tinte, borde in (("aviso", (PANEL, PANEL2, 1, 8, 24), (*AZUL, 255)), ("aviso_oro", (ORO, ORO2, 1, 8, 24), (*BRILLO, 255))):
        def marco(d, borde=borde):
            caja(d, (0, 0, 24, 32), 6, borde)
            k = P * FINO
            d.rounded_rectangle((k, k, 23 * k - 1, 31 * k - 1), 5 * k, (0, 0, 0, 0))
        ruta = BEDROCK / f"textures/ui/calvos/{nombre}.png"
        dibujo(nombre, 24, 32, marco)
        encima = Image.open(ruta).convert("RGBA")
        dibujo(nombre, 24, 32, lambda d: caja(d, (0, 0, 24, 32), 6, (*blanco, 248)), 8, tinte)
        Image.alpha_composite(Image.open(ruta).convert("RGBA"), encima).save(ruta, optimize=True)
    # Redonda arriba y recta abajo.
    dibujo("aviso_banda", 48, 15, lambda d: caja(d, (0, 0, 48, 30), 6, blanco), [7, 7, 7, 1], (AZUL, AZUL2, 0, 7, 41))
    dibujo("aviso_liso", 4, 4, lambda d: d.rectangle((0, 0, 4 * P * FINO, 4 * P * FINO), blanco))
    for cual in FIGURAS:
        im = Image.open(MINIATURAS / f"{cual}.png").convert("RGBA").convert("RGBa").resize((DIBUJO * 4, DIBUJO * 4), Image.Resampling.LANCZOS).convert("RGBA")
        im.quantize(64, method=Image.Quantize.FASTOCTREE).save(BEDROCK / f"textures/ui/calvos/aviso_{cual}.png", optimize=True)


def color(c):
    return c if isinstance(c, list) else [round(v / 255, 3) for v in c]


def piezas():
    # Una pieza no puede mirar dentro de un dato que recibe ella misma: lo recibe calvos_aviso_dato y lo miran las demás.
    vista = lambda que, a="#visible": {"binding_type": "view", "source_control_name": "calvos_aviso_dato", "source_property_name": que, "target_property_name": a}
    suya = lambda que, a: {"binding_type": "view", "source_property_name": que, "target_property_name": a}
    dato = "#preserved_text"

    def trozo(cual):
        """Lo que hay en un campo. El texto empieza de una forma que no se repite dentro: al restarle su principio queda justo el resto."""
        antes = len(PREFIJO)
        for nombre, mide in CAMPOS.items():
            if nombre == cual:
                return f"('%.{mide}s' * ({dato} - ('%.{antes}s' * {dato})))"
            antes += mide
        return f"({dato} - ('%.{antes}s' * {dato}))"  # La imagen, que va la última y mide lo que mida.

    es = lambda cual, letra: f"({trozo(cual)} = '{letra}')"
    esquina = lambda cual: {"anchor_from": cual, "anchor_to": cual}
    hueco = lambda ancho, alto=1: {"type": "panel", "size": [ancho, alto]}

    def letra(cual, tinta, talla=1.0, **mas):
        return {"type": "label", "text": "#text", "color": color(tinta), "font_scale_factor": talla, "shadow": False, "localize": False, "text_alignment": "left", "layer": 3, "bindings": [vista(trozo(cual), "#text")], **mas}

    def fila(tonos, texto):
        """La imagen a la izquierda y las líneas de texto al lado."""
        return {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", "100%cm"], "controls": [
            {"margen": hueco(MARGEN)},
            {"figura": {"type": "panel", "size": [DIBUJO, DIBUJO], "controls": [
                {"imagen": {"type": "image", "size": ["100%", "100%"], "keep_ratio": True, "layer": 3, "bindings": [vista(trozo("IMAGEN"), "#texture")]}}]}},
            {"aire": hueco(6)},
            {"texto": {"type": "stack_panel", "orientation": "vertical", "size": ["fill", "100%c"], "controls": [
                *texto,
                {"renglones": {"type": "panel", "size": ["100%", "100%c"], "bindings": [vista(es("DETALLE", "s"))], "controls": [
                    {"detalle": letra("TEXTO", tonos["texto"], 0.9, size=["100%", "default"], max_size=["100%", 20])}]}}]}},
            {"final": hueco(MARGEN)}]}

    def pie(tonos):
        return {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%c"], "bindings": [vista(es("PIE", "s"))], "controls": [
            {"aire": hueco("100%", 4)},
            {"raya": {"type": "panel", "size": ["100%", 1], "controls": [
                {"linea": {"type": "image", "texture": "textures/ui/calvos/aviso_liso", "keep_ratio": False, "color": color(tonos["linea"]), "size": [f"100% - {2 * MARGEN}px", 1], "layer": 3}}]}},
            {"como": {"type": "panel", "size": ["100%", 12], "controls": [
                {"letra": letra("COMO", tonos["pie"], 0.8, **esquina("left_middle"), offset=[MARGEN, 1], max_size=[ANCHO - 2 * MARGEN, 9])}]}}]}

    def tarjeta(fondo, letra_tipo, dentro):
        return {"type": "image", "texture": f"textures/ui/calvos/{fondo}", "size": [ANCHO, "100%c"], "layer": 1, "bindings": [vista(f"(('%.{len(PREFIJO) + 1}s' * {dato}) = '{PREFIJO}{letra_tipo}')")], "controls": [
            {"dentro": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%c"], "layer": 1, "controls": dentro}}]}

    # La cuenta atrás: lo que queda llega como un número de 100 a 200, para que siempre tenga tres cifras.
    tiempo = {"type": "image", "texture": "textures/ui/calvos/aviso_liso", "keep_ratio": False, "color": color((0xFF, 0xD4, 0x66)), "size": ["100%", "100%"], "layer": 4, "$todo": 100.0, "$lleno": 200.0,
        "clip_direction": "left", "clip_pixelperfect": False, "bindings": [
            vista(trozo("BARRA"), "#cifra"), suya("(#cifra * 1)", "#queda"), suya("(($lleno - #queda) / $todo)", "#clip_ratio")]}
    azul = [
        {"banda": {"type": "image", "texture": "textures/ui/calvos/aviso_banda", "size": ["100%", 15], "layer": 1, "controls": [
            {"renglon": {"type": "stack_panel", "orientation": "horizontal", "size": [f"100% - {2 * MARGEN}px", 9], "controls": [
                {"apartado": letra("APARTADO", MARINO["apartado"], 0.85, size=["fill", 9], max_size=["100%", 9])}, {"tantas": letra("TANTAS", BLANCO, 0.85)}, {"aire": hueco(5)}, {"tiempo": letra("TIEMPO", MARINO["texto"], 0.85)}]}}]}},
        {"carril": {"type": "image", "texture": "textures/ui/calvos/aviso_liso", "keep_ratio": False, "color": color(HONDO), "size": ["100%", 2], "layer": 2, "controls": [{"queda": tiempo}]}},
        {"aire": hueco("100%", 5)},
        {"cuerpo": fila(MARINO, [{"titulo": letra("TITULO", MARINO["titulo"], size=["100%", "default"], max_size=["100%", 21])}])},
        {"pie": pie(MARINO)},
        {"final": hueco("100%", 4)}]
    dorada = [
        {"aire": hueco("100%", 6)},
        {"cuerpo": fila(DORADO, [
            {"arriba": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", 10], "controls": [
                {"apartado": letra("APARTADO", DORADO["apartado"], 0.8, size=["fill", 9], max_size=["100%", 9])}, {"tantas": letra("TANTAS", DORADO["apartado"], 0.8)}]}},
            {"titular": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", "100%cm"], "controls": [
                {"titulo": letra("TITULO", DORADO["titulo"], size=["fill", "default"], max_size=["100%", 21])}, {"premio": letra("PREMIO", DORADO["titulo"])}]}}])},
        {"pie": pie(DORADO)},
        {"final": hueco("100%", 5)}]
    baja = [es("BARRAS", "a"), f"({es('BARRAS', 'c')} or {es('BARRAS', 'd')})", es("BARRAS", "d")]
    return {
        # El juego olvida el texto al poco de llegar o al llegar otro: se guarda el último de los nuestros, como hace el indicador de ataque de Geyser con los suyos.
        "calvos_aviso_dato": {"type": "panel", "size": [0, 0], "bindings": [
            {"binding_name": "#tip_text", "binding_condition": "always"},
            {"binding_name": "#tip_text", "binding_name_override": dato, "binding_condition": "visibility_changed"},
            suya(f"((not (#tip_text = {dato})) and (not ((#tip_text - '{PREFIJO}') = #tip_text)))", "#visible")]},
        "calvos_avisos": {"type": "stack_panel", "orientation": "vertical", "size": [ANCHO + EFECTOS, "100%c"], **esquina("top_right"), "offset": [-2, ARRIBA], "layer": 22, "controls": [
            {"jefe": {**hueco(1, BARRAS[0]), "bindings": [vista(f"(not {baja[0]})")]}},
            {"jefe_2": {**hueco(1, BARRAS[1]), "bindings": [vista(baja[1])]}},
            {"jefe_3": {**hueco(1, BARRAS[2]), "bindings": [vista(baja[2])]}},
            {"sitio": {"type": "panel", "size": ["100%", "100%c"], "controls": [
                {"fila": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", "100%cm"], **esquina("top_right"), "controls": [
                    {"azul": tarjeta("aviso", "a", azul)}, {"dorada": tarjeta("aviso_oro", "o", dorada)},
                    {"efectos": {**hueco(EFECTOS), "bindings": [vista(es("EFECTOS", "s"))]}}]}}]}}]},
    }
