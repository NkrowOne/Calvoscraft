#!/usr/bin/env python3
"""Dibuja las imágenes de la web a partir de la ciudad real, de día o al anochecer y sin abrir Minecraft.

    pip install numpy numba pillow
    CALVOS_ASSETS=carpeta python3 web/portada/crear_portada.py [--prueba] [nombre ...]

CALVOS_ASSETS es la carpeta donde se ha descomprimido el cliente de Minecraft (contiene assets/minecraft).
Usa el visor de herramientas/ciudad y la ciudad de mod/src/main/resources/calvoscraft/ciudad.bin.
"""
import argparse
import math
import os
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

def maqueta(centro, alto, giro, inclinacion=30, lejos=3000, **resto):
    """Vista desde muy lejos y con mucho aumento: sin perspectiva. alto = bloques que caben de arriba abajo."""
    a, b = math.radians(giro), math.radians(inclinacion)
    mira = -math.sin(a) * math.cos(b), -math.sin(b), math.cos(a) * math.cos(b)
    pos = tuple(c - lejos * m for c, m in zip(centro, mira))
    return dict(pos=pos, giro=giro, inclinacion=inclinacion, apertura=math.degrees(2 * math.atan(alto / 2 / lejos)), dia=True, **resto)


# giro e inclinacion como en el juego; apertura vertical en grados; luna = (giro, altura).
# dia: luz de mediodía y cielo transparente. caja = (x0, z0, x1, z1): solo ese trozo de ciudad, desde la altura suelo.
# ajustar: recorta lo que sobra alrededor. Las tres parcelas van a la misma escala: 12,5 puntos por bloque.
# cristal: cuánto blanquea el cristal; de lejos conviene más, para que no parezca humo.
# quitar: cajas (x0, y0, z0, x1, y1, z1) que no se dibujan. sol: por dónde da (signos de x, y, z).
GLOBO = (-60, 116, -45, -30, 160, -14)
PLAZA = dict(dia=True, giro=180, quitar=[GLOBO])
VISTAS = {
    "ciudad": dict(pos=(0, 96, 62), inclinacion=-7, apertura=58, tam=(2400, 1300), **PLAZA),
    "ciudad-movil": dict(pos=(0, 96, 66), inclinacion=-4, apertura=84, tam=(1000, 1200), **PLAZA),
    "globo": maqueta((-46, 134, -30), 38, 180, 0, tam=(420, 560), caja=(-60, -45, -30, -14), suelo=116),
    "plano": maqueta((0, 71, 0), 314, 45, 33, tam=(2400, 1360), caja=(-183, -183, 184, 184), suelo=62, sol=(1, 1, -1)),
    "calvomatica": maqueta((-18, 82, -5), 31, 115, 22, tam=(1100, 1100), caja=(-29, -15, -7, 7), suelo=71, cristal=0.34),
    "parcela-1": maqueta((-129, 76, -31), 24, 135, 32, tam=(420, 300), caja=(-138, -40, -120, -22), suelo=71, ajustar=True),
    "parcela-2": maqueta((-160, 76, -40), 44, 135, 32, tam=(840, 550), caja=(-178, -58, -142, -22), suelo=70, ajustar=True),
    "parcela-3": maqueta((-180, 76, -100), 90, 135, 32, tam=(1700, 1125), caja=(-218, -138, -142, -62), suelo=70, ajustar=True),
    "puerta": dict(pos=(0, 82, 196), giro=0, inclinacion=-3, apertura=58, tam=(1500, 1000), luna=(8, 18)),
    "compartir": dict(pos=(0, 92, 40), inclinacion=-9, apertura=60, tam=(1200, 630), dia=True, giro=180, cielo=True),
}
SOL = np.array([-0.85, 0.28, -0.2]) / np.linalg.norm([-0.85, 0.28, -0.2])
SOL_DIA = np.array([0.55, 0.72, 0.38]) / np.linalg.norm([0.55, 0.72, 0.38])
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
    """Luz de lámparas como en el juego (baja 1 por bloque), clase de cada bloque (1 lámpara, -1 cristal, -2 cristal blanco) y lo despejado que está cada hueco."""
    nivel, clase = np.zeros(len(paleta), np.int8), np.zeros(len(paleta), np.int8)
    solido = np.zeros(len(paleta), bool)
    for i, e in enumerate(paleta):
        nombre, props = partir(e)
        if props.get("lit") != "false":
            nivel[i] = max((v for k, v in LAMPARAS.items() if nombre == k or nombre.endswith("_" + k)), default=0)
        clase[i] = 1 if nivel[i] and nombre != "light" else -2 if nombre == "white_stained_glass" else -1 if "glass" in nombre else 0
        solido[i] = nombre in ("grass_block", "sea_lantern") or not (nombre in ("air", "light", "water", "barrier") or any(q in nombre for q in DEJAN_PASAR))
    L, S = nivel[W], solido[W]
    foco = L > 0
    for _ in range(14):
        L = _crecer(L, 1)
        L[S & ~foco] = 0
    hueco = S.astype(np.float32)
    for eje in range(3):
        hueco = (hueco + np.roll(hueco, 1, eje) + np.roll(hueco, -1, eje)) / 3
    return np.where(S & ~foco, _crecer(L, 0), L).astype(np.float32), clase, 1 - hueco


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


@njit(fastmath=True)
def _suavizar(V, x, y, z):
    """Valor de V en un punto, mezclando los ocho bloques de alrededor."""
    nx, ny, nz = V.shape
    i0, j0, k0 = int(math.floor(x - 0.5)), int(math.floor(y - 0.5)), int(math.floor(z - 0.5))
    fx, fy, fz, suma = x - 0.5 - i0, y - 0.5 - j0, z - 0.5 - k0, 0.0
    for q in range(8):
        qx, qy, qz = q & 1, q >> 1 & 1, q >> 2
        if 0 <= i0 + qx < nx and 0 <= j0 + qy < ny and 0 <= k0 + qz < nz:
            suma += (fx if qx else 1 - fx) * (fy if qy else 1 - fy) * (fz if qz else 1 - fz) * V[i0 + qx, j0 + qy, k0 + qz]
    return suma


@njit(parallel=True, fastmath=True)
def _dibujar_dia(W, img, o, F, R, U, tan, B, T, C, K, ini, tipo, tex, sol, clase, claro, cristal):
    alto, ancho = img.shape[:2]
    caras = np.array([0.6, 1.0, 0.84, 0.84, 0.72, 0.72])
    for j in prange(alto):
        for i in range(ancho):
            a, b = (2 * (i + 0.5) / ancho - 1) * tan * ancho / alto, (1 - 2 * (j + 0.5) / alto) * tan
            dx, dy, dz = F[0] + a * R[0] + b * U[0], F[1] + a * R[1] + b * U[1], F[2] + a * R[2] + b * U[2]
            n = math.sqrt(dx * dx + dy * dy + dz * dz)
            dx, dy, dz = dx / n, dy / n, dz / n
            t, velo = 0.0, 0.0
            while True:
                h, r, g, bl, cara, agua = _rayo(W, o[0] + t * dx, o[1] + t * dy, o[2] + t * dz, dx, dy, dz, 6000.0, B, T, C, K, ini, tipo, tex, False)
                t = t + h if h >= 0 else -1.0
                if t < 0:
                    break
                bx, by, bz = int(o[0] + t * dx + dx * 2e-3), int(o[1] + t * dy + dy * 2e-3), int(o[2] + t * dz + dz * 2e-3)
                que = clase[W[min(max(bx, 0), W.shape[0] - 1), min(max(by, 0), W.shape[1] - 1), min(max(bz, 0), W.shape[2] - 1)]]
                if que != -2 or velo > 0.6:
                    break
                # Cristal blanco: se ve lo de dentro a través de un velo.
                velo += (1 - velo) * cristal * (1.0 if cara == 1 else 0.6)
                t += 0.9
            if t < 0:
                if velo > 0:
                    img[j, i, 0], img[j, i, 1], img[j, i, 2], img[j, i, 3] = 246.0 * velo, 250.0 * velo, 255.0 * velo, 255.0 * velo
                continue
            x, y, z = o[0] + t * dx - dx * 2e-3, o[1] + t * dy - dy * 2e-3, o[2] + t * dz - dz * 2e-3
            sombra = _rayo(W, x, y + 1e-3, z, sol[0], sol[1], sol[2], 120.0, B, T, C, K, ini, tipo, tex, True)[0] >= 0
            q = min(1.0, max(0.0, (_suavizar(claro, x, y, z) - 0.2) / 0.5)) * 0.45 + 0.55
            if que == 1:
                sombra, q = False, 1.0
            cielo, luz = 0.66 * caras[cara] * q, 0.0 if sombra else 0.58 * caras[cara]
            r, g, bl = r * (cielo * 0.94 + luz * 1.08), g * (cielo * 0.99 + luz), bl * (cielo * 1.12 + luz * 0.86)
            if agua > 0:
                q = min(agua, 0.72)
                r, g, bl = r * (1 - q) + 52 * q, g * (1 - q) + 126 * q, bl * (1 - q) + 214 * q
            r, g, bl = r * (1 - velo) + 246 * velo, g * (1 - velo) + 250 * velo, bl * (1 - velo) + 255 * velo
            img[j, i, 0], img[j, i, 1], img[j, i, 2], img[j, i, 3] = min(255.0, r), min(255.0, g), min(255.0, bl), 255.0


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
                ambiente, directa = 0.46 * l, 0.0 if sombra else 0.42 * l
                L = _suavizar(luz, x, y, z)
                L = (L / 15.0) ** 1.7 * 1.15 * (0.55 + 0.45 * l)
                bx, by, bz = int(o[0] + t * dx + dx * 2e-3), int(o[1] + t * dy + dy * 2e-3), int(o[2] + t * dz + dz * 2e-3)
                dentro = 0 <= bx < nx and 0 <= by < ny and 0 <= bz < nz
                que = clase[W[bx, by, bz]] if dentro else 0
                encendida = False
                if que == 1:
                    ambiente, L = 0.2, 1.25
                elif que < 0:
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
            img[j, i, 0], img[j, i, 1], img[j, i, 2], img[j, i, 3] = r, g, bl, 255.0


def nubes(archivo, ancho=2600, alto=800, apertura=50, inclinacion=-22):
    """Las nubes del juego vistas desde el suelo: cuadros de 12 x 12 y 4 de grueso, según su propio dibujo."""
    mapa = np.array(Image.open(Path(os.environ["CALVOS_ASSETS"]) / "assets/minecraft/textures/environment/clouds.png").convert("RGBA"))[..., 3] > 0
    img = np.zeros((alto * 2, ancho * 2, 4), np.float32)
    b, a = np.meshgrid(1 - 2 * (np.arange(alto * 2) + 0.5) / (alto * 2), (2 * (np.arange(ancho * 2) + 0.5) / (ancho * 2) - 1) * ancho / alto, indexing="ij")
    tan, i = math.tan(math.radians(apertura) / 2), math.radians(inclinacion)
    dy, dz = -math.sin(i) + b * tan * math.cos(i), math.cos(i) + b * tan * math.sin(i)
    libre = dy > 0.03
    for capa in np.arange(0, 4.01, 0.25):  # de abajo arriba: la base en sombra y los lados más claros
        t = np.where(libre, (100 + capa) / np.maximum(dy, 1e-3), 0)
        u, v = ((t * a * tan) // 12).astype(int) % 256, ((t * dz) // 12 + 40).astype(int) % 256
        toca = libre & mapa[v, u]
        img[toca] = np.stack([np.full_like(t, 232 if capa == 0 else 255)] * 2 + [np.full_like(t, 250 if capa == 0 else 255), 235 * np.clip((1500 - t) / 900, 0, 1)], -1)[toca]
        libre &= ~toca
    img = img.reshape(alto, 2, ancho, 2, 4).mean((1, 3))
    img[..., :3] = np.where(img[..., 3:] > 0, img[..., :3] * 1.0, 255)
    Image.fromarray(img.clip(0, 255).astype(np.uint8)).save(archivo, quality=70, method=6)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("nombres", nargs="*", help="solo estas imágenes: nubes, " + ", ".join(VISTAS))
    p.add_argument("--prueba", action="store_true", help="pequeñas y rápidas, para buscar encuadre")
    p.add_argument("--salida", type=Path, default=SALIDA)
    a = p.parse_args()
    a.salida.mkdir(parents=True, exist_ok=True)
    if not a.nombres or "nubes" in a.nombres:
        nubes(a.salida / "nubes.webp")
        a.nombres = [n for n in a.nombres if n != "nubes"] or (a.nombres and sys.exit())
    W, paleta, origen = leer_ciudad()
    # El visor no dibuja cadenas: se cambian por barrotes, que son igual de finos.
    paleta = ["iron_bars" if e.startswith("iron_chain") else e for e in paleta]
    datos, (luz, clase, claro) = preparar(paleta), iluminar(W, paleta)
    for nombre in a.nombres or VISTAS:
        v = VISTAS[nombre]
        ancho, alto = (n // 3 for n in v["tam"]) if a.prueba else v["tam"]
        y, i = math.radians(v["giro"]), math.radians(v["inclinacion"])
        F = np.array([-math.sin(y) * math.cos(i), -math.sin(i), math.cos(y) * math.cos(i)])
        R = np.array([-math.cos(y), 0.0, -math.sin(y)])
        muestras = 1 if a.prueba else 3
        img = np.zeros((alto * muestras, ancho * muestras, 4), np.float32)
        camara = np.array(v["pos"], float) - origen, F, R, np.cross(R, F), math.tan(math.radians(v["apertura"]) / 2)
        if v.get("dia"):
            trozo = W
            if "caja" in v:
                x0, z0, x1, z1 = np.array(v["caja"]) - np.array([origen[0], origen[2]] * 2)
                trozo = np.full_like(W, paleta.index("air"))
                trozo[x0:x1, :, z0:z1] = W[x0:x1, :, z0:z1]
                trozo[:, : v["suelo"] - origen[1]] = paleta.index("air")
            for q in v.get("quitar", ()):
                x0, y0, z0, x1, y1, z1 = np.array(q) - np.array(origen * 2)
                trozo = trozo.copy()
                trozo[x0:x1, y0:y1, z0:z1] = paleta.index("air")
            _dibujar_dia(trozo, img, *camara, *datos, SOL_DIA * np.array(v.get("sol", (1, 1, 1))), clase, claro, v.get("cristal", 0.75))
        else:
            _dibujar(W, img, *camara, *datos, SOL, luz, clase, np.array(v.get("luna", (0, 0)), float))
        final = img.reshape(alto, muestras, ancho, muestras, 4).mean((1, 3))
        final[..., :3] *= 255 / np.maximum(final[..., 3:], 1)
        final = Image.fromarray(final.clip(0, 255).astype(np.uint8))
        if v.get("ajustar"):
            final = final.crop(final.getbbox())
        archivo = a.salida / f"{nombre}.webp"
        if v.get("cielo"):
            final = Image.alpha_composite(Image.new("RGBA", final.size, "#8fc2ff"), final)
        (final if v.get("dia") and not v.get("cielo") else final.convert("RGB")).save(archivo, quality=v.get("calidad", 80), method=6)
        print(archivo, archivo.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
