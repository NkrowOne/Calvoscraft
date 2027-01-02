"""Criaturas de bloques: cada hueso lleva una escultura de dados (escultor.py), con su dibujo y su luz pintados. Se montan y se mueven igual que las de molde.py."""

import numpy as np

from escultor import SOL, Escultura, giro
from modelador import RES

#: Hacia dónde mira cada cara, y los lados de su dibujo: derecha y abajo.
LADOS = {"north": ((0, 0, -1), (-1, 0, 0), (0, -1, 0)), "south": ((0, 0, 1), (1, 0, 0), (0, -1, 0)), "west": ((-1, 0, 0), (0, 0, 1), (0, -1, 0)),
         "east": ((1, 0, 0), (0, 0, -1), (0, -1, 0)), "up": ((0, 1, 0), (1, 0, 0), (0, 0, 1)), "down": ((0, -1, 0), (1, 0, 0), (0, 0, -1))}


def con_los_colores(trozo, entera, sombra=1.0, pareja=False):
    """Un trozo esculpido aparte, pintado como cuando forma parte de la figura: así no se nota dónde se ha partido.
    @param entera la misma escultura, en el mismo lienzo y ya tallada, con todos sus trozos juntos @param sombra cuánto se oscurece lo que la figura entera tapaba, que solo asoma al moverse
    @param pareja lo tapado, con la misma luz por todas partes: para la bola de una articulación gruesa, que al doblarse enseña lo de abajo"""
    nombres, suyos = np.array([*entera.materiales, ""]), np.array([*trozo.materiales, ""])
    dentro = np.logical_and.reduce([entera._detras(entera.lleno, eje, s) for eje in range(3) for s in (1, -1)])
    igual = entera.lleno & ~dentro & trozo.lleno & (nombres[entera.m] == suyos[trozo.m])
    if pareja:
        g = np.stack(np.gradient(trozo._borroso(trozo._borroso(np.minimum(trozo.d, 4), 1), 1), trozo.dado), -1)
        luz = (g / np.maximum(np.linalg.norm(g, axis=-1, keepdims=True), 1e-6)) @ SOL
        sombra = np.concatenate([np.repeat((sombra * 0.72 / (np.maximum(0.62 + 0.42 * luz, 0.24) + 0.1))[..., None], 3, -1), np.ones((*trozo.n, 1))], -1)
    trozo.color = np.where(igual[..., None], entera.color, np.where((entera.lleno & dentro)[..., None], np.minimum(trozo.color * sombra, 255), trozo.color))
    return trozo


class Trozo:
    """Lo que lleva un hueso. @param dados la escultura, ya tallada @param eje qué punto de su lienzo es el centro del modelo"""

    def __init__(self, dados, eje):
        self.dados, self.eje, self._caras, self._apretado = dados, tuple(eje), None, False

    def apretar(self):
        """Busca cuántos dados vacíos puede abarcar cada rectángulo para que salgan los menos posibles sin que el dibujo ocupe más."""
        if self.dados and not self._apretado:
            cuenta = {}
            for n in (*range(600, 1400, 100), 1600, 2000, 2600, 3500):
                self.dados.HUECOS = n
                l, im = self.dados.elementos(self.eje)
                cuenta[n] = im.width, len(l)
            self.dados.HUECOS = min(cuenta, key=cuenta.get)
            self._apretado = True
        return self

    def escribir(self, ruta, *_, **__):
        """Como Liso.escribir(): devuelve cuántas caras y los puntos de dibujo."""
        caras, lado = self.apretar().dados.escribir(ruta, self.eje)
        (RES / f"rumbos/item/{ruta}.bin").unlink(missing_ok=True)
        return caras, lado * lado

    @property
    def caras(self):
        """Para la vista previa. El juego no les pone sombra según hacia dónde miran: la llevan pintada."""
        if self._caras is None:
            l, im = self.apretar().dados.elementos(self.eje)
            im, k = np.asarray(im), im.width / 16
            self._caras = []
            for e in l:
                a, b = (np.array(e[q], float) - 8 for q in ("from", "to"))
                (cara, c), = e["faces"].items()
                n, u, v = (np.array(q, float) for q in LADOS[cara])
                x0, y0, x1, y1 = (round(q * k) for q in c["uv"])
                self._caras.append(dict(c=(a + b) / 2, u=u, v=v, ancho=abs(u @ (b - a)), alto=abs(v @ (b - a)), im=im[y0:y1, x0:x1].astype(float), luz=bool(e.get("light_emission")), hacia=np.tile((0.0, 1.0, 0.0), (2, 2, 1))))
        return self._caras


class Bloques:
    """Lo mismo que un Molde ya acabado: piezas, sus centros y sus articulaciones."""

    def __init__(self):
        self.piezas, self.ejes, self.articula = {}, {}, {}
        #: hueso -> el que lleva el mismo modelo: se escribe una sola vez.
        self.igual = {}

    def pon(self, hueso, dados, lugar, articula, eje=None):
        """@param lugar dónde cae en la figura el origen de su lienzo @param articula la articulación de ese hueso, en la figura @param eje el centro del modelo, en el lienzo; de serie, el centro del lienzo"""
        eje = np.array((dados.a + dados.b) / 2 if eje is None else eje, float)
        self.piezas[hueso] = Trozo(dados, eje)
        self.ejes[hueso], self.articula[hueso] = np.array(lugar, float) + eje, np.array(articula, float)
        return self

    def repite(self, hueso, de, lugar, articula):
        """Otro hueso con el modelo de uno que ya está."""
        self.piezas[hueso], self.igual[hueso] = self.piezas[de], de
        self.ejes[hueso], self.articula[hueso] = np.array(lugar, float) + self.piezas[de].eje, np.array(articula, float)
        return self

    def acabar(self):
        return self


__all__ = ["Bloques", "Escultura", "con_los_colores", "giro"]
