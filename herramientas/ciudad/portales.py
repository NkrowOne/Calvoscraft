"""Los dos portales de la plaza, Mundo Salvaje y Tu Parcela: 4,4 bloques de ancho y 4,3 de alto. El servidor viaja con quien llega a su centro (Portales.java).

El dueño los quiere pequeños pero trabajados, y sin paisaje dentro, para que las letras de CALVOSCRAFT manden en la plaza (1-1-2027): detalle, sí; más tamaño, no.
Lo que se ve son modelos: el arco (herramientas/esculpir_portales.py), el remolino (generar_portales.py) y los rótulos (generar_rotulos.py). Aquí, lo que choca y la luz.
"""
#: Nombre que ve quien juega sin los gráficos y material de los bloques que chocan, que es lo que ve en lugar del arco (Estatua.java).
PORTALES = {"salvaje": ("MUNDO SALVAJE", "piedra"), "parcela": ("TU PARCELA", "marmol")}
ESCALA = 1.75  # de los modelos: con 2, 8 puntos de la escultura serían un bloque
ANCHO, ALTO = 3.4, 3.9  # del rótulo: lo que mide y la altura de su centro
DELANTE = 0.53  # lo que sale del eje del arco


def construir(L, tipo, cx, cz, suelo, meta):
    """Levanta el portal y anota sus modelos. Su centro, `portal_<tipo>`, es donde se viaja."""
    nombre, material = PORTALES[tipo]
    for x in range(-2, 3):
        for y in range(1, 5):
            if abs(x) == 2 or y == 4:
                L.pon(cx + x, suelo + y, cz, f"calvoscraft:obra[material={material}]")
    L.pon(cx, suelo + 3, cz, "light[level=12]")
    x, y, z = cx + 0.5, suelo + 1, cz + 0.5
    meta[f"portal_{tipo}"] = {"x": x, "y": y, "z": z}
    for lado, giro in ((1, 0), (-1, 180)):
        meta["neones"].append({"t": nombre, "x": x, "y": round(y + ALTO - 0.5, 2), "z": round(z + lado * (DELANTE + 0.2), 2), "giro": giro, "e": 3,
                               "m": {"n": f"rotulo/portal_{tipo}", "x": x, "y": round(y + ALTO, 2), "z": round(z + lado * DELANTE, 2), "ancho": ANCHO}})
    for modelo, giro in ((tipo, 180), (f"{tipo}_cristal", 0)):
        meta["figuras"].append({"m": f"portal/{modelo}", "x": x, "y": y + 1.5 * ESCALA, "z": z, "giro": giro, "e": ESCALA, "modo": "", "vista": 2})
