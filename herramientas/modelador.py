"""Modelos hechos con cajas pintadas a mano, para lo que se ve en la ciudad con el paquete del servidor.

Se dibuja en unidades de 1/16 de bloque: x a la derecha del personaje, y hacia arriba desde el suelo y la cara mirando a z negativa.
Cada modelo gira alrededor de su eje, que en el juego es el punto donde se coloca.
"""
import hashlib
import json
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft"
CARAS = ("north", "south", "east", "west", "up", "down")


def azar(*clave):
    """Número de 0 a 1 siempre igual para la misma clave."""
    return int.from_bytes(hashlib.blake2b(repr(clave).encode(), digest_size=4).digest()) / 0xFFFFFFFF


def mezcla(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def por(c, f):
    return tuple(v * f for v in c)


class Punto:
    """Un píxel de una cara: dónde cae en el personaje y en su cara (i, j desde arriba a la izquierda)."""

    __slots__ = ("cara", "x", "y", "z", "i", "j", "w", "h")

    def __init__(self, cara, x, y, z, i, j, w, h):
        self.cara, self.x, self.y, self.z, self.i, self.j, self.w, self.h = cara, x, y, z, i, j, w, h

    @property
    def lado(self):
        """Coordenada horizontal a lo largo de la cara."""
        return self.x if self.cara in ("north", "south", "up", "down") else self.z

    @property
    def borde(self):
        return self.i in (0, self.w - 1) or self.j in (0, self.h - 1)


def liso(c, grano=0.04, borde=0.9, bajo=0.0):
    """Color con grano, canto algo más oscuro y sombra hacia abajo."""
    def f(p):
        k = 1 + (azar(p.cara, round(p.x, 2), round(p.y, 2), round(p.z, 2)) - 0.5) * 2 * grano
        if p.borde and min(p.w, p.h) > 2:
            k *= borde
        if p.cara == "down":
            k *= 0.8
        return por(c, k * (1 - bajo * p.j / max(1, p.h - 1)))
    return f


EJES = {"west": (0, -1), "east": (0, 1), "down": (1, -1), "up": (1, 1), "north": (2, -1), "south": (2, 1)}


def tapada(e, cara, macizas):
    """Si otras cajas macizas cubren por completo una cara: nunca se ve, se mire desde donde se mire."""
    k, hacia = EJES[cara]
    o = [i for i in range(3) if i != k]
    a, b = e["from"], e["to"]
    p = b[k] if hacia > 0 else a[k]
    resto = [(a[o[0]], a[o[1]], b[o[0]], b[o[1]])]
    for t in macizas:
        x, y = t["from"], t["to"]
        if t is e or not (x[k] <= p < y[k] if hacia > 0 else x[k] < p <= y[k]):
            continue
        queda = []
        for u0, v0, u1, v1 in resto:
            a0, b0, a1, b1 = max(u0, x[o[0]]), max(v0, x[o[1]]), min(u1, y[o[0]]), min(v1, y[o[1]])
            if a0 >= a1 or b0 >= b1:
                queda.append((u0, v0, u1, v1))
            else:
                queda += [q for q in ((u0, v0, a0, v1), (a1, v0, u1, v1), (a0, v0, a1, b0), (a0, b1, a1, v1)) if q[0] < q[2] and q[1] < q[3]]
        resto = queda
        if not resto:
            return True
    return False


def pelar(elementos, opacas):
    """Quita las caras tapadas y las cajas que se quedan sin ninguna. opacas: las cajas sin transparencias; las giradas ni tapan ni se miran."""
    macizas = [e for e in opacas if "rotation" not in e]
    sobran = {id(e): [c for c in e["faces"] if tapada(e, c, macizas)] for e in elementos if "rotation" not in e}
    for e in elementos:
        for c in sobran.get(id(e), ()):
            del e["faces"][c]
    return [e for e in elementos if e["faces"]]


class Modelo:
    def __init__(self, nombre, eje=(0, 0, 0), detalle=2):
        self.nombre, self.eje, self.detalle = nombre, eje, detalle
        self.cajas, self.laminas, self.variantes = [], {}, {}

    def caja(self, x0, y0, z0, x1, y1, z1, pinta, giro=None, centro=None, luz=0, caras=CARAS, detalle=None, sombra=True, trozo=(0, 0, 16, 16), pix=None):
        """giro: (x, y, z) en grados alrededor de centro (el de la caja si no se dice). pinta: color, función o nombre de una lámina, de la que se usa un trozo. pix: píxeles de ancho, alto y fondo, si no salen del detalle."""
        if isinstance(pinta, tuple):
            pinta = liso(pinta)
        x0, x1 = sorted((x0, x1))
        y0, y1 = sorted((y0, y1))
        z0, z1 = sorted((z0, z1))
        self.cajas.append(dict(a=(x0, y0, z0), b=(x1, y1, z1), pinta=pinta, giro=giro, centro=centro, luz=luz, caras=caras, detalle=detalle or self.detalle, sombra=sombra, trozo=trozo, pix=pix))
        return self

    def par(self, x0, y0, z0, x1, y1, z1, pinta, giro=None, centro=None, **k):
        """La caja y su reflejo al otro lado del cuerpo."""
        self.caja(x0, y0, z0, x1, y1, z1, pinta, giro, centro, **k)
        g = giro and (giro[0], -giro[1], -giro[2])
        c = centro and (-centro[0], centro[1], centro[2])
        return self.caja(-x1, y0, z0, -x0, y1, z1, pinta, g, c, **k)

    def lamina(self, nombre, fotogramas, tiempos=None):
        """Textura propia, quizá animada. tiempos: [(fotograma, tics)]. La anima el cliente, sin gastar red."""
        w, h = fotogramas[0].size
        im = Image.new("RGBA", (w, h * len(fotogramas)))
        for i, f in enumerate(fotogramas):
            im.paste(f, (0, i * h))
        self.laminas[nombre] = (im, tiempos, h, w)
        return self

    # --- Escritura -----------------------------------------------------------------------------

    @staticmethod
    def _medidas(c, cara):
        (x0, y0, z0), (x1, y1, z1) = c["a"], c["b"]
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        return {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}[cara]

    @staticmethod
    def _lugar(c, cara, u, v):
        (x0, y0, z0), (x1, y1, z1) = c["a"], c["b"]
        l = lambda a, b, t: a + (b - a) * t
        return {
            "north": lambda: (l(x1, x0, u), l(y1, y0, v), z0), "south": lambda: (l(x0, x1, u), l(y1, y0, v), z1),
            "east": lambda: (x1, l(y1, y0, v), l(z1, z0, u)), "west": lambda: (x0, l(y1, y0, v), l(z0, z1, u)),
            "up": lambda: (l(x0, x1, u), y1, l(z0, z1, v)), "down": lambda: (l(x0, x1, u), y0, l(z1, z0, v)),
        }[cara]()

    def escribir(self, carpeta="ivy"):
        trozos = []
        for n, c in enumerate(self.cajas):
            if isinstance(c["pinta"], str):
                continue
            for cara in c["caras"]:
                if c["pix"]:
                    dx, dy, dz = c["pix"]
                    w, h = (dz, dy) if cara in ("east", "west") else (dx, dz) if cara in ("up", "down") else (dx, dy)
                else:
                    w, h = (round(q * c["detalle"]) for q in self._medidas(c, cara))
                trozos.append((n, cara, max(1, w), max(1, h)))
        trozos.sort(key=lambda t: (-t[3], -t[2]))
        lado, sitios = 32, None
        while sitios is None:
            sitios, x, y, fila = {}, 0, 0, 0
            for n, cara, w, h in trozos:
                if x + w > lado:
                    x, y, fila = 0, y + fila, 0
                if w > lado or y + h > lado:
                    sitios = None
                    break
                sitios[n, cara] = (x, y, w, h)
                x, fila = x + w, max(fila, h)
            if sitios is None:
                lado *= 2
        im = Image.new("RGBA", (lado, lado))
        for (n, cara), (x, y, w, h) in sitios.items():
            c = self.cajas[n]
            for i in range(w):
                for j in range(h):
                    p = Punto(cara, *self._lugar(c, cara, (i + 0.5) / w, (j + 0.5) / h), i, j, w, h)
                    q = c["pinta"](p)
                    if q is not None:
                        im.putpixel((x + i, y + j), tuple(max(0, min(255, round(v))) for v in (*q, 255)[:4]))
        r = lambda v: round(v, 3)
        ex, ey, ez = self.eje
        mover = lambda p: [r(p[0] - ex + 8), r(p[1] - ey + 8), r(p[2] - ez + 8)]
        elementos, opacas = [], []
        for n, c in enumerate(self.cajas):
            caras = {}
            for cara in c["caras"]:
                if isinstance(c["pinta"], str):
                    caras[cara] = {"uv": [r(v) for v in c["trozo"]], "texture": "#" + c["pinta"]}
                else:
                    x, y, w, h = sitios[n, cara]
                    k = 16 / lado
                    caras[cara] = {"uv": [r(x * k), r(y * k), r((x + w) * k), r((y + h) * k)], "texture": "#t"}
                    if hasattr(c["pinta"], "tinte"):  # la colorea el objeto, no el dibujo
                        caras[cara]["tintindex"] = c["pinta"].tinte
            e = {"from": mover(c["a"]), "to": mover(c["b"]), "faces": caras}
            for v in e["from"] + e["to"]:
                if not -16 <= v <= 32:
                    raise SystemExit(f"{self.nombre}: una caja se sale del tamaño que admite el juego: {c['a']} {c['b']}")
            if c["giro"]:
                centro = c["centro"] or tuple((a + b) / 2 for a, b in zip(c["a"], c["b"]))
                e["rotation"] = {"origin": mover(centro), **{k: r(g) for k, g in zip("xyz", c["giro"])}}
            if c["luz"]:
                e["light_emission"] = c["luz"]
            if not c["sombra"]:
                e["shade_direction_override"] = "up"
            elementos.append(e)
            if len(caras) == 6 and not isinstance(c["pinta"], str) and all(
                    im.crop((x, y, x + w, y + h)).getextrema()[3][0] == 255 for x, y, w, h in (sitios[n, q] for q in caras)):
                opacas.append(e)
        elementos = pelar(elementos, opacas)
        ruta = f"{carpeta}/{self.nombre}"
        texturas = {"t": f"calvoscraft:item/{ruta}", "particle": f"calvoscraft:item/{ruta}"}
        self._imagen(im, ruta)
        for nombre, (lam, tiempos, alto, ancho) in self.laminas.items():
            self._imagen(lam, f"{ruta}_{nombre}")
            texturas[nombre] = f"calvoscraft:item/{ruta}_{nombre}"
            if tiempos:
                meta = {"animation": {"width": ancho, "height": alto, "frames": [{"index": i, "time": t} for i, t in tiempos]}}
                (RES / f"textures/item/{ruta}_{nombre}.png.mcmeta").write_text(json.dumps(meta, separators=(",", ":")) + "\n")
        self._modelo(ruta, {"textures": texturas, "elements": elementos})
        for variante, cambios in self.variantes.items():
            self._modelo(f"{ruta}_{variante}", {"parent": f"calvoscraft:item/{ruta}", "textures": {k: texturas[v] for k, v in cambios.items()}})
        return len(elementos), lado

    @staticmethod
    def _imagen(im, ruta):
        f = RES / f"textures/item/{ruta}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        im.save(f, optimize=True)

    @staticmethod
    def _modelo(ruta, modelo):
        for carpeta, dato in (("models/item", modelo), ("items", {"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}})):
            f = RES / carpeta / f"{ruta}.json"
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(json.dumps(dato, separators=(",", ":")) + "\n")


def dibujo(filas, colores):
    """Imagen a partir de letras: cada letra es un color y el punto, transparente."""
    im = Image.new("RGBA", (len(filas[0]), len(filas)))
    for j, fila in enumerate(filas):
        for i, c in enumerate(fila):
            if c != ".":
                q = colores[c]
                im.putpixel((i, j), tuple(q) if len(q) == 4 else (*q, 255))
    return im
