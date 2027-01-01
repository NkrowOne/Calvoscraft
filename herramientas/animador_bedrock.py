"""Las criaturas de animador.py en el paquete de Bedrock: la misma figura, con los mismos gestos, marchas, ondas, muelles y mirada.

    from animador_bedrock import exportar
    exportar(figura, "esbirro_alcaide")            # después de figura.guardar() y de escribir sus modelos

El servidor solo cambia tres propiedades de la entidad: `gesto` (0, nada; si no, el doble del número del gesto más uno, y uno más cada dos veces, para que empiece de nuevo aunque sea el mismo),
`ritmo` (1, a su velocidad) y, si tiene gestos que se suman, `golpe` (de 0 a 3, el siguiente cada vez). Los valores graduados, cada uno con su nombre. Lo demás lo calcula el juego de cada uno con lo que se mueve la entidad.

Cada articulación son hasta tres huesos, uno por giro, porque Bedrock los aplica en otro orden. Sus luces no interpolan entre una cara y otra: la diferencia va pintada.
"""
import json
import math

import numpy as np

from animador import _aligera
from liso import NORMAL, girar
from modelador import RES

#: Lo que puede separarse una línea guardada de la de verdad: grados, píxeles y tamaño.
TOLERANCIA = (0.5, 0.5, 0.5, 0.06, 0.06, 0.06, 0.006)
#: Lo que tarda en pasar de un gesto a otro.
MEZCLA = 0.14
#: El giro de cada canal, en el orden en que se aplican desde fuera: canal, eje en Bedrock y signo.
EJES = ((1, 1, -1), (0, 0, -1), (2, 2, 1))


def _n(v, d=3):
    v = round(float(v), d)
    return int(v) if v == int(v) else v


def _momento(t):
    s = f"{float(t):.4f}".rstrip("0")
    return s + "0" if s[-1] == "." else s


def _luz(y):
    """Lo que ilumina Bedrock a una cara según lo que mira hacia arriba, sin contar hacia dónde está vuelta la criatura."""
    return 0.725 + 0.275 * y


# --- La figura -------------------------------------------------------------------------------------------------------------
def _caras(modelo, mira):
    """Las caras de un modelo: (cubo sin dibujo, cara, recorte, si brilla). @param mira cómo está puesta la pieza en reposo"""
    from PIL import Image

    d = json.loads((RES / f"models/item/{modelo}.json").read_text())
    dibujos = {k: np.asarray(Image.open(RES / f"textures/{v.split(':')[1]}.png").convert("RGBA")) for k, v in d["textures"].items()}
    rumbos = RES / f"rumbos/item/{modelo}.bin"
    rumbos = np.frombuffer(rumbos.read_bytes(), np.int8).reshape(-1, 2, 2, 3) / 127 if rumbos.exists() else None
    for i, e in enumerate(d["elements"]):
        R = girar(e["rotation"]) if "rotation" in e else np.eye(3)
        for cara, c in e["faces"].items():
            im = dibujos[c["texture"][1:]]
            alto, ancho = im.shape[:2]
            x0, y0, x1, y1 = (round(v * k / 16) for v, k in zip(c["uv"], (ancho, alto, ancho, alto)))
            q = im[y0:y1, x0:x1]
            if rumbos is not None and not e.get("light_emission"):
                # La luz que le tocaría a cada punto, entre la que le va a dar el juego a la cara entera.
                n = mira @ R @ NORMAL[cara]
                h, w = q.shape[:2]
                v, u = (np.arange(h) + 0.5) / h, (np.arange(w) + 0.5) / w
                s = (rumbos[i] @ mira.T)[..., 1]
                s = (1 - v)[:, None] * (s[0, 0] * (1 - u) + s[0, 1] * u) + v[:, None] * (s[1, 0] * (1 - u) + s[1, 1] * u)
                q = np.dstack((np.clip(q[..., :3] * np.clip(_luz(s) / _luz(n[1]), 0.8, 1.25)[..., None], 0, 255).round().astype(np.uint8), q[..., 3]))
            yield e, cara, q, bool(e.get("light_emission"))


def _empaqueta(recortes):
    """Todos los dibujos en uno. Devuelve la imagen y dónde cae cada uno, con un punto de margen repetido para que no asome el de al lado."""
    from PIL import Image

    distintos = {}
    claves = [(q.shape[:2], q.tobytes()) for q in recortes]
    for k, q in zip(claves, recortes):
        distintos.setdefault(k, q)
    orden, mejor = sorted(distintos, key=lambda k: (-k[0][0], -k[0][1])), None
    for w in (16, 32, 64, 128, 256, 512, 1024):
        sitios, x, y, fila = {}, 0, 0, 0
        if max(k[0][1] for k in orden) + 2 > w:
            continue
        for k in orden:
            h, l = k[0][0] + 2, k[0][1] + 2
            if x + l > w:
                x, y, fila = 0, y + fila, 0
            sitios[k] = (x + 1, y + 1)
            x, fila = x + l, max(fila, h)
        alto = -(-(y + fila) // 16) * 16
        if max(w, alto) <= 4 * min(w, alto) and (mejor is None or w * alto < mejor[0] * mejor[1]):
            mejor = w, alto, sitios
    w, alto, sitios = mejor
    im = np.zeros((alto, w, 4), np.uint8)
    for k, (x, y) in sitios.items():
        im[y - 1:y + k[0][0] + 1, x - 1:x + k[0][1] + 1] = np.pad(distintos[k], ((1, 1), (1, 1), (0, 0)), mode="edge")
    return Image.fromarray(im), [sitios[k] for k in claves]


def _cubo(e, cara, recorte, sitio, escala, lugar):
    a, b = ([(v - 8) * escala for v in e[q]] for q in ("from", "to"))
    c = {"origin": [_n(lugar[0] - b[0]), _n(lugar[1] + a[1]), _n(lugar[2] + a[2])], "size": [_n(b[i] - a[i]) for i in range(3)]}
    g = e.get("rotation")
    if g:
        v = {g["axis"]: g["angle"]} if "axis" in g else g
        o = [(x - 8) * escala for x in g["origin"]]
        c["pivot"] = [_n(lugar[0] - o[0]), _n(lugar[1] + o[1]), _n(lugar[2] + o[2])]
        c["rotation"] = [_n(-v.get("x", 0)), _n(-v.get("y", 0)), _n(v.get("z", 0))]
    (x, y), (h, w) = sitio, recorte.shape[:2]
    # Las de arriba y abajo van giradas media vuelta.
    c["uv"] = {cara: {"uv": [x + w, y + h], "uv_size": [-w, -h]} if cara in ("up", "down") else {"uv": [x, y], "uv_size": [w, h]}}
    return c


# --- Los movimientos -------------------------------------------------------------------------------------------------------
class _Huesos:
    """Qué huesos de Bedrock hacen falta para cada uno de los nuestros, según los canales que usa."""

    def __init__(self, d):
        self.d = d
        usa = [set() for _ in d["huesos"]]
        for l in [*(g["pistas"] for g in d["gestos"].values()), *(m["pistas"] for m in d["marchas"]), *d["valores"].values()]:
            for h, c, _, _ in l:
                usa[h].add(c)
        for q in (*d["ondas"], *d["muelles"]):
            usa[q["hueso"]].add(q["canal"])
        for q in d["mirada"]:
            usa[q["hueso"]] |= {0, 1}
        for h, u in zip(d["huesos"], usa):
            u |= {c for c in range(3) if h["reposo"][c]}
        self.usa = usa
        self.giros = [[e for e in EJES if e[0] in u] for u in usa]

    def nombres(self, i):
        """De fuera adentro. El último lleva el nombre de verdad: de él cuelga lo demás."""
        n, g = self.d["huesos"][i]["nombre"], self.giros[i]
        return [f"{n}_{'xyz'[c]}" for c, _, _ in g[:-1]] + [n]

    def de(self, i, canal):
        """El hueso que lleva ese canal."""
        n = self.nombres(i)
        return n[0] if 3 <= canal < 6 else n[-1] if canal == 6 else n[[c for c, _, _ in self.giros[i]].index(canal)]

    def puestos(self, escala):
        """Los huesos de la geometría, sin cubos, y dónde cae cada articulación."""
        salen, sitios = [{"name": "todo", "pivot": [0, 0, 0]}], []
        for i, h in enumerate(self.d["huesos"]):
            o = np.array(h["eje"]) * escala + (sitios[h["de"]] if h["de"] >= 0 else 0)
            sitios.append(o)
            de = self.nombres(h["de"])[-1] if h["de"] >= 0 else "todo"
            for n, g in zip(self.nombres(i), self.giros[i] or [None]):
                b = {"name": n, "parent": de, "pivot": [_n(-o[0]), _n(o[1]), _n(o[2])]}
                if g and h["reposo"][g[0]]:
                    b["rotation"] = [_n(g[2] * h["reposo"][g[0]]) if k == g[1] else 0 for k in range(3)]
                salen.append(b)
                de = n
        return salen, sitios


def _pistas(hs, pistas, escala):
    """Las claves de un gesto o de una marcha, por hueso de Bedrock."""
    salen, sitios = {}, {}
    for h, c, T, V in pistas:
        T, V = np.array(T, float), np.array(V, float)
        k = _aligera(T, V, TOLERANCIA[c])
        T, V = T[k], V[k]
        if 3 <= c < 6:
            sitios.setdefault(h, {})[c - 3] = T, V * escala * (-1 if c == 3 else 1)
        elif c == 6:
            salen.setdefault(hs.de(h, c), {})["scale"] = {_momento(t): [_n(1 + v, 4)] * 3 for t, v in zip(T, V)}
        else:
            _, eje, signo = next(e for e in EJES if e[0] == c)
            salen.setdefault(hs.de(h, c), {})["rotation"] = {_momento(t): [_n(signo * v, 2) if i == eje else 0 for i in range(3)] for t, v in zip(T, V)}
    for h, q in sitios.items():
        T = sorted({float(t) for t, _ in q.values() for t in t})
        salen.setdefault(hs.de(h, 3), {})["position"] = {_momento(t): [_n(np.interp(t, *q[i]), 2) if i in q else 0 for i in range(3)] for t in T}
    return salen


def _suma(l):
    return " + ".join(l).replace("+ -", "- ") or "0"


def _siempre(hs, d):
    """Ondas, muelles, mirada y valores: lo que no es una lista de claves."""
    partes = {}
    for o in d["ondas"]:
        p = {"siempre": "", "quieto": " * (1 - v.anda)", "anda": " * v.anda"}.get(o["cuando"], f" * v.{o['cuando']}")
        partes.setdefault((o["hueso"], o["canal"]), []).append(f"{_n(o['amplitud'])} * v.c_ondas{p} * math.sin(v.t * {_n(360 * o['hz'])} + {_n(360 * o['fase'])})")
    for i, q in enumerate(d["muelles"]):
        partes.setdefault((q["hueso"], q["canal"]), []).append(f"v.s{i}")
    for q in d["mirada"]:
        # El juego ya los da con el signo de Bedrock: aquí se pone el nuestro, como en lo demás.
        for c, que in ((0, "x"), (1, "y")):
            partes.setdefault((q["hueso"], c), []).append(f"-v.c_mira * math.clamp(v.mira_{que} * {_n(q['parte'])}, {-q['tope'][c]}, {q['tope'][c]})")
    salen = {}
    for (h, c), l in partes.items():
        b = salen.setdefault(hs.de(h, c), {})
        if c == 6:
            b["scale"] = [f"1 + {_suma(l)}"] * 3
        elif c >= 3:
            e = _suma(l)
            b.setdefault("position", [0, 0, 0])[c - 3] = f"{_n(d['escala'] * (-1 if c == 3 else 1))} * ({e})"
        else:
            _, eje, signo = next(e for e in EJES if e[0] == c)
            b["rotation"] = [(f"-({_suma(l)})" if signo < 0 else _suma(l)) if k == eje else 0 for k in range(3)]
    return salen


def _guion(d):
    """Lo que calcula el juego en cada fotograma, con las mismas cuentas que Esqueletos.java y Esqueleto.Viva."""
    gestos = list(d["gestos"].values())
    cuando = lambda campo, sin, con: _suma([f"(v.g == 0) * {_n(sin - con)}"] * (sin != con) + [f"(v.g == {k + 1}) * {_n(g[campo] - con)}" for k, g in enumerate(gestos) if not g["suma"] and abs(g[campo] - con) > 1e-3] + [f"{_n(con)}"])
    va = lambda eje, n: f"math.clamp((q.position({eje}) - v.{n}) / math.max(v.d, 0.001), -25, 25)"
    l = ["v.d = math.min(q.delta_time, 0.1);", "v.t = v.t + v.d;",
         "v.q = q.property('calvoscraft:gesto');", "v.g = math.floor(v.q / 2);", "v.ritmo = q.property('calvoscraft:ritmo') > 0 ? q.property('calvoscraft:ritmo') : 1;",
         # Cuánto se mueve y hacia dónde, de lo que cambia su sitio. Si el juego no lo diera, su velocidad, hacia delante.
         "v.k = 1 - math.exp(-14 * v.d);", "v.y = q.body_y_rotation;",
         f"v.vx = v.vx + ({va(0, 'x0')} - v.vx) * v.k;", f"v.vz = v.vz + ({va(2, 'z0')} - v.vz) * v.k;", f"v.sube = v.sube + ({va(1, 'y0')} - v.sube) * v.k;",
         "v.x0 = q.position(0);", "v.y0 = q.position(1);", "v.z0 = q.position(2);",
         "v.frente = v.vz * math.cos(v.y) - v.vx * math.sin(v.y);", "v.lado = v.vx * math.cos(v.y) + v.vz * math.sin(v.y);",
         "v.frente = math.abs(v.vx) + math.abs(v.vz) > 0.01 ? v.frente : q.ground_speed;",
         "v.gira = v.gira + (-math.min_angle(v.y - v.antes) / math.max(v.d, 0.001) - v.gira) * v.k;", "v.antes = v.y;",
         "v.k = 1 - math.exp(-7 * v.d);", "v.mira_x = v.mira_x + (q.target_x_rotation - v.mira_x) * v.k;", "v.mira_y = v.mira_y + (q.target_y_rotation - v.mira_y) * v.k;"]
    nacen = ["d", "t", "q", "g", "k", "y", "vx", "vz", "frente", "lado", "gira", "sube", "mira_x", "mira_y", "anda", "c_anda"]
    total = []
    for r, v in (("frente", "v.frente"), ("lado", "v.lado"), ("giro", "v.gira")):
        ms = sorted((i for i, m in enumerate(d["marchas"]) if m["rumbo"] == r), key=lambda i: d["marchas"][i]["velocidad"])
        if not ms:
            continue
        q = [d["marchas"][i] for i in ms]
        l.append(f"v.a = math.abs({v});")
        for j, i in enumerate(ms):
            sube = f"math.clamp(v.a / {_n(q[0]['velocidad'] * 0.4)}, 0, 1)" if j == 0 else f"math.clamp((v.a - {_n(q[j - 1]['velocidad'])}) / {_n(q[j]['velocidad'] - q[j - 1]['velocidad'])}, 0, 1)"
            baja = f" - math.clamp((v.a - {_n(q[j]['velocidad'])}) / {_n(q[j + 1]['velocidad'] - q[j]['velocidad'])}, 0, 1)" if j + 1 < len(q) else ""
            l.append(f"v.w{i} = {sube}{baja};")
        zancada = _n(q[0]["zancada"]) if len(q) == 1 else f"(v.a > 0.001 ? ({_suma([f'v.w{i} * ' + str(_n(m['zancada'])) for i, m in zip(ms, q)])}) / ({_suma([f'v.w{i}' for i in ms])}) : {_n(q[0]['zancada'])})"
        l += [f"v.f_{r} = v.f_{r} + {v} * v.d / {zancada};", f"v.f_{r} = v.f_{r} - math.floor(v.f_{r});"]
        nacen += [f"f_{r}", *(f"w{i}" for i in ms), *(f"p{i}" for i in ms)]
        total += ms
    if total:
        l += ["v.k = 1 - math.exp(-9 * v.d);", f"v.a = math.max(1, {_suma([f'v.w{i}' for i in total])});"]
        l += [f"v.p{i} = v.p{i} + (v.w{i} / v.a - v.p{i}) * v.k;" for i in total]
        l.append(f"v.anda = math.min(1, {_suma([f'v.p{i}' for i in total])});")
        nacen.append("a")
    for i, m in enumerate(d["marchas"]):
        if m["rumbo"] == "quieto":
            l += [f"v.f_quieto = v.f_quieto + v.d / {_n(m['zancada'])};", "v.f_quieto = v.f_quieto - math.floor(v.f_quieto);"]
            nacen.append("f_quieto")
    l += ["v.k = 1 - math.exp(-22 * v.d);"] + [f"v.c_{n} = v.c_{n} + ({cuando(campo, 1, con)} - v.c_{n}) * v.k;" for n, campo, con in (("anda", "anda", 0), ("ondas", "ondas", 1), ("mira", "mirada", 1))]
    for i, q in enumerate(d["muelles"]):
        va = _suma([f"{_n(q[c] / k, 4)} * v.{v}" for c, v, k in (("frente", "frente", 1), ("lado", "lado", 1), ("giro", "gira", 100), ("sube", "sube", 1)) if q[c]])
        l += [f"v.r{i} = v.r{i} + ({_n(q['fuerza'])} * (math.clamp({va}, {-q['tope']}, {q['tope']}) - v.s{i}) - {_n(q['freno'])} * v.r{i}) * math.min(v.d, 0.05);", f"v.s{i} = v.s{i} + v.r{i} * math.min(v.d, 0.05);"]
        nacen += [f"r{i}", f"s{i}"]
    for n in d["valores"]:
        l.append(f"v.{n} = q.property('calvoscraft:{n}');")
        nacen.append(n)
    if any(g["suma"] for g in gestos):
        l.append("v.golpe = q.property('calvoscraft:golpe');")
        nacen.append("golpe")
    return [f"v.{n} = 0;" for n in dict.fromkeys(nacen)] + ["v.ritmo = 1;", "v.c_ondas = 1;", "v.c_mira = 1;", "v.antes = q.body_y_rotation;", "v.x0 = q.position(0);", "v.y0 = q.position(1);", "v.z0 = q.position(2);"], l


def _mando(nombre, estados, variable, mezcla):
    """Pasa de un estado a otro según lo que valga esa variable. Empieza sin hacer nada. @param estados valor -> lo que se ve. Sin el 0, con él vuelve a no hacer nada"""
    van = {k: f"e{k}" for k in estados} | ({} if 0 in estados else {0: "nada"})
    s = {n: {**({"animations": [a]} if a else {}), "transitions": [{m: f"{variable} == {k}"} for k, m in van.items() if m != n and (a or k)], "blend_transition": mezcla, "blend_via_shortest_path": True}
         for n, a in (("nada", None), *((van[k], a) for k, a in estados.items()))}
    return {f"controller.animation.calvoscraft.{nombre}": {"initial_state": "nada", "states": s}}


def _hueco(f):
    """Lo que llega a ocupar en todos sus gestos: ancho, alto y altura del centro, en bloques. Si se queda corto, desaparece al mirar hacia otro lado aunque se siga viendo un trozo."""
    from animador import Viva

    cajas = {}
    for p in f.datos()["piezas"]:
        q = []
        for e in json.loads((RES / f"models/item/{p['modelo']}.json").read_text())["elements"]:
            e0, e1, g = np.array(e["from"]), np.array(e["to"]), e.get("rotation")
            l = np.array([[(e0, e1)[i][0], (e0, e1)[j][1], (e0, e1)[k][2]] for i in (0, 1) for j in (0, 1) for k in (0, 1)])
            q.append((l - g["origin"]) @ girar(g).T + g["origin"] if g else l)
        a, b = np.concatenate(q).min(0) - 8, np.concatenate(q).max(0) - 8
        cajas[p["modelo"]] = np.array([[(a, b)[i][0], (a, b)[j][1], (a, b)[k][2], 1] for i in (0, 1) for j in (0, 1) for k in (0, 1)])
    puntos = []
    for n, g in f.datos()["gestos"].items():
        v = Viva(f)
        v.toca(n)
        for _ in range(max(1, round(g["dura"] * 15))):
            v.avanza(1 / 15)
            puntos += [(cajas[m] @ t.T)[:, :3] for m, t in v.piezas()]
    q = np.concatenate(puntos) * f.escala / 16
    ancho, bajo, alto = np.hypot(q[:, 0], q[:, 2]).max() * 2, min(0, q[:, 1].min()), q[:, 1].max()
    return [_n(ancho + 0.4, 1), _n(alto - bajo + 0.4, 1), _n((alto + bajo) / 2, 2)]


def exportar(f, nombre):
    """@param nombre el de la entidad, sin «calvoscraft:»"""
    from generar_bedrock import BEDROCK, entidad, geometria, guardar, luce

    d = f.datos()
    hs, s = _Huesos(d), d["escala"]
    huesos, sitios = hs.puestos(s)
    reposo, hueco = f.poner(), _hueco(f)
    caras = []
    for p in d["piezas"]:
        h = d["huesos"][p["hueso"]]["nombre"]
        lugar = (sitios[p["hueso"]] + np.array(p["centro"]) * s) * (-1, 1, 1)
        caras += [(h, e, cara, q, luz, lugar) for e, cara, q, luz in _caras(p["modelo"], reposo[h][1])]
    formas = {}
    for capa, brilla in (("entera", False), ("luces", True)):
        l = [c for c in caras if c[4] == brilla]
        if not l:
            continue
        im, donde = _empaqueta([c[3] for c in l])
        suyos = [dict(h) for h in huesos]
        por = {h["name"]: h for h in suyos}
        for (h, e, cara, q, _, lugar), sitio in zip(l, donde):
            por[h].setdefault("cubes", []).append(_cubo(e, cara, q, sitio, s, lugar))
        dibujo = BEDROCK / f"textures/entity/{nombre}/{capa}.png"
        guardar(dibujo, im)
        if brilla:
            luce(dibujo)
        formas[capa] = geometria(f"{nombre}.{capa}", im.width, im.height, suyos, hueco)
    guardar(BEDROCK / f"models/entity/{nombre}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": list(formas.values())})

    animaciones, peso = {}, []
    for n, g in d["gestos"].items():
        animaciones[n] = {"loop": True if g["bucle"] else "hold_on_last_frame", "animation_length": _n(g["dura"]), **({} if g["suma"] else {"anim_time_update": "q.anim_time + q.delta_time * v.ritmo"}), "bones": _pistas(hs, g["pistas"], s)}
    for i, m in enumerate(d["marchas"]):
        animaciones[f"marcha_{i}"] = {"loop": True, "animation_length": 1, "anim_time_update": f"v.f_{m['rumbo']}", "bones": _pistas(hs, m["pistas"], s)}
        peso.append({f"marcha_{i}": f"v.c_anda * (1 - v.anda)" if m["rumbo"] == "quieto" else f"v.c_anda * v.p{i}"})
    for n, pistas in d["valores"].items():
        animaciones[f"valor_{n}"] = {"loop": True, "animation_length": 1, "anim_time_update": f"math.min(v.{n}, 0.999)", "bones": _pistas(hs, pistas, s)}
        peso.append(f"valor_{n}")
    siempre = _siempre(hs, d)
    if siempre:
        animaciones["siempre"] = {"loop": True, "bones": siempre}
        peso.append("siempre")
    estados, suman = {}, [n for n, g in d["gestos"].items() if g["suma"]]
    for k, (n, g) in enumerate(d["gestos"].items()):
        if not g["suma"]:
            estados |= {2 * (k + 1): n, 2 * (k + 1) + 1: n}
    mandos = _mando(f"{nombre}.gestos", estados, "v.q", MEZCLA)
    peso.append("gestos")
    if suman:
        # Cada vez que cambia el número, otra vez desde el principio.
        mandos |= _mando(f"{nombre}.sumas", {k: suman[0] for k in range(4)}, "v.golpe", 0.04)
        peso.append("sumas")
    guardar(BEDROCK / f"animation_controllers/{nombre}.animation_controllers.json", {"format_version": "1.10.0", "animation_controllers": mandos})
    nacen, antes = _guion(d)
    pinta = lambda c: {"geometry": f"Geometry.{c}", "materials": [{"*": "Material.default"}], "textures": [f"Texture.{c}"], **({"ignore_lighting": True} if c == "luces" else {})}
    entidad(nombre, list(formas), list(formas), {c: pinta(c) for c in formas}, animaciones=animaciones, mandos=["gestos"] + ["sumas"] * bool(suman),
            scripts={"initialize": nacen, "pre_animation": antes, "animate": peso})
    print(f"{nombre} en Bedrock: {len(caras)} caras, {len(huesos)} huesos, ocupa {hueco}")
