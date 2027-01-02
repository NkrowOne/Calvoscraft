#!/usr/bin/env python3
"""Las grabaciones de los instrumentos que se tocan nota a nota (juego/Timbre), para quien juega sin el modpack y para Bedrock.

  python3 herramientas/grabar_instrumentos.py             todos; escribe los .ogg y sus listas (hacen falta Java 25 y ffmpeg)
  python3 herramientas/grabar_instrumentos.py trompeta    solo ese

Con el modpack no se usan: el sonido se calcula al momento (mod/src/main/java/gg/calvos/craft/musica). Salen de ese mismo motor, menos las del piano, que son las notas de calvoscraft/timbres.
En las listas solo toca lo que empieza por «instrumento.» y el nombre del que se graba.
"""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np

import generar_sonidos_suerte as g

AQUI = Path(__file__).resolve().parent
MOD = g.RAIZ / "mod/src/main"
TIMBRES = MOD / "resources/calvoscraft/timbres"
#: Lo fuerte que suena una nota seguida, como la mide el oído (LUFS): parecido a un disco en un tocadiscos.
FIRME = -18
#: Los que tocan varias notas a la vez: lo fuerte que empieza cada una. Más fuertes, entre todas se pasan y se rompen.
JUNTAS = {"piano": -19, "keytar": -22}
#: Las zonas de juego/Timbre.
SOPLO = {"trompeta": range(56, 78, 3), "saxofon": range(41, 66, 4), "violin": range(57, 82, 4), "gaita": (71, 72, 74, 76, 77, 79, 81, 83, 84), "bocina": range(58, 75, 4), "acordeon": range(55, 88, 4)}
#: Los botones de la mano izquierda del acordeón que usan sus bailes (musica/Bajos), y lo fuerte que suenan.
BOTONES = {"acordeon": ((0, 5, 14, 16, 19, 21, 38, 40, 43, 45, 24, 26, 28, 29, 31, 33, 35), -18)}
#: Con una toma por nota. Del teclado, solo el piano eléctrico.
CUERDAS = {"guitarra": range(41, 78, 4), "electrica": range(41, 78, 4), "keytar": range(38, 83, 4)}
#: Los de musica/Percusion: 0, abajo; 1, arriba; 2, los dos; 3, redoble. Y lo fuerte que suenan.
GOLPES = {"tambor": ((0, 1, 2, 3), -21), "maracas": ((0, 1), -23), "pandereta": ((0, 1, 2, 3), -20), "triangulo": ((0, 1), -19), "castanuelas": ((0, 1, 3), -18), "cencerro": ((0, 1), -19), "silbato": ((0,), -16)}
TECLAS = {"piano": (range(38, 79, 4), 3.6)}
#: Hasta cuántos bloques se oye en Bedrock: lo mismo que la música de las canciones (trocear_temas.py).
ALCANCE = 30.
#: Por cuánto se sube la percusión al comprimirla: unos 5 dB.
MAS = 1.8


def java(cual, *a):
    casa = os.environ.get("JAVA_HOME")
    entorno = {k: v for k, v in os.environ.items() if not k.endswith("JAVA_OPTIONS") and k != "JAVA_TOOL_OPTIONS"}
    subprocess.run([str(Path(casa, "bin", cual)) if casa else cual, *map(str, a)], check=True, env=entorno)


def nivel(x, lufs):
    """A esa fuerza, medida como la oye una persona, sin pasar de -1 dB."""
    s = subprocess.run(["ffmpeg", "-hide_banner", "-f", "f32le", "-ar", str(g.HZ), "-ac", "1", "-i", "-", "-af", "ebur128", "-f", "null", "-"], input=x.astype("<f4").tobytes(), capture_output=True).stderr.decode()
    mide = float(s.split("Integrated loudness:")[1].split("I:")[1].split("LUFS")[0])
    return x * min(10 ** ((lufs - mide) / 20), 0.89 / np.abs(x).max())


def al_empezar(x, lufs, dura=0.45):
    """Esa fuerza, solo para el principio. El oído mide tramos de 0,4 segundos: se repite para medirlo."""
    return x * np.abs(nivel(np.tile(x[: int(g.HZ * dura)], 5), lufs)).max() / np.abs(x).max()


def ogg(x, donde):
    # Con menos calidad que los demás sonidos: pesan la mitad y en una nota sola no se nota.
    donde.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(g.HZ), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "2", str(donde)], input=x.astype("<f4").tobytes(), check=True)


def soplo(clave, zonas, tmp):
    botones, lufs = BOTONES.get(clave, ((), 0))
    java("java", "-cp", os.pathsep.join((tmp, str(MOD / "resources"))), "Grabar", clave, tmp, *zonas, *botones)
    for n in botones:
        yield f"{clave}_{n}a", al_empezar(np.fromfile(Path(tmp, f"{n}_a.f32"), "<f4"), lufs, 0.3)
    for z in zonas:
        # En un acordeón, cada nota empieza igual aunque no se haya soltado la anterior. En una gaita suena igual venga de la que venga: le basta con una.
        ligadas = {"acordeon": "", "gaita": "l"}.get(clave, "lm")
        tomas = {l: np.fromfile(Path(tmp, f"{z}_{l}.f32"), "<f4") for l in "abc" + ligadas}
        firme = nivel(tomas["a"], FIRME)
        # Al soltar suena tan fuerte como lo que se corta.
        k = np.abs(firme).max() / np.abs(tomas["a"]).max()
        yield f"{clave}_{z}a", firme
        yield f"{clave}_{z}b", nivel(tomas["b"], FIRME)
        for l in ligadas:
            yield f"{clave}_{z}{l}", nivel(tomas[l], FIRME)
        yield f"{clave}_{z}c", tomas["c"] * k


def cuerdas(clave, zonas, tmp):
    java("java", "-cp", os.pathsep.join((tmp, str(MOD / "resources"))), "Grabar", clave, tmp, *zonas)
    for z in zonas:
        x = np.fromfile(Path(tmp, f"{z}_a.f32"), "<f4")
        yield f"{clave}_{z}a", al_empezar(x, JUNTAS[clave]) if clave in JUNTAS else nivel(x, FIRME)


def redondea(x, desde=0.5, hasta=0.84):
    """Sin pasar del máximo: lo que sobresale se dobla poco a poco, sin esquinas."""
    a = np.abs(x)
    return np.where(a < desde, x, np.sign(x) * (desde + (hasta - desde) * np.tanh((a - desde) / (hasta - desde))))


def golpes(clave, cuales, lufs, tmp):
    java("java", "-cp", os.pathsep.join((tmp, str(MOD / "resources"))), "Grabar", clave, tmp, *cuales)
    # Todos los de uno, con la misma ganancia: unos suenan más que otros. El oído mide tramos de 0,4 segundos.
    x = {(n, l): np.fromfile(Path(tmp, f"{n}_{l}.f32"), "<f4") for n in cuales for l in "ab"}
    k = min(np.abs(nivel(np.tile(y[: int(g.HZ * 0.45)], 4), lufs)).max() / np.abs(y).max() for y in (x[cuales[0], "a"],))
    # Un golpe es casi todo pico: se sube de más y se redondea lo que se pasa, para que se oiga bien en la calle.
    k = MAS * min(k, 0.89 / max(np.abs(y).max() for y in x.values()))
    for (n, l), y in x.items():
        # Sin la cola que ya no se oye.
        hasta = np.flatnonzero(np.abs(y) > np.abs(y).max() * 0.002)[-1] + 1
        yield f"{clave}_{n}{l}", redondea(y[:hasta] * k)


def crudas(clave, tmp):
    """Las grabaciones que usa el motor, abiertas."""
    for f in (TIMBRES / clave).glob("*.ogg"):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(f), "-f", "s16le", "-ar", str(g.HZ), "-ac", "1", str(Path(tmp, f"{clave}-{f.stem}.s16"))], check=True)


def teclas(clave, zonas, dura):
    hay = sorted(int(f.stem[:-1]) for f in (TIMBRES / clave).glob("*s.ogg"))
    for z in zonas:
        de = min(hay, key=lambda n: abs(n - z))
        r = round(g.HZ * 2 ** ((z - de) / 12))
        crudo = subprocess.run(["ffmpeg", "-v", "error", "-i", str(TIMBRES / clave / f"{de}s.ogg"), "-af", f"asetrate={r},aresample={g.HZ}", "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True).stdout
        x = np.frombuffer(crudo, "<f4")[: int(g.HZ * dura)].copy()
        cola = int(g.HZ * dura * 0.4)
        x[-cola:] *= np.cos(np.linspace(0, np.pi / 2, cola)) ** 2
        yield f"{clave}_{z}a", al_empezar(x, JUNTAS[clave])


def main():
    pedidos = sys.argv[1:] or [*SOPLO, *CUERDAS, *GOLPES, *TECLAS]
    fj, fb = g.JAVA / "sounds.json", g.BEDROCK / "sound_definitions.json"
    j, b, pesa = json.loads(fj.read_text()), json.loads(fb.read_text()), 0
    # Cada uno se queda en su sitio de la lista, y los nuevos van al final.
    puesto = {k: i for l in (j, b["sound_definitions"]) for i, k in enumerate(l)}
    with tempfile.TemporaryDirectory() as tmp:
        if any(c not in TECLAS for c in pedidos):
            java("javac", "-sourcepath", tmp, "-d", tmp, *(MOD / "java/gg/calvos/craft/musica").glob("*.java"), AQUI / "instrumentos/Grabar.java")
        for clave in pedidos:
            for l, hace in ((j, "instrumento."), (b["sound_definitions"], "calvoscraft:instrumento.")):
                for k in [k for k in l if k.startswith(f"{hace}{clave}_")]:
                    del l[k]
            for d in (g.JAVA / "sounds/instrumento", g.BEDROCK / "instrumento"):
                for f in d.glob(f"{clave}_*.ogg"):
                    f.unlink()
            if clave not in TECLAS:
                crudas(clave, tmp)
            for n, x in soplo(clave, SOPLO[clave], tmp) if clave in SOPLO else cuerdas(clave, CUERDAS[clave], tmp) if clave in CUERDAS else golpes(clave, *GOLPES[clave], tmp) if clave in GOLPES else teclas(clave, *TECLAS[clave]):
                f = g.JAVA / f"sounds/instrumento/{n}.ogg"
                ogg(x, f)
                (g.BEDROCK / f"instrumento/{n}.ogg").write_bytes(f.read_bytes())
                # Se cargan al entrar: si no, la primera llegaría tarde.
                j[f"instrumento.{n}"] = {"sounds": [{"name": f"calvoscraft:instrumento/{n}", "preload": True}]}
                b["sound_definitions"][f"calvoscraft:instrumento.{n}"] = {"category": "record", "max_distance": ALCANCE, "sounds": [f"sounds/instrumento/{n}"]}
                pesa += f.stat().st_size
                print(f"{n:16} {len(x) / g.HZ:5.2f} s  {f.stat().st_size / 1024:6.1f} KB")
    j, b["sound_definitions"] = (dict(sorted(l.items(), key=lambda e: puesto.get(e[0], len(puesto)))) for l in (j, b["sound_definitions"]))
    fj.write_text(json.dumps(j, indent="\t") + "\n")
    fb.write_text(json.dumps(b, indent="\t") + "\n")
    print(f"en total, {pesa / 1024:.0f} KB")


if __name__ == "__main__":
    main()
