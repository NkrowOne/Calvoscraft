#!/usr/bin/env python3
"""Dibuja los carteles de la ciudad, para Java y para Bedrock: indicadores de los cruces, pilar con el número de cada parcela, planos y placas.

  python3 generar_senales.py

Qué dice cada uno y dónde va está en senales.json, que escribe ciudad/senalizar.py. Los coloca Senales.java.
Las medidas van en 1/16 de bloque: x al este, y hacia arriba desde el suelo y z al sur, con el cartel mirando al sur.
Cada cara lleva su propia imagen, a más detalle que un bloque para que las letras salgan limpias.
"""
import json
import math
import shutil
from pathlib import Path

from PIL import Image, ImageDraw

from modelador import azar
from plano_ciudad import BARRIOS, CLARO, FINO, icono, letra, plano

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
BEDROCK = RAIZ / "servidor/bedrock"
NEGRO, PIEDRA, CREMA, ORO, NOGAL, TINTA = (34, 36, 42), (112, 114, 120), (247, 241, 226), (243, 182, 45), (70, 46, 32), (48, 40, 34)
GIRO = 46
LEGIBLE = 11  # luz propia de lo que se lee, para que de noche también se vea


# --- Caras ------------------------------------------------------------------------------------------------------


def liso(color, grano=0.05, borde=1.22, detalle=2):
    """Material de color liso, con un poco de grano y el canto más claro."""
    def f(w, h, semilla):
        a, b = max(1, round(w * detalle)), max(1, round(h * detalle))
        im = Image.new("RGB", (a, b))
        for i in range(a):
            for j in range(b):
                k = 1 + (azar(semilla, i, j) - 0.5) * 2 * grano
                if min(a, b) > 3 and (j == 0 or i == 0):
                    k *= borde
                elif min(a, b) > 3 and (j == b - 1 or i == a - 1):
                    k *= 0.82
                im.putpixel((i, j), tuple(min(255, round(v * k)) for v in color))
        return im
    return f


def pintada(dibujar, detalle=8):
    """Cara con letras o dibujos: dibujar(d, w, h, u) recibe un lienzo ampliado, que luego se reduce. u: puntos por 1/16 de bloque."""
    def f(w, h, _):
        a, b = round(w * detalle), round(h * detalle)
        im = Image.new("RGB", (a * FINO, b * FINO))
        dibujar(im, ImageDraw.Draw(im), a * FINO, b * FINO, detalle * FINO)
        return im.resize((a, b), Image.LANCZOS)
    return f


def imagen(im):
    return lambda w, h, _: im


def guardar(ruta, dato):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(dato, Image.Image):
        dato.quantize(256, dither=Image.Dither.NONE).save(ruta, optimize=True)
    else:
        ruta.write_text(json.dumps(dato, separators=(",", ":"), ensure_ascii=False) + "\n")


# --- Modelos ----------------------------------------------------------------------------------------------------


class Senal:
    def __init__(self, nombre):
        self.nombre, self.cajas = nombre, []
        self.semilla = nombre.split("_")[0]  # los de una misma clase tienen el mismo grano

    def caja(self, x0, y0, z0, x1, y1, z1, material, luz=0, giro=None, sin=(), **caras):
        """caras: material distinto para alguna de ellas (south es la que mira a quien lee). giro: grados alrededor del eje del cartel."""
        todas = {c: caras.get(c, material) for c in ("north", "south", "east", "west", "up", "down") if c not in sin}
        self.cajas.append(dict(a=(x0, y0, z0), b=(x1, y1, z1), caras=todas, luz=luz, giro=giro))
        return self

    def imagenes(self, justa=False):
        """Dibuja las caras y las reparte en una sola imagen; las iguales comparten sitio.
        justa: del tamaño que ocupan, y no una potencia de dos. A Bedrock le vale, y son cientos de carteles en la memoria del móvil."""
        hechas, vistas = {}, {}
        for n, c in enumerate(self.cajas):
            dx, dy, dz = (q - p for p, q in zip(c["a"], c["b"]))
            for cara, material in c["caras"].items():
                w, h = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy)}.get(cara, (dx, dz))
                clave = (id(material), round(w, 3), round(h, 3))
                if clave not in vistas:
                    vistas[clave] = material(w, h, (self.semilla, len(vistas)))
                hechas[n, cara] = clave
        orden = sorted(vistas, key=lambda k: (-vistas[k].height, -vistas[k].width))
        ancho, mejor = max(16, *(v.width for v in vistas.values())) if justa else 16, None
        while True:
            sitios, x, y, fila = {}, 0, 0, 0
            for k in orden:
                w, h = vistas[k].size
                if x + w > ancho:
                    x, y, fila = 0, y + fila, 0
                sitios[k] = (x, y, w, h)
                x, fila = x + w, max(fila, h)
            if justa:
                usa = max(v[0] + v[2] for v in sitios.values())
                if mejor is None or usa * (y + fila) < mejor[0] * mejor[1]:
                    mejor = usa, y + fila, sitios
                if y == 0 or ancho >= 2048:
                    ancho, alto, sitios = mejor
                    break
                ancho += 8
                continue
            alto = 16
            while alto < y + fila:
                alto *= 2
            if max(v[0] + v[2] for v in sitios.values()) <= ancho and alto <= ancho * 2:
                break
            ancho *= 2
        im = Image.new("RGB", (ancho, alto))
        for k, (x, y, w, h) in sitios.items():
            im.paste(vistas[k], (x, y))
        return im, {c: sitios[k] for c, k in hechas.items()}

    def java(self, escala, centro, girado=0, tumbado=0, dibujo=None):
        """centro: el punto del modelo que cae donde está la entidad.
        girado y tumbado: grados que el modelo lleva de más y que la entidad deshace. El juego da a cada cara la luz del eje más cercano a su lado,
        así que con 46 las que dan al este y al oeste dejan de verse apagadas, y la de delante de un cartel tumbado recibe la luz de una cara de arriba."""
        im, sitios = self.imagenes()
        r = lambda v: round(v, 4) + 0.0
        mover = lambda p: [r(8 + (v - o) / escala) for v, o in zip(p, centro)]
        elementos = []
        for n, c in enumerate(self.cajas):
            caras = {}
            for cara in c["caras"]:
                x, y, w, h = sitios[n, cara]
                caras[cara] = {"uv": [r(16 * x / im.width), r(16 * y / im.height), r(16 * (x + w) / im.width), r(16 * (y + h) / im.height)], "texture": "#t"}
            e = {"from": mover(c["a"]), "to": mover(c["b"]), "faces": caras}
            if not all(-16 <= v <= 32 for v in e["from"] + e["to"]):
                raise SystemExit(f"{self.nombre}: una caja se sale del tamaño que admite el juego: {c['a']} {c['b']}")
            gx, gy, gz = c["giro"] or (0, 0, 0)
            if gx or gz or gy + girado or tumbado:
                e["rotation"] = {"origin": mover(centro if tumbado or not c["giro"] else (0, 0, 0)), "x": r(gx - tumbado), "y": r(gy + girado), "z": r(gz)}
            if c["luz"]:
                e["light_emission"] = c["luz"]
            elementos.append(e)
        ruta, imagen_ = f"senal/{self.nombre}", f"senal/{dibujo or self.nombre}"
        guardar(RES / f"models/item/{ruta}.json", {"textures": {"t": f"calvoscraft:item/{imagen_}", "particle": f"calvoscraft:item/{imagen_}"}, "elements": elementos})
        guardar(RES / f"items/{ruta}.json", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}})
        guardar(RES / f"textures/item/{imagen_}.png", im)


# --- Piezas comunes ---------------------------------------------------------------------------------------------


def corona(s, y, m=1.0, color=ORO):
    """La corona de la casa, en volumen."""
    oro = liso(color, 0.04, 1.3)
    s.caja(-2.2 * m, y, -2.2 * m, 2.2 * m, y + 1.3 * m, 2.2 * m, oro)
    for x, z in ((-1.7, -1.7), (1.7, -1.7), (-1.7, 1.7), (1.7, 1.7)):
        s.caja((x - 0.55) * m, y + 1.3 * m, (z - 0.55) * m, (x + 0.55) * m, y + 3 * m, (z + 0.55) * m, oro)
    for x, z in ((0, -1.8), (0, 1.8), (-1.8, 0), (1.8, 0)):
        s.caja((x - 0.45) * m, y + 1.3 * m, (z - 0.45) * m, (x + 0.45) * m, y + 2.3 * m, (z + 0.45) * m, oro)
    s.caja(-1.3 * m, y + 1.3 * m, -1.3 * m, 1.3 * m, y + 2 * m, 1.3 * m, liso((176, 44, 58)))


def ajustar(texto, tamano, ancho):
    f = letra(tamano)
    while f.getlength(texto) > ancho:
        tamano *= 0.97
        f = letra(tamano)
    return f


def medidas(partes, alto):
    """Lo que ocupa cada parte: ("57", barrio) es un número en su casilla, como en el plano; ("@noria", barrio), un icono, y ("Plaza", None), una palabra."""
    f = letra(alto * 0.84)
    return [alto if t[0] == "@" else max(alto, f.getlength(t) + alto * 0.5) if b else letra(alto * 0.95).getlength(t) + alto * 0.1 for t, b in partes]


def ancho(partes, alto):
    return sum(medidas(partes, alto)) + alto * 0.22 * (len(partes) - 1)


def fila(d, x0, x1, y, alto, partes, tinta, lado="izquierda"):
    """Una línea de cartel, tan alta como quepa. La fuente no tiene raya: en los tramos de números va un guion."""
    while ancho(partes, alto) > x1 - x0:
        alto *= 0.98
    f, hueco = letra(alto * 0.84), alto * 0.22
    x = {"izquierda": x0, "derecha": x1 - ancho(partes, alto), "centro": (x0 + x1 - ancho(partes, alto)) / 2}[lado]
    for (t, b), w in zip(partes, medidas(partes, alto)):
        if b:
            d.rounded_rectangle([x, y - alto / 2, x + w, y + alto / 2], alto * 0.22, fill=BARRIOS[b])
        if t[0] == "@":
            icono(d, t[1:], x + w / 2, y, alto * 0.36, (255, 255, 255), BARRIOS[b])
        elif b:
            d.text((x + w / 2, y), t, fill=(255, 255, 255), font=f, anchor="mm")
        else:
            d.text((x + alto * 0.05, y), t, fill=tinta, font=letra(alto * 0.95), anchor="lm")
        x += w + hueco


# --- Los carteles ------------------------------------------------------------------------------------------


def hito(nombre, numero, barrio):
    """Pilar bajo con el número en las cuatro caras, sobre el color de su barrio."""
    s, color, m = Senal(nombre), BARRIOS[barrio], 5

    def cara(im, d, w, h, u):
        d.rectangle([0, 0, w, h], fill=color)
        d.text((w / 2, h / 2), numero, fill=(255, 255, 255), font=ajustar(numero, 8.8 * u, w - 1.4 * u), anchor="mm")

    def pie(im, d, w, h, u):
        d.rectangle([0, 0, w, h], fill=NEGRO)
        icono(d, "corona", w / 2, h / 2, 2 * u, ORO, NEGRO)
    c, b, negro = pintada(cara), pintada(pie), liso(NEGRO, 0.05, 1.4)
    s.caja(-m - 1, 0, -m - 1, m + 1, 1.4, m + 1, liso(PIEDRA))
    s.caja(-m, 1.4, -m, m, 9.4, m, negro, north=b, south=b, east=b, west=b, sin=("down",))
    s.caja(-m, 9.4, -m, m, 19.4, m, negro, luz=LEGIBLE, north=c, south=c, east=c, west=c, sin=("up", "down"))
    s.caja(-m - 0.3, 19.4, -m - 0.3, m + 0.3, 20.2, m + 0.3, liso(ORO, 0.04, 1.3))
    s.caja(-m, 20.2, -m, m, 21.4, m, negro, sin=("down",))
    return s


def flechas(nombre, hojas):
    """hojas: (rumbo, barrio, partes), de arriba abajo. Rumbo en grados: 0 al sur, 90 al este, 180 al norte. Cada hoja mide lo que necesita su texto."""
    s = Senal(nombre)
    H, G, PASO, LETRA_ = 7, 0.75, 7.7, 4.9
    negro, oro = liso(NEGRO, 0.05, 1.5), liso(ORO, 0.04, 1.3)
    alto = 31.5 + PASO * len(hojas)
    s.caja(-3, 0, -3, 3, 1.4, 3, liso(PIEDRA))
    s.caja(-2, 1.4, -2, 2, 3.6, 2, negro)
    s.caja(-1.1, 3.6, -1.1, 1.1, alto, 1.1, negro)
    s.caja(-1.8, alto, -1.8, 1.8, alto + 0.8, 1.8, oro)
    corona(s, alto + 0.8, 0.95)
    for i, (rumbo, barrio, partes) in enumerate(hojas):
        color, canto = BARRIOS[barrio], liso(BARRIOS[barrio], 0.03, 1.1)
        L = max(14, min(22, ancho(partes, LETRA_ * 100) / 100 + 2.6))
        y0 = alto - PASO * (i + 1) + 0.4

        def cara(im, d, w, h, u, partes=partes, color=color):
            d.rectangle([0, 0, w, h], fill=CREMA)
            for y in (0, h - 0.6 * u):
                d.rectangle([0, y, w, y + 0.6 * u], fill=color)
            fila(d, 0.9 * u, w - 0.9 * u, h / 2, LETRA_ * u, partes, TINTA, "centro")
        # La misma por los dos lados: así ocupa la mitad en la memoria de la gráfica.
        c = pintada(cara)
        g = dict(giro=(0, rumbo - 90, 0))
        # Hacia x positiva antes de girar; la cara south se lee con la punta a la derecha y la north, a la izquierda.
        s.caja(1.1, y0, -G, 1.1 + L, y0 + H, G, canto, luz=LEGIBLE, south=c, north=c, **g)
        for k in range(6):
            # La punta, en escalones finos: el juego no admite un giro sobre otro.
            m = H / 2 * (1 - (k + 0.5) / 6)
            s.caja(1.1 + L + k * 0.55, y0 + H / 2 - m, -G, 1.1 + L + (k + 1) * 0.55, y0 + H / 2 + m, G, canto, luz=LEGIBLE, **g)
        s.caja(-1.5, y0 + 0.5, -1.5, 1.5, y0 + H - 0.5, 1.5, negro, **g)
    return s


_plano = []


def tablero(nombre, aqui):
    """aqui: dónde está el cartel, en bloques de la ciudad."""
    s = Senal(nombre)
    W, H, Y, PUNTOS = 54, 67.5, 9, 1152 / 54
    if not _plano:
        _plano.append(plano(1152, 1440, CLARO))
        _plano.append(imagen(_plano[0][0]))
    sitio, nogal = _plano[0][1], liso(NOGAL)
    s.caja(-W / 2, Y, -1, W / 2, Y + H, 1, nogal, luz=LEGIBLE, south=_plano[1])
    for x in (-W / 2 - 1.6, W / 2):
        s.caja(x, 0, -1.6, x + 1.6, Y + H + 1.6, 1.6, nogal)
    s.caja(-W / 2, Y + H, -1.6, W / 2, Y + H + 1.6, 1.6, nogal)
    s.caja(-W / 2, Y - 1.6, -1.6, W / 2, Y, 1.6, nogal)
    s.caja(-W / 2 - 4, 0, -4, W / 2 + 4, 1.4, 4, liso(PIEDRA))
    corona(s, Y + H + 1.6, 1.7)
    # Un alfiler rojo sobre el plano, con su rótulo.
    u, v = sitio(*aqui)
    x, y = -W / 2 + u / PUNTOS, Y + H - v / PUNTOS
    rojo = (222, 52, 60)

    def rotulo(im, d, w, h, k):
        d.rectangle([0, 0, w, h], fill=rojo)
        d.text((w / 2, h / 2), "Estás aquí", fill=(255, 255, 255), font=ajustar("Estás aquí", 2.1 * k, w - 0.8 * k), anchor="mm")
    s.caja(x - 4.6, y + 1.7, 1.5, x + 4.6, y + 4.3, 2.1, liso(rojo), luz=LEGIBLE, south=pintada(rotulo, 20))
    for k in range(4):
        s.caja(x - 0.9 + k * 0.24, y + 1.7 - (k + 1) * 0.42, 1.5, x + 0.9 - k * 0.24, y + 1.7 - k * 0.42, 2.1, liso(rojo, 0.02, 1), luz=LEGIBLE)
    return s


def placa(nombre, titulo, datos):
    """La placa de una escultura, como en un museo: un murete de mármol con el tablero oscuro. datos: (qué, cómo) de cada columna de abajo."""
    s = Senal(nombre)
    W, H, Y = 46, 18.6, 5
    marmol, oro = liso((236, 232, 224), 0.04, 1.06), liso(ORO, 0.04, 1.3)

    def cara(im, d, w, h, u):
        d.rectangle([0, 0, w, h], fill=NEGRO)
        d.rectangle([0.9 * u, 0.9 * u, w - 0.9 * u, h - 0.9 * u], outline=ORO, width=round(0.24 * u))
        d.text((w / 2, 5.5 * u), titulo, fill=(255, 255, 255), font=ajustar(titulo, 5 * u, w - 6 * u), anchor="mm")
        d.rectangle([w / 2 - 6 * u, 9.35 * u, w / 2 + 6 * u, 9.65 * u], fill=ORO)
        chica = min((ajustar(como, 2.2 * u, w / len(datos) - 2.4 * u) for _, como in datos), key=lambda f: f.size)
        for i, (que, como) in enumerate(datos):
            x = w * (i + 0.5) / len(datos)
            d.text((x, 12 * u), que, fill=ORO, font=letra(1.9 * u), anchor="mm")
            d.text((x, 14.7 * u), como, fill=CREMA, font=chica, anchor="mm")
    s.caja(-W / 2 - 3, 0, -4.4, W / 2 + 3, 1.6, 4.4, marmol)
    s.caja(-W / 2 - 1.4, 1.6, -2.8, W / 2 + 1.4, Y + H + 1.4, 1.2, marmol)
    s.caja(-W / 2 - 2, Y + H + 1.4, -3.4, W / 2 + 2, Y + H + 2.4, 1.9, oro)
    s.caja(-W / 2, Y, 1.2, W / 2, Y + H, 2, liso(NEGRO), luz=LEGIBLE, south=pintada(cara, 12))
    return s


# --- Bedrock ----------------------------------------------------------------------------------------------------


def bedrock(senales):
    """Una sola entidad con todos los carteles: el servidor le dice a cada una qué cartel es, por su puesto en senales.json contando desde 1.
    senales: (nombre, cartel, giro). El giro va en cada cubo, porque la entidad siempre mira al mismo lado y Bedrock no aplica el giro de un hueso si la entidad no tiene ninguna animación."""
    r = lambda v: round(v, 3) + 0.0
    formas, dibujos, alias = [], [], {}
    for nombre, s, giro in senales:
        im, sitios = s.imagenes(justa=True)
        huesos = {}
        for n, c in enumerate(s.cajas):
            caras = {}
            for cara in c["caras"]:
                x, y, w, h = sitios[n, cara]
                # En sus geometrías la z va al revés que en el mundo, y con ella el giro en y. Los lados se nombran como si mirase al norte, y mira al sur.
                caras[{"north": "south", "south": "north", "east": "west", "west": "east"}.get(cara, cara)] = {"uv": [x, y], "uv_size": [w, h]}
            (x0, y0, z0), (x1, y1, z1) = c["a"], c["b"]
            cubo = {"origin": [r(x0), r(y0), r(-z1)], "size": [r(x1 - x0), r(y1 - y0), r(z1 - z0)], "uv": caras}
            vuelta = (c["giro"][1] if c["giro"] else 0) + giro
            if vuelta:
                cubo["pivot"], cubo["rotation"] = [0, 0, 0], [0, r(-vuelta), 0]
            huesos.setdefault("legible" if c["luz"] else "cuerpo", []).append(cubo)
        forma = {"description": {"identifier": f"geometry.calvoscraft.senal.{nombre}", "texture_width": im.width, "texture_height": im.height, "visible_bounds_width": 6, "visible_bounds_height": 6, "visible_bounds_offset": [0, 2.5, 0]},
                 "bones": [{"name": "todo", "pivot": [0, 0, 0]}] + [{"name": n, "parent": "todo", "pivot": [0, 0, 0], "cubes": q} for n, q in huesos.items()]}
        # Los pilares son todos iguales y solo cambia el dibujo; los planos, al revés.
        igual = json.dumps([forma["bones"], im.size])
        if igual not in alias:
            alias[igual] = nombre
            formas.append(forma)
        puntos = im.tobytes()
        if puntos not in alias:
            alias[puntos] = nombre
            guardar(BEDROCK / f"textures/entity/senal/{nombre}.png", im)
        dibujos.append((alias[igual], alias[puntos]))
    guardar(BEDROCK / "models/entity/senal.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    guardar(BEDROCK / "entity/senal.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {
        "identifier": "calvoscraft:senal", "materials": {"default": "entity"},
        "textures": {t: f"textures/entity/senal/{t}" for t in dict.fromkeys(t for _, t in dibujos)},
        "geometry": {f: f"geometry.calvoscraft.senal.{f}" for f in dict.fromkeys(f for f, _ in dibujos)},
        "render_controllers": ["controller.render.calvoscraft.senal_cuerpo", "controller.render.calvoscraft.senal_legible"]}}})
    cual = "math.max(0, q.property('calvoscraft:senal') - 1)"
    noche = "(q.time_of_day < 0.23 || q.time_of_day > 0.77 ? 0.78 : 1)"
    comun = {"arrays": {"geometries": {"Array.formas": [f"Geometry.{f}" for f, _ in dibujos]}, "textures": {"Array.dibujos": [f"Texture.{t}" for _, t in dibujos]}},
             "geometry": f"Array.formas[{cual}]", "materials": [{"*": "Material.default"}], "textures": [f"Array.dibujos[{cual}]"]}
    # Lo que se lee tiene luz propia, algo más baja de noche.
    guardar(BEDROCK / "render_controllers/senal.render_controllers.json", {"format_version": "1.10.0", "render_controllers": {
        "controller.render.calvoscraft.senal_cuerpo": {**comun, "part_visibility": [{"*": True}, {"legible": False}]},
        "controller.render.calvoscraft.senal_legible": {**comun, "part_visibility": [{"*": True}, {"cuerpo": False}], "ignore_lighting": True, "color": {"r": noche, "g": noche, "b": noche, "a": "1"}}}})
    print(f"Bedrock: {len(dibujos)} carteles, {len(formas)} formas y {len(set(t for _, t in dibujos))} dibujos")


if __name__ == "__main__":
    for d in ("models/item/senal", "items/senal", "textures/item/senal"):
        shutil.rmtree(RES / d, ignore_errors=True)
    shutil.rmtree(BEDROCK / "textures/entity/senal", ignore_errors=True)
    hechas = []
    for q in json.loads((RAIZ / "mod/src/main/resources/calvoscraft/senales.json").read_text())["senales"]:
        n = q["n"]
        if "hojas" in q:
            s = flechas(n, q["hojas"])
            s.java(2, (0, 32, 0), girado=GIRO)
        elif "numero" in q:
            s = hito(n, q["numero"], q["barrio"])
            s.java(1, (0, 12, 0), girado=GIRO)
        elif "titulo" in q:
            s = placa(n, q["titulo"], q["datos"])
            s.java(2, (0, 40, 0), tumbado=GIRO)
        else:
            s = tablero(n, (q["cx"], q["cz"]))
            s.java(2, (0, 40, 0), tumbado=GIRO, dibujo="plano")
        hechas.append((n, s, -q.get("giro", 0)))
    bedrock(hechas)
    peso = lambda c: sum(f.stat().st_size for f in c.rglob("*") if f.is_file()) // 1024
    print("Java:", peso(RES / "textures/item/senal") + peso(RES / "models/item/senal"), "KB | Bedrock:", peso(BEDROCK / "textures/entity/senal"), "KB")
