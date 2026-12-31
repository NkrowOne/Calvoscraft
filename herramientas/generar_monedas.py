#!/usr/bin/env python3
"""El número de monedas de los menús: una moneda con la corona y las cifras de oro, limpias y a su altura.

Salen dos veces: en textures/gui/monedas, para las ventanas (cliente/Monedas.java), y como letras de la fuente «oro», para los cofres dibujados (juego/Monedero.java).
La moneda está ya pintada en iconos/moneda.png; se pinta con Blender (menus/fondos/monedas3d.py, en los archivos del proyecto).
`python3 generar_monedas.py /tmp/hoja.png` guarda además una hoja para revisarlo.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

from generar_menu_ivy import E, ESPACIOS, RAIZ, RES, TITULO
from generar_menu_misiones import DATOS

SALIDA = RES / "textures/gui/monedas"
CIFRAS = "0123456789M"
#: El alto de las cifras y el de la moneda, en píxeles, y cuántas veces es más alta la moneda.
CIFRA, MONEDA, MAS = 144, 176, 1.22
#: Para los cofres: el alto de las cifras grandes y pequeñas, en píxeles de menú, y la altura de la cabecera en la que se apoyan.
COFRE, SUELO = {"": 12, "_chicas": 10}, 16


# ---- La moneda ----

def moneda(alto):
    """Justa, con un filo oscuro que la recorta sobre cualquier fondo."""
    im = Image.open(Path(__file__).parent / "iconos/moneda.png").convert("RGBA")
    filo = max(1, round(alto * 0.012))
    k = (alto - 4 * filo) / im.height
    im = im.resize((round(im.width * k), round(im.height * k)), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (im.width + 4 * filo, alto))
    hoja.alpha_composite(im, (2 * filo, 2 * filo))
    borde = hoja.getchannel("A").filter(ImageFilter.MaxFilter(2 * filo + 1)).filter(ImageFilter.GaussianBlur(filo * 0.6))
    fondo = Image.new("RGBA", hoja.size, (44, 24, 8, 0))
    fondo.putalpha(borde.point(lambda v: round(v * 0.6)))
    fondo.alpha_composite(hoja)
    return fondo


# ---- Las cifras ----

def cifra(c, alto):
    """Cara lisa de crema a oro, un canto corto de bronce y un contorno fino. Justa de ancho."""
    k = 4
    h = alto * k
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(h * 1.22))
    x0, y0, x1, y1 = f.getbbox(c, anchor="ls")
    filo, canto = max(k, round(h * 0.022)), round(h * 0.06)
    w = x1 - x0 + 2 * filo
    base = h - 2 * filo - canto
    cara = Image.new("L", (w, h))
    ImageDraw.Draw(cara).text((filo - x0, base), c, 255, f, "ls")
    solido = cara.copy()
    for d in range(1, canto + 1):
        solido = ImageChops.lighter(solido, ImageChops.offset(cara, 0, d))
    fuera = solido.filter(ImageFilter.MaxFilter(2 * filo + 1)) if filo < 12 else solido
    im = Image.new("RGBA", (w, h), (58, 32, 10, 0))
    im.putalpha(fuera.point(lambda v: round(v * 0.72)))
    im.paste((170, 94, 18, 255), mask=solido)
    t = np.clip((np.arange(h) - (base + y0)) / (y1 - y0), 0, 1)
    filas = np.stack([np.interp(t, (0, 0.5, 1), q) for q in ((255, 255, 250), (249, 224, 180), (208, 122, 50))], -1)
    im.paste(Image.fromarray(np.repeat(filas[:, None], w, 1).astype(np.uint8)), mask=cara)
    return im.resize((max(1, round(w / k)), alto), Image.Resampling.LANCZOS)


# ---- Las letras de los cofres ----

def letras():
    azules = iter(range(0xE700, 0xE800))
    prov = [{"type": "space", "advances": ESPACIOS}]
    datos = {}

    def hoja(nombre, dibujos, alto, suelo):
        """Todos en una fila de casillas iguales; cada uno mide un número entero de píxeles de menú."""
        cada = max(d.width for d in dibujos)
        im = Image.new("RGBA", (cada * len(dibujos), dibujos[0].height))
        for i, d in enumerate(dibujos):
            im.paste(d, (i * cada, 0))
        im.save(RES / f"textures/font/{nombre}.png", optimize=True)
        suyas = [chr(next(azules)) for _ in dibujos]
        prov.append({"type": "bitmap", "file": f"calvoscraft:font/{nombre}.png", "height": alto, "ascent": TITULO[1] - (suelo - alto), "chars": ["".join(suyas)]})
        return suyas, [d.width // E for d in dibujos]

    def entero(d):
        w = math.ceil(d.width / E) * E
        q = Image.new("RGBA", (w, d.height))
        q.paste(d, ((w - d.width) // 2, 0))
        if q.getpixel((w - 1, 0))[3] == 0:
            q.putpixel((w - 1, 0), (0, 0, 0, 1))
        return q

    for clase, alto in COFRE.items():
        l, a = hoja(f"oro_cifras{clase}", [entero(cifra(c, alto * E)) for c in CIFRAS], alto, SUELO)
        datos[f"cifras{clase}"] = {c: [x, w] for c, x, w in zip(CIFRAS, l, a)}
    for clase, alto in COFRE.items():
        # Un número par más alta, para que quede centrada con las cifras.
        mas = alto + 2
        l, a = hoja(f"oro_moneda{clase}", [entero(moneda(mas * E))], mas, SUELO + 1)
        datos[f"moneda{clase}"] = [l[0], a[0]]
    (RES / "font/oro.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    return datos


def main():
    SALIDA.mkdir(parents=True, exist_ok=True)
    for viejo in SALIDA.glob("*"):
        viejo.unlink()
    dibujos = {"moneda": moneda(MONEDA)} | {f"cifra_{c.lower()}": cifra(c, CIFRA) for c in CIFRAS}
    for nombre, im in dibujos.items():
        im.save(SALIDA / f"{nombre}.png", optimize=True)
        (SALIDA / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    datos = letras() | {"anchos": {c: round(dibujos[f"cifra_{c.lower()}"].width / CIFRA, 3) for c in CIFRAS}, "moneda_ventana": [round(dibujos["moneda"].width / MONEDA, 3), MAS]}
    (DATOS / "monedas_oro.json").write_text(json.dumps(datos) + "\n")
    if len(sys.argv) > 1:
        im = Image.new("RGB", (1500, 200), (36, 74, 132))
        im.paste(dibujos["moneda"], (6, 6), dibujos["moneda"])
        x = 230
        for c in CIFRAS:
            d = dibujos[f"cifra_{c.lower()}"]
            im.paste(d, (x, 22), d)
            x += d.width + 2
        im.save(sys.argv[1])


if __name__ == "__main__":
    main()
