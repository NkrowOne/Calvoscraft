#!/usr/bin/env python3
"""Las teclas de Bedrock para tocar los instrumentos con los dedos: notas, acordes o golpes a lo ancho de la pantalla, en lugar de la barra de objetos.

Son piezas de hud_screen.json, que escribe generar_mapa_bedrock.py: ejecutar ese. Lo que enseñan lo manda juego/Teclas.java en un solo texto, por el canal de las tarjetas
(generar_avisos_bedrock.py): se distingue por cómo empieza. Los campos, sus medidas y los rótulos se leen de ese archivo: aquí no se repiten.
Cada tecla es un hueco de la barra de objetos. Al tocarla, el juego elige ese hueco y lo cuenta; red/TeclasGeyser.java da la nota y vuelve a dejar elegido el último.
"""
import re

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

from generar_menus_bedrock import BEDROCK, P, RAIZ

JAVA = RAIZ / "mod/src/main/java/gg/calvos/craft"
MANDA = (JAVA / "juego/Teclas.java").read_text()
PREFIJO = re.search(r'PREFIJO = "([^"]+)"', MANDA)[1]
CAMPOS = {nombre: int(mide) for nombre, mide in re.findall(r"\b([A-Z_]+)\((\d+)\)", re.search(r"enum Campo \{(.*?);", MANDA, re.S)[1])}
#: Lo que pone en cada tecla. Los de las notas y los acordes son estrechos; los de los golpes, anchos.
ROTULOS = re.findall(r'"([^"]+)"', re.search(r"ROTULOS = List\.of\((.*?)\);", MANDA, re.S)[1])
ANCHOS = int(re.search(r"ANCHOS = (\d+)", MANDA)[1])
#: Los de las notas de color de cliente/Luces.java, de la más grave a la más aguda.
COLORES = [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in re.findall(r"0x[0-9A-Fa-f]{2}([0-9A-Fa-f]{6})", re.search(r"COLORES = \{(.*?)\}", (JAVA / "cliente/Luces.java").read_text(), re.S)[1])]
LETRA = RAIZ / "herramientas/letras/fredoka.ttf"
#: Los repartos: la letra de cada uno y cuántas teclas tiene.
REPARTOS = {"o": 8, "c": 4, "d": 2}
TECLAS = 8
#: En puntos del juego: el alto de una tecla, lo que queda debajo, lo que hay entre dos y lo que ocupan a lo ancho. Por encima pasa la línea de mensajes, a 61 puntos del borde.
ALTO, DEBAJO, ENTRE, ANCHO = 53, 6, 4, "92%"
#: El resplandor de la que toca, alrededor; el rótulo estrecho y el ancho, y lo que va encima de las teclas.
BRILLA, ESTRECHO, LARGO, RENGLON, PASTILLA, SALIDA = 14, 64, 108, 24, (78, 18), (176, 18)
#: Encima de las teclas: la cuenta atrás o, al acabar, lo que se ha acertado, con un elogio encima y una fila de luces debajo. Lo que mide cada cosa, lo que queda por debajo y dónde empieza el título, que pasa por
#: debajo del cartel de la misión.
CUENTA, ELOGIO, PERLAS, AIRE, TITULO = (216, 52), (216, 26), (216, 20), 10, 52
#: Lo que se dice según lo acertado, desde cuánto y el qué: lo mismo que en Java. Y las luces que hay.
ELOGIOS = [(int(desde), dice) for desde, dice in re.findall(r'\((\d+), "([^"]+)"\)', (JAVA / "juego/Elogio.java").read_text())]
ORO, CLARO, CUANTAS = (255, 228, 154), (220, 232, 251), 20
#: Más finos que el dibujo, para que las curvas salgan lisas.
FINO = 4


def tinte(i):
    """El color de la tecla i, de cero a siete: se reparten por el degradado."""
    k = i / (TECLAS - 1) * (len(COLORES) - 1)
    a = min(int(k), len(COLORES) - 2)
    return tuple(round(x + (y - x) * (k - a)) for x, y in zip(COLORES[a], COLORES[a + 1]))


def degradado(ancho, alto, pasos):
    """De arriba abajo. pasos: (altura de cero a uno, opacidad de cero a uno)."""
    im = Image.new("L", (1, alto))
    for y in range(alto):
        h = (y + 0.5) / alto
        (a, x), (b, z) = next((p, q) for p, q in zip(pasos, pasos[1:]) if h <= q[0])
        im.putpixel((0, y), round(255 * (x + (z - x) * (h - a) / (b - a))))
    return im.resize((ancho, alto))


def redonda(tam, xy, radio, grueso=None):
    """Una caja de esquinas redondas, o solo su borde."""
    m = Image.new("L", [v * FINO for v in tam], 0)
    d, (x0, y0, x1, y1) = ImageDraw.Draw(m), (v * FINO for v in xy)
    d.rounded_rectangle((x0, y0, x1 - 1, y1 - 1), radio * FINO, 255)
    if grueso:
        g = grueso * FINO
        d.rounded_rectangle((x0 + g, y0 + g, x1 - 1 - g, y1 - 1 - g), max(0, (radio - grueso)) * FINO, 0)
    return m.resize(tam, Image.Resampling.BOX)


def capa(color, opacidad):
    im = Image.new("RGBA", opacidad.size, (*color, 0))
    im.putalpha(opacidad)
    return im


def guarda(im, nombre, corte=None, base=None):
    ruta = BEDROCK / f"textures/ui/calvos/{nombre}.png"
    im.save(ruta, optimize=True)
    if corte:
        ruta.with_suffix(".json").write_text('{"nineslice_size": %s, "base_size": %s}\n' % (corte, base))


def cristal(color, modo):
    """Una tecla. modo: n, como está; t, apagada, cuando toca otra; s, la siguiente a esa; l, encendida, cuando toca esta."""
    an, fuera = 28, BRILLA if modo == "l" else 0
    tam = ((an + 2 * fuera) * P, (ALTO + 2 * fuera) * P)
    f = fuera * P
    caja = (f, f, f + an * P, f + ALTO * P)
    forma = redonda(tam, caja, 6 * P)
    im = Image.new("RGBA", tam, (*color, 0))
    if modo == "l":
        # Se pega a la tecla y se va perdiendo: dos resplandores, uno corto y otro largo.
        for radio, fuerza in ((9 * P / 2, 0.55), (4 * P / 2, 0.75)):
            im = Image.alpha_composite(im, capa(color, ImageChops.multiply(forma, Image.new("L", tam, round(255 * fuerza))).filter(ImageFilter.GaussianBlur(radio))))
        im.putalpha(ImageChops.subtract(im.getchannel("A"), forma))
    relleno = {"n": ((0, 0.62), (0.6, 0.78), (1, 0.92)), "t": ((0, 0.44), (0.6, 0.56), (1, 0.66)), "s": ((0, 0.56), (0.6, 0.7), (1, 0.84)), "l": ((0, 0.88), (1, 1))}[modo]
    velo = Image.new("L", tam, 0)
    velo.paste(degradado(an * P, ALTO * P, relleno), caja[:2])
    im = Image.alpha_composite(im, capa(color, ImageChops.multiply(forma, velo)))
    # La luz de arriba, y el filo.
    x, y = f + 5 * P, f + 3 * P + 2
    luz = (x, y, f + (an - 5) * P, y + 9 * P)
    brillo = Image.new("L", tam, 0)
    brillo.paste(degradado(luz[2] - luz[0], luz[3] - luz[1], ((0, 0.42 if modo in "nl" else 0.3), (1, 0))), luz[:2])
    im = Image.alpha_composite(im, capa((255, 255, 255), ImageChops.multiply(redonda(tam, luz, 4 * P + 2), brillo)))
    filo = redonda(tam, caja, 6 * P, {"l": 5, "s": 3}.get(modo, 2))
    im = Image.alpha_composite(im, capa((255, 255, 255), filo.point(lambda v: round(v * {"n": 0.38, "t": 0.24, "s": 0.62, "l": 1}[modo]))))
    return im, [fuera + 10, fuera + 14, fuera + 10, fuera + 8], [an + 2 * fuera, ALTO + 2 * fuera]


def signo(d, cual, x, y, k):
    """Un sostenido o un bemol: la letra no los trae. (x, y) es la esquina de arriba y k, lo que mide de alto."""
    g = max(1, round(k * 0.1))
    if cual == "♯":
        for dx in (0.2, 0.44):
            d.line((x + dx * k, y + (0.06 if dx > 0.3 else 0.12) * k, x + dx * k, y + (0.94 if dx < 0.3 else 0.88) * k), 255, g)
        for dy in (0.3, 0.6):
            d.line((x + 0.02 * k, y + (dy + 0.1) * k, x + 0.62 * k, y + dy * k), 255, round(g * 1.45))
    else:
        d.line((x + 0.08 * k, y, x + 0.08 * k, y + 0.95 * k), 255, g)
        d.line([(x + a * k, y + b * k) for a, b in ((0.08, 0.56), (0.22, 0.46), (0.38, 0.48), (0.44, 0.6), (0.36, 0.76), (0.08, 0.95))], 255, round(g * 1.2), "curve")


def escrito(texto, ancho, alto, talla, sombra=0.75, lado="centro", nota=False, color=(255, 255, 255)):
    """Un texto con su sombra. Con nota, lleva delante una corchea."""
    k = P * FINO
    m = Image.new("L", (ancho * k, alto * k), 0)
    d, letra = ImageDraw.Draw(m), ImageFont.truetype(str(LETRA), round(talla * k))
    limpio, suelto = texto.rstrip("♯♭"), texto[-1] if texto[-1] in "♯♭" else ""
    mide = letra.getlength(limpio) + (0.42 * talla * k if suelto else 0) + (0.72 * talla * k if nota else 0)
    x = {"centro": (ancho * k - mide) / 2, "izquierda": 3 * k, "derecha": ancho * k - mide - 3 * k}[lado]
    base = (alto / 2 + talla * 0.35) * k
    if nota:
        r, h = talla * 0.17 * k, talla * 0.66 * k
        d.ellipse((x, base - 1.55 * r, x + 2.3 * r, base + 0.25 * r), 255)
        g = max(1, round(talla * 0.085 * k))
        d.line((x + 2.3 * r - g / 2, base - 0.7 * r, x + 2.3 * r - g / 2, base - h), 255, g)
        d.line([(x + 2.3 * r - g / 2, base - h + g / 2), (x + 2.9 * r, base - h * 0.74), (x + 3.25 * r, base - h * 0.42)], 255, round(g * 1.3), "curve")
        x += 0.72 * talla * k
    d.text((x, base), limpio, 255, letra, "ls")
    if suelto:
        signo(d, suelto, x + letra.getlength(limpio) + 0.05 * talla * k, base - 0.86 * talla * k, 0.52 * talla * k)
    m = m.resize((ancho * P, alto * P), Image.Resampling.BOX)
    im = Image.new("RGBA", m.size, (8, 14, 40, 0))
    for radio, baja, fuerza in ((1.1 * P, 0, sombra * 0.7), (0.35 * P, 2, sombra)):
        im = Image.alpha_composite(im, capa((8, 14, 40), ImageChops.offset(m, 0, baja).filter(ImageFilter.GaussianBlur(radio)).point(lambda v: round(min(255, v * 1.25) * fuerza))))
    return Image.alpha_composite(im, capa(color, m))


def mide(texto, talla):
    return ImageFont.truetype(str(LETRA), talla * FINO).getlength(texto) / FINO


def perlas(van):
    """Una fila de luces del color de las teclas, de grave a agudo, encendidas las que van."""
    tam, cada, r = [v * P for v in PERLAS], 9 * P, 2.6 * P
    im = Image.new("RGBA", tam, (8, 14, 40, 0))
    for i in range(CUANTAS):
        x, y = tam[0] / 2 + (i - (CUANTAS - 1) / 2) * cada, tam[1] / 2
        m = Image.new("L", [v * FINO for v in tam], 0)
        ImageDraw.Draw(m).ellipse([v * FINO for v in (x - r, y - r, x + r, y + r)], 255)
        m, color = m.resize(tam, Image.Resampling.BOX), tinte(i * (TECLAS - 1) / (CUANTAS - 1))
        if i < van:
            im = Image.alpha_composite(im, capa(color, m.filter(ImageFilter.GaussianBlur(2.2 * P)).point(lambda v: min(255, round(v * 1.9)))))
            im = Image.alpha_composite(im, capa(tuple(round(v + (255 - v) * 0.35) for v in color), m))
        else:
            im = Image.alpha_composite(im, capa(CLARO, m.point(lambda v: round(v * 0.34))))
    return im


def pesados(colores):
    """Cada color, multiplicado por su opacidad: así se comparan como se ven."""
    c = np.asarray(colores, np.float32).reshape(-1, 4)
    return np.concatenate([c[:, :3] * c[:, 3:] / 255, c[:, 3:]], 1)


def mas_cerca(que, cuales):
    return np.concatenate([(-2 * v @ cuales.T + (cuales ** 2).sum(1)).argmin(1) for v in np.array_split(que, len(que) // 20000 + 1)])


def guarda_con_paleta(ims, cuantos):
    """Son muchos dibujos: con los mismos pocos colores ocupan cinco veces menos. Los colores, con su opacidad, salen de k medias en unos cuantos."""
    todos = list(ims.values())
    muestra = [*todos[::max(1, len(todos) // 5)], todos[-1]]
    vale, veces = np.unique(np.concatenate([np.asarray(im).reshape(-1, 4) for im in muestra]) // 6 * 6 + 3, axis=0, return_counts=True)
    vale, veces = pesados(vale[vale[:, 3] > 5]), veces[vale[:, 3] > 5] ** 0.5
    centros = vale[np.random.default_rng(1).choice(len(vale), cuantos, False, veces / veces.sum())]
    for _ in range(12):
        cerca = mas_cerca(vale, centros)
        suma = np.bincount(cerca, veces, cuantos)
        centros = np.where(suma[:, None] > 0, np.stack([np.bincount(cerca, veces * vale[:, k], cuantos) for k in range(4)], 1) / np.maximum(suma, 1e-9)[:, None], centros)
    colores = np.concatenate([[[8, 14, 40, 0]], np.concatenate([centros[:, :3] * 255 / np.maximum(centros[:, 3:], 0.3), centros[:, 3:]], 1)]).clip(0, 255).round().astype("uint8")
    for nombre, im in ims.items():
        puntos = np.asarray(im)
        cual, se_ve = np.zeros(puntos.shape[:2], "uint8"), puntos[:, :, 3] > 2
        cual[se_ve] = mas_cerca(pesados(puntos[se_ve]), pesados(colores))
        p = Image.fromarray(cual, "P")
        p.putpalette(colores[:, :3].tobytes())
        p.info["transparency"] = colores[:, 3].tobytes()
        guarda(p, nombre)


def logros():
    """Lo que sale al acabar una canción: el tanto por ciento, el elogio y las luces. En las que esperan a quien toca no hay tanto: «¡Muy bien!»."""
    talla, menor, coletilla = 40, 13, "de aciertos"
    tantos = {"logro_si": escrito("¡Muy bien!", *CUENTA, 32, color=ORO)}
    detras = escrito(coletilla, 72, CUENTA[1], menor, lado="izquierda", color=CLARO)
    for tanto in range(101):
        cifra = f"{tanto} %"
        largo = mide(cifra, talla)
        x = (CUENTA[0] - largo - 5 - mide(coletilla, menor)) / 2
        im = Image.new("RGBA", [v * P for v in CUENTA], (8, 14, 40, 0))
        im.alpha_composite(escrito(cifra, round(largo) + 8, CUENTA[1], talla, lado="izquierda"), (round((x - 3) * P), 0))
        # Las dos, sobre la misma línea.
        im.alpha_composite(detras.crop((0, 0, detras.width, round((CUENTA[1] - (talla - menor) * 0.35) * P))), (round((x + largo + 2) * P), round((talla - menor) * 0.35 * P)))
        tantos[f"logro{tanto}" if tanto == 100 else f"logro_{tanto:02}"] = im
    guarda_con_paleta(tantos, 64)
    guarda_con_paleta({f"elogio_{i}": escrito(texto, *ELOGIO, min(20, 20 * (ELOGIO[0] - 10) / mide(texto, 20)), color=ORO if desde >= 70 else (255, 255, 255)) for i, (desde, texto) in enumerate(ELOGIOS)}, 64)
    guarda_con_paleta({f"perlas{van:02}": perlas(van) for van in range(CUANTAS + 1)}, 120)


def dibujos():
    for i in range(TECLAS):
        for modo in "ntsl":
            im, corte, base = cristal(tinte(i), modo)
            guarda(im, f"tecla_{modo}{i}", corte, base)
    for i, texto in enumerate(ROTULOS):
        guarda(escrito(texto, ESTRECHO if i < ANCHOS else LARGO, RENGLON, 19.5), f"nota_{i:02}")
    for i in range(4):  # El cero no se ve: es el que hay cuando no se cuenta.
        guarda(escrito(str(i), *CUENTA, 50) if i else Image.new("RGBA", (4, 4)), f"cuenta_{i}")
    logros()
    # Al pulsarla, antes de que llegue el sonido.
    tam = (28 * P, ALTO * P)
    forma = redonda(tam, (0, 0, *tam), 6 * P)
    pulsa = Image.alpha_composite(capa((255, 255, 255), forma.point(lambda v: round(v * 0.34))), capa((255, 255, 255), redonda(tam, (0, 0, *tam), 6 * P, 5)))
    guarda(pulsa, "tecla_pulsa", [10, 14, 10, 8], [28, ALTO])
    punto = redonda((6 * P, 6 * P), (P, P, 5 * P, 5 * P), 2 * P)
    guarda(Image.alpha_composite(capa((8, 14, 40), punto.filter(ImageFilter.GaussianBlur(2)).point(lambda v: v // 2)), capa((255, 255, 255), punto)), "tecla_aguda")
    guarda(capa((5, 9, 24), degradado(4, 120 * P // 2, ((0, 0), (1, 0.42)))), "tecla_sombra")
    # El botón de las canciones, del mismo cristal pero sin color, y cómo se sale.
    for nombre, lleno in (("cancion", 0.2), ("cancion_pulsa", 0.45)):
        tam = (PASTILLA[0] * P, PASTILLA[1] * P)
        xy = (0, 0, *tam)
        im = capa((255, 255, 255), redonda(tam, xy, 6 * P).point(lambda v: round(v * lleno)))
        im = Image.alpha_composite(im, capa((255, 255, 255), redonda(tam, xy, 6 * P, 2).point(lambda v: round(v * 0.38))))
        guarda(Image.alpha_composite(im, escrito("Canciones", *PASTILLA, 10.5, nota=True)), f"tecla_{nombre}")
    guarda(escrito("Agáchate para dejar de tocar", *SALIDA, 10.5, lado="derecha"), "tecla_salida")


def piezas():
    # Una pieza no puede mirar dentro de un dato que recibe ella misma: lo recibe calvos_teclas_dato y lo miran las demás.
    vista = lambda que, a="#visible": {"binding_type": "view", "source_control_name": "calvos_teclas_dato", "source_property_name": que, "target_property_name": a}
    dato = "#preserved_text"
    esquina = lambda cual: {"anchor_from": cual, "anchor_to": cual}

    def trozo(cual, i=0, mide=None):
        """Lo que hay en un campo o, si lleva algo de cada tecla, lo de la tecla i."""
        antes = len(PREFIJO)
        for nombre, largo in CAMPOS.items():
            if nombre == cual:
                mide = mide or largo
                return f"('%.{mide}s' * ({dato} - ('%.{antes + i * mide}s' * {dato})))"
            antes += largo
        return f"({dato} - ('%.{antes}s' * {dato}))"  # El nombre de la canción, que va el último y mide lo que mida.

    es = lambda cual, letra, i=0: f"({trozo(cual, i, 1)} = '{letra}')"

    def tecla(reparto, cuantas, i):
        cual = i * TECLAS // cuantas + (TECLAS // cuantas - 1) * i // max(1, cuantas - 1)  # El color: el primero y el último, los de los extremos.
        fondo = lambda modo, mas=0: {"type": "image", "texture": f"textures/ui/calvos/tecla_{modo}{cual}", "size": [f"100% + {mas}px", f"100% + {mas}px"], "layer": 3 if modo == "l" else 1, "bindings": [vista(es("LUZ", modo, i))]}
        ancho = ESTRECHO if cuantas == TECLAS else LARGO
        return {"type": "panel", "size": [f"{100 / cuantas}%", "100%"], "controls": [
            {"cristal": {"type": "panel", "size": [f"100% - {ENTRE}px", "100%"], "controls": [
                {"normal": fondo("n")}, {"apagada": fondo("t")}, {"siguiente": fondo("s")}, {"toca": fondo("l", 2 * BRILLA)},
                {"rotulo": {"type": "image", "size": [ancho, RENGLON], "keep_ratio": True, **esquina("bottom_middle"), "offset": [0, -5], "layer": 5, "bindings": [vista(trozo("ROTULO", i, CAMPOS["ROTULO"] // TECLAS), "#texture")]}},
                {"aguda": {"type": "image", "texture": "textures/ui/calvos/tecla_aguda", "size": [6, 6], **esquina("top_right"), "offset": [-6, 5], "layer": 5, "bindings": [vista(es("AGUDA", "s", i))]}}]}}]}

    def fila(reparto, cuantas):
        return {"type": "panel", "size": ["100%", "100%"], "controls": [
            {"dibujo": {"type": "stack_panel", "orientation": "horizontal", "size": ["100%", ALTO], **esquina("top_middle"), "controls": [{f"tecla_{i}": tecla(reparto, cuantas, i)} for i in range(cuantas)]}},
            # Las mismas casillas, transparentes: son los primeros huecos de la barra de objetos.
            {"dedos": {"type": "grid", "size": ["100%", "100%"], **esquina("top_middle"), "grid_dimensions": [cuantas, 1], "collection_name": "hotbar_items", "grid_item_template": f"hud.calvos_tecla_{cuantas}", "layer": 8}}]}

    # Sin esto, con los dedos Bedrock solo atiende lo que cae dentro de su barra de objetos: lo demás mueve la vista. Visto en un Bedrock real (1.26).
    DEDO = {"prevent_touch_input": True}

    def boton(cuantas):
        return {"type": "button", "size": [f"{100 / cuantas}%", "100%"], "layer": 2, "focus_enabled": False, **DEDO, "default_control": "nada", "hover_control": "nada", "pressed_control": "pulsa",
                "button_mappings": [{"from_button_id": "button.menu_select", "to_button_id": "button.hotbar_select", "mapping_type": "pressed", "button_up_right_of_first_refusal": True}],
                "bindings": [{"binding_collection_name": "hotbar_items", "binding_type": "collection_details"}],
                "controls": [{"nada": {"type": "panel", "size": ["100%", "100%"]}},
                             {"pulsa": {"type": "image", "texture": "textures/ui/calvos/tecla_pulsa", "size": [f"100% - {ENTRE}px", ALTO], **esquina("top_middle"), "layer": 1}}]}

    def encima(campo, mide, alza):
        """Un dibujo entero, el que diga el servidor, a esa altura por encima de las teclas."""
        return {"type": "image", "size": list(mide), "keep_ratio": True, **esquina("bottom_middle"), "offset": [0, -(ALTO + DEBAJO + 5 + PASTILLA[1] + AIRE + alza)], "layer": 4, "bindings": [vista(trozo(campo), "#texture")]}

    def puesto(reparto, cuantas):
        # Una sola igualdad: unida a otras con «or», Bedrock no enseñaba nada; y con un «not», recién entrado y sin ningún texto todavía, se veía sin tocar.
        return {"type": "panel", "size": ["100%", "100%"], "bindings": [vista(es("REPARTO", reparto))], "controls": [
            {"sombra": {"type": "image", "texture": "textures/ui/calvos/tecla_sombra", "keep_ratio": False, "size": ["100%", 120], **esquina("bottom_middle"), "layer": 0}},
            {"abajo": {"type": "panel", "size": [ANCHO, ALTO + DEBAJO], **esquina("bottom_middle"), "layer": 1, "controls": [{"fila": fila(reparto, cuantas)}]}},
            {"encima": {"type": "panel", "size": [ANCHO, PASTILLA[1]], **esquina("bottom_middle"), "offset": [0, -(ALTO + DEBAJO + 5)], "layer": 2, "controls": [
                # Solo se puede pulsar con los dedos: con un teclado o un mando se abre el inventario, y lo dice el texto de arriba.
                {"canciones@hud.calvos_teclas_canciones": {**esquina("left_middle"), "offset": [ENTRE / 2, 0], "bindings": [vista(es("DEDOS", "s"))]}},
                {"salida": {"type": "image", "texture": "textures/ui/calvos/tecla_salida", "size": list(SALIDA), **esquina("right_middle")}}]}},
            # A media altura, entre el mando de andar y los botones de saltar.
            {"perlas": encima("PERLAS", PERLAS, 0)}, {"cuenta": encima("CUENTA", CUENTA, 14)}, {"elogio": encima("ELOGIO", ELOGIO, 14 + 46)},
            {"titulo": {"type": "label", "text": "#text", "color": [1.0, 1.0, 1.0], "font_scale_factor": 1.5, "shadow": True, "localize": False, "text_alignment": "center", "size": ["70%", "default"], "max_size": ["70%", 48],
                        "anchor_from": "top_middle", "anchor_to": "top_middle", "offset": [0, TITULO], "layer": 2, "bindings": [vista(trozo("TITULO"), "#text")]}}]}

    sin = dato
    for letra in REPARTOS:
        sin = f"({sin} - '{PREFIJO}{letra}')"
    return {
        "calvos_teclas_dato": {"type": "panel", "size": [0, 0], "bindings": [
            {"binding_name": "#tip_text", "binding_condition": "always"},
            {"binding_name": "#tip_text", "binding_name_override": dato, "binding_condition": "visibility_changed"},
            {"binding_type": "view", "source_property_name": f"((not (#tip_text = {dato})) and (not ((#tip_text - '{PREFIJO}') = #tip_text)))", "target_property_name": "#visible"}]},
        "calvos_teclas": {"type": "panel", "size": ["100%", "100%"], "layer": 24, "controls": [{f"con_{n}": puesto(r, n)} for r, n in REPARTOS.items()]},
        # Pide el inventario, como los tres puntos de la barra de objetos: mientras se toca, el servidor contesta con la lista de canciones.
        "calvos_teclas_canciones": {"type": "button", "size": list(PASTILLA), "layer": 4, "focus_enabled": False, **DEDO, "default_control": "quieta", "hover_control": "quieta", "pressed_control": "pulsada",
                                    "button_mappings": [{"from_button_id": "button.menu_select", "to_button_id": "button.hotbar_inventory_button", "mapping_type": "pressed"}],
                                    "controls": [{"quieta": {"type": "image", "texture": "textures/ui/calvos/tecla_cancion", "size": ["100%", "100%"]}},
                                                 {"pulsada": {"type": "image", "texture": "textures/ui/calvos/tecla_cancion_pulsa", "size": ["100%", "100%"]}}]},
        **{f"calvos_tecla_{n}": boton(n) for n in REPARTOS.values()},
        # Los tres puntos del inventario, que salían encima de una tecla. En una sola igualdad: sin tocar, quitarle al dato cada reparto lo deja igual. Ni un «not» delante ni restar a un
        # texto fijo sirven: Bedrock hace como si no estuvieran.
        **{f"hotbar_elipses_panel_{lado}_art": {"bindings": [vista(f"({sin} = {dato})")]} for lado in ("left", "right")},
    }
