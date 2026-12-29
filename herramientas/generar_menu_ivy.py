#!/usr/bin/env python3
"""Dibuja el menú de Ivy: fondo, botones que cambian y casillas de los regalos.

El menú es un cofre de Minecraft. El fondo va como letras enormes delante del título, así que lo tapa entero.
Todo se dibuja a 4× (un píxel del menú son cuatro) y se reparte en piezas de 256, el máximo de una letra.
"""
import json
import math
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
E = 4  # píxeles de imagen por píxel de menú
SS = 3  # suavizado
X0, Y0, ANCHO, ALTO = -4, -10, 184, 236  # el lienzo, respecto a la esquina del cofre
TITULO = (8, 6 + 7)  # dónde empieza a escribir el juego: x, y de la línea base

NOCHE, CARTA, CARTA2, LINEA = (17, 26, 48), (28, 41, 71), (36, 52, 88), (52, 72, 114)
BLANCO, SUAVE = (244, 247, 255), (165, 180, 212)
ORO, ORO2, TINTA = (255, 204, 77), (240, 164, 41), (62, 38, 8)
VERDE, CORAL, CIELO, LILA = (88, 196, 122), (247, 117, 117), (94, 178, 245), (176, 132, 235)


def letra(t):
    return ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(t * E * SS))


class Lienzo:
    """Dibuja en coordenadas del menú, con decimales, y sale suavizado."""

    def __init__(self, x, y, w, h):
        self.x, self.y, self.w, self.h = x, y, w, h
        self.im = Image.new("RGBA", (round(w * E * SS), round(h * E * SS)))

    def _p(self, x, y):
        return ((x - self.x) * E * SS, (y - self.y) * E * SS)

    def _capa(self, pintar, color):
        m = Image.new("L", self.im.size)
        pintar(ImageDraw.Draw(m))
        if callable(color):
            relleno = Image.new("RGBA", (1, self.im.height))
            for y in range(self.im.height):
                relleno.putpixel((0, y), color(self.y + y / (E * SS)))
            relleno = relleno.resize(self.im.size)
        else:
            relleno = Image.new("RGBA", self.im.size, color if len(color) == 4 else color + (255,))
        relleno.putalpha(ImageChops.multiply(relleno.getchannel("A"), m))
        self.im.alpha_composite(relleno)

    def caja(self, x, y, w, h, r, color):
        a, b = self._p(x, y), self._p(x + w, y + h)
        self._capa(lambda d: d.rounded_rectangle((*a, b[0] - 1, b[1] - 1), r * E * SS, fill=255), color)

    def disco(self, x, y, r, color):
        a, b = self._p(x - r, y - r), self._p(x + r, y + r)
        self._capa(lambda d: d.ellipse((*a, *b), fill=255), color)

    def forma(self, puntos, color):
        self._capa(lambda d: d.polygon([self._p(*p) for p in puntos], fill=255), color)

    def trazo(self, puntos, grosor, color):
        ps = [self._p(*p) for p in puntos]
        g = grosor * E * SS

        def pintar(d):
            d.line(ps, fill=255, width=round(g), joint="curve")
            for x, y in ps:
                d.ellipse((x - g / 2, y - g / 2, x + g / 2, y + g / 2), fill=255)

        self._capa(pintar, color)

    def texto(self, t, x, y, tam, color, ancla="ls"):
        self._capa(lambda d: d.text(self._p(x, y), t, font=letra(tam), fill=255, anchor=ancla), color)

    def pegar(self, im, x, y):
        a = self._p(x, y)
        self.im.alpha_composite(im, (round(a[0]), round(a[1])))

    def lista(self):
        return self.im.resize((round(self.w * E), round(self.h * E)), Image.Resampling.LANCZOS)


def tono(a, b, y0, y1):
    def en(y):
        t = min(1, max(0, (y - y0) / (y1 - y0)))
        return tuple(round(p + (q - p) * t) for p, q in zip(a, b)) + (255,)
    return en


def busto(piel, alto):
    """La cabeza y los hombros de una skin vistos en tres cuartos, con su capa exterior."""
    giro, cabeceo, z = math.radians(-24), math.radians(9), alto / 13
    caras = []

    def caja(origen, tam, uv, crece, corte=99):
        (ox, oy, oz), (w, h, d), (u, v) = origen, tam, uv
        for cara, cu, cv, cw, ch in (("frente", u + d, v + d, w, h), ("izq", u + d + w, v + d, d, h), ("der", u, v + d, d, h), ("arriba", u + d, v, w, d)):
            for i in range(cw):
                for j in range(min(ch, corte) if cara != "arriba" else ch):
                    c = piel.getpixel((cu + i, cv + j))
                    if c[3] < 128:
                        continue
                    quad = []
                    for a, b in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                        if cara == "frente":
                            p = (a / w, 1 - b / h, 1)
                        elif cara == "izq":
                            p = (1, 1 - b / h, 1 - a / d)
                        elif cara == "der":
                            p = (0, 1 - b / h, a / d)
                        else:
                            p = (a / w, 1, b / d)
                        quad.append(tuple(o + (q * (t + 2 * crece) - crece) for o, q, t in zip((ox, oy, oz), p, (w, h, d))))
                    luz = {"frente": 1, "izq": 0.78, "der": 0.88, "arriba": 1.08}[cara]
                    caras.append((quad, tuple(min(255, round(k * luz)) for k in c[:3])))

    caja((-4, 0, -4), (8, 8, 8), (0, 0), 0)
    caja((-4, 0, -4), (8, 8, 8), (32, 0), 0.5)
    caja((-4, -12, -2), (8, 12, 4), (16, 16), 0, 5)
    caja((-4, -12, -2), (8, 12, 4), (16, 32), 0.25, 5)
    caja((-7, -12, -2), (3, 12, 4), (40, 16), 0, 5)
    caja((4, -12, -2), (3, 12, 4), (32, 48), 0, 5)

    def proyectar(p):
        x, y, zz = p
        x, zz = x * math.cos(giro) + zz * math.sin(giro), -x * math.sin(giro) + zz * math.cos(giro)
        y, zz = y * math.cos(cabeceo) - zz * math.sin(cabeceo), y * math.sin(cabeceo) + zz * math.cos(cabeceo)
        return x, y, zz

    k = z * E * SS
    im = Image.new("RGBA", (round(16 * k), round(16 * k)))
    d = ImageDraw.Draw(im)
    listas = []
    for quad, color in caras:
        ps = [proyectar(p) for p in quad]
        area = sum(ps[i][0] * ps[(i + 1) % 4][1] - ps[(i + 1) % 4][0] * ps[i][1] for i in range(4))
        if area < 0:
            listas.append((sum(p[2] for p in ps), [((p[0] + 8) * k, (10 - p[1]) * k) for p in ps], color))
    for _, ps, color in sorted(listas, key=lambda c: c[0]):
        d.polygon(ps, fill=color + (255,), outline=color + (255,))
    return im


def moneda(l, x, y, r):
    l.disco(x, y, r, ORO2)
    l.disco(x, y - r * 0.08, r * 0.86, ORO)
    l.disco(x, y, r * 0.5, ORO2)
    l.disco(x - r * 0.12, y - r * 0.14, r * 0.38, (255, 226, 140))


def regalo(l, x, y, t, caja_, lazo, abierto=False):
    """Centrado en x, y; t es el lado."""
    s = t / 16
    y += 1.5 * s
    l.caja(x - 6 * s, y - 2 * s, 12 * s, 8 * s, 1.2 * s, caja_)
    l.caja(x - 1.3 * s, y - 2 * s, 2.6 * s, 8 * s, 0, lazo)
    if abierto:
        return
    l.caja(x - 7 * s, y - 5 * s, 14 * s, 3.6 * s, 1.2 * s, caja_)
    l.caja(x - 1.3 * s, y - 5 * s, 2.6 * s, 3.6 * s, 0, lazo)
    l.trazo([(x, y - 5 * s), (x - 3.6 * s, y - 8 * s), (x - 4.4 * s, y - 5.8 * s), (x, y - 5 * s)], 1.5 * s, lazo)
    l.trazo([(x, y - 5 * s), (x + 3.6 * s, y - 8 * s), (x + 4.4 * s, y - 5.8 * s), (x, y - 5 * s)], 1.5 * s, lazo)


def carta(l, x, y, w, h, color, nombre, detalle, icono):
    l.caja(x, y + 1.2, w, h, 5, (10, 16, 32))
    l.caja(x, y, w, h, 5, CARTA2)
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 4.3, CARTA)
    l.caja(x + 4, y + 4, 15, 15, 4, color)
    icono(l, x + 11.5, y + 11.5)
    l.texto(nombre, x + 4, y + h - 4.6, 7.2, BLANCO)
    if detalle:
        l.texto(detalle, x + w - 4.5, y + 14, 6.2, SUAVE, "rs")


def i_encargo(l, x, y):
    l.caja(x - 4, y - 4.6, 8, 10, 1.4, BLANCO)
    l.caja(x - 2, y - 5.8, 4, 2.4, 1, TINTA)
    for k in (-1.4, 0.8, 3):
        l.caja(x - 2.4, y + k, 4.8, 0.9, 0.4, (150, 120, 70))


def i_casa(l, x, y):
    l.forma([(x - 6, y + 0.4), (x, y - 5.4), (x + 6, y + 0.4)], BLANCO)
    l.caja(x - 4, y - 0.4, 8, 5.6, 0.8, BLANCO)
    l.caja(x - 1.3, y + 1.6, 2.6, 3.6, 0.6, VERDE)


def i_cura(l, x, y):
    l.disco(x - 2.4, y - 1.6, 3, BLANCO)
    l.disco(x + 2.4, y - 1.6, 3, BLANCO)
    l.forma([(x - 5.1, y - 0.2), (x + 5.1, y - 0.2), (x, y + 5.2)], BLANCO)


def boton(l, x, y, w, h, nombre, color):
    l.caja(x, y, w, h, h / 2, LINEA)
    l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, h / 2 - 0.7, CARTA2)
    l.disco(x + 6.6, y + h / 2, 2, color)
    l.texto(nombre, x + 11, y + h / 2 + 2.3, 6.4, BLANCO)


def fondo(piel):
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    l.caja(-2.2, -2.2, 180.4, 226.4, 7.4, NOCHE)
    # Cabecera
    l.caja(-2.2, -2.2, 180.4, 34, 7.4, tono((96, 70, 160), (54, 48, 108), -2, 32))
    l.caja(-2.2, 24, 180.4, 8, 0, tono((60, 51, 116), (50, 46, 102), 24, 32))
    for x, y, r in ((150, 2, 26), (168, 26, 14), (96, -2, 12)):
        halo = Lienzo(X0, Y0, ANCHO, ALTO)
        halo.disco(x, y, r, (255, 255, 255, 14))
        halo.im.putalpha(ImageChops.multiply(halo.im.getchannel("A"), l.im.getchannel("A")))
        l.im.alpha_composite(halo.im.crop((0, 0, halo.im.width, round((32 - Y0) * E * SS))))
    # Asoma un poco por arriba, sin salirse de una ventana pequeña.
    cara = busto(piel, 33)
    l.pegar(cara.crop((0, 0, cara.width, round((32 - (-10)) * E * SS))), 1, -10)
    l.texto("Ivy", 45, 12, 13, BLANCO)
    l.caja(118, 2, 54, 13, 6.5, (34, 30, 74))
    moneda(l, 125.5, 8.5, 4.6)
    # Semana de regalos
    l.caja(5, 34.5, 166, 39.5, 6, CARTA)
    l.caja(26 + 9, 44.3, 108, 1.4, 0, LINEA)
    # Tarjetas
    carta(l, 5, 77, 53, 31, ORO2, "Encargo", "", i_encargo)
    carta(l, 61.5, 77, 53, 31, VERDE, "Parcelas", "", i_casa)
    carta(l, 118, 77, 53, 31, CORAL, "Cúrame", "gratis", i_cura)
    boton(l, 5, 111, 53, 13, "Salvaje", CIELO)
    boton(l, 61.5, 111, 53, 13, "Cazacalvas", ORO)
    boton(l, 118, 111, 53, 13, "Ayuda", LILA)
    # Inventario del jugador
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def barra(texto, color, sombra, tinta):
    """El botón grande de la semana de regalos: 126 de ancho, en la fila tres."""
    l = Lienzo(26, 54, 126, 18)
    l.caja(26, 56.4, 126, 14.6, 6, sombra)
    l.caja(26, 55, 126, 14, 6, color)
    l.texto(texto, 89, 65, 8, tinta, "ms")
    return l.lista()


def progreso(n):
    """Barra del encargo, de 0 a 10."""
    l = Lienzo(26, 80, 29, 8)
    l.caja(26, 85, 28, 3, 1.5, (16, 24, 44))
    if n:
        l.caja(26, 85, 28 * n / 10, 3, 1.5, VERDE if n == 10 else ORO)
    return l.lista()


def casillas():
    """Los siete días van como objetos: así cada uno enseña su premio al pasar por encima."""
    def una(nombre, pintar, fondo_):
        l = Lienzo(0, 0, 16, 16)
        l.caja(0, 0, 16, 16, 4.4, fondo_)
        pintar(l)
        l.lista().save(carpeta / f"{nombre}.png", optimize=True)
        (RES / f"items/{nombre}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{nombre}"}}) + "\n")
        (RES / f"models/item/{nombre}.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"calvoscraft:item/{nombre}"}}) + "\n")

    carpeta = RES / "textures/item"
    for d in (carpeta, RES / "items", RES / "models/item"):
        d.mkdir(parents=True, exist_ok=True)
    una("dia_hecho", lambda l: l.trazo([(4.6, 8.4), (7, 10.8), (11.6, 5.6)], 1.9, BLANCO), VERDE)
    una("dia_hoy", lambda l: regalo(l, 8, 8.4, 12.5, (214, 66, 84), BLANCO), ORO)
    una("dia_luego", lambda l: regalo(l, 8, 8.4, 11, (96, 116, 162), (134, 153, 198)), LINEA)
    una("dia_gordo", lambda l: regalo(l, 8, 8.4, 12.5, LILA, ORO), (76, 58, 128))
    # Botón sin dibujo: el dibujo está en el fondo.
    (RES / "items/nada.json").write_text(json.dumps({"model": {"type": "minecraft:empty"}}) + "\n")


def piezas(im, x, y, letras, proveedores, nombre):
    """Reparte una imagen en letras de 256 como mucho. Devuelve el texto que la dibuja en su sitio y deja el cursor donde estaba."""
    hoja = RES / "textures/font"
    texto = ""
    cursor = TITULO[0]
    for fila in range(0, im.height, 256):
        for col in range(0, im.width, 256):
            t = im.crop((col, fila, min(col + 256, im.width), min(fila + 256, im.height)))
            # El juego recorta los bordes vacíos al medir: una esquina casi invisible lo evita.
            if t.getpixel((t.width - 1, 0))[3] == 0:
                t.putpixel((t.width - 1, 0), (0, 0, 0, 1))
            c = chr(next(letras))
            archivo = f"{nombre}_{fila // 256}{col // 256}.png"
            t.save(hoja / archivo, optimize=True)
            proveedores.append({
                "type": "bitmap", "file": f"calvoscraft:font/{archivo}", "height": t.height // E, "ascent": TITULO[1] - (y + fila // E), "chars": [c],
            })
            texto += mover(x + col // E - cursor) + c
            cursor = x + col // E + t.width // E + 1
    return texto + mover(TITULO[0] - cursor)


ESPACIOS = {chr(0xE100 + i): 2 ** i for i in range(9)} | {chr(0xE110 + i): -(2 ** i) for i in range(9)}


def mover(n):
    base = 0xE100 if n >= 0 else 0xE110
    return "".join(chr(base + i) for i in range(9) if abs(n) >> i & 1)


def main():
    hoja = RES / "textures/font"
    for viejo in hoja.glob("menu_*.png"):
        viejo.unlink()
    piel = Image.open(RES / "textures/entity/ivy.png").convert("RGBA")
    letras = iter(range(0xE200, 0xE300))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"fondo": piezas(fondo(piel), X0, Y0, letras, prov, "menu_ivy")}
    trozos["recoger"] = piezas(barra("Recoger el regalo de hoy", ORO, ORO2, TINTA), 26, 54, letras, prov, "menu_recoger")
    trozos["vuelve"] = piezas(barra("Mañana hay otro", CARTA2, (20, 30, 54), SUAVE), 26, 54, letras, prov, "menu_vuelve")
    trozos["progreso"] = [piezas(progreso(n), 26, 80, letras, prov, f"menu_progreso{n}") for n in range(11)]
    fuentes = RES / "font"
    fuentes.mkdir(parents=True, exist_ok=True)
    (fuentes / "menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    # Las mismas letras a distintas alturas, para escribir en cualquier sitio del menú.
    for nombre, tam, y in (("monedas", 8, 11.3), ("frase", 8, 25.5), ("cuenta", 6.4, 83)):
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, y - TITULO[1]]},
        ]}, indent=1) + "\n")
    (fuentes / "fredoka.ttf").write_bytes((RAIZ / "herramientas/letras/fredoka.ttf").read_bytes())
    # Cuánto ocupa cada letra, para poder centrar: el servidor no sabe medir.
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), 1000)
    anchos = {c: round(f.getlength(c)) for c in map(chr, [*range(32, 127), *map(ord, "áéíóúüñÁÉÍÓÚÜÑ¡¿·×«»…")])}
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_ivy.json").write_text(json.dumps(trozos | {"anchos": anchos}) + "\n")
    casillas()


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_ivy.py ver.png
    import sys
    if len(sys.argv) > 1:
        im = fondo(Image.open(RES / "textures/entity/ivy.png").convert("RGBA"))
        im.alpha_composite(barra("Recoger el regalo de hoy", ORO, ORO2, TINTA), ((26 - X0) * E, (54 - Y0) * E))
        im.alpha_composite(progreso(6), ((26 - X0) * E, (80 - Y0) * E))
        for i, n in enumerate(("hecho", "hecho", "hoy", "luego", "luego", "luego", "gordo")):
            im.alpha_composite(Image.open(RES / f"textures/item/dia_{n}.png"), ((26 + i * 18 - X0) * E, (36 - Y0) * E))
        im.save(sys.argv[1])
