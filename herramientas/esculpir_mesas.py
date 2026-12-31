#!/usr/bin/env python3
"""Las mesas del Casino: Veintiuna, la ruleta y la taquilla de la carrera de cerdos, con los dorsales (ver MesasCasino.java).

  python3 esculpir_mesas.py [cual…]

Lo que lleva volumen son esculturas; el tapete, el plato y el tablero van pintados en láminas finas.
Todo mira hacia z negativa: ahí están los jugadores y, al otro lado, el crupier. El orden del plato y los colores se leen de MesaRuleta.java, y los cerdos, de CarreraCerdos.java.
"""
import json
import math
import re
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import esculpir_tragaperras as estilos
from escultor import Escultura, giro
from esculpir_suerte import APAGADA, ENCENDIDA, HONDO, ORO, con_bombillas, guardar, lamina, texto
from modelador import RES

RAIZ = Path(__file__).resolve().parent.parent
JUEGO = RAIZ / "mod/src/main/java/gg/calvos/craft/juego"
EJE = (0, 24, 0)
NOGAL = estilos.bloque(estilos.tablas(5, (112, 62, 36)), brillo=0.25)
NOGAL2 = estilos.bloque(estilos.tablas(9, (74, 40, 26), True), brillo=0.2)
CUERO, GRANATE = dict(c=(104, 26, 34), brillo=0.35), dict(c=(128, 24, 38), brillo=0.5, fino=22)
FIELTRO = (18, 88, 60)
PALETA = dict(nogal=NOGAL, nogal2=NOGAL2, oro=ORO, cuero=CUERO, granate=GRANATE, fieltro=dict(c=FIELTRO), hondo=HONDO)
LETRA, CREMA, FILO = (240, 206, 120), (240, 226, 190), (92, 40, 6)


def leer(clase, nombre):
    return re.search(rf"\b{nombre} = (?:List\.of\(|Set\.of\(|\{{)(.+?)(?:\)|\}});", (JUEGO / f"{clase}.java").read_text(), re.S)[1]


def mirar(e, alrededor=False):
    """Quita lo que nunca se ve: por debajo y, si solo se mira de frente, por detrás."""
    grados = range(0, 360, 30) if alrededor else (-85, -60, -30, 0, 30, 60, 85)
    e.aligerar([(r * math.sin(a), h, -r * math.cos(a)) for r in (34, 90, 200) for h in (14, 32, 80) for a in np.radians(grados)])


def caja(e):
    return lambda x0, y0, z0, x1, y1, z1, canto=0.4: e.bloque(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), canto)


def tapete(w, h):
    grano = 1 + (np.random.default_rng(2).random((h, w, 1)) - 0.5) * 0.1
    return Image.fromarray((np.array(FIELTRO) * grano).astype("uint8")).convert("RGBA")


def encima(y, x0, z0, x1, z1, textura, eje=EJE):
    """Un dibujo tumbado, visto desde arriba."""
    p = lambda v, i: round(v - eje[i] + 8, 3)
    return {"from": [p(x0, 0), p(y, 1), p(z0, 2)], "to": [p(x1, 0), p(y, 1), p(z1, 2)], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": f"#{textura}"}}}


# --- Veintiuna ------------------------------------------------------------------------------------------------------------

#: Los cinco sitios: grados desde el centro de la mesa. Los mismos que en MesasCasino.java.
SITIOS, RADIO, APLASTA = (-56, -28, 0, 28, 56), 15.2, 1.22


def mesa_veintiuna():
    """Media luna. A escala 1,5."""
    e = Escultura(((-24, 0, -20), (24, 14, 8)), 0.25)
    x, y, z = (e.p[..., k] for k in range(3))
    lejos = np.hypot(x, (z - 3) * APLASTA)
    luna = lambda r: np.maximum(lejos - r, z - 4)
    e.pon(np.maximum(luna(22.4), np.abs(y - 9.4) - 1), "nogal")
    e.pon(np.maximum(np.maximum(lejos - 22.8, 20.4 - lejos), np.maximum(z - 4.4, np.abs(y - 10.2) - 1)), "cuero")
    e.pon(np.maximum(luna(20.6), np.abs(y - 10.1) - 0.4), "fieltro")
    e.pon(np.maximum(luna(22.6), np.abs(y - 8.3) - 0.4), "oro")
    e.pon(np.maximum(luna(17.6), np.abs(y - 7.4) - 0.9), "nogal2")
    for u in (-9, 9):
        e.pon(e.disco((u, 4.6, -3), 2.6, 4.6, 0.3), "nogal2")
        for h in (0.8, 6.4):
            e.pon(e.disco((u, h, -3), 4.6 if h < 1 else 3.2, 0.8 if h < 1 else 0.4, 0.3), "oro")
    # El cajetín de las cartas y la bandeja de las fichas, junto al crupier.
    b = caja(e)
    e.pon(b(8.4, 10, 0.4, 12, 12.6, 3.8, 0.5), "nogal2")
    e.pon(b(8.4, 10, -0.2, 12, 10.9, 0.6, 0.2), "oro")
    e.pon(b(-6, 10, 1.2, 6, 11.4, 3.6, 0.3), "nogal2")
    for k in range(7):
        e.pon(e.disco((-4.8 + 1.6 * k, 11.5, 2.4), 0.72, 0.9, 0.1), ("rojo", "azul", "verde", "negro")[k % 4])
    e.tallar({**PALETA, "rojo": dict(c=(206, 48, 46), brillo=0.5), "azul": dict(c=(52, 104, 206), brillo=0.5), "verde": dict(c=(46, 156, 84), brillo=0.5), "negro": dict(c=(44, 44, 54), brillo=0.5)})
    mirar(e, True)
    elementos, im = e.elementos(EJE)
    n = 24
    w, h = 41 * n + 8, 24 * n
    X, Z = lambda u: (u + 20.5) * w / 41, lambda v: (v + 17) * n
    q = Image.new("RGBA", (w, h))
    for a in SITIOS:
        t = math.radians(a)
        u, v = RADIO * math.sin(t), 3 - RADIO * math.cos(t) / APLASTA
        c = Image.new("RGBA", (6 * n, 7 * n))
        ImageDraw.Draw(c).rounded_rectangle((12, 10, 6 * n - 12, 7 * n - 10), 14, outline=LETRA, width=5)
        c = c.rotate(a, expand=True, resample=Image.Resampling.BICUBIC)
        q.alpha_composite(c, (round(X(u) - c.width / 2), round(Z(v) - c.height / 2)))
    # Los rótulos se leen desde el lado de los jugadores.
    letras = Image.new("RGBA", (w, h))
    d = ImageDraw.Draw(letras)
    texto(d, (w / 2, h - Z(-1.5)), "VEINTIUNA", 58, LETRA)
    texto(d, (w / 2, h - Z(-3.55)), "Veintiuna con dos cartas paga 6 a 5", 23, CREMA)
    q.alpha_composite(letras.rotate(180))
    dibujo, fondo = np.asarray(q).astype(float), np.asarray(tapete(w, h)).astype(float)
    alfa = dibujo[..., 3:] / 255
    sale = fondo * (1 - alfa) + dibujo * alfa
    v, u = np.mgrid[0:h, 0:w]
    sale[..., 3] = np.where((np.hypot(u * 41 / w - 20.5, (v / n - 20) * APLASTA) < 20.4) & (v / n < 21), 255, 0)
    elementos.append(encima(10.72, -20.5, -17, 20.5, 7, "f"))
    guardar("suerte/mesa_veintiuna", elementos, {"t": im, "f": Image.fromarray(sale.astype("uint8"))})


# --- La ruleta ----------------------------------------------------------------------------------------------------------------

def color(n):
    rojos = {int(v) for v in leer("MesaRuleta", "ROJOS").split(",")}
    return (22, 128, 70) if n == 0 else (176, 28, 36) if n in rojos else (30, 28, 34)


#: El centro del plato en la mesa y la altura de los números. Los mismos que en MesasCasino.java.
PLATO, ALTO_PLATO = 14.6, 8.62


def mesa_ruleta():
    """El plato, a un lado, y el tapete, al otro. A escala 2,1. El plato gira aparte."""
    e = Escultura(((-24, 0, -9), (24, 12, 9)), 0.25)
    b = caja(e)
    e.pon(b(-23, 5.6, -8, 23, 7.4, 8, 0.9), "nogal")
    e.pon(b(-23, 6.6, -8, 23, 7.8, 8, 0.8), "cuero")
    e.quita(b(-21.6, 7.2, -6.6, 21.6, 9, 6.6, 0.5))
    e.tinta(b(-21.7, 6, -6.7, 21.7, 7.4, 6.7, 0), "fieltro")
    e.pon(np.maximum(b(-23.2, 5.2, -8.2, 23.2, 5.8, 8.2, 0.2), -b(-21, 0, -6.4, 21, 9, 6.4, 0)), "oro")
    for u in (-18, 0, 18):
        e.pon(b(u - 1.6, 0, -5, u + 1.6, 6, 5), "nogal2")
        e.pon(b(u - 2.2, 0, -5.8, u + 2.2, 1, 5.8), "oro")
    e.pon(e.disco((PLATO, 7.6, 0), 6.75, 1.2), "nogal")
    e.pon(e.disco((PLATO, 9.1, 0), 6.95, 0.35, 0.2), "oro")
    e.quita(e.disco((PLATO, 9.4, 0), 6, 1.1))
    e.tinta(e.disco((PLATO, 8, 0), 6, 0.9), "hondo")
    e.tallar(PALETA)
    mirar(e, True)
    elementos, im = e.elementos(EJE)
    # Doce columnas por tres filas, el cero y las apuestas sencillas.
    k, borde = 64, 4
    w, h = 14 * k, 5 * k
    t = tapete(w, h)
    d = ImageDraw.Draw(t)

    def casilla(x, y, ancho, alto, letras, tam, fondo=None, tinta=(255, 255, 255)):
        d.rectangle((x + 1, y + 1, x + ancho - 2, y + alto - 2), fill=fondo, outline=CREMA, width=borde)
        texto(d, (x + ancho / 2, y + alto / 2), letras, tam, tinta)

    casilla(0, 0, k, 3 * k, "0", 44, color(0))
    for n in range(1, 37):
        q, r = divmod(n - 1, 3)
        casilla(k + q * k, (2 - r) * k, k, k, str(n), 36, color(n))
    for i in range(3):
        casilla(k + i * 4 * k, 3 * k, 4 * k, k, f"{i + 1}.ª docena", 34, None, CREMA)
    for i, (s, c) in enumerate((("PAR", None), ("ROJO", color(1)), ("NEGRO", color(2)), ("IMPAR", None))):
        casilla(k + i * 3 * k, 4 * k, 3 * k, k, s, 32, c, CREMA)
    elementos.append(encima(7.56, -21, -5.05, 7, 4.95, "f"))
    guardar("suerte/mesa_ruleta", elementos, {"t": im, "f": t.rotate(180)})


def plato():
    """Los treinta y siete números y la cruz del centro. El primero del orden queda hacia z negativa y los demás siguen las agujas del reloj."""
    e = Escultura(((-7, 0, -7), (7, 5, 7)), 0.25)
    e.pon(e.disco((0, 0.4, 0), 5.9, 0.35, 0.1), "nogal")
    e.pon(e.disco((0, 1, 0), 1.5, 0.6, 0.3), "oro")
    e.pon(e.hueso((0, 1, 0), (0, 3.2, 0), 0.55, 0.35), "oro")
    for a in range(4):
        q = (2.1 * math.cos(a * math.pi / 2), 2.1, 2.1 * math.sin(a * math.pi / 2))
        e.pon(e.hueso((0, 2.1, 0), q, 0.3), "oro")
        e.pon(e.bola(q, 0.45), "oro")
    e.tallar(PALETA)
    mirar(e, True)
    eje = (0, 1, 0)
    elementos, im = e.elementos(eje)
    orden = [int(v) for v in leer("MesaRuleta", "ORDEN").split(",")]
    n = 1024
    w = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(w)
    paso = 360 / len(orden)
    for i, v in enumerate(orden):
        a = -90 + (i - 0.5) * paso
        d.pieslice((0, 0, n - 1, n - 1), a, a + paso, fill=color(v))
    for i in range(len(orden)):
        t = math.radians((i + 0.5) * paso)
        d.line((n / 2, n / 2, n / 2 + n / 2 * math.sin(t), n / 2 - n / 2 * math.cos(t)), fill=(236, 184, 82), width=6)
    # Entre los números y el centro, los huecos donde cae la bola.
    d.ellipse((104, 104, n - 105, n - 105), outline=(236, 184, 82), width=7)
    for i, v in enumerate(orden):
        c = Image.new("RGBA", (n, n))
        texto(ImageDraw.Draw(c), (n / 2, 54), str(v), 62, (255, 255, 255))
        w.alpha_composite(c.rotate(-i * paso, Image.Resampling.BICUBIC))
    d.ellipse((212, 212, n - 213, n - 213), fill=(88, 46, 28), outline=(236, 184, 82), width=10)
    d.ellipse((330, 330, n - 331, n - 331), fill=(124, 70, 40), outline=(236, 184, 82), width=8)
    m = Image.new("L", (n, n))
    ImageDraw.Draw(m).ellipse((0, 0, n - 1, n - 1), fill=255)
    w.putalpha(m)
    w = w.resize((640, 640), Image.Resampling.LANCZOS)  # las imágenes de todas las esculturas comparten la memoria de la gráfica
    elementos.append(encima(1, -5.8, -5.8, 5.8, 5.8, "w", eje))
    guardar("suerte/plato", elementos, {"t": im, "w": w})
    # La bola va a su distancia del centro: al girar la pieza, da vueltas sin cortar por dentro.
    e = Escultura(((-1, 0, -1), (1, 2, 1)), 0.125)
    e.pon(e.bola((0, 1, 0), 0.52), "bola")
    e.tallar(dict(bola=dict(c=(255, 252, 244), brillo=0.7)))
    e.aligerar([(r * math.sin(a), h, r * math.cos(a)) for r in (30, 80) for h in (20, 70) for a in np.radians(range(0, 360, 30))])
    elementos, im = e.elementos((0, 1, 5.6))
    guardar("suerte/bola", elementos, {"t": im})


# --- La carrera ------------------------------------------------------------------------------------------------------------------

#: El color de cada calle: el de su cajón de salida en herramientas/ciudad/casino.py.
CALLES = ((214, 52, 52), (56, 104, 224), (244, 198, 48), (112, 196, 60), (240, 130, 40), (150, 74, 206))


def cerdos():
    return re.findall(r'"([^"]+)"', leer("CarreraCerdos", "CERDOS"))


def oscuro(c, cuanto=0.55):
    return tuple(round(v * cuanto) for v in c)


def pano(i, w, h):
    """El paño de un cerdo: su color, un ribete y el número."""
    im = Image.new("RGBA", (w, h), CALLES[i])
    d = ImageDraw.Draw(im)
    g = max(2, round(min(w, h) * 0.05))
    d.rectangle((0, 0, w - 1, h - 1), outline=oscuro(CALLES[i]), width=g)
    d.rectangle((g, g, w - 1 - g, h - 1 - g), outline=CREMA, width=g)
    r = min(w, h) * 0.36
    d.ellipse((w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r), fill=(255, 252, 244), outline=oscuro(CALLES[i]), width=g)
    texto(d, (w / 2, h / 2), str(i + 1), r * 1.7, (34, 28, 34), grosor=800)
    return im


def dorsales():
    """Van en el hueco de la silla: el cerdo es el de Minecraft y quien no tiene los gráficos lo ve sin paño."""
    k = 8
    for i in range(6):
        im = Image.new("RGBA", (64 * k, 64 * k))
        # El cuerpo del cerdo está en 28, 8 y mide 10 por 16 por 8; tumbado, su frente es la barriga y su espalda, el lomo.
        lado = pano(i, 10 * k, 8 * k)
        for x, vuelta in ((28, 90), (46, -90)):
            im.paste(lado.rotate(vuelta, expand=True), (x * k, 19 * k))
        lomo = Image.new("RGBA", (10 * k, 10 * k), CALLES[i])
        d = ImageDraw.Draw(lomo)
        d.rectangle((0, 0, 10 * k - 1, 5), fill=oscuro(CALLES[i]))
        d.rectangle((0, 10 * k - 6, 10 * k - 1, 10 * k - 1), fill=oscuro(CALLES[i]))
        texto(d, (5 * k, 5 * k), str(i + 1), 7 * k, (255, 252, 244), 4, oscuro(CALLES[i]), grosor=800)
        im.paste(lomo, (54 * k, 19 * k))
        f = RES / f"textures/entity/equipment/pig_saddle/dorsal_{i + 1}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        im.save(f, optimize=True)
        f = RES / f"equipment/dorsal_{i + 1}.json"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps({"layers": {"pig_saddle": [{"texture": f"calvoscraft:dorsal_{i + 1}"}]}}) + "\n")


#: El tablero de la taquilla, en puntos del modelo: ancho, alto y altura de la base. Siete líneas: el título y los seis cerdos.
TABLERO = (42, 26.25, 18.6)
FILA = 60


def tablero():
    w, h = round(TABLERO[0] * 16), 7 * FILA
    im = Image.new("RGBA", (w, h), (26, 46, 40))
    d = ImageDraw.Draw(im)
    for i in range(6):
        y = (i + 1) * FILA
        d.rectangle((0, y, w, y + FILA), fill=(30, 54, 46) if i % 2 else (24, 43, 38))
        im.paste(pano(i, 76, 52), (16, y + 4))
        texto(d, (108, y + FILA / 2 + 1), cerdos()[i], 43, (255, 246, 222), ancla="lm")
    d.rectangle((0, 0, w, FILA - 1), fill=(110, 22, 34))
    d.line((0, FILA - 2, w, FILA - 2), fill=LETRA, width=4)
    return im.resize((w, 416), Image.Resampling.LANCZOS)


def taquilla():
    """El mostrador de la carrera y, detrás, el tablero con lo que paga cada cerdo. A escala 1,3. Por detrás no pasa de 7,2: ahí está la pared."""
    e = Escultura(((-24, 0, -8), (24, 52, 14)), 0.5)
    b = caja(e)
    e.pon(b(-23, 0, -6, 23, 11.4, 3, 0.5), "nogal")
    e.pon(b(-23.6, 11.2, -7, 23.6, 12.6, 3.6, 0.5), "nogal2")
    e.pon(np.maximum(b(-23.4, 10.6, -6.6, 23.4, 11.3, 3.4, 0.2), -99.0), "oro")
    e.pon(b(-23.4, 0, -6.4, 23.4, 1.4, 3.4, 0.2), "oro")
    for u in (-15.4, 0, 15.4):
        e.pon(b(u - 6.6, 2.6, -6.6, u + 6.6, 9.8, -5.6, 0.2), "granate")
    for u in (-23, -7.7, 7.7, 23):
        e.pon(b(u - 0.6, 1.2, -6.9, u + 0.6, 10.8, -5.8, 0.2), "oro")
    # El marco del tablero, con una hilera de bombillas arriba.
    an, al, base = TABLERO
    e.pon(b(-an / 2 - 1.4, base - 1.4, 6.2, an / 2 + 1.4, base + al + 1.4, 7.2, 0.2), "nogal2")
    e.pon(np.maximum(b(-an / 2 - 1.8, base - 1.8, 4, an / 2 + 1.8, base + al + 1.8, 6.6, 0.5), -b(-an / 2, base, 0, an / 2, base + al, 6, 0)), "oro")
    for s in (-1, 1):
        e.pon(b(s * 18 - 1, 0, 5.4, s * 18 + 1, base, 7, 0.2), "nogal2")
    for k, u in enumerate(np.linspace(-an / 2 - 0.6, an / 2 + 0.6, 17)):
        e.pon(e.bola((u, base + al + 0.9, 3.8), 0.75), "par" if k % 2 else "impar")
    e.tallar({**PALETA, "par": ENCENDIDA, "impar": APAGADA})
    mirar(e)
    elementos, ims = con_bombillas(e, PALETA, EJE)
    elementos.append(lamina(5.85, -an / 2, base, an / 2, base + al, "r", EJE))
    guardar("suerte/taquilla", elementos, {"t": ims, "r": tablero()})


PIEZAS = [mesa_veintiuna, mesa_ruleta, plato, dorsales, taquilla]

if __name__ == "__main__":
    pedidas = [f for f in PIEZAS if len(sys.argv) < 2 or f.__name__ in sys.argv[1:]]
    with ProcessPoolExecutor(4) as t:
        for q in [t.submit(f) for f in pedidas]:
            q.result()
