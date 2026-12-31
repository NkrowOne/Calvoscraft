#!/usr/bin/env python3
"""Dibuja el menú del taller de Roque: el yunque con el objeto elegido, los trabajos, los encantamientos y la vitrina del día. La cabecera es la de los puestos (puesto.py) y lo coloca MenuTaller.java.

    python3 generar_menu_taller.py && python3 generar_precios.py
"""
import json

from PIL import Image

from generar_iconos_titulo import HIERRO, Mini
from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, BRONCE, CLARO, E, ESPACIOS, HONDO, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, Lienzo, panel, piezas, tono
from generar_menu_misiones import Hoja
from puesto import COLORES, pestanas, tenir

#: Las tarjetas de trabajos y de la vitrina: su borde y lo que miden. El centro cae en la casilla del medio de cada tercio.
TARJETAS = ((5, 55.5), (62, 52), (115.5, 55.5))
#: Las de los encantamientos y los botones de abajo, que no llevan casilla: tres iguales de lado a lado.
COLUMNAS, ANCHO = (5, 61.5, 118), 53
#: Dónde empieza cada fila de encantamientos.
MEJORAS = (53.2, 70.9, 88.6)
PESTANAS = (("Trabajos", 5, 73), ("Vitrina del día", 80, 91))
BRASA, BRASA2 = (255, 168, 72), (214, 92, 30)
VERDE, VERDE2 = (88, 196, 122), (46, 134, 76)


def acero(l):
    l.im = tenir(l.im, *COLORES["taller"])
    return l


def halo(l, x, y, r, color, fuerza):
    """Una luz que se apaga hacia fuera."""
    a, b = l._p(x - r, y - r), l._p(x + r, y + r)
    m = Image.radial_gradient("L").resize((round(b[0] - a[0]), round(b[1] - a[1])))
    # El degradado del dibujo llega a la esquina: el borde del círculo queda en 180.
    luz = Image.new("RGBA", m.size, color + (255,))
    luz.putalpha(m.point(lambda v: round(fuerza * max(0, 1 - v / 180) ** 1.4)))
    capa = Image.new("RGBA", l.im.size)
    capa.paste(luz, (round(a[0]), round(a[1])))
    l.im.alpha_composite(capa)


def yunque():
    m = Mini(20, 26, 20)
    a, b = (124, 132, 150), (92, 100, 118)
    m.caja(-6, 0, -4, 6, 2.4, 4, b)
    m.caja(-4.2, 2.4, -3, 4.2, 4, 3, a)
    m.caja(-2.8, 4, -2.2, 2.8, 7, 2.2, b)
    m.caja(-7, 7, -3.6, 7, 11, 3.6, a)
    m.caja(-10.6, 8.2, -2.4, -7, 11, 2.4, a)
    m.caja(7, 9, -3, 9.4, 11, 3, a)
    m.caja(-7, 11, -3.6, 7, 11.4, 3.6, HIERRO)
    return m.revelar(round(29 * E * SS))


def forja(l, hueco):
    """La lumbre, dentro de su hueco: x, y, ancho y alto."""
    x, y, w, h = hueco
    l.caja(x, y, w, h, 4.2, (22, 14, 14))
    luz = Lienzo(l.x, l.y, l.w, l.h)
    halo(luz, x + w / 2, y + h / 2, w / 2, BRASA2, 235)
    # Solo dentro del hueco
    caja = [round(v * E * SS) for v in (x - l.x, y - l.y, x + w - l.x, y + h - l.y)]
    recorte = Image.new("RGBA", luz.im.size)
    recorte.paste(luz.im.crop(caja), caja[:2])
    l.im.alpha_composite(recorte)


def objeto():
    """Lo que hay sobre el yunque: la lumbre de la forja detrás y, a la derecha, el sitio de su estado y de lo que se lleva puesto."""
    l = Lienzo(4, 32, 168, 42)
    panel(l, 5, 34, 166, 37, 5)
    acero(l)
    forja(l, (6, 35, 54, 35))
    for x, y, r in ((13, 41, 0.6), (18, 61, 0.5), (54, 43, 0.7), (50, 58, 0.5), (24, 38.5, 0.45), (55, 63, 0.45), (11, 52, 0.4), (46, 38.6, 0.5)):
        l.disco(x, y, r, BRASA)
    im = yunque()
    im = im.crop(im.getbbox())
    l.pegar(im, 34 - im.width / E / SS / 2, 69.2 - im.height / E / SS)
    for c in range(4, 8):
        x = 8 + 18 * c
        l.caja(x - 0.4, 53.6, 16.8, 16.8, 3, (9, 15, 28))
        l.caja(x + 0.2, 54.2, 15.6, 15.6, 2.4, (38, 45, 60))
    return l.lista()


def tira():
    """Lo mismo en una línea, encima de los encantamientos."""
    l = Lienzo(4, 32, 168, 22)
    panel(l, 5, 34, 166, 18, 5)
    acero(l)
    forja(l, (18, 34.6, 32, 16.8))
    return l.lista()


SILUETAS = (
    [[(3, 11), (3, 5.4), (5.4, 3.4), (10.6, 3.4), (13, 5.4), (13, 11), (10.6, 11), (10.6, 8), (5.4, 8), (5.4, 11)]],
    [[(2.4, 3.4), (5.6, 2.8), (6.4, 4.4), (9.6, 4.4), (10.4, 2.8), (13.6, 3.4), (13.6, 7.6), (11.4, 7.6), (11.4, 13), (4.6, 13), (4.6, 7.6), (2.4, 7.6)]],
    [[(4, 3), (12, 3), (12.4, 13.2), (9.2, 13.2), (8.4, 7), (7.6, 7), (6.8, 13.2), (3.6, 13.2)]],
    [[(2.6, 4), (6.6, 4), (6.6, 12.4), (1.8, 12.4), (1.8, 9.4), (2.6, 9.4)], [(9.4, 4), (13.4, 4), (13.4, 9.4), (14.2, 9.4), (14.2, 12.4), (9.4, 12.4)]],
)


def silueta(k):
    """La casilla vacía de una pieza de armadura."""
    l = Lienzo(0, 0, 16, 16)
    for puntos in SILUETAS[k]:
        l.forma(puntos, (84, 94, 114))
    return l.lista()


def barra(n):
    """La durabilidad, de 0 a 20."""
    l = Lienzo(62, 28, 52, 6)
    l.caja(62.4, 28.6, 51, 4.6, 2.3, HONDO)
    if n:
        c = (VERDE, VERDE2) if n > 10 else (BRASA, ORO2) if n > 4 else ((247, 117, 117), (186, 60, 66))
        l.caja(63.1, 29.3, max(3.2, 49.6 * n / 20), 3.2, 1.6, tono(*c, 29, 33))
    return l.lista()


def boton(l, x, y, w, h, como):
    """@param como oro, acero o gris"""
    borde, a, b = {"oro": (BRONCE, CLARO, ORO2), "acero": ((120, 138, 172), (70, 84, 112), (42, 52, 74)), "gris": ((58, 66, 84), (38, 45, 60), (30, 36, 50))}[como]
    l.caja(x, y + 1, w, h, 4.4, (7, 10, 18))
    l.caja(x, y, w, h, 4.4, borde)
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 3.7, tono(a, b, y - (3 if como == "oro" else 0), y + h))


def fila(y, x, w, h, como):
    l = Lienzo(int(x) - 1, y - 1, round(w) + 3, int(h) + 3)  # medidas enteras: si no, el juego lo encoge
    boton(l, x, y, w, h, como)
    return l.lista()


def tarjeta(k, viva):
    """Un trabajo: su objeto cae en la casilla de arriba, en el centro."""
    x, w = TARJETAS[k]
    l = Lienzo(int(x) - 1, 71, round(w) + 3, 36)
    boton(l, x, 72.6, w, 32.4, "acero" if viva else "gris")
    if viva:
        halo(l, 34 + 54 * k, 81.4, 9, BRASA, 130)
    return l.lista()


def mejora(como, x, y):
    """Un encantamiento: con sitio, al máximo o elegido."""
    l = Lienzo(0, 0, ANCHO + 3, 19)
    boton(l, 1 + x % 1, y % 1, ANCHO, 16.4, {"libre": "acero", "tope": "gris", "elegida": "oro", "cara": "gris"}[como])
    return l.lista()


def pieza_vitrina(k, como):
    x, w = TARJETAS[k]
    c = 34 + 54 * k
    l = Lienzo(int(x) - 1, 33, round(w) + 3, 74)
    boton(l, x, 34, w, 71, "gris" if como == "vendida" else "acero")
    if como == "elegida":
        l.caja(x, 34, w, 71, 4.4, CLARO)
        l.caja(x + 1.4, 35.4, w - 2.8, 68.2, 3.3, tono((70, 84, 112), (42, 52, 74), 34, 105))
    l.caja(c - 22, 36.4, 44, 18.4, 3.4, (12, 16, 28))
    if como != "vendida":
        halo(l, c, 44.6, 11, (255, 214, 130), 150)
    l.caja(c - 22, 53.4, 44, 3, 1.2, tono((222, 150, 44), (146, 84, 20), 53, 57))
    if como != "vendida":
        l.caja(c - 21, 89.6, 42, 11.4, 4, BRONCE)
        l.caja(c - 20.4, 90.2, 40.8, 10.2, 3.5, HONDO)
    return l.lista()


def pestana(n):
    l = Lienzo(4, 19, 168, 16)
    pestanas(l, PESTANAS, n)
    return tenir(l.lista(), *COLORES["taller"])


def main():
    for viejo in (RES / "textures/font").glob("taller_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"taller_{nombre}")

    trozos = {"objeto": pieza(objeto(), 4, 32, "objeto"), "tira": pieza(tira(), 4, 32, "tira"), "pestanas": [pieza(pestana(n), 4, 19, f"pestana{n}") for n in range(2)], "mejoras": {}}
    for nombre, y in (("barra", 47), ("barra_tira", 44)):
        h = Hoja(nombre, [barra(n) for n in range(21)], y, letras, prov, "taller")
        trozos[nombre] = [h.en(n, 62) for n in range(21)]
    h = Hoja("silueta", [silueta(k) for k in range(4)], 54, letras, prov, "taller")
    trozos["puesto"] = [h.en(k, 80 + 18 * k) for k in range(4)]
    trozos["principal"] = {c: pieza(fila(108, 61.5, 109.5, 14.6, c), 60, 107, f"principal_{c}") for c in ("oro", "gris")}
    trozos["comprar"] = {c: pieza(fila(108, 5, 166, 14.6, c), 4, 107, f"comprar_{c}") for c in ("oro", "gris")}
    trozos["volver"] = {c: pieza(fila(108, 5, 53, 14.6, c), 4, 107, f"volver_{c}") for c in ("acero", "gris")}
    trozos["tarjetas"] = [{v: pieza(tarjeta(k, v == "viva"), int(TARJETAS[k][0]) - 1, 71, f"tarjeta{k}_{v}") for v in ("viva", "gris")} for k in range(3)]
    estados = ("libre", "cara", "tope", "elegida")
    for f in range(3):
        h = Hoja(f"mejora{f}", [mejora(c, x, MEJORAS[f]) for c in estados for x in COLUMNAS], int(MEJORAS[f]), letras, prov, "taller")
        trozos["mejoras"][str(f)] = {c: [h.en(3 * n + k, int(x) - 1) for k, x in enumerate(COLUMNAS)] for n, c in enumerate(estados)}
    trozos["piezas"] = [{v: pieza(pieza_vitrina(k, v), int(TARJETAS[k][0]) - 1, 33, f"pieza{k}_{v}") for v in ("libre", "elegida", "vendida")} for k in range(3)]
    (RES / "font/taller.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("taller_nombre", 8, 44.6), ("taller_uso", 5.6, 51.8), ("taller_nombre_tira", 7, 42.2), ("taller_uso_tira", 5.6, 48.8), ("taller_pie", 7, 117.8), ("taller_tarjeta", 6.8, 96.4), ("taller_precio", 6.2, 102.8)]
    textos += [(f"taller_mejora{f}", 5.6, MEJORAS[f] + 7.6) for f in range(3)] + [(f"taller_mejora{f}_chica", 4.8, MEJORAS[f] + 7.4) for f in range(3)] + [(f"taller_coste{f}", 5.6, MEJORAS[f] + 14.4) for f in range(3)]
    textos += [(f"taller_pieza{n}", 5.8, 64 + 6.8 * n) for n in range(2)] + [(f"taller_encanto{n}", 5.2, 78.6 + 6.4 * n) for n in range(2)] + [("taller_cuesta", 7, 97.6)]
    medidas = {}
    for t in textos:
        medidas |= dict([escritura(*t)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_taller.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
