#!/usr/bin/env python3
"""Prepara la carpeta de descargas de la web a partir de un .mrpack ya creado.

    python3 web/instalador/crear_descargas.py CARPETA

CARPETA contiene el .mrpack de modpack/crear_mrpack.py. A su lado deja el archivo de versión de Fabric,
el instalador de Windows con las huellas sha512 de ambos, y datos.json con lo que enseña la web.
"""
import base64
import hashlib
import json
import sys
import urllib.request
import zipfile
from pathlib import Path

AQUI = Path(__file__).resolve().parent


def sha512(datos):
    return hashlib.sha512(datos).hexdigest()


def main():
    carpeta = Path(sys.argv[1])
    paquetes = list(carpeta.glob("*.mrpack"))
    if len(paquetes) != 1:
        sys.exit(f"Tiene que haber un solo .mrpack en {carpeta}")
    paquete = paquetes[0]
    with zipfile.ZipFile(paquete) as z:
        indice = json.loads(z.read("modrinth.index.json"))
    juego, cargador = indice["dependencies"]["minecraft"], indice["dependencies"]["fabric-loader"]

    pedido = urllib.request.Request(
        f"https://meta.fabricmc.net/v2/versions/loader/{juego}/{cargador}/profile/json", headers={"User-Agent": "CalvosCraft-web"}
    )
    with urllib.request.urlopen(pedido, timeout=60) as r:
        perfil = r.read()
    fabric = json.loads(perfil)["id"]
    (carpeta / f"{fabric}.json").write_bytes(perfil)

    valores = {
        "PAQUETE": paquete.name,
        "PAQUETE_SHA512": sha512(paquete.read_bytes()),
        "FABRIC": fabric,
        "FABRIC_SHA512": sha512(perfil),
        "ICONO": "data:image/png;base64," + base64.b64encode((AQUI.parent / "publico/img/icono-64.png").read_bytes()).decode(),
    }
    guion = (AQUI / "cabecera.bat").read_text(encoding="utf-8") + (AQUI / "instalar.ps1").read_text(encoding="utf-8")
    for clave, valor in valores.items():
        guion = guion.replace(f"@{clave}@", valor)
    # @WEB@ lo rellena el servidor al servirlo. cmd necesita saltos de línea de Windows.
    (carpeta / "Instalar-CalvosCraft.bat").write_bytes(guion.replace("\n", "\r\n").encode())

    datos = {
        "minecraft": juego,
        "fabric_loader": cargador,
        "version": indice["versionId"],
        "paquete": paquete.name,
        "sha512": valores["PAQUETE_SHA512"],
        "mods": len(indice["files"]),
        "megas": round(sum(f["fileSize"] for f in indice["files"]) / 1e6),
    }
    (carpeta / "datos.json").write_text(json.dumps(datos, ensure_ascii=False), encoding="utf-8")
    print(datos)


if __name__ == "__main__":
    main()
