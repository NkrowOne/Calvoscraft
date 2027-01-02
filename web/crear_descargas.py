#!/usr/bin/env python3
"""Prepara la carpeta de descargas de la web.

    python3 web/crear_descargas.py CARPETA

CARPETA contiene el .mrpack de modpack/crear_mrpack.py y el instalador de instalador/construir.sh. A su lado deja:
- el archivo de versión de Fabric, bajado de su web oficial;
- instalador.json, lo que lee el instalador para saber qué poner y comprobarlo;
- CalvosCraft.zip, con el programa, el paquete y leeme.txt ya rellenado;
- datos.json, lo que enseña la web y lo que lee CalvosCraft Launcher.
"""
import hashlib
import io
import json
import sys
import urllib.request
import zipfile
from pathlib import Path


def ficha(archivo):
    datos = archivo.read_bytes()
    return {"archivo": archivo.name, "sha512": hashlib.sha512(datos).hexdigest(), "tamano": len(datos)}


def unico(carpeta, patron):
    hay = list(carpeta.glob(patron))
    if len(hay) != 1:
        sys.exit(f"Tiene que haber un solo {patron} en {carpeta}")
    return hay[0]


def firmado(programa):
    """Si un .exe de 64 bits lleva firma: su cabecera dice cuánto ocupa."""
    d = programa.read_bytes()
    cabecera = int.from_bytes(d[60:64], "little") + 24
    return int.from_bytes(d[cabecera + 148 : cabecera + 152], "little") > 0


def comprimir(destino, archivos):
    """Mismo contenido, mismo ZIP: sin fechas."""
    with zipfile.ZipFile(destino, "w") as z:
        for nombre, datos in archivos.items():
            entrada = zipfile.ZipInfo(nombre, (1980, 1, 1, 0, 0, 0))
            entrada.compress_type, entrada.external_attr = zipfile.ZIP_DEFLATED, 0o644 << 16
            z.writestr(entrada, datos)


def main():
    carpeta = Path(sys.argv[1])
    paquete, programa = unico(carpeta, "*.mrpack"), unico(carpeta, "*.exe")
    with zipfile.ZipFile(paquete) as z:
        indice = json.loads(z.read("modrinth.index.json"))
        propio = next(n for n in z.namelist() if n.startswith("overrides/mods/calvoscraft-"))
        with zipfile.ZipFile(io.BytesIO(z.read(propio))) as jar:
            codigo = jar.read("calvoscraft/modpack.txt").decode().strip()
    juego, cargador = indice["dependencies"]["minecraft"], indice["dependencies"]["fabric-loader"]

    pedido = urllib.request.Request(
        f"https://meta.fabricmc.net/v2/versions/loader/{juego}/{cargador}/profile/json", headers={"User-Agent": "CalvosCraft-web"}
    )
    with urllib.request.urlopen(pedido, timeout=60) as r:
        perfil = r.read()
    fabric = carpeta / (json.loads(perfil)["id"] + ".json")
    fabric.write_bytes(perfil)

    # El instalador rechaza un formato que no conozca: si cambia algo de aquí que no entienda, hay que subir el número.
    receta = {"formato": 1, "paquete": ficha(paquete), "fabric": ficha(fabric)}
    (carpeta / "instalador.json").write_text(json.dumps(receta), encoding="utf-8")

    datos = {
        "minecraft": juego,
        "fabric_loader": cargador,
        "version": indice["versionId"],
        "paquete": paquete.name,
        "sha512": receta["paquete"]["sha512"],
        "codigo": codigo,
        "mods": len(indice["files"]),
        "megas": round((paquete.stat().st_size + sum(f["fileSize"] for f in indice["files"])) / 1e6),  # Nuestro mod va dentro del paquete
        "instalador": programa.name,
        "instalador_megas": round(programa.stat().st_size / 1e6),
        "instalador_firmado": firmado(programa),
        "instalador_sha256": hashlib.sha256(programa.read_bytes()).hexdigest(),
    }
    aviso = "Windows puede mostrar un aviso mientras el programa sea reciente." if datos["instalador_firmado"] else "Windows mostrará un aviso: el programa está pendiente de firma digital."
    leeme = (Path(__file__).parent / "leeme.txt").read_text(encoding="utf-8")
    for clave, valor in {
        "VERSION": juego, "PAQUETE": paquete.name, "MEGAS": datos["megas"], "HUELLA": datos["instalador_sha256"], "DIRECCION": "minecraft.calvos.gg", "DISCORD": "https://calvos.gg/invite/p2eg-x",
        "AVISO": aviso + "\n     Pulsar «Más información» y «Ejecutar de todas formas».",
    }.items():
        leeme = leeme.replace(f"@{clave}@", str(valor))
    # Con BOM y saltos de Windows, para que el Bloc de notas lo muestre bien.
    comprimir(carpeta / "CalvosCraft.zip", {"LÉEME.txt": leeme.replace("\n", "\r\n").encode("utf-8-sig"), programa.name: programa.read_bytes(), paquete.name: paquete.read_bytes()})
    datos["zip"] = "CalvosCraft.zip"
    datos["zip_megas"] = round((carpeta / "CalvosCraft.zip").stat().st_size / 1e6)
    (carpeta / "datos.json").write_text(json.dumps(datos, ensure_ascii=False), encoding="utf-8")
    print(datos)


if __name__ == "__main__":
    main()
