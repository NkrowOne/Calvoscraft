#!/usr/bin/env python3
"""El Creeper calvo y su barbería, listos para el plano «jefe». python3 hazlo.py CARPETA_MALLAS CARPETA_CASAS"""
import gzip, json, math, struct, sys
from pathlib import Path
import numpy as np
from PIL import Image

A = Path("/work/jefe")
T = 0.5357915
E = 0.95
D = E / 16
R = 30  # muestras por segundo
DURA = 2 * T + 0.3


def rampa(t, a, b):
    u = min(1, max(0, (t - a) / (b - a)))
    return u * u * (3 - 2 * u)


def M(t=(0, 0, 0), rx=0, ry=0, rz=0, s=(1, 1, 1)):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    m = np.eye(4); m[:3, :3] = Z @ Y @ X @ np.diag(s); m[:3, 3] = t
    return m


def modelo(n):
    """Caras del modelo como cuadros: vértices en bloques, con el centro del modelo en el origen, y uv en puntos de la textura."""
    e = json.load(open(A / f"{n}.json"))["elements"]
    lado = Image.open(A / f"{n}.png").size[0]
    V, U = [], []
    for x in e:
        (x0, y0, z0), (x1, y1, z1) = x["from"], x["to"]
        for c, f in x["faces"].items():
            # Orden de Minecraft: arriba izquierda, abajo izquierda, abajo derecha, arriba derecha, mirando la cara de frente.
            q = {"north": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], "south": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
                 "west": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)], "east": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
                 "up": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], "down": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)]}[c]
            u0, v0, u1, v1 = (w * lado / 16 for w in f["uv"])
            V.append(q); U.append([(u0, v0), (u0, v1), (u1, v1), (u1, v0)])
            assert "rotation" not in f
    return (np.array(V, float) / 16 - 0.5) * (-1, 1, -1), np.array(U, float), lado  # la cara del modelo mira al norte: media vuelta


def guarda(nombre, textura, V, U, lado, carpeta, t0):
    v = np.asarray(V, np.float32).reshape(len(V), -1)
    unidad = float(np.abs(v).max() / 32000)
    cab = json.dumps({"t0": t0, "ritmo": R, "unidad": unidad, "cara": -1, "lado": lado, "uv": [round(float(q), 3) for q in U.reshape(-1)], "caras": [0] * len(v), "textura": textura}, separators=(",", ":")).encode()
    with open(Path(carpeta) / f"{nombre}.malla", "wb") as f, gzip.GzipFile(fileobj=f, mode="wb", mtime=0) as g:
        g.write(struct.pack(">i", len(cab)) + cab + np.round(v / unidad).astype("<i2").tobytes())
    print(nombre, v.shape, round((Path(carpeta) / f"{nombre}.malla").stat().st_size / 1e6, 2), "MB")


def pasa(V, m):
    return V @ m[:3, :3].T + m[:3, 3]


def pose(t):
    """Avanza dando un paso, se hincha de rabia, salta y cae a plomo en el primer tiempo; luego brama hacia arriba. Mira al sur (+z)."""
    h = 0.15 + 0.55 * rampa(t, -0.1, 0.45) - 0.35 * rampa(t, T, T + 0.12) + 0.5 * rampa(t, T + 0.15, 2 * T)
    tiembla = 0.022 * math.sin(2 * math.pi * 9 * t) * h
    cae = T
    u = (t - 0.12) / (cae - 0.12)
    y = 4 * 1.5 * u * (1 - u) if 0 < u < 1 else 0
    aplasta = 0.16 * rampa(t, cae - 0.02, cae + 0.04) * (1 - rampa(t, cae + 0.07, cae + 0.3))
    ancho, alto = 1 + 0.26 * h + tiembla + aplasta * 0.8, 1 + 0.10 * h - aplasta
    inclina = 0.10 + 0.20 * rampa(t, 0.0, 0.3) * (1 - rampa(t, cae, cae + 0.3)) - 0.10 * rampa(t, cae + 0.1, cae + 0.4)
    ladea = 0.05 * math.sin(2 * math.pi * 1.1 * t)
    z = -0.9 + 1.5 * rampa(t, 0.0, cae)
    base = M((0, y, z)) @ M(rx=inclina, rz=ladea, s=(1, 1, 1)) @ M(s=(ancho, alto, ancho))
    return base, inclina, y, z, ancho


def creeper(carpeta):
    n0, n1 = math.floor(-0.4 * R), math.ceil((DURA + 0.1) * R)
    ts = [i / R for i in range(n0, n1 + 1)]
    Vh, Uh, lh = modelo("cabeza"); Vb, Ub, lb = modelo("cuerpo"); Vp, Up, lp = modelo("pata")
    e = np.diag([E, E, E, 1])
    H, B, P = [], [], []
    for t in ts:
        base, inc, y, z, ancho = pose(t)
        B.append(pasa(Vb, base @ M((0, 35.5 * D, 0)) @ e))
        brama = rampa(t, T + 0.08, T + 0.4)
        toque = rampa(t, 1.5 * T, 1.5 * T + 0.05) * (1 - rampa(t, 1.5 * T + 0.10, 1.5 * T + 0.34))
        cab = base @ M((0, 55 * D, 0)) @ M(rx=-inc * 0.8 + 0.10 - 0.16 * brama - 0.22 * toque, ry=0.20 * math.sin(2 * math.pi * 0.8 * t - 0.4) + 0.05 * math.sin(2 * math.pi * 7 * t) * brama, rz=0.08 * math.sin(2 * math.pi * 1.3 * t) + 0.10 * toque)
        H.append(pasa(Vh, cab @ M((0, 14.5 * D, 0)) @ e))
        patas = []
        for i in range(4):
            lado, frente = (6.4 if i % 2 == 0 else -6.4), (8 if i < 2 else -8)
            aire = min(1, y / 0.6)
            mueve = (0.55 * math.sin(2 * math.pi * 2.2 * t + (0 if i in (0, 3) else math.pi)) * (1 - rampa(t, 0.1, 0.2)) + aire * (-0.45 if i < 2 else 0.45))
            m = M((0, y, z)) @ M(s=(ancho, 1, ancho)) @ M((lado * D, 18 * D, frente * D)) @ M(rx=mueve) @ M((0, -12 * D, 0)) @ e
            patas.append(pasa(Vp, m))
        P.append(np.concatenate(patas))
    for n in ("cabeza", "cuerpo", "pata"):
        Image.open(A / f"{n}.png").save(Path(carpeta) / f"jefe_{n}.png")
    guarda("jefe_cabeza", "jefe_cabeza", H, Uh, lh, carpeta, ts[0]); guarda("jefe_cuerpo", "jefe_cuerpo", B, Ub, lb, carpeta, ts[0])
    guarda("jefe_patas", "jefe_pata", P, np.concatenate([Up] * 4), lp, carpeta, ts[0])


def peluquin(carpeta, color, fase):
    """Un peluquín que huye a saltitos hacia el sur (+z)."""
    V, U, l = modelo(f"peluquin_{color}")
    n0, n1 = math.floor(-0.4 * R), math.ceil((DURA + 0.1) * R)
    F = []
    for i in range(n0, n1 + 1):
        t = i / R
        c = math.pi * (2.6 * t + fase); b = abs(math.sin(c))
        F.append(pasa(V, M((0, 0.42 + 0.75 * b, 4.2 * t)) @ M(rx=0.35 * math.cos(c), rz=0.12 * math.sin(c)) @ M(s=(0.62, 0.62 * (0.86 + 0.24 * b), 0.62))))
    Image.open(A / f"peluquin_{color}.png").save(Path(carpeta) / f"peluquin_{color}.png")
    guarda(f"peluquin_{color}", f"peluquin_{color}", F, U, l, carpeta, n0 / R)


def barberia(carpeta):
    o = json.load(open(A / "barberia.json"))
    pal = [p["id"] + ("[" + ",".join(f"{a}={b}" for a, b in p["properties"].items()) + "]" if p.get("properties") else "") for p in o["palette"]]
    l = [[x, y, z, pal[i]] for x, y, z, i in o["blocks"] if pal[i] not in ("minecraft:barrier", "minecraft:air")]
    (Path(carpeta) / "barberia.json").write_text(json.dumps({"tam": o["size"], "limpiar": l, "bloques": []}, separators=(",", ":")))
    print("barbería", len(l), "bloques", (Path(carpeta) / "barberia.json").stat().st_size)


if __name__ == "__main__":
    creeper(sys.argv[1])
    for c, f in (("pelirrojo", 0.0), ("moreno", 0.35), ("rubio", 0.7)):
        peluquin(sys.argv[1], c, f)
    if len(sys.argv) > 2:
        barberia(sys.argv[2])
