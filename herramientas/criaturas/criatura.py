"""Lo que comparten las criaturas: montar su esqueleto y preparar sus piezas para el juego y para la vista previa."""

import numpy as np

from animador import Figura, M


def relativos(huesos):
    """nombre -> (padre, articulación desde la del padre), que es como los quiere animador.py. @param huesos nombre -> (padre o None, dónde está la articulación en la figura entera)"""
    return {h: (p, np.array(e, float) - (np.array(huesos[p][1], float) if p else 0)) for h, (p, e) in huesos.items()}


def modelo(nombre, molde, hueso):
    """El de lo que lleva ese hueso. Varios pueden llevar el mismo."""
    return f"criatura/{nombre}_{getattr(molde, 'igual', {}).get(hueso, hueso)}"


def montar(nombre, escala, ancho, alto, huesos, molde, cuelgan=None):
    """Una Figura con esos huesos y, en cada uno, su pieza del molde, que tiene el centro en la articulación."""
    molde.acabar()
    f = Figura(nombre, escala, ancho, alto)
    for h, (p, e) in relativos(huesos).items():
        f.hueso(h, p, e, cuelga=(cuelgan or {}).get(h))
    for h, l in molde.piezas.items():
        if l.caras:
            if not np.allclose(molde.articula[h], huesos[h][1]):
                raise ValueError(f"{nombre}: la pieza {h} y su hueso no tienen el mismo eje")
            f.pieza(h, modelo(nombre, molde, h), molde.ejes[h] - molde.articula[h])
    return f


def mallas(nombre, molde):
    """modelo -> sus caras, para la vista previa."""
    return {modelo(nombre, molde, h): l.caras for h, l in molde.acabar().piezas.items() if l.caras}


def parpadea(claves, *cuando, hueso="ojos", dura=1.0, cierra=0.70):
    """Las mismas claves, y en esos momentos los ojos se meten detrás de los párpados, que son la piel que llevan debajo.
    @param hueso el de los dos ojos, con su articulación entre ambos @param dura en una marcha, los segundos que dura el ciclo, porque sus momentos van de 0 a 1"""
    sale = list(claves)
    for t in cuando:
        sale += [(t + d / dura, {hueso: dict(talla=v)}) for d, v in ((-0.06, 1), (0, cierra), (0.05, cierra), (0.13, 1))]
    return sorted([*sale, (claves[-1][0], {hueso: dict(talla=1)})], key=lambda c: c[0])


def espejo(postura):
    """La misma postura, hacia el otro lado: los huesos que acaban en 0 pasan a 1 y al revés."""
    def por(v, signos):
        return type(v)(*(a * b for a, b in zip(v, signos))) if isinstance(v, M) else tuple(a * b for a, b in zip(v, signos))

    def una(h, v):
        if isinstance(v, dict):
            return {k: por(x, (1, -1, -1)) if k == "giro" else por(x, (-1, 1, 1)) if k in ("sitio", "en") else x for k, x in v.items()}
        return por(v, (-1, 1, 1) if h[0] == "@" else (1, -1, -1))

    return {h[:-1] + "10"[int(h[-1])] if h[-1] in "01" else h: una(h, v) for h, v in postura.items()}
