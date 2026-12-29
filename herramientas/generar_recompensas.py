#!/usr/bin/env python3
"""Dibuja lo que se lleva cada jugador por aportar a una obra de la ciudad: el casco, el bigote de oro, el laurel y la miniatura.

Lo que va en la cabeza se modela alrededor de ella: ocupa de -6,4 a 6,4 en los tres ejes y la cara mira hacia z negativa.

  python3 generar_recompensas.py [--foto CARPETA]
"""
import json
import sys

import numpy as np

from escultor import Escultura, giro
from gran_calva import ORO, moai
from modelador import RES

CASCO = dict(c=(214, 146, 22), brillo=0.35, fino=26)
ALA = dict(c=(188, 116, 14), brillo=0.25, fino=20)
CINTA = dict(c=(196, 52, 58), brillo=0.05)
MARMOL = dict(c=(226, 222, 212), brillo=0.12, veta=True)
CHAPA = dict(c=(52, 40, 32), brillo=0.1)
BLANCO = dict(c=(238, 234, 224), brillo=0.15)
CABEZA = ((-13, -9, -15), (13, 15, 13))


def bigote(e, y, z, k, material="oro", puntas=2.2):
    """El del moái: k es lo que mide respecto a él."""
    for q in (-1, 1):
        e.pon(
            e.tubo([(q * 0.35 * k, y + 0.6 * k, z), (q * 2.6 * k, y + 0.1 * k, z - 0.1), (q * 5.2 * k, y - 0.5 * k, z + 0.5), (q * 7.4 * k, y + 0.7 * k, z + 1.1), (q * 8.4 * k, y + (0.7 + puntas) * k, z + 1.3)],
                   [1.15 * k, 1.7 * k, 1.4 * k, 0.9 * k, 0.45 * k]),
            material, 0.15,
        )


def casco():
    e = Escultura(CABEZA)
    x, y, z = (e.p[..., k] for k in range(3))
    copa = np.maximum(e.bola((0, 3.4, 0.2), (9.5, 8.6, 9.9)), 3.6 - y)
    e.pon(copa, "casco")
    # visera corta alrededor y larga por delante
    e.pon(e.disco((0, 3.7, 0.2), 10.3, 0.55, 0.4), "ala")
    e.pon(np.maximum(e.bola((0, 3.6, -7.6), (7.6, 0.9, 5.8)), z + 1), "ala", 0.4)
    # los tres nervios
    for a in (-3.1, 0, 3.1):
        e.pon(np.maximum(np.abs(x - a) - 0.65, np.maximum(e.bola((0, 3.4, 0.2), (10.0, 9.3, 10.4)), 4.4 - y)), "casco", 0.3)
    e.quita(e.bola((0, 2.4, 0.2), (8.6, 7.8, 9.0)))
    e.quita(e.bloque((0, -2, 0), (6.6, 5.0, 6.6)))
    # la chapa con el bigote
    e.pon(e.bloque((0, 7.2, -8.9), (3.7, 2.1, 1.0), 0.6), "blanco")
    bigote(e, 7.3, -10.0, 0.38, "chapa", 1.9)
    return e, dict(casco=CASCO, ala=ALA, blanco=BLANCO, chapa=CHAPA)


def bigotazo():
    e = Escultura(CABEZA)
    bigote(e, -3.2, -7.5, 1.02)
    return e, dict(oro=ORO)


def laurel():
    e = Escultura(CABEZA)
    g = giro(x=-9)
    sube = np.array((0, 3.0, 0))
    e.pon(e.aro(sube, 7.6, 0.4, g), "rama")
    for q in (-1, 1):
        for n in range(8):
            a = np.radians(17 + n * 20.5)  # desde la frente hacia la nuca
            fuera, arriba = np.array((q * np.sin(a), 0, -np.cos(a))), np.array((0, 1.0, 0))
            frente = np.array((-q * np.cos(a), 0, -np.sin(a)))
            for s in (1, -1):
                largo = frente * 0.8 + arriba * (0.75 if s > 0 else -0.28) + fuera * 0.42
                largo /= np.linalg.norm(largo)
                fino = fuera - largo * (fuera @ largo)
                fino /= np.linalg.norm(fino)
                hoja = g @ np.stack((fino, np.cross(largo, fino), largo), -1)
                c = g @ (fuera * 7.9 + largo * 1.7) + sube
                e.pon(e.bola(c, (0.6, 1.45, 3.1), hoja), ("oro", "oro2")[(n + (s < 0)) % 2])
        e.pon(e.bola(g @ np.array((q * 1.0, 0.2, -8.0)) + sube, (0.85, 0.85, 0.85)), "oro2")
        # la cinta de la nuca
        e.pon(e.tubo([(q * 0.6, 4.0, 8.2), (q * 2.4, 0.6, 9.0), (q * 1.6, -3.8, 8.6)], [0.7, 0.8, 0.6]), "cinta", 0.2)
    e.pon(e.bola((0, 4.2, 8.4), (1.5, 1.2, 0.9)), "cinta", 0.2)
    e.quita(e.bloque((0, 0, 0), (6.55, 6.55, 6.55)))
    return e, dict(oro=ORO, oro2=ORO | dict(c=(200, 140, 44)), rama=ORO | dict(c=(160, 108, 36)), cinta=CINTA)


def peana():
    """La de la miniatura, para poner encima la misma escultura que hay en la plaza."""
    e = Escultura(((-13, 0, -13), (13, 14, 13)))
    e.pon(e.bloque((0, 1.2, 0), (11.4, 1.2, 9.4), 0.3), "marmol")
    e.pon(e.bloque((0, 6.6, 0), (9.6, 4.8, 7.6), 0.3), "marmol")
    e.pon(e.bloque((0, 11.9, 0), (10.8, 1.1, 8.8), 0.4), "marmol")
    e.pon(e.bloque((0, 2.7, 0), (10.2, 0.45, 8.2), 0.2), "oro")
    e.pon(e.bloque((0, 6.8, -7.6), (6.6, 2.9, 0.6), 0.3), "oro")
    e.pon(e.bloque((0, 6.8, -8.0), (5.9, 2.2, 0.6), 0.2), "chapa")
    bigote(e, 6.6, -8.9, 0.5, "oro", 1.8)
    return e, dict(marmol=MARMOL, oro=ORO, chapa=CHAPA)


PIEZAS = {"casco": casco, "bigote": bigotazo, "laurel": laurel, "peana": peana}

if __name__ == "__main__":
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    for nombre, f in PIEZAS.items():
        e, paleta = f()
        e.tallar(paleta)
        eje = (0, 24, 0) if nombre == "peana" else (0, 0, 0)
        print(nombre, *e.escribir(f"obra/{nombre}", eje))
        if fotos:
            e.foto(25, 10, 24).save(f"{fotos}/{nombre}.png")
    partes = [{"type": "minecraft:model", "model": f"calvoscraft:item/{n}"} for n in ("obra/peana", "monumento/calva5")]
    (RES / "items/obra/miniatura.json").write_text(json.dumps({"model": {"type": "minecraft:composite", "models": partes}}, separators=(",", ":")) + "\n")
    (RES / "items/obra/peana.json").unlink()
