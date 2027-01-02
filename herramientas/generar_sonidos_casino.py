#!/usr/bin/env python3
"""La fanfarria de los premios grandes del Casino (SonidoCasino.java), calculada desde cero: sin muestras ni grabaciones de nadie.

  python3 herramientas/generar_sonidos_casino.py               escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos_casino.py --oir carpeta  las dos fanfarrias, en .wav

En las listas solo toca lo que empieza por «sala.».
La música de fondo no sale de aquí: son TEMAS canciones grabadas, cifradas en mod/sonidos/sala (ver sonidos_aparte.py). Aquí solo se apuntan en las listas; sin la clave, la sala se queda sin música.
"""
import json
import subprocess
import sys
import wave

import numpy as np

from generar_sonidos_suerte import BEDROCK, HZ, JAVA, Pista, campana, golpe, plato, tilin, timbal, trompa

#: Las canciones de fondo: las mismas que DURA, en SonidoCasino.java.
TEMAS = 6
LEJOS = {"gran_premio": 20, "premio_mayor": 40}
# En Bedrock, la música sale de un punto quieto en cada ala: entera a 14 bloques y nada a 38 en la del este; en la del oeste, que tiene dos salas, a 20 y a 42 (SonidoCasino.java, FOCOS).
# En Java, el servidor la acerca y la aleja.
ALAS = {"": (14, 38), "_oeste": (20, 42)}
AZAR = np.random.default_rng(23)


def fanfarria(mayor):
    """Redoble, metales que suben, acorde con platillo y monedas; la mayor lo repite un tono más arriba y termina más largo."""
    p = Pista(8.5 if mayor else 4.6)
    for i in range(14):
        p.pon(i * 0.032, timbal(43, 0.2), 0.12 + 0.03 * i)
    frase = ((0, 0, 0.12), (0.14, 4, 0.12), (0.28, 7, 0.12), (0.42, 12, 0.34), (0.8, 9, 0.12), (0.94, 12, 0.14))
    vueltas = ((0.45, 0), (1.6, 2), (2.75, 4)) if mayor else ((0.45, 0),)
    for ini, sube in vueltas:
        for d, n, s in frase:
            p.pon(ini + d, trompa(60 + sube + n, s), 0.5).pon(ini + d, trompa(55 + sube + n, s), 0.26).pon(ini + d, campana(84 + sube + n, 0.3), 0.14)
        p.pon(ini, golpe(0.25, 110), 0.6).pon(ini + 0.42, timbal(41 + sube, 0.35), 0.5)
    fin, sube = vueltas[-1][0] + 1.15, vueltas[-1][1] + 1
    for n in (48, 55, 60, 64, 67, 72, 76, 79):
        p.pon(fin, trompa(n + sube, 1.9 if mayor else 1.3), 0.26)
    p.pon(fin, plato(1.8), 0.32).pon(fin, golpe(0.3, 100), 0.8).pon(fin, timbal(36 + sube, 0.6), 0.7)
    for i in range(30 if mayor else 16):
        p.pon(fin + 0.12 + i * 0.07, campana((84, 88, 91, 96)[i % 4] + sube + (12 if i % 8 > 5 else 0), 0.25), 0.15)
    for _ in range(80 if mayor else 34):
        p.pon(AZAR.uniform(0.9, fin + (3.2 if mayor else 1.8)), tilin(AZAR.uniform(2300, 4300), 0.25), AZAR.uniform(0.05, 0.15))
    return p.sala(0.28, 0.6).fin(cola=0.7)


def todos():
    return {"gran_premio": fanfarria(False), "premio_mayor": fanfarria(True)}


def onda(x):
    return (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("sala.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


def bedrock(sonidos):
    suena = {f"calvoscraft:sala.{q}{foco}": {"category": "ambient", "min_distance": cerca, "max_distance": lejos, "sounds": [{"name": f"sounds/sala/{q}", "stream": True}]} for q in sonidos if q not in LEJOS for foco, (cerca, lejos) in ALAS.items()}
    return suena | {f"calvoscraft:sala.{q}": {"category": "block", "min_distance": 6, "max_distance": LEJOS[q], "sounds": [{"name": f"sounds/sala/{q}"}]} for q in sonidos if q in LEJOS}


if __name__ == "__main__":
    hechos = todos()
    if "--oir" in sys.argv:
        carpeta = sys.argv[sys.argv.index("--oir") + 1]
        for nombre, x in hechos.items():
            with wave.open(f"{carpeta}/{nombre}.wav", "wb") as w:
                w.setparams((1, 2, HZ, 0, "NONE", ""))
                w.writeframes(onda(x))
        sys.exit()
    destinos = (JAVA / "sounds/sala", BEDROCK / "sala")
    for destino in destinos:
        destino.mkdir(parents=True, exist_ok=True)
        for f in destino.glob("*.ogg"):
            f.unlink()
    for nombre, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda(x), capture_output=True, check=True).stdout
        for destino in destinos:
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    sonidos = [f"ambiente_{i}" for i in range(TEMAS)] + list(hechos)
    java = {f"sala.{q}": {"sounds": [{"name": f"calvoscraft:sala/{q}", "attenuation_distance": LEJOS.get(q, 100), **({"stream": True} if q not in LEJOS else {})}]} for q in sonidos}
    lista(JAVA / "sounds.json", None, java)
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", bedrock(sonidos))
    print({f.name: f.stat().st_size // 1024 for f in sorted(destinos[0].iterdir())}, "KB")
