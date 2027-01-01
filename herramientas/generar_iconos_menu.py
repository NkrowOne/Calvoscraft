#!/usr/bin/env python3
"""Los objetos de Minecraft que hacen de icono en una línea de los menús, a tres cuartos de su tamaño: enteros llenan la línea de borde a borde.

Envuelve la definición de cada objeto en una transformación, así que sirve igual para un dibujo, un bloque o un cofre. Repetirlo si se usa otro objeto o cambia la versión.
    python3 herramientas/generar_iconos_menu.py minecraft-client.jar
"""
import json
import re
import sys
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
JUEGO = RAIZ / "mod/src/main/java/gg/calvos/craft/juego"
SALIDA = RAIZ / "mod/src/main/resources/assets/calvoscraft/items/chico"
#: De aquí se toman todos los objetos que se nombran: sobran algunos, pero no falta ninguno.
MENUS = "MenuPerfil", "MenuColeccion", "MenuMonedas", "MenuIvy", "Semana", "MenuTaller"
MEDIDA = 0.75
#: Los de las dos tarjetas de Ivy, para que queden igual de separados de su borde. Cuánto hay que moverlos, en píxeles, desde su casilla del cofre.
TARJETAS, EN_TARJETA = {"grass_block": 2, "golden_apple": -3}, 1
BLOQUES = {"grass_block"}
#: Las piezas de la vitrina del taller, más grandes que su casilla.
VITRINA, EN_VITRINA = sorted({n.lower() for n in re.findall(r"new Pieza\(\"[^\"]+\", Items\.([A-Z_]+)", (JUEGO / "Forja.java").read_text())}), 2.1

#: La brújula de la tumba, al doble. Su casilla queda pegada al borde del recuadro: cuánto hay que moverla, en píxeles, a la derecha y hacia abajo.
BRUJULA, EN_BRUJULA, CORRE = "recovery_compass", 2, (14, 5)


def main():
    nombres = {n.lower() for m in MENUS for n in re.findall(r"\bItems\.([A-Z_]+)\b(?!\.pick)", (JUEGO / f"{m}.java").read_text())} | {"white_bed", "written_book"}
    SALIDA.mkdir(parents=True, exist_ok=True)
    for viejo in SALIDA.glob("*.json"):
        viejo.unlink()
    borde = (1 - MEDIDA) / 2
    with zipfile.ZipFile(sys.argv[1]) as jar:
        for n in sorted(nombres):
            suyo = json.loads(jar.read(f"assets/minecraft/items/{n}.json"))
            suyo["model"] = {
                "type": "minecraft:composite", "models": [suyo["model"]],
                "transformation": {"translation": [borde] * 3, "left_rotation": [0, 0, 0, 1], "scale": [MEDIDA] * 3, "right_rotation": [0, 0, 0, 1]},
            }
            (SALIDA / f"{n}.json").write_text(json.dumps(suyo, separators=(",", ":")) + "\n")
        for n, x in TARJETAS.items():
            suyo = json.loads(jar.read(f"assets/minecraft/items/{n}.json"))
            suyo["oversized_in_gui"] = True
            centro = (1 - EN_TARJETA) / 2
            # Un bloque se ve girado 225 grados y a 0,625: para moverlo a la derecha hay que llevarlo hacia atrás por sus dos lados.
            sitio = [centro - 0.707 * x / 16 / 0.625, centro, centro - 0.707 * x / 16 / 0.625] if n in BLOQUES else [x / 16, centro, centro]
            suyo["model"] = {
                "type": "minecraft:composite", "models": [suyo["model"]],
                "transformation": {"translation": sitio, "left_rotation": [0, 0, 0, 1], "scale": [EN_TARJETA] * 3, "right_rotation": [0, 0, 0, 1]},
            }
            (SALIDA / f"tarjeta_{n}.json").write_text(json.dumps(suyo, separators=(",", ":")) + "\n")
        for n in VITRINA:
            suyo = json.loads(jar.read(f"assets/minecraft/items/{n}.json"))
            suyo["oversized_in_gui"] = True
            suyo["model"] = {
                "type": "minecraft:composite", "models": [suyo["model"]],
                "transformation": {"translation": [(1 - EN_VITRINA) / 2] * 3, "left_rotation": [0, 0, 0, 1], "scale": [EN_VITRINA] * 3, "right_rotation": [0, 0, 0, 1]},
            }
            (SALIDA / f"grande_{n}.json").write_text(json.dumps(suyo, separators=(",", ":")) + "\n")
        suyo = json.loads(jar.read(f"assets/minecraft/items/{BRUJULA}.json"))
        suyo["oversized_in_gui"] = True
        centro = (1 - EN_BRUJULA) / 2
        suyo["model"] = {
            "type": "minecraft:composite", "models": [suyo["model"]],
            "transformation": {"translation": [centro + CORRE[0] / 16, centro - CORRE[1] / 16, centro], "left_rotation": [0, 0, 0, 1], "scale": [EN_BRUJULA] * 3, "right_rotation": [0, 0, 0, 1]},
        }
        (SALIDA / f"grande_{BRUJULA}.json").write_text(json.dumps(suyo, separators=(",", ":")) + "\n")
    print(len(nombres), "iconos y", len(TARJETAS), "de tarjeta")


if __name__ == "__main__":
    main()
