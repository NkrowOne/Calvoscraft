#!/usr/bin/env python3
"""Dibuja el menú de la Calvomática: la máquina de la plaza, su cartel de bombillas, el escaparate de premios y el botón de tirar.

La máquina es el retrato de su modelo (retrato_calvomatica.py). Las bombillas encendidas y los brillos los pone cliente/LucesMaquina.java encima.
"""
import json
import math
import sys

from PIL import Image, ImageChops, ImageFont

from generar_menu_ivy import (
    ALTO, ANCHO, AZUL, AZUL2, BLANCO, BRONCE, CARTA2, CLARO, E, ESPACIOS, HONDO, LETRAS, LINEA, NOCHE, ORO, ORO2, RAIZ, RES, SS, SUAVE, TINTA, TITULO, X0, Y0, Lienzo, letra, moneda, mover, piezas, tono, vale,
)

#: Los colores de cada rareza (Premios.Rareza) y su probabilidad.
RAREZAS = (((230, 230, 230), "55 %"), ((79, 195, 255), "29 %"), ((228, 107, 255), "13 %"), ((255, 201, 60), "3 %"))
#: Donde caen las casillas del escaparate.
CASILLAS = [98 + 18 * i for i in range(4)]
CENTRO = 133


def tumbada(l, x, y, r):
    """Una moneda vista de canto, para los montones."""
    h = r * 0.62
    for dy, c in ((h * 0.55, BRONCE), (0, ORO2)):
        a, b = l._p(x - r, y - h / 2 + dy), l._p(x + r, y + h / 2 + dy)
        l._capa(lambda d: (d.ellipse((*a, *b), fill=255)), c)
    a, b = l._p(x - r * 0.78, y - h * 0.4), l._p(x + r * 0.78, y + h * 0.36)
    l._capa(lambda d: d.ellipse((*a, *b), fill=255), ORO)
    a, b = l._p(x - r * 0.5, y - h * 0.3), l._p(x + r * 0.1, y - h * 0.02)
    l._capa(lambda d: d.ellipse((*a, *b), fill=255), CLARO)


def monton(l, sitios):
    for x, y, cuantas in sitios:
        for k in range(cuantas):
            tumbada(l, x + (0.35 if k % 2 else -0.25), y - k * 1.9, 4.2)


def maquina(alto):
    im = Image.open(RAIZ / "herramientas/retrato_calvomatica.png").convert("RGBA")
    n = round(alto * E * SS)
    return im.resize((round(im.width * n / im.height), n), Image.Resampling.LANCZOS)


def bombillas(x, y, w, h, paso):
    """Los sitios de las bombillas alrededor de un rectángulo."""
    nx, ny = round(w / paso), round(h / paso)
    return [(x + w * i / nx, y) for i in range(nx + 1)] + [(x + w, y + h * i / ny) for i in range(1, ny)] + [(x + w - w * i / nx, y + h) for i in range(nx + 1)] + [(x, y + h - h * i / ny) for i in range(1, ny)]


#: El cartel, sin contar su marco.
CARTEL = (92, -3.5, 82, 19)
LUCES = bombillas(CARTEL[0] + 1.6, CARTEL[1] + 1.6, CARTEL[2] - 3.2, CARTEL[3] - 3.2, 6.6)


def rayos(l, x, y, y1):
    """Un foco de luz detrás de la máquina."""
    capa = Lienzo(X0, Y0, ANCHO, ALTO)
    for k in range(18):
        a, b = math.radians(k * 20 + 4), math.radians(k * 20 + 14)
        capa.forma([(x, y), (x + 240 * math.cos(a), y + 240 * math.sin(a)), (x + 240 * math.cos(b), y + 240 * math.sin(b))], (92, 150, 232, 34))
    for r, a in ((62, 16), (50, 20), (38, 26), (26, 30)):
        capa.disco(x, y, r, (120, 176, 255, a))
    m = Lienzo(X0, Y0, ANCHO, ALTO)
    m.caja(-2, -2, 180, y1 + 2, 7, (255, 255, 255))
    capa.im.putalpha(ImageChops.multiply(capa.im.getchannel("A"), m.im.getchannel("A")))
    l.im.alpha_composite(capa.im)


def dorado(l, x, y, w, h, r, grosor, dentro):
    """Un marco de oro con volumen."""
    l.caja(x, y + 0.9, w, h, r, (60, 34, 8))
    l.caja(x, y, w, h, r, tono(CLARO, (206, 128, 26), y, y + h))
    l.caja(x + grosor * 0.45, y + grosor * 0.45, w - grosor * 0.9, h - grosor * 0.9, r - grosor * 0.45, tono((214, 136, 30), ORO, y, y + h))
    l.caja(x + grosor, y + grosor, w - 2 * grosor, h - 2 * grosor, max(0.6, r - grosor), dentro)


def pildora(l, x, y, w, h, nombre):
    l.caja(x, y + 1, w, h, 4.6, HONDO)
    l.caja(x, y, w, h, 4.6, tono((92, 132, 200), (52, 80, 138), y, y + h))
    l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, 4, tono((44, 74, 132), (30, 52, 98), y, y + h))
    l.texto(nombre, x + w / 2, y + h / 2 + 2.3, 6.4, BLANCO, "ms")


def fondo():
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -4, 184, 230, 9, (8, 13, 27))
    l.caja(-3, -3, 182, 228, 8, tono(CLARO, (190, 116, 24), -3, 128))
    l.caja(-1.8, -1.8, 179.6, 225.6, 7, tono((26, 58, 116), (13, 22, 46), -2, 120))
    rayos(l, 46, 48, 126)
    # La alfombra
    l.caja(-1.8, 112, 179.6, 112, 7, tono((16, 30, 66), NOCHE, 112, 138))
    l.caja(-1.8, 112, 179.6, 40, 0, tono((16, 30, 66), NOCHE, 112, 138))
    l.caja(-1.8, 111.4, 179.6, 0.8, 0, (70, 112, 186))
    # La máquina, con la corona por encima del marco
    im = maquina(130)
    ancho = im.width / (E * SS)
    sombra = Lienzo(X0, Y0, ANCHO, ALTO)
    a, b = sombra._p(3, 108), sombra._p(89, 122)
    sombra._capa(lambda d: d.ellipse((*a, *b), fill=255), (4, 8, 20, 150))
    l.im.alpha_composite(sombra.im)
    monton(l, [(5.5, 111, 4), (85.5, 112, 5), (78, 108, 2)])
    l.pegar(im, 46 - ancho / 2, -10)
    monton(l, [(8, 118.5, 3), (83, 118.8, 3), (16, 121.5, 1), (90, 119.5, 2), (76, 121.5, 1)])
    # El cartel
    x, y, w, h = CARTEL
    dorado(l, x, y, w, h, 5.4, 3.2, tono((66, 18, 40), (120, 26, 52), y, y + h))
    for bx, by in LUCES:
        l.disco(bx, by, 1.15, (120, 74, 20))
        l.disco(bx, by, 0.85, (255, 226, 150))
    l.texto("La Calvomática", CENTRO + 0.4, 9.6, 9, (50, 8, 22), "ms")
    l.texto("La Calvomática", CENTRO, 9, 9, (255, 226, 130), "ms")
    # El monedero
    l.caja(93, 17.8, 80, 13.4, 6.7, (70, 104, 166))
    l.caja(93.8, 18.6, 78.4, 11.8, 5.9, HONDO)
    moneda(l, 100.2, 24.2, 5.4)
    # El escaparate
    dorado(l, 94, 33.4, 78, 29.6, 4.4, 1.8, (8, 12, 26))
    for i, cx in enumerate(CASILLAS):
        color, tanto = RAREZAS[i]
        l.caja(cx - 0.8, 35.4, 17.6, 25.4, 2.4, tono(tuple(round(c * 0.42 + n * 0.58) for c, n in zip(color, NOCHE)), (14, 20, 40), 35, 55))
        l.caja(cx - 0.8, 53, 17.6, 7.8, 2, color)
        l.caja(cx - 0.8, 53, 17.6, 2, 0, color)
        l.texto(tanto, cx + 8, 59.1, 5.8, (16, 22, 42), "ms")
    # Cuánto falta para el ultrarraro
    l.caja(94, 69, 78, 5, 2.5, HONDO)
    # El pie
    for x, nombre in ((5, "Premios"), (61.5, "Mi colección"), (118, "Cómo funciona")):
        pildora(l, x, 198, 53, 14, nombre)
    return l.lista()


def casilla(color):
    """El sitio de un premio de la cápsula, del color de su rareza."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.4, 0.4, 17.2, 17.2, 3.4, tuple(round(c * 0.75 + n * 0.25) for c, n in zip(color, NOCHE)))
    l.caja(1.2, 1.2, 15.6, 15.6, 2.8, tuple(round(c * 0.24 + n * 0.76) for c, n in zip(color, NOCHE)))
    return l.lista()


def medidor(n):
    """De 0 a 20: lo que lleva acumulado para el ultrarraro."""
    l = Lienzo(94, 68, 78, 8)
    if n:
        w = max(4, 76.8 * n / 20)
        l.caja(94.6, 69.6, w, 3.8, 1.9, tono(CLARO, ORO2, 69, 73.6))
        l.caja(96, 70.2, max(0.5, w - 2.8), 0.9, 0.45, (255, 250, 220))
    return l.lista()


def tirar(clase):
    """El botón de una tirada: con monedas o con una gratis. Sin nada de lo anterior, ocupa los dos sitios y dice cuánto falta."""
    l = Lienzo(92, 90, 84, 34)
    x, y, w, h = 93, 92, 40, 25
    if clase == "falta":
        w = 80
        l.caja(x, y + 2.2, w, h, 6.4, HONDO)
        l.caja(x, y, w, h, 6.4, LINEA)
        l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.6, CARTA2)
        return l.lista()
    boton(l, x, y, w, h, (CLARO, (240, 158, 34), (138, 78, 14)))
    l.texto("Tirar", x + w / 2, 102.6, 10, TINTA, "ms")
    if clase == "gratis":
        l.pegar(billete("gratis"), x + w / 2 - 16.5, 104.7)
    else:
        importe(l, x + w / 2, 110.2, str(clase), TINTA)
    return l.lista()


def cinco(clase, precio):
    """El de cinco tiradas seguidas; apagado si no llegan las monedas."""
    l = Lienzo(132, 90, 44, 34)
    x, y, w, h = 135, 92, 38, 25
    if clase == "apagado":
        l.caja(x, y + 2.2, w, h, 6.4, HONDO)
        l.caja(x, y, w, h, 6.4, LINEA)
        l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 5.6, CARTA2)
        tinta = (150, 166, 200)
    else:
        boton(l, x, y, w, h, ((255, 148, 120), (206, 54, 66), (104, 20, 34)))
        tinta = (255, 255, 255)
    l.texto("Tirar 5", x + w / 2, 102.6, 9.4, tinta, "ms")
    importe(l, x + w / 2, 110.2, f"{precio * 5:,}".replace(",", ".") if precio * 5 >= 10000 else str(precio * 5), tinta)
    return l.lista()


#: Lo que lleva dentro cada cápsula (Premios.Capsula): su nombre, su precio, los dos colores de la bola y el dibujo.
CAPSULAS = (("Clásica", 100, (236, 84, 84), (172, 36, 52)), ("De feria", 150, (250, 178, 52), (206, 106, 24)), ("De armas", 250, (124, 136, 232), (66, 70, 164)))


def capsula(l, i, elegida):
    """Una bola de la máquina: la mitad de arriba, de cristal, con lo que lleva dentro; la de abajo, de su color."""
    _, _, color, sombra = CAPSULAS[i]
    x, y = 15, 27 + 19 * i
    if elegida:
        l.disco(x, y, 10.6, (255, 220, 110, 70))
        l.disco(x, y, 9.6, ORO)
    else:
        l.disco(x, y + 0.8, 9, HONDO)
    l.disco(x, y, 8.4, (14, 22, 46))
    l.disco(x, y, 7.6, (206, 226, 255) if elegida else (126, 148, 190))
    if not elegida:
        color, sombra = (tuple(round(c * 0.85) for c in q) for q in (color, sombra))
    # La media bola de abajo y el aro que las une
    l.forma([(x + 7.6 * math.cos(math.radians(a)), y + 7.6 * math.sin(math.radians(a))) for a in range(12, 169, 4)], tono(color, sombra, y, y + 8))
    l.caja(x - 7.7, y + 0.5, 15.4, 2, 0.6, (250, 236, 200) if elegida else (170, 166, 168))
    t = (24, 34, 70)
    if i == 0:  # una chistera
        l.caja(x - 2.4, y - 5.6, 4.8, 4.4, 0.6, t)
        l.caja(x - 4.2, y - 1.8, 8.4, 1.2, 0.6, t)
        l.caja(x - 2.4, y - 2.9, 4.8, 0.9, 0, (222, 70, 82))
    elif i == 1:  # una corchea doble
        l.caja(x - 2.6, y - 5.8, 6, 1.5, 0.3, t)
        for dx in (-2.6, 2.4):
            l.caja(x + dx, y - 5.6, 1, 4.6, 0.2, t)
            l.disco(x + dx - 0.6, y - 1.3, 1.4, t)
    else:  # una espada en diagonal
        l.forma([(x + 4.2, y - 6), (x + 4, y - 4.2), (x - 1.2, y + 0.2), (x - 2.2, y - 0.8), (x + 2.4, y - 5.8)], t)
        l.forma([(x - 3.6, y - 2.4), (x - 2.8, y - 3.1), (x + 0.6, y - 0.1), (x - 0.2, y + 0.4)], (196, 128, 26))
    l.disco(x - 3.6, y - 4, 1.2, (255, 255, 255, 170))
    l.caja(x - 4.4, y + 4, 3, 1.1, 0.5, (255, 255, 255, 60))


def capsulas(elegida):
    """La columna de las tres, y el nombre de la elegida en una cinta al pie de la máquina."""
    l = Lienzo(2, 14, 88, 112)
    for i in range(3):
        capsula(l, i, i == elegida)
    nombre, _, color, sombra = CAPSULAS[elegida]
    w = 48
    l.caja(46 - w / 2, 113.6, w, 11, 3.4, HONDO)
    l.caja(46 - w / 2, 112.6, w, 11, 3.4, ORO)
    l.caja(46 - w / 2 + 1, 113.6, w - 2, 9, 2.6, tono(color, sombra, 113, 123))
    l.texto(nombre, 46, 120.6, 7, (255, 255, 255), "ms")
    return l.lista()


def boton(l, x, y, w, h, colores):
    a, b, canto = colores
    l.caja(x, y + 2.6, w, h, 6.4, canto)
    l.caja(x, y, w, h, 6.4, tono(a, b, y - 2, y + h))
    l.caja(x + 2.6, y + 1.3, w - 5.2, 6.4, 3.2, (255, 255, 255, 60))


def importe(l, x, y, n, tinta):
    """Una moneda y lo que cuesta, centrados."""
    x -= (9.3 + letra(8).getlength(n) / (E * SS)) / 2
    moneda(l, x + 3.9, y, 3.9)
    l.texto(n, x + 9.3, y + 2.8, 8, tinta)


def calado(v, ancho, alto, muescas, r):
    """Un vale con las muescas caladas, para que valga sobre cualquier fondo."""
    m = Lienzo(0, 0, ancho, alto)
    for x, y in muescas:
        m.disco(x, y, r, (255, 255, 255))
    v.im.putalpha(ImageChops.subtract(v.im.getchannel("A"), m.im.getchannel("A")))
    return v.im


def tique(lado):
    """El vale de una tirada."""
    v = Lienzo(0, 0, 16, 16)
    vale(v)
    return calado(v, 16, 16, ((0.6, 7.6), (15.4, 7.6)), 1.9).resize((round(lado * E * SS),) * 2, Image.Resampling.LANCZOS)


def billete(t):
    """El mismo vale, apaisado: la estrella en la matriz y, pasado el corte, lo que se lee. Mide 32 por 8,6 y empieza en 0,5."""
    w, h = 32, 8.6
    v = Lienzo(0, 0, 34, 12)
    v.caja(0.5, 1.4, w, h, 1.9, (66, 32, 124))
    v.caja(0.5, 0.5, w, h, 1.9, tono((206, 170, 255), (150, 104, 232), 0, h))
    v.caja(1.15, 1.15, w - 1.3, h - 1.3, 1.3, tono((132, 82, 216), (98, 54, 178), 0, h))
    v.forma([(6.1 + r * math.sin(k * math.pi / 5), 4.95 - r * math.cos(k * math.pi / 5)) for k in range(10) for r in ((2.55, 1.15)[k % 2],)], ORO)
    for k in range(4):
        v.caja(10.1, 1.5 + 1.85 * k, 0.5, 1.1, 0.25, (186, 146, 248))
    v.texto(t, 20.9, 7.05, 6.9, (255, 255, 255), "ms")
    return calado(v, 34, 12, ((0.5, 4.8), (0.5 + w, 4.8)), 1.45)


def boleto():
    """El vale del monedero, si le queda alguna tirada gratis."""
    l = Lienzo(146, 18, 14, 14)
    l.pegar(tique(12), 147, 18.4)
    return l.lista()


def escritura(nombre, tam, y):
    """Una letra para escribir a esa altura. Devuelve su tamaño y lo que avanza cada carácter, en sextos de píxel como en el juego: así, muchos textos seguidos no se descolocan."""
    (RES / f"font/{nombre}.json").write_text(json.dumps({"providers": [
        {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / 6 for k in range(1, 6)}},
        {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": 6, "shift": [0, round(y - TITULO[1], 2)]},
    ]}, indent=1) + "\n")
    f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * 6), layout_engine=ImageFont.Layout.BASIC)
    return str(float(tam)), {c: round(f.getlength(c)) for c in LETRAS}


def main():
    for viejo in (RES / "textures/font").glob("calvomatica_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE400))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {"fondo": piezas(fondo(), X0, Y0, letras, prov, "calvomatica_fondo")}
    trozos |= {k: piezas(tirar(k), 92, 90, letras, prov, f"calvomatica_{k}") for k in ("gratis", "falta")}
    trozos |= {f"tirar_{n}": piezas(tirar(n), 92, 90, letras, prov, f"calvomatica_tirar_{n}") for _, n, _, _ in CAPSULAS}
    trozos["capsulas"] = [piezas(capsulas(i), 2, 14, letras, prov, f"calvomatica_capsula{i}") for i in range(3)]
    trozos |= {f"cinco_{k}_{n}": piezas(cinco(k, n), 132, 90, letras, prov, f"calvomatica_cinco_{k}_{n}") for k in ("encendido", "apagado") for _, n, _, _ in CAPSULAS}
    trozos["boleto"] = piezas(boleto(), 146, 18, letras, prov, "calvomatica_boleto")
    trozos["medidor"] = [piezas(medidor(n), 94, 68, letras, prov, f"calvomatica_medidor{n}") for n in range(21)]
    trozos["casillas"] = []
    for f, y in enumerate((139, 157, 175)):
        trozos["casillas"].append([])
        for n, (color, _) in enumerate(RAREZAS):
            im, c = casilla(color), chr(next(letras))
            for x in (0, im.width - 1):
                im.putpixel((x, 0), (0, 0, 0, 1))
            im.save(RES / f"textures/font/calvomatica_casilla{f}{n}.png", optimize=True)
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/calvomatica_casilla{f}{n}.png", "height": im.height // E, "ascent": TITULO[1] - y, "chars": [c]})
            trozos["casillas"][f].append(c)
    fuentes = RES / "font"
    (fuentes / "calvomatica.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict(escritura(*t) for t in (("calvomatica_saldo", 10, 27.8), ("calvomatica_vales", 8, 27.2), ("calvomatica_seguro", 6, 82), ("calvomatica_falta", 8.6, 107.6)))
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_calvomatica.json").write_text(json.dumps(trozos | {"medidas": medidas, "luces": [[round(a, 2) for a in p] for p in LUCES]}) + "\n")


if __name__ == "__main__":
    main()
    # Para verlo sin abrir el juego: python3 generar_menu_calvomatica.py ver.png
    if len(sys.argv) > 1:
        im = fondo()
        im.alpha_composite(tirar(150), ((92 - X0) * E, (90 - Y0) * E))
        im.alpha_composite(cinco("encendido", 150), ((132 - X0) * E, (90 - Y0) * E))
        im.alpha_composite(capsulas(1), ((2 - X0) * E, (14 - Y0) * E))
        im.alpha_composite(medidor(9), ((94 - X0) * E, (68 - Y0) * E))
        im.alpha_composite(boleto(), ((146 - X0) * E, (18 - Y0) * E))
        im.save(sys.argv[1])
