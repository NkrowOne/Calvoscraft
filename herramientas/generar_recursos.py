#!/usr/bin/env python3
"""Genera las texturas de CalvosCraft a partir de assets/calvoscraft-logo.png.

Deja en el mod los glifos del logo, el logo del menú principal, el icono y la skin de Ivy,
y en assets/ el icono de la lista de servidores.
"""
import json
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LOGO = Image.open(RAIZ / "assets/calvoscraft-logo.png").convert("RGBA")


def guardar(img, ruta):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    img.save(ruta, optimize=True)


def a_ancho(ancho):
    return LOGO.resize((ancho, round(LOGO.height * ancho / LOGO.width)), Image.Resampling.LANCZOS)


def glifo(img):
    # Minecraft recorta las columnas vacías al medir el glifo; una esquina casi invisible conserva el centrado.
    for x in (0, img.width - 1):
        if img.getpixel((x, img.height - 1))[3] == 0:
            img.putpixel((x, img.height - 1), (0, 0, 0, 1))
    return img


def fuentes():
    # Un glifo no puede pasar de 256 píxeles: el logo va en dos mitades, unidas con un espacio de -1.
    logo = a_ancho(500).quantize(256).convert("RGBA")
    mitades = [glifo(logo.crop((x, 0, x + 250, logo.height))) for x in (0, 250)]
    for x, m in zip((0, 250), mitades):
        logo.paste(m, (x, 0))
    guardar(logo, RES / "calvoscraft/textures/font/logo.png")
    guardar(glifo(a_ancho(160)), RES / "calvoscraft/textures/font/badge.png")
    fuente = {"providers": [
        {"type": "space", "advances": {"\ue003": -1, "\ue004": -8, "\ue005": -169}},
        {"type": "bitmap", "file": "calvoscraft:font/menu_ivy.png", "ascent": 13, "height": 204, "chars": ["\ue006"]},
        {"type": "bitmap", "file": "calvoscraft:font/logo.png", "ascent": 28, "height": 48, "chars": ["\ue000\ue002"]},
        {"type": "bitmap", "file": "calvoscraft:font/badge.png", "ascent": 9, "height": 11, "chars": ["\ue001"]},
    ]}
    ruta = RES / "minecraft/font/default.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(fuente, indent=2) + "\n")
    # Quien no haya cargado los gráficos verá en su lugar el texto de reserva que manda el servidor.
    ruta = RES / "calvoscraft/lang/en_us.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps({"calvoscraft.logo": "\ue000\ue003\ue002", "calvoscraft.insignia": "\ue001 ", "calvoscraft.menu_ivy": "\ue004\ue006\ue005"}, indent=2) + "\n")


def menu():
    """El menú dibuja 256×44 de una textura 256×64: se usa a 4× para que se vea nítido."""
    lienzo = Image.new("RGBA", (1024, 256))
    logo = a_ancho(800)
    lienzo.alpha_composite(logo, ((1024 - logo.width) // 2, 0))
    guardar(lienzo, RES / "minecraft/textures/gui/title/minecraft.png")
    guardar(lienzo, RES / "minecraft/textures/gui/title/minceraft.png")
    guardar(Image.new("RGBA", (128, 16)), RES / "minecraft/textures/gui/title/edition.png")
    (RES / "minecraft/texts").mkdir(parents=True, exist_ok=True)
    frases = [
        "¡Sin pelo, pero con parcela!", "¡Cazacalvas profesional!", "discord.gg/Calvos", "¡Ivy te está mirando!",
        "¡Aquí el casco no despeina!", "¡Menos champú, más diamantes!", "¡Skill issue!", "¡+1000 de aura!",
        "¡Brilla como tu cabeza!", "¡Fuera de la muralla hay PvP!", "¡La calva es mérito, no herencia!", "calvos.gg",
    ]
    (RES / "minecraft/texts/splashes.txt").write_text("\n".join(frases) + "\n")


def botones():
    """Botones y casillas con los colores de la casa: esquinas redondas, dibujados a 4× para que se vean finos.

    Son estrechos y se estiran: el atlas del juego pierde sin avisar las texturas muy anchas.
    """
    E = 4

    def panel(w, h, arriba, abajo, borde, grosor, radio):
        g = Image.new("L", (w * E * 4, h * E * 4))
        d = ImageDraw.Draw(g)
        d.rounded_rectangle((0, 0, g.width - 1, g.height - 1), radio * E * 4, fill=255)
        fuera = g.resize((w * E, h * E), Image.Resampling.LANCZOS)
        g = Image.new("L", g.size)
        m = round(grosor * E * 4)
        ImageDraw.Draw(g).rounded_rectangle((m, m, g.width - 1 - m, g.height - 1 - m), radio * E * 4 - m, fill=255)
        dentro = g.resize(fuera.size, Image.Resampling.LANCZOS)
        relleno = Image.new("RGBA", fuera.size)
        for y in range(relleno.height):
            t = y / (relleno.height - 1)
            relleno.paste(tuple(round(a + (b - a) * t) for a, b in zip(arriba, abajo)), (0, y, relleno.width, y + 1))
        img = Image.new("RGBA", fuera.size, borde)
        img.paste(relleno, (0, 0), dentro)
        img.putalpha(ImageChops.multiply(img.getchannel("A"), fuera))
        return img

    base = RES / "minecraft/textures/gui/sprites/widget"
    for nombre, *estilo in (
        ("button", (30, 74, 134, 240), (17, 45, 90, 240), (63, 150, 232, 255), 1, 5),
        ("button_highlighted", (62, 146, 228, 250), (34, 100, 180, 250), (190, 244, 255, 255), 1.25, 5),
        ("button_disabled", (24, 34, 54, 215), (18, 26, 44, 215), (52, 68, 98, 255), 1, 5),
        ("text_field", (5, 11, 26, 235), (8, 18, 40, 235), (70, 104, 158, 255), 1, 4),
        ("text_field_highlighted", (6, 14, 32, 245), (10, 24, 52, 245), (108, 234, 255, 255), 1.25, 4),
    ):
        guardar(panel(40, 20, *estilo), base / f"{nombre}.png")
        corte = {"gui": {"scaling": {"type": "nine_slice", "width": 40, "height": 20, "border": 6, "stretch_inner": True}}}
        (base / f"{nombre}.png.mcmeta").write_text(json.dumps(corte) + "\n")
    # Velo que se pone sobre el mundo detrás de cada ventana.
    guardar(Image.new("RGBA", (16, 16), (6, 14, 34, 150)), RES / "minecraft/textures/gui/inworld_menu_background.png")
    raya = Image.new("RGBA", (32, 2), (63, 150, 232, 90))
    for n in ("header", "footer"):
        guardar(raya, RES / f"minecraft/textures/gui/inworld_{n}_separator.png")


LETRAS = {  # letra de cinco filas en binario para los nombres de los botones
    "A": "111 101 111 101 101", "C": "111 100 100 100 111", "D": "110 101 101 101 110", "E": "111 100 110 100 111",
    "G": "111 100 101 101 111", "I": "1 1 1 1 1", "J": "011 001 001 101 111", "L": "100 100 100 100 111",
    "M": "10001 11011 10101 10001 10001", "N": "1001 1101 1011 1001 1001", "O": "111 101 101 101 111", "P": "111 101 111 100 100",
    "R": "111 101 110 101 101", "S": "111 100 111 001 111", "T": "111 010 010 010 010", "U": "101 101 101 101 111",
    "V": "101 101 101 101 010", " ": "00 00 00 00 00",
}


def menu_ivy():
    """Fondo del menú de Ivy. Va como una letra gigante delante del título, así que tapa el cofre de serie."""
    im = Image.new("RGBA", (176, 204))
    d = ImageDraw.Draw(im)
    marino, borde, cian, gris = (11, 24, 50, 255), (63, 150, 232, 255), (108, 234, 255, 255), (40, 62, 104, 255)
    d.rounded_rectangle((0, 0, 175, 203), 5, fill=marino, outline=borde)
    for y in range(1, 16):  # cabecera
        t = y / 16
        d.line((2 if y < 3 else 1, y, 173 if y < 3 else 174, y), fill=(round(31 - 12 * t), round(82 - 34 * t), round(146 - 50 * t), 255))
    d.line((1, 16, 174, 16), fill=borde)

    def hueco(x, y, fondo=(6, 13, 30, 255), linea=gris):
        d.rounded_rectangle((x, y, x + 17, y + 17), 2, fill=fondo, outline=linea)

    def texto(t, cx, y, color):
        dibujos = [LETRAS[letra].split() for letra in t]
        x = cx - sum(len(f[0]) + 1 for f in dibujos) // 2
        for dibujo in dibujos:
            for f, fila in enumerate(dibujo):
                for c, punto in enumerate(fila):
                    if punto == "1":
                        im.putpixel((x + c, y + f), color)
            x += len(dibujo[0]) + 1

    casilla = lambda n: (7 + n % 9 * 18, 17 + n // 9 * 18)
    cara = ivy().crop((8, 8, 16, 16))
    cara.alpha_composite(ivy().crop((40, 8, 48, 16)))
    d.rounded_rectangle((7, 20, 34, 47), 3, fill=(31, 82, 146, 255), outline=cian)
    im.paste(cara.resize((24, 24), Image.Resampling.NEAREST), (9, 22))
    x, y = casilla(8)
    hueco(x, y, (44, 34, 8, 255), (245, 197, 66, 255))
    texto("MONEDAS", x - 19, y + 8, (245, 197, 66, 255))
    # La semana de regalos, unida por una línea.
    texto("REGALO DIARIO", 70, 26, cian)
    x, y = casilla(11)
    d.rectangle((x + 9, y + 8, x + 6 * 18 + 9, y + 10), fill=gris)
    for i in range(7):
        x, y = casilla(11 + i)
        hueco(x, y, linea=(245, 197, 66, 255) if i == 6 else borde)
    for n, nombre in ((27, "PARCELAS"), (29, "PREMIOS"), (31, "CURAR"), (33, "SALVAJE"), (35, "TOP")):
        x, y = casilla(n)
        hueco(x, y, (17, 45, 90, 255), cian)
        texto(nombre, x + 9 + (3 if n == 27 else 0), y + 20, (214, 228, 250, 255))
    for f in range(4):
        for c in range(9):
            hueco(7 + c * 18, 120 + f * 18 + (4 if f == 3 else 0))
    guardar(im, RES / "calvoscraft/textures/font/menu_ivy.png")


def icono(lado):
    lienzo = Image.new("RGBA", (256, 256), (10, 24, 48, 255))
    for i in range(10):
        for x in range(i, 256 - i):
            for y in (i, 255 - i):
                lienzo.putpixel((x, y), (63, 150, 232, 255) if i < 7 else (5, 11, 26, 255))
                lienzo.putpixel((y, x), (63, 150, 232, 255) if i < 7 else (5, 11, 26, 255))
    w, h = LOGO.size
    corte = int(h * 0.345)
    medio = int(w * 0.544)
    y = 34
    for caja, ancho in (((int(w * 0.41), 0, int(w * 0.575), corte), 108), ((0, corte - 2, medio, h), 220), ((medio, corte - 2, w, h), 214)):
        pieza = LOGO.crop(caja)
        pieza = pieza.crop(pieza.getbbox())
        pieza = pieza.resize((ancho, round(pieza.height * ancho / pieza.width)), Image.Resampling.LANCZOS)
        lienzo.alpha_composite(pieza, ((256 - ancho) // 2, y))
        y += pieza.height + 8
    return lienzo.resize((lado, lado), Image.Resampling.LANCZOS)


def ivy():
    """Skin 64×64 (brazos finos): melena verde azulada, ojos verdes, sudadera malva y cascos al cuello."""
    pelo, pelo2, pelo3 = (31, 92, 88), (22, 70, 69), (45, 118, 108)
    piel, piel2 = (236, 184, 158), (222, 160, 138)
    sud, sud2, sud3 = (128, 101, 124), (108, 84, 106), (150, 122, 145)
    casco, casco2 = (74, 66, 70), (38, 34, 38)
    vaq, vaq2, zap = (42, 48, 70), (33, 38, 57), (235, 235, 240)
    im = Image.new("RGBA", (64, 64))

    def rect(x, y, w, h, *tonos):
        for i in range(w):
            for j in range(h):
                n = (x + i) * 7 + (y + j) * 13 + (x + i) * (y + j)
                im.putpixel((x + i, y + j), tonos[n % len(tonos)] + (255,))

    def mechones(x, y, w, h):
        for i in range(w):
            tono = (pelo, pelo2, pelo, pelo3)[(x + i) % 4]
            rect(x + i, y, 1, h, tono)

    def px(x, y, c):
        im.putpixel((x, y), c + (255,))

    # Cabeza
    mechones(8, 0, 8, 8); rect(16, 0, 8, 8, piel2)
    mechones(0, 8, 8, 8); mechones(16, 8, 16, 8)
    rect(8, 8, 8, 8, piel)
    mechones(8, 8, 8, 2)
    for y in range(8, 16):
        px(8, y, pelo); px(15, y, pelo2)
    px(9, 10, pelo); px(14, 10, pelo2)
    for x in (9, 10, 13, 14):
        px(x, 11, (88, 56, 46))
    for x in (9, 14):
        px(x, 12, (250, 250, 250))
    for x in (10, 13):
        px(x, 12, (52, 178, 82))
    px(9, 13, piel2); px(14, 13, piel2); px(11, 13, piel2); px(12, 13, piel2)
    px(11, 14, (196, 96, 92)); px(12, 14, (196, 96, 92))
    # Volumen del pelo (capa exterior): cae por los lados y la espalda
    mechones(40, 0, 8, 8); mechones(32, 8, 8, 8); mechones(48, 8, 16, 8); mechones(40, 8, 8, 1)
    for y in range(9, 16):
        px(40, y, pelo); px(47, y, pelo2)
    # Cuerpo
    rect(20, 16, 8, 4, sud); rect(28, 16, 8, 4, sud2)
    rect(16, 20, 24, 12, sud, sud, sud2)
    rect(20, 20, 8, 1, sud3); px(23, 21, sud3); px(24, 21, sud3); px(23, 22, sud3); px(24, 23, sud3)
    rect(21, 27, 6, 4, sud2)
    # Capa del cuerpo: cascos delante, melena detrás y dos mechones
    for x in (21, 22, 25, 26):
        px(x, 37, casco); px(x, 38, casco2)
    for y in range(36, 43):
        px(20, y, pelo); px(27, y, pelo2)
    mechones(32, 36, 8, 9)
    rect(20, 32, 8, 4, casco)
    # Brazos finos
    for x, y in ((40, 16), (32, 48)):
        rect(x + 4, y, 3, 4, sud); rect(x + 7, y, 3, 4, piel)
        rect(x, y + 4, 14, 9, sud, sud, sud2); rect(x, y + 13, 14, 1, sud2); rect(x, y + 14, 14, 2, piel)
    # Piernas
    for x, y in ((0, 16), (16, 48)):
        rect(x + 4, y, 4, 4, vaq); rect(x + 8, y, 4, 4, zap)
        rect(x, y + 4, 16, 9, vaq, vaq, vaq2); rect(x, y + 13, 16, 3, zap, zap, (214, 214, 222))
    return im


if __name__ == "__main__":
    fuentes()
    menu()
    botones()
    menu_ivy()
    guardar(icono(64), RAIZ / "assets/server-icon.png")
    guardar(icono(128), RES / "calvoscraft/icon.png")
    guardar(ivy(), RES / "calvoscraft/textures/entity/ivy.png")
