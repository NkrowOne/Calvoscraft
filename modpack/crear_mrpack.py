#!/usr/bin/env python3
"""Crea el modpack de CalvosCraft (.mrpack) a partir de mods/mods.lock.json.

    python3 modpack/crear_mrpack.py [--mod mod/build/libs/calvoscraft-1.0.0.jar] [--salida CARPETA]

Los mods de terceros no van dentro: el lanzador los baja de Modrinth y comprueba su hash.
Lo único que se incluye son nuestros ajustes, la lista de servidores y el mod propio.
"""
import argparse
import hashlib
import json
import struct
import sys
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
AJUSTES = RAIZ / "modpack/ajustes"
SERVIDORES = [("CalvosCraft", "minecraft.calvos.gg")]
# Configured Defaults copia lo de esta carpeta solo si el jugador aún no lo tiene:
# así una actualización del modpack no le cambia las teclas ni le borra sus servidores.
DESTINO = "overrides/configureddefaults/"


def huella(lock):
    """Cambia cuando cambia algún mod de los que lleva el jugador."""
    mods = sorted(m["sha512"] for m in lock["mods"] if m["lado"] in ("cliente", "ambos"))
    return hashlib.sha256("".join([lock["minecraft"], lock["fabric_loader"], *mods]).encode()).hexdigest()[:8]


def texto(t):
    b = t.encode()
    return struct.pack(">H", len(b)) + b


def lista_de_servidores():
    """servers.dat: NBT sin comprimir. acceptTextures evita la pregunta de los gráficos del servidor."""
    nbt = b"\x0a" + texto("") + b"\x09" + texto("servers") + b"\x0a" + struct.pack(">i", len(SERVIDORES))
    for nombre, ip in SERVIDORES:
        nbt += b"\x08" + texto("name") + texto(nombre) + b"\x08" + texto("ip") + texto(ip) + b"\x01" + texto("acceptTextures") + b"\x01\x00"
    return nbt + b"\x00"


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--mod", type=Path, help="jar del mod propio (por defecto, el compilado en mod/build/libs)")
    p.add_argument("--salida", type=Path, default=RAIZ / "modpack/dist")
    p.add_argument("--version", default="1.0.0")
    a = p.parse_args()

    if a.mod is None:
        jars = [j for j in (RAIZ / "mod/build/libs").glob("calvoscraft-*.jar") if "sources" not in j.name]
        if len(jars) != 1:
            sys.exit("No encuentro el mod propio: compílalo (cd mod && ./gradlew build) o indícalo con --mod")
        a.mod = jars[0]

    lock = json.loads((RAIZ / "mods/mods.lock.json").read_text())
    with zipfile.ZipFile(a.mod) as jar:
        if not jar.read("calvoscraft/modpack.txt").decode().startswith(huella(lock) + "-"):
            sys.exit("mod/src/main/resources/calvoscraft/modpack.txt no corresponde a mods.lock.json: el juego no sabría quién lleva el modpack viejo. Debería poner " + huella(lock))
    mods = [m for m in lock["mods"] if m["lado"] in ("cliente", "ambos")]
    indice = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": a.version,
        "name": "CalvosCraft",
        "summary": "Voz, gestos, mapa y buen rendimiento para jugar en minecraft.calvos.gg",
        "files": [
            {
                "path": "mods/" + m["archivo"],
                "hashes": {"sha1": m["sha1"], "sha512": m["sha512"]},
                "env": {"client": "required", "server": "unsupported"},
                "downloads": [m["url"]],
                "fileSize": m["tamano"],
            }
            for m in mods
        ],
        "dependencies": {"minecraft": lock["minecraft"], "fabric-loader": lock["fabric_loader"]},
    }

    contenido = {"modrinth.index.json": json.dumps(indice, indent=1, ensure_ascii=False).encode()}
    contenido["overrides/mods/" + a.mod.name] = a.mod.read_bytes()
    contenido[DESTINO + "servers.dat"] = lista_de_servidores()
    for f in sorted(AJUSTES.rglob("*")):
        if f.is_file():
            contenido[DESTINO + f.relative_to(AJUSTES).as_posix()] = f.read_bytes()

    a.salida.mkdir(parents=True, exist_ok=True)
    salida = a.salida / f"CalvosCraft-{a.version}.mrpack"
    with zipfile.ZipFile(salida, "w") as z:
        for nombre, datos in contenido.items():
            entrada = zipfile.ZipInfo(nombre, (1980, 1, 1, 0, 0, 0))
            entrada.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(entrada, datos)
    print(f"{salida}: {len(mods)} mods de Modrinth, {salida.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
