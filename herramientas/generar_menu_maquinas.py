#!/usr/bin/env python3
"""Los dibujos de las ventanas de la Megaloot, La Veta y La Caída: la máquina, de pie en la cabecera, y lo que da, suelto por la derecha.

  python3 herramientas/generar_menu_maquinas.py [hoja.png]   con una ruta, guarda además una hoja con todos para revisarlos

Va después de esculpir_maquinas.py. Es lo mismo que hace generar_menu_suerte.py con las tragaperras, y usa sus funciones.
"""
import json
import math
import sys

import numpy as np
from PIL import Image

import generar_menu_suerte as menu
from bedrock_maquinas import numeros
from esculpir_suerte import RES, simbolo
from esculpir_suerte import dibujo as de_tragaperras
from retrato_ivy import Foto, giro

#: De atrás hacia delante, del final al principio: los dibujos de la cabecera de cada una.
SUELTOS = {
    "mega": ("corona", ("materiales", 1), ("objetos", 1), "esmeralda", "manzana", "oro"),
    "veta": (("materiales", 1), ("materiales", 2), ("materiales", 3), ("materiales", 5), ("materiales", 3), ("materiales", 5)),
    "caida": ("moneda",) * 6,
}


def dibujo(tema, i, lado):
    q = SUELTOS[tema][i]
    if q == "moneda":
        im = Image.open(RES / "textures/gui/monedas/moneda.png").convert("RGBA")
        im = im.crop(im.getbbox())
        return im.resize((lado, lado), Image.Resampling.LANCZOS)
    return simbolo(q, lado) if isinstance(q, str) else de_tragaperras(*q, lado)


class Retrato(Foto):
    def pieza(self, ruta, sitio, escala, gira=np.eye(3)):
        """Una pieza girada alrededor de su centro."""
        modelo = json.loads((RES / f"models/item/{ruta}.json").read_text())
        laminas = {}
        for k, v in modelo["textures"].items():
            im = np.asarray(Image.open(RES / f"textures/{v.split(':')[1]}.png").convert("RGBA")).astype(float)
            laminas[k] = im[:im.shape[0] // 2] if (RES / f"textures/{v.split(':')[1]}.png.mcmeta").exists() else im  # de las que parpadean, el primer fotograma
        for e in modelo["elements"]:
            suyo, eje = np.eye(3), np.full(3, 8.0)
            if "rotation" in e:
                suyo, eje = giro(e["rotation"]["axis"], math.radians(e["rotation"]["angle"])), np.array(e["rotation"]["origin"], float)
            for cara, c in e["faces"].items():
                self.cara(cara, e["from"], e["to"], laminas[c["texture"][1:]], [q / 16 for q in c["uv"]], gira @ suyo, eje, np.array(sitio) + gira @ (eje - 8) * escala - eje * escala, escala)


def mega(f):
    cabe, radio, bisagra, abierta, alto, sale, entre = numeros("MaquinaMegaloot", "CABE", "RADIO", "BISAGRA", "ABIERTA", "RODILLO", "SALE", "ENTRE")
    f.pieza("casino/mega", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/mega_botin", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/mega_tapa", (0, bisagra[0], -bisagra[1]), 1 / cabe, giro("x", math.radians(abierta)))
    for i in range(5):
        f.pieza(f"casino/rodillo_{i}", (-(i - 2) * entre, alto, -sale), 1 / cabe)


def veta(f):
    cabe, izquierda, abajo, lado, cara = numeros("MaquinaVeta", "CABE", "IZQUIERDA", "ABAJO", "LADO", "CARA")
    f.pieza("casino/veta", (0, 24 / cabe, 0), 1 / cabe)
    azar = np.random.default_rng(5)
    for i, m in enumerate((5, 3, 5, 5, 2, 3, 5, 1, 5, 3, 5, 2, 3, 5, 5, 5, 5, 3, 1, 5, 2, 5, 5, 3, 5)):
        piedra = np.full((16, 16, 4), 255.0)
        piedra[..., :3] = azar.normal(126, 7, (16, 16, 1))
        im = Image.fromarray(np.clip(piedra, 0, 255).astype(np.uint8), "RGBA").resize((64, 64), Image.Resampling.NEAREST)
        im.alpha_composite(de_tragaperras("materiales", m, 48), (8, 8))
        x, y = -(izquierda + lado * (i % 5 + 0.5)), abajo + lado * (i // 5 + 0.5)
        f.cara("north", [x - lado / 2 + 0.1, y - lado / 2 + 0.1, -cara], [x + lado / 2 - 0.1, y + lado / 2 - 0.1, -cara], np.asarray(im).astype(float), (0, 0, 1, 1))


def caida(f):
    cabe, radio, sale = numeros("MaquinaCaida", "CABE", "RADIO", "SALE")
    f.pieza("casino/caida", (0, 24 / cabe, 0), 1 / cabe)
    f.pieza("casino/bola", (1.5, 36, -sale), 1.5 * radio / 3.7)


def maquina(pinta):
    f = Retrato(menu.MAQUINA, 66, -99, math.radians(-24), math.radians(-8))
    pinta(f)
    im = f.revelar()
    im = im.crop(im.getbbox())
    e = menu.MAQUINA / max(im.size)
    im = im.resize((round(im.width * e), round(im.height * e)), Image.Resampling.LANCZOS)
    s = Image.new("RGBA", (menu.MAQUINA,) * 2)
    s.alpha_composite(im, ((menu.MAQUINA - im.width) // 2, menu.MAQUINA - im.height))
    return s


if __name__ == "__main__":
    menu.dibujo = dibujo
    menu.TEMAS += SUELTOS
    hoja = Image.new("RGB", (1530, 250 * len(SUELTOS)), (42, 38, 35))
    for i, (n, f) in enumerate((("mega", mega), ("veta", veta), ("caida", caida))):
        for clase, im, donde in (("maquina", maquina(f), (5, i * 250 + 5)), ("cabecera", menu.cabecera(n), (260, i * 250 + 45))):
            menu.guardar(f"{clase}_{n}", im)
            hoja.paste(im, donde, im)
    if len(sys.argv) > 1:
        hoja.save(sys.argv[1])
