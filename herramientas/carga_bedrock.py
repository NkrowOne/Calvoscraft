"""La pantalla que sale en Bedrock al entrar y al viajar entre la ciudad, el mundo salvaje y los juegos: la misma ciudad de la carga de Java (cliente/PantallaCarga.java).

De día en el mundo principal y de noche en los demás. La escribe generar_menus_bedrock.py. Solo cambia la parte que se ve: los avisos y el botón de cancelar son los de Bedrock.
"""
import math

from PIL import Image, ImageDraw

from muerte_bedrock import rotulo
from ventanas_bedrock import UI, en

ANCHO, ALTO, ALTO_CIELO, RUEDA, CABINAS, GIROS = 640, 112, 360, 72, 12, 16
#: Las posturas de la noria hasta que las cabinas, de dos colores, vuelven a caer en el mismo sitio.
POSTURAS = 2 * GIROS
COLORES = {"dia": [(255, 201, 51), (127, 227, 255)], "noche": [(191, 151, 38), (95, 170, 191)]}
#: Arriba y en el horizonte, como en la apertura del launcher.
CIELO = {"dia": ((0x3C, 0x93, 0xE0), (0xCF, 0xEA, 0xFF)), "noche": ((0x06, 0x0D, 0x1F), (0x1A, 0x3A, 0x78))}
LOGO = (112, 0, 912, 174)


def azar(i, dato):
    v = math.sin(i * 12.9898 + dato * 78.233) * 43.7585 + i * 0.6180339 * dato
    return v - math.floor(v)


def pinta_cielo(momento):
    im = Image.new("RGB", (4, ALTO_CIELO))
    d = ImageDraw.Draw(im)
    de, a = CIELO[momento]
    for y in range(ALTO_CIELO):
        k = y / (ALTO_CIELO - 1)
        d.line((0, y, 4, y), tuple(round(p + (q - p) * k) for p, q in zip(de, a)))
    return im


def pinta_astros(momento):
    """Las estrellas y la luna, o el sol. Aparte del cielo, que se estira a lo que mida la pantalla: esto no puede deformarse."""
    im = Image.new("RGBA", (ANCHO, ALTO_CIELO), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dia = momento == "dia"
    if not dia:
        for i in range(90):
            x, y = int(azar(i, 1) * ANCHO), int(azar(i, 2) * ALTO_CIELO * 0.62)
            d.point((x, y), (*((255, 233, 168) if i % 5 == 0 else (223, 232, 248)), round(255 * (0.35 + 0.5 * azar(i, 3)))))
    cx, cy = round(ANCHO * 0.86), 62
    for i in range(3):  # El resplandor, a capas.
        r = 9 + (3 - i) * 5
        halo = Image.new("RGBA", im.size, (0, 0, 0, 0))
        ImageDraw.Draw(halo).rectangle((cx - r, cy - r, cx + r - 1, cy + r - 1), (*((255, 226, 122) if dia else (157, 185, 238)), round(255 * (0.05 + 0.03 * i))))
        im = Image.alpha_composite(im, halo)
    d = ImageDraw.Draw(im)
    d.rectangle((cx - 9, cy - 9, cx + 8, cy + 8), (255, 217, 94) if dia else (185, 200, 230))
    d.rectangle((cx - 7, cy - 7, cx + 6, cy + 6), (255, 243, 196) if dia else (232, 238, 250))
    if not dia:
        for x0, y0, x1, y1 in ((-5, -3, -2, 0), (1, 2, 5, 5), (2, -5, 4, -3)):
            d.rectangle((cx + x0, cy + y0, cx + x1 - 1, cy + y1 - 1), (195, 208, 234))
    return im


def pinta_nubes(momento):
    im = Image.new("RGBA", (ANCHO, 140), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    tono = (255, 255, 255, 204) if momento == "dia" else (39, 71, 127, 102)
    for i in range(6):
        largo = 34 + int(azar(i, 5) * 30)
        x, y = 20 + round(i * 104 + azar(i, 6) * 30), round(8 + 112 * ((i * 0.37) % 1))
        for x0, y0, x1, y1 in ((0, 5, largo, 10), (largo // 6, 2, largo * 2 // 3, 5), (largo // 3, 0, largo // 2, 2), (largo // 5, 10, largo * 4 // 5, 12)):
            d.rectangle((x + x0, y + y0, x + x1 - 1, y + y1 - 1), tono)
    return im


def pinta_noria(momento, origen):
    """Una postura al lado de otra, que es como las pasa Bedrock, con sus cabinas."""
    rueda = Image.open(origen / f"noria_{momento}.png").convert("RGBA")
    im = Image.new("RGBA", (RUEDA * POSTURAS, RUEDA), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for p in range(POSTURAS):
        im.paste(rueda.crop((p % GIROS * RUEDA, 0, (p % GIROS + 1) * RUEDA, RUEDA)), (p * RUEDA, 0))
        for i in range(CABINAS):
            a = (i + p / GIROS) * 2 * math.pi / CABINAS
            x, y = p * RUEDA + RUEDA // 2 + round(32 * math.cos(a)), RUEDA // 2 + round(32 * math.sin(a))
            d.rectangle((x - 2, y, x + 1, min(y + 3, RUEDA - 1)), COLORES[momento][i % 2])
            d.rectangle((x - 1, y + 1, x, y + 2), (76, 127, 168) if momento == "dia" else (255, 233, 168))
    return im


def dibujos(bedrock, recursos):
    destino, origen = bedrock / UI / "carga", recursos / "calvoscraft/textures/gui/carga"
    destino.mkdir(parents=True, exist_ok=True)
    for momento in CIELO:
        pinta_cielo(momento).save(destino / f"cielo_{momento}.png", optimize=True)
        pinta_astros(momento).save(destino / f"astros_{momento}.png", optimize=True)
        pinta_nubes(momento).save(destino / f"nubes_{momento}.png", optimize=True)
        pinta_noria(momento, origen).save(destino / f"noria_{momento}.png", optimize=True)
        ciudad = Image.open(origen / f"{momento}.png").convert("RGBA")
        capas = [ciudad.crop((0, k * ALTO, ANCHO, (k + 1) * ALTO)) for k in range(ciudad.height // ALTO)]
        # De noche, lo demás de la imagen son las ventanas, que en Java se encienden poco a poco.
        for luces in capas[2:]:
            capas[1].alpha_composite(luces)
        for nombre, capa in zip(("lejos", "cerca"), capas):
            capa.save(destino / f"{nombre}_{momento}.png", optimize=True)
    logo = Image.open(recursos / "minecraft/textures/gui/title/minecraft.png").convert("RGBA").crop(LOGO)
    logo.quantize(128, method=Image.Quantize.FASTOCTREE).save(destino / "logo.png", optimize=True)


def dibujo(nombre, tam, **mas):
    return {"type": "image", "texture": f"{UI}carga/{nombre}", "size": tam, **mas}


def fondo(momento):
    return {"type": "panel", "size": ["100%", "100%"], "controls": [
        {"cielo": dibujo(f"cielo_{momento}", ["100%", "100%"], keep_ratio=False, layer=0)},
        {"astros": dibujo(f"astros_{momento}", ["100%", "56.25%x"], **en("top_middle"), layer=1)},
        {"nubes": dibujo(f"nubes_{momento}", ["100%", "21.875%x"], **{**en("top_middle"), "offset": "@progress.calvos_nubes"}, layer=2)},
        {"ciudad": {"type": "panel", "size": ["100%", f"{100 * ALTO / ANCHO}%x"], **en("bottom_middle"), "layer": 3, "controls": [
            {"lejos": dibujo(f"lejos_{momento}", ["100%", "100%"], layer=0)},
            {"noria": dibujo(f"noria_{momento}", [f"{100 * RUEDA / ANCHO}%", f"{100 * RUEDA / ALTO:.3f}%"], **en("center", 0, "5.357%"), layer=1, uv="@progress.calvos_noria", uv_size=[RUEDA, RUEDA])},
            {"cerca": dibujo(f"cerca_{momento}", ["100%", "100%"], layer=2)},
        ]}},
    ]}


def contenido(momento):
    carril, alfa = ([0.06, 0.18, 0.4], 0.4) if momento == "dia" else ([0.72, 0.78, 0.89], 0.28)
    return {"type": "panel", "size": ["100%", "100%"], "layer": 8, "controls": [
        {"datos@progress.mobile_data_icon": {}},
        {"logo": dibujo("logo", ["54%", "21.75%x"], **en("top_middle", 0, "19%"), layer=2)},
        {"linea": {"type": "panel", "size": [120, 2], **en("center", 0, "3%"), "layer": 2, "controls": [
            {"carril": {"type": "image", "texture": "textures/ui/White", "color": carril, "alpha": alfa, "size": ["100%", "100%"], "layer": 0}},
            {"oro": {"type": "image", "texture": "textures/ui/White", "color": [1.0, 0.79, 0.2], "size": [36, "100%"], "anchor_from": "left_middle", "anchor_to": "left_middle", "offset": "@progress.calvos_va", "layer": 1}},
        ]}},
        {"espera": rotulo("Cargando el mundo", [1, 1, 1], **{**en("center", 0, "9%"), "shadow": True})},
        {"boton": {"type": "panel", "size": [110, 24], **en("center", 0, "20%"), "layer": 4, "controls": [{"cancelar@progress.cancel_button": {"size": ["100%", "100%"]}}]}},
        {"avisos@progress.popup_dialog_factory": {}},
    ]}


def pantalla():
    return {
        "namespace": "progress",
        "calvos_noria": {"anim_type": "flip_book", "initial_uv": [0, 0], "frame_count": POSTURAS, "frame_step": RUEDA, "fps": 7, "reversible": False, "easing": "linear"},
        "calvos_nubes": {"anim_type": "offset", "easing": "linear", "duration": 40, "from": [0, 10], "to": [60, 10]},
        # La línea dorada va y viene: Bedrock no dice cuánto falta.
        "calvos_va": {"anim_type": "offset", "easing": "in_out_sine", "duration": 1.1, "from": [0, 0], "to": [84, 0], "next": "@progress.calvos_vuelve"},
        "calvos_vuelve": {"anim_type": "offset", "easing": "in_out_sine", "duration": 1.1, "from": [84, 0], "to": [0, 0], "next": "@progress.calvos_va"},
        "calvos_dia": fondo("dia"),
        "calvos_noche": fondo("noche"),
        **{f"calvos_carga_{momento}": contenido(momento) for momento in CIELO},
        "world_loading_progress_screen": {"$screen_content": "progress.calvos_carga_dia", "$screen_bg_content": "progress.calvos_dia"},
        **{f"{mundo}_loading_progress_screen": {"$screen_content": f"progress.calvos_carga_{momento}", "$screen_bg_content": f"progress.calvos_{momento}"}
           for mundo, momento in (("overworld", "dia"), ("nether", "noche"), ("theend", "noche"))},
    }
