#!/usr/bin/env python3
"""Los sonidos del Centinela, calculados desde cero, y su entrada en las listas de Java y de Bedrock: la alarma, cuando se le acerca alguien que no es de la base (PiezaBase.saludar), y el de observación, cuando ese alguien intenta poner un bloque (PiezaBase.observar).

  python3 herramientas/generar_sonidos_base.py   (hace falta ffmpeg)

La alarma es una bocina eléctrica: una membrana de metal que vibra, no una nota limpia. En las listas solo toca lo que empieza por «base.».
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


def observa():
    """Una cámara que se fija en alguien: el motor que la gira, el diafragma que se cierra y dos pitidos cortos."""
    p = Pista(1.25)
    q = t(0.34)
    sube = np.clip(q / 0.1, 0, 1) * np.clip((0.34 - q) / 0.05, 0, 1)
    fase = 2 * np.pi * np.cumsum(190 + 150 * sube) / HZ
    motor = sum(np.sin(k * fase + k) / k ** 0.7 for k in range(1, 12)) * (1 + 0.3 * np.sin(fase / 4))
    p.pon(0, (filtra(motor, 300, 3200) + 0.5 * ruido(len(q) / HZ, 1200, 4500)[: len(q)]) * sube, 0.16)
    for s, f in ((0.36, 2100), (0.395, 2900), (0.43, 1700)):  # Las láminas del diafragma.
        c = t(0.05)
        p.pon(s, (ruido(0.05, 1500, 7000)[: len(c)] + 0.6 * np.sin(2 * np.pi * f * c)) * np.exp(-c / 0.007), 0.4)
    for s, f in ((0.56, 1175), (0.68, 1568)):
        c = t(0.11)
        tono = np.sin(2 * np.pi * f * c) + 0.3 * np.sin(4 * np.pi * f * c) + 0.12 * np.sin(6 * np.pi * f * c)
        p.pon(s, tono * np.minimum(c / 0.004, 1) * np.clip((0.11 - c) / 0.03, 0, 1), 0.32)
    return p.sala().fin(0.6)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("base.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    nombres = {"alarma": alarma, "observa": observa}
    for nombre, hace in nombres.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=g.onda(hace()), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/base", BEDROCK / "base"):
            destino.mkdir(parents=True, exist_ok=True)
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    lista(JAVA / "sounds.json", None, {f"base.{n}": {"sounds": [{"name": f"calvoscraft:base/{n}", "attenuation_distance": LEJOS}]} for n in nombres})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:base.{n}": {"category": "block", "min_distance": 4, "max_distance": LEJOS, "sounds": [f"sounds/base/{n}"]} for n in nombres})
