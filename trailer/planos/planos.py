#!/usr/bin/env python3
"""Planos del tráiler. Escribe un JSON por plano: python planos.py [carpeta]

Tiempos en segundos de vídeo; T es un tiempo de la canción. Yaw de Minecraft: 0 sur, 90 oeste, 180 norte, -90 este.
«sombreador» solo lo lee el guion de rodaje del PC: U, Complementary Unbound; P, Photon.
"""
import json
import math
import random
import sys
from pathlib import Path

T = 0.5357915
COLA = 0.3  # Lo que sobra al final de cada plano, para montar con margen.
SALIDA = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent / "planos")
BASE = ["gamerule advance_time false", "time rate 1", "gamerule advance_weather false", "weather clear", "gamerule player_movement_check false",
        "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule show_death_messages false", "gamerule show_advancement_messages false",
        "gamerule keep_inventory false", "kill @e[tag=rodaje]", "bossbar remove rodaje:x"]
PLANOS = {}
ESPADA = "diamond_sword[enchantment_glint_override=true]"
ESPADA_N = "netherite_sword[enchantment_glint_override=true]"
HACHA = "diamond_axe[enchantment_glint_override=true]"


def plano(nombre, dura, hora, camara=None, sombreador="U", **o):
    d = {"dura": round(dura + COLA, 4), "antes": o.pop("antes", 1), "sombreador": sombreador, "ordenes": BASE + [f"time set {hora}"] + o.pop("ordenes", [])}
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


def reloj(velocidad):
    """De segundos de vídeo a segundos de juego, como Toma.java: los sucesos y los actores van con el del juego."""
    def v(t):
        if t <= velocidad[0][0]:
            return velocidad[0][1]
        for a, b in zip(velocidad, velocidad[1:]):
            if t < b[0]:
                u = (t - a[0]) / (b[0] - a[0])
                return a[1] * (b[1] / a[1]) ** (u * u * (3 - 2 * u))
        return velocidad[-1][1]
    return lambda t: t if t <= 0 else round(sum(v((i + 0.5) / 1000) for i in range(round(t * 1000))) / 1000, 3)


def malla(nombre, p, desde=0):
    """Una escena de Ivy (clips.py), con los pies en p."""
    return {"malla": nombre, "p": p, "desde": desde}


SIN_LETREROS = lambda hasta: [{"t": -0.8, "cmd": "execute positioned -18.5 92.3 -4.5 as @e[type=text_display,distance=..3] run data merge entity @s {view_range:0f}"}] \
    + [{"t": round(-0.8 + 0.1 * i, 2), "cmd": c} for i in range(int((hasta + 0.8) / 0.1) + 1) for c in ("execute positioned 0 76 30 as @e[type=text_display,distance=..75] on vehicle on passengers run data merge entity @s {view_range:0f}", "execute positioned 0 76 45 as @e[type=text_display,distance=..32] run data merge entity @s {view_range:0f}")]
SIN_IVY, CON_IVY = [{"t": -0.98, "ivy": False}], [{"t": -0.98, "ivy": True}]  # Retira a la Ivy de la plaza cuando sale la de las escenas.


def suave(u):
    return u * u * (3 - 2 * u)


def sale(u):
    """Arranca fuerte y frena."""
    return 1 - (1 - u) ** 3


def actor(nombre, p, yaw=0, pitch=0, hace=(), modo=None, vida=None, **equipo):
    d = {"nombre": nombre, "p": [round(v, 3) for v in p], "yaw": yaw, "pitch": pitch, "hace": list(hace)}
    if modo:
        d["modo"] = modo
    if vida:
        d["vida"] = vida
    if equipo:
        d["equipo"] = equipo
    return d


def cohete(t, x, y, z, vida, colores, forma="large_ball"):
    c = ",".join(str(v) for v in colores)
    return {"t": round(t, 3), "cmd": f"summon firework_rocket {x} {y} {z} {{LifeTime:{vida},Tags:[\"rodaje\"],FireworksItem:{{id:\"minecraft:firework_rocket\",count:1,components:{{\"minecraft:fireworks\":"
                                    f"{{flight_duration:1,explosions:[{{shape:\"{forma}\",colors:[I;{c}],fade_colors:[I;16777215],has_trail:true,has_twinkle:true}}]}}}}}}}}"}


def fuego(t, x, y, z, colores, forma="bola", v=2.0, g=9.5, n=340):
    """Lo dibuja el cliente, a cualquier distancia. Radio: unas 11 v."""
    return {"t": round(t, 3), "p": [x, y, z], "c": list(colores), "forma": forma, "v": v, "g": g, "n": n}


ORO, BLANCO, AZUL, ROSA, ROJO = 16766720, 16777215, 4886745, 16738740, 16729156

# ================================================================ Acto 1: el amanecer
D = 8 * T
plano("amanecer", D, 22950, [k(0, (-207, 84.2, -1.5), (-90, -4), 62), k(D * 0.5, (-196, 90.5, -1.5), (-90, -1), 60), k(D + COLA, (-180, 100, -1.5), (-90, 3), 57)],
      ordenes=["gamerule advance_time true", "time rate 9"], pulso=0.08)

D = 4 * T
plano("calvas", D, 350, [k(0, (198.1, 105.95, -4.15), (90, 2), 44), k(D + COLA, (197.45, 105.8, -4.05), (91.5, 1.6), 39)],
      ordenes=["setblock 195 103 -4 barrier", "setblock 195 103 -3 barrier"], pulso=0.12,
      actores=[actor("DonCalvo", (195.6, 104, -3.5), 90, 2, [{"t": -0.8, "mira": [120, 104, -6]}])])

CABEZAS = ["Calvorota", "BolaDeBillar", "ReyCalvo", "PeluquinLoco"]
FX = [20.0 + 1.5 * i for i in range(5)]
CAM = [k(0, (FX[0] - 0.08, 114.72, -80.95), (180, 1), 40)]
for i, x in enumerate(FX[1:4], 1):  # Medio tiempo por calva, a golpe de cámara.
    CAM += [k(i * T / 2 - 0.01, (FX[i - 1] + 0.02, 114.72, -80.95), (180, 1), 40), k(i * T / 2 + 0.085, (x, 114.72, -80.95), (180, 1), 40)]
CAM += [k(2 * T - 0.01, (FX[3] + 0.02, 114.72, -80.95), (180, 1), 40), k(2 * T + 0.10, (FX[4], 114.66, -80.75), (180, 1.5), 44), k(2 * T + 0.72, (FX[4], 114.64, -80.72), (180, 1.5), 43), k(4 * T, (FX[4], 114.62, -80.95), (180, 1), 46), k(4 * T + COLA, (FX[4], 114.62, -81.0), (180, 1), 46)]
plano("fila", D, 23800, CAM, ordenes=[f"setblock {x} 116 -81 light[level=12]" for x in (20, 23, 26)], mallas=[malla("melena", (FX[4], 113, -82.5))],
      actores=[actor(n, (x, 113, -82.5), 0, 0, [{"t": -0.9, "mira": [x - 3, 114.4, -70]}, {"t": i * T / 2 - 0.12, "mira": [x, 114.7, -80.9]}]) for i, (n, x) in enumerate(zip(CABEZAS, FX))])

# ================================================================ Acto 2: el título
D = 8 * T
REPARTO = ["Calvorota", "BolaDeBillar", "SinPelo", "Alopecio", "CalvaBrillante", "Coronilla", "ReyCalvo", "Pulidor", "CeroPelos", "Reluciente", "Alopecia", "Calvinator"]
SALTOS = lambda i, d, cada=1: [{"t": round(t * T + 0.03 * (i % 3) - 0.1, 3), "salta": True} for t in range(0, int(d / T) + 1, cada)]
BRAZOS = lambda i, d: [{"t": round(0.27 * j + 0.05 * (i % 5) - 0.4, 3), "gesto": True} for j in range(int((d + 0.6) / 0.27))]
plano("titulo", D, 1200, [
    k(0, (0, 104, -44), (180, -3), 104), k(0.22, (0, 98.5, -10), (180, -2.5), 98), k(0.55, (0, 91.5, 34), (180, -2.6), 84),
    k(1.1, (0, 89, 52), (180, -3), 72), k(2.2, (0, 88.2, 58.5), (180, -3.2), 66), k(D + COLA, (0, 87.8, 62.5), (180, -3.4), 63)],
    sombreador="P", pulso=0.12, golpes=[[0.0, 1.6], [2 * T, 0.5]],
    actores=[actor("DonCalvo", (0.5, 121, -82.5), 0, 0, SALTOS(0, D, 2) + BRAZOS(0, D), mano="golden_sword[enchantment_glint_override=true]")]
    + [actor(n, (x, 113, -82.5), 0, 0, SALTOS(i + 1, D) + BRAZOS(i + 1, D)) for i, (n, x) in enumerate(zip(REPARTO, [-52.5, -43.5, -34.5, -25.5, -16.5, 15.5, 24.5, 33.5, 42.5, 51.5, -11.5, 10.5]))],
    sucesos=CON_IVY + SIN_LETREROS(4.5), fuegos=[fuego(t * T, x, y, -100 - 12 * (i % 3), c, f, v) for i, (t, x, y, c, f, v) in enumerate([
        (0.0, -46, 150, (ORO, BLANCO), "bola", 2.4), (0.0, 46, 153, (AZUL, BLANCO), "bola", 2.4), (0.5, 0, 166, (ORO,), "anillo", 2.6), (2, -70, 146, (AZUL, BLANCO), "estrella", 2.0), (2, 68, 148, (ORO, BLANCO), "estrella", 2.0), (2, 0, 162, (ORO, ROSA), "bola", 2.7),
        (3, -30, 158, (ROSA, BLANCO), "anillo", 1.9), (3, 32, 156, (AZUL, BLANCO), "anillo", 1.9), (4, -54, 154, (ORO, ROSA), "bola", 2.5), (4, 18, 164, (BLANCO, ORO), "estrella", 2.2), (4, 72, 146, (AZUL,), "bola", 2.0),
        (5, -12, 150, (ORO, BLANCO), "anillo", 2.0), (6, -28, 162, (BLANCO, AZUL), "bola", 2.6), (6, 50, 156, (ORO, BLANCO), "bola", 2.5), (7, -72, 148, (ORO,), "estrella", 2.0), (7, 8, 160, (ROSA, ORO), "bola", 2.6)])])

# ================================================================ Acto 3: la ciudad, cortes de dos tiempos
D = 2 * T
plano("plaza", 4 * T, 11300, [k(0, (15.02, 75.66, -1.52), None, 60, (17.3, 76.05, -3.55)), k(0.5, (15.18, 75.6, -1.66), None, 57, (17.3, 76.05, -3.55)), k(4 * T + COLA, (15.5, 75.58, -1.86), None, 53, (17.25, 76.15, -3.6))], antes=1.6,
      ordenes=["setblock 14 77 -1 light[level=12] keep", "setblock 15 76 0 light[level=11] keep",
               'summon cat 16.84 75 -4.47 {Tags:["rodaje"],variant:"minecraft:white",NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Sitting:1b,Rotation:[30f,5f]}'], golpes=[[0.03, 0.9], [3 * T, 0.6]], pulso=0.12, mallas=[malla("saludo", (17.25, 75, -3.5))],
      sucesos=[{"t": -1.5, "ivy": False}, {"t": -1.4, "cmd": "execute positioned 17.5 75 -5.5 as @e[type=minecraft:text_display,distance=..16] run data merge entity @s {view_range:0f}"}, *[{"t": t, "cmd": "execute positioned 17.5 75 -5.5 run tp @e[type=cat,distance=..9,tag=!rodaje] 17.5 60 -5.5"} for t in (-1.4, -1.2)]]
      + [{"t": round(3 * T + 0.02 * i, 3), "cmd": f"particle dust{{color:[{c}],scale:1.1}} 17.25 77.0 -3.5 0.8 0.5 0.8 0 9"} for i, c in enumerate(["0.36,1.0,0.78", "0.98,0.8,0.33", "0.77,0.63,0.87", "1.0,0.51,0.84", "0.47,0.86,1.0"])])
plano("tunel", D, 1500, [k(0, (0, 78.2, 52), (0, -4), 88), k(0.45, (0, 77.6, 74), (0, -5), 96), k(D + COLA, (0, 77.2, 108), (0, -6), 88)], pulso=0.1)
plano("noria", D, 11200, orbita((-84.5, 98.5, 44.5), (44, 36), 238, 200, D + COLA, (4, -9), (-84.5, 99, 44.5), (62, 66), balanceo=-3))
# Ivy sobre el ghast feliz: vuela hacia la cámara, con la ciudad y las letras detrás. El ghast y ella solo existen en el cliente.
D = 3 * T
GHAST = lambda t: (58 + 9.9585 * (t - 1), 108 - 0.9 * (t - 1) + 0.25 * math.sin(2.4 * t), 54 + 8.3563 * (t - 1))
junto = lambda t, d: tuple(a + b for a, b in zip(GHAST(t), d))
def LADO(t):  # delante de su cara, un poco a su izquierda: el nombre queda libre a la derecha del cuadro
    s = t / 1.9074
    d, g = 11.8 - 1.5 * s, math.radians(60 + 0.5 * s)
    return d * math.sin(g), 2.6 + 0.6 * s, d * math.cos(g)
MIRA = lambda t: ((4.1 - 0.3 * t / 1.9074) * math.sin(math.radians(140)), 3.0, (4.1 - 0.3 * t / 1.9074) * math.cos(math.radians(140)))
alas = lambda t, a, b: [[-0.95, *a], [2.1, *b]]
plano("ivy_ghast", D, 1300, [k(t, junto(t, LADO(t)), (0, 0, -2 + 3.5 * t / 1.9), 54 - 3 * t / 1.9, junto(t, MIRA(t))) for t in [0.24 * i for i in range(-1, 9)]], antes=1.6, sombreador="P", pulso=0.3, golpes=[[0, 0.8]],
      cosas=[{"tipo": "happy_ghast", "ruta": [k(t, GHAST(t), (-50, 0)) for t in [0.24 * i for i in range(-7, 10)]], "lleva": {"body": "purple_harness"}, "montada": True}], mallas=[{"malla": "jinete", "en": 0, "p": [0, 3.9, 1.25]}],
      actores=[actor("DonCalvo", (32.885, 118.165, 19.804), -50, 0, [{"t": -0.95, "planea": True, "vuela": alas(0, (32.885, 118.165, 19.804), (70.632, 113.773, 56.18))}], peto="elytra", mano="firework_rocket"),
               actor("Calvorota", (39.0, 119.4, 9.6), -50, 0, [{"t": -0.95, "planea": True, "vuela": alas(0, (39.0, 119.4, 9.6), (69.4, 116.4, 35.1))}], peto="elytra", mano=ESPADA)],
      sucesos=[{"t": -1.5, "ivy": False}] + [{"t": t, "cmd": "execute positioned -22 135 -10 as @e[type=text_display,distance=..34] run data merge entity @s {view_range:0f}"} for t in (-0.9, -0.5, -0.1)])
D = 2 * T
plano("cerezos", D, 1200, [k(0, (0, 77.2, -156), (180, -6), 92), k(D + COLA, (0, 79.5, -246), (180, -7), 84)], sombreador="P", pulso=0.1)
VECINOS = [("paco", "sponge"), ("maruja", "shears"), ("anselmo", "stick"), ("chema", "writable_book"), ("lucia", "spyglass"), ("tono", "honey_bottle"), ("remedios", "poppy"),
           ("iker", "iron_ingot"), ("berto", "recovery_compass"), ("nuria", "copper_ingot"), ("fermin", "fishing_rod"), ("candela", "bread"), ("gus", "goat_horn"), ("pura", "string")]
FOTO = []
for i, (n, m) in enumerate(VECINOS):  # Foto de grupo: dos filas en arco, la de atrás en los huecos.
    fila = i % 2
    a = math.radians((i - 6.5) * 6.6)
    x, z = math.sin(a) * 9.5 * (1 + 0.13 * fila), 21.5 - math.cos(a) * 9.5 * (1 + 0.13 * fila)
    FOTO.append(f'summon mannequin {x:.2f} {75 + 0.5 * fila} {z:.2f} {{immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:["rodaje"],Rotation:[{math.degrees(a):.1f}f,0f],'
                f'profile:{{texture:"calvoscraft:entity/vecino_{n}",model:"wide"}},equipment:{{head:{{id:"minecraft:paper",count:1,components:{{"minecraft:item_model":"calvoscraft:vecinos/{n}"}}}},mainhand:{{id:"minecraft:{m}",count:1}}}}}}')
plano("vecinos", D, 1400, [k(0, (3.4, 76.0, 20.6), None, 80, (-0.4, 76.9, 11)), k(D + COLA, (-1.3, 76.2, 18.4), None, 72, (0.1, 76.8, 11))], sombreador="P", ordenes=FOTO, pulso=0.1, mallas=[malla("posado", (0.1, 75, 15.4))], sucesos=SIN_IVY)
plano("mision", D, 1500, antes=1.4, hud=True, sinAviso=True, escala=4, ordenes=["gamemode survival @yo", "clear @yo", "item replace entity @yo hotbar.0 with diamond_sword", "item replace entity @yo hotbar.1 with bread 16",
      "item replace entity @yo hotbar.2 with golden_apple 5", "effect give @yo saturation 2 10 true", "tp @yo -3.2 75 5.5 90 4", "misiones poner @yo candela 2"],
      sucesos=CON_IVY + [{"t": 0.32, "mision": "candela"}],
      jugador={"semilla": 3, "hace": [{"t": -1.3, "cierra": True}, {"t": -1.2, "apunta": [-11.5, 76.6, 5.5], "suave": 14}, {"t": -0.7, "pulsa": "adelante correr"}, {"t": 0.22, "suelta": "adelante correr"}]})
plano("jardin", D, 10800, [k(0, (-105.4, 81.2, -291.7), None, 68, (-128, 77.5, -288)), k(D + COLA, (-112.5, 79.3, -289.6), None, 64, (-129, 77.2, -288.5))])
plano("calvomatica", D, 12700, antes=7.2, ordenes=["monedas dar DonCalvo 500"],
      camara=[k(0, (-4.4, 76.6, 3.3), None, 66, (-15.5, 79.2, -4.0)), k(D + COLA, (-5.5, 76.8, 2.3), None, 62, (-15.5, 79.4, -4.2))],
      actores=[actor("DonCalvo", (-9.2, 75, -1.9), 125, -10, SALTOS(1, D))],
      mallas=[malla("premio", (-10.1, 75, 0.7))], sucesos=SIN_IVY + [{"t": -7.15, "de": "DonCalvo", "cuenta": {"sinOro": 39, "monedas": 500}}, {"t": -6.5, "cmd": "execute as DonCalvo at @s run calvomatica tirar"}])
plano("gran_calva", D, 23600, orbita((-40, 76, -289), (17, 13), -36, 16, D + COLA, (2.4, 4.2), (-40, 84.6, -289), (58, 54)))
plano("ajedrez", D, 1600, [k(0, (106.5, 80.5, -305), None, 66, (125, 77.5, -289)), k(D + COLA, (108.5, 79.2, -296), None, 62, (125, 77.5, -289.5))], sombreador="P")

# ================================================================ Acto 4: las parcelas
D = 6 * T
CASAS = [(33, 74, -207, "moderna", -0.2, 1.7), (113, 73, -207, "castillo_calvo", 0.1, 2.2), (33, 73, -247, "azul", 0.4, 1.8), (73, 73, -247, "tradicional", 0.7, 1.8), (113, 74, -247, "moderna", 1.0, 1.7), (153, 74, -247, "teja", 1.2, 1.6),
         (73, 74, -287, "castillo_calvo", 1.3, 1.7), (33, 75, -327, "teja", 1.5, 1.5), (73, 74, -327, "azul", 1.6, 1.5), (113, 75, -327, "tradicional", 1.8, 1.3)]
plano("parcelas", D, 1800, [k(0, (74, 136, -134), (196, 32), 60), k(D + COLA, (44, 122, -176), (205, 28.5), 57)], sombreador="P",
      ordenes=[o for x, y, z, *_ in CASAS for o in (f"fill {x} {y} {z} {x + 13} {y} {z + 13} grass_block", f"fill {x} {y + 1} {z} {x + 13} {y + 15} {z + 13} air")],
      casas=[{"esquina": [x, y, z], "casa": n, "t": t, "dura": d} for x, y, z, n, t, d in CASAS])

DUENO = ["parcela admin asignar 37 DonCalvo"]
D = 3.5 * T
plano("portico", D, 1500, [k(0, (31, 77.4, -135.2), (180, -3), 57), k(D + COLA, (31, 77.5, -136.7), (180, -4), 56)], sombreador="P", ordenes=DUENO, golpes=[[i * T / 2, 0.35] for i in range(7)],
      sucesos=[{"t": -0.9, "de": "DonCalvo", "entrada": "arco"}] + [{"t": round(i * T / 2 - 0.05, 3), "de": "DonCalvo", "entrada": e} for i, e in enumerate(["arco", "jardin", "cristal", "oriental", "piedra", "neon", "dorada"])],
      casas=[{"esquina": [24, 75, -158], "casa": "castillo_calvo", "t": 99, "dura": 1}], mallas=[malla("magia", (28.3, 76, -140.9))], actores=[actor("DonCalvo", (31, 76, -130), 180)])
D = 4.5 * T
plano("casa", D, 1500, [k(0, (31, 77.6, -137.4), None, 62, (31, 78.6, -152)), k(0.5 * D, (31, 80.6, -133.6), None, 62, (31, 80.2, -152)), k(D + COLA, (31, 83.4, -130.8), None, 60, (31, 80.8, -152))],
      sombreador="P", ordenes=DUENO, sucesos=[{"t": -0.9, "de": "DonCalvo", "entrada": "dorada"}],
      casas=[{"esquina": [24, 75, -158], "casa": "castillo_calvo", "t": 0.1, "dura": D - 0.35}], actores=[actor("DonCalvo", (29.6, 76, -141.4), 180, -20, [{"t": -0.5, "mira": [31, 84, -151]}] + [{"t": round(0.3 * j, 2), "gesto": True} for j in range(9)], mano="golden_shovel")], mallas=[malla("dirige", (31.6, 76, -141.0))])
D = 2 * T
# En primera persona, con vuelo creativo: la corona de oro del castillo. El resto del aro lo ponen los amigos.
ARO = [(24 + x, -158 + z) for x, z in [(4, 5), (4, 4), (4, 3), (5, 2), (6, 2), (7, 2), (8, 2), (9, 3), (9, 4), (9, 5), (9, 6)]]
PONE = [(28.5, 89, -151.5), (29.5, 89, -150.5), (30.5, 89, -150.5), (31.5, 89, -150.5), (32.5, 89, -150.5), (31.5, 90, -150.5)]
plano("construir", D, 1500, antes=2.7, hud=True, sinAviso=True, sombreador="P", fov=78,
      ordenes=DUENO + ["op @yo", "gamemode creative @yo", "clear @yo", "item replace entity @yo hotbar.0 with gold_block 64", "item replace entity @yo hotbar.1 with diamond_block 64", "item replace entity @yo hotbar.2 with smooth_quartz 64",
      "item replace entity @yo hotbar.3 with light_blue_stained_glass 64", "item replace entity @yo hotbar.4 with cherry_planks 64", "item replace entity @yo hotbar.5 with sea_lantern 64", "item replace entity @yo hotbar.6 with flowering_azalea_leaves 64", "tp @yo 31 89 -147.9 180 34"],
      casas=[{"esquina": [24, 75, -158], "casa": "castillo_calvo", "t": -1.7, "dura": 0.05}],
      sucesos=[{"t": -1.72, "cmd": "fill 27 88 -157 35 91 -149 air"}, {"t": -1.25, "cmd": "fill 29 88 -155 32 88 -152 smooth_quartz"}] + [{"t": -1.3, "cmd": f"setblock {x} 88 {z} smooth_quartz"} for x, z in ARO + [(28, -152), (29, -151), (30, -151), (31, -151), (32, -151)]],
      jugador={"semilla": 5, "hace": [{"t": -2.6, "hueco": 0}, {"t": -1.75, "cierra": True}, {"t": -1.7, "vuela": True}, {"t": -1.4, "hueco": 0, "apunta": list(PONE[0]), "suave": 24}]
               + sum([[{"t": round(-0.32 + 0.2 * i, 2), "apunta": list(p), "suave": 30}, {"t": round(-0.15 + 0.2 * i, 2), "toca": "usar"}] for i, p in enumerate(PONE)], []) + [{"t": 0.68, "hueco": 1}]},
      mallas=[malla("premio", (29.5, 89.0, -153.6))],
      actores=[actor("Calvorota", (26.0, 89.3, -154.5), -90, 10, [{"t": -1.6, "vuela": [[-1.6, 26, 89.3, -153.5], [1.6, 26.2, 89.6, -156.5]]}, {"t": -1.5, "mira": [30, 89.2, -155]}] + [{"t": round(-1.1 + 0.3 * i, 2), "coloca": [ARO[i][0], 89, ARO[i][1], "gold_block"]} for i in range(5)] + [{"t": round(0.4 + 0.25 * i, 2), "coloca": [ARO[2 * i][0], 90, ARO[2 * i][1], "gold_block"]} for i in range(3)], modo="creativo", mano="gold_block"),
               actor("Alopecia", (36.0, 89.6, -153.0), 90, 10, [{"t": -1.6, "vuela": [[-1.6, 36, 89.6, -152.0], [1.6, 35.6, 89.9, -155.5]]}, {"t": -1.5, "mira": [32, 89.2, -154]}] + [{"t": round(-1.0 + 0.24 * i, 2), "coloca": [ARO[10 - i][0], 89, ARO[10 - i][1], "gold_block"]} for i in range(6)] + [{"t": round(0.5 + 0.25 * i, 2), "coloca": [ARO[10 - 2 * i][0], 90, ARO[10 - 2 * i][1], "gold_block"]} for i in range(3)], modo="creativo", mano="gold_block")])

# ================================================================ Acto 5: la puerta
random.seed(26)
# El prado de la puerta este, despejado y con flores donde no pisan la cámara ni los que pelean.
LIMPIO = ["fill 247 73 -24 286 77 24 air", "fill 247 72 -24 286 72 24 grass_block replace dirt", "fill 247 72 -24 286 72 24 grass_block replace coarse_dirt"]
LIMPIO += [f"setblock {random.randint(247, 285)} 73 {random.randint(-24, 24)} {random.choice(['cornflower', 'allium', 'oxeye_daisy', 'poppy', 'dandelion', 'short_grass', 'short_grass', 'short_grass'])}" for _ in range(130)]
LIMPIO += ["fill 233 73 -7 274 78 7 air"]
# Animales sueltos y objetos de otras tomas, fuera; y luz de relleno, porque a contraluz las caras saldrían negras.
LIMPIO += [f"tp @e[type={b},x=225,y=60,z=-60,dx=80,dy=40,dz=120] 255 -50 0" for b in ("sheep", "horse", "donkey", "cow", "pig", "chicken", "rabbit", "fox", "wolf")]
LIMPIO += ["kill @e[type=item]", "fill 238 75 -7 270 75 7 light[level=15] replace air"]
C = (262.5, 73, 0)
en = lambda x, y, z: (C[0] + x, C[1] + y, C[2] + z)
def tropa(clip, piel, x, z, giro, desde=0):
    """Una animación hecha mirando al sur, con otra piel y otro rumbo."""
    return {"malla": clip, "textura": piel, "p": [round(C[0] + x, 3), C[1], round(C[2] + z, 3)], "giro": giro, "desde": desde}
D = 6 * T
# Salen de la muralla en cuña, a paso lento, un pie en cada tiempo.
HEROES = [("anda1", "doncalvo", 0, 0), ("anda2", "calvorota", -1.5, 1.45), ("anda3", "reycalvo", -1.5, -1.45), ("anda4", "alopecia", -3.0, -2.9), ("anda2", "boladebillar", -3.0, 2.9), ("anda_maza", "calvinator", -4.4, -4.3), ("anda3", "sinpelo", -4.4, 4.3)]
plano("puerta", D, 12250, [k(0, (249.3, 73.45, 1.2), None, 50, (243.2, 74.85, 0)), k(D * 0.55, (250.0, 73.4, 0.3), None, 48, (244.9, 74.85, 0)), k(D + COLA, (250.6, 73.45, -0.5), None, 47, (246.6, 74.95, 0))], velocidad=[[0, 0.5]], antes=0.8, pulso=0.1, golpes=[[0, 0.8]], ordenes=LIMPIO,
      mallas=[tropa(c, p, 243.6 - C[0] + x, z, -90) for c, p, x, z in HEROES])
# El héroe no mira atrás: lo persiguen dos y, al tiempo siguiente, todo salta por los aires.
S = T
D = 2 * T + S
VEL = [[0, 0.5]]
J = reloj(VEL)
BOOM = (249.6, 74, -0.6)
random.seed(8)
CASCOTES = []
for i in range(26):
    a, f = random.uniform(0, 2 * math.pi), random.uniform(0.15, 0.55)
    CASCOTES.append({"t": J(S + 0.10), "cmd": f"summon falling_block {BOOM[0] + math.cos(a) * 1.2:.2f} {BOOM[1] + random.uniform(0.2, 1.4):.2f} {BOOM[2] + math.sin(a) * 1.2:.2f} {{Tags:[\"rodaje\"],BlockState:\"minecraft:{random.choice(['grass_block', 'dirt', 'coarse_dirt', 'magma_block', 'stone'])}\",Time:1,DropItem:0b,CancelDrop:1b,Motion:[{math.cos(a) * f:.2f},{random.uniform(0.45, 1.05):.2f},{math.sin(a) * f:.2f}]}}"})
soltar = lambda t, que, dx, dy, dz, v, n, p=BOOM: {"t": J(S + t), "cmd": f"particle {que} {p[0]:.2f} {p[1]:.2f} {p[2]:.2f} {dx} {dy} {dz} {v} {n} force"}
plano("explosion", D, 12300, [k(0, en(-0.2, 0.85, 0.75), None, 46, (258.0, 74.35, 0.15)), k(D + COLA, en(0.5, 0.75, 0.35), None, 42, (259.2, 74.5, 0))], velocidad=VEL, antes=0.8, pulso=0.15, golpes=[[S + 0.08, 2.8], [S + 0.2, 1.2]], ordenes=LIMPIO,
      mallas=[malla("explosion_don", (258.1, 73, 0), S), malla("explosion_v1", (258.1, 73, 0), S), malla("explosion_v2", (258.1, 73, 0), S)],
      sucesos=[{"t": J(S + 0.07), "cmd": f"fill 247 75 -3 252 78 2 light[level=15] replace air"}, soltar(0.07, "flame", 0.6, 0.6, 0.6, 0.46, 460), soltar(0.09, "lava", 1.5, 0.8, 1.5, 0, 70), soltar(0.22, "flame", 1.2, 1.6, 1.4, 0.24, 260), soltar(0.45, "flame", 1.6, 2.0, 1.8, 0.10, 120), soltar(0.14, "large_smoke", 1.4, 1.3, 1.6, 0.16, 120), soltar(0.40, "large_smoke", 1.8, 2.2, 2.0, 0.08, 120)]
              + [soltar(t, f"dust{{color:[{c}],scale:4}}", r, r * 0.9, r * 1.1, 0, n, (BOOM[0], BOOM[1] + h, BOOM[2])) for t, c, r, h, n in ((0.07, "1.0,0.93,0.62", 0.35, 0.2, 60), (0.10, "1.0,0.78,0.30", 0.65, 0.5, 110), (0.14, "1.0,0.58,0.14", 0.95, 0.8, 150), (0.20, "0.98,0.40,0.08", 1.25, 1.2, 170), (0.28, "0.80,0.24,0.06", 1.5, 1.7, 160), (0.40, "0.35,0.14,0.09", 1.7, 2.3, 140), (0.55, "0.15,0.10,0.10", 1.9, 2.9, 130), (0.75, "0.10,0.08,0.09", 2.1, 3.4, 110))] + CASCOTES)

# ================================================================ Acto 6: el combate
PRADO = LIMPIO
A = [("DonCalvo", ESPADA_N, "netherite_chestplate"), ("Calvorota", ESPADA, "iron_chestplate"), ("BolaDeBillar", ESPADA, "diamond_chestplate"), ("SinPelo", "iron_sword", "iron_chestplate"), ("ReyCalvo", HACHA, "golden_chestplate"), ("Alopecia", ESPADA, "iron_chestplate")]
B = [("PeluquinLoco", ESPADA_N, "leather_chestplate[dyed_color=11546150]"), ("Coronilla", ESPADA, "leather_chestplate[dyed_color=11546150]"), ("Calvinator", "mace", "leather_chestplate[dyed_color=1908001]"), ("Pulidor", HACHA, "chainmail_chestplate"),
     ("CeroPelos", ESPADA, "leather_chestplate[dyed_color=11546150]"), ("Reluciente", "diamond_spear", "chainmail_chestplate")]
XS, ZS = [264.6, 262.6, 264.0, 260.6, 262.0, 259.6], [0, 0.6, 1.9, 1.0, 2.6, 2.2]
D = T
IZQ = [("corre_salto", "doncalvo", 0.5, 4.3, 0), ("corre1", "calvorota", -1.1, 4.5, 0), ("corre2", "reycalvo", 1.8, 5.4, 0.05), ("corre3", "alopecia", -2.5, 5.6, 0), ("corre1", "boladebillar", -3.9, 5.0, 0.17), ("corre2", "sinpelo", 3.0, 7.0, 0.2), ("corre3", "calvabrillante", -0.3, 6.9, 0.12)]
DER = [("corre_salto2", "peluquinloco", -1.7, -4.6, 0), ("corre_maza", "calvinator", 3.1, -4.9, 0), ("corre1", "coronilla", -3.0, -4.2, 0.1), ("corre2", "pulidor", -4.2, -5.5, 0), ("corre3", "ceropelos", 4.0, -6.0, 0.15), ("corre1", "reluciente", -5.6, -4.6, 0.25), ("corre2", "alopecio", -0.4, -6.4, 0.1)]
plano("carga", D, 12250, [k(0, en(1.9, 0.5, -3.3), None, 66, en(-0.5, 1.5, 1.5)), k(D + COLA, en(1.5, 0.55, -2.8), None, 62, en(-0.35, 1.7, 0.5))], pulso=0.5, golpes=[[0, 1.4]], ordenes=PRADO, antes=0.8,
      mallas=[tropa(c, p, x, z, 180, d) for c, p, x, z, d in IZQ] + [tropa(c, p, x, z, 0, d) for c, p, x, z, d in DER],
      sucesos=[{"t": round(0.05 * i, 2), "cmd": f"particle block{{block_state:\"minecraft:grass_block\"}} {C[0]} 73.1 {s * (4.0 - 0.32 * i):.2f} 1.8 0.05 0.5 0.12 14 force"} for i in range(11) for s in (1, -1)])
# ================================================================ Los Juegos del Calvo: todos contra el Rey Creeper, en su fortaleza
# El escenario es el del juego (estructura juegos/fortaleza), puesto en el aire lejos de la ciudad para que no salga en ningún otro plano.
# El rey (jefe/rey.py) hace lo que en el juego: embiste, manda por los aires a quien pilla y se queda mareado. Las criaturas son de verdad y corren hacia dos señuelos que están detrás de la cámara.
JEFE = (372.0, 135, 25.0)
jf = lambda x, y, z: (round(JEFE[0] + x, 3), round(JEFE[1] + y, 3), round(JEFE[2] + z, 3))
FORTALEZA = [{"esquina": [327, 104, -23], "casa": "fortaleza", "t": 0, "dura": 0.1}]
# Luz de relleno por encima de las cabezas y a la altura de las caras: la muralla tapa el sol bajo.
RELLENO = ["fill 363 142 16 381 142 34 light[level=15] replace air", "fill 364 137 18 380 137 33 light[level=15] replace air"]
CORRE = lambda t: 0.35 - 12.0 * (T - 0.05 - t)  # por dónde va el rey antes de frenar


def criatura(tipo, x, z, v, mano=None, armadura=(), escala=None):
    e = ([f'mainhand:{{id:"minecraft:{mano}",count:1}}'] if mano else []) + [f'{h}:{{id:"minecraft:{i}",count:1}}' for h, i in zip(("head", "chest"), armadura)]
    a = [("movement_speed", v), ("follow_range", 64)] + ([("scale", escala)] if escala else [])
    p = jf(x, 0, z)
    return {"t": -2.2, "cmd": f'summon {tipo} {p[0]} {p[1]} {p[2]} {{Tags:["rodaje"],PersistenceRequired:1b,Silent:1b,Rotation:[0f,0f],equipment:{{{",".join(e)}}},attributes:[{",".join(f"""{{id:"minecraft:{n}",base:{q}d}}""" for n, q in a)}]}}'}


MALLA = ("chainmail_helmet", "chainmail_chestplate")
TROPA_REAL = [criatura("zombie", -1.5, -8.6, 0.40, "iron_sword", MALLA), criatura("vindicator", 1.6, -9.4, 0.42, "golden_axe", (), 1.6), criatura("husk", -3.7, -8.0, 0.36), criatura("zombie", 3.9, -8.2, 0.38, "iron_sword", MALLA),
              criatura("spider", 5.4, -6.0, 0.36), criatura("vindicator", -5.2, -7.6, 0.40, "iron_axe"), criatura("husk", 3.2, -12.4, 0.40), criatura("zombie", -1.2, -12.4, 0.42, "iron_sword", MALLA), criatura("vindicator", 1.2, -12.8, 0.43, "iron_axe")]


def rey(g, donde, tajo):
    """g: giro de DonCalvo y los suyos alrededor del rey. donde: el giro de cada uno. tajo: dónde cae la hoja."""
    b = lambda q: f'block{{block_state:"minecraft:{q}"}}'
    return dict(pulso=0.45, golpes=[[0, 1.0], [T, 4.8], [1.5 * T, 2.4]], antes=6, ordenes=RELLENO, casas=FORTALEZA,
                actores=[actor("Coronilla", jf(-7, 0, 14), 180, 0, vida=20, mano=ESPADA), actor("Pulidor", jf(7.5, 0, 14), 180, 0, vida=20, mano=ESPADA)],
                mallas=[{"malla": n, "p": JEFE, "giro": a, "desde": 0} for n, a in donde.items()],
                sucesos=TROPA_REAL + [{"t": round(0.05 * i, 2), "cmd": f"particle {q} {JEFE[0]} {JEFE[1] + 0.1} {JEFE[2] + CORRE(0.05 * i) - 0.6:.2f} {a} force"} for i in range(10) for q, a in (("dust_plume", "0.8 0.05 0.5 0.05 9"), (b("stone_bricks"), "0.8 0.05 0.5 0.15 10"))]
                + [{"t": T - 0.04, "cmd": f"particle {q} {JEFE[0]} {JEFE[1] + 0.1} {JEFE[2] + 0.6} {a} {v} {n} force"} for q, a, v, n in ((b("stone_bricks"), "2.2 0.1 2.2", 0.5, 110), (b("oxidized_cut_copper"), "2.6 0.1 2.6", 0.5, 60), ("poof", "1.8 0.1 1.4", 0.14, 9), ("dust_plume", "2.0 0.1 1.6", 0.2, 40))]
                + [{"t": 1.5 * T - 0.04, "cmd": f"particle {q} {tajo[0]:.2f} {tajo[1]:.2f} {tajo[2]:.2f} 0.12 0.12 0.12 {v} {n} force"} for q, v, n in (("crit", 0.9, 26), ("wax_on", 4.0, 16), ("end_rod", 0.22, 10))])


REY = lambda a: {"rey_cabeza": a, "rey_cuerpo": a, "rey_patas": a}
D = 2 * T
plano("rey", D, 12300, [k(0, jf(1.6, 0.5, 7.4), None, 65, jf(0, 2.6, 0)), k(T, jf(1.5, 0.5, 6.9), None, 63, jf(0, 3.0, 0)), k(1.5 * T, jf(1.45, 0.65, 6.6), None, 60, jf(0.05, 3.4, 0)), k(D + COLA, jf(1.3, 0.9, 6.2), None, 56, jf(0.1, 3.6, 0))],
      **rey(22, {"jefe_don": 22, "jefe_rey": 22, "jefe_alo": 22, "jefe_cal": -73, "jefe_bil": -118, **REY(2)}, jf(-0.15, 5.0, 1.5)))
# La cámara va detrás de la flecha hasta la manzana.
D = T
F = (262.5, 73, 0.5)
IDA = lambda u: (F[0] + 6.4 - 6.25 * u, 75.5 - 0.38 * u, F[2] + 0.45 - 0.43 * u)
LLEGA = 0.443
plano("flecha", D, 12250, [k(t, tuple(a + b for a, b in zip(IDA(t / LLEGA), (1.55, 0.14, 0.26))), None, 54 - 6 * t / LLEGA, (F[0], 74.82, F[2])) for t in (0, 0.15, 0.3, LLEGA)] + [k(D + COLA, (F[0] + 1.66, 75.16, F[2] + 0.42), None, 48, (F[0], 74.80, F[2]))], pulso=0.15, golpes=[[LLEGA, 1.6]], antes=0.8,
      ordenes=PRADO + ["fill 261 73 -1 261 75 1 hay_block", "setblock 261 75 0 target"], mallas=[malla("flecha_cal", F)],
      cosas=[{"tipo": "arrow", "ruta": [k(t, IDA(min(t, LLEGA) / LLEGA), (-90, -3.6)) for t in (-0.3, 0, 0.15, 0.3, 0.4425, LLEGA, 0.6, 2)]}],
      sucesos=[{"t": 0.44, "cmd": f"particle item{{item:\"minecraft:apple\"}} {F[0]} 75.1 {F[2]} 0.08 0.08 0.08 0.09 16 force"}, {"t": 0.44, "cmd": f"particle crit {F[0] - 0.4} 75.1 {F[2]} 0.05 0.1 0.1 0.35 10 force"}])
# Al fondo siguen peleando los de verdad.
FONDO = [actor(n, en(dx, 1, z + 1.3), 180, 0, [{"t": -3.4, "pelea": r, "garra": 0.8}], vida=20, mano=m, peto=q) for n, r, dx, z, m, q in [("Calvorota", "Coronilla", -8, 5.5, ESPADA, "iron_chestplate"), ("BolaDeBillar", "Calvinator", -10, -4.5, ESPADA, "diamond_chestplate")]] \
    + [actor(n, en(dx, 1, z - 1.3), 0, 0, [{"t": -3.4, "pelea": r, "garra": 0.8}], vida=20, mano=m, peto=q) for n, r, dx, z, m, q in [("Coronilla", "Calvorota", -8, 5.5, ESPADA, "leather_chestplate[dyed_color=11546150]"), ("Calvinator", "BolaDeBillar", -10, -4.5, "mace", "leather_chestplate[dyed_color=1908001]")]]
CURA = [{"t": round(-3.3 + 0.5 * i, 2), "cmd": "effect give @a[gamemode=survival] instant_health 1 3 true"} for i in range(13)]
D = T
CHISPA = lambda t, n, z: [{"t": t, "cmd": f"particle {q} {C[0]} 74.66 {C[2] + z} 0.04 0.06 0.04 {v} {c} force"} for q, v, c in (("crit", 0.5, n), ("electric_spark", 0.7, 2 * n))]
plano("choque", D, 12270, [k(0, en(3.0, 1.0, 0.5), (0, 0, 6), 48, en(0, 1.42, 0)), k(D + COLA, en(2.4, 1.45, -0.15), (0, 0, -4), 45, en(0, 1.5, 0))], antes=3.6, pulso=0.5, golpes=[[0.035, 2.4]], ordenes=PRADO, mallas=[malla("choque_don", C), malla("choque_pel", C)], actores=FONDO,
      sucesos=CURA + CHISPA(0.0, 18, -0.28) + CHISPA(0.2, 5, -0.5) + CHISPA(0.35, 6, -0.62))
# El mazazo.
D = T
SUELO = (263.0, 73.2, 0)
plano("mazo", D, 12250, [k(0, en(2.9, 0.5, 0.7), None, 66, en(-1.0, 2.1, 0)), k(0.21, en(2.75, 0.45, 0.6), None, 60, en(-0.4, 0.95, 0)), k(D + COLA, en(2.6, 0.7, 0.2), None, 58, en(-0.3, 1.1, 0))], pulso=0.3, golpes=[[0.21, 4.2]], ordenes=PRADO, antes=0.8, mallas=[malla(n, C) for n in ("mazo_cal", "mazo_pul", "mazo_cer", "mazo_cor")],
      sucesos=[{"t": 0.2, "cmd": f"particle {q} {SUELO[0]} {SUELO[1]} {SUELO[2]} {a} {v} {n} force"} for q, a, v, n in (("dust_pillar{block_state:\"minecraft:dirt\"}", "0.8 0.1 0.8", 0.4, 40), ("block{block_state:\"minecraft:grass_block\"}", "1.2 0.1 1.2", 0.5, 60), ("crit", "0.4 0.1 0.4", 0.9, 24))]
      + [{"t": 0.2, "cmd": f"summon falling_block {SUELO[0] + math.cos(a) * 1.8:.2f} 73.2 {SUELO[2] + math.sin(a) * 1.8:.2f} {{Tags:[\"rodaje\"],BlockState:\"minecraft:{'grass_block' if i % 2 else 'dirt'}\",Time:1,DropItem:0b,CancelDrop:1b,Motion:[{math.cos(a) * 0.24:.2f},{0.34 + 0.07 * (i % 3):.2f},{math.sin(a) * 0.24:.2f}]}}"} for i, a in enumerate([2.0 + q * 0.57 for q in range(5)])])
MANOS = ["item replace entity @yo hotbar.0 with diamond_sword[enchantment_glint_override=true]", "item replace entity @yo hotbar.1 with bow[enchantment_glint_override=true]", "item replace entity @yo hotbar.2 with golden_apple 8", "item replace entity @yo hotbar.3 with ender_pearl 16",
         "item replace entity @yo hotbar.4 with splash_potion", "item replace entity @yo hotbar.5 with cooked_beef 32", "item replace entity @yo hotbar.6 with cobweb 12", "item replace entity @yo hotbar.7 with water_bucket", "item replace entity @yo hotbar.8 with totem_of_undying",
         "item replace entity @yo weapon.offhand with shield", "item replace entity @yo armor.chest with netherite_chestplate", "item replace entity @yo armor.legs with diamond_leggings", "item replace entity @yo armor.feet with diamond_boots"]
plano("primera", D, 12280, antes=4.2, hud=True, sinAviso=True, fov=82, golpes=[[0, 1.0]], ordenes=PRADO + ["gamemode survival @yo", "clear @yo", "effect give @yo saturation 2 10 true"] + MANOS + ["tp @yo 266 73 1 90 4"],
      jugador={"semilla": 11, "hace": [{"t": -4.1, "cierra": True}, {"t": -4.0, "hueco": 0}, {"t": -3.6, "pelea": "Calvinator", "frente": 90}]},
      actores=[actor("Calvinator", (260.5, 74, 0), -90, 0, [{"t": -3.4, "pelea": "@camara", "garra": 0.35, "frente": -90}], mano=ESPADA, peto="chainmail_chestplate"), actor("Pulidor", (257, 74, 5), -90, 0, [{"t": -3.8, "pelea": "BolaDeBillar", "garra": 0.8}], mano=HACHA, peto="chainmail_chestplate"),
               actor("BolaDeBillar", (257, 74, 7.6), 180, 0, [{"t": -3.8, "pelea": "Pulidor", "garra": 0.8}], mano=ESPADA, peto="diamond_chestplate")],
      sucesos=[{"t": round(-3.5 + 0.5 * i, 2), "cmd": "effect give @a[gamemode=survival] instant_health 1 3 true"} for i in range(10)])
# La esquiva: el tajo pasa a cámara lenta sobre la calva. Y, visto de frente, vuelve el golpe.
D = 2 * T
VEL = [[0, 1], [0.5, 1], [0.58, 0.08], [1.05, 0.08], [1.072, 1]]
plano("critico", D, 12150, [k(0, en(4.1, 1.2, -0.7), None, 42, en(0, 1.2, -0.3)), k(0.5, en(3.2, 1.18, 0.3), None, 42, en(0, 1.12, 0.3)), k(0.8, en(2.55, 1.36, 0.8), None, 43, en(0, 1.06, 0.42)), k(D, en(2.15, 1.52, 1.05), None, 45, en(0, 1.04, 0.5)), k(D + COLA, en(2.1, 1.55, 1.1), None, 45, en(0, 1.08, 0.5))],
      velocidad=VEL, ordenes=PRADO, antes=3.6, pulso=0.12, mallas=[malla("critico_don", C), malla("critico_pel", C)], sucesos=CURA,
      actores=[actor("Calvorota", en(-13, 1, 8.5), 180, 0, [{"t": -3.4, "pelea": "Coronilla", "garra": 0.8}], vida=20, mano=ESPADA, peto="iron_chestplate"),  # una sola pareja al fondo, lejos: la otra tapaba el arco
               actor("Coronilla", en(-13, 1, 5.9), 0, 0, [{"t": -3.4, "pelea": "Calvorota", "garra": 0.8}], vida=20, mano=ESPADA, peto="leather_chestplate[dyed_color=11546150]")])
D = T
plano("critico2", D, 12150, [k(0, en(0.95, 0.75, -4.3), (0, 0, -3), 50, en(0, 1.2, 0)), k(D + COLA, en(0.75, 0.7, -4.7), (0, 0, 2), 54, en(0.05, 1.45, 0))], golpes=[[0.022, 3.0]], ordenes=PRADO, antes=3.6, pulso=0.3, mallas=[malla("critico_don", C, round(-2 * T, 5)), malla("critico_pel", C, round(-2 * T, 5))], actores=FONDO,
      sucesos=CURA + [{"t": 0.0, "cmd": f"particle {q} {C[0]} 74.3 -0.35 0.2 0.3 0.2 {v} {n} force"} for q, v, n in (("crit", 1.0, 50), ("enchanted_hit", 0.8, 30), ("firework", 0.25, 14))])
D = 2 * T
# La cripta se construye al llegar la cámara: la luz se pone después.
CRIPTA = [{"t": -2.55, "cmd": f"setblock {x} {y} {z} {b} keep"} for x, y, z, b in [*[(x, 3, z, "light[level=15]") for x, z in ((291, -563), (300, -563), (291, -571), (300, -571), (295, -564), (295, -570), (292, -567), (299, -567))], (295, 5, -567, "light[level=15]"),
          (293, 1, -563, "torch"), (299, 1, -564, "torch"), (291, 1, -570, "torch"), (301, 1, -571, "torch"), (296, 1, -573, "soul_torch"), (289, 1, -566, "torch")]]
plano("mazmorra", D, 18000, [k(0, (289.0, 5.0, -560.2), None, 54, (295.6, 1.6, -567.8)), k(D + COLA, (291.4, 3.0, -562.1), None, 46, (295.8, 1.7, -567.8))], antes=2.6, pulso=0.5, golpes=[[0, 1.2], [T, 1.0]], paciencia=9000,
      actores=[actor("DonCalvo", (295, 1.2, -566), 180, 0, [{"t": -2.2, "pelea": "#z1"}, {"t": -0.3, "pelea": "#z2"}, {"t": 0.6, "pelea": "#z3"}], mano=ESPADA_N, otra="torch", peto="netherite_chestplate"),
               actor("Calvorota", (297.5, 1.2, -564.5), 180, 0, [{"t": -2.2, "pelea": "#z4"}, {"t": 0.2, "pelea": "#z5"}], mano=ESPADA, otra="shield", peto="iron_chestplate")],
      sucesos=CRIPTA + [{"t": -2.5, "cmd": f"summon {m} {x} 1.2 {z} {{Tags:[\"rodaje\",\"{e}\"],PersistenceRequired:1b,Health:{v}f}}"} for m, x, z, e, v in [("zombie", 295, -570, "z1", 6), ("husk", 297, -571, "z2", 6), ("zombie", 293, -571, "z3", 20), ("skeleton", 299, -569, "z4", 8), ("zombie", 300, -567, "z5", 20)]])
VUELO = [[-0.95, 116.5, 64, 124], [1.6, 110, 55.5, 66]]
va = lambda t: [a + (b - a) * (t + 0.95) / 2.55 for a, b in zip(VUELO[0][1:], VUELO[1][1:])]
tras = lambda t, d: [v + q for v, q in zip(va(t), d)]
plano("nether", D, 6000, [k(0, tras(0, (1.6, 1.5, 7.2)), None, 82, tras(0, (-0.6, 0.2, -6))), k(D + COLA, tras(D + COLA, (-1.8, 1.0, 6.6)), None, 76, tras(D + COLA, (0.6, 0.4, -6)))], mundo="minecraft:the_nether", radio=10, paciencia=20000, pulso=0.5,
      actores=[actor("DonCalvo", (115.5, 60.5, 104), 180, 0, [{"t": -0.95, "planea": True, "vuela": VUELO}], peto="elytra", mano="firework_rocket"),
               actor("Calvorota", (121, 62, 101), 180, 0, [{"t": -0.95, "planea": True, "vuela": [[-0.95, 121.5, 66, 119], [1.6, 114.5, 57, 60]]}], peto="elytra", mano=ESPADA),
               actor("Alopecia", (110, 64, 99), 180, 0, [{"t": -0.95, "planea": True, "vuela": [[-0.95, 111, 67, 117], [1.6, 105, 58.5, 58]]}], peto="elytra", mano=ESPADA)],
      sucesos=[{"t": -0.94, "cmd": "execute in minecraft:the_nether run setblock %d %d %d light[level=14] keep" % tuple(round(v) for v in tras(-0.9 + 0.16 * i, (0, 2, 2)))} for i in range(16)]
      + [{"t": -0.9, "cmd": "execute in minecraft:the_nether run summon ghast 101 63 58 {Tags:[\"rodaje\"],NoAI:1b,Rotation:[-20f,0f]}"}, {"t": -0.9, "cmd": "execute in minecraft:the_nether run summon ghast 124 66 48 {Tags:[\"rodaje\"],NoAI:1b,Rotation:[20f,0f]}"}])
POSA = "@e[type=ender_dragon,limit=1]"
plano("end", D, 6000, [k(0, (3.4, 64.7, 20.0), None, 56), k(D + COLA, (1.9, 64.4, 18.6), None, 51)], mundo="minecraft:the_end", radio=10, paciencia=20000, antes=3.4, pulso=0.5, golpes=[[0, 1.4]], apunta="!ender_dragon", alto=0.9, blando=9,
      sucesos=[{"t": t, "cmd": f"execute in minecraft:the_end run {c}"} for t, c in [(-3.35, f"tp {POSA} 0.5 67 0.5 180 0"), (-3.3, f"data merge entity {POSA} {{DragonPhase:7}}")]],
      actores=[actor("DonCalvo", (0.6, 64, 13.5), 180, -20, [{"t": -3, "mira": [0.5, 70, 0.5]}], mano=ESPADA_N, otra="shield", peto="netherite_chestplate")])

D = 5 * T
VEL = [[0, 0.1], [0.5, 0.1], [0.536, 1]]
J = reloj(VEL)
# «Quien pierde un combate deja aquí su calva»: la peluca vuela y cae en la calva de la tumba. El rival de verdad, invisible, deja la tumba al morir.
plano("calva", D, 12250, [k(0, en(3.5, 1.5, 0.9), None, 46, en(0, 1.45, -0.7)), k(T, en(3.3, 1.35, 0.5), None, 46, en(0, 1.55, -0.9)), k(1.15, en(3.7, 0.9, 0.2), None, 56, en(0, 1.9, -1.0)), k(1.62, en(3.2, 1.0, -0.9), None, 48, en(0, 1.25, -1.25)), k(D + COLA, en(2.6, 1.05, -1.5), None, 44, en(0, 1.15, -1.0))],
      antes=3.8, ocultos="PeluquinLoco", sinCarteles=True, velocidad=VEL, golpes=[[T, 2.4], [1.62, 0.8]], ordenes=PRADO + ["effect give @e[type=player,name=PeluquinLoco,limit=1] invisibility 60 0 true"], pulso=0.1, mallas=[malla("calva_don", C), malla("calva_pel", C)],
      actores=[actor("PeluquinLoco", en(0, 1, -1.5), 0, 0, [])],
      sucesos=[{"t": -0.6, "cmd": "item replace entity @e[type=player,name=PeluquinLoco,limit=1] inventory.5 with cooked_beef 5"}, {"t": J(0.53), "cmd": f"particle crit {C[0]} 74.8 -1.3 0.15 0.15 0.15 0.8 24"}, {"t": J(0.99), "cmd": "damage @e[type=player,name=PeluquinLoco,limit=1] 1000 generic_kill"}, {"t": J(1.04), "cmd": "tp @a[name=PeluquinLoco] 262.5 40 -1.5"},
               {"t": J(1.0), "cmd": f"particle poof {C[0]} 73.7 -1.5 0.25 0.4 0.25 0.03 14"}, {"t": J(1.1), "cmd": "execute if block 262 73 -2 universal_graves:grave run setblock 262 73 -2 universal_graves:grave[rotation=14]"},
               {"t": J(1.6), "cmd": f"particle dust{{color:[1.0,0.80,0.25],scale:1}} {C[0]} 74.5 -1.5 0.3 0.15 0.3 0 14"}])

# ================================================================ Acto 7: todos juntos
D = 3 * T
CORRO = [(1.4 + math.sin(math.radians(a)) * r, 10.5 - math.cos(math.radians(a)) * r) for r, l in ((4.2, (-62, -31, 0, 31, 62)), (6.4, (-66, -44, -22, 0, 22, 44, 66))) for a in l]
plano("grupo", D, 1300, [k(0, (0, 104, -50), (180, -3), 98), k(0.3, (0, 96, -22), (180, -3), 92), k(0.75, (0.7, 80, 13), (180, -3), 82), k(1.1, (1.4, 76.75, 17.3), (180, -7), 73), k(D + COLA, (1.4, 76.45, 18.2), (180, -8.5), 68)], sombreador="P", pulso=0.1,
      actores=[actor(n, (x, 75.2, z), 0, 0, SALTOS(i, D) + BRAZOS(i, D)) for i, (n, (x, z)) in enumerate(zip(["Calvorota", "Alopecia", "DonCalvo", "ReyCalvo", "BolaDeBillar", "SinPelo", "Alopecio", "CalvaBrillante", "PeluquinLoco", "Coronilla", "Calvinator", "Reluciente"], CORRO))],
      mallas=[malla("fiesta", (1.4, 75, 14.0))], sucesos=SIN_IVY + SIN_LETREROS(D + COLA), fuegos=[fuego(t * T, x, y, -100 - 12 * (i % 3), c, f, v) for i, (t, x, y, c, f, v) in enumerate([(0, -40, 150, (ORO, BLANCO), "bola", 2.4), (0, 42, 152, (AZUL, BLANCO), "bola", 2.4), (1, -64, 140, (AZUL, BLANCO), "bola", 2.6), (1, 66, 142, (ORO, BLANCO), "bola", 2.6),
             (1.5, -26, 158, (ROSA, BLANCO), "anillo", 2.2), (1.5, 30, 160, (AZUL, BLANCO), "anillo", 2.2), (2, 0, 162, (ORO, ROSA), "bola", 2.9), (2.5, -58, 150, (BLANCO, AZUL), "estrella", 2.4), (2.5, 58, 150, (ORO, BLANCO), "estrella", 2.4)])])

if __name__ == "__main__":
    SALIDA.mkdir(parents=True, exist_ok=True)
    for n, d in PLANOS.items():
        (SALIDA / f"{n}.json").write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
    print(len(PLANOS), "planos en", SALIDA)
