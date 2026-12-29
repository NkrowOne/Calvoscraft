"""Fondos del launcher, por capas para poder animarlos: cielo, nubes, ciudad y dos juegos de haces de sol.

Uso: python3 crear_launcher.py CARPETA [nombre…] [--prueba]. La carpeta es public/img/fondos del launcher.
"""
import argparse
import math
from pathlib import Path

import numpy as np
from casas_de_muestra import construir
from cine import a_imagen, cielo, desenfocar, fuerza_haces, pintar
from crear_portada import AGUA, GLOBO, SALIDA, iluminar, leer_ciudad
from PIL import Image
from noria import montar
from visor import preparar

# haces: de dónde salen en la imagen, y su fuerza. quitar: lo que el launcher dibuja suelto o estorba. casas: con casas de ejemplo en las parcelas. noria: con la rueda puesta.
MANANA = dict(hora="manana", haces=(0.02, -0.15, 0.62))
DIA = {
    "ciudad": dict(pos=(0, 96, 62), giro=180, inclinacion=-7, apertura=62, quitar=[GLOBO], **MANANA),
    "parcelas": dict(pos=(149, 97, 77), giro=133.5, inclinacion=18, apertura=60, casas=True, hora="tarde", haces=(0.02, -0.15, 0.62)),
    "calvos": dict(pos=(0, 90, -14), giro=0, inclinacion=-2, apertura=66, **MANANA),
    "noria": dict(pos=(-112, 95, 2), giro=-34, inclinacion=5, apertura=64, noria=True, hora="norte", haces=(0.02, -0.15, 0.62)),
}
# De noche, la misma cámara que de día: el launcher funde una con otra. Los haces salen del lado de la luna.
LUNA = {"ciudad": 0.85, "parcelas": 0.2, "calvos": 0.15, "noria": 0.8}
VISTAS = DIA | {f"{n}-noche": {**v, "hora": "noche", "haces": (LUNA[n], -0.15, 0.3)} for n, v in DIA.items()}
MEDIDA = 1680, 1050
# Dos juegos de franjas: el launcher sube uno mientras baja el otro y parece que la luz se mueve.
ONDAS = ((0.5, 23, 1.0), (0.32, 41, 4.0), (0.24, 67, 2.2), (0.14, 113, 0.7)), ((0.5, 19, 3.4), (0.32, 37, 1.1), (0.24, 71, 5.0), (0.14, 101, 2.9))


def terminar(carpeta, nombres):
    """Lo que sale de las capas: las miniaturas, el fondo desenfocado de las demás pantallas, el globo suelto y el grano de película."""
    for nombre in nombres:
        junta = Image.new("RGBA", (840, 525))
        for capa in ("cielo", "nubes", "ciudad", "haces-1"):
            junta.alpha_composite(Image.open(carpeta / f"{nombre}-{capa}.webp").convert("RGBA").resize(junta.size, Image.Resampling.LANCZOS))
        junta = junta.convert("RGB")
        junta.crop((0, 28, 840, 497)).resize((272, 152), Image.Resampling.LANCZOS).save(carpeta / f"{nombre}-mini.webp", quality=80, method=6)
        if nombre == "ciudad":
            a_imagen(desenfocar(np.asarray(junta, np.float32) / 255, 9)).resize((560, 350)).save(carpeta / "fondo.webp", quality=70, method=6)
    Image.open(SALIDA / "globo.webp").resize((240, 320), Image.Resampling.LANCZOS).save(carpeta / "globo.webp", quality=80, method=6)
    ruido = np.random.default_rng(7).normal(0, 1, (128, 128))
    grano = np.stack([np.where(ruido > 0, 255, 0), (np.abs(ruido) * 6).round().clip(0, 15)], -1).astype(np.uint8)
    Image.fromarray(grano, "LA").save(carpeta / "grano.png", optimize=True)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("carpeta", type=Path)
    p.add_argument("nombres", nargs="*")
    p.add_argument("--prueba", action="store_true", help="pequeñas y rápidas, para buscar encuadre")
    a = p.parse_args()
    a.carpeta.mkdir(parents=True, exist_ok=True)
    W, paleta, origen = leer_ciudad()
    paleta = ["iron_bars" if e.startswith("iron_chain") else e for e in paleta]
    con_casas, paleta = construir(W, paleta, origen)
    datos, luces = preparar(paleta), {}
    medida = tuple(n // 3 for n in MEDIDA) if a.prueba else MEDIDA
    media = tuple(n // 2 for n in medida)
    for nombre in a.nombres or VISTAS:
        v = VISTAS[nombre]
        y, i = math.radians(v["giro"]), math.radians(v["inclinacion"])
        F = np.array([-math.sin(y) * math.cos(i), -math.sin(i), math.cos(y) * math.cos(i)])
        R = np.array([-math.cos(y), 0.0, -math.sin(y)])
        camara = np.array(v["pos"], float) - origen, F, R, np.cross(R, F), math.tan(math.radians(v["apertura"]) / 2)
        trozo, tonos, modelos = (con_casas if v.get("casas") else W).copy(), paleta, datos
        if v.get("noria"):
            trozo, tonos, modelos = montar(W, paleta, datos, origen, "noche" if v["hora"] == "noche" else "dia")
        clave = v.get("casas"), v.get("noria") and v["hora"]
        if clave not in luces:
            luces[clave] = iluminar(trozo, tonos)
            luces[clave][1][len(paleta):] = 0  # de la noria brillan las bombillas, no el bloque entero
        luz, clase = luces[clave]
        for q in v.get("quitar", ()):
            x0, y0, z0, x1, y1, z1 = np.array(q) - np.array(origen * 2)
            trozo[x0:x1, y0:y1, z0:z1] = paleta.index("air")
        ciudad, tapa = pintar(trozo, medida, camara, modelos, v["hora"], luz, clase, AGUA - origen[1], 4 if a.prueba else 14, haces=False)
        fondo, nubes = (a_imagen(c) for c in cielo(media, camara, v["hora"]))
        capas = {"ciudad": a_imagen(ciudad), "cielo": fondo, "nubes": nubes}
        for n, ondas in enumerate(ONDAS):
            I = fuerza_haces(tapa, *v["haces"], ondas)
            capa = np.ones((*I.shape, 4), np.float32) * np.array([*((1.0, 0.985, 0.94) if v["hora"] != "noche" else (0.72, 0.84, 1.0)), 1.0], np.float32)
            capa[..., 3] = I
            capas[f"haces-{n + 1}"] = a_imagen(capa).resize(tuple(n // 3 for n in medida), Image.Resampling.LANCZOS)
        for capa, img in capas.items():
            archivo = a.carpeta / f"{nombre}-{capa}.webp"
            img.save(archivo, quality=95 if capa == "cielo" else 76, alpha_quality=80, method=6)
            print(archivo.name, archivo.stat().st_size // 1024, "KB", flush=True)
    terminar(a.carpeta, a.nombres or VISTAS)


if __name__ == "__main__":
    main()
