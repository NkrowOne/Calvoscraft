"""Las piezas de los tres jefes de la guardia del Rey Creeper: el Alcaide, la Saetera y el Verdugo.

La carne, el hueso y la tela salen de piel.py; las armas, las corazas y los herrajes, de liso.py. Ninguna lleva escalones.
Cada pieza se dibuja con el origen en su articulación. Cómo se montan y cómo se mueven está en generar_esbirros.py.
"""
import math

import numpy as np

from escultor import giro
from generar_fieras import HUESO, Taller, azar, mezcla
from liso import Liso, arco, unitario
from piel import Piel, sangrar

ORO = {"c": (236, 180, 60), "metal": 0.7, "brillo": 0.7}


# --- Dibujos ---------------------------------------------------------------------------------------------------------
def moteado(a, b, lado=1.5, fuerza=0.24):
    return lambda x, y, z, g: mezcla(a, b, azar(x, y, z, lado * 2)) * (1 - fuerza / 2 + fuerza * azar(x, y, z, lado))[:, None]


def oxido(x, y, z, g):
    """Hierro viejo: gris, con manchas de óxido que caen."""
    t = np.sin(x * 0.55 + 1.3) + np.sin(z * 0.6 + y * 0.1) + 0.9 * np.sin(y * 0.33 + x * 0.2) + 1.5 * (azar(x, y * 0.4, z, 1.2) - 0.5)
    c = mezcla((112, 114, 122), (150, 84, 46), np.clip((t - 0.6) * 1.1, 0, 0.85))
    return c * (0.88 + 0.2 * azar(x, y, z, 1.4))[:, None]


def tablas(x, y, z, g):
    v = np.abs(np.sin(y * 0.5 + np.sin(x * 2.1) * 1.4 + np.floor(x / 3.6) * 2))
    c = mezcla((104, 68, 40), (142, 98, 58), v) * (0.88 + 0.2 * azar(x, y * 0.3, z, 0.9))[:, None]
    c[np.mod(x + 100, 3.6) < 0.5] *= 0.5
    return c


def tela(c1, c2, pliegues=0.9):
    def f(x, y, z, g):
        a = np.arctan2(z, x)
        return mezcla(c1, c2, 0.5 + 0.5 * np.sin(a * 8 * pliegues + y * 0.08)) * (0.92 + 0.12 * azar(x, y * 0.5, z, 1.0))[:, None]
    return f


def grano(x, y, z, g):
    return 0.88 + 0.2 * azar(x, y, z, 1.2)


class Pieza(Taller):
    """Lo blando se pone como en cualquier Taller; lo duro, en `l`, que es un Liso. Los dos, en píxeles desde la articulación."""

    def __init__(self, paleta, centro, caras=400, px=2.0, dado=0.5):
        super().__init__(Piel(caras=caras, px=px, dado=dado), paleta, o=np.array((0, 24, 0)) - np.array(centro, float))
        self.l, self._lisos = Liso(px), {}

    def m(self, material):
        """Un material de la paleta, para las piezas lisas."""
        if material not in self._lisos:
            q = dict(self.pinta[material])
            f = q.pop("dibujo", None)
            if f:
                base = np.array(q["c"], float)

                def pinta(a, b, P, f=f):
                    p = P.reshape(-1, 3)
                    k = np.asarray(f(p[:, 0], p[:, 1], p[:, 2], np.zeros_like(p)), float)
                    return (base * k[:, None] if k.ndim == 1 else k).reshape(*a.shape, 3)

                q["pinta"] = pinta
            q["grano"] = 0.05
            self._lisos[material] = q
        return self._lisos[material]

    def acabar(self):
        """Todas las caras, en un Liso con el centro del lienzo en (0, 24, 0)."""
        sale = self.e.tallar(self.usada) if self.e.materiales else Liso(self.l.px)
        for q in self.l.caras:
            sale.caras.append({**q, "c": q["c"] + self.o})
        return sale

    # --- Adornos que se repiten ----------------------------------------------------------------------------------------
    def remache(self, c, r=0.9, material="oro", n=(0, 0, -1)):
        """Media bola de pocas caras."""
        n = unitario(n)
        self.l.tronco(np.array(c, float) - n * 0.3, np.array(c, float) + n * r * 0.75, r, r * 0.55, self.m(material), 5, "b")

    def pincho(self, a, b, r, material="diente", n=5):
        self.l.tronco(a, b, r, 0.12, self.m(material), n, "")

    def emblema(self, c, k, fondo="oro", cara="negro", g=None):
        """La cara del creeper, grabada en una placa que mira hacia delante. @param k lo que mide cada cuadro"""
        ojos = ((-2, 1.2, 1, 1), (2, 1.2, 1, 1), (0, -0.8, 1, 1.3), (-1.5, -2, 0.5, 1.2), (1.5, -2, 0.5, 1.2))
        with self.l.en(c, g):
            marco, dentro = self.m(fondo), self.m(cara)
            hueco = lambda a, b: np.any([(np.abs(a + u * k) < p * k) & (np.abs(b + v * k) < q * k) for u, v, p, q in ojos], 0)
            self.l.caja((0, 0, 0.3), (4.1 * k, 4.1 * k, 0.9), {k: v for k, v in marco.items()}, sin="ns", canto=0.35, px=2)
            lado = 8.2 * k - 0.7
            self.l.cara((0, 0, -0.6), (-1, 0, 0), (0, -1, 0), lado, lado, marco, lambda a, b, P: np.where(hueco(a, b) | hueco(a, b + 0.5), 0.45 if not dentro.get("luz") else 1, np.where(np.maximum(np.abs(a), np.abs(b)) > lado / 2 - 0.5, 1.12, 1.0)), px=3, corte=None)
            fondo_hueco = dict(dentro)
            self.l.cara((0, 0, -0.64), (-1, 0, 0), (0, -1, 0), 6.4 * k, 6.4 * k, fondo_hueco, px=2, corte=hueco)

    def fuera(self, x, y, z=None):
        """El punto de la superficie de lo blando que queda ahí y hacia dónde mira. @param z el más cercano a esa; si no se da, el de la espalda"""
        campo = lambda p: self.e._en(self.e.d, np.atleast_2d(p) + self.o)
        mira = lambda p: unitario(np.array([(campo(p + q) - campo(p - q))[0] for q in np.eye(3) * 0.8]))
        if z is None:
            zs = np.arange(24, -24, -0.25)
            dentro = np.flatnonzero(campo(np.stack((np.full(len(zs), x), np.full(len(zs), y), zs), 1)) < 0)
            z = zs[dentro[0]] if len(dentro) else 0.0
        p = np.array((x, y, z), float)
        for _ in range(4):
            p = p - mira(p) * np.clip(campo(p)[0], -1, 1)
        return p, mira(p)

    def correa(self, puntos, ancho, grueso=0.8, material="cuero"):
        """Una tira plana y cosida que se ciñe a lo blando: la cara de fuera y los dos cantos. @param puntos (x, y) en la espalda, o (x, y, z) en cualquier sitio"""
        p, n = (np.array(q) for q in zip(*[self.fuera(*q) for q in puntos]))
        for _ in range(8):  # tirante: no se mete en los huecos
            medio = (p[:-2] + p[2:]) / 2
            p[1:-1] += n[1:-1] * np.maximum(0, ((medio - p[1:-1]) * n[1:-1]).sum(1))[:, None]
        a = np.array([unitario(np.cross(d, q)) for d, q in zip(np.gradient(p, axis=0), n)]) * ancho / 2
        m = self.m(material)
        cosido = lambda u, v, P: np.where(np.abs(np.abs(v) - ancho / 2 + 0.45) < 0.25, 1.28, 1.0) * (0.9 + 0.18 * azar(*P.reshape(-1, 3).T, 1.2).reshape(u.shape))
        for i in range(len(p) - 1):
            j = i + 1
            alto, bajo = (lambda k, s: p[k] + a[k] * s + n[k] * grueso), (lambda k, s: p[k] + a[k] * s - n[k] * 0.9)
            for q, hacia, pinta in (((alto(i, -1), alto(i, 1), alto(j, 1), alto(j, -1)), n[i] + n[j], cosido),
                                    ((bajo(i, 1), bajo(j, 1), alto(j, 1), alto(i, 1)), a[i] + a[j], None), ((bajo(i, -1), bajo(j, -1), alto(j, -1), alto(i, -1)), -a[i] - a[j], None)):
                self.l.cuadro(q if np.cross(q[1] - q[0], q[2] - q[0]) @ hacia > 0 else q[::-1], m, pinta)

    def cinturon(self, rx, rz, medio, n=16, material="cuero"):
        """Una banda ovalada, cosida por los dos bordes."""
        t = 2 * np.pi * (np.arange(n) + 0.5) / n
        borde = dict(self.m(material))
        borde["pinta"] = lambda u, v, P: np.where(np.abs(np.abs(P[..., 2]) - medio + 0.5) < 0.25, 1.28, 1.0) * (0.9 + 0.18 * azar(*P.reshape(-1, 3).T, 1.2).reshape(u.shape))
        with self.l.en((0, 0, 0), giro(x=90)):
            self.l.plancha(list(zip(rx * np.cos(t), rz * np.sin(t))), -medio, medio, self.m(material), borde)

    def chapa(self, p, n, r, alto=1.0, material="hierro", lados=8):
        """Un disco con un clavo en medio, pegado a una superficie que mira hacia `n`."""
        x = unitario(np.cross(n, (0, 1, 0)))
        with self.l.en(p, np.stack((x, n, np.cross(x, n)), 1)):
            self.l.tronco((0, -0.6, 0), (0, alto, 0), r, r * 0.84, self.m(material), lados, "b")
            self.remache((0, alto, 0), r * 0.34, "oro", (0, 1, 0))

    def eslabones(self, puntos, r=1.0, material="oscuro", n=6):
        """Una cadena: cada eslabón, un aro de pocas caras, girado respecto al anterior."""
        from escultor import curva

        p = curva(puntos, 200)
        largo = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1))))
        k = max(1, round(largo[-1] / (r * 2.1)))
        for i in range(k):
            a, b = (np.array([np.interp((i + s) / k * largo[-1], largo, p[:, j]) for j in range(3)]) for s in (-0.12, 1.12))
            d = unitario(b - a)
            x = unitario(np.cross(d, (0.3, 0.2, 1)))
            x = x if i % 2 else np.cross(d, x)
            w = x * r * 0.62
            self.l.tubo([a, a + d * r * 0.5 + w, b - d * r * 0.5 + w, b, b - d * r * 0.5 - w, a + d * r * 0.5 - w, a], [r * 0.3] * 7, self.m(material), 3, "")


# --- El Alcaide: manda sobre los zombis. Ancho y lento, con la puerta de una celda por escudo --------------------------
ALCAIDE = {
    "piel": {"c": (255, 255, 255), "dibujo": moteado((90, 128, 106), (124, 156, 122), 1.3, 0.18), "brillo": 0.1},
    "costura": {"c": (52, 62, 56)}, "boca": {"c": (40, 20, 24)}, "lengua": {"c": (126, 44, 50), "brillo": 0.3},
    "hierro": {"c": (255, 255, 255), "dibujo": oxido, "metal": 0.35, "brillo": 0.45},
    "oscuro": {"c": (62, 64, 73), "metal": 0.4, "brillo": 0.5},
    "cuero": {"c": (94, 62, 42), "brillo": 0.15, "dibujo": grano},
    "trapo": {"c": (255, 255, 255), "dibujo": tela((112, 58, 34), (164, 92, 46))}, "parche": {"c": (150, 138, 96), "dibujo": grano},
    "tabla": {"c": (255, 255, 255), "dibujo": tablas},
    "negro": {"c": (24, 26, 28)}, "diente": HUESO, "oro": ORO, "ojo": {"c": (255, 196, 48), "luz": True},
}


def alcaide_cadera(t):
    """Unos calzones remendados. Por debajo se ven las piernas."""
    t.pon(t.disco((0, -2.2, 0), 10.6, 4.4, 3.2), "trapo")
    for s in (-1, 1):
        t.pon(t.bola((s * 5.2, -3.8, 4.4), (6.2, 5.6, 7.0)), "trapo", 1.4)
    for k in range(9):                                                              # jirones, por delante y a los lados
        a = math.radians(168 + 204 * k / 8)
        x, z, largo = math.cos(a), math.sin(a), (8.8, 6.4, 10.0)[k % 3]
        t.pon(t.tubo([(x * 10.2, 0, z * 9.8), (x * 11.3, -largo * 0.6, z * 10.7), (x * 11.6, -largo, z * 11.0)], (2.1, 2.0, 0.5)), "trapo", 0.8)
    t.tinta(t.bloque((5.6, -4.4, 11), (2.5, 2.1, 5)), "parche")
    for k in range(4):
        for x, y, dx, dy in ((5.6 - 1.9 + 1.27 * k, -2.3, 0, 0.7), (5.6 - 1.9 + 1.27 * k, -6.5, 0, 0.7), (3.1, -2.8 - 1.07 * k, 0.7, 0), (8.1, -2.8 - 1.07 * k, 0.7, 0)):
            t.tinta(t.bloque((x, y, 11), (0.25 + dx, 0.25 + dy, 5)), "costura")
    t.cinturon(12.7, 12.0, 1.9)
    for g in range(-60, 241, 30):
        if g not in (90,):
            a = math.radians(g)
            t.remache((12.55 * math.cos(a), 0, 11.85 * math.sin(a)), 0.95, "oro", (math.cos(a), 0, math.sin(a)))
    t.l.caja((0, 0, -12.3), (3.4, 2.8, 0.9), t.m("oro"), sin="s", canto=0.7)
    t.l.caja((0, 0, -13.1), (1.8, 1.3, 0.3), t.m("oscuro"), sin="s")
    with t.l.en((11.9, -1.6, 4.4), giro(y=70)):                                      # un zurrón
        t.l.caja((0, -1.4, 0.6), (2.5, 2.3, 1.4), t.m("cuero"), sin="n")
        t.l.caja((0, 0.2, 0.9), (2.8, 1.1, 1.5), t.m("cuero"), sin="n", filo=0.25)
        t.remache((0, -0.5, 2.4), 0.6, "oro", (0, 0, 1))


def alcaide_grilletes(t):
    """Unos grilletes, colgados del cinturón por detrás. Origen, en el cinturón."""
    l, m = t.l, t.m
    l.aro((0, -0.6, 0.2), 1.3, 0.45, m("oscuro"), giro(x=90), 6, 4)
    for s, largo in ((-1, 3.6), (1, 5.4)):
        t.eslabones([(0, -1.4, 0.2), (s * 1.5, -largo * 0.6 - 0.8, 0.5), (s * 2.3, -largo - 0.8, 0.4)], 1.05, n=4)
        with l.en((s * 2.5, -largo - 2.8, 0.4), giro(y=s * 24)):
            l.aro((0, 0, 0), 2.15, 0.7, m("hierro"), giro(x=90), 8, 4)


def alcaide_llaves(t):
    l, m = t.l, t.m
    l.aro((0, -2.6, 0), 2.9, 0.5, m("oro"), giro(x=90), 9, 4)
    for dx, largo, q in ((-2.2, 6.2, "oro"), (0.1, 7.6, "hierro"), (2.3, 5.6, "oro")):
        y = -5.0 + abs(dx) * 0.35
        l.aro((dx, y - 1, -0.6), 1.15, 0.42, m(q), giro(x=90), 6, 4)
        l.tronco((dx, y - 2, -0.6), (dx * 1.25, y - largo, -0.6), 0.5, 0.5, m(q), 4, "b")
        l.caja((dx * 1.25 + 1.0, y - largo + 0.9, -0.6), (1.0, 0.9, 0.32), m(q))


def alcaide_torso(t):
    t.pon(t.bola((0, 4.2, -0.5), (12.9, 9.6, 10.8)), "piel")                       # barriga
    t.pon(t.bola((0, 14, 1.6), (15.4, 9.6, 9.8)), "piel", 4)                      # pecho y joroba
    t.pon(t.bola((0, 19, 4.6), (11, 6, 7)), "piel", 3)
    t.pon(t.bola((0, 0.5, 0.3), (12.3, 5.4, 11.2)), "piel", 1.2)                   # la molla que cae sobre el cinturón
    for s in (-1, 1):
        t.pon(t.bola((s * 6.2, 15.6, 7.6), (5.2, 4.8, 4.0)), "piel", 1.6)           # los omóplatos
    t.pon(t.bola((0, 2.6, -11.0), (1.0, 1.0, 1.2)), "piel", 0.8)
    t.quita(t.bola((0, 2.6, -12.3), (0.7, 0.8, 1.2)))
    t.tinta(t.tubo([(-5.4, 7.6, -10), (-2, 4.6, -11), (2.4, -1.4, -11)], (0.5, 0.5, 0.5)), "costura")
    for k in range(5):
        q = k / 4
        x, y = -4.8 + 6.4 * q, 6.8 - 7.2 * q
        t.tinta(t.tubo([(x - 1.5, y - 1.2, -11), (x + 1.5, y + 1.2, -11)], (0.4, 0.4)), "costura")
    for x, y in ((7.4, 9.6), (9.4, 9.0), (-8.6, 10.4)):                             # latigazos viejos
        t.tinta(t.tubo([t.fuera(x + u * 1.1, y - u * 1.3)[0] for u in np.linspace(-2, 2, 7)], [0.5] * 7), "costura")
    t.pon(t.bloque((0, 14.6, -5.5), (11, 5.6, 3.8), 2.4), "hierro", 0.4)            # el peto
    for s in (-1, 1):                                                              # hombreras
        g = giro(z=-s * 24)
        t.pon(t.bola((s * 14.4, 19.2, 1.4), (7.0, 5.0, 7.2), g), "hierro", 0.3)
        with t.l.en((s * 15.3, 16.8, 1.4), g):
            t.l.torno([(-1.2, 7.3), (0.2, 7.9), (1.4, 7.1)], t.m("oscuro"), 12)
            t.l.tronco((0, -1.2, 0), (0, -0.4, 0), 7.3, 5, t.m("oscuro"), 12, "")
        for z in (-3.2, 1.4, 6.0):
            t.pincho((s * 14.8, 22.4, z), (s * 18.6, 28.2, z + (z - 1.4) * 0.25), 1.55)
        for y in (11.2, 18):
            t.remache((s * 8.7, y, -9.2), 1.0, "oscuro")
        t.l.tubo([(s * 5, 20, -8.6), (s * 7.4, 22.6, -3.4), (s * 7.4, 23.2, 3)], (1.0, 1.0, 1.0), t.m("cuero"), 4, "")
    for s in (-1, 1):                                                              # el arnés, cruzado por la espalda
        t.correa([(s * 7.4, 24, 3), (s * 7.2, 23, 7.4), (s * 6.0, 20.0), (s * 3.2, 16.6), (0, 13.2), (-s * 4.0, 8.8), (-s * 7.6, 4.4), (-s * 9.6, 0.4)], 2.7)
    p, n = t.fuera(0, 13.2)
    t.chapa(p + n * 0.9, n, 3.7)
    t.emblema((0, 14.6, -10.0), 1.2)
    t.l.aro((0, 21.8, -3.0), 7.3, 1.35, t.m("oscuro"), giro(x=-24), 12, 6)        # la argolla del cuello y su cadena rota
    t.eslabones([(4.2, 19.0, -10.4), (6.6, 13.6, -10.6), (7.0, 8.4, -11.6)], 1.25)


def alcaide_cabeza(t):
    t.pon(t.bloque((0, 5.4, -2), (7.5, 6.2, 7.3), 3), "piel")
    t.pon(t.bloque((0, 2.4, -3), (6.6, 2.4, 6.4), 2), "piel", 2)
    t.pon(t.bola((0, 4.6, -9.5), (1.8, 1.6, 1.5)), "piel", 0.8)
    t.pon(t.bloque((0, 8.5, -8.4), (6.2, 1.1, 1.6), 0.8), "piel", 1.0)             # el ceño
    t.quita(t.bloque((0, 0.4, -7), (4.6, 1.2, 5), 0.6))
    t.tinta(t.bloque((0, 0.4, -7), (5.0, 1.6, 5.2)), "negro")
    for s in (-1, 1):
        t.quita(t.bola((s * 3.5, 6.4, -9.6), (2.0, 1.6, 1.8)))
        t.tinta(t.bola((s * 3.5, 6.4, -8.8), (2.4, 2.0, 2.0)), "negro")
        t.pon(t.tubo([(s * 7, 4.8, -1), (s * 10, 6.2, 0.6)], (2.0, 0.7)), "piel", 0.6)
    t.l.bolita((3.5, 6.4, -8.0), 1.45, t.m("ojo"))
    t.l.bolita((-3.5, 6.4, -8.0), 0.95, t.m("ojo"))
    for x in (-3.4, -1.1, 1.3, 3.6):
        t.pincho((x, 2.2, -8.9), (x * 0.98, -0.5, -9.4), 1.25, n=5)
    # Casco de carcelero: un cubo de hierro con remaches y media reja levantada.
    with t.l.en((0, 0, -1.6)):
        t.l.torno([(7.8, 9.0), (8.0, 9.6), (9.4, 9.6), (9.6, 8.8)], t.m("oscuro"), 12)
        t.l.torno([(9.4, 8.8), (14.4, 8.4), (15.4, 7.4)], t.m("hierro"), 12)
        t.l.torno([(14.9, 6.9), (16.2, 6.9), (16.8, 6.2)], t.m("oscuro"), 12)
        t.l.tronco((0, 16.7, 0), (0, 16.8, 0), 6.2, 6.2, t.m("oscuro"), 12, "b", desde=180 / 12)
        t.l.tronco((0, 7.7, 0), (0, 7.8, 0), 9.0, 9.0, t.m("oscuro"), 12, "a")
        t.pincho((0, 16.6, 0), (0, 22.6, 0.7), 1.8)
        for k in range(8):
            a = 2 * math.pi * (k + 0.5) / 8
            t.remache((9.5 * math.cos(a), 8.7, 9.5 * math.sin(a)), 0.85, "oro", (math.cos(a), 0, math.sin(a)))
    for x in (-6.4, -3.2, 0, 3.2, 6.4):
        t.l.tronco((x, 13.4, -9.4), (x, 10.5, -13.4), 0.55, 0.55, t.m("oscuro"), 4, "")
    t.l.tubo([(-6.8, 13.0, -7.6), (-7.2, 10.4, -13.4), (7.2, 10.4, -13.4), (6.8, 13.0, -7.6)], [0.75] * 4, t.m("oscuro"), 5, "")


def alcaide_mandibula(t):
    t.pon(t.bloque((0, -1.2, -5.2), (6.5, 2.2, 5.6), 1.9), "piel")
    t.pon(t.bola((0, -1.9, -9.6), (3.4, 1.7, 1.8)), "piel", 1.2)
    t.tinta(t.bloque((0, 1.3, -5.6), (5.2, 0.9, 4.6)), "boca")
    t.tinta(t.bola((0, 1.2, -5.0), (3.0, 1.2, 3.0)), "lengua")
    for x, h, r in ((-4.5, 2.9, 1.25), (-2.2, 2.0, 1.1), (0.1, 1.7, 1.05), (2.3, 2.0, 1.1), (4.6, 4.2, 1.4)):
        t.pincho((x, 0.4, -9.7), (x * 1.02, 0.5 + h, -10.0), r, n=5)


def alcaide_brazo(t):
    t.pon(t.bola((0, -0.4, 0.2), (5.6, 5.6, 5.6)), "piel")
    t.pon(t.tubo([(0, -1, 0), (0, -5, 0.3), (0, -9.4, 0.4)], (5.4, 5.5, 4.3)), "piel", 1)


def alcaide_ante(t):
    t.pon(t.tubo([(0, 0, 0), (0, -4.6, -0.5), (0, -9, -1.2)], (4.15, 5.0, 4.2)), "piel")
    with t.l.en((0, 0, -0.7)):
        t.l.torno([(-9.0, 5.8), (-3.3, 6.3)], t.m("hierro"), 10)
        for y, r in ((-4.1, 6.55), (-8.3, 6.15)):
            t.l.torno([(y - 0.65, r), (y + 0.65, r)], t.m("oscuro"), 10)
        t.l.tronco((0, -8.95, 0), (0, -8.94, 0), 6.15, 6.15, t.m("oscuro"), 10, "a")
        t.l.tronco((0, -3.45, 0), (0, -3.44, 0), 6.55, 6.55, t.m("oscuro"), 10, "b")
    t.pon(t.bola((0, -12.6, -2.4), (4.5, 3.9, 4.7)), "piel", 1)                    # el puño, cerrado alrededor de lo que lleva
    for k in range(4):
        z = -5.5 + 2.1 * k
        t.pon(t.tubo([(3.2, -12.4, z), (3.5, -15.0, z), (0.6, -16.4, z), (-2.4, -15.4, z)], (1.35, 1.35, 1.25, 1.15)), "piel", 0.3)
    t.pon(t.tubo([(-3.4, -11.6, -4.4), (-3.8, -14.4, -6.0), (-0.6, -15.4, -6.9)], (1.5, 1.4, 1.1)), "piel", 0.4)


def alcaide_muslo(t):
    t.pon(t.tubo([(0, 0.6, 0), (0, -4, -0.3), (0, -7.4, -0.3)], (6.0, 6.0, 5.1)), "trapo")


def alcaide_cana(t):
    t.pon(t.tubo([(0, 0, 0), (0, -4, 0.2)], (4.9, 4.6)), "trapo")
    t.l.torno([(-5.4, 4.9), (-5.0, 5.6), (-0.4, 5.9), (0.1, 5.2)], t.m("hierro"), 11)
    t.l.tronco((0, 0.0, 0), (0, 0.1, 0), 5.2, 4.2, t.m("oscuro"), 11, "")
    t.l.torno([(-3.4, 5.9), (-3.0, 6.2), (-2.2, 6.2), (-1.8, 5.9)], t.m("oscuro"), 11)
    t.pon(t.bola((0, 0.6, -4.6), (3.5, 3.2, 2.0)), "oscuro")


def alcaide_pie(t):
    t.pon(t.bloque((0, 0.6, -2), (5.2, 2.7, 6.8), 1.9), "cuero")
    t.pon(t.bola((0, 2.8, 0.4), (4.9, 2.6, 4.8)), "cuero", 1)
    t.pon(t.bloque((0, 0.3, -7.2), (4.7, 2.3, 2.5), 1.5), "hierro")
    t.l.caja((0, -1.9, -2.6), (5.0, 0.5, 7.2), t.m("oscuro"))


def alcaide_puerta(t):
    """La puerta de una celda, con su ventanuco enrejado."""
    l, m = t.l, t.m
    marco = [(-10.8, -16.4), (10.8, -16.4), (10.8, 16.4), (-10.8, 16.4)]
    l.plancha([marco, [(-5, 4), (5, 4), (5, 12), (-5, 12)]], -1.7, 1.7, m("tabla"))
    for x in (-3.3, 0, 3.3):
        l.tronco((x, 3.6, 0), (x, 12.4, 0), 0.75, 0.75, m("oscuro"), 5, "")
    for y in (3.5, 12.5):
        l.caja((0, y, 0), (6.5, 0.9, 2.3), m("hierro"))
    for x in (-5.6, 5.6):
        l.caja((x, 8, 0), (0.9, 3.6, 2.28), m("hierro"), sin="ab")
    for y in (-13.4, -2.0, 15.2):
        l.caja((0, y, 0), (11.6, 1.4, 2.3), m("hierro"))
        for x in (-9.6, -4.8, 0, 4.8, 9.6):
            t.remache((x, y, -2.3), 0.95)
    t.emblema((0, -7.7, -2.1), 1.1)
    l.aro((8.0, -6.6, -2.8), 1.9, 0.5, m("oscuro"), giro(x=90), 8, 4)
    for x, y in ((-7.4, 1.2), (8.4, 9.2), (-8.6, -10.4)):                          # flechas clavadas
        l.tronco((x, y, -1), (x - 1.4, y + 1.2, -7.4), 0.42, 0.42, m("diente"), 4, "")
        for s in (0, 90):
            l.hoja((x - 1.28, y + 1.1, -6.8), giro(z=s + 30) @ (1, 0.2, 0), 2.6, 1.7, m("diente"))


def alcaide_mango(t):
    l, m = t.l, t.m
    l.tronco((0, 0, 5.2), (0, 0, -7.2), 1.3, 1.3, m("cuero"), 7, "")
    for z in (3.4, 0.4, -2.6, -5.4):
        l.tronco((0, 0, z + 0.35), (0, 0, z - 0.35), 1.5, 1.5, m("oscuro"), 7, "ab")
    l.bolita((0, 0, 6.2), 2.0, m("oro"))
    l.tronco((0, 0, -6.6), (0, 0, -8.6), 2.0, 1.5, m("oscuro"), 8, "ab")


def alcaide_bola(t):
    """Una bola de presidiario con púas, y su cadena. Origen, donde se une al mango; cuelga hacia abajo."""
    t.eslabones([(0, 0.6, 0), (0, -3, 0), (0, -7.6, 0)], 1.5, n=5)
    l, c = t.l, np.array((0, -15, 0), float)
    l.bola(c, 7.5, t.m("hierro"), 6, 11)
    l.aro(c, 7.35, 0.85, t.m("oscuro"), None, 11, 4)
    l.aro((0, -7.8, 0), 1.3, 0.5, t.m("oscuro"), giro(x=90), 6, 4)
    puas = [(math.cos(a), 0, math.sin(a)) for a in np.radians(np.arange(0, 360, 45))] + [(0, -1, 0)]
    puas += [(0.75 * math.cos(a), s * 0.66, 0.75 * math.sin(a)) for s in (-1, 1) for a in np.radians(np.arange(45 * (s > 0), 360, 90))]
    for d in puas:
        d = unitario(d)
        t.pincho(c + d * 6.9, c + d * 11.0, 1.7, n=4)


# --- La Saetera: manda sobre los arqueros. Alta y delgada, no deja que se le acerquen -----------------------------------
SAETERA = {
    "hueso": {"c": (255, 255, 255), "dibujo": moteado((220, 210, 184), (242, 236, 216), 1.2, 0.1), "brillo": 0.25},
    "negro": {"c": (22, 20, 32)},
    "capa": {"c": (255, 255, 255), "dibujo": tela((30, 44, 92), (56, 80, 146))},
    "forro": {"c": (30, 36, 70), "dibujo": grano}, "bordado": {"c": (226, 176, 74), "dibujo": grano, "brillo": 0.3},
    "ribete": {"c": (198, 206, 226), "metal": 0.5, "brillo": 0.5},
    "cuero": {"c": (84, 54, 48), "brillo": 0.2, "dibujo": grano},
    "madera": {"c": (92, 50, 42), "brillo": 0.35, "dibujo": lambda x, y, z, g: 0.86 + 0.2 * np.abs(np.sin(x * 2.1 + y * 0.35 + z * 1.3))},
    "cuerda": {"c": (226, 232, 240)},
    "pluma": {"c": (206, 58, 70), "dibujo": lambda x, y, z, g: 0.8 + 0.3 * azar(x, y * 2, z, 0.8)},
    "hierro": {"c": (150, 156, 170), "metal": 0.6, "brillo": 0.6}, "oro": ORO,
    "ojo": {"c": (124, 214, 255), "luz": True},
}


def saetera_cadera(t):
    t.pon(t.bola((0, -2.4, 0.2), (5.6, 2.8, 3.8)), "hueso")
    t.pon(t.tubo([(0, -2, 0.4), (0, 4, 1)], (1.9, 1.7)), "hueso", 0.6)
    t.l.torno([(-1.1, 6.6), (-0.8, 7.1), (1.3, 7.1), (1.6, 6.4)], t.m("cuero"), 12)
    t.l.caja((0, 0.3, -7.2), (1.7, 1.7, 0.6), t.m("oro"), sin="s", canto=0.45)
    for k in range(11):                                                             # el faldón, en jirones
        a = 2 * math.pi * (k + 0.5) / 11
        if abs(math.degrees(a) - 270) < 20:
            continue
        x, z, largo = math.cos(a), math.sin(a), (13, 9.6, 11.6)[k % 3]
        t.pon(t.tubo([(x * 5, 0.2, z * 4.6), (x * 7.0, -largo * 0.6, z * 6.4 + 0.2), (x * 8.0, -largo, z * 7.4 + 0.6)], (1.9, 1.8, 0.4)), "capa", 0.7)


def saetera_torso(t):
    t.pon(t.tubo([(0, -1.5, 1.0), (0, 6, 1.6), (0, 15.4, 1.4)], (1.9, 1.7, 1.9)), "hueso")   # la columna
    for k in range(5):
        y, r = 4.8 + k * 2.5, 5.2 + k * 0.55
        for s in (-1, 1):
            t.pon(t.tubo([(0, y + 1, 2.6), (s * r, y + 0.6, 1.4), (s * r * 0.92, y - 0.4, -2.4), (s * 1.0, y - 0.9, -4.4)], (0.9, 0.95, 0.9, 0.75)), "hueso")
    t.pon(t.tubo([(0, 4, -4.4), (0, 15, -4.4)], (1.1, 1.3)), "hueso")
    t.pon(t.bloque((0, 10.6, 0), (6.9, 3.5, 5.0), 2.2), "cuero", 0.3)
    t.emblema((0, 11, -5.6), 0.78)
    t.pon(t.tubo([(-8, 15.8, 0.6), (0, 16.4, -1.6), (8, 15.8, 0.6)], (1.5, 1.2, 1.5)), "hueso")
    t.l.tubo([(6.4, 15.6, -4.4), (3.4, 12.0, -6.4), (-3.4, 4.2, -5.6), (-5.6, 1.6, -4.0)], [0.95] * 4, t.m("cuero"), 4, "")
    t.pon(t.bola((0, 16.8, 0.8), (8.8, 2.9, 5.8)), "capa", 0.6)
    t.l.bolita((0, 16.0, -5.2), 1.5, t.m("oro"))
    for s in (-1, 1):
        g = giro(z=-s * 18)
        t.pon(t.bola((s * 8.4, 16.5, 0.6), (4.0, 2.9, 4.4), g), "hierro", 0.2)
        with t.l.en((s * 8.9, 15.2, 0.6), g):
            t.l.torno([(-0.7, 4.2), (0, 4.7), (0.8, 4.2)], t.m("ribete"), 10)
        t.pincho((s * 9, 18.4, 0.6), (s * 12.6, 23.2, 1.5), 1.25, "hierro")
    # El carcaj, lleno.
    a, b = np.array((-3.4, 2.6, 9.0)), np.array((6.4, 19.2, 8.6))
    u = unitario(b - a)
    t.l.tronco(a, b, 2.9, 3.5, t.m("cuero"), 9, "a")
    for p, q in ((-1.6, 0.2), (-14.5, -13.3)):
        t.l.tronco(b + u * p, b + u * q, 3.9 if q > 0 else 3.4, 3.9 if q > 0 else 3.4, t.m("oro"), 9, "ab" if q < 0 else "a")
    t.l.tronco(b + u * 0.1, b + u * 0.2, 3.9, 3.9, t.m("negro"), 9, "b")
    for dx, dz, largo in ((0, 0, 9.6), (1.9, 0.6, 8.2), (-1.9, -0.4, 8.6), (0.6, 1.9, 7.6), (-0.6, -1.9, 9)):
        p = b + np.array((dx, 0, dz))
        q = p + unitario(u + np.array((dx, 0, dz)) * 0.04) * largo
        t.l.tronco(p, q, 0.42, 0.42, t.m("madera"), 4, "b")
        for k in range(3):
            n = np.cross(u, (0, 0, 1))
            n = n * math.cos(k * 2.09) + np.cross(u, n) * math.sin(k * 2.09)
            n = unitario(n)
            lado = np.cross(n, u)
            for s in (-1, 1):
                t.l.cara(q - u * 2.0 + lado * 0.95, lado * s, -u, 1.9, 3.6, t.m("pluma"), corte=lambda x, y, s=s: np.abs(y) < 1.8 - 0.5 * np.abs(x * s + 0.95))


def saetera_capa0(t):
    """El tramo de arriba de la capa. Origen, entre los hombros; cuelga hacia abajo."""
    for k in range(9):
        u = -1 + 2 * k / 8
        t.pon(t.tubo([(u * 7.0, 0.4, -1.0 + 1.4 * (1 - u * u)), (u * 8.2, -6, 0.4 + 1.3 * (1 - u * u)), (u * 9.4, -12.6, 1.4 + 1.3 * (1 - u * u))], (1.5, 1.7, 1.6)), "capa", 1.4)


def saetera_capa1(t):
    """El de abajo, con el borde roto."""
    for k in range(9):
        u = -1 + 2 * k / 8
        largo = (12.5, 8, 10.5)[k % 3]
        t.pon(t.tubo([(u * 9.3, 0.6, 1.3 * (1 - u * u)), (u * 10.6, -largo * 0.6, 1.2 + 1.3 * (1 - u * u)), (u * 11.4, -largo, 1.9 + 1.2 * (1 - u * u)), (u * 11.8, -largo - 3.4, 2.4 + 1.2 * (1 - u * u))], (1.5, 1.7, 1.5, 0.3)), "capa", 1.4)
    for x, y, a, b in ((-2, 1.2, 1, 1), (2, 1.2, 1, 1), (0, -0.8, 1, 1.3), (-1.5, -2, 0.5, 1.2), (1.5, -2, 0.5, 1.2)):  # la cara del creeper, bordada por detrás
        t.tinta(t.bloque((x * 1.45, -5.2 + y * 1.45, 5), (a * 1.45, b * 1.45, 2.8)), "bordado")


def saetera_cabeza(t):
    # La capucha, con el pico hacia atrás, y dentro la calavera.
    t.pon(t.bola((0, 6.4, 0.4), (7.6, 8.0, 7.6)), "capa")
    t.pon(t.tubo([(0, 11.4, 2), (0, 14, 6.4), (0, 12.4, 11)], (4.2, 2.6, 0.5)), "capa", 2)
    t.pon(t.tubo([(0, 0.6, 1.6), (0, -2, 1.4)], (5.4, 6.4)), "capa", 1.6)
    t.quita(t.bola((0, 5.0, -6.8), (5.4, 6.8, 5.4)))
    t.tinta(t.bola((0, 5.0, -5.6), (5.7, 7.1, 6.0)), "negro")
    borde = [(5.7 * math.sin(a), 5.2 + 7.2 * math.cos(a), -5.0 + 1.6 * abs(math.sin(a)) - 1.5 * math.cos(a)) for a in np.linspace(-2.5, 2.5, 13)]
    t.l.tubo(borde, [0.8] * len(borde), t.m("ribete"), 5, "")
    t.pon(t.bola((0, 6.8, -2.6), (4.8, 4.6, 4.5)), "hueso")
    t.pon(t.bloque((0, 3.4, -4.4), (2.8, 1.5, 2.3), 0.8), "hueso", 0.8)
    for s in (-1, 1):
        t.pon(t.bola((s * 3.0, 4.5, -5.0), (1.4, 1.0, 1.4)), "hueso", 0.6)
        t.pon(t.tubo([(s * 0.8, 8.0, -6.9), (s * 3.9, 8.5, -5.4)], (0.7, 0.6)), "hueso", 0.5)
        t.quita(t.bola((s * 2.1, 6.3, -7.0), (1.6, 1.5, 2.0)))
        t.tinta(t.bola((s * 2.1, 6.3, -6.2), (1.95, 1.85, 2.2)), "negro")
        t.l.bolita((s * 2.1, 6.2, -5.5), 1.05, t.m("ojo"))
    t.quita(t.bola((0, 4.4, -7.2), (0.6, 0.9, 0.9)))
    t.tinta(t.bola((0, 4.4, -6.6), (0.7, 0.95, 1.2)), "negro")
    t.tinta(t.bloque((0, 1.75, -6.4), (2.9, 0.3, 1.4)), "negro")
    for x in (-2.2, -1.1, 0, 1.1, 2.2):
        t.tinta(t.bloque((x, 2.3, -6.6), (0.26, 1.0, 1.4)), "negro")
    t.l.caja((0, 12.0, -6.3), (1.0, 1.3, 0.5), t.m("oro"), canto=0.3)


def saetera_mandibula(t):
    t.pon(t.tubo([(-3.3, 0.6, 0), (-2.9, -1.6, -2.4), (-1.2, -2.3, -4.9), (1.2, -2.3, -4.9), (2.9, -1.6, -2.4), (3.3, 0.6, 0)], (0.7, 0.85, 1.05, 1.05, 0.85, 0.7)), "hueso")
    t.pon(t.bloque((0, -1.3, -4.9), (2.2, 0.8, 0.9), 0.4), "hueso", 0.5)
    for x in (-1.65, -0.55, 0.55, 1.65):
        t.tinta(t.bloque((x, -0.9, -5.6), (0.26, 0.9, 1.4)), "negro")


def saetera_brazo(t):
    t.pon(t.bola((0, 0, 0), 2.3), "hueso")
    t.pon(t.tubo([(0, 0, 0), (0, -5, 0.2), (0, -10.6, 0)], (1.6, 1.3, 1.75)), "hueso", 0.6)


def saetera_ante(t):
    t.pon(t.bola((0, 0, 0), 1.7), "hueso")
    for x in (-0.95, 0.95):
        t.pon(t.tubo([(x, -0.4, 0), (x * 1.2, -9.4, -0.6)], (0.95, 0.9)), "hueso")
    t.l.torno([(-7.6, 2.3), (-2.2, 2.8)], t.m("cuero"), 9)
    for y, r in ((-2.3, 3.0), (-7.4, 2.55)):
        t.l.torno([(y - 0.45, r), (y + 0.45, r)], t.m("ribete"), 9)
        t.l.tronco((0, y - 0.45, 0), (0, y + 0.45, 0), r, r, t.m("ribete"), 9, "ab", lados=())
    t.pon(t.bola((0, -10.5, -0.8), (1.7, 1.7, 2.0)), "hueso", 0.4)
    for k in range(4):
        z = -2.6 + 1.25 * k
        t.pon(t.tubo([(0.8, -10.9, z), (1.7, -12.3, z), (0.5, -13.6, z), (-1.1, -13.0, z)], (0.66, 0.62, 0.58, 0.45)), "hueso", 0.15)
    t.pon(t.tubo([(-0.9, -10.6, -2.0), (-1.9, -12.0, -3.0)], (0.68, 0.5)), "hueso", 0.2)


def saetera_muslo(t):
    t.pon(t.bola((0, 0, 0), 2.0), "hueso")
    t.pon(t.tubo([(0, 0, 0), (0, -5, -0.4), (0, -9.6, -0.4)], (1.7, 1.45, 1.8)), "hueso", 0.5)


def saetera_cana(t):
    t.l.tronco((0, -8.6, 0.6), (0, -1.0, 0), 2.1, 2.5, t.m("cuero"), 9, "")
    t.l.torno([(-1.6, 2.6), (-1.3, 3.0), (-0.3, 3.0), (0, 2.6)], t.m("ribete"), 9)
    t.l.tronco((0, -0.2, 0), (0, 0, 0), 2.6, 2.6, t.m("negro"), 9, "b")
    t.pon(t.bola((0, 0.3, -0.6), (2.2, 2.3, 2.3)), "hierro")


def saetera_pie(t):
    t.pon(t.bola((0, 1.0, 0.2), (2.3, 2.4, 2.6)), "cuero")
    t.pon(t.bloque((0, -0.3, -1.8), (2.2, 1.5, 4.0), 1.2), "cuero", 0.6)
    t.pincho((0, -0.5, -4.8), (0, -1.1, -8.6), 1.45, "hierro")
    t.l.caja((0, -1.7, -1.6), (2.0, 0.35, 4.0), t.m("negro"), sin="a")


#: Las puntas del arco, de donde sale la cuerda, y por dónde la tensa.
PUNTA, NUCA = (0, 21.8, 5.8), 6.4


def saetera_arco(t):
    """Un arco más alto que ella. Origen, en la mano; la flecha apunta hacia delante. La cuerda va aparte."""
    l, m = t.l, t.m
    palo = [(0, 22, 5.6), (0, 20, 1.4), (0, 14, -2.6), (0, 6, -1.6), (0, 0, 0), (0, -6, -1.6), (0, -14, -2.6), (0, -20, 1.4), (0, -22, 5.6)]
    l.tubo(palo, (0.7, 1.1, 1.5, 1.6, 1.5, 1.6, 1.5, 1.1, 0.7), m("madera"), 7)
    l.tronco((0, 3, -0.8), (0, -3, -0.8), 1.95, 1.95, m("cuero"), 8)
    for s in (-1, 1):
        l.bolita((0, s * 22, 5.8), 1.35, m("oro"))
        for y, z, g in ((6.4, -1.8, 7), (14, -2.6, 20), (19.4, 0.4, 55)):
            with l.en((0, s * y, z), giro(x=-s * g)):
                l.tronco((0, -0.8, 0), (0, 0.8, 0), 1.9, 1.9, m("oro"), 7)
        t.pincho((0, s * 14, -3.6), (0, s * 17.6, -7.4), 1.0, "hueso", 5)


def saetera_cuerda(t):
    """Media cuerda. Origen, en la punta del arco."""
    t.l.tronco((0, 0, 0), (0, -PUNTA[1], NUCA - PUNTA[2]), 0.34, 0.34, t.m("cuerda"), 4, "")


def saetera_flecha(t):
    """Origen, donde se apoya en la cuerda; mide 24 y apunta hacia delante."""
    l, m = t.l, t.m
    l.tronco((0, 0, 0.6), (0, 0, -19), 0.6, 0.6, m("madera"), 6, "a")
    l.tronco((0, 0, -18.6), (0, 0, -20), 1.0, 1.0, m("oro"), 6, "ab")
    for g in (0, 90):
        for s in (-1, 1):
            n = giro(z=g) @ (s, 0, 0)
            lado = giro(z=g) @ (0, 1, 0)
            l.cara((0, 0, -22.6), lado * s * -1, (0, 0, 1), 4.8, 6, m("hierro"), corte=lambda a, b: np.abs(a) < np.where(b < 1.6, (b + 3) / 4.6, np.maximum(0, (3.4 - b) / 1.8)) * 2.4)
            l.cara((0, 0, -2.2), lado * s * -1, (0, 0, 1), 3.4, 4.4, m("pluma"), corte=lambda a, b: np.abs(a) < np.clip((b + 2.2) * 1.2, 0, 1.7))


# --- El Verdugo: manda sobre la guardia real. Rápido y de golpes muy abiertos --------------------------------------------
VERDUGO = {
    "piel": {"c": (255, 255, 255), "dibujo": moteado((148, 154, 158), (172, 176, 174), 1.4, 0.1), "brillo": 0.16},
    "cicatriz": {"c": (112, 88, 96)},
    "capucha": {"c": (62, 36, 46), "brillo": 0.18, "dibujo": lambda x, y, z, g: 0.84 + 0.3 * azar(x, y * 0.5, z, 1.2)},
    "cuero": {"c": (88, 54, 42), "brillo": 0.2, "dibujo": grano},
    "tela": {"c": (255, 255, 255), "dibujo": tela((116, 18, 30), (178, 34, 44))},
    "pano": {"c": (168, 28, 40), "dibujo": lambda x, y, z, g: 0.86 + 0.16 * np.sin(x * 1.5) + 0.06 * azar(x, y * 0.5, z, 1.0)},
    "hierro": {"c": (74, 76, 88), "metal": 0.6, "brillo": 0.6}, "filo": {"c": (206, 212, 222), "metal": 0.5, "brillo": 0.9},
    "acero": {"c": (118, 122, 136), "metal": 0.55, "brillo": 0.7, "dibujo": lambda x, y, z, g: 0.9 + 0.16 * azar(x, y, z, 1.2)},
    "madera": {"c": (78, 50, 36), "brillo": 0.2, "dibujo": lambda x, y, z, g: 0.84 + 0.24 * np.abs(np.sin(y * 0.4 + np.arctan2(z, x) * 2))},
    "negro": {"c": (18, 14, 18)}, "pincho": HUESO, "oro": ORO, "ojo": {"c": (255, 58, 44), "luz": True},
}


def verdugo_cadera(t):
    """Unos bombachos rojos y, encima, un faldellín de tiras de cuero con la punta de metal. Por delante y por detrás cuelga el paño."""
    t.pon(t.bola((0, -2.4, 0), (7.8, 5.2, 6.4)), "tela")
    for s in (-1, 1):
        t.pon(t.bola((s * 3.9, -3.4, 2.4), (4.4, 4.6, 4.8)), "tela", 1.0)
    for k in range(12):
        g = 15 + 30 * k
        if g % 180 in (75, 105):
            continue
        a = math.radians(g)
        with t.l.en((8.1 * math.cos(a), -1.4, 7.0 * math.sin(a)), giro(y=-90 - g) @ giro(x=9)):
            largo = 6.2 - (k % 2) * 0.9
            t.l.caja((0, -largo / 2, 0), (1.75, largo / 2, 0.4), t.m("cuero"), sin="ab", filo=0.22)
            t.l.caja((0, -largo - 0.5, 0), (1.95, 0.9, 0.6), t.m("hierro"))
            t.remache((0, -largo * 0.62, -0.4), 0.7, "oro")
    t.cinturon(8.7, 7.6, 1.9, 14)
    for g in (-54, 234, 0, 180, 30, 150, 62, 118):
        a = math.radians(g)
        t.remache((8.6 * math.cos(a), 0, 7.5 * math.sin(a)), 1.1, "oro", (math.cos(a), 0, math.sin(a)))
    for s in (-1, 1):                                                               # la hebilla y, detrás, la chapa de donde cuelga el otro paño
        t.l.caja((0, 0, s * 7.9), (3.2, 2.5, 0.8) if s < 0 else (4.6, 1.3, 0.7), t.m("oro"), sin="s" if s < 0 else "n", canto=0.6)


def verdugo_tela(t):
    """El taparrabos. Origen, en el cinturón."""
    l, m = t.l, t.m
    l.plancha([(-4.2, 0), (4.2, 0), (4.3, -13.6), (-4.3, -13.6)], -0.45, 0.45, m("pano"))
    l.caja((0, -13.8, 0), (4.5, 0.75, 0.75), m("oro"), filo=0.1)
    t.emblema((0, -6.6, -0.8), 0.86)


def verdugo_torso(t):
    t.pon(t.bola((0, 12.6, 0.4), (11.7, 7.6, 6.7)), "piel")
    t.pon(t.bola((0, 3.4, 0), (7.6, 8.0, 5.5)), "piel", 4)
    t.pon(t.bola((0, 20.4, 0.6), (4.4, 3.4, 4.2)), "piel", 2)
    for s in (-1, 1):
        t.pon(t.bola((s * 4.7, 13.4, -4.6), (5.1, 4.0, 3.0)), "piel", 0.7)           # pectorales
        t.pon(t.bola((s * 6.4, 18.4, 1.4), (5.4, 3.4, 4.2)), "piel", 2)               # trapecio
        t.pon(t.bola((s * 8.4, 8.6, 1.4), (3.0, 6.0, 4.4)), "piel", 1.6)             # dorsales
        for y in (7.2, 4.0, 0.9):                                                     # abdominales
            t.pon(t.bola((s * 2.15, y, -5.0), (2.15, 1.55, 1.3)), "piel", 0.4)
        t.pon(t.bola((s * 5.6, 14.4, 5.0), (4.4, 4.6, 3.0)), "piel", 1.0)            # omóplatos
        t.pon(t.bola((s * 2.6, 4.6, 4.6), (2.5, 5.6, 1.9)), "piel", 0.8)             # lumbares
    t.pon(t.bola((0, 0.2, 0), (7.7, 4.4, 6.0)), "piel", 1.0)                         # la cintura, hasta el cinturón
    t.quita(t.tubo([(0, 18.4, 8.0), (0, 11, 8.2), (0, 2, 7.6)], (1.0, 1.1, 1.0)), 0.8)
    for x, y in ((6.4, 15.0), (8.0, 13.6), (-6.2, 8.8), (-4.6, 7.4)):                # latigazos
        t.tinta(t.tubo([t.fuera(x + u * 1.2, y - u * 1.1)[0] for u in np.linspace(-2, 2, 7)], [0.45] * 7), "cicatriz")
    t.tinta(t.tubo([(-7.6, 16, -7), (-3, 9, -8)], (0.45, 0.45)), "cicatriz")
    t.tinta(t.tubo([(-5.2, 16.6, -7), (-1.4, 10.4, -8)], (0.4, 0.4)), "cicatriz")
    t.pon(t.tubo([(9.4, 18.4, -2.6), (4.6, 12.6, -7.7), (-1.2, 6.6, -6.9), (-7.4, 0.4, -3.6)], (1.35, 1.35, 1.35, 1.35)), "cuero")
    t.correa([(9.6, 20.4, 1.6), (8.4, 18.6), (5.6, 14.6), (2.4, 10.6), (-1.4, 6.4), (-4.4, 3.0), (-7.0, 0.0), (-7.9, -1.2)], 2.9, 0.9)
    p, n = t.fuera(2.4, 10.6)
    t.chapa(p + n * 0.8, n, 2.7, 0.9)
    t.emblema((3.4, 11.4, -9.2), 0.95, "hierro", "ojo")
    g = giro(z=-26)
    t.pon(t.bola((12.6, 17.6, 0.4), (6.3, 4.7, 6.3), g), "hierro", 0.2)
    with t.l.en((13.7, 15.2, 0.4), g):
        t.l.torno([(-1.2, 6.4), (0, 7.0), (1.3, 6.3)], t.m("oro"), 12)
        t.l.tronco((0, -1.2, 0), (0, -0.6, 0), 6.4, 4.4, t.m("hierro"), 12, "")
    for z in (-3.4, 0.4, 4.2):
        t.pincho((13.0, 20, z), (17.0, 26.4, z * 1.2), 1.5, "pincho")


def verdugo_cabeza(t):
    # Capucha de verdugo: con las cuencas recortadas y el faldón sobre los hombros.
    t.pon(t.bola((0, 5, -0.6), (6.0, 6.8, 6.2)), "capucha")
    t.pon(t.tubo([(0, 9, 0), (0, 12.2, 0.6)], (4.8, 3.2)), "capucha", 2)
    t.pon(t.tubo([(0, 1.6, 0), (0, -2.4, 0)], (5.4, 7.0)), "capucha", 1.6)
    for k in range(12):
        a = 2 * math.pi * k / 12
        t.pon(t.tubo([(6 * math.cos(a), -2.2, 6 * math.sin(a)), (8.2 * math.cos(a), -5.0 - (k % 2) * 1.6, 7.4 * math.sin(a))], (1.6, 0.4)), "capucha", 0.8)
    t.pon(t.bola((0, 3.4, -6.0), (1.5, 1.5, 1.2)), "capucha", 1)
    for s in (-1, 1):
        t.quita(t.bola((s * 2.7, 5.8, -6.8), (1.8, 1.25, 1.6), giro(z=s * 18)))
        t.tinta(t.bola((s * 2.7, 5.8, -6.0), (2.15, 1.6, 1.8), giro(z=s * 18)), "negro")
        with t.l.en((s * 2.6, 5.75, -5.75), giro(z=s * 18)):
            t.l.cara((0, 0, 0), (-1, 0, 0), (0, -1, 0), 2.7, 1.5, t.m("ojo"), corte=lambda a, b: (a / 1.35) ** 2 + (b / 0.75) ** 2 < 1)
        t.pon(t.tubo([(s * 1.0, 6.8, -6.8), (s * 4.8, 8.6, -5.4)], (0.85, 0.7)), "capucha", 0.3)
    t.tinta(t.bloque((0, 1.1, -6.4), (3.0, 0.5, 1.6)), "negro")
    for k in range(5):                                                              # la boca, cosida con alambre
        x = -2.4 + 1.2 * k
        t.l.tronco((x, -0.1, -6.5), (x, 2.4, -6.9), 0.42, 0.42, t.m("filo"), 4, "ab")
    t.l.aro((0, -0.9, 0), 6.7, 0.85, t.m("hierro"), None, 12, 5)
    t.l.aro((0, -2.3, -7.4), 1.3, 0.4, t.m("oro"), giro(x=90), 8, 4)


def verdugo_punta(t):
    """El pico de la capucha, que se dobla."""
    t.pon(t.tubo([(0, -0.9, 0), (0, 2.4, 0.5), (0.25, 5.2, 1.6), (0.6, 8.0, 3.4)], (3.75, 2.9, 1.8, 0.7)), "capucha")


def verdugo_brazo(t):
    t.pon(t.bola((0, -0.6, 0), (4.5, 4.7, 4.7)), "piel")
    t.pon(t.tubo([(0, -1, 0), (0, -5.6, -0.5), (0, -9.8, 0)], (3.6, 4.0, 2.8)), "piel", 1)


def verdugo_ante(t):
    t.pon(t.tubo([(0, 0, 0), (0, -3.8, -0.2), (0, -8.6, -0.8)], (2.7, 3.5, 2.4)), "piel")
    t.l.tronco((0, -8.2, -0.7), (0, -3.2, -0.2), 3.3, 4.1, t.m("cuero"), 9, "")
    for y, r, z in ((-3.1, 4.25, -0.2), (-5.7, 3.85, -0.45), (-8.2, 3.5, -0.7)):
        with t.l.en((0, 0, z)):
            t.l.torno([(y - 0.5, r), (y + 0.5, r)], t.m("hierro"), 9)
            t.l.tronco((0, y - 0.5, 0), (0, y + 0.5, 0), r, r, t.m("hierro"), 9, "ab", lados=())
    t.pon(t.bola((0, -10.8, -1), (3.0, 2.7, 3.2)), "piel", 0.6)
    for k in range(4):
        z = -3.7 + 1.7 * k
        t.pon(t.tubo([(1.7, -11.2, z), (2.3, -13.0, z), (0.4, -14.3, z), (-1.9, -13.5, z)], (1.1, 1.1, 1.0, 0.9)), "piel", 0.2)
    t.pon(t.tubo([(-2.1, -10.4, -2.6), (-2.5, -12.6, -4.0), (-0.2, -13.4, -4.7)], (1.2, 1.1, 0.8)), "piel", 0.3)


def verdugo_muslo(t):
    t.pon(t.tubo([(0, 0.4, 0), (0, -4.4, -0.6), (0, -8.8, -0.6)], (4.7, 4.5, 3.6)), "tela")


def verdugo_cana(t):
    t.pon(t.tubo([(0, 0, 0), (0, -4.0, 0.5), (0, -8.2, 0.8)], (3.55, 3.9, 3.0)), "cuero")
    t.pon(t.bola((0, 0.2, -2.9), (3.0, 3.2, 1.8)), "hierro")
    t.pincho((0, 0.2, -4.2), (0, 0.9, -7.6), 1.0, "pincho", 5)
    for y in (-3.4, -6.2):
        with t.l.en((0, 0, 0.5)):
            t.l.torno([(y - 0.5, 4.25), (y + 0.5, 4.25)], t.m("hierro"), 9)
            t.l.tronco((0, y - 0.5, 0), (0, y + 0.5, 0), 4.25, 4.25, t.m("hierro"), 9, "ab", lados=())


def verdugo_pie(t):
    t.pon(t.bola((0, 1.2, 0.4), (3.3, 2.6, 3.4)), "cuero")
    t.pon(t.bloque((0, -0.2, -2.2), (3.6, 1.9, 5.4), 1.5), "cuero", 0.6)
    t.pon(t.bloque((0, -0.4, -6.2), (3.2, 1.6, 1.8), 1.1), "hierro")
    t.l.caja((0, -2.0, -2.5), (3.4, 0.4, 5.4), t.m("negro"), sin="a")


def verdugo_hacha(t):
    """Hacha de dos filos. El origen es la mano; el mango va de arriba abajo y los filos, delante y detrás."""
    l, m = t.l, t.m
    l.tronco((0, -11, 0), (0, 25, 0), 1.3, 1.3, m("madera"), 8, "")
    for y in (-10, -4.4, 4.4, 13):
        l.torno([(y - 0.7, 1.5), (y - 0.5, 1.9), (y + 0.5, 1.9), (y + 0.7, 1.5)], m("oro"), 8)
        l.tronco((0, y - 0.7, 0), (0, y + 0.7, 0), 1.5, 1.5, m("oro"), 8, "ab")
    l.tronco((0, -4, 0), (0, 4, 0), 1.65, 1.65, m("cuero"), 8, "")
    t.pincho((0, -10.6, 0), (0, -15, 0), 1.8, "filo")
    l.caja((0, 20, 0), (2.3, 4.2, 3.2), m("hierro"), canto=0.8)
    t.pincho((0, 24, 0), (0, 31, 0), 1.9, "filo")
    for s in (-1, 1):
        l.tronco((s * 2.2, 20, 0), (s * 2.9, 20, 0), 1.9, 1.5, m("oro"), 8, "ab")
    # Cada hoja es una plancha con el filo afilado: la media luna se dibuja de perfil (x: hacia fuera; y: hacia arriba).
    fuera = arco(4.0, 0, 11.4, -62, 62, 11)
    hoja = [(1.6, -2.6), (4.4, -4.2), (7.4, -6.9), *fuera, (7.4, 6.9), (4.4, 4.2), (1.6, 2.6)]
    largo = lambda x, y: np.hypot(x - 4.0, y)
    acero, filo = np.array(VERDUGO["acero"]["c"], float), np.array(VERDUGO["filo"]["c"], float)
    for s in (-1, 1):
        with l.en((0, 20, 0), giro(y=-90 * s)):
            def pinta(x, y, P):
                r = largo(x, y)
                k = np.clip((r - 9.0) * 2.5, 0, 1)[..., None]
                c = acero * (0.92 + 0.14 * azar(x.ravel(), y.ravel(), 0 * y.ravel(), 1.2).reshape(x.shape))[..., None] * (1 - k) + filo * k
                return c * np.where(np.abs(r - 8.9) < 0.3, 0.62, 1.0)[..., None]
            # De canto recto hasta cerca del borde; el filo, aparte, se estrecha.
            alto = lambda x, y: -np.clip(largo(x, y) - 9.0, 0, 3) * 0.5
            l.plancha(hoja, -0.75, 0.75, dict(m("acero"), pinta=None), m("filo"), pinta, alto=alto, px=2)


#: modelo -> (función, centro de su lienzo respecto a la articulación, triángulos antes de juntarlos). En el orden en que se fabrican.
PIEZAS = {
    "alcaide": (ALCAIDE, {
        "cadera": (alcaide_cadera, (0, -4, 0), 270), "llaves": (alcaide_llaves, (0, -6, 0), 0), "grilletes": (alcaide_grilletes, (0, -5, 0), 0), "torso": (alcaide_torso, (0, 10, 0), 520), "cabeza": (alcaide_cabeza, (0, 8, -2), 330),
        "mandibula": (alcaide_mandibula, (0, 0, -5), 130), "brazo": (alcaide_brazo, (0, -5, 0), 110), "ante": (alcaide_ante, (0, -8, 0), 200), "muslo": (alcaide_muslo, (0, -4, 0), 90),
        "cana": (alcaide_cana, (0, -3, 0), 110), "pie": (alcaide_pie, (0, 0, -2), 150), "puerta": (alcaide_puerta, (0, 0, 0), 0), "mango": (alcaide_mango, (0, 0, 0), 0), "bola": (alcaide_bola, (0, -12, 0), 0)}),
    "saetera": (SAETERA, {
        "cadera": (saetera_cadera, (0, -6, 0), 380), "torso": (saetera_torso, (0, 10, 4), 560), "capa0": (saetera_capa0, (0, -6, 0), 130), "capa1": (saetera_capa1, (0, -7, 0), 260),
        "cabeza": (saetera_cabeza, (0, 6, 2), 440), "mandibula": (saetera_mandibula, (0, -1, -3), 130), "brazo": (saetera_brazo, (0, -5, 0), 110), "ante": (saetera_ante, (0, -7, 0), 220),
        "muslo": (saetera_muslo, (0, -5, 0), 100), "cana": (saetera_cana, (0, -4, 0), 50), "pie": (saetera_pie, (0, 0, -2), 110), "arco": (saetera_arco, (0, 0, 0), 0), "cuerda": (saetera_cuerda, (0, -11, 0), 0),
        "flecha": (saetera_flecha, (0, 0, -12), 0)}),
    "verdugo": (VERDUGO, {
        "cadera": (verdugo_cadera, (0, -4, 0), 120), "tela": (verdugo_tela, (0, -7, 0), 0), "torso": (verdugo_torso, (0, 9, 0), 540), "cabeza": (verdugo_cabeza, (0, 5, 0), 340), "punta": (verdugo_punta, (0, 3, 0), 60),
        "brazo": (verdugo_brazo, (0, -5, 0), 130), "ante": (verdugo_ante, (0, -7, 0), 230), "muslo": (verdugo_muslo, (0, -4, 0), 90), "cana": (verdugo_cana, (0, -4, 0), 160), "pie": (verdugo_pie, (0, 0, -2), 150),
        "hacha": (verdugo_hacha, (0, 8, 0), 0)}),
}


def pieza(cual, nombre):
    """La pieza acabada, en un Liso: caras, elementos(), escribir()."""
    paleta, todas = PIEZAS[cual]
    f, centro, caras = todas[nombre]
    t = Pieza(paleta, centro, caras or 4)
    f(t)
    return sangrar(t.acabar())
