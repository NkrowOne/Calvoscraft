#!/usr/bin/env python3
"""Retrato de Ivy para el menú: fotografía su modelo del juego (generar_ivy.py) en busto y con fondo transparente."""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "mod/src/main/resources/assets/calvoscraft"
PIEZAS = ("torso", "brazo_derecho", "brazo_izquierdo", "cabeza_contenta")
GIRO, CABECEO = math.radians(-20), math.radians(8)
CORTE = 18.6  # por debajo del pecho no se ve nada
ALTO = 15.4  # unidades del modelo que caben a lo alto


def giro(eje, a):
    c, s = math.cos(a), math.sin(a)
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[eje])


def cara(nombre, a, b, u, v):
    """Punto de una cara, con u y v de 0 a 1 desde arriba a la izquierda de su dibujo."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    l = lambda p, q, t: p + (q - p) * t
    f = np.full_like
    return np.stack({
        "north": (l(x1, x0, u), l(y1, y0, v), f(u, z0)), "south": (l(x0, x1, u), l(y1, y0, v), f(u, z1)), "east": (f(u, x1), l(y1, y0, v), l(z1, z0, u)),
        "west": (f(u, x0), l(y1, y0, v), l(z0, z1, u)), "up": (l(x0, x1, u), f(u, y1), l(z0, z1, v)), "down": (l(x0, x1, u), f(u, y0), l(z1, z0, v)),
    }[nombre], -1)


class Foto:
    """Lienzo cuadrado al que se añaden caras en unidades de modelo; al revelar, las de delante tapan a las de detrás."""

    def __init__(self, lado, alto, corte, vuelta=GIRO, cabeceo=CABECEO):
        self.lado, self.corte = lado, corte
        self.escala = lado * 2 / alto
        self.camara = giro("x", cabeceo) @ giro("y", vuelta)
        self.puntos, self.colores = [], []
        #: Un giro de lo que se añada a partir de ahora: matriz, punto sobre el que gira y lo que se desplaza después. Para mover un brazo con lo que lleve en la mano.
        self.postura = None
        #: Qué fotograma de la cara: 0, con los ojos abiertos; 1, cerrados.
        self.ojos = 0

    def cara(self, nombre, a, b, im, uv, matriz=np.eye(3), centro=np.zeros(3), sitio=np.zeros(3), tamano=1.0):
        """Una cara de la caja a-b con el trozo uv (de 0 a 1) de im; gira sobre centro y después se escala y se lleva a su sitio."""
        esquinas = cara(nombre, a, b, np.array([0.0, 1, 0]), np.array([0.0, 0, 1])) * tamano
        nu, nv = (max(2, int(np.linalg.norm(esquinas[k] - esquinas[0]) * self.escala * 1.3)) for k in (1, 2))
        v, u = np.meshgrid((np.arange(nv) + 0.5) / nv, (np.arange(nu) + 0.5) / nu, indexing="ij")
        p = ((cara(nombre, a, b, u, v) - centro) @ matriz.T + centro) * tamano + sitio
        if self.postura:
            gira, eje, mueve = self.postura
            p, matriz = (p - eje) @ gira.T + eje + mueve, gira @ matriz
        u0, v0, u1, v1 = uv
        tx = np.clip(((u0 + (u1 - u0) * u) * im.shape[1]).astype(int), 0, im.shape[1] - 1)
        ty = np.clip(((v0 + (v1 - v0) * v) * im.shape[0]).astype(int), 0, im.shape[0] - 1)
        color = im[ty, tx]
        normal = self.camara @ matriz @ np.array({"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}[nombre])
        luz = 1.0 if abs(normal[2]) > 0.75 else 1.04 if normal[1] > 0.6 else 0.86
        color = np.concatenate([np.minimum(255, color[..., :3] * luz), color[..., 3:]], -1)
        bien = (color[..., 3] > 128) & (p[..., 1] > self.corte)
        # En pequeño: un modelo con muchas caras son cientos de millones de puntos.
        self.puntos.append((p[bien] @ self.camara.T).astype(np.float32))
        self.colores.append(color[bien].round().astype(np.uint8))

    def modelo(self, ruta, sitio, tamano=1.0):
        """Un modelo de objeto del paquete de recursos."""
        modelo = json.loads((RES / f"models/item/{ruta}.json").read_text())
        texturas = modelo["textures"]
        while "parent" in modelo:
            modelo = json.loads((RES / f"models/{modelo['parent'].split(':')[1]}.json").read_text())
            texturas = modelo["textures"] | texturas
        laminas = {k: np.asarray(Image.open(RES / f"textures/{v.split(':')[1]}.png").convert("RGBA")).astype(float) for k, v in texturas.items()}
        for k, v in texturas.items():
            if (RES / f"textures/{v.split(':')[1]}.png.mcmeta").exists() and k != "cara":
                laminas[k] = laminas[k][:laminas[k].shape[1]]  # de las animadas, el primer fotograma
        for e in modelo["elements"]:
            matriz, centro = np.eye(3), np.zeros(3)
            if "rotation" in e:
                r = e["rotation"]
                centro = np.array(r["origin"])
                if "axis" in r:
                    r = {"x": 0, "y": 0, "z": 0} | {r["axis"]: r["angle"]}
                matriz = giro("z", math.radians(r["z"])) @ giro("y", math.radians(r["y"])) @ giro("x", math.radians(r["x"]))
            for nombre, c in e["faces"].items():
                im = laminas[c["texture"][1:]]
                if c["texture"] == "#cara":
                    cual = min(self.ojos, im.shape[0] // im.shape[1] - 1)  # no todas parpadean
                    im = im[im.shape[1] * cual:im.shape[1] * (cual + 1)]
                self.cara(nombre, e["from"], e["to"], im, [q / 16 for q in c["uv"]], matriz, centro, sitio, tamano)

    def revelar(self):
        puntos, colores = np.concatenate(self.puntos), np.concatenate(self.colores)
        orden = np.argsort(-puntos[:, 2], kind="stable")  # la cara mira a z negativa: lo de atrás, primero
        puntos, colores = puntos[orden], colores[orden]
        n = self.lado * 2
        x = (n / 2 - puntos[:, 0] * self.escala).astype(int)
        y = (n - (puntos[:, 1] - puntos[:, 1].min()) * self.escala).astype(int) - 1
        dentro = (x >= 0) & (x < n) & (y >= 0) & (y < n)
        lienzo = np.zeros((n, n, 4), np.uint8)
        lienzo[y[dentro], x[dentro]] = colores[dentro]
        return Image.fromarray(lienzo, "RGBA").resize((self.lado, self.lado), Image.Resampling.LANCZOS)


def retrato(lado):
    ejes = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ivy.json").read_text())
    foto = Foto(lado, ALTO, CORTE)
    for pieza in PIEZAS:
        foto.modelo(f"ivy/{pieza}", np.array(ejes[pieza.split("_")[0] if pieza.startswith("cabeza") else pieza]) - 8)
    return foto.revelar()


def main():
    retrato(420).save(RAIZ / "herramientas/retrato_ivy.png", optimize=True)


if __name__ == "__main__":
    main()
