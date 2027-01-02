#!/usr/bin/env python3
"""Los tres jefes de la guardia del Rey Creeper: el Alcaide, la Saetera y el Verdugo.

Las piezas están en esculpir_esbirros.py. Aquí se montan en su esqueleto y se dice cómo se mueven (animador.py).
De aquí salen los modelos de Java, calvoscraft/esqueletos/<cual>.json (lo que lee ciudad/Esqueleto.java) y las entidades del paquete de Bedrock.

    generar_esbirros.py                         lo escribe todo
    generar_esbirros.py --fotos CARPETA         los dibuja enteros, sin abrir el juego
    generar_esbirros.py --ver CARPETA [cual [gesto...]]   un vídeo y una hoja de fotogramas de cada gesto
"""
import math
import sys
from pathlib import Path

import numpy as np

from animador import Figura, M, recorre
from esculpir_esbirros import NUCA, PIEZAS, PUNTA, pieza
from modelador import RES


def dos_piernas(f, cadera, abre, alto_muslo, alto_cana, suela, dobla=14, vuelta=8, z=0.0):
    """Dos piernas algo dobladas, con los pies planos en el suelo. Pone la cadera a la altura que sale de ahí."""
    a, b = np.radians(dobla), np.radians(dobla * 0.9)
    f.hueso("cadera", "cuerpo", (0, suela + alto_muslo * np.cos(a) + alto_cana * np.cos(b) + cadera, 0))
    for k, s in ((0, 1), (1, -1)):
        f.hueso(f"muslo{k}", "cadera", (s * abre, -cadera, z), (dobla, -s * vuelta, 0))
        f.hueso(f"cana{k}", f"muslo{k}", (0, -alto_muslo, 0), (-dobla * 1.9, 0, 0))
        f.hueso(f"pie{k}", f"cana{k}", (0, -alto_cana, 0), (dobla * 0.9, 0, 0))
        f.pata(f"pie{k}", f"muslo{k}", f"cana{k}")


def brazo(f, n, hombro, largo, ante, arriba, abajo):
    """@param n a, el derecho, o b, el izquierdo @param arriba, abajo los grados del brazo y del antebrazo en reposo"""
    lado = -1 if n == "a" else 1
    f.hueso(f"brazo_{n}", "torso", (lado * hombro[0], *hombro[1:]), arriba)
    f.hueso(f"ante_{n}", f"brazo_{n}", (0, -largo, 0), abajo)
    f.hueso(f"mano_{n}", f"ante_{n}", ante)
    f.pata(f"mano_{n}", f"brazo_{n}", f"ante_{n}", dobla=(lado * 0.5, -0.3, 1), planta=False)


def girarse(f, abre, alto):
    lado = lambda s: {"cadera": dict(sitio=(s * abre, -0.6, 0))}
    f.marcha("girarse", 60, 90, {"pie0": 0.0, "pie1": 0.5}, [(0, lado(1)), (0.5, lado(-1)), (1, lado(1))], rumbo="giro", alto=alto)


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
    brazo(f, "a", (16.6, 15, 0.6), 9, (0, -13.4, -2.4), (34, 0, -14), (38, 0, 4))
    brazo(f, "b", (16.6, 15, 0.6), 9, (0, -13.4, -2.4), (30, 0, 16), (44, 0, -6))
    f.hueso("mango", "mano_a", (0, 0, 0), (-66, 0, 8))
    f.hueso("bola", "mango", (0, 0, -8.4), cuelga=dict(largo=(0, -15, 0), fuerza=70, freno=6, peso=0.9, suelo=8.3))
    f.hueso("puerta", "mano_b", (0, 0, 0), (-76, -8, -8))
    f.hueso("hoja", "puerta", (-1.5, 5.2, -6.4))  # la sujeta por detrás, por un asa: gire como gire, los nudillos no salen por delante
    f.hueso("llaves", "cadera", (-9.0, -1.4, -10.6), cuelga=dict(largo=(0, -8, 0), fuerza=110, freno=4, peso=0.9, suelo=4.5))
    f.hueso("grilletes", "cadera", (-4.6, -0.4, 12.2), cuelga=dict(largo=(0, -9, 0.4), fuerza=90, freno=4, peso=0.9, suelo=1.5))
    poner_piezas(f, "alcaide", {"cadera": "cadera", "grilletes": "grilletes", "torso": "torso", "cabeza": "cabeza", "mandibula": "mandibula", "brazo_a": "brazo", "brazo_b": "brazo", "ante_a": "ante", "ante_b": "ante", "mango": "mango", "bola": "bola",
                                "hoja": "puerta", "llaves": "llaves", "muslo0": "muslo", "muslo1": "muslo", "cana0": "cana", "cana1": "cana", "pie0": "pie", "pie1": "pie"})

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
    f.marcha("correr", 31, 4.8, {"pie0": 0.0, "pie1": 0.5}, [(0, {**paso(1), "mandibula": (-12, 0, 0)}), (0.25, {**alto(1), "torso": (-14, 0, 3), "cabeza": (10, 0, 0)}), (0.5, paso(-1)), (0.75, {**alto(-1), "torso": (-14, 0, -3), "cabeza": (10, 0, 0)}), (1, {**paso(1), "mandibula": (-12, 0, 0)})],
             alto=5, apoyo=0.42, punta=22, retraso={"cabeza": 0.05, "brazo_a": 0.08, "brazo_b": 0.08})
    girarse(f, 1.5, 2.6)
    f.mira("cabeza", 0.75, 25, 45).mira("torso", 0.2, 8, 14)

    # El mazazo: hace girar la bola por encima de la cabeza, la lleva detrás y la descarga con todo el cuerpo.
    clavado = {"cadera": dict(sitio=(0, -3.6, -4), giro=(-6, 0, 0)), "torso": (-38, -12, 0), "cabeza": (24, 8, 0), "@mano_a": dict(en=(-8, 15, -29)), "mango": M(-34, 0, 0), "@mano_b": dict(en=(27, 17, -4)), "puerta": M(14, -50, -16),
               "@pie0": (0, 0, -7), "@pie1": (0, 0, 5), "mandibula": (-16, 0, 0), "bola": dict(giro=M(48, 0, 0), peso=0.25)}
    bola = lambda rumbo, sube, peso=0.0: dict(giro=M(-90 - sube, rumbo, 0), peso=peso)  # hacia dónde tira de la cadena: 0, atrás; -90, su lado; -180, delante; -270, por encima de la cabeza
    f.gesto("maza", [
        (0, {}),
        (0.26, {"cadera": dict(sitio=(-1, -2.6, 1.5), giro=(0, 0, 0)), "torso": (-14, 16, 0), "cabeza": (10, -12, 0), "@mano_a": dict(en=(-27, 19, -6)), "mango": M(-50, 50, 0), "bola": bola(-60, -60, 0.6), "@mano_b": dict(en=(20, 20, -15)), "puerta": M(0, -14, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0), "mandibula": (0, 0, 0)}),
        (0.5, {"cadera": dict(sitio=(-0.5, -1, 2)), "torso": (2, 10, -4), "cabeza": (4, -8, 4), "@mano_a": dict(en=(-32, 42, 2)), "mango": M(40, 70, 0), "bola": bola(-70, -20)}),
        (0.66, {"cadera": dict(sitio=(0.6, 0.6, 2.6)), "torso": (6, 4, -5), "cabeza": (6, -6, 8), "@mano_a": dict(en=(-21, 57, 2)), "mango": M(80, 40, 0), "bola": bola(-125, 6), "@mano_b": dict(en=(24, 28, -13)), "puerta": M(-4, -24, -6)}),
        (0.8, {"bola": bola(-195, 18)}, "lineal"),
        (0.95, {"torso": (10, 6, -2), "@mano_a": dict(en=(-20, 58, 4)), "mango": M(86, 40, 0), "bola": bola(-270, 32), "mandibula": (-10, 0, 0)}, "lineal"),
        (1.08, {"bola": bola(-330, 14)}, "lineal"),
        (1.2, {"cadera": dict(sitio=(0, 0.6, 4.2), giro=(5, 0, 0)), "torso": (20, 22, 3), "cabeza": (2, -16, 0), "@mano_a": dict(en=(-17, 59, 9), codo=(-0.5, -0.3, 1)), "mango": M(96, 0, 0), "bola": bola(-360, -6), "@mano_b": dict(en=(25, 32, -10)), "puerta": M(-8, -34, -14), "@pie0": (0, 6, -5), "mandibula": (-20, 0, 0)}),
        (1.3, {"@mano_a": dict(en=(-16, 60, 2), codo=(-0.7, 0.1, 0.8)), "mango": M(80, 0, 0), "bola": bola(-360, 84), "torso": (12, 14, 2), "@pie0": (0, 4, -6)}, "golpe"),
        (1.37, {"@mano_a": dict(en=(-15, 54, -16), codo=(-0.9, 0.1, 0.4)), "mango": M(30, 0, 0), "bola": bola(-360, 148), "torso": (-8, 0, 0), "@pie0": (0, 1, -7)}, "lineal"),
        (1.44, {"@mano_a": dict(en=(-12, 34, -29), codo=(-0.9, -0.3, 0.1)), "mango": M(-6, 0, 0), "bola": bola(-360, 196), "torso": (-26, -8, 0)}, "lineal"),
        (1.5, {**clavado, "mandibula": (-22, 0, 0), "@mano_a": dict(clavado["@mano_a"], codo=(-0.5, -0.3, 1))}, "frena"),
        (1.66, {"cadera": dict(sitio=(0, -2.4, -3.4), giro=(-4, 0, 0)), "torso": (-31, -12, 0), "cabeza": (17, 8, 0)}),
        (1.9, clavado)],
        marcas={"golpe": 1.5}, entra=0.16, ondas=0.3, mirada=0.3)
    # La bola no sale: tira de ella dos veces.
    tira = {**clavado, "cadera": dict(sitio=(0, -2.2, 1.5), giro=(4, 0, 0)), "torso": (-24, -4, 0), "cabeza": (14, 0, 0), "@mano_a": dict(en=(-9, 16.5, -27)), "mango": M(-44, 0, 0), "mandibula": (-24, 0, 0), "@mano_b": dict(en=(29, 21, -2)), "puerta": M(6, -56, -22)}
    f.gesto("clavado", [(0, clavado), (0.35, {**clavado, "cadera": dict(sitio=(0, -4.2, -4), giro=(-6, 0, 0)), "torso": (-40, -12, 0)}), (0.6, tira, "frena"), (0.78, {**tira, "torso": (-22, -6, 2), "cabeza": (16, 6, 0)}), (1.0, {**clavado, "torso": (-41, -10, 0)}),
                        (1.5, clavado)], bucle=True, entra=0.1, ondas=0.4, mirada=0.3)
    # Carga el giro y da vueltas con la bola volando.
    f.gesto("abre", [
        (0, {}),
        (0.45, {"cadera": dict(sitio=(0, -2.4, 0), giro=(0, 16, 0)), "torso": (-6, 46, 0), "cabeza": (4, -50, 0), "@mano_a": dict(en=(-26, 27, 18)), "mango": M(10, 120, 0), "brazo_b": (10, 0, 20), "@pie1": (0, 0, 5), "mandibula": (-12, 0, 0)}),
        (1.0, {"cadera": dict(sitio=(0, -3.2, 0), giro=(0, 20, 0)), "torso": (-8, 56, 0), "cabeza": (4, -60, 0), "@mano_a": dict(en=(-25, 29, 22)), "mango": M(14, 132, 0), "mandibula": (-18, 0, 0)}),
        (1.2, {"cadera": dict(sitio=(0, -3.6, 0), giro=(0, -6, 0)), "torso": (-6, -10, 2), "cabeza": (6, 0, 0), "@mano_a": dict(en=(-33, 23, -4)), "mango": M(-4, 90, 0), "bola": dict(giro=M(0, 0, -66), peso=0.1)}, "golpe")],
        marcas={"golpe": 1.2}, ondas=0.3, mirada=0.2)
    # Con el brazo estirado hacia abajo, para que la bola pase a la altura de un jugador, y el cuerpo echado hacia el otro lado.
    vuelta = {"cadera": dict(sitio=(0.8, -1.2, 0), giro=(0, -10, 0)), "torso": (-4, -16, -5), "cabeza": (6, -14, 7), "@mano_a": dict(en=(-32.5, 20.5, -2)), "mango": M(-6, 90, 0), "bola": dict(giro=M(0, 0, -82), peso=0.0), "brazo_b": (-20, 0, 52), "ante_b": (-20, 0, 0), "mandibula": (-20, 0, 0)}
    pisa = lambda a, b: {"@pie0": (1.5, a, -1), "@pie1": (-1.5, b, 1)}
    f.gesto("gira", [(0, {**vuelta, **pisa(0, 3)}), (0.265, {**vuelta, **pisa(3, 0), "cadera": dict(sitio=(0.8, -1.9, 0), giro=(0, -10, 0))}), (0.53, {**vuelta, **pisa(0, 3)})], bucle=True, entra=0.12, ondas=0, mirada=0)
    # Detrás de la puerta: avanza encogido, con ese hombro por delante, y acaba con un portazo.
    tapa = lambda baja, asoma: {"torso": (-13 - baja, 26, 0), "cabeza": (4 + baja, -24 + asoma, 0), "@mano_b": dict(en=(6, 25 - baja * 0.4, -29)), "puerta": M(3 + baja, 2, 0), "brazo_a": (-30, 0, -12), "ante_a": (10, 0, 0)}
    f.gesto("cubre", [(0, {}), (0.3, tapa(1, 0), "rebota"), (0.9, tapa(4, 5)), (1.5, tapa(1, -3))], anda=1, entra=0.15, mirada=0.4)
    f.gesto("portazo", [
        (0, tapa(1, 0)),
        (0.14, {"cadera": dict(sitio=(0, -1.5, 3)), "torso": (4, -6, 0), "cabeza": (4, 6, 0), "@mano_b": dict(en=(13, 27, -19)), "puerta": M(6, 14, 0)}, "frena"),
        (0.24, {"cadera": dict(sitio=(0, -2.5, -6)), "torso": (-22, 42, 0), "cabeza": (12, -38, 0), "@mano_b": dict(en=(2, 27, -40)), "puerta": M(-6, -6, 0), "brazo_a": (-10, 0, -34), "ante_a": (20, 0, 0), "@pie0": (0, 0, -8), "mandibula": (-22, 0, 0)}, "golpe"),
        (0.42, {"cadera": dict(sitio=(0, -2, -5)), "torso": (-18, 36, 0), "@mano_b": dict(en=(4, 27, -37)), "puerta": M(2, -4, 0)}, "rebota"),
        (0.75, {"cadera": dict(sitio=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "@mano_b": (0, 0, 0), "puerta": (0, 0, 0), "brazo_a": (0, 0, 0), "ante_a": (0, 0, 0), "@pie0": (0, 0, 0), "mandibula": (0, 0, 0)})],
        marcas={"golpe": 0.24}, entra=0.06, mirada=0.3)
    comunes(f, arma={"@mano_a": dict(en=(-27, 14, -12)), "mango": M(15, 35, 0)}, otra={"@mano_b": dict(en=(25, 14, -12)), "puerta": M(-6, -30, 8)},
            arriba={"@mano_a": dict(en=(-36, 42, -3)), "mango": M(30, 84, 0), "@mano_b": dict(en=(27, 30, -8)), "puerta": M(0, -34, -16)}, tumbado=8.5, boca=-26, caida={"mango": M(0, 80, 0)})
    return f


# --- La Saetera --------------------------------------------------------------------------------------------------------
def tensa(d):
    """El arco con la cuerda d píxeles más atrás: la mano que tira, las dos medias cuerdas y la flecha van juntas."""
    a, b = NUCA - PUNTA[2], NUCA - PUNTA[2] + d
    g, k = np.degrees(np.arctan2(b, PUNTA[1]) - np.arctan2(a, PUNTA[1])), np.hypot(b, PUNTA[1]) / np.hypot(a, PUNTA[1])
    return {"nuca": dict(sitio=(0, 0, d)), "cuerda0": dict(giro=(-g, 0, 0), talla=k), "cuerda1": dict(giro=(g, 0, 0), talla=k)}


def saetera():
    f = Figura("saetera", escala=1.7, ancho=2.4, alto=6.1)
    f.hueso("cuerpo", None, (0, 0, 0))
    dos_piernas(f, 3.4, 3.4, 9.6, 10, 2.05, dobla=11, z=0.4)
    f.hueso("torso", "cadera", (0, 0.3, 0))
    f.hueso("cabeza", "torso", (0, 18.8, -1))
    f.hueso("mandibula", "cabeza", (0, 2.4, -2.2))
    f.hueso("capa0", "torso", (0, 15.6, 4), cuelga=dict(largo=(0, -12.6, 1.4), fuerza=60, freno=7, peso=0.55, suelo=1))
    f.hueso("capa1", "capa0", (0, -12.6, 1.4), cuelga=dict(largo=(0, -13, 0.5), fuerza=34, freno=5, peso=0.55, suelo=1))
    brazo(f, "b", (9.6, 15.4, 0.4), 10.6, (0, -12.4, -0.8), (46, 0, 14), (26, 0, 0))
    f.hueso("arco", "mano_b", (0, 0, 0), (-72, 0, -10))
    f.hueso("cuerda0", "arco", PUNTA)
    f.hueso("cuerda1", "arco", (0, -PUNTA[1], PUNTA[2]), (0, 0, 180))
    f.hueso("nuca", "arco", (0, 0, NUCA))
    f.hueso("flecha", "nuca", (0, 0, 0))
    brazo(f, "a", (9.6, 15.4, 0.4), 10.6, (0, -12.4, -0.8), (6, 0, -10), (20, 0, 4))
    poner_piezas(f, "saetera", {**{h: h for h in ("cadera", "torso", "cabeza", "mandibula", "capa0", "capa1", "arco", "flecha")}, "cuerda0": "cuerda", "cuerda1": "cuerda", **{h + n: h for h in ("muslo", "cana", "pie") for n in "01"},
                                "brazo_a": "brazo", "brazo_b": "brazo", "ante_a": "ante", "ante_b": "ante"})

    # No para quieta: respira deprisa, ladea la cabeza y cambia de pierna.
    f.marcha("reposo", 3.4, rumbo="quieto", claves=[
        (0, {"cadera": dict(sitio=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "mandibula": (0, 0, 0)}),
        (0.25, {"cadera": dict(sitio=(1.2, -0.7, 0), giro=(0, 3, 2.5)), "torso": (3, -4, -4), "cabeza": (-2, 12, 7), "brazo_a": (5, 0, -5), "brazo_b": (-3, 0, 0)}),
        (0.5, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (-2, 0, 0), "cabeza": (2, 2, 0), "brazo_a": (0, 0, 0), "brazo_b": (2, 0, 0), "mandibula": (0, 0, 0)}),
        (0.6, {"mandibula": (-12, 0, 0)}), (0.66, {"mandibula": (0, 0, 0)}), (0.71, {"mandibula": (-9, 0, 0)}),
        (0.75, {"cadera": dict(sitio=(-1.2, -0.7, 0), giro=(0, -3, -2.5)), "torso": (3, 4, 4), "cabeza": (-2, -14, -7), "brazo_a": (-4, 0, -2), "brazo_b": (-3, 0, 3)}), (0.78, {"mandibula": (0, 0, 0)}),
        (1, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "mandibula": (0, 0, 0)})], retraso={"cabeza": 0.06, "brazo_a": 0.1, "brazo_b": 0.1})
    # Ligera, de puntillas y con las caderas sueltas.
    paso = lambda s: {"cadera": dict(sitio=(0.9 * s, -2.0, 0), giro=(0, 11 * s, -3 * s)), "torso": (-9, -18 * s, 5 * s), "cabeza": (7, 9 * s, -2 * s), "brazo_a": (24 * s, 0, 0), "ante_a": (8 + 10 * s, 0, 0), "brazo_b": (-7 * s, 0, 0)}
    alto = lambda s: {"cadera": dict(sitio=(0.8 * s, 0.1, 0), giro=(0, 0, 3 * s)), "torso": (-6, 0, -2 * s), "cabeza": (4, 0, 0)}
    f.marcha("andar", 29, 3.4, {"pie0": 0.0, "pie1": 0.5}, [(0, paso(1)), (0.25, alto(1)), (0.5, paso(-1)), (0.75, alto(-1)), (1, paso(1))], alto=4.6, apoyo=0.58, punta=26, retraso={"cabeza": 0.04, "brazo_a": 0.05, "brazo_b": 0.07})
    lado = lambda s, y: {"cadera": dict(sitio=(1.4 * s, y, 0), giro=(0, 0, -3 * s)), "torso": (-6, 0, 5 * s), "cabeza": (4, 0, -3 * s)}
    f.marcha("de lado", 15, 2.2, {"pie0": 0.0, "pie1": 0.45}, [(0, lado(1, -1.6)), (0.25, lado(0, 0)), (0.5, lado(-1, -1.6)), (0.75, lado(0, 0)), (1, lado(1, -1.6))], rumbo="lado", alto=3.4, apoyo=0.6)
    girarse(f, 0.9, 3)
    f.mira("cabeza", 0.8, 35, 60).mira("torso", 0.2, 10, 20)
    f.muelle("capa0", "gx", fuerza=45, freno=7, frente=-7, sube=2.6, tope=55).muelle("capa1", "gx", fuerza=26, freno=5, frente=-5, sube=3.2, tope=55)
    f.muelle("capa0", "gz", fuerza=40, freno=6, lado=4, giro=6, tope=24).muelle("capa1", "gz", fuerza=24, freno=4.5, lado=5, giro=9, tope=30)
    f.onda("capa1", "gx", 3.2, 0.42).onda("capa1", "gz", 2.2, 0.31, 0.3).onda("capa0", "gx", 1.2, 0.42, 0.18)

    # Tira: se pone de lado, con la flecha junto a la mejilla, tensa, aguanta y suelta. Luego se lleva la mano a la espalda y coge otra.
    codo = {"lado": (-1, 0.1, 0.3), "tenso": (-0.6, 0.6, -0.5), "fuera": (-1, 0.2, 0.1), "espalda": (-0.9, 0.6, 0.3)}

    def tiro(grados, pecho, mano):
        """@param grados lo que sube la flecha @param pecho el torso tenso @param mano dónde queda la que sujeta el arco"""
        return {"cadera": dict(sitio=(0, -2.2, 0), giro=(0, 28, 0)), "torso": pecho, "cabeza": (grados * 0.35 - pecho[0] * 0.5, -28 - pecho[1], 4 - pecho[2] * 0.6), "@mano_b": dict(en=mano), "arco": M(grados, 0, 0), "@mano_a": dict(codo=codo["tenso"]),
                "@pie0": (1.5, 0, -6.5), "@pie1": (-1.5, 0, 5.5)}

    def dispara(nombre, grados, pecho, mano):
        l = tiro(grados, pecho, mano)
        mano, hacia = np.array(mano, float), np.array((0, np.sin(np.radians(grados)), -np.cos(np.radians(grados))))
        suelta = mano - hacia * (NUCA + 12.5)
        retrocede = suelta - hacia * 5 - (3, 0, 0)
        # De la cuerda al carcaj, la mano pasa por encima del hombro: si pasara pegada a él, el codo cambiaría de lado de golpe.
        o, r, _ = f.poner({"cadera": (0, 28, 0), "torso": np.add(pecho, (4, 6, 5))}, {"cadera": np.array((0, -2.8, 0.6))})["torso"]
        sube, carcaj = [(-9, 25, -12), (-14, 31, -3), (-10, 31, 8)], (6, 23.4, 9.8)
        va = recorre("torso", [(1.17, r.T @ (retrocede - o)), (1.25, sube[0]), (1.315, sube[1]), (1.385, sube[2]), (1.51, carcaj)])
        vuelve = recorre("torso", [(1.57, carcaj), (1.68, sube[2]), (1.735, sube[1]), (1.785, sube[0]), (1.86, (0, 13, -14))])
        otra = {"@mano_b": dict(en=(-3, 37, -20)), "arco": M(grados * 0.3, 0, 0), "@mano_a": dict(codo=codo["lado"])}
        f.gesto(nombre, [
            (0, {"flecha": dict(talla=1.0), **tensa(0)}),
            (0.3, {**l, **otra, "torso": (pecho[0] * 0.5, -4, 0), "cabeza": (0, -20, 0), **tensa(0), "@pie0": (1.5, 2.5, -4)}),
            (0.75, {**l, **tensa(11), "mandibula": (0, 0, 0)}),
            (1.06, {**l, **tensa(12.5), "cadera": dict(sitio=(0, -2.8, 0.6), giro=(0, 28, 0)), "torso": (pecho[0] + 1, pecho[1] + 3, pecho[2] + 1), "flecha": dict(talla=1.0)}),
            (1.1, {**tensa(0), "flecha": dict(talla=0.01)}, "salta"),
            (1.15, {**tensa(-2.4), "@mano_b": dict(en=mano + (0, 1.4, -0.5)), "arco": M(grados + 9, 0, 0), "torso": (pecho[0] + 4, pecho[1] + 6, pecho[2] + 5), "mandibula": (-22, 0, 0)}, "frena"),
            (1.21, tensa(1.3)), (1.27, {**tensa(-0.6), "arco": M(grados - 3, 0, 0), "@mano_a": dict(codo=codo["fuera"])}), (1.34, tensa(0)),
            (1.5, {**l, "torso": (4, 14, 0), "cabeza": (0, -36, 6), "arco": M(-16, 0, -6), "@mano_b": dict(en=(9, 33, -20)), "@mano_a": dict(codo=codo["espalda"])}),
            (1.56, {"@mano_a": dict(codo=codo["espalda"])}), (1.71, {"@mano_a": dict(codo=codo["fuera"])}),
            (1.84, {"flecha": dict(talla=0.01)}), (1.86, {"flecha": dict(talla=1.0), **otra, "arco": M(-6, 0, -3), "torso": (0, 0, 0), "cabeza": (4, -16, 0)}),
            (2.1, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "@mano_b": (0, 0, 0), "arco": (0, 0, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0), "mandibula": (0, 0, 0)})],
            marcas={"golpe": 1.1}, entra=0.14, ondas=0.6, mirada=0.35,
            agarra={"mano_a": [(0, "nuca", (0, 0, 0), 0.0), (0.28, "nuca", (0, 0, 0), 1.0), (1.095, "nuca", (0, 0, 0), 1.0), (1.1, None, suelta, 1.0), (1.17, None, retrocede, 1.0), *va[1:], *vuelve[:-1],
                               (1.86, "nuca", (0, 0, 0), 1.0, "lineal"), (2.1, "nuca", (0, 0, 0), 0.0)]})

    dispara("apunta", 0, (-3, 46, 0), (-10.5, 39, -24))
    dispara("lluvia", 56, (0, 46, 14), (-10.5, 55, -14))
    # Una flecha cada cuarto de segundo, sin bajar el arco.
    l = tiro(0, (-5, 18, 0), (-10.5, 39, -19))
    f.gesto("rafaga", [(0, {**l, **tensa(0), "flecha": dict(talla=0.01), "mandibula": (-16, 0, 0)}), (0.05, {**tensa(-1.6), "arco": M(7, 0, 0), "torso": (-2, 13, 2), "@mano_b": dict(en=(-10.5, 40.2, -18))}, "frena"), (0.09, {"flecha": dict(talla=0.01)}), (0.1, {"flecha": dict(talla=1.0), **tensa(0)}),
                       (0.21, {**l, **tensa(11)}), (0.245, {**tensa(11), "flecha": dict(talla=1.0)}), (0.25, {**l, **tensa(0), "flecha": dict(talla=0.01), "mandibula": (-16, 0, 0)}, "salta")],
            bucle=True, entra=0.05, ondas=0.6, mirada=0.4,
            agarra={"mano_a": [(0, "arco", (0, 0, NUCA + 11), 1.0), (0.1, "nuca", (0, 0, 0), 1.0), (0.245, "nuca", (0, 0, 0), 1.0), (0.25, "arco", (0, 0, NUCA + 11), 1.0)]})
    # El salto lo sube el servidor; aquí encoge las piernas y se estira para caer.
    dobla = lambda a, b: {"muslo0": (a, 0, 4), "cana0": (-a * 1.5, 0, 0), "pie0": (a * 0.3 - 20, 0, 0), "muslo1": (b, 0, -4), "cana1": (-b * 1.5, 0, 0), "pie1": (b * 0.3 - 20, 0, 0)}
    recto = {h + k: (0, 0, 0) for h in ("muslo", "cana", "pie") for k in "01"}
    f.gesto("salta", [
        (0, {}), (0.07, {"cuerpo": dict(sitio=(0, -4, 0)), **{h + k: v for k in "01" for h, v in (("muslo", (30, 0, 0)), ("cana", (-52, 0, 0)), ("pie", (22, 0, 0)))}, "torso": (-24, 0, 0), "brazo_a": (-40, 0, -14)}, "frena"),
        (0.2, {"cuerpo": dict(sitio=(0, 1, 0)), **dobla(-16, -6), "torso": (6, 0, 0), "brazo_a": (70, 0, -50), "brazo_b": (20, 0, 26), "cabeza": (10, 0, 0)}),
        (0.5, {"cuerpo": dict(sitio=(0, 2, 0)), **dobla(62, 30), "torso": (-16, 0, 0), "brazo_a": (20, 0, -74), "brazo_b": (0, 0, 40), "cabeza": (-6, 0, 0)}),
        (0.8, {"cuerpo": dict(sitio=(0, 0, 0)), **dobla(14, -4), "torso": (-8, 0, 0), "brazo_a": (40, 0, -60)}),
        (0.98, {"cuerpo": dict(sitio=(0, -5, 0)), **{h + k: v for k in "01" for h, v in (("muslo", (36, 0, 0)), ("cana", (-62, 0, 0)), ("pie", (26, 0, 0)))}, "torso": (-30, 0, 0), "brazo_a": (-20, 0, -30), "brazo_b": (0, 0, 10), "cabeza": (14, 0, 0)}, "frena"),
        (1.35, {"cuerpo": dict(sitio=(0, 0, 0)), **recto, "torso": (0, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "cabeza": (0, 0, 0)})], marcas={"golpe": 0.9}, planta=False, entra=0.06, mirada=0.5)
    comunes(f, arma={"brazo_a": (-4, 0, 2), "ante_a": (-14, 0, 0)}, otra={"brazo_b": (-26, 0, -4), "ante_b": (-20, 0, 0), "arco": M(-24, 0, -8)}, arriba={"brazo_a": (48, 0, -70), "ante_a": (40, 0, 0), "@mano_b": dict(en=(24, 48, -8)), "arco": M(8, -30, -14)},
            tumbado=6.5, boca=-24, caida={"arco": M(86, 30, 60)})
    return f


# --- El Verdugo --------------------------------------------------------------------------------------------------------
def verdugo():
    f = Figura("verdugo", escala=1.55, ancho=2.5, alto=5.6)
    f.hueso("cuerpo", None, (0, 0, 0))
    dos_piernas(f, -0.4, 4.8, 9, 10, 2.4, dobla=13, vuelta=10)
    f.hueso("torso", "cadera", (0, 2.8, 0))
    f.hueso("cabeza", "torso", (0, 21.4, -1.6))
    f.hueso("punta", "cabeza", (0, 12.4, 0.6), cuelga=dict(largo=(0, 7, 0.4), fuerza=120, freno=7, peso=0.0))
    f.hueso("tela", "cadera", (0, -0.2, -7.9), cuelga=dict(largo=(0, -13, -0.6), fuerza=50, freno=6, peso=0.5, suelo=0.6, delante=(("cana0", 5.6), ("cana1", 5.6))))
    f.hueso("cola", "cadera", (0, -0.2, 7.9), (0, 180, 0), cuelga=dict(largo=(0, -13, -0.6), fuerza=44, freno=5, peso=0.5, suelo=0.6, detras=(("cana0", 4.6), ("cana1", 4.6), ("pie0", 4.6), ("pie1", 4.6))))
    brazo(f, "a", (12.6, 15.4, 0.4), 9.8, (0, -12.6, -1), (24, 0, -20), (36, 0, 6))
    f.hueso("hacha", "mano_a", (0, 0, 0), (-60, 62, 16))
    brazo(f, "b", (12.6, 15.4, 0.4), 9.8, (0, -12.6, -1), (-8, 0, 12), (18, 0, -4))
    poner_piezas(f, "verdugo", {**{h: h for h in ("cadera", "torso", "cabeza", "punta", "tela", "hacha")}, "cola": "tela", **{h + n: h for h in ("muslo", "cana", "pie") for n in "01"}, "brazo_a": "brazo", "brazo_b": "brazo", "ante_a": "ante", "ante_b": "ante"})

    # Acecha: hombros caídos, el hacha que se balancea y la cabeza que se ladea de golpe.
    f.marcha("reposo", 3.8, rumbo="quieto", claves=[
        (0, {"cadera": dict(sitio=(0, -0.6, 0)), "torso": (-5, 0, 0), "cabeza": (4, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "hacha": (0, 0, 0)}),
        (0.25, {"cadera": dict(sitio=(1.3, -1.2, 0), giro=(0, 0, 2)), "torso": (-2, -4, -3), "cabeza": (2, 6, 0), "brazo_a": (-5, 0, -4), "brazo_b": (-4, 0, 5), "hacha": (6, 0, 0)}),
        (0.46, {"cabeza": (2, 8, 0)}), (0.5, {"cadera": dict(sitio=(0, -0.6, 0), giro=(0, 0, 0)), "torso": (-7, 0, 0), "cabeza": (0, 4, 17), "brazo_a": (1, 0, 0), "brazo_b": (1, 0, 0), "hacha": (-3, 0, 0)}, "rebota"),
        (0.75, {"cadera": dict(sitio=(-1.3, -1.2, 0), giro=(0, 0, -2)), "torso": (-2, 4, 3), "cabeza": (2, -8, 14), "brazo_a": (-5, 0, -4), "brazo_b": (-4, 0, 5), "hacha": (6, 0, 0)}), (0.8, {"cabeza": (4, -4, 0)}, "golpe"),
        (1, {"cadera": dict(sitio=(0, -0.6, 0), giro=(0, 0, 0)), "torso": (-5, 0, 0), "cabeza": (4, 0, 0), "brazo_a": (0, 0, 0), "brazo_b": (0, 0, 0), "hacha": (0, 0, 0)})], retraso={"brazo_a": 0.12, "brazo_b": 0.12, "hacha": 0.2})
    # Viene deprisa y echado hacia delante, con el brazo libre braceando.
    paso = lambda s: {"cadera": dict(sitio=(1.1 * s, -2.4, 0), giro=(0, 12 * s, -3 * s)), "torso": (-16, -20 * s, 5 * s), "cabeza": (13, 9 * s, -2 * s), "brazo_a": (9 * s, 0, -4), "brazo_b": (-34 * s, 0, 4), "ante_b": (24 - 12 * s, 0, 0), "hacha": (4 * s, 0, 0)}
    alto = lambda s: {"cadera": dict(sitio=(0.9 * s, -0.2, 0), giro=(0, 0, 2.5 * s)), "torso": (-13, 0, 0), "cabeza": (10, 0, 0)}
    f.marcha("andar", 30, 4.2, {"pie0": 0.0, "pie1": 0.5}, [(0, paso(1)), (0.25, alto(1)), (0.5, paso(-1)), (0.75, alto(-1)), (1, paso(1))], alto=5, apoyo=0.54, punta=24, retraso={"cabeza": 0.04, "brazo_a": 0.07, "brazo_b": 0.05, "hacha": 0.1})
    girarse(f, 1.1, 3)
    f.mira("cabeza", 0.75, 30, 55).mira("torso", 0.25, 10, 20)
    f.muelle("tela", "gx", fuerza=40, freno=6, sube=-2, tope=45).muelle("tela", "gz", fuerza=36, freno=5, lado=4, giro=6, tope=25).muelle("cola", "gx", fuerza=36, freno=5, frente=4, sube=-2, tope=45).muelle("cola", "gz", fuerza=34, freno=5, lado=-4, giro=-7, tope=25).muelle("punta", "gx", fuerza=70, freno=6, frente=-4, sube=2, tope=30)
    f.onda("tela", "gx", 1.4, 0.4).onda("cola", "gx", 1.8, 0.37, 0.4).onda("punta", "gz", 2.0, 0.5)

    # El tajo: lleva el hacha atrás, gira la cadera, el torso y el brazo, en ese orden, y se pasa de largo.
    f.gesto("tajo", [
        (0, {}),
        (0.45, {"cadera": dict(sitio=(-1.5, -3, 1.5), giro=(0, 24, 0)), "torso": (-6, 42, 0), "cabeza": (4, -58, 0), "@mano_a": dict(en=(-25, 37, 12)), "hacha": M(16, 64, 74), "brazo_b": (46, 0, 10), "ante_b": (20, 0, 0), "@pie1": (0, 0, 5)}),
        (0.76, {"cadera": dict(sitio=(-1.8, -3.6, 2), giro=(0, 28, 0)), "torso": (-6, 48, 0), "cabeza": (4, -66, 0), "@mano_a": dict(en=(-24, 39, 15)), "hacha": M(18, 74, 70), "@pie0": (0, 3, -3)}),
        (0.83, {"cadera": dict(sitio=(0, -3.4, -2), giro=(0, -6, 0)), "torso": (-9, 20, 0), "@mano_a": dict(en=(-28, 34, -4)), "hacha": M(4, 10, 88), "@pie0": (0, 1, -7)}),
        (0.865, {"cadera": dict(sitio=(0.5, -4.6, -3), giro=(0, -13, 0)), "torso": (-16, -2, 0), "@mano_a": dict(en=(-21, 27, -23)), "hacha": M(2, -38, 95)}, "lineal"),
        (0.9, {"cadera": dict(sitio=(1, -5.6, -4), giro=(0, -20, 0)), "torso": (-22, -22, 0), "cabeza": (14, 30, 0), "@mano_a": dict(en=(-9, 21, -31)), "hacha": M(0, -84, 96), "brazo_b": (-34, 0, 30), "ante_b": (10, 0, 0), "@pie0": (0, 0, -8)}, "lineal"),
        (1.0, {"cadera": dict(sitio=(1.6, -5.6, -4), giro=(0, -28, 0)), "torso": (-22, -48, 0), "cabeza": (14, 60, 0), "@mano_a": dict(en=(11, 18, -25)), "hacha": M(0, -158, 94)}, "frena"),
        (1.18, {"torso": (-23, -52, 0), "@mano_a": dict(en=(13, 18, -22)), "hacha": M(-4, -168, 88)}),
        # Vuelve por delante, con el hacha en alto.
        (1.38, {"cadera": dict(sitio=(0.8, -2.4, -2), giro=(0, -12, 0)), "torso": (-10, -22, 0), "cabeza": (5, 28, 0), "@mano_a": dict(en=(-3, 30, -28)), "hacha": M(0, -96, 62)}, "lineal"),
        (1.52, {"@mano_a": dict(en=(-16, 28, -21)), "hacha": M(0, -24, 58)}, "lineal"),
        (1.7, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (0, 0, 0), "cabeza": (0, 0, 0), "@mano_a": (0, 0, 0), "hacha": (0, 0, 0), "brazo_b": (0, 0, 0), "ante_b": (0, 0, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0)})],
        marcas={"golpe": 0.9}, entra=0.1, ondas=0.4, mirada=0.3)
    f.gesto("abre", [
        (0, {}),
        (0.5, {"cadera": dict(sitio=(0, -3.4, 0), giro=(0, 22, 0)), "torso": (-10, 46, 0), "cabeza": (6, -60, 0), "@mano_a": dict(en=(-24, 31, 14)), "hacha": M(0, 50, 84), "brazo_b": (50, 0, 16), "ante_b": (20, 0, 0), "@pie1": (0, 0, 5)}),
        (1.05, {"cadera": dict(sitio=(0, -4.6, 0), giro=(0, 28, 0)), "torso": (-14, 56, 0), "cabeza": (8, -70, 0), "@mano_a": dict(en=(-22, 29, 17)), "hacha": M(0, 64, 84)}),
        (1.2, {"cadera": dict(sitio=(0.5, -3.4, 0), giro=(0, -4, 0)), "torso": (-8, -6, -2), "cabeza": (6, 0, 2), "@mano_a": dict(en=(-30.5, 22, -3)), "hacha": M(0, 0, 104), "brazo_b": (0, 0, 50)}, "golpe")], marcas={"golpe": 1.2}, ondas=0.3, mirada=0.2)
    # El brazo, estirado hacia abajo, para que el hacha pase a la altura de un jugador; el cuerpo, echado hacia el otro lado, y las piernas, abiertas.
    vuelta = {"cadera": dict(sitio=(0.9, -2.6, 0), giro=(0, -10, 0)), "torso": (-7, -16, -7), "cabeza": (7, -12, 9), "@mano_a": dict(en=(-30.5, 20, -1)), "hacha": M(0, 8, 104), "brazo_b": (-10, 0, 64), "ante_b": (10, 0, 0), "tela": dict(giro=M(38, 0, -30), peso=0.1), "punta": (-30, 0, 16)}
    pisa = lambda a, b: {"@pie0": (1.6, a, -1.5), "@pie1": (-1.6, b, 1.5)}
    f.gesto("gira", [(0, {**vuelta, **pisa(0, 3.4)}), (0.265, {**vuelta, **pisa(3.4, 0), "cadera": dict(sitio=(0.9, -3.4, 0), giro=(0, -10, 0))}), (0.53, {**vuelta, **pisa(0, 3.4)})], bucle=True, entra=0.1, ondas=0, mirada=0)
    # Salta con el hacha a dos manos y la clava al caer. Lo sube el servidor: un segundo de carrerilla y 0,8 en el aire.
    dos = lambda en, x, y, z: {"@mano_a": dict(en=en, codo=(-x, y, z)), "@mano_b": dict(codo=(x, y, z))}  # los dos brazos, con los codos hacia fuera
    clavado = {"cuerpo": dict(sitio=(0, 0, 0)), "cadera": dict(sitio=(0, -6.5, 0), giro=(-10, 0, 0)), "torso": (-38, 0, 0), "cabeza": (32, 0, 0), **dos((-2, 15, -28), 1, 0.1, 0.1), "hacha": M(-102, 0, 0), "@pie0": (1, 0, -7), "@pie1": (-1, 0, 6)}
    juntas = lambda t, c: (t, "hacha", (0, -6, 0), c)
    f.gesto("salta", [
        (0, {}),
        (0.5, {"cadera": dict(sitio=(0, -6, 1), giro=(-8, 0, 0)), "torso": (-18, 0, 0), "cabeza": (22, 0, 0), **dos((1, 25, -25), 1, 0.1, 0.1), "hacha": M(-44, 0, 0), "@pie0": (0, 0, 0), "@pie1": (0, 0, 0)}),
        (0.94, {"cadera": dict(sitio=(0, -7.4, 2), giro=(-10, 0, 0)), "torso": (-20, 0, 0), "cabeza": (26, 0, 0), **dos((1, 23, -24), 1, 0.1, 0.1), "hacha": M(-36, 0, 0)}),
        (1.08, {"cadera": dict(sitio=(0, 1.0, -1), giro=(0, 0, 0)), "torso": (8, 0, 0), "cabeza": (4, 0, 0), **dos((0.5, 47, -18), 1, 0.1, -0.1), "hacha": M(0, 0, 0), "@pie0": (0, 1, 0), "@pie1": (0, 1, 2)}),
        (1.35, {"cadera": dict(sitio=(0, 2, 0), giro=(6, 0, 0)), "torso": (16, 0, 0), "cabeza": (-22, 0, 0), **dos((1, 57, -5), 1, 0.3, -0.2), "hacha": M(32, 0, 16), "@pie0": (1, 9, -4), "@pie1": (-1, 11, 5)}),
        (1.62, {"cadera": dict(sitio=(0, 2, 0), giro=(6, 0, 0)), "torso": (18, 0, 0), **dos((1, 57.5, -4), 1, 0.3, -0.2), "hacha": M(40, 0, 16), "@pie0": (1, 6, -9), "@pie1": (-1, 9, 7)}),
        (1.72, {"cadera": dict(sitio=(0, 0, 0), giro=(0, 0, 0)), "torso": (-10, 0, 0), "cabeza": (14, 0, 0), **dos((0.5, 46, -24), 1, 0.1, 0), "hacha": M(-20, 0, 0), "@pie0": (1, 2, -8), "@pie1": (-1, 4, 6)}, "golpe"),
        (1.8, clavado, "lineal"), (1.92, {"torso": (-33, 0, 0), "cabeza": (22, 0, 0), "cadera": dict(sitio=(0, -5.6, 0.5), giro=(-8, 0, 0))}), (2.1, clavado)],
        marcas={"golpe": 1.8}, entra=0.14, ondas=0.2, mirada=0.2, agarra={"mano_b": [juntas(0, 0.0), juntas(0.4, 1.0), juntas(2.1, 1.0)]})
    tira = {**clavado, "cadera": dict(sitio=(0, -5.2, 1.5), giro=(-7, 0, 0)), "torso": (-31, 0, 0), "cabeza": (26, 0, 0), **dos((-1.5, 15.6, -26), 1, 0.1, 0.1), "hacha": M(-101, 0, 0)}
    f.gesto("clavado", [(0, clavado), (0.3, {**clavado, "torso": (-41, 0, 0)}), (0.5, tira, "frena"), (0.62, {**tira, "torso": (-30, 4, 3), "cabeza": (28, 6, 0)}), (0.75, {**tira, "torso": (-30, -4, -3), "cabeza": (28, -6, 0)}), (0.95, {**clavado, "torso": (-40, 0, 0)}), (1.4, clavado)], bucle=True, entra=0.08, ondas=0.3, mirada=0.3,
            agarra={"mano_b": ("hacha", (0, -6, 0))})
    comunes(f, arma={"@mano_a": dict(en=(-17, 20, -14)), "hacha": M(-97, 24, 0)}, otra={"brazo_b": (14, 0, -4), "ante_b": (14, 0, 0)}, arriba={"@mano_a": dict(en=(-23, 52, -4)), "hacha": M(0, 30, 22), "brazo_b": (30, 0, 44), "ante_b": (70, 0, 0)}, tumbado=7.5, boca=0, caida={"hacha": M(80, 0, 70)})
    return f


# --- Lo de los tres --------------------------------------------------------------------------------------------------------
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
    # La risa: dos botes hacia cada lado, con los brazos en alto.
    def rie(k):
        sube, lado = k % 2, math.sin(k * math.pi / 4)
        brazos = {h: (v[0] + 11 * sube - 4, v[1], v[2] + 5 * lado) if type(v) is tuple else v for h, v in arriba.items()}
        return {**brazos, "torso": (4 + 11 * sube, 4 * lado, 6 * lado), "cabeza": (4 + 17 * sube, 0, -5 * lado), "cadera": dict(sitio=(1.3 * lado, -2.3 + 2.5 * sube, 0), giro=(0, 0, -2 * lado)), **m(boca * (0.95 if sube else 0.3))}
    f.gesto("burla", [(0.19 * k, rie(k)) for k in range(9)], bucle=True, entra=0.3, mirada=0.5)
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
        (1.05, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, -3.6, 0)), "torso": (-26, 0, 0), "cabeza": (10, 0, 0), "muslo0": (36, 0, 0), "cana0": (-60, 0, 0), "pie0": (24, 0, 0), "muslo1": (36, 0, 0), "cana1": (-60, 0, 0), "pie1": (24, 0, 0), **{h: (0, 0, 0) for h in caida or ()}}),
        (1.35, {"cuerpo": dict(giro=(0, 0, 0), sitio=(0, 0, 0)), "torso": (12, 0, 0), "cabeza": (16, 0, 0), "brazo_a": (10, 0, -24), "brazo_b": (10, 0, 24), **{h + k: (0, 0, 0) for h in ("muslo", "cana", "pie") for k in "01"}, **m(boca)}, "rebota"),
        (1.8, {h: (0, 0, 0) for h in [*suelo, *m(0)] if h != "cuerpo"})], planta=False, entra=0.1, ondas=0.2, mirada=0.2)


FIGURAS = {"alcaide": alcaide, "saetera": saetera, "verdugo": verdugo}


def mallas(cual):
    """modelo -> sus caras, con el centro del lienzo en el origen: para la vista previa."""
    salen = {}
    for p in PIEZAS[cual][1]:
        l = pieza(cual, p)
        salen[f"esbirro/{cual}_{p}"] = [{**q, "c": q["c"] - (0, 24, 0)} for q in l.caras]
    return salen


def fotos(carpeta, cuales, giro_y=28):
    """Cada uno en reposo, entero y sin fondo."""
    from PIL import Image

    from animador import Viva
    from camara import FONDO, Camara, Modelo

    for c in cuales:
        f = FIGURAS[c]()
        v = Viva(f)
        v.avanza(0)
        camara = Camara({n: Modelo(q) for n, q in mallas(c).items()})
        im = np.asarray(camara.foto(v.piezas(), giro_y, 6, (0, f.alto * 16 / f.escala * 0.56, 0), 20, (1800, 2000), False))
        a = np.where((im == FONDO).all(-1), 0, 255).astype(np.uint8)
        q = Image.fromarray(np.dstack((im, a))).convert("RGBa")
        q = q.resize((q.width // 2, q.height // 2), Image.LANCZOS).convert("RGBA")
        q.crop(q.getbbox()).save(Path(carpeta) / f"{c}.png")


def main():
    from animador_bedrock import exportar

    for c, figura in FIGURAS.items():
        for carpeta in ("models/item", "textures/item", "items", "rumbos/item"):
            for viejo in (RES / carpeta / "esbirro").glob(f"{c}_*"):
                viejo.unlink()
        total = 0
        for p in PIEZAS[c][1]:
            caras, dibujo = pieza(c, p).escribir(f"esbirro/{c}_{p}", (0, 24, 0), rumbos=True)
            total += caras
            print(c, p, caras, dibujo)
        f = figura()
        print(c, "en total", total, "caras;", f.guardar().stat().st_size // 1024, "KB de movimientos")
        exportar(f, f"esbirro_{c}")


if __name__ == "__main__":
    if "--fotos" in sys.argv:
        k = sys.argv.index("--fotos")
        fotos(sys.argv[k + 1], sys.argv[k + 2:] or FIGURAS)
    elif "--ver" in sys.argv:
        k = sys.argv.index("--ver")
        for c in sys.argv[k + 2:k + 3] or FIGURAS:
            FIGURAS[c]().ver(mallas(c), Path(sys.argv[k + 1]), gestos=sys.argv[k + 3:] or None)
    else:
        main()
