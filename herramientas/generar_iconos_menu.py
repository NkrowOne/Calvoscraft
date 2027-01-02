#!/usr/bin/env python3
"""Los objetos de Minecraft que hacen de icono en una línea de los menús, a tres cuartos de su tamaño: enteros llenan la línea de borde a borde.

Envuelve la definición de cada objeto en una transformación, así que sirve igual para un dibujo, un bloque o un cofre. Repetirlo si se usa otro objeto o cambia la versión.
    python3 herramientas/generar_iconos_menu.py minecraft-client.jar
"""
import json
import math
import re
import shutil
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

#: El objeto elegido en el Mercado y en la Armería, en su vitrina: lo que se vende y las armas que se pueden recuperar. Los de otros mods los hace el servidor al arrancar (Vitrina.java), a la misma medida.
EN_TIENDA = 2.2
MATERIALES = "wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"
TINTES = "white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"
#: Cómo se coloca en un menú el modelo que no dice nada.
POSES = {"block/block": ((30, 225, 0), (0, 0, 0), (0.625,) * 3)}

#: La brújula de la tumba, al doble. Su casilla queda pegada al borde del recuadro: cuánto hay que moverla, en píxeles, a la derecha y hacia abajo.
BRUJULA, EN_BRUJULA, CORRE = "recovery_compass", 2, (14, 5)


def a_la_venta():
    """Los de Minecraft que enseñan el Mercado y la Armería."""
    mercado, armeria = ((JUEGO / f"{m}.java").read_text() for m in ("Mercado", "Armeria"))
    l = {n.lower() for n in re.findall(r"objeto\(l, \"[^\"]+\", Items\.([A-Z_]+),", mercado)} | {n.lower() for n in re.findall(r"\bItems\.([A-Z_]+)\b(?!\.pick)", armeria)}
    l |= {f"{tinte.lower()}_{n.lower()}" for n, tinte in re.findall(r"objeto\(l, \"[^\"]+\", Items\.([A-Z_]+)\.pick\(DyeColor\.([A-Z_]+)\)", mercado)}
    l |= {f"{t}_dye" for t in TINTES} | {f"{m}_{a}" for m in MATERIALES for a in ("sword", "axe", "spear")} | {"player_head", "mace"}
    return sorted(l - {"air"})


#: Los que llevan los progresos de los mods de estructuras y de cocina, si no los lleva ya alguno de Minecraft.
DE_LOS_MODS = (
    "barrier", "bell", "blue_ice", "bone_block", "breeze_rod", "campfire", "cartography_table", "cauldron", "chiseled_deepslate", "chiseled_nether_bricks", "chiseled_polished_blackstone", "chiseled_sandstone",
    "cobblestone_wall", "compass", "dark_oak_door", "dark_oak_log", "dead_brain_coral_block", "deepslate_emerald_ore", "end_portal_frame", "end_rod", "fermented_spider_eye", "filled_map", "gilded_blackstone",
    "glass_bottle", "golden_chestplate", "ice", "iron_chain", "lectern", "mossy_stone_bricks", "nether_gold_ore", "netherrack", "ominous_bottle", "packed_ice", "pale_oak_door", "phantom_membrane", "piglin_head",
    "polished_blackstone", "polished_deepslate", "poplar_sapling", "powder_snow_bucket", "prismarine_shard", "skeleton_skull", "slime_block", "spider_eye", "warped_fungus", "waxed_oxidized_copper_bulb",
)


def en_los_progresos(jar):
    """Los que enseñan los progresos, en la ficha del elegido, y el cofre de los secretos."""
    l = {"ender_chest"} | set(DE_LOS_MODS)
    for n in jar.namelist():
        if n.startswith("data/minecraft/advancement/") and "/recipes/" not in n and n.endswith(".json"):
            ficha = json.loads(jar.read(n)).get("display")
            if ficha:
                l.add(ficha["icon"]["id"].removeprefix("minecraft:"))
    return l


def pose(jar, definicion):
    """Cómo coloca el juego ese objeto en un menú: su giro, lo que lo mueve y su medida."""
    m = definicion
    while "models" in m or m["type"] in ("minecraft:condition", "minecraft:select", "minecraft:range_dispatch"):
        m = m["models"][0] if m["type"] == "minecraft:composite" else m["on_false"] if m["type"] == "minecraft:condition" else m.get("fallback") or (m.get("cases") or m["entries"])[0]["model"]
    nombre, suya = m.get("base") or m["model"], {}
    while nombre:
        nombre = nombre.removeprefix("minecraft:")
        if nombre in POSES or nombre.startswith("builtin/"):
            giro, mueve, medida = POSES.get(nombre, ((0, 0, 0), (0, 0, 0), (1, 1, 1)))
            return suya.get("rotation", giro), suya.get("translation", mueve), suya.get("scale", medida)
        modelo = json.loads(jar.read(f"assets/minecraft/models/{nombre}.json"))
        if "gui" in modelo.get("display", {}):
            suya = modelo["display"]["gui"]
            break
        nombre = modelo.get("parent")
    return suya.get("rotation", (0, 0, 0)), suya.get("translation", (0, 0, 0)), suya.get("scale", (1, 1, 1))


def centrado(jar, definicion, medida):
    """Lo que hay que moverlo para que crezca desde el centro de su casilla: el juego gira, encoge y mueve después de agrandar."""
    (ax, ay, az), mueve, suya = pose(jar, definicion)
    cx, sx, cy, sy, cz, sz = (f(math.radians(a)) for a in (ax, ay, az) for f in (math.cos, math.sin))
    giro = [[cy * cz, -cy * sz, sy], [cx * sz + sx * sy * cz, cx * cz - sx * sy * sz, -sx * cy], [sx * sz - cx * sy * cz, sx * cz + cx * sy * sz, cx * cy]]
    return [round((1 - medida) / 2 + sum(giro[f][c] * mueve[f] for f in range(3)) * (medida - 1) / 16 / suya[c], 4) for c in range(3)]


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
        tienda = SALIDA.parent / "grande/minecraft"
        shutil.rmtree(tienda.parent, ignore_errors=True)
        tienda.mkdir(parents=True)
        for n in sorted({*a_la_venta(), *en_los_progresos(jar)}):
            suyo = json.loads(jar.read(f"assets/minecraft/items/{n}.json"))
            suyo["oversized_in_gui"] = True
            suyo["model"] = {
                "type": "minecraft:composite", "models": [suyo["model"]],
                "transformation": {"translation": centrado(jar, suyo["model"], EN_TIENDA), "left_rotation": [0, 0, 0, 1], "scale": [EN_TIENDA] * 3, "right_rotation": [0, 0, 0, 1]},
            }
            (tienda / f"{n}.json").write_text(json.dumps(suyo, separators=(",", ":")) + "\n")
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
