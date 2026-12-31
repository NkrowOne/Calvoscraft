#!/usr/bin/env python3
"""Las fotos que ocupan los huecos vacíos de las tiendas: el final de un estante con pocas cosas, la segunda fila del escaparate y el mercado sin ventas. Las coloca FotosPuesto.java.

    python3 generar_fotos_puestos.py CARPETA_DE_CAPTURAS

Empiezan transparentes por la izquierda, como las de las tarjetas (generar_fondos.py). Solo donde quedan tres huecos o más: en menos, estorban.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageEnhance

import puesto
from generar_menu_calvomatica import escritura
from generar_menu_ivy import E, ESPACIOS, RAIZ, RES, Lienzo

FOTOS = RES / "textures/gui/foto"
#: Captura, dónde está lo que importa (de 0 a 1) y qué parte del ancho se coge. Con «foto:», una de las de generar_fondos.py.
ESTANTES = {
    "defensa": ("torretas/base-completa.jpg", 0.68, 0.535, 0.62),
    "combate": ("foto:fortaleza", 0.5, 0.5, 0.92),
    "explorar": ("foto:viaje", 0.5, 0.52, 0.92),
    "campo": ("foto:mueble_jardin", 0.5, 0.62, 0.9),
    "aventura": ("foto:busca", 0.62, 0.42, 0.72),
}
TIRAS = {
    "bazar": ("mapa/tiendas/por-dentro.jpg", 0.5, 0.27, 1),
    "sastreria": ("mapa/tiendas/por-dentro.jpg", 0.5, 0.80, 1),
    "comida": ("mapa/rotulos/dentro-pizzeria.jpg", 0.62, 0.62, 0.76),
    "armeria": ("mapa/rotulos/dentro-armeria.jpg", 0.5, 0.56, 1),
}


def recorte(capturas, cual, w, h):
    ruta, cx, cy, parte = cual
    im = Image.open(FOTOS / f"{ruta[5:]}.png" if ruta.startswith("foto:") else capturas / ruta).convert("RGB")
    a = im.width * parte
    b = a * h / w
    x = min(max(0, im.width * cx - a / 2), im.width - a)
    y = min(max(0, im.height * cy - b / 2), im.height - b)
    im = im.resize((round(w * E), round(h * E)), Image.Resampling.LANCZOS, (x, y, x + a, y + b))
    return ImageEnhance.Contrast(im).enhance(1.06)


def fundida(im, forma, hasta=0.6, fuerza=0.94):
    """@param forma lo que ocupa, en blanco  @param hasta en qué parte del ancho se ve ya entera"""
    x = np.clip(np.linspace(0, 1, im.width) / hasta, 0, 1)
    velo = Image.fromarray(np.tile((x * x * (3 - 2 * x) * 255 * fuerza).round().astype("uint8"), (im.height, 1)))
    im = im.convert("RGBA")
    im.putalpha(ImageChops.multiply(velo, forma.resize(im.size).getchannel("A")))
    return im


def forma(w, h, r, arriba=True, abajo=True):
    """Un recuadro con las esquinas de la derecha redondeadas."""
    l = Lienzo(0, 0, w, h)
    l.caja(-r, 0 if arriba else -r, w + r, h + (0 if arriba else r) + (0 if abajo else r), r, (255, 255, 255))
    return l.lista()


def main():
    capturas = Path(sys.argv[1])
    for viejo in (RES / "textures/font").glob("fotopuesto_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    filas = {"defensa": (2,), "combate": (0,), "explorar": (1,), "campo": (0,), "aventura": (2,)}
    trozos = {"estantes": {}, "tiras": {}}
    for n, cual in ESTANTES.items():
        im = fundida(recorte(capturas, cual, 92, 18), forma(92, 18, 3.4, abajo=False), 0.5)
        trozos["estantes"][n] = {str(f): puesto.suelta(im.copy(), round(puesto.ESTANTES[f] - 1.6), letras, prov, f"fotopuesto_{n}{f}") for f in filas[n]}
    for n, cual in TIRAS.items():
        trozos["tiras"][n] = [puesto.suelta(fundida(recorte(capturas, cual, w, 19), forma(w, 19, 5, arriba=False), 0.55), 157, letras, prov, f"fotopuesto_{n}{w}") for w in (112, 166)]
    trozos["sin_ventas"] = puesto.suelta(fundida(recorte(capturas, ("foto:monedas", 0.45, 0.5, 0.58), 120, 64), forma(120, 64, 4), 0.6), 71, letras, prov, "fotopuesto_sin_ventas")
    trozos["carta"] = puesto.suelta(carta(), 71, letras, prov, "fotopuesto_carta")
    (RES / "font/fotopuesto.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict(escritura(*t) for t in [("fotopuesto_titulo", 8, 91), *((f"fotopuesto_linea{k}", 6.4, 101 + 8 * k) for k in range(3))])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_fotopuesto.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


def carta():
    """Tapa los dos estantes de abajo del mercado cuando nadie vende nada."""
    l = Lienzo(0, 0, 166, 64)
    l.caja(0, 0, 166, 64, 4, (18, 30, 60))
    return puesto.tenir(l.lista(), *puesto.COLORES["mercado"])


if __name__ == "__main__":
    main()
