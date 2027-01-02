#!/usr/bin/env python3
"""Lo que Geyser no traduce de los personajes y los rótulos de la ciudad, como entidades del paquete de servidor/bedrock.

    python3 herramientas/generar_bedrock.py

- persona: Ivy y los vecinos, con la misma skin y el mismo gorro que en Java, sus gestos, su nombre y la señal de las misiones.
- zona_ivy: los muebles de Ivy.
- rotulo: cada texto fijo de la ciudad, ya dibujado. En Bedrock los textos flotantes se ven a través de las paredes (Geyser, n.º 6876); una entidad sólida, no.
- ruleta: la tira de tarjetas de la Calvomática, con su marco, sus luces y sus focos.
- pieza: el regalo de Ivy y los velos de los portales.
- obra: las entradas de las parcelas, las estatuas, las peanas y los baúles.
- cielo: el bloque estrellado de los postes para ir de un barrio a otro.
- avioneta: la del cartel, que da vueltas sobre la plaza.

Sale todo de los modelos de Java y de calvoscraft/*.json, así que hay que ejecutarlo después de generar_ivy.py, de generar_vecinos.py
y de cambiar un rótulo de la ciudad. Los números que usa el servidor van a calvoscraft/bedrock.json.
"""
import itertools
import json
import math
import re
import shutil
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFont

import cartel_carrera
import cerdos
import esculpir_centinela
import esculpir_contrarreloj
import esculpir_juegos
import esculpir_salas
import esculpir_pirata
import generar_aspectos_familias as familias
import generar_aspectos_propios as propios
import generar_ademanes
import generar_iconos_objeto
import generar_juguetes
import generar_mochilas
import generar_postes
import generar_tarjetas
import iconos_bedrock
import tapete
import tocar_bedrock
import ver_bedrock
from criaturas import puesta
from generar_ivy import cara as cara_ivy
from plano_ciudad import BARRIOS
from plano_ciudad import datos as datos_ciudad

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
DATOS = RAIZ / "mod/src/main/resources/calvoscraft"
BEDROCK = RAIZ / "servidor/bedrock"
LETRA = RAIZ / "herramientas/letras/fredoka.ttf"
PREMIOS = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Premios.java").read_text()
K = 0.9375  # lo que encoge el juego a los jugadores
NOCHE = "(q.time_of_day < 0.23 || q.time_of_day > 0.77)"
P = lambda n: f"q.property('calvoscraft:{n}')"
r = lambda v: round(v, 3) + 0.0


# Un cartel que se vuelve hacia quien lo mira: sin la media vuelta se leería del revés.
DE_FRENTE = "q.camera_rotation(1) - q.body_y_rotation + 180"


def guardar(f, dato):
    f.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(dato, Image.Image):
        en_paleta(dato).save(f, optimize=True)
    else:
        f.write_text(json.dumps(dato, ensure_ascii=False, separators=(",", ":")) + "\n")


def en_paleta(im):
    """Con 256 colores como mucho pesa la mitad y no se nota. Lo que tiene partes translúcidas se queda como está."""
    puntos = np.array(im.convert("RGBA"))
    opaco = puntos[..., 3] > 0
    if (puntos[opaco][:, 3] < 255).any() or not opaco.any():
        return im
    vistos = puntos[opaco][:, :3]
    colores, cual = np.unique(vistos, axis=0, return_inverse=True)
    if len(colores) > 255:
        # La paleta sale solo de lo que se ve, sin contar el fondo.
        lado = int(len(vistos) ** 0.5) + 1
        lienzo = np.resize(vistos, (lado * lado, 3)).reshape(lado, lado, 3)
        q = Image.fromarray(lienzo).quantize(255, method=Image.Quantize.MEDIANCUT, kmeans=3, dither=Image.Dither.NONE)
        cual, colores = np.array(q).ravel()[:len(vistos)], np.array(q.getpalette()[:765]).reshape(-1, 3)
    numeros = np.zeros(opaco.shape, np.uint8)
    numeros[opaco] = cual.ravel() + 1
    sale = Image.fromarray(numeros)
    sale.putpalette([0, 0, 0, *(int(v) for v in colores.ravel())])
    sale.info["transparency"] = 0
    return sale


# --- De un modelo de Java a cubos de Bedrock ---------------------------------------------------------------------
# En sus geometrías la x va al revés que en un modelo de Java, y con ella los giros en x y en y. Las caras se llaman igual, y las de arriba y abajo van giradas media vuelta.

class Atlas:
    """Las texturas de un modelo, una debajo de otra. Las animadas van aparte, con todos sus fotogramas."""

    def __init__(self):
        self.sitios, self.alto, self.ancho = {}, 0, 0

    def poner(self, clave, im):
        if clave not in self.sitios:
            self.sitios[clave] = (self.alto, im)
            self.alto += im.height
            self.ancho = max(self.ancho, im.width)
        return self.sitios[clave][0]

    def imagen(self):
        im = Image.new("RGBA", (self.ancho, self.alto))
        for y, q in self.sitios.values():
            im.paste(q, (0, y))
        return im


def textura(ruta):
    return RES / f"textures/{ruta.split(':')[1]}.png"


@lru_cache
def abrir(f):
    return Image.open(f).convert("RGBA")


def cubos(ruta, atlas, escala=1.0, lugar=(0, 0, 0), animadas=None):
    """Los cubos de un modelo de Java, por capas: «fijo», «luz» (brilla) o el nombre de una textura animada. lugar: dónde cae el centro del modelo, en píxeles de Bedrock.
    ruta: con «@3» detrás, quieta en el cuarto fotograma de su dibujo."""
    ruta, _, fotograma = ruta.partition("@")
    modelo = json.loads((RES / f"models/item/{ruta}.json").read_text())
    tenidos = json.loads((RES / f"items/{ruta}.json").read_text())["model"].get("tints") if ruta.startswith("rotulo/") else None
    capas = {}
    for e in modelo["elements"]:
        a, b = ([(v - 8) * escala for v in e[q]] for q in ("from", "to"))
        base = {"origin": [r(lugar[0] - b[0]), r(lugar[1] + a[1]), r(lugar[2] + a[2])], "size": [r(b[i] - a[i]) for i in range(3)]}
        giro = e.get("rotation")
        if giro:
            g = {giro["axis"]: giro["angle"]} if "axis" in giro else giro
            if any(g.get(q) for q in "xyz"):
                o = [(v - 8) * escala for v in giro["origin"]]
                base["pivot"] = [r(lugar[0] - o[0]), r(lugar[1] + o[1]), r(lugar[2] + o[2])]
                base["rotation"] = [r(-g.get("x", 0)), r(-g.get("y", 0)), r(g.get("z", 0))]
        caras = {}
        for cara, c in e["faces"].items():
            clave = c["texture"][1:]
            f = textura(modelo["textures"][clave])
            meta = Path(f"{f}.mcmeta")
            im = abrir(f)
            if meta.exists() and animadas is not None:
                capa, y0 = clave, 0
                dato = json.loads(meta.read_text())["animation"]
                animadas[clave] = (im, dato["height"], [q["index"] for q in dato["frames"]], dato["frames"][0]["time"])
                im = im.crop((0, 0, im.width, dato["height"]))
            else:
                if meta.exists():  # aquí, quieta: en el primer fotograma, si no se pide otro
                    h = json.loads(meta.read_text())["animation"].get("height", im.width)
                    im = im.crop((0, h * int(fotograma or 0), im.width, h * int(fotograma or 0) + h))
                capa, y0 = "luz" if e.get("light_emission") else "fijo", atlas.poner(str(f), im)
            u0, v0, u1, v1 = c["uv"]
            if tenidos and "tintindex" in c and (u1 - u0) * im.width < 16 > (v1 - v0) * im.height:
                # El canto liso de un rótulo (generar_rotulos.py): Bedrock no tiñe las figuras, así que su color oscurecido va en el dibujo.
                k = tenidos[c["tintindex"]]["value"] & 255
                liso = tuple(v * k // 255 for v in im.getpixel((int((u0 + u1) / 32 * im.width), int((v0 + v1) / 32 * im.height)))[:3])
                im = Image.new("RGBA", (4, 4), (*liso, 255))
                y0, (u0, v0, u1, v1) = atlas.poner(str(liso), im), (4, 4, 12, 12)
            if cara in ("up", "down"):
                u0, v0, u1, v1 = u1, v1, u0, v0
            kx, ky = im.width / 16, im.height / 16
            caras.setdefault(capa, {})[cara] = {"uv": [r(u0 * kx), r(v0 * ky + y0)], "uv_size": [r((u1 - u0) * kx), r((v1 - v0) * ky)]}
        for capa, q in caras.items():
            capas.setdefault(capa, []).append({**base, "uv": q})
    return capas


def separar(c):
    """Bedrock dibuja las dos caras de una lámina estén de frente o de espaldas: en el mismo plano se mezclan a rayas. Se les deja una décima de píxel."""
    if isinstance(c.get("uv"), dict):
        for i, lados in enumerate((("east", "west"), ("up", "down"), ("north", "south"))):
            if c["size"][i] == 0 and all(q in c["uv"] for q in lados):
                c = {**c, "origin": [r(v - 0.05 * (k == i)) for k, v in enumerate(c["origin"])], "size": [0.1 if k == i else v for k, v in enumerate(c["size"])]}
    return c


#: Lo que crece cada lámina por lado, en píxeles. Con más, el canto de una asoma por delante de la de al lado: una línea fina en cada junta, muy visible en la mano.
SOLAPE = 0.006
#: A lo ancho y a lo alto del dibujo de cada cara.
ANCHO_Y_ALTO = {"east": (2, 1), "west": (2, 1), "north": (0, 1), "south": (0, 1), "up": (0, 2), "down": (0, 2)}


def esculpida(cubos, cristal=False):
    """Las láminas de una escultura, un pelo más anchas: en Bedrock se ve una línea de puntos entre dos que solo se tocan. Su dibujo crece con ellas, que tiene un punto de borde:
    estirado, cada color se saldría de su sitio y asomaría en las juntas. El material transparente solo dibuja la cara de delante: el cristal lleva también la de atrás."""
    lista = []
    for c in cubos:
        caras, mide = c["uv"], c["size"]
        if 0 in mide and all(v >= 1 and abs(v - round(v)) < 0.01 for q in caras.values() for v in q["uv"]):
            caras = {}
            for cara, q in c["uv"].items():
                mas = [t * SOLAPE / mide[e] if mide[e] else 0 for t, e in zip(q["uv_size"], ANCHO_Y_ALTO[cara])]
                caras[cara] = {"uv": [r(v - m) for v, m in zip(q["uv"], mas)], "uv_size": [r(t + 2 * m) for t, m in zip(q["uv_size"], mas)]}
        c = {**c, "origin": [r(v - SOLAPE * (t > 0)) for v, t in zip(c["origin"], mide)], "size": [r(t + 2 * SOLAPE * (t > 0)) for t in mide], "uv": caras}
        lista.append(c)
        if cristal:
            lista += [{**c, "uv": {OPUESTA[cara]: uv}} for cara, uv in caras.items()]
    return lista


def sin_asomar(im, cubos):
    """
    Lo que una lámina lleva pintado por dentro (Escultura._dibujo) llega hasta el plano de la cara que lo tapa, y en la mano asoma por ella en una fila de puntos.
    Ese último punto no lo ve nadie: se quita. Solo si es del color del relleno y hay otra lámina delante.
    """
    puntos, hojas, delante = np.array(im.convert("RGBA")), [], {}
    for c in cubos:
        if sum(t == 0 for t in c["size"]) != 1 or c.get("rotation") or len(c["uv"]) != 1:
            continue
        (cara, q), = c["uv"].items()
        if not all(v >= 1 and abs(v - round(v)) < 0.01 for v in q["uv"]):
            continue
        ((esquina, a, b), _, _, _, _), = ver_bedrock.quads({"bones": [{"name": "q", "pivot": [0, 0, 0], "cubes": [c]}]}, im)
        eje, (w, h) = c["size"].index(0), (round(v) for v in q["uv_size"])
        # Cada punto de la hoja, en su sitio de la figura.
        i, j = np.meshgrid((np.arange(abs(w)) + 0.5) / abs(w), (np.arange(abs(h)) + 0.5) / abs(h))
        lugar = esquina + i[..., None] * (a - esquina) + j[..., None] * (b - esquina)
        u = round(q["uv"][0]) + (np.arange(abs(w)) if w > 0 else -1 - np.arange(abs(w)))
        v = round(q["uv"][1]) + (np.arange(abs(h)) if h > 0 else -1 - np.arange(abs(h)))
        otros, hacia = [e for e in range(3) if e != eje], 1 if cara in ("up", "south", "east") else -1
        claves = np.round(lugar[..., otros] * 8).astype(int)
        hojas.append((cara, np.ix_(v, u), claves, hacia * lugar[0, 0, eje]))
        mapa = delante.setdefault(cara, {})
        for k in map(tuple, claves[puntos[np.ix_(v, u)][..., 3] > 127]):
            mapa[k] = max(mapa.get(k, -99), hacia * lugar[0, 0, eje])
    for cara, donde, claves, plano in hojas:
        z = puntos[donde].astype(int)
        lleno = z[..., 3] > 127
        relleno = None
        for color in {tuple(k) for k in z[lleno][:, :3]}:
            suyo = lleno & (z[..., :3] == color).all(-1)
            resto = lleno & ~suyo
            if resto.any() and (np.abs(z[resto][:, :3].mean(0) - color) <= 2.2).all():
                relleno = suyo
                break
        if relleno is None:
            continue
        vacio = np.pad(~lleno, 1, constant_values=True)
        filo = vacio[:-2, 1:-1] | vacio[2:, 1:-1] | vacio[1:-1, :-2] | vacio[1:-1, 2:]
        for y, x in zip(*np.nonzero(relleno & filo)):
            if delante[cara].get(tuple(claves[y, x]), -99) > plano + 0.01:
                z[y, x] = 0
        puntos[donde] = z
        # El borde de alrededor repite el de la hoja.
        y, x = donde[0].ravel(), donde[1].ravel()
        orden = puntos[y.min():y.max() + 1, x.min():x.max() + 1]
        puntos[y.min() - 1:y.max() + 2, x.min() - 1:x.max() + 2] = np.pad(orden, ((1, 1), (1, 1), (0, 0)), mode="edge")
    return Image.fromarray(puntos)


OPUESTA = {a: b for q in (("east", "west"), ("up", "down"), ("north", "south")) for a, b in (q, q[::-1])}


#: Las figuras de una lista que miden mucho más que las demás van en otra entidad, con otro hueco (ver mismo_hueco y FigurasBedrock.Figura).
def talla(modelo):
    return "_juguete" if modelo in generar_juguetes.EN_BEDROCK else "_juego" if modelo.startswith("juego/") else "_rotulo" if modelo.startswith(("rotulo/", "arma/")) and not modelo.startswith("rotulo/hito_") else "_grande" if modelo.startswith(("calvomatica/", "glorieta/", "portal/", "carnaval/guirnalda", "carnaval/farolillos", "carnaval/globos", "descartada/", "monumento/", "suerte/aro", "suerte/bote", "suerte/mesa", "suerte/postes", "suerte/cartel", "suerte/podio", "casino/letrero", "casino/pantalla", "casino/mega", "casino/veta", "casino/caida", "rotulo/hito_", "fiesta/papel", "fiesta/pista", "fiesta/ecualizador")) else ""


def geometria(nombre, ancho, alto, huesos, ve=(4, 4, 1.5)):
    huesos = [{**h, "cubes": [separar(c) for c in h["cubes"]]} if "cubes" in h else h for h in huesos]
    return {"description": {"identifier": f"geometry.calvoscraft.{nombre}", "texture_width": ancho, "texture_height": alto,
                            "visible_bounds_width": ve[0], "visible_bounds_height": ve[1], "visible_bounds_offset": [0, ve[2], 0]}, "bones": huesos}


def mismo_hueco(formas):
    """
    Lo que mide una figura para saber si se ve. El juego no mira la forma que le toca a cada una, sino siempre la misma de su lista:
    si no miden todas igual, la grande desaparece al mirar hacia abajo aunque se siga teniendo delante. Por eso las de una misma entidad llevan aquí la medida que las abarca a todas, en cualquier giro.
    """
    puntos = [[c["origin"][i] + c["size"][i] * t for i, t in enumerate(q)] for f in formas for h in f["bones"] for c in h.get("cubes", ()) for q in itertools.product((0, 1), repeat=3)]
    ancho = max(math.hypot(x, z) for x, _, z in puntos) / 8 + 0.5
    abajo, arriba = min(y for _, y, _ in puntos), max(y for _, y, _ in puntos)
    for f in formas:
        f["description"].update(visible_bounds_width=r(ancho), visible_bounds_height=r((arriba - abajo) / 16 + 0.5), visible_bounds_offset=[0, r((arriba + abajo) / 32), 0])
    return formas


def entidad(nombre, formas, dibujos, pintores, materiales=None, animaciones=None, mandos=None, **resto):
    """formas y dibujos: listas, sin repetir, de lo que puede elegir el servidor. dibujos puede traer también dónde está cada uno."""
    if "scripts" in resto:
        # Una lista vacía, el juego la da por un error.
        resto["scripts"] = {q: v for q, v in resto["scripts"].items() if v}
    guardar(BEDROCK / f"entity/{nombre}.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
        "identifier": f"calvoscraft:{nombre}", "materials": materiales or {"default": "entity_alphatest"},
        "textures": dibujos if isinstance(dibujos, dict) else {d: f"textures/entity/{nombre}/{d}" for d in dibujos}, "geometry": {f: f"geometry.calvoscraft.{nombre}.{f}" for f in formas},
        **({"animations": {**{a: f"animation.calvoscraft.{nombre}.{a}" for a in animaciones}, **{m: f"controller.animation.calvoscraft.{nombre}.{m}" for m in mandos or ()}}} if animaciones else {}), **resto,
        "render_controllers": [f"controller.render.calvoscraft.{nombre}_{p}" for p in pintores]}}})
    guardar(BEDROCK / f"render_controllers/{nombre}.render_controllers.json", {"format_version": "1.10.0", "render_controllers": {f"controller.render.calvoscraft.{nombre}_{p}": q for p, q in pintores.items()}})
    if animaciones:
        guardar(BEDROCK / f"animations/{nombre}.animation.json", {"format_version": "1.8.0", "animations": {f"animation.calvoscraft.{nombre}.{a}": q for a, q in animaciones.items()}})
    if mandos:
        guardar(BEDROCK / f"animation_controllers/{nombre}.animation_controllers.json", {"format_version": "1.10.0", "animation_controllers": {f"controller.animation.calvoscraft.{nombre}.{m}": q for m, q in mandos.items()}})


def fotogramas(entidad, clave, tira, alto, tics):
    """
    Los fotogramas de una tira, cada uno en su archivo, y lo que tiene que llevar el pintor para irlos pasando.
    La otra manera, «uv_anim», no hace nada con los materiales de serie: el juego dibuja la tira entera, aplastada.
    """
    n = tira.height // alto
    for viejo in (BEDROCK / f"textures/entity/{entidad}").glob(f"{clave}*.png"):
        if re.fullmatch(rf"{clave}(_\d+)?", viejo.stem):
            viejo.unlink()
    for i in range(n):
        guardar(BEDROCK / f"textures/entity/{entidad}/{clave}_{i}.png", tira.crop((0, i * alto, tira.width, (i + 1) * alto)))
    lista = f"Array.{clave}"
    return {f"{clave}_{i}": f"textures/entity/{entidad}/{clave}_{i}" for i in range(n)}, {
        "arrays": {"textures": {lista: [f"Texture.{clave}_{i}" for i in range(n)]}}, "textures": [f"{lista}[math.mod(math.floor(q.life_time * {20 / tics:g}), {n})]"]}


#: En el Casino. Con más, el blanco deslumbra.
SALA = 40


def luce(f, cuanto=110):
    """Para que ese dibujo tenga luz propia también con los gráficos avanzados."""
    guardar(f.with_name(f.stem + ".texture_set.json"), {"format_version": "1.16.100", "minecraft:texture_set": {"color": f.stem, "metalness_emissive_roughness": [0, cuanto, 255]}})


def solo(*capas):
    """Que ese pintor dibuje nada más que los huesos de esas capas."""
    return [{"*": False}] + [{c: True} for c in capas]


def brillo(de_dia=1.0, de_noche=0.86):
    """Luz propia, algo más baja de noche."""
    k = f"{NOCHE} ? {de_noche} : {de_dia}"
    return {"ignore_lighting": True, "color": {"r": k, "g": k, "b": k, "a": "1"}}


# --- Letras ----------------------------------------------------------------------------------------------------

COLORES = {"0": (0, 0, 0), "6": (255, 170, 0), "a": (85, 255, 85), "b": (85, 255, 255), "c": (255, 85, 85), "d": (255, 85, 255), "e": (255, 255, 85), "f": (255, 255, 255)}
FINURA = 5  # píxeles del dibujo por cada píxel de la letra de Minecraft

TILDES = 3


def medir(texto):
    """Lo que ocupa un texto en negrita en Java: el mismo cálculo que Globo.medir."""
    n = 0
    for c in texto:
        n += 1 + (2 if c in "!',.:;i|¡·" else 3 if c in "`lí‘’" else 4 if c in " \"()*I[]t{}Í" else 5 if c in "<>fkªº“”" else 7 if c in "@~«»–€" else 6)
    return n


def fuente(alto, grosor=700):
    f = ImageFont.truetype(str(LETRA), alto)
    try:
        f.set_variation_by_axes([grosor, 100][:len(f.get_variation_axes())])
    except OSError:
        pass
    return f


def letrero(texto, color=(255, 255, 255), fondo=None):
    """El texto en la misma caja que ocupa en Java, 10 píxeles por línea, y 3 más arriba para las tildes. Con filo oscuro, para que se lea sobre cualquier pared."""
    lineas = texto.split("\n")
    ancho, alto = max(map(medir, lineas)) + 2, 10 * len(lineas) + TILDES
    im = Image.new("RGBA", (ancho * FINURA, alto * FINURA), (*fondo, 255) if fondo else (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    f = fuente(round(9.6 * FINURA))
    filo = 0 if fondo else round(0.75 * FINURA)
    while max(d.textlength(q, font=f) for q in lineas) + 2 * filo > im.width:
        f = fuente(f.size - 1)
    for i, q in enumerate(lineas):
        d.text((im.width / 2, (i * 10 + TILDES + 7.9) * FINURA), q, fill=(*color, 255), font=f, anchor="ms", stroke_width=filo, stroke_fill=(24, 20, 34, 255))
    return im, ancho, alto


def etiqueta(texto, color):
    """Un nombre sobre su fondo redondeado, como los de Java."""
    n = 4
    f = fuente(10 * n, 600)
    ancho = round(f.getlength(texto)) + 12 * n
    im = Image.new("RGBA", (ancho, 16 * n))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, ancho - 1, 16 * n - 1), 5 * n, fill=(30, 26, 44, 255))
    d.text((ancho / 2, 11.6 * n), texto, fill=(*color, 255), font=f, anchor="ms")
    return im


def globo(texto):
    """Lo mismo, con los colores de Texto y las líneas ya partidas. Mide lo que en Java: 10 píxeles por línea y 3 de margen. «¤» es la moneda dibujada."""
    lineas = [[(c or "f", q) for c, q in re.findall(r"(?:&([0-9a-f]))?(?:&l)?([^&]+)", s)] for s in texto.split("\n")]
    n = 6
    f = fuente(10 * n, 600)
    moneda = Image.open(RES / "textures/gui/monedas/moneda.png").convert("RGBA")
    moneda = moneda.resize((round(13 * n * moneda.width / moneda.height), 13 * n), Image.Resampling.LANCZOS)
    mide = lambda q: f.getlength(q.replace("¤", "")) + q.count("¤") * (moneda.width + n)
    anchos = [sum(mide(q) for _, q in s) for s in lineas]
    im = Image.new("RGBA", (round(max(anchos)) + 12 * n, (len(lineas) * 10 + 6) * n))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, im.width - 1, im.height - 1), 5 * n, fill=(30, 26, 44, 255))
    for i, (s, ancho) in enumerate(zip(lineas, anchos)):
        x = (im.width - ancho) / 2
        for c, q in s:
            for k, parte in enumerate(q.split("¤")):
                if k:
                    im.alpha_composite(moneda, (round(x) + (0 if parte else n), round((i * 10 + 8) * n - moneda.height / 2)))
                    x += moneda.width + n
                d.text((x, (i * 10 + 11.4) * n), parte, fill=(*COLORES[c], 255), font=f, anchor="ls")
                x += f.getlength(parte)
    return im, im.width / n, im.height / n


def globos():
    """Los que siempre dicen lo mismo: (texto, tamaño, si se vuelve hacia quien mira). Tienen que coincidir con lo que pone Globo en Bedrock."""
    niveles = {k: (nombre, color[1]) for k, nombre, color in re.findall(r'(PELUSILLA|MECHON|MELENA|CALVA)\("[^"]+", "([^"]+)", "(&\w)"', PREMIOS)}
    assert len(niveles) == 4
    return [("Nube", 1, True), *(("&eToca &fla cabeza", e, False) for e in (1.55, 1.1)), ("&eToca &faquí para subir", 1.1, True)] + [(f"&{niveles[q][1]}¡{niveles[q][0]}!\n&{niveles[q][1]}{nombre}", 1.5, True) for q, nombre, _ in generar_tarjetas.premios()] + [(f"&e&l{t}\n&e&lToca &faquí", 0.8, True) for t in re.findall(r'new Servicio\("([^"]+)"', (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Servicios.java").read_text())] + monedas_suerte() + monedas_mesas() + bedrock_maquinas.textos()


def monedas_suerte():
    """Lo que se paga y lo que se gana en las tragaperras y en la rueda, menos el bote, que cambia: ver «cuenta» y «resultado» en Suerte.java."""
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Suerte.java").read_text()
    lista = lambda n: [int(q) for q in re.search(rf"\b{n} = \{{(.+?)\}};", java)[1].split(",")]
    tres, dos, apuestas = lista("TRES"), lista("DOS"), sorted({int(q) for q in re.findall(r'new Tema\("\w+", (\d+)', java)})
    assert apuestas == [10, 25, 50]
    premios = {(v * a, 1.3) for v in tres[1:4] for a in apuestas} | {(v * a, 1.1) for v in {*tres[4:], *dos} - {0} for a in apuestas}
    rueda = {(v, 2) for v in lista("GAJOS") if v > 0}
    pagos = [(f"&c&l-{a}¤", 0.8, True) for a in apuestas] + [(f"&c&l-{re.search(r'PRECIO_RUEDA = (.+?);', java)[1]}¤", 1.6, True)]
    fichas = re.search(r"TIRADAS_FICHA = (\d+);", java)[1]
    avisos = [(t, 2, True) for t in (f"&d&l{fichas} TIRADAS GRATIS\n&fpara la Calvomática", "&f&lSUERTE\n&fla próxima vez", "&a&l¡OTRA VEZ!")] + [("&d&l+1 TIRADA GRATIS\n&fpara la Calvomática", 0.8, True)]
    return pagos + [(f"&a&l+{v}¤", e, True) for v, e in sorted(premios | rueda, key=lambda q: q[::-1])] + avisos


def senales():
    """«!», entregar y buscar: los tres signos que llevan encima los vecinos, uno al lado del otro."""
    n = 64
    im = Image.new("RGBA", (3 * n, n))
    d = ImageDraw.Draw(im)
    for i, c in enumerate(((255, 190, 40), (96, 224, 112), (92, 222, 250))):
        d.ellipse((i * n + 3, 3, (i + 1) * n - 4, n - 4), fill=(30, 26, 44, 255), outline=(*c, 255), width=5)
    d.rounded_rectangle((28, 14, 35, 37), 3, fill=(255, 190, 40, 255)), d.ellipse((27, 42, 36, 51), fill=(255, 190, 40, 255))
    d.line([(n + 17, 33), (n + 28, 44), (n + 47, 21)], fill=(96, 224, 112, 255), width=8, joint="curve")
    d.polygon([(2 * n + 16, 23), (2 * n + 48, 23), (2 * n + 32, 47)], fill=(92, 222, 250, 255))
    return im


def plancha(x, y, z, ancho, alto, u, v, w, h):
    """Una lámina de pie, centrada en x, con la base en y. Solo lleva la cara de delante: con dos en el mismo plano, el texto y su reverso se mezclan."""
    return {"origin": [r(x - ancho / 2), r(y), r(z)], "size": [r(ancho), r(alto), 0], "uv": {"north": {"uv": [u, v], "uv_size": [w, h]}}}


# --- Ivy y los vecinos -------------------------------------------------------------------------------------------

def cuerpo(fino):
    """El de cualquier jugador, con las dos capas de la skin."""
    b = 3 if fino else 4
    def hueso(n, eje, x, y, z, w, h, d, uv, fuera, hincha, padre=None):
        c = {"origin": [x, y, z], "size": [w, h, d]}
        return {"name": n, **({"parent": padre} if padre else {}), "pivot": eje, "cubes": [{**c, "uv": uv}, {**c, "uv": fuera, "inflate": hincha}]}
    return [
        {"name": "raiz", "pivot": [0, 0, 0]}, {"name": "cintura", "parent": "raiz", "pivot": [0, 12, 0]},
        hueso("body", [0, 24, 0], -4, 12, -2, 8, 12, 4, [16, 16], [16, 32], 0.25, "cintura"),
        hueso("head", [0, 24, 0], -4, 24, -4, 8, 8, 8, [0, 0], [32, 0], 0.5, "cintura"),
        hueso("rightArm", [-5, 22, 0], -4 - b, 12, -2, b, 12, 4, [40, 16], [40, 32], 0.25, "cintura"),
        hueso("leftArm", [5, 22, 0], 4, 12, -2, b, 12, 4, [32, 48], [48, 48], 0.25, "cintura"),
        {"name": "rightItem", "parent": "rightArm", "pivot": [-6, 15, 1], "locators": {"lead_hold": [-6, 15, 1]}},
        hueso("rightLeg", [-1.9, 12, 0], -4, 0, -2, 4, 12, 4, [0, 16], [0, 32], 0.25, "raiz"),
        hueso("leftLeg", [1.9, 12, 0], 0, 0, -2, 4, 12, 4, [16, 48], [0, 48], 0.25, "raiz"),
    ]


CARAS_IVY = {"": ("abiertos", "sonrisa", "cerrados", "sonrisa"), "contenta": ("abiertos", "abierta", "cerrados", "abierta"), "feliz": ("felices", "abierta", "felices", "abierta"),
             "guino": ("abiertos", "media", ("abiertos", "cerrados"), "media"), "sueno": ("medio", "sonrisa", "cerrados", "sonrisa"), "sorpresa": ("abiertos", "o", "cerrados", "o")}


def personas():
    voces = json.loads((DATOS / "vecinos.json").read_text())
    gente = [("ivy", voces["ivy"]["nombre"], 2.12, (92, 255, 200))] + [(v["id"], v["nombre"], v["alto"] - 0.36, (255, 255, 255)) for v in voces["vecinos"]]
    de_puesto = [v["id"] for v in voces["vecinos"] if "puesto" in v and "mesa" not in v]
    # Quienes trabajan en el Party Club Sahur: sin nombre ni gorro.
    del_club = ("portero", "camarera")
    gente += [(q, "", 1.9, (255, 255, 255)) for q in del_club]
    de_puesto += del_club
    # Las skins: seis caras de Ivy con los ojos abiertos y cerrados, y una de cada vecino.
    dibujos, pieles = [], Image.open(RAIZ / "herramientas/ivy_skin.png").convert("RGBA")
    for nombre, (o1, b1, o2, b2) in CARAS_IVY.items():
        for paso, (ojos, boca) in enumerate(((o1, b1), (o2, b2))):
            im = pieles.copy()
            im.paste(cara_ivy(ojos, boca), (8, 8))
            dibujos.append(f"ivy_{nombre or 'normal'}_{paso}")
            guardar(BEDROCK / f"textures/entity/persona/{dibujos[-1]}.png", im)
    de_ivy = len(dibujos)
    # Los nombres y las señales, en una sola imagen.
    nombres = [etiqueta(n, c) for _, n, _, c in gente]
    signos = senales()
    letras = Image.new("RGBA", (max(q.width for q in [*nombres, signos]), sum(q.height for q in nombres) + signos.height))
    letras.paste(signos, (0, 0))
    y, sitios = signos.height, []
    for q in nombres:
        letras.paste(q, (0, y))
        sitios.append((y, q.width, q.height))
        y += q.height
    guardar(BEDROCK / "textures/entity/persona/letras.png", letras)

    formas, gorros, rotulos = [], [], []
    lado = letras.size
    for (quien, _, alto, _), (y, w, h) in zip(gente, sitios):
        huesos = cuerpo(quien == "ivy")
        if quien != "ivy":
            guardar(BEDROCK / f"textures/entity/persona/{quien}.png", Image.open(RES / f"textures/entity/vecino_{quien}.png").convert("RGBA"))
            dibujos.append(quien)
        formas.append(geometria(f"persona.{quien}", 64, 64, huesos, (3, 4, 1.5)))
        # El gorro: la cabeza de Java va a 0,625 y su centro está a 28 píxeles.
        atlas = Atlas()
        if quien in ("ivy", *del_club):
            capas = {}
            atlas.poner("nada", Image.new("RGBA", (8, 8)))
        else:
            capas = cubos(f"vecinos/{quien}", atlas, 0.625, (0, 28, 0))
        guardar(BEDROCK / f"textures/entity/persona/gorro_{quien}.png", atlas.imagen())
        esqueleto = [{q: v for q, v in x.items() if q != "cubes"} for x in huesos]
        gorros.append(geometria(f"persona.gorro_{quien}", atlas.ancho, atlas.alto, esqueleto + [{"name": f"g_{c}", "parent": "head", "pivot": [0, 24, 0], "cubes": q} for c, q in capas.items()], (3, 4, 1.5)))
        # El nombre y, encima, la señal. En Java, 40 píxeles de letra son un bloque; el dibujo lleva 4 por cada uno.
        m = 0.8 * 16 / 40 / 4 / K
        base = alto * 16 / K
        cartel = [{"name": "cartel", "pivot": [0, r(base), 0]}]
        if quien not in de_puesto:  # el suyo va en el mostrador
            cartel.append({"name": "nombre", "parent": "cartel", "pivot": [0, 0, 0], "cubes": [plancha(0, base, 0, w * m, h * m, 0, y, w, h)]})
            for i in range(3):
                cartel.append({"name": f"senal_{i + 1}", "parent": "cartel", "pivot": [0, 0, 0], "cubes": [plancha(0, base + h * m + 0.8, 0, 8.4, 8.4, i * 64, 0, 64, 64)]})
        rotulos.append(geometria(f"persona.cartel_{quien}", *lado, cartel, (3, 5, 2)))
    todas = formas + gorros + rotulos
    for q in todas:  # De los pies a la punta del gorro, con los brazos extendidos.
        q["description"].update(visible_bounds_width=3, visible_bounds_height=5, visible_bounds_offset=[0, 2, 0])
    guardar(BEDROCK / "models/entity/persona.geo.json", {"format_version": "1.12.0", "minecraft:geometry": todas})

    ids = [q[0] for q in gente]
    lista = lambda clase, prefijo: [f"{clase}.{prefijo}{q}" for q in ids]
    cual = P("cual")
    paso = "math.cos(q.modified_distance_moved * 38.17) * math.min(q.modified_move_speed, 1)"
    gesto = lambda n: f"{P('gesto')} == {n}"
    onda = "math.sin(q.life_time * 720)"
    # Los de los vecinos; de 1 a 4, los de Ivy. El primer número, el mismo que en Reaccion.java.
    ademanes, mando = generar_ademanes.bedrock(16)
    entidad(
        "persona", [q["description"]["identifier"].split("persona.")[1] for q in formas + gorros + rotulos], [*dibujos, *(f"gorro_{q}" for q in ids), "letras"],
        {
            "cuerpo": {"arrays": {"geometries": {"Array.formas": lista("Geometry", "")}, "textures": {"Array.pieles": [f"Texture.{d}" for d in dibujos]}},
                       "geometry": f"Array.formas[{cual}]", "materials": [{"*": "Material.default"}],
                       # Parpadea cada cuatro segundos.
                       "textures": [f"Array.pieles[{cual} == 0 ? {P('cara')} * 2 + (math.mod(q.life_time, 4) > 3.85 ? 1 : 0) : {cual} + {de_ivy - 1}]"]},
            **{f"gorro_{c}": {"arrays": {"geometries": {"Array.formas": lista("Geometry", "gorro_")}, "textures": {"Array.pieles": lista("Texture", "gorro_")}},
                              "geometry": f"Array.formas[{cual}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.pieles[{cual}]"],
                              "part_visibility": solo(f"g_{c}"), **(brillo() if c == "luz" else {})} for c in ("fijo", "luz")},
            "cartel": {"arrays": {"geometries": {"Array.formas": lista("Geometry", "cartel_")}}, "geometry": f"Array.formas[{cual}]", "materials": [{"*": "Material.default"}], "textures": ["Texture.letras"],
                       "part_visibility": [{"*": True}, {"nombre": "q.distance_from_camera < 16"}] + [{f"senal_{i}": f"{P('senal')} == {i} && q.distance_from_camera < 40"} for i in (1, 2, 3)], **brillo(1, 0.95)},
        },
        animaciones={
            "mirar": {"loop": True, "bones": {"head": {"rotation": ["q.target_x_rotation", "q.target_y_rotation", 0]}}},
            "andar": {"loop": True, "bones": {
                "rightArm": {"rotation": [f"-({paso}) * 45", 0, 0]}, "leftArm": {"rotation": [f"({paso}) * 45", 0, 0]},
                "rightLeg": {"rotation": [f"({paso}) * 50", 0, 0]}, "leftLeg": {"rotation": [f"-({paso}) * 50", 0, 0]}}},
            "respirar": {"loop": True, "bones": {
                "rightArm": {"rotation": ["math.sin(q.life_time * 76) * 2", 0, "math.cos(q.life_time * 103) * 2 + 3"]}, "leftArm": {"rotation": ["-math.sin(q.life_time * 76) * 2", 0, "-math.cos(q.life_time * 103) * 2 - 3"]}}},
            "en_mano": {"loop": True, "bones": {"rightArm": {"rotation": [-18, 0, 0]}}},
            "saludo": {"loop": True, "bones": {"rightArm": {"rotation": [0, 0, f"122 + {onda} * 18"]}, "head": {"rotation": [0, 0, 5]}}},
            "fiesta": {"loop": True, "bones": {
                "raiz": {"position": [0, "math.abs(math.sin(q.life_time * 257)) * 5", 0]},
                "rightArm": {"rotation": [0, 0, f"150 + {onda} * 12"]}, "leftArm": {"rotation": [0, 0, f"-150 - {onda} * 12"]}}},
            "jugar": {"loop": True, "bones": {"rightArm": {"rotation": ["-62 + math.sin(q.life_time * 510) * 6", 0, 0]}, "leftArm": {"rotation": ["-55 - math.sin(q.life_time * 430) * 5", 0, 0]}}},
            "ritmo": {"loop": True, "bones": {"head": {"rotation": [0, 0, "math.sin(q.life_time * 300) * 7"]}}},
            # El cartel mira siempre a quien lo lee. De cerca encoge: si no, a dos pasos ocupa media pantalla.
            "cartel": {"loop": True, "bones": {"cartel": {"rotation": [0, DE_FRENTE, 0], "scale": "math.clamp(q.distance_from_camera / 5, 0.35, 1)"}}},
            **ademanes,
        },
        mandos={"ademan": mando},
        scripts={"scale": str(K), "animate": ["mirar", "andar", "respirar", {"en_mano": f"{cual} > 0"}, {"saludo": gesto(1)}, {"fiesta": gesto(2)}, {"jugar": gesto(3)}, {"ritmo": gesto(4)}, "ademan", "cartel"]},
        enable_attachables=True,
    )
    return {"personas": ids, "caras": list(CARAS_IVY)}


# --- La zona de Ivy ---------------------------------------------------------------------------------------------

def zona():
    ejes = json.loads((DATOS / "ivy.json").read_text())
    fuente_java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/Ivy.java").read_text()
    # mueble("escritorio", 0, -3.15, 0, 1, eje("escritorio", 1)): las medidas son las del propio juego.
    muebles = [(m[1], *(float(m[i].rstrip("F")) for i in (2, 3, 4, 5)), m[6]) for m in re.finditer(r'mueble\("(\w+)", ([\d.-]+), ([\d.-]+), ([\d.-]+), ([\d.F]+), (.+)\);', fuente_java)]
    assert len(muebles) == 5, muebles
    atlas, animadas, huesos = Atlas(), {}, [{"name": "todo", "pivot": [0, 0, 0]}]
    for nombre, lado, frente, giro, escala, alto in muebles:
        sube = float(alto.rstrip("F")) * 16 if nombre == "suelo" else ejes[nombre][1] * escala
        lugar = (lado * 16, sube, -frente * 16)
        for capa, q in cubos(f"ivy/{nombre}", atlas, escala, lugar, animadas).items():
            huesos.append({"name": f"{nombre}_{capa}", "parent": "todo", "pivot": [r(lugar[0]), 0, r(lugar[2])], **({"rotation": [0, r(giro), 0]} if giro else {}), "cubes": q})
    ve = (12, 6, 2)
    formas = [geometria("zona_ivy.muebles", atlas.ancho, atlas.alto, huesos, ve)]
    guardar(BEDROCK / "textures/entity/zona_ivy/muebles.png", atlas.imagen())
    pinta = {
        "fijo": {"geometry": "Geometry.muebles", "materials": [{"*": "Material.default"}], "textures": ["Texture.muebles"], "part_visibility": solo("*_fijo")},
        "luz": {"geometry": "Geometry.muebles", "materials": [{"*": "Material.default"}], "textures": ["Texture.muebles"], "part_visibility": solo("*_luz"), **brillo()},
    }
    dibujos = {"muebles": "textures/entity/zona_ivy/muebles"}
    for clave, (im, alto, orden, tics) in animadas.items():
        assert orden == list(range(len(orden)))
        suyos, pasa = fotogramas("zona_ivy", clave, im, alto, tics)
        dibujos |= suyos
        # La misma forma, con las medidas de un fotograma.
        formas.append(geometria(f"zona_ivy.{clave}", im.width, alto, [huesos[0]] + [q for q in huesos if q["name"].endswith("_" + clave)], ve))
        pinta[clave] = {"geometry": f"Geometry.{clave}", "materials": [{"*": "Material.default"}], **pasa, **(brillo() if clave != "aire" else {})}
    # Cada animada tiene su forma; de la común se quitan.
    formas[0]["bones"] = [q for q in huesos if q["name"].rsplit("_", 1)[-1] in ("todo", "fijo", "luz")]
    guardar(BEDROCK / "models/entity/zona_ivy.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    entidad("zona_ivy", ["muebles", *animadas], dibujos, pinta, animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["giro"]})


# --- Los rótulos ------------------------------------------------------------------------------------------------

def rotulos():
    """Cada uno mide lo mismo que en Java. El servidor los busca por su texto y su tamaño; si falta alguno, se ve como texto flotante."""
    textos = [(q["t"], q["e"], (255, 255, 255), None, False) for q in datos_ciudad()["neones"] if "m" not in q]
    textos += [(" LA CALVOMÁTICA ", 3, COLORES["6"], (16, 17, 20), True)]
    puestos = {v["id"]: v["nombre"] for v in json.loads((DATOS / "vecinos.json").read_text())["vecinos"] if "puesto" in v and "mesa" not in v}
    claves, formas, dibujos, hechos, gira = {}, [], [], {}, []
    # El 0 no dibuja nada.
    vacio = geometria("rotulo.nada", 16, 16, [{"name": "todo", "pivot": [0, 0, 0]}])
    formas.append(vacio)
    guardar(BEDROCK / "textures/entity/rotulo/nada.png", Image.new("RGBA", (16, 16)))
    lista = [("nada", "nada")]

    def uno(clave, im, ancho, alto, vueltas):
        if clave in claves:
            return
        n = f"r{len(claves) + 1}"
        puntos = (im.size, im.tobytes())
        if puntos not in hechos:
            hechos[puntos] = n
            dibujos.append(n)
            guardar(BEDROCK / f"textures/entity/rotulo/{n}.png", im)
        formas.append(geometria(f"rotulo.{n}", *im.size, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [plancha(0, 0, 0, ancho, alto, 0, 0, *im.size)]}], (max(2, r(ancho / 16 + 1)), max(2, r(alto / 16 + 1)), r(alto / 32))))
        lista.append((n, hechos[puntos]))
        claves[clave] = len(lista) - 1
        if vueltas:
            gira.append(claves[clave])

    for t, e, color, fondo, vueltas in textos:
        im, ancho, alto = letrero(t, color, fondo)
        uno(f"{t}|{e:g}", im, ancho * 0.4 * e, alto * 0.4 * e, vueltas)
    for quien, nombre in puestos.items():
        im = etiqueta(nombre, (255, 255, 255))
        uno(f"nombre|{quien}", im, im.width / 10, im.height / 10, False)
    signos = senales()
    for i in range(3):
        uno(f"senal|{i + 1}", signos.crop((i * 64, 0, (i + 1) * 64, 64)), 11, 11, True)
    im = etiqueta("Tu regalo", (255, 255, 85))
    uno("regalo|", im, im.width / 12, im.height / 12, True)
    for t, e, vueltas in globos():
        im, ancho, alto = globo(t)
        uno(f"globo|{re.sub('&.', '', t)}|{e:g}", im, ancho * 0.4 * e, alto * 0.4 * e, vueltas)
    guardar(BEDROCK / "models/entity/rotulo.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    cual = P("cual")
    # Por tramos seguidos: son muchos.
    tramos = []
    for q in gira:
        if tramos and tramos[-1][1] == q - 1:
            tramos[-1][1] = q
        else:
            tramos.append([q, q])
    vueltas = " || ".join(f"({cual} >= {a} && {cual} <= {b})" for a, b in tramos)
    entidad("rotulo", [f for f, _ in lista], ["nada", *dibujos], {"todo": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{f}" for f, _ in lista]}, "textures": {"Array.dibujos": [f"Texture.{d}" for _, d in lista]}},
        "geometry": f"Array.formas[{cual}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{cual}]"], **brillo(1, 0.95)}},
        animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}, "mirar": {"loop": True, "bones": {"todo": {"rotation": [0, DE_FRENTE, 0]}}}},
        scripts={"animate": [{"giro": f"{P('giro')} != 0 || !({vueltas})"}, {"mirar": f"{P('giro')} == 0 && ({vueltas})"}]})  # el giro lo pone Globo.fijo
    print(f"Rótulos: {len(lista) - 1}")
    return {"rotulos": claves}


# --- El regalo y la avioneta ------------------------------------------------------------

def piezas():
    formas, nombres = [geometria("pieza.nada", 16, 16, [{"name": "todo", "pivot": [0, 0, 0]}])], ["nada"]
    guardar(BEDROCK / "textures/entity/pieza/nada.png", Image.new("RGBA", (16, 16)))
    # En Java el regalo mide 0,7 y el aviso de encima de la cúpula, 2,4. Su centro está donde se coloca.
    for nombre, escala in (("regalo", 0.7), ("baliza", 2.4)):
        atlas = Atlas()
        capas = cubos("ivy/regalo", atlas, escala)
        formas.append(geometria(f"pieza.{nombre}", atlas.ancho, atlas.alto, [{"name": "todo", "pivot": [0, 0, 0], "cubes": sum(capas.values(), [])}], (4, 4, 0)))
        nombres.append(nombre)
        guardar(BEDROCK / f"textures/entity/pieza/{nombre}.png", atlas.imagen())
    guardar(BEDROCK / "models/entity/pieza.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    cual = P("cual")
    entidad("pieza", nombres, nombres, {"todo": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{f}" for f in nombres]}, "textures": {"Array.dibujos": [f"Texture.{f}" for f in nombres]}, "materials": {"Array.telas": ["Material.default"] * 3 + ["Material.vidrio"] * 2}},
        "geometry": f"Array.formas[{cual}]", "materials": [{"*": f"Array.telas[{cual}]"}], "textures": [f"Array.dibujos[{cual}]"], "ignore_lighting": True}},
        materiales={"default": "entity_alphatest", "vidrio": "entity_alphablend"},
        animaciones={"flotar": {"loop": True, "bones": {"todo": {"rotation": [0, "q.life_time * 90", 0], "position": [0, "math.sin(q.life_time * 180) * 1.2", 0]}}}},
        scripts={"animate": [{"flotar": f"{cual} == 1 || {cual} == 2"}]})
    return {"piezas": nombres}


def avioneta():
    """La misma que en Java, con los colores de sus bloques. Está a 78 bloques del centro, sobre el que gira."""
    colores = {"white_concrete": (207, 213, 214), "light_blue_concrete": (36, 137, 199), "light_blue_stained_glass": (150, 200, 235), "blue_concrete": (45, 47, 143), "gray_concrete": (55, 58, 62)}
    fuente_java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/Vida.java").read_text()
    trozos = [(m[1], *(float(q.strip().rstrip("F")) for q in m[2].split(","))) for m in re.finditer(r'new Trozo\("(\w+)", ([^)]+)\)', fuente_java)]
    assert len(trozos) == 9, trozos
    letra, ancho, alto = letrero("CALVOS.GG", (255, 255, 255), colores["blue_concrete"])
    im = Image.new("RGBA", (letra.width, letra.height + 8), (0, 0, 0, 0))
    im.paste(letra, (0, 8))
    lugar = {}
    for i, (n, c) in enumerate(colores.items()):
        lugar[n] = i * 8
        im.paste((*c, 255), (i * 8, 0, i * 8 + 8, 8))
    cajas = []
    for n, delante, arriba, lado, largo, sube, fondo in trozos:
        liso = {"uv": [lugar[n] + 2, 2], "uv_size": [4, 4]}
        caras = {q: liso for q in ("north", "south", "east", "west", "up", "down")}
        if sube == 2.6:
            # Las letras, en los dos lados de la pancarta.
            caras["east"] = caras["west"] = {"uv": [0, 8], "uv_size": [letra.width, letra.height]}
        cajas.append({"origin": [r((78 + lado - fondo / 2) * 16), r((arriba - sube / 2) * 16), r(-(delante + largo / 2) * 16)], "size": [r(fondo * 16), r(sube * 16), r(largo * 16)], "uv": caras})
    guardar(BEDROCK / "textures/entity/avioneta/pintura.png", im)
    guardar(BEDROCK / "models/entity/avioneta.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("avioneta.entera", *im.size, [{"name": "todo", "pivot": [0, 0, 0], "cubes": cajas}], (180, 12, 0))]})
    entidad("avioneta", ["entera"], ["pintura"], {"todo": {"geometry": "Geometry.entera", "materials": [{"*": "Material.default"}], "textures": ["Texture.pintura"], "ignore_lighting": True}},
        animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, "v.giro", 0]}}}},
        scripts={
            "should_update_bones_and_effects_offscreen": True, "initialize": ["v.giro = 0;", "v.aviso = -1;", "v.rato = 0;"],
            # Como la noria: el servidor dice cada dos segundos por dónde va y entre aviso y aviso sigue sola.
            "pre_animation": [
                f"t.fase = {P('fase')} * 1.40625;", "v.rato = t.fase == v.aviso ? math.min(v.rato + q.delta_time, 2.3) : 0;", "v.aviso = t.fase;",
                "t.falta = math.mod(t.fase + v.rato * 2.109375 - v.giro + 540, 360) - 180;",
                "v.giro = math.mod(v.giro + (math.abs(t.falta) > 15 ? t.falta : t.falta * math.min(1, q.delta_time * 4)) + 360, 360);"],
            "animate": ["giro"]})


# --- Los gorros ---------------------------------------------------------------------------------------------------

EQUIVALENCIAS = RAIZ / "servidor/config/Geyser-Fabric/custom_mappings/gorros.json"


def miniatura(forma, dibujo, medio, grande, lado):
    """El icono de un modelo, centrado y sin fondo."""
    icono = ver_bedrock.pinta(ver_bedrock.quads(forma, dibujo), (256, 256), medio, 200 / grande, 25, 22, None)
    icono = icono.crop(icono.getbbox())
    lienzo = Image.new("RGBA", (max(icono.size),) * 2)
    lienzo.paste(icono, ((lienzo.width - icono.width) // 2, (lienzo.height - icono.height) // 2))
    return lienzo.resize((lado, lado), Image.Resampling.LANCZOS)


MATERIALES = ("wooden", "stone", "copper", "iron", "golden", "diamond", "netherite")
#: Los escudos. Bedrock no levanta el brazo con un objeto propio: al cubrirse, la postura del escudo ya cuenta con el brazo en alto.
ESCUDOS = ("rodela", "cometa", "roble", "pavesina", "broquel", "adarga", "creeper", "dragon", "lobo", "tiburon", "pirata", "samurai", "medusa", "kraken", "faraon", "minotauro", "warden", "espartano")
#: Los instrumentos, según BotonTactil.java. Cada uno tiene un doble sin el botón «Usar», que es el que se ve en la mano mientras se toca: el botón saldría encima de las teclas.
INSTRUMENTOS = set(re.findall(r'"(\w+)"', re.search(r"INSTRUMENTOS = Set\.of\((.*?)\);", (RAIZ / "mod/src/main/java/gg/calvos/craft/red/BotonTactil.java").read_text(), re.S)[1]))
#: En qué objetos se pone cada aspecto (Armas.java). Geyser mira el objeto de Java para cubrirse, lanzar o embestir: funcionan con cualquier dibujo.
BASES_ARMA = {
    **{n: [f"{m}_sword" for m in MATERIALES] for n in ("medianoche", "brasa", "rey", "colmillo", "sarten", "jamon", "escarcha", "calambre", "motosierra", "llave")},
    "verbena": [f"{m}_axe" for m in MATERIALES], "guadana": [f"{m}_hoe" for m in MATERIALES], "campanazo": ["mace"], "ancla": ["mace"], "petardazo": ["mace"], "enredadera": ["bow"], "costillar": ["bow"], "ballesta": ["crossbow"],
    **{n: ["shield"] for n in ESCUDOS}, "tridente": ["trident"], "espeton": ["trident"], "lanza": [f"{m}_spear" for m in MATERIALES],
    # Los de generar_aspectos.py.
    **{n: [f"{m}_sword" for m in MATERIALES] for n in ("larga", "sable", "ancha", "katana", "ropera", "mandoble")}, "maza_bridas": ["mace"], "lucero": ["mace"], "arco_largo": ["bow"], "arco_curvo": ["bow"], "arco_plata": ["bow"], "ballesta_caza": ["crossbow"], "ballesta_repeticion": ["crossbow"],
    # Los de generar_aspectos_material.py: cada uno, solo en los de su material.
    **{f"{n}_{q}": [f"{m}_{b}"] for n, m in {"bosque": "wooden", "runas": "stone", "reloj": "copper", "cuervo": "iron", "sol": "golden", "dragon": "diamond", "segador": "netherite"}.items() for q, b in (("espada", "sword"), ("pico", "pickaxe"))},
    # Los de generar_aspectos_familias.py y generar_aspectos_propios.py, igual.
    **{f"{d}_{m}": [f"{b}_{'pickaxe' if d in familias.PICOS else 'spear' if d in familias.LANZAS else 'sword'}"] for d in familias.DISENOS for m, b in zip(familias.MATERIALES, MATERIALES)},
    **{n: [f"{dict(zip(familias.MATERIALES, MATERIALES))[propios.MATERIAL[n]]}_{'pickaxe' if n.endswith('_pico') else 'spear' if n.endswith('_lanza') else 'sword'}"] for n in propios.TODOS},
}


#: Dónde va cada complemento en la espalda: los mismos números que COLGADOS, en juego/Espalda.java.
COLGADOS = {"guitarra": (0, 5.5, 3.1, 0, -38, 0.42), "electrica": (0, 5.5, 3.1, 0, -38, 0.42), "alas": (0, 4, 2.6, 0, 0, 0.62), "buho": (5.6, -4.6, 0.4, 180, 0, 0.36), "farol": (-9, -6, 4, 180, 0, 0.4), "manto": (0, 8, 2.4, 0, 0, 0.62), "mechita": (5.9, -4.7, 0.4, 180, 0, 0.38), "disfraz_dino": (0, 2.44, 0, 180, 0, 0.98)}


# El dibujo de objetos de Minecraft pide siempre las dos caras, la normal y la encantada; sin la segunda, Bedrock apunta un error por cada objeto.
MATERIALES, BRILLO = {"default": "entity_alphatest", "enchanted": "entity_alphatest_glint"}, {"enchanted": "textures/misc/enchanted_item_glint"}


#: La mano en primera persona. Con esto, y los números que da Java, un objeto cae en VISTA, ladeado LADEA grados. Medido con capturas de un Bedrock de Windows.
PRIMERA = {"rotation": [90, 60, -40], "position": [1.58, 14.89, 2.38]}
#: Lo que se puede llevar en la cabeza: Geyser le pone la posición de los cascos («render_offsets»), que lo acerca y lo gira. Con la otra, un pato ocupaba un cuarto de la pantalla.
PRIMERA_GORRO = {"rotation": [22.1, 67, -122.6], "position": [18.02, 8.54, 7.22]}
VISTA, LADEA, CAMPO = np.array([0.56, -0.52, -0.785]), (5.63, 1.8, 3.55), 1 / math.tan(math.radians(32.7))
#: Lo que ocupa como mucho, a lo ancho o a lo alto, y hasta dónde llega por la derecha, contando desde el centro. Media pantalla de alto es 1, y el borde derecho de una de 16:9, 1,78.
CABE, CABE_ARMA, BORDE = 0.92, 1.5, 1.6
#: Los que están de pie en el modelo y en la mano tienen que apuntar hacia delante: dónde cae su parte de arriba y dónde la que mira al sur.
APUNTAN = {"pistola": ((-0.16, 0.14, -1), (0, -1, -0.14))}


def ejes(x, y, z):
    return ver_bedrock.rot(x, 0, 0) @ ver_bedrock.rot(0, y, 0) @ ver_bedrock.rot(0, 0, z)


def en_primera(cubos, d, nombre, gorro=False, arma=False):
    """Los huesos de un objeto en primera persona: los de Java, encogido si ocupa demasiado y corrido si se corta por la derecha. @param d la postura de Java"""
    base, giro, mueve, escala = PRIMERA_GORRO if gorro else PRIMERA, d.get("rotation", (0, 0, 0)), np.array(d.get("translation", (0, 0, 0)), float), d["scale"][0]
    if nombre in APUNTAN:
        arriba, sur = (np.array(v, float) for v in APUNTAN[nombre])
        arriba /= np.linalg.norm(arriba)
        sur -= arriba * (sur @ arriba)
        sur /= np.linalg.norm(sur)
        m = np.stack((np.cross(arriba, sur), arriba, sur), 1)
        giro = [math.degrees(v) for v in (math.atan2(-m[1, 2], m[2, 2]), math.asin(m[0, 2]), math.atan2(-m[0, 1], m[0, 0]))]
        mueve = np.array([0, 1.5, 0])
    vista = np.eye(3) if gorro else ejes(*LADEA)
    puntos = np.array([p for (a, b, c), *_ in ver_bedrock.quads({"bones": [{"name": "q", "pivot": [0, 0, 0], "cubes": cubos}]}, None) for p in (a, b, c, b + c - a)]) - (0, 8, 0)
    puntos = (vista @ (mueve[:, None] + ejes(*giro) @ puntos.T * escala) / 16).T
    k, corre = 1.0, np.zeros(3)

    def mide():
        q = VISTA + corre + puntos * k
        x, y = q[:, 0] / -q[:, 2] * CAMPO, q[:, 1] / -q[:, 2] * CAMPO
        # De un arma, lo que queda por debajo de la pantalla es el mango: no cuenta.
        ve = y > -1.05 if arma and (y > -1.05).any() else np.ones(len(y), bool)
        return x[ve].min(), x[ve].max(), y[ve].min(), y[ve].max()

    def cabe(z):
        nonlocal k
        k = z
        x0, x1, y0, y1 = mide()
        return max(x1 - x0, y1 - y0) <= CABE_ARMA and (VISTA + puntos * k)[:, 2].max() < -0.1

    abajo = mide()[2]
    for _ in range(12):
        x0, x1, y0, y1 = mide()
        k *= min(1, (CABE_ARMA if arma else CABE) / max(x1 - x0, y1 - y0))
        x0, x1, y0, y1 = mide()
        corre[0] -= max(0, x1 - BORDE) * -VISTA[2] / CAMPO
        if not arma:
            # Lo que sale del borde de abajo sigue saliendo de él, un poco; lo que flota, baja hasta tocarlo.
            corre[1] += (-1.08 - y0 if abajo < -1.08 or y0 > -1 else 0) * -VISTA[2] / CAMPO
    if arma and BASES_ARMA[nombre][0].endswith(("trident", "_spear")):
        # Algo tan largo pasa junto a la cámara, y encogerlo por tanteo lo dejaba diminuto: se busca el tamaño mayor que cabe.
        corre, menor, mayor = np.zeros(3), 0.1, 1.0
        for _ in range(20):
            medio = (menor + mayor) / 2
            menor, mayor = (medio, mayor) if cabe(medio) else (menor, medio)
        k = menor
        # Cuánto hay que correrlo depende de lo cerca que esté cada punto.
        q = VISTA + puntos * k
        q = q[q[:, 1] / -q[:, 2] * CAMPO > -1.05]
        corre[0] = min(0, (BORDE * -q[:, 2] / CAMPO - q[:, 0]).min())
    hueso = ver_bedrock.rot(-base["rotation"][0], -base["rotation"][1], base["rotation"][2])
    dx, dy, dz = 24 * hueso @ vista.T @ corre
    x, y, z = base["position"]
    (gx, gy, gz), (tx, ty, tz) = giro, mueve
    return {"gorro": {"rotation": base["rotation"], "position": [r(x - dx), r(y + dy), r(z + dz)], "scale": r(1.5 * k)},
            "x": {"rotation": [r(-gx), 0, 0], "position": [r(-tx), r(ty), r(tz)], "scale": escala}, "y": {"rotation": [0, r(-gy), 0]}, "z": {"rotation": [0, 0, r(gz)]}}


def en_mano(d):
    """Los huesos de un objeto en la mano derecha, visto desde fuera. @param d la postura de Java"""
    (gx, gy, gz), (tx, ty, tz) = d.get("rotation", (0, 0, 0)), d.get("translation", (0, 0, 0))
    return {"gorro": {"rotation": [90, 0, 0], "position": [0, 13, -3]},
            "x": {"rotation": [-gx, 0, 0], "position": [-tx, ty, tz], "scale": d["scale"][0]}, "y": {"rotation": [0, -gy, 0]}, "z": {"rotation": [0, 0, gz]}}


#: Cuánto levanta y cuánto cruza el brazo quien se cubre, en grados: lo que hace Java con cada escudo. El brazo de Bedrock sigue abajo, así que el escudo va unos puntos más cerca del cuerpo.
CUBRE, CERCA = (54, 30), np.array([0, 0, 3])


def en_alto(huesos):
    """La misma postura con el brazo derecho levantado, para cuando Bedrock lo deja abajo."""
    # El hueso de la mano está en (-6, 15, 1), y lo que se cuelga de él cuenta desde (0, 24, 0). El hombro, en (-5, 22, 0).
    alza, mano, hombro = ver_bedrock.rot(CUBRE[0], 0, 0), np.array([-6, -9, 1.0]), np.array([-5, 22, 0.0])
    alza = ver_bedrock.rot(0, CUBRE[1], 0) @ alza
    espejo = np.diag([-1, 1, 1])
    g, centro = huesos["gorro"], np.array([0, 8, 0.0])
    gx, gy, gz = g["rotation"]
    m = alza @ ver_bedrock.rot(-gx, -gy, gz)
    lugar = espejo @ alza @ espejo @ (centro + g["position"] + mano - hombro) + hombro - mano - centro + CERCA
    giro = math.atan2(m[2, 1], m[2, 2]), math.asin(-m[2, 0]), math.atan2(m[1, 0], m[0, 0])
    return {**huesos, "gorro": {"rotation": [r(-math.degrees(giro[0])), r(-math.degrees(giro[1])), r(math.degrees(giro[2]))], "position": [r(v) for v in lugar]}}


def en_izquierda(huesos):
    """La postura de la mano derecha, en la izquierda: como en un espejo, igual que Java."""
    def vuelto(h):
        h = dict(h)
        if "position" in h:
            h["position"] = [-h["position"][0], *h["position"][1:]]
        if "rotation" in h:
            h["rotation"] = [h["rotation"][0], -h["rotation"][1], -h["rotation"][2]]
        return h
    return {k: vuelto(h) for k, h in huesos.items()}


def guion_escudo():
    """Un escudo tiene ocho posturas: en cada mano, desde dentro o desde fuera, y bajo o en alto."""
    return {"animate": [{f"{vista}{mano}{cubre}": f"{a}c.is_first_person && c.item_slot {b}= 'off_hand' && {c}q.blocking"} for vista, a in (("mano", "!"), ("primera", "")) for mano, b in (("", "!"), ("_izquierda", "=")) for cubre, c in (("", "!"), ("_cubre", ""))]}


def al_cuerpo(forma):
    """
    La misma figura para llevarla puesta en el pecho. Como en las armaduras del juego, un hueso con el nombre de uno del jugador lo sigue: al agacharse, se inclina con él.
    Colgarla con «binding» hacía lo mismo, pero dejaba en el registro del jugador cuatro errores por fotograma.
    """
    primero, *otros = forma["bones"]
    return {**forma, "description": {**forma["description"], "identifier": forma["description"]["identifier"] + "_puesta"},
            "bones": [{"name": "body", "pivot": [0, 24, 0]}, {**{k: v for k, v in primero.items() if k != "binding"}, "parent": "body"}, *otros]}


def mochilas(iconos, dibujos):
    """Bedrock no tiñe los objetos: hay uno por estilo, tamaño y color, y todos los colores comparten forma. El que se ve en la espalda (juego/Espalda.java) es otro objeto, que va en el pecho."""
    for carpeta in ("textures/entity/mochila", "models/entity/mochila", "animations/mochila"):
        shutil.rmtree(BEDROCK / carpeta, ignore_errors=True)
    definiciones = []
    for estilo in generar_mochilas.ESTILOS:
        for talla in range(3):
            n = f"{estilo}_{talla}"
            atlas = Atlas()
            todos = [c for q in cubos(f"mochila/{n}", atlas, 1, (0, 8, 0)).values() for c in q]
            menor = [min(c["origin"][i] for c in todos) for i in range(3)]
            mayor = [max(c["origin"][i] + c["size"][i] for c in todos) for i in range(3)]
            medio, grande = [r((p + q) / 2) for p, q in zip(menor, mayor)], max(q - p for p, q in zip(menor, mayor))
            tela = atlas.imagen()
            forma = geometria(f"mochila.{n}", *tela.size, [
                {"name": "mochila", "binding": "q.item_slot_to_bone_name(c.item_slot)", "pivot": [0, 8, 0]},
                {"name": "forma", "parent": "mochila", "pivot": [0, 8, 0], "cubes": todos}])
            guardar(BEDROCK / f"models/entity/mochila/{n}.geo.json", {"format_version": "1.16.0", "minecraft:geometry": [forma, al_cuerpo(forma)]})
            baja = 1 + generar_mochilas.ALTOS[estilo][talla] / 2
            posturas = {
                # Vuelta hacia atrás, colgada de los hombros, que están a 24 píxeles del suelo.
                "puesta": {"mochila": {"position": [0, r(16 - baja), 2.3]}, "forma": {"rotation": [0, 180, 0]}},
                "mano": {"mochila": {"rotation": [90, 0, 0], "position": [0, 12, -3]}, "forma": {"rotation": [0, 45, 0], "scale": 0.55}},
                "primera": {"mochila": PRIMERA, "forma": {"scale": 0.8}}}
            guardar(BEDROCK / f"animations/mochila/{n}.animation.json", {"format_version": "1.8.0", "animations": {f"animation.calvoscraft.mochila.{n}.{a}": {"loop": True, "bones": q} for a, q in posturas.items()}})
            for color, rgb in generar_mochilas.COLORES.items():
                c = f"{n}_{color}"
                dibujo = generar_mochilas.tenida(n, rgb)
                guardar(BEDROCK / f"textures/entity/mochila/{c}.png", dibujo.quantize(128, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE))
                guardar(BEDROCK / f"textures/items/calvoscraft/mochila_{c}.png", generar_iconos_objeto.entero(f"calvoscraft:item/mochila/{n}", rgb))
                iconos[f"calvoscraft_mochila_{c}"] = {"textures": f"textures/items/calvoscraft/mochila_{c}"}
                dibujos[f"calvoscraft:mochila/{c}"] = f"items/calvoscraft/mochila_{c}"
                for puesta in (False, True):
                    cual = f"mochila_puesta_{c}" if puesta else f"mochila_{c}"
                    guardar(BEDROCK / f"attachables/{cual}.json", {"format_version": "1.10.0", "minecraft:attachable": {"description": {
                        "identifier": f"calvoscraft:{cual}", "materials": MATERIALES, "textures": {"default": f"textures/entity/mochila/{c}", **BRILLO},
                        "geometry": {"default": f"geometry.calvoscraft.mochila.{n}{'_puesta' if puesta else ''}"}, "animations": {a: f"animation.calvoscraft.mochila.{n}.{a}" for a in posturas},
                        "scripts": {"animate": ["puesta"] if puesta else [{"mano": "!c.is_first_person"}, {"primera": "c.is_first_person"}]},
                        "render_controllers": ["controller.render.item_default"]}}})
                    definiciones.append({"type": "definition", "model": f"calvoscraft:mochila/{'puesta/' if puesta else ''}{c}", "bedrock_identifier": f"calvoscraft:{cual}",
                                         "bedrock_options": {"icon": f"calvoscraft_mochila_{c}", "allow_offhand": True},
                                         "components": {"minecraft:max_stack_size": 1, **({"minecraft:equippable": {"slot": "chest"}} if puesta else {})}})
    print(len(definiciones) // 2, "mochilas")
    return definiciones


def gorros():
    """Los premios que se llevan en la cabeza: en Java son un papel con otro modelo, y Geyser lo cambia por un objeto propio según ese modelo."""
    modelos = sorted(q.stem for q in (RES / "models/item").glob("gorro_*.json"))
    modelos += [f"vecinos/{q.stem}" for q in sorted((RES / "models/item/vecinos").glob("*.json"))]
    # De los de las obras, los que se ponen: tienen cómo verse en la mano.
    modelos += [f"obra/{q.stem}" for q in sorted((RES / "models/item/obra").glob("*.json")) if "display" in json.loads(q.read_text())]
    modelos += ["torneo/copa"]  # La que levanta quien ganó el torneo.
    # Las armas y los objetos de feria (generar_armas.py). Las posturas al tensar y la pompa suelta son solo de Java.
    modelos += [f"arma/{q.stem}" for q in sorted((RES / "models/item/arma").glob("*.json")) if not q.stem[-1].isdigit() and q.stem != "pompa"]
    # Los juguetes que salen de la mano: mientras tanto se ve otra cosa, o nada, con el dibujo de siempre en el inventario.
    fuera = {f"arma/{n}_1": f"arma_{n}" for n, (_, _, q) in generar_juguetes.EN_MANO.items() if q}
    modelos += [q for q in fuera if q.split("/")[1] in generar_juguetes.EN_MANO]
    iconos, formas = {}, []
    tintes = {h["model"]: generar_iconos_objeto.rgb(h.get("tints")) for _, _, puesto in generar_iconos_objeto.objetos() for h in puesto}
    for carpeta in ("attachables", "textures/items/calvoscraft", "textures/entity/gorro", "models/entity/gorro", "animations/gorro"):
        shutil.rmtree(BEDROCK / carpeta, ignore_errors=True)
    definiciones, herramientas = [], {}
    for m in modelos:
        arma = m.startswith("arma/")
        n = m.replace("/", "_") if m.startswith("gorro_") or arma else "gorro_" + (m.replace("/", "_") if m.startswith("torneo/") else m.split("/")[1])
        atlas = Atlas()
        capas = cubos(m, atlas, 1, (0, 8, 0))
        todos = [c for q in capas.values() for c in q]
        dibujo = sin_asomar(atlas.imagen(), todos)
        todos = esculpida(todos)
        menor = [min(c["origin"][i] for c in todos) for i in range(3)]
        mayor = [max(c["origin"][i] + c["size"][i] for c in todos) for i in range(3)]
        medio, grande = [r((p + q) / 2) for p, q in zip(menor, mayor)], max(q - p for p, q in zip(menor, mayor))
        guardar(BEDROCK / f"textures/entity/gorro/{n}.png", dibujo)
        # Un hueso para cada giro, para que se apliquen en el orden de Java.
        forma = geometria(f"gorro.{n}", *dibujo.size, [
            {"name": "gorro", "binding": "c.item_slot == 'head' ? 'head' : q.item_slot_to_bone_name(c.item_slot)", "pivot": [0, 8, 0]},
            {"name": "x", "parent": "gorro", "pivot": [0, 8, 0]}, {"name": "y", "parent": "x", "pivot": [0, 8, 0]},
            {"name": "z", "parent": "y", "pivot": [0, 8, 0], "cubes": todos}])
        formas.append(forma)
        cuelga = COLGADOS.get(m.split("/")[-1]) if arma else None
        viva = cuelga and m.split("/")[-1] in puesta.PUESTAS
        guardar(BEDROCK / f"models/entity/gorro/{n}.geo.json", {"format_version": "1.16.0", "minecraft:geometry": [forma, *([al_cuerpo(forma)] if cuelga and not viva else [])]})
        posturas = {f"animation.calvoscraft.{n}.puesto": {"loop": True, "bones": {"gorro": {"position": [0, 19.9, 0]}, "x": {"scale": 0.625}}}}
        ver = json.loads((RES / f"models/item/{m}.json").read_text())["display"]
        posturas[f"animation.calvoscraft.{n}.mano"] = {"loop": True, "bones": en_mano(ver["thirdperson_righthand"])}
        posturas[f"animation.calvoscraft.{n}.primera"] = {"loop": True, "bones": en_primera(todos, ver["firstperson_righthand"], m.split("/")[-1], not arma and "pizza" not in m, m.split("/")[-1] in BASES_ARMA)}
        escudo = arma and m.split("/")[-1] in ESCUDOS
        if escudo:
            cubierto = json.loads((RES / f"models/item/{m}_1.json").read_text())["display"]
            for cual, v, sube in (("", ver, lambda h: h), ("_cubre", cubierto, en_alto)):
                posturas[f"animation.calvoscraft.{n}.mano{cual}"] = {"loop": True, "bones": sube(en_mano(v["thirdperson_righthand"]))}
                posturas[f"animation.calvoscraft.{n}.mano_izquierda{cual}"] = {"loop": True, "bones": en_izquierda(sube(en_mano(v["thirdperson_lefthand"])))}
                posturas[f"animation.calvoscraft.{n}.primera{cual}"] = {"loop": True, "bones": en_primera(todos, v["firstperson_righthand"], m.split("/")[-1], arma=True)}
                posturas[f"animation.calvoscraft.{n}.primera_izquierda{cual}"] = {"loop": True, "bones": en_izquierda(en_primera(todos, v["firstperson_lefthand"], m.split("/")[-1], arma=True))}
        guardar(BEDROCK / f"animations/gorro/{n}.animation.json", {"format_version": "1.8.0", "animations": posturas})
        if viva:
            puesta.colgar(n, m.split("/")[-1])
        elif cuelga:
            x, y, z, vuelta, ladea, escala = cuelga
            guardar(BEDROCK / f"animations/gorro/{n}_puesta.animation.json", {"format_version": "1.8.0", "animations": {f"animation.calvoscraft.{n}.espalda": {"loop": True, "bones": {
                "gorro": {"position": [x, r(16 - y), z]}, "x": {"scale": escala}, "y": {"rotation": [0, 180 + vuelta, 0]}, "z": {"rotation": [0, 0, ladea]}}}}})
            guardar(BEDROCK / f"attachables/{n}_puesta.json", {"format_version": "1.10.0", "minecraft:attachable": {"description": {
                "identifier": f"calvoscraft:{n}_puesta", "materials": MATERIALES, "textures": {"default": f"textures/entity/gorro/{n}", **BRILLO},
                "geometry": {"default": f"geometry.calvoscraft.gorro.{n}_puesta"}, "animations": {"espalda": f"animation.calvoscraft.{n}.espalda"},
                "scripts": {"animate": ["espalda"]}, "render_controllers": ["controller.render.item_default"]}}})
        if cuelga:
            definiciones.append({"type": "definition", "model": f"calvoscraft:arma/puesta/{m.split('/')[-1]}", "bedrock_identifier": f"calvoscraft:{n}_puesta", "bedrock_options": {"icon": f"calvoscraft_{n}"},
                                 "components": {"minecraft:max_stack_size": 1, "minecraft:equippable": {"slot": "chest"}}})
        # Un aspecto se ve en objetos distintos (una espada de hierro, otra de diamante…), y cada uno es otro objeto de Bedrock con el mismo dibujo.
        bases = BASES_ARMA.get(m.split("/")[-1], []) if arma else []
        suena = arma and m.split("/")[-1] in INSTRUMENTOS
        for quien in (n, *(f"{n}_{b}" for b in bases), *([f"{n}_suena"] if suena else [])):
            guardar(BEDROCK / f"attachables/{quien}.json", {"format_version": "1.10.0", "minecraft:attachable": {"description": {
            "identifier": f"calvoscraft:{quien}", "materials": MATERIALES, "textures": {"default": f"textures/entity/gorro/{n}", **BRILLO},
            # Sin variables: «pre_animation» aún no ha pasado en el primer fotograma, y cada una dejaba un error en el registro al coger el objeto.
            "geometry": {"default": f"geometry.calvoscraft.gorro.{n}"}, "animations": {a.split(".")[-1]: a for a in posturas}, "scripts": guion_escudo() if escudo else {
                        "animate": [{"puesto": "c.item_slot == 'head'"}, {"mano": "c.item_slot != 'head' && !c.is_first_person"}, {"primera": "c.item_slot != 'head' && c.is_first_person"}]},
            "render_controllers": ["controller.render.item_default"]}}})
        if m in fuera:
            definiciones.append({"type": "definition", "model": f"calvoscraft:{m}", "bedrock_identifier": f"calvoscraft:{n}", "bedrock_options": {"icon": f"calvoscraft_{fuera[m]}", "allow_offhand": True}, "components": {"minecraft:max_stack_size": 1}})
            continue
        # El mismo icono que en Java, con el color de fábrica en lo que allí se tiñe.
        guardar(BEDROCK / f"textures/items/calvoscraft/{n}.png", generar_iconos_objeto.entero(f"calvoscraft:item/{m}", tintes.get(f"calvoscraft:item/{m}")))
        iconos[f"calvoscraft_{n}"] = {"textures": f"textures/items/calvoscraft/{n}"}
        definiciones.append({"type": "definition", "model": f"calvoscraft:{m}", "bedrock_identifier": f"calvoscraft:{n}", "bedrock_options": {"icon": f"calvoscraft_{n}", "allow_offhand": True},
                             "components": {"minecraft:max_stack_size": 16 if "pizza" in m else 1, **({"minecraft:food": {"nutrition": 10, "saturation": 14, "can_always_eat": False}, "minecraft:consumable": {"consume_seconds": 1.6, "animation": "eat"}} if "pizza" in m else {} if arma else {"minecraft:equippable": {"slot": "head"}})}})
        if suena:
            definiciones.append({"type": "definition", "model": f"calvoscraft:arma/suena/{m.split('/')[-1]}", "bedrock_identifier": f"calvoscraft:{n}_suena", "bedrock_options": {"icon": f"calvoscraft_{n}", "allow_offhand": True},
                                 "components": {"minecraft:max_stack_size": 1}})
        for b in bases:
            herramientas.setdefault(f"minecraft:{b}", []).append({"type": "definition", "model": f"calvoscraft:{m}", "bedrock_identifier": f"calvoscraft:{n}_{b}", "bedrock_options": {"icon": f"calvoscraft_{n}", "allow_offhand": True, "display_handheld": True}})
    guardar(BEDROCK / "textures/entity/gorro/nada.png", Image.new("RGBA", (16, 16)))
    guardar(BEDROCK / "models/entity/gorro/nada.geo.json", {"format_version": "1.16.0", "minecraft:geometry": [geometria("gorro.nada", 16, 16, [{"name": "gorro", "pivot": [0, 8, 0]}])]})
    for m, dibujo in fuera.items():
        n = m.replace("/", "_")
        if m not in modelos:
            guardar(BEDROCK / f"attachables/{n}.json", {"format_version": "1.10.0", "minecraft:attachable": {"description": {"identifier": f"calvoscraft:{n}", "materials": MATERIALES,
                "textures": {"default": "textures/entity/gorro/nada", **BRILLO}, "geometry": {"default": "geometry.calvoscraft.gorro.nada"}, "render_controllers": ["controller.render.item_default"]}}})
            definiciones.append({"type": "definition", "model": f"calvoscraft:{m}", "bedrock_identifier": f"calvoscraft:{n}", "bedrock_options": {"icon": f"calvoscraft_{dibujo}", "allow_offhand": True}, "components": {"minecraft:max_stack_size": 1}})
    iconos.update({f"calvoscraft_base_{n}": {"textures": f"textures/calvoscraft/base_{n}"} for n in ("atril", "torreta")})
    dibujos = {d["model"]: f"items/calvoscraft/{d['bedrock_identifier'].split(':')[1]}" for d in definiciones if "/puesta/" not in d["model"] and "/suena/" not in d["model"]}
    definiciones += mochilas(iconos, dibujos)
    hoja = BEDROCK / "textures/item_texture.json"
    # Los de los muebles los pone generar_muebles_bedrock.py.
    otros = {k: v for k, v in json.loads(hoja.read_text())["texture_data"].items() if k.startswith("calvoscraft_mueble_")} if hoja.exists() else {}
    guardar(hoja, {"resource_pack_name": "calvoscraft", "texture_name": "atlas.items", "texture_data": {**iconos, **otros}})
    guardar(DATOS / "iconos_gorros.json", dibujos)
    # El Centinela y la torreta sin colocar: van con ellos porque también son un papel. Su dibujo lo hace obras().
    for n in ("atril", "torreta"):
        definiciones.append({"type": "definition", "model": f"calvoscraft:base/objeto_{n}", "bedrock_identifier": f"calvoscraft:base_{n}", "bedrock_options": {"icon": f"calvoscraft_base_{n}", "allow_offhand": True}, "components": {"minecraft:max_stack_size": 16}})
    guardar(EQUIVALENCIAS, {"format_version": 2, "items": {"minecraft:paper": definiciones, **herramientas}})
    print(len(modelos), "gorros,", sum(len(q["bones"][3]["cubes"]) for q in formas), "cubos")


# --- La Calvomática ------------------------------------------------------------------------------------------------

#: Las mismas cifras que en Ruleta.java: tarjetas del anillo, las que pasan antes de la ganadora, radio (en píxeles), segundos de giro y de prisa, y bloques que está la entidad por encima.
TARJETAS, GANA, RADIO, GIRO, PRISA, ALZADA = 16, 36, 105.6, 5.8, 0.7, 16
#: Las que hay a cada lado de la primera y de la última, que nunca llegan a la vez al marco.
MARGEN = TARJETAS // 2 + 1


def ruleta():
    """El anillo de tarjetas. El servidor solo dice qué ha salido y por dónde va la función; el giro lo hace el juego, así que no va a tirones aunque la conexión sea mala."""
    dibujos = json.loads((DATOS / "tarjetas.json").read_text())
    rareza = {nombre: "PELUSILLA MECHON MELENA CALVA".split().index(q) for q, nombre, _ in generar_tarjetas.premios()}
    # La hoja se guarda por rarezas para que elegir una al azar sea una cuenta.
    orden = list(dibujos)
    niveles = [[[orden.index(k) for _, k, _ in c if rareza[k] == q] for q in range(4)] for c in generar_tarjetas.capsulas()]
    puestos = [n for c in niveles for q in c for n in q]
    # Dónde empieza cada rareza de cada cápsula, y cuántas tarjetas tiene.
    desde = [[sum(map(len, sum(niveles, [])[:c * 4 + q])) for q in range(4)] for c in range(len(niveles))]
    pesos = [int(m) for m in re.findall(r'"&\w", 0x\w+, (\d+), \d+\)', PREMIOS)]
    assert len(pesos) == 4 and sum(pesos) == 100
    tintes = [tuple(int(m[i:i + 2], 16) / 255 for i in (0, 2, 4)) for m in re.findall(r'"&\w", 0x(\w{6}), \d+, \d+\)', PREMIOS)]
    letra = RES.parent / "calvomatica/textures/font"
    carpeta = BEDROCK / "textures/entity/ruleta"
    shutil.rmtree(carpeta, ignore_errors=True)
    carpeta.mkdir(parents=True)
    texturas = {"nada": "textures/entity/ruleta/nada"}
    Image.new("RGBA", (16, 16)).save(carpeta / "nada.png")
    iconos = json.loads((DATOS / "iconos_bedrock.json").read_text())
    for n, (nombre, d) in enumerate(dibujos.items()):
        texturas[f"c{n}"] = f"textures/entity/ruleta/carta_{n:02d}"
        guardar(carpeta / f"carta_{n:02d}.png", Image.open(letra / f"tarjeta_{n + 1:02d}.png").convert("RGBA"))
        if "icono" in d:
            # Del propio juego: aquí no se copia.
            texturas[f"i{n}"] = "textures/" + iconos[d["icono"].split("/")[1]]
    # El premio que sale encima, dando vueltas: el dibujo de su objeto, el de su gorro o el que lleva el aura.
    objetos = {m[1]: m[2].lower() for m in re.finditer(r'(?:objeto|new Premio)\(Rareza\.\w+, "([^"]+)",.*?Items\.(\w+)', PREMIOS)}
    gorros = json.loads((DATOS / "iconos_gorros.json").read_text())
    claves = {nombre: clave for _, nombre, clave in generar_tarjetas.premios()}
    for n, nombre in enumerate(dibujos):
        if nombre.startswith("Tragaperras"):
            guardar(carpeta / "vale_tragaperras.png", Image.open(RES / "textures/item/premio_tragaperras.png").convert("RGBA"))
            texturas[f"p{n}"] = "textures/entity/ruleta/vale_tragaperras"
            continue
        if nombre in ("Tirada gratis", "2 tiradas gratis"):
            # No es un objeto de Bedrock: lleva el mismo vale que el regalo de Ivy.
            guardar(carpeta / "vale.png", Image.open(RES / "textures/item/premio_tirada.png").convert("RGBA"))
            texturas[f"p{n}"] = "textures/entity/ruleta/vale"
            continue
        objeto = "white_wool" if objetos.get(nombre) == "wool" else objetos.get(nombre, "nether_star")
        texturas[f"p{n}"] = "textures/" + (gorros[f"calvoscraft:{'' if claves[nombre].startswith('arma/') else 'gorro_'}{claves[nombre]}"] if claves[nombre] else iconos[objeto])
    # El color va en el dibujo: el material de las entidades no hace caso de «color». Primero, el de cada rareza; en las bombillas, además, los dos de siempre y el blanco.
    for n, propios in (("marco", tintes), ("destello", tintes), ("bombillas", [*tintes, (1, 0.847, 0.29), (0.56, 0.89, 1), (1, 1, 1)])):
        rojo, verde, azul, alfa = Image.open(letra / f"{n}.png").convert("RGBA").split()
        if n == "destello":
            # Los rayos se apagan hacia la punta.
            apagado = Image.radial_gradient("L").resize(alfa.size).point(lambda p: max(0, round(255 - p * 1.35)))
            alfa = ImageChops.multiply(alfa, apagado)
        for i, k in enumerate(propios):
            texturas[f"{n}{i}"] = f"textures/entity/ruleta/{n}_{i}"
            guardar(carpeta / f"{n}_{i}.png", Image.merge("RGBA", [v.point(lambda p, q=q: round(p * q)) for v, q in zip((rojo, verde, azul), k)] + [alfa]))
    colores = Image.new("RGBA", (16, 16))
    for i in (2, 3):
        colores.paste((*(round(v * 255) for v in tintes[i]), 115), (i * 4, 8, i * 4 + 4, 12))
    guardar(carpeta / "colores.png", colores)
    texturas["colores"] = "textures/entity/ruleta/colores"
    # Las cápsulas, en los mismos sitios que en Ruleta.java.
    atlas, capsulas = Atlas(), [{"name": "k", "pivot": [0, 0, 0]}]
    for i, color in enumerate(re.findall(r'"(\w+)"', re.search(r"CAPSULAS = \{(.+?)\}", (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Ruleta.java").read_text())[1])):
        lugar = (0, 142.4 + i % 3 * 5.6, -17.6 - i % 2 * 19.2)
        capsulas += [{"name": f"k{i}", "parent": "k", "pivot": [0, 0, 0]},
                     {"name": f"k{i}g", "parent": f"k{i}", "pivot": [r(v) for v in lugar], "rotation": [i * 57, i * 40, i * 74], "cubes": sum(cubos(f"calvomatica/capsula_{color}", atlas, 3, lugar).values(), [])}]
    guardar(carpeta / "capsulas.png", atlas.imagen())
    texturas["capsulas"] = "textures/entity/ruleta/capsulas"
    # Con los gráficos avanzados de Bedrock no vale ignore_lighting: el brillo se dice aquí.
    for f in carpeta.glob("*.png"):
        luce(f)

    unidad = 2.4  # píxeles de Bedrock por punto de letra

    def lamina(ancho, alto, z, sube=0.0):
        """Mira hacia fuera del anillo, que en una entidad es el norte."""
        return {"origin": [r(-ancho / 2), r(sube - alto / 2), r(z)], "size": [r(ancho), r(alto), 0], "uv": {"north": {"uv": [0, 0], "uv_size": [16, 16]}}}

    def anillo(letra, cuales, cubo, z):
        return [q for i in cuales for q in ({"name": f"{letra}{i}", "pivot": [0, 0, 0]}, {"name": f"{letra}{i}t", "parent": f"{letra}{i}", "pivot": [0, 0, z], "cubes": [cubo]})]

    formas = {
        # Una forma por tarjeta: «part_visibility» no dibujaba ninguna.
        **{f"carta{i}": anillo("c", [i], lamina(16 * unidad, 20 * unidad, -RADIO), -RADIO) for i in range(TARJETAS)},
        **{f"icono{i}": anillo("c", [i], lamina(8 * unidad, 8 * unidad, -RADIO - 0.5, 18 / 8 * unidad), -RADIO) for i in range(TARJETAS)},
        **{f"luces{par}": anillo("l", range(par, TARJETAS, 2), lamina(4.875 * unidad, 26 * unidad, -RADIO + 1.9), -RADIO) for par in (0, 1)},
        "marco": anillo("m", [0], lamina(20 * unidad, 27 * unidad, -RADIO - 1.9), -RADIO),
        "premio": anillo("g", [0], lamina(27.2, 27.2, -RADIO - 19.2, 73.6), -RADIO - 19.2),
        # Detrás del premio, por encima del anillo: a la altura de las tarjetas, que se curvan hacia atrás, taparían las dos de al lado.
        "rayos": [{"name": "r0", "pivot": [0, 0, 0]}, {"name": "r0t", "parent": "r0", "pivot": [0, 73.6, -RADIO], "cubes": [lamina(32 * unidad, 32 * unidad, -RADIO - 6.4, 73.6)]}],
        "capsulas": capsulas,
        **{f"focos{n}": [{"name": "f", "pivot": [0, -60, 0]}] + [{
            "name": f"f{i}", "parent": "f", "pivot": [0, 0, 0], "rotation": [0, r((i + 0.5) * 360 / n), 0],
            "cubes": [{"origin": [-3.2, -60, -105.6], "size": [6.4, 1100, 6.4], "uv": {c: {"uv": [x, 9], "uv_size": [1, 1]} for c in ("north", "south", "east", "west")}}]} for i in range(n)] for n, x in ((4, 9), (6, 13))},
    }
    # El eje está dentro de la cabeza, a oscuras, y una entidad se ilumina con la luz del sitio donde está: se pone encima y se dibuja más abajo.
    for q in (q for h in formas.values() for q in h):
        q["pivot"] = [q["pivot"][0], q["pivot"][1] - ALZADA * 16, q["pivot"][2]]
        for cubo in q.get("cubes", ()):
            for clave in ("origin", "pivot"):
                if clave in cubo:
                    cubo[clave] = [cubo[clave][0], r(cubo[clave][1] - ALZADA * 16), cubo[clave][2]]
    guardar(BEDROCK / "models/entity/ruleta.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria(f"ruleta.{n}", *((atlas.ancho, atlas.alto) if n == "capsulas" else (16, 16)), h, (18, 120, 20)) for n, h in formas.items()]})

    # El sorteo de las que solo pasan: con las mismas probabilidades que el de verdad. n es el número de tarjeta; sale su puesto en la hoja.
    cartas = []
    for i in range(TARJETAS):
        cartas.append(f"t.n = math.clamp({i} + {TARJETAS} * math.round((v.p - {i}) / {TARJETAS}), {-MARGEN}, {GANA + MARGEN - 1});"
                      f"t.a = math.abs(math.sin(t.n * 127.1 + {P('semilla')} * 47.3)) * 971.7; t.a = (t.a - math.floor(t.a)) * 100;"
                      "t.b = math.abs(math.sin(t.n * 211.7 + v.p0 * 13.1)) * 677.3; t.b = t.b - math.floor(t.b);".replace("v.p0", P("semilla"))
                      + "v.c%d = t.n == %d ? v.premio : (%s);" % (i, GANA, " : ".join(
                          [f"t.a < {sum(pesos[:q + 1])} ? v.b{q} + math.floor(t.b * v.n{q})" for q in range(3)] + ["v.b3 + math.floor(t.b * v.n3)"])))
    nivel = lambda c: f"({c} < v.b1 ? 0 : {c} < v.b2 ? 1 : {c} < v.b3 ? 2 : 3)"
    # La cápsula es la del premio: las que pasan salen de la misma.
    segun = lambda valores: f"(v.premio < {desde[1][0]} ? {valores[0]} : v.premio < {desde[2][0]} ? {valores[1]} : {valores[2]})"
    cuales = " ".join(f"v.b{q} = {segun([d[q] for d in desde])}; v.n{q} = {segun([len(c[q]) for c in niveles])};" for q in range(4))
    antes = [
        # Cada cambio de fase guarda el momento: 0, gira; 1, se le mete prisa; 2, se centra; 3, enseña el premio.
        f"{P('fase')} != v.fase ? {{ v.fase = {P('fase')}; v.desde = q.life_time; }};",
        f"v.premio = {P('premio')};",
        cuales,
        f"t.u = v.fase == 1 ? math.clamp((q.life_time - v.desde) / {PRISA}, 0, 1) : math.clamp(q.life_time / {GIRO}, 0, 1);",
        f"t.q = v.fase == 1 ? 1 - (1 - t.u) * (1 - t.u) : 1 - math.pow(1 - t.u, 3.1);",
        f"t.d = v.fase == 1 ? {P('sale')} : 0;",
        f"v.p = v.fase < 2 ? t.d + ({P('para')} - t.d) * t.q : math.lerp({P('para')}, {GANA}, v.fase == 2 ? math.min(1, (q.life_time - v.desde) / 0.3) : 1);",
        "v.e = v.fase == 3 ? q.life_time - v.desde : 0;",
        # Se adelanta en tres décimas y luego respira.
        "v.g = v.fase == 3 ? math.min(1, v.e / 0.3) : 0;",
        "v.nace = math.min(1, q.life_time / 0.4);",
        "v.abajo = math.round(v.p); t.f = v.p + 0.5 - math.floor(v.p + 0.5);",
        "v.golpe = v.fase < 2 && q.life_time > 0.5 ? math.max(0, 1 - t.f * 5) : 0;",
        *cartas,
        "t.k = math.mod(v.abajo + 160, 16); " + " ".join(f"t.k == {i} ? {{ v.bajo = {nivel(f'v.c{i}')}; }};" for i in range(TARJETAS)),
        f"v.nivel = {nivel('v.premio')};",
    ]
    gana = GANA % TARJETAS
    crece = "v.nace * (1 + 0.3 * v.g + (v.e > 0.5 ? 0.04 - 0.04 * math.cos((v.e - 0.5) * 360) : 0))"
    quieto = {"scale": "v.nace"}
    huesos = {}
    for i in range(TARJETAS):
        huesos[f"c{i}"] = {"rotation": [0, f"{P('giro')} - ({i} - v.p) * {360 / TARJETAS}", 0]}
        huesos[f"c{i}t"] = {"scale": crece, "position": [0, 0, "-12.8 * v.g"]} if i == gana else quieto
        huesos[f"l{i}"] = {"rotation": [0, f"{P('giro')} - {i * 360 / TARJETAS} - (v.p + v.e * 3) * {360 / TARJETAS / 3:.4f}", 0]}
        huesos[f"l{i}t"] = quieto
    for i in range(6):
        huesos[f"k{i}"] = {"rotation": [0, f"{i * 60} + (v.p + v.e * 3) * {26 + i % 3 * 9}", 0]}
    huesos["m0"] = huesos["r0"] = {"rotation": [0, P("giro"), 0]}
    huesos["m0t"] = {"scale": "v.nace * (1 + 0.09 * v.golpe + 0.3 * v.g)", "position": [0, 0, "-12.8 * v.g"]}
    huesos["g0"] = {"rotation": [0, P("giro"), 0]}
    huesos["g0t"] = {"scale": "math.clamp((v.e - 0.1) / 0.5, 0, 1)", "rotation": [0, "math.sin(v.e * 110) * 40", 0], "position": [0, "math.sin(v.e * 90) * 1.5", 0]}
    huesos["r0t"] = {"scale": "math.min(1, v.e / 0.4) * (0.9 + 0.2 * v.nivel)", "rotation": [0, 0, "v.e * 14"]}
    huesos["f"] = {"rotation": [0, P("giro"), 0], "scale": [1, "math.min(1, v.e / 0.7)", 1]}

    luz = {"ignore_lighting": True}
    hoja = lambda n, cuantas: {"arrays": {"textures": {"Array.hoja": [f"Texture.{n}{i}" for i in range(cuantas)]}}}
    pinta = {}
    # Las del otro lado del anillo no se ven por detrás: saldrían del revés.
    for i in range(TARJETAS):
        # Al enseñar el premio, las demás se apagan.
        apaga = {} if i == gana else {"overlay_color": {"r": 0, "g": 0, "b": 0, "a": "v.fase == 3 ? 0.68 : 0"}}
        for capa, lista in (("carta", [f"Texture.c{n}" for n in puestos]), ("icono", [f"Texture.i{n}" if f"i{n}" in texturas else "Texture.nada" for n in puestos])):
            pinta[f"{capa}{i}"] = {"arrays": {"textures": {"Array.hoja": lista}}, "geometry": f"Geometry.{capa}{i}", "materials": [{"*": "Material.una_cara"}], "textures": [f"Array.hoja[v.c{i}]"], **apaga, **luz}
    # Las bombillas van alternas; con el premio, parpadean de su color.
    for par in (0, 1):
        enciende = f"math.mod(math.floor(v.e * 4) + {par}, 2) == 0"
        pinta[f"luces{par}"] = {**hoja("bombillas", 7), "geometry": f"Geometry.luces{par}", "materials": [{"*": "Material.mezcla"}], "textures": [f"Array.hoja[v.fase == 3 ? ({enciende} ? v.nivel : 6) : {4 + par}]"], **luz}
    pinta["marco"] = {**hoja("marco", 4), "geometry": "Geometry.marco", "materials": [{"*": "Material.una_cara"}], "textures": ["Array.hoja[v.bajo]"], **luz}
    pinta["premio"] = {"arrays": {"textures": {"Array.hoja": [f"Texture.p{n}" for n in puestos]}}, "geometry": "Geometry.premio", "materials": [{"*": "Material.default"}], "textures": ["Array.hoja[v.premio]"], "part_visibility": [{"*": "v.fase == 3"}], **luz}
    pinta["capsulas"] = {"geometry": "Geometry.capsulas", "materials": [{"*": "Material.default"}], "textures": ["Texture.capsulas"], **luz}
    pinta["rayos"] = {"geometry": "Geometry.rayos", "materials": [{"*": "Material.mezcla"}], "textures": ["Array.hoja[v.nivel]"], "part_visibility": [{"*": "v.fase == 3"}], **hoja("destello", 4), **luz}
    for n, q in ((4, 2), (6, 3)):
        pinta[f"focos{n}"] = {"geometry": f"Geometry.focos{n}", "materials": [{"*": "Material.mezcla"}], "textures": ["Texture.colores"], "part_visibility": [{"*": f"v.fase == 3 && v.nivel == {q}"}], **luz}
    entidad("ruleta", list(formas), texturas, pinta, materiales={"default": "entity_alphatest", "una_cara": "entity_alphatest_one_sided", "mezcla": "entity_alphablend"},
            animaciones={"gira": {"loop": True, "bones": huesos}},
            scripts={"initialize": ["v.fase = 0; v.desde = 0; v.p = 0; v.e = 0; v.g = 0; v.nace = 0; v.golpe = 0; v.bajo = 0; v.nivel = 0; v.premio = 0; v.abajo = 0;" + " ".join(f"v.c{i} = 0;" for i in range(TARJETAS))], "pre_animation": antes, "animate": ["gira"]})
    # Lo que manda Ruleta.java es el puesto en la hoja.
    return {"tarjetas": [list(dibujos)[n] for n in puestos]}


# --- Las obras: entradas de las parcelas, estatuas, peanas y baúles -------------------------------------------------

#: Las que siguen a la Gran Calva: sus modelos llevan delante el nombre de la obra.
OTRAS = ("kraken", "dragon", "golem")


def temas_suerte():
    """Los estilos de las tragaperras y dónde va la figura de cada una, como en SalaSuerte.java."""
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/SalaSuerte.java").read_text()
    figuras = [[float(v.strip(" F")) for v in f.split(",")] for f in re.findall(r"\{([\d., F-]+)\}", re.search(r"FIGURAS = \{(.+?)\};", java)[1])]
    return re.findall(r'"(\w+)"', re.search(r"TEMAS = List\.of\((.+?)\);", java)[1]), figuras


def en_pequeno(n, forma, imagen, todos):
    """El dibujo de una obra para un botón, entera y en el centro. Devuelve su ruta."""
    menor, mayor = ([g(c["origin"][i] + (c["size"][i] if g is max else 0) for c in todos) for i in range(3)] for g in (min, max))
    guardar(BEDROCK / f"textures/calvoscraft/{n}.png", miniatura(forma, imagen, [(p + q) / 2 for p, q in zip(menor, mayor)], max(q - p for p, q in zip(menor, mayor)), 96))
    return f"calvoscraft/{n}"


def obras():
    modelos = [(f"{c}/{q.stem}", escala) for c, escala in (("entrada", 2), ("monumento", 4)) for q in sorted((RES / f"models/item/{c}").glob("*.json"))]
    # Las de la plaza (ver Esculpidas.java).
    modelos += [("calvomatica/base", 4), ("calvomatica/tapa", 4), ("calvomatica/cristal", 4), ("glorieta/arcos", 4), ("glorieta/cristal", 4), ("glorieta/suelo", 14 / 3)]
    # Lo del Carnaval (ver generar_carnaval.py y fiestas.json).
    modelos += [("carnaval/guirnalda", 8), ("carnaval/farolillos", 8), ("carnaval/globos", 3.5), ("gorro_mascara2027", 3.2), *((f"carnaval/sardina_{t}", 1) for t in ("cabeza", "lomo", "cola")), ("carnaval/andas", 1.5), ("carnaval/hoguera", 1.3)]
    # El monumento del parque de las Artes.
    modelos += [("descartada/base", 4), ("descartada/tapa", 4), ("descartada/cristal", 4)]
    # Los postes para ir de un barrio a otro (ver Postes.java); lo que gira encima, en postes().
    modelos += [(f"poste/{q['id']}", 1) for q in datos_ciudad()["postes"]]
    # Los soportes de lo que se expone en una parcela; el objeto, en expuestos().
    modelos += [(f"expositor/{n}", 1) for n in ("peana", "vitrina", "vitrina_cristal", "pared", "pared_alta", "pie")]
    modelos += [("obra/pedestal", 1), *((f"obra/{o}_pedestal", 1) for o in OTRAS), ("baul", 1), ("torneo/podio", 1), ("concurso/cartel", 1.3), *((f"base/{n}", 1) for n in esculpir_centinela.PIEZAS), ("base/torreta", 1), ("base/ballesta", 1), ("base/aparato", esculpir_pirata.ESCALA), *((f"trofeo/{t}", 0.5) for t in ("arana", "jabali", "tortuga")), ("asalto/trono", 0.75)]
    modelos += [(f"juego/{n}", q[2]) for n, q in esculpir_juegos.PIEZAS.items()]
    modelos += [(f"juego/{n}", q[1]) for n, q in esculpir_contrarreloj.PIEZAS.items()]
    # Lo que está quieto en el Casino (ver SalaSuerte.java); lo que se mueve, en suerte().
    modelos += [*((f"suerte/maquina_{t}", 1) for t in temas_suerte()[0]), ("suerte/cristal", 1), ("suerte/aro", 2.5), ("suerte/bote", 2.2)]
    # Las mesas del Casino y la taquilla de la carrera (ver MesasCasino.java); lo que se mueve, en mesas().
    modelos += [("suerte/mesa_veintiuna", 1.5), ("suerte/mesa_ruleta", 2.1), ("suerte/taquilla", 1.3), ("suerte/postes", 4), ("suerte/cartel", 5), ("suerte/podio", 3), *((f"suerte/publico_{n}", 1) for n in range(len(cerdos.PUBLICO)))]
    modelos += bedrock_maquinas.OBRAS
    # Los adornos del Casino (ver SalaCasino.java) y el trofeo de los premios grandes (ver GranPremio.java).
    modelos += [*{f"casino/{q['modelo']}": q["escala"] for q in datos_ciudad()["casino"]["adornos"]}.items(), ("casino/gran_premio", 0.7)]
    # Los rótulos de los comercios y lo que hay dentro (ver Comercios.java).
    ciudad = datos_ciudad()
    comercios = {q["m"]["n"]: q["m"]["ancho"] / 3 for q in ciudad["neones"] if "m" in q} | {q["m"]: q["e"] for q in ciudad["figuras"] if q["modo"] not in SIN_OBRA}
    # Las luces que barren la pista solo se ven en Java: aquí una figura gira, pero no se inclina. Lo que en Java es un dibujo animado cambia de fotograma desde el servidor (ver SalaFiestas.java).
    comercios |= {f"{m}@{k}": e for m, e in comercios.items() if m in ("fiesta/pista", "fiesta/ecualizador") for k in (2, 4, 6)}
    # Las que solo salen durante una partida en las máquinas de baile, y la botella de la sala VIP.
    if "fiesta" in ciudad:
        medidas = json.loads((DATOS / "fiesta.json").read_text())
        comercios |= {f"fiesta/{m}": medidas[m]["e"] for m in ("pantalla", "flecha_izq", "flecha_abajo", "flecha_arriba", "flecha_der", "cubitera", *(m for m in medidas if m.startswith("vaso_")))}
    modelos += list(comercios.items())
    # Los juguetes de Gus que salen de la mano (ver Suelto.java).
    modelos += list(generar_juguetes.EN_BEDROCK.items())
    # El piano que se despliega al tocarlo (ver PianoDeCola.java, que dice su talla y dónde quedan en el modelo la banqueta y el suelo).
    modelos.append(("arma/piano", 16 / 22))
    # Lo que se coloca más arriba de lo que se ve, para que le llegue la luz (ver enBedrock(), en Comercios.java).
    SUBE = {"casita/frutos": 5.5}
    sitios = {"arma/piano": (18.6 * 16 / 22, 20 * 16 / 22, 0), **{m: (0, -16 * a, 0) for m, a in SUBE.items()}, **{m: (0, 8, 0) for m, _ in modelos if m.startswith("expositor/")}}
    vivas = {q["m"]: "echada" if "tumbada" in q else q["modo"] for q in ciudad["figuras"]}
    vivas |= {"base/atril_cabeza": "giro", "base/atril_haz_cristal": "giro"}  # Al ritmo de PiezaBase.VUELTA_CABEZA.
    lista, pesos = [("nada", "nada", "nada")], 0
    formas = [geometria("obra.nada", 16, 16, [{"name": "todo", "pivot": [0, 0, 0]}])]
    guardar(BEDROCK / "textures/entity/obra/nada.png", Image.new("RGBA", (16, 16)))
    iguales, dibujos, iconos = {}, {}, {}
    for m, escala in modelos:
        n, atlas = m.replace("/", "_").replace("@", "_"), Atlas()
        if m == "baul":
            # Como en BaulMorado: la tapa gira por detrás.
            cuerpo, tapa = (sum(cubos(f"baul/{q}", atlas, 1, lugar).values(), []) for q, lugar in (("cuerpo", (0, 0, 0)), ("tapa", (0, 9, 7))))
            huesos = [{"name": "todo", "pivot": [0, 0, 0], "cubes": cuerpo}, {"name": "tapa", "parent": "todo", "pivot": [0, 9, 7], "cubes": tapa}]
        else:
            piezas = sum(cubos(m, atlas, escala, sitios.get(m, (0, 0, 0))).values(), [])
            if m.startswith(("calvomatica/", "glorieta/", "descartada/", "suerte/", "casino/")) and m != "glorieta/suelo" or m in ("portal/salvaje", "portal/parcela") or m in generar_juguetes.EN_BEDROCK and not m.endswith(("_cristal", "pista_a", "pista_b")):
                piezas = esculpida(piezas, m == "glorieta/cristal")
            huesos = [{"name": "todo", "pivot": [0, 0, 0], "cubes": piezas}]
            if vivas.get(m):  # lo mueve una_talla() por ese hueso
                huesos = [{"name": "todo", "pivot": [0, 0, 0]}, {"name": vivas[m], "parent": "todo", "pivot": [0, 0, 0], **({"rotation": [-90, 0, 0]} if vivas[m] == "echada" else {}), "cubes": piezas}]
        todos = [c for h in huesos for c in h.get("cubes", ())]
        pesos += sum(len(c["uv"]) for c in todos)
        lejos = max(max(abs(c["origin"][i]), abs(c["origin"][i] + c["size"][i])) for c in todos for i in (0, 2))
        abajo, arriba = min(c["origin"][1] for c in todos), max(c["origin"][1] + c["size"][1] for c in todos)
        # El dibujo de Java es un cuadrado con mucho hueco: aquí se corta por donde acaba lo que se usa, que en memoria es la mitad.
        ancho, alto = (max(max(u["uv"][i], u["uv"][i] + u["uv_size"][i]) for c in todos for u in c["uv"].values()) for i in (0, 1))
        ancho, alto = min(atlas.ancho, math.ceil(ancho - 0.001)), min(atlas.alto, math.ceil(alto - 0.001))
        forma = geometria(f"obra.{n}", ancho, alto, huesos, (r(lejos / 8 + 1), r((arriba - abajo) / 16 + 1), r((arriba + abajo) / 32)))
        # Dos fases pueden cambiar solo en el dibujo.
        f = iguales.setdefault(json.dumps([huesos, ancho, alto]), n)
        if f == n:
            formas.append(forma)
        imagen = atlas.imagen().crop((0, 0, ancho, alto))
        d = dibujos.setdefault(imagen.tobytes(), n)
        if d == n:
            guardar(BEDROCK / f"textures/entity/obra/{n}.png", imagen)
        lista.append((n, f, d))
        # Para los botones de «Mi perfil»: la clave es la de cada pieza en Coleccion.java. Una estatua sin terminar sale en su menú, en la fase por la que va.
        clave = m.split("/")[1] if m.startswith("entrada/") else m if re.fullmatch(r"monumento/(?:fase[0-2]|(?!fase)[a-z]+[34])", m) else {
            "monumento/calva5": "calva/miniatura", "obra/pedestal": "calva/figura", **{f"monumento/{o}5": f"{o}/miniatura" for o in OTRAS}, **{f"obra/{o}_pedestal": f"{o}/figura" for o in OTRAS}, **{f"trofeo/{t}": f"trofeo/{t}" for t in ("arana", "jabali", "tortuga")}, "asalto/trono": "asalto/trono", "fiesta/cubitera": "fiesta/cubitera"}.get(m)
        if clave:
            iconos[f"calvoscraft:{clave}"] = en_pequeno(n, forma, imagen, todos)
    for n in ("atril", "torreta", "pirata"):
        guardar(BEDROCK / f"textures/calvoscraft/base_{n}.png", Image.open(RES / f"textures/item/base/icono_{n}.png").convert("RGBA").resize((96, 96), Image.Resampling.LANCZOS))
        iconos[f"calvoscraft:base/icono_{n}"] = f"calvoscraft/base_{n}"
    # Dónde se puede exponer un objeto (ver Expositor.java): en la ciudad no son una obra, pero hay que elegirlos en una ventana.
    for n in ("peana", "vitrina", "pared"):
        guardar(BEDROCK / f"textures/calvoscraft/expositor_{n}.png", Image.open(RES / f"textures/item/icono/expositor/{n}.png").convert("RGBA").resize((96, 96), Image.Resampling.LANCZOS))
        iconos[f"calvoscraft:expositor/{n}"] = f"calvoscraft/expositor_{n}"
    guardar(DATOS / "iconos_obras.json", iconos)
    # En la sala no llega la luz: con los gráficos avanzados se vería a oscuras.
    for n in dibujos.values():
        if n.startswith(("suerte_", "casino_", "rotulo_")) or n.startswith("portal_") and n.endswith("_cristal"):
            luce(BEDROCK / f"textures/entity/obra/{n}.png", SALA)
        elif n.startswith(("juguete_bola", "juguete_pista", "juguete_rayo", "juguete_charco", "juguete_focos")):
            luce(BEDROCK / f"textures/entity/obra/{n}.png")
    cual, tallas = P("cual"), ["", *map(talla, (m for m, _ in modelos))]
    for t in sorted(set(tallas)):
        suyas = [q if a == t else lista[0] for q, a in zip(lista, tallas)]
        usa = {f for _, f, _ in suyas}
        grupo = json.loads(json.dumps([q for q in formas if q["description"]["identifier"].split(".")[-1] in usa]))
        for q in grupo:
            q["description"]["identifier"] = q["description"]["identifier"].replace(".obra.", f".obra{t}.")
        f = BEDROCK / f"models/entity/obra{t}.geo.json"
        guardar(f, {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(grupo)})
        # Son cientos de miles de láminas: sin los «.0» el móvil lee una quinta parte menos.
        f.write_text(re.sub(r"(\d)\.0(?=[,\]])", r"\1", f.read_text()))
        una_talla(f"obra{t}", suyas, cual)
    print(len(lista) - 1, "obras,", pesos, "caras")
    return {"obras": ["nada", *(m for m, _ in modelos)], "obras_talla": tallas}


#: Las figuras de la ciudad que no son una obra: la luz, que solo se ve en Java, y la abeja, que es una criatura (ver ciudad/Abeja.java).
SIN_OBRA = "haz", "vuela", "alas"
#: Lo que se mueve en los comercios, al ritmo de Comercios.java.
VIVAS = {"giro": {"rotation": [0, "q.life_time * 45", 0]}, "rueda": {"rotation": [0, 0, "q.life_time * 22.5"]}, "vaiven": {"rotation": [0, "math.sin(q.life_time * 90) * 28", 0]}, "tren": {"position": [0, 0, "math.sin(q.life_time * 90) * 32"]},
         "horas": {"rotation": [0, 0, "q.time_of_day * 720"]}, "minutos": {"rotation": [0, 0, "q.time_of_day * 8640"]}}


def expuestos():
    """Lo que se expone en una parcela, con las mismas formas que en la mano. El soporte es una obra; el sitio, la vuelta y el tamaño los dice el servidor (ver ObraBedrock.java)."""
    nombres = [n for n in json.loads((DATOS / "expositor.json").read_text()) if "|" not in n and (BEDROCK / f"models/entity/gorro/{n.replace('/', '_')}.geo.json").exists()]
    claves = [n.replace("/", "_") for n in nombres]
    entidad("expuesto", [], {c: f"textures/entity/gorro/{c}" for c in claves}, {"todo": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{c}" for c in claves]}, "textures": {"Array.dibujos": [f"Texture.{c}" for c in claves]}},
        "geometry": f"Array.formas[{P('cual')}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{P('cual')}]"], **brillo(1, 0.86)}},
        animaciones={"postura": {"loop": True, "bones": {"gorro": {"rotation": [0, P("giro"), 0]}, "x": {"scale": P("escala")}, "z": {"rotation": [0, 0, f"-{P('vuelta')}"]}}}},
        geometry={c: f"geometry.calvoscraft.gorro.{c}" for c in claves}, scripts={"animate": ["postura"]})
    return {"expuestos": nombres}


def una_talla(nombre, lista, cual):
    vidrio = [n.endswith(("_cristal", "_halo")) and not n.startswith("entrada") for n, *_ in lista]
    entidad(nombre, list(dict.fromkeys(f for _, f, _ in lista)), {d: f"textures/entity/obra/{d}" for *_, d in lista}, {"todo": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{f}" for _, f, _ in lista]}, "textures": {"Array.dibujos": [f"Texture.{d}" for *_, d in lista]}, "materials": {"Array.telas": [f"Material.{'vidrio' if v else 'default'}" for v in vidrio]}},
        "geometry": f"Array.formas[{cual}]", "materials": [{"*": f"Array.telas[{cual}]"}], "textures": [f"Array.dibujos[{cual}]"], **brillo(1, 0.72)}},
        materiales={"default": "entity_alphatest", "vidrio": "entity_alphablend"},
        animaciones={"postura": {"loop": True, "bones": {"todo": {"rotation": [P("cabeceo") if nombre.endswith("_juguete") else 0, P("giro"), 0]}, "tapa": {"rotation": ["v.tapa", 0, 0]}, **VIVAS}}},
        scripts={"initialize": ["v.tapa = 0;"], "pre_animation": [f"v.tapa = math.lerp(v.tapa, {P('abierto')} ? -75 : 0, math.min(1, q.delta_time * 9));"], "animate": ["postura"]})


def postes():
    """El bloque de cielo de los postes: tres capas animadas, una dentro de otra, y las aristas doradas. Da una vuelta cada 21 segundos, como en Java."""
    lado = generar_postes.LADO
    dibujos, listas, huesos, pintores = {}, {}, [], {}
    for capa, dentro, nombres, tics in (("nebulosa", 0.9, [f"nebulosa_{b}" for b in BARRIOS], 4), ("estrellas", 0.5, ["estrellas"], 2), ("grandes", 0.1, ["estrellas_grandes"], 2)):
        listas[capa] = []
        for n in nombres:
            tira = abrir(RES / f"textures/item/poste/{n}.png")
            cuadros = tira.height // tira.width
            for i in range(cuadros):
                guardar(BEDROCK / f"textures/entity/cielo/{n}_{i}.png", tira.crop((0, i * tira.width, tira.width, (i + 1) * tira.width)))
                dibujos[f"{n}_{i}"] = f"textures/entity/cielo/{n}_{i}"
                listas[capa].append(f"Texture.{n}_{i}")
        m = lado - dentro
        # Medidas de un dibujo de 64 por bloque.
        cara = {"uv": [r((8 - m) * 4), r((8 - m) * 4)], "uv_size": [r(m * 8), r(m * 8)]}
        huesos.append({"name": capa, "parent": "canto", "pivot": [0, 0, 0], "cubes": [{"origin": [r(-m)] * 3, "size": [r(2 * m)] * 3, "uv": {q: cara for q in ("north", "south", "east", "west", "up", "down")}}]})
        cual = f"math.mod(math.floor(q.life_time * {20 / tics:g}), {cuadros})" + (f" + {P('cual')} * {cuadros}" if len(nombres) > 1 else "")
        pintores[capa] = {"arrays": {"textures": {f"Array.{capa}": listas[capa]}}, "geometry": "Geometry.bloque", "materials": [{"*": "Material.default"}], "textures": [f"Array.{capa}[{cual}]"], "part_visibility": solo(capa), **brillo(1, 1)}
    atlas = Atlas()
    huesos.append({"name": "marco", "parent": "canto", "pivot": [0, 0, 0], "cubes": sum(cubos("poste/marco", atlas).values(), [])})
    oro = Image.new("RGBA", (64, 64))
    oro.paste(atlas.imagen(), (0, 0))
    assert atlas.ancho <= 64 and atlas.alto <= 64, (atlas.ancho, atlas.alto)
    guardar(BEDROCK / "textures/entity/cielo/marco.png", oro)
    dibujos["marco"] = "textures/entity/cielo/marco"
    pintores["marco"] = {"geometry": "Geometry.bloque", "materials": [{"*": "Material.default"}], "textures": ["Texture.marco"], "part_visibility": solo("marco"), **brillo(1, 0.86)}
    # Apoyado en una esquina: primero se pone de canto y después se inclina.
    armazon = [{"name": "giro", "pivot": [0, 0, 0]}, {"name": "inclina", "parent": "giro", "pivot": [0, 0, 0], "rotation": [35.264, 0, 0]}, {"name": "canto", "parent": "inclina", "pivot": [0, 0, 0], "rotation": [0, 0, 45]}]
    guardar(BEDROCK / "models/entity/cielo.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("cielo.bloque", 64, 64, armazon + huesos, (2, 2, 0))]})
    entidad("cielo", ["bloque"], dibujos, pintores, animaciones={"vueltas": {"loop": True, "bones": {"giro": {"rotation": [0, "q.life_time * 17", 0]}}}}, scripts={"animate": ["vueltas"]})
    return {"cielos": list(BARRIOS)}


def suerte():
    """La rueda, los carretes con su palanca y las cifras del bote. El servidor solo dice dónde se para cada cosa: el giro lo hace el juego, con las mismas cuentas que SalaSuerte.java."""
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/SalaSuerte.java").read_text()
    numeros = lambda n: [float(v) for v in re.search(rf"\b{n} = \{{?([\d., -]+?)\}}?F?;", java)[1].split(",")]
    para, pasan, frena = numeros("PARA"), numeros("PASAN"), numeros("FRENA")[0]
    giro, vueltas, frena_rueda = (numeros(n)[0] for n in ("GIRO", "VUELTAS", "FRENA_RUEDA"))
    curva = lambda tics, potencia: f"(1 - math.pow(1 - math.clamp((q.life_time - v.desde) / {tics / 20:g}, 0, 1), {potencia:g}))"
    tarda = "q.life_time - v.desde"

    def cosa(nombre, huesos, atlas, ve, gira, antes):
        for h in huesos[1:]:
            h["cubes"] = esculpida(h["cubes"]) if not h["name"].startswith("k") else h["cubes"]
        guardar(BEDROCK / f"models/entity/{nombre}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria(f"{nombre}.todo", atlas.ancho, atlas.alto, huesos, ve)]})
        guardar(BEDROCK / f"textures/entity/{nombre}/todo.png", atlas.imagen())
        luce(BEDROCK / f"textures/entity/{nombre}/todo.png", SALA)
        entidad(nombre, ["todo"], ["todo"], {"todo": {"geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], "textures": ["Texture.todo"], **brillo(1, 1)}},
                animaciones={"gira": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, **gira}}},
                scripts={"initialize": ["v.listo = 0;"], "pre_animation": antes, "animate": ["gira"]})

    # Los carretes: mirando hacia el norte, el primero queda a la izquierda de quien juega.
    gira, inicio, cambio, cuentas = {}, [], [], []
    for i, p in enumerate("abc"):
        gira[f"k{i}"] = {"rotation": [f"v.k{i} * 30", 0, 0]}
        inicio.append(f"v.k{i} = {P(p)}; v.d{i} = v.k{i}; v.h{i} = v.k{i};")
        cambio.append(f"v.d{i} = math.mod(math.round(v.k{i}), 12); v.h{i} = v.d{i} + {pasan[i]:g} + math.mod({P(p)} - v.d{i} + 12, 12);")
        cuentas.append(f"v.k{i} = v.d{i} + (v.h{i} - v.d{i}) * {curva(para[i], frena)};")
    pie = (17, -6, -3)
    gira["palanca"] = {"rotation": [f"68 * math.clamp({tarda} < 0.45 ? ({tarda}) / 0.25 : 1 - ({tarda} - 0.45) / 0.45, 0, 1)", 0, 0]}
    empieza = lambda inicio, cambio: [
        f"v.listo == 0 ? {{ v.listo = 1; v.tirada = {P('tirada')}; v.desde = -100; {inicio} }};",
        f"v.tirada != {P('tirada')} ? {{ v.tirada = {P('tirada')}; v.desde = q.life_time; {cambio} }};"]
    # Una forma y un dibujo por estilo. La figura de encima hace los mismos gestos que en Java: ver postura() en SalaSuerte.java.
    (temas, figuras), formas = temas_suerte(), []
    for tema, (base, delante, escala) in zip(temas, figuras):
        atlas, huesos = Atlas(), [{"name": "todo", "pivot": [0, 0, 0]}]
        for i in range(3):
            lugar = ((i - 1) * 7.9, 0, 0.8)
            huesos.append({"name": f"k{i}", "parent": "todo", "pivot": list(lugar), "cubes": sum(cubos(f"suerte/carrete_{tema}_{i}", atlas, 1, lugar).values(), [])})
        huesos.append({"name": "palanca", "parent": "todo", "pivot": list(pie), "cubes": esculpida(sum(cubos(f"suerte/palanca_{tema}", atlas, 1, pie).values(), []))})
        if escala:
            lugar = (0, r(base + 12 * escala - 27), r(-delante))
            huesos.append({"name": "figura", "parent": "todo", "pivot": list(lugar), "cubes": esculpida(sum(cubos(f"suerte/remate_{tema}", atlas, escala, lugar).values(), []))})
        formas.append(geometria(f"tragaperras.{tema}", atlas.ancho, atlas.alto, huesos, (5, 5, 1)))
        guardar(BEDROCK / f"textures/entity/tragaperras/{tema}.png", atlas.imagen())
        luce(BEDROCK / f"textures/entity/tragaperras/{tema}.png", SALA)
    guardar(BEDROCK / "models/entity/tragaperras.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    dura = numeros("DURA")
    es = lambda *valores: "(" + "".join(f"{P('tema')} == {n} ? ({v}) : (" for n, v in valores) + "0" + ")" * len(valores) + ")"
    arco, vaiven, cuanto = "math.sin(180 * v.u)", "math.sin(360 * v.n * v.u)", "(v.cual >= 2)"
    hincha = "math.min(1, v.u / 0.7) * math.min(1, (1 - v.u) / 0.08)"
    suave = "v.u * v.u * (3 - 2 * v.u)"
    gira["figura"] = {
        "position": [f"-4.6 * {cuanto} * {es((2, vaiven))}",
                     f"{cuanto} * {es((1, f'5 * math.abs({vaiven})'), (2, f'0.7 * {arco} * math.abs(math.sin(2292 * v.u))'), (4, f'12 * {figuras[4][2]:g} * (v.e - 1)'), (5, f'5 * {arco}'), (6, f'8 * {arco}'))}",
                     f"-6 * {cuanto} * {es((3, arco))}"],
        "rotation": [f"-20 * {cuanto} * {es((3, arco))}",
                     f"{cuanto} * {es((3, f'9 * {arco} * math.sin(720 * v.n * v.u)'), (5, f'360 * v.n * {suave}'), (6, f'720 * v.n * {suave}'))}",
                     f"v.cual == 1 ? 5 * {arco} * math.sin(2865 * v.u) : {cuanto} * {es((1, f'14 * {arco} * math.sin(720 * v.n * v.u)'))}"],
        "scale": "v.e"}
    cuentas += [
        f"v.gesto != {P('gesto')} ? {{ v.gesto = {P('gesto')}; v.cual = math.mod(v.gesto, 4); v.gana = q.life_time; }};",
        "v.n = v.cual == 3 ? 3 : 1;",
        f"v.u = v.cual == 0 ? 0 : math.clamp((q.life_time - v.gana) / (v.cual == 1 ? {dura[1] / 20:g} : v.cual == 2 ? {dura[2] / 20:g} : {dura[3] / 20:g}), 0, 1);",
        f"t.h = {cuanto} && {P('tema')} == 4 ? {hincha} : 0;", "v.e = 1 + (v.cual == 3 ? 0.3 : 0.16) * t.h + 0.03 * t.h * math.sin(4011 * v.u);"]
    inicio.append(f"v.gesto = {P('gesto')}; v.cual = 0; v.gana = 0;")
    entidad("tragaperras", temas, temas, {"todo": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{t}" for t in temas]}, "textures": {"Array.dibujos": [f"Texture.{t}" for t in temas]}},
        "geometry": f"Array.formas[{P('tema')}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{P('tema')}]"], **brillo(1, 1)}},
        animaciones={"gira": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, **gira}}},
        scripts={"initialize": ["v.listo = 0;"], "pre_animation": empieza(" ".join(inicio), " ".join(cambio)) + cuentas, "animate": ["gira"]})

    # La rueda. La entidad está en el centro del disco; la lengüeta, por encima.
    atlas, alto = Atlas(), (45.4 - 24.4) * 2.5
    lugar = (0, r(alto), -8.5)
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "disco", "parent": "todo", "pivot": [0, 0, 0], "cubes": sum(cubos("suerte/rueda", atlas, 2.5).values(), [])},
              {"name": "lengueta", "parent": "todo", "pivot": list(lugar), "cubes": sum(cubos("suerte/lengueta", atlas, 2.5, lugar).values(), [])}]
    cosa("rueda", huesos, atlas, (9, 9, 0), {"disco": {"rotation": [0, 0, "v.g"]}, "lengueta": {"rotation": [0, 0, "-24 * v.golpe"]}},
         empieza(f"v.g = {P('para')}; v.de = v.g; v.a = v.g;", f"v.de = math.mod(v.g, 360); v.a = v.de + {vueltas * 360:g} + math.mod({P('para')} - v.de + 360, 360);")
         + [f"v.g = v.de + (v.a - v.de) * {curva(giro, frena_rueda)};", "t.f = v.g * 16 / 360 + 0.5; t.f = t.f - math.floor(t.f);", f"v.golpe = {tarda} < {giro / 20:g} ? math.max(0, 1 - t.f * 3) : 0;"])

    # El bote: la moneda y hasta cinco cifras, centradas.
    ancho, alto, dibujos = 9.4, 15, {}
    for i in range(10):
        im = Image.new("RGBA", (94, 150))
        ImageDraw.Draw(im).text((47, 76), str(i), fill=(255, 224, 116, 255), font=fuente(138), anchor="mm", stroke_width=8, stroke_fill=(96, 44, 8, 255))
        guardar(BEDROCK / f"textures/entity/bote/c{i}.png", im.resize((64, 128), Image.Resampling.LANCZOS))
        luce(BEDROCK / f"textures/entity/bote/c{i}.png", SALA)
        dibujos[f"c{i}"] = f"textures/entity/bote/c{i}"
    formas, pintores = [], {}
    n = P("monedas")
    cuantas = f"({n} < 10 ? 0 : {n} < 100 ? 1 : {n} < 1000 ? 2 : {n} < 10000 ? 3 : 4)"
    for i in range(5):
        for c in range(i, 5):
            formas.append(geometria(f"bote.f{i}{c}", 16, 16, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [
                {"origin": [r((c / 2 - i) * ancho - ancho / 2 + 7.5), r(-alto / 2), 0], "size": [ancho, alto, 0], "uv": {"north": {"uv": [0, 0], "uv_size": [16, 16]}}}]}], (6, 3, 0)))
        pintores[f"c{i}"] = {"arrays": {"textures": {"Array.cifras": [f"Texture.c{k}" for k in range(10)]}, "geometries": {"Array.formas": [f"Geometry.f{i}{max(i, c)}" for c in range(5)]}},
                             "geometry": f"Array.formas[{cuantas}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.cifras[math.mod(math.floor({n} / {10 ** i}), 10)]"],
                             "part_visibility": [{"*": f"{cuantas} >= {i}"}], **brillo(1, 1)}
    moneda = Image.open(RES / "textures/gui/monedas/moneda.png").convert("RGBA")
    lienzo = Image.new("RGBA", (64, 64))
    moneda = moneda.resize((round(moneda.width * 60 / moneda.height), 60), Image.Resampling.LANCZOS)
    lienzo.alpha_composite(moneda, ((64 - moneda.width) // 2, 2))
    guardar(BEDROCK / "textures/entity/bote/moneda.png", lienzo)
    luce(BEDROCK / "textures/entity/bote/moneda.png", SALA)
    dibujos["moneda"] = "textures/entity/bote/moneda"
    for c in range(5):
        formas.append(geometria(f"bote.m{c}", 16, 16, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [
            {"origin": [r(-(c + 1) / 2 * ancho - 6.5), -6.5, 0], "size": [13, 13, 0], "uv": {"north": {"uv": [0, 0], "uv_size": [16, 16]}}}]}], (6, 3, 0)))
    pintores["moneda"] = {"arrays": {"geometries": {"Array.formas": [f"Geometry.m{c}" for c in range(5)]}}, "geometry": f"Array.formas[{cuantas}]", "materials": [{"*": "Material.default"}], "textures": ["Texture.moneda"], **brillo(1, 1)}
    guardar(BEDROCK / "models/entity/bote.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    entidad("bote", [q["description"]["identifier"].split(".")[-1] for q in formas], dibujos, pintores, animaciones={"postura": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["postura"]})


def lluvia():
    """El dinero de las tragaperras: una figura con todas las monedas, que solo existe mientras se mueven. Las cuentas son las de Lluvia.java; allí van hasta quien ha jugado y aquí, hacia delante."""
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/Lluvia.java").read_text()
    lista = lambda n: [float(v.strip(" F")) for v in re.search(rf"\b{n} = \{{(.+?)\}}", java)[1].split(",")]
    n = lambda q: float(re.search(rf"\b{q} = ([\d.]+)F?[,;]", java)[1])
    tope, atlas, giros = int(n("TOPE")), Atlas(), {}
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}]
    mano, ranura, sale, llegan, abren, destino = (lista(q) for q in ("MANO", "RANURA", "SALE", "LLEGAN", "ABREN", "DESTINO"))
    entre = lambda v: f"math.clamp({v}, 0, 1)"
    suelto = lambda k, paso: (k * paso + 0.31) % 1
    va = lambda a, b, u: f"({r(a)} + {r(b - a)} * {u})"
    entra, tic = f"{P('entra')} == 1", "v.t"
    for k in range(tope):
        huesos.append({"name": f"m{k}", "parent": "todo", "pivot": [0, 0, 0], "cubes": sum(cubos("suerte/moneda", atlas, n("MONEDA")).values(), [])})
        l = suelto(k, 0.618) - 0.5
        s = f"(v.t - {r(k * n('CADA'))})"
        a, b, h = entre(f"{s} / {n('CAE'):g}"), entre(f"({s} - {n('CAE'):g}) / {n('BOTA'):g}"), entre(f"{s} / {n('CAE') + n('BOTA'):g}")
        c = entre(f"(v.t - v.recoge - {r(k * 0.6)}) / {n('RECOGE'):g}")
        lejos = llegan[0] + llegan[1] * suelto(k, 0.7549)
        cae = [f"math.lerp({va(l * abren[0], l * abren[1], h)}, {destino[0]:g}, {c} * {c})",
               f"math.lerp({P('sale')} * (1 - {a}) + {4 * n('SALTO'):g} * {a} * (1 - {a}) + {4 * n('BOTE'):g} * {b} * (1 - {b}) + {n('SUELO'):g}, {destino[1]:g}, {c} * {c})",
               f"math.lerp({va(sale[1], lejos, h)}, {destino[2]:g}, {c} * {c})"]
        mide = f"{s} <= 0 ? 0 : math.min({entre(f'{s} / 2')}, {entre(f'(1 - {c}) * 3')})"
        gira = (f"540 * {h} - 450", f"{r(suelto(k, 0.27) * 360)} + 200 * {c}")
        if k < 3:  # solo entran tres como mucho
            s = f"(v.t - {k * n('CADA_PAGO'):g})"
            u = entre(f"{s} / {n('PAGO'):g}")
            paga = [va(mano[i], ranura[i], u) + (f" + {4 * n('SUBE_PAGO'):g} * {u} * (1 - {u})" if i == 1 else "") for i in range(3)]
            cae = [f"{entra} ? ({p}) : ({q})" for p, q in zip(paga, cae)]
            mide = f"{entra} ? ({s} <= 0 ? 0 : math.min({entre(f'{s} / 5')}, {entre(f'(1 - {u}) * 5')})) : ({mide})"
            gira = tuple(f"{entra} ? {v} * {u} : ({q})" for v, q in zip((360, 90), gira))
        giros[f"m{k}"] = {"position": [f"-({cae[0]})", cae[1], f"-({cae[2]})"], "rotation": [*gira, 0], "scale": f"{k} < {P('cuantas')} ? ({mide}) : 0"}
    guardar(BEDROCK / "models/entity/lluvia.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("lluvia.todo", atlas.ancho, atlas.alto, huesos, (8, 4, 1.5))]})
    guardar(BEDROCK / "textures/entity/lluvia/todo.png", atlas.imagen())
    luce(BEDROCK / "textures/entity/lluvia/todo.png", SALA)
    entidad("lluvia", ["todo"], ["todo"], {"todo": {"geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], "textures": ["Texture.todo"], **brillo(1, 1)}},
            animaciones={"cae": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, **giros}}},
            scripts={"pre_animation": ["v.t = q.life_time * 20;", f"v.recoge = {n('CADA'):g} * {P('cuantas')} + {n('CAE') + n('BOTA') + n('ESPERA'):g};"], "animate": ["cae"]})


# --- Las mesas del Casino ------------------------------------------------------------------------------------------------

def monedas_mesas():
    """Lo que se paga y lo que sale en las mesas y en la carrera: ver Veintiuna, Tapete y CarreraCerdos."""
    juego = lambda n: (RAIZ / f"mod/src/main/java/gg/calvos/craft/juego/{n}.java").read_text()
    lista = lambda n, t: [int(q) for q in re.search(rf"\b{n} = (?:\{{|Set\.of\()([\d, ]+)", t)[1].split(",")]
    fichas, pagan, rojos = lista("FICHAS", juego("MenuMesa")), lista("PAGAN", juego("CarreraCerdos")), tapete.ROJOS
    pone = sorted({a * k for a in fichas for k in (1, 2)})
    ganan = {2 * a for a in pone} | {a * 11 // 5 for a in fichas} | {a * p for a in fichas for p in pagan}
    salen = [(f"&{'a' if n == 0 else 'c' if n in rojos else 'f'}&l{n}{'' if n == 0 else ' rojo' if n in rojos else ' negro'}", 1.5, True) for n in range(37)]
    return [(f"&c&l-{a}¤", 0.8, True) for a in pone] + [(f"&a&l+{v:,}¤".replace(",", "."), 1.1, True) for v in sorted(ganan)] + [(f"&a&l+{v}¤", 0.9, True) for v in pone] + salen


def mesas():
    """Las manos de la Veintiuna, el plato y las fichas de la ruleta y las cifras de la taquilla. Las cuentas son las de MesasCasino.java: si cambian allí, repetir esto."""
    from generar_menu_mesas import carta, ficha
    from generar_menu_ivy import Lienzo
    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/MesasCasino.java").read_text()
    n = lambda q: float(re.search(rf"\b{q} = ([\d.]+)F?[,;]", java)[1])
    quieto = {"materials": [{"*": "Material.default"}], **brillo(1, 1)}
    lucen = lambda carpeta: [luce(f, SALA) for f in sorted((BEDROCK / f"textures/entity/{carpeta}").glob("*.png"))]

    # Una mano: hasta ocho cartas, cada una sobre la anterior, y lo que suma. Un punto de letra son 0,22 de modelo.
    px, ancho, alto, paso = 0.55 * 0.025 * 16, 20, 28, 12
    for k in range(53):
        guardar(BEDROCK / f"textures/entity/mano/n{k}.png", carta(k).resize((78, 111), Image.Resampling.LANCZOS))
    formas, pintores = [], {}
    cuantas = "v.n"
    for i in range(8):
        formas.append(geometria(f"mano.c{i}", 16, 16, [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "mesa", "parent": "todo", "pivot": [0, 0, 0]}, {"name": "cartas", "parent": "mesa", "pivot": [0, 0, 0], "cubes": [plancha((i * paso + ancho / 2) * px, 10 * px, -0.06 * (i + 1), ancho * px, alto * px, 0, 0, 16, 16)]}]))
        pintores[f"c{i}"] = {"arrays": {"textures": {"Array.naipes": [f"Texture.n{k}" for k in range(53)]}}, "geometry": f"Geometry.c{i}", "textures": [f"Array.naipes[math.max({P(f'c{i}')} - 1, 0)]"], "part_visibility": [{"*": f"{P(f'c{i}')} > 0"}], **quieto}
    for k in range(1, 23):
        im, w, h = letrero("Se pasa" if k == 22 else str(k), (255, 156, 148) if k == 22 else (255, 214, 110) if k == 21 else (255, 255, 255))
        guardar(BEDROCK / f"textures/entity/mano/s{k}.png", im)
        formas.append(geometria(f"mano.s{k}", *im.size, [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "mesa", "parent": "todo", "pivot": [0, 0, 0], "cubes": [plancha(0, -1 * px, -0.06, w * px, h * px, 0, 0, *im.size)]}]))
    suma = f"math.max({P('suma')} - 1, 0)"
    pintores["suma"] = {"arrays": {"geometries": {"Array.formas": [f"Geometry.s{k}" for k in range(1, 23)]}, "textures": {"Array.sumas": [f"Texture.s{k}" for k in range(1, 23)]}}, "geometry": f"Array.formas[{suma}]", "textures": [f"Array.sumas[{suma}]"], "part_visibility": [{"*": f"{P('suma')} > 0"}], **quieto}
    guardar(BEDROCK / "models/entity/mano.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    lucen("mano")
    entidad("mano", [q["description"]["identifier"].split(".")[-1] for q in formas], [f"n{k}" for k in range(53)] + [f"s{k}" for k in range(1, 23)], pintores,
            animaciones={"postura": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, "mesa": {"rotation": [f"{P('crupier')} == 1 ? -52 : -66", 0, 0]}, "cartas": {"position": [f"-({cuantas} * {paso * px:g} + {(ancho - paso) * px:g}) / 2", 0, 0]}}}},
            scripts={"pre_animation": ["v.n = " + " + ".join(f"({P(f'c{i}')} > 0)" for i in range(8)) + ";"], "animate": ["postura"]})

    # El plato y la bola: las mismas curvas que Plato.disco() y Plato.bola().
    escala, giro, cae = n("RULETA"), n("GIRO"), n("CAE")
    fuera, dentro, vueltas, bola, frena, frena_bola = (n(q) for q in ("FUERA", "DENTRO", "VUELTAS", "VUELTAS_BOLA", "FRENA", "FRENA_BOLA"))
    atlas = Atlas()
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}, *({"name": q, "parent": "todo", "pivot": [0, 0, 0], "cubes": esculpida(sum(cubos(f"suerte/{m}", atlas, escala).values(), []))} for q, m in (("disco", "plato"), ("bola", "bola")))]
    guardar(BEDROCK / "models/entity/plato.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco([geometria("plato.todo", atlas.ancho, atlas.alto, huesos)])})
    guardar(BEDROCK / "textures/entity/plato/todo.png", atlas.imagen())
    lucen("plato")
    entidad("plato", ["todo"], ["todo"], {"todo": {"geometry": "Geometry.todo", "textures": ["Texture.todo"], **quieto}},
            animaciones={"gira": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, "disco": {"rotation": [0, "-v.g", 0]}, "bola": {"rotation": [0, "-v.a", 0], "position": [0, "v.alto", 0], "scale": "v.lejos"}}}},
            scripts={"initialize": ["v.listo = 0;"], "animate": ["gira"], "pre_animation": [
                f"v.listo == 0 ? {{ v.listo = 1; v.tirada = {P('tirada')}; v.desde = -100; }};",
                f"v.tirada != {P('tirada')} ? {{ v.tirada = {P('tirada')}; v.desde = q.life_time; }};",
                f"t.u = math.clamp((q.life_time - v.desde) / {giro / 20:g}, 0, 1); t.b = math.min(1, t.u * {giro / cae:g});",
                f"v.g = {vueltas * 360:g} * (1 - math.pow(1 - t.u, {frena:g}));",
                f"v.a = v.g - {P('para')} * {360 / 37:.5f} - {bola * 360:g} * math.pow(1 - t.b, {frena_bola:g});",
                "t.cae = math.clamp((t.b - 0.7) / 0.3, 0, 1); t.bote = math.abs(math.cos(t.cae * 450)) * (1 - t.cae);",
                f"v.lejos = q.life_time - v.desde > {giro / 20 + 5:g} ? 0 : (t.b < 0.7 ? 1 : ({dentro:g} + {r((fuera - dentro) * 0.9)} * t.bote) / {fuera:g});",  # sin tirada no hay bola
                f"v.alto = {escala:g} * (t.b < 0.7 ? 0.9 : 0.42 + 0.48 * t.bote);"]})

    # Las fichas del tapete: una por casilla. Cada propiedad lleva quince.
    colores = Lienzo(0, 0, 40, 10)
    for k, v in enumerate((10, 25, 50, 100)):
        ficha(colores, 10 * k + 5, 4.8, 4.4, v)
    im = colores.lista().resize((256, 64), Image.Resampling.LANCZOS)
    guardar(BEDROCK / "textures/entity/fichas/todo.png", im)
    huesos, ve = [{"name": "todo", "pivot": [0, 0, 0]}], [{"*": True}]
    for c, (_, medias, fila) in enumerate(tapete.casillas()):
        x, z, m = (medias + 1 - 13) * escala, (10.3 - fila) * escala, 1.76 * escala
        lados = {q: {"uv": [c % 4 * 64 + 28, 58], "uv_size": [8, 2]} for q in ("north", "south", "east", "west")}
        huesos.append({"name": f"f{c}", "parent": "todo", "pivot": [0, 0, 0], "cubes": [{"origin": [r(x - m / 2), r(0.02 * (medias % 2 == 0) + 0.04 * (fila % 2 == 0)), r(z - m / 2)], "size": [r(m), 0.05, r(m)], "uv": {"up": {"uv": [c % 4 * 64 + 64, 64], "uv_size": [-64, -64]}}}]})
        ve.append({f"f{c}": f"math.mod(math.floor({P(chr(ord('a') + c // 15))} / {2 ** (c % 15)}), 2) >= 1"})
    guardar(BEDROCK / "models/entity/fichas.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco([geometria("fichas.todo", *im.size, huesos)])})
    lucen("fichas")
    entidad("fichas", ["todo"], ["todo"], {"todo": {"geometry": "Geometry.todo", "textures": ["Texture.todo"], "part_visibility": ve, **quieto}},
            animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["giro"]})

    # La pizarra de la taquilla: lo que paga cada cerdo y cómo va la carrera. Un punto de su modelo, a escala.
    punto, pagan = n("TAQUILLA"), sorted(int(q) for q in re.search(r"PAGAN = \{(.+?)\}", (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/CarreraCerdos.java").read_text())[1].split(","))
    alto = 3.75 * punto
    formas, pintores = [], {}
    for v in pagan:
        im, w, h = letrero(f"×{v}", (255, 214, 110))
        guardar(BEDROCK / f"textures/entity/pizarra/x{v}.png", im)
    por_valor = [f"Texture.x{next((v for v in pagan if v >= k), pagan[-1])}" for k in range(pagan[-1] + 1)]
    # Todas las cifras en la misma caja: la de «×14».
    grande = max((Image.open(BEDROCK / f"textures/entity/pizarra/x{v}.png").size for v in pagan))
    for v in pagan:
        f = BEDROCK / f"textures/entity/pizarra/x{v}.png"
        im, base = Image.open(f).convert("RGBA"), Image.new("RGBA", grande)
        base.alpha_composite(im, ((grande[0] - im.width) // 2, 0))
        guardar(f, base)
    w, h = (v / FINURA * alto / 10 for v in grande)
    for i in range(6):
        formas.append(geometria(f"pizarra.l{i}", *grande, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [plancha(0, (5 - i) * alto + 0.1 * alto, 0, w, h, 0, 0, *grande)]}]))
        pintores[f"l{i}"] = {"arrays": {"textures": {"Array.pagos": por_valor}}, "geometry": f"Geometry.l{i}", "textures": [f"Array.pagos[{P(f'p{i}')}]"], "part_visibility": [{"*": f"{P(f'p{i}')} > 0"}], **quieto}
    estados = ["Haz tu apuesta", "En carrera", "Ya hay ganador"]
    for i, t in enumerate(estados):
        im, w, h = letrero(t, (255, 255, 255) if i != 1 else (255, 214, 110))
        guardar(BEDROCK / f"textures/entity/pizarra/e{i}.png", im)
        k = 2.7 * punto / 10
        formas.append(geometria(f"pizarra.e{i}", *im.size, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [plancha(-16 * punto, (6 * 3.75 + 0.55) * punto, 0, w * k, h * k, 0, 0, *im.size)]}]))
    pintores["estado"] = {"arrays": {"geometries": {"Array.formas": [f"Geometry.e{i}" for i in range(3)]}, "textures": {"Array.estados": [f"Texture.e{i}" for i in range(3)]}}, "geometry": f"Array.formas[{P('fase')}]", "textures": [f"Array.estados[{P('fase')}]"], **quieto}
    guardar(BEDROCK / "models/entity/pizarra.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    lucen("pizarra")
    entidad("pizarra", [q["description"]["identifier"].split(".")[-1] for q in formas], [*(f"x{v}" for v in pagan), *(f"e{i}" for i in range(3))], pintores,
            animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["giro"]})

    # El cartel de la carrera: aquí, lo que cambia. El fondo es una obra (ver cartel_carrera.py) y las medidas son las de MarcadorCarrera.java, en píxeles.
    marcador = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/MarcadorCarrera.java").read_text()
    m = lambda nombre: float(re.search(rf"\b{nombre} = ([\d.]+)", marcador)[1])
    corredores = re.findall(r'"(.+?)"', re.search(r"CERDOS = List.of\((.+?)\)", (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/CarreraCerdos.java").read_text())[1])
    metales = [tuple(bytes.fromhex(q)) for q in re.findall(r"0x(\w{6})", re.search(r"PUESTOS = \{(.+?)\}", marcador)[1])]
    fuera, dentro = cartel_carrera.ANCHO / 2, cartel_carrera.NOMBRES
    renglon = lambda i: cartel_carrera.ALTO - cartel_carrera.CIELO - cartel_carrera.CALLE * (i + 0.5) + 0.5  # el centro de cada calle, desde abajo
    for viejo in (BEDROCK / "textures/entity/marcador").glob("*.png"):
        viejo.unlink()
    raiz = {"name": "todo", "pivot": [0, 0, 0]}
    formas, pintores = [], {}
    # Los nombres, en una sola hoja: una lámina por calle, con su trozo.
    punto, ims = 16 * m("NOMBRE"), [letrero(q) for q in corredores]
    hoja, cubos_, v = Image.new("RGBA", (max(im.width for im, _, _ in ims), sum(im.height for im, _, _ in ims))), [], 0
    for i, (im, w, h) in enumerate(ims):
        hoja.paste(im, (0, v))
        cubos_.append(plancha(7 - fuera + w * punto / 2, renglon(i) - h * punto / 2 + 1, 0, w * punto, h * punto, 0, v, im.width, im.height))
        v += im.height
    guardar(BEDROCK / "textures/entity/marcador/nombres.png", hoja)
    formas.append(geometria("marcador.nombres", *hoja.size, [{**raiz, "cubes": cubos_}]))
    pintores["nombres"] = {"geometry": "Geometry.nombres", "textures": ["Texture.nombres"], **quieto}
    # A la derecha, lo que paga cada cerdo o en qué puesto va.
    punto = 16 * m("CIFRA")
    for v in pagan:
        guardar(BEDROCK / f"textures/entity/marcador/x{v}.png", Image.open(BEDROCK / f"textures/entity/pizarra/x{v}.png"))
    for i in range(6):
        im, base = letrero(f"{i + 1}.º", metales[i])[0], Image.new("RGBA", grande)
        base.alpha_composite(im, ((grande[0] - im.width) // 2, 0))
        guardar(BEDROCK / f"textures/entity/marcador/r{i}.png", base)
        for k in (0, 1):
            guardar(BEDROCK / f"textures/entity/marcador/c{i}_{k}.png", cartel_carrera.cuadrado(cartel_carrera.corredor(i, k)))
    w, h = (v / FINURA * punto for v in grande)
    for i in range(6):
        formas.append(geometria(f"marcador.l{i}", *grande, [{**raiz, "cubes": [plancha(fuera - cartel_carrera.PUESTOS / 2, renglon(i) - h / 2 + 1, 0, w, h, 0, 0, *grande)]}]))
        pintores[f"l{i}"] = {"arrays": {"textures": {"Array.pagos": por_valor, "Array.puestos": [f"Texture.r{k}" for k in range(6)]}}, "geometry": f"Geometry.l{i}", "textures": [f"{P('fase')} > 0 ? Array.puestos[{P(f'v{i}')}] : Array.pagos[{P(f'p{i}')}]"], "part_visibility": [{"*": f"{P(f'p{i}')} > 0"}], **quieto}
        # Los corredores: un píxel, un punto.
        formas.append(geometria(f"marcador.c{i}", 16, 16, [raiz, {"name": f"c{i}", "parent": "todo", "pivot": [0, 0, 0], "cubes": [plancha(dentro - fuera + 8, renglon(i) - 5.5, -0.2 - 0.02 * i, 16, 16, 0, 0, 16, 16)]}]))
        pintores[f"c{i}"] = {"arrays": {"textures": {"Array.pasos": [f"Texture.c{i}_{k}" for k in (0, 1)]}}, "geometry": f"Geometry.c{i}", "textures": [f"Array.pasos[{P('corre')} > 0 ? math.mod(math.floor(q.life_time * 6.7), 2) : 0]"], **quieto}
    punto = 16 * m("GRANDE")
    for i, t in enumerate(estados):
        im, w, h = letrero(t)
        guardar(BEDROCK / f"textures/entity/marcador/e{i}.png", im)
        formas.append(geometria(f"marcador.e{i}", *im.size, [{**raiz, "cubes": [plancha(0, cartel_carrera.ALTO - m("ROTULO") - h * punto / 2 + 1, 0, w * punto, h * punto, 0, 0, *im.size)]}]))
    pintores["estado"] = {"arrays": {"geometries": {"Array.formas": [f"Geometry.e{i}" for i in range(3)]}, "textures": {"Array.estados": [f"Texture.e{i}" for i in range(3)]}}, "geometry": f"Array.formas[{P('fase')}]", "textures": [f"Array.estados[{P('fase')}]"], **quieto}
    guardar(BEDROCK / "models/entity/marcador.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(formas)})
    lucen("marcador")
    entidad("marcador", [q["description"]["identifier"].split(".")[-1] for q in formas], ["nombres", *(f"x{v}" for v in pagan), *(f"r{i}" for i in range(6)), *(f"c{i}_{k}" for i in range(6) for k in (0, 1)), *(f"e{i}" for i in range(3))], pintores,
            animaciones={"giro": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, **{f"c{i}": {"position": [P(f"x{i}"), f"{P('corre')} * math.mod(math.floor(q.life_time * 6.7 + {i % 2}), 2)", 0]} for i in range(6)}}}}, scripts={"animate": ["giro"]})


def retratos():
    """Las caras de los botones de los menús. Las de los vecinos ya las dibuja generar_menu_misiones.py."""
    hoja = Image.open(RES / "textures/font/misiones_bustos.png")
    todos = [v["id"] for v in json.loads((DATOS / "vecinos.json").read_text())["vecinos"]]
    con_historia = json.loads((DATOS / "misiones.json").read_text())["vecinos"]
    vecinos = [v for v in todos if v in con_historia]
    for v in set(todos) - set(vecinos):
        guardar(BEDROCK / f"textures/calvoscraft/{v}.png", Image.open(RAIZ / f"herramientas/retrato_{v}.png").convert("RGBA").resize((96, 96), Image.Resampling.LANCZOS))
    n = hoja.height
    for i, v in enumerate(vecinos):
        guardar(BEDROCK / f"textures/calvoscraft/{v}.png", hoja.crop((i * n, 0, i * n + n, n)).resize((96, 96), Image.Resampling.LANCZOS))
    guardar(BEDROCK / "textures/calvoscraft/ivy.png", Image.open(RAIZ / "herramientas/retrato_ivy.png").convert("RGBA").resize((96, 96), Image.Resampling.LANCZOS))


def chispa():
    """La chispa de la cera, que aquí marca portales, sitios de una misión y premios.

    La de serie se mueve hacia donde le diga «variable.direction» y Geyser solo le manda el color: cada chispa dejaba varios errores en el registro del jugador.
    Esta lleva el mismo nombre, así que la sustituye, y le basta con el color."""
    im = Image.new("RGBA", (8, 8))
    for x, y, a in ((3, 0, 110), (3, 1, 200), (3, 2, 255), (3, 3, 255), (2, 3, 255), (1, 3, 200), (0, 3, 110), (2, 2, 120)):
        for p in ((x, y), (7 - x, y), (x, 7 - y), (7 - x, 7 - y)):
            im.putpixel(p, (255, 255, 255, a))
    guardar(BEDROCK / "textures/particle/calvos_chispa.png", im)
    guardar(BEDROCK / "particles/wax.json", {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": "minecraft:wax_particle", "basic_render_parameters": {"material": "particles_alpha", "texture": "textures/particle/calvos_chispa"}},
        "components": {
            "minecraft:emitter_rate_instant": {"num_particles": 1},
            "minecraft:emitter_lifetime_once": {"active_time": 1},
            "minecraft:emitter_shape_point": {"direction": ["math.random(-1, 1)", "math.random(-0.3, 1)", "math.random(-1, 1)"]},
            "minecraft:particle_initial_speed": 0.35,
            "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.6, 1.2)"},
            "minecraft:particle_motion_dynamic": {"linear_drag_coefficient": 1.2},
            "minecraft:particle_appearance_billboard": {
                "size": ["0.09 * math.sin(180 * v.particle_age / v.particle_lifetime)"] * 2, "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}},
            "minecraft:particle_appearance_tinting": {"color": ["variable.color.r", "variable.color.g", "variable.color.b", 1]}}}})


def borde():
    """
    El borde de una base: un muro de luz en cada lado, de 48 bloques (ver PiezaBase.borde). Java lo marca con puntos de color, que en Bedrock no llegan a verse.
    Cada uno dura un segundo y el servidor lo repite cada medio: mientras uno se apaga, el siguiente se enciende.
    """
    ancho, alto = 768, 128
    x, y = np.meshgrid(np.arange(ancho), np.abs(np.arange(alto) + 0.5 - alto / 2) / (alto / 2))
    velo = 150 * (1 - y) ** 1.6
    # Un poste cada dos bloques y una raya a la altura de los ojos.
    poste = np.where(x % 32 < 2, 235 * (1 - y) ** 0.8, 0)
    raya = np.where(np.abs(np.arange(alto) - alto // 2)[:, None] < 2, 255, 0)
    a = np.maximum(np.maximum(velo * 0.55, poste), raya)
    im = np.zeros((alto, ancho, 4), np.uint8)
    im[..., :3] = (0x5A, 0xB4, 0xFF)
    im[..., :3][np.broadcast_to(raya > 0, a.shape)] = (0xD2, 0xEC, 0xFF)
    im[..., 3] = a
    guardar(BEDROCK / "textures/particle/calvos_borde.png", Image.fromarray(im))
    for lado, cara in (("x", "emitter_transform_xy"), ("z", "emitter_transform_yz")):
        guardar(BEDROCK / f"particles/borde_{lado}.json", {"format_version": "1.10.0", "particle_effect": {
            "description": {"identifier": f"calvoscraft:borde_{lado}", "basic_render_parameters": {"material": "particles_blend", "texture": "textures/particle/calvos_borde"}},
            "components": {
                "minecraft:emitter_rate_instant": {"num_particles": 1},
                "minecraft:emitter_lifetime_once": {"active_time": 1},
                "minecraft:emitter_shape_point": {},
                "minecraft:particle_initial_speed": 0,
                "minecraft:particle_lifetime_expression": {"max_lifetime": 1},
                "minecraft:particle_appearance_billboard": {"size": [24, 4], "facing_camera_mode": cara, "uv": {"texture_width": ancho, "texture_height": alto, "uv": [0, 0], "uv_size": [ancho, alto]}},
                "minecraft:particle_appearance_tinting": {"color": [1, 1, 1, "math.pow(math.sin(180 * v.particle_age / v.particle_lifetime), 2)"]}}}})


def chorro():
    """
    Las gotas de la pistola de agua, que son las de cualquier salpicadura. La de serie tampoco funciona sin «variable.direction» (ver chispa()): llenaba de errores la pantalla y no se veía nada.
    """
    im = Image.new("RGBA", (8, 8))
    for y, fila in enumerate((".11....", "1221...", "1332...", "12331..", ".1221..", "..11...")):
        for x, q in enumerate(fila):
            if q != ".":
                im.putpixel((x + 1, y + 1), {"1": (70, 140, 224, 255), "2": (122, 190, 250, 255), "3": (226, 244, 255, 255)}[q])
    guardar(BEDROCK / "textures/particle/calvos_gota.png", im)
    guardar(BEDROCK / "particles/water_splash.json", {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": "minecraft:water_splash_particle", "basic_render_parameters": {"material": "particles_alpha", "texture": "textures/particle/calvos_gota"}},
        "components": {
            "minecraft:emitter_rate_instant": {"num_particles": 2},
            "minecraft:emitter_lifetime_once": {"active_time": 1},
            "minecraft:emitter_shape_sphere": {"radius": 0.06, "direction": "outwards"},
            "minecraft:particle_initial_speed": 0.5,
            "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.3, 0.55)"},
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -6, 0]},
            "minecraft:particle_appearance_billboard": {
                "size": ["0.03 + 0.03 * v.particle_random_1"] * 2, "facing_camera_mode": "rotate_xyz",
                "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}},
            "minecraft:particle_appearance_lighting": {}}}})


def particula(archivo, ident, colores, fotos, lado, dura, deprisa, direccion="outwards", cuantas=1, seguidas=False, **mas):
    """
    Una partícula del juego que aquí se dibuja de nuevo, con su mismo nombre. Geyser no manda las variables que piden las de serie («variable.direction», «variable.particle_count»):
    no se veían y dejaban errores en el registro del jugador. fotos: dibujos de 8 por 8 en fila; una al azar o, con «seguidas», una tras otra.
    """
    n = len(fotos)
    im = Image.new("RGBA", (8 * n, 8))
    for i, foto in enumerate(fotos):
        for y, fila in enumerate(foto.split()):
            for x, q in enumerate(fila):
                if q != ".":
                    im.putpixel((8 * i + x, y), colores[int(q)])
    guardar(BEDROCK / f"textures/particle/calvos_{archivo}.png", im)
    uv = {"texture_width": 8 * n, "texture_height": 8}
    uv |= {"flipbook": {"base_UV": [0, 0], "size_UV": [8, 8], "step_UV": [8, 0], "max_frame": n, "stretch_to_lifetime": True, "loop": False}} if seguidas else {"uv": [f"8 * math.floor({n} * v.particle_random_2)" if n > 1 else 0, 0], "uv_size": [8, 8]}
    guardar(BEDROCK / f"particles/{archivo}.json", {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": f"minecraft:{ident}", "basic_render_parameters": {"material": "particles_alpha", "texture": f"textures/particle/calvos_{archivo}"}},
        "components": {
            "minecraft:emitter_rate_instant": {"num_particles": cuantas},
            "minecraft:emitter_lifetime_once": {"active_time": 1},
            "minecraft:emitter_shape_sphere": {"radius": 0.05, "direction": direccion},
            "minecraft:particle_initial_speed": deprisa,
            "minecraft:particle_lifetime_expression": {"max_lifetime": dura},
            "minecraft:particle_appearance_billboard": {"size": [lado] * 2, "facing_camera_mode": "rotate_xyz", "uv": uv},
            **{f"minecraft:{k}": v for k, v in mas.items()}}}})


def particulas():
    """La burbuja que revienta (pompas, copas y brindis), la estrella de un golpe, la chispa eléctrica y las letras mágicas."""
    encoge = "math.sin(90 + 90 * v.particle_age / v.particle_lifetime)"
    particula("burbuja", "bubble_column_bubble", [None, (150, 214, 255, 255), (200, 236, 255, 255), (255, 255, 255, 255)], (
        "........ ..1111.. .1332.1. .132..1. .12...1. .1....1. ..1111.. ........", ".111111. 133....1 132....1 12.....1 1......1 1......1 1......1 .111111.",
        ".1.11.1. 1......1 ..3..2.. 1......1 1......1 ..2..3.. 1......1 .1.11.1.", "1......1 ........ ........ ........ ........ ........ ........ 1......1"),
        "0.06 + 0.05 * v.particle_random_1", "math.random(0.3, 0.5)", 0.15, seguidas=True, particle_appearance_lighting={})
    particula("golpe", "critical_hit_emitter", [None, (196, 150, 92, 255), (246, 222, 170, 255), (255, 252, 240, 255)], (
        "...1.... ...2.... .1.3.1.. 1233321. .1.3.1.. ...2.... ...1.... ........", "........ .1...1.. ..2.2... ...3.... ..2.2... .1...1.. ........ ........"),
        f"(0.07 + 0.05 * v.particle_random_1) * {encoge}", "math.random(0.35, 0.7)", "math.random(1.5, 3.5)", cuantas="v.particle_count ?? 1",
        particle_motion_dynamic={"linear_acceleration": [0, -4, 0], "linear_drag_coefficient": 3})
    particula("electrica", "electric_spark_particle", [None, (74, 170, 255, 255), (168, 226, 255, 255), (255, 255, 255, 255)], (
        "...1.... ...2.... ...3.... .123321. ...3.... ...2.... ...1.... ........", ".....1.. ....2... ...3.... ..233... ....3... ...2.... ..1..... ........"),
        f"(0.05 + 0.05 * v.particle_random_1) * {encoge}", "math.random(0.2, 0.5)", "math.random(0.6, 2)", particle_motion_dynamic={"linear_drag_coefficient": 2.5})
    particula("letra", "enchanting_table_particle", [None, (226, 206, 255, 255)], (
        "..11.... ...1.... .1.1.1.. ...1.... ...11... ........ ...1.... ........", ".1...1.. .1...1.. .11111.. .....1.. ...1.1.. .....1.. ........ ........",
        ".1111... .1...... .1.11... .1..1... ....1... .1111... ........ ........", "...1.... ..1.1... .1...1.. ........ .11111.. ...1.... ...1.... ........",
        ".1.1.1.. .1.1.1.. .1...1.. .1...1.. .11111.. ........ ..1.1... ........", ".11111.. .....1.. ..11.1.. ..1..1.. ..1111.. ........ ...1.... ........"),
        f"(0.06 + 0.03 * v.particle_random_1) * {encoge}", "math.random(0.8, 1.5)", 0.25, [0, -1, 0])


def cordel():
    """
    El de la cometa, del cielo a la mano (Maqueta.Hilo). Mide un bloque y se estira: más fino cuanto más cerca de la mano, para que en la pantalla de quien lo sujeta no engorde.
    """
    tramos = 10
    cubos_ = []
    for i in range(tramos):
        g = max(0.07, 0.022 * (tramos - i - 0.5))
        cubos_.append({"origin": [r(-g / 2), r(-g / 2), r(-16 * (i + 1) / tramos)], "size": [r(g), r(g), r(16 / tramos)], "uv": {c: {"uv": [4, 4], "uv_size": [4, 4]} for c in ("north", "south", "east", "west", "up", "down")}})
    im = Image.new("RGBA", (16, 16), (240, 230, 204, 255))
    guardar(BEDROCK / "textures/entity/cordel/todo.png", im)
    luce(BEDROCK / "textures/entity/cordel/todo.png")
    guardar(BEDROCK / "models/entity/cordel.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("cordel.todo", 16, 16, [{"name": "todo", "pivot": [0, 0, 0], "cubes": cubos_}], (30, 30, 0))]})
    sigue = "math.min(1, q.delta_time * 20)"
    entidad("cordel", ["todo"], ["todo"], {"todo": {"geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], "textures": ["Texture.todo"], **brillo(1, 0.8)}},
            animaciones={"tendido": {"loop": True, "bones": {"todo": {"rotation": ["v.cabeceo", "v.giro", 0], "scale": [1, 1, "v.largo"]}}}},
            scripts={"initialize": ["v.giro = 0;", "v.cabeceo = 0;", "v.largo = 0;"],
                     "pre_animation": [f"v.giro = v.largo == 0 ? {P('giro')} : math.lerprotate(v.giro, {P('giro')}, {sigue});", f"v.cabeceo = v.largo == 0 ? {P('cabeceo')} : math.lerp(v.cabeceo, {P('cabeceo')}, {sigue});", f"v.largo = math.lerp(v.largo, {P('largo')}, {sigue});"],
                     "animate": ["tendido"]})


#: De qué zona es cada uno de los ocho cubos de un trozo, según su altura: la letra es el puesto de su color en Ropa.principales.
ZONAS_CUBOS = ("aabaabab", "ccdccdcd", *["egfeheeg"] * 4, *["iijiijij"] * 3, "kklkklkl")


def cubos_viaje():
    """
    Los cubos de los teletransportes: los mismos trozos que ven los de Java sin el modpack (generar_cubos_viaje.py), movidos por el paquete. El servidor dice la fase y los doce colores.
    Los tiempos y las medidas son los de CubosSencillos.java, y los colores, los de Ropa.java. Bedrock no tiñe las entidades: hay un dibujo por color, con las caras ya sombreadas.
    """
    from generar_cubos_viaje import MODELOS

    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/CubosSencillos.java").read_text()
    n = lambda q: float(re.search(rf"\b{q} = (-?[\d.]+)F?[,;]", java)[1])
    frente, vuela, cae, cabeza, baja, eleva, gira, enrosca, ronda, asoma, segundo, se_va, vuelve = (n(q) for q in ("FRENTE", "VUELA", "CAE", "CABEZA", "BAJA", "ELEVA", "GIRA", "ENROSCA", "RONDA", "ASOMA", "SEGUNDO", "SE_VA", "VUELVE"))
    paleta = re.search(r"PALETA =(.*?);", (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Ropa.java").read_text(), re.S)[1].replace('"', "").replace("+", "").split()
    for viejo in (BEDROCK / "textures/entity/cubos").glob("*.png"):
        viejo.unlink()
    # Arriba, frente, lado y abajo, cada uno con sus cuatro cuadros.
    luces, tela = np.array((1, 0.86, 0.74, 0.6)), np.array(((1, 0.93), (0.91, 0.97)))
    for i, c in enumerate(paleta):
        rgb = np.array([int(c[j:j + 2], 16) for j in (0, 2, 4)])
        guardar(BEDROCK / f"textures/entity/cubos/{i}.png", Image.fromarray((np.kron(luces[None], tela)[..., None] * rgb).round().astype(np.uint8)).convert("RGBA"))
    caras = {"up": 0, "north": 2, "south": 2, "east": 4, "west": 4, "down": 6}

    def cubo(x, y, z, lado, giros):
        x, y, z, lado = -x * 16, y * 16, z * 16, lado * 16
        return {"origin": [r(x - lado / 2), r(y - lado / 2), r(z - lado / 2)], "size": [r(lado)] * 3, "pivot": [r(x), r(y), r(z)], "rotation": [r(-giros[0]), r(-giros[1]), r(giros[2])],
                "uv": {q: {"uv": [u, 0], "uv_size": [2, 2]} for q, u in caras.items()}}

    huesos, mueve, cuentas = {}, {}, []
    suave = lambda de, a, x: f"math.hermite_blend(math.clamp(({x} - {de:g}) / {a - de:g}, 0, 1))"
    alturas = len(ZONAS_CUBOS)
    for i, zonas in enumerate(ZONAS_CUBOS):
        for letra, q in zip(zonas, MODELOS[f"tramo_{i % 2}"]):
            huesos.setdefault(f"t{i}_{letra}", []).append(cubo(*q))
        sale, llega = round(i * frente / (alturas - 1)), round((alturas - 1 - i) * frente / (alturas - 1))
        # De 0, en el cuerpo, a 1, arriba del todo.
        cuentas += [f"v.u = v.fase == 1 ? math.clamp((v.t - {sale}) / {vuela:g}, 0, 1) : (v.fase == 2 ? 1 - math.clamp((v.t - {llega}) / {cae:g}, 0, 1) : 0);",
                    f"v.y{i} = {16 * (cabeza - baja * i):g} + {16 * eleva:g} * math.pow(v.u, 1.6);",
                    f"v.g{i} = v.fase == 1 ? {gira:g} * v.u - {enrosca * sale:g} : -{gira:g} * v.u - {enrosca * llega:g};",
                    f"v.s{i} = v.u > 0 ? {suave(-0.15, 0.3, 'v.u')} * (1 - {suave(0.5, 1, 'v.u')}) : 0;"]
        for letra in sorted(set(zonas)):
            mueve[f"t{i}_{letra}"] = {"position": [0, f"v.y{i}", 0], "rotation": [0, f"v.g{i}", 0], "scale": f"v.s{i}"}
    # Los sueltos de la espera, en dos grupos: asoman poco a poco y, al final, se elevan con los demás o vuelven con quien se queda.
    cuentas.append(f"v.ronda = v.ronda + q.delta_time * {20 * ronda:g};")
    cuentas.append(f"v.alza = v.fase == 1 ? v.alza + q.delta_time * {20 * 16 * 1.5 / se_va:g} : v.alza;")
    for g, letras in enumerate(("acegikcb", "eiakhgdj")):
        for letra, q in zip(letras, MODELOS["sueltos"]):
            huesos.setdefault(f"s{g}_{letra}", []).append(cubo(*q))
        cuentas.append(f"v.f{g} = math.clamp(v.f{g} + q.delta_time * (v.fase == 0 ? (v.t > {2 + g * segundo:g} ? {20 / asoma:g} : 0) : (v.fase == 3 ? {-20 / vuelve:g} : {-20 / se_va:g})), 0, 1);")
        for letra in sorted(set(letras)):
            mueve[f"s{g}_{letra}"] = {"position": [0, f"v.alza + 5 * (1 - v.f{g})", 0], "rotation": [0, f"v.ronda + {g * 23}", 0], "scale": f"math.hermite_blend(v.f{g})"}
    guardar(BEDROCK / "models/entity/cubos.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("cubos.todo", 8, 2, [{"name": h, "pivot": [0, 0, 0], "cubes": q} for h, q in huesos.items()], (3, 5, 1.6))]})
    # Con una letra delante: un nombre que empieza por una cifra no lo admite el juego, y no dibuja ningún cubo.
    lista = {"Array.colores": [f"Texture.t{i}" for i in range(len(paleta))]}
    letras = "abcdefghijkl"
    entidad("cubos", ["todo"], {f"t{i}": f"textures/entity/cubos/{i}" for i in range(len(paleta))}, {
        q: {"arrays": {"textures": lista}, "geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], "textures": [f"Array.colores[{P(f'c{i}')}]"], "part_visibility": solo(f"*_{q}"), **brillo(1, 1)} for i, q in enumerate(letras)},
        animaciones={"vuela": {"loop": True, "bones": mueve}},
        scripts={"initialize": ["v.fase = -1;", "v.t = 0;", "v.ronda = 0;", "v.alza = 0;", "v.f0 = 0;", "v.f1 = 0;"],
                 "pre_animation": [f"v.t = v.fase == {P('fase')} ? v.t + q.delta_time * 20 : 0;", f"v.fase = {P('fase')};", *cuentas], "animate": ["vuela"]})


def haces():
    """
    Las luces que barren la pista del Party Club Sahur (en Java, Comercios.Haz). Van todas en una sola figura, en medio de la pista, y las mueve cada aparato: el servidor no manda nada.
    Con yaw cero, la figura tiene su «z» al revés que el mundo. Cada haz cuelga de dos huesos: uno lo inclina a lo largo y el otro, a lo ancho.
    """
    luces = [f for f in json.loads((DATOS / "ciudad.json").read_text())["figuras"] if f["modo"] == "haz"]
    donde = [r((min(f[q] for f in luces) + max(f[q] for f in luces)) / 2) for q in "xyz"]
    colores = sorted({f["m"] for f in luces})
    dibujos = [Image.open(RAIZ / f"mod/src/main/resources/assets/calvoscraft/textures/item/{m}.png").convert("RGBA") for m in colores]
    an, al = dibujos[0].size
    hoja = Image.new("RGBA", (an * len(colores), al))
    for i, im in enumerate(dibujos):
        hoja.paste(im, (i * an, 0))
    huesos, mueve = [{"name": "todo", "pivot": [0, 0, 0]}], {}
    entre = lambda a, b: f"{a:.3f} + {b - a:.3f} * v.va"
    for i, f in enumerate(luces):
        assert len(f["suelos"]) == 2, f
        lente = [r(16 * (f["lente"][0] - donde[0])), r(16 * (f["lente"][1] - donde[1])), r(-16 * (f["lente"][2] - donde[2]))]
        van = [[s - l for s, l in zip(suelo, f["lente"])] for suelo in f["suelos"]]
        largos = [math.hypot(*v) for v in van]
        largo, ancho = [math.degrees(math.atan2(-z, -y)) for _, y, z in van], [-math.degrees(math.asin(x / l)) for (x, _, _), l in zip(van, largos)]
        # Mide un bloque de largo y se estira hasta el suelo.
        medio, cara = 16 * 0.5 * f["e"] / 2, {"uv": [an * colores.index(f["m"]), 0], "uv_size": [an, al]}
        huesos += [{"name": f"x{i}", "parent": "todo", "pivot": lente}, {"name": f"z{i}", "parent": f"x{i}", "pivot": lente, "cubes": [
            {"origin": [r(lente[0] - medio), r(lente[1] - 16), lente[2]], "size": [r(2 * medio), 16, 0], "uv": {"north": cara, "south": cara}},
            {"origin": [lente[0], r(lente[1] - 16), r(lente[2] - medio)], "size": [0, 16, r(2 * medio)], "uv": {"east": cara, "west": cara}}]}]
        mueve[f"x{i}"] = {"rotation": [entre(*largo), 0, 0]}
        mueve[f"z{i}"] = {"rotation": [0, 0, entre(*ancho)], "scale": entre(*largos)}
    guardar(BEDROCK / "textures/entity/haces/luz.png", hoja)
    guardar(BEDROCK / "models/entity/haces.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("haces.todo", *hoja.size, huesos, (18, 11, 4.5))]})
    entidad("haces", ["todo"], ["luz"], {"todo": {"geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], "textures": ["Texture.luz"], "ignore_lighting": True}},
            materiales={"default": "entity_alphablend"}, animaciones={"barre": {"loop": True, "bones": mueve}},
            scripts={"initialize": ["v.va = 0;"], "pre_animation": ["v.va = 0.5 - 0.5 * math.cos(q.life_time * 90);"], "animate": ["barre"]})
    return {"haces": donde}


def carteles():
    """Las tablas de los postes de cartel de PolyDecorations (CartelBedrock.java): una por entidad, con la madera que le toca. El poste es su valla de siempre."""
    suyo = RAIZ / "herramientas/carteles"
    dato, hoja = json.loads((suyo / "tabla.json").read_text()), Image.open(suyo / "tablas.png").convert("RGBA")
    dibujos = dato["maderas"]
    for i, m in enumerate(dibujos):
        guardar(BEDROCK / f"textures/entity/cartel/{m}.png", hoja.crop((0, 16 * i, 32, 16 * i + 16)))
    lista = []
    for e in dato["elements"]:
        a, b = ([v - 8 for v in e[q]] for q in ("from", "to"))
        caras = {}
        for cara, c in e["faces"].items():
            u0, v0, u1, v1 = c["uv"]
            if cara in ("up", "down"):
                u0, v0, u1, v1 = u1, v1, u0, v0
            caras[cara] = {"uv": [r(2 * u0), r(v0)], "uv_size": [r(2 * (u1 - u0)), r(v1 - v0)]}
        lista.append({"origin": [r(-b[0]), r(a[1]), r(a[2])], "size": [r(q - p) for p, q in zip(a, b)], "uv": caras})
    guardar(BEDROCK / "models/entity/cartel.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("cartel.tabla", 32, 16, [{"name": "todo", "pivot": [0, 0, 0], "cubes": lista}], (2, 1, 0))]})
    entidad("cartel", ["tabla"], dibujos, {"todo": {"arrays": {"textures": {"Array.maderas": [f"Texture.{m}" for m in dibujos]}}, "geometry": "Geometry.tabla", "materials": [{"*": "Material.default"}],
            "textures": [f"Array.maderas[{P('cual')}]"]}}, animaciones={"postura": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}}}}, scripts={"animate": ["postura"]})
    return {"carteles": dibujos}


FIGURAS = ("persona", "zona_ivy", "rotulo", "pieza", "avioneta", "obra", "cielo", "ruleta", "tragaperras", "rueda", "bote", "mano", "plato", "fichas", "pizarra", "marcador", "cordel", "cubos", "haces", "cartel")

if __name__ == "__main__":
    import bedrock_avance
    import bedrock_maquinas

    FIGURAS += bedrock_maquinas.FIGURAS + bedrock_avance.FIGURAS
    retratos()
    gorros()
    chispa()
    borde()
    chorro()
    particulas()
    for n in FIGURAS:
        shutil.rmtree(BEDROCK / f"textures/entity/{n}", ignore_errors=True)
    datos = {**personas(), **rotulos(), **piezas(), **obras(), **expuestos(), **postes(), **ruleta(), **haces(), **carteles()}
    zona()
    avioneta()
    suerte()
    lluvia()
    mesas()
    cordel()
    cubos_viaje()
    bedrock_maquinas.todas()
    bedrock_avance.avance()
    tocar_bedrock.guardar()
    guardar(DATOS / "bedrock.json", datos)
    iconos_bedrock.principal()
    for n in FIGURAS:
        print(n, sum(f.stat().st_size for f in (BEDROCK / f"textures/entity/{n}").iterdir()) // 1024, "KB de dibujos,", (BEDROCK / f"models/entity/{n}.geo.json").stat().st_size // 1024, "KB de formas")
