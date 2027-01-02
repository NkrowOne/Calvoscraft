"""
Las máquinas grandes del Casino en Bedrock: lo que se mueve en la Megaloot, La Veta, La Caída, El Cohete, La Torre y La Garra, y las cifras que flotan encima. Lo llama generar_bedrock.py.
El servidor solo dice qué sale; los movimientos los hace el juego con las mismas cuentas que MaquinaMegaloot.java y las demás de ciudad/Maquina*.java, y de ahí se leen los números.
Lo que está quieto va con las demás esculturas: ver OBRAS.
"""
import re

from PIL import Image, ImageDraw

import generar_bedrock as g
from generar_bedrock import BEDROCK, RAIZ, SALA, Atlas, P, brillo, cubos, entidad, esculpida, fuente, geometria, guardar, luce, mismo_hueco, r

CIUDAD, JUEGO = (RAIZ / f"mod/src/main/java/gg/calvos/craft/{q}" for q in ("ciudad", "juego"))
TIC = "v.t"


def numeros(clase, *nombres, carpeta=CIUDAD):
    """Los de esas constantes: un número o, si son varios, una lista."""
    java = (carpeta / f"{clase}.java").read_text()
    sale = []
    for n in nombres:
        q = re.search(rf"\b{n} = (?:\{{([^}}]+)\}}|([^;,]+))", java)
        sale.append([float(v.strip(" FD")) for v in q[1].split(",")] if q[1] else float(q[2].strip(" FD")))
    return sale


#: Los cuerpos y cuánto se agrandan.
OBRAS = [(f"casino/{n}", numeros(c, "TALLA")[0] / numeros(c, "CABE")[0]) for n, c in (("mega", "MaquinaMegaloot"), ("veta", "MaquinaVeta"), ("caida", "MaquinaCaida"), *((q, "Recreativa") for q in ("cohete", "torre", "garra")))]
OBRAS += [(f"casino/{q}_remate", numeros("Recreativa", "TALLA")[0] * numeros("Recreativa", "REMATE")[0]) for q in ("cohete", "torre", "garra")]

entre = lambda v: f"math.clamp({v}, 0, 1)"
suave = lambda v: f"({v} * {v} * (3 - 2 * {v}))"


def al_cambiar(clave, inicio, cambio):
    """Lo que se hace al aparecer y cada vez que cambia esa propiedad. «v.t» son los tics desde entonces."""
    return [f"v.listo == 0 ? {{ v.listo = 1; v.clave = {P(clave)}; v.desde = -1000; {inicio} }};",
            f"v.clave != {P(clave)} ? {{ v.clave = {P(clave)}; v.desde = q.life_time; {cambio} }};",
            f"{TIC} = (q.life_time - v.desde) * 20;"]


def pintor(formas="Geometry.todo", dibujo="Texture.todo", **mas):
    return {"geometry": formas, "materials": [{"*": "Material.default"}], "textures": [dibujo], **mas, **brillo(1, 1)}


def textos():
    """Lo que dicen siempre igual, para globos(): los premios de la Megaloot y lo que se multiplica en La Veta."""
    java = (JUEGO / "Megaloot.java").read_text()
    lista = []
    niveles = re.findall(r'new Nivel\("([^"]+)", "(&\w)", 0x\w+, \d+, (\d+), List\.of\((.+?)\)\)[,\n]', java)
    assert len(niveles) == 5
    for i, (nombre, color, monedas, objetos) in enumerate(niveles):
        premios = [f"+{millares(int(monedas))}¤"]
        for cuantos, cual in re.findall(r'new Premio\([\w.]+, (\d+), "([^"]+)"', objetos):
            premios.append(cual[0].upper() + cual[1:] if cuantos == "1" else f"{cuantos} {cual}")
        lista += [(f"{color}&l{nombre}\n&f{p}", 1.3 if i >= 3 else 1.1, True) for p in premios]
    return lista + [(f"&6&lx{int(v)}", 1.1, True) for v in numeros("Veta", "CAIDAS", carpeta=JUEGO)[0] if v > 1]


def millares(n):
    """Como Texto.numero."""
    return str(n) if n < 10000 else f"{n // 1000} {n % 1000:03d}"


# --- La Megaloot -----------------------------------------------------------------------------------------------------


def megaloot():
    clase = "MaquinaMegaloot"
    talla, cabe, hunde, abierta, sale, entre_ellos, alto_rodillo, frena = numeros(clase, "TALLA", "CABE", "HUNDE", "ABIERTA", "SALE", "ENTRE", "RODILLO", "FRENA")
    para, pasan, bisagra, queda, dentro, fuera, rayos = numeros(clase, "PARA", "PASAN", "BISAGRA", "QUEDA", "DENTRO", "FUERA", "RAYOS")
    cierra, siguen, espera, tiembla, abre, asoma, se_va, epico = numeros(clase, "CIERRA", "SIGUEN", "ESPERA", "TIEMBLA", "ABRE", "ASOMA", "SE_VA", "EPICO")
    escala, nivel = talla / cabe, P("nivel")
    sitio = lambda lado, alto, delante: (r(lado * talla), r((alto - 24 / cabe) * talla), r(-delante * talla))
    atlas, huesos = Atlas(), [{"name": "todo", "pivot": [0, 0, 0]}]

    def hueso(nombre, modelo, lugar, tamano, corta=False):
        q = sum(cubos(modelo, atlas, tamano, lugar).values(), [])
        huesos.append({"name": nombre, "parent": "todo", "pivot": list(lugar), "cubes": esculpida(q) if corta else q})

    hueso("tapa", "casino/mega_tapa", sitio(0, *bisagra), escala, True)
    hueso("botin", "casino/mega_botin", (0, 0, 0), escala, True)
    for i in range(5):
        hueso(f"r{i}", f"casino/rodillo_{i}", sitio((i - 2) * entre_ellos, alto_rodillo, sale), escala)
    marcos = sum(cubos("casino/luces_5", atlas, escala).values(), [])
    assert len(marcos) == 5
    huesos += [{"name": f"l{i}", "parent": "todo", "pivot": [0, 0, 0], "cubes": [q]} for i, q in enumerate(marcos)]
    hueso("moneda", "suerte/moneda", (0, 0, 0), 1)
    guardar(BEDROCK / "textures/entity/megaloot/todo.png", atlas.imagen())
    luce(BEDROCK / "textures/entity/megaloot/todo.png", SALA)
    # Los rayos de detrás del premio, translúcidos: van en otra forma con los mismos movimientos.
    hoja = Atlas()
    laminas = sum(cubos("casino/rayos_1", hoja).values(), [])
    formas = [geometria("megaloot.todo", atlas.ancho, atlas.alto, huesos), geometria("megaloot.rayos", hoja.ancho, hoja.alto, [huesos[0], {"name": "rayos", "parent": "todo", "pivot": [0, 0, 0], "cubes": laminas}])]
    for f in formas:
        f["description"].update(visible_bounds_width=9, visible_bounds_height=8, visible_bounds_offset=[0, 0.5, 0])
    guardar(BEDROCK / "models/entity/megaloot.geo.json", {"format_version": "1.12.0", "minecraft:geometry": formas})
    for i in range(1, 5):
        guardar(BEDROCK / f"textures/entity/megaloot/r{i}.png", g.abrir(g.RES / f"textures/item/casino/rayos_{i}.png"))
        luce(BEDROCK / f"textures/entity/megaloot/r{i}.png", SALA)

    inicio, cambio, cuentas = [], [], []
    por_nivel = lambda lista: "(" + "".join(f"{nivel} == {i} ? {v:g} : " for i, v in enumerate(lista[:-1])) + f"{lista[-1]:g})"
    seguidos = "(" + "".join(f"{nivel} == {i} ? {para[i + 1]:g} : " for i in range(3)) + f"{para[4]:g})"
    for i, p in enumerate("abcde"):
        inicio.append(f"v.k{i} = {P(p)}; v.d{i} = v.k{i}; v.h{i} = v.k{i};")
        cambio.append(f"v.d{i} = math.mod(math.round(v.k{i}), 8);")
        cuentas += [f"v.h{i} = {TIC} > 9999 ? v.d{i} : v.d{i} + {pasan[i]:g} + math.mod({P(p)} - v.d{i} + 8, 8);",
                    f"v.p{i} = {i} <= {nivel} + 1 ? {para[i]:g} : {seguidos} + {siguen:g} * ({i} - {nivel} - 1);",
                    f"v.k{i} = v.d{i} + (v.h{i} - v.d{i}) * (1 - math.pow(1 - {entre(f'{TIC} / v.p{i}')}, {frena:g}));"]
    c1, c3 = (float(re.search(q, (CIUDAD / f"{clase}.java").read_text())[1]) for q in (r"\+ ([\d.]+) \* u \* u;", r"1 \+ ([\d.]+) \* u \* u \* u"))
    cuentas += [
        f"v.tiembla = v.p4 + {espera:g};", f"v.abre = v.tiembla + ({nivel} >= {epico:g} ? {tiembla:g} : 0);", f"v.q = {TIC} - v.abre;",
        # La tapa.
        f"t.c = {entre(f'{TIC} / {cierra:g}')}; t.s = {entre(f'v.q / {abre:g}')} - 1;",
        f"v.tapa = {TIC} < {cierra + 2:g} ? 1 - {suave('t.c')} : v.q < 0 ? 0 : 1 + {c3:g} * t.s * t.s * t.s + {c1:g} * t.s * t.s;",
        f"v.vibra = {TIC} >= v.tiembla && v.q < 0 ? (2 + 9 * (1 + v.q / {tiembla:g})) * math.abs(math.sin({TIC} * 90)) : 0;",
        f"v.fuera = {TIC} < {cierra + 2:g} ? 1 - math.min(1, 1.5 * {suave('t.c')}) : v.tapa;",
        # El premio.
        f"t.u = {entre(f'v.q / {asoma:g}')}; v.u = {suave('t.u')}; v.v = {entre(f'(v.q - {asoma:g} - {por_nivel(queda)}) / {se_va:g}')};",
        f"v.alto = {dentro[0]:g} + {fuera[0] - dentro[0]:g} * v.u + 36 * v.u * (1 - v.u) - 5 * v.v * v.v;",
        f"v.delante = {dentro[1]:g} + {fuera[1] - dentro[1]:g} * v.u + 14 * v.v * v.v;",
        f"v.grande = v.q < 0 ? 0 : {entre('v.q / 5')} * math.min(1, (1 - v.v) * 1.6);",
        f"t.r = {entre('(v.q - 3) / 10')} - 1; v.crece = (1 + {c3:g} * t.r * t.r * t.r + {c1:g} * t.r * t.r) * v.grande;",
    ]
    sube = f"(v.alto - {24 / cabe:g}) * {talla:g}"
    huesos_ = {
        "todo": {"rotation": [0, P("giro"), 0]},
        "tapa": {"rotation": [f"-({abierta:g} * v.tapa + v.vibra)", 0, 0]},
        "botin": {"position": [0, f"{hunde * talla:g} * (v.fuera - 1)", 0]},
        **{f"r{i}": {"rotation": [f"v.k{i} * 45", 0, 0]} for i in range(5)},
        "moneda": {"position": [0, sube, f"-v.delante * {talla:g}"], "rotation": [0, f"360 * (1 - v.u) * ({nivel} >= {epico:g} ? 2 : 1) + 24 * math.sin(math.max(0, v.q - {asoma:g}) * 7.45)", 0],
                   "scale": f"{P('monedas')} == 1 ? v.grande * ({nivel} >= {epico:g} ? 0.92 : 0.74) : 0"},
        "rayos": {"position": [0, sube, f"(1.6 - v.delante) * {talla:g}"], "rotation": [0, 0, "v.q * 2.2"], "scale": f"{por_nivel(rayos)} * v.crece"},
    }
    ve = [{"*": True}, {"moneda": f"{P('monedas')} == 1 && v.grande > 0"}, *({f"l{i}": f"{i} <= {nivel} && {TIC} >= v.p{i} && {TIC} < 9999"} for i in range(5))]
    pintores = {"todo": pintor(part_visibility=ve),
                "rayos": {**pintor("Geometry.rayos", f"Array.rayos[math.max(0, {nivel} - 1)]", arrays={"textures": {"Array.rayos": [f"Texture.r{i}" for i in range(1, 5)]}}, part_visibility=[{"*": f"{nivel} > 0 && v.grande > 0"}]),
                          "materials": [{"*": "Material.luz"}]}}
    entidad("megaloot", ["todo", "rayos"], ["todo", *(f"r{i}" for i in range(1, 5))], pintores, {"default": "entity_alphatest", "luz": "entity_alphablend"},
            {"mueve": {"loop": True, "bones": huesos_}}, scripts={"initialize": ["v.listo = 0;"], "pre_animation": al_cambiar("tirada", " ".join(inicio), " ".join(cambio)) + cuentas, "animate": ["mueve"]})


# --- La Veta -----------------------------------------------------------------------------------------------------------


def veta():
    clase = "MaquinaVeta"
    talla, izquierda, abajo, lado, cara, cae, columna, nuevo, brilla, rompe, vacia = numeros(clase, "TALLA", "IZQUIERDA", "ABAJO", "LADO", "CARA", "CAE", "ESPERA_COLUMNA", "ESPERA_NUEVO", "BRILLA", "ROMPE", "VACIA")
    n, mide = 5, lado * 0.985 * talla
    menas = re.findall(r"Blocks\.(\w+_ORE)", (CIUDAD / f"{clase}.java").read_text())
    assert len(menas) == 6
    huesos, bases, mueve, cambio = [{"name": "todo", "pivot": [0, 0, 0]}], [], {"todo": {"rotation": [0, P("giro"), 0]}}, []
    for f in range(n):  # cada fila viene en un número
        for c in range(n):
            i = f * n + c
            x, y, z = (izquierda + lado * (c + 0.5)) * talla, (abajo + lado * (f + 0.5) - 24) * talla, -(cara - lado / 2) * talla
            huesos.append({"name": f"b{i}", "parent": "todo", "pivot": [r(x), r(y), r(z)], "cubes": [{"origin": [r(x - mide / 2), r(y - mide / 2), r(z - mide / 2)], "size": [r(mide)] * 3,
                           "uv": {q: {"uv": [0, 0], "uv_size": [16, 16]} for q in ("north", "south", "east", "west", "up", "down")}}]})
            cifra = lambda que, base: f"math.mod(math.floor({P(que)} / {base ** c}), {base})"
            cambio.append(f"v.m{i} = {cifra(f'hay{f}', 6)}; v.c{i} = {cifra(f'cae{f}', 6)}; v.x{i} = {cifra(f'rompe{f}', 2)}; v.e{i} = {c * columna:g} + {nuevo:g} * math.max(0, {f - n} + {cifra('nuevos', 6)});")
            s = f"math.max(0, {TIC} - v.e{i})"
            mueve[f"b{i}"] = {
                "position": [0, f"{P('fase')} == 0 ? math.max(0, v.c{i} - {cae:g} * {s} * {s}) * {lado * talla:g} : 0", f"{P('fase')} == 2 && v.x{i} ? -{1.6 * talla:g} * v.sale : 0"],
                "scale": f"{P('fase')} == 1 ? 1 - {entre(f'({TIC} - {c * columna:g}) / {vacia - 4:g}')} : {P('fase')} == 2 && v.x{i} ? v.late : 1"}
    guardar(BEDROCK / "models/entity/veta.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("veta.todo", 16, 16, huesos, (4, 5, 1))]})
    # Los minerales son los dibujos de Minecraft: un pintor para cada uno, que solo dibuja los suyos.
    pintores = {m.lower(): pintor(dibujo=f"Texture.{m.lower()}", part_visibility=[{"*": True}, *({f"b{i}": f"v.m{i} == {k}"} for i in range(n * n))]) for k, m in enumerate(menas)}
    cuentas = [f"v.sale = math.min(1, {TIC} / 4);", f"v.late = (1 + 0.1 * v.sale + 0.06 * math.sin({TIC} * 51.6)) * (1 - {entre(f'({TIC} - {brilla:g}) / {rompe:g}')});"]
    todo = " ".join(cambio)
    entidad("veta", ["todo"], {m.lower(): f"textures/blocks/{m.lower()}" for m in menas}, pintores, animaciones={"mueve": {"loop": True, "bones": mueve}},
            scripts={"initialize": ["v.listo = 0;"], "pre_animation": al_cambiar("paso", todo, todo) + cuentas, "animate": ["mueve"]})


# --- La Caída ----------------------------------------------------------------------------------------------------------


def caida():
    clase = "MaquinaCaida"
    talla, cabe, filas, paso, primera, baja, suelo, radio, sale, encima, arriba, entra, salto, cae, queda, bota = numeros(
        clase, "TALLA", "CABE", "FILAS", "PASO_X", "PRIMERA", "BAJA", "SUELO", "RADIO", "SALE", "ENCIMA", "ARRIBA", "ENTRA", "SALTO", "CAE", "QUEDA", "BOTA")
    filas, llega = int(filas), entra + salto * (filas - 1) + cae
    atlas = Atlas()
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}, {"name": "bola", "parent": "todo", "pivot": [0, 0, 0], "cubes": esculpida(sum(cubos("casino/bola", atlas, radio * talla / 3.7).values(), []))},
              {"name": "casilla", "parent": "todo", "pivot": [0, 0, 0], "cubes": sum(cubos("casino/casilla", atlas, talla / cabe).values(), [])}]
    guardar(BEDROCK / "models/entity/caida.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria("caida.todo", atlas.ancho, atlas.alto, huesos, (4, 6, 0))]})
    guardar(BEDROCK / "textures/entity/caida/todo.png", atlas.imagen())
    luce(BEDROCK / "textures/entity/caida/todo.png", SALA)
    lados = [f"math.mod(math.floor({P('camino')} / {2 ** k}), 2)" for k in range(filas)]
    cuentas = [
        f"{TIC} = q.life_time * 20;", f"v.f = math.clamp(math.floor(({TIC} - {entra:g}) / {salto:g}), 0, {filas - 1});", f"v.ultima = v.f == {filas - 1};",
        # A la derecha tantas veces como unos haya hasta su fila, y hacia dónde va ahora.
        "v.van = " + " + ".join(f"(v.f > {k} ? {q} : 0)" for k, q in enumerate(lados[:-1])) + ";", "v.todas = " + " + ".join(lados) + ";",
        "v.va = v.ultima ? v.todas - v.van : " + "".join(f"v.f == {k} ? {q} : " for k, q in enumerate(lados[:-2])) + f"{lados[-2]};",
        f"v.u = {entre(f'({TIC} - {entra:g} - v.f * {salto:g}) / (v.ultima ? {cae:g} : {salto:g})')};",
        f"t.e = {entre(f'{TIC} / {entra:g}')}; t.h = {primera + encima:g} - {baja:g} * v.f;",
        f"v.lado = {TIC} < {entra:g} ? 0 : {paso:g} * (v.van - v.f / 2 + (v.va - 0.5) * math.min(1, v.u * (v.ultima ? 2 : 1)));",
        f"v.alto = {TIC} < {entra:g} ? {arriba:g} + {primera + encima - arriba:g} * t.e * t.e : t.h - (v.ultima ? (t.h - {suelo:g}) * v.u : {baja:g}) * v.u + {4 * bota:g} * v.u * (1 - v.u);",
    ]
    alto_casilla, delante = (float(v) for v in re.search(r"FILAS / 2\.0\), ([\d.]+), ([\d.]+)\)", (CIUDAD / f"{clase}.java").read_text()).groups())
    mueve = {
        "todo": {"rotation": [0, P("giro"), 0]},
        "bola": {"position": [f"v.lado * {talla:g}", f"(v.alto - 24) * {talla:g}", f"-{sale * talla:g}"], "rotation": [0, 0, f"{TIC} * 13"], "scale": entre(f"({llega + queda:g} - {TIC}) / 5")},
        "casilla": {"position": [f"(v.todas - {filas / 2:g}) * {paso * talla:g}", f"{(alto_casilla - 24) * talla:g}", f"-{delante * talla:g}"], "scale": f"{TIC} >= {llega:g} && math.mod({TIC} - {llega:g}, 12) < 6 ? 1 : 0"},
    }
    entidad("caida", ["todo"], ["todo"], {"todo": pintor()}, animaciones={"mueve": {"loop": True, "bones": mueve}}, scripts={"pre_animation": cuentas, "animate": ["mueve"]})


# --- Las cifras --------------------------------------------------------------------------------------------------------


def cifras():
    """El signo, hasta cinco cifras y la moneda, centrados. Como los rótulos, se vuelven hacia quien mira si su giro es 0. A talla 1 ocupan lo mismo que un globo."""
    ancho, alto, dibujos = 2.9, 4.6, {}
    signos = {**{f"c{i}": str(i) for i in range(10)}, "mas": "+", "menos": "-"}
    for n, q in signos.items():
        im = Image.new("RGBA", (80, 128))
        ImageDraw.Draw(im).text((40, 64), q, fill=(255, 255, 255, 255), font=fuente(112), anchor="mm", stroke_width=9, stroke_fill=(22, 18, 32, 255))
        guardar(BEDROCK / f"textures/entity/cifras/{n}.png", im.resize((40, 64), Image.Resampling.LANCZOS))
        dibujos[n] = f"textures/entity/cifras/{n}"
    moneda = g.abrir(g.RES / "textures/gui/monedas/moneda.png")
    lienzo = Image.new("RGBA", (64, 64))
    moneda = moneda.resize((round(moneda.width * 60 / moneda.height), 60), Image.Resampling.LANCZOS)
    lienzo.alpha_composite(moneda, ((64 - moneda.width) // 2, 2))
    guardar(BEDROCK / "textures/entity/cifras/moneda.png", lienzo)
    dibujos["moneda"] = "textures/entity/cifras/moneda"
    for n in dibujos:
        luce(BEDROCK / f"textures/entity/cifras/{n}.png", SALA)
    monedas, resta = P("monedas"), P("resta")
    cuantas = f"({monedas} < 10 ? 0 : {monedas} < 100 ? 1 : {monedas} < 1000 ? 2 : {monedas} < 10000 ? 3 : 4)"
    formas = {}

    def en(puesto, todas, ancha=ancho):
        """Una lámina en ese puesto de una fila de tantas."""
        n = f"p{puesto}_{todas}" + ("m" if ancha != ancho else "")
        formas[n] = geometria(f"cifras.{n}", 16, 16, [{"name": "todo", "pivot": [0, 0, 0], "cubes": [
            {"origin": [r((puesto - (todas - 1) / 2) * ancho - ancha / 2 + (ancha - ancho) / 2), 0.4, 0], "size": [ancha, alto, 0], "uv": {"north": {"uv": [0, 0], "uv_size": [16, 16]}}}]}])
        return f"Geometry.{n}"

    tinte = {q: {**brillo(1, 1)["color"], **{k: f"{resta} == 1 ? {a} : {b}" for k, a, b in (("r", 1, 0.4), ("g", 0.4, 1), ("b", 0.4, 0.42))}} for q in ("signo",)}["signo"]
    pintores = {"signo": {**pintor(f"Array.formas[{cuantas}]", f"{resta} == 1 ? Texture.menos : Texture.mas", arrays={"geometries": {"Array.formas": [en(0, c + 3) for c in range(5)]}}), "color": tinte}}
    for i in range(5):  # desde las unidades
        pintores[f"c{i}"] = {**pintor(f"Array.formas[{cuantas}]", f"Array.cifras[math.mod(math.floor({monedas} / {10 ** i}), 10)]", part_visibility=[{"*": f"{cuantas} >= {i}"}],
                                      arrays={"textures": {"Array.cifras": [f"Texture.c{k}" for k in range(10)]}, "geometries": {"Array.formas": [en(max(c, i) + 1 - i, max(c, i) + 3) for c in range(5)]}}), "color": tinte}
    pintores["moneda"] = pintor(f"Array.formas[{cuantas}]", "Texture.moneda", arrays={"geometries": {"Array.formas": [en(c + 2, c + 3, alto) for c in range(5)]}})
    guardar(BEDROCK / "models/entity/cifras.geo.json", {"format_version": "1.12.0", "minecraft:geometry": mismo_hueco(list(formas.values()))})
    entidad("cifras", list(formas), dibujos, pintores, animaciones={"mirar": {"loop": True, "bones": {"todo": {"rotation": [0, f"{P('giro')} == 0 ? {g.DE_FRENTE} : {P('giro')}", 0], "scale": P("talla")}}}}, scripts={"animate": ["mirar"]})


# --- El Cohete, La Torre y La Garra --------------------------------------------------------------------------------------


def recreativa(nombre, piezas, mueve, cuentas, ve=None):
    """Lo que se mueve en una recreativa. @param piezas el hueso de cada modelo: nombre, dibujo, cuánto se agranda y dónde va, en puntos"""
    talla, atlas = numeros("Recreativa", "TALLA")[0], Atlas()
    huesos = [{"name": "todo", "pivot": [0, 0, 0]}]
    for hueso, modelo, escala, (lado, alto, delante) in piezas:
        lugar = (r(lado * talla), r(alto * talla), r(-delante * talla))
        q = sum(cubos(modelo, atlas, escala, lugar).values(), [])
        huesos.append({"name": hueso, "parent": "todo", "pivot": list(lugar), "cubes": esculpida(q) if len(q) > 1 else q})
    guardar(BEDROCK / f"models/entity/{nombre}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [geometria(f"{nombre}.todo", atlas.ancho, atlas.alto, huesos, (5, 6, 0))]})
    guardar(BEDROCK / f"textures/entity/{nombre}/todo.png", atlas.imagen())
    luce(BEDROCK / f"textures/entity/{nombre}/todo.png", SALA)
    entidad(nombre, ["todo"], ["todo"], {"todo": pintor(**({"part_visibility": [{"*": True}, *ve]} if ve else {}))},
            animaciones={"mueve": {"loop": True, "bones": {"todo": {"rotation": [0, P("giro"), 0]}, **mueve}}}, scripts={"initialize": ["v.listo = 0;"], "pre_animation": cuentas, "animate": ["mueve"]})


def cohete():
    abajo, arriba, sale, mide, sube, curva, crece, llama = numeros("MaquinaCohete", "ABAJO", "ARRIBA", "SALE", "MIDE", "SUBE", "CURVA", "CRECE", "LLAMA")
    talla, fase = numeros("Recreativa", "TALLA")[0], P("fase")
    cuentas = al_cambiar("fase", "", "") + [
        f"v.alto = {fase} == 1 ? {abajo:g} + {arriba - abajo:g} * math.pow({entre(f'{TIC} / {sube:g}')}, {curva:g}) : {abajo:g};",
        f"v.mide = {fase} == 0 ? {entre(f'{TIC} / {crece:g}')} : {fase} == 1 ? 1 : 0;", f"v.gira = {fase} == 1 ? 2.2 * math.sin({TIC} * 28.65) : 0;"]
    recreativa("cohete", [("nave", "casino/nave", mide * talla, (0, 0, 0)), ("llama", "casino/llama", mide * talla, (0, 0, 0))], {
        "nave": {"position": [0, f"(v.alto - 24) * {talla:g}", r(-sale * talla)], "rotation": [0, 0, "-v.gira"], "scale": "v.mide"},
        "llama": {"position": [f"{0.04 * llama * talla:g} * v.gira", f"(v.alto - {24 + llama:g}) * {talla:g}", r(-sale * talla)], "rotation": [0, 0, "-v.gira"],
                  "scale": f"{fase} == 1 ? math.min(1, {TIC} / 5) * (1.05 + 0.25 * math.sin({TIC} * 97.4)) : 0"},
    }, cuentas)


def torre():
    plantas, cofres, izquierda, abajo, ancho, alto, cara, dentro, marco = numeros("MaquinaTorre", "PLANTAS", "COFRES", "IZQUIERDA", "ABAJO", "ANCHO_COFRE", "ALTO_PLANTA", "CARA", "DENTRO", "MARCO")
    talla, cabe = numeros("Recreativa", "TALLA", "CABE")
    piezas, ve = [("marco", "casino/torre_planta", talla / cabe, (izquierda + ancho * 1.5, 0, cara + marco))], [{"marco": f"{P('planta')} > 0"}]
    for f in range(int(plantas)):
        for c in range(int(cofres)):
            hay = f"math.mod(math.floor({P(f'f{f}')} / {3 ** c}), 3)"
            for n, (letra, modelo) in enumerate((("s", "torre_si"), ("n", "torre_no")), 1):
                piezas.append((f"{letra}{f}{c}", f"casino/{modelo}", talla / cabe, (izquierda + ancho * (c + 0.5), abajo + alto * (f + 0.5) - 24, cara + dentro)))
                ve.append({f"{letra}{f}{c}": f"{hay} == {n}"})
    recreativa("torre", piezas, {"marco": {"position": [0, f"({abajo - 24 - alto / 2:g} + {alto:g} * {P('planta')}) * {talla:g}", 0]}}, [], ve)


def garra():
    clase = "MaquinaGarra"
    columnas, primera, separa, tolva, riel, pasea, baja, cuelga, peluche, delante = numeros(clase, "COLUMNAS", "PRIMERA", "ENTRE", "TOLVA", "RIEL", "PASEA", "BAJA", "CUELGA", "PELUCHE", "DELANTE")
    cruza, cae, cierra, sube, lleva, suelta, vuelve = numeros(clase, "CRUZA", "CAE", "CIERRA", "SUBE", "LLEVA", "SUELTA", "VUELVE")
    talla, fase, columnas = numeros("Recreativa", "TALLA")[0], P("fase"), int(columnas)
    escurre = cae + cierra + float(re.search(r"ESCURRE = CAE \+ CIERRA \+ (\d+)", (CIUDAD / f"{clase}.java").read_text())[1])
    derecha = primera + separa * (columnas - 1)
    despacio = lambda v: f"(0.55 * {v} + 0.45 * {suave(v)})"
    z = r(-delante * talla)
    cuentas = al_cambiar("fase", "", "") + [
        f"v.aqui = {primera:g} + {separa:g} * {P('columna')}; v.coge = {P('agarra')};",
        f"t.a = {entre(f'{TIC} / {cruza:g}')}; t.b = math.mod({TIC} / {cruza:g}, 2); t.b = t.b < 1 ? t.b : 2 - t.b;",
        f"t.c = {entre(f'{TIC} / {cae:g}')}; t.d = {entre(f'({TIC} - {cae + cierra:g}) / {sube:g}')}; t.e = {entre(f'({TIC} - {cae + cierra + sube:g}) / {lleva:g}')};",
        f"v.lado = {fase} == 0 ? {tolva:g} : {fase} == 1 ? ({TIC} < {cruza:g} ? {tolva:g} + {derecha - tolva:g} * {despacio('t.a')} : {primera:g} + {derecha - primera:g} * {despacio('t.b')}) : {P('desde')} + (v.aqui - {P('desde')}) * math.min(1, t.c * 3) + ({tolva:g} - v.aqui) * {despacio('t.e')};",
        f"v.alto = {fase} == 2 ? {pasea:g} + {baja - pasea:g} * ({despacio('t.c')} - {despacio('t.d')}) : {pasea:g};",
        f"v.gira = {fase} == 1 ? 5 * math.cos({TIC} * {180 / cruza:g}) : 0;",
        f"v.cerrada = {fase} == 2 && {TIC} >= {cae + 2:g} && {TIC} < (v.coge ? {cae + cierra + sube + lleva:g} : {escurre:g});",
        # El peluche: en la pinza; por la boca, al soltarlo; o de vuelta a su montón, si se escurre.
        f"t.f = {entre(f'({TIC} - {escurre:g}) / {vuelve:g}')}; t.g = {entre(f'({TIC} - {cae + cierra + sube + lleva:g}) / {suelta:g}')}; t.h = {(escurre - cae - cierra) / sube:g}; t.i = {pasea:g} + {baja - pasea:g} * (1 - {despacio('t.h')}) - {cuelga:g};",
        f"v.cuelga = v.coge ? v.alto - {cuelga:g} - (v.alto - {cuelga + 17:g}) * t.g * t.g : {TIC} > {escurre:g} ? t.i + ({baja - cuelga:g} - t.i) * t.f * t.f : v.alto - {cuelga:g};",
        f"v.tuerce = v.coge ? 40 * t.g : 26 * t.f;", f"v.seve = {fase} == 2 && {TIC} >= {cae + 2:g} && (v.coge ? t.g < 0.85 : t.f < 1);",
        f"v.largo = math.max(0.5, {riel - 2.6:g} - v.alto);"]
    sitio = lambda alto, lado="v.lado": [f"{lado} * {talla:g}", f"({alto} - 24) * {talla:g}", z]
    mueve = {"abierta": {"position": sitio("v.alto"), "rotation": [0, 0, "-v.gira"]}, "cerrada": {"position": sitio("v.alto"), "rotation": [0, 0, "-v.gira"]},
             "cable": {"position": sitio(f"{riel:g} - v.largo / 2"), "scale": [1, "v.largo", 1]},
             **{f"p{i}": {"position": sitio("v.cuelga", f"(v.coge || {TIC} <= {escurre:g} ? v.lado : v.aqui)"), "rotation": [0, 0, "-v.tuerce"]} for i in range(columnas)}}
    recreativa("garra", [("abierta", "casino/pinza", talla, (0, 0, 0)), ("cerrada", "casino/pinza_cierra", talla, (0, 0, 0)), ("cable", "casino/garra_cable", talla, (0, 0, 0)), *((f"p{i}", f"casino/peluche_{i}", peluche * talla, (0, 0, 0)) for i in range(columnas))],
               mueve, cuentas, [{"abierta": "!v.cerrada"}, {"cerrada": "v.cerrada"}, *({f"p{i}": f"v.seve && {P('columna')} == {i}"} for i in range(columnas))])


FIGURAS = ("megaloot", "caida", "cifras", "cohete", "torre", "garra")


def todas():
    for f in (megaloot, veta, caida, cifras, cohete, torre, garra):
        f()
