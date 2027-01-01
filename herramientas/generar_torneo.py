#!/usr/bin/env python3
"""Dibuja lo que acompaña en la plaza a quien ha ganado el torneo de la semana (Campeon.java): el podio y la copa.

  python3 generar_torneo.py [--foto CARPETA]
"""
import json
import sys

import numpy as np

import generar_iconos_objeto
from colocar_gorros import colocar
from escultor import Escultura, giro
from generar_recompensas import CHAPA, MARMOL, ORO2
from gran_calva import ORO
from modelador import RES

AZUL = dict(c=(43, 92, 158), brillo=0.3, fino=18)  # el de los menús


def rama(e, q, y, z, k):
    """Media corona de laurel, de abajo arriba, a un lado de la placa."""
    for n in range(6):
        a = np.radians(-62 + n * 25)
        c = np.array((q * np.cos(a) * 4.5 * k, y + np.sin(a) * 4.3 * k, z))
        for lado in (1, -1):
            g = giro(z=q * (np.degrees(a) + lado * 34))
            e.pon(e.bola(c + g @ np.array((q * 0.5 * lado, 1.0, 0)) * k, (0.62 * k, 1.5 * k, 0.55), g), "oro" if (n + (lado < 0)) % 2 else "oro2")


def podio():
    e = Escultura(((-14, 0, -14), (14, 17, 14)))
    e.pon(e.disco((0, 1.3, 0), 12.4, 1.3, 0.3), "marmol")
    e.pon(e.disco((0, 3.1, 0), 11.2, 0.6, 0.2), "oro")
    e.pon(e.disco((0, 8.6, 0), 10.2, 5.2, 0.2), "azul")
    e.pon(e.disco((0, 13.2, 0), 11.0, 0.5, 0.2), "oro")
    e.pon(e.disco((0, 14.9, 0), 11.8, 1.1, 0.4), "marmol")
    # la placa, con el 1 entre dos ramas
    e.pon(e.bloque((0, 8.4, -9.6), (6.6, 4.4, 1.0), 0.4), "oro")
    e.pon(e.bloque((0, 8.4, -10.3), (6.0, 3.8, 0.8), 0.2), "chapa")
    e.pon(e.bloque((0.2, 8.4, -11.3), (0.75, 2.5, 0.6), 0.1), "oro")
    e.pon(e.bloque((0.2, 6.2, -11.3), (1.75, 0.5, 0.6), 0.1), "oro")
    e.pon(e.bloque((0.95, 10.0, -11.3), (0.75, 0.5, 0.6), 0.1, giro(z=0)), "oro")
    for q in (-1, 1):
        rama(e, q, 8.3, -11.2, 0.86)
    return e, dict(marmol=MARMOL, oro=ORO, oro2=ORO2, azul=AZUL, chapa=CHAPA)


def copa():
    e = Escultura(((-10, 0, -10), (10, 21, 10)))
    e.pon(e.disco((0, 1.1, 0), 4.6, 1.1, 0.3), "chapa")
    e.pon(e.disco((0, 2.6, 0), 3.8, 0.5, 0.2), "oro")
    e.pon(e.tubo([(0, 2.6, 0), (0, 4.4, 0), (0, 7.0, 0), (0, 8.6, 0)], [2.6, 1.2, 0.9, 1.8]), "oro")
    e.pon(e.disco((0, 5.8, 0), 1.9, 0.5, 0.3), "oro2")
    e.pon(e.bola((0, 14.0, 0), (5.6, 6.4, 5.6)), "oro")
    e.quita(e.bloque((0, 20.4, 0), (9, 3, 9)))
    e.quita(e.bola((0, 16.0, 0), (4.5, 5.0, 4.5)))
    e.pon(e.aro((0, 17.4, 0), 5.1, 0.7), "oro2")
    for q in (-1, 1):
        e.pon(e.tubo([(q * 4.9, 15.6, 0), (q * 7.6, 16.4, 0), (q * 8.4, 13.6, 0), (q * 6.6, 10.8, 0), (q * 4.0, 9.8, 0)], [0.7, 0.75, 0.8, 0.75, 0.7]), "oro")
    e.pon(e.disco((0, 13.2, -5.2), 2.3, 0.6, 0.2, giro(x=90)), "azul")
    e.pon(e.bloque((0, 13.2, -6.0), (0.5, 1.4, 0.4)), "oro2")
    return e, dict(oro=ORO, oro2=ORO2, azul=AZUL, chapa=CHAPA)


def main():
    fotos = sys.argv[sys.argv.index("--foto") + 1] if "--foto" in sys.argv else None
    for nombre, f, eje in (("podio", podio, 8), ("copa", copa, 0)):
        e, paleta = f()
        e.tallar(paleta)
        print(nombre, *e.escribir(f"torneo/{nombre}", (0, eje, 0)))
        if nombre == "copa":
            archivo = RES / "models/item/torneo/copa.json"
            colocar(archivo, 0.65)
            modelo = json.loads(archivo.read_text())
            for mano in ("right", "left"):  # la medalla, hacia quien mira la figura
                d = modelo["display"][f"thirdperson_{mano}hand"]
                d["rotation"][1] = 0
                d["translation"] = [0, d["translation"][1], d["translation"][2]]
            archivo.write_text(json.dumps(modelo, separators=(",", ":")) + "\n")
        if fotos:
            e.foto(25, 10, 14).save(f"{fotos}/{nombre}.png")
    generar_iconos_objeto.main()


if __name__ == "__main__":
    main()
