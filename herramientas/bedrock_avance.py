"""
El cartel de las obras en Bedrock: cómo se llama, por qué fase va y cuánto lleva. Lo llama generar_bedrock.py.
El servidor solo dice los números (ver Estatua.avance) y aquí se colocan con sus cifras. En Java es un texto flotante, que en Bedrock sale con la letra y el recuadro de serie.
"""
import re

from PIL import Image, ImageDraw

import generar_bedrock as g
from generar_bedrock import BEDROCK, COLORES, RAIZ, SALA, P, brillo, entidad, fuente, geometria, guardar, luce, mismo_hueco, plancha, solo

JAVA = RAIZ / "mod/src/main/java/gg/calvos/craft"
#: Puntos del dibujo por cada píxel de la letra de Java, y lo que mide ese píxel en el modelo.
FINO = 6
PIXEL = 0.4 * float(re.search(r"this\.avance\(\), ([\d.]+)F", (JAVA / "ciudad/Estatua.java").read_text())[1])
ANCHO, ALTO = 138, 66
FONDO, HUECO = (30, 26, 44, 255), (14, 12, 22, 255)
#: A qué altura va el centro de cada renglón, desde abajo.
TITULO, FASE, BARRA, CUENTA, PIE = 54.5, 39.5, 31, 20.5, 8.5
LARGA, GORDA = 114, 4
CIFRAS, MILES = 6, 2.5
MESES = "enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre".split()


def obras():
    """Como Monumento.titular()."""
    java = (JAVA / "juego/Monumento.java").read_text()
    lista = [("La " if q == "true" else "El ") + nombre for nombre, q in re.findall(r'^\t[A-Z]+\("\w+", "([^"]+)", (true|false), "en el ', java, re.M)]
    assert len(lista) == 4
    return lista


def letrero(partes, alto, ancho=None, grosor=700, izquierda=False):
    """Un renglón sobre el color del cartel, para que el borde de las letras salga suave. partes: [(texto, color)]. Devuelve el dibujo y lo que mide en píxeles de la letra."""
    f = fuente(round(alto * FINO), grosor)
    mide = sum(f.getlength(t) for t, _ in partes)
    ancho = ancho or mide / FINO
    im = Image.new("RGBA", (round(ancho * FINO), round(alto * 1.3 * FINO)), FONDO)
    x = 0 if izquierda else (im.width - mide) / 2
    for t, color in partes:
        ImageDraw.Draw(im).text((x, im.height * 0.74), t, fill=(*color, 255), font=f, anchor="ls")
        x += f.getlength(t)
    return im, ancho, alto * 1.3


def avance():
    carpeta = BEDROCK / "textures/entity/avance"
    claro, oro, vivo, gris = COLORES["f"], COLORES["6"], COLORES["e"], (176, 174, 192)
    dibujos, huesos, pintores = [], [{"name": "todo", "pivot": [0, 0, 0]}], {}

    def dibujo(nombre, im):
        guardar(carpeta / f"{nombre}.png", im)
        luce(carpeta / f"{nombre}.png", SALA)
        dibujos.append(nombre)

    def lamina(nombre, x, centro, ancho, alto, cerca=0.3, padre="todo", izquierda=False):
        """x, el centro, o el borde izquierdo si se pide."""
        x += ancho / 2 if izquierda else 0
        huesos.append({"name": nombre, "parent": padre, "pivot": [0, 0, 0], "cubes": [plancha(x * PIXEL, (centro - alto / 2) * PIXEL, -cerca, ancho * PIXEL, alto * PIXEL, 0, 0, 16, 16)]})

    def pinta(nombre, *cuales, elige=None, ve="1"):
        lista = f"Array.{nombre}"
        pintores[nombre] = {"geometry": "Geometry.todo", "materials": [{"*": "Material.default"}], **brillo(1, 1), "part_visibility": [{"*": False}, {nombre: ve}],
                            **({"textures": [f"{lista}[{elige}]"], "arrays": {"textures": {lista: [f"Texture.{c}" for c in cuales]}}} if elige else {"textures": [f"Texture.{cuales[0]}"]})}

    # El cartel: con la obra en marcha y cuando aún no ha empezado.
    for nombre, pie in (("marcha", "Toca la obra para aportar"), ("espera", "Toca para saber más")):
        im = Image.new("RGBA", (ANCHO * FINO, ALTO * FINO))
        d = ImageDraw.Draw(im)
        d.rounded_rectangle((0, 0, im.width - 1, im.height - 1), 6 * FINO, fill=FONDO)
        renglones = [([(pie, gris)], 8, PIE)]
        if nombre == "marcha":
            arriba = (ALTO - BARRA - GORDA / 2) * FINO
            d.rounded_rectangle(((ANCHO - LARGA) / 2 * FINO, arriba, (ANCHO + LARGA) / 2 * FINO - 1, arriba + GORDA * FINO - 1), FINO, fill=HUECO)
        else:
            renglones.append(([("La obra empieza el", claro)], 9, (FASE + BARRA) / 2))
        for partes, alto, centro in renglones:
            q, _, h = letrero(partes, alto, grosor=600)
            im.paste(q, ((im.width - q.width) // 2, round((ALTO - centro - h / 2) * FINO)))
        dibujo(nombre, im)
    lamina("cartel", 0, ALTO / 2, ANCHO, ALTO, 0)
    espera = f"{P('mes')} > 0"
    pinta("cartel", "marcha", "espera", elige=f"{espera} ? 1 : 0")

    titulos = obras()
    for i, t in enumerate(titulos):
        im, w, h = letrero([(t, oro)], 14, 120)
        dibujo(f"o{i}", im)
    lamina("titulo", 0, TITULO, w, h)
    pinta("titulo", *(f"o{i}" for i in range(len(titulos))), elige=P("obra"))
    fases = int(re.search(r"FASES = (\d+)", (JAVA / "juego/Monumento.java").read_text())[1])
    for i in range(fases):
        im, w, h = letrero([(f"Fase {i + 1} de {fases}", claro)], 9, 70, 600)
        dibujo(f"f{i}", im)
    lamina("fase", 0, FASE, w, h)
    pinta("fase", *(f"f{i}" for i in range(fases)), elige=f"math.min({P('fase')}, {fases - 1})", ve=f"!({espera})")

    relleno = Image.new("RGBA", (16, 16))
    for y in range(16):
        relleno.paste(tuple(round(a + (b - a) * y / 15) for a, b in zip((255, 222, 110), (255, 166, 26))) + (255,), (0, y, 16, y + 1))
    dibujo("relleno", relleno)
    lamina("barra", -LARGA / 2, BARRA, LARGA, GORDA, izquierda=True)
    huesos[-1]["pivot"] = [g.r(-LARGA / 2 * PIXEL), 0, 0]
    pinta("barra", "relleno", ve=f"!({espera}) && {P('lleva')} > 0")

    # «1250 de 3000» o «14 de enero». Lo que se lleva crece hacia la izquierda desde el punto donde empieza el «de» y lo que se pide, hacia la derecha.
    ancha = max(fuente(10 * FINO, 700).getlength(str(i)) for i in range(10)) / FINO
    for i in range(10):
        im, w, h = letrero([(str(i), vivo)], 10, ancha)
        dibujo(f"c{i}", im)
    im, medio, _ = letrero([(" de ", claro)], 10, grosor=600)
    dibujo("de", im)
    meses = [letrero([(" de ", claro), (m, vivo)], 10)[1] for m in MESES]
    for i, m in enumerate(MESES):
        dibujo(f"m{i}", letrero([(" de ", claro), (m, vivo)], 10, max(meses), izquierda=True)[0])
    huesos += [{"name": "cuenta", "parent": "todo", "pivot": [0, 0, 0]}, {"name": "pide", "parent": "cuenta", "pivot": [0, 0, 0]}] + [{"name": f"miles_{q}", "parent": q, "pivot": [0, 0, 0]} for q in ("cuenta", "pide")]
    for q, clave, en in (("l", "lleva", "cuenta"), ("p", "meta", "pide")):
        for i in range(CIFRAS):  # desde las unidades
            lamina(f"{q}{i}", -(i + 0.5) * w, CUENTA, w, h, padre=f"miles_{en}" if i > 2 else en)
            pinta(f"{q}{i}", *(f"c{k}" for k in range(10)), elige=f"math.mod(math.floor({P(clave)} / {10 ** i}), 10)", ve=f"v.n{q} > {i}" + (f" && !({espera})" if q == "p" else ""))
    lamina("de", 0, CUENTA, medio, h, padre="cuenta", izquierda=True)
    pinta("de", "de", ve=f"!({espera})")
    lamina("mes", 0, CUENTA, max(meses), h, padre="cuenta", izquierda=True)
    pinta("mes", *(f"m{i}" for i in range(12)), elige=f"math.max({P('mes')} - 1, 0)", ve=espera)

    cuantas = lambda n: "".join(f"{n} < {10 ** k} ? {k} : " for k in range(1, CIFRAS)) + str(CIFRAS)
    mes = "".join(f"{P('mes')} == {i + 1} ? {g.r(m)} : " for i, m in enumerate(meses[:-1])) + str(g.r(meses[-1]))
    cuentas = [f"v.n{q} = {cuantas(P(c))};" for q, c in (("l", "lleva"), ("p", "meta"))] + [f"v.m{q} = v.n{q} > 4 ? {MILES} : 0;" for q in "lp"] + [
        f"v.pide = {g.r(medio)} + v.np * {g.r(w)} + v.mp;",
        f"v.corre = (v.nl * {g.r(w)} + v.ml - ({espera} ? ({mes}) : v.pide)) / 2;",
        f"v.barra = math.clamp({P('lleva')} / math.max({P('meta')}, 1), 0.01, 1);"]
    guardar(BEDROCK / "models/entity/avance.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco([geometria("avance.todo", 16, 16, huesos)])})
    k = g.r(PIXEL)
    entidad("avance", ["todo"], dibujos, pintores, animaciones={"colocar": {"loop": True, "bones": {
        "todo": {"rotation": [0, g.DE_FRENTE, 0], "scale": f"{P('fase')} < {fases} ? 1 : 0"}, "barra": {"scale": ["v.barra", 1, 1]},
        "cuenta": {"position": [f"v.corre * {k}", 0, 0]}, "pide": {"position": [f"v.pide * {k}", 0, 0]},
        "miles_cuenta": {"position": [f"-v.ml * {k}", 0, 0]}, "miles_pide": {"position": [f"-v.mp * {k}", 0, 0]}}}},
        scripts={"initialize": [f"v.{q} = 0;" for q in ("nl", "np", "ml", "mp", "pide", "corre", "barra")], "pre_animation": cuentas, "animate": ["colocar"]})


FIGURAS = ("avance",)
