#!/usr/bin/env python3
"""Los dibujos del chat: iconos de los avisos, caras de los vecinos y etiquetas de los títulos.

Una línea del chat mide 9 píxeles del juego y su alto no se puede cambiar desde el servidor: para que las líneas respiren, todo mide 8 y deja uno libre.
Se dibuja a 4×, el tamaño exacto con el que se ve en una pantalla de 1080 líneas.
Las letras propias van en la fuente del juego; juego/Chat.java las pide por su nombre (calvoscraft.icono.*, calvoscraft.cara.*, calvoscraft.titulo.*).
"""
import json
import re
import unicodedata
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LETRA = RES / "calvoscraft/font/fredoka.ttf"
# Se dibuja sobre una cuadrícula de 9 puntos de alto, con P píxeles por punto, y se reduce a los 32 píxeles de alto del archivo.
ALTO, P = 9, 32
# Las primeras letras propias libres: las anteriores son del logo (generar_recursos.py).
ICONOS, CARAS, TITULOS = 0xE020, 0xE040, 0xE060
BANDA, SENALES, HUECOS, BOTONES = 0xE080, 0xE090, 0xE0F0, 0xE100
# Donde empieza el texto de cada línea, tras la cara o el icono: así todo queda en columna.
COLUMNA = 12
# Lo que mide la banda de los avisos destacados y dónde empieza a deshacerse, en píxeles del juego; y lo más transparente que se dibuja.
ANCHO_BANDA, ANCHO_FIRME, MINIMO = 250, 190, .11

ORO, NOCHE = (255, 205, 74), (22, 28, 48)
# El de la lista de jugadores (cliente/ListaJugadores.java).
AZUL = (63, 116, 189)
# nombre: (fondo, color del dibujo)
AVISOS = {
    "aviso": (ORO, NOCHE), "error": ((255, 107, 107), (255, 255, 255)), "hecho": ((82, 214, 138), NOCHE),
    "entra": ((44, 58, 88), (124, 235, 160)), "sale": ((44, 58, 88), (170, 180, 204)), "muerte": ((44, 58, 88), (236, 240, 250)),
    "privado": ((160, 122, 255), (255, 255, 255)), "discord": ((88, 101, 242), (255, 255, 255)),
}
# Los avisos destacados llevan el dibujo de un objeto de Minecraft, que ya está en el juego de cada jugador.
# Con lo que avanza cada uno, en píxeles del juego.
OBJETOS = {"evento": ("bell", 8), "obra": ("iron_pickaxe", 9), "reinicio": ("clock_00", 9)}
VECINOS = ["ivy", "paco", "maruja", "anselmo", "chema", "lucia", "tono", "remedios", "iker", "berto", "nuria", "fermin", "gus", "pura", "candela", "casilda", "amparo"]
# Los de juego/Caprichos.java, con el mismo color.
TITULO = {
    "billar": ("Bola de billar", 0x8FD3FF), "frente": ("Frente infinita", 0xFFB27A), "champu": ("Sin champú", 0x8CF0C0),
    "bolsillo": ("Bolsillo roto", 0xFFD66E), "brillo": ("Brillo propio", 0xFFF3B0), "leyenda": ("Leyenda calva", 0xE0A6FF), "pelon": ("Pelón", 0xFFC93C),
    "lobo": ("Lobo de mar", 0xFF8A80), "maquina": ("Máquina", 0xFF8AC4), "currante": ("Currante", 0x9BE36B),
    "domadragones": ("Domadragones", 0x62E0AE), "guardian": ("Guardián", 0x7FD6FF),
}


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
    elif nombre == "error":
        trazo([(4.5, 2.5), (4.5, 4.8)], 1.3)
        d.ellipse(p(3.8, 5.75, 5.2, 7.15), 255)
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
    d.rounded_rectangle([round(v * P) for v in (.25, .25, 8.75, 8.75)], round(2.4 * P), 255)
    im = tenir(reducir(g), fondo)
    im.alpha_composite(tenir(simbolo(nombre), color))
    return im


def cara(nombre):
    ruta = RAIZ / "herramientas/ivy_skin.png" if nombre == "ivy" else RES / f"calvoscraft/textures/entity/vecino_{nombre}.png"
    piel = Image.open(ruta).convert("RGBA")
    im = piel.crop((8, 8, 16, 16))
    im.alpha_composite(piel.crop((40, 8, 48, 16)))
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
    im.alpha_composite(tenir(reducir(g), tono))
    return im


def rotulos():
    """Lo que dicen los botones del chat: los textos entre corchetes del código, los comandos que se sugieren al escribir mal uno y los botones de Solstice."""
    codigo = {f.name: f.read_text() for f in sorted((RAIZ / "mod/src/main/java").rglob("*.java"))}
    todos = {x for t in codigo.values() for x in re.findall(r'"(?:&.)+\[([^\W\d][^\]"&\[]+)\]"', t)}
    todos |= {"/" + x for tanda in re.findall(r'new String\[\] \{([^}]+)\}\) \{\s+VISIBLES|VISIBLES\.put\(("[^"]+")', codigo["Ordenes.java"]) for x in re.findall(r'"([^"]+)"', "".join(tanda))}
    solstice = json.loads((RAIZ / "servidor/config/solstice/locale.json").read_text())
    textos = [v for k, v in solstice["shared"].items() if k in ("accept", "refuse")] + [v for m in solstice["modules"].values() for k, v in m.items() if k.endswith(("Label", "Button"))]
    todos |= {x for x in (re.sub("<[^>]+>", "", v) for v in textos if "${" not in v) if x[0].isalpha()}
    return sorted(todos)


def clave_de(rotulo):
    """La misma cuenta que Chat.boton."""
    return re.sub("[^a-z0-9]", "_", re.sub("[\u0300-\u036f]", "", unicodedata.normalize("NFD", rotulo)).lower())


def boton(texto):
    """Como los botones de los menús (generar_recursos.py), con los mismos colores, en los 9 píxeles de alto de una línea."""
    k, alto = 4, 9
    letra = ImageFont.truetype(str(LETRA), 7 * k * 4)
    ancho = -(-letra.getlength(texto) // (k * 4)) + 8
    grande = (round(ancho * k * 4), alto * k * 4)

    def forma(margen):
        g = Image.new("L", grande)
        m = round(margen * k * 4)
        ImageDraw.Draw(g).rounded_rectangle((m, m, g.width - 1 - m, g.height - 1 - m), round((2.75 - margen) * k * 4), 255)
        return g.resize((round(ancho * k), alto * k), Image.Resampling.LANCZOS)

    im = tenir(forma(0), (63, 150, 232))
    relleno = Image.new("RGBA", im.size)
    for y in range(im.height):
        relleno.paste(tuple(round(a + (b - a) * y / (im.height - 1)) for a, b in zip((38, 88, 156), (20, 52, 104))) + (255,), (0, y, im.width, y + 1))
    im.paste(relleno, (0, 0), forma(.5))
    g = Image.new("L", grande)
    ImageDraw.Draw(g).text((g.width / 2, 6.95 * k * 4), texto, 255, letra, anchor="ms")
    im.alpha_composite(tenir(g.resize(im.size, Image.Resampling.LANCZOS), (255, 255, 255)))
    return im


def launcher():
    """El icono de CalvosCraft Launcher, simplificado para 8 píxeles: la corona del logotipo sobre azul noche, con el borde dorado."""
    g, d = lienzo(ALTO)
    caja = lambda m, r: [round(v * P) for v in (.25 + m, .25 + m, 8.75 - m, 8.75 - m)] + [round(r * P)]
    *xy, r = caja(0, 2.4)
    d.rounded_rectangle(xy, r, 255)
    im = tenir(reducir(g), ORO)
    g, d = lienzo(ALTO)
    *xy, r = caja(.62, 1.8)
    d.rounded_rectangle(xy, r, 255)
    im.alpha_composite(tenir(reducir(g), NOCHE))
    im.alpha_composite(tenir(simbolo("aviso"), ORO))
    return im


def letrero():
    """El icono del launcher y su nombre en dos líneas, para la lista de jugadores de quien no tiene el modpack. Mide 9 píxeles del juego, como su fila."""
    k, alto = 4, 9
    letra = ImageFont.truetype(str(LETRA), round(4.6 * k * 4))
    im = Image.new("RGBA", (round((10 + letra.getlength("CalvosCraft") / k / 4) * k) + 1, alto * k))
    im.alpha_composite(launcher(), (0, 2))
    for texto, base, color in (("Launcher", 4.1, (214, 224, 245)), ("CalvosCraft", 8.3, ORO)):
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
    hoja("caras", [(n, cara(n)) for n in VECINOS], CARAS, 8, 7, "cara")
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
    hoja("letrero", [("letrero", letrero())], BANDA + 3, 9, 8, "chat")
    # El mismo icono, para la lista de jugadores del modpack (cliente/ListaJugadores.java).
    lista = RES / "calvoscraft/textures/gui/lista/launcher.png"
    launcher().save(lista, optimize=True)
    lista.with_name("launcher.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')
    # El juego no admite letras de más de 256 píxeles de ancho: los botones largos van en varias, pegadas.
    botones, trozo = [(r, boton(r)) for r in rotulos()], 192
    columnas = max(-(-im.width // trozo) for _, im in botones)
    todos, filas = Image.new("RGBA", (trozo * columnas, 40 * len(botones))), []
    for i, (rotulo, im) in enumerate(botones):
        todos.paste(im, (0, 40 * i + 2)) # Medio píxel más abajo, para que quede centrado con el texto.
        letras = [chr(BOTONES + i * columnas + c) for c in range(-(-im.width // trozo))]
        filas.append("".join(letras).ljust(columnas, "\0"))
        textos[f"calvoscraft.boton.{clave_de(rotulo)}"] = hueco(-1).join(letras)
    todos.quantize(128, Image.Quantize.FASTOCTREE).save(fuente / "botones.png", optimize=True)
    proveedores.append({"type": "bitmap", "file": "calvoscraft:font/chat/botones.png", "ascent": 8, "height": 10, "chars": filas})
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
    for nombre, archivo in {"chat": "fredoka_fina", "chat_nombre": "fredoka"}.items():
        letra = {"type": "ttf", "file": f"calvoscraft:{archivo}.ttf", "size": 8.5, "oversample": 6, "shift": [0, 0]}
        (fuentes / f"{nombre}.json").write_text(json.dumps({"providers": [letra, {"type": "reference", "id": "minecraft:default"}]}, indent=1) + "\n")


if __name__ == "__main__":
    main()
