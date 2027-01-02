"""Dibujos de la piel de las criaturas: pelo, cuerno, piedra, escamas y metal. Cada uno recibe los puntos y hacia dónde miran, y da su color."""

import numpy as np

from molde import celdas, ruido, suave, tono, tonos


def hebras(P, hacia, ancho=0.8, largo=5.0, s=1):
    """Ruido estirado a lo largo de `hacia`, como mechones peinados."""
    d = np.array(hacia, float)
    d /= np.linalg.norm(d)
    a = np.cross(d, (1.0, 0.0, 0.0) if abs(d[0]) < 0.8 else (0.0, 1.0, 0.0))
    a /= np.linalg.norm(a)
    b = np.cross(d, a)
    return ruido(np.stack((P @ a / ancho, P @ b / ancho, P @ d / largo), -1), 1.0, 2, s)


def hueso(P, N):
    """Marfil viejo, más oscuro en las vetas."""
    r = ruido(P, (1.4, 4.0, 1.4), 3, 21)
    return tonos(r, (0.25, (196, 172, 128)), (0.5, (232, 216, 180)), (0.8, (250, 242, 220)))


def hierro(P, N):
    r, q = ruido(P, 1.6, 3, 31), ruido(P, 4.5, 2, 32)
    c = tonos(r, (0.2, (74, 76, 86)), (0.6, (116, 118, 130)), (0.9, (150, 152, 162)))
    return tono(c, (132, 78, 46), suave(0.58, 0.74, q) * 0.8)


def madera(P, N):
    r = ruido(P, (0.7, 5.0, 0.7), 3, 41)
    return tonos(r, (0.2, (84, 56, 34)), (0.55, (128, 90, 54)), (0.85, (164, 122, 78)))


__all__ = ["celdas", "hebras", "hierro", "hueso", "madera", "ruido", "suave", "tono", "tonos"]
