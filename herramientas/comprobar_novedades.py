#!/usr/bin/env python3
"""Comprueba que la próxima actualización trae sus novedades (mod/src/main/resources/calvoscraft/novedades.json) y que están bien escritas.

Las compara con las publicadas, que son las de origin/main: haz antes `git fetch origin main`. Cómo se añaden, en RELEVO.md, «Novedades».
"""
import json
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parent.parent
RUTA = "mod/src/main/resources/calvoscraft/novedades.json"


def git(*orden):
    return subprocess.run(["git", "-C", str(RAIZ), *orden], capture_output=True, text=True)


def siguientes(v):
    """Las que pueden venir después: un cambio enorme, novedades o solo arreglos."""
    a, b, c = (*map(int, v.split(".")), 0)[:3]
    return f"{a + 1}.0", f"{a}.{b + 1}", f"{a}.{b}.{c + 1}"


def versiones(todas):
    """Cada actualización, desde la 2.0, lleva su número: «2.0», «2.1» o «2.1.1». El que se enseña; no es la versión interna del juego."""
    l = [a.get("version") for a in todas]
    for a, v in zip(todas, l):
        if v is not None and not re.fullmatch(r"[1-9]\d*\.\d+(\.[1-9]\d*)?", v):
            yield f"{a['id']}: «version» debe ser como 2.1 o, si solo trae arreglos, como 2.1.1."
            return
    if l[0] is None:
        yield f"{todas[0]['id']}: falta «version». Reglas, en RELEVO.md, «Novedades»."
        return
    con = [v for v in l if v]
    if None in l[:len(con)]:
        yield "Hay una actualización sin «version» entre dos que la llevan."
    for nueva, vieja in zip(con, con[1:]):
        if nueva not in siguientes(vieja):
            yield f"Después de la {vieja} puede venir la {', la '.join(siguientes(vieja))}, y pone {nueva}."


def main():
    fallos = []
    todas = json.loads((RAIZ / RUTA).read_text())["actualizaciones"]
    ids = [a["id"] for a in todas]
    if len(ids) != len(set(ids)):
        fallos.append("Hay dos actualizaciones con el mismo «id».")
    if not 0 < len(todas[0].get("resumen", "")) <= 70:
        fallos.append(f"{ids[0]}: falta «resumen», lo que se lee en el chat al entrar, en 70 letras como mucho y sin punto final.")
    fallos += versiones(todas)
    for a in todas:
        for p in a["apartados"]:
            for x in (p, *(c for c in p["cambios"] if isinstance(c, dict))):
                if x.get("solo") not in (None, "java", "bedrock"):
                    fallos.append(f"{a['id']}, «{p['titulo']}»: «solo» debe ser java o bedrock.")
            if not p["cambios"] or not p["icono"]:
                fallos.append(f"{a['id']}, «{p['titulo']}»: faltan los cambios o el icono.")
    sin_publicar = git("merge-base", "--is-ancestor", "HEAD", "origin/main").returncode != 0
    antes = git("show", f"origin/main:{RUTA}")
    if sin_publicar and antes.returncode == 0 and ids[0] in [a["id"] for a in json.loads(antes.stdout)["actualizaciones"]]:
        fallos.append(f"La primera («{ids[0]}») ya está publicada: añade delante la de esta actualización.")
    print("\n".join("✗ " + f for f in fallos) or f"✓ Novedades de la versión {todas[0]['version']}: {', '.join(p['titulo'] for p in todas[0]['apartados'])}")
    sys.exit(bool(fallos))


if __name__ == "__main__":
    main()
