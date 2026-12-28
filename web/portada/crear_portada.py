#!/usr/bin/env python3
"""Dibuja las imágenes de la web a partir de la ciudad real, al anochecer y sin abrir Minecraft.

    pip install numpy numba pillow
    CALVOS_ASSETS=carpeta python3 web/portada/crear_portada.py [--prueba] [nombre ...]

CALVOS_ASSETS es la carpeta donde se ha descomprimido el cliente de Minecraft (contiene assets/minecraft).
Usa el visor de herramientas/ciudad y la ciudad de mod/src/main/resources/calvoscraft/ciudad.bin.
"""
import argparse
import math
import struct
import sys
import zlib
from pathlib import Path

import numpy as np
from numba import njit, prange
from PIL import Image

RAIZ = Path(__file__).resolve().parents[2]
SALIDA = RAIZ / "web/publico/img"
sys.path.insert(0, str(RAIZ / "herramientas/ciudad"))
from visor import _rayo, partir, preparar  # noqa: E402

# nombre: (posición, giro, inclinación, apertura vertical, tamaño, luna (giro, altura) o None)
VISTAS = {
    "portada": ((168, 93, 1), 88, -18, 58, (2400, 1350), (87, 43)),
    "portada-movil": ((168, 93, 1), 86, -20, 74, (1080, 1920), None),
    "parcelas": ((190, 120, -150), 50, 14, 46, (2000, 1000), None),
    "puerta": ((0, 82, 196), 0, -3, 58, (1500, 1000), (8, 18)),
    "compartir": ((0, 86, -14), 0, -4, 62, (1200, 630), None),
}
SOL = np.array([-0.85, 0.28, -0.2]) / np.linalg.norm([-0.85, 0.28, -0.2])
LAMPARAS = {"sea_lantern": 15, "lantern": 15, "glowstone": 15, "shroomlight": 15, "froglight": 15, "campfire": 15, "end_rod": 14, "torch": 14, "light": 13, "candle": 6}
DEJAN_PASAR = ("glass", "leaves", "slab", "stairs", "fence", "bars", "grass", "flower", "lantern", "rod", "carpet", "wall", "chain", "door", "vine", "pane")


def leer_ciudad():
    d = (RAIZ / "mod/src/main/resources/calvoscraft/ciudad.bin").read_bytes()
    _, radio, y0, alto, n = struct.unpack(">IIiII", d[:20])
    p, paleta = 20, []
    for _ in range(n):
        (largo,) = struct.unpack(">H", d[p : p + 2])
        paleta.append(d[p + 2 : p + 2 + largo].decode().split(":", 1)[1])
        p += 2 + largo
    lado = 2 * radio // 16
    indice = [struct.unpack(">II", d[p + 8 * i : p + 8 * i + 8]) for i in range(lado * lado)]
    p += 8 * lado * lado
    W = np.zeros((2 * radio, alto, 2 * radio), np.int32)
    for i, (o, largo) in enumerate(indice):
        cx, cz = divmod(i, lado)
        trozo = np.frombuffer(zlib.decompress(d[p + o : p + o + largo]), "<u2").reshape(alto, 16, 16)
        W[cx * 16 : cx * 16 + 16, :, cz * 16 : cz * 16 + 16] = trozo.transpose(2, 0, 1)
    return W, paleta, (-radio, y0, -radio)


def _crecer(L, resta):
    M = L.copy()
    for eje in range(3):
        a, b = [slice(None)] * 3, [slice(None)] * 3
        a[eje], b[eje] = slice(1, None), slice(None, -1)
        a, b = tuple(a), tuple(b)
        np.maximum(M[a], L[b] - resta, out=M[a])
        np.maximum(M[b], L[a] - resta, out=M[b])
    return M


def iluminar(W, paleta):
    """Luz de lámparas como en el juego (baja 1 por bloque) y clase de cada bloque: 1 lámpara, -1 cristal."""
    nivel, clase = np.zeros(len(paleta), np.int8), np.zeros(len(paleta), np.int8)
    solido = np.zeros(len(paleta), bool)
    for i, e in enumerate(paleta):
        nombre, props = partir(e)
        if props.get("lit") != "false":
            nivel[i] = max((v for k, v in LAMPARAS.items() if nombre == k or nombre.endswith("_" + k)), default=0)
        clase[i] = 1 if nivel[i] and nombre != "light" else -1 if "glass" in nombre else 0
        solido[i] = nombre in ("grass_block", "sea_lantern") or not (nombre in ("air", "light", "water", "barrier") or any(q in nombre for q in DEJAN_PASAR))
    L, S = nivel[W], solido[W]
    foco = L > 0
    for _ in range(14):
        L = _crecer(L, 1)
        L[S & ~foco] = 0
    return np.where(S & ~foco, _crecer(L, 0), L).astype(np.float32), clase


@njit(fastmath=True)
def _cielo(dx, dy, dz, S, luna):
    h = max(0.0, min(1.0, (dy + 0.03) / 0.42)) ** 0.62
    lado = max(0.0, (dx * S[0] + dz * S[2]) / math.hypot(S[0], S[2])) ** 3
    c = (1 - h) ** 2 * (0.12 + 0.95 * lado)
    r, g, b = 58 - 50 * h + 130 * c, 104 - 82 * h + 62 * c, 168 - 106 * h + 6 * c
    alto, giro = math.degrees(math.asin(dy)), math.degrees(math.atan2(-dx, dz))
    if luna[1] > 0:
        u, v = (giro - luna[0]) * math.cos(math.radians(luna[1])) / 0.55, (alto - luna[1]) / 0.55
        if abs(u) < 4 and abs(v) < 4:
            q = 0.93 if ((int(u + 4) * 5 + int(v + 4) * 11) ^ int(v + 4)) % 7 < 2 else 1.0
            return 226 * q, 236 * q, 250 * q
        halo = math.exp(-(u * u + v * v) / 110)
        r, g, b = r + 26 * halo, g + 38 * halo, b + 52 * halo
    if alto > 6:
        j = int(math.floor(alto / 0.17))
        i = int(math.floor(giro * math.cos(math.radians(j * 0.17)) / 0.17))
        n = ((i * 73856093) ^ (j * 19349663)) & 0xFFFFF
        if n % 2903 == 0:
            q = (0.25 + 0.6 * ((n >> 6) % 100) / 100) * min(1.0, (alto - 6) / 14)
            r, g, b = r + (225 - r) * q, g + (238 - g) * q, b + (255 - b) * q
    return r, g, b


@njit(parallel=True, fastmath=True)
def _dibujar(W, img, o, F, R, U, tan, B, T, C, K, ini, tipo, tex, sol, luz, clase, luna):
    alto, ancho = img.shape[:2]
    caras = np.array([0.55, 1.0, 0.82, 0.82, 0.65, 0.65])
    nx, ny, nz = W.shape
    for j in prange(alto):
        for i in range(ancho):
            a, b = (2 * (i + 0.5) / ancho - 1) * tan * ancho / alto, (1 - 2 * (j + 0.5) / alto) * tan
            dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
            n = math.sqrt(dx * dx + dy * dy + dz * dz)
            dx, dy, dz = dx / n, dy / n, dz / n
            t, r, g, bl, cara, agua = _rayo(W, o[0], o[1], o[2], dx, dy, dz, 520.0, B, T, C, K, ini, tipo, tex, False)
            sr, sg, sb = _cielo(dx, dy, dz, sol, luna)
            if t < 0:
                r, g, bl = sr, sg, sb
            else:
                l = caras[cara]
                x, y, z = o[0] + t * dx - dx * 2e-3, o[1] + t * dy - dy * 2e-3, o[2] + t * dz - dz * 2e-3
                sombra = _rayo(W, x, y + 1e-3, z, sol[0], sol[1], sol[2], 90.0, B, T, C, K, ini, tipo, tex, True)[0] >= 0
                ambiente, directa, L = 0.46 * l, 0.0 if sombra else 0.42 * l, 0.0
                i0, j0, k0 = int(math.floor(x - 0.5)), int(math.floor(y - 0.5)), int(math.floor(z - 0.5))
                fx, fy, fz = x - 0.5 - i0, y - 0.5 - j0, z - 0.5 - k0
                for q in range(8):
                    qx, qy, qz = q & 1, q >> 1 & 1, q >> 2
                    if 0 <= i0 + qx < nx and 0 <= j0 + qy < ny and 0 <= k0 + qz < nz:
                        L += (fx if qx else 1 - fx) * (fy if qy else 1 - fy) * (fz if qz else 1 - fz) * luz[i0 + qx, j0 + qy, k0 + qz]
                L = (L / 15.0) ** 1.7 * 1.15 * (0.55 + 0.45 * l)
                bx, by, bz = int(o[0] + t * dx + dx * 2e-3), int(o[1] + t * dy + dy * 2e-3), int(o[2] + t * dz + dz * 2e-3)
                dentro = 0 <= bx < nx and 0 <= by < ny and 0 <= bz < nz
                que = clase[W[bx, by, bz]] if dentro else 0
                encendida = False
                if que == 1:
                    ambiente, L = 0.2, 1.25
                elif que == -1:
                    # Ventanas: unas con luz y otras no, por habitaciones de 3x4 bloques.
                    h = ((bx // 3 * 73856093) ^ (by // 4 * 19349663) ^ (bz // 3 * 83492791)) & 1023
                    if h < 400:
                        encendida = True
                        e = (0.55 + 0.40 * h / 400) * (0.72 + 0.3 * (r + g + bl) / 765)
                        r, g, bl = 255 * e, 196 * e, 112 * e
                    else:
                        ambiente, directa, L = ambiente * 0.75, directa * 0.5, L * 0.35
                if not encendida:
                    r = min(255.0, r * (ambiente * 0.50 + directa * 1.05 + L))
                    g = min(255.0, g * (ambiente * 0.72 + directa * 0.80 + L * 0.80))
                    bl = min(255.0, bl * (ambiente * 1.25 + directa * 0.80 + L * 0.50))
                f = min(1.0, max(0.0, (t - 110) / 420)) ** 1.2
                r, g, bl = r * (1 - f) + sr * f, g * (1 - f) + sg * f, bl * (1 - f) + sb * f
            if agua > 0:
                q = min(agua, 0.8)
                r, g, bl = r * (1 - q) + 26 * q, g * (1 - q) + 66 * q, bl * (1 - q) + 128 * q
            img[j, i, 0], img[j, i, 1], img[j, i, 2] = r, g, bl


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("nombres", nargs="*", help="solo estas imágenes: " + ", ".join(VISTAS))
    p.add_argument("--prueba", action="store_true", help="pequeñas y rápidas, para buscar encuadre")
    p.add_argument("--salida", type=Path, default=SALIDA)
    a = p.parse_args()
    W, paleta, origen = leer_ciudad()
    datos, (luz, clase) = preparar(paleta), iluminar(W, paleta)
    a.salida.mkdir(parents=True, exist_ok=True)
    for nombre in a.nombres or VISTAS:
        pos, giro, inclinacion, apertura, (ancho, alto), luna = VISTAS[nombre]
        if a.prueba:
            ancho, alto = ancho // 3, alto // 3
        y, i = math.radians(giro), math.radians(inclinacion)
        F = np.array([-math.sin(y) * math.cos(i), -math.sin(i), math.cos(y) * math.cos(i)])
        R = np.array([-math.cos(y), 0.0, -math.sin(y)])
        muestras = 1 if a.prueba else 3
        img = np.zeros((alto * muestras, ancho * muestras, 3), np.float32)
        _dibujar(W, img, np.array(pos, float) - origen, F, R, np.cross(R, F), math.tan(math.radians(apertura) / 2), *datos, SOL, luz, clase, np.array(luna or (0, 0), float))
        final = img.reshape(alto, muestras, ancho, muestras, 3).mean((1, 3))
        archivo = a.salida / f"{nombre}.webp"
        Image.fromarray(final.clip(0, 255).astype(np.uint8)).save(archivo, quality=80, method=6)
        print(archivo, archivo.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
