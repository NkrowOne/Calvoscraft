#!/usr/bin/env python3
"""El sonido de los teletransportes (ciudad/EnCubos.java), calculado desde cero: sin muestras ni grabaciones de nadie.

  python3 herramientas/generar_sonidos_viaje.py               escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos_viaje.py --oir a.wav   todos seguidos, para escucharlos

Son los cubos: cada uno da un golpecito, de madera dura o de cerámica, y un soplo de aire los acompaña. Al salir, el golpeteo sube y se deshace en el aire; al llegar, baja, se junta y acaba en un toque grave y blando.
Así, uno es la vuelta del otro. Van al compás de la animación: los tiempos son los de CubosSencillos.java. Hay tres tomas de cada uno y el juego elige.
En las listas solo toca lo que empieza por «viaje.».
"""
import json
import re
import subprocess
import sys
import wave

import numpy as np

from generar_sonidos_suerte import BEDROCK, HZ, JAVA, RAIZ, apaga, onda, t

AZAR = np.random.default_rng(31)
#: Hasta dónde se oye, en bloques.
LEJOS = 16
TOMAS = 3
_codigo = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/CubosSencillos.java").read_text()
FRENTE, VUELA, CAE = (int(re.search(rf"\b{q} = (\d+)[,;]", _codigo)[1]) / 20 for q in ("FRENTE", "VUELA", "CAE"))


def cubo(f, peso=1.0):
    """Un cubo pequeño que choca con otro: pocos modos, sin afinar entre sí, que se apagan enseguida."""
    q = t(0.16)
    x = sum(k * np.sin(2 * np.pi * f * v * q + AZAR.uniform(0, 6)) * np.exp(-q / (c * peso)) for v, k, c in ((1, 1, .030), (2.71, .5, .014), (5.15, .28, .007), (8.4, .14, .004)) if f * v < 15000)
    golpe = AZAR.normal(size=len(q)) * np.exp(-q / .0011) * .35
    return (x + golpe) * np.minimum(q / .0004, 1)


def aire(s, tono, fuerza):
    """Un soplo cuya altura cambia: tono y fuerza, en función del tiempo de 0 a 1."""
    n, paso = 1024, 256
    x, sale = AZAR.normal(size=int(HZ * s) + n), np.zeros(int(HZ * s) + n)
    v, f = np.hanning(n), np.maximum(np.fft.rfftfreq(n, 1 / HZ), 20)
    for i in range(0, len(x) - n, paso):
        u = i / (len(x) - n)
        sale[i:i + n] += np.fft.irfft(np.fft.rfft(x[i:i + n] * v) * np.exp(-(np.log2(f / tono(u)) / .75) ** 2) * fuerza(u)) * v
    return sale[: int(HZ * s)] / 6


def sala(x, mezcla=0.1, s=0.3):
    """Un poco de eco, para que no quede seco."""
    q = t(s)
    cola = AZAR.normal(size=len(q)) * np.exp(-q / (s / 6)) * np.minimum(q / .004, 1)
    cola /= np.sqrt((cola ** 2).sum())
    n = len(x) + len(cola)
    return x + mezcla * np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(cola, n), n)[: len(x)]


def pon(x, cuando, y, k):
    i = int(cuando * HZ)
    y = y[: len(x) - i]
    x[i:i + len(y)] += y * k


def golpes(x, cuantos, desde, dura, tono, fuerza, peso):
    """Repartidos sin compás, pero sin amontonarse."""
    for n in range(cuantos):
        u = (n + AZAR.uniform(.1, .9)) / cuantos
        pon(x, desde + dura * u, cubo(tono(u) * 2 ** AZAR.normal(0, .16), peso(u)), fuerza(u) * AZAR.uniform(.55, 1))


def sale():
    x = np.zeros(int(HZ * (FRENTE + VUELA + .25)))
    golpes(x, 26, 0, FRENTE + .12, lambda u: 620 * 2 ** (1.9 * u), lambda u: .55 + .45 * u - .5 * u ** 4, lambda u: 1.15 - .4 * u)
    golpes(x, 9, FRENTE + .1, VUELA * .7, lambda u: 2500 * 2 ** (.5 * u), lambda u: .34 * (1 - u) ** 1.2, lambda u: .7)
    pon(x, 0, aire(len(x) / HZ, lambda u: 420 * 2 ** (2.9 * u), lambda u: np.sin(np.pi * min(1, u * 1.05)) ** 1.3), .85)
    return sala(x)


def llega():
    fin = FRENTE + CAE
    x = np.zeros(int(HZ * (fin + .4)))
    golpes(x, 8, .12, CAE * .7, lambda u: 3300 * 2 ** (-.5 * u), lambda u: .12 + .24 * u, lambda u: .7)
    golpes(x, 28, CAE * .75, fin - CAE * .75 - .03, lambda u: 2300 * 2 ** (-2 * u), lambda u: .45 + .5 * u, lambda u: .75 + .5 * u)
    pon(x, 0, aire(fin + .06, lambda u: 3000 * 2 ** (-2.9 * u), lambda u: np.sin(np.pi * u ** 1.4) ** 1.2), .8)
    # El último: ya está entero.
    q = t(.3)
    pon(x, fin - .01, np.sin(2 * np.pi * (118 * q + 1.6 * (1 - np.exp(-q / .03)))) * np.exp(-q / .07) * np.minimum(q / .002, 1), .95)
    pon(x, fin - .01, cubo(430, 1.7), .75)
    return sala(x)


def ajusta(x):
    x = apaga(x - x.mean(), .06)
    # Por su parte más fuerte, no por la media: son golpes sueltos.
    ventana = np.ones(int(HZ * .2)) / (HZ * .2)
    x = np.tanh(x * .2 / np.sqrt(np.convolve(x ** 2, ventana, "same").max()) * 1.1) / 1.1
    return x * min(1, .89 / np.abs(x).max())


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("viaje.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = {f"{n}_{i}": ajusta(hace()) for n, hace in (("sale", sale), ("llega", llega)) for i in range(TOMAS)}
    if "--oir" in sys.argv:
        with wave.open(sys.argv[-1], "wb") as w:
            w.setparams((1, 2, HZ, 0, "NONE", ""))
            w.writeframes(onda(np.concatenate([np.pad(x, (0, HZ // 3)) for x in hechos.values()])))
        sys.exit()
    for n, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda(x), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/viaje", BEDROCK / "viaje"):
            destino.mkdir(parents=True, exist_ok=True)
            (destino / f"{n}.ogg").write_bytes(ogg)
        print(f"{n:8} {len(x) / HZ:5.2f} s  {len(ogg) / 1024:5.1f} KB  pico {np.abs(x).max():.2f}")
    tomas = {n: [f"viaje/{n}_{i}" for i in range(TOMAS)] for n in ("sale", "llega")}
    lista(JAVA / "sounds.json", None, {f"viaje.{n}": {"sounds": [{"name": f"calvoscraft:{q}", "attenuation_distance": LEJOS} for q in cuales]} for n, cuales in tomas.items()})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:viaje.{n}": {"category": "player", "min_distance": 2, "max_distance": LEJOS, "sounds": [f"sounds/{q}" for q in cuales]} for n, cuales in tomas.items()})
