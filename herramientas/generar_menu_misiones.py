#!/usr/bin/env python3
"""Dibuja el menú de las misiones de los vecinos y la libreta donde se siguen. Mismo sistema que generar_menu_ivy.py.

La cabecera se dibuja en gris y el juego la tiñe con el color de cada vecino. Los retratos salen de retrato_candela.py.
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageFont

import cerdos
from generar_menu_ivy import (
    ALTO, ANCHO, BLANCO, CARTA, CARTA2, CORAL, E, ENCENDIDA, ESPACIOS, HONDO, LINEA, LUZ, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, TITULO, VERDE, X0, Y0, Lienzo, moneda, mover, piezas, tono, velo,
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
FILA, SALTO = 93, 9.4
LETRAS = [*map(chr, range(32, 127)), *"áéíóúüñÁÉÍÓÚÜÑ¡¿·×«»…"]


def base():
    """El marco, en gris: lo tiñe el juego del color de cada menú, como el filo de las ventanas (MenuMisiones.filo)."""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, tono((255, 255, 255), (124, 124, 124), -3, 150))
    return l


def cuerpo():
    """El panel, en gris: lo tiñe el juego. Algo más claro arriba."""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-1.8, -1.8, 179.6, 225.6, 7, tono((255, 255, 255), (196, 196, 196), 30, 224))
    return l


def casillas():
    """El inventario de quien juega."""
    l = Lienzo(-2, 126, 180, 96)
    l.caja(5, 128.5, 166, 91, 6, (0, 0, 0, 84))
    l.texto("Tu inventario", 9, 135.6, 5.8, (255, 255, 255, 150))
    for f in range(4):
        for c in range(9):
            y = 139 + f * 18 + (4 if f == 3 else 0)
            l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (255, 255, 255, 29))
            l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 0.7, 0.3, (0, 0, 0, 50))
    return l


def cabecera():
    """En gris: el color lo pone el juego. Encima va el paisaje de cada menú (generar_paisajes.py)."""
    l = Lienzo(X0, Y0, ANCHO, BRILLO - Y0)
    # Debajo, su reflejo: se apaga hasta quedar en el azul del panel
    l.caja(-1.8, 20, 179.6, BRILLO - 20, 0, lambda y: (*[round(150 - 85 * min(1, max(0, y - 24) / (BRILLO - 24)))] * 3, round(255 * (1 - min(1, max(0, y - 24) / (BRILLO - 24))) ** 0.8)))
    l.caja(-1.8, -1.8, 179.6, 33.6, 7, tono((235, 235, 235), (150, 150, 150), -2, 32))
    l.caja(-1.8, 24, 179.6, 7.8, 0, tono((170, 170, 170), (150, 150, 150), 24, 32))
    return l.lista()


def tarjetas():
    """Lo fijo de una misión: la tarjeta de lo que pide y la de lo que falta."""
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 34.5, 166, 40, 6, CARTA)
    l.caja(5, 77.5, 166, 47.5, 6, CARTA2)
    l.caja(5.8, 78.3, 164.4, 45.9, 5.3, CARTA)
    l.texto("Qué tienes que hacer", 12, 86.2, 5.8, SUAVE)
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


def recompensa():
    """En la ficha: las monedas de este capítulo y, a la derecha, el regalo de la historia, que es un objeto de verdad."""
    l = Lienzo(4, 138, 168, 57)
    l.caja(88, 146, 0.8, 40, 0.4, LINEA)
    moneda(l, 24, 166, 9.4)
    l.caja(96.6, 156.6, 18.8, 18.8, 4, LINEA)
    l.caja(97.4, 157.4, 17.2, 17.2, 3.3, (20, 30, 54))
    return l.lista()


def opciones():
    """Las tres respuestas de una pregunta, en el sitio de la ficha."""
    l = Lienzo(4, 138, 168, 57)
    for f in range(3):
        y = 139.6 + 18 * f
        l.caja(5, y, 166, 15.8, 6, LINEA)
        l.caja(5.8, y + 0.8, 164.4, 14.2, 5.3, CARTA2)
        l.disco(14.5, y + 7.9, 2.4, ORO)
    return l.lista()


def cobrado():
    """Al entregar: cómo sigue la historia."""
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 34.5, 166, 90.5, 6, CARTA)
    return l.lista()


# --- Libreta ------------------------------------------------------------------------------------------

#: Cada vecino, en su casilla de tres por una: dónde empieza cada columna y cada fila.
COLUMNAS, FILAS = (7, 61, 115), [35 + 18 * n for n in range(5)]
CURSO = 32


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
    l = Lienzo(0, 0, 54, 18)
    # Las esquinas, como las del contorno del modpack. La elegida, la última, se enciende: sin marco dorado.
    l.caja(0.6, 0.6, 52.8, 16.8, 6, (LINEA, LINEA, VERDE, LUZ)[estado])
    l.caja(1.4, 1.4, 51.2, 15.2, 5.2, ((30, 42, 70), (50, 72, 118), (50, 72, 118), ENCENDIDA)[estado])
    return l.lista()


def puntos(n):
    l = Lienzo(0, 0, 32, 4)
    for k in range(5):
        l.disco(2.4 + k * 5, 2, 1.5, VERDE if k < n else (62, 82, 126))
    return l.lista()


def curso():
    """La etiqueta de la misión en curso: debajo de quien la da y en la línea de abajo."""
    l = Lienzo(0, 0, CURSO, 8)
    l.caja(0.2, 0.6, CURSO - 0.4, 7.2, 3.6, ORO2)
    l.caja(0.2, 0.2, CURSO - 0.4, 7, 3.5, ORO)
    l.texto("EN CURSO", CURSO / 2, 5.6, 5.2, TINTA, "ms")
    return l.lista()


def progreso(n):
    l = Lienzo(60, 181, 108, 6)
    l.caja(60.4, 182, 105.6, 4, 2, BARRA_VACIA)
    if n:
        l.caja(60.4, 182, 105.6 * n / 10, 4, 2, VERDE if n == 10 else ORO)
    return l.lista()


def cara(im, alto, apagada=False):
    """Un retrato a su tamaño, algo más flojo si aún no se ha hablado con esa persona. Siempre en color: en gris parece que no se puede pulsar."""
    c = im.resize((round(alto * E), round(alto * E)), Image.Resampling.LANCZOS)
    if apagada:
        c.putalpha(c.getchannel("A").point(lambda v: v * 80 // 100))
    return c


def dentro(im):
    """El retrato de una casilla, recortado con sus esquinas: si no, los hombros tapan el filo."""
    l = Lienzo(0, 0, 16, 16)
    l.caja(0.4, 0.4, 51.2, 15.2, 5.2, BLANCO)  # Por dentro del marco, que empieza un píxel antes.
    im.putalpha(ImageChops.multiply(im.getchannel("A"), l.lista().getchannel("A")))
    return im


def flecha(rumbo):
    """Hacia dónde hay que ir, en dieciseisavos de vuelta. Va en la línea de arriba de la pantalla, que la tiñe."""
    l = Lienzo(0, 0, 11, 11)
    a = math.radians(rumbo * 22.5)
    l.forma([(5.5 + x * math.cos(a) - y * math.sin(a), 5.5 + x * math.sin(a) + y * math.cos(a)) for x, y in ((0, -5), (4, 4.4), (0, 2.3), (-4, 4.4))], BLANCO)
    return l.lista()


def cerdo(i):
    """La cara de un cerdo de las carreras, para esa misma línea (juego/TiraCarrera.java)."""
    l = Lienzo(0, 0, 13, 13)
    l.pegar(cerdos.cabeza(i, 13 * E * SS), 0, 0)
    return l.lista()


class Hoja:
    """Dibujos del mismo tamaño en un solo archivo, cada uno una letra. Devuelve cómo ponerlos en cualquier sitio de su altura."""

    def __init__(self, nombre, dibujos, y, letras, prov, menu="misiones"):
        self.w = dibujos[0].width // E
        # Una letra mide como mucho 256 píxeles: lo que pasa de ahí va en trozos, cada dibujo en los suyos.
        self.grandes = [d.copy() for d in dibujos] if max(dibujos[0].size) > 256 else None
        self.hechas, self.poner = {}, lambda i, x: piezas(self.grandes[i], x, y, letras, prov, f"{menu}_{nombre}{i}_{x}")
        if self.grandes:
            return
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
        if self.grandes:
            if (i, x) not in self.hechas:
                self.hechas[i, x] = self.poner(i, x)
            return self.hechas[i, x]
        return mover(x - TITULO[0]) + self.letras[i] + mover(TITULO[0] - x - self.w - 1)


def retratos():
    """Los vecinos para la ventana del modpack (cliente/MisionesPropias.java), más grandes que los del cofre y con el gorro entero."""
    d = RES / "textures/gui/vecino"
    d.mkdir(exist_ok=True)
    for v in VECINOS:
        retrato(v, 224, 24.6).quantize(192, method=Image.Quantize.FASTOCTREE).save(d / f"{v}.png", optimize=True)
        (d / f"{v}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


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
        "tarjetas": pieza(velo(tarjetas()), 4, 34, "tarjetas"), "recompensa": pieza(velo(recompensa()), 4, 138, "recompensa"), "opciones": pieza(velo(opciones()), 4, 138, "opciones"), "cobrado": pieza(velo(cobrado()), 4, 34, "cobrado"),
    }
    h = Hoja("capitulos", [velo(capitulos(n)) for n in range(6)], 38, letras, prov)
    trozos["capitulos"] = [h.en(n, 120) for n in range(6)]
    trozos["marcas"] = []
    for f in range(4):
        h = Hoja(f"marca{f}", [velo(marca(f, s)) for s in range(3)], round(FILA + SALTO * f) - 4, letras, prov)
        trozos["marcas"].append([h.en(s, 9) for s in range(3)])
    h = Hoja("ojo", [ojo(n) for n in range(3)], 18, letras, prov)
    trozos["ojo"] = [h.en(n, 150) for n in range(3)]
    h = Hoja("progreso", [progreso(n) for n in range(11)], 180, letras, prov)
    trozos["progreso"] = [h.en(n, 60) for n in range(11)]
    h = Hoja("bustos", [cara(b, 42) for b in bustos], -10, letras, prov)
    trozos["bustos"] = {v: h.en(i, 0) for i, v in enumerate(VECINOS)}
    trozos["activa"] = {}
    for k in range(0, len(VECINOS), 5):  # Como mucho, 1024 píxeles de ancho.
        h = Hoja(f"activa{k}", [cara(b, 50) for b in bustos[k:k + 5]], 142, letras, prov)
        trozos["activa"] |= {v: h.en(i, 7) for i, v in enumerate(VECINOS[k:k + 5])}
    trozos["marcos"], trozos["puntos"], trozos["caras"] = {}, {}, {}
    trozos["curso"] = {}
    for f, y in enumerate(FILAS):
        suyos = [(i, v) for i, v in enumerate(VECINOS) if i // 3 == f]
        marcos = Hoja(f"marco{f}", [velo(marco(s)) for s in range(4)], y, letras, prov)
        cuentas = Hoja(f"puntos{f}", [velo(puntos(n)) for n in range(6)], y + 11, letras, prov)
        caras = Hoja(f"caras{f}", [dentro(cara(bustos[i], 16, a)) for i, _ in suyos for a in (True, False)], y + 1, letras, prov)
        etiqueta = Hoja(f"curso{f}", [curso()], y + 9, letras, prov)
        for k, (i, v) in enumerate(suyos):
            x = COLUMNAS[k]
            trozos["marcos"][v] = [marcos.en(s, x) for s in range(4)]
            trozos["puntos"][v] = [cuentas.en(n, x + 19) for n in range(6)]
            trozos["caras"][v] = [caras.en(2 * k + a, x + 1) for a in range(2)]
            trozos["curso"][v] = etiqueta.en(0, x + 18)
    # La casilla que sobra es la de la historia semanal, con la cara de quien la cuenta: son las hojas de la última fila.
    x = COLUMNAS[2]
    caras = Hoja("semanal", [dentro(cara(b, 16)) for b in bustos], y + 1, letras, prov)
    trozos["semanal"] = {"marcos": [marcos.en(s, x) for s in range(4)], "caras": {v: caras.en(i, x + 1) for i, v in enumerate(VECINOS)}, "curso": etiqueta.en(0, x + 18)}
    fuentes = RES / "font"
    rumbos = []
    Hoja("rumbo", [flecha(n) for n in range(16)], TITULO[1] - 9, iter(range(0xE400, 0xE410)), rumbos)
    Hoja("cerdo", [cerdo(i) for i in range(6)], TITULO[1] - 10, iter(range(0xE410, 0xE416)), rumbos)
    (fuentes / "rumbo.json").write_text(json.dumps({"providers": rumbos}, indent=1) + "\n")
    (fuentes / "misiones.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    # Lo que avanza cada letra en el juego, que redondea a sextos de píxel: con tantos textos seguidos, medir a ojo los descolocaría.
    medidas = {}
    for nombre, tam, y in (
        ("nombre", 8.6, 12), ("nombre_chico", 7, 11.6), ("grande", 13, 13), ("mediana", 10.4, 12.4), ("frase", 6.6, 24.6), ("frase0", 6.6, 21), ("frase1", 6.6, 28.6), ("menuda0", 5.8, 21), ("menuda1", 5.8, 28.2), ("titulo", 8.6, 45), *((f"texto{i}", 6.4, round(54.4 + 7.3 * i, 1)) for i in range(9)),
        *((f"fila{i}", 6.4, round(FILA + 2.3 + SALTO * i, 1)) for i in range(4)), *((f"opcion{i}", 7, 150 + 18 * i) for i in range(3)),
        # La recompensa: qué es cada cosa, cuántas monedas y el regalo.
        ("lema", 5.8, 150), ("cobro", 13, 170.6), ("regalo", 6.2, 168), ("regalo0", 6.2, 164.4), ("regalo1", 6.2, 171.8), ("falta", 5.8, 185),
        # La libreta: el nombre de cada vecino y, debajo, el elegido.
        *((f"vecino{f}", 6.2, y + 8.2) for f, y in enumerate(FILAS)), ("semanal", 5.8, FILAS[4] + 14.6),
        ("activa", 8, 152), ("quien", 5.8, 160), ("objetivo0", 6.2, 169.4), ("objetivo1", 6.2, 176.8), ("cuenta", 5.8, 190), ("premio", 5.8, 187), ("premio_valor", 8, 187.6),
    ):
        (fuentes / f"mision_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_misiones.json").write_text(json.dumps(trozos | {"tintes": TINTES, "libreta": LIBRETA, "medidas": medidas}) + "\n")


if __name__ == "__main__":
    retratos() if "--retratos" in sys.argv else main()
