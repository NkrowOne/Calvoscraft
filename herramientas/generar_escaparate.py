#!/usr/bin/env python3
"""El escaparate de las tiendas (MenuEscaparate.java): el fondo, los botones y lo que se enseña en grande, que gira sobre su peana o puesto en un maniquí.

  python3 herramientas/generar_escaparate.py

Cada cosa en grande es un objeto con una postura por cada paso de la vuelta; el servidor va diciendo cuál toca. Todas usan la misma forma: solo cambia cómo está girada.
"""
import json
import math
import sys

import numpy as np
from PIL import Image, ImageChops

import generar_barra
import puesto
from generar_menu_calvomatica import CLARO, HONDO, escritura, moneda
from generar_menu_ivy import BLANCO, BRONCE, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, TINTA, TITULO, Lienzo, piezas, tono
from generar_mochilas import COLORES as TELAS

#: Las mismas cifras que en MenuEscaparate.java.
PASOS = 90
#: El hueco iluminado, y dónde cae la casilla que lleva el objeto.
ESCENA = (5, 36, 90, 100)
CASILLA = (52, 80)
SUELO = 125.5
#: Lo que crece la escena cuando no hay botones entre el estante y el pie: una fila de casillas.
CRECE = 18
#: Lo más que puede medir en pantalla: ancho y alto.
CABE = (80, 80)
#: Desde cuánto por encima se mira, en grados.
CABECEO = 14
TIENDAS = {q: puesto.COLORES[q] for q in ("bazar", "sastreria", "comida", "instrumentos", "arsenal", "barra")}
#: El alto de los botones, el mismo que en el pie.
ALTO = 14.6
VACIOS = {"pompa", "nata"}
#: Aspectos sin material que ya no se venden: los sustituyen los de generar_aspectos_familias.py. Su modelo sigue en las armas que aún los lleven.
RETIRADOS = {"larga", "sable", "ancha", "katana", "ropera", "mandoble", "lanza"}
#: Lo que vuela: gira en el aire, a media altura, y no sobre la tarima.
VUELAN = {"avion", "platillo", "cometa_tiburon", "dragon_papel"}
#: Lo que miden las pestañas: con dos o tres, y las cuatro del arsenal. Las mismas medidas que en MenuEscaparate.java.
PESTANAS = (54, 81), (37, 32, 45, 46)
#: Los materiales de los aspectos corrientes, y los que valen para cualquiera. Con las lanzas exclusivas y los platos de fuera de la carta, se ven siempre en la escena alta (MenuEscaparate.alta): son pocos y no piden más botones.
MATERIALES = ("madera", "piedra", "cobre", "hierro", "oro", "diamante", "netherita")
SIN_MATERIAL = {"arco_largo", "arco_curvo", "arco_plata", "ballesta_caza", "ballesta_repeticion", "tridente", "maza_bridas", "lucero"}
EN_ALTA = {"pan", "manzanas", "zanahorias_oro", "manzanas_oro", "galletas", "tarta_calabaza", "galletas_miel", "tarta"}
#: Los platos sin escultura: el dibujo del juego, con cuerpo y vaivén, para que siempre se vea de cara. La clave es la de Armeria.java.
PLATOS = {
    "filete": "minecraft:item/cooked_beef", "chuletas": "minecraft:item/cooked_porkchop", "cordero": "minecraft:item/cooked_mutton", "pollo": "minecraft:item/cooked_chicken", "salmon": "minecraft:item/cooked_salmon", "conejo": "minecraft:item/cooked_rabbit",
    "hamburguesa": "farmersdelight:item/hamburger", "pasta": "farmersdelight:item/pasta_with_meatballs", "galletas_miel": "farmersdelight:item/honey_cookie",
    "pan": "minecraft:item/bread", "manzanas": "minecraft:item/apple", "zanahorias_oro": "minecraft:item/golden_carrot", "manzanas_oro": "minecraft:item/golden_apple", "galletas": "minecraft:item/cookie", "tarta_calabaza": "minecraft:item/pumpkin_pie",
    # Lo que se toma en la barra del Casino: la clave es la de Barra.java, y el dibujo, de generar_barra.py.
    **{q: f"calvoscraft:item/barra/{q}" for q in generar_barra.CARTA},
}
#: Lo que va en el maniquí: los mismos números que COLGADOS, en juego/Espalda.java.
COLGADOS = {"guitarra": (0, 5.5, 3.1, 0, -38, 0.42), "alas": (0, 4, 2.6, 0, 0, 0.62), "buho": (5.6, -4.6, 0.4, 180, 0, 0.36), "manto": (0, 8, 2.4, 0, 0, 0.62), "mechita": (5.9, -4.7, 0.4, 180, 0, 0.38), "farol": (-9, -6, 4, 180, 0, 0.4)}


# --- Lo que gira ----------------------------------------------------------------------------------------------------

def gira(eje, grados):
    a = math.radians(grados)
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[eje]
    m[i, i] = m[j, j] = c
    m[i, j], m[j, i] = -s, s
    return m


def mueve(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def crece(k):
    return np.diag((k, k, k, 1.0))


def puntos(modelo):
    """Las esquinas de todas sus piezas, sin contar el giro de cada una: basta para medirlo."""
    d = json.loads((RES / f"models/item/{modelo}.json").read_text())
    return np.array([(x, y, z, 1) for e in d["elements"] for x in (e["from"][0], e["to"][0]) for y in (e["from"][1], e["to"][1]) for z in (e["from"][2], e["to"][2])], float)


def transformacion(m):
    """De los puntos del modelo a bloques, como la quiere el juego: cuatro por cuatro, por columnas."""
    m = m.copy()
    m[:3, 3] /= 16
    return [round(float(v), 4) for v in m.flatten()]


def alta(nombre):
    """Si se ve siempre en la escena alta, donde cabe más grande."""
    return nombre in SIN_MATERIAL or nombre.endswith("_lanza") or nombre.rsplit("_", 1)[-1] in MATERIALES


def vista(nombre, partes, desde, medida=None, vaiven=None, cabeza=False):
    """@param partes el modelo, su sitio y si va teñido  @param desde los grados con los que empieza la vuelta  @param cabeza si es el maniquí, que lleva la del jugador"""
    if cabeza:
        partes = [*partes, ("escaparate/remate", np.eye(4), False)]
    p = np.concatenate([(m @ puntos(q).T).T for q, m, _ in partes] + ([np.array([(4, CUELLO, 4, 1), (12, CUELLO + 8.5, 12, 1)], float)] if cabeza else []))[:, :3]
    if medida is not None:
        p = medida
    bajo, alto = p[:, 1].min(), p[:, 1].max()
    centro = (p.min(0) + p.max(0)) / 2
    radio = np.hypot(p[:, 0] - centro[0], p[:, 2] - centro[2]).max()
    k = min((CABE[1] + CRECE * alta(nombre)) / (alto - bajo), CABE[0] / (2 * radio))
    # Lo que no llega con el tope del juego (4) se agranda en la propia vuelta.
    fuera = min(4, k)
    dentro = k / fuera
    medio = (alto - bajo) / 2 * k * math.cos(math.radians(CABECEO)) + 3
    y0 = (max(medio, CABE[1] / 2 + 6) if nombre in VUELAN else medio) - (SUELO - CASILLA[1])
    x0 = ESCENA[0] + ESCENA[2] / 2 - CASILLA[0]
    ver = {"rotation": [CABECEO, 0, 0], "translation": [round(x0, 2), round(y0, 2), 0], "scale": [round(fuera, 3)] * 3}
    usados = {}
    for n, (q, _, _) in enumerate(partes):
        clave = f"escaparate/{nombre}_{n}" if len(partes) > 1 else f"escaparate/{nombre}"
        (RES / f"models/item/{clave}.json").write_text(json.dumps({"parent": f"calvoscraft:item/{q}", "gui_light": "front", "display": {"gui": ver}}, separators=(",", ":")) + "\n")
        usados[n] = clave

    def postura(paso):
        vuelta = 360 * paso / PASOS if vaiven is None else vaiven * math.sin(2 * math.pi * paso / PASOS)
        r = mueve(8, 8, 8) @ gira("y", desde + vuelta) @ crece(dentro) @ mueve(*-centro)
        l = []
        for n, (_, m, tinte) in enumerate(partes):
            t = r @ m
            # El juego gira desde el centro de la casilla.
            l.append({"type": "minecraft:model", "model": f"calvoscraft:item/{usados[n]}", "transformation": transformacion(t)}
                     | ({"tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": [0.41, 0.46, 0.26]}]} if tinte else {}))
        if cabeza:
            # Sin saber quién es, el maniquí conserva su remate de madera.
            l[-1] = {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "minecraft:profile", "on_false": l[-1],
                     "on_true": {"type": "minecraft:special", "base": f"calvoscraft:item/{usados[0]}", "model": {"type": "minecraft:player_head"}, "transformation": transformacion(r @ CABEZA)}}
        return l[0] if len(l) == 1 else {"type": "minecraft:composite", "models": l}

    entradas = [{"threshold": k, "model": postura(k)} for k in range(PASOS)]
    objeto = {"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0, "entries": entradas, "fallback": entradas[0]["model"]}, "oversized_in_gui": True}
    (RES / f"items/escaparate/{nombre}.json").write_text(json.dumps(objeto, separators=(",", ":")) + "\n")


def plato(nombre, padre, capa=None, caja=((0, 0, 7.5), (16, 16, 8.5)), grosor=1.0, vaiven=None, cabeceo=CABECEO, cabe=62):
    """Un objeto del juego. @param vaiven hasta dónde se gira a cada lado, o None si da la vuelta entera"""
    a, b = np.array(caja, float)
    centro, mide = (a + b) / 2, (b - a) * (1, 1, grosor)
    k = cabe / max(mide[1], math.hypot(mide[0], mide[2]))
    fuera = min(4, k)
    y0 = -(SUELO - CASILLA[1]) + mide[1] / 2 * k * math.cos(math.radians(cabeceo)) + 5
    d = {"parent": padre, "gui_light": "side" if vaiven is None else "front", "display": {"gui": {"rotation": [cabeceo, 0, 0], "translation": [round(ESCENA[0] + ESCENA[2] / 2 - CASILLA[0], 2), round(y0, 2), 0], "scale": [round(fuera, 3)] * 3}}}
    if capa:
        d["textures"] = {"layer0": capa}
    (RES / f"models/item/escaparate/{nombre}.json").write_text(json.dumps(d, separators=(",", ":")) + "\n")

    def postura(paso):
        giro = 360 * paso / PASOS if vaiven is None else vaiven * math.sin(2 * math.pi * paso / PASOS)
        t = mueve(8, 8, 8) @ gira("y", giro) @ crece(k / fuera) @ np.diag((1, 1, grosor, 1.0)) @ mueve(*-centro)
        return {"type": "minecraft:model", "model": f"calvoscraft:item/escaparate/{nombre}", "transformation": transformacion(t)}

    entradas = [{"threshold": k, "model": postura(k)} for k in range(PASOS)]
    (RES / f"items/escaparate/{nombre}.json").write_text(json.dumps({"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0, "entries": entradas, "fallback": entradas[0]["model"]}, "oversized_in_gui": True}, separators=(",", ":")) + "\n")


# --- El maniquí -----------------------------------------------------------------------------------------------------

#: La base del cuello, en puntos del modelo: desde ahí cuentan las medidas de la espalda.
CUELLO = 24


def maniqui():
    """Un busto de costura con su pie de madera, del tamaño de un jugador."""
    colores = {"tela": (226, 214, 192), "tela2": (206, 192, 168), "costura": (168, 146, 116), "madera": (128, 80, 46), "madera2": (96, 58, 34), "laton": (224, 172, 74)}
    im = Image.new("RGBA", (16, 16))
    for n, c in enumerate(colores.values()):
        for i in range(4):
            for j in range(4):
                v = 1 + 0.035 * (((i * 7 + j * 3 + n) % 4) - 1.5)
                im.putpixel((n % 4 * 4 + i, n // 4 * 4 + j), tuple(min(255, round(q * v)) for q in c) + (255,))
    im.save(RES / "textures/item/escaparate/maniqui.png", optimize=True)
    donde = {c: (n % 4 * 4, n // 4 * 4) for n, c in enumerate(colores)}
    piezas_ = [
        # Pecho, hombros redondeados, cintura y cadera
        ("tela", (4.2, 18, 6), (11.8, 23.2, 10)), ("tela", (3.6, 19, 6.4), (12.4, 22.6, 9.6)), ("tela", (5, 23.2, 6.5), (11, 24, 9.5)),
        ("tela", (4.6, 14.6, 6.2), (11.4, 18, 9.8)), ("tela", (4.2, 11.6, 6), (11.8, 14.6, 10)), ("tela2", (4.6, 10.8, 6.3), (11.4, 11.6, 9.7)),
        # Costuras
        ("costura", (7.8, 11.6, 5.92), (8.2, 23.2, 10.08)), ("costura", (4.12, 14.4, 5.92), (11.88, 14.8, 10.08)),
        # El pie
        ("madera2", (6, 10.2, 7), (10, 10.8, 9)), ("laton", (7.1, 9.4, 7.1), (8.9, 10.2, 8.9)), ("madera", (7.4, 1, 7.4), (8.6, 9.4, 8.6)), ("madera2", (6.6, 0.6, 6.6), (9.4, 1.6, 9.4)),
        ("madera", (2.6, 0, 7.3), (13.4, 0.9, 8.7)), ("madera", (7.3, 0, 2.6), (8.7, 0.9, 13.4)),
    ]
    # Lo que lleva encima del cuello quien no tiene cabeza
    remate = [("tela2", (6.6, 24, 6.8), (9.4, 25.4, 9.2)), ("madera", (6.3, 25.4, 6.5), (9.7, 26, 9.5)), ("madera2", (7.1, 26, 7.1), (8.9, 27.2, 8.9)), ("laton", (7.5, 27.2, 7.5), (8.5, 28, 8.5))]
    caras = ("north", "south", "east", "west", "up", "down")
    for nombre, cuales in (("maniqui", piezas_), ("remate", remate)):
        elementos = [{"from": list(a), "to": list(b), "faces": {c: {"uv": [donde[t][0], donde[t][1], donde[t][0] + 4, donde[t][1] + 4], "texture": "#t"} for c in caras}} for t, a, b in cuales]
        (RES / f"models/item/escaparate/{nombre}.json").write_text(json.dumps({"textures": {"t": "calvoscraft:item/escaparate/maniqui", "particle": "calvoscraft:item/escaparate/maniqui"}, "elements": elementos}, separators=(",", ":")) + "\n")


#: La cabeza de un jugador se dibuja boca abajo desde su base, y el maniquí mira hacia z negativa.
CABEZA = mueve(8, CUELLO, 8) @ np.diag((-1.0, -1, 1, 1))


def en_la_espalda(x, y, z, vuelta, ladea, escala):
    """Igual que en cliente/CapaEspalda.java: allí se mide a su izquierda, hacia abajo y hacia atrás. El maniquí mira hacia z negativa."""
    cuerpo = mueve(8, CUELLO, 8) @ np.diag((-1.0, -1, 1, 1))
    return cuerpo @ mueve(x, y, z) @ gira("x", 180) @ gira("y", vuelta) @ gira("z", ladea) @ crece(escala) @ mueve(-8, -8, -8)


# --- El dibujo ------------------------------------------------------------------------------------------------------

#: Los pliegues de cada cortina, de fuera adentro: lo que ocupa cada uno y, de 0 a 1, su luz.
PLIEGUES = ((0.2, 0.3), (0.2, 0.75), (0.17, 0.4), (0.18, 1), (0.13, 0.5), (0.12, 0.15))


def cortina(l, borde, hacia, y0, y1):
    """Una cortina del escenario, recogida con un cordón dorado. @param borde el lado del que cuelga  @param hacia 1 si se abre hacia la derecha; -1, hacia la izquierda"""
    nudo = y0 + (y1 - y0) * 0.6

    def ancho(y):
        if y < nudo:
            t = (nudo - y) / (nudo - y0)
            return 5.4 + 9.6 * t ** 1.7
        t = (y - nudo) / (y1 - nudo)
        return 5.4 + 3.4 * math.sin(t * math.pi / 2)

    alturas = [y0 + (y1 - y0) * k / 48 for k in range(49)]
    desde = 0
    for parte, luz in PLIEGUES:
        hasta = desde + parte
        puntos = [(borde + hacia * ancho(y) * desde, y) for y in alturas] + [(borde + hacia * ancho(y) * hasta, y) for y in reversed(alturas)]
        claro, oscuro = (tuple(round(p + (q - p) * luz) for p, q in zip(a, b)) for a, b in (((40, 70, 126), (92, 138, 214)), ((16, 30, 62), (38, 66, 122))))
        l.forma(puntos, tono(claro, oscuro, y0, y1))
        desde = hasta
    # La sombra que deja en el fondo y el cordón
    for k, (alto, c) in enumerate(((2.6, (140, 82, 20)), (1.7, (246, 196, 96)))):
        l.caja(min(borde, borde + hacia * 6.2), nudo - 1.3 + 0.1 * k, 6.2, alto, 0.9, c)


def cuerpo(color, crece):
    """La escena, la ficha y el estante. @param crece lo que crecen las dos primeras y baja el estante"""
    l = Lienzo(-4, 18, 184, 202)
    # Tapa las casillas del inventario: aquí no se ve.
    l.caja(-2.2, 18, 180.4, 201, 0, tono((22, 34, 66), NOCHE, 18, 200))
    x, y, w, h = ESCENA
    h, suelo = h + crece, SUELO + crece
    l.caja(x, y, w, h, 6, (7, 12, 26))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.2, tono((66, 104, 172), (16, 28, 58), y, y + h - 8))
    m = x + w / 2
    # Cortinas recogidas a los lados, focos y tarima
    telon = Lienzo(l.x, l.y, l.w, l.h)
    for lado in (-1, 1):
        cortina(telon, m + lado * (w / 2 - 0.8), -lado, y + 0.8, y + h - 0.8)
    dentro = Lienzo(l.x, l.y, l.w, l.h)
    dentro.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.2, BLANCO)
    telon.im.putalpha(ImageChops.multiply(telon.im.getchannel("A"), dentro.im.getchannel("A")))
    l.im.alpha_composite(telon.im)
    for x0, ancho, a in ((m, 26, 34), (m - 24, 15, 20), (m + 24, 15, 20)):
        foco = Lienzo(l.x, l.y, l.w, l.h)
        foco.forma([(x0 - 2.6, y + 2.4), (x0 + 2.6, y + 2.4), (m + (x0 - m) * 0.3 + ancho, suelo - 1), (m + (x0 - m) * 0.3 - ancho, suelo - 1)], (200, 224, 255, a))
        l.im.alpha_composite(foco.im)
        l.caja(x0 - 3.2, y + 0.8, 6.4, 1.8, 0.9, (255, 240, 196))
    def elipse(dy, rx, ry, c):
        l._capa(lambda d: d.ellipse((*l._p(m - rx, suelo + dy - ry), *l._p(m + rx, suelo + dy + ry)), fill=255), c)
    elipse(3.4, 34, 6.6, (110, 62, 16))
    elipse(1.6, 34, 6.6, (190, 116, 24))
    elipse(0, 34, 6.6, (246, 196, 96))
    elipse(0, 31.6, 5.6, (92, 58, 30))
    elipse(-0.4, 24, 3.9, (112, 72, 38))
    # La ficha, a la derecha
    l.caja(97, y, 74, h, 6, (12, 20, 42))
    puesto.balda(l, 140 + crece, False, 20)
    return puesto.tenir(l.lista(), *color)


def muestras():
    """Los doce colores, centrados en la ficha: algo más juntos que las casillas, para que el marco del elegido quepa entero."""
    l = Lienzo(97, 71, 76, 56)
    for k, c in enumerate(TELAS.values()):
        a, b = 108.5 + 17 * (k % 4), 80 + 18 * (k // 4)
        l.caja(a - 6.4, b - 5.4, 12.8, 12.8, 4.8, tuple(round(v * 0.55) for v in c))
        l.caja(a - 6.4, b - 6.4, 12.8, 12.8, 4.8, tono(tuple(min(255, round(v * 1.18 + 10)) for v in c), c, b - 6, b + 6))
    return l.lista()


#: Lo demás que se puede hacer con lo elegido, entre el estante y el pie. «otro» se tiñe; el verde espera el segundo clic, y en el gris no se puede.
FRANJA = 179
BOTONES = {"otro": None, "verde": (((132, 222, 158), (74, 172, 104)), (36, 104, 60)), "gris": (((112, 122, 146), (84, 94, 118)), (44, 50, 66))}


#: Lo que mide cada uno y el medio píxel con el que empieza el que va en 61,5: entero, dos, el doble de un tercio y los tres tercios.
ANCHOS = {"166": (166, 0), "82": (82, 0), "110": (109.5, 0), "53": (53, 0), "54": (53, 0.5)}


def boton(cual, clase):
    ancho, x = ANCHOS[cual]
    l = Lienzo(0, 0, math.ceil(ancho + x) + 1, 18)
    if clase == "otro":
        puesto.para_tenir(l, x, 0, ancho, ALTO)
    else:
        (a, b), sombra = BOTONES[clase]
        l.caja(x, 1.4, ancho, ALTO + 0.6, 6, sombra)
        l.caja(x, 0, ancho, ALTO, 6, tono(a, b, -1, ALTO + 0.6))
    return l.lista()


def pildora(ancho):
    """Detrás de las flechas y el número de página: más oscura que el panel, sea del color que sea."""
    l = Lienzo(0, 0, ancho + 1, 18)
    l.caja(0, 0, ancho, ALTO, 6, (0, 0, 0, 112))
    return l.lista()


def flecha(lado):
    """@param lado el botón, que se tiñe, o hacia dónde apunta: -1 o 1"""
    l = Lienzo(0, 0, 16, 18)
    if lado == 0:
        puesto.para_tenir(l, 0, 0, 15, ALTO)
    else:
        l.trazo([(7.5 - 1.5 * lado, 4.3), (7.5 + 1.5 * lado, 7.3), (7.5 - 1.5 * lado, 10.3)], 1.5, BLANCO)
    return l.lista()


def etiqueta(clase):
    """Cuelga del estante, bajo cada cosa: la moneda y, debajo, el precio, que escribe el servidor."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.5, 0.6, 17, 16.4, 2.6, (60, 34, 8))
    l.caja(1, 0.9, 16, 15.2, 2.2, (52, 146, 80) if clase == "tuyo" else (9, 15, 32))
    if clase == "tuyo":
        l.trazo([(6.2, 5.6), (8.3, 7.7), (12.1, 3.5)], 1.4, BLANCO)
        l.texto("Tuyo", 9, 13.4, 5.2, BLANCO, "ms")
    elif clase == "premio":
        l.forma([(9 + r * math.sin(math.pi * k / 5), 5.6 - r * math.cos(math.pi * k / 5)) for k in range(10) for r in ((3.8, 1.7)[k % 2],)], CLARO)
        l.texto("Premio", 9, 13.3, 4.4, BLANCO, "ms")
    elif clase == "cuenta":  # Un pincel: cuántos aspectos tiene de esa arma.
        l.trazo([(12.2, 2.2), (9.4, 5)], 1.5, (236, 176, 92))
        l.trazo([(8.9, 5.5), (8.3, 6.1)], 2.5, (176, 190, 214))
        l.forma([(7.2, 5.5), (9, 7.3), (7.4, 8.6), (4.9, 9), (5.6, 7)], (255, 122, 122))
    else:
        moneda(l, 9, 5.4, 3.4)
    return l.lista()


def cerco(w, r):
    """El aro del color elegido."""
    l, dentro = Lienzo(0, 0, w, 18), Lienzo(0, 0, w, 18)
    l.caja(0.2, 0.2, w - 0.4, 17.6, r, BLANCO)
    dentro.caja(1.6, 1.6, w - 3.2, 14.8, r - 1.2, BLANCO)
    im = l.lista()
    im.putalpha(ImageChops.subtract(im.getchannel("A"), dentro.lista().getchannel("A")))
    return im


def relleno(opaco):
    """El color del material, detrás de su arma."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.6, 0.6, 16.8, 16.8, 3, BLANCO)
    im = l.lista()
    im.putalpha(im.getchannel("A").point(lambda a: a * opaco // 255))
    return im


def main():
    for d in ("models/item", "items", "textures/item"):
        (RES / d / "escaparate").mkdir(parents=True, exist_ok=True)
        for viejo in (RES / d / "escaparate").iterdir():
            viejo.unlink()
    for viejo in (RES / "textures/font").glob("escaparate_*.png"):
        viejo.unlink()
    maniqui()
    quieto = np.eye(4)
    for q in sorted((RES / "models/item/arma").glob("*.json")):
        if not q.stem[-1].isdigit() and q.stem not in VACIOS | RETIRADOS:
            if q.stem in COLGADOS and q.stem != "guitarra":
                partes = [("escaparate/maniqui", quieto, False), (f"arma/{q.stem}", en_la_espalda(*COLGADOS[q.stem]), False)]
                vista(q.stem, partes, 0, cabeza=True)
            else:
                vista(q.stem, [(f"arma/{q.stem}", quieto, False)], 180, vaiven=48 if q.stem.startswith("pizza") else None)  # Las pizzas no enseñan la base.
    vista("guitarra_puesta", [("escaparate/maniqui", quieto, False), ("arma/guitarra", en_la_espalda(*COLGADOS["guitarra"]), False)], 0, cabeza=True)
    for q, dibujo in PLATOS.items():
        assert not (RES / "items/escaparate" / f"{q}.json").exists(), f"«{q}» ya es un arma o un juguete: cambia una de las dos claves"
        plato(q, "minecraft:item/generated", dibujo, grosor=2.0, vaiven=34, cabe=76 if q in EN_ALTA else 66)
    plato("tarta", "minecraft:block/cake", caja=((1, 0, 1), (15, 8, 15)), cabeceo=24, cabe=80)
    from generar_mochilas import ALTOS, ESTILOS
    for estilo in ESTILOS:
        for talla in range(3):
            vista(f"mochila_{estilo}_{talla}", [("escaparate/maniqui", quieto, False), (f"mochila/{estilo}_{talla}", en_la_espalda(0, 1 + ALTOS[estilo][talla] / 2, 2.2, 0, 0, 1), True)], 0, cabeza=True)

    letras = iter(range(0xE300, 0xE5FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        # Lo que depende de dónde está el estante va dos veces: con la escena de siempre y con la alta.
        "cuerpo": {q: [piezas(cuerpo(c, a), -4, 18, letras, prov, f"escaparate_{q}{n}") for n, a in enumerate((0, CRECE))] for q, c in TIENDAS.items()},
        "etiquetas": [{q: puesto.suelta(etiqueta(q), 157 + a, letras, prov, f"escaparate_etiqueta_{q}{n}") for q in ("precio", "tuyo", "premio", "cuenta")} for n, a in enumerate((0, CRECE))],
        "pestana": {},
        "colores": piezas(muestras(), 97, 71, letras, prov, "escaparate_colores"),
        "color": [puesto.suelta(cerco(17, 6.7), 71 + 18 * f, letras, prov, f"escaparate_color{f}") for f in range(3)],
        "foco": [puesto.suelta(puesto.foco(), 139 + a, letras, prov, f"escaparate_foco{n}") for n, a in enumerate((0, CRECE))],  # Lo elegido, como en los demás puestos.
        "material": [puesto.suelta(relleno(120), 139 + a, letras, prov, f"escaparate_material{n}") for n, a in enumerate((0, CRECE))],
        "botones": {c: {w: puesto.suelta(boton(w, c), FRANJA, letras, prov, f"escaparate_boton_{c}{w}") for w in ANCHOS} for c in BOTONES},
        "pildora": {w: puesto.suelta(pildora(w), FRANJA, letras, prov, f"escaparate_pildora{w}") for w in (53, 166)},
        "flecha": [puesto.suelta(flecha(k), FRANJA, letras, prov, f"escaparate_flecha{n}") for n, k in enumerate((0, -1, 1))],
    }
    # Como en los demás puestos: la elegida, dorada; las otras, del color de la tienda.
    trozos["pestana"] = {q: {w: puesto.suelta(pestana(w, c), 20, letras, prov, f"escaparate_pestana_{q}{w}") for w in PESTANAS[q == "arsenal"] + (PESTANAS[1] if c is None else ())} for q, c in ({"elegida": None} | TIENDAS).items()}
    textos = [("escaparate_nombre0", 8.5, 46.5), ("escaparate_nombre1", 8.5, 55.5), ("escaparate_tipo", 5.8, 64), ("escaparate_pestana", 7, 29), ("escaparate_pestana_chica", 6, 28.8)]
    textos += [(f"escaparate_linea{k}", 6.0, 74 + 7.4 * k) for k in range(10)] + [("escaparate_boton", 7.0, FRANJA + 9.8), ("escaparate_boton_chico", 6.0, FRANJA + 9.5), ("escaparate_boton_menudo", 5.0, FRANJA + 9.1)]
    # Lo que alimenta un plato, con los muslos de la barra del juego: los suyos, para que siga al paquete de texturas de cada uno.
    trozos["hambre"] = []
    for a in (0, CRECE):
        trozos["hambre"].append([chr(next(letras)) for _ in range(3)])
        prov += [{"type": "bitmap", "file": f"minecraft:gui/sprites/hud/food_{que}.png", "height": 9, "ascent": TITULO[1] - 121 - a, "chars": [c]} for que, c in zip(("empty", "full", "half"), trozos["hambre"][-1])]
    (RES / "font/escaparate.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos += [(f"escaparate_recupera{n}", 5.8, 117.4 + a) for n, a in enumerate((0, CRECE))]
    textos += [(f"escaparate_{nombre}{n}", tam, 157 + a + dy) for n, a in enumerate((0, CRECE)) for nombre, tam, dy in (("precio", 6.0, 13.8), ("precio_largo", 5.0, 13.4), ("cuenta", 5.0, 13.5))]
    medidas = dict(escritura(*t) for t in textos)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_escaparate.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


def pestana(ancho, color):
    """@param color el de la tienda, o None si es la elegida"""
    l = Lienzo(0, 20, ancho + 1, 15)
    puesto.pestanas(l, (("", 0, ancho),), -1 if color else 0)
    return puesto.tenir(l.lista(), *color) if color else l.lista()


if __name__ == "__main__":
    main()
