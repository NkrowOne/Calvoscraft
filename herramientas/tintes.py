"""Los colores de cada tema de ventana, para lo que se dibuja fuera del juego: los calcula con las mismas fórmulas de cliente/Tinte.java, leídas de ahí."""
import colorsys
import re
from functools import cache

from generar_menu_ivy import RAIZ

JAVA = (RAIZ / "mod/src/main/java/gg/calvos/craft/cliente/Tinte.java").read_text()
#: El azul marino hacia el que tiran todos, y lo que se tiene que distinguir la letra del fondo.
MARINO, LEGIBLE, BAJO = (0x14, 0x1F, 0x40), *(float(re.search(rf"{k} = ([\d.]+)F", JAVA)[1]) for k in ("LEGIBLE", "BAJO"))


def mezcla(cuanto, a, b):
    return tuple(int(p + (q - p) * cuanto) for p, q in zip(a, b))


def de(tono, vivo, claro):
    return tuple(min(255, int(255 * v)) for v in colorsys.hsv_to_rgb(tono % 1, vivo, claro))


def noche(color, cuanto):
    return mezcla(cuanto, color, MARINO)


def luz(color):
    x = [v / 255 for v in color]
    return sum(p * (v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4) for p, v in zip((0.2126, 0.7152, 0.0722), x))


def contraste(a, b):
    """De 1, iguales, a 21, blanco sobre negro."""
    x, y = luz(a) + 0.05, luz(b) + 0.05
    return max(x, y) / min(x, y)


@cache
def tinte(nombre):
    """Los de ese tema, por su nombre en Tinte.java: tinte("BRONCE")["cabecera"]."""
    tono, vivo, claro, escena = re.search(rf"^\t{nombre}\(([\d.]+)F, ([\d.]+)F, ([\d.]+)F, (null|\"\w+\")\)", JAVA, re.M).groups()
    que = {"tono": float(tono), "vivo": float(vivo), "claro": float(claro), "de": de, "noche": noche, "max": max}
    cuentas = [(k, re.sub(r"([\d.]+)F", r"\1", v).replace("Math.max", "max")) for k, v in re.findall(r"^\t\tthis\.(\w+) = ((?:de|noche)\(.*\));", JAVA, re.M)]
    cuentas = dict(cuentas)
    # La cabecera y el cuerpo bajan de luz hasta que su letra se lea encima.
    for luz_, desde, letra, fondo in (("frente", que["claro"], "acompana", "cabecera"), ("luz", float(re.search(r"float luz = ([\d.]+)F", JAVA)[1]), "rotulo", "cuerpo")):
        que[luz_] = desde
        while contraste(eval(cuentas[letra], que), eval(cuentas[fondo], que)) < LEGIBLE:
            que[luz_] -= 0.01
    # La casilla baja hasta que se lee el número blanco de la cantidad; en los ocres es gris malva.
    malva, gris, normal, clara = (float(v) for v in re.search(r"malva = ocre \? ([\d.]+)F : tono, gris = ocre \? ([\d.]+)F : ([\d.]+)F, clara = ([\d.]+)F", JAVA).groups())
    que |= {"malva": malva, "gris": gris, "clara": clara} if 0.03 < que["tono"] < 0.14 else {"malva": que["tono"], "gris": normal, "clara": clara}
    while contraste((255, 255, 255), [v * BAJO for v in eval(cuentas["casilla"], que)]) < LEGIBLE:
        que["clara"] -= 0.01
    return {k: eval(v, que) for k, v in cuentas.items()} | {"escena": escena.strip('"')}
