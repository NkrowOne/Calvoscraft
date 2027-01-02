#!/usr/bin/env python3
"""Modelo de la economía: lo que gana cada tipo de jugador, en qué se reparte y cuánto tarda en cada compra.

    python3 herramientas/pruebas/economia.py            # todas las tablas
    python3 herramientas/pruebas/economia.py --comprobar # solo las reglas; termina con error si alguna no se cumple

Los importes se leen del código: si alguno cambia de sitio, el programa se detiene y lo dice. Los minutos son estimados.
Lo que aún no está en esta rama va en EN_CAMINO; en cuanto llegue al código, se borra de ahí.
"""
import datetime, json, pathlib, re, statistics, sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
JUEGO = RAIZ / "mod/src/main/java/gg/calvos/craft/juego"
textos = {}


def fuente(archivo):
    if archivo not in textos:
        textos[archivo] = (JUEGO / archivo).read_text(encoding="utf-8")
    return textos[archivo]


def numero(archivo, constante):
    m = re.search(r"\b" + constante + r" = ([\d_]+)", fuente(archivo))
    if not m:
        sys.exit(f"No encuentro {constante} en {archivo}: actualiza economia.py.")
    return int(m[1].replace("_", ""))


def numeros(archivo, constante):
    m = re.search(r"\b" + constante + r" = \{([\d_, ]+)\}", fuente(archivo))
    if not m:
        sys.exit(f"No encuentro {constante} en {archivo}: actualiza economia.py.")
    return [int(n.replace("_", "")) for n in m[1].split(",")]


def todos(archivo, patron, minimo=1):
    r = re.findall(patron, fuente(archivo))
    if len(r) < minimo:
        sys.exit(f"No encuentro «{patron}» en {archivo}: actualiza economia.py.")
    return r


# ---- Ingresos -------------------------------------------------------------------------------------------------------

IVY, RECADOS, CAPITULO_AL_DIA = numero("Encargos.java", "PAGA"), numero("Recados.java", "PAGA") + numero("Recados.java", "PAGA_LARGO"), 4
SERIE = json.loads((RAIZ / "mod/src/main/resources/calvoscraft/serie.json").read_text(encoding="utf-8"))["paga"]
SEMANAL, SEMANAL_EXTRA, SEMANAL_BASTAN = numero("Semana.java", "PAGA"), numero("Semana.java", "EXTRA"), numero("Semana.java", "BASTAN")
SEMANAL_SERVIDOR, SEMANALES = numero("Semana.java", "PAGA_SERVIDOR"), numero("Semana.java", "TAREAS")
TOPE_JUEGOS, TOPE_VENTAS = numero("Marcador.java", "TOPE"), numero("Mercado.java", "TOPE")

# Lo que llega con la próxima actualización, con el hilo que lo lleva. Son importes acordados, no leídos del código.
EN_CAMINO = {}
TOPE_MUNDO, MUNDO_MINUTO = numero("Explora.java", "TOPE"), 4.5  # máximo diario por explorar en supervivencia, y lo que da cada minuto, además del botín
# Las recompensas difíciles, de 300 a 450 (Edgar, 1-1-2027): una vez al día cada una y aparte de los máximos.
# Uno de cada dos cabecillas lleva un mapa: unos 23 minutos hasta dar con él y 8 hasta abrir el cofre. De media, cuatro guardianes.
TESORO, MINUTOS_TESORO = numero("Tesoros.java", "PAGA") + numero("Tesoros.java", "POR_GUARDIAN"), 31
MINUTOS_PARTIDA = 5
# Lo que da de media cada minuto de los juegos que se votan, entre cuatro: uno gana, otro queda segundo y dos participan. Ganar da más desde la 2.3 (Edgar, 1-1-2027).
JUEGOS_MINUTO = (numero("Juegos.java", "PAGA_GANAR") + numero("Juegos.java", "PAGA_SEGUNDO") + 2 * numero("Juegos.java", "PAGA_JUGAR")) / 4 / MINUTOS_PARTIDA
# Construir en una parcela: una vez al día, a quien construye ese rato.
JORNAL, JORNAL_MINUTOS = numero("Jornal.java", "PAGA"), numero("Jornal.java", "MINUTOS")
# En el concurso se cobra por presentar una obra o por ayudar en la de un amigo, no por las dos cosas. Y por votar, aparte.
AYUDAR, CONCURSO = numero("Concurso.java", "AYUDAR"), max(numero("Concurso.java", "PARTICIPAR"), numero("Concurso.java", "AYUDAR")) + numero("Concurso.java", "VOTAR")
# Asalto 300-600, caza 200-800, torneo 300-1000 y concurso.
EVENTOS = {"3 h": 300, "7 h, construyendo": CONCURSO, "7 h": 1000, "21 h": 2400}
# Globos de carga en los que ayuda y días en que vence a los esbirros, a la semana (supuesto). Lo demás que dan entra en el máximo de los juegos.
GLOBO, GLOBOS = numero("Carga.java", "PREMIO"), {"3 h": 0, "7 h, construyendo": 0, "7 h": 0.5, "21 h": 3}
ESBIRROS, VICTORIAS = numero("Juegos.java", "PAGA_ESBIRROS"), {"3 h": 0.5, "7 h, construyendo": 0, "7 h": 1, "21 h": 4}
# Jefes de mazmorra a la semana (supuesto): cada uno pide bajar una mazmorra entera distinta. De 0 a 1 quien juega 7 horas. No entran en el máximo de explorar.
JEFE, JEFES = numero("JefeMazmorra.java", "PAGA"), {"3 h": 0, "7 h, construyendo": 0, "7 h": 0.5, "21 h": 3}

# La guardia de la fortaleza, a solas y en grupo: lo que da cada minuto, con la espera. Entra en el máximo diario de los juegos.
GUARDIA = numero("Oleadas.java", "OLEADAS") * numero("Guardia.java", "POR_OLEADA")
GUARDIA_GRUPO, MINUTOS_GUARDIA = GUARDIA * numero("Guardia.java", "EN_GRUPO"), 6.5  # minutos calculados, sin jugar
# La contrarreloj, a cualquier hora y a solas: la primera carrera de cada día, dentro del máximo diario de los juegos, y las medallas de cada recorrido, una sola vez.
CRONO_DIA, MINUTOS_CRONO = numero("Contrarreloj.java", "PAGA_DIA"), 2.5
MEDALLAS = sum(int(n) for n in todos("Contrarreloj.java", r'(?:BRONCE|PLATA|ORO)\("[^"]+", "[^"]+", "[^"]+", (\d+)\)', 3))
INVITAR, INVITADOS = numero("Invitados.java", "PAGA"), numero("Invitados.java", "TOPE")
RECORRIDOS = len(json.loads((RAIZ / "mod/src/main/resources/calvoscraft/contrarreloj.json").read_text(encoding="utf-8"))["recorridos"])
# Con dos o tres conectados: no hay torneo ni, con dos, esbirros; cada partida que se vota paga la mitad y el resto del rato se juega a la guardia.
VOTACIONES = 60 / (numero("Juegos.java", "RITMO") + MINUTOS_PARTIDA)  # a la hora
PARTIDA_DE_DOS = (numero("Juegos.java", "PAGA_GANAR") + numero("Juegos.java", "PAGA_JUGAR")) / 2 / 2  # de media, entre quien gana y quien no
PARTICIPAR_TORNEO = numero("Torneo.java", "JUEGO") * numero("Torneo.java", "RONDAS")
# Lo que hay del torneo en EVENTOS: quien juega 7 horas participa y quien juega 21 lo gana.
TORNEO = {"3 h": 0, "7 h, construyendo": 0, "7 h": PARTICIPAR_TORNEO, "21 h": PARTICIPAR_TORNEO + numeros("Torneo.java", "PREMIOS")[0]}

# Horas y días a la semana; minutos de cada día en juegos, en eventos, explorando y a su aire (construir o charlar);
# días que hace el encargo de Ivy y los recados, y misiones de la semana que completa: la del servidor, solo quien las hace todas.
JUGADORES = {
    "3 h": dict(horas=3, dias=3, juegos=5, eventos=10, explora=10, aire=0, ivy=3, recados=3, semanales=2),
    "7 h, construyendo": dict(horas=7, dias=7, juegos=2, eventos=4, explora=4, aire=35, ivy=4, recados=0, semanales=2),
    "7 h": dict(horas=7, dias=7, juegos=10, eventos=8, explora=10, aire=0, ivy=7, recados=7, semanales=5),
    "21 h": dict(horas=21, dias=7, juegos=30, eventos=21, explora=60, aire=0, ivy=7, recados=7, semanales=5),
}
MINUTOS_SEMANALES = {2: 45, 5: 75}
MINUTOS_IVY, MINUTOS_RECADOS = 12, 10

# Minutos que cuesta reunir cada pedido de Candela con una base, un huerto y herramientas de hierro encantadas.
MINUTOS = dict(HAY_BLOCK=5, LEATHER=4, COAL=6, WOOL=3, CLAY_BALL=4, BONE=6, OAK_LOG=3, INK_SAC=5, FLINT=6, HONEY_BOTTLE=5, FEATHER=4,
    CAKE=6, PUMPKIN_PIE=8, BEETROOT_SOUP=5, COOKIE=5, BREAD=6, RABBIT_STEW=12, BAKED_POTATO=5,
    PHANTOM_MEMBRANE=15, BLAZE_ROD=15, RABBIT_FOOT=15, BREEZE_ROD=15, GHAST_TEAR=20, WITHER_SKELETON_SKULL=40, SPIDER_EYE=12, NETHER_STAR=120,
    PUFFERFISH=10, DIAMOND=10, SALMON=12, ANCIENT_DEBRIS=20, TROPICAL_FISH=15, OBSIDIAN=6, GLOW_INK_SAC=10,
    TRIAL_KEY=15, SPONGE=25, NAUTILUS_SHELL=25, CHORUS_FRUIT=12, ECHO_SHARD=30, COBWEB=8, HEART_OF_THE_SEA=25, SHULKER_SHELL=20,
    OMINOUS_TRIAL_KEY=25, DRAGON_BREATH=10, ENCHANTED_GOLDEN_APPLE=60)


def pedidos(nombre):
    bloque = re.search(r"List<Pedido> " + nombre + r" = List\.of\((.*?)\n\t\);", fuente("Mercado.java"), re.S)
    if not bloque:
        sys.exit(f"No encuentro la lista {nombre} en Mercado.java: actualiza economia.py.")
    return [(MINUTOS.get(a, 5), int(p)) for a, p in re.findall(r"new Pedido\(Items\.(\w+)(?:\.pick\(DyeColor\.WHITE\))?, \d+, (\d+)\)", bloque[1])]


LISTAS = {n: pedidos(n) for n in ("CULTIVOS", "SENCILLOS", "COCINA", "COMBATE", "PESCA_Y_MINA", "EXPLORACION")}


def pedidos_del_dia(d):
    toca = lambda n, k: [LISTAS[n][(d * k + i) % len(LISTAS[n])] for i in range(k)]
    return toca("SENCILLOS", 2)[:d % 3] + toca("CULTIVOS", 2) + toca("COCINA", 2) + toca("COMBATE", 3) + toca("PESCA_Y_MINA", 3) + toca("EXPLORACION", 4)


HOY = (datetime.date(2026, 12, 31) - datetime.date(1970, 1, 1)).days
ANO = [pedidos_del_dia(HOY + i) for i in range(365)]


def ventas(minutos):
    """Media de un año vendiendo a Candela durante esos minutos al día, empezando por lo que mejor paga."""
    def dia(lista):
        quedan, suma = minutos, 0
        for m, p in sorted(lista, key=lambda x: -x[1] / x[0]):
            if m <= quedan and suma + p <= TOPE_VENTAS:
                quedan, suma = quedan - m, suma + p
        return suma
    return statistics.mean(map(dia, ANO)) if minutos > 0 else 0


def misiones(cuantas):
    """Lo que pagan las misiones de la semana."""
    return SEMANAL * cuantas + (SEMANAL_EXTRA if cuantas >= SEMANAL_BASTAN else 0) + (SEMANAL_SERVIDOR - SEMANAL if cuantas == SEMANALES else 0)


def ingresos(nombre):
    p = JUGADORES[nombre]
    dias = p["dias"]
    semana = MINUTOS_IVY * p["ivy"] + MINUTOS_RECADOS * p["recados"] + MINUTOS_SEMANALES[p["semanales"]]
    libres = p["horas"] * 60 / dias - 1 - p["juegos"] - p["eventos"] - p["aire"] - semana / dias
    r = {
        # Entrar a diario lleva la racha a 110, con 200 el séptimo día y 500 cada treinta; quien no entra a diario vuelve a empezar.
        "Regalo diario": 7 * 110 + 200 + 7 * 500 / 30 if dias == 7 else sum(50 + 10 * i for i in range(dias)),
        "Encargo de Ivy": IVY * p["ivy"],
        "Recados": RECADOS * p["recados"],
        "Misiones de la semana": misiones(p["semanales"]),
        "Historia semanal": SERIE,
        "Juegos y esbirros": dias * min(TOPE_JUEGOS, p["juegos"] * JUEGOS_MINUTO),
        "Eventos": EVENTOS[nombre],
        "Construir": dias * JORNAL if p["aire"] >= JORNAL_MINUTOS else 0,
        "Jefes de mazmorra": JEFES[nombre] * JEFE,
        "Tesoros": dias * min(1, p["explora"] / MINUTOS_TESORO) * TESORO,
        "Primer globo del día": GLOBOS[nombre] * GLOBO,
        "Primera victoria contra los esbirros": VICTORIAS[nombre] * ESBIRROS,
    }
    r["Mundo libre"] = dias * min(TOPE_MUNDO, p["explora"] * MUNDO_MINUTO)
    libres -= p["explora"]
    r["Ventas a Candela"] = dias * ventas(libres)
    return r


def poca_gente(nombre, normal):
    """Lo que cambia con dos o tres conectados. El tiempo que deja de jugar no se reparte entre lo demás: es lo menos que gana."""
    p = JUGADORES[nombre]
    minutos = p["dias"] * p["juegos"]
    partidas = min(minutos / MINUTOS_PARTIDA, p["horas"] * VOTACIONES)
    guardia = (minutos - partidas * MINUTOS_PARTIDA) * GUARDIA_GRUPO / MINUTOS_GUARDIA
    return normal | {
        "Juegos y esbirros": min(p["dias"] * TOPE_JUEGOS, partidas * PARTIDA_DE_DOS + guardia),
        "Eventos": normal["Eventos"] - TORNEO[nombre],
    }


def a_solas(nombre):
    """Lo que dan los juegos sin nadie más conectado: una contrarreloj y, el resto, la guardia."""
    p = JUGADORES[nombre]
    crono = min(1, p["juegos"] / MINUTOS_CRONO)
    return p["dias"] * min(TOPE_JUEGOS, crono * CRONO_DIA + (p["juegos"] - crono * MINUTOS_CRONO) * GUARDIA / MINUTOS_GUARDIA)


def tiradas_de_rango():
    """Las tiradas gratis de la Calvomática que dan los rangos de vecino, una sola vez."""
    return sum(int(n) for n in todos("Rango.java", r'escalon\(\d+, "[^"]+", \d+, 0x[0-9A-F]{6}, (\d+),', 8))


# ---- Precios --------------------------------------------------------------------------------------------------------

def feria():
    """Precio de los juguetes, los instrumentos y los adornos de espalda, de menos a más raros; y el de las armas."""
    m = re.search(r"case CALVA -> a != null \? (\d+) : (\d+);\s*case MELENA -> a != null \? (\d+) : (\d+);\s*default -> a != null \? (\d+) : (\d+);", fuente("Bazar.java"))
    if not m:
        sys.exit("No encuentro los precios en Bazar.java: actualiza economia.py.")
    v = [int(x) for x in m.groups()]
    return [v[5], v[3], v[1]], [v[4], v[2], v[0]]


FERIA, ARMAS = feria()
# Con precio propio y fuera de la cápsula (Edgar, 31-12-2026: pocos juguetes e instrumentos baratos y los demás, caros).
PROPIOS = [(rareza, int(precio)) for rareza, precio in re.findall(r'new Objeto\("\w+", "[^"]+", Rareza\.(\w+),.*\)\.por\((\d+)\)', fuente("Feria.java"))]
BARATOS, CAROS = sorted(p for _, p in PROPIOS if p < FERIA[0]), sorted(p for _, p in PROPIOS if p > FERIA[2])
AMBIENTES = [int(p) for p in todos("Ambientes.java", r'new Ambiente\("\w+", "[^"]+", "[^"]+", "\w+", (\d+),', 5)]
RETIRADOS = re.findall(r'"(\w+)"', re.search(r"RETIRADOS = Set\.of\((.*?)\)", fuente("Caprichos.java"))[1])
CAPRICHOS = [int(p) for c, p in todos("Caprichos.java", r'new Capricho\("(\w+)", "[^"]+", ([\d_]+),', 18) if c not in RETIRADOS]
PORTICOS, TITULOS = CAPRICHOS[:6], CAPRICHOS[6:]
AURAS = [int(p) for p in todos("Auras.java", r'new Aura\("\w+", "[^"]+", Rareza\.\w+, 0x\w+, (\d+),', 12)]
PASE_VIP, COPA = numero("Fiesta.java", "PASE"), numero("Fiesta.java", "BEBIDA")  # sala VIP, una sola vez, y coctelería
BAUL, MOCHILA = numeros("Baul.java", "PRECIOS")[1:], numeros("Mochila.java", "PRECIOS")
aspectos = fuente("Aspectos.java")
# Lo que cuestan en cada material los diseños que existen en todos y los que solo existen en uno.
MATERIAL = {m: (int(n), int(e)) for m, n, e in re.findall(r'([A-Z]+)\("\w+", "\w+", 0x\w+, (\d+), (\d+)\)', aspectos)}
ASPECTOS = [numero("Aspectos.java", "NORMAL")] * aspectos.count(", NORMAL,") + [n for n, _ in MATERIAL.values()] * aspectos.count("new Diseno(")
ESCUDOS = [int(p) for p in todos("Armas.java", r'escudo\("\w+", "[^"]+", (\d+),', 10)]
EXCLUSIVOS = [MATERIAL[m][1] for m in re.findall(r'new Aspecto\("\w+", "[^"]+", Armas\.Tipo\.\w+, Material\.(\w+),', aspectos)]
plano = (JUEGO.parent / "ciudad/Plano.java").read_text(encoding="utf-8")
MEDIANA, GRANDE = (int(re.search(t + r'\("\w+", (\d+)\)', plano)[1]) for t in ("MEDIANA", "GRANDE"))
RAREZAS = [int(p) for p in re.findall(r'0x[0-9A-F]{6}, (\d+), \d+\)', fuente("Premios.java"))[:4]]
CAPSULA = int(re.search(r'FERIA\("[^"]+", "[^"]+", "[^"]+", (\d+)\)', fuente("Premios.java"))[1])
SEGURO = 40

# Cómo se reparte lo que gana un jugador. Sirve para fijar precios, no obliga a nadie: el juego no aparta nada.
CESTA = {
    "Básicos": (20, "comida, suministros, reparaciones y viajes a la tumba"),
    "Ocio": (25, "Calvomática, casino, juguetes, instrumentos y títulos"),
    "Vivienda": (25, "parcelas, pórticos, ambientes, muebles, baúl y defensas"),
    "Lujo": (20, "armas especiales, escudos, aspectos, vitrina y mochilas"),
    "Ciudad": (10, "obras de la ciudad y ahorro"),
}

# (nombre, parte de la cesta, precio, {jugador: semanas como máximo})
METAS = [
    ("Juguete o instrumento barato", "Ocio", max(BARATOS), {"3 h": 1, "7 h, construyendo": 1, "7 h": 1}),
    ("Juguete o instrumento sencillo", "Ocio", FERIA[0], {"3 h": 3, "7 h, construyendo": 2, "7 h": 1}),
    ("Juguete o instrumento medio", "Ocio", FERIA[1], {"3 h": 6, "7 h": 2}),
    ("Juguete o instrumento grande", "Ocio", FERIA[2], {"7 h": 5, "21 h": 3}),
    ("Juguete caro", "Ocio", CAROS[0], {"7 h": 6, "21 h": 3}),
    ("El juguete más caro", "Ocio", CAROS[-1], {"21 h": 8}),
    ("Título más barato", "Ocio", min(TITULOS), {"3 h": 2, "7 h, construyendo": 2, "7 h": 1}),
    ("Título más caro", "Ocio", max(TITULOS), {"21 h": 6}),  # para presumir, como el aura más cara
    ("Aura más barata", "Ocio", min(AURAS), {"3 h": 3, "7 h": 1}),
    ("Aura más cara", "Ocio", max(AURAS), {"21 h": 6}),  # para presumir, como los aspectos exclusivos
    ("Pórtico más barato", "Vivienda", min(PORTICOS), {"3 h": 2, "7 h, construyendo": 2, "7 h": 1}),
    ("Ambiente más barato", "Vivienda", min(AMBIENTES), {"3 h": 2, "7 h, construyendo": 2, "7 h": 1}),
    ("Ambiente más caro", "Vivienda", max(AMBIENTES), {"3 h": 4, "7 h": 2}),
    ("Pórtico dorado", "Vivienda", max(PORTICOS), {"3 h": 6, "7 h": 2}),
    ("Parcela mediana", "Vivienda", MEDIANA, {"3 h": 7, "7 h, construyendo": 7, "7 h": 3}),
    ("Parcela grande", "Vivienda", GRANDE, {"7 h": 12, "21 h": 6}),
    ("Pase VIP", "Lujo", PASE_VIP, {"7 h": 3, "21 h": 2}),
    ("Escudo más barato", "Lujo", min(ESCUDOS), {"3 h": 2, "7 h, construyendo": 2, "7 h": 1}),
    ("Escudo más caro", "Lujo", max(ESCUDOS), {"3 h": 4, "7 h": 2}),
    ("Aspecto sencillo", "Lujo", min(ASPECTOS), {"3 h": 2, "7 h, construyendo": 2, "7 h": 1}),
    ("Aspecto más caro", "Lujo", max(ASPECTOS), {"7 h": 6, "21 h": 3}),  # de netherita
    ("Aspecto de hierro", "Lujo", MATERIAL["HIERRO"][0], {"3 h": 4, "7 h": 2}),
    ("Aspecto exclusivo más barato", "Lujo", min(EXCLUSIVOS), {"3 h": 3, "7 h": 1}),
    ("Aspecto exclusivo más caro", "Lujo", max(EXCLUSIVOS), {"21 h": 6}),  # para presumir, como los juguetes caros (Edgar, 31-12-2026)
    ("Arma especial sencilla", "Lujo", ARMAS[0], {"3 h": 5, "7 h": 2}),
    ("Arma especial media", "Lujo", ARMAS[1], {"7 h": 4, "21 h": 2}),
    ("Arma especial grande", "Lujo", ARMAS[2], {"7 h": 8, "21 h": 4}),
]


def permanentes():
    """Lo que suma comprar una vez cada objeto que no se gasta."""
    objetos = [r for r, como in re.findall(r'new Objeto\("\w+", "[^"]+", Rareza\.(\w+),.*, (null|"[^"]*")\),?\n', fuente("Feria.java")) if como == "null"]
    armas = [r for r, como in re.findall(r'new Arma\("\w+", "[^"]+", Rareza\.(\w+), Tipo\.\w+, "[^"]*", (null|")', fuente("Armas.java")) if como == "null"]
    tramo = {"MECHON": 0, "MELENA": 1, "CALVA": 2}
    return {
        "Armas especiales": sum(ARMAS[tramo[r]] for r in armas), "Juguetes, instrumentos y espalda": sum(FERIA[tramo[r]] for r in objetos), "Objetos con precio propio": sum(p for _, p in PROPIOS),
        "Escudos": sum(ESCUDOS), "Aspectos": sum(ASPECTOS), "Aspectos exclusivos": sum(EXCLUSIVOS), "Parcelas mediana y grande": MEDIANA + GRANDE, "Pórticos": sum(PORTICOS), "Ambientes": sum(AMBIENTES),
        "Baúl": sum(BAUL), "Mochila": sum(MOCHILA) + 900, "Pase VIP": PASE_VIP, "Títulos": sum(TITULOS), "Auras": sum(AURAS),
    }


def al_azar():
    """Lo que cuesta de media sacar en la cápsula de feria uno cualquiera de cada nivel, contando el ultrarraro seguro."""
    raro, epico, ultra = (n / 100 for n in RAREZAS[1:])
    return [CAPSULA / raro, CAPSULA / epico, CAPSULA * (1 - (1 - ultra) ** SEGURO) / ultra]


def cifra(n):
    """Con más de cuatro cifras, separadas: 3000 y 15 000."""
    return f"{n:,.0f}".replace(",", " ") if n >= 9999.5 else f"{n:.0f}"


def tabla(cabecera, filas):
    filas = [[cifra(c) if isinstance(c, (int, float)) else c for c in f] for f in filas]
    print("| " + " | ".join(cabecera) + " |\n|" + " --- |" * len(cabecera))
    for f in filas:
        print("| " + " | ".join(f) + " |")
    print()


def reglas(total):
    """Las metas que no se alcanzan a tiempo con lo que gana cada jugador."""
    malas = []
    for nombre, parte, precio, plazos in METAS:
        for quien, maximo in plazos.items():
            semanas = precio / (total[quien] * CESTA[parte][0] / 100)
            if semanas > maximo:
                malas.append(f"{nombre} (¤{precio}): quien juega {quien} tarda {semanas:.1f} semanas; máximo, {maximo}.")
    for nombre, precio, azar in zip(("sencillo", "medio", "grande"), FERIA, al_azar()):
        if precio <= azar:
            malas.append(f"Objeto {nombre} de feria (¤{precio}): sale más barato que la cápsula ({azar:.0f} de media).")
    for quien, premio in (("a solas", GUARDIA), ("en grupo", GUARDIA_GRUPO)):
        if premio / MINUTOS_GUARDIA > JUEGOS_MINUTO:
            malas.append(f"La guardia {quien} da {premio / MINUTOS_GUARDIA:.1f} por minuto, más que los juegos que se votan ({JUEGOS_MINUTO:.1f}).")
    if CRONO_DIA / MINUTOS_CRONO > JUEGOS_MINUTO:
        malas.append(f"La contrarreloj da {CRONO_DIA / MINUTOS_CRONO:.1f} por minuto, más que los juegos que se votan ({JUEGOS_MINUTO:.1f}).")
    return malas


def principal():
    gana = {q: ingresos(q) for q in JUGADORES}
    total = {q: sum(gana[q].values()) for q in JUGADORES}
    if "--comprobar" not in sys.argv:
        print("## Lo que gana cada jugador a la semana\n")
        filas = [[k] + [gana[q][k] for q in JUGADORES] for k in gana["7 h"]]
        filas.append(["**Total**"] + [f"**{cifra(total[q])}**" for q in JUGADORES])
        filas.append(["Por hora"] + [total[q] / p["horas"] for q, p in JUGADORES.items()])
        tabla(["Fuente", *JUGADORES], filas)
        print(f"## Con dos o tres conectados: sin torneo, {VOTACIONES:.1f} partidas por hora a mitad de paga y, el resto, la guardia\n")
        poca = {q: poca_gente(q, gana[q]) for q in JUGADORES}
        queda = {q: sum(poca[q].values()) for q in JUGADORES}
        filas = [[k] + [poca[q][k] for q in JUGADORES] for k in ("Juegos y esbirros", "Eventos")]
        filas.append(["**Total, con lo demás igual**"] + [f"**{cifra(queda[q])}**" for q in JUGADORES])
        filas.append(["Menos que con gente"] + [f"{100 * (1 - queda[q] / total[q]):.0f} %" for q in JUGADORES])
        filas.append(["Los juegos, sin nadie más: una contrarreloj y la guardia a solas"] + [a_solas(q) for q in JUGADORES])
        tabla(["Fuente", *JUGADORES], filas)
        print("## La cesta, en monedas a la semana\n")
        tabla(["Parte", "%", *JUGADORES], [[f"{k}: {que}", f"{n} %"] + [total[q] * n / 100 for q in JUGADORES] for k, (n, que) in CESTA.items()])
        print("## Semanas de su parte de la cesta y horas de juego que cuesta cada compra\n")
        hora = statistics.mean(total[q] / p["horas"] for q, p in JUGADORES.items())
        tabla(["Compra", "Precio", "Horas", *JUGADORES], [[n, p, f"{p / hora:.1f}"] + [f"{p / (total[q] * CESTA[parte][0] / 100):.1f}" for q in JUGADORES] for n, parte, p, _ in METAS])
        print("## Lo que da cada minuto\n")
        medio = statistics.mean(p / m for lista in ANO for m, p in lista)
        tabla(["Actividad", "Por minuto", "Como máximo"], [
            ["Encargo de Ivy", f"{IVY / MINUTOS_IVY:.1f}", f"{IVY} al día"],
            ["Recados", f"{RECADOS / MINUTOS_RECADOS:.1f}", f"{RECADOS} al día"],
            ["Misiones de la semana", f"{misiones(SEMANALES) / MINUTOS_SEMANALES[SEMANALES]:.1f}", f"{misiones(SEMANALES)} a la semana"],
            ["Juegos y esbirros", f"{JUEGOS_MINUTO:.1f}", f"{TOPE_JUEGOS} al día"],
            ["Eventos", f"{EVENTOS['21 h'] / (JUGADORES['21 h']['eventos'] * 7):.1f}", f"unas {EVENTOS['21 h']} a la semana"],
            ["Guardia de la fortaleza, a solas", f"{GUARDIA / MINUTOS_GUARDIA:.1f}", f"dentro de los {TOPE_JUEGOS} de los juegos"],
            ["Guardia de la fortaleza, en grupo", f"{GUARDIA_GRUPO / MINUTOS_GUARDIA:.1f}", f"dentro de los {TOPE_JUEGOS} de los juegos"],
            ["Contrarreloj, la primera del día", f"{CRONO_DIA / MINUTOS_CRONO:.1f}", f"{CRONO_DIA} al día, dentro de los {TOPE_JUEGOS} de los juegos"],
            ["Construir", f"{JORNAL / JORNAL_MINUTOS:.1f}", f"{JORNAL} al día"],
            ["Ayudar en el concurso", "", f"{AYUDAR} a la semana, si no se presenta obra"],
            ["Jefe de mazmorra", "", f"{JEFE} al día, más el botín"],
            ["Mapa del tesoro", f"{TESORO / MINUTOS_TESORO:.1f}", f"{TESORO} al día de media, más el botín"],
            ["Globo de carga, el primero del día", "", f"{GLOBO} al día, más el botín"],
            ["Los esbirros, la primera victoria del día", "", f"{ESBIRROS} al día"],
            ["Mundo libre", f"{MUNDO_MINUTO}, más el botín", f"{TOPE_MUNDO} al día"],
            ["Ventas a Candela", f"{medio:.1f}", f"{TOPE_VENTAS} al día"],
        ])
        tiradas, calvomatica = tiradas_de_rango(), numero("Calvomatica.java", "PRECIO")
        print(f"Una sola vez, los rangos de vecino: {tiradas} tiradas gratis de la Calvomática, que valen {tiradas * calvomatica}.\n")
        print(f"Una sola vez, las medallas de la contrarreloj: {MEDALLAS * RECORRIDOS}, las tres de los {RECORRIDOS} recorridos.\n")
        print(f"Por traer a un amigo que juegue tres horas: {INVITAR} para cada uno, por {INVITADOS} amigos al mes como máximo.\n")
        print("## Lo permanente que hay a la venta\n")
        suma = permanentes()
        tabla(["Grupo", "Suma"], [[k, v] for k, v in suma.items()] + [["**Total**", sum(suma.values())]])
        print("Semanas para comprarlo entero, sin contar básicos ni ciudad: " + ", ".join(f"{q}, {sum(suma.values()) / (total[q] * .7):.0f}" for q in JUGADORES) + ".\n")
    malas = reglas(total)
    print("\n".join(malas) if malas else "Las reglas de la cesta se cumplen.")
    return bool(malas)


if __name__ == "__main__":
    sys.exit(principal())
