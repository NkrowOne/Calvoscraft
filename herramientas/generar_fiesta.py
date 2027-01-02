#!/usr/bin/env python3
"""Muebles y luces del Party Club Sahur: cajas con las caras dibujadas, muy pocos rectángulos por pieza.

  python3 herramientas/generar_fiesta.py [carpeta de recursos]

Medidas en bloques: x a la derecha de quien mira la pieza de frente, `y` hacia arriba desde el suelo y z hacia quien mira.
Cada pieza se guarda con la escala que devuelve `escribir` (fiesta.json): el modelo cabe siempre en los tres bloques que admite el juego.
Lo que se mueve al compás (pista y ecualizador) es una imagen animada: no manda nada por la red y, con Sodium, solo trabaja si está a la vista.
"""
import json
import math
import random
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

RAIZ = Path(__file__).resolve().parent.parent
RES = Path(sys.argv[1]) if len(sys.argv) > 1 else RAIZ / "mod/src/main/resources/assets/calvoscraft"
PX, SS = 32, 4  # puntos por bloque y cuántas veces más grande se dibuja antes de reducir
NOGAL, NOGAL2 = (92, 56, 36), (70, 41, 27)
NEGRO, GRAFITO, ACERO = (24, 25, 31), (44, 46, 56), (150, 156, 170)
COBRE, COBRE2, CREMA = (196, 118, 78), (142, 80, 54), (244, 226, 196)
CORAL, AMBAR, VIOLETA, TURQUESA = (242, 102, 92), (250, 178, 74), (142, 96, 214), (58, 182, 178)
FOCOS = [CORAL, AMBAR, VIOLETA, TURQUESA]


def mezcla(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


class Cara:
    """Lienzo de una cara, en bloques desde la esquina de arriba a la izquierda."""

    def __init__(self, w, h, color=None, px=PX):
        self.w, self.h, self.px, self.k = w, h, px, px * SS
        self.im = Image.new("RGBA", (max(1, round(w * self.k)), max(1, round(h * self.k))), (color + (255,)) if color else (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def b(self, *v):
        return [round(q * self.k) for q in v]

    def rect(self, x0, y0, x1, y1, c, r=0, a=255):
        self.d.rounded_rectangle(self.b(x0, y0, x1, y1), round(r * self.k), c + (a,)) if r else self.d.rectangle(self.b(x0, y0, x1, y1), c + (a,))
        return self

    def disco(self, x, y, r, c, a=255):
        self.d.ellipse(self.b(x - r, y - r, x + r, y + r), c + (a,))
        return self

    def linea(self, puntos, c, g, a=255):
        self.d.line(self.b(*[q for p in puntos for q in p]), c + (a,), max(1, round(g * self.k)), joint="curve")
        return self

    def poli(self, puntos, c, a=255):
        self.d.polygon(self.b(*[q for p in puntos for q in p]), c + (a,))
        return self

    def luz(self, arriba=1.12, abajo=0.82):
        """Un degradado suave de arriba abajo, para que no quede plano."""
        w, h = self.im.size
        v = Image.linear_gradient("L").resize((w, h))
        claro, oscuro = Image.new("RGB", (w, h), (255,) * 3), Image.new("RGB", (w, h), (0,) * 3)
        rgb, a = self.im.convert("RGB"), self.im.getchannel("A")
        rgb = Image.composite(Image.blend(rgb, oscuro, 1 - abajo), Image.blend(rgb, claro, arriba - 1), v)
        self.im = Image.merge("RGBA", (*rgb.split(), a))
        self.d = ImageDraw.Draw(self.im)
        return self

    def veta(self, c, n=9, semilla=1, tumbada=True):
        g = random.Random(semilla)
        for _ in range(n):
            q, fino = g.random(), g.uniform(0.008, 0.02)
            t = mezcla(self.im.getpixel((0, 0))[:3], c, g.uniform(0.35, 0.8))
            if tumbada:
                self.rect(0, q * self.h, self.w, q * self.h + fino, t)
            else:
                self.rect(q * self.w, 0, q * self.w + fino, self.h, t)
        return self

    def halo(self, x, y, r, c, fuerza=0.9):
        w, h = self.im.size
        m = Image.new("L", (w, h), 0)
        ImageDraw.Draw(m).ellipse(self.b(x - r * 0.55, y - r * 0.55, x + r * 0.55, y + r * 0.55), round(255 * fuerza))
        m = m.filter(ImageFilter.GaussianBlur(r * 0.3 * self.k))
        self.im.paste(Image.new("RGBA", (w, h), c + (255,)), (0, 0), m)
        self.d = ImageDraw.Draw(self.im)
        return self

    def pega(self, otra, x, y):
        self.im.alpha_composite(otra.im, tuple(self.b(x, y)))
        return self

    def final(self):
        return self.im.resize((max(1, round(self.w * self.px)), max(1, round(self.h * self.px))), Image.LANCZOS)


NORMAL = {"north": 0, "south": 0, "east": 2, "west": 2, "up": 1, "down": 1}


class Pieza:
    def __init__(self, nombre):
        self.nombre, self.cajas = nombre, []

    def caja(self, x0, y0, z0, x1, y1, z1, giro=None, **caras):
        """`caras`: frente, dorso, izq, der, arriba, abajo o `todo`. Un color o una Cara. Las que no se nombran no se dibujan."""
        nom = {"frente": "south", "dorso": "north", "izq": "west", "der": "east", "arriba": "up", "abajo": "down"}
        todo = caras.pop("todo", None)
        f = {nom[k]: v for k, v in caras.items() if v is not None}
        if todo is not None:
            for v in nom.values():
                f.setdefault(v, todo)
        for k in [k for k, v in f.items() if v == "no"]:
            del f[k]
        self.cajas.append(((x0, y0, z0, x1, y1, z1), giro, f))
        return self

    def escribir(self):
        lim = [min(c[0][i] for c in self.cajas) for i in range(3)] + [max(c[0][i + 3] for c in self.cajas) for i in range(3)]
        ancho = max(lim[3] - lim[0], lim[4] - lim[1], lim[5] - lim[2])
        medio = [(lim[i] + lim[i + 3]) / 2 for i in range(3)]
        e = ancho / 2.98
        u = lambda p, i: round((p - medio[i]) / e * 16 + 8, 4)
        # Se juntan las imágenes de las caras en una hoja, por filas, con un punto de margen repetido.
        hojas, sitio = {}, {}
        for _, _, f in self.cajas:
            for v in f.values():
                clave = id(v) if isinstance(v, Cara) else v
                if clave not in hojas:
                    hojas[clave] = v.final() if isinstance(v, Cara) else Image.new("RGBA", (4, 4), v + (255,))
        orden = sorted(hojas, key=lambda k: -hojas[k].height)
        area = sum((hojas[k].width + 2) * (hojas[k].height + 2) for k in orden)
        W = max(16, max(hojas[k].width for k in orden) + 2, math.ceil(math.sqrt(area) * 1.05))
        W = math.ceil(W / 16) * 16
        x = y = fila = 0
        for k in orden:
            w, h = hojas[k].width + 2, hojas[k].height + 2
            if x + w > W:
                x, y, fila = 0, y + fila, 0
            sitio[k], x, fila = (x + 1, y + 1), x + w, max(fila, h)
        H = math.ceil((y + fila) / 16) * 16
        hoja = Image.new("RGBA", (W, H))
        for k in orden:
            im, (a, b) = hojas[k], sitio[k]
            for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                hoja.paste(im, (a + dx, b + dy))
            hoja.paste(im, (a, b))
        elementos = []
        for (x0, y0, z0, x1, y1, z1), giro, f in self.cajas:
            caras = {}
            for n, v in f.items():
                k = id(v) if isinstance(v, Cara) else v
                (a, b), im = sitio[k], hojas[k]
                caras[n] = {"uv": [round(a / W * 16, 4), round(b / H * 16, 4), round((a + im.width) / W * 16, 4), round((b + im.height) / H * 16, 4)], "texture": "#p"}
            q = {"from": [u(x0, 0), u(y0, 1), u(z0, 2)], "to": [u(x1, 0), u(y1, 1), u(z1, 2)], "faces": caras}
            if giro:
                eje, ang, c = giro
                q["rotation"] = {"origin": [u(c[0], 0), u(c[1], 1), u(c[2], 2)], "axis": eje, "angle": ang}
            elementos.append(q)
        self._guardar(hoja, elementos)
        return {"e": round(e, 4), "alza": round(medio[1], 4), "x": round(medio[0], 4), "z": round(medio[2], 4), "caras": sum(len(q["faces"]) for q in elementos), "puntos": W * H,
                "ancho": round(lim[3] - lim[0], 2), "fondo": round(lim[5] - lim[2], 2), "alto": round(lim[4], 2)}

    def _guardar(self, hoja, elementos, animada=None):
        t = f"calvoscraft:item/fiesta/{self.nombre}"
        guarda(self.nombre, {"textures": {"p": t, "particle": t}, "elements": elementos}, hoja, animada)


def guarda(nombre, modelo, hoja, animada=None):
    for c in ("models/item/fiesta", "items/fiesta", "textures/item/fiesta"):
        (RES / c).mkdir(parents=True, exist_ok=True)
    if nombre in ICONOS:
        modelo = {**modelo, "gui_light": "front", "display": {"gui": {"scale": [0.34] * 3}}}
    if nombre in EN_MANO:
        modelo = {**modelo, "display": {"thirdperson_righthand": EN_MANO[nombre]}}
    (RES / f"models/item/fiesta/{nombre}.json").write_text(json.dumps(modelo, separators=(",", ":")))
    (RES / f"items/fiesta/{nombre}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/fiesta/{nombre}"}}, separators=(",", ":")))
    hoja.save(RES / f"textures/item/fiesta/{nombre}.png", optimize=True)
    if animada:
        (RES / f"textures/item/fiesta/{nombre}.png.mcmeta").write_text(json.dumps({"animation": animada}))


# --- Dibujos que se repiten --------------------------------------------------------------------------------------
def tabla(w, h, c=NOGAL, s=1, tumbada=True):
    return Cara(w, h, c).veta(mezcla(c, (0, 0, 0), 0.4), max(4, int(max(w, h) * 7)), s, tumbada).luz(1.08, 0.88)


def liso(w, h, c, borde=None, g=0.03):
    f = Cara(w, h, c).luz()
    if borde:
        f.rect(0, 0, w, g, borde).rect(0, h - g, w, h, mezcla(borde, (0, 0, 0), 0.4)).rect(0, 0, g, h, borde).rect(w - g, 0, w, h, mezcla(borde, (0, 0, 0), 0.4))
    return f


def capitone(w, h, c, paso=0.25):
    """Tapizado con botones."""
    f = Cara(w, h, c).luz(1.15, 0.8)
    osc, cla = mezcla(c, (0, 0, 0), 0.38), mezcla(c, (255, 255, 255), 0.18)
    nx, ny = max(1, round(w / paso)), max(1, round(h / paso))
    px, py = w / nx, h / ny
    for i in range(-ny, nx + 1):
        f.linea([(i * px, 0), ((i + ny) * px, h)], osc, 0.018).linea([(i * px + 0.02, 0), ((i + ny) * px + 0.02, h)], cla, 0.01)
        f.linea([((i + ny) * px, 0), (i * px, h)], osc, 0.018)
    for i in range(nx + 1):
        for j in range(ny + 1):
            f.disco(i * px, j * py, 0.028, mezcla(c, (0, 0, 0), 0.5))
    return f


def cono(f, x, y, r, aro=ACERO):
    """El altavoz redondo, visto de frente."""
    f.disco(x, y, r, aro).disco(x, y, r * 0.92, (16, 16, 20))
    for k in range(9):
        t = k / 8
        f.disco(x, y, r * (0.84 - 0.44 * t), mezcla((58, 60, 70), (22, 22, 28), t))
    f.disco(x, y, r * 0.3, (72, 74, 86)).disco(x - r * 0.08, y - r * 0.1, r * 0.13, (128, 132, 146))
    for a in range(8):
        f.disco(x + r * 0.96 * math.cos(a * math.pi / 4), y + r * 0.96 * math.sin(a * math.pi / 4), r * 0.035, (60, 62, 70))


def vinilo(f, x, y, r, c=CORAL):
    f.disco(x, y, r, (18, 18, 23))
    for k in range(7):
        q = r * (0.93 - k * 0.075)
        f.d.ellipse(f.b(x - q, y - q, x + q, y + q), outline=(48, 48, 58, 255), width=max(1, round(0.006 * f.k)))
    f.d.pieslice(f.b(x - r * 0.93, y - r * 0.93, x + r * 0.93, y + r * 0.93), 215, 245, (62, 62, 76, 255))
    f.d.pieslice(f.b(x - r * 0.93, y - r * 0.93, x + r * 0.93, y + r * 0.93), 35, 65, (54, 54, 66, 255))
    f.disco(x, y, r * 0.36, c).disco(x, y, r * 0.28, mezcla(c, (255, 255, 255), 0.3)).disco(x, y, r * 0.05, (20, 20, 24))


# --- La pista ------------------------------------------------------------------------------------------------------
def cabina():
    """La mesa del pinchadiscos: frontal de listones con luz por detrás, dos platos, mezclador y portátil."""
    p = Pieza("cabina")
    f = Cara(3.6, 1.1, (34, 24, 22))
    for k in range(60):  # la luz de detrás de los listones
        t = abs(k - 29.5) / 30
        f.rect(k * 0.06, 0.09, k * 0.06 + 0.06, 1.01, mezcla((255, 196, 104), (206, 84, 70), t))
    for k in range(24):
        x = 0.02 + k * 0.15
        f.rect(x, 0.05, x + 0.105, 1.05, NOGAL).rect(x, 0.05, x + 0.02, 1.05, mezcla(NOGAL, (255, 255, 255), 0.16)).rect(x + 0.09, 0.05, x + 0.105, 1.05, NOGAL2)
    f.rect(0, 0, 3.6, 0.07, COBRE).rect(0, 0.07, 3.6, 0.09, COBRE2).rect(0, 1.02, 3.6, 1.1, NEGRO)
    f.disco(1.8, 0.55, 0.4, COBRE).disco(1.8, 0.55, 0.36, (30, 26, 32))
    vinilo(f, 1.8, 0.55, 0.33, AMBAR)
    lado = tabla(0.95, 1.1, NOGAL, 3, False)
    p.caja(-1.8, 0, -0.475, 1.8, 1.1, 0.475, frente=f, izq=lado, der=lado, dorso=liso(3.6, 1.1, GRAFITO))
    a = Cara(3.7, 1.05, (38, 38, 46)).luz(1.1, 0.9)
    a.rect(0, 0, 3.7, 0.04, COBRE2).rect(0, 1.01, 3.7, 1.05, COBRE)
    p.caja(-1.85, 1.1, -0.525, 1.85, 1.16, 0.525, arriba=a, frente=COBRE, dorso=COBRE2, izq=COBRE2, der=COBRE2)
    for s in (-1, 1):  # platos
        g = Cara(1.05, 0.8, (52, 54, 64)).luz(1.1, 0.9)
        g.rect(0.02, 0.02, 1.03, 0.78, (66, 68, 80), 0.04).disco(0.42, 0.4, 0.36, (150, 154, 166)).disco(0.42, 0.4, 0.34, (30, 30, 36))
        vinilo(g, 0.42, 0.4, 0.32, CORAL if s < 0 else TURQUESA)
        g.linea([(0.93, 0.1), (0.93, 0.42), (0.66, 0.6)], (214, 218, 226), 0.03).disco(0.93, 0.1, 0.06, (120, 124, 136)).rect(0.88, 0.5, 0.98, 0.76, (34, 34, 40)).rect(0.89, 0.6, 0.97, 0.64, CREMA)
        x = s * 1.17
        p.caja(x - 0.525, 1.16, -0.38, x + 0.525, 1.26, 0.42, arriba=g, frente=liso(1.05, 0.1, (58, 60, 70)), dorso=GRAFITO, izq=GRAFITO, der=GRAFITO)
    m = Cara(0.9, 0.8, (30, 31, 38)).luz(1.1, 0.9)
    for k in range(4):
        x = 0.14 + k * 0.205
        for j in range(3):
            m.disco(x, 0.1 + j * 0.13, 0.042, (96, 100, 114)).linea([(x, 0.1 + j * 0.13), (x + 0.02, 0.07 + j * 0.13)], CREMA, 0.012)
        m.rect(x - 0.012, 0.47, x + 0.012, 0.72, (12, 12, 16)).rect(x - 0.045, 0.5 + 0.05 * (k % 3), x + 0.045, 0.55 + 0.05 * (k % 3), CREMA)
        for j in range(5):
            m.rect(x + 0.06, 0.48 + j * 0.05, x + 0.09, 0.515 + j * 0.05, (CORAL, AMBAR, AMBAR, TURQUESA, TURQUESA)[j])
    p.caja(-0.45, 1.16, -0.38, 0.45, 1.3, 0.42, arriba=m, frente=liso(0.9, 0.14, GRAFITO), dorso=GRAFITO, izq=GRAFITO, der=GRAFITO)
    return p


def altavoz():
    """Torre de sonido: dos graves, un medio y la bocina."""
    p = Pieza("altavoz")
    f = liso(1.3, 1.5, (34, 35, 42), (66, 68, 80))
    f.rect(0.06, 0.06, 1.24, 1.44, (24, 25, 31), 0.05)
    cono(f, 0.65, 0.92, 0.47)
    f.rect(0.2, 0.12, 1.1, 0.38, (12, 12, 16), 0.04)
    for k in range(5):
        f.rect(0.24 + k * 0.17, 0.14, 0.27 + k * 0.17, 0.36, (62, 64, 76))
    f.rect(0.5, 1.4, 0.8, 1.43, COBRE)
    g = liso(1.3, 1.3, (34, 35, 42), (66, 68, 80))
    g.rect(0.06, 0.06, 1.24, 1.24, (24, 25, 31), 0.05)
    cono(g, 0.65, 0.65, 0.54)
    l1, l2 = liso(1, 1.5, (30, 31, 38), (52, 54, 64)), liso(1, 1.3, (30, 31, 38), (52, 54, 64))
    for q, h in ((l1, 1.5), (l2, 1.3)):
        q.rect(0.32, h / 2 - 0.08, 0.68, h / 2 + 0.08, (14, 14, 18), 0.05)
    p.caja(-0.65, 0, -0.5, 0.65, 1.3, 0.5, frente=g, izq=l2, der=l2, dorso=(26, 27, 33))
    p.caja(-0.65, 1.33, -0.5, 0.65, 2.83, 0.45, frente=f, izq=l1, der=l1, arriba=(40, 41, 50), dorso=(26, 27, 33), abajo=(16, 16, 20))
    return p


def foco(nombre, c):
    """Cabeza móvil colgada: base, horquilla y lente encendida. Cuelga de y = 0 hacia abajo."""
    p = Pieza(f"foco_{nombre}")
    lente = Cara(0.44, 0.44, (30, 31, 38))
    lente.disco(0.22, 0.22, 0.2, (14, 14, 18)).disco(0.22, 0.22, 0.17, c).disco(0.22, 0.22, 0.12, mezcla(c, (255, 255, 255), 0.55)).disco(0.2, 0.2, 0.06, (255, 255, 255))
    cuerpo = liso(0.44, 0.5, (40, 41, 50), (74, 76, 90), 0.02)
    p.caja(-0.24, -0.16, -0.24, 0.24, 0, 0.24, frente=(52, 54, 64), dorso=(52, 54, 64), izq=(46, 48, 57), der=(46, 48, 57), abajo=(34, 35, 42))
    for s in (-1, 1):
        x = s * 0.27
        p.caja(x - 0.04, -0.56, -0.09, x + 0.04, -0.08, 0.09, todo=(62, 64, 76))
    p.caja(-0.22, -0.8, -0.22, 0.22, -0.3, 0.22, giro=("x", -22.5, (0, -0.48, 0)), frente=cuerpo, dorso=cuerpo, izq=cuerpo, der=cuerpo, arriba=(40, 41, 50), abajo=lente)
    return p


def haz(nombre, c):
    """Haz de luz: dos láminas cruzadas que se abren y se apagan hacia abajo. Cuatro caras."""
    W, H = 32, 96
    im = Image.new("RGBA", (W, H))
    q = im.load()
    for y in range(H):
        t = y / (H - 1)
        medio = 0.07 + 0.43 * t
        for x in range(W):
            d = abs((x + 0.5) / W - 0.5) / medio
            if d < 1:
                q[x, y] = mezcla(c, (255, 255, 255), 0.35 * (1 - t) * (1 - d)) + (round(150 * (1 - d) ** 1.3 * (1 - t) ** 1.15 + 4),)
    e = [{"from": [-4, -16, 8], "to": [20, 32, 8], "faces": {n: {"uv": [0, 0, 16, 16], "texture": "#p"} for n in ("north", "south")}, "shade": False},
         {"from": [8, -16, -4], "to": [8, 32, 20], "faces": {n: {"uv": [0, 0, 16, 16], "texture": "#p"} for n in ("east", "west")}, "shade": False}]
    n = f"haz_{nombre}"
    guarda(n, {"textures": {"p": f"calvoscraft:item/fiesta/{n}", "particle": f"calvoscraft:item/fiesta/{n}"}, "elements": e}, im)
    return n


PASOS = 8


def pista(w=10, h=10, t=12):
    """El suelo que se enciende: una sola lámina con ocho dibujos, uno por compás de medio segundo. Sin destellos: cada baldosa cambia de un color a otro parecido."""
    g = random.Random(4)
    base = [[g.randrange(4) for _ in range(h)] for _ in range(w)]
    hoja = Image.new("RGBA", (w * t, h * t * PASOS))
    for f in range(PASOS):
        d = ImageDraw.Draw(hoja)
        for i in range(w):
            for j in range(h):
                r = math.hypot(i - (w - 1) / 2, j - (h - 1) / 2)
                onda = 0.5 + 0.5 * math.cos(r * 0.95 - f * 2 * math.pi / PASOS)
                k = base[i][j]
                c = mezcla(mezcla(FOCOS[k], (18, 14, 34), 0.72), FOCOS[k], onda)
                x, y = i * t, f * h * t + j * t
                d.rectangle((x, y, x + t - 1, y + t - 1), (18, 17, 24, 255))
                d.rectangle((x + 1, y + 1, x + t - 2, y + t - 2), c + (255,))
                d.rectangle((x + 2, y + 2, x + t - 3, y + t - 3), mezcla(c, (255, 255, 255), 0.1 + 0.12 * onda) + (255,))
                d.line((x + 1, y + 1, x + t - 2, y + 1), mezcla(c, (255, 255, 255), 0.4) + (255,))
    e = [{"from": [-16, 8, -16], "to": [32, 8, 32], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#p"}}, "shade": False}]
    m = {"textures": {"p": "calvoscraft:item/fiesta/pista", "particle": "calvoscraft:item/fiesta/pista"}, "elements": e}
    guarda("pista", m, hoja, {"width": w * t, "height": h * t, "frametime": 10, "interpolate": True})


def ecualizador(w=128, h=48):
    """La pared de detrás del pinchadiscos: barras cálidas que suben y bajan con el compás."""
    n, b = 32, 4
    hoja = Image.new("RGBA", (w, h * PASOS), (24, 20, 28, 255))
    d = ImageDraw.Draw(hoja)
    for f in range(PASOS):
        for i in range(n):
            x = i * b
            a = 0.30 + 0.24 * math.sin(i * 0.55 + f * math.pi / 2) + 0.2 * math.sin(i * 1.7 - f * math.pi / 4 * 3) + (0.2 if f % 2 == 0 and i % 8 < 3 else 0)
            alto = max(2, min(11, round(a * 13)))
            for k in range(11):
                y = f * h + h - 3 - k * 4
                c = mezcla(mezcla(VIOLETA, CORAL, min(1, k / 5)), AMBAR, max(0, (k - 5) / 6))
                d.rectangle((x, y - 2, x + b - 2, y), (c if k < alto else (40, 34, 46)) + (255,))
    e = [{"from": [-16, -1, 8], "to": [32, 17, 8], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#p"}}, "shade": False}]
    m = {"textures": {"p": "calvoscraft:item/fiesta/ecualizador", "particle": "calvoscraft:item/fiesta/ecualizador"}, "elements": e}
    guarda("ecualizador", m, hoja, {"width": w, "height": h, "frametime": 5})


def bola(r=0.75, anillos=8):
    """Bola de espejos: ocho anillos de dieciséis lados. Gira, así que no pasa de 250 caras."""
    p, g = Pieza("bola"), random.Random(9)
    tonos = [(206, 216, 232), (172, 184, 208), (232, 238, 246), (140, 152, 180), (250, 222, 176), (240, 178, 168), (186, 168, 228), (164, 214, 214)]
    ang = math.tan(math.radians(11.25))
    for k in range(anillos):
        a0, a1 = -math.pi / 2 + k * math.pi / anillos, -math.pi / 2 + (k + 1) * math.pi / anillos
        y0, y1, q = r * math.sin(a0), r * math.sin(a1), r * math.cos((a0 + a1) / 2)
        m, al = q * ang, y1 - y0

        def espejos():
            f = Cara(2 * m, al, (70, 76, 96), px=48)
            for i in range(2):
                for j in range(2):
                    f.rect(i * m + 0.008, j * al / 2 + 0.008, (i + 1) * m - 0.008, (j + 1) * al / 2 - 0.008, g.choice(tonos))
            return f
        # Del ecuador para arriba asoma la tapa de cada anillo; para abajo, el fondo. La otra queda dentro.
        tapa = {"arriba": (120, 130, 154)} if 2 * k >= anillos else {"abajo": (104, 112, 136)}
        for giro in (-45, -22.5, 0, 22.5):
            e = ("y", giro, (0, 0, 0))
            p.caja(-m, y0, -q, m, y1, q, giro=e, frente=espejos(), dorso=espejos(), **tapa)
            p.caja(-q, y0, -m, q, y1, m, giro=e, izq=espejos(), der=espejos(), **tapa)
    return p


def papel(nombre, caras, zocalo, muro, dibujo=None):
    """El forro de una planta: una lámina por delante de lo macizo de la fachada, para no cambiarla por fuera. `caras`: (x, z, lado) en bloques."""
    p, friso = Pieza(nombre), ORO if dibujo is deco else COBRE
    f = Cara(1, 4, muro).luz(1.05, 0.9)
    if dibujo:
        dibujo(f, muro)
    f.rect(0, 0, 1, 0.1, friso).rect(0, 0.1, 1, 0.125, mezcla(friso, (0, 0, 0), 0.45))
    f.rect(0, 3.02, 1, 3.1, friso).rect(0, 3.1, 1, 3.125, mezcla(friso, (0, 0, 0), 0.45)).rect(0, 3.125, 1, 4, zocalo)
    for x in (0.0, 0.5):
        f.rect(x + 0.06, 3.22, x + 0.44, 3.84, mezcla(zocalo, (0, 0, 0), 0.3)).rect(x + 0.085, 3.245, x + 0.44, 3.84, mezcla(zocalo, (255, 255, 255), 0.14)).rect(x + 0.085, 3.245, x + 0.415, 3.815, mezcla(zocalo, (0, 0, 0), 0.08))
    f.rect(0, 3.92, 1, 4, mezcla(zocalo, (0, 0, 0), 0.35))
    for x, z, lado in caras:
        if lado in ("frente", "dorso"):
            p.caja(x, 0, z, x + 1, 4, z, **{lado: f})
        else:
            p.caja(x, 0, z, x, 4, z + 1, **{lado: f})
    return p


def abanicos(f, c):
    a, b = mezcla(c, (255, 255, 255), 0.16), mezcla(c, (0, 0, 0), 0.22)
    for j in range(7):
        for i in range(-1, 3):
            x, y = i * 0.5 + (j % 2) * 0.25, 0.32 + j * 0.42
            for r, t in ((0.25, b), (0.225, c), (0.17, a), (0.15, c), (0.09, a), (0.07, c)):
                f.d.pieslice(f.b(x - r, y - r, x + r, y + r), 180, 360, t + (255,))


def deco(f, c):
    """Abanicos dorados sobre esmeralda, para la sala VIP."""
    for j in range(7):
        for i in range(-1, 3):
            x, y = i * 0.5 + (j % 2) * 0.25, 0.32 + j * 0.42
            f.d.pieslice(f.b(x - 0.25, y - 0.25, x + 0.25, y + 0.25), 180, 360, mezcla(c, (0, 0, 0), 0.3 if (i + j) % 2 else 0.15) + (255,))
            for r in (0.245, 0.17, 0.09):
                f.d.arc(f.b(x - r, y - r, x + r, y + r), 180, 360, (176, 138, 66, 255), max(1, round(0.016 * f.k)))
            for a in (210, 240, 270, 300, 330):
                f.linea([(x + 0.09 * math.cos(math.radians(a)), y + 0.09 * math.sin(math.radians(a))), (x + 0.17 * math.cos(math.radians(a)), y + 0.17 * math.sin(math.radians(a)))], (176, 138, 66), 0.01)


def rombos(f, c):
    t = mezcla(c, (255, 255, 255), 0.14)
    for i in range(-7, 8):
        f.linea([(i * 0.5, 0), (i * 0.5 + 3.1, 3.1)], t, 0.018).linea([(i * 0.5 + 3.1, 0), (i * 0.5, 3.1)], t, 0.018)


# --- Las otras plantas ---------------------------------------------------------------------------------------------
def botellero(nombre="botellero", madera=NOGAL, COBRE=COBRE, COBRE2=COBRE2):
    """Tres baldas de botellas con luz cálida por detrás. Se apoya en la pared."""
    p, NOGAL, NOGAL2 = Pieza(nombre), madera, mezcla(madera, (0, 0, 0), 0.25)
    W, H = 4.8, 2.3
    f = Cara(W, H, (52, 32, 24))
    f.rect(0.08, 0.08, W - 0.08, H - 0.08, (116, 66, 40))
    for k in range(3):
        y = 0.1 + k * 0.73
        for q in range(12):
            f.rect(0.1, y + q * 0.055, W - 0.1, y + (q + 1) * 0.055, mezcla((150, 84, 46), (255, 206, 128), q / 11))
    for x in (0.0, W / 3 - 0.03, 2 * W / 3 - 0.03, W - 0.08):
        f.rect(x, 0, x + 0.08, H, NOGAL2)
    p.caja(-W / 2, 0, 0, W / 2, H, 0.04, frente=f)
    g = random.Random(11)
    vidrio = [(64, 132, 92), (178, 74, 62), (214, 146, 62), (70, 112, 176), (238, 224, 196), (122, 72, 140), (52, 52, 62), (86, 168, 164)]
    for k in range(3):
        y = 0.08 + k * 0.73
        c = Cara(W - 0.16, 0.66)
        x = 0.08
        while x < W - 0.42:
            an, al, col = g.uniform(0.13, 0.19), g.uniform(0.42, 0.6), g.choice(vidrio)
            s = 0.66 - al
            c.rect(x, s + al * 0.38, x + an, 0.66, col, 0.03).rect(x + an * 0.33, s + 0.03, x + an * 0.67, s + al * 0.45, col).rect(x + an * 0.28, s, x + an * 0.72, s + 0.05, mezcla(col, (0, 0, 0), 0.45))
            c.rect(x + 0.02, s + al * 0.42, x + 0.045, 0.62, mezcla(col, (255, 255, 255), 0.5)).rect(x + 0.012, 0.66 - al * 0.36, x + an - 0.012, 0.66 - al * 0.16, CREMA)
            x += an + g.uniform(0.03, 0.09)
        p.caja(-W / 2 + 0.08, y, 0.2, W / 2 - 0.08, y + 0.66, 0.2, frente=c)
        p.caja(-W / 2, y - 0.06, 0.04, W / 2, y, 0.34, frente=COBRE, arriba=tabla(W, 0.3, NOGAL, k), abajo=NOGAL2, izq=COBRE2, der=COBRE2)
    p.caja(-W / 2, H, 0, W / 2, H + 0.08, 0.36, frente=COBRE, abajo=NOGAL2, izq=COBRE2, der=COBRE2, arriba=NOGAL)
    return p


def marmol(w, h):
    """Mármol blanco con vetas grises y alguna dorada."""
    f, r = Cara(w, h, (236, 234, 226)).luz(1.04, 0.94), random.Random(7)
    for k in range(max(3, round(w * 3))):
        x, y = r.uniform(-0.2, w), r.uniform(0, h)
        l = [(x, y)]
        for _ in range(6):
            x, y = x + r.uniform(0.05, 0.22), y + r.uniform(-0.12, 0.12)
            l.append((x, y))
        f.linea(l, (198, 176, 128) if k % 4 == 0 else (204, 204, 202), 0.014 if k % 2 else 0.024)
    return f


def barra_vip():
    """Mostrador de tres metros: frontal acolchado esmeralda con marcos dorados, encimera de mármol, cubitera con botella y dos copas de flauta."""
    p = Pieza("barra_vip")
    f = Cara(3, 1, (22, 30, 30))
    for k in range(3):
        x = 0.06 + k * 0.98
        f.rect(x, 0.09, x + 0.92, 0.91, ORO).rect(x + 0.03, 0.12, x + 0.92, 0.91, ORO2).rect(x + 0.03, 0.12, x + 0.89, 0.88, ORO)
        f.pega(capitone(0.82, 0.72, ESMERALDA, 0.24), x + 0.05, 0.14)
    f.rect(0, 0.95, 3, 1, ORO2).rect(0, 0, 3, 0.04, ORO)
    lado = Cara(0.8, 1, (22, 30, 30)).rect(0.06, 0.09, 0.74, 0.91, ORO).rect(0.09, 0.12, 0.71, 0.88, (18, 62, 54))
    p.caja(-1.5, 0, -0.4, 1.5, 1, 0.4, frente=f, izq=lado, der=lado, dorso=liso(3, 1, (30, 32, 38), ORO2))
    canto = liso(3.1, 0.07, (226, 222, 210))
    p.caja(-1.55, 1, -0.45, 1.55, 1.07, 0.47, arriba=marmol(3.1, 0.92), frente=canto, dorso=canto, izq=(214, 210, 198), der=(214, 210, 198))
    # La cubitera, con el hielo a la vista y la botella inclinada.
    plata = (206, 212, 222)
    c = Cara(0.26, 0.28, plata).luz(1.12, 0.72)
    c.rect(0.05, 0, 0.09, 0.28, (244, 248, 252)).rect(0.17, 0, 0.19, 0.28, (168, 176, 190)).rect(0, 0, 0.26, 0.035, ORO).rect(0, 0.245, 0.26, 0.28, ORO2)
    hielo = Cara(0.26, 0.26, (188, 214, 228))
    for x, y in ((0.02, 0.03), (0.12, 0.01), (0.17, 0.11), (0.04, 0.14), (0.13, 0.17)):
        hielo.rect(x, y, x + 0.08, y + 0.07, (238, 247, 251))
    p.caja(0.77, 1.07, -0.13, 1.03, 1.35, 0.13, frente=c, dorso=c, izq=c, der=c, arriba=hielo)
    p.caja(0.77, 1.07, -0.13, 1.03, 1.352, 0.13, giro=("y", 45, (0.9, 0, 0)), frente=c, dorso=c, izq=c, der=c, arriba=hielo)
    b = Cara(0.11, 0.3, (30, 78, 52)).luz(1.1, 0.85)
    b.rect(0.02, 0, 0.035, 0.3, (92, 150, 108)).rect(0, 0.1, 0.11, 0.22, CREMA).rect(0.03, 0.14, 0.08, 0.18, ORO2)
    eje = ("z", 22.5, (0.9, 1.25, 0))
    p.caja(0.845, 1.25, -0.055, 0.955, 1.5, 0.055, giro=eje, frente=b, dorso=b, izq=b, der=b, arriba=ORO)
    p.caja(0.87, 1.5, -0.03, 0.93, 1.68, 0.03, giro=eje, frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, arriba=(252, 226, 150))
    for x, z in ((-0.95, 0.1), (-0.7, -0.08)):
        q, vidrio = Cara(0.14, 0.34), (226, 236, 240)
        q.poli([(0.02, 0), (0.12, 0), (0.085, 0.2), (0.055, 0.2)], vidrio, 150).poli([(0.03, 0.05), (0.11, 0.05), (0.08, 0.19), (0.06, 0.19)], (250, 214, 122)).rect(0.06, 0.18, 0.08, 0.31, vidrio).rect(0.02, 0.31, 0.12, 0.34, vidrio)
        p.caja(x - 0.07, 1.07, z, x + 0.07, 1.41, z, frente=q, dorso=q)
        p.caja(x, 1.07, z - 0.07, x, 1.41, z + 0.07, izq=q, der=q)
    return p


def taburete(nombre="taburete", c=(176, 62, 58), COBRE=COBRE, COBRE2=COBRE2):
    p = Pieza(nombre)
    p.caja(-0.24, 0.72, -0.24, 0.24, 0.86, 0.24, arriba=capitone(0.48, 0.48, c, 0.16), frente=liso(0.48, 0.14, c), dorso=liso(0.48, 0.14, c), izq=mezcla(c, (0, 0, 0), 0.2), der=mezcla(c, (0, 0, 0), 0.2), abajo=(30, 24, 26))
    p.caja(-0.26, 0.68, -0.26, 0.26, 0.72, 0.26, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2, abajo=COBRE2)
    p.caja(-0.04, 0.05, -0.04, 0.04, 0.7, 0.04, frente=ACERO, dorso=ACERO, izq=(112, 118, 132), der=(112, 118, 132))
    p.caja(-0.17, 0.26, -0.17, 0.17, 0.29, 0.17, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2, arriba=COBRE, abajo=COBRE2)
    p.caja(-0.22, 0, -0.22, 0.22, 0.05, 0.22, frente=(112, 118, 132), dorso=(112, 118, 132), izq=(96, 100, 114), der=(96, 100, 114), arriba=ACERO)
    return p


def sofa(nombre, w, c, COBRE=COBRE, COBRE2=COBRE2):
    """Sofá de terciopelo con capitoné."""
    p = Pieza(nombre)
    osc = mezcla(c, (0, 0, 0), 0.25)
    n = max(1, round(w / 0.9))
    asiento = Cara(w - 0.4, 0.72, c).luz(1.12, 0.9)
    bajo = Cara(w - 0.4, 0.2, c).luz(1.05, 0.8)
    for k in range(1, n):
        asiento.rect(k * (w - 0.4) / n - 0.012, 0, k * (w - 0.4) / n + 0.012, 0.72, osc)
        bajo.rect(k * (w - 0.4) / n - 0.012, 0, k * (w - 0.4) / n + 0.012, 0.2, osc)
    p.caja(-w / 2 + 0.2, 0.26, -0.22, w / 2 - 0.2, 0.46, 0.5, arriba=asiento, frente=bajo)
    p.caja(-w / 2, 0.12, -0.5, w / 2, 0.26, 0.46, frente=liso(w, 0.14, osc), izq=osc, der=osc, dorso=osc, abajo=(30, 22, 26))
    p.caja(-w / 2, 0.26, -0.5, w / 2, 1.0, -0.22, frente=capitone(w, 0.74, c), arriba=liso(w, 0.28, mezcla(c, (255, 255, 255), 0.08)), dorso=liso(w, 0.74, osc), izq=osc, der=osc)
    for s in (-1, 1):
        x0, x1 = (-w / 2, -w / 2 + 0.2) if s < 0 else (w / 2 - 0.2, w / 2)
        p.caja(x0, 0.26, -0.22, x1, 0.68, 0.5, frente=liso(0.2, 0.42, c, mezcla(c, (255, 255, 255), 0.12), 0.02), arriba=liso(0.2, 0.72, mezcla(c, (255, 255, 255), 0.08)), izq=liso(0.72, 0.42, osc), der=liso(0.72, 0.42, osc))
        for z in (-0.42, 0.34):
            q = s * (w / 2 - 0.12)
            p.caja(q - 0.04, 0, z - 0.04, q + 0.04, 0.12, z + 0.04, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2)
    return p


def mesita(nombre="mesita", COBRE=COBRE, COBRE2=COBRE2, copas=(-0.14, 0.13)):
    p = Pieza(nombre)
    a = Cara(0.8, 0.8)
    a.disco(0.4, 0.4, 0.4, COBRE).disco(0.4, 0.4, 0.37, (66, 42, 32)).disco(0.4, 0.4, 0.25, (78, 50, 37)).disco(0.4, 0.4, 0.24, (68, 43, 32))
    p.caja(-0.4, 0.5, -0.4, 0.4, 0.5, 0.4, arriba=a, abajo=a)
    p.caja(-0.05, 0, -0.05, 0.05, 0.5, 0.05, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2)
    p.caja(-0.2, 0, -0.2, 0.2, 0.04, 0.2, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2, arriba=COBRE)
    for x, z, c, h in ((copas[0], 0.05, CORAL, 0.22), (copas[1], -0.1, AMBAR, 0.26)):  # dos copas
        q = Cara(0.16, h)
        q.poli([(0, 0), (0.16, 0), (0.09, h * 0.55), (0.07, h * 0.55)], (226, 236, 240), 150).poli([(0.02, h * 0.12), (0.14, h * 0.12), (0.088, h * 0.52), (0.072, h * 0.52)], c).rect(0.07, h * 0.5, 0.09, h * 0.92, (226, 236, 240)).rect(0.03, h * 0.92, 0.13, h, (226, 236, 240))
        p.caja(x - 0.08, 0.5, z, x + 0.08, 0.5 + h, z, frente=q, dorso=q)
        p.caja(x, 0.5, z - 0.08, x, 0.5 + h, z + 0.08, izq=q, der=q)
    return p


def cubitera():
    """La botella de los reservados, en su cubo con hielo. Las bengalas son partículas (juego/Fiesta.java)."""
    p = Pieza("cubitera")
    verde, lacre, hielo = (26, 74, 50), ORO, (214, 236, 246)
    c = Cara(0.34, 0.34, ORO, px=64).luz(1.25, 0.72)
    c.rect(0, 0, 0.34, 0.035, mezcla(ORO, (255, 255, 255), 0.45)).rect(0, 0.3, 0.34, 0.34, ORO2).rect(0.05, 0.05, 0.085, 0.29, mezcla(ORO, (255, 255, 255), 0.35))
    p.caja(-0.17, 0, -0.17, 0.17, 0.34, 0.17, frente=c, dorso=c, izq=c, der=c)
    a = Cara(0.34, 0.34, hielo, px=64)
    for x, y, q in ((0.03, 0.04, 0.1), (0.2, 0.03, 0.09), (0.05, 0.2, 0.11), (0.21, 0.2, 0.1), (0.13, 0.11, 0.08)):
        a.rect(x, y, x + q, y + q, (246, 252, 255)).rect(x + 0.015, y + 0.015, x + q, y + q, (188, 218, 234))
    p.caja(-0.15, 0.28, -0.15, 0.15, 0.28, 0.15, arriba=a)
    b = Cara(0.15, 0.4, verde, px=64).luz(1.2, 0.8)
    b.rect(0.02, 0, 0.04, 0.4, mezcla(verde, (255, 255, 255), 0.35)).rect(0, 0.06, 0.15, 0.26, (244, 238, 222)).rect(0.03, 0.13, 0.12, 0.15, ORO).rect(0.045, 0.18, 0.105, 0.195, (60, 54, 48))
    p.caja(-0.075, 0.2, -0.075, 0.075, 0.6, 0.075, frente=b, dorso=b, izq=b, der=b, arriba=verde)
    q = Cara(0.075, 0.24, lacre, px=64).luz(1.2, 0.8)
    q.rect(0, 0.14, 0.075, 0.24, verde)
    p.caja(-0.0375, 0.6, -0.0375, 0.0375, 0.84, 0.0375, frente=q, dorso=q, izq=q, der=q, arriba=mezcla(ORO, (255, 255, 255), 0.3))
    return p


FLECHAS = {"arriba": 0, "der": 90, "abajo": 180, "izq": 270}


def flecha(f, x, y, r, c, giro):
    a = math.radians(giro)
    pts = [(0, -1), (0.85, 0), (0.36, 0), (0.36, 0.85), (-0.36, 0.85), (-0.36, 0), (-0.85, 0)]
    f.poli([(x + r * (u * math.cos(a) - v * math.sin(a)), y + r * (u * math.sin(a) + v * math.cos(a))) for u, v in pts], c)


def maquina():
    """Máquina de baile: tarima con cuatro flechas, barra para agarrarse, pantalla y marquesina."""
    p = Pieza("maquina")
    s = Cara(1.8, 1.8, (40, 41, 50))
    s.rect(0, 0, 1.8, 1.8, (150, 156, 170)).rect(0.05, 0.05, 1.75, 1.75, (34, 35, 43))
    for i in range(3):
        for j in range(3):
            x, y = 0.1 + i * 0.545, 0.1 + j * 0.545
            s.rect(x, y, x + 0.51, y + 0.51, (64, 66, 78), 0.03).rect(x + 0.03, y + 0.03, x + 0.48, y + 0.48, (48, 50, 60), 0.02)
    for (i, j), g, c in (((1, 0), 0, CORAL), ((2, 1), 90, TURQUESA), ((1, 2), 180, CORAL), ((0, 1), 270, TURQUESA)):
        x, y = 0.1 + i * 0.545 + 0.255, 0.1 + j * 0.545 + 0.255
        s.rect(x - 0.225, y - 0.225, x + 0.225, y + 0.225, mezcla(c, (0, 0, 0), 0.5), 0.02)
        flecha(s, x, y, 0.19, (255, 255, 255), g)
        flecha(s, x, y, 0.155, c, g)
    s.disco(0.9, 0.9, 0.17, (86, 88, 102)).disco(0.9, 0.9, 0.14, (58, 60, 72))
    canto = liso(1.8, 0.2, (52, 54, 64), COBRE, 0.03)
    p.caja(-0.9, 0, -0.55, 0.9, 0.2, 1.25, arriba=s, frente=canto, izq=canto, der=canto)
    lat = Cara(0.57, 2.05, (58, 40, 84)).luz(1.1, 0.75)
    for k, c in enumerate((AMBAR, CORAL, VIOLETA)):
        lat.linea([(-0.05, 1.7 - k * 0.2), (0.3, 1.3 - k * 0.2), (0.8, 1.05 - k * 0.2)], c, 0.09)
    lat.rect(0, 0, 0.03, 2.05, ACERO).rect(0.54, 0, 0.57, 2.05, ACERO)
    f = Cara(1.6, 2.05, (40, 30, 58)).luz(1.1, 0.85)
    f.rect(0.1, 0.1, 1.5, 1.12, (16, 16, 20), 0.05)
    for q in range(20):
        f.rect(0.16, 0.16 + q * 0.045, 1.44, 0.16 + (q + 1) * 0.045, mezcla((58, 34, 92), (196, 78, 96), q / 19))
    for k, (gi, c) in enumerate(((270, TURQUESA), (180, CORAL), (0, CORAL), (90, TURQUESA))):
        x = 0.36 + k * 0.29
        flecha(f, x, 0.29, 0.1, (222, 214, 232), gi)
        for j in range(3):
            y = 0.52 + ((j * 0.23 + k * 0.13) % 0.52)
            flecha(f, x, y, 0.1, (255, 255, 255), gi)
            flecha(f, x, y, 0.08, c, gi)
    for x in (0.38, 1.22):
        cono(f, x, 1.62, 0.28)
    f.rect(0.66, 1.3, 0.94, 1.4, AMBAR, 0.03).rect(0.7, 1.55, 0.9, 1.85, (20, 20, 26), 0.02).rect(0.74, 1.6, 0.86, 1.63, CREMA)
    p.caja(-0.8, 0.2, -1.12, 0.8, 2.25, -0.55, frente=f, izq=lat, der=lat, dorso=(34, 26, 48))
    m = Cara(1.8, 0.45, (30, 24, 42))
    m.rect(0.03, 0.03, 1.77, 0.42, AMBAR, 0.06).rect(0.07, 0.07, 1.73, 0.38, (62, 36, 92), 0.05)
    for k in range(4):
        flecha(m, 0.36 + k * 0.36, 0.225, 0.12, (CORAL, AMBAR, TURQUESA, CREMA)[k], (270, 180, 0, 90)[k])
    p.caja(-0.9, 2.25, -1.12, 0.9, 2.7, -0.4, frente=m, izq=liso(0.72, 0.45, (62, 36, 92), AMBAR), der=liso(0.72, 0.45, (62, 36, 92), AMBAR), arriba=(44, 30, 62), abajo=(255, 214, 140), dorso=(34, 26, 48))
    for x in (-0.72, 0.72):  # la barra de detrás
        p.caja(x - 0.04, 0.2, 1.08, x + 0.04, 1.15, 1.16, frente=ACERO, dorso=ACERO, izq=(112, 118, 132), der=(112, 118, 132))
    p.caja(-0.76, 1.15, 1.07, 0.76, 1.24, 1.17, todo=CORAL)
    return p


def pantalla():
    """Lo que tapa la pantalla de la máquina durante una partida: cuatro calles y, arriba, las siluetas donde hay que acertar."""
    p = Pieza("pantalla")
    f = Cara(1.4, 1.02, (20, 18, 30), px=64)
    for q in range(17):
        f.rect(0, q * 0.06, 1.4, (q + 1) * 0.06, mezcla((52, 40, 84), (22, 18, 34), q / 16))
    for k, g in enumerate((270, 180, 0, 90)):
        x = 0.26 + k * 0.29
        f.rect(x - 0.135, 0.02, x - 0.13, 1.0, (92, 80, 130)).rect(x + 0.13, 0.02, x + 0.135, 1.0, (92, 80, 130))
        flecha(f, x, 0.19, 0.125, (236, 232, 246), g)
        flecha(f, x, 0.19, 0.1, (44, 36, 66), g)
    p.caja(-0.7, 0, 0, 0.7, 1.02, 0, frente=f)
    return p


def flecha_suelta(nombre, giro, c):
    """Una de las que suben por la pantalla."""
    p = Pieza(f"flecha_{nombre}")
    f = Cara(0.26, 0.26, px=64)
    flecha(f, 0.13, 0.13, 0.125, (255, 255, 255), giro)
    flecha(f, 0.13, 0.13, 0.1, c, giro)
    p.caja(-0.13, -0.13, 0, 0.13, 0.13, 0, frente=f)
    return p


ORO, ORO2, ESMERALDA = (226, 184, 96), (158, 116, 48), (22, 84, 70)


def arana(r=0.62):
    """Lámpara de techo dorada: aro de ocho lados, velas y lágrimas de cristal. Cuelga de y = 0."""
    p = Pieza("arana")
    vidrio = Cara(0.12, 0.3)
    vidrio.poli([(0.06, 0), (0.115, 0.16), (0.06, 0.3), (0.005, 0.16)], (214, 232, 240)).poli([(0.06, 0.02), (0.06, 0.28), (0.02, 0.16)], (255, 255, 255))
    p.caja(-0.02, -0.75, -0.02, 0.02, 0, 0.02, frente=ORO, dorso=ORO, izq=ORO2, der=ORO2)
    p.caja(-0.12, -0.06, -0.12, 0.12, 0, 0.12, frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, abajo=ORO2)
    p.caja(-0.09, -0.95, -0.09, 0.09, -0.72, 0.09, frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, abajo=ORO2, arriba=ORO)
    p.caja(-0.06, -1.25, 0, 0.06, -0.95, 0, frente=vidrio, dorso=vidrio)
    p.caja(0, -1.25, -0.06, 0, -0.95, 0.06, izq=vidrio, der=vidrio)
    for x, z in ((r, 0), (-r, 0), (0, r), (0, -r)):
        lado = x != 0
        p.caja(min(0, x), -0.86, -0.02 if lado else min(0, z), max(0, x) if lado else 0.02, -0.82, 0.02 if lado else max(0, z), frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, arriba=ORO, abajo=ORO2) if lado else p.caja(-0.02, -0.86, min(0, z), 0.02, -0.82, max(0, z), frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, arriba=ORO, abajo=ORO2)
        p.caja(x - 0.07, -0.82, z - 0.07, x + 0.07, -0.78, z + 0.07, frente=ORO, dorso=ORO, izq=ORO2, der=ORO2, arriba=ORO, abajo=ORO2)
        p.caja(x - 0.035, -0.78, z - 0.035, x + 0.035, -0.58, z + 0.035, frente=(255, 244, 214), dorso=(255, 244, 214), izq=(255, 236, 196), der=(255, 236, 196), arriba=(255, 206, 110))
        p.caja(x - 0.06, -1.14, z, x + 0.06, -0.86, z, frente=vidrio, dorso=vidrio)
    return p


def letras_vip(f, x, y, a, c, g=0.09):
    """V, I y P de trazos rectos, de altura a y con la esquina de arriba a la izquierda en (x, y)."""
    f.linea([(x, y), (x + a * 0.34, y + a), (x + a * 0.68, y)], c, g)
    f.linea([(x + a * 0.92, y), (x + a * 0.92, y + a)], c, g)
    f.linea([(x + a * 1.22, y + a), (x + a * 1.22, y), (x + a * 1.6, y), (x + a * 1.72, y + a * 0.14), (x + a * 1.72, y + a * 0.4), (x + a * 1.6, y + a * 0.54), (x + a * 1.22, y + a * 0.54)], c, g)


def cartel_vip():
    """Placa de la sala VIP: esmeralda, con marco escalonado y letras doradas."""
    p = Pieza("cartel_vip")
    W, H = 1.8, 1.0
    f = Cara(W, H, ORO)
    f.rect(0.04, 0.04, W - 0.04, H - 0.04, ESMERALDA).rect(0.07, 0.07, W - 0.07, H - 0.07, ORO).rect(0.085, 0.085, W - 0.085, H - 0.085, mezcla(ESMERALDA, (0, 0, 0), 0.25))
    for s in (0, 1):
        for k in range(4):
            u = 0.14 + k * 0.035
            x = u if s == 0 else W - u
            f.rect(x - 0.006, 0.2 + k * 0.05, x + 0.006, 0.8 - k * 0.05, ORO2)
    letras_vip(f, 0.5, 0.25, 0.46, ORO2, 0.1)
    letras_vip(f, 0.49, 0.24, 0.46, (250, 220, 150), 0.075)
    f.rect(0.45, 0.82, W - 0.45, 0.835, ORO)
    p.caja(-W / 2, 0, 0, W / 2, H, 0.08, frente=f, izq=ORO2, der=ORO2, arriba=ORO, abajo=ORO2)
    return p


def fotomaton():
    """Cabina de fotos con cortina, tira de retratos y espejo."""
    p = Pieza("fotomaton")
    W, H, F = 2.4, 2.5, 1.3
    c = (46, 92, 104)
    f = Cara(W, H, c).luz(1.1, 0.8)
    f.rect(0, 0, W, 0.42, CREMA).rect(0, 0.42, W, 0.46, COBRE)
    for k in range(14):
        f.disco(0.1 + k * 0.169, 0.06, 0.035, (255, 214, 130)).disco(0.1 + k * 0.169, 0.36, 0.035, (255, 214, 130))
    f.disco(1.2, 0.21, 0.12, NEGRO).disco(1.2, 0.21, 0.085, ACERO).disco(1.2, 0.21, 0.06, (52, 78, 118)).rect(0.9, 0.12, 1.02, 0.3, CORAL, 0.03).rect(1.38, 0.12, 1.5, 0.3, CORAL, 0.03)
    f.rect(0.12, 0.6, 1.32, H, (22, 24, 30))
    for k in range(10):  # la cortina
        x = 0.12 + k * 0.075
        f.rect(x, 0.6, x + 0.075, 2.05, mezcla((186, 52, 56), (112, 26, 36), abs((k % 3) - 1) * 0.8))
    f.rect(0.08, 0.56, 1.36, 0.62, COBRE)
    f.rect(1.5, 0.62, 2.26, 1.5, CREMA, 0.03)
    for i in range(2):
        for j in range(2):
            x, y = 1.55 + i * 0.36, 0.67 + j * 0.41
            t = ((214, 168, 130), (150, 98, 70), (232, 190, 156), (112, 74, 54))[i * 2 + j]
            f.rect(x, y, x + 0.31, y + 0.36, (CORAL, TURQUESA, AMBAR, VIOLETA)[(i + j * 3) % 4]).rect(x + 0.07, y + 0.08, x + 0.24, y + 0.26, t).rect(x + 0.03, y + 0.26, x + 0.28, y + 0.36, (52, 54, 70))
            f.rect(x + 0.07, y + 0.05, x + 0.24, y + 0.11, ((60, 38, 28), (30, 26, 30), (196, 140, 60), (40, 30, 30))[i * 2 + j]).rect(x + 0.105, y + 0.15, x + 0.13, y + 0.18, (30, 26, 34)).rect(x + 0.18, y + 0.15, x + 0.205, y + 0.18, (30, 26, 34)).rect(x + 0.12, y + 0.215, x + 0.19, y + 0.23, (120, 50, 50))
    f.rect(1.66, 1.66, 2.1, 1.95, (20, 22, 28), 0.03).rect(1.76, 1.62, 1.86, 1.86, CREMA).rect(1.9, 1.62, 2.0, 1.8, CREMA)
    lado = Cara(F, H, c).luz(1.1, 0.8)
    lado.rect(0, 0, F, 0.42, CREMA).rect(0, 0.42, F, 0.46, COBRE).rect(0.3, 0.7, 1.0, 1.9, COBRE, 0.05).rect(0.34, 0.74, 0.96, 1.86, (176, 206, 216), 0.04).poli([(0.4, 1.5), (0.7, 0.8), (0.82, 0.8), (0.52, 1.5)], (222, 238, 242))
    p.caja(-W / 2, 0, -F / 2, W / 2, H, F / 2, frente=f, izq=lado, der=lado, arriba=(38, 76, 88), dorso=(38, 76, 88))
    return p


def perchero():
    """Barra del guardarropa con abrigos."""
    p = Pieza("perchero")
    for x in (-1.35, 1.35):
        p.caja(x - 0.04, 0, -0.04, x + 0.04, 1.9, 0.04, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2)
    p.caja(-1.4, 1.86, -0.03, 1.4, 1.92, 0.03, frente=COBRE, dorso=COBRE, arriba=COBRE, abajo=COBRE2, izq=COBRE2, der=COBRE2)
    tonos = [(176, 58, 56), (52, 70, 106), (206, 170, 110), (70, 104, 84), (58, 50, 60), (196, 120, 70), (120, 92, 150), (222, 214, 200), (48, 96, 108)]
    for k, c in enumerate(tonos):
        x = -1.16 + k * 0.29
        largo = (1.25, 1.05, 1.4)[k % 3]
        l = Cara(0.7, largo)
        l.poli([(0.29, 0), (0.41, 0), (0.7, 0.18), (0.68, largo), (0.02, largo), (0, 0.18)], c)
        l.linea([(0.35, 0.05), (0.35, largo)], mezcla(c, (0, 0, 0), 0.35), 0.015).linea([(0.12, 0.3), (0.1, largo)], mezcla(c, (0, 0, 0), 0.22), 0.02).linea([(0.58, 0.3), (0.6, largo)], mezcla(c, (0, 0, 0), 0.22), 0.02)
        l.rect(0.44, largo * 0.55, 0.58, largo * 0.57, mezcla(c, (0, 0, 0), 0.4))
        fr = liso(0.17, largo - 0.16, c)
        fr.rect(0.08, 0, 0.095, largo, mezcla(c, (0, 0, 0), 0.4))
        p.caja(x - 0.085, 1.8 - largo, -0.35, x + 0.085, 1.8, 0.35, izq=l, der=l)
        p.caja(x - 0.085, 1.8 - largo, -0.33, x + 0.085, 1.8 - 0.16, 0.33, frente=fr, dorso=fr)
    return p


def cordon(nombre="cordon", COBRE=COBRE, COBRE2=COBRE2):
    """Postes de cobre con cordón de terciopelo."""
    p = Pieza(nombre)
    c = Cara(1.0, 0.4)
    pts = [(k / 20, 0.05 + 0.26 * (1 - (2 * k / 20 - 1) ** 2)) for k in range(21)]
    c.linea(pts, (150, 34, 44), 0.09).linea([(x, y - 0.02) for x, y in pts], (206, 70, 76), 0.03)
    for x in (-0.5, 0.5):
        p.caja(x - 0.045, 0, -0.045, x + 0.045, 0.95, 0.045, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2)
        p.caja(x - 0.075, 0.95, -0.075, x + 0.075, 1.07, 0.075, frente=(224, 150, 104), dorso=COBRE, izq=COBRE2, der=COBRE2, arriba=(236, 170, 124))
        p.caja(x - 0.17, 0, -0.17, x + 0.17, 0.06, 0.17, frente=COBRE, dorso=COBRE, izq=COBRE2, der=COBRE2, arriba=COBRE)
    p.caja(-0.5, 0.5, 0, 0.5, 0.9, 0, frente=c, dorso=c)
    return p


def cartelera(nombre, c, dibujo):
    """Cartel enmarcado de una noche de la sala."""
    p = Pieza(nombre)
    f = Cara(1.4, 1.9, NOGAL2)
    f.rect(0, 0, 1.4, 1.9, COBRE).rect(0.05, 0.05, 1.35, 1.85, NOGAL2).rect(0.1, 0.1, 1.3, 1.8, c)
    dibujo(f, c)
    p.caja(-0.7, 0, 0, 0.7, 1.9, 0.08, frente=f, izq=COBRE2, der=COBRE2, arriba=COBRE, abajo=COBRE2)
    return p


def dib_bola(f, c):
    for k in range(12):
        a = k * math.pi / 6
        f.poli([(0.7, 0.8), (0.7 + 2 * math.cos(a), 0.8 + 2 * math.sin(a)), (0.7 + 2 * math.cos(a + 0.26), 0.8 + 2 * math.sin(a + 0.26))], mezcla(c, (255, 255, 255), 0.14))
    f.rect(0, 0, 1.4, 0.05, COBRE).rect(0, 1.85, 1.4, 1.9, COBRE).rect(0, 0, 0.05, 1.9, COBRE).rect(1.35, 0, 1.4, 1.9, COBRE)
    f.rect(0.05, 0.05, 1.35, 0.1, NOGAL2).rect(0.05, 1.8, 1.35, 1.85, NOGAL2).rect(0.05, 0.05, 0.1, 1.85, NOGAL2).rect(1.3, 0.05, 1.35, 1.85, NOGAL2)
    f.linea([(0.7, 0.1), (0.7, 0.5)], CREMA, 0.02).disco(0.7, 0.82, 0.36, (92, 98, 120))
    for i in range(-4, 5):
        for j in range(-4, 5):
            x, y = i * 0.08, j * 0.08
            if math.hypot(x, y) < 0.32:
                f.rect(0.7 + x - 0.033, 0.82 + y - 0.033, 0.7 + x + 0.033, 0.82 + y + 0.033, [(214, 224, 236), (160, 172, 196), (250, 214, 160), (236, 160, 150)][(i * 3 + j * 5) % 4])
    f.rect(0.25, 1.36, 1.15, 1.44, CREMA).rect(0.4, 1.52, 1.0, 1.58, CREMA)


def dib_vinilo(f, c):
    for k in range(6):
        f.rect(0.1, 0.1 + k * 0.28, 1.3, 0.24 + k * 0.28, mezcla(c, (0, 0, 0), 0.12))
    vinilo(f, 0.7, 0.78, 0.48, AMBAR)
    f.linea([(1.2, 0.2), (1.2, 0.8), (0.92, 1.05)], CREMA, 0.035).disco(1.2, 0.2, 0.06, CREMA).rect(0.2, 1.42, 1.2, 1.5, CREMA).rect(0.35, 1.58, 1.05, 1.64, CREMA)


PAPELES = {"papel_0": (NOGAL2, (92, 58, 104), abanicos), "papel_1": (NOGAL2, (146, 52, 50), abanicos), "papel_2": ((40, 42, 54), (62, 58, 112), rombos), "papel_3": ((26, 26, 32), ESMERALDA, deco)}
CARAS = json.loads((Path(__file__).resolve().parent / "ciudad/fiesta_paredes.json").read_text())


#: Las de Fiesta.Bebida.
COPAS = ("atardecer", "marea", "menta", "rubi")
#: Los que también salen en los botones de los menús: ahí se dibujan de frente y a un tercio, que es lo que cabe.
#: Lo que sirve Manoli en la barra del Casino (juego/Barra.java): «vaso_» y el nombre de la bebida.
DEL_CASINO = ("cana", "vino", "sidra", "ron", "whisky", "orujo", "agua")
ICONOS = {"bola", "cartel_vinilo", "flecha_arriba", "flecha_der", "flecha_abajo", *(f"copa_{n}" for n in COPAS)}


#: Lo que alguien lleva en la mano: girado, movido y a qué escala.
EN_MANO = {"coctelera": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [0.15] * 3}}


def copa(nombre):
    """El dibujo de una bebida, para el menú de la barra. Vaso, contenido y adorno, vistos de frente."""
    p, f = Pieza(f"copa_{nombre}"), Cara(1, 1, px=96)
    vidrio, borde = (206, 226, 236), (244, 250, 254)

    def lleno(ancho, y0, y1, arriba, abajo, hueco=0.05):
        """Contenido con los lados de un vaso. `ancho(y)`: la mitad de lo que mide el vaso a esa altura."""
        n = 40
        for q in range(n):
            y = y0 + (y1 - y0) * q / n
            a = ancho(y) - hueco
            f.rect(0.5 - a, y, 0.5 + a, y + (y1 - y0) / n + 0.012, mezcla(arriba, abajo, q / (n - 1)))
            f.rect(0.5 - a, y, 0.5 - a + 0.05, y + (y1 - y0) / n + 0.012, mezcla(mezcla(arriba, abajo, q / (n - 1)), (255, 255, 255), 0.35))

    def vaso(ancho, y0, y1):
        izq = [(0.5 - ancho(y0 + (y1 - y0) * q / 16), y0 + (y1 - y0) * q / 16) for q in range(17)]
        der = [(1 - x, y) for x, y in izq]
        f.poli(izq + der[::-1], vidrio, a=120)

    def canto(ancho, y0, y1):
        for lado in (-1, 1):
            f.linea([(0.5 + lado * (ancho(y0 + (y1 - y0) * q / 16) - 0.012), y0 + (y1 - y0) * q / 16) for q in range(17)], borde, 0.028)
        f.linea([(0.5 - ancho(y0), y0), (0.5 + ancho(y0), y0)], borde, 0.03)

    def pie(y0, y1=0.93):
        f.rect(0.475, y0, 0.525, y1, vidrio).rect(0.3, y1, 0.7, y1 + 0.035, borde, 0.015)

    def hielo(c, *sitios):
        for x, y in sitios:
            f.rect(x - 0.07, y - 0.07, x + 0.07, y + 0.07, c, 0.02).rect(x - 0.05, y - 0.05, x + 0.02, y - 0.02, mezcla(c, (255, 255, 255), 0.7), 0.01)
    if nombre == "atardecer":
        w = lambda y: 0.2 - 0.05 * (y - 0.2)
        f.linea([(0.72, 0.02), (0.56, 0.5)], CREMA, 0.045)
        vaso(w, 0.2, 0.95)
        lleno(w, 0.29, 0.91, (250, 196, 74), (214, 62, 70))
        hielo((252, 214, 150), (0.43, 0.4), (0.57, 0.52))
        canto(w, 0.2, 0.95)
        f.rect(0.33, 0.92, 0.67, 0.955, borde)
        f.disco(0.29, 0.21, 0.15, (240, 140, 40)).disco(0.29, 0.21, 0.12, (254, 206, 104))
        for q in range(4):
            a = math.pi * q / 4 + 0.3
            f.linea([(0.29 - 0.11 * math.cos(a), 0.21 - 0.11 * math.sin(a)), (0.29 + 0.11 * math.cos(a), 0.21 + 0.11 * math.sin(a))], (240, 150, 50), 0.016)
    elif nombre == "marea":
        w = lambda y: 0.17 + 0.07 * math.cos((y - 0.2) * 7.2) if y < 0.62 else max(0.03, 0.127 - (y - 0.62) * 0.55)
        f.linea([(0.66, 0.04), (0.53, 0.4)], CORAL, 0.045)
        vaso(w, 0.18, 0.78)
        lleno(w, 0.27, 0.74, (150, 234, 226), (24, 96, 176), 0.035)
        canto(w, 0.18, 0.78)
        pie(0.78)
        f.poli([(0.08, 0.27), (0.27, 0.05), (0.47, 0.22)], CORAL).poli([(0.2, 0.25), (0.27, 0.05), (0.34, 0.235)], CREMA)
        f.linea([(0.27, 0.06), (0.37, 0.42)], (120, 84, 56), 0.022)
    elif nombre == "menta":
        w = lambda y: 0.3 - 0.09 * (y - 0.32)
        f.linea([(0.76, 0.06), (0.6, 0.6)], (246, 240, 220), 0.05)
        vaso(w, 0.32, 0.95)
        lleno(w, 0.42, 0.9, (206, 236, 150), (74, 168, 108))
        hielo((206, 238, 190), (0.36, 0.52), (0.54, 0.6), (0.42, 0.74), (0.62, 0.8))
        canto(w, 0.32, 0.95)
        f.rect(0.26, 0.91, 0.74, 0.955, borde)
        for x, y, g in ((0.3, 0.26, -0.6), (0.44, 0.2, 0.1), (0.52, 0.29, 0.8)):
            c, q = math.cos(g), math.sin(g)
            f.poli([(x + u * c - v * q, y + u * q + v * c) for u, v in ((0, 0.15), (-0.09, 0.02), (0, -0.16), (0.09, 0.02))], (58, 150, 84))
            f.linea([(x - 0.12 * q * -1, y - 0.12 * c), (x + 0.12 * q * -1, y + 0.12 * c)], (134, 208, 140), 0.016)
    else:
        w = lambda y: 0.33 * math.sqrt(max(0.02, 1 - ((y - 0.24) / 0.34) ** 2))
        vaso(w, 0.24, 0.57)
        lleno(w, 0.31, 0.54, (236, 74, 98), (140, 18, 54), 0.03)
        canto(w, 0.24, 0.57)
        pie(0.56)
        f.linea([(0.3, 0.12), (0.72, 0.3)], ORO, 0.02)
        for x, y, c in ((0.38, 0.155, (186, 28, 62)), (0.5, 0.205, (74, 50, 122)), (0.62, 0.255, (186, 28, 62))):
            f.disco(x, y, 0.068, mezcla(c, (0, 0, 0), 0.25)).disco(x - 0.01, y - 0.01, 0.052, c).disco(x - 0.025, y - 0.03, 0.016, (255, 220, 226))
    p.caja(0, 0, 0, 1, 1, 0, frente=f)
    return p


def vaso(nombre):
    """La bebida que se deja en la barra (ciudad/Camareros.java): la misma del menú, con cuerpo."""
    p, vidrio, borde = Pieza(f"vaso_{nombre}"), (214, 232, 240), (246, 251, 254)

    def cuerpo(a, y0, y1, arriba, abajo, aire=0.0, hielo=None):
        """Un tramo cuadrado del vaso: contenido, canto de cristal y brillo. `aire`: lo que queda sin llenar, por arriba."""
        w, h = 2 * a, y1 - y0
        f = Cara(w, h, px=160)
        for q in range(24):
            y = aire + (h - aire) * q / 24
            f.rect(0, y, w, y + (h - aire) / 24 + 0.004, mezcla(arriba, abajo, q / 23))
        if hielo:
            for x, y in ((0.22, 0.3), (0.6, 0.48), (0.34, 0.7)):
                f.rect(x * w, y * h, x * w + 0.034, y * h + 0.034, hielo, 0.005).rect(x * w + 0.005, y * h + 0.005, x * w + 0.02, y * h + 0.013, mezcla(hielo, (255, 255, 255), 0.75))
        if aire:
            f.rect(0, 0, w, aire, vidrio, a=120).rect(0, 0, w, 0.008, borde)
        f.rect(0, 0, 0.006, h, borde).rect(w - 0.006, 0, w, h, borde).rect(w * 0.16, aire + 0.008, w * 0.16 + 0.012, h - 0.008, mezcla(arriba, (255, 255, 255), 0.6))
        p.caja(-a, y0, -a, a, y1, a, frente=f, dorso=f, izq=f, der=f, abajo=vidrio)
        p.caja(0.004 - a, y1 - aire, 0.004 - a, a - 0.004, y1 - aire, a - 0.004, arriba=mezcla(arriba, (255, 255, 255), 0.18))

    def pie(alto, a=0.055):
        p.caja(-a, 0, -a, a, 0.012, a, todo=vidrio)
        p.caja(-0.009, 0.012, -0.009, 0.009, alto, 0.009, frente=borde, dorso=borde, izq=vidrio, der=vidrio)

    def pajita(x, z, y0, y1, c):
        f = Cara(0.016, y1 - y0, CREMA, px=160)
        for k in range(int((y1 - y0) / 0.04) + 1):
            f.rect(0, k * 0.04, 0.016, k * 0.04 + 0.02, c)
        p.caja(x - 0.008, y0, z - 0.008, x + 0.008, y1, z + 0.008, giro=("z", -22.5, (x, y0, z)), frente=f, dorso=f, izq=f, der=f, arriba=c)
    if nombre == "cana":
        p.caja(-0.062, 0, -0.062, 0.062, 0.016, 0.062, todo=borde)
        cuerpo(0.062, 0.016, 0.2, (248, 190, 62), (222, 142, 30))
        p.caja(-0.064, 0.2, -0.064, 0.064, 0.246, 0.064, todo=(252, 246, 230))
        p.caja(-0.05, 0.246, -0.05, 0.05, 0.262, 0.05, todo=(255, 252, 242))
    elif nombre == "vino":
        pie(0.13, 0.055)
        cuerpo(0.056, 0.13, 0.27, (150, 26, 52), (104, 12, 36), 0.06)
    elif nombre == "sidra":
        p.caja(-0.066, 0, -0.066, 0.066, 0.014, 0.066, todo=borde)
        cuerpo(0.066, 0.014, 0.23, (246, 214, 110), (226, 180, 66), 0.13)
    elif nombre == "ron":
        p.caja(-0.07, 0, -0.07, 0.07, 0.018, 0.07, todo=borde)
        cuerpo(0.07, 0.018, 0.19, (196, 104, 40), (140, 62, 24), 0.03, (236, 206, 176))
        f = Cara(0.1, 0.1, px=160).disco(0.05, 0.05, 0.049, (88, 160, 52)).disco(0.05, 0.05, 0.039, (198, 228, 120))
        for q in range(4):
            a = math.pi * q / 4 + 0.3
            f.linea([(0.05 - 0.035 * math.cos(a), 0.05 - 0.035 * math.sin(a)), (0.05 + 0.035 * math.cos(a), 0.05 + 0.035 * math.sin(a))], (120, 184, 70), 0.006)
        p.caja(0.01, 0.15, 0, 0.11, 0.25, 0, frente=f, dorso=f)
    elif nombre == "whisky":
        p.caja(-0.07, 0, -0.07, 0.07, 0.024, 0.07, todo=borde)
        cuerpo(0.07, 0.024, 0.17, (226, 150, 56), (184, 102, 30), 0.06, (250, 224, 184))
    elif nombre == "orujo":
        p.caja(-0.036, 0, -0.036, 0.036, 0.022, 0.036, todo=borde)
        cuerpo(0.036, 0.022, 0.12, (214, 232, 150), (178, 208, 104), 0.018)
    elif nombre == "agua":
        p.caja(-0.058, 0, -0.058, 0.058, 0.016, 0.058, todo=borde)
        cuerpo(0.058, 0.016, 0.24, (176, 222, 246), (120, 186, 230), 0.035, (234, 246, 252))
    elif nombre == "atardecer":
        p.caja(-0.065, 0, -0.065, 0.065, 0.016, 0.065, todo=borde)
        cuerpo(0.065, 0.016, 0.3, (250, 196, 74), (214, 62, 70), 0.035, (252, 214, 150))
        pajita(0.0, 0.02, 0.22, 0.42, CORAL)
        f = Cara(0.12, 0.12, px=160).disco(0.06, 0.06, 0.059, (240, 140, 40)).disco(0.06, 0.06, 0.048, (254, 206, 104))
        for q in range(4):
            a = math.pi * q / 4 + 0.3
            f.linea([(0.06 - 0.044 * math.cos(a), 0.06 - 0.044 * math.sin(a)), (0.06 + 0.044 * math.cos(a), 0.06 + 0.044 * math.sin(a))], (240, 150, 50), 0.007)
        p.caja(-0.125, 0.24, 0, -0.005, 0.36, 0, frente=f, dorso=f)
    elif nombre == "marea":
        pie(0.08)
        cuerpo(0.038, 0.08, 0.14, (48, 130, 196), (24, 96, 176))
        cuerpo(0.056, 0.14, 0.31, (150, 234, 226), (48, 130, 196), 0.03)
        pajita(0.01, -0.02, 0.24, 0.43, CREMA)
        # La sombrilla, abierta sobre el borde.
        lona = Cara(0.17, 0.17, CORAL, px=160)
        for k in range(4):
            lona.poli([(0.085, 0.085), *[(0.085 + 0.13 * math.cos(math.pi * (k / 2 + d)), 0.085 + 0.13 * math.sin(math.pi * (k / 2 + d))) for d in (0, 0.25)]], CREMA)
        eje = ("z", 22.5, (-0.03, 0.28, 0.02))
        p.caja(-0.034, 0.26, 0.016, -0.026, 0.39, 0.024, giro=eje, todo=(120, 84, 56))
        p.caja(-0.115, 0.375, -0.065, 0.055, 0.387, 0.105, giro=eje, arriba=lona, abajo=lona, frente=CORAL, dorso=CORAL, izq=CORAL, der=CORAL)
        p.caja(-0.07, 0.387, -0.02, 0.01, 0.402, 0.06, giro=eje, arriba=CORAL, frente=CREMA, dorso=CREMA, izq=CREMA, der=CREMA)
    elif nombre == "menta":
        p.caja(-0.08, 0, -0.08, 0.08, 0.018, 0.08, todo=borde)
        cuerpo(0.08, 0.018, 0.215, (206, 236, 150), (74, 168, 108), 0.03, (222, 244, 208))
        pajita(0.03, 0.03, 0.14, 0.34, (58, 150, 84))
        f = Cara(0.2, 0.14, px=160)
        for x, y, g in ((0.055, 0.08, -0.7), (0.1, 0.06, 0.05), (0.145, 0.08, 0.75)):
            c, q = math.cos(g), math.sin(g)
            f.poli([(x + u * c - v * q, y + u * q + v * c) for u, v in ((0, 0.058), (-0.03, 0.006), (0, -0.055), (0.03, 0.006))], (58, 150, 84))
            f.linea([(x - 0.045 * q * -1, y - 0.045 * c), (x + 0.045 * q * -1, y + 0.045 * c)], (134, 208, 140), 0.006)
        for g in (45, -45):
            p.caja(-0.12, 0.17, 0, 0.08, 0.31, 0, giro=("y", g, (-0.02, 0.2, 0)), frente=f, dorso=f)
    else:
        pie(0.15, 0.06)
        cuerpo(0.05, 0.15, 0.185, (190, 42, 74), (140, 18, 54))
        cuerpo(0.088, 0.185, 0.27, (236, 74, 98), (190, 42, 74), 0.026)
        # El palillo, apoyado de lado a lado, con tres frutos.
        p.caja(-0.13, 0.27, -0.004, 0.13, 0.278, 0.004, todo=ORO)
        for x, c in ((-0.05, (186, 28, 62)), (0, (74, 50, 122)), (0.05, (186, 28, 62))):
            f = Cara(0.04, 0.04, c, px=160).rect(0.006, 0.006, 0.016, 0.014, (255, 220, 226))
            p.caja(x - 0.02, 0.256, -0.02, x + 0.02, 0.296, 0.02, todo=f)
    return p


def coctelera():
    """La que agita quien sirve: va en su mano."""
    p, plata, brillo, sombra = Pieza("coctelera"), (196, 204, 216), (246, 249, 252), (132, 142, 160)

    def tramo(a, y0, y1):
        f = Cara(2 * a, y1 - y0, plata, px=128)
        f.rect(0, 0, 0.3 * a, y1 - y0, sombra).rect(0.55 * a, 0, 0.95 * a, y1 - y0, brillo).rect(1.7 * a, 0, 2 * a, y1 - y0, sombra)
        p.caja(-a, y0, -a, a, y1, a, frente=f, dorso=f, izq=f, der=f, arriba=plata, abajo=sombra)
    tramo(0.065, 0, 0.2)
    p.caja(-0.069, 0.19, -0.069, 0.069, 0.212, 0.069, todo=ORO)
    tramo(0.052, 0.212, 0.28)
    tramo(0.026, 0.28, 0.325)
    return p


def foto():
    """El dibujo de una foto del fotomatón en el inventario (juego/Fotomaton.java): en la mano y en el marco se ve la de verdad."""
    k = 16
    g = Image.new("RGBA", (64 * k, 64 * k))
    d = ImageDraw.Draw(g)
    p = lambda *v: [round(q * k) for q in v]
    d.rounded_rectangle(p(11, 5, 53, 59), 2 * k, (40, 34, 58, 255))
    d.rounded_rectangle(p(12, 6, 52, 58), 1.5 * k, (253, 250, 243, 255))
    d.rectangle(p(16, 10, 48, 46), (92, 44, 138, 255))
    for x in range(16, 48, 8):  # el telón
        d.rectangle(p(x, 10, x + 4, 46), (112, 56, 160, 255))
    for x, y, r, c in ((21, 16, 2.5, (250, 196, 90)), (42, 15, 3, (70, 196, 214)), (44, 28, 2, (244, 112, 140)), (20, 30, 2, (126, 226, 170))):
        d.ellipse(p(x - r, y - r, x + r, y + r), c + (255,))
    d.rounded_rectangle(p(22, 35, 42, 46.9), 3 * k, (232, 96, 84, 255))
    d.rectangle(p(22, 42, 42, 46), (232, 96, 84, 255))
    d.rounded_rectangle(p(25, 20, 39, 36), 2.5 * k, (240, 184, 140, 255))
    d.rounded_rectangle(p(24, 17, 40, 24), 2.5 * k, (74, 44, 32, 255))
    for x in (29, 35):
        d.ellipse(p(x - 1.2, 26.5, x + 1.2, 29.5), (40, 30, 44, 255))
    d.arc(p(28.5, 27, 35.5, 33), 25, 155, (150, 60, 50, 255), round(1.2 * k))
    d.rectangle(p(16, 46, 48, 47), (222, 214, 200, 255))
    d.rounded_rectangle(p(22, 51, 42, 53.2), k, (214, 76, 92, 255))
    im = g.rotate(-9, Image.BICUBIC).resize((64, 64), Image.LANCZOS)
    (RES / "textures/item").mkdir(parents=True, exist_ok=True)
    im.save(RES / "textures/item/foto.png")
    (RES / "models/item/foto.json").write_text('{"parent": "minecraft:item/generated", "textures": {"layer0": "calvoscraft:item/foto"}}\n')
    (RES / "items/foto.json").write_text('{"model": {"type": "minecraft:model", "model": "calvoscraft:item/foto"}}\n')


#: Los del charco, que son los de las copas de la carta, más vivos.
LIMA_C, NARANJA_C, AMARILLO_C, AZUL_C, ROSA_C = (132, 214, 76), (255, 158, 54), (255, 220, 92), (92, 200, 240), (246, 98, 148)


def burbuja():
    """La de quien ha bebido de más (ciudad/Burbujas.java): casi todo es aire, con el borde claro, un brillo y un reflejo."""
    p, f = Pieza("burbuja"), Cara(1, 1, px=32)
    f.disco(0.5, 0.5, 0.47, (236, 250, 255), 235).disco(0.5, 0.5, 0.4, (176, 226, 250), 120).disco(0.5, 0.5, 0.35, (200, 236, 252), 62)
    f.d.arc(f.b(0.16, 0.16, 0.84, 0.84), 20, 80, (250, 190, 236, 210), f.b(0.06)[0])
    f.disco(0.34, 0.33, 0.1, (255, 255, 255), 250).disco(0.49, 0.235, 0.045, (255, 255, 255), 235)
    p.caja(0, 0, 0, 1, 1, 0, frente=f, dorso=f)
    return p


def charco():
    """El de quien ha bebido demasiado (ciudad/Charco.java): los colores de las cuatro copas, revueltos como un helado derretido, con salpicaduras alrededor."""
    ancho, fondo = 1.5, 1.25
    p, f = Pieza("charco"), Cara(ancho, fondo, px=40)

    def mancha(x, y, r, c, fase, onda=1.0):
        puntos = []
        for k in range(72):
            a = math.tau * k / 72
            q = r * (1 + onda * (0.1 * math.sin(3 * a + fase) + 0.07 * math.sin(5 * a - 1.7 * fase) + 0.045 * math.sin(8 * a + 2.3 * fase)))
            puntos.append((x + q * 1.18 * math.cos(a), y + q * math.sin(a)))
        f.poli(puntos, c)

    g = random.Random(5)
    for a, lejos, r, c in ((0.5, 0.57, 0.055, LIMA_C), (1.9, 0.53, 0.04, NARANJA_C), (2.8, 0.56, 0.06, AZUL_C), (4.0, 0.54, 0.045, ROSA_C), (5.2, 0.55, 0.05, LIMA_C), (5.8, 0.58, 0.03, NARANJA_C)):
        x, y = ancho / 2 + lejos * 1.2 * math.cos(a), fondo / 2 + lejos * math.sin(a)
        f.disco(x, y, r, mezcla(c, (0, 0, 0), 0.25)).disco(x, y - 0.006, r * 0.82, c)
    x, y = ancho / 2, fondo / 2
    mancha(x, y + 0.012, 0.455, mezcla(LIMA_C, (0, 0, 0), 0.35), 1.1)
    mancha(x, y, 0.44, LIMA_C, 1.1)
    for dx, dy, r, c, fase in ((0.03, -0.02, 0.365, NARANJA_C, 2.4), (-0.03, 0.02, 0.29, AMARILLO_C, 3.9), (0.03, 0.01, 0.235, AZUL_C, 0.7), (-0.01, -0.02, 0.165, ROSA_C, 5.0), (0.02, 0.01, 0.085, LIMA_C, 2.0)):
        mancha(x + dx, y + dy, r, mezcla(c, (0, 0, 0), 0.12), fase, 1.5)
        mancha(x + dx, y + dy - 0.008, r * 0.95, c, fase, 1.5)
    for _ in range(9): # Los tropezones.
        a, q = g.uniform(0, math.tau), g.uniform(0.1, 0.36)
        tx, ty, c = x + q * 1.15 * math.cos(a), y + q * math.sin(a), g.choice((NARANJA_C, ROSA_C, AMARILLO_C, AZUL_C))
        f.disco(tx, ty + 0.008, 0.03, mezcla(c, (0, 0, 0), 0.4)).disco(tx, ty, 0.027, mezcla(c, (255, 255, 255), 0.2))
    for bx, by, r in ((-0.3, -0.24, 0.032), (-0.22, -0.285, 0.018), (0.3, 0.16, 0.022)):
        f.disco(x + bx, y + by, r, (255, 255, 255), 235)
    p.caja(0, 0, 0, ancho, 0, fondo, arriba=f)
    return p


def main():
    for c in ("models/item", "items", "textures/item"):
        shutil.rmtree(RES / c / "fiesta", ignore_errors=True)
    piezas = [cabina(), altavoz(), bola(), botellero(), taburete(), sofa("sofa_granate", 2.8, (142, 44, 60)), sofa("sofa_verde", 2.4, (46, 104, 92)), sofa("sofa_azul", 2.8, (54, 76, 128)), mesita(), maquina(), fotomaton(), perchero(), cordon(),
              cartelera("cartel_bola", (112, 58, 122), dib_bola), cartelera("cartel_vinilo", (196, 88, 70), dib_vinilo), pantalla(), *(flecha_suelta(n, g, c) for n, g, c in (("izq", 270, TURQUESA), ("abajo", 180, CORAL), ("arriba", 0, AMBAR), ("der", 90, VIOLETA))),
              botellero("botellero_vip", (34, 32, 38), ORO, ORO2), sofa("sofa_vip", 2.4, ESMERALDA, ORO, ORO2), taburete("taburete_vip", ESMERALDA, ORO, ORO2), mesita("mesita_vip", ORO, ORO2, (-0.27, 0.27)), cubitera(), cordon("cordon_vip", ORO, ORO2), arana(), barra_vip(), cartel_vip(), *(copa(n) for n in COPAS), burbuja(), charco(), *(vaso(n) for n in (*COPAS, *DEL_CASINO)), coctelera()]
    datos = {p.nombre: p.escribir() for p in piezas}
    for n, (zocalo, muro, dibujo) in PAPELES.items():
        datos[n] = papel(n, CARAS[n], zocalo, muro, dibujo).escribir()
    for n, c in zip(("coral", "ambar", "violeta", "turquesa"), FOCOS):
        p = foco(n, c)
        datos[p.nombre] = p.escribir()
        haz(n, c)
    pista()
    ecualizador()
    foto()
    total = sum(Image.open(f).width * Image.open(f).height for f in (RES / "textures/item/fiesta").glob("*.png"))
    for n, d in datos.items():
        print(f"{n:15} {d['caras']:4} caras  {d['puntos']:7} puntos  escala {d['e']}")
    print("Imágenes:", total, "puntos")
    return datos


if __name__ == "__main__":
    d = main()
    (RES.parent.parent / "calvoscraft/fiesta.json").parent.mkdir(parents=True, exist_ok=True)
    (RES.parent.parent / "calvoscraft/fiesta.json").write_text(json.dumps(d, indent=1))
