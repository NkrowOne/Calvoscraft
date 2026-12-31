#!/usr/bin/env python3
"""Los sonidos propios de los instrumentos (Feria.java), calculados desde cero: sin muestras ni grabaciones de nadie.

  python3 herramientas/generar_sonidos.py             escribe los .ogg y sus listas, para Java y para Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos.py --oir a.wav  una escala de cada uno, seguida, para escucharla

Los que dan notas tienen dos tomas, a 6 y a 18 semitonos del fa sostenido más grave: el juego las sube o las baja 6 como mucho, y así el timbre apenas cambia.
"""
import json
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

RAIZ = Path(__file__).resolve().parent.parent
JAVA = RAIZ / "mod/src/main/resources/assets/calvoscraft"
BEDROCK = RAIZ / "servidor/bedrock/sounds"
HZ = 44100
AZAR = np.random.default_rng(4)


def tiempo(s):
    return np.arange(int(HZ * s)) / HZ


def filtro(x, curva):
    """curva: cuánto pasa de cada frecuencia."""
    n = len(x) * 2
    f = np.fft.rfftfreq(n, 1 / HZ)
    return np.fft.irfft(np.fft.rfft(x, n) * curva(f), n)[: len(x)]


def grave(x, corte, orden=2):
    return filtro(x, lambda f: 1 / np.sqrt(1 + (f / corte) ** (2 * orden)))


def agudo(x, corte, orden=2):
    return filtro(x, lambda f: 1 / np.sqrt(1 + (corte / np.maximum(f, 1)) ** (2 * orden)))


def cuerpo(x, resonancias, base=0.35):
    """Las resonancias de una caja: (frecuencia, ancho, cuánto)."""
    return filtro(x, lambda f: base + sum(k * np.exp(-(((f - c) / a) ** 2)) for c, a, k in resonancias))


def envolvente(t, sube, baja, cae=0.0):
    """Sube, cae poco a poco (cae, por segundo) y se apaga en los últimos `baja` segundos."""
    fin = t[-1]
    return np.clip(t / sube, 0, 1) ** 1.3 * np.exp(-cae * t) * np.clip((fin - t) / baja, 0, 1) ** 1.6


def armonicos(fase, f, cuanto, tope=15000):
    s = np.zeros_like(fase)
    for n in range(1, int(tope / f) + 1):
        s += cuanto(n, n * f) * np.sin(n * fase + n * n * 0.7)
    return s


def sierra(fase, f):
    return armonicos(fase, f, lambda n, _: 1 / n)


def vibrato(t, f, hondo, rapido=5.6, desde=0.18):
    """La fase de una nota que empieza quieta y después oscila."""
    return 2 * np.pi * np.cumsum(f * (1 + hondo * np.clip((t - desde) / 0.25, 0, 1) * np.sin(2 * np.pi * rapido * t))) / HZ


def cuerda(f, s, brillo=0.5, cae=0.996):
    """Una cuerda pulsada: un ruido que da vueltas y se va redondeando."""
    n = int(HZ * s)
    p = HZ / f - 0.5
    m = int(p)
    x = np.concatenate((grave(AZAR.uniform(-1, 1, m + 1), 1500 + 9000 * brillo), np.zeros(n)))
    r = p - m
    # Cada vuelta depende solo de la anterior: se calcula de golpe.
    for a in range(m + 1, n + m + 1, m - 1):
        i = np.arange(a, min(a + m - 1, len(x)))
        y = x[i - m] * (1 - r) + x[i - m - 1] * r
        y0 = x[i - m + 0] if r < 0 else x[np.maximum(i - m - 1, 0)] * (1 - r) + x[np.maximum(i - m - 2, 0)] * r
        x[i] = cae * (0.5 * y + 0.5 * y0)
    return x[m + 1 : n + m + 1]


def electrica(f):
    s = 1.7
    t = tiempo(s)
    x = cuerda(f, s, 0.9, 0.998) + 0.8 * cuerda(f * 1.4983, s, 0.8, 0.998) + 0.5 * cuerda(f * 2.001, s, 0.8, 0.998)
    x = agudo(x / np.abs(x).max(), 110)
    # Dos pasos de válvulas y un altavoz de doce pulgadas.
    x = np.tanh(9 * x + 0.25) - np.tanh(0.25)
    x = np.tanh(2.2 * agudo(x, 140))
    x = cuerpo(grave(x, 3600, 3), ((420, 260, 0.5), (2300, 900, 0.7)), 0.6)
    return x * envolvente(t, 0.003, 0.5, 0.9)


def saxofon(f):
    t = tiempo(0.85)
    fase = vibrato(t, f * (1 - 0.035 * np.exp(-t * 38)), 0.007, 5.2, 0.28)
    soplo = 0.75 + 0.25 * np.clip(t / 0.12, 0, 1)
    x = armonicos(fase, f, lambda n, h: (1 / n ** 0.75) * (0.25 + np.exp(-(((h - 620) / 380) ** 2)) + 0.85 * np.exp(-(((h - 1350) / 600) ** 2)) + 0.35 * np.exp(-(((h - 2900) / 900) ** 2))), 9000)
    x = np.tanh(1.5 * x / np.abs(x).max() * soplo)
    aire = agudo(grave(AZAR.normal(0, 1, len(t)), 5500), 1200)
    x = x + aire * (0.02 + 0.12 * np.exp(-t * 32))
    return grave(x, 6000) * envolvente(t, 0.035, 0.16, 0.35)


def violin(f):
    t = tiempo(0.95)
    x = sierra(vibrato(t, f, 0.0085, 6.0, 0.16), f)
    x = cuerpo(x, ((280, 60, 0.7), (470, 90, 0.9), (1100, 350, 0.6), (2700, 800, 0.75)), 0.3)
    arco = agudo(grave(AZAR.normal(0, 1, len(t)), 7000), 1800) * (0.015 + 0.10 * np.exp(-t * 24))
    x = x / np.abs(x).max() + arco
    return grave(x, 7500) * envolvente(t, 0.07, 0.22, 0.15) * (1 + 0.06 * np.sin(2 * np.pi * 6 * t))


def acordeon(f):
    t = tiempo(0.85)
    x = np.zeros_like(t)
    # Tres lengüetas algo desafinadas entre sí, y una octava por debajo.
    for k, q in ((1, 1.0), (1.0065, 0.85), (0.9940, 0.85), (0.5, 0.45)):
        x += q * armonicos(2 * np.pi * f * k * t + 5 * k, f * k, lambda n, h: (1 if n % 2 else 0.55) / n ** 0.9 / (1 + (h / 3800) ** 2), 9000)
    return cuerpo(x, ((900, 500, 0.5), (2000, 700, 0.35)), 0.6) * envolvente(t, 0.03, 0.13, 0.05)


def teclado(f):
    t = tiempo(0.8)
    x = sum(sierra(2 * np.pi * f * k * t + 3 * k, f) for k in (0.993, 1.0, 1.0072)) + 0.6 * np.sign(np.sin(np.pi * f * t))
    # El filtro se abre de golpe y se va cerrando.
    capas = [grave(x, c, 3) for c in (900, 1800, 3600, 7000)]
    a = np.clip(3 * np.exp(-t * 5.5), 0, 2.999)
    i = a.astype(int)
    c = np.stack(capas)
    k = np.arange(len(t))
    x = c[i, k] * (1 - (a - i)) + c[i + 1, k] * (a - i)
    eco = np.zeros_like(x)
    n = int(0.16 * HZ)
    eco[n:] = x[:-n] * 0.25
    return (x + eco) * envolvente(t, 0.004, 0.22, 1.3)


def granos(t, centro, ancho, picos):
    """El ruido de las semillas: picos son (cuándo, cuánto sube, cuánto cae, fuerza)."""
    r = filtro(AZAR.normal(0, 1, len(t)), lambda f: np.exp(-(((f - centro) / ancho) ** 2)) + 0.25 * np.exp(-(((f - centro * 1.7) / ancho) ** 2)))
    e = sum(q * np.where(t < c, np.exp((t - c) * s), np.exp((c - t) * b)) for c, s, b, q in picos)
    return r * e * (0.75 + 0.25 * AZAR.random(len(t)))


def maracas(k):
    t = tiempo(0.22)
    return granos(t, (5200, 6100)[k], 2300, ((0.045, 70, 42, 1), (0.012, 200, 90, 0.25)))


def metal(t, notas, cae, desde=0.0):
    x = np.zeros_like(t)
    for n, f in enumerate(notas):
        x += np.sin(2 * np.pi * f * t + n) * np.exp(-(cae * (0.7 + 0.07 * n)) * np.maximum(t - desde, 0)) * (t >= desde)
    return x


def pandereta(k):
    t = tiempo(0.55)
    sonajas = np.sort(AZAR.uniform(3800, 11500, 26))
    x = 0.12 * metal(t, sonajas, 13) + 0.09 * metal(t, sonajas * 1.013, 17, 0.018) + 0.35 * granos(t, 8200, 2800, ((0.004, 900, 24, 1), (0.03, 300, 30, 0.5)))
    if k == 0:  # Con la palma, en el parche.
        x += 1.1 * np.sin(2 * np.pi * (155 * t + 5 * (1 - np.exp(-t * 40)))) * np.exp(-t * 19) + 0.5 * grave(AZAR.normal(0, 1, len(t)), 900) * np.exp(-t * 60)
    return x * envolvente(t, 0.0015, 0.12)


def triangulo(k):
    t = tiempo((2.4, 0.3)[k])
    notas = np.array((1480, 1487, 3120, 4390, 4402, 5870, 7480, 9050, 10800))
    fuerza = np.array((0.35, 0.3, 0.7, 1, 0.8, 0.8, 0.55, 0.4, 0.25))
    x = sum(q * np.sin(2 * np.pi * f * t + 2 * n) * np.exp(-t * ((1.7 + 0.35 * n) if k == 0 else 26 + 4 * n)) for n, (f, q) in enumerate(zip(notas, fuerza)))
    return (x + 0.8 * agudo(AZAR.normal(0, 1, len(t)), 5000) * np.exp(-t * 420)) * envolvente(t, 0.0008, 0.3 if k == 0 else 0.05)


FA = 440 * 2 ** (-3 / 12)  # Fa sostenido, el del centro de los bloques de notas.
#: nombre: (cómo se calcula, la nota de en medio, su volumen)
NOTAS = {"electrica": (electrica, FA / 2, 0.20), "saxofon": (saxofon, FA, 0.20), "violin": (violin, FA * 2, 0.19), "acordeon": (acordeon, FA, 0.20), "keytar": (teclado, FA, 0.20)}
GOLPES = {"maracas": (maracas, 0.16), "pandereta": (pandereta, 0.15), "triangulo": (triangulo, 0.13)}


#: La trompeta se toca nota a nota (juego/Timbre): de cada zona, dos ataques, la ligada y la sala al soltar. Las de verdad están cifradas en mod/sonidos; estas son las de reserva.
TROMPETA = (1, 5, 8, 10, 13, 17, 22, 25)


def trompeta(f, dura, ataque=0.03, cae=0.2):
    t = tiempo(dura)
    fase = 2 * np.pi * f * t + 0.05 * np.sin(2 * np.pi * 5.2 * t) * np.clip(t - 0.3, 0, 0.5)
    x = sum(np.sin(k * fase) * np.exp(-((k * f - 1100) / 1500) ** 2) for k in range(1, 14))
    return x * envolvente(t, ataque, cae)


def tomas_trompeta():
    def nota(n):
        return FA * 2 ** ((n - 12) / 12)
    for z in TROMPETA:
        for letra, dura, ataque, cae, v in (("a", 3.2, 0.02, 0.3, 0.2), ("b", 3.2, 0.035, 0.3, 0.2), ("l", 3.0, 0.05, 0.3, 0.2), ("c", 0.4, 0.01, 0.38, 0.07)):
            yield f"trompeta_{z}{letra}", ajusta(trompeta(nota(z), dura, ataque, cae), v)
    for k, notas in enumerate(((7, 12, 16, 19), (12, 15, 14, 12), (9, 12, 9, 12))):
        yield f"trompeta_frase_{k}", ajusta(np.concatenate([trompeta(nota(n), 1.6 if i == 3 else 0.2, 0.015, 0.06) for i, n in enumerate(notas)]), 0.2)


def tomas():
    yield from tomas_trompeta()
    for n, (hacer, f, v) in NOTAS.items():
        for k, s in enumerate((-6, 6)):
            yield f"{n}_{k}", ajusta(hacer(f * 2 ** (s / 12)), v)
    for n, (hacer, v) in GOLPES.items():
        for k in (0, 1):
            yield f"{n}_{k}", ajusta(hacer(k), v)


def ajusta(x, v):
    x = x - x.mean()
    x[-64:] *= np.linspace(1, 0, 64)
    # Todos igual de fuertes al oído, sin pasar del máximo.
    fuerza = np.sqrt((x[: int(HZ * 0.4)] ** 2).mean())
    return (x * min(0.95 / np.abs(x).max(), v / fuerza)).astype(np.float32)


def ogg(x, donde):
    donde.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "4", str(donde)], input=x.tobytes(), check=True)


def oir(donde):
    """Una escala de cada uno, cambiando la velocidad como hace el juego."""
    todo, hechas = [], dict(tomas())
    for n in NOTAS:
        for s in (0, 2, 4, 5, 7, 9, 11, 12, 16, 19, 24):
            x, r = hechas[f"{n}_{int(s >= 12)}"], 2 ** ((s - (18 if s >= 12 else 6)) / 12)
            y = np.interp(np.arange(0, len(x) - 1, r), np.arange(len(x)), x)
            todo.append(np.pad(y, (0, max(0, HZ // 3 - len(y))))[: HZ // 3])
    for n in GOLPES:
        for k in (0, 1, 1, 0):
            todo.append(np.pad(hechas[f"{n}_{k}"], (0, HZ))[: HZ // 3])
    with wave.open(donde, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(HZ)
        w.writeframes((np.concatenate(todo) * 32000).astype("<i2").tobytes())


def main():
    if "--oir" in sys.argv:
        oir(sys.argv[-1])
        return
    java, bedrock, pesa = {}, {}, 0
    for n, x in tomas():
        f = JAVA / f"sounds/instrumento/{n}.ogg"
        ogg(x, f)
        (BEDROCK / "instrumento").mkdir(parents=True, exist_ok=True)
        (BEDROCK / f"instrumento/{n}.ogg").write_bytes(f.read_bytes())
        sonido = f"calvoscraft:instrumento/{n}"
        # Las notas de la trompeta se cargan al entrar: si no, la primera llegaría tarde.
        java[f"instrumento.{n}"] = {"sounds": [{"name": sonido, "preload": True} if n.startswith("trompeta") else sonido]}
        bedrock[f"calvoscraft:instrumento.{n}"] = {"category": "record", "sounds": [f"sounds/instrumento/{n}"]}
        pesa += f.stat().st_size
        print(f"{n:14} {len(x) / HZ:5.2f} s  {f.stat().st_size / 1024:6.1f} KB")
    (JAVA / "sounds.json").write_text(json.dumps(java, indent="\t") + "\n")
    (BEDROCK / "sound_definitions.json").write_text(json.dumps({"format_version": "1.20.20", "sound_definitions": bedrock}, indent="\t") + "\n")
    print(f"en total, {pesa / 1024:.0f} KB")


if __name__ == "__main__":
    main()
