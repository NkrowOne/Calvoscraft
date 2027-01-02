#!/usr/bin/env python3
"""Los dibujos del chat: iconos de los avisos, caras de los vecinos y etiquetas de los títulos.

Una línea del chat mide 9 píxeles del juego y su alto no se puede cambiar desde el servidor: para que las líneas respiren, todo mide 8 y deja uno libre.
Se dibuja a 4×, el tamaño exacto con el que se ve en una pantalla de 1080 líneas.
Las letras propias van en la fuente del juego; juego/Chat.java las pide por su nombre (calvoscraft.icono.*, calvoscraft.cara.*, calvoscraft.titulo.*).
"""
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LETRA = RES / "calvoscraft/font/fredoka.ttf"
# Se dibuja sobre una cuadrícula de 9 puntos de alto, con P píxeles por punto, y se reduce a los 32 píxeles de alto del archivo.
ALTO, P = 9, 32
# Las primeras letras propias libres: las anteriores son del logo (generar_recursos.py).
ICONOS, CARAS, TITULOS = 0xE020, 0xE040, 0xE060
BANDA, SENALES, HUECOS = 0xE080, 0xE090, 0xE0F0
# Donde empieza el texto de cada línea, tras la cara o el icono: así todo queda en columna.
COLUMNA = 12
# Lo que mide la banda de los avisos destacados y dónde empieza a deshacerse, en píxeles del juego; y lo más transparente que se dibuja.
ANCHO_BANDA, ANCHO_FIRME, MINIMO = 250, 190, .11

ORO, NOCHE, MENTA = (255, 205, 74), (22, 28, 48), (143, 224, 176)
# El de la lista de jugadores (cliente/ListaJugadores.java).
AZUL = (63, 116, 189)
# nombre: (fondo, color del dibujo)
AVISOS = {
    "aviso": (ORO, NOCHE), "hecho": ((82, 214, 138), NOCHE),
    "entra": ((44, 58, 88), (124, 235, 160)), "sale": ((44, 58, 88), (170, 180, 204)), "muerte": ((44, 58, 88), (236, 240, 250)),
    "privado": ((160, 122, 255), (255, 255, 255)), "discord": ((88, 101, 242), (255, 255, 255)),
    "info": ((52, 132, 246), (255, 255, 255)),
}
# Los avisos destacados llevan el dibujo de un objeto de Minecraft, que ya está en el juego de cada jugador.
# Con lo que avanza cada uno, en píxeles del juego.
OBJETOS = {"error": ("barrier", 9), "evento": ("bell", 8), "obra": ("iron_pickaxe", 9), "reinicio": ("clock_00", 9), "lugar": ("compass_16", 9), "novedades": ("firework_rocket", 8), "consejo": ("writable_book", 9)}
VECINOS = ["ivy", "paco", "maruja", "anselmo", "chema", "lucia", "tono", "remedios", "iker", "berto", "nuria", "fermin", "gus", "pura", "candela", "casilda", "amparo", "vito", "lola", "fausto", "roque", "manoli"]
# Detrás de los vecinos: Ivy con el casco de las actualizaciones (juego/Reinicio.java).
CON_CASCO = "obras"
# Los de juego/Caprichos.java, con el mismo color.
TITULO = {
    "billar": ("Bola de billar", 0x8FD3FF), "frente": ("Frente infinita", 0xFFB27A), "champu": ("Sin champú", 0x8CF0C0),
    "bolsillo": ("Bolsillo roto", 0xFFD66E), "brillo": ("Brillo propio", 0xFFF3B0), "leyenda": ("Leyenda calva", 0xE0A6FF), "pelon": ("Pelón", 0xFFC93C),
    "lobo": ("Lobo de mar", 0xFF8A80), "maquina": ("Máquina", 0xFF8AC4), "currante": ("Currante", 0x9BE36B),
    "domadragones": ("Domadragones", 0x62E0AE), "guardian": ("Guardián", 0x7FD6FF), "buenapersona": ("Buena persona", 0xFFC2D6),
    "casa": ("De la casa", 0xFFA873), "unaycarne": ("Uña y carne", 0xFF9C9C),
    "inocente": ("Yo no he sido", 0xC9D9FF), "avion": ("Modo avión", 0x7CC8FF), "inquieto": ("Culo inquieto", 0x6FE3CE), "creeper": ("Carne de creeper", 0x86E07A),
    "santo": ("Mano de santo", 0xFFD9B0), "pico": ("Pico de oro", 0xFFE88A), "peligro": ("Peligro público", 0xFF7F62), "serie": ("Fuera de serie", 0xFF9BE0),
    "pez": ("Pez gordo", 0x8CF0FF), "viva": ("Leyenda viva", 0xFFD35C),
}
# Los más caros pasan de un color a otro: el segundo, por el primero, como en Matiz.java.
HASTA = {0xFFE88A: 0xFFA02E, 0xFF9BE0: 0xA97BFF, 0x8CF0FF: 0x4C97FF, 0xFFD35C: 0xFF62A6}


def lienzo(ancho):
    g = Image.new("L", (round(ancho * P), ALTO * P))
    return g, ImageDraw.Draw(g)


def reducir(g):
    return g.resize((round(g.width / ALTO), P), Image.Resampling.LANCZOS)


def tenir(mascara, color):
    im = Image.new("RGBA", mascara.size, tuple(color) + (0,))
    im.putalpha(mascara)
    return im


def simbolo(nombre):
    """El dibujo del icono, en puntos del juego sobre una cuadrícula de 9 × 9."""
    g, d = lienzo(ALTO)
    p = lambda *xy: [round(v * P) for v in xy]
    pares = lambda xs: [tuple(p(x, y)) for x, y in xs]
    trazo = lambda xs, w=1.15: (d.line(pares(xs), 255, round(w * P), joint="curve"), [d.ellipse(p(x - w / 2, y - w / 2, x + w / 2, y + w / 2), 255) for x, y in xs])
    if nombre == "aviso":
        d.polygon(pares([(2.1, 6.4), (1.9, 3), (3.4, 4.3), (4.5, 2.2), (5.6, 4.3), (7.1, 3), (6.9, 6.4)]), 255)
        d.rounded_rectangle(p(2.1, 5.9, 6.9, 6.9), round(.3 * P), 255)
    elif nombre == "hecho":
        trazo([(2.6, 4.7), (4, 6.1), (6.5, 3.1)])
    elif nombre in ("entra", "sale"):
        trazo([(2.5, 4.5), (6.3, 4.5)], 1.05)
        trazo([(4.8, 2.9), (6.4, 4.5), (4.8, 6.1)], 1.05)
        if nombre == "sale":
            g = g.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    elif nombre == "muerte":
        d.ellipse(p(2.2, 1.8, 6.8, 6), 255)
        d.rounded_rectangle(p(3.2, 4.8, 5.8, 7.1), round(.4 * P), 255)
        for x in (3.55, 5.45):
            d.ellipse(p(x - .65, 3.4, x + .65, 4.8), 0)
        d.rectangle(p(4.35, 6.1, 4.65, 7.1), 0)
    elif nombre == "privado":
        d.rounded_rectangle(p(1.9, 2.7, 7.1, 6.5), round(.6 * P), 255)
        d.line(pares([(2.1, 3.1), (4.5, 5), (6.9, 3.1)]), 0, round(.6 * P), joint="curve")
    elif nombre == "info":
        d.ellipse(p(3.8, 1.75, 5.2, 3.15), 255)
        d.rounded_rectangle(p(3.95, 3.75, 5.05, 7.1), round(.5 * P), 255)
    elif nombre == "discord":
        logo = Image.open(RES / "calvoscraft/textures/font/discord.png").convert("RGBA").getchannel("A")
        logo = logo.crop(logo.getbbox())
        ancho = round(5.8 * P)
        logo = logo.resize((ancho, round(logo.height * ancho / logo.width)), Image.Resampling.LANCZOS)
        g.paste(logo, ((g.width - ancho) // 2, (g.height - logo.height) // 2))
    return reducir(g)


def icono(nombre):
    fondo, color = AVISOS[nombre]
    g, d = lienzo(ALTO)
    # La (i) de información, en un círculo, como en todas partes.
    d.rounded_rectangle([round(v * P) for v in (.25, .25, 8.75, 8.75)], round((4.25 if nombre == "info" else 2.4) * P), 255)
    im = tenir(reducir(g), fondo)
    im.alpha_composite(tenir(simbolo(nombre), color))
    return im


def cara(nombre):
    ruta = RAIZ / "herramientas/ivy_skin.png" if nombre in ("ivy", CON_CASCO) else RES / f"calvoscraft/textures/entity/vecino_{nombre}.png"
    piel = Image.open(ruta).convert("RGBA")
    im = piel.crop((8, 8, 16, 16))
    im.alpha_composite(piel.crop((40, 8, 48, 16)))
    if nombre == CON_CASCO:
        casco = {"c": (255, 200, 40), "l": (255, 232, 130), "o": (206, 144, 20)}
        for y, fila in enumerate((".clllc..", "cccllccc", "oooooooo")):
            for x, c in enumerate(fila):
                im.putpixel((x, y), (*casco[c], 255) if c in casco else (0, 0, 0, 0))
    return im


def etiqueta(texto, color):
    """Una pastilla oscura teñida del color del título, con la letra de ese color, como en la lista de jugadores: acompaña al nombre sin competir con él."""
    tono = ((color >> 16) & 255, (color >> 8) & 255, color & 255)
    letra = ImageFont.truetype(str(LETRA), round(6.7 * P))
    ancho = -(-letra.getlength(texto) // P) + 6
    g, d = lienzo(ancho)
    d.rounded_rectangle((0, round(.5 * P), g.width - 1, g.height - 1 - round(.1 * P)), round(4 * P), 235)
    im = tenir(reducir(g), tuple(round(n + (t - n) * .27) for t, n in zip(tono, NOCHE)))
    g, d = lienzo(ancho)
    d.text((g.width / 2, round(6.6 * P)), texto, 255, letra, anchor="ms")
    letras = reducir(g)
    if color not in HASTA:
        im.alpha_composite(tenir(letras, tono))
        return im
    otro = HASTA[color]
    otro = ((otro >> 16) & 255, (otro >> 8) & 255, otro & 255)
    a, b = 3 / ancho, 1 - 3 / ancho  # Donde empiezan y acaban las letras.
    tinte = Image.new("RGB", letras.size)
    for x in range(tinte.width):
        va = min(1, max(0, (x / tinte.width - a) / (b - a)))
        tinte.paste(tuple(round(m + (n - m) * va) for m, n in zip(tono, otro)), (x, 0, x + 1, tinte.height))
    tinte = tinte.convert("RGBA")
    tinte.putalpha(letras)
    im.alpha_composite(tinte)
    return im


def botones(fuentes):
    """
    Los botones del chat: una letra propia en la que cada una lleva detrás su trozo de botón, y los corchetes son los extremos. Así sirve para cualquier texto.
    Como los de los menús (generar_recursos.py), con los mismos colores, en los 9 píxeles de alto de una línea.
    El juego redondea lo que avanza cada letra: juego/Chat.java pone detrás una que no se ve y lo corrige, según los grupos de boton.txt.
    """
    k, alto, s = 4, 9, 4
    letra = ImageFont.truetype(str(LETRA), 7 * k * s)
    lados = 32 * k

    def forma(margen):
        g = Image.new("L", (lados * s, alto * k * s))
        m = round(margen * k * s)
        ImageDraw.Draw(g).rounded_rectangle((m, m, g.width - 1 - m, g.height - 1 - m), round((2.75 - margen) * k * s), 255)
        return g.resize((lados, alto * k), Image.Resampling.LANCZOS)

    fondo = tenir(forma(0), (63, 150, 232))
    relleno = Image.new("RGBA", fondo.size)
    for y in range(fondo.height):
        relleno.paste(tuple(round(a + (b - a) * y / (fondo.height - 1)) for a, b in zip((38, 88, 156), (20, 52, 104))) + (255,), (0, y, fondo.width, y + 1))
    fondo.paste(relleno, (0, 0), forma(.5))
    centro, extremo = fondo.crop((lados // 2, 0, lados // 2 + 1, alto * k)), 4 * k
    piezas = {"[": fondo.crop((0, 0, extremo, alto * k)), "]": fondo.crop((lados - extremo, 0, lados, alto * k))}
    for c in "\u00a0" + "".join(chr(n) for n in range(33, 127) if chr(n) not in "[]") + "áéíóúüñÁÉÍÓÚÜÑ¿¡«»…·ºª":
        izquierda, _, derecha, _ = letra.getbbox(c, anchor="ls")
        avance = letra.getlength(c)
        # Lo que se sale de su sitio (la cola de la «j») se quedaría cortado.
        antes, despues = max(0, -izquierda), max(0, derecha - avance)
        ancho = max(2, round((antes + avance + despues) / s))
        g = Image.new("L", (ancho * s, alto * k * s))
        ImageDraw.Draw(g).text((antes + (g.width - antes - avance - despues) / 2, 6.95 * k * s), c, 255, letra, anchor="ls")
        pieza = centro.resize((ancho, alto * k))
        pieza.alpha_composite(tenir(g.resize(pieza.size, Image.Resampling.LANCZOS), (255, 255, 255)))
        piezas[c] = pieza
    porfila, w = 16, max(x.width for x in piezas.values())
    letras = list(piezas)
    filas = [letras[i:i + porfila] for i in range(0, len(letras), porfila)]
    hoja = Image.new("RGBA", (w * porfila, 40 * len(filas)))
    for y, fila in enumerate(filas):
        for x, c in enumerate(fila):
            hoja.paste(piezas[c], (w * x, 40 * y + 2))  # Medio píxel más abajo, para que quede centrado con el texto.
    hoja.quantize(128, Image.Quantize.FASTOCTREE).save(RES / "calvoscraft/textures/font/chat/botones.png", optimize=True)
    sobra = {r: (r / 4) - (1 if r >= 2 else 0) - 1 for r in range(4)}
    grupos = ["".join(c for c in letras if piezas[c].width % 4 == r) for r in range(4)]
    (RES.parent / "calvoscraft/boton.txt").write_text("\n".join(grupos) + "\n")
    (fuentes / "boton.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "calvoscraft:font/chat/botones.png", "ascent": 8, "height": 10, "chars": ["".join(f).ljust(porfila, "\0") for f in filas]},
        {"type": "space", "advances": {chr(HUECOS + r): v for r, v in sobra.items()}},
    ]}, indent=1) + "\n")


def marco(color):
    """El fondo de los iconos de la lista que dicen desde dónde juega cada uno: azul noche, con el borde de su color."""
    g, d = lienzo(ALTO)
    caja = lambda m, r: [round(v * P) for v in (.25 + m, .25 + m, 8.75 - m, 8.75 - m)] + [round(r * P)]
    *xy, r = caja(0, 2.4)
    d.rounded_rectangle(xy, r, 255)
    im = tenir(reducir(g), color)
    g, d = lienzo(ALTO)
    *xy, r = caja(.62, 1.8)
    d.rounded_rectangle(xy, r, 255)
    im.alpha_composite(tenir(reducir(g), NOCHE))
    return im


def launcher():
    """El icono de CalvosCraft Launcher, simplificado para 8 píxeles: la corona del logotipo."""
    im = marco(ORO)
    im.alpha_composite(tenir(simbolo("aviso"), ORO))
    return im


def bedrock():
    """El de quien juega en Minecraft Bedrock: un bloque de piedra base, dibujado por nosotros. No es la marca de Minecraft."""
    im = marco(MENTA)
    x, y, a, b, h = 4.5, 4.5, 2.85, 1.5, 2.8  # El vértice de delante, lo que se abre y lo que baja cada cara.
    y -= h / 2
    cara = lambda o, u, v: lambda s, t: (o[0] + u[0] * s + v[0] * t, o[1] + u[1] * s + v[1] * t)
    arriba = cara((x, y - b), (a, b), (-a, b))
    izquierda, derecha = cara((x - a, y), (a, b), (0, h)), cara((x, y + b), (a, -b), (0, h))
    # Cada cara y sus manchas, en cuartos del lado: columna, fila, ancho y alto.
    for punto, color, mancha, sitios in ((arriba, (226, 232, 242), (168, 178, 196), [(0, 1, 2, 1), (2, 2, 1, 2)]), (izquierda, (146, 156, 176), (88, 97, 118), [(0, 0, 1, 2), (2, 2, 2, 1)]), (derecha, (98, 108, 130), (56, 64, 86), [(1, 0, 2, 1), (0, 3, 2, 1), (3, 2, 1, 1)])):
        for tono, cajas in ((color, [(0, 0, 4, 4)]), (mancha, sitios)):
            g, d = lienzo(ALTO)
            for c, f, w, k in cajas:
                d.polygon([tuple(v * P for v in punto(s / 4, t / 4)) for s, t in ((c, f), (c + w, f), (c + w, f + k), (c, f + k))], 255)
            im.alpha_composite(tenir(reducir(g), tono))
    return im


def escudo(lado=ALTO):
    """El distintivo de los administradores: un escudo rojo con el borde de plata, para que no se confunda con el del launcher. @param lado cuántos puntos se dibujan por cada píxel del juego"""
    def capa(margen, color, desde=0):
        a, b, arriba, abajo, medio = .25 + margen, 7.25 - margen, .25 + margen, 8.75 - margen * 1.25, 3.75
        curva = lambda x, y, z: [tuple((1 - t) ** 2 * x[i] + 2 * (1 - t) * t * y[i] + t * t * z[i] for i in (0, 1)) for t in (n / 24 for n in range(25))]
        puntos = [(medio, arriba), (b, arriba + .9), *curva((b, 4.2), (b, 7), (medio, abajo)), *curva((medio, abajo), (a, 7), (a, 4.2)), (a, arriba + .9)]
        g, d = lienzo(ALTO)
        d.polygon([(x * P, y * P) for x, y in puntos], 255)
        d.rectangle((0, 0, desde * P, ALTO * P), 0)
        return tenir(g.resize((lado, lado), Image.Resampling.LANCZOS), color)
    im = capa(0, (226, 232, 245))
    im.alpha_composite(capa(.95, (214, 58, 66)))
    im.alpha_composite(capa(.95, (166, 36, 48), 3.75))
    return im


def letrero(dibujo, arriba, abajo, tono):
    """El icono del launcher o el de Bedrock y su nombre en dos líneas, para la lista de jugadores de quien no tiene el modpack. Mide 9 píxeles del juego, como su fila."""
    k, alto = 4, 9
    letra = ImageFont.truetype(str(LETRA), round(4.6 * k * 4))
    im = Image.new("RGBA", (round((10 + max(map(letra.getlength, (arriba, abajo))) / k / 4) * k) + 1, alto * k))
    im.alpha_composite(dibujo, (0, 2))
    for texto, base, color in ((arriba, 4.1, (214, 224, 245)), (abajo, 8.3, tono)):
        g = Image.new("L", (im.width * 4, im.height * 4))
        ImageDraw.Draw(g).text((10 * k * 4, base * k * 4), texto, 255, letra, anchor="ls")
        im.alpha_composite(tenir(g.resize(im.size, Image.Resampling.LANCZOS), color))
    return im


def banda():
    """
    El fondo de un aviso destacado, en blanco: el color se lo da el servidor. Empieza fuerte y se desvanece antes de llegar al final de la línea.
    El juego no dibuja en las letras lo que se transparenta más de un 90 %: la segunda mitad se deshace en puntos, a 4×, para que no acabe en un corte.
    """
    fuerza = lambda x: .8 * (1 - x / ANCHO_BANDA) ** 1.15
    firme = Image.new("RGBA", (ANCHO_FIRME, 9))
    for x in range(ANCHO_FIRME):
        firme.paste((255, 255, 255, round(255 * fuerza(x))), (x, 0, x + 1, 9))
    trama = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
    resto = Image.new("RGBA", ((ANCHO_BANDA - ANCHO_FIRME) * 4, 36))
    for x in range(resto.width):
        f = fuerza(ANCHO_FIRME + (x + .5) / 4)
        for y in range(36):
            if f / MINIMO > (trama[y % 4][x % 4] + .5) / 16 or x == resto.width - 1 and y == 0:
                resto.putpixel((x, y), (255, 255, 255, round(255 * max(f, MINIMO))))
    return firme, resto


def interfaz():
    """El chat del modpack (cliente/ChatPropio.java y CajaDelChat.java): los bordes del fondo, que se desvanecen, en blanco porque el color se lo da el juego, y la caja donde se escribe."""
    carpeta = RES / "calvoscraft/textures/gui/sprites/chat"
    carpeta.mkdir(parents=True, exist_ok=True)
    suave = lambda i, n: (lambda v: v * v * (3 - 2 * v))((n - i - .5) / n)
    for nombre, w, h, fuerza in (("fondo", 128, 1, lambda x, y: suave(x, 128)), ("arriba", 1, 64, lambda x, y: 1 - suave(y, 64)), ("esquina", 128, 64, lambda x, y: suave(x, 128) * (1 - suave(y, 64)))):
        im = Image.new("RGBA", (w, h))
        im.putdata([(255, 255, 255, round(255 * fuerza(x, y))) for y in range(h) for x in range(w)])
        im.save(carpeta / f"{nombre}.png", optimize=True)

    lado, radio, borde, k = 16, 5, .5, 4
    mascara = lambda quita: (lambda g: (ImageDraw.Draw(g).rounded_rectangle((quita * P, quita * P, lado * P - 1 - quita * P, lado * P - 1 - quita * P), (radio - quita) * P, 255), g.resize((lado * k, lado * k), Image.Resampling.LANCZOS))[1])(Image.new("L", (lado * P, lado * P)))
    im = tenir(mascara(0), AZUL)
    im.paste((19, 29, 56, 242), (0, 0), mascara(borde))
    im.save(carpeta / "escribir.png", optimize=True)
    (carpeta / "escribir.png.mcmeta").write_text(json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": lado, "height": lado, "border": radio}}}) + "\n")


def main():
    fuente = RES / "calvoscraft/textures/font/chat"
    fuente.mkdir(parents=True, exist_ok=True)
    proveedores, textos, huecos = [], {}, {}

    def hueco(cuanto):
        """Una letra que no se ve y solo avanza."""
        return huecos.setdefault(cuanto, chr(HUECOS + len(huecos)))

    def hoja(archivo, dibujos, desde, alto, sube, clase):
        w, h = dibujos[0][1].size
        im = Image.new("RGBA", (w * len(dibujos), h))
        for i, (nombre, dibujo) in enumerate(dibujos):
            im.paste(dibujo, (i * w, 0))
            textos[f"calvoscraft.{clase}.{nombre}"] = chr(desde + i) + (" " if clase == "titulo" else hueco(COLUMNA - 9))
        im.save(fuente / f"{archivo}.png", optimize=True)
        proveedores.append({"type": "bitmap", "file": f"calvoscraft:font/chat/{archivo}.png", "ascent": sube, "height": alto, "chars": ["".join(chr(desde + i) for i in range(len(dibujos)))]})

    hoja("iconos", [(n, icono(n)) for n in AVISOS], ICONOS, 8, 7, "icono")
    hoja("caras", [(n, cara(n)) for n in (*VECINOS, CON_CASCO)], CARAS, 8, 7, "cara")
    for i, (clave, (texto, color)) in enumerate(TITULO.items()):
        hoja(f"titulo_{clave}", [(clave, etiqueta(texto, color))], TITULOS + i, 8, 7, "titulo")

    for i, (n, (objeto, avance)) in enumerate(OBJETOS.items()):
        proveedores.append({"type": "bitmap", "file": f"minecraft:item/{objeto}.png", "ascent": 7, "height": 8, "chars": [chr(SENALES + i)]})
        textos[f"calvoscraft.icono.{n}"] = chr(SENALES + i) + hueco(COLUMNA - avance)
    firme, resto = banda()
    hoja("banda", [("banda", firme)], BANDA, 9, 8, "chat")
    hoja("banda_fin", [("banda", resto)], BANDA + 1, 9, 8, "chat")
    hoja("launcher", [("launcher", launcher())], BANDA + 2, 8, 7, "chat")
    textos["calvoscraft.chat.launcher"] = chr(BANDA + 2) + hueco(2)
    hoja("letrero", [("letrero", letrero(launcher(), "Launcher", "CalvosCraft", ORO))], BANDA + 3, 9, 8, "chat")
    hoja("letrero_bedrock", [("letrero_bedrock", letrero(bedrock(), "Minecraft", "Bedrock", MENTA))], BANDA + 5, 9, 8, "chat")
    hoja("escudo", [("admin", escudo(P))], BANDA + 4, 8, 7, "chat")
    textos["calvoscraft.chat.admin"] = chr(BANDA + 4) + hueco(2)
    # Los mismos distintivos, para la lista de jugadores del modpack (cliente/ListaJugadores.java).
    for nombre, dibujo in (("launcher", launcher()), ("bedrock", bedrock()), ("escudo", escudo(64))):
        lista = RES / f"calvoscraft/textures/gui/lista/{nombre}.png"
        dibujo.save(lista, optimize=True)
        lista.with_name(f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    # La banda empieza en el borde del chat, cuatro píxeles antes que el texto, y se vuelve al principio para escribir encima. Cada dibujo avanza uno de más.
    textos["calvoscraft.chat.banda"] = hueco(-4) + chr(BANDA) + hueco(-1) + chr(BANDA + 1) + hueco(3 - ANCHO_BANDA)
    textos |= {
        "calvoscraft.cara": "%s" + hueco(COLUMNA - 8),
        # Quien llega por primera vez, con su propia cara.
        "calvoscraft.icono.nuevo": "%s" + hueco(COLUMNA - 8),
        # Quien no tiene los gráficos ve el texto de reserva que manda el servidor (juego/Chat.java y config.conf de Solstice).
        "calvoscraft.chat.habla": "%1$s%3$s %2$s %4$s",
        "calvoscraft.chat.privado": "%1$s%2$s → %3$s  %4$s",
    }
    proveedores.append({"type": "space", "advances": {letra: cuanto for cuanto, letra in huecos.items()}})
    interfaz()

    # Se añaden a la fuente y a los textos que escribe generar_recursos.py, sin tocar lo demás.
    ruta = RES / "minecraft/font/default.json"
    todo = json.loads(ruta.read_text())
    todo["providers"] = [x for x in todo["providers"] if "font/chat/" not in x.get("file", "") and not x.get("file", "").startswith("minecraft:item/") and chr(HUECOS) not in x.get("advances", {})] + proveedores
    ruta.write_text(json.dumps(todo, indent=2) + "\n")
    ruta = RES / "calvoscraft/lang/en_us.json"
    todo = {k: v for k, v in json.loads(ruta.read_text()).items() if k.split(".")[1] not in ("icono", "cara", "chat", "boton") and not k.startswith("calvoscraft.titulo.")}
    todo |= textos
    ruta.write_text(json.dumps(todo, indent=2) + "\n")
    # La letra del chat: la de los menús para los nombres y, para los mensajes, la misma más fina (Fredoka 450, sacada de la variable de Google Fonts).
    # Lo que no tienen (dibujos, otros alfabetos) sale con la del juego.
    fuentes = RES / "calvoscraft/font"
    (fuentes / "fredoka_fina.ttf").write_bytes((RAIZ / "herramientas/letras/fredoka_fina.ttf").read_bytes())
    botones(fuentes)
    for nombre, archivo in {"chat": "fredoka_fina", "chat_nombre": "fredoka"}.items():
        letra = {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": 8.5, "oversample": 6, "shift": [0, 0]}
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [letra, {"type": "reference", "id": "minecraft:default"}]}, indent=1) + "\n")


if __name__ == "__main__":
    main()
