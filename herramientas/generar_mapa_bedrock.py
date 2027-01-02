#!/usr/bin/env python3
"""El mapa pequeño de Bedrock: en la ciudad, ocupa el sitio de las coordenadas y se mueve con el jugador. Fuera de ella siguen las coordenadas, con el mismo diseño.

    python3 herramientas/generar_mapa_bedrock.py

El juego escribe las coordenadas en un texto, el de la clave map.position. hud_screen.json busca trozos en ese texto, y por eso su forma está fijada aquí (texts/*.lang).
Cada trozo que encuentra enseña un hueco: los de decenas miden decenas de puntos y los de unidades, unidades. Entre todos empujan el plano, y el punto del centro no se mueve.
No se hacen cuentas: el juego no convierte esos textos en números.
Si se está en la ciudad lo dice el servidor (MapaBedrock.java) encendiendo la regla de los días jugados, que no se usa para nada más.
El plano sale del dibujo de la ciudad, igual que el de los carteles (plano_ciudad.py): hay que repetirlo cuando cambien las calles o las parcelas.
"""
import json

from PIL import Image

import generar_avisos_bedrock
import generar_rotulo_bedrock
import generar_teclas_bedrock
import plano_ciudad
from generar_menus_bedrock import AZUL, BEDROCK, BLANCO, HONDO, PANEL, PANEL2, caja, dibujo

#: Los idiomas de Bedrock. En todos hay que cambiar el texto de las coordenadas.
IDIOMAS = "bg_BG cs_CZ da_DK de_DE el_GR en_GB en_US es_ES es_MX fi_FI fr_CA fr_FR hu_HU id_ID it_IT ja_JP ko_KR nb_NO nl_NL pl_PL pt_BR pt_PT ru_RU sk_SK sv_SE tr_TR uk_UA zh_CN zh_TW".split()
#: Cómo quedan las coordenadas: con lo que va delante y detrás de cada número se sabe cuál es.
TEXTO = "X %1$s  Y %2$s  Z %3$s§r"
#: Lo más lejos que se puede estar del centro del mapa en cada eje, en bloques: algo más que la ciudad.
FIJO = {"x": 270, "z": 550}
ENTRE = {"x": ("X ", "  Y"), "z": ("Z ", "§r")}
#: Lo que abarca el plano, en bloques: el de los carteles.
X0, X1, Z0, Z1 = plano_ciudad.X0, plano_ciudad.X1, plano_ciudad.Z0, plano_ciudad.Z1
#: Lo que se ve de él: el ancho y el alto de la ventana, en puntos del juego, que son también bloques.
VE, BORDE = 64, 3
#: Lo que baja el chat para no quedar bajo el mapa: el juego lo empieza a unos 52 puntos del borde.
BAJA = 2 + VE + 2 * BORDE + 2 - 52
#: Lo que ocupan en el móvil las dos filas de arriba: los corazones y la armadura.
VIDA = 22
MARINO = dict(fondo=PANEL2, parque=(34, 62, 84), calle=(150, 172, 214), agua=(63, 132, 206), casa=(86, 106, 150), letra=(240, 244, 255), suave=(165, 180, 212), numero=(255, 255, 255), monte=(44, 82, 92))


def plano():
    im, donde = plano_ciudad.plano(1600, 1800, MARINO)
    (x0, z0), (x1, z1) = donde(X0, Z0), donde(X1, Z1)
    im = im.crop([round(v) for v in (x0, z0, x1, z1)]).resize(((X1 - X0) * 2, (Z1 - Z0) * 2), Image.LANCZOS)
    im.quantize(128, dither=Image.Dither.NONE).save(BEDROCK / "textures/ui/calvos/mapa.png", optimize=True)


def dibujos():
    blanco = (255, 255, 255)
    # El marco va por encima del plano y le redondea las esquinas.
    def marco(d):
        caja(d, (0, 0, 24, 24), 5, (*PANEL, 255), (*AZUL, 255), 1)
        k = 16
        d.rounded_rectangle((BORDE * k, BORDE * k, (24 - BORDE) * k - 1, (24 - BORDE) * k - 1), 3 * k, (0, 0, 0, 0))
    dibujo("mapa_marco", 24, 24, marco, 8)
    dibujo("mapa_punto", 8, 8, lambda d: caja(d, (0, 0, 8, 8), 4, (*blanco, 255), (*HONDO, 255), 1.5))
    dibujo("mapa_texto", 24, 14, lambda d: caja(d, (0, 0, 24, 14), 5, (*PANEL, 235), (*AZUL, 255), 1), 6)


def huecos(eje):
    """(ancho, lo que tiene que haber en el texto, lo que no puede haber) de los huecos de un eje. Los que se ven miden, entre todos, lo que diga FIJO menos la coordenada."""
    fijo = FIJO[eje]
    antes, detras = ENTRE[eje]
    menos = antes + "-"
    yield fijo, [menos], []
    for u in range(10):
        yield u, [menos, f"{u}{detras}"], []
        yield 10 - u, [f"{u}{detras}"], [menos]
    for a, ancho in ((menos, lambda t: 10 * t), (antes, lambda t: fijo - 10 - 10 * t)):
        for t in range(fijo // 10):
            if t == 0:
                casos = [([f"{a}{u}{detras}"], []) for u in range(10)]  # Una sola cifra.
            elif 10 * t < fijo // 10:
                casos = [([f"{a}{t}{u}{detras}"], []) for u in range(10)]  # «-1» puede ser el principio de -13 o de -130: se miran las dos.
            else:
                casos = [([f"{a}{t}"], [f"{a}{t}{detras}"])]
            for hay, no in casos:
                if ancho(t) > 0:
                    yield ancho(t), hay, no


def interfaz():
    global_ = lambda nombre, **m: {"binding_name": nombre, "binding_type": "global", "binding_condition": "always", **m}
    # Una pieza no puede mirar dentro de un dato que recibe ella misma: solo del que recibe otra, por su nombre. Las que los reciben son calvos_texto y calvos_ciudad.
    vista = lambda quien, de, a="#visible": {"binding_type": "view", "source_control_name": quien, "source_property_name": de, "target_property_name": a}
    texto = global_("#player_position_text")
    # Quitar un trozo que no está deja el texto igual.
    falta = lambda q: f"((#player_position_text - '{q}') = #player_position_text)"

    # Al cambiar de mundo, el juego espera a 32 767 bloques de altura y cae hasta que llega el terreno: mientras tanto, sin coordenadas.
    # Se reconoce por el principio del número. De paso, no salen a esas mismas alturas, 321 a 327, donde ya no se puede construir.
    cargado = falta("Y 327")
    for altura in range(321, 327):
        cargado = f"({cargado} and {falta(f'Y {altura}')})"

    def hueco(eje, ancho, hay, no):
        dicho = [f"(not {falta(q)})" for q in hay] + [falta(q) for q in no]
        while len(dicho) > 1:
            dicho = [f"({dicho[0]} and {dicho[1]})", *dicho[2:]]
        return {"type": "panel", "size": [ancho, 1] if eje == "x" else [1, ancho], "bindings": [vista("calvos_texto", dicho[0])]}

    todos = {eje: [{f"{eje}{i}": hueco(eje, *q)} for i, q in enumerate(huecos(eje))] for eje in "xz"}
    ancho, alto = X1 - X0, Z1 - Z0
    ciudad, fuera = vista("calvos_ciudad", "#ciudad"), vista("calvos_ciudad", "(not #ciudad)")
    return {
        "namespace": "hud",
        **generar_rotulo_bedrock.piezas(),
        **generar_avisos_bedrock.piezas(),
        **generar_teclas_bedrock.piezas(),
        # El plano lleva los huecos delante en cada eje: cuanto más miden, más a la derecha y más abajo queda. Todo ello empieza lo bastante a la izquierda y arriba.
        "calvos_mapa_plano": {"type": "stack_panel", "orientation": "vertical", "size": [ancho + 2 * FIJO["x"], alto + 2 * FIJO["z"]], "anchor_from": "top_left", "anchor_to": "top_left", "offset": [VE // 2 - FIJO["x"] + X0, VE // 2 - FIJO["z"] + Z0], "layer": 1, "controls": [
            *todos["z"],
            {"fila": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", alto], "controls": [
                *todos["x"],
                {"dibujo": {"type": "image", "texture": "textures/ui/calvos/mapa", "size": [ancho, alto]}}]}}]},
        "calvos_mapa": {"type": "panel", "size": [VE + 2 * BORDE, VE + 2 * BORDE], "layer": 20, "controls": [
            {"fondo": {"type": "image", "texture": "textures/ui/White", "color": [round(v / 255, 3) for v in PANEL2], "size": [VE, VE], "layer": 0}},
            {"ventana": {"type": "panel", "size": [VE, VE], "clips_children": True, "layer": 1, "controls": [{"plano@hud.calvos_mapa_plano": {}}]}},
            {"marco": {"type": "image", "texture": "textures/ui/calvos/mapa_marco", "size": ["100%", "100%"], "layer": 6}},
            {"punto": {"type": "image", "texture": "textures/ui/calvos/mapa_punto", "size": [7, 7], "layer": 7}}],
            "bindings": [ciudad]},
        # En el móvil, los corazones y la armadura van en esa misma esquina: el mapa empieza debajo de ellos.
        "calvos_esquina": {"type": "stack_panel", "orientation": "vertical", "size": ["100%c", "100%c"], "anchor_from": "top_left", "anchor_to": "top_left", "offset": [2, 2], "layer": 20, "controls": [
            {"vida": {"type": "panel", "size": [1, VIDA], "bindings": [{"binding_name": "#hud_visible_not_centered", "binding_name_override": "#visible", "binding_type": "global"}]}},
            {"calvos_mapa@hud.calvos_mapa": {}}]},
        "calvos_coordenadas": {"type": "panel", "size": ["100%c", 14], "bindings": [fuera], "controls": [
            {"placa": {"type": "image", "texture": "textures/ui/calvos/mapa_texto", "size": ["100%c + 14px", 14], "bindings": [vista("calvos_texto", cargado)], "controls": [
                {"texto": {"type": "label", "text": "#text", "color": BLANCO, "layer": 1, "shadow": False, "bindings": [vista("calvos_texto", "#player_position_text", "#text")]}}]}}]},
        # El mapa va en la esquina, por encima de donde empieza el chat. En la ciudad, el sitio de las coordenadas queda vacío y baja el chat hasta debajo del mapa.
        "root_panel": {"modifications": [
            # Delante de lo del juego: una pieza suya no encuentra un dato que se crea después de ella.
            {"array_name": "controls", "operation": "insert_front", "value": [{"calvos_teclas_dato@hud.calvos_teclas_dato": {}}]},
            {"array_name": "controls", "operation": "insert_back", "value": [{"calvos_esquina@hud.calvos_esquina": {}},
            {"calvos_aviso_dato@hud.calvos_aviso_dato": {}}, {"calvos_avisos@hud.calvos_avisos": {}},
            {"calvos_teclas@hud.calvos_teclas": {}},
            {"calvos_partida": {"type": "panel", "size": [0, 0], "bindings": [global_("#player_position_visible", binding_name_override="#coordenadas")]}}]}]},
        # Lo que llega por ese canal son datos (generar_avisos_bedrock.py): sin esto, el juego lo escribiría encima de la barra de objetos.
        "root_panel/hud_tip_text_factory": {"ignored": True},
        "player_position": {"type": "stack_panel", "orientation": "vertical", "size": ["100%c", "100%c"], "controls": [
            # Los datos: tienen que estar aquí y contar como visibles para que el juego los rellene.
            {"datos": {"type": "panel", "size": [0, 0], "controls": [
                {"calvos_texto": {"type": "label", "text": "#player_position_text", "alpha": 0, "size": [1, 1], "bindings": [texto]}},
                {"calvos_ciudad": {"type": "panel", "size": [0, 0], "bindings": [global_("#number_of_days_played_visible", binding_name_override="#ciudad")]}}]}},
            {"hueco": {"type": "panel", "size": [1, BAJA], "bindings": [ciudad]}}, {"coordenadas@hud.calvos_coordenadas": {}}],
            "bindings": [global_("#player_position_visible", binding_name_override="#visible")]},
        # El de serie llega hasta media pantalla desde donde empieza y se monta en el rótulo de los juegos. Este usa el sitio que queda libre: termina encima de la barra de objetos
        # y, en una partida, encima del rótulo. Hay partida cuando el servidor quita las coordenadas (MapaBedrock.java). Crece hacia abajo y, lleno, los mensajes antiguos salen
        # por arriba. Es algo más ancho que el de serie, el 40 % de la pantalla, para que los mensajes ocupen menos líneas.
        "chat_panel": {"type": "panel", "anchor_from": "top_left", "anchor_to": "top_left", "size": ["125%", "fill"], "max_size": ["125%", "100%"], "controls": [
            {"reparto": {"type": "stack_panel", "orientation": "vertical", "size": ["100%", "100%"], "controls": [
                {"sitio": {"type": "panel", "size": ["100%", "fill"], "controls": [
                    {"mensajes": {"type": "panel", "anchor_from": "top_left", "anchor_to": "top_left", "size": ["100%", "100%c"], "max_size": ["100%", "100%"], "clips_children": True, "controls": [
                        {"stack_panel": {"type": "stack_panel", "anchor_from": "bottom_left", "anchor_to": "bottom_left", "factory": {
                            "name": "chat_item_factory", "max_children_size": 50, "control_ids": {"chat_item": "chat_item@hud.chat_grid_item"}}}}]}}]}},
                {"rotulo": {"type": "panel", "size": [1, generar_rotulo_bedrock.OCUPA - generar_rotulo_bedrock.ALZA], "bindings": [vista("calvos_partida", "(not #coordenadas)")]}},
                {"objetos": {"type": "panel", "size": [1, generar_rotulo_bedrock.ALZA]}}]}}]},
        "number_of_days_played": {"size": [0, 0], "visible": False, "controls": [], "bindings": []},
        # El muñeco que enseña lo que lleva uno puesto: cae debajo del mapa y de los menús, y por los bordes asomaba lo que tenía en la mano.
        "hud_player_renderer": {"visible": False},
    }


if __name__ == "__main__":
    plano()
    dibujos()
    generar_rotulo_bedrock.dibujos()
    generar_avisos_bedrock.dibujos()
    generar_teclas_bedrock.dibujos()
    (BEDROCK / "ui/hud_screen.json").write_text(json.dumps(interfaz(), ensure_ascii=False, separators=(",", ":")) + "\n")
    for i in IDIOMAS:
        f = BEDROCK / f"texts/{i}.lang"
        antes = [q for q in f.read_text().splitlines() if not q.startswith("map.position=")] if f.exists() else []
        f.write_text("\n".join([*antes, f"map.position={TEXTO}"]) + "\n")
    (BEDROCK / "texts/languages.json").write_text(json.dumps(IDIOMAS) + "\n")
