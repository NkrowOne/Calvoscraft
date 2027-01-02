#!/usr/bin/env python3
"""Dibuja la tumba, la misma para Java y para Bedrock, y la coloca en el mod de tumbas y en Geyser.

  python3 generar_tumba.py [CARPETA]    con CARPETA, guarda además una imagen de muestra

Para Java escribe el modelo en el mod y su colocación, con el texto flotante, en universal-graves/models/calvoscraft.json.
Para Bedrock, el modelo y las texturas en servidor/bedrock/ y las equivalencias en custom_mappings/tumbas.json (ver Tumbas.java).
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

from generar_bedrock import separar
from modelador import Modelo, azar, liso, mezcla, por

RAIZ = Path(__file__).resolve().parent.parent
PAQUETE = RAIZ / "servidor/bedrock"
JAVA = RAIZ / "servidor/config/universal-graves/models/calvoscraft.json"
EQUIVALENCIAS = RAIZ / "servidor/config/Geyser-Fabric/custom_mappings/tumbas.json"

PIEDRA, HUECO = (134, 134, 146), (92, 92, 106)
MUSGO, TIERRA, CESPED = (98, 126, 62), (104, 74, 50), (106, 146, 66)
ORO, ORO2, APAGADO = (246, 194, 62), (190, 128, 30), (112, 110, 116)
CERA, ROJO, SECO = (236, 226, 204), (206, 52, 58), (132, 108, 74)

# Lo grabado en la losa, visto de frente. Un píxel mide medio píxel de Minecraft.
CORONA = ("O...O...O", "OO.OOO.OO", "OOOOOOOOO", "OOOOOOOOO", "ooooooooo")
DEP = ("##..###.##.", "#.#.#...#.#", "#.#.##..##.", "#.#.#...#..", "##..###.#..")
GRIETA = {(3, 0), (3, 1), (4, 2), (4, 3), (5, 4), (4, 5), (3, 6), (3, 7), (2, 8), (5, 5), (6, 6), (7, 6), (8, 7)}


#: Dónde va cada vela y hasta qué altura llega. Las llamas que tiemblan y las chispas las pone Tumbas.java, con estas mismas medidas.
VELAS = (4, -2.2, 4.6), (2.4, -0.4, 3.4), (2.1, -3.9, 2.9)


class Tumba(Modelo):
    """Un modelo que, además de ir al paquete de Java, se queda aquí para pasarlo a Bedrock."""

    def _imagen(self, im, ruta):
        super()._imagen(im, ruta)
        self.imagen = im

    def _modelo(self, ruta, modelo):
        super()._modelo(ruta, modelo)
        self.elementos = modelo["elements"]


def piedra(p):
    """Losa con vetas, canto gastado y musgo que sube desde el suelo."""
    c = por(PIEDRA, 0.92 + 0.14 * azar(p.cara, round(p.x), round(p.y)) + 0.05 * azar(p.x, p.y, p.z, p.cara))
    if p.cara == "up":
        c = por(c, 1.12)
    elif p.j == 0:
        c = por(c, 1.1)
    elif p.j == p.h - 1 or p.i in (0, p.w - 1):
        c = por(c, 0.86)
    verde = (4.6 - p.y) / 4.6 + 0.55 * azar("musgo", p.cara, round(p.lado * 0.8), round(p.y * 0.7)) - 0.35
    return mezcla(c, por(MUSGO, 0.85 + 0.3 * azar(p.x, p.y, p.z)), 0.85 if verde > 0.42 else 0)


def tierra(p):
    c = por(TIERRA, 0.84 + 0.32 * azar(p.cara, round(p.x, 1), round(p.y, 1), round(p.z, 1)))
    if p.cara == "up" and azar("hierba", round(p.x * 0.8), round(p.z * 0.8)) > 0.72:
        c = por(CESPED, 0.85 + 0.3 * azar(p.x, p.z))
    return c


def lapida(viva):
    """La cara de delante, con la corona y las letras grabadas."""
    def f(p):
        c = por(HUECO, 0.95 + 0.1 * azar(p.i, p.j))
        if p.j == 0 or p.i == 0:
            c = por(c, 0.78)
        elif p.j == p.h - 1 or p.i == p.w - 1:
            c = por(c, 1.22)
        x, y = p.i - (p.w - 9) // 2, p.j - 2
        if 0 <= y < 5 and 0 <= x < 9 and CORONA[y][x] != ".":
            alto = CORONA[y][x] == "O"
            c = (ORO if alto else ORO2) if viva else por(APAGADO, 1.05 if alto else 0.8)
        x, y = p.i - (p.w - 11) // 2, p.j - 9
        if 0 <= y < 5 and 0 <= x < 11 and DEP[y][x] == "#":
            c = (222, 220, 228) if viva else (152, 150, 160)
        if not viva and (p.i - 4, p.j - 3) in GRIETA:
            c = (44, 42, 52)
        return c
    return f


def llama(p):
    return ((255, 250, 214), (255, 226, 120), (250, 168, 52), (228, 104, 34))[min(3, abs(p.j - p.h + 2))]


def flor(petalo, centro):
    """Flor plana, para cruzar dos láminas."""
    def f(p):
        x, y = p.i - p.w // 2, p.j
        if y < 5:
            d = abs(x) + abs(y - 2)
            return centro if d == 0 else por(petalo, 1.08 - 0.12 * d) if d <= 2 else (0, 0, 0, 0)
        if x == 0 or (y == 7 and x in (1, 2)) or (y == 8 and x == -1):
            return por(CESPED, 0.8) if petalo != SECO else por(SECO, 0.7)
        return (0, 0, 0, 0)
    return f


def tumba(viva):
    m = Tumba("tumba" if viva else "tumba_abierta", (0, 8, 0), detalle=2)
    # La tierra removida, con su borde de piedras.
    m.caja(-6, 0, -7, 6, 1, 3, tierra)
    m.caja(-5, 1, -6, 5, 1.9, 3, tierra)
    for n, (x, z) in enumerate([(-7, -7.4), (-7.2, -4.2), (-7, -1), (5.4, -7.2), (5.6, -3.8), (5.4, -0.6), (-3.8, -7.8), (-0.4, -7.6), (2.6, -7.8)]):
        a = 1.5 + azar("ancho", n) * 0.8
        m.caja(x, 0, z, x + a, 1.2 + azar("alto", n), min(z + a + 0.4, 8), liso(por(PIEDRA, 0.78 + 0.3 * azar("tono", n)), 0.08))
    # La losa: pie, cuerpo y remate redondeado.
    m.caja(-6.5, 0, 3, 6.5, 2.5, 8, piedra)
    m.caja(-5, 2.5, 4, 5, 12, 7, piedra)
    m.caja(-4.5, 12, 4, 4.5, 13, 7, piedra)
    m.caja(-3.5, 13, 4, 3.5, 14, 7, piedra)
    m.caja(-2, 14, 4, 2, 14.5, 7, piedra)
    m.caja(-4, 3.5, 3.9, 4, 11.5, 4, lapida(viva), caras=("north",))
    # Tres velas, encendidas mientras la tumba solo se abre a su dueño.
    for n, (x, z, alto) in enumerate(VELAS):
        m.caja(x - 0.75, 1.9, z - 0.75, x + 0.75, alto, z + 0.75, liso(CERA if viva else por(CERA, 0.72), 0.05), detalle=3)
        m.caja(x - 0.15, alto, z - 0.15, x + 0.15, alto + 0.5, z + 0.15, (52, 44, 44))
        if viva:
            m.caja(x - 0.5, alto + 0.35, z - 0.5, x + 0.5, alto + 2.1, z + 0.5, llama, luz=15, pix=(2, 4, 2))
    # Flores al otro lado.
    for n, (x, z, c) in enumerate(((-3.9, 0.4, ROJO), (-1.9, -2, (242, 240, 246)), (-4, -3.6, (164, 108, 222)))):
        dibujo = flor(c, ORO) if viva else flor(SECO, por(SECO, 0.6))
        for giro in (45, -45):
            m.caja(x - 1.25, 1.9, z, x + 1.25, 6.3, z, dibujo, giro=(0, giro, 0), centro=(x, 0, z), caras=("north", "south"), pix=(5, 10, 1))
    m.escribir("tumba")
    return m


def calavera(lado):
    """La de la tumba sin protección, en el mismo sitio que en Java (ver colocacion) y con el dibujo del esqueleto del propio Bedrock."""
    mide = 8 * 0.56
    cara = lambda u, v: {"uv": [u * lado / 64, v * lado / 32], "uv_size": [8 * lado / 64, 8 * lado / 32], "material_instance": "craneo"}
    return {"origin": [-mide / 2, 14.2, 5.4 - mide / 2], "size": [mide] * 3, "pivot": [0, 14.2, 5.4], "rotation": [-5, 9, -5],
            "uv": {"north": cara(8, 8), "east": cara(0, 8), "south": cara(24, 8), "west": cara(16, 8), "up": cara(8, 0), "down": cara(16, 0)}}


def geometria(m, vuelta):
    """De elementos de Java a cubos de Bedrock, donde la x va al revés. Todo cuelga de un hueso, que es el que gira."""
    r = lambda v: round(v, 3) + 0.0
    lado = m.imagen.width
    cubos = []
    for e in m.elementos:
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        caras = {}
        for cara, dato in e["faces"].items():
            u0, v0, u1, v1 = (v * lado / 16 for v in dato["uv"])
            if cara in ("up", "down"):
                u0, v0, u1, v1 = u1, v1, u0, v0
            caras[cara] = {"uv": [r(u0), r(v0)], "uv_size": [r(u1 - u0), r(v1 - v0)]}
            if e.get("light_emission"):
                caras[cara]["material_instance"] = "llama"
        c = {"origin": [r(8 - x1), r(y0), r(z0 - 8)], "size": [r(x1 - x0), r(y1 - y0), r(z1 - z0)], "uv": caras}
        if "rotation" in e:
            g = e["rotation"]
            c["pivot"] = [r(8 - g["origin"][0]), r(g["origin"][1]), r(g["origin"][2] - 8)]
            c["rotation"] = [r(-g["x"]), r(-g["y"]), r(g["z"])]
        cubos.append(separar(c))
    if m.nombre == "tumba_abierta":
        cubos.append(calavera(lado))
    # El modelo mira al norte y la vuelta 0 del juego es el sur; las vueltas van hacia la derecha, vistas desde arriba.
    giro = (180 + vuelta * 22.5) % 360
    return {
        "description": {"identifier": f"geometry.calvoscraft.{m.nombre}_{vuelta}", "texture_width": lado, "texture_height": lado,
                        "visible_bounds_width": 2, "visible_bounds_height": 2, "visible_bounds_offset": [0, 0.5, 0]},
        "bones": [{"name": "tumba", "pivot": [0, 0, 0], "rotation": [0, giro if giro <= 180 else giro - 360, 0], "cubes": cubos}],
    }


def escribir(ruta, dato):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(dato, separators=(",", ":"), ensure_ascii=False) + "\n")


def disfraces():
    """Estados de bloques que nadie puede conseguir ni salen en el mundo, uno por vuelta y tipo. El mismo orden que en Tumbas.java."""
    lados = ("north", "east", "south", "west", "up", "down")
    for bloque in ("repeating_command_block", "chain_command_block", "command_block"):
        for condicional in ("true", "false"):
            for lado in lados:
                yield f"minecraft:{bloque}", f"conditional={condicional},facing={lado}"


# --- Java -------------------------------------------------------------------------------------

def cuaternion(x=0, y=0, z=0):
    """Primero la vuelta en z, luego en x y al final en y, en grados."""
    (sx, cx), (sy, cy), (sz, cz) = ((math.sin(math.radians(v) / 2), math.cos(math.radians(v) / 2)) for v in (x, y, z))
    return [round(v, 6) for v in (cy * sx * cz + sy * cx * sz, sy * cx * cz - cy * sx * sz, cy * cx * sz - sy * sx * cz, cy * cx * cz + sy * sx * sz)]


def pieza(tipo, sitio, tam, etiquetas, giro=(0, 0, 0), mira="fixed", **mas):
    """sitio: en 1/16 de bloque desde el centro del suelo; la z crece hacia delante de la tumba."""
    x, y, z = sitio
    return {
        "type": tipo, **mas,
        "transformation": {"translation": [round(x / 16, 4), round(y / 16 - 0.5, 4), round(z / 16, 4)], "left_rotation": cuaternion(*giro), "scale": [tam] * 3, "right_rotation": [0.0, 0.0, 0.0, 1.0]},
        "billboard": mira, "view_range": 1.0, "shadow_radius": 0.0, "shadow_strength": 0.0, "culling": [2.0, 2.0], "glow_color": -1,
        "tags": [f"graves:{e}" for e in etiquetas], "rotate_position": True, "rotate_yaw": True, "position": [0.0, 0.0, 0.0],
    }


def colocacion():
    """La tumba de Java: la lápida, la cabeza encima, dos objetos del jugador y el texto, que también es el de Bedrock."""
    objeto = {"item_model_transformation": "FIXED"}
    lapida = lambda n: {"item_model_transformation": "NONE", "display_item": {"id": "minecraft:paper", "count": 1, "components": {"minecraft:item_model": f"calvoscraft:tumba/{n}"}}}
    cabeza = dict(sitio=(0, 16.4, -5.4), tam=0.56, giro=(-5, 9, -5))
    texto = lambda lineas, etiquetas: pieza("TEXT", (0, 21.4, 0), 0.6, etiquetas, mira="center", text=lineas, text_width=9999, text_background=-1, text_opacity=-1, text_shadow=True, text_see_through=False, text_default_background=True, text_alignment="center", brightness={"block": 15, "sky": 15})
    nombre = "<gold>Tumba de <yellow>${player}"
    return {"format": 0, "tick_time": 20, "elements": [
        pieza("ITEM", (0, 8, 0), 1.0, ["if_protected"], **lapida("tumba")),
        pieza("ITEM", (0, 8, 0), 1.0, ["if_unprotected"], **lapida("tumba_abierta")),
        pieza("ITEM", etiquetas=["if_protected", "player_head"], display_item="minecraft:player_head", **cabeza, **objeto),
        pieza("ITEM", etiquetas=["if_unprotected"], display_item="minecraft:skeleton_skull", **cabeza, **objeto),
        # Uno apoyado en la losa y otro sobre la tierra.
        pieza("ITEM", (5.35, 5.9, -5.4), 0.42, ["item"], giro=(0, 90, 10), **objeto),
        pieza("ITEM", (-1.2, 2.1, 4.7), 0.3, ["item"], giro=(-90, 20, 0), **objeto),
        texto([
            nombre, "<gray>Objetos: <white>${item_count}</white>  Experiencia: <white>${xp}",
            {"text": "<aqua>Protegida: <white>${protection_time}", "tags": ["graves:if_protected", "graves:has_protection_timer"]},
            {"text": "<red>Sin protección: puedes abrirla", "tags": ["graves:if_unprotected"]},
            {"text": "<red>Desaparecerá en <white>${break_time}", "tags": ["graves:has_breaking_timer"]},
        ], ["if_not_visual"]),
        texto(["${text_1}", "${text_2}", "${text_3}", "${text_4}"], ["if_player_made", "if_visual"]),
        texto([nombre], ["if_visual", "if_not_player_made"]),
    ]}


# --- Muestra -----------------------------------------------------------------------------------

def muestra(modelos, archivo, vueltas=(0,), tam=900):
    """Dibujo de comprobación, hecho con la misma geometría de Bedrock que se entrega."""
    import numpy as np

    def giro(rx, ry, rz):
        a, b, c = (math.radians(v) for v in (-rx, -ry, rz))
        x = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
        y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
        z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
        return z @ y @ x

    # Cámara delante de la vuelta 0, que mira al sur, un poco a la derecha y desde arriba.
    az, el = math.radians(28), math.radians(24)
    ver = np.array([[1, 0, 0], [0, math.cos(el), -math.sin(el)], [0, math.sin(el), math.cos(el)]]) @ np.array([[math.cos(az), 0, -math.sin(az)], [0, 1, 0], [math.sin(az), 0, math.cos(az)]])
    SOMBRA = {"up": 1, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6}
    hoja = Image.new("RGB", (tam * len(modelos) * len(vueltas), tam), (126, 168, 222))
    for n, (m, v) in enumerate((m, v) for m in modelos for v in vueltas):
        geo = geometria(m, v)
        hueso = giro(*geo["bones"][0]["rotation"])
        tex = np.asarray(m.imagen.convert("RGBA")).astype(float)
        color = np.zeros((tam, tam, 3)) + (126, 168, 222)
        fondo = np.full((tam, tam), -1e9)
        suelo = np.array([[[*por(CESPED, 0.82 + 0.25 * azar("s", i, j)), 255] for i in range(48)] for j in range(48)])
        caras = [(np.array([(-24.0, 0, -24), (24, 0, -24), (24, 0, 24), (-24, 0, 24)]), suelo, (0, 0, 48, 48), 1, False)]
        for c in geo["bones"][0]["cubes"]:
            (x, y, z), (w, h, d) = c["origin"], c["size"]
            # En Bedrock la x crece hacia el oeste: se pasa a la del mundo.
            X0, X1, Y0, Y1, Z0, Z1 = -(x + w), -x, y, y + h, z, z + d
            R = giro(*c.get("rotation", (0, 0, 0)))
            o = np.array(c.get("pivot", (0, 0, 0)), float) * (-1, 1, 1)
            esquinas = {
                "north": [(X1, Y1, Z0), (X0, Y1, Z0), (X0, Y0, Z0), (X1, Y0, Z0)], "south": [(X0, Y1, Z1), (X1, Y1, Z1), (X1, Y0, Z1), (X0, Y0, Z1)],
                "east": [(X1, Y1, Z1), (X1, Y1, Z0), (X1, Y0, Z0), (X1, Y0, Z1)], "west": [(X0, Y1, Z0), (X0, Y1, Z1), (X0, Y0, Z1), (X0, Y0, Z0)],
                "up": [(X1, Y1, Z1), (X0, Y1, Z1), (X0, Y1, Z0), (X1, Y1, Z0)], "down": [(X1, Y0, Z0), (X0, Y0, Z0), (X0, Y0, Z1), (X1, Y0, Z1)],
            }
            for cara, uv in c["uv"].items():
                q = (np.array(esquinas[cara], float) - o) @ R.T + o
                caras.append((q @ hueso.T, tex, (*uv["uv"], *uv["uv_size"]), 1 if "material_instance" in uv else SOMBRA[cara], w == 0 or d == 0))
        for q, t, (u, vv, du, dv), luz, plana in caras:
            p = (q - (0, 6.5, 0)) @ ver.T
            esc = tam / 27
            s = np.stack([p[:, 0] * esc + tam / 2, tam / 2 - p[:, 1] * esc], 1)
            A = np.stack([s[1] - s[0], s[3] - s[0]], 1)
            if abs(np.linalg.det(A)) < 1e-6:
                continue
            x0, y0 = np.maximum(np.floor(s.min(0)).astype(int), 0)
            x1, y1 = np.minimum(np.ceil(s.max(0)).astype(int) + 1, tam)
            if x0 >= x1 or y0 >= y1:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
            ab = np.linalg.inv(A) @ np.stack([gx.ravel() - s[0, 0], gy.ravel() - s[0, 1]])
            a, b = ab.reshape(2, *gx.shape)
            z = p[0, 2] + a * (p[1, 2] - p[0, 2]) + b * (p[3, 2] - p[0, 2])
            dentro = (a >= 0) & (a < 1) & (b >= 0) & (b < 1) & (z > fondo[y0:y1, x0:x1])
            tx = np.clip(np.floor(u + a * du + (-1e-6 if du < 0 else 0)).astype(int), 0, t.shape[1] - 1)
            ty = np.clip(np.floor(vv + b * dv + (-1e-6 if dv < 0 else 0)).astype(int), 0, t.shape[0] - 1)
            texel = t[ty, tx]
            dentro &= texel[..., 3] > 127
            color[y0:y1, x0:x1][dentro] = texel[..., :3][dentro] * luz
            fondo[y0:y1, x0:x1][dentro] = z[dentro]
        hoja.paste(Image.fromarray(color.clip(0, 255).astype("uint8")), (n * tam, 0))
    hoja.save(archivo)


# --- El montículo de su ventana ------------------------------------------------------------------

def loma():
    """El trozo de prado en el que se ve la tumba en su ventana (cliente/TumbaPropia.java): de noche y desde la misma altura que la tarima de las demás (auras.py)."""
    import random

    import numpy as np

    from retrato_ivy import Foto

    f, azares = Foto(900, 50, -99, 0, math.radians(-11.5)), random.Random(11)
    liso_ = lambda c, k=1.0: np.array([[[*(min(255, v * k) for v in c), 255]]], float)
    todo = (0, 0, 1, 1)
    hierba, tierra_, senda, roca = (74, 112, 74), (84, 64, 58), (98, 78, 66), (112, 114, 130)
    borde = lambda a: 21 - 1.1 * math.sin(3 * a + 0.7) - 0.8 * math.sin(7 * a) - 0.5 * math.sin(13 * a + 2)
    dentro = lambda x, z: math.hypot(x + 0.5, z + 0.5) <= borde(math.atan2(z + 0.5, x + 0.5))
    alto = lambda x, z: 3.2 + 0.9 * max(0, 1 - math.hypot(x, z) / 15)
    for x in range(-23, 23):
        for z in range(-23, 23):
            if not dentro(x, z):
                continue
            y, lejos = alto(x, z), math.hypot(x + 0.5, z + 0.5)
            q = azares.uniform(0.86, 1.1) * (0.9 if azar("mata", x // 3, z // 3) > 0.6 else 1)
            pisado = abs(x + 0.5 + 1.2 * math.sin(z / 4)) < 3.2 + azares.uniform(-0.8, 0.8) and z < -6
            color = mezcla(hierba, senda, 0.75) if pisado else hierba
            f.cara("up", (x, 0, z), (x + 1, y, z + 1), liso_(color, q), todo)
            f.cara("north", (x, y - 0.6, z), (x + 1, y, z + 1), liso_(color, 1.1 * q), todo)  # El escalón con la de delante, que es más baja.
            if z < 0 and not dentro(x, z - 1):
                # El canto: césped que asoma, tierra y alguna piedra.
                cuelga = 0.9 + azares.choice((0, 0.5, 1.0))
                f.cara("north", (x, y - cuelga, z), (x + 1, y, z + 1), liso_(hierba, 0.66 * q), todo)
                for k in range(7):
                    y1 = y - cuelga - k * 0.62
                    c = roca if azar("roca", x // 2, k // 2) > 0.86 else tierra_
                    f.cara("north", (x, y1 - 0.62, z + 0.12 * k), (x + 1, y1, z + 1), liso_(c, azares.uniform(0.7, 0.92) * (1 - 0.055 * k)), todo)
            elif not pisado and lejos > 9 and azares.random() < 0.34:
                h, dx, dz = azares.uniform(0.8, 2.1), azares.random() * 0.7, azares.random() * 0.7
                f.cara("north", (x + dx, y, z + dz), (x + dx + 0.34, y + h, z + dz), liso_(hierba, azares.uniform(0.95, 1.3)), todo)
    for x, z, c in ((-15, -6, (222, 226, 244)), (-12.6, -9.4, (214, 92, 104)), (13.2, -8.6, (222, 226, 244)), (16, -3.6, (176, 138, 232)), (10.4, -12.4, (214, 92, 104)), (-17.4, 0.6, (176, 138, 232))):
        y = alto(x, z)
        f.cara("north", (x - 0.16, y, z), (x + 0.16, y + 1.5, z), liso_(hierba, 1.05), todo)
        for dx, dy in ((0, 0), (-0.62, 0), (0.62, 0), (0, 0.62), (0, -0.62)):
            f.cara("north", (x + dx - 0.31, y + 1.8 + dy - 0.31, z - 0.05), (x + dx + 0.31, y + 1.8 + dy + 0.31, z), liso_((246, 206, 96) if dx == dy == 0 else c), todo)
    im = f.revelar()
    im = im.crop(im.getbbox())
    im = im.resize((640, round(640 * im.height / im.width)), Image.Resampling.LANCZOS)
    sitio = RAIZ / "mod/src/main/resources/assets/calvoscraft/textures/gui/escena"
    im.save(sitio / "loma.png", optimize=True)
    (sitio / "loma.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    print("loma", im.size)
    return im


def principal():
    loma()
    modelos = [tumba(True), tumba(False)]
    texturas = PAQUETE / "textures/blocks/tumba"
    texturas.mkdir(parents=True, exist_ok=True)
    for m in modelos:
        m.imagen.save(texturas / f"{m.nombre}.png", optimize=True)
        escribir(PAQUETE / f"models/blocks/{m.nombre}.geo.json", {"format_version": "1.16.0", "minecraft:geometry": [geometria(m, v) for v in range(16)]})
    terreno = PAQUETE / "textures/terrain_texture.json"
    dato = json.loads(terreno.read_text()) if terreno.exists() else {"resource_pack_name": "calvoscraft", "texture_name": "atlas.terrain", "padding": 8, "num_mip_levels": 4, "texture_data": {}}
    dato["texture_data"].update({f"calvoscraft_{m.nombre}": {"textures": f"textures/blocks/tumba/{m.nombre}"} for m in modelos})
    dato["texture_data"]["calvoscraft_craneo"] = {"textures": "textures/entity/skeleton/skeleton"}
    terreno.write_text(json.dumps(dato, indent=1) + "\n")
    bloques = {}
    for n, (bloque, estado) in enumerate(disfraces()):
        if n == 32:
            break
        m, vuelta = modelos[n // 16], n % 16
        material = lambda **k: {"texture": f"calvoscraft_{m.nombre}", "render_method": "alpha_test", **k}
        b = bloques.setdefault(bloque, {"name": f"tumba_{len(bloques)}", "included_in_creative_inventory": False, "only_override_states": True, "state_overrides": {}})
        b["state_overrides"][estado] = {
            "display_name": "Tumba",
            "geometry": f"geometry.calvoscraft.{m.nombre}_{vuelta}",
            "material_instances": {"*": material(face_dimming=True, ambient_occlusion=False), "llama": material(face_dimming=False, ambient_occlusion=False)}
            | ({"craneo": {**material(face_dimming=True, ambient_occlusion=False), "texture": "calvoscraft_craneo"}} if n // 16 else {}),
            "light_emission": 0 if n // 16 else 9,
            "light_dampening": 0,
            "interactable": True,
        }
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    JAVA.write_text(json.dumps(colocacion(), indent=2, ensure_ascii=False) + "\n")
    escribir(EQUIVALENCIAS, {"format_version": 1, "blocks": bloques})
    if len(sys.argv) > 1:
        muestra(modelos, Path(sys.argv[1]) / "tumba.png")


if __name__ == "__main__":
    principal()
