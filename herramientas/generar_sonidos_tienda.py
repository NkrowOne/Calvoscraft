#!/usr/bin/env python3
"""Lo que se oye en las tiendas al comprar y cuando no se puede: los provisionales, calculados desde cero, y sus entradas en las listas de Java y de Bedrock.

  python3 herramientas/generar_sonidos_tienda.py   (hace falta ffmpeg)

En el juego los sustituyen las grabaciones de mod/sonidos/tienda (mod/sonidos/LEEME.md). En las listas solo toca lo que empieza por «tienda.».
"""
import json
import subprocess

import generar_sonidos_suerte as g
from generar_sonidos_mesas import ficha
from generar_sonidos_suerte import BEDROCK, HZ, JAVA, Pista, golpe

#: Solo los oye quien compra, que está en el mismo sitio.
LEJOS = 10


def hacer():
    p = Pista(0.5)
    for s, f in ((0, 2283), (0.07, 3441), (0.12, 2600), (0.2, 3650), (0.26, 4433)):
        p.pon(s, ficha(f), 0.7).pon(s, golpe(0.06, 240), 0.3)
    yield "compra", p.sala().fin()
    yield "falta", Pista(0.45).pon(0, golpe(0.12, 170), 0.8).pon(0.22, golpe(0.12, 160), 0.9).fin(0.7)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("tienda.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = dict(hacer())
    for nombre, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=g.onda(x), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/tienda", BEDROCK / "tienda"):
            destino.mkdir(parents=True, exist_ok=True)
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    lista(JAVA / "sounds.json", None, {f"tienda.{q}": {"sounds": [{"name": f"calvoscraft:tienda/{q}", "attenuation_distance": LEJOS}]} for q in hechos})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:tienda.{q}": {"category": "player", "min_distance": 2, "max_distance": LEJOS, "sounds": [f"sounds/tienda/{q}"]} for q in hechos})
