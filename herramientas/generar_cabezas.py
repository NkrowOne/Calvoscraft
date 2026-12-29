#!/usr/bin/env python3
"""Prepara las cabezas de criaturas que caen al vencerlas (ver Cabezas.java), con el nombre en español.

  python3 generar_cabezas.py MOB_HEADS ES_ES

MOB_HEADS es la carpeta con el .jar de Jodek's Mob Heads descomprimido (licencia MIT): de ahí salen los dibujos, las
probabilidades y las condiciones de cada variante. ES_ES es el es_es.json del propio Minecraft, para los nombres.
Escribe una tabla de botín por criatura y, para que en Bedrock se vean también en el inventario, la lista de dibujos y
los propios dibujos: si faltan, Geyser los baja de uno en uno al arrancar y el servidor tarda minutos en abrir.

Se queda con una cabeza por nombre: sin las casi quinientas del cubo de azufre según el bloque que se trague, ni las
alfombras de las llamas, ni los arneses de los ghasts, ni la ropa de los aldeanos según el clima.
"""
import base64
import io
import json
import re
import shutil
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

RAIZ = Path(__file__).resolve().parent.parent
TABLAS = RAIZ / "mod/src/main/resources/resourcepacks/servidor/data/calvoscraft/loot_table/cabezas"
GEYSER = RAIZ / "servidor/config/Geyser-Fabric"
# Estas crías atacan; las de los animales no sueltan nada, para que nadie tenga motivos para matarlas.
CRIAS = {"drowned", "hoglin", "husk", "piglin", "zoglin", "zombie", "zombified_piglin"}
FEMENINO = {"abeja", "araña de cueva", "araña", "bruja", "cabra", "llama", "llama ambulante", "mula", "oveja", "rana", "tortuga", "vaca"}
COLORES = {
    "black": "negro", "blue": "azul", "brown": "marrón", "cyan": "cian", "gray": "gris", "green": "verde", "light_blue": "azul claro",
    "light_gray": "gris claro", "lime": "verde lima", "magenta": "magenta", "orange": "naranja", "pink": "rosa", "purple": "morado",
    "red": "rojo", "white": "blanco", "yellow": "amarillo", "creamy": "crema",
}
CLIMA = {"cold": "de clima frío", "temperate": "", "warm": "de clima cálido"}
VARIANTES = {
    "axolotl": {"blue": "azul", "cyan": "cian", "gold": "dorado", "leucistic": "rosa", "wild": "marrón"},
    "bee": {"angry": "enfadado", "angry_pollen": "enfadado con polen", "normal": "", "pollen": "con polen"},
    "cat": {
        "all_black": "negro", "black": "blanco y negro", "british_shorthair": "británico", "calico": "tricolor", "jellie": "gris y blanco",
        "persian": "persa", "ragdoll": "ragdoll", "red": "naranja", "siamese": "siamés", "tabby": "atigrado", "white": "blanco",
    },
    "chicken": CLIMA, "cow": CLIMA, "pig": CLIMA, "frog": {"cold": "verde", "temperate": "naranja", "warm": "blanco"},
    "copper_golem": {"exposed": "expuesto", "normal": "", "oxidized": "oxidado", "weathered": "desgastado"},
    "creeper": {"charged": "cargado"},
    "fox": {"red": "rojo", "snow": "ártico"},
    "goat": {
        "left_horn": "con un cuerno", "right_horn": "con un cuerno", "no_horns": "sin cuernos", "normal": "", "screaming_left_horn": "gritón con un cuerno",
        "screaming_right_horn": "gritón con un cuerno", "screaming_no_horns": "gritón sin cuernos", "screaming_normal": "gritón",
    },
    "horse": {"black": "negro", "brown": "marrón", "chestnut": "castaño", "creamy": "crema", "dark_brown": "marrón oscuro", "gray": "gris", "white": "blanco"},
    "mooshroom": {"brown": "marrón", "red": "rojo"},
    "panda": {"aggressive": "agresivo", "brown": "marrón", "lazy": "perezoso", "normal": "", "playful": "juguetón", "weak": "débil", "worried": "preocupado"},
    "parrot": {"blue": "azul", "gray": "gris", "green": "verde", "red_blue": "rojo", "yellow_blue": "amarillo y azul"},
    "rabbit": {
        "black": "negro", "brown": "marrón", "evil": "asesino", "gold": "dorado", "salt": "gris", "toast": "Toast", "white": "blanco",
        "white_splotched": "blanco y negro",
    },
    "sheep": COLORES | {"jeb_": "arcoíris"},
    "snow_golem": {"snow_golem": "", "snow_golem_pumpkin": "con calabaza"},
    "vex": {"vex": ""},
    "wolf": {
        "ashen": "ceniciento", "black": "negro", "chestnut": "castaño", "pale": "pálido", "rusty": "rojizo", "snowy": "nevado", "spotted": "moteado",
        "striped": "rayado", "woods": "del bosque",
    },
}
IGUALES = {"azul", "cian", "gris", "verde", "azul claro", "gris claro", "verde lima", "magenta", "naranja", "rosa", "crema", "arcoíris", "marrón"}


def concuerda(adjetivo, femenino):
    if not femenino or adjetivo in IGUALES or adjetivo.startswith(("con ", "sin ", "de ")):
        return adjetivo
    cabeza, _, resto = adjetivo.partition(" ")
    cabeza = "gritona" if cabeza == "gritón" else re.sub("o$", "a", cabeza)
    return f"{cabeza} {resto}".strip()


def nombre(criatura, ruta, cria, es):
    base = es[f"entity.minecraft.{criatura}"].lower()
    fem = base in FEMENINO
    ultimo = ruta[-1]
    if criatura == "vindicator" and ultimo == "johnny":
        return "Cabeza de Johnny"
    if criatura in ("skeleton", "skeleton_horse", "wither"):
        return f"Cráneo de {base}"
    detalle = ""
    if criatura == "villager" and ultimo != "normal" and ultimo in ("nitwit",) + PROFESIONES:
        detalle = es[f"entity.minecraft.villager.{ultimo}"].lower()
    elif criatura in ("llama", "trader_llama"):
        detalle = concuerda(COLORES[ruta[0]], fem)
    elif criatura in VARIANTES and ultimo != criatura or criatura in ("snow_golem", "vex"):
        detalle = concuerda(VARIANTES[criatura][ultimo], fem)
    return " ".join(("Cabeza de" + (" cría de" if cria else ""), base, detalle)).strip()


PROFESIONES = ("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith")


def terminos(condicion):
    if isinstance(condicion, dict) and condicion["type"] == "minecraft:all_of":
        return [t for c in condicion["terms"] for t in terminos(c)]
    return [condicion]


def bajar(dibujo):
    """La cabeza y el gorro tal como los guarda Geyser en su caché: cuatro lados, arriba y abajo, en una fila cada uno."""
    with urllib.request.urlopen(f"https://textures.minecraft.net/texture/{dibujo}", timeout=30) as r:
        piel = Image.open(io.BytesIO(r.read())).convert("RGBA")
    cara = Image.new("RGBA", (48, 16))
    for fila, x in enumerate((0, 32)):
        cara.paste(piel.crop((x, 8, x + 32, 16)), (0, fila * 8))
        cara.paste(piel.crop((x + 8, 0, x + 24, 8)), (32, fila * 8))
    return cara


def main(mob_heads, es_es):
    datos = mob_heads / "data/mob_heads"
    es = json.loads(es_es.read_text())
    # Lo que valen al instalar el mod, que las guarda aparte para poder cambiarlas desde su menú.
    valores = {}
    for f in (datos / "function").rglob("*.mcfunction"):
        for clave, valor in re.findall(r"storage mob_heads:root data\.(\w+) set value ([\d.]+)$", f.read_text(), re.M):
            valores.setdefault(clave, float(valor))
    raiz = datos / "loot_table/entities"
    shutil.rmtree(TABLAS, ignore_errors=True)
    TABLAS.mkdir(parents=True)
    dibujos, total, nombres = {}, 0, set()
    for tabla in sorted(raiz.glob("*.json")):
        criatura = tabla.stem
        if criatura == "nautilus_baby":
            continue
        partes = []

        def recorrer(f):
            ruta = f.relative_to(raiz).with_suffix("").parts
            ruta = ruta[1:] if len(ruta) > 1 else ruta
            cria = "baby" in ruta or ruta[-1].startswith("baby_")
            if cria and criatura not in CRIAS:
                return
            descartada = (
                criatura == "sulfur_cube" and ruta[-1] != "sulfur_cube"
                or criatura == "llama" and ruta[-1] != "no_carpet"
                or criatura == "happy_ghast" and ruta[-1] != "adult"
                or criatura in ("villager", "zombie_villager") and "plains" not in ruta
                or criatura == "zombie_villager" and ruta[-1] != "normal"
                or ruta[-1] in ("vex_charging", "invulnerable")  # No tienen con qué distinguirse al morir.
            )
            for grupo in json.loads(f.read_text())["pools"]:
                for e in grupo["entries"]:
                    if e["type"].endswith("loot_table"):
                        recorrer(raiz / (e["value"].removeprefix("mob_heads:entities/") + ".json"))
                    elif not descartada:
                        partes.append((tuple(r for r in ruta if r not in ("adult", "baby")) or (criatura,), cria, e))

        recorrer(tabla)
        grupos = []
        for ruta, cria, e in partes:
            condiciones = [{"type": "minecraft:killed_by_player"}]
            for t in terminos(e["condition"]):
                if isinstance(t, str):
                    assert t.startswith("mob_heads:should_head_drop"), t
                elif t["type"] == "minecraft:random_chance":
                    c = t["chance"]
                    condiciones.append({"type": t["type"], "chance": c if isinstance(c, (int, float)) else valores[c["path"].removeprefix("data.")]})
                elif criatura in ("llama", "happy_ghast", "sulfur_cube") and t["type"] == "minecraft:inverted" or criatura == "zombie_villager":
                    pass  # Con alfombra, arnés o bloque dentro, y con cualquier oficio, cae la misma.
                else:
                    if criatura == "villager":
                        t["predicate"]["nbt"] = t["predicate"]["nbt"].replace(',type:"minecraft:plains"', "")
                    if t not in condiciones:
                        condiciones.append(t)
            if criatura == "sheep" and ruta[-1] != "jeb_":
                # El mod original las reparte desde la tabla de cada color.
                condiciones.append({"type": "minecraft:entity_properties", "entity": "this", "predicate": {"components": {"minecraft:sheep/color": ruta[-1]}}})
            nueva = {"type": "minecraft:item", "name": e["name"], "condition": {"type": "minecraft:all_of", "terms": condiciones}}
            if e["name"] == "minecraft:player_head":
                fijar = next(m for m in e["modifier"] if m["type"] == "minecraft:set_components")
                comp = fijar["components"]
                url = json.loads(base64.b64decode(comp["minecraft:profile"]["properties"][0]["value"]))["textures"]["SKIN"]["url"]
                hash_ = url.rsplit("/", 1)[1]
                texto = nombre(criatura, ruta, cria, es)
                dibujos.setdefault(hash_, texto)
                nombres.add(texto)
                corto = json.dumps({"textures": {"SKIN": {"url": url}}}, separators=(",", ":"))
                nueva["modifier"] = [{"type": "minecraft:set_components", "components": {
                    "minecraft:rarity": comp.get("minecraft:rarity", "uncommon"),
                    "minecraft:note_block_sound": comp["minecraft:note_block_sound"],
                    "minecraft:profile": {"properties": [{"name": "textures", "value": base64.b64encode(corto.encode()).decode()}]},
                }}, {"type": "minecraft:set_name", "target": "custom_name", "name": {"text": texto, "italic": False}}]
            grupos.append({"rolls": 1, "entries": [nueva]})
            total += 1
        (TABLAS / f"{criatura}.json").write_text(json.dumps({"type": "minecraft:entity", "pools": grupos}, ensure_ascii=False, separators=(",", ":")) + "\n")
    shutil.copy(mob_heads / "LICENSE.txt", TABLAS.parents[3] / "licencia_mob_heads.txt")
    lista = {"format_version": 1, "skulls": {"username": [], "uuid": [], "profile": [], "skin_hash": list(dibujos)}}
    (GEYSER / "custom_mappings/cabezas.json").write_text(json.dumps(lista, indent=1) + "\n")
    cache = GEYSER / "cache/player_skulls"
    shutil.rmtree(cache, ignore_errors=True)
    cache.mkdir(parents=True)
    with ThreadPoolExecutor(8) as hilos:
        for h, cara in zip(dibujos, hilos.map(bajar, dibujos)):
            cara.save(cache / f"{h}.png", optimize=True)
    print(f"{total} cabezas, {len(dibujos)} dibujos, {len(nombres)} nombres")
    print("\n".join(sorted(nombres)))


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
