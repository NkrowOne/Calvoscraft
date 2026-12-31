#!/usr/bin/env python3
"""Pinta con el diseño de los menús las ventanas de /recetas, que son de otro mod (Polydex) y de los que le añaden páginas.

Parte de sus propias imágenes, así que hay que repetirlo si al actualizarlos cambian: generar_recetas.py CARPETA_DE_MODS
Las reparte PaqueteRecursos.java, encima de las suyas. El juego no asegura qué dibujo queda encima cuando dos se tapan: detrás de una página
va la ventana sin las casillas de arriba (main_pagina), que ya están en la página. La pone RecetasTituloMixin.
"""
import json
import sys
import zipfile
from io import BytesIO
from pathlib import Path
import numpy as np
from PIL import Image

SALIDA = Path(__file__).resolve().parent.parent / "mod/src/main/resources/resourcepacks/servidor/recetas"
PANEL, CLARO, OSCURO = (198,) * 3, (255,) * 3, ((55,) * 3, (85,) * 3)
CARTA, HUECO, LINEA, MARCO, FLECHA = (20, 31, 58), (11, 18, 37), (44, 66, 110), (94, 146, 214), (110, 152, 214)
AZUL, AZUL2 = (43, 92, 158), (28, 63, 117)  # la cabecera de generar_menu_ivy.py
CASILLA = 18
LADO = 15  # a partir de aquí, un cuadro gris es una casilla


def es(a, color):
    return (a[..., :3] == color).all(-1) & (a[..., 3] > 0)


def casillas(a, x, y, columnas, filas):
    """Las casillas que el original deja ver del cofre de debajo."""
    for f in range(filas):
        for c in range(columnas):
            hueco = a[y + f * CASILLA:y + (f + 1) * CASILLA, x + c * CASILLA:x + (c + 1) * CASILLA]
            hueco[:] = (*LINEA, 255)
            hueco[1:-1, 1:-1] = (*HUECO, 255)


def ventana(a, huecos):
    """Una ventana entera: borde, cabecera con el título y casillas."""
    lleno = a[..., 3] > 0
    ys, xs = np.nonzero(es(a, (0, 0, 0)))
    x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
    borde = es(a, (0, 0, 0))
    grises = es(a, PANEL) | es(a, CLARO) | es(a, OSCURO[0]) | es(a, OSCURO[1]) | es(a, (139,) * 3)
    a[grises, :3] = CARTA
    for y in range(y0 + 1, y0 + 17):
        t = (y - y0 - 1) / 15
        fila = grises[y]
        a[y, fila, :3] = [round(p + (q - p) * t) for p, q in zip(AZUL, AZUL2)]
    a[borde, :3] = MARCO
    a[~lleno] = 0
    if y1 > 196:  # la separación con la barra de objetos
        a[192:196, 7:169] = np.where(a[192:196, 7:169, 3:] == 0, (*CARTA, 255), a[192:196, 7:169])
    for h in huecos:
        casillas(a, *h)


def pagina(a, marcos=False):
    """Una imagen de recetas. El gris medio es el fondo de las casillas si llena un cuadro; si no, es una flecha o, si los hay, el marco del resultado."""
    gris, panel = (np.isclose(a[..., :3], c, atol=2).all(-1) & (a[..., 3] > 0) for c in (139, 198))
    resto = es(a, CLARO) | es(a, OSCURO[0]) | np.logical_or.reduce([es(a, (n,) * 3) for n in (175, 177, 178)])
    cuadro = np.lib.stride_tricks.sliding_window_view(gris, (LADO, LADO)).all((-1, -2))
    hueco = np.zeros_like(gris)
    for y, x in np.argwhere(cuadro):
        hueco[y:y + LADO, x:x + LADO] = True
    if marcos:
        for g, h in ((gris, hueco), (gris.T, hueco.T)):
            for y, x in np.argwhere(np.lib.stride_tricks.sliding_window_view(g, 24, 1).all(-1)):
                h[y, x:x + 24] = True
    a[panel | es(a, (120, 124, 126)), :3] = CARTA
    a[gris, :3] = FLECHA
    a[hueco, :3] = HUECO
    a[resto, :3] = LINEA
    for y0 in (0, 128):  # las dos mitades de la imagen, si están las dos
        mitad = a[y0:y0 + 90, :162]
        if mitad.shape[0] < 90 or not mitad[..., 3].any():
            continue
        debajo = np.zeros_like(mitad)
        casillas(debajo, 0, 0, 9, 5)
        falta = mitad[..., 3] == 0
        mitad[falta] = debajo[falta]


def boton(a):
    """De gris a azul, con sus luces y sus sombras."""
    luz = a[..., :3].mean(-1, keepdims=True) / 255
    sombra, medio, alta = (np.array(c, float) for c in ((11, 18, 37), (74, 128, 200), (225, 238, 255)))
    a[..., :3] = np.where(luz < 0.5, sombra + (medio - sombra) * luz * 2, medio + (alta - medio) * (luz * 2 - 1)).round()


ARRIBA = (7, 17, 9, 5)
IMAGENES = {
    "polydex": {
        "sgui/main_pagina": lambda a: ventana(a, [(7, 138, 9, 3)]),
        "sgui/main": lambda a: ventana(a, [ARRIBA, (7, 138, 9, 3)]),
        "sgui/main_inventory": lambda a: ventana(a, [ARRIBA, (7, 138, 9, 3), (7, 196, 9, 1)]),
        "sgui/search": lambda a: ventana(a, [(7, 83, 9, 3)]),
        **{f"sgui/recipe/{n}": lambda a: pagina(a, True) for n in range(3)},
        **{f"sgui/elements/{n}": boton for n in ("back", "next_page", "previous_page", "search", "settings", "page")},
    },
    "brewery": {"gui/polydex": pagina},
    "farmers-delight-patch": {"sgui/polydex/1": pagina, "sgui/polydex/2": pagina},
}


def main(mods):
    faltan = {(m, n) for m, imagenes in IMAGENES.items() for n in imagenes}
    for jar in sorted(Path(mods).glob("*.jar")):
        with zipfile.ZipFile(jar) as z:
            nombres = set(z.namelist())
            for m, n in sorted(faltan):
                ruta = f"assets/{m}/textures/{n.removesuffix('_pagina')}.png"
                if ruta not in nombres:
                    continue
                a = np.array(Image.open(BytesIO(z.read(ruta))).convert("RGBA"))
                IMAGENES[m][n](a)
                destino = SALIDA / m / f"{n}.png"
                destino.parent.mkdir(parents=True, exist_ok=True)
                Image.fromarray(a).save(destino, optimize=True)
                faltan.discard((m, n))
            fuente = "assets/polydex/font/gui.json"
            if fuente in nombres:
                f = json.loads(z.read(fuente))
                f["providers"].append({"type": "bitmap", "file": "polydex:sgui/main_pagina.png", "ascent": 13, "height": 256, "chars": ["p"]})
                (SALIDA / "fuente.json").write_text(json.dumps(f, indent=1) + "\n")
    if faltan:
        sys.exit(f"No están en los mods: {sorted(faltan)}")


main(sys.argv[1])
