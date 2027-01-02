#!/usr/bin/env python3
"""Los sonidos del Centinela y su entrada en las listas de Java y de Bedrock: la alarma, cuando se le acerca alguien que no es de la base; el saludo, a los que sí lo son, y el de observación, cuando alguien intenta construir donde no puede (ver PiezaBase.java).

  git clone --depth 1 https://github.com/sgossner/vsco-2-ce /tmp/vsco
  python3 herramientas/generar_sonidos_base.py /tmp/vsco   (hacen falta ffmpeg, scipy y soundfile)

Son grabaciones enteras de instrumentos de verdad, de VSCO 2 Community Edition (Versilian Studios, CC0), tal como se tocaron: sin cambiarles la nota ni estirarlas. Aquí solo se colocan, se equilibran y se les pone un poco de eco. En las listas solo toca lo que empieza por «base.».
"""
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import butter, oaconvolve, resample_poly, sosfilt

from generar_sonidos_suerte import BEDROCK, JAVA

HZ = 44100
#: Solo los oyen quien se acerca y los de la base que están al lado: la misma cifra que OYEN en PiezaBase.java.
LEJOS = 16
TROMPA, TROMBON, TIMBAL, ARPA = "Brass/F Horn/stac/MOHorn_stac_", "Brass/Tenor Trombone/stac/tenortbn_stac_", "Percussion/Timpani/Timpani", "Strings/Harp/KSHarp_"


def toma(nombre, dura=None, apaga=0.08, hasta=None):
    """Una grabación desde su ataque, con el pico en 1. @param dura segundos antes de apagarla @param hasta quita lo que chirría por encima de esa frecuencia"""
    x, hz = sf.read(Path(sys.argv[1]) / f"{nombre}.wav", always_2d=True)
    x = resample_poly(x.mean(1), HZ, hz) if hz != HZ else x.mean(1)
    x = sosfilt(butter(2, 50, "highpass", fs=HZ, output="sos"), x)
    if hasta:
        x = sosfilt(butter(2, hasta, fs=HZ, output="sos"), x)
    x = x / np.abs(x).max()
    a = max(0, int(np.argmax(np.abs(x) > 0.08)) - int(0.006 * HZ))
    x = x[a:].copy()
    x[:130] *= np.linspace(0, 1, 130)[: len(x)]
    if dura:
        x = x[: int((dura + 6 * apaga) * HZ)]
        x *= np.exp(-np.maximum(0, np.arange(len(x)) / HZ - dura) / apaga)
    return x


def mezcla(partes, dura, eco, pico, aprieta=1.2):
    """@param partes (segundo, cuánto, grabación) @param eco cuánto se oye la sala @param aprieta cuánto se acerca lo flojo a lo fuerte"""
    x = np.zeros(int(dura * HZ))
    for s, k, y in partes:
        a = int(s * HZ)
        y = y[: len(x) - a]
        x[a: a + len(y)] += k * y
    q = np.arange(int(0.9 * HZ)) / HZ
    sala = np.random.default_rng(7).normal(size=len(q)) * np.exp(-q / 0.17) * np.clip((q - 0.012) / 0.03, 0, 1)
    sala = sosfilt(butter(1, [220, 3800], "bandpass", fs=HZ, output="sos"), sala)
    x = x + eco * oaconvolve(x, sala / np.sqrt((sala ** 2).sum()))[: len(x)]
    x *= np.clip((len(x) - np.arange(len(x))) / (0.25 * HZ), 0, 1) / np.abs(x).max()
    return pico * np.tanh(aprieta * x) / np.tanh(aprieta)


def alarma():
    """El toque de guardia de dos trompas y un trombón, con timbales: dos notas cortas y una más alta, dos veces."""
    p = []
    for s, k, r in ((0, 1, 1), (0.86, 0.8, 2)):
        for i, (c, dura) in enumerate(((0, 0.11), (0.16, 0.11), (0.32, None))):
            alta, fuerza = i == 2, k * (0.75, 0.8, 1)[i]
            p += [(s + c, 0.62 * fuerza, toma(TROMPA + ("F4_v3_rr1" if alta and r == 1 else "F4_v2_rr2" if alta else f"D4_v3_rr{1 + (i + r) % 2}"), dura, hasta=5200)),
                  (s + c, 0.5 * fuerza, toma(TROMBON + ("F3" if alta else "D3") + f"_v2_rr{1 + (i + r) % 2}", dura)),
                  (s + c, 0.42 * fuerza, toma(TROMPA + ("F2" if alta else "D2") + f"_v3_rr{1 + (i + r) % 2}", dura))]
        p += [(s, 0.3 * k, toma(f"{TIMBAL}2_Hit_v3_rr{r}_Sum", 0.25)), (s + 0.32, 0.5 * k, toma(f"{TIMBAL}1_Hit_v3_rr{r}_Sum", 0.5, 0.2))]
    return mezcla(p, 2.5, 0.3, 0.9, 1.8)


def saludo():
    """Un acorde de arpa, de abajo arriba."""
    return mezcla([(0.06 * i, k, toma(f"{ARPA}{n}_mf")) for i, (n, k) in enumerate((("F2", 0.5), ("C3", 0.6), ("F4", 0.7), ("A4", 0.7), ("C5", 0.9)))], 2.6, 0.2, 0.8)


def observa():
    """Una carraca que gira, como la cabeza del Centinela, y una sola nota de campanillas cuando se detiene."""
    return mezcla([(0, 0.34, toma("Percussion/Ratchet1-Slow_v1_rr1_Sum", 0.26, 0.015, 5000)), (0.3, 0.5, toma("Percussion/Glock/glock_medium_G5")), (0.3, 0.45, toma(ARPA + "G5_mf"))], 1.7, 0.2, 0.85)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("base.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    nombres = {"alarma": alarma, "observa": observa, "saludo": saludo}
    for nombre, hace in nombres.items():
        onda = (hace() * 32767).astype("<i2").tobytes()
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda, capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/base", BEDROCK / "base"):
            destino.mkdir(parents=True, exist_ok=True)
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    lista(JAVA / "sounds.json", None, {f"base.{n}": {"sounds": [{"name": f"calvoscraft:base/{n}", "attenuation_distance": LEJOS}]} for n in nombres})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:base.{n}": {"category": "block", "min_distance": 4, "max_distance": LEJOS, "sounds": [f"sounds/base/{n}"]} for n in nombres})
