#!/usr/bin/env python3
"""Corta las canciones para tocar (juego/Tema) en los trozos que suenan en Bedrock (juego/Tramos).

  python3 herramientas/trocear_temas.py TEMAS SALIDA

Un juego de Bedrock solo sabe empezar un sonido por el principio: quien llega a mitad de una canción la oye desde el trozo siguiente. TEMAS es la carpeta con las canciones ya abiertas:
las que saca «sonidos_aparte.py abrir» en temas/ y las que están sueltas en assets/calvoscraft/temas.
Los trozos salen en SALIDA/trozos/, en mono, y se cifran con «sonidos_aparte.py guardar SALIDA». Solo van en el paquete de Bedrock. Aquí se apunta también cuándo empieza cada uno
(calvoscraft/trozos.json) y se escriben sus entradas en sound_definitions.json.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

import numpy as np

RAIZ = Path(__file__).resolve().parent.parent
DENTRO = RAIZ / "mod/src/main/resources/calvoscraft"
SONIDOS = RAIZ / "servidor/bedrock/sounds/sound_definitions.json"
HZ, TIC = 44100, 50
CANCIONERO = RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Cancionero.java"
# Las que se tocan con la base, y las que llevan también la melodía: para rasguear o para la percusión. Estas salen aparte, con _todo. Aquí, las de Tema; las del Cancionero las dice él.
SOLAS = "trompetazo portazo malaleche purpurina puerro cancan".split()
CON_MELODIA = "verbena madrugada".split()
# Lo que suenan, en LUFS: la base, por debajo de las notas de quien toca. Con la melodía dentro, algo más. Y lo que sube esa melodía al lado de la base, como en el juego de Java.
BASE, TODO, MELODIA = -21, -19, .62 / .53
# En milésimas: lo que dura más o menos cada trozo, lo que se funde un trozo con el siguiente y lo que se adelanta en las que van por frases, para no comerse el ataque del primer golpe.
TROZO, FUNDE, ANTES = 42000, 25, 50
#: Hasta cuántos bloques se oye en Bedrock.
ALCANCE = 30.


def lee(f):
    r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(f), "-f", "f32le", "-ac", "2", "-ar", str(HZ), "-"], capture_output=True, check=True)
    return np.frombuffer(r.stdout, "<f4").reshape(-1, 2).mean(1)


def del_cancionero(temas):
    """De cada canción, qué hace falta según quién la toca: [(su nombre, si se toca con la base sola, si hace falta con la melodía)]. Las que no traen su parte suelta ya la llevan dentro."""
    partes = {}
    for parte, clave in re.findall(r"^\s*(INSTRUMENTO|MELODIA|RITMO|ACORDES|GOLPES): ?[^:\n]+: ?([^:\n]+):", CANCIONERO.read_text("utf-8"), re.M):
        partes.setdefault(clave, set()).add(parte)
    for clave, l in partes.items():
        if (temas / f"{clave}.ogg").exists():
            suelta = (temas / f"{clave}_suya.ogg").exists()
            yield clave, bool(l - {"GOLPES", "ACORDES"}) or not suelta, bool(l & {"GOLPES", "ACORDES"}) and suelta


def suma(*pistas):
    y = np.zeros(max(map(len, pistas)), "f4")
    for p in pistas:
        y[:len(p)] += p
    return y


def suena(x):
    dice = subprocess.run(["ffmpeg", "-hide_banner", "-f", "f32le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-af", "ebur128=framelog=quiet", "-f", "null", "-"], input=x.astype("<f4").tobytes(), capture_output=True).stderr.decode()
    return float(re.findall(r"I:\s+(-?[\d.]+) LUFS", dice)[-1])


def nivel(x, ms, antes=30, despues=12):
    """Lo que suena alrededor de ese momento, en decibelios: justo antes de un golpe es donde menos se nota un corte."""
    t = x[max(0, int((ms - antes) * HZ / 1000)):int((ms + despues) * HZ / 1000)]
    return 10 * np.log10((t ** 2).mean() + 1e-9)


def cortes(x):
    """Los principios de cada trozo, en milésimas: en el tic más callado de los que hay cerca de partes iguales."""
    dura = len(x) * 1000 / HZ
    n = max(1, round(dura / TROZO))
    l = [0]
    for k in range(1, n):
        medio = dura * k / n
        cerca = np.arange(np.ceil((medio - 10000) / TIC), (medio + 10000) // TIC) * TIC
        l.append(int(min(cerca, key=lambda ms: nivel(x, ms) + .0003 * abs(ms - medio))))
    return l


def guarda(x, nombre, principios, final, carpeta):
    """@param final cuándo acaba el último"""
    quedan = []
    for k, a in enumerate(principios):
        b = principios[k + 1] if k + 1 < len(principios) else final
        t = x[int(a * HZ / 1000):int((b + FUNDE) * HZ / 1000)].copy()
        if np.abs(t).max(initial=0) < 1e-3:
            continue
        e, s = int(.004 * HZ) if a else 0, int(FUNDE * HZ / 1000)
        t[:e] *= np.sin(np.arange(e) / max(1, e) * np.pi / 2)
        t[-s:] *= np.cos(np.arange(s) / s * np.pi / 2)
        sale = carpeta / f"{nombre}_{len(quedan)}.ogg"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-ar", "32000", "-c:a", "libvorbis", "-b:a", "40k", "-map_metadata", "-1", str(sale)], input=t.astype("<f4").tobytes(), check=True)
        quedan.append(a)
    return quedan


def definiciones(todas, cuando):
    """Cada trozo, de dos maneras: desde donde está quien toca, para quien le escucha, y sin sitio, para quien toca, que puede alejarse andando de donde empezó a sonar."""
    l = {k: v for k, v in todas.items() if not k.startswith("calvoscraft:trozos.")}
    for nombre, horas in cuando.items():
        for k in range(len(horas)):
            trozo = {"name": f"sounds/trozos/{nombre}_{k}", "stream": True}
            # Un archivo que usan dos sonidos tiene que llevar en los dos la misma distancia.
            l[f"calvoscraft:trozos.{nombre}_{k}"] = {"category": "record", "max_distance": ALCANCE, "sounds": [trozo]}
            l[f"calvoscraft:trozos.mio.{nombre}_{k}"] = {"category": "record", "max_distance": ALCANCE, "sounds": [{**trozo, "is3D": False}]}
    return l


def main(temas, salida):
    carpeta = salida / "trozos"
    carpeta.mkdir(parents=True, exist_ok=True)
    pista = lambda clave, cual="": lee(temas / f"{clave}{cual}.ogg")
    cuando = {}
    for clave, sola, con in [(c, c in SOLAS, c in CON_MELODIA) for c in SOLAS + CON_MELODIA] + [*del_cancionero(temas)]:
        base = pista(clave)
        donde = cortes(base)
        print(clave, [f"{a / 1000:.2f} s ({nivel(base, a) - 10 * np.log10((base ** 2).mean()):+.0f} dB)" for a in donde[1:]])
        salen = [(clave, base, BASE if clave in SOLAS or (temas / f"{clave}_suya.ogg").exists() else TODO)] if sola else []
        if con:
            salen.append((clave + "_todo", suma(base, MELODIA * pista(clave, "_suya")), TODO))
        for nombre, x, meta in salen:
            y = x * 10 ** ((meta - suena(x)) / 20)
            cuando[nombre] = guarda(y * min(1, .97 / np.abs(y).max()), nombre, donde, len(y) * 1000 / HZ, carpeta)
    for f in sorted((DENTRO / "juntos").glob("*.json")):
        n = json.loads(f.read_text("utf-8"))
        frase, dura = round(4 * n["compas"]), round(n["compas"] * n["compases"])
        pistas = {p: pista(f.stem, "_" + p) for p in ("base", *n["pistas"])}
        sube = 10 ** ((TODO - suena(suma(*pistas.values()))) / 20)
        for p, x in pistas.items():
            # Las partes, frase a frase: así se calla la de quien se une. La base no se calla nunca.
            cada = frase * max(1, round(TROZO * .7 / frase)) if p == "base" else frase
            cuando[f"{f.stem}_{p}"] = guarda(x * sube, f"{f.stem}_{p}", [max(0, a - ANTES) for a in range(0, dura, cada)], len(x) * 1000 / HZ, carpeta)
    (DENTRO / "trozos.json").write_text(json.dumps(cuando, separators=(",", ":")) + "\n", "utf-8")
    d = json.loads(SONIDOS.read_text("utf-8"))
    d["sound_definitions"] = definiciones(d["sound_definitions"], cuando)
    SONIDOS.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n", "utf-8")
    sobran = {f.stem for f in carpeta.glob("*.ogg")} - {f"{n}_{k}" for n, l in cuando.items() for k in range(len(l))}
    for s in sobran:
        (carpeta / f"{s}.ogg").unlink()
    print(f"{sum(map(len, cuando.values()))} trozos, {sum(f.stat().st_size for f in carpeta.glob('*.ogg')) / 1e6:.1f} MB")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(Path(sys.argv[1]), Path(sys.argv[2]))
