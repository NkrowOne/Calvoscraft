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
from puesto import COLORES, tenir

#: Las tres columnas: su borde izquierdo y lo que miden. El centro cae en la casilla del medio.
COLUMNAS, ANCHO = (8, 62, 116), 52
#: Dónde empieza cada fila de casillas.
FILAS = [18 + 18 * f for f in range(6)]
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


def objeto():
    """Lo que hay sobre el yunque: la lumbre de la forja detrás y, a la derecha, el sitio de su nombre y de lo que se lleva puesto."""
    l = Lienzo(4, 15, 168, 40)
    panel(l, 8, 18, 160, 35, 5)
    acero(l)
    l.caja(9, 19, 50, 33, 4.2, (22, 14, 14))
    luz = Lienzo(l.x, l.y, l.w, l.h)
    halo(luz, 34, 36, 25, BRASA2, 235)
    # Solo dentro del hueco de la forja
    caja = [round(v * E * SS) for v in (9 - l.x, 19 - l.y, 59 - l.x, 52 - l.y)]
    recorte = Image.new("RGBA", luz.im.size)
    recorte.paste(luz.im.crop(caja), caja[:2])
    l.im.alpha_composite(recorte)
    for x, y, r in ((15, 25, 0.6), (19, 44, 0.5), (53, 27, 0.7), (49, 41, 0.5), (24, 22, 0.45), (55, 46, 0.45), (13, 35, 0.4), (46, 22, 0.5)):
        l.disco(x, y, r, BRASA)
    im = yunque()
    im = im.crop(im.getbbox())
    l.pegar(im, 34 - im.width / E / SS / 2, 51.4 - im.height / E / SS)
    for c in range(4, 9):
        x = 8 + 18 * c
        if c == 8:
            continue
        l.caja(x - 0.4, 35.6, 16.8, 16.8, 3, (9, 15, 28))
        l.caja(x + 0.2, 36.2, 15.6, 15.6, 2.4, (38, 45, 60))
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
    l = Lienzo(x - 1, y - 1, w + 2, h + 2)
    boton(l, x, y, w, h, como)
    return l.lista()


def tarjeta(k, viva):
    """Un trabajo: su objeto cae en la casilla de arriba, en el centro."""
    x = COLUMNAS[k]
    l = Lienzo(x - 1, 71, ANCHO + 2, 37)
    boton(l, x, 72, ANCHO, 34.4, "acero" if viva else "gris")
    if viva:
        halo(l, x + 26, 81.6, 9, BRASA, 130)
    return l.lista()


def mejora(como):
    """Un encantamiento: con sitio, al máximo o elegido."""
    l = Lienzo(0, 0, ANCHO + 2, 19)
    boton(l, 1, 0.6, ANCHO, 16.4, {"libre": "acero", "tope": "gris", "elegida": "oro", "cara": "gris"}[como])
    return l.lista()


def pieza_vitrina(k, vendida):
    x = COLUMNAS[k]
    l = Lienzo(x - 1, 17, ANCHO + 2, 90)
    boton(l, x, 18, ANCHO, 87.4, "gris" if vendida else "acero")
    l.caja(x + 4, 22, 44, 27, 3.4, (12, 16, 28))
    if not vendida:
        halo(l, x + 26, 36, 13, (255, 214, 130), 150)
    l.caja(x + 4, 46.6, 44, 3.4, 1.2, tono((222, 150, 44), (146, 84, 20), 46, 50))
    if not vendida:
        l.caja(x + 5, 91.4, 42, 11, 4, BRONCE)
        l.caja(x + 5.6, 92, 40.8, 9.8, 3.5, HONDO)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("taller_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"taller_{nombre}")

    trozos = {"objeto": pieza(objeto(), 4, 15, "objeto"), "barra": [], "mejoras": {}, "puesto": []}
    h = Hoja("barra", [barra(n) for n in range(21)], 28, letras, prov, "taller")
    trozos["barra"] = [h.en(n, 62) for n in range(21)]
    h = Hoja("silueta", [silueta(k) for k in range(4)], 36, letras, prov, "taller")
    trozos["puesto"] = [h.en(k, 80 + 18 * k) for k in range(4)]
    trozos["reparar"] = {c: pieza(fila(54.6, 8, 160, 15.6, c), 7, 53, f"reparar_{c}") for c in ("oro", "gris")}
    trozos["tarjetas"] = [{v: pieza(tarjeta(k, v == "viva"), COLUMNAS[k] - 1, 71, f"tarjeta{k}_{v}") for v in ("viva", "gris")} for k in range(3)]
    trozos["equipo"] = {c: pieza(fila(108, 8, 106, 14.6, c), 7, 107, f"equipo_{c}") for c in ("acero", "gris")}
    trozos["vitrina"] = pieza(fila(108, 116, 52, 14.6, "acero"), 115, 107, "vitrina")
    trozos["volver"] = pieza(fila(108, 8, 52, 14.6, "acero"), 7, 107, "volver")
    estados = ("libre", "cara", "tope", "elegida")
    for f in range(3):
        h = Hoja(f"mejora{f}", [mejora(c) for c in estados], FILAS[2 + f], letras, prov, "taller")
        trozos["mejoras"][str(f)] = {c: [h.en(n, x - 1) for x in COLUMNAS] for n, c in enumerate(estados)}
    trozos["piezas"] = [{v: pieza(pieza_vitrina(k, v == "vendida"), COLUMNAS[k] - 1, 17, f"pieza{k}_{v}") for v in ("libre", "vendida")} for k in range(3)]
    (RES / "font/taller.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("taller_nombre", 8, 26), ("taller_nombre_chico", 6.4, 25.6), ("taller_uso", 5.6, 33), ("taller_puesto", 5.6, 46.2), ("taller_reparar", 8.4, 65.4), ("taller_pie", 7, 117.8),
              ("taller_tarjeta", 6.8, 97), ("taller_precio", 6.4, 104)]
    textos += [(f"taller_mejora{f}", 5.6, FILAS[2 + f] + 7.6) for f in range(3)] + [(f"taller_mejora{f}_chica", 4.8, FILAS[2 + f] + 7.4) for f in range(3)] + [(f"taller_coste{f}", 5.6, FILAS[2 + f] + 14.4) for f in range(3)]
    textos += [(f"taller_pieza{n}", 5.8, 57 + 7 * n) for n in range(3)] + [(f"taller_encanto{n}", 5, 77.6 + 6 * n) for n in range(2)] + [("taller_cuesta", 7, 99.4)]
    medidas = {}
    for t in textos:
        medidas |= dict([escritura(*t)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_taller.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
