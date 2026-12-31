"""Prepara los catorce aspectos para el expositor en 3D de la página de cupones.

    python3 web/portada/cupones/empaquetar.py

Deja las formas y sus datos en publico/aspectos.json y las láminas, juntas, en publico/img/aspectos.webp. Los nombres, los materiales y los precios salen de Aspectos.java.
Con una carpeta detrás, pasa a WebP las imágenes que haya dejado en ella dibujar.js, que es quien lo llama.
"""
import json
import re
import sys
from pathlib import Path

from PIL import Image, ImageFilter

RAIZ = Path(__file__).resolve().parents[3]
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
PUBLICO = RAIZ / "web/publico"
CARAS = ("north", "south", "west", "east", "up", "down")
LADO = 256


def aspectos():
    """(clave, nombre, material, cupones, descripción) de los que se venden solo con cupones."""
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Aspectos.java").read_text()
    return re.findall(r'new Aspecto\("(\w+)", "([^"]+)", Armas\.Tipo\.\w+, Material\.(\w+), 0, (\d+), "([^"]+)"\)', java)


def imagenes(carpeta):
    for png in sorted(carpeta.glob("*.png")):
        im = Image.open(png).convert("RGBA")
        if png.stem == "cupones-portada-fondo":  # Lejos y desenfocada
            im = im.resize((750, 550), Image.LANCZOS).filter(ImageFilter.GaussianBlur(2.2))
        elif png.stem in ("cupones-instrumentos", "cupones-juguetes", "cupones-armeria"):
            im = im.crop(im.getbbox())
        im.save(PUBLICO / f"img/{png.stem}.webp", quality=88, alpha_quality=92, method=6)


def main():
    lista, hoja = [], Image.new("RGBA", (LADO * 7, LADO * 2))
    for n, (clave, nombre, material, cupones, que) in enumerate(aspectos()):
        modelo = json.loads((RES / f"models/item/arma/{clave}.json").read_text())
        lamina = Image.open(RES / f"textures/item/arma/{clave}.png").convert("RGBA")
        assert lamina.size == (LADO, LADO), clave
        x, y = n % 7 * LADO, n // 7 * LADO
        hoja.paste(lamina, (x, y))
        forma = []
        for e in modelo["elements"]:
            assert "rotation" not in e, clave
            for cara, f in e["faces"].items():
                assert not f.get("rotation"), clave
                u = [round(v * LADO / 16) + d for v, d in zip(f["uv"], (x, y, x, y))]
                forma += [CARAS.index(cara), *(round((v - 8) * 16) for v in e["from"] + e["to"]), *u]
        lista.append({"clave": clave, "nombre": nombre, "para": material.lower(), "cupones": int(cupones), "que": que, "forma": forma})
    hoja.save(PUBLICO / "img/aspectos.webp", lossless=True, method=6, exact=False)
    (PUBLICO / "aspectos.json").write_text(json.dumps(lista, ensure_ascii=False, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    main()
    for carpeta in sys.argv[1:]:
        imagenes(Path(carpeta))
