#!/usr/bin/env python3
"""Dibuja el menú de la tumba: el fondo con sus huecos, los pies y la pregunta antes de lo que no se puede deshacer. Mismo sistema que generar_menu_ivy.py."""
import json
import random
import sys

from PIL import Image, ImageChops

from generar_iconos_titulo import CREMA, PIEDRA, PIEDRA2, ROJO, VERDE, Mini
from generar_menu_calvomatica import escritura
from generar_menu_ivy import AZUL, AZUL2, ALTO, ANCHO, BLANCO, CARTA, CARTA2, E, ESPACIOS, LINEA, NOCHE, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, TITULO, X0, Y0, Lienzo, corona, letra, moneda, mover, piezas, tono
from puesto import suelta

HUECO, FONDO_HUECO = (40, 56, 94), (22, 32, 56)
MUSGO = (92, 148, 96)
#: Lado de la lápida de la escena.
LAPIDA = 34
#: Los dibujos de Minecraft para un hueco de armadura vacío: por dónde acaba cada uno.
VACIOS, FIN = ("helmet", "chestplate", "leggings", "boots", "shield"), (13, 15, 13, 15, 15)
#: Lo que se lee antes de confirmar.
PREGUNTAS = {
    "abrir": ("¿Seguro que quieres abrirla a todos?", ("Cualquier jugador podrá abrir tu tumba", "y recoger sus objetos.", "No se puede deshacer."), "No, mantenerla protegida", "Sí, dejar que la abran"),
    "eliminar": ("¿Seguro que quieres eliminarla?", ("Tus objetos caen al suelo junto a ella.", "Cualquiera podrá recogerlos", "y desaparecen a los 5 minutos."), "No, conservarla", "Sí, eliminarla"),
    "viajar": ("¿Viajar hasta tu tumba?", ("Apareces junto a ella", "y pagas ¤100."), "No, quedarme aquí", "Sí, viajar por ¤100"),
    "soltar": ("¿Seguro que quieres soltar los objetos?", ("La tumba se rompe y los objetos caen", "a su lado. Cualquiera podrá recogerlos", "y desaparecen a los 5 minutos."), "No, conservarlos", "Sí, soltar los objetos"),
}


def lapida():
    """La tumba de la escena: piedra gastada, musgo, velas encendidas y unas flores."""
    m = Mini(24, 24, 12)
    m.caja(-8.4, 0, -4, 8.4, 2.4, 3.6, PIEDRA2)
    m.caja(-6.6, 2.4, -1.8, 6.6, 14, 1.8, PIEDRA)
    m.caja(-5.2, 14, -1.8, 5.2, 16.6, 1.8, PIEDRA)
    m.caja(-3.2, 16.6, -1.8, 3.2, 18.4, 1.8, PIEDRA)
    m.caja(-0.9, 7.4, -2.3, 0.9, 15.4, -1.8, PIEDRA2)
    m.caja(-3.2, 11, -2.3, 3.2, 12.8, -1.8, PIEDRA2)
    m.caja(-6.9, 2.4, -2.1, -4.4, 4.6, 0, MUSGO)
    m.caja(4.8, 13, -2.1, 6.9, 14.5, 1, MUSGO)
    for x, z, h in ((-7.2, -5.4, 4.2), (-4.4, -6.4, 2.6), (6.2, -5.8, 3.4)):
        m.caja(x - 1, 0, z - 1, x + 1, h, z + 1, CREMA)
        m.caja(x - 0.45, h, z - 0.45, x + 0.45, h + 1.9, z + 0.45, (255, 190, 70), liso=True)
    for x, c in ((1, ROJO), (3.4, (236, 120, 190))):
        m.caja(x - 0.3, 0, -6.4, x + 0.3, 2, -5.8, VERDE)
        m.caja(x - 1, 2, -7.1, x + 1, 3.8, -5.1, c)
    return m.revelar(round(LAPIDA * E * SS))


def halo(l, x, y, r, color, fuerza):
    """Luz que se apaga hacia fuera."""
    for i in range(12):
        l.disco(x, y, r * (1 - i / 12), color + (fuerza,))


def precio(l, t, x, y, tam, color):
    """Una línea centrada; donde pone ¤ va la moneda y la cifra que la sigue, en dorado si el fondo es oscuro."""
    if "¤" not in t:
        l.texto(t, x, y, tam, color, "ms")
        return
    antes, cifra = t.split("¤")
    f = letra(tam)
    uno, dos, bola = f.getlength(antes) / (E * SS), f.getlength(cifra) / (E * SS), tam * 0.95
    x -= (uno + bola + dos) / 2
    l.texto(antes, x, y, tam, color)
    cx, cy, r = x + uno + bola * 0.42, y - tam * 0.34, tam * 0.4
    if color == TINTA:
        # Sobre un botón dorado, la moneda de oro no se ve: en bronce, como en los demás menús.
        l.disco(cx, cy, r, (140, 80, 18))
        l.disco(cx, cy, r * 0.78, (172, 106, 30))
        corona(l, cx, cy, r * 0.5, (255, 222, 136))
    else:
        moneda(l, cx, cy, r)
    l.texto(cifra, x + uno + bola, y, tam, color if color in (BLANCO, TINTA) else (255, 214, 110))


def fondo(cerca=True):
    """@param cerca si debajo va el inventario; de lejos, la tierra llega hasta el final"""
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, LINEA)
    marco = Lienzo(X0, Y0, ANCHO, ALTO)
    marco.caja(-2.2, -2.2, 180.4, 226.4, 7.4, NOCHE)
    # Arriba, la noche: luna, estrellas y lomas
    d = Lienzo(X0, Y0, ANCHO, ALTO)
    d.caja(-2.2, -2.2, 180.4, 38, 0, tono((22, 48, 104), (58, 116, 184), -2, 35))
    azar = random.Random(11)
    for _ in range(46):
        x, y, r = azar.uniform(38, 177), azar.uniform(-1, 27), azar.choice((0.28, 0.35, 0.5))
        d.disco(x, y, r, (225, 236, 255, azar.randint(90, 220)))
    halo(d, 19, 11, 24, (190, 214, 255), 9)
    d.disco(19, 11, 12.6, (226, 235, 250))
    for x, y, r in ((12.5, 5.5, 2), (28, 9, 1.5), (25.5, 3.4, 1.1)):
        d.disco(x, y, r, (203, 216, 240))
    for x, y, w, h, c in ((62, 27, 90, 30, (36, 80, 142)), (128, 29, 110, 30, (32, 72, 130)), (20, 31, 90, 22, (30, 70, 122))):
        d._capa(lambda q: q.ellipse((*d._p(x - w / 2, y), *d._p(x + w / 2, y + h)), fill=255), c)
    # Debajo, la tierra, con piedras y raíces
    d.caja(-2.2, 34, 180.4, 193, 0, tono((38, 47, 78), NOCHE, 34, 122))
    for _ in range(70 if cerca else 130):
        x, y = azar.choice((azar.uniform(-1, 6), azar.uniform(170, 177), azar.uniform(0, 176))), azar.uniform(38, 107 if cerca else 218)
        d.disco(x, y, azar.uniform(0.5, 1.5), azar.choice(((56, 68, 106), (30, 40, 68), (66, 78, 116))))
    d.caja(-2.2, 32.6, 180.4, 3.4, 0, tono((86, 168, 110), (38, 98, 82), 32.4, 36))
    x = -2.0
    while x < 178:
        h = azar.uniform(1.2, 3.6)
        d.forma([(x, 33.2), (x + azar.uniform(-0.6, 1.4), 33 - h), (x + 1.1, 33.2)], azar.choice(((86, 168, 110), (66, 146, 98), (110, 186, 120))))
        d.forma([(x, 35.6), (x + 0.6, 35.6 + azar.uniform(0.8, 2.6)), (x + 1.2, 35.6)], (38, 98, 82))
        x += 1.05
    halo(d, 13, 30, 17, (255, 176, 80), 8)
    halo(d, 29, 30, 13, (255, 176, 80), 8)
    d.pegar(lapida(), 20.5 - LAPIDA / 2, 35.6 - LAPIDA * 0.955)
    d.im.putalpha(ImageChops.multiply(d.im.getchannel("A"), marco.im.getchannel("A")))
    l.im.alpha_composite(marco.im)
    l.im.alpha_composite(d.im)
    if not cerca:
        return l.lista()
    l.caja(5, 128.5, 166, 91, 6, (13, 20, 38))
    l.texto("Tu inventario", 9, 135.6, 5.8, (120, 137, 175))
    for f in range(4):
        for c in range(9):
            l.caja(8 + c * 18 - 0.6, 139 + f * 18 + (4 if f == 3 else 0) - 0.6, 17.2, 17.2, 3, (26, 37, 64))
    return l.lista()


def huecos():
    l = Lienzo(4, 16, 168, 92)
    # Lo que llevaba puesto, y debajo lo demás
    for c in range(4, 9):
        l.caja(8 + 18 * c - 0.6, 17.4, 17.2, 17.2, 3.4, (84, 124, 186))
        l.caja(8 + 18 * c, 18, 16, 16, 3, (21, 43, 88))
    for f in range(4):
        for c in range(9):
            l.caja(8 + 18 * c - 0.6, 36 + 18 * f - 0.6, 17.2, 17.2, 3.4, HUECO)
            l.caja(8 + 18 * c, 36 + 18 * f, 16, 16, 3, FONDO_HUECO)
    return l.lista()


#: Borde y relleno de cada clase de botón: el principal, dorado; los demás, del azul de la tumba; lo que borra, en rojo. El gris queda para lo que no se puede pulsar.
CLASES = {
    "principal": ((255, 232, 150), ORO, ORO2),
    "otro": ((98, 136, 200), (52, 84, 146), (40, 66, 120)),
    "peligro": ((255, 150, 146), (208, 66, 68), (160, 42, 50)),
}


def boton(l, x, y, w, h, texto, tam, clase):
    borde, arriba, abajo = CLASES[clase]
    l.caja(x, y, w, h, 6, borde)  # las esquinas, como las del contorno del modpack
    l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, 5.3, tono(arriba, abajo, y, y + h))
    precio(l, texto, x + w / 2, y + h / 2 + tam * 0.35, tam, TINTA if clase == "principal" else BLANCO)


def pie(*botones, y=110, volver=False):
    """@param volver con la flecha a la izquierda, para quien viene de otra ventana"""
    l = Lienzo(4, y - 1, 168, 18)
    if volver:
        boton(l, 5, y, 18, 14.6, "", 7, "otro")
        l.trazo([(15.6, y + 3.9), (12.2, y + 7.3), (15.6, y + 10.7)], 1.5, BLANCO)
    for b in botones:
        boton(l, b[0], y, b[1], 14.6, *b[2:])
    return l.lista()


def lugar():
    """De lejos, dónde está: la distancia y las coordenadas las escribe el servidor, y la brújula es un objeto al doble de su tamaño (generar_iconos_menu.py), entre el borde y el texto."""
    l = Lienzo(4, 111, 168, 84)
    l.caja(5, 112, 166, 81, 6, CARTA)
    l.texto("La brújula señala hacia ella.", 55, 170, 7.2, SUAVE)
    l.texto("Tócala para recoger tus objetos.", 55, 180, 7.2, SUAVE)
    return l.lista()


def pregunta(titulo, lineas, no, si, pago=False, cerca=True):
    """@param pago si es una compra: el «Sí» no destruye nada y va a la derecha, lejos del botón que se acaba de pulsar"""
    y, h, p = (36, 69, 110) if cerca else (112, 81, 198)
    l = Lienzo(4, y - 2, 168, p + 18 - y)
    l.caja(5, y, 166, h, 6, CARTA)
    alto = y + h / 2 - 5.3 * len(lineas)
    l.texto(titulo, 88, alto, 9.6 if pago else 8.8, BLANCO, "ms")
    for i, t in enumerate(lineas):
        precio(l, t, 88, alto + 15 + 10.6 * i, 7.2, SUAVE)
    # El «No» cae bajo el ratón de quien acaba de pulsar: un doble clic no confirma nada.
    if pago:
        boton(l, 5, p, 91, 14.6, no, 6.8, "otro")
        boton(l, 98.6, p, 72.4, 14.6, si, 6.2, "principal")
        return l.lista()
    boton(l, 5, p, 73.4, 14.6, si, 6.2, "peligro")
    boton(l, 81.4, p, 89.6, 14.6, no, 6.8, "otro")
    return l.lista()


def gris(f):
    """El velo de lo que no se puede coger, para la casilla de esa fila: la primera es la de lo que llevaba puesto. El tono lo pone el servidor."""
    y = 18 if f == 0 else 18 + 18 * f
    l = Lienzo(7, y - 1, 18, 18)
    l.caja(8, y, 16, 16, 3, (255, 255, 255, 190))
    return l.lista(), y - 1


def flechas():
    l = Lienzo(42, 18, 36, 16)
    for x, s in ((44, -1), (61, 1)):
        l.caja(x, 20.4, 15.4, 11, 5.5, (20, 38, 74))
        m = x + 7.7
        l.trazo([(m - 1.8 * s, 22.7), (m + 1.6 * s, 25.9), (m - 1.8 * s, 29.1)], 1.5, BLANCO)
    return l.lista()


PIES = {
    "recoger": lambda: pie((5, 166, "Recoger los objetos", 7.8, "principal")),
    "recoger_abrir": lambda: pie((5, 91, "Recoger los objetos", 7.8, "principal"), (98.6, 72.4, "Dejar que otros la abran", 5.7, "otro")),
    "recoger_soltar": lambda: pie((5, 91, "Recoger los objetos", 7.8, "principal"), (98.6, 72.4, "Soltar los objetos", 5.7, "peligro")),
}
#: De lejos, abajo del todo.
LEJOS = {
    "lejos_viajar_abrir": lambda: pie((5, 73.4, "Viajar por ¤100", 7, "principal"), (81.4, 51.2, "Abrirla a todos", 5.7, "otro"), (135.4, 35.6, "Eliminarla", 5.7, "peligro"), y=198),
    "lejos_viajar_eliminar": lambda: pie((5, 91, "Viajar por ¤100", 7.4, "principal"), (98.6, 72.4, "Eliminar la tumba", 6.6, "peligro"), y=198),
    "lejos_viajar_abrir_volver": lambda: pie((25.6, 52.8, "Viajar por ¤100", 5.9, "principal"), (81.4, 51.2, "Abrirla a todos", 5.7, "otro"), (135.4, 35.6, "Eliminarla", 5.7, "peligro"), y=198, volver=True),
    "lejos_viajar_eliminar_volver": lambda: pie((25.6, 70.4, "Viajar por ¤100", 7, "principal"), (98.6, 72.4, "Eliminar la tumba", 6.6, "peligro"), y=198, volver=True),
}


def main():
    for viejo in (RES / "textures/font").glob("tumba_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE3FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {
        "fondo": piezas(fondo(), X0, Y0, letras, prov, "tumba_fondo"),
        "fondo_lejos": piezas(fondo(False), X0, Y0, letras, prov, "tumba_fondo_lejos"),
        "lugar": piezas(lugar(), 4, 111, letras, prov, "tumba_lugar"),
        "huecos": piezas(huecos(), 4, 16, letras, prov, "tumba_huecos"),
        "flechas": piezas(flechas(), 42, 18, letras, prov, "tumba_flechas"),
    }
    trozos |= {k: piezas(f(), 4, 109, letras, prov, f"tumba_{k}") for k, f in PIES.items()}
    trozos |= {k: piezas(f(), 4, 197, letras, prov, f"tumba_{k}") for k, f in LEJOS.items()}
    trozos |= {f"pregunta_{k}": piezas(pregunta(*PREGUNTAS[k]), 4, 34, letras, prov, f"tumba_pregunta_{k}") for k in ("abrir", "soltar")}
    trozos |= {f"lejos_{k}": piezas(pregunta(*PREGUNTAS[k], pago=k == "viajar", cerca=False), 4, 110, letras, prov, f"tumba_lejos_{k}") for k in ("abrir", "eliminar", "viajar")}
    trozos["grises"] = [suelta(im, y, letras, prov, f"tumba_gris{f}") for f, (im, y) in enumerate(map(gris, range(5)))]
    trozos["vacios"] = []
    for n, cual in enumerate(VACIOS):
        c = chr(next(letras))
        prov.append({"type": "bitmap", "file": f"minecraft:gui/sprites/container/slot/{cual}.png", "height": 16, "ascent": TITULO[1] - 18, "chars": [c]})
        x = 80 + 18 * n - TITULO[0]
        trozos["vacios"].append(mover(x) + c + mover(-x - FIN[n] - 1))
    fuentes = RES / "font"
    (fuentes / "tumba.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict(escritura(*t) for t in (
        ("tumba_nombre", 11, 11.6), ("tumba_frase", 7, 11.2), ("tumba_experiencia", 7.4, 28.6), ("tumba_lejos", 15, 136), ("tumba_mundo", 11, 134.6), ("tumba_coordenadas", 9, 152),
    ))
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_tumba.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_tumba.py ver.png
    if len(sys.argv) > 1:
        todo = Image.new("RGBA", (ANCHO * E * 4, ALTO * E), (70, 90, 110, 255))
        for n, (medio, y, p, py) in enumerate((
            (lugar(), 111, LEJOS["lejos_viajar_abrir"](), 197), (pregunta(*PREGUNTAS["viajar"], pago=True, cerca=False), 110, None, 0),
            (pregunta(*PREGUNTAS["eliminar"], cerca=False), 110, None, 0), (pregunta(*PREGUNTAS["soltar"]), 34, None, 0),
        )):
            im = fondo(n == 3)
            im.alpha_composite(huecos(), ((4 - X0) * E, (16 - Y0) * E))
            im.alpha_composite(medio, ((4 - X0) * E, (y - Y0) * E))
            if p:
                im.alpha_composite(p, ((4 - X0) * E, (py - Y0) * E))
            todo.alpha_composite(im, (n * ANCHO * E, 0))
        todo.save(sys.argv[1])
