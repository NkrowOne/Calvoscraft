#!/usr/bin/env python3
"""El número de monedas de los menús: cifras de oro en relieve junto a un montón que crece con lo que se tiene.

Salen dos veces: en textures/gui/monedas, para las ventanas (cliente/Monedas.java), y como letras de la fuente «oro», para los cofres dibujados (juego/Monedero.java).
`python3 generar_monedas.py /tmp/hoja.png` guarda además una hoja para revisarlo.
"""
import json
import math
import random
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

from generar_iconos_titulo import LETRA, MADERA, MADERA2, ORO, ORO2, Mini
from generar_menu_ivy import E, ESPACIOS, RAIZ, RES, TITULO
from generar_menu_misiones import DATOS

SALIDA = RES / "textures/gui/monedas"
CIFRAS = "0123456789M"
#: El lienzo de cada montón y el alto de las cifras, en píxeles.
MONTON, CIFRA = (264, 176), 144
#: Para los cofres: el alto de las cifras grandes y pequeñas y el del montón, en píxeles de menú, y la altura de la cabecera en la que se apoyan.
COFRE, SUELO = {"": 12, "_chicas": 10}, 16
MONTON_COFRE = (24, 16)


# ---- Los montones ----

def de_pie(m, x, y, z, r=4, giro=14):
    for w, h in ((r * 0.9, r * 0.5), (r * 0.5, r * 0.9), (r * 0.75, r * 0.75)):
        m.caja(x - w, y - h, z - 0.8, x + w, y + h, z + 0.8, ORO, gira=(0, 0, giro), centro=(x, y, z))
    m.caja(x - 0.8, y - r * 0.45, z - 1.1, x + 0.8, y + r * 0.45, z - 0.7, (255, 238, 150), gira=(0, 0, giro), centro=(x, y, z), liso=True)


def pila(m, x, z, n, azar, r=4):
    for i in range(n):
        m.moneda(x + azar.uniform(-0.35, 0.35), i * 1.75, z + azar.uniform(-0.35, 0.35), r)


def monton(nivel):
    m, a = Mini(40, 24, 24), random.Random(4 + nivel)
    if nivel == 1:
        pila(m, 1, 0, 1, a)
        de_pie(m, -5.5, 3.7, 1.5)
    elif nivel == 2:
        pila(m, -3, 1, 3, a)
        pila(m, 5, -1, 2, a)
        m.moneda(0, 0, -7)
        de_pie(m, -3, 8.7, 1)
    elif nivel == 3:
        for x, z, n in ((-8, 1, 6), (0.6, 2, 4), (8.6, 0, 3), (-3, -7, 2)):
            pila(m, x, z, n, a)
        m.moneda(6, 0, -8.5)
        de_pie(m, 0.8, 10.6, 1.5)
    elif nivel == 4:
        for x, z, n in ((-15, 2, 5), (-6.4, 4, 9), (2.4, 3, 7), (11, 4, 5), (-10, -5, 4), (-1.4, -5, 5), (7, -5, 3), (15.4, -4, 2)):
            pila(m, x, z, n, a)
        for x, z in ((-15, -11), (-5, -12.6), (3.4, -12.4), (12, -11.4)):
            m.moneda(x, 0, z)
        de_pie(m, 11, 12.4, 3.4)
    else:
        # Un cofre abierto del que rebosan.
        for x0, x1, y0, y1, z0, z1 in ((-12, 12, 0, 9, -5, 8),):
            m.caja(x0, y0, z0, x1, y1, z1, MADERA)
            for x in (x0, -1.6, x1 - 3.2):
                m.caja(x - 0.2, y0, z0 - 0.4, x + 3.4, y1 + 0.3, z1 + 0.2, ORO2)
            m.caja(-2.4, 4, z0 - 1, 2.4, 9.4, z0, ORO)
            m.caja(-0.7, 5.4, z0 - 1.3, 0.7, 7.6, z0 - 0.9, (60, 36, 20), liso=True)
        m.caja(-12, 9, 6.6, 12, 20, 9.6, MADERA2, gira=(-14, 0, 0), centro=(0, 9, 8))
        for x in (-12, -1.6, 8.8):
            m.caja(x - 0.2, 9, 6.2, x + 3.4, 20.3, 9.9, ORO2, gira=(-14, 0, 0), centro=(0, 9, 8))
        for i in range(34):
            q = a.uniform(-1, 1)
            m.moneda(q * 9, 8.4 + (1 - abs(q)) * 4.4 * a.uniform(0.5, 1), a.uniform(-3.4, 4.6), 3.4)
        for x, z, n in ((-17, -2, 4), (17, -1, 5), (-14, -10, 2), (14.4, -9.6, 2), (-5, -11.6, 1), (4.4, -12, 2)):
            pila(m, x, z, n, a, 3.7)
        de_pie(m, 3.4, 16.6, 0, 3.8)
    return m


def revelar(m, nivel, ancho, alto):
    """Apoyado abajo a la derecha; los primeros, más pequeños."""
    im = m.f.revelar()
    im = im.crop(im.getbbox())
    filo = max(1, round(alto * 0.012))
    k = min((ancho - 4 * filo) / im.width, (alto - 4 * filo) * (0.56, 0.78, 0.92, 1, 1)[nivel - 1] / im.height)
    im = im.resize((round(im.width * k), round(im.height * k)), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (ancho, alto))
    hoja.alpha_composite(im, (ancho - im.width - 2 * filo, alto - im.height - 2 * filo))
    borde = hoja.getchannel("A").filter(ImageFilter.MaxFilter(2 * filo + 1)).filter(ImageFilter.GaussianBlur(filo * 0.6))
    fondo = Image.new("RGBA", hoja.size, (52, 28, 6, 0))
    fondo.putalpha(borde.point(lambda v: round(v * 0.72)))
    fondo.alpha_composite(hoja)
    return fondo


# ---- Las cifras ----

def cifra(c, alto):
    """Oro macizo: cara con degradado y filo de luz, canto de bronce hacia abajo y contorno oscuro. Justa de ancho."""
    k = 4
    h = alto * k
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(h * 0.99))
    x0, y0, x1, y1 = f.getbbox(c, anchor="ls")
    filo, canto = round(h * 0.055), round(h * 0.10)
    w = x1 - x0 + 2 * filo
    base = h - round(1.9 * filo) - canto
    cara = Image.new("L", (w, h))
    ImageDraw.Draw(cara).text((filo - x0, base), c, 255, f, "ls")
    solido = cara.copy()
    for d in range(1, canto + 1):
        solido = ImageChops.lighter(solido, ImageChops.offset(cara, 0, d))
    fuera = Image.new("L", (w, h))
    for a in range(0, 360, 10):
        fuera = ImageChops.lighter(fuera, ImageChops.offset(solido, round(filo * 0.95 * math.cos(math.radians(a))), round(filo * 0.95 * math.sin(math.radians(a)))))
    im = Image.new("RGBA", (w, h))
    im.paste((58, 30, 6, 255), mask=fuera)

    def franjas(paradas):
        t = np.clip((np.arange(h) - (base + y0)) / (y1 - y0), 0, 1)
        filas = np.stack([np.interp(t, [p for p, _ in paradas], [q[i] for _, q in paradas]) for i in range(3)], -1)
        return Image.fromarray(np.repeat(filas[:, None], w, 1).astype(np.uint8))

    im.paste(franjas([(0, (176, 104, 22)), (1, (126, 68, 12))]), mask=solido)
    im.paste(franjas([(0, (255, 240, 158)), (0.46, (255, 214, 86)), (0.52, (250, 190, 52)), (1, (240, 158, 32))]), mask=cara)
    # La luz entra por arriba: un filo claro en ese borde y otro más oscuro en el de abajo.
    g = round(h * 0.03)
    im.paste((255, 253, 228, 255), mask=ImageChops.subtract(cara, ImageChops.offset(cara, 0, g)))
    im.paste((214, 128, 22, 255), mask=ImageChops.subtract(cara, ImageChops.offset(cara, 0, -g)).point(lambda v: round(v * 0.55)))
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
    l, a = hoja("oro_monton", [entero(revelar(monton(n), n, MONTON_COFRE[0] * E, MONTON_COFRE[1] * E)) for n in range(1, 6)], MONTON_COFRE[1], SUELO)
    datos["montones"], datos["monton"] = l, MONTON_COFRE[0]
    (RES / "font/oro.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    return datos


def main():
    SALIDA.mkdir(parents=True, exist_ok=True)
    for viejo in SALIDA.glob("*"):
        viejo.unlink()
    dibujos = {f"monton{n}": revelar(monton(n), n, *MONTON) for n in range(1, 6)} | {f"cifra_{c.lower()}": cifra(c, CIFRA) for c in CIFRAS}
    for nombre, im in dibujos.items():
        im.save(SALIDA / f"{nombre}.png", optimize=True)
        (SALIDA / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    datos = letras() | {"anchos": {c: round(dibujos[f"cifra_{c.lower()}"].width / CIFRA, 3) for c in CIFRAS}}
    (DATOS / "monedas_oro.json").write_text(json.dumps(datos) + "\n")
    if len(sys.argv) > 1:
        im = Image.new("RGB", (5 * 280, 380), (36, 74, 132))
        for n in range(1, 6):
            im.paste(dibujos[f"monton{n}"], ((n - 1) * 280 + 6, 4), dibujos[f"monton{n}"])
        x = 6
        for c in CIFRAS:
            d = dibujos[f"cifra_{c.lower()}"]
            im.paste(d, (x, 210), d)
            x += d.width + 2
        im.save(sys.argv[1])


if __name__ == "__main__":
    main()
