#!/usr/bin/env python3
"""Genera las texturas de CalvosCraft a partir de assets/calvoscraft-logo.png.

Deja en el mod los glifos del logo, el logo del menú principal, el icono y la skin de Ivy,
y en assets/ el icono de la lista de servidores.
"""
import json
from pathlib import Path
from PIL import Image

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
        {"type": "space", "advances": {"\ue003": -1}},
        {"type": "bitmap", "file": "calvoscraft:font/logo.png", "ascent": 28, "height": 48, "chars": ["\ue000\ue002"]},
        {"type": "bitmap", "file": "calvoscraft:font/badge.png", "ascent": 9, "height": 11, "chars": ["\ue001"]},
    ]}
    ruta = RES / "minecraft/font/default.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(fuente, indent=2) + "\n")
    # Quien no haya cargado los gráficos verá en su lugar el texto de reserva que manda el servidor.
    ruta = RES / "calvoscraft/lang/en_us.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps({"calvoscraft.logo": "\ue000\ue003\ue002", "calvoscraft.insignia": "\ue001 "}, indent=2) + "\n")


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
    guardar(icono(64), RAIZ / "assets/server-icon.png")
    guardar(icono(128), RES / "calvoscraft/icon.png")
    guardar(ivy(), RES / "calvoscraft/textures/entity/ivy.png")
