#!/usr/bin/env python3
"""Comprueba que el conjunto es coherente antes de cerrar una actualización: textos, nombres, cifras, comandos, menús, archivos y límites.

    python3 herramientas/comprobar_coherencia.py                      # las comprobaciones de este archivo (unos segundos)
    python3 herramientas/comprobar_coherencia.py --todo               # y además las otras: economía, novedades, letras, suerte, Bedrock y web
    python3 herramientas/comprobar_coherencia.py --ramas ORIGEN/RAMA…  # qué archivos chocan al unirlas a la actual y entre ellas; no cambia nada

Termina con error si hay algún fallo (✗). Los avisos (!) hay que leerlos, pero no detienen nada.
Una norma nueva se añade a su tabla. Si un texto o una cifra cambia porque se ha decidido así, se cambia también aquí, en el mismo commit.
"""
import html
import itertools
import json
import re
import struct
import subprocess
import sys
import urllib.request
import unicodedata
from collections import Counter
from pathlib import Path

import tocar_bedrock

RAIZ = Path(__file__).resolve().parent.parent
JAVA = RAIZ / "mod/src/main/java/gg/calvos/craft"
JUEGO = JAVA / "juego"
DATOS = RAIZ / "mod/src/main/resources/calvoscraft"
RECURSOS = RAIZ / "mod/src/main/resources/assets"
NUESTROS = RECURSOS / "calvoscraft"
GUIA = RAIZ / "web/publico/ayuda.html"
BEDROCK = RAIZ / "servidor/bedrock"

fallos, avisos = {}, {}


def fallo(tema, texto):
    fallos.setdefault(tema, []).append(texto)


def aviso(tema, texto):
    avisos.setdefault(tema, []).append(texto)


def lee(f):
    return f.read_text(encoding="utf-8")


def datos(nombre):
    return json.loads(lee(DATOS / f"{nombre}.json"))


def cadenas(x):
    if isinstance(x, str):
        yield x
    elif isinstance(x, (list, dict)):
        for y in x.values() if isinstance(x, dict) else x:
            yield from cadenas(y)


def llana(t):
    return "".join(c for c in unicodedata.normalize("NFD", t.lower()) if unicodedata.category(c) != "Mn")


# ---- Lo que lee el jugador --------------------------------------------------------------------------------------------

NOVEDADES = datos("novedades")["actualizaciones"]
IVY = {t["id"]: t for t in datos("saber_ivy")["temas"]}


def de_java():
    """Los textos entre comillas del código, con su archivo y su línea. Fuera, los comentarios y lo que solo va al registro."""
    for f in sorted(JAVA.rglob("*.java")):
        for n, linea in enumerate(lee(f).split("\n"), 1):
            if not linea.lstrip().startswith(("*", "//", "/*")) and not re.search(r"\b(LOG|LOGGER|REGISTRO)\b|\.(info|warn|error)\(", linea):
                for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', linea):
                    yield f"{f.name}:{n}", m[1]


def de_ivy():
    """Lo que contesta. Lo que le preguntan los jugadores va escrito como lo dirían ellos y no cuenta."""
    for t in IVY.values():
        for clave in ("tema", "respuesta", "bedrock"):
            for c in cadenas(t.get(clave, "")):
                yield f"saber_ivy.json, «{t['id']}»", c


def de_novedades():
    """Solo la actualización que se prepara: las publicadas ya las ha leído la gente."""
    for a in NOVEDADES[0]["apartados"]:
        for c in cadenas([a["titulo"], a["cambios"]]):
            yield f"novedades.json, «{a['titulo']}»", c


def de_consejos():
    for c in cadenas(datos("consejos")):
        yield "consejos.json", c


def seccion(s, clave):
    """Un trozo de la guía, desde su «id» hasta el siguiente apartado del mismo tipo."""
    m = re.search(rf'<(\w+)[^>]*\bid="{clave}"', s)
    if not m:
        return None
    etiqueta, hondo = m[1], 0
    for q in re.finditer(rf"<(/?){etiqueta}\b", s[m.start():]):
        hondo += -1 if q[1] else 1
        if not hondo:
            return s[m.start():m.start() + q.start()]
    return s[m.start():]


def limpio(s):
    """El texto de un trozo de la guía, con las cifras juntas: «15&nbsp;000» es 15000."""
    s = html.unescape(re.sub(r"<[^>]*>", " ", s)).replace("\u202f", "\u00a0")
    return re.sub(r"(?<=\d)[\u00a0 ](?=\d{3}\b)", "", s)


def de_guia():
    for f in (GUIA, GUIA.with_name("index.html")):
        for n, linea in enumerate(lee(f).split("\n"), 1):
            yield f"{f.name}:{n}", limpio(linea)


def visibles():
    return itertools.chain(de_java(), de_ivy(), de_novedades(), de_consejos(), de_guia())


# ---- Textos y nombres -------------------------------------------------------------------------------------------------

#: Lo que no se escribe y por qué. Los vecinos y las misiones no entran: hablan a su manera.
PROHIBIDO = [
    (r"\btodo lo\b", "nombra el objeto concreto en lugar de «todo lo…»"),
    (r"\b(lo|la|se) cierra\b", "muletilla: di qué ocurre"),
    (r"\btus cosas\b|\bMis cosas\b", "di «tus objetos»"),
    (r"¤\s?\d{1,3}\.\d{3}\b", "las cantidades van sin punto de millar"),
    (r"¤\d+ monedas", "con la moneda dibujada no hace falta la palabra"),
    (r"la versión de Java lo desbloquea", "solo vale en /java, en Ajustes y en la voz"),
]
#: En un rótulo o en un aviso del juego se nombra el objeto. En una explicación de la guía o de Ivy puede hacer falta: ahí no se mira.
VAGO = r"\balgo\b(?! de | menos| más)"
#: (archivo, trozo del texto): por qué se deja.
SE_PERMITE = {
    ("Administracion.java", "Algo lento"): "menú de administración",
    ("Copias.java", "todo lo demás"): "solo lo lee quien administra",
    ("Mazmorras.java", "Todo lo que necesita un ermitaño"): "libro de un personaje",
    ("Fortaleza.java", "Si quieres algo bien hecho"): "lo dice el Rey Creeper",
    ("Misiones.java", "pide algo que no existe"): "registro",
    ("Semana.java", "Y si oyes sisear algo"): "lo dice un vecino",
}
#: Nombre de antes: el de ahora. Quien lo escriba en un comando llega igual (Ordenes.costumbre).
NOMBRES = {
    r"Radio Calvos": "Musicalvos",
    r"Mis vecinos": "Misiones",
    r"[Aa]tril con escudo|[Ee]l atril\b": "Centinela",
    r"Mis cosas": "Mis objetos",
    r"[Ss]ala de [Ff]iestas": "Party Club Sahur",
    # Las tiendas y los locales de la ciudad con cartel y comando son nombres propios.
    r"(?<!Compras en )(?<!Reparaciones )(?<!Mejoras )(?<!Grabados )(?<!Vitrina )\b(?:[Ee]l|[Aa]l|[Dd]el|[Ll]a) (?:mercado(?! de jugadores)|taller(?! de)|armería(?! de la fortaleza)|sastrería|bazar|inmobiliaria|paquetería|casino|calvomática)\b": "con mayúscula, como el cartel del local",
    # A una tienda se acude; con un vecino se habla.
    r"Encuentra (?:a|el|la) .{0,30}(?:Mercado|Taller|Armería|Sastrería|Bazar|Inmobiliaria|Paquetería)": "Acude a…",
}
#: Cuando el casino está en el juego, su nombre es uno.
CON_CASINO = {r"Sala de la Suerte": "Casino", r"Palacio de las Artes": "Casino"}
#: Donde el nombre de antes hace falta para explicar el cambio.
CUENTA_EL_CAMBIO = r"es ahora|antes (era|se llamaba)|se llamaba|se llama ahora|ahora se llama|Esto era"


def textos():
    nombres = dict(NOMBRES)
    if (JUEGO / "Casino.java").exists():
        nombres |= CON_CASINO
    vale = lambda sitio, t: any(sitio.startswith(f) and trozo in t for f, trozo in SE_PERMITE)
    for sitio, t in itertools.chain(de_java(), de_novedades(), de_consejos()):
        m = re.search(VAGO, t, re.I)
        if m and not vale(sitio, t):
            aviso("Textos", f"{sitio}: «{recorte(t, m)}». Nombra el objeto o la acción.")
    for sitio, t in visibles():
        for patron, motivo in PROHIBIDO:
            m = re.search(patron, t, 0 if "Mis" in patron else re.I)
            if m and not vale(sitio, t):
                fallo("Textos", f"{sitio}: «{recorte(t, m)}». {motivo[0].upper() + motivo[1:]}.")
        for antes, ahora in nombres.items():
            m = re.search(antes, t)
            if m and not re.search(CUENTA_EL_CAMBIO, t):
                fallo("Nombres", f"{sitio}: «{recorte(t, m)}». Ahora es «{ahora}».")


def recorte(t, m):
    return re.sub(r"\s+", " ", t[max(0, m.start() - 35):m.end() + 35]).strip()


# ---- Cifras -----------------------------------------------------------------------------------------------------------

def valor(archivo, constante):
    """Una constante o una lista del código, en una lista. Vacía si no está."""
    f = JUEGO / archivo
    m = re.search(rf"\b{constante} = (?:\{{([\d_, ]+)\}}|([\d_]+))", lee(f)) if f.exists() else None
    return [int(n.replace("_", "")) for n in (m[1] or m[2]).split(",")] if m else []


#: Las cifras acordadas para la próxima actualización. Si el código dice otra cosa, una unión ha traído una versión antigua o falta una rama por unir.
ACORDADO = [
    ("ventas a Candela, al día", "Mercado.java", "TOPE", [1000]),
    ("bote inicial", "Suerte.java", "BOTE", [2500]),
    ("pase VIP del Party Club Sahur", "Fiesta.java", "PASE", [2500]),
    ("bebida del Party Club Sahur", "Fiesta.java", "BEBIDA", [10]),
    ("barra del Casino: copa suave", "Barra.java", "SUAVE", [10]),
    ("barra del Casino: copa fuerte", "Barra.java", "FUERTE", [20]),
    ("barra del Casino: orujo", "Barra.java", "ORUJO", [30]),
    ("barra del Casino: tapas", "Barra.java", "TAPA", [10]),
    ("barra del Casino: aceitunas", "Barra.java", "ACEITUNAS", [5]),
    ("tirada de la rueda", "Suerte.java", "PRECIO_RUEDA", [50]),
    ("juegos, al día", "Marcador.java", "TOPE", [400]),
    ("juegos, ganar una partida", "Juegos.java", "PAGA_GANAR", [100]),
    ("juegos, segundo puesto", "Juegos.java", "PAGA_SEGUNDO", [75]),
    ("juegos, participar", "Juegos.java", "PAGA_JUGAR", [50]),
    ("mejor de la semana en los juegos", "Marcador.java", "PREMIO", [400]),
    ("/pagar, envía al día", "Comandos.java", "ENVIAR_AL_DIA", [500]),
    ("/pagar, recibe al día", "Comandos.java", "RECIBIR_AL_DIA", [1000]),
    ("baúl", "Baul.java", "PRECIOS", [0, 200, 400, 1000, 2500]),
    ("mochilas, por pasos", "Mochila.java", "PRECIOS", [150, 600, 1500]),
    ("Centinela", "Bases.java", "PRECIO", [1000]),
    ("torreta", "Bases.java", "PRECIO_TORRETA", [400]),
    ("aparato pirata", "Pirateo.java", "PRECIO", [850]),
    ("viaje a la tumba", "ViajeTumba.java", "PRECIO", [100]),
    ("Calvomática", "Calvomatica.java", "PRECIO", [100]),
    ("encargo del día", "Encargos.java", "PAGA", [150]),
    ("recado", "Recados.java", "PAGA", [40]),
    ("recado con varios pasos", "Recados.java", "PAGA_LARGO", [60]),
    ("lugar descubierto", "Descubre.java", "PAGA", [25]),
    ("misión de la semana", "Semana.java", "PAGA", [150]),
    ("misión del servidor", "Semana.java", "PAGA_SERVIDOR", [300]),
    ("asalto, participar", "Asalto.java", "PARTICIPAR", [300]),
    ("asalto, ganar", "Asalto.java", "GANAR", [600]),
    ("caza, participar", "Caza.java", "PARTICIPAR", [200]),
    ("caza, por criatura", "Caza.java", "MONEDAS", [200]),
    ("torneo, por juego", "Torneo.java", "JUEGO", [100]),
    ("torneo, podio aparte", "Torneo.java", "PREMIOS", [700, 400, 200]),
    ("concurso, podio", "Concurso.java", "PREMIOS", [1000, 700, 500]),
    ("concurso, presentar", "Concurso.java", "PARTICIPAR", [300]),
    ("concurso, votar", "Concurso.java", "VOTAR", [100]),
    ("concurso, ayudar", "Concurso.java", "AYUDAR", [100]),
    ("construir, al día", "Jornal.java", "PAGA", [100]),
    ("construir, minutos", "Jornal.java", "MINUTOS", [15]),
    ("guardia, por oleada", "Guardia.java", "POR_OLEADA", [8]),
    ("guardia, veces más en grupo", "Guardia.java", "EN_GRUPO", [2]),
    # Las recompensas difíciles, de 300 a 450 (Edgar, 1-1-2027).
    ("jefe de mazmorra", "JefeMazmorra.java", "PAGA", [450]),
    ("tesoro, con tres guardianes", "Tesoros.java", "PAGA", [300]),
    ("tesoro, por cada guardián de más", "Tesoros.java", "POR_GUARDIAN", [75]),
    ("globo de carga, el primero del día", "Carga.java", "PREMIO", [300]),
    ("esbirros, la primera victoria del día", "Juegos.java", "PAGA_ESBIRROS", [300]),
    ("obras, lo mínimo para los premios por puesto", "Recompensas.java", "MINIMO", [1500]),
]


def suma(*l):
    return [sum(l[: i + 1]) for i in range(len(l))]


def de_lista(archivo, nuevo, cual):
    """El número que ocupa un puesto entre los de «new Ambiente(…, 800, 12_200…)»."""
    r = []
    for m in re.finditer(rf"new {nuevo}\((.*)\)", lee(JUEGO / archivo)):
        cifras = re.findall(r"(?<=, )-?[\d_]+(?=[,)]|$)", m[1])
        if len(cifras) > cual:
            r.append(int(cifras[cual].replace("_", "")))
    return r


def por_material(cual=1):
    """Lo que cuesta un aspecto de cada material, de menos a más. @param cual 0, los diseños que existen en todos; 1, los de un solo material"""
    return sorted({int(m[cual]) for m in re.findall(r'[A-Z]+\("\w+", "\w+", 0x\w+, (\d+), (\d+)\)', lee(JUEGO / "Aspectos.java"))})


def aspectos():
    """Cuántos hay: los diseños que se reparten por los siete materiales, los de armas que no tienen y los de un solo material."""
    s = lee(JUEGO / "Aspectos.java")
    return len(re.findall(r"new Diseno\(", s)), len(re.findall(r'new Aspecto\("[^\n]*NORMAL', s)), len(re.findall(r'new Aspecto\("[^\n]*Material\.', s))


def tamanos():
    s = lee(JAVA / "ciudad/Plano.java")
    return [int(m) for m in re.findall(r"(?:MEDIANA|GRANDE)\(\"\w+\", (\d+)\)", s)]


def contadas():
    """(qué, cifras del código, dónde de la guía, qué tema de Ivy). Cada cifra tiene que estar escrita allí."""
    podio, juego = valor("Torneo.java", "PREMIOS"), valor("Torneo.java", "JUEGO") * 3
    ambientes = de_lista("Ambientes.java", "Ambiente", 0)
    # Los títulos que ya no se venden no llevan frase.
    entradas, titulos = ([int(p.replace("_", "")) for p in re.findall(r'new Capricho\("\w+", "[^"]+", ([\d_]+), 0x\w+, "', c)] for c in lee(JUEGO / "Caprichos.java").split("ENTRADA(List.of(")[1].split("TITULO(List.of("))
    return [
        ("parcelas", tamanos(), "parcela", None),
        ("mochilas", suma(*valor("Mochila.java", "PRECIOS")), "usar-mochila", "mochila"),
        ("baúl", valor("Baul.java", "PRECIOS")[1:], None, "baul_grande"),
        ("baúl, de menos a más", [valor("Baul.java", "PRECIOS")[1], valor("Baul.java", "PRECIOS")[-1]], "gastar", None),
        ("ambientes, el más barato", [min(ambientes)], "gastar", "ambiente"),
        ("ambientes, el más caro", [max(ambientes)], "gastar", None),
        ("entradas de parcela", entradas, "entradas", None),
        ("títulos", titulos, "titulos", None),
        ("Centinela", valor("Bases.java", "PRECIO"), "bases", "proteger_base"),
        ("torreta", valor("Bases.java", "PRECIO_TORRETA"), "torretas", "torretas"),
        ("aparato pirata", valor("Pirateo.java", "PRECIO"), "asaltos", None),
        ("viaje a la tumba", valor("ViajeTumba.java", "PRECIO"), "tumba", "tumba"),
        ("aspectos exclusivos", por_material(), "aspectos-material", None),
        ("aspectos exclusivos, de menos a más", [min(por_material()), max(por_material())], None, "aspectos_material"),
        ("aspectos en todos los materiales", por_material(0), "aspectos-disenos", None),
        ("aspectos en todos los materiales, de menos a más", [min(por_material(0)), max(por_material(0))], None, "aspectos_material"),
        ("rueda", valor("Suerte.java", "PRECIO_RUEDA"), "rueda", "suerte"),
        ("bote", valor("Suerte.java", "BOTE"), "tragaperras", None),
        ("pase VIP", valor("Fiesta.java", "PASE"), "pase-vip", "pase_vip"),
        ("bebida del Party Club Sahur", valor("Fiesta.java", "BEBIDA"), "fiesta", "cocteleria"),
        ("barra del Casino", [n for c in ("SUAVE", "FUERTE", "ORUJO", "TAPA", "ACEITUNAS") for n in valor("Barra.java", c)], "suerte", "barra_casino"),
        ("recados", valor("Recados.java", "PAGA") + valor("Recados.java", "PAGA_LARGO"), "vecinos", "recados"),
        ("Carnaval, por parte", sorted({e["historia"]["paga"] for f in datos("fiestas")["fiestas"] for e in f["ediciones"] if f["clave"] == "carnaval"}), None, "carnaval"),
        ("lugar descubierto", valor("Descubre.java", "PAGA"), "descubrir", "descubrir"),
        ("encargo del día", valor("Encargos.java", "PAGA"), "monedas", None),
        ("misiones de la semana", valor("Semana.java", "PAGA") + valor("Semana.java", "EXTRA"), "misiones-semana", None),
        ("concurso", valor("Concurso.java", "PREMIOS") + valor("Concurso.java", "PARTICIPAR"), "concurso", None),
        ("asalto", valor("Asalto.java", "PARTICIPAR") + valor("Asalto.java", "GANAR"), "asalto-creeper", "rey"),
        ("torneo", [p + sum(juego) for p in podio] if juego else [], "torneo", "torneo"),
        ("noche de caza", valor("Caza.java", "MONEDAS"), "noche-de-caza", "caza_premio"),
        ("juegos, los premios de una partida", [valor("Juegos.java", c)[0] for c in ("PAGA_GANAR", "PAGA_SEGUNDO", "PAGA_JUGAR")], "premios-juegos", "minijuegos_premio"),
        ("mejor de la semana en los juegos", valor("Marcador.java", "PREMIO"), "premios-juegos", "minijuegos_premio"),
        ("juegos, al día", valor("Marcador.java", "TOPE"), "monedas", None),
        ("construir, al día", valor("Jornal.java", "PAGA") + valor("Jornal.java", "MINUTOS"), "parcela", "construir_monedas"),
        ("concurso, ayudar", valor("Concurso.java", "AYUDAR"), "concurso", "concurso_ayudar"),
        ("guardia, por oleada", [n * v for n in valor("Guardia.java", "POR_OLEADA") for v in [1] + valor("Guardia.java", "EN_GRUPO")], "guardia", "guardia_premio"),
        ("jefe de mazmorra", valor("JefeMazmorra.java", "PAGA"), "mazmorras", "jefe_mazmorra"),
        ("tesoro", [valor("Tesoros.java", "PAGA")[0] + n * valor("Tesoros.java", "POR_GUARDIAN")[0] for n in range(3)], "cabecillas", "tesoro"),
        ("globo de carga", valor("Carga.java", "PREMIO") + valor("Carga.java", "MONEDAS"), "globo-carga", "globo"),
        ("esbirros, la primera victoria del día", valor("Juegos.java", "PAGA_ESBIRROS"), "premios-juegos", "esbirros"),
        ("rangos de vecino, puntos", [int(n) for n in re.findall(r'escalon\(\d+, "[^"]+", (\d+),', lee(JUEGO / "Rango.java"))], "rango", None),
    ]


def cifras():
    for que, archivo, constante, bien in ACORDADO:
        hay = valor(archivo, constante)
        if hay != bien:
            fallo("Cifras", f"{que}: el código dice {hay or 'nada'} ({archivo}, {constante}) y lo acordado es {bien}.")
    if valor("Marcador.java", "TOPE") == [300] and '"juegos": 300' in lee(RAIZ / "herramientas/pruebas/economia.py"):
        aviso("Cifras", "economia.py: los juegos y los eventos ya están en el código; quítalos de EN_CAMINO.")
    guia = lee(GUIA)
    for que, precios, parte, tema in contadas():
        if not precios:
            aviso("Cifras", f"{que}: no encuentro la cifra en el código. Corrige «contadas» en este archivo.")
            continue
        for donde, texto in (("la guía, #" + str(parte), seccion(guia, parte) if parte else ""), ("Ivy, «" + str(tema) + "»", " ".join(cadenas([IVY.get(tema, {}).get(k, "") for k in ("respuesta", "bedrock")])) if tema else "")):
            if texto is None or tema and donde.startswith("Ivy") and tema not in IVY:
                aviso("Cifras", f"{que}: ya no existe {donde}. Corrige «contadas» en este archivo.")
            elif texto:
                escritas = {int(n) for n in re.findall(r"\d+", limpio(texto))}
                faltan = [p for p in dict.fromkeys(precios) if p not in escritas]
                if faltan:
                    fallo("Cifras", f"{que}: {donde} no dice {', '.join(map(str, faltan))}, que es lo que hay en el juego.")


NUMEROS = "cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve treinta".split()


def en_letra(n):
    return NUMEROS[n] if n < len(NUMEROS) else f"{('treinta', 'cuarenta', 'cincuenta')[n // 10 - 3]}{' y ' + NUMEROS[n % 10] if n % 10 else ''}"


def cuentas():
    """Cuántos hay de cada cosa, cuando las novedades o la guía lo dicen con número."""
    hay = {
        "diseños": aspectos()[0],
        "aspectos exclusivos": aspectos()[2],
        "armas especiales": len(re.findall(r"new Arma\(", lee(JUEGO / "Armas.java"))),
        "instrumentos": len(re.findall(r"new Objeto\([^\n]*Clase\.INSTRUMENTO", lee(JUEGO / "Feria.java"))),
        "ambientes": len(re.findall(r"new Ambiente\(", lee(JUEGO / "Ambientes.java"))),
        "tipos de lugar": len(re.findall(r"new Clase\(", lee(JUEGO / "Explora.java"))),
        "rangos": len(re.findall(r'escalon\(\d+, "', lee(JUEGO / "Rango.java"))),
    }
    numero = r"((?:treinta|cuarenta|cincuenta) y \w+|" + "|".join(sorted(NUMEROS[4:], key=len, reverse=True)) + r"|\d+)"
    for sitio, t in itertools.chain(de_novedades(), de_ivy(), de_guia()):
        for que, n in hay.items():
            for m in re.finditer(rf"\b(?<!de )(?:los|las|hay|con|entre|verás)\s+{numero} {que}\b", t, re.I):
                if m[1].lower() not in (en_letra(n), re.sub("uno$", "un", en_letra(n)), str(n)):
                    aviso("Cifras", f"{sitio}: «{recorte(t, m)}», y en el juego hay {n}.")


# ---- Comandos ---------------------------------------------------------------------------------------------------------

def ordenes():
    s = lee(JUEGO / "Ordenes.java")
    lista = re.search(r"for \(String nombre : new String\[\] \{(.*?)\}\)", s, re.S)[1]
    ven = {n: set() for n in re.findall(r'"([^"]+)"', lista)}
    ven |= {m[1]: set(re.findall(r'"([^"]+)"', m[2])) for m in re.finditer(r'VISIBLES\.put\("([^"]+)", Set\.of\((.*?)\)\)', s)}
    partes = re.search(r"Fiestas\.claves\(\)\.forEach\(f -> VISIBLES\.put\(f, Set\.of\((.*?)\)\)\)", s)[1]
    ven |= {f["clave"]: set(re.findall(r'"([^"]+)"', partes)) for f in datos("fiestas")["fiestas"]}
    ocultas = {m[1]: set(re.findall(r'"([^"]+)"', m[2])) for m in re.finditer(r'Map\.entry\("([^"]+)", Set\.of\((.*?)\)\)', s)}
    return ven, ocultas


#: Lo que en un texto empieza por una barra y no es un comando nuestro, y lo de quien administra.
OTRAS = {"admin", "calvoscraft", "ampliacion", "gamemode", "clear"}
#: Detrás de estos va lo que elige el jugador: un nombre, un lugar o un objeto.
LIBRES = {"casa", "recetas", "ir", "traer", "pagar", "mensaje", "correo", "ignorar", "ivy"}


def comandos():
    ven, ocultas = ordenes()
    codigo = "".join(lee(f) for f in JAVA.rglob("*.java"))
    entrecomillado = set(re.findall(r'"([\wñáéíóú]+)"', codigo))
    # Los que lee el jugador: con el color de los comandos, entre comillas o en letra de código.
    citas = [(s, m[1], m[2]) for s, t in itertools.chain(de_novedades(), de_ivy(), de_consejos()) for m in re.finditer(r"(?:&e|\"|«|^)/([a-zñáéíóú]+)(?: ([a-zñáéíóú]+)(?=\s*(?:&f|\"|»|$)))?", t)]
    citas += [(s, m[1], m[2]) for s, t in de_java() if not s.startswith(("Administracion", "Consola")) for m in re.finditer(r"(?:&e|«)/([a-zñáéíóú]+)(?: ([a-zñáéíóú]+)(?=\s*(?:&f|»|$)))?", t)]
    citas += [("ayuda.html", m[1], m[2]) for m in re.finditer(r"<(?:code|kbd)[^>]*>/([a-zñáéíóú]+)(?: ([a-zñáéíóú]+))?</", lee(GUIA))]
    for sitio, orden, parte in dict.fromkeys(citas):
        if orden in OTRAS:
            continue
        if orden not in ven:
            fallo("Comandos", f"{sitio}: /{orden} no está entre los comandos de los jugadores (Ordenes.VISIBLES).")
        elif parte and ven[orden] and parte not in ven[orden]:
            fallo("Comandos", f"{sitio}: «/{orden} {parte}» no está en la lista de /{orden} (Ordenes.VISIBLES).")
        elif parte and orden not in LIBRES and parte not in entrecomillado and llana(parte) not in entrecomillado:
            aviso("Comandos", f"{sitio}: no encuentro «{parte}», de «/{orden} {parte}», en el código.")
    # Ivy tiene prohibido hablar de un comando que no esté en sus instrucciones.
    encargo = re.search(r'PROMPT_SISTEMA = """(.*?)"""', lee(JUEGO / "IvyChat.java"), re.S)[1]
    for orden in ven:
        if not re.search(rf"/{orden}\b", encargo):
            fallo("Comandos", f"IvyChat.java: a las instrucciones de Ivy les falta /{orden}.")
    # Los que ejecuta un botón: el juego pide confirmar los que no conoce.
    for sitio, t in itertools.chain(de_java(), de_consejos()):
        m = re.fullmatch(r"/([a-zñ]+)(?: ([a-zñA-Z]+))?(?: .*)?", t)
        if m and m[1] not in OTRAS and m[1] not in ven and m[1] not in ocultas and re.search(rf'literal\("{m[1]}"\)', codigo):
            fallo("Comandos", f"{sitio}: un botón ejecuta /{m[1]}, que no está en Ordenes. El juego pediría confirmarlo.")


def atajos():
    """Lo que un jugador escribe por costumbre lleva a un solo comando: si se repite, el último gana sin avisar. Y si ya es un comando, no hace nada."""
    ven, _ = ordenes()
    donde = {}
    for m in re.finditer(r'\bcostumbre\((".*?")\);', lee(JUEGO / "Ordenes.java")):
        destino, *escritos = re.findall(r'"([^"]*)"', m[1])
        for e in escritos:
            donde.setdefault(e, []).append(destino)
    if not donde:
        aviso("Atajos", "No encuentro las costumbres en Ordenes.java. Corrige «atajos» en este archivo.")
    comandos_llanos = {llana(v): v for v in ven}
    for e, destinos in donde.items():
        if len(destinos) > 1:
            aviso("Atajos", f"Ordenes.java: «{e}» está {len(destinos)} veces, en {' y en '.join('/' + d for d in destinos)}. Solo vale la última.")
        if llana(e) in comandos_llanos:
            aviso("Atajos", f"Ordenes.java: «{e}», de /{destinos[-1]}, ya es el comando /{comandos_llanos[llana(e)]}: el atajo sobra.")
        elif llana(e) != e:
            aviso("Atajos", f"Ordenes.java: «{e}», de /{destinos[-1]}, se busca sin tildes ni mayúsculas: escríbelo «{llana(e)}».")


# ---- Menús ------------------------------------------------------------------------------------------------------------

#: Medidas comunes de los botones (Pie.java y generar_pie.py), en píxeles del cofre.
MEDIDAS = {"IZQUIERDA": 5, "DERECHA": 61.5, "ULTIMO": 118, "CORTO": 53, "LARGO": 109.5, "SOLO": 166, "ALTO": 14.6}
ALTURAS = (110, 198)
#: Menús que dibujan sus propios botones con las medidas comunes.
SIN_PIE = {"MenuEscaparate", "MenuMochila", "Mercado", "Pirateo", "Compras", "Botonera"}


def menus():
    pie = lee(JUEGO / "Pie.java")
    for nombre, bien in MEDIDAS.items():
        m = re.search(rf"\b{nombre} = ([\d.]+)", pie)
        if not m or float(m[1]) != bien:
            fallo("Menús", f"Pie.java: {nombre} mide {m[1] if m else 'nada'} y la medida común es {bien}.")
    m = re.search(r"ALTURAS = \((\d+), (\d+)\)", lee(RAIZ / "herramientas/generar_pie.py"))
    if not m or (int(m[1]), int(m[2])) != ALTURAS:
        fallo("Menús", f"generar_pie.py: los botones van a {ALTURAS[0]} con inventario y a {ALTURAS[1]} sin él.")
    for f in sorted(JUEGO.glob("*.java")):
        s = lee(f)
        if re.search(r"extends (Botonera|Compras)\b", s) and f.stem not in SIN_PIE and not re.search(r"\bPie\.|\bthis\.pie\(", s):
            fallo("Menús", f"{f.name}: no usa los botones comunes (Pie.java).")
        for m in re.finditer(r'new Lamina\("([^"]+)", "([^"]+)"\)', s):
            for q in (DATOS / m[1], NUESTROS / "font" / f"{m[2]}.json"):
                if not q.exists():
                    fallo("Menús", f"{f.name}: falta {q.relative_to(RAIZ)}.")
            # Una pieza que no mide píxeles enteros se encoge y corre lo que se dibuja detrás. Pasa también si dos piezas se guardan con el mismo nombre.
            letra = NUESTROS / "font" / f"{m[2]}.json"
            for q in json.loads(lee(letra))["providers"] if letra.exists() and m[2] != "ventana" else ():  # «ventana» encoge sus iconos a propósito y los mide uno a uno.
                png = NUESTROS / "textures" / q.get("file", "").removeprefix("calvoscraft:")
                if q["type"] == "bitmap" and png.is_file() and mide(png)[1] % (len(q["chars"]) * q["height"]):
                    fallo("Menús", f"font/{m[2]}.json: {png.name} no mide un número entero de píxeles, así que corre lo que va detrás. Revisa su altura, o si dos piezas comparten nombre.")
        # Un texto mal medido corre lo que se dibuja detrás, y el contorno que ilumina el modpack deja de coincidir con su botón.
        for nombre, archivo in re.findall(r'\b([A-Z]+) = new Lamina\("([^"]+)"', s):
            medidas = json.loads(lee(DATOS / archivo)).get("medidas", {}) if (DATOS / archivo).exists() else {}
            for alto in sorted(set(re.findall(rf'\b{nombre}\.(?:escribir|centrar)\("\w+"(?: \+ [^,]+)?, ([\d.]+),', s))):
                if str(float(alto)) not in medidas:
                    fallo("Menús", f"{f.name}: escribe a {alto} y {archivo} no trae esas medidas. Su generador debe usar «escritura».")
    for f in sorted((NUESTROS / "font").glob("*.json")):
        l = json.loads(lee(f))["providers"]
        espacios = {c for q in l for c in q.get("advances", {})}
        if "\ue100" in espacios and "\ue121" not in espacios and any(q["type"] == "ttf" for q in l):
            fallo("Menús", f"font/{f.name}: le faltan los espacios de un sexto de píxel, así que un texto suyo corre lo que va detrás. Hazla con «escritura» (generar_menu_calvomatica.py).")


# ---- Archivos e identificadores ---------------------------------------------------------------------------------------

def mide(f):
    with f.open("rb") as q:
        return struct.unpack(">II", q.read(24)[16:24])


def repetidos(l):
    return [k for k, n in Counter(l).items() if n > 1]


def ruta(nombre, carpeta, fin):
    """El archivo de «calvoscraft:arma/dragon». None si es de otro: de Minecraft o de un mod."""
    espacio, _, resto = nombre.rpartition(":")
    return RECURSOS / espacio / carpeta / (resto + fin) if espacio and (RECURSOS / espacio / carpeta).exists() else None


def letras():
    """Cada letra propia, con su imagen y sin que dos dibujos compartan el mismo signo: al chocar, un menú enseñaría el de otro."""
    for f in sorted((NUESTROS / "font").glob("*.json")):
        signos = []
        for p in json.loads(lee(f))["providers"]:
            signos += [c for fila in p.get("chars", []) for c in fila if c not in "\0 "] + list(p.get("advances", {}))
            if p["type"] != "bitmap" or not p["file"].startswith("calvoscraft:"):
                continue
            imagen = NUESTROS / "textures" / p["file"].split(":")[1]
            if not imagen.exists():
                fallo("Archivos", f"font/{f.name}: falta textures/{p['file'].split(':')[1]}. Vuelve a generar ese menú o recupera la imagen.")
                continue
            ancho, alto = mide(imagen)
            if alto % len(p["chars"]) or ancho % len(p["chars"][0]) or len({len(c) for c in p["chars"]}) > 1:
                fallo("Archivos", f"font/{f.name}: {imagen.name} mide {ancho} × {alto} y no se reparte en {len(p['chars'][0])} × {len(p['chars'])}.")
        if repetidos(signos):
            fallo("Archivos", f"font/{f.name}: signos repetidos, {len(repetidos(signos))}.")


def modelos():
    espacio = NUESTROS
    for f in (espacio / "items").rglob("*.json"):
        for m in re.finditer(r'"model":\s*"(calvoscraft:[^"]+)"', lee(f)):
            q = ruta(m[1], "models", ".json")
            if not q.exists():
                fallo("Archivos", f"items/{f.name}: falta el modelo {m[1]}.")
    usadas = {}
    for f in (espacio / "models").rglob("*.json"):
        d = json.loads(lee(f))
        for e in d.get("elements", []):
            for cara in e.get("faces", {}).values():
                t = cara["texture"]
                while isinstance(t, str) and t.startswith("#"):
                    t = d["textures"].get(t[1:], "")
                t = t if isinstance(t, str) else t.get("sprite", "")
                if t.startswith("calvoscraft:") and "uv" in cara:
                    a, b, c, g = cara["uv"]
                    usadas.setdefault(t, set()).add((min(a, c), min(b, g), max(a, c), max(b, g)))
        for t in d.get("textures", {}).values():
            t = t if isinstance(t, str) else t.get("sprite", "")
            q = ruta(t, "textures", ".png")
            if t.startswith("calvoscraft:") and not q.exists():
                fallo("Archivos", f"{f.relative_to(espacio)}: falta la imagen {t}.")
        caras = sum(len(e.get("faces", {})) for e in d.get("elements", []))
        nombre = str(f.relative_to(espacio / "models/item"))
        if caras > CARAS and nombre not in GRANDES:
            fallo("Límites", f"{nombre}: {caras} rectángulos; el máximo de una escultura es {CARAS}.")
    puntos = 0
    for t, trozos in usadas.items():
        q = ruta(t, "textures", ".png")
        if q.exists():
            ancho, alto = mide(q)
            puntos += min(ancho * alto, sum((c - a) * (g - b) for a, b, c, g in trozos) * ancho * alto / 256)
    millones = round(puntos / 1e6, 1)
    if millones > PUNTOS[0]:
        (fallo if millones > PUNTOS[1] else aviso)("Límites", f"las esculturas suman {millones} millones de puntos de imagen y con unos {PUNTOS[1]} el juego pasaría de 256 a 512 MB en la gráfica. Mídelo con herramientas/pruebas/rendimiento/verifica.py.")


def sonidos():
    for f, carpeta in ((NUESTROS / "sounds.json", NUESTROS / "sounds"),):
        for evento, d in json.loads(lee(f)).items():
            for s in d.get("sounds", []):
                nombre = s if isinstance(s, str) else s["name"]
                resto = nombre.split(":")[-1]
                if nombre.startswith("calvoscraft:") and not (isinstance(s, dict) and s.get("type") == "event") and not any(q.exists() for q in (carpeta / f"{resto}.ogg", RAIZ / "mod/sonidos" / f"{resto}.ogg.cifrado")):
                    fallo("Archivos", f"sounds.json, «{evento}»: falta {resto}.ogg, abierto o cifrado.")
    d = BEDROCK / "sounds/sound_definitions.json"
    if d.exists():
        # Al unir ramas, las dos listas se mezclan por separado: una vez se perdieron los del Centinela.
        faltan = sorted({f"calvoscraft:{k}" for k in json.loads(lee(NUESTROS / "sounds.json"))} - set(json.loads(lee(d))["sound_definitions"]))
        if faltan:
            fallo("Archivos", f"sound_definitions.json: en Bedrock no suenan {', '.join(faltan[:6])}{'…' if len(faltan) > 6 else ''}. Repite el generador de esos sonidos.")
    for evento, q in json.loads(lee(d)).get("sound_definitions", {}).items() if d.exists() else ():
        for s in q.get("sounds", []):
            nombre = s if isinstance(s, str) else s["name"]
            if nombre.startswith("sounds/calvos") and not list(BEDROCK.glob(nombre + ".*")) and not (RAIZ / "mod/sonidos" / (nombre.split("/", 2)[-1] + ".ogg.cifrado")).exists():
                aviso("Archivos", f"sound_definitions.json, «{evento}»: no encuentro {nombre}.")


def marcas():
    """Lo que enseña la barra de localización en Bedrock (juego/Localizador.java), menos los amigos, que llevan el punto de Minecraft."""
    for n in re.findall(r'(?:TUMBA|DESTINO) = "(\w+)"', lee(JAVA / "juego/Localizador.java")):
        if not (BEDROCK / f"textures/ui/calvoscraft/localizador/{n}.png").exists():
            fallo("Archivos", f"Localizador.java, «{n}»: falta su dibujo para Bedrock. Repite herramientas/generar_marcas_bedrock.py.")


def identificadores():
    for que, l in (("novedades.json: actualización", [a["id"] for a in NOVEDADES]), ("novedades.json: apartado", [a["titulo"] for a in NOVEDADES[0]["apartados"]]), ("saber_ivy.json: tema", [t["id"] for t in datos("saber_ivy")["temas"]])):
        for r in repetidos(l):
            fallo("Identificadores", f"{que} repetido: «{r}».")
    vistas = {}
    for t in IVY.values():
        for p in t.get("preguntas", []):
            otro = vistas.setdefault(llana(p), t["id"])
            if otro != t["id"]:
                aviso("Identificadores", f"saber_ivy.json: «{p}» está en «{otro}» y en «{t['id']}».")
    for a in NOVEDADES[0]["apartados"]:
        q = ruta(a["icono"], "items", ".json")
        if ":" in a["icono"] and q is not None and not q.exists():
            fallo("Identificadores", f"novedades.json, «{a['titulo']}»: no existe el icono {a['icono']}.")
    for f in DATOS.parent.glob("*.mixins.json"):
        d = json.loads(lee(f))
        clases = [c for k in ("mixins", "client", "server") for c in d.get(k, [])]
        for c in repetidos(clases):
            fallo("Identificadores", f"{f.name}: {c} está dos veces.")
        for c in clases:
            if not (RAIZ / "mod/src/main/java" / d["package"].replace(".", "/") / (c.replace(".", "/") + ".java")).exists():
                fallo("Identificadores", f"{f.name}: no existe {c}.java.")
    canales = re.findall(r'new CustomPacketPayload\.Type<>\(Identifier\.fromNamespaceAndPath\("calvoscraft", ("[^)]*)\)', "".join(lee(f) for f in JAVA.rglob("*.java")))
    for c in repetidos(canales):
        fallo("Identificadores", f"dos mensajes de red usan el canal {c}.")


def dibujo():
    """Que la ciudad del juego se haya generado con lo que hay en herramientas/ciudad."""
    ciudad = datos("ciudad")
    if (RAIZ / "herramientas/ciudad/fiesta.py").exists() and "fiesta" not in ciudad:
        aviso("Archivos", "ciudad.json no lleva el Party Club Sahur: ejecuta herramientas/ciudad/ciudad.py y después herramientas/generar_bedrock.py.")
    en_bedrock = datos("bedrock")["obras"]
    faltan = sorted({q["m"] for q in ciudad["figuras"] if q["modo"] not in ("haz", "vuela", "alas")} - set(en_bedrock))
    if faltan:
        fallo("Bedrock", f"a bedrock.json le faltan figuras de la ciudad y el servidor no arrancaría: {', '.join(faltan[:5])}. Ejecuta herramientas/generar_bedrock.py.")
    vasos = sorted({f"fiesta/{m}" for m in datos("fiesta") if m.startswith("vaso_")} - set(en_bedrock))
    if vasos:
        fallo("Bedrock", f"a bedrock.json le faltan copas de las barras y en Bedrock no se verían: {', '.join(vasos[:5])}. Ejecuta herramientas/generar_bedrock.py.")


def indicaciones():
    """Que cada lugar, tienda, vecino y sitio de misión que señala una flecha tenga su icono en el minimapa (juego/Indicacion.java)."""
    hay = {p.stem for p in (NUESTROS / "textures/gui/guia").glob("*.png")}
    otros = dict(re.findall(r'Map\.entry\("([^"]+)", "([^"]+)"\)', lee(JUEGO / "Indicacion.java")))
    pide = {}
    for clave, constante in re.findall(r'^\t\tnew Lugar\((?:"(\w+)"|(\w+)\.CLAVE),', lee(JUEGO / "Descubre.java"), re.M):
        clave = clave or re.search(r'CLAVE = "(\w+)"', lee(JUEGO / f"{constante}.java"))[1]
        pide[otros.get(clave, clave)] = f"el lugar «{clave}»"
    for v in datos("vecinos")["vecinos"]:
        pide[f"vecino_{v['id']}"] = v["nombre"]
        p = v.get("puesto", "_")
        if "_" not in p:
            pide[otros.get(p, p)] = f"el puesto «{p}»"
    for sitio in set(re.findall(r'"sitio": "([^"]+)"', lee(DATOS / "misiones.json"))):
        pide[otros.get(sitio, sitio)] = f"el sitio de misión «{sitio}»"
    for icono, que in pide.items():
        if icono not in hay:
            aviso("Indicaciones del minimapa", f"Falta el icono para {que}: añádelo a herramientas/generar_iconos_guia.py y, si se llama de otra forma, a juego/Indicacion.java.")


def restos():
    """Marcas de una unión a medias y archivos JSON que no se pueden leer."""
    for r in subprocess.run(["git", "-C", str(RAIZ), "grep", "-lE", "^(<<<<<<<|>>>>>>>) "], capture_output=True, text=True).stdout.split():
        fallo("Archivos", f"{r}: tiene una unión sin resolver.")
    for f in itertools.chain(DATOS.glob("*.json"), BEDROCK.rglob("*.json")):
        try:
            json.loads(lee(f))
        except ValueError as e:
            fallo("Archivos", f"{f.relative_to(RAIZ)}: no se puede leer ({e}).")


def bedrock():
    formas, piden = [], {}
    propias = "|".join(q.name for q in (BEDROCK / "textures/entity").iterdir() if q.is_dir())  # Las demás son de Minecraft.
    for f in BEDROCK.rglob("*.json"):
        try:
            d = json.loads(lee(f))
        except ValueError:
            continue
        carpeta = f.relative_to(BEDROCK).parts[0]
        if carpeta == "models":
            formas += [g["description"]["identifier"] for g in d.get("minecraft:geometry", [])]
        for c in cadenas(d):
            if re.match(rf"textures/(calvoscraft|ui/calvos|entity/({propias}))/", c) and not any((BEDROCK / (c + fin)).exists() for fin in (".png", ".tga", "")):
                fallo("Bedrock", f"{f.relative_to(BEDROCK)}: falta {c}.png.")
            if carpeta in ("entity", "attachables") and c.startswith("geometry."):
                piden.setdefault(c, f.relative_to(BEDROCK))
    for c in repetidos(formas):
        fallo("Bedrock", f"la forma {c} está definida dos veces.")
    for c, f in piden.items():
        if c not in formas:
            fallo("Bedrock", f"{f}: no existe la forma {c}.")
    gestos, codigo = lee(BEDROCK / "animations/gestos.animation.json"), [lee(f) for f in JAVA.rglob("*.java")]
    suyos = {n for t in codigo for n in re.findall(r'Gestos\.hacer\(\w+, "(\w+)"\)', t)}
    for n in sorted(suyos):
        if f'"animation.calvoscraft.cuerpo.{n}"' not in gestos:
            fallo("Bedrock", f"el gesto «{n}», que hace un jugador, no está en el paquete: ejecutar gestos_bedrock.py.")
    if suyos and not any("GestosBedrock.cuerpo(" in t for t in codigo):
        fallo("Bedrock", "los gestos que hace un jugador no se ven allí: falta GestosBedrock.cuerpo(j, cual) al final de ciudad/Gestos.hacer.")
    # Cómo se toca cada instrumento sale de su modelo: si cambia y no se rehace, se mete en el cuerpo.
    if tocar_bedrock.texto() != lee(BEDROCK / "animations/tocar.animation.json"):
        fallo("Bedrock", "ha cambiado cómo se sujeta un instrumento: ejecutar tocar_bedrock.py.")


# ---- Límites ----------------------------------------------------------------------------------------------------------

#: Rectángulos por escultura, y las que ya los pasaban.
CARAS = 3500
GRANDES = {"noria/rueda.json"}
#: Millones de puntos que se ven en nuestras esculturas: cuándo avisar y cuándo parar. Con más, el juego pasa de 256 a 512 MB en la gráfica.
#: Aquí se cuentan de menos: 44,8 son 54,8 en el juego, que da el salto con unos 62, o con unos 56 si se usa el filtro anisótropo al máximo.
#: Es un presupuesto común: lo gastan a la vez el casino, los juguetes, la sala de fiestas y los aspectos.
PUNTOS = (47, 50)
#: Una imagen de bloque que no sea múltiplo de 16 cambia cómo se ven de lejos todos los bloques. Esta se queda así por decisión del dueño.
RARAS = {"casa/textures/block/tvstaticblue.png"}


def limites():
    for f in RECURSOS.rglob("textures/block/**/*.png"):
        ancho, alto = mide(f)
        if (ancho % 16 or alto % 16) and str(f.relative_to(RECURSOS)) not in RARAS:
            fallo("Límites", f"{f.relative_to(RECURSOS)}: mide {ancho} × {alto}; los lados, múltiplos de 16.")
    if len(NOVEDADES[0].get("resumen", "")) > 70:
        fallo("Límites", "novedades.json: el resumen pasa de 70 letras.")


# ---- Las demás comprobaciones -----------------------------------------------------------------------------------------

OTRAS_PRUEBAS = [
    ("Novedades", ["python3", "herramientas/comprobar_novedades.py"]),
    ("Economía", ["python3", "herramientas/pruebas/economia.py", "--comprobar"]),
    ("Iconos de las esculturas", ["python3", "herramientas/generar_iconos_objeto.py", "--mirar"]),
    ("Postura de los objetos que se exponen", ["python3", "herramientas/esculpir_expositor.py", "--comprobar"]),
    ("Letras con la moneda", ["python3", "herramientas/generar_precios.py", "--comprobar"]),
    ("Tragaperras y rueda", ["python3", "herramientas/pruebas/suerte.py"]),
    ("Máquinas nuevas del casino", ["python3", "herramientas/pruebas/casino_maquinas.py"]),
    ("Grosor de letras y figuras", ["python3", "herramientas/comprobar_grosor.py"]),
    ("Marchas de las criaturas", ["python3", "herramientas/mezclas.py"]),
    ("Paquete de Bedrock", ["python3", "despliegue/comprobar_bedrock.py"]),
    ("Web y guía", ["npm", "--prefix", "web", "test", "--silent"]),
]


PORTADA = "https://raw.githubusercontent.com/NkrowOne/CalvosCraft-Launcher/main/scripts/novedades-portada.json"


def launcher():
    """La portada de las novedades vive en el repositorio del launcher y de ella salen su ventana y el anuncio de Ivy en Discord: debe llevar la misma versión y los mismos apartados."""
    try:
        with urllib.request.urlopen(PORTADA, timeout=10) as r:
            suya = json.load(r)["actualizaciones"].get(NOVEDADES[0]["id"])
    except (OSError, ValueError, KeyError) as e:
        aviso("Launcher", f"No se ha podido leer novedades-portada.json, en main del launcher: {e}. Compara a mano la versión.")
        return
    nuestra = NOVEDADES[0].get("version")
    if suya is None:
        aviso("Launcher", f"novedades-portada.json, en main del launcher, no lleva «{NOVEDADES[0]['id']}»: Ivy no anunciará la actualización.")
        return
    if suya.get("version") != nuestra:
        aviso("Launcher", f"La versión es la {nuestra} en novedades.json y la {suya.get('version', '(ninguna)')} en novedades-portada.json, en main del launcher. Han de ser iguales antes de publicar.")
    for t in sorted(set(suya.get("images", {})) - {a["titulo"] for a in NOVEDADES[0]["apartados"]}):
        aviso("Launcher", f"novedades-portada.json, en main del launcher: el apartado «{t}» no está en novedades.json.")


def demas():
    for nombre, orden in OTRAS_PRUEBAS:
        if orden[0] == "python3" and not (RAIZ / orden[1]).exists():
            continue
        r = subprocess.run(orden, cwd=RAIZ, capture_output=True, text=True)
        if r.returncode:
            fallo("Otras pruebas", f"{nombre} (`{' '.join(orden)}`):\n      " + "\n      ".join((r.stdout + r.stderr).strip().split("\n")[-12:]))
        else:
            print(f"✓ {nombre}")
    launcher()
    print("  Aparte, porque necesitan el juego o Docker: `gradlew build`, herramientas/pruebas/ivy.sh y herramientas/pruebas/despliegue.sh.")


# ---- Ramas ------------------------------------------------------------------------------------------------------------

#: Los hace una herramienta: no se resuelven a mano. Se unen los guiones y se generan de nuevo una sola vez, al final.
GENERADOS = r"\.png$|\.bin$|/font/|menu_\w+\.json$|bedrock\.json$|servidor/bedrock/|ciudad\.json$|tarjetas\.json$|ventana\.json$"


def choques(ramas):
    todas = ["HEAD", *ramas]
    for a, b in itertools.combinations(todas, 2):
        r = subprocess.run(["git", "-C", str(RAIZ), "merge-tree", "--write-tree", "--name-only", "--no-messages", a, b], capture_output=True, text=True)
        if r.returncode > 1:
            print(f"✗ {a} y {b}: {r.stderr.strip()}")
            continue
        l = r.stdout.strip().split("\n")[1:] if r.returncode else []
        mano = [f for f in l if not re.search(GENERADOS, f)]
        print(f"{'!' if l else '✓'} {a} y {b}: " + ("sin choques" if not l else "; ".join(filter(None, [mano and "a mano, " + ", ".join(mano), len(l) > len(mano) and f"por generar de nuevo, {len(l) - len(mano)} archivos"]))))


def main():
    if "--ramas" in sys.argv:
        choques(sys.argv[sys.argv.index("--ramas") + 1:])
        return
    for prueba in (textos, cifras, cuentas, comandos, atajos, menus, dibujo, indicaciones, restos, letras, modelos, sonidos, marcas, identificadores, bedrock, limites):
        prueba()
    if "--todo" in sys.argv:
        demas()
    for signo, grupo in (("!", avisos), ("✗", fallos)):
        for tema, l in grupo.items():
            print(f"\n{tema}")
            for t in dict.fromkeys(l):
                print(f"  {signo} {t}")
    n, m = (sum(len(set(l)) for l in g.values()) for g in (fallos, avisos))
    print(f"\n{'✗' if n else '✓'} Coherencia: {n} {'fallo' if n == 1 else 'fallos'} y {m} {'aviso' if m == 1 else 'avisos'}.")
    sys.exit(bool(n))


if __name__ == "__main__":
    main()
