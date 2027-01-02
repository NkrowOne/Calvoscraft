#!/usr/bin/env python3
"""Los chillidos del pollo de goma de Gus (ver juego/Pollo.java) y su entrada en las listas de Java y de Bedrock.

Mezcla la grabación de NkrowOne, hecha con su propio pollo, con otras tres de freesound.org cedidas al dominio público (Creative Commons Zero: https://creativecommons.org/publicdomain/zero/1.0/), para que no chille siempre el mismo:
  738610 «Rubber chicken», de ideaph; 521706 «Rubber chicken», de mixmasterdylan; 628157 «Rubberchicken», de Steve.Rufus.
Cada número es su página: https://freesound.org/s/NÚMERO/

  python3 herramientas/generar_sonidos_pollo.py CARPETA   (con propio.mp3, 738610.ogg, 521706.ogg y 628157.ogg; hacen falta ffmpeg, scipy y soundfile)

A la grabación propia se le quita el ruido de fondo. De cada una se recortan los chillidos y se iguala su volumen. En los largos, empieza y se vacía el pollo propio, y por el medio aguanta el 738610, afinado con él y alargado para que dure lo que se tarda en vaciarlo apretando. En las listas solo toca lo que empieza por «juguete.pollo_».
"""
import io
import json
import subprocess
import sys
from pathlib import Path

import numpy as np
import soundfile as sf
from scipy.signal import butter, istft, lfilter, resample_poly, sosfilt, stft

RES = Path(__file__).resolve().parents[1] / "mod/src/main/resources"
HZ = 48000
#: Lo que se oye de lejos, en bloques.
LEJOS = 24
#: Lo que dura un apretón hasta que se queda sin aire, en segundos: la misma cifra que AIRE en Pollo.java.
AIRE = 4.5


def lee(f):
    x, hz = sf.read(f, always_2d=True)
    x = x.mean(1)
    if hz != HZ:
        x = resample_poly(x, HZ, hz)
    return sosfilt(butter(4, 130, "highpass", fs=HZ, output="sos"), x)


def trozo(x, a, b, entra=.004, sale=.02):
    y = x[int(a * HZ): int(b * HZ)].copy()
    n, m = int(entra * HZ), int(sale * HZ)
    y[:n] *= np.linspace(0, 1, n)
    y[-m:] *= np.cos(np.linspace(0, np.pi / 2, m)) ** 2
    return y


def estira(x, veces, tono=1.0):
    """Más largo, con la misma voz."""
    r = subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-af", f"rubberband=tempo={1 / veces}:pitch={tono}:transients=smooth:detector=soft:window=long:pitchq=quality", "-f", "f32le", "-"], input=x.astype(np.float32).tobytes(), capture_output=True, check=True).stdout
    return np.frombuffer(r, np.float32).astype(float)


def une(*trozos, cruza=.04):
    """Uno detrás de otro, fundidos."""
    k = int(cruza * HZ)
    w = np.sin(np.linspace(0, np.pi / 2, k))
    y = trozos[0].copy()
    for z in trozos[1:]:
        y = np.concatenate([y[:-k], y[-k:] * w[::-1] + z[:k] * w, z[k:]])
    return y


def brilla(x, db, desde=3200):
    """Más o menos agudos, a partir de esa frecuencia."""
    a, w = 10 ** (db / 40), 2 * np.pi * desde / HZ
    c, q = np.cos(w), np.sin(w) / np.sqrt(2) * 2 * np.sqrt(a)
    return lfilter([a * ((a + 1) + (a - 1) * c + q), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - q)], [(a + 1) - (a - 1) * c + q, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - q], x)


def limpia(x, calla):
    """Sin el ruido de fondo que se oye en los silencios."""
    n = 2048
    _, t, z = stft(x, HZ, nperseg=n, noverlap=n * 3 // 4)
    fondo = np.percentile(np.concatenate([np.abs(z[:, (t > a) & (t < b)]) for a, b in calla], 1), 80, axis=1)[:, None]
    g = np.clip(1 - (1.6 * fondo / (np.abs(z) + 1e-12)) ** 2, .06, 1)
    g = (g + np.roll(g, 1, 1) + np.roll(g, -1, 1)) / 3
    return istft(z * g, HZ, nperseg=n, noverlap=n * 3 // 4)[1][: len(x)]


def junta(antes, medio, despues, nota, dura=AIRE):
    """Un apretón con trozos de varias grabaciones: lo de en medio se sube o se baja hasta la nota de los extremos, se iguala con ellos y se alarga lo que falte."""
    k = int(.08 * HZ)
    medio = estira(medio, (dura - (len(antes) + len(despues)) / HZ + .08) / (len(medio) / HZ), nota)
    fuerza = lambda y: np.sqrt(np.mean(y ** 2))
    medio = medio * np.linspace(fuerza(antes[-2 * k: -k]) / fuerza(medio[:k]), fuerza(despues[k: 2 * k]) / fuerza(medio[-k:]), len(medio))
    y = une(antes, medio, despues)
    return trozo(y, 0, len(y) / HZ, sale=.06)


def largo(x, a, cuerpo, cae, b, dura=AIRE):
    """Un apretón entero: el golpe de aire del principio, lo de en medio alargado y cómo se vacía."""
    antes, medio, despues = x[int(a * HZ): int((cuerpo + .04) * HZ)], x[int(cuerpo * HZ): int((cae + .04) * HZ)], x[int(cae * HZ): int(b * HZ)]
    falta = dura - (len(antes) + len(despues)) / HZ + .08
    y = une(antes, estira(medio, falta / (len(medio) / HZ)), despues)
    return trozo(y, 0, len(y) / HZ, sale=.06)


def volumen(x):
    """LUFS de lo que suena, sin los silencios (ITU-R BS.1770)."""
    y = lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1, -1.69065929318241, .73248077421585], x)
    y = lfilter([1, -2, 1], [1, -1.99004745483398, .99007225036621], y)
    k = int(.05 * HZ)
    p = np.array([np.mean(y[i: i + k] ** 2) for i in range(0, max(1, len(y) - k), k // 2)])
    return -.691 + 10 * np.log10(p[p > p.max() * .05].mean())


def nivela(x, lufs):
    """A ese volumen, con los picos redondeados y nunca por encima de −1 dB."""
    for _ in range(6):
        x = x * 10 ** ((lufs - volumen(x)) / 20)
        x = np.where(np.abs(x) > .6, np.sign(x) * (.6 + .28 * np.tanh((np.abs(x) - .6) / .28)), x)
    return x


def parejo(x, suave=.12, cuanto=.55):
    """Sin subidas y bajadas bruscas a lo largo del apretón."""
    k = int(suave * HZ)
    e = np.sqrt(np.convolve(x ** 2, np.ones(k) / k, "same")) + 1e-4
    return x * (e.max() / np.maximum(e, e.max() * .2)) ** cuanto


def todos(carpeta):
    mio = subprocess.run(["ffmpeg", "-v", "error", "-i", str(Path(carpeta) / "propio.mp3"), "-map", "0:a", "-f", "wav", "-"], capture_output=True, check=True).stdout
    mio = limpia(lee(io.BytesIO(mio)), ((4.5, 4.62), (6.14, 6.28), (7.4, 7.56)))
    a, b, c = (lee(Path(carpeta) / f"{n}.ogg") for n in (738610, 521706, 628157))
    de = lambda x, e, s: x[int(e * HZ): int(s * HZ)]
    d = {}
    for k, (e, s) in enumerate(((.57, .755), (.755, 1.095), (1.125, 1.34), (1.35, 1.615), (1.645, 1.87), (1.875, 2.2), (6.35, 6.665), (7.64, 8.0))):
        d[f"pollo_{k}"] = (trozo(mio, e, s, entra=.002), -11.5)
    d["pollo_8"] = (trozo(estira(de(c, 9.22, 9.62), 1, .86), 0, .34, sale=.05), -11.5)
    d["pollo_9"] = (trozo(brilla(b, 9), 1.5, 1.83, sale=.05), -11.5)
    for k, (e, s) in enumerate(((.195, .26), (.3, .365), (.365, .435), (.46, .55))):
        d[f"pollo_bote_{k}"] = (trozo(mio, e, s, entra=.002, sale=.012), -14)
    for k, (e, medio, s, nota) in enumerate((((3.225, 3.6), ((6.3, 7.4), (.95, 1.75)), (3.645, 4.39), .93), ((4.705, 5.19), ((10.4, 11.1), (6.6, 7.4)), (5.23, 6.025), .94), ((7.64, 7.99), ((.55, 1.35), (10.6, 11.1)), (8.07, 8.73), 1.15))):
        d[f"pollo_largo_{k}"] = (parejo(junta(de(mio, *e), une(*(de(a, *m) for m in medio)), de(mio, *s), nota)), -12.5)
    for k, q in enumerate(((.1, .5, 2.3, 3.1), (5.5, 5.9, 7.9, 8.68))):
        d[f"pollo_largo_{k + 3}"] = (parejo(largo(a, *q)), -12.5)
    for k, (e, s) in enumerate(((3.63, 4.39), (5.215, 6.025), (6.705, 7.28), (8.055, 8.73))):
        d[f"pollo_suelta_{k}"] = (trozo(mio, e, s, sale=.06), -14)
    for k, e in enumerate((2.68, 10.92, 17.87)):
        d[f"pollo_aire_{k}"] = (trozo(c, e, e + .44, sale=.06), -17)
    return {n: nivela(x, v) for n, (x, v) in d.items()}


def escribe(x, f):
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_bytes(subprocess.run(["ffmpeg", "-v", "error", "-f", "f32le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=x.astype(np.float32).tobytes(), capture_output=True, check=True).stdout)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("juguete.pollo_")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


def main():
    from generar_sonidos_suerte import BEDROCK, JAVA
    hechos = todos(sys.argv[1])
    for n, x in hechos.items():
        for d in (JAVA / "sounds/juguete", BEDROCK / "juguete"):
            escribe(x, d / f"{n}.ogg")
        print(f"{n:15} {len(x) / HZ:5.2f} s  {volumen(x):6.1f} LUFS  pico {20 * np.log10(np.abs(x).max()):5.1f} dB")
    lista(JAVA / "sounds.json", None, {f"juguete.{n}": {"sounds": [{"name": f"calvoscraft:juguete/{n}", "attenuation_distance": LEJOS}]} for n in hechos})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:juguete.{n}": {"category": "record", "min_distance": 2, "max_distance": LEJOS, "sounds": [f"sounds/juguete/{n}"]} for n in hechos})


if __name__ == "__main__":
    main()
