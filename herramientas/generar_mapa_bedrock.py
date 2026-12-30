#!/usr/bin/env python3
"""El mapa pequeño de Bedrock: en la ciudad, ocupa el sitio de las coordenadas y se mueve con el jugador. Fuera de ella siguen las coordenadas, con el mismo diseño.

    python3 herramientas/generar_mapa_bedrock.py

El juego escribe las coordenadas en un texto, el de la clave map.position. Aquí ese texto se cambia por otro fácil de partir (texts/*.lang), y hud_screen.json saca de él los números:
un hueco que mide tantos puntos como bloques faltan hasta el borde empuja el plano, y el punto del centro no se mueve.
Si se está en la ciudad lo dice el servidor (MapaBedrock.java) encendiendo la regla de los días jugados, que no se usa para nada más.
El plano sale del dibujo de la ciudad, igual que el de los carteles (plano_ciudad.py): hay que repetirlo cuando cambien las calles o las parcelas.
"""
import json

from PIL import Image

import plano_ciudad
from generar_menus_bedrock import AZUL, BEDROCK, BLANCO, HONDO, PANEL, PANEL2, caja, dibujo

#: Los idiomas de Bedrock. En todos hay que cambiar el texto de las coordenadas.
IDIOMAS = "bg_BG cs_CZ da_DK de_DE el_GR en_GB en_US es_ES es_MX fi_FI fr_CA fr_FR hu_HU id_ID it_IT ja_JP ko_KR nb_NO nl_NL pl_PL pt_BR pt_PT ru_RU sk_SK sv_SE tr_TR uk_UA zh_CN zh_TW".split()
#: Lo que separa los números. Con doce letras, los doce primeros caracteres son siempre un número entero y alguna letra.
N = 12
#: Lo que abarca el plano, en bloques: el de los carteles.
X0, X1, Z0, Z1 = -226, 226, -346, 226
#: Lo que se ve de él: el ancho y el alto de la ventana, en puntos del juego, que son también bloques.
VE, BORDE = 72, 3
#: Lo que baja el chat para no quedar bajo el mapa: el juego lo empieza a unos 52 puntos del borde.
BAJA = 2 + VE + 2 * BORDE + 2 - 52
MARINO = dict(fondo=PANEL2, parque=(34, 62, 84), calle=(150, 172, 214), agua=(63, 132, 206), casa=(86, 106, 150), letra=(240, 244, 255), suave=(165, 180, 212), numero=(255, 255, 255), monte=(44, 82, 92))


def plano():
    im, donde = plano_ciudad.plano(1000, 1300, MARINO, False)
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


def resta(texto, letra):
    """Quita del texto todas las veces que puede salir esa letra."""
    for _ in range(N):
        texto = f"({texto} - '{letra}')"
    return texto


def interfaz():
    global_ = lambda nombre, **m: {"binding_name": nombre, "binding_type": "global", "binding_condition": "always", **m}
    vista = lambda de, a: {"binding_type": "view", "source_property_name": de, "target_property_name": a}
    texto = global_("#player_position_text")
    # Los tres números, como texto: primero x, después z y al final y.
    partes = [texto, vista(resta(f"('%.{N}s' * #player_position_text)", "a"), "#xs"),
              vista(f"(#player_position_text - (#xs + '{'a' * N}'))", "#sigue"),
              vista(resta(f"('%.{N}s' * #sigue)", "b"), "#zs"),
              vista(f"(#sigue - (#zs + '{'b' * N}'))", "#ys")]
    hueco = lambda eje, sale, lado: {"type": "panel", "size": [0, 1] if eje == "x" else [1, 0], "property_bag": {f"#size_binding_{eje}_absolute": 0.0},
                                    "bindings": [*partes, vista(f"({lado} - (0 + #{sale}))", f"#size_binding_{eje}_absolute")]}
    ancho, alto, dentro = X1 - X0, Z1 - Z0, VE
    ciudad = global_("#number_of_days_played_visible", binding_name_override="#ciudad")
    return {
        "namespace": "hud",
        "calvos_mapa_hueco_x": hueco("x", "xs", X1),
        "calvos_mapa_hueco_y": hueco("y", "zs", Z1),
        # El plano lleva un hueco delante en cada eje: cuanto más mide, más a la derecha y más abajo queda. Todo ello empieza lo bastante a la izquierda y arriba.
        "calvos_mapa_plano": {"type": "stack_panel", "orientation": "vertical", "size": [ancho * 2, alto * 2], "anchor_from": "top_left", "anchor_to": "top_left", "offset": [dentro // 2 - ancho, dentro // 2 - alto], "layer": 1, "controls": [
            {"baja@hud.calvos_mapa_hueco_y": {}},
            {"fila": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", alto], "controls": [
                {"corre@hud.calvos_mapa_hueco_x": {}},
                {"dibujo": {"type": "image", "texture": "textures/ui/calvos/mapa", "size": [ancho, alto]}}]}}]},
        "calvos_mapa": {"type": "panel", "size": [VE + 2 * BORDE, VE + 2 * BORDE], "anchor_from": "top_left", "anchor_to": "top_left", "offset": [2, 2], "layer": 20, "controls": [
            {"fondo": {"type": "image", "texture": "textures/ui/White", "color": [round(v / 255, 3) for v in PANEL2], "size": [VE, VE], "layer": 0}},
            {"ventana": {"type": "panel", "size": [VE, VE], "clips_children": True, "layer": 1, "controls": [{"plano@hud.calvos_mapa_plano": {}}]}},
            {"marco": {"type": "image", "texture": "textures/ui/calvos/mapa_marco", "size": ["100%", "100%"], "layer": 6}},
            {"punto": {"type": "image", "texture": "textures/ui/calvos/mapa_punto", "size": [7, 7], "layer": 7}}],
            "bindings": [ciudad, vista("#ciudad", "#visible")]},
        "calvos_coordenadas": {"type": "image", "texture": "textures/ui/calvos/mapa_texto", "size": ["100%c + 14px", 14], "bindings": [ciudad, vista("(not #ciudad)", "#visible")], "controls": [
            {"texto": {"type": "label", "text": "#text", "color": BLANCO, "layer": 1, "shadow": False, "bindings": [*partes, vista("('§f' + #xs + '  ' + #ys + '  ' + #zs)", "#text")]}}]},
        # El mapa va en la esquina, por encima de donde empieza el chat. En la ciudad, el sitio de las coordenadas queda vacío y baja el chat hasta debajo del mapa.
        "root_panel": {"modifications": [{"array_name": "controls", "operation": "insert_back", "value": [{"calvos_mapa@hud.calvos_mapa": {}}]}]},
        "player_position": {"type": "stack_panel", "orientation": "vertical", "size": ["100%c", "100%c"], "controls": [
            {"hueco": {"type": "panel", "size": [1, BAJA], "bindings": [ciudad, vista("#ciudad", "#visible")]}}, {"coordenadas@hud.calvos_coordenadas": {}}],
            "bindings": [global_("#player_position_visible", binding_name_override="#visible")]},
        "number_of_days_played": {"type": "panel", "size": [0, 0], "visible": False, "controls": [], "bindings": []},
    }


if __name__ == "__main__":
    plano()
    dibujos()
    (BEDROCK / "ui/hud_screen.json").write_text(json.dumps(interfaz(), ensure_ascii=False, separators=(",", ":")) + "\n")
    for i in IDIOMAS:
        f = BEDROCK / f"texts/{i}.lang"
        antes = [q for q in f.read_text().splitlines() if not q.startswith("map.position=")] if f.exists() else []
        f.write_text("\n".join([*antes, f"map.position=%1$s{'a' * N}%3$s{'b' * N}%2$s"]) + "\n")
    (BEDROCK / "texts/languages.json").write_text(json.dumps(IDIOMAS) + "\n")
