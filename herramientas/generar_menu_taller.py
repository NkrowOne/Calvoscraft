#!/usr/bin/env python3
"""Dibuja el menú del taller de Roque: el yunque con el objeto elegido, los trabajos, los encantamientos y la vitrina del día. La cabecera es la de los puestos (puesto.py) y lo coloca MenuTaller.java.

    python3 generar_menu_taller.py && python3 generar_precios.py
"""
import json

from PIL import Image

from generar_iconos_titulo import HIERRO, Mini
from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, BRONCE, CLARO, E, ESPACIOS, HONDO, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, Lienzo, piezas, tono
from generar_menu_misiones import Hoja
from puesto import COLORES, pestanas, tenir

#: Por fuera, el borde de todos los menús: las bandejas y las pestañas. Los botones de abajo miden lo mismo que los de generar_pie.py, con los colores del taller: allí el de volver sale gris, que aquí parecería apagado.
FUERA, ENTERO, VOLVER, PRINCIPAL = 5, 166, (5, 53), (61.5, 109.5)
#: Por dentro de cada bandeja, de la primera a la última casilla del inventario: tres columnas iguales, con el centro en la segunda casilla de cada tercio.
MARGEN, LARGO, COLUMNAS, ANCHO = 8, 160, (8, 62, 116), 52
#: Dónde empieza la bandeja, y dónde acaba con el inventario y sin él.
BANDEJA, CORTA, LARGA = 33.4, 106, 127
#: La forja, y dónde empieza en cada página: con la armadura a los lados o de lado a lado.
FORJA_Y, FORJA_ALTO, FORJAS = 35.6, 34.8, {"trabajos": (27, 122), "mejoras": (MARGEN, LARGO)}
#: Dónde empieza cada fila de encantamientos, y lo que mide.
MEJORAS, MEJORA_ALTO = (72.4, 90.6, 108.8), 16.2
#: La ficha de lo elegido, en las páginas sin inventario.
FICHA_Y, FICHA_ALTO, PIE_Y, PIE_HONDO, PIE_ALTO = 129, 66, 110, 198, 14.6
TARJETA_ALTO = 31.6
PESTANAS = (("Trabajos", 5, 82), ("Vitrina del día", 89, 82))
BRASA, BRASA2 = (255, 168, 72), (214, 92, 30)
VERDE, VERDE2 = (88, 196, 122), (46, 134, 76)


def acero(im):
    """El gris del taller, en lugar del azul de la casa. La lumbre, el oro y el verde se quedan como están."""
    return tenir(im, *COLORES["taller"])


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
    return m.revelar(round(21 * E * SS))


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


def bandeja(l, hasta):
    """El fondo que reúne lo de arriba, con el mismo margen a los dos lados."""
    l.caja(FUERA, BANDEJA, ENTERO, hasta - BANDEJA, 5.4, (48, 57, 77))
    l.caja(FUERA + 0.7, BANDEJA + 0.7, ENTERO - 1.4, hasta - BANDEJA - 1.4, 4.8, (21, 26, 39))


def objeto(cual):
    """Lo que hay sobre el yunque, en el centro de la lumbre, y a los lados el sitio de cómo está. En los trabajos, además, las casillas de lo que se lleva puesto."""
    hasta = CORTA if cual == "trabajos" else LARGA
    l = Lienzo(4, 32, 168, int(hasta) - 30)
    bandeja(l, hasta)
    x, w = FORJAS[cual]
    l.caja(x, FORJA_Y, w, FORJA_ALTO, 5, (96, 110, 138))
    forja(l, (x + 0.8, FORJA_Y + 0.8, w - 1.6, FORJA_ALTO - 1.6))
    im = yunque()
    im = im.crop(im.getbbox())
    l.pegar(im, 88 - im.width / E / SS / 2, 63.4 - im.height / E / SS)
    if cual == "trabajos":
        for x in (8, 152):
            for y in (36, 54):
                l.caja(x - 0.4, y - 0.4, 16.8, 16.8, 3, (9, 15, 28))
                l.caja(x + 0.2, y + 0.2, 15.6, 15.6, 2.4, (38, 45, 60))
    return l.lista()


def sala():
    """La bandeja de la vitrina."""
    l = Lienzo(4, 32, 168, 97)
    bandeja(l, LARGA)
    return l.lista()


def cuerpo():
    """La ficha de lo elegido, en las páginas sin inventario."""
    l = Lienzo(4, 126, 168, 71)
    l.caja(FUERA, FICHA_Y, ENTERO, FICHA_ALTO, 5.4, (58, 68, 90))
    l.caja(FUERA + 0.8, FICHA_Y + 0.8, ENTERO - 1.6, FICHA_ALTO - 1.6, 4.7, tono((34, 41, 58), (25, 31, 45), FICHA_Y, FICHA_Y + FICHA_ALTO))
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
    l = Lienzo(31, 64, 114, 5)
    l.caja(31.4, 64.6, 113.2, 3.8, 1.9, HONDO)
    if n:
        c = (VERDE, VERDE2) if n > 10 else (BRASA, ORO2) if n > 4 else ((247, 117, 117), (186, 60, 66))
        l.caja(32, 65.2, max(2.6, 112 * n / 20), 2.6, 1.3, tono(*c, 65, 68))
    return l.lista()


def boton(l, x, y, w, h, como):
    """@param como oro, acero, gris o verde, que es el que espera el segundo clic"""
    borde, a, b = {"oro": (BRONCE, CLARO, ORO2), "verde": ((36, 104, 60), (132, 222, 158), (74, 172, 104)), "acero": ((120, 138, 172), (70, 84, 112), (42, 52, 74)), "gris": ((58, 66, 84), (38, 45, 60), (30, 36, 50))}[como]
    l.caja(x, y + 1, w, h, 6, (7, 10, 18))
    l.caja(x, y, w, h, 6, borde)
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.2, tono(a, b, y - (3 if como == "oro" else 0), y + h))


def fila(y, x, w, h, como):
    l = Lienzo(int(x) - 1, y - 1, round(w) + 3, int(h) + 3)  # medidas enteras: si no, el juego lo encoge
    boton(l, x, y, w, h, como)
    return l.lista()


def tarjeta(como):
    """Un trabajo: su objeto cae en la casilla de arriba, en el centro."""
    l = Lienzo(0, 71, ANCHO + 2, 37)
    boton(l, 1, 72.4, ANCHO, TARJETA_ALTO, como)
    return l.lista()


def mejora(como, y):
    """Un encantamiento: con sitio, al máximo, elegido o el hueco de uno que no hay."""
    l = Lienzo(0, 0, ANCHO + 2, 19)
    if como == "vacia":
        l.caja(1, y % 1, ANCHO, MEJORA_ALTO, 6, (27, 32, 44))
    else:
        boton(l, 1, y % 1, ANCHO, MEJORA_ALTO, {"libre": "acero", "tope": "gris", "elegida": "oro", "cara": "gris"}[como])
    return l.lista()


def pieza_vitrina(como):
    """Un expositor: la pieza, en grande, sobre su balda."""
    l = Lienzo(0, 34, ANCHO + 2, 93)
    boton(l, 1, 35.6, ANCHO, 89.4, "gris" if como == "vendida" else "acero")
    if como == "elegida":
        l.caja(1, 35.6, ANCHO, 89.4, 6, CLARO)
        l.caja(2.2, 36.8, ANCHO - 2.4, 87, 4.8, tono((70, 84, 112), (42, 52, 74), 35, 125))
    l.caja(4, 38.6, 46, 45, 3, (12, 16, 28))
    if como != "vendida":
        halo(l, 27, 61, 21, (255, 214, 130), 130)
    l.caja(4, 81.6, 46, 3, 1.2, tono((222, 150, 44), (146, 84, 20), 81, 85))
    if como != "vendida":
        l.caja(6, 106, 42, 12.6, 4.4, BRONCE)
        l.caja(6.6, 106.6, 40.8, 11.4, 3.9, HONDO)
    return l.lista()


def pestana(n):
    l = Lienzo(4, 19, 168, 16)
    pestanas(l, PESTANAS, n)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("taller_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(acero(im), x, y, letras, prov, f"taller_{nombre}")

    trozos = {"objeto": pieza(objeto("trabajos"), 4, 32, "objeto"), "tira": pieza(objeto("mejoras"), 4, 32, "tira"), "sala": pieza(sala(), 4, 32, "sala"), "cuerpo": pieza(cuerpo(), 4, 126, "cuerpo"), "pestanas": [pieza(pestana(n), 4, 19, f"pestana{n}") for n in range(2)], "mejoras": {}}
    # Cada letra mide 256 píxeles como mucho: lo más grande va en dos mitades.
    barras = [barra(n) for n in range(21)]
    mitad = barras[0].width // 2
    h = [Hoja(f"barra{k}", [acero(b).crop((mitad * k, 0, mitad * (k + 1), b.height)) for b in barras], 64, letras, prov, "taller") for k in range(2)]
    trozos["barra"] = [h[0].en(n, 31) + h[1].en(n, 31 + mitad // E) for n in range(21)]
    h = Hoja("silueta0", [acero(silueta(k)) for k in range(4)], 36, letras, prov, "taller")
    h2 = Hoja("silueta1", [acero(silueta(k)) for k in range(4)], 54, letras, prov, "taller")
    trozos["puesto"] = [(h2 if k % 2 else h).en(k, 8 if k < 2 else 152) for k in range(4)]
    for donde, y in (("", PIE_Y), ("_hondo", PIE_HONDO)):
        trozos["principal" + donde] = {c: pieza(fila(y, *PRINCIPAL, PIE_ALTO, c), 60, y - 1, f"principal{donde}_{c}") for c in ("oro", "gris", "verde")}
        trozos["volver" + donde] = {c: pieza(fila(y, *VOLVER, PIE_ALTO, c), 4, y - 1, f"volver{donde}_{c}") for c in ("acero", "gris", "verde")}
    trozos["comprar"] = {c: pieza(fila(PIE_HONDO, FUERA, ENTERO, PIE_ALTO, c), 4, PIE_HONDO - 1, f"comprar_{c}") for c in ("oro", "gris", "verde")}
    h = Hoja("tarjeta", [acero(tarjeta(c)) for c in ("acero", "gris", "verde")], 71, letras, prov, "taller")
    trozos["tarjetas"] = [{v: h.en(n, x - 1) for n, v in enumerate(("viva", "gris", "verde"))} for x in COLUMNAS]
    estados = ("libre", "cara", "tope", "elegida", "vacia")
    for f in range(3):
        h = Hoja(f"mejora{f}", [acero(mejora(c, MEJORAS[f])) for c in estados], int(MEJORAS[f]), letras, prov, "taller")
        trozos["mejoras"][str(f)] = {c: [h.en(n, x - 1) for x in COLUMNAS] for n, c in enumerate(estados)}
    estados = ("libre", "elegida", "vendida")
    ps, corte = [acero(pieza_vitrina(c)) for c in estados], 46 * E
    h = [Hoja(f"pieza{k}", [p.crop((0, corte * k, p.width, corte if k == 0 else p.height)) for p in ps], 34 + 46 * k, letras, prov, "taller") for k in range(2)]
    trozos["piezas"] = [{c: h[0].en(n, x - 1) + h[1].en(n, x - 1) for n, c in enumerate(estados)} for x in COLUMNAS]
    (RES / "font/taller.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    textos = [("taller_uso", 6.2, 54), ("taller_pista", 6.2, 45.6), ("taller_pie", 7, PIE_Y + 9.8), ("taller_pie_hondo", 7, PIE_HONDO + 9.8), ("taller_pie_chico", 5.6, PIE_Y + 9.3), ("taller_pie_hondo_chico", 5.6, PIE_HONDO + 9.3), ("taller_tarjeta", 6.8, 94.4), ("taller_precio", 5.8, 101.2)]
    textos += [(f"taller_mejora{f}", 5.6, MEJORAS[f] + 7.5) for f in range(3)] + [(f"taller_mejora{f}_chica", 4.8, MEJORAS[f] + 7.3) for f in range(3)] + [(f"taller_coste{f}", 5.6, MEJORAS[f] + 14.2) for f in range(3)]
    textos += [(f"taller_pieza{n}", 6.2, 93 + 7.4 * n) for n in range(2)] + [("taller_cuesta", 7, 114.8)]
    textos += [("taller_titulo", 8.6, 147), ("taller_sub", 5.8, 156.6), ("taller_linea0", 6.6, 172), ("taller_linea1", 6.6, 181), ("taller_nombre", 8.6, 142.6)] + [(f"taller_encanto{n}", 6.6, 157 + 18.6 * n) for n in range(2)] + [(f"taller_que{n}", 5.8, 165 + 18.6 * n) for n in range(2)]
    medidas = {}
    for t in textos:
        medidas |= dict([escritura(*t)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_taller.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
