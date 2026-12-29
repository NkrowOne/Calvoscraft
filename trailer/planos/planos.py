#!/usr/bin/env python3
"""Planos del tráiler. Escribe un JSON por plano: python planos.py [carpeta]

Tiempos en segundos de vídeo; T es un tiempo de la canción. Yaw de Minecraft: 0 sur, 90 oeste, 180 norte, -90 este.
"""
import json
import math
import sys
from pathlib import Path

T = 0.5357915
COLA = 0.3  # Lo que sobra al final de cada plano, para montar con margen.
SALIDA = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent / "planos")
BASE = ["gamerule advance_time false", "gamerule advance_weather false", "weather clear", "gamerule player_movement_check false",
        "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule show_death_messages false"]
PLANOS = {}


def plano(nombre, dura, hora, camara=None, **o):
    d = {"dura": round(dura + COLA, 4), "antes": o.pop("antes", 1), "ordenes": BASE + [f"time set {hora}"] + o.pop("ordenes", [])}
    if camara:
        d["camara"] = camara
    d.update(o)
    PLANOS[nombre] = d


def k(t, p, r=None, fov=None, mira=None):
    d = {"t": round(t, 4), "p": [round(v, 3) for v in p]}
    if r is not None:
        d["r"] = [round(v, 3) for v in (*r, *([0] * (3 - len(r))))]
    if mira is not None:
        d["mira"] = [round(v, 3) for v in mira]
    if fov is not None:
        d["fov"] = fov
    return d


def orbita(centro, radio, desde, hasta, dura, alto, mira, fov, n=12, curva=lambda u: u, balanceo=0):
    """Arco alrededor de un punto. Ángulos en grados: 0 al sur del centro, 90 al este, 180 al norte."""
    f = lambda v, u: v[0] + (v[1] - v[0]) * u if isinstance(v, (tuple, list)) else v
    l = []
    for i in range(n + 1):
        u = i / n
        c = curva(u)
        a = math.radians(desde + (hasta - desde) * c)
        r = f(radio, c)
        l.append(k(u * dura, (centro[0] + math.sin(a) * r, centro[1] + f(alto, c), centro[2] + math.cos(a) * r), (0, 0, balanceo), f(fov, c), mira))
    return l


def suave(u):
    return u * u * (3 - 2 * u)


def sale(u):
    """Arranca fuerte y frena."""
    return 1 - (1 - u) ** 3


# ---------------------------------------------------------------- Título
D = 8 * T
plano("titulo", D, 1200, [
    k(0, (0, 103, -44), (180, -3), 104), k(0.22, (0, 98, -10), (180, -2.5), 98), k(0.55, (0, 91.5, 34), (180, -2.6), 84),
    k(1.1, (0, 89, 52), (180, -3), 72), k(2.2, (0, 88.2, 58.5), (180, -3.2), 66), k(D + COLA, (0, 87.8, 62.5), (180, -3.4), 63)],
    pulso=0.12, golpes=[[0.0, 1.6], [2 * T, 0.5]])

# ---------------------------------------------------------------- La ciudad: cortes de dos tiempos
D = 2 * T
plano("tunel", D, 1500, [k(0, (0, 78.2, 52), (0, -4), 88), k(0.45, (0, 77.6, 74), (0, -5), 96), k(D + COLA, (0, 77.2, 108), (0, -6), 88)], pulso=0.1)
plano("noria", D, 11200, orbita((-84.5, 98.5, 44.5), (44, 36), 238, 200, D + COLA, (4, -9), (-84.5, 99, 44.5), (62, 66), balanceo=-3))
plano("cerezos", D, 1200, [k(0, (0, 77.2, -156), (180, -6), 92), k(D + COLA, (0, 79.5, -246), (180, -7), 84)], pulso=0.1)
plano("jardin", D, 10800, [k(0, (-104, 84, -268), None, 62, (-126, 78, -292)), k(D + COLA, (-112, 80, -264), None, 58, (-126, 78, -292))])
plano("gran_calva", D, 23600, orbita((-40, 76, -289), (17, 13), -52, 6, D + COLA, (2.4, 4.2), (-40, 84.6, -289), (58, 54)))
plano("ajedrez", D, 1600, [k(0, (104, 82, -270), None, 64, (124.5, 78, -290)), k(D + COLA, (112, 79, -268), None, 60, (124.5, 78, -290))])

# ---------------------------------------------------------------- Parcelas
D = 6 * T
plano("parcelas", D, 1800, [k(0, (74, 136, -134), (196, 32), 60), k(D + COLA, (44, 122, -176), (205, 28.5), 57)])

if __name__ == "__main__":
    SALIDA.mkdir(parents=True, exist_ok=True)
    for n, d in PLANOS.items():
        (SALIDA / f"{n}.json").write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
    print(len(PLANOS), "planos en", SALIDA)
