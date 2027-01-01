#!/usr/bin/env python3
"""Los sonidos de la Veintiuna, la ruleta y la carrera de cerdos, calculados desde cero como los de las tragaperras.

  python3 herramientas/generar_sonidos_mesas.py   escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)

En las listas solo toca lo que empieza por «mesas.». La bola dura lo que gira: sale de MesasCasino.java.
"""
import json
import re
import subprocess

import numpy as np

import generar_sonidos_suerte as g
from generar_sonidos_suerte import BEDROCK, HZ, JAVA, RAIZ, Pista, apaga, campana, filtra, golpe, plato, ruido, t, tilin, timbal, trompa

FUENTE = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/MesasCasino.java").read_text()
CAE = int(re.search(r"\bCAE = (\d+)", FUENTE)[1]) / 20
#: Hasta dónde se oyen, en bloques. Las mismas cifras que en cada juego.
LEJOS = {"bola": 12, "cae": 12, "pleno": 12, "trompeta": 28, "salida": 28, "galope": 28, "aplauso": 28, "publico": 28}


def ficha(f=1900):
    """Dos fichas de barro que chocan: más secas que una moneda."""
    s = 0.09
    q = t(s)
    x = sum(k * np.sin(2 * np.pi * f * v * q) * np.exp(-q / c) for v, k, c in ((1, 0.8, 0.014), (1.63, 0.5, 0.01), (2.7, 0.3, 0.006)))
    return apaga(x + 0.5 * ruido(s, 1500, 7000) * np.exp(-q / 0.004))


def roce(s, sube=1.0):
    """Un naipe que resbala por el paño."""
    q = t(s)
    return apaga(ruido(s, 1800, 8500) * np.sin(np.pi * (q / s) ** sube) ** 1.5)


def hacer():
    p = Pista(0.4)
    for s, f in ((0, 1900), (0.055, 2150), (0.1, 1780), (0.17, 2300)):
        p.pon(s, ficha(f), 0.7)
    yield "fichas", p.sala().fin()
    p = Pista(0.28)
    yield "carta", p.pon(0, roce(0.13, 0.6), 0.7).pon(0.12, golpe(0.08, 160), 0.45).pon(0.12, ruido(0.03, 2500) * np.linspace(1, 0, int(HZ * 0.03)), 0.5).fin()
    p = Pista(1.3)
    for vuelta in (0, 0.42):
        for i in range(16):
            p.pon(vuelta + 0.02 * i + 0.0004 * i * i, ruido(0.012, 1600, 7000) * np.linspace(1, 0, int(HZ * 0.012)), 0.4 + 0.02 * i)
    yield "baraja", p.pon(0.9, roce(0.2), 0.5).pon(1.1, golpe(0.1, 150), 0.6).sala().fin()
    p = Pista(0.1)
    yield "reloj", p.pon(0, campana(91, 0.1)[: int(HZ * 0.09)], 0.4).pon(0, golpe(0.06, 400), 0.4).fin(0.6)
    p = Pista(1.2)
    for i, n in enumerate((72, 76, 79, 84)):
        p.pon(i * 0.09, campana(n, 0.5), 0.6)
    for i in range(4):
        p.pon(0.4 + 0.07 * i, ficha(1800 + 160 * i), 0.4)
    yield "gana", p.sala(0.18).fin(cola=0.2)
    p = Pista(2.2)
    for i, n in enumerate((67, 72, 76, 79, 84, 88, 91)):
        p.pon(i * 0.075, campana(n, 0.6), 0.5)
    for n in (60, 64, 67, 72):
        p.pon(0.6, trompa(n, 0.7), 0.3)
    p.pon(0.6, plato(1.3), 0.2)
    for i in range(10):
        p.pon(0.7 + 0.09 * i, tilin(2400 + 170 * i, 0.3), 0.16)
    yield "natural", p.sala(0.2).fin(cola=0.3)
    p = Pista(0.6)
    yield "empate", p.pon(0, campana(76, 0.3), 0.6).pon(0.14, campana(76, 0.4), 0.6).sala().fin(0.7)
    p = Pista(0.7)
    yield "pierde", p.pon(0, campana(67, 0.3), 0.5).pon(0.16, campana(60, 0.5), 0.6).pon(0.16, golpe(0.14, 90), 0.3).sala().fin(0.6)
    # La bola: rueda por el borde cada vez más despacio y, al final, rebota entre las casillas.
    q = t(CAE)
    k = q / CAE
    rueda = ruido(CAE, 350, 2600) * (0.55 + 0.45 * np.sin(2 * np.pi * np.cumsum(3.4 - 2.4 * k) / HZ)) * (1 - 0.55 * k)
    p = Pista(CAE).pon(0, rueda * np.minimum(q / 0.15, 1), 0.9)
    s = 0.72 * CAE
    while s < CAE - 0.06:
        p.pon(s, ficha(g.AZAR.uniform(2300, 3300)), 0.75)
        s += 0.05 + 0.26 * (s / CAE - 0.72) / 0.28 * g.AZAR.uniform(0.6, 1)
    yield "bola", p.sala(0.1).fin(cola=0.15)
    p = Pista(0.6)
    for s, f, c in ((0, 2600, 1), (0.09, 2450, 0.6), (0.16, 2350, 0.35), (0.21, 2300, 0.2)):
        p.pon(s, ficha(f), c)
    yield "cae", p.pon(0.02, golpe(0.12, 130), 0.4).sala().fin()
    p = Pista(3)
    for i, (n, s, d) in enumerate(((67, 0, 0.13), (67, 0.15, 0.13), (67, 0.3, 0.13), (72, 0.45, 0.35), (67, 0.85, 0.16), (72, 1.05, 0.16), (76, 1.25, 1.2))):
        p.pon(s, trompa(n, d), 0.55).pon(s, trompa(n - 12, d), 0.3).pon(s, trompa(n + (5 if n == 67 else 3 if n == 76 else 4), d), 0.25)
    p.pon(1.25, plato(1.6), 0.25)
    for i in range(24):
        p.pon(1.3 + 0.06 * i, tilin(g.AZAR.uniform(2300, 4200), 0.25), 0.14)
    yield "pleno", p.sala(0.2).fin(cola=0.4)
    # La llamada de los hipódromos: arpegio de trompeta, en tresillos.
    p = Pista(1.9)
    for n, s, d in ((67, 0, 0.1), (72, 0.13, 0.1), (76, 0.26, 0.1), (79, 0.39, 0.2), (76, 0.62, 0.1), (79, 0.75, 0.1), (76, 0.88, 0.1), (72, 1.01, 0.1), (76, 1.14, 0.1), (67, 1.27, 0.5)):
        p.pon(s, trompa(n, d), 0.6)
    yield "trompeta", p.sala(0.22, 0.5).fin(cola=0.2)
    p = Pista(0.9)
    yield "salida", p.pon(0, golpe(0.2, 110), 0.9).pon(0, plato(0.4), 0.2).pon(0.04, campana(86, 0.5), 0.5).pon(0.18, campana(86, 0.5), 0.5).pon(0.32, campana(86, 0.5), 0.5).sala().fin(cola=0.2)
    # Medio segundo largo de pezuñas de seis cerdos: se repite mientras corren.
    p = Pista(0.85)
    for i in range(14):
        p.pon(i * 0.057 + g.AZAR.uniform(0, 0.02), golpe(0.09, g.AZAR.uniform(110, 210)), g.AZAR.uniform(0.35, 0.8))
    yield "galope", p.fin(0.7)
    p = Pista(2.8)
    for _ in range(420):
        s = g.AZAR.uniform(0, 2.6)
        q = t(0.03)
        p.pon(s, ruido(0.03, g.AZAR.uniform(700, 1300), g.AZAR.uniform(2500, 5200)) * np.exp(-q / 0.006), g.AZAR.uniform(0.3, 1) * min(1, s / 0.25) * (1 - s / 2.9))
    for f in (2100, 1700):
        q = t(0.5)
        p.pon(0.3 if f == 2100 else 1.1, apaga(np.sin(2 * np.pi * np.cumsum(f + 700 * np.sin(np.pi * q / 0.5)) / HZ) * np.sin(np.pi * q / 0.5), 0.05), 0.35)
    yield "aplauso", p.sala(0.15, 0.5).fin(cola=0.5)
    # La grada: empieza tranquila y grita más cada vez, hasta que llega el primero (13 s). Se apaga debajo del aplauso.
    q = t(14.4)
    voces = sum(filtra(ruido(14.4), f * 0.8, f * 1.25) * (1 + 0.5 * np.sin(2 * np.pi * (0.7 + 0.31 * i) * q + i)) for i, f in enumerate((420, 640, 900, 1300, 1900)))
    yield "publico", apaga(Pista(14.4).pon(0, voces / np.abs(voces).max() * np.interp(q, [0, 1, 13, 13.2, 14.4], [0, 0.12, 1, 0.9, 0]), 0.8).sala(0.15, 0.5).fin(0.8, cola=0.5)[: int(HZ * 14.4)], 0.3)


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("mesas.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = dict(hacer())
    for destino in (JAVA / "sounds/mesas", BEDROCK / "mesas"):
        destino.mkdir(parents=True, exist_ok=True)
        for f in destino.glob("*.ogg"):
            f.unlink()
    for nombre, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=g.onda(x), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/mesas", BEDROCK / "mesas"):
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    lejos = lambda q: LEJOS.get(q, 10)
    lista(JAVA / "sounds.json", None, {f"mesas.{q}": {"sounds": [{"name": f"calvoscraft:mesas/{q}", "attenuation_distance": lejos(q)}]} for q in hechos})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:mesas.{q}": {"category": "block", "min_distance": 2, "max_distance": lejos(q), "sounds": [f"sounds/mesas/{q}"]} for q in hechos})
    print("\n".join(f"{q} {len(x) / HZ:.2f} s" for q, x in hechos.items()), f"\n{sum(f.stat().st_size for f in (BEDROCK / 'mesas').iterdir()) // 1024} KB")
