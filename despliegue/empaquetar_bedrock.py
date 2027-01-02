"""Comprime servidor/bedrock en el paquete de gráficos que Geyser reparte a los jugadores de Bedrock.

    python3 despliegue/empaquetar_bedrock.py servidor/bedrock SALIDA/calvoscraft.mcpack

La versión sale del contenido: si algo cambia, los móviles lo vuelven a descargar; si no, usan el que ya tienen.
"""
import hashlib
import json
import sys
import zipfile
from pathlib import Path

from comprobar_bedrock import fallos

origen, salida = Path(sys.argv[1]), Path(sys.argv[2])
archivos = {f.relative_to(origen).as_posix(): f.read_bytes() for f in sorted(origen.rglob("*")) if f.is_file()}
# Una distancia sin decimales no cuenta (https://wiki.bedrock.dev/concepts/sounds), y con la menor y la mayor a la vez el sonido no llega a apagarse. Solo con la mayor, se apaga poco a poco, como en Java.
sonidos = json.loads(archivos["sounds/sound_definitions.json"])
for s in sonidos["sound_definitions"].values():
    s.pop("min_distance", None)
    if "max_distance" in s:
        s["max_distance"] = float(s["max_distance"])
archivos["sounds/sound_definitions.json"] = json.dumps(sonidos, ensure_ascii=False).encode()
malos = fallos(archivos)
if malos:
    sys.exit("Hay dibujos que en Bedrock saldrían aplastados:\n" + "\n".join(malos))
huella = hashlib.sha256()
for nombre, datos in archivos.items():
    huella.update(nombre.encode() + b"\0" + hashlib.sha256(datos).digest())
h = huella.digest()
version = [1, int.from_bytes(h[:2]), int.from_bytes(h[2:4])]

manifiesto = json.loads(archivos["manifest.json"])
manifiesto["header"]["version"] = version
for modulo in manifiesto["modules"]:
    modulo["version"] = version
archivos["manifest.json"] = json.dumps(manifiesto, ensure_ascii=False).encode()

salida.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(salida, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for nombre, datos in archivos.items():
        z.writestr(zipfile.ZipInfo(nombre, (2026, 1, 1, 0, 0, 0)), datos, zipfile.ZIP_DEFLATED)
print(f"{salida.name}: {len(archivos)} archivos, {salida.stat().st_size // 1024} KB, versión {'.'.join(map(str, version))}")
