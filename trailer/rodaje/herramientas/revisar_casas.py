#!/usr/bin/env python3
"""Comprueba las casas (estados, apoyos, mitades) y las dibuja en isométrico en casas-lamina.png.

Uso: revisar_casas.py blocks.json cliente.jar
blocks.json es el informe del generador de datos del servidor (--reports); las texturas salen del jar.
"""
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

AQUI = Path(__file__).resolve().parent
sys.dont_write_bytecode = True
sys.path.insert(0, str(AQUI))
from proyeccion import Lienzo, vista  # noqa: E402

RAIZ = AQUI.parent
INFORME = json.loads(Path(sys.argv[1]).read_text())
JAR = zipfile.ZipFile(sys.argv[2])
PLANTAS = ("pink_tulip", "white_tulip", "allium", "oxeye_daisy", "cornflower", "peony", "azalea", "flowering_azalea")
TIERRA = ("grass_block", "dirt", "moss_block", "farmland")
LADOS = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}


def partes(estado):
    n, _, p = estado.removeprefix("minecraft:").rstrip("]").partition("[")
    return n, dict(x.split("=") for x in p.split(",") if x)


def lleno(n):
    return not any(s in n for s in ("_stairs", "_slab", "_door", "leaves", "torch", "_pane", "_fence", "water", "carpet", "farmland", "flower_pot", "wheat", "carrots")) and n not in PLANTAS and n != "lantern"


def comprobar(casa, datos):
    fallos, puesto = [], {}
    bloques = datos["bloques"]

    def hay(p):
        if p in puesto:
            return puesto[p]
        x, y, z = p
        return "grass_block" if y == -1 else "dirt" if y < -1 else "air"  # la parcela antes de la obra

    finales = {(x, y, z) for x, y, z, _ in bloques}
    if len(finales) != len(bloques):
        fallos.append("posiciones repetidas")
    for i, (x, y, z, estado) in enumerate(bloques):
        n, p = partes(estado)
        info = INFORME.get("minecraft:" + n)
        if not info:
            fallos.append(f"bloque desconocido {n}")
            continue
        for k, v in p.items():
            if v not in info.get("properties", {}).get(k, []):
                fallos.append(f"{n}: propiedad no válida {k}={v}")
        if not (0 <= x < 14 and 0 <= z < 14 and -2 <= y < datos["tam"][1]):
            fallos.append(f"fuera de la parcela {x, y, z}")
        debajo = hay((x, y - 1, z))
        if n.endswith("_door") or n == "peony":
            if p["half"] == "lower":
                sig = bloques[i + 1]
                if sig[:3] != [x, y + 1, z] or "half=upper" not in sig[3]:
                    fallos.append(f"{n} {x, y, z}: la mitad de arriba no va detrás")
                if n.endswith("_door") and not lleno(debajo):
                    fallos.append(f"puerta sin apoyo {x, y, z}")
            elif debajo != n:
                fallos.append(f"mitad de arriba sin la de abajo {x, y, z}")
        if n in PLANTAS and debajo not in TIERRA and not (n == "peony" and p["half"] == "upper"):
            fallos.append(f"{n} {x, y, z} sobre {debajo}")
        if n in ("wheat", "carrots") and debajo != "farmland":
            fallos.append(f"cultivo sin labranza {x, y, z}")
        if n == "lantern":
            apoyo = hay((x, y + 1, z)) if p["hanging"] == "true" else debajo
            if apoyo == "air" or p["hanging"] == "false" and not (lleno(apoyo) or apoyo.endswith("_fence")):
                fallos.append(f"farol sin apoyo {x, y, z} ({apoyo})")
        if n == "wall_torch":
            d = LADOS[p["facing"]]
            if not lleno(hay((x - d[0], y, z - d[2]))):
                fallos.append(f"antorcha sin pared {x, y, z}")
        if n.endswith("carpet") or n == "flower_pot" or n == "gravel":
            if debajo == "air":
                fallos.append(f"{n} {x, y, z} en el aire")
        puesto[x, y, z] = n
    for (x, y, z), n in puesto.items():  # el agua no puede derramarse
        if n == "water":
            for d in [(0, -1, 0)] + list(LADOS.values()):
                q = (x + d[0], y + d[1], z + d[2])
                v = hay(q)
                if v != "water" and not lleno(v) and v != "farmland" and not v.endswith("_slab"):
                    fallos.append(f"agua sin borde {x, y, z} hacia {q} ({v})")
    return fallos


# --- Dibujo ----------------------------------------------------------------------------------------

CACHE = {}


def textura(n, tinte=None, lado=4):
    if (n, tinte) not in CACHE:
        im = Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{n}.png"))).convert("RGBA")
        im = im.crop((0, 0, 16, 16)).resize((lado, lado), Image.BOX)
        if tinte:
            im.putdata([(r * tinte[0] // 255, g * tinte[1] // 255, b * tinte[2] // 255, a) for r, g, b, a in list(im.getdata())])
        CACHE[n, tinte] = im.load()
    return CACHE[n, tinte]


NOMBRES = {"smooth_quartz": "quartz_block_bottom", "quartz": "quartz_block_side", "quartz_pillar": "quartz_pillar_side", "pearlescent_froglight": "pearlescent_froglight_side", "grass_block": "grass_block_top",
           "snow": "snow", "farmland": "farmland_moist", "water": "water_still", "moss_block": "moss_block", "moss_carpet": "moss_block",
           "red_carpet": "red_wool", "brick": "bricks", "wheat": "wheat_stage7", "carrots": "carrots_stage3", "peony": "peony_top",
           "azalea": "azalea_side", "flowering_azalea": "flowering_azalea_side", "stripped_oak_wood": "stripped_oak_log",
           "stripped_dark_oak_wood": "stripped_dark_oak_log", "flower_pot": "flower_pot", "wall_torch": "torch", "glass_pane": "glass"}


def cajas(n, p):
    """Cajas (x0, y0, z0, x1, y1, z1) en dieciseisavos, textura y si es translúcido."""
    tinte, alfa = None, 1.0
    base = n
    for fin in ("_stairs", "_slab", "_fence"):
        if n.endswith(fin):
            base = n[: -len(fin)]
    tex = NOMBRES.get(base, base)
    if n.endswith(("_stairs", "_slab", "_fence")) and base not in NOMBRES:
        tex = base + "_planks"
    c = [(0, 0, 0, 16, 16, 16)]
    if n.endswith("_slab"):
        c = [(0, 8, 0, 16, 16, 16)] if p.get("type") == "top" else [(0, 0, 0, 16, 8, 16)]
    elif n.endswith("_stairs"):
        alto = {"north": (0, 8, 0, 16, 16, 8), "south": (0, 8, 8, 16, 16, 16), "east": (8, 8, 0, 16, 16, 16), "west": (0, 8, 0, 8, 16, 16)}
        c = [(0, 0, 0, 16, 8, 16), alto[p["facing"]]]
    elif n.endswith("_door"):
        c, tex = [(0, 0, 13, 16, 16, 16)], n + ("_bottom" if p["half"] == "lower" else "_top")
    elif n.endswith("_pane") or n.endswith("_fence"):
        g = (7, 9) if n.endswith("_pane") else (6, 10)
        alt = (0, 16) if n.endswith("_pane") else (6, 14)
        c = [(g[0], 0, g[0], g[1], 16, g[1])]
        for l, caja in (("north", (7, alt[0], 0, 9, alt[1], g[0])), ("south", (7, alt[0], g[1], 9, alt[1], 16)), ("west", (0, alt[0], 7, g[0], alt[1], 9)), ("east", (g[1], alt[0], 7, 16, alt[1], 9))):
            if p.get(l) == "true":
                c.append(caja)
        if n.endswith("_pane"):
            tex, alfa = "light_blue_stained_glass", 0.6
    elif n == "glass":
        alfa = 0.55
        tex = "light_blue_stained_glass"
    elif n == "water":
        c, tinte, alfa = [(0, 0, 0, 16, 14, 16)], (63, 118, 228), 0.62
    elif n == "lantern":
        c = [(5, 8, 5, 11, 15, 11)] if p["hanging"] == "true" else [(5, 0, 5, 11, 8, 11)]
    elif n == "wall_torch":
        c = [(7, 3, 1, 9, 13, 3)]
    elif n.endswith("carpet"):
        c = [(0, 0, 0, 16, 1, 16)]
    elif n == "flower_pot":
        c = [(5, 0, 5, 11, 6, 11)]
    elif n == "farmland":
        c = [(0, 0, 0, 16, 15, 16)]
    elif n in ("wheat", "carrots") or n in PLANTAS and "azalea" not in n:
        c = []  # van en aspa
    if n.endswith("leaves"):
        tex = n
    if n == "grass_block":
        tinte = (124, 189, 107)
    return c, tex, tinte, alfa


def caja(l, m, o, dims, tex, tinte, alfa, escala, centro, ocultas):
    x0, y0, z0, x1, y1, z1 = [v / 16 for v in dims]
    X, Y, Z = o
    for cara, ori, du, dv, k in (("up", (x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0), 1.0),
                                 ("south", (x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0), 0.82),
                                 ("east", (x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0), 0.66),
                                 ("west", (x0, y1, z0), (0, 0, z1 - z0), (0, y0 - y1, 0), 0.66),
                                 ("north", (x1, y1, z0), (x0 - x1, 0, 0), (0, y0 - y1, 0), 0.6)):
        if cara in ocultas or (m @ {"up": (0, 1, 0), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "north": (0, 0, -1)}[cara])[2] <= 0:
            continue
        px = textura(tex, tinte)
        p = (m @ (X + ori[0], Y + ori[1], Z + ori[2])) * escala
        p[:2] += centro
        u, v = (m @ du) * escala / 4, (m @ dv) * escala / 4
        for i in range(4):
            for j in range(4):
                c = px[i, j]
                if c[3] > 40:
                    l.quad(p + i * u + j * v, u, v, [q * k for q in c[:3]], alfa)


def dibujar(datos, giro, ancho=900, alto=800, escala=34):
    l = Lienzo(ancho, alto, (150, 190, 232))
    m = vista(giro, 32)
    bloques = {(x, y, z): partes(e) for x, y, z, e in datos["bloques"]}
    mundo = {(x, -1, z): ("grass_block", {}) for x in range(14) for z in range(14)}
    mundo.update(bloques)
    medio = m @ (7, 4.5, 7)
    centro = (ancho / 2 - medio[0] * escala, alto / 2 - medio[1] * escala)
    vecinos = {"up": (0, 1, 0), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "north": (0, 0, -1)}
    opaco = lambda q: q in mundo and lleno(mundo[q][0]) and mundo[q][0] != "glass"
    for (x, y, z), (n, p) in sorted(mundo.items(), key=lambda t: cajas(*t[1])[3] < 1):  # lo translúcido al final
        if y < -1 and mundo.get((x, -1, z), ("", 0))[0] != "water":
            continue
        cs, tex, tinte, alfa = cajas(n, p)
        ocultas = {c for c, d in vecinos.items() if opaco((x + d[0], y + d[1], z + d[2]))} if lleno(n) else set()
        if n == "water":
            ocultas = {"south", "east", "west", "north"}
        for c in cs:
            caja(l, m, (x, y, z), c, tex, tinte, alfa, escala, centro, ocultas)
        if not cs:
            px = textura(tex)
            for a, b in (((0.15, 0.15), (0.85, 0.85)), ((0.15, 0.85), (0.85, 0.15))):
                o = (m @ (x + a[0], y + 0.9, z + a[1])) * escala
                o[:2] += centro
                u, v = (m @ (b[0] - a[0], 0, b[1] - a[1])) * escala / 4, (m @ (0, -0.9, 0)) * escala / 4
                for i in range(4):
                    for j in range(4):
                        if px[i, j][3] > 40:
                            l.quad(o + i * u + j * v, u, v, px[i, j][:3])
    return l.imagen(2)


if __name__ == "__main__":
    nombres = ["castillo_calvo", "moderna", "tradicional", "teja", "azul"]
    hoja = Image.new("RGB", (900, 400 * len(nombres)))
    todo_bien = True
    for i, n in enumerate(nombres):
        datos = json.loads((RAIZ / "casas" / f"{n}.json").read_text())
        fallos = comprobar(n, datos)
        todo_bien &= not fallos
        print(n, len(datos["bloques"]), datos["tam"], "bien" if not fallos else fallos[:15])
        for j, giro in enumerate((35, -40)):
            hoja.paste(dibujar(datos, giro), (450 * j, 400 * i))
        ImageDraw.Draw(hoja).text((8, 400 * i + 6), f"{n}: {len(datos['bloques'])} bloques", fill=(10, 20, 40))
    hoja.save(RAIZ / "casas-lamina.png")
    sys.exit(0 if todo_bien else 1)
