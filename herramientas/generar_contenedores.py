#!/usr/bin/env python3
"""El inventario, los cofres, la mesa de trabajo, los hornos, el yunque y las demás pantallas de Minecraft, con el aspecto de los menús del servidor. Los pone cliente/Contenedores.java.

  python3 herramientas/generar_contenedores.py minecraft-client.jar

Parte de los dibujos del juego: busca sus huecos y los vuelve a dibujar redondeados sobre un panel azul marino. Lo demás (flechas, llamas, martillos) se queda donde está; lo que era gris pasa a azul.
Los menús del servidor no lo necesitan, porque tapan el cofre entero. Con otra versión de Minecraft, volver a ejecutarlo y mirarlo.
"""
import functools
import io
import shutil
import sys
import zipfile

import numpy as np
from PIL import Image, ImageChops

from generar_menu_calvomatica import escritura
from generar_menu_ivy import E, RES, Lienzo, tono

DENTRO = "assets/minecraft/textures/gui/"
DIBUJOS, PIEZAS = RES / "textures/gui/contenedor", RES / "textures/gui/sprites/contenedor"
#: Los grises de Minecraft: el fondo, los huecos, sus dos filos y la sombra del panel.
FONDO, HUECO, SOMBRAS, LUZ = 0xC6, 0x8B, (0x37, 0x38, 0x55), 0xFF
#: El fondo de la ventana, la tarjeta en la que van los huecos y cada hueco. Más claros que en los menús del servidor, que llevan dibujos y colores: aquí casi todo es fondo, y con aquellos la ventana quedaba demasiado oscura.
PANEL, TARJETA, CASILLA = (44, 75, 128), (26, 45, 84), (80, 109, 162)
#: Las ventanas hundidas, la línea del borde y la franja de arriba, de arriba abajo.
HONDO, LINEA, AZUL, AZUL2 = (17, 31, 61), (124, 162, 220), (62, 118, 192), (46, 92, 156)
#: Los fondos oscuros del telar, del cortapiedras y del faro, que son ventanas.
MADERAS = ((0x51, 0x49, 0x3A), (0x6B, 0x61, 0x4C), (0x21, 0x1D, 0x17), (0x21, 0x21, 0x21))
#: Lo que era gris y es un dibujo (flechas, signos, tubos), y lo que es una superficie (pestañas, botones).
ARTE = ((0, HONDO), (0x37, (80, 108, 168)), (0x8B, (150, 178, 226)), (0xC6, (176, 202, 242)), (0xFF, (214, 228, 250)))
CHAPA = ((0, HONDO), (0x37, TARJETA), (0x55, (30, 54, 102)), (0x8B, PANEL), (0xC6, (58, 96, 162)), (0xFF, LINEA))
VENTANA = ((0, HONDO), (0x37, HONDO), (0x8B, HONDO), (0xC6, PANEL), (0xFF, LINEA))
#: Los botones y las barras: el azul de los de siempre.
BOTON = ((0, (8, 13, 27)), (0x37, (32, 64, 124)), (0x55, (40, 88, 156)), (0x8B, (54, 112, 188)), (0xC6, (78, 142, 218)), (0xFF, (164, 204, 246)))


def al_azul(im, rampa=CHAPA, todo=False):
    """Pasa a azul marino lo que era gris, también con el malva que lleva al pasar por encima, y deja los colores como están. Vale para cualquier dibujo con el aspecto de serie.

    @param todo si cambia también los marrones"""
    a = np.asarray(im.convert("RGBA")).astype(float)
    alto, bajo = a[..., :3].max(-1), a[..., :3].min(-1)
    gris = (alto - bajo <= 12) | (a[..., 2] == alto) & (abs(a[..., 0] - a[..., 1]) < 24) & (alto - bajo < 90) | todo
    xs = [x for x, _ in rampa]
    for c in range(3):
        a[..., c] = np.where(gris, np.interp(alto, xs, [t[c] for _, t in rampa]), a[..., c])
    return Image.fromarray(a.round().astype("uint8"), "RGBA")


def huecos(a):
    """Los rectángulos hundidos: sombra arriba y a la izquierda, luz abajo y a la derecha. @return listas de x, y, ancho y alto"""
    g = np.where((a[..., :3].max(-1).astype(int) - a[..., :3].min(-1) <= 3) & (a[..., 3] > 0), a[..., 0].astype(int), -1)
    alto, ancho = g.shape
    l = []
    for y in range(alto - 8):
        for x in range(ancho - 8):
            s = g[y, x]
            if s not in SOMBRAS or g[y, x + 1] != s or g[y + 1, x] != s or g[y + 1, x + 1] == s:
                continue
            w = h = 1
            while x + w < ancho and g[y, x + w] == s:
                w += 1
            while y + h < alto and g[y + h, x] == s:
                h += 1
            # A veces un tubo se come parte del filo: basta con que quede algo en los dos lados.
            if w >= 8 and h >= 8 and x + w < ancho and y + h < alto and g[y + h, x + w] == LUZ and (g[y + 1:y + h, x + w] == LUZ).mean() > 0.3 and (g[y + h, x + 1:x + w] == LUZ).mean() > 0.3:
                l.append((x, y, w + 1, h + 1))
    return l


@functools.cache
def caja(w, h, r, color):
    """Una caja suelta, para pegarla cada vez: dibujarla sobre el panel entero es mucho más lento."""
    l = Lienzo(0, 0, w, h)
    l.caja(0, 0, w, h, r, color)
    return l.im


def tarjetas(huecos_):
    """Una detrás de los que van juntos en cuadrícula, y una para cada uno de los demás."""
    grupos = []
    for q in huecos_:
        suyos = [g for g in grupos if any(q[0] <= x + w and x <= q[0] + q[2] and q[1] <= y + h and y <= q[1] + q[3] for x, y, w, h in g)]
        grupos = [g for g in grupos if g not in suyos] + [[q, *(k for g in suyos for k in g)]]
    l = []
    for g in grupos:
        x, y = min(q[0] for q in g), min(q[1] for q in g)
        w, h = max(q[0] + q[2] for q in g) - x, max(q[1] + q[3] for q in g) - y
        l += [(x, y, w, h)] if w * h == sum(q[2] * q[3] for q in g) else g
    return l


def panel(im, rampa=ARTE, mas=()):
    """Un panel entero, con la franja azul de los menús arriba si no hay nada en ese sitio. @param mas los huecos que no se reconocen, porque los pisa otro dibujo"""
    a = np.asarray(im.convert("RGBA")).copy()
    hay = a[..., 3] > 0
    filas, columnas = np.flatnonzero(hay[:, 40]), np.flatnonzero(hay[12])
    if filas.min():
        # El del libro de recetas empieza un punto más adentro.
        n = int(filas.min())
        fuera = Image.new("RGBA", (im.width * E, im.height * E))
        fuera.paste(panel(im.crop((n, n, im.width + n, im.height + n)), rampa, mas), (n * E, n * E))
        return fuera
    w, h = columnas.max() + 1, filas.max() + 1
    todos = [*huecos(a), *mas]
    l = Lienzo(0, 0, im.width, im.height)
    l.caja(0, 0, w, h, 7, (8, 13, 27))
    l.caja(0.7, 0.7, w - 1.4, h - 1.4, 6.4, LINEA)
    l.caja(1.5, 1.5, w - 3, h - 3, 5.7, PANEL)
    libre = (a[4:15, 4:w - 4, :3] == FONDO).all()
    if libre:
        l.caja(1.5, 1.5, w - 3, 20, 5.7, tono(AZUL, AZUL2, 1, 15))
        l.caja(1.5, 14.2, w - 3, 8, 0, PANEL)
        l.caja(1.5, 14.2, w - 3, 0.7, 0, TARJETA)
    for x, y, ancho, alto in tarjetas(todos):
        l.pegar(caja(ancho + 2.4, alto + 2.4, 3.6, TARJETA), x - 1.2, y - 1.2)
    for x, y, ancho, alto in todos:
        dentro = a[y + 1:y + alto - 1, x + 1:x + ancho - 1, :3]
        liso = tuple(dentro[2, 2])
        if ancho <= 26 and alto <= 26 and liso != (0, 0, 0):
            l.pegar(caja(ancho - 1.4, alto - 1.4, 2.6, CASILLA), x + 0.7, y + 0.7)
        else:
            l.pegar(caja(ancho - 0.4, alto - 0.4, 3, HONDO), x + 0.2, y + 0.2)
    final = l.lista()
    # Lo que no es panel ni hueco: se queda, a puntos, en su sitio.
    resto = a.copy()
    fuera = ~hay | (a[..., :3] == FONDO).all(-1)
    fuera[:4], fuera[:, :4], fuera[h - 4:], fuera[:, w - 4:] = True, True, True, True
    for x, y, ancho, alto in todos:
        for i in range(y, y + alto):
            for j in range(x, x + ancho):
                g = a[i, j, 0]
                if ancho <= 26 and alto <= 26 or i in (y, y + alto - 1) or j in (x, x + ancho - 1) or tuple(a[i, j, :3]) in ((HUECO,) * 3, (0, 0, 0)) or (tuple(a[i, j, :3]) in MADERAS):
                    fuera[i, j] = True
    resto[fuera] = 0
    ventana = np.any([(resto[..., :3] == c).all(-1) for c in MADERAS], 0) & (resto[..., 3] > 0)
    resto = np.array(al_azul(Image.fromarray(resto, "RGBA"), rampa))
    resto[ventana] = (*HONDO, 255)
    resto = Image.fromarray(resto, "RGBA")
    final.alpha_composite(resto.resize(final.size, Image.Resampling.NEAREST))
    # La ventana de los logros está hueca: por ahí se ve el mapa.
    vacio = a[..., 3] < 255
    vacio[:4], vacio[:, :4], vacio[h - 4:], vacio[:, w - 4:] = False, False, False, False
    if vacio.any():
        hueco = Image.fromarray((vacio * 255).astype("uint8")).resize(final.size, Image.Resampling.NEAREST)
        final.paste(im.convert("RGBA").resize(final.size, Image.Resampling.NEAREST), (0, 0), hueco)
    return final


def pestana(nombre, ancho, alto):
    """Una pestaña redondeada, unida al panel si es la elegida. Se dibuja como las de arriba y después se gira."""
    libro = nombre.startswith("recipe_book")
    lado = "left" if libro else next(x for x in ("top_", "above", "bottom_", "below", "left_", "right_") if f"tab_{x}" in nombre).strip("_")
    tumbada = lado in ("left", "right")
    w, h = (alto, ancho) if tumbada else (ancho, alto)
    elegida = nombre.endswith("_selected") or "_selected_" in nombre
    borde = (33 if elegida else 31) if libro else 28
    sale = 0 if elegida or libro else 4 if "advancements" in nombre else 2
    l = Lienzo(0, 0, w, h)
    l.caja(0, sale, w, h + 9, 5, (8, 13, 27))
    l.caja(0.7, sale + 0.7, w - 1.4, h + 9, 4.4, LINEA)
    l.caja(1.5, sale + 1.5, w - 3, h + 9, 3.7, TARJETA if not elegida else AZUL if lado in ("top", "above") else PANEL)
    im = l.lista()
    # Dentro del panel solo entra el fondo de la elegida; en las esquinas, también su contorno.
    ultima_parte = nombre.removesuffix("_selected").split("_")[-1]
    primera, ultima = ultima_parte in ("1", "left", "top"), ultima_parte in ("7", "right", "bottom")
    m = Image.new("L", im.size)
    m.paste(255, (0, 0, m.width, borde * E))
    if elegida:
        m.paste(255, (0 if primera else round(1.5 * E), 0, m.width - (0 if ultima else round(1.5 * E)), m.height))
    im.putalpha(ImageChops.multiply(im.getchannel("A"), m))
    if lado in ("bottom", "below", "right"):
        im = im.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
    return im.transpose(Image.Transpose.TRANSPOSE) if tumbada else im


def receta(filo):
    l = Lienzo(0, 0, 25, 25)
    l.caja(0.6, 0.6, 23.4, 23.4, 3.4, filo)
    l.caja(1.5, 1.5, 21.6, 21.6, 2.7, CASILLA)
    return l.lista()


def silueta(im):
    """Lo que dice qué va en una casilla vacía: un casco, un frasco. En el juego es gris oscuro y en nuestras casillas no se distingue: en blanco."""
    return Image.merge("RGBA", [Image.new("L", im.size, 255)] * 3 + [im.getchannel("A").point(lambda v: v * 200 // 255)])


def guardar(im, donde, liso=True):
    donde.parent.mkdir(parents=True, exist_ok=True)
    im.save(donde, optimize=True)
    if liso:
        donde.with_suffix(".png.mcmeta").write_text('{"texture": {"blur": true}}\n')


PANELES = ("anvil", "blast_furnace", "brewing_stand", "cartography_table", "crafter", "crafting_table", "dispenser", "enchanting_table", "furnace", "generic_54", "grindstone", "hopper", "horse", "inventory", "loom", "nautilus", "shulker_box", "smithing", "smoker",
           "stonecutter", "villager", "beacon", "creative_inventory/tab_inventory", "creative_inventory/tab_item_search", "creative_inventory/tab_items")
PISADOS = {"brewing_stand": ((78, 57, 18, 18), (101, 50, 18, 18)), "enchanting_table": ((59, 13, 110, 59),)}
#: Las piezas que se ponen encima, y con qué colores.
SUELTAS = {"container/creative_inventory/tab_": CHAPA, "container/creative_inventory/scroller": BOTON, "container/villager/scroller": BOTON, "container/loom/scroller": BOTON, "container/stonecutter/scroller": BOTON,
           "container/loom/pattern": BOTON, "container/stonecutter/recipe": BOTON, "container/anvil/text_field": VENTANA, "container/beacon/button": BOTON, 
           "container/villager/trade_arrow": ARTE, "container/crafter/disabled_slot": CHAPA, "recipe_book/": BOTON, "advancements/tab_": CHAPA, "social_interactions/background": CHAPA}


def main():
    for d in (DIBUJOS, PIEZAS):
        shutil.rmtree(d, ignore_errors=True)
    with zipfile.ZipFile(sys.argv[1]) as z:
        leer = lambda n: Image.open(io.BytesIO(z.read(DENTRO + n))).convert("RGBA")
        for n in (*PANELES, "../recipe_book", "../advancements/window"):
            q = n.removeprefix("../")
            im = leer(f"{q if n != q else 'container/' + n}.png")
            if q == "enchanting_table":
                im.paste((HUECO,) * 3, (60, 14, 168, 71))  # Un pergamino, que en el juego tapan los tres renglones.
            guardar(panel(im, ARTE if n == q else VENTANA, PISADOS.get(q, ())), DIBUJOS / f"{q}.png")
        for n in z.namelist():
            q = n.removeprefix(DENTRO + "sprites/")
            if q.startswith("container/slot/") and q.endswith(".png"):
                guardar(silueta(leer(f"sprites/{q}")), PIEZAS / q.removeprefix("container/"), False)
            elif q != n and q.endswith(".png"):
                for p, rampa in SUELTAS.items():
                    if q.startswith(p) and ("/tab_" in q or q.startswith("recipe_book/tab")):
                        guardar(pestana(q.removesuffix(".png"), *leer(f"sprites/{q}").size), PIEZAS / q.removeprefix("container/"))
                    elif q.startswith("recipe_book/slot_") and q.startswith(p):
                        guardar(receta((196, 74, 84) if "uncraftable" in q else (164, 204, 246)), PIEZAS / q)
                    elif q.startswith(p):
                        guardar(al_azul(leer(f"sprites/{q}"), rampa, any(k in q for k in ("scroller", "pattern", "stonecutter", "text_field"))), PIEZAS / q.removeprefix("container/"), False)
                        if n + ".mcmeta" in z.namelist():
                            (PIEZAS / (q.removeprefix("container/") + ".mcmeta")).write_bytes(z.read(n + ".mcmeta"))
    # Las casillas sueltas: la de la silla y la armadura de una montura, y las quince de su cofre.
    for n, columnas, filas in (("slot", 1, 1), ("horse/chest_slots", 5, 3)):
        l = Lienzo(0, 0, columnas * 18, filas * 18)
        l.caja(0, 0, columnas * 18, filas * 18, 3, TARJETA)
        for i in range(columnas * filas):
            l.caja(i % columnas * 18 + 0.7, i // columnas * 18 + 0.7, 16.6, 16.6, 2.6, CASILLA)
        guardar(l.lista(), PIEZAS / f"{n}.png")
    # Los tres renglones de la mesa de encantamientos: el que se puede elegir, el que no y el señalado.
    for n, borde, fondo in (("", LINEA, CASILLA), ("_disabled", PANEL, TARJETA), ("_highlighted", (214, 228, 250), (104, 138, 200))):
        l = Lienzo(0, 0, 108, 19)
        l.caja(0.3, 0.3, 107.4, 18.4, 3, borde)
        l.caja(1.1, 1.1, 105.8, 16.8, 2.3, fondo)
        guardar(l.lista(), PIEZAS / f"enchanting_table/enchantment_slot{n}.png")
    # El recuadro de cada efecto, junto al inventario.
    l = Lienzo(0, 0, 32, 32)
    l.caja(0, 0, 32, 32, 5, (8, 13, 27))
    l.caja(0.7, 0.7, 30.6, 30.6, 4.4, LINEA)
    l.caja(1.5, 1.5, 29, 29, 3.7, PANEL)
    for n in ("effect_background", "effect_background_ambient"):
        guardar(l.lista(), PIEZAS / f"inventory/{n}.png")
        (PIEZAS / f"inventory/{n}.png.mcmeta").write_text('{"texture": {"blur": true}, "gui": {"scaling": {"type": "nine_slice", "width": 32, "height": 32, "border": 6}}}\n')
    escritura("contenedor", 7.6, 11.6)


if __name__ == "__main__":
    main()
