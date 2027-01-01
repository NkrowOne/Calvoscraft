#!/usr/bin/env python3
"""El panel azul marino de las ventanas para quien entra sin el modpack (juego/VentanaDibujada.java).

Con el modpack las dibuja cliente/VentanaPropia.java. Sin él, el panel va como letras propias en el texto de la ventana de Minecraft, igual que en los cofres.
    python3 herramientas/generar_ventana_sin_mods.py minecraft-client.jar
Repetirlo si un botón nuevo lleva un objeto que no usaba ninguno. Las alturas se cuentan desde arriba de la primera línea de texto; las de la base, desde arriba de la última.
"""
import json
import re
import sys
import zipfile

from PIL import Image, ImageChops, ImageDraw, ImageFont

from generar_escenas import ESCENAS
from generar_menu_ivy import E, ESPACIOS, FINO, RAIZ, RES, SS, TITULO, Lienzo, corona, piezas, tono

#: Los anchos que puede tener. El servidor elige el menor en el que caben los botones.
ANCHOS = (240, 272, 324, 404)
ARRIBA, CABECERA, RADIO = 2, 25, 7
#: Trozos lisos de 64 × 16, en blanco para poder teñirlos, y dónde empieza cada uno.
LOSA, LOSAS = (64, 16), 48
#: Lo que pone Minecraft debajo del texto: su margen y la separación; cada casilla con su nombre; cada fila de botones.
HUECO, CASILLA, FILA, PIE, BASE = 23, 43, 22, 9, 24
CASILLAS, FILAS = 4, 20
LETRAS = (("titulo", "fredoka", 12, 11.2), ("fina", "fredoka_fina", 8, 0), ("gruesa", "fredoka", 8.5, 0), ("cifra", "fredoka", 10, .4), ("boton", "fredoka", 9, .2),
          # Los nombres de los temas, entre dos filas de botones: con hasta dos filas encima.
          *((f"tema{f}", "fredoka", 8.5, HUECO + FILA * f + 8) for f in range(3)))
HOJA = RES / "textures/font"


def cabecera(ancho):
    l = Lienzo(0, ARRIBA, ancho, CABECERA)
    l.caja(0, ARRIBA, ancho, CABECERA + RADIO * 2, RADIO, (255, 255, 255))
    forma = l.im.getchannel("A")
    # De izquierda a derecha, como en las ventanas del modpack, y en gris: el servidor lo tiñe del color de cada tema.
    l.im = Image.merge("RGB", [Image.linear_gradient("L").rotate(90).resize(l.im.size).point([round(a + (b - a) * i / 255) for i in range(256)]) for a, b in zip((255,) * 3, (184,) * 3)]).convert("RGBA")
    l.im.putalpha(forma)
    return l.lista()


def paisaje(f):
    """El de la cabecera, para la esquina de la derecha: de 200 de ancho."""
    im = f((400, CABECERA * 2)).acabar((0.05, 0.55)).resize((200 * E, CABECERA * E), Image.Resampling.LANCZOS)
    l = Lienzo(0, ARRIBA, 200, CABECERA)
    l.caja(-20, ARRIBA, 220, CABECERA + 20, RADIO, (255, 255, 255))
    im.putalpha(ImageChops.multiply(im.getchannel("A"), l.lista().getchannel("A")))
    return im


def base():
    """Las dos esquinas de abajo y el trozo que va entre ellas."""
    im = Image.new("RGBA", (LOSA[0] * 3 * E, BASE * E))
    for i, (izquierda, derecha) in enumerate(((True, False), (False, False), (False, True))):
        l = Lienzo(0, 0, LOSA[0], BASE)
        l.caja(0 if izquierda else -20, -20, LOSA[0] + (0 if izquierda else 20) + (0 if derecha else 20), BASE + 20, RADIO, (255, 255, 255))
        im.paste(l.lista(), (i * LOSA[0] * E, 0))
    return im


#: El podio, de 240 × 68. De cada puesto: el centro, dónde empieza su cajón y el color. El servidor escribe el nombre y los puntos encima de cada cajón.
PODIO = (("2", 40, 38, (160, 176, 208), (104, 121, 158)), ("1", 120, 29, (255, 204, 77), (214, 140, 32)), ("3", 200, 47, (214, 148, 96), (150, 92, 52)))
#: Los objetos que no tienen un dibujo plano, por otro que sí: uno del juego o una figura nuestra.
DIBUJOS = {
    "grass_block": "titulo/parcela", "purple_shulker_box": "titulo/baul", "ender_chest": "titulo/baul", "chest": "titulo/baul", "player_head": "titulo/amigos", "tnt": "titulo/juegos",
    "command_block": "titulo/escudo", "shield": "titulo/escudo", "calvoscraft:gorro_corona": "titulo/gorros", "bricks": "minecraft:block/bricks", "glass": "minecraft:block/glass",
    "note_block": "minecraft:block/note_block", "jukebox": "minecraft:block/jukebox_side", "target": "minecraft:block/target_side", "oak_fence_gate": "titulo/venta",
    "clock": "minecraft:item/clock_00", "compass": "minecraft:item/compass_00", "recovery_compass": "minecraft:item/recovery_compass_00", "sunflower": "minecraft:block/sunflower_front",
    "calvoscraft:arma/trompeta": "titulo/trompeta", "calvoscraft:arma/electrica": "titulo/instrumentos", "tripwire_hook": "titulo/candado", "red_bed": "minecraft:block/red_bed_head_up", "redstone_torch": "minecraft:block/redstone_torch",
    "barrel": "minecraft:block/barrel_top", "crossbow": "minecraft:item/crossbow_standby", "lodestone": "minecraft:block/lodestone_side", "snow_block": "minecraft:block/snow",
    "skeleton_skull": "minecraft:item/bone", **{n: f"minecraft:block/{n}" for n in (
        "blackstone", "chiseled_sandstone", "crying_obsidian", "end_stone_bricks", "gilded_blackstone", "ladder", "mossy_stone_bricks", "nether_bricks", "prismarine_bricks",
        "purpur_block", "sculk", "sea_lantern")},
}


def podio():
    l = Lienzo(0, 0, 240, 68)
    for n, x, y, claro, oscuro in PODIO:
        l.caja(x - 38, y, 76, 68 - y, 4, tono(claro, oscuro, y, 68))
        l.caja(x - 38, 62, 76, 6, 0, tono(claro, oscuro, y, 68))
        l.caja(x - 34, y + 1.2, 68, 1.2, .6, (255, 255, 255, 255))
        l.texto(n, x, (y + 68) / 2 + 5.5, 15, (255, 255, 255), "ms")
    corona(l, 120, 4, 6, (255, 204, 77))
    return l.lista()


def iconos(suelto, jar):
    """Los objetos de los botones, por el nombre que les da el servidor en «boton("tnt", ...)», y la figura de cada juego."""
    java = RAIZ / "mod/src/main/java/gg/calvos/craft/juego"
    usados = sorted({n for f in java.glob("*.java") for n in re.findall(r'(?:\bboton\(|\(Tema\.[A-Z]+, )"([a-z_:/]+)",', f.read_text())}
                    | set(re.findall(r'"([a-z_]+)", \d+, "[^"]+"\),?$', (java / "Explora.java").read_text(), re.M))
                    | set(re.findall(r'^\t\t[A-Z]+\("[^"]+", "[^"]+", "([a-z_]+)", "[a-z]+"\)', (java / "Recetas.java").read_text(), re.M)))
    hay, salen = set(zipfile.ZipFile(jar).namelist()), {}
    for n in usados:
        cual = DIBUJOS.get(n) or (f"calvoscraft:item/{n.split(':')[1]}" if ":" in n else f"minecraft:item/{n}")
        if cual.startswith("titulo/"):
            cual = f"calvoscraft:gui/{cual}"
        existe = f"assets/minecraft/textures/{cual[10:]}.png" in hay if cual.startswith("minecraft:") else (RES / f"textures/{cual.split(':')[1]}.png").exists()
        if not existe:
            print("sin dibujo:", n)  # Una letra sin su imagen dejaría sin letras a toda la fuente.
            continue
        propia = "/titulo/" in cual
        salen[n] = suelto(cual, 15 if propia else 11, -4 if propia else -2)
    # Las figuras de los menús: grandes las de los juegos, y las demás, para los botones que las llevan.
    for f in sorted((RES / "textures/gui/boton").glob("*.png")):
        juego = f.stem.startswith("juego_")
        salen[f.stem] = suelto(f"calvoscraft:gui/boton/{f.stem}", 19 if juego else 16, -6 if juego else -5)
    salen |= {n: suelto(f"calvoscraft:gui/lista/{n}", alto, arriba) for n, alto, arriba in (("corona", 11, -2), ("discord", 9, -1))}
    return salen


def main():
    for viejo in HOJA.glob("ventana_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xF000))
    prov = [{"type": "space", "advances": ESPACIOS}]
    datos = {"cabecera": {str(a): piezas(cabecera(a), 8, 6 + ARRIBA, letras, prov, f"ventana_cabecera{a}") for a in ANCHOS}}

    datos["escenas"] = {k: piezas(paisaje(f), 8, 6 + ARRIBA, letras, prov, f"ventana_{k}") for k, f in ESCENAS.items()}

    def suelto(archivo, alto, arriba, cuantas=1):
        cs = "".join(chr(next(letras)) for _ in range(cuantas))
        prov.append({"type": "bitmap", "file": f"{archivo if ':' in archivo else 'calvoscraft:font/' + archivo}.png", "height": alto, "ascent": 7 - arriba, "chars": [cs]})
        return cs

    Image.new("RGBA", LOSA, "white").save(HOJA / "ventana_losa.png")
    datos["losas"] = "".join(suelto("ventana_losa", LOSA[1], ARRIBA + CABECERA + LOSA[1] * k) for k in range(LOSAS))
    base().save(HOJA / "ventana_base.png", optimize=True)
    datos["bases"] = [[suelto("ventana_base", BASE, HUECO + CASILLA * c + FILA * f - 2 + PIE - BASE, 3) for f in range(1, FILAS + 1)] for c in range(CASILLAS)]
    # Las barras se componen con trozos de 1, 2, 4... píxeles.
    datos["tiras"] = ""
    for i in range(8):
        Image.new("RGBA", (2 ** i, 4), "white").save(HOJA / f"ventana_tira{i}.png")
        datos["tiras"] += suelto(f"ventana_tira{i}", 4, 3)
    datos["podio"] = piezas(podio(), 8, 6, letras, prov, "ventana_podio")
    datos["iconos"] = iconos(suelto, sys.argv[1])
    (RES / "font/ventana.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")

    medidas = {}
    for nombre, archivo, tam, baja in LETRAS:
        (RES / f"font/ventana_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": tam, "oversample": FINO, "shift": [0, baja]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / f"herramientas/letras/{archivo}.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        falta = f.getmask("\uffff").getbbox(), f.getlength("\uffff")
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in map(chr, [*range(32, 127), *range(161, 384), *range(0x2010, 0x2040), 0x20AC, 0x2022, 0x2192, 0x2190, 0x25A0])
                                    if c == " " or (f.getmask(c).getbbox(), f.getlength(c)) != falta}
    # Los logos que ya usan las ventanas: cuánto ocupa cada uno (los pone generar_recursos.py).
    # Van en dos mitades, y el juego no cuenta las columnas vacías de la derecha.
    logo = Image.open(HOJA / "logo.png").convert("RGBA")
    mitades = [logo.crop((x, 0, x + logo.width // 2, logo.height)).getchannel("A").getbbox()[2] for x in (0, logo.width // 2)]
    datos["logos"] = {k: sum(int(.5 + m * alto / logo.height) + 1 for m in mitades) - 1 for k, alto in (("calvoscraft.logo", 48), ("calvoscraft.logo_menor", 32))}
    alerta = Image.open(HOJA / "alerta.png").convert("RGBA")
    datos["logos"]["calvoscraft.alerta"] = int(.5 + alerta.getchannel("A").getbbox()[2] * 64 / alerta.height)
    datos |= {"filas": FILAS, "medidas": medidas}
    (RAIZ / "mod/src/main/resources/calvoscraft/ventana.json").write_text(json.dumps(datos) + "\n")

    # El botón de aviso que pone Minecraft en toda ventana de un servidor: el mismo, en nuestros colores.
    botones = RES.parent / "minecraft/textures/gui/sprites/dialog"
    botones.mkdir(parents=True, exist_ok=True)
    for sufijo, fondo, tinta in (("", (28, 41, 71), (165, 180, 212)), ("_highlighted", (43, 92, 158), (255, 255, 255)), ("_disabled", (23, 34, 61), (61, 77, 120))):
        l = Lienzo(0, 0, 20, 20)
        l.caja(2, 2, 16, 16, 5, fondo)
        l.forma([(10, 4.8), (15.6, 14.8), (4.4, 14.8)], tinta)
        l.caja(9.3, 8, 1.4, 3.6, .7, fondo)
        l.disco(10, 13.1, .85, fondo)
        l.lista().save(botones / f"warning_button{sufijo}.png", optimize=True)

    # La barra de desplazamiento de Minecraft, en los mismos azules: sale al lado del panel si la ventana es larga.
    barra = botones.parent / "widget"
    for nombre, fondo, tinta in (("scroller_background", (15, 23, 45), None), ("scroller", None, (74, 128, 200))):
        im = Image.new("RGBA", (6, 32), (0, 0, 0, 0))
        ImageDraw.Draw(im).rectangle((1, 0, 4, 31), fill=(fondo or tinta) + (255 if tinta else 190,))
        im.save(barra / f"{nombre}.png")
        (barra / f"{nombre}.png.mcmeta").write_text('{"gui": {"scaling": {"type": "nine_slice", "width": 6, "height": 32, "border": 1}}}\n')


if __name__ == "__main__":
    main()
