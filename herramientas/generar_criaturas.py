#!/usr/bin/env python3
"""Las criaturas propias, salvo los esbirros y los vecinos: el Cerril y el Rey Creeper.

Cada una se esculpe y se anima en herramientas/criaturas/. Aquí se escriben sus modelos, su esqueleto (calvoscraft/esqueletos/<cuál>.json, lo que lee ciudad/Esqueleto.java), su entidad del paquete de Bedrock y, si lo tiene, su trofeo de la noche de caza.

    generar_criaturas.py                               las escribe todas
    generar_criaturas.py jabali                        solo esa
    generar_criaturas.py --fotos CARPETA [cuál…]       las dibuja, sin abrir el juego
    generar_criaturas.py --ver CARPETA cuál [gesto…]   un vídeo y una hoja de fotogramas de cada gesto
"""
import importlib
import json
import sys
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache, partial
from pathlib import Path

from PIL import Image

from criaturas import criatura
from modelador import RES

#: Cuál -> su módulo y lo que se le pasa para esculpirla y moverla. En el paquete de Bedrock y en ciudad/Criatura.java se llama igual.
CRIATURAS = {"jabali": ("jabali", {}), "rey_creeper": ("rey_creeper", {})}


@lru_cache(1)
def esculpida(nombre):
    """Su módulo y su escultura, ya partida por sus articulaciones."""
    modulo, suyo = CRIATURAS[nombre]
    m = importlib.import_module(f"criaturas.{modulo}")
    return m, m.esculpir(**suyo).acabar()


def figura(nombre):
    m, molde = esculpida(nombre)
    return m.figura(molde, **CRIATURAS[nombre][1])


def mallas(nombre):
    """modelo -> sus caras, para la vista previa y para cruces.py."""
    return criatura.mallas(nombre, esculpida(nombre)[1])


FIGURAS = {n: partial(figura, n) for n in CRIATURAS}


def escribir(nombre):
    """Sus modelos, su esqueleto y su entidad de Bedrock. Devuelve cuántas caras tiene y cuántos puntos de dibujo."""
    from animador_bedrock import exportar
    from generar_bedrock import BEDROCK

    f, molde = figura(nombre), esculpida(nombre)[1]
    for carpeta in ("items", "models/item", "textures/item", "rumbos/item"):
        for viejo in (RES / carpeta / "criatura").glob(f"{nombre}_*"):
            viejo.unlink()
    for viejo in (BEDROCK / "textures/entity" / nombre).glob("*.png"):
        viejo.unlink()
    igual, caras, puntos = getattr(molde, "igual", {}), 0, 0
    for h, l in molde.piezas.items():
        if l.caras and h not in igual:
            l.escribir(criatura.modelo(nombre, molde, h), rumbos=True)
            with Image.open(RES / f"textures/item/{criatura.modelo(nombre, molde, h)}.png") as im:
                puntos += im.width * im.height
    for p in f.datos()["piezas"]:
        caras += len(json.loads((RES / f"models/item/{p['modelo']}.json").read_text())["elements"])
    f.guardar()
    exportar(f, nombre)
    if hasattr(esculpida(nombre)[0], "trofeo"):
        print("trofeo de", nombre, *esculpida(nombre)[0].trofeo().escribir(f"trofeo/{nombre}", (0, 24, 0), rumbos=True))
    return nombre, len(f.piezas), caras, puntos


if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["--fotos"]:
        from animador import Viva
        from camara import Camara, Modelo

        for c in a[2:] or CRIATURAS:
            f = figura(c)
            v = Viva(f)
            v.avanza(0)
            cam, alto = Camara({n: Modelo(q) for n, q in mallas(c).items()}), f.alto * 16 / f.escala
            w = Image.new("RGB", (1600, 800))
            for i, g in enumerate((28, 205)):
                w.paste(cam.foto(v.piezas(), g, 8, (0, alto / 2, 0), 620 / alto, (800, 800)), (800 * i, 0))
            Path(a[1]).mkdir(parents=True, exist_ok=True)
            w.save(Path(a[1]) / f"{c}.jpg", quality=90)
    elif a[:1] == ["--ver"]:
        figura(a[2]).ver(mallas(a[2]), a[1], gestos=a[3:] or None)
    else:
        cuales = a or list(CRIATURAS)
        with ProcessPoolExecutor(min(3, len(cuales))) as taller:
            hechas = list(taller.map(escribir, cuales))
        for n, piezas, caras, puntos in hechas:
            print(f"{n}: {piezas} piezas, {caras} caras y {puntos // 1000} mil puntos de dibujo")
