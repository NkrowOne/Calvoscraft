#!/usr/bin/env python3
"""Tarjetas de la Calvomática: una imagen por premio, más el marco y el destello.

Los premios salen de Premios.java; aquí solo se elige el dibujo de cada uno (DIBUJOS). Son letras de una tipografía propia
(calvomatica:tarjetas) porque así el juego las enseña a todo color, sin sombras. Los objetos normales usan el icono que el jugador
ya tiene en su Minecraft: aquí no se copia nada de Mojang.

La letra es Jersey 10 (licencia OFL). Se pasa como argumento:
    npm pack @fontsource/jersey-10 && tar xzf fontsource-jersey-10-*.tgz
    python3 generar_tarjetas.py package/files/jersey-10-latin-400-normal.woff2 [muestra.png]
"""
import json
import math
import re
import sys
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources"
AQUI = RES / "assets/calvomatica"
JUEGO = RAIZ / "mod/src/main/java/gg/calvos/craft/juego"
PREMIOS = (JUEGO / "Premios.java").read_text()
AN, AL = 128, 160  # Un glifo no puede pasar de 256 píxeles.
FUENTE = sys.argv[1] if len(sys.argv) > 1 else None  # Sin ella solo se pueden usar los dibujos (ver generar_menu_coleccion.py).
NOMBRES = {"PELUSILLA": "COMÚN", "MECHON": "RARO", "MELENA": "ÉPICO", "CALVA": "ULTRARRARO"}
COLOR = {"PELUSILLA": (206, 218, 236), "MECHON": (79, 195, 255), "MELENA": (228, 107, 255), "CALVA": (255, 201, 60)}


# --- Dibujos de 16×16 ---------------------------------------------------------------------------------------

def lienzo():
    im = Image.new("RGBA", (16, 16))
    return im, ImageDraw.Draw(im)


def contorno(im, color=(14, 20, 40, 255)):
    """Borde oscuro de un píxel alrededor del dibujo."""
    a = im.getchannel("A").point(lambda v: 255 if v else 0)
    borde = Image.new("L", im.size)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        borde = ImageChops.lighter(borde, ImageChops.offset(a, dx, dy))
    fondo = Image.new("RGBA", im.size)
    fondo.paste(color, (0, 0), borde)
    fondo.alpha_composite(im)
    return fondo


def pelusa():
    im, d = lienzo()
    for x, y, r, c in ((8, 9, 5, (214, 222, 236)), (4, 10, 2, (214, 222, 236)), (12, 7, 2, (232, 238, 248)), (7, 7, 3, (240, 244, 252)), (6, 6, 1, (255, 255, 255))):
        d.ellipse((x - r, y - r, x + r, y + r), fill=c)
    for p in ((3, 5), (12, 13), (13, 11), (2, 13), (9, 2), (10, 3)):
        d.point(p, (232, 238, 248))
    for p in ((8, 11), (9, 12), (10, 10), (6, 12), (11, 9)):
        d.point(p, (176, 188, 212))
    return contorno(im)


def moneda(d, x, y, r=3):
    d.ellipse((x - r, y - r, x + r, y + r), fill=(214, 146, 28))
    d.ellipse((x - r, y - r, x + r - 1, y + r - 1), fill=(252, 208, 74))
    d.point((x - 1, y - 1), (255, 246, 190))
    d.line((x, y - 1, x, y + 1), fill=(214, 146, 28))


def calderilla():
    im, d = lienzo()
    for x, y in ((5, 10), (10, 11), (8, 6)):
        moneda(d, x, y)
    return contorno(im)


def bote():
    im, d = lienzo()
    for x, y in ((5, 5), (10, 5), (8, 3)):
        moneda(d, x, y, 2)
    d.rectangle((1, 7, 14, 14), fill=(132, 78, 40))
    d.rectangle((1, 7, 14, 8), fill=(168, 104, 56))
    for x in (1, 14):
        d.rectangle((x, 7, x, 14), fill=(247, 196, 58))
    d.rectangle((1, 9, 14, 9), fill=(247, 196, 58))
    d.rectangle((6, 9, 9, 12), fill=(255, 232, 140))
    d.rectangle((7, 10, 8, 11), fill=(60, 34, 16))
    return contorno(im)


def vale():
    """Una tirada gratis: un vale con sus dos muescas y una estrella."""
    im, d = lienzo()
    d.rectangle((1, 4, 14, 12), fill=(132, 92, 196))
    d.rectangle((1, 4, 14, 11), fill=(178, 140, 240))
    d.rectangle((1, 4, 14, 4), fill=(214, 188, 255))
    for x in (1, 14):
        d.rectangle((x, 7, x, 9), fill=(0, 0, 0, 0))
    d.polygon(((8, 5), (9, 7), (11, 7), (10, 9), (10, 11), (8, 10), (7, 10), (5, 11), (5, 9), (4, 7), (6, 7), (7, 5)), fill=(255, 208, 74))
    d.line((7, 6, 7, 8), fill=(255, 244, 190))
    return contorno(im)


def tragaperras():
    """Tiradas gratis de las tragaperras: la máquina, con tres sietes y su palanca."""
    im, d = lienzo()
    d.rectangle((3, 1, 10, 3), fill=(247, 196, 58))
    d.line((4, 1, 9, 1), fill=(255, 236, 150))
    d.rectangle((2, 4, 11, 14), fill=(206, 48, 62))
    d.line((2, 4, 2, 14), fill=(240, 98, 104))
    d.rectangle((3, 5, 10, 9), fill=(247, 196, 58))
    for x in (3, 6, 9):
        d.rectangle((x, 6, x + 1, 8), fill=(250, 250, 255))
        d.point(((x, 6), (x + 1, 6), (x + 1, 7), (x, 8)), (206, 48, 62))
    d.rectangle((4, 11, 9, 12), fill=(84, 18, 34))
    d.point(((5, 12), (7, 12), (8, 12)), (255, 208, 74))
    d.line((12, 9, 13, 9), fill=(176, 188, 212))
    d.line((13, 5, 13, 9), fill=(214, 222, 236))
    d.rectangle((12, 3, 14, 5), fill=(240, 62, 84))
    d.point((12, 3), (255, 190, 200))
    return contorno(im)


def maleta():
    im, d = lienzo()
    d.rectangle((6, 2, 9, 3), fill=(70, 46, 96))
    d.rectangle((7, 3, 8, 3), fill=(0, 0, 0, 0))
    d.rectangle((2, 4, 13, 13), fill=(150, 92, 190))
    d.rectangle((2, 4, 13, 5), fill=(184, 128, 222))
    d.rectangle((2, 12, 13, 13), fill=(116, 66, 152))
    for x in (4, 11):
        d.rectangle((x, 4, x, 13), fill=(247, 196, 58))
    d.rectangle((7, 8, 8, 9), fill=(255, 236, 150))
    return contorno(im)


def martillo():
    """Una reparación del taller."""
    im, d = lienzo()
    d.line((3, 13, 9, 7), fill=(150, 96, 52), width=2)
    d.point(((3, 12), (4, 11)), (196, 136, 80))
    d.polygon(((6, 4), (9, 1), (15, 7), (12, 10)), fill=(150, 164, 188))
    d.line((7, 4, 9, 2), fill=(222, 232, 246))
    d.line((9, 2, 14, 7), fill=(196, 208, 226))
    d.line((12, 9, 14, 7), fill=(104, 116, 144))
    return contorno(im)


def nota():
    im, d = lienzo()
    c, s = (120, 236, 130), (60, 176, 92)
    d.rectangle((5, 2, 13, 4), fill=c)
    d.rectangle((5, 2, 5, 12), fill=c)
    d.rectangle((13, 2, 13, 10), fill=c)
    d.ellipse((2, 10, 5, 13), fill=c)
    d.ellipse((10, 8, 13, 11), fill=c)
    d.line((3, 13, 5, 13), fill=s)
    d.line((11, 11, 13, 11), fill=s)
    return contorno(im)


def petalo():
    im, d = lienzo()
    for i in range(5):
        a = -math.pi / 2 + i * math.tau / 5
        x, y = 7.5 + 4 * math.cos(a), 7.7 + 4 * math.sin(a)
        d.ellipse((x - 2.4, y - 2.4, x + 2.4, y + 2.4), fill=(255, 176, 214))
        d.point((round(7.5 + 5 * math.cos(a)), round(7.7 + 5 * math.sin(a))), (255, 226, 240))
    d.ellipse((6, 6, 9, 9), fill=(255, 224, 120))
    d.point((7, 7), (232, 120, 160))
    return contorno(im)


def corazon():
    im, d = lienzo()
    c = (240, 62, 84)
    d.ellipse((2, 3, 8, 9), fill=c)
    d.ellipse((7, 3, 13, 9), fill=c)
    d.polygon(((2, 7), (13, 7), (8, 13), (7, 13)), fill=c)
    d.line((4, 5, 5, 4), fill=(255, 190, 200))
    d.point((4, 6), (255, 190, 200))
    d.line((9, 11, 12, 8), fill=(184, 32, 62))
    return contorno(im)


def llama():
    im, d = lienzo()
    d.polygon(((8, 1), (12, 7), (12, 11), (9, 14), (6, 14), (3, 11), (3, 8), (5, 6), (6, 8)), fill=(240, 104, 34))
    d.polygon(((8, 6), (10, 9), (10, 12), (8, 14), (7, 14), (5, 12), (5, 10), (7, 10)), fill=(255, 190, 56))
    d.rectangle((7, 11, 8, 13), fill=(255, 246, 190))
    return contorno(im)


def calva():
    """Una calva recién encerada, con su brillo."""
    im, d = lienzo()
    d.ellipse((2, 4, 12, 14), fill=(240, 188, 160))
    d.rectangle((3, 9, 11, 13), fill=(240, 188, 160))
    d.rectangle((2, 9, 12, 9), fill=(20, 26, 44))
    d.rectangle((3, 10, 5, 10), fill=(20, 26, 44))
    d.rectangle((9, 10, 11, 10), fill=(20, 26, 44))
    d.rectangle((4, 13, 10, 14), fill=(110, 70, 44))
    im = contorno(im)
    d = ImageDraw.Draw(im)
    for r, c in ((3, (255, 240, 170)), (1, (255, 255, 255))):
        d.line((11 - r, 4, 11 + r, 4), fill=c)
        d.line((11, 4 - r, 11, 4 + r), fill=c)
    d.line((5, 6, 6, 5), fill=(255, 236, 220))
    return im


def gorro(clave):
    """Dibuja el modelo del gorro visto en tres cuartos, ordenando las caras por profundidad."""
    modelo = json.loads((RES / f"assets/calvoscraft/models/item/gorro_{clave}.json").read_text())
    tex = Image.open(RES / "assets/calvoscraft/textures/item/gorros.png").convert("RGB")
    lado, elev = math.radians(-28), math.radians(22)
    ejes = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}

    def girar(p, eje, grados, centro):
        a, b = ejes[eje]
        c, s = math.cos(math.radians(grados)), math.sin(math.radians(grados))
        q = [p[i] - centro[i] for i in range(3)]
        q[a], q[b] = q[a] * c - q[b] * s, q[a] * s + q[b] * c
        return [q[i] + centro[i] for i in range(3)]

    def vista(p):
        x, y, z = 8 - p[0], p[1] - 8, p[2] - 8  # la cara del gorro mira al norte
        x, z = x * math.cos(lado) + z * math.sin(lado), -x * math.sin(lado) + z * math.cos(lado)
        y, z = y * math.cos(elev) - z * math.sin(elev), y * math.sin(elev) + z * math.cos(elev)
        return x, -y, z

    caras = []
    for e in modelo["elements"]:
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        u, v = next(iter(e["faces"].values()))["uv"][:2]
        base = tex.getpixel((int(u * 4) + 3, int(v * 4) + 3))
        for q, luz in (
            (((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)), 0.92), (((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)), 0.7),
            (((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)), 0.74), (((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)), 0.74),
            (((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)), 1.08), (((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)), 0.5),
        ):
            if "rotation" in e:
                r = e["rotation"]
                q = [girar(p, r["axis"], r["angle"], r["origin"]) for p in q]
            w = [vista(p) for p in q]
            caras.append((-sum(p[2] for p in w) / 4, w, tuple(min(255, round(c * luz)) for c in base)))
    xs, ys = [p[0] for c in caras for p in c[1]], [p[1] for c in caras for p in c[1]]
    e = 236 / max(max(xs) - min(xs), max(ys) - min(ys))
    im = Image.new("RGBA", (256, 256))
    d = ImageDraw.Draw(im)
    for _, w, c in sorted(caras, key=lambda c: c[0]):
        d.polygon([(128 + (p[0] - (max(xs) + min(xs)) / 2) * e, 128 + (p[1] - (max(ys) + min(ys)) / 2) * e) for p in w], fill=c + (255,))
    return contorno(im.resize((32, 32), Image.Resampling.BOX).point(lambda v: v)).resize((64, 64), Image.Resampling.NEAREST)


# Lo que se ve en cada tarjeta: un icono del propio juego (texto) o un dibujo nuestro.
DIBUJOS = {
    "Bocadillo de calamares": "item/cooked_cod", "Champú caducado": "item/experience_bottle", "Ovillo de pelusas": pelusa, "Farolillos de feria": "item/lantern",
    "Cohetes de feria": "item/firework_rocket", "Cristal de escaparate": "block/glass", "Calderilla: ¤60": calderilla,
    "Zanahorias de gimnasio": "item/golden_carrot", "Etiqueta para mascotas": "item/name_tag", "Silla de montar heredada": "item/saddle",
    "Maleta sin fondo": maleta, "Segunda oportunidad": "item/totem_of_undying", "Lingote de calva pura": "item/netherite_ingot", "El bote: ¤1000": bote, "Tirada gratis": vale, "Tragaperras: 2 tiradas gratis": tragaperras,
    "Traca de fin de fiesta": "item/firework_rocket", "Barquillos": "item/cookie", "Tarta de cumpleaños": "item/cake", "Guirnalda de faroles": "item/lantern", "Bolsa de feria: ¤90": calderilla,
    "Carcaj de reserva": "item/arrow", "Flechas de luz": "item/spectral_arrow", "Frascos de experiencia": "item/experience_bottle", "Manzanas del campeón": "item/golden_apple", "Soldada: ¤150": calderilla,
    "Reparación gratis": martillo, "Cargas de viento": "item/wind_charge", "Tótem de repuesto": "item/totem_of_undying",
    "Aura musical": nota, "Aura de cerezo": petalo, "Aura de amor calvo": corazon, "Aura en llamas": llama, "Brillo de calva recién encerada": calva,
}


def capsulas():
    """Los premios de cada cápsula (clásica, de feria y de armas), leídos del código: rareza, nombre y clave de su modelo («arma/…» si no es un gorro)."""
    clasica, resto = PREMIOS.split("\t\tStream.of(", 1)
    feria, armas = resto.split("p.en(Capsula.FERIA)", 1)

    def objetos(t):
        l = []
        for m in re.finditer(r'(objeto|gorro|new Premio)\((?:Capsula\.\w+, )?Rareza\.(\w+), "([^"]+)"(?:, "([^"]+)")?', t):
            l.append((m[2], m[4], m[3]) if m[1] == "gorro" else (m[2], m[3], None))
        return l

    def modelos(fichero, clase):
        # No salen los que se consiguen de otra forma, que llevan escrito cómo al final, ni los que tienen precio propio.
        return [(m[3], m[2], f"arma/{m[1]}") for m in re.finditer(clase + r'\("(\w+)", "([^"]+)", Rareza\.(\w+).+?, null\)(?!\.por)', (JUEGO / fichero).read_text())]

    return [
        objetos(clasica) + [(m[2], m[1], None) for m in re.finditer(r'new Aura\("\w+", "([^"]+)", Rareza\.(\w+)', PREMIOS)],
        objetos(feria) + modelos("Feria.java", "new Objeto"), objetos(armas) + modelos("Armas.java", "new Arma"),
    ]


def premios():
    return sum(capsulas(), [])


def escultura(clave):
    """El modelo de un arma o de un objeto de feria, en diagonal si es alargado."""
    import generar_armas
    im = generar_armas.retrato(clave.split("/")[1])
    if im.height > im.width * 1.7:
        im = im.rotate(-40, Image.Resampling.BICUBIC, expand=True)
        im = im.crop(im.getbbox())
    im.thumbnail((74, 66), Image.Resampling.LANCZOS)
    sale = Image.new("RGBA", (AN, 80))
    sale.alpha_composite(im, ((AN - im.width) // 2, (80 - im.height) // 2))
    return contorno(sale)


# --- Tarjeta ------------------------------------------------------------------------------------------------

def mezcla(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def redondo(caja, radio, tam=(AN, AL)):
    m = Image.new("L", (tam[0] * 4, tam[1] * 4))
    ImageDraw.Draw(m).rounded_rectangle([v * 4 + (3 if i > 1 else 0) for i, v in enumerate(caja)], radio * 4, fill=255)
    return m.resize(tam, Image.Resampling.LANCZOS)


def partir(texto, ancho, maximo):
    """El nombre en las menos líneas posibles y con la letra más grande que quepa."""
    for tam in range(30, 13, -1):
        f = ImageFont.truetype(FUENTE, tam)
        lineas, linea = [], ""
        for p in texto.split():
            prueba = f"{linea} {p}".strip()
            if f.getlength(prueba) <= ancho:
                linea = prueba
            else:
                lineas.append(linea)
                linea = p
        lineas.append(linea)
        paso = round(tam * 0.7)
        if all(f.getlength(x) <= ancho for x in lineas) and len(lineas) * paso <= maximo:
            return f, lineas, paso
    raise SystemExit(f"No cabe: {texto}")


def escribir(d, xy, t, f, color, sombra=(4, 8, 20)):
    d.fontmode = "1"
    d.text((xy[0] + 1, xy[1] + 2), t, font=f, fill=sombra, anchor="mm")
    d.text(xy, t, font=f, fill=color, anchor="mm")


def fondo(rareza):
    c = COLOR[rareza]
    oro = rareza == "CALVA"
    arriba, abajo = (mezcla((30, 46, 88), c, 0.3), (12, 20, 46)) if not oro else ((150, 98, 20), (44, 26, 8))
    im = Image.new("RGBA", (AN, AL))
    for y in range(AL):
        im.paste(mezcla(arriba, abajo, y / AL) + (255,), (0, y, AN, y + 1))
    # Halo del color de la rareza detrás del dibujo, con rayos en las dos mejores.
    luz = Image.new("L", (AN, AL))
    d = ImageDraw.Draw(luz)
    if rareza in ("MELENA", "CALVA"):
        for i in range(12):
            a = i * math.tau / 12 + 0.13
            d.polygon([(64, 64)] + [(64 + 130 * math.cos(a + s), 64 + 130 * math.sin(a + s)) for s in (-0.11, 0.11)], fill=70)
    d.ellipse((22, 22, 106, 106), fill=175)
    im.paste(Image.new("RGBA", im.size, mezcla(c, (255, 255, 255), 0.45) + (255,)), (0, 0), luz.filter(ImageFilter.GaussianBlur(9)))
    d = ImageDraw.Draw(im)
    # Placa del nombre.
    d.rectangle((0, 100, AN, AL), fill=(10, 16, 36, 255) if not oro else (38, 22, 6, 255))
    d.rectangle((0, 100, AN, 101), fill=c + (255,))
    # Marco.
    borde = Image.new("RGBA", im.size, c + (255,))
    for y in range(AL):
        borde.paste(mezcla(mezcla(c, (255, 255, 255), 0.35), mezcla(c, (0, 0, 0), 0.3), y / AL) + (255,), (0, y, AN, y + 1))
    borde.paste(im, (0, 0), redondo((5, 5, AN - 6, AL - 6), 9))
    borde.putalpha(redondo((0, 0, AN - 1, AL - 1), 13).point(lambda v: 255 if v > 127 else 0))
    # Etiqueta con la rareza.
    d = ImageDraw.Draw(borde)
    f = ImageFont.truetype(FUENTE, 20)
    d.fontmode = "1"
    largo = f.getlength(NOMBRES[rareza]) / 2 + 9
    d.polygon(((64 - largo - 6, 0), (64 + largo + 6, 0), (64 + largo, 20), (64 - largo, 20)), fill=c)
    d.text((64, 9), NOMBRES[rareza], font=f, fill=mezcla(c, (8, 10, 24), 0.9), anchor="mm")
    return borde


def tarjeta(rareza, nombre, clave):
    im = fondo(rareza)
    dibujo = DIBUJOS.get(nombre)
    if clave and clave.startswith("arma/"):
        im.alpha_composite(escultura(clave), (0, 21))
    elif clave:
        im.alpha_composite(gorro(clave), (32, 30))
    elif callable(dibujo):
        im.alpha_composite(dibujo().resize((64, 64), Image.Resampling.NEAREST), (32, 30))
    # La moneda del juego («¤60») no está en esta letra.
    f, lineas, paso = partir(re.sub(r"¤(\d+)", r"\1 monedas", nombre), AN - 16, 50)
    d = ImageDraw.Draw(im)
    y = 128 - (len(lineas) - 1) * paso / 2
    for l in lineas:
        escribir(d, (64, round(y)), l, f, mezcla(COLOR[rareza], (255, 255, 255), 0.45))
        x0, y0, x1, y1 = d.textbbox((64, round(y)), l, font=f, anchor="mm")
        if x0 < 7 or x1 > AN - 7 or y0 < 102 or y1 > AL - 5:
            raise SystemExit(f"El nombre se sale de la tarjeta: {nombre}")
        y += paso
    return im


def marco():
    """Marco dorado que señala la tarjeta ganadora, con una flecha arriba y otra abajo. Blanco para teñirlo desde el juego."""
    w, h = 160, 216
    im = Image.new("RGBA", (w, h), (255, 255, 255, 255))
    a = ImageChops.subtract(redondo((8, 20, w - 9, h - 21), 18, (w, h)), redondo((14, 26, w - 15, h - 27), 13, (w, h)))
    d = ImageDraw.Draw(a)
    for s, y in ((1, 2), (-1, h - 3)):
        d.polygon(((80 - 20, y), (80 + 20, y), (80, y + s * 30)), fill=255)
    im.putalpha(a.point(lambda v: 255 if v > 127 else 0))
    sombra = Image.new("RGBA", (w, h))
    sombra.paste((10, 14, 30, 255), (0, 0), im.getchannel("A").filter(ImageFilter.MaxFilter(5)))
    sombra.alpha_composite(im)
    return sombra


def destello():
    """Rayos blancos que se tiñen con el color de la rareza."""
    n, m = 256, 4
    g = Image.new("L", (n * m, n * m))
    d = ImageDraw.Draw(g)
    c = n * m / 2
    for i in range(16):
        a, r = i * math.tau / 16, c * (0.98 if i % 2 else 0.78)
        d.polygon([(c, c)] + [(c + r * math.cos(a + s), c + r * math.sin(a + s)) for s in (-0.085, 0.085)], fill=235)
    g = g.resize((n, n), Image.Resampling.LANCZOS)
    im = Image.new("RGBA", (n, n), (255, 255, 255, 255))
    alfa = Image.new("L", (n, n))
    for y in range(n):
        for x in range(n):
            q = math.hypot(x - n / 2 + 0.5, y - n / 2 + 0.5) / (n / 2)
            alfa.putpixel((x, y), round(max(g.getpixel((x, y)), 200 if q < 0.55 else 0) * max(0, 1 - q) ** 0.8))
    im.putalpha(alfa)
    return im


def bombillas():
    """Una bombilla arriba y otra abajo de la tira, blancas para teñirlas desde el juego."""
    w, h, m = 48, 256, 4
    a = Image.new("L", (w * m, h * m))
    d = ImageDraw.Draw(a)
    for y in (24, h - 24):
        d.ellipse([v * m for v in (8, y - 16, 40, y + 16)], fill=110)
    a = a.filter(ImageFilter.GaussianBlur(5 * m))
    d = ImageDraw.Draw(a)
    for y in (24, h - 24):
        d.ellipse([v * m for v in (14, y - 10, 34, y + 10)], fill=255)
    im = Image.new("RGBA", (w, h), (255, 255, 255, 255))
    im.putalpha(a.resize((w, h), Image.Resampling.LANCZOS))
    return im


def main():
    texturas = AQUI / "textures/font"
    texturas.mkdir(parents=True, exist_ok=True)
    (AQUI / "font").mkdir(exist_ok=True)
    proveedores, mapa, muestras = [], {}, []

    def letra(nombre, im, alto, subida, n):
        # El juego recorta las columnas vacías al medir la letra: una esquina casi invisible conserva el centrado.
        if im.getpixel((im.width - 1, im.height - 1))[3] == 0:
            im.putpixel((im.width - 1, im.height - 1), (255, 255, 255, 1))
        im.quantize(255, method=Image.Quantize.FASTOCTREE).convert("RGBA").save(texturas / f"{nombre}.png", optimize=True)
        proveedores.append({"type": "bitmap", "file": f"calvomatica:font/{nombre}.png", "height": alto, "ascent": subida, "chars": [chr(0xE100 + n)]})
        return chr(0xE100 + n)

    letra("marco", marco(), 27, 14, 0)
    letra("destello", destello(), 32, 16, 1)
    letra("bombillas", bombillas(), 26, 13, 2)
    for n, (rareza, nombre, clave) in enumerate(premios(), 3):
        im = tarjeta(rareza, nombre, clave)
        muestras.append(im)
        dato = {"letra": letra(f"tarjeta_{n - 2:02d}", im, 20, 11, n)}
        if isinstance(DIBUJOS.get(nombre), str):
            dato["icono"] = DIBUJOS[nombre]
        elif not clave and nombre not in DIBUJOS:
            raise SystemExit(f"Falta el dibujo de «{nombre}» en DIBUJOS")
        mapa[nombre] = dato
    # Retrocesos para poner el icono del juego encima de la tarjeta.
    proveedores.insert(0, {"type": "space", "advances": {"\ue0f0": -13, "\ue0f1": 5}})
    (AQUI / "font/tarjetas.json").write_text(json.dumps({"providers": proveedores}, indent=1) + "\n")
    (RES / "calvoscraft/tarjetas.json").write_text(json.dumps(mapa, indent=1, ensure_ascii=False) + "\n")
    if len(sys.argv) > 2:
        hoja = Image.new("RGB", (8 * 136 + 8, math.ceil(len(muestras) / 8) * 168 + 232), (70, 96, 130))
        for i, im in enumerate(muestras):
            hoja.paste(im, (8 + i % 8 * 136, 8 + i // 8 * 168), im)
        for x, im in ((8, marco()), (200, destello())):
            hoja.paste(im, (x, hoja.height - 260 if im.height > 220 else hoja.height - 224), im)
        hoja.save(sys.argv[2])
    print(len(muestras), "tarjetas")


if __name__ == "__main__":
    main()
