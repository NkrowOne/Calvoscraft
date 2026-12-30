#!/usr/bin/env python3
"""Los mismos planos, encuadrados para 1080 × 1920. Escribe v_<plano>.json: python vertical.py [carpeta]

El campo de visión de Minecraft es el vertical: a lo ancho solo se ve tan(fov/2) · 0,5625.
Arriba se deja aire para los rótulos y la quinta parte de abajo queda sin nada importante: ahí van los botones de cada red.
"""
import copy
import json
import math
import sys
from pathlib import Path

import planos as P
import proy
from planos import COLA, T, C, en, k, malla, orbita, tropa

SALIDA = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent / "planos")
V = {}


def lente(fov, m):
    return round(math.degrees(2 * math.atan(m * math.tan(math.radians(fov / 2)))), 2)


def ve(t, p, punto, donde, fov, ladeo=0):
    """Una clave de cámara en la que `punto` cae en `donde` (x, y del cuadro, de 0 a 1)."""
    d = [a - b for a, b in zip(punto, p)]
    yaw, pitch = math.degrees(math.atan2(-d[0], d[2])), -math.degrees(math.atan2(d[1], math.hypot(d[0], d[2])))
    tv = math.tan(math.radians(fov / 2))
    for _ in range(60):
        q = proy.punto({"p": p, "r": [yaw, pitch, 0], "fov": fov}, punto) or (0.5, 0.5)
        yaw += math.degrees((q[0] - donde[0]) * 2 * tv * 0.5625) * 0.7
        pitch += math.degrees((q[1] - donde[1]) * 2 * tv) * 0.7
    return k(t, p, (yaw, pitch, ladeo), fov)


def v(nombre, camara=None, m=None, giro=(0, 0), mira=(0, 0, 0), **cambia):
    """camara: claves nuevas. m: abre la lente de las que hay (y gira la cámara o corre el punto al que mira)."""
    d = copy.deepcopy(P.PLANOS[nombre])
    if camara is not None:
        d["camara"] = camara
    elif m and "camara" in d:
        for c in d["camara"]:
            if "fov" in c:
                c["fov"] = lente(c["fov"], m)
            if "mira" in c:
                c["mira"] = [round(a + b, 3) for a, b in zip(c["mira"], mira)]
                if any(giro):
                    r = list(c.get("r") or [0, 0, 0])
                    c["r"] = [r[0] + giro[0], r[1] + giro[1], *r[2:]]
            elif "r" in c:
                c["r"] = [c["r"][0] + giro[0], c["r"][1] + giro[1], *c["r"][2:]]
    elif m and "fov" in d:
        d["fov"] = lente(d["fov"], m)
    d.update(cambia)
    V["v_" + nombre] = d
    return d


# ================================================================ Acto 1
v("amanecer", m=1.4, giro=(2.5, 1))
D = 4 * T
v("calvas", [k(0, (198.2, 106.0, -3.85), (85.5, 0.5), 52), k(D + COLA, (197.5, 105.85, -3.75), (86.5, 0), 46)])
v("fila", m=1.35)
# ================================================================ Acto 2: las letras van de x −47,5 a 48, en z −55,5
D = 8 * T
v("titulo", [k(0, (0, 104, -44), (180, 0), 112), k(0.22, (0, 98.5, -10), (180, 1), 108), k(0.55, (0.1, 91.5, 34), (180, 2.5), 97), k(1.1, (0.2, 89, 52), (180, 3), 85.5), k(2.2, (0.25, 88.2, 58.5), (180, 3), 80), k(D + COLA, (0.25, 87.8, 62.5), (180, 3), 77.5)])
# ================================================================ Acto 3
v("plaza", [k(0, (14.85, 75.7, -1.4), None, 68, (17.25, 76.12, -3.55)), k(0.5, (15.05, 75.64, -1.55), None, 65, (17.25, 76.12, -3.55)), k(4 * T + COLA, (15.4, 75.6, -1.8), None, 62, (17.25, 76.15, -3.6))])
# El vuelo pasa más cerca de la plaza: así ningún edificio tapa las letras, que quedan bajo las patas del ghast.
CORRE = (-26, 0, -16)
GHAST = lambda t: tuple(a + b for a, b in zip(P.GHAST(t), CORRE))
def vuela(t, d, sube, fov, donde):
    g = GHAST(t)
    a = math.atan2(g[0] - 0.25, g[2] + 55.5)  # en línea con el centro de las letras
    return ve(t, (g[0] + d * math.sin(a), g[1] + sube, g[2] + d * math.cos(a)), (0.25, 102, -55.5), donde, fov, -2 + 3.5 * t / 1.9)
d = v("ivy_ghast", [vuela(t, 9.6 - 0.7 * t / 1.9, -2.3 + 0.25 * t / 1.9, 92 - 7 * t / 1.9, (0.445, 0.69)) for t in [0.24 * i for i in range(-1, 9)]])
for c in d["cosas"][0]["ruta"]:
    c["p"] = [round(a + b, 3) for a, b in zip(c["p"], CORRE)]
for a in d["actores"]:
    a["p"] = [round(q + b, 3) for q, b in zip(a["p"], CORRE)]
    for h in a["hace"]:
        if "vuela" in h:
            h["vuela"] = [[w[0], *[round(q + b, 3) for q, b in zip(w[1:], CORRE)]] for w in h["vuela"]]
D = 2 * T
d = v("noria", orbita((-84.5, 98.5, 44.5), (50, 41), 238, 206, D + COLA, (2, -12), (-84.5, 101.5, 44.5), (74, 86), balanceo=-3))
for i, c in enumerate(d["camara"]):  # al final se apunta un poco a la izquierda de la noria: así entra «calvos.gg» entero
    a = math.atan2(c["mira"][0] - c["p"][0], c["mira"][2] - c["p"][2]) + math.pi / 2
    c["mira"] = [round(c["mira"][0] + math.sin(a) * 2.5 * i / 12, 3), c["mira"][1], round(c["mira"][2] + math.cos(a) * 2.5 * i / 12, 3)]
v("cerezos", m=1.12)
# La foto de grupo, en tres filas para que quepan los catorce, y al fondo del paseo del sur (suelo liso, x de −4 a 4), desde donde el nombre se ve entero.
SUR = 48.8
FOTO = []
for i, (n, m) in enumerate(P.VECINOS):
    fila, col, cuantos = (0, i, 5) if i < 5 else (1, i - 5, 5) if i < 10 else (2, i - 10, 4)
    x, y, z = (col - (cuantos - 1) / 2) * 1.2, 75 + 0.62 * fila, 14.2 + SUR - 0.95 * fila
    a = math.degrees(math.atan2(x, 9))
    FOTO.append(f'summon mannequin {x:.2f} {y:.2f} {z:.2f} {{immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:["rodaje"],Rotation:[{a:.1f}f,0f],'
                f'profile:{{texture:"calvoscraft:entity/vecino_{n}",model:"wide"}},equipment:{{head:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"calvoscraft:vecinos/{n}"}}}},mainhand:{{id:"minecraft:{m}",count:1}}}}}}')
d = v("vecinos", [ve(0, (1.1, 77.9, 72.9), (0.25, 102, -55.5), (0.5, 0.375), 72), ve(D + COLA, (-0.2, 78.1, 71.7), (0.25, 102, -55.5), (0.5, 0.365), 70.5)], mallas=[malla("posado", (0.1, 75, 16.2 + SUR))])
d["ordenes"] = [o for o in d["ordenes"] if "summon mannequin" not in o] + FOTO
CALLA = [{"t": round(-0.9 + 0.1 * i, 2), "cmd": f"execute positioned 0 76 {z} as @e[type=text_display,distance=..{r}] {q}run data merge entity @s {{view_range:0f}}"} for i in range(24) for z, r, q in ((58, 34, ""), (58, 34, "on vehicle on passengers "))]
d["sucesos"] = d.get("sucesos", []) + CALLA
v("mision", fov=84, escala=2.8125)  # a doble tamaño (tam 2160 3840): en el montaje se acerca al panel
v("calvomatica", m=1.49, giro=(0, -10))
# ================================================================ Acto 4
v("parcelas", m=1.25, giro=(0, 6))
D = 4 * T
v("portico", [ve(0, (30.8, 78.6, -133.3), (31, 76, -141), (0.5, 0.745), 74), ve(D + COLA, (30.8, 78.45, -134.4), (31, 76, -141), (0.5, 0.765), 73)], mallas=[malla("magia", (29.2, 76, -141.2))])
V["v_portico"]["ordenes"] = V["v_portico"]["ordenes"] + ["fill 28 76 -137 36 78 -133 air replace lily_of_the_valley"]
D = 4.5 * T
v("casa", [ve(0, (31, 78.0, -135.2), (31, 76, -141), (0.5, 0.80), 80), ve(0.5 * D, (31, 81.0, -130.4), (31, 76, -141), (0.5, 0.80), 79), ve(D + COLA, (31, 83.2, -127.2), (31, 76, -141), (0.5, 0.79), 77)])
v("construir", m=1.25, escala=2.8125)
# ================================================================ Acto 5
D = 6 * T
v("puerta", [k(0, (249.5, 73.4, 1.0), None, 60, (243.2, 75.0, 0)), k(D * 0.55, (250.2, 73.35, 0.3), None, 58, (244.9, 75.0, 0)), k(D + COLA, (250.8, 73.4, -0.4), None, 56, (246.6, 75.1, 0))],
  mallas=[tropa(c, p, 243.6 - C[0] + x * 1.12, z * 0.62, -90) for c, p, x, z in P.HEROES])
v("explosion", m=1.3)
# ================================================================ Acto 6
D = T
v("carga", [k(0, en(1.9, 0.5, -3.3), None, 72, en(0.0, 1.35, 1.5)), k(D + COLA, en(1.5, 0.5, -2.9), None, 70, en(0.05, 1.75, 0.5))])
v("flecha", m=1.25)
v("choque", [k(0, en(3.9, 0.95, 0.5), (0, 0, 5), 68, en(0, 1.4, -0.05)), k(D + COLA, en(3.35, 1.35, -0.2), (0, 0, -3), 66, en(0, 1.45, -0.28))])
v("mazo", m=1.15)
# El Rey Creeper: la torre del fondo es otra cara de creeper, y sus ojos quedan a los lados de la cabeza del rey.
P.PLANOS["_rey"] = {**P.PLANOS["rey"], **P.rey(30, {"jefe_don": 30, "jefe_rey": -2, "jefe_alo": 36, "jefe_cal": -35, "jefe_bil": -104, **P.REY(4)}, P.jf(-0.35, 5.0, 1.5))}
P.PLANOS["_rey"]["ordenes"] = P.PLANOS["rey"]["ordenes"]  # las de preparar el rodaje (hora, tiempo y limpieza) van con todas
v("_rey", [k(0, P.jf(-0.4, 0.45, 9.0), None, 62, P.jf(-0.35, 4.2, 0)), k(T, P.jf(-0.4, 0.45, 8.4), None, 61, P.jf(-0.35, 4.2, 0)), k(1.5 * T, P.jf(-0.4, 0.55, 8.0), None, 60, P.jf(-0.35, 4.3, 0)), k(2 * T + COLA, P.jf(-0.4, 0.8, 7.5), None, 57, P.jf(-0.3, 4.3, 0))])
V["v_rey"] = V.pop("v__rey")
v("primera", m=1.2, escala=2.8125, dura=round(2 * T + COLA, 4))  # en el montaje ocupa dos tiempos
D = 2 * T
v("critico", [k(0, en(6.2, 1.25, -0.8), None, 63, en(0, 1.35, -0.25)), k(0.5, en(5.4, 1.2, 0.15), None, 62, en(0, 1.2, -0.1)), k(0.8, en(4.9, 1.35, 0.65), None, 60, en(0, 1.1, 0.0)), k(D, en(4.5, 1.5, 0.9), None, 59, en(0, 1.1, 0.0)), k(D + COLA, en(4.45, 1.52, 0.95), None, 59, en(0, 1.12, 0.0))])
D = T
v("critico2", [k(0, en(1.0, 0.75, -5.0), (0, 0, -3), 58, en(0, 1.3, 0)), k(D + COLA, en(0.8, 0.7, -5.4), (0, 0, 2), 62, en(0.05, 1.55, 0))])
v("mazmorra", m=1.18, mira=(0.65, 0.1, 0.57))
d = v("nether", m=1.1)
d["camara"][-1]["mira"][0] = round(d["camara"][-1]["mira"][0] + 2.6, 3)  # la cámara acompaña a quien vuela: sin esto se sale por la derecha
v("end", m=1.2)
D = 5 * T
v("calva", [k(0, en(4.6, 1.5, 1.1), None, 62, en(0, 1.55, -0.45)), k(0.5358, en(4.4, 1.35, 0.6), None, 62, en(0, 1.65, -0.5)), k(1.15, en(4.6, 0.95, 0.2), None, 66, en(0, 1.9, -0.35)), k(D + COLA, en(4.3, 1.1, -0.9), None, 62, en(0, 1.35, -0.35))])
# ================================================================ Acto 7: también más al sur
D = 3 * T
CX, CZ = 0.6, 64.0  # centro del corro, en el paseo del sur: Ivy delante; los demás, detrás, en dos filas
d = v("grupo", [k(0, (0.2, 107, -26), (180, 2), 100), k(0.3, (0.25, 101, 6), (180, 2), 94), k(0.75, (0.3, 86, 53), (180, 1.5), 82), ve(1.1, (0.5, 78.6, 71.2), (0.25, 102, -55.5), (0.5, 0.385), 74), ve(D + COLA, (0.5, 78.1, 72.3), (0.25, 102, -55.5), (0.5, 0.37), 71)],
      mallas=[malla("fiesta", (CX, 75, CZ + 2.4))])
d["sucesos"] = d["sucesos"] + CALLA
for i, a in enumerate(d["actores"]):
    fila, col, cuantos = (0, i, 5) if i < 5 else (1, i - 5, 7)
    x = (col - (cuantos - 1) / 2) * (1.45 if fila == 0 else 1.2)
    a["p"] = [round(CX - 0.2 + x, 3), a["p"][1], round(CZ - 0.12 * x * x * (0.5 if fila else 1) * 0.4 - 1.9 * fila, 3)]
    a["yaw"] = 0

if __name__ == "__main__":
    SALIDA.mkdir(parents=True, exist_ok=True)
    for n, d in V.items():
        (SALIDA / f"{n}.json").write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
    print(len(V), "planos verticales en", SALIDA)
