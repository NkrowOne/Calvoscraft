#!/usr/bin/env python3
"""Mide los FPS de una o varias versiones del mod en un PC con gráfica, sin tocar el ratón ni la cuenta de nadie.

medir.py AJUSTES.json VERSIÓN[@VARIANTE]...   (cada versión es un .jar de la carpeta «versiones» de AJUSTES)

AJUSTES: java, servidor (carpeta), juego (carpeta de juego de pruebas), versiones, resultados, lanza (orden completa del cliente, en lista), entorno y variantes.
Una variante cambia opciones de Java: {"zgc": {"quita": ["-XX:+UseG1GC"], "pon": ["-XX:+UseZGC"]}}. En «quita», lo que empiece así.
El cliente lleva medidor.jar en mods. Arranca el servidor en 127.0.0.1, monta la sartén en (600, 600) y treinta figuras con gorro en (700, 606), entra solo y guarda medidor.csv y las capturas de cada versión.
"""
import json
import os
import shutil
import socket
import struct
import subprocess
import sys
import time
from pathlib import Path

AQUI = Path(__file__).resolve().parent
GORROS = ("obra/kraken_tricornio obra/dragon_casco obra/dragon_cria obra/kraken_pulpo obra/golem_casco obra/corona_creeper obra/laurel obra/golem_flores obra/dragon_cuernos obra/golem_nube "
          "torneo/copa obra/kraken_parche obra/bigote gorro_afro gorro_corona gorro_halo gorro_ducha gorro_peine gorro_gafas gorro_pato gorro_helice gorro_copa vecinos/remedios vecinos/casilda "
          "vecinos/amparo vecinos/fermin vecinos/nuria vecinos/pura vecinos/gus vecinos/chema").split()


def rcon(ordenes, clave):
    with socket.create_connection(("127.0.0.1", 25575), 20) as s:
        def manda(tipo, texto):
            d = struct.pack("<ii", 1, tipo) + texto.encode() + b"\0\0"
            s.sendall(struct.pack("<i", len(d)) + d)
            n, r = struct.unpack("<i", s.recv(4))[0], b""
            while len(r) < n:
                r += s.recv(n - len(r))
            return r[8:-2].decode("utf8", "replace")
        manda(3, clave)
        return [manda(2, o) for o in ordenes]


def escena():
    d = json.loads((AQUI.parents[3] / "mod/src/main/resources/calvoscraft/juegos.json").read_text(encoding="utf8"))["sarten"]
    o = ["forceload add 560 560 640 640", "forceload add 690 590 720 620", "kill @e[tag=are]", "kill @e[tag=gente]", "fill 690 149 590 720 149 620 minecraft:smooth_stone", "gamerule send_command_feedback false"]
    for q in d["piezas"]:
        e = q["escala"]
        o.append(f'summon item_display {600 + q["x"]:.2f} {q["y"] + 150 - d["suelo"] - 1.5 * e:.2f} {600 + q["z"]:.2f} {{Tags:["are"],Rotation:[{q["giro"]}f,0f],view_range:2f,width:{4.26 * e}f,height:{3 * e}f,'
                 f'brightness:{{sky:15,block:15}},item:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"calvoscraft:juego/{q["cual"]}"}}}},'
                 f'transformation:{{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,{1.5 * e}f,0f],scale:[{e}f,{e}f,{e}f]}}}}')
    for n, g in enumerate(GORROS):
        o.append(f'summon mannequin {697 + n % 6 * 1.7} {150 + n // 6 * 0.9} {606 + n // 6 * 2.0} {{Tags:["gente"],NoGravity:1b,immovable:1b,hide_description:1b,Rotation:[180f,0f],'
                 f'equipment:{{head:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"calvoscraft:{g}"}}}}}}}}')
    return ["execute in minecraft:overworld run " + q if q[:2] in ("fo", "fi", "su") else q for q in o]


def sin_avisos(opciones):
    """Con el ratón bloqueado nadie puede aceptar los avisos del primer arranque: se dan por vistos."""
    fijas = {"skipMultiplayerWarning": "true", "joinedFirstServer": "true", "onboardAccessibility": "false", "tutorialStep": "none", "fullscreen": "false", "enableVsync": "false", "maxFps": "260", "pauseOnLostFocus": "false"}
    lineas = [l for l in opciones.read_text(encoding="utf8").splitlines() if l.split(":")[0] not in fijas] if opciones.exists() else []
    opciones.write_text("\n".join(lineas + [f"{k}:{v}" for k, v in fijas.items()]) + "\n", encoding="utf8")


def main():
    a = json.loads(Path(sys.argv[1]).read_text(encoding="utf8"))
    srv, juego, res = Path(a["servidor"]), Path(a["juego"]), Path(a["resultados"])
    clave = next(l.split("=", 1)[1].strip() for l in (srv / "server.properties").read_text().splitlines() if l.startswith("rcon.password="))
    for medida in sys.argv[2:]:
        version, _, variante = medida.partition("@")
        cambio = a["variantes"][variante] if variante else {"quita": [], "pon": []}
        lanza = [a["lanza"][0], *cambio["pon"], *(l for l in a["lanza"][1:] if not l.startswith(tuple(cambio["quita"])))]
        jar = Path(a["versiones"]) / version
        for carpeta in (srv / "mods", juego / "mods"):
            for viejo in carpeta.glob("calvoscraft-*.jar"):
                viejo.unlink()
            shutil.copy(jar, carpeta / "calvoscraft-1.0.0.jar")
        sin_avisos(juego / "options.txt")
        shutil.copy(AQUI / "vistas.txt", juego / "medidor.txt")
        destino = res / (Path(version).stem + ("-" + variante if variante else ""))
        destino.mkdir(parents=True, exist_ok=True)
        shutil.rmtree(juego / "screenshots", ignore_errors=True)
        with open(destino / "servidor.log", "w", encoding="utf8") as rs, open(destino / "cliente.log", "w", encoding="utf8") as rc:
            servidor = subprocess.Popen([a["java"], "-Xmx4G", "-jar", "fabric.jar", "nogui"], cwd=srv, stdin=subprocess.PIPE, stdout=rs, stderr=rs)
            cliente = None
            try:
                fin = time.time() + 240
                while "Done (" not in (destino / "servidor.log").read_text(encoding="utf8", errors="replace"):
                    if servidor.poll() is not None or time.time() > fin:
                        raise SystemExit(f"{version}: el servidor no arranca; ver {destino / 'servidor.log'}")
                    time.sleep(1)
                print(version, "servidor en marcha", flush=True)
                r = rcon(escena(), clave)
                print(version, sum("ummoned" in q for q in r), "piezas y figuras", flush=True)
                cliente = subprocess.Popen(lanza, cwd=a.get("carpeta", juego), env={**os.environ, **a.get("entorno", {})}, stdout=rc, stderr=rc)
                cliente.wait(timeout=a.get("tope", 420))
            except subprocess.TimeoutExpired:
                print(version, "el juego no ha terminado a tiempo", flush=True)
            finally:
                if cliente and cliente.poll() is None:
                    cliente.kill()
                if servidor.poll() is None:
                    try:
                        servidor.communicate(b"stop\n", timeout=60)
                    except subprocess.TimeoutExpired:
                        servidor.kill()
        for f in [juego / "medidor.csv", *(juego / "screenshots").glob("*.png")]:
            if f.exists():
                shutil.copy(f, destino / f.name)
        print((destino / "medidor.csv").read_text(encoding="utf8"), flush=True)


main()
