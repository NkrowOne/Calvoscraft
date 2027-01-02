#!/usr/bin/env python3
"""El chat de voz y las recetas de JEI, en azul marino: ventanas, casillas, botones e iconos.

Las ventanas y los iconos se dibujan aquí desde cero. De JEI, cuya licencia (MIT) lo permite, se repintan además sus figuras pequeñas:
flechas, llamas y el soporte para pociones. Repetirlo si JEI cambia de dibujos. Hace falta su archivo:
    python3 herramientas/generar_aspecto_mods.py jei-26.3-fabric-31.24.0.132.jar
Si se añade una ruta .png, guarda en ella una hoja con el resultado.
"""
import io
import json
import math
import sys
import zipfile

from PIL import Image, ImageChops, ImageDraw, ImageFilter

from generar_contenedores import ARTE, AZUL, AZUL2, CASILLA, CHAPA, HONDO, LINEA, PANEL as FONDO, TARJETA as RECUADRO
from generar_menu_ivy import BLANCO, ORO, TINTA
from generar_recursos import E, RES, guardar, nueve, panel
from generar_ventanas_mods import tinte

CONTORNO = tinte(ARTE, 0)
SUAVE, ROJO, VERDE = (164, 186, 228), (255, 88, 88), (88, 214, 132)


def opaco(c, a=255):
    return (*c, a)


def letra(c):
    """El color como lo escribe JEI."""
    return "0xFF%02X%02X%02X" % tuple(c)


# ---- Las figuras, en una cuadrícula de 16 y dibujadas mucho más grandes ----

class Figura:
    """Un icono de 16 puntos: se pinta a 32 veces y se reduce a 4."""
    G = 32

    def __init__(self, ancho=16):
        self.img = Image.new("RGBA", (ancho * self.G, 16 * self.G))

    def forma(self, dibuja, color):
        m = Image.new("L", self.img.size)
        dibuja(ImageDraw.Draw(m), lambda *v: [x * self.G for x in v])
        self.img.paste(opaco(color), (0, 0), m)
        return self

    def caja(self, x, y, x2, y2, r, color):
        return self.forma(lambda d, g: d.rounded_rectangle(g(x, y, x2, y2), r * self.G, fill=255), color)

    def disco(self, x, y, r, color):
        return self.forma(lambda d, g: d.ellipse(g(x - r, y - r, x + r, y + r), fill=255), color)

    def poligono(self, puntos, color):
        return self.forma(lambda d, g: d.polygon(g(*[v for p in puntos for v in p]), fill=255), color)

    def trazo(self, puntos, grueso, color):
        def dibuja(d, g):
            pp = [(x * self.G, y * self.G) for x, y in puntos]
            d.line(pp, fill=255, width=round(grueso * self.G), joint="curve")
            for x, y in pp:
                r = grueso * self.G / 2
                d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        return self.forma(dibuja, color)

    def arco(self, x, y, r, desde, hasta, grueso, color):
        n = 24
        return self.trazo([(x + r * math.cos(math.radians(desde + (hasta - desde) * i / n)), y + r * math.sin(math.radians(desde + (hasta - desde) * i / n))) for i in range(n + 1)], grueso, color)

    def tachado(self, x=0.0):
        """La raya roja de «desactivado», separada de la figura por un filo transparente."""
        m = Image.new("L", self.img.size)
        ImageDraw.Draw(m).line([v * self.G for v in (x + 2.6, 13.6, x + 13.4, 2.4)], fill=255, width=round(3.6 * self.G))
        self.img.putalpha(ImageChops.subtract(self.img.getchannel("A"), m))
        return self.trazo([(x + 2.6, 13.6), (x + 13.4, 2.4)], 1.7, ROJO)

    def contorno(self, grueso=.8, color=(6, 14, 34), fuerza=.85):
        """Un filo oscuro alrededor, para lo que se ve encima del mundo."""
        a = self.img.getchannel("A").resize((self.img.width // 4, self.img.height // 4), Image.Resampling.LANCZOS)
        g = a.filter(ImageFilter.MaxFilter(2 * round(grueso * self.G / 4) + 1)).filter(ImageFilter.GaussianBlur(self.G / 32)).resize(self.img.size, Image.Resampling.BICUBIC)
        fondo = Image.new("RGBA", self.img.size, opaco(color))
        fondo.putalpha(g.point(lambda v: round(v * fuerza)))
        fondo.alpha_composite(self.img)
        self.img = fondo
        return self

    def hecho(self, lado=16):
        return self.img.resize((self.img.width * E // self.G * lado // 16, 16 * E * lado // 16), Image.Resampling.LANCZOS)


def microfono(f, x=0.0, color=BLANCO, k=1.0):
    def p(a, b):
        return x + 8 + (a - 8) * k, 8 + (b - 8) * k
    f.caja(*p(5.7, 1.4), *p(10.3, 9.3), 2.3 * k, color)
    f.arco(*p(8, 7), 4.4 * k, 0, 180, 1.35 * k, color)
    f.trazo([p(8, 11.6), p(8, 14)], 1.35 * k, color)
    return f.trazo([p(5.6, 14.2), p(10.4, 14.2)], 1.35 * k, color)


def altavoz(f, x=0.0, color=BLANCO, ondas=2, corre=0.0):
    x += corre
    f.poligono([(x + 1.4, 5.8), (x + 4.2, 5.8), (x + 8, 2.4), (x + 8, 13.6), (x + 4.2, 10.2), (x + 1.4, 10.2)], color)
    f.trazo([(x + 1.9, 6.3), (x + 1.9, 9.7)], 1, color)
    for i in range(ondas):
        f.arco(x + 7.2, 8, 3.4 + 3 * i, -42, 42, 1.4, color)
    return f


def persona(f, x, y, k, color):
    f.disco(x, y, 2.5 * k, color)
    return f.forma(lambda d, g: (d.pieslice(g(x - 4.4 * k, y + 3.4 * k, x + 4.4 * k, y + 12.2 * k), 180, 360, fill=255)), color)


def grupo(f, x=0.0):
    persona(f, x + 11, 5, .92, SUAVE)
    m = Image.new("L", f.img.size)
    d = ImageDraw.Draw(m)
    for r in ([x + 5.6 - 3.5, 6.2 - 3.5, x + 5.6 + 3.5, 6.2 + 3.5], [x + .1, 9.0, x + 11.1, 20]):
        d.ellipse([v * f.G for v in r], fill=255)
    f.img.putalpha(ImageChops.subtract(f.img.getchannel("A"), m))
    return persona(f, x + 5.6, 6.2, 1.05, BLANCO)


def ojo(f, x=0.0):
    n = 24
    arriba = [(x + 1.2 + 13.6 * i / n, 8 - 4.6 * math.sin(math.pi * i / n)) for i in range(n + 1)]
    abajo = [(x + 14.8 - 13.6 * i / n, 8 + 4.6 * math.sin(math.pi * i / n)) for i in range(n + 1)]
    f.poligono(arriba + abajo, BLANCO)
    f.disco(x + 8, 8, 2.7, (24, 78, 148))
    return f.disco(x + 9, 7, .9, BLANCO)


def candado(f):
    f.arco(6, 5, 2.7, 180, 360, 1.5, BLANCO)
    f.trazo([(3.3, 5), (3.3, 7)], 1.5, BLANCO)
    f.trazo([(8.7, 5), (8.7, 7)], 1.5, BLANCO)
    f.caja(1.4, 5.8, 10.6, 12, 1.4, ORO)
    return f.trazo([(6, 8.2), (6, 9.6)], 1.4, TINTA)


def iconos():
    voz = RES / "voicechat/textures/icons"
    # Los de los botones: sin contorno, porque van sobre azul. Los que cambian llevan los dos dibujos, uno al lado del otro.
    f = Figura()
    for y, x in ((3.6, 10.6), (8, 5), (12.4, 9)):
        f.trazo([(2, y), (14, y)], 1.3, SUAVE).disco(x, y, 1.9, BLANCO)
    guardar(f.hecho(), voz / "adjust_volumes.png")
    guardar(altavoz(Figura()).hecho(), voz / "test_speaker.png")
    guardar(grupo(Figura()).hecho(), voz / "invite_button.png")
    f = Figura()
    f.trazo([(7.6, 2), (2.6, 2), (2.6, 14), (7.6, 14)], 1.5, BLANCO).trazo([(6.4, 8), (13, 8)], 1.6, ROJO).trazo([(10.2, 5), (13.4, 8), (10.2, 11)], 1.6, ROJO)
    guardar(f.hecho(), voz / "leave.png")
    guardar(candado(Figura()).hecho(), voz / "lock.png")

    def pareja(nombre, uno, otro):
        doble = Image.new("RGBA", (32 * E, 32 * E))
        doble.paste(uno.hecho(), (0, 0))
        doble.paste(otro.hecho(), (16 * E, 0))
        guardar(doble, voz / f"{nombre}.png")

    pareja("microphone_button", microfono(Figura()), microfono(Figura()).tachado())
    pareja("speaker_button", altavoz(Figura()), altavoz(Figura()).tachado())
    pareja("hide_button", ojo(Figura()), ojo(Figura()).tachado())
    pareja("group_hud_button", grupo(Figura()).tachado(), grupo(Figura()))
    pareja("record_button", Figura().disco(8, 8, 6, BLANCO).disco(8, 8, 4.7, (30, 74, 134)).disco(8, 8, 3.4, SUAVE), Figura().disco(8, 8, 6, BLANCO).disco(8, 8, 4.7, (30, 74, 134)).disco(8, 8, 3.8, ROJO))
    # Los que se ven encima del mundo o de una cara, con su filo oscuro.
    guardar(microfono(Figura()).contorno().hecho(), voz / "microphone.png")
    guardar(microfono(Figura()).tachado().contorno().hecho(), voz / "microphone_off.png")
    guardar(microfono(Figura(), color=SUAVE, k=.78).contorno().hecho(), voz / "microphone_whisper.png")
    guardar(altavoz(Figura()).contorno().hecho(), voz / "speaker.png")
    guardar(altavoz(Figura()).tachado().contorno().hecho(), voz / "speaker_off.png")
    guardar(altavoz(Figura(), color=SUAVE, ondas=1, corre=1.6).contorno().hecho(), voz / "speaker_whisper.png")
    guardar(grupo(Figura()).contorno().hecho(), voz / "group.png")
    f = Figura()
    f.caja(4.2, 5.6, 11.8, 9.4, .8, BLANCO).forma(lambda d, g: d.pieslice(g(4.2, 5.2, 11.8, 12.8), 0, 180, fill=255), BLANCO)
    f.trazo([(6, 5.6), (6, 2.4)], 1.4, BLANCO).trazo([(10, 5.6), (10, 2.4)], 1.4, BLANCO).trazo([(8, 12.6), (8, 14.6)], 1.4, BLANCO)
    guardar(f.tachado().contorno().hecho(), voz / "disconnected.png")
    f = Figura().poligono([(3.2, 6), (6.2, 6), (12.4, 2.6), (12.4, 12.4), (6.2, 9.4), (3.2, 9.4)], BLANCO).trazo([(5, 9.4), (6, 13)], 1.8, BLANCO)
    guardar(f.contorno().hecho(), voz / "other_volume.png")
    f = Figura().disco(11, 11, 3.8, VERDE).trazo([(9.3, 11.2), (10.5, 12.4), (12.8, 9.7)], 1.1, (255, 255, 255))
    guardar(f.contorno(.4).hecho(), voz / "device_selected.png")
    chico = altavoz(Figura()).tachado().contorno(1.3).hecho(8)
    f = Image.new("RGBA", (16 * E, 16 * E))
    f.paste(chico, (8 * E, 8 * E))
    guardar(f, voz / "speaker_small_off.png")


# ---- Las ventanas ----

def ventana(w, h, radio=7, cabecera=0, fondo=FONDO):
    """El marco de las ventanas: contorno oscuro, una línea azul y el fondo. Con cabecera, su franja azul, donde va el título."""
    img = panel(w, h, *[opaco(CONTORNO)] * 3, 1, radio)
    img.alpha_composite(panel(w - 2, h - 2, *[opaco(fondo)] * 2, opaco(LINEA), .8, radio - 1), (E, E))
    if cabecera:
        franja = panel(w - 4, 2 * cabecera, *[opaco(AZUL)] * 3, 1, radio - 2).crop((0, 0, (w - 4) * E, (cabecera - 2) * E))
        for y in range(franja.height):
            t = y / (franja.height - 1)
            tono = Image.new("RGBA", (franja.width, 1), opaco(tuple(round(a + (b - a) * t) for a, b in zip(AZUL, AZUL2))))
            franja.paste(tono, (0, y), franja.crop((0, y, franja.width, y + 1)).getchannel("A"))
        img.alpha_composite(franja, (2 * E, 2 * E))
        ImageDraw.Draw(img).rectangle((2 * E, cabecera * E - 3, (w - 2) * E - 1, cabecera * E - 1), fill=opaco(CONTORNO))
    return img


def voz():
    """El mod recorta las ventanas con lista por filas: la cabecera, una fila que se repite y el pie. Por eso el fondo es liso."""
    base = RES / "voicechat/textures/gui"
    for nombre, w, h in (("gui_voicechat", 195, 76), ("gui_create_group", 195, 124), ("gui_enter_password", 195, 74), ("gui_voicechat_settings", 248, 198)):
        lienzo = Image.new("RGBA", (256 * E, 256 * E))
        lienzo.paste(ventana(w, h, cabecera=18), (0, 0))
        guardar(lienzo, base / f"{nombre}.png")
    lupa = Figura().forma(lambda d, g: d.ellipse(g(3.4, .8, 14.8, 12.2), fill=255), SUAVE).disco(9.1, 6.5, 3.7, HONDO).trazo([(5.2, 10.4), (2, 13.8)], 2.2, SUAVE)
    for nombre, pie in (("gui_group", 32), ("gui_join_group", 32), ("gui_audio_devices", 32), ("gui_volumes", 8)):
        caja = ventana(236, 34 + pie, cabecera=15)
        ImageDraw.Draw(caja).rectangle((7 * E, 15 * E, 229 * E - 1, 35 * E - 1), fill=opaco(RECUADRO))
        lienzo = Image.new("RGBA", (256 * E, 256 * E))
        lienzo.paste(caja, (0, 0))
        # La lupa de la casilla de búsqueda, a la derecha de la ventana en el mismo dibujo.
        lienzo.paste(lupa.hecho(12), (236 * E, 0))
        guardar(lienzo, base / f"{nombre}.png")


#: De qué gris de serie a qué azul, para repintar. Entre dos, se mezclan.
FIGURA = ((0, CONTORNO), (55, tinte(ARTE, 0x37)), (139, tinte(ARTE, 0xC6)), (255, BLANCO))
SOPORTE = ((0, CONTORNO), (55, LINEA), (139, CASILLA), (198, FONDO), (255, SUAVE))


def repinta(img, tabla):
    """Pasa los grises de un dibujo al azul marino y conserva los demás colores y la transparencia."""
    img = img.convert("RGBA")
    sale = []
    for r, g, b, a in img.get_flattened_data():
        if max(r, g, b) - min(r, g, b) <= 24:
            v = (r + g + b) / 3
            for (de, uno), (hasta, otro) in zip(tabla, tabla[1:]):
                if v <= hasta:
                    t = (v - de) / (hasta - de)
                    r, g, b = (round(p + (q - p) * t) for p, q in zip(uno, otro))
                    break
        sale.append((r, g, b, a))
    img.putdata(sale)
    return img


#: Nueve objetos en su cuadrícula, con los azules de los otros dos botones de JEI. Por la llave inglesa de sus ajustes, que aquí no abren nada: es el botón que vuelve a mostrar la lista.
OBJETOS = [[0 if x % 5 == 0 or y % 5 == 0 else 1 if y % 5 == 1 else 3 if y % 5 == 4 else 2 for x in range(16)] for y in range(16)]


def lista():
    img = Image.new("RGBA", (16, 16))
    img.putdata([opaco(((17, 31, 61), (182, 206, 243), (146, 173, 219), (73, 100, 156))[c]) for fila in OBJETOS for c in fila])
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        img.putpixel((x, y), (17, 31, 61, 0))
    return img


def jei(jar):
    suyo, base = "assets/jei/textures/gui/sprites/", RES / "jei/textures/gui/sprites"
    with zipfile.ZipFile(jar) as z:
        def lee(n):
            return Image.open(io.BytesIO(z.read(suyo + n + ".png"))).convert("RGBA")

        for n in ("gui_background_v2", "ingredient_list_background_v2", "bookmark_list_background_v2", "recipe_preview_background_v2"):
            nueve(ventana(64, 64), base / f"{n}.png", 64, 64, 8)
        nueve(panel(64, 64, *[opaco(RECUADRO)] * 2, opaco(LINEA), .8, 4), base / "single_recipe_background_v2.png", 64, 64, 6)
        nueve(panel(64, 64, (13, 32, 66, 250), (8, 20, 44, 250), (63, 150, 232, 255), 1, 4), base / "interactive_ingredient_tooltip_background.png", 64, 64, 6)
        for n, lado in (("slot", 18), ("output_slot", 26)):
            guardar(casilla(lado), base / f"{n}.png")
        for n in ("ingredient_list_slot_background_v2", "bookmark_list_slot_background_v2", "recipe_catalyst_slot_background_v2"):
            nueve(casilla(18), base / f"{n}.png", 18, 18, 4)
        for n, *estilo in (
            ("button_enabled_v2", (30, 74, 134, 255), (17, 45, 90, 255), (63, 150, 232, 255), 1, 5),
            ("button_highlight_v2", (62, 146, 228, 255), (34, 100, 180, 255), (190, 244, 255, 255), 1.25, 5),
            ("button_disabled_v2", (24, 34, 54, 235), (18, 26, 44, 235), (52, 68, 98, 255), 1, 5),
            ("button_pressed_v2", (12, 32, 66, 255), (20, 52, 100, 255), (110, 190, 255, 255), 1, 5),
            ("button_pressed_highlight_v2", (24, 60, 112, 255), (38, 92, 164, 255), (190, 244, 255, 255), 1.25, 5),
            ("search_background_v2", (5, 11, 26, 235), (8, 18, 40, 235), (70, 104, 158, 255), 1, 4),
            ("completion_overlay_background", (5, 11, 26, 250), (8, 18, 40, 250), (70, 104, 158, 255), 1, 3),
        ):
            nueve(panel(20, 20, *estilo), base / f"{n}.png", 20, 20, 6)
        nueve(panel(14, 50, *[opaco(HONDO)] * 2, opaco(LINEA), .8, 3), base / "scrollbar_background_v2.png", 14, 50, 4)
        nueve(panel(12, 15, (74, 160, 240, 255), (36, 104, 188, 255), (150, 214, 255, 255), .75, 3), base / "scrollbar_marker_v2.png", 12, 15, 4)
        # Las pestañas, abiertas por el lado que toca la ventana. La elegida, dorada, como en los demás menús.
        for n, *estilo in (("tab_selected", (255, 220, 124), (242, 174, 56), (255, 237, 180)), ("tab_unselected", tinte(CHAPA, 0xC6), FONDO, LINEA)):
            guardar(panel(24, 32, *map(opaco, estilo), 1, 5).crop((0, 0, 24 * E, 24 * E)), base / f"{n}.png")
        for n in ("catalyst_tab_v2", "recipe_options_tab_v2"):
            datos = json.loads(z.read(suyo + n + ".png.mcmeta"))["gui"]["scaling"]
            nueve(ventana(datos["width"] + 8, datos["height"]).crop((0, 0, datos["width"] * E, datos["height"] * E)), base / f"{n}.png", datos["width"], datos["height"], datos["border"])
        guardar(repinta(lee("brewing_stand_background_v2"), SOPORTE), base / "brewing_stand_background_v2.png")
        for n in ("recipe_arrow", "recipe_plus_sign", "flame_empty", "icons/flame_empty", "icons/shapeless_icon_v2", "icons/bookmark_button_disabled", "icons/bookmark_button_enabled",
                  "icons/history_button_disabled", "icons/history_button_enabled"):
            if suyo + n + ".png" in z.namelist():
                guardar(repinta(lee(n), FIGURA), base / f"{n}.png")
        guardar(lista(), base / "icons/config_button.png")
        for n in ("icons/bookmarks_first", "icons/craftable_first"):
            figura = lee(n)
            claro = Image.new("RGBA", figura.size, opaco(BLANCO))
            claro.putalpha(figura.getchannel("A"))
            guardar(claro, base / f"{n}.png")
    claro, gris = "0xFFF4F7FF", "0xFFC2D0EC"
    (RES / "jei/gui").mkdir(parents=True, exist_ok=True)
    (RES / "jei/gui/colors.json").write_text(json.dumps({
        "recipeTextWidgetText": claro, "recipeScrollBoxText": claro, "recipeBrewingStepsText": gris, "recipeCompostingChanceText": gris, "recipeCookingExperienceText": gris,
        "recipeCookingTimeText": gris, "recipeFuelSmeltCountText": gris, "tagInformationText": claro, "tagInformationIdentifierText": gris, "lookupHistoryLine": letra(LINEA),
        "pageNavigationBackground": letra(AZUL2),
    }, indent=2) + "\n")


def casilla(lado):
    """Redonda, sin bisel y con un punto de separación, como en los cofres."""
    img = Image.new("RGBA", (lado * E, lado * E), opaco(RECUADRO))
    img.alpha_composite(panel(lado - 2, lado - 2, *[opaco(CASILLA)] * 3, 1, 2), (E, E))
    return img


def hoja(ruta):
    lienzo = Image.new("RGBA", (1600, 1500), (70, 84, 60, 255))
    x = y = alto = 0
    for f in sorted([*(RES / "voicechat/textures").rglob("*.png"), *(RES / "jei/textures").rglob("*.png")]):
        img = Image.open(f).convert("RGBA")
        img = img.crop(img.getbbox())
        if img.width > 400:
            img = img.resize((img.width // 2, img.height // 2), Image.Resampling.LANCZOS)
        if x + img.width > 1600:
            x, y, alto = 0, y + alto + 6, 0
        lienzo.alpha_composite(img, (x, y))
        x, alto = x + img.width + 8, max(alto, img.height)
    lienzo.save(ruta)


if __name__ == "__main__":
    iconos()
    voz()
    jei(next(a for a in sys.argv[1:] if a.endswith(".jar")))
    for a in sys.argv[1:]:
        if a.endswith(".png"):
            hoja(a)
