#!/usr/bin/env python3
"""Dibuja el menú de la tumba: el fondo con sus huecos, los pies y la pregunta antes de lo que no se puede deshacer. Mismo sistema que generar_menu_ivy.py."""
import json
import sys

from PIL import Image

from generar_menu_ivy import AZUL, AZUL2, ALTO, ANCHO, BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, NOCHE, RAIZ, RES, SUAVE, TITULO, X0, Y0, Lienzo, piezas, tono

HUECO, FONDO_HUECO = (40, 56, 94), (22, 32, 56)
#: Lo que se lee antes de confirmar.
PREGUNTAS = {
    "abrir": ("¿Dejar que otros la abran?", ("Cualquier jugador podrá abrir tu tumba", "y llevarse lo que hay dentro.", "No se puede deshacer."), "No, mantenerla protegida", "Sí, dejar que la abran"),
    "soltar": ("¿Soltarlo todo al suelo?", ("La tumba se rompe y los objetos caen", "a su lado. Cualquiera podrá recogerlos", "y desaparecen a los 5 minutos."), "No, dejarlo dentro", "Sí, soltarlo todo"),
}


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, NOCHE)
    l.caja(-2.2, -2.2, 180.4, 34, 7.4, tono(AZUL, AZUL2, -2, 32))
    l.caja(-2.2, 24, 180.4, 8, 0, tono((31, 69, 126), AZUL2, 24, 32))
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def huecos():
    l = Lienzo(4, 34, 168, 74)
    for f in range(4):
        for c in range(9):
            l.caja(8 + 18 * c - 0.6, 36 + 18 * f - 0.6, 17.2, 17.2, 3.4, HUECO)
            l.caja(8 + 18 * c, 36 + 18 * f, 16, 16, 3, FONDO_HUECO)
    return l.lista()


def boton(l, x, y, w, h, texto, tam, principal=False):
    if principal:
        l.caja(x, y, w, h, 5, (126, 176, 232))
        l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, 4.4, tono((66, 128, 206), (44, 94, 164), y, y + h))
    else:
        l.caja(x, y, w, h, 5, LINEA)
        l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, 4.4, CARTA2)
    l.texto(texto, x + w / 2, y + h / 2 + tam * 0.35, tam, BLANCO if principal else SUAVE, "ms")


def pie(*botones, texto=None):
    """@param texto dónde va lo que se escribe a mano: x y ancho"""
    l = Lienzo(4, 108, 168, 18)
    if texto:
        l.caja(texto[0], 109, texto[1], 14.6, 5, CARTA)
    for b in botones:
        boton(l, b[0], 109, b[1], 14.6, *b[2:])
    return l.lista()


def pregunta(titulo, lineas, no, si):
    l = Lienzo(4, 34, 168, 92)
    l.caja(5, 36, 166, 69, 6, CARTA)
    l.texto(titulo, 88, 53, 9.6, BLANCO, "ms")
    for i, t in enumerate(lineas):
        l.texto(t, 88, 68 + 10.6 * i, 7.2, SUAVE, "ms")
    # El «No» cae bajo el ratón de quien acaba de pulsar: un doble clic no confirma nada.
    boton(l, 5, 109, 73.4, 14.6, si, 6.2)
    boton(l, 81.4, 109, 89.6, 14.6, no, 6.8, True)
    return l.lista()


def flechas():
    l = Lienzo(132, 17, 40, 14)
    for x, s in ((134, -1), (153, 1)):
        l.caja(x, 18.4, 17, 11, 5, (20, 38, 74))
        m = x + 8.5
        l.trazo([(m - 1.8 * s, 20.7), (m + 1.6 * s, 23.9), (m - 1.8 * s, 27.1)], 1.5, BLANCO)
    return l.lista()


PIES = {
    "recoger": lambda: pie((5, 166, "Recogerlo todo", 7.8, True)),
    "recoger_abrir": lambda: pie((5, 91, "Recogerlo todo", 7.8, True), (98.6, 72.4, "Dejar que otros la abran", 5.7)),
    "recoger_soltar": lambda: pie((5, 91, "Recogerlo todo", 7.8, True), (98.6, 72.4, "Soltarlo todo al suelo", 5.7)),
    "lejos": lambda: pie(texto=(5, 166)),
    "viajar": lambda: pie((115.4, 55.6, "Viajar cerca", 7.2, True), texto=(5, 107.4)),
}


def main():
    for viejo in (RES / "textures/font").glob("tumba_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "tumba_fondo"),
        "huecos": piezas(huecos(), 4, 34, letras, prov, "tumba_huecos"),
        "flechas": piezas(flechas(), 132, 17, letras, prov, "tumba_flechas"),
    }
    trozos |= {k: piezas(f(), 4, 108, letras, prov, f"tumba_{k}") for k, f in PIES.items()}
    trozos |= {f"pregunta_{k}": piezas(pregunta(*v), 4, 34, letras, prov, f"tumba_pregunta_{k}") for k, v in PREGUNTAS.items()}
    fuentes = RES / "font"
    (fuentes / "tumba.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    for nombre, tam, y in (("tumba_nombre", 12, 16), ("tumba_nombre_largo", 8.6, 15), ("tumba_frase", 7.2, 27), ("tumba_pie", 6.8, 118.7)):
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
    anchos = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/menu_ivy.json").read_text())["anchos"]
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_tumba.json").write_text(json.dumps(trozos | {"anchos": anchos}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_tumba.py ver.png
    if len(sys.argv) > 1:
        casos = [(huecos(), PIES["recoger_abrir"]()), (huecos(), PIES["viajar"]()), (pregunta(*PREGUNTAS["abrir"]), None), (pregunta(*PREGUNTAS["soltar"]), None)]
        todo = Image.new("RGBA", (ANCHO * E * len(casos), ALTO * E), (70, 90, 110, 255))
        for n, (medio, p) in enumerate(casos):
            im = fondo()
            im.alpha_composite(medio, ((4 - X0) * E, (34 - Y0) * E))
            if p:
                im.alpha_composite(p, ((4 - X0) * E, (108 - Y0) * E))
            im.alpha_composite(flechas(), ((132 - X0) * E, (17 - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
