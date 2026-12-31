#!/usr/bin/env python3
"""El escaparate de las tiendas (MenuEscaparate.java): el fondo, los botones y lo que se enseña en grande, que gira sobre su peana o puesto en un maniquí.

  python3 herramientas/generar_escaparate.py

Cada cosa en grande es un objeto con una postura por cada paso de la vuelta; el servidor va diciendo cuál toca. Todas usan la misma forma: solo cambia cómo está girada.
"""
import json
import math
import sys

import numpy as np
from PIL import Image

import puesto
from cupon import GRANATE, ROSA, ROSA2, cupon, euro
from generar_menu_calvomatica import CLARO, HONDO, escritura, moneda
from generar_menu_ivy import BLANCO, BRONCE, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, TINTA, TITULO, Lienzo, piezas, tono
from generar_mochilas import COLORES as TELAS

#: Las mismas cifras que en MenuEscaparate.java.
PASOS = 90
#: El hueco iluminado, y dónde cae la casilla que lleva el objeto.
ESCENA = (5, 36, 90, 100)
CASILLA = (52, 80)
SUELO = 125.5
#: Lo más que puede medir en pantalla: ancho y alto.
CABE = (80, 80)
#: Desde cuánto por encima se mira, en grados.
CABECEO = 14
TIENDAS = {q: puesto.COLORES[q] for q in ("bazar", "sastreria", "comida", "instrumentos", "arsenal")}
VACIOS = {"pompa"}
#: Los platos sin escultura: el dibujo del juego, con cuerpo y vaivén, para que siempre se vea de cara. La clave es la de Armeria.java.
PLATOS = {
    "filete": "minecraft:item/cooked_beef", "chuletas": "minecraft:item/cooked_porkchop", "cordero": "minecraft:item/cooked_mutton", "pollo": "minecraft:item/cooked_chicken", "salmon": "minecraft:item/cooked_salmon", "conejo": "minecraft:item/cooked_rabbit",
    "hamburguesa": "farmersdelight:item/hamburger", "pasta": "farmersdelight:item/pasta_with_meatballs", "galletas_miel": "farmersdelight:item/honey_cookie",
    "pan": "minecraft:item/bread", "manzanas": "minecraft:item/apple", "zanahorias_oro": "minecraft:item/golden_carrot", "manzanas_oro": "minecraft:item/golden_apple", "galletas": "minecraft:item/cookie", "tarta_calabaza": "minecraft:item/pumpkin_pie",
}
#: Lo que va en el maniquí: los mismos números que COLGADOS, en juego/Espalda.java.
COLGADOS = {"guitarra": (0, 5.5, 3.1, 0, -38, 0.42), "alas": (0, 4, 2.6, 0, 0, 0.62), "buho": (5.6, -4.6, 0.4, 180, 0, 0.36), "farol": (-9, -6, 4, 180, 0, 0.4)}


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


def vista(nombre, partes, desde, medida=None, vaiven=None):
    """@param partes el modelo, su sitio y si va teñido  @param desde los grados con los que empieza la vuelta"""
    p = np.concatenate([(m @ puntos(q).T).T for q, m, _ in partes])[:, :3]
    if medida is not None:
        p = medida
    bajo, alto = p[:, 1].min(), p[:, 1].max()
    centro = (p.min(0) + p.max(0)) / 2
    radio = np.hypot(p[:, 0] - centro[0], p[:, 2] - centro[2]).max()
    k = min(CABE[1] / (alto - bajo), CABE[0] / (2 * radio))
    # Lo que no llega con el tope del juego (4) se agranda en la propia vuelta.
    fuera = min(4, k)
    dentro = k / fuera
    y0 = -(SUELO - CASILLA[1]) + (alto - bajo) / 2 * k * math.cos(math.radians(CABECEO)) + 3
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
        # Cuello y su remate
        ("tela2", (6.6, 24, 6.8), (9.4, 25.4, 9.2)), ("madera", (6.3, 25.4, 6.5), (9.7, 26, 9.5)), ("madera2", (7.1, 26, 7.1), (8.9, 27.2, 8.9)), ("laton", (7.5, 27.2, 7.5), (8.5, 28, 8.5)),
        # El pie
        ("madera2", (6, 10.2, 7), (10, 10.8, 9)), ("laton", (7.1, 9.4, 7.1), (8.9, 10.2, 8.9)), ("madera", (7.4, 1, 7.4), (8.6, 9.4, 8.6)), ("madera2", (6.6, 0.6, 6.6), (9.4, 1.6, 9.4)),
        ("madera", (2.6, 0, 7.3), (13.4, 0.9, 8.7)), ("madera", (7.3, 0, 2.6), (8.7, 0.9, 13.4)),
    ]
    caras = ("north", "south", "east", "west", "up", "down")
    elementos = [{"from": list(a), "to": list(b), "faces": {c: {"uv": [donde[t][0], donde[t][1], donde[t][0] + 4, donde[t][1] + 4], "texture": "#t"} for c in caras}} for t, a, b in piezas_]
    (RES / "models/item/escaparate/maniqui.json").write_text(json.dumps({"textures": {"t": "calvoscraft:item/escaparate/maniqui", "particle": "calvoscraft:item/escaparate/maniqui"}, "elements": elementos}, separators=(",", ":")) + "\n")


def en_la_espalda(x, y, z, vuelta, ladea, escala):
    """Igual que en cliente/CapaEspalda.java: allí se mide a su izquierda, hacia abajo y hacia atrás. El maniquí mira hacia z negativa."""
    cuerpo = mueve(8, CUELLO, 8) @ np.diag((-1.0, -1, 1, 1))
    return cuerpo @ mueve(x, y, z) @ gira("x", 180) @ gira("y", vuelta) @ gira("z", ladea) @ crece(escala) @ mueve(-8, -8, -8)


# --- El dibujo ------------------------------------------------------------------------------------------------------

def cuerpo(color, estante):
    """@param estante si caben en una fila: van en un estante, con su precio debajo"""
    l = Lienzo(-4, 18, 184, 202)
    # Tapa las casillas del inventario: aquí no se ve.
    l.caja(-2.2, 18, 180.4, 201, 0, tono((22, 34, 66), NOCHE, 18, 200))
    x, y, w, h = ESCENA
    l.caja(x, y, w, h, 6, (7, 12, 26))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.2, tono((66, 104, 172), (16, 28, 58), y, y + h - 8))
    m = x + w / 2
    # Cortinas a los lados, focos y tarima
    for lado in (-1, 1):
        for k in range(3):
            a = m + lado * (w / 2 - 1.4 - k * 3.1)
            l.caja(a - 1.7, y + 0.8, 3.4, h - 17 - k * 5, 1.6, tono((58, 92, 158), (26, 46, 92), y, y + h) if k % 2 else tono((44, 72, 128), (20, 36, 74), y, y + h))
    for x0, ancho, a in ((m, 26, 34), (m - 24, 15, 20), (m + 24, 15, 20)):
        foco = Lienzo(l.x, l.y, l.w, l.h)
        foco.forma([(x0 - 2.6, y + 2.4), (x0 + 2.6, y + 2.4), (m + (x0 - m) * 0.3 + ancho, SUELO - 1), (m + (x0 - m) * 0.3 - ancho, SUELO - 1)], (200, 224, 255, a))
        l.im.alpha_composite(foco.im)
        l.caja(x0 - 3.2, y + 0.8, 6.4, 1.8, 0.9, (255, 240, 196))
    def elipse(dy, rx, ry, c):
        l._capa(lambda d: d.ellipse((*l._p(m - rx, SUELO + dy - ry), *l._p(m + rx, SUELO + dy + ry)), fill=255), c)
    elipse(3.4, 34, 6.6, (110, 62, 16))
    elipse(1.6, 34, 6.6, (190, 116, 24))
    elipse(0, 34, 6.6, (246, 196, 96))
    elipse(0, 31.6, 5.6, (92, 58, 30))
    elipse(-0.4, 24, 3.9, (112, 72, 38))
    # La ficha, a la derecha
    l.caja(97, y, 74, h, 6, (12, 20, 42))
    if estante:
        puesto.balda(l, 140, False, 20)
    else:
        l.caja(5, 138.2, 166, 38, 5, (12, 20, 42))
        for f in range(2):
            for c in range(9):
                l.caja(8 + 18 * c - 0.4, 140 + 18 * f - 0.4, 16.8, 16.8, 3, (28, 42, 78))
    return puesto.tenir(l.lista(), *color)


def muestras():
    """Los doce colores, centrados en la ficha: algo más juntos que las casillas, para que el marco del elegido quepa entero."""
    l = Lienzo(97, 71, 76, 56)
    for k, c in enumerate(TELAS.values()):
        a, b = 108.5 + 17 * (k % 4), 80 + 18 * (k // 4)
        l.caja(a - 6.4, b - 5.4, 12.8, 12.8, 3.6, tuple(round(v * 0.55) for v in c))
        l.caja(a - 6.4, b - 6.4, 12.8, 12.8, 3.6, tono(tuple(min(255, round(v * 1.18 + 10)) for v in c), c, b - 6, b + 6))
    return l.lista()


BOTONES = {"oro": ((CLARO, ORO2), BRONCE), "verde": (((132, 222, 158), (74, 172, 104)), (36, 104, 60)), "gris": (((112, 122, 146), (84, 94, 118)), (44, 50, 66)), "azul": (((92, 138, 214), (54, 92, 164)), (24, 44, 88)), "cupon": ((ROSA, ROSA2), GRANATE)}


def boton(ancho, clase, alto=14.4):
    l = Lienzo(0, 0, ancho + 1, math.ceil(alto) + 2)
    (a, b), sombra = BOTONES[clase]
    l.caja(0.2, 1.4, ancho - 0.4, alto, 5, sombra)
    l.caja(0.2, 0.2, ancho - 0.4, alto, 5, tono(a, b, -1, alto + 0.6))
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
    elif clase == "cupon":
        cupon(l, 9, 4.9, 3.9)
    else:
        moneda(l, 9, 5.4, 3.4)
    return l.lista()


def cerco(ancho=18):
    l = puesto.marco(ancho, 4)
    return l


def relleno(opaco=255):
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.6, 0.6, 16.8, 16.8, 3, BLANCO)
    im = l.lista()
    im.putalpha(im.getchannel("A").point(lambda a: a * opaco // 255))
    return im


# --- Los cupones ----------------------------------------------------------------------------------------------------

#: El cupón dentro de un texto: la misma letra que CUPON, en juego/Lamina.java.
CUPON = "\ue0c0"


def monedero():
    """Encima del de las monedas mientras los precios se ven en cupones."""
    l = Lienzo(118, -5, 56, 18)  # El juego no admite que suba más de lo que mide.
    # Algo más alto, para que no asomen sus monedas.
    l.caja(118, -4.9, 55, 15.3, 6.2, tono((255, 196, 196), ROSA2, -5, 10))
    l.caja(118.9, -4, 53.2, 13.5, 5.4, (44, 10, 24))
    cupon(l, 126.2, 2.6, 6.2)
    return l.lista()


def elige(cupones):
    """El botón que cambia los precios de monedas a cupones."""
    l = Lienzo(100, 110, 69, 17)
    l.caja(100.5, 111, 67, 14.6, 5.2, (3, 6, 14))
    l.caja(101, 111.4, 66, 13.4, 4.8, (30, 44, 84))
    x = 134.2 if cupones else 102
    l.caja(x, 113.4, 31.8, 11, 4, GRANATE if cupones else BRONCE)
    l.caja(x, 112.2, 31.8, 11, 4, tono(ROSA, ROSA2, 112, 124) if cupones else tono(CLARO, ORO2, 112, 124))
    moneda(l, 107.4, 117.4, 3.3)
    cupon(l, 139.8, 117.6, 3.7)
    return l.lista()


def indicacion():
    """Señala el botón a quien aún no lo ha pulsado en esa tienda."""
    l = Lienzo(98, 85, 73, 28)
    for baja, c in ((1.2, (90, 50, 10)), (0, (255, 246, 214))):
        l.caja(99, 85.6 + baja, 70, 20.4, 5, c)
        l.forma([(145, 105 + baja), (155, 105 + baja), (150, 110.4 + baja)], c)
    return l.lista()


def con_cupones(tam, nombre, y):
    """Añade a una letra el cupón y el euro, que Fredoka no trae. Devuelve lo que avanza cada uno, en sextos de píxel."""
    archivo = RES / f"font/{nombre}.json"
    datos = json.loads(archivo.read_text())
    avances = {}
    for c, q, ancho in ((CUPON, "cupon", tam * 1.4), ("€", "euro", tam * 0.75)):
        arriba, alto = math.floor(y - tam * 1.15), math.ceil(tam * 1.6)
        l = Lienzo(0, arriba, math.ceil(ancho), alto)
        if q == "cupon":
            cupon(l, ancho / 2, y - tam * 0.34, tam * 0.64)
        else:
            euro(l, tam * 0.03, y, tam, BLANCO)
        im = l.lista().crop((0, 0, round(ancho * E), alto * E))
        if im.getpixel((im.width - 1, 0))[3] == 0:
            im.putpixel((im.width - 1, 0), (0, 0, 0, 1))
        dibujo = f"escaparate_{q}_{tam:g}_{round((y - arriba) * 10)}"
        im.save(RES / f"textures/font/{dibujo}.png", optimize=True)
        datos["providers"].insert(1, {"type": "bitmap", "file": f"calvoscraft:font/{dibujo}.png", "height": alto, "ascent": TITULO[1] - arriba, "chars": [c]})
        # La cuenta del juego: lo que mide, redondeado, y un punto más.
        avances[c] = (math.floor(im.width / E + 0.5) + 1) * 6
    archivo.write_text(json.dumps(datos, indent=1) + "\n")
    return avances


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
        if not q.stem[-1].isdigit() and q.stem not in VACIOS:
            if q.stem in COLGADOS and q.stem != "guitarra":
                partes = [("escaparate/maniqui", quieto, False), (f"arma/{q.stem}", en_la_espalda(*COLGADOS[q.stem]), False)]
                vista(q.stem, partes, 0)
            else:
                vista(q.stem, [(f"arma/{q.stem}", quieto, False)], 180, vaiven=48 if q.stem.startswith("pizza") else None)  # Las pizzas no enseñan la base.
    vista("guitarra_puesta", [("escaparate/maniqui", quieto, False), ("arma/guitarra", en_la_espalda(*COLGADOS["guitarra"]), False)], 0)
    for q, dibujo in PLATOS.items():
        assert not (RES / "items/escaparate" / f"{q}.json").exists(), f"«{q}» ya es un arma o un juguete: cambia una de las dos claves"
        plato(q, "minecraft:item/generated", dibujo, grosor=2.0, vaiven=34)
    plato("tarta", "minecraft:block/cake", caja=((1, 0, 1), (15, 8, 15)), cabeceo=24, cabe=72)
    from generar_mochilas import ALTOS, ESTILOS
    for estilo in ESTILOS:
        for talla in range(3):
            vista(f"mochila_{estilo}_{talla}", [("escaparate/maniqui", quieto, False), (f"mochila/{estilo}_{talla}", en_la_espalda(0, 1 + ALTOS[estilo][talla] / 2, 2.2, 0, 0, 1), True)], 0)

    letras = iter(range(0xE300, 0xE5FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "cuerpo": {q: [piezas(cuerpo(c, e), -4, 18, letras, prov, f"escaparate_{q}{e:d}") for e in (False, True)] for q, c in TIENDAS.items()},
        "etiquetas": {q: puesto.suelta(etiqueta(q), 157, letras, prov, f"escaparate_etiqueta_{q}") for q in ("precio", "tuyo", "premio", "cupon")},
        "pestana": {},
        "colores": piezas(muestras(), 97, 71, letras, prov, "escaparate_colores"),
        "color": [puesto.suelta(cerco(17), 71 + 18 * f, letras, prov, f"escaparate_color{f}") for f in range(3)],
        "cerco": [puesto.suelta(cerco(), 139 + 18 * f, letras, prov, f"escaparate_cerco{f}") for f in range(2)],
        "relleno": [puesto.suelta(relleno(), 139 + 18 * f, letras, prov, f"escaparate_relleno{f}") for f in range(2)],
        "material": [puesto.suelta(relleno(120), 139 + 18 * f, letras, prov, f"escaparate_material{f}") for f in range(2)],
        "monedero": puesto.suelta(monedero(), -5, letras, prov, "escaparate_monedero"),
        "elige": [piezas(elige(k), 100, 110, letras, prov, f"escaparate_elige{k:d}") for k in (False, True)],
        "indicacion": piezas(indicacion(), 98, 85, letras, prov, "escaparate_indicacion"),
        "botones": {c: [[puesto.suelta(boton(w, c), y, letras, prov, f"escaparate_boton_{c}{f}{w}") for w in (166, 82)] for f, y in enumerate((179, 198))] for c in BOTONES},
        "alto": {c: puesto.suelta(boton(166, c, 33.6), 179, letras, prov, f"escaparate_alto_{c}") for c in BOTONES},
    }
    trozos["pestana"] = {c: {w: puesto.suelta(boton_chico(w, c), 20, letras, prov, f"escaparate_pestana_{c}{w}") for w in (54, 81, 37, 34, 52)} for c in ("oro", "azul")}
    (RES / "font/escaparate.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("escaparate_nombre0", 8.5, 46.5), ("escaparate_nombre1", 8.5, 55.5), ("escaparate_tipo", 5.8, 64), ("escaparate_pestana", 7, 29), ("escaparate_pestana_chica", 6, 28.8), ("escaparate_elige", 5, 119.5), ("escaparate_indica0", 6.2, 94.2), ("escaparate_indica1", 6.2, 101.8)]
    textos += [(f"escaparate_linea{k}", 6.0, 74 + 7.4 * k) for k in range(8)] + [("escaparate_boton0", 7.0, 188.6), ("escaparate_boton1", 7.0, 207.6), ("escaparate_boton0_chico", 6.0, 188.4), ("escaparate_boton1_chico", 6.0, 207.4), ("escaparate_alto", 10.0, 199.6), ("escaparate_alto_chico", 7.0, 198.6), ("escaparate_precio", 6.0, 170.8), ("escaparate_precio_largo", 5.0, 170.4)]
    medidas = dict(escritura(*t) for t in textos)
    for nombre, tam, y in textos:
        if nombre.startswith(("escaparate_boton", "escaparate_alto")):
            medidas[str(float(tam))] |= con_cupones(tam, nombre, y)
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_escaparate.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


def boton_chico(ancho, clase):
    l = Lienzo(0, 0, ancho + 1, 15)
    (a, b), sombra = BOTONES[clase]
    l.caja(0.2, 1.4, ancho - 0.4, 12.4, 5, sombra)
    l.caja(0.2, 0.2, ancho - 0.4, 12.4, 5, tono(a, b, -1, 13))
    return l.lista()


if __name__ == "__main__":
    main()
