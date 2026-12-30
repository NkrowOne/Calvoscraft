"""Dónde cae cada punto del mundo en la pantalla: proy.punto(camara, P) → (x, y) en partes del cuadro, desde arriba a la izquierda."""
import json
import math
import sys


def ejes(yaw, pitch, roll=0):
    a, b = math.radians(yaw), math.radians(pitch)
    f = (-math.sin(a) * math.cos(b), -math.sin(b), math.cos(a) * math.cos(b))
    r = (-math.cos(a), 0, -math.sin(a))
    u = (r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
    c, s = math.cos(math.radians(roll)), math.sin(math.radians(roll))
    return f, tuple(x * c + y * s for x, y in zip(r, u)), tuple(y * c - x * s for x, y in zip(r, u))


def giro(c):
    if "mira" in c:
        d = [a - b for a, b in zip(c["mira"], c["p"])]
        yaw, pitch = math.degrees(math.atan2(-d[0], d[2])), -math.degrees(math.atan2(d[1], math.hypot(d[0], d[2])))
        r = c.get("r") or [0, 0, 0]
        return yaw + r[0], pitch + r[1], (r[2] if len(r) > 2 else 0)
    r = c["r"]
    return r[0], r[1], (r[2] if len(r) > 2 else 0)


def punto(c, P, aspecto=9 / 16, fov=None):
    f, r, u = ejes(*giro(c))
    d = [a - b for a, b in zip(P, c["p"])]
    z = sum(a * b for a, b in zip(d, f))
    if z <= 0.05:
        return None
    t = math.tan(math.radians((fov or c["fov"]) / 2))
    return round(0.5 + sum(a * b for a, b in zip(d, r)) / z / t / aspecto / 2, 3), round(0.5 - sum(a * b for a, b in zip(d, u)) / z / t / 2, 3)


if __name__ == "__main__":
    d = json.load(open(sys.argv[1]))
    pts = [tuple(float(v) for v in a.split(",")) for a in sys.argv[2:]]
    for c in d["camara"]:
        print(c["t"], round(c["fov"], 1), [punto(c, p) for p in pts])
