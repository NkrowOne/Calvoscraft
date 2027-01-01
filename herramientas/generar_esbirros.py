#!/usr/bin/env python3
"""Los tres jefes de la guardia del Rey Creeper: el Alcaide, la Saetera y el Verdugo.

Las piezas están en esculpir_esbirros.py. Aquí se montan en su esqueleto y se dice cómo se mueven (animador.py).
De aquí salen los modelos de Java, calvoscraft/esqueletos/<cual>.json (lo que lee ciudad/Esqueleto.java) y las entidades del paquete de Bedrock.

    generar_esbirros.py                         lo escribe todo
    generar_esbirros.py --fotos CARPETA         los dibuja enteros, sin abrir el juego
    generar_esbirros.py --ver CARPETA [cual [gesto...]]   un vídeo y una hoja de fotogramas de cada gesto
"""
import sys
from pathlib import Path

import numpy as np

from animador import Figura, M
from esculpir_esbirros import PIEZAS, PUNTA, pieza


def dos_piernas(f, cadera, abre, alto_muslo, alto_cana, suela, dobla=14, vuelta=8, z=0.0):
    """Dos piernas algo dobladas, con los pies planos en el suelo. Pone la cadera a la altura que sale de ahí."""
    a, b = np.radians(dobla), np.radians(dobla * 0.9)
    f.hueso("cadera", "cuerpo", (0, suela + alto_muslo * np.cos(a) + alto_cana * np.cos(b) + cadera, 0))
    for k, s in ((0, 1), (1, -1)):
        f.hueso(f"muslo{k}", "cadera", (s * abre, -cadera, z), (dobla, -s * vuelta, 0))
        f.hueso(f"cana{k}", f"muslo{k}", (0, -alto_muslo, 0), (-dobla * 1.9, 0, 0))
        f.hueso(f"pie{k}", f"cana{k}", (0, -alto_cana, 0), (dobla * 0.9, 0, 0))
        f.pata(f"pie{k}", f"muslo{k}", f"cana{k}")


def dos_brazos(f, hombro, brazo, ante, reposo):
    """a: el del arma; b: el otro. @param reposo los grados de cada uno: brazo y antebrazo"""
    x, y, z = hombro
    for n, s in (("a", -1), ("b", 1)):
        f.hueso(f"brazo_{n}", "torso", (s * x, y, z), reposo[n][0])
        f.hueso(f"ante_{n}", f"brazo_{n}", (0, -brazo, 0), reposo[n][1])
        f.hueso(f"mano_{n}", f"ante_{n}", ante)
        f.pata(f"mano_{n}", f"brazo_{n}", f"ante_{n}", dobla=(s * 0.5, -0.3, 1), planta=False)


def poner_piezas(f, cual, donde):
    for hueso, p in donde.items():
        f.pieza(hueso, f"esbirro/{cual}_{p}", PIEZAS[cual][1][p][1])


# --- El Alcaide --------------------------------------------------------------------------------------------------------
def alcaide():
    f = Figura("alcaide", escala=1.55, ancho=2.8, alto=5.6)
    f.hueso("cuerpo", None, (0, 0, 0))
    dos_piernas(f, 0.4, 7, 7, 6.2, 2.4)
    f.hueso("torso", "cadera", (0, 4, 0))
    f.hueso("cabeza", "torso", (0, 22.6, -6))
    f.hueso("mandibula", "cabeza", (0, 0, 0))
    dos_brazos(f, (16.6, 15, 0.6), 9, (0, -13.4, -2.4), {"a": ((34, 0, -14), (38, 0, 4)), "b": ((30, 0, 16), (44, 0, -6))})
    f.hueso("mango", "mano_a", (0, 0, 0), (-66, 0, 8))
    f.hueso("bola", "mango", (0, 0, -8.4), cuelga=dict(largo=(0, -15, 0), fuerza=70, freno=6, peso=0.9, suelo=8.3))
    f.hueso("puerta", "mano_b", (0, 0, -5.6), (-76, -8, -8))
    f.hueso("llaves", "cadera", (-9.0, -1.4, -10.6), cuelga=dict(largo=(0, -8, 0), fuerza=110, freno=4, peso=0.9))
    poner_piezas(f, "alcaide", {"cadera": "cadera", "torso": "torso", "cabeza": "cabeza", "mandibula": "mandibula", "brazo_a": "brazo", "brazo_b": "brazo", "ante_a": "ante", "ante_b": "ante", "mango": "mango", "bola": "bola",
                                "puerta": "puerta", "llaves": "llaves", "muslo0": "muslo", "muslo1": "muslo", "cana0": "cana", "cana1": "cana", "pie0": "pie", "pie1": "pie"})

    # Respira con todo el cuerpo y pasa el peso de una pierna a otra.
    f.marcha("reposo", 4.0, rumbo="quieto", claves=[
        (0, {"cadera": dict(sitio=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "mandibula": (0, 0, 0), "puerta": (0, 0, 0)}),
        (0.25, {"cadera": dict(sitio=(1.3, -0.5, 0), giro=(0, 0, 1.5)), "torso": (2.5, 2, -2), "cabeza": (2, 6, 0), "brazo_a": (-3, 0, -3), "brazo_b": (-2, 0, 2), "mandibula": (-5, 0, 0)}),
        (0.5, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (-1.5, 0, 0), "cabeza": (-1, 0, 2), "brazo_a": (1, 0, 0), "brazo_b": (1, 0, 0), "mandibula": (0, 0, 0)}),
        (0.75, {"cadera": dict(sitio=(-1.3, -0.5, 0), giro=(0, 0, -1.5)), "torso": (2.5, -3, 2), "cabeza": (2, -9, 0), "brazo_a": (-3, 0, -3), "brazo_b": (-2, 0, 2), "mandibula": (-5, 0, 0)}),
        (1, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "mandibula": (0, 0, 0)})],
        retraso={"cabeza": 0.05, "brazo_a": 0.08, "brazo_b": 0.08})
    # Camina pesado: se vence hacia la pierna que apoya y todo llega un poco tarde.
    paso = lambda s: {"cadera": dict(sitio=(2.2 * s, -1.5, 0), giro=(0, 7 * s, -3 * s)), "torso": (-5, -12 * s, 5 * s), "cabeza": (4, 7 * s, -3 * s), "brazo_a": (-9 * s, 0, -3), "brazo_b": (5 * s, 0, 3)}
    alto = lambda s: {"cadera": dict(sitio=(1.4 * s, 0.1, 0), giro=(0, 0, 2 * s)), "torso": (-3, 0, 2 * s), "cabeza": (1, 0, 0)}
    f.marcha("andar", 22, 2.4, {"pie0": 0.0, "pie1": 0.5}, [(0, paso(1)), (0.25, alto(1)), (0.5, paso(-1)), (0.75, alto(-1)), (1, paso(1))], alto=3.4, apoyo=0.58, punta=16, retraso={"cabeza": 0.06, "brazo_a": 0.1, "brazo_b": 0.1})
    f.marcha("girarse", 60, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, {"cadera": dict(sitio=(1.5, -0.6, 0))}), (0.5, {"cadera": dict(sitio=(-1.5, -0.6, 0))}), (1, {"cadera": dict(sitio=(1.5, -0.6, 0))})], rumbo="giro", alto=2.6)
    f.mira("cabeza", 0.75, 25, 45).mira("torso", 0.2, 8, 14)

    # El mazazo: la bola sube por detrás de la cabeza, se queda un instante arriba y cae con todo el cuerpo detrás.
    clavado = {"cadera": dict(sitio=(0, -3.6, -4), giro=(-6, 0, 0)), "torso": (-38, 10, 0), "cabeza": (24, -6, 0), "@mano_a": dict(en=(-8, 15, -29)), "mango": M(-34, 0, 0), "@mano_b": dict(en=(27, 17, -4)), "puerta": M(14, -50, -16),
               "@pie0": (0, 0, -7), "@pie1": (0, 0, 5), "mandibula": (-16, 0, 0), "bola": (0, 0, 0)}
    f.gesto("maza", [
        (0, {}),
        (0.3, {"cadera": dict(sitio=(-1, -2.6, 1.5), giro=(0, 0, 0)), "torso": (-12, -14, 0), "cabeza": (8, 8, 0), "@mano_a": dict(en=(-19, 15, -12)), "mango": M(-20, 0, 0), "@mano_b": dict(en=(20, 20, -15)), "puerta": M(0, -14, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0), "mandibula": (0, 0, 0)}),
        (0.85, {"cadera": dict(sitio=(0, 0.9, 3.5), giro=(4, 0, 0)), "torso": (16, -20, 3), "cabeza": (4, 14, 0), "@mano_a": dict(en=(-15, 58, 6)), "mango": M(66, 0, 0), "@mano_b": dict(en=(24, 30, -12)), "puerta": M(-6, -30, -10), "@pie0": (0, 4.5, -3), "mandibula": (-10, 0, 0)}),
        (1.22, {"cadera": dict(sitio=(0, 0.6, 4.2), giro=(5, 0, 0)), "torso": (20, -24, 3), "cabeza": (2, 16, 0), "@mano_a": dict(en=(-14, 59, 10)), "mango": M(96, 0, 0), "@mano_b": dict(en=(25, 32, -10)), "puerta": M(-8, -34, -14), "@pie0": (0, 6, -5), "mandibula": (-20, 0, 0)}),
        (1.36, {"@mano_a": dict(en=(-11, 52, -18)), "mango": M(20, 0, 0), "torso": (-8, 0, 0), "@pie0": (0, 1, -7)}, "golpe"),
        (1.5, {**clavado, "mandibula": (-22, 0, 0)}, "frena"),
        (1.66, {"cadera": dict(sitio=(0, -2.4, -3.4), giro=(-4, 0, 0)), "torso": (-31, 10, 0), "cabeza": (17, -6, 0)}),
        (1.9, clavado)],
        marcas={"golpe": 1.5}, entra=0.16, ondas=0.3, mirada=0.3)
    # La bola no sale: tira de ella dos veces.
    tira = {**clavado, "cadera": dict(sitio=(0, -2.2, 1.5), giro=(4, 0, 0)), "torso": (-24, 4, 0), "cabeza": (14, 0, 0), "@mano_a": dict(en=(-9, 16.5, -27)), "mango": M(-44, 0, 0), "mandibula": (-24, 0, 0), "@mano_b": dict(en=(29, 21, -2)), "puerta": M(6, -56, -22)}
    f.gesto("clavado", [(0, clavado), (0.35, {**clavado, "cadera": dict(sitio=(0, -4.2, -4), giro=(-6, 0, 0)), "torso": (-40, 10, 0)}), (0.6, tira, "frena"), (0.78, {**tira, "torso": (-22, 6, 2), "cabeza": (16, 6, 0)}), (1.0, {**clavado, "torso": (-41, 8, 0)}),
                        (1.5, clavado)], bucle=True, entra=0.1, ondas=0.4, mirada=0.3)
    # Carga el giro y da vueltas con la bola volando.
    f.gesto("abre", [
        (0, {}),
        (0.45, {"cadera": dict(sitio=(0, -2.4, 0), giro=(0, 16, 0)), "torso": (-6, 46, 0), "cabeza": (4, -50, 0), "@mano_a": dict(en=(-26, 27, 18)), "mango": M(10, 120, 0), "brazo_b": (10, 0, 20), "@pie1": (0, 0, 5), "mandibula": (-12, 0, 0)}),
        (1.0, {"cadera": dict(sitio=(0, -3.2, 0), giro=(0, 20, 0)), "torso": (-8, 56, 0), "cabeza": (4, -60, 0), "@mano_a": dict(en=(-25, 29, 22)), "mango": M(14, 132, 0), "mandibula": (-18, 0, 0)}),
        (1.2, {"cadera": dict(sitio=(0, -2.4, 0), giro=(0, -6, 0)), "torso": (-4, -10, -6), "cabeza": (4, 0, 0), "@mano_a": dict(en=(-34, 33, -4)), "mango": M(8, 90, 0)}, "golpe")],
        marcas={"golpe": 1.2}, ondas=0.3, mirada=0.2)
    vuelta = {"cadera": dict(sitio=(0, -2, 0), giro=(0, -10, 0)), "torso": (4, -16, -12), "cabeza": (2, -14, 8), "@mano_a": dict(en=(-36, 33, -2)), "mango": M(6, 90, 0), "bola": M(0, 0, -78), "brazo_b": (-20, 0, 52), "ante_b": (-20, 0, 0), "mandibula": (-20, 0, 0)}
    f.gesto("gira", [(0, {**vuelta, "@pie0": (0, 0, 0), "@pie1": (0, 3, 0)}), (0.265, {**vuelta, "@pie0": (0, 3, 0), "@pie1": (0, 0, 0), "cadera": dict(sitio=(0, -2.8, 0), giro=(0, -10, 0))}), (0.53, {**vuelta, "@pie0": (0, 0, 0), "@pie1": (0, 3, 0)})], bucle=True, entra=0.12, ondas=0, mirada=0)
    # Detrás de la puerta: avanza encogido y acaba con un portazo.
    f.gesto("cubre", [
        (0, {}), (0.3, {"torso": (-16, -18, 0), "cabeza": (2, 16, 0), "@mano_b": dict(en=(5, 25, -25)), "puerta": M(3, 0, 0), "brazo_a": (-40, 0, -10), "ante_a": (20, 0, 0)}, "rebota"),
        (0.9, {"torso": (-18, -18, 0), "cabeza": (4, 18, 0), "@mano_b": dict(en=(5, 24, -24.4)), "puerta": M(5, 0, 0)}), (1.5, {"torso": (-16, -18, 0), "cabeza": (2, 14, 0), "@mano_b": dict(en=(5, 25, -25)), "puerta": M(3, 0, 0)})], anda=1, entra=0.15, mirada=0.5)
    f.gesto("portazo", [
        (0, {"torso": (-16, -18, 0), "cabeza": (2, 16, 0), "@mano_b": dict(en=(5, 25, -25)), "puerta": M(3, 0, 0), "brazo_a": (-40, 0, -10), "ante_a": (20, 0, 0)}),
        (0.14, {"cadera": dict(sitio=(0, -1.5, 3)), "torso": (4, 22, 0), "cabeza": (0, -20, 0), "@mano_b": dict(en=(12, 26, -14)), "puerta": M(8, 20, 0)}, "frena"),
        (0.24, {"cadera": dict(sitio=(0, -2.5, -6)), "torso": (-22, -36, 0), "cabeza": (8, 30, 0), "@mano_b": dict(en=(-1, 26, -35)), "puerta": M(-6, -8, 0), "@pie0": (0, 0, -8), "mandibula": (-22, 0, 0)}, "golpe"),
        (0.42, {"cadera": dict(sitio=(0, -2, -5)), "torso": (-18, -30, 0), "@mano_b": dict(en=(1, 26, -32)), "puerta": M(2, -4, 0)}, "rebota"),
        (0.75, {"cadera": dict(sitio=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "@mano_b": (0, 0, 0), "puerta": (0, 0, 0), "brazo_a": (0, 0, 0), "ante_a": (0, 0, 0), "@pie0": (0, 0, 0), "mandibula": (0, 0, 0)})],
        marcas={"golpe": 0.24}, entra=0.06, mirada=0.3)
    comunes(f, arma={"@mano_a": dict(en=(-24, 14, -10)), "mango": M(-30, 0, 0)}, otra={"@mano_b": dict(en=(20, 15, -13)), "puerta": M(-10, -14, 6)},
            arriba={"@mano_a": dict(en=(-25, 46, -6)), "mango": M(64, 0, 0), "@mano_b": dict(en=(27, 30, -8)), "puerta": M(0, -34, -16)}, tumbado=8.5, boca=-26)
    return f


def comunes(f, arma, otra, arriba, tumbado, boca, caida=None):
    """Lo que hacen los tres: marearse, encajar un golpe, entrar rugiendo, burlarse, caer y levantarse.
    @param arma, otra cómo quedan los brazos al marearse @param arriba al rugir @param tumbado la altura de la cadera en el suelo @param boca cuánto abre la mandíbula"""
    m = lambda v: {"mandibula": (v, 0, 0)} if "mandibula" in f.huesos else {}
    lado = lambda s, z: {**arma, **otra, "cadera": dict(sitio=(3.4 * s, -2.2, z), giro=(0, 8 * s, 3 * s)), "torso": (-20 + 3 * s, 9 * s, -9 * s), "cabeza": (-10, 16 * s, 16 * s), **m(boca * 0.5)}
    medio = lambda z: {"cadera": dict(sitio=(0, -2.8, z), giro=(0, 0, 0)), "torso": (-25, 0, 0), "cabeza": (-20, 0, 0)}
    f.gesto("mareo", [(0, lado(1, 0)), (0.3, {**medio(-2), "@pie1": (-1.5, 2.4, -2)}), (0.6, {**lado(-1, -1), "@pie1": (-2.5, 0, -3.5)}), (0.9, {**medio(1.5), "@pie0": (1.5, 2.4, 1.5)}), (1.2, {**lado(1, 1), "@pie0": (2, 0, 2.5), "@pie1": (-2.5, 0, -3.5)}),
                      (1.5, {**medio(0), "@pie0": (1, 2, 1), "@pie1": (-2.5, 0, -3.5)}), (1.8, {**lado(-1, 0), "@pie0": (0, 0, 0), "@pie1": (-2.5, 0, -3.5)}), (2.1, {**medio(0), "@pie1": (-1, 2, -1.5)}), (2.4, {**lado(1, 0), "@pie1": (0, 0, 0)})],
            bucle=True, entra=0.25, ondas=0.5, mirada=0, retraso={"cabeza": 0.0})
    f.gesto("encaja", [(0, {}), (0.06, {"torso": (9, -7, 3), "cabeza": (14, 9, -4), "brazo_a": (-8, 0, -5), "brazo_b": (-8, 0, 5), "cadera": dict(sitio=(0, -0.5, 1.2)), **m(boca * 0.6)}, "frena"), (0.16, {"torso": (-4, 2, -1), "cabeza": (-5, -3, 1)}),
                       (0.34, {"torso": (0, 0, 0), "cabeza": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "cadera": dict(sitio=(0, 0, 0)), **m(0)})], suma=True)
    f.gesto("ruge", [(0, {}), (0.35, {"cadera": dict(sitio=(0, -3, 1)), "torso": (-22, 0, 0), "cabeza": (-14, 0, 0), **arma, **m(0)}), (0.62, {"cadera": dict(sitio=(0, 0.6, -1)), "torso": (16, 0, 0), "cabeza": (20, 0, 0), **arriba, **m(boca)}, "rebota"),
                     *[(0.75 + 0.08 * k, {"cabeza": (20, 5 * (-1) ** k, 3 * (-1) ** k), "torso": (16 + (-1) ** k, 0, 0)}) for k in range(9)], (1.5, {"torso": (13, 0, 0), "cabeza": (14, 0, 0), **arriba, **m(boca * 0.8)}),
                     (1.95, {"cadera": dict(sitio=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), **{k: (0, 0, 0) for k in arriba}, **m(0)})], marcas={"golpe": 0.62}, mirada=0.3, ondas=0.3)
    rie = lambda a, b: {**arriba, "torso": (a, 0, 0), "cabeza": (b, 0, 0), "cadera": dict(sitio=(0, -0.4 - a * 0.06, 0)), **m(boca * (0.9 if b > 12 else 0.35))}
    f.gesto("burla", [(0.24 * k, rie(*((12, 18) if k % 2 == 0 else (6, 8)))) for k in range(7)], bucle=True, entra=0.3, mirada=0.5)
    # Cae de rodillas, se vence hacia atrás, da contra el suelo y rebota.
    suelo = {"cuerpo": dict(giro=(86, 0, 4), sitio=(0, tumbado, -4)), "cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (4, 0, 0), "cabeza": (-6, 24, 0), "brazo_a": (-30, 0, -62), "ante_a": (-20, 0, 0), "brazo_b": (-24, 0, 58), "ante_b": (-24, 0, 0),
             "muslo0": (-6, 0, 12), "cana0": (6, 0, 0), "muslo1": (18, 0, -10), "cana1": (-30, 0, 0), "pie0": (-20, 0, 0), "pie1": (-10, 0, 0), **m(boca), **(caida or {})}
    f.gesto("muere", [
        (0, {}), (0.1, {"cuerpo": dict(giro=(6, 0, 0), sitio=(0, 0, 0)), "torso": (16, 8, 0), "cabeza": (26, 10, 0), "brazo_a": (20, 0, -30), "brazo_b": (20, 0, 30), **m(boca)}, "frena"),
        (0.5, {"cuerpo": dict(giro=(2, 0, -6), sitio=(0, -3.4, 1)), "torso": (-18, -10, 6), "cabeza": (-14, -12, 10), "brazo_a": (-26, 0, -8), "brazo_b": (-22, 0, 8), "muslo0": (34, 0, 4), "cana0": (-52, 0, 0), "pie0": (18, 0, 0), "muslo1": (26, 0, -4), "cana1": (-44, 0, 0), "pie1": (18, 0, 0)}),
        (0.72, {"cuerpo": dict(giro=(12, 0, 0), sitio=(0, -3, 1)), "torso": (8, 0, 0), "cabeza": (10, 0, 0)}),
        (1.08, {**suelo, "brazo_a": (40, 0, -50), "brazo_b": (40, 0, 46)}, "golpe"),
        (1.22, {"cuerpo": dict(giro=(80, 0, 4), sitio=(0, tumbado + 2.6, -4)), "cabeza": (16, 20, 0), "muslo0": (14, 0, 12), "muslo1": (34, 0, -10)}, "frena"), (1.38, suelo, "golpe"), (1.46, {"cuerpo": dict(giro=(84.6, 0, 4), sitio=(0, tumbado + 0.6, -4))}), (1.56, suelo)],
        marcas={"golpe": 1.08}, planta=False, entra=0.08, ondas=0, mirada=0)
    f.gesto("levanta", [
        (0, suelo), (0.25, {"cuerpo": dict(giro=(80, 0, 4), sitio=(0, tumbado, -4)), "torso": (-16, 0, 0), "cabeza": (-24, 0, 0)}),
        (0.7, {"cuerpo": dict(giro=(34, 0, 2), sitio=(0, -2.0, 0)), "torso": (-34, 0, 0), "cabeza": (-10, 0, 0), "brazo_a": (-36, 0, -16), "brazo_b": (-36, 0, 16), "muslo0": (52, 0, 4), "cana0": (-70, 0, 0), "pie0": (-10, 0, 0), "muslo1": (56, 0, -4), "cana1": (-76, 0, 0), "pie1": (-10, 0, 0)}),
        (1.05, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, -3.6, 0)), "torso": (-26, 0, 0), "cabeza": (10, 0, 0), "muslo0": (36, 0, 0), "cana0": (-60, 0, 0), "pie0": (24, 0, 0), "muslo1": (36, 0, 0), "cana1": (-60, 0, 0), "pie1": (24, 0, 0)}),
        (1.35, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "torso": (12, 0, 0), "cabeza": (16, 0, 0), "brazo_a": (10, 0, -24), "brazo_b": (10, 0, 24), **{h + k: (0, 0, 0) for h in ("muslo", "cana", "pie") for k in "01"}, **m(boca)}, "rebota"),
        (1.8, {h: (0, 0, 0) for h in [*suelo, *m(0)] if h != "cuerpo"})], planta=False, entra=0.1, ondas=0.2, mirada=0.2)


FIGURAS = {"alcaide": alcaide}


def mallas(cual):
    """modelo -> sus caras, con el centro del lienzo en el origen: para la vista previa."""
    salen = {}
    for p in PIEZAS[cual][1]:
        l = pieza(cual, p)
        salen[f"esbirro/{cual}_{p}"] = [{**q, "c": q["c"] - (0, 24, 0)} for q in l.caras]
    return salen


if __name__ == "__main__":
    if "--ver" in sys.argv:
        k = sys.argv.index("--ver")
        for c in sys.argv[k + 2:k + 3] or FIGURAS:
            FIGURAS[c]().ver(mallas(c), Path(sys.argv[k + 1]), gestos=sys.argv[k + 3:] or None)
