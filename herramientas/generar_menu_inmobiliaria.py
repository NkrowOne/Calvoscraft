#!/usr/bin/env python3
"""Dibuja la inmobiliaria: las parcelas en venta y la ficha de cada una, con su sitio en el plano. La cabecera y las pestañas son las de todos los puestos (puesto.py) y los botones de abajo, los de las misiones.

Hay que repetirlo si cambia alguna parcela o calle de la ciudad. Los barrios y sus colores son los de los carteles (plano_ciudad.py).
    python3 generar_menu_inmobiliaria.py
"""
import json

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont

import puesto
from generar_menu_ivy import BLANCO, CARTA, CARTA2, E, ENCENDIDA, ESPACIOS, LINEA, LUZ, ORO, RAIZ, RES, SUAVE, TITULO, Lienzo, letra, moneda, piezas
from generar_menu_misiones import DATOS, FINO, Hoja
from generar_menu_monedas import LETRAS
from plano_ciudad import BARRIOS, NOMBRES, barrio, datos, mascara, suelo

SOMBRA = (10, 16, 32)
#: Texto, dónde empieza y cuánto mide cada pestaña. A la derecha queda sitio para el botón de la zona.
PESTANAS = (("Medianas", 5, 37.5), ("Grandes", 44, 34.5), ("Mis parcelas", 80, 52))
#: Lo que va a la derecha del plano: dónde empieza y cuánto mide.
DERECHA, ANCHO = 97.5, 73.5
#: Los barrios que se pueden elegir, de norte a sur.
ZONAS = ("norte", "oeste", "este", "sur", "artes")
FILAS = [35.2 + 18 * n for n in range(5)]
#: El plano: dónde va en el menú y qué trozo de la ciudad enseña, en bloques.
PX, PY, PW, PH = 8, 38, 83, 151.5
X0, X1, Z0, Z1 = -226, 226, -346, 506
K = min(PW / (X1 - X0), PH / (Z1 - Z0))
OX, OY = PX + (PW - K * (X1 - X0)) / 2, PY + (PH - K * (Z1 - Z0)) / 2


def en(x, z):
    """De bloques de la ciudad a puntos del menú."""
    return OX + (x - X0) * K, OY + (z - Z0) * K


def pestana(n):
    l = Lienzo(4, 19, 168, 16)
    puesto.pestanas(l, PESTANAS, n)
    return l.lista()


def tarjeta(l, x, y, w, h, r=6):
    l.caja(x, y, w, h, r, CARTA)


def fila(y, con_precio):
    l = Lienzo(4, round(y - 1), 168, 19)
    tarjeta(l, 5, y, 166, 16.6)
    if con_precio:
        moneda(l, 129, y + 8, 4.4)
    l.trazo([(163, y + 5.3), (165.6, y + 8), (163, y + 10.7)], 1.1, SUAVE)
    return l.lista()


def mas():
    """La última línea, cuando hay más páginas."""
    y = FILAS[4]
    l = Lienzo(4, round(y - 1), 168, 19)
    l.trazo([(130, y + 6.8), (132.6, y + 9.4), (135.2, y + 6.8)], 1.1, SUAVE)
    return l.lista()


def ficha(color):
    """El cuadro del número, del color del barrio."""
    l = Lienzo(0, 0, 16, 14)
    l.caja(0.4, 0.4, 15, 13, 3.6, color)
    return l.lista()


def etiqueta(b):
    """El nombre del barrio, como en su cartel."""
    l = Lienzo(0, 0, 51, 9)
    l.caja(0.4, 0, 49, 7.4, 2.4, BARRIOS[b])
    l.texto(f"Barrio {NOMBRES[b]}", 24.9, 5.5 if b == "artes" else 5.6, 5.3 if b == "artes" else 5.8, BLANCO, "ms")
    return l.lista()


def filtro(b):
    """El botón que abre las zonas, con la que está elegida."""
    l = Lienzo(134, 19, 38, 16)
    if b == "todas":
        puesto.boton(l, 134.4, 36.6)
    else:
        l.caja(134.4, 20.2, 36.6, 12.4, 6, BARRIOS[b])
    l.texto(NOMBRES.get(b, "Zona").removeprefix("de las "), 149.4, 29, 7, BLANCO, "ms")
    l.trazo([(162, 25.2), (164.4, 27.6), (166.8, 25.2)], 1.1, BLANCO)
    return l.lista()


def linea(l, b, y):
    l.caja(DERECHA + 3, y + 3.6, 34, 9.4, 2.8, BARRIOS[b])
    l.texto(NOMBRES[b].replace("de las", "Las"), DERECHA + 20, y + 10.4, 6, BLANCO, "ms")


def zonas():
    """Para elegir una: el plano, con cada barrio de su color, y sus nombres."""
    l = Lienzo(4, 19, 168, 176)
    mapa(l, 1)
    l.texto("Barrios", 7, 29.4, 9.4, BLANCO)
    for b, y in zip(ZONAS, FILAS):
        tarjeta(l, DERECHA, y, ANCHO, 16.6)
        linea(l, b, y)
    tarjeta(l, DERECHA, 139.5, ANCHO, 53.5, 6)
    return l.lista()


def marco(b):
    """La zona elegida, encendida, sin marco."""
    y = FILAS[ZONAS.index(b)]
    l = Lienzo(97, int(y), 75, 19)
    l.caja(DERECHA, y, ANCHO, 16.6, 6, LUZ)
    l.caja(DERECHA + 0.7, y + 0.7, ANCHO - 1.4, 15.2, 5.3, ENCENDIDA)
    linea(l, b, y)
    return l.lista()


def terreno(l, x, y, k=1.0):
    """Una parcela en venta, con su cartel y su moneda. @param x, y el centro de su suelo"""
    def p(a, b):
        return x + (a - 88) * k, y + (b - 70) * k

    l.forma([p(60, 70), p(88, 60.6), p(116, 70), p(88, 79.4)], (92, 168, 108))
    l.forma([p(60, 70), p(88, 79.4), p(88, 83.4), p(60, 74)], (112, 80, 56))
    l.forma([p(116, 70), p(88, 79.4), p(88, 83.4), p(116, 74)], (92, 64, 46))
    l.caja(*p(86.9, 56), 2.2 * k, 15.4 * k, 0.6, (164, 122, 78))
    l.caja(*p(74.5, 42.2), 27 * k, 15.6 * k, 2.4 * k, (124, 84, 48))
    l.caja(*p(75.5, 43), 25 * k, 13.6 * k, 1.8 * k, (240, 208, 154))
    moneda(l, *p(88, 49.6), 5 * k)


def casa(l, x, y, k=1.0):
    """Una casa sobre su parcela, vista desde una esquina."""
    def p(a, b):
        return x + (a - 88) * k, y + (b - 70) * k

    l.forma([p(56, 70), p(88, 59.4), p(120, 70), p(88, 80.6)], (92, 168, 108))
    l.forma([p(56, 70), p(88, 80.6), p(88, 84.6), p(56, 74)], (112, 80, 56))
    l.forma([p(120, 70), p(88, 80.6), p(88, 84.6), p(120, 74)], (92, 64, 46))
    # Paredes, con el alero por encima
    l.forma([p(70, 52), p(88, 58), p(88, 74), p(70, 68)], (240, 222, 188))
    l.forma([p(106, 52), p(88, 58), p(88, 74), p(106, 68)], (208, 184, 146))
    l.forma([p(88, 58), p(97, 41), p(106, 52)], (208, 184, 146))
    # Tejado a dos aguas
    l.forma([p(67, 53.4), p(88, 60.4), p(97.4, 41.4), p(77.4, 35)], (206, 84, 66))
    l.forma([p(97.4, 41.4), p(108.8, 53.2), p(106.6, 54), p(97, 44.2), p(89.6, 60.2), p(88, 60.4)], (164, 58, 48))
    # Chimenea, ventanas y puerta
    l.forma([p(78, 32), p(82, 33.3), p(82, 41), p(78, 39.7)], (150, 96, 76))
    l.forma([p(82, 33.3), p(84.6, 32.4), p(84.6, 41), p(82, 41.8)], (118, 72, 58))
    for a in (72.6, 80.6):
        l.forma([p(a, 57.4), p(a + 4.8, 59), p(a + 4.8, 65), p(a, 63.4)], (255, 226, 132))
    l.forma([p(94, 60.6), p(100, 58.6), p(100, 70), p(94, 72)], (122, 78, 46))
    # Dos arbustos
    for a, b, r in ((62.6, 69, 3.6), (112, 68.6, 3.2)):
        l.disco(*p(a, b), r * k, (64, 132, 82))
        l.disco(*p(a - 0.8, b - 1), r * 0.62 * k, (98, 170, 108))


def vacio():
    """Cuando no hay ninguna: una casa con su jardín."""
    l = Lienzo(4, 34, 168, 93)
    tarjeta(l, 5, 35.2, 166, 89.8, 6)
    casa(l, 88, 82.6, 1.08)
    return l.lista()


def sobra(n):
    """Lo mismo, debajo de una o dos en venta: si no, media lista quedaría vacía."""
    y = FILAS[n]
    l = Lienzo(4, round(y) - 1, 168, 128 - round(y))
    tarjeta(l, 5, y, 166, 125 - y, 6)
    casa(l, 88, *((93, 0.9) if n == 1 else (99, 0.62)))
    return l.lista()


def oficial():
    """La ficha de la lista: las parcelas que vende la ciudad."""
    l = Lienzo(4, 138, 168, 57)
    terreno(l, 36, 172, 0.88)
    return l.lista()


def mapa(l, viveza):
    """El plano de la ciudad, a la izquierda. viveza: cuánto color llevan los barrios, de 0 a 1."""
    l.caja(5, 34.5, 89, 158.5, 6, CARTA2)
    l.caja(5.8, 35.3, 87.4, 156.9, 5.3, (24, 36, 62))
    m, paleta, r, norte, sur = suelo()
    s = l._p(1, 0)[0] - l._p(0, 0)[0]
    calle = np.isin(m, [i for i, b in enumerate(paleta) if any(q in b for q in ("andesite", "smooth_stone", "deepslate", "quartz", "stone_brick", "gravel", "dirt_path", "concrete", "froglight"))])
    xs, zs = np.meshgrid(np.arange(-r, r), np.arange(-norte, sur), indexing="ij")
    calle &= ~((np.abs(xs) < 97) & ((zs > -120) & (zs < -64) | (zs > 86) & (zs < 128)))
    agua = np.isin(m, [i for i, b in enumerate(paleta) if "water" in b])
    forma = Image.new("L", l.im.size)
    ImageDraw.Draw(forma).rounded_rectangle([*l._p(*en(X0, Z0)), *l._p(*en(X1, Z1))], 14 * K * s, fill=255)
    capa = Image.new("RGBA", l.im.size, (44, 70, 78, 255))
    l.im.paste(capa, mask=forma)
    for que, color in ((calle, (86, 104, 142)), (agua, (70, 134, 190))):
        mas = Image.new("L", l.im.size)
        mas.paste(mascara(que, K * s), tuple(round(v) for v in l._p(*en(-r, -norte))))
        l.im.paste(Image.new("RGBA", l.im.size, color + (255,)), mask=ImageChops.multiply(mas, forma))
    for p in datos()["parcelas"]:
        a, b = en(p["x"], p["z"])
        c = tuple(round(viveza * v + (1 - viveza) * w) for v, w in zip(BARRIOS[barrio(p)], (24, 36, 62)))
        l.caja(a, b, p["l"] * K, p["l"] * K, 0.5 if p["l"] < 70 else 0.9, c)
    x, y = en(0, 0)
    l.disco(x, y, 1.9, SOMBRA)
    l.disco(x, y, 1.4, ORO)


def plano(alto):
    """La ficha de una parcela: el plano a la izquierda y la tarjeta de los datos a la derecha. @param alto hasta dónde llega la tarjeta: debajo van uno o dos botones"""
    l = Lienzo(4, 34, 168, 161)
    mapa(l, 0.62)
    tarjeta(l, DERECHA, 34.5, ANCHO, alto - 34.5, 6)
    l.caja(DERECHA + 7, 99, ANCHO - 14, 0.7, 0.3, LINEA)
    moneda(l, DERECHA + 12.6, 117.4, 5.4)
    return l.lista()


def senalada(p, x0, y0):
    """La parcela, encendida, y una chincheta sobre ella."""
    l = Lienzo(x0, y0, 20, 18)
    a, b = en(p["x"], p["z"])
    n = p["l"] * K
    l.caja(a - 0.7, b - 0.7, n + 1.4, n + 1.4, 1, SOMBRA)
    l.caja(a, b, n, n, 0.7, BLANCO)
    x, y = a + n / 2, b + n / 2
    l.forma([(x - 2.6, y - 4.4), (x + 2.6, y - 4.4), (x, y + 0.6)], SOMBRA)
    l.disco(x, y - 5.4, 3.3, SOMBRA)
    l.forma([(x - 2, y - 4.6), (x + 2, y - 4.6), (x, y - 0.4)], (247, 92, 92))
    l.disco(x, y - 5.4, 2.6, (247, 92, 92))
    l.disco(x, y - 5.4, 1, BLANCO)
    return l.lista()


def accion(y, icono, texto):
    """Un botón debajo de los datos."""
    l = Lienzo(97, int(y), 75, 18)
    l.caja(DERECHA, y + 0.9, ANCHO, 15.4, 6, SOMBRA)
    l.caja(DERECHA, y, ANCHO, 15.4, 6, LINEA)
    l.caja(DERECHA + 0.8, y + 0.8, ANCHO - 1.6, 13.8, 5.2, CARTA2)
    ancho = letra(6.6).getlength(texto) / (E * 3)
    i = DERECHA + (ANCHO - ancho - 11) / 2
    icono(l, i + 4, y + 7.7)
    l.texto(texto, i + 11, y + 10.1, 6.6, BLANCO)
    return l.lista()


#: Los dos botones de una parcela, en las dos últimas filas.
BOTONES = (157.6, 175.6)


def i_ojo(l, x, y):
    l.forma([(x - 4.4, y), (x - 2, y - 2.4), (x, y - 3), (x + 2, y - 2.4), (x + 4.4, y), (x + 2, y + 2.4), (x, y + 3), (x - 2, y + 2.4)], BLANCO)
    l.disco(x, y, 1.6, CARTA2)


def i_lapiz(l, x, y):
    l.trazo([(x - 2.2, y + 2.2), (x + 2.2, y - 2.2)], 2, BLANCO)
    l.forma([(x - 3.8, y + 3.8), (x - 3.2, y + 0.9), (x - 0.9, y + 3.2)], BLANCO)


def main():
    for viejo in (RES / "textures/font").glob("inmo_*.png"):
        viejo.unlink()
    letras = iter(range(0xE600, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"inmo_{nombre}")

    trozos = {
        "pestanas": [pieza(pestana(n), 4, 19, f"pestana{n}") for n in range(3)],
        "filas": [[pieza(fila(y, q), 4, round(y - 1), f"fila{f}{q:d}") for q in (False, True)] for f, y in enumerate(FILAS)],
        "numeros": [], "vacio": pieza(vacio(), 4, 34, "vacio"), "sobra": [pieza(sobra(n), 4, round(FILAS[n]) - 1, f"sobra{n}") for n in (1, 2)], "planos": [pieza(plano(q), 4, 34, f"plano{q}") for q in (173, 155)], "oficial": pieza(oficial(), 4, 138, "oficial"), "mas": pieza(mas(), 4, round(FILAS[4] - 1), "mas"),
        "visitar": pieza(accion(BOTONES[1], i_ojo, "Visitar"), 97, int(BOTONES[1]), "visitar"),
        "precio": pieza(accion(BOTONES[0], i_lapiz, "Cambiar el precio"), 97, int(BOTONES[0]), "precio"),
        "sitios": {}, "zonas": pieza(zonas(), 4, 19, "zonas"),
        "marcos": {b: pieza(marco(b), 97, int(y), f"marco_{b}") for b, y in zip(ZONAS, FILAS)}, "zonas_orden": ZONAS,
        "filtros": {b: pieza(filtro(b), 134, 19, f"filtro_{b}") for b in ("todas", *ZONAS)},
    }
    for f, y in enumerate(FILAS):
        h = Hoja(f"numero{f}", [ficha(BARRIOS[b]) for b in ZONAS], round(y + 1), letras, prov, "inmo")
        trozos["numeros"].append({b: h.en(i, 7) for i, b in enumerate(ZONAS)})
    h = Hoja("etiqueta_ficha", [etiqueta(b) for b in ZONAS], 22, letras, prov, "inmo")
    trozos["etiqueta"] = {b: h.en(i, 117) for i, b in enumerate(ZONAS)}
    alturas = {}
    for p in datos()["parcelas"]:
        if p["t"]:
            alturas.setdefault(int(en(0, p["z"] + p["l"] / 2)[1] - 9), []).append(p)
    for y0, todas in sorted(alturas.items()):
        for i in range(0, len(todas), 4):  # Como mucho, 1024 píxeles de ancho.
            sitios = [int(en(p["x"] + p["l"] / 2, 0)[0]) - 10 for p in todas[i:i + 4]]
            h = Hoja(f"sitio{y0}_{i}", [senalada(p, x, y0) for p, x in zip(todas[i:i + 4], sitios)], y0, letras, prov, "inmo")
            trozos["sitios"] |= {str(p["id"]): h.en(k, sitios[k]) for k, p in enumerate(todas[i:i + 4])}
    fuentes = RES / "font"
    (fuentes / "inmo_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    renglones = [(f"{n}{i}", tam, y + dy) for i, y in enumerate(FILAS) for n, tam, dy in (("numero", 7, 10.4), ("fila", 7, 7.3), ("nota", 5.6, 13.6), ("precio", 7.6, 10.7))]
    for nombre, tam, y in (*renglones, *((f"cuantas{i}", 5.6, y + 10.6) for i, y in enumerate(FILAS)), ("vacio0", 7.4, 108), ("vacio1", 6.2, 116.6), ("mas", 6.6, FILAS[4] + 10.7), ("parcela", 9.4, 29.4),
                           # La ficha de una parcela: qué es cada dato y, debajo, cuánto.
                           *((f"que{i}", 5.6, 43.6 + 18.6 * i) for i in range(3)), *((f"dato{i}", 6.8, 51.6 + 18.6 * i) for i in range(3)), ("que3", 5.6, 107.6), ("precio", 11, 121.4), ("oficial", 6, 133.6), ("aviso0", 5.8, 148), ("aviso1", 5.8, 155.4), ("aviso2", 5.8, 162.8),
                           # Las que vende la ciudad y, al elegir barrio, cuántas hay.
                           ("ciudad", 8.6, 152), ("ciudad0", 6.2, 161), ("ciudad1", 11, 176), ("ciudad2", 5.8, 186.4), ("total", 16, 167), ("total0", 6, 177), ("total1", 6, 184.4)):
        (fuentes / f"inmo_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_inmobiliaria.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
