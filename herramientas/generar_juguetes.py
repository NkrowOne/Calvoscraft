#!/usr/bin/env python3
"""Los juguetes del bazar que salen de la mano (Suelto.java): sus modelos, lo que se ve en la mano mientras están fuera y las piezas que solo existen en el mundo.

  python3 herramientas/generar_juguetes.py [nombres]     escribe modelos, dibujos y fichas; después, generar_escaparate.py y generar_bedrock.py

Las esculturas están en esculpir_juguetes.py. Lo de arma/ se lleva en la mano; lo de juguete/, solo se ve en el mundo.
"""
import json
import sys

import numpy as np
from PIL import Image

import esculpir_juguetes as J
import generar_iconos_objeto
from criaturas import dinosaurio, dragon_papel
from encuadrar import revisar
from escultor import RES
from generar_armas import posturas, suelto


def con_dado(dado, f):
    """Esculpida con dados de otro tamaño: más grandes, menos rectángulos."""
    def hacer():
        antes, J.DADO = J.DADO, dado
        try:
            return f()
        finally:
            J.DADO = antes
    return hacer


NADA = {"type": "minecraft:empty"}
m = lambda n: {"type": "minecraft:model", "model": f"calvoscraft:item/arma/{n}"}

#: nombre: (escultura, cómo se sujeta, lo que queda en la mano mientras está fuera: nada, otro modelo o, si es None, el mismo)
EN_MANO = {
    "avion": (J.avion, suelto(.42, alto=30), NADA), "cojin": (J.cojin, suelto(.42, alto=33), NADA), "balon": (J.balon, suelto(.5, alto=22, primera={"escala": .8}), NADA),
    "caja_sorpresa": (lambda: J.caja_sorpresa(False), suelto(.42, alto=24, primera={"escala": .85}), m("caja_sorpresa_1")), "caja_sorpresa_1": (J.caja_sorpresa, "caja_sorpresa", None),
    "tarta_nata": (con_dado(.625, J.tarta), suelto(.42, alto=27, primera={"escala": .85}), NADA),
    "cometa_tiburon": (J.cometa, suelto(.5, alto=44), m("cometa_tiburon_1")), "cometa_tiburon_1": (J.carrete, suelto(.42, alto=22), None),
    "platillo": (lambda: J.platillo(.75), suelto(.4, alto=38, primera={"escala": .8}), NADA), "bola_disco": (J.bola_disco, suelto(.42, alto=34, primera={"escala": .8}), NADA),
    "dragon_papel": (dragon_papel.desfile, suelto(.5, alto=42), NADA), "disfraz_dino": (lambda: dinosaurio.entero(True), suelto(.42, alto=46, primera={"escala": .8}), NADA),
    "tiovivo": (J.tiovivo, suelto(.42, alto=42, primera={"escala": .8}), NADA),
    "detonador": (J.detonador, suelto(.42, alto=34, primera={"escala": .8}), m("detonador_1")), "detonador_1": (lambda: J.detonador(abajo=True), "detonador", None),
    # No se vende: es lo que se queda en la cara. En Bedrock va como si fuera un casco.
    "nata": (J.nata, suelto(.42, alto=20), None),
}
#: Piezas del mundo. Los caballos, la cabeza del dragón y el disfraz puesto se mueven: los parte y los anima generar_criaturas.py. «dino» es el disfraz entero, para quien juega sin el modpack.
SUELTAS = {
    "platillo": J.platillo, "bola": lambda: J.bola_disco(sola=True), "dino": lambda: dinosaurio.entero(False), "tiovivo": lambda: J.tiovivo(True),
    "dragon_tramo": dragon_papel.tramo, "dragon_cola": dragon_papel.cola,
}


#: Lo que mide en el mundo cada uno, para Bedrock: las mismas cifras que en JuguetesDeMano.java y JuguetesGrandes.java.
EN_BEDROCK = {
    "arma/avion": .6, "arma/cojin": .5, "arma/balon": .7, "arma/tarta_nata": .6, "arma/cometa_tiburon": .9, "juguete/platillo": 1.2, "juguete/rayo_cristal": 1.5, "juguete/charco_cristal": 1.1,
    "juguete/bola": .9, "juguete/focos_cristal": 1.9, "juguete/pista_a": 2, "juguete/pista_b": 2, "juguete/dragon_tramo": 2, "juguete/dragon_cola": 2,
    "juguete/tiovivo": 2.4,
}


def ficha_fuera(n, fuera):
    """La de «nombre_1», que es la que lleva mientras el juguete está fuera (Suelto.java). En el inventario se ve como siempre."""
    return {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [{"when": ["gui", "ground", "fixed", "head", "on_shelf"], "model": m(n)}], "fallback": fuera}


def letras():
    """El tipo de letra de los nombres en el cielo (el detonador): cada punto es una luz."""
    dibujos, c = json.loads((RES.parent.parent / "calvoscraft/letras_cielo.json").read_text()), 8
    y, x = (np.mgrid[0:c, 0:c] + .5) / c * 2 - 1; r = np.hypot(x, y)
    # Una bombilla: maciza y con el borde más oscuro, para que se lea también contra el cielo de día.
    luz, tono = np.clip((1.02 - r) * 5, 0, 1) * 255, np.where(r < .62, 255, 120)
    claves, cols = list(dibujos), 10
    filas = -(-len(claves) // cols)
    alfa = np.zeros((filas * 8 * c, cols * 8 * c)); gris = np.full_like(alfa, 255)
    for i, k in enumerate(claves):
        for v, fila in enumerate(dibujos[k]):
            for u, q in enumerate(fila):
                if q == "#":
                    a, b = (i // cols * 8 + v) * c, (i % cols * 8 + u) * c
                    alfa[a:a + c, b:b + c] = luz; gris[a:a + c, b:b + c] = tono
    Image.fromarray(np.dstack([gris] * 3 + [alfa]).astype(np.uint8)).save(RES / "textures/font/cielo.png", optimize=True)
    renglones = ["".join(claves[k * cols:(k + 1) * cols]).ljust(cols, "\0") for k in range(filas)]
    (RES / "font/cielo.json").write_text(json.dumps({"providers": [{"type": "space", "advances": {" ": 6}}, {"type": "bitmap", "file": "calvoscraft:font/cielo.png", "height": 8, "ascent": 7, "chars": renglones}]}, indent=1) + "\n")


# --- Luces: láminas con dibujo translúcido ------------------------------------------------------------------------------

def lamina(n, dibujos, elementos):
    for k, im in dibujos.items():
        f = RES / f"textures/item/juguete/{k}.png"
        f.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(np.asarray(im).clip(0, 255).astype(np.uint8)).save(f, optimize=True)
    ks = list(dibujos)
    (RES / f"models/item/juguete/{n}.json").write_text(json.dumps({"textures": {**{k: f"calvoscraft:item/juguete/{k}" for k in ks}, "particle": f"calvoscraft:item/juguete/{ks[0]}"}, "elements": elementos}, separators=(",", ":")) + "\n")
    (RES / f"items/juguete/{n}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"calvoscraft:item/juguete/{n}"}}, separators=(",", ":")) + "\n")


def haz(color, n=64, arriba=.3, fuerza=190, queda=.3):
    """Un haz de luz que se abre hacia abajo y se va apagando."""
    y, x = (np.mgrid[0:n, 0:n] + .5) / n
    ancho = arriba + (1 - arriba) * y
    dentro = np.clip((1 - np.abs(x * 2 - 1) / ancho) * 5, 0, 1)
    return np.dstack([np.full((n, n), v) for v in color] + [dentro ** .8 * fuerza * (1 - (1 - queda) * y ** .8) * np.clip((1 - y) * 9, 0, 1)])


def pista(semilla, n=64, casillas=8):
    """El suelo de una discoteca: losas de colores que brillan."""
    az, c = np.random.default_rng(semilla), n // casillas
    COLORES = np.array(((255, 74, 160), (64, 214, 255), (255, 206, 70), (170, 110, 255), (110, 240, 130), (255, 122, 60)))
    im = np.zeros((n, n, 4)); im[..., 3] = 255
    antes = np.full(casillas + 1, -1)
    for i in range(casillas):
        for j in range(casillas):
            k = az.choice([q for q in range(6) if q != antes[j] and q != antes[j - 1]])
            antes[j] = k
            v, u = (np.mgrid[0:c, 0:c] + .5) / c * 2 - 1
            luz = np.where(np.maximum(abs(u), abs(v)) > .8, .34, 1.02 - .26 * np.hypot(u, v))
            im[i * c : (i + 1) * c, j * c : (j + 1) * c, :3] = COLORES[k] * (luz * az.choice((1, 1, .72)))[..., None]
    return im


def luces():
    q = lambda k, uv=(0, 0, 16, 16): {"uv": list(uv), "texture": f"#{k}"}
    cian = (130, 236, 255)
    rayo = haz(cian, arriba=.34, fuerza=170, queda=.42)
    # En Java, una sola lámina que gira hacia quien mira; en Bedrock, cuatro cruzadas.
    lamina("rayo", {"rayo": rayo}, [{"from": [-8, -8, 8], "to": [24, 24, 8], "light_emission": 15, "faces": {c: q("rayo") for c in ("north", "south")}}])
    lamina("rayo_cristal", {"rayo": rayo}, [{"from": [-8, -8, 8], "to": [24, 24, 8], "light_emission": 15, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": a}, "faces": {c: q("rayo") for c in ("north", "south")}} for a in (0, 45, -45)] + [{"from": [8, -8, -8], "to": [8, 24, 24], "light_emission": 15, "faces": {c: q("rayo") for c in ("east", "west")}}])
    n = 64; y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1; r = np.hypot(x, y)
    charco = np.dstack([np.full((n, n), v) for v in cian] + [np.where(r < .97, 70 + 130 * np.clip((r - .72) / .22, 0, 1) ** 2, 0) * np.clip((.97 - r) * 24, 0, 1)])
    lamina("charco_cristal", {"charco": charco}, [{"from": [-8, 8, -8], "to": [24, 8, 24], "light_emission": 15, "faces": {c: q("charco") for c in ("up", "down")}}])
    for k, s in (("a", 7), ("b", 21)):
        lamina(f"pista_{k}", {f"pista_{k}": pista(s)}, [{"from": [-16, 8, -16], "to": [32, 8, 32], "light_emission": 15, "faces": {"up": q(f"pista_{k}")}}])
    COLORES = {"foco_rosa": (255, 84, 170), "foco_cian": (70, 220, 255), "foco_oro": (255, 210, 84), "foco_lila": (172, 116, 255)}
    l = []
    for k in range(8):
        # Tumbado hacia -z, inclinado y girado alrededor de la bola.
        g = {"origin": [8, 8, 8], "x": (-34, -12, 16)[k % 3], "y": k * 45, "z": 0}
        t = list(COLORES)[k % 4]
        l.append({"from": [8 - 5.2, 8, -16], "to": [8 + 5.2, 8, 4.5], "light_emission": 15, "rotation": g, "faces": {"up": q(t, (0, 16, 16, 0)), "down": q(t)}})
        l.append({"from": [8, 8 - 5.2, -16], "to": [8, 8 + 5.2, 4.5], "light_emission": 15, "rotation": g, "faces": {"east": {**q(t), "rotation": 270}, "west": {**q(t), "rotation": 90}}})
    lamina("focos_cristal", {k: haz(c, 32, .2, 150, .12) for k, c in COLORES.items()}, l)


def escribe(f, ruta):
    """Las que llegan solas, sin su paleta, son lisas y llevan también la luz suave (cliente/Suaves.java)."""
    pieza = f()
    cuantos, lado = pieza[0].tallar(pieza[1]).escribir(ruta, eje=(0, 0, 0)) if isinstance(pieza, tuple) else pieza.escribir(ruta, rumbos=True)
    print(f"{ruta:22} {cuantos:5} rectángulos, dibujo de {lado}")


def main():
    pedidos = [a for a in sys.argv[1:] if not a.startswith("-")]
    for d in ("models/item", "items", "textures/item"):
        (RES / d / "juguete").mkdir(parents=True, exist_ok=True)
    for n, f in SUELTAS.items():
        if pedidos and n not in pedidos:
            continue
        escribe(f, f"juguete/{n}")
    luces()
    letras()
    for n, (f, postura, fuera) in EN_MANO.items():
        if pedidos and n not in pedidos:
            continue
        escribe(f, f"arma/{n}")
        g = RES / f"models/item/arma/{n}.json"
        d = json.loads(g.read_text())
        d["display"] = posturas(**(EN_MANO[postura][1] if isinstance(postura, str) else postura))
        d["gui_light"] = "front"
        g.write_text(json.dumps(d, separators=(",", ":")) + "\n")
    # Al final: esculpir «nombre_1» escribe también su ficha.
    for n, (_, _, fuera) in EN_MANO.items():
        if not n[-1].isdigit():
            for clave, d in ((n, m(n)), *([(f"{n}_1", ficha_fuera(n, fuera))] if fuera else [])):
                (RES / f"items/arma/{clave}.json").write_text(json.dumps({"model": d}, separators=(",", ":")) + "\n")
    revisar(pedidos)
    generar_iconos_objeto.main()


if __name__ == "__main__":
    main()
