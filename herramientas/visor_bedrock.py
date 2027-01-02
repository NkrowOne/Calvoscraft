#!/usr/bin/env python3
"""Dibuja un formulario o el HUD de Bedrock con los mismos ficheros que lee el juego (JSON UI), para diseñarlos sin tenerlo delante.

  python3 herramientas/visor_bedrock.py datos.json salida.png [--ancho 640 --alto 360 --escala 3 --desplazar 0 --fondo imagen.jpg --estado hover:N --tactil --estricto]

datos.json es una de estas cuatro cosas:
  {"titulo": "...", "texto": "...", "botones": [["texto", "textures/items/apple"], "sin dibujo", {"tipo": "header", "texto": "..."}]}
  {"titulo": "...", "casillas": [{"tipo": "toggle", "texto": "...", "valor": true}, ...], "enviar": "..."}   label, header, divider, toggle, input, dropdown, slider
  {"hud": {"#hud_title_text_string": "...", "#hud_subtitle_text_string": "...", "#tip_text": "...", "$actionbar_text": "...", "jefes": [["texto", 0.5]], "chat": ["..."]}}
  {"pantalla": "small_chest", "titulo": "...", "objetos": {"container_items": [["textures/items/apple", 3, "nombre"], null, ...], "inventory_items": [...], "hotbar_items": [...]}}
Lo que empieza por # o $ en el nivel de arriba llega tal cual a los controles.

El ancho y el alto son puntos del juego. Un iPhone apaisado ronda 640x295 a escala 4 y con --tactil, porque ahí la lista va sin barra y ocupa todo el ancho;
un PC a 1080p, 640x360 a escala 3 o 480x270 a escala 4.

Por la salida de errores salen los avisos, que son los fallos que en el juego dejan un menú vacío o lo congelan, y las notas, que solo conviene mirar.
Con --estricto, si hay algún aviso, el código de salida es 1.
"""
import argparse
import io
import json
import math
import os
import re
import sys
import urllib.error
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image, ImageChops, ImageColor

RAIZ = Path(__file__).resolve().parent.parent
PAQUETE = RAIZ / "servidor/bedrock"
VANILLA, CACHE = Path("/tmp/vanilla"), Path("/tmp/visor-cache")
MUESTRAS = "https://raw.githubusercontent.com/Mojang/bedrock-samples/main/resource_pack/"
VERSION_JAVA = "26.3"
#: En qué fichero de serie está cada espacio de nombres; los que falten se buscan solos.
ESPACIOS = {
    "common": "ui_common", "common_buttons": "ui_template_buttons", "common_dialogs": "ui_template_dialogs", "common_toggles": "ui_template_toggles", "common_tabs": "ui_template_tabs",
    "common_art": "ui_art_assets_common", "settings_common": "settings_sections/settings_common", "progress": "progress_screen", "hud": "hud_screen", "server_form": "server_form",
    "scoreboard": "scoreboards", "gameplay": "gameplay_common", "crafting": "inventory_screen", "crafting_pocket": "inventory_screen_pocket", "pocket_containers": "pocket_containers",
    "edu_common": "ui_edu_common", "chest": "chest_screen", "chat": "chat_screen", "popup_dialog": "popup_dialog", "persona": "persona_common",
}
ANCLAS = {
    "top_left": (0, 0), "top_middle": (.5, 0), "top_right": (1, 0), "left_middle": (0, .5), "center": (.5, .5), "right_middle": (1, .5),
    "bottom_left": (0, 1), "bottom_middle": (.5, 1), "bottom_right": (1, 1),
}
#: Los colores de los códigos §. Los de la 0 a la f salen de _global_variables.json si está.
COLORES = {
    "0": (0, 0, 0), "1": (0, 0, 170), "2": (0, 170, 0), "3": (0, 170, 170), "4": (170, 0, 0), "5": (170, 0, 170), "6": (255, 170, 0), "7": (170, 170, 170),
    "8": (85, 85, 85), "9": (85, 85, 255), "a": (85, 255, 85), "b": (85, 255, 255), "c": (255, 85, 85), "d": (255, 85, 255), "e": (255, 255, 85), "f": (255, 255, 255),
    "g": (221, 214, 5), "h": (227, 212, 209), "i": (206, 202, 202), "j": (68, 58, 59), "m": (151, 22, 7), "n": (180, 104, 77), "p": (222, 177, 45), "q": (17, 160, 54),
    "s": (44, 186, 168), "t": (33, 73, 123), "u": (154, 92, 198), "v": (235, 114, 20),
}
LETRA = {"small": .5, "normal": 1, "large": 2, "extra_large": 4}
RENGLON = 10
#: Lo que pone el juego y no está en ningún fichero.
DEL_MOTOR = {
    "$education_edition": False, "$is_editor_mode_enabled": False, "$compress_hud_width": False, "$game_pad": False, "$is_publish": True, "$pre_release": False, "$is_ps4": False,
    "$is_console": False, "$win10_edition": True, "$ios": False, "$fire_tv": False, "$gear_vr": False, "$trial": False, "$is_settings_mobile_data_visible": False,
    "$chat_background_opacity": .5, "$chat_item_lifetime": 10, "$chat_font_type": "default", "$chat_font_scale_factor": 1, "$chat_line_spacing_number": 0,
    "$title_shadow": False, "$title_alpha": .5, "$subtitle_initially_visible": True, "$title_fade_in_time": 0, "$title_stay_time": 1, "$title_fade_out_time": 0,
    "$actionbar_text_background_alpha": .5, "$tip_text_background_alpha": .5,
}


class Propia(str):
    """Un texto de nuestro paquete. Recuerda de dónde sale, para decirlo en los avisos: de los ficheros de serie no se avisa."""
    sitio = ""


class Avisos:
    """Los fallos y lo que solo conviene mirar (notas). Lo mismo en varios sitios sale una vez, con el primero y cuántos más."""

    def __init__(self):
        self.fallos, self.apuntes = {}, {}

    def __call__(self, donde, que):
        self.fallos.setdefault(que, {})[getattr(donde, "sitio", donde) or ""] = True

    def nota(self, donde, que):
        self.apuntes.setdefault(que, {})[getattr(donde, "sitio", donde) or ""] = True

    @staticmethod
    def escritos(cuales):
        return [": ".join(x for x in (next(iter(s)) + (f" y {len(s) - 1} más" if len(s) > 1 else ""), que) if x) for que, s in cuales.items()]

    lista = property(lambda self: self.escritos(self.fallos))
    notas = property(lambda self: self.escritos(self.apuntes))


# --- Los ficheros --------------------------------------------------------------------------------------------

def limpiar(texto):
    """Quita comentarios y comas de más sin tocar lo que va entre comillas."""
    texto = re.sub(r'("(?:\\.|[^"\\])*")|//[^\n]*|/\*.*?\*/', lambda m: m.group(1) or " ", texto, flags=re.S)
    return re.sub(r'("(?:\\.|[^"\\])*")|,(?=\s*[}\]])', lambda m: m.group(1) or "", texto)


def leer_json(datos):
    if isinstance(datos, bytes):
        datos = datos.decode("utf-8-sig")
    return json.loads(limpiar(datos), strict=False)


def marcar(v, sitio):
    if isinstance(v, str):
        p = Propia(v)
        p.sitio = sitio
        return p
    if isinstance(v, list):
        return [marcar(x, sitio) for x in v]
    if isinstance(v, dict):
        return {k: marcar(x, sitio + ("" if k in ("controls", "bindings") else ("/" if ":" in sitio else ":") + k.split("@")[0])) for k, x in v.items()}
    return v


def bajar(ruta):
    """Un fichero del repositorio de muestras de Mojang, o None. Lo que no existe se apunta, para no volver a pedirlo."""
    sitio = CACHE / ruta
    falta = sitio.with_name(sitio.name + ".no")
    if sitio.is_file():
        return sitio.read_bytes()
    if falta.exists():
        return None
    try:
        with urllib.request.urlopen(MUESTRAS + ruta, timeout=20) as r:
            datos = r.read()
    except urllib.error.HTTPError as e:
        if e.code == 404:
            falta.parent.mkdir(parents=True, exist_ok=True)
            falta.touch()
        return None
    except OSError:
        return None
    sitio.parent.mkdir(parents=True, exist_ok=True)
    sitio.write_bytes(datos)
    return datos


def ui_de_serie(nombre):
    """Un fichero de la carpeta ui del juego, por su ruta sin extensión."""
    local = VANILLA / f"main.{nombre.rsplit('/', 1)[-1]}.json"
    datos = local.read_bytes() if local.is_file() else bajar(f"ui/{nombre}.json")
    return leer_json(datos) if datos else None


def partir(clave):
    nombre, _, base = clave.partition("@")
    return nombre, base


class Ficheros:
    """Los controles de serie con los nuestros encima, como los junta el juego."""

    def __init__(self, paquete, avisos):
        self.paquete, self.avisos, self.espacios, self.propios, self.nombres = Path(paquete), avisos, {}, {}, {}
        for f in sorted((self.paquete / "ui").rglob("*.json")):
            nombre = f.relative_to(self.paquete / "ui").with_suffix("").as_posix()
            if nombre in ("_ui_defs", "_global_variables"):
                continue
            try:
                d = marcar(leer_json(f.read_text(encoding="utf-8")), f"ui/{nombre}.json")
            except ValueError as e:
                avisos(f"ui/{nombre}.json", f"no es un JSON válido: {e}")
                continue
            espacio = d.get("namespace") or (ui_de_serie(nombre) or {}).get("namespace")
            if espacio:
                self.propios.setdefault(str(espacio), []).append(d)
                self.nombres.setdefault(str(espacio), []).append(nombre)
        self.globales = ui_de_serie("_global_variables") or {}
        f = self.paquete / "ui/_global_variables.json"
        if f.is_file():
            self.globales = {**self.globales, **marcar(leer_json(f.read_text(encoding="utf-8")), "ui/_global_variables.json")}

    def fichero_de(self, espacio):
        """El fichero de serie de un espacio de nombres."""
        candidatos = [ESPACIOS[espacio]] if espacio in ESPACIOS else [espacio, f"{espacio}_screen", f"ui_{espacio}"]
        for c in (*candidatos, *self.nombres.get(espacio, [])):
            d = ui_de_serie(c)
            if d and d.get("namespace") == espacio:
                return d
        if espacio in self.propios:
            return None
        indice = CACHE / "espacios.json"
        if not indice.is_file():
            lista = [r[3:-5] for r in (ui_de_serie("_ui_defs") or {}).get("ui_defs", []) if r.startswith("ui/")]

            def suyo(r):
                try:
                    return (ui_de_serie(r) or {}).get("namespace"), r
                except ValueError:
                    return None, r
            with ThreadPoolExecutor(12) as t:
                hallados = {n: r for n, r in t.map(suyo, lista) if n}
            if len(hallados) > 50:
                indice.parent.mkdir(parents=True, exist_ok=True)
                indice.write_text(json.dumps(hallados))
        else:
            hallados = json.loads(indice.read_text())
        return ui_de_serie(hallados[espacio]) if espacio in hallados else None

    def espacio(self, nombre):
        if nombre not in self.espacios:
            defs = {}
            for clave, v in (self.fichero_de(nombre) or {}).items():
                if isinstance(v, dict):
                    n, base = partir(clave)
                    defs[n] = (base, v)
            for d in self.propios.get(nombre, []):
                for clave, v in d.items():
                    if not isinstance(v, dict):
                        continue
                    n, base = partir(clave)
                    camino = n.split("/")
                    vieja = defs.get(camino[0])
                    if len(camino) > 1:
                        if vieja is None:
                            self.avisos(f"{nombre}.{n}", "modifica un control que no existe")
                        else:
                            defs[camino[0]] = (vieja[0], self.dentro(vieja[1], camino[1:], v, f"{nombre}.{n}"))
                    elif vieja is None:
                        defs[n] = (base, self.fundir({}, v))
                    else:
                        defs[n] = (base or vieja[0], self.fundir(vieja[1], v))
            self.espacios[nombre] = defs
        return self.espacios[nombre]

    def dentro(self, props, camino, nuevas, donde):
        """Lo mismo que fundir, en un control de más adentro: «panel/hijo/nieto»."""
        hijos = list(props.get("controls", []))
        for i, h in enumerate(hijos):
            for clave, v in h.items():
                if partir(clave)[0] == camino[0]:
                    hijos[i] = {**h, clave: self.fundir(v, nuevas) if len(camino) == 1 else self.dentro(v, camino[1:], nuevas, donde)}
                    return {**props, "controls": hijos}
        self.avisos(donde, f"no hay ningún control «{camino[0]}» que modificar")
        return props

    def fundir(self, viejas, nuevas):
        r = dict(viejas)
        for k, v in nuevas.items():
            if k != "modifications":
                r[k] = v
        for m in nuevas.get("modifications", []):
            campo, op = m.get("array_name", "controls"), m.get("operation")
            lista = list(r.get(campo, []))
            valor = m.get("value", [])
            valor = list(valor) if isinstance(valor, list) else [valor]

            def cual(clave):
                nombre = m.get(clave)
                if nombre is not None:
                    return next((i for i, h in enumerate(lista) if any(partir(c)[0] == nombre for c in h)), None)
                donde = m.get("where") or m.get("target")
                return next((i for i, h in enumerate(lista) if donde and all(h.get(a) == b for a, b in donde.items())), None)
            if op == "insert_back":
                lista += valor
            elif op == "insert_front":
                lista = valor + lista
            else:
                i = cual("control_name")
                if i is None:
                    self.avisos(getattr(op, "sitio", ""), f"la modificación «{op}» no encuentra su control")
                    continue
                if op == "insert_before":
                    lista[i:i] = valor
                elif op == "insert_after":
                    lista[i + 1:i + 1] = valor
                elif op == "remove":
                    del lista[i]
                elif op == "replace":
                    lista[i:i + 1] = valor
                elif op in ("move_front", "move_back"):
                    x = lista.pop(i)
                    lista = [x] + lista if op == "move_front" else lista + [x]
                elif op in ("move_before", "move_after", "swap"):
                    j = cual("target_control")
                    if j is not None and op == "swap":
                        lista[i], lista[j] = lista[j], lista[i]
                    elif j is not None:
                        x = lista.pop(i)
                        j -= j > i
                        lista.insert(j + (op == "move_after"), x)
            r[campo] = lista
        return r

    def busca(self, ref, espacio):
        """(nombre, base, propiedades, espacio) de «espacio.control», o None."""
        ref = ref.lstrip("@")
        e, _, n = ref.rpartition(".")
        e = e or espacio
        d = self.espacio(e).get(n)
        return (n, *d, e) if d else None

    def textura(self, ruta):
        """(imagen, medidas de al lado) de una textura, o None. Primero la nuestra."""
        ruta = re.sub(r"\.(png|tga|jpg|jpeg)$", "", ruta)
        for ext in (".png", ".tga", ".jpg", ".jpeg"):
            f = self.paquete / (ruta + ext)
            if f.is_file():
                j = f.with_suffix(".json")
                return Image.open(f).convert("RGBA"), leer_json(j.read_text()) if j.is_file() else {}
        if os.path.isabs(ruta):
            return next(((Image.open(ruta + e).convert("RGBA"), {}) for e in (".png", ".jpg") if os.path.isfile(ruta + e)), None)
        if not ruta.startswith("textures/"):
            return None
        if ruta == "textures/ui/White":
            # Falta entre las muestras (white es otro dibujo, con borde). Mojang la estira a pantalla completa sin decir nada de proporciones.
            return Image.new("RGBA", (4, 4), (255, 255, 255, 255)), {"nineslice_size": 1, "base_size": [4, 4]}
        carpeta, _, nombre = ruta.rpartition("/")
        # Al juego le da igual «White» que «white»; al repositorio de muestras, no.
        for n in dict.fromkeys((nombre, nombre.lower(), nombre[:1].upper() + nombre[1:])):
            for ext in (".png", ".tga"):
                datos = bajar(f"{carpeta}/{n}{ext}")
                if datos:
                    j = bajar(f"{carpeta}/{n}.json") if carpeta.startswith("textures/ui") else None
                    return Image.open(io.BytesIO(datos)).convert("RGBA"), leer_json(j) if j else {}
        return None


# --- Las expresiones -----------------------------------------------------------------------------------------

class MalFormada(Exception):
    pass


FICHAS = re.compile(r"\s*(?:('(?:[^'])*')|(\d+(?:\.\d+)?|\.\d+)|([#$][\w]+)|(and\b|or\b|not\b|true\b|false\b)|(>=|<=|!=|==|&&|\|\||[()+\-*/%=<>!]))")
NIVELES = [("or", "||"), ("and", "&&"), ("=", "==", "!="), (">", "<", ">=", "<="), ("+", "-"), ("*", "/", "%")]


def analizar(texto):
    """El árbol de una expresión entre paréntesis. Levanta MalFormada donde el juego se quedaría congelado."""
    fichas, i = [], 0
    while i < len(texto.rstrip()):
        m = FICHAS.match(texto, i)
        if not m:
            raise MalFormada(f"no se entiende «{texto[i:i + 12].strip()}»")
        clase = m.lastindex
        fichas.append((clase, m.group(clase)))
        i = m.end()
    pos, dudas = 0, []

    def mira():
        return fichas[pos][1] if pos < len(fichas) and fichas[pos][0] in (4, 5) else None

    def atomo():
        nonlocal pos
        if pos >= len(fichas):
            raise MalFormada("se acaba antes de tiempo")
        clase, t = fichas[pos]
        pos += 1
        if clase == 1:
            return "dato", t[1:-1]
        if clase == 2:
            return "dato", float(t) if "." in t else int(t)
        if clase == 3:
            return "nombre", t
        if t in ("true", "false"):
            return "dato", t == "true"
        if t in ("not", "!"):
            abre = mira() == "("
            dentro = atomo()
            if mira() not in (None, ")"):
                dudas.append(f"«not» solo tapa lo que lleva pegado y detrás viene «{mira()}»: pon paréntesis propios" + (", (not (…))" if not abre else ", ((not (…)) …)"))
            return "not", dentro
        if t == "-":
            return "-1", atomo()
        if t == "(":
            dentro = nivel(0)
            if mira() != ")":
                raise MalFormada("falta un paréntesis de cierre")
            pos += 1
            return dentro
        raise MalFormada(f"sobra «{t}»")

    def nivel(n):
        nonlocal pos
        if n == len(NIVELES):
            return atomo()
        izq = nivel(n + 1)
        while mira() in NIVELES[n]:
            op = mira()
            pos += 1
            izq = (op, izq, nivel(n + 1))
        return izq
    arbol = nivel(0)
    if pos < len(fichas):
        raise MalFormada(f"sobra «{fichas[pos][1]}»")
    return arbol, dudas


ARBOLES = {}


def arbol_de(texto):
    if texto not in ARBOLES:
        try:
            ARBOLES[str(texto)] = analizar(texto)
        except MalFormada as e:
            ARBOLES[str(texto)] = e
    a = ARBOLES[texto]
    if isinstance(a, MalFormada):
        raise a
    return a


def verdad(v):
    return bool(v) and v != "false" if isinstance(v, str) else bool(v)


def numero(v):
    if isinstance(v, bool):
        return int(v)
    if isinstance(v, (int, float)):
        return v
    m = re.match(r"\s*[+-]?\d+(\.\d+)?", str(v or ""))
    return 0 if not m else float(m.group()) if m.group(1) else int(m.group())


def texto_de(v):
    if isinstance(v, bool):
        return "true" if v else "false"
    if isinstance(v, float) and v == int(v):
        return str(int(v))
    return "" if v is None else str(v)


def formato(f, v):
    """'%.3s' * texto: los anchos cuentan bytes, como en el juego."""
    m = re.search(r"%(-?)(0?)(\d*)(?:\.(\d+))?([sdif])", f)
    if not m:
        return f
    menos, cero, ancho, corte, tipo = m.groups()
    if tipo == "s":
        b = texto_de(v).encode()
        if cero and ancho:
            return texto_de(v) if len(b) >= int(ancho) else "0"
        b = b[:int(corte)] if corte is not None else b
        falta = b" " * max(0, int(ancho or 0) - len(b))
        s = (b + falta if menos else falta + b).decode("utf-8", "ignore")
    else:
        s = (m.group().replace("i", "d")) % (numero(v) if tipo == "f" else int(numero(v)))
    return f[:m.start()] + s + f[m.end():]


def calcular(a, leer):
    op = a[0]
    if op == "dato":
        return a[1]
    if op == "nombre":
        return leer(a[1])
    if op == "not":
        return not verdad(calcular(a[1], leer))
    if op == "-1":
        return -numero(calcular(a[1], leer))
    x, y = calcular(a[1], leer), calcular(a[2], leer)
    if op in ("and", "&&"):
        return verdad(x) and verdad(y)
    if op in ("or", "||"):
        return verdad(x) or verdad(y)
    letras = isinstance(x, str) or isinstance(y, str)
    if op in ("=", "==", "!="):
        if x is None or y is None:
            igual = (x or "") == (y or "")
        elif letras and not (isinstance(x, str) and isinstance(y, str)):
            igual = texto_de(x) == texto_de(y)
        else:
            igual = x == y
        return igual != (op == "!=")
    if op == "+":
        if not letras:
            return numero(x) + numero(y)
        if isinstance(x, str) and isinstance(y, str):
            return x + y
        # Un número y un texto: se suman si el texto es otro número o está vacío, que así se pasa de texto a número (0 + #texto).
        suelto, otro = (x, y) if isinstance(x, str) else (y, x)
        if re.fullmatch(r"\s*([+-]?\d+(\.\d+)?)?\s*", suelto or ""):
            return numero(x) + numero(y)
        return "" if isinstance(otro, float) else texto_de(x) + texto_de(y)
    if op == "-":
        if letras:
            return texto_de(x).replace(texto_de(y), "") if texto_de(y) else texto_de(x)
        return numero(x) - numero(y)
    if op == "*":
        if isinstance(x, str) and "%" in x:
            return formato(x, y)
        return numero(x) * numero(y)
    x, y = numero(x), numero(y)
    if op in ("/", "%"):
        if not y:
            return 0
        if op == "%":
            return math.fmod(x, y) if isinstance(x, float) or isinstance(y, float) else int(math.fmod(x, y))
        return x / y if isinstance(x, float) or isinstance(y, float) else int(x / y)
    return {">": x > y, "<": x < y, ">=": x >= y, "<=": x <= y}[op]


# --- Las variables -------------------------------------------------------------------------------------------

NADA = object()


class Ambito:
    """Las variables $ que ve un control: las suyas y las de los que lo contienen."""

    def __init__(self, padre=None, valores=None, visor=None):
        self.padre, self.crudas, self.hechas, self.haciendo, self.visor = padre, dict(valores or {}), {}, set(), visor or padre.visor
        self.flojas = set()

    def firme(self, n):
        """Si alguien le ha dado un valor de verdad. El de un «|default» de más afuera lo cambia el «|default» de más adentro: así coloca Mojang el texto de los interruptores."""
        if n in self.crudas:
            return n not in self.flojas
        return self.padre is not None and self.padre.firme(n)

    def lee(self, n):
        if n in self.crudas and n not in self.haciendo:
            if n not in self.hechas:
                self.haciendo.add(n)
                self.hechas[n] = self.resuelve(self.crudas[n])
                self.haciendo.discard(n)
            return self.hechas[n]
        return self.padre.lee(n) if self.padre is not None else NADA

    def pon(self, n, v, floja=False):
        self.crudas[n] = v
        self.hechas.pop(n, None)
        (self.flojas.add if floja else self.flojas.discard)(n)

    def leer_en(self, expr):
        """Para calcular: el valor de $nombre, con aviso si no lo pone nadie."""
        def leer(n):
            v = self.lee(n)
            if v is NADA:
                self.visor.sin_definir(n, expr)
                return ""
            return v
        return leer

    def resuelve(self, v):
        if isinstance(v, list):
            r = [self.resuelve(x) for x in v]
            return [None if x is NADA else x for x in r]
        if isinstance(v, dict):
            return {k: x for k, x in ((k, self.resuelve(x)) for k, x in v.items()) if x is not NADA}
        if not isinstance(v, str) or "$" not in v:
            return v
        if re.fullmatch(r"\$[\w-]+", v):
            r = self.lee(str(v))
            if r is NADA:
                if re.fullmatch(r"\$[\d.]+", v):
                    return v
                self.visor.sin_definir(v, v)
            elif isinstance(r, str) and not isinstance(r, Propia) and isinstance(v, Propia):
                return r
            return r
        if v.startswith("("):
            if "#" in re.sub(r"'[^']*'", "", v):
                return v  # Se calcula con las propiedades, al enlazar.
            try:
                return calcular(arbol_de(v)[0], self.leer_en(v))
            except MalFormada as e:
                self.visor.mal_formada(v, e)
                return False

        def pon(m):
            r = self.lee(m.group())
            return m.group() if r is NADA else texto_de(r)
        return re.sub(r"\$[A-Za-z_]\w*", pon, v)


# --- El árbol de controles -----------------------------------------------------------------------------------

class Control:
    __slots__ = ("nombre", "tipo", "p", "hijos", "padre", "ambito", "espacio", "enlaces", "fabrica", "col", "bolsa", "estado", "medida", "midiendo", "hondura", "propio", "aparte", "corre", "molde", "hechos", "generado")

    def __init__(self, nombre, padre):
        self.nombre, self.padre, self.hijos, self.bolsa, self.estado = nombre, padre, [], {}, True
        self.tipo, self.p, self.ambito, self.espacio, self.enlaces, self.fabrica, self.col, self.propio = "panel", {}, None, "", [], None, None, ""
        self.aparte, self.corre, self.molde, self.hechos, self.generado = False, 0, None, None, False
        self.olvida()

    def olvida(self):
        self.medida, self.midiendo, self.hondura = [None, None], [False, False], [0, 0]

    def todos(self):
        yield self
        for h in self.hijos:
            yield from h.todos()

    @property
    def visible(self):
        if not self.estado or self.aparte:
            return False
        v = self.bolsa.get("#visible", self.p.get("visible", True))
        v = self.bolsa.get(v, False) if isinstance(v, str) and v.startswith("#") else v
        return verdad(v) if v is not None else True


ESTADOS = {
    "button": ("default_control", "hover_control", "pressed_control", "locked_control"),
    "edit_box": ("default_control", "hover_control", "pressed_control", "locked_control"),
    "slider_box": ("default_control", "hover_control", "indent_control", "locked_control"),
    "toggle": ("unchecked_control", "checked_control", "unchecked_hover_control", "checked_hover_control", "unchecked_locked_control", "checked_locked_control",
               "unchecked_locked_hover_control", "checked_locked_hover_control"),
}
ESTADOS["dropdown"] = ESTADOS["toggle"]
SIN_RESOLVER = {"controls", "bindings", "factory", "button_mappings", "modifications", "anims", "variables"}


class Visor:
    def __init__(self, paquete=PAQUETE, ancho=640, alto=360, escala=3, desplazar=0, estado=None, tactil=False):
        self.avisos = Avisos()
        self.f = Ficheros(paquete, self.avisos)
        self.ancho, self.alto, self.escala, self.desplazar, self.tactil = ancho, alto, escala, desplazar, tactil
        self.estado = [e.split(":", 1) for e in (estado or "").split(",") if ":" in e]
        for c in "0123456789abcdef":
            v = self.f.globales.get(f"${c}_color_format")
            if v:
                COLORES[c] = tuple(round(x * 255) for x in v[:3])
        self.letra = Letra(self)
        self.globales, self.colecciones, self.variables, self.ciclo, self.fondo_pila = {}, {}, {}, math.inf, 0

    # Los fallos, solo si son nuestros.
    def sin_definir(self, n, v):
        if isinstance(v, Propia):
            self.avisos(v, f"la variable {n} no está definida")

    def mal_formada(self, v, e):
        if isinstance(v, Propia):
            self.avisos(v, f"expresión mal formada, que congela el juego: {e}. {v}")

    # --- Montar

    def monta(self, ref, datos):
        base = {**{k: v for k, v in self.f.globales.items() if k.startswith("$")}, **DEL_MOTOR,
                "$touch": self.tactil, "$pocket_screen": self.tactil, "$desktop_screen": not self.tactil, **self.variables}
        raiz = Control("pantalla", None)
        raiz.p, raiz.ambito = {"size": [self.ancho, self.alto]}, Ambito(None, base, self)
        c = self.crea("pantalla_de_dentro@" + ref, {}, ref.split(".")[0], raiz)
        if c:
            raiz.hijos.append(c)
        self.raiz = raiz
        for _ in range(4):
            self.enlaza(raiz)
            # Cuántos hijos tiene una lista puede depender de otro control.
            if not [c for c in list(raiz.todos()) if c.molde and self.genera(c)]:
                break
        return raiz

    def cadena(self, ref, espacio, donde):
        """Las propiedades de un control y las de todos los que hereda, de la base hacia fuera."""
        niveles, vistos = [], set()
        while ref:
            d = self.f.busca(ref, espacio)
            if d is None:
                if isinstance(donde, Propia) or not niveles and isinstance(ref, Propia):
                    self.avisos(donde if isinstance(donde, Propia) else ref, f"no existe el control «{ref}»")
                break
            n, base, props, espacio = d
            if (espacio, n) in vistos:
                self.avisos(f"{espacio}.{n}", "se hereda a sí mismo")
                break
            vistos.add((espacio, n))
            niveles.insert(0, (props, espacio))
            ref = base
        return niveles

    def crea(self, clave, props, espacio, padre, col=None, propia=None):
        nombre, ref = partir(clave)
        ambito = padre.ambito
        if "$" in clave:
            previo = Ambito(ambito, {k: v for k, v in props.items() if k.startswith("$") and "|" not in k})
            nombre, ref = texto_de(previo.resuelve(nombre)), previo.resuelve(ref)
            ref = "" if ref is NADA else texto_de(ref)
            if ref == "":
                return None
        propia = propia or next((v for v in props.values() if isinstance(v, Propia)), None)
        niveles = (self.cadena(ref, espacio, propia) if ref else []) + [(props, espacio)]
        c = Control(nombre, padre)
        c.espacio, c.col = espacio, col
        firmes, sueltas, crudo, de = {}, {}, {}, {}
        for i, (p, e) in enumerate(niveles):
            for k, v in p.items():
                if not k.startswith("$"):
                    crudo[k], de[k] = v, e
                elif k.endswith("|default"):
                    sueltas[k[:-8]] = v
                else:
                    firmes[k] = (i, v)
        a = c.ambito = Ambito(ambito, {k: v for k, (_, v) in firmes.items()})
        for k, v in sueltas.items():
            if not a.firme(k):
                a.pon(k, v, True)
        for i, (p, _) in enumerate(niveles):
            grupo = p.get("variables", [])
            for g in grupo if isinstance(grupo, list) else [grupo]:
                r = a.resuelve(g.get("requires", True))
                if r is NADA or not verdad(r):
                    continue
                for k, v in g.items():
                    n = k.removesuffix("|default")
                    if k.startswith("$") and not (n != k and a.firme(n)) and firmes.get(n, (-1,))[0] <= i:
                        a.pon(n, v, n != k)
        ign = a.resuelve(crudo.get("ignored", False))
        if ign is not NADA and verdad(ign):
            return None
        for k, v in crudo.items():
            if k not in SIN_RESOLVER:
                r = a.resuelve(v)
                if r is not NADA:
                    c.p[k] = r
        c.tipo = c.p.get("type", "panel")
        c.propio = next((v.sitio for v in crudo.values() if isinstance(v, Propia)), "")
        c.enlaces = [b for b in crudo.get("bindings", []) if isinstance(b, dict)] if isinstance(crudo.get("bindings"), list) else \
            [b for b in (a.resuelve(crudo["bindings"]) or []) if isinstance(b, dict)] if isinstance(crudo.get("bindings"), str) and a.resuelve(crudo["bindings"]) is not NADA else []
        if isinstance(c.p.get("property_bag"), dict):
            c.bolsa.update(c.p["property_bag"])
        if ["elegido", c.nombre] in self.estado:
            c.bolsa["#toggle_state"] = True
        lista = crudo.get("controls", [])
        if isinstance(lista, str):
            lista = a.resuelve(lista)
            lista = lista if isinstance(lista, list) else []
        coleccion = c.p.get("collection_name")
        for i, h in enumerate(lista):
            for clave_h, v in h.items():
                if isinstance(v, dict):
                    n = self.crea(clave_h, v, de.get("controls", espacio), c, (coleccion, v.get("collection_index", i)) if coleccion else None)
                    if n:
                        c.hijos.append(n)
        fab = crudo.get("factory")
        fab = a.resuelve(fab) if fab else {"name": nombre, **{k: c.p[k] for k in ("control_ids", "control_name") if k in c.p}} if c.tipo == "factory" else None
        self.primeros_enlaces(c)
        if isinstance(fab, dict):
            c.molde = fab, de.get("factory", de.get("control_ids", de.get("control_name", espacio)))
        elif c.tipo == "grid" and c.p.get("grid_item_template"):
            c.molde = None, de["grid_item_template"]
            if c.p.get("grid_rescaling_type") == "vertical" and c.propio:
                self.avisos(c.propio, "una rejilla con grid_rescaling_type «vertical» puede cerrar el juego")
        if c.molde:
            self.genera(c)
        return c

    def genera(self, c):
        """Los hijos que en el juego crea el código: los botones de una lista, las casillas de una rejilla, el título… Dice si han cambiado."""
        fab, espacio = c.molde
        filas = self.filas_de(c, fab) if fab else self.celdas_de(c)
        if filas == c.hechos:
            return False
        c.hijos, c.hechos = [h for h in c.hijos if not h.generado], filas
        for ref, extra, col in filas:
            if not ref:
                continue
            nombre, base = partir(ref) if not ref.startswith("@") and "@" in ref else (ref.rsplit(".", 1)[-1], ref.lstrip("@"))
            n = self.crea(f"{nombre}@{base}", extra, espacio, c, col, ref if isinstance(ref, Propia) else None)
            if n:
                n.generado = True
                c.hijos.append(n)
        return True

    def filas_de(self, c, fab):
        ids, unico, coleccion = fab.get("control_ids", {}), fab.get("control_name"), c.p.get("collection_name")
        largo, tipos = c.bolsa.get("#collection_length"), []
        if coleccion or largo is not None:
            datos = self.colecciones.get(coleccion, [])
            if isinstance(largo, list):
                tipos = [(t, {}, (coleccion, i)) for i, t in enumerate(largo)]
            else:
                n = int(numero(largo)) if largo is not None else len(datos)
                tipos = [(datos[i].get("tipo", "button") if i < len(datos) else "button", {}, (coleccion, i)) for i in range(n)]
        else:
            for t in self.crear_en.get(fab.get("name"), self.crear_en.get(c.nombre, [])):
                tipos.append(t if isinstance(t, tuple) else (t, {}, None))
        filas = []
        for t, extra, col in tipos:
            ref = unico or ids.get(t)
            if not ref:
                self.avisos(c.propio, f"la fábrica no tiene control para «{t}»")
            filas.append((ref, extra, col))
        return filas

    def celdas_de(self, c):
        dims, ligada = c.p.get("grid_dimensions"), c.p.get("grid_dimension_binding")
        if ligada:
            dims = c.bolsa.get(ligada, self.globales.get(ligada, dims))
        dims = [int(numero(d)) for d in dims] if isinstance(dims, list) else None
        tope, coleccion = c.bolsa.get("#maximum_grid_items", c.p.get("maximum_grid_items")), c.p.get("collection_name")
        if c.p.get("grid_rescaling_type", "none") == "none" and dims:
            n = dims[0] * dims[1]
            n = min(n, int(numero(tope))) if tope is not None else n
        else:
            n = int(numero(tope)) if tope is not None else len(self.colecciones.get(coleccion, []))
        c.p["grid_dimensions"] = dims
        return [(c.p["grid_item_template"], {}, (coleccion, i)) for i in range(n)]

    # --- Los enlaces de datos

    def fila_de(self, c, coleccion):
        """En qué casilla de esa colección está un control."""
        n = c
        while n is not None:
            if n.col and n.col[0] == coleccion:
                return n.col[1]
            if "collection_index" in n.p:
                return int(numero(n.p["collection_index"]))
            n = n.padre
        return None

    def valor(self, c, b, campo, leer):
        """Lo que da un enlace: el nombre de una propiedad, una expresión o un dato fijo."""
        t = b.get(campo)
        if isinstance(t, str) and t.startswith("$"):
            t = c.ambito.lee(str(t))
            t = None if t is NADA else t
        if not isinstance(t, str):
            return t

        def leer2(n):
            if n[0] == "$":
                v = c.ambito.leer_en(t)(n)
                return leer(v) if isinstance(v, str) and v.startswith("#") else v
            return leer(n)
        if t.startswith("("):
            try:
                v = calcular(arbol_de(t)[0], leer2)
            except MalFormada as e:
                self.mal_formada(t, e)
                return None
            return leer(v) if isinstance(v, str) and v.startswith("#") and "#" not in re.sub(r"'[^']*'", "", t) else v
        return leer(t) if t.startswith("#") else None

    def campo(self, c, b, k, falta=None):
        v = b.get(k, falta)
        v = c.ambito.resuelve(v) if isinstance(v, str) else v
        return falta if v is NADA else v

    def primeros_enlaces(self, c):
        """Los que no dependen de otros controles: globales y de colección."""
        for b in c.enlaces:
            if verdad(self.campo(c, b, "ignored", False)):
                continue
            clase = self.campo(c, b, "binding_type", "global")
            if clase in ("none", "view"):
                continue
            if clase == "collection_details":
                fila = self.fila_de(c, self.campo(c, b, "binding_collection_name"))
                if fila is not None:
                    c.bolsa["#collection_index"] = fila
                continue
            if clase == "collection":
                nombre = self.campo(c, b, "binding_collection_name")
                fila, datos = self.fila_de(c, nombre), self.colecciones.get(nombre, [])
                fila = datos[fila] if fila is not None and isinstance(datos, list) and fila < len(datos) else {}

                def leer(n, fila=fila):
                    return fila.get(n)
            else:
                def leer(n):
                    return self.globales[n] if n in self.globales else self.falta_global(n)
            v = self.valor(c, b, "binding_name", leer)
            a = self.campo(c, b, "binding_name_override") or self.campo(c, b, "binding_name")
            v = False if v is None and a == "#visible" else v
            if v is not None and isinstance(a, str) and a.startswith("#"):
                c.bolsa[a] = v

        # Los que leen de su propio control ya se pueden saber, y de ellos puede salir cuántos hijos hay.
        for _ in range(2):
            for b in c.enlaces:
                if self.campo(c, b, "binding_type", "global") == "view" and not b.get("source_control_name"):
                    v = self.valor(c, b, "source_property_name", lambda n: "" if self.propiedad(c, n) is None else self.propiedad(c, n))
                    a = self.campo(c, b, "target_property_name")
                    if v is not None and isinstance(a, str):
                        c.bolsa[a] = v

    def falta_global(self, n):
        """Lo que el juego daría y no está en los datos: lo que no se ha pedido no se ve."""
        return False if re.search(r"visible|active|enabled|using|_on_|screen$", n) else None

    def enlaza(self, raiz):
        """Los enlaces de vista, que leen de otro control, hasta que nada cambie."""
        vistas, todos = [], list(raiz.todos())
        self.llamados = {}
        for c in todos:
            self.llamados.setdefault(c.nombre, []).append(c)
        for c in todos:
            for b in c.enlaces:
                if self.campo(c, b, "binding_type", "global") == "view" and not verdad(self.campo(c, b, "ignored", False)):
                    de = self.campo(c, b, "source_control_name")
                    fuente = self.fuente(c, de, verdad(self.campo(c, b, "resolve_sibling_scope", False))) if de else c
                    if fuente is None:
                        if c.propio:
                            lejos = de in self.llamados
                            self.avisos(c.propio, f"«{de}» no está entre sus hermanos ni dentro de él, y con resolve_sibling_scope no se busca más allá" if lejos else f"lee de un control que no existe: «{de}»")
                        continue
                    n = fuente
                    while n is not None and not n.generado:
                        n = n.padre
                    dentro = c
                    while dentro is not None and dentro is not n:
                        dentro = dentro.padre
                    if n is not None and c.propio and dentro is None:
                        self.avisos(c.propio, f"lee de «{de}», que lo crea una lista o una rejilla: desde fuera no se puede")
                    vistas.append((c, b, fuente))
        for vuelta in range(12):
            cambios = False
            for c, b, fuente in vistas:
                def leer(n):
                    v = self.propiedad(fuente, n)
                    if v is None and vuelta == 3 and c.propio:
                        if self.la_pone(fuente, n):
                            self.avisos.nota("", f"en los datos falta lo que da {n} a «{fuente.nombre}»")
                        else:
                            self.avisos(c.propio, f"lee {n} de «{fuente.nombre}», que no la tiene")
                    return "" if v is None else v
                v = self.valor(c, b, "source_property_name", leer)
                a = self.campo(c, b, "target_property_name")
                if v is None or not isinstance(a, str):
                    continue
                if c.bolsa.get(a, NADA) != v or type(c.bolsa.get(a)) is not type(v):
                    c.bolsa[a] = v
                    cambios = True
            if not cambios and vuelta >= 3:
                break
        else:
            self.avisos("", "los enlaces de vista no se quedan quietos: hay dos controles que se leen el uno al otro")

    def la_pone(self, c, n):
        """Si algún enlace del control le da esa propiedad, aunque ahora no haya dato."""
        return n in ("#text", "#texture", "#color", "#alpha", "#visible", "#collection_index") or any(
            n in (self.campo(c, b, "binding_name_override"), self.campo(c, b, "target_property_name"), self.campo(c, b, "binding_name")) for b in c.enlaces)

    def fuente(self, c, nombre, cerca):
        """El control al que se refiere source_control_name. Con resolve_sibling_scope, dentro de sus hermanos; sin él, el primero de la pantalla."""
        if cerca:
            for desde in (c, c.padre):
                for n in desde.todos() if desde else ():
                    if n.nombre == nombre and n is not c:
                        return n
            return None
        hallados = self.llamados.get(nombre, [])
        if len(hallados) > 1 and c.propio and any(n.padre is c.padre or n.padre is c for n in hallados[1:]):
            self.avisos(c.propio, f"hay {len(hallados)} controles «{nombre}» y sin resolve_sibling_scope se lee siempre el primero")
        return hallados[0] if hallados else None

    def propiedad(self, c, n):
        if n in c.bolsa:
            return c.bolsa[n]
        if n == "#visible":
            return c.visible
        if n in ("#text", "#texture", "#color", "#alpha"):
            v = c.p.get(n[1:])
            if isinstance(v, str) and v.startswith("#"):
                return c.bolsa.get(v)
            return v
        return None

    # --- Estados de los botones

    def pon_estados(self, raiz):
        pedidos = {}
        for modo, cual in self.estado:
            if modo == "elegido":
                continue  # Ya se puso al crearlo: de él leen otros.
            botones = [c for c in raiz.todos() if c.tipo in ("button", "toggle", "slider_box", "edit_box", "dropdown")]
            if cual.isdigit():
                suyos = [c for c in botones if any(self.fila_de(c, col) == int(cual) for col in ("form_buttons", "custom_form"))] or botones[int(cual):int(cual) + 1]
            else:
                suyos = [c for c in botones if c.nombre == cual or c.padre and c.padre.nombre == cual]
            if not suyos:
                self.avisos("", f"no hay ningún botón «{cual}» al que poner en {modo}")
            for c in suyos:
                pedidos[id(c)] = modo
        for c in raiz.todos():
            if c.tipo not in ESTADOS:
                continue
            modo = pedidos.get(id(c), "default")
            if c.tipo in ("toggle", "dropdown"):
                puesto = verdad(c.bolsa.get("#toggle_state", c.p.get("toggle_default_state", False)))
                quiere = ("checked" if puesto else "unchecked") + ("_hover" if modo in ("hover", "pressed") else "") + "_control"
                falta = ("checked" if puesto else "unchecked") + "_control"
            else:
                quiere, falta = modo + "_control", "default_control"
                if not verdad(c.bolsa.get("#enabled", c.p.get("enabled", True))) and c.p.get("locked_control"):
                    quiere = "locked_control"
            nombres = {c.p[k] for k in ESTADOS[c.tipo] if c.p.get(k)}
            sale = c.p.get(quiere) or c.p.get(falta)
            if not any(h.nombre == sale for h in c.hijos):
                sale = c.p.get(falta)
            for h in c.hijos:
                if h.nombre in nombres:
                    h.estado = h.nombre == sale
            abierto = c.p.get("dropdown_content_control")
            if c.tipo == "dropdown" and abierto:
                for n in raiz.todos():
                    if n.nombre == abierto:
                        n.estado = verdad(c.bolsa.get("#toggle_state", False))

    # --- Las medidas

    def tam(self, c, e):
        """Lo que mide un control en un eje. Lo que depende de sí mismo a través de otro cuenta cero, y no se da por bueno hasta salir del círculo."""
        if c.medida[e] is not None:
            return c.medida[e]
        if c.midiendo[e]:
            self.ciclo = min(self.ciclo, c.hondura[e])
            return 0
        self.fondo_pila += 1
        c.midiendo[e], c.hondura[e] = True, self.fondo_pila
        antes, self.ciclo = self.ciclo, math.inf
        v = max(0, self.mide(c, e))
        c.midiendo[e] = False
        self.fondo_pila -= 1
        if self.ciclo > self.fondo_pila:
            c.medida[e] = v
            self.ciclo = antes
        else:
            self.ciclo = min(antes, self.ciclo)
        return v

    def limite(self, c, e, k):
        """max_size o min_size en un eje; None si no hay o si depende de lo que se está midiendo."""
        lim = c.p.get(k)
        if not isinstance(lim, list) or len(lim) < 2 or lim[e] in ("default", None):
            return None
        antes, self.ciclo = self.ciclo, math.inf
        v = self.medir(c, e, lim[e])
        roto = self.ciclo <= self.fondo_pila
        self.ciclo = min(antes, self.ciclo)
        return None if roto else v

    def mide(self, c, e):
        t = c.p.get("size", ["default", "default"])
        t = t if isinstance(t, list) and len(t) > e else [t, t] if isinstance(t, (int, float, str)) else ["default", "default"]
        ligado = c.bolsa.get("#size_binding_x" if e == 0 else "#size_binding_y")
        if ligado is not None and any(self.campo(c, b, "binding_name_override") == "#size_binding_" + "xy"[e] or self.campo(c, b, "target_property_name") == "#size_binding_" + "xy"[e] for b in c.enlaces):
            v = self.medir(c, e, ligado)
        else:
            v = self.medir(c, e, t[e])
        maximo, minimo = self.limite(c, e, "max_size"), self.limite(c, e, "min_size")
        if c.p.get("inherit_max_sibling_" + ("width" if e == 0 else "height")) and c.padre:
            v = max([v] + [self.tam(h, e) for h in c.padre.hijos if h is not c and h.visible])
        v = v if maximo is None else min(v, maximo)
        return v if minimo is None else max(v, minimo)

    def por_defecto(self, c, e):
        if c.tipo == "label":
            return self.letra.mide(c, e)
        if c.tipo == "stack_panel" and e == self.eje(c):
            return sum(self.tam(h, e) for h in c.hijos if h.visible)
        if c.tipo == "grid":
            cols, filas, w, h = self.casillas(c)
            return cols * w if e == 0 else filas * h
        return self.tam(c.padre, e) if c.padre else (self.ancho, self.alto)[e]

    @staticmethod
    def eje(c):
        return 0 if c.p.get("orientation", "vertical") == "horizontal" else 1

    def medir(self, c, e, t):
        """Una medida del juego: 12, "12px", "50% - 4px", "100%c + 2px", "fill", "default"…"""
        if isinstance(t, bool) or t is None:
            return self.por_defecto(c, e)
        if isinstance(t, (int, float)):
            return t
        s = t.replace(" ", "")
        if s == "default":
            return self.por_defecto(c, e)
        if s == "fill":
            p = c.padre
            if p is None or p.tipo != "stack_panel" or self.eje(p) != e:
                return self.tam(p, e) if p else 0
            vivos = [h for h in p.hijos if h.visible]
            llenan = [h for h in vivos if self.llena(h, e)]
            return max(0, self.tam(p, e) - sum(self.tam(h, e) for h in vivos if h not in llenan)) / max(1, len(llenan) or 1)
        total, i = 0, 0
        while i < len(s):
            m = re.compile(r"([+-]*)(\d+\.?\d*|\.\d+)(%(?:cm|sm|c|x|y)?|px)?").match(s, i)
            if not m:
                self.avisos(t if isinstance(t, Propia) else c.propio, f"medida que no se entiende: {t}")
                return 0
            signo, n, u = -1 if m.group(1).count("-") % 2 else 1, float(m.group(2)), m.group(3) or "px"
            i = m.end()
            if u != "px":
                n /= 100
                if u == "%":
                    n *= self.tam(c.padre, e) if c.padre else (self.ancho, self.alto)[e]
                elif u == "%x":
                    n *= self.tam(c, 0)
                elif u == "%y":
                    n *= self.tam(c, 1)
                elif u == "%sm":
                    n *= max([0] + [self.tam(h, e) for h in c.padre.hijos if h is not c and h.visible]) if c.padre else 0
                elif u == "%c" and c.tipo == "grid":
                    cols, filas, w, h = self.casillas(c)
                    n *= cols * w if e == 0 else filas * h
                else:
                    suyos = [self.tam(h, e) for h in c.hijos if h.visible]
                    n *= sum(suyos) if u == "%c" else max([0] + suyos)
            total += signo * n
        return total

    @staticmethod
    def llena(h, e):
        t = h.p.get("size")
        return isinstance(t, list) and len(t) > e and t[e] == "fill"

    def casillas(self, c):
        """(columnas, filas, ancho, alto) de una rejilla y de cada una de sus casillas."""
        if not c.hijos:
            return 0, 0, 0, 0
        dims, giro = c.p.get("grid_dimensions"), c.p.get("grid_rescaling_type", "none")
        w, h = self.tam(c.hijos[0], 0), self.tam(c.hijos[0], 1)
        t = c.p.get("size", ["default", "default"])
        if giro == "horizontal":
            cols = max(1, int((self.tam(c, 0) + 1e-6) // w)) if w else 1
            return cols, -(-len(c.hijos) // cols), w, h
        if giro == "vertical":
            filas = max(1, int((self.tam(c, 1) + 1e-6) // h)) if h else 1
            return -(-len(c.hijos) // filas), filas, w, h
        cols, filas = dims or (1, len(c.hijos))
        cols, filas = max(1, cols), max(1, filas)
        suelto = [isinstance(v, str) and ("%c" in v or v == "default") for v in (t if isinstance(t, list) else ["default"] * 2)]
        return cols, filas, w if suelto[0] else self.tam(c, 0) / cols, h if suelto[1] else self.tam(c, 1) / filas

    def sitio(self, c):
        """Dónde cae la esquina de un control dentro de su padre."""
        p, r = c.padre, [0, 0]
        # En una pila, lo que no dice dónde se ancla va al principio y no al centro: así salen las coordenadas de serie en una captura.
        falta = "top_left" if p.tipo == "stack_panel" else "center"
        desde, a = (ANCLAS.get(c.p.get(k, falta), (.5, .5)) for k in ("anchor_from", "anchor_to"))
        off = c.bolsa.get("#offset", c.p.get("offset", [0, 0]))
        off = off if isinstance(off, list) and len(off) > 1 else [0, 0]
        for e in (0, 1):
            anclado = c.bolsa.get("#anchored_offset_value_" + "xy"[e]) if c.p.get("use_anchored_offset") else None
            r[e] = desde[e] * self.tam(p, e) - a[e] * self.tam(c, e)
            if p.tipo == "stack_panel" and e == self.eje(p):
                r[e] = 0
                for h in p.hijos:
                    if h is c:
                        break
                    r[e] += self.tam(h, e) if h.visible else 0
            elif p.tipo == "grid":
                i = p.hijos.index(c)
                cols, filas, w, h = self.casillas(p)
                if p.p.get("grid_fill_direction") == "vertical" or p.p.get("grid_rescaling_type") == "vertical":
                    celda = (i // max(1, filas), i % max(1, filas))
                else:
                    celda = (i % max(1, cols), i // max(1, cols))
                suyo = c.p.get("grid_position")
                celda = (numero(suyo[1]), numero(suyo[0])) if isinstance(suyo, list) else celda  # Va al revés que lo demás: fila y columna.
                lado = (w, h)[e]
                r[e] = celda[e] * lado + (lado - self.tam(c, e)) * desde[e]
            r[e] += self.medir(c, e, off[e] if anclado is None else anclado) if off[e] not in ("default", None) else 0
        r[1] += c.corre
        return r

    # --- Las listas que se desplazan

    def desplaza(self, raiz):
        """Corre el contenido de cada lista y ajusta su barra. Si todo cabe, la barra no sale."""
        for v in [c for c in raiz.todos() if c.tipo == "scroll_view" and self.a_la_vista(c)]:
            def suyo(k):
                return next((n for n in v.todos() if n.nombre == v.p.get(k, "?")), None)
            puerto, dentro, barra, caja = (suyo(k) for k in ("scroll_view_port", "scroll_content", "scroll_box_and_track_panel", "scrollbar_box"))
            if puerto is None or dentro is None:
                continue
            hueco, largo = self.tam(puerto, 1), self.tam(dentro, 1)
            if largo <= hueco + .01:
                if barra is not None and not verdad(v.p.get("scrollbar_always_visible", False)):
                    barra.aparte = True
                    self.olvida(raiz)
                continue
            corre = min(self.desplazar, largo - hueco)
            dentro.corre = -corre
            if caja is not None:
                carril = self.tam(caja.padre, 1)
                alto = max(8, carril * hueco / largo)
                caja.p["size"] = [caja.p["size"][0] if isinstance(caja.p.get("size"), list) else "100%", alto]
                caja.corre = (carril - alto) * corre / (largo - hueco)
                self.olvida(caja)

    @staticmethod
    def olvida(c):
        for n in c.todos():
            n.olvida()

    @staticmethod
    def a_la_vista(c):
        while c is not None:
            if not c.visible:
                return False
            c = c.padre
        return True

    # --- Pintar

    def objetos(self, raiz):
        """Los objetos de las casillas los dibuja el motor: aquí, su dibujo plano."""
        for c in raiz.todos():
            if c.tipo == "custom" and c.p.get("renderer") == "inventory_item_renderer":
                coleccion = c.ambito.resuelve("$item_collection_name")
                n, filas = self.fila_de(c, coleccion), self.colecciones.get(coleccion, [])
                if n is not None and n < len(filas) and filas[n].get("textura"):
                    c.tipo = "image"
                    c.p["texture"] = filas[n]["textura"]

    def pinta(self, raiz, fondo):
        ordenes = []

        def recorre(c, x, y, capa, corte, alfa):
            if not c.visible:
                return
            w, h = self.tam(c, 0), self.tam(c, 1)
            capa += numero(c.bolsa.get("#layer", c.p.get("layer", 0)))
            propio = c.bolsa.get("#alpha", c.p.get("alpha", 1))
            propio = self.animada(c, propio, 1)
            propio = min(1, max(0, numero(propio)))
            if c.tipo in ("image", "label") and alfa * propio > 0:
                ordenes.append((capa, len(ordenes), c, x, y, w, h, corte, alfa * propio))
            if verdad(c.p.get("propagate_alpha", False)):
                alfa *= propio
            if verdad(c.p.get("clips_children", False)):
                corte = (max(corte[0], x), max(corte[1], y), min(corte[2], x + w), min(corte[3], y + h))
            for n in c.hijos:
                if n.visible:
                    dx, dy = self.sitio(n)
                    recorre(n, x + dx, y + dy, capa, corte if verdad(n.p.get("allow_clipping", True)) else (0, 0, self.ancho, self.alto), alfa)
        recorre(raiz, 0, 0, 0, (0, 0, self.ancho, self.alto), 1)
        self.ordenes = sorted(ordenes, key=lambda o: o[:2])
        for _, _, c, x, y, w, h, corte, alfa in self.ordenes:
            corte = tuple(round(v * self.escala) for v in corte)
            if corte[2] <= corte[0] or corte[3] <= corte[1]:
                continue
            if c.tipo == "image":
                self.imagen(fondo, c, x, y, w, h, corte, alfa)
            else:
                self.letra.pinta(fondo, c, x, y, corte, alfa)
        return fondo

    def arbol(self, raiz):
        """Cada control que se ve, con su sitio y su tamaño en puntos: para saber por qué algo cae donde cae."""
        def baja(c, x, y, sangria):
            if c.visible:
                p = c.p.get("text") or c.p.get("texture") or ""
                yield f"{'  ' * sangria}{c.nombre} [{c.tipo}] x={x:g} y={y:g} {self.tam(c, 0):g}x{self.tam(c, 1):g} {p}".rstrip()
                for h in c.hijos:
                    if h.visible:
                        dx, dy = self.sitio(h)
                        yield from baja(h, round(x + dx, 2), round(y + dy, 2), sangria + 1)
        return "\n".join(baja(raiz, 0, 0, 0))

    def animada(self, c, v, falta):
        """Una animación se dibuja en su momento de más duración: el valor al que llega la primera."""
        if not (isinstance(v, str) and v.startswith("@")):
            return falta if v is None or isinstance(v, str) and not v else v
        d = self.f.busca(v, c.espacio)
        if d is None:
            if isinstance(v, Propia):
                self.avisos(v, f"no existe la animación «{v}»")
            return falta
        p = d[2]
        llega = c.ambito.resuelve(p.get("from" if "_out" in v else "to", falta))
        return falta if llega is NADA or isinstance(llega, str) else llega

    def imagen(self, fondo, c, x, y, w, h, corte, alfa):
        k = self.escala
        ruta = self.propiedad(c, "#texture")
        ruta = c.p.get("texture") if ruta is None else ruta
        if not isinstance(ruta, str) or not ruta or w <= 0 or h <= 0:
            return
        if ruta.startswith("#"):
            return
        t = self.textura(c, ruta)
        im, al_lado = t
        color = self.color(c.bolsa.get("#color", c.p.get("color")))
        cortes = c.p.get("nineslice_size", al_lado.get("nineslice_size"))
        base = c.p.get("base_size", al_lado.get("base_size")) or im.size
        uv, tuv = c.bolsa.get("#uv", c.p.get("uv")), c.bolsa.get("#uv_size", c.p.get("uv_size"))
        if isinstance(uv, list) or isinstance(tuv, list):
            uv = [numero(v) for v in uv] if isinstance(uv, list) else [0, 0]
            tuv = [numero(v) for v in tuv] if isinstance(tuv, list) else [im.width - uv[0], im.height - uv[1]]
            caja = (max(0, uv[0]), max(0, uv[1]), min(im.width, uv[0] + tuv[0]), min(im.height, uv[1] + tuv[1]))
            if caja[2] <= caja[0] or caja[3] <= caja[1]:
                return
            im = im.crop(tuple(round(v) for v in caja))
            base = im.size
        elif im.height > im.width and im.height % im.width == 0 and im.height // im.width > 1 and "/blocks/" in ruta:
            pass  # Las tiras animadas salen enteras en un formulario, también en el juego.
        X0, Y0, X1, Y1 = round(x * k), round(y * k), round((x + w) * k), round((y + h) * k)
        if X1 <= X0 or Y1 <= Y0:
            return
        filtro = Image.Resampling.BILINEAR if verdad(c.p.get("bilinear", False)) else Image.Resampling.NEAREST
        if cortes:
            pieza = self.nueve(im, cortes, base, X1 - X0, Y1 - Y0)
        elif c.p.get("tiled") not in (None, False, "false"):
            escala = c.p.get("tiled_scale") if isinstance(c.p.get("tiled_scale"), list) else [1, 1]
            tw, th = max(1, round(base[0] * numero(escala[0]) * k)), max(1, round(base[1] * numero(escala[1]) * k))
            modo = c.p["tiled"]
            tw, th = (X1 - X0 if modo == "y" else tw), (Y1 - Y0 if modo == "x" else th)
            loseta, pieza = im.resize((tw, th), filtro), Image.new("RGBA", (X1 - X0, Y1 - Y0))
            for ty in range(0, Y1 - Y0, th):
                for tx in range(0, X1 - X0, tw):
                    pieza.paste(loseta, (tx, ty))
        else:
            if verdad(c.p.get("keep_ratio", True)) and not verdad(c.p.get("fill", False)):
                r = min(w / im.width, h / im.height)
                if c.propio and max(w / im.width, h / im.height) > r * 1.5 and "keep_ratio" not in c.p:
                    self.avisos.nota(c.propio, f"«{ruta}» mide {im.width}x{im.height} y su hueco {w:g}x{h:g}: conserva su proporción. Para que lo llene, \"keep_ratio\": false o un nineslice")
                aw, ah = im.width * r, im.height * r
                X0, Y0, X1, Y1 = round((x + (w - aw) / 2) * k), round((y + (h - ah) / 2) * k), round((x + (w + aw) / 2) * k), round((y + (h + ah) / 2) * k)
            pieza = im.resize((max(1, X1 - X0), max(1, Y1 - Y0)), filtro)
        tapa = c.bolsa.get("#clip_ratio", c.p.get("clip_ratio"))
        if tapa is not None and not isinstance(tapa, str):
            # clip_ratio es lo que se quita; clip_direction, el lado por el que empieza a verse.
            queda, lado = 1 - min(1, max(0, numero(tapa))), c.p.get("clip_direction", "left")
            W, H = pieza.size
            q = {"left": (0, 0, W * queda, H), "right": (W * (1 - queda), 0, W, H), "up": (0, 0, W, H * queda), "down": (0, H * (1 - queda), W, H),
                 "center": (W * (1 - queda) / 2, H * (1 - queda) / 2, W * (1 + queda) / 2, H * (1 + queda) / 2)}.get(lado, (0, 0, W, H))
            q = tuple(round(v) for v in q)
            if q[2] <= q[0] or q[3] <= q[1]:
                return
            pieza, X0, Y0 = pieza.crop(q), X0 + q[0], Y0 + q[1]
        if verdad(c.p.get("grayscale", False)):
            a = pieza.getchannel("A")
            pieza = pieza.convert("L").convert("RGBA")
            pieza.putalpha(a)
        if color != (255, 255, 255, 255):
            pieza = ImageChops.multiply(pieza, Image.new("RGBA", pieza.size, color))
        if alfa < 1:
            pieza.putalpha(pieza.getchannel("A").point(lambda v: round(v * alfa)))
        pegar(fondo, pieza, X0, Y0, corte)

    @staticmethod
    def color(v):
        if isinstance(v, str) and v.startswith("#"):
            try:
                return (*ImageColor.getrgb(v)[:3], 255)
            except ValueError:
                return 255, 255, 255, 255
        if isinstance(v, list) and len(v) >= 3:
            return (*(min(255, max(0, round(numero(x) * 255))) for x in v[:4]), *((255,) if len(v) == 3 else ()))
        return 255, 255, 255, 255

    def textura(self, c, ruta):
        if ruta not in self.texturas:
            t = self.f.textura(ruta)
            if t is None:
                self.avisos(c.propio, f"no se encuentra la textura «{ruta}»")
                im = Image.new("RGBA", (16, 16), (255, 0, 255, 255))
                t = im, {}
            self.texturas[ruta] = t
        return self.texturas[ruta]

    texturas = {}

    def nueve(self, im, cortes, base, W, H):
        """Las nueve partes de un marco: las esquinas a su tamaño y el resto estirado."""
        k = self.escala
        c = [cortes] * 4 if isinstance(cortes, (int, float)) else [numero(v) for v in cortes]
        c = c if len(c) == 4 else [c[0], c[-1], c[0], c[-1]]
        fx, fy = im.width / base[0], im.height / base[1]
        sx, sy = [0, c[0] * fx, im.width - c[2] * fx, im.width], [0, c[1] * fy, im.height - c[3] * fy, im.height]
        # Si no caben las esquinas, se encogen.
        rx, ry = min(1, W / max(1, (c[0] + c[2]) * k)), min(1, H / max(1, (c[1] + c[3]) * k))
        dx, dy = [0, round(c[0] * k * rx), W - round(c[2] * k * rx), W], [0, round(c[1] * k * ry), H - round(c[3] * k * ry), H]
        r = Image.new("RGBA", (W, H))
        for i in range(3):
            for j in range(3):
                w, h = dx[i + 1] - dx[i], dy[j + 1] - dy[j]
                if w > 0 and h > 0:
                    # En un dibujo que es todo esquinas (Black, de 2x2) el centro sale del píxel de al lado.
                    x0, y0 = min(sx[i], im.width - 1), min(sy[j], im.height - 1)
                    r.paste(im.resize((w, h), Image.Resampling.NEAREST, (x0, y0, max(sx[i + 1], x0 + 1), max(sy[j + 1], y0 + 1))), (dx[i], dy[j]))
        return r


def pegar(fondo, pieza, x, y, corte):
    a, b, c, d = max(x, corte[0], 0), max(y, corte[1], 0), min(x + pieza.width, corte[2], fondo.width), min(y + pieza.height, corte[3], fondo.height)
    if c > a and d > b:
        fondo.alpha_composite(pieza.crop((a - x, b - y, c - x, d - y)), (a, b))


# --- La letra ------------------------------------------------------------------------------------------------

# Lo que trae la hoja de Bedrock. Con una sola letra de fuera, el juego dibuja el rótulo entero con la fina.
EN_LA_HOJA = {chr(n) for n in range(32, 127)} | set("ÀÁÂÈÊËÍÓÔÕÚßãõğİıŒœŞşŴŵžȇÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»"
                                                    "░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αβΓπΣσμτΦΘΩδ∞∅∈∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■")

class Letra:
    """La de Minecraft, de los ficheros de Java: Bedrock dibuja las mismas letras, pero su hoja no está entre las muestras de Mojang."""

    def __init__(self, visor):
        self.v, self.glifos, self.hojas = visor, {}, {}
        self.carga()

    def carga(self):
        sitio = CACHE / "letra"
        nombres = ("ascii", "accented", "nonlatin_european")
        if not all((sitio / f"{n}.png").is_file() for n in nombres) or not (sitio / "default.json").is_file():
            jar = self.jar()
            if jar is None:
                self.v.avisos("", "no está la letra de Minecraft: el texto sale en recuadros")
                self.letras = {}
                return
            sitio.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(jar) as z:
                for n in nombres:
                    (sitio / f"{n}.png").write_bytes(z.read(f"assets/minecraft/textures/font/{n}.png"))
                (sitio / "default.json").write_bytes(z.read("assets/minecraft/font/include/default.json"))
        self.letras = {}
        for p in json.loads((sitio / "default.json").read_text(encoding="utf-8"))["providers"]:
            if p["type"] != "bitmap":
                continue
            hoja = Image.open(sitio / f"{p['file'].rsplit('/', 1)[-1]}").convert("RGBA").getchannel("A")
            filas = [[ch for ch in f] for f in p["chars"]]
            w, h = hoja.width // len(filas[0]), hoja.height // len(filas)
            for j, f in enumerate(filas):
                for i, ch in enumerate(f):
                    if ch != "\0" and ch not in self.letras:
                        self.letras[ch] = (hoja, (i * w, j * h, i * w + w, j * h + h), p["ascent"])

    @staticmethod
    def jar():
        casa = Path.home() / ".gradle/caches/fabric-loom"
        hallados = sorted(casa.glob("*/minecraft-client.jar")) if casa.is_dir() else []
        if hallados:
            return hallados[-1]
        destino = CACHE / f"cliente-{VERSION_JAVA}.jar"
        if destino.is_file():
            return destino
        try:
            def pide(u):
                with urllib.request.urlopen(u, timeout=120) as r:
                    return r.read()
            lista = json.loads(pide("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
            version = json.loads(pide(next(v["url"] for v in lista["versions"] if v["id"] == VERSION_JAVA)))
            destino.parent.mkdir(parents=True, exist_ok=True)
            destino.write_bytes(pide(version["downloads"]["client"]["url"]))
            return destino
        except (OSError, StopIteration, KeyError):
            return None

    def glifo(self, ch):
        """(dibujo, alto sobre la línea, avance, si lleva sus colores) de una letra, en puntos."""
        if ch in self.glifos:
            return self.glifos[ch]
        if ch in " \u00a0":
            g = (None, 0, 4, False)
        elif ch == "·":
            # La única que se ha visto distinta de la de Java en las capturas: una rayita corta y muy separada.
            im = Image.new("L", (5, 5))
            im.paste(255, (3, 4, 5, 5))
            g = (im, 7, 6, False)
        elif 0xE000 <= ord(ch) <= 0xF8FF:
            g = self.especial(ord(ch))
        elif ch in self.letras:
            hoja, caja, sube = self.letras[ch]
            im = hoja.crop(caja)
            caja = im.getbbox()
            ancho = caja[2] if caja else 0
            g = (im.crop((0, 0, ancho, im.height)) if ancho else None, sube, ancho + 1, False)
        else:
            im = Image.new("L", (6, 8), 255)
            im.paste(0, (1, 1, 5, 7))
            g = (im, 7, 7, False)
            self.v.avisos("", f"la letra «{ch}» (U+{ord(ch):04X}) no está en la fuente")
        self.glifos[ch] = g
        return g

    def especial(self, n):
        """Las de font/glyph_XX.png: 16 por 16 casillas, un punto por píxel, centradas en la línea. Ocupan hasta su última columna pintada, sin hueco detrás."""
        pagina = n >> 8
        if pagina not in self.hojas:
            f = self.v.f.paquete / f"font/glyph_{pagina:02X}.png"
            self.hojas[pagina] = Image.open(f).convert("RGBA") if f.is_file() else None
            if self.hojas[pagina] is None:
                self.v.avisos("", f"las letras U+{pagina:02X}00 son de font/glyph_{pagina:02X}.png, que no está en el paquete")
        hoja = self.hojas[pagina]
        if hoja is None:
            return Image.new("RGBA", (8, 8), (255, 0, 255, 255)), 7, 9, True
        lado = hoja.width // 16
        x, y = n % 16 * lado, (n & 255) // 16 * lado
        im = hoja.crop((x, y, x + lado, y + lado))
        caja = im.getbbox()
        return im.crop((0, 0, caja[2], lado)) if caja else None, lado / 2 + 3.5, caja[2] if caja else 0, True

    # --- Medir

    def escala(self, c):
        return LETRA.get(c.p.get("font_size", "normal"), 1) * numero(c.bolsa.get("#font_scale_factor", c.p.get("font_scale_factor", 1)))

    def texto(self, c):
        t = self.v.propiedad(c, "#text")
        if "#text" not in c.bolsa:
            t = c.p.get("text", "")
            if isinstance(t, str) and t.startswith("#"):
                # Sin enlace propio vale el de quien la contiene y, si no, el dato global: así pone el texto el formulario de serie.
                n, clave = c, t
                while n is not None and clave not in n.bolsa:
                    n = n.padre
                t = n.bolsa[clave] if n is not None else self.v.globales.get(clave, "")
        return texto_de(t).replace("\\n", "\n").replace("%%", "%")

    @staticmethod
    def trocear(texto):
        """[(letra, color, negrita, cursiva)], sin los códigos §."""
        r, color, negrita, cursiva, i = [], None, False, False, 0
        while i < len(texto):
            ch = texto[i]
            if ch == "§" and i + 1 < len(texto):
                k = texto[i + 1].lower()
                if k in COLORES:
                    color = COLORES[k]
                elif k == "l":
                    negrita = True
                elif k == "o":
                    cursiva = True
                elif k == "r":
                    color, negrita, cursiva = None, False, False
                i += 2
                continue
            r.append((ch, color, negrita, cursiva))
            i += 1
        return r

    def largo(self, letras):
        return sum(self.glifo(l[0])[2] + l[2] for l in letras)

    def parte(self, letras, ancho):
        """En renglones, por palabras. Una palabra que no cabe se corta con un guion."""
        filas = [[]]
        for l in letras:
            if l[0] == "\n":
                filas.append([])
            else:
                filas[-1].append(l)
        if ancho is None:
            return filas
        r = []
        for f in filas:
            fila, palabra = [], []
            for l in f + [None]:
                if l is not None and l[0] != " ":
                    palabra.append(l)
                    continue
                if fila and self.largo(fila + palabra) - 1 > ancho:
                    while fila and fila[-1][0] == " ":
                        fila.pop()
                    r.append(fila)
                    fila = []
                while not fila and len(palabra) > 1 and self.largo(palabra) - 1 > ancho:
                    n = len(palabra) - 1
                    while n > 1 and self.largo(palabra[:n]) + 5 > ancho:
                        n -= 1
                    r.append(palabra[:n] + [("-", *palabra[n - 1][1:])])
                    palabra = palabra[n:]
                fila += palabra + ([l] if l is not None else [])
                palabra = []
            r.append(fila)
        return r

    def alto(self, c, n):
        # line_padding va detrás de cada renglón, también del último: medido en una captura.
        return max(0, n * (RENGLON * self.escala(c) + numero(c.p.get("line_padding", 0))))

    def mide(self, c, e):
        """El tamaño «default» de una etiqueta: el de su texto."""
        k = self.escala(c)
        if e == 0:
            tope = self.v.limite(c, 0, "max_size")
            filas = self.parte(self.trocear(self.texto(c)), None if tope is None else tope / k)
            return max([0] + [self.largo(f) for f in filas]) * k
        return self.alto(c, len(self.parte(self.trocear(self.texto(c)), self.v.tam(c, 0) / k)))

    def recortadas(self, c):
        """Los renglones que se ven: si no caben de alto, el último acaba en puntos suspensivos."""
        k, ancho = self.escala(c), self.v.tam(c, 0)
        filas = self.parte(self.trocear(self.texto(c)), ancho / k + .01)
        alto, paso = self.v.tam(c, 1), RENGLON * k + numero(c.p.get("line_padding", 0))
        caben = max(1, int((alto + .01) // paso))
        if len(filas) > caben:
            filas = filas[:caben]
            fila = filas[-1]
            puntos = [(".", *(fila[-1][1:] if fila else (None, False, False)))] * 3
            while fila and self.largo(fila + puntos) - 1 > ancho / k:
                fila.pop()
            filas[-1] = fila + puntos
        return filas

    # --- Pintar

    def pinta(self, fondo, c, x, y, corte, alfa):
        k, e = self.escala(c), self.v.escala
        s, ancho = k * e, self.v.tam(c, 0)
        como = c.p.get("text_alignment") or {0: "left", .5: "center", 1: "right"}[ANCLAS.get(c.p.get("anchor_from", "center"), (.5, 0))[0]]
        base = self.v.color(c.bolsa.get("#color", c.p.get("color")))
        sombra = verdad(c.p.get("shadow", False))
        filas = self.recortadas(c)
        raras = dict.fromkeys(l[0] for f in filas for l in f if l[0] not in EN_LA_HOJA and l[0] != "\u00a0" and not 0xE000 <= ord(l[0]) <= 0xF8FF)
        if raras:
            self.v.avisos.nota(c.propio or "", f"«{''.join(l[0] for l in filas[0])[:24]}» lleva «{' '.join(raras)}», que no está en la hoja de Bedrock: el juego lo dibujará entero con la letra fina")
        for fila in filas:
            sobra = ancho - (self.largo(fila) - 1) * k
            px = x + (sobra / 2 if como == "center" else sobra if como == "right" else 0)
            for pasada in ((True, False) if sombra else (False,)):
                cx = px + (k if pasada else 0)
                for ch, color, negrita, cursiva in fila:
                    im, sube, avance, suyos = self.glifo(ch)
                    if im is not None and not (suyos and pasada):
                        arriba = y + (k if pasada else 0) + (1 + 7 - sube) * k
                        X, Y = round(cx * e), round(arriba * e)
                        W, H = max(1, round((cx + im.width * k) * e) - X), max(1, round((arriba + im.height * k) * e) - Y)
                        g = im.resize((W, H), Image.Resampling.NEAREST)
                        if suyos:
                            if alfa < 1:
                                g.putalpha(g.getchannel("A").point(lambda v: round(v * alfa)))
                            pegar(fondo, g, X, Y, corte)
                        else:
                            tinta = (*(color or base[:3]), 255)
                            if pasada:
                                tinta = (*(v // 4 for v in tinta[:3]), 255)
                            if cursiva:
                                g = g.transform((W + round(2 * s), H), Image.Transform.AFFINE, (1, .2, -.2 * H, 0, 1, 0))
                            a = alfa * base[3] / 255
                            g = g.point(lambda v: round(v * a)) if a < 1 else g
                            pieza = Image.new("RGBA", g.size, tinta)
                            pieza.putalpha(g)
                            pegar(fondo, pieza, X, Y, corte)
                            if negrita:
                                pegar(fondo, pieza, round((cx + k) * e), Y, corte)
                    cx += (avance + negrita) * k
            y += RENGLON * k + numero(c.p.get("line_padding", 0))


# --- Revisar el paquete --------------------------------------------------------------------------------------

def revisar(ficheros, avisos):
    """Los fallos que se ven sin dibujar nada, en todos los ficheros de ui del paquete."""
    de_mojang = set()
    for nombre in ("server_form", "hud_screen"):
        for b in vistas_propias(ui_de_serie(nombre) or {}):
            de_mojang.add((str(b.get("source_property_name")), str(b.get("target_property_name"))))

    def expresion(v):
        try:
            for d in arbol_de(v)[1]:
                avisos(v, f"{d}. {v}")
            if re.search(r"#\w+\s*\*\s*1(\.0)?\b", v):
                avisos.nota(v, f"según la wiki, (#texto * 1) ya no pasa a número en las últimas versiones y (0 + #texto) sí. {v}")
        except MalFormada as e:
            avisos(v, f"expresión mal formada, que congela el juego: {e}. {v}")

    def control(ref, donde, espacio):
        if "$" not in ref and ficheros.busca(ref, espacio) is None:
            avisos(donde, f"no existe el control «{ref}»")

    def mira(o, espacio, clave=""):
        if isinstance(o, list):
            for x in o:
                mira(x, espacio, clave)
        elif isinstance(o, dict):
            for k, v in o.items():
                if isinstance(v, dict) and "@" in k:
                    sitio = next((x.sitio.rsplit("/", 1)[0] for x in v.values() if isinstance(x, Propia)), k)
                    control(partir(k)[1], sitio + ("" if sitio != k else ""), espacio)
                if k == "control_ids" and isinstance(v, dict):
                    for r in v.values():
                        control(partir(r)[1] if "@" in r and not r.startswith("@") else r, r, espacio)
                    continue
                mira(v, espacio, k)
            for b in vistas_propias(o, False):
                if (str(b.get("source_property_name")), str(b.get("target_property_name"))) not in de_mojang:
                    avisos(b["source_property_name"], "enlace de vista que lee una propiedad que este mismo control recibe por otro enlace: "
                           f"tiene que leerla de otro control, con source_control_name. {b['source_property_name']}")
        elif isinstance(o, Propia):
            if clave in ("grid_item_template", "control_name"):
                control(o, o, espacio)
            elif clave.startswith("$") and re.fullmatch(r"@?(\w+)\.\w+", o) and o.lstrip("@").split(".")[0] in {*ESPACIOS, *ficheros.propios}:
                control(o, o, espacio)
            elif o.startswith("textures/ui/calvos/") or o.startswith("textures/") and (ficheros.paquete / o).parent.is_dir():
                if not any((ficheros.paquete / (o + e)).is_file() for e in ("", ".png", ".tga", ".jpg")) and (o.startswith("textures/ui/calvos/") or ficheros.textura(o) is None):
                    avisos(o, f"no existe la textura «{o}»")
            elif clave in ("source_property_name", "binding_name", "requires", "visible", "ignored", "enabled") or o.startswith("(") and clave != "text":
                if o.startswith("("):
                    expresion(o)
                elif clave in ("source_property_name", "binding_name") and re.search(r"[ =<>()]", o):
                    avisos(o, f"una expresión va entre paréntesis: {o}")
    for espacio, lista in ficheros.propios.items():
        for d in lista:
            for k, v in d.items():
                if isinstance(v, dict):
                    mira({k: v}, espacio)


def vistas_propias(o, honda=True):
    """Los enlaces de vista sin source_control_name que leen lo que trae otro enlace de su mismo control."""
    if isinstance(o, list):
        for x in o if honda else ():
            yield from vistas_propias(x)
    elif isinstance(o, dict):
        lista = o.get("bindings")
        if isinstance(lista, list):
            lista = [b for b in lista if isinstance(b, dict)]
            llegan = {str(b.get("binding_name_override") or b.get("binding_name")) for b in lista if b.get("binding_type", "global") not in ("view", "none")}
            for b in lista:
                if b.get("binding_type") == "view" and not b.get("source_control_name") and llegan & set(re.findall(r"#\w+", str(b.get("source_property_name")))):
                    yield b
        for k, v in o.items() if honda else ():
            yield from vistas_propias(v)


# --- Los datos -----------------------------------------------------------------------------------------------

def datos_de_formulario(visor, d):
    g, filas = visor.globales, []
    g.update({"#title_text": d.get("titulo", ""), "#form_text": d.get("texto", ""), "#submit_button_visible": True, "#submit_text": d.get("enviar", "Enviar"), "#close_button_visible": True})
    if "casillas" in d:
        for q in d["casillas"]:
            q = {"tipo": "label", "texto": q} if isinstance(q, str) else q
            t, v, o = q.get("texto", ""), q.get("valor"), q.get("opciones", [])
            v = 0 if v is None and q["tipo"] in ("dropdown", "slider") else v
            fila = {"tipo": q["tipo"], "#custom_text": t, "#custom_toggle_enabled": True, "#custom_input_enabled": True, "#custom_slider_enabled": True, "#custom_tooltip_text": ""}
            fila.update({"#custom_toggle_state": bool(v), "#custom_input_text": texto_de(v) if v else "", "#custom_placeholder_text": q.get("ejemplo", ""),
                         "#dropdown_option_text": o[int(v)] if o and isinstance(v, int) and not isinstance(v, bool) else "", "#custom_dropdown": False, "#custom_dropdown_length": 0})
            if q["tipo"] == "slider":
                bajo, alto = q.get("minimo", 0), q.get("maximo", 100)
                fila.update({"#custom_slider_text": f"{t}: {texto_de(v)}", "#custom_slider_value": (numero(v) - bajo) / max(1, alto - bajo), "#custom_slider_text_value": texto_de(v)})
            filas.append(fila)
        visor.colecciones["custom_form"] = filas
        g["#custom_form_length"] = len(filas)
        visor.crear_en = {"server_form_factory": ["custom_form"]}
    else:
        for b in d.get("botones", []):
            b = {"texto": b} if isinstance(b, str) else {"texto": b[0], "textura": b[1] if len(b) > 1 else ""} if isinstance(b, list) else b
            filas.append({"tipo": b.get("tipo", "button"), "#form_button_text": b.get("texto", ""), "#form_button_texture": b.get("textura") or "", "#form_button_texture_file_system": "InUserPackage"})
        visor.colecciones["form_buttons"] = filas
        g["#form_button_contents"] = g["#form_button_length"] = len(filas)
        visor.crear_en = {"server_form_factory": ["long_form"]}
    return "server_form.main_screen_content"


def datos_del_hud(visor, d):
    g = visor.globales
    # El hueco del muñeco (50 puntos) está siempre, se vea o no: en las capturas las coordenadas empiezan a esa altura.
    g.update({"#hud_visible": True, "#hud_visible_not_centered": True, "#hud_visible_centered": False, "#paper_doll_visible": True})
    visor.crear_en = {}
    if "#hud_title_text_string" in d or "#hud_subtitle_text_string" in d:
        g.setdefault("#hud_title_text_string", "")
        g.setdefault("#hud_subtitle_text_string", "")
        visor.crear_en["hud_title_text_factory"] = ["hud_title_text"]
    if "#tip_text" in d:
        visor.crear_en["hud_tip_text_factory"] = ["hud_tip_text"]
    if "$actionbar_text" in d:
        visor.crear_en["hud_actionbar_text_factory"] = ["hud_actionbar_text"]
    jefes = [{"texto": j} if isinstance(j, str) else {"texto": j[0], "valor": j[1]} if isinstance(j, list) else j for j in d.get("jefes", [])]
    visor.colecciones["boss_bars"] = [{"#bossName": j["texto"], "#boss_name": j["texto"], "#bar_visible": True, "#progress_bar_visible": True, "#progress_bar_total_amount": 1.0,
                                       "#progress_bar_current_amount": float(j.get("valor", 1)), "#progress_percentage": 1 - float(j.get("valor", 1)), "#bar_color": j.get("color", [1.0, 1.0, 1.0])} for j in jefes]
    g["#boss_grid_dimension"] = [1, len(jefes)]
    g.update({"#editor_chat_visible": True})
    visor.colecciones["chat_text_grid"] = [{"#chat_text": t} for t in d.get("chat", [])]
    visor.crear_en["chat_item_factory"] = [("chat_item", {}, ("chat_text_grid", i)) for i in range(len(d.get("chat", [])))]
    return "hud.hud_content"


def datos_de_pantalla(visor, d):
    """Un cofre u otra ventana con casillas. En un móvil, el inventario y la mano van juntos en una sola lista."""
    o = {"container_items": [], "inventory_items": [], "hotbar_items": [], **d.get("objetos", {})}
    cuantas = {"large_chest": 54, "small_chest": 27}.get(d["pantalla"], 27)
    tamanos = {"container_items": cuantas, "inventory_items": 27, "hotbar_items": 9}
    o["combined_hotbar_and_inventory_items"] = [*o["hotbar_items"], *[None] * (9 - len(o["hotbar_items"])), *o["inventory_items"]]
    tamanos["combined_hotbar_and_inventory_items"] = 36
    for nombre, lista in o.items():
        filas = []
        for n in range(max(tamanos.get(nombre, 0), len(lista))):
            q = lista[n] if n < len(lista) else None
            q = [q] if isinstance(q, str) else q or ["", 0]
            hay = len(q) > 1 and q[1] > 1
            filas.append({"textura": q[0], "#inventory_stack_count": str(q[1]) if hay else "", "#hover_text": q[2] if len(q) > 2 else "", "#is_selected_slot": False, "#visible": True})
        visor.colecciones[nombre] = filas
    visor.variables.setdefault("$container_title", d.get("titulo", ""))
    visor.globales.update({"#close_button_visible": True})
    visor.crear_en = {}
    if "." in d["pantalla"]:
        return d["pantalla"]
    return ("pocket_containers." if visor.tactil else "chest.") + d["pantalla"] + "_panel"


def dibujar(datos, ancho=640, alto=360, escala=3, desplazar=0, fondo=None, estado=None, tactil=False, paquete=PAQUETE, avisos=None, notas=None):
    """La imagen de unos datos. Los fallos se añaden a la lista `avisos` y lo que conviene mirar, a `notas`, si se dan."""
    v = Visor(paquete, ancho, alto, escala, desplazar, estado, tactil)
    revisar(v.f, v.avisos)
    d = datos.get("hud", datos)
    for k, x in {**datos, **d}.items():
        if k[0] == "#":
            v.globales[k] = x
        elif k[0] == "$":
            v.variables[k] = x
    ref = datos_del_hud(v, d) if "hud" in datos else datos_de_pantalla(v, datos) if "pantalla" in datos else datos_de_formulario(v, datos)
    v.globales.update({k: x for k, x in d.items() if k[0] == "#"})
    raiz = v.monta(ref, d)
    if "pantalla" in datos:
        v.objetos(raiz)
    v.pon_estados(raiz)
    v.desplaza(raiz)
    tam = round(ancho * escala), round(alto * escala)
    if fondo is None:
        lienzo = Image.new("RGBA", tam, (92, 110, 134, 255))
    else:
        im = (fondo if isinstance(fondo, Image.Image) else Image.open(fondo)).convert("RGBA")
        k = max(tam[0] / im.width, tam[1] / im.height)
        im = im.resize((math.ceil(im.width * k), math.ceil(im.height * k)), Image.Resampling.LANCZOS)
        x, y = (im.width - tam[0]) // 2, (im.height - tam[1]) // 2
        lienzo = im.crop((x, y, x + tam[0], y + tam[1]))
    v.pinta(raiz, lienzo)
    if avisos is not None:
        avisos.extend(v.avisos.lista)
    if notas is not None:
        notas.extend(v.avisos.notas)
    dibujar.ultimo = v
    return lienzo.convert("RGB")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("datos")
    p.add_argument("salida")
    p.add_argument("--ancho", type=float, default=640)
    p.add_argument("--alto", type=float, default=360)
    p.add_argument("--escala", type=float, default=3)
    p.add_argument("--desplazar", type=float, default=0, help="cuántos puntos se ha bajado la lista")
    p.add_argument("--fondo", help="una captura del juego para ponerla detrás")
    p.add_argument("--estado", help="hover:N, pressed:N, hover:nombre o, para un interruptor, elegido:nombre; varios, separados por comas")
    p.add_argument("--tactil", action="store_true", help="como en un móvil")
    p.add_argument("--paquete", default=PAQUETE, help="otra carpeta de paquete")
    p.add_argument("--arbol", action="store_true", help="escribe también cada control con su sitio y su tamaño en puntos")
    p.add_argument("--estricto", action="store_true", help="código de salida 1 si hay avisos")
    a = p.parse_args()
    avisos, notas = [], []
    im = dibujar(json.loads(Path(a.datos).read_text(encoding="utf-8")), a.ancho, a.alto, a.escala, a.desplazar, a.fondo, a.estado, a.tactil, a.paquete, avisos, notas)
    im.save(a.salida)
    if a.arbol:
        print(dibujar.ultimo.arbol(dibujar.ultimo.raiz))
    for x in avisos:
        print("AVISO", x, file=sys.stderr)
    for x in notas:
        print("nota ", x, file=sys.stderr)
    if a.estricto and avisos:
        sys.exit(1)


if __name__ == "__main__":
    main()
