#!/usr/bin/env python3
"""Las tarjetas de aviso de Bedrock, con el aspecto de las de Java (cliente/Tarjetas.java): azul para lo que se contesta o está en marcha, verde y roja para lo que ha salido bien o se ha cancelado, y dorada para lo que solo informa, que tiene también una forma fina, de una línea.

Son piezas de hud_screen.json, que escribe generar_mapa_bedrock.py: ejecutar ese. Lo que dicen lo manda juego/AvisosBedrock.java en un solo texto, por el canal de los
consejos (TIP), que el paquete de Geyser usa también para el indicador de ataque: se distingue por cómo empieza. Cada campo ocupa siempre los mismos bytes.
Los campos, sus medidas y las figuras se leen de ese archivo: aquí no se repiten.
"""
import re

from PIL import Image

from generar_menus_bedrock import AZUL, AZUL2, BEDROCK, BLANCO, FINO, HONDO, P, PANEL, PANEL2, RAIZ, caja, dibujo
from generar_rotulo_bedrock import CARTEL

MANDA = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/AvisosBedrock.java").read_text()
MINIATURAS = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui/titulo"
PREFIJO = re.search(r'PREFIJO = "([^"]+)"', MANDA)[1]
CAMPOS = {nombre: int(mide) for nombre, mide in re.findall(r"\b([A-Z_]+)\((\d+)\)", re.search(r"enum Campo \{(.*?);", MANDA, re.S)[1])}
FIGURAS = re.findall(r'"(\w+)"', re.search(r"FIGURAS = Set\.of\((.*?)\);", MANDA, re.S)[1])
#: En puntos del juego. ARRIBA deja libre la fila del hambre, que en un móvil está en esa esquina, y la barra de la misión, que casi siempre está; EFECTOS, los iconos de las pociones.
ANCHO, MARGEN, DIBUJO, ARRIBA, EFECTOS = 212, 7, 32, CARTEL + 2, 26
#: Lo que bajan las tarjetas con la segunda barra de jefe y con la tercera: en una pantalla estrecha llegan hasta esta esquina.
BARRAS = CARTEL, CARTEL
#: Lo que mide el dibujo, y con él la línea, en la tarjeta de un amigo que se ha conectado.
FINA = 14
#: Los colores de cliente/Tarjetas.java que no están en los menús.
ORO, ORO2, BRILLO = (0xF8, 0xD0, 0x6A), (0xE5, 0xA6, 0x30), (0xFF, 0xF3, 0xC4)
MARINO = {"titulo": BLANCO, "texto": (0xB4, 0xC1, 0xDC), "pie": (0xFF, 0xE0, 0x8A), "linea": (0x2B, 0x3C, 0x66)}
VERDE, VERDE2, ROJO, ROJO2 = (0x2C, 0x87, 0x57), (0x1A, 0x5C, 0x3E), (0xA6, 0x3D, 0x48), (0x74, 0x23, 0x2F)
#: Las que llevan banda: la letra del tipo, el final del nombre de sus dibujos, los colores de la banda, el del borde, el de la barra y los de las letras de la banda.
BANDAS = {"azul": ("a", "", (AZUL, AZUL2), AZUL, (0xFF, 0xD4, 0x66), ((0xC9, 0xDB, 0xF5), (0xB4, 0xC1, 0xDC))), "verde": ("v", "_verde", (VERDE, VERDE2), (0x53, 0xAA, 0x7C), (0x7C, 0xEB, 0xA0), ((0xDC, 0xF7, 0xE7),) * 2), "roja": ("r", "_roja", (ROJO, ROJO2), (0xB8, 0x6A, 0x70), (0xFF, 0x9C, 0x92), ((0xFF, 0xE0, 0xDC),) * 2)}
DORADO = {"titulo": (0x2B, 0x1B, 0x04), "texto": (0x55, 0x3A, 0x0A), "apartado": (0x55, 0x3A, 0x0A), "pie": (0x2B, 0x1B, 0x04), "linea": (0xB9, 0x82, 0x22)}


def dibujos():
    blanco = (255, 255, 255)
    # El degradado tiñe el dibujo entero: el borde se pinta aparte y se le pone encima.
    for nombre, tinte, borde in (*((f"aviso{final}", (PANEL, PANEL2, 1, 8, 24), (*borde, 255)) for _, final, _, borde, _, _ in BANDAS.values()), ("aviso_oro", (ORO, ORO2, 1, 8, 24), (*BRILLO, 255))):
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
    for _, final, banda, _, _, _ in BANDAS.values():
        dibujo(f"aviso_banda{final}", 48, 15, lambda d: caja(d, (0, 0, 48, 30), 6, blanco), [7, 7, 7, 1], (*banda, 0, 7, 41))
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
                    {"detalle": letra("TEXTO", tonos["texto"], 0.9, size=["100%", "default"], max_size=["100%", 30])}]}}]}},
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

    # La cuenta atrás: un dibujo por paso, que llega con su nombre entero. Con cifras no se puede: Bedrock no las saca de un texto.
    tiempo = lambda tinta: {"type": "image", "keep_ratio": False, "color": color(tinta), "size": ["100%", "100%"], "layer": 4, "bindings": [vista(trozo("BARRA"), "#texture")]}
    con_banda = lambda final, barra, tintas: [
        {"banda": {"type": "image", "texture": f"textures/ui/calvos/aviso_banda{final}", "size": ["100%", 15], "layer": 1, "controls": [
            {"renglon": {"type": "stack_panel", "orientation": "horizontal", "size": [f"100% - {2 * MARGEN}px", 9], "controls": [
                {"apartado": letra("APARTADO", tintas[0], 0.85, size=["fill", 9], max_size=["100%", 9])}, {"tantas": letra("TANTAS", BLANCO, 0.85)}, {"aire": hueco(5)}, {"tiempo": letra("TIEMPO", tintas[1], 0.85)}]}}]}},
        {"carril": {"type": "image", "texture": "textures/ui/calvos/aviso_liso", "keep_ratio": False, "color": color(HONDO), "size": ["100%", 2], "layer": 2, "controls": [{"queda": tiempo(barra)}]}},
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
    # Una sola línea: quién y qué, en el mismo campo.
    fina = [
        {"aire": hueco("100%", 3)},
        {"linea": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", FINA], "controls": [
            {"margen": hueco(MARGEN)},
            {"figura": {"type": "image", "size": [FINA, FINA], "keep_ratio": True, "layer": 3, "bindings": [vista(trozo("IMAGEN"), "#texture")]}},
            {"aire": hueco(5)},
            {"texto": {"type": "panel", "size": ["fill", FINA], "controls": [{"titulo": letra("TITULO", DORADO["titulo"], **esquina("left_middle"), offset=[0, 1], size=["100%", 10], max_size=["100%", 10])}]}},
            {"final": hueco(MARGEN)}]}},
        {"final": hueco("100%", 3)}]
    return {
        # El juego olvida el texto al poco de llegar o al llegar otro: se guarda el último de los nuestros, como hace el indicador de ataque de Geyser con los suyos.
        "calvos_aviso_dato": {"type": "panel", "size": [0, 0], "bindings": [
            {"binding_name": "#tip_text", "binding_condition": "always"},
            {"binding_name": "#tip_text", "binding_name_override": dato, "binding_condition": "visibility_changed"},
            suya(f"((not (#tip_text = {dato})) and (not ((#tip_text - '{PREFIJO}') = #tip_text)))", "#visible")]},
        "calvos_avisos": {"type": "stack_panel", "orientation": "vertical", "size": [ANCHO + EFECTOS, "100%c"], **esquina("top_right"), "offset": [-2, ARRIBA], "layer": 22, "controls": [
            # Con dos barras arriba, y con tres. Una igualdad en cada una: unidas con «or», Bedrock no hace caso.
            {"jefes_2": {**hueco(1, BARRAS[0]), "bindings": [vista(es("BARRAS", "c"))]}},
            {"jefes_3": {**hueco(1, BARRAS[0] + BARRAS[1]), "bindings": [vista(es("BARRAS", "d"))]}},
            {"sitio": {"type": "panel", "size": ["100%", "100%c"], "controls": [
                {"fila": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%c", "100%cm"], **esquina("top_right"), "controls": [
                    *({nombre: tarjeta(f"aviso{final}", tipo, con_banda(final, barra, tintas))} for nombre, (tipo, final, _, _, barra, tintas) in BANDAS.items()), {"dorada": tarjeta("aviso_oro", "o", dorada)}, {"fina": tarjeta("aviso_oro", "f", fina)},
                    {"efectos": {**hueco(EFECTOS), "bindings": [vista(es("EFECTOS", "s"))]}}]}}]}}]},
    }
