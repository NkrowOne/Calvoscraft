#!/usr/bin/env python3
"""Dibuja las imágenes de la página de los cupones: el cupón, los tres paquetes y los aspectos.

    pip install numpy pillow
    python3 web/portada/dibujar_cupones.py
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from PIL import Image, ImageFilter

RAIZ = Path(__file__).resolve().parents[2]
SALIDA = RAIZ / "web/publico/img"
sys.path.insert(0, str(RAIZ / "herramientas"))
import generar_aspectos_cupones as A
import generar_menu_ivy as I
from cupon import cupon

I.E = 8
JUEGOS = ("bosque", "runas", "reloj", "cuervo", "sol", "dragon", "segador")
# Cuántos cupones se ven en cada paquete: sitio y giro de cada uno, del fondo al frente
PAQUETES = {
    5: [(-10, 3, -30), (10, 3, 14), (0, -1, -8)],
    10: [(-14, 5, -34), (14, 5, 24), (-7, -4, -22), (8, -4, 8), (0, 3, -8)],
    20: [(-19, 8, -38), (19, 8, 30), (-15, -3, -30), (15, -3, 20), (-7, -10, -18), (8, -10, 6), (-9, 7, -16), (10, 7, 8), (0, 0, -8)],
}


def guardar(im, nombre, calidad=88):
    im.save(SALIDA / nombre, quality=calidad, method=6)
    print(nombre, im.size, (SALIDA / nombre).stat().st_size // 1024, "KB")


def sombra(im, baja, borrosa, fuerza=130):
    s = Image.new("RGBA", im.size)
    s.paste((8, 2, 26, fuerza), (0, baja), im)
    return s.filter(ImageFilter.GaussianBlur(borrosa))


def monton(sitios):
    entero = Image.new("RGBA", (76 * I.E, 50 * I.E))
    for x, y, g in sitios:
        l = I.Lienzo(-38, -24.5, 76, 50)
        cupon(l, x, y, 12.5, g)
        uno = l.lista()
        entero.alpha_composite(sombra(uno, 8, 5))
        entero.alpha_composite(uno)
    return entero


def fila(fotos, alto, hueco, solape=0.0):
    k = alto / max(f.height for f in fotos)
    fotos = [f.resize((round(f.width * k), round(f.height * k)), Image.Resampling.LANCZOS) for f in fotos]
    ancho = max(f.width for f in fotos) * (1 - solape) + hueco
    im = Image.new("RGBA", (round(ancho * len(fotos) + max(f.width for f in fotos) * solape), alto + 24))
    for n, f in enumerate(fotos):
        capa = Image.new("RGBA", im.size)
        capa.paste(f, (round(ancho * (n + .5) + (im.width - ancho * len(fotos)) / 2 - f.width / 2), (alto - f.height) // 2 + 4))
        im.alpha_composite(sombra(capa, 10, 7))
        im.alpha_composite(capa)
    return im


if __name__ == "__main__":
    l = I.Lienzo(-18, -15, 36, 32)
    cupon(l, 0, 0, 14)
    guardar(l.lista(), "cupon.webp")
    for n, sitios in PAQUETES.items():
        guardar(monton(sitios), f"cupones-{n}.webp")
    with ProcessPoolExecutor() as f:
        espadas = list(f.map(A.retrato, [f"{j}_espada" for j in JUEGOS], [12] * 7, [22] * 7))
        picos = list(f.map(A.retrato, [f"{j}_pico" for j in JUEGOS], [12] * 7, [24] * 7))
    guardar(fila(espadas, 430, 26), "cupones-espadas.webp", 84)
    guardar(fila(picos, 400, 6, .1), "cupones-picos.webp", 84)
