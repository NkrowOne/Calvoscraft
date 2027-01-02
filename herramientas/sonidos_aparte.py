#!/usr/bin/env python3
"""Guarda cifrados en mod/sonidos los audios que no pueden estar sueltos en este repositorio (los de ElevenLabs).

  python3 herramientas/sonidos_aparte.py guardar CARPETA    cifra CARPETA/<grupo>/<nombre>.ogg (o CARPETA/<nombre>.ogg con --grupo)
  python3 herramientas/sonidos_aparte.py abrir CARPETA      los descifra ahí, para escucharlos
  python3 herramientas/sonidos_aparte.py comprobar ARCHIVO  mira si un .jar, un .mrpack o un .mcpack los lleva todos

La clave es la variable CALVOSCRAFT_SONIDOS. La misma está en Skyway, en las variables compartidas del proyecto: la usan las dos imágenes al construirse.
Al montar el mod (mod/gradle/sonidos.gradle), cada uno ocupa el sitio del que haya con su nombre en sounds/<grupo>/, en Java y en Bedrock.
Las entradas de sounds.json y sound_definitions.json son las de siempre, y van sin cifrar.
"""
import argparse
import hashlib
import hmac
import io
import os
import sys
import zipfile
from pathlib import Path

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

AQUI = Path(__file__).resolve().parent.parent / "mod/sonidos"
CLAVE = os.environ.get("CALVOSCRAFT_SONIDOS", "").strip()


def llave(uso):
    return hashlib.sha256(f"{uso}:{CLAVE}".encode()).digest()


def cierra(nombre, datos):
    # El número de un solo uso sale del contenido: el mismo sonido da siempre el mismo archivo y git no ve cambios donde no los hay.
    unico = hmac.new(llave("unico"), nombre.encode() + b"\0" + datos, "sha256").digest()[:12]
    return unico + AESGCM(llave("llave")).encrypt(unico, datos, nombre.encode())


def abre(nombre, datos):
    try:
        return AESGCM(llave("llave")).decrypt(datos[:12], datos[12:], nombre.encode())
    except InvalidTag:
        sys.exit(f"CALVOSCRAFT_SONIDOS no es la clave con la que se guardó {nombre}")


def guardados():
    return {f.relative_to(AQUI).as_posix().removesuffix(".cifrado"): f for f in sorted(AQUI.rglob("*.cifrado"))}


def dentro(datos):
    """Lo que hay en un .zip y en los que lleve dentro."""
    with zipfile.ZipFile(io.BytesIO(datos)) as z:
        for n in z.namelist():
            if n.endswith((".jar", ".mrpack", ".mcpack")):
                yield from dentro(z.read(n))
            elif n.endswith(".ogg") and "sounds/" in n:
                yield n.rpartition("sounds/")[2], z.read(n)
            elif n.endswith(".ogg") and n.startswith("assets/calvoscraft/temas/"):
                yield n.removeprefix("assets/calvoscraft/"), z.read(n)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("orden", choices=("guardar", "abrir", "comprobar"))
    p.add_argument("sitio", type=Path)
    p.add_argument("--grupo", default="")
    a = p.parse_args()
    if not CLAVE:
        sys.exit("Falta la variable CALVOSCRAFT_SONIDOS")
    if a.orden == "guardar":
        nuevos = 0
        for f in sorted(a.sitio.rglob("*.ogg")):
            nombre = (Path(a.grupo) / f.relative_to(a.sitio)).as_posix()
            if nombre.count("/") != 1:
                sys.exit(f"{nombre}: tiene que ser <grupo>/<nombre>.ogg")
            datos, destino = cierra(nombre, f.read_bytes()), AQUI / f"{nombre}.cifrado"
            if not destino.exists() or destino.read_bytes() != datos:
                destino.parent.mkdir(parents=True, exist_ok=True)
                destino.write_bytes(datos)
                nuevos += 1
        print(f"{nuevos} nuevos o cambiados; en total, {len(guardados())}")
    elif a.orden == "abrir":
        for nombre, f in guardados().items():
            (a.sitio / nombre).parent.mkdir(parents=True, exist_ok=True)
            (a.sitio / nombre).write_bytes(abre(nombre, f.read_bytes()))
        print(f"{len(guardados())} en {a.sitio}")
    else:
        lleva = dict(dentro(a.sitio.read_bytes()))
        # Las canciones enteras son para quien lleva el modpack; a trozos, para Bedrock.
        todos = {n: f for n, f in guardados().items() if not n.startswith("temas/" if a.sitio.suffix == ".mcpack" else "trozos/")}
        faltan = [n for n, f in todos.items() if lleva.get(n) != abre(n, f.read_bytes())]
        print("\n".join(f"✗ {n}" for n in faltan) or f"✓ Lleva los {len(todos)}")
        sys.exit(bool(faltan))
