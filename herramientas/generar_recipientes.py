#!/usr/bin/env python3
"""Las piezas con las que cliente/Recipiente.java dibuja el inventario, los cofres, las mesas, los hornos, la olla y las recetas: casillas, flechas, llamas e iconos.

  python3 herramientas/generar_recipientes.py

Las casillas salen una vez por cada escala de la interfaz (de 2 a 8), con sus píxeles exactos, y son blancas: el juego las tiñe con el color de cada ventana.
Lo demás se dibuja a ocho píxeles por punto de la interfaz y el juego lo suaviza.
"""
import json

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

from generar_lista import ESCALAS as TAMANOS
from generar_menu_ivy import RES

HOJA = RES / "textures/gui/recipiente"
#: Las escalas de la interfaz que tienen casilla propia, los píxeles por punto de lo demás y cuánto más grande se dibuja antes de reducirlo.
ESCALAS, P, SS = range(2, 9), 8, 6
RADIO = 3.2
#: Los cuadros de la corona en assets/calvoscraft-logo.png: dónde empieza cada columna y cada fila.
CORONA_X = (421, 428, 437, 445, 453, 462, 470, 479, 488, 497, 505, 514, 522, 530, 540, 547)
CORONA_Y = (0, 8, 16, 25, 34, 43, 52, 61, 68, 72)


def guardar(im, nombre, suave=True):
    HOJA.mkdir(parents=True, exist_ok=True)
    im.save(HOJA / f"{nombre}.png", optimize=True)
    if suave:
        (HOJA / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def reducir(im, w, h):
    return im.resize((w, h), Image.Resampling.BOX)


def redondo(lado, x0, y0, x1, y1, r):
    """Una máscara con un cuadrado redondeado, en píxeles de la imagen final."""
    k = 16
    m = Image.new("L", (lado * k, lado * k))
    ImageDraw.Draw(m).rounded_rectangle((x0 * k, y0 * k, x1 * k - 1, y1 * k - 1), r * k, fill=255)
    return reducir(m, lado, lado)


def casilla(s):
    """El fondo, un poco hundido: la sombra del canto arriba y, debajo, la luz. La mitad de abajo es más oscura, para que se lea la cantidad: lo que baja está también en Tinte.java (BAJO). El filo va aparte, para iluminarlo."""
    lado, a = 18 * s, s // 2
    b = lado - (s - a)
    dentro = redondo(lado, a, a, b, b, RADIO * s)
    y = (np.arange(lado) + 0.5 - a) / s
    luz = np.interp(y, [0, 1.1, 2.6, 5, 9, 17], [0.86, 0.965, 1.0, 0.985, 0.875, 0.855])
    im = np.zeros((lado, lado, 4), "uint8")
    im[..., :3] = np.round(luz[:, None, None] * 255)
    im[..., 3] = np.asarray(dentro)
    guardar(Image.fromarray(im, "RGBA"), f"casilla_{s}", False)
    # El hilo es el filo del modo creativo, más fino: lo mismo que Pintor.hilo().
    for nombre, t in (("filo", max(1, round(s * 0.5))), ("hilo", max(1, s // 3))):
        anillo = ImageChops.subtract(dentro, redondo(lado, a + t, a + t, b - t, b - t, RADIO * s - t))
        guardar(Image.merge("RGBA", [Image.new("L", (lado, lado), 255)] * 3 + [anillo]), f"{nombre}_{s}", False)


class Hoja:
    """Un dibujo en puntos de la interfaz, con decimales."""

    def __init__(self, w, h):
        self.w, self.h, self.k = w, h, P * SS
        self.im = Image.new("RGBA", (w * self.k, h * self.k))

    def mascara(self, pintar):
        m = Image.new("L", self.im.size)
        pintar(ImageDraw.Draw(m), self.k)
        return m

    def poner(self, m, color):
        """@param color uno, o dos para un degradado de arriba abajo en lo que ocupa"""
        if isinstance(color[0], tuple):
            caja = m.getbbox()
            t = np.clip((np.arange(self.im.height) - caja[1]) / max(1, caja[3] - caja[1]), 0, 1)[:, None]
            filas = np.array(color[0]) * (1 - t) + np.array(color[1]) * t
            relleno = Image.fromarray(np.repeat(np.round(filas)[:, None].astype("uint8"), self.im.width, 1), "RGB").convert("RGBA")
        else:
            relleno = Image.new("RGBA", self.im.size, (*color[:3], 255))
            if len(color) == 4:
                m = m.point(lambda v: v * color[3] // 255)
        relleno.putalpha(m)
        self.im.alpha_composite(relleno)

    def forma(self, puntos, color, redondez=0.0):
        m = self.mascara(lambda d, k: d.polygon([(x * k, y * k) for x, y in puntos], fill=255))
        if redondez:
            # Cerrar y abrir con un disco redondea las puntas sin cambiar el tamaño.
            r = redondez * self.k
            m = m.filter(ImageFilter.GaussianBlur(r)).point(lambda v: 255 if v > 127 else 0)
        self.poner(m, color)

    def caja(self, x, y, w, h, r, color):
        self.poner(self.mascara(lambda d, k: d.rounded_rectangle((x * k, y * k, (x + w) * k - 1, (y + h) * k - 1), r * k, fill=255)), color)

    def disco(self, x, y, r, color):
        self.poner(self.mascara(lambda d, k: d.ellipse(((x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k), fill=255)), color)

    def quitar(self, pintar):
        self.im.putalpha(ImageChops.subtract(self.im.getchannel("A"), self.mascara(pintar)))

    def lista(self):
        # Sin mezclar con el negro de lo transparente.
        a = np.asarray(self.im).astype(float)
        alfa = a[..., 3:] / 255
        color = Image.fromarray(np.round(a[..., :3] * alfa).astype("uint8"), "RGB")
        w, h = self.w * P, self.h * P
        peq, tapa = np.asarray(reducir(color, w, h)).astype(float), np.asarray(reducir(self.im.getchannel("A"), w, h)).astype(float)
        fuera = np.zeros((h, w, 4), "uint8")
        fuera[..., :3] = np.where(tapa[..., None] > 0, np.clip(peq * 255 / np.maximum(tapa[..., None], 1), 0, 255), 255).round()
        fuera[..., 3] = tapa.round()
        return Image.fromarray(fuera, "RGBA")


BLANCO = (255, 255, 255)


def flecha():
    """La única flecha de todas las ventanas: 24 × 16. Blanca, para que se llene de dorado según avanza."""
    h = Hoja(24, 16)
    h.forma([(1.2, 6), (13.2, 6), (13.2, 2.1), (22.8, 8), (13.2, 13.9), (13.2, 10), (1.2, 10)], BLANCO, 0.5)
    return h.lista()


def flecha_hueco():
    """Su contorno: lo de dentro se llena según avanza."""
    h = Hoja(24, 16)
    h.forma([(1.2, 6), (13.2, 6), (13.2, 2.1), (22.8, 8), (13.2, 13.9), (13.2, 10), (1.2, 10)], BLANCO, 0.5)
    m = h.im.getchannel("A")
    dentro = m.filter(ImageFilter.GaussianBlur(h.k * 0.9)).point(lambda v: 255 if v > 214 else 0).filter(ImageFilter.GaussianBlur(h.k * 0.06))
    h.im.putalpha(ImageChops.subtract(m, dentro))
    return h.lista()


def flecha_abajo():
    h = Hoja(16, 12)
    h.forma([(6.2, 0.6), (9.8, 0.6), (9.8, 5), (13.6, 5), (8, 11.4), (2.4, 5), (6.2, 5)], BLANCO, 0.45)
    return h.lista()


def curva(puntos, pasos=18):
    """Una línea suave que pasa por esos puntos y se cierra."""
    n, l = len(puntos), []
    for i in range(n):
        a, b, c, d = (np.array(puntos[(i + j) % n], float) for j in (-1, 0, 1, 2))
        for t in np.linspace(0, 1, pasos, endpoint=False):
            l.append(tuple(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)))
    return l


LENGUA = [(7.2, 0.4), (8.0, 3.4), (10.6, 5.6), (11.2, 3.9), (12.7, 7.0), (12.9, 9.6), (11.2, 12.6), (7, 13.7), (2.8, 12.6), (1.1, 9.6), (1.5, 6.9), (3.1, 4.6), (3.9, 6.5), (5.9, 4.0)]
LENGUA2 = [(7.1, 5.0), (8.2, 7.4), (9.9, 8.4), (10.4, 10.3), (9.3, 12.4), (7, 13.1), (4.7, 12.4), (3.6, 10.4), (4.4, 8.3), (6.0, 7.4)]
LENGUA3 = [(7, 8.7), (8.2, 10.2), (8.4, 11.6), (7, 12.7), (5.6, 11.6), (5.8, 10.2)]


def llama():
    h = Hoja(14, 14)
    h.forma(curva(LENGUA), ((255, 150, 48), (236, 84, 40)))
    h.forma(curva(LENGUA2), ((255, 206, 84), (255, 160, 50)))
    h.forma(curva(LENGUA3), ((255, 246, 190), (255, 224, 120)))
    return h.lista()


def llama_hueco():
    """La misma, apagada: blanca y solo su contorno, con el centro más tenue."""
    h = Hoja(14, 14)
    h.forma(curva(LENGUA), BLANCO)
    m = h.im.getchannel("A")
    dentro = m.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(h.k * 0.42)).point(lambda v: 255 if v > 210 else 0)
    h.im.putalpha(ImageChops.subtract(m, dentro.point(lambda v: v * 168 // 255)))
    return h.lista()


def libro():
    """El botón de las recetas: un libro abierto."""
    h = Hoja(12, 12)
    for q in (-1, 1):
        h.forma([(6 + 0.35 * q, 3.0), (6 + 2.6 * q, 1.9), (6 + 5.2 * q, 2.2), (6 + 5.2 * q, 9.3), (6 + 2.6 * q, 9.0), (6 + 0.35 * q, 10.1)], BLANCO, 0.25)
    h.quitar(lambda d, k: [d.line(((6 + q * 1.7) * k, (y + 0.25) * k, (6 + q * 3.9) * k, (y - 0.15) * k), fill=150, width=round(0.7 * k)) for q in (-1, 1) for y in (4.7, 6.6)])
    return h.lista()


def coleccion():
    """El botón de «Mi colección»: un sombrero de copa, el que asoma por su cofre."""
    h = Hoja(12, 12)
    h.forma([(2.9, 1.3), (9.1, 1.3), (8.6, 9.2), (3.4, 9.2)], BLANCO, 0.3)
    h.quitar(lambda d, k: d.rectangle((2 * k, 6.1 * k, 10 * k, 7.3 * k), fill=150))
    h.caja(0.7, 8.5, 10.6, 2.2, 1.1, BLANCO)
    return h.lista()


def lupa():
    h = Hoja(12, 12)
    h.disco(5, 5, 3.9, BLANCO)
    h.quitar(lambda d, k: d.ellipse((2.5 * k, 2.5 * k, 7.5 * k, 7.5 * k), fill=255))
    h.forma([(7.3, 8.5), (8.5, 7.3), (11.3, 10.1), (10.1, 11.3)], BLANCO, 0.3)
    return h.lista()


def mas():
    h = Hoja(12, 12)
    h.caja(4.6, 0.8, 2.8, 10.4, 1, BLANCO)
    h.caja(0.8, 4.6, 10.4, 2.8, 1, BLANCO)
    return h.lista()


def equis():
    """Lo que no se puede hacer: va encima de la flecha y en las casillas bloqueadas."""
    h = Hoja(12, 12)
    for q in (-1, 1):
        h.forma([(6 + q * (a + b), 6 + (a - b)) for a, b in ((-4.1, 1.15), (4.1, 1.15), (4.1, -1.15), (-4.1, -1.15))], BLANCO, 0.35)
    return h.lista()


def aviso():
    """Algo impide seguir: un círculo con su exclamación."""
    h = Hoja(12, 12)
    h.disco(6, 6, 5.4, BLANCO)
    h.quitar(lambda d, k: [d.rounded_rectangle((5.1 * k, 2.6 * k, 6.9 * k, 6.9 * k), 0.8 * k, fill=255), d.ellipse((5.0 * k, 7.6 * k, 7.0 * k, 9.6 * k), fill=255)])
    return h.lista()


def contorno(h, grosor=0.85):
    """Deja solo el borde de lo dibujado, como las siluetas de Minecraft."""
    m = h.im.getchannel("A")
    n = round(grosor * h.k)
    dentro = ImageChops.offset(m, n, 0)
    for dx, dy in ((-n, 0), (0, n), (0, -n), (n * 7 // 10, n * 7 // 10), (-n * 7 // 10, n * 7 // 10), (n * 7 // 10, -n * 7 // 10), (-n * 7 // 10, -n * 7 // 10)):
        dentro = ImageChops.darker(dentro, ImageChops.offset(m, dx, dy))
    h.im.putalpha(ImageChops.subtract(m, dentro))


def tablones():
    """La silueta de lo que va en la casilla de los tablones cortados."""
    h = Hoja(16, 16)
    for y in (1.7, 6.2, 10.7):
        h.caja(1.6, y, 12.8, 3.6, 0.8, BLANCO)
    contorno(h)
    for y, x in ((1.7, 9.4), (6.2, 5.2), (10.7, 10.4)):
        h.caja(x, y + 0.4, 0.85, 2.8, 0, BLANCO)
    return h.lista()


def clavos():
    h = Hoja(16, 16)
    for x, y in ((5.1, 2.4), (10.9, 4.2)):
        h.forma([(x - 2.3, y), (x + 2.3, y), (x + 2.3, y + 1.9), (x + 0.95, y + 1.9), (x + 0.95, y + 7.0), (x, y + 9.4), (x - 0.95, y + 7.0), (x - 0.95, y + 1.9), (x - 2.3, y + 1.9)], BLANCO, 0.2)
    return h.lista()


def adorno():
    """Un lingote: el adorno suele ser de metal."""
    h = Hoja(16, 16)
    h.forma([(4.6, 4.9), (11.4, 4.9), (14.1, 11.1), (1.9, 11.1)], BLANCO, 0.35)
    contorno(h)
    h.caja(5.6, 7.0, 4.8, 0.85, 0.3, BLANCO)
    return h.lista()


def mochila():
    """La silueta de lo que va en la casilla de la mochila."""
    h = Hoja(16, 16)
    h.caja(5.6, 0.9, 4.8, 4.2, 1.9, BLANCO)
    h.quitar(lambda d, k: d.rounded_rectangle((6.9 * k, 2.2 * k, 9.1 * k, 5 * k), 0.8 * k, fill=255))
    h.caja(0.9, 8.2, 2.4, 5, 1, BLANCO)
    h.caja(12.7, 8.2, 2.4, 5, 1, BLANCO)
    h.caja(2.7, 3.3, 10.6, 12, 2.9, BLANCO)
    h.quitar(lambda d, k: [d.rounded_rectangle((2.7 * k, 7.5 * k, 13.3 * k, 8.3 * k), 0, fill=255), d.rounded_rectangle((4.9 * k, 10 * k, 11.1 * k, 13.7 * k), 1.1 * k, fill=255)])
    h.caja(5.7, 10.8, 4.6, 2.1, 0.6, BLANCO)
    h.caja(7.1, 6.5, 1.8, 2.9, 0.7, BLANCO)
    return h.lista()


def titulo():
    """La silueta de lo que va en la casilla del título: una medalla con sus dos cintas."""
    h = Hoja(16, 16)
    for q in (-1, 1):
        h.forma([(8 + q * 0.6, 9.2), (8 + q * 3.7, 8.2), (8 + q * 4.9, 15.1), (8 + q * 2.9, 13.9), (8 + q * 1.3, 15.3)], BLANCO, 0.2)
    h.quitar(lambda d, k: d.ellipse((1.9 * k, -0.1 * k, 14.1 * k, 12.1 * k), fill=255))
    h.poner(h.mascara(lambda d, k: d.polygon([((8 + r * np.sin(a)) * k, (6.1 - r * np.cos(a)) * k) for a, r in ((np.pi * i / 10, 5.4 if i % 2 == 0 else 4.5) for i in range(20))], fill=255)), BLANCO)
    h.quitar(lambda d, k: d.ellipse((4.6 * k, 2.7 * k, 11.4 * k, 9.5 * k), fill=255))
    h.disco(8, 6.1, 2.2, BLANCO)
    return h.lista()


def aura():
    """La silueta de lo que va en la casilla del aura: tres destellos."""
    h = Hoja(16, 16)
    for x, y, r in ((6.7, 8.6, 5.9), (12.6, 3.4, 2.9), (13.1, 12.9, 2.3)):
        h.poner(h.mascara(lambda d, k: d.polygon([((x + l * np.sin(a)) * k, (y - l * np.cos(a)) * k) for a, l in ((np.pi * i / 24, r / (1 + 2.6 * abs(np.sin(np.pi * i / 12)) ** 0.9)) for i in range(48))], fill=255)), BLANCO)
    return h.lista()


def marca():
    """Guardar una receta: una cinta."""
    h = Hoja(12, 12)
    h.forma([(2.6, 0.9), (9.4, 0.9), (9.4, 11.1), (6, 8.2), (2.6, 11.1)], BLANCO, 0.3)
    return h.lista()


def volver():
    """Una flecha hacia la izquierda."""
    h = Hoja(12, 12)
    h.forma([(5.9, 1.5), (5.9, 4.6), (11.2, 4.6), (11.2, 7.4), (5.9, 7.4), (5.9, 10.5), (0.8, 6)], BLANCO, 0.4)
    return h.lista()


def deshacer():
    """Volver a lo de antes: una flecha que da la vuelta."""
    h = Hoja(12, 12)
    x, y, r, g = 6.4, 6.5, 3.9, np.radians(222)
    h.disco(x, y, r + 0.95, BLANCO)
    h.quitar(lambda d, k: d.ellipse(((x - r + 0.95) * k, (y - r + 0.95) * k, (x + r - 0.95) * k, (y + r - 0.95) * k), fill=255))
    h.quitar(lambda d, k: d.polygon([(x * k, y * k)] + [((x + 9 * np.cos(np.radians(a))) * k, (y + 9 * np.sin(np.radians(a))) * k) for a in (176, 200, 222)], fill=255))
    px, py = x + r * np.cos(g), y + r * np.sin(g)
    h.forma([(px + 2.9 * np.sin(g), py - 2.9 * np.cos(g)), (px + 2.7 * np.cos(g), py + 2.7 * np.sin(g)), (px - 2.7 * np.cos(g), py - 2.7 * np.sin(g))], BLANCO, 0.3)
    return h.lista()


def bocadillo():
    """Los mensajes de un jugador: un bocadillo con dos renglones."""
    h = Hoja(12, 12)
    h.caja(0.6, 1.2, 10.8, 7.6, 2.1, BLANCO)
    h.forma([(2.5, 8.2), (6.1, 8.2), (2.7, 11.5)], BLANCO, 0.2)
    h.quitar(lambda d, k: [d.rounded_rectangle((2.9 * k, y * k, hasta * k, (y + 1.05) * k), 0.5 * k, fill=255) for y, hasta in ((3.5, 9.1), (5.6, 7.3))])
    return h.lista()


def callado():
    """Lo mismo, tachado: no se ven."""
    h = Hoja(12, 12)
    h.caja(0.6, 1.2, 10.8, 7.6, 2.1, BLANCO)
    h.forma([(2.5, 8.2), (6.1, 8.2), (2.7, 11.5)], BLANCO, 0.2)
    h.quitar(lambda d, k: d.line((0.6 * k, 0.1 * k, 11.9 * k, 11.4 * k), fill=255, width=round(3.5 * k)))
    h.quitar(lambda d, k: d.polygon([(0, 0), (1.2 * k, 0), (0, 1.2 * k)], fill=255))
    h.poner(h.mascara(lambda d, k: [d.line((1.0 * k, 0.9 * k, 11.1 * k, 11.0 * k), fill=255, width=round(1.45 * k)), *(d.ellipse(((a - 0.72) * k, (a - 0.72 - 0.1) * k, (a + 0.72) * k, (a + 0.72 - 0.1) * k), fill=255) for a in (1.0, 11.1))]), BLANCO)
    return h.lista()


def bandera():
    """Denunciar a alguien."""
    h = Hoja(12, 12)
    h.caja(1.7, 0.7, 1.6, 10.8, 0.75, BLANCO)
    h.forma([(3.9, 1.3), (6.3, 1.0), (8.2, 1.7), (10.9, 1.3), (10.9, 6.6), (8.2, 7.0), (6.3, 6.3), (3.9, 6.6)], BLANCO, 0.25)
    return h.lista()


def cuenco():
    """La silueta de lo que va en la casilla del cuenco."""
    h = Hoja(16, 16)
    h.caja(2, 5.6, 12, 2.2, 0.9, BLANCO)
    h.forma([(2.7, 7.4), (13.3, 7.4), (12.2, 10.6), (9.9, 12.6), (6.1, 12.6), (3.8, 10.6)], BLANCO, 0.5)
    return h.lista()


def vientre(d, k):
    """El cuerpo de la olla, más estrecho abajo."""
    d.polygon([(x * k, y * k) for x, y in curva([(4, 5), (20, 4.6), (36, 5), (36.4, 16), (34.4, 26), (29.5, 31), (20, 32), (10.5, 31), (5.6, 26), (3.6, 16)], 24)], fill=255)


def olla_calor():
    """La luz del fuego en la base de la olla, encima de ella: 40 × 34."""
    h = Hoja(40, 34)
    luz = h.mascara(lambda d, k: d.ellipse((7 * k, 24.5 * k, 33 * k, 40 * k), fill=255)).filter(ImageFilter.GaussianBlur(1.9 * h.k))
    h.poner(ImageChops.multiply(luz, h.mascara(vientre)), (255, 152, 62, 118))
    return h.lista()


def olla():
    """La olla de hierro, de frente: 40 × 34. En la boca se ve lo que se cocina; en el centro del cuerpo hay un hueco para el plato hecho."""
    h = Hoja(40, 34)
    claro, medio, oscuro = (150, 158, 184), (98, 105, 132), (58, 63, 86)
    # Las asas, detrás.
    for q in (-1, 1):
        x = 20 + q * 17.2
        h.poner(h.mascara(lambda d, k: d.rounded_rectangle(((x - 2.6) * k, 8.2 * k, (x + 2.6) * k, 16.6 * k), 2.4 * k, fill=255)), (medio, oscuro))
    h.quitar(lambda d, k: [d.rounded_rectangle(((20 + q * 17.2 - 0.9) * k, 10.0 * k, (20 + q * 17.2 + 0.9) * k, 14.8 * k), 0.9 * k, fill=255) for q in (-1, 1)])
    # El cuerpo, con luz a la izquierda y sombra a la derecha.
    cuerpo = h.mascara(vientre)
    h.poner(cuerpo, ((104, 111, 140), (52, 57, 79)))
    for x, w, c, fuerza in ((9.2, 3.0, (214, 222, 244), 74), (31.5, 5.5, (20, 24, 42), 92)):
        m = h.mascara(lambda d, k: d.rounded_rectangle(((x - w / 2) * k, 7 * k, (x + w / 2) * k, 27 * k), w / 2 * k, fill=255)).filter(ImageFilter.GaussianBlur(1.1 * h.k))
        h.poner(ImageChops.multiply(m, cuerpo), (*c, fuerza))
    # El borde, que sobresale.
    h.caja(2.0, 6.2, 36, 1.6, 0.8, (22, 26, 44, 120))
    h.caja(1.4, 2.0, 37.2, 5.0, 2.3, (claro, (88, 95, 122)))
    h.caja(3.2, 2.9, 33.6, 0.9, 0.45, (236, 241, 255, 150))
    # Los dos pies.
    for x in (10.5, 29.5):
        h.caja(x - 2, 30.4, 4, 3.0, 1.1, (oscuro, (38, 42, 60)))
    return h.lista()


def vapor():
    """Lo que sale de la olla mientras cuece: tres hilos, 24 × 12. Blancos."""
    h = Hoja(24, 12)
    for x, alto in ((5, 8.5), (12, 11), (19, 8.5)):
        puntos = [(x + 1.15 * np.sin(t * np.pi * 2.1), 11.4 - alto * t, 1.25 * np.sin(np.pi * min(1, t * 1.02)) ** 0.6 + 0.12) for t in np.linspace(0, 1, 60)]
        h.poner(h.mascara(lambda d, k: [d.ellipse(((a - r) * k, (b - r) * k, (a + r) * k, (b + r) * k), fill=255) for a, b, r in puntos]), BLANCO)
    return h.lista()


def corona():
    """La del logotipo de CalvosCraft, a un punto por cuadro, como los iconos de Minecraft: 16 × 16. Con una fila más en el cuerpo, para que pese lo mismo que ellos."""
    logo = np.asarray(Image.open(RES.parents[5] / "assets/calvoscraft-logo.png").convert("RGBA"))
    filas = []
    for a, b in zip(CORONA_Y, CORONA_Y[1:]):
        y = (a + b) // 2
        fila = [np.median(logo[max(0, y - 1):y + 2, x - 1:x + 2].reshape(-1, 4), 0) for x in ((c + d) // 2 for c, d in zip(CORONA_X, CORONA_X[1:]))]
        filas.append([(*p[:3], 255) if p[3] > 128 else (0, 0, 0, 0) for p in fila])
    filas.insert(5, filas[5])
    im = np.zeros((16, 16, 4), "uint8")
    im[3:3 + len(filas), :15] = filas
    return Image.fromarray(im, "RGBA")


def main():
    for s in ESCALAS:
        casilla(s)
    for f in (flecha, flecha_hueco, flecha_abajo, llama, llama_hueco, libro, coleccion, lupa, mas, equis, aviso, tablones, clavos, adorno, mochila, titulo, aura, marca, volver, deshacer, bocadillo, callado, bandera, cuenco, olla, olla_calor, vapor):
        guardar(f(), f.__name__)
    guardar(corona(), "corona", False)
    # La letra de los títulos, entre las dos que ya había.
    for e in TAMANOS:
        (RES / f"font/lista/gruesa_21_{round(e * 2)}.json").write_text(json.dumps({"providers": [
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": 21, "oversample": e, "shift": [0, 0]}, {"type": "reference", "id": "minecraft:default"}]}) + "\n")
    print(len(list(HOJA.glob("*.png"))), "piezas")


if __name__ == "__main__":
    main()
