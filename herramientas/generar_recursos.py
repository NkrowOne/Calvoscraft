#!/usr/bin/env python3
"""Genera las texturas de CalvosCraft a partir de assets/calvoscraft-logo.png.

Deja en el mod los glifos del logo, el logo del menú principal, el icono y la skin de Ivy,
y en assets/ el icono de la lista de servidores.
"""
import json
import math
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFilter

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets"
LETRERO = 200  # «Descargar CalvosCraft Launcher»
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
    # Firma de los mensajes del servidor: solo la corona, para que acompañe al texto sin tapar.
    w, h = LOGO.size
    corona = LOGO.crop((int(w * 0.41), 0, int(w * 0.575), int(h * 0.345)))
    corona = corona.crop(corona.getbbox())
    guardar(corona.resize((round(corona.width * 36 / corona.height), 36), Image.Resampling.LANCZOS), RES / "calvoscraft/textures/font/badge.png")
    # La corona que va posada en el botón del launcher. Mide 16 puntos y lleva hueco debajo, porque un glifo no puede subir más que su propia altura.
    corona = corona.crop(corona.getchannel("A").point(lambda a: 255 * (a > 100)).getbbox())
    ancho = 2 * round(corona.width * 8 / corona.height)
    posada = Image.new("RGBA", (ancho * 4, 28 * 4))
    posada.paste(corona.resize((ancho * 4, 16 * 4), Image.Resampling.LANCZOS))
    guardar(posada, RES / "calvoscraft/textures/font/crown.png")
    # Se dibuja después del texto del botón: vuelve atrás hasta el centro y, tras la corona, al final. LETRERO es lo que mide ese texto en negrita.
    vuelta = -(LETRERO + ancho) // 2
    fuente = {"providers": [
        {"type": "space", "advances": {"\ue003": -1, "\ue00c": vuelta, "\ue00e": -vuelta - ancho - 1, "\ue00f": -235, "\ue013": -36}},
        {"type": "bitmap", "file": "calvoscraft:font/halo.png", "ascent": 23, "height": 40, "chars": ["\ue010\ue011\ue012"]},
        {"type": "bitmap", "file": "calvoscraft:font/crown.png", "ascent": 28, "height": 28, "chars": ["\ue00d"]},
        {"type": "bitmap", "file": "calvoscraft:font/logo.png", "ascent": 28, "height": 48, "chars": ["\ue000\ue002"]},
        # El juego agranda los títulos cuatro veces: a esta altura el logo cabe entero en una ventana pequeña.
        {"type": "bitmap", "file": "calvoscraft:font/logo.png", "ascent": 14, "height": 14, "chars": ["\ue007\ue008"]},
        # Más pequeño para las ventanas de la cuenta, que llevan casillas y botones y necesitan aire.
        {"type": "bitmap", "file": "calvoscraft:font/logo.png", "ascent": 29, "height": 32, "chars": ["\ue009\ue00a"]},
        # La señal de peligro (generar_iconos_titulo.py).
        {"type": "bitmap", "file": "calvoscraft:font/alerta.png", "ascent": 46, "height": 64, "chars": ["\ue014"]},
        {"type": "bitmap", "file": "calvoscraft:font/badge.png", "ascent": 8, "height": 9, "chars": ["\ue001"]},
        {"type": "bitmap", "file": "calvoscraft:font/discord.png", "ascent": 8, "height": 9, "chars": ["\ue00b"]},
    ]}
    ruta = RES / "minecraft/font/default.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(fuente, indent=2) + "\n")
    # Quien no haya cargado los gráficos verá en su lugar el texto de reserva que manda el servidor.
    ruta = RES / "calvoscraft/lang/en_us.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps({
        "calvoscraft.logo": "\ue000\ue003\ue002", "calvoscraft.titulo": "\ue007\ue003\ue008", "calvoscraft.logo_menor": "\ue009\ue003\ue00a", "calvoscraft.alerta": "\ue014", "calvoscraft.insignia": "\ue001 ",
        "calvoscraft.corona": "\ue00f\ue010\ue003\ue011\ue003\ue012\ue013\ue00c\ue00d\ue00e",
        # La tecla de «Mi perfil», en Opciones > Controles.
        "key.category.calvoscraft.calvoscraft": "CalvosCraft", "key.calvoscraft.perfil": "Abrir mi perfil",
        "key.calvoscraft.aceptar": "Aceptar una petición", "key.calvoscraft.rechazar": "Rechazar una petición",
        # Cuando se acumulan varias cosas que aceptar, cada una enseña su tecla (cliente/Tarjetas.java).
        "key.calvoscraft.aceptar_2": "Aceptar la segunda, si hay varias", "key.calvoscraft.aceptar_3": "Aceptar la tercera, si hay varias",
        "key.calvoscraft.novedades": "Ver las novedades",
    }, indent=2) + "\n")


def brillo():
    """El resplandor que rodea el botón del launcher y los dos destellos de sus lados."""
    # 270×40 puntos, en tres piezas de 90, alrededor de un botón de 248×20. Va encima del botón, así que por dentro queda vacío.
    E = 2
    caja = (11 * E, 10 * E, 259 * E - 1, 30 * E - 1)
    forma = Image.new("L", (270 * E, 40 * E))
    ImageDraw.Draw(forma).rounded_rectangle(caja, 5 * E, fill=255)
    luz = forma.filter(ImageFilter.GaussianBlur(4 * E)).point(lambda a: round(min(1, a / 128) ** 1.3 * 120))
    luz = ImageChops.multiply(luz, ImageChops.invert(forma))
    halo = Image.new("RGBA", forma.size, (255, 196, 60, 0))
    halo.putalpha(luz)
    for x in (0, 180, 360):
        halo.paste(glifo(halo.crop((x, 0, x + 180, 80))), (x, 0))
    guardar(halo, RES / "calvoscraft/textures/font/halo.png")
    # Cada destello crece y se apaga; el resto del tiempo no se ve. El segundo va medio ciclo después.
    lado, pasos, encendidos = 32, 24, 9
    tira = []
    for n in range(pasos):
        f = math.sin(math.pi * (n + 1) / (encendidos + 1)) if n < encendidos else 0
        img = Image.new("RGBA", (lado, lado), (255, 226, 120, 0))
        for y in range(lado):
            for x in range(lado):
                dx, dy = abs(x - 15.5) / 15.5, abs(y - 15.5) / 15.5
                radio = 0.35 + 0.65 * f
                punta = (dx / radio) ** 0.55 + (dy / radio) ** 0.55
                a = f * max(0, min(1, (1.02 - punta) * 5))
                if a:
                    blanco = max(0, 1 - 2.2 * (dx + dy))
                    img.putpixel((x, y), (255, round(214 + 41 * blanco), round(90 + 150 * blanco), round(255 * a)))
        tira.append(img)
    for nombre, salto in (("destello_1", 0), ("destello_2", pasos // 2)):
        todo = Image.new("RGBA", (lado, lado * pasos))
        for n in range(pasos):
            todo.paste(tira[(n + salto) % pasos], (0, n * lado))
        ruta = RES / f"calvoscraft/textures/gui/sprites/{nombre}.png"
        guardar(todo, ruta)
        ruta.with_name(ruta.name + ".mcmeta").write_text(json.dumps({"animation": {"frametime": 3, "interpolate": True}}) + "\n")


def menu():
    """El menú dibuja 256×44 de una textura 256×64: se usa a 4× para que se vea nítido."""
    lienzo = Image.new("RGBA", (1024, 256))
    logo = a_ancho(800)
    lienzo.alpha_composite(logo, ((1024 - logo.width) // 2, 0))
    guardar(lienzo, RES / "minecraft/textures/gui/title/minecraft.png")
    # Suave al reducirse: el menú principal (InicioPropio) lo dibuja del mismo tamaño con cualquier escala de la interfaz.
    (RES / "minecraft/textures/gui/title/minecraft.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}')
    guardar(lienzo, RES / "minecraft/textures/gui/title/minceraft.png")
    guardar(Image.new("RGBA", (128, 16)), RES / "minecraft/textures/gui/title/edition.png")
    (RES / "minecraft/texts").mkdir(parents=True, exist_ok=True)
    frases = [
        "¡Ivy te espera en la plaza!", "¡Vincula tu Discord con /discord!", "¡La aventura empieza tras la muralla!", "¡Con mercado propio!",
        "¡Tu parcela es gratuita!", "¡Tus misiones, con la tecla C!", "¡Pide una pizza con /comida!", "¡Los sábados, a por el Rey Creeper!",
        "¡La noria tiene las mejores vistas!", "¡Tu tumba guarda tus objetos!", "¡La ruleta no tiene memoria!", "¡Sin pelo, pero con parcela!",
        "¡Aquí el casco nunca despeina!", "¡Menos champú, más diamantes!", "calvos.gg",
    ]
    (RES / "minecraft/texts/splashes.txt").write_text("\n".join(frases) + "\n")


E = 4  # los dibujos de los botones van a cuatro veces su tamaño, para que se vean finos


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


def nueve(img, ruta, ancho, alto, borde):
    """Guarda la textura con el corte en nueve que la estira sin deformar las esquinas."""
    guardar(img, ruta)
    ruta.with_name(ruta.name + ".mcmeta").write_text(
        json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": ancho, "height": alto, "border": borde, "stretch_inner": True}}}) + "\n")


def botones():
    """Botones y casillas con los colores de la casa: esquinas redondas, dibujados a 4× para que se vean finos.

    Son estrechos y se estiran: el atlas del juego pierde sin avisar las texturas muy anchas.
    """
    base = RES / "minecraft/textures/gui/sprites/widget"
    for nombre, *estilo in (
        ("button", (30, 74, 134, 240), (17, 45, 90, 240), (63, 150, 232, 255), 1, 5),
        ("button_highlighted", (62, 146, 228, 250), (34, 100, 180, 250), (190, 244, 255, 255), 1.25, 5),
        ("button_disabled", (24, 34, 54, 215), (18, 26, 44, 215), (52, 68, 98, 255), 1, 5),
        ("text_field", (5, 11, 26, 235), (8, 18, 40, 235), (70, 104, 158, 255), 1, 4),
        ("text_field_highlighted", (6, 14, 32, 245), (10, 24, 52, 245), (108, 234, 255, 255), 1.25, 4),
    ):
        # Los botones llevan un punto transparente a cada lado: así, uno de dos puntos de ancho es invisible y sirve de separación (ver Ventanas.bienvenida).
        margen = 1 if nombre.startswith("button") else 0
        img = Image.new("RGBA", (40 * E, 20 * E))
        img.paste(panel(40 - 2 * margen, 20, *estilo), (margen * E, 0))
        nueve(img, base / f"{nombre}.png", 40, 20, 6 + margen)
    # El botón elegido entre varios: las pestañas y las calidades del menú de gráficos (GraficosPropios.java).
    for nombre, *estilo in (
        ("boton_elegido", (255, 220, 124, 255), (242, 174, 56, 255), (255, 237, 180, 255), 1, 5),
        ("boton_elegido_encima", (255, 232, 160, 255), (250, 194, 88, 255), (255, 255, 255, 255), 1.25, 5),
    ):
        img = Image.new("RGBA", (40 * E, 20 * E))
        img.paste(panel(38, 20, *estilo), (E, 0))
        nueve(img, RES / f"calvoscraft/textures/gui/sprites/{nombre}.png", 40, 20, 7)
    # Las barras deslizantes: la guía, hundida como una casilla de texto, y el tirador, claro para que se vea dónde está.
    for nombre, *estilo in (
        ("slider", (8, 20, 46, 240), (13, 32, 68, 240), (63, 150, 232, 255), 1, 5),
        ("slider_highlighted", (12, 28, 62, 250), (18, 44, 92, 250), (190, 244, 255, 255), 1.25, 5),
    ):
        img = Image.new("RGBA", (40 * E, 20 * E))
        img.paste(panel(38, 20, *estilo), (E, 0))
        nueve(img, base / f"{nombre}.png", 40, 20, 7)
    for nombre, *estilo in (
        ("slider_handle", (74, 160, 240, 255), (36, 104, 188, 255), (150, 214, 255, 255), 0.75, 3),
        ("slider_handle_highlighted", (120, 200, 255, 255), (58, 140, 226, 255), (232, 250, 255, 255), 1, 3),
    ):
        img = Image.new("RGBA", (8 * E, 20 * E))
        img.paste(panel(6, 20, *estilo), (E, 0))
        nueve(img, base / f"{nombre}.png", 8, 20, {"left": 3, "top": 4, "right": 3, "bottom": 4})
    # Las casillas de sí o no. Marcadas, llevan un visto.
    for nombre, marcada, *estilo in (
        ("checkbox", False, (8, 20, 46, 240), (13, 32, 68, 240), (63, 150, 232, 255), 1, 4),
        ("checkbox_highlighted", False, (12, 28, 62, 250), (18, 44, 92, 250), (190, 244, 255, 255), 1.25, 4),
        ("checkbox_selected", True, (46, 118, 200, 255), (26, 80, 150, 255), (110, 190, 255, 255), 1, 4),
        ("checkbox_selected_highlighted", True, (72, 158, 238, 255), (40, 108, 192, 255), (190, 244, 255, 255), 1.25, 4),
    ):
        img = panel(20, 20, *estilo)
        if marcada:
            g = Image.new("L", (img.width * 4, img.height * 4))
            puntos = [(x * E * 4, y * E * 4) for x, y in ((5.6, 10.4), (8.8, 13.6), (14.6, 6.8))]
            ImageDraw.Draw(g).line(puntos, fill=255, width=round(2.4 * E * 4), joint="curve")
            for x, y in (puntos[0], puntos[-1]):
                r = 1.2 * E * 4
                ImageDraw.Draw(g).ellipse((x - r, y - r, x + r, y + r), fill=255)
            img.paste((255, 255, 255, 255), (0, 0), g.resize(img.size, Image.Resampling.LANCZOS))
        guardar(img, base / f"{nombre}.png")
    # Las pestañas de crear un mundo: redondas por arriba y unidas a la ventana por abajo.
    for nombre, sube, *estilo in (
        ("tab", 4, (18, 40, 78, 235), (12, 28, 58, 235), (52, 84, 134, 255), 1, 5),
        ("tab_highlighted", 4, (40, 96, 168, 245), (24, 66, 124, 245), (190, 244, 255, 255), 1.25, 5),
        ("tab_selected", 0, (30, 74, 134, 245), (17, 45, 90, 245), (63, 150, 232, 255), 1, 5),
        ("tab_selected_highlighted", 0, (46, 112, 190, 250), (24, 66, 124, 250), (190, 244, 255, 255), 1.25, 5),
    ):
        img = Image.new("RGBA", (40 * E, 24 * E))
        img.paste(panel(38, 32, *estilo), (E, sube * E))
        nueve(img, base / f"{nombre}.png", 40, 24, {"left": 7, "top": 10, "right": 7, "bottom": 0})
    # La explicación que sale junto al ratón: el mismo azul marino, en vez del morado de serie. El juego la dibuja en dos capas; el color va en la primera.
    base = RES / "minecraft/textures/gui/sprites/tooltip"
    img = Image.new("RGBA", (40 * E, 40 * E))
    img.paste(panel(24, 24, (13, 32, 66, 246), (8, 20, 44, 246), (63, 150, 232, 255), 1, 4), (8 * E, 8 * E))
    nueve(img, base / "background.png", 40, 40, 14)
    nueve(Image.new("RGBA", (40, 40)), base / "frame.png", 40, 40, 14)
    # Al pasar por encima de una casilla: un brillo suave en vez del recuadro gris de serie.
    base = RES / "minecraft/textures/gui/sprites/container"
    guardar(panel(24, 24, (0, 0, 0, 0), (0, 0, 0, 0), (0, 0, 0, 0), 1, 4), base / "slot_highlight_back.png")
    brillo = Image.new("RGBA", (96, 96), (255, 255, 255, 0))
    brillo.putalpha(Image.radial_gradient("L").resize((96, 96)).point(lambda d: round(max(0, 1 - d / 150) ** 0.7 * 105)))
    guardar(brillo, base / "slot_highlight_front.png")
    # Avisos del sistema de Minecraft: solo la letra. Con el recuadro, el de los mensajes no verificados se quedaría en una caja vacía.
    guardar(Image.new("RGBA", (16, 16)), RES / "minecraft/textures/gui/sprites/toast/system.png")
    # El juego escribe «Inventario» en gris oscuro encima de cualquier cofre, y en los menús propios no se lee: fuera, que sobra.
    for idioma in ("es_es", "es_mx", "es_ar", "es_cl", "es_ec", "es_uy", "es_ve", "ca_es", "val_es", "gl_es", "eu_es", "ast_es", "en_us", "en_gb", "pt_br", "pt_pt"):
        ruta = RES / f"minecraft/lang/{idioma}.json"
        ruta.parent.mkdir(parents=True, exist_ok=True)
        textos = {"container.inventory": ""}
        # El aviso de «mensajes no verificados» sale siempre que se admite gente sin cuenta oficial. La web ya lo cuenta; aquí sobra.
        textos["multiplayer.unsecureserver.toast.title"] = textos["multiplayer.unsecureserver.toast"] = ""
        # «Opciones del mundo...» no cabe en su botón del menú de Escape.
        if idioma.startswith("es_"):
            textos["options.worldOptions.button"] = "Mundo..."
        ruta.write_text(json.dumps(textos, indent=2, ensure_ascii=False) + "\n")
    # Velo que se pone sobre el mundo detrás de cada ventana, y el de las listas largas. Los mismos, en los menús de antes de entrar.
    raya = Image.new("RGBA", (32, 2), (63, 150, 232, 90))
    for donde in ("inworld_", ""):
        guardar(Image.new("RGBA", (16, 16), (6, 14, 34, 150)), RES / f"minecraft/textures/gui/{donde}menu_background.png")
        guardar(Image.new("RGBA", (16, 16), (6, 14, 34, 110)), RES / f"minecraft/textures/gui/{donde}menu_list_background.png")
        for n in ("header", "footer"):
            guardar(raya, RES / f"minecraft/textures/gui/{donde}{n}_separator.png")
    guardar(Image.new("RGBA", (16, 16), (6, 14, 34, 120)), RES / "minecraft/textures/gui/tab_header_background.png")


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
    brillo()
    menu()
    botones()
    # assets/server-icon.png no sale de aquí: es la corona de CalvosCraft Launcher (public/img/app-icon-64.png).
    guardar(icono(128), RES / "calvoscraft/icon.png")
    guardar(ivy(), RES / "calvoscraft/textures/entity/ivy.png")
