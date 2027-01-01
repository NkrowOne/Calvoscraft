#!/usr/bin/env python3
"""Las fotos de la ventana que enseña lo que traen nuestros mods a quien juega sin ellos (juego/Necesita.java).

Van como letras propias en el texto de la ventana, igual que el panel (juego/VentanaDibujada.java). Cada una se llama como su experiencia.
Las escenas se componen con Blender (CARPETA/modpack-aviso/escenas/experiencias.py); la del mapa es una captura.
    python3 herramientas/generar_experiencias.py CARPETA_DE_ARCHIVOS_DEL_PROYECTO
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageOps

from generar_menu_ivy import ESPACIOS, RES, mover

#: Lo que mide en la ventana, y los píxeles de imagen por cada punto.
ANCHO, ALTO, E, RADIO = 376, 90, 3, 5
#: Lo mayor que cabe en una letra es 256 x 256 píxeles: cada trozo mide estos.
TROZO = (255, 150)
HOJA = RES / "textures/font"
ESCENAS = "modpack-aviso/escenas/"
#: Nombre: imagen y, si hay que recortarla, el rectángulo.
FOTOS = {
    "voz": (ESCENAS + "voz.png", None),
    "mapa": ("mapa-juego/1-mapa.jpg", (400, 208, 1100, 376)),
    "gestos": (ESCENAS + "gestos.png", None),
    "musica": (ESCENAS + "musica.png", None),
    "instrumentos": (ESCENAS + "instrumentos.png", None),
}


def main():
    carpeta = Path(sys.argv[1])
    for viejo in HOJA.glob("experiencia_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xF000))
    prov = [{"type": "space", "advances": ESPACIOS}]
    datos = {}
    grande = (ANCHO * E, ALTO * E)
    forma = Image.new("L", (grande[0] * 4, grande[1] * 4))
    ImageDraw.Draw(forma).rounded_rectangle((0, 0, forma.width - 1, forma.height - 1), RADIO * E * 4, 255)
    forma = forma.resize(grande, Image.Resampling.LANCZOS)
    for nombre, (archivo, corte) in FOTOS.items():
        im = Image.open(carpeta / archivo).convert("RGB")
        im = ImageOps.fit(im.crop(corte) if corte else im, grande, Image.Resampling.LANCZOS).convert("RGBA")
        im.putalpha(forma)
        texto, cursor = "", 0
        for n, (y, x) in enumerate((y, x) for y in range(0, grande[1], TROZO[1]) for x in range(0, grande[0], TROZO[0])):
            t = im.crop((x, y, min(x + TROZO[0], grande[0]), min(y + TROZO[1], grande[1])))
            if t.getpixel((t.width - 1, t.height // 2))[3] == 0:
                raise SystemExit(f"{nombre}: el borde derecho está vacío y el juego lo mediría mal")
            archivo = f"experiencia_{nombre}{n}.png"
            t.quantize(256, Image.Quantize.FASTOCTREE, dither=Image.Dither.FLOYDSTEINBERG).save(HOJA / archivo, optimize=True)
            c = chr(next(letras))
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}", "height": t.height // E, "ascent": 7 - y // E, "chars": [c]})
            texto += mover(x // E - cursor) + c
            cursor = (x + t.width) // E + 1
        datos[nombre] = texto + mover(-cursor)
    (RES / "font/experiencia.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (RES.parents[1] / "calvoscraft/experiencias.json").write_text(json.dumps({"fotos": datos, "ancho": ANCHO, "alto": ALTO}) + "\n")


if __name__ == "__main__":
    main()
