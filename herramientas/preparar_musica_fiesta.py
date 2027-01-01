#!/usr/bin/env python3
"""Prepara un tema para la sala de fiestas (MusicaFiesta.java): lo deja a las pulsaciones justas, empezando en un golpe de bombo, y con el volumen de los demás sonidos.

  python3 herramientas/preparar_musica_fiesta.py original.mp3 tema_0.ogg [pulsaciones, 120 si no se dice] [franjas]

Con «franjas», en vez de tema_0.ogg salen tema_0_graves.ogg, tema_0_medios.ogg y tema_0_agudos.ogg, que sumados son el tema. Es lo que necesita La Pista: desde la entrada solo llegan los graves, como a través de una pared, y los demás se abren al bajar (MusicaFiesta.java).

A 120 pulsaciones, cada una dura diez tics: lo mismo que cada paso de quienes bailan (Comercios.java), y los temas se encadenan sin perder el ritmo.
Los de las plantas tranquilas van a 100 y a 80: en lo que dura un tema también caben compases enteros.
Los audios no van en este repositorio, que es público: su licencia no lo permite. Hacen falta ffmpeg y numpy.
"""
import re
import subprocess
import sys

import numpy as np

HZ = 44100
#: Lo que dura un tema hasta que entra el siguiente, en segundos (DURA, en MusicaFiesta.java), y lo que se deja sonar por debajo del siguiente.
DURA, COLA = 96, 1.5
#: Volumen medio (LUFS) y pico máximo (dB), iguales a los de los instrumentos y el casino.
VOLUMEN, PICO = -14, -1
#: Los de La Pista, más fuertes que los demás sonidos: solo se oyen así abajo.
PISTA = -11
#: Dónde se parte cada tema, en hercios, y lo que tarda en pasar de una franja a la siguiente, en octavas.
CORTES, PASO = (360, 2400), 0.5
FRANJAS = ("graves", "medios", "agudos")


def lee(archivo):
    bruto = subprocess.run(["ffmpeg", "-v", "error", "-i", archivo, "-f", "f32le", "-ac", "1", "-ar", str(HZ), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(bruto, np.float32).astype(float)


def bombos(x):
    """Cuándo empieza cada golpe grave, en segundos."""
    f = np.fft.rfftfreq(len(x), 1 / HZ)
    grave = np.fft.irfft(np.fft.rfft(x) * ((f > 35) & (f < 110)), len(x))
    paso = HZ // 500
    e = np.sqrt(np.convolve(grave ** 2, np.ones(paso * 5) / paso / 5, "same")[::paso])
    sube = np.maximum(e[5:] - e[:-5], 0)
    altos = [i for i in range(60, len(sube) - 60) if sube[i] == sube[i - 60:i + 61].max() and sube[i] > 0.35 * np.percentile(sube, 99)]
    return np.array(altos) * paso / HZ


def compas(golpes, justo):
    """Periodo de la pulsación, cerca del justo, y momento de la primera: la recta que mejor pasa por los golpes, sin los que caen fuera."""
    mejor = (0, justo, 0)
    for p in justo * np.arange(0.98, 1.0202, 0.0001):
        z = np.exp(2j * np.pi * golpes / p).mean()
        mejor = max(mejor, (abs(z), p, np.angle(z) / 2 / np.pi * p))
    _, p, t0 = mejor
    for _ in range(5):
        n = np.round((golpes - t0) / p)
        cerca = abs(golpes - t0 - n * p) < 0.04
        p, t0 = np.polyfit(n[cerca], golpes[cerca], 1)
    return p, t0 % p if t0 % p < p * 0.9 else t0 % p - p, cerca.mean(), np.std((golpes - t0 - n * p)[cerca])


def sonoridad(orden, x):
    r = subprocess.run(["ffmpeg", "-hide_banner", "-f", "f64le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-af", orden + "ebur128=peak=true", "-f", "null", "-"], input=x.tobytes(), capture_output=True, check=True).stderr.decode()
    fin = r[r.rindex("Summary:"):]
    return float(re.search(r"I:\s+(-?[\d.]+)", fin)[1]), float(re.search(r"Peak:\s+(-?[\d.]+)", fin)[1])


def partir(x):
    """Las tres franjas. En cada corte, lo que pierde una lo gana la otra, sin mover nada en el tiempo: la suma es el original."""
    f = np.maximum(np.fft.rfftfreq(len(x), 1 / HZ), 1e-3)
    bajo = [0.5 - 0.5 * np.sin(np.pi * np.clip(np.log2(f / c) / PASO, -0.5, 0.5)) for c in CORTES]
    q = np.fft.rfft(x)
    return [np.fft.irfft(q * m, len(x)) for m in (bajo[0], bajo[1] - bajo[0], 1 - bajo[1])]


def escribe(x, salida, calidad=4, filtro="anull"):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f64le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-af", filtro, "-ar", str(HZ), "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", str(calidad), salida], input=x.tobytes(), check=True)


def main(original, salida, pulsaciones=120, como=""):
    x, justo = lee(original), 60 / float(pulsaciones)
    p, t0, buenos, error = compas(bombos(x), justo)
    print(f"{60 / p:.3f} pulsaciones por minuto; la primera, a los {t0:.3f} s; {buenos:.0%} de los golpes en su sitio, con {error * 1000:.0f} ms de error")
    if buenos < 0.5:  # sin bombo marcado, como en los temas tranquilos: la velocidad se deja como está
        p, t0 = justo, 0
        print("Sin bombo claro: se deja a su velocidad, desde el principio")
    # Cambia la velocidad como una cinta: menos de un 1 % no se nota en el tono y no deja huella.
    t = (np.arange(int((DURA + COLA) * HZ)) / HZ) * p / justo + max(t0 - 0.004, 0)
    y = np.interp(t, np.arange(len(x)) / HZ, x, right=0)
    y[-int(COLA * HZ):] *= np.cos(np.linspace(0, np.pi / 2, int(COLA * HZ))) ** 2
    y[:64] *= np.linspace(0, 1, 64)
    limite = f"alimiter=limit={10 ** ((PICO - 1.4) / 20):.4f}:attack=3:release=60:level=disabled:latency=1,"
    volumen = PISTA if como == "franjas" else VOLUMEN
    sube = volumen - sonoridad("", y)[0]
    for _ in range(3):
        sube += volumen - sonoridad(f"volume={sube:.3f}dB,{limite}", y)[0]
    filtro = f"volume={sube:.3f}dB,{limite[:-1]}"
    if como == "franjas":
        bruto = subprocess.run(["ffmpeg", "-v", "error", "-f", "f64le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-af", filtro, "-f", "f64le", "-"], input=y.tobytes(), capture_output=True, check=True).stdout
        suma = 0
        for nombre, x in zip(FRANJAS, partir(np.frombuffer(bruto, float))):
            f = salida.replace(".ogg", f"_{nombre}.ogg")
            escribe(x, f)
            suma = suma + lee(f)
            print(f"{f}: volumen y pico {sonoridad('', lee(f))}")
        print("Las tres juntas:", sonoridad("", suma))
        return
    escribe(y, salida, filtro=filtro)
    z = lee(salida)
    print(f"{salida}: {len(z) / HZ:.2f} s, volumen y pico {sonoridad('', z)}")


if __name__ == "__main__":
    main(*sys.argv[1:])
