#!/usr/bin/env python3
"""Las grabaciones de los instrumentos que se tocan nota a nota (juego/Timbre), para quien juega sin el modpack y para Bedrock.

  python3 herramientas/grabar_instrumentos.py             todos; escribe los .ogg y sus listas (hacen falta Java 25 y ffmpeg)
  python3 herramientas/grabar_instrumentos.py trompeta    solo ese

Con el modpack no se usan: el sonido se calcula al momento (mod/src/main/java/gg/calvos/craft/musica). Los de soplo salen de ese mismo motor y las teclas, de las notas de calvoscraft/timbres.
"""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np

import generar_sonidos as g

AQUI = Path(__file__).resolve().parent
MOD = g.RAIZ / "mod/src/main"
TIMBRES = MOD / "resources/calvoscraft/timbres"
#: Las zonas de juego/Timbre.
SOPLO = {"trompeta": range(56, 78, 3), "saxofon": range(52, 77, 4), "violin": range(57, 82, 4), "gaita": (71, 72, 74, 76, 77, 79, 81, 83, 84)}
TECLAS = {"piano": (range(38, 79, 4), 3.6)}


def java(cual, *a):
    casa = os.environ.get("JAVA_HOME")
    entorno = {k: v for k, v in os.environ.items() if not k.endswith("JAVA_OPTIONS") and k != "JAVA_TOOL_OPTIONS"}
    subprocess.run([str(Path(casa, "bin", cual)) if casa else cual, *map(str, a)], check=True, env=entorno)


def nivel(x, lufs):
    """A esa fuerza, medida como la oye una persona, sin pasar de -1 dB."""
    s = subprocess.run(["ffmpeg", "-hide_banner", "-f", "f32le", "-ar", str(g.HZ), "-ac", "1", "-i", "-", "-af", "ebur128", "-f", "null", "-"], input=x.astype("<f4").tobytes(), capture_output=True).stderr.decode()
    mide = float(s.split("Integrated loudness:")[1].split("I:")[1].split("LUFS")[0])
    return x * min(10 ** ((lufs - mide) / 20), 0.89 / np.abs(x).max())


def ogg(x, donde):
    # Como las de generar_sonidos.py, con menos calidad: pesan la mitad y en una nota sola no se nota.
    donde.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(g.HZ), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "2", str(donde)], input=x.astype("<f4").tobytes(), check=True)


def soplo(clave, zonas, tmp):
    java("java", "-cp", os.pathsep.join((tmp, str(MOD / "resources"))), "Grabar", clave, tmp, *zonas)
    for z in zonas:
        tomas = {l: np.fromfile(Path(tmp, f"{z}_{l}.f32"), "<f4") for l in "ablc"}
        firme = nivel(tomas["a"], -15)
        # Al soltar suena tan fuerte como lo que se corta.
        k = np.abs(firme).max() / np.abs(tomas["a"]).max()
        yield f"{clave}_{z}a", firme
        yield f"{clave}_{z}b", nivel(tomas["b"], -15)
        yield f"{clave}_{z}l", nivel(tomas["l"], -15)
        yield f"{clave}_{z}c", tomas["c"] * k


def teclas(clave, zonas, dura):
    hay = sorted(int(f.stem[:-1]) for f in (TIMBRES / clave).glob("*s.ogg"))
    for z in zonas:
        de = min(hay, key=lambda n: abs(n - z))
        r = round(g.HZ * 2 ** ((z - de) / 12))
        crudo = subprocess.run(["ffmpeg", "-v", "error", "-i", str(TIMBRES / clave / f"{de}s.ogg"), "-af", f"asetrate={r},aresample={g.HZ}", "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True).stdout
        x = np.frombuffer(crudo, "<f4")[: int(g.HZ * dura)].copy()
        cola = int(g.HZ * dura * 0.4)
        x[-cola:] *= np.cos(np.linspace(0, np.pi / 2, cola)) ** 2
        yield f"{clave}_{z}a", nivel(x, -16)


def main():
    pedidos = sys.argv[1:] or [*SOPLO, *TECLAS]
    fj, fb = g.JAVA / "sounds.json", g.BEDROCK / "sound_definitions.json"
    j, b, pesa = json.loads(fj.read_text()), json.loads(fb.read_text()), 0
    with tempfile.TemporaryDirectory() as tmp:
        if any(c in SOPLO for c in pedidos):
            java("javac", "-sourcepath", tmp, "-d", tmp, *(MOD / "java/gg/calvos/craft/musica").glob("*.java"), AQUI / "instrumentos/Grabar.java")
        for clave in pedidos:
            for l, hace in ((j, "instrumento."), (b["sound_definitions"], "calvoscraft:instrumento.")):
                for k in [k for k in l if k.startswith(f"{hace}{clave}_")]:
                    del l[k]
            for d in (g.JAVA / "sounds/instrumento", g.BEDROCK / "instrumento"):
                for f in d.glob(f"{clave}_*.ogg"):
                    f.unlink()
            for n, x in soplo(clave, SOPLO[clave], tmp) if clave in SOPLO else teclas(clave, *TECLAS[clave]):
                f = g.JAVA / f"sounds/instrumento/{n}.ogg"
                ogg(x, f)
                (g.BEDROCK / f"instrumento/{n}.ogg").write_bytes(f.read_bytes())
                # Se cargan al entrar: si no, la primera llegaría tarde.
                j[f"instrumento.{n}"] = {"sounds": [{"name": f"calvoscraft:instrumento/{n}", "preload": True}]}
                b["sound_definitions"][f"calvoscraft:instrumento.{n}"] = {"category": "record", "sounds": [f"sounds/instrumento/{n}"]}
                pesa += f.stat().st_size
                print(f"{n:16} {len(x) / g.HZ:5.2f} s  {f.stat().st_size / 1024:6.1f} KB")
    fj.write_text(json.dumps(j, indent="\t") + "\n")
    fb.write_text(json.dumps(b, indent="\t") + "\n")
    print(f"en total, {pesa / 1024:.0f} KB")


if __name__ == "__main__":
    main()
