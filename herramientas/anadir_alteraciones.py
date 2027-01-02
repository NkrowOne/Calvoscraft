"""Añade a las letras del juego el sostenido (♯) y el bemol (♭), con el mismo trazo redondo: sin ellos, Minecraft los pone con los suyos, mucho más pequeños."""
import math
from pathlib import Path

from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

RAIZ = Path(__file__).resolve().parent.parent
SITIOS = (RAIZ / "herramientas/letras", RAIZ / "mod/src/main/resources/assets/calvoscraft/font")


def trazo(pluma, puntos, grueso):
    """Una línea con las puntas redondas, en un solo contorno."""
    r, ida, vuelta = grueso / 2, [], []
    for i, (x, y) in enumerate(puntos):
        (ax, ay), (bx, by) = puntos[max(i - 1, 0)], puntos[min(i + 1, len(puntos) - 1)]
        a = math.atan2(by - ay, bx - ax)
        ida.append((x + r * math.sin(a), y - r * math.cos(a)))
        vuelta.append((x - r * math.sin(a), y + r * math.cos(a)))

    def punta(x, y, desde):
        return [(x + r * math.cos(desde + math.pi * k / 8), y + r * math.sin(desde + math.pi * k / 8)) for k in range(1, 8)]

    (x0, y0), (x1, y1) = puntos[:2]
    (x2, y2), (x3, y3) = puntos[-2:]
    contorno = ida + punta(x3, y3, math.atan2(y3 - y2, x3 - x2) - math.pi / 2) + vuelta[::-1] + punta(x0, y0, math.atan2(y1 - y0, x1 - x0) + math.pi / 2)
    contorno = [(round(x), round(y)) for x, y in contorno][::-1]
    pluma.moveTo(contorno[0])
    for p in contorno[1:]:
        pluma.lineTo(p)
    pluma.closePath()


def curva(*p, n=10):
    """Una curva de Bézier de cuatro puntos."""
    return [tuple(sum(c * q[k] for c, q in zip(((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3), p)) for k in (0, 1)) for t in (i / n for i in range(n + 1))]


def anadir(archivo, grueso):
    f = TTFont(archivo)
    alto = f["OS/2"].sCapHeight or 700
    m = grueso / 2 + 34
    bemol, sostenido = TTGlyphPen(None), TTGlyphPen(None)
    trazo(bemol, [(m, alto + 20), (m, grueso * .45)], grueso * .86)
    x = m + 232
    trazo(bemol, curva((m, 330), (m + 90, 440), (x + 30, 420), (x, 262)) + curva((x, 262), (x - 24, 150), (m + 90, 76), (m, grueso * .45))[1:], grueso * .86)
    for dx in (110, 282):
        trazo(sostenido, [(m + dx - 44 + 30, alto - 20), (m + dx - 44, 36)], grueso * .72)
    for y in (alto * .34, alto * .64):
        trazo(sostenido, [(m - 10, y - 26), (m + 376, y + 34)], grueso * .78)
    for nombre, letra, pluma, ancho in (("bemol", "♭", bemol, x + grueso / 2 + 26), ("sostenido", "♯", sostenido, m + 376 + grueso / 2 + 24)):
        if nombre not in f.getGlyphOrder():
            f.setGlyphOrder(f.getGlyphOrder() + [nombre])
        f["glyf"][nombre] = pluma.glyph()
        f["hmtx"][nombre] = (round(ancho), f["glyf"][nombre].xMin if hasattr(f["glyf"][nombre], "xMin") else 0)
        for t in f["cmap"].tables:
            if t.isUnicode():
                t.cmap[ord(letra)] = nombre
    f.save(archivo)


if __name__ == "__main__":
    for sitio in SITIOS:
        anadir(sitio / "fredoka.ttf", 128)
        anadir(sitio / "fredoka_fina.ttf", 74)
