"""Cómo toca un instrumento en Bedrock quien lo lleva, a la vista de los demás. Las manda juego/PosturaBedrock.java, y cada una dura lo que dice ahí.

El instrumento queda donde lo dibuja Java: en la boca, como un cuerno, o delante del cuerpo, con las medidas de cliente/Postura.java. En Bedrock va siempre en la mano derecha, así que
se calcula cuánto hay que moverlo desde ella (el hueso «rightItem») para que siga en su sitio con el brazo levantado.
"""
import json
import math
import pathlib

import numpy as np

from ver_bedrock import rot

RAIZ = pathlib.Path(__file__).resolve().parent.parent
BEDROCK, ARMAS = RAIZ / "servidor/bedrock", RAIZ / "mod/src/main/resources/assets/calvoscraft/models/item/arma"
#: Lo que dura cada una, en segundos; se repite antes de que acabe. Y lo que se tarda en levantar los brazos.
DURA, SUBE = 4, 0.2
#: Dónde pone Java el brazo derecho para soplar y para cruzarlo por delante, en grados: desde ahí dibuja el instrumento, llegue el brazo adonde llegue.
BOCA, CRUZADO, SILBA = (-85, -30), (-55.62, -45.84), (-101, -22)


def apunta(x, y, z, lado=-1):
    """El brazo que llega hasta ese punto, contado desde el cuello como en cliente/Postura.java. @return lo que se levanta y lo que se cruza, en grados"""
    d = np.array([x - 5 * lado, y - 2, z], float)
    d /= np.linalg.norm(d)
    return -math.degrees(math.acos(d[1])), math.degrees(math.atan2(-d[0], -d[2]))


def palma(mano, largo=11):
    """Dónde queda la palma derecha con el brazo apuntando a ese sitio, a esos píxeles del hombro."""
    a, b = apunta(*mano)
    return np.array([-5, 2, 0]) + rot(0, b, 0) @ rot(a, 0, 0) @ np.array([-1, largo, 0])


def cabeza(alza, cruza):
    """Un brazo que sigue a la cabeza, que no baja ni sube más de 69 grados."""
    return f"math.clamp(query.target_x_rotation, -69, 69) - {alza}", f"query.target_y_rotation {cruza:+d}".replace("+", "+ ").replace(" -", " - "), "0"


#: Con la bocina, a dónde va la mano que aprieta la pera; con el acordeón, por dónde se unen la caja de las teclas y el fuelle.
PERA, TECLAS = (-4.6, 5.6, -8.9), (-1.5, 6.4, -5.2)
#: Por instrumento: el brazo derecho; el izquierdo, o None si no lo usa; los grados por segundo con los que se mece quien toca, y desde dónde lo dibuja Java.
#: Los que Java monta por piezas dicen dónde se ponen: el punto de la figura, hacia dónde va su parte de arriba y hacia dónde mira, el tamaño y el punto del modelo que cae ahí.
POSTURAS = {
    "trompeta": (BOCA, cabeza(82, 34), 200, BOCA),
    "bocina": (apunta(*PERA), None, 160, (palma(PERA), (.16, -.42, -.89), (0, 0, -1), .42, (0, -9.8, 0))),
    "saxofon": (apunta(-2.8, 7.7, -7.4), apunta(-1.6, 2, -7.6, 1), 160, BOCA),
    "gaita": (apunta(-1, 11.5, -8.6), apunta(2, 7.6, -7.6, 1), 160, ((0, -2.2, -4.6), (0, -1, .3), (.35, 0, -1), .56, (9.6, 13, -2.4))),
    "violin": (apunta(1.1, 2.13, -9.33), apunta(9.4, 0, -9.7, 1), 160, BOCA),
    "silbato": (SILBA, None, 0, ((0, -1.9, -4.2), (0, -1, 0), (1, 0, 0), .34, (-8, 1.8, 0))),
    # La percusión, con el brazo delante: cada golpe lo da el juego, que lo mueve él solo. Las dos maracas y las castañuelas van en la misma mano, porque en Bedrock son un solo objeto. En el tambor da los golpes la izquierda.
    "tambor": (apunta(-5.9, 6.6, -8), apunta(5.9, 6.4, -8, 1), 0, ((0, 10.4, -7.4), (0, -1, -.05), (0, 0, -1), .5, (0, 0, 0))),
    "maracas": (apunta(-6.1, 5.4, -8.8), None, 0, (palma((-6.1, 5.4, -8.8), 10), (.1, -.85, -.5), (0, 0, -1), .42, (0, 0, 0))),
    "pandereta": (apunta(-3.1, 7.4, -8.1), apunta(3.4, 4.7, -9, 1), 0, (palma((-3.1, 7.4, -8.1), 9.6), (.12, -1, -.12), (.9, 0, -.45), .39, (0, -9.6, 0))),
    "triangulo": (apunta(-2.9, 4.2, -8), apunta(3.4, 7.2, -8.6, 1), 0, (palma((-2.9, 4.2, -8), 10), (0, -1, 0), (0, 0, -1), .42, (0, 9, 0))),
    "castanuelas": (apunta(-5.4, 3.4, -9.6), None, 0, (palma((-5.4, 3.4, -9.6), 10.4), (0, -1, 0), (0, 0, -1), .36, (0, 8, 0))),
    "cencerro": (apunta(-5, 6.4, -9), None, 0, (palma((-5, 6.4, -9), 9.6), (0, -1, .1), (0, 0, -1), .42, (0, 11.6, 0))),
    "acordeon": (apunta(-4.7, 6.9, -8.6), apunta(7, 7, -7.8, 1), 140, (TECLAS, (0, -1, 0), (0, 0, -1), .5, (6, 0, 0))),
    "guitarra": (apunta(-1.87, 7.69, -7.24), ("-81", "-14 + 5 * math.sin(query.life_time * 90)", "0"), 200, CRUZADO),
    "electrica": (apunta(-2.35, 8.05, -6.92), ("-81", "-10 + 7 * math.sin(query.life_time * 120)", "0"), 260, CRUZADO),
    "keytar": (apunta(-4.2, 9.86, -6.4), ("-69", "-2 + 4 * math.sin(query.life_time * 150)", "0"), 200, CRUZADO),
}


#: Las que se suman a lo que hace el juego con el brazo, para que se vea el golpe. Lo que lleva algo en la mano ya levanta el brazo 18 grados.
SUMAN, SUJETA = ("maracas", "pandereta", "triangulo", "castanuelas", "cencerro"), 18
#: El tambor, a su aire mientras suena: lo que baja la mano izquierda, en grados, y los grados por segundo.
REDOBLE = (16, 720)


def corre(x, y, z):
    m = np.eye(4)
    m[:3, 3] = x, y, z
    return m


def gira(r, centro=(0, 0, 0)):
    m = np.eye(4)
    m[:3, :3] = r
    return corre(*centro) @ m @ corre(*-np.array(centro, float))


def postura_java(clave):
    """@return lo que dice el modelo que se ve al tocar y lo que dice el que se ve en la mano"""
    uno, otro = (ARMAS / f"{clave}{q}.json" for q in ("_1", ""))
    quieto = json.loads(otro.read_text())["display"]["thirdperson_righthand"]
    return json.loads(uno.read_text()).get("display", {}).get("thirdperson_righthand", quieto) if uno.exists() else quieto, quieto


def en_java(d, desde):
    """Del modelo (de 0 a 16) a la figura de Java, puesta derecha: x hacia su derecha, y hacia arriba y z hacia atrás, en píxeles."""
    derecho = corre(0, 24, 0) @ np.diag([-1.0, -1, 1, 1])
    if len(desde) > 2:
        # Lo mismo que Agarre.Lienzo.pon.
        sitio, arriba, mira, e, punto = desde
        v, f = np.array(arriba, float), np.array(mira, float)
        v /= np.linalg.norm(v)
        f -= f @ v * v
        f /= -np.linalg.norm(f)
        m = np.eye(4)
        m[:3, :3] = np.column_stack([np.cross(v, f), v, f]) * e
        return derecho @ corre(*sitio) @ m @ corre(*-np.array(punto, float)) @ corre(-8, -8, -8)
    (gx, gy, gz), e = d["rotation"], d["scale"][0]
    brazo = gira(rot(0, desde[1], 0) @ rot(desde[0] - 90, 0, 0) @ rot(0, 180, 0))
    muestra = corre(*d["translation"]) @ gira(rot(gx, 0, 0) @ rot(0, gy, 0) @ rot(0, 0, gz)) @ np.diag([e, e, e, 1]) @ corre(-8, -8, -8)
    return derecho @ corre(-5, 2, 0) @ brazo @ corre(1, 2, -10) @ muestra


def en_bedrock(d):
    """Lo mismo, con el brazo bajado: los huesos de generar_bedrock.en_mano."""
    (gx, gy, gz), (tx, ty, tz), e, c = d["rotation"], d["translation"], d["scale"][0], (0, 8, 0)
    gorro = corre(0, 13, -3) @ gira(rot(-90, 0, 0), c)
    x = corre(tx, ty, tz) @ gira(rot(gx, 0, 0) * e, c)
    return corre(6, -9, 1) @ gorro @ x @ gira(rot(0, gy, 0), c) @ gira(rot(0, 0, gz), c) @ corre(-8, 0, -8)


def angulos(m):
    """De los dos modos de decir el mismo giro, el de números más pequeños."""
    a, b, c = math.atan2(m[2, 1], m[2, 2]), math.asin(max(-1, min(1, -m[2, 0]))), math.atan2(m[1, 0], m[0, 0])
    otro = [(v + 2 * math.pi) % (2 * math.pi) - math.pi for v in (a, 0, c)]
    otro[1] = math.copysign(math.pi, b) - b
    return [math.degrees(v) for v in min((a, b, c), otro, key=lambda q: sum(abs(v) for v in q))]


def mano(clave):
    """@return el giro, el sitio y el tamaño del hueso de la mano derecha mientras se toca"""
    toca, quieto = postura_java(clave)
    brazo, _, _, desde = POSTURAS[clave]
    alza = gira(rot(0, -brazo[1], 0) @ rot(-brazo[0], 0, 0), (5, 22, 0))
    x = np.linalg.inv(alza) @ en_java(toca, desde) @ np.linalg.inv(en_bedrock(quieto))
    e = np.cbrt(np.linalg.det(x[:3, :3]))
    a, b, c = angulos(x[:3, :3] / e)
    centro = np.array([6, 15, 1, 1.0])
    p = (x @ centro - centro)[:3]
    return [round(float(v), 2) for v in (-a, -b, c)], [round(float(v), 2) for v in (-p[0], p[1], p[2])], round(float(e), 4)


def brazo(giro, mece, sube, lado):
    """@param mece lo que sube y baja al compás, en grados; @param sube si los levanta ahora"""
    x, y, z = (str(v) if isinstance(v, str) else str(round(v, 1)) for v in (*giro, 0)[:3])
    x = f"{x} + {1.6 * lado} * math.sin(query.life_time * {mece})" if mece else x
    return [f"({e}) * math.min(query.anim_time / {SUBE}, 1)" if sube else e for e in (x, y, z)]


def animaciones():
    todas = {}
    for clave, (derecha, izquierda, mece, _) in POSTURAS.items():
        gira_, lugar, grande = mano(clave)
        derecha = cabeza(-derecha[0], derecha[1]) if derecha in (BOCA, SILBA) else derecha
        if clave in SUMAN:
            derecha = (derecha[0] + SUJETA, derecha[1])
        if clave == "tambor":
            izquierda = (f"{izquierda[0]:.1f} + {REDOBLE[0]} * math.max(math.sin(query.life_time * {REDOBLE[1]}), -0.4)", izquierda[1])
        for cual, sube in (("alza", True), ("sigue", False)):
            k = f" * math.min(query.anim_time / {SUBE}, 1)" if sube else ""
            huesos = {"rightArm": {"rotation": brazo(derecha, mece, sube, 1)},
                      "rightItem": {"rotation": [f"{v}{k}" for v in gira_], "position": [f"{v}{k}" for v in lugar], "scale": f"1 + {round(grande - 1, 4)}{k}" if sube else grande}}
            if izquierda:
                huesos["leftArm"] = {"rotation": brazo(izquierda, mece, sube, 1)}
            todas[f"animation.calvoscraft.tocar.{clave}.{cual}"] = {"animation_length": DURA, "override_previous_animation": clave not in SUMAN, "blend_weight": "variable.is_first_person ? 0 : 1", "bones": huesos}
    todas["animation.calvoscraft.tocar.baja"] = {"animation_length": 0.05, "bones": {"rightArm": {"rotation": [0, 0, 0]}}}
    return todas


def texto():
    return json.dumps({"format_version": "1.8.0", "animations": animaciones()}, ensure_ascii=False, separators=(",", ":")) + "\n"


def guardar():
    (BEDROCK / "animations/tocar.animation.json").write_text(texto())


if __name__ == "__main__":
    guardar()
