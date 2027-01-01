#!/usr/bin/env python3
"""Las ventanas que mandan los mods del servidor con dibujo propio (olla, estanterías, buzón, cubo de basura y mesa de carpintería), para quien entra sin el modpack. Las pone VentanasDeMods.java.

  python3 herramientas/generar_ventanas_mods.py [ver.png]

Con el modpack las dibuja cliente/Estacion.java. Aquí se copia su aspecto: los colores de Tinte.java (tintes.py), las piezas de generar_recipientes.py y las figuras de generar_figuras_ventanas.py.
Las casillas están donde las pone cada mod: si uno cambia de sitio las suyas, cambiarlas aquí. Los botones y las flechas son objetos del mod, y sus dibujos se guardan en resourcepacks/servidor/data para sustituir a los suyos.
"""
import json
import sys
from functools import cache

import numpy as np
from PIL import Image, ImageChops, ImageDraw

from generar_menu_calvomatica import escritura
from generar_menu_ivy import BLANCO, E, ESPACIOS, ORO2, RAIZ, RES, SS, TITULO, Lienzo, letra, piezas, tono
from tintes import mezcla, tinte as tema

SERVIDOR = RAIZ / "mod/src/main/resources/resourcepacks/servidor/data"
DIBUJOS = RES / "textures/gui"
#: Píxeles del lienzo por punto de la interfaz.
K = E * SS
#: El marco: dónde empieza, lo que mide de ancho y cuánto baja de la última fila. Y la cabecera, por encima del cofre; la de la mesa de carpintería, que ocupa toda la pantalla de alto, es más baja y no lleva frase.
X, ANCHO, PIE = -4, 184, 11
ALTA, BAJA = (-19, 26), (-4, 18)
#: Dónde empiezan el nombre y la frase: lo mismo que se corre en VentanasDeMods.java.
LETRAS = 32
#: Los dorados de cliente/Recipiente.java.
ORO, ORO_BAJO, NEGRO = (0xFF, 0xD2, 0x62), (0xF2, 0xAE, 0x38), (0, 0, 0)


def tinte(rampa, gris):
    """El color que le toca a ese gris en una rampa de generar_contenedores.py."""
    return tuple(round(float(np.interp(gris, [g for g, _ in rampa], [c[k] for _, c in rampa]))) for k in range(3))


def columna(c):
    return 8 + 18 * c


def fila(f):
    return 18 + 18 * f


@cache
def dibujo(cual, w, h):
    """Un dibujo del juego, a ese tamaño en puntos."""
    im = Image.open(DIBUJOS / f"{cual}.png").convert("RGBA")
    return im.resize((round(w * K), round(h * K)), Image.Resampling.NEAREST if "casilla_" in cual or "filo_" in cual else Image.Resampling.LANCZOS)


def tenido(im, color, alfa=255):
    """Lo blanco, de ese color; con menos opacidad."""
    capas = [c.point(lambda v, q=q: v * q // 255) for c, q in zip(im.split(), (*color, alfa))]
    return Image.merge("RGBA", capas)


def imagen(l, cual, x, y, w, h, color=(255, 255, 255), alfa=255):
    l.pegar(tenido(dibujo(cual, w, h), color, alfa), x, y)


def claro(color, alfa):
    return (*color, alfa)


def baja(alfa, y0, y1):
    """Una sombra que se va perdiendo hacia abajo."""
    return lambda y: (0, 0, 0, round(alfa * min(1, max(0, (y1 - y) / (y1 - y0)))))


def casilla(l, x, y, fondo=None, filo=None, alfa=168):
    """La de 18 × 18 de todas las ventanas, para un objeto en ese punto. El filo, como en cliente/Recipiente.java: más fuerte arriba, que es más claro."""
    imagen(l, f"recipiente/casilla_{E}", x - 1, y - 1, 18, 18, fondo or l.tema["casilla"])
    imagen(l, f"recipiente/filo_{E}", x - 1, y - 1, 18, 18, filo or l.tema["contorno"], alfa)


def cuadricula(l, c, f, w, h):
    for i in range(w * h):
        casilla(l, columna(c + i % w), fila(f + i // w))


def ventana(filas, color, figura, largo, frase=None, cabecera=ALTA, rotulada=True):
    """El marco de un cofre de tantas filas: la cabecera con su figura y su frase, lo de la ventana y «Tu inventario». En largo, el nombre más largo que puede llevar."""
    t = tema(color)
    y, alta = cabecera
    mio = 31 + 18 * filas
    abajo = mio + 75 + PIE
    l = Lienzo(X - 3, y - 3, ANCHO + 6, abajo - y + 8)
    l.tema = t
    l.caja(X - 1.5, y + 2, ANCHO + 3, abajo - y + 2, 9, (0, 0, 0, 102))
    l.caja(X - 1, y - 1, ANCHO + 2, abajo - y + 2, 8, tono(t["filo"], mezcla(0.45, t["filo"], t["pie2"]), y, abajo))
    l.caja(X, y, ANCHO, abajo - y, 7, tono(t["pie"], t["pie2"], y, abajo))
    bajo = y + alta
    corte = mio - (11.5 if rotulada else 5)
    l.caja(X, bajo, ANCHO, corte - bajo, 0, tono(t["cuerpo"], t["cuerpo2"], bajo, corte))
    l.caja(X, corte, ANCHO, 0.5, 0, claro(t["filo"], 150))
    l.caja(X, corte + 0.5, ANCHO, 4, 0, baja(48, corte, corte + 4.5))
    encabezar(l, y, alta, figura, largo, frase)
    if rotulada:
        l.texto("Tu inventario", columna(0), mio - 3.4, 6.5, t["rotulo"])
    for f in range(4):
        for c in range(9):
            casilla(l, columna(c), mio + 18 * f + (4 if f == 3 else 0), alfa=96)
    return l


def encabezar(l, y, h, figura, largo, frase):
    """La cabecera: su color de izquierda a derecha, el paisaje donde acaban las letras y la figura. El nombre lo escribe el juego encima."""
    t = l.tema
    forma = Image.new("L", l.im.size)
    d = ImageDraw.Draw(forma)
    a, b = l._p(X, y), l._p(X + ANCHO, y + h)
    d.rounded_rectangle((*a, b[0] - 1, b[1] + 7 * K), 7 * K, fill=255)
    d.rectangle((0, b[1], l.im.width, l.im.height), fill=0)
    u = np.clip((np.arange(l.im.width) / K + l.x - X) / ANCHO, 0, 1)
    colores = np.array(t["cabecera"]) * (1 - u[:, None]) + np.array(t["cabecera2"]) * u[:, None]
    relleno = Image.fromarray(np.repeat(colores.round().astype("uint8")[None], l.im.height, 0), "RGB").convert("RGBA")
    relleno.putalpha(forma)
    l.im.alpha_composite(relleno)
    # El paisaje, que aparece poco a poco para no cruzarse con las letras.
    desde = max(X + ANCHO - 90, LETRAS + 3 + max(letra(t_).getlength(q) for t_, q in ((10.5, largo), (6.5, frase or ""))) / K)
    if X + ANCHO - desde > 45:
        capa = Image.new("RGBA", l.im.size)
        capa.paste(dibujo(f"escena/{t['escena']}_c", 210, 26), tuple(round(v) for v in l._p(X + ANCHO - 180, y + h - 26)))
        rampa = np.clip((np.arange(l.im.width) / K + l.x - desde) / 45, 0, 1) * 0.55
        alfa = np.asarray(capa.getchannel("A")) * rampa[None] * (np.asarray(forma) / 255)
        capa.putalpha(Image.fromarray(alfa.round().astype("uint8")))
        l.im.alpha_composite(capa)
    l.caja(X + 7, y + 0.5, ANCHO - 14, 0.5, 0, (255, 255, 255, 64))
    l.caja(X, y + h, ANCHO, 5, 0, baja(70, y + h, y + h + 5))
    l.caja(X, y + h - 0.5, ANCHO, 0.75, 0, t["filo"])
    lado = 22 if h > 20 else 16
    imagen(l, "escena/brillo", X + 10 - lado / 2, y + h / 2 - lado, 2 * lado, 2 * lado, t["barra"], 70)
    imagen(l, f"recipiente/figura/{figura}", X + 10, y + (h - lado) / 2, lado, lado)
    if frase:
        l.texto(frase, LETRAS, y + 20.5, 6.5, t["acompana"])


def nombre(l, t, x, y, ancla="ms"):
    """El nombre de una casilla."""
    l.texto(t, x, y, 6.5, l.tema["rotulo"], ancla)


def flecha(l, x, y, w, h, cual="flecha"):
    """La de todas las ventanas, con (x, y) en el centro: hueca, porque la de la olla se llena de dorado. Las pequeñas, que solo señalan, son macizas."""
    imagen(l, f"recipiente/{cual}", x - w / 2, y - h / 2 + 0.75, w, h, NEGRO, 80)
    if cual == "flecha" and w > 15:
        imagen(l, f"recipiente/{cual}", x - w / 2, y - h / 2, w, h, mezcla(0.30, l.tema["pie2"], NEGRO))
        cual = "flecha_hueco"
    imagen(l, f"recipiente/{cual}", x - w / 2, y - h / 2, w, h, l.tema["contorno"], 255 if cual == "flecha_hueco" else 225)


def resultado(l, x, y, lado):
    """Lo que hay que recoger: más grande y con el borde de oro, con (x, y) en el centro."""
    t = l.tema
    a, b = x - lado / 2, y - lado / 2
    l.caja(a, b + 1, lado, lado, 4, (0, 0, 0, 80))
    l.caja(a, b, lado, lado, 4, tono(ORO, ORO_BAJO, b, b + lado))
    l.caja(a + 1.25, b + 1.25, lado - 2.5, lado - 2.5, 3, tono(mezcla(0.22, t["casilla"], NEGRO), t["casilla"], b, b + lado))


def olla():
    """Los ingredientes, dentro de la olla y sobre el fuego; lo que sale, a la derecha, y debajo, el cuenco con el que se sirve."""
    l = ventana(3, "BRONCE", "olla", "Olla", "Necesita fuego debajo y un cuenco")
    nombre(l, "Ingredientes", 53, 14.2)
    hierro, hierro2, canto = (104, 112, 146), (66, 72, 104), (150, 160, 196)
    imagen(l, "escena/brillo", 23, 46, 60, 34, NEGRO, 90)
    for x in (18.5, 80.5):
        l.caja(x, 24, 7, 9, 2.4, hierro2)
        l.caja(x + 1.7, 25.7, 3.6, 5.6, 1.2, l.tema["cuerpo"])
    l.caja(22.5, 18, 61, 39.5, 8, tono(hierro, hierro2, 18, 57))
    l.caja(21, 16, 64, 5, 2, tono(canto, hierro, 16, 21))
    l.caja(25.3, 17.2, 55.4, 36.8, 3.4, mezcla(0.35, hierro2, NEGRO))
    cuadricula(l, 1, 0, 3, 2)
    imagen(l, "recipiente/llama_hueco", 45, 56.5, 14, 14, l.tema["contorno"], 215)
    flecha(l, 97.5, 26, 21, 14)
    nombre(l, "Cocinado", 124, 14.2)
    casilla(l, columna(6), fila(0))
    flecha(l, 124, 41, 9.3, 7, "flecha_abajo")
    nombre(l, "Cuenco", 94, 64.4, "rs")
    casilla(l, columna(5), fila(2))
    imagen(l, "recipiente/cuenco", columna(5), fila(2), 16, 16, BLANCO, 150)
    flecha(l, 122.3, 62, 11, 7.4)
    resultado(l, 142, 61.6, 22)
    nombre(l, "Plato", 156.5, 64.4, "ls")
    return l


def tabla(l, y):
    """La balda de madera de debajo de tres casillas."""
    l.caja(54, y + 1.6, 68, 4.4, 1.5, (0, 0, 0, 70))
    l.caja(54, y, 68, 4, 1.2, tono((0xC9, 0x8F, 0x55), (0x93, 0x60, 0x2F), y, y + 4))
    l.caja(54.5, y + 0.25, 67, 0.7, 0.3, (255, 227, 184, 128))


def balda(filas):
    l = ventana(filas, "AZUL", "estanteria", "Balda de roble oscuro", f"Tiene {3 * filas} huecos", rotulada=False)
    cuadricula(l, 3, 0, 3, filas)
    tabla(l, fila(filas))
    return l


def correo():
    """Lo que se ha dejado en el buzón de una persona."""
    l = ventana(2, "CARTON", "buzon", "Buzón de una persona cualquiera", "Tiene 6 huecos", rotulada=False)
    cuadricula(l, 3, 0, 3, 2)
    return l


def buzon():
    """La lista de quienes han dejado algo: no es un sitio en el que guardar, y por eso va sin casillas."""
    l = ventana(4, "CARTON", "buzon", "Buzón de roble oscuro", "Elige una persona para ver sus envíos")
    hueco(l, 6.5, 16.5, 163, 55, 4)
    return l


def cubo():
    l = ventana(4, "AZUL", "papelera", "Cubo de basura", "Al llenarse, la fila roja se borra para siempre")
    l.caja(5, 15, 166, 22, 4.5, (0xFF, 0x9A, 0xA6))
    l.caja(5.5, 15.5, 165, 21, 4, tono((0x9A, 0x3E, 0x4D), (0x7E, 0x2D, 0x3C), 15.5, 36.5))
    for c in range(9):
        casilla(l, columna(c), fila(0), (0xB9, 0x71, 0x7C), (0xFF, 0xD5, 0xDA), 144)
    cuadricula(l, 0, 1, 9, 3)
    return l


def carpinteria():
    l = ventana(6, "ACERO", "carpinteria", "Mesa de carpintería", cabecera=BAJA)
    t = l.tema
    # Se siguen viendo detrás de lo que se coloca: por eso son tan tenues.
    silueta = claro(BLANCO, 72)
    nombre(l, "Madera, clavos", 34, 24.4)
    nombre(l, "y adorno", 34, 31.8)
    cuadricula(l, 0, 1, 3, 1)
    y = fila(1) + 8
    for k in range(3):
        l.caja(columna(0) + 2.6, y - 5 + 3.6 * k, 10.8, 2.8, 0.8, silueta)
    for k, d in ((-2.6, 0.8), (2.4, -0.8)):
        a = columna(1) + 8 + k
        l.forma([(a - 2.2, y - 4.4 + d), (a + 2.2, y - 4.4 + d), (a + 2.2, y - 3 + d), (a + 0.7, y - 3 + d), (a + 0.5, y + 2.8 + d), (a, y + 4.6 + d), (a - 0.5, y + 2.8 + d), (a - 0.7, y - 3 + d), (a - 2.2, y - 3 + d)], silueta)
    a = columna(2) + 8
    l.forma([(a - 3, y - 3.4), (a + 3, y - 3.4), (a + 5, y + 3.4), (a - 5, y + 3.4)], silueta)
    flecha(l, 34, 64, 16, 12, "flecha_abajo")
    nombre(l, "Mueble", 34, 82)
    resultado(l, 34, 98, 25)
    hueco(l, 77, 15, 76, 112, 3.2)
    cuadricula(l, 4, 0, 4, 6)
    # La barra: arriba y abajo, sus dos botones.
    x = columna(8) + 8
    for f, s in ((0, -1), (5, 1)):
        y = fila(f) + 8
        boton(l, x - 7, y - 7, 14, 14, 3.4, t)
        l.trazo([(x - 3.2, y - 1.6 * s), (x, y + 1.6 * s), (x + 3.2, y - 1.6 * s)], 1.6, BLANCO)
    hueco(l, x - 4.5, 35.4, 9, 73.2, 3.4)
    return l


def hueco(l, x, y, w, h, r):
    """Una lista o una barra hundidas."""
    t = l.tema
    l.caja(x, y, w, h, r, claro(t["contorno"], 120))
    l.caja(x + 0.5, y + 0.5, w - 1, h - 1, r - 0.5, tono(mezcla(0.10, t["pie2"], NEGRO), t["pie"], y, y + h))


def boton(l, x, y, w, h, r, t):
    l.caja(x, y + 0.9, w, h, r, (0, 0, 0, 90))
    l.caja(x, y, w, h, r, tono(t["filo"], t["boton2"], y, y + h))
    l.caja(x + 0.7, y + 0.7, w - 1.4, h - 1.4, r - 0.7, tono(t["boton"], t["boton2"], y, y + h))


def elegido():
    """El mueble elegido en la mesa de carpintería."""
    l = Lienzo(0, 0, 20, 20)
    l.caja(0.6, 0.6, 18.8, 18.8, 4, ORO2)
    l.caja(1.9, 1.9, 16.2, 16.2, 2.8, (112, 84, 40))
    return l.lista()


def tirador(vale):
    t = tema("ACERO")
    l = Lienzo(0, 0, 8, 15)
    l.caja(0.5, 0, 7, 15, 2.8, t["barra"] if vale else claro(t["contorno"], 90))
    l.caja(1.2, 0.7, 5.6, 13.6, 2.2, tono(t["barra"], t["barra2"], 0, 15) if vale else t["casilla"])
    return l.lista()


# --- Los botones y las flechas, que son objetos -----------------------------------------------------------------------

def objeto(mod, nombre_, l):
    donde = SERVIDOR / mod / f"textures/sgui/elements/{nombre_}.png"
    donde.parent.mkdir(parents=True, exist_ok=True)
    im = l.lista()
    im.save(donde, optimize=True)
    return im


def tecla(lado, w, h, color, signo, ancho, vuelta=False):
    """Un botón centrado en un dibujo de ese lado, con su signo."""
    l = Lienzo(0, 0, lado, lado)
    boton(l, (lado - w) / 2, (lado - h) / 2 - 0.3, w, h, 4, tema(color))
    im = dibujo(f"recipiente/{signo}", *ancho)
    l.pegar(im.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if vuelta else im, (lado - ancho[0]) / 2, (lado - ancho[1]) / 2 - 0.3)
    return l


def objetos():
    m = "farmers-delight-patch"
    l = Lienzo(0, 0, 16, 16)
    imagen(l, "recipiente/llama", 1, 2.5, 14, 14)
    objeto(m, "heated", l)
    objeto(m, "polydex", tecla(32, 20, 17, "BRONCE", "libro", (12, 12)))
    l = Lienzo(0, 0, 32, 32)
    imagen(l, "recipiente/flecha", 6, 9, 21, 14, ORO)
    entera = l.lista()
    for n in range(4, 26):
        im = Image.new("RGBA", entera.size)
        im.paste(entera.crop((0, 0, (n + 2) * E, entera.height)))
        donde = SERVIDOR / m / f"textures/sgui/elements/gen/progress_cooking_pot_{n}.png"
        donde.parent.mkdir(parents=True, exist_ok=True)
        im.save(donde, optimize=True)
    m = "polydecorations"
    objeto(m, "next_page", tecla(16, 15, 13, "CARTON", "flecha", (10.5, 7)))
    objeto(m, "previous_page", tecla(16, 15, 13, "CARTON", "flecha", (10.5, 7), True))
    objeto(m, "back", tecla(16, 15, 13, "CARTON", "volver", (10, 10)))
    return entera


VENTANAS = {"olla": olla, "balda": lambda: balda(1), "balda2": lambda: balda(2), "correo": correo, "buzon": buzon, "cubo": cubo, "carpinteria": carpinteria}


def main():
    for viejo in (RES / "textures/font").glob("ventanas_mods_*.png"):
        viejo.unlink()
    letras = iter(range(0xE300, 0xE4FF))
    prov = [{"type": "space", "advances": ESPACIOS}]
    lienzos = {k: f() for k, f in VENTANAS.items()}
    dibujos = {k: l.lista() for k, l in lienzos.items()}
    trozos = {k: piezas(im, lienzos[k].x, lienzos[k].y, letras, prov, f"ventanas_mods_{k}") for k, im in dibujos.items()}
    # Las casillas de la mesa de carpintería que se pueden elegir, por filas, y las alturas de su barra.
    hoja = RES / "textures/font"

    def suelta(im, nombre_, alturas):
        for x in (0, im.width - 1):
            if im.getpixel((x, 0))[3] == 0:
                im.putpixel((x, 0), (0, 0, 0, 1))
        im.save(hoja / f"ventanas_mods_{nombre_}.png", optimize=True)
        l = []
        for y in alturas:
            c = chr(next(letras))
            prov.append({"type": "bitmap", "file": f"calvoscraft:font/ventanas_mods_{nombre_}.png", "height": im.height // E, "ascent": TITULO[1] - y, "chars": [c]})
            l.append(c)
        return l

    trozos["elegido"] = suelta(elegido(), "elegido", [16 + 18 * f for f in range(6)])
    trozos["barra"] = suelta(tirador(True), "barra", [36 + 2 * n for n in range(29)])
    trozos["quieta"] = suelta(tirador(False), "quieta", [36])[0]
    (RES / "font/ventanas_mods.json").write_text(json.dumps({"providers": prov}, indent=1) + "\n")
    (RAIZ / "mod/src/main/resources/calvoscraft/ventanas_mods.json").write_text(json.dumps(trozos) + "\n")
    # El nombre de la ventana, a la derecha de su figura: el de la cabecera alta va encima de la frase, y el de la baja, en el centro.
    escritura("mueble", 10.5, ALTA[0] + 12.5)
    escritura("mueble_bajo", 10.5, BAJA[0] + 12.5)
    entera = objetos()
    if len(sys.argv) > 1:
        pone = lambda k, que, x, y: dibujos[k].alpha_composite(que, (round((x - lienzos[k].x) * E), round((y - lienzos[k].y) * E)))
        elem = lambda m, n: Image.open(SERVIDOR / m / f"textures/sgui/elements/{n}.png").convert("RGBA")
        pone("olla", entera.crop((0, 0, 70, entera.height)), 81, 10)
        pone("olla", elem("farmers-delight-patch", "heated"), 44, 54)
        pone("olla", elem("farmers-delight-patch", "polydex"), 0, 46)
        pone("correo", elem("polydecorations", "back"), 152, 36)
        pone("buzon", elem("polydecorations", "next_page"), 80, 72)
        pone("carpinteria", elegido(), 96, 34)
        pone("carpinteria", tirador(True), 156, 50)
        for k, t in {"olla": "Olla", "balda": "Balda de roble", "balda2": "Balda de roble oscuro", "correo": "Buzón de Prueba_Calva7", "buzon": "Buzón de roble oscuro", "cubo": "Cubo de basura", "carpinteria": "Mesa de carpintería"}.items():
            n = Lienzo(lienzos[k].x, lienzos[k].y, lienzos[k].w, lienzos[k].h)
            n.texto(t, LETRAS, (BAJA if k == "carpinteria" else ALTA)[0] + 12.5, 10.5, BLANCO)
            dibujos[k].alpha_composite(n.lista())
        ver = Image.new("RGBA", (4 * 780, 2 * 960), (110, 150, 90, 255))
        for i, im in enumerate(dibujos.values()):
            ver.alpha_composite(im, (i % 4 * 780, i // 4 * 960))
        ver.convert("RGB").save(sys.argv[1])


if __name__ == "__main__":
    main()
