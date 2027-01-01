#!/usr/bin/env python3
"""Los iconos nítidos de las esculturas que se llevan en el inventario: armas, juguetes, instrumentos, gorros, mochilas y premios.

  python3 herramientas/generar_iconos_objeto.py            rehace los que hayan cambiado
  python3 herramientas/generar_iconos_objeto.py --todos    los rehace todos
  python3 herramientas/generar_iconos_objeto.py --mirar    solo dice cuáles faltan

En una casilla caben 64 puntos de lado, y una escultura tiene cientos de piezas: el juego la dibuja sin suavizar y cada pieza acaba en un punto suelto, con su sombra.
Aquí se dibuja grande, se alisan las sombras siguiendo su relieve, se reduce y se perfila. El juego enseña ese dibujo solo en las casillas: en la mano, en el suelo y en los estantes sigue la escultura.

Lo llaman solos los generadores de esos objetos. Cada imagen lleva dentro la huella de su modelo, y comprobar_coherencia.py avisa si el modelo cambia y el icono no.
"""
import hashlib
import json
import re
import sys
from functools import cache

import numpy as np
from PIL import Image, PngImagePlugin

from encuadrar import LADO as HUECO
from encuadrar import RES, caja, ejes

#: Lo que mide una casilla con la interfaz al tamaño 4, el habitual en una pantalla de 1920 x 1080: así cada punto del dibujo es uno de la pantalla.
LADO = 64
#: Cuántas veces más grande se dibuja antes de reducirlo.
FINO = 5
#: Súmale uno al cambiar la forma de dibujarlos, para que se rehagan todos.
ESTILO = 1
PERFIL = np.array((18, 22, 40), float)
LUZ = np.array((-.38, .62, .69))
NUESTRO = "calvoscraft:item/icono/"
#: Las esquinas de cada cara, en el orden de su dibujo: arriba a la izquierda, abajo a la izquierda, abajo a la derecha y arriba a la derecha.
CARAS = {"down": ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)), "up": ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)), "north": ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)),
         "south": ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)), "west": ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), "east": ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0))}


# --- Qué objetos lo necesitan ---------------------------------------------------------------------------------------

def en_casilla(d):
    """La parte de un objeto que se ve en una casilla."""
    if d.get("type") == "minecraft:select" and d.get("property") == "minecraft:display_context":
        for c in d["cases"]:
            if "gui" in (c["when"] if isinstance(c["when"], list) else [c["when"]]):
                return en_casilla(c["model"])
        return en_casilla(d["fallback"]) if "fallback" in d else {}
    return d


def hojas(d):
    if isinstance(d, list):
        for v in d:
            yield from hojas(v)
    elif isinstance(d, dict):
        if d.get("type") == "minecraft:model":
            yield d
        else:
            for v in d.values():
                yield from hojas(v)


def sin_icono(d):
    """El objeto como lo escribió su generador."""
    if d.get("property") == "minecraft:display_context" and d["cases"][0]["when"] == "gui" and all(h["model"].startswith(NUESTRO) for h in hojas(d["cases"][0]["model"])):
        return d["fallback"]
    return d


@cache
def modelo(nombre):
    """El modelo con lo que hereda, si es una escultura con postura de icono."""
    f = RES / f"models/{nombre.partition(':')[2]}.json"
    if not nombre.startswith("calvoscraft:item/") or not f.exists():
        return None
    m = json.loads(f.read_text())
    if m.get("parent", "").startswith("calvoscraft:"):
        de = modelo(m["parent"])
        if de:
            m = de | m | {"textures": de["textures"] | m.get("textures", {}), "display": de["display"] | m.get("display", {})}
    return m if m.get("elements") and "gui" in m.get("display", {}) else None


@cache
def cual(nombre):
    """El modelo del que sale el icono: las posturas de uso que en la casilla se ven igual comparten el del objeto en reposo."""
    padre = json.loads((RES / f"models/{nombre.partition(':')[2]}.json").read_text()).get("parent", "")
    if padre.startswith("calvoscraft:") and modelo(padre) and all(modelo(nombre)[q] == modelo(padre)[q] for q in ("elements", "textures")) and modelo(nombre)["display"]["gui"] == modelo(padre)["display"]["gui"]:
        return cual(padre)
    return nombre


def objetos():
    """Cada objeto que lo necesita, con su archivo, su definición y los modelos que enseña en una casilla."""
    for f in sorted((RES / "items").rglob("*.json")):
        # Nadie los lleva en el inventario.
        if f.parent.name in ("escaparate", "chico", "fiesta"):
            continue
        d = json.loads(f.read_text())
        # Los que se dibujan más grandes que una casilla no la comparten con nadie: se ven bien como están.
        if d.get("oversized_in_gui"):
            continue
        puesto = [h for h in hojas(en_casilla(sin_icono(d["model"])))]
        if puesto and all(modelo(h["model"]) for h in puesto):
            yield f, d, puesto


#: Los que enseñaban el revés: el jamón, el corte; la sartén, el huevo.
GIROS = {"arma/jamon": [-168, 20, -135], "arma/sarten": [-168, 20, -135]}


@cache
def vista(nombre):
    """La postura del icono: la del modelo, pero ocupando la casilla. Un arco sin tensar y sus tres pasos comparten la misma, para que no dé saltos."""
    m = modelo(nombre)
    suya = m["display"]["gui"]
    giro = {"rotation": GIROS.get(nombre.split(":item/")[1], suya.get("rotation", [0, 0, 0])), "scale": [1] * 3, "translation": [0, 0, 0]}
    cajas = [caja(m, giro)]
    base = re.sub(r"_\d$", "", nombre)
    for otro in [base, *(f"{base}_{n}" for n in range(1, 4))]:
        o = modelo(otro)
        if otro != nombre and o and o["display"]["gui"] == suya:
            cajas.append(caja(o, giro))
    menor, mayor = np.min([c[0] for c in cajas], 0), np.max([c[1] for c in cajas], 0)
    escala = HUECO / max(mayor - menor)
    return giro | {"scale": [float(escala)] * 3, "translation": [*(float(v) for v in (8 - (menor + mayor) / 2) * escala), 0]}


def ruta(nombre):
    return cual(nombre).split(":item/")[1]


def dibujo(ref):
    return RES / f"textures/{ref.split(':')[1]}.png"


def huella(nombre, tinte):
    m = modelo(nombre)
    h = hashlib.sha256(json.dumps([ESTILO, LADO, m["elements"], vista(nombre), tinte], sort_keys=True).encode())
    for _, t in sorted(m["textures"].items()):
        if t.startswith("calvoscraft:"):
            h.update(dibujo(t).read_bytes())
    return h.hexdigest()[:16]


def al_dia(nombre, tinte):
    f = RES / f"textures/item/icono/{ruta(nombre)}.png"
    if not f.exists():
        return False
    with Image.open(f) as im:
        return im.info.get("huella") == huella(nombre, tinte)


# --- Dibujarlos -----------------------------------------------------------------------------------------------------

@cache
def imagen(ref):
    im = Image.open(dibujo(ref)).convert("RGBA")
    # De las animadas, el primer fotograma.
    datos = dibujo(ref).with_suffix(".png.mcmeta")
    if datos.exists():
        alto = json.loads(datos.read_text())["animation"].get("height", im.width)
        im = im.crop((0, 0, im.width, alto))
    return np.asarray(im).astype(float)


def proyectar(nombre):
    """Lo que se ve desde la casilla, sin sombras. @return el color, si se tiñe y lo cerca que está cada punto"""
    m, w, k, postura = modelo(nombre), LADO * FINO, LADO * FINO / 16, vista(nombre)
    color, tinte, cerca = np.zeros((w, w, 3)), np.zeros((w, w), bool), np.full((w, w), -np.inf)
    gira, crece, mueve = ejes(*postura["rotation"]), np.array(postura["scale"]), np.array(postura["translation"])
    for e in m["elements"]:
        extremos, r, propio, centro = np.array((e["from"], e["to"]), float), e.get("rotation"), np.eye(3), np.zeros(3)
        if r:
            centro = np.array(r["origin"], float)
            g = {"x": 0, "y": 0, "z": 0} | ({r["axis"]: r["angle"]} if "axis" in r else {q: r[q] for q in "xyz" if q in r})
            propio = ejes(0, 0, g["z"]) @ ejes(0, g["y"], 0) @ ejes(g["x"], 0, 0)
        for lado, cara in e["faces"].items():
            ref = m["textures"][cara["texture"].lstrip("#")]
            p = np.array([[extremos[q][j] for j, q in enumerate(c)] for c in CARAS[lado]])
            p = (((p - centro) @ propio.T + centro - 8) * crece) @ gira.T + mueve + 8
            x, y, z = p[:, 0] * k, w - p[:, 1] * k, p[:, 2]
            a, b, c, d = x[3] - x[0], x[1] - x[0], y[3] - y[0], y[1] - y[0]
            area = a * d - b * c
            # De espaldas o de canto.
            if area <= 1e-6 or not ref.startswith("calvoscraft:"):
                continue
            x0, x1, y0, y1 = max(int(x.min()), 0), min(int(x.max()) + 2, w), max(int(y.min()), 0), min(int(y.max()) + 2, w)
            if x0 >= x1 or y0 >= y1:
                continue
            i, j = np.meshgrid(np.arange(x0, x1) + .5 - x[0], np.arange(y0, y1) + .5 - y[0])
            s, t = (d * i - b * j) / area, (a * j - c * i) / area
            hondo = z[0] + s * (z[3] - z[0]) + t * (z[1] - z[0])
            tela = imagen(ref)
            alto, ancho = tela.shape[:2]
            u0, v0, u1, v1 = cara.get("uv", (0, 0, 16, 16))
            esquinas = np.array(((u0, v0), (u0, v1), (u1, v1), (u1, v0)), float)
            esquinas = np.roll(esquinas, -(cara.get("rotation", 0) // 90), 0)
            uv = esquinas[0] + s[..., None] * (esquinas[3] - esquinas[0]) + t[..., None] * (esquinas[1] - esquinas[0])
            punto = tela[np.clip((uv[..., 1] / 16 * alto).astype(int), 0, alto - 1), np.clip((uv[..., 0] / 16 * ancho).astype(int), 0, ancho - 1)]
            ve = (s >= -1e-3) & (s <= 1.001) & (t >= -1e-3) & (t <= 1.001) & (punto[..., 3] > 25) & (hondo > cerca[y0:y1, x0:x1])
            cerca[y0:y1, x0:x1][ve], color[y0:y1, x0:x1][ve], tinte[y0:y1, x0:x1][ve] = hondo[ve], punto[ve][:, :3], "tintindex" in cara
    return color, tinte, cerca


def difuminar(a, radio):
    q = np.arange(-int(3 * radio), int(3 * radio) + 1)
    q = np.exp(-.5 * (q / radio) ** 2)
    q /= q.sum()
    for eje in (0, 1):
        a = np.apply_along_axis(np.convolve, eje, a, q, "same")
    return a


def relieve(cerca, radio=.45, fuerza=.62):
    """La luz de cada punto, según hacia dónde mira la superficie. Los escalones de las piezas se alisan antes, y por eso no salen cuadritos."""
    k, lleno = LADO * FINO / 16, np.isfinite(cerca)
    z = np.where(lleno, cerca, 0)
    medio = difuminar(z, radio * k) / np.maximum(difuminar(lleno.astype(float), radio * k), 1e-3)
    # Lo que está mucho más cerca o más lejos que lo de al lado es otra parte de la figura: no es una cuesta.
    medio = difuminar(np.where(lleno, np.clip(z, medio - 1.2, medio + 1.2), medio), radio * k)
    dy, dx = np.gradient(medio, 1 / k)
    return 1 + fuerza * ((-dx * LUZ[0] + dy * LUZ[1] + LUZ[2]) / np.sqrt(dx ** 2 + dy ** 2 + 1) - LUZ[2])


def pintar(nombre, tinte=None):
    """@param tinte el color de fábrica de lo que se tiñe  @return las imágenes, de abajo arriba: lo fijo y, si la hay, la parte que se tiñe"""
    color, tine, cerca = proyectar(nombre)
    luz, lleno = np.clip(relieve(cerca), .5, 1.3)[..., None], np.isfinite(cerca)
    color = np.where(luz > 1, color + (255 - color) * (luz - 1) * .8, color * luz)
    reducir = lambda a: a.reshape(LADO, FINO, LADO, FINO, -1).mean((1, 3))
    partes = []
    for parte in (lleno & ~tine, lleno & tine):
        partes.append([reducir(color * parte[..., None]), reducir(parte[..., None].astype(float))])
    (fijo, a), (suelto, b) = partes
    # El perfil oscuro, por detrás de todo.
    alfa = (a + b)[..., 0]
    borde = np.zeros_like(alfa)
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            borde = np.maximum(borde, np.roll(alfa, (dy, dx), (0, 1)) * (0 if dx == dy == 0 else .28 if dx and dy else .46))
    detras = (borde * (1 - alfa))[..., None]
    fijo, a = fijo + PERFIL * detras, a + detras
    # Un poco más de contraste entre puntos vecinos, para que los detalles se distingan.
    junto = fijo + suelto * (np.array(tinte or (255,) * 3) / 255)
    brillo, total = junto @ (.3, .59, .11), (a + b)[..., 0]
    suave = difuminar(brillo, .8) / np.maximum(difuminar(total, .8), 1e-3)
    gana = np.clip(1 + .75 * (brillo / np.maximum(total, 1e-3) - suave) / np.maximum(suave, 40), .6, 1.45)[..., None]
    # Donde se juntan lo fijo y lo teñido, lo de abajo ha de llegar hasta el final: si no, se vería el fondo entre los dos.
    salida = []
    for rgb, cubre, queda in ((fijo, a, a / np.maximum(1 - b, 1e-3)), (suelto, b, b)):
        salida.append(Image.fromarray(np.dstack((rgb / np.maximum(cubre, 1e-3) * gana, queda * 255)).clip(0, 255).round().astype(np.uint8), "RGBA"))
    return salida if tine.any() else salida[:1]


def entero(nombre, tinte=None):
    """El icono en una sola imagen, ya teñido: para Bedrock, que no tiñe los objetos."""
    nombre = cual(nombre)
    im, *tenida = pintar(nombre, tinte)
    for otra in tenida:
        a = np.asarray(otra).astype(float)
        a[..., :3] *= np.array(tinte or (255,) * 3) / 255
        im = Image.alpha_composite(im, Image.fromarray(a.round().astype(np.uint8), "RGBA"))
    return im


# --- Guardarlos -----------------------------------------------------------------------------------------------------

def rgb(tintes):
    """El color de fábrica, que el juego guarda en un número o en tres de 0 a 1."""
    if not tintes:
        return None
    c = tintes[0].get("default", tintes[0].get("value", 0xFFFFFF))
    return [round(v * 255) for v in c] if isinstance(c, list) else [c >> 16 & 255, c >> 8 & 255, c & 255]


def escribir(nombre, tinte):
    capas, r, firma = pintar(nombre, tinte), ruta(nombre), PngImagePlugin.PngInfo()
    firma.add_text("huella", huella(nombre, tinte))
    m = {"gui_light": "front", "textures": {}, "elements": []}
    for n, im in enumerate(capas):
        f = RES / f"textures/item/icono/{r}{'_tinte' * n}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        im.save(f, optimize=True, pnginfo=firma)
        m["textures"][str(n)] = f"{NUESTRO}{r}{'_tinte' * n}"
        m["elements"].append({"from": [0, 0, 8 + n / 100], "to": [16, 16, 8 + n / 100], "faces": {"south": {"uv": [0, 0, 16, 16], "texture": f"#{n}"} | ({"tintindex": 0} if n else {})}})
    m["textures"]["particle"] = m["textures"]["0"]
    f = RES / f"models/item/icono/{r}.json"
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(m, separators=(",", ":")) + "\n")


def con_icono(d):
    """La misma definición, pero con el icono en lugar de cada modelo. Los arcos y las ballestas conservan así sus cambios al tensarlos."""
    if isinstance(d, list):
        return [con_icono(v) for v in d]
    if not isinstance(d, dict):
        return d
    if d.get("type") == "minecraft:model":
        return d | {"model": NUESTRO + ruta(d["model"])}
    d = {k: con_icono(v) for k, v in d.items()}
    # Si al usarlo el icono es el mismo, sobra la condición.
    return d["on_true"] if d.get("type") == "minecraft:condition" and d["on_true"] == d["on_false"] else d


def pendientes():
    """Los objetos a los que les falta el icono o lo tienen de un modelo anterior."""
    lista = []
    for f, d, puesto in objetos():
        reposo = sin_icono(d["model"])
        if reposo is d["model"] or d["model"]["cases"][0]["model"] != con_icono(en_casilla(reposo)) or not all(al_dia(h["model"], rgb(h.get("tints"))) for h in puesto):
            lista.append(f.relative_to(RES / "items").with_suffix("").as_posix())
    return lista


def main(todos=False):
    modelo.cache_clear(), cual.cache_clear(), vista.cache_clear(), imagen.cache_clear()
    hechos, usados = {}, set()
    for f, d, puesto in objetos():
        for h in puesto:
            n, t = cual(h["model"]), rgb(h.get("tints"))
            usados.add(ruta(n))
            if n not in hechos and (todos or not al_dia(n, t)):
                escribir(n, t)
                hechos[n] = t
        reposo = sin_icono(d["model"])
        nueva = d | {"model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": "gui", "model": con_icono(en_casilla(reposo))}], "fallback": reposo}}
        if nueva != d:
            f.write_text(json.dumps(nueva, separators=(",", ":"), ensure_ascii=False) + "\n")
    # Los de objetos que ya no existen.
    for carpeta, fin in (("models", ".json"), ("textures", ".png")):
        base = RES / carpeta / "item/icono"
        for f in base.rglob(f"*{fin}"):
            if f.relative_to(base).as_posix().removesuffix(fin).removesuffix("_tinte") not in usados:
                f.unlink()
    print(f"Iconos: {len(usados)}, rehechos {len(hechos)}")
    return list(hechos)


if __name__ == "__main__":
    if "--mirar" in sys.argv:
        faltan = pendientes()
        print("Iconos sin rehacer:", len(faltan), *faltan)
        sys.exit(bool(faltan) and "Ejecuta python3 herramientas/generar_iconos_objeto.py y guarda también sus archivos.")
    else:
        main("--todos" in sys.argv)
