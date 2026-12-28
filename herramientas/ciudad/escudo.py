"""Convierte el logo de Calvos en un relieve de bloques: color por voto (contornos nítidos) y profundidad por zonas."""
import numpy as np
from PIL import Image, ImageDraw

# color de referencia del logo -> bloque
TONOS = [
    ((14, 40, 78), "blue_concrete", "marino"), ((8, 24, 52), "black_concrete", "negro"),
    ((42, 122, 184), "light_blue_concrete", "azul"), ((255, 255, 255), "white_wool", "blanco"), ((190, 210, 228), "clay", "hielo"),
    ((205, 212, 220), "iron_block", "plata"), ((160, 170, 184), "polished_diorite", "plata2"), ((118, 130, 150), "polished_andesite", "plata3"),
    ((238, 176, 146), "white_terracotta", "piel"), ((214, 148, 116), "stripped_jungle_log[axis=y]", "piel2"), ((160, 98, 76), "terracotta", "piel3"),
    ((112, 200, 240), "light_blue_wool", "celeste"), ((190, 234, 252), "packed_ice", "claro"), ((230, 248, 255), "white_concrete", "claro2"),
]


# Material de las escaleras y losas con las que se redondean los contornos.
REDONDO = {"clay": "light_gray_wool", "iron_block": "white_concrete", "white_terracotta": "cherry", "stripped_jungle_log[axis=y]": "jungle",
           "terracotta": "granite", "packed_ice": "light_blue_wool"}

# La cara a mano (fila 9, columna 34 con lado 84): a este tamaño el reescalado se come el bigote.
CARA = """
.....MMMMMM.....
...MMWSSSSSMM...
..MWSSSSSSSSSM..
..MWSSSSSSSSSM..
.MWSSSSSSSSSSSM.
.MWSSSSSSSSSSSM.
.MWSSSSSSSMMMSMM
.MMMSSSMMMMSSSMM
.MSMMMSSMMSSSMSM
.MSSSMSSSSSSSMSM
MMSSSMSSSSSMSSMM
MMMSMMMMSSSMMSM_
_MMMMMMMMMMMMSM_
_MMMMSMMMMMMSSM_
_MWSSSSSSMMSSSMT
_MWSMMMSSSSSSMTT
_MWSSSSSSSSSMMTT
__MMSSSSSSMMMTTM
___MMMMMMMMMTTMM
""".split()


def leer(ruta, lado):
    """Devuelve (indices[lado, lado] con -1 = vacío, profundidad[lado, lado])."""
    im = Image.open(ruta).convert("RGBA")
    caja = im.getchannel("A").point(lambda v: 255 if v > 128 else 0).getbbox()
    m = max(caja[2] - caja[0], caja[3] - caja[1])
    cx, cy = (caja[0] + caja[2]) // 2, (caja[1] + caja[3]) // 2
    im = im.crop((cx - m // 2, cy - m // 2, cx + m - m // 2, cy + m - m // 2))
    k = 8
    a = np.asarray(im.resize((lado * k, lado * k), Image.LANCZOS)).astype(float)
    ref = np.array([t[0] for t in TONOS], float)
    peso = np.array([1.0, 0.9, 1.0])
    d = (((a[:, :, None, :3] - ref[None, None]) * peso) ** 2).sum(-1)
    clase = d.argmin(-1)
    clase[a[:, :, 3] < 128] = -1
    sal = np.full((lado, lado), -1)
    # Los trazos finos (contornos y brillos) ganan el voto aunque ocupen menos de media celda.
    extra = {"marino": 1.35, "negro": 1.35, "blanco": 1.15, "claro": 1.1}
    pesos = np.array([extra.get(t[2], 1.0) for t in TONOS])
    for j in range(lado):
        for i in range(lado):
            c = clase[j * k:(j + 1) * k, i * k:(i + 1) * k].ravel()
            if (c < 0).mean() > 0.5:
                continue
            n = np.bincount(c[c >= 0], minlength=len(TONOS)) * pesos
            sal[j, i] = n.argmax()

    if lado == 84:
        nombres = [t[2] for t in TONOS]
        letra = {"M": "negro", "S": "piel", "W": "claro2", "T": "piel2"}
        for j, fila in enumerate(CARA):
            for i, c in enumerate(fila):
                if c in letra:
                    sal[9 + j, 34 + i] = nombres.index(letra[c])
                elif c == ".":
                    sal[9 + j, 34 + i] = -1
    # Contorno en negro; el marino solo queda en las manchas grandes (la túnica).
    n = [t[2] for t in TONOS]
    mar = np.isin(sal, [n.index("marino"), n.index("negro")])
    dentro = mar.copy()
    for dy in range(-2, 3):
        for dx in range(-2, 3):
            dentro &= np.roll(np.roll(mar, dy, 0), dx, 1)
    ancho = np.zeros_like(mar)
    for dy in range(-2, 3):
        for dx in range(-2, 3):
            ancho |= np.roll(np.roll(dentro, dy, 0), dx, 1)
    sal[mar] = n.index("negro")
    borde = np.zeros_like(mar)
    for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        borde |= ~np.roll(np.roll(mar, dy, 0), dx, 1)
    sal[mar & ancho & ~borde] = n.index("marino")

    def zona(puntos):
        z = Image.new("L", (900, 900))
        ImageDraw.Draw(z).polygon(puntos, fill=255)
        return np.asarray(z.resize((lado, lado))) > 128

    # Polígonos en la vista de 900 px del logo recortado (0..900 = ancho del aro).
    e = 900 / 742
    P = lambda pts: [((x - 85) * e, (y - 75) * e * 742 / 762) for x, y in pts]
    escudo = zona(P([(512, 288), (640, 235), (690, 168), (805, 290), (830, 430), (760, 720), (640, 625), (560, 480)]))
    letras = zona(P([(212, 440), (560, 440), (585, 585), (635, 595), (625, 700), (545, 745), (280, 745), (255, 600), (215, 560)]))
    prof = np.where(sal >= 0, 2, 0)
    yy, xx = np.mgrid[0:lado, 0:lado]
    r = np.hypot(xx - lado / 2 + 0.5, yy - lado / 2 + 0.5)
    aro = (sal >= 0) & (r > lado * 0.425)
    prof[aro] = 1
    prof[letras & (sal >= 0)] = 3
    prof[escudo & (sal >= 0)] = 4
    return sal, prof


def fino(sal):
    """Duplica la resolución redondeando las diagonales (algoritmo EPX)."""
    n = sal.shape[0]
    g = np.pad(sal, 1, constant_values=-1)
    c, a, b, d, e = g[1:-1, 1:-1], g[:-2, 1:-1], g[1:-1, 2:], g[2:, 1:-1], g[1:-1, :-2]
    f = np.repeat(np.repeat(sal, 2, 0), 2, 1)
    f[0::2, 0::2] = np.where((e == a) & (e != d) & (a != b), a, c)
    f[0::2, 1::2] = np.where((a == b) & (a != e) & (b != d), b, c)
    f[1::2, 0::2] = np.where((d == e) & (d != b) & (e != a), e, c)
    f[1::2, 1::2] = np.where((b == d) & (b != a) & (d != e), d, c)
    return f


def esquina(material, faltan):
    """Bloque visto desde el norte al que le faltan esquinas: faltan = {'ai','ad','bi','bd'} (arriba/abajo, izquierda/derecha)."""
    m = REDONDO.get(material, material)
    if faltan == {"ai", "ad"}:
        return f"{m}_slab[type=bottom]"
    if faltan == {"bi", "bd"}:
        return f"{m}_slab[type=top]"
    if len(faltan) != 1:
        return material
    q = next(iter(faltan))
    return f"{m}_stairs[facing={'west' if q[1] == 'i' else 'east'},half={'bottom' if q[0] == 'a' else 'top'},shape=straight]"


if __name__ == "__main__":
    import sys
    from pathlib import Path
    A = Path(sys.argv[2]) / "assets/minecraft/textures/block"
    for lado in (84,):
        s, p = leer(sys.argv[1], lado)
        im = Image.new("RGB", (lado * 16, lado * 16), (40, 44, 56))
        tx = {}
        for i, t in enumerate(TONOS):
            n = t[1].split("[")[0]
            f = A / f"{n}.png"
            f = f if f.exists() else A / "snow.png"
            tx[i] = Image.open(f).convert("RGB").crop((0, 0, 16, 16))
        for j in range(lado):
            for i in range(lado):
                if s[j, i] >= 0:
                    im.paste(tx[s[j, i]], (i * 16, j * 16))
        im.resize((800, 800), Image.LANCZOS).save(f"{sys.argv[3]}/esc{lado}.png")
