#!/usr/bin/env python3
"""Dibuja «Mi perfil» (lo pendiente y el progreso) y «Mi colección», todo lo que un jugador gana o compra. Mismo sistema que generar_menu_monedas.py, del que toma las fotos y los iconos.

A la izquierda, las piezas; a la derecha, la elegida en grande. Las fotos salen de los modelos del juego: antes hay que generar esos.
Lo que falta por conseguir es el mismo dibujo, que el juego oscurece: aquí no se repite.
    python3 generar_menu_coleccion.py          un cuarto de hora; después, generar_precios.py
    python3 generar_menu_coleccion.py --auras    solo los dibujos de las auras, en unos segundos
    python3 generar_menu_coleccion.py --titulos  solo las figuras de los títulos (emblemas.py), en unos segundos
"""
import json
import math
import re
import sys

import numpy as np
from PIL import Image, ImageFont

import auras
import generar_tarjetas as tarjetas
from generar_menu_ivy import BLANCO, CLARO, CARTA, CARTA2, E, ESPACIOS, LINEA, ORO, ORO2, RAIZ, RES, SS, SUAVE, TITULO, VERDE, Lienzo, piezas, tono, velo
from generar_iconos_titulo import ICONOS
from generar_menu_misiones import BARRA_VACIA, DATOS, FINO, VECINOS
from generar_menu_monedas import ENTRADAS, LETRAS, OBRAS, calvo, foto, i_titulo
from puesto import suelta
from retrato_ivy import Foto

LETRAS = [*LETRAS, "’"]
GORROS = re.findall(r'gorro\(Rareza\.\w+, "(\w+)"', tarjetas.PREMIOS)
#: Las cinco líneas del principio, una por fila del cofre.
FILAS = [35.2 + 18 * n for n in range(5)]
#: Donde empieza cada fila de piezas, y las dos de las grandes: con pestañas encima y, después, sin ellas.
CHICAS, GRANDES, PESTANAS = (53, 71, 89, 107), (53, 89, 35, 71), 34
#: La foto de la elegida: sitio y medida.
VISTA = (9, 145, 53, 43)
#: Los colores de cada estado: borde y fondo. Falta, falta y elegida, la tiene, la tiene y elegida, en uso, en uso y elegida.
# La elegida no lleva marco: se enciende, con el canto claro.
LUZ = (222, 232, 255)
ESTADOS = ((40, 55, 90), (20, 30, 54)), (LUZ, (70, 86, 128)), (LINEA, CARTA2), (LUZ, (98, 118, 172)), (VERDE, (34, 66, 74)), (LUZ, (62, 124, 124))
G = E * 3


def i_coleccion(l, x, y):
    """Una copa."""
    l.forma([(x - 3.4, y - 5), (x + 3.4, y - 5), (x + 2.8, y - 0.4), (x + 0.9, y + 1.4), (x - 0.9, y + 1.4), (x - 2.8, y - 0.4)], BLANCO)
    for d in (-1, 1):
        l.trazo([(x + 3.2 * d, y - 4), (x + 5 * d, y - 3.8), (x + 4.4 * d, y - 1.2), (x + 2.6 * d, y - 0.8)], 0.9, BLANCO)
    l.caja(x - 0.7, y + 1, 1.4, 2.6, 0, BLANCO)
    l.caja(x - 2.8, y + 3.2, 5.6, 1.8, 0.7, BLANCO)


def i_llama(l, x, y):
    l.forma([(x, y - 5.6), (x + 2.6, y - 2), (x + 3.4, y - 3), (x + 4.4, y + 1.4), (x + 2.8, y + 4.4), (x, y + 5.2), (x - 2.8, y + 4.4), (x - 4.4, y + 1.4), (x - 2.6, y - 1.4)], BLANCO)
    l.forma([(x, y - 0.6), (x + 2, y + 2.4), (x + 0.9, y + 4.2), (x - 0.9, y + 4.2), (x - 2, y + 2.4)], (222, 96, 70))


def i_ojo(l, x, y):
    """El ojo de ender."""
    l.disco(x, y, 5, BLANCO)
    l.disco(x, y, 3.6, (70, 150, 130))
    l.forma([(x, y - 3), (x + 1.3, y), (x, y + 3), (x - 1.3, y)], (18, 40, 44))


PROGRESOS = "Supervivencia", "El Nether", "El End", "Aventura", "Granja"


def renglones(cuales):
    """Cinco renglones con sitio para un objeto, un detalle, una cuenta y una barra. Sin nombre, lo escribe el juego."""
    l = Lienzo(4, 34, 168, 92)
    for y, nombre in zip(FILAS, cuales):
        l.caja(5, y + 0.8, 166, 16.6, 6, (10, 16, 32))
        l.caja(5, y, 166, 16.6, 6, CARTA2)
        l.caja(5.8, y + 0.8, 164.4, 15, 5.2, CARTA)
        l.texto(nombre, 28, y + 7.3, 6.4, BLANCO)
        l.trazo([(163.6, y + 5.6), (166.2, y + 8.3), (163.6, y + 11)], 1.1, SUAVE)
    return l.lista()


def barra(ancho, alto, n):
    """De 0 a 20 partes. Con algo hecho, siempre se ve."""
    l = Lienzo(0, 0, ancho, alto)
    l.caja(0, 0, ancho, alto, alto / 2, BARRA_VACIA)
    if n:
        l.caja(0, 0, max(alto, ancho * n / 20), alto, alto / 2, VERDE if n == 20 else ORO)
    return l.lista()


def aviso():
    """Detrás del nombre: hay algo que recoger."""
    l = Lienzo(0, 0, 8, 8)
    l.disco(4, 4, 3.6, CARTA)
    l.disco(4, 4, 2.8, (255, 92, 92))
    l.caja(3.5, 2.2, 1, 2.2, 0.4, BLANCO)
    l.disco(4, 5.5, 0.6, BLANCO)
    return l.lista()


def logro(hecho, elegido):
    """La casilla de un progreso: encima va su objeto."""
    l = Lienzo(0, 0, 18, 18)
    l.caja(0.5, 0.5, 17, 17, 3.6, LUZ if elegido else VERDE if hecho else LINEA)
    l.caja(1.2, 1.2, 15.6, 15.6, 2.9, ((62, 124, 124) if hecho else (98, 118, 172)) if elegido else (34, 66, 74) if hecho else CARTA)
    return l.lista()


def inicio():
    l = Lienzo(4, 34, 168, 92)
    for y, nombre in zip(FILAS, ("Títulos", "Gorros", "Auras", "Entradas", "Estatuas")):
        l.caja(5, y + 0.8, 166, 16.6, 6, (10, 16, 32))
        l.caja(5, y, 166, 16.6, 6, CARTA2)
        l.caja(5.8, y + 0.8, 164.4, 15, 5.2, CARTA)
        l.texto(nombre, 28, y + 10.9, 7.4, BLANCO)
        l.trazo([(163.6, y + 5.6), (166.2, y + 8.3), (163.6, y + 11)], 1.1, SUAVE)
    # Después del velo, que aclararía sus azules: la figura de cada apartado, la misma que lleva por dentro.
    f = Lienzo(4, 34, 168, 92)
    for y, cual in zip(FILAS, ("titulos", "gorros", "auras", "entradas", "estatuas")):
        f.pegar(ICONOS[cual]().revelar(round(15.4 * E * SS)), 8.6, y + 0.6)
    return Image.alpha_composite(velo(l.lista()), f.lista())


def disco():
    """Detrás de la foto, en blanco: el juego lo tiñe del color de su rareza."""
    l = Lienzo(*VISTA)
    l.disco(VISTA[0] + 26, VISTA[1] + 22, 19.4, BLANCO)
    return l.lista()


def marco(ancho, alto, estado):
    l = Lienzo(0, 0, ancho, alto)
    borde, fondo = ESTADOS[estado]
    l.caja(0.6, 0.9, ancho - 1.2, alto - 1.2, 6, borde)  # las esquinas, como las del contorno del modpack
    l.caja(1.4, 1.7, ancho - 2.8, alto - 2.8, 5.2, fondo)
    if estado > 3:
        l.disco(ancho - 3.9, 4.3, 2.9, VERDE)
        l.trazo([(ancho - 5.2, 4.4), (ancho - 4.2, 5.4), (ancho - 2.5, 3.4)], 0.8, BLANCO)
    return l.lista()


#: Lo que mide cada pestaña según cuántas haya.
PESTANA = {2: 83, 3: 55}


def pestana(ancho, elegida):
    """Como las de las tiendas (puesto.pestanas): la elegida, dorada. Las otras, en gris: el servidor las tiñe del color del menú (Pie.claro)."""
    l = Lienzo(0, 0, ancho, 18)
    if elegida:
        l.caja(0.6, 3.8, ancho - 1.2, 12.4, 6, (150, 88, 20))
        l.caja(0.6, 2.8, ancho - 1.2, 12.4, 6, tono(CLARO, ORO2, 1, 17))
        return l.lista()
    l.caja(0.6, 2.8, ancho - 1.2, 12.4, 6, (225, 225, 225))
    l.caja(1.3, 3.5, ancho - 2.6, 11, 5.3, tono((132, 132, 132), (92, 92, 92), 4, 15))
    return l.lista()


def bocadillo():
    """El fondo de un mensaje del chat: el título y el nombre los escribe el juego."""
    l = Lienzo(*VISTA)
    x, y = VISTA[:2]
    l.caja(x + 1.2, y + 1.6, 50, 17.4, 4.4, (10, 14, 28))
    l.forma([(x + 21, y + 18), (x + 26, y + 23), (x + 29, y + 18)], (10, 14, 28))
    f = Foto(20 * G, 40, -99, math.radians(-24), math.radians(-7))
    calvo(f)
    im = recorte(f.revelar())
    k = 20 * G / im.height
    im = im.resize((round(im.width * k), 20 * G), Image.Resampling.LANCZOS)
    l.im.alpha_composite(im, (26 * G - im.width // 2, l.im.height - im.height))
    return l.lista()


def recorte(im):
    return im.crop(im.getbbox())


def encajar(im, ancho, alto, abajo=False):
    """A ese tamaño como mucho, centrado; abajo, apoyado en el borde."""
    im = recorte(im)
    k = min(ancho * E / im.width, alto * E / im.height)
    im = im.resize((max(1, round(im.width * k)), max(1, round(im.height * k))), Image.Resampling.LANCZOS)
    hoja = Image.new("RGBA", (ancho * E, alto * E))
    hoja.alpha_composite(im, ((hoja.width - im.width) // 2, hoja.height - im.height if abajo else (hoja.height - im.height) // 2))
    return hoja


def retrato(cual, cuerpo=False):
    """Un calvo con eso puesto."""
    f = Foto(1000, 64, -99, math.radians(-24), math.radians(-7))
    if cuerpo:
        f = Foto(1000, 90, -99, math.radians(-24), math.radians(-7))
        f.modelo(cual[0], np.array((0, -30.6, 0)) - 8)
        calvo(f, cual[1], True)
    elif cual.startswith("obra/"):
        calvo(f, cual)
    else:
        calvo(f)
        f.modelo(cual, np.zeros(3) - 8)
    return f.revelar()


def solo(cual):
    """Eso, sin nadie debajo: en pequeño se distingue mejor."""
    f = Foto(700, 56, -99, math.radians(-24), math.radians(-14))
    f.modelo(cual, np.zeros(3) - 8)
    return f.revelar()


def aura(clave, ancho, alto):
    """En pequeño, su icono; en la ficha, la foto de quien la lleva."""
    if alto > 24:
        return auras.foto(clave, ancho * E, alto * E)
    hoja = Image.new("RGBA", (ancho * E, alto * E))
    lado = alto * E
    hoja.alpha_composite(auras.icono(clave, lado), ((hoja.width - lado) // 2, (hoja.height - lado) // 2))
    return hoja


def titulo_chico():
    l = Lienzo(0, 0, 14, 14)
    i_titulo(l, 7, 7)
    return l.lista()


def dibujar(que):
    """Lo grande y lo pequeño de cada pieza. @param que su clave y de qué clase es"""
    clase, clave, cual = que
    an, al = VISTA[2:]
    if clase == "gorro":
        return encajar(retrato(cual), an - 3, al, True), encajar(solo(cual), 14, 14), encajar(solo(cual), 32, 24)
    if clase == "figura":
        return encajar(retrato(cual, True), an - 3, al, True), encajar(retrato(cual, True), 14, 14), encajar(retrato(cual, True), 32, 24)
    if clase == "miniatura":
        im = foto(cual[0], an - 3, al, -24, -12, 60, *cual[1:])
        return encajar(im, an - 3, al, True), encajar(im, 14, 14), encajar(im, 32, 24)
    if clase == "entrada":
        im = foto(f"entrada/{clave}", an - 3, al, -24, -12)
        return encajar(im, an - 3, al), None, encajar(im, 32, 24)
    return aura(clave, an - 3, al), None, aura(clave, 32, 24)


class Hoja:
    """Dibujos del mismo tamaño en un solo archivo, que se pueden poner en varias alturas. El sitio a lo ancho lo pone el juego (Lamina.en)."""

    def __init__(self, nombre, dibujos, alturas, letras, prov, por_fila=16):
        w, h = dibujos[0].size
        if w > 256:
            # Una letra mide como mucho 256 píxeles: lo más ancho va en trozos.
            self.letras = [[suelta(d.copy(), y, letras, prov, f"coleccion_{nombre}_{i}_{y}") for i, d in enumerate(dibujos)] for y in alturas]
            return
        filas = math.ceil(len(dibujos) / por_fila)
        hoja = Image.new("RGBA", (w * min(por_fila, len(dibujos)), h * filas))
        for i, d in enumerate(dibujos):
            d = d.copy()
            # El juego mide cada letra hasta su último píxel visible: así miden todas lo mismo.
            if d.getpixel((w - 1, 0))[3] == 0:
                d.putpixel((w - 1, 0), (0, 0, 0, 1))
            hoja.paste(d, (i % por_fila * w, i // por_fila * h))
        archivo = f"coleccion_{nombre}.png"
        hoja.save(RES / "textures/font" / archivo, optimize=True)
        self.letras = []
        for y in alturas:
            suyas = [chr(next(letras)) for _ in dibujos]
            relleno = suyas + ["\0"] * (-len(suyas) % por_fila if filas > 1 else 0)
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/{archivo}", "height": h // E, "ascent": TITULO[1] - y, "chars": ["".join(relleno[k:k + por_fila]) for k in range(0, len(relleno), por_fila)]})
            self.letras.append(suyas)


def solo_auras():
    """Solo los dibujos de las auras, en las hojas que ya hay: si no cambian cuántas son ni su orden, basta con esto y tarda un segundo."""
    for nombre, n in (("vista", 0), ("mediano", 2)):
        ruta = RES / f"textures/font/coleccion_{nombre}.png"
        hoja = Image.open(ruta).convert("RGBA")
        letras = json.loads((DATOS / "menu_coleccion.json").read_text())["vistas" if n == 0 else "medianos"]
        primera = min(ord(v[0]) for v in letras.values())
        for clave in auras.ICONOS:
            d = dibujar(("aura", clave, None))[n]
            if d.getpixel((d.width - 1, 0))[3] == 0:
                d.putpixel((d.width - 1, 0), (0, 0, 0, 1))
            i = ord(letras[clave][0]) - primera
            hoja.paste(d, (i % 8 * d.width, i // 8 * d.height))
        hoja.save(ruta, optimize=True)


def bajar(prov, letras, medianos, cuanto):
    """Las mismas fotos medianas, más abajo: centradas en las tarjetas que llevan el nombre al lado."""
    nuevas = {}
    for p in [p for p in prov if p.get("file", "").endswith("font/coleccion_mediano.png")]:
        filas = ["".join(c if c == "\0" else nuevas.setdefault(c, chr(next(letras))) for c in fila) for fila in p["chars"]]
        prov.append(p | {"ascent": p["ascent"] - cuanto, "chars": filas})
    return {clave: [nuevas[c] for c in suyas] for clave, suyas in medianos.items()}


#: Las figuras de los títulos tienen sus propias hojas y sus propias letras: así se rehacen sin las demás.
EMBLEMAS = RES / "textures/gui/emblema"


def emblemas(prov, trozos):
    """La de cada título, en los tres tamaños que usa el menú."""
    for viejo in (RES / "textures/font").glob("coleccion_emblema_*.png"):
        viejo.unlink()
    prov[:] = [p for p in prov if "font/coleccion_emblema_" not in p.get("file", "")]
    claves = sorted(x.stem for x in EMBLEMAS.glob("*.png"))
    letras = iter(range(0xF000, 0xF400))

    def hoja(nombre, ancho, alto, lado, alturas, por_fila=8):
        hechos = []
        for c in claves:
            im = Image.open(EMBLEMAS / f"{c}.png").convert("RGBA").resize((lado * E, lado * E), Image.Resampling.LANCZOS)
            d = Image.new("RGBA", (ancho * E, alto * E))
            d.alpha_composite(im, ((d.width - im.width) // 2, (d.height - im.height) // 2))
            hechos.append(d)
        filas = Hoja(f"emblema_{nombre}", hechos, alturas, letras, prov, por_fila).letras
        return {f"titulo/{c}": [f[i] for f in filas] for i, c in enumerate(claves)}

    trozos["vistas"] |= {c: v[0] for c, v in hoja("vista", VISTA[2] - 3, VISTA[3], 42, (VISTA[1],)).items()}
    trozos["iconos"] |= hoja("icono", 14, 14, 14, [y + 2 for y in CHICAS])
    trozos["medianos"] |= hoja("mediano", 32, 24, 24, [y + 3 for y in GRANDES])
    trozos["centrados"] |= hoja("centrado", 32, 24, 28, [y + 6 for y in GRANDES])


def clasica():
    """La foto de la entrada de serie, como las demás de su lámina. Solo la enseña la ventana del modpack: en el menú del cofre no está."""
    an, al = VISTA[2:]
    carpeta = RES / "textures/gui/coleccion"
    carpeta.mkdir(exist_ok=True)
    encajar(foto("entrada/arco", an - 3, al, -24, -12), an - 3, al).save(carpeta / "arco.png", optimize=True)
    (carpeta / "arco.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}\n')


def solo_titulos():
    menu, fuente = DATOS / "menu_coleccion.json", RES / "font/coleccion_menu.json"
    trozos, prov = json.loads(menu.read_text()), json.loads(fuente.read_text())["providers"]
    emblemas(prov, trozos)
    fuente.write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    menu.write_text(json.dumps(trozos) + "\n")


def main():
    if "--auras" in sys.argv:
        solo_auras()
        return
    if "--titulos" in sys.argv:
        solo_titulos()
        return
    if "--clasica" in sys.argv:
        clasica()
        return
    for viejo in (RES / "textures/font").glob("coleccion_*.png"):
        viejo.unlink()
    letras = iter(range(0xE800, 0xF000))
    prov = [{"type": "space", "advances": ESPACIOS}]
    trozos = {n: piezas(im, x, y, letras, prov, f"coleccion_{n}") for n, im, x, y in (("inicio", inicio(), 4, 34), ("progresos", velo(renglones(PROGRESOS)), 4, 34), ("semana", velo(renglones([""] * 5)), 4, 34))}
    que = [("gorro", f"gorro_{n}", f"gorro_{n}") for n in GORROS] + [("gorro", f"vecinos/{n}", f"vecinos/{n}") for n in VECINOS] + [("gorro", n, n) for n in ("obra/corona_creeper", "gorro_lata_naranja", "gorro_lata_azul", *re.findall(r'"modelo": "(gorro_\w+)"', (DATOS / "fiestas.json").read_text(encoding="utf-8")))]
    for clave, (_, *cabeza, figura, miniatura) in OBRAS.items():
        que += [("gorro", c[0], c[0]) for c in cabeza] + [("figura", f"{clave}/figura", figura), ("miniatura", f"{clave}/miniatura", miniatura)]
    que += [("miniatura", f"trofeo/{n}", (f"trofeo/{n}",)) for n in ("arana", "jabali", "tortuga")]
    que += [("miniatura", n, (n,)) for n in ("arma/petardazo", "arma/manto", "arma/mechita", "asalto/trono")]
    grandes = [("entrada", n, None) for n in ENTRADAS] + [("aura", n, None) for n in auras.ICONOS]
    # De una en una: las esculturas grandes gastan más de 6 GB de memoria cada una.
    hechos = [dibujar(q) for q in que + grandes]
    vistas = Hoja("vista", [h[0] for h in hechos], (VISTA[1],), letras, prov, 8).letras[0]
    chicos = Hoja("icono", [titulo_chico(), *(h[1] for h in hechos[:len(que)])], [y + 2 for y in CHICAS], letras, prov).letras
    medianos = Hoja("mediano", [h[2] for h in hechos], [y + 3 for y in GRANDES], letras, prov, 8).letras
    trozos["vistas"] = {q[1]: v for q, v in zip(que + grandes, vistas)}
    trozos["iconos"] = {clave: [fila[i] for fila in chicos] for i, clave in enumerate(["titulo", *(q[1] for q in que)])}
    trozos["medianos"] = {q[1]: [fila[i] for fila in medianos] for i, q in enumerate(que + grandes)}
    hueco = Image.new("RGBA", (32 * E, 24 * E))
    hueco.alpha_composite(titulo_chico().resize((24 * E, 24 * E), Image.Resampling.LANCZOS), (4 * E, 0))
    trozos["titulos"] = [x[0] for x in Hoja("titulo", [hueco], [y + 3 for y in GRANDES], letras, prov).letras]
    trozos["disco"] = Hoja("disco", [disco()], (VISTA[1],), letras, prov).letras[0][0]
    trozos["bocadillo"] = Hoja("bocadillo", [bocadillo()], (VISTA[1],), letras, prov).letras[0][0]
    for nombre, ancho, alto, alturas in (("chico", 36, 18, CHICAS), ("ficha", 54, 18, CHICAS), ("doble", 83, 18, CHICAS), ("grande", 54, 36, GRANDES)):
        trozos[f"marco_{nombre}"] = Hoja(f"marco_{nombre}", [velo(marco(ancho, alto, n)) for n in range(6)], alturas, letras, prov, 6).letras
    trozos["pestanas"] = {str(n): Hoja(f"pestana{n}", [pestana(PESTANA[n], q) for q in (False, True)], (PESTANAS,), letras, prov).letras[0] for n in (2, 3)}
    trozos["barras"] = Hoja("barra", [barra(36, 3, n) for n in range(21)], [round(y + 10.8) for y in FILAS], letras, prov, 11).letras
    # Una letra del juego mide como mucho 256 píxeles: la barra larga va en cuatro trozos.
    enteras = [barra(152, 5, n) for n in range(21)]
    cuartos = Hoja("barra_total", [b.crop((38 * k * E, 0, 38 * (k + 1) * E, b.height)) for k in range(4) for b in enteras], (170,), letras, prov, 6).letras[0]
    trozos["barra"] = [[cuartos[21 * k + n] for k in range(4)] for n in range(21)]
    trozos["avisos"] = [x[0] for x in Hoja("aviso", [velo(aviso())], [round(y + 0.8) for y in FILAS], letras, prov).letras]
    trozos["logros"] = Hoja("logro", [velo(logro(h, e)) for h in (False, True) for e in (False, True)], (35, 53, 71, 89, 107), letras, prov).letras
    trozos["marco_cuatro"] = Hoja("marco_cuatro", [velo(marco(83, 36, n)) for n in range(6)], GRANDES, letras, prov, 3).letras
    trozos["centrados"] = bajar(prov, letras, trozos["medianos"], 3)
    emblemas(prov, trozos)
    clasica()
    fuentes = RES / "font"
    (fuentes / "coleccion_menu.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    medidas = {}
    for nombre, tam, y in (
        *((f"fila{i}", 6.2, y + 10.7) for i, y in enumerate(FILAS)), *((f"renglon{i}", 6.4, y + 7.3) for i, y in enumerate(FILAS)), *((f"detalle{i}", 5.4, y + 13.1) for i, y in enumerate(FILAS)), *((f"cuenta{i}", 5.8, y + 7.4) for i, y in enumerate(FILAS)), *((f"ficha{i}", 6.2, y + 11.4) for i, y in enumerate(CHICAS)), *((f"ancha{i}", 7.4, y + 11.8) for i, y in enumerate(CHICAS)), *((f"doble{i}_{k}", 5.4, y + 7.8 + 6.2 * k) for i, y in enumerate(CHICAS) for k in range(2)), ("pestana", 5.8, PESTANAS + 11.6), ("pestana_chica", 5, PESTANAS + 11.3),
        # Los nombres de las piezas grandes, y los que solo caben con una letra menor.
        *((f"nombre_{n}{i}", tam, y + dy) for i, y in enumerate(GRANDES) for n, tam, dy in (("grande", 5.8, 32.8), ("chico", 5, 32.5))),
        # Cuatro piezas: el nombre, al lado de la foto, en un renglón o en dos.
        *((f"cuatro{i}_{k}", 6.8, y + b) for i, y in enumerate(GRANDES) for k, b in enumerate((20.4, 16.2, 24.6))),
        # La ficha: la pieza elegida y, en las listas, cuánto se lleva de todo.
        ("nombre", 8.6, 151.6), ("nombre_mediano", 7.4, 151.3), ("nombre_menudo", 6.4, 151), *((f"que{i}", 6.2, 160.4 + 7.2 * i) for i in range(3)), ("pie", 6.6, 187.4), ("bocadillo0", 6, VISTA[1] + 9), ("bocadillo0_chico", 5.4, VISTA[1] + 9), ("bocadillo1", 5.4, VISTA[1] + 16),
        ("suma", 8.6, 152), ("suma0", 6.2, 162), ("suma1", 6.6, 185.6),
    ):
        (fuentes / f"coleccion_{nombre}.json").write_text(json.dumps({"providers": [
            {"type": "space", "advances": ESPACIOS | {chr(0xE120 + k): k / FINO for k in range(1, FINO)}},
            {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": tam, "oversample": FINO, "shift": [0, round(y - TITULO[1], 2)]},
        ]}, indent=1) + "\n")
        f = ImageFont.truetype(str(RAIZ / "herramientas/letras/fredoka.ttf"), round(tam * FINO), layout_engine=ImageFont.Layout.BASIC)
        medidas[str(float(tam))] = {c: round(f.getlength(c)) for c in LETRAS}
    (DATOS / "menu_coleccion.json").write_text(json.dumps(trozos | {"medidas": medidas}) + "\n")


if __name__ == "__main__":
    main()
