#!/usr/bin/env python3
"""El ambiente de la sala del Casino y la fanfarria de los premios grandes (SonidoCasino.java), calculados desde cero: sin muestras ni grabaciones de nadie.

  python3 herramientas/generar_sonidos_casino.py               escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos_casino.py --oir carpeta  las piezas seguidas y las dos fanfarrias, en .wav

Repetirlo siempre después de generar_sonidos.py. En las listas solo toca lo que empieza por «sala.».
El ambiente: un trío tranquilo de vibráfono, contrabajo y escobillas, con el murmullo de la gente, copas, fichas y alguna máquina a lo lejos. Cada pieza se funde con la siguiente.
"""
import json
import subprocess
import sys
import wave

import numpy as np

import generar_sonidos_suerte as base
from generar_sonidos_suerte import BEDROCK, HZ, JAVA, Pista, apaga, campana, filtra, golpe, hz, plato, ruido, t, tilin, timbal, trompa

#: Lo que tarda en entrar la siguiente, y lo que se pisan: DURA, en SonidoCasino.java, son estos segundos por veinte.
DURA, PISAN = 24, 2.5
LEJOS = {"gran_premio": 20, "premio_mayor": 40}
AZAR = np.random.default_rng(23)
#: Ocho compases de cuatro tiempos en DURA segundos.
TIEMPO = DURA / 32


def vibrafono(n, s, fuerza=1.0):
    q = t(s + 0.9)
    x = base.suma(q, hz(n), [(1, 1, 0.9), (4, 0.16, 0.22), (10, 0.05, 0.05)]) * (1 + 0.22 * np.sin(2 * np.pi * 5.2 * q))
    return fuerza * apaga(x * np.minimum(q / 0.004, 1), 0.3)


def contrabajo(n, s):
    q = t(s + 0.12)
    f = hz(n) * (1 + 0.012 * np.exp(-q / 0.03))
    fase = 2 * np.pi * np.cumsum(f) / HZ
    x = sum(k * np.sin(v * fase) * np.exp(-q / c) for v, k, c in ((1, 1, 0.5), (2, 0.5, 0.25), (3, 0.22, 0.12), (4, 0.1, 0.06)))
    return apaga(x * np.minimum(q / 0.006, 1), 0.1)


def escobilla(s=0.16):
    q = t(s)
    return ruido(s, 2200, 7500) * np.sin(np.pi * np.minimum(q / s, 1)) ** 1.6


def murmullo(s):
    """Voces que no se entienden: muchas sílabas graves y sueltas, cada una con su altura y su vocal."""
    p = Pista(s)
    for _ in range(int(s * 26)):
        d = AZAR.uniform(0.09, 0.26)
        q = t(d)
        f = AZAR.choice((AZAR.uniform(95, 150), AZAR.uniform(170, 240))) * (1 + AZAR.uniform(-0.12, 0.12) * q / d)
        fase = 2 * np.pi * np.cumsum(f) / HZ
        vocal, otra = AZAR.choice(((700, 1150), (450, 1900), (320, 2200), (480, 900), (340, 780)))
        x = sum(np.sin(k * fase + k) * (np.exp(-(((k * f.mean() - vocal) / 160) ** 2)) + 0.4 * np.exp(-(((k * f.mean() - otra) / 220) ** 2)) + 0.05) for k in range(1, 14))
        p.pon(AZAR.uniform(0, s - d), x * np.sin(np.pi * q / d) ** 0.8, AZAR.uniform(0.15, 0.6))
    return filtra(p.sala(0.9, 0.5).x, 150, 1500)


#: Los acordes de cada pieza, uno por compás: la fundamental del bajo y las notas del vibráfono.
PIEZAS = [
    [(38, (65, 69, 72, 76)), (43, (65, 69, 71, 76)), (36, (64, 67, 71, 74)), (45, (61, 67, 70, 76)), (38, (65, 69, 72, 76)), (43, (65, 69, 71, 74)), (40, (62, 67, 71, 74)), (45, (61, 67, 70, 74))],
    [(41, (64, 67, 69, 72)), (46, (62, 68, 72, 74)), (45, (60, 64, 67, 71)), (38, (60, 66, 69, 72)), (43, (62, 65, 70, 74)), (36, (64, 70, 74, 76)), (41, (64, 67, 69, 72)), (36, (62, 64, 70, 74))],
    [(43, (62, 65, 70, 74)), (36, (62, 64, 70, 74)), (41, (60, 64, 67, 69)), (38, (60, 63, 66, 72)), (43, (62, 65, 70, 74)), (36, (61, 64, 70, 74)), (45, (60, 64, 67, 72)), (38, (60, 66, 69, 72))],
]


def pieza(acordes):
    s = DURA + PISAN
    musica = Pista(s)
    for c, (raiz, notas) in enumerate(acordes):
        ini = c * 4 * TIEMPO
        siguiente = acordes[(c + 1) % 8][0]
        # El bajo anda: fundamental, dos notas del acorde y una de paso hacia el compás siguiente.
        paso = [raiz, raiz + 7, raiz + (12 if c % 2 else 4 if (notas[0] - raiz) % 12 == 4 else 3), siguiente + (1 if siguiente < raiz else -1)]
        for i, n in enumerate(paso):
            musica.pon(ini + i * TIEMPO, contrabajo(n, TIEMPO * 0.85), 0.5)
        # El vibráfono: el acorde a contratiempo y unas pocas notas sueltas encima.
        for cuando, cuanto in ((0, 0.26), (2.66, 0.17)) if c % 2 == 0 else ((0.66, 0.22),):
            for k, n in enumerate(notas):
                musica.pon(ini + cuando * TIEMPO + k * 0.012, vibrafono(n, 1.1), cuanto)
        for cuando in ((1.66, 3, 3.66) if c % 4 == 1 else (1, 1.66, 2) if c % 4 == 2 else (2.66,) if c % 4 == 3 else ()):
            musica.pon(ini + cuando * TIEMPO, vibrafono(int(AZAR.choice(notas)) + 12, 0.7), 0.24)
        # Las escobillas, con su balanceo.
        for i in range(4):
            musica.pon(ini + i * TIEMPO, escobilla(0.22), 0.1 if i % 2 == 0 else 0.17)
            if i % 2:
                musica.pon(ini + (i + 0.66) * TIEMPO, escobilla(0.1), 0.09)
    musica.sala(0.3, 0.7)
    sala = Pista(s)
    m = murmullo(s)
    sala.pon(0, m / np.abs(m).max(), 0.5)
    for _ in range(7):  # copas y fichas
        a = AZAR.uniform(0.5, s - 1)
        if AZAR.random() < 0.5:
            sala.pon(a, tilin(AZAR.uniform(3100, 4300), 0.4), 0.05).pon(a + 0.05, tilin(AZAR.uniform(3300, 4600), 0.3), 0.03)
        else:
            for i in range(int(AZAR.integers(3, 7))):
                sala.pon(a + i * AZAR.uniform(0.05, 0.08), golpe(0.05, 900) + 0.5 * tilin(5200, 0.05, 0.6), 0.05)
    for _ in range(2):  # una máquina que da premio, lejos
        a, n = AZAR.uniform(1, s - 3), int(AZAR.choice((72, 76, 79)))
        for i, g in enumerate((0, 4, 7, 12, 7, 12)):
            sala.pon(a + i * 0.11, filtra(campana(n + g, 0.2), 0, 1800), 0.05)
    x = musica.x / np.abs(musica.x).max() + 0.42 * sala.sala(0.5, 0.9).x
    # Entra y sale poco a poco: mientras una se apaga, la otra ya está sonando.
    borde = int(HZ * PISAN)
    x[:borde] *= np.sin(np.linspace(0, np.pi / 2, borde))
    x[-borde:] *= np.cos(np.linspace(0, np.pi / 2, borde))
    x = filtra(x, 50, 9000)
    return 0.8 * np.tanh(1.2 * x / np.abs(x).max()) / np.tanh(1.2)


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
    return {**{f"ambiente_{i}": pieza(a) for i, a in enumerate(PIEZAS)}, "gran_premio": fanfarria(False), "premio_mayor": fanfarria(True)}


def onda(x):
    return (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("sala.")]:
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = todos()
    if "--oir" in sys.argv:
        carpeta = sys.argv[sys.argv.index("--oir") + 1]
        p = Pista(DURA * 3 + PISAN)
        for i in range(3):
            p.pon(i * DURA, hechos[f"ambiente_{i}"])
        for nombre, x in (("ambiente", p.x), ("gran_premio", hechos["gran_premio"]), ("premio_mayor", hechos["premio_mayor"])):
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
        # El ambiente suena bajo y de fondo: con la mitad de muestras basta y ocupa mucho menos.
        final = ["-ar", "24000", "-q:a", "0"] if nombre.startswith("ambiente") else ["-q:a", "2"]
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", *final, "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda(x), capture_output=True, check=True).stdout
        for destino in destinos:
            (destino / f"{nombre}.ogg").write_bytes(ogg)
    java = {f"sala.{q}": {"sounds": [{"name": f"calvoscraft:sala/{q}", "attenuation_distance": LEJOS.get(q, 100), **({"stream": True} if q not in LEJOS else {})}]} for q in hechos}
    lista(JAVA / "sounds.json", None, java)
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:sala.{q}": {"category": "block" if q in LEJOS else "ambient", "min_distance": 6 if q in LEJOS else 90, "max_distance": LEJOS.get(q, 100), "sounds": [{"name": f"sounds/sala/{q}", **({"stream": True} if q not in LEJOS else {})}]} for q in hechos})
    print({f.name: f.stat().st_size // 1024 for f in sorted(destinos[0].iterdir())}, "KB")
