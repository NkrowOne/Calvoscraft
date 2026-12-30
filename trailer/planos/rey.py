#!/usr/bin/env python3
"""El Rey Creeper y su fortaleza, listos para el plano «rey». python3 rey.py CARPETA_MALLAS [CARPETA_CASAS]

Hace lo que en el juego: embiste inclinado hacia delante, manda por los aires a quien pilla y, cuando le dan, se tambalea mareado.
Los modelos, la estructura y las rejas salen de la rama del juego; aquí solo se les da movimiento."""
import importlib.util, json, math, sys
from pathlib import Path
import numpy as np
from PIL import Image

s = importlib.util.spec_from_file_location("hazlo", "/work/jefe/hazlo.py"); h = importlib.util.module_from_spec(s); s.loader.exec_module(h)
A = h.A = Path("/work/jefe2")
T, E, D, M, rampa, pasa, modelo, guarda = h.T, h.E, h.D, h.M, h.rampa, h.pasa, h.modelo, h.guarda
R = h.R = 60
DURA = 2 * T + 0.3
PISA, TAJO = T, 1.5 * T
V = 12.0  # bloques por segundo


def z_de(t):
    """Viene lanzado, frena de golpe en el pisotón y el tajo lo echa un poco hacia atrás."""
    z = 0.35 - V * (PISA - 0.05 - t) if t < PISA - 0.05 else 0.35 + 0.30 * (1 - math.exp(-(t - PISA + 0.05) / 0.035))
    return z - 0.45 * rampa(t, TAJO, TAJO + 0.22)


def pose(t):
    corre = 1 - rampa(t, PISA - 0.10, PISA - 0.01)
    f = 2 * math.pi * 3.0 * (t - PISA)  # el paso cae justo en el pisotón
    bota = 0.20 * abs(math.sin(f)) * corre
    alza = 0.42 * math.sin(math.pi * min(1, max(0, (t - PISA + 0.21) / 0.205))) if t < PISA else 0  # se alza y cae a plomo
    y = max(bota, alza)
    aplasta = 0.15 * rampa(t, PISA - 0.015, PISA + 0.035) * (1 - rampa(t, PISA + 0.07, PISA + 0.30)) + 0.06 * rampa(t, TAJO, TAJO + 0.03) * (1 - rampa(t, TAJO + 0.05, TAJO + 0.22))
    ancho, alto = 1 - 0.03 * corre + aplasta * 0.75, 1 + 0.04 * corre - aplasta
    inclina = 0.36 * corre - 0.30 * alza / 0.42 * (1 if t < PISA else 0) + 0.34 * rampa(t, PISA - 0.03, PISA + 0.03) * (1 - rampa(t, PISA + 0.05, PISA + 0.30)) - 0.06 * rampa(t, PISA + 0.12, TAJO) - 0.10 * rampa(t, TAJO, TAJO + 0.10)
    mareo = rampa(t, TAJO + 0.02, TAJO + 0.18)
    ladea = 0.05 * math.sin(f / 2) * corre + 0.15 * math.sin(2 * math.pi * 1.0 * (t - TAJO)) * mareo
    return M((0, y, z_de(t))) @ M(rx=inclina, rz=ladea) @ M(s=(ancho, alto, ancho)), inclina, y, ancho, corre, f, mareo


def rey(carpeta):
    n0, n1 = math.floor(-0.4 * R), math.ceil((DURA + 0.1) * R)
    ts = [i / R for i in range(n0, n1 + 1)]
    Vh, Uh, lh = modelo("cabeza"); Vb, Ub, lb = modelo("cuerpo"); Vp, Up, lp = modelo("pata")
    e = np.diag([E, E, E, 1]); H, B, P = [], [], []
    for t in ts:
        base, inc, y, ancho, corre, f, mareo = pose(t)
        B.append(pasa(Vb, base @ M((0, 35.5 * D, 0)) @ e))
        brama = rampa(t, PISA + 0.08, PISA + 0.22) * (1 - rampa(t, TAJO - 0.02, TAJO + 0.03))
        toque = rampa(t, TAJO - 0.005, TAJO + 0.045) * (1 - rampa(t, TAJO + 0.10, TAJO + 0.36))
        rx = -inc * 0.75 + 0.06 * math.sin(2 * f) * corre - 0.20 * brama + 0.42 * toque + 0.20 * math.cos(2 * math.pi * 1.0 * (t - TAJO)) * mareo * (1 - toque)
        ry = 0.05 * math.sin(2 * math.pi * 9 * t) * brama + 0.34 * math.sin(2 * math.pi * 1.0 * (t - TAJO)) * mareo
        H.append(pasa(Vh, base @ M((0, 55 * D, 0)) @ M(rx=rx, ry=ry, rz=0.16 * toque) @ M((0, 14.5 * D, 0)) @ e))
        patas = []
        for i in range(4):
            lado, frente = (6.4 if i % 2 == 0 else -6.4), (8 if i < 2 else -8)
            aire = min(1, y / 0.42) * (1 - corre if t < PISA else 0)
            mueve = 0.85 * math.sin(f + (0 if i in (0, 3) else math.pi)) * corre + aire * (-0.75 if i < 2 else 0.35)
            patas.append(pasa(Vp, M((0, y, z_de(t))) @ M(s=(ancho, 1, ancho)) @ M((lado * D, 18 * D, frente * D)) @ M(rx=mueve) @ M((0, -12 * D, 0)) @ e))
        P.append(np.concatenate(patas))
    for n in ("cabeza", "cuerpo", "pata"):
        Image.open(A / f"{n}.png").save(Path(carpeta) / f"rey_{n}.png")
    guarda("rey_cabeza", "rey_cabeza", H, Uh, lh, carpeta, ts[0]); guarda("rey_cuerpo", "rey_cuerpo", B, Ub, lb, carpeta, ts[0])
    guarda("rey_patas", "rey_pata", P, np.concatenate([Up] * 4), lp, carpeta, ts[0])


def fortaleza(carpeta, abiertas=(0, 1, 2, 3)):
    o = json.load(open(A / "fortaleza.json")); r = json.load(open(A / "juegos.json"))["fortaleza"]; c = r["esquina"]
    quita = {(p[0] - c[0], p[1], p[2] - c[2]) for k in abiertas for p in r["rejas"][k]}
    pal = [p["id"] + ("[" + ",".join(f"{a}={b}" for a, b in p["properties"].items()) + "]" if p.get("properties") else "") for p in o["palette"]]
    orden = {"minecraft:lava": 2}  # los líquidos y lo que se apoya, al final
    l = sorted(([x, y, z, pal[i]] for x, y, z, i in o["blocks"] if o["palette"][i]["id"] not in ("minecraft:barrier", "minecraft:air") and (x, y, z) not in quita), key=lambda b: (orden.get(b[3].split("[")[0], 0), b[1]))
    (Path(carpeta) / "fortaleza.json").write_text(json.dumps({"tam": o["size"], "limpiar": l, "bloques": []}, separators=(",", ":")))
    print("fortaleza", len(l), "bloques", (Path(carpeta) / "fortaleza.json").stat().st_size)


if __name__ == "__main__":
    rey(sys.argv[1])
    if len(sys.argv) > 2:
        fortaleza(sys.argv[2])
