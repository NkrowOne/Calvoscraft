#!/usr/bin/env python3
"""La moneda que va delante de cada cantidad («¤100»), en todas las letras propias que pueden escribir una y en la de Minecraft.

Repetirlo después de cualquier otro generador que rehaga letras: los demás no conocen la moneda y la quitarían.
Con --comprobar solo avisa de las letras a las que les falta.
"""
import json
import math
import re
import sys
from pathlib import Path
from PIL import Image
from generar_monedas import moneda

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LETRAS = RES / "calvoscraft/font"
DIBUJOS = RES / "calvoscraft/textures/font/precio"
MONEDA = "¤"
#: Las que nunca escriben una cantidad.
SIN = re.compile(r"recetas_|reinicio|globo$|chat|aviso$|baul|(?<!mision_)cuenta$|mision_grande$|mision_mediana$|mision_nombre_chico$|puesto_monedas")
#: Los píxeles por punto de las letras de los menús.
E = 4


def redondo(n):
    return math.floor(n + 0.5)


def dibujo(cuerpo, baja, e, usados):
    """La moneda para una letra de ese cuerpo cuya línea base está desplazada. Alto y subida enteros, como pide el juego: lo que sobra va dentro de la imagen."""
    avance = redondo(cuerpo * 1.08)  # La misma cuenta que Precio.ancho.
    lado = min(cuerpo * 0.9, avance - 1)
    arriba = cuerpo * 0.35 + lado / 2 - baja  # Centrada con las cifras.
    sube = math.ceil(arriba)
    hueco = round((sube - arriba) * 4) / 4
    alto = max(math.ceil(hueco + lado), sube)
    if alto * e % 1:
        alto += 1
    nombre = f"{cuerpo:g}_{hueco:g}_{alto}_{e:g}".replace(".", "")
    archivo = DIBUJOS / f"{nombre}.png"
    if nombre not in usados:
        usados.add(nombre)
        hoja = Image.new("RGBA", (max(1, round((avance - 1) * e)), round(alto * e)))
        im = moneda(256)
        im = im.resize((max(1, round(lado * e * im.width / im.height)), max(1, round(lado * e))), Image.Resampling.LANCZOS)
        hoja.alpha_composite(im, (max(0, min(hoja.width - im.width, round((lado * e - im.width) / 2))), min(hoja.height - im.height, round(hueco * e))))
        # El juego mide hasta el último píxel que no está vacío.
        if hoja.getpixel((hoja.width - 1, 0))[3] == 0:
            hoja.putpixel((hoja.width - 1, 0), (0, 0, 0, 1))
        hoja.save(archivo, optimize=True)
    return {"type": "bitmap", "file": f"calvoscraft:font/precio/{nombre}.png", "height": alto, "ascent": sube, "chars": [MONEDA]}


def guardar(archivo, texto, datos):
    """Con la forma que ya tenía."""
    if texto.startswith("{\n \""):
        nuevo = json.dumps(datos, indent=1)
    elif texto.startswith("{\n  \""):
        nuevo = json.dumps(datos, indent=2)
    else:
        nuevo = json.dumps(datos)
    archivo.write_text(nuevo + ("\n" if texto.endswith("\n") else ""))


def main():
    comprobar = "--comprobar" in sys.argv
    DIBUJOS.mkdir(parents=True, exist_ok=True)
    usados, faltan, cuantas = set(), [], 0
    for f in [*sorted(LETRAS.glob("*.json")), *sorted((LETRAS / "lista").glob("*.json")), RES / "minecraft/font/default.json"]:
        texto = f.read_text()
        datos = json.loads(texto)
        l = datos["providers"]
        ttf = next((p for p in l if p["type"] == "ttf"), None)
        if f.name != "default.json" and (ttf is None or SIN.search(f.stem)):
            continue
        if comprobar:
            if not any(p.get("chars") == [MONEDA] for p in l):
                faltan.append(f.stem)
            continue
        l[:] = [p for p in l if p.get("chars") != [MONEDA]]
        if f.name == "default.json":
            nueva = dibujo(8, 0, E, usados)
        else:
            nueva = dibujo(ttf["size"], ttf["shift"][1], ttf["oversample"] if f.parent.name == "lista" else E, usados)
        l.insert(next((i for i, p in enumerate(l) if p["type"] != "space"), 0), nueva)
        guardar(f, texto, datos)
        cuantas += 1
    if comprobar:
        sys.exit("Sin moneda (ejecuta herramientas/generar_precios.py): " + ", ".join(faltan) if faltan else None)
    for viejo in DIBUJOS.glob("*.png"):
        if viejo.stem not in usados:
            viejo.unlink()
    print(f"Moneda en {cuantas} letras, con {len(usados)} dibujos")


if __name__ == "__main__":
    main()
