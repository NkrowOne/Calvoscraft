#!/usr/bin/env python3
"""Dibuja el menú de Ivy: fondo, botones que cambian y casillas de los regalos.

El menú es un cofre de Minecraft. El fondo va como letras enormes delante del título, así que lo tapa entero.
Todo se dibuja a 4× (un píxel del menú son cuatro) y se reparte en piezas de 256, el máximo de una letra.
"""
import json
import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
E = 4  # píxeles de imagen por píxel de menú
SS = 3  # suavizado
FINO = 6  # divisiones de cada píxel al escribir
LETRAS = [*map(chr, range(32, 127)), *"áéíóúüñÁÉÍÓÚÜÑ¡¿·×«»…"]
X0, Y0, ANCHO, ALTO = -4, -10, 184, 236  # el lienzo, respecto a la esquina del cofre
TITULO = (8, 6 + 7)  # dónde empieza a escribir el juego: x, y de la línea base

NOCHE, CARTA, CARTA2, LINEA = (17, 26, 48), (28, 41, 71), (36, 52, 88), (52, 72, 114)
#: La cabecera de todos los menús.
AZUL, AZUL2 = (43, 92, 158), (28, 63, 117)
#: El de Ivy: un malva rosado, para que destaquen su pelo verde y su vestido.
MALVA, MALVA2 = (164, 76, 136), (104, 48, 96)
BLANCO, SUAVE = (244, 247, 255), (165, 180, 212)
#: La moneda y los marcos dorados: su brillo, su sombra y el fondo oscuro de dentro.
CLARO, BRONCE, HONDO = (255, 236, 160), (150, 88, 20), (9, 15, 32)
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

    def caja(self, x, y, w, h, r, color, arriba=True):
        """La esquina de un botón mide como la del contorno que le pone el modpack (BotonesDibujados): 6, o la mitad del alto si no llega a 12. @param arriba si también redondea las de arriba"""
        a, b = self._p(x, y), self._p(x + w, y + h)
        self._capa(lambda d: d.rounded_rectangle((*a, b[0] - 1, b[1] - 1), r * E * SS, fill=255, corners=(arriba, arriba, True, True)), color)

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


def velo(im):
    """Las tarjetas azul marino, en blanco o negro transparente: así toman el color del panel que tengan detrás, que es distinto en cada menú."""
    p = np.asarray(im.convert("RGBA")).astype(float)
    r, g, b, a = (p[..., k] for k in range(4))
    lejos = np.maximum(abs(r - 17 - (b - 48) * 0.545), abs(g - 26 - (b - 48) * 0.7))
    # 1 si es uno de nuestros azules marinos; 0 si es otro color.
    marino = np.clip((20 - lejos) / 10, 0, 1) * (b < 150)
    # El juego no pinta lo que tiene menos de una décima de opacidad: la tarjeta más tenue pasa de ahí.
    luz = np.where(g >= 26, np.clip((g - 27) / 12, 0, 1) * 0.055 + (g - 26) / 229, (26 - g) / 26 * 0.8)
    alfa = a * (marino * luz + 1 - marino)
    # El color de lo que queda, sin su parte de azul.
    tono_ = np.where(g >= 26, 255, 0)
    peso = np.where(alfa > 0, a * (1 - marino) / np.maximum(alfa, 1e-6), 0)
    return Image.fromarray(np.stack([*(c * peso + tono_ * (1 - peso) for c in (r, g, b)), alfa], -1).round().clip(0, 255).astype("uint8"), "RGBA")


def busto(alto):
    """El retrato que saca retrato_ivy.py de su modelo; alto, en píxeles del menú."""
    n = round(alto * E * SS)
    return Image.open(RAIZ / "herramientas/retrato_ivy.png").convert("RGBA").resize((n, n), Image.Resampling.LANCZOS)


def corona(l, x, y, r, color):
    """La corona de la casa, en relieve sobre la moneda."""
    l.forma([(x - r, y - r * 0.5), (x - r * 0.5, y + r * 0.05), (x, y - r * 0.85), (x + r * 0.5, y + r * 0.05), (x + r, y - r * 0.5), (x + r * 0.78, y + r * 0.62), (x - r * 0.78, y + r * 0.62)], color)


def moneda(l, x, y, r, canto=0.16):
    """Una moneda de oro con su canto, su cerco y la corona."""
    l.disco(x, y + r * canto, r, BRONCE)
    l.disco(x, y, r, tono(CLARO, ORO2, y - r, y + r))
    l.disco(x, y, r * 0.8, tono((214, 136, 30), (244, 178, 60), y - r, y + r))
    l.disco(x, y + r * 0.04, r * 0.74, tono(ORO, (246, 176, 48), y - r, y + r))
    corona(l, x, y + r * 0.1, r * 0.46, (176, 104, 18))
    corona(l, x, y + r * 0.02, r * 0.46, CLARO)
    l.trazo([(x - r * 0.62, y - r * 0.3), (x - r * 0.36, y - r * 0.6)], r * 0.12, (255, 252, 226))


def panel(l, x, y, w, h, r=6):
    """Una tarjeta con borde y algo de luz: la de los menús de compras."""
    l.caja(x, y + 1, w, h, r, (7, 12, 26))
    l.caja(x, y, w, h, r, tono((92, 132, 200), (44, 74, 132), y, y + h))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, r - 0.7, tono((54, 88, 148), (24, 39, 74), y, y + h))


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


def boton(l, x, y, w, h, nombre, color):
    l.caja(x, y, w, h, 6, LINEA)
    l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, 5.3, CARTA2)
    l.disco(x + 6.6, y + h / 2, 2, color)
    l.texto(nombre, x + 11, y + h / 2 + 2.3, 6.4, BLANCO)


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, tono((236, 158, 196), (112, 56, 88), -3, 150))
    l.caja(-1.8, -1.8, 179.6, 225.6, 7, NOCHE)
    l.caja(-1.8, 20, 179.6, 108, 0, tono(MALVA2, NOCHE, 20, 110))
    # Cabecera
    l.caja(-1.8, -1.8, 179.6, 33.6, 7, tono(MALVA, MALVA2, -2, 32))
    l.caja(-1.8, 24, 179.6, 7.8, 0, tono((114, 53, 102), MALVA2, 24, 32))
    for x, y, r in ((150, 2, 26), (168, 26, 14), (96, -2, 12)):
        halo = Lienzo(X0, Y0, ANCHO, ALTO)
        halo.disco(x, y, r, (255, 255, 255, 14))
        halo.im.putalpha(ImageChops.multiply(halo.im.getchannel("A"), l.im.getchannel("A")))
        l.im.alpha_composite(halo.im.crop((0, 0, halo.im.width, round((32 - Y0) * E * SS))))
    # Asoma un poco por arriba, sin salirse de una ventana pequeña.
    l.pegar(busto(42), 0, -10)
    l.texto("Ivy", 45, 12, 13, BLANCO)
    return l.lista()


def opcion(l, x, nombre):
    """Una de las dos tarjetas de abajo; lo demás lo escribe el servidor y el icono es un objeto."""
    l.caja(x, 140.7, 81.5, 53.5, 6, (10, 16, 32))
    l.caja(x, 139.5, 81.5, 53.5, 6, LINEA)
    l.caja(x + 0.8, 140.3, 79.9, 51.9, 5.3, CARTA)
    l.texto(nombre, x + 25, 160, 8.6, BLANCO)


def principal():
    """La semana de regalos, el encargo del día y, abajo, lo demás que hace por ti."""
    l = Lienzo(4, 34, 168, 180)
    l.caja(5, 34.5, 166, 41.5, 6, CARTA)
    l.caja(26 + 9, 44.3, 108, 1.4, 0, LINEA)
    l.caja(5, 80.2, 166, 45.3, 6, (10, 16, 32))
    l.caja(5, 79, 166, 45.3, 6, LINEA)
    l.caja(5.8, 79.8, 164.4, 43.7, 5.3, CARTA)
    l.texto("Encargo del día", 30, 92.4, 8.6, BLANCO)
    l.caja(122, 84, 44, 35.3, 5, NOCHE)
    l.texto("Recompensa", 144, 93.4, 5.8, SUAVE, "ms")
    moneda(l, 134, 106.6, 5.2)
    opcion(l, 5, "Parcelas")
    opcion(l, 89.5, "Curación")
    boton(l, 5, 198, 53, 14.6, "Salvaje", CIELO)
    boton(l, 61.5, 198, 53, 14.6, "Combates", ORO)
    boton(l, 118, 198, 53, 14.6, "Ayuda", LILA)
    return l.lista()


def barra(texto, color, sombra, tinta):
    """El botón grande de la semana de regalos: 126 de ancho, en la fila tres."""
    l = Lienzo(26, 54, 126, 18)
    l.caja(26, 56.4, 126, 14.6, 6, sombra)
    l.caja(26, 55, 126, 14, 6, color)
    l.texto(texto, 89, 65, 8, tinta, "ms")
    return l.lista()


def recibo():
    """Lo que se acaba de recibir, en el sitio de la semana y el encargo; debajo, cuánto se tiene y cuándo hay más."""
    l = Lienzo(4, 34, 168, 162)
    l.caja(5, 34.5, 166, 90.5, 6, CARTA)
    l.caja(5, 139.5, 166, 53.5, 6, CARTA)
    moneda(l, 30, 166, 12)
    l.disco(56, 180.2, 2, VERDE)
    return l.lista()


def premio(i, n):
    """El sitio del premio i de n: el objeto cae en una casilla del cofre."""
    x = 88 + (2 * i - n + 1) * 18
    l = Lienzo(x - 18, 62, 36, 50)
    l.caja(x - 17, 64.5, 34, 46, 5, LINEA)
    l.caja(x - 16.2, 65.3, 32.4, 44.4, 4.3, CARTA2)
    return l.lista()


def progreso(n):
    """Barra del encargo, de 0 a 10."""
    l = Lienzo(29, 107, 88, 8)
    l.caja(30, 108.4, 86, 5, 2.5, (16, 24, 44))
    if n:
        l.caja(30, 108.4, max(5, 86 * n / 10), 5, 2.5, VERDE if n == 10 else ORO)
    return l.lista()


def vale(l):
    """Una tirada gratis: un vale con sus dos muescas y una estrella."""
    l.caja(0.8, 3.4, 14.4, 9.6, 2, (132, 92, 196))
    l.caja(0.8, 3, 14.4, 9, 2, LILA)
    for x in (0.6, 15.4):
        l.disco(x, 7.6, 1.7, CARTA2)
    puntas = [(8 + r * math.sin(k * math.pi / 5), 7.6 - r * math.cos(k * math.pi / 5)) for k in range(10) for r in ((3.4, 1.5)[k % 2],)]
    l.forma(puntas, ORO)


def tragaperras(l):
    """Tiradas gratis de las tragaperras: la máquina, con tres sietes y su palanca."""
    l.caja(3.4, 0.6, 7.6, 3.6, 1.2, ORO)
    l.caja(1.6, 3, 11.2, 12.2, 1.8, (150, 30, 48))
    l.caja(1.6, 3, 11.2, 11.4, 1.8, (214, 56, 72))
    l.caja(2.7, 4.4, 9, 5.4, 1, ORO)
    for x in (3.4, 6.1, 8.8):
        l.caja(x, 5.1, 2.2, 4, 0.5, BLANCO)
        l.trazo([(x + 0.5, 6), (x + 1.7, 6), (x + 0.9, 8.3)], 0.6, (206, 48, 62))
    l.caja(3.8, 11, 6.8, 2, 0.8, (92, 18, 36))
    for x in (5.2, 7.2, 9.2):
        l.disco(x, 12, 0.6, ORO)
    l.trazo([(12.8, 9.4), (14.2, 9.4), (14.2, 5.4)], 0.9, (206, 216, 234))
    l.disco(14.2, 4.6, 1.5, (240, 74, 92))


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
    una("premio_monedas", lambda l: moneda(l, 8, 8, 6.6), (0, 0, 0, 0))
    una("premio_tirada", vale, (0, 0, 0, 0))
    una("premio_tragaperras", tragaperras, (0, 0, 0, 0))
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
    letras = iter(range(0xE200, 0xE300))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"fondo": piezas(fondo(), X0, Y0, letras, prov, "menu_ivy")}
    trozos["principal"] = piezas(principal(), 4, 34, letras, prov, "menu_principal")
    trozos["recoger"] = piezas(barra("Recoger el regalo de hoy", ORO, ORO2, TINTA), 26, 54, letras, prov, "menu_recoger")
    trozos["vuelve"] = piezas(barra("Vuelve mañana", CARTA2, (20, 30, 54), SUAVE), 26, 54, letras, prov, "menu_vuelve")
    trozos["progreso"] = [piezas(progreso(n), 29, 107, letras, prov, f"menu_progreso{n}") for n in range(11)]
    trozos["recibo"] = piezas(recibo(), 4, 34, letras, prov, "menu_recibo")
    trozos["premios"] = [[piezas(premio(i, n), 88 + (2 * i - n + 1) * 18 - 18, 62, letras, prov, f"menu_premio{n}{i}") for i in range(n)] for n in range(1, 5)]
    fuentes = RES / "font"
    fuentes.mkdir(parents=True, exist_ok=True)
    (fuentes / "menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    # Las mismas letras a distintas alturas, para escribir en cualquier sitio del menú.
    medidas = {}
    for nombre, tam, y in (
        ("frase", 8, 25.5), ("cuenta", 6.4, 120.2), ("encargo", 6.8, 103), ("paga", 10, 110),
        ("detalle0", 6.4, 170), ("detalle1", 6.4, 179.4), ("detalle2", 8, 180),
        ("recibo_titulo", 9.6, 53), ("recibo_cuanto", 8.6, 97), ("recibo_que0", 5.6, 102.8), ("recibo_que1", 5.6, 107.8), ("recibo_saldo", 14, 169), ("recibo_pie", 6.8, 182.5),
    ):
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        # Lo que avanza cada letra en el juego, que redondea a sextos de píxel: con tantos textos seguidos, medir a ojo los descolocaría.
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (fuentes / "fredoka.ttf").write_bytes((RAIZ / "herramientas/letras/fredoka.ttf").read_bytes())
    # Cuánto ocupa cada letra, para poder centrar: el servidor no sabe medir.
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), 1000)
    anchos = {c: round(f.getlength(c)) for c in LETRAS}
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_ivy.json").write_text(json.dumps(trozos | {"anchos": anchos, "medidas": medidas}) + "\n")
    casillas()


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_ivy.py ver.png
    import sys
    if len(sys.argv) > 1:
        im = fondo()
        im.alpha_composite(principal(), ((4 - X0) * E, (34 - Y0) * E))
        im.alpha_composite(barra("Recoger el regalo de hoy", ORO, ORO2, TINTA), ((26 - X0) * E, (54 - Y0) * E))
        im.alpha_composite(progreso(6), ((29 - X0) * E, (107 - Y0) * E))
        for i, n in enumerate(("hecho", "hecho", "hoy", "luego", "luego", "luego", "gordo")):
            im.alpha_composite(Image.open(RES / f"textures/item/dia_{n}.png"), ((26 + i * 18 - X0) * E, (36 - Y0) * E))
        otro = fondo()
        otro.alpha_composite(recibo(), ((4 - X0) * E, (34 - Y0) * E))
        for i in range(3):
            otro.alpha_composite(premio(i, 3), ((88 + (2 * i - 2) * 18 - 18 - X0) * E, (62 - Y0) * E))
        todo = Image.new("RGBA", (im.width * 2, im.height), (70, 90, 110, 255))
        todo.alpha_composite(im)
        todo.alpha_composite(otro, (im.width, 0))
        todo.save(sys.argv[1])
