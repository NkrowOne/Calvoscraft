"""Dibujos que ya trae Minecraft: el gato blanco, los esqueletos, los saqueadores, sus armas… No se copia ninguno: los modelos los citan, y la entidad de Bedrock cita los suyos, que tienen el mismo reparto."""
import io
import json
import zipfile
from functools import cached_property, lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

from modelador import RES

ATLAS = RES.parent / "minecraft/atlases/items.json"


@lru_cache(1)
def _minecraft():
    hallados = sorted((Path.home() / ".gradle/caches/fabric-loom").glob("*/minecraft-client.jar"))
    if not hallados:
        raise FileNotFoundError("Falta minecraft-client.jar: lo baja Gradle al construir el mod")
    return zipfile.ZipFile(hallados[-1])


class Hoja:
    """Un dibujo de Minecraft."""

    def __init__(self, java, bedrock):
        """@param java el suyo, como en un modelo: "minecraft:entity/cat/cat_white" @param bedrock el mismo, en el paquete de Bedrock: "textures/entity/cat/white" """
        self.java, self.bedrock = java, bedrock

    @cached_property
    def puntos(self):
        with _minecraft().open(f"assets/minecraft/textures/{self.java.split(':')[1]}.png") as f:
            return np.asarray(Image.open(io.BytesIO(f.read())).convert("RGBA"))

    def caja(self, u, v, w, h, d, espejo=False):
        """lado -> su recorte, con el reparto de las cajas de Minecraft. @param u, v su esquina en el dibujo @param w, h, d a lo ancho, a lo alto y a lo hondo @param espejo las del otro lado, que llevan el mismo dibujo del revés"""
        q = lambda x, y, a, b, vx=False, vy=False: Recorte(self, x, y, a, b, vx != espejo, vy)
        derecha, izquierda = q(u, v + d, d, h), q(u + d + w, v + d, d, h)
        return dict(east=izquierda if espejo else derecha, west=derecha if espejo else izquierda, north=q(u + d, v + d, w, h), south=q(u + 2 * d + w, v + d, w, h), up=q(u + d, v, w, d, True, True), down=q(u + d + w, v, w, d, True))


def tramo(dibujos, a, b):
    """Una caja partida a lo ancho: los dibujos de ese trozo. @param a, b desde qué fila y hasta cuál, contadas desde arriba"""
    alto = dibujos["north"].h
    return {l: q if l in ("up", "down") else q.filas(a, b) for l, q in dibujos.items() if l != ("up" if a else None) and l != ("down" if b < alto else None)}


class Recorte:
    """Un rectángulo de una hoja, quizá del revés."""

    def __init__(self, hoja, x, y, w, h, vx=False, vy=False):
        self.hoja, self.x, self.y, self.w, self.h, self.vx, self.vy = hoja, x, y, w, h, vx, vy

    @cached_property
    def puntos(self):
        return self.hoja.puntos[self.y:self.y + self.h, self.x:self.x + self.w][::-1 if self.vy else 1, ::-1 if self.vx else 1]

    def filas(self, a, b):
        """Solo esas, contadas desde arriba."""
        return Recorte(self.hoja, self.x, self.y + (self.h - b if self.vy else a), self.w, b - a, self.vx, self.vy)

    def uv(self):
        """Como se escribe en un modelo."""
        (h, w), x, y = self.hoja.puntos.shape[:2], (self.x, self.x + self.w), (self.y, self.y + self.h)
        return [v * 16 / k for v, k in zip((x[self.vx], y[self.vy], x[not self.vx], y[not self.vy]), (w, h, w, h))]


def hojas(piezas):
    """Las que citan esas piezas, sin repetir. Las de relieve no citan ninguna."""
    return list({h.java: h for l in piezas for h in (l.hojas() if hasattr(l, "hojas") else ())}.values())


def al_atlas():
    """Las criaturas se dibujan como objetos: lo que citan sus modelos y no es de ninguno hay que añadirlo a su atlas. Lo demás de ese archivo es de generar_grises.py."""
    citan = {t for f in (RES / "models/item/criatura").glob("*.json") for t in json.loads(f.read_text())["textures"].values()}
    d = json.loads(ATLAS.read_text())
    d["sources"] = [q for q in d["sources"] if q["type"] != "minecraft:single"] + [{"type": "minecraft:single", "resource": q} for q in sorted(citan) if not q.startswith(("minecraft:item/", "calvoscraft:item/"))]
    ATLAS.write_text(json.dumps(d, separators=(",", ":")) + "\n")


#: Lo que separa los dibujos del juego mientras se escribe la entidad: después va cada uno en su forma.
FRANJA = 4096


def exportar(f, nombre, piezas):
    """Como animador_bedrock.exportar(), con los dibujos del juego citados: cada uno lleva su forma y su pintor. @param piezas los Trozo de la criatura, para saber qué citan"""
    import animador_bedrock as motor
    from generar_bedrock import BEDROCK, guardar

    citadas = {h.java: h for h in hojas(piezas)}
    if not citadas:
        return motor.exportar(f, nombre)
    de_serie = motor._caras, motor._empaqueta

    def caras(modelo, mira):
        d = json.loads((RES / f"models/item/{modelo}.json").read_text())
        propios = {k: np.asarray(Image.open(RES / f"textures/{v.split(':')[1]}.png").convert("RGBA")) for k, v in d["textures"].items() if v not in citadas}
        for e in d["elements"]:
            for cara, c in e["faces"].items():
                k, (x0, y0, x1, y1) = c["texture"][1:], c["uv"]
                if k in propios:
                    h, w = propios[k].shape[:2]
                    q = propios[k][round(y0 * h / 16):round(y1 * h / 16), round(x0 * w / 16):round(x1 * w / 16)]
                else:
                    hoja = citadas[d["textures"][k]]
                    h, w = hoja.puntos.shape[:2]
                    x0, y0, x1, y1 = (round(v * n / 16) for v, n in zip((x0, y0, x1, y1), (w, h, w, h)))
                    q = Recorte(hoja, min(x0, x1), min(y0, y1), abs(x1 - x0), abs(y1 - y0), x1 < x0, y1 < y0)
                    q.shape = (y1 - y0, x1 - x0)
                yield e, cara, q, False

    def empaqueta(recortes):
        suyos = [q for q in recortes if not isinstance(q, Recorte)]
        im, donde = de_serie[1](suyos) if suyos else (Image.new("RGBA", (16, 16)), [])
        donde, franja = iter(donde), {h: (i + 1) * FRANJA for i, h in enumerate(citadas)}
        return im, [(q.x + q.w * q.vx, q.y + q.h * q.vy + franja[q.hoja.java]) if isinstance(q, Recorte) else next(donde) for q in recortes]

    motor._caras, motor._empaqueta = caras, empaqueta
    try:
        motor.exportar(f, nombre)
    finally:
        motor._caras, motor._empaqueta = de_serie
    # Cada dibujo, en su forma.
    rutas = [BEDROCK / q for q in (f"models/entity/{nombre}.geo.json", f"entity/{nombre}.entity.json", f"render_controllers/{nombre}.render_controllers.json")]
    geo, entidad, pintores = (json.loads(q.read_text()) for q in rutas)
    todo, l = entidad["minecraft:client_entity"]["description"], geo["minecraft:geometry"]
    entera, pintor = l.pop(0), f"controller.render.calvoscraft.{nombre}_"
    for i, hoja in enumerate([None, *citadas.values()]):
        huesos = []
        for h in entera["bones"]:
            suyos = []
            for c in h.get("cubes", ()):
                (cara, q), = c["uv"].items()
                # El tamaño puede ir hacia atrás: la franja la dice el centro.
                if (q["uv"][1] + q["uv_size"][1] / 2) // FRANJA == i:
                    suyos.append({**c, "uv": {cara: {**q, "uv": [q["uv"][0], q["uv"][1] - i * FRANJA]}}})
            huesos.append({**{k: v for k, v in h.items() if k != "cubes"}, **({"cubes": suyos} if suyos else {})})
        clave = "entera" if hoja is None else hoja.bedrock.rsplit("/", 1)[1]
        if not any("cubes" in h for h in huesos):
            del todo["textures"][clave], todo["geometry"][clave], pintores["render_controllers"][pintor + clave]
            todo["render_controllers"].remove(pintor + clave)
            (BEDROCK / f"textures/entity/{nombre}/{clave}.png").unlink()
            continue
        medida = {} if hoja is None else dict(zip(("texture_height", "texture_width"), hoja.puntos.shape[:2]))
        l.append({"description": {**entera["description"], "identifier": f"geometry.calvoscraft.{nombre}.{clave}", **medida}, "bones": huesos})
        if hoja is not None:
            todo["textures"][clave] = hoja.bedrock
            todo["geometry"][clave] = f"geometry.calvoscraft.{nombre}.{clave}"
            todo["render_controllers"].append(pintor + clave)
            pintores["render_controllers"][pintor + clave] = {"geometry": f"Geometry.{clave}", "materials": [{"*": "Material.default"}], "textures": [f"Texture.{clave}"]}
    for ruta, dato in zip(rutas, (geo, entidad, pintores)):
        guardar(ruta, dato)
