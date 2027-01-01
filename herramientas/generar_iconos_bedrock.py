#!/usr/bin/env python3
"""Qué imagen del propio Bedrock enseña cada objeto de Java en los botones de los menús de Bedrock.

Escribe mod/src/main/resources/calvoscraft/iconos_bedrock.json. Solo hace falta al cambiar de versión de Minecraft.
Uso: generar_iconos_bedrock.py items.json CARPETA
  items.json   el de «mappings» dentro del .jar de Geyser
  CARPETA      con blocks.json, item_texture.json y terrain_texture.json de github.com/Mojang/bedrock-samples (resource_pack)
"""
import json
import re
import sys
from pathlib import Path

SALIDA = Path(__file__).resolve().parent.parent / "mod/src/main/resources/calvoscraft/iconos_bedrock.json"
IGUALES = {"golden": "gold", "wooden": "wood", "seeds": "seed"}
# Los que se llaman de otra forma.
A_MANO = {"enchanted_golden_apple": "apple_golden", "glow_ink_sac": "dye_powder_glow", "writable_book": "book_writable", "written_book": "book_written", "experience_bottle": "experience_bottle", "golden_carrot": "carrot_golden", "firework_rocket": "fireworks",
          "sugar_cane": "reeds", "cod": "fish_raw", "salmon": "fish_salmon_raw", "beef": "beef_raw", "cocoa_beans": "dye_powder_brown", "lapis_lazuli": "dye_powder_blue", "fishing_rod": "fishing_rod_uncast",
          "redstone": "redstone_dust", "clock": "clock_item", "compass": "compass_item", "firework_star": "fireworks_charge", "potion": "potion_bottle_drinkable", "map": "map_empty", "filled_map": "map_filled",
          "bow": "bow_standby", "melon_slice": "melon", "wheat_seeds": "seeds_wheat", "cooked_beef": "beef_cooked", "porkchop": "porkchop_raw", "chicken": "chicken_raw", "slime_ball": "slimeball", "glistering_melon_slice": "melon_speckled",
          "fire_charge": "fireball", "nether_brick": "netherbrick", "baked_potato": "potato_baked", "wooden_sword": "wood_sword", "cooked_cod": "fish_cooked", "dragon_breath": "dragons_breath", "ender_eye": "ender_eye",
          "melon": "melon_side", "pumpkin": "pumpkin_side", "red_bed": "bed_red", "enchanted_book": "book_enchanted", "book": "book_normal", "shulker_box": "shulker_top_undyed", "ender_chest": "ender_chest_front", "chest": "chest_front",
          "lantern": "lantern", "lead": "lead", "totem_of_undying": "totem", "elytra": "elytra", "saddle": "saddle", "flowering_azalea": "flowering_azalea_side", "ink_sac": "dye_powder_black", "bone_meal": "dye_powder_white", "mutton": "mutton_raw", "minecart": "minecart_normal",
          "bell": "villagebell", "knowledge_book": "book_enchanted", "oak_sign": "sign", "dark_oak_sign": "sign_darkoak", "oak_door": "door_wood", "crossbow": "crossbow_standby", "splash_potion": "potion_bottle_splash", "tropical_fish": "fish_clownfish_raw"}
for c in "iron spruce birch jungle acacia dark_oak".split():
    A_MANO[f"{c}_door"] = f"door_{c}"
for c in "black white blue brown".split():
    A_MANO[f"{c}_dye"] = f"dye_powder_{c}_new"
for c in "red green purple cyan gray pink lime yellow light_blue magenta orange light_gray".split():
    A_MANO[f"{c}_dye"] = "dye_powder_" + c.replace("light_gray", "silver")


def cargar(f):
    return json.loads(re.sub(r"^\s*//.*$", "", f.read_text(), flags=re.M))


def rutas(v):
    """Todas las de una entrada: una, una lista o variantes."""
    if isinstance(v, str):
        return [v]
    if isinstance(v, dict):
        return rutas(v.get("path", v.get("textures", [])))
    return [r for q in v for r in rutas(q)]


def fichas(n):
    return frozenset(IGUALES.get(q, q) for q in n.split("_"))


objetos = cargar(Path(sys.argv[1]))
de = Path(sys.argv[2])
cosas, terreno, bloques = (cargar(de / f"{n}.json") for n in ("item_texture", "terrain_texture", "blocks"))
cosas, terreno = cosas["texture_data"], terreno["texture_data"]
de_cosas = [r for v in cosas.values() for r in rutas(v)]
de_terreno = [r for v in terreno.values() for r in rutas(v)]
nombre = {**{r.rsplit("/", 1)[1]: r for r in reversed(de_terreno)}, **{r.rsplit("/", 1)[1]: r for r in reversed(de_cosas) if "/items/" in r}}
por_fichas = {fichas(n): r for n, r in reversed(list(nombre.items()))}


def bloque(b):
    t = (bloques.get(b) or {}).get("textures")
    if isinstance(t, dict):
        t = t.get("south") or t.get("side") or t.get("up")
    return rutas(terreno[t])[0] if t in terreno else None


salida, faltan = {}, []
for clave, dato in objetos.items():
    java = clave.split(":")[1]
    bedrock = dato["bedrock_identifier"].split(":")[1]
    if java in A_MANO:
        r = nombre.get(A_MANO[java])
    elif dato.get("is_block") and bloque(bedrock):
        r = nombre.get(java) if "/items/" in nombre.get(java, "") else bloque(bedrock)
    else:
        r = nombre.get(java) or nombre.get(bedrock) or por_fichas.get(fichas(java)) or por_fichas.get(fichas(bedrock)) or (rutas(cosas[bedrock])[0] if bedrock in cosas else None) or bloque(bedrock)
    if r:
        salida[java] = r.removeprefix("textures/")
    else:
        faltan.append(java)
# Los que el juego tiñe según el bioma son grises o transparentes; estos otros ya vienen con su color.
salida.update({java: f"blocks/{b}" for java, b in {
    "grass_block": "grass_side_carried",
    "oak_leaves": "leaves_oak_carried",
    "spruce_leaves": "leaves_spruce_carried",
    "birch_leaves": "leaves_birch_carried",
    "jungle_leaves": "leaves_jungle_carried",
    "acacia_leaves": "leaves_acacia_carried",
    "dark_oak_leaves": "leaves_big_oak_carried",
    "vine": "vine_carried",
    "lily_pad": "carried_waterlily",
    "short_grass": "tallgrass_carried",
    "fern": "fern_carried",
    "tall_grass": "double_plant_grass_carried",
    "large_fern": "double_plant_fern_carried",
}.items()})
# Bedrock no tiene un dibujo plano del escudo: es nuestro, de generar_menus_bedrock.py.
salida["shield"] = "ui/calvos/icono_escudo"
# El de estos bloques es una tira de fotogramas, que en un botón sale entera y aplastada.
salida.update({"lantern": "items/lantern", "soul_lantern": "items/soul_lantern", "seagrass": "blocks/seagrass_carried", **{f"{c}{o}copper_lantern": f"items/{o}copper_lantern" for c in ("", "waxed_") for o in ("", "exposed_", "weathered_", "oxidized_")},
               "sea_lantern": "ui/calvos/icono_farol_mar", **{f"prismarine{q}": "blocks/prismarine_bricks" for q in ("", "_slab", "_stairs", "_wall")},
               **{f"crimson_{q}": "blocks/huge_fungus/crimson_log_top" for q in ("stem", "hyphae")}, **{f"warped_{q}": "blocks/huge_fungus/warped_stem_top" for q in ("stem", "hyphae")}})
# El cuero sale gris, las camas salían como tablones y las cabezas, como arena de almas.
salida.update({f"leather_{j}": f"ui/calvos/icono_cuero_{n}" for j, n in (("helmet", "casco"), ("chestplate", "peto"), ("leggings", "grebas"), ("boots", "botas"))})
salida.update({f"{c}_bed": f"items/bed_{'silver' if c == 'light_gray' else c}" for c in "black white blue brown red green purple cyan gray pink lime yellow light_blue magenta orange light_gray".split()})
salida.update({j: f"ui/calvos/icono_cabeza_{n}" for j, n in (("creeper_head", "creeper"), ("zombie_head", "zombi"), ("skeleton_skull", "esqueleto"), ("wither_skeleton_skull", "wither"), ("dragon_head", "dragon"), ("piglin_head", "piglin"))})
salida.update({"beacon": "blocks/beacon", "conduit": "blocks/conduit_closed", "lectern": "blocks/lectern_front", "peony": "blocks/double_plant_paeonia_top", "rose_bush": "blocks/double_plant_rose_top", "lilac": "blocks/double_plant_syringa_top"})
SALIDA.write_text(json.dumps(dict(sorted(salida.items())), separators=(",", ":")) + "\n")
print(len(salida), "objetos con imagen; sin ella:", " ".join(faltan))
