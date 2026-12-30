#!/usr/bin/env python3
"""Los dibujos del chat: iconos de los avisos, caras de los vecinos y etiquetas de los títulos.

Una línea del chat mide 9 píxeles del juego y su alto no se puede cambiar desde el servidor: para que las líneas respiren, todo mide 8 y deja uno libre.
Se dibuja a 4×, el tamaño exacto con el que se ve en una pantalla de 1080 líneas.
Las letras propias van en la fuente del juego; juego/Chat.java las pide por su nombre (calvoscraft.icono.*, calvoscraft.cara.*, calvoscraft.titulo.*).
"""
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LETRA = RES / "calvoscraft/font/fredoka.ttf"
# Se dibuja sobre una cuadrícula de 9 puntos de alto, con P píxeles por punto, y se reduce a los 32 píxeles de alto del archivo.
ALTO, P = 9, 32
# Las primeras letras propias libres: las anteriores son del logo (generar_recursos.py).
ICONOS, CARAS, TITULOS = 0xE020, 0xE040, 0xE060

ORO, NOCHE = (255, 205, 74), (22, 28, 48)
# nombre: (fondo, color del dibujo)
AVISOS = {
    "aviso": (ORO, NOCHE), "error": ((255, 107, 107), (255, 255, 255)), "hecho": ((82, 214, 138), NOCHE),
    "entra": ((44, 58, 88), (124, 235, 160)), "sale": ((44, 58, 88), (170, 180, 204)), "muerte": ((44, 58, 88), (236, 240, 250)),
    "privado": ((160, 122, 255), (255, 255, 255)), "discord": ((88, 101, 242), (255, 255, 255)),
}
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
    """Una pastilla del color del título con la letra oscura, que se lee sobre cualquier paisaje."""
    letra = ImageFont.truetype(str(LETRA), round(7 * P))
    ancho = -(-letra.getlength(texto) // P) + 6
    g, d = lienzo(ancho)
    d.rounded_rectangle((0, round(.2 * P), g.width - 1, g.height - 1 - round(.2 * P)), round(4.3 * P), 255)
    im = tenir(reducir(g), ((color >> 16) & 255, (color >> 8) & 255, color & 255))
    g, d = lienzo(ancho)
    d.text((g.width / 2, round(6.7 * P)), texto, 255, letra, anchor="ms")
    im.alpha_composite(tenir(reducir(g), NOCHE))
    return im


def main():
    fuente = RES / "calvoscraft/textures/font/chat"
    fuente.mkdir(parents=True, exist_ok=True)
    proveedores, textos = [], {}

    def hoja(archivo, dibujos, desde, alto, sube, clase):
        w, h = dibujos[0][1].size
        im = Image.new("RGBA", (w * len(dibujos), h))
        for i, (nombre, dibujo) in enumerate(dibujos):
            im.paste(dibujo, (i * w, 0))
            textos[f"calvoscraft.{clase}.{nombre}"] = chr(desde + i) + ("  " if clase == "cara" else " ")
        im.save(fuente / f"{archivo}.png", optimize=True)
        proveedores.append({"type": "bitmap", "file": f"calvoscraft:font/chat/{archivo}.png", "ascent": sube, "height": alto, "chars": ["".join(chr(desde + i) for i in range(len(dibujos)))]})

    hoja("iconos", [(n, icono(n)) for n in AVISOS], ICONOS, 8, 7, "icono")
    hoja("caras", [(n, cara(n)) for n in VECINOS], CARAS, 8, 7, "cara")
    for i, (clave, (texto, color)) in enumerate(TITULO.items()):
        hoja(f"titulo_{clave}", [(clave, etiqueta(texto, color))], TITULOS + i, 8, 7, "titulo")

    # Se añaden a la fuente y a los textos que escribe generar_recursos.py, sin tocar lo demás.
    ruta = RES / "minecraft/font/default.json"
    todo = json.loads(ruta.read_text())
    todo["providers"] = [x for x in todo["providers"] if "font/chat/" not in x.get("file", "")] + proveedores
    ruta.write_text(json.dumps(todo, indent=2) + "\n")
    ruta = RES / "calvoscraft/lang/en_us.json"
    todo = {k: v for k, v in json.loads(ruta.read_text()).items() if k.split(".")[1] not in ("icono", "cara", "chat") and not k.startswith("calvoscraft.titulo.")}
    todo |= textos | {
        # Quien no tiene los gráficos ve el texto de reserva que manda el servidor (juego/Chat.java y config.conf de Solstice).
        "calvoscraft.cara": "%s  ",
        "calvoscraft.chat.habla": "%1$s%3$s %2$s %4$s",
        "calvoscraft.chat.privado": "%1$s%2$s → %3$s  %4$s",
    }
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
