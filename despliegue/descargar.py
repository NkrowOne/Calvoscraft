"""Baja los mods de servidor de mods.lock.json y el instalador de Fabric. Si una huella no cuadra, falla."""
import hashlib
import json
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

INSTALADOR = {
    "url": "https://maven.fabricmc.net/net/fabricmc/fabric-installer/2.0.1/fabric-installer-2.0.1.jar",
    "sha512": "87d320f975bb7745852861d368cd7342e2648b9cb641b549aa7867a42860368aef5ca90d5a99e76ec7972fafc2c1d869f4c5031fb22fe4fce4e7252d4ed6dd49",
}


def bajar(url, sha512, destino):
    for intento in range(4):
        try:
            peticion = urllib.request.Request(url, headers={"User-Agent": "docker-build"})
            with urllib.request.urlopen(peticion, timeout=60) as r:
                datos = r.read()
            break
        except OSError as e:
            if intento == 3:
                raise SystemExit(f"No se ha podido bajar {url}: {e}")
            time.sleep(2 ** (intento + 1))
    if hashlib.sha512(datos).hexdigest() != sha512:
        raise SystemExit(f"{destino.name}: el sha512 no coincide con el fijado")
    destino.write_bytes(datos)
    return len(datos)


lock, salida = json.loads(Path(sys.argv[1]).read_text()), Path(sys.argv[2])
(salida / "mods").mkdir(parents=True)
mods = [m for m in lock["mods"] if m["lado"] in ("servidor", "ambos")]
with ThreadPoolExecutor(4) as hilos:
    tamanos = list(hilos.map(lambda m: bajar(m["url"], m["sha512"], salida / "mods" / m["archivo"]), mods))
bajar(INSTALADOR["url"], INSTALADOR["sha512"], salida / "instalador.jar")
(salida / "versiones").write_text(f"MINECRAFT={lock['minecraft']}\nFABRIC={lock['fabric_loader']}\n")
print(f"{len(mods)} mods de servidor comprobados, {sum(tamanos) / 1e6:.0f} MB")
