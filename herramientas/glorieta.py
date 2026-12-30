"""La glorieta de Ivy, en la plaza (ver Ivy.java): ocho columnas de mármol con hiedra, arcos con filo de oro y una cúpula de cristal azul. Debajo, un suelo de mosaico.
4 puntos son un bloque: 12 bloques de ancho y 12 de alto. Es igual por sus ocho lados; las columnas están donde estaban las de bloques, para que a Ivy se la vea desde los mismos sitios.
"""

import json
import sys

import numpy as np
from PIL import Image, ImageDraw

from escultor import Escultura, alrededor, giro
from modelador import RES

ORO = dict(c=(236, 178, 66), brillo=0.75, metal=1, fino=18)
MARMOL = dict(c=(240, 237, 230), brillo=0.14, veta=True)
ESMALTE = dict(c=(43, 92, 158), brillo=0.6, fino=26)
BOMBILLA = dict(c=(255, 228, 156), luz=True)
HIEDRA = dict(c=(70, 146, 66), brillo=0.18, fino=12, hueco=0.8)
HIEDRA2 = dict(c=(112, 182, 82), brillo=0.18, fino=12, hueco=0.8)
RAMA = dict(c=(96, 74, 50), brillo=0.05)
FLOR = dict(c=(196, 160, 222), brillo=0.2)
FLOR2 = dict(c=(250, 244, 252), brillo=0.2)
GEMA = dict(c=(186, 140, 236), luz=True)
CRISTAL = dict(c=(120, 196, 240), alfa=70, luz=True)
CRISTAL2 = dict(c=(190, 160, 236), alfa=84, luz=True)
COLUMNAS, RADIO = 8, 21.2


def _nueva():
    return Escultura(((-24, 0, -24), (24, 48, 24)))


def _polar(e):
    x, z = e.p[..., 0], e.p[..., 2]
    return np.hypot(x, z), np.degrees(np.arctan2(x, -z))


def hoja(e, c, g, r, color):
    """Una hoja de hiedra: plana y de tres puntas."""
    for a, k in ((0, 1.0), (-42, 0.72), (42, 0.72)):
        m = g @ giro(0, 0, a)
        e.pon(e.bola(np.array(c) + m @ np.array((0, r * 0.55 * k, 0)), (r * 0.5, r * 0.85 * k, 0.42), m), color)


def hiedra(e, angulo, alto, semilla):
    """Un tallo que sube enroscado a la columna, con hojas y alguna flor."""
    azar = np.random.default_rng(semilla)
    a = np.radians(angulo)
    centro = np.array((RADIO * np.sin(a), 0, -RADIO * np.cos(a)))
    giros, puntos = alto / 13.0, []
    for t in np.linspace(0, 1, 34):
        b = 2 * np.pi * giros * t + a + semilla
        puntos.append(centro + np.array((1.75 * np.sin(b), 1.5 + t * alto, -1.75 * np.cos(b))))
    e.pon(e.tubo(puntos, [0.55 - 0.2 * k / len(puntos) for k in range(len(puntos))]), "rama")
    for k, p in enumerate(puntos):
        fuera = p - centro - np.array((0, p[1], 0))
        fuera /= np.linalg.norm(fuera)
        yaw = np.degrees(np.arctan2(-fuera[0], -fuera[2]))
        for _ in range(2 if k % 3 else 1):
            g = giro(0, yaw + azar.uniform(-40, 40), 0) @ giro(azar.uniform(-30, 10), 0, azar.uniform(-110, 110))
            hoja(e, p + fuera * 0.3 + azar.normal(0, 0.35, 3), g, azar.uniform(0.9, 1.4), "hiedra" if azar.random() < 0.6 else "hiedra2")
        if k % 5 == 2:
            q = p + fuera * 0.8
            for i in range(5):
                b = i * 2 * np.pi / 5
                lado = np.cross(fuera, (0, 1, 0))
                e.pon(e.bola(q + (lado * np.cos(b) + np.array((0, np.sin(b), 0))) * 0.7, 0.55), "flor")
            e.pon(e.bola(q + fuera * 0.3, 0.45), "flor2")


def glorieta():
    e = _nueva()
    pon = e.pon
    q, ang = _polar(e)
    y = e.p[..., 1]
    paso = 360 / COLUMNAS
    # A cuánto queda el centro del arco más cercano, medido a lo largo de la circunferencia.
    s = (np.mod(ang, paso) - paso / 2) / 57.2958 * q

    # arquería: un anillo de mármol con ocho huecos de medio punto
    hueco = np.maximum(np.hypot(s, np.maximum(y - 15.2, 0) * 0.98) - 6.1, -y)
    anillo = np.maximum(np.abs(q - RADIO) - 1.05, np.maximum(15.4 - y, y - 23.4))
    pon(np.maximum(anillo, -hueco).astype(np.float32), "marmol")
    pon(np.maximum.reduce([np.abs(q - RADIO) - 1.4, np.abs(hueco) - 0.45, 15.4 - y]).astype(np.float32), "oro")
    # cornisa: friso de esmalte entre dos molduras de oro, con bombillas
    pon(e.disco((0, 25.0, 0), 22.5, 1.7, 0.3), "esmalte")
    e.quita(e.disco((0, 25.0, 0), 19.6, 4.0))
    pon(e.aro((0, 23.4, 0), 22.4, 0.75), "oro")
    pon(e.aro((0, 23.4, 0), 19.8, 0.6), "oro")
    pon(np.maximum(np.abs(q - 21.3) - 2.2, np.abs(y - 27.2) - 0.65).astype(np.float32), "marmol")
    pon(e.aro((0, 28.0, 0), 21.8, 0.7), "oro")
    for k in range(32):
        a = np.radians((k + 0.5) * 360 / 32)
        pon(e.bola((22.6 * np.sin(a), 25.1, -22.6 * np.cos(a)), 0.8), "bombilla")

    for k in range(COLUMNAS):
        g = k * paso
        a = np.radians(g)
        x, z = RADIO * np.sin(a), -RADIO * np.cos(a)
        # basa, fuste algo más fino arriba y capitel
        pon(e.disco((x, 0.7, z), 2.6, 0.7, 0.25), "marmol")
        pon(e.aro((x, 1.7, z), 2.0, 0.55), "oro")
        pon(e.hueso((x, 1.5, z), (x, 15.4, z), 1.62, 1.32), "marmol")
        pon(e.aro((x, 13.4, z), 1.45, 0.42), "oro")
        pon(e.hueso((x, 14.0, z), (x, 16.0, z), 1.3, 2.3), "oro")
        pon(e.disco((x, 16.6, z), 2.6, 0.55, 0.2), "marmol")
        # la clave de cada arco: una hoja de hiedra de oro
        b = np.radians(g + paso / 2)
        clave = np.array((22.6 * np.sin(b), 20.9, -22.6 * np.cos(b)))
        hoja(e, clave, giro(0, -(g + paso / 2)) @ giro(0, 0, 180), 2.0, "oro")

    # nervios de la cúpula, con un remate en cada arranque
    centro, radio = (0, 27.4, 0), (20.8, 14.2, 20.8)
    cascara = e.bola(centro, radio)
    for n, (cuantos, desfase, medio, mat) in enumerate(((8, 0, 0.75, "marmol"), (8, paso / 2, 0.42, "oro"))):
        d = np.abs(np.mod(ang - desfase + 180 / cuantos, 360 / cuantos) - 180 / cuantos) / 57.2958 * q
        pon(np.maximum.reduce([np.abs(cascara) - (0.85 if n == 0 else 0.6), d - medio, 27.4 - y]).astype(np.float32), mat)
    for alto, gordo in ((34.6, 0.5), (39.0, 0.5)):
        r = radio[0] * np.sqrt(1 - ((alto - 27.4) / radio[1]) ** 2)
        pon(e.aro((0, alto, 0), r, gordo), "oro")
    for k in range(COLUMNAS):
        a = np.radians(k * paso)
        pon(e.bola((21.6 * np.sin(a), 29.6, -21.6 * np.cos(a)), 1.05), "oro")
        pon(e.hueso((21.6 * np.sin(a), 30.2, -21.6 * np.cos(a)), (21.6 * np.sin(a), 32.2, -21.6 * np.cos(a)), 0.7, 0.2), "oro")

    # linterna: un templete con una piedra encendida
    pon(e.disco((0, 41.2, 0), 3.7, 0.7, 0.3), "marmol")
    pon(e.aro((0, 41.9, 0), 3.3, 0.45), "oro")
    pon(e.bola((0, 43.4, 0), (1.5, 1.9, 1.5)), "gema")
    for k in range(6):
        a = np.radians(k * 60)
        pon(e.hueso((2.7 * np.sin(a), 41.6, -2.7 * np.cos(a)), (2.7 * np.sin(a), 44.6, -2.7 * np.cos(a)), 0.36), "oro")
    pon(e.disco((0, 45.0, 0), 3.5, 0.45, 0.2), "oro")
    pon(e.hueso((0, 45.2, 0), (0, 47.4, 0), 2.5, 0.3), "esmalte")
    pon(e.hueso((0, 47.0, 0), (0, 47.9, 0), 0.5, 0.3), "oro")

    # lámpara: un aro con ocho luces que cuelga de la linterna
    pon(e.hueso((0, 41, 0), (0, 30.4, 0), 0.32), "oro")
    pon(e.aro((0, 29.4, 0), 5.2, 0.42), "oro")
    pon(e.bola((0, 29.6, 0), 1.0), "oro")
    for k in range(8):
        a = np.radians(k * 45)
        px, pz = 5.2 * np.sin(a), -5.2 * np.cos(a)
        if k % 2 == 0:
            pon(e.hueso((0, 31.6, 0), (px, 29.6, pz), 0.26), "oro")
        pon(e.bola((px, 30.5, pz), (0.75, 1.05, 0.75)), "bombilla")

    # la hiedra trepa por columnas alternas
    for k, alto in ((0, 15), (2, 17), (4, 14), (6, 17)):
        hiedra(e, k * paso, alto, k + 1)

    v = _nueva()
    # Maciza, para que solo tenga la cara de fuera.
    d = np.maximum(v.bola(centro, (20.6, 14.0, 20.6)), 28.0 - v.p[..., 1])
    v.pon(d.astype(np.float32), "cristal")
    v.tinta(np.where(v.p[..., 1] > 39.0, -1, 1), "cristal2")
    paleta = dict(
        oro=ORO, marmol=MARMOL, esmalte=ESMALTE, bombilla=BOMBILLA, hiedra=HIEDRA, hiedra2=HIEDRA2, rama=RAMA, flor=FLOR, flor2=FLOR2, gema=GEMA, cristal=CRISTAL, cristal2=CRISTAL2,
    )
    e.tallar(paleta)
    v.tallar(paleta)
    # Desde donde se la puede mirar: alrededor, de cerca y de lejos, desde el aire y desde dentro.
    fuera = alrededor((34, 90), (7, 30, 70), 16) + alrededor((60,), (200,), 8)
    e.aligerar(fuera + [(x, 7, z) for x in (-10, 0, 10) for z in (-10, 0, 10)])
    v.aligerar(fuera)
    return e, v


# --- El suelo ------------------------------------------------------------------------------------------------------

#: 14 bloques de lado, a 16 puntos por bloque, como el resto del suelo.
LADO, MOSAICO = 14, 14 * 16


def mosaico():
    """Rosa de ocho puntas en mármol, azul y lila, con filos de oro y una orla de hojas. Teselas de un punto y lechada entre losas."""
    n = MOSAICO
    c = (n - 1) / 2
    yy, xx = np.mgrid[0:n, 0:n]
    x, y = xx - c, yy - c
    q, a = np.hypot(x, y), np.degrees(np.arctan2(x, -y)) % 360
    azar = np.random.default_rng(5)
    col = dict(
        crema=(236, 230, 218), marmol=(246, 243, 236), gris=(196, 197, 200), azul=(43, 92, 158), noche=(30, 60, 110), cielo=(120, 184, 226), lila=(172, 140, 206), lila2=(204, 180, 226),
        oro=(222, 168, 66), verde=(84, 148, 84), verde2=(122, 180, 96), pizarra=(72, 74, 84),
    )
    im, junta = np.zeros((n, n, 3)), np.zeros((n, n), bool)

    def pinta(w, nombre):
        im[w] = col[nombre]

    pinta(q < 200, "crema")
    # campo de losas en anillo, alternas
    for k, (r0, r1, partes) in enumerate(((0, 40, 16), (40, 62, 32), (62, 84, 32))):
        w = (q >= r0) & (q < r1)
        losa = np.floor(a / (360 / partes)).astype(int)
        pinta(w & ((losa + k) % 2 == 0), "marmol")
        borde = np.abs(np.mod(a + 180 / partes, 360 / partes) - 180 / partes) / 57.3 * q < 0.5
        junta |= w & (borde | (np.abs(q - r1) < 0.5))

    def punta(desfase, largo, ancho, dentro):
        """Las cuatro puntas de una estrella: rombos con una mitad clara y otra oscura."""
        t = (a - desfase + 45) % 90 - 45
        u, v = q * np.cos(np.radians(t)), q * np.sin(np.radians(t))
        w = np.abs(v) < np.where(u < dentro, ancho * u / dentro, ancho * (largo - u) / (largo - dentro))
        filo = w & ~(np.abs(v) < np.where(u < dentro, ancho * u / dentro, ancho * (largo - u) / (largo - dentro)) - 1.3)
        return w, v, filo

    for desfase, largo, ancho, dentro, claro, oscuro in ((22.5, 66, 8, 26, "lila2", "lila"), (67.5, 66, 8, 26, "lila2", "lila"), (45, 74, 12, 26, "cielo", "azul"), (0, 82, 14, 26, "azul", "noche")):
        w, v, filo = punta(desfase, largo, ancho, dentro)
        pinta(w & (v < 0), claro)
        pinta(w & (v >= 0), oscuro)
        pinta(filo, "oro")
        junta &= ~w
    # centro
    pinta(q < 15, "oro")
    pinta(q < 13.5, "marmol")
    junta &= q >= 15
    # orla: azul con una guirnalda de hiedra entre filos de oro
    pinta((q >= 84) & (q < 86.5), "oro")
    pinta((q >= 86.5) & (q < 101.5), "noche")
    onda = 94 + 3.2 * np.sin(np.radians(a * 16))
    pinta((np.abs(q - onda) < 0.9) & (q >= 86.5) & (q < 101.5), "verde")
    for k in range(32):
        t = np.radians(k * 11.25 + 5.6)
        lado = 1 if k % 2 else -1
        r = 94 - lado * 0.6
        hx, hy = r * np.sin(t), -r * np.cos(t)
        for (da, l) in ((0, 1.0), (50, 0.75), (-50, 0.75)):
            b = t + np.radians(da) + (0 if lado > 0 else np.pi)
            px, py = hx + 2.6 * l * np.sin(b), hy - 2.6 * l * np.cos(b)
            pinta((((x - px) * np.cos(b) + (y - py) * np.sin(b)) / 1.7) ** 2 + (((x - px) * np.sin(b) - (y - py) * np.cos(b)) / (3.0 * l)) ** 2 < 1, "verde2" if da == 0 else "verde")
        if k % 4 == 0:
            fx, fy = (94 + lado * 4.0) * np.sin(t), -(94 + lado * 4.0) * np.cos(t)
            pinta(np.hypot(x - fx, y - fy) < 2.0, "lila2")
            pinta(np.hypot(x - fx, y - fy) < 0.8, "marmol")
    pinta((q >= 101.5) & (q < 104), "oro")
    # borde de losas claras, para unirse al suelo de la plaza
    w = (q >= 104) & (q < 112)
    pinta(w, "marmol")
    junta |= w & (np.abs(np.mod(a + 3.75, 7.5) - 3.75) / 57.3 * q < 0.5)
    # vida: cada tesela de su tono, vetas en lo claro y lechada
    im *= (1 + azar.normal(0, 0.022, (n, n)))[..., None]
    veta = np.abs(np.sin(0.11 * x + 0.07 * y + 1.7 * np.sin(0.06 * y + 0.045 * x))) < 0.07
    clara = im.min(-1) > 200
    im[veta & clara] *= 0.93
    im[junta] = np.array(col["gris"]) * 0.92
    alfa = np.where(q < 112, 255, 0)
    return Image.fromarray(np.dstack((np.clip(im, 0, 255), alfa)).astype(np.uint8), "RGBA")


def escribir_suelo(ruta):
    im = mosaico()
    lienzo = Image.new("RGBA", (256, 256))
    lienzo.paste(im, (0, 0))
    f = RES / f"textures/item/{ruta}.png"
    f.parent.mkdir(parents=True, exist_ok=True)
    lienzo.save(f, optimize=True)
    u = 16 * MOSAICO / 256
    modelo = {
        "textures": {"t": f"calvoscraft:item/{ruta}", "particle": f"calvoscraft:item/{ruta}"},
        "elements": [{"from": [-16, 8, -16], "to": [32, 8, 32], "shade_direction_override": "up", "faces": {"up": {"uv": [0, 0, u, u], "texture": "#t"}}}],
    }
    f = RES / f"models/item/{ruta}.json"
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
    f = RES / f"items/{ruta}.json"
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/{ruta}"}}, separators=(",", ":")) + "\n")


def main(carpeta="glorieta"):
    e, v = glorieta()
    print("arcos", *e.escribir(f"{carpeta}/arcos"))
    print("cristal", *v.escribir(f"{carpeta}/cristal"))
    escribir_suelo(f"{carpeta}/suelo")


if __name__ == "__main__":
    main(*sys.argv[1:])
