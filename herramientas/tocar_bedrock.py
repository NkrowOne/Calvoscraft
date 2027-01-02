"""Cómo pone los brazos en Bedrock quien toca un instrumento, a la vista de los demás. Las manda juego/PosturaBedrock.java, y cada una dura lo que dice ahí.

La mano derecha va donde la pone Minecraft de Java al soplar un cuerno o al cargar una ballesta: los instrumentos están dibujados para ella. La izquierda va al instrumento, con las medidas de cliente/Postura.java.
"""
import json
import pathlib

BEDROCK = pathlib.Path(__file__).resolve().parent.parent / "servidor/bedrock"
#: Lo que dura cada una, en segundos; se repite antes de que acabe. Y lo que se tarda en levantar los brazos.
DURA, SUBE = 4, 0.2
#: El brazo que sopla sigue a la cabeza, que no baja ni sube más de 69 grados.
SOPLA = ("math.clamp(query.target_x_rotation, -69, 69) - 85", "query.target_y_rotation - 30", "0")
CRUZA = ("-55.6", "-45.8", "0")
#: Por instrumento: el brazo derecho, el izquierdo, o None si no lo usa, y los grados por segundo con los que se mece quien toca.
POSTURAS = {
    "trompeta": (SOPLA, ("math.clamp(query.target_x_rotation, -69, 69) - 82", "query.target_y_rotation + 34", "0"), 200),
    "bocina": (SOPLA, ("math.clamp(query.target_x_rotation, -69, 69) - 78", "query.target_y_rotation + 34", "0"), 200),
    "saxofon": (SOPLA, ("-62", "query.target_y_rotation + 32", "0"), 160),
    "gaita": (SOPLA, ("-56", "27", "0"), 160),
    "violin": (SOPLA, ("-98", "query.target_y_rotation - 22", "0"), 160),
    "silbato": (SOPLA, None, 0),
    "guitarra": (CRUZA, ("-81", "-14 + 5 * math.sin(query.life_time * 90)", "0"), 200),
    "electrica": (CRUZA, ("-81", "-14 + 7 * math.sin(query.life_time * 120)", "0"), 260),
    "keytar": (CRUZA, ("-72", "4 + 4 * math.sin(query.life_time * 150)", "0"), 200),
}


def brazo(giro, mece, sube, lado):
    """@param mece lo que sube y baja al compás, en grados; @param sube si los levanta ahora"""
    x, y, z = giro
    x = f"{x} + {1.6 * lado} * math.sin(query.life_time * {mece})" if mece else x
    return [f"({e}) * math.min(query.anim_time / {SUBE}, 1)" if sube else e for e in (x, y, z)]


def animaciones():
    todas = {}
    for clave, (derecha, izquierda, mece) in POSTURAS.items():
        for cual, sube in (("alza", True), ("sigue", False)):
            huesos = {"rightArm": {"rotation": brazo(derecha, mece, sube, 1)}}
            if izquierda:
                huesos["leftArm"] = {"rotation": brazo(izquierda, mece, sube, 1)}
            todas[f"animation.calvoscraft.tocar.{clave}.{cual}"] = {"animation_length": DURA, "override_previous_animation": True, "blend_weight": "variable.is_first_person ? 0 : 1", "bones": huesos}
    todas["animation.calvoscraft.tocar.baja"] = {"animation_length": 0.05, "bones": {"rightArm": {"rotation": [0, 0, 0]}}}
    return todas


def guardar():
    (BEDROCK / "animations/tocar.animation.json").write_text(json.dumps({"format_version": "1.8.0", "animations": animaciones()}, ensure_ascii=False, separators=(",", ":")) + "\n")


if __name__ == "__main__":
    guardar()
