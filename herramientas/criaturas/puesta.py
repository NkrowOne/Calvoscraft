"""Lo que un jugador lleva puesto y está vivo, en Bedrock: el búho y Mechita, en el hombro, y el disfraz de dinosaurio. Se mueven como en Java (cliente/CriaturaPuesta.java).

Es el objeto del pecho, con el esqueleto de la criatura dentro. Cada móvil lo mueve según cómo ande, caiga o se agache quien lo lleva. A un objeto no se le puede avisar de nada: por eso allí el dinosaurio ni se hincha ni ruge.
generar_criaturas.py deja la figura lista para colgarla (preparar) y generar_bedrock.py escribe el objeto (colgar).
"""
import json

import animador_bedrock as motor
from modelador import RES

#: Objeto -> su criatura, lo que hace si cae quien lo lleva, lo que hace de vez en cuando si está quieto y dónde tiene el origen la figura, desde los hombros del jugador: su izquierda, abajo y detrás. Como MODOS, en CriaturaPuesta.java, y como CapaEspalda.java.
PUESTAS = {"buho": ("buho", "aletea", "ulula", (7, -0.25, 0.4)), "mechita": ("mechita", "patalea", "amaga", (7, -0.25, 0.4)), "disfraz_dino": ("dinosaurio", "cae", "bosteza", (0, 2.44, 0))}
CRIATURAS = {q[0] for q in PUESTAS.values()}
#: Desde qué velocidad se nota que cae, en bloques por segundo, y cada cuántos segundos hace algo porque sí: los primeros, más una parte de los segundos.
CAE, ABURRE, ABURRE_MAS = -4, 22, 30
#: A qué altura tiene los hombros un jugador y cuántos grados se inclina al agacharse (animation.player.sneaking, de Minecraft).
HOMBROS, ENCORVA = 24, 28
#: Lo que se endereza al agacharse quien lo lleva: los del hombro, casi enteros; el disfraz, hasta tapar a la vez las piernas, que se quedan atrás, y la cabeza, que se adelanta.
AGACHADO = {**{n: {"cuelga": {"rotation": [-0.8 * ENCORVA, 0, 0]}} for n in ("buho", "mechita")}, "disfraz_dino": {"recto": {"position": [0, 3.53, -5.53], "rotation": [9 - ENCORVA, 0, 0]}}}
#: Las patas del disfraz dan los mismos pasos que las piernas de quien va dentro, que en Bedrock no se pueden esconder: la derecha y la izquierda (animation.player.move.legs, de Minecraft).
PATAS = {"dinosaurio": {"pata0": 1.4, "pata1": -1.4}}
#: Lo que se bambolea el cuerpo del disfraz al andar, de lo que se bambolea en Java: con más, asoma la cabeza de quien va dentro.
BAMBOLEO = 0.4
#: Por dónde va la marcha cuando la pierna derecha del jugador está más atrás, de 0 a 1.
DESFASE = 0.27


def _archivos(cual):
    from generar_bedrock import BEDROCK

    return BEDROCK / f"models/entity/{cual}.geo.json", BEDROCK / f"animations/{cual}.animation.json"


def preparar(cual):
    """La figura recién exportada, con los dos huesos de los que cuelga. Su entidad sobra: nadie la pone en el mundo."""
    from generar_bedrock import BEDROCK, guardar

    forma, movimientos = _archivos(cual)
    d = json.loads(forma.read_text())
    for g in d["minecraft:geometry"]:
        g["bones"][0]["parent"] = "cuelga"
        g["bones"][:0] = [{"name": "recto", "binding": "c.item_slot == 'chest' ? 'body' : q.item_slot_to_bone_name(c.item_slot)", "pivot": [0, 0, 0]}, {"name": "cuelga", "parent": "recto", "pivot": [0, 0, 0]}]
    guardar(forma, {**d, "format_version": "1.16.0"})
    d = json.loads(movimientos.read_text())
    for n, a in d["animations"].items() if cual in PATAS else ():
        if ".marcha_" in n:
            a["bones"] = {h: q for h, q in a["bones"].items() if h.split("_")[0] not in PATAS[cual]}
            for h, q in a["bones"].items():
                if h.split("_")[0] == "cuerpo" and "rotation" in q:
                    q["rotation"] = {t: [round(v * BAMBOLEO, 2) for v in g] for t, g in q["rotation"].items()}
    guardar(movimientos, d)
    for sobra in (f"entity/{cual}.entity.json", f"render_controllers/{cual}.render_controllers.json"):
        (BEDROCK / sobra).unlink()


def _guion(d, cae, aburre):
    """El de las criaturas, sin nada que tenga que decir el servidor."""
    gestos = list(d["gestos"])
    numero = lambda g: 2 * (gestos.index(g) + 1)
    nacen, antes = motor._guion(d)
    decide = [
        f"v.cae = !q.is_on_ground && !q.is_in_water && !q.is_riding && v.sube < {CAE};", "v.acaba = v.acaba - v.d;",
        f"v.aburre = math.abs(v.frente) + math.abs(v.lado) > 0.5 ? {ABURRE} : (v.aburre - v.d);", "v.toca = !v.cae && v.acaba <= 0 && v.aburre <= 0;",
        f"v.q = v.cae ? {numero(cae)} : (v.toca ? {numero(aburre)} : (v.acaba > 0 ? v.q : 0));", f"v.acaba = v.cae ? 0 : (v.toca ? {d['gestos'][aburre]['dura']} : v.acaba);",
        f"v.aburre = v.toca ? ({ABURRE} + math.random(0, {ABURRE_MAS})) : v.aburre;"]
    sigue = lambda v, a: f"v.{v} = v.{v} + ({a} - v.{v}) * (1 - math.exp(-14 * v.d));"
    vuelta = "math.pow(math.clamp((math.abs(q.target_y_rotation) - 10) / 40, 0, 1), 1.5)"
    suyos = {"v.q = q.property('calvoscraft:gesto');": decide, "v.agachado = q.property('calvoscraft:agachado');": ["v.agachado = v.agachado + ((q.is_sneaking ? 1 : 0) - v.agachado) * (1 - math.exp(-14 * v.d));"],
              # Lo que se aparta de la cabeza de quien la lleva: hacia fuera, hacia atrás y hacia delante, como en CriaturaPuesta.java.
              "v.aparta = q.property('calvoscraft:aparta');": ["v.casco = q.has_head_gear;", sigue("aparta", "math.max(v.casco * 0.35, math.min(1, (math.abs(math.cos(q.target_y_rotation)) + math.abs(math.sin(q.target_y_rotation)) - 1) / 0.4142))")],
              "v.atras = q.property('calvoscraft:atras');": [sigue("atras", f"(q.target_y_rotation < 0 ? 1 : 0) * {vuelta} * math.clamp(q.target_x_rotation / 30, 0, 1)")],
              "v.delante = q.property('calvoscraft:delante');": [sigue("delante", f"(q.target_y_rotation > 0 ? 1 : 0) * {vuelta} * math.clamp(-q.target_x_rotation / 30, 0, 1)")]}
    sale = []
    for l in antes:
        sale += suyos.get(l, ["v.ritmo = 1;"] if l.startswith("v.ritmo = ") else [l])
    if any("q.property" in l for l in sale):
        raise ValueError("Este esqueleto espera algo del servidor que aquí no llega.")
    return [*nacen, *(["v.casco = 0;"] if "aparta" in d["valores"] else []), "v.cae = 0;", "v.toca = 0;", "v.acaba = 0;", f"v.aburre = {ABURRE};"], sale


def colgar(n, clave):
    """El objeto del pecho. @param n cómo se llama en Bedrock @param clave la de PUESTAS"""
    from generar_bedrock import BEDROCK, BRILLO, MATERIALES, guardar

    cual, cae, aburre, (x, baja, z) = PUESTAS[clave]
    d = json.loads((RES.parent.parent / f"calvoscraft/esqueletos/{cual}.json").read_text())
    hay = [a.rsplit(".", 1)[1] for a in json.loads(_archivos(cual)[1].read_text())["animations"]]
    nacen, antes = _guion(d, cae, aburre)
    anima = ["espalda", {"agachado": "q.is_sneaking"}, *({f"marcha_{i}": "v.c_anda * (1 - v.anda)" if m["rumbo"] == "quieto" else f"v.c_anda * v.p{i}"} for i, m in enumerate(d["marchas"])), *(f"valor_{v}" for v in d["valores"]), "siempre", "gestos"]
    suyas = {"espalda": {"cuelga": {"position": [x, HOMBROS - baja, z]}}, "agachado": AGACHADO[clave]}
    if cual in PATAS:
        hs, nombres = motor._Huesos(d), [h["nombre"] for h in d["huesos"]]
        antes += [f"v.f_frente = q.modified_distance_moved > 0 ? math.mod(q.modified_distance_moved * {38.17 / 360:.5f} + {DESFASE}, 1) : v.f_frente;", "v.paso = math.cos(q.modified_distance_moved * 38.17) * q.modified_move_speed * 57.3;"]
        nacen.append("v.paso = 0;")
        suyas["patas"] = {hs.de(nombres.index(h), 0): {"rotation": [f"v.paso * {k}", 0, 0]} for h, k in PATAS[cual].items()}
        anima.append("patas")
    guardar(BEDROCK / f"animations/gorro/{n}_puesta.animation.json", {"format_version": "1.8.0", "animations": {f"animation.calvoscraft.{n}.{a}": {"loop": True, "bones": q} for a, q in suyas.items()}})
    guardar(BEDROCK / f"attachables/{n}_puesta.json", {"format_version": "1.10.0", "minecraft:attachable": {"description": {
        "identifier": f"calvoscraft:{n}_puesta", "materials": MATERIALES, "textures": {"default": f"textures/entity/{cual}/entera", **BRILLO}, "geometry": {"default": f"geometry.calvoscraft.{cual}.entera"},
        "animations": {**{a: f"animation.calvoscraft.{n}.{a}" for a in suyas}, **{a: f"animation.calvoscraft.{cual}.{a}" for a in hay}, "gestos": f"controller.animation.calvoscraft.{cual}.gestos"},
        "scripts": {"initialize": nacen, "pre_animation": antes, "animate": anima}, "render_controllers": ["controller.render.item_default"]}}})
