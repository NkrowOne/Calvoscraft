#!/usr/bin/env python3
"""Rótulos de los comercios: cada uno, con la letra, la forma y la figura de su oficio. Lo que dicen está en ciudad/oficios.py.

  python3 generar_rotulos.py [imagen de muestra]

Un rótulo son planchas macizas: delante, una lámina recortada con el dibujo; alrededor, un canto liso que sigue su silueta. No repetir el dibujo por detrás para darle grosor: de lado se ven los huecos y se pinta varias veces lo mismo.
Las figuras son cajas de colores de una sola paleta. Las medidas van en bloques desde el centro; el modelo llena siempre los 3 bloques que admite el juego y quien lo coloca lo amplía (`escala()`).
Límites, por la memoria y la gráfica: un millón de puntos entre todos y 600 rectángulos cada uno; 250 lo que gira.
"""
import json
import math
import random
import shutil
import sys
from collections import Counter
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

RAIZ = Path(__file__).resolve().parent
sys.path.insert(0, str(RAIZ / "ciudad"))
import esculpir_calle  # noqa: E402
from escultor import giro  # noqa: E402
from liso import NORMAL, girar, vueltas  # noqa: E402
from oficios import COMERCIOS  # noqa: E402

RES = RAIZ.parent / "mod/src/main/resources/assets/calvoscraft"
LETRAS = RAIZ / "letras/oficios"
LOGO = RAIZ.parent / "assets/calvos-logo-limpio.png"
FINO = 4  # cuánto más grande se dibuja
CARAS = 600  # rectángulos de cada rótulo, como mucho
CREMA, NEGRO, ORO, BLANCO = (250, 238, 210), (24, 20, 22), (232, 180, 70), (248, 248, 244)

# --- La paleta de las figuras -----------------------------------------------------------------------------------
PALETA = {
    "blanco": (246, 246, 240), "crema": (250, 232, 190), "gris": (150, 156, 168), "plata": (206, 212, 222), "hierro": (96, 102, 114), "negro": (34, 32, 40), "carbon": (58, 58, 70),
    "rojo": (206, 48, 44), "granate": (134, 28, 34), "naranja": (240, 136, 40), "amarillo": (252, 206, 64), "oro": (240, 186, 58), "bronce": (176, 118, 36), "verde": (86, 162, 62), "bosque": (38, 96, 56),
    "lima": (156, 206, 72), "cian": (58, 188, 206), "azul": (52, 104, 200), "marino": (28, 48, 104), "morado": (118, 66, 176), "rosa": (242, 130, 172), "magenta": (208, 62, 150),
    "madera": (150, 100, 58), "nogal": (92, 58, 36), "pan": (222, 150, 74), "tostado": (180, 106, 46), "carne": (108, 62, 40), "salmon": (250, 142, 98), "cafe": (70, 42, 28), "piel": (240, 192, 160), "agua": (150, 214, 236), "hoja": (62, 132, 58),
}
COLORES = list(PALETA)


def paleta():
    im = Image.new("RGB", (16, 16))
    for i, c in enumerate(PALETA.values()):
        for p in range(4):
            im.putpixel((i % 8 * 2 + p % 2, i // 8 * 2 + p // 2), c)
    f = RES / "textures/item/rotulo/paleta.png"
    f.parent.mkdir(parents=True, exist_ok=True)
    im.save(f, optimize=True)


class Figura:
    """Cajas en puntos, con el centro en (0, 0), `y` hacia arriba y `z` hacia quien mira."""

    def __init__(self):
        self.cajas = []

    def caja(self, x0, y0, x1, y1, z0, z1, color, giro=None, sin=()):
        self.cajas.append(((x0, y0, z0), (x1, y1, z1), color, giro, sin))
        return self

    def disco(self, cx, cy, radio, z0, z1, color, ry=None):
        """Círculo de pie, a franjas."""
        ry = ry or radio
        filas = [round(2 * radio * math.sqrt(max(0, 1 - ((j + 0.5 - ry) / ry) ** 2))) / 2 for j in range(round(2 * ry))]
        j = 0
        while j < len(filas):
            k = j
            while k < len(filas) and filas[k] == filas[j]:
                k += 1
            self.caja(cx - filas[j], cy - ry + j, cx + filas[j], cy - ry + k, z0, z1, color)
            j = k
        return self

    def tarta(self, cy0, cy1, radio, color, cx=0, cz=0):
        """Cilindro tumbado en el suelo: dos cajas cruzadas, para verlo de lado."""
        a = radio * 0.72
        self.caja(cx - radio, cy0, cx + radio, cy1, cz - a, cz + a, color)
        return self.caja(cx - a, cy0, cx + a, cy1, cz - radio, cz + radio, color)

    def elementos(self, escala, cx, cy, cz, espalda=True):
        """`escala`: unidades del modelo por punto; el centro, en unidades."""
        salen = []
        p = lambda q: [round(8 + q[0] * escala + cx, 3), round(8 + q[1] * escala + cy, 3), round(8 + q[2] * escala + cz, 3)]
        for a, b_, color, giro, sin in self.cajas:
            i = COLORES.index(color)
            uv = [i % 8 * 2 + 0.5, i // 8 * 2 + 0.5, i % 8 * 2 + 1.5, i // 8 * 2 + 1.5]
            caras = [c for c in ("south", "north", "east", "west", "up", "down") if c not in sin and (espalda or c != "north")]
            e = {"from": p(a), "to": p(b_), "faces": {c: {"uv": uv, "texture": "#p"} for c in caras}}
            if giro:
                eje, angulo, origen = giro
                e["rotation"] = {"axis": eje, "angle": angulo, "origin": p(origen)}
            salen.append(e)
        return salen


def media_vuelta(e):
    """Un cubo del modelo, visto por detrás."""
    otra = {"north": "south", "south": "north", "east": "west", "west": "east"}
    caras = {otra.get(c, c): f if c in otra else {**f, "rotation": (f.get("rotation", 0) + 180) % 360} for c, f in e["faces"].items()}
    (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
    return {**e, "from": [16 - x1, y0, 16 - z1], "to": [16 - x0, y1, 16 - z0], "faces": caras}


def modelo_ajeno(ruta, escala, cx, cy, cz, rol=0, tex=None, letra="", vuelta=False):
    """Un modelo ya hecho, dentro de otro. `rol`: cuánto se inclina; `vuelta`: si enseña la espalda."""
    m = json.loads((RES / f"models/item/{ruta}.json").read_text())
    claves = {k: f"{letra}{k}" for k in m["textures"] if k != "particle"}
    tex.update({claves[k]: v for k, v in m["textures"].items() if k in claves})
    salen = []
    for e in m["elements"]:
        if "rotation" in e:  # ya venía girada: se suman los giros alrededor de su centro
            g, medio = girar(e["rotation"]), (np.array(e["from"]) + e["to"]) / 2
            o, a = np.array(e["rotation"]["origin"], float), giro(0, 180) if vuelta else np.eye(3)
            centro = np.array((8 + cx, 8 + cy, 8 + cz)) + giro(0, 0, rol) @ a @ (o + g @ (medio - o) - 8) * escala
            g, mitad = giro(0, 0, rol) @ a @ g, (np.array(e["to"]) - e["from"]) / 2 * escala
            caras = {c: {**f, "texture": "#" + claves[f["texture"][1:]]} for c, f in e["faces"].items() if (g @ NORMAL[c])[2] > -0.99}
            if caras:
                salen.append({**e, "from": [round(float(v), 3) for v in centro - mitad], "to": [round(float(v), 3) for v in centro + mitad], "rotation": {"origin": [round(float(v), 3) for v in centro], **vueltas(g)}, "faces": caras})
            continue
        if vuelta:
            e = media_vuelta(e)
        p = lambda q: [round(8 + (q[0] - 8) * escala + cx, 3), round(8 + (q[1] - 8) * escala + cy, 3), round(8 + (q[2] - 8) * escala + cz, 3)]
        n = {"from": p(e["from"]), "to": p(e["to"]), "faces": {c: {**f, "texture": "#" + claves[f["texture"][1:]]} for c, f in e["faces"].items() if c != "north"}}  # la espalda queda contra la pared
        if not n["faces"]:
            continue
        if e.get("shade") is False:
            n["shade"] = False
        if rol:
            n["rotation"] = {"axis": "z", "angle": rol, "origin": [round(8 + cx, 3), round(8 + cy, 3), 8]}
        salen.append(n)
    return salen


# --- Dibujar ----------------------------------------------------------------------------------------------------
def bisel(im, luz=70, sombra=70, k=5):
    """Canto iluminado arriba a la izquierda y oscuro abajo a la derecha."""
    a = im.getchannel("A")
    claro = ImageChops.subtract(a, ImageChops.offset(a, k, k)).point(lambda v: v * luz // 255)
    oscuro = ImageChops.subtract(a, ImageChops.offset(a, -k, -k)).point(lambda v: v * sombra // 255)
    for m, c in ((claro, (255, 255, 255)), (oscuro, (0, 0, 0))):
        capa = Image.new("RGBA", im.size, c + (0,))
        capa.putalpha(m)
        im = Image.alpha_composite(im, capa)
    im.putalpha(a)
    return im


def contornos(im):
    """Los bordes de lo dibujado, huecos incluidos: listas cerradas de esquinas, con lo pintado a la derecha según se avanza."""
    a, (w, h) = im.getchannel("A").load(), im.size
    hay = lambda x, y: 0 <= x < w and 0 <= y < h and a[x, y] > 0
    sale = {}
    for y in range(h):
        for x in range(w):
            if hay(x, y):
                for fuera, p, q in (((x, y - 1), (x, y), (x + 1, y)), ((x + 1, y), (x + 1, y), (x + 1, y + 1)), ((x, y + 1), (x + 1, y + 1), (x, y + 1)), ((x - 1, y), (x, y + 1), (x, y))):
                    if not hay(*fuera):
                        sale.setdefault(p, []).append(q)
    lista = []
    while sale:
        p = primero = next(iter(sale))
        dx, dy, vuelta = 0, 0, []
        while True:
            # Donde dos puntos solo se tocan por la esquina, cada uno con su borde.
            q = min(sale[p], key=lambda q: (q[0] - p[0], q[1] - p[1]) != (-dy, dx))
            sale[p].remove(q)
            if not sale[p]:
                del sale[p]
            if (q[0] - p[0], q[1] - p[1]) != (dx, dy):
                vuelta.append(p)
            dx, dy, p = q[0] - p[0], q[1] - p[1], q
            if p == primero:
                break
        lista.append(vuelta)
    return lista


def simplifica(v, tolerancia, asoma=0.25):
    """Con las menos rectas posibles, siempre por dentro: lo pintado puede sobresalir `tolerancia` puntos; el canto, como mucho `asoma`, porque se vería de frente."""
    def con_inicio(v):
        n = len(v) - 1
        mejor = [(0, 0, 0)] + [None] * n  # rectas, lo que se separan y de dónde vienen
        for j in range(1, n + 1):
            (xj, yj), fallos = v[j], 0
            for i in range(j - 1, -1, -1):
                (xi, yi) = v[i]
                dx, dy = xj - xi, yj - yi
                largo = math.hypot(dx, dy)
                lado = [(dx * (y - yi) - dy * (x - xi)) / largo for x, y in v[i + 1:j]] if largo else [9]
                fuera, dentro = max((-q for q in lado), default=0), max(lado, default=0)
                if fuera > tolerancia or dentro > asoma:
                    fallos += 1
                    if fallos > 12:
                        break
                    continue
                q = (mejor[i][0] + 1, mejor[i][1] + max(fuera, dentro), i)
                if mejor[j] is None or q < mejor[j]:
                    mejor[j] = q
        camino, j = [], n
        while j:
            j = mejor[j][2]
            camino.append(v[j])
        return mejor[n][:2], camino[::-1]
    return min((con_inicio(v[i:] + v[:i + 1]) for i in range(min(4, len(v)))), key=lambda q: q[0])[1]


def arista(px, py, qx, qy, z0, z1, solape=0):
    """Un tramo del canto de una plancha, entre dos esquinas en medidas del modelo (la y, hacia arriba; visto de cara, lo pintado queda a la derecha según se avanza). Devuelve la pieza, sin caras, y cuál es la suya.
    `solape`: lo que se alarga por cada punta, para que entre tramo y tramo no asomen puntos de luz."""
    largo = math.hypot(qx - px, qy - py)
    dx, dy = (qx - px) / largo * solape, (qy - py) / largo * solape
    px, py, qx, qy, e = px - dx, py - dy, qx + dx, qy + dy, {}
    if px == qx or py == qy:
        cara = ("down" if qx < px else "up") if py == qy else ("east" if qy < py else "west")
        (ex, fx), (ey, fy) = sorted((px, qx)), sorted((py, qy))
    else:  # la más próxima de las cuatro caras, girada como mucho 45 grados desde el punto medio: así no se sale de lo que admite el juego
        giro = math.degrees(math.atan2(qy - py, qx - px))
        vueltas = round(giro / 90) % 4
        cara = ("up", "west", "down", "east")[vueltas]
        mx, my, m = (px + qx) / 2, (py + qy) / 2, min(math.hypot(qx - px, qy - py) / 2, 24)
        lx, ly = (0, m) if vueltas % 2 else (m, 0)
        ex, fx, ey, fy = mx - lx, mx + lx, my - ly, my + ly
        e["rotation"] = {"axis": "z", "angle": round((giro - vueltas * 90 + 180) % 360 - 180, 2), "origin": [round(mx, 3), round(my, 3), 8]}
    return {**e, "from": [*(max(-16, round(v, 3)) for v in (ex, ey)), z0], "to": [*(min(32, round(v, 3)) for v in (fx, fy)), z1]}, cara


def color_del_canto(im):
    """El punto del borde con el color que más se repite en él, y mejor si a su alrededor es igual."""
    p, (w, h) = im.load(), im.size
    cerca = lambda x, y: [p[i, j] for i in range(max(0, x - 1), min(w, x + 2)) for j in range(max(0, y - 1), min(h, y + 2))]
    borde = [(x, y) for y in range(h) for x in range(w) if p[x, y][3] and (x in (0, w - 1) or y in (0, h - 1) or any(not q[3] for q in cerca(x, y)))]
    grupo = lambda q: tuple(v // 24 for v in q[:3])
    cuenta = Counter(grupo(p[q]) for q in borde)
    gana = max(cuenta, key=cuenta.get)
    return max((q for q in borde if grupo(p[q]) == gana), key=lambda q: sum(grupo(v) == gana for v in cerca(*q) if v[3]))


class Rotulo:
    """`px`: puntos de la imagen por bloque. `plena`: su cara de delante se dibuja con toda la luz (`con_luz`)."""

    plena = False

    def __init__(self, nombre, w, h, px=25.6):
        self.nombre, self.w, self.h, self.U = nombre, w, h, px * FINO
        self.px, self.capas, self.figuras, self.tex, self.estampas = px, [], [], {}, []
        self.k = 48 / max(w, h)

    def b(self, *v):
        """De bloques desde el centro, con la y hacia abajo, a puntos del lienzo."""
        return [round((q + (self.w if i % 2 == 0 else self.h) / 2) * self.U) for i, q in enumerate(v)]

    def lienzo(self):
        return Image.new("RGBA", (round(self.w * self.U), round(self.h * self.U)))

    def r(self, v):
        return round(v * self.U)

    def capa(self, im, z, grueso, canto=0.5):
        """`z`: cuánto sobresale su cara; `grueso`: cuánto hay hasta su espalda; `canto`: lo que se oscurece el borde."""
        t = im.resize((round(self.w * self.px), round(self.h * self.px)), Image.LANCZOS)
        t.putalpha(t.getchannel("A").point(lambda v: 255 if v > 110 else 0))
        # Solo lo dibujado, en múltiplos de 16: así no se estropean las versiones reducidas del resto de imágenes del juego.
        x0, y0, x1, y1 = t.getbbox()
        lw, lh = -(-(x1 - x0) // 16) * 16, -(-(y1 - y0) // 16) * 16
        q = Image.new("RGBA", (lw, lh))
        q.paste(t.crop((x0, y0, x1, y1)), (0, 0))
        self.capas.append((q, (x0, y0, x1, y1), z, grueso, canto))

    def texto(self, im, t, f, x, y, color, borde=None, grueso=0.0, ancla="mm"):
        ImageDraw.Draw(im).text(self.b(x, y), t, font=f, fill=color, anchor=ancla, stroke_width=self.r(grueso), stroke_fill=borde, align="center")

    def letra(self, t, nombre, alto, ancho):
        """La letra más grande que cabe en ese ancho."""
        while True:
            f = ImageFont.truetype(str(LETRAS / f"{nombre}.ttf"), self.r(alto))
            c = ImageDraw.Draw(Image.new("L", (4, 4))).multiline_textbbox((0, 0), t, font=f)
            if c[2] - c[0] <= self.r(ancho):
                return f
            alto *= 0.96

    def nombre_(self, t, fuente, alto, ancho, x, y, arriba, abajo=None, borde=NEGRO, grueso=0.06, z=0.26, fondo=None, luz=90, poros=None):
        """El nombre del comercio: su sombra, pintada en el tablero, y las letras en relieve. `poros`: color de los agujeritos de una letra de tiza, que abiertos bailan al moverse."""
        f = self.letra(t, fuente, alto, ancho)
        if fondo is not None:
            self.texto(fondo, t, f, x, y, borde + (255,), borde + (255,), grueso)
            self.texto(fondo, t, f, x + 0.04, y + 0.06, borde + (255,), borde + (255,), grueso)
        m = self.lienzo()
        self.texto(m, t, f, x, y, (255, 255, 255, 255))
        caja = m.getbbox()
        color = Image.new("RGBA", m.size)
        d = ImageDraw.Draw(color)
        abajo = abajo or arriba
        for q in range(caja[1], caja[3] + 1):
            k = (q - caja[1]) / max(1, caja[3] - caja[1])
            d.line((0, q, m.width, q), tuple(round(v + (w - v) * k) for v, w in zip(arriba, abajo)) + (255,))
        a = m.getchannel("A")
        if poros:
            huecos = a.point(lambda v: 255 if v > 110 else 0)
            ImageDraw.floodfill(huecos, (0, 0), 255)
            huecos = ImageChops.invert(huecos)
            # Los huecos anchos de la «e» y de la «a» son los suyos de siempre: esos se quedan abiertos.
            n = round(f.size * 0.021) * 2 + 1
            ojos = huecos.filter(ImageFilter.MinFilter(n))
            x0 = self.b(x, y)[0] - f.getlength(t) / 2
            for i, q in enumerate(t):
                if q not in "abdegopqABDOPQR":
                    ojos.paste(0, (round(x0 + f.getlength(t[:i])), 0, round(x0 + f.getlength(t[:i + 1])), m.height))
            for _ in range(n * 2):
                ojos = ImageChops.darker(ojos.filter(ImageFilter.MaxFilter(3)), huecos)
            color = Image.composite(color, Image.new("RGBA", m.size, poros + (255,)), a)
            a = ImageChops.lighter(a, ImageChops.subtract(huecos, ojos).filter(ImageFilter.MaxFilter(3)))
        color.putalpha(a)
        return bisel(color, luz, 70, 4), z

    def madera(self, im, y0, y1, tono, semilla, tablas=3):
        """Tablones con veta dentro de la silueta que ya tenga la imagen."""
        a, d, z = im.getchannel("A"), ImageDraw.Draw(im), random.Random(semilla)
        (_, p0), (_, p1) = self.b(0, y0), self.b(0, y1)
        alto = (p1 - p0) / tablas
        for t in range(tablas):
            k = z.uniform(0.92, 1.08)
            d.rectangle((0, p0 + t * alto, im.width, p0 + (t + 1) * alto), tuple(round(v * k) for v in tono))
            for _ in range(round(4 * self.w)):
                y, x, l = p0 + (t + z.random()) * alto, z.uniform(0, im.width), z.uniform(0.3, 1.4) * self.U
                q = k * z.uniform(0.8, 1.14)
                d.rectangle((x, y, x + l, y + FINO), tuple(min(255, round(v * q)) for v in tono))
            d.rectangle((0, p0 + t * alto, im.width, p0 + t * alto + FINO), tuple(round(v * 0.5) for v in tono))
        im.putalpha(a)

    def figura(self, f, escala, x, y, z, espalda=False):
        """`escala`: bloques por punto; `y`, hacia arriba."""
        k = self.k
        self.figuras += f.elementos(escala * k, x * k, y * k, z * k, espalda)
        self.tex["p"] = "calvoscraft:item/rotulo/paleta"

    def estampa(self, im, x, y, lado, z, grueso=0.1):
        """Un dibujo ya hecho, tal cual, con más detalle que el resto y su canto oscuro. `y`, hacia arriba."""
        n = len(self.estampas)
        im.putalpha(im.getchannel("A").point(lambda v: 255 if v > 110 else 0))
        self.estampas.append((im, x, y, lado, z, grueso))
        self.tex[f"e{n}"] = f"calvoscraft:item/rotulo/{self.nombre}_dibujo{n or ''}"

    def ajena(self, ruta, tamano, x, y, z, rol=0, vuelta=False):
        """`tamano`: cuántos bloques mide cada 16 puntos del modelo."""
        self.figuras += modelo_ajeno(ruta, tamano * self.k / 16, x * self.k, y * self.k, z * self.k, rol, self.tex, f"m{len(self.tex)}", vuelta)

    def muestra(self, fondo=(120, 130, 140, 0)):
        s = Image.new("RGBA", (round(self.w * self.px), round(self.h * self.px)), fondo)
        for q, (x0, y0, x1, y1), *_ in self.capas:
            s.alpha_composite(q.crop((0, 0, x1 - x0, y1 - y0)), (x0, y0))
        return s

    def plancha(self, im, tex, x0, y1, paso, z, grueso, tinte, espalda):
        """Una pieza maciza: el dibujo delante y un canto liso que sigue su silueta. `x0`, `y1`: su esquina de arriba a la izquierda, en bloques; `paso`: bloques por punto."""
        k = self.k
        u = lambda x, y: (8 + (x0 + x * paso) * k, 8 + (y1 - y * paso) * k)
        z1, z0 = round(8 + z * k, 3), round(8 + (z - grueso) * k, 3)
        ax, ay, bx, by = im.getbbox()
        uv = [round(16 * v / t, 4) for v, t in zip((ax, ay, bx, by), im.size * 2)]
        (i, s_), (d, b_) = u(ax, ay), u(bx, by)
        elem = [{"shade": False, "from": [round(i, 3), round(b_, 3), z1], "to": [round(d, 3), round(s_, 3), z1], "faces": {"south": {"uv": uv, "texture": tex}}}]
        if espalda:
            elem.append({"shade": False, "from": [round(i, 3), round(b_, 3), z0], "to": [round(d, 3), round(s_, 3), z0], "faces": {"north": {"uv": [uv[2], uv[1], uv[0], uv[3]], "texture": tex, "tintindex": tinte}}})
        cx, cy = color_del_canto(im)
        liso = [round(16 * v / t, 4) for v, t in zip((cx + 0.25, cy + 0.25, cx + 0.75, cy + 0.75), im.size * 2)]
        for v in contornos(im):
            if abs(sum(p[0] * q[1] - q[0] * p[1] for p, q in zip(v, v[1:] + v[:1]))) / 2 * paso * paso < 0.02:
                continue  # motas de la letra: el canto ni se vería
            v = simplifica(v, 0.0625 / paso)
            for p, q in zip(v, v[1:] + v[:1]):
                (px, py), (qx, qy) = u(*p), u(*q)
                e, cara = arista(px, py, qx, qy, z0, z1)
                elem.append({"shade": False, **e, "faces": {cara: {"uv": liso, "texture": tex, "tintindex": tinte}}})
        return elem

    def planchas(self):
        elem, (tabla, sitio, *_) = [], self.capas[0] if self.capas else (None, (0, 0, 0, 0))
        for n, (im, (x0, y0, _, _), z, grueso, _) in enumerate(self.capas):
            # La espalda solo se ve en el tablero y en lo que se sale de él.
            asoma = 0
            if n:
                bajo = Image.new("L", im.size)
                bajo.paste(tabla.getchannel("A"), (sitio[0] - x0, sitio[1] - y0))
                asoma = sum(ImageChops.subtract(im.getchannel("A"), bajo).histogram()[1:])
            elem += self.plancha(im, f"#c{n}", x0 / self.px - self.w / 2, self.h / 2 - y0 / self.px, 1 / self.px, z, grueso, n, n == 0 or asoma > 20)
        for n, (im, x, y, lado, z, grueso) in enumerate(self.estampas):
            elem += self.plancha(im, f"#e{n}", x - lado / 2, y + lado / 2, lado / im.width, z, grueso, 0, False)
        return elem

    def guardar(self):
        tex, tintes = dict(self.tex), []
        for n, (im, *_, canto) in enumerate(self.capas):
            f = RES / f"textures/item/rotulo/{self.nombre}{'' if n == 0 else f'_{n}'}.png"
            f.parent.mkdir(parents=True, exist_ok=True)
            im.save(f, optimize=True)
            tex[f"c{n}"] = f"calvoscraft:item/rotulo/{f.stem}"
            oscuro = round(canto * 255)
            tintes.append({"type": "minecraft:constant", "value": oscuro << 16 | oscuro << 8 | oscuro})
        for n, (im, *_) in enumerate(self.estampas):
            im.save(RES / f"textures/item/rotulo/{self.nombre}_dibujo{n or ''}.png", optimize=True)
        elem = self.planchas() + self.figuras
        if self.plena:
            con_luz(self.nombre, self.capas[0][0], elem[0])
        self.caras = sum(len(e["faces"]) for e in elem)
        escribir(self.nombre, tex, elem, tintes)


def escribir(nombre, tex, elementos, tintes=()):
    tex = {**tex, "particle": next(iter(tex.values()))}
    for e in elementos:
        assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (nombre, e)
    for carpeta, que in (("models/item", {"textures": tex, "elements": elementos}), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/rotulo/{nombre}", **({"tints": list(tintes)} if tintes else {})}})):
        f = RES / f"{carpeta}/rotulo/{nombre}.json"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(que, separators=(",", ":")) + "\n")


def suelta(nombre, f, lado=0):
    """Figura en un modelo propio, que llena los 3 bloques. `lado`: los puntos que mide como mucho."""
    if not lado:  # las de esculpir_calle.py, que ya llenan los 3 bloques
        return f.escribir(f"rotulo/{nombre}")[0]
    e = f.elementos(48 / lado, 0, 0, 0)
    escribir(nombre, {"p": "calvoscraft:item/rotulo/paleta"}, e)
    return sum(len(q["faces"]) for q in e)


# --- Los tableros -----------------------------------------------------------------------------------------------
def tablero(r, forma, bordes, fondo, z=0.14, grueso=0.22, pinta=None, mx=0.08, my=0.08):
    """La plancha del rótulo, con sus marcos de fuera adentro: `bordes`, (color, ancho). Devuelve el lienzo; se añade con `r.capa`."""
    im = r.lienzo()
    d = ImageDraw.Draw(im)
    x, y = r.w / 2 - mx, r.h / 2 - my

    def silueta(d, x, y, dentro, c):
        if forma == "pildora":
            d.rounded_rectangle(r.b(-x, -y, x, y), r.r(y), c)
        elif forma == "suave":
            d.rounded_rectangle(r.b(-x, -y, x, y), r.r(max(0.05, 0.4 - dentro)), c)
        elif forma == "recta":
            d.rectangle(r.b(-x, -y, x, y), c)
        elif forma == "chaflan":  # esquinas hacia dentro, como una placa
            m = 0.42
            d.rectangle(r.b(-x, -y, x, y), c)
            for i in (-1, 1):
                for j in (-1, 1):
                    d.ellipse(r.b(i * (r.w / 2 - mx) - m - dentro, j * (r.h / 2 - my) - m - dentro, i * (r.w / 2 - mx) + m + dentro, j * (r.h / 2 - my) + m + dentro), (0, 0, 0, 0))
        elif forma == "escudo":  # puntas a los lados
            m = 0.55
            d.polygon([v for p in ((-x + m, -y), (x - m, -y), (x, -y + 0.3), (x - 0.25, 0), (x, y - 0.3), (x - m, y), (-x + m, y), (-x, y - 0.3), (-x + 0.25, 0), (-x, -y + 0.3)) for v in r.b(*p)], c)
        elif forma == "bazar":  # arcos de medio punto apuntados
            pts = [(-x + 0.2, y), (x - 0.2, y), (x, y - 0.35), (x, -y * 0.2)]
            for i in range(21):
                t = i / 20
                pts.append((x - 2 * x * t, -y * (0.35 + 0.65 * (1 - abs(2 * t - 1)) ** 0.55)))
            pts += [(-x, -y * 0.2), (-x, y - 0.35)]
            d.polygon([v for p in pts for v in r.b(*p)], c)
        elif forma == "canto":  # cantos rodados
            d.ellipse(r.b(-x, -y, x, y), c)
            d.rounded_rectangle(r.b(-x * 0.93, -y * 0.86, x * 0.93, y * 0.86), r.r(y * 0.8), c)

    dentro = 0
    for c, ancho in bordes:
        silueta(d, x - dentro, y - dentro, dentro, c + (255,))
        dentro += ancho
    if callable(fondo):
        capa = r.lienzo()
        silueta(ImageDraw.Draw(capa), x - dentro, y - dentro, dentro, (255, 255, 255, 255))
        fondo(capa)
        im.alpha_composite(capa)
    else:
        silueta(d, x - dentro, y - dentro, dentro, fondo + (255,))
    im = bisel(im, 70, 80, 6)
    if pinta:
        a = im.getchannel("A")
        pinta(ImageDraw.Draw(im))
        im.putalpha(a)  # nada se sale de la plancha
    return im


def armar(r, tabla, letras, z=0.14, grueso=0.22, canto=0.5):
    r.capa(tabla, z, grueso, canto)
    r.capa(letras[0], letras[1], letras[1] - z, 0.34)
    return r


def remaches(r, sitios, c=(150, 154, 164), radio=0.09):
    def f(d):
        for x, y in sitios:
            d.ellipse(r.b(x - radio, y - radio, x + radio, y + radio), c + (255,), (40, 40, 46, 255), FINO)
    return f


# --- Las figuras ------------------------------------------------------------------------------------------------
def taza():
    f = Figura()
    f.caja(-9, -8, 9, -7, -4, 6, "blanco").caja(-7, -9, 7, -8, -3, 5, "plata")
    f.caja(-6, -7, 6, 2, -4, 5, "blanco").caja(-7, -4, 7, 3, -3, 4, "blanco").caja(-5.5, 2.5, 5.5, 3.2, -2.5, 3.5, "cafe")
    f.caja(7, 0, 10, 1.5, 0, 2, "blanco").caja(8.6, -3, 10, 0, 0, 2, "blanco").caja(7, -4, 10, -2.6, 0, 2, "blanco")
    for x, y in ((-3, 5), (0.5, 6), (4, 5)):  # el vaho
        f.caja(x - 0.6, y, x + 0.6, y + 2, 0, 1, "plata").caja(x + 0.2, y + 2, x + 1.4, y + 4, 0, 1, "plata")
    return f


def claqueta():
    f = Figura()
    f.caja(-9, -8, 9, 3, 0, 1.6, "negro").caja(-8, -7, 8, 2, 1.6, 1.9, "carbon")
    f.caja(-7, -0.4, 7, 0.3, 1.9, 2.1, "blanco").caja(-7, -4.2, 7, -3.5, 1.9, 2.1, "blanco").caja(-0.4, -7, 0.4, -3.5, 1.9, 2.1, "blanco")
    f.caja(-9, 3, 9, 5.4, 0, 1.8, "blanco")
    for i in range(4):
        f.caja(-9 + i * 4.8, 3, -6.6 + i * 4.8, 5.4, 1.8, 2, "negro")
    o = (-9, 5.6, 0)
    f.caja(-9, 5.6, 9, 8, 0, 1.8, "blanco", ("z", 22.5, o))
    for i in range(4):
        f.caja(-7 + i * 4.6, 5.6, -4.7 + i * 4.6, 8, 1.8, 2, "negro", ("z", 22.5, o))
    return f


def timbre():
    f = Figura()
    f.tarta(-7, -5, 9, "nogal", 0, 2).tarta(-5, -4, 7, "bronce", 0, 2).tarta(-4, 0, 7.6, "oro", 0, 2).tarta(0, 2.4, 6.4, "oro", 0, 2).tarta(2.4, 4, 4, "amarillo", 0, 2)
    return f.caja(-0.8, 4, 0.8, 6, 1.2, 2.8, "plata").caja(-1.8, 5.6, 1.8, 7, 0.2, 3.8, "plata")


def cesta():
    f = Figura()
    f.caja(-9, -8, 9, -1, -4, 4, "madera").caja(-10, -2, 10, 0, -5, 5, "pan").caja(-9.2, -5, 9.2, -4, -4.2, 4.3, "pan")
    for x in (-6, -2, 2, 6):
        f.caja(x - 0.5, -8, x + 0.5, -2, 4, 4.4, "nogal")
    f.caja(-8.5, 0, -3.5, 4.5, -2, 3, "rojo").caja(-6.4, 4.5, -5.6, 6, 0, 0.8, "nogal").caja(-5.6, 5.2, -3.6, 6, 0, 0.8, "hoja")
    f.caja(-3, 0, 3, 5.6, -3, 3, "naranja").caja(-0.6, 5.6, 0.6, 6.6, -0.4, 0.8, "hoja")
    f.caja(3.4, 0, 8.6, 4, -2, 3, "lima").caja(5.6, 4, 6.4, 5.4, 0, 0.8, "nogal")
    f.caja(-4, 5, 5, 7, -4.4, -3, "amarillo").caja(4, 3, 6, 6, -4.4, -3, "amarillo")
    return f


def corcheas():
    """Dos corcheas unidas."""
    f = Figura()
    for x, y in ((-5, -7), (3, -5)):
        f.caja(x - 3, y, x + 2, y + 3.4, 0, 2.4, "blanco").caja(x - 2.2, y - 0.8, x + 1.2, y + 4.2, 0.2, 2.2, "blanco").caja(x + 0.8, y + 2, x + 2, 8 if x > 0 else 6, 0.4, 2, "blanco")
    return f.caja(-4.2, 5, 5, 7.6, 0.3, 2.1, "blanco", ("z", 12.5, (0.4, 6.3, 0)))


def jarra():
    f = Figura()
    f.caja(-6, -8, 5, 3, -4, 4, "amarillo").caja(-6.6, -9, 5.6, -7.6, -4.6, 4.6, "crema")
    for x in (-4.4, -1, 2.4):
        f.caja(x, -7.6, x + 1, 3, 4, 4.4, "naranja")
    f.caja(-6.8, 3, 5.8, 5.6, -4.8, 4.8, "blanco").caja(-5, 5.6, 0, 7.4, -3, 3, "blanco").caja(0.6, 5.6, 4.4, 6.6, -2, 4, "blanco").caja(-7.2, 0.8, -4.6, 3, 1, 5, "blanco")
    return f.caja(5, 0, 9, 1.8, -1, 1, "crema").caja(7.4, -5, 9, 0, -1, 1, "crema").caja(5, -6, 9, -4.4, -1, 1, "crema")


def libro():
    f = Figura()
    for l in (-1, 1):
        o = (0, 0, 0)
        x = lambda a, b_: (min(a * l, b_ * l), max(a * l, b_ * l))
        g = ("y", -22.5 * l, o)
        for (a, b_), y0, y1, z0, z1, c in ((x(0, 9.6), -7.4, 6.6, -0.6, 0.2, "granate"), (x(0, 9), -6.8, 6, 0.2, 1.8, "crema")):
            f.caja(a, y0, b_, y1, z0, z1, c, g)
        for i in range(5):
            a, b_ = x(1.6, 7.6 if i % 2 else 6.4)
            f.caja(a, 3.6 - i * 2, b_, 4.3 - i * 2, 1.8, 1.95, "gris", g, ("east", "west", "up", "down"))
    return f.caja(1.4, -10, 2.8, 5.8, 1.6, 2.2, "oro")


def nigiri():
    f = Figura()
    f.caja(-10, -8, 10, -6.6, -3, 6, "nogal").caja(-8, -9, -6, -8, -2, 5, "nogal").caja(6, -9, 8, -8, -2, 5, "nogal")
    f.caja(-8, -6.6, 8, -1, -2, 5, "blanco").caja(-8.8, -6, 8.8, -2, -1, 4, "blanco")
    f.caja(-9.4, -1, 9.4, 2.4, -2.6, 5.6, "salmon").caja(-8, 2.4, 8, 3.8, -1.6, 4.6, "salmon")
    for x in (-6, -1.6, 2.8):
        f.caja(x, -1, x + 1, 3.9, -2.7, 5.8, "crema")
    return f.caja(5.4, -6.6, 7.4, 4, -2.8, 5.9, "negro")


def lapiz():
    f = Figura()
    g = ("z", 45, (0, 0, 0))
    f.caja(-8, -2, 6, 2, -0.6, 3.4, "amarillo", g).caja(-8, -0.7, 6, 0.7, -0.8, 3.7, "naranja", g).caja(6, -2.1, 7.6, 2.1, -0.7, 3.5, "plata", g).caja(7.6, -2, 10.4, 2, -0.6, 3.4, "rosa", g)
    return f.caja(-10, -1.4, -8, 1.4, 0, 2.8, "crema", g).caja(-11.6, -0.8, -10, 0.8, 0.6, 2.2, "crema", g).caja(-12.8, -0.4, -11.6, 0.4, 1, 1.8, "negro", g)


def loto():
    f = Figura()
    for a, l, c in ((67.5, 9.5, "magenta"), (-67.5, 9.5, "magenta"), (45, 10, "rosa"), (-45, 10, "rosa"), (22.5, 10.5, "rosa"), (-22.5, 10.5, "rosa"), (0, 11, "blanco")):
        z = 0.5 + (90 - abs(a)) / 40
        g = ("z", a, (0, -5, 0))
        f.caja(-1.8, -5, 1.8, -5 + l * 0.8, z, z + 0.6, c, g).caja(-1, -5, 1, -5 + l, z + 0.1, z + 0.5, c, g)
    return f.caja(-2, -5.4, 2, -2.6, 3, 4, "amarillo").caja(-10, -7, 10, -5.4, 0, 4, "hoja").caja(-7, -8, 7, -7, 0.4, 3.6, "bosque")


def hamburguesa():
    f = Figura()
    f.tarta(-9, -5.6, 9, "pan").tarta(-5.6, -3, 9.4, "carne").tarta(-3, -2, 8.8, "amarillo").tarta(-2, -0.4, 9.8, "lima").tarta(-0.4, 1, 8.8, "rojo")
    f.caja(-8, -4.2, -4, -2.4, 6, 9.6, "amarillo")
    f.tarta(1, 5, 9.2, "pan").tarta(5, 7.4, 7.4, "pan").tarta(7.4, 8.6, 4.6, "pan")
    for x, y, z in ((-5, 5.6, 5.4), (0, 6.2, 7.4), (4.4, 5.4, 5.4), (-2, 3.4, 9.2), (3, 3, 9.2), (-6, 2.6, 6.7), (6.2, 2.4, 6.7)):
        f.caja(x - 0.6, y, x + 0.6, y + 0.8, z, z + 0.3, "crema")
    return f


def hilo():
    f = Figura()
    f.tarta(-9, -7, 6.6, "madera", -2, 1).tarta(6, 8, 6.6, "madera", -2, 1)
    for i in range(6):
        f.tarta(-7 + i * 2.17, -5 + i * 2.17, 5.6 if i % 2 else 5.2, "magenta" if i % 2 else "rosa", -2, 1)
    g = ("z", 22.5, (7, 0, 0))
    return f.caja(6.5, -10, 7.5, 8, 5.4, 6.4, "plata", g).caja(5.9, 5.4, 8.1, 8.6, 5.4, 6.4, "plata", g).caja(6.7, 6, 7.3, 8, 6.4, 6.5, "negro", g).caja(-1, -6.4, 5.6, -5.8, 5.6, 6.2, "magenta")


def osito():
    f = Figura()
    f.caja(-7, -6, 7, 5, -3, 4, "madera").caja(-8, -4, 8, 3, -2, 3, "madera")
    for l in (-1, 1):
        a = sorted((4 * l, 9 * l))
        f.caja(a[0], 4, a[1], 9, -1, 2, "madera")
        a = sorted((5.2 * l, 7.8 * l))
        f.caja(a[0], 5.2, a[1], 7.8, 2, 2.4, "pan")
        a = sorted((2.6 * l, 4.6 * l))
        f.caja(a[0], 0.4, a[1], 2.4, 4, 4.5, "negro")
    f.caja(-3.6, -5, 3.6, -0.2, 4, 6, "pan").caja(-1.4, -1.8, 1.4, -0.2, 6, 6.6, "negro").caja(-0.4, -3.6, 0.4, -1.8, 6, 6.2, "negro")
    return f.caja(-5, -8.4, -0.8, -5.4, 2, 4.8, "rojo").caja(0.8, -8.4, 5, -5.4, 2, 4.8, "rojo").caja(-1, -7.8, 1, -6, 2.4, 5.2, "granate")


def peine():
    f = Figura()
    f.caja(-10, 1.6, 10, 5, 0, 2.4, "oro").caja(-9, 5, 9, 6.4, 0, 2.4, "oro").caja(-10, -6, -8, 1.6, 0, 2.4, "oro").caja(8, -6, 10, 1.6, 0, 2.4, "oro")
    for i in range(7):
        f.caja(-6.8 + i * 2.1, -6, -5.8 + i * 2.1, 1.6, 0.3, 2.1, "amarillo")
    return f


def rascacielos():
    f = Figura()
    f.caja(-6, -9, 6, -2, -2, 5, "blanco").caja(-4.4, -2, 4.4, 4, -1, 4, "blanco").caja(-2.8, 4, 2.8, 8, 0, 3, "blanco").caja(-0.5, 8, 0.5, 12, 1, 2, "oro")
    for x in (-4.6, -1.7, 1.2):
        f.caja(x + 0.2, -8, x + 2.9, -2.8, 5, 5.2, "cian")
    for x in (-3.2, 0.4):
        f.caja(x, -1.2, x + 2.8, 3.4, 4, 4.2, "cian")
    return f.caja(-1.8, 4.6, 1.8, 7.4, 3, 3.2, "cian")


def casa():
    f = Figura()
    f.caja(-7, -8, 7, 1, -3, 4, "crema")
    for i in range(5):
        f.caja(-9 + i * 1.8, 1 + i * 1.6, 9 - i * 1.8, 2.6 + i * 1.6, -4, 5, "rojo")
    f.caja(-1.8, -8, 1.8, -1.6, 4, 4.4, "nogal")
    return f.caja(-5.6, -4.4, -2.8, -1.4, 4, 4.4, "cian").caja(2.8, -4.4, 5.6, -1.4, 4, 4.4, "cian").caja(4, 5, 6, 9, -2, 1, "granate")


def paquete():
    f = Figura()
    f.caja(-8, -7, 8, 6, -4, 5, "pan").caja(-8.2, 3, 8.2, 6.2, -4.2, 5.2, "tostado").caja(-1.4, -7.2, 1.4, 6.4, -4.4, 5.4, "rojo").caja(-8.4, -1.6, 8.4, 0.8, -4.4, 5.4, "rojo")
    return f.caja(-4.6, 6.4, -0.8, 9, -0.6, 1.8, "rojo").caja(0.8, 6.4, 4.6, 9, -0.6, 1.8, "rojo").caja(-1, 6.4, 1, 8, -0.8, 2, "granate")


def bola_espejos():
    """Una esfera de facetas: anillos de cajas. Lo que gira no pasa de 250 rectángulos."""
    z, f = random.Random(8), Figura()
    colores = ("plata", "plata", "blanco", "gris", "gris", "cian", "rosa", "amarillo")
    n = 4
    dentro = {(x, y, k) for x in range(-n, n) for y in range(-n, n) for k in range(-n, n) if (x + 0.5) ** 2 + (y + 0.5) ** 2 + (k + 0.5) ** 2 < 11}
    lados = {"east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0), "south": (0, 0, 1), "north": (0, 0, -1)}
    for x, y, k in sorted(dentro):
        sin = tuple(c for c, (a, b_, d) in lados.items() if (x + a, y + b_, k + d) in dentro or c == "up" and y == n - 1)  # siempre cuelga en alto: la coronilla no se ve
        if len(sin) < 6:
            f.caja(x, y, x + 1, y + 1, k, k + 1, z.choice(colores), None, sin)
    return f


# --- Los rótulos de la calle ------------------------------------------------------------------------------------
def calle(nombre, w=10, h=2.5, px=25.6):
    return Rotulo(nombre, w, h, px)


def cafe():
    r = calle("cafe")
    t = tablero(r, "pildora", ((CREMA, 0.1), ((74, 42, 26), 0.08), (CREMA, 0.05)), (104, 62, 38))
    l = r.nombre_("Café Brillo", "OleoScript-Bold", 1.7, 6.6, 1.0, 0, (255, 246, 222), (242, 204, 140), (52, 28, 18), fondo=t)
    r.figura(taza(), 0.105, -3.75, 0.1, 0.4)
    return armar(r, t, l)


def armeria():
    r = calle("armeria")
    t = tablero(r, "escudo", (((62, 64, 72), 0.14),), lambda im: r.madera(im, -1.1, 1.1, (92, 60, 38), 4))
    remaches(r, [(x, y) for x in (-4.1, -2.3, 2.3, 4.1) for y in (-0.86, 0.86)])(ImageDraw.Draw(t))
    l = r.nombre_("Armería", "NewRocker-Regular", 1.7, 5.4, 0, -0.06, (255, 236, 170), (206, 142, 44), fondo=t)
    for x in (-3.75, 3.75):
        r.ajena("arma/rey", 0.95, x, 0, 0.4, 45)
        r.ajena("arma/medianoche", 0.95, x, 0, 0.7, -45)
    return armar(r, t, l)


def cine():
    r = calle("cine")
    n = 0
    t = tablero(r, "suave", (((214, 160, 60), 0.3),), (250, 246, 232))
    d = ImageDraw.Draw(t)
    d.rectangle(r.b(-4.62, -0.86, 4.62, -0.5), (190, 34, 40, 255))
    for i in range(27):  # bombillas de marquesina
        for y in (-1.02, 1.02):
            x, n = -4.68 + i * 0.36, n + 1
            d.ellipse(r.b(x - 0.1, y - 0.1, x + 0.1, y + 0.1), (255, 250, 214, 255) if (i + (y > 0)) % 2 else (255, 196, 90, 255), (150, 92, 24, 255), FINO)
    for y in (0.35, 0.9):
        d.line(r.b(-4.6, y - 0.04, 4.6, y - 0.04), (206, 200, 182, 255), FINO)
    l = r.nombre_("Cine Calvo", "Limelight-Regular", 1.3, 6.4, 1.2, 0.2, (40, 32, 36), (18, 14, 18), (206, 200, 182), 0.02, 0.22, t, 40)
    r.figura(claqueta(), 0.105, -3.6, 0, 0.32)
    return armar(r, t, l)


def hotel():
    r = calle("hotel")
    t = tablero(r, "chaflan", ((ORO, 0.09), ((20, 34, 66), 0.09), (ORO, 0.05)), (30, 50, 96))
    l = r.nombre_("Hotel Ivy", "Federo-Regular", 1.75, 6.2, 1.0, -0.04, (255, 240, 186), (222, 164, 62), (12, 20, 42), fondo=t)
    r.figura(timbre(), 0.11, -3.3, 0, 0.3)
    return armar(r, t, l)


def mercado(nombre="mercado", w=10, h=2.5, px=25.6):
    r = calle(nombre, w, h, px)
    q = h / 2.5
    t = tablero(r, "suave", (((70, 44, 26), 0.12 * q),), lambda im: r.madera(im, -h / 2, h / 2, (176, 124, 72), 9), 0.14 * q, 0.22 * q)
    l = r.nombre_("Mercado", "Chewy-Regular", 1.75 * q, w * 0.56, w * 0.1, 0, (244, 255, 214), (170, 216, 84), (34, 62, 26), 0.07 * q, 0.26 * q, t)
    r.figura(cesta(), 0.105 * q, -w * 0.35, 0.02, 0.5 * q)
    return armar(r, t, l, 0.14 * q, 0.22 * q)


def yunque():
    """El yunque con el martillo de Roque encima."""
    f = Figura()
    f.caja(-6, -8, 6, -6, -4, 4, "carbon").caja(-4, -6, 4, -4, -3, 3, "hierro").caja(-2.6, -4, 2.6, -1, -2.2, 2.2, "carbon").caja(-6.6, -1, 6.6, 3, -3.4, 3.4, "hierro").caja(-10, 0.2, -6.6, 3, -2, 2, "hierro").caja(6.6, 1, 9, 3, -2.8, 2.8, "hierro")
    f.caja(-6.6, 3, 6.6, 3.5, -3.4, 3.4, "plata").caja(-3, 3.5, 2, 4.2, -1.4, 1, "naranja")
    return f.caja(-0.4, 7, 10.6, 8.4, -0.7, 0.7, "madera").caja(-4, 4.6, -0.4, 10.8, -1.8, 1.8, "gris").caja(-4.3, 4.2, -0.1, 5.2, -2.1, 2.1, "plata").caja(-4.3, 10.2, -0.1, 11.2, -2.1, 2.1, "plata").caja(8, 6.7, 10.8, 8.7, -1, 1, "granate")


def taller():
    r = calle("taller")
    t = tablero(r, "recta", (((44, 40, 44), 0.1), ((104, 108, 120), 0.12), ((56, 52, 58), 0.05)), lambda im: r.madera(im, -1.1, 1.1, (74, 62, 58), 21))
    remaches(r, [(x, y) for x in (-4.77, 0, 4.77) for y in (-1.02, 1.02)] + [(x, 0) for x in (-4.77, 4.77)], (196, 200, 210), 0.075)(ImageDraw.Draw(t))
    l = r.nombre_("Taller", "AlfaSlabOne-Regular", 1.5, 5.0, 0.9, -0.02, (255, 222, 128), (232, 104, 36), (38, 22, 18), 0.07, 0.26, t)
    r.figura(yunque(), 0.095, -3.3, -0.16, 0.46)
    return armar(r, t, l)


def pizza():
    r = calle("pizza")

    def bandera(d):
        for i, c in enumerate(((46, 139, 87), (250, 244, 230), (232, 70, 58))):
            d.rectangle(r.b(-1.6, 0.76 + 0.07 * i, 3.6, 0.83 + 0.07 * i), c + (255,))
    t = tablero(r, "pildora", (((31, 92, 58), 0.1), (CREMA, 0.08)), (178, 34, 34), pinta=bandera)
    return armar(r, t, r.nombre_("Pizza Calva", "Lobster-Regular", 1.62, 6.5, 1.05, -0.14, (255, 250, 232), (255, 214, 140), (92, 14, 16), 0.07, fondo=t))


def musica():
    """Musicalvos: la caja de una guitarra barnizada, con su ribete, y un pentagrama."""
    r = calle("radio")

    def barniz(im):
        # Miel en el centro y nogal hacia el canto, con la veta debajo.
        r.madera(im, -1.2, 1.2, (236, 160, 62), 11, 2)
        a, w, h = im.getchannel("A"), im.width, im.height
        chica = Image.new("L", (w // 16, h // 16))
        for i in range(chica.width):
            for j in range(chica.height):
                u, v = abs(2 * (i + 0.5) / chica.width - 1), abs(2 * (j + 0.5) / chica.height - 1)
                chica.putpixel((i, j), round(235 * min(1, max(0, (u ** 5 + v ** 3.2) - 0.06))))
        im.paste((74, 22, 14, 255), (0, 0), chica.resize((w, h), Image.BICUBIC))
        im.putalpha(a)

    def pentagrama(d):
        onda = lambda x: 0.13 * math.sin(x * 0.85 + 0.6)
        for i in range(5):
            y = (i - 2) * 0.27
            d.line([v for k in range(121) for v in r.b(*(lambda x: (x, y + onda(x)))(-4.6 + k * 9.2 / 120))], (112, 48, 20, 255), r.r(0.035))
    t = tablero(r, "suave", (((58, 18, 12), 0.05), (CREMA, 0.1), ((58, 18, 12), 0.03)), barniz, pinta=pentagrama)
    l = r.nombre_("Musicalvos", "Shrikhand-Regular", 1.95, 6.0, 0.66, -0.02, (255, 252, 236), (255, 226, 150), (58, 18, 12), 0.09, fondo=t)
    r.ajena("arma/electrica", 1.13, -3.55, 0.02, 0.42, 52, True)
    r.figura(corcheas(), 0.075, 4.2, 0.1, 0.34)
    return armar(r, t, l)


def bazar():
    r = calle("bazar")

    def adornos(d):
        for i in range(-4, 5):
            for l in (-1, 1):
                x = i * 0.98
                d.polygon(r.b(x, 0.86) + r.b(x + 0.1, 0.96) + r.b(x, 1.06) + r.b(x - 0.1, 0.96), (240, 186, 58, 255))
    t = tablero(r, "bazar", ((ORO, 0.1), ((52, 24, 84), 0.08), (ORO, 0.04)), (92, 44, 142), pinta=adornos)
    l = r.nombre_("El Bazar", "Aladin-Regular", 1.75, 5.0, 0, 0.12, (255, 240, 180), (246, 172, 52), (36, 14, 60), fondo=t)
    r.ajena("arma/medianoche", 1.05, -3.7, 0.05, 0.4, -25)
    r.ajena("arma/farol", 1.05, 3.7, 0, 0.4, 0)
    return armar(r, t, l)


def banco():
    r = calle("banco")

    def piedra(im):
        a, d, z = im.getchannel("A"), ImageDraw.Draw(im), random.Random(3)
        d.rectangle((0, 0) + im.size, (214, 210, 198, 255))
        for _ in range(900):
            x, y, k = z.randrange(im.width), z.randrange(im.height), z.choice((-9, -5, 5, 8))
            d.rectangle((x, y, x + 2 * FINO, y + FINO), tuple(v + k for v in (214, 210, 198)) + (255,))
        im.putalpha(a)
    t = tablero(r, "recta", (((158, 152, 140), 0.12), ((232, 228, 216), 0.08), ((158, 152, 140), 0.04)), piedra)
    l = r.nombre_("Banco de Pelo", "AlfaSlabOne-Regular", 1.2, 6.6, 1.05, 0, (150, 98, 30), (92, 54, 14), (244, 240, 230), 0.03, fondo=t)
    return armar(r, t, l)


def bar():
    r = calle("bar")
    t = tablero(r, "suave", (((64, 40, 24), 0.1), (ORO, 0.05)), lambda im: r.madera(im, -1.1, 1.1, (32, 78, 52), 6))
    l = r.nombre_("Bar Ivy", "Rye-Regular", 1.65, 5.6, 1.0, 0, (255, 236, 180), (232, 170, 70), (14, 34, 22), fondo=t)
    r.figura(jarra(), 0.112, -3.6, 0.02, 0.5)
    return armar(r, t, l)


def libreria():
    r = calle("libreria", 11, 2.5, 256 / 11)
    t = tablero(r, "chaflan", (((60, 22, 20), 0.08), (ORO, 0.05), ((60, 22, 20), 0.07), (ORO, 0.03)), (118, 40, 36))
    l = r.nombre_("Librería", "IMFeENsc28P", 1.8, 6.4, 1.1, -0.06, (255, 240, 196), (226, 172, 84), (48, 14, 14), fondo=t)
    r.figura(libro(), 0.115, -3.7, 0.05, 0.3)
    return armar(r, t, l)


def peluqueria():
    r = calle("peluqueria")

    def rayas(im):
        a, d = im.getchannel("A"), ImageDraw.Draw(im)
        d.rectangle((0, 0) + im.size, (250, 250, 246, 255))
        for i in range(-4, 40):
            x = -5 + i * 0.33
            d.polygon(r.b(x, 1.25) + r.b(x + 0.165, 1.25) + r.b(x + 2.665, -1.25) + r.b(x + 2.5, -1.25), ((206, 44, 48) if i % 2 else (44, 92, 178)) + (255,))
        d.rounded_rectangle(r.b(-4.6, -0.84, 4.6, 0.84), r.r(0.24), (34, 46, 74, 255))
        im.putalpha(a)
    t = tablero(r, "suave", (((34, 46, 74), 0.06),), rayas)
    l = r.nombre_("Peluquería", "Sancreek-Regular", 1.4, 6.6, 0.75, 0, (255, 252, 240), (214, 222, 238), (16, 22, 40), fondo=t)
    armar(r, t, l)
    m = r.lienzo()  # colgado de una esquina
    d = ImageDraw.Draw(m)
    d.rounded_rectangle(r.b(2.75, 0.62, 4.85, 1.2), r.r(0.08), (196, 40, 40, 255), (250, 246, 236, 255), r.r(0.05))
    r.texto(m, "Cerrada", r.letra("Cerrada", "PatrickHand-Regular", 0.56, 1.8), 3.8, 0.9, (255, 250, 240, 255))
    r.capa(m, 0.34, 0.19, 0.55)
    return r


def sushi():
    r = calle("sushi")

    def sol(d):
        d.ellipse(r.b(1.05 - 1.02, -1.02, 1.05 + 1.02, 1.02), (206, 40, 44, 255))
    t = tablero(r, "recta", (((190, 146, 84), 0.1), ((30, 26, 28), 0.1), ((190, 146, 84), 0.03)), (30, 26, 28), pinta=sol)
    l = r.nombre_("Sushi", "Shojumaru-Regular", 1.7, 5.4, 1.05, 0, (255, 252, 244), (250, 226, 190), (22, 16, 18), fondo=t)
    r.figura(nigiri(), 0.108, -3.5, 0.05, 0.42)
    return armar(r, t, l)


def tiza(r, d, z, n, zona):
    x0, y0, x1, y1 = zona
    for _ in range(n):
        x, y = z.uniform(x0, x1), z.uniform(y0, y1)
        d.line(r.b(x, y, x + z.uniform(0.2, 0.9), y + z.uniform(-0.05, 0.05)), (54, 96, 74, 255), FINO)


def escuela():
    r = calle("escuela")

    def cuentas(d):
        tiza(r, d, random.Random(5), 90, (-4.4, -0.9, 4, 0.9))
        f = r.letra("2+2", "PatrickHand-Regular", 0.5, 2)
        for q, x, y in (("2+2=4", 4.0, -0.62), ("a, b, c", 3.95, 0.68), ("7×8=¿?", -1.7, 0.78)):
            r.texto(ImageDraw_im[0], q, f, x, y, (186, 212, 196, 255))
    ImageDraw_im = [None]
    t = tablero(r, "recta", (((150, 104, 60), 0.16), ((104, 70, 40), 0.04)), (38, 78, 58))
    ImageDraw_im[0] = t
    cuentas(ImageDraw.Draw(t))
    l = r.nombre_("Escuela", "CabinSketch-Bold", 1.8, 5.2, 0.85, -0.05, (255, 255, 250), (236, 240, 226), (26, 54, 40), 0.04, fondo=t, luz=0, poros=(178, 194, 176))
    r.figura(lapiz(), 0.1, -3.5, 0.05, 0.4)
    return armar(r, t, l)


# --- Party Club Sahur: letras sueltas en la fachada, sin tablero ------------------------------------------------------
LUCES, TIPO = {}, {"space": {}, "providers": []}


def con_luz(nombre, im, cara, ruta=None):
    """La cara de delante, otra vez, como texto: el juego oscurece los objetos según hacia dónde miran, también de noche y con toda la luz, y las letras no. Va en un tipo de letra propio, un trozo del dibujo por letra, y `Comercios.java` la pone delante del modelo.
    `cara`: la del modelo, que dice dónde cae el dibujo. Con sombreadores no hace falta, porque iluminan mejor el modelo: el cliente la esconde (EntityRenderDispatcherMixin.java)."""
    partes = -(-im.width // 256)  # lo más ancho que admite una letra
    w, t, letras = im.width // partes, "", ""
    for i in range(partes):
        letra, hueco = chr(0xE000 + len(TIPO["space"])), chr(0xE100 + len(TIPO["space"]))
        # Cada letra avanza lo que tiene dibujado y un punto más: el hueco lo deja en lo que mide su trozo.
        TIPO["space"][hueco] = w - 1 - im.crop((i * w, 0, (i + 1) * w, im.height)).getchannel("A").getbbox()[2]
        t, letras = t + letra + hueco, letras + letra
    TIPO["providers"].append({"type": "bitmap", "file": ruta or f"calvoscraft:item/rotulo/{nombre}.png", "height": im.height, "ascent": im.height // 2, "chars": [letras]})
    (x0, _, _), (x1, y1, z), (u0, v0, u1, _) = cara["from"], cara["to"], cara["faces"]["south"]["uv"]
    punto = (x1 - x0) / (u1 - u0) * 16 / im.width  # lo que mide un punto del dibujo en el modelo
    LUCES[f"rotulo/{nombre}"] = {"texto": t, "punto": round(punto / 16, 6), "x": round((x0 - 8 + (im.width / 2 - u0 * im.width / 16) * punto) / 16, 5), "y": round((y1 - 8 - (im.height // 2 - v0 * im.height / 16) * punto) / 16, 5), "z": round((z - 8) / 16, 5)}


def lamina_de_luz(nombre, a, color, w, h):
    """Luz que da en la pared: una lámina que se apaga hacia los bordes. El juego no dibuja lo que tiene menos de un 10 % de opacidad: antes de llegar, el color ya es el de la pared, para que no se vea el corte."""
    a = np.clip(a, 0, 1)
    k = np.clip((a - 0.1) / 0.35, 0, 1)[..., None]
    pared = np.array((64, 48, 30), float)  # el nogal de la fachada, a la sombra de las letras
    Image.fromarray(np.dstack([pared + (np.array(color, float) - pared) * k, a * 255]).astype("uint8"), "RGBA").save(RES / f"textures/item/rotulo/{nombre}.png", optimize=True)
    u = 48 / max(w, h)
    e = {"shade": False, "from": [round(8 - w * u / 2, 3), round(8 - h * u / 2, 3), 8], "to": [round(8 + w * u / 2, 3), round(8 + h * u / 2, 3), 8], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#c0"}}}
    escribir(nombre, {"c0": f"calvoscraft:item/rotulo/{nombre}"}, [e])
    con_luz(nombre, Image.open(RES / f"textures/item/rotulo/{nombre}.png"), e)


def sahur():
    """Las letras, lo que dice debajo, el resplandor de detrás y el marco de la puerta. Medidas en ciudad/sahur.py."""
    letras = []
    for nombre, w, h, ancho, grueso in (("sahur", 11, 4.6, 10.6, 0.6), ("sahur_torre", 5, 2.1, 4.8, 0.3)):  # la fachada y la torre de la escalera, por detrás
        r = Rotulo(nombre, w, h)
        f = r.letra("SAHUR", "Anton-Regular", 6, ancho)
        im = r.lienzo()
        x0, y0, x1, y1 = f.getbbox("SAHUR")
        ImageDraw.Draw(im).text((im.width / 2 - (x0 + x1) / 2, im.height / 2 - (y0 + y1) / 2), "SAHUR", font=f, fill=(255, 255, 255, 255))
        r.capa(bisel(im.copy(), 0, 30, 4), grueso, grueso, 0.55)
        letras.append((r, im))
    r, m = letras[0]
    c = Rotulo("sahur_club", 11, 0.7)
    q, f = c.lienzo(), ImageFont.truetype(str(LETRAS / "Poppins-ExtraBold.ttf"), c.r(0.5))
    anchos, aire, d = [f.getlength(t) for t in "PARTY CLUB"], c.r(0.42), ImageDraw.Draw(q)
    x = (q.width - sum(anchos) - aire * 9) / 2
    for t, a in zip("PARTY CLUB", anchos):
        d.text((x, q.height / 2), t, font=f, fill=(255, 255, 255, 255), anchor="lm")
        x += a + aire
    c.capa(bisel(q, 0, 30, 3), 0.14, 0.14, 0.5)
    # El resplandor: la silueta de las letras, desenfocada.
    w, h, u = 16, 10, 16
    luz = Image.new("L", (w * u, h * u))
    s = m.getchannel("A").resize((11 * u, round(4.6 * u)), Image.LANCZOS)
    luz.paste(s, ((luz.width - s.width) // 2, (luz.height - s.height) // 2))
    a = sum(np.asarray(luz.filter(ImageFilter.GaussianBlur(0.55 * u * k)), float) * p for k, p in ((0.35, 0.5), (1, 0.9), (2.2, 0.9)))
    lamina_de_luz("sahur_halo", a / a.max() * 0.95, (255, 40, 140), w, h)
    # El marco de luz de la puerta.
    rosa, g, u, cara = (255, 226, 242, 255), 0.28, 48 / 6, {"uv": [0, 0, 16, 16], "texture": "#c0"}
    Image.new("RGBA", (16, 16), rosa).save(RES / "textures/item/rotulo/sahur_marco.png", optimize=True)
    liston = lambda x0, y0, x1, y1: {"shade": False, "from": [round(8 + x0 * u, 3), round(8 + y0 * u, 3), 8], "to": [round(8 + x1 * u, 3), round(8 + y1 * u, 3), round(8 + 0.22 * u, 3)], "faces": {n: cara for n in ("south", "east", "west", "up", "down")}}
    escribir("sahur_marco", {"c0": "calvoscraft:item/rotulo/sahur_marco"}, [liston(-2.5 - g, -2, -2.5, 2.5 + g), liston(2.5, -2, 2.5 + g, 2.5 + g), liston(-2.5, 2.5, 2.5, 2.5 + g)])
    im = Image.new("RGBA", (139, 119), rosa)  # de frente, a 25 puntos por bloque
    im.paste((0, 0, 0, 0), (7, 7, 132, 119))
    im.save(RES / "textures/font/sahur_marco.png", optimize=True)
    con_luz("sahur_marco", im, liston(-2.5 - g, 2.5 + g - 4.76, 2.5 + g, 2.5 + g), "calvoscraft:font/sahur_marco.png")
    for q in (r, letras[1][0], c):
        q.plena = True
    return [r, letras[1][0], c]


def inc():
    r = calle("inc")
    marino, azul = (18, 50, 86), (42, 124, 184)
    t = tablero(r, "suave", ((marino, 0.08), (azul, 0.12), (marino, 0.04)), (236, 243, 249))
    l = r.nombre_("Calvos Inc.", "Poppins-ExtraBoldItalic", 1.5, 6.1, 1.25, 0, BLANCO, (186, 208, 228), marino, 0.09, fondo=t, luz=40)
    # El logotipo oficial, sin redibujarlo.
    r.estampa(Image.open(LOGO).convert("RGBA").resize((176, 176), Image.LANCZOS), -3.45, 0.14, 2.9, 0.42)
    return armar(r, t, l)


def spa():
    r = calle("spa")
    t = tablero(r, "canto", (((168, 158, 140), 0.1), ((238, 232, 218), 0.08)), (120, 176, 164))
    l = r.nombre_("Spa", "Parisienne-Regular", 2.3, 4.6, 1.0, 0.02, (255, 255, 250), (232, 246, 236), (58, 104, 98), 0.05, fondo=t, luz=0)
    r.figura(loto(), 0.112, -2.6, 0.05, 0.3)
    return armar(r, t, l)


def burger():
    r = calle("burger")
    t = tablero(r, "pildora", (((250, 200, 56), 0.12), (BLANCO, 0.06)), (200, 40, 36))
    l = r.nombre_("Calvoburger", "Bangers-Regular", 1.6, 6.3, 1.1, 0, (255, 236, 120), (250, 168, 34), (92, 12, 16), 0.08, fondo=t)
    r.figura(hamburguesa(), 0.112, -3.65, 0.02, 0.9)
    return armar(r, t, l)


def sastreria():
    r = calle("sastreria")

    def puntadas(d):
        for i in range(24):
            x = -4.4 + i * 0.38
            for y in (-0.93, 0.93):
                d.line(r.b(x, y, x + 0.22, y), (255, 236, 242, 255), r.r(0.05))
        for i in range(4):
            for x in (-4.72, 4.72):
                d.line(r.b(x, -0.66 + i * 0.38, x, -0.46 + i * 0.38), (255, 236, 242, 255), r.r(0.05))
    t = tablero(r, "suave", (((120, 32, 74), 0.08),), (196, 72, 124), pinta=puntadas)
    l = r.nombre_("Sastrería", "Pacifico-Regular", 1.5, 6.0, 1.05, -0.06, (255, 250, 246), (255, 214, 224), (92, 20, 54), fondo=t)
    r.figura(hilo(), 0.105, -3.5, 0, 0.62)
    return armar(r, t, l)


def juguetes():
    r = calle("juguetes")

    def cielo(d):
        for x, y in ((-1.6, -0.7), (3.9, 0.7), (1.4, 0.85), (4.2, -0.75)):
            for a, b_, m in ((0, 0, 0.24), (0.26, 0.06, 0.2), (-0.26, 0.06, 0.18)):
                d.ellipse(r.b(x + a - m, y + b_ - m * 0.8, x + a + m, y + b_ + m * 0.8), (236, 248, 255, 255))
    t = tablero(r, "suave", (((252, 206, 64), 0.12), (BLANCO, 0.05)), (84, 176, 232), pinta=cielo)
    f, x = r.letra("JUGUETES", "LuckiestGuy-Regular", 1.45, 6.2), -2.2
    m = r.lienzo()
    for i, q in enumerate("JUGUETES"):
        ancho = f.getlength(q) / r.U
        y = 0.1 + (-0.09 if i % 2 else 0.09)
        r.texto(t, q, f, x + 0.04, y + 0.05, (24, 52, 92, 255), (24, 52, 92, 255), 0.09, "lm")
        r.texto(m, q, f, x, y, ((232, 58, 52), (255, 210, 60), (96, 190, 70), (255, 140, 40), (178, 84, 206), (250, 110, 160))[i % 6] + (255,), None, 0, "lm")
        x += ancho
    r.figura(osito(), 0.108, -3.65, 0, 0.42)
    return armar(r, t, (bisel(m, 110, 70, 4), 0.28))


def museo():
    r = calle("museo")
    t = tablero(r, "recta", (((150, 104, 40), 0.06), (ORO, 0.12), ((150, 104, 40), 0.05)), (116, 28, 36))
    l = r.nombre_("Museo del Peine", "Forum-Regular", 1.35, 6.4, 1.1, -0.02, (255, 244, 208), (236, 190, 96), (62, 12, 20), fondo=t)
    r.figura(peine(), 0.1, -3.55, 0, 0.26)
    return armar(r, t, l)


def torre():
    r = calle("torre", 14, 2.5, 256 / 14)
    t = tablero(r, "recta", ((ORO, 0.09), ((26, 28, 36), 0.08), (ORO, 0.04)), (40, 44, 56))
    l = r.nombre_("Torre Calva", "CinzelDecorative-Bold", 1.5, 9.0, 1.0, 0, (255, 240, 190), (214, 156, 60), (14, 14, 20), fondo=t)
    r.figura(rascacielos(), 0.105, -5.3, -0.1, 0.4)
    return armar(r, t, l)


def inmobiliaria():
    r = calle("inmobiliaria", 5, 1.25, 38.4)
    t = tablero(r, "suave", ((BLANCO, 0.05), ((24, 44, 92), 0.04)), (44, 82, 150), 0.07, 0.11, mx=0.03, my=0.03)
    r.figura(casa(), 0.052, -1.9, 0, 0.22)
    return armar(r, t, r.nombre_("Inmobiliaria", "Righteous-Regular", 0.62, 3.4, 0.55, 0, (255, 255, 250), (255, 222, 140), (16, 28, 62), 0.03, 0.13, t), 0.07, 0.11)


def sierra_y_abetos():
    f = Figura()
    for i, (a, c) in enumerate(((9, "gris"), (7.6, "gris"), (6.2, "gris"), (4.8, "plata"), (3.4, "blanco"), (2, "blanco"), (0.8, "blanco"))):
        f.caja(-a + 1, -7 + i * 2.1, a + 1, -4.9 + i * 2.1, -2, 2.4 - i * 0.2, c)
    for x, y, k in ((-6.6, -8, 1), (7.4, -8, 0.8)):  # un abeto a cada lado
        f.caja(x - 0.7 * k, y, x + 0.7 * k, y + 2.4 * k, 3, 4.2, "nogal")
        for i, a in enumerate((4, 3.1, 2.1, 1)):
            f.caja(x - a * k, y + (2 + i * 2.6) * k, x + a * k, y + (4.7 + i * 2.6) * k, 2.4, 5 - i * 0.3, "bosque" if i % 2 == 0 else "verde")
    return f


def mata(im, r, x0, x1, y, alto, tonos, semilla, flores=(), cada=0.14):
    """Musgo u hojas que caen por un borde de la plancha: y es el borde, hacia abajo."""
    d, z = ImageDraw.Draw(im), random.Random(semilla)
    x = x0
    while x < x1:
        a = alto * (0.45 + 0.55 * z.random())
        for j in range(4):
            m, c = z.uniform(0.09, 0.15), tonos[min(len(tonos) - 1, j)]
            q = y + a * (1 - j / 4) - 0.05
            d.ellipse(r.b(x + z.uniform(-0.06, 0.06) - m, q - m, x + m, q + m), c + (255,))
        x += cada
    for i in range(round((x1 - x0) * 1.6) if flores else 0):
        x, q, m, c = z.uniform(x0, x1), y + z.uniform(0, alto * 0.7), 0.1, flores[i % len(flores)]
        for a, b_ in ((-m, 0), (m, 0), (0, -m), (0, m)):
            d.ellipse(r.b(x + a - 0.07, q + b_ - 0.07, x + a + 0.07, q + b_ + 0.07), c + (255,))
        d.ellipse(r.b(x - 0.05, q - 0.05, x + 0.05, q + 0.05), (255, 226, 120, 255))


def portal_salvaje():
    """Un tablón con su corteza, mal cortado a propósito, al que le ha crecido el bosque."""
    r = calle("portal_salvaje")
    z = random.Random(3)
    onda = [z.uniform(0.0, 0.16) for _ in range(44)]

    def silueta(dentro):
        arriba = [(-4.85 + i * 9.7 / 21, -1.02 + onda[i] + dentro) for i in range(22)]
        abajo = [(4.85 - i * 9.7 / 21, 1.12 - onda[22 + i] - dentro) for i in range(22)]
        p = [(max(-4.85 + dentro * 1.6, min(4.85 - dentro * 1.6, x)), y) for x, y in arriba + abajo]
        return [v for q in p for v in r.b(*q)]
    t = r.lienzo()
    ImageDraw.Draw(t).polygon(silueta(0), (66, 44, 28, 255))
    dentro = r.lienzo()
    ImageDraw.Draw(dentro).polygon(silueta(0.14), (255, 255, 255, 255))
    r.madera(dentro, -1.1, 1.1, (146, 98, 58), 12, 3)
    t.alpha_composite(dentro)
    t = bisel(t, 60, 90, 6)
    l = r.nombre_("Mundo Salvaje", "AlfaSlabOne-Regular", 1.5, 6.9, 1.02, 0.08, (255, 246, 214), (240, 206, 140), (44, 28, 18), 0.07, 0.34, t)
    verdes = ((44, 92, 40), (70, 130, 48), (104, 164, 60), (146, 196, 84))
    mata(t, r, -4.8, -1.2, -1.06, 0.34, verdes, 5, ((246, 240, 232), (232, 120, 160)))
    mata(t, r, 2.6, 4.85, -1.06, 0.42, verdes, 6, ((246, 240, 232), (150, 120, 226)))
    r.figura(sierra_y_abetos(), 0.108, -3.7, 0.02, 0.28)
    return armar(r, t, l, 0.14, 0.26)


def portal_parcela():
    """Tablas blancas con marco de madera y un rosal que lo abraza."""
    r = calle("portal_parcela")
    t = tablero(r, "suave", (((120, 78, 44), 0.08), ((170, 118, 70), 0.1), ((110, 70, 40), 0.04)), lambda im: r.madera(im, -0.95, 0.95, (238, 232, 218), 21, 4))
    l = r.nombre_("Tu Parcela", "OleoScript-Bold", 1.75, 6.2, 1.0, 0, (70, 132, 74), (38, 88, 56), (255, 252, 244), 0.05, 0.34, t, 60)
    verdes = ((50, 104, 52), (76, 140, 62), (116, 172, 84), (150, 198, 104))
    rosas = ((240, 128, 160), (250, 196, 212), (226, 84, 120))
    mata(t, r, 2.9, 4.8, -1.16, 0.44, verdes, 8, rosas)
    mata(t, r, -4.8, -3.2, 0.72, 0.4, verdes, 9, rosas)
    r.figura(casa(), 0.112, -3.65, 0.02, 0.36)
    return armar(r, t, l)


def corneta(lado=64):
    """El emblema del correo: la corneta de los carteros de antes, con una vuelta de tubo, la boquilla a un lado y la campana al otro."""
    k = lado * 8
    im = Image.new("RGBA", (k, k))
    d, oro, sombra = ImageDraw.Draw(im), (255, 206, 30, 255), (206, 146, 8, 255)
    p = lambda *v: [q * k for q in v]
    d.ellipse(p(0.01, 0.01, 0.99, 0.99), (255, 244, 200, 255))
    d.ellipse(p(0.045, 0.045, 0.955, 0.955), (14, 52, 128, 255))
    g = Image.new("RGBA", (k, k))
    d = ImageDraw.Draw(g)
    d.ellipse(p(0.27, 0.27, 0.63, 0.63), None, oro, round(0.075 * k))
    d.arc(p(0.3, 0.3, 0.6, 0.6), 200, 330, sombra, round(0.02 * k))
    curva = [(0.42 + 0.36 * t, 0.034 + 0.145 * t ** 2.8) for t in (i / 24 for i in range(25))]
    d.polygon([v for q in [(a, 0.6 - b_) for a, b_ in curva] + [(a, 0.6 + b_) for a, b_ in curva[::-1]] for v in p(*q)], oro)
    d.ellipse(p(0.74, 0.415, 0.86, 0.785), oro)
    d.ellipse(p(0.765, 0.455, 0.84, 0.745), sombra)
    d.polygon(p(0.46, 0.566, 0.16, 0.578, 0.16, 0.622, 0.46, 0.634), oro)
    d.rounded_rectangle(p(0.12, 0.545, 0.17, 0.655), 0.015 * k, oro)
    im.alpha_composite(g.rotate(24, Image.BICUBIC, translate=(0, round(-0.01 * k))))
    return im.resize((lado, lado), Image.LANCZOS)


def paqueteria():
    """Los colores del correo de toda la vida, con un emblema propio: no lleva la marca de nadie."""
    r = calle("paqueteria", 5, 1.25, 38.4)
    azul, amarillo = (14, 52, 128), (255, 204, 24)
    t = tablero(r, "suave", ((azul, 0.05), (BLANCO, 0.035)), amarillo, 0.07, 0.11, mx=0.03, my=0.03)
    l = r.nombre_("Paquetería", "LilitaOne-Regular", 0.76, 3.3, 0.6, 0, (24, 74, 164), (10, 38, 104), (255, 240, 170), 0.02, 0.11, t, 30)
    r.estampa(corneta(), -1.78, 0.02, 1.22, 0.16, 0.08)
    return armar(r, t, l, 0.07, 0.11)


# --- Los carteles de dentro -------------------------------------------------------------------------------------
PX_DENTRO = 128 / 3
TONOS = {  # fondo, título, resto y marco de las láminas de cada comercio
    "cine": ((140, 24, 30), (255, 220, 120), (255, 240, 226), ORO), "radio": ((22, 112, 126), (255, 214, 110), (236, 252, 250), BLANCO), "libreria": ((240, 226, 192), (118, 40, 36), (70, 44, 30), (92, 58, 36)),
    "peluqueria": ((246, 246, 240), (196, 40, 40), (34, 46, 74), (44, 92, 178)), "sushi": ((250, 240, 220), (196, 36, 40), (40, 30, 30), (30, 26, 28)), "escuela": ((250, 244, 214), (44, 92, 178), (60, 60, 70), (150, 104, 60)),
    "fiestas": ((58, 28, 92), (255, 224, 120), (250, 226, 244), ORO), "inc": ((246, 248, 250), (22, 120, 138), (44, 62, 88), (92, 100, 112)), "spa": ((236, 240, 228), (58, 118, 108), (84, 96, 84), (190, 160, 110)),
    "sastreria": ((250, 226, 234), (166, 44, 96), (110, 52, 78), (196, 72, 124)), "juguetes": ((84, 176, 232), (255, 232, 90), (255, 255, 255), (232, 58, 52)), "burger": ((200, 40, 36), (255, 220, 90), (255, 246, 226), (250, 200, 56)),
}
FUENTES = {"cafe": "OleoScript-Bold", "armeria": "NewRocker-Regular", "cine": "Limelight-Regular", "hotel": "Federo-Regular", "taller": "AlfaSlabOne-Regular", "pizza": "Lobster-Regular", "radio": "Shrikhand-Regular", "bazar": "Aladin-Regular",
           "banco": "AlfaSlabOne-Regular", "bar": "Rye-Regular", "libreria": "IMFeENsc28P", "peluqueria": "Sancreek-Regular", "sushi": "Shojumaru-Regular", "escuela": "CabinSketch-Bold", "fiestas": "Pacifico-Regular", "inc": "Poppins-ExtraBoldItalic",
           "spa": "Parisienne-Regular", "burger": "Bangers-Regular", "sastreria": "Pacifico-Regular", "juguetes": "LuckiestGuy-Regular", "museo": "Forum-Regular", "torre": "CinzelDecorative-Bold"}


def cartel(comercio, n, forma, titulo, resto):
    r = Rotulo(f"{comercio}_{'id'[n]}", 3, 1.5 if resto.count("\n") else 1.125, PX_DENTRO)
    fuente = FUENTES[comercio]
    lineas = resto.count("\n") + 1 if resto else 0

    def escribe(im, c_titulo, c_resto, fuente=fuente, ancho=2.6, grueso=0.0, borde=None):
        dos = "\n" in titulo
        alto = 0.42 if dos else 0.62 if not lineas else 0.46 if lineas == 1 else 0.52
        f = r.letra(titulo, fuente, alto, ancho)
        y = 0 if not lineas else -0.2 if lineas == 1 else -0.34
        ImageDraw.Draw(im).multiline_text(r.b(0, y), titulo, font=f, fill=c_titulo + (255,), anchor="mm", align="center", spacing=r.r(0.02), stroke_width=r.r(grueso), stroke_fill=(borde or c_titulo) + (255,))
        if lineas:
            g = r.letra(resto, "PatrickHand-Regular", 0.33 if lineas == 1 else 0.36, ancho)
            ImageDraw.Draw(im).multiline_text(r.b(0, 0.25 if lineas == 1 else 0.3), resto, font=g, fill=c_resto + (255,), anchor="mm", align="center", spacing=r.r(-0.02))

    if forma == "pizarra":
        im = tablero(r, "recta", (((140, 94, 54), 0.07), ((96, 62, 36), 0.02)), (34, 48, 44), mx=0.02, my=0.02)
        z, d = random.Random(titulo), ImageDraw.Draw(im)
        for _ in range(40):
            x, y = z.uniform(-1.3, 0.9), z.uniform(-0.4, 0.4)
            d.line(r.b(x, y, x + z.uniform(0.1, 0.4), y), (42, 58, 53, 255), FINO)
        escribe(im, (255, 214, 120), (240, 240, 230))
    elif forma == "tabla":
        im = r.lienzo()
        ImageDraw.Draw(im).rounded_rectangle(r.b(-1.46, -0.52, 1.46, 0.52), r.r(0.1), (255, 255, 255, 255))
        r.madera(im, -0.52, 0.52, (150, 100, 58), titulo)
        im = bisel(im, 70, 90, 6)
        remaches(r, ((-1.34, -0.4), (1.34, -0.4), (-1.34, 0.4), (1.34, 0.4)), radio=0.045)(ImageDraw.Draw(im))
        escribe(im, (52, 28, 16), (52, 28, 16), ancho=2.5)
    elif forma == "placa":
        c = {"hotel": (30, 50, 96), "banco": (92, 70, 32), "museo": (116, 28, 36), "torre": (40, 44, 56), "libreria": (60, 34, 22)}[comercio]
        im = tablero(r, "suave", (((150, 104, 40), 0.03), (ORO, 0.05), ((150, 104, 40), 0.02)), c, mx=0.03, my=0.04)
        escribe(im, (255, 226, 150), (250, 238, 210))
    elif forma == "lamina":
        fondo, c1, c2, marco = TONOS[comercio]
        im = tablero(r, "recta", ((marco, 0.07), (tuple(v * 3 // 4 for v in fondo), 0.02)), fondo, mx=0.02, my=0.02)
        escribe(im, c1, c2, grueso=0.02 if comercio == "juguetes" else 0, borde=(24, 52, 92))
    elif forma == "papel":
        im = r.lienzo()
        d = ImageDraw.Draw(im)
        d.polygon([v for p in ((-1.4, -0.5), (1.36, -0.46), (1.42, 0.5), (0.4, 0.46), (0.1, 0.52), (-1.36, 0.48)) for v in r.b(*p)], (240, 232, 208, 255))
        im = bisel(im, 40, 70, 4)
        d = ImageDraw.Draw(im)
        for x in (-1.2, 1.2):
            d.polygon(r.b(x - 0.18, -0.52) + r.b(x + 0.18, -0.46) + r.b(x + 0.16, -0.32) + r.b(x - 0.2, -0.38), (206, 196, 160, 255))
        escribe(im, (196, 40, 40), (60, 60, 70), "PatrickHand-Regular")
    elif forma == "cartelera":
        fondo, c1, c2, marco = TONOS[comercio]
        im = tablero(r, "suave", ((marco, 0.1),), fondo, mx=0.02, my=0.02)
        d = ImageDraw.Draw(im)
        for i in range(1, 16):
            for y in (0.07 - r.h / 2, r.h / 2 - 0.07):
                x = -1.36 + i * 0.17
                d.ellipse(r.b(x - 0.035, y - 0.035, x + 0.035, y + 0.035), (255, 250, 214, 255) if (i + (y > 0)) % 2 else (200, 130, 40, 255))
        escribe(im, c1, c2, ancho=2.5)
    elif forma == "bailar":
        im, f = r.lienzo(), r.letra(titulo, fuente, 0.72, 2.75)
        r.texto(im, titulo, f, 0, -0.02, (92, 44, 142, 255), (92, 44, 142, 255), 0.055)
        r.texto(im, titulo, f, 0, -0.02, (255, 224, 120, 255))
    elif forma == "grafico":
        im = tablero(r, "recta", (((92, 100, 112), 0.05),), (246, 248, 250), mx=0.02, my=0.02)
        d = ImageDraw.Draw(im)
        r.texto(im, titulo, r.letra(titulo, fuente, 0.24, 2.4), 0, -0.36, (22, 34, 54, 255))
        d.line(r.b(-1.25, -0.2, -1.25, 0.42) + r.b(1.25, 0.42), (92, 100, 112, 255), 2 * FINO)
        p = [(-1.2, -0.12), (-0.7, -0.04), (-0.3, 0.1), (0.1, 0.06), (0.5, 0.26), (1.15, 0.38)]  # se venden cada vez menos
        d.line([v for q in p for v in r.b(*q)], (214, 48, 44, 255), 4 * FINO, "curve")
        for i in range(5):
            d.rectangle(r.b(-1.1 + i * 0.46, 0.4 - 0.42 + i * 0.09, -0.86 + i * 0.46, 0.4), (150, 214, 224, 255))
        d.line([v for q in p for v in r.b(*q)], (214, 48, 44, 255), 4 * FINO, "curve")
    r.capa(im, 0.06, 0.08)
    return r


def encerado():
    """La pizarra de la escuela, de pared a pared."""
    r = Rotulo("escuela_d", 6, 1.95, 128 / 6)
    im = tablero(r, "recta", (((150, 104, 60), 0.1),), (38, 84, 62), mx=0.02, my=0.02)
    tiza(r, ImageDraw.Draw(im), random.Random(2), 60, (-2.8, -0.7, 2.2, 0.8))
    r.texto(im, "12 × 12 = 144", r.letra("12 × 12 = 144", "PatrickHand-Regular", 0.62, 3.2), -1.15, -0.42, (246, 246, 236, 255))
    r.texto(im, "Deberes: ninguno", r.letra("Deberes: ninguno", "PatrickHand-Regular", 0.6, 3.6), -0.95, 0.35, (255, 226, 130, 255))
    d = ImageDraw.Draw(im)
    d.polygon(r.b(1.4, 0.55) + r.b(2.6, 0.55) + r.b(1.4, -0.55), outline=(170, 220, 240, 255), width=2 * FINO)
    r.capa(im, 0.06, 0.08)
    return r


def pantalla():
    """La del cine: la cuenta atrás de las películas antiguas."""
    r = Rotulo("pantalla", 6, 3, 128 / 6)
    im = r.lienzo()
    d = ImageDraw.Draw(im)
    d.rectangle(r.b(-3, -1.5, 3, 1.5), (232, 226, 206, 255))
    d.pieslice(r.b(-3.4, -3.4, 3.4, 3.4), -90, 38, (206, 198, 174, 255))
    for m in (1.3, 1.1):
        d.ellipse(r.b(-m, -m, m, m), outline=(60, 54, 48, 255), width=2 * FINO)
    d.line(r.b(-3, 0, 3, 0), (60, 54, 48, 255), FINO)
    d.line(r.b(0, -1.5, 0, 1.5), (60, 54, 48, 255), FINO)
    r.texto(im, "3", r.letra("3", "AlfaSlabOne-Regular", 1.7, 2), 0, -0.02, (40, 34, 32, 255))
    r.capa(im, 0.04, 0.04, 0.3)
    return r


def jukebox():
    """Tocadiscos de monedas: cuerpo de madera, arcos de luz y rejilla."""
    r = Rotulo("jukebox", 2, 3, 32)

    def arcada(m, c):
        im = r.lienzo()
        d = ImageDraw.Draw(im)
        d.ellipse(r.b(-1 + m, -1.45 + m, 1 - m, 0.45 - m), c)
        d.rectangle(r.b(-1 + m, -0.5, 1 - m, 1.48), c)
        return im
    t = arcada(0.06, (255, 255, 255, 255))
    r.madera(t, -1.5, 1.5, (112, 56, 28), 9, 8)
    t = bisel(t, 60, 90, 6)
    for m, c in ((0.14, (255, 176, 40)), (0.25, (255, 74, 120)), (0.36, (70, 226, 236))):
        q = arcada(m, c + (255,))
        d = ImageDraw.Draw(q)
        d.ellipse(r.b(-1 + m + 0.08, -1.45 + m + 0.08, 1 - m - 0.08, 0.45 - m - 0.08), (0, 0, 0, 0))
        d.rectangle(r.b(-1 + m + 0.08, -0.5, 1 - m - 0.08, 1.5), (0, 0, 0, 0))
        d.rectangle(r.b(-1, 1.22, 1, 1.5), (0, 0, 0, 0))
        t.alpha_composite(bisel(q, 150, 40, 3))
    d = ImageDraw.Draw(t)
    d.pieslice(r.b(-0.54, -1, 0.54, 0.08), 180, 360, (255, 226, 150, 255))
    d.rectangle(r.b(-0.54, -0.47, 0.54, -0.2), (255, 206, 120, 255))
    d.ellipse(r.b(-0.34, -0.82, 0.34, -0.26), (26, 24, 34, 255))
    d.ellipse(r.b(-0.1, -0.63, 0.1, -0.45), (226, 52, 70, 255))
    d.rounded_rectangle(r.b(-0.56, -0.12, 0.56, 0.28), r.r(0.05), (214, 218, 226, 255))
    for f in range(2):
        for k in range(6):
            x, y = -0.49 + k * 0.17, -0.06 + f * 0.16
            d.rectangle(r.b(x, y, x + 0.12, y + 0.1), ((250, 240, 214), (236, 72, 90), (72, 196, 216))[(k + f) % 3] + (255,))
    d.rounded_rectangle(r.b(-0.54, 0.4, 0.54, 1.16), r.r(0.08), (58, 30, 22, 255))
    for k in range(7):
        x = -0.46 + k * 0.14
        d.rectangle(r.b(x, 0.47, x + 0.07, 1.09), (232, 176, 72, 255))
    d.polygon(r.b(0, 0.52) + r.b(0.26, 0.78) + r.b(0, 1.04) + r.b(-0.26, 0.78), (236, 72, 90, 255))
    r.capa(t, 0, 1.1, 0.42)
    return r


# --- Lo demás que se ve dentro ----------------------------------------------------------------------------------
def panoplia():
    """Las armas de la pared de la armería, en un solo modelo de cinco bloques de ancho."""
    r = Rotulo("panoplia", 5, 1.2)
    # Cada una en su sitio: miden dos bloques y medio por unidad de tamaño, y entre el cartel y el techo hay menos de uno.
    for ruta, x, rol in (("arma/rey", -1.7, -62), ("arma/medianoche", 0, -90), ("arma/verbena", 1.7, 62)):
        r.ajena(ruta, 0.62, x, 0, 0.1, rol)
    return r


def panoplia_clasica():
    """Un escudo entre dos espadas, sobre el mostrador de Casilda."""
    r = Rotulo("panoplia_clasica", 5, 1.2)
    # El escudo, más pequeño: es tan alto como el hueco que queda entre el cartel y el techo.
    for ruta, x, y, tamano, rol in (("arma/larga", -1.7, 0, 0.62, -62), ("arma/cometa", 0, 0.05, 0.32, 0), ("arma/sable", 1.7, 0, 0.62, 62)):
        r.ajena(ruta, tamano, x, y, 0.1, rol)
    return r


def haz():
    """Los focos de la bola de espejos: varillas de luz que bajan hasta la pista."""
    f = Figura()
    for c, a, x, z in (("magenta", 22.5, 0, 0), ("cian", -22.5, 0, 0)):
        f.caja(-0.2, -16, 0.2, 0, -0.2, 0.2, c, ("z", a, (0, 0, 0)))
        f.caja(-0.2, -16, 0.2, 0, -0.2, 0.2, "amarillo" if a > 0 else "lima", ("x", a, (0, 0, 0)))
    return f


# --- Los hitos de los barrios (ciudad/hitos.py) -------------------------------------------------------------------
def aspas():
    """Las del molino, a medio bloque por punto: un palo, la vela de lona a un lado y sus listones."""
    f = Figura()
    for cuarto in range(4):
        def caja(x0, y0, x1, y1, z0, z1, color, sin=()):
            for _ in range(cuarto):
                x0, y0, x1, y1 = -y1, x0, -y0, x1
            f.caja(x0, y0, x1, y1, z0, z1, color, None, sin)
        caja(-0.35, 1, 0.35, 17, 0, 0.7, "nogal")
        caja(0.35, 4, 3.3, 16.4, 0.25, 0.4, "crema", ("up", "down", "east", "west"))
        caja(3.1, 3.8, 3.5, 16.7, 0.1, 0.6, "madera")
        for y in (4, 7.1, 10.2, 13.3, 16.4):
            caja(-1, y - 0.2, 3.5, y + 0.2, 0.45, 0.65, "madera", ("east", "west"))
    return f.caja(-1.3, -1.3, 1.3, 1.3, -0.4, 1.2, "nogal").caja(-0.6, -0.6, 0.6, 0.6, 1.2, 1.8, "oro")


def esfera():
    """La de la Torre del Reloj: 11 bloques, a 16 puntos por bloque. Aro dorado, minutos, números romanos y una roseta en el centro."""
    n, f = 176, 4
    im = Image.new("RGBA", (n * f, n * f))
    d, c = ImageDraw.Draw(im), n * f / 2
    azul, crema, sombra, oro, claro, bronce = (30, 40, 82), (252, 244, 218), (236, 220, 178), (226, 172, 58), (255, 222, 120), (150, 98, 32)

    def disco(r, color):
        d.ellipse((c - r * f, c - r * f, c + r * f - 1, c + r * f - 1), color + (255,))

    def punto(r, g):
        g = math.radians(g)
        return c + math.sin(g) * r * f, c - math.cos(g) * r * f

    for r, color in ((88, bronce), (86, oro), (83, claro), (81, bronce), (80, azul), (72, oro), (70.5, crema)):
        disco(r, color)
    for k in range(60):
        g = k * 6
        if k % 5:
            x, y = punto(76, g)
            d.ellipse((x - 1.1 * f, y - 1.1 * f, x + 1.1 * f, y + 1.1 * f), claro + (255,))
        else:
            d.polygon([v for r, a in ((79.4, 0), (76, 2.4), (72.4, 0), (76, -2.4)) for v in punto(r, g + a)], claro + (255,))
    letra = ImageFont.truetype(str(LETRAS / "Forum-Regular.ttf"), 19 * f)
    for k, t in enumerate(("XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI")):
        q = Image.new("RGBA", (60 * f, 60 * f))
        ImageDraw.Draw(q).text((30 * f, 30 * f), t, font=letra, fill=azul + (255,), anchor="mm", stroke_width=round(0.5 * f), stroke_fill=azul + (255,))
        q = q.rotate(-30 * k, Image.BICUBIC)
        x, y = punto(58.5, 30 * k)
        im.alpha_composite(q, (round(x - 30 * f), round(y - 30 * f)))
    for r, color in ((47, bronce), (46, oro), (44.5, crema)):
        disco(r, color)
    for k in range(12):  # la tracería: doce arcos apuntados que salen del centro
        g = 30 * k
        d.polygon([v for r, a in ((14, 0), (30, 9), (43, 0), (30, -9)) for v in punto(r, g)[:0] + punto(r, g + a)], sombra + (255,), oro + (255,), round(1.3 * f))
        d.line(punto(12, g + 15) + punto(44, g + 15), oro + (255,), round(1.2 * f))
    for r, color in ((15, bronce), (14, oro), (12, azul), (6, claro)):
        disco(r, color)
    t = im.resize((n, n), Image.LANCZOS)
    t.putalpha(t.getchannel("A").point(lambda v: 255 if v > 110 else 0))
    t.save(RES / "textures/item/rotulo/hito_esfera.png", optimize=True)
    escribir("hito_esfera", {"e": "calvoscraft:item/rotulo/hito_esfera"}, [{"shade": False, "from": [-16, -16, 8], "to": [32, 32, 8], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#e"}}}])


def aguja(largo, ancho):
    """De la Torre del Reloj, a una décima de bloque por punto, señalando a las doce."""
    f = Figura()
    f.caja(-ancho, -7, ancho, largo - 5, 0, 1, "negro").caja(-ancho * 1.8, largo - 10, ancho * 1.8, largo - 5, 0, 1, "negro").caja(-ancho * 0.7, largo - 5, ancho * 0.7, largo, 0, 1, "negro")
    return f.caja(-3, -3, 3, 3, 0, 1.6, "oro")


CALLE = [cafe, armeria, cine, hotel, taller, pizza, musica, bazar, banco, bar, libreria, peluqueria, sushi, escuela, inc, spa, burger, sastreria, juguetes, museo, torre, inmobiliaria, paqueteria]


def main():
    for c in ("models/item", "items", "textures/item"):
        shutil.rmtree(RES / c / "rotulo", ignore_errors=True)
    paleta()
    fuera = [f() for f in CALLE] + sahur() + [mercado("mercado_puesto", 5, 1.25, 38.4), portal_salvaje(), portal_parcela()]
    dentro = [encerado() if c[0] == "encerado" else cartel(q["id"], n, *c) for q in COMERCIOS.values() for n, c in enumerate(q["carteles"])] + [pantalla(), jukebox(), panoplia(), panoplia_clasica()]
    puntos = 0
    for r in fuera + dentro:
        r.guardar()
        puntos += sum(q[0].width * q[0].height for q in r.capas)
        assert r.caras <= CARAS, (r.nombre, r.caras)
    (RES / "font/rotulo_luz.json").write_text(json.dumps({"providers": [{"type": "space", "advances": TIPO["space"]}, *TIPO["providers"]]}, indent=1) + "\n")
    (RES.parents[1] / "calvoscraft/rotulos_luz.json").write_text(json.dumps(LUCES, indent=1) + "\n")
    gira = {n: suelta(f"gira_{n}", f, lado) for n, f, lado in (("moneda", esculpir_calle.moneda(), 0), ("poste", esculpir_calle.poste(), 0), ("bola", bola_espejos(), 10), ("peine", esculpir_calle.peine(), 0))}
    assert max(gira.values()) <= 250, gira
    assert max(suelta(f.__name__, f()) for f in (esculpir_calle.tren, esculpir_calle.herramientas)) <= 400
    suelta("haz", haz(), 34)
    assert suelta("hito_aspas", aspas(), 34.8) <= 250
    esfera()
    suelta("hito_horas", aguja(25, 2.4), 78)
    suelta("hito_minutos", aguja(38, 1.6), 78)
    print(len(fuera), "rótulos de calle y", len(dentro), "de dentro;", puntos, "puntos; caras:", {r.nombre: r.caras for r in fuera + dentro}, gira)
    assert puntos < 1_000_000
    if len(sys.argv) > 1:
        im = Image.new("RGB", (1560, 9 * 200 + 5 * 0 + 10 * 100), (120, 130, 140))
        for i, r in enumerate(fuera):
            q = r.muestra()
            q = q.resize((512, round(q.height * 512 / q.width)), 0)
            im.paste(q, (i % 3 * 520, i // 3 * 200), q)
        for i, r in enumerate(dentro):
            q = r.muestra()
            q = q.resize((255, round(q.height * 255 / q.width)), 0) if r.w > r.h else q
            im.paste(q, (i % 6 * 260, 1800 + i // 6 * 104), q)
        im.save(sys.argv[1])


if __name__ == "__main__":
    main()
