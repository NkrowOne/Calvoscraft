#!/usr/bin/env python3
"""Las fotos de los destinos de los postes de viaje en Bedrock (ui/calvos/destino): una ancha, para su ficha, y otra cuadrada, para el estante.

    python3 herramientas/fotos_destinos.py CARPETA

CARPETA lleva una captura de Java por destino, ID.png, a 1920×1080 y sin interfaz. Cada una se hace en modo espectador, de día, con la cámara en el sitio que dice
su línea: «tp @s X Y Z facing X Y Z». Después, los recortes: izquierda, arriba y ancho, en píxeles de la captura."""
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageEnhance

SALE = Path(__file__).resolve().parent.parent / "servidor/bedrock/textures/ui/calvos/destino"
ANCHA, CUADRADA, ESQUINA = (534, 200), 128, 16

#: Cada destino (Postes.Poste.id): la cámara, adónde mira, el recorte de la ancha y el de la cuadrada.
DESTINOS = {
    "plaza": ((5, 92, 12), (4, 79, -34), (0, 180, 1920), (600, 150, 720)),
    "auditorio": ((-172, 98, -208), (-172, 76, -262), (360, 420, 1200), (900, 440, 400)),
    "invernadero": ((207, 95, -210), (186, 79, -246), (570, 435, 1080), (840, 450, 450)),
    "cerezo": ((40, 100, -262), (12, 82, -305), (60, 330, 1260), (350, 290, 560)),
    "sur": ((118, 106, 238), (76, 92, 184), (540, 255, 1290), (636, 246, 510)),
    "oeste": ((-128, 98, 78), (-86, 92, 44), (420, 336, 1140), (741, 324, 450)),
    "este": ((155, 108, 60), (112, 78, 12), (390, 150, 1440), (450, 195, 450)),
    "artes_o": ((-50, 108, 300), (-100, 77, 352), (0, 360, 1560), (645, 420, 480)),
    "artes_e": ((50, 108, 300), (100, 77, 352), (360, 390, 1560), (1200, 540, 480)),
    "palacio": ((-7, 97, 350), (1, 84, 398), (240, 225, 1440), (654, 135, 600)),
}


def viva(im):
    return ImageEnhance.Contrast(ImageEnhance.Color(im).enhance(1.15)).enhance(1.06)


def redonda(im, r):
    """Con las esquinas redondeadas y un filo claro, como las demás fotos."""
    w, h = im.size
    molde = Image.new("L", (w * 4, h * 4), 0)
    ImageDraw.Draw(molde).rounded_rectangle((0, 0, w * 4 - 1, h * 4 - 1), r * 4, fill=255)
    molde = molde.resize((w, h), Image.LANCZOS)
    dentro = Image.new("L", (w * 4, h * 4), 0)
    ImageDraw.Draw(dentro).rounded_rectangle((8, 8, w * 4 - 9, h * 4 - 9), (r - 2) * 4, fill=255)
    filo = ImageChops.subtract(molde, dentro.resize((w, h), Image.LANCZOS)).point(lambda a: a * 90 // 255)
    sale = im.convert("RGBA")
    sale.paste((255, 255, 255, 255), (0, 0), filo)
    sale.putalpha(molde)
    return sale


def main(carpeta):
    SALE.mkdir(parents=True, exist_ok=True)
    for clave, (_, _, (x, y, w), (cx, cy, lado)) in DESTINOS.items():
        im = Image.open(Path(carpeta) / f"{clave}.png").convert("RGB")
        ancha = im.crop((x, y, x + w, y + round(w * ANCHA[1] / ANCHA[0]))).resize(ANCHA, Image.LANCZOS)
        viva(ancha).quantize(192, dither=Image.Dither.FLOYDSTEINBERG).save(SALE / f"{clave}.png", optimize=True)
        redonda(viva(im.crop((cx, cy, cx + lado, cy + lado)).resize((CUADRADA, CUADRADA), Image.LANCZOS)), ESQUINA).save(SALE / f"{clave}_m.png", optimize=True)
    print(f"{len(DESTINOS)} destinos")


if __name__ == "__main__":
    main(sys.argv[1])
