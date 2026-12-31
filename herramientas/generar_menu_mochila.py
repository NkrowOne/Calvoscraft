#!/usr/bin/env python3
"""Dibuja la ventana de la mochila, de una a tres filas, y el puesto en el que se elige su estilo, su tamaño y su color.

  python3 generar_menu_mochila.py

La ventana lleva dos capas: el fondo, en gris, que Mochila.java tiñe del color de la tela, y encima lo que no cambia de color.
"""
import json

import numpy as np
from PIL import Image, ImageChops, ImageDraw

import puesto
from generar_menu_calvomatica import HONDO, escritura, moneda
from generar_menu_ivy import ALTO, ANCHO, AZUL, AZUL2, BLANCO, BRONCE, CLARO, E, ESPACIOS, NOCHE, ORO2, RAIZ, RES, SS, TINTA, X0, Y0, Lienzo, piezas, tono
from generar_mochilas import COLORES, ESTILOS, retrato

VERDE = ((132, 222, 158), (74, 172, 104))
SASTRERIA = puesto.COLORES["sastreria"]
#: El hueco en el que se ve, a la izquierda; los botones empiezan en la cuarta casilla.
VISTA = (5, 36, 53, 70)
NOMBRES = ("Explorador", "Montaña", "Mercader")
HUECOS = ("9 huecos", "18 huecos", "27 huecos")


def pildora(l, x, y, w, h, colores=(CLARO, ORO2), sombra=BRONCE):
    l.caja(x, y + 1, w, h, 5, sombra)
    l.caja(x, y, w, h, 5, tono(*colores, y - 2, y + h + 1))


# --- La ventana ---------------------------------------------------------------------------------------------------

def gris(im):
    """La luz de cada punto, para teñirlo después."""
    a = np.asarray(im).astype(float)
    luz = np.minimum(255, a[..., :3].max(-1) * 1.12)
    return Image.fromarray(np.stack([luz, luz, luz, a[..., 3]], -1).round().astype("uint8"), "RGBA")


def fondo(n):
    inventario = 31 + 18 * (n + 1)
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-4, -10, 184, inventario + 97, 9, (8, 13, 27))
    l.caja(-3, -9, 182, inventario + 95, 8, NOCHE)
    l.caja(-1.8, -7.8, 179.6, inventario + 92.6, 7, NOCHE)
    l.caja(-1.8, -7.8, 179.6, 40, 7, tono(AZUL, AZUL2, -9, 30))
    l.caja(-1.8, 14, 179.6, inventario - 22, 0, tono(AZUL2, NOCHE, 14, inventario - 10))
    l.caja(5, 15.4, 166, 18 * n + 3.4, 4.6, (16, 26, 48))
    for y0, m in ((18, n), (inventario, 4)):
        for f in range(m):
            for c in range(9):
                y = y0 + f * 18 + (4 if y0 == inventario and f == 3 else 0)
                l.caja(8 + c * 18 - 0.6, y - 0.6, 17.2, 17.2, 3, (30, 44, 78) if y0 == 18 else (32, 46, 78))
    return gris(l.lista())


def frente(n):
    inventario = 31 + 18 * (n + 1)
    l = Lienzo(X0, Y0, ANCHO, ALTO)
    l.caja(-3, -9, 182, inventario + 95, 8, tono(CLARO, (190, 116, 24), -10, 136))
    dentro = Lienzo(X0, Y0, ANCHO, ALTO)
    dentro.caja(-1.8, -7.8, 179.6, inventario + 92.6, 7, BLANCO)
    l.im.putalpha(ImageChops.subtract(l.im.getchannel("A"), dentro.im.getchannel("A")))
    l.caja(-1.8, inventario - 11, 179.6, 0.8, 0, (190, 116, 24))
    l.texto("Tu inventario", 9, inventario - 3.4, 5.8, (206, 210, 216))
    return l.lista()


def botones(n, puesta, recoge):
    """La fila de debajo de los huecos. Recoger solo sale con la mejora: 1, en pausa; 2, activo."""
    y = 19.4 + 18 * n
    l = Lienzo(4, round(y) - 1, 168, 17)
    pildora(l, 5, y, 34, 13.4)
    l.texto("Ordenar", 22, y + 8.8, 5.8, TINTA, "ms")
    pildora(l, 41, y, 56, 13.4, VERDE, (36, 104, 60))
    l.texto("Guardar repetidos", 69, y + 8.8, 5.6, (10, 44, 24), "ms")
    w = 35 if recoge else 72
    pildora(l, 99, y, w, 13.4, ((196, 216, 250), (126, 162, 222)), (52, 80, 136))
    l.texto(("Quitártela" if puesta else "Ponértela") if recoge else ("Quitártela de la espalda" if puesta else "Ponértela en la espalda"), 99 + w / 2, y + 8.8, 5.6, (16, 32, 68), "ms")
    if recoge:
        pildora(l, 136, y, 35, 13.4, *((VERDE, (36, 104, 60)) if recoge == 2 else (((240, 176, 120), (206, 122, 66)), (120, 62, 24))))
        l.texto("Recoge: sí" if recoge == 2 else "Recoge: no", 153.5, y + 8.8, 5.6, (10, 44, 24) if recoge == 2 else (64, 28, 6), "ms")
    return l.lista()


def iconos():
    """Los tres botones del panel que acompaña al inventario (cliente/PanelMochila.java), en blanco para teñirlos."""
    k = 8
    def nuevo():
        im = Image.new("RGBA", (12 * k, 12 * k))
        return im, ImageDraw.Draw(im)
    ordenar, d = nuevo()
    for f, largo in enumerate((8.4, 5.8, 3.2)):
        d.rounded_rectangle((1.8 * k, (2.2 + 3 * f) * k, (1.8 + largo) * k, (3.8 + 3 * f) * k), 0.8 * k, fill=BLANCO)
    guardar, d = nuevo()
    d.rounded_rectangle((5.2 * k, 1.4 * k, 6.8 * k, 6 * k), 0.6 * k, fill=BLANCO)
    d.polygon([(3 * k, 4.8 * k), (9 * k, 4.8 * k), (6 * k, 8 * k)], fill=BLANCO)
    d.line([(2 * k, 7.4 * k), (2 * k, 10 * k), (10 * k, 10 * k), (10 * k, 7.4 * k)], fill=BLANCO, width=round(1.5 * k), joint="curve")
    recoger, d = nuevo()
    d.arc((1.8 * k, 2.4 * k, 10.2 * k, 10.8 * k), 0, 180, fill=BLANCO, width=round(2.4 * k))
    for x in (1.8, 7.8):
        d.rectangle((x * k, 4.4 * k, (x + 2.4) * k, 6.7 * k), fill=BLANCO)
        d.rectangle((x * k, 1.4 * k, (x + 2.4) * k, 3.4 * k), fill=BLANCO)
    carpeta = RES / "textures/gui/mochila"
    carpeta.mkdir(parents=True, exist_ok=True)
    silueta = retrato("explorador_1", 480, 22, (255, 255, 255))
    silueta = silueta.crop(silueta.getbbox())
    lado = max(silueta.size)
    espalda = Image.new("RGBA", (lado, lado))
    espalda.paste((255, 255, 255, 255), ((lado - silueta.width) // 2, (lado - silueta.height) // 2), silueta.getchannel("A"))
    for nombre, im in (("ordenar", ordenar), ("guardar", guardar), ("recoger", recoger), ("espalda", espalda)):
        im.resize((48, 48), Image.Resampling.LANCZOS).save(carpeta / f"{nombre}.png", optimize=True)
        (carpeta / f"{nombre}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def figura(nombre, talla):
    """La mochila de la cabecera, en dos capas: lo que no cambia de color y la tela."""
    negra, blanca = (retrato(f"{nombre}_{talla}", 480, 22, c) for c in ((0, 0, 0), (255, 255, 255)))
    caja = blanca.getbbox()
    alto = (18, 22, 24)[talla]
    capas = []
    for im in (negra, blanca):
        im = im.crop(caja)
        capas.append(im.resize((round(im.width * alto * E / im.height), alto * E), Image.Resampling.LANCZOS))
    a, b = (np.asarray(q).astype(float) for q in capas)
    tela = np.clip((b - a)[..., :3].max(-1), 0, 255)
    # Donde hay tela, opaca del todo: si no, asomaría el negro de debajo.
    capa = np.stack([tela] * 3 + [np.where(tela > 24, b[..., 3], 0)], -1)
    salida = []
    for q in (capas[0], Image.fromarray(capa.round().astype("uint8"), "RGBA")):
        l = Image.new("RGBA", (28 * E, 26 * E))
        l.alpha_composite(q, ((l.width - q.width) // 2, l.height - q.height))
        salida.append(l)
    return salida


# --- El puesto ----------------------------------------------------------------------------------------------------

def cuerpo():
    l = Lienzo(4, 18, 168, 108)
    puesto.boton(l, 5, 46)
    l.trazo([(12.6, 23.6), (9.8, 26.4), (12.6, 29.2)], 1.4, (205, 219, 244))
    l.texto("Volver", 30.5, 29, 6.6, (205, 219, 244), "ms")
    x, y, w, h = VISTA
    l.caja(x, y, w, h, 5, (7, 12, 26))
    l.caja(x + 0.8, y + 0.8, w - 1.6, h - 1.6, 4.2, tono((60, 96, 158), (18, 30, 60), y, y + h - 12))
    m = x + w / 2
    foco = Lienzo(l.x, l.y, l.w, l.h)
    foco.forma([(m - 7, y + 0.8), (m + 7, y + 0.8), (m + 22, y + h - 8), (m - 22, y + h - 8)], (190, 220, 255, 30))
    l.im.alpha_composite(foco.im)
    peana = lambda dy, c: l._capa(lambda d: d.ellipse((*l._p(m - 21, y + h - 13 + dy), *l._p(m + 21, y + h - 4 + dy)), fill=255), c)
    peana(1.6, (150, 88, 20))
    peana(0, (240, 186, 84))
    l._capa(lambda d: d.ellipse((*l._p(m - 19, y + h - 12.2), *l._p(m + 19, y + h - 5)), fill=255), (96, 62, 28))
    for fila, textos in ((36, NOMBRES), (54, HUECOS)):
        for k, t in enumerate(textos):
            puesto_x = 61.5 + 36.4 * k
            l.caja(puesto_x, fila + 1, 35.6, 14.6, 5, (92, 132, 200))
            l.caja(puesto_x + 0.7, fila + 1.7, 34.2, 13.2, 4.4, tono((52, 86, 148), (32, 56, 104), fila, fila + 15))
            l.texto(t, puesto_x + 17.8, fila + 10.4, 5.9, (214, 226, 248), "ms")
    l.caja(61.5, 71.4, 109.5, 35, 5, (10, 17, 36))
    return l


def muestras():
    """Los doce colores, uno por casilla."""
    l = Lienzo(4, 18, 168, 108)
    for k, c in enumerate(COLORES.values()):
        a, b = 61 + 18 * (k % 6) + 9.4, 72 + 18 * (k // 6) + 8.4
        l.caja(a - 6.4, b - 5.4, 12.8, 12.8, 3.6, tuple(round(v * 0.55) for v in c))
        l.caja(a - 6.4, b - 6.4, 12.8, 12.8, 3.6, tono(tuple(min(255, round(v * 1.18 + 10)) for v in c), c, b - 6, b + 6))
    return l.lista()


def elegida(fila, k):
    l = Lienzo(60, 35, 112, 36)
    x = 61.5 + 36.4 * k
    pildora(l, x, fila + 1, 35.6, 14.2)
    l.texto((NOMBRES, HUECOS)[fila == 54][k], x + 17.8, fila + 10.4, 5.9, TINTA, "ms")
    return l.lista()


def marca():
    """El cerco del color elegido."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(1.2, 0.2, 16.4, 16.4, 5, BLANCO)
    dentro = Lienzo(0, 0, 18, 18)
    dentro.caja(2.7, 1.7, 13.4, 13.4, 3.8, BLANCO)
    im = l.lista()
    im.putalpha(ImageChops.subtract(im.getchannel("A"), dentro.lista().getchannel("A")))
    return im


def pie(ampliar, puede):
    """Los botones de abajo: comprar, a todo lo ancho, o comprar y ampliar la que ya se lleva."""
    l = Lienzo(4, 107, 168, 19)
    w = 82 if ampliar else 166
    dorado = ((CLARO, ORO2), BRONCE) if puede & 1 else (((176, 184, 200), (120, 130, 150)), (70, 78, 96))
    pildora(l, 5, 108, w, 14.6, *dorado)
    if ampliar:
        verde = (VERDE, (36, 104, 60)) if puede & 2 else (((176, 184, 200), (120, 130, 150)), (70, 78, 96))
        pildora(l, 89, 108, 82, 14.6, *verde)
    return l.lista()


def mejora(puede):
    l = Lienzo(54, 18, 118, 18)
    pildora(l, 55, 19.4, 116, 13.6, *((VERDE, (36, 104, 60)) if puede else (((176, 184, 200), (120, 130, 150)), (70, 78, 96))))
    return l.lista()


def main():
    iconos()
    for viejo in (RES / "textures/font").glob("mochila_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE4FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    figuras = {q: [figura(q, t) for t in range(3)] for q in ESTILOS}
    trozos = {
        "colores": list(COLORES),
        "fondos": [piezas(fondo(n), X0, Y0, letras, prov, f"mochila_fondo{n}") for n in (1, 2, 3)],
        "frentes": [piezas(frente(n), X0, Y0, letras, prov, f"mochila_frente{n}") for n in (1, 2, 3)],
        "figuras": {q: [[piezas(c, 3, -11, letras, prov, f"mochila_{q}_{t}{k}") for k, c in enumerate(capas)] for t, capas in enumerate(l)] for q, l in figuras.items()},
        "pies": [[piezas(botones(n, p, r), 4, round(19.4 + 18 * n) - 1, letras, prov, f"mochila_pie{n}{p}{r}") for p in range(2) for r in range(3)] for n in (1, 2, 3)],
        "mejora": [piezas(mejora(p), 54, 18, letras, prov, f"mochila_mejora{p}") for p in range(2)],
        "cuerpo": piezas(Image.alpha_composite(puesto.tenir(cuerpo().lista(), *SASTRERIA), muestras()), 4, 18, letras, prov, "mochila_cuerpo"),
        "estilos": [piezas(elegida(36, k), 60, 35, letras, prov, f"mochila_estilo{k}") for k in range(3)],
        "tallas": [piezas(elegida(54, k), 60, 35, letras, prov, f"mochila_talla{k}") for k in range(3)],
        "marcas": [puesto.suelta(marca(), 72 + 18 * f, letras, prov, f"mochila_marca{f}") for f in range(2)],
        "comprar": [piezas(pie(False, p), 4, 107, letras, prov, f"mochila_comprar{p}") for p in range(2)],
        "ampliar": [piezas(pie(True, p), 4, 107, letras, prov, f"mochila_ampliar{p}") for p in range(4)],
    }
    (RES / "font/mochila.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = dict(escritura(*t) for t in (("mochila_nombre", 10, 3.4), ("mochila_cuenta", 6.4, 11.6), ("mochila_resumen", 6.8, 29), ("mochila_boton_mejora", 5.8, 28.6), ("mochila_boton", 6.6, 117.8), ("mochila_boton_chico", 5.8, 117.6)))
    (RAIZ / "mod/src/main/resources/calvoscraft/menu_mochila.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
