"""Los gestos de Emotecraft que ofrece /gestos, convertidos en animaciones del paquete de Bedrock. Las manda juego/GestosBedrock.java, una sola vez por gesto.

Uso: python3 herramientas/gestos_bedrock.py [emotecraft.jar]   (sin decirlo, el que haya descargado Gradle)

La extensión de Emotecraft para Geyser manda cinco mensajes por tic y persona, y pierde los giros en los que el brazo queda de lado (al saludar, la mano no se mueve). Aquí el movimiento va entero en el
paquete y Bedrock lo hace solo. Los gestos son de Emotecraft y de sus autores (GPL 3): KosmX, APA3EH y los demás que figuran en cada uno.

También los que el servidor le manda hacer a un jugador con «Gestos.hacer(j, "…")», que son nuestros: los de generar_ademanes.py.
"""
import json
import math
import pathlib
import re
import sys
import zipfile

import numpy as np

import generar_ademanes

RAIZ = pathlib.Path(__file__).resolve().parent.parent
DESTINO = RAIZ / "servidor/bedrock/animations/gestos.animation.json"
#: Los de juego/Gestos.java, con el nombre de su archivo.
GESTOS = {
    "saludar": "waving", "aplaudir": "clap", "senalar": "point", "aqui": "here", "verguenza": "palm", "llorar": "crying", "voltereta": "backflip", "perdedor": "take_the_l", "caramell": "caramell_dance",
    "pinguino": "club_penguin_dance", "cosaco": "kazotsky_kick", "pocion": "roblox_potion_dance", "groove": "lets_groove", "twerk": "twerk",
}
#: Dónde tiene Java cada pieza del cuerpo, con la y hacia abajo.
SITIO = {"head": (0, 0, 0), "torso": (0, 0, 0), "body": (0, 0, 0), "rightArm": (-5, 2, 0), "leftArm": (5, 2, 0), "rightLeg": (-1.9, 12, 0.1), "leftLeg": (1.9, 12, 0.1)}
CINTURA = np.array([0, 12, 0.0])
#: Lo que tarda en volver a estar de pie cuando el gesto no lo dice, en tics. Y lo que se puede desviar al quitar claves: grados y píxeles.
VUELVE, GRADOS, PIXELES = 5, 1.0, 0.06
#: Las claves se miran cada medio tic.
PASO = 0.5


# --- Las curvas de Emotecraft -------------------------------------------------------------------------------

def potencia(n):
    return lambda x: x ** n


ENTRAN = {
    "quad": potencia(2), "cubic": potencia(3), "quart": potencia(4), "quint": potencia(5), "sine": lambda x: 1 - math.cos(x * math.pi / 2), "expo": lambda x: 0 if x == 0 else 2 ** (10 * x - 10),
    "circ": lambda x: 1 - math.sqrt(max(0, 1 - x * x)),
}


def curva(nombre):
    n = (nombre or "linear").lower().replace("ease", "")
    if n in ("linear", "none"):
        return lambda x: x
    if n == "constant":
        return lambda x: 0
    for modo in ("inout", "in", "out"):
        if n.startswith(modo):
            f = ENTRAN[n[len(modo):]]
            return {"in": f, "out": lambda x: 1 - f(1 - x), "inout": lambda x: f(2 * x) / 2 if x < .5 else 1 - f(2 - 2 * x) / 2}[modo]
    raise ValueError(nombre)


def giro(x, y, z):
    x, y, z = map(math.radians, (x, y, z))
    c, s = math.cos, math.sin
    return (np.array([[c(z), -s(z), 0], [s(z), c(z), 0], [0, 0, 1]]) @ np.array([[c(y), 0, s(y)], [0, 1, 0], [-s(y), 0, c(y)]]) @ np.array([[1, 0, 0], [0, c(x), -s(x)], [0, s(x), c(x)]]))


class Gesto:
    """Uno de los archivos de Emotecraft. «pose» da, en un tic, el giro (ángulos o matriz) y el desplazamiento de cada hueso de Bedrock."""

    def __init__(self, datos):
        e = datos["emote"]
        self.version, self.fin = datos.get("version", 1), e["endTick"]
        self.vuelve = e.get("returnTick", 0) if str(e.get("isLoop")).lower() == "true" else None
        self.total = self.fin + 1 if self.vuelve is not None else max(e.get("stopTick", 0), self.fin + VUELVE)
        self.claves, self.ultimas = {}, {}
        for m in e["moves"]:
            for pieza, ejes in m.items():
                if not isinstance(ejes, dict):
                    continue
                # En los archivos antiguos, «torso» es la persona entera.
                pieza = "body" if self.version < 3 and pieza == "torso" else pieza
                for eje, v in ejes.items():
                    v = math.degrees(v) if eje in ("pitch", "yaw", "roll") and not e.get("degrees", True) else v
                    self.claves.setdefault((pieza, eje), {})[m["tick"]] = (v, curva(m.get("easing")))
        self.claves = {k: sorted((t, *v) for t, v in q.items()) for k, q in self.claves.items()}

    def valor(self, pieza, eje, t):
        quieto = SITIO[pieza]["xyz".index(eje)] if eje in "xyz" else 0
        k = self.claves.get((pieza, eje))
        if not k:
            return quieto
        if t < k[0][0]:
            a, b = (0, quieto, k[0][2]), k[0]
        elif t < k[-1][0]:
            i = max(i for i, q in enumerate(k) if q[0] <= t)
            a, b = k[i], k[i + 1]
        elif self.vuelve is None:
            a, b = (max(k[-1][0], self.fin), k[-1][1], curva("easeinoutquad")), (self.total, quieto)
        elif k[-1][0] < self.vuelve:
            return k[-1][1]
        else:
            a, b = k[-1], (self.total, self.valor(pieza, eje, self.vuelve))
        if t <= a[0] or b[0] <= a[0]:
            return a[1]
        return a[1] + (b[1] - a[1]) * a[2](min(1, (t - a[0]) / (b[0] - a[0])))

    def pose(self, t):
        v = lambda pieza, *ejes: np.array([self.valor(pieza, e, t) for e in ejes], float)
        todo, hueco = v("body", "pitch", "yaw", "roll"), v("body", "x", "y", "z") * 16
        todo, hueco = todo * (-1, -1, 1), hueco * (-1, -1, 1)
        torso, baja = v("torso", "pitch", "yaw", "roll"), v("torso", "x", "y", "z")
        r, gt, gc = {"waist": (todo, hueco), "body": (torso, baja)}, giro(*torso), giro(*todo)
        for p in ("head", "rightArm", "leftArm", "rightLeg", "leftLeg"):
            g, lugar = v(p, "pitch", "yaw", "roll"), v(p, "x", "y", "z")
            # En Bedrock la cabeza y los brazos van con el torso, y las piernas no van con nada.
            if "Leg" in p:
                r[p] = (gc @ giro(*g) if np.any(todo) else g, gc @ (lugar - CINTURA) + CINTURA + hueco - SITIO[p])
            else:
                r[p] = (gt.T @ giro(*g) if np.any(torso) else g, gt.T @ (lugar - baja) - SITIO[p])
        return {k: (g, d * (1, -1, 1)) for k, (g, d) in r.items()}


class Groove:
    """El único que está en el formato de GeckoLib: «body_control» mueve a la persona entera, y lo demás cuelga de él."""

    def __init__(self, datos):
        a = datos["animations"]["lets_groove"]
        self.largo, self.vuelve = a["animation_length"] * 20, 0
        self.total = self.largo
        self.canales = {(h, c): [self.canal(a["bones"][h][c], i) for i in range(3)] for h in ("body_control", "head", "left_arm", "right_arm", "left_leg", "right_leg") for c in ("rotation", "position")}

    @staticmethod
    def canal(claves, i):
        return sorted((float(t), float(q["vector"][i]), q.get("easingArgs" + "XYZ"[i], q.get("easingArgs")) or [0] * 4) for t, q in claves.items() if q["vector"][i] != "pal.disabled")

    @staticmethod
    def valor(c, t):
        for a, b in zip(c, c[1:]):
            if a[0] <= t <= b[0]:
                d = b[0] - a[0]
                x, y = (0, min(d, max(0, a[2][3])), max(0, min(d, d + b[2][1])), d), (a[1], a[1] + a[2][2], b[1] + b[2][0], b[1])
                en = lambda p, u: (1 - u) ** 3 * p[0] + 3 * (1 - u) ** 2 * u * p[1] + 3 * (1 - u) * u * u * p[2] + u ** 3 * p[3]
                lo, hi = 0, 1
                for _ in range(30):
                    u = (lo + hi) / 2
                    lo, hi = (u, hi) if en(x, u) < t - a[0] else (lo, u)
                return en(y, u)
        return c[0][1] if t < c[0][0] else c[-1][1]

    def pose(self, t):
        v = lambda h, c: np.array([self.valor(q, t / 20 % self.largo) for q in self.canales[h, c]])
        todo, hueco = v("body_control", "rotation"), v("body_control", "position") * (1, -1, 1)
        r = {"waist": (todo, hueco), **{p: (v(h, "rotation"), v(h, "position") * (1, -1, 1)) for h, p in (("head", "head"), ("left_arm", "leftArm"), ("right_arm", "rightArm"))}}
        for h, p in (("left_leg", "leftLeg"), ("right_leg", "rightLeg")):
            sitio = np.array([SITIO[p][0], 12, 0])
            r[p] = (giro(*todo) @ giro(*v(h, "rotation")), giro(*todo) @ (sitio + v(h, "position") * (1, -1, 1) - CINTURA) + CINTURA + hueco - sitio)
        return {k: (g, d * (1, -1, 1)) for k, (g, d) in r.items()}


# --- De poses a claves --------------------------------------------------------------------------------------

def angulos(m, antes):
    """Los tres ángulos de una matriz, los que quedan más cerca de los anteriores: así el hueso no da vueltas de más entre dos claves."""
    if abs(m[2, 0]) > .9999:
        # De lado, los otros dos giran sobre el mismo eje: se deja uno como estaba.
        y, x = -90 * np.sign(m[2, 0]), antes[0]
        q = m @ giro(x, y, 0).T
        opciones = [(x, y, math.degrees(math.atan2(q[1, 0], q[0, 0])))]
    else:
        x, y, z = math.degrees(math.atan2(m[2, 1], m[2, 2])), math.degrees(math.asin(max(-1, min(1, -m[2, 0])))), math.degrees(math.atan2(m[1, 0], m[0, 0]))
        opciones = [(x, y, z), (x + 180, 180 - y, z + 180)]
    opciones = [np.array([a + 360 * round((b - a) / 360) for a, b in zip(o, antes)]) for o in opciones]
    return min(opciones, key=lambda o: np.abs(o - antes).sum())


def sencilla(puntos, margen):
    """Quita las claves que sobran: las que salen solas al ir en línea recta entre las de al lado."""
    ts, vs = np.array([p[0] for p in puntos]), np.array([p[1] for p in puntos])
    quedan, pila = {0, len(ts) - 1}, [(0, len(ts) - 1)]
    while pila:
        a, b = pila.pop()
        if b - a < 2:
            continue
        recta = vs[a] + (vs[b] - vs[a]) * ((ts[a:b + 1] - ts[a]) / (ts[b] - ts[a]))[:, None]
        lejos = np.abs(recta - vs[a:b + 1]).max(1)
        i = int(lejos.argmax())
        if lejos[i] > margen:
            quedan.add(a + i)
            pila += [(a, a + i), (a + i, b)]
    return [(ts[i], vs[i]) for i in sorted(quedan)]


def limpio(x, decimales=2):
    x = round(float(x), decimales)
    return int(x) if x == int(x) else x


def animacion(g):
    tics = sorted({*np.arange(0, g.total, PASO), g.total})
    poses, huesos = [g.pose(t) for t in tics], {}
    for h in poses[0]:
        antes, giros = np.zeros(3), []
        for p in poses:
            antes = angulos(p[h][0], antes) if p[h][0].ndim == 2 else p[h][0]
            giros.append(antes)
        for canal, serie, margen in (("rotation", giros, GRADOS), ("position", [p[h][1] for p in poses], PIXELES)):
            if np.abs(np.array(serie)).max() > margen:
                claves = sencilla(list(zip(tics, serie)), margen)
                huesos.setdefault(h, {})[canal] = [limpio(x) for x in claves[0][1]] if len(claves) == 2 and np.abs(claves[0][1] - claves[1][1]).max() < margen else {str(limpio(t / 20, 4)) if t else "0": [limpio(x) for x in v] for t, v in claves}
    largo = limpio(g.total / 20, 4)
    a = {"animation_length": largo, "override_previous_animation": True, "blend_weight": "variable.is_first_person ? 0 : 1", "bones": huesos}
    if g.vuelve is not None:
        # Primero se coloca y después repite solo el baile. El largo de más es para que nunca llegue al final: a la primera vuelta completa, Bedrock lo daría por terminado.
        a["loop"], a["animation_length"] = True, largo + 10
        a["anim_time_update"] = f"query.anim_time + query.delta_time - (query.anim_time >= {largo} ? {limpio((g.total - g.vuelve) / 20, 4)} : 0)"
    return a


def emotecraft():
    if len(sys.argv) > 1:
        return sys.argv[1]
    version = next(l.split("=")[1].strip() for l in (RAIZ / "mod/gradle.properties").read_text().splitlines() if l.startswith("emotecraft_version"))
    return next((pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1/maven.modrinth/emotecraft" / version).glob("*/*.jar"))


def de_cuerpo():
    """Los de generar_ademanes.py que hace un jugador. Se suman a lo que esté haciendo, como en Java: quien va andando sigue moviendo las piernas."""
    fuentes = (f.read_text() for f in (RAIZ / "mod/src/main/java").rglob("*.java"))
    suyos, huesos = {n for f in fuentes for n in re.findall(r'Gestos\.hacer\(\w+, "(\w+)"\)', f)}, {"cintura": "waist", "raiz": "root"}
    todos = generar_ademanes.bedrock(0, 0)[0] if suyos else {}
    return {f"animation.calvoscraft.cuerpo.{n}": {**todos[f"a_{n}"], "blend_weight": "variable.is_first_person ? 0 : 1", "bones": {huesos.get(h, h): v for h, v in todos[f"a_{n}"]["bones"].items()}} for n in sorted(suyos)}


def animaciones():
    todas = de_cuerpo()
    with zipfile.ZipFile(emotecraft()) as z:
        for clave, archivo in GESTOS.items():
            datos = json.loads(z.read(f"assets/emotecraft/emotes/{archivo}.json"))
            todas[f"animation.calvoscraft.gesto.{clave}"] = animacion(Groove(datos) if "animations" in datos else Gesto(datos))
    todas["animation.calvoscraft.gesto.fin"] = {"animation_length": 0.05, "bones": {"rightArm": {"rotation": [0, 0, 0]}}}
    return todas


if __name__ == "__main__":
    a = animaciones()
    DESTINO.write_text(json.dumps({"format_version": "1.8.0", "animations": a}, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"{len(GESTOS)} gestos del menú y {len(a) - 1 - len(GESTOS)} del servidor, {DESTINO.stat().st_size // 1024} KB")
