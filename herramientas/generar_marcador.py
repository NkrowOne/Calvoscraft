#!/usr/bin/env python3
"""Los corazones, la comida, la armadura, las burbujas y el marco del minimapa de la pantalla del juego (cliente/Marcador).

Cada dibujo son nueve cuadros de lado, como los de Minecraft, pero con relieve, esquinas suaves y contorno azul marino.
Todos van en una sola lámina para que se dibujen de una vez, textures/gui/hud/piezas_N.png, con N la escala de la interfaz del juego.
También escribe las letras de las pantallas de Minecraft y de los mods (cliente/Piel), font/piel.

    python3 herramientas/generar_marcador.py
"""
import json
import os

from PIL import Image, ImageChops, ImageDraw, ImageFilter

AQUI = os.path.dirname(os.path.abspath(__file__))
DONDE = os.path.join(AQUI, "..", "mod/src/main/resources/assets/calvoscraft/textures/gui/hud")
# Lo que mide cada cuadro en la lámina, y a qué tamaño se dibuja antes de reducirlo.
LADO, FINO = 8, 4
CASILLA = 9 * LADO
COLUMNAS = 8
CONTORNO = (11, 22, 52)

CORAZON = (
    ".........",
    "..XX.XX..",
    ".XXXXXXX.",
    ".XXXXXXX.",
    ".XXXXXXX.",
    "..XXXXX..",
    "...XXX...",
    "....X....",
    ".........",
)
# m, la carne; h, el hueso.
MUSLO = (
    ".........",
    "..mmm....",
    ".mmmmm...",
    ".mmmmmm..",
    ".mmmmmm..",
    "..mmmmm..",
    "...mmmh..",
    "......hh.",
    ".........",
)
PETO = (
    ".........",
    ".XX...XX.",
    ".XXX.XXX.",
    ".XXXXXXX.",
    "..XXXXX..",
    "..XXXXX..",
    "..XXXXX..",
    "..XXXXX..",
    ".........",
)


def mascara(mapa, letras="X"):
    """La silueta de esas letras, con las esquinas suaves."""
    n = CASILLA * FINO
    c = LADO * FINO
    i = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(i)
    for y, fila in enumerate(mapa):
        for x, q in enumerate(fila):
            if q in letras:
                d.rectangle((x * c, y * c, (x + 1) * c - 1, (y + 1) * c - 1), fill=255)
    i = i.filter(ImageFilter.GaussianBlur(c * 0.27))
    return i.point(lambda v: max(0, min(255, round((v - 118) * 10))))


def circulo(radio, cx=4.5, cy=4.5):
    n = CASILLA * FINO
    c = LADO * FINO
    i = Image.new("L", (n, n), 0)
    ImageDraw.Draw(i).ellipse(((cx - radio) * c, (cy - radio) * c, (cx + radio) * c, (cy + radio) * c), fill=255)
    return i


def mitad(m, izquierda=True):
    n = m.width
    r = Image.new("L", m.size, 0)
    caja = (0, 0, n // 2, n) if izquierda else (n // 2, 0, n, n)
    r.paste(m.crop(caja), caja)
    return r


def crecer(m, cuanto):
    """La silueta, más gorda por todos los lados."""
    b = m.filter(ImageFilter.GaussianBlur(cuanto * 0.62))
    return b.point(lambda v: max(0, min(255, round((v - 26) * 9))))


def degradado(arriba, abajo, desde=1, hasta=8):
    n = CASILLA * FINO
    c = LADO * FINO
    i = Image.new("RGB", (1, n))
    for y in range(n):
        k = max(0, min(1, (y / c - desde) / (hasta - desde)))
        i.putpixel((0, y), tuple(round(a + (b - a) * k) for a, b in zip(arriba, abajo)))
    return i.resize((n, n))


def mover(m, x, y):
    r = Image.new("L", m.size, 0)
    r.paste(m, (round(x), round(y)))
    return r


def claro(c, k):
    return tuple(round(a + (255 - a) * k) for a in c)


def oscuro(c, k, hacia=CONTORNO):
    return tuple(round(a + (b - a) * k) for a, b in zip(c, hacia))


def pintar(base, m, color, k=1.0):
    capa = Image.new("RGBA", base.size, color + (0,))
    capa.putalpha(m.point(lambda v: round(v * k)))
    base.alpha_composite(capa)


def relieve(base, m, arriba, abajo, fuerza=1.0):
    """Una pieza con volumen: degradado, luz en el canto de arriba y sombra en el de abajo."""
    g = degradado(arriba, abajo).convert("RGBA")
    g.putalpha(m)
    base.alpha_composite(g)
    c = LADO * FINO
    luz = ImageChops.subtract(m, mover(m, c * 0.16, c * 0.26))
    sombra = ImageChops.subtract(m, mover(m, -c * 0.16, -c * 0.30))
    pintar(base, luz, claro(arriba, 0.62), 0.75 * fuerza)
    pintar(base, sombra, oscuro(abajo, 0.45), 0.70 * fuerza)


def lienzo():
    n = CASILLA * FINO
    return Image.new("RGBA", (n, n), (0, 0, 0, 0))


def contorno(base, m, color=CONTORNO, k=1.0, grosor=0.62):
    pintar(base, crecer(m, LADO * FINO * grosor), color, k)


def brillo(base, m, x, y, w, h, k=0.85):
    """El reflejo de arriba a la izquierda."""
    n = CASILLA * FINO
    c = LADO * FINO
    i = Image.new("L", (n, n), 0)
    ImageDraw.Draw(i).rounded_rectangle((x * c, y * c, (x + w) * c, (y + h) * c), radius=c * 0.32, fill=255)
    pintar(base, ImageChops.multiply(i, m), (255, 255, 255), k)


def vacio(mapa, letras, borde=CONTORNO, k=0.95):
    """El hueco que queda cuando falta uno."""
    i = lienzo()
    m = mascara(mapa, letras)
    contorno(i, m, borde, k)
    g = degradado((24, 38, 76), (40, 60, 108)).convert("RGBA")
    g.putalpha(m)
    i.alpha_composite(g)
    return i


def corazon(arriba, abajo, media=False, izquierda=True):
    i = lienzo()
    m = mascara(CORAZON)
    parte = mitad(m, izquierda) if media else m
    if not media:
        contorno(i, m)
    relieve(i, parte, arriba, abajo)
    brillo(i, parte, 2.1, 2.05, 1.25, 1.05)
    return i


def muslo(arriba, abajo, hueso, media=False):
    i = lienzo()
    carne, palo = mascara(MUSLO, "m"), mascara(MUSLO, "h")
    todo = mascara(MUSLO, "mh")
    if media:
        carne, palo = mitad(carne, False), mitad(palo, False)
    else:
        contorno(i, todo)
    relieve(i, palo, hueso, oscuro(hueso, 0.25, (120, 100, 80)))
    relieve(i, carne, arriba, abajo)
    brillo(i, carne, 2.0, 2.0, 1.3, 1.0, 0.55)
    return i


def peto(media):
    i = lienzo()
    m = mascara(PETO)
    contorno(i, m)
    g = degradado((36, 54, 98), (48, 70, 122)).convert("RGBA")
    g.putalpha(m)
    i.alpha_composite(g)
    parte = mitad(m) if media else m
    relieve(i, parte, (236, 242, 252), (150, 168, 200))
    return i


def burbuja():
    i = lienzo()
    contorno(i, circulo(3.1), grosor=0.5)
    relieve(i, circulo(3.1), (150, 214, 255), (58, 134, 226))
    pintar(i, circulo(2.1), (96, 176, 246), 0.65)
    brillo(i, circulo(3.1), 2.7, 2.5, 1.5, 1.1, 0.9)
    return i


def estallido():
    import math
    i = lienzo()
    d = ImageDraw.Draw(i)
    c = LADO * FINO
    for k in range(8):
        a = math.radians(45 * k + 10)
        x, y = 4.5 * c + math.cos(a) * 3.3 * c, 4.5 * c + math.sin(a) * 3.3 * c
        r = c * (0.55 if k % 2 else 0.4)
        d.ellipse((x - r - 6, y - r - 6, x + r + 6, y + r + 6), fill=CONTORNO + (200,))
        d.ellipse((x - r, y - r, x + r, y + r), fill=(124, 198, 255, 255))
    return i


def sin_aire():
    i = lienzo()
    contorno(i, circulo(1.7), k=0.85, grosor=0.5)
    pintar(i, circulo(1.7), (40, 60, 108), 1)
    return i


def anillo(mapa, letras, color):
    """El borde de una silueta: con él se marca la saturación."""
    i = lienzo()
    m = mascara(mapa, letras)
    fuera = crecer(m, LADO * FINO * 0.62)
    pintar(i, ImageChops.subtract(fuera, m), color)
    return i


def silueta(mapa, letras, media=None):
    i = lienzo()
    m = mascara(mapa, letras)
    pintar(i, m if media is None else mitad(m, media), (255, 255, 255))
    return i


ROJO = ((255, 96, 96), (206, 30, 52))
VENENO = ((196, 214, 74), (112, 140, 30))
MARCHITO = ((92, 84, 108), (40, 34, 54))
DORADO = ((255, 222, 110), (236, 158, 34))
HELADO = ((190, 240, 255), (84, 176, 232))
MONTURA = ((255, 172, 110), (206, 96, 44))
CARNE = ((226, 140, 78), (160, 76, 38))
PODRIDA = ((158, 176, 74), (92, 112, 40))
HUESO = (250, 242, 224)

LAMINA = [
    # Corazones: enteros y medios.
    ("corazon_vacio", lambda: vacio(CORAZON, "X")),
    ("corazon_parpadeo", lambda: vacio(CORAZON, "X", (255, 255, 255))),
    ("corazon", lambda: corazon(*ROJO)),
    ("corazon_medio", lambda: corazon(*ROJO, media=True)),
    ("veneno", lambda: corazon(*VENENO)),
    ("veneno_medio", lambda: corazon(*VENENO, media=True)),
    ("marchito", lambda: corazon(*MARCHITO)),
    ("marchito_medio", lambda: corazon(*MARCHITO, media=True)),
    ("dorado", lambda: corazon(*DORADO)),
    ("dorado_medio", lambda: corazon(*DORADO, media=True)),
    ("helado", lambda: corazon(*HELADO)),
    ("helado_medio", lambda: corazon(*HELADO, media=True)),
    ("montura", lambda: corazon(*MONTURA)),
    ("montura_medio", lambda: corazon(*MONTURA, media=True, izquierda=False)),
    ("corazon_blanco", lambda: silueta(CORAZON, "X")),
    ("corazon_blanco_medio", lambda: silueta(CORAZON, "X", True)),
    # Comida.
    ("comida_vacia", lambda: vacio(MUSLO, "mh")),
    ("comida", lambda: muslo(*CARNE, HUESO)),
    ("comida_media", lambda: muslo(*CARNE, HUESO, media=True)),
    ("hambre_vacia", lambda: vacio(MUSLO, "mh", (40, 66, 20))),
    ("hambre", lambda: muslo(*PODRIDA, (222, 222, 176))),
    ("hambre_media", lambda: muslo(*PODRIDA, (222, 222, 176), media=True)),
    ("saturacion", lambda: anillo(MUSLO, "mh", (255, 204, 77))),
    None,
    # Armadura y aire.
    ("armadura_vacia", lambda: vacio(PETO, "X")),
    ("armadura_media", lambda: peto(True)),
    ("armadura", lambda: peto(False)),
    ("aire", burbuja),
    ("aire_estalla", estallido),
    ("aire_vacio", sin_aire),
]


#: Una lámina para cada escala de la interfaz del juego: así cada punto del dibujo cae en un punto de la pantalla y no se emborrona.
ESCALAS = (2, 3, 4, 5, 6, 8)


def reducir(i, lado):
    """Con el color multiplicado por su opacidad: si no, el borde se ensucia."""
    r = i.convert("RGBa").resize((lado, lado), Image.LANCZOS).convert("RGBA")
    return r.filter(ImageFilter.UnsharpMask(0.6, 55, 0)) if lado < 30 else r


#: El marco del minimapa: la misma lámina de Xaero (256 puntos), al cuádruple de tamaño y con las esquinas redondeadas.
#: De fuera adentro, lo que ocupa cada banda, en sus puntos, y su color.
MARCO = ((1.0, (91, 130, 196)), (2.1, (27, 47, 96)), (0.9, (9, 18, 44)))
FINURA, RADIO = 4, 10


def marco_del_mapa():
    g = FINURA * 4
    hoja = Image.new("RGBA", (256 * FINURA, 256 * FINURA), (0, 0, 0, 0))

    def pegar(pieza, u, v):
        hoja.paste(pieza, (round(u * FINURA), round(v * FINURA)))

    # Un cuadrado entero de 32 puntos, del que salen las cuatro esquinas y los lados.
    lado = 32
    todo = Image.new("RGBA", (lado * g, lado * g), (0, 0, 0, 0))
    d = ImageDraw.Draw(todo)
    mete = 0
    for ancho, color in MARCO:
        d.rounded_rectangle((mete * g, mete * g, (lado - mete) * g - 1, (lado - mete) * g - 1), radius=(RADIO - mete) * g, fill=color + (255,))
        mete += ancho
    d.rounded_rectangle((mete * g, mete * g, (lado - mete) * g - 1, (lado - mete) * g - 1), radius=(RADIO - mete) * g, fill=(0, 0, 0, 0))
    todo = todo.convert("RGBa").resize((lado * FINURA, lado * FINURA), Image.LANCZOS).convert("RGBA")

    def trozo(x, y, w, h):
        return todo.crop((x * FINURA, y * FINURA, (x + w) * FINURA, (y + h) * FINURA))

    for n, (x, y) in enumerate(((0, 0), (16, 0), (0, 16), (16, 16))):
        pegar(trozo(x, y, 16, 16), 192, 97 + 16 * n)
    arriba, abajo = trozo(15, 0, 1, 16), trozo(15, 16, 1, 16)
    izquierda, derecha = trozo(0, 15, 16, 1), trozo(16, 15, 16, 1)
    pegar(arriba.resize((226 * FINURA, 16 * FINURA), Image.NEAREST), 0, 0)
    pegar(abajo.resize((226 * FINURA, 16 * FINURA), Image.NEAREST), 0, 16)
    for u in (0, 32):
        pegar(izquierda.resize((16 * FINURA, 113 * FINURA), Image.NEAREST), u, 97)
        pegar(derecha.resize((16 * FINURA, 113 * FINURA), Image.NEAREST), u + 16, 97)
    # El del minimapa redondo.
    pegar(trozo(15, 0, 1, 4).resize((256 * FINURA, 4 * FINURA), Image.NEAREST), 0, 210)
    donde = os.path.join(DONDE, "marco_mapa.png")
    hoja.save(donde, optimize=True)
    with open(donde + ".mcmeta", "w") as f:
        json.dump({"texture": {"blur": True, "clamp": True}}, f)
    print("marco_mapa.png", hoja.size, os.path.getsize(donde) // 1024, "KB")


def letras():
    """La letra de Piel: la nuestra, a la medida de la de Minecraft, una por tamaño de la interfaz. Los signos que no tiene los pone la suya."""
    def ttf(archivo, cuerpo, n):
        return {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": cuerpo, "oversample": n, "shift": [0, 0]}

    donde = os.path.join(DONDE, "..", "..", "..", "font", "piel")
    os.makedirs(donde, exist_ok=True)
    for n in range(2, 9):
        for clase, suyas in (("gruesa", [ttf("fredoka", 8, n), ttf("fredoka_fina", 8, n)]), ("fina", [ttf("fredoka_fina", 7.5, n)])):
            with open(os.path.join(donde, f"{clase}_{n}.json"), "w") as f:
                json.dump({"providers": suyas + [{"type": "reference", "id": "minecraft:default"}]}, f)


def main():
    letras()
    filas = -(-len(LAMINA) // COLUMNAS)
    os.makedirs(DONDE, exist_ok=True)
    dibujos = [q and q[1]() for q in LAMINA]
    for e in ESCALAS:
        lado = 9 * e
        hoja = Image.new("RGBA", (COLUMNAS * lado, filas * lado), (0, 0, 0, 0))
        for n, d in enumerate(dibujos):
            if d:
                hoja.paste(reducir(d, lado), (n % COLUMNAS * lado, n // COLUMNAS * lado))
        donde = os.path.join(DONDE, f"piezas_{e}.png")
        hoja.save(donde, optimize=True)
        with open(donde + ".mcmeta", "w") as f:
            json.dump({"texture": {"blur": True, "clamp": True}}, f)
        print(os.path.basename(donde), hoja.size, os.path.getsize(donde) // 1024, "KB")
    marco_del_mapa()
    for n, q in enumerate(LAMINA):
        if q:
            print(f"{n:3d} {q[0]}")


if __name__ == "__main__":
    main()
