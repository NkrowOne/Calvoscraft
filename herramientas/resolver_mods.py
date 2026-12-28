#!/usr/bin/env python3
"""Resuelve mods/lista.json contra Modrinth y fija versiones exactas en mods/mods.lock.json.

Se ejecuta a mano al actualizar mods; el Dockerfile y el modpack solo leen el lock,
así que un despliegue nunca cambia de versiones por su cuenta.
"""
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
API = "https://api.modrinth.com/v2"
ESTABILIDAD = {"release": 0, "beta": 1, "alpha": 2}


def pedir(ruta):
    req = urllib.request.Request(API + ruta, headers={"User-Agent": "modpack-resolver"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def main():
    lista = json.loads((RAIZ / "mods/lista.json").read_text())
    mc = lista["minecraft"]
    pendientes = [(slug, lado, None) for slug, lado in lista["mods"].items()]
    resueltos, fallos = {}, []
    while pendientes:
        ref, lado, por = pendientes.pop(0)
        proyecto = pedir(f"/project/{ref}")
        pid = proyecto["id"]
        if pid in resueltos:
            if resueltos[pid]["lado"] != lado:
                antes = resueltos[pid]["lado"]
                resueltos[pid]["lado"] = "ambos"
                if antes != "ambos":
                    pendientes += [(d, lado, resueltos[pid]["slug"]) for d in resueltos[pid]["_deps"]]
            continue
        q = urllib.parse.urlencode({"loaders": '["fabric"]', "game_versions": json.dumps([mc]), "include_changelog": "false"})
        versiones = pedir(f"/project/{pid}/version?{q}")
        if not versiones:
            fallos.append(f"{proyecto['slug']} (pedido por {por or 'lista.json'})")
            continue
        mejor = min(ESTABILIDAD[v["version_type"]] for v in versiones)
        v = max((v for v in versiones if ESTABILIDAD[v["version_type"]] == mejor), key=lambda v: v["date_published"])
        f = next((f for f in v["files"] if f["primary"]), v["files"][0])
        deps = [d["project_id"] for d in v["dependencies"] if d["dependency_type"] == "required" and d["project_id"]]
        resueltos[pid] = {
            "slug": proyecto["slug"], "nombre": proyecto["title"], "version": v["version_number"], "tipo": v["version_type"],
            "lado": lado, "archivo": f["filename"], "url": f["url"], "tamano": f["size"],
            "sha1": f["hashes"]["sha1"], "sha512": f["hashes"]["sha512"],
            "cliente": proyecto["client_side"], "servidor": proyecto["server_side"], "_deps": deps,
        }
        pendientes += [(d, lado, proyecto["slug"]) for d in deps]
    if fallos:
        sys.exit("Sin versión Fabric para " + mc + ": " + ", ".join(fallos))
    mods = sorted(resueltos.values(), key=lambda m: m["slug"])
    for m in mods:
        del m["_deps"]
    salida = {"minecraft": mc, "fabric_loader": lista["fabric_loader"], "mods": mods}
    (RAIZ / "mods/mods.lock.json").write_text(json.dumps(salida, indent=1, ensure_ascii=False) + "\n")
    for m in mods:
        print(f"{m['lado']:9}{m['slug']:32}{m['version']:34}{m['tipo']:8} cliente={m['cliente']:12} servidor={m['servidor']:12}{m['tamano']//1024:>7} KB")


if __name__ == "__main__":
    main()
