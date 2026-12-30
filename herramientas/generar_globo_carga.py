#!/usr/bin/env python3
"""El globo de carga que aterriza en el mundo salvaje (mod/.../juego/Carga.java): bloques normales, igual en Java y en Bedrock.

Se escribe en globo_carga.json: cada bloque, con las posiciones que ocupa contadas desde el centro del suelo de la cesta. El cofre está justo encima.
"""
import json
import sys

import numpy as np

from generar_juegos import ANG, RAD, RAIZ, XC, Y, ZC, Escena

BOCA, ALTO = 9, 25  # dónde empieza y dónde acaba la tela
GAJOS = 12


def radio(y):
    """El perfil de la tela: una lágrima del revés, ancha arriba y recogida en la boca."""
    t = (y - BOCA) / (ALTO - BOCA)
    return np.where((t < 0) | (t > 1), 0, 7.4 * np.sin(np.pi * np.clip(t, 0, 1) ** 0.78 * 0.93 + 0.2) ** 0.8 + 0.2)


def globo():
    e = Escena(26)
    r = radio(Y)
    dentro = (RAD <= r) & (Y >= BOCA) & (Y < ALTO)
    hueco = np.zeros_like(dentro)
    # Solo la piel: lo de dentro queda vacío, abierto por la boca.
    for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
        hueco |= ~np.roll(dentro, (dx, dy, dz), (0, 1, 2))
    piel = dentro & hueco
    gajo = np.floor((ANG + 360 / GAJOS / 2) % 360 / (360 / GAJOS)).astype(int)
    e.pinta(piel, "white_wool")
    e.pinta(piel & (gajo % 2 == 0), "blue_wool")
    # La franja del medio y los remates, en dorado.
    e.pinta(piel & (Y == 16), "yellow_wool")
    e.pinta(piel & (Y == 17), "yellow_wool")
    e.pinta(piel & (Y >= ALTO - 2), "yellow_wool")
    e.pinta(piel & (Y == BOCA), "yellow_wool")

    # La cesta
    lado = np.maximum(np.abs(XC), np.abs(ZC))
    e.pinta((lado <= 2) & (Y == 0), "stripped_spruce_wood")
    e.pinta((lado <= 1) & (Y == 0), "spruce_planks")
    for y in (1, 2):
        e.pinta((lado == 2) & (Y == y), "bamboo_mosaic" if y == 1 else "stripped_bamboo_block[axis=x]")
        e.pinta((np.abs(XC) == 2) & (lado == 2) & (Y == y), "bamboo_mosaic" if y == 1 else "stripped_bamboo_block[axis=z]")
    for x in (-2, 2):
        for z in (-2, 2):
            for y in (1, 2, 3):
                e.pon(x, y, z, "stripped_spruce_log[axis=y]")
            for y in range(4, BOCA + 1):
                e.pon(x, y, z, "iron_chain[axis=y]")
    # La entrada, al sur
    for y in (1, 2):
        e.pon(0, y, 2, "air")
    e.pon(-1, 2, 2, "lantern[hanging=false]")
    e.pon(1, 2, 2, "lantern[hanging=false]")
    # El quemador, colgado de dos vigas
    for x in (-1, 0, 1):
        e.pon(x, 4, -2, "air")
    for d in (-1, 1):
        e.pon(d, 5, 0, "iron_bars[east=true,west=true]")
        e.pon(0, 5, d, "iron_bars[north=true,south=true]")
        e.pon(2 * d, 5, 0, "iron_bars[east=%s,west=%s,north=true,south=true]" % (str(d < 0).lower(), str(d > 0).lower()))
        e.pon(0, 5, 2 * d, "iron_bars[north=%s,south=%s,east=true,west=true]" % (str(d > 0).lower(), str(d < 0).lower()))
        for s in (-1, 1):
            e.pon(2 * d, 5, s, "iron_bars[north=true,south=true]")
            e.pon(s, 5, 2 * d, "iron_bars[east=true,west=true]")
    e.pon(0, 5, 0, "blast_furnace[facing=south,lit=true]")
    e.pon(0, 6, 0, "campfire[lit=true,signal_fire=true,waterlogged=false,facing=south]")
    # La carga
    e.pon(0, 1, 0, "chest[facing=south,type=single,waterlogged=false]")
    e.pon(-1, 1, -1, "barrel[facing=up,open=false]")
    e.pon(-1, 2, -1, "barrel[facing=south,open=false]")
    e.pon(1, 1, -1, "hay_block[axis=y]")
    e.pon(0, 1, -1, "barrel[facing=south,open=false]")
    # Los sacos de lastre
    for x, z, m in ((-3, 0, "east"), (3, 0, "west"), (0, -3, "south")):
        e.pon(x, 1, z, "brown_wool")
        e.pon(x, 2, z, "tripwire_hook[facing=%s,attached=false,powered=false]" % {"east": "west", "west": "east", "south": "north"}[m])
    return e


def main():
    e = globo()
    medio = e.W.shape[0] // 2
    bloques = {}
    for x, y, z in np.argwhere(e.W > 0).tolist():
        bloques.setdefault("minecraft:" + e.paleta[e.W[x, y, z]], []).extend((x - medio, y, z - medio))
    (RAIZ / "calvoscraft/globo_carga.json").write_text(json.dumps(bloques, separators=(",", ":")).replace('],"', '],\n"') + "\n")
    print(sum(map(len, bloques.values())) // 3, "bloques")
    # De lado, para comprobarlo sin abrir el juego.
    if "--ver" in sys.argv:
        letra = {"white_wool": "w", "blue_wool": "B", "yellow_wool": "y"}
        for y in range(ALTO, -1, -1):
            print("%2d " % y + "".join(letra.get(e.ver(x, y, 0), "." if e.ver(x, y, 0) == "air" else "#") for x in range(-9, 10)), "  ", "".join(letra.get(e.ver(x, y, 2), "." if e.ver(x, y, 2) == "air" else "#") for x in range(-9, 10)))


if __name__ == "__main__":
    main()
