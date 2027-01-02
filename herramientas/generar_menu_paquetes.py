#!/usr/bin/env python3
"""Dibuja los dos menús de la paquetería: el buzón de cada jugador y la caja en la que se prepara un envío. El fondo, la cabecera y los botones son los de las misiones.

    python3 generar_menu_paquetes.py
"""
import json

from generar_iconos_titulo import paquetes
from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, E, ESPACIOS, HONDO, ORO2, CLARO, RAIZ, RES, SS, SUAVE, Lienzo, panel, piezas, tono
from puesto import tenir

#: El tono del cartón, para el panel de los huecos (ver tenir en puesto.py).
CARTON = (30, 0.8)
CAJA, CAJA2, CANTO, FONDO = (214, 166, 110), (176, 126, 76), (122, 82, 46), (96, 64, 38)
#: Lo que cabe en un buzón (ver Paqueteria.java).
BUZON = 24


def hueco(l, x, y, color=(18, 30, 58)):
    l.caja(x - 0.8, y - 0.8, 17.6, 17.6, 3, (9, 15, 32))
    l.caja(x - 0.2, y - 0.2, 16.4, 16.4, 2.4, color)


def buzon():
    l = Lienzo(4, 32, 168, 77)
    panel(l, 5.4, 33.4, 110.8, 74, 5)
    for f in range(4):
        for c in range(6):
            hueco(l, 8 + 18 * c, 36 + 18 * f)
    panel(l, 119, 33.4, 52, 74, 5)
    l.im = tenir(l.im, *CARTON)
    l.pegar(paquetes().revelar(round(32 * E * SS)), 129, 42)
    l.texto("Tu buzón", 145, 42.4, 6.6, BLANCO, "ms")
    return l.lista()


def barra(n):
    l = Lienzo(122, 95, 46, 7)
    l.caja(123, 96, 44, 5, 2.5, HONDO)
    if n:
        l.caja(123.7, 96.7, max(3.6, 42.6 * n / BUZON), 3.6, 1.8, tono(CLARO, ORO2, 95, 102) if n < BUZON else (247, 117, 117))
    return l.lista()


def envio():
    """La caja abierta, vista desde arriba, y a los lados cuánto queda para el remitente y cuánto en el buzón."""
    l = Lienzo(4, 32, 168, 75)
    for x, uno, dos in ((5, "Tus huecos", "ocupados"), (117, "Huecos libres", "en su buzón")):
        panel(l, x, 53, 54, 37, 5)
        l.texto(uno, x + 27, 62.6, 6.2, SUAVE, "ms")
        l.texto(dos, x + 27, 85, 6.2, SUAVE, "ms")
    l.im = tenir(l.im, 30, 0.7)
    # Las solapas, abiertas hacia fuera
    l.forma([(60.4, 52.6), (115.6, 52.6), (111.6, 46.4), (64.4, 46.4)], tono(CAJA, CAJA2, 45, 54))
    l.forma([(60.4, 89.6), (115.6, 89.6), (111.6, 96.4), (64.4, 96.4)], tono(CAJA2, CAJA, 89, 98))
    l.caja(59.4, 51.4, 57.2, 39.4, 2, CANTO)
    l.caja(60, 52, 56, 38, 1.6, CAJA)
    l.caja(61, 53, 54, 36, 1.2, FONDO)
    for f in range(2):
        for c in range(3):
            hueco(l, 62 + 18 * c, 54 + 18 * f, (58, 38, 24))
    for y in (46.4, 91.2):
        l.caja(84.6, y, 6.8, 5.2, 0, (240, 214, 160))
    return l.lista()


def enviada(i):
    """Lo que ya está en su buzón: el hueco, encendido en verde, como lo ya hecho en los demás menús. Sin marco."""
    x, y = 62 + 18 * (i % 3), 54 + 18 * (i // 3)
    l = Lienzo(x - 1, y - 1, 18, 18)
    l.caja(x - 0.2, y - 0.2, 16.4, 16.4, 2.4, tono((82, 158, 92), (40, 98, 54), y, y + 16))
    return l.lista()


def cerrada(i):
    x, y = 62 + 18 * (i % 3), 54 + 18 * (i // 3)
    l = Lienzo(x - 1, y - 1, 18, 18)
    l.caja(x - 0.8, y - 0.8, 17.6, 17.6, 2.6, CAJA2)
    for a, b in (((x + 4, y + 4), (x + 12, y + 12)), ((x + 12, y + 4), (x + 4, y + 12))):
        l.trazo([a, b], 1.6, CANTO)
    return l.lista()


def main():
    for viejo in (RES / "textures/font").glob("paquetes_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]

    def pieza(im, x, y, nombre):
        return piezas(im, x, y, letras, prov, f"paquetes_{nombre}")

    trozos = {
        "buzon": pieza(buzon(), 4, 32, "buzon"), "envio": pieza(envio(), 4, 32, "envio"),
        "barra": [pieza(barra(n), 122, 95, f"barra{n}") for n in range(BUZON + 1)],
        "enviadas": [pieza(enviada(i), 61 + 18 * (i % 3), 53 + 18 * (i // 3), f"enviada{i}") for i in range(6)],
        "cerradas": [pieza(cerrada(i), 61 + 18 * (i % 3), 53 + 18 * (i // 3), f"cerrada{i}") for i in range(6)],
    }
    (RES / "font/paquetes.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for t in (("paquetes_para", 8, 43), ("paquetes_cuenta", 10, 90), ("paquetes_cuenta_envio", 10, 75.6)):
        medidas |= dict([escritura(*t)])
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_paquetes.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
