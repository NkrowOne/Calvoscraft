#!/usr/bin/env python3
"""Prepara las canciones para tocar entre varios (juego/Conjunta).

  python3 herramientas/preparar_juntos.py SALIDA CARPETA…

Cada carpeta se llama como la clave de la canción y lleva notas.json y sus pistas: base, melodia, acordes y, si las hay, segunda y bajo, en .flac, todas igual de largas.
Las notas van a mod/src/main/resources/calvoscraft/juntos/CLAVE.json. Las pistas, al mismo volumen entre ellas y a -16 LUFS todas juntas, a SALIDA/temas/CLAVE_PISTA.ogg:
si llevan algo de ElevenLabs, se cifran después con «sonidos_aparte.py guardar SALIDA». Al añadir una canción, hay que apuntar su clave al final de Conjunta.CUALES.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

NOTAS = Path(__file__).resolve().parent.parent / "mod/src/main/resources/calvoscraft/juntos"
PARTES = ("melodia", "segunda", "acordes", "bajo")
VOLUMEN, TOPE = -16, -1


def ffmpeg(*que):
    r = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", *map(str, que)], capture_output=True, text=True)
    if r.returncode:
        sys.exit(r.stderr[-800:])
    return r.stderr


def mezcla(pistas):
    """Cuánto hay que subir todas las pistas, en decibelios."""
    entradas = [x for p in pistas for x in ("-i", p)]
    dice = ffmpeg(*entradas, "-filter_complex", f"amix=inputs={len(pistas)}:normalize=0,ebur128=peak=true:framelog=quiet", "-f", "null", "-")
    suena, pico = float(re.findall(r"I:\s+(-?[\d.]+) LUFS", dice)[-1]), float(re.findall(r"Peak:\s+(-?[\d.]+) dBFS", dice)[-1])
    return min(VOLUMEN - suena, TOPE - pico), suena, pico


def preparar(carpeta, salida):
    clave = carpeta.name
    n = json.loads((carpeta / "notas.json").read_text("utf-8"))
    compas = 60000 * n["pulsos"] / n["bpm"]
    if abs(4 * compas / 50 - round(4 * compas / 50)) > 1e-6:
        sys.exit(f"{clave}: cuatro compases tienen que durar un múltiplo de 50 milésimas, y duran {4 * compas:.2f}")
    partes = n["partes"]
    suyo = {"titulo": n["titulo"], "estilo": n["estilo"], "compas": compas, "pulsos": n["pulsos"], "compases": n["compases"]}
    for p in ("melodia", "segunda", "bajo"):
        notas = (partes.get(p) or {}).get("notas") or []
        if notas:
            suyo[p] = [x for nota in sorted(notas) for x in nota[:3]]
    # La melodía tal como está grabada, para quien la toca con ese mismo instrumento: cada nota lleva además entre cuándo y cuándo se sostiene.
    for p in ("cantada", "curvas"):
        if partes["melodia"].get(p):
            suyo[p] = [x for nota in partes["melodia"][p] for x in nota] if p == "cantada" else partes["melodia"][p]
    for p in ("acordes", "ritmo"):
        if p in partes:
            if len(partes[p]["compases"]) != n["compases"]:
                sys.exit(f"{clave}: «{p}» tiene {len(partes[p]['compases'])} compases, y la canción, {n['compases']}")
            suyo[p] = " ".join(partes[p]["compases"])
            suyo["dibujos_" + p] = [f"{k} {v}" for k, v in partes[p]["dibujos"].items()]
    # Los acordes tal como los toca el piano de la grabación. Sin ellos, uno por cada medio compás.
    if partes.get("acordes", {}).get("teclas"):
        suyo["teclas"] = [x for nota in partes["acordes"]["teclas"] for x in nota]
    pistas = {p: carpeta / f"{p}.flac" for p in ("base", *PARTES) if (carpeta / f"{p}.flac").exists()}
    sube, suena, pico = mezcla(list(pistas.values()))
    destino = salida / "temas"
    destino.mkdir(parents=True, exist_ok=True)
    for p, de in pistas.items():
        ffmpeg("-y", "-v", "error", "-i", de, "-af", f"volume={sube:.2f}dB", "-ar", 44100, "-ac", 2 if p == "base" else 1, "-c:a", "libvorbis", "-q:a", 4 if p == "base" else 3, "-map_metadata", -1, destino / f"{clave}_{p}.ogg")
    suyo["pistas"] = {p: (partes.get(p) or {}).get("grabada") or "" for p in pistas if p != "base"}
    NOTAS.mkdir(parents=True, exist_ok=True)
    (NOTAS / f"{clave}.json").write_text(json.dumps(suyo, ensure_ascii=False, separators=(",", ":")) + "\n", "utf-8")
    print(f"{clave}: {suena:.1f} LUFS, pico {pico:.1f}; suben {sube:+.1f} dB;", ", ".join(f"{p} {(destino / f'{clave}_{p}.ogg').stat().st_size // 1024} KB" for p in pistas))


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    for c in sys.argv[2:]:
        preparar(Path(c).resolve(), Path(sys.argv[1]))
