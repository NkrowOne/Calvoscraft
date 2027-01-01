"""Los arcos de los dos portales de la plaza, esculpidos: Mundo Salvaje, de sillares viejos abrazados por una raíz; Tu Parcela, blanco, con molduras, madera y un rosal.

Misma planta los dos: dos pilares, un arco de medio punto y una viga encima que lleva el rótulo y dos faroles. Aquí, 8 puntos son un bloque; en la plaza salen algo menores (ESCALA, en ciudad/portales.py).
Se escriben con generar_portales.py. Lo que choca, en ciudad/portales.py.
"""
import numpy as np

from escultor import Escultura, alrededor, curva, giro
from glorieta import hoja

#: Medio hueco, de dónde arranca la curva y hasta dónde llega el arco por fuera.
HUECO, ARRANQUE, FUERA = 12, 16, 16.6
VIGA = 34.4

PALETA = dict(
    piedra=dict(c=(158, 156, 146), brillo=0.06),
    junta=dict(c=(84, 82, 74), brillo=0),
    musgo=dict(c=(96, 130, 58), brillo=0.05),
    raiz=dict(c=(112, 82, 54), brillo=0.08),
    viga=dict(c=(122, 84, 50), brillo=0.1),
    viga2=dict(c=(90, 60, 36), brillo=0.1),
    hoja=dict(c=(62, 122, 52), brillo=0.14, fino=12, hueco=0.8),
    hoja2=dict(c=(108, 166, 70), brillo=0.14, fino=12, hueco=0.8),
    hoja3=dict(c=(44, 92, 44), brillo=0.14, fino=12, hueco=0.8),
    flor=dict(c=(250, 246, 236), brillo=0.1),
    flor2=dict(c=(238, 176, 62), brillo=0.1),
    seta=dict(c=(190, 72, 48), brillo=0.25),
    pie=dict(c=(236, 224, 200), brillo=0.1),
    cuerda=dict(c=(198, 166, 112), brillo=0.05),
    hierro=dict(c=(62, 60, 66), brillo=0.4, metal=0.5),
    llama=dict(c=(255, 220, 146), luz=True),
    blanco=dict(c=(219, 214, 202), brillo=0.1),
    hondo=dict(c=(186, 180, 166), brillo=0.05),
    madera=dict(c=(176, 124, 74), brillo=0.14),
    madera2=dict(c=(134, 88, 50), brillo=0.14),
    rosa=dict(c=(236, 130, 160), brillo=0.15),
    rosa2=dict(c=(252, 206, 218), brillo=0.15),
    rosa3=dict(c=(206, 74, 112), brillo=0.15),
    corte=dict(c=(204, 166, 112), brillo=0.05),
    teja=dict(c=(190, 84, 58), brillo=0.1),
    tiesto=dict(c=(186, 98, 66), brillo=0.1),
    oro=dict(c=(222, 176, 84), brillo=0.5, metal=0.6, fino=18),
)


def _ruido(e, paso, semilla):
    """Ruido suave, de -1 a 1, con manchas de ese tamaño en puntos."""
    azar = np.random.default_rng(semilla)
    g = azar.uniform(-1, 1, tuple(int((e.b[k] - e.a[k]) / paso) + 3 for k in range(3)))
    q = (e.p - e.a.astype(np.float32)) / paso
    i = np.floor(q).astype(int)
    f = q - i
    f = f * f * (3 - 2 * f)
    o = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                w = (f[..., 0] if a else 1 - f[..., 0]) * (f[..., 1] if b else 1 - f[..., 1]) * (f[..., 2] if c else 1 - f[..., 2])
                o = o + w * g[i[..., 0] + a, i[..., 1] + b, i[..., 2] + c]
    return o.astype(np.float32)


def _dos(u, v, canto):
    """Distancia a un rectángulo de canto redondeado, dadas las de sus dos lados."""
    u, v = u + canto, v + canto
    return np.hypot(np.maximum(u, 0), np.maximum(v, 0)) + np.minimum(np.maximum(u, v), 0) - canto


class Arco:
    """Lo común: los ejes, el anillo del arco y las piezas que llevan los dos."""

    def __init__(self, semilla):
        self.e = Escultura(((-24, 0, -12), (24, 48, 12)))
        self.x, self.y, self.z = (self.e.p[..., k] for k in range(3))
        self.q = np.hypot(self.x, self.y - ARRANQUE)
        self.ang = np.degrees(np.arctan2(self.x, self.y - ARRANQUE))  # 0 en la clave, 90 en los arranques
        self.azar = np.random.default_rng(semilla)

    def anillo(self, r0, r1, fondo, canto=0.4):
        d = _dos(np.abs(self.q - (r0 + r1) / 2) - (r1 - r0) / 2, np.abs(self.z) - fondo, canto)
        return np.maximum(d, ARRANQUE - self.y)

    def farol(self, x, alto, z=0):
        """Cuelga de la viga con su cadena."""
        pon, e = self.e.pon, self.e
        pon(e.hilo((x, VIGA - 1, z), (x, alto + 4.6, z)), "hierro")
        pon(e.hueso((x, alto + 3.4, z), (x, alto + 4.6, z), 1.5, 0.4), "hierro")
        pon(e.bloque((x, alto + 3.2, z), (1.75, 0.3, 1.75)), "hierro")
        pon(e.bloque((x, alto + 1.5, z), (1.0, 1.5, 1.0)), "llama")
        for i in (-1, 1):
            for j in (-1, 1):
                pon(e.bloque((x + 1.25 * i, alto + 1.5, z + 1.25 * j), (0.25, 1.75, 0.25)), "hierro")
        pon(e.bloque((x, alto - 0.3, z), (1.75, 0.3, 1.75)), "hierro")
        pon(e.bloque((x, alto - 0.9, z), (0.8, 0.4, 0.8)), "hierro")

    def flor(self, c, fuera, r, petalos, centro, n=5):
        e, fuera = self.e, np.array(fuera, float)
        fuera /= np.linalg.norm(fuera)
        lado = np.cross(fuera, (0.1, 1, 0.05))
        lado /= np.linalg.norm(lado)
        otro = np.cross(lado, fuera)
        for i in range(n):
            b = i * 2 * np.pi / n
            e.pon(e.bola(np.array(c) + (lado * np.cos(b) + otro * np.sin(b)) * r * 0.75, r * 0.55), petalos)
        e.pon(e.bola(np.array(c) + fuera * r * 0.4, r * 0.42), centro)

    def tacos(self, material):
        """Los listones que unen la viga con el rótulo de cada lado."""
        for s in (-1, 1):
            self.e.pon(self.e.bloque((11.5 * s, VIGA + 0.9, 0), (0.7, 2.4, 4.6)), material)

    def rosa(self, c, fuera, r, petalo, centro):
        """Una rosa abierta: una corola redonda, otra menor más clara o más oscura y el botón."""
        c, fuera = np.array(c, float), np.array(fuera, float)
        e = self.e
        self.flor(c, fuera, r, petalo, centro, 5)
        e.pon(e.bola(c + fuera * r * 0.35, r * 0.62), petalo)
        e.pon(e.bola(c + fuera * r * 0.72, r * 0.38), centro)

    def mata(self, c, fuera, r, colores, n=7):
        """Un puñado de hojas que miran hacia fuera."""
        fuera = np.array(fuera, float)
        yaw = np.degrees(np.arctan2(-fuera[0], -fuera[2]))
        for _ in range(n):
            g = giro(0, yaw + self.azar.uniform(-55, 55), 0) @ giro(self.azar.uniform(-45, 25), 0, self.azar.uniform(-130, 130))
            hoja(self.e, np.array(c) + self.azar.normal(0, r * 0.45, 3) + fuera * 0.3, g, self.azar.uniform(0.95, 1.45), self.azar.choice(colores))


def salvaje():
    a = Arco(4)
    e, x, y, z, q, ang, pon, azar = a.e, a.x, a.y, a.z, a.q, a.ang, a.e.pon, a.azar
    fino, gordo = _ruido(e, 2.2, 1), _ruido(e, 7, 2)
    tonos = azar.uniform(0.86, 1.12, 64)

    # Pilares: un zócalo y tres hiladas de sillares, cada uno de su medida, con las aristas gastadas.
    for s in (-1, 1):
        cx = 15.8 * s
        pon(e.bloque((cx, 1.3, 0), (4.1, 1.3, 5.6), 0.5) + 0.25 * fino, "piedra")
        pon(e.bloque((cx, 3.2, 0), (3.5, 0.8, 4.9), 0.4) + 0.2 * fino, "piedra")
        for k, (y0, y1, mas) in enumerate(((3.9, 8.2, 0.15), (8.5, 12.1, -0.15), (12.4, 15.0, 0.1))):
            pon(e.bloque((cx, (y0 + y1) / 2, 0), (3.0 + mas, (y1 - y0) / 2, 4.2 + mas), 0.55) + 0.3 * fino, "piedra")
        pon(e.bloque((cx, 9, 0), (2.55, 6, 3.75)), "junta")
        # Imposta: la losa de la que arranca la curva.
        pon(e.bloque((cx, 15.7, 0), (4.0, 0.9, 5.2), 0.4) + 0.2 * fino, "piedra")
    # Dovelas: nueve, con la junta hundida y cada una un poco más fuera o más dentro.
    n = 9
    paso = 180 / n
    cual = np.clip(np.floor((ang + 90) / paso).astype(int), 0, n - 1)
    sale = np.array((0.1, -0.25, 0.25, -0.1, 0.9, -0.2, 0.2, -0.3, 0.1), np.float32)[cual]
    lejos = (paso / 2 - np.abs(np.mod(ang + 90, paso) - paso / 2)) / 57.2958 * q  # a cuánto está la junta
    d = _dos(np.abs(q - (HUECO + FUERA) / 2) - (FUERA - HUECO) / 2 - np.maximum(sale, -0.1) * 0.8, np.abs(z) - 4.1 - sale * 0.6, 0.5)
    d = np.maximum(np.maximum(d, ARRANQUE - y), 0.3 - lejos) + 0.3 * fino
    pon(d.astype(np.float32), "piedra")
    pon(a.anillo(HUECO + 0.5, FUERA - 0.6, 3.5), "junta")

    # En cada pilar, un abeto tallado; en la clave, una montaña.
    for s in (-1, 1):
        for c in (-1, 1):
            m = np.full(e.n, 99, np.float32)
            for alto, ancho, sube in ((5.0, 1.9, 2.6), (6.9, 1.6, 2.4), (8.7, 1.25, 2.3)):
                m = np.minimum(m, np.maximum(np.abs(x - 15.8 * s) - ancho * np.clip((alto + sube - y) / sube, 0, 1), alto - y))
            m = np.maximum(m, np.abs(z - 4.3 * c) - 0.55)
            pon(m, "hoja3")
    # Musgo: donde se posa el agua, arriba de cada piedra, y a manchas.
    arriba = np.gradient(np.minimum(e.d, 3), e.dado, axis=1)
    i = e.materiales.index("piedra")
    w = (e.m == i) & ((arriba > 0.75) & (gordo + 0.5 * fino > -0.1) | (gordo + 0.45 * fino > 0.55))
    e.materiales.append("musgo")
    e.m[w] = e.materiales.index("musgo")

    # Viga de tronco sin desbastar, atada al arco, con un farol en cada punta.
    pon(e.disco((0, VIGA, 0), 1.35, 18.2, 0.3, giro(0, 0, 90)) + 0.3 * fino, "viga")
    for s in (-1, 1):
        pon(e.disco((18.3 * s, VIGA, 0), 0.8, 0.5, 0, giro(0, 0, 90)), "corte")
        pon(e.disco((15.4 * s, VIGA, 0), 1.75, 0.55, 0.2, giro(0, 0, 90)), "cuerda")
        a.farol(17.2 * s, 26.6)

    a.tacos("viga2")

    # La raíz: sale del suelo, abraza el pilar izquierdo y cruza por encima hasta el hombro derecho.
    def raiz(puntos, r0, r1, n=46):
        p = curva(puntos, n)
        r = np.linspace(r0, r1, n)
        pon(e.tubo(list(p), list(r)), "raiz", 0.5)
        return p

    una = raiz([(-21.5, 0.3, -4.5), (-19.8, 2.2, -5.0), (-16.5, 5.2, -5.2), (-12.2, 8.6, -4.6), (-11.6, 11.6, 0), (-13.5, 14.0, 5.0), (-18.0, 16.6, 5.2), (-18.2, 19.6, 0.5), (-14.6, 22.6, -4.2), (-10.8, 27.6, -4.8), (-5.5, 31.6, -4.4), (0.5, 32.9, -2.2)], 1.35, 0.6, 70)
    dos = raiz([(-19.0, 0.3, 6.5), (-18.8, 3.0, 5.4), (-19.6, 7.0, 2.6), (-19.4, 11.0, -1.6), (-17.5, 14.4, -5.4), (-13.6, 18.8, -4.9), (-11.4, 22.6, -4.5)], 1.0, 0.45)
    tres = raiz([(20.8, 0.3, 4.5), (19.6, 3.0, 2.0), (19.4, 7.0, -2.4), (16.6, 10.8, -4.9), (12.6, 13.2, -4.4), (11.8, 16.4, -0.5), (13.8, 20.2, 4.4), (12.4, 25.4, 4.7), (7.0, 29.8, 4.6), (1.0, 32.6, 2.4)], 1.05, 0.5, 60)
    raiz([(-20.6, 0.2, 1.0), (-19.6, 1.8, 0.2), (-18.9, 5.0, -2.0)], 0.9, 0.6, 16)
    raiz([(22.0, 0.2, -2.0), (20.4, 1.4, -2.2), (19.4, 4.6, -1.8)], 0.8, 0.5, 16)

    # Hojas a lo largo de las raíces, más arriba que abajo, y flores blancas.
    verdes = ("hoja", "hoja", "hoja2", "hoja3")
    for p, cada, desde in ((una, 3, 24), (dos, 5, 22), (tres, 3, 20)):
        for k in range(desde, len(p), cada):
            c = p[k]
            eje = np.array((np.clip(c[0], -15.8, -15.8) if c[0] < -11 and c[1] < ARRANQUE else 15.8 if c[1] < ARRANQUE else c[0] * 0.86, c[1] if c[1] < ARRANQUE else ARRANQUE + (c[1] - ARRANQUE) * 0.86, 0))
            fuera = (c - eje) / np.linalg.norm(c - eje)
            a.mata(c + fuera * 0.5, fuera, 1.5, verdes, 4 + int(3 * k / len(p)))
            if k % (cada * 3) == 0:
                a.flor(c + fuera * 1.7, fuera, 0.95, "flor", "flor2")
    # Copete: el follaje se junta sobre la viga, a los lados del rótulo.
    for cx, cy, cz in ((-12.6, 29.6, -3.4), (-13.4, 25.6, 3.8), (13.4, 25.0, 3.6), (9.5, 30.0, -3.6), (14.4, 21.6, -3.4)):
        a.mata((cx, cy, cz), (np.sign(cx) * 0.5, 0.3, np.sign(cz)), 1.8, verdes, 7)
    # Lianas que cuelgan dentro del hueco, cortas y pegadas a los lados.
    for cx, largo, cz in ((-9.8, 6.5, -1.5), (-7.6, 3.8, 1.5), (9.6, 5.0, 1.4), (6.8, 2.8, -1.2)):
        y0 = ARRANQUE + np.sqrt(HUECO**2 - cx**2) + 0.3
        pon(e.hilo((cx, y0, cz), (cx, y0 - largo, cz)), "hoja3")
        for k in range(int(largo / 1.3)):
            g = giro(0, azar.uniform(0, 360), 0) @ giro(0, 0, 180 + azar.uniform(-50, 50))
            hoja(e, (cx, y0 - 0.8 - 1.3 * k, cz), g, 0.95, azar.choice(verdes))
    # Al pie, helechos y dos setas.
    for cx, cz in ((-20.6, -6.4), (20.4, -6.0), (20.8, 6.2), (-20.4, 4.0)):
        for k in range(9):
            b = azar.uniform(0, 2 * np.pi)
            largo = azar.uniform(2.6, 4.2)
            lado = np.array((np.cos(b), 0, np.sin(b)))
            p = [np.array((cx, 0, cz)) + lado * largo * t * 0.8 + np.array((0, largo * (1.5 * t - 1.1 * t * t) * 1.4, 0)) for t in (0, 0.35, 0.7, 1)]
            pon(e.tubo(p, (0.5, 0.55, 0.5, 0.45)), azar.choice(verdes))
    for cx, cz, h, r in ((11.4, -6.4, 2.0, 1.5), (13.4, -7.2, 1.2, 1.0), (-11.0, 6.4, 1.7, 1.3)):
        pon(e.hueso((cx, 0, cz), (cx, h, cz), 0.5), "pie")
        pon(np.maximum(e.bola((cx, h, cz), (r, r * 0.95, r)), h - y), "seta")

    def vetas(px, py, pz, _):
        v = np.sin(1.9 * py + 0.5 * np.sin(0.8 * px) + 1.3 * pz)
        return 0.9 + 0.14 * v

    azarosa = np.random.default_rng(9)

    def sillares(px, py, pz, _):
        """Cada sillar, de su tono; con motas."""
        qq, an = np.hypot(px, py - ARRANQUE), np.degrees(np.arctan2(px, py - ARRANQUE))
        k = np.where(py > ARRANQUE + 0.5, 20 + np.clip(np.floor((an + 90) / paso), 0, n - 1), np.floor(py / 4.2) + 6 * (px > 0)).astype(int)
        return tonos[k] * (1 + azarosa.normal(0, 0.035, len(px)))

    paleta = {k: dict(v) for k, v in PALETA.items()}
    paleta["piedra"]["dibujo"] = sillares
    paleta["raiz"]["dibujo"] = vetas
    paleta["viga"]["dibujo"] = lambda px, py, pz, _: 0.92 + 0.13 * np.sin(2.6 * py + 1.9 * pz + 0.6 * np.sin(0.35 * px))
    paleta["musgo"]["dibujo"] = lambda px, py, pz, _: 1 + azarosa.normal(0, 0.07, len(px))
    e.tallar(paleta)
    return e


def parcela():
    a = Arco(11)
    e, x, y, z, q, ang, pon, azar = a.e, a.x, a.y, a.z, a.q, a.ang, a.e.pon, a.azar
    for s in (-1, 1):
        cx = 15.8 * s
        # Basa de dos escalones con su bocel de madera.
        pon(e.bloque((cx, 1.1, 0), (4.2, 1.1, 5.7), 0.3), "blanco")
        pon(e.bloque((cx, 2.6, 0), (3.7, 0.5, 5.1), 0.4), "madera2")
        pon(e.bloque((cx, 3.4, 0), (3.4, 0.5, 4.7), 0.2), "blanco")
        # Fuste con un entrepaño hundido por cada lado y, dentro, una espiga de madera tallada.
        pon(e.bloque((cx, 8.6, 0), (3.0, 5.2, 4.3), 0.2), "blanco")
        for c in (-1, 1):
            hueco = e.bloque((cx, 8.7, 4.6 * c), (1.9, 3.9, 0.8), 0.0)
            e.quita(hueco)
            e.tinta(e.bloque((cx, 8.7, 4.6 * c), (2.0, 4.0, 1.4)), "hondo")
            pon(np.maximum(hueco - 0.05, -e.bloque((cx, 8.7, 4.6 * c), (1.4, 3.4, 2))) , "madera")
            # rombo con una flor
            pon(np.maximum((np.abs(x - cx) / 1.15 + np.abs(y - 8.7) / 2.3 - 1) * 1.0, np.abs(z - 3.95 * c) - 0.5).astype(np.float32), "madera")
        # Capitel: bocel, garganta que se abre y losa.
        pon(e.bloque((cx, 13.2, 0), (3.4, 0.45, 4.7), 0.4), "madera2")
        pon(e.bloque((cx, 14.1, 0), (3.3, 0.6, 4.6), 0.3), "blanco")
        pon(e.bloque((cx, 15.0, 0), (3.8, 0.5, 5.1), 0.3), "blanco")
        pon(e.bloque((cx, 15.9, 0), (4.3, 0.5, 5.6), 0.2), "blanco")
    # El arco: un anillo blanco entre dos molduras, con una faja de madera en medio y una fila de dentículos.
    pon(a.anillo(HUECO, FUERA, 4.0, 0.2), "blanco")
    pon(a.anillo(FUERA - 1.1, FUERA + 0.3, 4.8, 0.4), "blanco")
    pon(a.anillo(HUECO - 0.1, HUECO + 0.9, 4.5, 0.3), "madera")
    w = np.abs(np.mod(ang + 3.75, 7.5) - 3.75) / 57.2958 * q
    pon(np.maximum.reduce([w - 0.5, np.abs(q - 14.2) - 0.75, np.abs(z) - 4.5, ARRANQUE - y]).astype(np.float32), "madera2")
    # La clave: una casita, justo debajo del rótulo.
    pon(np.maximum.reduce([np.abs(x) - 2.1 - (y - 26.4) * 0.18, 26.4 - y, y - 33.2, np.abs(z) - 5.0]).astype(np.float32), "blanco")
    for c in (-1, 1):
        cara = np.abs(z - 5.1 * c) - 0.5
        pon(np.maximum.reduce([np.abs(x) - 1.4, 27.1 - y, y - 29.4, cara]).astype(np.float32), "madera")
        pon(np.maximum.reduce([np.abs(x) - 2.3 + (y - 29.0) * 1.0, 29.0 - y, cara - 0.3]).astype(np.float32), "teja")
        pon(np.maximum.reduce([np.abs(x) - 0.5, 27.0 - y, y - 28.5, cara - 0.3]).astype(np.float32), "viga2")
    a.tacos("madera2")
    # Viga escuadrada, con las puntas en voluta, y los faroles.
    pon(e.bloque((0, VIGA, 0), (17.6, 1.1, 1.4), 0.2), "madera")
    pon(e.bloque((0, VIGA + 1.3, 0), (18.4, 0.35, 1.9), 0.1), "madera2")
    for s in (-1, 1):
        pon(e.disco((18.0 * s, VIGA - 0.3, 0), 1.35, 1.35, 0.1, giro(90)), "madera")
        pon(e.disco((18.0 * s, VIGA - 0.3, 0), 0.55, 1.75, 0.1, giro(90)), "oro")
        a.farol(17.0 * s, 26.4)

    def tallo(puntos, r0, r1, n):
        p = curva(puntos, n)
        pon(e.tubo(list(p), list(np.linspace(r0, r1, n))), "raiz")
        return p

    # El rosal: sube por fuera del pilar izquierdo y se echa sobre el arco. En el derecho, otro más joven.
    una = tallo([(-20.6, 0.2, -3.0), (-19.6, 4.0, -4.6), (-15.8, 8.0, -5.2), (-12.4, 11.6, -4.4), (-13.0, 15.4, -5.6), (-15.6, 20.0, -4.6), (-14.0, 25.0, -4.8), (-9.4, 29.6, -5.0), (-4.2, 32.4, -4.6)], 0.7, 0.45, 70)
    dos = tallo([(-20.2, 0.2, 3.4), (-19.4, 5.0, 3.6), (-19.4, 10.0, 1.0), (-17.6, 15.6, 5.4), (-15.6, 20.0, 4.8), (-13.6, 25.2, 5.0), (-9.0, 29.8, 5.0), (-4.5, 32.0, 4.6)], 0.7, 0.45, 64)
    tres = tallo([(20.4, 0.2, -3.4), (19.4, 4.0, -4.2), (19.4, 9.0, -1.0), (17.2, 14.8, -5.6), (15.9, 18.6, -5.0), (14.2, 23.6, -4.8)], 0.6, 0.4, 50)
    cuatro = tallo([(20.0, 0.2, 3.6), (18.0, 5.0, 5.0), (13.0, 9.0, 4.6), (12.6, 13.0, 4.8), (15.6, 18.8, 5.0), (13.6, 24.6, 5.0)], 0.6, 0.4, 50)
    verdes = ("hoja", "hoja", "hoja2", "hoja3")
    rosas = (("rosa", "rosa3"), ("rosa2", "rosa"), ("rosa", "rosa3"), ("rosa3", "rosa2"))
    for p, desde, cada in ((una, 22, 3), (dos, 20, 3), (tres, 22, 4), (cuatro, 24, 4)):
        for k in range(desde, len(p), cada):
            c = p[k]
            bajo = c[1] < ARRANQUE
            eje = np.array((15.8 * np.sign(c[0]) if bajo else c[0] * 0.9, c[1] if bajo else ARRANQUE + (c[1] - ARRANQUE) * 0.9, 0))
            fuera = (c - eje) / np.linalg.norm(c - eje)
            a.mata(c + fuera * 0.3, fuera, 1.4, verdes, 4)
            if (k - desde) % (cada * 2) == 0:
                petalo, centro = rosas[(k // cada) % 4]
                a.rosa(c + fuera * 1.3 + azar.normal(0, 0.5, 3), fuera, azar.uniform(1.15, 1.5), petalo, centro)
    # Un tiesto con geranios al pie de cada pilar, por los dos lados.
    for cx, cz in ((11.6, -6.6), (-11.6, 6.6)):
        pon(e.hueso((cx, 0.6, cz), (cx, 2.0, cz), 1.1, 1.5), "tiesto")
        pon(e.disco((cx, 2.5, cz), 1.9, 0.45, 0.2), "tiesto")
        for k in range(4):
            a.mata((cx, 3.6, cz), (np.cos(k * 1.57), 0.4, np.sin(k * 1.57)), 1.2, verdes, 4)
        for k in range(5):
            b = k * 2 * np.pi / 5
            a.flor((cx + 1.3 * np.cos(b), 4.6 + 0.5 * (k % 2), cz + 1.3 * np.sin(b)), (np.cos(b), 0.7, np.sin(b)), 0.85, "flor" if k % 2 else "rosa", "flor2")
    azarosa = np.random.default_rng(9)
    paleta = {k: dict(v) for k, v in PALETA.items()}
    veta = lambda px, py, pz, _: 0.93 + 0.1 * np.sin(2.4 * py + 1.7 * pz + 0.9 * np.sin(0.4 * px))
    paleta["madera"]["dibujo"] = paleta["madera2"]["dibujo"] = veta
    paleta["blanco"]["dibujo"] = lambda px, py, pz, _: 1 + azarosa.normal(0, 0.012, len(px))
    e.tallar(paleta)
    return e


def aligerada(e):
    """Sin las caras que nadie puede ver. Con huecos de 300, el dibujo cabe en 512 x 512."""
    e.HUECOS = 300
    return e.aligerar(alrededor((34, 90), (8, 26, 60), 16) + [(0, 12, z) for z in (-20, 0, 20)] + [(0, 200, -60), (0, 200, 60)])


if __name__ == "__main__":
    import sys

    from PIL import Image

    quien, salida = sys.argv[1:3]
    e = globals()[quien]()
    vistas = [e.foto(g, h, 11) for g, h in ((0, 4), (32, 10), (180, 4))]
    im = Image.new("RGB", (sum(v.width for v in vistas), vistas[0].height))
    for k, v in enumerate(vistas):
        im.paste(v, (k * v.width, 0))
    im.save(salida, quality=90)
