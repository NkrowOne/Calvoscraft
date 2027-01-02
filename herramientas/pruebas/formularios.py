#!/usr/bin/env python3
"""Los formularios de Bedrock que ha guardado «volver.sh tactil», todos de una vez y uno solo de cada igual.

    python3 formularios.py CARPETA... [--pc] [--dibuja SALIDA]

Monta cada uno con el visor y escribe los textos que no caben en su sitio: por qué camino se llega, qué dice, cuánto hay y cuánto necesita. Con --dibuja guarda también la imagen de cada uno y los avisos del visor.
CARPETA es «$S/srv/formularios»; si se ha repartido entre varios servidores, la de cada uno. La pantalla es la de un iPhone o, con --pc, la de un ordenador.
"""
import functools
import glob
import hashlib
import json
import re
import sys
from multiprocessing import Pool
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import visor_bedrock as v  # noqa: E402

PC = "--pc" in sys.argv
SALIDA = Path(sys.argv[sys.argv.index("--dibuja") + 1]) if "--dibuja" in sys.argv else None
NO_CABEN = []
# El paquete se lee una sola vez, y lo que se guarda de un formulario sirve para el siguiente.
FICHEROS = v.Ficheros(v.PAQUETE, v.Avisos())
v.Ficheros = lambda paquete, avisos: FICHEROS
v.revisar = lambda f, avisos: None
for nombre in ("ui_de_serie", "arbol_de"):
    if not hasattr(getattr(v, nombre), "cache_info"):
        setattr(v, nombre, functools.lru_cache(None)(getattr(v, nombre)))
PINTA = v.Letra.pinta


def pinta(self, fondo, c, x, y, corte, alfa):
    """Mide el texto antes de escribirlo."""
    k, ancho, alto, t = self.escala(c), self.v.tam(c, 0), self.v.tam(c, 1), self.texto(c)
    if t.strip():
        filas = self.parte(self.trocear(t), ancho / k + .01)
        caben = max(1, int((alto + .01) // (v.RENGLON * k + v.numero(c.p.get("line_padding", 0)))))
        largo = max([0] + [self.largo(f) - 1 for f in filas]) * k
        if len(filas) > caben:
            NO_CABEN.append((t, f"{len(filas)} renglones, y caben {caben}"))
        elif largo > ancho + .5:
            NO_CABEN.append((t, f"{largo:.0f} puntos de ancho, y hay {ancho:.0f}"))
        elif any(f and f[-1][0] == "-" and not re.search(r"-(\s|$)", t) for f in filas):
            NO_CABEN.append((t, "una palabra partida con guion"))
    if SALIDA:
        PINTA(self, fondo, c, x, y, corte, alfa)


v.Letra.pinta = pinta
if not SALIDA:
    v.Visor.imagen = lambda *a: None


def clave(d):
    """Dos formularios que solo se distinguen en sus cifras son el mismo."""
    return hashlib.md5(re.sub(r"\d+", "#", json.dumps({k: x for k, x in d.items() if k not in ("camino", "f")}, ensure_ascii=False, sort_keys=True)).encode()).hexdigest()[:10]


def uno(a):
    nombre, archivo = a
    d = json.load(open(archivo))
    NO_CABEN.clear()
    avisos = []
    try:
        imagen = v.dibujar(d, *((640, 360) if PC else (640, 295)), 2 if SALIDA else 1, 0, None, None, not PC, v.PAQUETE, avisos, [])
        if SALIDA:
            imagen.save(SALIDA / f"{nombre}.jpg", quality=82)
    except Exception as e:  # noqa: BLE001: un formulario roto no debe dejar sin mirar los demás.
        avisos.append(f"no se ha podido dibujar: {e!r}")
    return d["camino"], list(NO_CABEN), avisos


def main():
    distintos = {}
    carpetas = [a for n, a in enumerate(sys.argv[1:], 1) if not a.startswith("--") and sys.argv[n - 1] != "--dibuja"]
    for f in sorted(f for c in carpetas for f in glob.glob(f"{c}/*.json")):
        distintos.setdefault(clave(json.load(open(f))), f)
    if not distintos:
        sys.exit(__doc__)
    if SALIDA:
        SALIDA.mkdir(parents=True, exist_ok=True)
    mal = 0
    with Pool() as p:
        for camino, textos, avisos in p.imap(uno, distintos.items(), chunksize=4):
            for t, falta in textos:
                print(f"NO CABE\t{falta}\t{t!r}\t{camino}")
            for x in avisos if SALIDA else [x for x in avisos if x.startswith("no se ha")]:
                print(f"AVISO\t{x}\t\t{camino}")
            mal += len(textos) + len(avisos if SALIDA else [])
    print(f"{len(distintos)} formularios distintos, {mal} avisos")


if __name__ == "__main__":
    main()
