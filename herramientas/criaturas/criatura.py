"""Lo que comparten las criaturas: montar su esqueleto y preparar sus piezas para el juego y para la vista previa."""

import numpy as np

from animador import Figura, M, Viva
from liso import Liso


def relativos(huesos):
    """nombre -> (padre, articulación desde la del padre), que es como los quiere animador.py. @param huesos nombre -> (padre o None, dónde está la articulación en la figura entera)"""
    return {h: (p, np.array(e, float) - (np.array(huesos[p][1], float) if p else 0)) for h, (p, e) in huesos.items()}


#: Lo que se lleva puesto lo dibuja el modpack con su propio esqueleto, pero con los modelos que envía el servidor. Si cambia la forma de uno ya publicado, se sube su número: sus piezas pasan a llamarse de otra manera y
#: quien juega con el modpack anterior sigue viendo entero el diseño que trae el suyo. Con el mismo nombre, vería las piezas nuevas en los sitios de antes.
EDICION = {"buho": 2, "dinosaurio": 2}


def modelo(nombre, molde, hueso):
    """El de lo que lleva ese hueso. Varios pueden llevar el mismo."""
    return f"criatura/{nombre}_{f'{EDICION[nombre]}_' if nombre in EDICION else ''}{getattr(molde, 'igual', {}).get(hueso, hueso)}"


def montar(nombre, escala, ancho, alto, huesos, molde, cuelgan=None, reposos=None):
    """Una Figura con esos huesos y, en cada uno, su pieza del molde, que tiene el centro en la articulación.
    @param reposos hueso -> sus grados cuando no hace nada. Lo que cuelga de él se mide como si no estuviera girado: así, varias patas iguales llevan el mismo modelo"""
    molde.acabar()
    f = Figura(nombre, escala, ancho, alto)
    for h, (p, e) in relativos(huesos).items():
        f.hueso(h, p, e, (reposos or {}).get(h, (0, 0, 0)), (cuelgan or {}).get(h))
    for h, l in molde.piezas.items():
        if l.caras:
            if not np.allclose(molde.articula[h], huesos[h][1]):
                raise ValueError(f"{nombre}: la pieza {h} y su hueso no tienen el mismo eje")
            f.pieza(h, modelo(nombre, molde, h), molde.ejes[h] - molde.articula[h])
    return f


def mallas(nombre, molde):
    """modelo -> sus caras, para la vista previa."""
    return {modelo(nombre, molde, h): l.caras for h, l in molde.acabar().piezas.items() if l.caras}


def quieta(f, molde, gesto=None, cuando=0.0, escala=1.0, lugar=(0, 0, 0), sin=()):
    """La figura entera de una sola pieza, en la postura de ese momento de un gesto: para un trofeo. @param sin los huesos que no salen"""
    v = Viva(f)
    v.avanza(0)
    if gesto:
        v.toca(gesto)
        for _ in range(round(cuando * 60)):
            v.avanza(1 / 60)
    caras, todo = mallas(f.nombre, molde), Liso()
    for n, m in v.piezas():
        if n.endswith(tuple(f"_{h}" for h in sin)):
            continue
        k = np.cbrt(np.linalg.det(m[:3, :3]))
        r, k = m[:3, :3] / k, k * escala
        for q in caras[n]:
            todo.caras.append({**q, "c": (m[:3, :3] @ q["c"] + m[:3, 3]) * escala + lugar, "u": r @ q["u"], "v": r @ q["v"], "ancho": q["ancho"] * k, "alto": q["alto"] * k, "hacia": q["hacia"] @ r.T})
    return todo


def parpadea(claves, *cuando, hueso="ojos", dura=1.0, cierra=0.70):
    """Las mismas claves, y en esos momentos los ojos se meten detrás de los párpados, que son la piel que llevan debajo.
    @param hueso el de los dos ojos, con su articulación entre ambos @param dura en una marcha, los segundos que dura el ciclo, porque sus momentos van de 0 a 1"""
    sale = list(claves)
    for t in cuando:
        sale += [(t + d / dura, {hueso: dict(talla=v)}) for d, v in ((-0.06, 1), (0, cierra), (0.05, cierra), (0.13, 1))]
    return sorted([*sale, (claves[-1][0], {hueso: dict(talla=1)})], key=lambda c: c[0])


def junta(*partes):
    """Las claves de varias partes del cuerpo, en orden. Si dos dicen algo del mismo hueso a la vez, vale la última."""
    sale = {(round(t, 5), h): (v, *curva) for l in partes for t, postura, *curva in l for h, v in postura.items()}
    sale = [(t, {h: v}, *curva) for (t, h), (v, *curva) in sale.items()]
    # Empieza y acaba cuando diga la primera y la última, aunque ahí no cambie nada.
    return sorted([*sale, *((round(f(t for l in partes for t, *_ in l), 5), {}) for f in (min, max))], key=lambda q: q[0])


def espejo(postura):
    """La misma postura, hacia el otro lado: los huesos que acaban en 0 pasan a 1 y al revés."""
    def por(v, signos):
        return type(v)(*(a * b for a, b in zip(v, signos))) if isinstance(v, M) else tuple(a * b for a, b in zip(v, signos))

    def una(h, v):
        if isinstance(v, dict):
            return {k: por(x, (1, -1, -1)) if k == "giro" else por(x, (-1, 1, 1)) if k in ("sitio", "en") else x for k, x in v.items()}
        return por(v, (-1, 1, 1) if h[0] == "@" else (1, -1, -1))

    return {h[:-1] + "10"[int(h[-1])] if h[-1] in "01" else h: una(h, v) for h, v in postura.items()}
