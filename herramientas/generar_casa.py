#!/usr/bin/env python3
"""Hace los muebles de «Casa» (sofás, cocina, baño, electrónica y plantas) para filament, el mismo mod que usa TSA Decorations: así los ve quien entra sin instalar nada.

    python3 herramientas/generar_casa.py minecraft-client.jar cobblefurnies.jar voxelized-furniture.jar cozy-home.jar

Los modelos salen de tres mods con licencia MIT que, tal cual, obligarían a instalarlos; de ellos solo se usan los dibujos. Los avisos de licencia están en assets/casa/LICENCIAS.txt.
- CobbleFurnies 1.2.1, de Lunaz Studios: https://modrinth.com/mod/cobblefurnies
- Voxelized Furniture 1.7.2, de okil6: https://modrinth.com/mod/voxelized-furniture
- Cozy Home 1.1.20, de LuckyOwl y DipChip: https://modrinth.com/mod/cozy-home
El reloj de pie, el acuario, la chimenea y los canales de la televisión son nuestros.

Escribe, en mod/src/main/resources, assets/casa y resourcepacks/servidor/data/casa: los muebles, sus recetas y sus nombres. Después hay que volver a pasar generar_muebles_bedrock.py.
"""
import io
import json
import math
import shutil
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from generar_muebles_bedrock import Paquete, giro

RECURSOS = Path(__file__).resolve().parent.parent / "mod/src/main/resources"
ASSETS, DATOS = RECURSOS / "assets/casa", RECURSOS / "resourcepacks/servidor/data/casa"
COBBLE, VOXEL, COZY = "cobblefurnies:block/", "voxelized_furniture:block/", "cozyhome:block/"

#: En inglés, para buscar los modelos y las lanas; en el identificador; y en el nombre, en masculino y en femenino.
COLORES = [
    ("white", "blanco", "blanco", "blanca"), ("light_gray", "gris_claro", "gris claro", "gris claro"), ("gray", "gris", "gris", "gris"), ("black", "negro", "negro", "negra"),
    ("brown", "marron", "marrón", "marrón"), ("red", "rojo", "rojo", "roja"), ("orange", "naranja", "naranja", "naranja"), ("yellow", "amarillo", "amarillo", "amarilla"),
    ("lime", "verde_lima", "verde lima", "verde lima"), ("green", "verde", "verde", "verde"), ("cyan", "cian", "cian", "cian"), ("light_blue", "azul_claro", "azul claro", "azul claro"),
    ("blue", "azul", "azul", "azul"), ("purple", "morado", "morado", "morada"), ("magenta", "magenta", "magenta", "magenta"), ("pink", "rosa", "rosa", "rosa"),
]
CARAS = {"up": (0, 2), "down": (0, 2), "north": (0, 1), "south": (0, 1), "west": (2, 1), "east": (2, 1)}
r = lambda v: round(float(v), 4) + 0.0


class Taller:
    def __init__(self, vainilla, *mods):
        self.pak, self.juego = Paquete(*mods, vainilla), Paquete(vainilla)
        self.hechas, self.nombres, self.formas, self.cuantos = {}, {}, {}, 0

    # ---- Texturas y modelos ----

    def textura(self, t):
        """La copia a assets/casa, salvo que sea una del propio juego."""
        t = t if isinstance(t, str) else t["sprite"]
        if t in self.hechas:
            return self.hechas[t]
        if t.startswith("casa:"):
            return t
        dato, corto = self.pak.leer("textures", t, "png"), t.split("/")[-1]
        if not dato:
            raise KeyError(f"No existe la textura {t}")
        suya = self.juego.leer("textures", f"block/{corto}", "png")
        im = Image.open(io.BytesIO(dato)).convert("RGBA")
        if suya and (s := Image.open(io.BytesIO(suya)).convert("RGBA")).size == im.size and np.array_equal(np.asarray(s), np.asarray(im)):
            self.hechas[t] = f"minecraft:block/{corto}"
            return self.hechas[t]
        nombre = "_".join(t.split(":")[1].split("/")[1:])
        guardar(im, nombre, self.pak.leer("textures", t, "png.mcmeta"))
        self.hechas[t] = f"casa:block/{nombre}"
        return self.hechas[t]

    def piezas(self, *partes):
        """Junta varios modelos en uno: cada parte es el nombre del modelo, cuánto se mueve, cuántas vueltas de 90 grados da y qué texturas cambia."""
        elementos, texturas = [], {}
        for parte in partes:
            parte = (parte,) if isinstance(parte, str) else parte
            nombre, mueve, vueltas, cambia = (*parte, *((0, 0, 0), 0, {})[len(parte) - 1:])
            m = self.pak.modelo(nombre)
            for e in m["elements"]:
                e = json.loads(json.dumps(e))
                a, b = e["from"], e["to"]
                for cara, f in e["faces"].items():
                    t = f["texture"]
                    while isinstance(t, str) and t.startswith("#"):
                        t = m["textures"][t[1:]]
                    t = self.textura(cambia.get(t if isinstance(t, str) else t["sprite"], t))
                    f.setdefault("uv", de_serie(cara, a, b))
                    f["texture"] = "#" + texturas.setdefault(t, str(len(texturas)))
                    f.pop("cullface", None)
                    f.pop("tintindex", None)
                if e.get("rotation") and not any(e["rotation"].get(k) for k in ("angle", "x", "y", "z")):
                    del e["rotation"]
                e.pop("name", None)
                e.pop("color", None)
                for _ in range(vueltas % 4):
                    cuarto(e)
                for punto in (e["from"], e["to"], *([e["rotation"]["origin"]] if "rotation" in e else [])):
                    for i in range(3):
                        punto[i] = r(punto[i] + mueve[i])
                elementos.append(e)
        return {"textures": {"particle": next(iter(texturas)), **{k: t for t, k in texturas.items()}}, "elements": elementos}

    def modelo(self, nombre, m, pared=False):
        for e in m["elements"]:
            assert all(-16 <= v <= 32 for v in (*e["from"], *e["to"])), (nombre, e["from"], e["to"])
        fijo = {"translation": [0, 0, -16], "scale": [2, 2, 2]}
        escala, sitio = encajar(m["elements"])
        forma = {"elements": m["elements"], "display": {
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3}, "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4] * 3},
            "ground": {"translation": [0, 3, 0], "scale": [0.25] * 3}, "gui": {"rotation": [30, 225, 0], "translation": sitio, "scale": [escala] * 3}, "head": {"translation": [0, 14.5, 0]},
            "fixed": fijo if pared else {"rotation": [-90, 0, 0], **fijo}}}
        # Los que solo cambian de color comparten la forma.
        clave = json.dumps(forma)
        if clave not in self.formas:
            self.formas[clave] = f"casa:block/forma/{nombre}"
            escribir(ASSETS / f"models/block/forma/{nombre}.json", forma)
        escribir(ASSETS / f"models/block/{nombre}.json", {"parent": self.formas[clave], "textures": m["textures"]})
        return f"casa:block/{nombre}"

    # ---- Muebles ----

    def mueble(self, id, nombre, modelos, receta, gira="facing", pared=False, bloques=(1, 1, 1), choca=True, guarda=0, asiento=None, luz=None, esquinas=None, base="minecraft:oak_planks"):
        """Los modelos son uno solo o varios por estado: con «luz», según el nivel; con «esquinas», según con qué se junta."""
        modelos = modelos if "elements" not in modelos else {"default": modelos}
        suyos = {k: self.modelo(id if k == "default" else f"{id}_{k.split('=')[-1]}", m, pared) for k, m in modelos.items()}
        conducta = {"connectable": {"corners": esquinas == "con"}} if esquinas else {"rotating": {"smooth": True}} if gira == "suave" else {"horizontal_facing": {}}
        if asiento is not None:
            conducta["seat"] = [{"offset": [0, asiento, 0]}]
        if guarda:
            conducta["container"] = {"name": nombre, "size": guarda, "purge": False}
        if luz:
            conducta["lamp"] = {"cycle": luz, "models": True}
        d = {"id": f"casa:{id}", "group": "casa:muebles", "itemResource": {"models": suyos if esquinas else {"default": suyos["default"]}},
             "properties": {"blockBase": base, "destroyTime": 1, "requiresTool": False, "placement": {"wall": pared, "floor": not pared, "ceiling": False}}, "behaviour": conducta}
        if luz:
            # filament busca el estado exacto: hay que nombrar también cada orientación.
            lados = [f"rotation={n}" for n in range(8)] if gira == "suave" else [f"facing={c}" for c in ("north", "south", "west", "east")]
            d["blockResource"] = {"models": {"default": suyos["default"], **{f"{lado},{k}": m for k, m in suyos.items() if k != "default" for lado in lados}}}
        if choca:
            d["blocks"] = [{"origin": [0, 0, 0], "size": list(bloques)}]
        else:
            d["size"] = [0.7, 0.7]
        escribir(DATOS / f"filament/decoration/{id}.json", d)
        escribir(DATOS / f"recipe/{id}.json", {"type": "tsa:carpentry_recipe", "baseIngredient": receta, "ingredient": "tsa:nails", "result": {"id": f"casa:{id}", "count": 1}})
        self.nombres[f"item.casa.{id}"] = self.nombres[f"block.casa.{id}"] = nombre
        self.cuantos += 1


def de_serie(cara, a, b):
    """La parte de la textura que le toca a una cara que no lo dice."""
    return {"up": [a[0], a[2], b[0], b[2]], "down": [a[0], 16 - b[2], b[0], 16 - a[2]], "north": [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]],
            "south": [a[0], 16 - b[1], b[0], 16 - a[1]], "west": [a[2], 16 - b[1], b[2], 16 - a[1]], "east": [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]]}[cara]


def cuarto(e):
    """Un cuarto de vuelta, como «y: 90» en un blockstate: el norte pasa al este."""
    a, b = e["from"], e["to"]
    e["from"], e["to"] = [16 - b[2], a[1], a[0]], [16 - a[2], b[1], b[0]]
    pasa = {"north": "east", "east": "south", "south": "west", "west": "north", "up": "up", "down": "down"}
    e["faces"] = {pasa[c]: f for c, f in e["faces"].items()}
    for c, v in (("up", 90), ("down", 270)):
        if c in e["faces"]:
            e["faces"][c]["rotation"] = (e["faces"][c].get("rotation", 0) + v) % 360
    if "rotation" in e:
        g = e["rotation"]
        x, y, z = g["origin"]
        g["origin"] = [16 - z, y, x]
        if "axis" in g:
            g["axis"], g["angle"] = {"x": ("z", g["angle"]), "z": ("x", -g["angle"]), "y": ("y", g["angle"])}[g["axis"]]
        else:
            raise ValueError("Un giro en varios ejes no se puede dar la vuelta")


def encajar(elementos):
    """El tamaño y el sitio con que el mueble llena su hueco del inventario, visto desde la esquina."""
    p = np.array([[e[("from", "to")[i >> k & 1]][k] for k in range(3)] for e in elementos for i in range(8)], float) - 8
    p = p @ (giro("x", 30) @ giro("y", 225))[:3, :3].T
    menor, mayor = p.min(0), p.max(0)
    escala = min(0.75, 15 / max(mayor[0] - menor[0], mayor[1] - menor[1]))
    medio = (menor + mayor) / 2 * escala
    return r(escala), [r(-medio[0]), r(-medio[1]), 0]


def guardar(im, nombre, meta=None):
    f = ASSETS / f"textures/block/{nombre}.png"
    f.parent.mkdir(parents=True, exist_ok=True)
    im.save(f, optimize=True)
    if meta:
        f.with_suffix(".png.mcmeta").write_bytes(meta)


def escribir(f, d):
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(d, ensure_ascii=False, separators=(",", ":")) + "\n")


def canales():
    """Tres canales de televisión de 16 por 16, de varias imágenes cada uno."""
    lisa = lambda c: np.tile(np.array([*c, 255], np.uint8), (16, 16, 1))
    # Una puesta de sol en el mar.
    mar = []
    for n in range(8):
        im = lisa((0, 0, 0))
        for y in range(16):
            im[y, :, :3] = [(255, 176 - y * 9, 92 + y * 3), (28 + (15 - y) * 4, 70 + (15 - y) * 6, 130)][y > 9]
        for y in range(10):
            for x in range(16):
                if (x - 7.5) ** 2 + (y - 8.5) ** 2 < 11:
                    im[y, x, :3] = (255, 236, 150)
        for y in range(10, 16):
            for x in range(16):
                if abs(x - 7.5) < 3.5 and (x + y * 3 + n) % 4 < 2:
                    im[y, x, :3] = (255, 200, 120)
        im[4, 2 + n // 2, :3] = im[3, 1 + n // 2, :3] = im[3, 3 + n // 2, :3] = (60, 40, 60)
        mar.append(im)
    # Un partido de fútbol.
    futbol = []
    for n in range(8):
        im = lisa((62, 142, 58))
        im[:, [0, 1, 2, 6, 7, 8, 12, 13, 14], :3] = (74, 160, 68)
        im[:3, :, :3] = (70, 74, 96)
        im[1, ::2, :3], im[2, 1::3, :3] = (214, 190, 150), (200, 90, 80)
        im[3, :, :3] = im[9, 6:10, :3] = (232, 240, 232)
        im[3:, 8, :3] = (232, 240, 232)
        for x, y, c in ((3 + n // 3, 7, (206, 44, 44)), (6 + n // 2, 11, (206, 44, 44)), (12 - n // 3, 6, (44, 84, 206)), (11 - n // 4, 12, (44, 84, 206))):
            im[y, x, :3], im[y + 1, x, :3] = (236, 190, 150), c
        bx = 4 + n if n < 5 else 13 - n
        im[10 - (n % 4 > 0) - (n % 4 == 2), bx, :3] = (255, 255, 255)
        futbol.append(im)
    # La carta de ajuste.
    carta = lisa((20, 20, 24))
    for i, c in enumerate(((235, 235, 235), (230, 220, 40), (50, 210, 215), (60, 200, 70), (210, 60, 200), (215, 50, 50), (50, 70, 210), (24, 24, 28))):
        carta[1:11, i * 2:i * 2 + 2, :3] = c
    carta[11:13, :, :3], carta[13:15, 5:11, :3] = (120, 120, 126), (235, 235, 235)
    for nombre, fotos, ritmo in (("canal_mar", mar, 8), ("canal_futbol", futbol, 6), ("canal_carta", [carta], 0)):
        guardar(Image.fromarray(np.concatenate(fotos)), nombre, json.dumps({"animation": {"frametime": ritmo}}).encode() if ritmo else None)


#: Lo que nada y crece en el acuario, y la esfera del reloj, punto a punto.
TINTAS = {"n": (244, 128, 36), "b": (250, 246, 236), "o": (28, 26, 34), "a": (54, 104, 214), "y": (250, 212, 66), "v": (58, 150, 72), "w": (96, 190, 92), "r": (222, 74, 98), "s": (246, 126, 140), "m": (190, 138, 52), "c": (242, 230, 196)}
PEZ_PAYASO, PEZ_CIRUJANO = ["..nn....", ".nbnnb.n", "nonbnnbn", "nnnbnnbn", ".nbnnb.n", "..nn...."], ["..aaa...", ".aoooa.y", "aoaaaoay", "aaooaaay", ".aaaaa.y", "..aaa..."]
ALGA = ["...w....", "..vw....", "..vv.w..", "...v.wv.", ".w.vv.v.", ".wvv..v.", "..vv.vv.", "...vvv..", ".w.vv...", ".wv.v.w.", "..vvv.v.", "...vvvv.", "...vv...", "..vvv...", "...vv...", "...vv..."]
CORAL = ["r..s..r.", "r.rs.rr.", "rr.r.r.s", ".rrr.rrs", "s.rrrr.r", "srr.rrrr", ".rrrrrr.", "..rrrr..", "...rr...", "...rr..."]


def propias():
    """Las texturas del acuario, el reloj y la chimenea."""
    def pinta(im, dibujo, x, y):
        for j, fila in enumerate(dibujo):
            for i, c in enumerate(fila):
                if c != ".":
                    im[y + j, x + i] = (*TINTAS[c], 255)
    acuario = np.zeros((32, 32, 4), np.uint8)
    for y in range(16):
        for x in range(32):
            luz = 26 if (x + y // 2) % 11 < 2 and y < 12 else 0
            acuario[y, x] = (22 + (15 - y) * 4 + luz, 92 + (15 - y) * 6 + luz, 168 + (15 - y) * 4 + luz, 255)
    pinta(acuario, PEZ_PAYASO, 0, 16)
    pinta(acuario, PEZ_CIRUJANO, 8, 16)
    pinta(acuario, ALGA, 16, 16)
    pinta(acuario, CORAL, 24, 22)
    guardar(Image.fromarray(acuario), "acuario")
    reloj = np.zeros((16, 16, 4), np.uint8)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            reloj[y, x] = (*(TINTAS["c"] if d < 6 else TINTAS["m"] if d < 7.6 else (66, 43, 20)), 255)
    for x, y in ((7, 2), (8, 2), (7, 13), (8, 13), (2, 7), (2, 8), (13, 7), (13, 8), (7, 7), (8, 7), (7, 8), (8, 8), (7, 6), (7, 5), (7, 4), (9, 8), (10, 9)):
        reloj[y, x, :3] = TINTAS["o"]
    guardar(Image.fromarray(reloj), "reloj")


def caja(a, b, textura, giro=None, **caras):
    """Una pieza de un mueble nuestro. En «caras», las que son distintas: su textura y la parte que les toca, o None si no se ven. Con «solo», únicamente las que se nombran."""
    solo = caras.pop("solo", False)
    e = {"from": list(a), "to": list(b), "faces": {}}
    for c in CARAS:
        t, uv = caras.get(c, (None if solo else textura, None)) or (None, None)
        if t:
            uv = uv or de_serie(c, a, b)
            # Lo que pasa de un bloque de alto o de ancho sigue por donde iba la textura.
            uv = list(uv)
            for i in (0, 1):
                baja = math.floor(min(uv[i], uv[i + 2]) / 16) * 16
                baja += max(0, max(uv[i], uv[i + 2]) - baja - 16)
                uv[i], uv[i + 2] = uv[i] - baja, uv[i + 2] - baja
            assert max(uv) <= 16, (a, b, c, uv)
            e["faces"][c] = {"uv": [r(v) for v in uv], "texture": t}
    if giro:
        e["rotation"] = {"origin": giro[0], "axis": giro[1], "angle": giro[2]}
    return e


def armar(*cajas):
    texturas = {}
    for e in cajas:
        for f in e["faces"].values():
            f["texture"] = "#" + texturas.setdefault(f["texture"], str(len(texturas)))
    return {"textures": {"particle": next(iter(texturas)), **{k: t for t, k in texturas.items()}}, "elements": list(cajas)}


def chimenea(encendida):
    ladrillo, piedra, madera, tronco = (f"minecraft:block/{t}" for t in ("bricks", "smooth_stone", "dark_oak_planks", "campfire_log_lit" if encendida else "campfire_log"))
    fuego = "minecraft:block/campfire_fire"
    lena = lambda a, b, **g: caja(a, b, tronco, **g, up=(tronco, [0, 0, 16, 4]), down=(tronco, [0, 0, 16, 4]), north=(tronco, [0, 0, 16, 4]), south=(tronco, [0, 0, 16, 4]), west=(tronco, [0, 4, 4, 8]), east=(tronco, [0, 4, 4, 8]))
    return armar(
        caja((0, 0, 0), (16, 2, 16), piedra), caja((0, 2, 3), (3, 13, 16), ladrillo), caja((13, 2, 3), (16, 13, 16), ladrillo), caja((3, 2, 13), (13, 13, 16), ladrillo),
        caja((0, 13, 3), (16, 16, 16), ladrillo), caja((-1, 16, 1), (17, 17.5, 16), madera, north=(madera, [0, 0, 16, 1.5]), south=(madera, [0, 0, 16, 1.5]), up=(madera, [0, 0, 16, 15]), down=(madera, [0, 0, 16, 15])),
        caja((2, 17.5, 6), (14, 32, 16), ladrillo),
        lena((3.5, 2, 6), (12.5, 4.5, 8.5)), lena((3.5, 2, 9.5), (12.5, 4.5, 12)), lena((4, 4.5, 7.8), (12, 7, 10.2), giro=([8, 5, 9], "y", 22.5)),
        *([caja((3, 4, z), (13, 13, z), fuego, solo=True, north=(fuego, [0, 0, 16, 16]), south=(fuego, [0, 0, 16, 16])) for z in (7.5, 10.5)] if encendida else ()))


def acuario():
    madera, cristal, arena, dibujos = "minecraft:block/spruce_planks", "minecraft:block/glass", "minecraft:block/sand", "casa:block/acuario"
    def plano(x, y, z, ancho, alto, uv):
        vuelta = [uv[2], uv[1], uv[0], uv[3]]
        return caja((x, y, z), (x + ancho, y + alto, z), dibujos, solo=True, north=(dibujos, uv), south=(dibujos, vuelta))
    payaso, cirujano, alga, coral = [0, 8, 4, 11], [4, 8, 8, 11], [8, 8, 12, 16], [12, 11, 16, 16]
    partes = []
    for x in (0, 16):
        partes += [
            caja((x, 0, 1), (x + 16, 13, 16), madera), caja((x + 1.5, 1.5, 0.4), (x + 14.5, 11.5, 1), "minecraft:block/stripped_spruce_log"),
            caja((x + (13 if x == 0 else 2), 6, 0), (x + (14 if x == 0 else 3), 8, 0.4), "minecraft:block/iron_block"),
            caja((x, 13, 0.5), (x + 16, 14, 16), madera), caja((x, 14, 1), (x + 16, 16, 15.5), arena),
            caja((x, 16, 15.4), (x + 16, 30, 15.5), dibujos, solo=True, north=(dibujos, [x / 2 + 8, 0, x / 2, 7]), south=(dibujos, [x / 2, 0, x / 2 + 8, 7])),
            caja((x, 14, 0.8), (x + 16, 30, 0.8), cristal, solo=True, north=(cristal, [0, 0, 16, 16]), south=(cristal, [0, 0, 16, 16])),
            caja((x, 30, 0.5), (x + 16, 32, 16), madera)]
    for x in (0.2, 31.8):
        partes.append(caja((x, 14, 1), (x, 30, 15.5), cristal, solo=True, east=(cristal, [0, 0, 16, 16]), west=(cristal, [0, 0, 16, 16])))
    partes += [plano(3, 16, 11, 6, 12, alga), plano(22, 16, 12.5, 5.5, 11, alga), plano(26, 16, 7, 4, 8, alga), plano(12, 16, 9, 6, 7.5, coral), plano(1.5, 16, 5, 4, 5, coral),
               plano(8, 23, 6, 6, 4.5, payaso), plano(19, 19, 5, 6, 4.5, cirujano), plano(17.5, 25, 10, 4, 3, payaso)]
    return armar(*partes)


def reloj():
    madera, claro, oro, esfera, cristal = "minecraft:block/dark_oak_planks", "minecraft:block/stripped_dark_oak_log", "minecraft:block/gold_block", "casa:block/reloj", "minecraft:block/glass"
    return armar(
        caja((2, 0, 4), (14, 2, 16), madera), caja((3, 2, 5), (13, 7, 16), madera), caja((4.5, 3, 4.6), (11.5, 6, 5), claro),
        caja((3.5, 7, 13), (12.5, 19, 16), madera, north=(claro, [3, 0, 12, 12])), caja((3.5, 7, 6), (5, 19, 13), madera), caja((11, 7, 6), (12.5, 19, 13), madera),
        caja((5, 7, 6.3), (11, 19, 6.3), cristal, solo=True, north=(cristal, [0, 0, 16, 16])),
        caja((7.7, 10, 10), (8.3, 19, 10.6), oro), caja((6.5, 8, 9.7), (9.5, 11, 10.9), oro),
        caja((5.8, 12, 10), (6.6, 17, 10.8), oro), caja((9.4, 11, 10), (10.2, 16, 10.8), oro),
        caja((2.5, 19, 4.5), (13.5, 29, 16), madera), caja((3.5, 19.5, 4.3), (12.5, 28.5, 4.5), madera, north=(esfera, [0, 0, 16, 16])),
        caja((1.8, 29, 3.8), (14.2, 30, 16), claro), caja((4, 30, 5), (12, 31, 16), madera), caja((6.5, 31, 6), (9.5, 32, 16), claro))


def principal(vainilla, *mods):
    t = Taller(vainilla, *mods)
    for d in (ASSETS / "models", ASSETS / "textures", DATOS):
        shutil.rmtree(d, ignore_errors=True)
    canales()
    propias()
    formas = {"default": "", "single": "", "left": "_right", "right": "_left", "middle": "_middle", "inner": "_inner", "outer": "_outer"}
    for en, id, el, la in COLORES:
        lana, hormigon = f"minecraft:{en}_wool", f"minecraft:{en}_concrete"
        tela = {"base": lana}
        t.mueble(f"sofa_{id}", f"Sofá {el}", {k: t.piezas(f"{COBBLE}sofa/{en}{v}") for k, v in formas.items()}, lana, asiento=0.5, esquinas="con", **tela)
        t.mueble(f"sillon_{id}", f"Sillón {el}", t.piezas(f"{COBBLE}armchair/{en}"), lana, gira="suave", asiento=0.5, **tela)
        t.mueble(f"silla_{id}", f"Silla tapizada {la}", t.piezas(f"{COBBLE}chair/{en}_dark"), lana, gira="suave", asiento=0.5, **tela)
        t.mueble(f"taburete_{id}", f"Taburete {el}", t.piezas(f"{COBBLE}stool/{en}_dark"), lana, gira="suave", asiento=0.5, **tela)
        t.mueble(f"lampara_{id}", f"Lámpara {la}", {"default": t.piezas(f"{COBBLE}lamp/{en}_floor_off"), "level=15": t.piezas(f"{COBBLE}lamp/{en}_floor_on")}, lana, gira="suave", luz=[0, 15], **tela)
        t.mueble(f"aplique_{id}", f"Aplique de pared {el}", {"default": t.piezas(f"{COBBLE}lamp/{en}_wall_off"), "level=15": t.piezas(f"{COBBLE}lamp/{en}_wall_on")}, lana, pared=True, luz=[0, 15], **tela)
        t.mueble(f"cortina_{id}", f"Cortina {la}", t.piezas(f"{COBBLE}curtain/{en}_curtain_full"), lana, bloques=(1, 2, 1), **tela)
        piedra = {"base": hormigon}
        rincon = {"default": "_default", "single": "_default", "left": "_default", "right": "_default", "middle": "_default", "inner": "_inner_corner_left", "outer": "_outer_corner_left"}
        t.mueble(f"encimera_{id}", f"Encimera {la}", {k: t.piezas(f"{COBBLE}cabinetry/{en}{v}") for k, v in rincon.items()}, hormigon, esquinas="con", **piedra)
        t.mueble(f"cajonera_{id}", f"Cajonera de cocina {la}", t.piezas(f"{COBBLE}drawer/{en}"), hormigon, guarda=27, **piedra)
        t.mueble(f"fregadero_{id}", f"Fregadero {el}", t.piezas(f"{COBBLE}sink/{en}_bottom", f"{COBBLE}sink/{en}_top"), hormigon, **piedra)
        t.mueble(f"placa_{id}", f"Placa de cocina {la}", t.piezas(f"{COBBLE}stove/{en}_bottom", f"{COBBLE}stove/{en}_top"), hormigon, **piedra)
        t.mueble(f"armario_{id}", f"Armario alto {el}", t.piezas(f"{COBBLE}upper_cabinet/{en}_left", f"{COBBLE}upper_cabinet/{en}_left_door"), hormigon, pared=True, guarda=27, **piedra)

    hierro, tiesto = {"receta": "minecraft:iron_ingot", "base": "minecraft:iron_block"}, {"receta": "minecraft:flower_pot", "base": "minecraft:flower_pot", "gira": "suave", "choca": False}
    alto = {"bloques": (1, 2, 1)}
    for en, id, el in (("light", "blanco", "blanc"), ("dark", "negro", "negr")):
        t.mueble(f"nevera_{id}", f"Nevera {el}a", t.piezas(f"{COBBLE}fridge/{en}_freezer_closed", (f"{COBBLE}fridge/{en}_fridge_closed", (0, 16, 0))), guarda=54, **hierro, **alto)
        t.mueble(f"inodoro_{id}", f"Inodoro {el}o", t.piezas(f"{COBBLE}toilet/{en}_toilet_closed"), "minecraft:quartz", asiento=0.6, base="minecraft:quartz_block")
    t.mueble("nevera_acero", "Nevera de acero", t.piezas(f"{VOXEL}kitchen_fridge"), guarda=54, **hierro, **alto)
    t.mueble("horno", "Horno", t.piezas(f"{VOXEL}oven"), **hierro)
    t.mueble("campana_extractora", "Campana extractora", t.piezas(f"{VOXEL}oven_vent"), pared=True, **hierro)
    t.mueble("microondas", "Microondas", t.piezas(f"{VOXEL}microwave"), choca=False, **hierro)
    t.mueble("freidora", "Freidora de aire", t.piezas(f"{VOXEL}airfryer"), choca=False, **hierro)
    t.mueble("tarro_miel", "Tarro de miel", t.piezas(f"{VOXEL}honey_jar"), "minecraft:glass_bottle", gira="suave", choca=False, base="minecraft:glass")
    t.mueble("tarro_mermelada", "Tarro de mermelada", t.piezas(f"{VOXEL}jam_jar"), "minecraft:glass_bottle", gira="suave", choca=False, base="minecraft:glass")

    t.mueble("banera", "Bañera de mármol", t.piezas((f"{COZY}calcite_bathtub_back", (0, 0, 0), 1), (f"{COZY}calcite_bathtub", (16, 0, 0), 1)), "minecraft:calcite", asiento=0.35, bloques=(2, 1, 1), base="minecraft:calcite")
    t.mueble("ducha", "Ducha", t.piezas((f"{VOXEL}shower", (0, -8, 0))), pared=True, choca=False, **hierro)
    t.mueble("jabon", "Jabón de manos", t.piezas((f"{VOXEL}soap", (-4, 0, -5.75))), "minecraft:honeycomb", gira="suave", choca=False, base="minecraft:glass")
    t.mueble("papel_higienico", "Portarrollos de papel higiénico", t.piezas(f"{VOXEL}oak_toilet_roll_0"), "minecraft:paper", pared=True, choca=False)
    for en, id, de in (("oak", "roble", "roble"), ("dark_oak", "roble_oscuro", "roble oscuro")):
        t.mueble(f"espejo_{id}", f"Espejo de {de}", t.piezas(f"{COZY}{en}_wall_mirror"), "minecraft:glass_pane", pared=True, choca=False)

    canal = lambda c: t.piezas((f"{COBBLE}tv/tv_off", (0, 0, 0), 0, {"cobblefurnies:block/tv/channel_off": c} if c else {}))
    t.mueble("television", "Televisión", {"default": canal(None), "level=7": canal("casa:block/canal_mar"), "level=8": canal("casa:block/canal_futbol"), "level=9": canal("casa:block/canal_carta")}, luz=[0, 7, 8, 9], **hierro)
    t.mueble("consola", "Consola de videojuegos", t.piezas(f"{COBBLE}ces"), choca=False, **hierro)
    t.mueble("portatil", "Ordenador portátil", t.piezas(f"{VOXEL}laptop"), gira="suave", choca=False, **hierro)
    t.mueble("farol_jardin", "Farol de jardín", {"default": t.piezas(f"{VOXEL}pathway_light"), "level=15": t.piezas(f"{VOXEL}pathway_light_0")}, gira="suave", luz=[0, 15], **hierro)

    t.mueble("bonsai", "Bonsái", t.piezas(f"{COBBLE}plant/bonsai"), **{**tiesto, "choca": True}, **alto)
    t.mueble("arbol_topiario", "Arbolito recortado", t.piezas(f"{COBBLE}plant/mini_topiary"), **{**tiesto, "choca": True}, **alto)
    t.mueble("poto", "Poto", t.piezas(f"{COBBLE}plant/potted_pothos"), **tiesto)
    t.mueble("cactus_maceta", "Cactus con flor", t.piezas(f"{VOXEL}cactus_plant"), **tiesto)
    t.mueble("yuca", "Yuca", t.piezas(f"{VOXEL}yucca_plant"), **tiesto)
    t.mueble("jardinera", "Jardinera con flores", t.piezas((f"{VOXEL}barrel_plant", (-0.5, 0, 0))), "minecraft:flower_pot")
    t.mueble("cajon_bambu", "Cajón con bambú", t.piezas((f"{VOXEL}wooden_crate_2", (0.5, 0, 0))), "minecraft:flower_pot")
    t.mueble("fuente_zen", "Fuente zen", t.piezas(f"{VOXEL}golden_zen_fountain"), "minecraft:bamboo_planks")
    for en, id, de in (("amethyst", "amatista", "amatista"), ("diamond", "diamante", "diamantes"), ("emerald", "esmeralda", "esmeraldas"), ("redstone", "redstone", "redstone")):
        t.mueble(f"geoda_{id}", f"Geoda de {de}", t.piezas(f"{VOXEL}{en}_geode"), {"amethyst": "minecraft:amethyst_shard"}.get(en, f"minecraft:{en}"), gira="suave", choca=False, base="minecraft:calcite")

    t.mueble("chimenea", "Chimenea de ladrillo", {"default": chimenea(False), "level=15": chimenea(True)}, "minecraft:bricks", luz=[0, 15], base="minecraft:bricks", **alto)
    t.mueble("acuario", "Acuario", acuario(), "minecraft:glass", bloques=(2, 2, 1), base="minecraft:glass")
    t.mueble("reloj_pie", "Reloj de pie", reloj(), "minecraft:clock", base="minecraft:dark_oak_planks", **alto)

    escribir(DATOS / "filament/item-groups.json", [{"id": "casa:muebles", "item": "casa:sofa_rojo"}])
    t.nombres["casa.itemGroup.muebles"] = "Muebles de casa"
    f = DATOS / "lang/es_es.json"
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(t.nombres, ensure_ascii=False, indent=1) + "\n")
    print(t.cuantos, "muebles,", len(list((ASSETS / "textures").rglob("*.png"))), "texturas,", sum(p.stat().st_size for p in ASSETS.rglob("*") if p.is_file()) // 1024, "KB")


if __name__ == "__main__":
    principal(*sys.argv[1:])
