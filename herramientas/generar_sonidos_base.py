#!/usr/bin/env python3
"""La alarma del Centinela cuando se le acerca alguien que no es de la base (PiezaBase.saludar), calculada desde cero, y su entrada en las listas de Java y de Bedrock.

  python3 herramientas/generar_sonidos_base.py   (hace falta ffmpeg)

Es una bocina eléctrica: una membrana de metal que vibra, no una nota limpia. En las listas solo toca lo que empieza por «base.».
"""
import json
import subprocess

import numpy as np

import generar_sonidos_suerte as g
from generar_sonidos_suerte import BEDROCK, HZ, JAVA, Pista, filtra, ruido, t

#: Solo los oyen quien se acerca y los de la base que están al lado: la misma cifra que OYEN en PiezaBase.java.
LEJOS = 16
#: Cuándo empieza cada toque y a qué altura. Los mismos momentos que TOQUES en PiezaBase.java, que están en tics.
TOQUES = ((0, 740), (0.3, 587), (0.6, 740))
DURA = 0.2


def bocina(f):
    q = t(DURA + 0.05)
    # Arranca un poco grave, como un motor que coge fuerza, y tiembla.
    fase = 2 * np.pi * np.cumsum(f * (1 - 0.12 * np.exp(-q / 0.018)) * (1 + 0.004 * np.sin(2 * np.pi * 37 * q))) / HZ
    x = sum(np.sin(k * fase + 0.7 * k * k) / k ** 0.8 for k in range(1, 15)) + 0.6 * sum(np.sin(k * 1.008 * fase) / k for k in range(1, 9))
    x = np.tanh(0.9 * x) + 0.05 * ruido(len(q) / HZ, 900, 5000)[: len(q)]
    # La campana de metal: refuerza dos bandas y quita lo grave y lo que chirría.
    x = filtra(x, 350, 3600) + 0.7 * filtra(x, 1000, 1500) + 0.35 * filtra(x, 2100, 2700)
    return x * np.minimum(q / 0.008, 1) * np.where(q < DURA, 1, np.exp(-(q - DURA) / 0.012))


def alarma():
    p = Pista(1.15)
    for s, f in TOQUES:
        p.pon(s, bocina(f), 0.5)
    return p.sala().fin(0.5)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("base.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=g.onda(alarma()), capture_output=True, check=True).stdout
    for destino in (JAVA / "sounds/base", BEDROCK / "base"):
        destino.mkdir(parents=True, exist_ok=True)
        (destino / "alarma.ogg").write_bytes(ogg)
    lista(JAVA / "sounds.json", None, {"base.alarma": {"sounds": [{"name": "calvoscraft:base/alarma", "attenuation_distance": LEJOS}]}})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {"calvoscraft:base.alarma": {"category": "block", "min_distance": 4, "max_distance": LEJOS, "sounds": ["sounds/base/alarma"]}})
