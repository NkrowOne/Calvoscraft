#!/usr/bin/env python3
"""Los sonidos de las tragaperras (Suerte.java y Lluvia.java) y de las máquinas grandes (sonidos_maquinas.py), calculados desde cero: sin muestras ni grabaciones de nadie.
Son los provisionales: al construir el juego, los de mod/sonidos (grabados) ocupan su sitio. Ver mod/sonidos/LEEME.md.

  python3 herramientas/generar_sonidos_suerte.py               escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos_suerte.py --oir carpeta  una tirada entera de cada estilo en un .wav, para escucharla

En las listas solo toca lo que empieza por «suerte.»: las comparte con otros sonidos.
La música del giro dura lo que tardan en parar los tres carretes, y pierde una voz con cada uno. Sale de PARA, en SalaSuerte.java.
"""
import json
import re
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

RAIZ = Path(__file__).resolve().parent.parent
JAVA = RAIZ / "mod/src/main/resources/assets/calvoscraft"
BEDROCK = RAIZ / "servidor/bedrock/sounds"
HZ = 44100
AZAR = np.random.default_rng(7)
#: Hasta dónde se oyen, en bloques. La misma cifra que OYEN en Suerte.java: las máquinas están a doce unas de otras.
LEJOS = 10
#: La rueda, más grande y sin nada al lado. La misma cifra que OYEN_RUEDA en Suerte.java.
RUEDA = 16
#: Los que tienen varias versiones: el juego elige una cada vez.
VARIAS = {f"rueda_tic_{i}": 6 for i in range(4)}
PARA = [int(v) / 20 for v in re.search(r"PARA = \{(.+?)\}", (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/SalaSuerte.java").read_text())[1].split(",")]


def t(s):
    return np.arange(int(HZ * s)) / HZ


def hz(n):
    return 440 * 2 ** ((n - 69) / 12)


def filtra(x, bajo=0, alto=20000):
    n = len(x) + 2048
    f = np.maximum(np.fft.rfftfreq(n, 1 / HZ), 1)
    return np.fft.irfft(np.fft.rfft(x, n) / np.sqrt((1 + (bajo / f) ** 4) * (1 + (f / alto) ** 4)), n)[: len(x)]


def ruido(s, bajo=0, alto=20000):
    return filtra(AZAR.uniform(-1, 1, int(HZ * s)), bajo, alto)


def apaga(x, s=0.01):
    n = min(len(x), int(HZ * s))
    x[-n:] *= np.linspace(1, 0, n)
    return x


# --- Los instrumentos: cada uno, una nota de esa altura y de lo que dure ---------------------------------------------------

def suma(q, f, partes):
    """partes: (veces la nota, cuánto, cuánto tarda en apagarse)."""
    return sum(k * np.sin(2 * np.pi * f * v * q) * np.exp(-q / c) for v, k, c in partes if f * v < 16000)


def campana(n, s):
    q = t(max(s, 0.5))
    return apaga(suma(q, hz(n), [(1, 1, 0.28), (2, 0.5, 0.2), (3.01, 0.25, 0.12), (5.4, 0.18, 0.05), (8.9, 0.1, 0.02)]) * np.minimum(q / 0.002, 1), 0.05)


def pitido(n, s):
    """Una consola antigua: onda cuadrada, suavizada para que no raspe."""
    q = t(s)
    f = hz(n)
    x = sum(np.sin(2 * np.pi * f * k * q) / k for k in range(1, 16, 2) if f * k < 9000)
    return apaga(x * 0.8 * np.exp(-q / (s * 0.9)) * np.minimum(q / 0.003, 1), 0.02)


def banjo(n, s):
    """Una cuerda pulsada."""
    s = max(s, 0.45)
    p = int(HZ / hz(n))
    x = np.zeros(int(HZ * s) + p + 1)
    x[: p + 1] = filtra(AZAR.uniform(-1, 1, p + 1), 0, 7000)
    for a in range(p + 1, len(x), p - 1):
        i = np.arange(a, min(a + p - 1, len(x)))
        x[i] = 0.493 * (x[i - p] + x[i - p - 1])
    x = filtra(x[: int(HZ * s)], 180)
    return apaga(1.6 * x / np.abs(x).max(), 0.05)


def xilofono(n, s):
    q = t(max(s, 0.35))
    x = suma(q, hz(n), [(1, 1, 0.14), (3.0, 0.45, 0.06), (6.2, 0.25, 0.025), (9.8, 0.2, 0.012)])
    x[:300] += ruido(300 / HZ, 2500) * np.linspace(0.6, 0, 300)
    return apaga(x, 0.03)


def eter(n, s):
    """Cristal desafinado que tiembla: el End."""
    q = t(max(s, 0.6))
    f = hz(n) * (1 + 0.004 * np.sin(2 * np.pi * 6 * q))
    fase = 2 * np.pi * np.cumsum(f) / HZ
    x = sum(k * np.sin(v * fase) * np.exp(-q / c) for v, k, c in ((1, 0.8, 0.35), (1.007, 0.6, 0.35), (2.76, 0.3, 0.16), (4.07, 0.16, 0.09)))
    return apaga(x * np.minimum(q / 0.006, 1), 0.08)


def marimba(n, s):
    q = t(max(s, 0.4))
    return apaga(suma(q, hz(n), [(1, 1.1, 0.16), (3.93, 0.35, 0.045), (9.5, 0.12, 0.015)]) * np.minimum(q / 0.0015, 1), 0.03)


def trompa(n, s):
    """Metal corto y gordo, con un golpe de aire al entrar: el Nether."""
    q = t(max(s, 0.12))
    f = hz(n) * (1 - 0.05 * np.exp(-q / 0.012))
    fase = 2 * np.pi * np.cumsum(f) / HZ
    brillo = np.exp(-q / (0.5 * len(q) / HZ))
    x = sum(np.sin(k * fase) / k * (1 if k < 4 else brillo) for k in range(1, 13) if hz(n) * k < 9000)
    return apaga(np.tanh(1.3 * x) * 0.8 * np.minimum(q / 0.008, 1) * np.exp(-q / (len(q) / HZ)), 0.03)


# --- Los ruiditos ---------------------------------------------------------------------------------------------------------

def tilin(f=2650, s=0.35, fuerza=1):
    """Una moneda que choca."""
    q = t(s)
    return fuerza * apaga(suma(q, f, [(1, 0.8, 0.09), (1.51, 0.6, 0.07), (2.43, 0.4, 0.04), (3.6, 0.25, 0.02)]), 0.03)


def golpe(s=0.12, f=170):
    """El tope de un carrete."""
    q = t(s)
    x = np.sin(2 * np.pi * np.cumsum(60 + f * np.exp(-q / 0.018)) / HZ) * np.exp(-q / 0.035)
    return apaga(x + 0.5 * ruido(s, 700, 5000) * np.exp(-q / 0.006))


def burbuja(f=500, s=0.09):
    q = t(s)
    return apaga(np.sin(2 * np.pi * np.cumsum(f * (1 + 1.6 * q / s)) / HZ) * np.sin(np.pi * q / s) ** 0.7)


def muelle(f=130, s=0.45):
    """Un muelle de dibujos animados."""
    q = t(s)
    fase = 2 * np.pi * np.cumsum(f * (1 + 0.9 * q / s) * (1 + 0.35 * np.sin(2 * np.pi * 21 * q) * np.exp(-q / 0.2))) / HZ
    return apaga((np.sin(fase) + 0.5 * np.sin(2 * fase) + 0.35 * np.sin(3 * fase)) * np.exp(-q / 0.17), 0.05)


def cuac(f=330, s=0.13):
    q = t(s)
    fase = 2 * np.pi * np.cumsum(f * (1.25 - 0.5 * q / s)) / HZ
    x = sum(np.sin(k * fase) * np.exp(-(((f * k - 1100) / 700) ** 2)) for k in range(1, 12))
    return apaga(x * np.sin(np.pi * q / s) ** 0.5)


def pico(s=0.12):
    """Un pico contra la piedra."""
    return tilin(3300, s, 0.5) + np.pad(ruido(0.03, 1200, 6000) * np.linspace(0.8, 0, int(HZ * 0.03)), (0, int(HZ * s) - int(HZ * 0.03)))


def timbal(n=38, s=0.35):
    q = t(s)
    f = hz(n) * (1 + 0.5 * np.exp(-q / 0.02))
    return apaga(np.sin(2 * np.pi * np.cumsum(f) / HZ) * np.exp(-q / 0.12) + 0.3 * ruido(s, 100, 900) * np.exp(-q / 0.02))


def chasquido(s=0.05, bajo=4500):
    return ruido(s, bajo) * np.exp(-t(s) / 0.012)


def plato(s=1.2):
    return ruido(s, 5000) * np.exp(-t(s) / 0.35)


def teleporte(s=0.16):
    q = t(s)
    return apaga(np.sin(2 * np.pi * np.cumsum(1500 - 1000 * q / s + 200 * np.sin(2 * np.pi * 45 * q)) / HZ) * np.sin(np.pi * q / s))


def mecha(s=0.12):
    return ruido(s, 3000, 9000) * np.linspace(0.2, 1, int(HZ * s)) ** 2


class Pista:
    def __init__(self, s):
        self.x = np.zeros(int(HZ * s))

    def pon(self, cuando, x, cuanto=1.0):
        a = int(HZ * cuando)
        x = x[: max(0, len(self.x) - a)]
        self.x[a: a + len(x)] += cuanto * x
        return self

    def sala(self, cuanto=0.12, s=0.35):
        """Un poco de eco de sala, para que las notas no suenen secas."""
        n = int(HZ * s)
        eco = AZAR.normal(0, 1, n) * np.exp(-np.arange(n) / (n / 5))
        eco[: int(HZ * 0.008)] = 0
        eco /= np.sqrt((eco ** 2).sum())
        m = len(self.x) + n
        self.x = self.x + cuanto * np.fft.irfft(np.fft.rfft(self.x, m) * np.fft.rfft(eco, m), m)[: len(self.x)]
        return self

    def fin(self, pico=0.8, cola=0.05):
        x = filtra(self.x, 60)
        # El compresor: los picos sueltos no obligan a bajar lo demás.
        x = np.tanh(1.5 * x / np.abs(x).max())
        return apaga(pico * x / np.abs(x).max(), cola)


# --- Los estilos -------------------------------------------------------------------------------------------------------

#: Instrumento, nota de partida, escala, giro (grados de la escala, cada décima), el ruidito que lo acompaña y las dos melodías: (cuándo, en décimas, semitonos).
MAYOR, MENOR, LIDIA, FRIGIA = (0, 2, 4, 5, 7, 9, 11), (0, 2, 3, 5, 7, 8, 10), (0, 2, 4, 6, 7, 9, 11), (0, 1, 4, 5, 7, 8, 10)
ESTILOS = {
    "clasica": (campana, 72, MAYOR, (0, 2, 4, 7, 4, 2), chasquido, [(0, 0), (1, 4), (2, 7), (3, 12), (4.5, 7), (6, 16), (7, 19)]),
    "animales": (banjo, 67, MAYOR, (0, 4, 2, 7, 4, 2, 5, 4), cuac, [(0, 7), (0.8, 9), (1.6, 12), (3.2, 12), (4, 9), (4.8, 7), (5.6, 12), (7.2, 16)]),
    "materiales": (xilofono, 74, MAYOR, (0, 4, 1, 5, 2, 7, 4, 9), pico, [(0, 0), (1, 7), (2, 4), (3, 12), (4, 9), (5, 14), (6, 12), (7, 19)]),
    "objetos": (eter, 64, LIDIA, (0, 2, 3, 6, 4, 7, 6, 3), teleporte, [(0, 0), (1.2, 6), (2.4, 7), (3.6, 11), (4.8, 14), (6.4, 18)]),
    "creeper": (pitido, 69, MENOR, (0, 7, 2, 7, 4, 7, 6, 4), mecha, [(0, 0), (0.7, 3), (1.4, 7), (2.1, 12), (3.5, 10), (4.2, 12), (4.9, 15), (6.3, 19)]),
    "oceano": (marimba, 65, MAYOR, (0, 4, 7, 4, 5, 2, 4, 9), burbuja, [(0, 7), (1.5, 12), (2.5, 9), (3.5, 7), (5, 12), (6, 16), (7.5, 19)]),
    "nether": (trompa, 57, FRIGIA, (0, 0, 2, 1, 4, 3, 2, 1), lambda: timbal(43, 0.2), [(0, 0), (1, 1), (2, 4), (3.5, 7), (4.5, 8), (5.5, 7), (7, 12)]),
}


def nota(escala, grado):
    return escala[grado % len(escala)] + 12 * (grado // len(escala))


def giro_de(e):
    toca, base, escala, giro, extra, _ = ESTILOS[e]
    p = Pista(PARA[2] + 0.1)
    for i in range(int(PARA[2] * 10)):
        s = i / 10
        # Cada vuelta empieza un grado más arriba: parece que va a pasar algo.
        n = base + nota(escala, giro[i % len(giro)] + i // len(giro))
        p.pon(s, toca(n, 0.1), 0.5)
        if s < PARA[1] - 0.05 and i % 2:
            p.pon(s, toca(n + 12, 0.1), 0.2)
        if s < PARA[0] - 0.05 and i % 4 == 0:
            p.pon(s, marimba(base - 12 * (2 if base > 66 else 1) + (7 if i % 8 else 0), 0.2), 0.45)
        if i % 4 == 2:
            p.pon(s, extra(), 0.3)
    # El traqueteo de los carretes que aún giran.
    s = 0.0
    while s < PARA[2] - 0.05:
        p.pon(s, chasquido(0.03, 3500), 0.22)
        s += 0.05 if s < PARA[0] else 0.075 if s < PARA[1] else 0.1
    return p.sala().fin(cola=0.1)


def para_de(e):
    toca, base, _, _, extra, _ = ESTILOS[e]
    p = Pista(0.55)
    p.pon(0, golpe(), 0.9).pon(0, extra(), 0.35).pon(0.02, toca(base, 0.12), 0.55).pon(0.09, toca(base + 12, 0.2), 0.6)
    return p.sala().fin()


def gana_de(e):
    toca, base, _, _, extra, notas = ESTILOS[e]
    p = Pista(1.6)
    for i, (d, n) in enumerate(notas):
        p.pon(d / 10, toca(base + n, 0.16), 0.6).pon(d / 10, campana(base + n + (12 if base < 70 else 0), 0.3), 0.18)
        if i % 2 == 0:
            p.pon(d / 10, extra(), 0.3)
    for i in range(5):
        p.pon(0.85 + i * 0.06, tilin(2500 + 260 * i, 0.3), 0.22)
    return p.sala(0.18).fin(cola=0.2)


def grande_de(e):
    toca, base, escala, _, extra, notas = ESTILOS[e]
    p = Pista(3.6)
    for i in range(10):
        p.pon(i * 0.045, toca(base + nota(escala, i), 0.1), 0.45)
    p.pon(0.45, plato(0.8), 0.18).pon(0.45, golpe(0.2, 120), 0.6)
    for vuelta, sube in ((0.5, 0), (1.45, 5 if escala is not FRIGIA else 1)):
        for i, (d, n) in enumerate(notas):
            s = vuelta + d / 10
            p.pon(s, toca(base + n + sube, 0.18), 0.6).pon(s, toca(base + n + sube - 12, 0.18), 0.3).pon(s, campana(base + n + sube + (12 if base < 70 else 0), 0.3), 0.18)
            if i % 2 == 0:
                p.pon(s, extra(), 0.3).pon(s, golpe(0.1, 90), 0.3)
    # El acorde final, rasgueado, con su trino.
    tercera = 3 if escala is MENOR else 4
    for i, n in enumerate((-12, 0, tercera, 7, 12, 12 + tercera, 19, 24)):
        p.pon(2.4 + i * 0.03, toca(base + n, 0.6), 0.4)
    for i in range(12):
        p.pon(2.6 + i * 0.06, campana(base + (12 if base < 70 else 0) + (12 if i % 2 else 7), 0.2), 0.16)
    p.pon(2.4, plato(), 0.2)
    for _ in range(26):
        p.pon(AZAR.uniform(0.6, 3.1), tilin(AZAR.uniform(2300, 4200), 0.25), AZAR.uniform(0.06, 0.16))
    return p.sala(0.2).fin(cola=0.4)


def comunes():
    p = Pista(0.75)
    p.pon(0, tilin(2700), 0.7).pon(0.07, tilin(3150), 0.45).pon(0.13, golpe(0.08, 220), 0.35)
    yield "moneda", p.pon(0.17, pitido(79, 0.07), 0.3).pon(0.24, pitido(86, 0.22), 0.34).pon(0.24, campana(98, 0.3), 0.2).fin()
    p = Pista(0.75)
    for i in range(6):
        p.pon(i * 0.032, chasquido(0.03, 1500 + 350 * i), 0.7).pon(i * 0.032, xilofono(60 + 2 * i, 0.05)[: int(HZ * 0.05)], 0.25)
    yield "palanca", p.pon(0.2, golpe(0.12, 140), 0.7).pon(0.22, muelle(), 0.55).fin()
    # Dura lo que el último carrete tarda en parar.
    dura = PARA[2] - PARA[1]
    p, s, i = Pista(dura + 0.05), 0.0, 0
    while s < dura - 0.03:
        k = s / dura
        p.pon(s, campana(72 + 12 * k + (4 if i % 2 else 0), 0.15), 0.35 + 0.4 * k).pon(s, chasquido(0.04, 2500), 0.2 + 0.3 * k)
        s += 0.06 - 0.015 * k
        i += 1
    yield "tension", p.sala().fin(cola=0.06)
    # Un «ohhh» de broma, bajito.
    p = Pista(0.75)
    for s, n, d in ((0, 58, 0.2), (0.24, 54, 0.42)):
        q = t(d)
        fase = 2 * np.pi * np.cumsum(hz(n) * (1 - (0.09 * q / d if d > 0.3 else 0)) * (1 + 0.012 * np.sin(2 * np.pi * 7 * q))) / HZ
        boca = 500 + 700 * np.sin(np.pi * q / d)
        p.pon(s, apaga(sum(np.sin(k * fase) * np.exp(-(((hz(n) * k - boca) / 450) ** 2)) for k in range(1, 14)) * np.sin(np.pi * q / d) ** 0.4, 0.03))
    yield "nada", p.sala().fin(0.6)
    p = Pista(0.6)
    yield "recupera", p.pon(0, campana(79, 0.2), 0.6).pon(0.09, campana(84, 0.4), 0.7).pon(0.09, tilin(2900), 0.25).sala().fin()
    p = Pista(0.3)
    yield "cae", p.pon(0, tilin(2500, 0.28), 0.8).pon(0.045, tilin(3000, 0.2), 0.3).fin()
    p = Pista(0.22)
    yield "recoge", p.pon(0, pitido(84, 0.05), 0.4).pon(0.045, campana(91, 0.2)[: int(HZ * 0.17)], 0.6).fin()
    # El bote: el timbre de las máquinas antiguas, una fanfarria y una lluvia de monedas.
    p = Pista(6)
    for i in range(int(5.2 / 0.055)):
        p.pon(i * 0.055, campana(93 if i // 9 % 2 else 88, 0.12)[: int(HZ * 0.25)], 0.2)
    for vuelta, sube in ((0, 0), (1.2, 5), (2.4, 7)):
        for d, n, s in ((0, 0, 0.13), (0.15, 0, 0.13), (0.3, 0, 0.13), (0.45, 4, 0.3), (0.75, 2, 0.13), (0.9, 7, 0.28)):
            p.pon(vuelta + d, trompa(60 + sube + n, s), 0.55).pon(vuelta + d, trompa(67 + sube + n, s), 0.3).pon(vuelta + d, timbal(43 + sube % 7, 0.25), 0.45)
    for n in (48, 60, 64, 67, 72, 76, 79, 84):
        p.pon(3.6, trompa(n, 1.5), 0.28)
    p.pon(3.6, plato(1.6), 0.3)
    for _ in range(90):
        p.pon(AZAR.uniform(0.3, 5.3), tilin(AZAR.uniform(2300, 4300), 0.25), AZAR.uniform(0.08, 0.2))
    yield "bote", p.sala(0.2).fin(cola=0.6)


def de_la_rueda():
    """Los clavos contra la lengüeta: los tres primeros segundos, juntos (SUELTA, en Suerte.java); después, uno a uno."""
    clavo = lambda i: Pista(0.12).pon(0, chasquido(0.03, 2200 + 200 * i), 0.8).pon(0, golpe(0.06, 420 + 30 * i), 0.5).x
    p = Pista(3.2)
    for i in range(88):
        cuando = 7.5 * (1 - (1 - (i + 0.5) / 88) ** (1 / 2.8))
        if cuando < 2.98:
            p.pon(cuando, clavo(i % 6), 0.7)
    yield "rueda_giro", p.fin()
    # Cuatro retrasos, para que el golpe caiga en su sitio aunque el juego solo cuente veinte instantes por segundo.
    for c in range(4):
        for i in range(6):
            yield f"rueda_tic_{c}_{i}", Pista(0.16).pon(c * 0.0125, clavo(i), 0.9).fin()
    for nombre, notas in (("otra", (72, 79)), ("gana", (72, 76, 79, 84)), ("grande", (72, 76, 79, 84, 79, 84, 88, 91)), ("mayor", (72, 76, 79, 84) * 3 + (84, 88, 91, 96))):
        p = Pista(0.1 * len(notas) + 0.9)
        for i, n in enumerate(notas):
            p.pon(i * 0.1, campana(n, 0.5), 0.7)
        yield f"rueda_{nombre}", p.sala().fin(cola=0.3)


def todos():
    q = dict(comunes())
    for e in ESTILOS:
        q |= {f"giro_{e}": giro_de(e), f"para_{e}": para_de(e), f"gana_{e}": gana_de(e), f"grande_{e}": grande_de(e)}
    import sonidos_maquinas  # usa los instrumentos de aquí
    return q | dict(de_la_rueda()) | sonidos_maquinas.todos()


def onda(x):
    return (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()


def entradas(hechos):
    """De cada sonido, sus archivos y hasta dónde se oye."""
    varias = {f"{n}_{i}": n for n, k in VARIAS.items() for i in range(k)}
    q = {}
    for f in hechos:
        q.setdefault(varias.get(f, f), []).append(f)
    return {n: (f, RUEDA if n.startswith("rueda_") else LEJOS) for n, f in q.items()}


def lista(ruta, abre, nuevas):
    """Cambia solo las de las tragaperras y la rueda; las de las otras máquinas son de sonidos_maquinas.py."""
    d = json.loads(ruta.read_text()) if ruta.exists() else {"format_version": "1.20.20", "sound_definitions": {}} if abre else {}
    q = d[abre] if abre else d
    q |= nuevas
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = todos()
    if "--oir" in sys.argv:
        carpeta = Path(sys.argv[sys.argv.index("--oir") + 1])
        for e, (_, _, escala, *_) in ESTILOS.items():
            p = Pista(8.6)
            p.pon(0, hechos["moneda"], 0.7).pon(0.1, hechos["palanca"], 0.6).pon(0.15, hechos[f"giro_{e}"], 0.5)
            for i, g in enumerate((0, 2, 4)):
                paso = 2 ** (escala[g] / 12)
                x = hechos[f"para_{e}"]
                p.pon(PARA[i] + 0.15, np.interp(np.arange(0, len(x), paso), np.arange(len(x)), x), 0.7)
            p.pon(PARA[1] + 0.15, hechos["tension"], 0.5).pon(PARA[2] + 0.3, hechos[f"grande_{e}"], 0.8)
            with wave.open(str(carpeta / f"{e}.wav"), "wb") as w:
                w.setparams((1, 2, HZ, 0, "NONE", ""))
                w.writeframes(onda(p.x))
        sys.exit()
    for destino in (JAVA / "sounds/suerte", BEDROCK / "suerte"):
        destino.mkdir(parents=True, exist_ok=True)
    for nombre, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda(x), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/suerte", BEDROCK / "suerte"):
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    q = entradas(hechos)
    lista(JAVA / "sounds.json", None, {f"suerte.{n}": {"sounds": [{"name": f"calvoscraft:suerte/{f}", "attenuation_distance": lejos} for f in fs]} for n, (fs, lejos) in q.items()})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:suerte.{n}": {"category": "block", "min_distance": 2, "max_distance": lejos, "sounds": [f"sounds/suerte/{f}" for f in fs]} for n, (fs, lejos) in q.items()})
    print(f"{len(hechos)} sonidos, {sum((BEDROCK / f"suerte/{n}.ogg").stat().st_size for n in hechos) // 1024} KB")
