#!/usr/bin/env python3
"""Pasa a Bedrock los muebles de la ciudad, que en Java son modelos flotantes de los mods TSA Decorations y PolyDecorations (los dos con licencia LGPL-3.0) y los nuestros de «Casa» (generar_casa.py).

    python3 herramientas/generar_muebles_bedrock.py muebles.tsv resource_pack.zip minecraft-client.jar terrain_texture.json

- muebles.tsv: lo escribe un servidor de pruebas arrancado con la variable de entorno CALVOS_MUEBLES=muebles.tsv, cuando entra alguien de Bedrock (ListaMuebles.java).
- resource_pack.zip: el paquete que monta Polymer, en polymer/ del servidor.
- minecraft-client.jar: de él solo se leen modelos. Sus texturas no se copian: en Bedrock se usan las del propio juego.
- terrain_texture.json: el de Bedrock (resource_pack/textures/ de github.com/Mojang/bedrock-samples), que dice cómo se llama allí cada textura.

Los muebles llegan de tres maneras:
- Los que hay en la ciudad y las mesas de PolyDecorations, como bloques: las formas en models/blocks/mueble, y, en el mod, muebles_geyser.json, que le explica a Geyser esos bloques (BloquesGeyser.java), y muebles_bedrock.json, con el estado de bloque que se le manda por cada uno.
- Los demás, que pueden poner los jugadores, como la entidad «mueble» (MuebleBedrock.java) y muebles_modelos.json. A los postes de cartel les toca un bloque normal parecido (Muebles.java).
- En la mano y en los menús, todos con su icono: custom_mappings/objetos_muebles.json.

Solo hace falta cuando la ciudad estrena un mueble, uno ya puesto mira hacia otro lado o cambia la versión de esos mods.
"""
import io
import json
import math
import re
import shutil
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

import iconos_bedrock
import ver_bedrock
from generar_bedrock import P, brillo, entidad, separar

RAIZ = Path(__file__).resolve().parent.parent
BEDROCK = RAIZ / "servidor/bedrock"
#: Un bloque de Bedrock debe quedarse por debajo de 30 píxeles de lado y de alto, y a menos de 22 de su centro: si no, el juego no lo dibuja (lo dice su registro de contenido).
TOPE, LEJOS = 29.9, 21.9
#: Las texturas que no son del juego, o que allí no están en el mismo sitio.
PROPIAS = ("polydecorations:", "casa:", "farmersdelight:", "polychess:", "item/")
#: Las del juego, con el nombre que tienen en Bedrock.
VAINILLA = {"crimson_stem": "crimson_log_side", "warped_stem": "warped_stem_side", "farmland_moist": "calvoscraft_tierra", "dirt": "calvoscraft_dirt"}
#: De la cocina, los que llenan su bloque: también son bloques en Bedrock, que pesan menos que una figura.
ENTEROS = re.compile(r"suelto\tfarmersdelight:(\w+_crate|rice_bag|rich_soil|rich_soil_farmland|organic_compost)[\[\t]")
ALUMBRAN = {"brazier": 14, "copper_campfire": 14}
#: Un bloque de Bedrock admite como mucho 16 valores en cada propiedad: los muebles se reparten en bloques de 16.
VARIANTES = 16
r = lambda v: round(float(v), 3) + 0.0


def disfraces(choca):
    """Estados que no se ven en una partida: bloques musicales afinados que tienen encima una cabeza y, para lo que no estorba al pasar, hilos de trampa desarmados y disparados a la vez."""
    if choca:
        for i in ("zombie", "skeleton", "creeper", "dragon", "wither_skeleton", "piglin", "custom_head"):
            for q in ("true", "false"):
                for n in range(1, 25):
                    yield "note_block", f"instrument={i},note={n},powered={q}"
    else:
        for n in range(16):
            yield "tripwire", "attached=true,disarmed=true," + ",".join(f"{q}={str(bool(n >> k & 1)).lower()}" for k, q in enumerate(("east", "north"))) + ",powered=true," + ",".join(f"{q}={str(bool(n >> k & 1)).lower()}" for k, q in ((2, "south"), (3, "west")))


class Paquete:
    def __init__(self, *archivos):
        self.zips = [zipfile.ZipFile(a) for a in archivos]
        self.dentro = [set(z.namelist()) for z in self.zips]

    def leer(self, clase, nombre, fin="json"):
        espacio, ruta = nombre.split(":") if ":" in nombre else ("minecraft", nombre)
        if espacio == "casa" and clase != "items":  # Los nuestros, tal como están ahora y no como estaban al arrancar aquel servidor.
            f = RAIZ / f"mod/src/main/resources/assets/casa/{clase}/{ruta}.{fin}"
            return f.read_bytes() if f.exists() else None
        for z, d in zip(self.zips, self.dentro):
            if (f := f"assets/{espacio}/{clase}/{ruta}.{fin}") in d:
                return z.read(f)
        return self.tenida(nombre) if (clase, fin) == ("textures", "png") else None

    def tenida(self, nombre):
        """Las que Java colorea al vuelo cambiando una paleta por otra (sacos de dormir y buzones)."""
        for atlas in ("blocks", "items"):
            for s in json.loads(self.zips[0].read(f"assets/minecraft/atlases/{atlas}.json"))["sources"]:
                for base in s["textures"] if s["type"].endswith("paletted_permutations") else ():
                    if nombre.startswith(base + "_") and (color := s["permutations"].get(nombre[len(base) + 1:])):
                        im, de, a = (Image.open(io.BytesIO(self.leer("textures", q, "png"))).convert("RGBA") for q in (base, *(p.replace(":", ":palettes/") for p in (s["palette_key"], color))))
                        cambio = {x[:3]: y for x, y in zip(de.getdata(), a.getdata()) if x[3]}
                        im.putdata([(*cambio[p[:3]][:3], p[3] * cambio[p[:3]][3] // 255) if p[3] and p[:3] in cambio else p for p in im.getdata()])
                        salida = io.BytesIO()
                        im.save(salida, "PNG")
                        return salida.getvalue()
        return None

    def modelo(self, nombre):
        d = json.loads(self.leer("models", nombre) or "{}")
        if "parent" in d:
            p = self.modelo(d["parent"])
            d = {**p, **d, "textures": {**p.get("textures", {}), **d.get("textures", {})}, "display": {**p.get("display", {}), **d.get("display", {})}}
        return d


def giro(eje, grados):
    a, i = math.radians(grados), "xyz".index(eje)
    m, (p, q) = np.eye(4), [(1, 2), (2, 0), (0, 1)][i]
    m[p, p] = m[q, q] = math.cos(a)
    m[p, q], m[q, p] = -math.sin(a), math.sin(a)
    return m


def mover(v):
    m = np.eye(4)
    m[:3, 3] = v
    return m


def de_cuaternio(x, y, z, w):
    m = np.eye(4)
    m[:3, :3] = [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)], [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)], [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]
    return m


def colocacion(pieza, modelo):
    """Dónde pone Java el modelo: cuánto gira en y, cuánto se inclina después en z, cuánto se agranda y adónde va su centro, en bloques."""
    _, _, sitio, va, izquierda, escala, derecha, yaw, pitch, contexto, *_ = pieza
    n = lambda t: [float(v) for v in re.findall(r"-?\d+\.\d+(?:E[+-]?\d+)?", t)]
    m = mover(n(sitio)) @ giro("y", -float(yaw)) @ giro("x", float(pitch)) @ mover(n(va)) @ de_cuaternio(*n(izquierda)) @ np.diag([*n(escala), 1]) @ de_cuaternio(*n(derecha)) @ giro("y", 180)
    d = modelo.get("display", {}).get(contexto.lower())
    if d:
        rx, ry, rz = d.get("rotation", (0, 0, 0))
        m = m @ mover([v / 16 for v in d.get("translation", (0, 0, 0))]) @ giro("x", rx) @ giro("y", ry) @ giro("z", rz) @ np.diag([*d.get("scale", (1, 1, 1)), 1])
    talla = np.linalg.norm(m[:3, 0])
    q = m[:3, :3] / talla
    vuelta = math.degrees(math.atan2(q[0, 2], q[2, 2]))
    resto = np.linalg.inv(giro("y", vuelta)[:3, :3]) @ q
    cae = math.degrees(math.atan2(resto[1, 0], resto[0, 0]))
    if not np.allclose(giro("y", vuelta)[:3, :3] @ giro("z", cae)[:3, :3], q, atol=1e-3):
        raise ValueError("inclinado hacia otro lado")
    return r(vuelta % 360), r(cae), talla, m[:3, 3]


def de_serie(cara, a, b):
    """La parte de la textura que le toca a una cara que no lo dice."""
    return {"up": [a[0], a[2], b[0], b[2]], "down": [a[0], 16 - b[2], b[0], 16 - a[2]], "north": [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]],
            "south": [a[0], 16 - b[1], b[0], 16 - a[1]], "west": [a[2], 16 - b[1], b[2], 16 - a[1]], "east": [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]]}[cara]


def cubos(modelo, talla):
    """Con el centro del bloque en (0, 0, 0). Cada cara dice de qué textura es; la x va al revés que en Java, y las caras de arriba y abajo, giradas media vuelta."""
    lista, usadas = [], {}
    for e in modelo["elements"]:
        a, b = np.array(e["from"], float) - 8, np.array(e["to"], float) - 8
        if (a > b).any():
            continue  # Una caja del revés, para ver el interior: en Bedrock ya se ven las caras por los dos lados.
        g = e.get("rotation")
        if g and g.get("rescale"):
            i = "xyz".index(g["axis"])
            k = np.full(3, 1 / math.cos(math.radians(g["angle"])))
            k[i] = 1
            o = np.array(g["origin"], float) - 8
            a, b = o + (a - o) * k, o + (b - o) * k
        a, b = a * talla, b * talla
        c = {"origin": [r(-b[0]), r(a[1]), r(a[2])], "size": [r(v) for v in b - a]}
        if g:
            angulos = {g["axis"]: g["angle"]} if "axis" in g else g
            if any(angulos.get(q) for q in "xyz"):
                o = (np.array(g["origin"], float) - 8) * talla
                c["pivot"] = [r(-o[0]), r(o[1]), r(o[2])]
                c["rotation"] = [r(-angulos.get("x", 0)), r(-angulos.get("y", 0)), r(angulos.get("z", 0))]
        caras = {}
        for cara, f in e["faces"].items():
            t = f["texture"]
            while t.startswith("#"):
                clave, t = t[1:], modelo["textures"][t[1:]]
                t = t if isinstance(t, str) else t["sprite"]
            usadas[clave] = t.removeprefix("minecraft:")
            u0, v0, u1, v1 = f.get("uv") or de_serie(cara, e["from"], e["to"])
            vueltas = f.get("rotation", 0)
            if cara in ("up", "down"):
                u0, v0, u1, v1 = u1, v1, u0, v0
            caras[cara] = {"uv": [r(u0), r(v0)], "uv_size": [r(u1 - u0), r(v1 - v0)], "material_instance": f"t{clave}", **({"uv_rotation": vueltas} if vueltas else {})}
        lista.append({**c, "uv": caras})
    return lista, usadas


def esquinas(cubo):
    o, s = np.array(cubo["origin"]), np.array(cubo["size"])
    p = np.array([o + s * [i & 1, i >> 1 & 1, i >> 2 & 1] for i in range(8)])
    if "rotation" in cubo:
        x, y, z = cubo["rotation"]
        m = (giro("z", z) @ giro("y", y) @ giro("x", x))[:3, :3]
        p = (p - cubo["pivot"]) @ m.T + cubo["pivot"]
    return p


def ajustar(piezas):
    """Baja el suelo a 0 y encoge lo justo, sin mover su centro, lo que pasa de 30 píxeles de lado o de alto."""
    puntos = np.concatenate([esquinas(c) for q in piezas for c in q])
    menor, mayor = puntos.min(0), puntos.max(0)
    fijo = (menor + mayor) / 2
    fijo[1] = -8
    k = np.minimum(1, TOPE / np.maximum(TOPE, [mayor[0] - menor[0], mayor[1] + 8, mayor[2] - menor[2]]))
    # Lo que aún asoma por un lado se encoge hacia el otro.
    for i in (0, 2):
        a, b = ((v[i] - fijo[i]) * k[i] + fijo[i] for v in (menor, mayor))
        if max(-a, b) > LEJOS:
            quieto, lejos = (b, a) if -a > b else (a, b)
            q = (math.copysign(LEJOS, lejos) - quieto) / (lejos - quieto)
            # Dos encogimientos seguidos son uno: v -> k·v + (1 - k)·fijo.
            suma = (1 - k[i]) * fijo[i] * q + (1 - q) * quieto
            k[i] *= q
            fijo[i] = suma / (1 - k[i])
    va = lambda v: [r(q) for q in (np.array(v) - fijo) * k + fijo + [0, 8, 0]]
    for q in piezas:
        for c in q:
            c["origin"], c["size"] = va(c["origin"]), [r(v) for v in np.array(c["size"]) * k]
            if "pivot" in c:
                c["pivot"] = va(c["pivot"])
    # Un papel o una toalla a ras del suelo parpadea con él: en Bedrock hace falta más aire que en Java.
    for n, c in enumerate(c for q in piezas for c in q if c["size"][1] == 0 and c["origin"][1] < 0.3):
        c["origin"][1] = r(0.3 + n * 0.2)
    for q in piezas:
        q[:] = [separar(c) for c in q]
    return va


def principal(tabla, paquete, vainilla, terreno_bedrock):
    pak = Paquete(paquete, vainilla)
    for d in ("textures/blocks/mueble", "models/blocks/mueble"):
        shutil.rmtree(BEDROCK / d, ignore_errors=True)
    (BEDROCK / "textures/blocks/mueble").mkdir(parents=True)
    (BEDROCK / "models/blocks/mueble").mkdir(parents=True)
    quedan = {True: disfraces(True), False: disfraces(False)}
    formas, terreno, animadas, bloques, java = {}, {"calvoscraft_tierra": {"textures": "textures/blocks/farmland_wet"}, "calvoscraft_dirt": {"textures": "textures/blocks/dirt"}}, [], [], {}

    def textura(t):
        propia = pak.leer("textures", t, "png") if pak.zips[0] else None
        nombre = t.split("/")[-1]
        if not t.startswith(PROPIAS):
            return VAINILLA.get(nombre, nombre + "_side" if nombre.endswith("_log") else nombre)
        clave = f"calvoscraft_mueble_{nombre}"
        if clave not in terreno:
            im = Image.open(io.BytesIO(propia)).convert("RGBA")
            im.save(BEDROCK / f"textures/blocks/mueble/{nombre}.png", optimize=True)
            terreno[clave] = {"textures": f"textures/blocks/mueble/{nombre}"}
            meta = pak.leer("textures", t, "png.mcmeta")
            if meta:
                a = json.loads(meta)["animation"]
                animadas.append({"flipbook_texture": f"textures/blocks/mueble/{nombre}", "atlas_tile": clave, "ticks_per_frame": a.get("frametime", 1), "blend_frames": bool(a.get("interpolate"))})
        return clave

    def imagen(t):
        try:
            im = Image.open(io.BytesIO(pak.leer("textures", t, "png"))).convert("RGBA")
        except (TypeError, OSError):  # PolyDecorations dibuja algunas al vuelo.
            return Image.new("RGBA", (16, 16))
        return im.crop((0, 0, im.width, im.width)) if pak.leer("textures", t, "png.mcmeta") else im

    lineas = [q.removeprefix("suelto\t") if ENTEROS.match(q) else q for q in Path(tabla).read_text().splitlines()]
    iguales = {}
    for linea in lineas:
        if linea.startswith(("objeto\t", "suelto\t", "disfraz\t")):
            continue
        estado, caja, *piezas = linea.split("\t")
        nombre = estado.split("[")[0].split(":")[1]
        huesos, materiales = [], {}
        for n, p in enumerate(piezas):
            p = p.split("|")
            if p[0] == "null":
                continue  # Lo que un jugador ponga encima.
            modelo = pak.modelo(json.loads(pak.leer("items", p[0]))["model"]["model"])
            vuelta, cae, talla, centro = colocacion(p, modelo)
            q, usadas = cubos(modelo, talla)
            # El centro se mueve en el mundo; el hueso gira después alrededor del centro del bloque.
            centro = np.linalg.inv(giro("y", vuelta)[:3, :3]) @ centro * 16
            centro[np.abs(centro) < 0.3] = 0
            for c in q:
                for clave in ("origin", "pivot"):
                    if clave in c:
                        c[clave] = [r(c[clave][0] - centro[0]), r(c[clave][1] + centro[1]), r(c[clave][2] + centro[2])]
                for cara in c["uv"].values():
                    cara["material_instance"] = f"p{n}{cara['material_instance']}"
            huesos.append((vuelta, cae, [-centro[0], centro[1], centro[2]], q))
            materiales |= {f"p{n}t{k}": textura(t) for k, t in usadas.items()}
        va = ajustar([q for *_, q in huesos])
        partes = [{"name": "todo", "pivot": [0, 0, 0]}]
        for n, (vuelta, cae, eje, q) in enumerate(huesos):
            partes.append({"name": f"giro{n}", "parent": "todo", "pivot": [0, 0, 0], "rotation": [0, r(-vuelta), 0], **({} if cae else {"cubes": q})})
            if cae:
                partes.append({"name": f"cae{n}", "parent": f"giro{n}", "pivot": va(eje), "rotation": [0, 0, cae], "cubes": q})
        forma = formas.setdefault(json.dumps(partes), f"geometry.calvoscraft.mueble_{len(formas)}")
        choca = caja != "-"
        # Los que solo se distinguen en algo que no se ve comparten bloque.
        if (igual := json.dumps([nombre, forma, materiales, caja])) in iguales:
            java[estado] = iguales[igual]
            continue
        bloque, disfraz = next(quedan[choca])
        # El juego no dibuja un bloque sin el material «*».
        material = {"*": next(iter(materiales.values())), **materiales}
        alto = 16 if not choca else r(float(caja) * 16)
        puntos = np.concatenate([esquinas(c) for *_, q in huesos for c in q])
        tacto = max(1, min(16, r(puntos[:, 1].max())))
        bloques.append({"java": f"minecraft:{bloque}[{disfraz}]", "nombre": nombre, "forma": forma, "materiales": material, "tacto": [16, tacto], "choca": alto if choca else 0, "luz": ALUMBRAN.get(nombre, 0) if "lit=false" not in estado else 0})
        java[estado] = iguales[igual] = f"minecraft:{bloque}[{disfraz}]"
    # Debajo de una figura, un bloque invisible tan alto como el mueble: el primero no estorba al pasar, los siguientes suben de píxel en píxel y los dos últimos alumbran.
    # Con un cubo transparente: una forma sin cubos no la admite el juego.
    Image.new("RGBA", (16, 16)).save(BEDROCK / "textures/blocks/mueble/nada.png")
    terreno["calvoscraft_mueble_nada"] = {"textures": "textures/blocks/mueble/nada"}
    hueca, huecos = formas.setdefault(json.dumps([{"name": "todo", "pivot": [0, 0, 0], "cubes": [{"origin": [-1, 0, -1], "size": [2, 1, 2], "uv": {"up": {"uv": [0, 0], "uv_size": [1, 1]}}}]}]), f"geometry.calvoscraft.mueble_{len(formas)}"), []
    for alto, luz in [*((n, 0) for n in range(17)), (7, 14), (16, 14)]:
        bloque, disfraz = next(quedan[alto > 0])
        bloques.append({"java": f"minecraft:{bloque}[{disfraz}]", "nombre": "hueco", "forma": hueca, "materiales": {"*": "calvoscraft_mueble_nada"}, "tacto": [16, alto] if alto else [10, 16], "choca": alto, "luz": luz})
        huecos.append(f"minecraft:{bloque}[{disfraz}]")
    escribir = lambda f, d: f.write_text(json.dumps(d, ensure_ascii=False, separators=(",", ":")) + "\n")
    escribir(BEDROCK / "models/blocks/mueble/muebles.geo.json", {"format_version": "1.21.0", "minecraft:geometry": [
        {"description": {"identifier": n, "texture_width": 16, "texture_height": 16, "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1, 0]}, "bones": json.loads(f)} for f, n in formas.items()]})
    atlas = BEDROCK / "textures/terrain_texture.json"
    dato = json.loads(atlas.read_text())
    dato["texture_data"] = {k: v for k, v in dato["texture_data"].items() if not k.startswith("calvoscraft_mueble_")} | terreno
    atlas.write_text(json.dumps(dato, indent=1) + "\n")
    escribir(BEDROCK / "textures/flipbook_textures.json", animadas)
    escribir(RAIZ / "mod/src/main/resources/calvoscraft/muebles_geyser.json", [bloques[i:i + VARIANTES] for i in range(0, len(bloques), VARIANTES)])
    (RAIZ / "mod/src/main/resources/calvoscraft/muebles_bedrock.json").write_text(json.dumps(java, indent=1) + "\n")
    print(f"{len(java)} bloques, {len(formas)} formas, {len(terreno)} texturas")
    objetos = [q.split("\t")[1:] for q in lineas if q.startswith("objeto\t")]
    figuras(pak, [o for o, *_ in objetos if o.startswith("tsa:")], [q.split("\t")[1:] for q in lineas if q.startswith("suelto\t")], Path(terreno_bedrock).read_text(), huecos, escribir)
    iconos(pak, objetos, escribir, imagen)


#: Cómo coloca TSA Decorations todos sus muebles cuando su giro es 0: en el suelo y en la pared.
FILAMENT = ["", "", "(0.0, 0.0, 0.0)", "(0.0 -0.5 0.0)", "(-0.70710678 0.0 0.0 0.70710678)", "(0.5 0.5 0.5)", "(0.0 0.0 0.0 1.0)", "-180.0", "0.0", "FIXED"]
PARED = [*FILAMENT[:3], "(0.0 0.0 -0.5)", "(0.0 0.0 0.0 1.0)", *FILAMENT[5:]]
#: Cuántas texturas distintas puede llevar una figura, además del fuego.
CAPAS = 7
#: En cuántos pasos se recorren los dibujos animados.
PASOS = 8


def simple(pak, objeto, plano=False):
    """El modelo de un objeto que siempre se dibuja igual, o None. Con plano, el de uno que es solo un dibujo."""
    d = json.loads(pak.leer("items", objeto) or "{}").get("model", {})
    while d.get("type", "").endswith(("select", "condition")):
        d = d.get("on_false") or d.get("fallback") or d["cases"][0]["model"]
    if d.get("type", "").endswith("composite") and not plano:
        # La cama: la cabecera y, un bloque más allá, los pies.
        trozos = [pak.modelo(q["model"]) for q in d["models"]]
        mover_z = lambda e, z: {**e, **{k: [e[k][0], e[k][1], e[k][2] + z] for k in ("from", "to")}, **({"rotation": {**e["rotation"], "origin": [*e["rotation"]["origin"][:2], e["rotation"]["origin"][2] + z]}} if "rotation" in e else {})}
        return {**trozos[0], "textures": trozos[1]["textures"] | trozos[0]["textures"], "elements": [mover_z(e, -16 * n) for n, t in enumerate(trozos) for e in t["elements"]]}
    m = pak.modelo(d["model"]) if isinstance(d.get("model"), str) else {}
    return m if (m.get("textures", {}).get("layer0") if plano else m.get("elements")) else None


def en_su_sitio(pieza, modelo, base):
    """Dónde pone Java el modelo, sin el giro de todo el mueble, que es base: los tres ángulos, cuánto se agranda y adónde va su centro, en píxeles."""
    n = lambda t: [float(v) for v in re.findall(r"-?\d+\.\d+(?:E[+-]?\d+)?", t)]
    _, _, sitio, va, izquierda, escala, derecha, yaw, pitch, contexto, *_ = pieza
    m = giro("y", base) @ mover(n(sitio)) @ giro("y", -float(yaw)) @ giro("x", float(pitch)) @ mover(n(va)) @ de_cuaternio(*n(izquierda)) @ np.diag([*n(escala), 1]) @ de_cuaternio(*n(derecha)) @ giro("y", 180)
    d = modelo.get("display", {}).get(contexto.lower())
    if d:
        rx, ry, rz = d.get("rotation", (0, 0, 0))
        m = m @ mover([v / 16 for v in d.get("translation", (0, 0, 0))]) @ giro("x", rx) @ giro("y", ry) @ giro("z", rz) @ np.diag([*d.get("scale", (1, 1, 1)), 1])
    talla = np.linalg.norm(m[:3, 0])
    q = m[:3, :3] / talla
    y = math.asin(max(-1, min(1, -q[2, 0])))
    if abs(math.cos(y)) > 1e-4:
        x, z = math.atan2(q[2, 1], q[2, 2]), math.atan2(q[1, 0], q[0, 0])
    else:
        x, z = math.atan2(-q[1, 2], q[1, 1]), 0
    x, y, z = (math.degrees(v) for v in (x, y, z))
    assert np.allclose((giro("z", z) @ giro("y", y) @ giro("x", x))[:3, :3], q, atol=1e-3), pieza
    # Media vuelta es la misma hacia los dos lados, y lo que se desvía una milésima son restos del cálculo.
    return [180.0 if abs(v) > 179.99 else r(round(v, 2)) for v in (-x, -y, z)], talla, m[:3, 3] * 16


def de_frente(piezas):
    """Hacia dónde hay que girar todo el mueble para que sus piezas queden derechas. Así, el que mira a otro lado es la misma figura con otro giro.
    Y hace falta: Bedrock no siempre gira media vuelta las piezas de una figura con varias capas."""
    def torcidas(base):
        puestas = [en_su_sitio(p, m, base) for p, m in piezas]
        giros = [v for g, _, _ in puestas for v in g]
        return sum(v != 0 for v in giros), sum(abs(v) for v in giros), [(g, [r(v) for v in c]) for g, _, c in puestas], base
    return min(torcidas(45.0 * k) for k in range(8))[-1]


def figuras(pak, objetos, sueltos, terreno, huecos, escribir):
    """Cada figura son varias capas, una por textura: una entidad puede usar las del propio juego, pero no mezclarlas en una sola imagen."""
    shutil.rmtree(BEDROCK / "textures/entity/mueble", ignore_errors=True)
    (BEDROCK / "textures/entity/mueble").mkdir(parents=True)
    texto = re.sub(r"^\s*//.*$", "", terreno, flags=re.M)
    suyas = json.JSONDecoder().raw_decode(texto[texto.index("{"):])[0]["texture_data"]
    lista, formas, dibujos, java, tarda, ritmos = [], {"[]": "nada"}, {}, {}, {}, {}

    def dibujo(t):
        """El nombre del dibujo y sus fotogramas."""
        im, meta = Image.open(io.BytesIO(pak.leer("textures", t, "png"))), json.loads(pak.leer("textures", t, "png.mcmeta") or "{}").get("animation")
        fotogramas = im.height // im.width if meta is not None else 1
        if t not in dibujos:
            # Con el mod delante, para que no choquen dos del mismo nombre.
            nombre = {"casa": "casa_", "farmersdelight": "cocina_", "polychess": "ajedrez_"}.get(t.split(":")[0], "") + t.split("/")[-1]
            if t.startswith(PROPIAS):
                im.convert("RGBA").save(BEDROCK / f"textures/entity/mueble/{nombre}.png", optimize=True)
                dibujos[t] = nombre, None
            else:
                suya = {"farmland_moist": "calvoscraft_tierra", "soul_campfire_log": "campfire_log", "bricks": "brick", "bamboo_stalk": "bamboo_stem", "bamboo_small_leaves": "bamboo_small_leaf", "anvil": "anvil_base", "white_wool": "wool_colored_white", "grass_block_top": "grass_top"}.get(nombre, nombre.replace("crimson_stem", "crimson_log") if nombre.startswith("crimson") else nombre)
                fijas = {"calvoscraft_tierra": "textures/blocks/farmland_wet", "dirt": "textures/blocks/dirt"}
                q = fijas.get(suya) or next((suyas[k]["textures"] for k in (suya, f"{suya}_side") if k in suyas), None)
                if not q:
                    raise KeyError(f"Bedrock no tiene {t}")
                q = q[0] if isinstance(q, list) else q
                dibujos[t] = "v_" + nombre, q["path"] if isinstance(q, dict) else q
        if meta is not None:
            tarda[dibujos[t][0]] = meta.get("frametime", 1)
        return dibujos[t][0], fotogramas

    def figura(piezas):
        """Lo que dibujan esas piezas, (pieza, modelo): su puesto en la lista y cuántos octavos de vuelta hay que darle."""
        capas, base = {}, de_frente(piezas)
        for n, (pieza, m) in enumerate(piezas):
            giros, talla, centro = en_su_sitio(pieza, m, base)
            q, usadas = cubos(m, talla)
            eje = [r(-centro[0]), r(centro[1] + 8), r(centro[2])]
            q = [separar(c) for c in q]
            for clave, t in usadas.items():
                nombre, fotogramas = dibujo(t)
                suyos = []
                for c in q:
                    caras = {}
                    for cara, f in c["uv"].items():
                        if f["material_instance"] == f"t{clave}":
                            caras[cara] = {k: v for k, v in f.items() if k != "material_instance" and (k != "uv_rotation" or v)}
                    if caras:
                        suyos.append({**c, **{v: [r(c[v][i] + eje[i]) for i in range(3)] for v in ("origin", "pivot") if v in c}, "uv": caras})
                if suyos:
                    capas.setdefault((nombre, fotogramas), []).append({"name": f"p{n}{clave}", "parent": "todo", "pivot": eje, **({"rotation": giros} if any(giros) else {}), "cubes": suyos})
        fuego = [k for k in capas if k[0].endswith("campfire_fire")]
        resto = sorted(k for k in capas if k not in fuego)
        if not capas or len(resto) > CAPAS or len(fuego) > 1:
            return None
        puestas = [*resto, *[None] * (CAPAS - len(resto)), *(fuego or [None])]
        fila = []
        for k in puestas:
            huesos = [{"name": "todo", "pivot": [0, 0, 0]}, *capas[k]] if k else []
            fila.append((formas.setdefault(json.dumps([k[1], huesos]) if k else "[]", f"m{len(formas)}"), k[0] if k else "nada"))
        # Lo que tarda en repetirse el dibujo que más cambia: los rápidos, los lentos y los quietos van en tres tandas.
        vuelta = min((k[1] * tarda[k[0]] for k in capas if k[1] > 1), default=0)
        ritmos[len(lista)] = 0 if 0 < vuelta <= 24 else 1 if vuelta else 2
        if fila not in lista:
            lista.append(fila)
        return [lista.index(fila), round(base / 45)]

    def poner(clave, m, pared):
        cual = figura([(PARED if pared else FILAMENT, m)])
        if cual is not None:
            java[clave] = cual
        else:
            print("Sin figura:", clave)

    # Los nuestros (generar_casa.py) pueden cambiar de modelo según la luz o el mueble de al lado.
    for f in sorted((RAIZ / "mod/src/main/resources/resourcepacks/servidor/data/casa/filament/decoration").glob("*.json")):
        d = json.loads(f.read_text())
        # La orientación no cambia el dibujo: la pone MuebleBedrock.
        modelos = {re.sub(r"^(rotation|facing)=\w+,", "", k): m for k, m in d.get("blockResource", d["itemResource"])["models"].items()}
        junta = "connectable" in d["behaviour"]
        for estado, m in modelos.items():
            formas_suyas = [f"[shape={q}]" for q in ([f"{estado}_left", f"{estado}_right"] if estado in ("inner", "outer") else [estado])] if junta and estado != "default" else [""] if estado == "default" else [f"[{estado}]"]
            for q in formas_suyas:
                poner(d["id"] + q, pak.modelo(m), d["properties"]["placement"]["wall"])
    for o in objetos:
        m = simple(pak, o)
        if not m or "fixed" not in m.get("display", {}):
            continue
        poner(o, m, o.endswith("wall_shelf"))
    sin = set()
    for estado, _, *piezas in sueltos:
        if estado.startswith("brewery:") or estado.startswith("farmersdelight:") and "_sign[" in estado:
            continue  # Ya son bloques del propio juego.
        piezas = [p.split("|") for p in piezas if not p.startswith("null")]
        modelos = [pak.modelo(json.loads(pak.leer("items", p[0]))["model"]["model"]) for p in piezas]
        cual = figura(list(zip(piezas, modelos))) if piezas else None
        if cual is None:
            sin.add(estado.split("[")[0])
        else:
            java[estado] = cual
    print("Sin figura:", ", ".join(sorted(sin)) or "ninguno")
    # Las animadas van delante, con una forma por paso: cada una mira a un fotograma de la tira. «uv_anim» no hace nada con los materiales de serie.
    orden = sorted(range(len(lista)), key=lambda i: ritmos[i])
    puesto = {i: n for n, i in enumerate(orden)}
    lista, java = [lista[i] for i in orden], {k: [puesto[i], giro] for k, (i, giro) in java.items()}
    rapidas, animadas = (sum(q <= v for q in ritmos.values()) for v in (0, 1))
    forma = {n: json.loads(f) for f, n in formas.items() if n != "nada"}

    def paso(nombre, i):
        """La forma con la que se ve el fotograma que toca en ese paso."""
        n, huesos = forma.get(nombre, (1, None))
        f = i * n // PASOS
        if not f:
            return nombre
        huesos = json.loads(json.dumps(huesos))
        for c in (c for h in huesos for c in h.get("cubes", ())):
            for cara in c["uv"].values():
                cara["uv"][1] = r(cara["uv"][1] + 16 * f)
        forma[f"{nombre}_{f}"] = [n, huesos]
        return f"{nombre}_{f}"

    capas = [[paso(f[n][0], i) for f in lista[:animadas] for i in range(PASOS)] + [f[n][0] for f in lista[animadas:]] for n in range(CAPAS + 1)]
    escribir(BEDROCK / "models/entity/mueble.geo.json", {"format_version": "1.21.0", "minecraft:geometry": [
        {"description": {"identifier": f"geometry.calvoscraft.mueble.{n}", "texture_width": 16, "texture_height": 16 * f[0], "visible_bounds_width": 5, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1, 0]},
         "bones": f[1]} for n, f in {"nada": [1, [{"name": "todo", "pivot": [0, 0, 0]}]], **forma}.items()]})
    Image.new("RGBA", (16, 16)).save(BEDROCK / "textures/entity/mueble/nada.png")
    capa = lambda n: {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{q}" for q in capas[n]]}, "textures": {"Array.dibujos": [f"Texture.{f[n][1]}" for f in lista]}},
        "geometry": f"Array.formas[{P('cual')} < {animadas} ? {P('cual')} * {PASOS} + math.mod(math.floor(q.life_time * ({P('cual')} < {rapidas} ? 10 : 2.5)), {PASOS}) : {P('cual')} + {animadas * (PASOS - 1)}]",
        "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{P('cual')}]"], **(brillo() if n == CAPAS else {})}
    entidad("mueble", ["nada", *forma], {"nada": "textures/entity/mueble/nada", **{n: q or f"textures/entity/mueble/{n}" for n, q in dibujos.values()}}, {f"capa{n}": capa(n) for n in range(CAPAS + 1)},
        animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["giro"]})
    escribir(RAIZ / "mod/src/main/resources/calvoscraft/muebles_modelos.json", {"huecos": huecos, "modelos": java})
    print(len(lista), "figuras para", len(java), "muebles,", len(formas), "formas,", len(dibujos), "texturas")


def iconos(pak, objetos, escribir, imagen):
    carpeta = BEDROCK / "textures/items/mueble"
    shutil.rmtree(carpeta, ignore_errors=True)
    carpeta.mkdir(parents=True)
    atlas, definiciones = json.loads((BEDROCK / "textures/item_texture.json").read_text()), {}
    atlas["texture_data"] = {k: v for k, v in atlas["texture_data"].items() if not k.startswith("calvoscraft_mueble_")}
    menus, nombres, sin_nombre = {}, {}, 0
    for mod in ("tsadecorations", "polydecorations", "casa", "farmersdelight", "polychess", "brewery"):
        nombres |= json.loads((RAIZ / f"mod/src/main/resources/resourcepacks/servidor/data/{mod}/lang/es_es.json").read_text())

    def apuntar(id, base, modelo, uso, **mas):
        nonlocal sin_nombre
        nombre = id.replace(":", "_")
        atlas["texture_data"][f"calvoscraft_mueble_{nombre}"] = {"textures": f"textures/items/mueble/{nombre}"}
        menus[id] = f"items/mueble/{nombre}"
        dicho = mas.pop("dicho", None) or next((nombres[c] for c in (f"{q}.{id.replace(':', '.')}" for q in ("item", "block")) if c in nombres), None)
        sin_nombre += dicho is None
        definiciones.setdefault(base, []).append({"type": "definition", "model": modelo, "bedrock_identifier": f"calvoscraft:mueble_{nombre}", **({"display_name": dicho} if dicho else {}), **mas,
            "bedrock_options": {"icon": f"calvoscraft_mueble_{nombre}", "allow_offhand": True, **({"display_handheld": True} if id.endswith(("_knife", ":skillet")) else {})}, **({"components": uso} if uso else {})})

    for id, base, modelo, uso in objetos:
        if id.startswith("brewery:"):
            continue
        uso = json.loads(uso) if id.startswith("farmersdelight:") else {}
        if modelo != "null" and (plano := simple(pak, modelo, True)):
            # Los que en Java son un dibujo, tal cual.
            im = imagen(plano["textures"]["layer0"])
            for capa in ("layer1", "layer2"):
                if capa in plano["textures"]:
                    im.alpha_composite(imagen(plano["textures"][capa]))
            im.save(carpeta / f"{id.replace(':', '_')}.png", optimize=True)
            apuntar(id, base, modelo, uso)
            continue
        m = simple(pak, modelo) if modelo != "null" else None
        if not m:
            if id.startswith("farmersdelight:"):
                print("Sin icono:", id)
            continue
        q, usadas = cubos(m, 1)
        caras = []
        for clave, t in usadas.items():
            im = imagen(t)
            k = im.width / 16, im.height / 16
            suyos = [{**c, "uv": {n: {"uv": [f["uv"][0] * k[0], f["uv"][1] * k[1]], "uv_size": [f["uv_size"][0] * k[0], f["uv_size"][1] * k[1]]} for n, f in c["uv"].items() if f["material_instance"] == f"t{clave}"}} for c in q]
            caras += ver_bedrock.quads({"bones": [{"name": "todo", "pivot": [0, 0, 0], "cubes": [c for c in suyos if c["uv"]]}]}, im)
        gira = m.get("display", {}).get("gui", {}).get("rotation", (30, 225, 0))
        p = np.concatenate([esquinas(c) for c in q])
        medio, grande = (p.min(0) + p.max(0)) / 2, np.linalg.norm(p.max(0) - p.min(0))
        icono = ver_bedrock.pinta(caras, (128, 128), medio.tolist(), 126 / grande, gira[1] - 180, gira[0], None)
        if not icono.getbbox():
            continue
        icono = icono.crop(icono.getbbox())
        lienzo = Image.new("RGBA", (max(icono.size),) * 2)
        lienzo.paste(icono, ((lienzo.width - icono.width) // 2, (lienzo.height - icono.height) // 2))
        nombre = id.replace(":", "_")
        lienzo.resize((48, 48), Image.Resampling.LANCZOS).quantize(48, method=Image.Quantize.FASTOCTREE).save(carpeta / f"{nombre}.png", optimize=True)
        apuntar(id, base, modelo, uso)
    # Brewery las manda todas con el modelo de una poción; en sus datos va cuál es.
    beber = {"minecraft:consumable": {"consume_seconds": 1.6, "animation": "drink"}}
    for f in sorted((RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/item/bebida").glob("*.png")):
        shutil.copyfile(f, carpeta / f"brewery_{f.stem}.png")
        # Las que aún hay que envejecer o destilar se ven como mezcla, que es la de sin condiciones.
        clave, datos = {"mezcla": ("item.brewery.ingredient_mixture", {}), "estropeada": ("item.brewery.failed_drink_bottle", {2: "failed_drink"})}.get(f.stem, (f"drinktype.brewery.{f.stem}", {0: f"brewery:{f.stem}", 2: "finished_drink"}))
        apuntar(f"brewery:{f.stem}", "minecraft:trial_key", "minecraft:potion", beber, dicho=nombres[clave],
            **({"predicate": [{"type": "match", "property": "custom_model_data", "index": n, "value": v} for n, v in datos.items()]} if datos else {}))
    escribir(BEDROCK / "textures/item_texture.json", atlas)
    iconos_bedrock.principal()
    escribir(RAIZ / "servidor/config/Geyser-Fabric/custom_mappings/objetos_muebles.json", {"format_version": 2, "items": definiciones})
    escribir(RAIZ / "mod/src/main/resources/calvoscraft/iconos_muebles.json", menus)
    print(len(menus), "iconos,", sin_nombre, "sin nombre en español")


if __name__ == "__main__":
    principal(*sys.argv[1:])
