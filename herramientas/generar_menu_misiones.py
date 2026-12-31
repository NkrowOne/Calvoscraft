#!/usr/bin/env python3
"""Dibuja el menú de las misiones de los vecinos y la libreta donde se siguen. Mismo sistema que generar_menu_ivy.py.

La cabecera se dibuja en gris y el juego la tiñe con el color de cada vecino. Los retratos salen de retrato_candela.py.
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageChops, ImageFont

from generar_menu_ivy import (
    ALTO, ANCHO, BLANCO, CARTA, CARTA2, CLARO, CORAL, E, ESPACIOS, HONDO, LINEA, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, TITULO, VERDE, X0, Y0, Lienzo, moneda, mover, piezas, tono, velo,
)
from retrato_candela import retrato

DATOS = RAIZ / "mod/src/main/resources/calvoscraft"
#: Solo quienes tienen una historia que completar.
VECINOS = [v["id"] for v in json.loads((DATOS / "vecinos.json").read_text())["vecinos"] if v["id"] in json.loads((DATOS / "misiones.json").read_text())["vecinos"]]
#: Hasta dónde baja el color de la cabecera.
BRILLO = 122
BARRA_VACIA = (16, 24, 44)
#: Color de la cabecera de cada uno, a juego con su ropa y lo bastante oscuro para leer en blanco.
TINTES = {
    "paco": 0xC99A2E, "maruja": 0xD2689A, "anselmo": 0x9A7450, "chema": 0x4A7CC4, "lucia": 0x6A5CB0, "tono": 0xA86E4C, "remedios": 0x4FA86A, "iker": 0xD8564A,
    "berto": 0x8C8468, "nuria": 0xE08038, "fermin": 0x6E8C5C, "candela": 0x4C9C84, "gus": 0xCC4C92, "pura": 0x9A78C4,
}
LIBRETA = 0xCE703E
FINO = 6
#: Altura de la primera línea de lo que hay que hacer y cuánto baja cada una.
FILA, SALTO = 80.4, 9.4
LETRAS = [*map(chr, range(32, 127)), *"áéíóúüñÁÉÍÓÚÜÑ¡¿·×«»…"]


def base():
    """El marco dorado. Dentro va el panel, del color de cada menú."""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, tono(CLARO, (190, 116, 24), -3, 136))
    return l


def cuerpo():
    """El panel, en gris: lo tiñe el juego. Algo más claro arriba."""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-1.8, -1.8, 179.6, 225.6, 7, tono((255, 255, 255), (196, 196, 196), 30, 224))
    return l


def casillas():
    """El inventario de quien juega."""
    l = Lienzo(-2, 126, 180, 96)
    l.caja(-1.8, 127, 179.6, 0.8, 0, (190, 116, 24))
    l.texto("Tu inventario", 9, 135.6, 5.8, (255, 255, 255, 150))
    for f in range(4):
        for c in range(9):
            y = 139 + f * 18 + (4 if f == 3 else 0)
            l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (255, 255, 255, 29))
            l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 0.7, 0.3, (0, 0, 0, 50))
    return l


def cabecera():
    """En gris: el color lo pone el juego."""
    l = Lienzo(X0, Y0, ANCHO, BRILLO - Y0)
    # Debajo, su reflejo: se apaga hasta quedar en el azul del panel
    l.caja(-1.8, 20, 179.6, BRILLO - 20, 0, lambda y: (*[round(150 - 85 * min(1, max(0, y - 24) / (BRILLO - 24)))] * 3, round(255 * (1 - min(1, max(0, y - 24) / (BRILLO - 24))) ** 0.8)))
    l.caja(-1.8, -1.8, 179.6, 33.6, 7, tono((235, 235, 235), (150, 150, 150), -2, 32))
    l.caja(-1.8, 24, 179.6, 7.8, 0, tono((170, 170, 170), (150, 150, 150), 24, 32))
    for x, y, r in ((150, 2, 26), (168, 26, 14), (96, -2, 12)):
        halo = Lienzo(X0, Y0, ANCHO, BRILLO - Y0)
        halo.disco(x, y, r, (255, 255, 255, 34))
        halo.im.putalpha(ImageChops.multiply(halo.im.getchannel("A"), l.im.getchannel("A")))
        l.im.alpha_composite(halo.im.crop((0, 0, halo.im.width, round((32 - Y0) * E * SS))))
    return l.lista()


def tarjetas():
    """Lo fijo de una misión: la tarjeta de lo que pide y la de lo que falta."""
    l = Lienzo(4, 34, 168, 72)
    l.caja(5, 34.5, 166, 38.5, 6, CARTA)
    l.caja(5, 75, 166, 30.5, 6, CARTA2)
    l.caja(5.8, 75.8, 164.4, 28.9, 5.3, CARTA)
    return l.lista()


def capitulos(n):
    """Cinco puntos: los hechos, el que toca y los que quedan."""
    l = Lienzo(120, 38, 46, 9)
    for i in range(5):
        x = 125 + i * 9
        l.disco(x, 42.3, 3.1, VERDE if i < n else ORO if i == n else LINEA)
        if i < n:
            l.trazo([(x - 1.3, 42.4), (x - 0.3, 43.4), (x + 1.5, 41.3)], 0.8, BLANCO)
    return l.lista()


def marca(fila, estado):
    y = FILA + SALTO * fila
    l = Lienzo(9, round(y) - 4, 9, 8)
    if estado == 0:
        l.disco(13.2, y, 2.6, LINEA)
        l.disco(13.2, y, 1.7, CARTA)
    elif estado == 1:
        l.disco(13.2, y, 2.6, ORO)
        l.disco(13.2, y, 1.1, TINTA)
    else:
        l.disco(13.2, y, 2.9, VERDE)
        l.trazo([(11.9, y + 0.1), (12.9, y + 1.1), (14.7, y - 1)], 0.8, BLANCO)
    return l.lista()


def pago():
    l = Lienzo(4, 107, 56, 19)
    l.caja(5, 108, 53, 16, 6, CARTA)
    moneda(l, 14, 116, 5)
    return l.lista()


def boton(color, sombra):
    l = Lienzo(61, 107, 111, 19)
    l.caja(61.5, 109.4, 109.5, 15.2, 6, sombra)
    l.caja(61.5, 108, 109.5, 14.6, 6, color)
    return l.lista()


def opciones():
    """Las tres respuestas de una pregunta: ocupan las tres últimas filas del cofre."""
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 34.5, 166, 33, 6, CARTA)
    for f in range(3):
        y = 72.4 + 18 * f
        l.caja(8, y, 160, 15.2, 6, LINEA)
        l.caja(8.8, y + 0.8, 158.4, 13.6, 5.3, CARTA2)
        l.disco(16.5, y + 7.6, 2.4, ORO)
    return l.lista()


def cobrado():
    """Al entregar: cómo sigue la historia, lo que se recibe y un botón de lado a lado."""
    l = Lienzo(4, 34, 168, 93)
    l.caja(5, 34.5, 166, 47, 6, CARTA)
    l.caja(5, 84.5, 166, 25, 6, CARTA2)
    l.caja(5.8, 85.3, 164.4, 23.4, 5.3, CARTA)
    l.caja(5, 113.4, 166, 13, 6, ORO2)
    l.caja(5, 112, 166, 13, 6, ORO)
    l.texto("Continuar", 88, 121.4, 8, TINTA, "ms")
    return l.lista()


# --- Libreta ------------------------------------------------------------------------------------------

FILAS = (36, 71)
CURSO = 32


def estante():
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 34, 166, 69, 6, CARTA)
    l.caja(5, 105, 166, 21, 6, CARTA2)
    l.caja(5.8, 105.8, 164.4, 19.4, 5.3, CARTA)
    return l.lista()


def ojo(modo):
    """Si el avance se ve solo cuando cambia, siempre o nunca."""
    l = Lienzo(150, 18, 22, 13)
    l.caja(150, 18.4, 22, 12, 6, (20, 26, 44, 235))
    color = {0: SUAVE, 1: ORO, 2: (110, 122, 150)}[modo]
    x, y = 161, 24.4
    l.trazo([(x - 6, y), (x - 3, y - 2.7), (x, y - 3.5), (x + 3, y - 2.7), (x + 6, y), (x + 3, y + 2.7), (x, y + 3.5), (x - 3, y + 2.7), (x - 6, y)], 1.1, color)
    l.disco(x, y, 1.7, color)
    if modo == 2:
        l.trazo([(x - 4.4, y + 4.2), (x + 4.4, y - 4.2)], 1.2, CORAL)
    return l.lista()


def marco(estado):
    l = Lienzo(0, 0, 18, 20)
    l.caja(0.3, 0.3, 17.4, 19.2, 4, (LINEA, LINEA, VERDE, ORO)[estado])
    l.caja(1.1, 1.1, 15.8, 17.6, 3.3, (30, 42, 70) if estado == 0 else (50, 72, 118))
    return l.lista()


def puntos(n):
    l = Lienzo(0, 0, 18, 4)
    for k in range(5):
        l.disco(2.6 + k * 3.2, 2, 1.15, VERDE if k < n else (62, 82, 126))
    return l.lista()


def curso():
    """La etiqueta de la misión en curso: debajo de quien la da y en la línea de abajo."""
    l = Lienzo(0, 0, CURSO, 8)
    l.caja(0.2, 0.6, CURSO - 0.4, 7.2, 3.6, ORO2)
    l.caja(0.2, 0.2, CURSO - 0.4, 7, 3.5, ORO)
    l.texto("EN CURSO", CURSO / 2, 5.6, 5.2, TINTA, "ms")
    return l.lista()


def progreso(n):
    l = Lienzo(127, 116, 40, 5)
    l.caja(127, 116.6, 39, 3.2, 1.6, BARRA_VACIA)
    if n:
        l.caja(127, 116.6, 39 * n / 10, 3.2, 1.6, VERDE if n == 10 else ORO)
    return l.lista()


def cara(im, alto, apagada=False):
    """Un retrato a su tamaño, algo más flojo si aún no se ha hablado con esa persona. Siempre en color: en gris parece que no se puede pulsar."""
    c = im.resize((round(alto * E), round(alto * E)), Image.Resampling.LANCZOS)
    if apagada:
        c.putalpha(c.getchannel("A").point(lambda v: v * 80 // 100))
    return c


def flecha(rumbo):
    """Hacia dónde hay que ir, en dieciseisavos de vuelta. Va en la línea de arriba de la pantalla, que la tiñe."""
    l = Lienzo(0, 0, 11, 11)
    a = math.radians(rumbo * 22.5)
    l.forma([(5.5 + x * math.cos(a) - y * math.sin(a), 5.5 + x * math.sin(a) + y * math.cos(a)) for x, y in ((0, -5), (4, 4.4), (0, 2.3), (-4, 4.4))], BLANCO)
    return l.lista()


class Hoja:
    """Dibujos del mismo tamaño en un solo archivo, cada uno una letra. Devuelve cómo ponerlos en cualquier sitio de su altura."""

    def __init__(self, nombre, dibujos, y, letras, prov, menu="misiones"):
        self.w = dibujos[0].width // E
        hoja = Image.new("RGBA", (dibujos[0].width * len(dibujos), dibujos[0].height))
        for i, d in enumerate(dibujos):
            d = d.copy()
            # El juego mide cada letra hasta su último píxel visible: así miden todas lo mismo.
            if d.getpixel((d.width - 1, 0))[3] == 0:
                d.putpixel((d.width - 1, 0), (0, 0, 0, 1))
            hoja.paste(d, (i * d.width, 0))
        archivo = f"{menu}_{nombre}.png"
        hoja.save(RES / "textures/font" / archivo, optimize=True)
        self.letras = [chr(next(letras)) for _ in dibujos]
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}", "height": dibujos[0].height // E, "ascent": TITULO[1] - y, "chars": ["".join(self.letras)]})

    def en(self, i, x):
        return mover(x - TITULO[0]) + self.letras[i] + mover(TITULO[0] - x - self.w - 1)


def main():
    for viejo in (RES / "textures/font").glob("misiones_*.png"):
        viejo.unlink()
    letras = iter(range(0xE400, 0xE600))
    prov = [{"type": "space", "advances": ESPACIOS}]
    bustos = [retrato(v, 512) for v in VECINOS]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"misiones_{nombre}")

    trozos = {
        "fondo": pieza(base().lista(), X0, Y0, "fondo"), "cuerpo": pieza(cuerpo().lista(), X0, Y0, "cuerpo"), "casillas": pieza(casillas().lista(), -2, 126, "casillas"), "cabecera": pieza(cabecera(), X0, Y0, "cabecera"),
        "tarjetas": pieza(velo(tarjetas()), 4, 34, "tarjetas"), "pago": pieza(velo(pago()), 4, 107, "pago"), "opciones": pieza(velo(opciones()), 4, 34, "opciones"), "cobrado": pieza(velo(cobrado()), 4, 34, "cobrado"), "estante": pieza(velo(estante()), 4, 34, "estante"),
        "botones": {n: pieza(boton(*c), 61, 107, f"boton_{n}") for n, c in {
            "aceptar": (ORO, ORO2), "entregar": (VERDE, (52, 146, 80)), "dejar": (CARTA2, (20, 30, 54)), "seguro": (CORAL, (186, 72, 78)),
        }.items()},
    }
    h = Hoja("capitulos", [velo(capitulos(n)) for n in range(6)], 38, letras, prov)
    trozos["capitulos"] = [h.en(n, 120) for n in range(6)]
    trozos["marcas"] = []
    for f in range(3):
        h = Hoja(f"marca{f}", [velo(marca(f, s)) for s in range(3)], round(FILA + SALTO * f) - 4, letras, prov)
        trozos["marcas"].append([h.en(s, 9) for s in range(3)])
    h = Hoja("ojo", [ojo(n) for n in range(3)], 18, letras, prov)
    trozos["ojo"] = [h.en(n, 150) for n in range(3)]
    h = Hoja("progreso", [progreso(n) for n in range(11)], 116, letras, prov)
    trozos["progreso"] = [h.en(n, 127) for n in range(11)]
    h = Hoja("bustos", [cara(b, 42) for b in bustos], -10, letras, prov)
    trozos["bustos"] = {v: h.en(i, 0) for i, v in enumerate(VECINOS)}
    h = Hoja("activa", [cara(b, 17) for b in bustos], 107, letras, prov)
    trozos["activa"] = {v: h.en(i, 9) for i, v in enumerate(VECINOS)}
    trozos["marcos"], trozos["puntos"], trozos["caras"] = {}, {}, {}
    for f, y in enumerate(FILAS):
        suyos = range(f * 7, f * 7 + 7)
        marcos = Hoja(f"marco{f}", [velo(marco(s)) for s in range(4)], y, letras, prov)
        cuentas = Hoja(f"puntos{f}", [velo(puntos(n)) for n in range(6)], y + 21, letras, prov)
        caras = Hoja(f"caras{f}", [cara(bustos[i], 16, a) for a in (True, False) for i in suyos], y + 2, letras, prov)
        for i in suyos:
            x = 26 + i % 7 * 18
            trozos["marcos"][VECINOS[i]] = [marcos.en(s, x) for s in range(4)]
            trozos["puntos"][VECINOS[i]] = [cuentas.en(n, x) for n in range(6)]
            trozos["caras"][VECINOS[i]] = [caras.en(i % 7 + 7 * a, x + 1) for a in range(2)]
    # Centrada bajo cada cara; la última, en la línea de abajo, a la derecha.
    trozos["curso"] = {}
    for f, y in enumerate(FILAS):
        h = Hoja(f"curso{f}", [curso()], y + 25, letras, prov)
        trozos["curso"] |= {VECINOS[i]: h.en(0, 26 + i % 7 * 18 + 9 - CURSO // 2) for i in range(f * 7, f * 7 + 7)}
    trozos["en_curso"] = Hoja("curso2", [curso()], 107, letras, prov).en(0, 167 - CURSO)
    fuentes = RES / "font"
    rumbos = []
    Hoja("rumbo", [flecha(n) for n in range(16)], TITULO[1] - 9, iter(range(0xE400, 0xE410)), rumbos)
    (fuentes / "rumbo.json").write_text(json.dumps({"providers": rumbos}, indent=1) + "\n")
    (fuentes / "misiones.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    # Lo que avanza cada letra en el juego, que redondea a sextos de píxel: con tantos textos seguidos, medir a ojo los descolocaría.
    medidas = {}
    for nombre, tam, y in (
        ("nombre", 8.6, 12), ("grande", 13, 13), ("frase", 6.6, 24.6), ("frase0", 6.6, 21), ("frase1", 6.6, 28.6), ("menuda0", 5.8, 21), ("menuda1", 5.8, 28.2), ("titulo", 8.6, 45), ("texto0", 6.4, 54.4), ("texto1", 6.4, 61.7),
        *((f"fila{i}", 6.4, round(FILA + 2.3 + SALTO * i, 1)) for i in range(3)), ("boton", 8, 118.3), ("pago", 6, 118.1), ("opcion0", 7, 82.6), ("opcion1", 7, 100.6), ("opcion2", 7, 118.6),
        ("texto2", 6.4, 69), ("texto3", 6.4, 76.3), ("cobro", 8.6, 97.4), ("cobro0", 6.4, 96.6), ("cobro1", 6, 104.4),
        ("activa", 7.2, 114), ("objetivo", 6, 121.6),
    ):
        (fuentes / f"mision_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_misiones.json").write_text(json.dumps(trozos | {"tintes": TINTES, "libreta": LIBRETA, "medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
