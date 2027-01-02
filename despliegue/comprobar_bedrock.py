#!/usr/bin/env python3
"""Busca en el paquete de Bedrock dibujos que el juego enseñaría aplastados (tiras de fotogramas puestas enteras en una cara) y figuras que desaparecerían al mirar hacia otro lado.

    python3 despliegue/comprobar_bedrock.py

Un modelo reparte su dibujo según el ancho y el alto que declara. Si el archivo guarda todos los fotogramas en columna, es varias veces más alto de lo que el modelo espera y salen rayas.
La imagen del servidor lo comprueba al empaquetar (despliegue/empaquetar_bedrock.py) y no se construye si encuentra algo.
"""
import json
import re
import struct
import sys
from pathlib import Path


def mide(datos):
    """Ancho y alto de un PNG."""
    return struct.unpack(">II", datos[16:24])


def fallos(archivos):
    """archivos: lo que lleva el paquete, por su ruta. Devuelve una línea por cada fallo."""
    lee = lambda f: json.loads(archivos[f])
    png = lambda t: mide(archivos[f"{t}.png"]) if f"{t}.png" in archivos else None
    mal, formas, huecos, girados, pintores = set(), {}, {}, set(), {}
    for f in archivos:
        if f.startswith("models/") and f.endswith(".json"):
            for g in lee(f).get("minecraft:geometry", []):
                formas[g["description"]["identifier"]] = (g["description"].get("texture_width", 16), g["description"].get("texture_height", 16))
                huecos[g["description"]["identifier"]] = str([g["description"].get(f"visible_bounds_{q}") for q in ("width", "height", "offset")])
                if any(any(h.get("rotation", ())) for h in g.get("bones", ())):
                    girados.add(g["description"]["identifier"])
        elif f.startswith("render_controllers/"):
            for nombre, q in lee(f)["render_controllers"].items():
                pintores[nombre] = q
                if "uv_anim" in q:
                    mal.add(f"{nombre}: «uv_anim» no hace nada con los materiales de serie; usa fotogramas() de generar_bedrock.py")

    def elige(dicho, listas):
        """Todo lo que puede salir de una expresión de un pintor, en orden."""
        lista = re.match(r"(Array\.\w+)\[", dicho)
        return next(v for q in listas.values() for k, v in q.items() if k.lower() == lista[1].lower()) if lista else [dicho]

    for f in archivos:
        if not f.startswith(("entity/", "attachables/")):
            continue
        d = next(v for k, v in lee(f).items() if k != "format_version")["description"]
        corto = lambda q: {k.lower(): v for k, v in d.get(q, {}).items()}
        geos, dibujos = corto("geometry"), corto("textures")
        # Molang no lee un nombre que empieza por una cifra: lo que lo usa no se dibuja.
        for q in ("geometry", "textures", "materials", "animations"):
            mal |= {f"{d['identifier']}: en «{q}», «{k}» empieza por una cifra" for k in corto(q) if k[0].isdigit()}
        mal |= {f"{d['identifier']}: «{k}» está vacío en «scripts»; el juego lo da por malo" for k, v in d.get("scripts", {}).items() if v == []}
        # El juego mide todas con el hueco de una sola: si alguna es mayor, desaparece teniéndola delante.
        if f.startswith("entity/") and len({huecos[g] for g in geos.values() if g in huecos}) > 1:
            mal.add(f"{d['identifier']}: sus formas tienen «visible_bounds» distintos; usa mismo_hueco() de generar_bedrock.py")
        # Sin animaciones, el juego no aplica el giro de los huesos: los planos de la ciudad miraban todos al sur.
        if f.startswith("entity/") and not d.get("scripts", {}).get("animate"):
            mal |= {f"{d['identifier']}: {g} tiene huesos girados y la entidad no tiene animaciones; gira los cubos" for g in geos.values() if g in girados}
        for c in d["render_controllers"]:
            c = c if isinstance(c, str) else next(iter(c))
            if c == "controller.render.item_default" and not ("enchanted" in corto("materials") and "enchanted" in dibujos):
                mal.add(f"{d['identifier']}: le falta la cara encantada, que el dibujo de objetos de Minecraft pide siempre; usa MATERIALES y BRILLO de generar_bedrock.py")
            if c not in pintores:
                continue
            q = pintores[c]
            gs, ts = elige(q["geometry"], q.get("arrays", {})), elige(q["textures"][0], q.get("arrays", {}))
            pasos = re.search(r"< (\d+) \? .*?\* (\d+) \+", q["geometry"])
            if len(gs) > len(ts) > 1 and pasos:
                # Las primeras tienen una forma por fotograma (generar_muebles_bedrock.py).
                a, n = int(pasos[1]), int(pasos[2])
                parejas = [(g, ts[i // n] if i < a * n else ts[i - a * (n - 1)]) for i, g in enumerate(gs)]
            elif len(gs) == len(ts):
                parejas = zip(gs, ts)
            else:
                parejas = [(g, t) for g in gs for t in ts] if 1 in (len(gs), len(ts)) else []
            for g, t in parejas:
                forma, dibujo = formas.get(geos.get(g.split(".", 1)[1].lower())), dibujos.get(t.split(".", 1)[1].lower())
                tam = png(dibujo) if dibujo else None
                # Cuántas veces es más alto de lo que espera el modelo: una tira lo es un número justo de veces.
                veces, sobra = divmod(tam[1] * forma[0], tam[0] * forma[1]) if forma and tam else (1, 0)
                if veces > 1 and not sobra:
                    mal.add(f"{d['identifier']}: {dibujo} mide {tam[0]} × {tam[1]} y su modelo espera {forma[0]} × {forma[1]}")
    # En los bloques, el juego sí pasa los fotogramas, si están en la lista. En los objetos, no.
    pasan = {q["flipbook_texture"] for q in lee("textures/flipbook_textures.json")} if "textures/flipbook_textures.json" in archivos else set()
    for lista in ("terrain_texture", "item_texture"):
        if f"textures/{lista}.json" not in archivos:
            continue
        for clave, q in lee(f"textures/{lista}.json")["texture_data"].items():
            t = q["textures"]
            t = t if isinstance(t, str) else t.get("path") if isinstance(t, dict) else None
            tam = png(t) if t else None
            if tam and tam[1] >= 2 * tam[0] and tam[1] % tam[0] == 0 and not (lista == "terrain_texture" and t in pasan):
                mal.add(f"{lista}: {clave} ({t}) mide {tam[0]} × {tam[1]}")
    return sorted(mal)


if __name__ == "__main__":
    raiz = Path(__file__).resolve().parent.parent / "servidor/bedrock"
    malos = fallos({f.relative_to(raiz).as_posix(): f.read_bytes() for f in raiz.rglob("*") if f.is_file()})
    print("\n".join(malos) or "Ningún dibujo aplastado ni figura que desaparezca.")
    sys.exit(bool(malos))
