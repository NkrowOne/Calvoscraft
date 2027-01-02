#!/usr/bin/env python3
"""Las criaturas propias, salvo los esbirros y los vecinos: los seis cerdos de carreras, el Cerril, el Rey Creeper, Nube…

Cada una se esculpe y se anima en herramientas/criaturas/. Aquí se escriben sus modelos, su esqueleto (calvoscraft/esqueletos/<cuál>.json, lo que lee ciudad/Esqueleto.java), su entidad del paquete de Bedrock y, si lo tiene, su trofeo de la noche de caza.

    generar_criaturas.py                               las escribe todas: medio minuto
    generar_criaturas.py cerdo1 jabali                 solo esas
    generar_criaturas.py --fotos CARPETA [cuál…]       las dibuja, sin abrir el juego
    generar_criaturas.py --ver CARPETA cuál [gesto…]   un vídeo y una hoja de fotogramas de cada gesto
"""
import importlib
import json
import re
import sys
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache, partial
from pathlib import Path

from PIL import Image

from criaturas import criatura, del_juego, puesta
from modelador import RES

#: Cuál -> su módulo y lo que se le pasa para esculpirla y moverla. En el paquete de Bedrock y en ciudad/Criatura.java se llama igual.
CRIATURAS = {**{f"cerdo{i + 1}": ("cerdo", dict(cual=i)) for i in range(6)}, **{n: (n, {}) for n in ("jabali", "rey_creeper", "tejedora", "penasco", "casero", "presidenta", "portero", "capitan", "nube", "buho", "mechita", "abeja", "dinosaurio", "dragon_papel")}, **{f"caballo{i}": ("caballito", dict(cual=i)) for i in range(4)}}
CERDOS = [n for n, q in CRIATURAS.items() if q[0] == "cerdo"]


@lru_cache(1)
def esculpida(nombre):
    """Su módulo y su escultura, ya partida por sus articulaciones."""
    modulo, suyo = CRIATURAS[nombre]
    m = importlib.import_module(f"criaturas.{modulo}")
    return m, m.esculpir(**suyo).acabar()


def figura(nombre):
    m, molde = esculpida(nombre)
    return m.figura(molde, **CRIATURAS[nombre][1])


def mallas(nombre):
    """modelo -> sus caras, para la vista previa y para cruces.py."""
    return criatura.mallas(nombre, esculpida(nombre)[1])


FIGURAS = {n: partial(figura, n) for n in CRIATURAS}


def escribir(nombre):
    """Sus modelos, su esqueleto y su entidad de Bedrock. Devuelve cuántas caras tiene y cuántos puntos de dibujo."""
    from generar_bedrock import BEDROCK

    f, molde = figura(nombre), esculpida(nombre)[1]
    for carpeta in ("items", "models/item", "textures/item", "rumbos/item"):
        for viejo in (RES / carpeta / "criatura").glob(f"{nombre}_*"):
            viejo.unlink()
    for viejo in (BEDROCK / "textures/entity" / nombre).glob("*.png"):
        viejo.unlink()
    igual, caras, puntos = getattr(molde, "igual", {}), 0, 0
    for h, l in molde.piezas.items():
        if l.caras and h not in igual:
            l.escribir(criatura.modelo(nombre, molde, h), rumbos=True)
            dibujo = RES / f"textures/item/{criatura.modelo(nombre, molde, h)}.png"
            if dibujo.exists():
                with Image.open(dibujo) as im:
                    puntos += im.width * im.height
    for p in f.datos()["piezas"]:
        caras += len(json.loads((RES / f"models/item/{p['modelo']}.json").read_text())["elements"])
    f.guardar()
    del_juego.exportar(f, nombre, molde.piezas.values())
    if nombre in puesta.CRIATURAS:
        puesta.preparar(nombre)
    suyo = esculpida(nombre)[0]
    if hasattr(suyo, "trofeo"):
        print("trofeo de", nombre, *suyo.trofeo().escribir(f"trofeo/{getattr(suyo, 'TROFEO', nombre)}", (0, 24, 0), rumbos=True))
    return nombre, len(f.piezas), caras, puntos


def rotulos_de_cerdos():
    """Encima de cada cerdo de Bedrock, el puesto en el que va y la flecha que señala el que ha elegido cada uno: a la altura y con los colores de MesasCasino.java. Se guardan una sola vez para los seis."""
    from generar_bedrock import BEDROCK, DE_FRENTE, FINURA, Atlas, P, RAIZ, brillo, cubos, geometria, guardar, letrero, plancha

    java = (RAIZ / "mod/src/main/java/gg/calvos/craft/ciudad/MesasCasino.java").read_text()
    n = lambda q: float(re.search(rf"\b{q} = ([\d.]+)F?[,;]", java)[1])
    carpeta = BEDROCK / "textures/entity/cerdo"
    for viejo in carpeta.glob("*.png"):
        viejo.unlink()
    todo = {"name": "todo", "pivot": [0, 0, 0]}
    atlas, alto = Atlas(), 16 * n("FLECHA")
    flecha = sum(cubos("suerte/flecha", atlas, 1, (0, alto, 0)).values(), [])
    guardar(carpeta / "flecha.png", atlas.imagen())
    formas = [geometria("cerdo.flecha", atlas.ancho, atlas.alto, [todo, {"name": "flecha", "parent": "todo", "pivot": [0, alto, 0], "cubes": flecha}])]
    metales = [tuple(bytes.fromhex(q)) for q in re.findall(r"0x(\w{6})", re.search(r"METALES = \{(.+?)\}", java)[1])]
    rango = [letrero(f"{i + 1}.º", metales[i])[0] for i in range(6)]
    caja, punto, encima = max(im.size for im in rango), n("TALLA") * 0.4, 16 * n("PUESTO")
    for i, im in enumerate(rango):
        base = Image.new("RGBA", caja)
        base.alpha_composite(im, ((caja[0] - im.width) // 2, 0))
        guardar(carpeta / f"puesto_{i + 1}.png", base)
    formas.append(geometria("cerdo.puesto", *caja, [todo, {"name": "puesto", "parent": "todo", "pivot": [0, encima, 0], "cubes": [plancha(0, encima, 0, caja[0] / FINURA * punto, caja[1] / FINURA * punto, 0, 0, *caja)]}]))
    guardar(BEDROCK / "animations/cerdo.animation.json", {"format_version": "1.8.0", "animations": {"animation.calvoscraft.cerdo.rotulos": {"loop": True, "bones": {
        "puesto": {"rotation": [0, DE_FRENTE, 0]},
        "flecha": {"rotation": [0, DE_FRENTE, 0], "position": [0, f"math.sin(q.life_time * 360) * 1.6 + ({P('puesto')} > 0 ? {16 * n('SITIO'):g} : 0)", 0]}}}}})
    comun = {"materials": [{"*": "Material.default"}], **brillo(1, 1)}
    guardar(BEDROCK / "render_controllers/cerdo.render_controllers.json", {"format_version": "1.10.0", "render_controllers": {
        "controller.render.calvoscraft.cerdo_puesto": {"arrays": {"textures": {"Array.puestos": [f"Texture.puesto_{max(1, i)}" for i in range(7)]}}, "geometry": "Geometry.puesto", "textures": [f"Array.puestos[{P('puesto')}]"], "part_visibility": [{"*": f"{P('puesto')} > 0"}], **comun},
        "controller.render.calvoscraft.cerdo_flecha": {"geometry": "Geometry.flecha", "textures": ["Texture.flecha"], "part_visibility": [{"*": f"{P('flecha')} == 1"}], **comun}}})
    # El juego mira una sola medida para saber si algo se ve: la misma en todas las formas de la entidad, y hasta la punta de la flecha.
    cuerpos = {c: json.loads((BEDROCK / f"models/entity/{c}.geo.json").read_text()) for c in CERDOS}
    formas_de = [q["description"] for c in cuerpos.values() for q in c["minecraft:geometry"]]
    ancho, techo = max(q["visible_bounds_width"] for q in formas_de), (alto + 16 * n("SITIO")) / 16 + 1.2
    bajo = min(q["visible_bounds_offset"][1] - q["visible_bounds_height"] / 2 for q in formas_de)
    for q in (*formas_de, *(q["description"] for q in formas)):
        q.update(visible_bounds_width=ancho, visible_bounds_height=round(techo - bajo, 2), visible_bounds_offset=[0, round((techo + bajo) / 2, 2), 0])
    guardar(BEDROCK / "models/entity/cerdo.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    for c, geo in cuerpos.items():
        guardar(BEDROCK / f"models/entity/{c}.geo.json", geo)
        f = BEDROCK / f"entity/{c}.entity.json"
        entidad = json.loads(f.read_text())
        q = entidad["minecraft:client_entity"]["description"]
        q["geometry"] |= {k: f"geometry.calvoscraft.cerdo.{k}" for k in ("puesto", "flecha")}
        q["textures"] |= {k: f"textures/entity/cerdo/{k}" for k in ("flecha", *(f"puesto_{i + 1}" for i in range(6)))}
        q["animations"]["rotulos"] = "animation.calvoscraft.cerdo.rotulos"
        q["scripts"]["animate"] = [*(v for v in q["scripts"]["animate"] if v != "rotulos"), "rotulos"]
        pintores = [f"controller.render.calvoscraft.cerdo_{k}" for k in ("puesto", "flecha")]
        q["render_controllers"] = [*(v for v in q["render_controllers"] if v not in pintores), *pintores]
        guardar(f, entidad)


if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["--fotos"]:
        from animador import Viva
        from camara import Camara, Modelo

        for c in a[2:] or CRIATURAS:
            f = figura(c)
            v = Viva(f)
            v.avanza(0)
            cam, alto = Camara({n: Modelo(q) for n, q in mallas(c).items()}), f.alto * 16 / f.escala
            w = Image.new("RGB", (1600, 800))
            for i, g in enumerate((28, 205)):
                w.paste(cam.foto(v.piezas(), g, 8, (0, alto / 2, 0), 620 / alto, (800, 800)), (800 * i, 0))
            Path(a[1]).mkdir(parents=True, exist_ok=True)
            w.save(Path(a[1]) / f"{c}.jpg", quality=90)
    elif a[:1] == ["--ver"]:
        figura(a[2]).ver(mallas(a[2]), a[1], gestos=a[3:] or None)
    else:
        cuales = a or list(CRIATURAS)
        with ProcessPoolExecutor(min(3, len(cuales))) as taller:
            hechas = list(taller.map(escribir, cuales))
        del_juego.al_atlas()
        for n, piezas, caras, puntos in hechas:
            print(f"{n}: {piezas} piezas, {caras} caras y {puntos // 1000} mil puntos de dibujo")
        if any(c.startswith("cerdo") for c in cuales):
            rotulos_de_cerdos()
