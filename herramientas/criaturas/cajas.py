"""Criaturas de cajas, como las de Minecraft: cada hueso lleva unas cuantas, con su dibujo. Se montan y se mueven igual que las de molde.py y las de bloques.py.

No llevan la luz pintada: cada cara mira hacia donde mira, y el juego las alumbra como a cualquier animal.
"""
import json
import math

import numpy as np
from PIL import Image

from animador import _llega, _numeros
from criaturas.bloques import LADOS
from criaturas.del_juego import Recorte
from escultor import giro
from liso import vueltas
from modelador import RES


def justo(im):
    """El mismo dibujo con los puntos imprescindibles: si está ampliado, sin ampliar."""
    a = np.asarray(im.convert("RGBA") if isinstance(im, Image.Image) else im).astype(np.uint8)
    for n in (8, 4, 2):
        if a.shape[0] % n == 0 and a.shape[1] % n == 0:
            b = a[::n, ::n]
            if (np.repeat(np.repeat(b, n, 0), n, 1) == a).all():
                return b
    return a


def _puntos(im):
    return im.puntos if isinstance(im, Recorte) else im


class Trozo:
    """Lo que lleva un hueso: sus cajas, medidas desde el centro del modelo. Cada una, con sus dibujos: propios o del juego."""

    def __init__(self):
        self.cajas, self._caras = [], None

    def hojas(self):
        """Los dibujos del juego que cita."""
        return list(dict.fromkeys(im.hoja for *_, dibujos, _ in self.cajas for im in dibujos.values() if isinstance(im, Recorte)))

    @property
    def caras(self):
        """Para la vista previa y para cruces.py."""
        if self._caras is None:
            self._caras = []
            for a, b, dibujos, g in self.cajas:
                c, medio, R = (a + b) / 2, (b - a) / 2, np.eye(3) if g is None else giro(*g)
                for lado, im in dibujos.items():
                    n, u, v = (np.array(q, float) for q in LADOS[lado])
                    self._caras.append(dict(c=c + R @ (n * medio), u=R @ u, v=R @ v, ancho=2 * abs(u) @ medio, alto=2 * abs(v) @ medio, im=_puntos(im).astype(float), luz=False, hacia=np.tile(R @ n, (2, 2, 1))))
        return self._caras

    def escribir(self, ruta, *_, **__):
        """Como Liso.escribir(): su modelo y, si no es todo del juego, su dibujo. Devuelve cuántas caras y los puntos de dibujo."""
        distintos, hojas = {}, self.hojas()
        for *_, dibujos, _ in self.cajas:
            for im in dibujos.values():
                if not isinstance(im, Recorte):
                    distintos.setdefault((im.shape, im.tobytes()), im)
        orden, mejor = sorted(distintos, key=lambda q: (-q[0][0], -q[0][1])), None if distintos else (0, 0, {})
        for w in (16, 32, 64, 128, 256, 512) if distintos else ():
            sitios, x, y, fila = {}, 0, 0, 0
            if max(q[0][1] for q in orden) + 2 > w:
                continue
            for q in orden:
                h, l = q[0][0] + 2, q[0][1] + 2
                if x + l > w:
                    x, y, fila = 0, y + fila, 0
                sitios[q] = (x + 1, y + 1)
                x, fila = x + l, max(fila, h)
            alto = next(v for v in (16, 32, 48, 64, 96, 128, 192, 256, 384, 512) if v >= y + fila)
            if mejor is None or w * alto < mejor[0] * mejor[1]:
                mejor = w, alto, sitios
        w, alto, sitios = mejor
        hoja = np.zeros((alto, w, 4), np.uint8)
        for q, (x, y) in sitios.items():  # con un punto de margen, para que no asome el de al lado
            hoja[y - 1:y + q[0][0] + 1, x - 1:x + q[0][1] + 1] = np.pad(distintos[q], ((1, 1), (1, 1), (0, 0)), mode="edge")
        l, cuantas = [], 0
        for a, b, dibujos, g in self.cajas:
            e = {"from": [round(float(v) + 8, 3) for v in a], "to": [round(float(v) + 8, 3) for v in b]}
            if min(e["from"]) < -16 or max(e["to"]) > 32:
                raise ValueError(f"{ruta} se sale de lo que admite el juego, de -16 a 32: {e}")
            if g is not None:
                e["rotation"] = {"origin": [round(float(v) + 8, 3) for v in (a + b) / 2], **vueltas(giro(*g))}
            e["faces"] = {}
            for lado, im in dibujos.items():
                if isinstance(im, Recorte):
                    e["faces"][lado] = {"uv": [round(v, 5) for v in im.uv()], "texture": f"#{'abcd'[hojas.index(im.hoja)]}"}
                else:
                    (x, y), (h, k) = sitios[im.shape, im.tobytes()], im.shape[:2]
                    e["faces"][lado] = {"uv": [round(v, 5) for v in (x * 16 / w, y * 16 / alto, (x + k) * 16 / w, (y + h) * 16 / alto)], "texture": "#t"}
                cuantas += 1
            l.append(e)
        usa = {"abcd"[i]: h.java for i, h in enumerate(hojas)}
        f = RES / f"textures/item/{ruta}.png"
        if distintos:
            usa = {"t": f"calvoscraft:item/{ruta}", **usa}
            f.parent.mkdir(parents=True, exist_ok=True)
            Image.fromarray(hoja).save(f, optimize=True)
        for carpeta, dato in (("models/item", {"textures": {**usa, "particle": next(iter(usa.values()))}, "elements": l}), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}})):
            f = RES / carpeta / f"{ruta}.json"
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(json.dumps(dato, separators=(",", ":")) + "\n")
        (RES / f"rumbos/item/{ruta}.bin").unlink(missing_ok=True)
        return cuantas, w * alto


class Cajas:
    """Lo mismo que un Molde ya acabado: piezas, sus centros y sus articulaciones."""

    def __init__(self):
        self.piezas, self.ejes, self.articula, self.igual = {}, {}, {}, {}

    def pieza(self, hueso, articula, centro=None):
        """Desde ahora, las cajas son de ese hueso. @param articula su articulación, en la figura @param centro el del modelo, si no es ella: ninguna caja puede pasar de 24 píxeles desde él"""
        self.piezas[hueso] = Trozo()
        self.articula[hueso] = np.array(articula, float)
        self.ejes[hueso] = self.articula[hueso] if centro is None else np.array(centro, float)
        return self.sigue(hueso)

    def sigue(self, hueso):
        """Más cajas para uno que ya está."""
        self._trozo, self._eje = self.piezas[hueso], self.ejes[hueso]
        return self

    def caja(self, a, b, dibujos, g=None, engorda=0.0, sin=(), por=None):
        """@param a, b dos esquinas opuestas, en la figura, con a menor que b @param dibujos lado (north, south, east, west, up, down) -> imagen, o recorte de un dibujo del juego @param g si va inclinada, los grados
        @param engorda lo que sobresale por cada lado @param sin los lados que no hacen falta @param por el punto de la figura sobre el que se inclina, si no es su centro"""
        a, b = np.array(a, float), np.array(b, float)
        if por is not None:
            c = (a + b) / 2
            a, b = (q + np.array(por, float) + giro(*g) @ (c - por) - c for q in (a, b))
        a, b = a - self._eje - engorda, b - self._eje + engorda
        ve = {l: q for l, q in ((l, im if isinstance(im, Recorte) else justo(im)) for l, im in dibujos.items() if l not in sin) if _puntos(q)[..., 3].any()}
        if ve:  # El juego no abre un modelo que tenga una caja sin ninguna cara.
            self._trozo.cajas.append((a, b, ve, g))
        return self

    def repite(self, hueso, de, articula):
        """Otro hueso con el modelo de uno que ya está, puesto igual respecto a su articulación."""
        self.piezas[hueso], self.igual[hueso] = self.piezas[de], de
        self.articula[hueso] = np.array(articula, float)
        self.ejes[hueso] = self.articula[hueso] + self.ejes[de] - self.articula[de]
        return self

    def acabar(self):
        return self


class V(tuple):
    """Cómo lleva una pata que no pisa, respecto al cuerpo: los grados que se adelanta, los píxeles que se encoge y los grados que se abre."""

    def __new__(cls, adelante, encoge=0.0, abre=0.0):
        return super().__new__(cls, (float(adelante), float(encoge), float(abre)))


class Patas:
    """Patas de una sola caja, que no se doblan. Giran en la cadera y, cuando sobra pata, se meten en el cuerpo; cuando falta, asoma lo que llevan dentro. Así pisan donde deben sin separarse nunca de él.

    En las claves, "@hueso" dice dónde va el pie: una terna, lo que se aparta de donde pisa de pie (y ahí se queda, aunque el cuerpo se mueva); V(...), por el aire, con el cuerpo."""

    def __init__(self, f, patas):
        """@param f la figura @param patas hueso -> (lo que mide, media suela a lo ancho, media suela a lo largo)"""
        self.f, self.patas, self.pisa = f, patas, {h: q[0] - (0, patas[h][0], 0) for h, q in f.poner().items() if h in patas}

    def _cuerpo(self, h, pistas, t, vuelve):
        """Dónde está lo que lleva esa pata."""
        cadena, h = [], self.f.huesos[h]["de"]
        while h:
            cadena.insert(0, h)
            h = self.f.huesos[h]["de"]
        o, m, k = np.zeros(3), np.eye(3), 1.0
        for h in cadena:
            d, p = self.f.huesos[h], pistas.get(h, {})
            o = o + m @ (d["eje"] + (_numeros(p["sitio"], t, vuelve) if "sitio" in p else 0)) * k
            m = m @ giro(*(d["reposo"] + (_numeros(p["giro"], t, vuelve) if "giro" in p else 0)))
            k *= float(_numeros(p["talla"], t, vuelve)) if "talla" in p else 1.0
        return o, m, k

    def _pisando(self, h, cuerpo, pie):
        """Lo que gira y lo que se encoge esa pata para pisar ahí, sin que se le hundan las esquinas de la suela."""
        (o, m, k), (largo, ancho, fondo), y = cuerpo, self.patas[h], pie[1]
        for _ in range(3):
            b = m.T @ (np.array((pie[0], y, pie[2])) - o) / k - self.f.huesos[h]["eje"]
            r = math.hypot(b[0], b[2])
            x, z = b[[0, 2]] * min(1.0, 0.97 * largo / max(r, 1e-9))
            alto = math.sqrt(largo * largo - x * x - z * z)
            gx, gz = math.degrees(math.atan2(-z, alto)), math.degrees(math.asin(x / largo))
            g = m @ giro(gx, 0, gz)
            y = max(pie[1], (abs(g[1, 0]) * ancho + abs(g[1, 2]) * fondo) * k)
        return np.array((gx, gz, b[1] + alto))

    def _aire(self, h, v):
        return np.array((v[0], v[2] * (1 if self.pisa[h][0] > 0 else -1), v[1]))

    def claves(self, claves, vuelve=False, cada=1 / 60):
        """Las mismas, con las patas resueltas en cada momento. Las que no se mencionan se quedan pisando donde están. @param cada lo que separa un momento del siguiente"""
        sin = [(c[0], {h: v for h, v in c[1].items() if h[0] != "@"}, *c[2:]) for c in claves]
        pistas, fin = self.f._pistas(sin, {}), claves[-1][0]
        momentos = np.linspace(0, fin, max(2, round(fin / cada) + 1))
        sale = list(sin)
        for h in self.patas:
            l = [(c[0], c[1]["@" + h], c[2] if len(c) > 2 else "suave") for c in claves if "@" + h in c[1]]
            l = l if l and l[0][0] == 0 else [(0.0, l[-1][1] if vuelve and l else (0, 0, 0), "suave"), *l]
            l = l if l[-1][0] == fin else [*l, (fin, l[0][1] if vuelve else l[-1][1], "suave")]
            fijo, suelto = [], []
            for t, v, curva in l:
                if isinstance(v, V):
                    fijo.append((t, (0, 0, 0), curva))
                    suelto.append((t, self._aire(h, v), curva))
                else:
                    fijo.append((t, v, curva))
                    suelto.append((t, self._pisando(h, self._cuerpo(h, pistas, t, vuelve), self.pisa[h] + v), curva))
            for t in momentos:
                i = max([n for n in range(len(l) - 1) if l[n][0] <= t] or [0])
                if isinstance(l[i][1], V) or isinstance(l[i + 1][1], V):
                    q = _numeros(suelto, t, vuelve)
                else:
                    a, b = l[i], l[i + 1]
                    u = (t - a[0]) / max(b[0] - a[0], 1e-9)
                    v = np.array(a[1], float) + (np.array(b[1], float) - a[1]) * _llega(u, b[2])
                    q = self._pisando(h, self._cuerpo(h, pistas, t, vuelve), self.pisa[h] + v)
                sale.append((float(t), {h: dict(giro=(q[0], 0, q[1]), sitio=(0, q[2], 0))}, "lineal"))
        return sorted(sale, key=lambda c: c[0])

    def pasos(self, claves, zancada, apoyo, alto, fases, vuelo=None, rumbo="frente", n=36):
        """Las claves de una marcha, con las patas resueltas: pisan sin patinar y, por el aire, van en el plano del cuerpo, para no asomar por el costado.
        @param zancada, apoyo, alto, rumbo como en Figura.marcha() @param fases pata -> en qué parte del ciclo pisa @param vuelo pata -> [(parte de su ciclo, y, z)], lo que se aparta de su camino por el aire"""
        pistas, sale = self.f._pistas(claves, {}), list(claves)
        for h, fase in fases.items():
            aparta = [(apoyo, 0, 0), *(vuelo or {}).get(h, ()), (1.0, 0, 0)]
            for t in np.linspace(0, 1, n + 1):
                u, cuerpo, pisa = (t - fase) % 1, self._cuerpo(h, pistas, t, True), self.pisa[h]
                w = max(0.0, (u - apoyo) / (1 - apoyo))
                k = 0.5 - u / apoyo if u < apoyo else w * w * (3 - 2 * w) - 0.5
                largo, sube = zancada * apoyo * k, math.sin(math.pi * w ** 0.85) * alto
                if rumbo == "giro":
                    pie = giro(0, largo) @ pisa
                else:
                    pie = pisa + ((0, 0, -largo) if rumbo == "frente" else (-largo, 0, 0))
                y, z = (_numeros([(q[0], q[i], "suave") for q in aparta], max(u, apoyo), False) for i in (1, 2))
                pie = pie + (0, sube + float(y), float(z))
                if w > 0 and rumbo == "frente":
                    o, m, e = cuerpo
                    en = o + m @ (self.f.huesos[h]["eje"] - (0, self.patas[h][0] / 2, 0)) * e
                    pie[0] += (en[0] - pie[0]) * math.sin(math.pi * w) ** 0.5
                q = self._pisando(h, cuerpo, pie)
                sale.append((float(t), {h: dict(giro=(q[0], 0, q[1]), sitio=(0, q[2], 0))}, "lineal"))
        return sorted(sale, key=lambda c: c[0])
