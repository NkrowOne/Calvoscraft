#!/usr/bin/env python3
"""La tira de la carrera de cerdos, arriba de la pantalla: los seis en orden, con su puesto, y por dónde va cada uno; entre carreras, lo que paga cada cerdo y lo que falta.

  python3 herramientas/generar_tira_carrera.py [hoja.png]   con una ruta, guarda además una muestra para revisarla

Va como letras propias en el nombre de una barra de jefe transparente (juego/TiraCarrera.java, con estas mismas medidas), igual que el aviso de reinicio. Las coordenadas, las de generar_aviso_reinicio.py.
"""
import json
import sys

from PIL import Image

import cerdos
from cerdos import CALLES, mezcla, oscuro
from generar_menu_calvomatica import escritura
from generar_menu_ivy import AZUL, AZUL2, BLANCO, E, ESPACIOS, LINEA, RAIZ, RES, SS, Lienzo, piezas, tono
from puesto import suelta

X, Y, ANCHO, ALTO = 8, 4, 212, 35
#: Lo que ocupa cada cerdo en la fila de arriba; la cara y el sitio de la medalla.
HUECO, CARA = 34, 15
#: El recorrido: dónde empieza, lo que mide y a qué altura.
PISTA, LARGO, EJE = 20, 184, 30.5
MARCA = 9
METALES = ((248, 200, 62), (206, 216, 230), (222, 132, 74), (96, 124, 172), (96, 124, 172), (96, 124, 172))
ORO = (255, 214, 92)


def panel():
    l = Lienzo(X, Y, ANCHO, ALTO)
    l.caja(X, Y, ANCHO, ALTO, 7, (8, 13, 27))
    l.caja(X + .7, Y + .7, ANCHO - 1.4, ALTO - 1.4, 6.3, LINEA)
    l.caja(X + 1.3, Y + 1.3, ANCHO - 2.6, ALTO - 2.6, 5.7, tono(AZUL, AZUL2, Y, Y + ALTO))
    return l.lista()


def medallas():
    l = Lienzo(X + 4, Y + 3, 6 * HUECO, 15)
    for i, c in enumerate(METALES):
        x, y = X + 4 + HUECO * i + 7.5, Y + 10.4
        l.disco(x, y, 5.6, (8, 13, 27))
        l.disco(x, y, 5, c)
        l.disco(x, y, 3.9, mezcla(c, BLANCO, 0.22) if i < 3 else oscuro(c, 0.72))
        l.texto(str(i + 1), x, y + 2.9, 8, (40, 26, 20) if i < 3 else BLANCO, "ms")
    return l.lista()


def curso(pista):
    casa, meta, vuelta = pista["casa"], pista["meta"], pista["vuelta"]
    recta, media = vuelta - casa, 3.14159 * 0.5
    largo = recta + media + vuelta - meta - 0.9
    u = lambda s: PISTA + s / largo * LARGO
    sitios = lambda x: (x - casa, recta + media + vuelta - x)
    l = Lienzo(X + 4, Y + 18, 6 * HUECO, 15)
    l.caja(PISTA - 5, EJE - 3.4, LARGO + 10, 6.8, 3.4, (8, 13, 27))
    l.caja(PISTA - 4, EJE - 2.4, LARGO + 8, 4.8, 2.4, (150, 108, 74))
    for k in range(2):
        a, b = sorted(sitios(q)[k] for q in pista["barro"])
        l.caja(u(a), EJE - 2.4, u(b) - u(a), 4.8, 0, (84, 62, 54))
    for v in pista["vallas"]:
        for s in sitios(v):
            l.caja(u(s) - 0.6, EJE - 2.4, 1.2, 4.8, 0, (246, 240, 230))
    x = u(recta + media / 2)  # a mitad de camino, la bandera que rodean
    l.caja(x - 0.5, EJE - 7.4, 1, 9.8, 0.4, BLANCO)
    l.forma([(x + 0.4, EJE - 7.4), (x + 5, EJE - 5.6), (x + 0.4, EJE - 3.8)], ORO)
    x = PISTA + LARGO  # y la meta, a cuadros
    for i in range(3):
        for j in range(6):
            l.caja(x - 1 + 1.7 * i, EJE - 5.1 + 1.7 * j, 1.75, 1.75, 0, BLANCO if (i + j) % 2 else (26, 24, 32))
    return l.lista()


def marca(c, mia):
    l = Lienzo(0, 0, MARCA, MARCA)
    l.disco(MARCA / 2, MARCA / 2, 4.3 if mia else 3.7, (30, 20, 16))
    l.disco(MARCA / 2, MARCA / 2, 3.8 if mia else 3.2, ORO if mia else BLANCO)
    l.disco(MARCA / 2, MARCA / 2, 2.5 if mia else 2.3, c)
    return l.lista()


def cara(i):
    """Subrayada con el color de su marca en el recorrido."""
    l = Lienzo(0, 0, CARA, CARA + 2)
    l.pegar(cerdos.cabeza(i, round(CARA * E * SS)), 0, 0)
    l.caja(1.4, CARA - 0.5, CARA - 2.8, 2, 1, (8, 13, 27))
    l.caja(1.9, CARA - 0.1, CARA - 3.8, 1.3, 0.6, CALLES[i])
    return l.lista()


def mio():
    """Detrás del cerdo por el que ha apostado quien la ve."""
    l = Lienzo(0, 0, HUECO, 19)
    l.caja(0.4, 0.2, HUECO - 0.8, 18.6, 4, ORO)
    l.caja(1.3, 1.1, HUECO - 2.6, 16.8, 3.2, (140, 92, 30))
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("tira_*.png"):
        viejo.unlink()
    pista = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/ciudad.json").read_text())["casino"]["pista"]
    letras, prov = iter(range(0xE300, 0xE400)), [{"type": "space", "advances": ESPACIOS}]
    pieza = lambda im, x, y, nombre: piezas(im, x, y, letras, prov, f"tira_{nombre}")
    trozos = {
        "panel": pieza(panel(), X, Y, "panel"), "medallas": pieza(medallas(), X + 4, Y + 3, "medallas"), "curso": pieza(curso(pista), X + 4, Y + 18, "curso"),
        "cara": [suelta(cara(i), Y + 3, letras, prov, f"tira_cara{i}") for i in range(6)], "mio": suelta(mio(), Y + 2, letras, prov, "tira_mio"),
        "marca": [suelta(marca(c, False), round(EJE - MARCA / 2), letras, prov, f"tira_marca{i}") for i, c in enumerate(CALLES)],
        "marca_mia": [suelta(marca(c, True), round(EJE - MARCA / 2), letras, prov, f"tira_marca_mia{i}") for i, c in enumerate(CALLES)],
    }
    (RES / "font/tira.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    trozos["medidas"] = dict(escritura(nombre, tam, y) for nombre, tam, y in (("tira_texto", 8.6, 33.6), ("tira_paga", 8.2, 17.4)))
    (RAIZ / "mod/src/main/resources/calvoscraft/tira_carrera.json").write_text(json.dumps(trozos) + "\n")
    if len(sys.argv) > 1:
        l = Lienzo(X, Y, ANCHO, ALTO)
        pega = lambda im, x, y: l.pegar(im.resize((im.width * SS, im.height * SS), Image.Resampling.NEAREST), x, y)
        pega(panel(), X, Y)
        pega(mio(), X + 4 + HUECO, Y + 2)
        pega(medallas(), X + 4, Y + 3)
        pega(curso(pista), X + 4, Y + 18)
        for i in range(6):
            pega(cara(i), X + 4 + HUECO * i + 15, Y + 3)
            pega(marca(CALLES[i], i == 1), PISTA + 20 + 22 * i - MARCA / 2, EJE - MARCA / 2)
        l.im.save(sys.argv[1])


if __name__ == "__main__":
    main()
